package com.tvappstore.tv.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "apps",
    indices = [
        Index(value = ["package_name"], unique = true),
        Index(value = ["compat_level", "compat_score"]),
        Index(value = ["featured"]),
    ],
)
data class AppEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "package_name") val packageName: String,
    val name: String,
    @ColumnInfo(name = "name_en") val nameEn: String?,
    val summary: String,
    val primaryCategoryId: String,
    val pinyin: String,
    @ColumnInfo(name = "pinyin_initials") val pinyinInitials: String,
    val tags: String,
    val developer: String?,
    @ColumnInfo(name = "compat_level") val compatLevel: String,
    @ColumnInfo(name = "compat_score") val compatScore: Int,
    @ColumnInfo(name = "compat_confidence") val compatConfidence: Double,
    val featured: Boolean,
    @ColumnInfo(name = "raw_json") val rawJson: String,
    @ColumnInfo(name = "updated_at") val updatedAt: String?,
)

@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey @ColumnInfo(name = "app_id") val appId: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(tableName = "sync_state")
data class SyncStateEntity(
    @PrimaryKey val key: String,
    @ColumnInfo(name = "catalog_version") val catalogVersion: Long,
    val etag: String?,
    @ColumnInfo(name = "last_modified") val lastModified: String?,
    @ColumnInfo(name = "last_synced_at") val lastSyncedAt: Long?,
)