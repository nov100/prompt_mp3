package com.example.data

import android.net.Uri
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject

object CatalogParser {
    private const val TAG = "CatalogParser"
    private val VALID_ID_REGEX = Regex("^[a-zA-Z0-9_-]+$")

    data class ParseResult(
        val albums: List<CatalogAlbum>,
        val skippedCount: Int,
    )

    fun parseCatalogJson(rawJson: String): ParseResult {
        val root = JSONObject(rawJson)
        val albumsArray = root.optJSONArray("albums")
            ?: throw IllegalArgumentException("ไม่พบรายการ \"albums\" ในไฟล์ catalog.json")

        val validAlbums = mutableListOf<CatalogAlbum>()
        val seenIds = mutableSetOf<String>()
        var skipped = 0

        for (i in 0 until albumsArray.length()) {
            val item = albumsArray.optJSONObject(i)
            if (item == null) {
                Log.w(TAG, "ข้ามรายการที่ $i: ไม่ใช่ JSON object")
                skipped++
                continue
            }

            val parsed = parseAlbumObject(item, seenIds)
            if (parsed == null) {
                skipped++
                continue
            }

            seenIds.add(parsed.id)
            validAlbums.add(parsed)
        }

        return ParseResult(albums = validAlbums, skippedCount = skipped)
    }

    private fun parseAlbumObject(obj: JSONObject, seenIds: Set<String>): CatalogAlbum? {
        val id = obj.optString("id", "").trim()
        if (id.isEmpty() || !VALID_ID_REGEX.matches(id)) {
            Log.w(TAG, "ข้ามอัลบั้ม: id ไม่ถูกต้อง '$id'")
            return null
        }
        if (id in seenIds) {
            Log.w(TAG, "ข้ามอัลบั้ม: id ซ้ำ '$id'")
            return null
        }

        val title = obj.optString("title", "").trim()
        if (title.isEmpty()) {
            Log.w(TAG, "ข้ามอัลบั้ม '$id': ไม่มีชื่ออัลบั้ม")
            return null
        }

        val rawZipUrl = obj.optString("zipUrl", "").trim()
        if (!isValidHttpUrl(rawZipUrl)) {
            Log.w(TAG, "ข้ามอัลบั้ม '$id': zipUrl ไม่ถูกต้อง '$rawZipUrl'")
            return null
        }
        val zipUrl = normalizeGoogleDriveUrl(rawZipUrl)

        val artist = if (obj.isNull("artist")) "" else obj.optString("artist", "").trim()

        val rawCoverUrl = if (obj.isNull("coverUrl")) "" else obj.optString("coverUrl", "").trim()
        val coverUrl = if (isValidHttpUrl(rawCoverUrl)) normalizeGoogleDriveUrl(rawCoverUrl) else null

        val version = if (obj.has("version") && !obj.isNull("version")) {
            val parsedVersion = obj.optInt("version", 1)
            if (parsedVersion >= 1) parsedVersion else 1
        } else {
            1
        }

        return CatalogAlbum(
            id = id,
            title = title,
            artist = artist,
            version = version,
            zipUrl = zipUrl,
            coverUrl = coverUrl,
        )
    }

    private val GOOGLE_DRIVE_FILE_REGEX =
        Regex("""^https?://drive\.google\.com/file/d/([a-zA-Z0-9_-]+)(?:/view|/edit|/preview)?/?(?:\?.*)?$""", RegexOption.IGNORE_CASE)

    private val GOOGLE_DRIVE_QUERY_REGEX =
        Regex("""^https?://drive\.google\.com/(?:open|uc)\?(?:[^#]*&)?id=([a-zA-Z0-9_-]+)(?:&.*)?$""", RegexOption.IGNORE_CASE)

    fun normalizeGoogleDriveUrl(url: String): String {
        val trimmed = url.trim()
        val match = GOOGLE_DRIVE_FILE_REGEX.matchEntire(trimmed)
            ?: GOOGLE_DRIVE_QUERY_REGEX.matchEntire(trimmed)
            ?: return trimmed
        val fileId = match.groupValues[1]
        return "https://drive.usercontent.google.com/download?id=$fileId&export=download&confirm=t"
    }

    fun isValidHttpUrl(url: String): Boolean {
        if (url.isBlank()) return false
        return try {
            val uri = Uri.parse(url)
            val scheme = uri.scheme?.lowercase()
            (scheme == "https" || scheme == "http") && !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    fun serializeCatalogCache(payload: CatalogCachePayload): String {
        val root = JSONObject()
        root.put("lastUpdatedMillis", payload.lastUpdatedMillis)

        val albumsArr = JSONArray()
        for (album in payload.albums) {
            val obj = JSONObject()
            obj.put("id", album.id)
            obj.put("title", album.title)
            obj.put("artist", album.artist)
            obj.put("version", album.version)
            obj.put("zipUrl", album.zipUrl)
            if (album.coverUrl != null) {
                obj.put("coverUrl", album.coverUrl)
            }
            albumsArr.put(obj)
        }
        root.put("albums", albumsArr)

        val knownArr = JSONArray()
        payload.knownAlbumIds.forEach { knownArr.put(it) }
        root.put("knownAlbumIds", knownArr)

        val newArr = JSONArray()
        payload.newAlbumIds.forEach { newArr.put(it) }
        root.put("newAlbumIds", newArr)

        return root.toString()
    }

    fun parseCatalogCache(rawJson: String): CatalogCachePayload? {
        return try {
            val root = JSONObject(rawJson)
            val albumsResult = parseCatalogJson(rawJson)
            val lastUpdated = root.optLong("lastUpdatedMillis", 0L)
            val knownSet = mutableSetOf<String>()
            val knownArr = root.optJSONArray("knownAlbumIds")
            if (knownArr != null) {
                for (i in 0 until knownArr.length()) {
                    knownArr.optString(i).takeIf { it.isNotBlank() }?.let(knownSet::add)
                }
            } else {
                albumsResult.albums.forEach { knownSet.add(it.id) }
            }

            val newSet = mutableSetOf<String>()
            val newArr = root.optJSONArray("newAlbumIds")
            if (newArr != null) {
                for (i in 0 until newArr.length()) {
                    newArr.optString(i).takeIf { it.isNotBlank() }?.let(newSet::add)
                }
            }

            CatalogCachePayload(
                albums = albumsResult.albums,
                knownAlbumIds = knownSet,
                newAlbumIds = newSet,
                lastUpdatedMillis = lastUpdated,
            )
        } catch (e: Exception) {
            Log.w(TAG, "ไม่สามารถอ่านแคช catalog ได้", e)
            null
        }
    }

    fun serializeLocalAlbums(albums: List<LocalAlbum>): String {
        val root = JSONObject()
        val arr = JSONArray()
        for (album in albums) {
            val obj = JSONObject()
            obj.put("id", album.id)
            obj.put("title", album.title)
            obj.put("artist", album.artist)
            obj.put("version", album.version)
            if (album.coverPath != null) {
                obj.put("coverPath", album.coverPath)
            }
            obj.put("sizeBytes", album.sizeBytes)
            obj.put("downloadedAt", album.downloadedAt)
            val tracksArr = JSONArray()
            album.trackPaths.forEach { tracksArr.put(it) }
            obj.put("trackPaths", tracksArr)
            arr.put(obj)
        }
        root.put("albums", arr)
        return root.toString()
    }

    fun parseLocalAlbums(rawJson: String): List<LocalAlbum> {
        return try {
            val root = JSONObject(rawJson)
            val arr = root.optJSONArray("albums") ?: return emptyList()
            val list = mutableListOf<LocalAlbum>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").trim()
                val title = obj.optString("title", "").trim()
                if (id.isEmpty() || title.isEmpty()) continue
                val tracks = mutableListOf<String>()
                val tracksArr = obj.optJSONArray("trackPaths")
                if (tracksArr != null) {
                    for (t in 0 until tracksArr.length()) {
                        val path = tracksArr.optString(t, "")
                        if (path.isNotBlank()) tracks.add(path)
                    }
                }
                list.add(
                    LocalAlbum(
                        id = id,
                        title = title,
                        artist = obj.optString("artist", ""),
                        version = obj.optInt("version", 1).coerceAtLeast(1),
                        coverPath = if (obj.isNull("coverPath")) null else obj.optString("coverPath", "").takeIf { it.isNotBlank() },
                        trackPaths = tracks,
                        sizeBytes = obj.optLong("sizeBytes", 0L).coerceAtLeast(0L),
                        downloadedAt = obj.optLong("downloadedAt", 0L),
                    )
                )
            }
            list
        } catch (e: Exception) {
            Log.w(TAG, "ไม่สามารถอ่านข้อมูลอัลบั้มในเครื่องได้", e)
            emptyList()
        }
    }
}
