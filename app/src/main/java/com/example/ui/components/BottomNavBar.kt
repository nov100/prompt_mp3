package com.example.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.MainTab
import com.example.ui.theme.AccentVioletLight
import com.example.ui.theme.AccentVioletSoft
import com.example.ui.theme.CardDark
import com.example.ui.theme.TextSecondary

@Composable
fun BottomNavBar(
    selectedTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    NavigationBar(
        containerColor = CardDark,
        tonalElevation = 0.dp,
        modifier = modifier,
    ) {
        NavigationBarItem(
            selected = selectedTab == MainTab.ALL,
            onClick = { onSelectTab(MainTab.ALL) },
            icon = {
                Icon(
                    imageVector = if (selectedTab == MainTab.ALL) Icons.Rounded.Album else Icons.Outlined.Album,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                )
            },
            label = {
                Text(
                    text = stringResource(R.string.tab_all_albums),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = AccentVioletLight,
                selectedTextColor = AccentVioletLight,
                indicatorColor = AccentVioletSoft,
                unselectedIconColor = TextSecondary,
                unselectedTextColor = TextSecondary,
            ),
            modifier = Modifier.testTag("tab_all_albums"),
        )

        NavigationBarItem(
            selected = selectedTab == MainTab.LOCAL,
            onClick = { onSelectTab(MainTab.LOCAL) },
            icon = {
                Icon(
                    imageVector = if (selectedTab == MainTab.LOCAL) Icons.Rounded.LibraryMusic else Icons.Outlined.LibraryMusic,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                )
            },
            label = {
                Text(
                    text = stringResource(R.string.tab_local_albums),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = AccentVioletLight,
                selectedTextColor = AccentVioletLight,
                indicatorColor = AccentVioletSoft,
                unselectedIconColor = TextSecondary,
                unselectedTextColor = TextSecondary,
            ),
            modifier = Modifier.testTag("tab_local_albums"),
        )
    }
}
