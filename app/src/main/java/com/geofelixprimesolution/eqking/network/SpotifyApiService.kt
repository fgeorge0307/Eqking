package com.geofelixprimesolution.eqking.network

import com.google.gson.annotations.SerializedName
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.*

// ─── Token ───────────────────────────────────────────────────────────────────

data class SpotifyTokenResponse(
    @SerializedName("access_token")  val accessToken: String  = "",
    @SerializedName("token_type")    val tokenType: String    = "",
    @SerializedName("expires_in")    val expiresIn: Int       = 3600,
    @SerializedName("refresh_token") val refreshToken: String? = null,
    @SerializedName("error")         val error: String?       = null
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
    @SerializedName("id")     val id: String              = "",
    @SerializedName("name")   val name: String            = "",
    @SerializedName("images") val images: List<SpotifyImage> = emptyList()
)

data class SpotifyTrackDto(
    @SerializedName("id")          val id: String              = "",
    @SerializedName("name")        val name: String            = "",
    @SerializedName("artists")     val artists: List<SpotifyArtistDto> = emptyList(),
    @SerializedName("album")       val album: SpotifyAlbumDto  = SpotifyAlbumDto(),
    @SerializedName("uri")         val spotifyUri: String      = "",
    @SerializedName("preview_url") val previewUrl: String?     = null,
    @SerializedName("duration_ms") val durationMs: Long        = 0L
)

data class SpotifySavedTrackDto(
    @SerializedName("track") val track: SpotifyTrackDto = SpotifyTrackDto()
)

data class SpotifyPlaylistTracksRef(
    @SerializedName("total") val total: Int = 0
)

data class SpotifyPlaylistDto(
    @SerializedName("id")     val id: String                       = "",
    @SerializedName("name")   val name: String                     = "",
    @SerializedName("images") val images: List<SpotifyImage>       = emptyList(),
    @SerializedName("tracks") val tracks: SpotifyPlaylistTracksRef = SpotifyPlaylistTracksRef()
)

data class SpotifyPaging<T>(
    @SerializedName("items") val items: List<T> = emptyList(),
    @SerializedName("total") val total: Int     = 0,
    @SerializedName("next")  val next: String?  = null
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
        @Query("limit")          limit: Int = 50
    ): SpotifyPaging<SpotifyPlaylistDto>

    @GET("v1/playlists/{id}/tracks")
    suspend fun getPlaylistTracks(
        @Header("Authorization") auth: String,
        @Path("id")              playlistId: String,
        @Query("limit")          limit: Int = 50
    ): SpotifyPaging<SpotifySavedTrackDto>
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
