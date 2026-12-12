package com.example.core.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "custom_presets")
data class CustomPresetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String,
    val paramsJson: String,
    val createdAtMs: Long
)

@Entity(tableName = "edit_projects")
data class EditProjectEntity(
    @PrimaryKey val id: String,
    val sourceUri: String,
    val title: String,
    val presetId: String?,
    val paramsJson: String,
    val rotationDeg: Float,
    val updatedAtMs: Long
)

@Entity(tableName = "ai_job_history")
data class AiJobHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val engineName: String,
    val modeLabel: String,
    val isCloud: Boolean,
    val status: String,
    val summary: String,
    val createdAtMs: Long
)

@Entity(tableName = "favorites")
data class FavoriteItemEntity(
    @PrimaryKey val key: String, // e.g. "mode:mode_night", "style:cin_teal_orange", "media:content://..."
    val itemType: String,
    val createdAtMs: Long
)

@Entity(tableName = "imported_media")
data class ImportedMediaEntity(
    @PrimaryKey val uriString: String,
    val displayName: String,
    val mimeType: String,
    val isTrashed: Boolean = false,
    val addedAtMs: Long
)

@Dao
interface NexCamDao {
    @Query("SELECT * FROM custom_presets ORDER BY createdAtMs DESC")
    fun observeCustomPresets(): Flow<List<CustomPresetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomPreset(preset: CustomPresetEntity)

    @Query("DELETE FROM custom_presets WHERE id = :id")
    suspend fun deleteCustomPreset(id: String)

    @Query("SELECT * FROM edit_projects ORDER BY updatedAtMs DESC")
    fun observeEditProjects(): Flow<List<EditProjectEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEditProject(project: EditProjectEntity)

    @Query("SELECT * FROM ai_job_history ORDER BY createdAtMs DESC LIMIT 50")
    fun observeAiHistory(): Flow<List<AiJobHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAiJob(job: AiJobHistoryEntity)

    @Query("DELETE FROM ai_job_history WHERE id = :id")
    suspend fun deleteAiJob(id: Long)

    @Query("DELETE FROM ai_job_history")
    suspend fun clearAiHistory()

    @Query("SELECT * FROM favorites")
    fun observeFavorites(): Flow<List<FavoriteItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(item: FavoriteItemEntity)

    @Query("DELETE FROM favorites WHERE key = :key")
    suspend fun removeFavorite(key: String)

    @Query("SELECT * FROM imported_media ORDER BY addedAtMs DESC")
    fun observeImportedMedia(): Flow<List<ImportedMediaEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertImportedMedia(media: ImportedMediaEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertImportedIfAbsent(media: ImportedMediaEntity)

    @Query("UPDATE imported_media SET isTrashed = :trashed WHERE uriString = :uri")
    suspend fun setMediaTrashed(uri: String, trashed: Boolean)

    @Query("DELETE FROM imported_media WHERE uriString = :uri")
    suspend fun deleteImportedMedia(uri: String)
}

@Database(
    entities = [
        CustomPresetEntity::class,
        EditProjectEntity::class,
        AiJobHistoryEntity::class,
        FavoriteItemEntity::class,
        ImportedMediaEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class NexCamDatabase : RoomDatabase() {
    abstract fun dao(): NexCamDao

    companion object {
        @Volatile
        private var INSTANCE: NexCamDatabase? = null

        fun getInstance(context: Context): NexCamDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NexCamDatabase::class.java,
                    "nexcam_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
