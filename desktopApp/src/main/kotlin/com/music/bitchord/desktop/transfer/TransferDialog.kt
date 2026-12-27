package com.music.bitchord.desktop.transfer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopFolderPicker
import com.music.bitchord.desktop.DesktopPersistence
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.desktop.metadata.MusicDrive
import com.music.bitchord.desktop.metadata.MusicDrives
import com.music.bitchord.desktop.refined.BrioButton
import com.music.bitchord.desktop.refined.BrioConfirm
import com.music.bitchord.desktop.refined.BrioDialog
import com.music.bitchord.desktop.refined.BrioNotices
import com.music.bitchord.desktop.refined.BrioProgress
import com.music.bitchord.desktop.refined.LocalBrioTokens
import com.music.bitchord.desktop.refined.SettingsChoice
import com.music.bitchord.desktop.refined.brioClick
import com.music.bitchord.ui.components.brioVerticalScroll
import com.music.bitchord.desktop.refined.openFolderOrSay
import com.music.bitchord.desktop.refined.sizeText
import com.music.bitchord.desktop.refined.songCount
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun t(key: String, text: String) = DesktopStrings["tr_$key", text]

/** Sending songs to a device, one lot at a time. It goes on while its window is out of sight. */
@Stable
internal class TransferDesk(private val scope: CoroutineScope, private val store: DesktopPersistence, private val transfer: DeviceTransfer) {
    var songs by mutableStateOf<List<Song>>(emptyList())
        private set
    var open by mutableStateOf(false)
        private set
    var to by mutableStateOf<Path?>(null)
        private set
    var layout by mutableStateOf(TransferLayout.entries.firstOrNull { it.name == store.string(LAYOUT) } ?: TransferLayout.ALBUM_ARTIST_ALBUM)
        private set
    var choice by mutableStateOf(IfThere.SKIP)
    var plan by mutableStateOf<TransferPlan?>(null)
        private set
    var run by mutableStateOf<TransferRun?>(null)
        private set
    private var looking: Job? = null
    private var going: Job? = null

    /** Opens on [wanted], or on the copy still going. */
    fun send(wanted: List<Song>) {
        open = true
        if (run?.over == false) return
        run = null
        choice = IfThere.SKIP
        songs = wanted
        if (to == null) to = store.string(FOLDER).takeIf { it.isNotEmpty() }?.let { runCatching { Path.of(it) }.getOrNull() }
        look()
    }

    fun choose(folder: Path) {
        to = folder
        store.saveString(FOLDER, folder.toString())
        look()
    }

    fun arrange(value: TransferLayout) {
        layout = value
        store.saveString(LAYOUT, value.name)
        look()
    }

    fun browse() {
        scope.launch { DesktopFolderPicker.pick(t("pick", "Choose where to copy to"), to).firstOrNull()?.let(::choose) }
    }

    private fun look() {
        looking?.cancel()
        plan = null
        val folder = to ?: return
        looking = scope.launch {
            // Yesterday's stick may not be in today.
            if (withContext(Dispatchers.IO) { !Files.isDirectory(folder) }) { if (to == folder) to = null; return@launch }
            plan = transfer.plan(songs, folder, layout)
        }
    }

    fun start() {
        val now = TransferRun(plan ?: return, choice)
        run = now
        going = scope.launch {
            transfer.run(now)
            if (!open) BrioNotices.say(result(now), Icons.Rounded.SaveAlt)
        }
    }

    fun stop() { going?.cancel() }

    /** Puts the window away. A copy goes on. */
    fun hide() {
        open = false
        if (run?.over != false) { looking?.cancel(); run = null; plan = null; songs = emptyList() }
    }

    private companion object {
        const val FOLDER = "transfer_folder"
        const val LAYOUT = "transfer_layout"
    }
}

/** "40 songs copied, 1 skipped, 2 not copied". */
internal fun result(run: TransferRun): String = listOfNotNull(
    t("copied", "%s copied").format(songCount(run.copied.size)),
    run.skipped.size.takeIf { it > 0 }?.let { t("skipped", "%d skipped").format(it) },
    run.failed.size.takeIf { it > 0 }?.let { t("failed", "%d not copied").format(it) },
).joinToString(", ")

internal fun leftText(seconds: Long): String = when {
    seconds < 60 -> t("left_seconds", "less than a minute left")
    seconds < 3600 -> t("left_minutes", "about %d min left").format((seconds + 30) / 60)
    else -> t("left_hours", "about %d h %d min left").format(seconds / 3600, seconds % 3600 / 60)
}

@Composable
internal fun TransferDialog(desk: TransferDesk, drives: () -> List<MusicDrive> = MusicDrives::now) {
    if (!desk.open) return
    val run = desk.run
    when {
        run == null -> Choosing(desk, drives)
        !run.over -> Copying(desk, run)
        else -> Finished(desk, run)
    }
}

@Composable
private fun Choosing(desk: TransferDesk, drives: () -> List<MusicDrive>) {
    val tokens = LocalBrioTokens.current
    var found by remember { mutableStateOf(emptyList<MusicDrive>()) }
    // A stick put in while this is open turns up by itself.
    LaunchedEffect(Unit) { while (true) { found = withContext(Dispatchers.IO) { drives() }; delay(2_000) } }
    val plan = desk.plan
    var sure by remember { mutableStateOf(false) }
    val sent = plan?.sent(desk.choice).orEmpty()
    val readOnly = found.any { it.readOnly && desk.to?.startsWith(it.root) == true }
    BrioDialog(
        t("title", "Send to device"), desk::hide, 620.dp, t("subtitle", "Copies your music files as they are. The originals stay where they are."),
        buttons = { close ->
            BrioButton(DesktopStrings["cancel", "Cancel"], close)
            BrioButton(
                if (sent.isEmpty()) t("copy", "Copy") else t("copy_n", "Copy %s").format(songCount(sent.size)),
                { if (desk.choice == IfThere.REPLACE && plan!!.there > 0) sure = true else desk.start() },
                primary = true, enabled = sent.isNotEmpty() && plan!!.fits(desk.choice) && !readOnly,
            )
        },
    ) {
        Column(Modifier.fillMaxWidth().brioVerticalScroll().padding(horizontal = 24.dp), Arrangement.spacedBy(8.dp)) {
            Label(t("where", "Where to"))
            found.forEach { drive ->
                Place(
                    Icons.Rounded.Usb, "${drive.name} (${drive.root.toString().trimEnd('\\')})",
                    if (drive.readOnly) t("read_only", "Read only: nothing can be copied to it") else t("free_of", "%s free of %s").format(sizeText(drive.free), sizeText(drive.size)),
                    desk.to?.startsWith(drive.root) == true,
                ) { desk.choose(drive.root) }
            }
            val elsewhere = desk.to?.takeIf { to -> found.none { to.startsWith(it.root) } }
            Place(
                Icons.Rounded.Folder, elsewhere?.toString() ?: t("any_folder", "Choose a folder…"),
                if (elsewhere != null) t("change", "Click to choose another") else t("any_about", "On this PC, an external disk or a drive"), elsewhere != null, desk::browse,
            )
            desk.to?.takeIf { elsewhere == null }?.let { to ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t("into", "Into %s").format(to), Modifier.weight(1f), color = tokens.textSoft, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    BrioButton(t("folder", "Choose a folder on it…"), desk::browse, icon = Icons.Rounded.FolderOpen)
                }
            }
            Text(
                t("mtp", "A player that Windows shows without a drive letter cannot be used here. Many have a USB storage mode in their settings that gives it one."),
                color = tokens.textDim, style = MaterialTheme.typography.bodySmall,
            )
            Label(t("folders", "Folders there"))
            SettingsChoice(
                listOf(TransferLayout.ALBUM_ARTIST_ALBUM to t("by_album_artist", "Album artist / Album"), TransferLayout.ARTIST_ALBUM to t("by_artist", "Artist / Album"), TransferLayout.ORIGINAL to t("as_here", "Same as here")),
                desk.layout, desk::arrange,
            )
            sent.firstOrNull()?.let { Text(t("example", "For example: %s").format(it.place), color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            if ((plan?.there ?: 0) > 0) {
                Label(t("there", "%s already there").format(songCount(plan!!.there)))
                SettingsChoice(listOf(IfThere.SKIP to t("skip", "Skip"), IfThere.KEEP_BOTH to t("keep_both", "Keep both"), IfThere.REPLACE to t("replace", "Replace")), desk.choice, { desk.choice = it })
            }
            if (desk.to != null) {
                if (plan == null) BrioProgress(null, Modifier.fillMaxWidth().padding(top = 8.dp))
                else {
                    val short = !plan.fits(desk.choice)
                    Text(
                        if (short) t("no_room", "Not enough room: %s is needed and %s is free.").format(sizeText(plan.bytes(desk.choice)), sizeText(plan.free))
                        else listOfNotNull(songCount(sent.size), sizeText(plan.bytes(desk.choice)).ifEmpty { null }, plan.free?.let { t("free", "%s free").format(sizeText(it)) }).joinToString(" · "),
                        Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                        color = if (short) tokens.danger else tokens.text, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
                    )
                    Reasons(t("not_sent", "Not sent"), plan.left)
                }
            }
        }
    }
    if (sure) BrioConfirm(
        t("replace_title", "Replace %s?").format(songCount(plan?.there ?: 0)),
        t("replace_detail", "Those files on the device are written over and cannot be brought back. Your originals on this PC are not touched."),
        t("replace", "Replace"), desk::start,
    ) { sure = false }
}

@Composable
private fun Copying(desk: TransferDesk, run: TransferRun) = BrioDialog(
    t("copying", "Copying to %s").format(run.plan.to), desk::hide, 560.dp,
    buttons = { close ->
        BrioButton(DesktopStrings["stop", "Stop"], desk::stop)
        BrioButton(t("hide", "Go on in the background"), close, primary = true)
    },
) {
    val tokens = LocalBrioTokens.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), Arrangement.spacedBy(12.dp)) {
        Text(run.file, color = tokens.text, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        BrioProgress(if (run.total > 0) (run.bytes.toDouble() / run.total).toFloat() else null, Modifier.fillMaxWidth())
        Text(
            listOfNotNull(
                t("n_of", "%d of %d").format(run.done, run.count),
                t("size_of", "%s of %s").format(sizeText(run.bytes).ifEmpty { "0 MB" }, sizeText(run.total)),
                run.perSecond?.let { t("speed", "%s a second").format(sizeText(it)) },
                run.secondsLeft?.let(::leftText),
            ).joinToString(" · "),
            color = tokens.textSoft, style = MaterialTheme.typography.bodyMedium,
        )
        Text(t("checking", "Each copy is read back and compared with its original."), color = tokens.textDim, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Finished(desk: TransferDesk, run: TransferRun) = BrioDialog(
    if (run.stopped) t("stopped", "Stopped") else if (run.failed.isEmpty()) t("done", "All done") else t("done_some", "Some songs were not copied"), desk::hide, 560.dp,
    buttons = { close ->
        BrioButton(DesktopStrings["d_open_folder", "Open folder"], { openFolderOrSay(run.plan.to) }, icon = Icons.Rounded.FolderOpen)
        BrioButton(DesktopStrings["done", "Done"], close, primary = true)
    },
) {
    val tokens = LocalBrioTokens.current
    Column(Modifier.fillMaxWidth().brioVerticalScroll().padding(horizontal = 24.dp), Arrangement.spacedBy(8.dp)) {
        Text(result(run) + ".", color = tokens.text, style = MaterialTheme.typography.bodyLarge)
        if (run.copied.isNotEmpty()) Text(
            if (run.fromDrive) t("proved", "Every copy was read back from the drive and is the same as its original.") else t("proved_less", "Every copy was read back and is the same as its original, but Windows may have answered from memory."),
            color = tokens.textSoft, style = MaterialTheme.typography.bodyMedium,
        )
        if (run.stopped) Text(t("stopped_about", "The song that was on its way was taken away again. What is copied stays."), color = tokens.textSoft, style = MaterialTheme.typography.bodyMedium)
        if (run.copied.isNotEmpty() && MusicDrives.isRemovable(run.plan.to)) Text(t("eject", "Eject the drive in Windows before you unplug it."), color = tokens.textDim, style = MaterialTheme.typography.bodySmall)
        Reasons(t("not_copied", "Not copied"), run.failed)
        Reasons(t("were_skipped", "Skipped"), run.skipped)
    }
}

/** Which files, and why: the most common reason first. */
@Composable
private fun Reasons(title: String, all: List<LeftOut>) {
    if (all.isEmpty()) return
    val tokens = LocalBrioTokens.current
    Label("$title (${all.size})")
    Column(Modifier.fillMaxWidth().heightIn(max = 180.dp).brioVerticalScroll(), Arrangement.spacedBy(4.dp)) {
        all.groupBy { it.why }.entries.sortedByDescending { it.value.size }.forEach { (why, files) ->
            Text("$why:", color = tokens.textSoft, style = MaterialTheme.typography.bodySmall)
            files.take(SHOWN).forEach { Text(it.name, Modifier.padding(start = 12.dp), color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            if (files.size > SHOWN) Text(t("and_more", "and %d more").format(files.size - SHOWN), Modifier.padding(start = 12.dp), color = tokens.textDim, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private const val SHOWN = 50

@Composable
private fun Label(text: String) = Text(text, Modifier.padding(top = 10.dp), color = LocalBrioTokens.current.textDim, style = MaterialTheme.typography.labelLarge)

@Composable
private fun Place(icon: androidx.compose.ui.graphics.vector.ImageVector, name: String, about: String, chosen: Boolean, onClick: () -> Unit) {
    val tokens = LocalBrioTokens.current
    Row(
        Modifier
            .fillMaxWidth()
            .brioClick(tokens.shape, pressScale = 0.99f, onClick = onClick)
            .background(if (chosen) tokens.selected else tokens.tile)
            .border(1.dp, if (chosen) tokens.accent else tokens.edge, tokens.shape)
            .semantics { role = Role.RadioButton; selected = chosen }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tokens.textSoft, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(name, color = tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(about, color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
