package com.music.bitchord.desktop

import androidx.compose.ui.unit.offset
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.shadow
import com.music.bitchord.desktop.refined.LocalBrioTokens
import com.music.bitchord.desktop.refined.brioSurface
import com.music.bitchord.desktop.refined.refinedLook
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.foundation.LocalIndication
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.background
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import com.music.bitchord.ui.components.LocalReduceMotion
import kotlinx.coroutines.launch
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.foundation.border
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.refined.SETTINGS_BAR
import com.music.bitchord.desktop.refined.reachIntoGutter
import com.music.bitchord.ui.components.brioVerticalScroll

// The look every modal card in the app shares.

/** The card fill. */
internal val DesktopCardFill: Color @Composable @ReadOnlyComposable get() = LocalDesktopInk.current.card

/** A block inside a card — a settings group — lifted just off the fill. */
internal val DesktopCardInsetFill: Color @Composable @ReadOnlyComposable get() = LocalDesktopInk.current.ink.copy(alpha = 0x14 / 255f)

/** The hairline that bounds a card, and separates one row from the next. */
internal val DesktopCardEdge: Color @Composable @ReadOnlyComposable get() = LocalDesktopInk.current.ink.copy(alpha = 0x1F / 255f)

/** What a row reads at while the pointer is on it. */
internal val DesktopRowHover: Color @Composable @ReadOnlyComposable get() = LocalDesktopInk.current.ink.copy(alpha = 0x1A / 255f)

/** The scrim a modal card sits on. */
internal val DesktopScrim: Color @Composable @ReadOnlyComposable get() = if (LocalDesktopInk.current.light) LocalDesktopInk.current.ink.copy(alpha = 0.34f) else Color(0x8C000000)

/** Card, hairline and all. */
@Composable
internal fun Modifier.desktopCard(shape: Shape): Modifier =
    clip(shape).background(DesktopCardFill).border(0.5.dp, DesktopCardEdge, shape)

/** A block of rows inside a card. */
@Composable
internal fun Modifier.desktopCardInset(shape: Shape): Modifier =
    clip(shape).background(DesktopCardInsetFill).border(0.5.dp, DesktopCardEdge, shape)

/** The rule between two rows of a card. A page of Settings has none: its rows are spaced, not ruled. */
@Composable
internal fun DesktopCardRule(modifier: Modifier = Modifier) {
    if (LocalDesktopPanelIsPage.current) return
    HorizontalDivider(modifier, thickness = 0.5.dp, color = DesktopCardEdge)
}

/**
 * Whether the panels drawn here are pages of Settings rather than cards over the page. Provided by
 * the Settings host, so the same screen is a card from the player and a page from Settings.
 */
internal val LocalDesktopPanelIsPage = staticCompositionLocalOf { false }

/** False where such a panel is a page of its own, in the sidebar, with nothing to go back to. */
internal val LocalDesktopPanelHasBack = staticCompositionLocalOf { true }

/** The margin either side of a page of Settings: every title, heading and row starts on it. */
internal val DesktopSettingsPageGutter = 28.dp

/**
 * How wide Settings and its pages run: the width the Settings card had, so a page in a wide window
 * reads as a column of rows rather than rows stretched to the window's edges.
 */
internal val DesktopSettingsPageWidth = 840.dp

/** A page of Settings: a column down the middle of the page area, as tall as the area. */
@Composable
internal fun DesktopSettingsPageFrame(
    maxWidth: Dp = DesktopSettingsPageWidth,
    /** A sub-page's way back, drawn beside its title rather than far off in the top bar. */
    onBack: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Row(
            Modifier
                .widthIn(max = maxWidth + if (onBack != null) BACK_SLOT else 0.dp)
                .fillMaxWidth()
                .fillMaxHeight()
                .padding(horizontal = DesktopSettingsPageGutter),
        ) {
            if (onBack != null) {
                DesktopToolbarButton(onClick = onBack, size = 34.dp, modifier = Modifier.padding(top = 12.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, DesktopStrings["back", "Back"], modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(BACK_SLOT - 34.dp))
            }
            Column(Modifier.weight(1f).fillMaxHeight(), content = content)
        }
    }
}

private val BACK_SLOT = 46.dp

/**
 * The part of a panel that scrolls. On a card it stops at [cardMax] so the card stays a card; on a
 * page it takes whatever the page has left below the heading and above the actions, which stay
 * where they are rather than scrolling away with the rows. [fill] gives a page the whole of it even
 * while its rows are few.
 */
@Composable
internal fun ColumnScope.desktopPanelBody(
    cardMax: Dp,
    cardMin: Dp = 0.dp,
    fill: Boolean = false,
    /** How far it reaches into the page's gutter, see [desktopPanelScroll]. */
    reach: Dp = 0.dp,
): Modifier = if (LocalDesktopPanelIsPage.current) {
    // The rows fade out at the foot of the page rather than being sliced off by the actions below.
    Modifier
        .weight(1f, fill = fill)
        .reachIntoGutter(reach)
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val fade = 22.dp.toPx()
            drawRect(
                Brush.verticalGradient(
                    0f to Color.Black,
                    ((size.height - fade) / size.height).coerceIn(0f, 1f) to Color.Black,
                    1f to Color.Transparent,
                ),
                blendMode = BlendMode.DstIn,
            )
        }
} else {
    Modifier.heightIn(min = cardMin, max = cardMax)
}

/** [desktopPanelBody], scrolling. On a page its scrollbar stands in the gutter, not on the rows. */
@Composable
internal fun ColumnScope.desktopPanelScroll(cardMax: Dp, fill: Boolean = false): Modifier =
    desktopPanelBody(cardMax, fill = fill, reach = SETTINGS_BAR).brioVerticalScroll()
        .padding(end = if (LocalDesktopPanelIsPage.current) SETTINGS_BAR else 0.dp)

/**
 * A panel's own side inset: [card] on a card, none on a page, where the page's gutter is the inset
 * and the rows line up under the title.
 */
@Composable
internal fun panelInset(card: Dp): Dp = if (LocalDesktopPanelIsPage.current) 0.dp else card

/**
 * A row's tap. On a page the row does not light up under the pointer — only its switch, slider or
 * chip does; on a card it keeps the usual wash.
 */
@Composable
internal fun Modifier.desktopRowClickable(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    // Every row answers the mouse now, on a page too, with the app's rounded fading highlight.
    if (!refinedLook() || !LocalDesktopPanelIsPage.current) {
        return clickable(interactionSource = interaction, indication = LocalIndication.current, enabled = enabled, onClick = onClick)
    }
    // The highlight reaches a little past the words on both sides, which stay on the page's own line.
    return layout { measurable, constraints ->
        val reach = ROW_REACH.roundToPx()
        val placed = measurable.measure(constraints.offset(horizontal = reach * 2))
        layout(placed.width - reach * 2, placed.height) { placed.place(-reach, 0) }
    }.clickable(interactionSource = interaction, indication = LocalIndication.current, enabled = enabled, onClick = onClick).padding(horizontal = ROW_REACH)
}

private val ROW_REACH = 10.dp

/**
 * The dialog shell: the same card the song menu is drawn on — or, inside Settings, a page of it.
 *
 * [popup] keeps it a card even there, for a prompt a page opens over itself.
 */
@Composable
internal fun DesktopDialogPanel(
    onDismiss: () -> Unit,
    maxWidth: Int,
    popup: Boolean = false,
    /** The X in the corner; off for a panel whose own header already has one. */
    showClose: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!popup && LocalDesktopPanelIsPage.current) {
        DesktopSettingsPageFrame(
            maxWidth = maxOf(maxWidth.dp, DesktopSettingsPageWidth),
            onBack = onDismiss.takeIf { LocalDesktopPanelHasBack.current },
            content = content,
        )
        return
    }
    // Closing plays the arrival backwards, faster, and only then takes the panel away.
    val scope = rememberCoroutineScope()
    val shown = remember { Animatable(1f) }
    val still = LocalReduceMotion.current
    var closing by remember { mutableStateOf(false) }
    val currentDismiss by rememberUpdatedState(onDismiss)
    val close: () -> Unit = {
        if (!closing) {
            closing = true
            scope.launch {
                shown.animateTo(0f, tween(if (still) 90 else 150, easing = PopInEasing))
                currentDismiss()
            }
        }
    }
    val liquidGlass by DesktopAppearanceSettings.liquidGlass.collectAsState()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Box(
        Modifier
            .fillMaxSize()
            // Escape closes it the same animated way; preview, so a text field inside still gets it last.
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                    close()
                    true
                } else {
                    false
                }
            }
            .focusRequester(focus)
            .focusable(),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .desktopFadeIn()
                .graphicsLayer { alpha = shown.value }
                .background(DesktopScrim)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = close,
                ),
        )
        val refined = refinedLook()
        val tokens = LocalBrioTokens.current
        val shape = RoundedCornerShape(if (refined) 16.dp else 20.dp)
        Box(
            Modifier
                .widthIn(max = maxWidth.dp)
                .fillMaxWidth()
                .desktopPopIn()
                .graphicsLayer {
                    alpha = shown.value
                    if (!still) {
                        val scale = 0.96f + 0.04f * shown.value
                        scaleX = scale
                        scaleY = scale
                    }
                }
                .then(
                    if (tokens.material != null) Modifier.brioSurface(shape, 36.dp)
                    else if (liquidGlass) Modifier.desktopLiquidGlass(shape, (if (refined) tokens.panel else Color(0xFF1C1C1F)).copy(alpha = 0.78f))
                    else if (refined) Modifier.shadow(36.dp, shape).clip(shape).background(tokens.panel).border(1.dp, tokens.edge, shape)
                    else Modifier.desktopCard(shape),
                ),
        ) {
            // Behind the content rather than around it, so it swallows clicks on the panel's own
            // background without eating the rows' own.
            Box(
                Modifier
                    .matchParentSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            )
            Column(
                Modifier.padding(bottom = 4.dp),
                verticalArrangement = Arrangement.Top,
            ) {
                // A prompt opened from a page is a card, and so is anything it opens in turn.
                CompositionLocalProvider(LocalDesktopPanelIsPage provides false) {
                    content()
                }
            }
            if (showClose) {
                DesktopToolbarButton(onClick = close, size = 32.dp, modifier = Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 12.dp)) {
                    Icon(
                        Icons.Rounded.Close,
                        DesktopStrings["close", "Close"],
                        tint = DesktopSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
