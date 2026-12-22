package com.music.bitchord.desktop

import com.sun.jna.Function
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.WString
import com.sun.jna.platform.win32.Guid
import com.sun.jna.platform.win32.Ole32
import com.sun.jna.platform.win32.WTypes
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.PointerByReference
import java.awt.Window
import java.nio.file.Files
import java.nio.file.Path
import kotlin.concurrent.thread
import kotlinx.coroutines.CompletableDeferred

/** Asks for folders with Windows' own folder window; Swing's stands in on other systems. */
internal object DesktopFolderPicker {

    /** One picture, or null when the window was closed. Never blocks the caller's thread. */
    suspend fun picture(title: String): Path? = ask(title, null, many = false, pictures = true).firstOrNull()

    /** The folders chosen, or none when it was closed. Never blocks the caller's thread. */
    suspend fun pick(title: String, start: Path? = null, many: Boolean = false): List<Path> = ask(title, start, many, pictures = false)

    private suspend fun ask(title: String, start: Path?, many: Boolean, pictures: Boolean): List<Path> {
        val answer = CompletableDeferred<List<Path>>()
        val owner = Window.getWindows().let { all -> all.firstOrNull { it.isActive } ?: all.firstOrNull { it.isShowing } }
        // A thread of its own: the window runs its own message loop and wants its own COM apartment.
        thread(name = "folder-picker", isDaemon = true) {
            answer.complete(
                runCatching {
                    if (DesktopPlatform.isWindows) windows(title, start, many, owner, pictures) else swing(title, start, owner, pictures)
                }.onFailure { DesktopTrackLog.log("folder picker failed: ${it.message}") }.getOrDefault(emptyList()),
            )
        }
        return answer.await()
    }

    private fun swing(title: String, start: Path?, owner: Window?, pictures: Boolean): List<Path> {
        var chosen = emptyList<Path>()
        javax.swing.SwingUtilities.invokeAndWait {
            val chooser = javax.swing.JFileChooser(start?.toFile() ?: java.io.File(System.getProperty("user.home")))
            if (pictures) chooser.fileFilter = javax.swing.filechooser.FileNameExtensionFilter("Pictures", *PICTURES)
            else chooser.fileSelectionMode = javax.swing.JFileChooser.DIRECTORIES_ONLY
            chooser.dialogTitle = title
            if (chooser.showOpenDialog(owner) == javax.swing.JFileChooser.APPROVE_OPTION) chosen = listOfNotNull(chooser.selectedFile?.toPath())
        }
        return chosen
    }

    private fun windows(title: String, start: Path?, many: Boolean, owner: Window?, pictures: Boolean): List<Path> = withDialog(title, start, many, pictures) { dialog ->
        val handle = owner?.let { runCatching { Native.getWindowPointer(it) }.getOrNull() }
        // Closing the window answers with a failure code; that is "nothing chosen", not an error.
        if (dialog.call(SHOW, handle) != 0) return@withDialog emptyList()
        val items = PointerByReference()
        check(dialog.call(GET_RESULTS, items) == 0) { "no results" }
        val list = items.value
        try {
            val count = IntByReference()
            list.call(ARRAY_COUNT, count)
            (0 until count.value).mapNotNull { index ->
                val item = PointerByReference()
                if (list.call(ARRAY_ITEM, index, item) != 0) return@mapNotNull null
                try { item.value.path() } finally { item.value.call(RELEASE) }
            }
        } finally {
            list.call(RELEASE)
        }
    }

    /** Runs [use] on a folder window that is set up but not yet shown. */
    internal fun <T> withDialog(title: String, start: Path?, many: Boolean, pictures: Boolean = false, use: (Pointer) -> T): T {
        val ole = Ole32.INSTANCE
        val entered = ole.CoInitializeEx(null, Ole32.COINIT_APARTMENTTHREADED).toInt() >= 0
        try {
            val made = PointerByReference()
            val result = ole.CoCreateInstance(CLASS, null, WTypes.CLSCTX_INPROC_SERVER, INTERFACE, made).toInt()
            check(result == 0) { "CoCreateInstance 0x${Integer.toHexString(result)}" }
            val dialog = made.value
            try {
                val options = IntByReference()
                dialog.call(GET_OPTIONS, options)
                dialog.call(SET_OPTIONS, options.value or (if (pictures) MUST_EXIST else PICK_FOLDERS) or REAL_FILES_ONLY or if (many) MANY else 0)
                dialog.call(SET_TITLE, WString(title))
                if (pictures) {
                    // One COMDLG_FILTERSPEC: a name and its patterns, as two pointers.
                    val name = WideText("Pictures")
                    val patterns = WideText(PICTURES.joinToString(";") { "*.$it" })
                    val filter = Memory(2L * Native.POINTER_SIZE)
                    filter.setPointer(0, name)
                    filter.setPointer(Native.POINTER_SIZE.toLong(), patterns)
                    dialog.call(SET_FILE_TYPES, 1, filter)
                }
                if (start != null && Files.isDirectory(start)) {
                    val item = PointerByReference()
                    val found = NativeLibrary.getInstance("shell32").getFunction("SHCreateItemFromParsingName")
                        .invokeInt(arrayOf(WString(start.toAbsolutePath().toString()), null, SHELL_ITEM, item))
                    if (found == 0) {
                        dialog.call(SET_FOLDER, item.value)
                        item.value.call(RELEASE)
                    }
                }
                return use(dialog)
            } finally {
                dialog.call(RELEASE)
            }
        } finally {
            if (entered) ole.CoUninitialize()
        }
    }

    private class WideText(text: String) : Memory((text.length + 1) * Native.WCHAR_SIZE.toLong()) {
        init { setWideString(0, text) }
    }

    /** What a background can be made from. */
    private val PICTURES = arrayOf("jpg", "jpeg", "png", "webp", "bmp", "gif")

    /** The options a window was given, for the test. */
    internal fun options(dialog: Pointer): Int = IntByReference().also { dialog.call(GET_OPTIONS, it) }.value

    private fun Pointer.path(): Path? {
        val text = PointerByReference()
        if (call(ITEM_NAME, FILE_PATH, text) != 0) return null
        return try { Path.of(text.value.getWideString(0)) } finally { Ole32.INSTANCE.CoTaskMemFree(text.value) }
    }

    /** Calls the method in slot [slot] of a COM object's table. */
    private fun Pointer.call(slot: Int, vararg arguments: Any?): Int =
        Function.getFunction(getPointer(0).getPointer(slot.toLong() * Native.POINTER_SIZE)).invokeInt(arrayOf(this, *arguments))

    private val CLASS = Guid.CLSID("{DC1C5A9C-E88A-4DDE-A5A1-60F82A20AEF7}")
    private val INTERFACE = Guid.IID("{D57C7288-D4AD-4768-BE02-9D969532D960}")
    private val SHELL_ITEM = Guid.GUID.ByReference(Guid.GUID("{43826D1E-E718-42EE-BC55-A1E261C37BFE}"))

    // Slots in IFileOpenDialog, IShellItemArray and IShellItem, counted from IUnknown's three.
    private const val RELEASE = 2
    private const val SHOW = 3
    private const val SET_FILE_TYPES = 4
    private const val SET_OPTIONS = 9
    private const val GET_OPTIONS = 10
    private const val SET_FOLDER = 12
    private const val SET_TITLE = 17
    private const val GET_RESULTS = 27
    private const val ARRAY_COUNT = 7
    private const val ARRAY_ITEM = 8
    private const val ITEM_NAME = 5

    internal const val PICK_FOLDERS = 0x20
    private const val REAL_FILES_ONLY = 0x40
    private const val MANY = 0x200
    private const val MUST_EXIST = 0x1000
    private const val FILE_PATH = 0x80058000.toInt()
}
