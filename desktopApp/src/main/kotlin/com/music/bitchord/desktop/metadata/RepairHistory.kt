package com.music.bitchord.desktop.metadata

import com.music.bitchord.desktop.workspace.JsonLines
import java.nio.file.Path
import kotlinx.serialization.Serializable

/** One go at a set of files: a repair, or details written by hand. */
@Serializable
internal data class RepairRun(
    val at: Long,
    /** Written from the editor rather than worked out by a repair. */
    val byHand: Boolean,
    val place: String,
    val repaired: Int,
    val skipped: Int,
    val failed: Int,
    val stopped: Boolean = false,
    val bytes: Long = 0,
    val files: List<RunFile> = emptyList(),
    /** "undo" or "move" for those; empty for writing tags, as every entry before 1.22.17 is. */
    val kind: String = "",
) {
    val total get() = repaired + skipped + failed

    companion object {
        const val UNDO = "undo"
        const val MOVE = "move"
        /** Enough to look through; the counts are of everything. */
        const val MOST_FILES = 400

        fun of(at: Long, byHand: Boolean, place: String, results: List<RepairResult>, stopped: Boolean = false, bytes: Long = 0, kind: String = "") = RepairRun(
            at, byHand, place,
            results.count { it.outcome == Outcome.REPAIRED }, results.count { it.outcome == Outcome.SKIPPED }, results.count { it.outcome == Outcome.FAILED },
            stopped, bytes,
            // What changed or went wrong is what anyone would look for; what was passed over comes last.
            results.sortedBy { listOf(Outcome.FAILED, Outcome.REPAIRED, Outcome.SKIPPED).indexOf(it.outcome) }.take(MOST_FILES).map { RunFile(it.path.toString(), it.outcome.name, it.note) },
            kind,
        )
    }
}

@Serializable
internal data class RunFile(val path: String, val outcome: String, val note: String) {
    val name: String get() = path.substringAfterLast('\\').substringAfterLast('/')
    val result: Outcome get() = Outcome.entries.firstOrNull { it.name == outcome } ?: Outcome.SKIPPED
}

/** What the studio has done, kept on this computer only. */
internal class RepairHistory(file: Path? = JsonLines.place("repair-history.jsonl")) {
    private val lines = JsonLines(file, RepairRun.serializer(), MOST)
    fun read(): List<RepairRun> = lines.read()
    fun add(run: RepairRun) = lines.add(run)
    fun clear() = lines.clear()

    private companion object { const val MOST = 100 }
}
