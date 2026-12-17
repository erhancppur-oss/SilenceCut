package com.maximasoft.silencecut.domain.model

import java.io.File

/** A picked/shared file after it was copied into the app's cache. */
data class AudioInfo(
    val displayName: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val localFile: File,
)
