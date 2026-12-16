package com.music.bitchord.desktop

import java.net.CookieHandler
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import javafx.application.Platform
import javafx.concurrent.Worker
import javafx.geometry.Insets
import javafx.scene.Scene
import javafx.scene.control.Button
import javafx.scene.control.Label
import javafx.scene.control.ProgressBar
import javafx.scene.layout.VBox
import javafx.stage.Screen
import javafx.scene.layout.BorderPane
import javafx.scene.layout.HBox
import javafx.scene.layout.Priority
import javafx.scene.layout.Region
import javafx.scene.web.WebView
import javafx.stage.Stage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * In-app sign-in, as Android does it: the provider's own web login in a WebView, and the session read
 * from that WebView's cookie jar. The WebView is JavaFX's, the one BotGuard already runs in, so this
 * needs no browser installed, decrypts nothing, and is the same on Windows, macOS and Linux.
 *
 * YouTube Music waits for "Use this profile", as the phone does, so a multi-channel account can pick
 * its identity on the page first. Spotify is taken the moment `sp_dc` is set: JavaFX's WebKit has no
 * DRM, so Spotify's web player fails to start, and closing before it shows is what the phone does
 * too.
 */
internal object DesktopWebSignIn {

    enum class Service(val title: String, val startUrl: String, val cookieUrl: String) {
        YOUTUBE_MUSIC(
            "Sign in to YouTube Music",
            "https://accounts.google.com/ServiceLogin?ltmpl=music&service=youtube&passive=true" +
                "&continue=https%3A%2F%2Fmusic.youtube.com%2F",
            "https://music.youtube.com/",
        ),
        SPOTIFY(
            "Sign in to Spotify",
            "https://accounts.spotify.com/login?continue=https%3A%2F%2Fopen.spotify.com%2F",
            "https://open.spotify.com/",
        ),
    }

    /** Whether a sign-in window can be shown at all: it needs the JavaFX toolkit. */
    val available: Boolean get() = DesktopPoTokenWebView.available

    /** The music.youtube.com `Cookie` header, once the listener confirms the profile. */
    suspend fun captureYouTube(): String = capture(Service.YOUTUBE_MUSIC)

    /** The `sp_dc` cookie's value, taken as soon as Spotify sets it. */
    suspend fun captureSpotify(): String = capture(Service.SPOTIFY)

    private suspend fun capture(service: Service): String {
        check(available) { "This desktop cannot show a sign-in window (JavaFX did not start)." }
        return suspendCancellableCoroutine { continuation ->
            Platform.runLater {
                val window = SignInWindow(service) { result ->
                    if (continuation.isActive) continuation.resumeWith(result)
                }
                continuation.invokeOnCancellation { Platform.runLater(window::cancel) }
                window.show()
            }
        }
    }

    private const val SPOTIFY_COOKIE = "sp_dc"

    /** The cookies [service] would send, as a `Cookie` header value. */
    private fun cookies(service: Service): String = runCatching {
        CookieHandler.getDefault().get(URI(service.cookieUrl), emptyMap())["Cookie"].orEmpty().joinToString("; ")
    }.getOrDefault("")

    private fun youtubeSession(): String? =
        cookies(Service.YOUTUBE_MUSIC).takeIf(DesktopBrowserCookies::hasSigningSecret)

    private fun spotifySession(): String? = cookies(Service.SPOTIFY).split(';')
        .map(String::trim)
        .firstOrNull { it.substringBefore('=') == SPOTIFY_COOKIE }
        ?.substringAfter('=')
        ?.takeIf(String::isNotBlank)

    /** One sign-in: a window that resolves [finish] once, with the session or a cancellation. */
    private class SignInWindow(
        private val service: Service,
        private val finish: (Result<String>) -> Unit,
    ) {
        private val stage = Stage()
        private val root = BorderPane()
        private val confirm = Button("Use this profile")
        // The page's host, since the window has no address bar to show it.
        private val where = Label().apply { style = "-fx-text-fill: #aaaaaa;" }
        // What to do next, in words: the listener should never have to guess the window is waiting on them.
        private val hint = Label().apply {
            isWrapText = true
            style = "-fx-font-size: 13px; -fx-padding: 10 12 10 12; -fx-background-color: #1f1f1f; -fx-text-fill: #ffffff;"
            maxWidth = Double.MAX_VALUE
        }
        // Google's page is heavy for Java's built-in browser; a moving bar shows it is loading, not stuck.
        private val progress = ProgressBar().apply { maxWidth = Double.MAX_VALUE; prefHeight = 4.0 }
        private var loadStartedMs = 0L
        private var view: WebView? = null
        private var storage: Path? = null
        private var done = false

        init {
            stage.title = service.title
            val startOver = Button("Start over").apply { setOnAction { load() } }
            val bar = HBox(8.0, startOver, Region().also { HBox.setHgrow(it, Priority.ALWAYS) }, where)
            bar.padding = Insets(8.0)
            if (service == Service.YOUTUBE_MUSIC) {
                confirm.isDefaultButton = true
                confirm.setOnAction { youtubeSession()?.let { complete(Result.success(it)) } }
                bar.children += confirm
            }
            root.top = VBox(hint, progress)
            root.bottom = bar
            // Tall enough for Google's whole form, but never taller than the screen.
            val screen = Screen.getPrimary().visualBounds
            stage.scene = Scene(root, 520.0, minOf(840.0, screen.height - 40.0))
            // Closing the window is the listener cancelling.
            stage.setOnHidden { cancel() }
            load()
        }

        fun show() = stage.show()

        fun cancel() = complete(Result.failure(CancellationException("sign-in window closed")))

        /**
         * A clean start: an empty cookie jar and a new WebView with storage of its own. Clearing only
         * the cookies is not enough to change account — Spotify also remembers the login in web
         * storage — and starting over is how the listener picks another Google, Facebook or Apple
         * account.
         */
        private fun load() {
            discard()
            DesktopWebCookies.reset()
            val folder = Files.createTempDirectory("bitchord-sign-in-").also { storage = it }
            val next = WebView().also { view = it }
            val engine = next.engine
            engine.userDataDirectory = folder.toFile()
            engine.locationProperty().addListener { _, _, url -> where.text = hostOf(url) }
            progress.progressProperty().bind(engine.loadWorker.progressProperty())
            engine.loadWorker.stateProperty().addListener { _, _, state ->
                if (view !== next) return@addListener
                when (state) {
                    Worker.State.RUNNING -> {
                        loadStartedMs = System.currentTimeMillis()
                        progress.isVisible = true
                    }
                    Worker.State.SUCCEEDED, Worker.State.FAILED -> {
                        progress.isVisible = false
                        DesktopTrackLog.log(
                            "sign-in: ${hostOf(engine.location.orEmpty())} ${state.name.lowercase()} " +
                                "in ${System.currentTimeMillis() - loadStartedMs} ms",
                        )
                        if (state == Worker.State.SUCCEEDED) onPage(engine.location.orEmpty())
                    }
                    else -> Unit
                }
            }
            confirm.isDisable = true
            hint.text = when (service) {
                Service.YOUTUBE_MUSIC -> "Step 1 of 2: sign in with your Google account. " +
                    "It can take a few seconds to load."
                // Facebook turns away logins from this built-in browser, so say so up front.
                Service.SPOTIFY -> "Sign in to Spotify. This window closes by itself once you're in. " +
                    "Facebook login doesn't work here: use your Spotify email, Google or Apple."
            }
            root.center = next
            engine.load(service.startUrl)
        }

        private fun onPage(url: String) {
            when (service) {
                // Reaching YouTube Music only enables confirming: a multi-channel login may still be
                // choosing its identity on this page.
                Service.YOUTUBE_MUSIC -> {
                    val ready = url.startsWith("https://music.youtube.com") && youtubeSession() != null
                    confirm.isDisable = !ready
                    // Lit up once it can be pressed, so the last step is impossible to miss.
                    confirm.style = if (ready) {
                        "-fx-background-color: #ff0033; -fx-text-fill: white; -fx-font-weight: bold;"
                    } else {
                        ""
                    }
                    if (ready) {
                        hint.text = "Step 2 of 2: you're signed in. Pick a channel on the page if you have " +
                            "more than one, then press \"Use this profile\" below."
                    }
                }
                Service.SPOTIFY -> if (url.startsWith("https://open.spotify.com")) {
                    spotifySession()?.let { complete(Result.success(it)) }
                }
            }
        }

        private fun complete(result: Result<String>) {
            if (done) return
            done = true
            if (result.isSuccess) DesktopTrackLog.log("sign-in: ${service.name} session captured in the sign-in window")
            stage.close()
            discard()
            // BitChord keeps its own copy of the session; the window's goes with it.
            DesktopWebCookies.reset()
            finish(result)
        }

        private fun hostOf(url: String): String = runCatching { URI(url).host }.getOrNull().orEmpty()

        /** Stops the current page and deletes its storage. */
        private fun discard() {
            view?.engine?.load("about:blank")
            view = null
            storage?.toFile()?.let { folder ->
                if (!folder.deleteRecursively()) {
                    // The page may still hold its files open for a moment. Retry as the app exits;
                    // a hard kill still leaves the folder behind.
                    DesktopTrackLog.log("sign-in: could not delete ${folder.name} yet; removing it at exit")
                    Runtime.getRuntime().addShutdownHook(Thread { folder.deleteRecursively() })
                }
            }
            storage = null
        }
    }
}

/**
 * The cookie jar every JavaFX WebView in the app uses, installed before the first one exists.
 *
 * JavaFX's HTTP2Loader builds one HttpClient with whatever [CookieHandler.getDefault] is at its first
 * request and keeps it, so replacing the default afterwards changes nothing for the WebView. This
 * wrapper stays the default and [reset] swaps what is inside it. The jar inside is JavaFX's own:
 * `java.net.CookieManager` drops cookies Spotify's login depends on.
 */
internal object DesktopWebCookies : CookieHandler() {
    @Volatile
    private var jar: CookieHandler = com.sun.webkit.network.CookieManager()

    fun install() = setDefault(this)

    fun reset() {
        jar = com.sun.webkit.network.CookieManager()
    }

    override fun get(uri: URI, requestHeaders: Map<String, List<String>>): Map<String, List<String>> =
        jar.get(uri, requestHeaders)

    override fun put(uri: URI, responseHeaders: Map<String, List<String>>) = jar.put(uri, responseHeaders)
}
