package com.music.bitchord.desktop.refined

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopDownloadManager
import com.music.bitchord.desktop.DesktopDownloadQueue
import com.music.bitchord.desktop.DesktopFolderPicker
import com.music.bitchord.desktop.DesktopLocalMusic
import com.music.bitchord.desktop.DesktopSecondary
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.desktop.DownloadArrival
import com.music.bitchord.desktop.DownloadBatch
import com.music.bitchord.desktop.SettingsGroup
import com.music.bitchord.desktop.SettingsToggle
import com.music.bitchord.desktop.downloads.Bringing
import com.music.bitchord.desktop.downloads.DownloadLayout
import com.music.bitchord.desktop.downloads.DownloadPlan
import com.music.bitchord.desktop.downloads.Downloads
import com.music.bitchord.desktop.downloads.Got
import com.music.bitchord.desktop.downloads.Migration
import com.music.bitchord.desktop.downloads.MigrationPlan
import com.music.bitchord.desktop.downloads.MigrationResult
import com.music.bitchord.desktop.downloads.SavedCollection
import com.music.bitchord.desktop.downloads.StorageMode
import com.music.bitchord.desktop.settingsRowVisible
import com.music.bitchord.ui.components.brioVerticalScroll
import com.music.bitchord.ui.icons.BitChordIcons
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun t(key: String, text: String) = DesktopStrings["dl_$key", text]

/** Downloading whole lists, tidying their folders and moving the old downloads over: the part with questions in it. */
internal class DownloadWork(
    private val scope: CoroutineScope,
    private val records: () -> List<Song>,
    private val onRecords: (List<Song>) -> Unit,
    /** Everything that knows a song by its place is told of its new one. */
    private val relocated: suspend (Map<Path, Path>) -> Unit,
    private val onFolder: () -> Unit,
) {
    private val desk get() = Downloads.desk
    var asking by mutableStateOf<DownloadPlan?>(null)
    var cleaning by mutableStateOf<Pair<SavedCollection, List<Path>>?>(null)
    var move by mutableStateOf<Move?>(null)
    private var moving: Job? = null

    sealed interface Move {
        data object Looking : Move
        class Ready(val plan: MigrationPlan, /** The download folder from then on. */ val root: Path) : Move
        class Copying(val plan: MigrationPlan, val files: Int, val bytes: Long) : Move
        class Done(val plan: MigrationPlan, val result: MigrationResult, val root: Path, /** Old files whose copy was proved the same. */ val old: List<Bringing>) : Move
        class Clearing(val done: Int, val of: Int) : Move
        class Failed(val reason: String) : Move
    }

    /** Whether "Download all" on such a list makes a folder. */
    fun organises(album: Boolean) = if (album) desk.settings.albums else desk.settings.playlists

    fun download(id: String, title: String, artist: String, album: Boolean, songs: List<Song>) {
        scope.launch {
            try {
                val plan = desk.plan(id, title, artist, album, songs)
                when {
                    plan.songs.isEmpty() -> BrioNotices.say(t("nothing_usable", "None of these songs can be downloaded yet"))
                    plan.large -> asking = plan
                    else -> start(plan)
                }
            } catch (stop: CancellationException) {
                throw stop
            } catch (failure: Exception) {
                BrioNotices.say(failure.message ?: t("could_not_start", "The download could not be started"))
            }
        }
    }

    fun start(plan: DownloadPlan) {
        scope.launch {
            try {
                desk.begin(plan)
            } catch (failure: java.io.IOException) {
                return@launch BrioNotices.say(failure.message ?: t("could_not_start", "The download could not be started"))
            }
            DesktopDownloadQueue.enqueue(DownloadBatch(plan.collection.id, plan.collection.title, plan.collection.folder, 0), plan.songs)
            BrioNotices.say(if (plan.fetched + plan.reused == 0) t("all_here", "Everything in %s is here already").format(plan.collection.title) else t("started", "%s is on its way to its own folder").format(plan.collection.title))
        }
    }

    fun again(saved: SavedCollection) = download(saved.id, saved.title, "", saved.album, saved.tracks)

    fun writeList(saved: SavedCollection) {
        scope.launch { BrioNotices.say(desk.writeList(saved.id)?.let { t("list_written", "Saved %s").format(it.fileName) } ?: t("list_not_written", "There is no list to save: playlist files are off, or its songs are not here")) }
    }

    fun review(saved: SavedCollection) {
        scope.launch {
            val left = withContext(Dispatchers.IO) { desk.leftOver(saved) }
            if (left.isEmpty()) BrioNotices.say(t("nothing_left_over", "Every song in this folder is still in the list")) else cleaning = saved to left
        }
    }

    fun remove(files: List<Path>) {
        scope.launch {
            val gone = desk.remove(files)
            onRecords(withContext(Dispatchers.IO) { desk.recordsWithout(gone, records()) })
            BrioNotices.say(if (gone.size == files.size) t("recycled", "Moved %s to the Recycle Bin").format(songCount(gone.size)) else t("recycled_part", "%d of %d were moved. The rest are in use or cannot be moved").format(gone.size, files.size))
        }
    }

    fun inMetadata(saved: SavedCollection) {
        scope.launch {
            val songs = withContext(Dispatchers.IO) { saved.tracks.zip(desk.filesOf(saved)).mapNotNull { (song, file) -> file?.let { song.copy(localPath = it.toString()) } }.distinctBy { it.localPath } }
            if (songs.isEmpty()) BrioNotices.say(t("no_songs_here", "None of its songs are here right now")) else MetadataStudioHost.studio?.showSongs(songs, saved.title)
        }
    }

    // ── The old folder ──────────────────────────────────────────────────────

    /** Looks at what bringing the old folder's songs to [root] would take. */
    fun look(root: Path) {
        moving?.cancel()
        move = Move.Looking
        moving = scope.launch {
            move = try {
                Move.Ready(Migration(Downloads.library).plan(DesktopDownloadManager.legacyFolder, root.resolve(DownloadLayout.SINGLES)), root)
            } catch (stop: CancellationException) {
                throw stop
            } catch (failure: Exception) {
                Move.Failed(failure.message ?: failure.javaClass.simpleName)
            }
        }
    }

    fun lookElsewhere() {
        scope.launch { DesktopFolderPicker.pick(DesktopStrings["d_pick_download_folder", "Where to save downloads"], DesktopDownloadManager.folder()).firstOrNull()?.let(::look) }
    }

    fun bring(ready: Move.Ready) {
        moving = scope.launch {
            move = Move.Copying(ready.plan, 0, 0)
            val work = Migration(Downloads.library)
            move = try {
                var shown = 0L
                val result = work.run(ready.plan, records(), { files, bytes ->
                    val now = System.currentTimeMillis()
                    if (now - shown > 100) { shown = now; move = Move.Copying(ready.plan, files, bytes) }
                }) { places -> withContext(Dispatchers.Main) { relocated(places) } }
                if (result.failed.isEmpty()) withContext(Dispatchers.IO) { DesktopDownloadManager.setFolder(ready.root) }
                onFolder()
                Move.Done(ready.plan, result, ready.root, if (result.failed.isEmpty()) work.removable(ready.plan) else emptyList())
            } catch (stop: CancellationException) {
                move = null
                BrioNotices.say(t("move_stopped", "Stopped. What was copied is kept, and you can go on from there"))
                throw stop
            } catch (failure: Exception) {
                Move.Failed(failure.message ?: failure.javaClass.simpleName)
            }
        }
    }

    fun clearOld(done: Move.Done) {
        moving = scope.launch {
            move = Move.Clearing(0, done.old.size)
            val gone = try {
                Migration(Downloads.library).removeOld(done.old) { move = Move.Clearing(it, done.old.size) }
            } finally { move = null }
            BrioNotices.say(if (gone == done.old.size) t("old_cleared", "The old copies are in the Recycle Bin") else t("old_cleared_part", "%d of %d old copies were moved. The rest stay where they are").format(gone, done.old.size))
        }
    }

    fun stop() {
        moving?.cancel()
        move = null
    }
}

/** Explorer on [folder], or why not. */
internal fun openFolderOrSay(folder: Path) {
    if (DesktopLocalMusic.openFolder(folder)) return
    BrioNotices.say(if (folder.root?.let(Files::exists) == false) t("drive_away", "The drive with that folder is not connected") else DesktopStrings["d_folder_missing", "That folder is not there right now"])
}

private fun showFileOrSay(file: Path) {
    if (DesktopLocalMusic.showInFolder(file)) return
    BrioNotices.say(if (file.root?.let(Files::exists) == false) t("drive_away", "The drive with that folder is not connected") else t("file_moved", "That file has been moved or deleted"))
}

// ── The questions ───────────────────────────────────────────────────────────

@Composable
internal fun DownloadDialogs(work: DownloadWork) {
    work.asking?.let { plan ->
        BrioConfirm(
            t("ask_title", "Download %s?").format(plan.collection.title),
            planText(plan),
            if (plan.tight) t("start_anyway", "Start anyway") else DesktopStrings["download", "Download"],
            { work.start(plan) }, { work.asking = null },
        )
    }
    work.cleaning?.let { (saved, files) ->
        val tokens = LocalBrioTokens.current
        BrioDialog(
            t("clean_title", "No longer in %s").format(saved.title), { work.cleaning = null }, 560.dp,
            t("clean_detail", "These songs left the list but are still in its folder. They go to the Recycle Bin only if you say so."),
            buttons = { close ->
                BrioButton(t("keep_them", "Keep them"), close, primary = true)
                BrioButton(t("to_bin", "Move to Recycle Bin"), { work.remove(files); close() }, icon = Icons.Rounded.DeleteOutline)
            },
        ) {
            Column(Modifier.fillMaxWidth().heightIn(max = 300.dp).brioVerticalScroll().padding(horizontal = 24.dp), Arrangement.spacedBy(6.dp)) {
                files.forEach { Text(it.fileName.toString(), color = tokens.textSoft, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
    work.move?.let { MoveDialog(work, it) }
}

internal fun planText(plan: DownloadPlan): String = buildList {
    if (plan.fetched > 0) add(t("plan_fetch", "%s to download, about %s at most.").format(songCount(plan.fetched), sizeText(plan.fetchedBytes)))
    if (plan.reused > 0) add(
        if (plan.reusedBytes > 0) t("plan_copy", "%s you already have, copied without downloading: %s.").format(songCount(plan.reused), sizeText(plan.reusedBytes))
        else t("plan_reuse", "%s you already have, taking no more space.").format(songCount(plan.reused)),
    )
    if (plan.there > 0) add(t("plan_there", "%s in the folder already.").format(songCount(plan.there)))
    if (plan.left > 0) add(t("plan_left", "%s cannot be downloaded yet.").format(songCount(plan.left)))
    plan.free?.let { add(if (plan.tight) t("plan_tight", "Only %s is free on this drive, so it may not all fit.").format(sizeText(it)) else t("plan_free", "%s is free on this drive.").format(sizeText(it))) }
}.joinToString("\n")

@Composable
private fun MoveDialog(work: DownloadWork, now: DownloadWork.Move) {
    val tokens = LocalBrioTokens.current
    var sure by remember { mutableStateOf(false) }
    val busy = now is DownloadWork.Move.Copying || now is DownloadWork.Move.Clearing
    BrioDialog(
        t("move_title", "Your ReChord downloads"), { if (!busy) work.stop() }, 560.dp,
        buttons = { _ ->
            when (now) {
                is DownloadWork.Move.Ready -> {
                    BrioButton(t("move_elsewhere", "Another folder…"), work::lookElsewhere)
                    Spacer(Modifier.weight(1f))
                    BrioButton(t("move_keep", "Keep them where they are"), work::stop)
                    BrioButton(t("move_go", "Copy to Brio"), { work.bring(now) }, primary = true, enabled = now.plan.fits && now.plan.files.isNotEmpty())
                }
                is DownloadWork.Move.Done -> if (now.old.isNotEmpty() && sure) {
                    BrioButton(DesktopStrings["cancel", "Cancel"], { sure = false })
                    BrioButton(t("to_bin", "Move to Recycle Bin"), { work.clearOld(now) }, primary = true)
                } else {
                    if (now.old.isNotEmpty()) BrioButton(t("move_clear", "Remove the old copies…"), { sure = true })
                    BrioButton(if (now.old.isEmpty()) DesktopStrings["done", "Done"] else t("move_keep_old", "Keep both"), work::stop, primary = true)
                }
                is DownloadWork.Move.Clearing, is DownloadWork.Move.Copying -> BrioButton(DesktopStrings["stop", "Stop"], work::stop)
                else -> BrioButton(DesktopStrings["close", "Close"], work::stop)
            }
        },
    ) {
        val text = when (now) {
            DownloadWork.Move.Looking -> t("move_looking", "Looking at the old folder…")
            is DownloadWork.Move.Failed -> now.reason + "\n" + t("move_untouched", "Your old files have not been touched.")
            is DownloadWork.Move.Ready -> moveText(now.plan)
            is DownloadWork.Move.Copying -> t("move_copying", "Copying and checking: %d of %d files, %s of %s").format(now.files, now.plan.toCopy.size, sizeText(now.bytes).ifEmpty { "0 MB" }, sizeText(now.plan.bytesToCopy))
            is DownloadWork.Move.Clearing -> t("move_clearing", "Checking each once more and moving it: %d of %d").format(now.done, now.of)
            is DownloadWork.Move.Done -> when {
                sure -> t("move_sure", "%d old files, %s, go to the Recycle Bin. Each is compared with its copy once more first, and any that differ stay. A drive without a Recycle Bin may delete them for good.").format(now.old.size, sizeText(now.old.sumOf { it.size }))
                now.result.failed.isEmpty() -> t("move_done", "All %s are in %s, each checked against the original. Your old files are still in %s.").format(songCount(now.result.places.size), now.plan.to, now.plan.from)
                else -> t("move_part", "%s arrived. %d files could not be copied, and are still in the old folder: %s").format(songCount(now.result.places.size), now.result.failed.size, now.result.failed.first().second)
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), Arrangement.spacedBy(14.dp)) {
            Text(text, color = tokens.textSoft, style = MaterialTheme.typography.bodyMedium)
            if (now is DownloadWork.Move.Looking) BrioProgress(null, Modifier.fillMaxWidth())
            if (now is DownloadWork.Move.Copying) BrioProgress(if (now.plan.bytesToCopy > 0) (now.bytes.toDouble() / now.plan.bytesToCopy).toFloat() else 1f, Modifier.fillMaxWidth())
            if (now is DownloadWork.Move.Clearing) BrioProgress(now.done.toFloat() / now.of.coerceAtLeast(1), Modifier.fillMaxWidth())
        }
    }
}

internal fun moveText(plan: MigrationPlan): String = buildList {
    if (plan.files.isEmpty()) return t("move_none", "There is no music in %s.").format(plan.from)
    add(t("move_found", "%s and what belongs with them: %d files, %s, in %s.").format(songCount(plan.songs), plan.files.size, sizeText(plan.bytes), plan.from))
    add(t("move_to", "They are copied to %s, and new downloads go there too. The old files stay until you say otherwise.").format(plan.to))
    if (plan.files.size > plan.toCopy.size) add(t("move_there", "%d are there already from last time.").format(plan.files.size - plan.toCopy.size))
    if (plan.renamed > 0) add(t("move_renamed", "%d share a name with another file there and get a number.").format(plan.renamed))
    if (plan.unread > 0) add(t("move_unread", "%d could not be looked at and are left out.").format(plan.unread))
    plan.free?.let { add(if (plan.fits) t("plan_free", "%s is free on this drive.").format(sizeText(it)) else t("move_no_room", "Only %s is free there, which is not enough.").format(sizeText(it))) }
}.joinToString("\n")

// ── Downloads: whole lists ──────────────────────────────────────────────────

internal fun batchText(batch: DownloadBatch): String = listOfNotNull(
    t("batch_done", "%d of %d").format(batch.done, batch.total),
    batch.fetched.takeIf { it > 0 }?.let { t("batch_fetched", "%d downloaded").format(it) },
    batch.reused.takeIf { it > 0 }?.let { t("batch_reused", "%d you already had").format(it) },
    batch.there.takeIf { it > 0 }?.let { t("batch_there", "%d in the folder already").format(it) },
    batch.skipped.takeIf { it > 0 }?.let { t("batch_skipped", "%d skipped").format(it) },
    batch.failed.size.takeIf { it > 0 }?.let { t("batch_failed", "%d failed").format(it) },
    batch.secondsLeft()?.let { t("batch_left", "about %s left").format(if (it < 60) t("under_a_minute", "a minute") else lengthText(it)) },
    t("completed", "Completed").takeIf { batch.settled && batch.done == batch.total },
).joinToString(" · ")

internal fun LazyListScope.downloadLists(batches: List<DownloadBatch>, arrived: List<DownloadArrival>) {
    items(batches, { "batch:${it.id}" }, { "batch" }) { BatchRow(it, Modifier.animateItem()) }
    if (arrived.isNotEmpty()) {
        item("arrived") { SectionHead(t("just_finished", "Just finished")) { QuietAction(DesktopStrings["clear", "Clear"], DesktopDownloadQueue::clearArrived) } }
        items(arrived, { "arrived:${it.path}" }, { "arrived" }) { ArrivedRow(it, Modifier.animateItem()) }
    }
    if (batches.isNotEmpty() || arrived.isNotEmpty()) item("lists-gap") { Spacer(Modifier.height(18.dp)) }
}

@Composable
private fun BatchRow(batch: DownloadBatch, modifier: Modifier) {
    val tokens = LocalBrioTokens.current
    Row(modifier.fillMaxWidth().padding(horizontal = tokens.gutter, vertical = 4.dp).clip(tokens.shapeLarge).background(tokens.tile).padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Folder, null, tint = tokens.textSoft, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(batch.title, color = tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(batchText(batch), color = if (batch.settled && batch.failed.isNotEmpty()) tokens.danger else tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!batch.settled) { Spacer(Modifier.height(8.dp)); BrioProgress(if (batch.total == 0) 0f else (batch.done + batch.skipped + batch.failed.size).toFloat() / batch.total, Modifier.fillMaxWidth()) }
        }
        if (batch.failed.isNotEmpty()) RowIcon(Icons.Rounded.Refresh, t("retry_failed", "Try the failed songs again"), { DesktopDownloadQueue.retryAll(batch.failed) })
        RowIcon(Icons.Rounded.FolderOpen, DesktopStrings["d_open_folder", "Open folder"], { openFolderOrSay(Path.of(batch.folder)) })
        if (batch.settled) RowIcon(Icons.Rounded.Close, DesktopStrings["clear", "Clear"], { DesktopDownloadQueue.clearBatch(batch.id) })
    }
}

@Composable
private fun ArrivedRow(one: DownloadArrival, modifier: Modifier) {
    val tokens = LocalBrioTokens.current
    Row(modifier.fillMaxWidth().padding(horizontal = tokens.gutter).height(46.dp), verticalAlignment = Alignment.CenterVertically) {
        BrioCover(one.song.thumbnailUrl, Modifier.size(34.dp).clip(tokens.shape), px = 96)
        Text("${one.song.title}  ·  ${one.song.artist}", Modifier.weight(1f).padding(horizontal = 12.dp), color = tokens.textSoft, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            when (one.got) { Got.FETCHED -> t("completed", "Completed"); Got.REUSED -> t("copied", "Used the one you have"); Got.THERE -> t("there", "Already available") },
            color = tokens.textDim, style = MaterialTheme.typography.labelMedium, maxLines = 1,
        )
        Spacer(Modifier.width(6.dp))
        RowIcon(Icons.Rounded.FolderOpen, DesktopStrings["d_show_in_folder", "Show in folder"], { showFileOrSay(one.path) })
    }
}

private const val FEW = 4

/** Playlists and albums that have a folder, with what can be done to each. */
@Composable
internal fun SavedLists(work: DownloadWork) {
    val lists by Downloads.library.collections.collectAsState()
    val batches by DesktopDownloadQueue.batches.collectAsState()
    var all by remember { mutableStateOf(false) }
    if (lists.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(bottom = 18.dp)) {
        SectionHead(t("saved_lists", "Playlists and albums") + "  ${lists.size}") {
            if (lists.size > FEW) QuietAction(if (all) DesktopStrings["show_less", "Show less"] else DesktopStrings["show_all", "Show all"]) { all = !all }
        }
        (if (all) lists.take(MOST_SHOWN) else lists.take(FEW)).forEach { saved -> SavedListRow(work, saved, batches[saved.id]) }
    }
}

/** shortcut: older lists than these are not shown; make this part of the page's own lazy list if anyone keeps more. */
private const val MOST_SHOWN = 100

@Composable
private fun SavedListRow(work: DownloadWork, saved: SavedCollection, batch: DownloadBatch?) {
    val tokens = LocalBrioTokens.current
    val here by produceState<Int?>(null, saved, batch?.done) { value = withContext(Dispatchers.IO) { runCatching { Downloads.desk.filesOf(saved).count { it != null } }.getOrNull() } }
    Row(Modifier.fillMaxWidth().padding(horizontal = tokens.gutter).height(56.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (saved.album) BitChordIcons.MusicNote else Icons.Rounded.Folder, null, tint = tokens.textDim, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(saved.title, color = tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                (here?.let { if (it == saved.songs.size) songCount(it) else t("some_here", "%d of %d songs here").format(it, saved.songs.size) } ?: songCount(saved.songs.size)) + " · " + saved.folder,
                color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        RowIcon(Icons.Rounded.FolderOpen, DesktopStrings["d_open_folder", "Open folder"], { openFolderOrSay(Path.of(saved.folder)) })
        MenuButton(Icons.Rounded.MoreHoriz, DesktopStrings["more", "More"]) {
            listOf(
                BrioMenuEntry.Item(t("get_missing", "Download missing songs"), BitChordIcons.Download, enabled = batch?.settled != false) { work.again(saved) },
                BrioMenuEntry.Item(t("open_metadata", "Open in Brio Metadata"), Icons.Rounded.AutoFixHigh) { work.inMetadata(saved) },
                BrioMenuEntry.Item(t("write_list", "Save the playlist file again"), BitChordIcons.Queue) { work.writeList(saved) },
                BrioMenuEntry.Item(t("review_left", "Songs no longer in the list…"), Icons.Rounded.DeleteOutline) { work.review(saved) },
                BrioMenuEntry.Divider,
                BrioMenuEntry.Item(t("forget", "Take off this list (files stay)"), Icons.Rounded.Close) { Downloads.library.forget(saved.id) },
            )
        }
    }
}

// ── Settings ────────────────────────────────────────────────────────────────

@Composable
internal fun DownloadFolderSettings(work: DownloadWork, folder: Path) {
    val settings = Downloads.desk.settings
    var playlists by remember { mutableStateOf(settings.playlists) }
    var albums by remember { mutableStateOf(settings.albums) }
    var reuse by remember { mutableStateOf(settings.reuse) }
    var numbers by remember { mutableStateOf(settings.numbers) }
    var lists by remember { mutableStateOf(settings.lists) }
    var mode by remember { mutableStateOf(settings.mode) }
    SettingsGroup(t("organize", "Download folders"), Icons.Rounded.Folder) {
        SettingsToggle(t("playlist_folders", "A folder for each playlist"), t("playlist_folders_detail", "Download all on a playlist puts its songs in a folder of their own"), playlists) { playlists = it; settings.playlists = it }
        SettingsToggle(t("album_folders", "Folders for albums"), t("album_folders_detail", "Download all on an album sorts it by artist and album"), albums) { albums = it; settings.albums = it }
        val storage = t("storage", "How playlists keep their songs")
        if (settingsRowVisible(storage)) {
            Text(storage, Modifier.padding(top = 13.dp), style = MaterialTheme.typography.bodyLarge)
            Text(t("storage_${mode.name.lowercase()}_detail", mode.detail), color = DesktopSecondary, style = MaterialTheme.typography.bodyMedium)
            SettingsChoice(StorageMode.entries, mode, { mode = it; settings.mode = it }, Modifier.padding(vertical = 10.dp)) { t("storage_${it.name.lowercase()}", it.label) }
        }
        SettingsToggle(t("reuse", "Use files you already have"), t("reuse_detail", "A song that is on this computer in the same recording and quality is not downloaded again"), reuse) { reuse = it; settings.reuse = it }
        SettingsToggle(t("numbers", "Number the songs of a playlist"), t("numbers_detail", "Puts 01, 02, 03 before each name, for players that sort by name"), numbers) { numbers = it; settings.numbers = it }
        SettingsToggle(t("lists", "Save playlist files (M3U8)"), t("lists_detail", "Other players can open these. Whether a device plays the songs depends on the formats it supports"), lists) { lists = it; settings.lists = it }
        val example = t("example", "What it looks like")
        if (settingsRowVisible(example)) {
            val tokens = LocalBrioTokens.current
            val lines = remember(folder, playlists, albums, numbers, lists, mode) { DownloadLayout.example(folder, DesktopDownloadManager.flat(), settings) }
            Text(example, Modifier.padding(top = 13.dp, bottom = 8.dp), style = MaterialTheme.typography.bodyLarge)
            Box(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(tokens.shape).background(tokens.tile).padding(14.dp)) {
                Text(lines.joinToString("\n"), color = DesktopSecondary, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            }
        }
        val old = remember(folder) { DesktopDownloadManager.legacyFolder.takeIf(Files::isDirectory) }
        val bring = t("bring", "Bring your ReChord downloads to Brio")
        if (old != null && settingsRowVisible(bring)) {
            Text(bring, Modifier.padding(top = 13.dp), style = MaterialTheme.typography.bodyLarge)
            Text(t("bring_detail", "Copies them out of %s. You see how much there is first, and nothing old is removed without asking").format(old), color = DesktopSecondary, style = MaterialTheme.typography.bodyMedium)
            BrioButton(t("bring_look", "See what is there"), { work.look(folder.takeIf { it != old } ?: DesktopDownloadManager.defaultFolder) }, Modifier.padding(vertical = 10.dp), icon = Icons.Rounded.DriveFileMove)
        }
    }
}
