package com.example.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.MainTab
import com.example.ui.theme.AccentOrange
import com.example.ui.theme.BorderDark
import com.example.ui.theme.NavBarDark
import com.example.ui.theme.TextSecondary

@Composable
fun BottomNavBar(
    selectedTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val itemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = AccentOrange,
        selectedTextColor = AccentOrange,
        indicatorColor = Color.Transparent,
        unselectedIconColor = TextSecondary,
        unselectedTextColor = TextSecondary,
    )

    Surface(
        color = NavBarDark,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(thickness = 0.5.dp, color = BorderDark.copy(alpha = 0.7f))
            NavigationBar(
                containerColor = NavBarDark,
                tonalElevation = 0.dp,
            ) {
                NavigationBarItem(
                    selected = selectedTab == MainTab.ALL,
                    onClick = { onSelectTab(MainTab.ALL) },
                    icon = {
                        Icon(
                            imageVector = if (selectedTab == MainTab.ALL) Icons.Rounded.Album else Icons.Outlined.Album,
                            contentDescription = null,
                            modifier = Modifier.size(26.dp),
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.tab_all_albums),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (selectedTab == MainTab.ALL) FontWeight.SemiBold else FontWeight.Normal,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    colors = itemColors,
                    modifier = Modifier.testTag("tab_all_albums"),
                )

                NavigationBarItem(
                    selected = selectedTab == MainTab.LOCAL,
                    onClick = { onSelectTab(MainTab.LOCAL) },
                    icon = {
                        Icon(
                            imageVector = if (selectedTab == MainTab.LOCAL) Icons.Rounded.LibraryMusic else Icons.Outlined.LibraryMusic,
                            contentDescription = null,
                            modifier = Modifier.size(26.dp),
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.tab_local_albums),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (selectedTab == MainTab.LOCAL) FontWeight.SemiBold else FontWeight.Normal,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    colors = itemColors,
                    modifier = Modifier.testTag("tab_local_albums"),
                )

                NavigationBarItem(
                    selected = selectedTab == MainTab.FAVORITES,
                    onClick = { onSelectTab(MainTab.FAVORITES) },
                    icon = {
                        Icon(
                            imageVector = if (selectedTab == MainTab.FAVORITES) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = null,
                            modifier = Modifier.size(26.dp),
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.tab_favorites),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (selectedTab == MainTab.FAVORITES) FontWeight.SemiBold else FontWeight.Normal,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    colors = itemColors,
                    modifier = Modifier.testTag("tab_favorites"),
                )
            }
        }
    }
}
