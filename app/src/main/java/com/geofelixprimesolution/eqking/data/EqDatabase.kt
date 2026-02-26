package com.geofelixprimesolution.eqking.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [EqProfile::class], version = 1, exportSchema = false)
abstract class EqDatabase : RoomDatabase() {

    abstract fun eqProfileDao(): EqProfileDao

    companion object {
        @Volatile
        private var INSTANCE: EqDatabase? = null

        fun getDatabase(context: Context): EqDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    EqDatabase::class.java,
                    "eq_database"
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}