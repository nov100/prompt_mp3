package com.example.ui.components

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AlbumStatus
import com.example.data.AlbumStorage
import com.example.data.AlbumUiModel
import com.example.data.DownloadState
import com.example.ui.theme.AccentOrange
import com.example.ui.theme.AccentOrangeLight
import com.example.ui.theme.AccentOrangeSoft
import com.example.ui.theme.BorderDark
import com.example.ui.theme.CardDark
import com.example.ui.theme.StatusErrorRed
import com.example.ui.theme.StatusErrorRedBg
import com.example.ui.theme.StatusReadyGreen
import com.example.ui.theme.StatusReadyGreenBg
import com.example.ui.theme.StatusUpdateAmber
import com.example.ui.theme.StatusUpdateAmberBg
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun AlbumCard(
    album: AlbumUiModel,
    showSizeInfo: Boolean,
    isCurrentlyPlaying: Boolean,
    onCardClick: () -> Unit,
    onPrimaryAction: () -> Unit,
    onCancelDownload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val borderStroke = if (isCurrentlyPlaying) {
        BorderStroke(1.5.dp, AccentOrange)
    } else {
        BorderStroke(1.dp, BorderDark.copy(alpha = 0.7f))
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("album_card_${album.id}"),
        shape = RoundedCornerShape(16.dp),
        color = CardDark,
        border = borderStroke,
    ) {
        Column(
            modifier = Modifier
                .clickable(onClick = onCardClick)
                .padding(8.dp),
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                AlbumCover(
                    coverModel = album.effectiveCoverModel,
                    cornerRadius = 16.dp,
                    contentDescription = album.title,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                )

                // ป้าย "ใหม่"
                if (album.isNew && album.status == AlbumStatus.READY_DOWNLOAD) {
                    Surface(
                        color = AccentOrange,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.badge_new),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = album.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (isCurrentlyPlaying) AccentOrangeLight else TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            Text(
                text = album.artist.ifBlank { "ไม่ระบุศิลปิน" },
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            Spacer(modifier = Modifier.height(8.dp))

            // สถานะอัลบั้ม
            AlbumStatusLabel(
                album = album,
                showSizeInfo = showSizeInfo,
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            Spacer(modifier = Modifier.height(8.dp))

            // ปุ่มหลักเต็มความกว้างของการ์ด เปลี่ยนตามสถานะ
            AlbumCardActionButton(
                album = album,
                onPrimaryAction = onPrimaryAction,
                onCancelDownload = onCancelDownload,
            )
        }
    }
}

@Composable
private fun AlbumStatusLabel(
    album: AlbumUiModel,
    showSizeInfo: Boolean,
    modifier: Modifier = Modifier,
) {
    val (label, textColor, bgColor) = when (val dl = album.downloadState) {
        is DownloadState.Queued -> Triple("รอดาวน์โหลด", AccentOrangeLight, AccentOrangeSoft)
        is DownloadState.Downloading -> {
            val pctText = if (dl.totalBytes > 0L) "กำลังโหลด ${dl.progressPercent}%" else "กำลังโหลด…"
            Triple(pctText, AccentOrangeLight, AccentOrangeSoft)
        }
        is DownloadState.Extracting -> Triple("กำลังแตกไฟล์", AccentOrangeLight, AccentOrangeSoft)
        is DownloadState.Failed -> Triple("ดาวน์โหลดล้มเหลว", StatusErrorRed, StatusErrorRedBg)
        is DownloadState.Idle -> when {
            album.hasUpdate -> Triple("มีอัปเดต", StatusUpdateAmber, StatusUpdateAmberBg)
            album.isDownloaded -> {
                val info = if (showSizeInfo) {
                    "${album.tracks.size} เพลง · ${AlbumStorage.formatBytes(album.localSizeBytes)}"
                } else {
                    "พร้อมเล่น"
                }
                Triple(info, StatusReadyGreen, StatusReadyGreenBg)
            }
            else -> Triple("พร้อมดาวน์โหลด", TextSecondary, BorderDark.copy(alpha = 0.65f))
        }
    }

    Box(
        modifier = modifier
            .background(bgColor, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AlbumCardActionButton(
    album: AlbumUiModel,
    onPrimaryAction: () -> Unit,
    onCancelDownload: () -> Unit,
) {
    when (val dl = album.downloadState) {
        is DownloadState.Queued, is DownloadState.Downloading -> {
            val progress = (dl as? DownloadState.Downloading)?.progressPercent ?: 0
            val indeterminate = dl is DownloadState.Queued || (dl is DownloadState.Downloading && dl.totalBytes <= 0L)
            OutlinedButton(
                onClick = onCancelDownload,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, AccentOrange.copy(alpha = 0.7f)),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("cancel_album_${album.id}"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (indeterminate) {
                            CircularProgressIndicator(
                                color = AccentOrange,
                                trackColor = AccentOrangeSoft,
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
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (indeterminate) "ยกเลิก" else "$progress% ยกเลิก",
                        color = TextPrimary,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        is DownloadState.Extracting -> {
            FilledTonalButton(
                onClick = {},
                enabled = false,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    disabledContainerColor = AccentOrangeSoft,
                    disabledContentColor = AccentOrangeLight,
                ),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                CircularProgressIndicator(
                    color = AccentOrangeLight,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "กำลังแตกไฟล์",
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                )
            }
        }

        is DownloadState.Failed -> {
            Column(modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onPrimaryAction,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StatusErrorRedBg,
                        contentColor = StatusErrorRed,
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("retry_album_${album.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_retry),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = dl.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusErrorRed,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }

        is DownloadState.Idle -> when {
            album.hasUpdate -> {
                Button(
                    onClick = onPrimaryAction,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StatusUpdateAmber,
                        contentColor = CardDark,
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("update_album_${album.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdateAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_update),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                    )
                }
            }

            album.isDownloaded -> {
                FilledTonalButton(
                    onClick = onPrimaryAction,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = AccentOrangeSoft,
                        contentColor = AccentOrangeLight,
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("play_album_${album.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_play),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                    )
                }
            }

            else -> {
                Button(
                    onClick = onPrimaryAction,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentOrange,
                        contentColor = androidx.compose.ui.graphics.Color.White,
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("download_album_${album.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_download),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
