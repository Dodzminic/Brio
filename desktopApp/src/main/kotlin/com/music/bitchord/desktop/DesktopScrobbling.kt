package com.music.bitchord.desktop

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.Parameters
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import java.security.MessageDigest
import kotlin.math.min

/**
 * Scrobbling to Last.fm and ListenBrainz.
 *
 * The API key and shared secret are baked in at build time from
 * `local.properties`, as on Android; the session key and the ListenBrainz token
 * come from [DesktopScrobbleSettings], which is what signing in writes.
 */
object DesktopScrobbling {
    private const val LAST_FM_ENDPOINT = "https://ws.audioscrobbler.com/2.0/"
    private const val LISTENBRAINZ_ENDPOINT = "https://api.listenbrainz.org/1/submit-listens"

    private val client = HttpClient(CIO) {
        install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeSongId: String? = null
    private var activeStartedAtMs = 0L
    private var timerStartedAtMs = 0L
    private var remainingMs = 0L
    private var scrobbleJob: Job? = null
    private var scrobbled = false

    /** Whether this build can sign in at all — no key, no login. */
    val canSignInToLastFm: Boolean
        get() = apiKey != null && apiSecret != null

    /**
     * Whether this build carries BitChord's own Last.fm app credentials (a release
     * build does). Then signing in needs only the account; a build without them
     * asks the listener for their own key and secret as well.
     */
    val hasBuiltInLastFmKey: Boolean
        get() = (property("bitchord.lastfm.key") ?: env("BITCHORD_LASTFM_API_KEY")) != null &&
            (property("bitchord.lastfm.secret") ?: env("BITCHORD_LASTFM_API_SECRET")) != null

    val lastFmConfigured: Boolean
        get() = apiKey != null && apiSecret != null && sessionKey() != null &&
            DesktopScrobbleSettings.lastfmEnabled.value

    val listenBrainzConfigured: Boolean
        get() = listenBrainzToken() != null && DesktopScrobbleSettings.listenBrainzEnabled.value

    // A key the listener entered in Settings wins; a build that baked one in
    // (or ran with one in the environment) is the fallback, exactly as on
    // Android where AppSettings.lastfmApiKey falls back to BuildConfig.
    private val apiKey: String?
        get() = DesktopScrobbleSettings.lastfmApiKey.value.takeIf(String::isNotBlank)
            ?: property("bitchord.lastfm.key") ?: env("BITCHORD_LASTFM_API_KEY")

    private val apiSecret: String?
        get() = DesktopScrobbleSettings.lastfmApiSecret.value.takeIf(String::isNotBlank)
            ?: property("bitchord.lastfm.secret") ?: env("BITCHORD_LASTFM_API_SECRET")

    private fun sessionKey(): String? =
        DesktopScrobbleSettings.lastfmSessionKey.value.takeIf(String::isNotBlank)
            ?: env("BITCHORD_LASTFM_SESSION_KEY")

    private fun listenBrainzToken(): String? =
        DesktopScrobbleSettings.listenBrainzToken.value.takeIf(String::isNotBlank)
            ?: env("BITCHORD_LISTENBRAINZ_TOKEN")

    /**
     * Signs in with a username and password, the way Android's login alert
     * does: `auth.getMobileSession` trades them for a session key, and the
     * password is never stored.
     */
    suspend fun signInToLastFm(username: String, password: String): Result<String> = runCatching {
        val key = apiKey ?: error("This build has no Last.fm API key")
        val values = linkedMapOf(
            "api_key" to key,
            "method" to "auth.getMobileSession",
            "password" to password,
            "username" to username,
        )
        val body = postLastFm(values)
        val session = Json { ignoreUnknownKeys = true }
            .parseToJsonElement(body).jsonObject["session"]?.jsonObject
            ?: error("Last.fm did not return a session")
        val name = session["name"]?.jsonPrimitive?.contentOrNull ?: username
        val sessionKey = session["key"]?.jsonPrimitive?.contentOrNull
            ?: error("Last.fm did not return a session key")
        DesktopScrobbleSettings.signedInToLastfm(name, sessionKey)
        name
    }

    suspend fun updateNowPlaying(song: Song): Result<Unit> = runCatching {
        if (lastFmConfigured) updateLastFm(song)
        if (listenBrainzConfigured) submitListenBrainz(song, "playing_now", 0L, song.durationMillis(), 0L)
    }

    suspend fun scrobble(song: Song): Result<Unit> = runCatching {
        val timestamp = System.currentTimeMillis() / 1_000L
        if (lastFmConfigured) submitLastFm(song, timestamp)
        if (listenBrainzConfigured) submitListenBrainz(song, "single", activeStartedAtMs, song.durationMillis(), timestamp)
    }

    /** Mirrors Android's thresholded scrobble timer and pause/resume semantics. */
    @Synchronized
    fun onPlaybackStateChanged(state: DesktopPlaybackState) {
        val song = state.song ?: return
        if (song.videoId != activeSongId) {
            scrobbleJob?.cancel()
            activeSongId = song.videoId
            activeStartedAtMs = System.currentTimeMillis()
            timerStartedAtMs = 0L
            remainingMs = 0L
            scrobbled = false
        }
        if (!state.isPlaying) {
            pauseTimerLocked()
            return
        }
        if (remainingMs == 0L && !scrobbled) {
            val durationMs = state.durationMs.takeIf { it > 0 } ?: song.durationMillis()
            if (durationMs > DesktopScrobbleSettings.minDuration.value * 1_000L) {
                remainingMs = min(
                    (durationMs * DesktopScrobbleSettings.delayPercent.value).toLong(),
                    DesktopScrobbleSettings.delaySeconds.value * 1_000L,
                )
            }
        }
        if (remainingMs > 0L && scrobbleJob?.isActive != true) {
            timerStartedAtMs = System.currentTimeMillis()
            val id = song.videoId
            scrobbleJob = scope.launch {
                delay(remainingMs)
                val startedAt = synchronized(this@DesktopScrobbling) {
                    if (activeSongId != id || scrobbled) null
                    else {
                        scrobbled = true
                        remainingMs = 0L
                        timerStartedAtMs = 0L
                        activeStartedAtMs
                    }
                }
                // Both services on the one timer (half the track or the set minutes, whichever is
                // first), so a listen counts when it is skipped near the end, not only when it ends.
                // Its own job: a pause or the track ending cancels this timer, never a send under way.
                if (startedAt != null) scope.launch { send(song, startedAt, durationMs = song.durationMillis()) }
            }
        }
    }

    /** Sends a listen the timer had not sent yet, never a second one, and readies a replay of the same track. */
    fun onPlaybackEnded(song: Song) {
        val minDurationMs = DesktopScrobbleSettings.minDuration.value * 1_000L
        // Decided here, under the lock: the next track resets [scrobbled] as soon as it starts.
        val (startedAt, sendNow) = synchronized(this) {
            scrobbleJob?.cancel()
            timerStartedAtMs = 0L
            val startedAt = activeStartedAtMs.takeIf { activeSongId == song.videoId } ?: System.currentTimeMillis()
            // Ended before the timer fired (a track shorter than the timer's share): sent now, once.
            val sendNow = !scrobbled && song.durationMillis() > minDurationMs
            scrobbled = true
            // Forgotten, so Repeat One playing it again counts as a new listen.
            activeSongId = null
            startedAt to sendNow
        }
        if (sendNow) scope.launch { send(song, startedAt, song.durationMillis()) }
    }

    /** One listen to each service that is set up, stamped with when it started; one failing does not stop the other. */
    private suspend fun send(song: Song, startedAtMs: Long, durationMs: Long) {
        if (lastFmConfigured) {
            runCatching { submitLastFm(song, startedAtMs / 1_000L) }
                .onFailure { if (it is CancellationException) throw it; DesktopTrackLog.log("scrobble: Last.fm failed: ${it.message}") }
        }
        if (listenBrainzConfigured) {
            runCatching { submitListenBrainz(song, "single", startedAtMs, durationMs, startedAtMs / 1_000L) }
                .onFailure { if (it is CancellationException) throw it; DesktopTrackLog.log("scrobble: ListenBrainz failed: ${it.message}") }
        }
    }

    @Synchronized
    private fun pauseTimerLocked() {
        scrobbleJob?.cancel()
        scrobbleJob = null
        if (timerStartedAtMs != 0L) {
            remainingMs = (remainingMs - (System.currentTimeMillis() - timerStartedAtMs)).coerceAtLeast(0L)
            timerStartedAtMs = 0L
        }
    }

    private suspend fun updateLastFm(song: Song) {
        if (!DesktopScrobbleSettings.lastfmNowPlaying.value) return
        val values = linkedMapOf(
            "api_key" to apiKey!!,
            "artist" to song.artist.forLastFm(),
            "method" to "track.updateNowPlaying",
            "sk" to sessionKey()!!,
            "track" to song.title,
        )
        postLastFm(values)
    }

    private suspend fun submitLastFm(song: Song, timestamp: Long) {
        if (!DesktopScrobbleSettings.lastfmScrobble.value) return
        val values = linkedMapOf(
            "api_key" to apiKey!!,
            "artist" to song.artist.forLastFm(),
            "method" to "track.scrobble",
            "sk" to sessionKey()!!,
            "timestamp" to timestamp.toString(),
            "track" to song.title,
        )
        postLastFm(values)
    }

    private fun String.forLastFm(): String =
        if (DesktopScrobbleSettings.lastfmPrimaryArtistOnly.value) primaryArtist() else this

    private fun String.forListenBrainz(): String =
        if (DesktopScrobbleSettings.listenBrainzPrimaryArtistOnly.value) primaryArtist() else this

    private suspend fun postLastFm(values: Map<String, String>): String {
        val signed = values + ("api_sig" to sign(values)) + ("format" to "json")
        val response = client.submitForm(
            url = LAST_FM_ENDPOINT,
            formParameters = Parameters.build {
                signed.forEach { (key, value) -> append(key, value) }
            },
        )
        val body = response.bodyAsText()
        check(response.status.value in 200..299) {
            // Last.fm answers a wrong password with a 403 and a message worth
            // showing, so the body is what the login dialog reports.
            runCatching {
                Json { ignoreUnknownKeys = true }
                    .parseToJsonElement(body).jsonObject["message"]?.jsonPrimitive?.contentOrNull
            }.getOrNull() ?: "Last.fm returned HTTP ${response.status.value}"
        }
        return body
    }

    private suspend fun submitListenBrainz(
        song: Song,
        listenType: String,
        startMs: Long,
        durationMs: Long,
        timestamp: Long,
    ) {
        val isPlayingNow = listenType == "playing_now"
        val response = client.post(LISTENBRAINZ_ENDPOINT) {
            header("Authorization", "Token ${listenBrainzToken()!!}")
            contentType(ContentType.Application.Json)
            setBody(
                buildJsonObject {
                    put("listen_type", listenType)
                    putJsonArray("payload") {
                        add(
                            buildJsonObject {
                                if (!isPlayingNow) put("listened_at", timestamp)
                                putJsonObject("track_metadata") {
                                    put("artist_name", song.artist.forListenBrainz())
                                    put("track_name", song.title)
                                    song.albumName?.let { put("release_name", it) }
                                    putJsonObject("additional_info") {
                                        put("submission_client", "Brio")
                                        if (isPlayingNow) {
                                            put("position_ms", 0L)
                                            if (durationMs > 0) put("duration_ms", durationMs)
                                        } else {
                                            put("start_ms", startMs)
                                            put("end_ms", durationMs)
                                            if (durationMs > 0) put("duration_ms", durationMs)
                                        }
                                    }
                                }
                            },
                        )
                    }
                },
            )
        }
        check(response.status.value in 200..299) { "ListenBrainz returned HTTP ${response.status.value}" }
    }

    private fun sign(values: Map<String, String>): String {
        val input = values.toSortedMap().entries.joinToString(separator = "") { (key, value) -> "$key$value" }
        val digest = MessageDigest.getInstance("MD5")
            .digest((input + apiSecret!!).toByteArray())
        return digest.joinToString(separator = "") { "%02x".format(it) }
    }

    private fun env(name: String): String? = System.getenv(name)?.trim()?.takeIf(String::isNotBlank)

    private fun property(name: String): String? =
        System.getProperty(name)?.trim()?.takeIf(String::isNotBlank)

}
