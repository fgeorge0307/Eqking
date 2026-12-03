package com.geofelixprimesolution.eqking.network

import com.google.gson.annotations.SerializedName
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.*

// ─── Token ───────────────────────────────────────────────────────────────────

data class SpotifyTokenResponse(
    @SerializedName("access_token")      val accessToken: String   = "",
    @SerializedName("token_type")        val tokenType: String     = "",
    @SerializedName("expires_in")        val expiresIn: Int        = 3600,
    @SerializedName("refresh_token")     val refreshToken: String? = null,
    @SerializedName("error")             val error: String?        = null,
    @SerializedName("error_description") val errorDescription: String? = null
)

// ─── Web API DTOs ─────────────────────────────────────────────────────────────

data class SpotifyImage(
    @SerializedName("url")    val url: String  = "",
    @SerializedName("height") val height: Int? = null,
    @SerializedName("width")  val width: Int?  = null
)

data class SpotifyArtistDto(
    @SerializedName("id")   val id: String   = "",
    @SerializedName("name") val name: String = ""
)

data class SpotifyAlbumDto(
    @SerializedName("id")     val id: String               = "",
    @SerializedName("name")   val name: String             = "",
    @SerializedName("images") val images: List<SpotifyImage> = emptyList()
)

data class SpotifyTrackDto(
    @SerializedName("id")          val id: String                = "",
    @SerializedName("name")        val name: String              = "",
    @SerializedName("artists")     val artists: List<SpotifyArtistDto> = emptyList(),
    @SerializedName("album")       val album: SpotifyAlbumDto    = SpotifyAlbumDto(),
    @SerializedName("uri")         val spotifyUri: String        = "",
    @SerializedName("preview_url") val previewUrl: String?       = null,
    @SerializedName("duration_ms") val durationMs: Long          = 0L
)

data class SpotifySavedTrackDto(
    @SerializedName("track") val track: SpotifyTrackDto? = null
)

data class SpotifyPlaylistTracksRef(
    @SerializedName("total") val total: Int = 0
)

data class SpotifyPlaylistDto(
    @SerializedName("id")     val id: String                       = "",
    @SerializedName("name")   val name: String                     = "",
    @SerializedName("images") val images: List<SpotifyImage>?      = null,
    @SerializedName("tracks") val tracks: SpotifyPlaylistTracksRef = SpotifyPlaylistTracksRef()
)

data class SpotifyPaging<T>(
    @SerializedName("items")  val items: List<T> = emptyList(),
    @SerializedName("total")  val total: Int     = 0,
    @SerializedName("offset") val offset: Int    = 0,
    @SerializedName("limit")  val limit: Int     = 50,
    @SerializedName("next")   val next: String?  = null
)

data class SpotifySearchResponse(
    @SerializedName("tracks") val tracks: SpotifyPaging<SpotifyTrackDto>? = null
)

// ─── Spotify Connect Player DTOs ──────────────────────────────────────────────

data class SpotifyDeviceDto(
    @SerializedName("id")                 val id: String?  = null,
    @SerializedName("is_active")          val isActive: Boolean = false,
    @SerializedName("is_private_session") val isPrivateSession: Boolean = false,
    @SerializedName("is_restricted")      val isRestricted: Boolean = false,
    @SerializedName("name")               val name: String = "",
    @SerializedName("type")               val type: String = "",
    @SerializedName("volume_percent")     val volumePercent: Int? = null
)

data class SpotifyDevicesResponse(
    @SerializedName("devices") val devices: List<SpotifyDeviceDto> = emptyList()
)

data class SpotifyPlaybackStateDto(
    @SerializedName("device")      val device: SpotifyDeviceDto? = null,
    @SerializedName("is_playing")  val isPlaying: Boolean        = false,
    @SerializedName("progress_ms") val progressMs: Long          = 0L,
    @SerializedName("item")        val item: SpotifyTrackDto?    = null
)

data class SpotifyPlayOffset(
    @SerializedName("uri")      val uri: String?   = null,
    @SerializedName("position") val position: Int? = null
)

data class SpotifyPlayRequest(
    @SerializedName("context_uri") val contextUri: String?       = null,
    @SerializedName("uris")        val uris: List<String>?       = null,
    @SerializedName("offset")      val offset: SpotifyPlayOffset? = null,
    @SerializedName("position_ms") val positionMs: Long          = 0L
)

// ─── Retrofit Interfaces ──────────────────────────────────────────────────────

interface SpotifyAuthApi {
    @FormUrlEncoded
    @POST("api/token")
    suspend fun exchangeCode(
        @Field("grant_type")    grantType: String,
        @Field("code")          code: String,
        @Field("redirect_uri")  redirectUri: String,
        @Field("client_id")     clientId: String,
        @Field("code_verifier") codeVerifier: String
    ): SpotifyTokenResponse

    @FormUrlEncoded
    @POST("api/token")
    suspend fun refreshToken(
        @Field("grant_type")    grantType: String,
        @Field("refresh_token") refreshToken: String,
        @Field("client_id")     clientId: String
    ): SpotifyTokenResponse
}

interface SpotifyWebApi {
    @GET("v1/me/tracks")
    suspend fun getSavedTracks(
        @Header("Authorization") auth: String,
        @Query("limit")          limit: Int = 50,
        @Query("offset")         offset: Int = 0
    ): SpotifyPaging<SpotifySavedTrackDto>

    @GET("v1/me/playlists")
    suspend fun getPlaylists(
        @Header("Authorization") auth: String,
        @Query("limit")          limit: Int = 50,
        @Query("offset")         offset: Int = 0
    ): SpotifyPaging<SpotifyPlaylistDto>

    @GET("v1/playlists/{id}/tracks")
    suspend fun getPlaylistTracks(
        @Header("Authorization") auth: String,
        @Path("id")              playlistId: String,
        @Query("limit")          limit: Int = 50,
        @Query("offset")         offset: Int = 0
    ): SpotifyPaging<SpotifySavedTrackDto>

    @GET("v1/search")
    suspend fun searchTracks(
        @Header("Authorization") auth: String,
        @Query("q")              query: String,
        @Query("type")           type: String = "track",
        @Query("limit")          limit: Int = 25
    ): SpotifySearchResponse

    // ── Spotify Connect Playback Control ──────────────────────────────────────

    @GET("v1/me/player")
    suspend fun getPlaybackState(
        @Header("Authorization") auth: String
    ): Response<SpotifyPlaybackStateDto>

    @GET("v1/me/player/devices")
    suspend fun getDevices(
        @Header("Authorization") auth: String
    ): SpotifyDevicesResponse

    @PUT("v1/me/player/play")
    suspend fun startPlayback(
        @Header("Authorization") auth: String,
        @Query("device_id")      deviceId: String? = null,
        @Body                    body: SpotifyPlayRequest? = null
    ): Response<Unit>

    @PUT("v1/me/player/pause")
    suspend fun pausePlayback(
        @Header("Authorization") auth: String,
        @Query("device_id")      deviceId: String? = null
    ): Response<Unit>

    @POST("v1/me/player/next")
    suspend fun skipToNext(
        @Header("Authorization") auth: String,
        @Query("device_id")      deviceId: String? = null
    ): Response<Unit>

    @POST("v1/me/player/previous")
    suspend fun skipToPrevious(
        @Header("Authorization") auth: String,
        @Query("device_id")      deviceId: String? = null
    ): Response<Unit>

    @PUT("v1/me/player/seek")
    suspend fun seekToPosition(
        @Header("Authorization") auth: String,
        @Query("position_ms")    positionMs: Long,
        @Query("device_id")      deviceId: String? = null
    ): Response<Unit>
}

// ─── Singletons ───────────────────────────────────────────────────────────────

object SpotifyRetrofit {
    val auth: SpotifyAuthApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://accounts.spotify.com/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(SpotifyAuthApi::class.java)
    }

    val api: SpotifyWebApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.spotify.com/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(SpotifyWebApi::class.java)
    }
}
