package com.music.bitchord.looks

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.DesktopAppearanceSettings
import com.music.bitchord.desktop.DesktopArtwork
import com.music.bitchord.desktop.DesktopLook
import com.music.bitchord.desktop.refined.BrioButton
import com.music.bitchord.desktop.refined.LocalBrioTokens
import com.music.bitchord.desktop.refined.StudioAccentFrom
import com.music.bitchord.desktop.refined.StudioAppearance
import com.music.bitchord.desktop.refined.StudioChoices
import com.music.bitchord.desktop.refined.StudioFollow
import com.music.bitchord.desktop.refined.StudioGroup
import com.music.bitchord.desktop.refined.StudioHue
import com.music.bitchord.desktop.refined.StudioLevel
import com.music.bitchord.desktop.refined.StudioNote
import com.music.bitchord.desktop.refined.StudioSource
import com.music.bitchord.desktop.refined.StudioStyle
import com.music.bitchord.desktop.refined.StudioSwitch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What a look says of itself here, where it is a phone's pages it dresses and not a window. */
private val DesktopLook.here get() = when (this) {
    DesktopLook.REFINED -> "Warm, quiet, and lit by the album that is playing"
    DesktopLook.ORIGINAL -> "The look the app had before Brio's own"
    DesktopLook.LIQUID_GLASS -> "Cool night blue under the album's colors"
    DesktopLook.WALLPAPER -> "A picture of your own, frosted, behind every page"
    else -> about
}

/** What each look can stand on. A phone's own wallpaper is not offered: Android lets no app read it without access to all photos. */
private val DesktopLook.sources get() = when (this) {
    DesktopLook.ORIGINAL -> emptyList()
    DesktopLook.WALLPAPER -> listOf(StudioSource.IMAGE, StudioSource.ARTWORK, StudioSource.SOLID)
    DesktopLook.ATMOSPHERE -> listOf(StudioSource.ARTWORK)
    DesktopLook.GRAPHITE -> listOf(StudioSource.DEFAULT, StudioSource.SOLID)
    else -> listOf(StudioSource.DEFAULT, StudioSource.ARTWORK, StudioSource.IMAGE, StudioSource.SOLID)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Appearance(desk: Desk, cover: String?) {
    val look by DesktopAppearanceSettings.look.collectAsState()
    val style by StudioAppearance.style(look).collectAsState()
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val scope = rememberCoroutineScope()
    fun set(to: StudioStyle) = StudioAppearance.set(look, to)
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch {
            keepPicture(uri)?.let { set(StudioAppearance.style(look).value.copy(source = StudioSource.IMAGE, image = it)) }
            withContext(Dispatchers.IO) { tidyPictures() }
        }
    }
    val choose = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    // On a phone this whole page is the picture: it wears what is chosen at once.
    Desk(desk.beside, desk.width, desk.height, pictured = false).Lay({ PagePicture(look, style, dark, cover, Modifier.fillMaxWidth().aspectRatio(1.5f).clip(LocalBrioTokens.current.shapeLarge)) }) {
        desk.Gallery(DesktopLook.entries.indexOf(look)) {
            DesktopLook.entries.forEach { one ->
                val own by StudioAppearance.style(one).collectAsState()
                PictureCard(one.label, one == look, { DesktopAppearanceSettings.setLook(one) }) { PagePicture(one, own, if (one.studio) one != DesktopLook.PORCELAIN else dark, cover, Modifier.fillMaxSize()) }
            }
        }
        StudioNote(look.here)
        Spacer(Modifier.height(10.dp))
        if (!look.studio) brioHost?.let { host -> StudioGroup("Light and dark") { host.Theme() } }
        if (look.sources.size > 1) StudioGroup("Behind the pages") {
            StudioChoices(look.sources, style.source, { if (it == StudioSource.DEFAULT && look == DesktopLook.REFINED) "Lamplight" else it.label }) {
                if (it == StudioSource.IMAGE && style.image.isEmpty()) choose() else set(style.copy(source = it))
            }
            Ground(look, style, choose, ::set)
        } else if (look.studio) StudioGroup("Behind the pages") { Ground(look, style, choose, ::set) }
        if (look != DesktopLook.ORIGINAL) StudioGroup("Accent") {
            FlowRow(Modifier.fillMaxWidth().padding(vertical = 6.dp), Arrangement.spacedBy(4.dp), Arrangement.spacedBy(6.dp)) {
                StudioAccentFrom.entries.forEach { one ->
                    val shown = worn(look, style.copy(accent = one), dark, album = playingColors.collectAsState().value?.firstOrNull()?.takeIf { one == StudioAccentFrom.ALBUM }).accent
                    Metal(one.label, shown, shown, one == style.accent) { set(style.copy(accent = one)) }
                }
            }
        }
        brioHost?.let { host -> StudioGroup("Motion and effects") { host.Motion() } }
        if (look != DesktopLook.ORIGINAL) BrioButton("Reset this look", { set(StudioStyle.of(look)) }, icon = Icons.Rounded.Refresh, enabled = style != StudioStyle.of(look))
    }
}

@Composable
private fun ColumnScope.Ground(look: DesktopLook, style: StudioStyle, choose: () -> Unit, set: (StudioStyle) -> Unit) {
    when (style.source) {
        StudioSource.IMAGE -> BrioButton("Choose a picture", choose, icon = Icons.Rounded.AddPhotoAlternate)
        StudioSource.SOLID -> {
            val light = look == DesktopLook.PORCELAIN || !look.studio && MaterialTheme.colorScheme.background.luminance() > 0.5f
            StudioHue("Color", style.solid, if (light) 0.10f else 0.42f, if (light) 0.96f else 0.12f) { set(style.copy(solid = it)) }
        }
        StudioSource.ARTWORK -> {
            val fixed = style.follow == StudioFollow.FIXED
            StudioSwitch("My own colors", "Three colors of your choice instead of the album's", fixed) { set(style.copy(follow = if (it) StudioFollow.FIXED else StudioFollow.PLAYING)) }
            if (fixed) style.palette.forEachIndexed { at, color -> StudioHue("Color ${at + 1}", color, 0.6f, 0.7f) { set(style.copy(palette = style.palette.toMutableList().apply { this[at] = it })) } }
        }
        else -> Unit
    }
    // Only what there is something to set of.
    if (style.source == StudioSource.IMAGE || lights(look, style, playingColors.collectAsState().value ?: style.palette).isNotEmpty()) {
        StudioLevel("Strength", style.presence) { set(style.copy(presence = it)) }
        if (style.source != StudioSource.IMAGE) {
            StudioLevel("Brightness", style.brightness) { set(style.copy(brightness = it)) }
            StudioLevel("Saturation", style.saturation) { set(style.copy(saturation = it)) }
        }
        StudioNote("Never so strong that the words on it are hard to read.")
    }
}

/** A page of the app in small, in the real colors and light of [look]. */
@Composable
private fun PagePicture(look: DesktopLook, style: StudioStyle, dark: Boolean, cover: String?, modifier: Modifier) {
    val album by playingColors.collectAsState()
    val original = look == DesktopLook.ORIGINAL
    val tokens = remember(look, style, dark, album) {
        val it = worn(look, style, dark, album = album?.firstOrNull()?.takeIf { style.accent == StudioAccentFrom.ALBUM })
        if (!original) it else if (dark) it.copy(ground = Color.Black, raised = Color(0xFF1C1C1E), text = Color.White, ownAccent = Color.White) else it.copy(ground = Color.White, raised = Color(0xFFECECF0), text = Color.Black, ownAccent = Color.Black)
    }
    Box(modifier.background(tokens.ground).pageLight(look, style, tokens)) {
        Column(Modifier.fillMaxSize().padding(start = 9.dp, end = 9.dp, top = 9.dp), Arrangement.spacedBy(7.dp)) {
            Canvas(Modifier.size(34.dp, 6.dp)) { drawRoundRect(tokens.text, cornerRadius = CornerRadius(size.height)) }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DesktopArtwork(cover, Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(4.dp)), 200)
                repeat(2) { Box(Modifier.weight(1f).aspectRatio(1f).background(tokens.raised, RoundedCornerShape(4.dp))) }
            }
            Row(Modifier.fillMaxWidth().height(15.dp).background(tokens.raised, CircleShape).padding(horizontal = 6.dp)) {
                Canvas(Modifier.fillMaxSize()) {
                    drawRoundRect(tokens.text.copy(alpha = 0.55f), Offset(0f, size.height * 0.38f), Size(size.width * 0.5f, size.height * 0.24f), CornerRadius(size.height))
                    drawCircle(tokens.accent, size.height * 0.3f, Offset(size.width - size.height * 0.4f, size.height / 2))
                }
            }
        }
    }
}
