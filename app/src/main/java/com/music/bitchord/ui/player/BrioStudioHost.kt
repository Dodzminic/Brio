package com.music.bitchord.ui.player

import androidx.activity.compose.BackHandler
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.LyricsStyle
import com.music.bitchord.data.settings.NowPlayingLayout
import com.music.bitchord.data.settings.PlayerTheme
import com.music.bitchord.data.settings.ThemeMode
import com.music.bitchord.looks.BrioHost
import com.music.bitchord.looks.BrioStudio
import com.music.bitchord.looks.StudioRoom
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.components.LyricsSourcesDialog
import com.music.bitchord.ui.components.PillSegmentedControl
import com.music.bitchord.ui.components.TranslationLanguageDialog
import com.music.bitchord.data.lyrics.translationLanguageName
import com.music.bitchord.ui.screens.EqualizerPresetPage
import com.music.bitchord.ui.screens.EqualizerScreen
import com.music.bitchord.ui.screens.SettingsRow
import com.music.bitchord.ui.screens.localizedLabel
import java.util.Locale

/** Brio Studio over whatever is on screen. [onOpen] is given where a player is open for a machine or a scene to fill. */
@Composable
fun BrioStudioDialog(cover: String?, onDone: () -> Unit, onOpen: (() -> Unit)? = null, first: StudioRoom = StudioRoom.PLAYERS) =
    Dialog(onDone, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) { BrioStudio(cover, onDone, onOpen, first) }

/** The app's own settings, as Brio Studio reads and changes them. */
object AppBrioHost : BrioHost {
    override val layout get() = AppSettings.nowPlayingLayout
    override fun setLayout(layout: NowPlayingLayout) = AppSettings.setNowPlayingLayout(layout)
    override fun setEffect(effect: LyricsStyle) = AppSettings.setLyricsStyle(effect)

    @Composable
    override fun Sound() {
        // The settings page itself, so there is one equalizer however it is reached.
        var presets by remember { mutableStateOf(false) }
        BackHandler(presets) { presets = false }
        if (presets) EqualizerPresetPage({ presets = false }, PaddingValues(vertical = 12.dp)) else EqualizerScreen(PaddingValues(vertical = 12.dp), onOpenPresets = { presets = true }, titled = false)
    }

    @Composable
    override fun Lyrics() {
        val synced by AppSettings.syncedLyrics.collectAsStateWithLifecycle()
        val sources by AppSettings.lyricsSources.collectAsStateWithLifecycle()
        val language by AppSettings.translationLanguage.collectAsStateWithLifecycle()
        val romanized by AppSettings.autoRomanizeLyrics.collectAsStateWithLifecycle()
        var asked by remember { mutableStateOf<LyricsAsk?>(null) }
        Switch(R.string.synced_lyrics, null, synced, AppSettings::setSyncedLyrics)
        if (synced) {
            SettingsRow(title = stringResource(R.string.lyrics_sources), subtitle = sources.sortedBy { it.ordinal }.joinToString { it.label }.ifEmpty { stringResource(R.string.no_lyrics_sources_enabled) }, onClick = { asked = LyricsAsk.SOURCES })
            SettingsRow(
                title = stringResource(R.string.translation_language),
                subtitle = if (language.isBlank()) stringResource(R.string.translation_language_subtitle) else translationLanguageName(language, (AppCompatDelegate.getApplicationLocales().get(0) ?: Locale.getDefault()).toLanguageTag()),
                onClick = { asked = LyricsAsk.LANGUAGE },
            )
            Switch(R.string.auto_romanize_lyrics, R.string.auto_romanize_lyrics_subtitle, romanized, AppSettings::setAutoRomanizeLyrics)
        }
        asked?.let { ask ->
            Dialog({ asked = null }, DialogProperties(usePlatformDefaultWidth = false)) {
                if (ask == LyricsAsk.SOURCES) LyricsSourcesDialog(null, { asked = null }) else TranslationLanguageDialog(null, { asked = null })
            }
        }
    }

    private enum class LyricsAsk { SOURCES, LANGUAGE }

    @Composable
    override fun Theme() {
        val theme by AppSettings.themeMode.collectAsStateWithLifecycle()
        PillSegmentedControl(ThemeMode.entries.map { it.localizedLabel() }, theme.ordinal, { AppSettings.setThemeMode(ThemeMode.entries[it]) }, Modifier.fillMaxWidth().padding(vertical = 6.dp))
    }

    @Composable
    override fun Motion() {
        val still by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
        val solid by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
        val glass by AppSettings.liquidGlass.collectAsStateWithLifecycle()
        Switch(R.string.reduce_animation, null, still, AppSettings::setReduceAnimation)
        Switch(R.string.reduce_dynamic_blur, R.string.reduce_dynamic_blur_subtitle, solid, AppSettings::setReduceDynamicBlur)
        Switch(R.string.liquid_glass, null, glass, AppSettings::setLiquidGlass)
    }

    @Composable
    override fun LayoutSettings(layout: NowPlayingLayout, cover: String?) = Column(Modifier.fillMaxWidth()) {
        val hidden by when (layout) {
            NowPlayingLayout.DEFAULT -> AppSettings.hideVolumeBar
            NowPlayingLayout.VINYL -> AppSettings.hideVinylVolumeBar
            NowPlayingLayout.POSTER -> AppSettings.hidePosterVolumeBar
        }.collectAsStateWithLifecycle()
        Switch(R.string.hide_volume_bar, null, hidden) { on -> save(volume = { if (it == layout) on else null }) }
        when (layout) {
            NowPlayingLayout.DEFAULT -> {
                val full by AppSettings.fullBleedArtwork.collectAsStateWithLifecycle()
                val theme by AppSettings.playerTheme.collectAsStateWithLifecycle()
                Switch(R.string.full_screen_cover_art, R.string.full_screen_cover_art_subtitle, full) { save(full = it) }
                PillSegmentedControl(PlayerTheme.entries.map { it.localizedLabel() }, theme.ordinal, { save(theme = PlayerTheme.entries[it]) }, Modifier.fillMaxWidth().padding(vertical = 10.dp))
            }
            NowPlayingLayout.VINYL -> {
                val disc by AppSettings.vinylLandscapeFullDisc.collectAsStateWithLifecycle()
                val looks by AppSettings.vinylAppearance.collectAsStateWithLifecycle()
                Switch(R.string.vinyl_landscape_full_disc, R.string.vinyl_landscape_full_disc_subtitle, disc, AppSettings::setVinylLandscapeFullDisc)
                VinylAppearanceEditor(looks, AppSettings::setVinylAppearance, cover, Modifier.fillMaxWidth().height(560.dp).padding(top = 8.dp), availableHeight = 560.dp)
            }
            NowPlayingLayout.POSTER -> {
                val edge by AppSettings.posterVisualizer.collectAsStateWithLifecycle()
                val synced by AppSettings.syncedLyrics.collectAsStateWithLifecycle()
                val touch by AppSettings.posterInteractiveLyrics.collectAsStateWithLifecycle()
                Switch(R.string.poster_visualizer, R.string.poster_visualizer_subtitle, edge, AppSettings::setPosterVisualizer)
                Switch(R.string.synced_lyrics, R.string.poster_live_lyrics_subtitle, synced, AppSettings::setSyncedLyrics)
                Switch(R.string.poster_interactive_lyrics, R.string.poster_interactive_lyrics_subtitle, touch, AppSettings::setPosterInteractiveLyrics)
            }
        }
    }

    @Composable
    private fun Switch(title: Int, about: Int?, on: Boolean, onSet: (Boolean) -> Unit) =
        SettingsRow(title = stringResource(title), subtitle = about?.let { stringResource(it) }, titleMaxLines = 2, trailing = { IosSwitch(checked = on, onCheckedChange = onSet) }, onClick = { onSet(!on) })

    /** One of them changed; the app saves them together. */
    private fun save(volume: (NowPlayingLayout) -> Boolean? = { null }, full: Boolean = AppSettings.fullBleedArtwork.value, theme: PlayerTheme = AppSettings.playerTheme.value) = AppSettings.applyNowPlayingLayoutSettings(
        AppSettings.nowPlayingLayout.value,
        volume(NowPlayingLayout.DEFAULT) ?: AppSettings.hideVolumeBar.value, volume(NowPlayingLayout.VINYL) ?: AppSettings.hideVinylVolumeBar.value, volume(NowPlayingLayout.POSTER) ?: AppSettings.hidePosterVolumeBar.value,
        full, theme, AppSettings.canvasOverCellular.value, AppSettings.spotifyCanvasAutoHide.value,
    )
}
