package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AlbumStorage
import com.example.data.AlbumUiModel
import com.example.data.DownloadState
import com.example.playback.PlaybackUiState
import com.example.ui.components.AlbumCover
import com.example.ui.theme.AccentViolet
import com.example.ui.theme.AccentVioletLight
import com.example.ui.theme.AccentVioletSoft
import com.example.ui.theme.BgDark
import com.example.ui.theme.BorderDark
import com.example.ui.theme.CardDark
import com.example.ui.theme.StatusErrorRed
import com.example.ui.theme.StatusErrorRedBg
import com.example.ui.theme.StatusReadyGreen
import com.example.ui.theme.StatusUpdateAmber
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun AlbumDetailScreen(
    album: AlbumUiModel,
    playbackState: PlaybackUiState,
    onBack: () -> Unit,
    onPlayTrack: (Int) -> Unit,
    onDownloadOrUpdate: () -> Unit,
    onCancelDownload: () -> Unit,
    onDeleteAlbum: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    var menuExpanded by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BgDark),
    ) {
        // แถบด้านบนพร้อมปุ่มย้อนกลับและเมนูมุมขวาบน (ซ่อนปุ่มลบกันกดพลาด)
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
                text = album.title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            if (album.isDownloaded) {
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
            } else {
                Spacer(modifier = Modifier.width(48.dp))
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    AlbumCover(
                        coverModel = album.effectiveCoverModel,
                        cornerRadius = 16.dp,
                        contentDescription = album.title,
                        modifier = Modifier
                            .widthIn(max = 260.dp)
                            .fillMaxWidth(0.72f)
                            .aspectRatio(1f),
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = album.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary,
                        textAlign = TextAlign.Center,
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = album.artist.ifBlank { "ไม่ระบุศิลปิน" },
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary,
                        textAlign = TextAlign.Center,
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    val metaParts = buildList {
                        if (album.isDownloaded) {
                            add("${album.tracks.size} เพลง")
                            add(AlbumStorage.formatBytes(album.localSizeBytes))
                            add("เวอร์ชัน ${album.localVersion}")
                        } else if (album.catalogVersion != null) {
                            add("เวอร์ชัน ${album.catalogVersion}")
                            add("พร้อมดาวน์โหลด")
                        }
                        if (!album.isInCatalog && album.isDownloaded) {
                            add("เก็บในเครื่อง")
                        }
                    }

                    Text(
                        text = metaParts.joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (album.isDownloaded) StatusReadyGreen else TextSecondary,
                        textAlign = TextAlign.Center,
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // ปุ่มหลักเพียงปุ่มเดียวของหน้าอัลบั้ม
                    DetailPrimaryButton(
                        album = album,
                        onPlayAll = { onPlayTrack(0) },
                        onDownloadOrUpdate = onDownloadOrUpdate,
                        onCancelDownload = onCancelDownload,
                    )

                    // ข้อความแจ้งกรณีมีอัปเดตให้กดได้โดยไม่บังปุ่มหลักเล่นทั้งหมด
                    if (album.isDownloaded && album.hasUpdate && album.downloadState is DownloadState.Idle) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onDownloadOrUpdate,
                            shape = RoundedCornerShape(12.dp),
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
                        Spacer(modifier = Modifier.height(8.dp))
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

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }

            if (album.isDownloaded) {
                item {
                    Text(
                        text = "รายชื่อเพลง",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }

                itemsIndexed(
                    items = album.tracks,
                    key = { _, track -> track.filePath },
                ) { index, track ->
                    val isPlayingThisTrack = playbackState.currentFilePath == track.filePath
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isPlayingThisTrack) AccentVioletSoft else CardDark,
                        border = if (isPlayingThisTrack) {
                            BorderStroke(1.dp, AccentViolet)
                        } else {
                            BorderStroke(1.dp, BorderDark.copy(alpha = 0.6f))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("track_row_$index"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clickable { onPlayTrack(index) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.width(32.dp),
                            ) {
                                if (isPlayingThisTrack) {
                                    Icon(
                                        imageVector = Icons.Rounded.GraphicEq,
                                        contentDescription = "กำลังเล่น",
                                        tint = AccentVioletLight,
                                        modifier = Modifier.size(22.dp),
                                    )
                                } else {
                                    Text(
                                        text = "${track.trackOrder}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary,
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontWeight = if (isPlayingThisTrack) FontWeight.SemiBold else FontWeight.Normal,
                                    ),
                                    color = if (isPlayingThisTrack) AccentVioletLight else TextPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Icon(
                                imageVector = if (isPlayingThisTrack) Icons.Rounded.PlayArrow else Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = if (isPlayingThisTrack) AccentVioletLight else TextSecondary.copy(alpha = 0.6f),
                                modifier = Modifier.size(20.dp),
                            )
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
                                tint = AccentVioletLight,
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
                    text = "ต้องการลบเพลงทั้งหมดในอัลบั้ม \"${album.title}\" (${AlbumStorage.formatBytes(album.localSizeBytes)}) ออกจากเครื่องใช่หรือไม่?",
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
private fun DetailPrimaryButton(
    album: AlbumUiModel,
    onPlayAll: () -> Unit,
    onDownloadOrUpdate: () -> Unit,
    onCancelDownload: () -> Unit,
) {
    when (val dl = album.downloadState) {
        is DownloadState.Queued, is DownloadState.Downloading -> {
            val progress = (dl as? DownloadState.Downloading)?.progressPercent ?: 0
            val indeterminate = dl is DownloadState.Queued || (dl is DownloadState.Downloading && dl.totalBytes <= 0L)
            OutlinedButton(
                onClick = onCancelDownload,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, AccentViolet),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("detail_cancel_button"),
            ) {
                if (indeterminate) {
                    CircularProgressIndicator(
                        color = AccentViolet,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(22.dp),
                    )
                } else {
                    CircularProgressIndicator(
                        progress = { progress / 100f },
                        color = AccentViolet,
                        trackColor = AccentVioletSoft,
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
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    disabledContainerColor = AccentVioletSoft,
                    disabledContentColor = AccentVioletLight,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
            ) {
                CircularProgressIndicator(
                    color = AccentVioletLight,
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
                shape = RoundedCornerShape(16.dp),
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
                Button(
                    onClick = onPlayAll,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentViolet,
                        contentColor = TextPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("detail_play_all_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(26.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_play_all),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            } else {
                Button(
                    onClick = onDownloadOrUpdate,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentViolet,
                        contentColor = TextPrimary,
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
