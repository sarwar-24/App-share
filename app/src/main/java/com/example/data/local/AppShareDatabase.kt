package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.model.SharedLinkEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SharedLinkDao {
    @Query("SELECT * FROM shared_links ORDER BY createdAtMs DESC")
    fun observeAllLinks(): Flow<List<SharedLinkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLink(link: SharedLinkEntity): Long

    @Query("DELETE FROM shared_links WHERE id = :id")
    suspend fun deleteLinkById(id: Long)

    @Query("DELETE FROM shared_links WHERE (expiresAtMs IS NOT NULL AND expiresAtMs <= :nowMs) OR isManuallyStopped = 1")
    suspend fun deleteExpiredLinks(nowMs: Long)

    @Query("UPDATE shared_links SET downloadCount = downloadCount + 1 WHERE localToken = :token")
    suspend fun incrementDownloadCountByToken(token: String)

    @Query("UPDATE shared_links SET isManuallyStopped = 1 WHERE shareMode = 'LOCAL_WIFI' AND isManuallyStopped = 0")
    suspend fun markAllLocalLinksStopped()

    @Query("UPDATE shared_links SET lastCheckAlive = :alive WHERE id = :id")
    suspend fun updateLinkAliveStatus(id: Long, alive: Boolean)
}

@Database(
    entities = [SharedLinkEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class AppShareDatabase : RoomDatabase() {
    abstract fun sharedLinkDao(): SharedLinkDao

    companion object {
        @Volatile
        private var INSTANCE: AppShareDatabase? = null

        fun getInstance(context: Context): AppShareDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppShareDatabase::class.java,
                    "app_share_db",
                ).build().also { INSTANCE = it }
            }
        }
    }
}
