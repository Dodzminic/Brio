package com.music.bitchord.desktop.refined

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.DesktopAppearanceSettings
import com.music.bitchord.desktop.DesktopTitleBar
import com.music.bitchord.desktop.DesktopWindowMode
import com.music.bitchord.desktop.LocalDesktopHaze
import com.music.bitchord.desktop.PLAYER_BAR_HEIGHT
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

internal class StudioFrameArgs(
    val modifier: Modifier,
    val scene: @Composable () -> Unit,
    val topBar: @Composable (compact: Boolean) -> Unit,
    val sidebar: @Composable () -> Unit,
    val bottomBar: @Composable (compact: Boolean) -> Unit,
    val playerBar: @Composable () -> Unit,
    val trailing: @Composable () -> Unit,
    val overlay: @Composable () -> Unit,
)

/**
 * The window under a Studio look: the same parts in the same places as Refined, on one background
 * that runs from edge to edge. The page lies straight on it; the sidebar is a pane of its own.
 */
@Composable
internal fun StudioFrame(args: StudioFrameArgs, content: @Composable (PaddingValues) -> Unit) {
    val haze = remember { HazeState() }
    val floating by DesktopAppearanceSettings.liquidGlass.collectAsState()
    val panels by DesktopAppearanceSettings.panels.collectAsState()
    val fullScreen by DesktopWindowMode.fullScreen.collectAsState()
    val tokens = LocalBrioTokens.current
    CompositionLocalProvider(LocalDesktopHaze provides haze) {
        Box(args.modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().hazeSource(haze)) { args.scene() }
            Column(Modifier.fillMaxSize()) {
                DesktopTitleBar()
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        val compact = maxWidth < 980.dp
                        val apart = panels && !fullScreen
                        Column(Modifier.fillMaxSize()) {
                            Row(Modifier.fillMaxWidth().weight(1f)) {
                                if (!compact) {
                                    val shape = if (apart) tokens.shapeLarge else RectangleShape
                                    Box((if (apart) Modifier.padding(start = 10.dp, top = 10.dp, bottom = 10.dp) else Modifier).studioPane(shape).clip(shape)) { args.sidebar() }
                                }
                                Column(Modifier.weight(1f).fillMaxHeight()) {
                                    args.topBar(compact)
                                    Row(Modifier.fillMaxWidth().weight(1f)) {
                                        Box(Modifier.weight(1f).fillMaxHeight()) {
                                            Box(Modifier.fillMaxSize().hazeSource(haze)) {
                                                content(PaddingValues(bottom = if (compact) 128.dp else if (floating) PLAYER_BAR_HEIGHT + 32.dp else 16.dp))
                                            }
                                            if (compact) Box(Modifier.align(Alignment.BottomCenter)) { args.bottomBar(true) }
                                            else if (floating) Box(Modifier.align(Alignment.BottomCenter)) { args.playerBar() }
                                        }
                                        args.trailing()
                                    }
                                }
                            }
                            if (!compact && !floating) args.playerBar()
                        }
                    }
                    args.overlay()
                }
            }
        }
    }
}

/** The window's parts, held apart from the frame they stand in. */
internal class FrameParts {
    var sidebarNow by mutableStateOf<@Composable () -> Unit>({})
    var trailingNow by mutableStateOf<@Composable () -> Unit>({})
    var overlayNow by mutableStateOf<@Composable () -> Unit>({})
    var contentNow by mutableStateOf<@Composable (PaddingValues) -> Unit>({})
    val sidebar = movableContentOf { sidebarNow() }
    val trailing = movableContentOf { trailingNow() }
    val overlay = movableContentOf { overlayNow() }
    val content = movableContentOf { padding: PaddingValues -> contentNow(padding) }
}
