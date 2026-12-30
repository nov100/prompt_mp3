package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TimerOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.playback.SleepTimerState
import com.example.ui.MainViewModel
import com.example.ui.theme.AccentOrange
import com.example.ui.theme.AccentOrangeSoft
import com.example.ui.theme.BorderDark
import com.example.ui.theme.CardDark
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepTimerBottomSheet(
    sleepTimer: SleepTimerState,
    onSelectMinutes: (Int) -> Unit,
    onSelectEndOfTrack: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val minuteOptions = listOf(10, 15, 30, 45, 60)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CardDark,
        contentColor = TextPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Timer,
                    contentDescription = null,
                    tint = AccentOrange,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.label_sleep_timer),
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                )
            }

            if (sleepTimer.isActive) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (sleepTimer.isEndOfTrack) {
                        "กำลังตั้งค่า: หยุดเมื่อจบเพลงนี้"
                    } else {
                        "เหลือเวลาอีก ${formatCountdown(sleepTimer.remainingSeconds)}"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = AccentOrange,
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = BorderDark.copy(alpha = 0.6f))
            Spacer(modifier = Modifier.height(8.dp))

            SleepTimerOptionRow(
                label = stringResource(R.string.sleep_timer_off),
                isSelected = !sleepTimer.isActive,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.TimerOff,
                        contentDescription = null,
                        tint = if (!sleepTimer.isActive) AccentOrange else TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                },
                onClick = {
                    onSelectMinutes(0)
                    onDismiss()
                },
                modifier = Modifier.testTag("sleep_timer_off"),
            )

            minuteOptions.forEach { minutes ->
                SleepTimerOptionRow(
                    label = "$minutes นาที",
                    isSelected = false,
                    onClick = {
                        onSelectMinutes(minutes)
                        onDismiss()
                    },
                    modifier = Modifier.testTag("sleep_timer_${minutes}m"),
                )
            }

            SleepTimerOptionRow(
                label = stringResource(R.string.sleep_timer_end_of_track),
                isSelected = sleepTimer.isEndOfTrack,
                onClick = {
                    onSelectEndOfTrack()
                    onDismiss()
                },
                modifier = Modifier.testTag("sleep_timer_end_of_track"),
            )
        }
    }
}

@Composable
private fun SleepTimerOptionRow(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) AccentOrangeSoft else CardDark,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            if (leadingIcon != null) {
                leadingIcon()
                Spacer(modifier = Modifier.width(12.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                ),
                color = if (isSelected) AccentOrange else TextPrimary,
                modifier = Modifier.weight(1f),
            )
            if (isSelected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = AccentOrange,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackSpeedBottomSheet(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val speedOptions = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CardDark,
        contentColor = TextPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Speed,
                    contentDescription = null,
                    tint = AccentOrange,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "ความเร็วการเล่น",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = BorderDark.copy(alpha = 0.6f))
            Spacer(modifier = Modifier.height(8.dp))

            speedOptions.forEach { speed ->
                val isSelected = kotlin.math.abs(currentSpeed - speed) < 0.01f
                val label = buildString {
                    append(MainViewModel.formatSpeedLabel(speed))
                    if (speed == 1.0f) append(" (ปกติ)")
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) AccentOrangeSoft else CardDark,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp)
                        .testTag("speed_option_${speed}"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .clickable {
                                onSelectSpeed(speed)
                                onDismiss()
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            ),
                            color = if (isSelected) AccentOrange else TextPrimary,
                        )
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = AccentOrange,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TrackOverflowMenu(
    expanded: Boolean,
    isFavorite: Boolean,
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        containerColor = CardDark,
    ) {
        DropdownMenuItem(
            text = {
                Text(
                    text = stringResource(R.string.action_play_next),
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextPrimary,
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.PlaylistPlay,
                    contentDescription = null,
                    tint = AccentOrange,
                )
            },
            onClick = {
                onDismiss()
                onPlayNext()
            },
        )
        DropdownMenuItem(
            text = {
                Text(
                    text = stringResource(R.string.action_add_to_queue),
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
                onDismiss()
                onAddToQueue()
            },
        )
        DropdownMenuItem(
            text = {
                Text(
                    text = stringResource(
                        if (isFavorite) R.string.action_remove_favorite else R.string.action_add_favorite
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextPrimary,
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = null,
                    tint = AccentOrange,
                )
            },
            onClick = {
                onDismiss()
                onToggleFavorite()
            },
        )
    }
}

fun formatCountdown(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val minutes = safe / 60
    val seconds = safe % 60
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}
