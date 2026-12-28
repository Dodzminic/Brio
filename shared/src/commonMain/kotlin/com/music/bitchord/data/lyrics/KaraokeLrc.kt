package com.music.bitchord.data.lyrics

internal fun parseTimedLyrics(raw: String): List<LyricLine>? {
    val body = EnhancedLrc.decodeEntities(raw).trim()
    val lines = if (KaraokeLrc.looksLike(body)) KaraokeLrc.parse(body)
        else EnhancedLrc.parse(body).ifEmpty { LrcLib.parseLrc(body) }
    return lines.takeIf { result -> result.any { !it.isGap } }
}

internal fun plainLyricLines(raw: String): List<LyricLine>? =
    raw.lineSequence().map(String::trim).filter(String::isNotEmpty)
        .map { LyricLine(0L, EnhancedLrc.decodeEntities(it)) }.toList().takeIf { it.isNotEmpty() }

/** QQ/QRC and NetEase YRC: millisecond line and word ranges. */
object KaraokeLrc {
    private val LINE = Regex("""^\[(\d{1,8}),(\d{1,8})](.*)$""")
    private val PREFIX_WORD = Regex("""\((\d{1,8}),(\d{1,8})(?:,-?\d{1,8})?\)([^()]*)""")
    private val SUFFIX_WORD = Regex("""([^()]*)\((\d{1,8}),(\d{1,8})(?:,-?\d{1,8})?\)""")
    private val WORD_TIME = Regex("""\(\d{1,8},\d{1,8}(?:,-?\d{1,8})?\)""")
    private val CONTENT = Regex("""LyricContent\s*=\s*\"([^\"]*)\"""", RegexOption.IGNORE_CASE)

    fun looksLike(raw: String): Boolean = lyricContent(raw).lineSequence().any { line ->
        LINE.matchEntire(line.trim())?.groupValues?.get(3)?.let {
            PREFIX_WORD.containsMatchIn(it) || SUFFIX_WORD.containsMatchIn(it)
        } == true
    }

    fun parse(raw: String): List<LyricLine> {
        val rows = lyricContent(raw).lineSequence().mapNotNull { source ->
            val match = LINE.matchEntire(source.trim()) ?: return@mapNotNull null
            val lineStart = match.groupValues[1].toLong()
            val lineDuration = match.groupValues[2].toLong()
            val body = match.groupValues[3]
            // QRC and YRC stamp each syllable, and say which ones make a word
            // by leaving the space out between them — see [wordsFromRuns].
            val prefixed = wordsFromRuns(
                PREFIX_WORD.findAll(body).map { word ->
                    timedRun(word.groupValues[3], word.groupValues[1], word.groupValues[2])
                }.toList(),
            )
            val suffixed = wordsFromRuns(
                SUFFIX_WORD.findAll(body).map { word ->
                    timedRun(word.groupValues[1], word.groupValues[2], word.groupValues[3])
                }.toList(),
            )
            val words = if (prefixed.sumOf { it.text.length } >= suffixed.sumOf { it.text.length }) prefixed else suffixed
            if (words.isEmpty()) return@mapNotNull null
            LyricLine(
                timeMs = minOf(lineStart, words.first().startMs),
                text = EnhancedLrc.decodeEntities(body.replace(WORD_TIME, "")).trim(),
                words = words,
                sungUntilMs = (lineStart + lineDuration).takeIf { lineDuration > 0 },
            )
        }.filter { it.text.isNotEmpty() }.sortedBy { it.timeMs }.toList()
        return rows.withInstrumentalGaps()
    }

    private fun timedRun(text: String, start: String, duration: String): TimedRun {
        val startMs = start.toLong()
        return TimedRun(startMs, startMs + duration.toLong(), EnhancedLrc.decodeEntities(text))
    }

    private fun lyricContent(raw: String): String = CONTENT.find(raw)?.groupValues?.get(1)
        ?.replace("&quot;", "\"")?.replace("&apos;", "'")?.replace("&lt;", "<")
        ?.replace("&gt;", ">")?.replace("&amp;", "&") ?: raw
}
