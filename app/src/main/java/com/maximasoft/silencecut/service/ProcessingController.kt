package com.maximasoft.silencecut.service

import com.maximasoft.silencecut.core.audio.Phase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class FailReason { UNSUPPORTED, NOTHING_LEFT, NO_SPACE, TIMEOUT, UNKNOWN }

sealed interface ProcessingState {
    data object Idle : ProcessingState
    data class Running(val fileName: String, val phase: Phase, val progress: Float) : ProcessingState
    data class Finished(val resultId: Long) : ProcessingState
    data class Failed(val reason: FailReason) : ProcessingState
    data object Cancelled : ProcessingState
}

/** Single source of truth shared by [ProcessingService] (writer) and the screens (readers). */
object ProcessingController {
    private val _state = MutableStateFlow<ProcessingState>(ProcessingState.Idle)
    val state: StateFlow<ProcessingState> = _state.asStateFlow()

    val isRunning: Boolean get() = _state.value is ProcessingState.Running

    internal fun set(value: ProcessingState) { _state.value = value }

    /** The UI has shown a final state (result opened, error shown). */
    fun acknowledge() {
        if (_state.value !is ProcessingState.Running) _state.value = ProcessingState.Idle
    }
}
