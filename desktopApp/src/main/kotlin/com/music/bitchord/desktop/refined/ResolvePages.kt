package com.music.bitchord.desktop.refined

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QuestionMark
import androidx.compose.material.icons.rounded.Rule
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopSourceKind
import com.music.bitchord.desktop.DesktopStreamFormat
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.desktop.resolve.Copy
import com.music.bitchord.desktop.resolve.Fit
import com.music.bitchord.desktop.resolve.QualityCheck
import com.music.bitchord.desktop.resolve.Recording
import com.music.bitchord.desktop.resolve.ResolveDesk
import com.music.bitchord.desktop.resolve.ResolveHistory
import com.music.bitchord.desktop.resolve.clock

private fun r(key: String, text: String) = DesktopStrings["rs_$key", text]

/** What Brio Resolve's pages need of the app: its one player and its one download list. */
internal class ResolveArgs(
    val desk: ResolveDesk,
    val bottom: Dp,
    val onPlay: (Song) -> Unit,
    val onDownload: (Song) -> Unit,
    val onMatches: () -> Unit,
    /** Finds out which recording it is, in the catalogues rather than the sources. */
    val onIdentify: (Recording) -> Unit,
    val isPlaying: (Song) -> Boolean,
    /** What the player measured of the song playing now. */
    val playing: DesktopStreamFormat?,
    val downloaded: Set<String>,
    val underWay: Set<String>,
)

internal class ResolveScrolls {
    val home = LazyListState()
    val matches = LazyListState()
    val history = LazyListState()
    val identify = LazyListState()
    val compare = LazyListState()
}

@Composable
internal fun ResolveHome(args: ResolveArgs, list: LazyListState) {
    val tokens = LocalBrioTokens.current
    val desk = args.desk
    LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = args.bottom + 24.dp)) {
        item("head") { PageHeading(r("title", "Resolve"), subtitle = r("subtitle", "Paste a link to a song, and find that same recording in your own sources")) }
        item("field") {
            Row(Modifier.padding(horizontal = tokens.gutter).widthIn(max = 760.dp).fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                BrioSearchField(desk.input, { desk.input = it }, r("placeholder", "Song link, ISRC, or song and artist"), Modifier.weight(1f), onSearch = desk::look)
                BrioButton(r("find", "Find"), desk::look, icon = Icons.Rounded.TravelExplore, primary = true, enabled = desk.input.isNotBlank() && !desk.reading)
            }
        }
        item("hint") {
            Text(
                r("hint", "Works with YouTube, YouTube Music, Spotify, Apple Music and Deezer links. Only the song's public details are read; the music itself comes from the sources you have turned on."),
                Modifier.padding(horizontal = tokens.gutter, vertical = 10.dp).widthIn(max = 760.dp), color = tokens.textDim, style = MaterialTheme.typography.bodySmall,
            )
        }
        if (desk.reading) item("reading") { BrioProgress(null, Modifier.padding(horizontal = tokens.gutter, vertical = 12.dp).widthIn(max = 760.dp).fillMaxWidth()) }
        desk.trouble?.let { item("trouble") { BrioMessage(Icons.Rounded.ErrorOutline, r("trouble", "No recording yet"), it) } }
        if (desk.meanings.isNotEmpty()) {
            item("which") { SectionHead(r("which", "Which one do you mean?")) }
            items(desk.meanings, { it.videoId }, { "meaning" }) { song ->
                PlainRow(song.thumbnailUrl, song.title, listOfNotNull(song.artist, song.albumName).joinToString(" · "), song.durationText.orEmpty()) { desk.choose(song) }
            }
        }
        desk.wanted?.let { wanted ->
            item("wanted") { Wanted(wanted) }
            item("found") { Found(args) }
            val best = desk.of(Fit.SAME)
            if (best.isNotEmpty()) items(best.take(3), { it.key }, { "copy" }) { CopyRow(args, it, Modifier.widthIn(max = 760.dp + tokens.gutter * 2)) }
        }
    }
}

/** The recording itself, as the service the link is from describes it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Wanted(recording: Recording) {
    val tokens = LocalBrioTokens.current
    Row(
        Modifier.padding(horizontal = tokens.gutter, vertical = 8.dp).widthIn(max = 760.dp).fillMaxWidth().brioCard(tokens.shapeLarge).padding(16.dp),
        Arrangement.spacedBy(18.dp), Alignment.CenterVertically,
    ) {
        BrioCover(recording.cover, Modifier.size(104.dp).clip(tokens.shapeLarge), px = 240)
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Text(recording.title, color = tokens.text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(recording.artist, color = tokens.textSoft, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                listOfNotNull(recording.album, recording.date?.take(4), recording.seconds?.let(::clock), recording.isrc?.let { "ISRC $it" }).forEach {
                    Text(it, color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (recording.from.isNotEmpty()) Text(r("described", "As described by %s").format(recording.from), color = tokens.textDim, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Found(args: ResolveArgs) {
    val tokens = LocalBrioTokens.current
    val desk = args.desk
    val same = desk.of(Fit.SAME).size
    Column(Modifier.padding(horizontal = tokens.gutter, vertical = 10.dp).widthIn(max = 760.dp).fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        if (desk.asking) BrioProgress(null, Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Text(
                when {
                    same > 0 -> if (same == 1) r("one_same", "1 copy of this recording") else r("n_same", "%d copies of this recording").format(same)
                    desk.asking -> r("asking", "Asking your sources…")
                    desk.answers.none { !it.leftOut } -> r("no_sources", "No source is turned on. Add one in Settings, Sources")
                    else -> r("none_same", "None of your sources has a copy that is surely this recording. Whatever is playing stays as it is.")
                },
                Modifier.weight(1f), color = if (same > 0) tokens.good else tokens.textSoft, style = MaterialTheme.typography.bodyMedium,
            )
            desk.wanted?.let { wanted -> BrioButton(r("identify_this", "Identify"), { args.onIdentify(wanted) }, icon = Icons.Rounded.Fingerprint) }
            if (desk.copies.isNotEmpty()) BrioButton(r("see_all", "See all %d").format(desk.copies.size), args.onMatches, icon = Icons.Rounded.Rule)
        }
    }
}

@Composable
internal fun ResolveMatches(args: ResolveArgs, list: LazyListState) {
    val tokens = LocalBrioTokens.current
    val desk = args.desk
    val wanted = desk.wanted
    if (wanted == null) return BrioMessage(Icons.Rounded.Rule, r("no_matches", "Nothing to compare yet"), r("no_matches_detail", "Paste a song link on the Resolve page, and the copies your sources have are compared here."))
    LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = args.bottom + 24.dp)) {
        item("head") { PageHeading(r("matches", "Source Matches"), subtitle = listOf(wanted.title, wanted.artist).filter(String::isNotBlank).joinToString(" · ")) }
        if (desk.asking) item("asking") { BrioProgress(null, Modifier.padding(horizontal = tokens.gutter).fillMaxWidth()) }
        group(args, Fit.SAME, r("group_same", "This recording"), r("group_same_detail", "Title, artist, version and length all agree"))
        group(args, Fit.CHECK, r("group_check", "Check before you choose"), r("group_check_detail", "Close, but something differs or is not stated"))
        group(args, Fit.OTHER, r("group_other", "Other versions and songs"), r("group_other_detail", "Not the recording you asked for. Brio never picks one of these for you"))
        item("sources") { SectionHead(r("asked", "Sources asked")) }
        items(desk.answers, { "source:" + it.source.id }, { "source" }) { answer ->
            Row(Modifier.fillMaxWidth().padding(horizontal = tokens.gutter, vertical = 6.dp), Arrangement.spacedBy(12.dp)) {
                Text(answer.source.name, Modifier.weight(1f), color = tokens.textSoft, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    when {
                        answer.leftOut -> r("left_out", "Left out by your sound quality setting")
                        answer.silent -> r("silent", "Did not answer")
                        answer.copies.isEmpty() -> r("has_none", "Has nothing like it")
                        else -> r("has_n", "%d found").format(answer.copies.size)
                    },
                    color = tokens.textDim, style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

private fun LazyListScope.group(args: ResolveArgs, fit: Fit, title: String, detail: String) {
    val copies = args.desk.of(fit)
    if (copies.isEmpty()) return
    item("group:$fit") { SectionHead("$title  ${copies.size}", subtitle = detail) }
    items(copies, { it.key }, { "copy" }) { CopyRow(args, it) }
}

/** The quality a source claims, always said as its claim. */
private fun claim(copy: Copy): String = when (copy.claim) {
    3 -> r("says_hires", "Source says Hi-Res lossless")
    2 -> r("says_lossless", "Source says lossless")
    1 -> r("says_high", "Source says high quality")
    else -> if (copy.source.source.kind == DesktopSourceKind.YOUTUBE) r("compressed", "Compressed") else r("says_nothing", "Quality not stated")
}

private fun DesktopStreamFormat.plain(): String {
    val kind = if (isDolbyAtmos) "Dolby Atmos" else if (isHiRes) r("hires", "Hi-Res lossless") else if (isLossless) r("lossless", "Lossless") else r("lossy", "Compressed")
    val rate = sampleRateHz?.let { "%s kHz".format(java.util.Locale.ROOT, if (it % 1000 == 0) "${it / 1000}" else "${it / 1000.0}") }
    return listOfNotNull(kind, codecLabel, bitDepth?.takeIf { isLossless }?.let { "$it-bit" }, rate, kbps?.takeIf { !isLossless && it > 0 }?.let { "$it kbps" }).joinToString(" · ")
}

@Composable
private fun CopyRow(args: ResolveArgs, copy: Copy, modifier: Modifier = Modifier) {
    val tokens = LocalBrioTokens.current
    val desk = args.desk
    val fit = copy.verdict.fit
    val (icon, ink) = mark(fit, tokens)
    val check = desk.checks[copy.key]
    val playing = args.isPlaying(copy.song)
    Row(modifier.fillMaxWidth().padding(horizontal = tokens.gutter, vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        BrioCover(copy.song.thumbnailUrl, Modifier.size(48.dp).clip(tokens.shape), px = 96)
        Column(Modifier.weight(1.3f)) {
            Text(copy.song.title, color = if (playing) tokens.accent else tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(copy.song.artist, copy.song.albumName, copy.song.durationText).filter(String::isNotBlank).joinToString(" · "), color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 2.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
                Icon(icon, null, Modifier.size(13.dp), tint = ink)
                Text(
                    if (fit == Fit.SAME) copy.verdict.agrees.joinToString(", ") + if (copy.verdict.differs.isEmpty()) "" else " · " + copy.verdict.differs.joinToString(", ")
                    else (listOfNotNull(copy.verdict.version) + copy.verdict.differs).distinct().joinToString(" · "),
                    color = ink, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Column(Modifier.weight(0.9f)) {
            Text(copy.source.source.name, color = tokens.textSoft, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                when {
                    playing && args.playing != null -> r("playing_now", "Playing: %s").format(args.playing.plain())
                    check == QualityCheck.Asking -> r("checking", "Checking…")
                    check is QualityCheck.Offers -> r("offers", "Offers: %s").format(check.format.plain())
                    check == QualityCheck.Nothing -> r("offers_nothing", "Cannot be played from here now")
                    else -> claim(copy)
                },
                color = if (check == QualityCheck.Nothing) tokens.care else tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            BrioIconButton(Icons.Rounded.GraphicEq, r("check", "Check the quality it offers"), { desk.check(copy) }, enabled = check != QualityCheck.Asking)
            if (copy.source.saysDownloads) {
                val have = copy.song.videoId in args.downloaded
                val coming = copy.song.videoId in args.underWay
                BrioIconButton(
                    if (have) Icons.Rounded.Check else Icons.Rounded.Download,
                    if (have) DesktopStrings["d_downloaded", "Downloaded"] else if (coming) r("saving", "Downloading") else DesktopStrings["download", "Download"],
                    { args.onDownload(desk.song(copy)); desk.saved(copy) }, enabled = !have && !coming, active = have,
                )
            }
            BrioIconButton(
                Icons.Rounded.PlayArrow, if (fit == Fit.OTHER) r("play_other", "Play this other version") else r("play", "Play this copy"),
                { args.onPlay(desk.song(copy)); desk.played(copy) }, active = playing,
            )
        }
    }
}

private fun mark(fit: Fit, tokens: BrioTokens): Pair<ImageVector, Color> = when (fit) {
    Fit.SAME -> Icons.Rounded.Check to tokens.good
    Fit.CHECK -> Icons.Rounded.QuestionMark to tokens.care
    Fit.OTHER -> Icons.Rounded.Close to tokens.textDim
}

@Composable
internal fun ResolveHistoryPage(desk: ResolveDesk, bottom: Dp, list: LazyListState, onOpen: (Recording) -> Unit) {
    val tokens = LocalBrioTokens.current
    LaunchedEffect(desk) { desk.readHistory() }
    var asking by remember { mutableStateOf(false) }
    val history = desk.history ?: return
    if (history.isEmpty()) return BrioMessage(Icons.Rounded.History, r("no_history", "Nothing looked for yet"), r("no_history_detail", "Recordings you look for are listed here, on this computer only."))
    var words by remember { mutableStateOf("") }
    val shown = remember(history, words) { words.trim().lowercase().let { typed -> if (typed.isEmpty()) history else history.filter { typed in "${it.recording.title} ${it.recording.artist} ${it.recording.album.orEmpty()} ${it.source}".lowercase() } } }
    LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = bottom + 24.dp)) {
        item("head") { PageHeading(r("history", "Resolve History"), subtitle = r("history_detail", "Kept on this computer only")) { BrioButton(DesktopStrings["clear", "Clear"], { asking = true }, icon = Icons.Rounded.DeleteOutline) } }
        item("find") { BrioSearchField(words, { words = it }, r("find_history", "Search this history"), Modifier.padding(horizontal = tokens.gutter).padding(bottom = 10.dp).widthIn(max = 760.dp).fillMaxWidth()) }
        items(shown, { with(ResolveHistory) { it.recording.key }.toString() }, { "entry" }) { entry ->
            val did = when (entry.did) {
                "played" -> r("did_play", "Played from %s").format(entry.source)
                "saved" -> r("did_save", "Downloaded from %s").format(entry.source)
                else -> if (entry.same == 1) r("one_same", "1 copy of this recording") else if (entry.same > 0) r("n_same", "%d copies of this recording").format(entry.same) else r("did_none", "No sure copy found")
            }
            PlainRow(entry.recording.cover, entry.recording.title, listOfNotNull(entry.recording.artist, entry.recording.album).joinToString(" · "), did, whenText(entry.at), { desk.forget(entry) }) { onOpen(entry.recording) }
        }
    }
    if (asking) BrioConfirm(r("clear_title", "Clear Resolve History?"), r("clear_detail", "The list is emptied. Your music and downloads stay."), DesktopStrings["clear", "Clear"], desk::clearHistory) { asking = false }
}

@Composable
private fun PlainRow(cover: String?, title: String, detail: String, end: String, end2: String = "", onForget: (() -> Unit)? = null, onClick: () -> Unit) {
    val tokens = LocalBrioTokens.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = tokens.gutter - 10.dp).brioClick(tokens.shape, pressScale = 0.995f, onClick = onClick).padding(horizontal = 10.dp, vertical = 7.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        BrioCover(cover, Modifier.size(42.dp).clip(tokens.shape), px = 96)
        Column(Modifier.weight(1f)) {
            Text(title, color = tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End) {
            if (end.isNotEmpty()) Text(end, color = tokens.textSoft, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            if (end2.isNotEmpty()) Text(end2, color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1)
        }
        if (onForget != null) RowIcon(Icons.Rounded.Close, r("forget", "Take off this list"), onForget)
    }
}

/** "Today, 14:05", "12 Dec, 09:30", or with the year once that is another. */
internal fun whenText(at: Long): String {
    val time = java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault())
    val today = java.time.LocalDate.now()
    val clock = "%02d:%02d".format(time.hour, time.minute)
    return when {
        time.toLocalDate() == today -> DesktopStrings["d_today", "Today"] + ", $clock"
        time.year == today.year -> time.format(java.time.format.DateTimeFormatter.ofPattern("d MMM")) + ", $clock"
        else -> time.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy"))
    }
}
