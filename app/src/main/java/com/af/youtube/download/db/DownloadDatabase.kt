package com.af.youtube.download.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Room database for download history persistence.
 * Version 1: Initial schema with download tracking.
 */
@Database(
    entities = [DownloadEntity::class],
    version = 1,
    exportSchema = false
)
abstract class DownloadDatabase : RoomDatabase() {
    
    abstract fun downloadDao(): DownloadDao
    
    companion object {
        private const val DATABASE_NAME = "af_downloads.db"
        
        @Volatile
        private var INSTANCE: DownloadDatabase? = null
        
        /**
         * Get singleton database instance.
         * Uses double-checked locking for thread safety.
         */
        fun getInstance(context: Context): DownloadDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context).also { INSTANCE = it }
            }
        }
        
        private fun buildDatabase(context: Context): DownloadDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                DownloadDatabase::class.java,
                DATABASE_NAME
            )
                .fallbackToDestructiveMigration() // For v1, acceptable; v2+ should use proper migrations
                .build()
        }
    }
}
