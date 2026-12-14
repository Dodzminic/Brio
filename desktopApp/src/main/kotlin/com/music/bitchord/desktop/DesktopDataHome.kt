package com.music.bitchord.desktop

import java.util.prefs.Preferences

/**
 * ReChord's own storage names. Up to 1.21.37 ReChord kept its settings, stats, caches and log under
 * BitChord's names, so the two apps read and wrote each other's data; now they are fully apart.
 */
internal object DesktopDataHome {
    /** Folder name under the cache, state and data roots. */
    const val FOLDER = "rechord"
    const val PREFS_NODE = "com.music.rechord.desktop"
    const val STATS_NODE = "$PREFS_NODE.stats"

    private const val LEGACY_PREFS_NODE = "com.music.bitchord.desktop"
    private const val LEGACY_STATS_NODE = "$LEGACY_PREFS_NODE.stats"
    private const val MIGRATED_KEY = "migrated_from_shared_storage"

    /**
     * Copies, never moves, the settings and stats ReChord kept in BitChord's nodes, once, without
     * overwriting a value ReChord already has, so a ReChord user keeps their sign-in and BitChord
     * keeps its own copy.
     */
    fun migrateLegacyPreferences(root: Preferences = Preferences.userRoot()) {
        runCatching {
            val target = root.node(PREFS_NODE)
            if (target.getBoolean(MIGRATED_KEY, false)) return
            copy(root, LEGACY_PREFS_NODE, target)
            copy(root, LEGACY_STATS_NODE, root.node(STATS_NODE))
            target.putBoolean(MIGRATED_KEY, true)
            target.flush()
        }.onFailure { DesktopTrackLog.log("data: settings copy from shared storage failed: ${it.message}") }
    }

    private fun copy(root: Preferences, from: String, to: Preferences) {
        if (root.nodeExists(from)) copyNode(root.node(from), to)
    }

    private fun copyNode(from: Preferences, to: Preferences) {
        // Long values are split into "name.0", "name.1"…; a value is copied or skipped whole, never mixed.
        val existing = to.keys().mapTo(HashSet(), ::valueName)
        for (key in from.keys()) if (valueName(key) !in existing) from.get(key, null)?.let { to.put(key, it) }
        for (child in from.childrenNames()) copyNode(from.node(child), to.node(child))
    }

    private fun valueName(key: String): String =
        key.substringAfterLast('.', "").takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
            ?.let { key.substringBeforeLast('.') } ?: key
}
