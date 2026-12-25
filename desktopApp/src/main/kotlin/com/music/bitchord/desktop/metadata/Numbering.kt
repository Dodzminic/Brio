package com.music.bitchord.desktop.metadata

import java.nio.file.Path

private val DISC_FOLDER = Regex("""(?:^|[\s\-_(\[])(?:cd|dis[ck])\s*[-_#]?\s*0*(\d{1,2})(?:\D|$)""", RegexOption.IGNORE_CASE)
private val DIGITS = Regex("""\d+|\D+""")

/** Names as people count: "2" before "10". */
internal val byName: Comparator<String> = Comparator { one, two ->
    val first = DIGITS.findAll(one.lowercase()).map { it.value }.toList()
    val second = DIGITS.findAll(two.lowercase()).map { it.value }.toList()
    for (at in 0 until minOf(first.size, second.size)) {
        val a = first[at]
        val b = second[at]
        val order = if (a[0].isDigit() && b[0].isDigit()) a.toBigInteger().compareTo(b.toBigInteger()) else a.compareTo(b)
        if (order != 0) return@Comparator order
    }
    first.size - second.size
}

/** The disc a folder's name says it is: "CD1", "Disc 2", "Album (Disc 1)". */
internal fun discOf(folder: Path?): Int? = folder?.fileName?.toString()?.let { DISC_FOLDER.find(it) }?.groupValues?.get(1)?.toInt()?.takeIf { it > 0 }

/**
 * One album's [files] numbered in the order of their names, each disc from 1. A disc is what the folder
 * is called, or else what the file says; disc numbers are only written when there is more than one.
 */
internal fun numbered(files: List<TrackFile>): Map<Path, Map<TagField, String>> {
    val discs = files.groupBy { discOf(it.path.parent) ?: it.fields[TagField.DISC]?.toIntOrNull() ?: 1 }.toSortedMap()
    return buildMap {
        discs.forEach { (disc, songs) ->
            songs.sortedWith(compareBy(byName) { it.name }).forEachIndexed { at, song ->
                val said = mutableMapOf(TagField.TRACK to "${at + 1}", TagField.TRACK_TOTAL to "${songs.size}")
                if (discs.size > 1) { said[TagField.DISC] = "$disc"; said[TagField.DISC_TOTAL] = "${maxOf(discs.size, discs.lastKey())}" }
                put(song.path, said.filter { (field, value) -> song.fields[field] != value })
            }
        }
    }.filterValues { it.isNotEmpty() }
}
