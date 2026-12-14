package dev.glypher.data

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Scenes and profiles are stored as their `.glyph` JSON (the canonical format) plus a few indexed
 * columns for listing. Keeping JSON as the source of truth means the export format and the storage
 * format never drift apart; schema evolution happens in the JSON model with lenient decoding.
 */
@Entity(tableName = "scenes")
data class SceneEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String,
    /** Scene JSON (GlyphJson.encodeScene). */
    val json: String,
    /** First frame rendered at t=0 (169 bytes) for fast library thumbnails. */
    val thumbnail: ByteArray?,
    @ColumnInfo(name = "built_in") val builtIn: Boolean,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
) {
    override fun equals(other: Any?) = other is SceneEntity && other.id == id && other.json == json && other.updatedAt == updatedAt
    override fun hashCode() = id.hashCode()
}

@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    /** Profile JSON including its ordered rules (GlyphJson.encodeProfile). */
    val json: String,
    val position: Int,
    @ColumnInfo(name = "built_in") val builtIn: Boolean,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Dao
interface SceneDao {
    @Query("SELECT * FROM scenes ORDER BY built_in DESC, name COLLATE NOCASE")
    fun observeAll(): Flow<List<SceneEntity>>

    @Query("SELECT * FROM scenes WHERE id = :id")
    suspend fun get(id: String): SceneEntity?

    @Query("SELECT * FROM scenes")
    suspend fun getAll(): List<SceneEntity>

    @Upsert
    suspend fun upsert(scene: SceneEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfMissing(scenes: List<SceneEntity>)

    @Query("DELETE FROM scenes WHERE id = :id AND built_in = 0")
    suspend fun delete(id: String)
}

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profiles ORDER BY position")
    fun observeAll(): Flow<List<ProfileEntity>>

    @Query("SELECT * FROM profiles WHERE id = :id")
    suspend fun get(id: String): ProfileEntity?

    @Upsert
    suspend fun upsert(profile: ProfileEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfMissing(profiles: List<ProfileEntity>)

    @Query("DELETE FROM profiles WHERE id = :id AND built_in = 0")
    suspend fun delete(id: String)
}

@Database(entities = [SceneEntity::class, ProfileEntity::class], version = 1, exportSchema = true)
abstract class GlypherDatabase : RoomDatabase() {
    abstract fun scenes(): SceneDao
    abstract fun profiles(): ProfileDao

    companion object {
        fun create(context: Context): GlypherDatabase =
            Room.databaseBuilder(context.applicationContext, GlypherDatabase::class.java, "glypher.db").build()
    }
}
