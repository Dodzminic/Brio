package com.music.bitchord.desktop.refined

import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.music.bitchord.desktop.DesktopDownloadQueue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopCoverFinder
import com.music.bitchord.desktop.DesktopDownloadItem
import com.music.bitchord.desktop.DesktopDownloadManager
import com.music.bitchord.desktop.DesktopFolderPicker
import com.music.bitchord.desktop.DesktopKeys
import com.music.bitchord.desktop.DesktopLocalMusic
import com.music.bitchord.desktop.DesktopPersistence
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.desktop.rememberPlayingRowMatcher
import java.nio.file.Path
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What History, Downloads and Local Music were left showing, and the work they start. */
internal class RefinedFilesState(store: DesktopPersistence, /** The app's own, so work goes on when its page is left. */ val scope: CoroutineScope) {
    val history = HistoryView()
    val downloads = FilesView("downloaded", store)
    val local = FilesView("local", store)
    /** What the downloads last said about themselves, so their page opens with them rather than empty. */
    var lastDownloads: DownloadFiles? = null
    var covers by mutableStateOf<Pair<Int, Int>?>(null)
    var managing by mutableStateOf(false)
    var downloadFolder by mutableStateOf(DesktopDownloadManager.folder())
    /** Null only until the app has been put together. */
    var work: DownloadWork? = null

    /** Looks in [paths] from now on; [onAdded] when any of them was new. */
    fun addFolders(paths: List<Path>, onAdded: () -> Unit) {
        scope.launch {
            val added = withContext(Dispatchers.IO) { DesktopLocalMusic.addFolders(paths) }
            BrioNotices.say(
                when {
                    added.isEmpty() -> DesktopStrings["d_already_added", "Brio already looks there"]
                    added.size == 1 -> DesktopStrings["d_folder_added", "Added %s"].format(added.single().fileName ?: added.single())
                    else -> DesktopStrings["d_folders_added", "Added %d folders"].format(added.size)
                },
            )
            if (added.isNotEmpty()) onAdded()
        }
    }

    fun findCovers(songs: List<Song>, onDone: () -> Unit) {
        if (covers != null) return
        covers = 0 to 0
        scope.launch {
            val found = try {
                DesktopCoverFinder.findMissing(songs) { done, total -> covers = done to total }
            } finally {
                covers = null
            }
            BrioNotices.say(if (found == 0) DesktopStrings["d_no_covers_found", "No more covers were found"] else DesktopStrings["d_covers_found", "Found %d covers"].format(found))
            if (found > 0) onDone()
        }
    }

    fun pickDownloadFolder() {
        scope.launch {
            DesktopFolderPicker.pick(DesktopStrings["d_pick_download_folder", "Where to save downloads"], downloadFolder).firstOrNull()?.let(::useDownloadFolder)
        }
    }

    fun useDownloadFolder(path: Path?) {
        scope.launch {
            val done = withContext(Dispatchers.IO) { DesktopDownloadManager.setFolder(path) }
            downloadFolder = DesktopDownloadManager.folder()
            BrioNotices.say(
                if (done) DesktopStrings["d_location_changed", "New downloads go to %s. Songs you already have stay where they are."].format(downloadFolder)
                else DesktopStrings["d_location_refused", "Brio cannot save files in that folder"],
            )
        }
    }
}

/** Settings' own view of where downloads go. */
@Composable
internal fun DownloadLocation(state: RefinedFilesState) {
    val tokens = LocalBrioTokens.current
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.spacedBy(12.dp)) {
        Text(state.downloadFolder.toString(), color = tokens.textSoft, style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BrioButton(DesktopStrings["d_change", "Change"], state::pickDownloadFolder)
            BrioButton(DesktopStrings["d_open_folder", "Open folder"], { openOrSay(state.downloadFolder) })
            if (state.downloadFolder != DesktopDownloadManager.defaultFolder) BrioButton(DesktopStrings["d_restore_default", "Restore default"], { state.useDownloadFolder(null) })
        }
    }
}

private fun openOrSay(folder: Path) = openFolderOrSay(folder)

@Composable
internal fun RefinedDownloadsRoute(
    state: RefinedFilesState,
    records: List<Song>,
    queue: Map<String, DesktopDownloadItem>,
    bottom: Dp,
    likedIds: Set<String>,
    onToggleLike: (Song) -> Unit,
    onMenu: (Song) -> Unit,
    onPlay: (List<Song>, Song) -> Unit,
    onRemove: (List<Song>) -> Unit,
    onFound: (List<Song>) -> Unit,
    batch: BatchActions = BatchActions(),
) {
    val scope = state.scope
    val folder = state.downloadFolder
    // The files are asked about themselves off the drawing thread; what they said is kept by the reader.
    val files by produceState(state.lastDownloads, records, folder) {
        value = withContext(Dispatchers.IO) { readDownloads(records, folder) }.also { state.lastDownloads = it }
    }
    val batches by DesktopDownloadQueue.batches.collectAsState()
    val arrived by DesktopDownloadQueue.arrived.collectAsState()
    RefinedDownloads(
        RefinedDownloadsArgs(
            batches = remember(batches) { batches.values.sortedByDescending { it.startedAt } },
            arrived = arrived,
            work = state.work,
            batch = batch,
            files = files,
            queue = remember(queue) { queue.values.sortedBy { it.sequence } },
            folder = folder,
            view = state.downloads,
            bottom = bottom,
            matcher = rememberPlayingRowMatcher(records),
            onPlay = onPlay,
            onMenu = onMenu,
            likedIds = likedIds,
            onToggleLike = onToggleLike,
            onRemove = onRemove,
            onOpenFolder = { openOrSay(folder) },
            onChangeFolder = state::pickDownloadFolder,
            onRestoreFolder = { state.useDownloadFolder(null) }.takeIf { folder != DesktopDownloadManager.defaultFolder },
            onFindFiles = {
                scope.launch {
                    val found = withContext(Dispatchers.IO) { DesktopDownloadManager.unrecorded(records, folder) }
                    if (found.isNotEmpty()) onFound(found)
                    BrioNotices.say(if (found.isEmpty()) DesktopStrings["d_nothing_new", "Nothing new in that folder"] else DesktopStrings["d_songs_found", "Found %s"].format(songCount(found.size)))
                }
            },
        ),
    )
}

@Composable
internal fun RefinedLocalRoute(
    state: RefinedFilesState,
    songs: List<Song>,
    unavailable: List<Path>,
    progress: Pair<Int, Int>?,
    skipped: List<DesktopLocalMusic.Skipped>,
    revision: Int,
    bottom: Dp,
    likedIds: Set<String>,
    onToggleLike: (Song) -> Unit,
    onMenu: (Song) -> Unit,
    onPlay: (List<Song>, Song) -> Unit,
    onRescan: (full: Boolean, only: Path?) -> Unit,
    onStopScan: () -> Unit,
    onFoldersChanged: () -> Unit,
    /** Whether a folder dropped on the window is meant for this page: not while the player covers it. */
    takesDrops: Boolean,
    batch: BatchActions = BatchActions(),
) {
    DisposableEffect(takesDrops) {
        DesktopKeys.dropAdds = takesDrops
        onDispose { DesktopKeys.dropAdds = false }
    }
    val scope = state.scope
    val folders = remember(revision) { DesktopLocalMusic.roots() }
    val add: () -> Unit = {
        scope.launch {
            val chosen = DesktopFolderPicker.pick(DesktopStrings["d_pick_music_folder", "Choose music folders"], folders.firstOrNull(), many = true)
            if (chosen.isNotEmpty()) state.addFolders(chosen, onFoldersChanged)
        }
    }
    RefinedLocalMusic(
        RefinedLocalArgs(
            songs, folders, unavailable, progress, state.covers, skipped, state.local, bottom,
            rememberPlayingRowMatcher(songs), onPlay, onMenu, likedIds, onToggleLike,
            onAddFolder = add,
            onManage = { state.managing = true },
            onRescan = { onRescan(it, null) },
            onStopScan = onStopScan,
            onFindCovers = { state.findCovers(songs) { onRescan(false, null) } },
            batch = batch,
        ),
    )
    if (state.managing) ManageFoldersDialog(
        folders, unavailable, songs,
        usual = remember(revision) { DesktopLocalMusic.folders().isEmpty() },
        scanning = progress != null,
        onAdd = add,
        onOpen = ::openOrSay,
        onRemove = { DesktopLocalMusic.removeFolder(it); onFoldersChanged() },
        onRescan = { onRescan(false, it) },
        onDismiss = { state.managing = false },
    )
}
