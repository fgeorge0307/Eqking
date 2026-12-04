package com.geofelixprimesolution.eqking.streaming

import android.content.Intent
import android.net.Uri
import com.geofelixprimesolution.eqking.audio.MediaPlaybackState
import com.geofelixprimesolution.eqking.audio.StreamingTransportDelegate
import com.geofelixprimesolution.eqking.network.TidalJsonApiParser
import com.google.gson.JsonParser
import io.mockk.every
import io.mockk.mockk
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamingIntegrationTest {

    @After
    fun tearDown() {
        MediaPlaybackState.clearStreamingDelegate()
    }

    // ─── TIDAL Open API v2 JSON:API Parser ────────────────────────────────────

    @Test
    fun parseCurrentUser_extractsIdUsernameAndCountry() {
        val json = JsonParser.parseString(
            """
            {
              "data": {
                "id": "99887766",
                "type": "users",
                "attributes": {
                  "username": "audiophile_george",
                  "country": "gb"
                }
              }
            }
            """.trimIndent()
        ).asJsonObject

        val profile = TidalJsonApiParser.parseCurrentUser(json)
        assertNotNull(profile)
        assertEquals("99887766", profile!!.id)
        assertEquals("audiophile_george", profile.username)
        assertEquals("GB", profile.countryCode)
    }

    @Test
    fun parseRelationshipIds_extractsTrackIdsAndCursor() {
        val json = JsonParser.parseString(
            """
            {
              "data": [
                { "id": "101", "type": "tracks" },
                { "id": "202", "type": "videos" },
                { "id": "303", "type": "tracks" }
              ],
              "links": {
                "next": "/userCollections/1/relationships/tracks?page%5Bcursor%5D=CURSOR_NEXT_42&countryCode=US"
              }
            }
            """.trimIndent()
        ).asJsonObject

        val page = TidalJsonApiParser.parseRelationshipIds(json, expectedType = "tracks")
        assertEquals(listOf("101", "303"), page.ids)
        assertEquals("CURSOR_NEXT_42", page.nextCursor)
    }

    @Test
    fun parseTracks_hydratesArtistsAlbumsCoverArtAndDuration() {
        val json = JsonParser.parseString(
            """
            {
              "data": [
                {
                  "id": "777001",
                  "type": "tracks",
                  "attributes": {
                    "title": "Time",
                    "duration": "PT4M35S"
                  },
                  "relationships": {
                    "artists": {
                      "data": [
                        { "id": "a1", "type": "artists" },
                        { "id": "a2", "type": "artists" }
                      ]
                    },
                    "albums": {
                      "data": [{ "id": "alb1", "type": "albums" }]
                    }
                  }
                }
              ],
              "included": [
                { "id": "a1", "type": "artists", "attributes": { "name": "Hans Zimmer" } },
                { "id": "a2", "type": "artists", "attributes": { "name": "Inception Orchestra" } },
                {
                  "id": "alb1",
                  "type": "albums",
                  "attributes": { "title": "Inception (OST)" },
                  "relationships": {
                    "coverArt": { "data": [{ "id": "art1", "type": "artworks" }] }
                  }
                },
                {
                  "id": "art1",
                  "type": "artworks",
                  "attributes": {
                    "files": [
                      { "href": "https://resources.tidal.com/80x80.jpg", "meta": { "width": 80 } },
                      { "href": "https://resources.tidal.com/640x640.jpg", "meta": { "width": 640 } },
                      { "href": "https://resources.tidal.com/1280x1280.jpg", "meta": { "width": 1280 } }
                    ]
                  }
                }
              ]
            }
            """.trimIndent()
        ).asJsonObject

        val tracks = TidalJsonApiParser.parseTracks(json)
        assertEquals(1, tracks.size)
        val t = tracks.first()
        assertEquals("777001", t.id)
        assertEquals("Time", t.title)
        assertEquals("Hans Zimmer, Inception Orchestra", t.artist)
        assertEquals("Inception (OST)", t.album)
        assertEquals("https://resources.tidal.com/640x640.jpg", t.coverUrl)
        assertEquals(275_000L, t.durationMs)
    }

    @Test
    fun parsePlaylists_parsesIncludedPlaylistsAndCounts() {
        val json = JsonParser.parseString(
            """
            {
              "data": [{ "id": "pl-1", "type": "playlists" }],
              "included": [
                {
                  "id": "pl-1",
                  "type": "playlists",
                  "attributes": {
                    "name": "Hi-Res Mastering Reference",
                    "description": "Studio mixes",
                    "numberOfItems": 24,
                    "imageLinks": [
                      { "href": "https://resources.tidal.com/pl_480.jpg", "meta": { "width": 480 } }
                    ]
                  }
                }
              ]
            }
            """.trimIndent()
        ).asJsonObject

        val playlists = TidalJsonApiParser.parsePlaylists(json)
        assertEquals(1, playlists.size)
        assertEquals("Hi-Res Mastering Reference", playlists[0].name)
        assertEquals(24, playlists[0].trackCount)
        assertEquals("https://resources.tidal.com/pl_480.jpg", playlists[0].coverUrl)
    }

    @Test
    fun parseIso8601DurationMs_handlesHoursMinutesSecondsAndInvalid() {
        assertEquals(225_000L, TidalJsonApiParser.parseIso8601DurationMs("PT3M45S"))
        assertEquals(3_725_500L, TidalJsonApiParser.parseIso8601DurationMs("PT1H2M5.5S"))
        assertEquals(42_000L, TidalJsonApiParser.parseIso8601DurationMs("PT42S"))
        assertEquals(0L, TidalJsonApiParser.parseIso8601DurationMs(""))
        assertEquals(0L, TidalJsonApiParser.parseIso8601DurationMs("INVALID"))
    }

    // ─── Spotify 2026 Web API, PKCE & Connect Scopes ──────────────────────────

    @Test
    fun spotifyScopes_includeConnectPlaybackAndLibraryScopes() {
        assertTrue(SpotifyManager.SCOPES.contains("user-read-private"))
        assertTrue(SpotifyManager.SCOPES.contains("user-library-read"))
        assertTrue(SpotifyManager.SCOPES.contains("playlist-read-private"))
        assertTrue(SpotifyManager.SCOPES.contains("playlist-read-collaborative"))
        assertTrue(SpotifyManager.SCOPES.contains("user-modify-playback-state"))
        assertTrue(SpotifyManager.SCOPES.contains("user-read-playback-state"))
        assertTrue(SpotifyManager.SCOPES.contains("user-read-currently-playing"))
    }

    @Test
    fun spotifyRedirectUri_defaultsToNativeCallbackWithHttpsOption() {
        assertEquals("eqking://callback", SpotifyManager.REDIRECT_URI)
        assertTrue(SpotifyManager.HTTPS_REDIRECT_URI.startsWith("https://"))
    }

    @Test
    fun spotifyBuildAuthorizationUrl_includesPkceChallengeStateAndRedirect() {
        val url = SpotifyManager.buildAuthorizationUrl(
            clientId = "test_client_123",
            codeChallenge = "abc_challenge_xyz",
            redirectUri = SpotifyManager.REDIRECT_URI,
            state = "csrf_state_999"
        )
        assertTrue(url.startsWith("https://accounts.spotify.com/authorize?"))
        assertTrue(url.contains("client_id=test_client_123"))
        assertTrue(url.contains("response_type=code"))
        assertTrue(url.contains("code_challenge_method=S256"))
        assertTrue(url.contains("code_challenge=abc_challenge_xyz"))
        assertTrue(url.contains("state=csrf_state_999"))
        assertTrue(url.contains("playlist-read-private"))
        assertTrue(url.contains("eqking%3A%2F%2Fcallback"))
    }

    @Test
    fun spotifyParseApiErrorMessage_handlesPlainText403Body() {
        val plain = SpotifyRepository.parseSpotifyApiErrorMessage(
            "Check settings on developer.spotify.com/dashboard, the user may not be registered."
        )
        assertEquals(
            "Check settings on developer.spotify.com/dashboard, the user may not be registered.",
            plain
        )
        assertNull(SpotifyRepository.parseSpotifyApiErrorMessage("<html><body>502</body></html>"))
    }

    @Test
    fun spotifyExtractErrorFromIntent_extractsAccessDenied() {
        val uri = mockk<Uri>()
        every { uri.scheme } returns "eqking"
        every { uri.host } returns "callback"
        every { uri.path } returns null
        every { uri.getQueryParameter("error") } returns "access_denied"
        every { uri.getQueryParameter("code") } returns null

        val intent = mockk<Intent>()
        every { intent.data } returns uri

        assertEquals("access_denied", SpotifyManager.extractErrorFromIntent(intent))
        assertNull(SpotifyManager.extractCodeFromIntent(intent))
    }

    @Test
    fun spotifyExtractCodeFromIntent_supportsHttpsCallbackUri() {
        val uri = mockk<Uri>()
        every { uri.scheme } returns "https"
        every { uri.host } returns "fgeorge0307.github.io"
        every { uri.path } returns "/Eqking/spotify-callback.html"
        every { uri.getQueryParameter("code") } returns "AQD_spotify_auth_code_123"
        every { uri.getQueryParameter("error") } returns null

        val intent = mockk<Intent>()
        every { intent.data } returns uri

        assertEquals("AQD_spotify_auth_code_123", SpotifyManager.extractCodeFromIntent(intent))
        assertNull(SpotifyManager.extractErrorFromIntent(intent))
    }

    @Test
    fun spotifyPlaylistDto_parsesBoth2026ItemsAndLegacyTracksFields() {
        val feb2026Json = """
            {
              "id": "pl_2026",
              "name": "Late Night Bass",
              "images": [{ "url": "https://i.scdn.co/image/cover1" }],
              "items": { "href": "https://api.spotify.com/v1/playlists/pl_2026/items", "total": 42 },
              "owner": { "id": "user1", "display_name": "George" }
            }
        """.trimIndent()
        val pl2026 = com.geofelixprimesolution.eqking.network.SpotifyRetrofit.gson.fromJson(
            feb2026Json,
            com.geofelixprimesolution.eqking.network.SpotifyPlaylistDto::class.java
        )
        assertEquals("pl_2026", pl2026.id)
        assertEquals("Late Night Bass", pl2026.name)
        assertEquals(42, pl2026.resolvedTrackCount)
        assertEquals("George", pl2026.owner?.displayName)

        val legacyJson = """
            {
              "id": "pl_legacy",
              "name": "Studio Reference",
              "tracks": { "total": 18 }
            }
        """.trimIndent()
        val plLegacy = com.geofelixprimesolution.eqking.network.SpotifyRetrofit.gson.fromJson(
            legacyJson,
            com.geofelixprimesolution.eqking.network.SpotifyPlaylistDto::class.java
        )
        assertEquals(18, plLegacy.resolvedTrackCount)
    }

    @Test
    fun spotifyPlaylistItemDto_parsesBoth2026ItemAndLegacyTrackFields() {
        val feb2026ItemJson = """
            {
              "is_local": false,
              "item": {
                "id": "trk_2026",
                "name": "Midnight City",
                "uri": "spotify:track:trk_2026",
                "duration_ms": 243000,
                "artists": [{ "id": "art_1", "name": "M83" }],
                "album": { "id": "alb_1", "name": "Hurry Up, We're Dreaming", "images": [] }
              }
            }
        """.trimIndent()
        val entry2026 = com.geofelixprimesolution.eqking.network.SpotifyRetrofit.gson.fromJson(
            feb2026ItemJson,
            com.geofelixprimesolution.eqking.network.SpotifyPlaylistItemDto::class.java
        )
        assertNotNull(entry2026.resolvedTrack)
        assertEquals("trk_2026", entry2026.resolvedTrack?.id)
        assertEquals("Midnight City", entry2026.resolvedTrack?.name)

        val legacyItemJson = """
            {
              "is_local": false,
              "track": {
                "id": "trk_legacy",
                "name": "Intro",
                "uri": "spotify:track:trk_legacy",
                "duration_ms": 127000
              }
            }
        """.trimIndent()
        val entryLegacy = com.geofelixprimesolution.eqking.network.SpotifyRetrofit.gson.fromJson(
            legacyItemJson,
            com.geofelixprimesolution.eqking.network.SpotifyPlaylistItemDto::class.java
        )
        assertNotNull(entryLegacy.resolvedTrack)
        assertEquals("trk_legacy", entryLegacy.resolvedTrack?.id)
    }

    @Test
    fun spotifySearchLimit_respects2026DevModeMaximumOf10() {
        assertTrue(SpotifyRepository.SEARCH_LIMIT in 1..10)
    }

    @Test
    fun spotifyApiErrorParser_extractsServerMessageAndTokenError() {
        val apiJson = """{"error":{"status":403,"message":"Insufficient client scope"}}"""
        assertEquals(
            "Insufficient client scope",
            SpotifyRepository.parseSpotifyApiErrorMessage(apiJson)
        )

        val tokenJson = """{"error":"invalid_grant","error_description":"Refresh token revoked"}"""
        assertEquals(
            "Refresh token revoked",
            SpotifyRepository.parseTokenError(tokenJson)
        )
    }

    @Test
    fun httpErrorDescriptions_giveActionableGuidance() {
        val sp400 = SpotifyRepository.describeSpotifyHttpError(400, "Invalid redirect URI")
        assertTrue(sp400.contains("400"))
        assertTrue(sp400.contains("Invalid redirect URI"))

        val sp403 = SpotifyRepository.describeSpotifyHttpError(403)
        assertTrue(sp403.contains("403"))
        assertTrue(sp403.contains("Client ID"))

        val sp404 = SpotifyRepository.describeSpotifyHttpError(404)
        assertTrue(sp404.contains("Spotify Connect"))

        val td403 = TidalRepository.describeTidalHttpError(403)
        assertTrue(td403.contains("403"))
        assertTrue(td403.contains("playback"))
    }

    // ─── MediaPlaybackState Streaming Transport Delegate Routing ──────────────

    @Test
    fun mediaPlaybackState_routesControlsToActiveStreamingDelegate() {
        val actions = mutableListOf<String>()
        val delegate = object : StreamingTransportDelegate {
            override val sourceName: String = "TIDAL"
            override fun play() { actions.add("play") }
            override fun pause() { actions.add("pause") }
            override fun skipNext() { actions.add("next") }
            override fun skipPrevious() { actions.add("prev") }
            override fun seekTo(positionMs: Long) { actions.add("seek:$positionMs") }
            override fun onDeactivated() { actions.add("deactivated") }
        }

        MediaPlaybackState.activateStreamingDelegate(delegate)
        MediaPlaybackState.play()
        MediaPlaybackState.pause()
        MediaPlaybackState.skipNext()
        MediaPlaybackState.skipPrevious()
        MediaPlaybackState.seekTo(12_345L)
        MediaPlaybackState.forceLocalPlaybackActive()

        assertEquals(
            listOf("play", "pause", "next", "prev", "seek:12345", "deactivated"),
            actions
        )
    }
}
