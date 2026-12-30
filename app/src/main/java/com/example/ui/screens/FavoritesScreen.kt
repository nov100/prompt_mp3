package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.FavoriteTrack
import com.example.ui.MainUiState
import com.example.ui.components.AlbumCover
import com.example.ui.theme.AccentOrange
import com.example.ui.theme.BgDark
import com.example.ui.theme.BorderDark
import com.example.ui.theme.CardDark
import com.example.ui.theme.CardElevatedDark
import com.example.ui.theme.StatusErrorRed
import com.example.ui.theme.StatusUpdateAmber
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.io.File

@Composable
fun FavoritesScreen(
    uiState: MainUiState,
    currentPlayingFilePath: String?,
    onSearchQueryChange: (String) -> Unit,
    onPlayFavorite: (FavoriteTrack) -> Unit,
    onPlayAll: () -> Unit,
    onShufflePlay: () -> Unit,
    onRemoveFavorite: (FavoriteTrack) -> Unit,
    onClearAllFavorites: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var searchExpanded by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }

    val favorites = uiState.filteredFavorites

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BgDark),
    ) {
        // แถบหัวข้อหน้าเพลงโปรด: ไอคอนหัวใจสีส้ม + "เพลงโปรด" + ค้นหา + เมนูเพิ่มเติม
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 4.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Favorite,
                contentDescription = null,
                tint = AccentOrange,
                modifier = Modifier.size(28.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.screen_favorites),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary,
                modifier = Modifier.weight(1f),
            )

            if (uiState.favoriteTracks.isNotEmpty()) {
                IconButton(
                    onClick = {
                        searchExpanded = !searchExpanded
                        if (!searchExpanded) onSearchQueryChange("")
                    },
                    modifier = Modifier.testTag("favorites_search_button"),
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
                        modifier = Modifier.testTag("favorites_more_menu"),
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
                                    text = stringResource(R.string.action_play_all),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = TextPrimary,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = AccentOrange,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onPlayAll()
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.action_shuffle_play),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = TextPrimary,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Shuffle,
                                    contentDescription = null,
                                    tint = AccentOrange,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onShufflePlay()
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.action_clear_favorites),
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
                                showClearDialog = true
                            },
                        )
                    }
                }
            }
        }

        AnimatedVisibility(visible = searchExpanded && uiState.favoriteTracks.isNotEmpty()) {
            OutlinedTextField(
                value = uiState.favoritesSearchQuery,
                onValueChange = onSearchQueryChange,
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
                    if (uiState.favoritesSearchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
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
                    .testTag("favorites_search_input"),
            )
        }

        when {
            uiState.favoriteTracks.isEmpty() -> {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp)
                        .testTag("empty_favorites_state"),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = AccentOrange.copy(alpha = 0.7f),
                            modifier = Modifier.size(64.dp),
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = stringResource(R.string.empty_favorites_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = TextPrimary,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.empty_favorites_desc),
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            favorites.isEmpty() -> {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                ) {
                    Text(
                        text = "ไม่พบเพลงโปรดที่ตรงกับ \"${uiState.favoritesSearchQuery}\"",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            else -> {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("favorites_list"),
                ) {
                    itemsIndexed(
                        items = favorites,
                        key = { _, fav -> fav.id },
                    ) { index, fav ->
                        val isPlayingThis = fav.isAvailable && currentPlayingFilePath == fav.filePath

                        if (isPlayingThis) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = CardElevatedDark,
                                border = BorderStroke(0.5.dp, BorderDark),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .testTag("favorite_row_$index"),
                            ) {
                                FavoriteRowContent(
                                    fav = fav,
                                    isActive = true,
                                    onClick = { onPlayFavorite(fav) },
                                    onToggleHeart = { onRemoveFavorite(fav) },
                                )
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("favorite_row_$index"),
                            ) {
                                FavoriteRowContent(
                                    fav = fav,
                                    isActive = false,
                                    onClick = { onPlayFavorite(fav) },
                                    onToggleHeart = { onRemoveFavorite(fav) },
                                )
                                if (index < favorites.lastIndex) {
                                    HorizontalDivider(
                                        thickness = 0.5.dp,
                                        color = BorderDark.copy(alpha = 0.55f),
                                        modifier = Modifier.padding(start = 74.dp, end = 8.dp),
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = CardDark,
            title = {
                Text(
                    text = "ยืนยันการล้างเพลงโปรด",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                )
            },
            text = {
                Text(
                    text = "ต้องการลบรายการเพลงโปรดทั้งหมด (${uiState.favoriteTracks.size} เพลง) ใช่หรือไม่? ไฟล์เพลงในเครื่องจะไม่ถูกลบ",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextSecondary,
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearDialog = false },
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
                        showClearDialog = false
                        onClearAllFavorites()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StatusErrorRed,
                        contentColor = BgDark,
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_clear_favorites_button"),
                ) {
                    Text(
                        text = "ล้างทั้งหมด",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            },
        )
    }
}

@Composable
private fun FavoriteRowContent(
    fav: FavoriteTrack,
    isActive: Boolean,
    onClick: () -> Unit,
    onToggleHeart: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .clickable(onClick = onClick)
            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
    ) {
        AlbumCover(
            coverModel = fav.coverPath?.takeIf { fav.isAvailable }?.let { File(it) },
            cornerRadius = 10.dp,
            contentDescription = fav.albumTitle,
            modifier = Modifier.size(52.dp),
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = fav.title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = if (fav.isAvailable) TextPrimary else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (fav.isAvailable) {
                    fav.albumTitle.ifBlank { fav.artist }
                } else {
                    "${fav.albumTitle.ifBlank { fav.artist }} · ไม่มีไฟล์ในเครื่อง"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (fav.isAvailable) TextSecondary else StatusUpdateAmber.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        IconButton(
            onClick = onToggleHeart,
            modifier = Modifier.testTag("favorite_heart_${fav.id}"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Favorite,
                contentDescription = stringResource(R.string.action_remove_favorite),
                tint = AccentOrange,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}
