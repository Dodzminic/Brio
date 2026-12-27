package com.music.bitchord.desktop

import com.music.bitchord.desktop.refined.AppearanceFadeHost
import androidx.compose.ui.window.WindowExceptionHandlerFactory
import androidx.compose.ui.window.WindowExceptionHandler
import androidx.compose.ui.window.LocalWindowExceptionHandlerFactory
import androidx.compose.ui.ExperimentalComposeUiApi
import com.music.bitchord.ui.components.LocalPointerHover
import com.music.bitchord.ui.components.LocalMotionPace
import com.music.bitchord.ui.components.LocalReduceMotion
import com.music.bitchord.ui.components.LocalScrollbarsEnabled
import androidx.compose.runtime.produceState
import androidx.compose.runtime.CompositionLocalProvider
import com.music.bitchord.ui.player.PlayerPlatform
import com.music.bitchord.data.DebugLog
import com.music.bitchord.data.TrackLog
import com.music.bitchord.data.innertube.InnerTubeXResolver
import com.music.bitchord.data.innertube.StreamResolver
import com.music.bitchord.data.innertube.potoken.PoTokenGenerator
import com.music.bitchord.data.lyrics.LyricsTranslation
import com.music.bitchord.data.spotify.SpotifyLibrary
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.launch
import kotlin.system.exitProcess
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.key.Key
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.unit.DpSize
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import bitchord.desktopapp.generated.resources.Res
import bitchord.desktopapp.generated.resources.logo
import java.awt.Dimension
import java.awt.Rectangle
import java.awt.Toolkit
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.painterResource

fun main(args: Array<String>) {
    // The installer's way of closing a running Brio before it touches the files; see harden-installer.ps1.
    if ("--quit" in args) {
        DesktopSingleInstance.quitRunning()
        exitProcess(0)
    }
    // Before anything else, so even the first step's failure is written down.
    DesktopCrashReport.install()
    DesktopStartupClasses.loadAhead()
    try {
        startup()
    } catch (error: Throwable) {
        DesktopCrashReport.startupFailed(error)
        throw error
    }
}

private fun startup() {
    DesktopCrashReport.stage = "settings"
    // First: later code opens ReChord's own settings, which this fills from the shared ones once.
    DesktopDataHome.migrateLegacyPreferences()
    DesktopCrashReport.stage = "single instance"
    DesktopGraphicsCompat.awaitPreviousInstance()
    // Launched again while running: the running one comes forward instead.
    if (!DesktopSingleInstance.claim()) exitProcess(0)
    DesktopCrashReport.stage = "services"
    DesktopListenTogether.releaseStaleMembership()
    // Before any WebView exists, so the sign-in window can start over with an empty jar.
    DesktopWebCookies.install()
    DesktopWindowVisibility.install()
    // The player is the phone's, from the shared UI module; this is what it reads underneath.
    PlayerPlatform.install(DesktopPlayerHost)
    com.music.bitchord.ui.AppUi.install(DesktopAppUiHost)
    DesktopArtworkCache.limitPlayerCovers()
    // The data layer both apps share logs through here, and keeps translated
    // lyrics beside the rest of the desktop's cache.
    DebugLog.sink = DebugLog.Sink { level, tag, message, error ->
        DesktopTrackLog.log("$tag/$level: $message" + (error?.let { " (${it.message})" } ?: ""))
    }
    LyricsTranslation.cacheDir = DesktopMediaCache.directory.toFile()
    // The Spotify library both apps share, on the tokens the web player mints in JavaFX.
    SpotifyLibrary.auth = SpotifyLibrary.Auth {
        DesktopSpotifyToken.accessToken()?.let { SpotifyLibrary.Tokens(it, DesktopSpotifyToken.clientToken()) }
            ?: throw IllegalStateException(DesktopSpotifyToken.failure() ?: "Spotify sign-in expired")
    }
    // Desktop follows its own language picker (zh-Hant / zh-Hans preserved).
    com.music.bitchord.data.innertube.Innertube.appLanguage = { DesktopStrings.resolvedTag() }
    // YouTube playback is the phone's StreamResolver over InnerTubeX, with BotGuard PoTokens
    // minted in JavaFX's WebView where the phone uses Android's.
    TrackLog.echo = { level, tag, message, error ->
        DesktopTrackLog.log("$tag/$level: $message" + (error?.let { " (${it.message})" } ?: ""))
    }
    StreamResolver.maxKbps = {
        DesktopStreamClient.ceiling.get() ?: DesktopSourceRegistry.ceiling(null).maxKbps
    }
    InnerTubeXResolver.init(
        filesDir = DesktopMediaCache.directory.toFile(),
        store = DesktopInnerTubeXStore,
        poTokenProvider = PoTokenGenerator(
            createMinter = { DesktopPoTokenWebView.getNewPoTokenGenerator() },
            available = { DesktopPoTokenWebView.available },
        ).asTokenProvider(),
    )
    // The public "apps open right now" count; see Presence.
    DesktopPresence.install()
    DesktopCrashReport.stage = "opening window"
    desktopMain()
}

@OptIn(ExperimentalComposeUiApi::class, FlowPreview::class)
private fun desktopMain() = application {
    // Closing puts the window away rather than ending the process, while there is a tray icon to
    // bring it back from — see [DesktopWindowVisibility].
    val visible by DesktopWindowVisibility.visible.collectAsState()
    // The way it was left; see [DesktopWindowMemory]. A first start opens maximized.
    val remembered = remember { DesktopWindowMemory.load() }
    val state = remember {
        WindowState(
            position = remembered?.bounds?.let { WindowPosition(it.x.dp, it.y.dp) } ?: WindowPosition.PlatformDefault,
            size = remembered?.bounds?.let { DpSize(it.width.dp, it.height.dp) } ?: DpSize(1_220.dp, 780.dp),
        )
    }
    LaunchedEffect(state) {
        snapshotFlow { Triple(state.placement, state.position, state.size) }
            .debounce(600)
            .collect { (placement, position, size) ->
                if (state.isMinimized || DesktopWindowMode.fullScreen.value) return@collect
                val maximized = placement == WindowPlacement.Maximized
                val bounds = if (!maximized && position is WindowPosition.Absolute) {
                    Rectangle(
                        position.x.value.roundToInt(), position.y.value.roundToInt(),
                        size.width.value.roundToInt(), size.height.value.roundToInt(),
                    )
                } else {
                    null
                }
                DesktopWindowMemory.save(bounds, maximized)
            }
    }
    LaunchedEffect(Unit) { DesktopCrashReport.stage = "running" }
    LaunchedEffect(visible) {
        if (visible && state.isMinimized) {
            state.isMinimized = false
        }
    }
    // Hoisted so the player can fill the screen and the caption buttons can maximize — see
    // [DesktopWindowMode]. Fullscreen on Windows is a native borderless window that covers the
    // taskbar, so it needs no placement change here; only ordinary maximize does.
    val placement by DesktopWindowMode.placement.collectAsState()
    LaunchedEffect(placement) { state.placement = placement }
    // ...and back, for the times the window is moved between placements by something that is not
    // us; see [DesktopWindowMode.adopt].
    LaunchedEffect(state) {
        snapshotFlow { state.placement }.collect(DesktopWindowMode::adopt)
    }
    val maximized by DesktopWindowMode.maximized.collectAsState()
    LaunchedEffect(maximized) {
        if (DesktopPlatform.isMac) {
            DesktopMacFrame.updateCornerRadius(maximized)
        }
    }
    // An error inside the window would otherwise close Brio with nothing on screen and nothing on
    // disk; this writes it down and says where, then closes.
    CompositionLocalProvider(
        LocalWindowExceptionHandlerFactory provides WindowExceptionHandlerFactory { window ->
            WindowExceptionHandler { error ->
                val file = DesktopCrashReport.write(error, "window")
                javax.swing.JOptionPane.showMessageDialog(
                    window,
                    "Brio ran into a problem and has to close.\n\n" +
                        (file?.let { "The details were saved to:\n$it\n\nPlease send this file with your report." }
                            ?: "${error::class.simpleName}: ${error.message}"),
                    "Brio",
                    javax.swing.JOptionPane.ERROR_MESSAGE,
                )
                exitProcess(1)
            }
        },
    ) {
    Window(
        onCloseRequest = { if (DesktopWindowVisibility.onCloseRequest()) exitApplication() },
        visible = visible,
        title = "Brio",
        icon = painterResource(Res.drawable.logo),
        state = state,
        // No system title bar on Windows, where the application draws its own instead — see
        // [DesktopWindowChrome].
        undecorated = DesktopPlatform.drawsOwnWindowFrame,
        // For Mica and Acrylic behind the sidebar and top bar: only a transparent window lets
        // DWM's material show through the chrome. Fixed at creation, so it is on wherever the
        // material is possible and the chosen one can be switched live — see [DesktopWindowBackdrop].
        transparent = DesktopWindowBackdrop.available,
        resizable = true,
        // Ctrl+Q quits from anywhere in the window, as on most Windows media players.
        onPreviewKeyEvent = { event ->
            DesktopKeys.watch(event)
            val quit = event.type == KeyEventType.KeyDown && event.isCtrlPressed && event.key == Key.Q
            if (quit) DesktopWindowVisibility.quit()
            // Space, arrows, Ctrl+F and the rest; see [DesktopKeys].
            quit || DesktopKeys.handle(event)
        },
        onKeyEvent = { event ->
            when {
                event.type != KeyEventType.KeyDown -> false
                DesktopKeys.spaceOffered -> { DesktopKeys.playPause(); true }
                // Here, so it works with nothing in focus, and never twice for a dialog that just closed on it.
                event.key == Key.Escape -> !DesktopKeys.repeating && DesktopKeys.back()
                else -> false
            }
        },
    ) {
        val composeWindow = window
        val openingSize = remember { state.size }
        LaunchedEffect(composeWindow) {
            DesktopWindowVisibility.attachWindow(composeWindow)
            // Minimizing hands over to the mini player; see [DesktopMiniPlayer].
            composeWindow.addWindowStateListener { event ->
                val iconified = (event.newState and java.awt.Frame.ICONIFIED) != 0
                if (iconified) DesktopMiniPlayer.mainPutAway()
                DesktopMiniPlayer.mainIconified.value = iconified
            }
            // AWT's default is white, and it is what shows for the frame or two a moved or resized
            // window takes to repaint: a white band along its edges.
            // Not over a transparent window, whose clear background is what the material shows
            // through; DWM moves that window, so there is no band to hide.
            if (!DesktopWindowBackdrop.available) {
                composeWindow.background = java.awt.Color.BLACK
                composeWindow.contentPane.background = java.awt.Color.BLACK
            } else {
                composeWindow.background = java.awt.Color(0, 0, 0, 0)
                composeWindow.contentPane.background = java.awt.Color(0, 0, 0, 0)
                (composeWindow.contentPane as? javax.swing.JComponent)?.isOpaque = false
                composeWindow.rootPane.isOpaque = false
            }
            // AWT sizes a window in the same scaled units as Compose's dp, so they go over as they
            // are; multiplying by the display scale again opened a 125% screen's window bigger than
            // the screen, running off its right and bottom edges.
            composeWindow.minimumSize = Dimension(MIN_WINDOW_WIDTH_DP.roundToInt(), MIN_WINDOW_HEIGHT_DP.roundToInt())
            // Setting AWT's minimum during the first composition can resize the native peer to
            // that minimum without updating Compose's state. Compose would then keep laying out a
            // 1220dp surface inside a 900dp window, cropping the right edge and putting its resize
            // boundary off-screen until a maximize/restore cycle synchronised the two. Re-assert
            // the requested opening size on the native peer so both layers start in agreement,
            // never larger than the screen's free area.
            val config = composeWindow.graphicsConfiguration
            val insets = java.awt.Toolkit.getDefaultToolkit().getScreenInsets(config)
            val usable = config.bounds.let {
                Dimension(it.width - insets.left - insets.right, it.height - insets.top - insets.bottom)
            }
            composeWindow.size = Dimension(
                openingSize.width.value.roundToInt().coerceAtMost(usable.width),
                openingSize.height.value.roundToInt().coerceAtMost(usable.height),
            )
            val nativeFrame = DesktopPlatform.isWindows && DesktopWindowsFrame.install("Brio")
            if (remembered?.maximized != false && !DesktopWindowMode.maximized.value) {
                if (!DesktopWindowsFrame.toggleMaximize()) DesktopWindowMode.toggleMaximized()
            }
            if (nativeFrame) {
                DesktopWindowBackdrop.apply()
                launch { DesktopTaskbarButtons.run() }
            } else if (DesktopPlatform.isMac && DesktopMacFrame.install(composeWindow)) {
                DesktopWindowBackdrop.apply()
            }
            DesktopGraphicsCompat.watch(composeWindow)
            // Skia's context only exists once the first frame is drawn.
            launch { DesktopGpuCache.keepLimited(composeWindow) }
        }
        val actions = remember {
            DesktopWindowActions(
                minimize = {
                    if (!DesktopWindowsFrame.minimize()) state.isMinimized = true
                },
                toggleMaximize = {
                    if (!DesktopWindowsFrame.toggleMaximize()) {
                        // An undecorated AWT window otherwise maximizes to the monitor bounds on
                        // Windows when the native frame bridge is unavailable. Give AWT the
                        // monitor's usable work area before Compose switches the placement.
                        if (DesktopPlatform.isWindows && !DesktopWindowMode.maximized.value) {
                            val screen = composeWindow.graphicsConfiguration.bounds
                            val insets = Toolkit.getDefaultToolkit().getScreenInsets(
                                composeWindow.graphicsConfiguration,
                            )
                            composeWindow.maximizedBounds = Rectangle(
                                screen.x + insets.left,
                                screen.y + insets.top,
                                screen.width - insets.left - insets.right,
                                screen.height - insets.top - insets.bottom,
                            )
                        }
                        DesktopWindowMode.toggleMaximized()
                    }
                },
                // The same door the system's close button went through, so the tray keeps the
                // process alive exactly as it did before.
                close = { if (DesktopWindowVisibility.onCloseRequest()) exitApplication() },
            )
        }
        val iconified by DesktopMiniPlayer.mainIconified.collectAsState()
        CompositionLocalProvider(
            LocalDesktopWindowActions provides actions,
            LocalDesktopWindowScope provides this,
            LocalLifecycleOwner provides rememberDesktopLifecycle(onScreen = visible && !iconified),
        ) {
            // shortcut: polled, as Windows sends no message when Animation effects flips; fine at 5 s.
            val reduceMotion by produceState(false) {
                while (true) {
                    value = DesktopWindowsFrame.animationsOff()
                    kotlinx.coroutines.delay(5_000)
                }
            }
            val animations by DesktopAppearanceSettings.animations.collectAsState()
            val hoverEffects by DesktopAppearanceSettings.hoverEffects.collectAsState()
            CompositionLocalProvider(
                LocalReduceMotion provides (reduceMotion || !animations),
                LocalMotionPace provides rememberMotionPace(composeWindow),
                LocalPointerHover provides hoverEffects,
                LocalScrollbarsEnabled provides true,
            ) {
                TrackTyping { DesktopFileDrop(onFiles = { DesktopKeys.playFiles(it) }) { AppearanceFadeHost { BitChordDesktopApp() } } }
            }
        }
    }
    DesktopMiniPlayerWindow(mainVisible = visible)
    DesktopConsoleWindow()
    com.music.bitchord.desktop.atmosphere.AtmosphereWindow()
    }
}

private const val MIN_WINDOW_WIDTH_DP = 900.0
private const val MIN_WINDOW_HEIGHT_DP = 600.0
