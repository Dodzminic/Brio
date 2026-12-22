package com.music.bitchord.desktop.refined

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.music.bitchord.desktop.DesktopAppearanceSettings
import com.music.bitchord.desktop.DesktopLook

/** The palette in the top bar of a Studio look: every look at hand, and the way to its settings. */
@Composable
internal fun StudioButton(onCustomize: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    val look by DesktopAppearanceSettings.look.collectAsState()
    val fade = LocalAppearanceFade.current
    Box {
        BrioIconButton(Icons.Rounded.Palette, "Appearance", { open = true }, active = open)
        BrioMenu(
            open,
            { open = false },
            listOf(BrioMenuEntry.Header("Appearance")) +
                DesktopLook.entries.map { BrioMenuEntry.Item(it.label, selected = it == look) { fade.choose(it) } } +
                listOf(BrioMenuEntry.Divider, BrioMenuEntry.Item("Customize…", Icons.Rounded.Tune, onClick = onCustomize)),
            alignEnd = true,
        )
    }
}
