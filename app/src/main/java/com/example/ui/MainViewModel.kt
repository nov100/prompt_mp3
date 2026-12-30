package com.example.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.AlbumUiModel
import com.example.data.CatalogAlbum
import com.example.data.CatalogLoadResult
import com.example.data.DownloadState
import com.example.data.FavoriteTrack
import com.example.data.FavoritesRepository
import com.example.data.LocalAlbum
import com.example.data.TrackItem
import com.example.playback.PlaybackUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class MainTab {
    ALL,
    LOCAL,
    FAVORITES,
}

@Immutable
data class MainUiState(
    val selectedTab: MainTab = MainTab.ALL,
    val searchQuery: String = "",
    val favoritesSearchQuery: String = "",
    val isInitialLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isOffline: Boolean = false,
    val catalogErrorMessage: String? = null,
    val offlineBannerMessage: String? = null,
    val allAlbums: List<AlbumUiModel> = emptyList(),
    val localAlbums: List<AlbumUiModel> = emptyList(),
    val favoriteTracks: List<FavoriteTrack> = emptyList(),
    val favoriteKeys: Set<String> = emptySet(),
    val totalLocalSizeBytes: Long = 0L,
    val openedAlbumId: String? = null,
    val isFullPlayerOpen: Boolean = false,
    val isQueueOpen: Boolean = false,
    val lastUpdatedMillis: Long = 0L,
    val skippedCatalogEntries: Int = 0,
) {
    val filteredAllAlbums: List<AlbumUiModel>
        get() {
            val q = searchQuery.trim()
            if (q.isEmpty()) return allAlbums
            return allAlbums.filter { album ->
                album.title.contains(q, ignoreCase = true) ||
                    album.artist.contains(q, ignoreCase = true)
            }
        }

    val filteredFavorites: List<FavoriteTrack>
        get() {
            val q = favoritesSearchQuery.trim()
            if (q.isEmpty()) return favoriteTracks
            return favoriteTracks.filter { fav ->
                fav.title.contains(q, ignoreCase = true) ||
                    fav.albumTitle.contains(q, ignoreCase = true) ||
                    fav.artist.contains(q, ignoreCase = true)
            }
        }

    val openedAlbum: AlbumUiModel?
        get() {
            val id = openedAlbumId ?: return null
            return allAlbums.firstOrNull { it.id == id }
                ?: localAlbums.firstOrNull { it.id == id }
        }

    fun isFavorite(track: TrackItem): Boolean {
        val key = FavoritesRepository.buildFavoriteKey(track)
        return key in favoriteKeys || favoriteTracks.any { it.filePath == track.filePath }
    }
}

class MainViewModel(
    private val container: AppContainer,
) : ViewModel() {

    private val storage = container.storage
    private val catalogRepository = container.catalogRepository
    private val favoritesRepository = container.favoritesRepository
    private val downloadManager = container.downloadManager
    private val playerController = container.playerController

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    val playbackState: StateFlow<PlaybackUiState> = playerController.state

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 6)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private var cachedCatalogAlbums: List<CatalogAlbum> = emptyList()
    private var newAlbumIds: Set<String> = emptySet()
    private var localAlbumRecords: List<LocalAlbum> = emptyList()
    private var favoriteRecords: List<FavoriteTrack> = emptyList()
    private var downloadStates: Map<String, DownloadState> = emptyMap()
    private var lastSucceededSignature: String = ""
    private var lastResumeRefreshMillis: Long = 0L

    init {
        playerController.connect()
        observePlayerEvents()
        loadInitialLocalAndCache()
        observeDownloads()
        refreshCatalog(isManualPull = false)
    }

    private fun observePlayerEvents() {
        viewModelScope.launch {
            playerController.events.collect { message ->
                _snackbarMessages.tryEmit(message)
            }
        }
    }

    private fun loadInitialLocalAndCache() {
        viewModelScope.launch {
            val (cache, locals, rawFavorites) = withContext(Dispatchers.IO) {
                Triple(
                    catalogRepository.loadCachedPayload(),
                    storage.loadLocalAlbums(),
                    favoritesRepository.loadFavorites(),
                )
            }
            if (cache != null) {
                cachedCatalogAlbums = cache.albums
                newAlbumIds = cache.newAlbumIds
            }
            localAlbumRecords = locals
            favoriteRecords = reconcileAndPersistFavorites(rawFavorites, locals)
            rebuildAlbumLists(
                isInitialLoading = cachedCatalogAlbums.isEmpty() && locals.isEmpty(),
                lastUpdatedMillis = cache?.lastUpdatedMillis ?: 0L,
            )
        }
    }

    private fun observeDownloads() {
        viewModelScope.launch {
            downloadManager.observeDownloads().collect { snapshot ->
                val newlyCompleted =
                    snapshot.succeededSignature.isNotEmpty() &&
                        snapshot.succeededSignature != lastSucceededSignature
                lastSucceededSignature = snapshot.succeededSignature
                downloadStates = snapshot.states

                if (newlyCompleted) {
                    val locals = withContext(Dispatchers.IO) { storage.loadLocalAlbums() }
                    localAlbumRecords = locals
                    favoriteRecords = reconcileAndPersistFavorites(favoriteRecords, locals)
                    playerController.reconcileQueueWithLocalAlbums(locals, storage::buildTrackItems)
                    _snackbarMessages.tryEmit("ดาวน์โหลดและแตกไฟล์อัลบั้มเรียบร้อย พร้อมเล่นแล้ว")
                }

                rebuildAlbumLists()
            }
        }
    }

    fun onAppResumed() {
        val now = System.currentTimeMillis()
        // ป้องกันการเรียกซ้ำถี่เกินไปจากการสลับ dialog/permission ภายในไม่กี่วินาที
        if (now - lastResumeRefreshMillis < 5_000L) return
        refreshCatalog(isManualPull = false)
    }

    fun refreshCatalog(isManualPull: Boolean = true) {
        if (_uiState.value.isRefreshing) return
        lastResumeRefreshMillis = System.currentTimeMillis()

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isRefreshing = true,
                    catalogErrorMessage = if (isManualPull) null else it.catalogErrorMessage,
                )
            }

            // อัปเดตข้อมูลในเครื่องควบคู่ไปด้วยเสมอ
            val refreshedLocals = withContext(Dispatchers.IO) { storage.loadLocalAlbums() }
            localAlbumRecords = refreshedLocals
            favoriteRecords = reconcileAndPersistFavorites(favoriteRecords, refreshedLocals)
            playerController.reconcileQueueWithLocalAlbums(refreshedLocals, storage::buildTrackItems)

            when (val result = catalogRepository.fetchCatalog()) {
                is CatalogLoadResult.Success -> {
                    val latestCache = withContext(Dispatchers.IO) { catalogRepository.loadCachedPayload() }
                    cachedCatalogAlbums = result.albums
                    newAlbumIds = latestCache?.newAlbumIds.orEmpty()
                    _uiState.update {
                        it.copy(
                            isInitialLoading = false,
                            isRefreshing = false,
                            isOffline = false,
                            offlineBannerMessage = null,
                            catalogErrorMessage = null,
                            lastUpdatedMillis = result.fetchedAtMillis,
                            skippedCatalogEntries = result.skippedCount,
                        )
                    }
                    if (isManualPull && result.skippedCount > 0) {
                        _snackbarMessages.tryEmit("อัปเดตรายการแล้ว (ข้ามรายการข้อมูลไม่ถูกต้อง ${result.skippedCount} รายการ)")
                    }
                }

                is CatalogLoadResult.OfflineCached -> {
                    val latestCache = withContext(Dispatchers.IO) { catalogRepository.loadCachedPayload() }
                    cachedCatalogAlbums = result.albums
                    newAlbumIds = latestCache?.newAlbumIds.orEmpty()
                    _uiState.update {
                        it.copy(
                            isInitialLoading = false,
                            isRefreshing = false,
                            isOffline = true,
                            offlineBannerMessage = result.message,
                            catalogErrorMessage = null,
                            lastUpdatedMillis = result.lastUpdatedMillis,
                        )
                    }
                }

                is CatalogLoadResult.Error -> {
                    val hasCache = result.cachedAlbums.isNotEmpty()
                    if (hasCache) {
                        cachedCatalogAlbums = result.cachedAlbums
                    }
                    val online = withContext(Dispatchers.IO) { catalogRepository.isNetworkAvailable() }
                    _uiState.update {
                        it.copy(
                            isInitialLoading = false,
                            isRefreshing = false,
                            isOffline = !online,
                            offlineBannerMessage = if (!online) result.message else null,
                            catalogErrorMessage = if (online || !hasCache) result.message else null,
                            lastUpdatedMillis = result.lastUpdatedMillis,
                        )
                    }
                }
            }

            rebuildAlbumLists(isInitialLoading = false)
        }
    }

    fun selectTab(tab: MainTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun updateFavoritesSearchQuery(query: String) {
        _uiState.update { it.copy(favoritesSearchQuery = query) }
    }

    fun openAlbumDetail(albumId: String) {
        _uiState.update {
            it.copy(
                openedAlbumId = albumId,
                isFullPlayerOpen = false,
                isQueueOpen = false,
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            catalogRepository.markAlbumSeen(albumId)
        }
        if (albumId in newAlbumIds) {
            newAlbumIds = newAlbumIds - albumId
            rebuildAlbumLists()
        }
    }

    fun openCurrentAlbumFromPlayer() {
        val albumId = playbackState.value.currentAlbumId ?: return
        openAlbumDetail(albumId)
    }

    fun closeAlbumDetail() {
        _uiState.update { it.copy(openedAlbumId = null) }
    }

    fun openFullPlayer() {
        if (playbackState.value.hasActiveTrack) {
            _uiState.update { it.copy(isFullPlayerOpen = true, isQueueOpen = false) }
        }
    }

    fun closeFullPlayer() {
        _uiState.update { it.copy(isFullPlayerOpen = false) }
    }

    fun openQueue() {
        _uiState.update { it.copy(isQueueOpen = true, isFullPlayerOpen = false) }
    }

    fun closeQueue() {
        _uiState.update { it.copy(isQueueOpen = false) }
    }

    fun startOrRetryDownload(album: AlbumUiModel) {
        if (album.zipUrl.isNullOrBlank()) {
            _snackbarMessages.tryEmit("ไม่พบลิงก์ดาวน์โหลดสำหรับอัลบั้มนี้")
            return
        }
        downloadManager.startDownload(album)
        viewModelScope.launch(Dispatchers.IO) {
            catalogRepository.markAlbumSeen(album.id)
        }
        if (album.id in newAlbumIds) {
            newAlbumIds = newAlbumIds - album.id
            rebuildAlbumLists()
        }
    }

    fun cancelDownload(albumId: String) {
        downloadManager.cancelDownload(albumId)
        _snackbarMessages.tryEmit("ยกเลิกการดาวน์โหลดแล้ว (สามารถกดโหลดต่อภายหลังได้)")
    }

    fun playAlbum(album: AlbumUiModel, trackIndex: Int = 0, shuffle: Boolean = false) {
        if (!album.isDownloaded) return
        playerController.playAlbum(album, trackIndex, shuffle = shuffle)
    }

    fun playFavorites(startFavorite: FavoriteTrack? = null, shuffle: Boolean = false) {
        val playableFavorites = favoriteRecords.filter { it.isAvailable }
        if (playableFavorites.isEmpty()) {
            _snackbarMessages.tryEmit("ไม่พบไฟล์เพลงโปรดที่พร้อมเล่นในเครื่อง")
            return
        }
        if (shuffle) {
            playerController.playTracks(playableFavorites.map { it.toTrackItem() }.shuffled(), startIndex = 0)
            return
        }
        val tracks = playableFavorites.map { it.toTrackItem() }
        val startIndex = if (startFavorite != null) {
            playableFavorites.indexOfFirst { it.id == startFavorite.id }.coerceAtLeast(0)
        } else {
            0
        }
        playerController.playTracks(tracks, startIndex = startIndex)
    }

    fun toggleFavorite(track: TrackItem) {
        val (updated, isNowFavorite) = FavoritesRepository.toggleFavorite(favoriteRecords, track)
        favoriteRecords = updated
        publishFavorites()
        viewModelScope.launch(Dispatchers.IO) {
            favoritesRepository.saveFavorites(updated)
        }
        val msg = if (isNowFavorite) {
            "เพิ่ม \"${track.title}\" ในเพลงโปรดแล้ว"
        } else {
            "ลบ \"${track.title}\" ออกจากเพลงโปรดแล้ว"
        }
        _snackbarMessages.tryEmit(msg)
    }

    fun removeFavorite(fav: FavoriteTrack) {
        val updated = favoriteRecords.filterNot { it.id == fav.id }
        favoriteRecords = updated
        publishFavorites()
        viewModelScope.launch(Dispatchers.IO) {
            favoritesRepository.saveFavorites(updated)
        }
        _snackbarMessages.tryEmit("ลบ \"${fav.title}\" ออกจากเพลงโปรดแล้ว")
    }

    fun clearAllFavorites() {
        favoriteRecords = emptyList()
        publishFavorites()
        viewModelScope.launch(Dispatchers.IO) {
            favoritesRepository.saveFavorites(emptyList())
        }
        _snackbarMessages.tryEmit("ล้างรายการเพลงโปรดทั้งหมดแล้ว")
    }

    fun playNext(track: TrackItem) {
        if (playerController.playNext(track)) {
            _snackbarMessages.tryEmit("ตั้งให้เล่น \"${track.title}\" เป็นเพลงถัดไป")
        }
    }

    fun addToQueue(track: TrackItem) {
        if (playerController.addToQueue(track)) {
            _snackbarMessages.tryEmit("เพิ่ม \"${track.title}\" ต่อท้ายคิวแล้ว")
        }
    }

    fun addAlbumToQueue(album: AlbumUiModel) {
        if (!album.isDownloaded || album.tracks.isEmpty()) return
        album.tracks.forEach { playerController.addToQueue(it) }
        _snackbarMessages.tryEmit("เพิ่มทั้งอัลบั้ม \"${album.title}\" ต่อท้ายคิวแล้ว")
    }

    fun playQueueItem(queueIndex: Int) {
        playerController.playQueueItem(queueIndex)
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        playerController.moveQueueItem(fromIndex, toIndex)
    }

    fun removeQueueItem(queueIndex: Int) {
        playerController.removeQueueItem(queueIndex)
    }

    fun clearUpcomingQueue() {
        playerController.clearUpcomingQueue()
        _snackbarMessages.tryEmit("ล้างคิวเพลงถัดไปเรียบร้อย")
    }

    fun togglePlayPause() {
        playerController.togglePlayPause()
    }

    fun seekTo(positionMs: Long) {
        playerController.seekTo(positionMs)
    }

    fun seekToNext() {
        playerController.seekToNext()
    }

    fun seekToPrevious() {
        playerController.seekToPrevious()
    }

    fun toggleShuffle() {
        playerController.toggleShuffle()
    }

    fun cycleRepeatMode() {
        playerController.cycleRepeatMode()
    }

    fun setPlaybackSpeed(speed: Float) {
        playerController.setPlaybackSpeed(speed)
        _snackbarMessages.tryEmit("ตั้งความเร็วการเล่นเป็น ${formatSpeedLabel(speed)}")
    }

    fun setSleepTimerMinutes(minutes: Int) {
        playerController.setSleepTimerMinutes(minutes)
        if (minutes <= 0) {
            _snackbarMessages.tryEmit("ปิดการตั้งเวลาปิดเพลงแล้ว")
        } else {
            _snackbarMessages.tryEmit("จะหยุดเล่นอัตโนมัติใน $minutes นาที")
        }
    }

    fun setSleepTimerEndOfTrack() {
        playerController.setSleepTimerEndOfTrack()
        _snackbarMessages.tryEmit("จะหยุดเล่นอัตโนมัติเมื่อจบเพลงนี้")
    }

    fun cancelSleepTimer() {
        playerController.cancelSleepTimer()
        _snackbarMessages.tryEmit("ยกเลิกการตั้งเวลาปิดเพลงแล้ว")
    }

    fun clearPlaybackError() {
        playerController.clearError()
    }

    fun deleteLocalAlbum(album: AlbumUiModel) {
        viewModelScope.launch {
            downloadManager.cancelDownload(album.id)
            // ลบเพลงของอัลบั้มออกจากคิวอย่างปลอดภัยโดยไม่ให้เพลงจากอัลบั้มอื่นหรือแอปแครช
            playerController.removeAlbumFromQueue(album.id)
            val deleted = withContext(Dispatchers.IO) {
                storage.deleteLocalAlbum(album.id)
            }
            val updatedLocals = withContext(Dispatchers.IO) { storage.loadLocalAlbums() }
            localAlbumRecords = updatedLocals
            favoriteRecords = reconcileAndPersistFavorites(favoriteRecords, updatedLocals)
            if (deleted) {
                _snackbarMessages.tryEmit("ลบอัลบั้ม \"${album.title}\" ออกจากเครื่องแล้ว")
            } else {
                _snackbarMessages.tryEmit("ไม่สามารถลบไฟล์บางส่วนของอัลบั้มได้")
            }
            // หากอัลบั้มนี้ถูกลบออกจาก catalog แล้ว ให้ปิดหน้ารายละเอียดกลับไปหน้าแรก
            if (!album.isInCatalog && _uiState.value.openedAlbumId == album.id) {
                _uiState.update { it.copy(openedAlbumId = null) }
            }
            rebuildAlbumLists()
        }
    }

    private suspend fun reconcileAndPersistFavorites(
        current: List<FavoriteTrack>,
        locals: List<LocalAlbum>,
    ): List<FavoriteTrack> {
        val reconciled = withContext(Dispatchers.IO) {
            FavoritesRepository.reconcileWithLocalAlbums(
                favorites = current,
                localAlbums = locals,
                buildTracks = storage::buildTrackItems,
            )
        }
        if (reconciled != current) {
            withContext(Dispatchers.IO) {
                favoritesRepository.saveFavorites(reconciled)
            }
        }
        return reconciled
    }

    private fun publishFavorites() {
        val keys = favoriteRecords.mapTo(mutableSetOf()) { it.id }
        _uiState.update {
            it.copy(
                favoriteTracks = favoriteRecords,
                favoriteKeys = keys,
            )
        }
    }

    private fun rebuildAlbumLists(
        isInitialLoading: Boolean = _uiState.value.isInitialLoading,
        lastUpdatedMillis: Long = _uiState.value.lastUpdatedMillis,
    ) {
        val localById = localAlbumRecords.associateBy { it.id }

        // รายการสำหรับแท็บ "อัลบั้มทั้งหมด" มาจาก catalog.json
        val catalogModels = cachedCatalogAlbums.map { cat ->
            val local = localById[cat.id]
            val tracks = if (local != null) storage.buildTrackItems(local) else emptyList()
            val dlState = downloadStates[cat.id] ?: DownloadState.Idle
            AlbumUiModel(
                id = cat.id,
                title = cat.title,
                artist = cat.artist,
                catalogVersion = cat.version,
                localVersion = local?.version,
                zipUrl = cat.zipUrl,
                coverUrl = cat.coverUrl,
                localCoverPath = local?.coverPath,
                tracks = tracks,
                localSizeBytes = local?.sizeBytes ?: 0L,
                isInCatalog = true,
                isNew = (cat.id in newAlbumIds) && (local == null),
                downloadState = dlState,
            )
        }

        // รายการสำหรับแท็บ "ในเครื่อง" รวมอัลบั้มที่โหลดแล้วทั้งหมด (แม้ถูกลบออกจาก catalog.json ก็ยังเล่นได้!)
        val catalogById = cachedCatalogAlbums.associateBy { it.id }
        val localModels = localAlbumRecords.map { local ->
            val cat = catalogById[local.id]
            val tracks = storage.buildTrackItems(local)
            val dlState = downloadStates[local.id] ?: DownloadState.Idle
            AlbumUiModel(
                id = local.id,
                title = cat?.title ?: local.title,
                artist = cat?.artist?.ifBlank { local.artist } ?: local.artist,
                catalogVersion = cat?.version,
                localVersion = local.version,
                zipUrl = cat?.zipUrl,
                coverUrl = cat?.coverUrl,
                localCoverPath = local.coverPath,
                tracks = tracks,
                localSizeBytes = local.sizeBytes,
                isInCatalog = cat != null,
                isNew = false,
                downloadState = dlState,
            )
        }

        val totalBytes = localModels.sumOf { it.localSizeBytes }
        val favKeys = favoriteRecords.mapTo(mutableSetOf()) { it.id }

        _uiState.update {
            it.copy(
                isInitialLoading = isInitialLoading,
                allAlbums = catalogModels,
                localAlbums = localModels,
                favoriteTracks = favoriteRecords,
                favoriteKeys = favKeys,
                totalLocalSizeBytes = totalBytes,
                lastUpdatedMillis = lastUpdatedMillis,
            )
        }
    }

    override fun onCleared() {
        playerController.release()
        super.onCleared()
    }

    companion object {
        fun formatSpeedLabel(speed: Float): String {
            return when (speed) {
                0.5f -> "0.5x"
                0.75f -> "0.75x"
                1.0f -> "1.0x"
                1.25f -> "1.25x"
                1.5f -> "1.5x"
                1.75f -> "1.75x"
                2.0f -> "2.0x"
                else -> String.format(java.util.Locale.US, "%.2fx", speed).trimEnd('0').replace(".x", ".0x")
            }
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(container) as T
        }
    }
}
