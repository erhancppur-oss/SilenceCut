package com.maximasoft.silencecut.ui.result

import android.media.MediaPlayer
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maximasoft.silencecut.App
import com.maximasoft.silencecut.core.util.InputState
import com.maximasoft.silencecut.domain.model.ProcessResult
import com.maximasoft.silencecut.domain.usecase.SaveOutputUseCase
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class PlayerState(val playing: Boolean = false, val positionMs: Int = 0, val durationMs: Int = 0)

sealed interface SaveState {
    data object Idle : SaveState
    data object Saving : SaveState
    data class Saved(val path: String) : SaveState
    data object Failed : SaveState
}

class ResultViewModel(private val app: App, private val id: Long) : ViewModel() {
    private val saveOutput = SaveOutputUseCase(app.audioFiles)

    private val _result = MutableStateFlow<ProcessResult?>(null)
    val result: StateFlow<ProcessResult?> = _result.asStateFlow()
    private val _missing = MutableStateFlow(false)
    val missing: StateFlow<Boolean> = _missing.asStateFlow()
    private val _player = MutableStateFlow(PlayerState())
    val player: StateFlow<PlayerState> = _player.asStateFlow()
    private val _save = MutableStateFlow<SaveState>(SaveState.Idle)
    val save: StateFlow<SaveState> = _save.asStateFlow()

    /** "Try other settings" makes sense only while the source copy is still around. */
    val canRetry: Boolean get() = app.input.state.value is InputState.Ready

    private var mp: MediaPlayer? = null
    private var ticker: Job? = null

    init {
        viewModelScope.launch {
            val r = app.history.get(id)
            if (r == null || !File(r.outputPath).exists()) { _missing.value = true; return@launch }
            _result.value = r
            _player.value = PlayerState(durationMs = r.newMs.toInt())
        }
    }

    fun togglePlay() {
        val r = _result.value ?: return
        val p = mp ?: runCatching {
            MediaPlayer().apply {
                setDataSource(r.outputPath)
                prepare()
                setOnCompletionListener {
                    seekTo(0)
                    _player.update { it.copy(playing = false, positionMs = 0) }
                    ticker?.cancel()
                }
            }.also { mp = it; _player.update { s -> s.copy(durationMs = it.duration) } }
        }.getOrNull() ?: return
        if (p.isPlaying) pause() else {
            p.start()
            _player.update { it.copy(playing = true) }
            ticker?.cancel()
            ticker = viewModelScope.launch {
                while (isActive) {
                    _player.update { it.copy(positionMs = p.currentPosition) }
                    delay(200)
                }
            }
        }
    }

    fun pause() {
        val p = mp ?: return
        if (p.isPlaying) p.pause()
        ticker?.cancel()
        _player.update { it.copy(playing = false, positionMs = p.currentPosition) }
    }

    fun seekTo(ms: Int) {
        mp?.seekTo(ms)
        _player.update { it.copy(positionMs = ms) }
    }

    fun saveToMusic() {
        val r = _result.value ?: return
        if (_save.value is SaveState.Saving) return
        _save.value = SaveState.Saving
        viewModelScope.launch {
            _save.value = runCatching { SaveState.Saved(saveOutput(r)) }.getOrElse { SaveState.Failed }
        }
    }

    fun shareUri() = _result.value?.let { app.audioFiles.shareUri(File(it.outputPath)) }

    override fun onCleared() {
        ticker?.cancel()
        mp?.release()
        mp = null
    }
}
