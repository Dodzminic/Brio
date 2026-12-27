package com.music.bitchord.lab

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricWord
import kotlin.math.sin

/** Made-up songs with made-up words and drawn covers. There is no sound behind them. */
internal class LabSong(val title: String, val artist: String, val album: String, val sky: Int, val sun: Int, val sea: Int, words: List<String>) {
    val durationMs = 150_000L
    val lines: List<LyricLine> = buildList {
        var at = 5_000L
        while (at < durationMs - 14_000) for (line in words) {
            if (at > durationMs - 8_000) break
            var t = at
            val sung = line.split(" ").map { word -> val length = 260L + 70 * word.length; LyricWord(t, t + length - 30, word).also { t += length } }
            add(LyricLine(at, line, sung, sungUntilMs = t))
            at = t + 900
        }
    }
    val cover: Bitmap by lazy {
        val n = 640
        Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888).also { sheet ->
            val canvas = Canvas(sheet); val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.shader = LinearGradient(0f, 0f, n * 1f, n * 1f, sky, sea, Shader.TileMode.CLAMP); canvas.drawPaint(paint); paint.shader = null
            paint.color = sun; canvas.drawCircle(n * 0.52f, n * 0.44f, n * 0.29f, paint)
            for (k in 0..2) {
                val wave = Path().apply { moveTo(0f, n * 1f); for (x in 0..n step 8) lineTo(x * 1f, n * (0.58f + 0.12f * k) + sin(x / 95f + k * 1.7f) * n * 0.028f); lineTo(n * 1f, n * 1f); close() }
                paint.color = (sea and 0xFFFFFF) or ((120 + 40 * k) shl 24); canvas.drawPath(wave, paint)
            }
        }
    }
}

private fun c(rgb: Long) = (0xFF000000 or rgb).toInt()

internal val labSongs = listOf(
    LabSong("Paper Boats", "Test Tone", "Brio test songs", c(0xDFA060), c(0xF8E0B0), c(0x5A2438), listOf("Paper boats on silver rain", "Hold the light a little longer", "Every window hums your name", "And the fire dances slowly under heaven", "Oh stay", "Carry me over the harbor wall", "Until the morning star")),
    LabSong("Many Tongues", "Test Tone", "Brio test songs", c(0x3C7A78), c(0xD8F0DC), c(0x12323A), listOf("銀の雨に紙の舟", "もう少し灯りを抱いて", "Fenêtre ouverte sur la mer", "Дождь стучит по крыше", "은빛 비가 내려요", "Ánh đèn trên bến vắng", "نور على الماء")),
    LabSong("Harbor Wall", "Second Tone", "Quiet Tests", c(0x4A5A86), c(0xF0D8C8), c(0x1C2038), listOf("Slow is the water tonight", "Lamps on the harbor wall", "Nobody counts the hours", "Nobody counts at all")),
    LabSong("Under Heaven", "Second Tone", "Quiet Tests", c(0x8A3A3A), c(0xF4C8A0), c(0x2A1018), listOf("Iron bells and candle smoke", "Under heaven under stone", "Every shadow knows the way", "Every shadow walks alone")),
    LabSong("Morning Star", "Third Tone", "Loud Tests", c(0x6A8A4A), c(0xF6F0C0), c(0x1E3020), listOf("Jump now", "Turn it up", "One more light above the city", "Do not let it go")),
    LabSong("A Little Longer", "Third Tone", "Loud Tests", c(0x7A5A8A), c(0xF0D0E8), c(0x241830), listOf("Stay a little longer here", "Leave the door a little wide", "All the summer in a jar", "All the winter still outside")),
)
