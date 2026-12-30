package com.example.data

import java.io.File
import java.io.FileOutputStream
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.util.zip.ZipFile

object ZipExtractor {
    private const val BUFFER_SIZE = 32 * 1024
    private const val MAX_ENTRY_COUNT = 2000
    private const val MAX_TOTAL_UNCOMPRESSED_BYTES = 2L * 1024L * 1024L * 1024L // 2 GB safety cap

    /**
     * ตรวจสอบว่าไฟล์ขึ้นต้นด้วยลายเซ็น ZIP (PK) หรือไม่
     */
    fun isLikelyZipFile(file: File): Boolean {
        if (!file.exists() || file.length() < 4) return false
        return try {
            file.inputStream().use { input ->
                val header = ByteArray(4)
                val read = input.read(header)
                read >= 2 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()
            }
        } catch (_: Exception) {
            false
        }
    }

    /**
     * แตกไฟล์ zip ลงโฟลเดอร์ชั่วคราวอย่างปลอดภัย:
     * - ป้องกัน Zip Slip
     * - รองรับชื่อไฟล์ภาษาไทยทั้ง UTF-8 และ windows-874
     * - ตรวจสอบพื้นที่ว่างก่อนและระหว่างแตกไฟล์
     * - ตรวจสอบว่ามีไฟล์ .mp3 อย่างน้อย 1 ไฟล์
     */
    fun extract(
        zipFile: File,
        targetDir: File,
        availableBytesProvider: () -> Long,
        onProgress: (percent: Int) -> Unit,
        isCancelled: () -> Boolean,
    ): Int {
        if (!isLikelyZipFile(zipFile)) {
            throw IllegalStateException("ไฟล์ที่ดาวน์โหลดไม่ใช่ไฟล์ ZIP ที่สมบูรณ์")
        }

        if (targetDir.exists()) targetDir.deleteRecursively()
        targetDir.mkdirs()

        val targetCanonicalPath = targetDir.canonicalPath
        val charset = detectBestCharset(zipFile)

        var mp3Count = 0
        var totalExtractedBytes = 0L

        try {
            ZipFile(zipFile, charset).use { zip ->
                val entriesList = zip.entries().toList()
                if (entriesList.isEmpty()) {
                    throw IllegalStateException("ไฟล์ ZIP ว่างเปล่า ไม่มีข้อมูล")
                }
                if (entriesList.size > MAX_ENTRY_COUNT) {
                    throw ZipSecurityException("ไฟล์ ZIP มีจำนวนไฟล์มากเกินกำหนด")
                }

                // ตรวจสอบขนาดรวมและพื้นที่ว่างก่อนแตกไฟล์
                val declaredTotal = entriesList.sumOf { it.size.coerceAtLeast(0L) }
                val estimatedNeeded = if (declaredTotal > 0L) declaredTotal else zipFile.length() * 2L
                if (availableBytesProvider() < estimatedNeeded + AlbumStorage.MIN_FREE_BUFFER_BYTES) {
                    throw InsufficientStorageException(
                        "พื้นที่ว่างไม่เพียงพอสำหรับแตกไฟล์ (ต้องใช้ประมาณ ${AlbumStorage.formatBytes(estimatedNeeded)})"
                    )
                }

                val buffer = ByteArray(BUFFER_SIZE)
                val totalEntries = entriesList.size.coerceAtLeast(1)

                entriesList.forEachIndexed { index, entry ->
                    if (isCancelled()) {
                        throw kotlinx.coroutines.CancellationException("ยกเลิกการแตกไฟล์")
                    }

                    val rawName = entry.name
                    if (shouldSkipEntry(rawName)) {
                        return@forEachIndexed
                    }

                    // Zip Slip Protection
                    val outFile = File(targetDir, rawName)
                    val outCanonical = outFile.canonicalPath
                    if (outCanonical != targetCanonicalPath &&
                        !outCanonical.startsWith(targetCanonicalPath + File.separator)
                    ) {
                        throw ZipSecurityException("พบเส้นทางไฟล์ไม่ปลอดภัยใน ZIP: $rawName")
                    }

                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        zip.getInputStream(entry).use { input ->
                            FileOutputStream(outFile).use { output ->
                                var read: Int
                                while (input.read(buffer).also { read = it } != -1) {
                                    if (isCancelled()) {
                                        throw kotlinx.coroutines.CancellationException("ยกเลิกการแตกไฟล์")
                                    }
                                    totalExtractedBytes += read
                                    if (totalExtractedBytes > MAX_TOTAL_UNCOMPRESSED_BYTES) {
                                        throw ZipSecurityException("ขนาดไฟล์หลังแตกใหญ่เกินกำหนด")
                                    }
                                    if (availableBytesProvider() < 5L * 1024L * 1024L) {
                                        throw InsufficientStorageException("พื้นที่จัดเก็บในเครื่องเต็มระหว่างแตกไฟล์")
                                    }
                                    output.write(buffer, 0, read)
                                }
                            }
                        }
                        if (outFile.extension.equals("mp3", ignoreCase = true)) {
                            mp3Count++
                        }
                    }

                    val percent = (((index + 1).toFloat() / totalEntries) * 100f).toInt().coerceIn(0, 100)
                    onProgress(percent)
                }
            }

            if (mp3Count == 0) {
                targetDir.deleteRecursively()
                throw NoMp3FoundException("ไม่พบไฟล์เพลง .mp3 ในไฟล์ ZIP นี้ กรุณาตรวจสอบไฟล์อัลบั้ม")
            }

            return mp3Count
        } catch (e: Exception) {
            if (targetDir.exists()) targetDir.deleteRecursively()
            throw e
        }
    }

    /**
     * เลือก Charset ที่เหมาะสมสำหรับชื่อไฟล์ภาษาไทย:
     * - หากเปิดแบบ UTF-8 แล้วไม่มีปัญหาและไม่มีอักขระแทนที่ (\uFFFD) จะใช้ UTF-8
     * - มิฉะนั้นสลับเป็น windows-874 (TIS-620)
     */
    private fun detectBestCharset(zipFile: File): Charset {
        val windows874 = try {
            Charset.forName("windows-874")
        } catch (_: Exception) {
            return StandardCharsets.UTF_8
        }

        val utf8Valid = try {
            ZipFile(zipFile, StandardCharsets.UTF_8).use { utf8Zip ->
                val entries = utf8Zip.entries()
                var ok = true
                while (entries.hasMoreElements()) {
                    val name = entries.nextElement().name
                    if (name.contains('\uFFFD')) {
                        ok = false
                        break
                    }
                }
                ok
            }
        } catch (_: Exception) {
            // OpenJDK/Android ZipFile may throw IllegalArgumentException or ZipException on non-UTF-8 entry names
            false
        }

        if (utf8Valid) return StandardCharsets.UTF_8

        return try {
            ZipFile(zipFile, windows874).use { it.size() }
            windows874
        } catch (_: Exception) {
            StandardCharsets.UTF_8
        }
    }

    private fun shouldSkipEntry(entryName: String): Boolean {
        val normalized = entryName.replace('\\', '/')
        val fileName = normalized.substringAfterLast('/')
        return normalized.startsWith("__MACOSX/") ||
            normalized.contains("/__MACOSX/") ||
            fileName.startsWith("._") ||
            fileName.equals(".DS_Store", ignoreCase = true)
    }
}
