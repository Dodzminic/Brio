@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package com.music.bitchord.ios

import com.music.bitchord.Web
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.sources.ServerProblem
import com.music.bitchord.data.sources.ServerSignIn
import com.music.bitchord.data.sources.SubsonicServer
import com.music.bitchord.playback.ArrivingFile
import com.music.bitchord.slowWork
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.CoreCrypto.CC_MD5
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.NSDate
import platform.Foundation.NSFileSize
import platform.Foundation.NSNumber
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Foundation.timeIntervalSince1970
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.SecRandomCopyBytes
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecRandomDefault
import platform.Security.kSecReturnData
import platform.Security.kSecValueData

/** Secrets lie in the phone's keychain, for this device only and never in a backup. */
internal object Keychain {
    private const val SERVICE = "io.github.dodzminic.brio"
    private fun <T> asked(name: String, more: Map<Any?, Any?> = emptyMap(), act: (platform.CoreFoundation.CFMutableDictionaryRef?) -> T): T {
        val question = CFDictionaryCreateMutable(null, 0, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
        val held = (listOf(name, SERVICE) + more.values).map { CFBridgingRetain(it) }
        CFDictionaryAddValue(question, kSecClass, kSecClassGenericPassword)
        CFDictionaryAddValue(question, kSecAttrAccount, held[0])
        CFDictionaryAddValue(question, kSecAttrService, held[1])
        more.values.firstOrNull()?.let { CFDictionaryAddValue(question, kSecValueData, held[2]) }
        try { return act(question) } finally { held.forEach { CFRelease(it) }; CFRelease(question) }
    }

    /** False when the phone would not take it. */
    fun put(name: String, secret: String?): Boolean {
        asked(name) { SecItemDelete(it) }
        val data = secret?.let { NSString.create(string = it).dataUsingEncoding(NSUTF8StringEncoding) } ?: return true
        return asked(name, mapOf(null to data)) { CFDictionaryAddValue(it, kSecAttrAccessible, kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly); SecItemAdd(it, null) } == errSecSuccess
    }

    fun get(name: String): String? = memScoped {
        val found = alloc<CFTypeRefVar>()
        val said = asked(name) { CFDictionaryAddValue(it, kSecReturnData, kCFBooleanTrue); CFDictionaryAddValue(it, kSecMatchLimit, kSecMatchLimitOne); SecItemCopyMatching(it, found.ptr) }
        if (said != errSecSuccess) return null
        (CFBridgingRelease(found.value) as? NSData)?.raw()?.decodeToString()
    }
}

/** The listener's own Navidrome server, or another that speaks its language. */
internal object PrivateServer {
    private const val SECRET = "server"
    private val address = words("server_address")
    private val user = words("server_user")
    /** The name shown for it once it has answered. */
    val label = words("server_label")
    val mayKeep = switch("server_may_keep")
    private val connected = MutableStateFlow<SubsonicServer?>(null)
    val state: StateFlow<SubsonicServer?> get() = connected
    val now: SubsonicServer? get() = connected.value
    val savedAddress get() = address.value
    val savedUser get() = user.value

    private fun made(address: String, user: String, secret: String) = SubsonicServer(ServerSignIn(address, user, secret)) { url ->
        withContext(slowWork) {
            val answer = NSURL.URLWithString(url)?.let { Web.ask(Web.request(it)) }
            SubsonicServer.Reply(answer?.status ?: 0, answer?.text.orEmpty(), answer?.header("Retry-After")?.toLongOrNull())
        }
    }

    fun start() {
        if (address.value.isEmpty()) return
        Keychain.get(SECRET)?.let { connected.value = made(address.value, user.value, it) }
    }

    /** Null when it is connected, else why not. A [password] without a [name] is an API key. */
    suspend fun connect(typed: String, name: String, password: String): String? {
        val to = SubsonicServer.address(typed)
        if (!to.startsWith("https://", ignoreCase = true)) return "Brio only opens https addresses, so that nobody on the way can read your sign-in."
        if (password.isBlank()) return "Enter the password, or an API key without a name."
        val who = name.trim()
        val secret = if (who.isEmpty()) password.trim() else seal(password)
        val server = made(to, who, secret)
        val label = try { server.hello() } catch (e: ServerProblem) { return e.message }
        val kept = Keychain.put(SECRET, secret)
        address.value = to
        user.value = who
        this.label.value = label
        mayKeep.value = server.letsSave()
        connected.value = server
        return if (kept) null else "Connected. This device did not keep the sign-in, so Brio will ask for it again next time."
    }

    fun forget() {
        Keychain.put(SECRET, null)
        connected.value = null
        arriving.values.toList().forEach { it.cancel() }
        address.value = ""; user.value = ""; label.value = ""; mayKeep.value = false
    }

    /** The salted form the server accepts, from which the password cannot be read back. */
    private fun seal(password: String): String {
        val random = ByteArray(12)
        random.usePinned { check(SecRandomCopyBytes(kSecRandomDefault, 12u, it.addressOf(0)) == 0) }
        val salt = hex(random)
        val text = (password + salt).encodeToByteArray()
        val sum = UByteArray(16)
        text.usePinned { from -> sum.usePinned { to -> CC_MD5(from.addressOf(0), text.size.toUInt(), to.addressOf(0)) } }
        return "$salt:${hex(sum.toByteArray())}"
    }
    private fun hex(bytes: ByteArray) = bytes.joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }

    // ── Songs. All of this is asked for on the main thread.

    private val folder by lazy {
        val files = NSFileManager.defaultManager
        "${LocalFiles.caches}/server".also { at ->
            files.createDirectoryAtPath(at, true, null, null)
            // Left over from a time when the app was closed in the middle of a song.
            files.contentsOfDirectoryAtPath(at, null).orEmpty().filterIsInstance<String>().filter { it.endsWith(".part") }.forEach { files.removeItemAtPath("$at/$it", null) }
        }
    }
    private val arriving = HashMap<String, Arriving>()

    fun converts(song: Song) = SubsonicServer.converts(song.localFormat)
    private fun path(song: Song) = "$folder/${hex(song.videoId.removePrefix(SubsonicServer.SONG).encodeToByteArray())}.${if (converts(song)) "mp3" else song.localFormat ?: "audio"}"

    /** On its way, perhaps already since it was asked for before. */
    private fun coming(song: Song): Arriving {
        val id = song.videoId
        arriving[id]?.takeIf { it.problem == null }?.let { return it }
        val server = now ?: throw ServerProblem("The private server is not connected.")
        return Arriving(server, id.removePrefix(SubsonicServer.SONG), converts(song), path(song)) { gone -> Player.main.launch { if (arriving[id] === gone) arriving.remove(id) } }
            .also { arriving[id] = it; it.start() }
    }

    /** The whole file, unchanged unless this device cannot open it. The last [MOST] stay for the next time, as far as they are not larger than [ROOM] together. */
    suspend fun file(song: Song, keep: Boolean = false): String {
        val path = path(song)
        if (NSFileManager.defaultManager.fileExistsAtPath(path)) return path
        val file = coming(song)
        if (keep) file.kept = true
        file.whole.await()
        withContext(slowWork) { tidy() }
        return path
    }

    /** The same while it still comes; null when it is here already, or can only be heard as a whole. */
    suspend fun stream(song: Song): Arriving? {
        if (NSFileManager.defaultManager.fileExistsAtPath(path(song))) return null
        return coming(song).let { file -> file.takeIf { it.readable.await() } }
    }

    /** Songs that were skipped need not come any more. */
    fun only(songs: Set<String?>) = arriving.filter { it.key !in songs && !it.value.kept }.values.forEach { it.cancel() }

    private fun tidy() {
        val files = NSFileManager.defaultManager
        val all = files.contentsOfDirectoryAtPath(folder, null).orEmpty().filterIsInstance<String>().filter { !it.endsWith(".part") }.map { "$folder/$it" }.map { it to files.attributesOfItemAtPath(it, null) }
            .sortedByDescending { (it.second?.get(NSFileModificationDate) as? NSDate)?.timeIntervalSince1970 ?: 0.0 }
        all.drop(ArrivingFile.mayStay(all.map { (it.second?.get(NSFileSize) as? NSNumber)?.longLongValue ?: 0 }, MOST, ROOM)).forEach { files.removeItemAtPath(it.first, null) }
    }
    private const val MOST = 30
    private const val ROOM = 1024L * 1024 * 1024
}
