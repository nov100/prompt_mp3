package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AlbumUiModel
import com.example.ui.MainUiState
import com.example.ui.components.AlbumCard
import com.example.ui.components.ShimmerAlbumGrid
import com.example.ui.theme.AccentOrange
import com.example.ui.theme.BorderDark
import com.example.ui.theme.CardDark
import com.example.ui.theme.StatusErrorRed
import com.example.ui.theme.StatusErrorRedBg
import com.example.ui.theme.StatusUpdateAmber
import com.example.ui.theme.StatusUpdateAmberBg
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllAlbumsScreen(
    uiState: MainUiState,
    currentPlayingAlbumId: String?,
    onSearchQueryChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onPrimaryAction: (AlbumUiModel) -> Unit,
    onCancelDownload: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pullState = rememberPullToRefreshState()

    Column(modifier = modifier.fillMaxSize()) {
        // แถบหัวข้อ + ปุ่มรีเฟรช
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 8.dp),
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary,
            )

            TextButton(
                onClick = onRefresh,
                enabled = !uiState.isRefreshing,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("refresh_catalog_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    tint = if (uiState.isRefreshing) TextSecondary else AccentOrange,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (uiState.isRefreshing) "กำลังโหลด…" else stringResource(R.string.action_refresh),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (uiState.isRefreshing) TextSecondary else AccentOrange,
                )
            }
        }

        // ช่องค้นหาอัลบั้ม
        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = {
                Text(
                    text = stringResource(R.string.search_hint),
                    style = MaterialTheme.typography.bodyLarge,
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
                if (uiState.searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { onSearchQueryChange("") },
                        modifier = Modifier.testTag("clear_search_button"),
                    ) {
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
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("search_albums_input"),
        )

        // แถบแจ้งเตือนเมื่อไม่มีอินเทอร์เน็ต
        if (uiState.isOffline && uiState.offlineBannerMessage != null) {
            Surface(
                color = StatusUpdateAmberBg,
                border = BorderStroke(1.dp, StatusUpdateAmber.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("offline_banner"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WifiOff,
                        contentDescription = null,
                        tint = StatusUpdateAmber,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = uiState.offlineBannerMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = StatusUpdateAmber,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // แถบข้อผิดพลาดแบบย่อ กรณียังมีแคชแสดงอยู่
        if (uiState.catalogErrorMessage != null && uiState.allAlbums.isNotEmpty()) {
            Surface(
                color = StatusErrorRedBg,
                border = BorderStroke(1.dp, StatusErrorRed.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = StatusErrorRed,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = uiState.catalogErrorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = StatusErrorRed,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = onRefresh,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.action_retry),
                            color = TextPrimary,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
        }

        // เนื้อหาหลักพร้อมท่าดึงหน้าจอลงเพื่อรีเฟรช
        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = onRefresh,
            state = pullState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            when {
                uiState.isInitialLoading -> {
                    ShimmerAlbumGrid()
                }

                uiState.catalogErrorMessage != null && uiState.allAlbums.isEmpty() -> {
                    CatalogErrorState(
                        message = uiState.catalogErrorMessage,
                        isOffline = uiState.isOffline,
                        onRetry = onRefresh,
                    )
                }

                uiState.allAlbums.isEmpty() -> {
                    CatalogErrorState(
                        message = "ยังไม่มีรายการอัลบั้มในไฟล์ catalog.json",
                        isOffline = false,
                        onRetry = onRefresh,
                    )
                }

                uiState.filteredAllAlbums.isEmpty() -> {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = TextSecondary,
                                modifier = Modifier.size(48.dp),
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "ไม่พบอัลบั้มที่ตรงกับ \"${uiState.searchQuery}\"",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "ลองเปลี่ยนคำค้นหาหรือล้างช่องค้นหา",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }

                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = 24.dp,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("all_albums_grid"),
                    ) {
                        items(
                            items = uiState.filteredAllAlbums,
                            key = { it.id },
                        ) { album ->
                            AlbumCard(
                                album = album,
                                showSizeInfo = false,
                                isCurrentlyPlaying = album.id == currentPlayingAlbumId,
                                onCardClick = { onOpenAlbum(album.id) },
                                onPrimaryAction = { onPrimaryAction(album) },
                                onCancelDownload = { onCancelDownload(album.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogErrorState(
    message: String,
    isOffline: Boolean,
    onRetry: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .testTag("catalog_error_state"),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(
                imageVector = if (isOffline) Icons.Rounded.CloudOff else Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = StatusErrorRed,
                modifier = Modifier.size(56.dp),
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "โหลดรายการอัลบั้มไม่สำเร็จ",
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = TextSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = onRetry,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentOrange,
                    contentColor = androidx.compose.ui.graphics.Color.White,
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("catalog_retry_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.action_retry),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}
