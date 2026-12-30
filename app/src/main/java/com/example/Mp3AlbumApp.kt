package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.example.data.AlbumDownloadManager
import com.example.data.AlbumStorage
import com.example.data.CatalogRepository
import com.example.data.FavoritesRepository
import com.example.playback.PlayerController

class Mp3AlbumApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        container = AppContainer(this)
    }

    private fun createNotificationChannels() {
        val manager = getSystemService(NotificationManager::class.java) ?: return

        val playbackChannel = NotificationChannel(
            AppConfig.NOTIFICATION_CHANNEL_PLAYBACK,
            getString(R.string.notification_channel_playback),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "ควบคุมการเล่นเพลงบนแถบแจ้งเตือนและหน้าจอล็อก"
            setShowBadge(false)
        }

        val downloadChannel = NotificationChannel(
            AppConfig.NOTIFICATION_CHANNEL_DOWNLOAD,
            getString(R.string.notification_channel_download),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "แสดงความคืบหน้าการดาวน์โหลดและแตกไฟล์อัลบั้ม"
            setShowBadge(false)
        }

        manager.createNotificationChannel(playbackChannel)
        manager.createNotificationChannel(downloadChannel)
    }
}

class AppContainer(application: Application) {
    val storage by lazy { AlbumStorage(application) }
    val catalogRepository by lazy { CatalogRepository(application, storage) }
    val favoritesRepository by lazy { FavoritesRepository(application) }
    val downloadManager by lazy { AlbumDownloadManager(application) }
    val playerController by lazy { PlayerController(application) }
}
