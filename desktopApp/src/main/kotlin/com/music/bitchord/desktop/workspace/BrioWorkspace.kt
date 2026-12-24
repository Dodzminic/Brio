package com.music.bitchord.desktop.workspace

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Rule
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import com.music.bitchord.desktop.DesktopDestination
import com.music.bitchord.desktop.DesktopPersistence
import com.music.bitchord.desktop.DesktopStrings

/**
 * The parts of Brio, chosen from its logo. They are different ways round one app: the player, the
 * queue, the library, downloads and settings are the same ones in all of them.
 */
internal enum class BrioWorkspace(private val title: String, private val about: String, val icon: ImageVector) {
    BRIO("Brio", "Listen and discover.", Icons.Rounded.Headphones),
    STUDIO("Brio Studio", "Personalize your experience.", Icons.Rounded.Palette),
    METADATA("Brio Metadata", "Manage music and artwork.", Icons.Rounded.Sell),
    RESOLVE("Brio Resolve", "Find the right recording.", Icons.Rounded.TravelExplore);

    val key get() = name.lowercase()
    val label: String get() = DesktopStrings["ws_$key", title]
    val detail: String get() = DesktopStrings["ws_${key}_detail", about]

    /** Shows the listening pages: Home, Library, albums and the rest. The others have only their own. */
    val listens get() = this == BRIO || this == STUDIO

    /** The pages of a workspace that has its own; empty for the two that listen. */
    val places: List<WorkspacePlace> get() = PLACES.filter { it.destination.workspace == this }

    val first: DesktopDestination get() = places.firstOrNull()?.destination ?: DesktopDestination.LISTEN_NOW
}

/** One page of a workspace, as its sidebar lists it. */
internal class WorkspacePlace(val destination: DesktopDestination, val icon: ImageVector) {
    val label: String get() = DesktopStrings["ws_page_${destination.id}", destination.label]
}

private val PLACES = listOf(
    WorkspacePlace(DesktopDestination.METADATA, Icons.Rounded.Dashboard),
    WorkspacePlace(DesktopDestination.METADATA_SONGS, Icons.Rounded.MusicNote),
    WorkspacePlace(DesktopDestination.METADATA_ALBUMS, Icons.Rounded.Album),
    WorkspacePlace(DesktopDestination.METADATA_FOLDERS, Icons.Rounded.Folder),
    WorkspacePlace(DesktopDestination.METADATA_DRIVES, Icons.Rounded.Usb),
    WorkspacePlace(DesktopDestination.METADATA_HISTORY, Icons.Rounded.History),
    WorkspacePlace(DesktopDestination.RESOLVE, Icons.Rounded.Link),
    WorkspacePlace(DesktopDestination.RESOLVE_MATCHES, Icons.Rounded.Rule),
    WorkspacePlace(DesktopDestination.RESOLVE_DOWNLOADS, Icons.Rounded.Download),
    WorkspacePlace(DesktopDestination.RESOLVE_HISTORY, Icons.Rounded.History),
)

/** Which workspace is open, and which one Brio starts in. */
@Stable
internal class Workspaces(private val store: DesktopPersistence, studioLook: Boolean) {
    /** Null starts where Brio was last closed. */
    var startsIn by mutableStateOf(named(store.string(KEY_START)))
        private set

    // Someone already on a Studio look has been seeing that wordmark, and goes on doing so.
    var current by mutableStateOf(startsIn ?: named(store.string(KEY_LAST)) ?: if (studioLook) BrioWorkspace.STUDIO else BrioWorkspace.BRIO)
        private set

    /** Where a song's album or a search opens when it is asked for from a workspace without such pages. */
    var listening by mutableStateOf(current.takeIf { it.listens } ?: if (studioLook) BrioWorkspace.STUDIO else BrioWorkspace.BRIO)
        private set

    fun open(next: BrioWorkspace) {
        if (next == current) return
        current = next
        if (next.listens) listening = next
        store.saveString(KEY_LAST, next.key)
    }

    fun startIn(choice: BrioWorkspace?) {
        startsIn = choice
        store.saveString(KEY_START, choice?.key.orEmpty())
    }

    /** The workspace a page belongs in: its own, or the listening one for everything that is Brio's. */
    fun homeOf(destination: DesktopDestination, listeningPage: Boolean): BrioWorkspace = when {
        !listeningPage && destination.workspace != null -> destination.workspace
        current.listens -> current
        else -> listening
    }

    companion object {
        const val KEY_LAST = "workspace_last"
        const val KEY_START = "workspace_start"
        fun named(key: String): BrioWorkspace? = BrioWorkspace.entries.firstOrNull { it.key == key }
    }
}
