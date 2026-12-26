package com.music.bitchord.desktop.connect

import com.music.bitchord.desktop.DesktopAddonException
import com.music.bitchord.desktop.DesktopAddonLimited
import com.music.bitchord.desktop.DesktopAddonNotFound
import com.music.bitchord.desktop.DesktopAddonRefused
import com.music.bitchord.desktop.DesktopPersistence
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.desktop.DesktopTrackLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

internal fun words(key: String, fallback: String) = DesktopStrings["bc_$key", fallback]

/** The server answered that the name, password or key is not right. */
internal class SourceSignIn(message: String) : DesktopAddonException(message)

/** The server knows who is asking and still says no. */
internal class SourceRefused(message: String) : DesktopAddonException(message)

internal enum class SourceState(private val key: String, private val fallback: String, private val help: String) {
    UNCHECKED("unchecked", "Connection not checked", "Brio has not spoken to this source since it started."),
    CHECKING("checking", "Checking…", ""),
    CONNECTED("connected", "Connected", ""),
    NO_MATCH("no_match", "No matching recording", "The source answered, but does not hold the last song it was asked for."),
    SIGN_IN("sign_in", "Authentication required", "The source did not accept the sign-in or the link. A link may have run out: get a new one from the source's own page, then use Edit."),
    REFUSED("refused", "Authorization refused", "The source does not allow Brio. Brio respects that and rests it. Ask whoever runs the source for access."),
    LIMITED("limited", "Rate limited", "The source asked for fewer requests. Brio waits as long as it was told to."),
    UNAVAILABLE("unavailable", "Temporarily unavailable", "The server could not be reached or had a fault. Check your internet connection, or try again later."),
    ;

    val label: String get() = words("state_$key", fallback)
    val advice: String get() = if (help.isEmpty()) "" else words("help_$key", help)
    val trouble: Boolean get() = this == SIGN_IN || this == REFUSED || this == LIMITED || this == UNAVAILABLE
}

/** What was last heard from one source. Times and delays are measured, never assumed. */
internal data class SourceHealth(
    val state: SourceState = SourceState.UNCHECKED,
    val latencyMs: Long? = null,
    val checkedAt: Long? = null,
    val lastOkAt: Long? = null,
    /** When a source that is rate limiting may be asked again. */
    val until: Long? = null,
)

/** The last word from every source, filled by the calls playback and the page make anyway. */
internal object SourceHealthBook {
    private const val KEY = "source_last_ok"
    private const val SAVE_EVERY_MS = 10 * 60_000L

    val all = MutableStateFlow<Map<String, SourceHealth>>(emptyMap())

    private val saved: MutableMap<String, Long> by lazy {
        java.util.concurrent.ConcurrentHashMap(
            DesktopPersistence().string(KEY).split(';').mapNotNull { entry ->
                val at = entry.substringAfterLast('=', "").toLongOrNull() ?: return@mapNotNull null
                entry.substringBeforeLast('=') to at
            }.toMap(),
        )
    }

    fun of(id: String): SourceHealth = all.value[id] ?: SourceHealth(lastOkAt = saved[id])

    fun troubled(id: String) = all.value[id]?.state?.trouble == true

    fun stateOf(failure: Throwable?): SourceState = when (failure) {
        // It answered; it just does not hold that song.
        null, is DesktopAddonNotFound -> SourceState.CONNECTED
        is SourceSignIn -> SourceState.SIGN_IN
        is DesktopAddonRefused -> if (failure.code == 401) SourceState.SIGN_IN else SourceState.REFUSED
        is SourceRefused -> SourceState.REFUSED
        is DesktopAddonLimited -> SourceState.LIMITED
        else -> SourceState.UNAVAILABLE
    }

    fun checking(id: String) = change(id) { it.copy(state = SourceState.CHECKING) }

    /** One finished call. A cancelled one says nothing about the source. */
    fun heard(id: String, failure: Throwable?, latencyMs: Long?) {
        if (failure is CancellationException) return
        val state = stateOf(failure)
        val now = System.currentTimeMillis()
        val ok = state == SourceState.CONNECTED
        change(id) {
            SourceHealth(state, if (ok) latencyMs ?: it.latencyMs else null, now, if (ok) now else it.lastOkAt, (failure as? DesktopAddonLimited)?.until)
        }
        if (ok) keep(id, now)
    }

    /** Whether the source that has just answered holds the song. */
    fun matched(id: String, found: Boolean) {
        val now = all.value[id]?.state ?: return
        if (now == SourceState.CONNECTED && !found) change(id) { it.copy(state = SourceState.NO_MATCH) }
        if (now == SourceState.NO_MATCH && found) change(id) { it.copy(state = SourceState.CONNECTED) }
    }

    fun forget(id: String) = all.update { it - id }

    private fun change(id: String, with: (SourceHealth) -> SourceHealth) = all.update { it + (id to with(it[id] ?: SourceHealth(lastOkAt = saved[id]))) }

    private fun keep(id: String, now: Long) {
        if (now - (saved[id] ?: 0L) < SAVE_EVERY_MS) return
        val persistence = DesktopPersistence()
        val known = persistence.sourceConfigs().map { it.id }.toSet()
        // An address only being tried out in the editor leaves no trace.
        if (id !in known) return
        saved[id] = now
        saved.keys.retainAll(known)
        persistence.saveString(KEY, saved.entries.joinToString(";") { "${it.key}=${it.value}" })
    }
}

/** What each source last said, for a bug report: no address, no key, no account name. */
internal object ConnectionReport {
    fun lines(sources: List<com.music.bitchord.desktop.DesktopSourceConfig>, health: (String) -> SourceHealth = SourceHealthBook::of): List<String> =
        sources.mapIndexed { index, source ->
            val heard = health(source.id)
            listOfNotNull(
                "${index + 1}. ${source.label.ifBlank { source.kind.label }}",
                source.kind.name,
                if (source.enabled) "on" else "off",
                heard.state.name,
                heard.latencyMs?.let { "$it ms" },
                heard.checkedAt?.let { "checked ${Instant.ofEpochMilli(it)}" },
                heard.lastOkAt?.let { "last answered ${Instant.ofEpochMilli(it)}" },
                "not encrypted".takeIf { source.baseUrl.startsWith("http://", ignoreCase = true) },
            ).joinToString(" | ").let(DesktopTrackLog::redact)
        }

    fun export(sources: List<com.music.bitchord.desktop.DesktopSourceConfig>): Path? = runCatching {
        val folder = Path.of(System.getProperty("user.home"), "Downloads").also { Files.createDirectories(it) }
        val file = folder.resolve("Brio-connections-${LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))}.txt")
        Files.write(file, listOf("Brio connections, ${LocalDateTime.now()}", "Metered connection: ${DesktopConnection.state.value}") + lines(sources))
        file
    }.getOrNull()
}
