@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.music.bitchord.ios

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.music.bitchord.data.settings.LyricsStyle
import com.music.bitchord.data.settings.NowPlayingLayout
import com.music.bitchord.data.settings.PlayerTheme
import com.music.bitchord.looks.BrioCrossfeedChoice
import com.music.bitchord.looks.BrioHost
import com.music.bitchord.looks.BrioParametric
import com.music.bitchord.looks.BrioStudio
import com.music.bitchord.looks.BrioTone
import com.music.bitchord.looks.StudioRoom
import com.music.bitchord.ui.components.PillSegmentedControl
import com.music.bitchord.ui.player.VinylAppearanceEditor

/** Brio Studio over whatever is on screen. [onOpen] is given where a player is open for a machine or a scene to fill. */
@Composable
internal fun StudioDialog(cover: String?, first: StudioRoom, onDone: () -> Unit, onOpen: (() -> Unit)?) =
    Dialog(onDone, DialogProperties(usePlatformDefaultWidth = false, usePlatformInsets = false)) { BrioStudio(cover, onDone, onOpen, first) }

/** The app's own settings, as Brio Studio reads and changes them. */
internal object StudioHost : BrioHost {
    override val layout get() = Settings.layout.flow
    override fun setLayout(layout: NowPlayingLayout) { Settings.layout.value = layout }
    override fun setEffect(effect: LyricsStyle) { Settings.effect.value = effect }

    @Composable override fun Sound() = SoundRoom(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 12.dp))

    @Composable
    override fun Lyrics() = Column {
        Toggle("Synchronized lyrics", null, Settings.synced)
        Toggle("Look for lyrics online", "Asks LRCLIB with the song's title, artist, album and length. Words kept with your own files always come first.", Settings.online)
    }

    @Composable
    override fun Theme() {
        val theme by Settings.theme.flow.collectAsState()
        PillSegmentedControl(PageTheme.entries.map { it.label }, theme.ordinal, { Settings.theme.value = PageTheme.entries[it] }, Modifier.fillMaxWidth().padding(vertical = 6.dp))
    }

    @Composable
    override fun Motion() = Column {
        Toggle("Reduce motion", "Also on whenever the device's own setting is.", Settings.still)
        Toggle("Less blur", "Plain surfaces instead of frosted ones.", Settings.solid)
    }

    @Composable
    override fun LayoutSettings(layout: NowPlayingLayout, cover: String?) = Column(Modifier.fillMaxWidth()) {
        Toggle("Hide the volume bar", null, Settings.volumeHidden(layout))
        when (layout) {
            NowPlayingLayout.DEFAULT -> {
                val theme by Settings.look.flow.collectAsState()
                Toggle("Cover across the whole screen", null, Settings.fullCover)
                PillSegmentedControl(listOf("Default", "Legacy", "Simple"), theme.ordinal, { Settings.look.value = PlayerTheme.entries[it] }, Modifier.fillMaxWidth().padding(vertical = 10.dp))
            }
            NowPlayingLayout.VINYL -> {
                val looks by Settings.vinyl.flow.collectAsState()
                Toggle("The whole record when lying down", null, Settings.fullDisc)
                VinylAppearanceEditor(looks, { Settings.vinyl.value = it }, cover, Modifier.fillMaxWidth().height(560.dp).padding(top = 8.dp), availableHeight = 560.dp)
            }
            NowPlayingLayout.POSTER -> {
                Toggle("Sound along the edge", "Follows the music that is playing.", Settings.edge)
                Toggle("Synchronized lyrics", null, Settings.synced)
                Toggle("Tap a line to go there", null, Settings.touch)
            }
        }
    }
}

/** The equalizer and the crossfeed, wherever they are opened. */
@Composable
internal fun SoundRoom(modifier: Modifier = Modifier) = Column(modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(14.dp)) {
    val which by Settings.equalizer.flow.collectAsState()
    val now by Player.now.collectAsState()
    PillSegmentedControl(Equalizer.entries.map { it.label }, which.ordinal, { Settings.equalizer.value = Equalizer.entries[it]; Player.shape() }, Modifier.fillMaxWidth())
    when (which) {
        Equalizer.OFF -> Text("Your music is heard as it is in the file.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Equalizer.TONE -> { val levels by Player.tone.flow.collectAsState(); BrioTone(levels, true, Player::setTone) }
        Equalizer.PARAMETRIC -> {
            val text by Settings.parametric.flow.collectAsState()
            val kept by Settings.parametricKept.flow.collectAsState()
            BrioParametric(text, kept, now.format?.sampleRateHz, { to, _ -> Settings.parametric.value = to; Player.shape() }, { Settings.parametricKept.value = it })
        }
    }
    val across by Settings.crossfeed.flow.collectAsState()
    BrioCrossfeedChoice(across, { Settings.crossfeed.value = it; Player.shape() })
}
