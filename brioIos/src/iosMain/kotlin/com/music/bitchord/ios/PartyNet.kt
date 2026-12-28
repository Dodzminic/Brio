@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package com.music.bitchord.ios

import com.music.bitchord.Web
import com.music.bitchord.data.listentogether.PartyNetwork
import com.music.bitchord.slowWork
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.withContext
import platform.Foundation.HTTPBody
import platform.Foundation.HTTPMethod
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSURLSessionWebSocketMessage
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Foundation.setValue

/** Listen Together over Apple's own network code. [base] is a checked address, see [checked]. */
internal class PartyNet(private val base: String) : PartyNetwork {
    override suspend fun ask(method: String, path: String, token: String?, body: String?): PartyNetwork.Answer = withContext(slowWork) {
        val request = Web.request(NSURL.URLWithString(base + path) ?: return@withContext PartyNetwork.Answer(0, ""))
        request.HTTPMethod = method
        token?.let { request.setValue("Bearer $it", forHTTPHeaderField = "Authorization") }
        body?.let { request.setValue("application/json", forHTTPHeaderField = "Content-Type"); request.HTTPBody = NSString.create(string = it).dataUsingEncoding(NSUTF8StringEncoding) }
        Web.ask(request).let { PartyNetwork.Answer(it.status, it.text.orEmpty()) }
    }

    override fun open(path: String, token: String, onText: (String) -> Unit, onClosed: () -> Unit): PartyNetwork.Socket {
        val request = Web.request(NSURL.URLWithString("ws" + base.removePrefix("http") + path)!!)
        request.setValue("Bearer $token", forHTTPHeaderField = "Authorization")
        val task = Web.session.webSocketTaskWithRequest(request)
        // The queue of a long party is larger than Apple's own limit of one megabyte only in theory; the server's is 256 KB.
        fun listen() {
            task.receiveMessageWithCompletionHandler { message, error ->
                if (error != null || message == null) return@receiveMessageWithCompletionHandler onClosed()
                message.string?.let(onText)
                listen()
            }
        }
        listen()
        task.resume()
        return object : PartyNetwork.Socket {
            override fun send(text: String) = task.sendMessage(NSURLSessionWebSocketMessage(string = text)) { error -> if (error != null) onClosed() }
            override fun close() { task.cancel(); onClosed() }
        }
    }

    companion object {
        private val HOME = Regex("""http://(localhost|\d{1,3}(\.\d{1,3}){3})(:\d+)?""")
        /** https, or a number in the home network, as the server itself asks; null for everything else. */
        fun checked(typed: String): String? {
            val plain = typed.trim().trimEnd('/')
            val full = if ("://" in plain) plain else "https://$plain"
            return full.takeIf { (it.startsWith("https://", true) && it.length > 10 && NSURL.URLWithString(it)?.host != null) || HOME.matches(it) }
        }
    }
}
