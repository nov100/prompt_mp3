package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.playback.PlaybackUiState
import com.example.playback.QueueEntry
import com.example.ui.components.AlbumCover
import com.example.ui.theme.AccentOrange
import com.example.ui.theme.BgDark
import com.example.ui.theme.BorderDark
import com.example.ui.theme.CardDark
import com.example.ui.theme.CardElevatedDark
import com.example.ui.theme.StatusErrorRed
import com.example.ui.theme.StatusErrorRedBg
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueScreen(
    playbackState: PlaybackUiState,
    onBack: () -> Unit,
    onPlayQueueItem: (Int) -> Unit,
    onMoveQueueItem: (fromIndex: Int, toIndex: Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onClearUpcoming: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    var menuExpanded by remember { mutableStateOf(false) }
    var upcomingList by remember { mutableStateOf(playbackState.upcomingQueue) }
    var draggedId by remember { mutableStateOf<Long?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var dragOriginalQueueIndex by remember { mutableIntStateOf(-1) }
    var dragCurrentListIndex by remember { mutableIntStateOf(-1) }
    var measuredItemHeightPx by remember { mutableFloatStateOf(0f) }

    val density = LocalDensity.current
    val spacingPx = with(density) { 8.dp.toPx() }
    val fallbackItemHeightPx = with(density) { 68.dp.toPx() }

    // ซิงก์รายการเมื่อไม่ได้ลากอยู่
    LaunchedEffect(playbackState.upcomingQueue, draggedId) {
        if (draggedId == null) {
            upcomingList = playbackState.upcomingQueue
        }
    }

    val currentEntry = playbackState.currentQueueEntry

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BgDark),
    ) {
        // แถบหัวข้อคิวเพลง
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("queue_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.content_desc_back),
                    tint = TextPrimary,
                )
            }

            Text(
                text = stringResource(R.string.screen_queue),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = TextPrimary,
                modifier = Modifier.weight(1f),
            )

            if (upcomingList.isNotEmpty()) {
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag("queue_more_menu"),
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
                                    text = stringResource(R.string.action_clear_queue),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = StatusErrorRed,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteSweep,
                                    contentDescription = null,
                                    tint = StatusErrorRed,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onClearUpcoming()
                            },
                            modifier = Modifier.testTag("queue_clear_upcoming_button"),
                        )
                    }
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxSize()
                .testTag("queue_list"),
        ) {
            // ส่วน "กำลังเล่น"
            if (currentEntry != null) {
                item(key = "now_playing_card") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CardElevatedDark,
                        border = BorderStroke(0.5.dp, BorderDark),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = stringResource(R.string.section_now_playing),
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = TextSecondary,
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                AlbumCover(
                                    coverModel = currentEntry.track.coverPath?.let { File(it) },
                                    cornerRadius = 10.dp,
                                    contentDescription = currentEntry.track.albumTitle,
                                    modifier = Modifier.size(52.dp),
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = currentEntry.track.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = currentEntry.track.albumTitle.ifBlank { currentEntry.track.artist },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = "กำลังเล่น",
                                    tint = AccentOrange,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }
                    }
                }
            }

            // หัวข้อ "ถัดไป"
            item(key = "up_next_header") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.section_up_next),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                    if (upcomingList.isNotEmpty()) {
                        Text(
                            text = "ลากที่ขีดด้านขวาเพื่อเรียงคิว",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                }
            }

            if (upcomingList.isEmpty()) {
                item(key = "empty_queue_state") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CardDark,
                        border = BorderStroke(0.5.dp, BorderDark),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(28.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = AccentOrange,
                                modifier = Modifier.size(40.dp),
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.empty_queue_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.empty_queue_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(
                    items = upcomingList,
                    key = { _, entry -> entry.queueId },
                ) { index, entry ->
                    val isDragging = draggedId == entry.queueId

                    QueueTrackRow(
                        orderNumber = index + 1,
                        entry = entry,
                        isDragging = isDragging,
                        dragTranslationY = if (isDragging) dragOffsetY else 0f,
                        onMeasuredHeight = { heightPx ->
                            if (heightPx > 0 && measuredItemHeightPx == 0f) {
                                measuredItemHeightPx = heightPx.toFloat()
                            }
                        },
                        onPlay = { onPlayQueueItem(entry.queueIndex) },
                        onRemove = { onRemoveQueueItem(entry.queueIndex) },
                        onDragStart = {
                            val startIdx = upcomingList.indexOfFirst { it.queueId == entry.queueId }
                            if (startIdx >= 0) {
                                draggedId = entry.queueId
                                dragOriginalQueueIndex = entry.queueIndex
                                dragCurrentListIndex = startIdx
                                dragOffsetY = 0f
                            }
                        },
                        onDragDelta = { deltaY ->
                            if (draggedId != entry.queueId) return@QueueTrackRow
                            val stepHeight = (if (measuredItemHeightPx > 0f) measuredItemHeightPx else fallbackItemHeightPx) + spacingPx
                            dragOffsetY += deltaY
                            val currentIdx = dragCurrentListIndex
                            if (dragOffsetY > stepHeight * 0.55f && currentIdx < upcomingList.lastIndex) {
                                val mutable = upcomingList.toMutableList()
                                val item = mutable.removeAt(currentIdx)
                                mutable.add(currentIdx + 1, item)
                                upcomingList = mutable
                                dragCurrentListIndex = currentIdx + 1
                                dragOffsetY -= stepHeight
                            } else if (dragOffsetY < -stepHeight * 0.55f && currentIdx > 0) {
                                val mutable = upcomingList.toMutableList()
                                val item = mutable.removeAt(currentIdx)
                                mutable.add(currentIdx - 1, item)
                                upcomingList = mutable
                                dragCurrentListIndex = currentIdx - 1
                                dragOffsetY += stepHeight
                            }
                        },
                        onDragEnd = {
                            val targetEntry = upcomingList.getOrNull(dragCurrentListIndex)
                            val fromQueueIdx = dragOriginalQueueIndex
                            val baseOffset = (playbackState.currentTrackIndex + 1)
                            val toQueueIdx = if (dragCurrentListIndex >= 0) {
                                baseOffset + dragCurrentListIndex
                            } else {
                                -1
                            }
                            if (targetEntry != null && fromQueueIdx >= 0 && toQueueIdx >= 0 && fromQueueIdx != toQueueIdx) {
                                onMoveQueueItem(fromQueueIdx, toQueueIdx)
                            }
                            draggedId = null
                            dragOffsetY = 0f
                            dragOriginalQueueIndex = -1
                            dragCurrentListIndex = -1
                        },
                    )
                }
            }

            item(key = "queue_bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QueueTrackRow(
    orderNumber: Int,
    entry: QueueEntry,
    isDragging: Boolean,
    dragTranslationY: Float,
    onMeasuredHeight: (Int) -> Unit,
    onPlay: () -> Unit,
    onRemove: () -> Unit,
    onDragStart: () -> Unit,
    onDragDelta: (Float) -> Unit,
    onDragEnd: () -> Unit,
) {
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) {
                onRemove()
                true
            } else {
                false
            }
        },
    )

    val rowModifier = Modifier
        .fillMaxWidth()
        .zIndex(if (isDragging) 10f else 0f)
        .onSizeChanged { onMeasuredHeight(it.height) }
        .graphicsLayer {
            translationY = dragTranslationY
            scaleX = if (isDragging) 1.02f else 1f
            scaleY = if (isDragging) 1.02f else 1f
            shadowElevation = if (isDragging) 16f else 0f
        }

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = !isDragging,
        backgroundContent = {
            val bgColor by animateColorAsState(
                targetValue = if (dismissState.targetValue == SwipeToDismissBoxValue.EndToStart) {
                    StatusErrorRedBg
                } else {
                    Color.Transparent
                },
                label = "swipe_bg",
            )
            Box(
                contentAlignment = Alignment.CenterEnd,
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgColor, RoundedCornerShape(14.dp))
                    .padding(horizontal = 20.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.content_desc_remove_from_queue),
                    tint = StatusErrorRed,
                    modifier = Modifier.size(24.dp),
                )
            }
        },
        modifier = rowModifier,
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (isDragging) CardElevatedDark else CardDark,
            border = BorderStroke(
                width = if (isDragging) 1.dp else 0.5.dp,
                color = if (isDragging) AccentOrange.copy(alpha = 0.8f) else BorderDark.copy(alpha = 0.7f),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("queue_item_${orderNumber - 1}"),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .clickable(onClick = onPlay)
                    .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            ) {
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier.width(30.dp),
                ) {
                    Text(
                        text = "$orderNumber",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal),
                        color = TextSecondary,
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.track.title,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = entry.track.albumTitle.ifBlank { entry.track.artist },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // ด้ามจับสำหรับลากเรียงลำดับคิว
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .pointerInput(entry.queueId) {
                            detectVerticalDragGestures(
                                onDragStart = { onDragStart() },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    onDragDelta(dragAmount)
                                },
                                onDragEnd = { onDragEnd() },
                                onDragCancel = { onDragEnd() },
                            )
                        }
                        .testTag("queue_drag_handle_${orderNumber - 1}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Menu,
                        contentDescription = stringResource(R.string.content_desc_drag_handle),
                        tint = if (isDragging) AccentOrange else TextPrimary.copy(alpha = 0.8f),
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}
