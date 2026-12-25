package com.music.bitchord.desktop.workspace

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Rule
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Tune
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
    RESOLVE("Brio Resolve", "Find the right recording.", Icons.Rounded.TravelExplore),
    REFERENCE("Brio Reference", "Hear and shape every detail.", Icons.Rounded.GraphicEq);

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
    WorkspacePlace(DesktopDestination.METADATA_DUPLICATES, Icons.Rounded.ContentCopy),
    WorkspacePlace(DesktopDestination.METADATA_ORGANISE, Icons.Rounded.DriveFileMove),
    WorkspacePlace(DesktopDestination.METADATA_DRIVES, Icons.Rounded.Usb),
    WorkspacePlace(DesktopDestination.METADATA_HISTORY, Icons.Rounded.History),
    WorkspacePlace(DesktopDestination.RESOLVE, Icons.Rounded.Link),
    WorkspacePlace(DesktopDestination.RESOLVE_MATCHES, Icons.Rounded.Rule),
    WorkspacePlace(DesktopDestination.RESOLVE_IDENTIFY, Icons.Rounded.Fingerprint),
    WorkspacePlace(DesktopDestination.RESOLVE_DOWNLOADS, Icons.Rounded.Download),
    WorkspacePlace(DesktopDestination.RESOLVE_HISTORY, Icons.Rounded.History),
    WorkspacePlace(DesktopDestination.REFERENCE, Icons.Rounded.Cable),
    WorkspacePlace(DesktopDestination.REFERENCE_SOUND, Icons.Rounded.Tune),
    WorkspacePlace(DesktopDestination.REFERENCE_EQUALIZER, Icons.Rounded.Equalizer),
    WorkspacePlace(DesktopDestination.REFERENCE_OUTPUT, Icons.Rounded.Speaker),
    WorkspacePlace(DesktopDestination.REFERENCE_ANALYSIS, Icons.Rounded.MonitorHeart),
    WorkspacePlace(DesktopDestination.REFERENCE_DEVICE, Icons.Rounded.Memory),
)

/** Which workspace is open, and which one Brio starts in. */
@Stable
internal class Workspaces(private val store: DesktopPersistence, studioLook: Boolean) {
    /** Every workspace, in the listener's own order. One this copy has not met before goes last. */
    var order by mutableStateOf(store.string(KEY_ORDER).split(',').mapNotNull(::named).let { (it + BrioWorkspace.entries).distinct() })
        private set

    /** Left out of the list under the logo. Never Brio itself, whatever was saved. */
    var hidden by mutableStateOf(store.string(KEY_HIDDEN).split(',').mapNotNull(::named).toSet() - BrioWorkspace.BRIO)
        private set

    val shown: List<BrioWorkspace> get() = order.filterNot { it in hidden }

    /** Null starts where Brio was last closed. */
    var startsIn by mutableStateOf(visible(store.string(KEY_START)))
        private set

    // Someone already on a Studio look has been seeing that wordmark, and goes on doing so.
    var current by mutableStateOf(startsIn ?: visible(store.string(KEY_LAST)) ?: listener(studioLook))
        private set

    /** Where a song's album or a search opens when it is asked for from a workspace without such pages. */
    var listening by mutableStateOf(current.takeIf { it.listens } ?: listener(studioLook))
        private set

    private fun visible(key: String) = named(key)?.takeIf { it !in hidden }

    private fun listener(studioLook: Boolean) = if (studioLook && BrioWorkspace.STUDIO !in hidden) BrioWorkspace.STUDIO else BrioWorkspace.BRIO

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

    fun arrange(wanted: List<BrioWorkspace>) {
        order = (wanted + order).distinct()
        store.saveString(KEY_ORDER, order.joinToString(",") { it.key })
    }

    /** Whoever hides the one that is open goes to Brio as well; this only keeps the list. */
    fun show(one: BrioWorkspace, on: Boolean) {
        if (one == BrioWorkspace.BRIO) return
        hidden = if (on) hidden - one else hidden + one
        store.saveString(KEY_HIDDEN, hidden.joinToString(",") { it.key })
        if (startsIn in hidden) startIn(null)
        if (listening in hidden) listening = BrioWorkspace.BRIO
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
        const val KEY_ORDER = "workspace_order"
        const val KEY_HIDDEN = "workspace_hidden"
        fun named(key: String): BrioWorkspace? = BrioWorkspace.entries.firstOrNull { it.key == key }
    }
}
