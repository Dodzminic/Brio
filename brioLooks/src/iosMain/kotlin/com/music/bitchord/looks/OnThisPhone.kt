@file:OptIn(ExperimentalForeignApi::class)

package com.music.bitchord.looks

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.music.bitchord.slowWork
import com.music.bitchord.ui.theme.HideSystemBars
import com.music.bitchord.ui.theme.PhoneScreen
import kotlin.math.max
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSData
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID
import platform.Foundation.lowPowerModeEnabled
import platform.UIKit.UIApplication
import platform.UIKit.UIDevice
import platform.UIKit.UIGraphicsImageRenderer
import platform.UIKit.UIGraphicsImageRendererFormat
import platform.UIKit.UIImage
import platform.UIKit.UIUserInterfaceIdiomPad
import platform.UniformTypeIdentifiers.UTTypeData
import platform.UniformTypeIdentifiers.UTTypeText

// What Brio Studio and the stage ask of the phone they are on, answered for the iPhone and iPad. Android's answers have the same names.

/** Once, before the first screen. */
fun BrioLooks.start(host: BrioHost) = begin(host, NSProcessInfo.processInfo.lowPowerModeEnabled)

/** An iPhone, on which a machine lies down; not an iPad. */
@Composable
internal fun narrowScreen(): Boolean = UIDevice.currentDevice.userInterfaceIdiom != UIUserInterfaceIdiomPad

/** The clock and the bar at the foot step aside and the screen stays on, for as long as this is shown. */
@Composable
internal fun WholeScreen() {
    HideSystemBars(true)
    DisposableEffect(Unit) {
        UIApplication.sharedApplication.idleTimerDisabled = true
        onDispose { UIApplication.sharedApplication.idleTimerDisabled = false }
    }
}

@Composable
internal fun Lying() = DisposableEffect(Unit) {
    PhoneScreen.turn("sideways")
    onDispose { PhoneScreen.turn("free") }
}

private val backdrops by lazy { PhoneFiles.folder("backdrop") }

/** Opens Apple's own picture picker; [onKept] gets the name of Brio's small copy. */
@Composable
internal fun pictureChoice(onKept: (String) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val told by rememberUpdatedState(onKept)
    return {
        PhoneFiles.choosePicture { data ->
            scope.launch {
                withContext(slowWork) { data?.let(::keepPicture) }?.let { told(it) }
                withContext(slowWork) { picturesInUse().let { used -> PhoneFiles.names(backdrops).filter { it !in used }.forEach { PhoneFiles.delete("$backdrops/$it") } } }
            }
        }
    }
}

/** A small, softened copy, the right way up. Kept by its name alone: the folder's own path changes with every update of the app. */
private fun keepPicture(data: NSData): String? {
    val read = UIImage.imageWithData(data) ?: return null
    val (width, height) = read.size.useContents { width to height }
    if (width <= 0 || height <= 0) return null
    val scale = BACKDROP_PX / max(width, height)
    val wide = max(1.0, width * scale); val tall = max(1.0, height * scale)
    val small = UIGraphicsImageRenderer(CGSizeMake(wide, tall), UIGraphicsImageRendererFormat().apply { this.scale = 1.0 }).PNGDataWithActions { read.drawInRect(CGRectMake(0.0, 0.0, wide, tall)) }
    val name = "${NSUUID().UUIDString}.png"
    return name.takeIf { PhoneFiles.write("$backdrops/$name", small.asBytes()) }
}

internal suspend fun storedPicture(path: String): ImageBitmap? = withContext(slowWork) { PhoneFiles.read("$backdrops/$path")?.let { runCatching { Image.makeFromEncoded(it).toComposeImageBitmap() }.getOrNull() } }

/** Opens the Files picker for a text; [onRead] gets its name and words, or null when it could not be read or is larger than [most] bytes. */
@Composable
internal fun textFileChoice(most: Int, onRead: (String, String?) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val told by rememberUpdatedState(onRead)
    return { PhoneFiles.choose(listOf(UTTypeText, UTTypeData)) { url -> scope.launch { told(url.lastPathComponent.orEmpty(), withContext(slowWork) { PhoneFiles.read(url.path.orEmpty())?.takeIf { it.size <= most }?.decodeToString() }) } } }
}

/** Asks where to save a text, by name and words. */
@Composable
internal fun textFileSaver(onDone: (Boolean) -> Unit): (String, String) -> Unit {
    val told by rememberUpdatedState(onDone)
    return { name, text ->
        val path = NSTemporaryDirectory() + name
        if (PhoneFiles.write(path, text.encodeToByteArray())) PhoneFiles.save(path) { told(true) } else told(false)
    }
}
