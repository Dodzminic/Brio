package com.music.bitchord

/** Brio's shared code asks each system for its clock. */
fun nanoTime(): Long = System.nanoTime()
fun <T> locked(on: Any, work: () -> T): T = synchronized(on, work)
