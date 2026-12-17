package com.maximasoft.silencecut.ui.process

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maximasoft.silencecut.R
import com.maximasoft.silencecut.core.audio.Phase
import com.maximasoft.silencecut.core.util.InputState
import com.maximasoft.silencecut.core.util.formatDuration
import com.maximasoft.silencecut.core.util.formatSize
import com.maximasoft.silencecut.domain.model.Preset
import com.maximasoft.silencecut.domain.model.SilenceSettings
import com.maximasoft.silencecut.service.FailReason
import com.maximasoft.silencecut.service.ProcessingState
import com.maximasoft.silencecut.ui.common.appViewModel
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProcessScreen(onBack: () -> Unit) {
    val vm = appViewModel { ProcessViewModel(it) }
    val input by vm.input.collectAsStateWithLifecycle()
    val processing by vm.processing.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val running = processing as? ProcessingState.Running

    // Android 13+: ask once for notifications (progress bar in the shade); start either way.
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        vm.start(context)
    }
    val start = {
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else vm.start(context)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.process_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
            )
        },
        bottomBar = {
            Column(Modifier.navigationBarsPadding().padding(16.dp)) {
                if (running != null) {
                    ProgressPanel(running, onCancel = { vm.cancel(context) })
                } else {
                    Button(
                        onClick = start,
                        enabled = input is InputState.Ready,
                        modifier = Modifier.fillMaxWidth().height(60.dp),
                        shape = RoundedCornerShape(20.dp),
                    ) {
                        Icon(Icons.Filled.ContentCut, null)
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(R.string.cut_silence), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            FileCard(input, running)

            (processing as? ProcessingState.Failed)?.let { ErrorCard(it.reason, vm::dismissError) }
            if (processing is ProcessingState.Cancelled) {
                Text(stringResource(R.string.cancelled), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Text(stringResource(R.string.mode), style = MaterialTheme.typography.titleMedium)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                Preset.entries.forEachIndexed { i, p ->
                    SegmentedButton(
                        selected = ui.preset == p,
                        onClick = { vm.selectPreset(p) },
                        enabled = running == null,
                        shape = SegmentedButtonDefaults.itemShape(i, Preset.entries.size),
                    ) { Text(stringResource(presetName(p))) }
                }
            }
            Text(
                ui.preset?.let { stringResource(presetDesc(it)) } ?: stringResource(R.string.mode_custom),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider()
            Row(
                Modifier.fillMaxWidth().clickable { vm.toggleAdvanced() }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.advanced), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Icon(if (ui.advancedOpen) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null)
            }
            AnimatedVisibility(ui.advancedOpen) {
                Advanced(ui.settings, enabled = running == null, onChange = vm::setSettings, onReset = vm::resetAdvanced)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun FileCard(input: InputState, running: ProcessingState.Running?) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.AudioFile, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                when {
                    running != null && input !is InputState.Ready ->
                        Text(running.fileName, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    input is InputState.Ready -> {
                        Text(input.info.displayName, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            stringResource(R.string.file_meta, formatSize(input.info.sizeBytes), formatDuration(input.info.durationMs)),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    input is InputState.Importing -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(R.string.preparing))
                    }
                    input is InputState.Unsupported -> Text(stringResource(R.string.err_unsupported), color = MaterialTheme.colorScheme.error)
                    else -> Text(stringResource(R.string.no_file))
                }
            }
        }
    }
}

@Composable
private fun ProgressPanel(run: ProcessingState.Running, onCancel: () -> Unit) {
    Card(shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(if (run.phase == Phase.ANALYZING) R.string.phase_analyzing else R.string.phase_cutting),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                Text(stringResource(R.string.percent, (run.progress * 100).toInt()), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(progress = { run.progress }, modifier = Modifier.fillMaxWidth().height(8.dp))
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.screen_off_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.cancel)) }
        }
    }
}

@Composable
private fun ErrorCard(reason: FailReason, onDismiss: () -> Unit) {
    val msg = when (reason) {
        FailReason.UNSUPPORTED -> R.string.err_unsupported
        FailReason.NOTHING_LEFT -> R.string.err_nothing_left
        FailReason.NO_SPACE -> R.string.err_no_space
        FailReason.TIMEOUT -> R.string.err_timeout
        FailReason.UNKNOWN -> R.string.err_unknown
    }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.ErrorOutline, null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Spacer(Modifier.width(10.dp))
            Text(stringResource(msg), Modifier.weight(1f), color = MaterialTheme.colorScheme.onErrorContainer)
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) }
        }
    }
}

@Composable
private fun Advanced(s: SilenceSettings, enabled: Boolean, onChange: (SilenceSettings) -> Unit, onReset: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.auto_threshold))
                Text(
                    stringResource(R.string.auto_threshold_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = s.autoThreshold, onCheckedChange = { onChange(s.copy(autoThreshold = it)) }, enabled = enabled)
        }

        LabeledSlider(
            label = stringResource(R.string.threshold),
            value = String.format(Locale.ROOT, "%d dB", s.thresholdDb.roundToInt()),
            hint = stringResource(R.string.threshold_hint),
            current = s.thresholdDb,
            range = SilenceSettings.MIN_THRESHOLD_DB..SilenceSettings.MAX_THRESHOLD_DB,
            steps = 0,
            enabled = enabled && !s.autoThreshold,
        ) { onChange(s.copy(thresholdDb = it.roundToInt().toFloat())) }

        LabeledSlider(
            label = stringResource(R.string.min_silence),
            value = "${s.minSilenceMs} ms",
            hint = stringResource(R.string.min_silence_hint),
            current = s.minSilenceMs.toFloat(),
            range = SilenceSettings.MIN_SILENCE_RANGE_MIN.toFloat()..SilenceSettings.MIN_SILENCE_RANGE_MAX.toFloat(),
            steps = 0,
            enabled = enabled,
        ) { onChange(s.copy(minSilenceMs = (it / 100).roundToInt() * 100)) }

        LabeledSlider(
            label = stringResource(R.string.padding),
            value = "${s.paddingMs} ms",
            hint = stringResource(R.string.padding_hint),
            current = s.paddingMs.toFloat(),
            range = 0f..SilenceSettings.PADDING_RANGE_MAX.toFloat(),
            steps = 0,
            enabled = enabled,
        ) { onChange(s.copy(paddingMs = (it / 10).roundToInt() * 10)) }

        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            TextButton(onClick = onReset, enabled = enabled) { Text(stringResource(R.string.reset_defaults)) }
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: String,
    hint: String,
    current: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    enabled: Boolean,
    onChange: (Float) -> Unit,
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f))
            Text(value, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
        }
        Slider(value = current, onValueChange = onChange, valueRange = range, steps = steps, enabled = enabled)
        Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun presetName(p: Preset) = when (p) {
    Preset.LIGHT -> R.string.mode_light
    Preset.NORMAL -> R.string.mode_normal
    Preset.AGGRESSIVE -> R.string.mode_aggressive
}

private fun presetDesc(p: Preset) = when (p) {
    Preset.LIGHT -> R.string.mode_light_desc
    Preset.NORMAL -> R.string.mode_normal_desc
    Preset.AGGRESSIVE -> R.string.mode_aggressive_desc
}
