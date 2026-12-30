package com.example.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.AlbumUiModel
import com.example.data.TrackItem
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

@Immutable
data class PlaybackUiState(
    val isConnected: Boolean = false,
    val currentAlbumId: String? = null,
    val currentAlbumTitle: String = "",
    val currentTrackTitle: String = "",
    val currentArtist: String = "",
    val currentCoverPath: String? = null,
    val currentFilePath: String? = null,
    val currentTrackIndex: Int = 0,
    val totalTracksInQueue: Int = 0,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val hasPrevious: Boolean = false,
    val hasNext: Boolean = false,
    val playbackError: String? = null,
) {
    val hasActiveTrack: Boolean
        get() = currentTrackTitle.isNotBlank() && totalTracksInQueue > 0
}

class PlayerController(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var progressJob: Job? = null

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            syncStateFromPlayer(player)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) startProgressLoop() else stopProgressLoop()
            mediaController?.let(::syncStateFromPlayer)
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.update {
                it.copy(
                    isPlaying = false,
                    playbackError = "ไม่สามารถเล่นไฟล์เพลงนี้ได้ กรุณาลองดาวน์โหลดอัลบั้มใหม่อีกครั้ง",
                )
            }
        }
    }

    fun connect() {
        if (controllerFuture != null) return
        val sessionToken = SessionToken(
            appContext,
            ComponentName(appContext, PlaybackService::class.java),
        )
        val future = MediaController.Builder(appContext, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                try {
                    val controller = future.get()
                    mediaController = controller
                    controller.addListener(playerListener)
                    syncStateFromPlayer(controller)
                    if (controller.isPlaying) {
                        startProgressLoop()
                    }
                } catch (_: Exception) {
                    _state.update { it.copy(isConnected = false) }
                }
            },
            ContextCompat.getMainExecutor(appContext),
        )
    }

    fun playAlbum(album: AlbumUiModel, startIndex: Int = 0) {
        val tracks = album.tracks
        if (tracks.isEmpty()) return
        val controller = mediaController ?: run {
            connect()
            return
        }

        val mediaItems = tracks.map { track -> buildMediaItem(track) }
        val safeIndex = startIndex.coerceIn(0, mediaItems.lastIndex)

        _state.update { it.copy(playbackError = null) }
        controller.setMediaItems(mediaItems, safeIndex, 0L)
        controller.prepare()
        controller.play()
        syncStateFromPlayer(controller)
        startProgressLoop()
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        if (controller.isPlaying) {
            controller.pause()
        } else {
            if (controller.playbackState == Player.STATE_ENDED && controller.mediaItemCount > 0) {
                controller.seekTo(0, 0L)
            }
            controller.play()
        }
        syncStateFromPlayer(controller)
    }

    fun seekTo(positionMs: Long) {
        val controller = mediaController ?: return
        val duration = controller.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
        val clamped = positionMs.coerceIn(0L, duration)
        controller.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped) }
    }

    fun seekToNext() {
        val controller = mediaController ?: return
        if (controller.hasNextMediaItem()) {
            controller.seekToNextMediaItem()
        }
    }

    fun seekToPrevious() {
        val controller = mediaController ?: return
        if (controller.currentPosition > 3_000L) {
            controller.seekTo(0L)
        } else if (controller.hasPreviousMediaItem()) {
            controller.seekToPreviousMediaItem()
        } else {
            controller.seekTo(0L)
        }
    }

    fun stopIfPlayingAlbum(albumId: String) {
        val controller = mediaController ?: return
        if (_state.value.currentAlbumId == albumId) {
            controller.stop()
            controller.clearMediaItems()
            stopProgressLoop()
            _state.value = PlaybackUiState(isConnected = true)
        }
    }

    fun clearError() {
        _state.update { it.copy(playbackError = null) }
    }

    fun release() {
        stopProgressLoop()
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
    }

    private fun buildMediaItem(track: TrackItem): MediaItem {
        val fileUri = Uri.fromFile(File(track.filePath))
        val artworkUri = track.coverPath?.let { path ->
            val file = File(path)
            if (file.exists()) Uri.fromFile(file) else null
        }

        val extras = Bundle().apply {
            putString(EXTRA_ALBUM_ID, track.albumId)
            putString(EXTRA_FILE_PATH, track.filePath)
            if (track.coverPath != null) {
                putString(EXTRA_COVER_PATH, track.coverPath)
            }
        }

        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist.ifBlank { track.albumTitle })
            .setAlbumTitle(track.albumTitle)
            .setTrackNumber(track.trackOrder)
            .setArtworkUri(artworkUri)
            .setExtras(extras)
            .build()

        return MediaItem.Builder()
            .setMediaId(track.filePath)
            .setUri(fileUri)
            .setMediaMetadata(metadata)
            .build()
    }

    private fun syncStateFromPlayer(player: Player) {
        val currentItem = player.currentMediaItem
        val metadata = currentItem?.mediaMetadata
        val extras = metadata?.extras

        val albumId = extras?.getString(EXTRA_ALBUM_ID)
        val filePath = extras?.getString(EXTRA_FILE_PATH) ?: currentItem?.mediaId
        val coverPath = extras?.getString(EXTRA_COVER_PATH)

        val duration = player.duration.takeIf { it > 0L } ?: 0L
        val position = player.currentPosition.coerceIn(0L, if (duration > 0L) duration else Long.MAX_VALUE)

        _state.update { prev ->
            prev.copy(
                isConnected = true,
                currentAlbumId = albumId,
                currentAlbumTitle = metadata?.albumTitle?.toString().orEmpty(),
                currentTrackTitle = metadata?.title?.toString().orEmpty(),
                currentArtist = metadata?.artist?.toString().orEmpty(),
                currentCoverPath = coverPath,
                currentFilePath = filePath,
                currentTrackIndex = player.currentMediaItemIndex.coerceAtLeast(0),
                totalTracksInQueue = player.mediaItemCount,
                isPlaying = player.isPlaying,
                isBuffering = player.playbackState == Player.STATE_BUFFERING,
                positionMs = position,
                durationMs = duration,
                hasPrevious = player.hasPreviousMediaItem() || position > 3_000L,
                hasNext = player.hasNextMediaItem(),
            )
        }
    }

    private fun startProgressLoop() {
        if (progressJob?.isActive == true) return
        progressJob = scope.launch {
            while (isActive) {
                val controller = mediaController ?: break
                val duration = controller.duration.takeIf { it > 0L } ?: 0L
                val position = controller.currentPosition.coerceIn(0L, if (duration > 0L) duration else Long.MAX_VALUE)
                _state.update {
                    it.copy(
                        positionMs = position,
                        durationMs = duration,
                        isPlaying = controller.isPlaying,
                    )
                }
                delay(300L)
            }
        }
    }

    private fun stopProgressLoop() {
        progressJob?.cancel()
        progressJob = null
    }

    companion object {
        private const val EXTRA_ALBUM_ID = "extra_album_id"
        private const val EXTRA_FILE_PATH = "extra_file_path"
        private const val EXTRA_COVER_PATH = "extra_cover_path"
    }
}
