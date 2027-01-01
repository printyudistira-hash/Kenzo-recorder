package com.example.data.local

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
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
    val usedByRecordingsBytes: Long = 0L,
    val activeLabel: String = "Penyimpanan Internal"
)

class RecordingsRepository(
    private val context: Context,
    private val dao: RecordingDao
) {
    val recordings: Flow<List<RecordingEntity>> = dao.observeAll()

    suspend fun getRecordingById(id: Long): RecordingEntity? = withContext(Dispatchers.IO) {
        dao.getById(id)
    }

    fun getRecordingsDir(targetVolume: DetectedStorageVolume? = null): File {
        val explicitPath = targetVolume?.directoryPath
        if (!explicitPath.isNullOrBlank()) {
            val volDir = File(explicitPath)
            if (volDir.exists() || volDir.mkdirs()) {
                return volDir
            }
        }
        val extMovies = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
        val dir = if (extMovies != null) {
            File(extMovies, StorageVolumeHelper.APP_FOLDER_NAME)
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

    fun createNewOutputFile(
        baseName: String = Formatters.generateRecordingFileName(),
        targetVolume: DetectedStorageVolume? = null
    ): File {
        val safeName = Formatters.sanitizeFileName(baseName)
        val dir = getRecordingsDir(targetVolume)
        var candidate = File(dir, "$safeName.mp4")
        var counter = 1
        while (candidate.exists()) {
            candidate = File(dir, "${safeName}_$counter.mp4")
            counter++
        }
        return candidate
    }

    /**
     * Registers a completed recording using a SINGLE authoritative copy on Android 10+:
     * 1) If a custom SAF folder (SD Card / External SSD) is selected -> move to SAF, delete local temp.
     * 2) Else if autoExportToGallery is enabled -> move to MediaStore Gallery, delete local temp.
     * 3) Else keep the single app-private local file.
     */
    suspend fun registerCompletedRecording(
        file: File,
        width: Int,
        height: Int,
        fps: Int,
        audioSource: String,
        fallbackDurationMs: Long,
        autoExportToGallery: Boolean,
        targetVolume: DetectedStorageVolume? = null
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
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }

        val fileSize = file.length()
        val displayName = file.nameWithoutExtension
        val storageLabel = targetVolume?.label ?: inferStorageLabel(file)

        val entity = RecordingEntity(
            displayName = displayName,
            filePath = file.absolutePath,
            durationMs = durationMs.coerceAtLeast(0L),
            fileSizeBytes = fileSize,
            width = actualWidth,
            height = actualHeight,
            fps = fps,
            audioSource = audioSource,
            createdAtMs = System.currentTimeMillis(),
            thumbnailPath = thumbPath,
            exportedToGallery = false,
            galleryUri = null,
            safUri = null,
            storageLabel = storageLabel
        )

        val insertedId = dao.insert(entity)
        val saved = entity.copy(id = insertedId)

        // Priority 1: Custom SAF folder (External SSD / SD Card) -> single copy inside SAF
        if (targetVolume?.treeUri != null) {
            val safCreated = copyToSafTree(file, Uri.parse(targetVolume.treeUri))
            if (safCreated != null && isUriReadable(safCreated)) {
                dao.moveToSafOnly(insertedId, safCreated.toString())
                try {
                    file.delete()
                } catch (_: Exception) {
                }
                return@withContext saved.copy(
                    filePath = "",
                    safUri = safCreated.toString()
                )
            }
        }

        // Priority 2: Move directly into MediaStore Gallery (zero duplicate copy on API 29+)
        if (autoExportToGallery) {
            val exportedUri = exportToGalleryInternal(saved, targetVolume?.mediaStoreVolumeName)
            if (exportedUri != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && isUriReadable(exportedUri)) {
                    dao.moveToGalleryOnly(insertedId, exportedUri.toString())
                    try {
                        file.delete()
                    } catch (_: Exception) {
                    }
                    return@withContext saved.copy(
                        filePath = "",
                        exportedToGallery = true,
                        galleryUri = exportedUri.toString()
                    )
                } else {
                    dao.markExported(insertedId, exportedUri.toString())
                    return@withContext saved.copy(
                        exportedToGallery = true,
                        galleryUri = exportedUri.toString()
                    )
                }
            }
        }

        saved
    }

    private fun isUriReadable(uri: Uri): Boolean {
        return try {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { fd ->
                fd.length != 0L
            } ?: false
        } catch (_: Exception) {
            false
        }
    }

    private fun inferStorageLabel(file: File): String {
        return try {
            val storageManager = context.getSystemService(android.os.storage.StorageManager::class.java)
            val vol = storageManager?.getStorageVolume(file)
            when {
                vol == null || vol.isPrimary -> "Penyimpanan Internal"
                else -> vol.getDescription(context)?.takeIf { it.isNotBlank() } ?: "Kartu SD / Eksternal"
            }
        } catch (_: Exception) {
            "Penyimpanan Internal"
        }
    }

    private fun copyToSafTree(sourceFile: File, treeUri: Uri): Uri? {
        return try {
            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
            val targetUri = DocumentsContract.createDocument(
                context.contentResolver,
                parentUri,
                "video/mp4",
                sourceFile.name
            ) ?: return null
            context.contentResolver.openOutputStream(targetUri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out)
                }
            } ?: return null
            targetUri
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Two-way sync: removes stale database records whose underlying file,
     * MediaStore Gallery entry, or SAF document was deleted externally.
     */
    suspend fun syncWithDisk() = withContext(Dispatchers.IO) {
        val current = dao.getAllOnce()
        for (item in current) {
            val localOk = item.filePath.isNotBlank() && File(item.filePath).let { it.exists() && it.length() > 0L }
            val galleryOk = !item.galleryUri.isNullOrBlank() && isUriReadable(Uri.parse(item.galleryUri))
            val safOk = !item.safUri.isNullOrBlank() && isUriReadable(Uri.parse(item.safUri))

            if (!localOk && !galleryOk && !safOk) {
                item.thumbnailPath?.let {
                    try {
                        File(it).delete()
                    } catch (_: Exception) {
                    }
                }
                dao.deleteById(item.id)
            } else if (item.thumbnailPath == null || !File(item.thumbnailPath).exists()) {
                generateThumbnailFor(item)
            }
        }
    }

    private suspend fun generateThumbnailFor(item: RecordingEntity) {
        val uri = item.resolveMediaUri() ?: return
        val retriever = MediaMetadataRetriever()
        try {
            if (uri.scheme == "file" && uri.path != null) {
                retriever.setDataSource(uri.path)
            } else {
                retriever.setDataSource(context, uri)
            }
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

            var newFilePath = item.filePath
            var renamedAny = false

            if (item.filePath.isNotBlank()) {
                val oldFile = File(item.filePath)
                if (oldFile.exists()) {
                    var target = File(oldFile.parentFile ?: getRecordingsDir(), "$cleanName.mp4")
                    var suffix = 1
                    while (target.exists() && target.absolutePath != oldFile.absolutePath) {
                        target = File(oldFile.parentFile ?: getRecordingsDir(), "${cleanName}_$suffix.mp4")
                        suffix++
                    }
                    if (oldFile.renameTo(target)) {
                        newFilePath = target.absolutePath
                        renamedAny = true
                    }
                }
            }

            if (!item.galleryUri.isNullOrBlank()) {
                try {
                    val values = ContentValues().apply {
                        put(MediaStore.Video.Media.DISPLAY_NAME, "$cleanName.mp4")
                    }
                    val updated = context.contentResolver.update(Uri.parse(item.galleryUri), values, null, null)
                    if (updated > 0) renamedAny = true
                } catch (_: Exception) {
                }
            }

            if (!item.safUri.isNullOrBlank()) {
                try {
                    DocumentsContract.renameDocument(
                        context.contentResolver,
                        Uri.parse(item.safUri),
                        "$cleanName.mp4"
                    )
                    renamedAny = true
                } catch (_: Exception) {
                }
            }

            if (renamedAny) {
                dao.updateNameAndPath(item.id, cleanName, newFilePath)
            }
            renamedAny
        }

    suspend fun deleteRecordingById(id: Long) = withContext(Dispatchers.IO) {
        val item = dao.getById(id) ?: return@withContext
        deleteRecording(item)
    }

    suspend fun deleteRecording(item: RecordingEntity) = withContext(Dispatchers.IO) {
        if (item.filePath.isNotBlank()) {
            try {
                File(item.filePath).delete()
            } catch (_: Exception) {
            }
        }
        item.thumbnailPath?.let {
            try {
                File(it).delete()
            } catch (_: Exception) {
            }
        }
        item.galleryUri?.let { uriStr ->
            try {
                context.contentResolver.delete(Uri.parse(uriStr), null, null)
            } catch (_: Exception) {
            }
        }
        item.safUri?.let { uriStr ->
            try {
                DocumentsContract.deleteDocument(context.contentResolver, Uri.parse(uriStr))
            } catch (_: Exception) {
            }
        }
        dao.deleteById(item.id)
    }

    suspend fun deleteAllRecordings() = withContext(Dispatchers.IO) {
        val all = dao.getAllOnce()
        all.forEach { deleteRecording(it) }
    }

    suspend fun exportToGallery(item: RecordingEntity): Boolean = withContext(Dispatchers.IO) {
        if (!item.galleryUri.isNullOrBlank() && isUriReadable(Uri.parse(item.galleryUri))) {
            return@withContext true
        }
        val uri = exportToGalleryInternal(item, null)
        if (uri != null) {
            dao.markExported(item.id, uri.toString())
            true
        } else {
            false
        }
    }

    private fun exportToGalleryInternal(
        item: RecordingEntity,
        preferredVolumeName: String?
    ): Uri? {
        val sourceUri = item.resolveMediaUri() ?: return null

        return try {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, "${item.displayName}.mp4")
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(
                        MediaStore.Video.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_MOVIES}/${StorageVolumeHelper.APP_FOLDER_NAME}"
                    )
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
            }

            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val volNames = try {
                    MediaStore.getExternalVolumeNames(context)
                } catch (_: Exception) {
                    emptySet()
                }
                val chosenVol = when {
                    preferredVolumeName != null && volNames.contains(preferredVolumeName) -> preferredVolumeName
                    else -> MediaStore.VOLUME_EXTERNAL_PRIMARY
                }
                MediaStore.Video.Media.getContentUri(chosenVol)
            } else {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            }

            val targetUri = resolver.insert(collection, values) ?: return null
            val copied = resolver.openOutputStream(targetUri)?.use { out ->
                val inputStream = if (sourceUri.scheme == "file" && sourceUri.path != null) {
                    FileInputStream(File(sourceUri.path!!))
                } else {
                    resolver.openInputStream(sourceUri)
                }
                inputStream?.use { input ->
                    input.copyTo(out)
                    true
                } ?: false
            } ?: false

            if (!copied) {
                resolver.delete(targetUri, null, null)
                return null
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val doneValues = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                resolver.update(targetUri, doneValues, null, null)
            }
            targetUri
        } catch (_: Exception) {
            null
        }
    }

    fun getShareUri(item: RecordingEntity): Uri? {
        if (!item.galleryUri.isNullOrBlank()) {
            val uri = Uri.parse(item.galleryUri)
            if (isUriReadable(uri)) return uri
        }
        if (!item.safUri.isNullOrBlank()) {
            val uri = Uri.parse(item.safUri)
            if (isUriReadable(uri)) return uri
        }
        if (item.filePath.isNotBlank()) {
            val file = File(item.filePath)
            if (file.exists()) {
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
        }
        return null
    }

    suspend fun getStorageInfo(activeVolume: DetectedStorageVolume? = null): StorageInfo =
        withContext(Dispatchers.IO) {
            val dir = getRecordingsDir(activeVolume)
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
                usedByRecordingsBytes = usedBytes,
                activeLabel = activeVolume?.label ?: "Penyimpanan Internal"
            )
        }
}
