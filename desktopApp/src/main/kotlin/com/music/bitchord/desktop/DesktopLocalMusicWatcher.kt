package com.music.bitchord.desktop

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.nio.file.FileSystems
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.StandardWatchEventKinds
import java.nio.file.WatchService
import java.nio.file.attribute.BasicFileAttributes
import java.util.concurrent.TimeUnit

/**
 * Watches the local-music folders and says when something in them changed.
 *
 * Android leans on MediaStore, which tells the app when the device's audio collection changes. A
 * desktop has no such index, so this registers the folders with a [WatchService] and reports edits
 * itself — otherwise a track dropped into the folder only ever appears on the next launch.
 *
 * Changes are coalesced: unpacking an album fires one event per file, and re-scanning the library
 * for each of them would walk the tree dozens of times for one copy.
 */
internal object DesktopLocalMusicWatcher {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _changes = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /** Emits once, quietly, after a burst of edits has settled. */
    val changes: SharedFlow<Unit> = _changes

    private var job: Job? = null

    /** How long the folders have to be quiet before a change is reported. */
    private const val SETTLE_MS = 1_500L

    /** The least time between two reports while downloads are arriving. */
    private const val WHILE_DOWNLOADING_MS = 60_000L

    /** How often a folder that is not there is looked for again, for a drive plugged back in. */
    private const val PRESENCE_MS = 5_000L

    /** (Re)starts watching whatever [DesktopLocalMusic.roots] currently names. */
    @Synchronized
    fun restart() {
        job?.cancel()
        job = scope.launch { watch() }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    private suspend fun watch() {
        val service = runCatching { FileSystems.getDefault().newWatchService() }.getOrNull() ?: return
        try {
            val roots = DesktopLocalMusic.roots()
            val presentAtStart = roots.map { Files.exists(it) }
            roots.filter(Files::isDirectory).forEach { register(it, service) }

            var pendingSince = 0L
            var reportedAt = 0L
            var lookedAt = System.currentTimeMillis()
            while (currentScopeActive()) {
                // Polled rather than blocked on, so cancellation is noticed and a settled burst can
                // be reported without waiting for the next edit to arrive.
                val key = service.poll(250, TimeUnit.MILLISECONDS)
                if (key != null) {
                    val folder = key.watchable() as? Path
                    val interesting = key.pollEvents().any { it.kind() == StandardWatchEventKinds.OVERFLOW || matters(it, folder) }
                    key.reset()
                    if (interesting) pendingSince = System.currentTimeMillis()
                }
                val now = System.currentTimeMillis()
                // Songs arriving one after another are read in together, not each with a scan of its own.
                val downloading = DesktopDownloadQueue.active.value.values.any { it.isUnderWay }
                if (pendingSince > 0L && now - pendingSince >= SETTLE_MS && (!downloading || now - reportedAt >= WHILE_DOWNLOADING_MS)) {
                    reportedAt = now
                    pendingSince = 0L
                    _changes.tryEmit(Unit)
                }
                if (now - lookedAt >= PRESENCE_MS) {
                    lookedAt = now
                    if (roots.map { Files.exists(it) } != presentAtStart) {
                        // A drive came or went: read it again, and watch what is there now.
                        _changes.tryEmit(Unit)
                        restart()
                        return
                    }
                }
            }
        } finally {
            runCatching { service.close() }
        }
    }

    private suspend fun currentScopeActive(): Boolean {
        // A cheap suspension point, so the loop is cancellable between polls.
        delay(1)
        return kotlin.coroutines.coroutineContext[Job]?.isActive != false
    }

    /** An audio file, or a folder arriving or leaving with whatever is in it. */
    private fun matters(event: java.nio.file.WatchEvent<*>, folder: Path?): Boolean {
        val changed = event.context() as? Path ?: return false
        val name = changed.fileName?.toString().orEmpty()
        val extension = name.substringAfterLast('.', "").lowercase()
        if (extension == "cue" || extension in DesktopLocalMusic.supportedExtensions) return true
        return when (event.kind()) {
            StandardWatchEventKinds.ENTRY_CREATE -> folder != null && Files.isDirectory(folder.resolve(changed))
            // What it was can no longer be asked; a name without an ending is most likely a folder.
            StandardWatchEventKinds.ENTRY_DELETE -> '.' !in name
            else -> false
        }
    }

    private val EVENTS = arrayOf<java.nio.file.WatchEvent.Kind<*>>(
        StandardWatchEventKinds.ENTRY_CREATE,
        StandardWatchEventKinds.ENTRY_DELETE,
        StandardWatchEventKinds.ENTRY_MODIFY,
    )

    /**
     * Watches [root] and everything under it. Windows does that with one handle, however deep and
     * including folders made later; elsewhere every folder is registered on its own.
     */
    internal fun register(root: Path, service: WatchService) {
        if (DesktopPlatform.isWindows &&
            runCatching { root.register(service, EVENTS, com.sun.nio.file.ExtendedWatchEventModifier.FILE_TREE) }.isSuccess
        ) return
        runCatching {
            Files.walkFileTree(
                root,
                emptySet(),
                DesktopLocalMusic.MAX_DEPTH,
                object : SimpleFileVisitor<Path>() {
                    override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
                        runCatching { dir.register(service, *EVENTS) }
                        return FileVisitResult.CONTINUE
                    }

                    override fun visitFileFailed(file: Path, exc: java.io.IOException) = FileVisitResult.CONTINUE
                },
            )
        }
    }
}
