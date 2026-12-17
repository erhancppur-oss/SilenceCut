package com.maximasoft.silencecut.core.util

import android.net.Uri
import com.maximasoft.silencecut.domain.model.AudioInfo
import com.maximasoft.silencecut.domain.usecase.ImportAudioUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface InputState {
    data object None : InputState
    data object Importing : InputState
    data class Ready(val info: AudioInfo) : InputState
    data object Unsupported : InputState
}

/**
 * The file the user is working on. Lives in the Application, so "try other settings" from the
 * result screen still finds it, and a shared Uri is copied once even if screens are recreated.
 */
class CurrentInput(private val scope: CoroutineScope, private val importAudio: ImportAudioUseCase) {
    private val _state = MutableStateFlow<InputState>(InputState.None)
    val state: StateFlow<InputState> = _state.asStateFlow()
    private var job: Job? = null

    fun select(uri: Uri) {
        job?.cancel()
        _state.value = InputState.Importing
        job = scope.launch {
            _state.value = try {
                InputState.Ready(importAudio(uri))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("SilenceCut", "import failed", e)
                InputState.Unsupported
            }
        }
    }
}
