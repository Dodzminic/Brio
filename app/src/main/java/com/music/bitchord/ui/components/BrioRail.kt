package com.music.bitchord.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.R
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.navigation.AppRoute

private val NARROW = 84.dp
private val WIDE = 212.dp

/**
 * How wide Brio's side strip is in a window of this size: nothing on a phone, in a small split window, in a car's
 * short screen and in the Original look; signs only on a tablet that stands; signs with words on one that lies.
 */
internal fun railWidth(width: Dp, height: Dp): Dp = when {
    minOf(width, height) < 640.dp -> 0.dp
    width >= 1000.dp && width > height -> WIDE
    else -> NARROW
}

@Composable
fun brioRailWidth(width: Dp, height: Dp): Dp = if (LocalBrioStyle.current) railWidth(width, height) else 0.dp

/** The tablet's way around, in place of the bar at the foot of the page: the PC's sidebar for a finger. */
@Composable
fun BrioRail(
    width: Dp,
    tabs: List<BottomTab>,
    selected: Int,
    route: AppRoute?,
    /** The folder on show, if any: Downloads is one. */
    folder: String?,
    onDownloads: () -> Unit,
    localOnly: Boolean,
    onTab: (Int) -> Unit,
    onOpen: (AppRoute) -> Unit,
    /** The playing song's, for the previews in Brio Studio. */
    cover: String?,
) {
    if (width == 0.dp) return
    val wide = width >= WIDE
    val places = listOfNotNull(
        Triple(AppRoute.Explore, BitChordIcons.Explore, R.string.explore).takeUnless { localOnly },
        Triple(AppRoute.Radio, SfIcons.Radio, R.string.radio).takeUnless { localOnly },
        Triple(AppRoute.History, SfIcons.History, R.string.history),
    )
    val sound = route == AppRoute.Equalizer || route == AppRoute.EqualizerPresets
    val settings = route in SettingsPages || route is AppRoute.SettingsSection || route is AppRoute.SettingsChoice
    var studio by rememberSaveable { mutableStateOf(false) }
    if (studio) com.music.bitchord.ui.player.BrioStudioDialog(cover, onDone = { studio = false })
    val saved = route == AppRoute.Downloads || (route == null && folder == "local:downloads")
    val here = places.any { it.first == route } || sound || settings || saved
    Column(
        Modifier
            .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.navigationBars).union(WindowInsets.displayCutout).only(WindowInsetsSides.Vertical + WindowInsetsSides.Start))
            .width(width)
            .fillMaxHeight()
            .padding(start = 10.dp, end = 2.dp, bottom = 10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().height(64.dp).padding(horizontal = if (wide) 10.dp else 0.dp),
            horizontalArrangement = if (wide) Arrangement.spacedBy(10.dp) else Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_logo), if (wide) null else "Brio", Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSurface)
            if (wide) Text("Brio", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        }
        // A split window or large letters can be shorter than the list: it scrolls, Settings stays.
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            tabs.forEachIndexed { index, tab -> Place(tab.icon, tab.label, index == selected && !here, wide) { onTab(index) } }
            Line()
            places.forEach { (to, icon, label) -> Place(icon, stringResource(label), route == to, wide) { onOpen(to) } }
            Place(BitChordIcons.Download, stringResource(R.string.downloads), saved, wide, onDownloads)
            Line()
            Place(Icons.Rounded.Palette, "Brio Studio", false, wide) { studio = true }
            Place(SfIcons.Sliders, stringResource(R.string.equalizer), sound, wide) { onOpen(AppRoute.Equalizer) }
        }
        Place(SfIcons.Settings, stringResource(R.string.settings), settings, wide) { onOpen(AppRoute.Settings) }
    }
}

@Composable
private fun Line() = Box(Modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)))

@Composable
private fun Place(icon: ImageVector, label: String, on: Boolean, wide: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val fill by animateColorAsState(if (on) colors.onSurface.copy(alpha = 0.1f) else colors.onSurface.copy(alpha = 0f), label = "place")
    val ink by animateColorAsState(if (on) colors.onSurface else colors.onSurfaceVariant, label = "placeInk")
    val touch = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(fill).selectable(on, role = Role.Tab, onClick = onClick)
    if (wide) {
        Row(touch.heightIn(min = 48.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(22.dp), tint = ink)
            Spacer(Modifier.width(14.dp))
            Text(label, color = ink, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    } else {
        Column(touch.heightIn(min = 56.dp).padding(horizontal = 2.dp, vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(icon, null, Modifier.size(24.dp), tint = ink)
            Text(label, color = ink, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** What Settings leads to; the strip keeps showing where the page came from. */
private val SettingsPages = setOf(
    AppRoute.Settings, AppRoute.Sources, AppRoute.AccountScrobbling, AppRoute.ListenTogether, AppRoute.WearOs,
    AppRoute.Discord, AppRoute.Spotify, AppRoute.DriveBackup, AppRoute.DriveDevices,
)
