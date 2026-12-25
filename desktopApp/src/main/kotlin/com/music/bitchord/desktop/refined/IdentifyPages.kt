package com.music.bitchord.desktop.refined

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QuestionMark
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Rule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.DesktopFolderPicker
import com.music.bitchord.desktop.DesktopPlaylist
import com.music.bitchord.desktop.DesktopSoundReport
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.desktop.SoundPicture
import com.music.bitchord.desktop.metadata.TrackFile
import com.music.bitchord.desktop.metadata.albumKey
import com.music.bitchord.desktop.resolve.Certainty
import com.music.bitchord.desktop.resolve.FileSound
import com.music.bitchord.desktop.resolve.Fit
import com.music.bitchord.desktop.resolve.Identified
import com.music.bitchord.desktop.resolve.IdentifyDesk
import com.music.bitchord.desktop.resolve.IdentifyDesk.Companion.sure
import com.music.bitchord.desktop.resolve.RecordingKind
import com.music.bitchord.desktop.resolve.Standing
import com.music.bitchord.desktop.resolve.Weighed
import com.music.bitchord.desktop.resolve.clock
import com.music.bitchord.desktop.resolve.kindOf
import com.music.bitchord.desktop.resolve.weigh
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun r(key: String, text: String) = DesktopStrings["rs_$key", text]

/** What the Identify page needs of the app: where songs come from, and Metadata to send them on to. */
internal class IdentifyArgs(
    val desk: IdentifyDesk,
    val playlists: List<DesktopPlaylist>,
    /** Every song of Brio's with a file, or only those with something missing. */
    val library: suspend (incomplete: Boolean) -> List<Identified>,
    val folder: suspend (Path) -> List<Identified>,
    val files: suspend (List<Path>) -> List<Identified>,
    /** Opens these in Brio Metadata, with what was confirmed ready to be looked over. Nothing is written by it. */
    val onReview: (List<Identified>) -> Unit,
)

internal enum class IdentifyFilter(val label: String) {
    ALL("Everything"), REVIEW("Needs your choice"), STRONG("Strong matches"), CONFIRMED("Confirmed"), NONE("No reliable match"), FAILED("Failed"), WAITING("Waiting");

    fun shows(one: Identified) = when (this) {
        ALL -> true
        CONFIRMED -> one.confirmed != null
        WAITING -> one.standing == Standing.WAITING
        FAILED -> one.standing == Standing.FAILED
        STRONG -> one.sure
        NONE -> looked(one) && one.judgement.certainty == Certainty.NONE
        REVIEW -> looked(one) && (one.judgement.certainty == Certainty.POSSIBLE || one.judgement.certainty == Certainty.AMBIGUOUS)
    }
    private fun looked(one: Identified) = one.confirmed == null && one.standing == Standing.LOOKED
}

@Composable
internal fun IdentifyPage(args: IdentifyArgs, bottom: Dp, list: LazyListState, compare: LazyListState) {
    LaunchedEffect(args.desk) { args.desk.load() }
    val opened = args.desk.opened
    if (opened != null) Compare(args, opened, bottom, compare) else IdentifyList(args, bottom, list)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IdentifyList(args: IdentifyArgs, bottom: Dp, list: LazyListState) {
    val tokens = LocalBrioTokens.current
    val desk = args.desk
    val scope = rememberCoroutineScope()
    val all = desk.entries ?: return
    var filter by remember { mutableStateOf(IdentifyFilter.ALL) }
    var words by remember { mutableStateOf("") }
    var clearing by remember { mutableStateOf(false) }
    val shown = remember(all, filter, words) {
        val typed = words.trim().lowercase()
        all.filter { one -> filter.shows(one) && (typed.isEmpty() || listOfNotNull(one.wanted.title, one.wanted.artist, one.wanted.album, one.file, one.chosen?.title, one.chosen?.artist).any { typed in it.lowercase() }) }.asReversed()
    }
    val counts = remember(all) { IdentifyFilter.entries.associateWith { kind -> all.count(kind::shows) } }
    val sure = remember(shown) { shown.filter { it.sure } }
    val confirmed = remember(shown) { shown.filter { it.confirmed != null && it.file != null } }
    LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = bottom + 24.dp)) {
        item("head") { PageHeading(r("identify", "Identify Music"), subtitle = r("identify_detail", "Finds out which recording each song is, and shows what that rests on. Your files are not changed")) }
        item("bar") {
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = tokens.gutter), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(8.dp)) {
                BrioDropdown(
                    if (desk.adding) r("reading_files", "Reading files…") else r("add", "Add music"),
                    listOfNotNull(
                        BrioMenuEntry.Item(r("add_incomplete", "Songs with missing details"), Icons.Rounded.Sell) { desk.add { args.library(true) } },
                        BrioMenuEntry.Item(r("add_all", "All your music"), Icons.Rounded.LibraryMusic) { desk.add { args.library(false) } },
                        BrioMenuEntry.Item(r("add_folder", "A folder…"), Icons.Rounded.Folder) { scope.launch { DesktopFolderPicker.pick(r("add_folder_title", "Choose a folder with music")).firstOrNull()?.let { place -> desk.add { args.folder(place) } } } },
                        BrioMenuEntry.Item(r("add_files", "Files…"), Icons.Rounded.AudioFile) { scope.launch { DesktopFolderPicker.music(r("add_files_title", "Choose music files")).takeIf { it.isNotEmpty() }?.let { files -> desk.add { args.files(files) } } } },
                        args.playlists.filter { it.songs.isNotEmpty() }.takeIf { it.isNotEmpty() }?.let { lists ->
                            BrioMenuEntry.Item(r("add_playlist", "A playlist"), Icons.AutoMirrored.Rounded.PlaylistPlay, submenu = lists.map { one -> BrioMenuEntry.Item(one.title, value = "${one.songs.size}") { desk.add { one.songs.mapNotNull(Identified::of) } } })
                        },
                    ),
                    icon = Icons.Rounded.Add, alignEnd = false,
                )
                if (all.isNotEmpty()) BrioDropdown(
                    r("filter_${filter.name.lowercase()}", filter.label),
                    IdentifyFilter.entries.map { one -> BrioMenuEntry.Item(r("filter_${one.name.lowercase()}", one.label), value = "${counts.getValue(one)}", selected = one == filter) { filter = one } },
                    alignEnd = false,
                )
                if (desk.running != null) BrioButton(DesktopStrings["stop", "Stop"], desk::stop, icon = Icons.Rounded.Stop)
                else if (desk.waiting > 0) BrioButton(r("continue", "Continue with %d").format(desk.waiting), desk::start, icon = Icons.Rounded.PlayArrow, primary = true)
                val failed = shown.filter { it.standing == Standing.FAILED && it.confirmed == null }
                if (failed.isNotEmpty() && desk.running == null) BrioButton(r("retry_failed", "Try %d again").format(failed.size), { desk.retry(failed) }, icon = Icons.Rounded.Refresh)
                if (sure.isNotEmpty()) BrioButton(if (sure.size == 1) r("confirm_one_sure", "Confirm 1 strong match") else r("confirm_sure", "Confirm %d strong matches").format(sure.size), { desk.confirmSure(sure) }, icon = Icons.Rounded.Check)
                if (confirmed.isNotEmpty()) BrioButton(if (confirmed.size == 1) r("review_one", "Review 1 in Metadata") else r("review_n", "Review %d in Metadata").format(confirmed.size), { args.onReview(confirmed) }, icon = Icons.Rounded.Sell)
            }
        }
        if (desk.running != null || desk.adding || desk.note != null) item("going") {
            Column(Modifier.padding(horizontal = tokens.gutter, vertical = 12.dp).widthIn(max = 760.dp).fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                val going = desk.running
                if (going != null || desk.adding) BrioProgress(going?.let { (done, of) -> if (of == 0) null else done / of.toFloat() }, Modifier.fillMaxWidth())
                (desk.note ?: going?.let { (done, of) -> r("going", "%1\$d of %2\$d. One question at a time, as the catalogue asks; you can go on using Brio").format(done, of) })?.let {
                    Text(it, color = tokens.textSoft, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (all.isEmpty()) item("none") {
            BrioMessage(Icons.Rounded.Fingerprint, r("identify_none", "Nothing to identify yet"), r("identify_none_detail", "Add songs, and Brio asks MusicBrainz and Apple's public catalogue about them. Only a song's title, artist, length and code are sent, never the file."))
        } else {
            item("find") {
                Row(Modifier.padding(horizontal = tokens.gutter, vertical = 12.dp).widthIn(max = 760.dp).fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    BrioSearchField(words, { words = it }, r("find_in", "Search what was identified"), Modifier.weight(1f))
                    BrioIconButton(Icons.Rounded.DeleteOutline, r("clear_shown", "Take these off the list"), { clearing = true }, enabled = shown.isNotEmpty())
                }
            }
            if (shown.isEmpty()) item("none_here") { Text(r("none_here", "Nothing here with that filter"), Modifier.padding(horizontal = tokens.gutter, vertical = 20.dp), color = tokens.textDim, style = MaterialTheme.typography.bodyMedium) }
            items(shown, { it.key }, { "song" }) { IdentifiedRow(it) { desk.searchTroubleOff(); desk.open = it.key } }
        }
    }
    if (clearing) BrioConfirm(
        r("clear_shown_title", "Take %d off the list?").format(shown.size),
        shown.count { it.confirmed != null }.let { if (it > 0) r("clear_shown_confirmed", "%d of them are confirmed by you, and that is forgotten too. Your music stays as it is.").format(it) else r("clear_shown_detail", "What was found for them is forgotten. Your music stays as it is.") },
        DesktopStrings["remove", "Remove"], { desk.remove(shown) },
    ) { clearing = false }
}

private class Mark(val icon: ImageVector, val ink: Color, val text: String)

@Composable
private fun mark(one: Identified): Mark {
    val tokens = LocalBrioTokens.current
    return when {
        one.confirmed != null -> Mark(Icons.Rounded.Verified, tokens.good, r("confirmed", "Confirmed by you"))
        one.standing == Standing.WAITING -> Mark(Icons.Rounded.HourglassEmpty, tokens.textDim, r("waiting_one", "Waiting"))
        one.standing == Standing.FAILED -> Mark(Icons.Rounded.ErrorOutline, tokens.care, r("failed_one", "Could not be looked up"))
        else -> mark(one.judgement.certainty)
    }
}

@Composable
private fun mark(certainty: Certainty): Mark {
    val tokens = LocalBrioTokens.current
    val text = r("sure_${certainty.name.lowercase()}", certainty.label)
    return when (certainty) {
        Certainty.STRONG -> Mark(Icons.Rounded.Check, tokens.good, text)
        Certainty.POSSIBLE -> Mark(Icons.Rounded.QuestionMark, tokens.care, text)
        Certainty.AMBIGUOUS -> Mark(Icons.Rounded.Rule, tokens.care, text)
        Certainty.NONE -> Mark(Icons.Rounded.Close, tokens.textDim, text)
    }
}

@Composable
private fun IdentifiedRow(one: Identified, onOpen: () -> Unit) {
    val tokens = LocalBrioTokens.current
    val mark = mark(one)
    val found = one.chosen ?: one.judgement.best?.listing
    Row(
        Modifier.fillMaxWidth().padding(horizontal = tokens.gutter - 10.dp).brioClick(tokens.shape, pressScale = 0.995f, onClick = onOpen).padding(horizontal = 10.dp, vertical = 8.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(one.wanted.title, color = tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(one.wanted.artist, one.wanted.album, one.wanted.seconds?.let(::clock)).filter(String::isNotBlank).joinToString(" · "), color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(Modifier.weight(1f)) {
            if (found != null) {
                Text(found.title, color = tokens.textSoft, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(found.artist, found.release(one.wanted.album)?.title, found.provider).joinToString(" · "), color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else if (one.trouble.isNotEmpty()) Text(one.trouble, color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Row(Modifier.weight(0.6f), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            Icon(mark.icon, null, Modifier.size(15.dp), tint = mark.ink)
            Text(mark.text, color = mark.ink, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ── Comparing ───────────────────────────────────────────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Compare(args: IdentifyArgs, one: Identified, bottom: Dp, list: LazyListState) {
    val tokens = LocalBrioTokens.current
    val desk = args.desk
    val judged = one.judgement
    // Every candidate, also the ones another song altogether: a pasted link is shown whatever it is to.
    val all = remember(one) { judged.ranked + one.listings.filter { listing -> judged.ranked.none { it.listing.id == listing.id } }.map { weigh(one.wanted, it) } }
    var picked by remember(one.key) { mutableStateOf<String?>(null) }
    val now = all.firstOrNull { it.listing.id == picked } ?: all.firstOrNull { it.listing.id == one.confirmed } ?: all.firstOrNull()
    val mark = mark(one)
    LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = bottom + 24.dp)) {
        item("head") {
            Row(Modifier.fillMaxWidth().padding(start = tokens.gutter - 8.dp, end = tokens.gutter, top = 18.dp, bottom = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                BrioIconButton(Icons.AutoMirrored.Rounded.ArrowBack, DesktopStrings["back", "Back"], { desk.open = null })
                Column(Modifier.weight(1f)) {
                    Text(one.wanted.title, color = tokens.text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(mark.icon, null, Modifier.size(15.dp), tint = mark.ink)
                        Text(mark.text + if (one.confirmed == null && one.standing == Standing.LOOKED) ". " + r("sure_${judged.certainty.name.lowercase()}_detail", judged.certainty.detail) else "", color = mark.ink, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        if (now != null) {
            item("table") { Sides(one, now) }
            item("evidence") { Evidence(now) }
        }
        item("do") {
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = tokens.gutter, vertical = 12.dp), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(8.dp)) {
                if (now != null && one.confirmed != now.listing.id) BrioButton(r("confirm", "This is the recording"), { desk.confirm(one, now.listing) }, icon = Icons.Rounded.Check, primary = true)
                if (one.confirmed != null) BrioButton(r("unconfirm", "Take back my choice"), { desk.unconfirm(one) }, icon = Icons.Rounded.Undo)
                if (one.confirmed != null && one.file != null) BrioButton(r("review_this", "Review in Metadata"), { args.onReview(listOf(one)) }, icon = Icons.Rounded.Sell, primary = one.confirmed == now?.listing?.id)
                if (one.confirmed == null && desk.running == null) BrioButton(r("look_again", "Look up again"), { desk.retry(listOf(one)) }, icon = Icons.Rounded.Refresh)
                BrioButton(r("take_off", "Take off the list"), { desk.remove(listOf(one)) }, icon = Icons.Rounded.DeleteOutline)
            }
        }
        if (all.size > 1) {
            item("others") { SectionHead(r("candidates", "Candidates  %d").format(all.size), subtitle = r("candidates_detail", "Choose one to compare it")) }
            items(all, { "one:" + it.listing.provider + it.listing.id }, { "candidate" }) { CandidateRow(it, it === now, it.listing.id == one.confirmed) { picked = it.listing.id } }
        }
        item("by_hand") {
            var text by remember(one.key) { mutableStateOf("") }
            Column(Modifier.padding(horizontal = tokens.gutter, vertical = 16.dp).widthIn(max = 760.dp).fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                Text(r("by_hand", "Not the right one?"), color = tokens.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    BrioSearchField(text, { text = it }, r("by_hand_hint", "Artist - title, an ISRC, or a Spotify, Apple Music or Deezer link"), Modifier.weight(1f), onSearch = { desk.look(one, text) })
                    BrioButton(r("find", "Find"), { desk.look(one, text) }, icon = Icons.Rounded.Search, enabled = text.isNotBlank() && !desk.searching)
                }
                if (desk.searching) BrioProgress(null, Modifier.fillMaxWidth())
                desk.searchTrouble?.let { Text(it, color = tokens.care, style = MaterialTheme.typography.bodySmall) }
            }
        }
        one.file?.let { file -> item("sound") { FileFacts(Path.of(file)) } }
    }
}

/** The song as the listener has it beside the recording as a catalogue describes it, line by line. */
@Composable
private fun Sides(one: Identified, now: Weighed) {
    val tokens = LocalBrioTokens.current
    val wanted = one.wanted
    val on = now.release
    val mine = kindOf(wanted.title, album = wanted.album)
    val own by produceState<TrackFile?>(null, one.file) { value = one.file?.let { path -> withContext(Dispatchers.IO) { runCatching { TrackFile.read(Path.of(path)) }.getOrNull() } } }
    fun same(a: String?, b: String?) = a != null && b != null && albumKey(a) == albumKey(b)
    Column(Modifier.padding(horizontal = tokens.gutter, vertical = 8.dp).widthIn(max = 980.dp).fillMaxWidth().brioCard(tokens.shapeLarge).padding(16.dp), Arrangement.spacedBy(7.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Text("", Modifier.weight(0.45f))
            Row(Modifier.weight(1f), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                val held = own
                if (held != null) FileCover(held, 64.dp) else BrioCover(wanted.cover, Modifier.size(64.dp).clip(tokens.shape), px = 128)
                Column {
                    Text(r("yours", "Your song"), color = tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(when (wanted.from) { Identified.FROM_FILE -> r("from_tags", "From the file's tags"); Identified.FROM_NAME -> r("from_name", "From the file's name"); "" -> ""; else -> r("described", "As described by %s").format(wanted.from) }, color = tokens.textDim, style = MaterialTheme.typography.bodySmall)
                }
            }
            Row(Modifier.weight(1f), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                BrioCover(now.listing.coverFor(on), Modifier.size(64.dp).clip(tokens.shape), px = 128)
                Column {
                    Text(r("candidate", "Candidate"), color = tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(r("reported", "Reported by %s").format(now.listing.provider), color = tokens.textDim, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Line(r("l_title", "Title"), wanted.title, now.listing.title)
        Line(r("l_artist", "Artist"), wanted.artist, now.listing.artist)
        Line(r("l_length", "Length"), wanted.seconds?.let(::clock), now.listing.seconds?.let(::clock), wanted.seconds != null && now.listing.seconds != null && kotlin.math.abs(wanted.seconds - now.listing.seconds) <= 2)
        Line(r("l_version", "Version"), kindName(mine.kind), kindName(now.kind.kind), mine.kind == now.kind.kind || mine.kind == RecordingKind.UNSTATED || now.kind.kind == RecordingKind.UNSTATED, detail = now.kind.because)
        Line(r("l_album", "Release"), wanted.album, on?.title, same(wanted.album, on?.title), detail = on?.types?.joinToString(", ").orEmpty())
        Line(r("l_date", "Released"), wanted.date, on?.date, wanted.date != null && on?.date != null && (wanted.date.startsWith(on.date) || on.date.startsWith(wanted.date)))
        Line("ISRC", wanted.isrc, now.listing.isrcs.joinToString(", ").ifEmpty { null }, now.identified)
    }
}

private fun kindName(kind: RecordingKind) = r("kind_${kind.name.lowercase()}", kind.label)

@Composable
private fun Line(label: String, mine: String?, theirs: String?, same: Boolean = mine != null && theirs != null && albumKey(mine) == albumKey(theirs), detail: String = "") {
    val tokens = LocalBrioTokens.current
    val blank = r("not_stated", "Not stated")
    // Only a difference between two things that are both there is one.
    val odd = !same && !mine.isNullOrBlank() && !theirs.isNullOrBlank()
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp)) {
        Text(label, Modifier.weight(0.45f), color = tokens.textDim, style = MaterialTheme.typography.bodySmall)
        Text(mine?.ifBlank { null } ?: blank, Modifier.weight(1f), color = if (mine.isNullOrBlank()) tokens.textDim else tokens.text, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Column(Modifier.weight(1f)) {
            Text(theirs?.ifBlank { null } ?: blank, color = if (theirs.isNullOrBlank()) tokens.textDim else if (odd) tokens.care else tokens.text, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (detail.isNotEmpty()) Text(detail, color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Evidence(now: Weighed) {
    val tokens = LocalBrioTokens.current
    Column(Modifier.padding(horizontal = tokens.gutter, vertical = 6.dp).widthIn(max = 980.dp).fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
        if (now.verdict.agrees.isNotEmpty()) Said(Icons.Rounded.Check, tokens.good, r("agrees", "Agrees: %s").format(now.verdict.agrees.joinToString(", ")))
        if (now.verdict.differs.isNotEmpty()) Said(Icons.Rounded.QuestionMark, tokens.care, r("differs", "Differs or not known: %s").format(now.verdict.differs.joinToString(", ")))
    }
}

@Composable
private fun Said(icon: ImageVector, ink: Color, text: String) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(icon, null, Modifier.size(15.dp), tint = ink)
    Text(text, color = LocalBrioTokens.current.textSoft, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun CandidateRow(one: Weighed, picked: Boolean, confirmed: Boolean, onPick: () -> Unit) {
    val tokens = LocalBrioTokens.current
    val (icon, ink) = when { confirmed -> Icons.Rounded.Verified to tokens.good; one.verdict.fit == Fit.SAME -> Icons.Rounded.Check to tokens.good; one.verdict.fit == Fit.CHECK -> Icons.Rounded.QuestionMark to tokens.care; else -> Icons.Rounded.Close to tokens.textDim }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = tokens.gutter - 10.dp).brioClick(tokens.shape, pressScale = 0.995f, onClick = onPick).padding(horizontal = 10.dp, vertical = 7.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(16.dp), tint = ink)
        Column(Modifier.weight(1.2f)) {
            Text(one.listing.title, color = if (picked) tokens.accent else tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(one.listing.artist, one.release?.title, one.release?.date?.take(4), one.listing.seconds?.let(::clock)).joinToString(" · "), color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(Modifier.weight(1f)) {
            Text(kindName(one.kind.kind) + " · " + one.listing.provider, color = tokens.textSoft, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text((one.verdict.differs.ifEmpty { one.verdict.agrees }).joinToString(", "), color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** What Brio read from the file itself, apart from anything a catalogue says. */
@Composable
private fun FileFacts(file: Path) {
    val tokens = LocalBrioTokens.current
    val there by produceState<Boolean?>(null, file) { value = withContext(Dispatchers.IO) { Files.isRegularFile(file) } }
    val sound by produceState<FileSound?>(null, file) { value = withContext(Dispatchers.IO) { IdentifyDesk.sound(file) } }
    val revision by DesktopSoundReport.revision.collectAsState()
    var asked by remember(file) { mutableStateOf(false) }
    val picture by produceState<SoundPicture?>(null, file, revision, there) { if (there == true) value = withContext(Dispatchers.IO) { DesktopSoundReport.picture(file, null) } }
    Column(Modifier.padding(horizontal = tokens.gutter, vertical = 10.dp).widthIn(max = 980.dp).fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
        Text(r("file_sound", "The file itself"), color = tokens.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(file.toString(), color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (there == false) return@Column Text(r("file_gone", "The file is not there just now. Its drive may be unplugged"), color = tokens.care, style = MaterialTheme.typography.bodyMedium)
        sound?.let { Text(r("file_read", "Read by Brio: %s").format(it.format.summary) + " · " + "%.1f MB".format(java.util.Locale.ROOT, it.size / 1048576.0), color = tokens.textSoft, style = MaterialTheme.typography.bodyMedium) }
        val drawn = picture
        if (drawn == null) {
            if (sound != null) BrioButton(if (asked) r("listening", "Reading the sound…") else r("look_sound", "Look at the sound"), { asked = true; DesktopSoundReport.request(file, null, withPicture = true) }, enabled = !asked)
        } else IdentifyDesk.highest(drawn)?.let { top ->
            val khz = "%.1f".format(java.util.Locale.ROOT, top / 1000.0)
            Text(
                if (sound?.format?.isLossless == true && top < SUSPECT_HZ && drawn.sampleRate >= 44_100) r("sound_low", "The sound ends near %s kHz. A lossless file made from a compressed one often looks like this, but so do many quiet or old recordings. It is a hint, not proof.").format(khz)
                else r("sound_top", "The sound reaches about %s kHz. That alone does not show where the file came from.").format(khz),
                color = tokens.textSoft, style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

private const val SUSPECT_HZ = 19_500
