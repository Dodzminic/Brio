package com.music.bitchord.data

object DebugLog {
    fun i(tag: String, text: String) = System.err.println("i $text")
    fun w(tag: String, text: String) = System.err.println("w $text")
    fun d(tag: String, text: String) = Unit
}

val SecureDns: okhttp3.Dns = okhttp3.Dns.SYSTEM
