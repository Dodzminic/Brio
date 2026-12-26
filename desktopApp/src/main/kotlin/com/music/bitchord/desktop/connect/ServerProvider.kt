package com.music.bitchord.desktop.connect

import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopAddonClient
import com.music.bitchord.desktop.DesktopAddonException
import com.music.bitchord.desktop.DesktopAddonLimited
import com.music.bitchord.desktop.DesktopAddonSource
import com.music.bitchord.desktop.DesktopAddonUnavailable
import com.music.bitchord.desktop.DesktopSharedCalls
import com.music.bitchord.desktop.DesktopTrackMatcher
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/** A provider Brio speaks to itself, over its published API. Its songs carry the same ids an add-on's do. */
internal abstract class ServerProvider : MusicProvider {

    override val abilities get() = setOfNotNull(
        ProviderAbility.SEARCH, ProviderAbility.MATCH, ProviderAbility.LOSSLESS, ProviderAbility.SIGN_IN,
        ProviderAbility.SAVE.takeIf { saysDownloads },
    )

    /** The rows a search came back with. */
    protected abstract suspend fun songs(query: String, limit: Int): List<Song>

    /** Which of the rows that fit may be used without asking the listener. */
    protected abstract fun sure(fits: List<Song>, song: Song): List<Song>

    override suspend fun search(query: String, limit: Int): Result<List<SearchResult>> =
        attempt { songs(query, limit).map(SearchResult::Track) }

    override suspend fun matches(song: Song): List<Song> {
        if (song.title.isBlank() || song.isVideo) return emptyList()
        for (query in DesktopTrackMatcher.queries(song)) {
            val rows = attempt { songs(query, ROWS) }.getOrNull() ?: return emptyList()
            sure(DesktopTrackMatcher.ranked(rows, song), song).ifEmpty { null }?.let { return it }
        }
        return emptyList()
    }

    protected fun key(trackId: String) = DesktopAddonSource.trackKey(config.id, trackId)

    protected fun trackOf(song: Song): String? = DesktopAddonSource.parseTrack(song.videoId)?.takeIf { it.sourceId == config.id }?.trackId

    /**
     * One question to the server, noted in the health book. A source that turned the sign-in down is
     * not asked again until the listener tests it ([byHand]): repeating a wrong password locks accounts.
     */
    protected suspend fun ask(url: String, params: Map<String, String>, byHand: Boolean = false, before: () -> Unit = {}, check: (JsonObject) -> Unit): JsonObject {
        val last = SourceHealthBook.of(config.id)
        if (!byHand) when (last.state) {
            SourceState.SIGN_IN -> throw SourceSignIn(last.state.label)
            SourceState.REFUSED -> throw SourceRefused(last.state.label)
            else -> Unit
        }
        last.until?.takeIf { it > System.currentTimeMillis() }?.let { throw DesktopAddonLimited(it) }
        val fetch: suspend () -> Result<JsonObject> = {
            val began = System.nanoTime()
            val answer = attempt { before(); fetch(url, params).also(check) }
            SourceHealthBook.heard(config.id, answer.exceptionOrNull(), (System.nanoTime() - began) / 1_000_000)
            answer
        }
        return (if (byHand) fetch() else calls.get("${config.id}|${config.secret}|$url|${params.filterKeys { it !in SECRETS }}", fetch)).getOrThrow()
    }

    private suspend fun fetch(url: String, params: Map<String, String>): JsonObject {
        val response = try {
            http.get(url) {
                params.forEach { (name, value) -> parameter(name, value) }
                header("Accept", "application/json")
                header("User-Agent", DesktopAddonClient.USER_AGENT)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // The library's own message repeats the address, and the address carries the key.
            throw DesktopAddonUnavailable("The server did not answer")
        }
        when (val code = response.status.value) {
            in 200..299 -> Unit
            401 -> throw SourceSignIn("The server did not accept the sign-in")
            403 -> throw SourceRefused("The server refused Brio (HTTP 403)")
            429 -> throw DesktopAddonLimited(DesktopAddonLimited.untilFrom(response.headers["Retry-After"]))
            else -> throw DesktopAddonUnavailable("The server answered HTTP $code")
        }
        return runCatching { DesktopAddonClient.json.parseToJsonElement(response.bodyAsText()) as JsonObject }
            .getOrElse { throw DesktopAddonException("That address answered, but not as this kind of server") }
    }

    protected companion object {
        const val ROWS = 25
        private val SECRETS = setOf("t", "s", "apiKey", "client_id")
        private const val KEEP_MS = 10 * 60_000L
        private val calls = DesktopSharedCalls<JsonObject>(KEEP_MS, CoroutineScope(SupervisorJob() + Dispatchers.IO))
        private val http = HttpClient(CIO) { install(HttpTimeout) { requestTimeoutMillis = 15_000L; connectTimeoutMillis = 6_000L } }

        /** [runCatching] that lets a cancelled search stop. */
        inline fun <T> attempt(block: () -> T): Result<T> = try {
            Result.success(block())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Result.failure(failure)
        }

        fun JsonObject.text(name: String): String = runCatching { get(name)?.jsonPrimitive?.contentOrNull }.getOrNull().orEmpty()
        fun JsonObject.number(name: String): Int? = text(name).toDoubleOrNull()?.toInt()?.takeIf { it > 0 }
        fun clock(seconds: Int) = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
    }
}
