@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package com.music.bitchord.looks

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UniformTypeIdentifiers.UTType
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.posix.memcpy

/** Brio's own files, and Apple's pickers, which show the app what was chosen and nothing beside it. */
object PhoneFiles {
    private val files = NSFileManager.defaultManager

    /** A folder of Brio's own that no other app sees, made if it is not there. */
    fun folder(name: String): String = "${NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).first()}/$name".also { files.createDirectoryAtPath(it, true, null, null) }
    fun names(folder: String): List<String> = files.contentsOfDirectoryAtPath(folder, null).orEmpty().filterIsInstance<String>()
    fun read(path: String): ByteArray? = NSData.dataWithContentsOfFile(path)?.asBytes()
    /** The whole file or none of it. */
    fun write(path: String, bytes: ByteArray): Boolean = bytes.data().writeToFile(path, atomically = true)
    fun delete(path: String) { files.removeItemAtPath(path, null) }
    fun bytes(data: NSData): ByteArray = data.asBytes()
    fun data(bytes: ByteArray): NSData = bytes.data()

    // A picker does not hold on to who it answers.
    private var answered: NSObject? = null

    /** The page on top, which is the one that may show another. */
    fun top(): UIViewController? {
        var page = UIApplication.sharedApplication.windows.filterIsInstance<UIWindow>().firstOrNull { it.isKeyWindow() }?.rootViewController
        while (true) page = page?.presentedViewController ?: return page
    }

    /** One file as a copy of Brio's own. */
    fun choose(kinds: List<UTType>, onChosen: (NSURL) -> Unit) = show(UIDocumentPickerViewController(forOpeningContentTypes = kinds, asCopy = true)) { it.firstOrNull()?.let(onChosen) }

    /** Several files where they lie; each has to be asked for before it is read. */
    fun chooseMany(kinds: List<UTType>, onChosen: (List<NSURL>) -> Unit) = show(UIDocumentPickerViewController(forOpeningContentTypes = kinds, asCopy = false).apply { allowsMultipleSelection = true }, onChosen)

    /** Asks where a copy of the file at [path] should go. */
    fun save(path: String, onDone: () -> Unit) = show(UIDocumentPickerViewController(forExportingURLs = listOf(NSURL.fileURLWithPath(path)), asCopy = true)) { if (it.isNotEmpty()) onDone() }

    private fun show(picker: UIDocumentPickerViewController, onChosen: (List<NSURL>) -> Unit) {
        val answer = object : NSObject(), UIDocumentPickerDelegateProtocol {
            override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) { answered = null; onChosen(didPickDocumentsAtURLs.filterIsInstance<NSURL>()) }
            override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) { answered = null }
        }
        answered = answer
        picker.delegate = answer
        top()?.presentViewController(picker, animated = true, completion = null)
    }

    /** One picture out of the photo library, which Brio itself never sees. Null when it cannot be read. */
    fun choosePicture(onChosen: (NSData?) -> Unit) {
        val picker = PHPickerViewController(PHPickerConfiguration().apply { selectionLimit = 1; filter = PHPickerFilter.imagesFilter })
        val answer = object : NSObject(), PHPickerViewControllerDelegateProtocol {
            override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
                answered = null
                picker.dismissViewControllerAnimated(true, null)
                val chosen = didFinishPicking.firstOrNull() as? PHPickerResult ?: return
                chosen.itemProvider.loadDataRepresentationForTypeIdentifier("public.image") { data, _ -> dispatch_async(dispatch_get_main_queue()) { onChosen(data) } }
            }
        }
        answered = answer
        picker.delegate = answer
        top()?.presentViewController(picker, animated = true, completion = null)
    }
}

internal fun NSData.asBytes(): ByteArray = ByteArray(length.toInt()).also { out -> if (out.isNotEmpty()) out.usePinned { memcpy(it.addressOf(0), bytes, length) } }
internal fun ByteArray.data(): NSData = if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }
