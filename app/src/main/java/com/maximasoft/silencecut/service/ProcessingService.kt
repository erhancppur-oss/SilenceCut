package com.maximasoft.silencecut.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.maximasoft.silencecut.App
import com.maximasoft.silencecut.MainActivity
import com.maximasoft.silencecut.R
import com.maximasoft.silencecut.core.audio.NotEnoughSpaceException
import com.maximasoft.silencecut.core.audio.NothingLeftException
import com.maximasoft.silencecut.core.audio.decoder.UnsupportedAudioException
import com.maximasoft.silencecut.core.util.formatDuration
import com.maximasoft.silencecut.domain.model.ProcessResult
import com.maximasoft.silencecut.domain.model.SilenceSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File

/**
 * Runs the engine as a foreground service, so a 2-hour lecture keeps processing with the screen off
 * or the app in the background. Progress goes to [ProcessingController] and to the notification.
 */
class ProcessingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var timedOut = false
    private val notifications by lazy { getSystemService(NotificationManager::class.java) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> { if (job?.isActive == true) job?.cancel() else stopSelf(); return START_NOT_STICKY }
            ACTION_START -> if (job?.isActive != true) start(intent)
        }
        return START_NOT_STICKY
    }

    private fun start(intent: Intent) {
        val input = File(intent.getStringExtra(EXTRA_INPUT) ?: return stopSelf())
        val name = intent.getStringExtra(EXTRA_NAME) ?: input.name
        val settings = SilenceSettings(
            thresholdDb = intent.getFloatExtra(EXTRA_THRESHOLD, SilenceSettings.DEFAULT_THRESHOLD_DB),
            minSilenceMs = intent.getIntExtra(EXTRA_MIN_SILENCE, SilenceSettings().minSilenceMs),
            paddingMs = intent.getIntExtra(EXTRA_PADDING, SilenceSettings.DEFAULT_PADDING_MS),
            autoThreshold = intent.getBooleanExtra(EXTRA_AUTO, false),
        )

        val type = when {
            Build.VERSION.SDK_INT >= 35 -> ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
            else -> ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        }
        ServiceCompat.startForeground(this, NOTIF_PROGRESS, progressNotification(name, 0), type)
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SilenceCut:process")
            .apply { acquire(4 * 60 * 60 * 1000L) }

        val app = App.of(this)
        val output = app.audioFiles.newOutputFile(name)
        timedOut = false
        ProcessingController.set(ProcessingState.Running(name, com.maximasoft.silencecut.core.audio.Phase.ANALYZING, 0f))

        job = scope.launch {
            var lastPercent = -1
            var lastNotify = 0L
            val final: ProcessingState = try {
                val report = app.engine.run(input, output, settings) { phase, p ->
                    ProcessingController.set(ProcessingState.Running(name, phase, p))
                    val percent = (p * 100).toInt()
                    val now = android.os.SystemClock.elapsedRealtime()
                    // Android drops apps that update a notification more than ~5 times a second.
                    if (percent != lastPercent && now - lastNotify >= 1000) {
                        lastPercent = percent
                        lastNotify = now
                        notifications.notify(NOTIF_PROGRESS, progressNotification(name, percent))
                    }
                }
                val result = ProcessResult(
                    id = 0,
                    displayName = name,
                    outputPath = report.output.path,
                    originalMs = report.originalMs,
                    newMs = report.newMs,
                    cutCount = report.cutCount,
                    sizeBytes = report.output.length(),
                    createdAt = System.currentTimeMillis(),
                )
                val id = app.history.add(result)
                notifyDone(id, result)
                ProcessingState.Finished(id)
            } catch (e: CancellationException) {
                output.delete()
                if (timedOut) ProcessingState.Failed(FailReason.TIMEOUT) else ProcessingState.Cancelled
            } catch (e: NothingLeftException) {
                ProcessingState.Failed(FailReason.NOTHING_LEFT)
            } catch (e: NotEnoughSpaceException) {
                ProcessingState.Failed(FailReason.NO_SPACE)
            } catch (e: UnsupportedAudioException) {
                output.delete()
                ProcessingState.Failed(FailReason.UNSUPPORTED)
            } catch (e: Exception) {
                output.delete()
                ProcessingState.Failed(FailReason.UNKNOWN)
            }
            ProcessingController.set(final)
            finish()
        }
    }

    /** Android 15: the daily foreground-service budget ran out. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        timedOut = true
        job?.cancel()
    }

    private fun finish() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (ProcessingController.isRunning) ProcessingController.set(ProcessingState.Cancelled)
        scope.cancel()
        wakeLock?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    private fun openAppIntent(resultId: Long? = null): PendingIntent {
        val i = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (resultId != null) putExtra(MainActivity.EXTRA_RESULT_ID, resultId)
        }
        return PendingIntent.getActivity(
            this, resultId?.toInt() ?: 0, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun progressNotification(name: String, percent: Int): Notification {
        val cancel = PendingIntent.getService(
            this, 1, Intent(this, ProcessingService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_stat_cut)
            .setContentTitle(getString(R.string.notif_working_title))
            .setContentText(getString(R.string.notif_working_text, name, percent))
            .setProgress(100, percent, false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openAppIntent())
            .addAction(0, getString(R.string.cancel), cancel)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun notifyDone(id: Long, r: ProcessResult) {
        val n = NotificationCompat.Builder(this, CHANNEL_DONE)
            .setSmallIcon(R.drawable.ic_stat_cut)
            .setContentTitle(getString(R.string.notif_done_title, r.savedPercent))
            .setContentText("${formatDuration(r.originalMs)} → ${formatDuration(r.newMs)} · ${r.displayName}")
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(id))
            .build()
        notifications.notify(NOTIF_DONE, n)
    }

    companion object {
        private const val ACTION_START = "start"
        private const val ACTION_CANCEL = "cancel"
        private const val EXTRA_INPUT = "input"
        private const val EXTRA_NAME = "name"
        private const val EXTRA_THRESHOLD = "threshold"
        private const val EXTRA_MIN_SILENCE = "minSilence"
        private const val EXTRA_PADDING = "padding"
        private const val EXTRA_AUTO = "auto"
        private const val CHANNEL_PROGRESS = "progress"
        private const val CHANNEL_DONE = "done"
        private const val NOTIF_PROGRESS = 1
        private const val NOTIF_DONE = 2

        fun createChannels(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_PROGRESS, context.getString(R.string.channel_progress), NotificationManager.IMPORTANCE_LOW)
            )
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_DONE, context.getString(R.string.channel_done), NotificationManager.IMPORTANCE_DEFAULT)
            )
        }

        fun start(context: Context, input: File, displayName: String, settings: SilenceSettings) {
            val i = Intent(context, ProcessingService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_INPUT, input.path)
                putExtra(EXTRA_NAME, displayName)
                putExtra(EXTRA_THRESHOLD, settings.thresholdDb)
                putExtra(EXTRA_MIN_SILENCE, settings.minSilenceMs)
                putExtra(EXTRA_PADDING, settings.paddingMs)
                putExtra(EXTRA_AUTO, settings.autoThreshold)
            }
            ContextCompat.startForegroundService(context, i)
        }

        fun cancel(context: Context) {
            context.startService(Intent(context, ProcessingService::class.java).setAction(ACTION_CANCEL))
        }
    }
}
