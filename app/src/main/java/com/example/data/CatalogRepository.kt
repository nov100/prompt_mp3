package com.example.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.AppConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

class CatalogRepository(
    private val context: Context,
    private val storage: AlbumStorage,
) {
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun loadCachedPayload(): CatalogCachePayload? = storage.loadCatalogCache()

    fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    suspend fun fetchCatalog(): CatalogLoadResult = withContext(Dispatchers.IO) {
        val existingCache = storage.loadCatalogCache()

        if (!isNetworkAvailable()) {
            return@withContext if (existingCache != null) {
                CatalogLoadResult.OfflineCached(
                    albums = existingCache.albums,
                    message = "ไม่มีการเชื่อมต่ออินเทอร์เน็ต กำลังแสดงรายการที่บันทึกไว้",
                    lastUpdatedMillis = existingCache.lastUpdatedMillis,
                )
            } else {
                CatalogLoadResult.Error(
                    message = "ไม่มีการเชื่อมต่ออินเทอร์เน็ต และยังไม่มีรายการที่บันทึกไว้ในเครื่อง",
                    cachedAlbums = emptyList(),
                    lastUpdatedMillis = 0L,
                )
            }
        }

        val url = AppConfig.CATALOG_URL.trim()
        if (!CatalogParser.isValidHttpUrl(url)) {
            return@withContext CatalogLoadResult.Error(
                message = "ลิงก์ CATALOG_URL ไม่ถูกต้อง กรุณาตรวจสอบค่าใน AppConfig.kt",
                cachedAlbums = existingCache?.albums.orEmpty(),
                lastUpdatedMillis = existingCache?.lastUpdatedMillis ?: 0L,
            )
        }

        try {
            val request = Request.Builder()
                .url(url)
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header("Cache-Control", "no-cache")
                .header("Pragma", "no-cache")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val friendly = when (response.code) {
                        404 -> {
                            if (AppConfig.isPlaceholderCatalogUrl(url)) {
                                "ยังไม่ได้ตั้งค่าลิงก์ CATALOG_URL ของคุณ (ยังเป็น USERNAME/REPO อยู่)"
                            } else {
                                "ไม่พบไฟล์ catalog.json บน GitHub (รหัส 404)"
                            }
                        }
                        403 -> "เซิร์ฟเวอร์ไม่อนุญาตให้เข้าถึงไฟล์ (รหัส 403)"
                        in 500..599 -> "เซิร์ฟเวอร์ GitHub ขัดข้องชั่วคราว (รหัส ${response.code})"
                        else -> "โหลดรายการอัลบั้มไม่สำเร็จ (รหัส ${response.code})"
                    }
                    return@withContext CatalogLoadResult.Error(
                        message = friendly,
                        cachedAlbums = existingCache?.albums.orEmpty(),
                        lastUpdatedMillis = existingCache?.lastUpdatedMillis ?: 0L,
                    )
                }

                val body = response.body?.string().orEmpty()
                if (body.isBlank()) {
                    return@withContext CatalogLoadResult.Error(
                        message = "ไฟล์ catalog.json ว่างเปล่า",
                        cachedAlbums = existingCache?.albums.orEmpty(),
                        lastUpdatedMillis = existingCache?.lastUpdatedMillis ?: 0L,
                    )
                }

                val parseResult = CatalogParser.parseCatalogJson(body)
                val now = System.currentTimeMillis()
                val fetchedIds = parseResult.albums.map { it.id }.toSet()

                // คำนวณป้าย "ใหม่" สำหรับอัลบั้มที่เพิ่งเพิ่มเข้ามาหลังจากโหลดครั้งแรก
                val updatedKnownIds: Set<String>
                val updatedNewIds: Set<String>
                if (existingCache == null) {
                    updatedKnownIds = fetchedIds
                    updatedNewIds = emptySet()
                } else {
                    val newlyDiscovered = fetchedIds - existingCache.knownAlbumIds
                    updatedKnownIds = existingCache.knownAlbumIds + fetchedIds
                    updatedNewIds = (existingCache.newAlbumIds + newlyDiscovered).intersect(fetchedIds)
                }

                val payload = CatalogCachePayload(
                    albums = parseResult.albums,
                    knownAlbumIds = updatedKnownIds,
                    newAlbumIds = updatedNewIds,
                    lastUpdatedMillis = now,
                )
                storage.saveCatalogCache(payload)

                CatalogLoadResult.Success(
                    albums = parseResult.albums,
                    skippedCount = parseResult.skippedCount,
                    fetchedAtMillis = now,
                )
            }
        } catch (_: UnknownHostException) {
            offlineOrError(
                existingCache,
                "เชื่อมต่ออินเทอร์เน็ตไม่ได้ กรุณาตรวจสอบสัญญาณเน็ต",
            )
        } catch (_: SocketTimeoutException) {
            offlineOrError(
                existingCache,
                "การเชื่อมต่อหมดเวลา กรุณาลองใหม่อีกครั้ง",
            )
        } catch (_: IOException) {
            offlineOrError(
                existingCache,
                "เกิดปัญหาในการดาวน์โหลดรายการอัลบั้ม กรุณาลองใหม่",
            )
        } catch (e: Exception) {
            CatalogLoadResult.Error(
                message = "รูปแบบไฟล์ catalog.json ไม่ถูกต้อง: ${e.message ?: "โปรดตรวจสอบไฟล์"}",
                cachedAlbums = existingCache?.albums.orEmpty(),
                lastUpdatedMillis = existingCache?.lastUpdatedMillis ?: 0L,
            )
        }
    }

    fun markAlbumSeen(albumId: String) {
        val current = storage.loadCatalogCache() ?: return
        if (albumId !in current.newAlbumIds) return
        val updated = current.copy(
            newAlbumIds = current.newAlbumIds - albumId,
        )
        storage.saveCatalogCache(updated)
    }

    private fun offlineOrError(
        existingCache: CatalogCachePayload?,
        message: String,
    ): CatalogLoadResult {
        return if (existingCache != null && existingCache.albums.isNotEmpty()) {
            CatalogLoadResult.OfflineCached(
                albums = existingCache.albums,
                message = message,
                lastUpdatedMillis = existingCache.lastUpdatedMillis,
            )
        } else {
            CatalogLoadResult.Error(
                message = message,
                cachedAlbums = emptyList(),
                lastUpdatedMillis = 0L,
            )
        }
    }
}
