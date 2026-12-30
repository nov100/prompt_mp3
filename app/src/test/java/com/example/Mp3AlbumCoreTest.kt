package com.example

import com.example.data.AlbumStorage
import com.example.data.CatalogParser
import com.example.data.NoMp3FoundException
import com.example.data.ZipExtractor
import com.example.data.ZipSecurityException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import android.app.Application
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class Mp3AlbumCoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun catalogParser_skipsInvalidAndDuplicateItems_withoutCrashing() {
        val json = """
            {
              "albums": [
                {
                  "id": "album-001",
                  "title": "อัลบั้มแรก",
                  "artist": "ศิลปินไทย",
                  "version": 2,
                  "zipUrl": "https://example.com/album-001.zip",
                  "coverUrl": "https://example.com/cover.jpg"
                },
                {
                  "id": "album-001",
                  "title": "ซ้ำ",
                  "zipUrl": "https://example.com/dup.zip"
                },
                {
                  "id": "bad id with space!",
                  "title": "ผิดรูปแบบ",
                  "zipUrl": "https://example.com/bad.zip"
                },
                {
                  "id": "album-002",
                  "title": "ไม่มีศิลปินและปก",
                  "zipUrl": "https://example.com/album-002.zip"
                },
                {
                  "id": "album-003",
                  "title": "ลิงก์เสีย",
                  "zipUrl": "not-a-url"
                }
              ]
            }
        """.trimIndent()

        val result = CatalogParser.parseCatalogJson(json)
        assertEquals(2, result.albums.size)
        assertEquals(3, result.skippedCount)

        assertEquals("album-001", result.albums[0].id)
        assertEquals(2, result.albums[0].version)
        assertEquals("album-002", result.albums[1].id)
        assertEquals("", result.albums[1].artist)
        assertEquals(1, result.albums[1].version)
        assertEquals(null, result.albums[1].coverUrl)
    }

    @Test
    fun trackSorter_ordersByLeadingNumberThenThaiName() {
        val files = listOf(
            File("10-เพลงสิบ.mp3"),
            File("2-เพลงสอง.mp3"),
            File("01-เพลงหนึ่ง.mp3"),
            File("เพลงไม่มีเลข.mp3"),
        ).sortedWith(AlbumStorage.TRACK_FILE_COMPARATOR)

        assertEquals("01-เพลงหนึ่ง.mp3", files[0].name)
        assertEquals("2-เพลงสอง.mp3", files[1].name)
        assertEquals("10-เพลงสิบ.mp3", files[2].name)
        assertEquals("เพลงไม่มีเลข.mp3", files[3].name)
    }

    @Test
    fun zipExtractor_supportsUtf8ThaiFilenames() {
        val zipFile = tempFolder.newFile("utf8_thai.zip")
        val outDir = tempFolder.newFolder("out_utf8")
        ZipOutputStream(FileOutputStream(zipFile), StandardCharsets.UTF_8).use { zos ->
            zos.putNextEntry(ZipEntry("01-เพลงทดสอบภาษาไทย.mp3"))
            zos.write(byteArrayOf(0x49, 0x44, 0x33, 0x03))
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("cover.jpg"))
            zos.write(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()))
            zos.closeEntry()
        }

        val count = ZipExtractor.extract(
            zipFile = zipFile,
            targetDir = outDir,
            availableBytesProvider = { 500L * 1024 * 1024 },
            onProgress = {},
            isCancelled = { false },
        )

        assertEquals(1, count)
        assertTrue(File(outDir, "01-เพลงทดสอบภาษาไทย.mp3").exists())
        assertTrue(File(outDir, "cover.jpg").exists())
    }

    @Test
    fun zipExtractor_supportsWindows874ThaiFilenames() {
        val win874 = Charset.forName("windows-874")
        val zipFile = tempFolder.newFile("win874_thai.zip")
        val outDir = tempFolder.newFolder("out_win874")

        ZipOutputStream(FileOutputStream(zipFile), win874).use { zos ->
            zos.putNextEntry(ZipEntry("01-เพลงภาษาไทย.mp3"))
            zos.write(byteArrayOf(0x49, 0x44, 0x33, 0x03))
            zos.closeEntry()
        }

        val count = ZipExtractor.extract(
            zipFile = zipFile,
            targetDir = outDir,
            availableBytesProvider = { 500L * 1024 * 1024 },
            onProgress = {},
            isCancelled = { false },
        )

        assertEquals(1, count)
        val extractedMp3 = outDir.listFiles()?.firstOrNull { it.extension == "mp3" }
        assertEquals("01-เพลงภาษาไทย.mp3", extractedMp3?.name)
    }

    @Test(expected = ZipSecurityException::class)
    fun zipExtractor_blocksZipSlip() {
        val zipFile = tempFolder.newFile("slip.zip")
        val outDir = tempFolder.newFolder("out_slip")

        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            zos.putNextEntry(ZipEntry("../../evil.mp3"))
            zos.write(byteArrayOf(1, 2, 3))
            zos.closeEntry()
        }

        ZipExtractor.extract(
            zipFile = zipFile,
            targetDir = outDir,
            availableBytesProvider = { 500L * 1024 * 1024 },
            onProgress = {},
            isCancelled = { false },
        )
    }

    @Test(expected = NoMp3FoundException::class)
    fun zipExtractor_throwsWhenNoMp3Present() {
        val zipFile = tempFolder.newFile("no_mp3.zip")
        val outDir = tempFolder.newFolder("out_no_mp3")

        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            zos.putNextEntry(ZipEntry("readme.txt"))
            zos.write("hello".toByteArray())
            zos.closeEntry()
        }

        ZipExtractor.extract(
            zipFile = zipFile,
            targetDir = outDir,
            availableBytesProvider = { 500L * 1024 * 1024 },
            onProgress = {},
            isCancelled = { false },
        )
    }

    @Test
    fun catalogParser_convertsGoogleDriveViewUrlToDirectDownloadWithConfirm() {
        val converted = CatalogParser.normalizeGoogleDriveUrl(
            "https://drive.google.com/file/d/1AbCdEf_123-xyz/view?usp=sharing"
        )
        assertEquals(
            "https://drive.usercontent.google.com/download?id=1AbCdEf_123-xyz&export=download&confirm=t",
            converted,
        )

        val direct = "https://github.com/user/repo/releases/download/v1.0/album.zip"
        assertEquals(direct, CatalogParser.normalizeGoogleDriveUrl(direct))
    }

    @Test
    fun catalogParser_convertsGoogleDriveOpenAndUcUrls() {
        val expected = "https://drive.usercontent.google.com/download?id=abc_123-X&export=download&confirm=t"
        listOf(
            "https://drive.google.com/open?id=abc_123-X",
            "https://drive.google.com/uc?export=download&id=abc_123-X",
        ).forEach { assertEquals(expected, CatalogParser.normalizeGoogleDriveUrl(it)) }
    }
}
