package com.geofelixprimesolution.eqking.network

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Headers
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Official TIDAL Open API v2 (JSON:API) Retrofit service.
 * Base URL: https://openapi.tidal.com/v2/
 */
interface TidalOpenApi {

    @Headers("Accept: application/vnd.api+json")
    @GET("users/me")
    suspend fun getCurrentUser(
        @Header("Authorization") auth: String
    ): JsonObject

    @Headers("Accept: application/vnd.api+json")
    @GET("userCollections/{id}/relationships/tracks")
    suspend fun getUserCollectionTracks(
        @Header("Authorization") auth: String,
        @Path("id")              userId: String,
        @Query("countryCode")    countryCode: String,
        @Query("include")        include: String = "tracks",
        @Query("page[cursor]")   cursor: String? = null
    ): JsonObject

    @Headers("Accept: application/vnd.api+json")
    @GET("userCollections/{id}/relationships/playlists")
    suspend fun getUserCollectionPlaylists(
        @Header("Authorization") auth: String,
        @Path("id")              userId: String,
        @Query("countryCode")    countryCode: String,
        @Query("include")        include: String = "playlists",
        @Query("page[cursor]")   cursor: String? = null
    ): JsonObject

    @Headers("Accept: application/vnd.api+json")
    @GET("playlists/{id}/relationships/items")
    suspend fun getPlaylistItems(
        @Header("Authorization") auth: String,
        @Path("id")              playlistId: String,
        @Query("countryCode")    countryCode: String,
        @Query("include")        include: String = "items",
        @Query("page[cursor]")   cursor: String? = null
    ): JsonObject

    @Headers("Accept: application/vnd.api+json")
    @GET("tracks")
    suspend fun getTracksByIds(
        @Header("Authorization") auth: String,
        @Query("countryCode")    countryCode: String,
        @Query("filter[id]")     ids: List<String>,
        @Query("include")        include: String = "albums,artists,albums.coverArt"
    ): JsonObject

    @Headers("Accept: application/vnd.api+json")
    @GET("searchResults")
    suspend fun searchCatalog(
        @Header("Authorization") auth: String,
        @Query("filter[query]")  query: String,
        @Query("countryCode")    countryCode: String,
        @Query("include")        include: String = "tracks,tracks.artists,tracks.albums,tracks.albums.coverArt"
    ): JsonObject
}

object TidalRetrofit {
    val api: TidalOpenApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://openapi.tidal.com/v2/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(TidalOpenApi::class.java)
    }
}

// ─── Parsed Domain Models ─────────────────────────────────────────────────────

data class TidalUserProfile(
    val id: String,
    val username: String,
    val countryCode: String
)

data class TidalTrackModel(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: String,
    val coverUrl: String?,
    val durationMs: Long
)

data class TidalPlaylistModel(
    val id: String,
    val name: String,
    val description: String,
    val coverUrl: String?,
    val trackCount: Int
)

data class TidalCollectionPage(
    val ids: List<String>,
    val nextCursor: String?
)

/**
 * Pure Kotlin JSON:API parser for TIDAL Open API v2 responses.
 * Decoupled from Android framework types for direct JVM unit testing.
 */
object TidalJsonApiParser {

    fun parseCurrentUser(root: JsonObject): TidalUserProfile? {
        val data = root.obj("data") ?: return null
        val id = data.str("id") ?: return null
        val attrs = data.obj("attributes")
        val username = attrs?.str("username")
            ?: attrs?.str("firstName")
            ?: "TIDAL Listener"
        val country = attrs?.str("country")?.takeIf { it.length == 2 } ?: "US"
        return TidalUserProfile(id = id, username = username, countryCode = country.uppercase())
    }

    /** Extracts resource IDs of a given type (e.g. "tracks") and optional next cursor from a relationships response. */
    fun parseRelationshipIds(root: JsonObject, expectedType: String? = null): TidalCollectionPage {
        val ids = mutableListOf<String>()
        val dataEl = root.get("data")
        if (dataEl != null && dataEl.isJsonArray) {
            for (item in dataEl.asJsonArray) {
                if (!item.isJsonObject) continue
                val obj = item.asJsonObject
                val type = obj.str("type")
                val id = obj.str("id")
                if (!id.isNullOrBlank() && (expectedType == null || type.equals(expectedType, ignoreCase = true))) {
                    ids.add(id)
                }
            }
        }
        val nextCursor = root.obj("links")?.obj("meta")?.str("nextCursor")
            ?: extractCursorFromUrl(root.obj("links")?.str("next"))
        return TidalCollectionPage(ids = ids, nextCursor = nextCursor)
    }

    /** Parses playlists from `data` and/or `included` sections of a TIDAL JSON:API response. */
    fun parsePlaylists(root: JsonObject): List<TidalPlaylistModel> {
        val includedIndex = buildIncludedIndex(root)
        val candidates = mutableListOf<JsonObject>()

        val included = root.get("included")
        if (included != null && included.isJsonArray) {
            included.asJsonArray.forEach { el ->
                if (el.isJsonObject && el.asJsonObject.str("type") == "playlists") {
                    candidates.add(el.asJsonObject)
                }
            }
        }
        if (candidates.isEmpty()) {
            val data = root.get("data")
            if (data != null && data.isJsonArray) {
                data.asJsonArray.forEach { el ->
                    if (el.isJsonObject && el.asJsonObject.str("type") == "playlists") {
                        candidates.add(el.asJsonObject)
                    }
                }
            }
        }

        return candidates.mapNotNull { pl ->
            val id = pl.str("id") ?: return@mapNotNull null
            val attrs = pl.obj("attributes") ?: return@mapNotNull null
            val name = attrs.str("name") ?: return@mapNotNull null
            val desc = attrs.str("description").orEmpty()
            val count = attrs.int("numberOfItems") ?: 0
            val coverUrl = extractDirectImageUrl(attrs)
                ?: extractRelationshipArtworkUrl(pl, includedIndex)
            TidalPlaylistModel(
                id = id,
                name = name,
                description = desc,
                coverUrl = coverUrl,
                trackCount = count
            )
        }.distinctBy { it.id }
    }

    /**
     * Parses hydrated tracks from either `GET /tracks?include=albums,artists,albums.coverArt`
     * or `GET /searchResults?include=tracks,tracks.artists,tracks.albums,tracks.albums.coverArt`.
     */
    fun parseTracks(root: JsonObject): List<TidalTrackModel> {
        val includedIndex = buildIncludedIndex(root)
        val trackObjects = mutableListOf<JsonObject>()

        val data = root.get("data")
        if (data != null && data.isJsonArray) {
            data.asJsonArray.forEach { el ->
                if (el.isJsonObject && el.asJsonObject.str("type") == "tracks") {
                    trackObjects.add(el.asJsonObject)
                }
            }
        }
        // In searchResults or relationships responses, hydrated tracks live inside `included`
        if (trackObjects.isEmpty()) {
            val included = root.get("included")
            if (included != null && included.isJsonArray) {
                included.asJsonArray.forEach { el ->
                    if (el.isJsonObject && el.asJsonObject.str("type") == "tracks") {
                        trackObjects.add(el.asJsonObject)
                    }
                }
            }
        }

        return trackObjects.mapNotNull { trackObj ->
            val id = trackObj.str("id") ?: return@mapNotNull null
            val attrs = trackObj.obj("attributes") ?: return@mapNotNull null
            val title = attrs.str("title") ?: return@mapNotNull null
            val durationMs = parseIso8601DurationMs(attrs.str("duration"))

            val relationships = trackObj.obj("relationships")

            // Resolve artists from `included`
            val artistIds = extractRelIds(relationships?.obj("artists"))
            val artistNames = artistIds.mapNotNull { aid ->
                includedIndex["artists:$aid"]?.obj("attributes")?.str("name")
            }
            val artistLabel = artistNames.joinToString(", ").ifBlank { "TIDAL Artist" }

            // Resolve album & cover art from `included`
            val albumId = extractRelIds(relationships?.obj("albums")).firstOrNull().orEmpty()
            val albumObj = if (albumId.isNotEmpty()) includedIndex["albums:$albumId"] else null
            val albumTitle = albumObj?.obj("attributes")?.str("title").orEmpty()
            val coverUrl = albumObj?.let { alb ->
                extractDirectImageUrl(alb.obj("attributes"))
                    ?: extractRelationshipArtworkUrl(alb, includedIndex)
            } ?: extractDirectImageUrl(attrs)

            TidalTrackModel(
                id = id,
                title = title,
                artist = artistLabel,
                album = albumTitle,
                albumId = albumId.ifBlank { id },
                coverUrl = coverUrl,
                durationMs = durationMs
            )
        }.distinctBy { it.id }
    }

    /**
     * Parses ISO-8601 durations returned by TIDAL Open API v2 (e.g. "PT3M45S", "PT1H2M5.5S", "PT42S")
     * into milliseconds.
     */
    fun parseIso8601DurationMs(iso: String?): Long {
        if (iso.isNullOrBlank()) return 0L
        val match = ISO_DURATION_REGEX.matchEntire(iso.trim()) ?: return 0L
        val hours = match.groupValues[1].toDoubleOrNull() ?: 0.0
        val minutes = match.groupValues[2].toDoubleOrNull() ?: 0.0
        val seconds = match.groupValues[3].toDoubleOrNull() ?: 0.0
        return ((hours * 3600.0 + minutes * 60.0 + seconds) * 1000.0).toLong().coerceAtLeast(0L)
    }

    private val ISO_DURATION_REGEX =
        Regex("^PT(?:(\\d+(?:\\.\\d+)?)H)?(?:(\\d+(?:\\.\\d+)?)M)?(?:(\\d+(?:\\.\\d+)?)S)?$")

    private fun buildIncludedIndex(root: JsonObject): Map<String, JsonObject> {
        val map = HashMap<String, JsonObject>()
        val included = root.get("included") ?: return map
        if (!included.isJsonArray) return map
        for (el in included.asJsonArray) {
            if (!el.isJsonObject) continue
            val obj = el.asJsonObject
            val type = obj.str("type") ?: continue
            val id = obj.str("id") ?: continue
            map["$type:$id"] = obj
        }
        return map
    }

    private fun extractRelIds(relObj: JsonObject?): List<String> {
        val data = relObj?.get("data") ?: return emptyList()
        return when {
            data.isJsonArray -> data.asJsonArray.mapNotNull {
                if (it.isJsonObject) it.asJsonObject.str("id") else null
            }
            data.isJsonObject -> listOfNotNull(data.asJsonObject.str("id"))
            else -> emptyList()
        }
    }

    private fun extractDirectImageUrl(attrs: JsonObject?): String? {
        if (attrs == null) return null
        val imageLinks = attrs.get("imageLinks")
        if (imageLinks != null && imageLinks.isJsonArray) {
            val links = imageLinks.asJsonArray.mapNotNull { el ->
                if (!el.isJsonObject) return@mapNotNull null
                val o = el.asJsonObject
                val href = o.str("href") ?: return@mapNotNull null
                val width = o.obj("meta")?.int("width") ?: 0
                href to width
            }
            // Prefer ~320–640px cover art for fast decoding and crisp display
            return links.sortedBy { kotlin.math.abs(it.second - 480) }.firstOrNull()?.first
        }
        val files = attrs.get("files")
        if (files != null && files.isJsonArray) {
            val links = files.asJsonArray.mapNotNull { el ->
                if (!el.isJsonObject) return@mapNotNull null
                val o = el.asJsonObject
                val href = o.str("href") ?: return@mapNotNull null
                val width = o.obj("meta")?.int("width") ?: 0
                href to width
            }
            return links.sortedBy { kotlin.math.abs(it.second - 480) }.firstOrNull()?.first
        }
        return null
    }

    private fun extractRelationshipArtworkUrl(
        resource: JsonObject,
        includedIndex: Map<String, JsonObject>
    ): String? {
        val rels = resource.obj("relationships") ?: return null
        val artIds = extractRelIds(rels.obj("coverArt"))
        for (artId in artIds) {
            val artObj = includedIndex["artworks:$artId"] ?: continue
            extractDirectImageUrl(artObj.obj("attributes"))?.let { return it }
        }
        return null
    }

    private fun extractCursorFromUrl(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val marker = "page%5Bcursor%5D="
        val rawMarker = "page[cursor]="
        val idx = url.indexOf(marker).takeIf { it >= 0 }?.let { it + marker.length }
            ?: url.indexOf(rawMarker).takeIf { it >= 0 }?.let { it + rawMarker.length }
            ?: return null
        val end = url.indexOf('&', idx).takeIf { it >= 0 } ?: url.length
        return url.substring(idx, end).takeIf { it.isNotBlank() }
    }

    private fun JsonObject.obj(key: String): JsonObject? {
        val el: JsonElement = get(key) ?: return null
        return if (el.isJsonObject) el.asJsonObject else null
    }

    private fun JsonObject.str(key: String): String? {
        val el: JsonElement = get(key) ?: return null
        return if (el.isJsonPrimitive && !el.isJsonNull) el.asString else null
    }

    private fun JsonObject.int(key: String): Int? {
        val el: JsonElement = get(key) ?: return null
        return if (el.isJsonPrimitive && !el.isJsonNull) runCatching { el.asInt }.getOrNull() else null
    }
}
