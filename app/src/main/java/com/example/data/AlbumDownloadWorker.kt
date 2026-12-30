package com.example.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.AppConfig
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

class AlbumDownloadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    private val storage = AlbumStorage(appContext)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val albumId = inputData.getString(KEY_ALBUM_ID).orEmpty().trim()
        val albumTitle = inputData.getString(KEY_ALBUM_TITLE).orEmpty().trim()
        val albumArtist = inputData.getString(KEY_ALBUM_ARTIST).orEmpty().trim()
        val albumVersion = inputData.getInt(KEY_ALBUM_VERSION, 1).coerceAtLeast(1)
        val zipUrl = inputData.getString(KEY_ZIP_URL).orEmpty().trim()

        if (albumId.isEmpty() || !CatalogParser.isValidHttpUrl(zipUrl)) {
            return@withContext failWith("ข้อมูลลิงก์ดาวน์โหลดไม่ถูกต้อง")
        }

        val notificationId = NOTIFICATION_BASE_ID + (albumId.hashCode() and 0x0FFF)
        val partFile = storage.downloadPartFile(albumId, albumVersion, zipUrl)
        // ลบไฟล์ค้างของเวอร์ชันหรือลิงก์เก่า ป้องกันไฟล์เก่าปนกับไฟล์ใหม่
        storage.clearDownloadPart(albumId, keep = partFile)
        val tempExtractDir = storage.tempExtractDir(albumId)

        try {
            // ตรวจพื้นที่ว่างเบื้องต้นก่อนเริ่มดาวน์โหลด
            if (!storage.hasEnoughSpace(0L, AlbumStorage.MIN_FREE_BUFFER_BYTES)) {
                return@withContext failWith("พื้นที่ว่างในเครื่องไม่เพียงพอ กรุณาลบไฟล์ที่ไม่จำเป็น")
            }

            setForeground(createForegroundInfo(notificationId, albumTitle, "เตรียมดาวน์โหลด…", 0, indeterminate = true))
            setProgress(
                workDataOf(
                    KEY_PHASE to PHASE_DOWNLOADING,
                    KEY_PROGRESS to 0,
                    KEY_DOWNLOADED_BYTES to partFile.length(),
                    KEY_TOTAL_BYTES to -1L,
                )
            )

            // 1. ดาวน์โหลดไฟล์ ZIP (รองรับ HTTP Range เพื่อดาวน์โหลดต่อเมื่อเน็ตหลุด)
            downloadWithResume(
                zipUrl = zipUrl,
                partFile = partFile,
                albumTitle = albumTitle,
                notificationId = notificationId,
                allowResetRetry = true,
            )

            if (isStopped) {
                throw CancellationException("ผู้ใช้ยกเลิกการดาวน์โหลด")
            }

            // ตรวจชนิดไฟล์จาก magic bytes ไม่ใช่นามสกุลหรือ URL
            val archiveType = ArchiveFormatDetector.detect(partFile)
            if (archiveType == ArchiveType.UNKNOWN) {
                partFile.delete()
                return@withContext failWith("ลิงก์นี้ไม่ใช่ไฟล์ ZIP หรือ RAR โดยตรง กรุณาตรวจสอบลิงก์ดาวน์โหลด")
            }

            // 2. ตรวจพื้นที่ว่างก่อนแตกไฟล์
            val estimatedExtractSize = partFile.length() * 2L
            if (!storage.hasEnoughSpace(estimatedExtractSize)) {
                return@withContext failWith(
                    "พื้นที่ว่างไม่พอสำหรับแตกไฟล์ (ต้องใช้ประมาณ ${AlbumStorage.formatBytes(estimatedExtractSize)})"
                )
            }

            // 3. แตกไฟล์ลงโฟลเดอร์ชั่วคราวก่อน
            setForeground(createForegroundInfo(notificationId, albumTitle, "กำลังแตกไฟล์เพลง…", 0, indeterminate = false))
            setProgress(
                workDataOf(
                    KEY_PHASE to PHASE_EXTRACTING,
                    KEY_PROGRESS to 0,
                )
            )

            var lastReportedExtract = -1
            val onExtractProgress: (Int) -> Unit = { percent ->
                if (percent != lastReportedExtract && (percent - lastReportedExtract >= 2 || percent == 100)) {
                    lastReportedExtract = percent
                    setProgressAsync(
                        workDataOf(
                            KEY_PHASE to PHASE_EXTRACTING,
                            KEY_PROGRESS to percent,
                        )
                    )
                    setForegroundAsync(
                        createForegroundInfo(
                            notificationId,
                            albumTitle,
                            "กำลังแตกไฟล์เพลง $percent%",
                            percent,
                            indeterminate = false,
                        )
                    )
                }
            }

            when (archiveType) {
                ArchiveType.ZIP -> ZipExtractor.extract(
                    zipFile = partFile,
                    targetDir = tempExtractDir,
                    availableBytesProvider = { storage.getAvailableBytes() },
                    onProgress = onExtractProgress,
                    isCancelled = { isStopped },
                )
                ArchiveType.RAR4, ArchiveType.RAR5 -> RarExtractor.extract(
                    rarFile = partFile,
                    targetDir = tempExtractDir,
                    availableBytesProvider = { storage.getAvailableBytes() },
                    onProgress = onExtractProgress,
                    isCancelled = { isStopped },
                )
                ArchiveType.UNKNOWN -> throw IllegalStateException("ไม่รองรับรูปแบบไฟล์นี้")
            }

            // 4. ย้ายเข้าโฟลเดอร์อัลบั้มอย่างปลอดภัย (ตอนอัปเดตจะไม่ลบของเก่าจนกว่าของใหม่สำเร็จ)
            storage.commitExtractedAlbum(
                albumId = albumId,
                title = albumTitle,
                artist = albumArtist,
                version = albumVersion,
                extractedDir = tempExtractDir,
            )

            // 5. ลบไฟล์ zip หลังแตกเสร็จเพื่อประหยัดพื้นที่
            if (partFile.exists()) partFile.delete()

            Result.success(
                workDataOf(
                    KEY_ALBUM_ID to albumId,
                    KEY_ALBUM_VERSION to albumVersion,
                )
            )
        } catch (ce: CancellationException) {
            // คงไฟล์ .part ไว้เพื่อให้กดดาวน์โหลดต่อจากเดิมได้ในภายหลัง
            if (tempExtractDir.exists()) tempExtractDir.deleteRecursively()
            throw ce
        } catch (e: NoMp3FoundException) {
            if (partFile.exists()) partFile.delete()
            if (tempExtractDir.exists()) tempExtractDir.deleteRecursively()
            failWith(e.message ?: "ไม่พบไฟล์เพลง .mp3 ในอัลบั้มนี้")
        } catch (e: InsufficientStorageException) {
            if (tempExtractDir.exists()) tempExtractDir.deleteRecursively()
            failWith(e.message ?: "พื้นที่ว่างในเครื่องไม่เพียงพอ")
        } catch (e: ZipSecurityException) {
            if (partFile.exists()) partFile.delete()
            if (tempExtractDir.exists()) tempExtractDir.deleteRecursively()
            failWith(e.message ?: "ไฟล์บีบอัดไม่ปลอดภัย")
        } catch (e: ArchivePasswordRequiredException) {
            if (partFile.exists()) partFile.delete()
            if (tempExtractDir.exists()) tempExtractDir.deleteRecursively()
            failWith(e.message ?: "ไฟล์ RAR นี้มีการตั้งรหัสผ่าน แอปยังไม่รองรับไฟล์ที่เข้ารหัส")
        } catch (e: MultiPartArchiveException) {
            if (partFile.exists()) partFile.delete()
            if (tempExtractDir.exists()) tempExtractDir.deleteRecursively()
            failWith(e.message ?: "ไฟล์ RAR นี้ถูกแบ่งเป็นหลายพาร์ต กรุณารวมเป็นไฟล์เดียวแล้วอัปโหลดใหม่")
        } catch (_: UnknownHostException) {
            if (tempExtractDir.exists()) tempExtractDir.deleteRecursively()
            failWith("ไม่สามารถเชื่อมต่ออินเทอร์เน็ตได้ กรุณาลองใหม่")
        } catch (_: SocketTimeoutException) {
            if (tempExtractDir.exists()) tempExtractDir.deleteRecursively()
            failWith("การดาวน์โหลดหมดเวลา กรุณากดลองใหม่เพื่อโหลดต่อ")
        } catch (_: IOException) {
            if (tempExtractDir.exists()) tempExtractDir.deleteRecursively()
            failWith("การเชื่อมต่อขาดหาย กดลองใหม่เพื่อดาวน์โหลดต่อจากจุดเดิม")
        } catch (e: Exception) {
            if (tempExtractDir.exists()) tempExtractDir.deleteRecursively()
            failWith(e.message ?: "ดาวน์โหลดไม่สำเร็จ กรุณาลองใหม่")
        }
    }

    private suspend fun downloadWithResume(
        zipUrl: String,
        partFile: File,
        albumTitle: String,
        notificationId: Int,
        allowResetRetry: Boolean,
    ) {
        partFile.parentFile?.mkdirs()
        var existingBytes = if (partFile.exists()) partFile.length() else 0L

        val directZipUrl = CatalogParser.normalizeGoogleDriveUrl(zipUrl)
        val reqBuilder = Request.Builder()
            .url(directZipUrl)
            .header("Cache-Control", "no-cache")
            .header("Accept-Encoding", "identity")

        if (existingBytes > 0L) {
            reqBuilder.header("Range", "bytes=$existingBytes-")
        }

        httpClient.newCall(reqBuilder.build()).execute().use { response ->
            // เซิร์ฟเวอร์แจ้ง Range Not Satisfiable (416): ไฟล์อาจเปลี่ยนขนาดหรือครบแล้ว ล้างและเริ่มใหม่
            if (response.code == 416 && allowResetRetry) {
                if (partFile.exists()) partFile.delete()
                downloadWithResume(zipUrl, partFile, albumTitle, notificationId, allowResetRetry = false)
                return
            }

            if (!response.isSuccessful && response.code != 206) {
                val msg = when (response.code) {
                    404 -> "ไม่พบไฟล์อัลบั้มบนเซิร์ฟเวอร์ (รหัส 404)"
                    403 -> "ไม่มีสิทธิ์ดาวน์โหลดไฟล์นี้ (รหัส 403)"
                    in 500..599 -> "เซิร์ฟเวอร์ขัดข้องชั่วคราว (รหัส ${response.code})"
                    else -> "ดาวน์โหลดไฟล์ไม่สำเร็จ (รหัส ${response.code})"
                }
                throw IllegalStateException(msg)
            }

            val contentType = response.header("Content-Type")?.lowercase().orEmpty()
            if (contentType.contains("text/html")) {
                partFile.delete()
                throw IllegalStateException("ลิงก์นี้เป็นหน้าเว็บ ไม่ใช่ไฟล์ ZIP หรือ RAR โดยตรง")
            }

            val isPartial = response.code == 206
            val contentLength = response.body?.contentLength() ?: -1L
            val totalBytes = when {
                isPartial -> parseTotalFromContentRange(response.header("Content-Range"))
                    ?: if (contentLength > 0L) existingBytes + contentLength else -1L
                else -> {
                    // เซิร์ฟเวอร์ไม่รองรับ HTTP Range: เริ่มโหลดใหม่จาก byte 0
                    if (existingBytes > 0L) {
                        partFile.delete()
                        existingBytes = 0L
                    }
                    contentLength
                }
            }

            if (totalBytes > 0L) {
                val remaining = (totalBytes - existingBytes).coerceAtLeast(0L)
                if (!storage.hasEnoughSpace(remaining)) {
                    throw InsufficientStorageException(
                        "พื้นที่ว่างไม่เพียงพอ (ต้องใช้ประมาณ ${AlbumStorage.formatBytes(totalBytes)})"
                    )
                }
            }

            val body = response.body ?: throw IOException("ไม่พบข้อมูลไฟล์จากเซิร์ฟเวอร์")
            var downloadedBytes = existingBytes
            var lastNotifyTime = 0L
            var lastPercent = -1

            body.byteStream().use { input ->
                FileOutputStream(partFile, isPartial).use { output ->
                    val buffer = ByteArray(32 * 1024)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        if (isStopped) {
                            output.flush()
                            throw CancellationException("ผู้ใช้ยกเลิกการดาวน์โหลด")
                        }
                        output.write(buffer, 0, read)
                        downloadedBytes += read

                        val now = System.currentTimeMillis()
                        val percent = if (totalBytes > 0L) {
                            ((downloadedBytes.toDouble() / totalBytes.toDouble()) * 100.0).toInt().coerceIn(0, 100)
                        } else {
                            0
                        }
                        if (now - lastNotifyTime >= 250L || (percent != lastPercent && percent == 100)) {
                            lastNotifyTime = now
                            lastPercent = percent
                            val statusText = if (totalBytes > 0L) {
                                "$percent% (${AlbumStorage.formatBytes(downloadedBytes)} / ${AlbumStorage.formatBytes(totalBytes)})"
                            } else {
                                "กำลังดาวน์โหลด ${AlbumStorage.formatBytes(downloadedBytes)}"
                            }
                            setProgress(
                                workDataOf(
                                    KEY_PHASE to PHASE_DOWNLOADING,
                                    KEY_PROGRESS to percent,
                                    KEY_DOWNLOADED_BYTES to downloadedBytes,
                                    KEY_TOTAL_BYTES to totalBytes,
                                )
                            )
                            setForeground(
                                createForegroundInfo(
                                    notificationId = notificationId,
                                    albumTitle = albumTitle,
                                    contentText = statusText,
                                    progress = percent,
                                    indeterminate = totalBytes <= 0L,
                                )
                            )
                        }
                    }
                    output.flush()
                }
            }
        }
    }

    private fun parseTotalFromContentRange(header: String?): Long? {
        if (header.isNullOrBlank()) return null
        val totalPart = header.substringAfter('/', missingDelimiterValue = "").trim()
        return if (totalPart == "*" || totalPart.isEmpty()) null else totalPart.toLongOrNull()
    }

    private fun failWith(message: String): Result {
        return Result.failure(workDataOf(KEY_ERROR_MESSAGE to message))
    }

    private fun createForegroundInfo(
        notificationId: Int,
        albumTitle: String,
        contentText: String,
        progress: Int,
        indeterminate: Boolean,
    ): ForegroundInfo {
        val openIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            applicationContext,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val cancelPendingIntent = WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)

        val notification = NotificationCompat.Builder(
            applicationContext,
            AppConfig.NOTIFICATION_CHANNEL_DOWNLOAD,
        )
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(albumTitle.ifBlank { applicationContext.getString(R.string.notification_downloading_title) })
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentPendingIntent)
            .setProgress(100, progress, indeterminate)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                applicationContext.getString(R.string.action_cancel),
                cancelPendingIntent,
            )
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                notificationId,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    companion object {
        const val KEY_ALBUM_ID = "album_id"
        const val KEY_ALBUM_TITLE = "album_title"
        const val KEY_ALBUM_ARTIST = "album_artist"
        const val KEY_ALBUM_VERSION = "album_version"
        const val KEY_ZIP_URL = "zip_url"

        const val KEY_PHASE = "phase"
        const val KEY_PROGRESS = "progress"
        const val KEY_DOWNLOADED_BYTES = "downloaded_bytes"
        const val KEY_TOTAL_BYTES = "total_bytes"
        const val KEY_ERROR_MESSAGE = "error_message"

        const val PHASE_DOWNLOADING = "downloading"
        const val PHASE_EXTRACTING = "extracting"

        const val WORK_TAG_ALBUM_DOWNLOAD = "album_download_work"
        private const val NOTIFICATION_BASE_ID = 4200
    }
}
