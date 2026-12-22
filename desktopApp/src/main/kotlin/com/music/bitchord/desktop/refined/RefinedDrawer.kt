package com.music.bitchord.desktop.refined

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.DesktopSidePanel
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.desktop.SIDE_PANEL_WIDTH
import com.music.bitchord.ui.components.LocalReduceMotion

/** The queue and the lyrics in one drawer beside the page, a tab for each. */
@Composable
internal fun RefinedDrawer(
    open: Boolean,
    /** Held through the exit, so the drawer leaves with what it had in it. */
    shown: DesktopSidePanel?,
    onClose: () -> Unit,
    onSelect: (DesktopSidePanel) -> Unit,
    content: @Composable (DesktopSidePanel) -> Unit,
) {
    val tokens = LocalBrioTokens.current
    val still = LocalReduceMotion.current
    AnimatedVisibility(
        open,
        enter = if (still) fadeIn(brioSpec(BrioMotion.HOVER)) else expandHorizontally(brioSpec(BrioMotion.DRAWER), Alignment.Start) + fadeIn(brioSpec(BrioMotion.DRAWER)),
        exit = if (still) fadeOut(brioSpec(BrioMotion.HOVER)) else shrinkHorizontally(brioSpec(BrioMotion.PAGE), Alignment.Start) + fadeOut(brioSpec(BrioMotion.HOVER)),
    ) {
        val studio = tokens.material != null
        Row(Modifier.width(SIDE_PANEL_WIDTH).fillMaxHeight()) {
            if (!studio) Box(Modifier.width(1.dp).fillMaxHeight().background(tokens.edge))
            Column(
                if (studio) Modifier.padding(end = 10.dp, bottom = 10.dp).fillMaxSize().studioPane(tokens.shapeLarge).clip(tokens.shapeLarge)
                else Modifier.fillMaxSize().background(tokens.panel.copy(alpha = 0.72f)),
            ) {
                Row(Modifier.fillMaxWidth().height(60.dp).padding(start = 14.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    BrioTabs(listOf(DesktopStrings["queue", "Queue"], DesktopStrings["lyrics", "Lyrics"]), if (shown == DesktopSidePanel.LYRICS) 1 else 0, { onSelect(if (it == 1) DesktopSidePanel.LYRICS else DesktopSidePanel.QUEUE) })
                    Spacer(Modifier.weight(1f))
                    BrioIconButton(Icons.Rounded.Close, DesktopStrings["close", "Close"], onClose)
                }
                AnimatedContent(
                    shown ?: DesktopSidePanel.QUEUE,
                    Modifier.fillMaxWidth().weight(1f),
                    transitionSpec = {
                        val from = if (targetState == DesktopSidePanel.LYRICS) 1 else -1
                        (fadeIn(BrioMotion.spec(BrioMotion.TAB, still)) + slideInHorizontally(BrioMotion.spec(BrioMotion.TAB, still)) { if (still) 0 else from * it / 10 }) togetherWith
                            fadeOut(BrioMotion.spec(BrioMotion.MENU_OUT, still))
                    },
                    label = "drawer",
                ) { which ->
                    Box(Modifier.fillMaxSize().then(if (which == DesktopSidePanel.LYRICS) Modifier.inkForLight() else Modifier).padding(start = 16.dp, end = if (which == DesktopSidePanel.LYRICS) 16.dp else 6.dp, bottom = 14.dp)) { content(which) }
                }
            }
        }
    }
}
