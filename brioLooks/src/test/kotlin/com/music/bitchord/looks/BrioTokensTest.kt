package com.music.bitchord.looks

import java.io.File
import java.lang.reflect.Modifier
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BrioTokensTest {
    @Test fun `the app and the shared file say the same`() {
        val file = Json.parseToJsonElement(File("../design/brio-tokens.json").readText()).jsonObject
        val written = file.filterValues { it is JsonObject }.flatMap { (group, items) ->
            items.jsonObject.map { (name, item) ->
                val value = item.jsonObject.getValue("\$value").jsonPrimitive.content
                "${group}_$name".uppercase().replace('-', '_') to if (value.startsWith("#")) value.drop(1).toLong(16) or 0xFF000000 else value.toLong()
            }
        }.toMap()
        val used = BrioTokens::class.java.fields.filter { Modifier.isStatic(it.modifiers) && it.name != "INSTANCE" && '$' !in it.name }.associate { it.name to (it.get(null) as Number).toLong() }
        assertEquals(written.toSortedMap(), used.toSortedMap())
    }

    @Test fun `the arm stays in view and the words have room on every screen`() {
        val shape = 1.2f
        for ((width, height) in listOf(320f to 569f, 412f to 915f, 915f to 412f, 640f to 360f, 800f to 1280f, 1280f to 800f, 1024f to 600f, 600f to 960f, 700f to 690f, 412f to 430f)) {
            val at = welcomeLayout(width, height, shape)
            val pivot = at.deckX + at.deckWidth * 0.87f
            assertTrue("arm at $pivot of $width x $height", pivot in 0f..width)
            val words = width - at.wordsX - at.gutter
            assertTrue("$words left for words on $width x $height", words >= 230f)
            if (at.beside) assertTrue("words over the deck on $width x $height", at.wordsX >= at.deckX + at.deckWidth)
        }
    }
}
