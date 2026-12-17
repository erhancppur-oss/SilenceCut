package com.maximasoft.silencecut.ui.result

import android.app.Activity
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maximasoft.silencecut.App
import com.maximasoft.silencecut.R
import com.maximasoft.silencecut.core.ads.BannerAd
import com.maximasoft.silencecut.core.util.formatDuration
import com.maximasoft.silencecut.core.util.formatSize
import com.maximasoft.silencecut.domain.model.ProcessResult
import com.maximasoft.silencecut.ui.common.appViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResultScreen(activity: Activity, id: Long, onBack: () -> Unit, onRetry: () -> Unit) {
    val vm = appViewModel(key = "result$id") { ResultViewModel(it, id) }
    val result by vm.result.collectAsStateWithLifecycle()
    val missing by vm.missing.collectAsStateWithLifecycle()
    val player by vm.player.collectAsStateWithLifecycle()
    val save by vm.save.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current

    // Pause the preview when the app goes to the background.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) vm.pause() }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    val savedMsg = (save as? SaveState.Saved)?.let { stringResource(R.string.saved_to, it.path) }
    val failedMsg = stringResource(R.string.save_failed)
    LaunchedEffect(save) {
        when (save) {
            is SaveState.Saved -> snackbar.showSnackbar(savedMsg!!)
            SaveState.Failed -> snackbar.showSnackbar(failedMsg)
            else -> Unit
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.result_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = { BannerAd(App.of(activity).ads, Modifier.navigationBarsPadding()) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (missing) {
                Text(stringResource(R.string.file_missing), color = MaterialTheme.colorScheme.error)
                return@Column
            }
            val r = result ?: return@Column
            Summary(r)
            Player(player, onToggle = vm::togglePlay, onSeek = vm::seekTo)

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton(
                    onClick = vm::saveToMusic,
                    modifier = Modifier.weight(1f).height(56.dp),
                    enabled = save !is SaveState.Saving,
                ) {
                    Icon(if (save is SaveState.Saved) Icons.Filled.Check else Icons.Filled.SaveAlt, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.save))
                }
                Button(
                    onClick = {
                        vm.pause()
                        val uri = vm.shareUri() ?: return@Button
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "audio/mp4"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(send, context.getString(R.string.share)))
                    },
                    modifier = Modifier.weight(1f).height(56.dp),
                ) {
                    Icon(Icons.Filled.Share, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.share))
                }
            }
            if (vm.canRetry) {
                TextButton(onClick = { vm.pause(); onRetry() }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Icon(Icons.Filled.Tune, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.retry_settings))
                }
            }
        }
    }
}

@Composable
private fun Summary(r: ProcessResult) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        shape = RoundedCornerShape(28.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                r.displayName,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "${formatDuration(r.originalMs)} → ${formatDuration(r.newMs)}",
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                if (r.cutCount == 0) stringResource(R.string.nothing_cut) else stringResource(R.string.saved_percent, r.savedPercent),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.result_meta, r.cutCount, formatDuration(r.savedMs), formatSize(r.sizeBytes)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun Player(p: PlayerState, onToggle: () -> Unit, onSeek: (Int) -> Unit) {
    Card(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledIconButton(onClick = onToggle, modifier = Modifier.size(52.dp)) {
                Icon(
                    if (p.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    stringResource(if (p.playing) R.string.pause else R.string.play),
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Slider(
                    value = p.positionMs.toFloat(),
                    onValueChange = { onSeek(it.toInt()) },
                    valueRange = 0f..p.durationMs.coerceAtLeast(1).toFloat(),
                )
                Row {
                    Text(formatDuration(p.positionMs.toLong()), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Text(formatDuration(p.durationMs.toLong()), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
