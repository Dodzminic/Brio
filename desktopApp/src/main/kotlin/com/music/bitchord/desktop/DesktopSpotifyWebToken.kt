package com.music.bitchord.desktop

import javafx.animation.AnimationTimer
import javafx.application.Platform
import javafx.scene.web.WebEngine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import netscape.javascript.JSObject
import java.net.CookieHandler
import java.net.URI
import java.nio.file.Files
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/**
 * Reads the bearer Spotify's own web player mints for itself, as the phone does: the real
 * open.spotify.com loads in a hidden JavaFX page with the listener's `sp_dc`, and a hook placed on
 * fetch/XHR before the player's bundle runs hands back the `/api/token` answer. Nothing here signs
 * or forges a request; the page does its own checks.
 */
internal object DesktopSpotifyWebToken {

    class Harvested(val token: String, val expiresAtMs: Long, val clientId: String?)

    sealed interface Outcome {
        class Token(val value: Harvested) : Outcome
        /** The page only ever got an anonymous token: Spotify no longer accepts this sign-in. */
        data object SignedOut : Outcome
        data object Failed : Outcome
    }

    private const val TIMEOUT_MS = 25_000L
    private const val BRIDGE = "brioSpotifyToken"
    private const val SPOTIFY_URL = "https://open.spotify.com/"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** Blocks the caller for up to [TIMEOUT_MS]; never call it on the JavaFX thread. */
    fun harvest(cookie: String): Outcome {
        if (cookie.isBlank() || !DesktopPoTokenWebView.available || Platform.isFxApplicationThread()) {
            return Outcome.Failed
        }
        val result = CompletableFuture<Outcome>()
        var page: Page? = null
        Platform.runLater {
            runCatching { page = Page(cookie, result).also(Page::start) }
                .onFailure { result.complete(Outcome.Failed) }
        }
        val outcome = runCatching { result.get(TIMEOUT_MS, TimeUnit.MILLISECONDS) }.getOrNull()
        val ended = CompletableFuture<Boolean>()
        Platform.runLater {
            runCatching { page?.close() }
            ended.complete(page?.sawAnonymous == true)
        }
        val sawAnonymous = runCatching { ended.get(5, TimeUnit.SECONDS) }.getOrDefault(false)
        return outcome ?: (if (sawAnonymous) Outcome.SignedOut else Outcome.Failed)
    }

    /** One hidden page; every method runs on the JavaFX thread. */
    private class Page(private val cookie: String, private val result: CompletableFuture<Outcome>) {
        private val engine = WebEngine()
        private val storage = Files.createTempDirectory("brio-spotify-")
        // Held here because JavaFX keeps only a weak reference to an object handed to the page.
        private val bridge = TokenBridge(::onPayload)
        var sawAnonymous = false

        // The hook must land on the player's own page before its bundle asks for a token, so it is
        // re-offered every frame until that page exists.
        private val hook = object : AnimationTimer() {
            override fun handle(now: Long) {
                runCatching {
                    if (engine.executeScript("location.host") != "open.spotify.com") return
                    if (engine.executeScript("!!window.__brioTokenHook") == true) return
                    (engine.executeScript("window") as JSObject).setMember(BRIDGE, bridge)
                    engine.executeScript(HOOK_SCRIPT)
                }
            }
        }

        fun start() {
            setCookie("sp_dc=$cookie; Domain=.spotify.com; Path=/; Secure; HttpOnly")
            engine.userDataDirectory = storage.toFile()
            engine.userAgent = CANVAS_UA
            // The page may only ever be Spotify's: anything else ends the harvest.
            engine.locationProperty().addListener { _, _, url ->
                if (!isSpotify(url)) result.complete(Outcome.Failed)
            }
            hook.start()
            engine.load(SPOTIFY_URL)
        }

        fun close() {
            hook.stop()
            engine.load(null)
            // The session lives in Brio's own store; the shared page cookie jar must not keep it.
            setCookie("sp_dc=; Domain=.spotify.com; Path=/; Secure; HttpOnly; Max-Age=0")
            if (!storage.toFile().deleteRecursively()) {
                Runtime.getRuntime().addShutdownHook(Thread { storage.toFile().deleteRecursively() })
            }
        }

        private fun setCookie(header: String) = runCatching {
            CookieHandler.getDefault()?.put(URI(SPOTIFY_URL), mapOf("Set-Cookie" to listOf(header)))
        }

        private fun onPayload(payload: String?) {
            if (payload.isNullOrBlank() || result.isDone || !isSpotify(engine.location)) return
            parse(payload)?.let { (harvested, anonymous) ->
                // The player can mint an anonymous token first; only a signed-in one will do.
                if (anonymous) sawAnonymous = true else result.complete(Outcome.Token(harvested))
            }
        }
    }

    /** What the page calls; public because JavaFX only calls into public classes. */
    class TokenBridge(private val onPayload: (String?) -> Unit) {
        fun onTokenPayload(payload: String?) = onPayload(payload)
    }

    /** The token and whether it is anonymous, from an `/api/token` body. */
    internal fun parse(payload: String, now: Long = System.currentTimeMillis()): Pair<Harvested, Boolean>? =
        runCatching {
            val root = json.parseToJsonElement(payload).jsonObject
            val token = root["accessToken"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank)
                ?: return null
            val anonymous = root["isAnonymous"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() ?: false
            // Spotify gives this in milliseconds since the epoch.
            val expires = root["accessTokenExpirationTimestampMs"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                ?.takeIf { it > now } ?: (now + 3_600_000)
            Harvested(token, expires, root["clientId"]?.jsonPrimitive?.contentOrNull) to anonymous
        }.getOrNull()

    private fun isSpotify(url: String?): Boolean =
        runCatching { URI(url.orEmpty()).let { it.scheme == "https" && it.host == "open.spotify.com" } }
            .getOrDefault(false)

    private val HOOK_SCRIPT = """
        (function () {
          if (window.__brioTokenHook) return;
          window.__brioTokenHook = true;
          var report = function (body) { try { $BRIDGE.onTokenPayload(body); } catch (e) {} };
          var isToken = function (u) { try { return String(u).indexOf('/api/token') !== -1; } catch (e) { return false; } };
          var origFetch = window.fetch;
          if (origFetch) {
            window.fetch = function (input, init) {
              var url = (input && input.url) ? input.url : input;
              var result = origFetch.apply(this, arguments);
              if (isToken(url)) {
                try { result.then(function (res) { res.clone().text().then(report).catch(function () {}); }).catch(function () {}); } catch (e) {}
              }
              return result;
            };
          }
          var origOpen = XMLHttpRequest.prototype.open;
          XMLHttpRequest.prototype.open = function (method, url) { this.__brioUrl = url; return origOpen.apply(this, arguments); };
          var origSend = XMLHttpRequest.prototype.send;
          XMLHttpRequest.prototype.send = function () {
            var xhr = this;
            try { xhr.addEventListener('load', function () { if (isToken(xhr.__brioUrl)) report(xhr.responseText); }); } catch (e) {}
            return origSend.apply(this, arguments);
          };
        })();
    """.trimIndent()
}
