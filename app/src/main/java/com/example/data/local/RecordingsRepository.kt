package com.example.data.local

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class StorageInfo(
    val freeBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val usedByRecordingsBytes: Long = 0L
)

class RecordingsRepository(
    private val context: Context,
    private val dao: RecordingDao
) {
    val recordings: Flow<List<RecordingEntity>> = dao.observeAll()

    fun getRecordingsDir(): File {
        val extMovies = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
        val dir = if (extMovies != null) {
            File(extMovies, "RekamLayar")
        } else {
            File(context.filesDir, "recordings")
        }
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun getThumbnailsDir(): File {
        val dir = File(context.cacheDir, "thumbnails")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun createNewOutputFile(baseName: String = Formatters.generateRecordingFileName()): File {
        val safeName = Formatters.sanitizeFileName(baseName)
        var candidate = File(getRecordingsDir(), "$safeName.mp4")
        var counter = 1
        while (candidate.exists()) {
            candidate = File(getRecordingsDir(), "${safeName}_$counter.mp4")
            counter++
        }
        return candidate
    }

    suspend fun registerCompletedRecording(
        file: File,
        width: Int,
        height: Int,
        fps: Int,
        audioSource: String,
        fallbackDurationMs: Long,
        autoExportToGallery: Boolean
    ): RecordingEntity? = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() == 0L) {
            return@withContext null
        }

        val retriever = MediaMetadataRetriever()
        var durationMs = fallbackDurationMs
        var actualWidth = width
        var actualHeight = height
        var thumbPath: String? = null

        try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.takeIf { it > 0L }
                ?.let { durationMs = it }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull()
                ?.takeIf { it > 0 }
                ?.let { actualWidth = it }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull()
                ?.takeIf { it > 0 }
                ?.let { actualHeight = it }

            val frameTimeUs = if (durationMs > 1000L) 500_000L else 0L
            val bitmap = retriever.getFrameAtTime(frameTimeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L)
            if (bitmap != null) {
                val thumbFile = File(getThumbnailsDir(), "${file.nameWithoutExtension}_${System.currentTimeMillis()}.jpg")
                FileOutputStream(thumbFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
                }
                bitmap.recycle()
                thumbPath = thumbFile.absolutePath
            }
        } catch (_: Exception) {
            // Keep fallback metadata if retriever fails on an unusual codec/emulator
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }

        val entity = RecordingEntity(
            displayName = file.nameWithoutExtension,
            filePath = file.absolutePath,
            durationMs = durationMs.coerceAtLeast(0L),
            fileSizeBytes = file.length(),
            width = actualWidth,
            height = actualHeight,
            fps = fps,
            audioSource = audioSource,
            createdAtMs = System.currentTimeMillis(),
            thumbnailPath = thumbPath,
            exportedToGallery = false
        )

        val insertedId = dao.insert(entity)
        val saved = entity.copy(id = insertedId)

        if (autoExportToGallery) {
            val exported = exportToGalleryInternal(saved)
            if (exported) {
                dao.markExported(insertedId)
                return@withContext saved.copy(exportedToGallery = true)
            }
        }
        saved
    }

    suspend fun syncWithDisk() = withContext(Dispatchers.IO) {
        val current = dao.getAllOnce()
        for (item in current) {
            val file = File(item.filePath)
            if (!file.exists() || file.length() == 0L) {
                item.thumbnailPath?.let { File(it).delete() }
                dao.deleteById(item.id)
            } else if (item.thumbnailPath == null || !File(item.thumbnailPath).exists()) {
                generateThumbnailFor(item)
            }
        }
    }

    private suspend fun generateThumbnailFor(item: RecordingEntity) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(item.filePath)
            val bitmap = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return
            val thumbFile = File(getThumbnailsDir(), "${item.displayName}_${item.id}.jpg")
            FileOutputStream(thumbFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
            }
            bitmap.recycle()
            dao.updateThumbnail(item.id, thumbFile.absolutePath)
        } catch (_: Exception) {
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    suspend fun renameRecording(item: RecordingEntity, rawNewName: String): Boolean =
        withContext(Dispatchers.IO) {
            val cleanName = Formatters.sanitizeFileName(rawNewName)
            if (cleanName == item.displayName) return@withContext true
            val oldFile = File(item.filePath)
            if (!oldFile.exists()) return@withContext false

            var target = File(oldFile.parentFile ?: getRecordingsDir(), "$cleanName.mp4")
            var suffix = 1
            while (target.exists() && target.absolutePath != oldFile.absolutePath) {
                target = File(oldFile.parentFile ?: getRecordingsDir(), "${cleanName}_$suffix.mp4")
                suffix++
            }

            val renamed = oldFile.renameTo(target)
            if (renamed) {
                dao.updateNameAndPath(item.id, target.nameWithoutExtension, target.absolutePath)
            }
            renamed
        }

    suspend fun deleteRecording(item: RecordingEntity) = withContext(Dispatchers.IO) {
        File(item.filePath).delete()
        item.thumbnailPath?.let { File(it).delete() }
        dao.deleteById(item.id)
    }

    suspend fun deleteAllRecordings() = withContext(Dispatchers.IO) {
        val all = dao.getAllOnce()
        all.forEach { item ->
            File(item.filePath).delete()
            item.thumbnailPath?.let { File(it).delete() }
        }
        dao.deleteAll()
    }

    suspend fun exportToGallery(item: RecordingEntity): Boolean = withContext(Dispatchers.IO) {
        val ok = exportToGalleryInternal(item)
        if (ok) dao.markExported(item.id)
        ok
    }

    private fun exportToGalleryInternal(item: RecordingEntity): Boolean {
        val source = File(item.filePath)
        if (!source.exists()) return false

        return try {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, "${item.displayName}.mp4")
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Kenzo Recorder")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
            }

            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            }

            val uri = resolver.insert(collection, values) ?: return false
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(source).use { input ->
                    input.copyTo(out)
                }
            } ?: return false

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val doneValues = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                resolver.update(uri, doneValues, null, null)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun getShareUri(item: RecordingEntity): Uri? {
        val file = File(item.filePath)
        if (!file.exists()) return null
        return try {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
        } catch (_: Exception) {
            null
        }
    }

    suspend fun getStorageInfo(): StorageInfo = withContext(Dispatchers.IO) {
        val dir = getRecordingsDir()
        val statFs = try {
            StatFs(dir.absolutePath)
        } catch (_: Exception) {
            StatFs(context.filesDir.absolutePath)
        }
        val freeBytes = statFs.availableBytes
        val totalBytes = statFs.totalBytes
        val usedBytes = dao.getAllOnce().sumOf { it.fileSizeBytes }
        StorageInfo(
            freeBytes = freeBytes,
            totalBytes = totalBytes,
            usedByRecordingsBytes = usedBytes
        )
    }
}
