package com.music.bitchord.ui.onboarding

import android.app.Activity
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.provider.Settings
import android.view.WindowManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.looks.BrioDeck
import com.music.bitchord.looks.BrioTokens
import com.music.bitchord.looks.WelcomeLayout
import com.music.bitchord.looks.brioDeckMiddle
import com.music.bitchord.looks.brioDeckShape
import com.music.bitchord.looks.brioGrain
import com.music.bitchord.looks.brioLabel
import com.music.bitchord.looks.brioLamp
import com.music.bitchord.looks.brioLetters
import com.music.bitchord.looks.brioSaving
import com.music.bitchord.looks.welcomeLayout
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.ic_google_g
import com.music.bitchord.ui.icons.BitChordIcons
import org.jetbrains.compose.resources.painterResource

internal val Room = Color(BrioTokens.COLOR_ROOM)
internal val Panel = Color(BrioTokens.COLOR_PANEL)
internal val Edge = Color(BrioTokens.COLOR_LINE)
internal val Ink = Color(BrioTokens.COLOR_INK)
internal val InkQuiet = Color(BrioTokens.COLOR_INK_QUIET)
internal val Brass = Color(BrioTokens.COLOR_BRASS)
private val Corner = RoundedCornerShape(BrioTokens.SIZE_CORNER.dp)

/** A phone lying down has room for everything only with less air between. */
private val LocalTight = compositionLocalOf { false }

/** One screen in Brio's room: what it says, and what can be done. */
class WelcomePage(
    /** A page with another key fades in; the same key changes in place. */
    val key: Any,
    /** How near the needle is: 0 on its rest, 1 on the record. */
    val needle: Float,
    val title: String,
    val body: String? = null,
    val note: String? = null,
    val alert: Boolean = false,
    val onBack: (() -> Unit)? = null,
    val actions: @Composable ColumnScope.() -> Unit,
)

/**
 * The room every welcome and account screen stands in. The turntable stays where it is while the words change, and its arm
 * comes nearer with each step. [resting] stops it, for when something else covers the room.
 */
@Composable
fun WelcomeStage(page: WelcomePage, modifier: Modifier = Modifier, resting: Boolean = false) {
    val still = stillWished()
    val focus = remember { FocusRequester() }
    val label = rememberRecordLabel()
    var entered by rememberSaveable { mutableStateOf(false) }
    val lamp = remember { Animatable(if (entered || still) 1f else 0f) }
    LaunchedEffect(Unit) { lamp.animateTo(1f, tween(BrioTokens.TIME_LAMP)); entered = true }
    val needle by animateFloatAsState(page.needle, if (still) snap() else tween(BrioTokens.TIME_NEEDLE, easing = FastOutSlowInEasing), label = "needle")

    BoxWithConstraints(
        modifier.fillMaxSize().background(Room)
            .inFront(page.title, focus, page.key, !resting)
            // Nothing reaches the app underneath, and a tap beside the field puts the keyboard away.
            .pointerInput(Unit) { detectTapGestures { focus.requestFocus() } }
            .drawBehind { brioLamp(lamp.value) },
        AbsoluteAlignment.TopLeft,
    ) {
        val at = remember(maxWidth, maxHeight) { welcomeLayout(maxWidth.value, maxHeight.value, brioDeckShape) }
        BrioDeck(
            { needle }, turning = !still && !resting, label,
            Modifier.absoluteOffset(at.deckX.dp, at.deckY.dp).wrapContentSize(AbsoluteAlignment.TopLeft, unbounded = true).size(at.deckWidth.dp, at.deckHeight.dp).graphicsLayer {
                alpha = lamp.value
                // Each step leans in a little.
                transformOrigin = brioDeckMiddle.let { TransformOrigin(it.x, it.y) }
                scaleX = 1f + 0.035f * needle
                scaleY = scaleX
            },
        )
        // The same light falls on the deck. Under the words, so Google's button stays exactly as Google wants it.
        Box(Modifier.matchParentSize().drawBehind { brioLamp(lamp.value, 0.4f); brioGrain() })
        AnimatedContent(
            page, contentKey = { it.key }, label = "welcomePage",
            transitionSpec = {
                if (still) fadeIn(snap()) togetherWith fadeOut(snap())
                else fadeIn(tween(BrioTokens.TIME_PAGE, 140)) togetherWith fadeOut(tween(160))
            },
            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = ((lamp.value - 0.35f) / 0.65f).coerceIn(0f, 1f) },
        ) { shown -> CompositionLocalProvider(LocalTight provides (at.beside && maxHeight < 480.dp)) { Words(shown, at) } }
    }
}

/**
 * Keeps the Tab key and TalkBack on this screen while it covers the app: the keyboard starts here again with every [step] and
 * does not walk out, and TalkBack says [title] when it appears or changes.
 */
@Composable
internal fun Modifier.inFront(title: String, focus: FocusRequester, step: Any, holds: Boolean): Modifier {
    // This screen makes room for the keyboard itself; Android must not push the window up as well.
    val context = LocalContext.current
    val window = remember(context) { generateSequence(context) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()?.window }
    DisposableEffect(window) {
        val before = window?.attributes?.softInputMode ?: 0
        window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        onDispose { window?.setSoftInputMode(before) }
    }
    LaunchedEffect(step, holds) { if (holds) runCatching { focus.requestFocus() } }
    return semantics { paneTitle = title }.focusRequester(focus)
        .focusProperties { onExit = { if (holds && requestedFocusDirection in WALKING) cancelFocusChange() } }.focusTarget()
}

private val WALKING = setOf(FocusDirection.Next, FocusDirection.Previous, FocusDirection.Up, FocusDirection.Down, FocusDirection.Left, FocusDirection.Right)

/** Movement that only decorates is left out: asked for in Brio, asked for in Android, or to save the battery. */
@Composable
private fun stillWished(): Boolean {
    val reduced by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val resolver = LocalContext.current.contentResolver
    val system = remember(resolver) { Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    return reduced || system || brioSaving()
}

@Composable
internal fun rememberRecordLabel(): Bitmap? {
    val context = LocalContext.current
    return remember(context) { ContextCompat.getDrawable(context, R.drawable.ic_logo)?.let { brioLabel(context, it) } }
}

/** The words and buttons of [page]. They scroll when large letters or the keyboard leave too little room. */
@Composable
private fun Words(page: WelcomePage, at: WelcomeLayout) {
    val letters = brioLetters()
    val gap = if (LocalTight.current) 14.dp else 28.dp
    val large = LocalDensity.current.fontScale >= 1.4f
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.union(WindowInsets.ime))) {
        BoxWithConstraints(if (at.beside) Modifier.fillMaxSize().absolutePadding(left = at.wordsX.dp, right = at.gutter.dp) else Modifier.fillMaxSize()) {
            val room = maxHeight
            Box(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = room), if (at.beside) Alignment.CenterStart else Alignment.BottomStart) {
                val words = @Composable { modifier: Modifier -> Sentences(page, at, letters, modifier) }
                val actions = @Composable { modifier: Modifier -> Column(modifier, Arrangement.spacedBy(if (LocalTight.current) 8.dp else 12.dp), content = page.actions) }
                val column = Modifier.widthIn(max = BrioTokens.SIZE_COLUMN.dp).fillMaxWidth()
                if (at.beside) Column {
                    words(column.padding(vertical = gap)); actions(column.padding(bottom = gap))
                } else Box(
                    // Whatever rises over the deck brings its own dark with it.
                    Modifier.fillMaxWidth().drawBehind {
                        val soft = 72.dp.toPx()
                        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Room), 0f, soft), Offset.Zero, Size(size.width, soft))
                        drawRect(Room, Offset(0f, soft), Size(size.width, (size.height - soft).coerceAtLeast(0f)))
                    }.padding(start = at.gutter.dp, end = at.gutter.dp, top = 72.dp, bottom = if (at.twoColumns) 48.dp else 20.dp),
                ) {
                    if (at.twoColumns && !large) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(48.dp), Alignment.Bottom) {
                        words(Modifier.weight(1.25f)); actions(Modifier.weight(1f))
                    } else Column(Modifier, Arrangement.spacedBy(28.dp)) { words(column); actions(column) }
                }
                // Over the deck, and away with it when the words need its place.
                if (!at.beside) page.onBack?.let { BackKey(it, Modifier.align(Alignment.TopStart).padding(12.dp)) }
            }
        }
        if (at.beside) page.onBack?.let { BackKey(it, Modifier.align(Alignment.TopStart).padding(12.dp)) }
    }
}

@Composable
private fun Sentences(page: WelcomePage, at: WelcomeLayout, letters: FontFamily, modifier: Modifier) = Column(modifier, Arrangement.spacedBy(if (LocalTight.current) 8.dp else 14.dp)) {
    Text(
        page.title, Modifier.semantics { heading() },
        style = TextStyle(Ink, at.title.sp, FontWeight.Medium, fontFamily = letters, letterSpacing = (-0.03).em, lineHeight = 1.08.em),
    )
    page.body?.let { Text(it, style = TextStyle(if (page.alert) Color(BrioTokens.COLOR_ALERT) else Ink.copy(alpha = 0.86f), BrioTokens.TYPE_BODY.sp, fontFamily = letters, lineHeight = 1.45.em)) }
    page.note?.let { Text(it, style = TextStyle(InkQuiet, BrioTokens.TYPE_SMALL.sp, fontFamily = letters, lineHeight = 1.45.em)) }
}

/** The one thing a page is for. */
@Composable
fun MainKey(label: String, onClick: () -> Unit, enabled: Boolean = true) = Key(onClick, Ink, null, enabled) { KeyWords(label, Room) }

@Composable
fun QuietKey(label: String, onClick: () -> Unit) = Key(onClick, Color.Transparent, Edge) { KeyWords(label, Ink) }

/**
 * Google's own button: white with a grey edge, the G in its four colours on white, dark grey words in Roboto. These are
 * Google's rules for it, so none of Brio's colours or letters belong here.
 */
@Composable
fun GoogleKey(label: String, onClick: () -> Unit, modifier: Modifier = Modifier.fillMaxWidth()) = Key(onClick, Color.White, Color(0xFF747775), modifier = modifier) {
    Image(painterResource(Res.drawable.ic_google_g), null, Modifier.size(22.dp))
    Spacer(Modifier.width(12.dp))
    val roboto = remember { FontFamily(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)) }
    KeyWords(label, Color(0xFF1F1F1F), roboto)
}

@Composable
private fun KeyWords(label: String, color: Color, letters: FontFamily = brioLetters()) =
    Text(label, textAlign = TextAlign.Center, style = TextStyle(color, BrioTokens.TYPE_BODY.sp, FontWeight.Medium, fontFamily = letters, lineHeight = 1.25.em))

@Composable
private fun Key(onClick: () -> Unit, fill: Color, edge: Color?, enabled: Boolean = true, modifier: Modifier = Modifier.fillMaxWidth(), content: @Composable () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val travel by animateFloatAsState(if (pressed) 1f else 0f, tween(90), label = "key")
    Row(
        modifier.focusRing(touch).heightIn(min = if (LocalTight.current) 48.dp else BrioTokens.SIZE_CONTROL.dp)
            .graphicsLayer { translationY = travel * 2.dp.toPx(); alpha = if (enabled) 1f - 0.14f * travel else 0.38f }
            .clip(Corner).background(fill).then(if (edge != null) Modifier.border(1.dp, edge, Corner) else Modifier)
            .clickable(touch, null, enabled, role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp),
        Arrangement.Center, Alignment.CenterVertically,
    ) { content() }
}

/** Drawn around it, and only while the keyboard or a remote stands on it. */
@Composable
private fun Modifier.focusRing(touch: MutableInteractionSource, round: Boolean = false): Modifier {
    val focused by touch.collectIsFocusedAsState()
    return drawWithContent {
        drawContent()
        if (focused) {
            val gap = 5.dp.toPx()
            val corner = if (round) size.height else (BrioTokens.SIZE_CORNER + 5).dp.toPx()
            drawRoundRect(Brass, Offset(-gap, -gap), Size(size.width + 2 * gap, size.height + 2 * gap), CornerRadius(corner), style = Stroke(BrioTokens.SIZE_RING.dp.toPx()))
        }
    }
}

@Composable
private fun BackKey(onClick: () -> Unit, modifier: Modifier) {
    val touch = remember { MutableInteractionSource() }
    Box(
        modifier.focusRing(touch, round = true).size(48.dp).clip(CircleShape).background(Room.copy(alpha = 0.72f)).clickable(touch, null, role = Role.Button, onClick = onClick),
        Alignment.Center,
    ) {
        val forward = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
        Icon(BitChordIcons.ChevronRight, stringResource(R.string.onboarding_back), Modifier.size(20.dp).graphicsLayer { scaleX = if (forward) 1f else -1f }, Ink)
    }
}
