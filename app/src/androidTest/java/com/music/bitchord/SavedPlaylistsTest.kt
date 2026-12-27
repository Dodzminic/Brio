package com.music.bitchord

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.music.bitchord.data.spotify.LocalPlaylistStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** On a device, because Android's JSON reader is only a stub in a plain unit test. */
@RunWith(AndroidJUnit4::class)
class SavedPlaylistsTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val prefs = context.getSharedPreferences("saved_playlists_test", Context.MODE_PRIVATE)

    @After
    fun tearDown() {
        LocalPlaylistStore.init(context)
        context.deleteSharedPreferences("saved_playlists_test")
    }

    private fun open(saved: String) {
        prefs.edit().clear().putString("playlists_json", saved).commit()
        LocalPlaylistStore.initForTesting(prefs)
    }

    private fun titles() = LocalPlaylistStore.playlists.value.map { it.title }

    @Test
    fun aDamagedPlaylistNeitherTakesTheOthersNorIsLost() {
        val saved = """[{"id":"1","title":"Good","songs":[{"videoId":"v"}]},{"id":"2","title":"Damaged"}]"""
        open(saved)
        assertEquals(listOf("Good"), titles())
        LocalPlaylistStore.renamePlaylist("1", "Renamed")
        assertEquals(saved, prefs.getString("playlists_json_unread", null))
        LocalPlaylistStore.initForTesting(prefs)
        assertEquals(listOf("Renamed"), titles())
    }

    @Test
    fun anUnreadableListIsPutAsideBeforeAnythingIsSaved() {
        open("""[{"id":"1","ti""")
        assertEquals(emptyList<String>(), titles())
        LocalPlaylistStore.savePlaylist("New", emptyList())
        assertEquals("""[{"id":"1","ti""", prefs.getString("playlists_json_unread", null))
    }
}
