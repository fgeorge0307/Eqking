package com.geofelixprimesolution.eqking.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface EqProfileDao {
    @Query("SELECT * FROM eq_profiles ORDER BY name ASC")
    fun getAllProfiles(): Flow<List<EqProfile>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfile(profile: EqProfile)

    @Delete
    suspend fun deleteProfile(profile: EqProfile)

    @Query("SELECT * FROM eq_profiles WHERE name = :name LIMIT 1")
    suspend fun getProfileByName(name: String): EqProfile?
}