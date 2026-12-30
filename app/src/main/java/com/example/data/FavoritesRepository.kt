package com.example.data

import android.content.Context
import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

@Immutable
data class FavoriteTrack(
    val id: String,
    val albumId: String,
    val albumTitle: String,
    val artist: String,
    val title: String,
    val filePath: String,
    val coverPath: String?,
    val trackOrder: Int,
    val addedAt: Long,
    val isAvailable: Boolean = true,
) {
    fun toTrackItem(): TrackItem = TrackItem(
        albumId = albumId,
        albumTitle = albumTitle,
        artist = artist,
        title = title,
        filePath = filePath,
        coverPath = coverPath,
        trackOrder = trackOrder,
    )
}

/**
 * จัดเก็บรายการเพลงโปรดลงไฟล์ภายในเครื่อง (favorites.json)
 * พร้อมผูกข้อมูลอัตโนมัติเมื่อมีการอัปเดตหรือลบอัลบั้ม เพื่อไม่ให้แอปแครช
 */
class FavoritesRepository(
    context: Context,
) {
    private val favoritesFile = File(context.filesDir, "favorites.json")

    fun loadFavorites(): List<FavoriteTrack> {
        if (!favoritesFile.exists()) return emptyList()
        return runCatching {
            val raw = favoritesFile.readText(Charsets.UTF_8)
            parseFavoritesJson(raw)
        }.getOrDefault(emptyList())
    }

    fun saveFavorites(favorites: List<FavoriteTrack>) {
        val json = serializeFavoritesJson(favorites)
        val tmpFile = File(favoritesFile.parentFile, "${favoritesFile.name}.tmp")
        runCatching {
            tmpFile.writeText(json, Charsets.UTF_8)
            if (!tmpFile.renameTo(favoritesFile)) {
                favoritesFile.writeText(json, Charsets.UTF_8)
                tmpFile.delete()
            }
        }
    }

    companion object {
        fun buildFavoriteKey(albumId: String, filePath: String): String {
            val fileName = File(filePath).name.lowercase()
            return "$albumId::$fileName"
        }

        fun buildFavoriteKey(track: TrackItem): String =
            buildFavoriteKey(track.albumId, track.filePath)

        fun toggleFavorite(
            current: List<FavoriteTrack>,
            track: TrackItem,
            nowMillis: Long = System.currentTimeMillis(),
        ): Pair<List<FavoriteTrack>, Boolean> {
            val key = buildFavoriteKey(track)
            val existingIndex = current.indexOfFirst { it.id == key || it.filePath == track.filePath }
            return if (existingIndex >= 0) {
                val updated = current.toMutableList().apply { removeAt(existingIndex) }
                updated to false
            } else {
                val item = FavoriteTrack(
                    id = key,
                    albumId = track.albumId,
                    albumTitle = track.albumTitle,
                    artist = track.artist,
                    title = track.title,
                    filePath = track.filePath,
                    coverPath = track.coverPath,
                    trackOrder = track.trackOrder,
                    addedAt = nowMillis,
                    isAvailable = true,
                )
                (listOf(item) + current) to true
            }
        }

        /**
         * ปรับข้อมูลเพลงโปรดให้ตรงกับไฟล์ล่าสุดในเครื่องหลังอัปเดตหรือลบอัลบั้ม
         * - หากอัลบั้มถูกอัปเดตและชื่อไฟล์เปลี่ยน จะพยายามจับคู่ด้วยชื่อไฟล์หรือชื่อเพลง
         * - หากอัลบั้มถูกลบ จะคงรายการไว้พร้อม isAvailable = false เพื่อไม่ให้หน้าโปรดแครช
         */
        fun reconcileWithLocalAlbums(
            favorites: List<FavoriteTrack>,
            localAlbums: List<LocalAlbum>,
            buildTracks: (LocalAlbum) -> List<TrackItem>,
        ): List<FavoriteTrack> {
            if (favorites.isEmpty()) return emptyList()
            val tracksByAlbumId = localAlbums.associate { local ->
                local.id to buildTracks(local)
            }

            return favorites.map { fav ->
                val albumTracks = tracksByAlbumId[fav.albumId]
                if (albumTracks.isNullOrEmpty()) {
                    fav.copy(isAvailable = false)
                } else {
                    val favFileName = File(fav.filePath).name
                    val matched = albumTracks.firstOrNull { it.filePath == fav.filePath }
                        ?: albumTracks.firstOrNull {
                            File(it.filePath).name.equals(favFileName, ignoreCase = true)
                        }
                        ?: albumTracks.firstOrNull {
                            it.title.equals(fav.title, ignoreCase = true)
                        }

                    if (matched != null) {
                        fav.copy(
                            albumTitle = matched.albumTitle,
                            artist = matched.artist,
                            title = matched.title,
                            filePath = matched.filePath,
                            coverPath = matched.coverPath,
                            trackOrder = matched.trackOrder,
                            isAvailable = true,
                        )
                    } else {
                        fav.copy(isAvailable = false)
                    }
                }
            }
        }

        fun serializeFavoritesJson(favorites: List<FavoriteTrack>): String {
            val array = JSONArray()
            favorites.forEach { fav ->
                val obj = JSONObject().apply {
                    put("id", fav.id)
                    put("albumId", fav.albumId)
                    put("albumTitle", fav.albumTitle)
                    put("artist", fav.artist)
                    put("title", fav.title)
                    put("filePath", fav.filePath)
                    put("coverPath", fav.coverPath ?: JSONObject.NULL)
                    put("trackOrder", fav.trackOrder)
                    put("addedAt", fav.addedAt)
                }
                array.put(obj)
            }
            return array.toString()
        }

        fun parseFavoritesJson(raw: String): List<FavoriteTrack> {
            if (raw.isBlank()) return emptyList()
            val array = JSONArray(raw)
            val result = mutableListOf<FavoriteTrack>()
            val seenIds = mutableSetOf<String>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val albumId = obj.optString("albumId").trim()
                val filePath = obj.optString("filePath").trim()
                if (albumId.isEmpty() || filePath.isEmpty()) continue
                val id = obj.optString("id").trim().ifEmpty { buildFavoriteKey(albumId, filePath) }
                if (!seenIds.add(id)) continue
                val coverRaw = if (obj.isNull("coverPath")) null else obj.optString("coverPath").trim().ifEmpty { null }
                result.add(
                    FavoriteTrack(
                        id = id,
                        albumId = albumId,
                        albumTitle = obj.optString("albumTitle"),
                        artist = obj.optString("artist"),
                        title = obj.optString("title").ifBlank { File(filePath).nameWithoutExtension },
                        filePath = filePath,
                        coverPath = coverRaw,
                        trackOrder = obj.optInt("trackOrder", 0),
                        addedAt = obj.optLong("addedAt", 0L),
                        isAvailable = true,
                    ),
                )
            }
            return result.sortedByDescending { it.addedAt }
        }
    }
}
