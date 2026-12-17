package com.maximasoft.silencecut.domain.model

/** One finished job, as kept in the history list. */
data class ProcessResult(
    val id: Long,
    val displayName: String,
    val outputPath: String,
    val originalMs: Long,
    val newMs: Long,
    val cutCount: Int,
    val sizeBytes: Long,
    val createdAt: Long,
) {
    val savedMs: Long get() = (originalMs - newMs).coerceAtLeast(0)
    val savedPercent: Int get() = if (originalMs <= 0) 0 else ((savedMs * 100.0) / originalMs).toInt()
}
