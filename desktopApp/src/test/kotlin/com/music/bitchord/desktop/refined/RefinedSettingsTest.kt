package com.music.bitchord.desktop.refined

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.AutomixPerformanceMode
import com.music.bitchord.desktop.DesktopAppUiHost
import com.music.bitchord.desktop.DesktopAudioQuality
import com.music.bitchord.desktop.DesktopClosePrompt
import com.music.bitchord.desktop.DesktopPersistence
import com.music.bitchord.desktop.DesktopPlayerHost
import com.music.bitchord.desktop.DesktopRepeatMode
import com.music.bitchord.desktop.DesktopSettingsScreen
import com.music.bitchord.desktop.DesktopSettingsSection
import com.music.bitchord.desktop.DesktopSongActions
import com.music.bitchord.desktop.DesktopSongMenuFor
import com.music.bitchord.desktop.DesktopSourceConfig
import com.music.bitchord.desktop.DesktopSourceKind
import com.music.bitchord.desktop.DesktopWindowVisibility
import com.music.bitchord.desktop.LocalDesktopPanelIsPage
import com.music.bitchord.ui.AppUi
import com.music.bitchord.ui.player.PlayerPlatform
import java.util.prefs.Preferences
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class RefinedSettingsTest {
    private val node = Preferences.userRoot().node("brio-refined-test-settings-${System.nanoTime()}")

    @BeforeTest
    fun host() {
        PlayerPlatform.install(DesktopPlayerHost)
        AppUi.install(DesktopAppUiHost)
    }

    @AfterTest
    fun clean() {
        SettingsPlace.tab = SettingsTab.GENERAL
        DesktopWindowVisibility.closePrompt.value = false
        node.removeNode()
    }

    @Test
    fun `every group of settings is on exactly one tab`() {
        assertEquals(DesktopSettingsSection.entries.sorted(), SettingsTab.entries.flatMap { it.sections.asList() }.sorted())
    }

    @Composable
    private fun Page(content: @Composable () -> Unit) = Box(Modifier.fillMaxSize().background(BrioTokens().ground)) { content() }

    @Composable
    private fun Settings(query: String = "") = Page {
        val scope = rememberCoroutineScope()
        CompositionLocalProvider(LocalDesktopPanelIsPage provides true) {
            DesktopSettingsScreen(
                query, {}, rememberLazyListState(), true, {}, true, {}, false, {}, AutomixPerformanceMode.entries.first(), {}, 8, {},
                false, {}, DesktopRepeatMode.OFF, {}, 1f, {}, 4, {}, true, {}, false, {}, true, {}, true, {}, {}, {}, true, {}, true, {},
                listOf("LRCLIB", "Musixmatch"), {}, {}, {}, {}, {}, false, {}, true, {}, false, {}, true, {}, false, {}, false, {}, false, {},
                "FLOAT_32", {}, "48 kHz, 32-bit float", "HIGH", {}, DesktopAudioQuality.entries.last(), {}, null, false, null, {},
                listOf(DesktopSourceConfig("yt", DesktopSourceKind.YOUTUBE)), com.music.bitchord.desktop.connect.SourceActions({ _, _ -> }, {}, {}, { _, _ -> }), {}, {},
                {}, remember { com.music.bitchord.desktop.workspace.Workspaces(DesktopPersistence(node), false) }, remember { RefinedFilesState(DesktopPersistence(node), scope) }, {},
            )
        }
    }

    @Test
    fun `each tab draws`() {
        SettingsTab.entries.forEach { tab ->
            SettingsPlace.tab = tab
            refinedPicture("settings-${tab.name.lowercase()}", 1280, if (tab == SettingsTab.APPEARANCE) 1500 else 860) { Settings() }
        }
        SettingsPlace.tab = SettingsTab.PLAYBACK
        refinedPicture("settings-narrow", 700, 700) { Settings() }
        refinedPicture("settings-search", 1000, 700) { Settings("quality") }
    }

    @Test
    fun `dialogs and the song menu draw`() {
        DesktopWindowVisibility.closePrompt.value = true
        refinedPicture("dialog-close", 900, 600) { Page { DesktopClosePrompt() } }
        refinedPicture("dialog-delete", 900, 500) { Page { com.music.bitchord.desktop.DesktopDeletePlaylistDialog("Road trip", true, false, null, {}, {}) } }
        val song = Song("id1", "Rises", "IV OF SPADES", null, albumId = "a", artistId = "b")
        val actions = DesktopSongActions(true, false, false, false, null, false, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})
        refinedPicture("song-menu", 600, 620) {
            Page { Box(Modifier.offset(120.dp, 40.dp).size(30.dp)) { DesktopSongMenuFor(song, true, actions, {}, null, {}, {}) } }
        }
        refinedPicture("menu-mixed", 500, 400) {
            Page {
                Box(Modifier.offset(60.dp, 30.dp)) {
                    Text("Menu")
                    BrioMenu(true, {}, listOf(
                        BrioMenuEntry.Item("Download all", Icons.Rounded.Download),
                        BrioMenuEntry.Item("Rename"),
                        BrioMenuEntry.Divider,
                        BrioMenuEntry.Item("Delete playlist", destructive = true),
                    ))
                }
            }
        }
    }
}
