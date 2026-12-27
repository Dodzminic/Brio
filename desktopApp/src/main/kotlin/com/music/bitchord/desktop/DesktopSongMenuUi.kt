package com.music.bitchord.desktop

import kotlinx.coroutines.launch
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.ui.draw.shadow
import com.music.bitchord.desktop.refined.MetadataStudioHost
import com.music.bitchord.desktop.refined.settle
import com.music.bitchord.desktop.refined.BrioMotion
import com.music.bitchord.desktop.refined.LocalBrioTokens
import com.music.bitchord.desktop.refined.brioSurface
import com.music.bitchord.desktop.refined.refinedLook
import com.music.bitchord.ui.components.brioVerticalScroll
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import com.music.bitchord.ui.components.LocalReduceMotion
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbDownOffAlt
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.LyricsProviderState
import com.music.bitchord.ui.icons.BitChordIcons
import java.util.Locale

/** The verbs the song menu needs that the player does not otherwise know about. */
internal data class DesktopSongActions(
    val signedIn: Boolean,
    val disliked: Boolean,
    val downloaded: Boolean,
    val downloadInProgress: Boolean,
    val sleepTimerMinutes: Int?,
    val sleepAfterTrack: Boolean,
    val onToggleDislike: (Song) -> Unit,
    val onAddToPlaylist: (Song) -> Unit,
    val onDownload: (Song) -> Unit,
    val onRemoveDownload: (Song) -> Unit,
    val onStartRadio: (Song) -> Unit,
    val onPlayNext: (Song) -> Unit,
    val onAddToQueue: (Song) -> Unit,
    val onOpenAlbum: (String) -> Unit,
    val onOpenArtist: (String) -> Unit,
    val onSleepTimer: (Int?) -> Unit,
    val onSleepAfterTrack: () -> Unit,
    val onShare: (Song) -> Unit,
    /** Copies the file to a player, a card or a folder; null for a song that is not the listener's own file. */
    val onSend: (() -> Unit)? = null,
)

/**
 * One lyrics provider as the song menu's provider drawer shows it: its label,
 * what its lookup turned up, and whether it is the one the sheet shows now.
 */
internal data class DesktopLyricsProviderRow(
    val label: String,
    val state: LyricsProviderState,
    val current: Boolean,
)

/** The "…" beside the player's heart, and the menu it opens. */
@Composable
internal fun DesktopSongMenuAnchor(
    song: Song,
    liked: Boolean,
    actions: DesktopSongActions,
    onToggleLike: () -> Unit,
    onRevertToOriginal: (() -> Unit)?,
    onUpgradeQuality: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    var open by remember(song.videoId) { mutableStateOf(false) }
    Box(modifier) {
        DesktopMoreButton(onClick = { open = true })
        if (open) {
            DesktopSongMenuFor(
                song = song,
                liked = liked,
                actions = actions,
                onToggleLike = onToggleLike,
                onRevertToOriginal = onRevertToOriginal,
                onUpgradeQuality = onUpgradeQuality,
                onDismiss = { open = false },
            )
        }
    }
}

/** The menu [DesktopSongMenuAnchor] opens, for a caller that has its own button. */
@Composable
internal fun DesktopSongMenuFor(
    song: Song,
    liked: Boolean,
    actions: DesktopSongActions,
    onToggleLike: () -> Unit,
    onRevertToOriginal: (() -> Unit)?,
    onUpgradeQuality: (() -> Unit)?,
    onDismiss: () -> Unit,
    /**
     * Opens the player's own overflow — the volume bar, the lyrics/output/queue
     * row and the lyric-sheet footer, which a desktop player hides behind this
     * menu rather than showing on the sleeve column. Only the player's menu
     * passes it; a song menu raised from a list has no player to overflow into.
     */
    onMore: (() -> Unit)? = null,
    /**
     * Switches the player's content column between the lyric sheet and the queue.
     * One row, labelled with whichever of the two is not showing — see
     * [queueShowing]. Null on a menu raised from a list, which has no player.
     */
    onSwitchLyricsQueue: (() -> Unit)? = null,
    /** Whether the player shows the queue now, so the row offers the lyrics. */
    queueShowing: Boolean = false,
    /**
     * Asks the shared player to switch the lyric sheet between the originals and
     * their translation — the toggle the desktop overflow used to hold, now a row
     * on this menu. Null on a menu raised from a list, which has no player.
     */
    onTranslate: (() -> Unit)? = null,
    /** Whether the sheet shows its translation now, for the row's checkmark. */
    showingTranslation: Boolean = false,
    /** Whether the playing track has lyrics to translate; false greys the row out. */
    translateEnabled: Boolean = true,
    /**
     * The lyrics providers to offer, each with its search state and whether it
     * is the one the sheet shows now. Passing a non-empty list with an
     * [onSelectLyricsProvider] adds a "Lyrics provider" row that opens them —
     * and the manual search box above them — inline. Null on a menu raised from
     * a list, which has no lyrics to switch.
     */
    lyricsProviders: List<DesktopLyricsProviderRow> = emptyList(),
    onSelectLyricsProvider: ((String) -> Unit)? = null,
    /**
     * Runs a manual lyrics lookup for a typed title and artist, across every
     * enabled provider. The submenu stays open through it, so the provider list
     * below the search box updates as the race resolves.
     */
    onSearchLyrics: ((title: String, artist: String) -> Unit)? = null,
    /** Hides the lyrics on screen for this song and looks again; null hides the row. */
    onWrongLyrics: (() -> Unit)? = null,
    /** How many results were marked wrong for this song, offered back by [onRestoreLyrics]. */
    hiddenLyrics: Int = 0,
    onRestoreLyrics: (() -> Unit)? = null,
    /**
     * The player's current lyrics offset and the means to change it. Passing a
     * setter adds a "Lyrics offset" row that opens a stepper; the offset shifts
     * every synced lyric against the clock and, on desktop, resets to zero for a
     * new track. Null on a menu raised from a list, which has no player to nudge.
     */
    lyricsOffsetMs: Int = 0,
    onSetLyricsOffset: ((Int) -> Unit)? = null,
) {
    val close = onDismiss
    DesktopSongMenu(
        song = song,
        signedIn = actions.signedIn,
        likeStatus = when {
            liked -> LikeStatus.LIKE
            actions.disliked -> LikeStatus.DISLIKE
            else -> LikeStatus.INDIFFERENT
        },
        downloaded = actions.downloaded,
        downloadInProgress = actions.downloadInProgress,
        sleepTimerMinutes = actions.sleepTimerMinutes,
        sleepAfterTrack = actions.sleepAfterTrack,
        onRevertToOriginal = onRevertToOriginal?.let { { it(); close() } },
        onUpgradeQuality = onUpgradeQuality?.let { { it(); close() } },
        // Rating stays open: the menu says what the rating now is, and closing it is the
        // one way to not see that it worked.
        onToggleLike = onToggleLike,
        onToggleDislike = { actions.onToggleDislike(song) },
        onAddToPlaylist = { actions.onAddToPlaylist(song); close() },
        onDownload = { actions.onDownload(song); close() },
        onRemoveDownload = { actions.onRemoveDownload(song); close() },
        onStartRadio = { actions.onStartRadio(song); close() },
        onPlayNext = { actions.onPlayNext(song); close() },
        onAddToQueue = { actions.onAddToQueue(song); close() },
        onOpenAlbum = { id -> actions.onOpenAlbum(id); close() },
        onOpenArtist = { id -> actions.onOpenArtist(id); close() },
        onSleepTimer = { actions.onSleepTimer(it); close() },
        onSleepAfterTrack = { actions.onSleepAfterTrack(); close() },
        onShare = { actions.onShare(song); close() },
        onSend = actions.onSend?.let { { it(); close() } },
        onMore = onMore,
        onSwitchLyricsQueue = onSwitchLyricsQueue?.let { { it(); close() } },
        queueShowing = queueShowing,
        onTranslate = onTranslate?.let { { it(); close() } },
        showingTranslation = showingTranslation,
        translateEnabled = translateEnabled,
        // Neither closes the menu: the provider submenu shows the search running
        // and the state landing on each row, which closing would hide.
        lyricsProviders = lyricsProviders,
        onSelectLyricsProvider = onSelectLyricsProvider,
        onSearchLyrics = onSearchLyrics,
        onWrongLyrics = onWrongLyrics,
        hiddenLyrics = hiddenLyrics,
        onRestoreLyrics = onRestoreLyrics,
        lyricsOffsetMs = lyricsOffsetMs,
        onSetLyricsOffset = onSetLyricsOffset,
        onDismiss = close,
    )
}

/** Everything the player can do to the track it is playing, in one menu. */
@Composable
internal fun DesktopSongMenu(
    song: Song,
    signedIn: Boolean,
    likeStatus: LikeStatus,
    downloaded: Boolean,
    downloadInProgress: Boolean,
    onRemoveDownload: () -> Unit,
    sleepTimerMinutes: Int?,
    sleepAfterTrack: Boolean,
    /** Sends the playing track back to YouTube's own upload and keeps it there. */
    onRevertToOriginal: (() -> Unit)?,
    /** The way back from a revert, for a track pinned to YouTube's own upload. */
    onUpgradeQuality: (() -> Unit)?,
    onToggleLike: () -> Unit,
    onToggleDislike: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onDownload: () -> Unit,
    onStartRadio: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onOpenAlbum: ((String) -> Unit)?,
    onOpenArtist: ((String) -> Unit)?,
    onSleepTimer: (Int?) -> Unit,
    onSleepAfterTrack: () -> Unit,
    onShare: () -> Unit,
    onSend: (() -> Unit)? = null,
    /** Opens the player's own overflow; null on a menu raised from a list. */
    onMore: (() -> Unit)? = null,
    /** Switch the player between lyrics and queue; null when there is no player. */
    onSwitchLyricsQueue: (() -> Unit)? = null,
    queueShowing: Boolean = false,
    /** Show the translation of the lyric sheet; null when there is no player to switch. */
    onTranslate: (() -> Unit)? = null,
    showingTranslation: Boolean = false,
    translateEnabled: Boolean = true,
    /** Providers to offer with their search state; empty hides the "Lyrics provider" row. */
    lyricsProviders: List<DesktopLyricsProviderRow> = emptyList(),
    onSelectLyricsProvider: ((String) -> Unit)? = null,
    /** Manual title+artist lookup across the enabled providers; null hides the search box. */
    onSearchLyrics: ((title: String, artist: String) -> Unit)? = null,
    /** Hides the lyrics on screen for this song and looks again; null hides the row. */
    onWrongLyrics: (() -> Unit)? = null,
    /** How many results were marked wrong for this song, offered back by [onRestoreLyrics]. */
    hiddenLyrics: Int = 0,
    onRestoreLyrics: (() -> Unit)? = null,
    /** The player's lyrics offset and its setter; a null setter hides the "Lyrics offset" row. */
    lyricsOffsetMs: Int = 0,
    onSetLyricsOffset: ((Int) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    var pickingSleepTimer by remember { mutableStateOf(false) }
    var pickingLyricsProvider by remember { mutableStateOf(false) }
    var pickingLyricsOffset by remember { mutableStateOf(false) }
    val liked = likeStatus == LikeStatus.LIKE
    val disliked = likeStatus == LikeStatus.DISLIKE
    // A local file or finished download can go into a local playlist. Remote-only operations
    // such as rating, downloading and sharing still depend on the track's online identity.
    val isOffline = song.localUri != null

    val level = if (pickingLyricsProvider) 1 else if (pickingLyricsOffset) 2 else if (pickingSleepTimer) 3 else 0
    DesktopMenuSurface(onDismiss = onDismiss, level = level) {
        // One drawer for both: the manual search box on top, and under it every
        // provider with what its lookup turned up — the lyric sheet's old footer
        // and its provider picker, folded into the song menu.
        if (pickingLyricsProvider) {
            DesktopMenuHeader(DesktopStrings["d_lyrics_provider", "Lyrics provider"]) { pickingLyricsProvider = false }
            DesktopMenuDivider()
            if (onSearchLyrics != null) {
                DesktopLyricsSearchForm(
                    initialTitle = song.title,
                    initialArtist = song.artist,
                    onSearch = { title, artist -> onSearchLyrics(title, artist) },
                )
                DesktopMenuDivider()
            }
            lyricsProviders.forEach { provider ->
                val status = when {
                    provider.current -> DesktopStrings["d_found", "Found"]
                    provider.state == LyricsProviderState.FOUND -> DesktopStrings["d_found", "Found"]
                    provider.state == LyricsProviderState.NOT_FOUND -> DesktopStrings["d_not_found", "Not found"]
                    provider.state == LyricsProviderState.FETCHING -> DesktopStrings["d_searching", "Searching…"]
                    else -> ""
                }
                DesktopMenuRow(
                    icon = BitChordIcons.MusicNote,
                    label = provider.label,
                    value = status,
                    selected = provider.current,
                    // A provider the search already drew a blank on cannot be
                    // switched to; the current one is what is already showing.
                    enabled = !provider.current && provider.state != LyricsProviderState.NOT_FOUND,
                ) { onSelectLyricsProvider?.invoke(provider.label) }
            }
            return@DesktopMenuSurface
        }
        // The lyric sheet's offset drawer folded into this menu: two steppers and
        // a reset, shifting every synced line against the clock by a tenth of a
        // second at a time.
        if (pickingLyricsOffset && onSetLyricsOffset != null) {
            DesktopMenuHeader(DesktopStrings["d_lyrics_offset", "Lyrics offset"]) { pickingLyricsOffset = false }
            DesktopMenuDivider()
            DesktopLyricsOffsetControl(lyricsOffsetMs) { onSetLyricsOffset(it) }
            return@DesktopMenuSurface
        }
        if (pickingSleepTimer) {
            DesktopMenuHeader("Sleep timer") { pickingSleepTimer = false }
            DesktopMenuDivider()
            DesktopSleepTimer.presets.forEach { minutes ->
                DesktopMenuRow(
                    icon = Icons.Rounded.Bedtime,
                    label = "$minutes minutes",
                    selected = sleepTimerMinutes == minutes && !sleepAfterTrack,
                ) { onSleepTimer(minutes) }
            }
            DesktopMenuRow(
                icon = Icons.Rounded.Bedtime,
                label = DesktopStrings["d_end_of_this_track", "End of this track"],
                selected = sleepAfterTrack,
                onClick = onSleepAfterTrack,
            )
            if (sleepTimerMinutes != null || sleepAfterTrack) {
                DesktopMenuDivider()
                DesktopMenuRow(Icons.Rounded.Bedtime, DesktopStrings["d_turn_off", "Turn off"]) { onSleepTimer(null) }
            }
            return@DesktopMenuSurface
        }

        // The two are never both offered.
        (onRevertToOriginal ?: onUpgradeQuality)?.let { action ->
            DesktopMenuRow(
                icon = if (onRevertToOriginal != null) Icons.AutoMirrored.Rounded.Undo else Icons.Rounded.HighQuality,
                label = if (onRevertToOriginal != null) "Revert to original" else "Upgrade quality",
                onClick = action,
            )
            DesktopMenuDivider()
        }

        if (signedIn && !isOffline) {
            DesktopMenuRow(
                icon = if (liked) BitChordIcons.HeartFilled else BitChordIcons.Heart,
                label = if (liked) "Remove from liked" else "Like",
                tint = if (liked) DesktopAccent else null,
                onClick = onToggleLike,
            )
            DesktopMenuRow(
                icon = if (disliked) Icons.Rounded.ThumbDown else Icons.Rounded.ThumbDownOffAlt,
                label = if (disliked) "Undo dislike" else "Dislike",
                tint = if (disliked) DesktopAccent else null,
                onClick = onToggleDislike,
            )
        }
        if (onSwitchLyricsQueue != null) {
            // First, because this menu is longer than a window is high.
            // The player stays in view beside them, so what is changed is seen and heard at once.
            DesktopMenuRow(Icons.Rounded.Tune, DesktopStrings["d_quick_controls", "Quick controls"]) {
                onDismiss()
                DesktopQuickControls.open.value = true
            }
            DesktopMenuDivider()
        }
        DesktopMenuRow(Icons.AutoMirrored.Rounded.PlaylistAdd, DesktopStrings["add_to_playlist", "Add to playlist"], onClick = onAddToPlaylist)
        DesktopMenuDivider()

        // A saved copy is offered its own way out whatever the track is playing from — a download
        // being played *is* a local file, and hiding the row there left no way to remove it.
        // Only starting a new download needs a YouTube identity behind it.
        when {
            downloadInProgress -> DesktopMenuRow(
                icon = BitChordIcons.Download,
                label = DesktopStrings["cancel_download", "Cancel download"],
                busy = true,
                onClick = onDownload,
            )
            downloaded -> DesktopMenuRow(
                icon = Icons.Rounded.DownloadDone,
                label = DesktopStrings["saved_to_downloads", "Saved to Downloads"],
                tint = DesktopAccent,
                value = DesktopStrings["delete", "Delete"],
                onClick = onRemoveDownload,
            )
            !isOffline -> DesktopMenuRow(
                icon = BitChordIcons.Download,
                label = DesktopStrings["download", "Download"],
                onClick = onDownload,
            )
        }
        DesktopMenuRow(Icons.Rounded.Radio, DesktopStrings["start_radio", "Start radio"], onClick = onStartRadio)
        DesktopMenuRow(Icons.AutoMirrored.Rounded.PlaylistPlay, DesktopStrings["play_next", "Play next"], onClick = onPlayNext)
        DesktopMenuRow(Icons.AutoMirrored.Rounded.QueueMusic, DesktopStrings["add_to_queue", "Add to queue"], onClick = onAddToQueue)
        // A file on this computer: a local song, or a download's saved copy. One moved or deleted
        // since the scan says so rather than opening Explorer on nothing.
        val file = remember(song.videoId, downloaded) {
            song.localPath?.let { runCatching { java.nio.file.Paths.get(it) }.getOrNull() }
                ?: DesktopDownloadManager.savedFile(song).takeIf { downloaded }
        }
        if (file != null) {
            val present = remember(file) { java.nio.file.Files.isRegularFile(file) }
            DesktopMenuRow(
                icon = Icons.Rounded.FolderOpen,
                label = DesktopStrings["d_show_in_folder", "Show in folder"],
                value = if (present) "" else DesktopStrings["d_file_missing", "File missing"],
                enabled = present,
            ) {
                onDismiss()
                DesktopLocalMusic.showInFolder(file)
            }
            // One song of a cue sheet shares its file, and its tags, with the whole album.
            if (present && DesktopCueSheet.segmentOf(song.videoId) == null) MetadataStudioHost.studio?.let { studio ->
                val filed = song.copy(localPath = file.toString())
                DesktopMenuRow(Icons.Rounded.AutoFixHigh, DesktopStrings["md_repair", "Repair Metadata & Artwork"]) {
                    onDismiss()
                    studio.showSongs(listOf(filed), song.title, repair = true)
                }
                DesktopMenuRow(Icons.Rounded.Edit, DesktopStrings["md_edit_menu", "Edit details…"]) {
                    onDismiss()
                    studio.showSongs(listOf(filed), song.title)
                }
            }
        }
        // What the player's content column shows, and the ways of reading the
        // lyrics: one row switches the column between the sheet and the queue,
        // named for whichever is not on screen; the translation the overflow used
        // to hold lives here, and "Lyrics provider" opens the search box and the
        // providers with what each turned up. Only the player's menu passes them.
        if (onSwitchLyricsQueue != null || onTranslate != null || onSelectLyricsProvider != null || onSetLyricsOffset != null || onWrongLyrics != null) {
            DesktopMenuDivider()
            onSwitchLyricsQueue?.let {
                if (queueShowing) {
                    DesktopMenuRow(BitChordIcons.LyricsQuote, DesktopStrings["d_view_lyrics", "View lyrics"], onClick = it)
                } else {
                    DesktopMenuRow(BitChordIcons.Queue, DesktopStrings["d_view_queue", "View queue"], onClick = it)
                }
            }
            onTranslate?.let {
                DesktopMenuRow(
                    icon = Icons.Rounded.Translate,
                    label = DesktopStrings["d_translate", "Translate"],
                    enabled = translateEnabled,
                    selected = showingTranslation,
                    onClick = it,
                )
            }
            if (onSelectLyricsProvider != null && lyricsProviders.isNotEmpty()) {
                DesktopMenuRow(
                    icon = BitChordIcons.MusicNote,
                    label = DesktopStrings["d_lyrics_provider", "Lyrics provider"],
                    value = lyricsProviders.firstOrNull { it.current }?.label.orEmpty(),
                ) { pickingLyricsProvider = true }
            }
            onWrongLyrics?.let { markWrong ->
                DesktopMenuRow(Icons.Rounded.ReportProblem, DesktopStrings["d_wrong_lyrics", "Wrong lyrics"]) {
                    onDismiss()
                    markWrong()
                }
            }
            if (hiddenLyrics > 0 && onRestoreLyrics != null) {
                DesktopMenuRow(
                    icon = Icons.Rounded.Restore,
                    label = DesktopStrings["d_restore_lyrics", "Show hidden lyrics"],
                    value = hiddenLyrics.toString(),
                ) {
                    onDismiss()
                    onRestoreLyrics()
                }
            }
            if (onSetLyricsOffset != null) {
                DesktopMenuRow(
                    icon = Icons.Rounded.Tune,
                    label = DesktopStrings["d_lyrics_offset", "Lyrics offset"],
                    value = if (lyricsOffsetMs != 0) formatLyricsOffset(lyricsOffsetMs) else "",
                ) { pickingLyricsOffset = true }
            }
        }

        val albumId = song.albumId
        val artistId = song.artistId
        if ((albumId != null && onOpenAlbum != null) || (artistId != null && onOpenArtist != null)) {
            DesktopMenuDivider()
            if (albumId != null && onOpenAlbum != null) {
                DesktopMenuRow(Icons.Rounded.Album, DesktopStrings["open_album", "Open album"]) { onOpenAlbum(albumId) }
            }
            if (artistId != null && onOpenArtist != null) {
                DesktopMenuRow(Icons.Rounded.Person, DesktopStrings["open_artist", "Open artist"]) { onOpenArtist(artistId) }
            }
        }

        // The player's own look and sound, as popups over the player rather than trips to Settings.
        if (onSwitchLyricsQueue != null) {
            DesktopMenuDivider()
            DesktopMenuRow(
                icon = Icons.Rounded.Palette,
                label = DesktopStrings["d_player_style", "Player style"],
                value = DesktopNowPlayingStyle.style.value.label,
            ) {
                onDismiss()
                DesktopNowPlayingStyle.pickerOpen.value = true
            }
            DesktopPlayerHost.openEqualizer?.let { openEq ->
                // Shows what is on now, as the phone's row does, so a glance says whether sound is being changed.
                DesktopMenuRow(
                    icon = Icons.Rounded.GraphicEq,
                    label = DesktopStrings["audio_effects", "Equalizer & effects"],
                    value = DesktopEqualizerState(),
                ) {
                    onDismiss()
                    openEq()
                }
            }
        }
        DesktopMenuDivider()
        DesktopMenuRow(
            icon = Icons.Rounded.Bedtime,
            label = DesktopStrings["sleep_timer", "Sleep timer"],
            value = sleepTimerLabel(sleepTimerMinutes, sleepAfterTrack),
        ) { pickingSleepTimer = true }
        if (!isOffline) {
            DesktopMenuRow(Icons.Rounded.Share, DesktopStrings["share", "Share"], onClick = onShare)
        }
        onSend?.let { DesktopMenuRow(Icons.Rounded.SaveAlt, DesktopStrings["d_send_to_device", "Send to device…"], onClick = it) }
        onMore?.let {
            DesktopMenuDivider()
            DesktopMenuRow(Icons.Rounded.Tune, DesktopStrings["d_more", "More…"], onClick = it)
        }
    }
}

private fun sleepTimerLabel(minutes: Int?, afterTrack: Boolean): String = when {
    afterTrack -> "End of track"
    minutes != null -> "$minutes min"
    else -> ""
}

/**
 * The "Search lyrics" submenu's body: a title and an artist field, prefilled
 * with the track's own credits, and the two ways out. A manual ask for when the
 * automatic lookup found nothing and the listener knows better than the tag —
 * a cover, a mislabelled upload, a feature the credits left off.
 */
@Composable
private fun DesktopLyricsSearchForm(
    initialTitle: String,
    initialArtist: String,
    onSearch: (title: String, artist: String) -> Unit,
) {
    var title by remember { mutableStateOf(initialTitle) }
    var artist by remember { mutableStateOf(initialArtist) }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text(DesktopStrings["d_song_title", "Song title"]) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = artist,
            onValueChange = { artist = it },
            label = { Text(DesktopStrings["d_song_artists", "Song artists"]) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = { onSearch(title.trim(), artist.trim()) }, enabled = title.isNotBlank()) {
                Text(DesktopStrings["d_search", "Search"])
            }
        }
    }
}

/**
 * The "Lyrics offset" submenu's body: two steppers either side of the current shift and, once it
 * is off zero, a reset. A tenth of a second at a time, within the same five-second range the
 * lyric sheet's own drawer uses, so a line landing a beat early or late can be nudged into place.
 */
@Composable
private fun DesktopLyricsOffsetControl(currentMs: Int, onChange: (Int) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DesktopOffsetStepper("−", enabled = currentMs > MIN_LYRICS_OFFSET_MS) {
                onChange(currentMs - LYRICS_OFFSET_STEP_MS)
            }
            Text(
                text = formatLyricsOffset(currentMs),
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleMedium,
                color = PanelInk,
            )
            DesktopOffsetStepper("+", enabled = currentMs < MAX_LYRICS_OFFSET_MS) {
                onChange(currentMs + LYRICS_OFFSET_STEP_MS)
            }
        }
        if (currentMs != 0) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                TextButton(onClick = { onChange(0) }) {
                    Text(DesktopStrings["d_reset", "Reset"])
                }
            }
        }
    }
}

/** One round −/+ button of the offset control, dimmed once the range is reached. */
@Composable
private fun DesktopOffsetStepper(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(PanelInk.copy(alpha = if (enabled) 0.08f else 0.03f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleLarge,
            color = if (enabled) PanelInk else DesktopSecondary,
        )
    }
}

private fun formatLyricsOffset(offsetMs: Int): String =
    String.format(Locale.getDefault(), "%+.1f s", offsetMs / 1_000f)

/** The offset's step and its five-second range either way, matching the lyric sheet's drawer. */
private const val LYRICS_OFFSET_STEP_MS = 100
private const val MIN_LYRICS_OFFSET_MS = -5_000
private const val MAX_LYRICS_OFFSET_MS = 5_000

/** The panel a menu is drawn in: a floating card in the app's own glass. */
@Composable
private fun DesktopMenuSurface(onDismiss: () -> Unit, /** Which of the menu's lists is showing. */ level: Int = 0, content: @Composable () -> Unit) {
    val refined = refinedLook()
    val tokens = LocalBrioTokens.current
    val leaving = rememberCoroutineScope()
    val keys = LocalFocusManager.current
    val currentDismiss by rememberUpdatedState(onDismiss)
    // Keeps the arrow keys on the menu instead of seeking the song behind it.
    if (refined) DisposableEffect(Unit) {
        DesktopKeys.menus.incrementAndGet()
        onDispose { DesktopKeys.menus.decrementAndGet() }
    }
    val stillNow = LocalReduceMotion.current
    val open = remember { Animatable(if (stillNow) 1f else 0f) }
    val position = remember { DesktopMenuPosition() }
    Popup(
        popupPositionProvider = position,
        // Leaves the way it came when it is waved away; a choice has already acted and takes it at once.
        onDismissRequest = {
            if (refined) leaving.launch {
                open.animateTo(0f, BrioMotion.spec(BrioMotion.MENU_OUT, stillNow))
                currentDismiss()
            } else onDismiss()
        },
        properties = PopupProperties(focusable = true),
    ) {
        val shape = RoundedCornerShape(if (refined) 12.dp else 14.dp)
        val liquidGlass by DesktopAppearanceSettings.liquidGlass.collectAsState()
        val still = LocalReduceMotion.current
        // A spring rather than a fixed curve: it grows out of the button with a little give at
        // the end, the way Apple's menus land.
        LaunchedEffect(Unit) { open.animateTo(1f, if (refined) BrioMotion.spec(BrioMotion.MENU_IN, still) else spring(dampingRatio = 0.72f, stiffness = 420f)) }
        Column(
            Modifier
                .widthIn(min = 232.dp, max = 300.dp)
                // Grows out of the corner by the button: the top when it hangs below, the bottom
                // when it opens upward.
                .graphicsLayer {
                    val p = open.value
                    alpha = p.coerceIn(0f, 1f)
                    val scale = 0.86f + 0.14f * p
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0f, if (position.placedAbove) 1f else 0f)
                }
                .then(
                    if (tokens.material != null) Modifier.brioSurface(shape, 24.dp)
                    else if (liquidGlass) Modifier.desktopLiquidGlass(shape, (if (refined) tokens.panel else Color(0xFF1C1C1F)).copy(alpha = 0.72f))
                    else if (refined) Modifier.shadow(24.dp, shape).clip(shape).background(tokens.panel).border(1.dp, tokens.edge, shape)
                    else Modifier.clip(shape).desktopCard(shape),
                )
                .then(if (refined) Modifier.animateContentSize(BrioMotion.spec(BrioMotion.MENU_IN, still)) else Modifier)
                .onKeyEvent { event ->
                    if (!refined || event.type != KeyEventType.KeyDown) false else when (event.key) {
                        Key.DirectionDown -> keys.moveFocus(FocusDirection.Next)
                        Key.DirectionUp -> keys.moveFocus(FocusDirection.Previous)
                        else -> false
                    }
                }
                .padding(vertical = 6.dp)
                // A menu with every optional row on it is taller than a small window; capped and
                // scrolled rather than run off the screen.
                .heightIn(max = 460.dp)
                .brioVerticalScroll(),
        ) {
            Column(if (refined) Modifier.settle(level, sideways = true) else Modifier) { content() }
        }
    }
}

/** Where a menu hangs relative to the button that opened it. */
private class DesktopMenuPosition : PopupPositionProvider {

    private var above: Boolean? = null

    /** Whether it was put above its button; read when the menu draws its arrival. */
    val placedAbove: Boolean get() = above == true

    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val margin = MENU_MARGIN
        val below = anchorBounds.bottom + margin
        val above = anchorBounds.top - popupContentSize.height - margin
        val fitsBelow = below + popupContentSize.height + margin <= windowSize.height
        val fitsAbove = above >= margin
        val placeAbove = this.above ?: (!fitsBelow && fitsAbove)
        if (this.above == null) this.above = placeAbove
        val y = when {
            placeAbove && fitsAbove -> above
            fitsBelow -> below
            // Neither side has room, so it is as tall as the window allows and sits between the
            // margins.
            else -> margin
        }
        val x = anchorBounds.left.coerceIn(
            margin,
            (windowSize.width - popupContentSize.width - margin).coerceAtLeast(margin),
        )
        return IntOffset(x, y.coerceAtMost((windowSize.height - popupContentSize.height - margin).coerceAtLeast(margin)))
    }
}

/** Air kept between a menu and the window's edges. */
private const val MENU_MARGIN = 12

/** A submenu's title, and the way back out of it. */
@Composable
private fun DesktopMenuHeader(title: String, onBack: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 32.dp)
            .clickable(onClick = onBack)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.ArrowBack, DesktopStrings["back", "Back"], tint = DesktopSecondary, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = PanelInk,
        )
    }
}

@Composable
private fun DesktopMenuDivider() {
    HorizontalDivider(
        Modifier.padding(vertical = 5.dp),
        thickness = 0.5.dp,
        color = DesktopCardEdge,
    )
}

/** One menu row. */
@Composable
private fun DesktopMenuRow(
    icon: ImageVector,
    label: String,
    tint: Color? = null,
    value: String = "",
    selected: Boolean = false,
    enabled: Boolean = true,
    busy: Boolean = false,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    val refined = refinedLook()
    val still = LocalReduceMotion.current
    // A soft glass pill that eases in under the pointer and brightens on press, while the row
    // gives a little, instead of a flat hover block and a ripple.
    val highlight by animateColorAsState(
        when {
            !enabled -> Color.Transparent
            pressed -> PanelInk.copy(alpha = 0.16f)
            hovered || (refined && focused) -> PanelInk.copy(alpha = 0.09f)
            else -> Color.Transparent
        },
        if (still) snap() else tween(140),
        label = "menuRowHighlight",
    )
    val squeeze by animateFloatAsState(
        if (pressed && enabled && !still) 0.97f else 1f,
        spring(dampingRatio = 0.6f, stiffness = 600f),
        label = "menuRowPress",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 5.dp)
            .graphicsLayer { scaleX = squeeze; scaleY = squeeze }
            .clip(RoundedCornerShape(9.dp))
            .background(highlight)
            .hoverable(interaction, enabled = enabled)
            .clickable(interaction, indication = null, enabled = enabled, onClick = onClick)
            .heightIn(min = if (refined) 36.dp else 32.dp)
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(15.dp), color = DesktopAccent, strokeWidth = 2.dp)
        } else {
            Icon(
                icon,
                null,
                tint = tint ?: if (enabled) PanelInk.copy(alpha = 0.82f) else DesktopSecondary,
                modifier = Modifier.size(16.dp),
            )
        }
        Spacer(Modifier.width(11.dp))
        Text(
            label,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = tint ?: if (enabled) PanelInk else DesktopSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (value.isNotBlank()) {
            Spacer(Modifier.width(8.dp))
            Text(value, style = MaterialTheme.typography.bodySmall, color = DesktopSecondary, maxLines = 1, softWrap = false)
        }
        if (selected) {
            Spacer(Modifier.width(8.dp))
            Icon(BitChordIcons.Check, null, tint = DesktopAccent, modifier = Modifier.size(15.dp))
        }
    }
}

/** The "…" the menu hangs off, sized and tinted to sit beside the player's heart. */
@Composable
internal fun DesktopMoreButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Box(
        modifier
            .size(34.dp)
            .clip(RoundedCornerShape(17.dp))
            .background(if (hovered) PanelInk.copy(alpha = 0.12f) else Color.Transparent)
            .hoverable(interaction)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        // Three dots drawn rather than taken from the icon set.
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            repeat(3) {
                Box(
                    Modifier
                        .size(3.5.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(PanelInk.copy(alpha = 0.75f)),
                )
            }
        }
    }
}

/** What the Equalizer row says is on now: Off, Dynamic, or the preset's name. */
@Composable
internal fun DesktopEqualizerState(): String {
    val enabled by DesktopEqualizerSettings.enabled.collectAsState()
    val mode by DesktopEqualizerSettings.mode.collectAsState()
    val preset by DesktopEqualizerSettings.preset.collectAsState()
    return when {
        !enabled -> DesktopStrings["off", "Off"]
        mode == DesktopEqualizerMode.DYNAMIC -> DesktopStrings["equalizer_dynamic", "Dynamic"]
        mode == DesktopEqualizerMode.GRAPHIC -> "Graphic"
        mode == DesktopEqualizerMode.PARAMETRIC -> "Parametric"
        mode == DesktopEqualizerMode.TONE -> DesktopStrings["d_tone_control", "Tone control"]
        else -> presetLabel(preset)
    }
}
