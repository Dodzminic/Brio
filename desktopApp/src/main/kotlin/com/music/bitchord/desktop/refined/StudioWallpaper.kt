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

    /** The wallpaper as it was when following was turned off, and the current one until there is such a copy. */
    fun kept(folder: Path = home()): StudioInput? {
        val kept = folder.resolve(KEPT)
        return file(kept)?.let { StudioInput.File(it.toString(), stamp(it)) } ?: current()
    }

    /** Copies the current picture aside, for a look that no longer follows it. */
    fun keep(from: StudioInput? = current(), folder: Path = home()) {
        val source = (from as? StudioInput.File)?.path?.let(Path::of) ?: return
        runCatching {
            Files.createDirectories(folder)
            val part = Files.createTempFile(folder, "wallpaper", ".part")
            Files.copy(source, part, StandardCopyOption.REPLACE_EXISTING)
            Files.move(part, folder.resolve(KEPT), StandardCopyOption.REPLACE_EXISTING)
        }.onFailure { DesktopTrackLog.log("studio: wallpaper not kept: ${it.javaClass.simpleName}") }
    }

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

    private const val KEPT = "wallpaper"
    private const val MAX_PATH = 1024
    private const val GET_DESK_WALLPAPER = 0x0073
}
