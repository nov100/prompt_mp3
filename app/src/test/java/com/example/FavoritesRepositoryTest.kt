package com.example

import android.app.Application
import com.example.data.FavoritesRepository
import com.example.data.LocalAlbum
import com.example.data.TrackItem
import com.example.ui.MainViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class FavoritesRepositoryTest {

    @Test
    fun toggleFavorite_addsAndRemovesTrackCorrectly() {
        val track = TrackItem(
            albumId = "album-1",
            albumTitle = "BigAssพ.ศ.2550",
            artist = "Big Ass",
            title = "พรหมลิขิต",
            filePath = "/data/albums/album-1/v1/01 พรหมลิขิต.mp3",
            coverPath = "/data/albums/album-1/v1/cover.jpg",
            trackOrder = 1,
        )

        val (afterAdd, added) = FavoritesRepository.toggleFavorite(emptyList(), track, nowMillis = 1000L)
        assertTrue(added)
        assertEquals(1, afterAdd.size)
        assertEquals("พรหมลิขิต", afterAdd.first().title)

        val (afterRemove, addedAgain) = FavoritesRepository.toggleFavorite(afterAdd, track, nowMillis = 2000L)
        assertFalse(addedAgain)
        assertTrue(afterRemove.isEmpty())
    }

    @Test
    fun favoritesJson_roundTripPreservesThaiMetadata() {
        val track = TrackItem(
            albumId = "album-2",
            albumTitle = "LabanoonLoveพ.ศ.2551",
            artist = "Labanoon",
            title = "ยาม",
            filePath = "/data/albums/album-2/v1/01 ยาม.mp3",
            coverPath = null,
            trackOrder = 1,
        )
        val (list, _) = FavoritesRepository.toggleFavorite(emptyList(), track, nowMillis = 5000L)
        val json = FavoritesRepository.serializeFavoritesJson(list)
        val parsed = FavoritesRepository.parseFavoritesJson(json)

        assertEquals(1, parsed.size)
        assertEquals("album-2", parsed[0].albumId)
        assertEquals("LabanoonLoveพ.ศ.2551", parsed[0].albumTitle)
        assertEquals("ยาม", parsed[0].title)
        assertEquals(null, parsed[0].coverPath)
    }

    @Test
    fun reconcileWithLocalAlbums_updatesPathsAfterAlbumUpdate_andMarksDeletedAsUnavailable() {
        val track1 = TrackItem(
            albumId = "album-updated",
            albumTitle = "Album Old",
            artist = "Artist",
            title = "พรหมลิขิต",
            filePath = "/data/albums/album-updated/v1/01 พรหมลิขิต.mp3",
            coverPath = "/data/albums/album-updated/v1/cover.jpg",
            trackOrder = 1,
        )
        val track2 = TrackItem(
            albumId = "album-deleted",
            albumTitle = "Deleted Album",
            artist = "Artist",
            title = "ก่อนตาย",
            filePath = "/data/albums/album-deleted/v1/03 ก่อนตาย.mp3",
            coverPath = "/data/albums/album-deleted/v1/cover.jpg",
            trackOrder = 3,
        )

        var favorites = FavoritesRepository.toggleFavorite(emptyList(), track1, 100L).first
        favorites = FavoritesRepository.toggleFavorite(favorites, track2, 200L).first

        val updatedLocal = LocalAlbum(
            id = "album-updated",
            title = "Album New",
            artist = "Artist",
            version = 2,
            coverPath = "/data/albums/album-updated/v2/cover.jpg",
            trackPaths = listOf("/data/albums/album-updated/v2/01 พรหมลิขิต.mp3"),
            sizeBytes = 1234L,
            downloadedAt = 300L,
        )

        val reconciled = FavoritesRepository.reconcileWithLocalAlbums(
            favorites = favorites,
            localAlbums = listOf(updatedLocal),
            buildTracks = { local ->
                listOf(
                    TrackItem(
                        albumId = local.id,
                        albumTitle = local.title,
                        artist = local.artist,
                        title = "พรหมลิขิต",
                        filePath = "/data/albums/album-updated/v2/01 พรหมลิขิต.mp3",
                        coverPath = local.coverPath,
                        trackOrder = 1,
                    )
                )
            },
        )

        val updatedFav = reconciled.first { it.albumId == "album-updated" }
        assertTrue(updatedFav.isAvailable)
        assertEquals("/data/albums/album-updated/v2/01 พรหมลิขิต.mp3", updatedFav.filePath)
        assertEquals("Album New", updatedFav.albumTitle)

        val deletedFav = reconciled.first { it.albumId == "album-deleted" }
        assertFalse(deletedFav.isAvailable)
    }

    @Test
    fun formatSpeedLabel_formatsExpectedValues() {
        assertEquals("0.5x", MainViewModel.formatSpeedLabel(0.5f))
        assertEquals("0.75x", MainViewModel.formatSpeedLabel(0.75f))
        assertEquals("1.0x", MainViewModel.formatSpeedLabel(1.0f))
        assertEquals("1.25x", MainViewModel.formatSpeedLabel(1.25f))
        assertEquals("1.5x", MainViewModel.formatSpeedLabel(1.5f))
        assertEquals("2.0x", MainViewModel.formatSpeedLabel(2.0f))
    }
}
