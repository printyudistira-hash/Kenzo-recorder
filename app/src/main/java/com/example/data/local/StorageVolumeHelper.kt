package com.example.data.local

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import java.io.File

enum class StorageKind {
    INTERNAL,
    SD_CARD,
    EXTERNAL_USB,
    CUSTOM_SAF
}

data class DetectedStorageVolume(
    val id: String,
    val label: String,
    val subtitle: String,
    val kind: StorageKind,
    val directoryPath: String?,
    val treeUri: String? = null,
    val mediaStoreVolumeName: String? = null,
    val freeBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val isAvailable: Boolean = true
)

object StorageVolumeHelper {

    const val DEFAULT_VOLUME_ID = "internal_primary"
    const val CUSTOM_SAF_ID = "custom_saf"
    const val APP_FOLDER_NAME = "Kenzo Recorder"

    /**
     * Detects all genuinely mounted, writable storage volumes on this Android device
     * (Internal storage, SD Card, External USB/SSD) using StorageManager + getExternalFilesDirs.
     */
    fun getAvailableVolumes(context: Context, savedSafUri: String? = null): List<DetectedStorageVolume> {
        val result = mutableListOf<DetectedStorageVolume>()
        val storageManager = context.getSystemService(StorageManager::class.java)
        val externalDirs = context.getExternalFilesDirs(Environment.DIRECTORY_MOVIES)
        val seenPaths = mutableSetOf<String>()

        externalDirs.filterNotNull().forEachIndexed { index, dir ->
            val state = try {
                Environment.getExternalStorageState(dir)
            } catch (_: Exception) {
                Environment.MEDIA_UNKNOWN
            }
            if (state != Environment.MEDIA_MOUNTED) return@forEachIndexed

            val targetDir = File(dir, APP_FOLDER_NAME)
            if (!targetDir.exists()) {
                targetDir.mkdirs()
            }
            val canonicalPath = try {
                targetDir.canonicalPath
            } catch (_: Exception) {
                targetDir.absolutePath
            }
            if (!seenPaths.add(canonicalPath)) return@forEachIndexed

            val storageVolume = try {
                storageManager?.getStorageVolume(dir)
            } catch (_: Exception) {
                null
            }

            val isPrimary = storageVolume?.isPrimary ?: (index == 0)
            val isRemovable = storageVolume?.isRemovable ?: (index > 0)
            val desc = try {
                storageVolume?.getDescription(context)?.takeIf { it.isNotBlank() }
            } catch (_: Exception) {
                null
            }

            val kind = when {
                isPrimary && !isRemovable -> StorageKind.INTERNAL
                desc != null && (
                    desc.contains("usb", ignoreCase = true) ||
                        desc.contains("ssd", ignoreCase = true) ||
                        desc.contains("hdd", ignoreCase = true) ||
                        desc.contains("otg", ignoreCase = true) ||
                        desc.contains("drive", ignoreCase = true)
                    ) -> StorageKind.EXTERNAL_USB
                isRemovable -> StorageKind.SD_CARD
                else -> StorageKind.INTERNAL
            }

            val id = if (isPrimary) {
                DEFAULT_VOLUME_ID
            } else {
                val uuid = try {
                    storageVolume?.uuid
                } catch (_: Exception) {
                    null
                }
                "removable_${uuid ?: canonicalPath.hashCode()}"
            }

            val label = when (kind) {
                StorageKind.INTERNAL -> "Penyimpanan Internal"
                StorageKind.SD_CARD -> desc ?: "Kartu SD"
                StorageKind.EXTERNAL_USB -> desc ?: "SSD / USB Eksternal"
                StorageKind.CUSTOM_SAF -> "Folder Kustom"
            }

            val subtitle = when (kind) {
                StorageKind.INTERNAL -> "Movies/$APP_FOLDER_NAME"
                StorageKind.SD_CARD -> "SD Card • $APP_FOLDER_NAME"
                StorageKind.EXTERNAL_USB -> "USB/SSD • $APP_FOLDER_NAME"
                StorageKind.CUSTOM_SAF -> "Folder pilihan pengguna"
            }

            val mediaStoreVol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                try {
                    storageVolume?.mediaStoreVolumeName
                } catch (_: Exception) {
                    null
                }
            } else {
                null
            }

            val (freeBytes, totalBytes) = readStatFs(targetDir)

            result.add(
                DetectedStorageVolume(
                    id = id,
                    label = label,
                    subtitle = subtitle,
                    kind = kind,
                    directoryPath = targetDir.absolutePath,
                    mediaStoreVolumeName = mediaStoreVol,
                    freeBytes = freeBytes,
                    totalBytes = totalBytes,
                    isAvailable = true
                )
            )
        }

        // Fallback if external dirs returned empty (rare restricted environment)
        if (result.isEmpty()) {
            val fallback = File(context.filesDir, "recordings").apply { mkdirs() }
            val (freeBytes, totalBytes) = readStatFs(fallback)
            result.add(
                DetectedStorageVolume(
                    id = DEFAULT_VOLUME_ID,
                    label = "Penyimpanan Internal",
                    subtitle = "Internal Aplikasi",
                    kind = StorageKind.INTERNAL,
                    directoryPath = fallback.absolutePath,
                    freeBytes = freeBytes,
                    totalBytes = totalBytes,
                    isAvailable = true
                )
            )
        }

        // Include extra USB/OTG volumes detected via StorageManager that aren't writable via getExternalFilesDirs
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            storageManager?.storageVolumes?.forEach { vol ->
                if (vol.state != Environment.MEDIA_MOUNTED || vol.isPrimary) return@forEach
                val alreadyListed = result.any { existing ->
                    val existingVol = existing.directoryPath?.let { path ->
                        try {
                            storageManager.getStorageVolume(File(path))
                        } catch (_: Exception) {
                            null
                        }
                    }
                    existingVol?.uuid != null && existingVol.uuid == vol.uuid
                }
                if (!alreadyListed && vol.isRemovable) {
                    val desc = try {
                        vol.getDescription(context)?.takeIf { it.isNotBlank() }
                    } catch (_: Exception) {
                        null
                    } ?: "SSD / USB Eksternal"

                    val volDir = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        try {
                            vol.directory
                        } catch (_: Exception) {
                            null
                        }
                    } else {
                        null
                    }
                    val (freeBytes, totalBytes) = if (volDir != null && volDir.exists()) {
                        readStatFs(volDir)
                    } else {
                        0L to 0L
                    }
                    // Expose with directoryPath = null so UI prompts SAF folder selection for full write access
                    result.add(
                        DetectedStorageVolume(
                            id = "saf_hint_${vol.uuid ?: desc.hashCode()}",
                            label = desc,
                            subtitle = "Ketuk untuk pilih folder di $desc (SAF)",
                            kind = if (desc.contains("sd", ignoreCase = true)) StorageKind.SD_CARD else StorageKind.EXTERNAL_USB,
                            directoryPath = null,
                            freeBytes = freeBytes,
                            totalBytes = totalBytes,
                            isAvailable = true
                        )
                    )
                }
            }
        }

        // Append currently saved custom SAF folder (SD card / USB SSD / custom directory)
        if (!savedSafUri.isNullOrBlank()) {
            val uri = try {
                Uri.parse(savedSafUri)
            } catch (_: Exception) {
                null
            }
            if (uri != null) {
                val hasPermission = context.contentResolver.persistedUriPermissions.any {
                    it.uri == uri && it.isWritePermission
                }
                val folderName = extractReadableTreeName(uri)
                val kind = when {
                    folderName.contains("usb", ignoreCase = true) ||
                        folderName.contains("ssd", ignoreCase = true) -> StorageKind.EXTERNAL_USB
                    folderName.contains("sd", ignoreCase = true) ||
                        uri.toString().matches(Regex(".*[0-9A-F]{4}-[0-9A-F]{4}.*", RegexOption.IGNORE_CASE)) -> StorageKind.SD_CARD
                    else -> StorageKind.CUSTOM_SAF
                }
                result.add(
                    DetectedStorageVolume(
                        id = CUSTOM_SAF_ID,
                        label = "Folder Terpilih ($folderName)",
                        subtitle = if (hasPermission) "Siap digunakan • SAF" else "Izin folder perlu dipilih ulang",
                        kind = kind,
                        directoryPath = null,
                        treeUri = savedSafUri,
                        freeBytes = 0L,
                        totalBytes = 0L,
                        isAvailable = hasPermission
                    )
                )
            }
        }

        return result
    }

    fun resolveActiveVolume(
        context: Context,
        selectedVolumeId: String,
        savedSafUri: String?
    ): DetectedStorageVolume {
        val all = getAvailableVolumes(context, savedSafUri)
        val matched = all.firstOrNull { it.id == selectedVolumeId && it.isAvailable }
        return matched ?: all.first()
    }

    fun extractReadableTreeName(treeUri: Uri): String {
        return try {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val afterColon = docId.substringAfter(":", docId).trim('/')
            when {
                afterColon.isBlank() -> docId.substringBefore(":").ifBlank { "Eksternal" }
                else -> afterColon.substringAfterLast("/")
            }
        } catch (_: Exception) {
            treeUri.lastPathSegment ?: "Folder Kustom"
        }
    }

    fun readStatFs(dir: File): Pair<Long, Long> {
        return try {
            val stat = StatFs(dir.absolutePath)
            stat.availableBytes to stat.totalBytes
        } catch (_: Exception) {
            0L to 0L
        }
    }
}
