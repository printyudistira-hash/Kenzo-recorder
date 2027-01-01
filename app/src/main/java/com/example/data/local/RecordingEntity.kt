package com.example.data.local

import android.net.Uri
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.io.File

@Entity(tableName = "recordings")
data class RecordingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val displayName: String,
    val filePath: String,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val width: Int,
    val height: Int,
    val fps: Int,
    val audioSource: String,
    val createdAtMs: Long,
    val thumbnailPath: String? = null,
    val exportedToGallery: Boolean = false,
    val galleryUri: String? = null,
    val safUri: String? = null,
    val storageLabel: String = "Penyimpanan Internal"
) {
    /**
     * Resolves the single authoritative playback/edit URI regardless of whether
     * the recording lives in MediaStore Gallery, a custom SAF folder (SD/SSD),
     * or a direct app storage file.
     */
    fun resolveMediaUri(): Uri? {
        if (filePath.isNotBlank()) {
            val file = File(filePath)
            if (file.exists() && file.length() > 0L) {
                return Uri.fromFile(file)
            }
        }
        if (!galleryUri.isNullOrBlank()) {
            return Uri.parse(galleryUri)
        }
        if (!safUri.isNullOrBlank()) {
            return Uri.parse(safUri)
        }
        return null
    }
}
