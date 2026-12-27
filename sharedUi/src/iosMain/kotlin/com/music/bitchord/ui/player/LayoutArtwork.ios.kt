package com.music.bitchord.ui.player

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage

@Composable
internal actual fun LayoutArtwork(artwork: Any?, modifier: Modifier, placeholder: Painter?, trackId: String?) =
    AsyncImage(artwork, null, modifier.background(Color(0xFF292023)), placeholder = placeholder, contentScale = ContentScale.Crop)
