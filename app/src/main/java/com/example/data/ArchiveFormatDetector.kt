package com.example.data

import java.io.File
import java.io.RandomAccessFile

enum class ArchiveType {
    ZIP,
    RAR4,
    RAR5,
    UNKNOWN,
}

data class RarHeaderInfo(
    val format: ArchiveType,
    val isEncryptedHeaders: Boolean = false,
    val isMultiVolume: Boolean = false,
)

/**
 * ตรวจสอบชนิดไฟล์บีบอัดจาก magic bytes เท่านั้น (ไม่ดูนามสกุลไฟล์หรือ URL)
 */
object ArchiveFormatDetector {
    // RAR5 signature: "Rar!\x1A\x07\x01\x00" (8 bytes)
    val RAR5_SIGNATURE = byteArrayOf(
        0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00,
    )

    // RAR4 (RAR 1.5–4.x) signature: "Rar!\x1A\x07\x00" (7 bytes)
    val RAR4_SIGNATURE = byteArrayOf(
        0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00,
    )

    // ZIP local header / empty archive / spanned archive signatures
    private val ZIP_LOCAL_HEADER = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
    private val ZIP_EMPTY_ARCHIVE = byteArrayOf(0x50, 0x4B, 0x05, 0x06)
    private val ZIP_SPANNED_ARCHIVE = byteArrayOf(0x50, 0x4B, 0x07, 0x08)

    private const val RAR4_HEAD_TYPE_MAIN = 0x73
    private const val RAR4_MHD_VOLUME = 0x0001
    private const val RAR4_MHD_PASSWORD = 0x0080
    private const val RAR4_MHD_FIRSTVOLUME = 0x0100

    private const val RAR5_HEAD_TYPE_MAIN = 1L
    private const val RAR5_HEAD_TYPE_CRYPT = 4L
    private const val RAR5_HFL_EXTRA = 0x0001L
    private const val RAR5_AFL_VOLUME = 0x0001L
    private const val RAR5_AFL_VOLNUMBER = 0x0002L

    fun detect(file: File): ArchiveType {
        if (!file.exists() || !file.isFile || file.length() < 4) return ArchiveType.UNKNOWN
        return try {
            val buffer = ByteArray(8)
            val read = file.inputStream().use { it.read(buffer) }
            detect(buffer, read)
        } catch (_: Exception) {
            ArchiveType.UNKNOWN
        }
    }

    fun detect(header: ByteArray, length: Int = header.size): ArchiveType {
        if (length >= RAR5_SIGNATURE.size && matchesPrefix(header, length, RAR5_SIGNATURE)) {
            return ArchiveType.RAR5
        }
        if (length >= RAR4_SIGNATURE.size && matchesPrefix(header, length, RAR4_SIGNATURE)) {
            return ArchiveType.RAR4
        }
        if (length >= 4 && (
                matchesPrefix(header, length, ZIP_LOCAL_HEADER) ||
                    matchesPrefix(header, length, ZIP_EMPTY_ARCHIVE) ||
                    matchesPrefix(header, length, ZIP_SPANNED_ARCHIVE)
                )
        ) {
            return ArchiveType.ZIP
        }
        return ArchiveType.UNKNOWN
    }

    /**
     * อ่านส่วนหัวแบบเร็วของไฟล์ RAR4/RAR5 เพื่อตรวจจับการเข้ารหัสส่วนหัวและไฟล์หลายพาร์ต
     */
    fun inspectRarHeader(file: File): RarHeaderInfo {
        val type = detect(file)
        if (type != ArchiveType.RAR4 && type != ArchiveType.RAR5) {
            return RarHeaderInfo(format = type)
        }
        return try {
            RandomAccessFile(file, "r").use { raf ->
                when (type) {
                    ArchiveType.RAR4 -> inspectRar4MainHeader(raf)
                    ArchiveType.RAR5 -> inspectRar5FirstHeaders(raf)
                    else -> RarHeaderInfo(format = type)
                }
            }
        } catch (_: Exception) {
            RarHeaderInfo(format = type)
        }
    }

    private fun inspectRar4MainHeader(raf: RandomAccessFile): RarHeaderInfo {
        if (raf.length() < RAR4_SIGNATURE.size + 7) {
            return RarHeaderInfo(format = ArchiveType.RAR4)
        }
        raf.seek(RAR4_SIGNATURE.size.toLong())
        raf.skipBytes(2) // HEAD_CRC (2 bytes)
        val headType = raf.readUnsignedByte()
        if (headType != RAR4_HEAD_TYPE_MAIN) {
            return RarHeaderInfo(format = ArchiveType.RAR4)
        }
        val flagLo = raf.readUnsignedByte()
        val flagHi = raf.readUnsignedByte()
        val flags = flagLo or (flagHi shl 8)
        val isMultiVolume = (flags and RAR4_MHD_VOLUME) != 0 || (flags and RAR4_MHD_FIRSTVOLUME) != 0
        val isEncryptedHeaders = (flags and RAR4_MHD_PASSWORD) != 0
        return RarHeaderInfo(
            format = ArchiveType.RAR4,
            isEncryptedHeaders = isEncryptedHeaders,
            isMultiVolume = isMultiVolume,
        )
    }

    private fun inspectRar5FirstHeaders(raf: RandomAccessFile): RarHeaderInfo {
        if (raf.length() < RAR5_SIGNATURE.size + 8) {
            return RarHeaderInfo(format = ArchiveType.RAR5)
        }
        var offset = RAR5_SIGNATURE.size.toLong()
        var isEncryptedHeaders = false
        var isMultiVolume = false

        // ตรวจบล็อกส่วนหัวแรกๆ (ปกติ CRYPT หรือ MAIN อยู่บล็อกแรก)
        repeat(2) {
            if (offset + 4 >= raf.length()) return@repeat
            raf.seek(offset)
            raf.skipBytes(4) // Header CRC32 (4 bytes)
            val headerSize = readVInt(raf) ?: return@repeat
            val headerStart = raf.filePointer
            val headerType = readVInt(raf) ?: return@repeat
            val headerFlags = readVInt(raf) ?: return@repeat

            when (headerType) {
                RAR5_HEAD_TYPE_CRYPT -> {
                    isEncryptedHeaders = true
                    return RarHeaderInfo(
                        format = ArchiveType.RAR5,
                        isEncryptedHeaders = true,
                        isMultiVolume = isMultiVolume,
                    )
                }
                RAR5_HEAD_TYPE_MAIN -> {
                    if ((headerFlags and RAR5_HFL_EXTRA) != 0L) {
                        readVInt(raf) ?: return@repeat // Extra area size
                    }
                    val archiveFlags = readVInt(raf) ?: 0L
                    if ((archiveFlags and RAR5_AFL_VOLUME) != 0L ||
                        (archiveFlags and RAR5_AFL_VOLNUMBER) != 0L
                    ) {
                        isMultiVolume = true
                    }
                    return RarHeaderInfo(
                        format = ArchiveType.RAR5,
                        isEncryptedHeaders = isEncryptedHeaders,
                        isMultiVolume = isMultiVolume,
                    )
                }
            }

            offset = headerStart + headerSize
        }

        return RarHeaderInfo(
            format = ArchiveType.RAR5,
            isEncryptedHeaders = isEncryptedHeaders,
            isMultiVolume = isMultiVolume,
        )
    }

    private fun readVInt(raf: RandomAccessFile): Long? {
        var result = 0L
        var shift = 0
        while (shift <= 63) {
            val b = raf.read()
            if (b == -1) return null
            result = result or ((b and 0x7F).toLong() shl shift)
            if ((b and 0x80) == 0) return result
            shift += 7
        }
        return null
    }

    private fun matchesPrefix(data: ByteArray, length: Int, prefix: ByteArray): Boolean {
        if (length < prefix.size) return false
        for (i in prefix.indices) {
            if (data[i] != prefix[i]) return false
        }
        return true
    }
}
