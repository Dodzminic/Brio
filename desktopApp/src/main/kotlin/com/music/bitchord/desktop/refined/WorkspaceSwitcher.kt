package com.music.bitchord.desktop.refined

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import bitchord.desktopapp.generated.resources.Res
import bitchord.desktopapp.generated.resources.studio_mark
import bitchord.desktopapp.generated.resources.studio_wordmark
import bitchord.desktopapp.generated.resources.wordmark_metadata
import bitchord.desktopapp.generated.resources.wordmark_reference
import bitchord.desktopapp.generated.resources.wordmark_resolve
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.desktop.workspace.BrioWorkspace
import com.music.bitchord.desktop.workspace.Workspaces
import com.music.bitchord.ui.components.LocalReduceMotion
import org.jetbrains.compose.resources.imageResource
import org.jetbrains.compose.resources.painterResource
import kotlin.math.roundToInt

/** What the header needs to know about workspaces. */
internal class WorkspaceSwitch(
    val current: BrioWorkspace,
    /** Chosen from the list; the one already open goes to its first page, as the logo always did. */
    /** How the listener has arranged them; null shows them all, with nothing to arrange. */
    val spaces: Workspaces? = null,
    val onChoose: (BrioWorkspace) -> Unit,
) {
    val shown: List<BrioWorkspace> get() = spaces?.shown ?: BrioWorkspace.entries
}

// Where things stand in the 900 × 184 wordmark the owner drew: the emblem and "brio", then "studio".
private const val ART_HIGH = 184
private val BRAND = 0 to 504
private val STUDIO = 526 to 900
private const val GAP = 22f / ART_HIGH
private const val BRAND_WIDE = 504f / ART_HIGH

/** The widest wordmark for each unit of its height, so all of them are drawn at one size and none is squeezed. */
private const val WIDEST = BRAND_WIDE + GAP + 3000f / 1011f
private val TALLEST = 30.dp
private val SMALLEST = 23.dp

/** How tall every wordmark is drawn in [room]; null where the longest will not go on one line. */
internal fun wordmarkHeight(room: Dp): Dp? = (room / WIDEST).takeIf { it >= SMALLEST }?.coerceAtMost(TALLEST)

@Composable
private fun Letters(workspace: BrioWorkspace, height: Dp, ink: Color) {
    when (workspace) {
        BrioWorkspace.BRIO -> Spacer(Modifier.height(height))
        BrioWorkspace.STUDIO -> ArtPiece(STUDIO, height, ink)
        BrioWorkspace.METADATA -> Image(painterResource(Res.drawable.wordmark_metadata), null, Modifier.size(height * (3000f / 1011f), height), colorFilter = ColorFilter.tint(ink))
        BrioWorkspace.RESOLVE -> Image(painterResource(Res.drawable.wordmark_resolve), null, Modifier.size(height * (2250f / 1011f), height), colorFilter = ColorFilter.tint(ink))
        BrioWorkspace.REFERENCE -> Image(painterResource(Res.drawable.wordmark_reference), null, Modifier.size(height * (2830f / 1011f), height), colorFilter = ColorFilter.tint(ink))
    }
}

/** A part of the original artwork, in the look's own ink. */
@Composable
private fun ArtPiece(part: Pair<Int, Int>, height: Dp, ink: Color) {
    val art = imageResource(Res.drawable.studio_wordmark)
    val wide = part.second - part.first
    Canvas(Modifier.size(height * (wide / ART_HIGH.toFloat()), height)) {
        // Until it has loaded the picture is a single point.
        if (art.width < part.second) return@Canvas
        drawImage(
            art, IntOffset(part.first, 0), IntSize(wide, art.height), IntOffset.Zero, IntSize(size.width.roundToInt(), size.height.roundToInt()),
            colorFilter = ColorFilter.tint(ink), filterQuality = FilterQuality.Medium,
        )
    }
}

/** The emblem and "brio" stay where they are; only the light word after them changes. */
@Composable
internal fun BrioWordmark(workspace: BrioWorkspace, room: Dp, ink: Color) {
    val height = wordmarkHeight(room)
    val fade = brioSpec<Float>(BrioMotion.WORDMARK)
    val slide = brioSpec<IntOffset>(BrioMotion.WORDMARK)
    val resize = brioSpec<IntSize>(BrioMotion.WORDMARK)
    val word: @Composable (Dp, Boolean) -> Unit = { tall, spaced ->
        AnimatedContent(
            workspace,
            transitionSpec = { fadeIn(fade) + slideInHorizontally(slide) { -it / 14 } togetherWith fadeOut(brioFade(fade)) using SizeTransform(clip = false) { _, _ -> resize } },
            contentAlignment = Alignment.CenterStart,
            label = "wordmark",
        ) { shown -> Row { if (spaced && shown != BrioWorkspace.BRIO) Spacer(Modifier.width(tall * GAP)); Letters(shown, tall, ink) } }
    }
    if (height != null) Row(verticalAlignment = Alignment.CenterVertically) {
        ArtPiece(BRAND, height, ink)
        word(height, true)
    } else Row(verticalAlignment = Alignment.CenterVertically) {
        // A narrow sidebar: the same three pieces, with the light word under "brio".
        Image(painterResource(Res.drawable.studio_mark), null, Modifier.size(32.dp), colorFilter = ColorFilter.tint(ink))
        Spacer(Modifier.width(7.dp))
        if (workspace == BrioWorkspace.BRIO) ArtPiece(192 to 504, 26.dp, ink)
        else Column {
            ArtPiece(192 to 504, 19.dp, ink)
            Box(Modifier.padding(start = 1.dp).graphicsLayer { translationY = -3.dp.toPx() }) { word(18.dp, false) }
        }
    }
}

/** Goes out in half the time the new one comes in, so the two words are never read together. */
private fun brioFade(spec: androidx.compose.animation.core.FiniteAnimationSpec<Float>) =
    if (spec is androidx.compose.animation.core.TweenSpec) androidx.compose.animation.core.tween(BrioMotion.WORDMARK / 2, easing = BrioMotion.Move) else spec

/**
 * Brio's logo at the head of the window, which is also the way from one workspace to another.
 * [room] is the width it may take; null draws the emblem alone.
 */
@Composable
internal fun WorkspaceSwitcher(switch: WorkspaceSwitch, room: Dp?, modifier: Modifier = Modifier, emblem: Dp = 34.dp) {
    val tokens = LocalBrioTokens.current
    var open by remember { mutableStateOf(false) }
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val lit by animateFloatAsState(if (hovered || open) 1f else 0f, brioSpec(BrioMotion.HOVER), label = "logoLit")
    val turn by animateFloatAsState(if (open) 180f else 0f, BrioMotion.settle(LocalReduceMotion.current), label = "logoChevron")
    val shape = RoundedCornerShape(9.dp)
    val said = DesktopStrings["ws_switch", "Switch workspace"]
    Box(modifier) {
        BrioTooltip(if (room == null && !open) switch.current.label else "") {
            Row(
                Modifier
                    .hoverable(source)
                    .brioClick(shape, pressScale = 0.985f) { open = true }
                    .semantics { contentDescription = "$said: ${switch.current.label}"; role = androidx.compose.ui.semantics.Role.DropdownList; stateDescription = switch.current.label }
                    .padding(horizontal = if (room == null) 3.dp else INSET, vertical = if (room == null) 3.dp else 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (room == null) Image(painterResource(Res.drawable.studio_mark), null, Modifier.size(emblem), colorFilter = ColorFilter.tint(tokens.text))
                else {
                    BrioWordmark(switch.current, room - INSET * 2 - CHEVRON - 2.dp, tokens.text)
                    Spacer(Modifier.width(2.dp))
                    Icon(Icons.Rounded.ExpandMore, null, Modifier.size(CHEVRON).graphicsLayer { alpha = 0.55f + 0.45f * lit; rotationZ = turn }, tint = tokens.textSoft)
                }
            }
        }
        WorkspaceMenu(open, switch) { open = false }
    }
}

private val INSET = 6.dp
private val CHEVRON = 16.dp
