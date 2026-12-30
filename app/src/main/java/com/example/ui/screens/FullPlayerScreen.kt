package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.playback.PlaybackUiState
import com.example.playback.RepeatModeUi
import com.example.ui.MainViewModel
import com.example.ui.components.AlbumCover
import com.example.ui.components.PlaybackSpeedBottomSheet
import com.example.ui.components.SleepTimerBottomSheet
import com.example.ui.components.formatCountdown
import com.example.ui.theme.AccentOrange
import com.example.ui.theme.AccentOrangeSoft
import com.example.ui.theme.BgDark
import com.example.ui.theme.BorderDark
import com.example.ui.theme.CardDark
import com.example.ui.theme.PillDark
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.io.File
import java.util.Locale

@Composable
fun FullPlayerScreen(
    playbackState: PlaybackUiState,
    isFavorite: Boolean,
    onClose: () -> Unit,
    onOpenAlbum: () -> Unit,
    onOpenQueue: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectSleepMinutes: (Int) -> Unit,
    onSelectSleepEndOfTrack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onClose)

    var isSeeking by remember { mutableStateOf(false) }
    var seekFraction by remember { mutableFloatStateOf(0f) }
    var menuExpanded by remember { mutableStateOf(false) }
    var showSleepSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }

    val duration = playbackState.durationMs.coerceAtLeast(1L)
    val currentFraction = (playbackState.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    val sliderValue = if (isSeeking) seekFraction else currentFraction
    val displayPosMs = if (isSeeking) (seekFraction * duration).toLong() else playbackState.positionMs

    val sleepPillLabel = when {
        playbackState.sleepTimer.isEndOfTrack -> "จบเพลง"
        playbackState.sleepTimer.remainingSeconds > 0 -> formatCountdown(playbackState.sleepTimer.remainingSeconds)
        else -> stringResource(R.string.label_sleep_timer)
    }

    val speedLabel = MainViewModel.formatSpeedLabel(playbackState.playbackSpeed)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF191411),
                        BgDark,
                        BgDark,
                    ),
                ),
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
        ) {
            // แถบด้านบน: ย่อหน้าต่างซ้าย และเมนูเพิ่มเติมขวา
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("full_player_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.content_desc_close_player),
                        tint = TextPrimary,
                        modifier = Modifier.size(34.dp),
                    )
                }

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag("full_player_more_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.content_desc_more),
                            tint = TextPrimary,
                            modifier = Modifier.size(26.dp),
                        )
                    }

                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = CardDark,
                    ) {
                        if (!playbackState.currentAlbumId.isNullOrBlank()) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.action_open_album),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = TextPrimary,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Album,
                                        contentDescription = null,
                                        tint = AccentOrange,
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onOpenAlbum()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.label_queue),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = TextPrimary,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                    contentDescription = null,
                                    tint = AccentOrange,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onOpenQueue()
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.label_sleep_timer),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = TextPrimary,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Timer,
                                    contentDescription = null,
                                    tint = AccentOrange,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                showSleepSheet = true
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "ความเร็วการเล่น ($speedLabel)",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = TextPrimary,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Speed,
                                    contentDescription = null,
                                    tint = AccentOrange,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                showSpeedSheet = true
                            },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // รูปปกใหญ่ตรงกลางมุมโค้ง
            AlbumCover(
                coverModel = playbackState.currentCoverPath?.let { File(it) },
                cornerRadius = 20.dp,
                contentDescription = playbackState.currentAlbumTitle,
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .fillMaxWidth(0.88f)
                    .aspectRatio(1f),
            )

            Spacer(modifier = Modifier.weight(1f, fill = true))
            Spacer(modifier = Modifier.height(28.dp))

            // ชื่อเพลง + อัลบั้ม ด้านซ้าย และปุ่มหัวใจด้านขวา
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = playbackState.currentTrackTitle.ifBlank { "ยังไม่ได้เลือกเพลง" },
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 26.sp,
                            lineHeight = 36.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = playbackState.currentAlbumTitle.ifBlank { playbackState.currentArtist },
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("full_player_favorite_button"),
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = stringResource(R.string.content_desc_favorite),
                        tint = if (isFavorite) AccentOrange else TextSecondary,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // แถบเวลาเล่นเพลงสีส้ม
            Slider(
                value = sliderValue,
                onValueChange = { fraction ->
                    isSeeking = true
                    seekFraction = fraction
                },
                onValueChangeFinished = {
                    onSeekTo((seekFraction * duration).toLong())
                    isSeeking = false
                },
                colors = SliderDefaults.colors(
                    thumbColor = AccentOrange,
                    activeTrackColor = AccentOrange,
                    inactiveTrackColor = BorderDark,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("full_player_slider"),
            )

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
            ) {
                Text(
                    text = formatDuration(displayPosMs),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
                Text(
                    text = formatDuration(playbackState.durationMs),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // ปุ่มควบคุม 5 ปุ่ม: สุ่ม / ก่อนหน้า / เล่น-หยุด (สีส้มใหญ่) / ถัดไป / เล่นซ้ำ
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                IconButton(
                    onClick = onToggleShuffle,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("full_player_shuffle"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = stringResource(R.string.content_desc_shuffle),
                        tint = if (playbackState.shuffleEnabled) AccentOrange else TextPrimary,
                        modifier = Modifier.size(26.dp),
                    )
                }

                IconButton(
                    onClick = onPrevious,
                    modifier = Modifier
                        .size(54.dp)
                        .testTag("full_player_previous"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = stringResource(R.string.content_desc_previous),
                        tint = TextPrimary,
                        modifier = Modifier.size(38.dp),
                    )
                }

                FilledIconButton(
                    onClick = onTogglePlayPause,
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = AccentOrange,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier
                        .size(76.dp)
                        .testTag("full_player_play_pause"),
                ) {
                    Icon(
                        imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.content_desc_play_pause),
                        modifier = Modifier.size(44.dp),
                    )
                }

                IconButton(
                    onClick = onNext,
                    enabled = playbackState.hasNext,
                    modifier = Modifier
                        .size(54.dp)
                        .testTag("full_player_next"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = stringResource(R.string.content_desc_next),
                        tint = if (playbackState.hasNext) TextPrimary else TextSecondary.copy(alpha = 0.4f),
                        modifier = Modifier.size(38.dp),
                    )
                }

                IconButton(
                    onClick = onCycleRepeat,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("full_player_repeat"),
                ) {
                    Icon(
                        imageVector = if (playbackState.repeatMode == RepeatModeUi.ONE) {
                            Icons.Rounded.RepeatOne
                        } else {
                            Icons.Rounded.Repeat
                        },
                        contentDescription = stringResource(R.string.content_desc_repeat),
                        tint = if (playbackState.repeatMode == RepeatModeUi.OFF) TextPrimary else AccentOrange,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            // แถวปุ่มเม็ดแคปซูลด้านล่าง: คิวเพลง / ตั้งเวลาปิด / ความเร็ว
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                PlayerActionPill(
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    label = stringResource(R.string.label_queue),
                    isHighlighted = false,
                    onClick = onOpenQueue,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("full_player_queue_pill"),
                )
                PlayerActionPill(
                    icon = Icons.Rounded.Timer,
                    label = sleepPillLabel,
                    isHighlighted = playbackState.sleepTimer.isActive,
                    onClick = { showSleepSheet = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("full_player_sleep_pill"),
                )
                PlayerActionPill(
                    icon = Icons.Rounded.Speed,
                    label = "ความเร็ว\n$speedLabel",
                    isHighlighted = kotlin.math.abs(playbackState.playbackSpeed - 1.0f) > 0.01f,
                    onClick = { showSpeedSheet = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("full_player_speed_pill"),
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showSleepSheet) {
        SleepTimerBottomSheet(
            sleepTimer = playbackState.sleepTimer,
            onSelectMinutes = onSelectSleepMinutes,
            onSelectEndOfTrack = onSelectSleepEndOfTrack,
            onDismiss = { showSleepSheet = false },
        )
    }

    if (showSpeedSheet) {
        PlaybackSpeedBottomSheet(
            currentSpeed = playbackState.playbackSpeed,
            onSelectSpeed = onSelectSpeed,
            onDismiss = { showSpeedSheet = false },
        )
    }
}

@Composable
private fun PlayerActionPill(
    icon: ImageVector,
    label: String,
    isHighlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = if (isHighlighted) AccentOrangeSoft else PillDark,
        border = BorderStroke(
            width = if (isHighlighted) 1.dp else 0.5.dp,
            color = if (isHighlighted) AccentOrange.copy(alpha = 0.7f) else BorderDark.copy(alpha = 0.55f),
        ),
        modifier = modifier.heightIn(min = 54.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = AccentOrange,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = if (isHighlighted) AccentOrange else TextPrimary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun formatDuration(durationMs: Long): String {
    if (durationMs <= 0L) return "0:00"
    val totalSeconds = durationMs / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}
