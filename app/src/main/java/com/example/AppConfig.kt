package com.example

/**
 * ไฟล์ตั้งค่าหลักของแอป MP3 Album
 * แก้ไขค่า CATALOG_URL เพียงจุดเดียวนี้ให้ชี้ไปยังไฟล์ catalog.json บน GitHub ของคุณ
 */
object AppConfig {
    const val CATALOG_URL =
        "https://raw.githubusercontent.com/xoxo5609/prompt_mp3/main/catalog.json"

    const val NOTIFICATION_CHANNEL_PLAYBACK = "mp3_album_playback"
    const val NOTIFICATION_CHANNEL_DOWNLOAD = "mp3_album_downloads"

    fun isPlaceholderCatalogUrl(url: String = CATALOG_URL): Boolean {
        return url.contains("/USERNAME/REPO/") || url.contains("/ชื่อผู้ใช้/")
    }
}
