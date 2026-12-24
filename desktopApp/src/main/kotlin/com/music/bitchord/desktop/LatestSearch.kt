package com.music.bitchord.desktop

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** One search at a time, and always the newest: asking for another cancels the one still loading. */
internal class LatestSearch {
    private var job: Job? = null
    private var asked: Any? = null

    /** False while exactly [what] is already on its way, as when Enter is held down. */
    fun wants(what: Any): Boolean = job?.isActive != true || asked != what

    fun stop() { job?.cancel(); asked = null }

    fun run(scope: CoroutineScope, what: Any, search: suspend CoroutineScope.() -> Unit) {
        job?.cancel()
        asked = what
        job = scope.launch(block = search)
    }
}
