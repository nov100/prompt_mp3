package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.AlbumStatus
import com.example.data.AlbumUiModel
import com.example.ui.MainTab
import com.example.ui.MainViewModel
import com.example.ui.components.BottomNavBar
import com.example.ui.components.MiniPlayerBar
import com.example.ui.screens.AlbumDetailScreen
import com.example.ui.screens.AllAlbumsScreen
import com.example.ui.screens.FullPlayerScreen
import com.example.ui.screens.LocalAlbumsScreen
import com.example.ui.theme.BgDark
import com.example.ui.theme.CardElevatedDark
import com.example.ui.theme.Mp3AlbumTheme
import com.example.ui.theme.TextPrimary

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(BgDark.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(BgDark.toArgb()),
        )

        val container = (application as Mp3AlbumApp).container

        setContent {
            Mp3AlbumTheme {
                val mainViewModel: MainViewModel = viewModel(
                    factory = MainViewModel.Factory(container),
                )
                Mp3AlbumRoot(viewModel = mainViewModel)
            }
        }
    }
}

@Composable
private fun Mp3AlbumRoot(viewModel: MainViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // ขอสิทธิ์แจ้งเตือนบน Android 13+ เฉพาะตอนผู้ใช้กดดาวน์โหลดจริง
    var pendingDownloadAlbum by remember { mutableStateOf<AlbumUiModel?>(null) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        // ไม่ว่าจะอนุญาตหรือไม่ก็ยังเริ่มดาวน์โหลดต่อได้
        pendingDownloadAlbum?.let { viewModel.startOrRetryDownload(it) }
        pendingDownloadAlbum = null
    }

    val requestDownloadWithPermission: (AlbumUiModel) -> Unit = { album ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingDownloadAlbum = album
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.startOrRetryDownload(album)
        }
    }

    // โหลด catalog.json ใหม่ทุกครั้งที่กลับเข้าแอป
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(viewModel) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(playbackState.playbackError) {
        val err = playbackState.playbackError
        if (!err.isNullOrBlank()) {
            snackbarHostState.showSnackbar(err)
            viewModel.clearPlaybackError()
        }
    }

    val handleCardPrimaryAction: (AlbumUiModel) -> Unit = { album ->
        when (album.status) {
            AlbumStatus.READY_PLAY -> {
                viewModel.playAlbum(album, trackIndex = 0)
            }
            AlbumStatus.READY_DOWNLOAD, AlbumStatus.UPDATE_AVAILABLE, AlbumStatus.FAILED -> {
                requestDownloadWithPermission(album)
            }
            AlbumStatus.DOWNLOADING, AlbumStatus.EXTRACTING -> Unit
        }
    }

    val openedAlbum = uiState.openedAlbum

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark),
    ) {
        Scaffold(
            containerColor = BgDark,
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = CardElevatedDark,
                        contentColor = TextPrimary,
                    )
                }
            },
            bottomBar = {
                Column(modifier = Modifier.background(BgDark)) {
                    MiniPlayerBar(
                        playbackState = playbackState,
                        onOpenFullPlayer = { viewModel.openFullPlayer() },
                        onPrevious = { viewModel.seekToPrevious() },
                        onTogglePlayPause = { viewModel.togglePlayPause() },
                        onNext = { viewModel.seekToNext() },
                        onSeekTo = { viewModel.seekTo(it) },
                        modifier = if (openedAlbum != null) {
                            Modifier.navigationBarsPadding()
                        } else {
                            Modifier
                        },
                    )
                    if (openedAlbum == null) {
                        BottomNavBar(
                            selectedTab = uiState.selectedTab,
                            onSelectTab = { viewModel.selectTab(it) },
                        )
                    }
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (openedAlbum != null) {
                    AlbumDetailScreen(
                        album = openedAlbum,
                        playbackState = playbackState,
                        onBack = { viewModel.closeAlbumDetail() },
                        onPlayTrack = { trackIndex ->
                            viewModel.playAlbum(openedAlbum, trackIndex)
                        },
                        onDownloadOrUpdate = {
                            requestDownloadWithPermission(openedAlbum)
                        },
                        onCancelDownload = {
                            viewModel.cancelDownload(openedAlbum.id)
                        },
                        onDeleteAlbum = {
                            viewModel.deleteLocalAlbum(openedAlbum)
                        },
                    )
                } else {
                    when (uiState.selectedTab) {
                        MainTab.ALL -> {
                            AllAlbumsScreen(
                                uiState = uiState,
                                currentPlayingAlbumId = playbackState.currentAlbumId,
                                onSearchQueryChange = { viewModel.updateSearchQuery(it) },
                                onRefresh = { viewModel.refreshCatalog(isManualPull = true) },
                                onOpenAlbum = { viewModel.openAlbumDetail(it) },
                                onPrimaryAction = handleCardPrimaryAction,
                                onCancelDownload = { viewModel.cancelDownload(it) },
                            )
                        }

                        MainTab.LOCAL -> {
                            LocalAlbumsScreen(
                                uiState = uiState,
                                currentPlayingAlbumId = playbackState.currentAlbumId,
                                onGoToAllAlbums = { viewModel.selectTab(MainTab.ALL) },
                                onOpenAlbum = { viewModel.openAlbumDetail(it) },
                                onPrimaryAction = handleCardPrimaryAction,
                                onCancelDownload = { viewModel.cancelDownload(it) },
                            )
                        }
                    }
                }
            }
        }

        // หน้าเครื่องเล่นเต็มจอ
        AnimatedVisibility(
            visible = uiState.isFullPlayerOpen && playbackState.hasActiveTrack,
            enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(),
        ) {
            FullPlayerScreen(
                playbackState = playbackState,
                onClose = { viewModel.closeFullPlayer() },
                onPrevious = { viewModel.seekToPrevious() },
                onTogglePlayPause = { viewModel.togglePlayPause() },
                onNext = { viewModel.seekToNext() },
                onSeekTo = { viewModel.seekTo(it) },
            )
        }
    }
}
