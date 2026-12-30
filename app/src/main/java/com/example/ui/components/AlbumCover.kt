package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.ui.theme.CardElevatedDark

@Composable
fun AlbumCover(
    coverModel: Any?,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    contentDescription: String = stringResource(R.string.content_desc_album_cover),
) {
    val shape = RoundedCornerShape(cornerRadius)
    val defaultPainter = painterResource(R.drawable.ic_default_cover)

    Box(
        modifier = modifier
            .clip(shape)
            .background(CardElevatedDark),
    ) {
        if (coverModel == null) {
            Image(
                painter = defaultPainter,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(coverModel)
                    .crossfade(true)
                    .build(),
                contentDescription = contentDescription,
                placeholder = defaultPainter,
                error = defaultPainter,
                fallback = defaultPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
