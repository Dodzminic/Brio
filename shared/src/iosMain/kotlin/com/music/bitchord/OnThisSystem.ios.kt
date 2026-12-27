package com.music.bitchord

import platform.Foundation.NSRecursiveLock
import platform.QuartzCore.CACurrentMediaTime

/** The clock of the display link that times Compose's frames. */
actual fun nanoTime(): Long = (CACurrentMediaTime() * 1e9).toLong()

private val one = NSRecursiveLock()

/** One lock for all: what is guarded are look-ups in small maps, never work. */
actual fun <T> locked(lock: Any, block: () -> T): T {
    one.lock()
    try { return block() } finally { one.unlock() }
}
