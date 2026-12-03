package com.geofelixprimesolution.eqking.audio

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.core.net.toUri

import androidx.compose.runtime.Immutable

@Immutable
data class LibraryTrack(val id: Long, val title: String, val artist: String, val albumId: Long, val album: String, val uri: Uri, val durationMs: Long)
@Immutable
data class LibraryAlbum(val id: Long, val album: String, val artist: String, val trackCount: Int, val albumArtUri: Uri)
@Immutable
data class LibraryArtist(val id: Long, val artist: String, val trackCount: Int, val albumCount: Int)

class LocalMusicRepository(private val context: Context) {
    
    fun getTracks(): List<LibraryTrack> {
        val tracks = mutableListOf<LibraryTrack>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.IS_MUSIC
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            null,
            "${MediaStore.Audio.Media.TITLE} ASC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val albumId = cursor.getLong(albumIdCol)
                val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                tracks.add(
                    LibraryTrack(
                        id = id,
                        title = cursor.getString(titleCol) ?: "Unknown Track",
                        artist = cursor.getString(artistCol) ?: "Unknown Artist",
                        albumId = albumId,
                        album = cursor.getString(albumCol) ?: "Unknown Album",
                        uri = uri,
                        durationMs = cursor.getLong(durationCol)
                    )
                )
            }
        }
        return tracks
    }

    fun getAlbums(preloadedTracks: List<LibraryTrack>? = null): List<LibraryAlbum> {
        val tracks = preloadedTracks ?: getTracks()
        val sArtworkUri = "content://media/external/audio/albumart".toUri()
        return tracks.groupBy { it.albumId }.map { (albumId, group) ->
            LibraryAlbum(
                id = albumId,
                album = group.first().album,
                artist = group.first().artist,
                trackCount = group.size,
                albumArtUri = ContentUris.withAppendedId(sArtworkUri, albumId)
            )
        }.sortedBy { it.album }
    }

    fun getArtists(preloadedTracks: List<LibraryTrack>? = null): List<LibraryArtist> {
        val tracks = preloadedTracks ?: getTracks()
        return tracks.groupBy { it.artist }.map { (artistName, group) ->
            LibraryArtist(
                id = artistName.hashCode().toLong(),
                artist = artistName,
                trackCount = group.size,
                albumCount = group.distinctBy { it.albumId }.size
            )
        }.sortedBy { it.artist }
    }
}
