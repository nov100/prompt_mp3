package com.example.data

import kotlinx.coroutines.CancellationException
import net.sf.sevenzipjbinding.ArchiveFormat
import net.sf.sevenzipjbinding.ExtractAskMode
import net.sf.sevenzipjbinding.ExtractOperationResult
import net.sf.sevenzipjbinding.IArchiveExtractCallback
import net.sf.sevenzipjbinding.IArchiveOpenCallback
import net.sf.sevenzipjbinding.IArchiveOpenVolumeCallback
import net.sf.sevenzipjbinding.ICryptoGetTextPassword
import net.sf.sevenzipjbinding.IInArchive
import net.sf.sevenzipjbinding.IInStream
import net.sf.sevenzipjbinding.ISequentialOutStream
import net.sf.sevenzipjbinding.PropID
import net.sf.sevenzipjbinding.SevenZip
import net.sf.sevenzipjbinding.SevenZipException
import net.sf.sevenzipjbinding.impl.RandomAccessFileInStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile

object RarExtractor {
    private const val MAX_ENTRY_COUNT = 2000
    private const val MAX_TOTAL_UNCOMPRESSED_BYTES = 2L * 1024L * 1024L * 1024L // 2 GB safety cap
    private const val MIN_MID_EXTRACT_FREE_BYTES = 5L * 1024L * 1024L // 5 MB safety floor
    private val WINDOWS_DRIVE_PREFIX_REGEX = Regex("^[a-zA-Z]:")

    @Volatile
    private var sevenZipInitialized = false

    private fun ensureInitialized() {
        if (sevenZipInitialized || SevenZip.isInitializedSuccessfully()) {
            sevenZipInitialized = true
            return
        }
        synchronized(this) {
            if (!sevenZipInitialized && !SevenZip.isInitializedSuccessfully()) {
                System.loadLibrary("7-Zip-JBinding")
                SevenZip.initLoadedLibraries()
                sevenZipInitialized = true
            }
        }
    }

    /**
     * ตรวจสอบเส้นทางไฟล์ภายใน RAR เพื่อป้องกัน Path Traversal / Zip Slip
     * คืนค่า File ปลายทางที่ปลอดภัยภายใต้ targetDir
     */
    fun resolveSafeOutputFile(targetDir: File, rawPath: String): File {
        val normalized = rawPath.replace('\\', '/')
        if (normalized.isBlank() ||
            normalized.startsWith("/") ||
            WINDOWS_DRIVE_PREFIX_REGEX.containsMatchIn(normalized)
        ) {
            throw ZipSecurityException("พบเส้นทางไฟล์ไม่ปลอดภัยใน RAR: $rawPath")
        }
        val segments = normalized.split('/')
        if (segments.any { it == ".." }) {
            throw ZipSecurityException("พบเส้นทางไฟล์ไม่ปลอดภัยใน RAR: $rawPath")
        }

        val targetCanonical = targetDir.canonicalPath
        val outFile = File(targetDir, normalized)
        val outCanonical = outFile.canonicalPath
        if (outCanonical != targetCanonical &&
            !outCanonical.startsWith(targetCanonical + File.separator)
        ) {
            throw ZipSecurityException("พบเส้นทางไฟล์ไม่ปลอดภัยใน RAR: $rawPath")
        }
        return outFile
    }

    /**
     * แตกไฟล์ RAR (ทั้ง RAR4 และ RAR5) ลงโฟลเดอร์ชั่วคราวอย่างปลอดภัย
     * ใช้มาตรฐานการป้องกันเดียวกับ ZipExtractor ทุกประการ
     */
    fun extract(
        rarFile: File,
        targetDir: File,
        availableBytesProvider: () -> Long,
        onProgress: (percent: Int) -> Unit,
        isCancelled: () -> Boolean,
    ): Int {
        val headerInfo = ArchiveFormatDetector.inspectRarHeader(rarFile)
        if (headerInfo.format != ArchiveType.RAR4 && headerInfo.format != ArchiveType.RAR5) {
            throw IllegalStateException("ไฟล์ที่ดาวน์โหลดไม่ใช่ไฟล์ RAR ที่สมบูรณ์")
        }
        if (headerInfo.isEncryptedHeaders) {
            throw ArchivePasswordRequiredException("ไฟล์ RAR นี้มีการตั้งรหัสผ่าน แอปยังไม่รองรับไฟล์ที่เข้ารหัส")
        }
        if (headerInfo.isMultiVolume) {
            throw MultiPartArchiveException("ไฟล์ RAR นี้ถูกแบ่งเป็นหลายพาร์ต กรุณารวมเป็นไฟล์เดียวแล้วอัปโหลดใหม่")
        }

        if (targetDir.exists()) targetDir.deleteRecursively()
        targetDir.mkdirs()

        val sevenZipFormat = if (headerInfo.format == ArchiveType.RAR5) {
            ArchiveFormat.RAR5
        } else {
            ArchiveFormat.RAR
        }

        try {
            ensureInitialized()

            var mp3Count = 0
            RandomAccessFile(rarFile, "r").use { raf ->
                val inStream = RandomAccessFileInStream(raf)
                val openCallback = GuardedOpenCallback(isCancelled)
                var inArchive: IInArchive? = null
                try {
                    inArchive = try {
                        SevenZip.openInArchive(sevenZipFormat, inStream, openCallback)
                    } catch (e: Throwable) {
                        throw translateSevenZipThrowable(e, openCallback)
                    }

                    val archive = inArchive ?: throw IllegalStateException("ไม่สามารถเปิดไฟล์ RAR ได้")

                    val itemCount = archive.numberOfItems
                    if (itemCount <= 0) {
                        throw IllegalStateException("ไฟล์ RAR ว่างเปล่า ไม่มีข้อมูล")
                    }
                    if (itemCount > MAX_ENTRY_COUNT) {
                        throw ZipSecurityException("ไฟล์ RAR มีจำนวนไฟล์มากเกินกำหนด")
                    }

                    // ตรวจคุณสมบัติไฟล์รวมว่าเป็นหลายพาร์ตหรือไม่
                    if (isArchiveMultiVolume(archive)) {
                        throw MultiPartArchiveException("ไฟล์ RAR นี้ถูกแบ่งเป็นหลายพาร์ต กรุณารวมเป็นไฟล์เดียวแล้วอัปโหลดใหม่")
                    }

                    val fileIndices = mutableListOf<Int>()
                    val entryOutputFiles = mutableMapOf<Int, File>()
                    var declaredTotalSize = 0L

                    for (i in 0 until itemCount) {
                        if (isCancelled()) {
                            throw CancellationException("ยกเลิกการแตกไฟล์")
                        }

                        val isEncrypted = (safeGetProperty(archive, i, PropID.ENCRYPTED) as? Boolean) == true
                        if (isEncrypted) {
                            throw ArchivePasswordRequiredException("ไฟล์ RAR นี้มีการตั้งรหัสผ่าน แอปยังไม่รองรับไฟล์ที่เข้ารหัส")
                        }

                        val isItemVolume = (safeGetProperty(archive, i, PropID.IS_VOLUME) as? Boolean) == true
                        if (isItemVolume) {
                            throw MultiPartArchiveException("ไฟล์ RAR นี้ถูกแบ่งเป็นหลายพาร์ต กรุณารวมเป็นไฟล์เดียวแล้วอัปโหลดใหม่")
                        }

                        val rawPath = archive.getStringProperty(i, PropID.PATH).orEmpty()
                        if (rawPath.isBlank() || shouldSkipEntry(rawPath)) {
                            continue
                        }

                        val outFile = resolveSafeOutputFile(targetDir, rawPath)
                        val isFolder = (safeGetProperty(archive, i, PropID.IS_FOLDER) as? Boolean) == true
                        if (isFolder) {
                            outFile.mkdirs()
                            continue
                        }

                        val size = (safeGetProperty(archive, i, PropID.SIZE) as? Long)?.coerceAtLeast(0L) ?: 0L
                        declaredTotalSize += size
                        fileIndices.add(i)
                        entryOutputFiles[i] = outFile
                    }

                    // ตรวจสอบพื้นที่ว่างก่อนแตกไฟล์
                    val estimatedNeeded = if (declaredTotalSize > 0L) declaredTotalSize else rarFile.length() * 2L
                    if (availableBytesProvider() < estimatedNeeded + AlbumStorage.MIN_FREE_BUFFER_BYTES) {
                        throw InsufficientStorageException(
                            "พื้นที่ว่างไม่เพียงพอสำหรับแตกไฟล์ (ต้องใช้ประมาณ ${AlbumStorage.formatBytes(estimatedNeeded)})"
                        )
                    }

                    if (fileIndices.isEmpty()) {
                        throw NoMp3FoundException("ไม่พบไฟล์เพลง .mp3 ในไฟล์ RAR นี้ กรุณาตรวจสอบไฟล์อัลบั้ม")
                    }

                    val extractCallback = GuardedExtractCallback(
                        entryOutputFiles = entryOutputFiles,
                        declaredTotalSize = declaredTotalSize,
                        availableBytesProvider = availableBytesProvider,
                        onProgress = onProgress,
                        isCancelled = isCancelled,
                    )

                    try {
                        archive.extract(fileIndices.toIntArray(), false, extractCallback)
                    } catch (e: Throwable) {
                        extractCallback.closeCurrentStreamQuietly()
                        throw translateSevenZipThrowable(e, openCallback, extractCallback)
                    } finally {
                        extractCallback.closeCurrentStreamQuietly()
                    }

                    mp3Count = extractCallback.mp3Count
                } finally {
                    try {
                        inArchive?.close()
                    } catch (_: Exception) {
                    }
                }
            }

            if (mp3Count == 0) {
                targetDir.deleteRecursively()
                throw NoMp3FoundException("ไม่พบไฟล์เพลง .mp3 ในไฟล์ RAR นี้ กรุณาตรวจสอบไฟล์อัลบั้ม")
            }

            return mp3Count
        } catch (e: Exception) {
            if (targetDir.exists()) targetDir.deleteRecursively()
            throw e
        } catch (t: Throwable) {
            if (targetDir.exists()) targetDir.deleteRecursively()
            throw IllegalStateException("ไม่สามารถแตกไฟล์ RAR ได้ (${t.message ?: "ไลบรารีไม่พร้อมใช้งาน"})", t)
        }
    }

    private fun isArchiveMultiVolume(archive: IInArchive): Boolean {
        val isVol = safeGetArchiveProperty(archive, PropID.IS_VOLUME) as? Boolean
        if (isVol == true) return true
        val numVolumes = safeGetArchiveProperty(archive, PropID.NUM_VOLUMES) as? Number
        if (numVolumes != null && numVolumes.toLong() > 1L) return true
        return false
    }

    private fun safeGetProperty(archive: IInArchive, index: Int, propId: PropID): Any? {
        return try {
            archive.getProperty(index, propId)
        } catch (_: Exception) {
            null
        }
    }

    private fun safeGetArchiveProperty(archive: IInArchive, propId: PropID): Any? {
        return try {
            archive.getArchiveProperty(propId)
        } catch (_: Exception) {
            null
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

    private fun translateSevenZipThrowable(
        t: Throwable,
        openCallback: GuardedOpenCallback,
        extractCallback: GuardedExtractCallback? = null,
    ): Exception {
        extractCallback?.fatalError?.let { return it }
        openCallback.fatalError?.let { return it }

        val msg = t.message.orEmpty().lowercase()
        return when {
            t is CancellationException -> t
            t is ArchivePasswordRequiredException -> t
            t is MultiPartArchiveException -> t
            t is InsufficientStorageException -> t
            t is ZipSecurityException -> t
            t is NoMp3FoundException -> t
            msg.contains("password") || msg.contains("encrypt") ->
                ArchivePasswordRequiredException("ไฟล์ RAR นี้มีการตั้งรหัสผ่าน แอปยังไม่รองรับไฟล์ที่เข้ารหัส")
            msg.contains("volume") || msg.contains("next part") ->
                MultiPartArchiveException("ไฟล์ RAR นี้ถูกแบ่งเป็นหลายพาร์ต กรุณารวมเป็นไฟล์เดียวแล้วอัปโหลดใหม่")
            else -> IllegalStateException("แตกไฟล์ RAR ไม่สำเร็จ: ${t.message ?: "ไฟล์อาจเสียหาย"}")
        }
    }

    private class GuardedOpenCallback(
        private val isCancelled: () -> Boolean,
    ) : IArchiveOpenCallback, ICryptoGetTextPassword, IArchiveOpenVolumeCallback {

        @Volatile
        var fatalError: Exception? = null
            private set

        override fun setTotal(files: Long?, bytes: Long?) {
            if (isCancelled()) {
                val err = CancellationException("ยกเลิกการแตกไฟล์")
                fatalError = err
                throw SevenZipException(err)
            }
        }

        override fun setCompleted(files: Long?, bytes: Long?) {
            if (isCancelled()) {
                val err = CancellationException("ยกเลิกการแตกไฟล์")
                fatalError = err
                throw SevenZipException(err)
            }
        }

        override fun cryptoGetTextPassword(): String {
            val err = ArchivePasswordRequiredException("ไฟล์ RAR นี้มีการตั้งรหัสผ่าน แอปยังไม่รองรับไฟล์ที่เข้ารหัส")
            fatalError = err
            throw SevenZipException(err)
        }

        override fun getProperty(propID: PropID?): Any? = null

        override fun getStream(filename: String?): IInStream? {
            val err = MultiPartArchiveException("ไฟล์ RAR นี้ถูกแบ่งเป็นหลายพาร์ต กรุณารวมเป็นไฟล์เดียวแล้วอัปโหลดใหม่")
            fatalError = err
            throw SevenZipException(err)
        }
    }

    private class GuardedExtractCallback(
        private val entryOutputFiles: Map<Int, File>,
        private val declaredTotalSize: Long,
        private val availableBytesProvider: () -> Long,
        private val onProgress: (percent: Int) -> Unit,
        private val isCancelled: () -> Boolean,
    ) : IArchiveExtractCallback, ICryptoGetTextPassword {

        @Volatile
        var fatalError: Exception? = null
            private set

        var mp3Count: Int = 0
            private set

        private var totalBytesToExtract: Long = declaredTotalSize.coerceAtLeast(0L)
        private var extractedBytesTotal: Long = 0L
        private var processedFilesCount: Int = 0
        private val totalFileCount: Int = entryOutputFiles.size.coerceAtLeast(1)

        private var currentOutputStream: FileOutputStream? = null
        private var currentFile: File? = null

        override fun setTotal(total: Long) {
            if (total > 0L) {
                totalBytesToExtract = total
            }
        }

        override fun setCompleted(complete: Long) {
            if (isCancelled()) {
                abort(CancellationException("ยกเลิกการแตกไฟล์"))
            }
            if (totalBytesToExtract > 0L) {
                val percent = ((complete.toDouble() / totalBytesToExtract.toDouble()) * 100.0)
                    .toInt()
                    .coerceIn(0, 100)
                onProgress(percent)
            }
        }

        override fun getStream(index: Int, extractAskMode: ExtractAskMode?): ISequentialOutStream? {
            closeCurrentStreamQuietly()
            if (isCancelled()) {
                abort(CancellationException("ยกเลิกการแตกไฟล์"))
            }
            if (extractAskMode != ExtractAskMode.EXTRACT) {
                return null
            }

            val outFile = entryOutputFiles[index] ?: return null
            outFile.parentFile?.mkdirs()
            val fos = FileOutputStream(outFile)
            currentOutputStream = fos
            currentFile = outFile

            return ISequentialOutStream { data ->
                if (isCancelled()) {
                    abort(CancellationException("ยกเลิกการแตกไฟล์"))
                }
                val chunkLen = data.size
                extractedBytesTotal += chunkLen
                if (extractedBytesTotal > MAX_TOTAL_UNCOMPRESSED_BYTES) {
                    abort(ZipSecurityException("ขนาดไฟล์หลังแตกใหญ่เกินกำหนด"))
                }
                if (availableBytesProvider() < MIN_MID_EXTRACT_FREE_BYTES) {
                    abort(InsufficientStorageException("พื้นที่จัดเก็บในเครื่องเต็มระหว่างแตกไฟล์"))
                }
                fos.write(data)
                if (totalBytesToExtract > 0L) {
                    val percent = ((extractedBytesTotal.toDouble() / totalBytesToExtract.toDouble()) * 100.0)
                        .toInt()
                        .coerceIn(0, 100)
                    onProgress(percent)
                }
                chunkLen
            }
        }

        override fun prepareOperation(extractAskMode: ExtractAskMode?) {
            if (isCancelled()) {
                abort(CancellationException("ยกเลิกการแตกไฟล์"))
            }
        }

        override fun setOperationResult(extractOperationResult: ExtractOperationResult?) {
            val finishedFile = currentFile
            closeCurrentStreamQuietly()

            when (extractOperationResult) {
                ExtractOperationResult.OK -> {
                    if (finishedFile != null && finishedFile.extension.equals("mp3", ignoreCase = true)) {
                        mp3Count++
                    }
                    processedFilesCount++
                    if (totalBytesToExtract <= 0L) {
                        val percent = ((processedFilesCount.toFloat() / totalFileCount) * 100f)
                            .toInt()
                            .coerceIn(0, 100)
                        onProgress(percent)
                    }
                }
                ExtractOperationResult.WRONG_PASSWORD -> {
                    abort(ArchivePasswordRequiredException("ไฟล์ RAR นี้มีการตั้งรหัสผ่าน แอปยังไม่รองรับไฟล์ที่เข้ารหัส"))
                }
                ExtractOperationResult.DATAERROR,
                ExtractOperationResult.CRCERROR,
                ExtractOperationResult.HEADERS_ERROR -> {
                    abort(IllegalStateException("ไฟล์ RAR เสียหายหรือมีรหัสผ่านไม่ถูกต้อง"))
                }
                ExtractOperationResult.UNEXPECTED_END -> {
                    abort(MultiPartArchiveException("ไฟล์ RAR ไม่สมบูรณ์หรือถูกแบ่งเป็นหลายพาร์ต"))
                }
                ExtractOperationResult.UNSUPPORTEDMETHOD -> {
                    abort(IllegalStateException("ไม่รองรับรูปแบบการบีบอัดของไฟล์ RAR นี้"))
                }
                ExtractOperationResult.IS_NOT_ARC -> {
                    abort(IllegalStateException("ไฟล์ที่ดาวน์โหลดไม่ใช่ไฟล์ RAR ที่สมบูรณ์"))
                }
                else -> {
                    abort(IllegalStateException("แตกไฟล์ RAR ไม่สำเร็จ (${extractOperationResult ?: "UNKNOWN"})"))
                }
            }
        }

        override fun cryptoGetTextPassword(): String {
            abort(ArchivePasswordRequiredException("ไฟล์ RAR นี้มีการตั้งรหัสผ่าน แอปยังไม่รองรับไฟล์ที่เข้ารหัส"))
        }

        fun closeCurrentStreamQuietly() {
            try {
                currentOutputStream?.flush()
                currentOutputStream?.close()
            } catch (_: Exception) {
            } finally {
                currentOutputStream = null
                currentFile = null
            }
        }

        private fun abort(error: Exception): Nothing {
            closeCurrentStreamQuietly()
            fatalError = error
            throw SevenZipException(error)
        }
    }
}
