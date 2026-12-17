package com.maximasoft.silencecut.ui.process

import android.content.Context
import androidx.lifecycle.ViewModel
import com.maximasoft.silencecut.App
import com.maximasoft.silencecut.core.util.InputState
import com.maximasoft.silencecut.domain.model.Preset
import com.maximasoft.silencecut.domain.model.SilenceSettings
import com.maximasoft.silencecut.service.ProcessingController
import com.maximasoft.silencecut.service.ProcessingService
import com.maximasoft.silencecut.service.ProcessingState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ProcessUiState(
    val preset: Preset?,
    val settings: SilenceSettings,
    val advancedOpen: Boolean = false,
)

class ProcessViewModel(private val app: App) : ViewModel() {
    val input: StateFlow<InputState> = app.input.state
    val processing: StateFlow<ProcessingState> = ProcessingController.state

    private val _ui = MutableStateFlow(
        app.prefs.settings.let { s -> ProcessUiState(presetFor(s), s) }
    )
    val ui: StateFlow<ProcessUiState> = _ui.asStateFlow()

    fun selectPreset(p: Preset) = setSettings(_ui.value.settings.copy(minSilenceMs = p.minSilenceMs))

    fun setSettings(s: SilenceSettings) {
        _ui.update { it.copy(settings = s, preset = presetFor(s)) }
        app.prefs.settings = s
    }

    fun resetAdvanced() = setSettings(SilenceSettings.of(_ui.value.preset ?: Preset.NORMAL))

    fun toggleAdvanced() = _ui.update { it.copy(advancedOpen = !it.advancedOpen) }

    fun start(context: Context) {
        val info = (input.value as? InputState.Ready)?.info ?: return
        if (ProcessingController.isRunning) return
        ProcessingController.acknowledge()
        ProcessingService.start(context, info.localFile, info.displayName, _ui.value.settings)
    }

    fun cancel(context: Context) = ProcessingService.cancel(context)

    fun dismissError() = ProcessingController.acknowledge()

    private fun presetFor(s: SilenceSettings) = Preset.entries.firstOrNull { it.minSilenceMs == s.minSilenceMs }
}
