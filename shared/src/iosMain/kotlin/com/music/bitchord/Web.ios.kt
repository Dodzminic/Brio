package com.music.bitchord

import platform.Foundation.HTTPMethod
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSURLComponents
import platform.Foundation.NSURLQueryItem
import platform.Foundation.NSURLRequest
import platform.Foundation.NSURLRequestReloadIgnoringLocalCacheData
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionConfiguration
import platform.Foundation.NSURLSessionTask
import platform.Foundation.NSURLSessionTaskDelegateProtocol
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.setValue
import platform.darwin.DISPATCH_TIME_FOREVER
import platform.darwin.NSObject
import platform.darwin.dispatch_semaphore_create
import platform.darwin.dispatch_semaphore_signal
import platform.darwin.dispatch_semaphore_wait

/** [status] is 0 when nothing answered. */
class WebAnswer(val status: Int, val body: NSData?, private val header: (String) -> String?) {
    val ok get() = status in 200..299
    val text: String? get() = body?.let { NSString.create(it, NSUTF8StringEncoding)?.toString() }
    fun header(name: String) = header.invoke(name)
}

/** Requests of Brio's own: nothing kept, no cookies, and no going along to another address, which could take a sign-in elsewhere. */
object Web {
    private class Stay : NSObject(), NSURLSessionTaskDelegateProtocol {
        override fun URLSession(session: NSURLSession, task: NSURLSessionTask, willPerformHTTPRedirection: NSHTTPURLResponse, newRequest: NSURLRequest, completionHandler: (NSURLRequest?) -> Unit) = completionHandler(null)
    }

    val session: NSURLSession by lazy { session(Stay()) }

    /** One of its own for whoever listens to every step; [to] has to refuse redirections itself. */
    fun session(to: NSURLSessionTaskDelegateProtocol): NSURLSession {
        val plain = NSURLSessionConfiguration.ephemeralSessionConfiguration
        plain.HTTPCookieStorage = null
        plain.requestCachePolicy = NSURLRequestReloadIgnoringLocalCacheData
        plain.timeoutIntervalForRequest = 15.0
        return NSURLSession.sessionWithConfiguration(plain, to, null)
    }

    fun address(address: String, query: List<Pair<String, String>>): NSURL? {
        val parts = NSURLComponents.componentsWithString(address) ?: return null
        if (query.isNotEmpty()) {
            parts.queryItems = query.map { (name, value) -> NSURLQueryItem(name, value) }
            // Apple leaves a plus as it is; servers read it as a space.
            parts.percentEncodedQuery = parts.percentEncodedQuery?.replace("+", "%2B")
        }
        return parts.URL
    }

    fun request(url: NSURL, agent: String = "Brio") = NSMutableURLRequest(uRL = url).apply { setValue(agent, forHTTPHeaderField = "User-Agent") }

    /** Waits for the answer; never on the main thread. */
    fun ask(request: NSURLRequest): WebAnswer {
        val done = dispatch_semaphore_create(0)
        var answer = WebAnswer(0, null) { null }
        session.dataTaskWithRequest(request) { body: NSData?, response, _: NSError? ->
            (response as? NSHTTPURLResponse)?.let { said -> answer = WebAnswer(said.statusCode.toInt(), body) { said.valueForHTTPHeaderField(it) } }
            dispatch_semaphore_signal(done)
        }.resume()
        dispatch_semaphore_wait(done, DISPATCH_TIME_FOREVER)
        return answer
    }
}

actual fun askAddress(address: String, query: List<Pair<String, String>>, agent: String): String? {
    if (!address.startsWith("https://")) return null
    return Web.ask(Web.request(Web.address(address, query) ?: return null, agent)).takeIf { it.ok }?.text
}
