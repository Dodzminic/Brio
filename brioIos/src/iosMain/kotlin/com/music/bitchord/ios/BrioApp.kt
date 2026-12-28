@file:OptIn(ExperimentalComposeUiApi::class)

package com.music.bitchord.ios

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ComposeUIViewController
import com.music.bitchord.looks.BrioLooks
import com.music.bitchord.looks.PhoneFiles
import com.music.bitchord.looks.brioColors
import com.music.bitchord.looks.brioDark
import com.music.bitchord.looks.brioLight
import com.music.bitchord.looks.brioPace
import com.music.bitchord.looks.brioPages
import com.music.bitchord.looks.start
import com.music.bitchord.ui.AppUi
import com.music.bitchord.ui.components.LocalBrioStyle
import com.music.bitchord.ui.components.LocalMenuGround
import com.music.bitchord.ui.components.LocalMotionPace
import com.music.bitchord.ui.components.LocalReduceMotion
import com.music.bitchord.ui.components.MenuFrostDark
import com.music.bitchord.ui.player.PlayerBackHandler
import com.music.bitchord.ui.player.PlayerPlatform
import com.music.bitchord.ui.theme.AmoledColors
import com.music.bitchord.ui.theme.BrioTypography
import com.music.bitchord.ui.theme.DarkColors
import com.music.bitchord.ui.theme.LightColors
import com.music.bitchord.ui.theme.PageTypography
import com.music.bitchord.ui.theme.PhoneScreen
import com.music.bitchord.ui.theme.StatusBarIcons
import com.music.bitchord.ui.theme.withFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import platform.Foundation.NSBundle
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSProcessInfoPowerStateDidChangeNotification
import platform.Foundation.lowPowerModeEnabled
import platform.UIKit.UIAccessibilityIsReduceMotionEnabled
import platform.UIKit.UIAccessibilityReduceMotionStatusDidChangeNotification
import platform.UIKit.UIApplicationDidReceiveMemoryWarningNotification
import platform.UIKit.UIApplicationWillEnterForegroundNotification
import platform.UIKit.UIViewController
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.compose.ui.semantics.clearAndSetSemantics

/** All that Swift knows of the app: it starts it and shows its one screen. */
object BrioApp {
    private val systemStill = MutableStateFlow(false)

    /** Once, before the screen. */
    fun start() {
        PlayerPlatform.install(Host)
        AppUi.install(Host)
        BrioLooks.start(StudioHost)
        Covers.start()
        Outputs.start()
        PrivateServer.start()
        Accounts.start()
        Player.start()
        Words.start()
        fun on(name: String?, act: () -> Unit) { NSNotificationCenter.defaultCenter.addObserverForName(name, null, NSOperationQueue.mainQueue) { _ -> act() } }
        systemStill.value = UIAccessibilityIsReduceMotionEnabled()
        on(UIAccessibilityReduceMotionStatusDidChangeNotification) { systemStill.value = UIAccessibilityIsReduceMotionEnabled() }
        on(NSProcessInfoPowerStateDidChangeNotification) { BrioLooks.lowPower(NSProcessInfo.processInfo.lowPowerModeEnabled) }
        on(UIApplicationDidReceiveMemoryWarningNotification) { BrioLooks.trim() }
        // Music may have been put into the folder meanwhile.
        on(UIApplicationWillEnterForegroundNotification, Library::rescan)
        Library.rescan()
        Party.back()
    }

    /** What the screen asks of Swift: to turn, and to look again at [darkIcons] and [barsHidden]. */
    fun onScreen(turn: (String) -> Unit, changed: () -> Unit) { PhoneScreen.turn = turn; PhoneScreen.changed = changed }
    val darkIcons get() = PhoneScreen.darkIcons
    val barsHidden get() = PhoneScreen.barsHidden

    fun screen(): UIViewController = ComposeUIViewController(configure = { enforceStrictPlistSanityCheck = false }) { Dressed { Root() } }

    private fun letters(): FontFamily {
        val fonts = listOf("regular" to FontWeight.Normal, "medium" to FontWeight.Medium, "semibold" to FontWeight.SemiBold, "bold" to FontWeight.Bold, "extrabold" to FontWeight.ExtraBold).mapNotNull { (name, weight) ->
            PhoneFiles.read("${NSBundle.mainBundle.resourcePath}/fonts/inter_$name.ttf")?.let { Font("inter_$name", it, weight) }
        }
        return if (fonts.isEmpty()) FontFamily.Default else FontFamily(fonts)
    }

    /** Colors, letters and motion as the listener chose them; the same recipe as on Android. */
    @Composable
    private fun Dressed(content: @Composable () -> Unit) {
        val theme by Settings.theme.flow.collectAsState()
        val still by systemStill.collectAsState()
        val less by Settings.still.flow.collectAsState()
        val system = isSystemInDarkTheme()
        val dark = brioDark(when (theme) { PageTheme.SYSTEM -> system; PageTheme.LIGHT -> false; else -> true })
        val black = theme == PageTheme.BLACK
        val brio = brioColors(dark, black)
        val inter = remember { letters() }
        MaterialTheme(brio ?: if (black) AmoledColors else if (dark) DarkColors else LightColors, typography = remember(brio != null) { (if (brio != null) BrioTypography else PageTypography).withFamily(inter) }) {
            CompositionLocalProvider(
                LocalBrioStyle provides (brio != null), LocalContentColor provides MaterialTheme.colorScheme.onBackground, LocalReduceMotion provides (still || less), LocalMotionPace provides brioPace(),
                LocalMenuGround provides (brioColors(true, black)?.surfaceContainer ?: MenuFrostDark),
            ) { StatusBarIcons(dark = !dark); content() }
        }
    }

    @Composable
    private fun Root() {
        val now by Player.now.collectAsState()
        val still = LocalReduceMotion.current
        val pages = rememberSaveableStateHolder()
        val cover = now.song?.thumbnailUrl
        BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).brioPages { cover }.brioLight().backSwipe()) {
            val width = maxWidth; val height = maxHeight
            val rail = railWidth(width, height)
            val here = Go.stack.lastOrNull()
            PlayerBackHandler(here != null && !Go.player, Go::back)
            val below = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom).asPaddingValues().calculateBottomPadding()
            // The line at the foot of the screen needs less room than Apple keeps free beside it.
            val gap = maxOf(below - 12.dp, 10.dp)
            val foot = gap + (if (now.song != null) MINI_HIGH + 8.dp else 0.dp) + if (rail > 0.dp) 0.dp else TABS_HIGH
            // What lies under the open player is out of a screen reader's reach too.
            Row(Modifier.fillMaxSize().then(if (Go.player && now.song != null) Modifier.clearAndSetSemantics {} else Modifier)) {
                if (rail > 0.dp) Rail(rail)
                Box(Modifier.weight(1f).then(if (rail > 0.dp) Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Start)) else Modifier)) {
                    CompositionLocalProvider(LocalFoot provides foot) {
                        val key = here?.toString() ?: Go.tab.name
                        pages.SaveableStateProvider(key) { Shown(here, sign = rail == 0.dp) }
                    }
                    // The pages go on under the bars and fade away there, as on Android.
                    val ground = MaterialTheme.colorScheme.background
                    if (rail == 0.dp) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(foot + 24.dp).background(Brush.verticalGradient(0f to ground.copy(alpha = 0f), 0.55f to ground.copy(alpha = 0.75f), 1f to ground)))
                    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).padding(start = 16.dp, end = 16.dp, bottom = gap), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                        MiniPlayer(now, Modifier.widthIn(max = if (rail > 0.dp) 760.dp else 520.dp).fillMaxWidth())
                        if (rail == 0.dp) Tabs(Modifier.widthIn(max = 520.dp).fillMaxWidth())
                    }
                }
            }
            AnimatedVisibility(
                Go.player && now.song != null, Modifier.fillMaxSize(),
                enter = if (still) fadeIn(tween(120)) else slideInVertically(tween(340)) { it }, exit = if (still) fadeOut(tween(120)) else slideOutVertically(tween(260)) { it },
            ) { PlayerPage(now, width, height) }
            // Drawn once more over the drawers' own windows would need a window of its own: a message waits under them.
            Message(Modifier.align(Alignment.BottomCenter).padding(bottom = if (Go.player) below + 24.dp else foot + 8.dp))
        }
        Drawers()
        // Only the open player has a stage that a machine or a scene can fill.
        Go.studio?.let { room -> StudioDialog(cover, room, { Go.studio = null }, if (now.song == null) null else ({ Go.studio = null; Go.player = true })) }
    }

    @Composable
    private fun Shown(here: Page?, sign: Boolean) = when (here) {
        null -> when (Go.tab) { Tab.HOME -> HomePage(sign); Tab.LIBRARY -> LibraryPage(); Tab.LOCAL -> LocalPage(); Tab.SEARCH -> SearchPage() }
        Page.Songs -> SongsPage()
        Page.Albums -> GroupsPage("Albums", { albums })
        Page.Artists -> GroupsPage("Artists", { artists })
        Page.Genres -> GroupsPage("Genres", { genres }, com.music.bitchord.ui.icons.BitChordIcons.MusicNote)
        Page.Folders -> GroupsPage("Folders", { folders }, com.music.bitchord.ui.icons.BitChordIcons.Library)
        Page.Years -> GroupsPage("Years", { years }, androidx.compose.material.icons.Icons.Rounded.DateRange)
        Page.HiRes -> PickedPage("Hi-Res", "Songs with more than 16 bits or 48 kHz come here.") { all, _ -> all.songs.filter { it.sourceHiRes } }
        Page.Newest -> PickedPage("Recently Added", "Songs you add come here.") { all, _ -> newest(all) }
        Page.MostPlayed -> PickedPage("Most Played", "Songs come here once you have heard them.") { all, past -> mostPlayed(all, past) }
        Page.Playlists -> PlaylistsPage()
        Page.Favorites -> FavoritesPage()
        Page.History -> HistoryPage()
        Page.Settings -> SettingsPage()
        Page.Sound -> SoundPage()
        Page.Party -> PartyPage()
        Page.Server -> ServerPage()
        Page.About -> AboutPage()
        Page.YouTube -> YouTubePage()
        is Page.Clips -> ClipsPage(here)
        is Page.Watch -> WatchPage(here)
        is Page.Group -> GroupPage(here.key)
        is Page.Own -> OwnListPage(here.id)
        is Page.Remote -> RemotePage(here)
        is Page.Paper -> PaperPage(here.title, here.file)
    }

    /** What happened, for a few seconds. */
    @Composable
    private fun Message(modifier: Modifier) {
        val said by Player.message.collectAsState()
        val text = said ?: return
        LaunchedEffect(text) { delay(if (text.length > 50) 5_000 else 2_800); Player.message.compareAndSet(text, null) }
        Box(modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).padding(horizontal = 16.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.inverseSurface).semantics { liveRegion = LiveRegionMode.Polite }) {
            Text(text, Modifier.padding(horizontal = 16.dp, vertical = 11.dp).widthIn(max = 460.dp), color = MaterialTheme.colorScheme.inverseOnSurface, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
