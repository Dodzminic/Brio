package com.music.bitchord.auth

object EncryptedPrefs {
    fun openSecure(context: android.content.Context, name: String): android.content.SharedPreferences? = context.getSharedPreferences("secure-$name", 0)
}
