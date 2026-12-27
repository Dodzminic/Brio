package com.music.bitchord.data.settings

import kotlinx.coroutines.flow.MutableStateFlow

object AppSettings {
    val autoplay = MutableStateFlow(true)
    val meteredConnection = MutableStateFlow(false)
}
