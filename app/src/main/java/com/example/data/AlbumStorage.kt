package com.example.data

import android.content.Context
import android.os.StatFs
import java.io.File
import java.text.Collator
import java.util.Locale

class AlbumStorage(private val context: Context) {
    private val rootDir: File get() = context.filesDir
    val albumsRootDir: File get() = File(rootDir, "albums").apply { mkdirs() }
    val downloadsDir: File get() = File(rootDir, "downloads").apply { mkdirs() }
    val tempExtractRootDir: File get() = File(rootDir, "tmp_extract").apply { mkdirs() }
    val tempBackupRootDir: File get() = File(rootDir, "tmp_backup").apply { mkdirs() }
    private val cacheDir: File get() = File(rootDir, "cache").apply { mkdirs() }

    private val catalogCacheFile: File get() = File(cacheDir, "catalog_cache.json")
    private val localAlbumsFile: File get() = File(cacheDir, "local_albums.json")

    private val lock = Any()

    fun albumDir(albumId: String): File = File(albumsRootDir, sanitizeId(albumId))
    fun tempExtractDir(albumId: String): File = File(tempExtractRootDir, sanitizeId(albumId))
    fun tempBackupDir(albumId: String): File = File(tempBackupRootDir, sanitizeId(albumId))
    fun downloadPartFile(albumId: String, version: Int, zipUrl: String): File =
        File(downloadsDir, "${sanitizeId(albumId)}@v$version-${Integer.toHexString(zipUrl.hashCode())}.zip.part")

    /** ลบไฟล์โหลดค้างของอัลบั้มนี้ ยกเว้นไฟล์ที่ระบุใน keep */
    fun clearDownloadPart(albumId: String, keep: File? = null) {
        val id = sanitizeId(albumId)
        downloadsDir.listFiles()
            ?.filter { it.name == "$id.zip.part" || (it.name.startsWith("$id@") && it.name.endsWith(".zip.part")) }
            ?.filter { it.name != keep?.name }
            ?.forEach { it.delete() }
    }

    private fun sanitizeId(albumId: String): String {
        require(albumId.matches(Regex("^[a-zA-Z0-9_-]+$"))) {
            "รหัสอัลบั้มไม่ถูกต้อง"
        }
        return albumId
    }

    fun getAvailableBytes(): Long {
        return try {
            val stat = StatFs(rootDir.absolutePath)
            stat.availableBytes
        } catch (_: Exception) {
            Long.MAX_VALUE
        }
    }

    fun hasEnoughSpace(requiredBytes: Long, safetyBufferBytes: Long = MIN_FREE_BUFFER_BYTES): Boolean {
        return getAvailableBytes() >= (requiredBytes + safetyBufferBytes)
    }

    fun saveCatalogCache(payload: CatalogCachePayload) {
        synchronized(lock) {
            writeAtomic(catalogCacheFile, CatalogParser.serializeCatalogCache(payload))
        }
    }

    fun loadCatalogCache(): CatalogCachePayload? {
        synchronized(lock) {
            if (!catalogCacheFile.exists()) return null
            return try {
                CatalogParser.parseCatalogCache(catalogCacheFile.readText(Charsets.UTF_8))
            } catch (_: Exception) {
                null
            }
        }
    }

    fun loadLocalAlbums(): List<LocalAlbum> {
        synchronized(lock) {
            if (!localAlbumsFile.exists()) return emptyList()
            val parsed = try {
                CatalogParser.parseLocalAlbums(localAlbumsFile.readText(Charsets.UTF_8))
            } catch (_: Exception) {
                emptyList()
            }
            // กรองเฉพาะอัลบั้มที่ไฟล์เพลงยังอยู่จริงบนเครื่อง
            return parsed.mapNotNull { album ->
                val dir = albumDir(album.id)
                if (!dir.exists()) return@mapNotNull null
                val validTracks = album.trackPaths.filter { File(it).exists() }
                if (validTracks.isEmpty()) {
                    val rescanned = scanMp3Files(dir)
                    if (rescanned.isEmpty()) return@mapNotNull null
                    album.copy(
                        trackPaths = rescanned.map { it.absolutePath },
                        coverPath = album.coverPath?.takeIf { File(it).exists() } ?: findCoverImage(dir)?.absolutePath,
                        sizeBytes = calculateDirectorySize(dir),
                    )
                } else {
                    album.copy(
                        trackPaths = validTracks,
                        coverPath = album.coverPath?.takeIf { File(it).exists() } ?: findCoverImage(dir)?.absolutePath,
                    )
                }
            }.sortedByDescending { it.downloadedAt }
        }
    }

    fun saveLocalAlbum(album: LocalAlbum) {
        synchronized(lock) {
            val current = loadLocalAlbumsRaw().toMutableList()
            current.removeAll { it.id == album.id }
            current.add(album)
            writeAtomic(localAlbumsFile, CatalogParser.serializeLocalAlbums(current))
        }
    }

    fun deleteLocalAlbum(albumId: String): Boolean {
        synchronized(lock) {
            val dir = albumDir(albumId)
            val tmp = tempExtractDir(albumId)
            val backup = tempBackupDir(albumId)

            val deletedDir = if (dir.exists()) dir.deleteRecursively() else true
            clearDownloadPart(albumId)
            if (tmp.exists()) tmp.deleteRecursively()
            if (backup.exists()) backup.deleteRecursively()

            val current = loadLocalAlbumsRaw().toMutableList()
            current.removeAll { it.id == albumId }
            writeAtomic(localAlbumsFile, CatalogParser.serializeLocalAlbums(current))
            return deletedDir
        }
    }

    private fun loadLocalAlbumsRaw(): List<LocalAlbum> {
        if (!localAlbumsFile.exists()) return emptyList()
        return try {
            CatalogParser.parseLocalAlbums(localAlbumsFile.readText(Charsets.UTF_8))
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun writeAtomic(target: File, content: String) {
        val parent = target.parentFile ?: rootDir
        parent.mkdirs()
        val temp = File(parent, "${target.name}.tmp")
        temp.writeText(content, Charsets.UTF_8)
        if (target.exists() && !target.delete()) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
            return
        }
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
    }

    /**
     * สลับโฟลเดอร์อัลบั้มใหม่แทนของเก่าอย่างปลอดภัย
     * ของเก่าจะไม่ถูกลบจนกว่าของใหม่จะถูกย้ายสำเร็จ
     */
    fun commitExtractedAlbum(
        albumId: String,
        title: String,
        artist: String,
        version: Int,
        extractedDir: File,
    ): LocalAlbum {
        synchronized(lock) {
            val mp3Files = scanMp3Files(extractedDir)
            if (mp3Files.isEmpty()) {
                extractedDir.deleteRecursively()
                throw NoMp3FoundException("ไม่พบไฟล์เพลง (.mp3) ในอัลบั้มนี้")
            }

            val liveDir = albumDir(albumId)
            val backupDir = tempBackupDir(albumId)
            if (backupDir.exists()) backupDir.deleteRecursively()

            val hadExisting = liveDir.exists()
            if (hadExisting) {
                if (!liveDir.renameTo(backupDir)) {
                    // Fallback: copy existing to backup
                    liveDir.copyRecursively(backupDir, overwrite = true)
                    liveDir.deleteRecursively()
                }
            }

            try {
                liveDir.parentFile?.mkdirs()
                if (!extractedDir.renameTo(liveDir)) {
                    extractedDir.copyRecursively(liveDir, overwrite = true)
                    extractedDir.deleteRecursively()
                }

                val finalMp3s = scanMp3Files(liveDir)
                if (finalMp3s.isEmpty()) {
                    throw NoMp3FoundException("ไม่สามารถบันทึกไฟล์เพลงได้ กรุณาลองใหม่")
                }

                val coverFile = findCoverImage(liveDir)
                val sizeBytes = calculateDirectorySize(liveDir)
                val localAlbum = LocalAlbum(
                    id = albumId,
                    title = title,
                    artist = artist,
                    version = version,
                    coverPath = coverFile?.absolutePath,
                    trackPaths = finalMp3s.map { it.absolutePath },
                    sizeBytes = sizeBytes,
                    downloadedAt = System.currentTimeMillis(),
                )
                saveLocalAlbum(localAlbum)

                // ยืนยันสำเร็จแล้วจึงลบไฟล์สำรองของเก่า
                if (backupDir.exists()) backupDir.deleteRecursively()
                return localAlbum
            } catch (e: Exception) {
                // Rollback คืนของเก่าหากย้ายของใหม่ล้มเหลว
                if (liveDir.exists()) liveDir.deleteRecursively()
                if (hadExisting && backupDir.exists()) {
                    if (!backupDir.renameTo(liveDir)) {
                        backupDir.copyRecursively(liveDir, overwrite = true)
                        backupDir.deleteRecursively()
                    }
                }
                if (extractedDir.exists()) extractedDir.deleteRecursively()
                throw e
            }
        }
    }

    fun buildTrackItems(album: LocalAlbum): List<TrackItem> {
        val dir = albumDir(album.id)
        val sortedFiles = album.trackPaths
            .map { File(it) }
            .filter { it.exists() }
            .ifEmpty { if (dir.exists()) scanMp3Files(dir) else emptyList() }
            .sortedWith(TRACK_FILE_COMPARATOR)

        return sortedFiles.mapIndexed { index, file ->
            TrackItem(
                albumId = album.id,
                albumTitle = album.title,
                artist = album.artist,
                title = formatTrackTitle(file.name),
                filePath = file.absolutePath,
                coverPath = album.coverPath?.takeIf { File(it).exists() },
                trackOrder = index + 1,
            )
        }
    }

    fun scanMp3Files(dir: File): List<File> {
        if (!dir.exists()) return emptyList()
        return dir.walkTopDown()
            .filter { file ->
                file.isFile &&
                    file.extension.equals("mp3", ignoreCase = true) &&
                    !isIgnoredZipArtifact(file)
            }
            .toList()
            .sortedWith(TRACK_FILE_COMPARATOR)
    }

    fun findCoverImage(dir: File): File? {
        if (!dir.exists()) return null
        val imageExtensions = setOf("jpg", "jpeg", "png", "webp")
        val allImages = dir.walkTopDown()
            .filter { file ->
                file.isFile &&
                    file.extension.lowercase(Locale.ROOT) in imageExtensions &&
                    !isIgnoredZipArtifact(file)
            }
            .toList()
            .sortedBy { it.relativeTo(dir).path.lowercase(Locale.ROOT) }

        if (allImages.isEmpty()) return null

        // ลำดับความสำคัญ: cover.jpg / cover.png (ใน root ก่อน แล้วค่อยในโฟลเดอร์ย่อย)
        val preferredNames = setOf("cover.jpg", "cover.jpeg", "cover.png")
        val rootPreferred = allImages.firstOrNull {
            it.parentFile == dir && it.name.lowercase(Locale.ROOT) in preferredNames
        }
        if (rootPreferred != null) return rootPreferred

        val anyPreferred = allImages.firstOrNull {
            it.name.lowercase(Locale.ROOT) in preferredNames
        }
        if (anyPreferred != null) return anyPreferred

        return allImages.first()
    }

    private fun isIgnoredZipArtifact(file: File): Boolean {
        val path = file.path
        return path.contains("__MACOSX") || file.name.startsWith("._")
    }

    fun calculateDirectorySize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown()
            .filter { it.isFile }
            .sumOf { it.length() }
    }

    companion object {
        const val MIN_FREE_BUFFER_BYTES = 20L * 1024L * 1024L // 20 MB buffer
        private val LEADING_NUMBER_REGEX = Regex("^\\s*(\\d+)")
        private val CLEAN_PREFIX_REGEX = Regex("^\\s*\\d+\\s*[-._)]*\\s*")
        private val THAI_COLLATOR = Collator.getInstance(Locale.forLanguageTag("th-TH")).apply {
            strength = Collator.PRIMARY
        }

        val TRACK_FILE_COMPARATOR = Comparator<File> { a, b ->
            val numA = extractLeadingNumber(a.name)
            val numB = extractLeadingNumber(b.name)
            when {
                numA != null && numB != null && numA != numB -> numA.compareTo(numB)
                numA != null && numB == null -> -1
                numA == null && numB != null -> 1
                else -> THAI_COLLATOR.compare(a.name, b.name)
            }
        }

        fun extractLeadingNumber(fileName: String): Int? {
            return LEADING_NUMBER_REGEX.find(fileName)?.groupValues?.getOrNull(1)?.toIntOrNull()
        }

        fun formatTrackTitle(fileName: String): String {
            val withoutExt = fileName.substringBeforeLast('.')
            val cleaned = CLEAN_PREFIX_REGEX.replaceFirst(withoutExt, "").trim()
            return if (cleaned.isNotEmpty()) cleaned else withoutExt.trim()
        }

        fun formatBytes(bytes: Long): String {
            if (bytes <= 0L) return "0 MB"
            val kb = 1024.0
            val mb = kb * 1024.0
            val gb = mb * 1024.0
            return when {
                bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
                bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
                else -> String.format(Locale.US, "%.0f KB", bytes / kb)
            }
        }
    }
}

class NoMp3FoundException(message: String) : Exception(message)
class InsufficientStorageException(message: String) : Exception(message)
class ZipSecurityException(message: String) : Exception(message)
class ArchivePasswordRequiredException(message: String) : Exception(message)
class MultiPartArchiveException(message: String) : Exception(message)
