package com.geofelixprimesolution.eqking.audio

interface IAudioEffectsProvider {
    fun attachToSession(sessionId: Int)
    fun detachFromSession(sessionId: Int)
    fun setEqBandLevel(bandIndex: Int, gainDb: Float)
    fun setMasterGain(gainDb: Float)
    fun setSpatialAudio(enabled: Boolean)
    fun isSpatializerAvailable(): Boolean
    fun isSpatializerEnabled(): Boolean
    fun setGlobalEqEnabled(enabled: Boolean)
    fun setBassBoost(enabled: Boolean, strength: Short)
    fun setReverberation(enabled: Boolean, preset: Short)
    fun setLimiter(enabled: Boolean, thresholdDb: Float)
    fun setChannelBalance(balance: Float)
    fun release()
}
