package com.music.bitchord.desktop.connect

import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopAddonException
import com.music.bitchord.desktop.DesktopAddonLimited
import com.music.bitchord.desktop.DesktopJioSaavn
import com.music.bitchord.desktop.DesktopPersistence
import com.music.bitchord.desktop.DesktopSourceConfig
import com.music.bitchord.desktop.DesktopStream
import com.music.bitchord.desktop.DesktopStreamFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.time.LocalDate
import java.time.ZoneOffset

/** Who made a Jamendo recording, under which licence, and where it lives. Shown on its row in Brio Connect. */
internal data class JamendoCredit(val title: String, val artist: String, val licence: String, val page: String)

/**
 * Independent music under open licences, through Jamendo's official API and the listener's own Client
 * ID. An experiment: it needs [allowed], which no released Brio sets, until Jamendo has said whether
 * an app that takes donations may use it. Nothing is ever saved from it.
 */
internal class JamendoProvider(override val config: DesktopSourceConfig, private val base: String = BASE, private val budget: JamendoBudget = JamendoBudget()) : ServerProvider() {

    /** Many of its artists cover well-known songs, so title, artist, length and album all have to agree. */
    override fun sure(fits: List<Song>, song: Song) = DesktopJioSaavn.sameRecording(fits, song)

    override suspend fun songs(query: String, limit: Int): List<Song> =
        tracks(mapOf("search" to query, "limit" to "$limit")).mapNotNull { track ->
            Song(
                videoId = key(track.text("id").ifBlank { return@mapNotNull null }),
                title = track.text("name").ifBlank { return@mapNotNull null },
                artist = track.text("artist_name"),
                albumName = track.text("album_name").ifBlank { null },
                thumbnailUrl = track.text("image").ifBlank { null },
                durationText = track.number("duration")?.let(::clock),
            )
        }

    override suspend fun resolve(song: Song, quality: String?): Result<DesktopStream?> = attempt {
        val id = trackOf(song) ?: return@attempt null
        val track = tracks(mapOf("id" to id)).firstOrNull() ?: return@attempt null
        val url = track.text("audio").takeIf { it.startsWith("https://") || base != BASE } ?: return@attempt null
        credit.value = JamendoCredit(track.text("name"), track.text("artist_name"), track.text("license_ccurl"), track.text("shareurl"))
        // FLAC was asked for; the depth and rate are never stated, so they wait to be measured.
        DesktopStream(url = url, format = DesktopStreamFormat(codec = "flac"), sourceId = config.id, durationSec = track.number("duration"))
    }

    override suspend fun test(): Result<String> = attempt {
        tracks(mapOf("limit" to "1"), byHand = true)
        "Jamendo"
    }

    private suspend fun tracks(params: Map<String, String>, byHand: Boolean = false): List<JsonObject> {
        val answer = ask("$base/tracks/", mapOf("client_id" to config.secret, "format" to "json", "audioformat" to "flac") + params, byHand, before = budget::take) { found ->
            val head = found["headers"] as? JsonObject ?: throw DesktopAddonException("Jamendo's answer could not be read")
            when (head.text("code").toIntOrNull()) {
                0 -> Unit
                5 -> throw SourceSignIn("Jamendo did not accept the Client ID")
                10, 11 -> throw SourceRefused("Jamendo has refused this Client ID")
                6 -> throw DesktopAddonLimited(DesktopAddonLimited.untilFrom(null))
                else -> throw DesktopAddonException("Jamendo reported an error")
            }
        }
        return (answer["results"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
    }

    companion object {
        private const val BASE = "https://api.jamendo.com/v3.0"
        const val DEVELOPER_PAGE = "https://devportal.jamendo.com/"

        val allowed: Boolean get() = java.lang.Boolean.getBoolean("brio.experimental")

        val credit = MutableStateFlow<JamendoCredit?>(null)
    }
}

/** Counts requests, and stops well before Jamendo's free monthly number is used up. */
internal class JamendoBudget(private val store: DesktopPersistence = DesktopPersistence(), private val most: Int = 30_000) {
    fun take() {
        val today = LocalDate.now(ZoneOffset.UTC)
        val month = today.toString().take(7)
        val used = store.string(KEY).takeIf { it.startsWith("$month:") }?.substringAfter(':')?.toIntOrNull() ?: 0
        if (used >= most) throw DesktopAddonLimited(today.withDayOfMonth(1).plusMonths(1).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        store.saveString(KEY, "$month:${used + 1}")
    }

    private companion object { const val KEY = "jamendo_requests" }
}
