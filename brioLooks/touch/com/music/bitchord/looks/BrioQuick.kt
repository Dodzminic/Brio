package com.music.bitchord.looks

import com.music.bitchord.ui.player.PlayerBackHandler
import com.music.bitchord.sharedui.resources.brio_quick
import com.music.bitchord.sharedui.resources.brio_close
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.refined.BrioButton
import com.music.bitchord.desktop.refined.BrioIconButton
import com.music.bitchord.desktop.refined.LocalBrioTokens
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.audio_pipeline
import com.music.bitchord.ui.components.LocalReduceMotion
import com.music.bitchord.ui.player.PlayerPlatform
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.flow.MutableStateFlow

/** Whether the quick controls stand open. */
internal val quick = MutableStateFlow(false)

@Composable
internal fun QuickMark(modifier: Modifier = Modifier) = IconButton({ quick.value = true }, modifier.size(48.dp)) {
    Icon(Icons.Rounded.Tune, stringResource(Res.string.brio_quick), Modifier.size(22.dp), tint = Color.White.copy(alpha = 0.78f))
}

/**
 * The look, the sound and the lyrics, over whichever player is open: the player stays in sight and shows every change
 * itself, so there is no second picture of it. From below on an upright screen, from the side on a wide one.
 */
@Composable
internal fun BoxScope.QuickControls(playback: BrioPlayback, onStudio: () -> Unit) {
    val open by quick.collectAsState()
    val still = LocalReduceMotion.current
    var room by rememberSaveable { mutableStateOf(StudioRoom.PLAYERS) }
    var pipeline by remember { mutableStateOf(false) }
    PlayerBackHandler(open) { quick.value = false }
    BoxWithConstraints(Modifier.matchParentSize()) {
        val upright = maxHeight > maxWidth
        val desk = Desk(beside = false, maxWidth, maxHeight, pictured = false)
        val time = if (still) 0 else 300
        // Beside the panel the player can still be touched to put it away; below it nothing gets through.
        if (open) Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { quick.value = false } })
        AnimatedVisibility(
            open, Modifier.align(if (upright) Alignment.BottomCenter else Alignment.CenterEnd),
            enter = if (upright) slideInVertically(tween(time)) { it } else slideInHorizontally(tween(time)) { it },
            exit = if (upright) slideOutVertically(tween(time)) { it } else slideOutHorizontally(tween(time)) { it },
        ) {
            BrioDress(light = false) {
                val tokens = LocalBrioTokens.current
                val name = stringResource(Res.string.brio_quick)
                val shape = if (upright) RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp) else RoundedCornerShape(topStart = 22.dp, bottomStart = 22.dp)
                Column(
                    (if (upright) Modifier.fillMaxWidth().height(this@BoxWithConstraints.maxHeight * 0.58f) else Modifier.width(minOf(440.dp, this@BoxWithConstraints.maxWidth * 0.52f)).fillMaxHeight())
                        .semantics { paneTitle = name }.clip(shape).background(tokens.ground).border(1.dp, tokens.edge, shape)
                        .pointerInput(Unit) { detectTapGestures { } }
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(if (upright) WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal else WindowInsetsSides.End + WindowInsetsSides.Vertical)),
                ) {
                    if (upright) Box(
                        Modifier.fillMaxWidth().pointerInput(Unit) { var far = 0f; detectVerticalDragGestures({ far = 0f }) { _, by -> far += by; if (far > 48.dp.toPx()) quick.value = false } }.padding(top = 10.dp),
                        Alignment.Center,
                    ) { Box(Modifier.size(38.dp, 4.dp).background(tokens.textDim.copy(alpha = 0.5f), CircleShape)) }
                    Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        BrioIconButton(Icons.Rounded.GraphicEq, stringResource(Res.string.audio_pipeline), { pipeline = true })
                        BrioIconButton(Icons.Rounded.Fullscreen, "Brio Studio", { quick.value = false; onStudio() })
                        BrioIconButton(Icons.Rounded.Close, stringResource(Res.string.brio_close), { quick.value = false })
                    }
                    Rooms(room, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp)) { room = it }
                    Room(desk, room, playback.song.thumbnailUrl, { quick.value = false }) { room = it }
                }
            }
        }
    }
    if (pipeline) PlayerPlatform.host.AudioPipelineDialog(remember { HazeState() }, playback.isPlaying) { pipeline = false }
}
