package com.geofelixprimesolution.eqking.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [EqProfile::class, PlaylistEntity::class, PlaylistTrackEntity::class, FavoriteStation::class],
    version = 3,
    exportSchema = false
)
abstract class EqDatabase : RoomDatabase() {

    abstract fun eqProfileDao(): EqProfileDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun favoriteStationDao(): FavoriteStationDao

    companion object {
        @Volatile
        private var INSTANCE: EqDatabase? = null

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `favorite_stations` (
                        `uuid` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `streamUrl` TEXT NOT NULL,
                        `faviconUrl` TEXT NOT NULL,
                        `tags` TEXT NOT NULL,
                        `country` TEXT NOT NULL,
                        `countryCode` TEXT NOT NULL,
                        `codec` TEXT NOT NULL,
                        `bitrate` INTEGER NOT NULL,
                        `addedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`uuid`)
                    )"""
                )
            }
        }

        fun getDatabase(context: Context): EqDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    EqDatabase::class.java,
                    "eq_database"
                )
                    .addMigrations(MIGRATION_2_3)
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}