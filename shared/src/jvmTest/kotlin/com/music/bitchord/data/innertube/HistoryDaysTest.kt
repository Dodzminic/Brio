package com.music.bitchord.data.innertube

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json

class HistoryDaysTest {
    private fun row(id: String) = """{"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"$id"},"flexColumns":[
        {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Song $id","navigationEndpoint":{"watchEndpoint":{"videoId":"$id"}}}]}}},
        {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Artist"}]}}}]}}"""

    private fun shelf(title: String, vararg ids: String) =
        """{"musicShelfRenderer":{"title":{"runs":[{"text":"$title"}]},"contents":[${ids.joinToString(",") { row(it) }}]}}"""

    @Test
    fun `each day keeps its own songs in order, and an empty one is left out`() {
        val page = Json.parseToJsonElement("""{"contents":[${shelf("Today", "aaaaaaaaaaa", "bbbbbbbbbbb")},${shelf("Yesterday", "aaaaaaaaaaa")},${shelf("Last week")}]}""")
        assertEquals(
            listOf("Today" to listOf("aaaaaaaaaaa", "bbbbbbbbbbb"), "Yesterday" to listOf("aaaaaaaaaaa")),
            InnertubeParser.songsByShelf(page).map { (title, songs) -> title to songs.map { it.videoId } },
        )
    }
}
