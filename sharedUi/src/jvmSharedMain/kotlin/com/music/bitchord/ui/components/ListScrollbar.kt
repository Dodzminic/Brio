package com.music.bitchord.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** A visible scroll bar for a list on a desktop; nothing on a phone, where lists scroll by touch. */
@Composable
expect fun ListScrollbar(state: LazyListState, modifier: Modifier = Modifier)
