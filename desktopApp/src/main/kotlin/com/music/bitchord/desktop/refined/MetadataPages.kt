package com.music.bitchord.desktop.refined

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.DesktopFolderPicker
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.desktop.metadata.AlbumGroup
import com.music.bitchord.desktop.metadata.FolderGroup
import com.music.bitchord.desktop.metadata.LibraryHealth
import com.music.bitchord.desktop.metadata.MetadataStudio
import com.music.bitchord.desktop.metadata.MusicDrive
import com.music.bitchord.desktop.metadata.MusicDrives
import com.music.bitchord.desktop.metadata.Outcome
import com.music.bitchord.desktop.metadata.RepairRun
import com.music.bitchord.desktop.metadata.StudioFilter
import com.music.bitchord.desktop.metadata.StudioPage
import com.music.bitchord.desktop.metadata.TrackFile
import com.music.bitchord.desktop.metadata.albumsOf
import com.music.bitchord.desktop.metadata.foldersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun m(key: String, text: String) = DesktopStrings["md_$key", text]

/** Where each of Brio Metadata's pages was left. */
@Stable
internal class MetadataPagesState {
    val overview = LazyListState()
    val albums = LazyListState()
    val folders = LazyListState()
    val history = LazyListState()
    var albumQuery by mutableStateOf("")
    var folderQuery by mutableStateOf("")
    var onlyNeeding by mutableStateOf(false)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MetadataOverview(studio: MetadataStudio, state: MetadataPagesState, bottom: Dp, onHistory: () -> Unit) {
    val tokens = LocalBrioTokens.current
    LaunchedEffect(studio, studio.owned) { studio.checkLibrary(); studio.readHistory() }
    val files = studio.all
    val health by produceState<LibraryHealth?>(null, files) { value = files?.takeIf { it.isNotEmpty() }?.let { withContext(Dispatchers.Default) { LibraryHealth.of(it) } } }
    LazyColumn(Modifier.fillMaxSize(), state.overview, PaddingValues(bottom = bottom + 24.dp)) {
        item("head") {
            PageHeading(m("overview", "Overview"), subtitle = m("overview_detail", "The tags and artwork inside your downloads and local music")) {
                BrioIconButton(Icons.Rounded.Refresh, m("rescan", "Read the files again"), studio::checkLibrary, enabled = studio.checking == null)
            }
        }
        item("work") { UnderWay(studio); Turning(studio) }
        studio.checking?.let { (done, total) ->
            if (files == null) item("reading") {
                Column(Modifier.padding(horizontal = tokens.gutter, vertical = 12.dp).fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                    Text(m("reading", "Reading %1\$,d of %2\$,d").format(done, total), color = tokens.textSoft, style = MaterialTheme.typography.bodyMedium)
                    BrioProgress(if (total == 0) null else done.toFloat() / total, Modifier.fillMaxWidth())
                }
            }
        }
        if (files != null && files.isEmpty()) item("none") {
            BrioMessage(Icons.Rounded.MusicNote, m("no_music", "No music files yet"), m("no_music_detail", "Download songs, or add a folder in Local Music. You can also check any folder or USB drive from the pages beside this one."))
        }
        if (!files.isNullOrEmpty()) item("tiles") {
            val counts = remember(files) { StudioFilter.entries.associateWith { filter -> files.count(filter::shows) } }
            val open = { filter: StudioFilter -> if (studio.busy) studio.showEverything() else studio.showFiles(files, m("all_music", "All your music"), only = filter) }
            Column(Modifier.padding(horizontal = tokens.gutter, vertical = 6.dp), Arrangement.spacedBy(16.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Tile(counts.getValue(StudioFilter.ALL), m("tile_all", "Songs with a file"), tokens.text) { open(StudioFilter.ALL) }
                    Tile(counts.getValue(StudioFilter.ARTWORK), m("tile_artwork", "Without artwork"), shade(counts.getValue(StudioFilter.ARTWORK), tokens)) { open(StudioFilter.ARTWORK) }
                    Tile(counts.getValue(StudioFilter.DETAILS), m("tile_details", "With missing details"), shade(counts.getValue(StudioFilter.DETAILS), tokens)) { open(StudioFilter.DETAILS) }
                    if (counts.getValue(StudioFilter.LIMITED) > 0) Tile(counts.getValue(StudioFilter.LIMITED), m("tile_limited", "That cannot be changed"), tokens.textSoft) { open(StudioFilter.LIMITED) }
                }
                val needs = remember(files) { files.filter(StudioFilter.ISSUES::shows) }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (needs.isEmpty()) Text(m("all_good", "Every file that can be changed has its artwork and details"), color = tokens.good, style = MaterialTheme.typography.bodyMedium)
                    else BrioButton(m("see_repair", "See what can be repaired in %s").format(MetadataStudio.count(needs.size)), { studio.showFiles(needs, m("needing", "Files that need attention"), repair = true) }, icon = Icons.Rounded.AutoFixHigh, primary = true, enabled = !studio.busy)
                }
            }
        }
        health?.let { report ->
            item("health") { Column(Modifier.padding(horizontal = tokens.gutter, vertical = 10.dp)) { HealthCard(report) } }
            if (report.found.isNotEmpty()) item("found") { SectionHead(m("found", "What to look at"), subtitle = m("found_detail", "Found in your own files, with what to do about each")) }
            items(report.found, { "found:${it.kind}" }, { "found" }) { FindingRow(studio, it) }
        }
        val recent = studio.history.orEmpty()
        if (recent.isNotEmpty()) {
            item("recent") { SectionHead(m("recent", "Recent work")) { BrioButton(DesktopStrings["d_see_all", "See all"], onHistory) } }
            items(recent.take(3), { "run:${it.at}" }, { "run" }) { RunRow(it) }
        }
    }
}

private fun shade(count: Int, tokens: BrioTokens) = if (count > 0) tokens.care else tokens.good

@Composable
private fun Tile(count: Int, label: String, ink: Color, onClick: () -> Unit) {
    val tokens = LocalBrioTokens.current
    Column(Modifier.widthIn(min = 176.dp).brioCard(tokens.shapeLarge).brioClick(tokens.shapeLarge, pressScale = 0.985f, onClick = onClick).padding(horizontal = 18.dp, vertical = 16.dp)) {
        Text("%,d".format(count), color = ink, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(label, color = tokens.textDim, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
    }
}

/** A repair that is running, wherever it was started from. */
@Composable
private fun UnderWay(studio: MetadataStudio) {
    if (studio.page != StudioPage.WORKING) return
    val tokens = LocalBrioTokens.current
    Row(
        Modifier.padding(horizontal = tokens.gutter, vertical = 8.dp).fillMaxWidth().brioCard(tokens.shapeLarge).padding(horizontal = 18.dp, vertical = 14.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
            Text(m("under_way", "Repairing %1\$,d of %2\$,d").format(studio.results.size, studio.workTotal), color = tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            BrioProgress(studio.results.size.toFloat() / maxOf(1, studio.workTotal), Modifier.fillMaxWidth())
        }
        BrioButton(m("look_at", "Look"), studio::showEverything)
    }
}

/** The studio itself, standing in the page. */
@Composable
internal fun MetadataSongs(studio: MetadataStudio, bottom: Dp) {
    LaunchedEffect(studio, studio.owned) { if (studio.source.let { it == null || it.files && it.places.isEmpty() }) studio.showEverything() }
    Column(Modifier.fillMaxSize().padding(top = 8.dp, bottom = bottom + 12.dp)) { StudioBody(studio, null) }
}

/** Heading, search and "only what needs it", the same over albums and folders. */
@Composable
private fun GroupBar(title: String, detail: String, query: String, onQuery: (String) -> Unit, hint: String, state: MetadataPagesState, extra: @Composable RowScope.() -> Unit = {}) {
    val tokens = LocalBrioTokens.current
    PageHeading(title, subtitle = detail, trailing = extra)
    Row(Modifier.fillMaxWidth().padding(horizontal = tokens.gutter).padding(bottom = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        BrioSearchField(query, onQuery, hint, Modifier.weight(1f).widthIn(max = 420.dp))
        val label = { needing: Boolean -> if (needing) StudioFilter.ISSUES.label.let { m("filter_issues", it) } else m("filter_every", "All") }
        BrioDropdown(label(state.onlyNeeding), brioChoices(listOf(false, true), state.onlyNeeding, label) { state.onlyNeeding = it })
    }
}

/** Nothing until the files have been read, then what is made of them away from the drawing thread. */
@Composable
private fun <T> grouped(studio: MetadataStudio, make: (List<TrackFile>) -> List<T>): List<T>? {
    LaunchedEffect(studio, studio.owned) { studio.checkLibrary() }
    val files = studio.all
    val groups by produceState<List<T>?>(null, files) { value = files?.let { withContext(Dispatchers.Default) { make(it) } } }
    return groups
}

@Composable
private fun Waiting(studio: MetadataStudio) {
    val tokens = LocalBrioTokens.current
    val (done, total) = studio.checking ?: return
    BrioProgress(if (total == 0) null else done.toFloat() / total, Modifier.padding(horizontal = tokens.gutter, vertical = 14.dp).fillMaxWidth())
}

@Composable
internal fun MetadataAlbums(studio: MetadataStudio, state: MetadataPagesState, bottom: Dp) {
    val albums = grouped(studio, ::albumsOf)
    Column(Modifier.fillMaxSize()) {
        GroupBar(m("albums", "Albums"), albums?.let { m("n_albums", "%,d albums").format(it.count { one -> !one.unnamed }) }.orEmpty(), state.albumQuery, { state.albumQuery = it }, m("search_albums", "Search albums"), state)
        if (albums == null) return@Column Waiting(studio)
        val shown = remember(albums, state.albumQuery, state.onlyNeeding) {
            val wanted = state.albumQuery.trim()
            albums.filter { (!state.onlyNeeding || it.needs > 0) && (wanted.isEmpty() || it.name.contains(wanted, true) || it.artist.contains(wanted, true)) }
        }
        if (shown.isEmpty()) return@Column BrioMessage(Icons.Rounded.Album, m("none_match", "Nothing to show"), if (albums.isEmpty()) m("no_music", "No music files yet") else m("no_album_match", "No album matches this."))
        LazyColumn(Modifier.fillMaxSize(), state.albums, PaddingValues(bottom = bottom + 24.dp)) {
            items(shown, { it.key }, { "album" }) { AlbumRow(studio, it) }
        }
    }
}

@Composable
private fun AlbumRow(studio: MetadataStudio, album: AlbumGroup) {
    val name = if (album.unnamed) m("no_album", "No album named") else album.name
    GroupRow({ FileCover(album.face, 46.dp) }, name, listOf(album.artist, MetadataStudio.count(album.files.size)).filter(String::isNotEmpty).joinToString(" · "), needing(album.noArtwork, album.noDetails), { studio.showFiles(album.files, name) }) {
        BrioIconButton(Icons.Rounded.Edit, m("edit_album", "Edit these songs together"), { studio.showFiles(album.files, name, edit = true) }, enabled = !studio.busy)
        BrioIconButton(Icons.Rounded.AutoFixHigh, m("repair", "Repair Metadata & Artwork"), { studio.showFiles(album.files, name, repair = true) }, enabled = !studio.busy)
    }
}

private fun needing(artwork: Int, details: Int): String? = listOfNotNull(
    m("n_no_artwork", "%d without artwork").format(artwork).takeIf { artwork > 0 },
    m("n_no_details", "%d with missing details").format(details).takeIf { details > 0 },
).joinToString(" · ").ifEmpty { null }

@Composable
private fun GroupRow(face: @Composable () -> Unit, title: String, detail: String, needs: String?, onClick: () -> Unit, tools: @Composable RowScope.() -> Unit) {
    val tokens = LocalBrioTokens.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = tokens.gutter - 10.dp).brioClick(tokens.shape, pressScale = 0.995f, onClick = onClick).padding(horizontal = 10.dp, vertical = 7.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        face()
        Column(Modifier.weight(1f)) {
            Text(title, color = tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(needs ?: m("complete", "Complete"), Modifier.weight(0.7f), color = if (needs == null) tokens.good else tokens.care, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        tools()
    }
}

@Composable
internal fun MetadataFolders(studio: MetadataStudio, state: MetadataPagesState, bottom: Dp) {
    val scope = rememberCoroutineScope()
    val folders = grouped(studio, ::foldersOf)
    Column(Modifier.fillMaxSize()) {
        GroupBar(m("folders_title", "Folders"), m("folders_detail", "Where your music files are, and any other folder you choose"), state.folderQuery, { state.folderQuery = it }, m("search_folders", "Search folders"), state) {
            BrioButton(m("other_folder", "Check another folder…"), {
                scope.launch { DesktopFolderPicker.pick(m("pick_folders", "Choose folders to check"), many = true).takeIf { it.isNotEmpty() }?.let(studio::showFolders) }
            }, icon = Icons.Rounded.CreateNewFolder, enabled = !studio.busy)
        }
        if (folders == null) return@Column Waiting(studio)
        val shown = remember(folders, state.folderQuery, state.onlyNeeding) { folders.filter { (!state.onlyNeeding || it.needs > 0) && it.path.toString().contains(state.folderQuery.trim(), true) } }
        if (shown.isEmpty()) return@Column BrioMessage(Icons.Rounded.Folder, m("none_match", "Nothing to show"), if (folders.isEmpty()) m("no_music", "No music files yet") else m("no_folder_match", "No folder matches this."))
        LazyColumn(Modifier.fillMaxSize(), state.folders, PaddingValues(bottom = bottom + 24.dp)) {
            items(shown, { it.path.toString() }, { "folder" }) { FolderRow(studio, it) }
        }
    }
}

@Composable
private fun RowMark(icon: ImageVector) {
    val tokens = LocalBrioTokens.current
    Box(Modifier.size(46.dp).brioCard(tokens.shape), Alignment.Center) { Icon(icon, null, Modifier.size(21.dp), tint = tokens.textDim) }
}

@Composable
private fun FolderRow(studio: MetadataStudio, folder: FolderGroup) {
    val artwork = remember(folder) { folder.files.count { it.wantsArtwork } }
    val details = remember(folder) { folder.files.count { it.wantsDetails } }
    val name = folder.path.fileName?.toString() ?: folder.path.toString()
    GroupRow({ RowMark(Icons.Rounded.Folder) }, name, MetadataStudio.count(folder.files.size) + " · " + folder.path, needing(artwork, details), { studio.showFiles(folder.files, folder.path.toString()) }) {
        BrioIconButton(Icons.Rounded.AutoFixHigh, m("repair", "Repair Metadata & Artwork"), { studio.showFiles(folder.files, folder.path.toString(), repair = true) }, enabled = !studio.busy)
    }
}

@Composable
internal fun MetadataDrives(studio: MetadataStudio, bottom: Dp) {
    val tokens = LocalBrioTokens.current
    val scope = rememberCoroutineScope()
    var asked by remember { mutableStateOf(0) }
    // Asked for when the page opens and at the button, never watched for.
    val drives by produceState<List<MusicDrive>?>(null, asked) { value = withContext(Dispatchers.IO) { MusicDrives.now() } }
    Column(Modifier.fillMaxSize().padding(bottom = bottom)) {
        PageHeading(m("drives", "External Drives"), subtitle = m("drives_detail", "USB drives and cards that are plugged in now")) {
            BrioButton(m("look_again", "Look again"), { asked++ }, icon = Icons.Rounded.Refresh)
        }
        val found = drives ?: return@Column
        if (found.isEmpty()) BrioMessage(Icons.Rounded.Usb, m("no_drives", "No USB drive or card is plugged in"), m("no_drives_detail", "Plug one in and press Look again."))
        found.forEach { drive ->
            Row(
                Modifier.padding(horizontal = tokens.gutter, vertical = 6.dp).fillMaxWidth().brioCard(tokens.shapeLarge).padding(horizontal = 16.dp, vertical = 14.dp),
                Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Usb, null, Modifier.size(26.dp), tint = tokens.textSoft)
                Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                    Text("${drive.name}  ${drive.root}", color = tokens.text, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BrioProgress(if (drive.size > 0) (drive.size - drive.free).toFloat() / drive.size else 0f, Modifier.fillMaxWidth())
                    Text(
                        listOfNotNull(m("free_of", "%1\$s free of %2\$s").format(sizeText(drive.free), sizeText(drive.size)), drive.kind, m("read_only", "Read-only: it can be checked but not changed").takeIf { drive.readOnly }).joinToString(" · "),
                        color = tokens.textDim, style = MaterialTheme.typography.bodySmall,
                    )
                }
                BrioButton(m("check_drive", "Check its music"), { studio.showFolders(listOf(drive.root)) }, primary = true, enabled = !studio.busy)
            }
        }
        Row(Modifier.padding(horizontal = tokens.gutter, vertical = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Text(
                m("hard_disks", "Windows does not tell external hard disks apart from the ones inside your computer, so choose a folder on one yourself. Checking only reads; nothing is changed until you start a repair."),
                Modifier.weight(1f), color = tokens.textDim, style = MaterialTheme.typography.bodySmall,
            )
            BrioButton(m("other_folder", "Check another folder…"), {
                scope.launch { DesktopFolderPicker.pick(m("pick_folders", "Choose folders to check"), many = true).takeIf { it.isNotEmpty() }?.let(studio::showFolders) }
            }, icon = Icons.Rounded.CreateNewFolder, enabled = !studio.busy)
        }
    }
}

@Composable
internal fun MetadataHistory(studio: MetadataStudio, state: MetadataPagesState, bottom: Dp) {
    LaunchedEffect(studio) { studio.undoNote = null; studio.readHistory() }
    var asking by remember { mutableStateOf(false) }
    var undoing by remember { mutableStateOf<RepairRun?>(null) }
    val runs = studio.history ?: return
    if (runs.isEmpty()) return BrioMessage(Icons.Rounded.History, m("no_runs", "Nothing repaired yet"), m("no_runs_detail", "Repairs and edits made from now on are listed here, on this computer only."))
    LazyColumn(Modifier.fillMaxSize(), state.history, PaddingValues(bottom = bottom + 24.dp)) {
        item("head") {
            PageHeading(m("history", "Repair History"), subtitle = m("history_undo_detail", "What was changed, and when. Old tags and places are kept on this computer, so it can be undone")) {
                BrioButton(DesktopStrings["clear", "Clear"], { asking = true }, icon = Icons.Rounded.DeleteOutline)
            }
        }
        item("turning") { Turning(studio) }
        items(runs, { it.at }, { "run" }) { run -> RunRow(run, { undoing = run }.takeIf { run.at in studio.undoable && !studio.busy }) }
    }
    if (asking) BrioConfirm(m("clear_title", "Clear Repair History?"), m("clear_undo_detail", "The list is emptied and these changes can no longer be undone. Your music files stay as they are."), DesktopStrings["clear", "Clear"], studio::clearHistory) { asking = false }
    undoing?.let { run ->
        BrioConfirm(
            m("undo_title", "Undo this for %s?").format(MetadataStudio.count(run.repaired)),
            if (run.kind == RepairRun.MOVE) m("undo_move_detail", "The files go back to the names and folders they had.") else m("undo_detail", "Tags and artwork become exactly what they were before. A file changed again since is left as it is now."),
            m("undo", "Undo"), { studio.undo(run) },
        ) { undoing = null }
    }
}

/** One go at some files; a click opens the list of them. */
@Composable
private fun RunRow(run: RepairRun, onUndo: (() -> Unit)? = null) {
    val tokens = LocalBrioTokens.current
    var open by remember(run) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = tokens.gutter - 10.dp).animateContentSize(brioSpec(BrioMotion.TAB))) {
        Row(Modifier.fillMaxWidth().brioClick(tokens.shape, pressScale = 0.995f) { open = !open }.padding(horizontal = 10.dp, vertical = 9.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Icon(if (run.kind == RepairRun.UNDO) Icons.Rounded.Undo else if (run.kind == RepairRun.MOVE) Icons.Rounded.DriveFileMove else if (run.byHand) Icons.Rounded.Edit else Icons.Rounded.AutoFixHigh, null, Modifier.size(20.dp), tint = tokens.textDim)
            Column(Modifier.weight(1f)) {
                Text(
                    listOfNotNull(
                        (if (run.kind == RepairRun.UNDO) m("run_undone", "%s put back") else if (run.kind == RepairRun.MOVE) m("run_moved", "%s moved") else if (run.byHand) m("run_edited", "%s edited") else m("run_repaired", "%s repaired")).format(MetadataStudio.count(run.repaired)),
                        m("run_skipped", "%d left as they were").format(run.skipped).takeIf { run.skipped > 0 },
                        m("run_failed", "%d failed").format(run.failed).takeIf { run.failed > 0 },
                        m("run_stopped", "stopped early").takeIf { run.stopped },
                    ).joinToString(" · "),
                    color = if (run.failed > 0) tokens.care else tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(run.place, color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (onUndo != null) BrioButton(m("undo", "Undo"), onUndo, icon = Icons.Rounded.Undo)
            Text(whenText(run.at), color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, Modifier.size(18.dp), tint = tokens.textDim)
        }
        if (open) RunFiles(run)
    }
}

@Composable
private fun ColumnScope.RunFiles(run: RepairRun) {
    val tokens = LocalBrioTokens.current
    run.files.take(SHOWN).forEach { file ->
        val (icon, ink) = when (file.result) {
            Outcome.REPAIRED -> Icons.Rounded.Check to tokens.good
            Outcome.SKIPPED -> Icons.Rounded.Remove to tokens.textDim
            Outcome.FAILED -> Icons.Rounded.ErrorOutline to tokens.danger
        }
        Row(Modifier.fillMaxWidth().padding(start = 44.dp, end = 10.dp, top = 5.dp, bottom = 5.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(15.dp), tint = ink)
            Text(file.name, Modifier.weight(1f), color = tokens.textSoft, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(file.note, Modifier.weight(1.2f), color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    if (run.total > minOf(SHOWN, run.files.size)) Text(m("and_more", "and %d more").format(run.total - minOf(SHOWN, run.files.size)), Modifier.padding(start = 69.dp, top = 4.dp, bottom = 10.dp), color = tokens.textDim, style = MaterialTheme.typography.bodySmall)
}

/** A run of thousands is not laid out whole inside one row. */
private const val SHOWN = 60
