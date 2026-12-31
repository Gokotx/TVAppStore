package com.tvappstore.tv.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {
    @Query("SELECT * FROM apps ORDER BY featured DESC, compat_level ASC, compat_score DESC, name ASC")
    fun observeAllApps(): Flow<List<AppEntity>>

    @Query("SELECT * FROM apps WHERE id = :id LIMIT 1")
    fun observeAppById(id: String): Flow<AppEntity?>

    @Query("SELECT COUNT(*) FROM apps")
    suspend fun countApps(): Int

    @Query("SELECT * FROM apps")
    suspend fun getAllApps(): List<AppEntity>

    @Query(
        """
        SELECT * FROM apps
        WHERE name LIKE '%' || :query || '%'
           OR IFNULL(name_en, '') LIKE '%' || :query || '%'
           OR pinyin LIKE '%' || :query || '%'
           OR pinyin_initials LIKE '%' || :query || '%'
           OR package_name LIKE '%' || :query || '%'
           OR tags LIKE '%' || :query || '%'
           OR summary LIKE '%' || :query || '%'
        ORDER BY featured DESC, compat_score DESC
        """
    )
    fun searchAppsLocal(query: String): Flow<List<AppEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertApps(apps: List<AppEntity>)

    @Query("DELETE FROM apps")
    suspend fun clearApps()

    @Transaction
    suspend fun replaceCatalogApps(apps: List<AppEntity>) {
        clearApps()
        upsertApps(apps)
    }

    @Query("SELECT app_id FROM favorites")
    fun observeFavoriteIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(favorite: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE app_id = :appId")
    suspend fun removeFavorite(appId: String)

    @Query("SELECT * FROM sync_state WHERE key = :key LIMIT 1")
    suspend fun getSyncState(key: String = "default"): SyncStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSyncState(state: SyncStateEntity)
}