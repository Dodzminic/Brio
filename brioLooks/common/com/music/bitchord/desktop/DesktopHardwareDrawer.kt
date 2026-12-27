package com.music.bitchord.desktop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Hardware Mode's queue and lyrics, in a metal drawer that matches the machines: brushed
 * charcoal, four screws and an amber plate, floating in from the right over the machine so
 * opening it never shrinks the machine. It slides rather than grows, so the list inside is laid
 * out once instead of on every frame of the animation.
 */
@Composable
internal fun HardwareDrawer(
    panel: DesktopSidePanel?,
    plain: Boolean,
    /** What is playing, shown on the drawer's amber display. */
    nowPlaying: String,
    modifier: Modifier = Modifier,
    onClose: () -> Unit,
    content: @Composable (DesktopSidePanel) -> Unit,
) {
    // Keeps the last panel drawn while it slides away.
    val reduced = com.music.bitchord.ui.components.LocalReduceMotion.current
    val shown = remember { arrayOfNulls<DesktopSidePanel>(1) }.also { if (panel != null) it[0] = panel }[0]
    AnimatedVisibility(
        visible = panel != null,
        modifier = modifier,
        enter = if (reduced) fadeIn() else slideInHorizontally { it } + fadeIn(),
        exit = if (reduced) fadeOut() else slideOutHorizontally { it } + fadeOut(),
    ) {
        val shape = RoundedCornerShape(18.dp)
        Box(
            Modifier
                .padding(top = 28.dp, bottom = 20.dp, end = 20.dp)
                .widthIn(max = 380.dp)
                .fillMaxWidth(0.9f)
                .fillMaxHeight()
                // Clicks on the drawer stay on it instead of reaching the machine underneath.
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .clip(shape)
                .background(
                    if (plain) {
                        Brush.verticalGradient(listOf(Color(0xFF1F1E22), Color(0xFF1F1E22)))
                    } else {
                        Brush.verticalGradient(listOf(HardwareColors.metal, Color(0xFF1F1E22), HardwareColors.metalDark))
                    },
                )
                .border(BorderStroke(1.dp, Brush.verticalGradient(listOf(HardwareColors.edge, Color.Black.copy(alpha = 0.6f)))), shape)
                .drawBehind {
                    if (!plain) {
                        // Brushed grain: faint horizontal lines across the plate.
                        var y = 0f
                        while (y < size.height) {
                            drawLine(Color.White.copy(alpha = 0.018f), Offset(0f, y), Offset(size.width, y), 1f)
                            y += 3f
                        }
                    }
                    val inset = 12.dp.toPx()
                    val r = 4.dp.toPx()
                    listOf(
                        Offset(inset, inset), Offset(size.width - inset, inset),
                        Offset(inset, size.height - inset), Offset(size.width - inset, size.height - inset),
                    ).forEach { screw(it, r, HardwareColors.edge) }
                },
        ) {
            Column(Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 22.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // The amber display, like the machines': what is playing, while the list below has its own title.
                    Row(
                        Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(Brush.verticalGradient(listOf(Color(0xFF0B0A09), Color(0xFF15120E))))
                            .border(BorderStroke(1.dp, Color.Black), RoundedCornerShape(7.dp))
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(6.dp).clip(androidx.compose.foundation.shape.CircleShape).background(HardwareColors.amber))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            nowPlaying.uppercase(),
                            style = TextStyle(
                                color = HardwareColors.amber,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                letterSpacing = 1.sp,
                            ),
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    IconButton(onClick = onClose, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = HardwareColors.label)
                    }
                }
                Spacer(Modifier.height(12.dp))
                // A recessed well the list sits in, like the machine's display windows.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        // Smoked glass over the dark body, with a shadowed top edge where it sinks in.
                        .background(Brush.verticalGradient(listOf(Color(0xFF0C0C0E), Color(0xFF141417), Color(0xFF111114))))
                        .border(BorderStroke(1.dp, Brush.verticalGradient(listOf(Color.Black, Color.White.copy(alpha = 0.07f)))), RoundedCornerShape(12.dp)),
                ) {
                    Box(Modifier.padding(start = 8.dp, top = 6.dp, end = 2.dp)) { shown?.let { content(it) } }
                }
            }
        }
    }
}
