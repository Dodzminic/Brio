package com.music.bitchord.desktop.refined

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.DesktopDownloadManager
import com.music.bitchord.desktop.DesktopFolderPicker
import com.music.bitchord.desktop.DesktopLocalMusic
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.desktop.metadata.DuplicateGroup
import com.music.bitchord.desktop.metadata.FilePattern
import com.music.bitchord.desktop.metadata.Finding
import com.music.bitchord.desktop.metadata.Found
import com.music.bitchord.desktop.metadata.Issue
import com.music.bitchord.desktop.metadata.LibraryHealth
import com.music.bitchord.desktop.metadata.LyricsKind
import com.music.bitchord.desktop.metadata.MetadataStudio
import com.music.bitchord.desktop.metadata.Move
import com.music.bitchord.desktop.metadata.Organiser
import com.music.bitchord.desktop.metadata.Sameness
import com.music.bitchord.desktop.metadata.TagField
import com.music.bitchord.desktop.metadata.TrackFile
import com.music.bitchord.desktop.resolve.clock
import java.nio.file.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun m(key: String, text: String) = DesktopStrings["md_$key", text]
private fun name(kind: Finding) = m("find_${kind.name.lowercase()}", kind.label)

// ── Library health ──────────────────────────────────────────────────────────

/** The score, and in the same numbers what it was taken off for. */
@Composable
internal fun HealthCard(health: LibraryHealth) {
    val tokens = LocalBrioTokens.current
    Row(Modifier.fillMaxWidth().brioCard(tokens.shapeLarge).padding(horizontal = 20.dp, vertical = 16.dp), Arrangement.spacedBy(28.dp), Alignment.CenterVertically) {
        Column {
            Row {
                Text("${health.score}", Modifier.alignByBaseline(), color = if (health.score >= 90) tokens.good else if (health.score >= 60) tokens.care else tokens.danger, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                Text(" / 100", Modifier.alignByBaseline(), color = tokens.textDim, style = MaterialTheme.typography.bodyMedium)
            }
            Text(m("health", "Library health"), color = tokens.textSoft, style = MaterialTheme.typography.bodyMedium)
        }
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            val lost = health.lost.entries.sortedByDescending { it.value }
            if (lost.isEmpty()) Text(m("health_full", "Every song has what players need to show and sort it."), color = tokens.textSoft, style = MaterialTheme.typography.bodySmall)
            lost.take(4).forEach { (kind, points) ->
                Text("−%.1f  ".format(points) + name(kind).lowercase(), color = tokens.textSoft, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (lost.size > 4) Text("−%.1f  ".format(lost.drop(4).sumOf { it.value }) + m("health_rest", "for the rest below"), color = tokens.textSoft, style = MaterialTheme.typography.bodySmall)
            Text(m("health_how", "Every song starts at 100 and loses points only for what is listed. Dates, genres and lyrics are optional and cost nothing."), color = tokens.textDim, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** One finding: what it is, what to do, and on a click where it is. */
@Composable
internal fun FindingRow(studio: MetadataStudio, found: Found) {
    val tokens = LocalBrioTokens.current
    var open by remember(found.kind) { mutableStateOf(false) }
    val title = name(found.kind)
    Column(Modifier.fillMaxWidth().padding(horizontal = tokens.gutter - 10.dp).animateContentSize(brioSpec(BrioMotion.TAB))) {
        Row(
            Modifier.fillMaxWidth().then(if (found.groups.isEmpty()) Modifier else Modifier.brioClick(tokens.shape, pressScale = 0.995f) { open = !open }).padding(horizontal = 10.dp, vertical = 8.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
        ) {
            Text("%,d".format(found.files.size), Modifier.width(56.dp), color = if (found.kind.points > 0) tokens.care else tokens.textSoft, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Column(Modifier.weight(1f)) {
                Text(title, color = tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text(m("advice_${found.kind.name.lowercase()}", found.kind.advice), color = tokens.textDim, style = MaterialTheme.typography.bodySmall)
            }
            BrioButton(m("show", "Show"), { studio.showFiles(found.files, title) }, enabled = !studio.busy)
            if (found.groups.isNotEmpty()) Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, Modifier.size(18.dp), tint = tokens.textDim)
        }
        if (open) {
            found.groups.take(GROUPS).forEach { (about, files) ->
                Row(Modifier.fillMaxWidth().padding(start = 70.dp).brioClick(tokens.shape, pressScale = 0.995f) { if (!studio.busy) studio.showFiles(files, about) }.padding(horizontal = 10.dp, vertical = 6.dp), Arrangement.spacedBy(12.dp)) {
                    Text(about, Modifier.weight(1f), color = tokens.textSoft, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(MetadataStudio.count(files.size), color = tokens.textDim, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (found.groups.size > GROUPS) Text(m("and_more", "and %d more").format(found.groups.size - GROUPS), Modifier.padding(start = 80.dp, top = 4.dp, bottom = 8.dp), color = tokens.textDim, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private const val GROUPS = 40

/** Changes being taken back or files being moved, and how the last of it went. */
@Composable
internal fun Turning(studio: MetadataStudio) {
    val tokens = LocalBrioTokens.current
    val turning = studio.turning
    if (turning != null) Row(Modifier.padding(horizontal = tokens.gutter, vertical = 8.dp).fillMaxWidth().brioCard(tokens.shapeLarge).padding(horizontal = 18.dp, vertical = 14.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
            Text(m("turning", "%1\$,d of %2\$,d").format(turning.first, turning.second), color = tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            BrioProgress(if (turning.second == 0) null else turning.first.toFloat() / turning.second, Modifier.fillMaxWidth())
        }
        BrioButton(m("stop", "Stop"), studio::stopTurning)
    } else studio.undoNote?.let { Text(it, Modifier.padding(horizontal = tokens.gutter, vertical = 8.dp), color = tokens.textSoft, style = MaterialTheme.typography.bodyMedium) }
}

// ── Duplicates ──────────────────────────────────────────────────────────────

@Composable
internal fun MetadataDuplicates(studio: MetadataStudio, bottom: Dp) {
    val tokens = LocalBrioTokens.current
    LaunchedEffect(studio, studio.owned) { studio.checkLibrary() }
    val groups = studio.duplicates
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottom + 24.dp)) {
        item("head") {
            PageHeading(m("duplicates", "Duplicates"), subtitle = m("duplicates_detail", "The same song more than once. Brio only shows them; it never deletes a file")) {
                if (studio.comparing != null) BrioButton(m("stop", "Stop"), studio::stopComparing)
                else BrioButton(if (groups == null) m("look_duplicates", "Look for duplicates") else m("look_again", "Look again"), studio::findDuplicates, icon = Icons.Rounded.Search, primary = groups == null, enabled = studio.all != null)
            }
        }
        val comparing = studio.comparing ?: studio.checking
        when {
            comparing != null -> item("work") {
                Column(Modifier.padding(horizontal = tokens.gutter, vertical = 12.dp).fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                    Text(if (studio.comparing != null) m("comparing", "Comparing %1\$,d of %2\$,d").format(comparing.first, comparing.second) else m("reading", "Reading %1\$,d of %2\$,d").format(comparing.first, comparing.second), color = tokens.textSoft, style = MaterialTheme.typography.bodyMedium)
                    BrioProgress(if (comparing.second == 0) null else comparing.first.toFloat() / comparing.second, Modifier.fillMaxWidth())
                }
            }
            groups == null -> item("why") {
                BrioMessage(Icons.Rounded.LibraryMusic, m("duplicates_how", "Three ways to be the same"), m("duplicates_how_detail", "Files that are the same byte for byte, files with the same sound but other tags, and songs whose title, artist and length agree. The last kind may still be different recordings."))
            }
            groups.isEmpty() -> item("none") { BrioMessage(Icons.Rounded.Check, m("no_duplicates", "No duplicates found")) }
            else -> Sameness.entries.forEach { sameness ->
                val some = groups.filter { it.sameness == sameness }
                if (some.isNotEmpty()) {
                    item("kind:$sameness") {
                        val (title, detail) = when (sameness) {
                            Sameness.FILE -> m("same_file", "The same file") to m("same_file_detail", "Identical to the last byte")
                            Sameness.SOUND -> m("same_sound", "The same sound") to m("same_sound_detail", "Every packet of sound is identical; only tags, artwork or the name differ")
                            Sameness.SONG -> m("same_song", "Possibly the same recording") to m("same_song_detail", "Title, artist and length agree. Listen before you decide")
                        }
                        SectionHead("$title  ·  ${some.size}", subtitle = detail)
                    }
                    items(some, { "$sameness:${it.key}" }, { "group" }) { DuplicateCard(studio, it) }
                }
            }
        }
    }
}

@Composable
private fun DuplicateCard(studio: MetadataStudio, group: DuplicateGroup) {
    val tokens = LocalBrioTokens.current
    Column(Modifier.padding(horizontal = tokens.gutter, vertical = 5.dp).fillMaxWidth().brioCard(tokens.shapeLarge).padding(vertical = 8.dp)) {
        group.files.take(COPIES).forEach { file ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                FileCover(file, 42.dp)
                Column(Modifier.weight(1f)) {
                    Text(listOfNotNull(file.title, file.fields[TagField.ARTIST]).joinToString(" — "), color = tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(tail(file.path), color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Column(Modifier.weight(0.9f)) {
                    Text(listOfNotNull(soundText(file).ifEmpty { file.container.label }, rate(file), file.seconds?.let(::clock), sizeText(file.size)).joinToString(" · "), color = tokens.textSoft, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(
                            file.fields[TagField.ALBUM] ?: m("issue_no_album", Issue.NO_ALBUM.label),
                            if (file.wantsArtwork) m("issue_no_artwork", Issue.NO_ARTWORK.label) else file.cover?.label,
                            lyricsText(file.lyrics).takeIf { file.lyrics != LyricsKind.NONE },
                        ).joinToString(" · "),
                        color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                BrioIconButton(Icons.Rounded.FolderOpen, DesktopStrings["d_show_in_folder", "Show in folder"], { DesktopLocalMusic.showInFolder(file.path) })
            }
        }
        if (group.files.size > COPIES) Text(m("and_more", "and %d more").format(group.files.size - COPIES), Modifier.padding(start = 68.dp, top = 4.dp, bottom = 6.dp), color = tokens.textDim, style = MaterialTheme.typography.bodySmall)
    }
}

private const val COPIES = 12

/** The end of a long path, which is what tells two files apart. */
private fun tail(path: Path): String = if (path.nameCount <= 4) path.toString() else "…\\" + path.subpath(path.nameCount - 3, path.nameCount)

/** What the file averages over its whole length, artwork and all; nothing where the length is not known. */
private fun rate(file: TrackFile): String? = file.seconds?.takeIf { it > 0 }?.let { "~${file.size * 8 / 1000 / it} kbps" }

// ── Organize files ──────────────────────────────────────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MetadataOrganise(studio: MetadataStudio, bottom: Dp) {
    val tokens = LocalBrioTokens.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(studio, studio.owned) { studio.checkLibrary() }
    LaunchedEffect(studio) { studio.undoNote = null }
    var pattern by remember { mutableStateOf(studio.filePattern) }
    var left by remember { mutableStateOf<Set<Path>>(emptySet()) }
    var asking by remember { mutableStateOf(false) }
    val root = studio.organiseRoot
    val roots = remember(root) { if (root != null) listOf(root) else (DesktopLocalMusic.roots() + DesktopDownloadManager.folder()).sortedByDescending { it.nameCount } }
    val files = if (root == null) studio.all else studio.organiseFiles
    val trouble = remember(pattern) { Organiser.troubleWith(pattern) }
    // Worked out again for every letter typed would ask the drive about every file each time.
    val plan by produceState<List<Move>?>(null, files, pattern, root) {
        value = null
        delay(250)
        if (files != null && trouble == null) value = withContext(Dispatchers.IO) {
            Organiser.plan(files, pattern) { file -> roots.firstOrNull { file.startsWith(it) } }
        }
    }
    val moving = remember(plan) { plan.orEmpty().filter { it.trouble == null && it.from != it.to } }
    val stuck = remember(plan) { plan.orEmpty().filter { it.trouble != null } }
    val go = moving.filter { it.from !in left }
    Column(Modifier.fillMaxSize().padding(bottom = bottom + 12.dp)) {
        PageHeading(m("organise", "Organize Files"), subtitle = m("organise_detail", "Names files after their tags and puts them in folders. Playlists, likes and history follow them"))
        Turning(studio)
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = tokens.gutter), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(8.dp)) {
            BrioDropdown(
                root?.toString() ?: m("all_music", "All your music"),
                listOf(
                    BrioMenuEntry.Item(m("all_music", "All your music"), selected = root == null) { studio.organiseIn(null) },
                    BrioMenuEntry.Item(m("one_folder", "One folder or drive…"), Icons.Rounded.CreateNewFolder) {
                        scope.launch { DesktopFolderPicker.pick(m("pick_folder", "Choose the folder to organize"), many = false).firstOrNull()?.let(studio::organiseIn) }
                    },
                ),
                alignEnd = false,
            )
            val ready = FilePattern.entries.firstOrNull { it.text == pattern }
            BrioDropdown(
                ready?.let { m("pattern_${it.name.lowercase()}", it.label) } ?: m("pattern_own", "Your own pattern"),
                FilePattern.entries.map { one -> BrioMenuEntry.Item(m("pattern_${one.name.lowercase()}", one.label), selected = one == ready) { pattern = one.text; studio.filePattern = one.text } },
                alignEnd = false,
            )
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = tokens.gutter, vertical = 10.dp), Arrangement.spacedBy(4.dp)) {
            TextBox(pattern, { pattern = it.take(300); if (Organiser.troubleWith(pattern) == null) studio.filePattern = pattern }, m("pattern", "Pattern"), Modifier.fillMaxWidth(), enabled = !studio.busy)
            Text(trouble ?: m("pattern_help", "Words: %s. A part in [ ] is left out when it would be empty; / starts a folder.").format(Organiser.WORDS.joinToString(" ") { "{$it}" }), color = if (trouble != null) tokens.danger else tokens.textDim, style = MaterialTheme.typography.bodySmall)
        }
        when {
            trouble != null -> Column(Modifier.weight(1f)) {}
            plan == null -> Column(Modifier.weight(1f)) { BrioProgress(null, Modifier.padding(horizontal = tokens.gutter, vertical = 14.dp).fillMaxWidth()) }
            moving.isEmpty() && stuck.isEmpty() -> Column(Modifier.weight(1f)) { BrioMessage(Icons.Rounded.Check, if (files.isNullOrEmpty()) m("no_music", "No music files yet") else m("in_place", "Every file already has this name and place")) }
            else -> LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = tokens.gutter - 10.dp)) {
                items(moving, { it.from.toString() }, { "move" }) { move ->
                    val top = roots.firstOrNull { move.from.startsWith(it) }
                    fun short(path: Path) = if (top != null && path.startsWith(top)) top.relativize(path).toString() else path.toString()
                    Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 5.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                        Tick(if (move.from in left) ToggleableState.Off else ToggleableState.On, move.file.name) { left = if (move.from in left) left.minusElement(move.from) else left.plusElement(move.from) }
                        Text(short(move.from), Modifier.weight(1f), color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.StartEllipsis)
                        Column(Modifier.weight(1f)) {
                            Text(short(move.to), color = if (move.from in left) tokens.textDim else tokens.text, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.StartEllipsis)
                            move.note?.let { Text(it, color = tokens.care, style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
                items(stuck, { "stuck:${it.from}" }, { "stuck" }) { move ->
                    Row(Modifier.fillMaxWidth().padding(start = 42.dp, end = 2.dp, top = 5.dp, bottom = 5.dp), Arrangement.spacedBy(10.dp)) {
                        Text(tail(move.from), Modifier.weight(1f), color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.StartEllipsis)
                        Text(move.trouble.orEmpty(), Modifier.weight(1f), color = tokens.care, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = tokens.gutter).padding(top = 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Text(
                listOfNotNull(
                    m("n_stay", "%s stay where they are").format(MetadataStudio.count(plan.orEmpty().size - moving.size)).takeIf { plan != null && plan!!.size > moving.size },
                    m("organise_promise", "No file is ever written over, and it can be undone in Repair History."),
                ).joinToString(" · "),
                Modifier.weight(1f), color = tokens.textDim, style = MaterialTheme.typography.bodySmall,
            )
            BrioButton(m("move_n", "Move %s").format(MetadataStudio.count(go.size)), { asking = true }, icon = Icons.Rounded.DriveFileMove, primary = true, enabled = go.isNotEmpty() && !studio.busy)
        }
    }
    if (asking) BrioConfirm(
        m("move_title", "Move %s?").format(MetadataStudio.count(go.size)),
        m("move_detail", "They get the names and folders shown. Other programs that remember the old places will not find them there."),
        m("move_go", "Move them"), { studio.organise(go, root?.toString() ?: m("all_music", "All your music")); left = emptySet() },
    ) { asking = false }
}
