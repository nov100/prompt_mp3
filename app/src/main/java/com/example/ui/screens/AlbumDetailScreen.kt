package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AlbumStorage
import com.example.data.AlbumUiModel
import com.example.data.DownloadState
import com.example.data.TrackItem
import com.example.playback.PlaybackUiState
import com.example.ui.components.AlbumCover
import com.example.ui.components.TrackOverflowMenu
import com.example.ui.theme.AccentOrange
import com.example.ui.theme.AccentOrangeLight
import com.example.ui.theme.AccentOrangeSoft
import com.example.ui.theme.BgDark
import com.example.ui.theme.BorderDark
import com.example.ui.theme.CardDark
import com.example.ui.theme.CardElevatedDark
import com.example.ui.theme.PillDark
import com.example.ui.theme.StatusErrorRed
import com.example.ui.theme.StatusErrorRedBg
import com.example.ui.theme.StatusUpdateAmber
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun AlbumDetailScreen(
    album: AlbumUiModel,
    playbackState: PlaybackUiState,
    isTrackFavorite: (TrackItem) -> Boolean,
    onBack: () -> Unit,
    onPlayTrack: (Int) -> Unit,
    onShufflePlay: () -> Unit,
    onPlayNext: (TrackItem) -> Unit,
    onAddToQueue: (TrackItem) -> Unit,
    onAddAlbumToQueue: () -> Unit,
    onToggleFavorite: (TrackItem) -> Unit,
    onDownloadOrUpdate: () -> Unit,
    onCancelDownload: () -> Unit,
    onDeleteAlbum: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    var menuExpanded by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var searchExpanded by remember { mutableStateOf(false) }
    var trackSearchQuery by remember { mutableStateOf("") }

    val displayedTracks = remember(album.tracks, trackSearchQuery) {
        val q = trackSearchQuery.trim()
        if (q.isEmpty()) {
            album.tracks.mapIndexed { idx, track -> idx to track }
        } else {
            album.tracks
                .mapIndexed { idx, track -> idx to track }
                .filter { (_, track) ->
                    track.title.contains(q, ignoreCase = true) ||
                        track.artist.contains(q, ignoreCase = true)
                }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BgDark),
    ) {
        // แถบด้านบน: ย้อนกลับ / "อัลบั้ม" / ค้นหา / เมนู
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("detail_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.content_desc_back),
                    tint = TextPrimary,
                )
            }

            Text(
                text = stringResource(R.string.screen_album),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            if (album.isDownloaded) {
                IconButton(
                    onClick = {
                        searchExpanded = !searchExpanded
                        if (!searchExpanded) trackSearchQuery = ""
                    },
                    modifier = Modifier.testTag("detail_search_button"),
                ) {
                    Icon(
                        imageVector = if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                        contentDescription = stringResource(R.string.content_desc_search),
                        tint = if (searchExpanded) AccentOrange else TextPrimary,
                    )
                }

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag("detail_more_menu"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.content_desc_more),
                            tint = TextPrimary,
                        )
                    }

                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = CardDark,
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "เพิ่มทั้งอัลบั้มต่อท้ายคิว",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = TextPrimary,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.PlaylistAdd,
                                    contentDescription = null,
                                    tint = AccentOrange,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onAddAlbumToQueue()
                            },
                        )

                        if (album.hasUpdate && album.downloadState is DownloadState.Idle) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "อัปเดตเวอร์ชันใหม่ (v${album.catalogVersion})",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = StatusUpdateAmber,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.SystemUpdateAlt,
                                        contentDescription = null,
                                        tint = StatusUpdateAmber,
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onDownloadOrUpdate()
                                },
                            )
                        }

                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.action_delete_album),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = StatusErrorRed,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = null,
                                    tint = StatusErrorRed,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                showDeleteDialog = true
                            },
                            modifier = Modifier.testTag("detail_delete_menu_item"),
                        )
                    }
                }
            }
        }

        AnimatedVisibility(visible = searchExpanded && album.isDownloaded) {
            OutlinedTextField(
                value = trackSearchQuery,
                onValueChange = { trackSearchQuery = it },
                placeholder = {
                    Text(
                        text = stringResource(R.string.search_tracks_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = TextSecondary,
                    )
                },
                trailingIcon = {
                    if (trackSearchQuery.isNotEmpty()) {
                        IconButton(onClick = { trackSearchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.content_desc_clear_search),
                                tint = TextSecondary,
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = CardDark,
                    unfocusedContainerColor = CardDark,
                    focusedBorderColor = AccentOrange,
                    unfocusedBorderColor = BorderDark,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    cursorColor = AccentOrange,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("detail_track_search_input"),
            )
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            // ส่วนหัวอัลบั้มแบบแนวนอนตามดีไซน์
            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                    ) {
                        AlbumCover(
                            coverModel = album.effectiveCoverModel,
                            cornerRadius = 16.dp,
                            contentDescription = album.title,
                            modifier = Modifier
                                .size(124.dp)
                                .aspectRatio(1f),
                        )

                        Spacer(modifier = Modifier.width(16.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = album.title,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontSize = 22.sp,
                                    lineHeight = 30.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = TextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = album.artist.ifBlank { "ไม่ระบุศิลปิน" },
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            val metaParts = buildList {
                                if (album.isDownloaded) {
                                    add("${album.tracks.size} เพลง")
                                    add(AlbumStorage.formatBytes(album.localSizeBytes))
                                } else if (album.catalogVersion != null) {
                                    add("เวอร์ชัน ${album.catalogVersion}")
                                    add("พร้อมดาวน์โหลด")
                                }
                            }
                            Text(
                                text = metaParts.joinToString(" · "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                                maxLines = 2,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // ปุ่มหลัก: เมื่อโหลดแล้วแสดงคู่ปุ่ม "เล่นทั้งหมด" + "สุ่มเล่น"
                    DetailActionButtons(
                        album = album,
                        onPlayAll = { onPlayTrack(0) },
                        onShufflePlay = onShufflePlay,
                        onDownloadOrUpdate = onDownloadOrUpdate,
                        onCancelDownload = onCancelDownload,
                    )

                    if (album.isDownloaded && album.hasUpdate && album.downloadState is DownloadState.Idle) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onDownloadOrUpdate,
                            shape = RoundedCornerShape(24.dp),
                            border = BorderStroke(1.dp, StatusUpdateAmber.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("detail_update_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdateAlt,
                                contentDescription = null,
                                tint = StatusUpdateAmber,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "อัปเดตเป็นเวอร์ชัน ${album.catalogVersion}",
                                color = StatusUpdateAmber,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }

                    if (album.downloadState is DownloadState.Failed) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            color = StatusErrorRedBg,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = album.downloadState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = StatusErrorRed,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))
                }
            }

            if (album.isDownloaded) {
                item {
                    Text(
                        text = stringResource(R.string.section_track_list),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                        color = TextPrimary,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }

                if (displayedTracks.isEmpty()) {
                    item {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                        ) {
                            Text(
                                text = "ไม่พบเพลงที่ตรงกับ \"$trackSearchQuery\"",
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextSecondary,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                } else {
                    itemsIndexed(
                        items = displayedTracks,
                        key = { _, pair -> pair.second.filePath },
                    ) { listIdx, (originalIndex, track) ->
                        val isPlayingThisTrack = playbackState.currentFilePath == track.filePath
                        var rowMenuExpanded by remember { mutableStateOf(false) }

                        if (isPlayingThisTrack) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = CardElevatedDark,
                                border = BorderStroke(0.5.dp, BorderDark),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .testTag("track_row_$originalIndex"),
                            ) {
                                AlbumTrackRowContent(
                                    track = track,
                                    displaySubtitle = album.title,
                                    isActive = true,
                                    isCurrentlyPlaying = playbackState.isPlaying,
                                    isFavorite = isTrackFavorite(track),
                                    menuExpanded = rowMenuExpanded,
                                    onRowClick = { onPlayTrack(originalIndex) },
                                    onMenuToggle = { rowMenuExpanded = it },
                                    onPlayNext = { onPlayNext(track) },
                                    onAddToQueue = { onAddToQueue(track) },
                                    onToggleFavorite = { onToggleFavorite(track) },
                                )
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("track_row_$originalIndex"),
                            ) {
                                AlbumTrackRowContent(
                                    track = track,
                                    displaySubtitle = album.title,
                                    isActive = false,
                                    isCurrentlyPlaying = false,
                                    isFavorite = isTrackFavorite(track),
                                    menuExpanded = rowMenuExpanded,
                                    onRowClick = { onPlayTrack(originalIndex) },
                                    onMenuToggle = { rowMenuExpanded = it },
                                    onPlayNext = { onPlayNext(track) },
                                    onAddToQueue = { onAddToQueue(track) },
                                    onToggleFavorite = { onToggleFavorite(track) },
                                )
                                if (listIdx < displayedTracks.lastIndex) {
                                    HorizontalDivider(
                                        thickness = 0.5.dp,
                                        color = BorderDark.copy(alpha = 0.55f),
                                        modifier = Modifier.padding(start = 52.dp, end = 8.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CardDark,
                        border = BorderStroke(1.dp, BorderDark),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(24.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                tint = AccentOrange,
                                modifier = Modifier.size(40.dp),
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "ยังไม่ได้ดาวน์โหลดอัลบั้มนี้",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "กดปุ่มดาวน์โหลดด้านบนเพื่อบันทึกเพลงลงเครื่องและฟังแบบออฟไลน์",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = CardDark,
            title = {
                Text(
                    text = "ยืนยันการลบอัลบั้ม",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                )
            },
            text = {
                Text(
                    text = "ต้องการลบเพลงทั้งหมดในอัลบั้ม \"${album.title}\" (${AlbumStorage.formatBytes(album.localSizeBytes)}) ออกจากเครื่องใช่หรือไม่? เพลงของอัลบั้มนี้ในคิวจะถูกนำออกอย่างปลอดภัย",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextSecondary,
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = TextSecondary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteDialog = false
                        onDeleteAlbum()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StatusErrorRed,
                        contentColor = BgDark,
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_delete_album_button"),
                ) {
                    Text(
                        text = stringResource(R.string.action_delete_album),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            },
        )
    }
}

@Composable
private fun AlbumTrackRowContent(
    track: TrackItem,
    displaySubtitle: String,
    isActive: Boolean,
    isCurrentlyPlaying: Boolean,
    isFavorite: Boolean,
    menuExpanded: Boolean,
    onRowClick: () -> Unit,
    onMenuToggle: (Boolean) -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(onClick = onRowClick)
            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(38.dp),
        ) {
            if (isActive) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(AccentOrange),
                ) {
                    Icon(
                        imageVector = if (isCurrentlyPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "กำลังเล่น",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
            } else {
                Text(
                    text = "${track.trackOrder}",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal),
                    color = TextSecondary,
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                ),
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = displaySubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Box {
            IconButton(
                onClick = { onMenuToggle(true) },
                modifier = Modifier.testTag("track_menu_${track.trackOrder}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = stringResource(R.string.content_desc_more),
                    tint = TextPrimary.copy(alpha = 0.85f),
                    modifier = Modifier.size(22.dp),
                )
            }

            TrackOverflowMenu(
                expanded = menuExpanded,
                isFavorite = isFavorite,
                onDismiss = { onMenuToggle(false) },
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onToggleFavorite = onToggleFavorite,
            )
        }
    }
}

@Composable
private fun DetailActionButtons(
    album: AlbumUiModel,
    onPlayAll: () -> Unit,
    onShufflePlay: () -> Unit,
    onDownloadOrUpdate: () -> Unit,
    onCancelDownload: () -> Unit,
) {
    when (val dl = album.downloadState) {
        is DownloadState.Queued, is DownloadState.Downloading -> {
            val progress = (dl as? DownloadState.Downloading)?.progressPercent ?: 0
            val indeterminate = dl is DownloadState.Queued || (dl is DownloadState.Downloading && dl.totalBytes <= 0L)
            OutlinedButton(
                onClick = onCancelDownload,
                shape = RoundedCornerShape(28.dp),
                border = BorderStroke(1.dp, AccentOrange),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("detail_cancel_button"),
            ) {
                if (indeterminate) {
                    CircularProgressIndicator(
                        color = AccentOrange,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(22.dp),
                    )
                } else {
                    CircularProgressIndicator(
                        progress = { progress / 100f },
                        color = AccentOrange,
                        trackColor = AccentOrangeSoft,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = if (indeterminate) "กำลังเชื่อมต่อ… (แตะเพื่อยกเลิก)" else "กำลังดาวน์โหลด $progress% · ยกเลิก",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        is DownloadState.Extracting -> {
            Button(
                onClick = {},
                enabled = false,
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(
                    disabledContainerColor = AccentOrangeSoft,
                    disabledContentColor = AccentOrangeLight,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
            ) {
                CircularProgressIndicator(
                    color = AccentOrangeLight,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "กำลังแตกไฟล์เพลง ${dl.progressPercent}%",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }

        is DownloadState.Failed -> {
            Button(
                onClick = onDownloadOrUpdate,
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = StatusErrorRed,
                    contentColor = BgDark,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("detail_retry_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.action_retry),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }

        is DownloadState.Idle -> {
            if (album.isDownloaded) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Button(
                        onClick = onPlayAll,
                        shape = RoundedCornerShape(28.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AccentOrange,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .testTag("detail_play_all_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_play_all),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                        )
                    }

                    OutlinedButton(
                        onClick = onShufflePlay,
                        shape = RoundedCornerShape(28.dp),
                        border = BorderStroke(1.dp, BorderDark),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = PillDark,
                            contentColor = TextPrimary,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .testTag("detail_shuffle_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_shuffle_play),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                        )
                    }
                }
            } else {
                Button(
                    onClick = onDownloadOrUpdate,
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentOrange,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("detail_download_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_download),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }
}
