package com.music.bitchord.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.music.bitchord.R
import com.music.bitchord.looks.BrioDeck
import com.music.bitchord.looks.brioDeckMiddle
import com.music.bitchord.looks.brioDeckShape
import com.music.bitchord.looks.brioGrain
import com.music.bitchord.looks.brioLamp
import com.music.bitchord.looks.brioLetters

/** The invitation on Home while nobody is signed in: a corner of the welcome's room. It stands still, so it costs nothing. */
@Composable
fun BrioSignInCard(onSignIn: () -> Unit, modifier: Modifier = Modifier) = Box(
    modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).clip(RoundedCornerShape(14.dp)).background(Room).drawBehind { brioLamp(1f) },
) {
    BoxWithConstraints(Modifier.matchParentSize(), AbsoluteAlignment.TopLeft) {
        // Only the record looks in, on the side where no words begin.
        val mirrored = LocalLayoutDirection.current == LayoutDirection.Rtl
        val deck = 380.dp
        val high = deck / brioDeckShape
        val left = (if (mirrored) 60.dp else maxWidth - 60.dp) - deck * brioDeckMiddle.x
        BrioDeck(
            { 0f }, turning = false, rememberRecordLabel(),
            Modifier.absoluteOffset(left, maxHeight / 2 - high * brioDeckMiddle.y).wrapContentSize(AbsoluteAlignment.TopLeft, unbounded = true).size(deck, high),
        )
        Box(Modifier.matchParentSize().drawBehind {
            val edge = (if (mirrored) left + deck - 4.dp else left + 4.dp).toPx()
            drawRect(Brush.linearGradient(listOf(Room, Color.Transparent), Offset(edge, 0f), Offset(edge + (if (mirrored) -166 else 166).dp.toPx(), 0f)))
            brioGrain()
        })
    }
    Column(Modifier.padding(20.dp), Arrangement.spacedBy(18.dp)) {
        Text(
            stringResource(R.string.onboarding_connect_title), Modifier.widthIn(max = 230.dp),
            style = TextStyle(Ink, 24.sp, FontWeight.Medium, fontFamily = brioLetters(), letterSpacing = (-0.02).em, lineHeight = 1.15.em),
        )
        GoogleKey(stringResource(R.string.onboarding_sign_in_google), onSignIn, Modifier.wrapContentWidth())
    }
}
