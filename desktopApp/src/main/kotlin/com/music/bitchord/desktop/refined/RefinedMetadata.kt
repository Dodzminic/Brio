package com.music.bitchord.desktop.refined

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.components.brioVerticalScroll
import com.music.bitchord.desktop.DesktopFileDrop
import com.music.bitchord.desktop.DesktopFolderPicker
import com.music.bitchord.desktop.DesktopKeys
import com.music.bitchord.desktop.DesktopLocalArtwork
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.desktop.metadata.ArtworkProfile
import com.music.bitchord.desktop.metadata.AudioContainer
import com.music.bitchord.desktop.metadata.CoverChange
import com.music.bitchord.desktop.metadata.CoverInfo
import com.music.bitchord.desktop.metadata.Issue
import com.music.bitchord.desktop.metadata.LyricsKind
import com.music.bitchord.desktop.metadata.MetadataStudio
import com.music.bitchord.desktop.metadata.Outcome
import com.music.bitchord.desktop.metadata.Proposal
import com.music.bitchord.desktop.metadata.RepairNetwork
import com.music.bitchord.desktop.metadata.RepairOptions
import com.music.bitchord.desktop.metadata.RepairPlanner
import com.music.bitchord.desktop.metadata.StudioFilter
import com.music.bitchord.desktop.metadata.StudioPage
import com.music.bitchord.desktop.metadata.TagField
import com.music.bitchord.desktop.metadata.TrackFile
import com.music.bitchord.ui.icons.BitChordIcons
import java.nio.file.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image as SkiaImage

private fun t(key: String, text: String) = DesktopStrings["md_$key", text]
private fun name(field: TagField) = t("field_${field.name.lowercase()}", field.label)

/** Good and take-care, readable on dark and light alike; what failed uses the look's own red. */
internal val BrioTokens.good get() = if (light) Color(0xFF1E7A4B) else Color(0xFF7FCFA2)
internal val BrioTokens.care get() = if (light) Color(0xFF8A5A00) else Color(0xFFE6BE72)

/** Where any menu finds the studio; the app fills it in. */
internal object MetadataStudioHost {
    var studio: MetadataStudio? = null
}

/** The Metadata Studio: what music files say about themselves, put right in one place. */
@Composable
internal fun MetadataStudioDialog(studio: MetadataStudio) {
    if (!studio.open) return
    DialogShell({ studio.open = false }, 1240.dp, tall = true, wavesAway = studio.draft.isEmpty && !studio.saving) { close -> StudioBody(studio, close) }
}

/** The studio in whatever holds it: a window, which has [close], or Brio Metadata's own page. */
@Composable
internal fun ColumnScope.StudioBody(studio: MetadataStudio, close: (() -> Unit)?) {
    DisposableEffect(studio) {
        DesktopKeys.dropStudio = studio::dropped
        onDispose { DesktopKeys.dropStudio = null }
    }
    val pages: @Composable () -> Unit = {
        Crossfade(studio.page, animationSpec = brioSpec(BrioMotion.TAB), label = "studio") { page ->
            when (page) {
                StudioPage.FILES -> FilesPage(studio)
                StudioPage.REPAIR -> RepairPage(studio)
                StudioPage.WORKING, StudioPage.RESULTS -> ResultsPage(studio, close != null)
            }
        }
    }
    Header(studio, close)
    // A window of its own needs its own place to drop on; the page has the app's.
    Box(Modifier.weight(1f).fillMaxWidth().padding(top = 14.dp)) { if (close != null) DesktopFileDrop({ DesktopKeys.playFiles(it) }) { pages() } else pages() }
}

@Composable
private fun Header(studio: MetadataStudio, close: (() -> Unit)?) {
    val tokens = LocalBrioTokens.current
    val scope = rememberCoroutineScope()
    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        if (studio.page != StudioPage.FILES && studio.page != StudioPage.WORKING) {
            BrioIconButton(Icons.AutoMirrored.Rounded.ArrowBack, DesktopStrings["back", "Back"], studio::backToFiles)
        }
        Column(Modifier.weight(1f)) {
            Text(
                when (studio.page) {
                    StudioPage.FILES -> if (close == null) t("songs", "Songs") else t("title", "Metadata Studio")
                    StudioPage.REPAIR -> t("repair", "Repair Metadata & Artwork")
                    StudioPage.WORKING -> t("repairing", "Repairing")
                    StudioPage.RESULTS -> if (studio.stopped) t("stopped", "Repair stopped") else t("done", "Repair finished")
                },
                color = tokens.text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
            )
            Text(studio.source?.label.orEmpty(), color = tokens.textDim, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (studio.page == StudioPage.FILES) {
            BrioDropdown(
                t("source", "Look in"),
                listOf(
                    BrioMenuEntry.Item(t("all_music", "All your music"), BitChordIcons.Library, onClick = studio::showEverything),
                    BrioMenuEntry.Item(DesktopStrings["downloads", "Downloads"], BitChordIcons.Download, onClick = studio::showDownloads),
                    BrioMenuEntry.Item(DesktopStrings["local_music", "Local Music"], BitChordIcons.MusicNote, onClick = studio::showLibrary),
                    BrioMenuEntry.Divider,
                    BrioMenuEntry.Item(t("folders", "Folders or a USB drive…"), Icons.Rounded.CreateNewFolder) {
                        scope.launch {
                            DesktopFolderPicker.pick(t("pick_folders", "Choose folders to check"), many = true).takeIf { it.isNotEmpty() }?.let(studio::showFolders)
                        }
                    },
                ),
                icon = Icons.Rounded.Folder,
            )
            BrioIconButton(Icons.Rounded.Refresh, t("rescan", "Read the files again"), studio::rescan, enabled = studio.scanning == null && studio.source != null)
        }
        if (close != null) BrioIconButton(Icons.Rounded.Close, DesktopStrings["close", "Close"], close)
    }
}

// ── The files ───────────────────────────────────────────────────────────────

@Composable
private fun FilesPage(studio: MetadataStudio) {
    val tokens = LocalBrioTokens.current
    val shown = remember(studio.files, studio.filter, studio.query) { studio.shown }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val editor = studio.editing.isNotEmpty()
        val side = maxWidth >= 860.dp
        Row(Modifier.fillMaxSize()) {
            if (side || !editor) Column(Modifier.weight(1f).fillMaxHeight()) {
                Summary(studio)
                Toolbar(studio, shown)
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        studio.scanning != null -> Scanning(studio)
                        studio.files.isEmpty() -> BrioMessage(BitChordIcons.MusicNote, t("nothing", "No music files here"), t("nothing_detail", "Choose another place above, or drop folders on this window."))
                        shown.isEmpty() -> BrioMessage(Icons.Rounded.Check, t("none_match", "Nothing to show"), t("none_match_detail", "No file matches this filter."))
                        else -> LazyColumn(Modifier.fillMaxSize(), studio.scroll, PaddingValues(start = 14.dp, end = 14.dp, bottom = 12.dp)) {
                            items(shown, { it.path.toString() }, { "file" }) { FileRow(studio, it, roomy = !editor) }
                        }
                    }
                }
                FilesFooter(studio, shown)
            }
            if (editor) {
                if (side) Box(Modifier.fillMaxHeight().width(1.dp).background(tokens.edge))
                Editor(studio, if (side) Modifier.width(400.dp) else Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun Summary(studio: MetadataStudio) {
    val tokens = LocalBrioTokens.current
    val files = studio.files
    val counts = remember(files) { listOf(files.size, files.count { it.wantsArtwork }, files.count { it.wantsDetails }) }
    if (studio.scanning != null || files.isEmpty()) return
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 12.dp), Arrangement.spacedBy(22.dp)) {
        listOf(
            (if (files.size == 1) t("count_file", "file") else t("count_files", "files")) to tokens.text,
            t("count_artwork", "without artwork") to if (counts[1] > 0) tokens.care else tokens.good,
            t("count_details", "with missing details") to if (counts[2] > 0) tokens.care else tokens.good,
        ).forEachIndexed { at, (label, ink) ->
            Row {
                Text("%,d".format(counts[at]), Modifier.alignByBaseline(), color = ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(" $label", Modifier.alignByBaseline(), color = tokens.textDim, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
            }
        }
    }
}

@Composable
private fun Toolbar(studio: MetadataStudio, shown: List<TrackFile>) {
    if (studio.scanning != null || studio.files.isEmpty()) return
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        val paths = shown.map { it.path }
        Tick(
            when { paths.isEmpty() || paths.none { it in studio.ticked } -> ToggleableState.Off; studio.ticked.containsAll(paths) -> ToggleableState.On; else -> ToggleableState.Indeterminate },
            DesktopStrings["d_select_all", "Select all"],
        ) { studio.tickAll(paths) }
        BrioSearchField(studio.query, { studio.query = it }, t("search", "Search these files"), Modifier.weight(1f))
        val label: (StudioFilter) -> String = { t("filter_${it.key}", it.label) }
        BrioDropdown(label(studio.filter), brioChoices(StudioFilter.entries, studio.filter, label) { studio.filter = it })
    }
}

@Composable
private fun Scanning(studio: MetadataStudio) {
    val tokens = LocalBrioTokens.current
    val (done, total) = studio.scanning ?: return
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 28.dp), Arrangement.spacedBy(10.dp)) {
        Text(if (total == 0) t("looking", "Looking for music files…") else t("reading", "Reading %1\$,d of %2\$,d").format(done, total), color = tokens.textSoft, style = MaterialTheme.typography.bodyMedium)
        BrioProgress(if (total == 0) null else done.toFloat() / total, Modifier.fillMaxWidth())
    }
}

@Composable
internal fun Tick(state: ToggleableState, label: String, onClick: () -> Unit) {
    val tokens = LocalBrioTokens.current
    val shape = RoundedCornerShape(5.dp)
    val on = state != ToggleableState.Off
    Box(Modifier.size(30.dp).brioClick(CircleShape, onClick = onClick).semantics { contentDescription = label; role = Role.Checkbox; toggleableState = state }, Alignment.Center) {
        Box(Modifier.size(17.dp).clip(shape).background(if (on) tokens.accent else Color.Transparent).border(1.5.dp, if (on) tokens.accent else tokens.textDim.copy(alpha = 0.7f), shape), Alignment.Center) {
            if (on) Icon(if (state == ToggleableState.On) Icons.Rounded.Check else Icons.Rounded.Remove, null, tint = tokens.onAccent, modifier = Modifier.size(13.dp))
        }
    }
}

/** A file's own cover; nothing stands in for one that is not in it. */
@Composable
internal fun FileCover(file: TrackFile, size: Dp) {
    val url by produceState<String?>(null, file) {
        value = if (file.wantsArtwork) null else withContext(Dispatchers.IO) { DesktopLocalArtwork.urlFor(file.path, file.size, file.modified) }
    }
    BrioCover(url, Modifier.size(size).clip(LocalBrioTokens.current.shape), px = 96)
}

@Composable
private fun FileRow(studio: MetadataStudio, file: TrackFile, roomy: Boolean) {
    val tokens = LocalBrioTokens.current
    val ticked = file.path in studio.ticked
    val chosen = ticked || studio.ticked.isEmpty() && studio.focused == file.path
    Row(
        Modifier.fillMaxWidth().height(54.dp).brioClick(tokens.shape, pressScale = 0.995f) { if (studio.ticked.isNotEmpty()) studio.tick(file.path) else studio.focus(file.path) }
            .background(if (chosen) tokens.selected else Color.Transparent).padding(start = 8.dp, end = 14.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Tick(if (ticked) ToggleableState.On else ToggleableState.Off, DesktopStrings["d_select", "Select"]) { studio.tick(file.path) }
        FileCover(file, 38.dp)
        Column(Modifier.weight(1.25f)) {
            Text(file.title, color = tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(file.fields[TagField.ARTIST], file.fields[TagField.ALBUM]).joinToString(" · ").ifEmpty { file.name },
                color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (roomy) Text(file.container.label, Modifier.width(92.dp), color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val (line, ink) = status(file, tokens)
        Text(line, Modifier.weight(0.9f), color = ink, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

private fun status(file: TrackFile, tokens: BrioTokens): Pair<String, Color> {
    val told = file.issues.filter { it.artwork || it.details }
    // A date, or a number outside an album, is nothing a song needs to be complete.
    val rare = file.issues.filter { it == Issue.ARTWORK_FOR_NEW_PLAYERS || it == Issue.WRONG_NAME }
    return when {
        file.limit != null -> t("limited", "Cannot be changed") to tokens.textDim
        // Naming every one of them says no more than this does.
        told.count { it.details } > 2 -> listOfNotNull(told.firstOrNull { it.artwork }?.let { t("issue_${it.name.lowercase()}", it.label) }, t("no_details", "Most details missing")).joinToString(" · ") to tokens.care
        told.isNotEmpty() -> told.joinToString(" · ") { t("issue_${it.name.lowercase()}", it.label) } to tokens.care
        rare.isNotEmpty() -> rare.joinToString(" · ") { t("issue_${it.name.lowercase()}", it.label) } to tokens.textDim
        else -> t("complete", "Complete") to tokens.good
    }
}

@Composable
private fun FilesFooter(studio: MetadataStudio, shown: List<TrackFile>) {
    val tokens = LocalBrioTokens.current
    if (studio.files.isEmpty() || studio.scanning != null) return
    val some = studio.ticked.isNotEmpty()
    val chosen = if (some) studio.files.filter { it.path in studio.ticked } else shown
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Text(
            when {
                some -> DesktopStrings["d_n_selected", "%d selected"].format(studio.ticked.size)
                studio.skipped.isNotEmpty() -> t("unread", "%s could not be read").format(MetadataStudio.count(studio.skipped.size))
                else -> t("tick_hint", "Tick files to work on some of them")
            },
            Modifier.weight(1f), color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        BrioButton(
            if (some || chosen.size == 1) t("repair_selected", "Repair %s").format(MetadataStudio.count(chosen.size)) else t("repair_all", "Repair all %s").format(MetadataStudio.count(chosen.size)),
            { studio.startRepair(chosen) }, icon = Icons.Rounded.AutoFixHigh, primary = true, enabled = chosen.isNotEmpty(),
        )
    }
}

// ── The editor ──────────────────────────────────────────────────────────────

@Composable
private fun Editor(studio: MetadataStudio, modifier: Modifier) {
    val tokens = LocalBrioTokens.current
    val songs = studio.editing
    val one = songs.singleOrNull()
    val limit = songs.firstNotNullOfOrNull { it.limit }.takeIf { songs.all { it.limit != null } }
    Column(modifier.fillMaxHeight()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (one != null) t("edit", "Edit details") else t("edit_many", "Edit %s together").format(MetadataStudio.count(songs.size)), color = tokens.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    one?.name ?: t("edit_many_detail", "Only the fields you change are written. Titles and track numbers stay each song's own."),
                    color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            BrioIconButton(Icons.Rounded.Close, t("close_editor", "Close the editor"), studio::closeEditor, enabled = !studio.saving)
        }
        Column(Modifier.weight(1f).fillMaxWidth().brioVerticalScroll().padding(horizontal = 20.dp, vertical = 14.dp), Arrangement.spacedBy(12.dp)) {
            if (limit != null) Note(limit, tokens.care)
            if (studio.reviewing) Review(studio, songs) else {
                CoverEditor(studio, songs, enabled = limit == null)
                val fields = if (one != null) TagField.entries else MetadataStudio.SHARED
                listOf(TagField.TITLE, TagField.ARTIST, TagField.ALBUM, TagField.ALBUM_ARTIST).filter { it in fields }.forEach { FieldBox(studio, songs, it, limit == null, Modifier.fillMaxWidth()) }
                listOf(
                    listOf(TagField.DATE, TagField.GENRE), listOf(TagField.TRACK, TagField.TRACK_TOTAL),
                    listOf(TagField.DISC, TagField.DISC_TOTAL), listOf(TagField.COMPOSER, TagField.ISRC),
                ).map { pair -> pair.filter { it in fields } }.filter { it.isNotEmpty() }.forEach { pair ->
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) { pair.forEach { FieldBox(studio, songs, it, limit == null, Modifier.weight(1f)) } }
                }
                if (one != null) LyricsBox(studio, one, limit == null)
                else if (limit == null) {
                    QuietAction(t("number", "Number them by file name"), studio::number)
                    if (studio.draft.each.isNotEmpty() && onlyNumbers(studio)) Note(t("numbered", "%s will be numbered in the order of their file names, each disc on its own").format(MetadataStudio.count(studio.draft.each.size)), tokens.textSoft)
                }
                one?.let { Text(listOfNotNull(it.container.label.takeIf { label -> !soundText(it).startsWith(label) }, soundText(it).ifEmpty { null }, it.path.parent?.toString()).joinToString(" · "), color = tokens.textDim, style = MaterialTheme.typography.bodySmall) }
            }
        }
        studio.savedNote?.let { Note(it, if (studio.draft.isEmpty) tokens.good else tokens.danger, Modifier.padding(horizontal = 20.dp).padding(bottom = 4.dp)) }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 10.dp), Arrangement.spacedBy(10.dp, Alignment.End), Alignment.CenterVertically) {
            if (studio.reviewing) {
                BrioButton(DesktopStrings["back", "Back"], { studio.reviewing = false })
                BrioButton(t("write", "Write to %s").format(MetadataStudio.count(songs.size)), studio::save, primary = true)
            } else {
                BrioButton(t("revert", "Revert"), studio::revert, enabled = !studio.draft.isEmpty && !studio.saving)
                BrioButton(if (studio.saving) t("saving", "Writing…") else t("review", "Review changes"), { studio.savedNote = null; studio.reviewing = true }, primary = true, enabled = !studio.draft.isEmpty && !studio.saving && limit == null)
            }
        }
    }
}

@Composable
private fun Note(text: String, ink: Color, modifier: Modifier = Modifier) = Text(text, modifier, color = ink, style = MaterialTheme.typography.bodySmall)

/** Songs whose changes are listed before more are asked for. */
private const val SONGS_SHOWN = 20
private fun onlyNumbers(studio: MetadataStudio) = studio.draft.each.values.all { said -> said.keys.all { it == TagField.TRACK || it == TagField.DISC } }

/** Every change by name, and in how many files, before any of it is written. */
@Composable
private fun ColumnScope.Review(studio: MetadataStudio, songs: List<TrackFile>) {
    val tokens = LocalBrioTokens.current
    Text(t("review_line", "This is what will be written in %s:").format(MetadataStudio.count(songs.size)), color = tokens.textSoft, style = MaterialTheme.typography.bodyMedium)
    studio.draft.fields.forEach { (field, value) ->
        val before = if (field == TagField.LYRICS) listOf(songs.first().lyrics.let { if (it == LyricsKind.NONE) "" else lyricsText(it) }) else songs.map { it.fields[field].orEmpty() }.distinct()
        Change(name(field), if (before.size > 1) t("different", "Different in each file") else before.single(), if (field == TagField.LYRICS && value.isNotBlank()) lyricsText(LyricsKind.of(value)) + "\n" + value.trim().lines().take(3).joinToString("\n") else value.trim(), onLeave = { studio.leaveOut(field) })
    }
    var shown by remember { mutableStateOf(SONGS_SHOWN) }
    if (!onlyNumbers(studio)) {
        val changed = songs.filter { it.path in studio.draft.each }
        changed.take(shown).forEach { song ->
            Text(song.name, color = tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            studio.draft.each[song.path].orEmpty().forEach { (field, value) -> Change(name(field), song.fields[field].orEmpty(), value, onLeave = { studio.leaveOut(song.path, field) }) }
        }
        if (changed.size > shown) QuietAction(t("show_more", "Show %d more").format(changed.size - shown)) { shown += SONGS_SHOWN }
    } else if (studio.draft.each.isNotEmpty()) Change(
        t("numbers", "Track and disc numbers"), t("different", "Different in each file"),
        songs.take(4).joinToString("\n") { song -> studio.draft.each[song.path].orEmpty().let { said -> listOfNotNull((said[TagField.DISC] ?: song.fields[TagField.DISC]), said[TagField.TRACK] ?: song.fields[TagField.TRACK]).joinToString("-") } + "  " + song.name } + if (songs.size > 4) "\n…" else "",
        onLeave = studio::leaveNumbers,
    )
    when (studio.draft.cover) {
        is CoverChange.Put -> Text(t("review_cover", "New artwork, in place of what is there"), color = tokens.text, style = MaterialTheme.typography.bodyMedium)
        CoverChange.Remove -> Text(t("review_no_cover", "The artwork is taken out"), color = tokens.danger, style = MaterialTheme.typography.bodyMedium)
        CoverChange.Keep -> Unit
    }
}

/** One thing as it is and as it would be, side by side. */
@Composable
private fun Change(label: String, before: String, after: String, kept: Boolean = false, onLeave: (() -> Unit)? = null) {
    val tokens = LocalBrioTokens.current
    Row(Modifier.fillMaxWidth().clip(tokens.shape).background(tokens.tile).padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, color = tokens.textDim, style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(before.ifEmpty { t("empty", "Empty") }, Modifier.weight(1f), color = if (kept) tokens.text else tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 4, overflow = TextOverflow.Ellipsis)
                Text(after.ifEmpty { t("taken_out", "Taken out") }, Modifier.weight(1f), color = if (kept) tokens.textDim else if (after.isEmpty()) tokens.danger else tokens.text, style = MaterialTheme.typography.bodySmall, fontWeight = if (kept) null else FontWeight.Medium, maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
        }
        if (onLeave != null) BrioIconButton(if (kept) Icons.Rounded.Check else Icons.Rounded.Close, (if (kept) t("do_change", "Change it after all: %s") else t("leave_out", "Leave as it is: %s")).format(label), onLeave)
    }
}

internal fun lyricsText(kind: LyricsKind) = when (kind) {
    LyricsKind.NONE -> t("lyrics_none", "No lyrics")
    LyricsKind.PLAIN -> t("lyrics_plain", "Lyrics without times")
    LyricsKind.TIMED -> t("lyrics_timed", "Timed lyrics")
}

/** "FLAC · 24-bit · 96 kHz", from the file's own header; empty when it does not say. */
internal fun soundText(file: TrackFile): String = with(file.sound) {
    listOfNotNull(codec.uppercase().ifEmpty { null }, bitDepth.takeIf { it > 0 }?.let { "$it-bit" }, sampleRate.takeIf { it > 0 }?.let { (it / 1000.0).toString().removeSuffix(".0") + " kHz" }).joinToString(" · ")
}

/** The words inside one file, timed or not, as they stand in it. */
@Composable
private fun LyricsBox(studio: MetadataStudio, file: TrackFile, enabled: Boolean) {
    val tokens = LocalBrioTokens.current
    val now by produceState<String?>(null, file) { value = studio.lyricsOf(file) }
    val was = now ?: return
    val typed = studio.draft.fields[TagField.LYRICS]
    TextBox(
        typed ?: was, { studio.set(TagField.LYRICS, it.take(200_000), was) }, name(TagField.LYRICS), Modifier.fillMaxWidth(), changed = typed != null, enabled = enabled && !studio.saving, lines = 7,
        hint = if (typed != null) t("will_be_empty", "Will be taken out") else t("lyrics_hint", "Plain lines, or timed ones such as [00:12.50]"),
    )
    if ((typed ?: was).isNotBlank()) Text(lyricsText(LyricsKind.of(typed ?: was)), color = tokens.textDim, style = MaterialTheme.typography.bodySmall)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CoverEditor(studio: MetadataStudio, songs: List<TrackFile>, enabled: Boolean) {
    val tokens = LocalBrioTokens.current
    val scope = rememberCoroutineScope()
    val one = songs.singleOrNull()
    val change = studio.draft.cover
    val bytes by produceState<ByteArray?>(null, one?.path, one?.modified, change) {
        value = when (change) {
            is CoverChange.Put -> change.bytes
            CoverChange.Remove -> null
            CoverChange.Keep -> one?.let { withContext(Dispatchers.IO) { RepairPlanner.coverOf(it.path) } }
        }
    }
    val saved by produceState<ByteArray?>(null, one?.path) { value = one?.let { studio.savedCover(it) } }
    val picture by produceState<ImageBitmap?>(null, bytes) {
        value = bytes?.let { withContext(Dispatchers.Default) { runCatching { SkiaImage.makeFromEncoded(ArtworkProfile.COMPATIBLE.prepare(it)!!).toComposeImageBitmap() }.getOrNull() } }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(124.dp).clip(tokens.shapeLarge).background(tokens.raised).border(1.dp, tokens.edge, tokens.shapeLarge), Alignment.Center) {
            picture?.let { androidx.compose.foundation.Image(it, t("cover", "Artwork"), Modifier.fillMaxSize()) }
                ?: Icon(Icons.Rounded.Image, null, tint = tokens.textDim, modifier = Modifier.size(30.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                when {
                    change == CoverChange.Remove -> t("cover_going", "Artwork will be taken out")
                    bytes != null -> CoverInfo.of(bytes!!).label
                    one == null -> t("cover_many", "One picture for all %s").format(MetadataStudio.count(songs.size))
                    else -> t("cover_none", "No artwork in this file")
                },
                color = tokens.textSoft, style = MaterialTheme.typography.bodySmall,
            )
            Text(t("cover_drop", "Choose a picture, or drop one here"), color = tokens.textDim, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(4.dp))
            if (enabled) FlowRow(Modifier.offset(x = (-10).dp)) {
                QuietAction(t("choose_picture", "Choose picture…")) { scope.launch { DesktopFolderPicker.picture(t("pick_picture", "Choose the artwork"))?.let(studio::useImage) } }
                saved?.takeIf { !it.contentEquals(bytes) }?.let { QuietAction(t("restore_picture", "Use Brio's saved artwork")) { studio.setCover(CoverChange.Put(it)) } }
                if (songs.any { Issue.NO_ARTWORK !in it.issues } && change != CoverChange.Remove) QuietAction(t("remove_picture", "Remove artwork")) { studio.setCover(CoverChange.Remove) }
                if (change != CoverChange.Keep) QuietAction(t("keep_picture", "Keep as it was")) { studio.setCover(CoverChange.Keep) }
            }
        }
    }
}

@Composable
private fun FieldBox(studio: MetadataStudio, songs: List<TrackFile>, field: TagField, enabled: Boolean, modifier: Modifier) {
    val before = songs.map { it.fields[field].orEmpty() }.distinct()
    val typed = studio.draft.fields[field]
    val value = typed ?: before.singleOrNull().orEmpty()
    val number = field in NUMBERS
    TextBox(
        value, { text -> studio.set(field, if (number) text.filter(Char::isDigit).take(4) else text.take(500)) }, name(field), modifier, changed = typed != null, enabled = enabled && !studio.saving,
        hint = if (typed != null) t("will_be_empty", "Will be taken out") else if (before.size > 1) t("different", "Different in each file") else if (field == TagField.DATE) t("date_hint", "2008 or 2008-05-19") else "",
    )
}

/** A field with its name above it; more than one of [lines] makes it a page to write on. */
@Composable
internal fun TextBox(value: String, onValue: (String) -> Unit, label: String, modifier: Modifier = Modifier, changed: Boolean = false, enabled: Boolean = true, lines: Int = 1, hint: String = "") {
    val tokens = LocalBrioTokens.current
    var focused by remember { mutableStateOf(false) }
    Column(modifier) {
        Text(label, Modifier.padding(bottom = 4.dp), color = if (changed) tokens.accent else tokens.textDim, style = MaterialTheme.typography.labelMedium)
        BasicTextField(
            value, onValue,
            Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.semantics { contentDescription = label },
            enabled = enabled,
            singleLine = lines == 1,
            maxLines = lines,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = tokens.text),
            cursorBrush = SolidColor(tokens.accent),
            decorationBox = { inner ->
                Box(
                    Modifier.fillMaxWidth().then(if (lines == 1) Modifier.height(36.dp) else Modifier).clip(tokens.shape).background(tokens.raised.copy(alpha = if (focused) 0.95f else 0.55f))
                        .border(1.dp, if (focused) tokens.textDim else tokens.edge, tokens.shape).padding(horizontal = 11.dp, vertical = if (lines == 1) 0.dp else 9.dp),
                    if (lines == 1) Alignment.CenterStart else Alignment.TopStart,
                ) {
                    if (value.isEmpty()) Text(hint, color = tokens.textDim.copy(alpha = 0.75f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    inner()
                }
            },
        )
    }
}

private val NUMBERS = setOf(TagField.TRACK, TagField.TRACK_TOTAL, TagField.DISC, TagField.DISC_TOTAL)

// ── The repair ──────────────────────────────────────────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RepairPage(studio: MetadataStudio) {
    val tokens = LocalBrioTokens.current
    val options = studio.options
    var asking by remember { mutableStateOf<Path?>(null) }
    fun with(
        profile: ArtworkProfile = options.profile, network: RepairNetwork = options.network, preserve: Boolean = options.preserve,
        redraw: Boolean = options.redraw, folderArt: Boolean = options.folderArt, webm: Boolean = options.convertWebm,
    ) = studio.choose(RepairOptions(profile, network, preserve, redraw, folderArt, webm))
    val all = studio.proposals
    val ready = remember(all, options) { studio.ready }
    val look = all.count { it.needsLookup }
    val asks = all.count { it.asks }
    Column(Modifier.fillMaxSize()) {
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 24.dp), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(8.dp)) {
            BrioDropdown(t("artwork_is", "Artwork: %s").format(t("profile_${options.profile.name.lowercase()}", options.profile.label)), brioChoices(ArtworkProfile.entries, options.profile, { t("profile_${it.name.lowercase()}", it.label) }) { with(profile = it) }, alignEnd = false)
            if (options.profile == ArtworkProfile.CUSTOM) {
                fun size(px: Int, kb: Int) { studio.customCover(px, kb); with(profile = ArtworkProfile.CUSTOM) }
                val (px, kb) = ArtworkProfile.customPx to ArtworkProfile.customKb
                BrioDropdown(t("up_to_px", "Up to %d px").format(px), brioChoices(ArtworkProfile.SIZES, px, { "$it × $it" }) { size(it, kb) }, alignEnd = false)
                BrioDropdown(t("up_to_kb", "Up to %d KB").format(kb), brioChoices(ArtworkProfile.WEIGHTS, kb, { "$it KB" }) { size(px, it) }, alignEnd = false)
            }
            BrioDropdown(t("network_is", "Internet: %s").format(t("network_${options.network.name.lowercase()}", options.network.label)), brioChoices(RepairNetwork.entries, options.network, { t("network_${it.name.lowercase()}", it.label) }) { with(network = it) }, alignEnd = false)
            BrioDropdown(
                t("more_choices", "More choices"),
                listOf(
                    BrioMenuEntry.Item(t("only_missing", "Only fill in what is missing"), selected = options.preserve, keepOpen = true) { with(preserve = !options.preserve) },
                    BrioMenuEntry.Item(t("redraw", "Also remake artwork older players may skip"), selected = options.redraw, keepOpen = true) { with(redraw = !options.redraw) },
                    BrioMenuEntry.Item(t("folder_art", "Also save cover.jpg in album folders"), selected = options.folderArt, keepOpen = true) { with(folderArt = !options.folderArt) },
                    BrioMenuEntry.Item(t("webm", "Also make an Ogg copy of each WebM"), selected = options.convertWebm, keepOpen = true) { with(webm = !options.convertWebm) },
                ),
                alignEnd = false,
            )
        }
        Text(
            t("profile_detail_${options.profile.name.lowercase()}", options.profile.detail) + ". " + t("network_detail_${options.network.name.lowercase()}", options.network.detail) + ".",
            Modifier.padding(horizontal = 24.dp).padding(top = 8.dp), color = tokens.textDim, style = MaterialTheme.typography.bodySmall,
        )
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp).animateContentSize(brioSpec(BrioMotion.TAB)), Arrangement.spacedBy(6.dp)) {
            val planning = studio.planning
            if (planning != null) {
                Text(t("working_out", "Working out what can be repaired… %1\$,d of %2\$,d").format(planning.first, planning.second), color = tokens.textSoft, style = MaterialTheme.typography.bodyMedium)
                BrioProgress(if (planning.second == 0) null else planning.first.toFloat() / planning.second, Modifier.fillMaxWidth())
            } else {
                Text(
                    listOfNotNull(
                        t("ready", "%s ready to repair").format(MetadataStudio.count(ready.size)),
                        t("asks", "%s waiting for your choice").format(MetadataStudio.count(asks)).takeIf { asks > 0 },
                        t("need_look", "%s could be completed online").format(MetadataStudio.count(look)).takeIf { look > 0 },
                    ).joinToString(" · "),
                    color = tokens.textSoft, style = MaterialTheme.typography.bodyMedium,
                )
                studio.trouble?.let { Note(it, tokens.care) }
                if (look > 0 && options.network != RepairNetwork.CACHE_ONLY) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        t("estimate", "Looking those up uses about %1\$s of data. This is an estimate, and it takes about %2\$s.").format(sizeText(studio.estimate()), minutes(look)),
                        Modifier.weight(1f), color = tokens.textDim, style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.width(10.dp))
                    BrioButton(t("look_up", "Look up online"), studio::lookUp, icon = BitChordIcons.Search)
                }
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 14.dp)) {
            items(all, { it.file.path.toString() }, { "proposal" }) { ProposalRow(studio, it, options) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Text(t("promise", "Only tags and artwork are written. The sound of every file is checked before it is replaced."), Modifier.weight(1f), color = tokens.textDim, style = MaterialTheme.typography.bodySmall)
            if (studio.planning != null) BrioButton(t("stop", "Stop"), studio::stopPlanning)
            else BrioButton(DesktopStrings["cancel", "Cancel"], studio::backToFiles)
            BrioButton(
                t("repair_n", "Repair %s").format(MetadataStudio.count(ready.size)),
                { val drive = studio.source?.wholeDrive; if (drive != null) asking = drive else studio.repair() },
                icon = Icons.Rounded.AutoFixHigh, primary = true, enabled = ready.isNotEmpty() && studio.planning == null,
            )
        }
    }
    asking?.let { drive ->
        BrioConfirm(
            t("whole_drive", "Repair music all over %s?").format(drive),
            t("whole_drive_detail", "You chose a whole drive. %s on it will get new tags and artwork. Nothing else on the drive is touched.").format(MetadataStudio.count(ready.size)),
            t("repair_n", "Repair %s").format(MetadataStudio.count(ready.size)),
            studio::repair,
        ) { asking = null }
    }
}

private fun minutes(lookups: Int): String = (lookups * 3.5).toInt().let { if (it < 60) DesktopStrings["md_seconds", "%d seconds"].format(maxOf(5, it)) else DesktopStrings["md_minutes", "%d minutes"].format((it + 59) / 60) }

@Composable
private fun ProposalRow(studio: MetadataStudio, job: Proposal, options: RepairOptions) {
    val tokens = LocalBrioTokens.current
    val changes = remember(job, options) { job.changes(options.preserve) }
    val webm = job.file.container == AudioContainer.WEBM && options.convertWebm
    val works = job.hasWork || webm
    var open by remember(job.file.path) { mutableStateOf(false) }
    val every = remember(job, options) { job.changes(options.preserve, all = true) }
    val picture = job.bringsCover && options.embedCover && (job.cover != null || job.file.wantsArtwork)
    Column(Modifier.fillMaxWidth().animateContentSize(brioSpec(BrioMotion.TAB))) {
    Row(Modifier.fillMaxWidth().height(58.dp).then(if (every.isEmpty() && !picture) Modifier else Modifier.brioClick(tokens.shape, pressScale = 0.995f) { open = !open }).padding(horizontal = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        FileCover(job.file, 38.dp)
        Column(Modifier.weight(1f)) {
            Text(changes[TagField.TITLE]?.first ?: job.file.title, color = if (works || job.asks) tokens.text else tokens.textDim, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(job.file.name, color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(Modifier.weight(1.1f)) {
            val adds = listOfNotNull((if (null in job.left) null else job.cover ?: job.chosen?.coverUrl?.takeIf { options.embedCover && job.file.wantsArtwork && options.network != RepairNetwork.CACHE_ONLY })?.let { t("artwork", "artwork") }) + changes.keys.filter { it != TagField.TRACK_TOTAL && it != TagField.DISC_TOTAL }.map { name(it).lowercase() }
            Text(
                when {
                    job.file.limit != null && !webm -> job.file.limit
                    works -> t("adds", "Adds %s").format(adds.joinToString(", ").ifEmpty { t("a_copy", "an Ogg copy") })
                    job.asks -> t("which", "Which release is it from?")
                    job.needsLookup -> t("needs_look", "Not known on this computer")
                    !job.file.wantsArtwork && !job.file.wantsDetails -> t("complete", "Complete")
                    else -> t("not_found", "Nothing certain was found")
                },
                color = if (works) tokens.good else if (job.asks) tokens.care else tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            val from = (listOfNotNull(job.cover?.origin) + changes.values.map { it.second }).distinct()
            if (works && from.isNotEmpty()) Text(t("from", "From: %s").format(from.joinToString(", ") { t("origin_${it.name.lowercase()}", it.label) }), color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (job.candidates.isNotEmpty()) BrioDropdown(
            job.chosen?.album?.ifEmpty { job.chosen.fields[TagField.TITLE].orEmpty() }?.let { if (it.length > 22) it.take(21) + "…" else it } ?: t("choose", "Choose"),
            job.candidates.map { one ->
                BrioMenuEntry.Item(
                    listOfNotNull(one.fields[TagField.TITLE], one.album.ifEmpty { null }).joinToString(" — "),
                    about = listOfNotNull(one.fields[TagField.ARTIST], one.fields[TagField.DATE]?.take(4), one.seconds?.let { "%d:%02d".format(it / 60, it % 60) }).joinToString(" · "),
                    selected = one === job.chosen,
                ) { studio.pick(job, one) }
            } + listOf(BrioMenuEntry.Divider, BrioMenuEntry.Item(t("none_of_these", "None of these"), Icons.Rounded.Close) { studio.pick(job, null) }),
        )
    }
    if (open) Column(Modifier.fillMaxWidth().padding(start = 60.dp, end = 10.dp, bottom = 12.dp), Arrangement.spacedBy(6.dp)) {
        every.forEach { (field, said) -> Change(name(field), job.file.fields[field].orEmpty(), said.first, kept = field in job.left) { studio.leave(job, field) } }
        if (picture) Change(t("cover", "Artwork"), job.file.cover?.label.orEmpty(), t("new_cover", "New artwork"), kept = null in job.left) { studio.leave(job, null) }
    }
    }
}

@Composable
private fun ResultsPage(studio: MetadataStudio, inWindow: Boolean) {
    val tokens = LocalBrioTokens.current
    val results = studio.results
    val working = studio.page == StudioPage.WORKING
    val counts = Outcome.entries.associateWith { outcome -> results.count { it.outcome == outcome } }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 12.dp), Arrangement.spacedBy(8.dp)) {
            if (working) BrioProgress(results.size.toFloat() / maxOf(1, studio.workTotal), Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                listOf(Outcome.REPAIRED to tokens.good, Outcome.SKIPPED to tokens.textSoft, Outcome.FAILED to if (counts[Outcome.FAILED]!! > 0) tokens.danger else tokens.textSoft).forEach { (outcome, ink) ->
                    Row {
                        Text("%,d".format(counts[outcome]), Modifier.alignByBaseline(), color = ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(" " + t("outcome_${outcome.name.lowercase()}", outcome.label).lowercase(), Modifier.alignByBaseline(), color = tokens.textDim, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Text(
                    if (working) t("of_total", "%1\$,d of %2\$,d").format(results.size, studio.workTotal) + "  " + studio.current
                    else if (studio.usedBytes > 0) t("used", "%s downloaded").format(sizeText(studio.usedBytes)) else t("used_none", "Nothing was downloaded"),
                    Modifier.weight(1f).align(Alignment.Bottom), color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End,
                )
            }
            if (studio.stopped && !working) Note(t("stopped_detail", "The files listed were finished. The rest were left as they were."), tokens.care)
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 24.dp)) {
            items(results.sortedByDescending { it.outcome }, { it.path.toString() }, { "result" }) { result ->
                Row(Modifier.fillMaxWidth().height(48.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    val (icon, ink) = when (result.outcome) {
                        Outcome.REPAIRED -> Icons.Rounded.Check to tokens.good
                        Outcome.SKIPPED -> Icons.Rounded.Remove to tokens.textDim
                        Outcome.FAILED -> Icons.Rounded.ErrorOutline to tokens.danger
                    }
                    Icon(icon, t("outcome_${result.outcome.name.lowercase()}", result.outcome.label), tint = ink, modifier = Modifier.size(18.dp))
                    Text(result.path.fileName.toString(), Modifier.weight(1f), color = tokens.text, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(result.note, Modifier.weight(1.2f), color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 12.dp), Arrangement.spacedBy(10.dp, Alignment.End), Alignment.CenterVertically) {
            if (working) {
                Text(if (inWindow) t("may_close", "You can close this window; the repair goes on.") else t("may_leave", "You can go to any other page; the repair goes on."), Modifier.weight(1f), color = tokens.textDim, style = MaterialTheme.typography.bodySmall)
                BrioButton(t("stop", "Stop"), studio::stopWork, enabled = !studio.stopped)
            } else {
                if (counts[Outcome.FAILED]!! > 0) BrioButton(t("again", "Try the failed ones again"), studio::tryFailedAgain, icon = Icons.Rounded.Refresh)
                BrioButton(DesktopStrings["done", "Done"], studio::backToFiles, primary = true)
            }
        }
    }
}
