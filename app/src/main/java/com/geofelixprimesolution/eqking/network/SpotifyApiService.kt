package com.geofelixprimesolution.eqking.network

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.*

// ─── Token & Error DTOs ──────────────────────────────────────────────────────

data class SpotifyTokenResponse(
    @SerializedName("access_token")      val accessToken: String   = "",
    @SerializedName("token_type")        val tokenType: String     = "",
    @SerializedName("expires_in")        val expiresIn: Int        = 3600,
    @SerializedName("refresh_token")     val refreshToken: String? = null,
    @SerializedName("scope")             val scope: String?        = null,
    @SerializedName("error")             val error: String?        = null,
    @SerializedName("error_description") val errorDescription: String? = null
)

data class SpotifyErrorDetail(
    @SerializedName("status")  val status: Int = 0,
    @SerializedName("message") val message: String? = null,
    @SerializedName("reason")  val reason: String? = null
)

data class SpotifyErrorEnvelope(
    @SerializedName("error") val error: SpotifyErrorDetail? = null
)

// ─── Web API DTOs (Compatible with both Feb 2026 Dev Mode & Extended Quota) ──

data class SpotifyImage(
    @SerializedName("url")    val url: String  = "",
    @SerializedName("height") val height: Int? = null,
    @SerializedName("width")  val width: Int?  = null
)

data class SpotifyUserProfileDto(
    @SerializedName("id")           val id: String = "",
    @SerializedName("display_name") val displayName: String? = null,
    @SerializedName("images")       val images: List<SpotifyImage>? = null
)

data class SpotifyOwnerDto(
    @SerializedName("id")           val id: String = "",
    @SerializedName("display_name") val displayName: String? = null
)

data class SpotifyArtistDto(
    @SerializedName("id")   val id: String   = "",
    @SerializedName("name") val name: String = ""
)

data class SpotifyAlbumDto(
    @SerializedName("id")     val id: String                = "",
    @SerializedName("name")   val name: String              = "",
    @SerializedName("images") val images: List<SpotifyImage>? = null
)

data class SpotifyTrackDto(
    @SerializedName("id")          val id: String?                  = null,
    @SerializedName("name")        val name: String                 = "",
    @SerializedName("artists")     val artists: List<SpotifyArtistDto>? = null,
    @SerializedName("album")       val album: SpotifyAlbumDto?      = null,
    @SerializedName("uri")         val spotifyUri: String           = "",
    @SerializedName("preview_url") val previewUrl: String?          = null,
    @SerializedName("duration_ms") val durationMs: Long             = 0L,
    @SerializedName("is_local")    val isLocal: Boolean             = false,
    @SerializedName("type")        val type: String                 = "track"
)

data class SpotifySavedTrackDto(
    @SerializedName("track") val track: SpotifyTrackDto? = null
)

/**
 * Playlist item entry supporting BOTH:
 * - Spotify Feb 2026 Web API (`GET /v1/playlists/{id}/items`), where the nested object is `item`
 * - Legacy / Extended Quota Web API (`GET /v1/playlists/{id}/tracks`), where the nested object is `track`
 */
data class SpotifyPlaylistItemDto(
    @SerializedName("item")     val item: SpotifyTrackDto?  = null,
    @SerializedName("track")    val track: SpotifyTrackDto? = null,
    @SerializedName("is_local") val isLocal: Boolean        = false
) {
    val resolvedTrack: SpotifyTrackDto?
        get() = item ?: track
}

data class SpotifyPlaylistTracksRef(
    @SerializedName("total") val total: Int = 0
)

/**
 * Playlist object supporting BOTH:
 * - Spotify Feb 2026 Web API (`items.total`)
 * - Legacy / Extended Quota Web API (`tracks.total`)
 */
data class SpotifyPlaylistDto(
    @SerializedName("id")            val id: String                     = "",
    @SerializedName("name")          val name: String                   = "",
    @SerializedName("images")        val images: List<SpotifyImage>?    = null,
    @SerializedName("items")         val items: SpotifyPlaylistTracksRef? = null,
    @SerializedName("tracks")        val tracks: SpotifyPlaylistTracksRef? = null,
    @SerializedName("owner")         val owner: SpotifyOwnerDto?        = null,
    @SerializedName("collaborative") val collaborative: Boolean         = false
) {
    val resolvedTrackCount: Int
        get() = items?.total ?: tracks?.total ?: 0
}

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
    ): Response<SpotifyTokenResponse>

    @FormUrlEncoded
    @POST("api/token")
    suspend fun refreshToken(
        @Field("grant_type")    grantType: String,
        @Field("refresh_token") refreshToken: String,
        @Field("client_id")     clientId: String
    ): Response<SpotifyTokenResponse>
}

interface SpotifyWebApi {
    @GET("v1/me")
    suspend fun getCurrentUserProfile(
        @Header("Authorization") auth: String
    ): SpotifyUserProfileDto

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

    /** Spotify Feb 2026 Web API primary playlist items endpoint. */
    @GET("v1/playlists/{id}/items")
    suspend fun getPlaylistItems(
        @Header("Authorization")   auth: String,
        @Path("id")                playlistId: String,
        @Query("limit")            limit: Int = 50,
        @Query("offset")           offset: Int = 0,
        @Query("additional_types") additionalTypes: String = "track"
    ): SpotifyPaging<SpotifyPlaylistItemDto>

    /** Legacy fallback endpoint for Extended Quota apps if `/items` is unavailable. */
    @GET("v1/playlists/{id}/tracks")
    suspend fun getPlaylistTracks(
        @Header("Authorization")   auth: String,
        @Path("id")                playlistId: String,
        @Query("limit")            limit: Int = 50,
        @Query("offset")           offset: Int = 0,
        @Query("additional_types") additionalTypes: String = "track"
    ): SpotifyPaging<SpotifyPlaylistItemDto>

    /** Spotify Feb 2026 Web API caps Search `limit` to 10 in Development Mode. */
    @GET("v1/search")
    suspend fun searchTracks(
        @Header("Authorization") auth: String,
        @Query("q")              query: String,
        @Query("type")           type: String = "track",
        @Query("limit")          limit: Int = 10,
        @Query("offset")         offset: Int = 0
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
    val gson: Gson = Gson()

    val auth: SpotifyAuthApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://accounts.spotify.com/")
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
            .create(SpotifyAuthApi::class.java)
    }

    val api: SpotifyWebApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.spotify.com/")
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
            .create(SpotifyWebApi::class.java)
    }
}
