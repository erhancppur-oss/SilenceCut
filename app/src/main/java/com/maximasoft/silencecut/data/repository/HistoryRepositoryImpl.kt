package com.maximasoft.silencecut.data.repository

import com.maximasoft.silencecut.data.local.HistoryDao
import com.maximasoft.silencecut.data.local.HistoryEntity
import com.maximasoft.silencecut.domain.model.ProcessResult
import com.maximasoft.silencecut.domain.repository.HistoryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File

/** Keeps the last [KEEP] results; older outputs are deleted from disk with their row. */
class HistoryRepositoryImpl(private val dao: HistoryDao) : HistoryRepository {

    override fun recent(): Flow<List<ProcessResult>> = dao.recent(KEEP).map { list -> list.map { it.toModel() } }

    override suspend fun get(id: Long): ProcessResult? = dao.get(id)?.toModel()

    override suspend fun add(result: ProcessResult): Long {
        val id = dao.insert(
            HistoryEntity(
                displayName = result.displayName,
                outputPath = result.outputPath,
                originalMs = result.originalMs,
                newMs = result.newMs,
                cutCount = result.cutCount,
                sizeBytes = result.sizeBytes,
                createdAt = result.createdAt,
            )
        )
        dao.all().drop(KEEP).forEach { delete(it.id) }
        return id
    }

    override suspend fun delete(id: Long) {
        dao.get(id)?.let { File(it.outputPath).delete() }
        dao.delete(id)
    }

    private fun HistoryEntity.toModel() = ProcessResult(
        id = id,
        displayName = displayName,
        outputPath = outputPath,
        originalMs = originalMs,
        newMs = newMs,
        cutCount = cutCount,
        sizeBytes = sizeBytes,
        createdAt = createdAt,
    )

    private companion object {
        const val KEEP = 15
    }
}
