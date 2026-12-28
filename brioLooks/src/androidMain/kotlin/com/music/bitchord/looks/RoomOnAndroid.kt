package com.music.bitchord.looks

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.core.graphics.applyCanvas
import androidx.core.graphics.createBitmap
import kotlin.random.Random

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

/** Film grain over the room, the same in every frame, so it costs one tiled picture and never flickers. */
fun DrawScope.brioGrain() = drawRect(grain, alpha = BrioTokens.EFFECT_GRAIN / 100f)

private val grain by lazy {
    val edge = 160
    val dots = Random(1923).let { dice -> IntArray(edge * edge) { (dice.nextInt(256) shl 24) or if (dice.nextBoolean()) 0xF1E9DC else 0 } }
    ShaderBrush(ImageShader(Bitmap.createBitmap(dots, edge, edge, Bitmap.Config.ARGB_8888).asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}
