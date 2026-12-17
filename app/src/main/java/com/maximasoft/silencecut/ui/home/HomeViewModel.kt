package com.maximasoft.silencecut.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maximasoft.silencecut.App
import com.maximasoft.silencecut.domain.model.ProcessResult
import com.maximasoft.silencecut.domain.usecase.DeleteHistoryUseCase
import com.maximasoft.silencecut.domain.usecase.GetHistoryUseCase
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class HomeViewModel(app: App) : ViewModel() {
    private val deleteHistory = DeleteHistoryUseCase(app.history)

    val history: StateFlow<List<ProcessResult>?> = GetHistoryUseCase(app.history)()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun exists(item: ProcessResult) = File(item.outputPath).exists()

    fun delete(item: ProcessResult) {
        viewModelScope.launch { deleteHistory(item.id) }
    }
}
