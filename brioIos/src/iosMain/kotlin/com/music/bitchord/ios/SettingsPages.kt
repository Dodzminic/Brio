package com.music.bitchord.ios

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import com.music.bitchord.data.listentogether.PartyLine
import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.sources.ServerProblem
import com.music.bitchord.data.sources.SubsonicServer
import com.music.bitchord.looks.PhoneFiles
import com.music.bitchord.looks.StudioRoom
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.PillSegmentedControl
import com.music.bitchord.ui.components.PillTextField
import com.music.bitchord.ui.icons.BitChordIcons
import kotlinx.coroutines.launch
import platform.Foundation.NSBundle
import platform.Foundation.NSURL
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.popoverPresentationController
import com.music.bitchord.desktop.refined.RefinedSlider

@Composable
internal fun SettingsPage() {
    val volume by Settings.volume.flow.collectAsState()
    val now by Player.now.collectAsState()
    val view by Library.view.collectAsState()
    val server by PrivateServer.state.collectAsState()
    val which by Settings.equalizer.flow.collectAsState()
    PageList("Settings") {
        item {
            Heading("Look")
            Line("Brio Studio", "Appearances, players, machines, Atmosphere and lyrics", icon = Icons.Rounded.Palette, onClick = { Go.studio = StudioRoom.APPEARANCE })
            Column(Modifier.padding(horizontal = PAGE_GUTTER).widthIn(max = 520.dp)) { StudioHost.Theme() }
            StudioHost.Motion()
            Heading("Sound")
            Line("Equalizer", "Tone, parametric equalizer and crossfeed", which.label, icon = Icons.Rounded.Tune, onClick = { Go.open(Page.Sound) })
            Line("Sleep timer", null, if (now.sleep == null) "Off" else "On", icon = Icons.Rounded.Bedtime, onClick = { Go.sleep = true })
            Column(Modifier.padding(horizontal = PAGE_GUTTER, vertical = 8.dp).widthIn(max = 520.dp)) {
                Text("Volume in Brio", style = MaterialTheme.typography.bodyLarge)
                RefinedSlider(volume, { Settings.volume.value = it }, Modifier.fillMaxWidth(), 0f..1f, 0, null)
                Text("The keys on the side set the device's own volume. Leave this one full for the most detail.", style = MaterialTheme.typography.bodyMedium, color = quiet())
            }
            Heading("Lyrics")
            StudioHost.Lyrics()
            Heading("Music")
            Line("Add songs", null, icon = BitChordIcons.Plus, onClick = ::addFiles)
            Line("Add a folder", null, icon = Icons.Rounded.CreateNewFolder, onClick = ::addFolder)
            Line("Read Brio's folder again", if (view.reading) "Reading" else count(view.all.songs.size), icon = Icons.Rounded.Refresh, onClick = Library::rescan)
            Line("Private server", "Navidrome or another OpenSubsonic server", if (server == null) "Not connected" else "Connected", icon = Icons.Rounded.Cloud, onClick = { Go.open(Page.Server) })
            Line("History", null, icon = Icons.Rounded.History, onClick = { Go.open(Page.History) })
            Heading("Together")
            Line("Listen together", null, icon = Icons.Rounded.Group, onClick = { Go.open(Page.Party) })
            Heading("Brio")
            Line("About Brio", null, icon = Icons.Rounded.Info, onClick = { Go.open(Page.About) })
        }
    }
}

@Composable
internal fun SoundPage() = PageList("Equalizer") { item { SoundRoom(Modifier.widthIn(max = 760.dp).padding(vertical = 8.dp)) } }

@Composable
internal fun AboutPage() = PageList("About Brio") {
    item {
        Line("Version", value = "${NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString")} (${NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleVersion")})")
        Note("Brio is free software under the GNU GPL 3.0. It is made from ReChord by dabestakoh, which is made from BitChord by Kushagra Singh and contributors. How sound sessions behave on iPhones was learned from the BitChord app for Apple devices by bagumamartin.")
        Note("Brio sends nothing about you to anybody. It asks LRCLIB for lyrics when you allow that, and it talks to a private server or a party server only after you enter its address.")
        Note("If you add a Google account, you sign in on Google's own page and Brio never sees your password. Brio may then look at your YouTube profile, playlists and liked videos, and asks YouTube's official service for them when you open them. The sign-in stays in this device's keychain, lists are forgotten when Brio closes, and signing out gives the permission back. Whoever uses YouTube in Brio agrees to YouTube's terms.")
        Papers()
        Line("Source code", "github.com/Dodzminic/Brio", onClick = { NSURL.URLWithString("https://github.com/Dodzminic/Brio")?.let { UIApplication.sharedApplication.openURL(it, emptyMap<Any?, Any>(), null) } })
        Line("Licence", onClick = { Go.open(Page.Paper("Licence", "LICENSE")) })
        Line("Notices", onClick = { Go.open(Page.Paper("Notices", "NOTICE")) })
        Line("Inter, the letters", onClick = { Go.open(Page.Paper("Inter", "Inter-OFL.txt")) })
    }
}

@Composable
internal fun PaperPage(title: String, file: String) {
    val parts = remember(file) { PhoneFiles.read("${NSBundle.mainBundle.resourcePath}/$file")?.decodeToString().orEmpty().split(Regex("\\r?\\n\\r?\\n")) }
    PageList(title) { itemsIndexed(parts) { _, part -> Note(part) } }
}

/** A field with its name above it, as wide as a hand reaches. */
@Composable
private fun Field(name: String, value: String, hint: String, onValue: (String) -> Unit, secret: Boolean = false, type: KeyboardType = KeyboardType.Text, done: (() -> Unit)? = null, letters: KeyboardCapitalization = KeyboardCapitalization.None) =
    Column(Modifier.padding(horizontal = PAGE_GUTTER, vertical = 6.dp).widthIn(max = 520.dp), Arrangement.spacedBy(6.dp)) {
        Text(name, style = MaterialTheme.typography.labelLarge, color = quiet())
        PillTextField(value, onValue, hint, isPassword = secret, keyboardOptions = KeyboardOptions(letters, false, type, if (done == null) ImeAction.Next else ImeAction.Done), keyboardActions = if (done == null) KeyboardActions.Default else KeyboardActions(onDone = { done() }))
    }

// ── The private server

@Composable
internal fun ServerPage() {
    val server by PrivateServer.state.collectAsState()
    val to = server
    if (to == null) SignIn() else Records(to)
}

@Composable
private fun SignIn() {
    val scope = rememberCoroutineScope()
    var address by remember { mutableStateOf(PrivateServer.savedAddress) }
    var user by remember { mutableStateOf(PrivateServer.savedUser) }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val connect = {
        if (!busy) { busy = true; problem = null; scope.launch { problem = PrivateServer.connect(address, user, password); password = ""; busy = false } }
        Unit
    }
    PageList("Private server") {
        item {
            Note("Hear your own music from Navidrome or another server that speaks OpenSubsonic. Your sign-in is kept in this device's keychain and goes to that server only.")
            Field("Address", address, "https://music.example.com", { address = it }, type = KeyboardType.Uri)
            Field("Name", user, "Leave empty for an API key", { user = it })
            Field("Password or API key", password, "", { password = it }, secret = true, type = KeyboardType.Password, done = connect)
            problem?.let { Note(it) }
            Key(if (busy) "Connecting" else "Connect", Modifier.padding(PAGE_GUTTER).widthIn(max = 520.dp).fillMaxWidth(), main = true, enabled = !busy && address.isNotBlank(), onClick = connect)
        }
    }
}

@Composable
private fun Records(server: SubsonicServer) {
    val label by PrivateServer.label.flow.collectAsState()
    var kind by remember { mutableStateOf(0) }
    var albums by remember(server) { mutableStateOf(emptyList<SubsonicServer.Record>()) }
    var lists by remember(server) { mutableStateOf(emptyList<SubsonicServer.Record>()) }
    var more by remember(server) { mutableStateOf(true) }
    var problem by remember { mutableStateOf<String?>(null) }
    val kinds = listOf("newest" to "Newest", "alphabeticalByName" to "A to Z", "frequent" to "Most played")
    suspend fun page(from: Int) = try {
        problem = null
        val next = server.albums(kinds[kind].first, from)
        albums = (if (from == 0) emptyList() else albums) + next
        more = next.size == 60
    } catch (e: ServerProblem) { problem = e.message; more = false }
    LaunchedEffect(server, kind) { page(0) }
    LaunchedEffect(server) { lists = runCatching { server.playlists() }.getOrDefault(emptyList()) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val across = tilesIn(maxWidth.value)
        PageList(label.ifBlank { "Private server" }, actions = {
            IconButton({ Go.asking = Question("Disconnect?", "Brio forgets the address and the sign-in. Nothing on the server changes.", "Disconnect", PrivateServer::forget) }) { Icon(Icons.Rounded.Close, "Disconnect") }
        }) {
            if (lists.isNotEmpty()) item { Heading("Playlists") }
            lists.forEach { list -> item(key = "list ${list.id}") { Line(list.title, icon = Icons.AutoMirrored.Rounded.PlaylistPlay, onClick = { Go.open(Page.Remote(list.id, list.title, "", list.cover, false)) }) } }
            item {
                Heading("Albums")
                PillSegmentedControl(kinds.map { it.second }, kind, { kind = it }, Modifier.padding(horizontal = PAGE_GUTTER).padding(bottom = 14.dp).widthIn(max = 520.dp).fillMaxWidth())
            }
            tiles(albums, across, { it.title }, { it.artist }, { it.cover }) { Go.open(Page.Remote(it.id, it.title, it.artist, it.cover, true)) }
            problem?.let { item { Note(it) } }
            if (more && albums.isNotEmpty()) item(key = "more ${albums.size}") { LaunchedEffect(Unit) { page(albums.size) } }
        }
    }
}

@Composable
internal fun RemotePage(page: Page.Remote) {
    val server by PrivateServer.state.collectAsState()
    var songs by remember(page) { mutableStateOf<List<Song>?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(page, server) { try { songs = server?.run { if (page.album) album(page.id) else playlist(page.id) } } catch (e: ServerProblem) { problem = e.message } }
    SongPage(page.title, page.detail, page.cover, songs.orEmpty(), PlaybackSourceType.BROWSE, numbers = page.album, note = problem ?: "Asking the server".takeIf { songs == null })
}

// ── Listen together

@Composable
internal fun PartyPage() {
    val party by Party.state.collectAsState()
    if (party.inParty) Room(party) else Door()
}

@Composable
private fun Door() {
    val scope = rememberCoroutineScope()
    val server by Party.server.flow.collectAsState()
    var name by remember { mutableStateOf(Settings.name.value) }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    fun enter(act: suspend () -> String?) { if (!busy) { busy = true; problem = null; scope.launch { problem = act(); busy = false } } }
    val ready = !busy && name.isNotBlank() && server.isNotBlank()
    PageList("Listen together") {
        item {
            Note("Everybody hears the same song at the same moment, each from their own copy. No music goes through the party: only which song it is, and where in it.")
            Field("Your name", name, "Shown to the others", { name = it.take(40) }, letters = KeyboardCapitalization.Words)
            Field("Party server", server, "https://", { Party.server.value = it.trim() }, type = KeyboardType.Uri)
            if (server.isBlank()) Note("Brio's old party server has been switched off by its owner. Ask your host for the address of the one they use.")
            problem?.let { Note(it) }
            Key("Start a party", Modifier.padding(PAGE_GUTTER).widthIn(max = 520.dp).fillMaxWidth(), main = true, enabled = ready) { enter { Party.create(name) } }
            Heading("Join one")
            Field("Party code or invite", code, "Six letters and numbers", { code = it }, letters = KeyboardCapitalization.Characters, done = { if (ready && code.isNotBlank()) enter { Party.join(code, name) } })
            Key("Join", Modifier.padding(PAGE_GUTTER).widthIn(max = 520.dp).fillMaxWidth(), enabled = ready && code.isNotBlank()) { enter { Party.join(code, name) } }
        }
    }
}

@Composable
private fun Room(party: PartyLine.State) {
    val missing by Party.missing.collectAsState()
    val host = party.you?.isHost == true
    PageList("Listen together") {
        item {
            Column(Modifier.padding(horizontal = PAGE_GUTTER, vertical = 8.dp).widthIn(max = 520.dp), Arrangement.spacedBy(12.dp)) {
                Text(party.code.orEmpty(), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold, letterSpacing = 6.sp)
                Text(when { party.connection != PartyLine.Connection.LIVE -> "Connecting again"; host -> "You are the host"; else -> "You are in the party" }, style = MaterialTheme.typography.bodyLarge, color = quiet())
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Key("Invite", Modifier.weight(1f), main = true) { share("${Party.server.value.trimEnd('/')}/invite/${party.code}") }
                    Key("Leave", Modifier.weight(1f)) { Go.asking = Question("Leave the party?", if (host) "Somebody else becomes the host." else "The others keep listening.", "Leave", Party::leave) }
                }
            }
            missing?.let { Note("\"${it.title}\" by ${it.artist} is not on this device. Add your own copy to hear it; the party goes on meanwhile.") }
            if (host) Line("Only the host chooses the music", trailing = { IosSwitch(party.hostOnlyControl, { on -> Party.drive { hostOnly(on) } }) }, onClick = { Party.drive { hostOnly(!party.hostOnlyControl) } })
            Heading("${party.members.size} of ${party.maxMembers} listening")
        }
        party.members.forEach { member ->
            item(key = member.memberId) {
                Line(member.displayName.ifBlank { "A listener" } + if (member.memberId == party.you?.memberId) " (you)" else "", when { member.isHost -> "Host"; !member.connected -> "Connection lost"; else -> null }, trailing = {
                    if (host && !member.isHost) IconButton({ Go.asking = Question("Remove ${member.displayName}?", "They cannot come back to this party.", "Remove") { Party.drive { kick(member.memberId) } } }) { Icon(Icons.Rounded.PersonRemove, "Remove ${member.displayName}") }
                })
            }
        }
        if (party.queue.items.isNotEmpty()) item { Heading("What is played") }
        itemsIndexed(party.queue.items) { at, track ->
            val on = party.playback.track?.videoId == track.videoId
            Line(track.title, track.artist, if (on) "Now" else null, onClick = if (party.mayControl && !on) ({ Party.drive { setTrack(track, at) } }) else null)
        }
    }
}

/** Apple's own sheet for passing something on. */
private fun share(text: String) {
    val top = PhoneFiles.top() ?: return
    val sheet = UIActivityViewController(listOf(text), null)
    sheet.popoverPresentationController?.sourceView = top.view
    top.presentViewController(sheet, true, null)
}
