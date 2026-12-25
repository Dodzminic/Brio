package com.music.bitchord.desktop.metadata

import java.nio.file.Path

/**
 * Something about a library worth looking at. [points] is what each song it touches costs out of that
 * song's hundred; those with none are only told of. A song without any of them is worth all hundred.
 */
internal enum class Finding(val label: String, val advice: String, val points: Int) {
    UNREADABLE("Files that could not be read", "They may be damaged, or in use just now. If one does not play, copy it again from where it came from.", 100),
    NO_TITLE("Without a title", "Repair can fill it from what Brio already knows, or type it in the editor.", 20),
    NO_ARTIST("Without an artist", "Repair can fill it from what Brio already knows, or type it in the editor.", 20),
    NO_ARTWORK("Without artwork", "Repair can add the cover, or choose a picture of your own in the editor.", 20),
    NO_ALBUM("Without an album", "Fine for a single. Fill it in if the song belongs to an album.", 5),
    SPLIT_ALBUM("Albums that players may split", "The songs name different album artists, or none while the artists differ. Give them all the same album artist.", 10),
    NO_NUMBER("Album songs without a track number", "Without it an album plays in the order of its titles. The editor can number them by file name.", 10),
    SAME_NUMBER("Album songs that share a number", "Often an album of several discs with no disc number. The editor can number the discs by folder.", 5),
    ARTIST_SPELLING("Artists written in more than one way", "Players list them as different artists. Choose one spelling and edit them together.", 5),
    ALBUM_SPELLING("Albums written in more than one way", "Players list them as different albums. Choose one spelling and edit them together.", 5),
    BIG_ARTWORK("Artwork some players cannot show", "Older car units and players want a plain JPEG of modest size. Repair can make one again smaller.", 0),
    WRONG_NAME("Files whose ending does not say what they are", "Windows and some players go by the ending. Organize Files gives them the right one.", 0),
    HARD_TO_PLAY("Formats older car units and players may not play", "Going by common limits, not by a test with your device. Your device's manual says what it takes.", 0),
    CANNOT_TAG("Files that cannot hold tags", "Brio can play them but nothing can be written into them.", 0),
}

/** One finding in one place: the whole library, or an album or a name with its own [about]. */
internal class Found(val kind: Finding, val files: List<TrackFile>, val groups: List<Pair<String, List<TrackFile>>> = emptyList())

internal class LibraryHealth(val songs: Int, val found: List<Found>) {
    /** What each finding took off the whole hundred. They and the score always add up. */
    val lost: Map<Finding, Double> = found.filter { it.kind.points > 0 }.associate { it.kind to it.files.size * it.kind.points.toDouble() / maxOf(1, songs) }
    val score: Int = (100 - lost.values.sum()).let { if (it > 99 && it < 100) 99 else Math.round(it).toInt() }.coerceIn(0, 100)

    companion object {
        fun of(files: List<TrackFile>): LibraryHealth {
            val (broken, sound) = files.partition { it.unread || it.container == AudioContainer.UNKNOWN || it.seconds == 0 }
            val tagged = sound.filter { it.container.writable || it.fields.isNotEmpty() }
            val found = mutableListOf<Found>()
            fun note(kind: Finding, songs: List<TrackFile>, groups: List<Pair<String, List<TrackFile>>> = emptyList()) { if (songs.isNotEmpty()) found += Found(kind, songs, groups) }
            fun grouped(kind: Finding, groups: List<Pair<String, List<TrackFile>>>) = note(kind, groups.flatMap { it.second }.distinctBy { it.path }, groups)

            note(Finding.UNREADABLE, broken)
            note(Finding.NO_TITLE, tagged.filter { TagField.TITLE !in it.fields })
            note(Finding.NO_ARTIST, tagged.filter { TagField.ARTIST !in it.fields })
            note(Finding.NO_ARTWORK, tagged.filter { it.limit == null && Issue.NO_ARTWORK in it.issues })
            note(Finding.NO_ALBUM, tagged.filter { TagField.ALBUM !in it.fields })

            // An album is what its folder, or its discs' common folder, and its name say together.
            val albums = tagged.filter { TagField.ALBUM in it.fields }
                .groupBy { (if (discOf(it.path.parent) != null) it.path.parent?.parent else it.path.parent) to plain(it.fields.getValue(TagField.ALBUM)) }
                .values.filter { it.size > 1 }
            fun named(songs: List<TrackFile>) = songs.first().fields.getValue(TagField.ALBUM)
            grouped(Finding.SPLIT_ALBUM, albums.filter { songs ->
                val by = songs.map { it.fields[TagField.ALBUM_ARTIST]?.let(::plain) }.toSet()
                by.size > 1 || by.single() == null && songs.map { plain(it.fields[TagField.ARTIST].orEmpty()) }.toSet().size > 1
            }.map { named(it) to it })
            // Some of an album's songs with numbers and some without is a gap; so is none at all.
            grouped(Finding.NO_NUMBER, albums.mapNotNull { songs -> songs.filter { TagField.TRACK !in it.fields }.takeIf { it.isNotEmpty() }?.let { named(songs) to it } })
            grouped(Finding.SAME_NUMBER, albums.mapNotNull { songs ->
                songs.filter { TagField.TRACK in it.fields }.groupBy { it.fields[TagField.DISC] to it.fields[TagField.TRACK]?.toIntOrNull() }.values
                    // Two copies of one song are for the duplicates page to tell.
                    .filter { same -> same.map { plain(it.title) }.toSet().size > 1 }.flatten().takeIf { it.isNotEmpty() }?.let { named(songs) to it }
            })
            grouped(Finding.ARTIST_SPELLING, spellings(tagged, listOf(TagField.ARTIST, TagField.ALBUM_ARTIST)))
            grouped(Finding.ALBUM_SPELLING, spellings(tagged, listOf(TagField.ALBUM)))
            note(Finding.BIG_ARTWORK, sound.filter { Issue.ARTWORK_FOR_NEW_PLAYERS in it.issues })
            note(Finding.WRONG_NAME, sound.filter { !it.container.fits(it.path) })
            grouped(Finding.HARD_TO_PLAY, sound.mapNotNull { file -> hardToPlay(file)?.let { it to file } }.groupBy({ it.first }, { it.second }).toList())
            note(Finding.CANNOT_TAG, sound.filter { !it.container.writable })
            return LibraryHealth(files.size, found)
        }

        /** Names that are one but for capitals, accents, spaces and points, under the way most songs write them. */
        private fun spellings(files: List<TrackFile>, fields: List<TagField>): List<Pair<String, List<TrackFile>>> =
            files.flatMap { file -> fields.mapNotNull { field -> file.fields[field]?.let { it.trim() to file } } }
                .groupBy { plain(it.first) }.filterKeys { it.isNotEmpty() }.values
                .mapNotNull { same ->
                    val ways = same.groupBy({ it.first }, { it.second }).entries.sortedByDescending { it.value.size }
                    // Only those that are not written the usual way need a change.
                    if (ways.size < 2) null else ways.joinToString("  ·  ") { it.key } to ways.drop(1).flatMap { it.value }.distinctBy { it.path }
                }

        /** Why an older player may refuse it, by what such players commonly state. Null when nothing speaks against it. */
        fun hardToPlay(file: TrackFile): String? = when {
            file.container in setOf(AudioContainer.OGG, AudioContainer.WEBM, AudioContainer.MATROSKA, AudioContainer.WAVPACK, AudioContainer.APE, AudioContainer.DSF, AudioContainer.DFF) -> file.container.label
            file.sound.codec == "alac" -> "ALAC"
            file.sound.sampleRate > 48_000 -> "%s kHz".format(java.util.Locale.ROOT, (file.sound.sampleRate / 1000.0).toString().removeSuffix(".0"))
            file.sound.bitDepth > 16 -> "${file.sound.bitDepth}-bit"
            else -> null
        }
    }
}

/** [text] without capitals, accents, spaces or points, in any alphabet, to tell names apart by. "&" and "and" are one. */
internal fun plain(text: String): String = java.text.Normalizer.normalize(text.lowercase().replace("&", " and "), java.text.Normalizer.Form.NFKD)
    .filter(Char::isLetterOrDigit).ifEmpty { text.trim().lowercase() }

internal enum class Sameness { FILE, SOUND, SONG }

/** Files that are one song more than once, and how sure that is. */
internal class DuplicateGroup(val sameness: Sameness, val files: List<TrackFile>) {
    val key: Path = files.minOf { it.path }
    /** What a second copy takes up. */
    val spare = files.sumOf { it.size } - files.maxOf { it.size }
}

internal object Duplicates {
    /** [progress] is told files looked into and files to look into. Reads only. */
    fun find(files: List<TrackFile>, cancelled: () -> Boolean, progress: (Int, Int) -> Unit): List<DuplicateGroup> {
        val found = mutableListOf<DuplicateGroup>()
        val hashes = files.groupBy { it.size }.values.filter { it.size > 1 }.flatten()
        // The length and rate alone put most of a library in some pair; its first packets then tell nearly all apart.
        val sounds = files.filter { (it.seconds ?: 0) > 0 }.groupBy { Triple(it.sound.codec, it.sound.sampleRate, it.seconds) }.values.filter { it.size > 1 }.flatten()
        val total = hashes.size + sounds.size
        var done = 0
        fun <K> by(all: List<TrackFile>, key: (TrackFile) -> K?): Map<K, List<TrackFile>> = all.mapNotNull { file ->
            if (cancelled()) throw java.util.concurrent.CancellationException()
            progress(done++, total)
            // One that cannot be read now is left out, not called different or the same.
            try { key(file)?.let { it to file } } catch (stop: java.util.concurrent.CancellationException) { throw stop } catch (_: Exception) { null }
        }.groupBy({ it.first }, { it.second }).filterValues { it.size > 1 }

        val same = by(hashes) { it.size to hash(it.path, cancelled) }.values.toList()
        same.forEach { found += DuplicateGroup(Sameness.FILE, it) }
        val stand = same.flatMap { it.drop(1) }.mapTo(HashSet()) { it.path }

        val alike = by(sounds.filter { it.path !in stand }) { AudioIdentity.of(it.path, cancelled, most = 60).fingerprint }.values.flatten()
        done = total - alike.size
        val sound = by(alike) { AudioIdentity.of(it.path, cancelled).let { id -> Triple(id.fingerprint, id.packets, id.channels) } }.values.toList()
        sound.forEach { found += DuplicateGroup(Sameness.SOUND, it) }

        val told = (same + sound).map { group -> group.mapTo(HashSet()) { it.path } }
        songs(files).forEach { group -> if (told.none { known -> group.all { it.path in known } }) found += DuplicateGroup(Sameness.SONG, group) }
        return found.sortedWith(compareBy<DuplicateGroup> { it.sameness }.thenByDescending { it.spare })
    }

    /** The same title, version and artist, and lengths within three seconds: likely one recording, never certain. */
    internal fun songs(files: List<TrackFile>): List<List<TrackFile>> = files
        .filter { TagField.TITLE in it.fields && TagField.ARTIST in it.fields && (it.seconds ?: 0) > 0 }
        .groupBy { file ->
            val artist = file.fields.getValue(TagField.ARTIST)
            val title = com.music.bitchord.desktop.DesktopTrackMatcher.parseTitle(file.title, artist)
            // The matcher knows Latin letters only; a title in others is compared whole.
            val latin = file.title.none { it.isLetter() && Character.UnicodeScript.of(it.code) != Character.UnicodeScript.LATIN }
            Triple(if (latin && title.core.isNotEmpty()) title.core else plain(file.title), title.versions, plain(artist.split(Regex("""\s*(?:,|;|\sfeat\.?\s|\sft\.?\s|&)\s*""", RegexOption.IGNORE_CASE)).first()))
        }.values.flatMap { same ->
            val near = mutableListOf<MutableList<TrackFile>>()
            same.sortedBy { it.seconds }.forEach { file -> near.lastOrNull()?.takeIf { file.seconds!! - it.first().seconds!! <= 3 }?.add(file) ?: near.add(mutableListOf(file)) }
            near.filter { it.size > 1 }
        }

    private fun hash(file: Path, cancelled: () -> Boolean): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        java.nio.file.Files.newInputStream(file).use { from ->
            val bytes = ByteArray(1 shl 17)
            while (true) {
                if (cancelled()) throw java.util.concurrent.CancellationException()
                val count = from.read(bytes)
                if (count < 0) break
                digest.update(bytes, 0, count)
            }
        }
        return digest.digest().hex()
    }
}
