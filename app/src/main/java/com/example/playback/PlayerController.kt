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
import com.example.data.LocalAlbum
import com.example.data.TrackItem
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicLong

enum class RepeatModeUi {
    OFF,
    ALL,
    ONE,
}

@Immutable
data class SleepTimerState(
    val isEndOfTrack: Boolean = false,
    val remainingSeconds: Int = 0,
) {
    val isActive: Boolean
        get() = isEndOfTrack || remainingSeconds > 0
}

@Immutable
data class QueueEntry(
    val queueId: Long,
    val queueIndex: Int,
    val track: TrackItem,
)

@Immutable
data class PlaybackUiState(
    val isConnected: Boolean = false,
    val currentAlbumId: String? = null,
    val currentAlbumTitle: String = "",
    val currentTrackTitle: String = "",
    val currentArtist: String = "",
    val currentCoverPath: String? = null,
    val currentFilePath: String? = null,
    val currentTrackOrder: Int = 0,
    val currentTrackIndex: Int = 0,
    val totalTracksInQueue: Int = 0,
    val queue: List<QueueEntry> = emptyList(),
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val hasPrevious: Boolean = false,
    val hasNext: Boolean = false,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatModeUi = RepeatModeUi.OFF,
    val playbackSpeed: Float = 1.0f,
    val sleepTimer: SleepTimerState = SleepTimerState(),
    val playbackError: String? = null,
) {
    val hasActiveTrack: Boolean
        get() = currentTrackTitle.isNotBlank() && totalTracksInQueue > 0

    val currentTrack: TrackItem?
        get() = if (currentFilePath.isNullOrBlank() || currentAlbumId.isNullOrBlank()) {
            null
        } else {
            TrackItem(
                albumId = currentAlbumId,
                albumTitle = currentAlbumTitle,
                artist = currentArtist,
                title = currentTrackTitle,
                filePath = currentFilePath,
                coverPath = currentCoverPath,
                trackOrder = currentTrackOrder,
            )
        }

    val currentQueueEntry: QueueEntry?
        get() = queue.getOrNull(currentTrackIndex)

    val upcomingQueue: List<QueueEntry>
        get() = if (currentTrackIndex + 1 < queue.size) {
            queue.subList(currentTrackIndex + 1, queue.size)
        } else {
            emptyList()
        }
}

class PlayerController(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val nextQueueId = AtomicLong(1L)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var progressJob: Job? = null
    private var sleepTimerJob: Job? = null

    private var savedSpeed: Float = prefs.getFloat(KEY_PLAYBACK_SPEED, 1.0f).coerceIn(0.5f, 2.0f)

    private val _state = MutableStateFlow(PlaybackUiState(playbackSpeed = savedSpeed))
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            syncStateFromPlayer(player)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) startProgressLoop() else stopProgressLoop()
            mediaController?.let(::syncStateFromPlayer)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val controller = mediaController ?: return
            if (_state.value.sleepTimer.isEndOfTrack &&
                (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT)
            ) {
                cancelSleepTimer()
                controller.pause()
                controller.seekTo(0L)
                _events.tryEmit("จบเพลงแล้ว หยุดเล่นตามที่ตั้งเวลาไว้")
            }
            syncStateFromPlayer(controller)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val controller = mediaController ?: return
            if (playbackState == Player.STATE_ENDED && _state.value.sleepTimer.isEndOfTrack) {
                cancelSleepTimer()
                controller.pause()
                _events.tryEmit("จบเพลงแล้ว หยุดเล่นตามที่ตั้งเวลาไว้")
            }
            syncStateFromPlayer(controller)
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
                    controller.setPlaybackSpeed(savedSpeed)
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

    fun playAlbum(album: AlbumUiModel, startIndex: Int = 0, shuffle: Boolean = false) {
        val tracks = album.tracks
        if (tracks.isEmpty()) return
        if (shuffle) {
            val shuffled = tracks.shuffled()
            playTracks(shuffled, startIndex = 0, enableShuffleMode = false)
        } else {
            playTracks(tracks, startIndex = startIndex, enableShuffleMode = false)
        }
    }

    fun playTracks(
        tracks: List<TrackItem>,
        startIndex: Int = 0,
        enableShuffleMode: Boolean = false,
    ) {
        val playableTracks = tracks.filter { File(it.filePath).exists() }
        if (playableTracks.isEmpty()) {
            _state.update {
                it.copy(playbackError = "ไม่พบไฟล์เพลงในเครื่อง กรุณาดาวน์โหลดอัลบั้มใหม่อีกครั้ง")
            }
            return
        }
        val controller = mediaController ?: run {
            connect()
            return
        }

        val mediaItems = playableTracks.map { buildMediaItem(it) }
        val safeIndex = startIndex.coerceIn(0, mediaItems.lastIndex)

        _state.update { it.copy(playbackError = null) }
        controller.shuffleModeEnabled = enableShuffleMode
        controller.setPlaybackSpeed(savedSpeed)
        controller.setMediaItems(mediaItems, safeIndex, 0L)
        controller.prepare()
        controller.play()
        syncStateFromPlayer(controller)
        startProgressLoop()
    }

    fun playNext(track: TrackItem): Boolean {
        if (!File(track.filePath).exists()) {
            _state.update { it.copy(playbackError = "ไม่พบไฟล์เพลงนี้ในเครื่อง") }
            return false
        }
        val controller = mediaController ?: run {
            connect()
            return false
        }

        if (controller.mediaItemCount == 0) {
            playTracks(listOf(track), startIndex = 0)
            return true
        }

        val insertIndex = (controller.currentMediaItemIndex + 1).coerceIn(0, controller.mediaItemCount)
        controller.addMediaItem(insertIndex, buildMediaItem(track))
        syncStateFromPlayer(controller)
        return true
    }

    fun addToQueue(track: TrackItem): Boolean {
        if (!File(track.filePath).exists()) {
            _state.update { it.copy(playbackError = "ไม่พบไฟล์เพลงนี้ในเครื่อง") }
            return false
        }
        val controller = mediaController ?: run {
            connect()
            return false
        }

        if (controller.mediaItemCount == 0) {
            playTracks(listOf(track), startIndex = 0)
            return true
        }

        controller.addMediaItem(buildMediaItem(track))
        syncStateFromPlayer(controller)
        return true
    }

    fun playQueueItem(queueIndex: Int) {
        val controller = mediaController ?: return
        if (queueIndex !in 0 until controller.mediaItemCount) return
        _state.update { it.copy(playbackError = null) }
        controller.seekTo(queueIndex, 0L)
        controller.prepare()
        controller.play()
        syncStateFromPlayer(controller)
        startProgressLoop()
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val controller = mediaController ?: return
        val count = controller.mediaItemCount
        if (fromIndex !in 0 until count || toIndex !in 0 until count || fromIndex == toIndex) return
        // ป้องกันการลากสลับทับเพลงที่กำลังเล่นอยู่
        val currentIdx = controller.currentMediaItemIndex
        if (fromIndex == currentIdx || toIndex <= currentIdx) return

        controller.moveMediaItem(fromIndex, toIndex)
        syncStateFromPlayer(controller)
    }

    fun removeQueueItem(queueIndex: Int) {
        val controller = mediaController ?: return
        val count = controller.mediaItemCount
        if (queueIndex !in 0 until count) return
        if (count == 1) {
            controller.stop()
            controller.clearMediaItems()
            stopProgressLoop()
            _state.update {
                PlaybackUiState(
                    isConnected = true,
                    shuffleEnabled = it.shuffleEnabled,
                    repeatMode = it.repeatMode,
                    playbackSpeed = savedSpeed,
                )
            }
            return
        }
        controller.removeMediaItem(queueIndex)
        syncStateFromPlayer(controller)
    }

    fun clearUpcomingQueue() {
        val controller = mediaController ?: return
        val currentIdx = controller.currentMediaItemIndex
        val count = controller.mediaItemCount
        if (count <= currentIdx + 1) return
        controller.removeMediaItems(currentIdx + 1, count)
        syncStateFromPlayer(controller)
    }

    fun toggleShuffle() {
        val controller = mediaController ?: return
        controller.shuffleModeEnabled = !controller.shuffleModeEnabled
        syncStateFromPlayer(controller)
    }

    fun cycleRepeatMode() {
        val controller = mediaController ?: return
        val nextMode = when (controller.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        controller.repeatMode = nextMode
        syncStateFromPlayer(controller)
    }

    fun setPlaybackSpeed(speed: Float) {
        val safeSpeed = speed.coerceIn(0.5f, 2.0f)
        savedSpeed = safeSpeed
        prefs.edit().putFloat(KEY_PLAYBACK_SPEED, safeSpeed).apply()
        mediaController?.setPlaybackSpeed(safeSpeed)
        _state.update { it.copy(playbackSpeed = safeSpeed) }
    }

    fun setSleepTimerMinutes(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            _state.update { it.copy(sleepTimer = SleepTimerState()) }
            return
        }
        val totalSeconds = minutes * 60
        _state.update { it.copy(sleepTimer = SleepTimerState(isEndOfTrack = false, remainingSeconds = totalSeconds)) }
        sleepTimerJob = scope.launch {
            var remaining = totalSeconds
            while (isActive && remaining > 0) {
                delay(1_000L)
                remaining -= 1
                _state.update {
                    it.copy(sleepTimer = SleepTimerState(isEndOfTrack = false, remainingSeconds = remaining))
                }
            }
            if (isActive && remaining <= 0) {
                mediaController?.pause()
                _state.update { it.copy(sleepTimer = SleepTimerState()) }
                _events.tryEmit("ตั้งเวลาปิดทำงานแล้ว หยุดเพลงชั่วคราว")
            }
        }
    }

    fun setSleepTimerEndOfTrack() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _state.update { it.copy(sleepTimer = SleepTimerState(isEndOfTrack = true, remainingSeconds = 0)) }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _state.update { it.copy(sleepTimer = SleepTimerState()) }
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
        } else if (controller.repeatMode == Player.REPEAT_MODE_ALL && controller.mediaItemCount > 0) {
            controller.seekTo(0, 0L)
        }
    }

    fun seekToPrevious() {
        val controller = mediaController ?: return
        if (controller.currentPosition > 3_000L) {
            controller.seekTo(0L)
        } else if (controller.hasPreviousMediaItem()) {
            controller.seekToPreviousMediaItem()
        } else if (controller.repeatMode == Player.REPEAT_MODE_ALL && controller.mediaItemCount > 0) {
            controller.seekTo(controller.mediaItemCount - 1, 0L)
        } else {
            controller.seekTo(0L)
        }
    }

    /**
     * ลบเพลงทั้งหมดของอัลบั้มที่ถูกลบออกจากคิวอย่างปลอดภัย
     * หากยังมีเพลงจากอัลบั้มอื่นเหลืออยู่ในคิวจะเล่นต่อได้ไม่แครช
     */
    fun removeAlbumFromQueue(albumId: String) {
        val controller = mediaController ?: return
        val count = controller.mediaItemCount
        if (count == 0) return

        val indicesToRemove = mutableListOf<Int>()
        for (i in 0 until count) {
            val itemAlbumId = controller.getMediaItemAt(i).mediaMetadata.extras?.getString(EXTRA_ALBUM_ID)
            if (itemAlbumId == albumId) {
                indicesToRemove.add(i)
            }
        }
        if (indicesToRemove.isEmpty()) return

        if (indicesToRemove.size == count) {
            controller.stop()
            controller.clearMediaItems()
            stopProgressLoop()
            _state.update {
                PlaybackUiState(
                    isConnected = true,
                    shuffleEnabled = it.shuffleEnabled,
                    repeatMode = it.repeatMode,
                    playbackSpeed = savedSpeed,
                )
            }
            return
        }

        val currentIdx = controller.currentMediaItemIndex
        val removingCurrent = currentIdx in indicesToRemove
        val wasPlaying = controller.isPlaying

        for (i in indicesToRemove.asReversed()) {
            controller.removeMediaItem(i)
        }

        if (removingCurrent && !wasPlaying) {
            controller.pause()
        }
        syncStateFromPlayer(controller)
    }

    /**
     * อัปเดตรายการเพลงในคิวเมื่ออัลบั้มถูกอัปเดตหรือเปลี่ยนแปลงในเครื่อง
     */
    fun reconcileQueueWithLocalAlbums(
        localAlbums: List<LocalAlbum>,
        buildTracks: (LocalAlbum) -> List<TrackItem>,
    ) {
        val controller = mediaController ?: return
        val count = controller.mediaItemCount
        if (count == 0) return

        val tracksByAlbum = localAlbums.associate { it.id to buildTracks(it) }
        val indicesToRemove = mutableListOf<Int>()
        val replacements = mutableListOf<Pair<Int, MediaItem>>()

        for (i in 0 until count) {
            val item = controller.getMediaItemAt(i)
            val extras = item.mediaMetadata.extras
            val albumId = extras?.getString(EXTRA_ALBUM_ID) ?: continue
            val oldFilePath = extras.getString(EXTRA_FILE_PATH) ?: item.mediaId
            val oldTitle = item.mediaMetadata.title?.toString().orEmpty()
            val oldQueueId = extras.getLong(EXTRA_QUEUE_ID, nextQueueId.getAndIncrement())

            val albumTracks = tracksByAlbum[albumId]
            if (albumTracks.isNullOrEmpty()) {
                indicesToRemove.add(i)
                continue
            }

            val oldFileName = File(oldFilePath).name
            val matched = albumTracks.firstOrNull { it.filePath == oldFilePath }
                ?: albumTracks.firstOrNull { File(it.filePath).name.equals(oldFileName, ignoreCase = true) }
                ?: albumTracks.firstOrNull { it.title.equals(oldTitle, ignoreCase = true) }

            if (matched == null) {
                indicesToRemove.add(i)
            } else {
                val oldCover = extras.getString(EXTRA_COVER_PATH)
                if (matched.filePath != oldFilePath ||
                    matched.coverPath != oldCover ||
                    matched.title != oldTitle
                ) {
                    replacements.add(i to buildMediaItem(matched, existingQueueId = oldQueueId))
                }
            }
        }

        // เปลี่ยนเฉพาะรายการที่พาธหรือปกอัปเดตก่อน (ไม่กระทบตำแหน่ง)
        for ((index, replacement) in replacements) {
            if (index in 0 until controller.mediaItemCount) {
                controller.replaceMediaItem(index, replacement)
            }
        }

        if (indicesToRemove.size >= controller.mediaItemCount) {
            controller.stop()
            controller.clearMediaItems()
            stopProgressLoop()
            _state.update {
                PlaybackUiState(
                    isConnected = true,
                    shuffleEnabled = it.shuffleEnabled,
                    repeatMode = it.repeatMode,
                    playbackSpeed = savedSpeed,
                )
            }
            return
        }

        for (i in indicesToRemove.asReversed()) {
            if (i in 0 until controller.mediaItemCount) {
                controller.removeMediaItem(i)
            }
        }

        syncStateFromPlayer(controller)
    }

    fun clearError() {
        _state.update { it.copy(playbackError = null) }
    }

    fun release() {
        stopProgressLoop()
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
    }

    private fun buildMediaItem(
        track: TrackItem,
        existingQueueId: Long? = null,
    ): MediaItem {
        val queueId = existingQueueId ?: nextQueueId.getAndIncrement()
        val fileUri = Uri.fromFile(File(track.filePath))
        val artworkUri = track.coverPath?.let { path ->
            val file = File(path)
            if (file.exists()) Uri.fromFile(file) else null
        }

        val extras = Bundle().apply {
            putString(EXTRA_ALBUM_ID, track.albumId)
            putString(EXTRA_FILE_PATH, track.filePath)
            putInt(EXTRA_TRACK_ORDER, track.trackOrder)
            putLong(EXTRA_QUEUE_ID, queueId)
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
            .setMediaId("${track.filePath}#$queueId")
            .setUri(fileUri)
            .setMediaMetadata(metadata)
            .build()
    }

    private fun extractTrackItem(mediaItem: MediaItem): TrackItem {
        val metadata = mediaItem.mediaMetadata
        val extras = metadata.extras
        val filePath = extras?.getString(EXTRA_FILE_PATH) ?: mediaItem.mediaId.substringBefore('#')
        return TrackItem(
            albumId = extras?.getString(EXTRA_ALBUM_ID).orEmpty(),
            albumTitle = metadata.albumTitle?.toString().orEmpty(),
            artist = metadata.artist?.toString().orEmpty(),
            title = metadata.title?.toString().orEmpty().ifBlank { File(filePath).nameWithoutExtension },
            filePath = filePath,
            coverPath = extras?.getString(EXTRA_COVER_PATH),
            trackOrder = extras?.getInt(EXTRA_TRACK_ORDER, 0) ?: 0,
        )
    }

    private fun syncStateFromPlayer(player: Player) {
        val count = player.mediaItemCount
        val currentIdx = player.currentMediaItemIndex.coerceIn(0, (count - 1).coerceAtLeast(0))
        val queueEntries = buildList(count) {
            for (i in 0 until count) {
                val item = player.getMediaItemAt(i)
                val qId = item.mediaMetadata.extras?.getLong(EXTRA_QUEUE_ID, (i + 1).toLong())
                    ?: (i + 1).toLong()
                add(QueueEntry(queueId = qId, queueIndex = i, track = extractTrackItem(item)))
            }
        }

        val currentItem = if (count > 0) player.getMediaItemAt(currentIdx) else null
        val metadata = currentItem?.mediaMetadata
        val extras = metadata?.extras

        val albumId = extras?.getString(EXTRA_ALBUM_ID)
        val filePath = extras?.getString(EXTRA_FILE_PATH) ?: currentItem?.mediaId?.substringBefore('#')
        val coverPath = extras?.getString(EXTRA_COVER_PATH)
        val trackOrder = extras?.getInt(EXTRA_TRACK_ORDER, 0) ?: 0

        val duration = player.duration.takeIf { it > 0L } ?: 0L
        val position = player.currentPosition.coerceIn(0L, if (duration > 0L) duration else Long.MAX_VALUE)

        val repeatUi = when (player.repeatMode) {
            Player.REPEAT_MODE_ALL -> RepeatModeUi.ALL
            Player.REPEAT_MODE_ONE -> RepeatModeUi.ONE
            else -> RepeatModeUi.OFF
        }

        val canGoNext = player.hasNextMediaItem() || (repeatUi == RepeatModeUi.ALL && count > 1) || (player.shuffleModeEnabled && count > 1)

        _state.update { prev ->
            prev.copy(
                isConnected = true,
                currentAlbumId = albumId,
                currentAlbumTitle = metadata?.albumTitle?.toString().orEmpty(),
                currentTrackTitle = metadata?.title?.toString().orEmpty(),
                currentArtist = metadata?.artist?.toString().orEmpty(),
                currentCoverPath = coverPath,
                currentFilePath = filePath,
                currentTrackOrder = trackOrder,
                currentTrackIndex = currentIdx,
                totalTracksInQueue = count,
                queue = queueEntries,
                isPlaying = player.isPlaying,
                isBuffering = player.playbackState == Player.STATE_BUFFERING,
                positionMs = position,
                durationMs = duration,
                hasPrevious = player.hasPreviousMediaItem() || position > 3_000L || (repeatUi == RepeatModeUi.ALL && count > 1),
                hasNext = canGoNext,
                shuffleEnabled = player.shuffleModeEnabled,
                repeatMode = repeatUi,
                playbackSpeed = savedSpeed,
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
        private const val PREFS_NAME = "mp3_album_player_prefs"
        private const val KEY_PLAYBACK_SPEED = "playback_speed"

        private const val EXTRA_ALBUM_ID = "extra_album_id"
        private const val EXTRA_FILE_PATH = "extra_file_path"
        private const val EXTRA_COVER_PATH = "extra_cover_path"
        private const val EXTRA_TRACK_ORDER = "extra_track_order"
        private const val EXTRA_QUEUE_ID = "extra_queue_id"
    }
}
