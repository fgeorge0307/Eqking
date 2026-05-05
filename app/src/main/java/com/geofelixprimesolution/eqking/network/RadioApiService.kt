package com.geofelixprimesolution.eqking.network

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

// ─── DTOs from radio-browser.info ────────────────────────────────────────────

data class RadioStationDto(
    val stationuuid: String = "",
    val name: String = "",
    val url_resolved: String = "",
    val favicon: String = "",
    val tags: String = "",
    val country: String = "",
    val countrycode: String = "",
    val codec: String = "",
    val bitrate: Int = 0,
    val lastcheckok: Int = 1,
    val clickcount: Int = 0,
    val votes: Int = 0,
    val language: String = ""
)

data class RadioStation(
    val uuid: String,
    val name: String,
    val streamUrl: String,
    val faviconUrl: String,
    val tags: List<String>,
    val country: String,
    val countryCode: String,
    val codec: String,
    val bitrate: Int,
    val isOnline: Boolean,
    val clickCount: Int
) {
    val countryFlag: String
        get() = countryCode.uppercase().fold("") { acc, c ->
            acc + String(Character.toChars(0x1F1E6 + (c - 'A')))
        }

    val bitrateLabel: String
        get() = if (bitrate > 0) "${bitrate}k" else codec.ifEmpty { "Live" }
}

fun RadioStationDto.toDomain() = RadioStation(
    uuid = stationuuid,
    name = name.trim(),
    streamUrl = url_resolved,
    faviconUrl = favicon,
    tags = tags.split(",").map { it.trim() }.filter { it.isNotEmpty() },
    country = country,
    countryCode = countrycode,
    codec = codec.uppercase(),
    bitrate = bitrate,
    isOnline = lastcheckok == 1,
    clickCount = clickcount
)

// ─── Click / Vote response DTOs ─────────────────────────────────────────────

data class ClickResponse(
    val ok: Boolean = false,
    val message: String = "",
    val url: String = ""
)

data class VoteResponse(
    val ok: Boolean = false,
    val message: String = ""
)

// ─── Retrofit Interface ─────────────────────────────────────────────────────────

interface RadioBrowserApi {

    @GET("json/stations/topclick/{limit}")
    suspend fun getTopStations(
        @Path("limit") limit: Int = 60
    ): List<RadioStationDto>

    @GET("json/stations/search")
    suspend fun searchStations(
        @Query("name") name: String,
        @Query("limit") limit: Int = 60,
        @Query("hidebroken") hidebroken: Boolean = true
    ): List<RadioStationDto>

    @GET("json/stations/bytag/{tag}")
    suspend fun getStationsByTag(
        @Path("tag") tag: String,
        @Query("limit") limit: Int = 60,
        @Query("hidebroken") hidebroken: Boolean = true,
        @Query("order") order: String = "clickcount",
        @Query("reverse") reverse: Boolean = true
    ): List<RadioStationDto>

    @GET("json/stations/bycountry/{countrycode}")
    suspend fun getStationsByCountry(
        @Path("countrycode") countryCode: String,
        @Query("limit") limit: Int = 60,
        @Query("hidebroken") hidebroken: Boolean = true,
        @Query("order") order: String = "clickcount",
        @Query("reverse") reverse: Boolean = true
    ): List<RadioStationDto>

    // Registers a click for the station (API etiquette — call when starting playback)
    @GET("json/url/{stationuuid}")
    suspend fun registerClick(
        @Path("stationuuid") stationuuid: String
    ): ClickResponse

    // Vote for a station (rate-limited per IP by the server)
    @GET("json/vote/{stationuuid}")
    suspend fun voteForStation(
        @Path("stationuuid") stationuuid: String
    ): VoteResponse
}

// ─── Repository ──────────────────────────────────────────────────────────────

object RadioRepository {

    // DNS round-robin: the API distributes across multiple servers
    private const val BASE_URL = "https://de1.api.radio-browser.info/"
    private const val USER_AGENT = "Eqking/1.0 (Android; contact@eqking.app)"

    private val retrofit by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .addConverterFactory(GsonConverterFactory.create())
            .client(
                okhttp3.OkHttpClient.Builder()
                    .addInterceptor { chain ->
                        chain.proceed(
                            chain.request().newBuilder()
                                .header("User-Agent", USER_AGENT)
                                .build()
                        )
                    }
                    .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
                    .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
                    .build()
            )
            .build()
    }

    private val api by lazy { retrofit.create(RadioBrowserApi::class.java) }

    suspend fun getTopStations(): List<RadioStation> =
        api.getTopStations(60).map { it.toDomain() }.filter { it.isOnline && it.streamUrl.isNotEmpty() }

    suspend fun searchStations(query: String): List<RadioStation> =
        api.searchStations(query, 60).map { it.toDomain() }.filter { it.streamUrl.isNotEmpty() }

    suspend fun getStationsByTag(tag: String): List<RadioStation> =
        api.getStationsByTag(tag, 60).map { it.toDomain() }.filter { it.isOnline && it.streamUrl.isNotEmpty() }

    suspend fun getStationsByCountry(countryCode: String): List<RadioStation> =
        api.getStationsByCountry(countryCode).map { it.toDomain() }.filter { it.isOnline && it.streamUrl.isNotEmpty() }

    /** Fire-and-forget: log a play click with radio-browser.info (best practice). */
    suspend fun registerClick(uuid: String) {
        try { api.registerClick(uuid) } catch (_: Exception) { /* non-critical */ }
    }

    /** Returns true if the vote was accepted by the server. */
    suspend fun voteForStation(uuid: String): Boolean =
        try { api.voteForStation(uuid).ok } catch (_: Exception) { false }
}
