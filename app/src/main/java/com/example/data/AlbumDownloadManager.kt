package com.example.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class DownloadSnapshot(
    val states: Map<String, DownloadState>,
    val succeededSignature: String,
)

class AlbumDownloadManager(context: Context) {
    private val workManager = WorkManager.getInstance(context.applicationContext)

    fun observeDownloads(): Flow<DownloadSnapshot> {
        return workManager
            .getWorkInfosByTagFlow(AlbumDownloadWorker.WORK_TAG_ALBUM_DOWNLOAD)
            .map { infos ->
                val result = mutableMapOf<String, DownloadState>()
                val succeededParts = mutableListOf<String>()

                for (info in infos) {
                    val albumId = info.tags
                        .firstOrNull { it.startsWith(ALBUM_ID_TAG_PREFIX) }
                        ?.removePrefix(ALBUM_ID_TAG_PREFIX)
                        ?: continue

                    if (info.state == WorkInfo.State.SUCCEEDED) {
                        val ver = info.outputData.getInt(AlbumDownloadWorker.KEY_ALBUM_VERSION, 0)
                        succeededParts.add("${info.id}:$albumId:$ver")
                    }

                    val mapped = mapWorkInfoToState(info)
                    val existing = result[albumId]
                    if (existing == null || priorityOf(mapped) >= priorityOf(existing)) {
                        result[albumId] = mapped
                    }
                }

                succeededParts.sort()
                DownloadSnapshot(
                    states = result,
                    succeededSignature = succeededParts.joinToString("|"),
                )
            }
    }

    fun startDownload(album: AlbumUiModel) {
        val zipUrl = album.zipUrl ?: return
        val targetVersion = album.catalogVersion ?: album.localVersion ?: 1

        val request = OneTimeWorkRequestBuilder<AlbumDownloadWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setInputData(
                workDataOf(
                    AlbumDownloadWorker.KEY_ALBUM_ID to album.id,
                    AlbumDownloadWorker.KEY_ALBUM_TITLE to album.title,
                    AlbumDownloadWorker.KEY_ALBUM_ARTIST to album.artist,
                    AlbumDownloadWorker.KEY_ALBUM_VERSION to targetVersion,
                    AlbumDownloadWorker.KEY_ZIP_URL to zipUrl,
                )
            )
            .addTag(AlbumDownloadWorker.WORK_TAG_ALBUM_DOWNLOAD)
            .addTag("$ALBUM_ID_TAG_PREFIX${album.id}")
            .build()

        workManager.enqueueUniqueWork(
            uniqueWorkName(album.id),
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    fun cancelDownload(albumId: String) {
        workManager.cancelUniqueWork(uniqueWorkName(albumId))
    }

    private fun uniqueWorkName(albumId: String): String = "download_album_$albumId"

    private fun mapWorkInfoToState(info: WorkInfo): DownloadState {
        return when (info.state) {
            WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> DownloadState.Queued
            WorkInfo.State.RUNNING -> {
                val phase = info.progress.getString(AlbumDownloadWorker.KEY_PHASE)
                val progress = info.progress.getInt(AlbumDownloadWorker.KEY_PROGRESS, 0).coerceIn(0, 100)
                if (phase == AlbumDownloadWorker.PHASE_EXTRACTING) {
                    DownloadState.Extracting(progressPercent = progress)
                } else {
                    DownloadState.Downloading(
                        progressPercent = progress,
                        downloadedBytes = info.progress.getLong(AlbumDownloadWorker.KEY_DOWNLOADED_BYTES, 0L),
                        totalBytes = info.progress.getLong(AlbumDownloadWorker.KEY_TOTAL_BYTES, -1L),
                    )
                }
            }
            WorkInfo.State.FAILED -> {
                val error = info.outputData.getString(AlbumDownloadWorker.KEY_ERROR_MESSAGE)
                    ?: "ดาวน์โหลดไม่สำเร็จ กรุณาลองใหม่"
                DownloadState.Failed(error)
            }
            WorkInfo.State.CANCELLED, WorkInfo.State.SUCCEEDED -> DownloadState.Idle
        }
    }

    private fun priorityOf(state: DownloadState): Int {
        return when (state) {
            is DownloadState.Extracting -> 5
            is DownloadState.Downloading -> 4
            is DownloadState.Queued -> 3
            is DownloadState.Failed -> 2
            is DownloadState.Idle -> 1
        }
    }

    companion object {
        private const val ALBUM_ID_TAG_PREFIX = "album_id:"
    }
}
