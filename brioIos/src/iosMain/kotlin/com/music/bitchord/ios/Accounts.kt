@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class, kotlin.io.encoding.ExperimentalEncodingApi::class)

package com.music.bitchord.ios

import com.music.bitchord.Web
import com.music.bitchord.data.sources.GoogleClient
import com.music.bitchord.data.sources.ServerProblem
import com.music.bitchord.data.sources.SignedOut
import com.music.bitchord.data.sources.YouTubeAccount
import com.music.bitchord.data.sources.YouTubeData
import com.music.bitchord.looks.PhoneFiles
import com.music.bitchord.slowWork
import com.music.bitchord.wallClock
import kotlin.io.encoding.Base64
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import platform.AuthenticationServices.ASWebAuthenticationPresentationContextProvidingProtocol
import platform.AuthenticationServices.ASWebAuthenticationSession
import platform.CoreCrypto.CC_SHA256
import platform.Foundation.HTTPBody
import platform.Foundation.HTTPMethod
import platform.Foundation.NSBundle
import platform.Foundation.NSURL
import platform.Foundation.setValue
import platform.Security.SecRandomCopyBytes
import platform.Security.errSecSuccess
import platform.Security.kSecRandomDefault
import platform.UIKit.UIWindow
import platform.darwin.NSObject

/** The listener's Google accounts on this device. What Google hands out for them stands in the keychain and nowhere else. Main thread only. */
internal object Accounts {
    class View(val all: List<YouTubeAccount>, val active: String) { val now get() = all.firstOrNull { it.id == active } }

    private const val PLACE = "google-accounts"
    private val json = Json { ignoreUnknownKeys = true }
    private val many = ListSerializer(YouTubeAccount.serializer())
    private val chosen = words("google_active")
    /** The keychain outlives the app. Whoever deletes Brio does not expect to be signed in when it comes back. */
    private val here = switch("google_here")
    private val shown = MutableStateFlow(View(emptyList(), ""))
    val view: StateFlow<View> get() = shown

    /** Named when the app is built, by whoever builds it; without it nobody can sign in and Brio says so. */
    private val google = GoogleClient(NSBundle.mainBundle.objectForInfoDictionaryKey("BrioGoogleClientID") as? String ?: "") { asked ->
        withContext(slowWork) {
            val request = Web.request(NSURL.URLWithString(asked.address)!!)
            asked.token?.let { request.setValue("Bearer $it", forHTTPHeaderField = "Authorization") }
            asked.form?.let { request.HTTPMethod = "POST"; request.HTTPBody = PhoneFiles.data(it.encodeToByteArray()); request.setValue("application/x-www-form-urlencoded", forHTTPHeaderField = "Content-Type") }
            Web.ask(request).let { GoogleClient.Reply(it.status, it.text.orEmpty()) }
        }
    }
    val possible get() = google.valid

    /** The chosen profile's YouTube; one for as long as the profile stays chosen, so its short-lived token is asked for once. */
    var data: YouTubeData? = null
        private set

    /** Who Google led back with, until the listener says "Use this profile". */
    class Guest(val account: YouTubeAccount, val data: YouTubeData)
    val guest = MutableStateFlow<Guest?>(null)
    val busy = MutableStateFlow(false)

    fun start() {
        if (!here.value) { Keychain.put(PLACE, null); here.value = true; return }
        val kept = Keychain.get(PLACE)?.let { runCatching { json.decodeFromString(many, it) }.getOrNull() } ?: return
        put(kept.map { it.fresh(wallClock()) }, chosen.value)
        kept.filter { it.due(wallClock()) }.forEach { old -> Player.main.launch { lookAgain(old) } }
    }

    /** Google wants to know that a name and a picture still hold; and a sign-in taken back there ends here too. */
    private suspend fun lookAgain(old: YouTubeAccount) {
        try {
            val new = (if (old.id == shown.value.active) data!! else YouTubeData(google, old.refresh)).profile()
            if (new.id == old.id) put(shown.value.all.map { if (it.id == old.id) new else it }, shown.value.active)
        } catch (e: SignedOut) { ended(old.id) } catch (_: ServerProblem) { /* Tomorrow then. */ }
    }

    private fun put(all: List<YouTubeAccount>, active: String): Boolean {
        val before = shown.value
        val now = all.firstOrNull { it.id == active } ?: all.firstOrNull()
        if (!Keychain.put(PLACE, if (all.isEmpty()) null else json.encodeToString(many, all))) return false
        chosen.value = now?.id.orEmpty()
        if (now?.refresh != before.now?.refresh || data == null) { data = now?.let { YouTubeData(google, it.refresh) }; Tube.forget() }
        shown.value = View(all, now?.id.orEmpty())
        return true
    }

    /** Google's own page, in Apple's own sheet, which shows Brio nothing but the answer. */
    fun add() {
        if (busy.value || !possible) return
        busy.value = true
        Player.main.launch {
            try {
                val verifier = random(32)
                val state = random(16)
                val back = opened(google.page(challenge(verifier), state)) ?: return@launch
                val tokens = google.tokens(google.code(back, state) ?: return@launch, verifier)
                val refresh = tokens.refresh ?: throw ServerProblem("Google did not say how to stay signed in. Try again.")
                val data = YouTubeData(google, refresh, tokens)
                guest.value = Guest(try { data.profile() } catch (e: ServerProblem) { google.revoke(refresh); throw e }, data)
            } catch (e: ServerProblem) { Player.message.value = e.message } catch (e: SignedOut) { Player.message.value = e.message } finally { busy.value = false }
        }
    }

    fun use(new: Guest) {
        guest.value = null
        if (put(shown.value.all.filter { it.id != new.account.id } + new.account, new.account.id)) Player.message.value = "Signed in as ${new.account.name}" else Player.message.value = "This device did not take the sign-in"
    }
    /** Google withdraws all that Brio may see of one account at once, so a profile that is in use here already keeps it. */
    fun refuse(new: Guest) { guest.value = null; if (shown.value.all.none { it.id == new.account.id }) Player.main.launch { google.revoke(new.account.refresh) } }
    fun choose(id: String) { put(shown.value.all, id) }

    fun signOut(id: String) {
        val gone = shown.value.all.firstOrNull { it.id == id } ?: return
        put(shown.value.all - gone, shown.value.active)
        Player.main.launch { Player.message.value = if (google.revoke(gone.refresh)) "Signed out" else "Signed out here. Google did not answer: remove Brio on your Google account's page too." }
    }
    fun ended(id: String?) {
        val gone = shown.value.all.firstOrNull { it.id == id } ?: return
        put(shown.value.all - gone, shown.value.active)
        Player.message.value = "Google has ended the sign-in of ${gone.name}. Add the account again."
    }

    // Neither Apple's sheet nor who it asks is held by anybody else.
    private var sheet: ASWebAuthenticationSession? = null
    private val asks = object : NSObject(), ASWebAuthenticationPresentationContextProvidingProtocol {
        override fun presentationAnchorForWebAuthenticationSession(session: ASWebAuthenticationSession): UIWindow? = PhoneFiles.top()?.view?.window
    }

    private suspend fun opened(address: String): String? {
        val back = CompletableDeferred<String?>()
        val session = ASWebAuthenticationSession(NSURL.URLWithString(address)!!, google.scheme) { url, _ -> back.complete(url?.absoluteString) }
        session.presentationContextProvider = asks
        sheet = session
        if (!session.start()) throw ServerProblem("The sign-in page could not be opened")
        return back.await().also { sheet = null }
    }

    private val plain = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
    private fun random(size: Int) = ByteArray(size).also { bytes -> check(bytes.usePinned { SecRandomCopyBytes(kSecRandomDefault, size.toULong(), it.addressOf(0)) } == errSecSuccess) }.let(plain::encode)
    private fun challenge(verifier: String): String {
        val from = verifier.encodeToByteArray()
        val hash = UByteArray(32)
        from.usePinned { a -> hash.usePinned { b -> CC_SHA256(a.addressOf(0), from.size.toUInt(), b.addressOf(0)) } }
        return plain.encode(hash.toByteArray())
    }
}

/** What YouTube showed in this sitting, so that going back asks nothing twice. Gone with the app, and with another profile. */
internal object Tube {
    private val seen = LinkedHashMap<String, YouTubeData.Part<*>>()
    fun forget() = seen.clear()
    @Suppress("UNCHECKED_CAST")
    fun <T> known(what: String) = seen[what] as YouTubeData.Part<T>?
    fun keep(what: String, part: YouTubeData.Part<*>) { seen[what] = part; if (seen.size > 40) seen.remove(seen.keys.first()) }
}
