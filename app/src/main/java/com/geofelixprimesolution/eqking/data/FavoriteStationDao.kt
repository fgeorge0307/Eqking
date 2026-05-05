package com.geofelixprimesolution.eqking.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface FavoriteStationDao {

    @Query("SELECT * FROM favorite_stations ORDER BY addedAt DESC")
    fun getAllFavorites(): Flow<List<FavoriteStation>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(station: FavoriteStation)

    @Query("DELETE FROM favorite_stations WHERE uuid = :uuid")
    suspend fun removeFavoriteByUuid(uuid: String)

    @Query("SELECT EXISTS(SELECT 1 FROM favorite_stations WHERE uuid = :uuid LIMIT 1)")
    fun isFavorite(uuid: String): Flow<Boolean>
}
