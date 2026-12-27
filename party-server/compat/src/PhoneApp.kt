// Stand-ins for the rest of the phone app: a made-up listener, and no default server.
package com.music.bitchord

object BuildConfig { const val LISTEN_TOGETHER_SERVER = "https://default.invalid" }

object BitChordApplication { val authStore = AuthStore }

object AuthStore {
    class Profile(val profileId: String, val name: String, val avatar: String?)
    class Session(val accountId: String, val name: String, val email: String, val activeProfileId: String?, val profiles: List<Profile>)
    val isSignedIn = true
    val activeSession: Session? = Session("test-account", System.getProperty("who"), "", null, emptyList())
}
