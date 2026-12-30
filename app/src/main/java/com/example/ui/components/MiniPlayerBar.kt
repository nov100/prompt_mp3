package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.playback.PlaybackUiState
import com.example.ui.theme.AccentViolet
import com.example.ui.theme.BorderDark
import com.example.ui.theme.CardElevatedDark
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.io.File

@Composable
fun MiniPlayerBar(
    playbackState: PlaybackUiState,
    onOpenFullPlayer: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!playbackState.hasActiveTrack) return

    var isSeeking by remember { mutableStateOf(false) }
    var seekFraction by remember { mutableFloatStateOf(0f) }

    val duration = playbackState.durationMs.coerceAtLeast(1L)
    val currentFraction = (playbackState.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    val sliderValue = if (isSeeking) seekFraction else currentFraction

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag("mini_player_bar"),
        shape = RoundedCornerShape(16.dp),
        color = CardElevatedDark,
        border = BorderStroke(1.dp, BorderDark),
        tonalElevation = 4.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenFullPlayer)
                .padding(top = 8.dp, start = 8.dp, end = 8.dp, bottom = 0.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                AlbumCover(
                    coverModel = playbackState.currentCoverPath?.let { File(it) },
                    cornerRadius = 12.dp,
                    contentDescription = playbackState.currentAlbumTitle,
                    modifier = Modifier.size(48.dp),
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = playbackState.currentTrackTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = playbackState.currentArtist.ifBlank { playbackState.currentAlbumTitle },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                IconButton(
                    onClick = onPrevious,
                    modifier = Modifier.testTag("mini_player_previous"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = stringResource(R.string.content_desc_previous),
                        tint = TextPrimary,
                        modifier = Modifier.size(26.dp),
                    )
                }

                FilledIconButton(
                    onClick = onTogglePlayPause,
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = AccentViolet,
                        contentColor = TextPrimary,
                    ),
                    modifier = Modifier.testTag("mini_player_play_pause"),
                ) {
                    Icon(
                        imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.content_desc_play_pause),
                        modifier = Modifier.size(26.dp),
                    )
                }

                IconButton(
                    onClick = onNext,
                    enabled = playbackState.hasNext,
                    modifier = Modifier.testTag("mini_player_next"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = stringResource(R.string.content_desc_next),
                        tint = if (playbackState.hasNext) TextPrimary else TextSecondary.copy(alpha = 0.4f),
                        modifier = Modifier.size(26.dp),
                    )
                }
            }

            // แถบเลื่อนเวลาในแถบเล่นเพลงด้านล่าง
            Slider(
                value = sliderValue,
                onValueChange = { fraction ->
                    isSeeking = true
                    seekFraction = fraction
                },
                onValueChangeFinished = {
                    val targetMs = (seekFraction * duration).toLong()
                    onSeekTo(targetMs)
                    isSeeking = false
                },
                colors = SliderDefaults.colors(
                    thumbColor = AccentViolet,
                    activeTrackColor = AccentViolet,
                    inactiveTrackColor = BorderDark,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp)
                    .padding(horizontal = 4.dp)
                    .testTag("mini_player_slider"),
            )
        }
    }
}
