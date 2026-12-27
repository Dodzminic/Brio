// Stand-ins for the rest of Brio, in memory only.
package com.music.bitchord.desktop

class DesktopPersistence {
    fun string(key: String): String = values[key].orEmpty()
    fun saveString(key: String, value: String) { values[key] = value }
    private companion object { val values = java.util.concurrent.ConcurrentHashMap<String, String>() }
}

object DesktopTrackLog { fun log(text: String) = System.err.println("i $text") }
object DesktopPlatform { const val isWindows = false }
object DesktopWindowsCrypto {
    fun protect(bytes: ByteArray): ByteArray? = null
    fun unprotect(bytes: ByteArray): ByteArray? = null
}
object DesktopYouTubeAuth { const val isSignedIn = true }
object DesktopAccounts {
    class Profile(val profileId: String, val name: String, val avatar: String?)
    class Account(val accountId: String, val name: String, val email: String, val activeProfileId: String?, val profiles: List<Profile>)
    fun activeAccountId(): String? = "test-account"
    fun accounts() = listOf(Account("test-account", System.getProperty("who"), "", null, emptyList()))
}
