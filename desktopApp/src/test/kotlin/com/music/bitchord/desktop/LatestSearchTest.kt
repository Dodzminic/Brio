package com.music.bitchord.desktop

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LatestSearchTest {
    @Test
    fun aNewerSearchReplacesTheOneStillLoading() = runBlocking {
        val searches = LatestSearch()
        val answer = CompletableDeferred<Unit>()
        val shown = mutableListOf<String>()
        searches.run(this, "old") { answer.await(); shown += "old" }
        yield()
        assertFalse(searches.wants("old"), "the same search is not sent twice")
        assertTrue(searches.wants("new"))
        searches.run(this, "new") { answer.await(); shown += "new" }
        answer.complete(Unit)
        while (!searches.wants("new")) yield()
        assertEquals(listOf("new"), shown)
        assertTrue(searches.wants("new"), "a finished search may be asked for again")
    }
}
