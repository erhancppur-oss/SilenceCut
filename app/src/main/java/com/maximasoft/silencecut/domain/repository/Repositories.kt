package com.maximasoft.silencecut.domain.repository

import android.net.Uri
import com.maximasoft.silencecut.domain.model.AudioInfo
import com.maximasoft.silencecut.domain.model.ProcessResult
import kotlinx.coroutines.flow.Flow
import java.io.File

interface AudioFileRepository {
    /** Copies the file into the cache (share grants can expire) and reads its name, size and length. */
    suspend fun import(uri: Uri): AudioInfo
    /** A fresh, empty file for an output. */
    fun newOutputFile(displayName: String): File
    /** Copies an output into Music/SilenceCut. Returns the public name it got. */
    suspend fun saveToMusic(file: File, displayName: String): String
    /** content:// Uri other apps can read (share sheet). */
    fun shareUri(file: File): Uri
}

interface HistoryRepository {
    fun recent(): Flow<List<ProcessResult>>
    suspend fun get(id: Long): ProcessResult?
    suspend fun add(result: ProcessResult): Long
    suspend fun delete(id: Long)
}
