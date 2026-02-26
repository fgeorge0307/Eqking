package com.geofelixprimesolution.eqking.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "eq_profiles")
data class EqProfile(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val isSpatialAudioEnabled: Boolean,
    // Store the 8 bands as individual floats for simplicity instead of TypeConverters
    val band0: Float,
    val band1: Float,
    val band2: Float,
    val band3: Float,
    val band4: Float,
    val band5: Float,
    val band6: Float,
    val band7: Float
)