package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RecordingDao {
    @Query("SELECT * FROM recordings ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<RecordingEntity>>

    @Query("SELECT * FROM recordings ORDER BY createdAtMs DESC")
    suspend fun getAllOnce(): List<RecordingEntity>

    @Query("SELECT * FROM recordings WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): RecordingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: RecordingEntity): Long

    @Query("UPDATE recordings SET displayName = :newName, filePath = :newPath WHERE id = :id")
    suspend fun updateNameAndPath(id: Long, newName: String, newPath: String)

    @Query("UPDATE recordings SET thumbnailPath = :thumbPath WHERE id = :id")
    suspend fun updateThumbnail(id: Long, thumbPath: String)

    @Query("UPDATE recordings SET exportedToGallery = 1, galleryUri = :galleryUri WHERE id = :id")
    suspend fun markExported(id: Long, galleryUri: String?)

    @Query("UPDATE recordings SET filePath = '', safUri = :safUri WHERE id = :id")
    suspend fun moveToSafOnly(id: Long, safUri: String)

    @Query("UPDATE recordings SET filePath = '', exportedToGallery = 1, galleryUri = :galleryUri WHERE id = :id")
    suspend fun moveToGalleryOnly(id: Long, galleryUri: String)

    @Query("DELETE FROM recordings WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM recordings")
    suspend fun deleteAll()
}
