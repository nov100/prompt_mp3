package com.example.data

import androidx.compose.runtime.Immutable

@Immutable
data class CatalogAlbum(
    val id: String,
    val title: String,
    val artist: String,
    val version: Int,
    val zipUrl: String,
    val coverUrl: String?,
)

@Immutable
data class LocalAlbum(
    val id: String,
    val title: String,
    val artist: String,
    val version: Int,
    val coverPath: String?,
    val trackPaths: List<String>,
    val sizeBytes: Long,
    val downloadedAt: Long,
)

@Immutable
data class TrackItem(
    val albumId: String,
    val albumTitle: String,
    val artist: String,
    val title: String,
    val filePath: String,
    val coverPath: String?,
    val trackOrder: Int,
)

sealed class DownloadState {
    data object Idle : DownloadState()
    data object Queued : DownloadState()
    data class Downloading(
        val progressPercent: Int,
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : DownloadState()
    data class Extracting(
        val progressPercent: Int,
    ) : DownloadState()
    data class Failed(
        val message: String,
    ) : DownloadState()
}

enum class AlbumStatus {
    READY_DOWNLOAD,
    DOWNLOADING,
    EXTRACTING,
    READY_PLAY,
    UPDATE_AVAILABLE,
    FAILED,
}

@Immutable
data class AlbumUiModel(
    val id: String,
    val title: String,
    val artist: String,
    val catalogVersion: Int?,
    val localVersion: Int?,
    val zipUrl: String?,
    val coverUrl: String?,
    val localCoverPath: String?,
    val tracks: List<TrackItem>,
    val localSizeBytes: Long,
    val isInCatalog: Boolean,
    val isNew: Boolean,
    val downloadState: DownloadState,
) {
    val isDownloaded: Boolean
        get() = localVersion != null && tracks.isNotEmpty()

    val hasUpdate: Boolean
        get() = isDownloaded && catalogVersion != null && catalogVersion > (localVersion ?: 0)

    val effectiveCoverModel: Any?
        get() = when {
            !localCoverPath.isNullOrBlank() -> java.io.File(localCoverPath)
            !coverUrl.isNullOrBlank() -> coverUrl
            else -> null
        }

    val status: AlbumStatus
        get() = when (downloadState) {
            is DownloadState.Queued, is DownloadState.Downloading -> AlbumStatus.DOWNLOADING
            is DownloadState.Extracting -> AlbumStatus.EXTRACTING
            is DownloadState.Failed -> AlbumStatus.FAILED
            is DownloadState.Idle -> when {
                hasUpdate -> AlbumStatus.UPDATE_AVAILABLE
                isDownloaded -> AlbumStatus.READY_PLAY
                else -> AlbumStatus.READY_DOWNLOAD
            }
        }
}

sealed class CatalogLoadResult {
    data class Success(
        val albums: List<CatalogAlbum>,
        val skippedCount: Int,
        val fetchedAtMillis: Long,
    ) : CatalogLoadResult()

    data class OfflineCached(
        val albums: List<CatalogAlbum>,
        val message: String,
        val lastUpdatedMillis: Long,
    ) : CatalogLoadResult()

    data class Error(
        val message: String,
        val cachedAlbums: List<CatalogAlbum>,
        val lastUpdatedMillis: Long,
    ) : CatalogLoadResult()
}

data class CatalogCachePayload(
    val albums: List<CatalogAlbum>,
    val knownAlbumIds: Set<String>,
    val newAlbumIds: Set<String>,
    val lastUpdatedMillis: Long,
)
