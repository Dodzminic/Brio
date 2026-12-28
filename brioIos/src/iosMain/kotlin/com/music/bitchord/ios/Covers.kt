@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package com.music.bitchord.ios

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.Uri
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import com.music.bitchord.Web
import com.music.bitchord.data.sources.SubsonicServer
import com.music.bitchord.looks.PhoneFiles
import com.music.bitchord.slowWork
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.withContext
import okio.Buffer
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL

/**
 * Every cover has a name that says nothing about where it lies: the app's folders move with each update, and the private
 * server's addresses carry its sign-in.
 */
internal object Covers {
    private const val KEPT = "brio-cover:"
    private val folder by lazy { "${LocalFiles.caches}/covers".also { NSFileManager.defaultManager.createDirectoryAtPath(it, true, null, null) } }
    private fun path(name: String) = "$folder/${name.filter { it.isLetterOrDigit() || it == '-' }}"

    fun keep(name: String, bytes: ByteArray): String? = if (PhoneFiles.write(path(name), bytes)) KEPT + name else null
    fun there(cover: String?) = cover?.startsWith(KEPT) != true || NSFileManager.defaultManager.fileExistsAtPath(path(cover.removePrefix(KEPT)))

    /** Never on the main thread: it may go to the network. */
    fun bytes(cover: String): ByteArray? = when {
        cover.startsWith(KEPT) -> PhoneFiles.read(path(cover.removePrefix(KEPT)))
        cover.startsWith(SubsonicServer.COVER) -> {
            val id = cover.removePrefix(SubsonicServer.COVER)
            val name = "server-${id.encodeToByteArray().joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }}"
            PhoneFiles.read(path(name)) ?: PrivateServer.now?.coverAddress(id, 1000)?.let(::fetch)?.also { PhoneFiles.write(path(name), it) }
        }
        cover.startsWith("https://") -> fetch(cover)
        else -> null
    }
    private fun fetch(address: String) = NSURL.URLWithString(address)?.let { Web.ask(Web.request(it)) }?.takeIf { it.ok }?.body?.raw()?.takeIf { it.isNotEmpty() }

    fun start() = SingletonImageLoader.setSafe { context: PlatformContext -> ImageLoader.Builder(context).components { add(Ours) }.build() }

    private object Ours : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            val cover = data.toString()
            if (!cover.startsWith(KEPT) && !cover.startsWith(SubsonicServer.COVER) && !cover.startsWith("https://")) return null
            return object : Fetcher {
                override suspend fun fetch(): FetchResult? = withContext(slowWork) { bytes(cover) }?.let { SourceFetchResult(ImageSource(Buffer().write(it), options.fileSystem), null, DataSource.DISK) }
            }
        }
    }
}
