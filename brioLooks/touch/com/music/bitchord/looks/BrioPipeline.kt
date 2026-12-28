package com.music.bitchord.looks

import com.music.bitchord.ui.player.PlayerBackHandler
import com.music.bitchord.sharedui.resources.brio_close
import com.music.bitchord.sharedui.resources.Res
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.DesktopSecondary
import com.music.bitchord.desktop.PathSummary
import com.music.bitchord.desktop.PipelineFlow
import com.music.bitchord.desktop.PipelineReading
import com.music.bitchord.desktop.Stage as Drawn
import com.music.bitchord.desktop.scoreColor
import com.music.bitchord.desktop.refined.BrioIconButton
import com.music.bitchord.desktop.refined.LocalBrioTokens
import com.music.bitchord.ui.player.QualityForm

/** One stage of the way the sound takes, as the app read it. A reading without an answer is left out, never filled in. */
class BrioPipelineStage(
    val title: String, val icon: ImageVector, val answer: String?, val readings: List<Pair<String, String?>>,
    /** What the readings cannot tell. */
    val notes: List<String> = emptyList(), val quality: QualityForm? = null,
)

/**
 * The PC's audio pipeline on a screen that is touched: its score, its stages and the lit line through them, one under
 * another on a phone and side by side on a tablet. It says only what it is given.
 */
@Composable
fun BrioPipeline(
    title: String, score: Int?, state: String, detail: String, reasons: List<Pair<String, Int>>, note: String,
    stages: List<BrioPipelineStage>, playing: Boolean, onClose: () -> Unit, modifier: Modifier = Modifier,
) {
    PlayerBackHandler(true, onClose)
    BrioDress(light = false) {
        val tokens = LocalBrioTokens.current
        BoxWithConstraints(
            modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).pointerInput(onClose) { detectTapGestures { onClose() } }.windowInsetsPadding(WindowInsets.safeDrawing),
            Alignment.Center,
        ) {
            val phone = minOf(maxWidth, maxHeight) < 560.dp
            val shape = RoundedCornerShape(26.dp)
            Column(
                Modifier.padding(if (phone) 8.dp else 24.dp).widthIn(max = 1_000.dp).fillMaxWidth().semantics { paneTitle = title }
                    .clip(shape).background(tokens.ground).border(1.dp, tokens.edge, shape).pointerInput(Unit) { detectTapGestures { } },
            ) {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f), color = tokens.text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    BrioIconButton(Icons.Rounded.Close, stringResource(Res.string.brio_close), onClose, size = 48.dp)
                }
                val edge = if (phone) 12.dp else 20.dp
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(start = edge, end = edge, bottom = 16.dp)) {
                    val tone by animateColorAsState(scoreColor(score), tween(700), label = "tone")
                    PathSummary(score, tone, state, detail, reasons, note, playing, stacked = this@BoxWithConstraints.maxWidth < 560.dp)
                    Spacer(Modifier.height(if (phone) 12.dp else 16.dp))
                    PipelineFlow(stages.map { it.drawn() }, tone, playing, columns = { if (it >= 860.dp) 3 else if (it >= 580.dp) 2 else 1 })
                }
            }
        }
    }
}

private fun BrioPipelineStage.drawn() = Drawn(title, icon, answer, quality, whole = true) {
    Column {
        readings.forEach { (label, value) -> PipelineReading(label, value, whole = true) }
        notes.forEach { Text(it, Modifier.padding(top = 4.dp), DesktopSecondary, style = MaterialTheme.typography.bodySmall) }
    }
}
