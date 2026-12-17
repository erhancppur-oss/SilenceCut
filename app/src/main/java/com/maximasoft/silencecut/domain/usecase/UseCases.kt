package com.maximasoft.silencecut.domain.usecase

import android.net.Uri
import com.maximasoft.silencecut.domain.model.ProcessResult
import com.maximasoft.silencecut.domain.repository.AudioFileRepository
import com.maximasoft.silencecut.domain.repository.HistoryRepository

class ImportAudioUseCase(private val files: AudioFileRepository) {
    suspend operator fun invoke(uri: Uri) = files.import(uri)
}

class SaveOutputUseCase(private val files: AudioFileRepository) {
    suspend operator fun invoke(result: ProcessResult): String =
        files.saveToMusic(java.io.File(result.outputPath), result.displayName)
}

class GetHistoryUseCase(private val history: HistoryRepository) {
    operator fun invoke() = history.recent()
}

class DeleteHistoryUseCase(private val history: HistoryRepository) {
    suspend operator fun invoke(id: Long) = history.delete(id)
}
