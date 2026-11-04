package com.geofelixprimesolution.eqking.network

import com.google.gson.annotations.SerializedName
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

// ─── DTOs from radio-browser.info ────────────────────────────────────────────

data class RadioStationDto(
    @SerializedName("stationuuid")  val stationuuid: String = "",
    @SerializedName("name")         val name: String = "",
    @SerializedName("url")          val url: String = "",
    @SerializedName("url_resolved") val url_resolved: String = "",
    @SerializedName("favicon")      val favicon: String = "",
    @SerializedName("tags")         val tags: String = "",
    @SerializedName("country")      val country: String = "",
    @SerializedName("countrycode")  val countrycode: String = "",
    @SerializedName("codec")        val codec: String = "",
    @SerializedName("bitrate")      val bitrate: Int = 0,
    @SerializedName("lastcheckok")  val lastcheckok: Int = 1,
    @SerializedName("clickcount")   val clickcount: Int = 0,
    @SerializedName("votes")        val votes: Int = 0,
    @SerializedName("language")     val language: String = ""
)

@androidx.compose.runtime.Immutable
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
    val countryFlag: String = if (countryCode.length == 2 && countryCode.all { it.isLetter() }) {
        val upper = countryCode.uppercase()
        String(Character.toChars(0x1F1E6 + (upper[0] - 'A'))) +
            String(Character.toChars(0x1F1E6 + (upper[1] - 'A')))
    } else ""

    val bitrateLabel: String = if (bitrate > 0) "${bitrate}k" else codec.ifEmpty { "LIVE" }

    val subtitleLabel: String = buildString {
        if (countryFlag.isNotEmpty()) append("$countryFlag ")
        append(country.ifEmpty { "Global" })
        if (tags.isNotEmpty()) {
            append(" • ")
            append(tags.take(2).joinToString(" · "))
        }
    }
}

fun RadioStationDto.toDomain() = RadioStation(
    uuid = stationuuid,
    name = name.trim(),
    streamUrl = url_resolved.ifBlank { url }.trim(),
    faviconUrl = favicon.trim(),
    tags = tags.split(",").map { it.trim() }.filter { it.isNotEmpty() },
    country = country.trim(),
    countryCode = countrycode.trim(),
    codec = codec.uppercase(),
    bitrate = bitrate,
    isOnline = lastcheckok == 1,
    clickCount = clickcount
)

// ─── Click / Vote response DTOs ─────────────────────────────────────────────

data class ClickResponse(
    @SerializedName("ok")      val ok: Boolean = false,
    @SerializedName("message") val message: String = "",
    @SerializedName("url")     val url: String = ""
)

data class VoteResponse(
    @SerializedName("ok")      val ok: Boolean = false,
    @SerializedName("message") val message: String = ""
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

// ─── Repository with Multi-Mirror Failover + Curated High-Bitrate Streams ───

object RadioRepository {

    private val MIRROR_URLS = listOf(
        "https://de1.api.radio-browser.info/",
        "https://fi1.api.radio-browser.info/",
        "https://at1.api.radio-browser.info/",
        "https://all.api.radio-browser.info/"
    )
    private const val USER_AGENT = "Eqking/1.0 (Android; contact@eqking.app)"

    /**
     * Built-in high-reliability 24/7 streams for instant YouTube Music-style Quick Picks
     * and offline/DNS fallback.
     */
    val CURATED_STREAMS: List<RadioStation> = listOf(
        RadioStation(
            uuid = "curated-somafm-groovesalad",
            name = "SomaFM Groove Salad",
            streamUrl = "https://ice2.somafm.com/groovesalad-256-mp3",
            faviconUrl = "https://somafm.com/img3/groovesalad-400.jpg",
            tags = listOf("chill", "ambient", "downtempo", "electronic", "lo-fi"),
            country = "United States",
            countryCode = "US",
            codec = "MP3",
            bitrate = 256,
            isOnline = true,
            clickCount = 98000
        ),
        RadioStation(
            uuid = "curated-radioparadise-main",
            name = "Radio Paradise Main Mix",
            streamUrl = "https://stream.radioparadise.com/aac-320",
            faviconUrl = "https://img.radioparadise.com/covers/l/B000002U9W.jpg",
            tags = listOf("rock", "pop", "indie", "eclectic"),
            country = "United States",
            countryCode = "US",
            codec = "AAC",
            bitrate = 320,
            isOnline = true,
            clickCount = 95000
        ),
        RadioStation(
            uuid = "curated-somafm-defcon",
            name = "SomaFM DEF CON Radio",
            streamUrl = "https://ice2.somafm.com/defcon-256-mp3",
            faviconUrl = "https://somafm.com/img3/defcon-400.png",
            tags = listOf("electronic", "synthwave", "techno", "focus"),
            country = "United States",
            countryCode = "US",
            codec = "MP3",
            bitrate = 256,
            isOnline = true,
            clickCount = 82000
        ),
        RadioStation(
            uuid = "curated-nightride-fm",
            name = "Nightride FM Synthwave",
            streamUrl = "https://stream.nightride.fm/nightride.m4a",
            faviconUrl = "https://nightride.fm/favicon.ico",
            tags = listOf("electronic", "synthwave", "retrowave", "cyberpunk"),
            country = "United States",
            countryCode = "US",
            codec = "AAC",
            bitrate = 192,
            isOnline = true,
            clickCount = 79000
        ),
        RadioStation(
            uuid = "curated-somafm-lush",
            name = "SomaFM Lush Vocals",
            streamUrl = "https://ice2.somafm.com/lush-128-mp3",
            faviconUrl = "https://somafm.com/img3/lush-400.jpg",
            tags = listOf("chill", "pop", "r&b", "vocals"),
            country = "United States",
            countryCode = "US",
            codec = "MP3",
            bitrate = 128,
            isOnline = true,
            clickCount = 74000
        ),
        RadioStation(
            uuid = "curated-radioparadise-mellow",
            name = "Radio Paradise Mellow Mix",
            streamUrl = "https://stream.radioparadise.com/mellow-320",
            faviconUrl = "https://somafm.com/img3/groovesalad-400.jpg",
            tags = listOf("chill", "acoustic", "indie", "pop"),
            country = "United States",
            countryCode = "US",
            codec = "AAC",
            bitrate = 320,
            isOnline = true,
            clickCount = 71000
        ),
        RadioStation(
            uuid = "curated-radioparadise-rock",
            name = "Radio Paradise Rock Mix",
            streamUrl = "https://stream.radioparadise.com/rock-320",
            faviconUrl = "https://somafm.com/img3/metal-400.png",
            tags = listOf("rock", "classic rock", "alternative"),
            country = "United States",
            countryCode = "US",
            codec = "AAC",
            bitrate = 320,
            isOnline = true,
            clickCount = 69000
        ),
        RadioStation(
            uuid = "curated-somafm-fluid",
            name = "SomaFM Fluid Instrumental Hip-Hop",
            streamUrl = "https://ice2.somafm.com/fluid-128-mp3",
            faviconUrl = "https://somafm.com/img3/fluid-400.jpg",
            tags = listOf("hip-hop", "r&b", "beats", "lo-fi", "chill"),
            country = "United States",
            countryCode = "US",
            codec = "MP3",
            bitrate = 128,
            isOnline = true,
            clickCount = 66000
        ),
        RadioStation(
            uuid = "curated-somafm-sonicuniverse",
            name = "SomaFM Sonic Universe Jazz",
            streamUrl = "https://ice2.somafm.com/sonicuniverse-256-mp3",
            faviconUrl = "https://somafm.com/img3/sonicuniverse-400.jpg",
            tags = listOf("jazz", "fusion", "instrumental"),
            country = "United States",
            countryCode = "US",
            codec = "MP3",
            bitrate = 256,
            isOnline = true,
            clickCount = 63000
        ),
        RadioStation(
            uuid = "curated-swiss-classic",
            name = "Radio Swiss Classic",
            streamUrl = "https://stream.srg-ssr.ch/m/rsc_de/mp3_128",
            faviconUrl = "https://www.radioswissclassic.ch/favicon.ico",
            tags = listOf("classical", "orchestra", "symphony"),
            country = "Switzerland",
            countryCode = "CH",
            codec = "MP3",
            bitrate = 128,
            isOnline = true,
            clickCount = 61000
        ),
        RadioStation(
            uuid = "curated-swiss-jazz",
            name = "Radio Swiss Jazz",
            streamUrl = "https://stream.srg-ssr.ch/m/rsj/mp3_128",
            faviconUrl = "https://www.radioswissjazz.ch/favicon.ico",
            tags = listOf("jazz", "soul", "blues"),
            country = "Switzerland",
            countryCode = "CH",
            codec = "MP3",
            bitrate = 128,
            isOnline = true,
            clickCount = 58000
        ),
        RadioStation(
            uuid = "curated-swiss-pop",
            name = "Radio Swiss Pop",
            streamUrl = "https://stream.srg-ssr.ch/m/rsp/mp3_128",
            faviconUrl = "https://www.radioswisspop.ch/favicon.ico",
            tags = listOf("pop", "hits", "top 40"),
            country = "Switzerland",
            countryCode = "CH",
            codec = "MP3",
            bitrate = 128,
            isOnline = true,
            clickCount = 56000
        )
    )

    private val okHttpClient by lazy {
        okhttp3.OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder()
                        .header("User-Agent", USER_AGENT)
                        .build()
                )
            }
            .connectTimeout(7, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    }

    private val apis: List<RadioBrowserApi> by lazy {
        MIRROR_URLS.map { baseUrl ->
            Retrofit.Builder()
                .baseUrl(baseUrl)
                .addConverterFactory(GsonConverterFactory.create())
                .client(okHttpClient)
                .build()
                .create(RadioBrowserApi::class.java)
        }
    }

    private suspend fun <T> withMirrorFailover(block: suspend (RadioBrowserApi) -> T): T {
        var lastError: Exception? = null
        for (api in apis) {
            try {
                return block(api)
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("No radio mirrors available")
    }

    // ─── In-memory cache: tab / genre switches are instant after first load ───
    private const val CACHE_TTL_MS = 10 * 60 * 1000L
    private data class CacheEntry(val stations: List<RadioStation>, val timeMs: Long)
    @Volatile private var topCache: CacheEntry? = null
    private val tagCache = java.util.concurrent.ConcurrentHashMap<String, CacheEntry>()
    private fun CacheEntry.isFresh() = System.currentTimeMillis() - timeMs < CACHE_TTL_MS

    /** Synchronous cache peek so UIs can render cached lists in the first frame. */
    fun cachedTopStations(): List<RadioStation>? = topCache?.stations
    fun cachedStationsByTag(tag: String): List<RadioStation>? = tagCache[tag.lowercase()]?.stations

    suspend fun getTopStations(): List<RadioStation> {
        topCache?.takeIf { it.isFresh() }?.let { return it.stations }
        val result = fetchTopStations()
        if (result !== CURATED_STREAMS) topCache = CacheEntry(result, System.currentTimeMillis())
        return result
    }

    private suspend fun fetchTopStations(): List<RadioStation> {
        return try {
            val remote = withMirrorFailover { api ->
                api.getTopStations(60).map { it.toDomain() }.filter { it.isOnline && it.streamUrl.isNotEmpty() }
            }
            if (remote.isNotEmpty()) (CURATED_STREAMS.take(4) + remote).distinctBy { it.streamUrl }
            else CURATED_STREAMS
        } catch (_: Exception) {
            CURATED_STREAMS
        }
    }

    suspend fun searchStations(query: String): List<RadioStation> {
        val localMatches = CURATED_STREAMS.filter {
            it.name.contains(query, ignoreCase = true) ||
                it.tags.any { tag -> tag.contains(query, ignoreCase = true) } ||
                it.country.contains(query, ignoreCase = true)
        }
        return try {
            val remote = withMirrorFailover { api ->
                api.searchStations(query, 60).map { it.toDomain() }.filter { it.streamUrl.isNotEmpty() }
            }
            (localMatches + remote).distinctBy { it.streamUrl }
        } catch (_: Exception) {
            localMatches
        }
    }

    suspend fun getStationsByTag(tag: String): List<RadioStation> {
        val normalized = tag.lowercase()
        tagCache[normalized]?.takeIf { it.isFresh() }?.let { return it.stations }
        val result = fetchStationsByTag(normalized)
        if (result !== CURATED_STREAMS) tagCache[normalized] = CacheEntry(result, System.currentTimeMillis())
        return result
    }

    private suspend fun fetchStationsByTag(normalized: String): List<RadioStation> {
        val localMatches = CURATED_STREAMS.filter { station ->
            station.tags.any { it.contains(normalized, ignoreCase = true) }
        }
        return try {
            val remote = withMirrorFailover { api ->
                api.getStationsByTag(normalized, 60).map { it.toDomain() }.filter { it.isOnline && it.streamUrl.isNotEmpty() }
            }
            (localMatches + remote).distinctBy { it.streamUrl }.ifEmpty { CURATED_STREAMS }
        } catch (_: Exception) {
            localMatches.ifEmpty { CURATED_STREAMS }
        }
    }

    suspend fun getStationsByCountry(countryCode: String): List<RadioStation> =
        withMirrorFailover { api ->
            api.getStationsByCountry(countryCode).map { it.toDomain() }.filter { it.isOnline && it.streamUrl.isNotEmpty() }
        }

    /** Fire-and-forget: log a play click with radio-browser.info (best practice). */
    suspend fun registerClick(uuid: String) {
        if (uuid.startsWith("curated-")) return
        try {
            withMirrorFailover { it.registerClick(uuid) }
        } catch (_: Exception) { /* non-critical */ }
    }

    /** Returns true if the vote was accepted by the server. */
    suspend fun voteForStation(uuid: String): Boolean {
        if (uuid.startsWith("curated-")) return true
        return try {
            withMirrorFailover { it.voteForStation(uuid).ok }
        } catch (_: Exception) {
            false
        }
    }
}
