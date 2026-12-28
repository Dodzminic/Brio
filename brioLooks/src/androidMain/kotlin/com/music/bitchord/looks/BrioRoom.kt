package com.music.bitchord.looks

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.core.graphics.applyCanvas
import androidx.core.graphics.createBitmap
import com.music.bitchord.desktop.CassetteSkin
import com.music.bitchord.desktop.DesktopAppearanceSettings
import com.music.bitchord.desktop.HardwareLook
import com.music.bitchord.desktop.LocalHardwareLook
import com.music.bitchord.desktop.MachineFinish
import com.music.bitchord.desktop.MachineLook
import com.music.bitchord.desktop.MachineSettings
import com.music.bitchord.desktop.RecordSkin
import com.music.bitchord.desktop.ReelSkin
import com.music.bitchord.desktop.SignatureMachines
import com.music.bitchord.desktop.SignatureRecords
import com.music.bitchord.desktop.SignatureTurntable
import com.music.bitchord.desktop.SignatureTurntableArtwork
import com.music.bitchord.ui.player.PlayerArtworkFrame
import kotlin.random.Random

/** How wide the turntable is against its height. */
val brioDeckShape: Float get() = SignatureTurntable.mechanism.run { width / height }

/** Where the middle of its record is, as parts of its width and height. */
val brioDeckMiddle: Offset get() = SignatureTurntable.run { geometry(1f).center.let { Offset(it.x, it.y * mechanism.width / mechanism.height) } }

/**
 * Brio's own black turntable, as a picture and not as a control: nothing plays here. [arm] is 0 with the arm on its rest and
 * 1 with the needle in the first groove. It is read only while drawing.
 */
@Composable
fun BrioDeck(arm: () -> Float, turning: Boolean, label: Bitmap?, modifier: Modifier = Modifier) {
    val look = remember { HardwareLook(CassetteSkin.SIGNATURE, ReelSkin.SIGNATURE, RecordSkin.SIGNATURE, MachineSettings(MachineLook.SIGNATURE, MachineFinish.BLACK)) }
    val rest = remember { SignatureTurntable.geometry(1f).rest }
    val at by rememberUpdatedState(arm)
    val frame = remember(label, turning) {
        PlayerArtworkFrame(
            trackKey = "brio-room", previousKey = null, nextKey = null, title = "", artist = "", artwork = label, accent = Color(BrioTokens.COLOR_BRASS),
            playing = turning, durationMs = 0, shown = { rest + (0.03f - rest) * at() }, onScrub = null, onFinish = {}, onCancel = {}, reducedMotion = !turning, preview = true,
        )
    }
    // Its pictures load one after another; it comes into the light as one piece. Without them the drawn deck is there at once.
    val machines by SignatureMachines.sets.collectAsState()
    val records by SignatureRecords.sets.collectAsState()
    val failed = SignatureMachines.failed.collectAsState().value || SignatureRecords.failed.collectAsState().value
    val whole = failed || (machines.keys.any { it.first == SignatureTurntable && it.second == MachineFinish.BLACK } && records.isNotEmpty())
    val lit by animateFloatAsState(if (whole) 1f else 0f, if (turning) tween(BrioTokens.TIME_LAMP) else snap(), label = "deck")
    CompositionLocalProvider(LocalHardwareLook provides look) { SignatureTurntableArtwork(frame, modifier.graphicsLayer { alpha = lit }.clearAndSetSemantics { }) }
}

/** The paper label of Brio's own record. */
fun brioLabel(context: Context, logo: Drawable): Bitmap = createBitmap(512, 512).applyCanvas {
    val room = BrioTokens.COLOR_ROOM.toInt()
    drawColor(BrioTokens.COLOR_LABEL.toInt())
    logo.mutate().apply { setTint(room); setBounds(176, 62, 336, 222) }.draw(this)
    val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = room; textAlign = Paint.Align.CENTER; textSize = 34f; typeface = Typeface.createFromAsset(context.assets, "fonts/inter_medium.ttf") }
    drawText("Beyond listening", 256f, 372f, ink)
    drawCircle(256f, 256f, 246f, ink.apply { style = Paint.Style.STROKE; strokeWidth = 2f; alpha = 90 })
}

@Composable
fun brioLetters(): FontFamily {
    val assets = LocalContext.current.assets
    return remember(assets) { FontFamily(Font("fonts/inter_regular.ttf", assets, FontWeight.Normal), Font("fonts/inter_medium.ttf", assets, FontWeight.Medium), Font("fonts/inter_semibold.ttf", assets, FontWeight.SemiBold)) }
}

/** True while Android saves the battery: things that only decorate stand still. */
@Composable
fun brioSaving(): Boolean = DesktopAppearanceSettings.saving.collectAsState().value

/** Film grain over the room, the same in every frame, so it costs one tiled picture and never flickers. */
fun DrawScope.brioGrain() = drawRect(grain, alpha = BrioTokens.EFFECT_GRAIN / 100f)

/** One lamp up on the left; [on] is how far it has come on. */
fun DrawScope.brioLamp(on: Float, strength: Float = 1f) = drawRect(
    Brush.radialGradient(
        listOf(Color(BrioTokens.COLOR_BRASS).copy(alpha = BrioTokens.EFFECT_LAMP / 100f * strength * on), Color.Transparent),
        Offset(size.width * 0.18f, 0f), size.maxDimension * 0.75f,
    ),
)

private val grain by lazy {
    val edge = 160
    val dots = Random(1923).let { dice -> IntArray(edge * edge) { (dice.nextInt(256) shl 24) or if (dice.nextBoolean()) 0xF1E9DC else 0 } }
    ShaderBrush(ImageShader(Bitmap.createBitmap(dots, edge, edge, Bitmap.Config.ARGB_8888).asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}
