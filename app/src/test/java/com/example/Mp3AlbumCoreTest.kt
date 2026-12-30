package com.example

import android.app.Application
import com.example.data.AlbumStorage
import com.example.data.ArchiveFormatDetector
import com.example.data.ArchivePasswordRequiredException
import com.example.data.ArchiveType
import com.example.data.CatalogParser
import com.example.data.MultiPartArchiveException
import com.example.data.RarExtractor
import com.example.data.ZipSecurityException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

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
                  "zipUrl": "https://example.com/album-001.rar",
                  "coverUrl": "https://example.com/cover.jpg"
                },
                {
                  "id": "album-001",
                  "title": "ซ้ำ",
                  "zipUrl": "https://example.com/dup.rar"
                },
                {
                  "id": "bad id with space!",
                  "title": "ผิดรูปแบบ",
                  "zipUrl": "https://example.com/bad.rar"
                },
                {
                  "id": "album-002",
                  "title": "ไม่มีศิลปินและปก",
                  "zipUrl": "https://example.com/album-002.rar"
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
    fun catalogParser_convertsGoogleDriveViewUrlToDirectDownloadWithConfirm() {
        val converted = CatalogParser.normalizeGoogleDriveUrl(
            "https://drive.google.com/file/d/1AbCdEf_123-xyz/view?usp=sharing"
        )
        assertEquals(
            "https://drive.usercontent.google.com/download?id=1AbCdEf_123-xyz&export=download&confirm=t",
            converted,
        )

        val direct = "https://github.com/user/repo/releases/download/v1.0/album.rar"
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

    @Test
    fun archiveFormatDetector_detectsRarOnlyByMagicBytes_ignoringExtension() {
        val rar4DisguisedAsBin = tempFolder.newFile("fake.bin").apply {
            writeBytes(ArchiveFormatDetector.RAR4_SIGNATURE + byteArrayOf(0x00, 0x00, 0x73, 0x00, 0x00, 0x0D, 0x00))
        }
        val rar5DisguisedAsDat = tempFolder.newFile("album.dat").apply {
            writeBytes(ArchiveFormatDetector.RAR5_SIGNATURE + byteArrayOf(0x00, 0x00, 0x00, 0x00, 0x03, 0x01, 0x00, 0x00))
        }
        val zipBytesDisguisedAsRar = tempFolder.newFile("zip_as_rar.rar").apply {
            writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00, 0x00, 0x00))
        }
        val htmlFile = tempFolder.newFile("page.rar").apply {
            writeText("<!DOCTYPE html><html></html>")
        }

        assertEquals(ArchiveType.RAR4, ArchiveFormatDetector.detect(rar4DisguisedAsBin))
        assertEquals(ArchiveType.RAR5, ArchiveFormatDetector.detect(rar5DisguisedAsDat))
        assertEquals(ArchiveType.UNKNOWN, ArchiveFormatDetector.detect(zipBytesDisguisedAsRar))
        assertEquals(ArchiveType.UNKNOWN, ArchiveFormatDetector.detect(htmlFile))
    }

    @Test
    fun archiveFormatDetector_detectsRar4EncryptedAndMultiVolumeHeaders() {
        val normalRar4 = tempFolder.newFile("normal_r4.rar").apply {
            writeBytes(ArchiveFormatDetector.RAR4_SIGNATURE + byteArrayOf(0x00, 0x00, 0x73, 0x00, 0x00, 0x0D, 0x00))
        }
        val encryptedRar4 = tempFolder.newFile("enc_r4.rar").apply {
            writeBytes(ArchiveFormatDetector.RAR4_SIGNATURE + byteArrayOf(0x00, 0x00, 0x73, 0x80.toByte(), 0x00, 0x0D, 0x00))
        }
        val multiPartRar4 = tempFolder.newFile("part_r4.rar").apply {
            writeBytes(ArchiveFormatDetector.RAR4_SIGNATURE + byteArrayOf(0x00, 0x00, 0x73, 0x01, 0x01, 0x0D, 0x00))
        }

        val normalInfo = ArchiveFormatDetector.inspectRarHeader(normalRar4)
        assertEquals(ArchiveType.RAR4, normalInfo.format)
        assertFalse(normalInfo.isEncryptedHeaders)
        assertFalse(normalInfo.isMultiVolume)

        val encInfo = ArchiveFormatDetector.inspectRarHeader(encryptedRar4)
        assertTrue(encInfo.isEncryptedHeaders)
        assertFalse(encInfo.isMultiVolume)

        val partInfo = ArchiveFormatDetector.inspectRarHeader(multiPartRar4)
        assertFalse(partInfo.isEncryptedHeaders)
        assertTrue(partInfo.isMultiVolume)
    }

    @Test
    fun archiveFormatDetector_detectsRar5EncryptedAndMultiVolumeHeaders() {
        val normalRar5 = tempFolder.newFile("normal_r5.rar").apply {
            writeBytes(ArchiveFormatDetector.RAR5_SIGNATURE + byteArrayOf(0, 0, 0, 0, 0x03, 0x01, 0x00, 0x00))
        }
        val encryptedRar5 = tempFolder.newFile("enc_r5.rar").apply {
            writeBytes(ArchiveFormatDetector.RAR5_SIGNATURE + byteArrayOf(0, 0, 0, 0, 0x03, 0x04, 0x00, 0x00))
        }
        val multiPartRar5 = tempFolder.newFile("part_r5.rar").apply {
            writeBytes(ArchiveFormatDetector.RAR5_SIGNATURE + byteArrayOf(0, 0, 0, 0, 0x03, 0x01, 0x00, 0x01))
        }

        val normalInfo = ArchiveFormatDetector.inspectRarHeader(normalRar5)
        assertEquals(ArchiveType.RAR5, normalInfo.format)
        assertFalse(normalInfo.isEncryptedHeaders)
        assertFalse(normalInfo.isMultiVolume)

        assertTrue(ArchiveFormatDetector.inspectRarHeader(encryptedRar5).isEncryptedHeaders)
        assertTrue(ArchiveFormatDetector.inspectRarHeader(multiPartRar5).isMultiVolume)
    }

    @Test(expected = ArchivePasswordRequiredException::class)
    fun rarExtractor_rejectsEncryptedRar4HeaderInThai() {
        val encryptedRar4 = tempFolder.newFile("pw_r4.rar").apply {
            writeBytes(ArchiveFormatDetector.RAR4_SIGNATURE + byteArrayOf(0x00, 0x00, 0x73, 0x80.toByte(), 0x00, 0x0D, 0x00))
        }
        val outDir = tempFolder.newFolder("out_pw_r4")
        RarExtractor.extract(
            rarFile = encryptedRar4,
            targetDir = outDir,
            availableBytesProvider = { 500L * 1024 * 1024 },
            onProgress = {},
            isCancelled = { false },
        )
    }

    @Test(expected = MultiPartArchiveException::class)
    fun rarExtractor_rejectsMultiPartRar5HeaderInThai() {
        val multiPartRar5 = tempFolder.newFile("mp_r5.rar").apply {
            writeBytes(ArchiveFormatDetector.RAR5_SIGNATURE + byteArrayOf(0, 0, 0, 0, 0x03, 0x01, 0x00, 0x01))
        }
        val outDir = tempFolder.newFolder("out_mp_r5")
        RarExtractor.extract(
            rarFile = multiPartRar5,
            targetDir = outDir,
            availableBytesProvider = { 500L * 1024 * 1024 },
            onProgress = {},
            isCancelled = { false },
        )
    }

    @Test
    fun rarExtractor_blocksPathTraversalVariants() {
        val targetDir = tempFolder.newFolder("safe_rar_target")
        val unsafePaths = listOf(
            "../evil.mp3",
            "..\\evil.mp3",
            "folder/../../evil.mp3",
            "/etc/passwd",
            "C:\\Windows\\system32\\cmd.exe",
            "   ",
        )
        unsafePaths.forEach { badPath ->
            var threw = false
            try {
                RarExtractor.resolveSafeOutputFile(targetDir, badPath)
            } catch (_: ZipSecurityException) {
                threw = true
            }
            assertTrue("Expected ZipSecurityException for path: $badPath", threw)
        }

        val safeThai = RarExtractor.resolveSafeOutputFile(targetDir, "อัลบั้ม\\01-เพลงภาษาไทย.mp3")
        assertTrue(safeThai.canonicalPath.startsWith(targetDir.canonicalPath + File.separator))
        assertEquals("01-เพลงภาษาไทย.mp3", safeThai.name)
    }
}
