@file:OptIn(ExperimentalForeignApi::class)

package com.music.bitchord.ios

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.UIKitView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.music.bitchord.Web
import com.music.bitchord.data.sources.ServerProblem
import com.music.bitchord.data.sources.SignedOut
import com.music.bitchord.data.sources.YouTubeData
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.SearchField
import com.music.bitchord.ui.icons.BitChordIcons
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.launch
import platform.CoreGraphics.CGRectZero
import platform.Foundation.NSBundle
import platform.Foundation.NSLocale
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSURL
import platform.Foundation.countryCode
import platform.Foundation.currentLocale
import platform.Foundation.setValue
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIColor
import platform.WebKit.WKAudiovisualMediaTypeNone
import platform.WebKit.WKNavigationAction
import platform.WebKit.WKNavigationActionPolicy
import platform.WebKit.WKNavigationDelegateProtocol
import platform.WebKit.WKWebView
import platform.WebKit.WKWebViewConfiguration
import platform.WebKit.WKWebsiteDataStore
import platform.darwin.NSObject
import kotlinx.cinterop.readValue

internal fun browse(address: String) { NSURL.URLWithString(address)?.let { UIApplication.sharedApplication.openURL(it, emptyMap<Any?, Any>(), null) } }

@Composable
private fun Face(picture: String?, size: Dp) =
    if (picture == null) Box(Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)), Alignment.Center) { Icon(Icons.Rounded.Person, null, Modifier.size(size * 0.62f), tint = MaterialTheme.colorScheme.onSurface) }
    else AsyncImage(picture, null, Modifier.size(size).clip(CircleShape).border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape), contentScale = ContentScale.Crop)

/** The listener's picture at the top of every tab. */
@Composable
internal fun AccountKey() {
    val view by Accounts.view.collectAsState()
    IconButton({ Go.account = true }, Modifier.testTag("account").semantics { contentDescription = "Account and settings" }) { Face(view.now?.picture, 32.dp) }
}

/** Android's card: who is signed in, one more, and the way to the settings. */
@Composable
internal fun AccountCard(close: () -> Unit) = Dialog(close, DialogProperties(usePlatformDefaultWidth = false, usePlatformInsets = false)) {
    val view by Accounts.view.collectAsState()
    var managing by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(28.dp)
    Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Close", onClick = close), Alignment.TopCenter) {
        Column(
            Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 52.dp, start = 20.dp, end = 20.dp, bottom = 12.dp).widthIn(max = 460.dp).fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), shape).clickable(remember { MutableInteractionSource() }, null) {}.verticalScroll(rememberScrollState()).padding(bottom = 14.dp),
        ) {
            Text(if (view.all.isEmpty()) "Account" else "Switch account", Modifier.padding(20.dp, 18.dp, 20.dp, 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            view.all.forEach { one ->
                val on = one.id == view.active
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.RadioButton, onClickLabel = if (managing) "Sign out" else "Use this profile") {
                        close()
                        if (managing) Go.asking = Question("Sign out ${one.name}?", "Brio forgets this profile and gives its permission back to Google. Your music, playlists and settings on this device stay.", "Sign out") { Accounts.signOut(one.id) } else Accounts.choose(one.id)
                    }.heightIn(min = 56.dp).padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Face(one.picture, 38.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(one.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (one.handle.isNotEmpty()) Text(one.handle, style = MaterialTheme.typography.bodySmall, color = quiet(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (managing) Text("Sign out", color = MaterialTheme.colorScheme.error) else if (on) Icon(BitChordIcons.Check, "In use", Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                }
            }
            Act(BitChordIcons.Plus, "Add account") { close(); if (Accounts.possible) Accounts.add() else Go.unready = true }
            if (view.all.isNotEmpty()) Act(Icons.Rounded.Close, if (managing) "Done" else "Manage accounts") { managing = !managing }
            Act(Icons.Rounded.Settings, "Settings", Modifier.testTag("settings")) { close(); Go.open(Page.Settings) }
        }
    }
}

@Composable
private fun Act(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) = Row(modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 52.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
    // Under the pictures, so that all words begin on one line.
    Box(Modifier.width(38.dp), Alignment.Center) { Icon(icon, null, Modifier.size(24.dp)) }
    Spacer(Modifier.width(12.dp))
    Text(label, style = MaterialTheme.typography.bodyLarge)
}

/** Whom Google led back with. Nothing is kept before the listener says yes. */
@Composable
internal fun Guests() {
    val guest by Accounts.guest.collectAsState()
    val one = guest
    if (one != null) Drawer("Use this profile?", { Accounts.refuse(one) }) {
        Row(Modifier.fillMaxWidth().padding(horizontal = PAGE_GUTTER, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Face(one.account.picture, 56.dp)
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Text(one.account.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (one.account.handle.isNotEmpty()) Text(one.account.handle, style = MaterialTheme.typography.bodyMedium, color = quiet())
            }
        }
        Note("Brio may look at this profile's playlists and liked videos. It cannot change anything there.")
        Papers()
        Column(Modifier.padding(PAGE_GUTTER), Arrangement.spacedBy(10.dp)) {
            Key("Use this profile", Modifier.fillMaxWidth(), main = true) { Accounts.use(one) }
            Key("Choose another profile", Modifier.fillMaxWidth()) { Accounts.refuse(one); Accounts.add() }
        }
    }
    if (Go.unready) Drawer("Google sign-in is not set up", { Go.unready = false }) {
        Note("This copy of Brio was built without the Google app number that sign-in needs, so no account can be added yet. Your own music, playlists and private server work without one.")
        Key("Close", Modifier.fillMaxWidth().padding(PAGE_GUTTER)) { Go.unready = false }
    }
}

/** What Google and YouTube ask every app to show beside their data. */
@Composable
internal fun Papers() = Column {
    Line("YouTube's terms", "They count for what you see and play from YouTube", onClick = { browse("https://www.youtube.com/t/terms") })
    Line("Google's privacy policy", onClick = { browse("https://www.google.com/policies/privacy") })
    Line("What your Google account shares", "Take Brio's permission back here at any time", onClick = { browse("https://security.google.com/settings/security/permissions") })
}

// ── YouTube

/** One list of YouTube's that goes on while the listener scrolls. */
private class Rows<T>(val all: List<T>, val next: String?, val problem: String?, val reading: Boolean, val more: () -> Unit)

@Composable
private fun <T> rows(what: String, ask: suspend YouTubeData.(String?) -> YouTubeData.Part<T>): Rows<T> {
    val view by Accounts.view.collectAsState()
    val scope = rememberCoroutineScope()
    var part by remember(what, view.active) { mutableStateOf(Tube.known<T>(what)) }
    var problem by remember(what, view.active) { mutableStateOf<String?>(null) }
    var reading by remember(what, view.active) { mutableStateOf(false) }
    val data = Accounts.data
    suspend fun read() {
        if (reading || data == null) return
        reading = true; problem = null
        try {
            val new = data.ask(part?.next)
            // Another profile may have been chosen meanwhile.
            if (data === Accounts.data) part = YouTubeData.Part(part?.all.orEmpty() + new.all, new.next).also { Tube.keep(what, it) }
        } catch (e: ServerProblem) { problem = e.message } catch (e: SignedOut) { Accounts.ended(view.active) } finally { reading = false }
    }
    LaunchedEffect(what, view.active) { if (part == null) read() }
    return Rows(part?.all.orEmpty(), part?.next, problem, reading) { scope.launch { read() } }
}

private fun <T> LazyListScope.foot(rows: Rows<T>, none: String) = item(key = "foot") {
    when {
        rows.problem != null -> { Note(rows.problem); Row(Modifier.padding(horizontal = PAGE_GUTTER)) { Key("Try again", onClick = rows.more) } }
        rows.reading -> Note("Asking YouTube")
        rows.next != null -> LaunchedEffect(rows.next) { rows.more() }
        rows.all.isEmpty() -> Note(none)
    }
}

private fun LazyListScope.clips(all: List<YouTubeData.Clip>, on: String? = null) = itemsIndexed(all, key = { at, clip -> "${clip.id}/$at" }) { at, clip ->
    Row(Modifier.fillMaxWidth().clickable { Go.watch(all.drop(at)) }.heightIn(min = 64.dp).padding(horizontal = PAGE_GUTTER, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(clip.picture, null, Modifier.size(92.dp, 52.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant), contentScale = ContentScale.Crop)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(clip.title, style = MaterialTheme.typography.bodyLarge, fontWeight = if (clip.id == on) FontWeight.Bold else null, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(clip.channel, style = MaterialTheme.typography.bodyMedium, color = quiet(), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun YouTubePage() {
    val view by Accounts.view.collectAsState()
    val busy by Accounts.busy.collectAsState()
    val now = view.now
    if (now == null) PageList("YouTube") {
        item {
            Note("Sign in with Google to see your YouTube playlists and liked videos here, and to search YouTube's music. Videos play in YouTube's own player, with its picture and its ads, while they are on the screen.")
            Key(if (busy) "Waiting for Google" else "Sign in", Modifier.padding(PAGE_GUTTER).widthIn(max = 520.dp).fillMaxWidth(), main = true, enabled = !busy) { if (Accounts.possible) Accounts.add() else Go.unready = true }
            Papers()
        }
        return@PageList
    } else {
        val lists = rows("playlists") { playlists(it) }
        var text by rememberSaveable { mutableStateOf("") }
        val look = { if (text.isNotBlank()) Go.open(Page.Clips("search", text.trim())) }
        PageList("YouTube", actions = { AccountKey() }) {
            item(key = "head") {
                SearchField(text, { text = it }, look, placeholder = "Search YouTube's music", modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 6.dp))
                if (text.isNotBlank()) Line("Search for \"${text.trim()}\"", icon = Icons.Rounded.Search, onClick = look)
                Line("Liked videos", icon = Icons.Rounded.ThumbUp, onClick = { Go.open(Page.Clips("liked", "Liked videos")) })
                Line("Popular music", "What is watched most in your country now", icon = Icons.Rounded.TrendingUp, onClick = { Go.open(Page.Clips("popular", "Popular music")) })
                Heading("${now.name}'s playlists")
            }
            lists.all.forEach { list -> item(key = list.id) { Line(list.title, if (list.count == 1) "1 video" else "${list.count} videos", icon = Icons.AutoMirrored.Rounded.PlaylistPlay, onClick = { Go.open(Page.Clips(list.id, list.title)) }) } }
            foot(lists, "This profile has no playlists on YouTube.")
            item(key = "papers") { Heading("From YouTube"); Papers() }
        }
    }
}

/** [Page.Clips.id] is a playlist's, or "liked", "popular" or "search". */
@Composable
internal fun ClipsPage(page: Page.Clips) {
    if (Accounts.view.collectAsState().value.now == null) { LaunchedEffect(Unit) { Go.back() }; return }
    val list = rows("${page.id}/${page.title}") { next ->
        when (page.id) {
            "liked" -> liked(next)
            "popular" -> popular(NSLocale.currentLocale.countryCode.orEmpty(), next)
            "search" -> search(page.title)
            else -> playlist(page.id, next)
        }
    }
    PageList(page.title) {
        item(key = "from") { Note("From YouTube") }
        clips(list.all)
        foot(list, "Nothing here that YouTube shows.")
    }
}

/** Opens what leads away from the player in the YouTube app or the browser, and lets the player itself be. */
private class Stays : NSObject(), WKNavigationDelegateProtocol {
    override fun webView(webView: WKWebView, decidePolicyForNavigationAction: WKNavigationAction, decisionHandler: (WKNavigationActionPolicy) -> Unit) {
        val frame = decidePolicyForNavigationAction.targetFrame
        val to = decidePolicyForNavigationAction.request.URL
        val stays = frame != null && (!frame.mainFrame || to?.host == "www.youtube.com" && to.path?.startsWith("/embed/") == true)
        if (!stays && to?.scheme == "https") UIApplication.sharedApplication.openURL(to, emptyMap<Any?, Any>(), null)
        decisionHandler(if (stays) WKNavigationActionPolicy.WKNavigationActionPolicyAllow else WKNavigationActionPolicy.WKNavigationActionPolicyCancel)
    }
}

/** YouTube's own player, as YouTube allows it: seen, whole, with nothing over it, and silent once it is out of sight. */
@Composable
internal fun WatchPage(page: Page.Watch) {
    val now by Player.now.collectAsState()
    val clip = page.clips.first()
    val guard = remember { Stays() }
    val web = remember(page) {
        val set = WKWebViewConfiguration()
        set.allowsInlineMediaPlayback = true
        set.mediaTypesRequiringUserActionForPlayback = WKAudiovisualMediaTypeNone
        // Nothing of the browser inside stays on the device.
        set.websiteDataStore = WKWebsiteDataStore.nonPersistentDataStore()
        WKWebView(CGRectZero.readValue(), set).apply {
            navigationDelegate = guard
            backgroundColor = UIColor.blackColor
            opaque = false
            scrollView.scrollEnabled = false
            // YouTube wants to know which app its player stands in.
            loadRequest(Web.request(NSURL.URLWithString(YouTubeData.player(page.clips.map { it.id }))!!, "").apply { setValue(null, forHTTPHeaderField = "User-Agent"); setValue("https://${NSBundle.mainBundle.bundleIdentifier.orEmpty().lowercase()}", forHTTPHeaderField = "Referer") })
        }
    }
    DisposableEffect(web) {
        Player.pause()
        val away = NSNotificationCenter.defaultCenter.addObserverForName(UIApplicationDidEnterBackgroundNotification, null, NSOperationQueue.mainQueue) { _ -> web.pauseAllMediaPlaybackWithCompletionHandler(null) }
        onDispose { NSNotificationCenter.defaultCenter.removeObserver(away); web.pauseAllMediaPlaybackWithCompletionHandler(null); web.stopLoading(); web.navigationDelegate = null }
    }
    // Brio's own music and a video are never heard together.
    LaunchedEffect(now.playing, Go.player) { if (now.playing || Go.player) web.pauseAllMediaPlaybackWithCompletionHandler(null) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val room = maxHeight - 56.dp - LocalFoot.current
        PageList("YouTube", still = {
            BoxWithConstraints(Modifier.fillMaxWidth().background(Color.Black), Alignment.Center) {
                // Never smaller than YouTube allows.
                val high = minOf(maxWidth * 9 / 16, room * 0.8f).coerceAtLeast(200.dp)
                UIKitView({ web }, Modifier.size(minOf(maxWidth, high * 16 / 9), high))
            }
        }) {
            item(key = "head") {
                Text(clip.title, Modifier.padding(start = PAGE_GUTTER, end = PAGE_GUTTER, top = 16.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Note(clip.channel)
                Line("Open in YouTube", onClick = { browse("https://www.youtube.com/watch?v=${clip.id}") })
                Note("A video stops when you leave this page or lock the screen. YouTube allows its videos only in its own player and in sight.")
                if (page.clips.size > 1) Heading("After this one")
            }
            clips(page.clips.drop(1))
        }
    }
}
