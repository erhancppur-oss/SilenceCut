package com.maximasoft.silencecut.data.media

import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.maximasoft.silencecut.core.audio.decoder.AudioDecoder
import com.maximasoft.silencecut.core.audio.decoder.UnsupportedAudioException
import com.maximasoft.silencecut.domain.model.AudioInfo
import com.maximasoft.silencecut.domain.repository.AudioFileRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class AudioFileRepositoryImpl(
    private val context: Context,
    private val decoder: AudioDecoder,
    private val outputExtension: String,
) : AudioFileRepository {

    private val inputDir get() = File(context.cacheDir, "input").apply { mkdirs() }
    private val outputDir get() = File(context.filesDir, "outputs").apply { mkdirs() }

    override suspend fun import(uri: Uri): AudioInfo = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var name: String? = null
        var size = -1L
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val si = c.getColumnIndex(OpenableColumns.SIZE)
                    if (ni >= 0) name = c.getString(ni)
                    if (si >= 0 && !c.isNull(si)) size = c.getLong(si)
                }
            }
        }
        val displayName = name ?: uri.lastPathSegment?.substringAfterLast('/') ?: "audio"
        val ext = displayName.substringAfterLast('.', "").lowercase().takeIf { it.length in 2..4 }
            ?: MimeTypeMap.getSingleton().getExtensionFromMimeType(resolver.getType(uri)) ?: "audio"

        // Shared/picked Uris can lose their grant: work on our own copy.
        inputDir.listFiles()?.forEach { it.delete() }
        val local = File(inputDir, "source.$ext")
        val input = resolver.openInputStream(uri) ?: throw UnsupportedAudioException("Cannot read the file")
        input.use { ins -> local.outputStream().use { ins.copyTo(it, 256 * 1024) } }
        if (size <= 0) size = local.length()

        var durationUs = decoder.probeDurationUs(local) // also checks there is an audio track
        if (durationUs <= 0) {
            durationUs = runCatching {
                MediaMetadataRetriever().run {
                    try {
                        setDataSource(local.path)
                        extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong()?.times(1000) ?: 0L
                    } finally { release() }
                }
            }.getOrDefault(0L)
        }
        AudioInfo(displayName, size, durationUs / 1000, local)
    }

    override fun newOutputFile(displayName: String): File {
        val base = displayName.substringBeforeLast('.').replace(Regex("[\\\\/:*?\"<>|]"), "_").take(60)
        return File(outputDir, "$base-silencecut-${System.currentTimeMillis()}.$outputExtension")
    }

    override suspend fun saveToMusic(file: File, displayName: String): String = withContext(Dispatchers.IO) {
        val name = displayName.substringBeforeLast('.') + "-silencecut." + file.extension
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, name)
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
            put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/$FOLDER")
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val target = resolver.insert(collection, values) ?: error("MediaStore insert failed")
        try {
            resolver.openOutputStream(target)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
            values.clear()
            values.put(MediaStore.Audio.Media.IS_PENDING, 0)
            resolver.update(target, values, null, null)
        } catch (e: Exception) {
            resolver.delete(target, null, null)
            throw e
        }
        "${Environment.DIRECTORY_MUSIC}/$FOLDER/$name"
    }

    override fun shareUri(file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.files", file)

    private companion object {
        const val FOLDER = "SilenceCut"
    }
}
