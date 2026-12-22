package com.music.bitchord.desktop.refined

import com.music.bitchord.desktop.DesktopDataHome
import com.music.bitchord.desktop.DesktopPlatform
import com.music.bitchord.desktop.DesktopTrackLog
import com.sun.jna.Memory
import com.sun.jna.NativeLibrary
import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.WinReg
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/**
 * The picture behind Windows' desktop, by asking Windows which file it is. The screen itself, with
 * whatever is open on it, is never looked at.
 */
internal object StudioWallpaper {

    /** The wallpaper now: its file, the plain colour standing in for one, or null when neither is known. */
    fun current(): StudioInput? {
        if (!DesktopPlatform.isWindows) return null
        return (file(named()) ?: file(copy()))?.let { StudioInput.File(it.toString(), stamp(it)) } ?: plain()?.let { StudioInput.Solid(it) }
    }

    /** What [keep] left as [kept]; the wallpaper there is now when that is gone. */
    fun kept(kept: String): StudioInput? {
        if (kept.startsWith("#")) kept.drop(1).toLongOrNull(16)?.let { return StudioInput.Solid(it.toInt()) }
        val path = kept.takeIf(String::isNotBlank)?.let { runCatching { Path.of(it) }.getOrNull() }
        return file(path)?.let { StudioInput.File(it.toString(), stamp(it)) } ?: current()
    }

    /** Sets the current wallpaper aside for a look that no longer follows it, and says where. Each has a copy of its own. */
    fun keep(from: StudioInput? = current(), folder: Path = home()): String = when (from) {
        is StudioInput.Solid -> "#%08X".format(from.color)
        is StudioInput.File -> runCatching {
            Files.createDirectories(folder)
            val to = Files.createTempFile(folder, "wallpaper", ".kept")
            Files.copy(Path.of(from.path), to, StandardCopyOption.REPLACE_EXISTING)
            to.toString()
        }.onFailure { DesktopTrackLog.log("studio: wallpaper not kept: ${it.javaClass.simpleName}") }.getOrDefault("")
        else -> ""
    }

    /** Deletes the copies no look uses any more. */
    fun tidy(used: Set<String>, folder: Path = home()) {
        runCatching {
            if (!Files.isDirectory(folder)) return
            val left = Files.list(folder).use { all -> all.filter { it.fileName.toString().let { name -> name.startsWith("wallpaper") && name.endsWith(".kept") } && it.toString() !in used }.toList() }
            left.forEach(Files::deleteIfExists)
        }
    }

    /** Windows' own copy of the wallpaper, a plain JPEG, for an original in a format only Windows reads. */
    fun plainCopy(): StudioInput? = file(copy())?.let { StudioInput.File(it.toString(), stamp(it)) }

    fun stamp(path: Path): Long = runCatching { Files.getLastModifiedTime(path).toMillis() xor Files.size(path) }.getOrDefault(0L)

    private fun file(path: Path?): Path? = path?.takeIf { runCatching { Files.isRegularFile(it) && Files.size(it) > 0 }.getOrDefault(false) }

    private fun named(): Path? = runCatching {
        val text = Memory(MAX_PATH * 2L).apply { clear() }
        val answered = NativeLibrary.getInstance("user32").getFunction("SystemParametersInfoW").invokeInt(arrayOf(GET_DESK_WALLPAPER, MAX_PATH, text, 0))
        text.getWideString(0).takeIf { answered != 0 && it.isNotBlank() }?.let(Path::of)
    }.getOrNull()

    /** The copy Windows keeps when the original is gone or on a drive that is not there. */
    private fun copy(): Path? = if (named() == null) null else System.getenv("APPDATA")?.let { Path.of(it, "Microsoft", "Windows", "Themes", "TranscodedWallpaper") }

    private fun plain(): Int? = runCatching {
        val (r, g, b) = Advapi32Util.registryGetStringValue(WinReg.HKEY_CURRENT_USER, "Control Panel\\Colors", "Background").trim().split(' ').map { it.toInt().coerceIn(0, 255) }
        (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }.getOrNull()

    private fun home(): Path = Path.of(System.getenv("XDG_DATA_HOME")?.takeIf(String::isNotBlank) ?: "${System.getProperty("user.home")}/.local/share", DesktopDataHome.FOLDER, "studio")

    private const val MAX_PATH = 1024
    private const val GET_DESK_WALLPAPER = 0x0073
}
