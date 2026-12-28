package com.tvappstore.tv.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [AppEntity::class, FavoriteEntity::class, SyncStateEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class TvAppStoreDatabase : RoomDatabase() {
    abstract fun appDao(): AppDao

    companion object {
        @Volatile
        private var instance: TvAppStoreDatabase? = null

        fun getInstance(context: Context): TvAppStoreDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    TvAppStoreDatabase::class.java,
                    "tvappstore.db",
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
    }
}