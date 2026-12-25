package com.music.bitchord.desktop

import com.music.bitchord.data.model.Song
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** One listen. [at] is when it started, in milliseconds, or null where nobody wrote that down. */
internal data class DesktopPlay(val song: Song, val at: Long?, /** From the signed-in account, not this computer. */ val account: Boolean = false)

/** Plays that share a day, or the heading the account gave them. */
internal data class DesktopHistoryGroup(val title: String, val plays: List<DesktopPlay>)

/**
 * What was played on this computer and when, newest first. A line is added to a file for each play,
 * which costs the same however long the history is; versions before it simply do not look here.
 */
internal class DesktopPlayHistory(private val file: Path? = defaultFile()) {

    fun load(): List<DesktopPlay> = lines().asReversed().mapNotNull(::decode).take(KEEP)

    /** Call off the UI thread. */
    @Synchronized
    fun add(play: DesktopPlay) {
        val target = file ?: return
        runCatching {
            Files.writeString(target, encode(play) + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND)
            val all = lines()
            if (all.size > KEEP * 2) {
                val shorter = Files.createTempFile(target.parent, "plays", ".part")
                Files.write(shorter, all.takeLast(KEEP))
                Files.move(shorter, target, StandardCopyOption.REPLACE_EXISTING)
            }
        }.onFailure { DesktopTrackLog.log("history: could not note a play: ${it.message}") }
    }

    /** The same plays with their songs changed, for files that went to another place. */
    @Synchronized
    fun rewrite(change: (Song) -> Song) {
        val target = file ?: return
        runCatching {
            val old = lines()
            val new = old.map { line -> decode(line)?.let { play -> change(play.song).takeIf { it != play.song }?.let { encode(play.copy(song = it)) } } ?: line }
            if (new == old) return
            val part = Files.createTempFile(target.parent, "plays", ".part")
            Files.write(part, new)
            Files.move(part, target, StandardCopyOption.REPLACE_EXISTING)
        }.onFailure { DesktopTrackLog.log("history: plays were not updated: ${it.message}") }
    }

    private fun lines(): List<String> =
        file?.takeIf(Files::isRegularFile)?.let { runCatching { Files.readAllLines(it) }.getOrNull() }.orEmpty().filter(String::isNotBlank)

    private fun encode(play: DesktopPlay) = "${play.at ?: 0}\t${SongLine.encode(play.song)}"

    private fun decode(line: String): DesktopPlay? {
        val at = line.substringBefore('\t', "").toLongOrNull() ?: return null
        return SongLine.decode(line.substringAfter('\t'))?.let { DesktopPlay(it, at.takeIf { ms -> ms > 0 }) }
    }

    companion object {
        const val KEEP = 500

        private fun defaultFile(): Path? = runCatching {
            val state = System.getenv("XDG_STATE_HOME")?.takeIf(String::isNotBlank) ?: "${System.getProperty("user.home")}/.local/state"
            Files.createDirectories(Path.of(state, DesktopDataHome.FOLDER)).resolve("plays.tsv")
        }.getOrNull()
    }
}

internal const val HISTORY_TODAY = "Today"
internal const val HISTORY_YESTERDAY = "Yesterday"
internal const val HISTORY_EARLIER = "Earlier"
internal const val HISTORY_ACCOUNT = "On your YouTube Music account"

/**
 * The history page's groups. [local] carries times; [older] is what earlier versions kept, without
 * any, so it is only ever "Earlier". [account] is the signed-in history under the headings YouTube
 * gives it: its songs join the same day here, with a time only where this computer played them.
 */
internal fun historyGroups(
    local: List<DesktopPlay>,
    older: List<Song>,
    account: List<Pair<String, List<Song>>>,
    today: LocalDate,
    zone: ZoneId = ZoneId.systemDefault(),
): List<DesktopHistoryGroup> {
    fun dayOf(play: DesktopPlay) = play.at?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
    val byDay = local.sortedByDescending { it.at ?: 0L }.groupBy { play ->
        when (dayOf(play)) {
            today -> HISTORY_TODAY
            today.minusDays(1) -> HISTORY_YESTERDAY
            else -> HISTORY_EARLIER
        }
    }
    fun day(name: String): DesktopHistoryGroup {
        val here = byDay[name].orEmpty()
        val ids = here.mapTo(HashSet()) { it.song.videoId }
        val elsewhere = account.filter { it.first.equals(name, ignoreCase = true) }.flatMap { it.second }.filter { it.videoId !in ids }
        return DesktopHistoryGroup(name, here + elsewhere.map { DesktopPlay(it, null, account = true) })
    }
    val named = account.filterNot { it.first.equals(HISTORY_TODAY, true) || it.first.equals(HISTORY_YESTERDAY, true) }
        .map { (title, songs) -> DesktopHistoryGroup(title.ifBlank { HISTORY_ACCOUNT }, songs.map { DesktopPlay(it, null, account = true) }) }
    val seen = (named.flatMap { it.plays } + local).mapTo(HashSet()) { it.song.videoId }
    account.forEach { (_, songs) -> songs.forEach { seen += it.videoId } }
    val accountIds = named.flatMap { it.plays }.mapTo(HashSet()) { it.song.videoId }
    val before = byDay[HISTORY_EARLIER].orEmpty().filter { it.song.videoId !in accountIds } +
        older.filter { it.videoId !in seen }.map { DesktopPlay(it, null) }
    return (listOf(day(HISTORY_TODAY), day(HISTORY_YESTERDAY)) + named + DesktopHistoryGroup(HISTORY_EARLIER, before))
        .filter { it.plays.isNotEmpty() }
        // One heading, one group: the account may repeat a heading, or have an "Earlier" of its own.
        .groupBy { it.title }.map { (title, groups) -> DesktopHistoryGroup(title, groups.flatMap { it.plays }) }
}
