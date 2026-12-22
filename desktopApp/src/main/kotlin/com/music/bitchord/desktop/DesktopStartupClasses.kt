package com.music.bitchord.desktop

import java.util.concurrent.atomic.AtomicInteger

/**
 * Loads the classes a start needs on two spare cores while the start itself goes on.
 *
 * Reading some nine thousand classes one after the other is most of the wait for the window:
 * 3.1 s without this and 2.6 s with it on a six-core laptop. Classes are only loaded, never
 * initialized, so nothing of Brio runs earlier than it would have. `tools/perf/startup-classes.sh`
 * writes the list; a name that is no longer there is skipped, one that is missing loads as usual.
 */
internal object DesktopStartupClasses {
    const val LIST = "/startup-classes.txt"

    /** The helpers must not take the cores the start itself needs. */
    private const val CORES_NEEDED = 4
    private const val HELPERS = 2

    fun loadAhead(cores: Int = Runtime.getRuntime().availableProcessors()): List<Thread> {
        if (cores < CORES_NEEDED) return emptyList()
        val names by lazy { names() }
        val next = AtomicInteger()
        return List(HELPERS) {
            Thread({
                val loader = javaClass.classLoader
                while (true) {
                    val name = names.getOrNull(next.getAndIncrement()) ?: break
                    try {
                        Class.forName(name, false, loader)
                    } catch (_: ClassNotFoundException) {
                    } catch (_: LinkageError) {
                        // Whoever really needs it gets to report it.
                    }
                }
            }, "startup-classes-$it").apply { isDaemon = true; start() }
        }
    }

    internal fun names(): List<String> =
        javaClass.getResourceAsStream(LIST)?.bufferedReader()?.useLines { it.toList() }.orEmpty()
}
