package com.geofelixprimesolution.eqking.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.geofelixprimesolution.eqking.network.RadioStation

@Entity(tableName = "favorite_stations")
data class FavoriteStation(
    @PrimaryKey val uuid: String,
    val name: String,
    val streamUrl: String,
    val faviconUrl: String,
    val tags: String,       // comma-separated string
    val country: String,
    val countryCode: String,
    val codec: String,
    val bitrate: Int,
    val addedAt: Long = System.currentTimeMillis()
)

fun FavoriteStation.toRadioStation() = RadioStation(
    uuid = uuid,
    name = name,
    streamUrl = streamUrl,
    faviconUrl = faviconUrl,
    tags = tags.split(",").map { it.trim() }.filter { it.isNotEmpty() },
    country = country,
    countryCode = countryCode,
    codec = codec,
    bitrate = bitrate,
    isOnline = true,
    clickCount = 0
)

fun RadioStation.toFavoriteStation() = FavoriteStation(
    uuid = uuid,
    name = name,
    streamUrl = streamUrl,
    faviconUrl = faviconUrl,
    tags = tags.joinToString(","),
    country = country,
    countryCode = countryCode,
    codec = codec,
    bitrate = bitrate
)
