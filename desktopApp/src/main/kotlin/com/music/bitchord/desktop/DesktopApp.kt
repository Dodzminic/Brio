package com.music.bitchord.desktop

import com.music.bitchord.desktop.metadata.ArtworkProfile
import com.music.bitchord.desktop.metadata.CoverChange
import com.music.bitchord.desktop.metadata.MetadataScanner
import com.music.bitchord.desktop.metadata.MetadataSettings
import com.music.bitchord.desktop.metadata.MetadataStudio
import com.music.bitchord.desktop.metadata.MusicCatalogue
import com.music.bitchord.desktop.metadata.Relocation
import com.music.bitchord.desktop.metadata.Outcome
import com.music.bitchord.desktop.metadata.RepairNetwork
import com.music.bitchord.desktop.metadata.RepairResult
import com.music.bitchord.desktop.metadata.StudioPage
import com.music.bitchord.desktop.metadata.recordsAfter
import com.music.bitchord.desktop.refined.MetadataStudioDialog
import com.music.bitchord.desktop.refined.MetadataStudioHost
import androidx.compose.material.icons.rounded.AutoFixHigh
import com.music.bitchord.desktop.refined.songCount
import com.music.bitchord.desktop.refined.RefinedSlider
import com.music.bitchord.desktop.refined.DialogAction
import com.music.bitchord.desktop.refined.DesktopAlert
import com.music.bitchord.desktop.refined.DownloadLocation
import com.music.bitchord.desktop.refined.DownloadDialogs
import com.music.bitchord.desktop.refined.DownloadFolderSettings
import com.music.bitchord.desktop.refined.DownloadWork
import com.music.bitchord.desktop.refined.openFolderOrSay
import com.music.bitchord.desktop.downloads.Downloads
import java.nio.file.Path
import com.music.bitchord.desktop.refined.brioChoices
import com.music.bitchord.desktop.refined.BrioMenu
import com.music.bitchord.desktop.refined.BrioSearchField
import com.music.bitchord.desktop.refined.refinedLook
import com.music.bitchord.desktop.refined.RefinedSettingsGroup
import com.music.bitchord.desktop.refined.LocalSettingsHeading
import com.music.bitchord.desktop.refined.SettingsPart
import com.music.bitchord.desktop.refined.SettingsBody
import com.music.bitchord.desktop.refined.SettingsTab
import com.music.bitchord.desktop.refined.SettingsPlace
import com.music.bitchord.desktop.refined.BrioSwitch
import com.music.bitchord.desktop.refined.SettingsChoice
import com.music.bitchord.ui.components.brioVerticalScroll
import com.music.bitchord.desktop.refined.RefinedQueueArgs
import com.music.bitchord.desktop.refined.RefinedQueue
import com.music.bitchord.desktop.refined.BrioNoticeHost
import com.music.bitchord.desktop.refined.RefinedCollectionArgs
import com.music.bitchord.desktop.refined.RefinedCollection
import com.music.bitchord.desktop.refined.RefinedArtistArgs
import com.music.bitchord.desktop.refined.RefinedArtist
import com.music.bitchord.desktop.refined.PageMemory
import com.music.bitchord.desktop.refined.CollectionView
import com.music.bitchord.desktop.refined.BrioNotices
import com.music.bitchord.desktop.refined.ArtistView
import com.music.bitchord.desktop.refined.RefinedDownloadsRoute
import com.music.bitchord.desktop.refined.RefinedFilesState
import com.music.bitchord.desktop.refined.RefinedHistory
import com.music.bitchord.desktop.refined.RefinedLibrary
import com.music.bitchord.desktop.refined.RefinedLibraryArgs
import com.music.bitchord.desktop.refined.RefinedLocalRoute
import com.music.bitchord.desktop.refined.RefinedShelfPage
import com.music.bitchord.desktop.refined.BrioTokens
import com.music.bitchord.desktop.refined.BrioMotion
import com.music.bitchord.desktop.refined.BrioTheme
import com.music.bitchord.desktop.refined.MetadataAlbums
import com.music.bitchord.desktop.refined.MetadataDrives
import com.music.bitchord.desktop.refined.MetadataDuplicates
import com.music.bitchord.desktop.refined.MetadataOrganise
import com.music.bitchord.desktop.refined.MetadataFolders
import com.music.bitchord.desktop.refined.MetadataHistory
import com.music.bitchord.desktop.refined.MetadataOverview
import com.music.bitchord.desktop.refined.MetadataPagesState
import com.music.bitchord.desktop.refined.MetadataSongs
import com.music.bitchord.desktop.refined.IdentifyArgs
import com.music.bitchord.desktop.refined.IdentifyPage
import com.music.bitchord.desktop.refined.ResolveArgs
import com.music.bitchord.desktop.refined.ResolveHistoryPage
import com.music.bitchord.desktop.refined.ResolveHome
import com.music.bitchord.desktop.refined.ResolveMatches
import com.music.bitchord.desktop.refined.ResolveScrolls
import com.music.bitchord.desktop.refined.WorkspaceSwitch
import com.music.bitchord.desktop.refined.WorkspaceSwitcher
import com.music.bitchord.desktop.refined.ReferenceArgs
import com.music.bitchord.desktop.refined.ReferencePage
import com.music.bitchord.desktop.refined.referencePageOf
import com.music.bitchord.desktop.refined.rememberPictureFade
import com.music.bitchord.desktop.resolve.Identified
import com.music.bitchord.desktop.resolve.IdentifyDesk
import com.music.bitchord.desktop.resolve.ResolveDesk
import com.music.bitchord.desktop.workspace.BrioWorkspace
import com.music.bitchord.desktop.workspace.Workspaces
import com.music.bitchord.desktop.refined.StudioArt
import com.music.bitchord.desktop.refined.FrameParts
import com.music.bitchord.desktop.refined.StudioFrame
import com.music.bitchord.desktop.refined.StudioFrameArgs
import com.music.bitchord.desktop.refined.StudioGallery
import com.music.bitchord.desktop.refined.StudioImages
import com.music.bitchord.desktop.refined.StudioWindow
import com.music.bitchord.desktop.refined.brioSurface
import com.music.bitchord.desktop.refined.LocalBrioTokens
import com.music.bitchord.desktop.refined.LocalPlaying
import com.music.bitchord.desktop.refined.RefinedAtmosphere
import com.music.bitchord.desktop.refined.RefinedCategory
import com.music.bitchord.desktop.refined.RefinedExplore
import com.music.bitchord.desktop.refined.RefinedHome
import com.music.bitchord.desktop.refined.RefinedHomeArgs
import com.music.bitchord.desktop.refined.RefinedRadio
import com.music.bitchord.desktop.refined.RefinedSearch
import com.music.bitchord.desktop.refined.RefinedSearchArgs
import com.music.bitchord.desktop.refined.RefinedSidebar
import com.music.bitchord.desktop.refined.RefinedSidebarArgs
import com.music.bitchord.desktop.refined.RefinedTopBar
import com.music.bitchord.desktop.refined.RefinedTopBarArgs
import com.music.bitchord.desktop.refined.TrackActions
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.music.bitchord.ui.components.brioScrollbar
import com.music.bitchord.ui.components.LocalCardHoverArt
import com.music.bitchord.data.model.KeyedMix
import com.music.bitchord.ui.screens.MixesScreen
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.foundation.lazy.LazyListState
import com.music.bitchord.ui.components.LocalShelfRowChrome
import com.music.bitchord.ui.components.ShelfRowChrome
import com.music.bitchord.ui.components.ShelfRow
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.pointer.isBackPressed
import androidx.compose.ui.input.pointer.isForwardPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.mutableStateListOf
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.SourceQualityBadge
import com.music.bitchord.ui.components.sourceQualityBadge
import com.music.bitchord.ui.components.contextClick
import com.music.bitchord.ui.components.trackColumnWidth
import com.music.bitchord.ui.replay.ReplayCreditCard
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.EntityType
import com.music.bitchord.data.model.SearchHistoryEntity
import com.music.bitchord.ui.LocalPullToRefreshEnabled
import com.music.bitchord.ui.screens.ExploreScreen
import com.music.bitchord.ui.screens.HomeScreen
import com.music.bitchord.ui.screens.CompactTrackRow
import com.music.bitchord.ui.screens.LibraryGridPage
import com.music.bitchord.ui.screens.LibraryLink
import com.music.bitchord.ui.screens.LibraryScreen
import com.music.bitchord.ui.screens.MoodGenrePlaylistsScreen
import com.music.bitchord.ui.screens.SearchScreen
import com.music.bitchord.data.NerdStats
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.playback.QueueSource
import com.music.bitchord.playback.QueueTimeline
import com.music.bitchord.playback.QueueTimeline.asQueueEntry
import com.music.bitchord.data.listentogether.partyQueueIndexOf
import com.music.bitchord.data.listentogether.partyUpcomingAfter
import com.music.bitchord.ui.LyricsProviderState
import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.ui.player.LyricsSidePanel
import com.music.bitchord.ui.player.NowPlayingScreen
import com.music.bitchord.ui.player.PlaybackQualityLabel
import com.music.bitchord.ui.player.QueueSidePanel
import com.music.bitchord.ui.player.PlayerBack
import com.music.bitchord.ui.player.RepeatModes
import com.music.bitchord.ui.player.rememberMixPulse
import androidx.compose.runtime.SideEffect
import com.music.bitchord.data.model.QueueTier
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bitchord.desktopapp.generated.resources.Res
import bitchord.desktopapp.generated.resources.logo
import bitchord.desktopapp.generated.resources.inter_bold
import bitchord.desktopapp.generated.resources.inter_extrabold
import bitchord.desktopapp.generated.resources.inter_medium
import bitchord.desktopapp.generated.resources.inter_regular
import bitchord.desktopapp.generated.resources.inter_semibold
import com.music.bitchord.data.model.ArtistPage
import com.music.bitchord.data.model.BrowseItem
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.CARD_ART_PX
import com.music.bitchord.data.model.HEADER_ART_PX
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.LibraryPage
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.MoodGenre
import com.music.bitchord.data.model.MoodGenreSection
import com.music.bitchord.data.model.PLAYER_ART_PX
import com.music.bitchord.data.model.PlaylistPrivacy
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.SubscriptionState
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.UserPlaylist
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.data.model.isMatchMissing
import com.music.bitchord.data.model.isMatchPending
import com.music.bitchord.data.model.isSameTrackAs
import com.music.bitchord.data.model.playingRowMatcher
import com.music.bitchord.data.model.isUnresolvedSpotify
import com.music.bitchord.data.spotify.SPOTIFY_PAGE_PREFIX
import com.music.bitchord.data.spotify.SpotifyLibrary
import com.music.bitchord.sharedui.resources.Res as SharedRes
import com.music.bitchord.sharedui.resources.spotify_logo
import com.music.bitchord.data.model.withoutRepeatsOf
import com.music.bitchord.data.settings.AutomixPerformanceMode
import com.music.bitchord.data.settings.LastPlayerScreen
import com.music.bitchord.data.settings.SmartAnalysis
import com.music.bitchord.data.settings.TrackAnalysisState
import com.music.bitchord.data.settings.TransitionWindow
import com.music.bitchord.ui.icons.BitChordIcons
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.materials.HazeMaterials
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.system.exitProcess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import org.jetbrains.compose.resources.Font as composeFont
import org.jetbrains.compose.resources.painterResource

/**
 * The margin every page keeps from the window's edge.
 *
 * Desktop-only pages share Library's edge inset so switching destinations does not move the page
 * content sideways.
 */
internal val DesktopPageGutter = PAGE_GUTTER

internal val DesktopBackground = Color(0xFF202020)
internal val DesktopSurface = Color(0xFF0D0D0F)
private val DesktopSurfaceRaised = Color(0xFF1C1C1E)
internal val DesktopGlass = Color(0x661C1C1E)
internal val DesktopGlassStrong = Color(0xCC0D0D0F)

/** The floating bars in the narrow layout. */
private val DesktopBarGlass = Color(0xB324242A)

/** The backdrop the floating bars blur. */
internal val LocalDesktopHaze = staticCompositionLocalOf<HazeState?> { null }

/** How much a page's scrollable should keep clear of the floating bars. */
private val LocalDesktopBottomInset = staticCompositionLocalOf { 0.dp }

/** Android's own edge on these bars: `Color.White.copy(alpha = 0.10f)`. */
private val DesktopBarEdge = Color(0x1AFFFFFF)
internal val DesktopAccent: Color @Composable @ReadOnlyComposable get() = LocalDesktopInk.current.ink

/** Deleting, signing out, and anything that failed — the one place a colour survives, as on Android. */
internal val DesktopDestructive: Color @Composable @ReadOnlyComposable get() = LocalDesktopInk.current.destructive

/** A chip the way Android draws a chosen segment: solid white with black on it, or nothing at all. */
@Composable
internal fun desktopChipColors() = FilterChipDefaults.filterChipColors(
    containerColor = Color.Transparent,
    labelColor = DesktopSecondary,
    selectedContainerColor = PanelInk,
    selectedLabelColor = PanelPaper,
)

/** Android's switch: a white track with a black knob on, a faint wash off. */
@Composable
internal fun desktopSwitchColors() = SwitchDefaults.colors(
    checkedTrackColor = PanelInk,
    checkedThumbColor = PanelPaper,
    checkedBorderColor = Color.Transparent,
    uncheckedTrackColor = PanelInk.copy(alpha = 0.10f),
    uncheckedThumbColor = PanelInk.copy(alpha = 0.35f),
    uncheckedBorderColor = Color.Transparent,
)
internal val DesktopSecondary: Color @Composable @ReadOnlyComposable get() = LocalDesktopInk.current.secondary
internal val DesktopDivider: Color @Composable @ReadOnlyComposable get() = LocalDesktopInk.current.divider
private const val STATS_SAMPLE_MS = 5_000L

/** How often the playhead is offered to the history tracker. */
private const val HISTORY_SAMPLE_MS = 5_000L

/** How long the search field is left alone before its typeahead is asked for. */
private const val SUGGESTION_DEBOUNCE_MS = 220L

/** How many tracks a station is built with when one is started explicitly. */
/** A search costs more than a completion, so the live rows wait for a longer pause. */
private const val TYPEAHEAD_MEDIA_DEBOUNCE_MS = 400L

/** How many playable rows the dropdown shows, matching Android's own limit. */
private const val TYPEAHEAD_MEDIA_LIMIT = 8

private const val INITIAL_RADIO_TRACKS = 24

/** An artist's top songs, capped so the release shelves are not buried. */
private const val MAX_ARTIST_SONGS = 20
private const val ARTIST_SONGS_PER_COLUMN = 4

/** The artist photograph's height. */
private val ARTIST_BANNER_HEIGHT = 340.dp

/** The library shelf the account's own playlists arrive on, and the one edits are spliced into. */
private const val PLAYLISTS_SHELF = "Playlists"
private const val STATS_MAX_DELTA_MS = 15_000L
private const val SCROBBLE_THRESHOLD_MS = 180_000L

/** Used for tracking restart of the current song when previous button is pressed. */
private const val BACK_RESTARTS_AFTER_MS = 10_000L

/** How long a manual skip takes to blend into the next track when Automix on skip is on. */
private const val SKIP_MIX_ON_SKIP_SECONDS = 15

/** How long the supplier waits for the server to echo an AutoPlay queue addition. */
private const val PARTY_AUTOPLAY_ECHO_TIMEOUT_MS = 5_000L

/** The phone gives one empty station response a delayed second chance. */
private const val AUTOPLAY_EMPTY_REFRESH_DELAY_MS = 2_000L

/** The phone's dark scheme, which the shared pages are drawn against. */
internal fun desktopColorScheme(look: DesktopLook = DesktopAppearanceSettings.look.value, tokens: BrioTokens = BrioTokens()) = if (look.refined) refinedColorScheme(tokens) else darkColorScheme(
    primary = Color.White,
    // Black on the accent, now that the accent is white.
    onPrimary = Color.Black,
    primaryContainer = Color.White.copy(alpha = 0.16f),
    onPrimaryContainer = Color.White,
    background = DesktopBackground,
    onBackground = Color.White,
    surface = DesktopSurface,
    onSurface = Color.White,
    surfaceVariant = DesktopSurfaceRaised,
    onSurfaceVariant = Color(0xFF8E8E93),
    outline = Color(0xFF2C2C2E),
    outlineVariant = Color(0xFF2C2C2E),
    surfaceTint = Color.White,
)

/** The tokens on Material's slots, for the shared pages and every stock control. An accent that follows the album stays out of it. */
private fun refinedColorScheme(t: BrioTokens) = darkColorScheme(
    primary = t.ownAccent,
    onPrimary = t.ownOnAccent,
    primaryContainer = t.raised,
    onPrimaryContainer = t.text,
    secondary = t.textSoft,
    onSecondary = t.ownOnAccent,
    secondaryContainer = t.raised,
    onSecondaryContainer = t.text,
    background = t.ground,
    onBackground = t.text,
    surface = t.panel,
    onSurface = t.text,
    surfaceVariant = t.raised,
    onSurfaceVariant = t.textSoft,
    surfaceContainerLowest = t.ground,
    surfaceContainerLow = t.panel,
    surfaceContainer = t.panel,
    surfaceContainerHigh = t.panel,
    surfaceContainerHighest = t.raised,
    outline = t.textDim.copy(alpha = 0.4f),
    outlineVariant = t.edge,
    surfaceTint = t.ownAccent,
)

@Composable
internal fun desktopTypography(): Typography {
    val inter = FontFamily(
        composeFont(Res.font.inter_regular, FontWeight.W400),
        composeFont(Res.font.inter_medium, FontWeight.W500),
        composeFont(Res.font.inter_semibold, FontWeight.W600),
        composeFont(Res.font.inter_bold, FontWeight.W700),
        composeFont(Res.font.inter_extrabold, FontWeight.W800),
    )
    val defaults = Typography()
    return defaults.copy(
        displayLarge = defaults.displayLarge.copy(fontFamily = inter, fontWeight = FontWeight.W800, fontSize = 34.sp, letterSpacing = (-0.8).sp),
        displayMedium = defaults.displayMedium.copy(fontFamily = inter),
        displaySmall = defaults.displaySmall.copy(fontFamily = inter),
        headlineLarge = defaults.headlineLarge.copy(fontFamily = inter, fontWeight = FontWeight.W800, fontSize = 30.sp, letterSpacing = (-0.7).sp),
        headlineMedium = defaults.headlineMedium.copy(fontFamily = inter, fontWeight = FontWeight.W700, fontSize = 22.sp, letterSpacing = (-0.4).sp),
        headlineSmall = defaults.headlineSmall.copy(fontFamily = inter),
        titleLarge = defaults.titleLarge.copy(fontFamily = inter, fontWeight = FontWeight.W700, fontSize = 20.sp, letterSpacing = (-0.3).sp),
        titleMedium = defaults.titleMedium.copy(fontFamily = inter, fontWeight = FontWeight.W600, fontSize = 16.sp, letterSpacing = (-0.2).sp),
        titleSmall = defaults.titleSmall.copy(fontFamily = inter),
        bodyLarge = defaults.bodyLarge.copy(fontFamily = inter, fontWeight = FontWeight.W400, fontSize = 16.sp),
        bodyMedium = defaults.bodyMedium.copy(fontFamily = inter, fontWeight = FontWeight.W400, fontSize = 14.sp),
        bodySmall = defaults.bodySmall.copy(fontFamily = inter),
        labelLarge = defaults.labelLarge.copy(fontFamily = inter),
        labelMedium = defaults.labelMedium.copy(fontFamily = inter, fontWeight = FontWeight.W600, fontSize = 12.sp),
        labelSmall = defaults.labelSmall.copy(fontFamily = inter, fontWeight = FontWeight.W600, fontSize = 11.sp),
    )
}

/** How many "Similar to …" songs search lists under the results. */
private const val SIMILAR_IN_SEARCH = 15

/** Every page of the app. One with a [workspace] is that workspace's own; the rest are where Brio listens. */
internal enum class DesktopDestination(val id: String, val label: String, val workspace: BrioWorkspace? = null) {
    LISTEN_NOW("listen-now", "Home"),
    EXPLORE("explore", "Explore"),
    RADIO("radio", "Radio"),
    LIBRARY("library", "Library"),
    SEARCH("search", "Search"),
    HISTORY("history", "History"),
    DOWNLOADS("downloads", "Downloads"),
    LOCAL_MUSIC("local-music", "Local Music"),
    SETTINGS("settings", "Settings"),
    METADATA("metadata", "Overview", BrioWorkspace.METADATA),
    METADATA_SONGS("metadata-songs", "Songs", BrioWorkspace.METADATA),
    METADATA_ALBUMS("metadata-albums", "Albums", BrioWorkspace.METADATA),
    METADATA_FOLDERS("metadata-folders", "Folders", BrioWorkspace.METADATA),
    METADATA_DUPLICATES("metadata-duplicates", "Duplicates", BrioWorkspace.METADATA),
    METADATA_ORGANISE("metadata-organise", "Organize Files", BrioWorkspace.METADATA),
    METADATA_DRIVES("metadata-drives", "External Drives", BrioWorkspace.METADATA),
    METADATA_HISTORY("metadata-history", "Repair History", BrioWorkspace.METADATA),
    RESOLVE("resolve", "Resolve", BrioWorkspace.RESOLVE),
    RESOLVE_MATCHES("resolve-matches", "Source Matches", BrioWorkspace.RESOLVE),
    RESOLVE_IDENTIFY("resolve-identify", "Identify Music", BrioWorkspace.RESOLVE),
    RESOLVE_DOWNLOADS("resolve-downloads", "Downloads", BrioWorkspace.RESOLVE),
    RESOLVE_HISTORY("resolve-history", "Resolve History", BrioWorkspace.RESOLVE),
    REFERENCE("reference", "Audio pipeline", BrioWorkspace.REFERENCE),
    REFERENCE_SOUND("reference-sound", "Sound", BrioWorkspace.REFERENCE),
    REFERENCE_EQUALIZER("reference-equalizer", "Equalizer", BrioWorkspace.REFERENCE),
    REFERENCE_OUTPUT("reference-output", "Audio output", BrioWorkspace.REFERENCE),
    REFERENCE_ANALYSIS("reference-analysis", "Audio analysis", BrioWorkspace.REFERENCE),
    REFERENCE_DEVICE("reference-device", "Device information", BrioWorkspace.REFERENCE),
}

internal enum class DesktopRepeatMode {
    OFF,
    ALL,
    ONE,
    ;

    fun next(): DesktopRepeatMode = when (this) {
        OFF -> ALL
        ALL -> ONE
        ONE -> OFF
    }

    fun label(): String = when (this) {
        OFF -> "Off"
        ALL -> "All"
        ONE -> "One"
    }
}

@Composable
fun BitChordDesktopApp() {
    val scope = rememberCoroutineScope()
    // Filled once the audio engine exists. Local playback helpers use this single hook so every
    // transport and queue gesture reaches Listen Together without duplicating protocol logic.
    val partySyncHolder = remember { arrayOfNulls<DesktopPartySync>(1) }
    val partyState by DesktopListenTogether.state.collectAsState()
    var personalQueueStash by remember { mutableStateOf<DesktopQueue?>(null) }
    var personalPositionStash by remember { mutableStateOf(0L) }
    var personalPlayingStash by remember { mutableStateOf(false) }
    val persistence = remember { DesktopPersistence() }
    var availableUpdate by remember { mutableStateOf<DesktopUpdateChecker.UpdateInfo?>(null) }
    LaunchedEffect(Unit) {
        // A version the listener chose to skip stays quiet; a newer one asks again.
        availableUpdate = DesktopUpdateChecker.check()
            ?.takeUnless { it.version == persistence.string(SKIPPED_UPDATE_KEY) }
    }
    availableUpdate?.let { update ->
        val dialog = @Composable {
            DesktopUpdateDialog(
            update = update,
            onLater = { availableUpdate = null },
            onSkip = {
                persistence.saveString(SKIPPED_UPDATE_KEY, update.version)
                availableUpdate = null
            },
            )
        }
        // Out here nothing is themed yet; the two older looks have always shown it as it comes.
        if (DesktopAppearanceSettings.look.collectAsState().value.studio) BrioTheme(content = dialog) else dialog()
    }
    DesktopClosePrompt()
    val workspaces = remember { Workspaces(persistence, DesktopAppearanceSettings.look.value.studio) }
    // Brio opens on the first page of the workspace it was left in, never on a heavy one.
    var destination by remember { mutableStateOf(workspaces.current.first) }
    var query by remember { mutableStateOf("") }
    var searchFilter by remember { mutableStateOf(SearchFilter.ALL) }
    var searchRows by remember { mutableStateOf<List<SearchResult>>(emptyList()) }
    var searchSimilar by remember { mutableStateOf<List<Song>>(emptyList()) }
    var homeHoverArt by remember { mutableStateOf<String?>(null) }
    var searchSimilarTo by remember { mutableStateOf<String?>(null) }
    // What has been searched before, and what YouTube thinks is being typed.
    val searchHistory by DesktopSearchHistory.recent.collectAsState()
    // Whether anything has been searched for since the field was last emptied: until then the
    // page shows recent searches rather than a result set.
    var searchCommitted by remember { mutableStateOf(false) }
    var searchScrollReset by remember { mutableStateOf(0) }
    var searchFocusRequested by remember { mutableStateOf(false) }
    var shortcutsShown by remember { mutableStateOf(false) }
    if (shortcutsShown) DesktopShortcutsDialog(onDismiss = { shortcutsShown = false })
    var searchSuggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    // Playable rows for the half-typed query, shown under the text completions.
    var searchTypeahead by remember { mutableStateOf<List<SearchResult>>(emptyList()) }
    // False while the query is being set *by* the app.
    var searchTyping by remember { mutableStateOf(false) }
    var searchLoading by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var homeState by remember { mutableStateOf<UiState<List<HomeShelf>>>(UiState.Loading) }
    // The home feed is paged: `FEmusic_home` answers with a couple of shelves and a token, and
    // everything else arrives by following it.
    var homeContinuation by remember { mutableStateOf<String?>(null) }
    var homeLoadingMore by remember { mutableStateOf(false) }
    // Recently Played has its own request and its own skeleton at the head of the page, as on the
    // phone; it is only asked for with an account to have played on.
    var homeRecentsLoading by remember { mutableStateOf(false) }
    // Held out here so a page keeps its place when another is visited and it is come back to.
    val homeListState = rememberLazyListState()
    val exploreListState = rememberLazyListState()
    val moodGenreListState = rememberLazyListState()
    val searchListState = rememberLazyListState()
    val libraryListState = rememberLazyListState()
    val libraryGridState = rememberLazyGridState()
    /** A Library shelf's "Show all", open as a grid in place of the page. */
    var libraryShowAll by remember { mutableStateOf<HomeShelf?>(null) }
    /** What the Spotify grid is waiting on, or why it is empty; null once its playlists are in. */
    var spotifyLibraryStatus by remember { mutableStateOf<String?>(null) }
    /** The Spotify grid failed because the sign-in is gone, so it offers to sign in again. */
    var spotifyLibraryNeedsSignIn by remember { mutableStateOf(false) }
    var spotifyImportOpen by remember { mutableStateOf(false) }
    /** Where the one back button in the top bar goes: every place visited, oldest first. */
    val navHistory = remember { mutableStateListOf<DesktopNavEntry>() }
    // The places back was pressed from; a new visit empties it.
    val navForward = remember { mutableStateListOf<DesktopNavEntry>() }
    /** Set while [goBack] puts a place back, so that move is not itself recorded as a visit. */
    val navRestoring = remember { booleanArrayOf(false) }
    /** Opens a song's menu at the pointer; set by the pages' menu host once it is in place. */
    var pageMenu by remember { mutableStateOf<(Song) -> Unit>({}) }
    val homeSeenTitles = remember { HashSet<String>() }
    var homeGeneration by remember { mutableStateOf(0) }
    var homeIdentity by remember { mutableStateOf<String?>(null) }
    var exploreState by remember { mutableStateOf<UiState<List<MoodGenreSection>>>(UiState.Loading) }
    var selectedMoodGenre by remember { mutableStateOf<MoodGenre?>(null) }
    // Bumped by a retry so the loaders below re-run without the state they are keyed on having to
    // change to something and back again.
    var exploreReloads by remember { mutableStateOf(0) }
    var radioState by remember { mutableStateOf<UiState<List<KeyedMix>>>(UiState.Loading) }
    var radioReloads by remember { mutableStateOf(0) }
    val radioListState = rememberLazyListState()
    var moodGenreReloads by remember { mutableStateOf(0) }
    var moodGenreShelves by remember { mutableStateOf<UiState<List<HomeShelf>>>(UiState.Loading) }
    var selectedSong by remember { mutableStateOf<Song?>(null) }
    // The live queue: what is playing, what played before it, what is next.
    var liveQueue by remember {
        mutableStateOf(
            DesktopQueue.restored(
                persistence.queue(),
                persistence.string("queue_index", "0").toIntOrNull() ?: 0,
            ),
        )
    }
    // The order the queue was in before shuffle rearranged it, so the toggle can be undone.
    var preShuffleOrder by remember { mutableStateOf<List<String>>(emptyList()) }
    // One party AutoPlay top-up at a time; see topUpPartyAutoplay.
    val partyAutoplayLock = remember { Mutex() }
    val queue = liveQueue.songs
    // What was played on this computer. The account's own history replaces it
    // while signed in — see [remoteHistory] — because that is what Android's
    // History screen is and what makes a phone and a desktop agree.
    var history by remember { mutableStateOf(persistence.history()) }
    var remoteHistory by remember { mutableStateOf<List<Song>>(emptyList()) }
    // The same account history under its own day headings, and this computer's plays with their times.
    var remoteDays by remember { mutableStateOf<List<Pair<String, List<Song>>>>(emptyList()) }
    val playHistory = remember { DesktopPlayHistory() }
    var plays by remember { mutableStateOf<List<DesktopPlay>>(emptyList()) }
    LaunchedEffect(Unit) {
        val saved = withContext(Dispatchers.IO) { playHistory.load() }
        plays = (plays + saved).distinct()
    }
    // A song starting: this computer's history, the account history already on screen and Home's
    // Recents row move it to the front at once. They were only refetched on opening a page, so
    // Recents stayed as Home first loaded it until a restart.
    fun notePlayed(song: Song) {
        history = (listOf(song) + history.filterNot { it.videoId == song.videoId }).take(50)
        persistence.saveHistory(history)
        val play = DesktopPlay(song, System.currentTimeMillis())
        plays = (listOf(play) + plays).take(DesktopPlayHistory.KEEP)
        scope.launch(Dispatchers.IO) { playHistory.add(play) }
        if (remoteHistory.isNotEmpty()) remoteHistory = listOf(song) + remoteHistory.filterNot { it.videoId == song.videoId }
        val shelves = (homeState as? UiState.Success)?.data ?: return
        val recents = shelves.indexOfFirst { it.title == YtMusicRepository.RECENT_TITLE }.takeIf { it >= 0 } ?: return
        val item = ShelfItem(
            title = song.title,
            subtitle = song.artist,
            thumbnailUrl = song.thumbnailUrl,
            videoId = song.videoId,
            browseId = null,
            isVideo = song.isVideo,
            albumTitle = song.albumName,
        )
        val shelf = shelves[recents]
        val items = (listOf(item) + shelf.items.filterNot { it.videoId == song.videoId }).take(maxOf(20, shelf.items.size))
        homeState = UiState.Success(shelves.toMutableList().also { it[recents] = shelf.copy(items = items) })
    }
    var likedIds by remember { mutableStateOf(persistence.likedIds()) }
    // In-flight tail of the Liked Music chain; replaced whenever the library is fetched again.
    var likedSyncJob by remember { mutableStateOf<Job?>(null) }
    var dislikedIds by remember { mutableStateOf(persistence.dislikedIds()) }
    val overlays = remember { DesktopOverlays() }
    var downloads by remember { mutableStateOf(persistence.downloads()) }
    var localSongs by remember { mutableStateOf<List<Song>>(emptyList()) }
    // Files read out of files found while a scan runs, null otherwise; and what the last one passed over.
    var localScanProgress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var localSkipped by remember { mutableStateOf<List<DesktopLocalMusic.Skipped>>(emptyList()) }
    var localUnavailable by remember { mutableStateOf<List<java.nio.file.Path>>(emptyList()) }
    val localScanLock = remember { kotlinx.coroutines.sync.Mutex() }
    // Every scan goes through here, so the page's progress and passed-over list are the latest one's.
    suspend fun refreshLocalMusic(full: Boolean = false) = localScanLock.withLock {
        localScanProgress = 0 to 0
        try {
            val result = withContext(Dispatchers.IO) {
                DesktopLocalMusic.scan(full, localSongs) { read, total -> localScanProgress = read to total }
            }
            localSongs = result.songs
            localSkipped = result.skipped
            localUnavailable = result.unavailable
            // Covers known from the download itself are copied in quietly, so they last offline.
            scope.launch { DesktopCoverFinder.keepKnown(result.songs) }
        } finally {
            localScanProgress = null
        }
    }
    val downloadQueue by DesktopDownloadQueue.active.collectAsState()
    val downloadLists by Downloads.library.collections.collectAsState()
    val downloadInProgress = downloadQueue.keys
    // A paused or failed one is not under way: its row offers to go on with it.
    val downloadsUnderWay = remember(downloadQueue) { downloadQueue.filterValues { it.isUnderWay }.keys }
    val files = remember { RefinedFilesState(persistence, scope) }
    var playlists by remember { mutableStateOf(persistence.playlists()) }
    var localMusicRevision by remember { mutableStateOf(0) }
    val identifyDesk = remember { IdentifyDesk(scope) }
    // A song on this PC is known by its path, so everything that names it follows it to a new one.
    val relocateSongs: suspend (Map<Path, Path>) -> Unit = remember { { places ->
        val now = Relocation(places)
        now.songs(downloads).let { if (it !== downloads) { downloads = it; persistence.saveDownloads(it) } }
        localSongs = now.songs(localSongs)
        playlists.map { list -> list.copy(songs = now.songs(list.songs)) }.let { if (it != playlists) { playlists = it; persistence.savePlaylists(it) } }
        now.songs(history).let { if (it !== history) { history = it; persistence.saveHistory(it) } }
        now.songs(liveQueue.songs).let {
            if (it !== liveQueue.songs) {
                liveQueue = liveQueue.copy(songs = it)
                if (!DesktopListenTogether.state.value.inParty) persistence.saveQueue(it)
            }
        }
        preShuffleOrder = preShuffleOrder.map(now::id)
        selectedSong = selectedSong?.let(now::song)
        likedIds.mapTo(LinkedHashSet(), now::id).let { if (it != likedIds) { likedIds = it; persistence.saveLikedIds(it) } }
        dislikedIds.mapTo(LinkedHashSet(), now::id).let { if (it != dislikedIds) { dislikedIds = it; persistence.saveDislikedIds(it) } }
        plays = plays.map { it.copy(song = now.song(it.song)) }
        withContext(Dispatchers.IO) { playHistory.rewrite(now::song); DesktopListeningStats.renamed(now::id) }
        identifyDesk.moved(places)
    } }
    remember {
        DownloadWork(
            scope, { downloads }, { if (it != downloads) { downloads = it; persistence.saveDownloads(it) } }, relocateSongs,
            onFolder = { files.downloadFolder = DesktopDownloadManager.folder(); localMusicRevision++ },
        ).also { files.work = it }
    }
    val metadataStudio = remember {
        MetadataStudio(scope, { downloads }, { localSongs }, { persistence.playlists().flatMap { it.songs } + persistence.history() }, { done, edited ->
            val records = withContext(Dispatchers.IO) { recordsAfter(downloads, done, edited) }
            if (records != downloads) {
                downloads = records
                persistence.saveDownloads(records)
            }
            // Only the songs whose files changed are read again.
            val by = withContext(Dispatchers.IO) { done.associate { it.path.toString().lowercase() to DesktopLocalMusic.songsFrom(listOf(it.path)) } }
            localSongs = localSongs.flatMap { song ->
                val fresh = song.localPath?.lowercase()?.let(by::get) ?: return@flatMap listOf(song)
                listOf(fresh.firstOrNull { it.videoId == song.videoId } ?: song)
            }
        }, relocated = { places ->
            withContext(Dispatchers.IO) { Downloads.library.moved(places) }
            relocateSongs(places)
        }).also { MetadataStudioHost.studio = it }
    }
    var statsRevision by remember { mutableStateOf(0L) }
    var replayPeriod by remember { mutableStateOf(DesktopReplayPeriod.ALL_TIME) }
    val replayHolder = remember { DesktopAccounts.active()?.name.orEmpty() }
    var replaySummary by remember { mutableStateOf(DesktopListeningStats.summary()) }
    var statsCountedSongs by remember { mutableStateOf<Set<String>>(emptySet()) }
    var playlistTarget by remember { mutableStateOf<Song?>(null) }
    // One busy flag and one message for every playlist edit: only one of them can be in flight,
    // because each is driven by a dialog that is modal.
    var playlistBusy by remember { mutableStateOf(false) }
    var playlistError by remember { mutableStateOf<String?>(null) }
    // The album and artist pages the playing track belongs to, looked up while
    // the player is open. Whatever started a track knew its title and artwork
    // but rarely its ids — a home-feed tile carries neither — so without this
    // the credit under the title is not a link at all. Android does the same
    // thing, and for the same reason; see its `links` in MainActivity.
    var trackLinks by remember { mutableStateOf<Song?>(null) }
    // Settings is a modal over whatever page is open, the way Music puts its own preferences in a
    // sheet rather than a navigation destination.
    var autoplay by remember { mutableStateOf(persistence.boolean("autoplay", true)) }
    var dontRepeatSuggestions by remember {
        mutableStateOf(persistence.boolean(KEY_DONT_REPEAT_SUGGESTIONS, false))
    }
    /** Everything AutoPlay has played or offered this run — see [KEY_DONT_REPEAT_SUGGESTIONS]. */
    val sessionSongHistory = remember { mutableListOf<Song>() }
    var filterNonMusicAudio by remember {
        mutableStateOf(persistence.boolean(DesktopLocalMusic.KEY_FILTER_NON_MUSIC_AUDIO, false))
    }
    // The track the queued station was built around, so a top-up is asked for once per song rather
    // than once per recomposition.
    var autoplaySeed by remember { mutableStateOf<String?>(null) }
    var autoplayJob by remember { mutableStateOf<Job?>(null) }
    var automix by remember { mutableStateOf(persistence.boolean("automix", false)) }
    // A manual skip blends into the already-prepared next track over ~15s instead of cutting.
    var automixOnSkip by remember { mutableStateOf(persistence.boolean("automix_on_skip", false)) }
    // Apple-style Automix phrase length in bars: 0 = adaptive (default), 8 or 16 = fixed.
    var automixPhraseBars by remember {
        mutableStateOf(persistence.string("automix_phrase_bars", "0").toIntOrNull()?.let { if (it == 8 || it == 16) it else 0 } ?: 0)
    }
    var automixPerformance by remember {
        mutableStateOf(
            runCatching { AutomixPerformanceMode.valueOf(persistence.string("automix_performance", "BALANCED")) }
                .getOrDefault(AutomixPerformanceMode.BALANCED),
        )
    }
    var shuffle by remember { mutableStateOf(persistence.boolean("shuffle", false)) }
    var repeatMode by remember {
        mutableStateOf(
            runCatching { DesktopRepeatMode.valueOf(persistence.string("repeat_mode", "OFF")) }
                .getOrDefault(DesktopRepeatMode.OFF),
        )
    }
    var playbackSpeed by remember { mutableStateOf(persistence.string("playback_speed", "1.0").toFloatOrNull() ?: 1.0f) }
    var volume by remember { mutableStateOf(persistence.string("volume", "1.0").toFloatOrNull()?.coerceIn(0.0f, 1.0f) ?: 1.0f) }
    var crossfadeSeconds by remember { mutableStateOf(persistence.string("crossfade_seconds", "0").toIntOrNull()?.coerceIn(0, 12) ?: 0) }
    var downloadQuality by remember { mutableStateOf(persistence.string("download_quality", "LOSSLESS")) }
    var trayIconEnabled by remember { mutableStateOf(persistence.boolean("tray_icon", true)) }
    // The three the FFmpeg engine unlocked: none of them could exist while JavaFX owned the decode,
    // because none of them can be done without the samples themselves.
    var spatialAudio by remember { mutableStateOf(persistence.boolean("spatial_audio", false)) }
    var dolbyAtmos by remember { mutableStateOf(persistence.boolean("dolby_atmos", true)) }
    var skipSilence by remember { mutableStateOf(persistence.boolean("skip_silence", false)) }
    var outputPrecision by remember { mutableStateOf(persistence.string("output_precision", "PCM_16")) }
    // The blob backdrop the mesh replaced, kept as an opt-out.
    var legacyMeshGradient by remember { mutableStateOf(persistence.boolean("legacy_mesh_gradient", false)) }
    var animatedCanvas by remember { mutableStateOf(persistence.boolean("animated_canvas", true)) }
    var spotifyCanvasCookie by remember { mutableStateOf(DesktopSpotifyToken.cookie()) }
    // Held here rather than by the Integrations page, so leaving the page does not close the
    // sign-in window.
    var spotifySignInJob by remember { mutableStateOf<Job?>(null) }
    var spotifySignInError by remember { mutableStateOf<String?>(null) }
    var showNerdStats by remember { mutableStateOf(persistence.boolean("show_nerd_stats", true)) }
    var syncedLyrics by remember {
        mutableStateOf(persistence.boolean(DesktopLyricsClient.KEY_SYNCED_LYRICS, true))
    }
    var lyricsBlur by remember {
        mutableStateOf(persistence.boolean(DesktopLyricsClient.KEY_LYRICS_BLUR, true))
    }
    var prioritizeSyllables by remember {
        mutableStateOf(persistence.boolean(DesktopLyricsClient.KEY_PRIORITIZE_SYLLABLES, false))
    }
    var lyricsOrder by remember { mutableStateOf(persistence.lyricsSourceOrder()) }
    var lyricsOn by remember { mutableStateOf(persistence.lyricsEnabledSources()) }
    var fullBleedArtwork by remember { mutableStateOf(persistence.boolean("full_bleed_artwork", false)) }
    var accounts by remember { mutableStateOf(DesktopAccounts.accounts()) }
    var activeAccountId by remember { mutableStateOf(DesktopAccounts.activeAccountId()) }
    var activeProfileId by remember { mutableStateOf(DesktopAccounts.activeProfileId()) }
    var signInBusy by remember { mutableStateOf<String?>(null) }
    var signInError by remember { mutableStateOf<String?>(null) }
    var webSignInJob by remember { mutableStateOf<Job?>(null) }
    val activeAccount = accounts.firstOrNull { it.accountId == activeAccountId } ?: accounts.firstOrNull()
    // The account's own library, fetched once a session is in force.
    var libraryState by remember { mutableStateOf<UiState<LibraryPage>>(UiState.Loading) }
    // Whether YouTube is actually accepting the session, which is not the same as having an account
    // saved.
    var youtubeSignedIn by remember { mutableStateOf(false) }
    // Set by an edit that the library feed has not caught up with yet.
    var libraryStale by remember { mutableStateOf(false) }
    // Bumped when the session changes underneath, so the loader below re-runs without anything it
    // is keyed on having to change to something and back.
    var sessionRevision by remember { mutableStateOf(0) }
    // Read off the library rather than fetched again: the Playlists shelf is the same feed the
    // picker wants, minus the entries no edit can be aimed at.
    val accountPlaylists = remember(libraryState) {
        (libraryState as? UiState.Success)?.data?.shelves
            ?.firstOrNull { it.title == PLAYLISTS_SHELF }
            ?.items
            ?.let(DesktopSearchClient::userPlaylists)
            .orEmpty()
    }
    // The add-to-playlist dialog intentionally keeps only playlists owned by the account. The
    // sidebar is a library browser instead, so it shows the complete paged shelf: owned, saved,
    // and YouTube's built-in playlists such as Liked Music.
    val sidebarAccountPlaylists = remember(libraryState) {
        (libraryState as? UiState.Success)?.data?.shelves
            ?.firstOrNull { it.title == PLAYLISTS_SHELF }
            ?.items
            ?.filter { it.browseId != null }
            .orEmpty()
    }

    fun reloadLibrary() {
        libraryState = UiState.Loading
        sessionRevision++
    }

    /** Edits the Playlists shelf in place, without re-fetching it. */
    fun editPlaylistShelf(edit: (List<ShelfItem>) -> List<ShelfItem>) {
        val page = (libraryState as? UiState.Success)?.data ?: return
        val index = page.shelves.indexOfFirst { it.title == PLAYLISTS_SHELF }
        val shelves = if (index >= 0) {
            page.shelves.toMutableList().apply {
                this[index] = this[index].copy(items = edit(this[index].items))
            }
        } else {
            // A fresh account has no Playlists shelf at all, and it is exactly the account most
            // likely to be making its first one.
            val items = edit(emptyList())
            if (items.isEmpty()) return
            listOf(HomeShelf(PLAYLISTS_SHELF, items)) + page.shelves
        }
        libraryState = UiState.Success(page.copy(shelves = shelves.toList()))
    }

    // Whoever was signed in last is signed in again, before anything asks YouTube for something
    // that depends on it.
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { DesktopAccounts.activate() }
        sessionRevision++
    }
    var audioQuality by remember { mutableStateOf(persistence.audioQuality()) }
    var sourceConfigs by remember { mutableStateOf(persistence.sourceConfigs()) }
    var sourceStatus by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    val youtubeSourceEnabled = sourceConfigs.any {
        it.kind == DesktopSourceKind.YOUTUBE && it.enabled
    }
    val sleepTimerMinutes by DesktopSleepTimer.minutes.collectAsState()
    val sleepAfterTrack by DesktopSleepTimer.afterTrack.collectAsState()
    var sleepTimerTick by remember { mutableStateOf(0L) }
    LaunchedEffect(sleepTimerMinutes) {
        while (sleepTimerMinutes != null && currentCoroutineContext().isActive) {
            delay(1_000L)
            sleepTimerTick++
        }
    }
    val sleepRemainingMs = remember(sleepTimerMinutes, sleepTimerTick) {
        DesktopSleepTimer.remainingMs()
    }
    var openedCollection by remember { mutableStateOf<DesktopCollection?>(null) }
    var collectionLoadingMore by remember { mutableStateOf(false) }
    var collectionError by remember { mutableStateOf<String?>(null) }
    var collectionReloads by remember { mutableStateOf(0) }
    // The artist page is its own destination rather than a collection with a different header.
    var openedArtist by remember { mutableStateOf<DesktopArtistTarget?>(null) }
    var fillQueueJob by remember { mutableStateOf<Job?>(null) }
    val collectionViews = remember { PageMemory(::CollectionView) }
    val artistViews = remember { PageMemory(::ArtistView) }
    var artistState by remember { mutableStateOf<UiState<ArtistPage>>(UiState.Loading) }
    var artistReloads by remember { mutableStateOf(0) }

    fun canonicalSong(song: Song): Song {
        val homeSong = (homeState as? UiState.Success)?.data.orEmpty()
            .asSequence()
            .flatMap { it.items.asSequence() }
            .filter { it.videoId == song.videoId }
            .map(ShelfItem::toSong)
            .firstOrNull()
        return if (homeSong != null && song.artist.isUnknownArtist()) {
            song.copy(
                artist = homeSong.artist,
                durationText = song.durationText ?: homeSong.durationText,
                thumbnailUrl = song.thumbnailUrl ?: homeSong.thumbnailUrl,
            )
        } else {
            song
        }
    }

    lateinit var startSong: (Song, Boolean) -> Unit
    lateinit var playbackEngine: DesktopPlaybackEngine

    fun saveQueue() {
        // A party queue is temporary. The phone keeps the listener's own queue aside and so does
        // desktop; never let a shared running order overwrite the queue restored after leaving or
        // after a process restart.
        if (DesktopListenTogether.state.value.inParty) return
        persistence.saveQueue(liveQueue.songs)
        persistence.saveString("queue_index", liveQueue.index.toString())
    }

    /** Opens whatever the queue is currently pointing at. */
    fun playCurrent(startPlaying: Boolean = true) {
        val song = liveQueue.current ?: return
        selectedSong = song
        saveQueue()
        notePlayed(song)
        playbackEngine.load(song, startPlaying)
        partySyncHolder[0]?.onLocalIntent(song.videoId)
        scope.launch { DesktopScrobbling.updateNowPlaying(song) }
    }

    fun partyTrackChangeBlocked(): Boolean {
        if (!DesktopListenTogether.state.value.controlsLocked) return false
        DesktopPlayerHost.showMessage("Only the party host can change playback")
        return true
    }

    /**
     * The phone's party queue for a track picked here: that track, then what the party's members
     * queued by hand. Never the album around it, and never the last track's AutoPlay — the party
     * shares one running order, and the phone builds it exactly this way.
     */
    fun partyPlaybackQueue(tapped: Song): List<Song> {
        val party = DesktopListenTogether.state.value
        val upcoming = partyUpcomingAfter(party.queue, party.playback, party.playback.track?.videoId)
        return QueueTimeline.buildPartyPlaybackQueue(
            tapped,
            tapped.queueSource(),
            DesktopQueue.adopt(liveQueue.upcoming, upcoming.map { it.toDesktopSong() }),
        )
    }

    /** A song played on its own — from a search row, a shelf card, history. */
    fun playSong(song: Song, startPlaying: Boolean = true, source: DesktopQueueSource? = null) {
        if (partyTrackChangeBlocked()) return
        val tapped = canonicalSong(song).withSource(source)
        val songs = if (DesktopListenTogether.state.value.inParty) {
            partyPlaybackQueue(tapped)
        } else {
            // The phone's one-off queue: the song, then whatever the listener had queued by hand.
            QueueTimeline.buildOneOffQueue(liveQueue.songs, liveQueue.index, tapped, tapped.queueSource())
        }
        liveQueue = DesktopQueue(songs, index = 0)
        preShuffleOrder = emptyList()
        playCurrent(startPlaying)
    }

    /** Opens the Spotify sign-in window for an `sp_dc`, or closes the one already open. */
    fun signInToSpotify() {
        spotifySignInJob?.let {
            it.cancel()
            return
        }
        spotifySignInError = null
        spotifySignInJob = scope.launch {
            try {
                val cookie = DesktopWebSignIn.captureSpotify()
                DesktopSpotifyToken.setCookie(cookie)
                spotifyCanvasCookie = cookie
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                DesktopTrackLog.log("sign-in: Spotify failed: ${failure.message}")
                spotifySignInError = failure.message ?: "Could not complete the Spotify sign-in."
            } finally {
                spotifySignInJob = null
            }
        }
    }

    /** Takes a captured cookie all the way to a saved account. */
    suspend fun signIn(cookie: String, label: String, sourceProfile: String? = null) {
        signInError = null
        signInBusy = label
        try {
            val scope = withContext(Dispatchers.IO) { DesktopYouTubeSession.adoptSessionScope(cookie) }
            if (scope == null) {
                signInError = "$label is not signed in to YouTube Music."
                return
            }
            DesktopYouTubeAuth.adopt(scope)
            // Asked with the session in force, so they describe the account that was just captured
            // rather than nobody in particular.
            val details = DesktopSearchClient.accountMenu().getOrNull()?.let(DesktopAccountParser::account)
            val channels = DesktopSearchClient.accountsList().getOrNull()
                ?.let(DesktopAccountParser::channels)
                .orEmpty()
            // Off the UI thread: saving reaches the platform keyring over D-Bus, and a blocking
            // call to another process is not something to do on the thread that is drawing.
            withContext(Dispatchers.IO) { DesktopAccounts.save(cookie, scope, details, channels, sourceProfile) }
            accounts = withContext(Dispatchers.IO) { DesktopAccounts.accounts() }
            activeAccountId = DesktopAccounts.activeAccountId()
            activeProfileId = DesktopAccounts.activeProfileId()
            overlays.signIn = false
            overlays.accounts = false
        } finally {
            signInBusy = null
        }
    }

    fun playSongs(songs: List<Song>, startIndex: Int = 0, source: DesktopQueueSource? = null) {
        // A Spotify playlist's rows still being matched to YouTube Music, or with no match, have
        // nothing to play: they stay out of the queue, and the pick moves to the next playable row.
        val resolved = songs.withIndex().filterNot { it.value.isUnresolvedSpotify }
        if (resolved.isEmpty()) return
        if (partyTrackChangeBlocked()) return
        val playable = resolved.map { canonicalSong(it.value).withSource(source) }
        // Past the end still means the last row, as the clamp here always did.
        val at = resolved.indexOfFirst { it.index >= startIndex }.takeIf { it >= 0 } ?: resolved.lastIndex
        if (DesktopListenTogether.state.value.inParty) {
            liveQueue = DesktopQueue(partyPlaybackQueue(playable[at]), index = 0)
            preShuffleOrder = emptyList()
            playCurrent()
            return
        }
        // The phone's context queue: the album up to the pick, the pick, what the listener had
        // queued by hand, then the rest of the album.
        val built = QueueTimeline.buildContextQueue(
            currentTimeline = liveQueue.songs,
            currentIndex = liveQueue.index,
            newContextSongs = playable,
            selectedIndex = at,
            contextSource = playable[at].queueSource(),
        )
        liveQueue = if (shuffle) {
            DesktopQueue.shuffledStartingAt(built.timeline, built.startIndex)
        } else {
            // Keep the complete queue so Previous can navigate to the tracks before the selected one.
            DesktopQueue.startingAt(built.timeline, built.startIndex)
        }
        preShuffleOrder = if (shuffle) built.timeline.map(DesktopQueue::orderKey) else emptyList()
        playCurrent()
    }

    /** Moves within the queue, dropping whatever a forward jump passed over. */
    fun playQueueIndex(target: Int) {
        if (target !in liveQueue.songs.indices) return
        if (partyTrackChangeBlocked()) return
        liveQueue = liveQueue.jumpTo(target)
        playCurrent()
    }

    fun cycleSleepTimer() {
        when {
            sleepAfterTrack -> DesktopSleepTimer.cancel()
            sleepTimerMinutes == null -> DesktopSleepTimer.start(DesktopSleepTimer.presets.first())
            sleepTimerMinutes == DesktopSleepTimer.presets.last() -> DesktopSleepTimer.startAfterTrack()
            else -> {
                val current = DesktopSleepTimer.presets.indexOf(sleepTimerMinutes)
                DesktopSleepTimer.start(DesktopSleepTimer.presets.getOrElse(current + 1) { DesktopSleepTimer.presets.last() })
            }
        }
    }
    startSong = ::playSong

    /** Applies a rating locally and carries it to the account. */
    fun rate(song: Song, status: LikeStatus) {
        likedIds = if (status == LikeStatus.LIKE) likedIds + song.videoId else likedIds - song.videoId
        dislikedIds = if (status == LikeStatus.DISLIKE) {
            dislikedIds + song.videoId
        } else {
            dislikedIds - song.videoId
        }
        persistence.saveLikedIds(likedIds)
        persistence.saveDislikedIds(dislikedIds)
        scope.launch {
            DesktopSearchClient.rate(song.videoId, status)
                .onFailure { DesktopTrackLog.log("youtube: rating ${song.videoId} failed: ${it.message}") }
        }
    }

    fun toggleLike(song: Song) =
        rate(song, if (song.videoId in likedIds) LikeStatus.INDIFFERENT else LikeStatus.LIKE)

    fun toggleDislike(song: Song) =
        rate(song, if (song.videoId in dislikedIds) LikeStatus.INDIFFERENT else LikeStatus.DISLIKE)

    /** The origin the live queue is carrying, for anything appended to it. */
    fun currentQueueSource(): DesktopQueueSource? = liveQueue.current?.playbackSource?.let {
        DesktopQueueSource(
            it,
            liveQueue.current?.playbackSourceType ?: PlaybackSourceType.QUEUE,
            liveQueue.current?.playbackSourceId,
        )
    }

    /**
     * Queues a track by hand, into the listener's own section — "Play next" at its head, "Add to
     * queue" at its end, above the album and AutoPlay either way. In a party, held to the same
     * twenty-five upcoming songs the phone and the server allow.
     */
    fun enqueue(song: Song, next: Boolean) {
        val party = DesktopListenTogether.state.value
        if (party.controlsLocked) return
        if (party.inParty && liveQueue.upcoming.size >= DesktopPartySync.MAX_PARTY_UPCOMING_QUEUE) {
            DesktopPlayerHost.showMessage(
                "Queue is full (maximum ${DesktopPartySync.MAX_PARTY_UPCOMING_QUEUE} songs in party)",
            )
            return
        }
        val queued = canonicalSong(song).copy(radioName = liveQueue.current?.radioName)
            .withSource(currentQueueSource())
        liveQueue = liveQueue.enqueue(queued, playNext = next)
        saveQueue()
        partySyncHolder[0]?.onLocalIntent()
    }

    /** Slots a track in right after the one playing. */
    fun playNext(song: Song) = enqueue(song, next = true)

    /** Puts a track at the end of what the listener queued — not the end of the queue. */
    fun addToQueue(song: Song) = enqueue(song, next = false)

    /** Starts the station YouTube Music builds around one track. */
    fun startRadio(song: Song) {
        if (partyTrackChangeBlocked()) return
        val seed = canonicalSong(song).copy(radioName = song.title)
        scope.launch {
            // AutoPlay's section behind the seed, as the phone queues a station — which is also
            // what lets a party share it: a context tail is never published.
            val related = DesktopAutoplay.tracksFor(listOf(seed), seed, INITIAL_RADIO_TRACKS)
                .getOrNull()
                .orEmpty()
            if (related.isEmpty()) {
                DesktopTrackLog.log("radio: nothing to build a station on for '${song.title}'")
                return@launch
            }
            if (partyTrackChangeBlocked()) return@launch
            if (liveQueue.current?.videoId == seed.videoId) {
                liveQueue = DesktopQueue(listOf(liveQueue.current!!) + related, index = 0)
                saveQueue()
                partySyncHolder[0]?.onLocalIntent()
            } else {
                val station = listOf(seed.asQueueEntry(QueueTier.CONTEXT)) + related
                liveQueue = if (shuffle) DesktopQueue.shuffledStartingAt(station, 0) else DesktopQueue(station, 0)
                preShuffleOrder = if (shuffle) station.map(DesktopQueue::orderKey) else emptyList()
                playCurrent()
            }
            DesktopTrackLog.log("radio: started a station on '${song.title}' with ${related.size} tracks")
        }
    }

    /**
     * Opens an album or playlist in place of whatever page was open. The page it replaces is kept
     * in the history, not underneath: an artist page left standing under an album would be drawn
     * over it, which is how an album opened from an artist once went nowhere.
     */
    fun showCollection(collection: DesktopCollection) {
        openedArtist = null
        overlays.replay = false
        overlays.settingsPage = null
        collectionError = null
        openedCollection = collection
    }

    fun localPlaylistCollection(playlist: DesktopPlaylist) = DesktopCollection(
        browseId = playlist.id,
        title = playlist.title,
        subtitle = "Playlist • ${playlist.songs.size} songs",
        thumbnailUrl = playlist.songs.firstOrNull()?.thumbnailUrl,
        type = BrowseType.PLAYLIST,
        songs = playlist.songs,
        owned = true,
        localPlaylist = true,
    )

    fun openPlaylist(playlist: DesktopPlaylist) {
        showCollection(localPlaylistCollection(playlist))
    }

    /**
     * Opens an album or playlist by id straight away, with a loader where the tracks go, the way an
     * artist's page opens — rather than leaving the click with nothing to show until YouTube answers.
     * [fallback] is what the card that was clicked already knew.
     */
    fun openCollection(browseId: String, fallback: BrowseItem? = null) {
        if (browseId.startsWith(LOCAL_PLAYLIST_PREFIX) || playlists.any { it.id == browseId }) {
            playlists.firstOrNull { it.id == browseId.removePrefix(LOCAL_PLAYLIST_PREFIX) }?.let(::openPlaylist)
            return
        }
        val current = openedCollection
        if (current?.browseId == browseId && !current.loading) {
            showCollection(current)
            return
        }
        showCollection(
            DesktopCollection(
                browseId = browseId,
                title = fallback?.title.orEmpty(),
                subtitle = fallback?.subtitle.orEmpty(),
                thumbnailUrl = fallback?.thumbnailUrl,
                type = fallback?.type?.takeIf { it != BrowseType.OTHER } ?: browseTypeOf(browseId),
                songs = emptyList(),
                loading = true,
            ),
        )
        collectionReloads++
    }

    // Keyed on the id, so a second page opened before the first answered cancels the first rather
    // than racing it; and a loading page restored by Back fetches again.
    LaunchedEffect(openedCollection?.browseId, openedCollection?.loading, collectionReloads) {
        val pending = openedCollection
            ?.takeIf { it.loading && !it.browseId.startsWith(SPOTIFY_PAGE_PREFIX) }
            ?: return@LaunchedEffect
        collectionError = null
        DesktopSearchClient.browse(
            browseId = pending.browseId,
            fallback = BrowseItem(
                browseId = pending.browseId,
                title = pending.title,
                subtitle = pending.subtitle,
                thumbnailUrl = pending.thumbnailUrl,
                type = pending.type,
            ),
        ).fold(
            onSuccess = { loaded ->
                if (openedCollection?.browseId == pending.browseId) openedCollection = loaded
            },
            onFailure = { collectionError = it.message ?: "Could not open ${pending.title.ifBlank { "this page" }}" },
        )
    }

    // A Spotify playlist: its tracks, then each one's YouTube Music match. Keyed like the browse
    // above, so opening another page cancels it, and Back to a page left half matched (or Retry
    // on one that failed) reads it again.
    LaunchedEffect(openedCollection?.browseId, collectionReloads) {
        val page = openedCollection?.takeIf { it.browseId.startsWith(SPOTIFY_PAGE_PREFIX) }
            ?: return@LaunchedEffect
        if (!page.loading && page.songs.none { it.isMatchPending }) return@LaunchedEffect
        collectionError = null
        fun update(change: (DesktopCollection) -> DesktopCollection) {
            openedCollection?.takeIf { it.browseId == page.browseId }?.let { openedCollection = change(it) }
        }
        runCatching { loadSpotifyPlaylist(page.browseId.removePrefix(SPOTIFY_PAGE_PREFIX), ::update) }
            .onFailure { failure ->
                if (failure is kotlinx.coroutines.CancellationException) throw failure
                DesktopTrackLog.log("spotify: playlist ${page.title} failed: ${failure.message}")
                collectionError = failure.message ?: "Could not open ${page.title}"
                // The error page stands in for the list only while there is no list.
                update { if (it.songs.isEmpty()) it.copy(loading = true) else it }
            }
    }

    fun openAlbum(browseId: String) = openCollection(browseId)

    /** Copies the track's YouTube Music link. */
    fun shareSong(song: Song) {
        DesktopExternalLinks.copy("https://music.youtube.com/watch?v=${song.videoId}")
        DesktopTrackLog.log("copied a link to '${song.title}'")
    }

    /**
     * The link YouTube Music's own overflow shares for a release, built from the browse id rather
     * than fetched — nothing about it depends on the tracks or the account. Albums and playlists
     * only: an artist's is a channel link, not a release.
     */
    fun shareCollection(collection: DesktopCollection) {
        if (collection.localPlaylist) {
            DesktopExternalLinks.copy(buildString {
                appendLine(collection.title)
                collection.songs.forEach { song -> appendLine("${song.title} – ${song.artist}") }
            })
            return
        }
        val id = collection.browseId
        val url = when (collection.type) {
            BrowseType.PLAYLIST -> "https://music.youtube.com/playlist?list=${id.removePrefix("VL")}"
            BrowseType.ALBUM -> "https://music.youtube.com/browse/$id"
            else -> return
        }
        DesktopExternalLinks.copy(url)
        DesktopTrackLog.log("copied a link to '${collection.title}'")
    }

    fun downloadSong(song: Song) {
        // A second tap on something already queued or running calls it off.
        when (downloadQueue[song.videoId]?.state) {
            null -> Unit
            is DesktopDownloadState.Paused, is DesktopDownloadState.Failed -> return DesktopDownloadQueue.retry(song.videoId)
            else -> return DesktopDownloadQueue.cancel(song.videoId)
        }
        if (song.videoId in downloads.map(Song::videoId) || song.localPath != null) return
        DesktopDownloadQueue.enqueue(song)
    }

    /** Files that songs other than [ids] are kept in: with a single library two rows can share one. */
    fun filesOfOthers(ids: Set<String>): Set<String> = downloads.filterNot { it.videoId in ids }.mapNotNullTo(HashSet()) { it.localPath?.lowercase() }

    /** Deletes the file a download saved and forgets the record. */
    fun removeDownload(song: Song) {
        scope.launch {
            withContext(Dispatchers.IO) { DesktopDownloadManager.delete(song, filesOfOthers(setOf(song.videoId))) }
            downloads = downloads.filterNot { it.videoId == song.videoId }
            persistence.saveDownloads(downloads)
        }
    }

    /** As above for many at once: one pass over the files, then one save. */
    fun removeDownloads(songs: List<Song>) {
        scope.launch {
            val gone = withContext(Dispatchers.IO) { DesktopDownloadManager.deleteAll(songs, filesOfOthers(songs.mapTo(HashSet()) { it.videoId })) }.mapTo(HashSet()) { it.videoId }
            downloads = downloads.filterNot { it.videoId in gone }
            persistence.saveDownloads(downloads)
            val kept = songs.count { it.videoId !in gone }
            if (kept > 0) BrioNotices.say(DesktopStrings["d_not_removed", "Could not remove %s. The drive may be away, or the file in use."].format(songCount(kept)))
        }
    }

    /** Everything on a page, in the order it is listed. */
    fun downloadAll(songs: List<Song>) {
        val have = downloads.map(Song::videoId).toSet()
        DesktopDownloadQueue.enqueueAll(
            songs.filterNot { it.videoId in have || it.localPath != null || it.isUnresolvedSpotify },
        )
    }

    /** Keeps a station queued ahead of whatever is playing. */

    /**
     * How many AutoPlay tracks the party already has waiting after [videoId], or null outside a
     * party or while its queue does not hold that track yet.
     */
    fun partyAutoplayWaiting(party: DesktopListenTogether.State, videoId: String): Int? {
        if (!party.inParty) return null
        if (partyQueueIndexOf(party.queue, party.playback, videoId) < 0) return null
        return partyUpcomingAfter(party.queue, party.playback, videoId).count { it.fromAutoplay }
    }

    /**
     * Sends [suggestions] to the party and waits for them to come back; the phone's
     * `topUpPartyAutoplay`.
     *
     * Serialised, and the send-and-wait not cancellable, because a track change cancels the load in
     * flight and starts another: the second used to read the party before the first batch had
     * echoed, find nothing waiting, and send the same station again — every suggestion twice, on
     * every device. Holding the lock until the echo means the next top-up reads a queue that
     * already has these in it, and filters against it.
     */
    suspend fun topUpPartyAutoplay(currentId: String, suggestions: List<Song>): Boolean =
        partyAutoplayLock.withLock {
            withContext(NonCancellable) {
                val party = DesktopListenTogether.state.value
                val waiting = partyUpcomingAfter(party.queue, party.playback, currentId)
                val waitingIds = waiting.mapTo(HashSet()) { it.videoId }
                val room = MAX_QUEUED_AUTOPLAY - waiting.count { it.fromAutoplay }
                val fresh = suggestions.filterNot { it.videoId in waitingIds }.take(room.coerceAtLeast(0))
                if (fresh.isEmpty()) return@withContext true
                DesktopListenTogether.queueAdd(fresh.map { it.toPartyTrack(0L) })
                val added = fresh.first().videoId
                withTimeoutOrNull(PARTY_AUTOPLAY_ECHO_TIMEOUT_MS) {
                    DesktopListenTogether.state.first { state -> state.queue.items.any { it.videoId == added } }
                } != null
            }
        }

    fun loadAutoplaySongs(playFirst: Boolean = false) {
        val current = selectedSong ?: return
        val party = DesktopListenTogether.state.value
        if (!DesktopAutoplay.enabled(party, autoplay) ||
            repeatMode == DesktopRepeatMode.ALL ||
            (party.inParty && DesktopAutoplay.supplierId(party) != party.you?.memberId)
        ) return

        if (dontRepeatSuggestions) sessionSongHistory += current

        // In a party the server's queue is the one being topped up, and this computer's copy of it
        // lags by however long reconcile is held off. Counted from the copy, a batch that had
        // already landed read as missing and the same station went out again.
        val queued = partyAutoplayWaiting(party, current.videoId)
            ?: liveQueue.songs.drop(liveQueue.index + 1).count { it.fromAutoplay }
        val needed = MAX_QUEUED_AUTOPLAY - queued
        if (needed <= 0 && !playFirst) return
        // One request per seed.
        if (!playFirst && autoplaySeed == current.videoId) return
        autoplaySeed = current.videoId

        autoplayJob?.cancel()
        autoplayJob = scope.launch {
            var remaining = needed.coerceAtLeast(1)
            var emptyRefreshesRemaining = 1
            while (isActive) {
                DesktopTrackLog.log("autoplay: building a station from '${current.title}'")
                val at = liveQueue.songs.size
                // What the queue holds — the party's too — plus everything this session has
                // already offered.
                val partyQueue = DesktopListenTogether.state.value
                    .takeIf { it.inParty }?.queue?.items.orEmpty().map { it.toDesktopSong() }
                val suggestions = DesktopAutoplay.tracksFor(
                    existing = if (dontRepeatSuggestions) {
                        liveQueue.songs + partyQueue + sessionSongHistory
                    } else {
                        liveQueue.songs + partyQueue
                    },
                    seedSong = current,
                    limit = remaining,
                ).getOrElse { failure ->
                    DesktopTrackLog.log("autoplay: could not build a station: ${failure.message}")
                    emptyList()
                }
                // The listener may have moved on while the station was being fetched; appending
                // then would attach it to the wrong seed.
                val latestParty = DesktopListenTogether.state.value
                if (selectedSong?.videoId != current.videoId ||
                    !DesktopAutoplay.enabled(latestParty, autoplay) ||
                    (latestParty.inParty && DesktopAutoplay.supplierId(latestParty) != latestParty.you?.memberId)
                ) return@launch
                if (suggestions.isEmpty()) {
                    DesktopTrackLog.log("autoplay: no station came back for '${current.title}'")
                    // Match the phone's bounded recovery: retry once after a short delay, but only
                    // while the current track genuinely has no tail to play next.
                    if (liveQueue.index < 0 || liveQueue.index != liveQueue.songs.lastIndex) return@launch
                    if (emptyRefreshesRemaining-- <= 0) return@launch
                    delay(AUTOPLAY_EMPTY_REFRESH_DELAY_MS)
                    remaining = MAX_QUEUED_AUTOPLAY
                    continue
                }
                // The station carries on from what was playing, so it keeps that queue's origin —
                // Android holds the source on every queue item, not just the ones picked by hand.
                val inherited = current.playbackSource?.let {
                    DesktopQueueSource(it, current.playbackSourceType ?: PlaybackSourceType.QUEUE, current.playbackSourceId)
                }
                val queuedSuggestions = suggestions.map { it.withSource(inherited) }
                if (latestParty.inParty) {
                    // Match the phone: the server owns the party queue. Do not mutate this one
                    // device first; queueAdd is echoed back and all members apply it atomically.
                    val landed = topUpPartyAutoplay(current.videoId, queuedSuggestions)
                    if (!landed) {
                        autoplaySeed = null
                        DesktopTrackLog.log("autoplay: party refused the queue top-up; retry is armed")
                        return@launch
                    }
                    if (playFirst) DesktopListenTogether.next()
                } else {
                    liveQueue = liveQueue.append(queuedSuggestions)
                    saveQueue()
                    // The mix continues from where it was added rather than starting a queue of
                    // its own.
                    if (playFirst) playQueueIndex(at)
                }
                if (dontRepeatSuggestions) sessionSongHistory += suggestions
                DesktopTrackLog.log(
                    "autoplay: queued ${suggestions.size} after '${current.title}'",
                )
                return@launch
            }
        }
    }

    /**
     * Turning AutoPlay on or off, and what that does to the queue.
     *
     * Android runs one path for this — `toggleAutoplayFromNotification` — whether the switch was
     * thrown in the player or anywhere else, and it does more than set a flag. Off drops the
     * suggestions it had already queued, because switching it off is the listener saying they do
     * not want them. On clears the seed first, so the station is fetched again for the track
     * already playing rather than being refused as one this seed has been loaded for.
     */
    fun setAutoplay(enabled: Boolean) {
        if (DesktopListenTogether.state.value.controlsLocked) return
        autoplay = enabled
        persistence.saveBoolean("autoplay", enabled)
        autoplayJob?.cancel()
        autoplayJob = null
        autoplaySeed = null
        if (DesktopListenTogether.state.value.inParty) {
            // As on the phone, the server owns the effective setting and queue while connected.
            // Keep the personal preference for after leaving, but do not trim or top up this one
            // device ahead of the server's state broadcast.
            DesktopListenTogether.setAutoplay(enabled)
            return
        }
        if (enabled) {
            loadAutoplaySongs()
        } else {
            val trimmed = liveQueue.withoutAutoplay()
            if (trimmed !== liveQueue) {
                liveQueue = trimmed
                saveQueue()
            }
        }
    }

    fun playNext() {
        if (DesktopListenTogether.state.value.controlsLocked) return
        // Automix on skip: when enabled and the next deck is already prepared, blend into it over a
        // short crossfade instead of cutting. The blend's own hand-off advances the queue, so a
        // successful mix returns here without touching liveQueue; anything else falls through to the
        // ordinary skip below.
        if (automixOnSkip && repeatMode != DesktopRepeatMode.ONE) {
            val currentId = selectedSong?.videoId
            val upcoming = currentId?.let {
                liveQueue.followingFor(it, repeatAll = repeatMode == DesktopRepeatMode.ALL)
            }
            if (upcoming != null && playbackEngine.beginSkipMix(upcoming.videoId, SKIP_MIX_ON_SKIP_SECONDS)) {
                return
            }
        }
        when {
            liveQueue.hasNext -> {
                liveQueue = liveQueue.next()
                playCurrent()
            }
            repeatMode == DesktopRepeatMode.ALL && liveQueue.songs.isNotEmpty() -> {
                liveQueue = liveQueue.copy(index = 0)
                playCurrent()
            }
            DesktopAutoplay.enabled(DesktopListenTogether.state.value, autoplay) ->
                loadAutoplaySongs(playFirst = true)
        }
    }

    fun playPrevious() {
        if (DesktopListenTogether.state.value.controlsLocked) return
        val positionMs = playbackEngine.state.value.positionMs

        // After 10 seconds, Previous restarts the current song.
        if (positionMs > BACK_RESTARTS_AFTER_MS) {
            if (DesktopNowPlayingStyle.style.value == DesktopPlayerStyle.REEL_TO_REEL ||
                DesktopNowPlayingStyle.style.value == DesktopPlayerStyle.CASSETTE) {
                selectedSong?.let { reelRestarts.tryEmit(ReelRestart(it.queueEntryId ?: it.videoId, positionMs)) }
            }
            playbackEngine.seekTo(0L)
            partySyncHolder[0]?.onLocalIntent()
            return
        }

        // Within 10 seconds, Previous goes to the previous song in queue.
        if (!liveQueue.hasPrevious) return
        liveQueue = liveQueue.previous()
        playCurrent()
    }

    /**
     * Shuffle rearranges the queue rather than switching playback to a hidden random order, so what
     * the queue shows stays what plays.
     */
    fun setShuffle(enabled: Boolean) {
        if (DesktopListenTogether.state.value.controlsLocked) return
        shuffle = enabled
        persistence.saveBoolean("shuffle", enabled)
        liveQueue = if (enabled) {
            preShuffleOrder = liveQueue.orderKeys()
            liveQueue.shuffledAhead()
        } else {
            liveQueue.inOrderOf(preShuffleOrder).also { preShuffleOrder = emptyList() }
        }
        saveQueue()
        partySyncHolder[0]?.onLocalIntent()
    }

    fun closePlaylistDialogs() {
        overlays.playlistDialog = false
        playlistTarget = null
        overlays.rename = false
        overlays.delete = false
        overlays.reorder = false
        playlistError = null
        playlistBusy = false
    }

    /** Creates a playlist — on the account when there is one, otherwise here. */
    fun createPlaylist(title: String, privacy: PlaylistPrivacy) {
        val name = title.trim()
        if (name.isBlank()) return
        val seed = playlistTarget
        // A track from another source cannot go in an account playlist, so the playlist made to
        // hold it is one kept here.
        if (!DesktopYouTubeAuth.isSignedIn || (seed != null && !DesktopSearchClient.isVideoId(seed.videoId))) {
            playlists = playlists + DesktopPlaylist(title = name, songs = listOfNotNull(seed))
            persistence.savePlaylists(playlists)
            closePlaylistDialogs()
            return
        }
        playlistBusy = true
        playlistError = null
        scope.launch {
            DesktopSearchClient.createPlaylist(name, privacy, listOfNotNull(seed?.videoId))
                .onSuccess { playlistId ->
                    closePlaylistDialogs()
                    editPlaylistShelf { items ->
                        val card = ShelfItem(
                            title = name,
                            // Only what this request itself establishes: an unseeded playlist gets
                            // a card of just its name rather than a guess at what the feed will
                            // call it.
                            subtitle = if (seed != null) "1 song" else "",
                            thumbnailUrl = seed?.thumbnailUrl,
                            videoId = null,
                            browseId = "VL$playlistId",
                        )
                        // Leads the shelf because it is the newest, which is the order the feed
                        // itself comes in.
                        listOf(card) + items.filterNot { it.browseId == card.browseId }
                    }
                    libraryStale = true
                }
                .onFailure {
                    playlistBusy = false
                    playlistError = it.message ?: "Could not create the playlist"
                }
        }
    }

    fun replaceLocalPlaylist(id: String, replacement: DesktopPlaylist?): Boolean {
        if (playlists.none { it.id == id }) return false
        val updated = playlists.mapNotNull { if (it.id == id) replacement else it }
        return runCatching { persistence.savePlaylists(updated) }.fold(
            onSuccess = {
                playlists = updated
                if (openedCollection?.browseId == id && openedCollection?.localPlaylist == true) {
                    openedCollection = replacement?.let(::localPlaylistCollection)
                }
                true
            },
            onFailure = {
                playlistError = "Could not save the playlist"
                false
            },
        )
    }

    /**
     * Keeps an imported Spotify playlist where the phone does: on the account when signed in,
     * otherwise on this computer, which is also the fallback if the account refuses it. Returns a
     * note only for that fallback.
     */
    suspend fun importSpotifyPlaylist(title: String, songs: List<Song>): String? {
        val signedIn = DesktopYouTubeAuth.isSignedIn
        if (signedIn) {
            val created = DesktopSearchClient.createPlaylist(title, PlaylistPrivacy.PRIVATE, songs.map(Song::videoId))
            created.getOrNull()?.let { playlistId ->
                editPlaylistShelf { items ->
                    val card = ShelfItem(
                        title = title,
                        subtitle = "${songs.size} songs",
                        thumbnailUrl = songs.firstOrNull()?.thumbnailUrl,
                        videoId = null,
                        browseId = "VL$playlistId",
                    )
                    listOf(card) + items.filterNot { it.browseId == card.browseId }
                }
                libraryStale = true
                openCollection("VL$playlistId")
                return null
            }
            DesktopTrackLog.log("spotify import: account playlist failed: ${created.exceptionOrNull()?.message}")
        }
        val playlist = DesktopPlaylist(title = title, songs = songs)
        playlists = playlists + playlist
        persistence.savePlaylists(playlists)
        openPlaylist(playlist)
        return if (signedIn) {
            DesktopStrings.format(
                "spotify_import_local_fallback",
                title,
                fallback = "Couldn't create it on YouTube Music, so '%1\$s' was saved on this device instead.",
            )
        } else {
            null
        }
    }

    fun addToPlaylist(playlist: DesktopPlaylist) {
        val song = playlistTarget ?: return
        val current = playlists.firstOrNull { it.id == playlist.id } ?: return
        val updated = if (current.songs.any { it.videoId == song.videoId }) current
            else current.copy(songs = current.songs + song)
        if (replaceLocalPlaylist(current.id, updated)) closePlaylistDialogs()
    }

    fun addToAccountPlaylist(playlist: UserPlaylist) {
        val song = playlistTarget ?: return
        playlistBusy = true
        playlistError = null
        scope.launch {
            DesktopSearchClient.addToPlaylist(playlist.playlistId, listOf(song.videoId))
                .onSuccess { closePlaylistDialogs() }
                .onFailure {
                    DesktopTrackLog.log("playlist: could not add ${song.videoId}: ${it.message}")
                    playlistBusy = false
                    playlistError = it.message ?: "Could not add to ${playlist.title}"
                }
        }
    }

    playbackEngine = remember {
        DesktopPlaybackEngine(
            onEnded = {
                selectedSong?.let(DesktopScrobbling::onPlaybackEnded)
                if (DesktopSleepTimer.afterTrack.value) {
                    DesktopSleepTimer.cancel()
                } else if (repeatMode == DesktopRepeatMode.ONE) {
                    // Replayed in place. [startSong] makes the track a queue of one, which threw
                    // the rest of the queue away the first time it repeated.
                    val song = selectedSong
                    if (song != null && liveQueue.current?.videoId == song.videoId) {
                        playCurrent()
                    } else {
                        song?.let { startSong(it, true) }
                    }
                } else {
                    playNext()
                }
            },
            onCrossfaded = { song ->
                scope.launch {
                    // The queue moves with the audio. Only the selection used to, which left the
                    // queue on the track that had just finished — so Next "advanced" onto the song
                    // already playing, and every later skip landed one behind.
                    liveQueue = liveQueue.afterHandoffTo(song.videoId)
                    saveQueue()
                    selectedSong = song
                    notePlayed(song)
                    DesktopScrobbling.updateNowPlaying(song)
                    partySyncHolder[0]?.onLocalIntent()
                }
            },
        )
    }
    playbackEngine.onPlayedOut = { selectedSong?.let(DesktopScrobbling::onPlaybackEnded) }
    val partySync = remember(playbackEngine) {
        DesktopPartySync(
            scope = scope,
            engine = playbackEngine,
            playTrack = { shared, at ->
                // The phone's PartySync.load: the party's running order, standing on its track —
                // so the queue on screen moves with the song rather than keeping the old one as
                // "now playing" and the new one as the first thing still to come.
                val songs = DesktopQueue.adopt(liveQueue.songs, shared.map { it.toDesktopSong() })
                liveQueue = DesktopQueue(songs, at.coerceIn(songs.indices)).trimmed()
                liveQueue.current?.let { song ->
                    selectedSong = song
                    playbackEngine.load(song, playWhenReady = false)
                }
            },
            localQueue = { liveQueue.songs to liveQueue.index },
            applyPartyUpcoming = { upcoming ->
                val aligned = liveQueue.withPartyUpcoming(upcoming.map { it.toDesktopSong() })
                if (aligned !== liveQueue) liveQueue = aligned
            },
            applyPartyAutoplay = { _ ->
                // The party setting overrides the personal preference only while connected. The
                // phone deliberately does not persist it or delete queue rows on this device.
                autoplayJob?.cancel()
                autoplayJob = null
                autoplaySeed = null
            },
            onEnteredParty = {
                if (personalQueueStash == null) {
                    personalQueueStash = liveQueue
                    personalPositionStash = playbackEngine.state.value.positionMs
                    personalPlayingStash = playbackEngine.state.value.isPlaying
                }
            },
            onLeftParty = {
                personalQueueStash?.let { stashed ->
                    liveQueue = stashed
                    selectedSong = stashed.current
                    stashed.current?.let {
                        playbackEngine.load(it, personalPlayingStash, personalPositionStash)
                    }
                    saveQueue()
                }
                personalQueueStash = null
            },
        )
    }
    DisposableEffect(partySync) {
        partySyncHolder[0] = partySync
        partySync.start()
        onDispose {
            partySync.stop()
            if (partySyncHolder[0] === partySync) partySyncHolder[0] = null
        }
    }
    fun togglePlayPauseFromUser() {
        if (partySync.handleLockedPlayPause()) return
        playbackEngine.togglePlayPause()
        partySync.onLocalIntent()
    }
    fun playFromUser() {
        if (DesktopListenTogether.state.value.controlsLocked) {
            if (!playbackEngine.state.value.isPlaying) partySync.handleLockedPlayPause()
            return
        }
        playbackEngine.play()
        partySync.onLocalIntent()
    }
    fun pauseFromUser() {
        if (DesktopListenTogether.state.value.controlsLocked) {
            if (playbackEngine.state.value.isPlaying) partySync.handleLockedPlayPause()
            return
        }
        playbackEngine.pause()
        partySync.onLocalIntent()
    }
    val mprisController = remember(playbackEngine) {
        DesktopMprisController(
            onPlay = ::playFromUser,
            onPause = ::pauseFromUser,
            onPlayPause = ::togglePlayPauseFromUser,
            onNext = ::playNext,
            onPrevious = ::playPrevious,
            onShuffleChanged = { enabled ->
                shuffle = enabled
                persistence.saveBoolean("shuffle", enabled)
            },
            onLoopStatusChanged = { status ->
                repeatMode = when (status) {
                    "Track" -> DesktopRepeatMode.ONE
                    "Playlist" -> DesktopRepeatMode.ALL
                    else -> DesktopRepeatMode.OFF
                }
                persistence.saveString("repeat_mode", repeatMode.name)
            },
            onRateChanged = { value ->
                playbackSpeed = value.toFloat().coerceIn(0.25f, 3.0f)
                persistence.saveString("playback_speed", playbackSpeed.toString())
            },
            onVolumeChanged = { value ->
                volume = value.toFloat().coerceIn(0.0f, 1.0f)
                persistence.saveString("volume", volume.toString())
            },
            onSeek = { positionMs ->
                if (!DesktopListenTogether.state.value.controlsLocked) {
                    playbackEngine.seekTo(positionMs)
                    partySync.onLocalIntent()
                }
            },
        )
    }
    DisposableEffect(mprisController) {
        mprisController.start()
        onDispose { mprisController.stop() }
    }
    // The Windows half of the same idea. Linux has MPRIS above; on Windows this
    // is what the media keys and the volume flyout's card talk to.
    DisposableEffect(playbackEngine) {
        DesktopWindowsMedia.start(
            DesktopWindowsMedia.Controller(
                onPlay = ::playFromUser,
                onPause = ::pauseFromUser,
                onNext = ::playNext,
                onPrevious = ::playPrevious,
                onStop = ::pauseFromUser,
                onSeek = { positionMs ->
                    if (!DesktopListenTogether.state.value.controlsLocked) {
                        playbackEngine.seekTo(positionMs)
                        partySync.onLocalIntent()
                    }
                },
            ),
        )
        onDispose { DesktopWindowsMedia.stop() }
    }

    LaunchedEffect(playbackSpeed) { playbackEngine.setPlaybackSpeed(playbackSpeed) }
    LaunchedEffect(volume) { playbackEngine.setVolume(volume) }
    LaunchedEffect(audioQuality) { playbackEngine.setAudioQuality(audioQuality.name) }
    LaunchedEffect(automixPerformance) {
        playbackEngine.setAutomixPerformance(automixPerformance)
    }
    // Every one of the seven settings renders the same curve, so they are collected together
    // rather than destructured — seven sources of one tuning is seven chances to read them in the
    // wrong order.
    val eqEnabled by DesktopEqualizerSettings.enabled.collectAsState()
    val eqMode by DesktopEqualizerSettings.mode.collectAsState()
    val eqToneX by DesktopEqualizerSettings.toneX.collectAsState()
    val eqToneY by DesktopEqualizerSettings.toneY.collectAsState()
    val eqFocused by DesktopEqualizerSettings.focused.collectAsState()
    val eqBalance by DesktopEqualizerSettings.balance.collectAsState()
    val eqBands by DesktopEqualizerSettings.bands.collectAsState()
    val eqTuning by DesktopEqualizerSettings.tuning.collectAsState()
    val eqGraphic by DesktopEqualizerSettings.graphic.collectAsState()
    val crossfeed by DesktopDspSettings.crossfeed.collectAsState()
    val impulseOn by DesktopDspSettings.impulseOn.collectAsState()
    val impulse by DesktopDspSettings.impulse.collectAsState()
    val impulseName by DesktopDspSettings.impulseName.collectAsState()
    LaunchedEffect(impulseOn, impulseName) { if (impulseOn) DesktopDspSettings.load(impulseName) }
    LaunchedEffect(eqEnabled, eqMode, eqToneX, eqToneY, eqFocused, eqBalance, eqBands, eqTuning, eqGraphic, crossfeed, impulseOn, impulse) {
        playbackEngine.setSound(
            SoundShape(
                eqEnabled, DesktopEqualizerSettings.curve(), eqBalance, DesktopEqualizerSettings.filters(),
                crossfeed, impulse.takeIf { impulseOn },
            ),
        )
    }
    DesktopListeningProfiles.spatial = { spatialAudio }
    DesktopListeningProfiles.setSpatial = {
        spatialAudio = it
        persistence.saveBoolean("spatial_audio", it)
    }
    LaunchedEffect(spatialAudio, skipSilence, outputPrecision) {
        playbackEngine.setSpatialAudio(spatialAudio)
        playbackEngine.setSkipSilence(skipSilence)
        playbackEngine.setOutputPrecision(outputPrecision)
    }
    // Not while listening together, exactly as on the phone: a blend starts the next track early,
    // by a length this computer decides from its own copy of the audio, so every member would begin
    // the next song at a different moment and be dragged back by a correcting seek. The transition a
    // party shares is the plain one. The settings themselves are left alone and come back after.
    val inParty = partyState.inParty
    LaunchedEffect(automix, automixOnSkip, automixPhraseBars, crossfadeSeconds, inParty, audioQuality, selectedSong?.videoId, queue, liveQueue.index, shuffle, repeatMode, sleepAfterTrack) {
        playbackEngine.setAutomixEnabled(automix && !inParty)
        playbackEngine.setAutomixPhraseBars(if (automix && !inParty) automixPhraseBars else 0)
        playbackEngine.setCrossfadeSeconds(if (inParty) 0 else crossfadeSeconds)
        // A party mixes only with the plain transition, so a skip there cuts like it always did.
        playbackEngine.setSkipMixEnabled(automixOnSkip && !inParty)
        // Exactly what Next would play, so a crossfade can never blend into anything else. Shuffle
        // is already the queue's order; picking "the first track that is not this one" under it
        // blended into a song from history whenever the current one was not at the top.
        // Repeat-one prepares nothing: the track ends and [onEnded] starts it again, rather than
        // blending into the next one.
        val next = selectedSong
            // Nothing in a party, where every member starts the next song together, and nothing when
            // the sleep timer stops at the end of this one.
            ?.takeIf { repeatMode != DesktopRepeatMode.ONE && !inParty && !sleepAfterTrack }
            ?.let { liveQueue.followingFor(it.videoId, repeatAll = repeatMode == DesktopRepeatMode.ALL) }
        playbackEngine.prepareNext(next)
    }
    // The better copies of the next few songs, whatever the crossfade setting: found before they are
    // played, they start on that copy instead of changing to it.
    LaunchedEffect(selectedSong?.videoId, queue, liveQueue.index, shuffle, repeatMode, audioQuality, sourceConfigs) {
        val playing = selectedSong ?: return@LaunchedEffect
        delay(DesktopUpgradeAhead.START_DELAY_MS)
        playbackEngine.lookAhead(
            liveQueue.upcomingFor(playing.videoId, DesktopUpgradeAhead.SONGS, repeatAll = repeatMode == DesktopRepeatMode.ALL),
        )
    }
    // Topped up on every track change, the way Android does it, rather than only once the queue has
    // run dry.
    LaunchedEffect(selectedSong?.videoId, autoplay, repeatMode) {
        loadAutoplaySongs()
    }
    val partyAutoplaySupplier = DesktopAutoplay.supplierId(partyState)
    LaunchedEffect(
        partyState.code,
        partyState.playback.autoplayEnabled,
        partyAutoplaySupplier,
    ) {
        if (partyState.inParty &&
            partyState.playback.autoplayEnabled &&
            partyAutoplaySupplier == partyState.you?.memberId
        ) {
            autoplayJob?.cancel()
            autoplayJob = null
            autoplaySeed = null
            loadAutoplaySongs()
        }
    }
    LaunchedEffect(liveQueue.songs.size, liveQueue.index, partyState.queue.seq) {
        val currentId = selectedSong?.videoId
        val shouldRefresh = DesktopAutoplay.queueNeedsRefresh(
            enabled = DesktopAutoplay.enabled(partyState, autoplay),
            repeatAll = repeatMode == DesktopRepeatMode.ALL,
            currentIndex = liveQueue.index,
            itemCount = liveQueue.songs.size,
            loadInProgress = autoplayJob?.isActive == true,
        )
        // Only re-arm a seed that has already been attempted. The track-change effect above owns
        // the initial load; this effect owns later local or server queue edits that expose a tail.
        if (shouldRefresh && currentId != null && autoplaySeed == currentId) {
            autoplayJob = null
            autoplaySeed = null
            loadAutoplaySongs()
        }
    }
    LaunchedEffect(Unit) {
        while (currentCoroutineContext().isActive) {
            delay(1_000L)
            if (DesktopSleepTimer.isExpired()) {
                DesktopSleepTimer.cancel()
                playbackEngine.pause()
            }
        }
    }
    // Without the playhead, which moves four times a second and would take the whole window with it: what
    // shows the time reads [playerPosition], and what reports it asks the engine.
    val playback by remember(playbackEngine) {
        playbackEngine.state.map { it.withoutPlayhead() }.distinctUntilChanged()
    }.collectAsState(playbackEngine.state.value.withoutPlayhead())

    // The shared player reads the playhead off this one object, and only where it
    // draws it — see PlaybackPosition — so a tick never recomposes the player.
    val playerPosition = remember { PlaybackPosition() }
    val pastStart by remember { derivedStateOf { playerPosition.positionMs > BACK_RESTARTS_AFTER_MS } }
    LaunchedEffect(playbackEngine) {
        // Nothing is told the time while the window is away; the first reading after it is the current one.
        combine(
            playbackEngine.state, DesktopWindowVisibility.visible, DesktopMiniPlayer.mainIconified,
        ) { state, visible, iconified -> state.takeIf { visible && !iconified } }.filterNotNull().collect {
            // The audio thread's own timestamp, not this collector's: it runs on the UI thread and
            // gets to a reading as late as the UI is busy.
            playerPosition.report(it.positionMs, it.positionSampledAtNanos)
            playerPosition.seeks = it.seeks
            playerPosition.advancing = !it.awaitingAudio && !it.buffering
        }
    }

    // Lyrics and motion artwork follow whatever is *playing*, not whatever page happens to be open.
    // This is where Android keeps it — `MainActivity`, keyed on the player's own track — so the
    // lookup starts the moment a track does and the panel is already populated by the time anyone
    // opens the player. Run from the player page instead, nothing was fetched until it was opened,
    // and a track half a minute in then showed a skeleton and arrived mid-song.
    var lyrics by remember { mutableStateOf<DesktopLyrics?>(null) }
    // The provider picked for this track in the player's lyrics drawer, if any.
    // The provider picked for this song, remembered across launches (DesktopLyricsMemory).
    var lyricsOnly by remember(selectedSong?.videoId) {
        mutableStateOf(selectedSong?.videoId?.let(DesktopLyricsMemory::chosen))
    }
    var lyricsHidden by remember(selectedSong?.videoId) {
        mutableStateOf(selectedSong?.videoId?.let { DesktopLyricsMemory.wrong(it).size } ?: 0)
    }
    // A title and artist typed into the song menu's lyrics search, overriding the
    // track's own credits for the lookup — for a cover or a mislabelled upload.
    var lyricsQuery by remember(selectedSong?.videoId) { mutableStateOf<Pair<String, String>?>(null) }
    // Bumped on every search so re-running the same query still refetches.
    var lyricsSearchTick by remember(selectedSong?.videoId) { mutableStateOf(0) }
    // What each provider's most recent race turned up, so the song menu's
    // provider drawer can say "Found" or "Not found" per source, not just name
    // the winner. It is keyed on the track and is only ever added to, never
    // cleared mid-track: a repeat search a cache answers straight away fires no
    // callbacks, so clearing on start would blank the very states it should hold.
    val lyricsProviderResults = remember(selectedSong?.videoId) {
        mutableStateOf<Map<LyricsSource, LyricsProviderState>>(emptyMap())
    }
    var lyricsLoading by remember { mutableStateOf(false) }
    var lyricsError by remember { mutableStateOf<String?>(null) }
    var canvas by remember { mutableStateOf<DesktopCanvasArtwork?>(null) }

    // The length the lyrics are matched on, taken once per track. A better rendition swapped in
    // mid-song reports its own, slightly different length — or none, for a manifest — and keyed
    // on the live duration, every such upgrade threw away the lyrics on screen and fetched them
    // all over again. Only the playing track's own report counts: right after a skip, [playback]
    // still describes the track before.
    var lyricsLengthMs by remember(selectedSong?.videoId) { mutableStateOf(0L) }
    val playingLengthMs = playback.durationMs.takeIf { playback.song?.videoId == selectedSong?.videoId } ?: 0L
    LaunchedEffect(selectedSong?.videoId, playingLengthMs > 0L) {
        if (lyricsLengthMs <= 0L && playingLengthMs > 0L) lyricsLengthMs = playingLengthMs
    }

    // Keyed on the duration too: it lands a beat after the track, and a database match needs it,
    // so looking up against a length of zero would settle on the wrong recording.
    LaunchedEffect(
        selectedSong?.videoId,
        lyricsLengthMs,
        syncedLyrics,
        prioritizeSyllables,
        lyricsOn,
        lyricsOrder,
        lyricsOnly,
        lyricsQuery,
        lyricsSearchTick,
    ) {
        val current = selectedSong
        lyrics = null
        lyricsError = null
        if (current == null) {
            lyricsLoading = false
            return@LaunchedEffect
        }
        if (!syncedLyrics) {
            lyricsError = "Synced lyrics are switched off"
            lyricsLoading = false
            return@LaunchedEffect
        }
        // A length is what a database match is made on, and it lands a beat after the track. Looking
        // up without one would settle on whichever recording shares the name — so this waits, the
        // same way Android's `loadLyrics` turns the call away until a duration exists.
        val length = lyricsLengthMs.takeIf { it > 0L } ?: current.durationMillis()
        if (length <= 0L) {
            lyricsLoading = true
            return@LaunchedEffect
        }
        lyricsLoading = true
        // The manual search asks the same providers under the typed words rather
        // than the track's own credits; a provider switch keeps that query.
        val probe = lyricsQuery?.let { (title, artist) -> current.copy(title = title, artist = artist) } ?: current
        DesktopLyricsClient.lookup(
            probe,
            length,
            only = lyricsOnly,
            // Each provider reports itself as the race runs; the callback is on
            // the IO thread, so the map is updated back on the composition's own.
            onSourceResult = { source, found ->
                scope.launch {
                    lyricsProviderResults.value += source to
                        if (found) LyricsProviderState.FOUND else LyricsProviderState.NOT_FOUND
                }
            },
        ).fold(
            onSuccess = { lyrics = it },
            onFailure = { lyricsError = it.message ?: "Lyrics unavailable" },
        )
        lyricsLoading = false
    }

    // A manual ask from the song menu's lyrics drawer, for a track whose automatic
    // lookup came up empty and whose real title or artist the listener knows
    // better than the tag. It just sets the query and nudges the effect above,
    // which owns the loading state and the result — so the drawer's provider
    // list updates through the same path as the automatic lookup.
    fun searchLyrics(title: String, artist: String) {
        lyricsQuery = title to artist
        lyricsSearchTick++
    }

    // The song menu's lyrics offset nudges the whole synced lyric against the clock. It is a
    // per-track adjustment, so a new track starts back at zero; the desktop owns the reset so the
    // phone's sheet, which carries the offset across tracks, is left alone.
    val lyricsOffsetMs by DesktopPlayerSettings.lyricsOffsetMs.collectAsState()
    LaunchedEffect(selectedSong?.videoId) {
        DesktopPlayerSettings.setLyricsOffsetMs(0)
    }

    LaunchedEffect(selectedSong?.videoId, animatedCanvas) {
        val current = selectedSong
        if (current == null || !animatedCanvas) {
            canvas = null
            return@LaunchedEffect
        }
        // Paint what is already known before waiting on anything: re-opening the player on a track
        // resolved a minute ago should not go dark on its way back to the same clip.
        canvas = DesktopCanvasClient.cached(current)
        canvas = withContext(Dispatchers.IO) { DesktopCanvasClient.lookup(current) }
    }

    LaunchedEffect(
        playback.song?.videoId,
        playback.isPlaying,
        playback.durationMs,
        playback.volume,
        playback.error,
        shuffle,
        repeatMode,
        playbackSpeed,
    ) {
        mprisController.update(
            playback = playbackEngine.state.value,
            shuffle = shuffle,
            loopStatus = when (repeatMode) {
                DesktopRepeatMode.OFF -> "None"
                DesktopRepeatMode.ALL -> "Playlist"
                DesktopRepeatMode.ONE -> "Track"
            },
            rate = playbackSpeed.toDouble(),
        )
    }
    LaunchedEffect(playback.song?.videoId, playback.isPlaying, playback.durationMs) {
        val now = playbackEngine.state.value
        DesktopScrobbling.onPlaybackStateChanged(now)
        DesktopWindowsMedia.publish(now)
    }
    // One account's plays are never shown to the next, nor to nobody.
    LaunchedEffect(youtubeSignedIn, activeAccountId, activeProfileId) {
        remoteHistory = emptyList()
        remoteDays = emptyList()
    }
    // Refetched on opening the page rather than cached for the session: the
    // point of it is that something played elsewhere shows up here.
    LaunchedEffect(destination, youtubeSignedIn, sessionRevision, activeAccountId, activeProfileId) {
        if (destination != DesktopDestination.HISTORY || !youtubeSignedIn) return@LaunchedEffect
        DesktopSearchClient.history().onSuccess { remoteHistory = it }
        DesktopSearchClient.historyByDay().onSuccess { remoteDays = it }
    }
    LaunchedEffect(selectedSong?.videoId, overlays.nowPlaying) {
        trackLinks = null
        val current = selectedSong ?: return@LaunchedEffect
        // Only while the player is up, so playing from the mini player costs
        // nothing, and only when something is actually missing.
        if (!overlays.nowPlaying) return@LaunchedEffect
        if (current.artistId != null && current.albumId != null) return@LaunchedEffect
        trackLinks = DesktopSearchClient.trackLinks(current.videoId).getOrNull()
    }
    // Keyed on the same things, plus the rate: Discord counts the bar down on
    // its own clock, so only a change to what it was told is worth another push.
    LaunchedEffect(playback.song?.videoId, playback.isPlaying, playback.durationMs, playbackSpeed, playback.streamFormat) {
        DesktopDiscordRpc.onPlaybackStateChanged(playbackEngine.state.value, playbackSpeed)
    }
    // The account's own history on YouTube Music, which is what the home feed is built out of.
    DisposableEffect(playback.song?.videoId) {
        val previous = playbackEngine.state.value.positionMs / 1_000
        onDispose { DesktopPlaybackTracker.onTrackChanged(previous) }
    }
    LaunchedEffect(playback.song?.videoId, playback.isPlaying) {
        val songId = playback.song?.videoId ?: return@LaunchedEffect
        if (!playback.isPlaying) return@LaunchedEffect
        DesktopPlaybackTracker.onPlaying(songId)
        while (currentCoroutineContext().isActive) {
            delay(HISTORY_SAMPLE_MS)
            val snapshot = playbackEngine.state.value
            if (snapshot.song?.videoId != songId) break
            DesktopPlaybackTracker.onProgress(songId, snapshot.positionMs / 1_000)
        }
    }
    LaunchedEffect(playback.song?.videoId, playback.isPlaying) {
        val songId = playback.song?.videoId ?: return@LaunchedEffect
        if (!playback.isPlaying) return@LaunchedEffect
        var previousPosition = playbackEngine.state.value.positionMs
        var countedAsPlay = songId in statsCountedSongs
        while (currentCoroutineContext().isActive) {
            delay(STATS_SAMPLE_MS)
            val snapshot = playbackEngine.state.value
            if (!snapshot.isPlaying || snapshot.song?.videoId != songId) break
            val position = snapshot.positionMs
            val delta = (position - previousPosition).takeIf { it in 1L..STATS_MAX_DELTA_MS } ?: 0L
            if (delta > 0L) {
                val threshold = snapshot.durationMs.takeIf { it > 0L }?.let { minOf(it / 2L, SCROBBLE_THRESHOLD_MS) }
                    ?: SCROBBLE_THRESHOLD_MS
                val reachedThreshold = !countedAsPlay && position >= threshold
                // Encodes and saves the whole month: 10 ms or more, which the UI thread would show as a stutter.
                withContext(NonCancellable + Dispatchers.IO) {
                    DesktopListeningStats.record(snapshot.song, delta, reachedThreshold)
                }
                if (reachedThreshold) {
                    countedAsPlay = true
                    statsCountedSongs = statsCountedSongs + songId
                }
                statsRevision++
            }
            previousPosition = position
        }
    }
    LaunchedEffect(statsRevision) {
        replaySummary = withContext(Dispatchers.IO) { DesktopListeningStats.summary(replayPeriod) }
    }
    DisposableEffect(playbackEngine) {
        onDispose { playbackEngine.release() }
    }

    /** Opens an artist's page, from a card, a search row or the player's credit. */
    fun openArtist(browseId: String, name: String) {
        val target = DesktopArtistTarget(browseId, name)
        if (openedArtist == target && artistState is UiState.Success) return
        openedCollection = null
        overlays.replay = false
        overlays.settingsPage = null
        openedArtist = target
        artistState = UiState.Loading
        artistReloads++
    }

    /**
     * The "…" menu for one row, wherever it is drawn.
     *
     * Built once so a row on Downloads or Local Music offers what the player's own "…" offers —
     * Android opens the same `SongActionsSheet` from every one of them.
     */
    fun songActionsFor(song: Song) = DesktopSongActions(
        signedIn = youtubeSignedIn,
        disliked = song.videoId in dislikedIds,
        downloaded = downloads.any { it.videoId == song.videoId },
        downloadInProgress = song.videoId in downloadInProgress,
        sleepTimerMinutes = sleepTimerMinutes,
        sleepAfterTrack = sleepAfterTrack,
        onToggleDislike = ::toggleDislike,
        onAddToPlaylist = { playlistTarget = it },
        onDownload = ::downloadSong,
        onRemoveDownload = ::removeDownload,
        onStartRadio = ::startRadio,
        onPlayNext = ::playNext,
        onAddToQueue = ::addToQueue,
        onOpenAlbum = ::openAlbum,
        onOpenArtist = { id -> openArtist(id, song.artist) },
        onSleepTimer = { minutes ->
            if (minutes == null) DesktopSleepTimer.cancel() else DesktopSleepTimer.start(minutes)
        },
        onSleepAfterTrack = { DesktopSleepTimer.startAfterTrack() },
        onShare = ::shareSong,
    )

    /** The "…" a song row hangs off, built the same way on every page that offers one. */
    @Composable
    fun songMenu(song: Song) = DesktopSongMenuAnchor(
        song = song,
        liked = song.videoId in likedIds,
        actions = songActionsFor(song),
        onToggleLike = { toggleLike(song) },
        onRevertToOriginal = null,
        onUpgradeQuality = null,
    )

    /** Replay counts artists by name, so the page has to be found from the name alone. */
    fun openArtistByName(name: String) {
        scope.launch {
            val match = DesktopSearchClient.search(name, SearchFilter.ARTISTS)
                .getOrDefault(emptyList())
                .filterIsInstance<SearchResult.Browse>()
                .map { it.item }
                .firstOrNull { it.browseId.isNotBlank() }
                ?: return@launch
            openArtist(match.browseId, match.title)
        }
    }

    LaunchedEffect(openedArtist, artistReloads) {
        val target = openedArtist ?: return@LaunchedEffect
        if (artistState !is UiState.Loading) return@LaunchedEffect
        DesktopSearchClient.artistPage(target.browseId).fold(
            onSuccess = { artistState = UiState.Success(it) },
            onFailure = { artistState = UiState.Error(it.message ?: "Could not open ${target.name}") },
        )
    }

    fun toggleSubscription(subscription: SubscriptionState) {
        val target = openedArtist ?: return
        val next = !subscription.subscribed
        // Painted before the network answers and put back if it refuses.
        artistState = (artistState as? UiState.Success)?.let { current ->
            UiState.Success(current.data.copy(subscription = subscription.copy(subscribed = next)))
        } ?: artistState
        scope.launch {
            DesktopSearchClient.setSubscribed(subscription.channelId, next).onFailure { failure ->
                DesktopTrackLog.log("subscription: ${target.name} failed: ${failure.message}")
                artistState = (artistState as? UiState.Success)?.let { current ->
                    UiState.Success(current.data.copy(subscription = subscription))
                } ?: artistState
            }
        }
    }

    /** A search hit or a recent search that is a page: an artist's own, or a collection's. */
    fun openBrowseItem(item: BrowseItem) {
        if (item.type == BrowseType.ARTIST) {
            openArtist(item.browseId, item.title)
        } else {
            openCollection(item.browseId, item)
        }
    }

    fun openShelfItem(item: ShelfItem, shelfTitle: String? = null) {
        val videoId = item.videoId
        val browseId = item.browseId
        when {
            videoId != null -> {
                val source = shelfTitle?.let { DesktopQueueSource(it, PlaybackSourceType.HOME) }
                playSong(item.toSong(), source = source)
            }
            // An artist is a page of its own, not a list of tracks with a photograph on top.
            browseTypeOf(browseId.orEmpty()) == BrowseType.ARTIST ->
                openArtist(browseId!!, item.title)
            browseId != null -> openCollection(
                browseId = browseId,
                fallback = BrowseItem(
                    browseId = browseId,
                    title = item.title,
                    subtitle = item.subtitle,
                    thumbnailUrl = item.thumbnailUrl,
                    type = BrowseType.OTHER,
                ),
            )
        }
    }

    fun openMenu(song: Song) = pageMenu(song)

    /** What the phone records for a search hit: the thing picked, not the words typed to find it. */
    fun recordSongSearch(song: Song) = DesktopSearchHistory.record(
        SearchHistoryEntity(
            id = song.videoId,
            title = song.title,
            subtitle = song.artist,
            artworkUrl = song.thumbnailUrl,
            entityType = EntityType.TRACK,
        ),
    )

    fun recordBrowseSearch(item: BrowseItem) = DesktopSearchHistory.record(
        SearchHistoryEntity(
            id = item.browseId,
            title = item.title,
            subtitle = item.subtitle,
            artworkUrl = item.thumbnailUrl,
            entityType = when (item.type) {
                BrowseType.ALBUM -> EntityType.ALBUM
                BrowseType.ARTIST -> EntityType.ARTIST
                BrowseType.PLAYLIST -> EntityType.PLAYLIST
                else -> EntityType.TRACK
            },
        ),
    )

    /** Typing, from the page's field or the sidebar's: the typeahead follows, and an empty field goes back to recents. */
    fun editQuery(text: String) {
        query = text
        searchTyping = true
        if (text.isBlank()) {
            searchCommitted = false
            searchRows = emptyList()
            searchError = null
        }
    }

    val metadataPages = remember { MetadataPagesState() }
    val resolveScrolls = remember { ResolveScrolls() }
    val resolveDesk = remember {
        ResolveDesk(
            scope,
            search = { words -> DesktopSearchClient.search(words, SearchFilter.SONGS).map { rows -> rows.mapNotNull { (it as? SearchResult.Track)?.song ?: (it as? SearchResult.TopTrack)?.song }.distinctBy(Song::videoId) } },
            whoHas = DesktopSourceRegistry::whoHas,
            formatOf = DesktopSourceRegistry::formatOf,
        )
    }

    val searches = remember { LatestSearch() }
    fun search() {
        if (query.isBlank() || !searches.wants(query to searchFilter)) return
        overlays.settingsPage = null
        destination = DesktopDestination.SEARCH
        searchTyping = false
        searchSuggestions = emptyList()
        // Submitting is picking the first track the typeahead offered, as on the phone — or, with
        // none, the first the results bring back.
        val typedHit = searchTypeahead.firstNotNullOfOrNull { row ->
            when (row) {
                is SearchResult.TopTrack -> row.song
                is SearchResult.Track -> row.song
                else -> null
            }
        }
        typedHit?.let(::recordSongSearch)
        searchCommitted = true
        searchScrollReset++
        searchLoading = true
        searchError = null
        searches.run(scope, query to searchFilter) {
            try {
                val found = DesktopMusicSources.search(query, searchFilter)
                // A search replaced by a newer one comes back as a failure; it is not one to show.
                currentCoroutineContext().ensureActive()
                found.fold(
                    onSuccess = { rows ->
                        searchRows = rows
                        searchSimilar = emptyList()
                        searchSimilarTo = null
                        // "Similar to …": the top song's radio, minus what the results already show.
                        val top = rows.firstNotNullOfOrNull { (it as? SearchResult.TopTrack)?.song ?: (it as? SearchResult.Track)?.song }
                        if (searchFilter == SearchFilter.ALL && top != null) {
                            val forQuery = query
                            scope.launch {
                                val shown = rows.mapNotNull { (it as? SearchResult.Track)?.song?.videoId ?: (it as? SearchResult.TopTrack)?.song?.videoId }.toSet()
                                val seed = DesktopAutoplay.youtubeSeedFor(top) ?: return@launch
                                val related = DesktopSearchClient.radio(seed).getOrNull().orEmpty()
                                    .filter { it.videoId !in shown && it.videoId != seed && !it.isVideo }
                                    .take(SIMILAR_IN_SEARCH)
                                if (query == forQuery) {
                                    searchSimilar = DesktopAutoplay.spreadArtists(related, after = top)
                                    searchSimilarTo = top.title
                                }
                            }
                        }
                        if (typedHit == null) {
                            rows.firstNotNullOfOrNull { row ->
                                when (row) {
                                    is SearchResult.TopTrack -> row.song
                                    is SearchResult.Track -> row.song
                                    else -> null
                                }
                            }?.let(::recordSongSearch)
                        }
                    },
                    onFailure = { searchError = it.message ?: "Search failed" },
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Throwable) {
                searchError = failure.message ?: "Search failed"
            } finally {
                // OBS and other desktop capture tools can briefly interrupt focus/coroutines.
                if (currentCoroutineContext().isActive) searchLoading = false
            }
        }
    }

    /** The typeahead, one request behind the keystrokes rather than one per. */
    LaunchedEffect(query, searchTyping) {
        if (!searchTyping || query.isBlank()) {
            searchSuggestions = emptyList()
            return@LaunchedEffect
        }
        delay(SUGGESTION_DEBOUNCE_MS)
        DesktopSearchClient.searchSuggestions(query)
            .onSuccess { if (searchTyping) searchSuggestions = it }
            .onFailure { searchSuggestions = emptyList() }
    }

    // Its own pass, on its own delay: a search costs far more than a completion, so it waits for a
    // longer pause in the typing rather than riding the same one.
    LaunchedEffect(query, searchTyping) {
        if (!searchTyping || query.isBlank()) {
            searchTypeahead = emptyList()
            return@LaunchedEffect
        }
        delay(TYPEAHEAD_MEDIA_DEBOUNCE_MS)
        DesktopSearchClient.searchTypeahead(query)
            .onSuccess { if (searchTyping) searchTypeahead = it.take(TYPEAHEAD_MEDIA_LIMIT) }
            .onFailure { searchTypeahead = emptyList() }
    }

    fun runSearch(term: String) {
        query = term
        searchTyping = false
        searchSuggestions = emptyList()
        searchTypeahead = emptyList()
        search()
    }

    fun selectDestination(next: DesktopDestination) {
        if (next == DesktopDestination.LIBRARY && libraryStale) {
            libraryStale = false
            reloadLibrary()
        }
        openedArtist = null
        openedCollection = null
        overlays.replay = false
        overlays.settingsPage = null
        selectedMoodGenre = null
        libraryShowAll = null
        if (next == DesktopDestination.SEARCH) searchFocusRequested = true
        destination = next
    }

    // Settings' search and scroll outlive a visit to one of its pages, and start over each time
    // Settings itself is opened.
    var settingsSession by remember { mutableStateOf(0) }
    var settingsQuery by remember(settingsSession) { mutableStateOf("") }
    val settingsListState = remember(settingsSession) { LazyListState() }

    /** Settings in place of the page — from the sidebar, the account switcher or the tray. */
    fun openSettings() {
        overlays.nowPlaying = false
        if (overlays.settingsPage == null) settingsSession++
        overlays.settingsPage = DesktopSettingsPage.MAIN
    }

    /** The Library's folder rows: the two folders this computer has, and Spotify once connected. */
    val libraryLinks = remember(spotifyCanvasCookie.isNotBlank()) {
        listOfNotNull(
            LibraryLink(
                item = ShelfItem(
                    title = DesktopStrings["downloads", "Downloads"],
                    subtitle = DesktopStrings["downloaded_songs", "Downloaded songs"],
                    thumbnailUrl = null,
                    videoId = null,
                    browseId = LOCAL_DOWNLOADS_ID,
                ),
                icon = Icons.Rounded.Download,
            ),
            LibraryLink(
                item = ShelfItem(
                    title = DesktopStrings["local_music", "Local Music"],
                    subtitle = DesktopStrings["d_audio_files_on_this_computer", "Audio files on this computer"],
                    thumbnailUrl = null,
                    videoId = null,
                    browseId = LOCAL_MUSIC_ID,
                ),
                icon = Icons.Rounded.Folder,
            ),
            // As on the phone, only while signed in to Spotify in Account & integrations.
            LibraryLink(
                item = ShelfItem(
                    title = SPOTIFY_SHELF,
                    subtitle = DesktopStrings["spotify_library_subtitle", "Your playlists and Liked Songs"],
                    thumbnailUrl = null,
                    videoId = null,
                    browseId = SPOTIFY_LIBRARY_ID,
                ),
                icon = Icons.Rounded.Cloud,
                logo = SharedRes.drawable.spotify_logo,
            ).takeIf { spotifyCanvasCookie.isNotBlank() },
        )
    }

    /** The Spotify account's playlists, as a Library grid; Liked Songs first, as on the phone. */
    fun openSpotifyLibrary() {
        libraryShowAll = HomeShelf(SPOTIFY_SHELF, emptyList())
        spotifyLibraryStatus = "Loading your Spotify playlists…"
        spotifyLibraryNeedsSignIn = false
        scope.launch {
            runCatching { SpotifyLibrary.playlists() }
                .onSuccess { found ->
                    spotifyLibraryStatus = null
                    if (libraryShowAll?.title == SPOTIFY_SHELF) {
                        libraryShowAll = HomeShelf(SPOTIFY_SHELF, found.map { it.toShelfItem() })
                    }
                }
                .onFailure {
                    DesktopTrackLog.log("spotify: playlists failed: ${it.message}")
                    spotifyLibraryStatus = "Could not load your Spotify playlists: ${it.message}"
                    spotifyLibraryNeedsSignIn = DesktopSpotifyToken.needsSignIn()
                }
        }
    }

    /**
     * The Library's "On device" shelf: the playlists kept on this computer rather than on the
     * account — the desktop's counterpart of the phone's downloaded releases, and like them
     * reachable from nowhere else.
     */
    val libraryDeviceItems = remember(playlists) {
        playlists.map { playlist ->
            ShelfItem(
                title = playlist.title,
                subtitle = "Playlist • ${playlist.songs.size} songs",
                thumbnailUrl = playlist.songs.firstOrNull()?.thumbnailUrl,
                videoId = null,
                browseId = LOCAL_PLAYLIST_PREFIX + playlist.id,
            )
        }
    }

    /** A Library card: a folder is a page of this app's, a local playlist is opened from here. */
    fun openLibraryItem(item: ShelfItem) {
        val browseId = item.browseId.orEmpty()
        when {
            browseId == LOCAL_DOWNLOADS_ID -> selectDestination(DesktopDestination.DOWNLOADS)
            browseId == LOCAL_MUSIC_ID -> selectDestination(DesktopDestination.LOCAL_MUSIC)
            browseId == SPOTIFY_LIBRARY_ID -> openSpotifyLibrary()
            // Spotify's tracks fill in below, as they are read and matched.
            browseId.startsWith(SPOTIFY_PAGE_PREFIX) -> showCollection(
                DesktopCollection(
                    browseId = browseId,
                    title = item.title,
                    subtitle = item.subtitle,
                    thumbnailUrl = item.thumbnailUrl,
                    type = BrowseType.PLAYLIST,
                    songs = emptyList(),
                    loading = true,
                ),
            )
            browseId.startsWith(LOCAL_PLAYLIST_PREFIX) ->
                playlists.firstOrNull { it.id == browseId.removePrefix(LOCAL_PLAYLIST_PREFIX) }?.let(::openPlaylist)
            else -> openShelfItem(item)
        }
    }

    /**
     * Adds shelves to the page as they arrive, skipping any heading already on it and any shelf
     * that repeats one's releases — the phone's `publishHomeShelves`. Recently Played is
     * [prepend]ed and replaces any stale copy the core feed carried.
     */
    fun publishHomeShelves(shelves: List<HomeShelf>, prepend: Boolean = false) {
        val existing = (homeState as? UiState.Success)?.data.orEmpty()
        if (prepend) {
            val replacing = shelves.map { it.title.lowercase() }.toSet()
            homeSeenTitles.addAll(replacing)
            homeState = UiState.Success(shelves + existing.filterNot { it.title.lowercase() in replacing })
            return
        }
        val added = shelves.withoutRepeatsOf(existing)
            .filter { it.items.isNotEmpty() && homeSeenTitles.add(it.title.lowercase()) }
        if (added.isNotEmpty()) homeState = UiState.Success(existing + added)
    }

    /**
     * The phone's Home: the core feed, the account's own Recently Played at its head, and the
     * supplementary browse feeds, all asked for at once and laid down as each lands. Signed out
     * there is no Recently Played to ask for, which is also how the phone has it.
     */
    fun loadHome() {
        if (!youtubeSourceEnabled) {
            homeState = UiState.Error("YouTube Music is disabled")
            return
        }
        val generation = ++homeGeneration
        val signedIn = DesktopYouTubeAuth.isSignedIn
        homeIdentity = "$signedIn/${DesktopAccounts.activeAccountId()}"
        homeState = UiState.Loading
        homeContinuation = null
        homeSeenTitles.clear()
        homeLoadingMore = false
        homeRecentsLoading = signedIn
        scope.launch {
            launch {
                DesktopSearchClient.home().fold(
                    onSuccess = { feed ->
                        if (generation != homeGeneration) return@fold
                        homeContinuation = feed.continuation
                        publishHomeShelves(feed.shelves)
                    },
                    onFailure = {
                        if (generation == homeGeneration && homeState !is UiState.Success) {
                            homeState = UiState.Error(it.message ?: "Could not load Home")
                        }
                    },
                )
            }
            if (signedIn) {
                launch {
                    YtMusicRepository.homeRecentlyPlayed()
                        .onSuccess { shelf ->
                            if (generation != homeGeneration) return@onSuccess
                            homeRecentsLoading = false
                            shelf?.let { publishHomeShelves(listOf(it), prepend = true) }
                        }
                        .onFailure { if (generation == homeGeneration) homeRecentsLoading = false }
                }
            }
            DesktopSearchClient.HOME_SUPPLEMENT_BROWSE_IDS.forEach { browseId ->
                launch {
                    DesktopSearchClient.homeSupplement(browseId).onSuccess { shelves ->
                        if (generation == homeGeneration) publishHomeShelves(shelves)
                    }
                }
            }
        }
    }

    /** The next page of the core feed, as the list nears its end; a no-op once it has run dry. */
    fun loadMoreHome() {
        val token = homeContinuation ?: return
        if (homeLoadingMore || homeState !is UiState.Success) return
        val generation = homeGeneration
        homeLoadingMore = true
        scope.launch {
            DesktopSearchClient.moreHome(token).fold(
                onSuccess = { feed ->
                    if (generation != homeGeneration) return@fold
                    val before = homeSeenTitles.size
                    publishHomeShelves(feed.shelves)
                    // A page with nothing new is the feed looping back on itself, not running dry.
                    homeContinuation = feed.continuation.takeIf { homeSeenTitles.size > before }
                },
                onFailure = { homeContinuation = null },
            )
            homeLoadingMore = false
        }
    }

    // The tray icon speaks StatusNotifierItem rather than going through AWT, which only implements
    // the XEmbed tray a Wayland session does not have.
    val tray = remember {
        DesktopStatusNotifierController(
            // Clicking the icon is how the window comes back once it has been closed to the tray,
            // so it has to raise the window before it does anything inside it.
            onActivate = {
                DesktopWindowVisibility.show()
                overlays.nowPlaying = true
            },
            onPlayPause = { if (selectedSong != null) togglePlayPauseFromUser() },
        )
    }
    DisposableEffect(tray, trayIconEnabled) {
        if (trayIconEnabled) tray.start()
        onDispose { tray.stop() }
    }
    // Deliberately not a key on the effect above.
    DisposableEffect(trayIconEnabled) {
        // The tray is what makes hiding safe: with no tray to come back from, hiding would leave
        // an audible process and no window. Whether to hide is [DesktopWindowVisibility.closeAction].
        DesktopWindowVisibility.keepRunningWhenClosed = trayIconEnabled
        onDispose { DesktopWindowVisibility.keepRunningWhenClosed = false }
    }
    LaunchedEffect(tray, trayIconEnabled) {
        if (!trayIconEnabled) return@LaunchedEffect
        // The logo travels to the tray as pixels: a themed icon name would be whatever the user's
        // theme draws for a generic music player.
        // Windows gets a glyph drawn for the taskbar's 16 px, in the taskbar's own contrast.
        // The Brio logo carries its own white outline, so it reads on light and dark taskbars alike.
        val trayArt = if (DesktopPlatform.isWindows) "drawable/tray_icon.png" else "drawable/logo.png"
        runCatching { Res.readBytes(trayArt) }.onSuccess(tray::setIcon)
    }
    DisposableEffect(Unit) {
        DesktopWindowVisibility.quit = {
            // Native work first: the audio thread and the media controls are inside FFmpeg,
            // WASAPI and WinRT, and exitProcess would unload those libraries under them.
            playbackEngine.shutdown()
            DesktopWindowsMedia.stop()
            exitProcess(0)
        }
        onDispose { }
    }
    LaunchedEffect(tray) {
        DesktopTrayMenu.bind(
            onPlayPause = { if (selectedSong != null) togglePlayPauseFromUser() },
            onNext = ::playNext,
            onPrevious = ::playPrevious,
            onOpenPlayer = {
                DesktopWindowVisibility.show()
                overlays.nowPlaying = true
            },
            onOpenSettings = {
                DesktopWindowVisibility.show()
                openSettings()
            },
            onQuit = { DesktopWindowVisibility.quit() },
        )
    }
    LaunchedEffect(selectedSong, playback.isPlaying) {
        val title = selectedSong?.let { "${it.title} — ${it.artist}" }
        tray.update(title = title, isPlaying = playback.isPlaying)
        DesktopTrayMenu.publish(title = title, playing = playback.isPlaying)
    }

    LaunchedEffect(Unit) {
        // Unpacks the analyser and its models on first run.
        DesktopAnalysisRuntime.ensureStarted()
        DesktopHorizontalScroll.install()
        refreshLocalMusic()
        // A download record is a claim about a folder this app does not own, so it can outlive the
        // file it names. Checked once at startup rather than trusted: a stale entry showed the
        // track as downloaded, refused to fetch it again, and then would not play.
        val onDisk = withContext(Dispatchers.IO) { DesktopDownloadManager.settleFolder(); DesktopDownloadManager.verified(downloads) }
        if (onDisk.size != downloads.size) {
            DesktopTrackLog.log(
                "downloads: ${downloads.size - onDisk.size} recorded file(s) are gone; forgetting them",
            )
            downloads = onDisk
            persistence.saveDownloads(onDisk)
        }
        loadHome()
    }

    // The feed is the account's: signing in, out or across to another channel is a different Home,
    // and Recently Played only exists with an account behind it.
    LaunchedEffect(youtubeSignedIn, activeAccountId) {
        val identity = "${DesktopYouTubeAuth.isSignedIn}/${DesktopAccounts.activeAccountId()}"
        if (homeIdentity != null && identity != homeIdentity) loadHome()
    }

    // The mark on a downloaded row, for the shared pages.
    LaunchedEffect(downloads) {
        DesktopAppUiHost.downloaded.value = downloads.mapTo(HashSet(), Song::videoId)
    }

    // What reached disk goes into the library's own record, which is what the Downloads page and
    // every row's tick read from.
    LaunchedEffect(Unit) {
        DesktopDownloadQueue.finished.collect { saved ->
            downloads = listOf(saved) + downloads.filterNot { it.videoId == saved.videoId }
            persistence.saveDownloads(downloads)
            // The connection works now: what an earlier download had to leave out may be had after all.
            scope.launch {
                val done = DesktopDownloadTags.tryAgain(downloads).map { RepairResult(it, Outcome.REPAIRED, "") }
                if (done.isNotEmpty()) {
                    downloads = withContext(Dispatchers.IO) { recordsAfter(downloads, done, false) }
                    persistence.saveDownloads(downloads)
                }
            }
        }
    }

    // The charts are period-filtered at read time, so a different period is a different read.
    LaunchedEffect(replayPeriod) {
        replaySummary = withContext(Dispatchers.IO) { DesktopListeningStats.summary(replayPeriod) }
    }

    // Re-scanned when the filter or the folder changes, never on first composition.
    LaunchedEffect(localMusicRevision) {
        if (localMusicRevision == 0) return@LaunchedEffect
        refreshLocalMusic()
        DesktopLocalMusicWatcher.restart()
    }

    // A track dropped into the folder appears without a relaunch.
    LaunchedEffect(Unit) {
        DesktopLocalMusicWatcher.restart()
        DesktopLocalMusicWatcher.changes.collect { refreshLocalMusic() }
    }

    suspend fun loadExplore() {
        if (!youtubeSourceEnabled) {
            exploreState = UiState.Error("YouTube Music is disabled")
            return
        }
        exploreState = UiState.Loading
        DesktopSearchClient.moodAndGenres().fold(
            onSuccess = { sections ->
                exploreState = if (sections.isEmpty()) {
                    UiState.Error("Nothing to explore right now")
                } else {
                    UiState.Success(sections)
                }
            },
            onFailure = { exploreState = UiState.Error(it.message ?: "Could not load Explore") },
        )
    }

    // Radio mixes are personal, so they need a signed-in YouTube Music account.
    LaunchedEffect(destination, radioReloads, youtubeSignedIn) {
        if (destination != DesktopDestination.RADIO || !youtubeSignedIn) return@LaunchedEffect
        if (radioState !is UiState.Success || radioReloads > 0) {
            radioState = UiState.Loading
            radioState = YtMusicRepository.mixedForYouKeyed().fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.message ?: "Could not load Radio") },
            )
        }
    }

    LaunchedEffect(destination, exploreReloads) {
        if (destination == DesktopDestination.EXPLORE &&
            (exploreState is UiState.Loading || exploreReloads > 0)
        ) {
            loadExplore()
        }
    }

    // Category buttons carry no artwork of their own, so a few are resolved at a time from the
    // shelves they open.
    LaunchedEffect(exploreState) {
        val sections = (exploreState as? UiState.Success)?.data ?: return@LaunchedEffect
        if (sections.all { section -> section.items.all { it.thumbnailUrl != null } }) return@LaunchedEffect
        val limiter = Semaphore(4)
        coroutineScope {
            sections.flatMap(MoodGenreSection::items)
                .filter { it.thumbnailUrl == null }
                .forEach { item ->
                    launch {
                        val artwork = limiter.withPermit {
                            DesktopSearchClient.moodGenreArtwork(item.browseId, item.params).getOrNull()
                        } ?: return@launch
                        val current = (exploreState as? UiState.Success)?.data ?: return@launch
                        exploreState = UiState.Success(
                            current.map { section ->
                                section.copy(
                                    items = section.items.map { entry ->
                                        if (entry.browseId == item.browseId && entry.params == item.params) {
                                            entry.copy(thumbnailUrl = artwork)
                                        } else {
                                            entry
                                        }
                                    },
                                )
                            },
                        )
                    }
                }
        }
    }

    /** The next page of the open collection, appended in place. */
    fun loadMoreCollectionSongs() {
        val collection = openedCollection ?: return
        val token = collection.continuation ?: return
        if (collectionLoadingMore) return
        collectionLoadingMore = true
        scope.launch {
            DesktopSearchClient.moreCollectionSongs(token, collection.songs.firstOrNull()?.artist)
                .onSuccess { (songs, next) ->
                    val current = openedCollection
                    if (current != null && current.browseId == collection.browseId) {
                        openedCollection = current.copy(
                            songs = current.songs.plusPage(songs),
                            continuation = next,
                        )
                    }
                }
                .onFailure {
                    DesktopTrackLog.log("collection: no more rows for ${collection.browseId}: ${it.message}")
                    val current = openedCollection
                    if (current != null && current.browseId == collection.browseId) {
                        // Stopped rather than retried on scroll for ever, and the token kept, so the
                        // page can say the list is short and offer to try again.
                        openedCollection = current.copy(stalled = true)
                    }
                }
            collectionLoadingMore = false
        }
    }

    /**
     * Plays from the open page at once and, when a long list is still being read in, adds the rest
     * of it to the queue as soon as it is known.
     */
    fun playCollection(collection: DesktopCollection, songs: List<Song>, index: Int, shuffled: Boolean) {
        fillQueueJob?.cancel()
        playSongs(if (shuffled) songs.shuffled() else songs, index, collectionSource(collection))
        if (collection.continuation == null || collection.browseId.startsWith(SPOTIFY_PAGE_PREFIX)) return
        if (DesktopListenTogether.state.value.inParty) return
        fillQueueJob = scope.launch {
            val all = DesktopSearchClient.allCollectionSongs(collection.browseId)
                .onFailure { DesktopTrackLog.log("collection: the rest of ${collection.browseId} did not load: ${it.message}") }
                .getOrNull() ?: return@launch
            val queued = songs.mapTo(HashSet()) { it.setVideoId ?: it.videoId }
            val rest = all.filterNot { (it.setVideoId ?: it.videoId) in queued }
            // Something else may be playing by now.
            if (rest.isEmpty() || liveQueue.current?.playbackSourceId != collection.browseId) return@launch
            val more = (if (shuffled || shuffle) rest.shuffled() else rest).map { canonicalSong(it).withSource(collectionSource(collection)) }
            val before = liveQueue.orderKeys().toSet()
            liveQueue = liveQueue.appendContext(more)
            if (preShuffleOrder.isNotEmpty()) preShuffleOrder = preShuffleOrder + liveQueue.orderKeys().filterNot { it in before }
            saveQueue()
        }
    }

    /** Every song of the open list, not only the rows read in so far. */
    fun downloadCollection(collection: DesktopCollection) {
        fun download(songs: List<Song>) {
            val album = collection.type == BrowseType.ALBUM
            val work = files.work?.takeIf { it.organises(album) && (album || collection.type == BrowseType.PLAYLIST) } ?: return downloadAll(songs)
            work.download(collection.browseId, collection.title, com.music.bitchord.desktop.refined.collectionFacts(collection).credit.ifBlank { songs.firstOrNull()?.artist.orEmpty() }, album, songs)
        }
        if (collection.continuation == null) return download(collection.songs)
        scope.launch {
            DesktopSearchClient.allCollectionSongs(collection.browseId)
                .onSuccess(::download)
                .onFailure {
                    download(collection.songs)
                    BrioNotices.say(DesktopStrings["d_download_partly", "Only the songs loaded so far are being downloaded"])
                }
        }
    }

    fun renameOpenPlaylist(title: String) {
        val collection = openedCollection ?: return
        if (collection.owned != true) return
        if (collection.localPlaylist) {
            val playlist = playlists.firstOrNull { it.id == collection.browseId } ?: return
            if (replaceLocalPlaylist(playlist.id, playlist.copy(title = title))) closePlaylistDialogs()
            return
        }
        playlistBusy = true
        playlistError = null
        scope.launch {
            DesktopSearchClient.renamePlaylist(collection.playlistId, title)
                .onSuccess {
                    // Renamed in place as well as re-fetched: the page that ordered it is still on
                    // screen showing the old name, and the library reload behind it takes a moment.
                    openedCollection = openedCollection
                        ?.takeIf { it.browseId == collection.browseId }
                        ?.copy(title = title)
                        ?: openedCollection
                    editPlaylistShelf { items ->
                        items.map { if (it.browseId == collection.browseId) it.copy(title = title) else it }
                    }
                    closePlaylistDialogs()
                    libraryStale = true
                }
                .onFailure {
                    playlistBusy = false
                    playlistError = it.message ?: "Could not rename the playlist"
                }
        }
    }

    fun deleteOpenPlaylist() {
        val collection = openedCollection ?: return
        if (collection.owned != true) return
        if (collection.localPlaylist) {
            if (replaceLocalPlaylist(collection.browseId, null)) closePlaylistDialogs()
            return
        }
        playlistBusy = true
        playlistError = null
        scope.launch {
            DesktopSearchClient.deletePlaylist(collection.playlistId)
                .onSuccess {
                    closePlaylistDialogs()
                    // Its page is the one open, and a deleted playlist has nothing left to show.
                    if (openedCollection?.browseId == collection.browseId) openedCollection = null
                    editPlaylistShelf { items -> items.filterNot { it.browseId == collection.browseId } }
                    libraryStale = true
                }
                .onFailure {
                    playlistBusy = false
                    playlistError = it.message ?: "Could not delete the playlist"
                }
        }
    }

    /** Takes one row back out of the playlist it is being read in. */
    fun removeFromOpenPlaylist(index: Int, song: Song) {
        val collection = openedCollection ?: return
        if (collection.owned != true) return
        if (collection.localPlaylist) {
            val playlist = playlists.firstOrNull { it.id == collection.browseId } ?: return
            if (playlist.songs.getOrNull(index) != song) return
            replaceLocalPlaylist(playlist.id, playlist.copy(songs = playlist.songs.filterIndexed { i, _ -> i != index }))
            return
        }
        val setVideoId = song.setVideoId ?: return
        scope.launch {
            DesktopSearchClient.removeFromPlaylist(
                collection.playlistId,
                listOf(setVideoId to song.videoId),
            ).onSuccess {
                val current = openedCollection
                if (current != null && current.browseId == collection.browseId) {
                    openedCollection = current.copy(
                        songs = current.songs.filterNot { it.setVideoId == setVideoId },
                    )
                }
            }.onFailure {
                BrioNotices.say(DesktopStrings["d_remove_failed", "Could not remove that song"])
                DesktopTrackLog.log("playlist: could not remove ${song.videoId}: ${it.message}")
            }
        }
    }

    /**
     * Sends a new order for the playlist being read. [original] and [reordered] are the same whole
     * list of entries — as it was and as the user left it — since a reorder is sent as moves relative
     * to neighbours and needs every entry to move against.
     */
    fun reorderOpenPlaylist(original: List<Song>, reordered: List<Song>) {
        val collection = openedCollection ?: return
        if (collection.owned != true) return
        if (collection.localPlaylist) {
            val playlist = playlists.firstOrNull { it.id == collection.browseId } ?: return
            if (playlist.songs != original) {
                playlistError = "The playlist changed. Reopen Edit order to try again."
                return
            }
            if (replaceLocalPlaylist(playlist.id, playlist.copy(songs = reordered))) closePlaylistDialogs()
            return
        }
        playlistBusy = true
        playlistError = null
        scope.launch {
            DesktopSearchClient.reorderPlaylist(
                collection.playlistId,
                current = original.mapNotNull { it.setVideoId },
                target = reordered.mapNotNull { it.setVideoId },
            ).onSuccess {
                val current = openedCollection
                if (current != null && current.browseId == collection.browseId) {
                    // The whole list arrived to be reordered, so the page now shows all of it and has
                    // no further page to ask for.
                    openedCollection = current.copy(songs = reordered, continuation = null)
                }
                closePlaylistDialogs()
                libraryStale = true
            }.onFailure {
                playlistBusy = false
                playlistError = it.message ?: "Could not reorder the playlist"
            }
        }
    }

    /**
     * The account's library, re-read whenever the session behind it changes — signing in, switching
     * channel, signing out.
     */
    LaunchedEffect(activeAccountId, activeProfileId, sessionRevision) {
        youtubeSignedIn = DesktopYouTubeAuth.isSignedIn
        if (!DesktopYouTubeAuth.isSignedIn) {
            libraryState = UiState.Success(LibraryPage(emptyList(), emptyList(), emptyList()))
            return@LaunchedEffect
        }
        libraryState = UiState.Loading
        DesktopSearchClient.library().fold(
            onSuccess = { page ->
                // The continuation is a job to run, not page state — it is consumed below.
                libraryState = UiState.Success(page.copy(likedContinuation = null))
                DesktopTrackLog.log(
                    "library: ${page.likedSongs.size} liked, ${page.librarySongs.size} added, " +
                        "shelves ${page.shelves.joinToString { "${it.title}=${it.items.size}" }}",
                )
                val fromAccount = page.likedSongs.mapTo(HashSet(), Song::videoId)
                if (!likedIds.containsAll(fromAccount)) {
                    likedIds = likedIds + fromAccount
                    // Off the drawing thread: an account with a long Liked Music writes a few tens
                    // of kilobytes through the preference store, and that is a disk flush.
                    withContext(Dispatchers.IO) { persistence.saveLikedIds(likedIds) }
                }
                // Liked Music is published to the tab a page budget deep; the rest is followed here
                // for its ids alone, so a liked track past the budget still reads as liked.
                // Tied to the account it was fetched for: the liked set is one shared map, and a
                // sync still running after a switch would seed it with a stranger's likes.
                val syncingFor = activeAccountId
                page.likedContinuation?.let { token ->
                    likedSyncJob?.cancel()
                    likedSyncJob = scope.launch {
                        val extra = HashSet<String>()
                        DesktopSearchClient.syncLikedIds(token, onIds = { ids -> extra += ids })
                        if (syncingFor != DesktopAccounts.activeAccountId()) return@launch
                        if (!likedIds.containsAll(extra)) {
                            likedIds = likedIds + extra
                            withContext(Dispatchers.IO) { persistence.saveLikedIds(likedIds) }
                            DesktopTrackLog.log("library: liked sync added ${extra.size} ids past the first pages")
                        }
                    }
                }
            },
            onFailure = { libraryState = UiState.Error(it.message ?: "Could not load your library") },
        )
        // A session refused mid-flight is dropped by the request itself, so the answer to "are we
        // signed in" is only settled once the call is over.
        youtubeSignedIn = DesktopYouTubeAuth.isSignedIn
    }

    fun here() = DesktopNavEntry(
        destination = destination,
        artist = openedArtist,
        collection = openedCollection,
        mood = selectedMoodGenre,
        showAll = libraryShowAll,
        replay = overlays.replay,
        settings = overlays.settingsPage,
        workspace = workspaces.current,
    )

    // ── Workspaces ──
    // Each keeps the page it was on, its own way back and its search. Nothing else belongs to one:
    // the player, the queue, downloads and repairs never hear of a switch.
    val workspaceSlots = remember { HashMap<BrioWorkspace, WorkspaceSlot>() }

    fun leaveWorkspace(place: DesktopNavEntry) {
        // What is typed at the top is a search of Brio's music, never of Metadata's or Resolve's pages.
        workspaceSlots[workspaces.current] = if (!workspaces.current.listens) WorkspaceSlot(place, navHistory.toList(), navForward.toList()) else WorkspaceSlot(
            place, navHistory.toList(), navForward.toList(),
            query, searchFilter, searchRows, searchCommitted, unfinished = searchLoading,
        )
    }

    fun takeUp(slot: WorkspaceSlot?) {
        navHistory.clear()
        navForward.clear()
        slot?.let { navHistory.addAll(it.back); navForward.addAll(it.forward) }
    }

    /**
     * A page that is Brio's own was asked for from a workspace without such pages: a search, or the
     * artist of the song playing. Goes over to where they are, keeping what was asked for.
     */
    fun followToListening(before: DesktopNavEntry) {
        leaveWorkspace(before)
        val home = workspaces.homeOf(destination, listeningPage = true)
        val slot = workspaceSlots[home]
        takeUp(slot)
        navHistory.add(slot?.place ?: DesktopNavEntry(home.first, null, null, null, null, replay = false, settings = null, workspace = home))
        if (destination.workspace != null) destination = slot?.place?.destination ?: DesktopDestination.LISTEN_NOW
        workspaces.open(home)
    }

    // Every move between places is a visit, however it was made — the sidebar, a card, a search
    // hit, the player's credits. The place left is what back returns to.
    LaunchedEffect(Unit) {
        var last: DesktopNavEntry? = null
        snapshotFlow { here() }.collect { now ->
            val before = last
            if (before != null && before.workspace == now.workspace && !now.workspace.listens && now.listens) {
                navRestoring[0] = false
                followToListening(before)
                last = here()
                return@collect
            }
            // Another workspace is not a step on the way back: each has its own.
            if (before != null && before.workspace == now.workspace && before.key != now.key) {
                if (navRestoring[0]) {
                    navRestoring[0] = false
                } else {
                    navHistory.add(before)
                    navForward.clear()
                    if (navHistory.size > NAV_HISTORY_LIMIT) navHistory.removeAt(0)
                }
            }
            // The newest copy of the same place, so an album that has paged in more tracks comes
            // back with them.
            last = now
        }
    }

    fun show(entry: DesktopNavEntry) {
        destination = entry.destination
        overlays.replay = entry.replay
        overlays.settingsPage = entry.settings
        collectionError = null
        openedCollection = entry.collection?.let { collection ->
            if (collection.localPlaylist) playlists.firstOrNull { it.id == collection.browseId }?.let(::localPlaylistCollection)
            else collection
        }
        libraryShowAll = entry.showAll
        if (entry.mood != selectedMoodGenre) {
            selectedMoodGenre = entry.mood
            moodGenreShelves = UiState.Loading
        }
        if (entry.artist != openedArtist) {
            openedArtist = entry.artist
            if (entry.artist != null) {
                artistState = UiState.Loading
                artistReloads++
            }
        }
    }

    /** Back to the place before this one — the top bar's arrow, the mouse's back button, Alt+Left. */
    fun goTo(entry: DesktopNavEntry) {
        navRestoring[0] = true
        show(entry)
    }

    /** From the list under the logo. The workspace already open goes to its first page, as the logo always did. */
    fun chooseWorkspace(next: BrioWorkspace) {
        overlays.nowPlaying = false
        if (next == workspaces.current) return selectDestination(next.first)
        leaveWorkspace(here())
        val slot = workspaceSlots[next]
        workspaces.open(next)
        navRestoring[0] = false
        takeUp(slot)
        searches.stop()
        searchLoading = false
        searchError = null
        searchTyping = false
        searchSuggestions = emptyList()
        searchTypeahead = emptyList()
        searchSimilar = emptyList()
        searchSimilarTo = null
        query = slot?.query.orEmpty()
        searchFilter = slot?.filter ?: SearchFilter.ALL
        searchRows = slot?.rows.orEmpty()
        searchCommitted = slot?.committed == true
        val first = DesktopNavEntry(next.first, null, null, null, null, replay = false, settings = null, workspace = next)
        when {
            slot != null -> {
                show(slot.place)
                // A search the switch cut short is asked for again.
                if (slot.unfinished && slot.place.destination == DesktopDestination.SEARCH) search()
            }
            // The Studio's own page is its looks; back from it is Home.
            next == BrioWorkspace.STUDIO -> {
                navHistory.add(first)
                show(first.copy(settings = DesktopSettingsPage.STUDIO))
            }
            else -> show(first)
        }
    }

    /** What Resolve identified and the listener confirmed, opened in Metadata to be looked over. Only its own button writes. */
    fun reviewInMetadata(which: List<Identified>) {
        scope.launch {
            val files = metadataStudio.read(which.mapNotNull { one -> one.file?.let { java.nio.file.Path.of(it) } })
            var draft = withContext(Dispatchers.IO) { IdentifyDesk.draft(which, files) }
            val bare = files.singleOrNull()?.takeIf { it.wantsArtwork }
            val listing = which.singleOrNull()?.chosen
            if (bare != null && listing != null) listing.coverFor(listing.release(which.single().wanted.album))?.let { url ->
                val cover = kotlinx.coroutines.withTimeoutOrNull(8_000) { MusicCatalogue(RepairNetwork.DATA_SAVER).picture(url) }
                cover?.let { withContext(Dispatchers.IO) { MetadataSettings().profile.prepare(it) } }?.let { draft = draft.copy(cover = CoverChange.Put(it)) }
            }
            if (workspaces.current != BrioWorkspace.METADATA) chooseWorkspace(BrioWorkspace.METADATA)
            selectDestination(DesktopDestination.METADATA_SONGS)
            metadataStudio.showFiles(files, DesktopStrings["rs_from_resolve", "Identified in Brio Resolve"], edit = true, draft = draft)
        }
    }
    val identifyArgs = remember(playlists) {
        IdentifyArgs(
            identifyDesk, playlists,
            library = { incomplete -> metadataStudio.readAll().filter { !incomplete || it.wantsDetails }.map(Identified::of) },
            folder = { place -> metadataStudio.read(MetadataScanner.find(listOf(place), mutableListOf())).map(Identified::of) },
            files = { files -> metadataStudio.read(files).map(Identified::of) },
            onReview = ::reviewInMetadata,
        )
    }
    DisposableEffect(workspaces.current) {
        metadataStudio.home = if (workspaces.current == BrioWorkspace.METADATA) { { selectDestination(DesktopDestination.METADATA_SONGS) } } else null
        if (workspaces.current == BrioWorkspace.METADATA) metadataStudio.open = false
        onDispose { metadataStudio.home = null }
    }
    val analysisPage: @Composable (() -> Unit) -> Unit = { onDismiss ->
        DesktopAnalysisPage(
            selectedSong, playbackEngine::playingFile, { playerPosition.positionMs }, { playbackEngine.state.value.durationMs },
            onSeek = {
                if (!DesktopListenTogether.state.value.controlsLocked) {
                    playbackEngine.seekTo(it)
                    partySync.onLocalIntent()
                }
            },
            onDismiss = onDismiss,
        )
    }
    val pageFade = rememberPictureFade("workspace: page")
    val stillPages = com.music.bitchord.ui.components.LocalReduceMotion.current
    val workspaceSwitch = WorkspaceSwitch(
        workspaces.current,
        workspaces,
        // The last choice made is the one that counts, however fast they come.
        onChoose = { next -> pageFade.change(scope, animated = !stillPages && next != workspaces.current, BrioMotion.WORKSPACE) { chooseWorkspace(next) } },
    )
    // Brio Studio has a row of its own for this page; elsewhere it is one of Settings'.
    val studioPageOpen = workspaces.current == BrioWorkspace.STUDIO && overlays.settingsPage == DesktopSettingsPage.STUDIO

    fun openStudioPage() {
        openSettings()
        overlays.settingsPage = DesktopSettingsPage.STUDIO
    }

    fun goBack() {
        val from = here()
        val entry = navHistory.removeLastOrNull() ?: return
        if (entry.key == from.key) return
        navForward.add(from)
        goTo(entry)
    }

    fun goForward() {
        val from = here()
        val entry = navForward.removeLastOrNull() ?: return
        if (entry.key == from.key) return
        navHistory.add(from)
        goTo(entry)
    }

    /** Plays something search turned up, and keeps it among the recent searches. */
    fun playFound(song: Song) {
        recordSongSearch(song)
        playSong(song, source = DesktopQueueSource(DesktopStrings["search", "Search"], PlaybackSourceType.SEARCH))
    }

    fun openRecentSearch(entity: SearchHistoryEntity) {
        // Going back to a recent does not record it again, as on the phone.
        when (entity.entityType) {
            EntityType.TRACK -> playSong(
                Song(
                    videoId = entity.id,
                    title = entity.title,
                    artist = entity.subtitle,
                    thumbnailUrl = entity.artworkUrl,
                ),
                source = DesktopQueueSource(entity.title, PlaybackSourceType.SEARCH),
            )
            EntityType.ARTIST -> openArtist(entity.id, entity.title)
            EntityType.ALBUM, EntityType.PLAYLIST, EntityType.OTHER -> openBrowseItem(
                BrowseItem(
                    browseId = entity.id,
                    title = entity.title,
                    subtitle = entity.subtitle,
                    thumbnailUrl = entity.artworkUrl,
                    type = when (entity.entityType) { EntityType.ALBUM -> BrowseType.ALBUM; EntityType.PLAYLIST -> BrowseType.PLAYLIST; else -> BrowseType.OTHER },
                ),
            )
        }
    }

    val searchResults = when {
        searchLoading -> UiState.Loading
        searchError != null -> UiState.Error(searchError!!)
        searchCommitted -> UiState.Success(searchRows)
        else -> null
    }
    // The typed text leads the list, put there by the keystroke rather than taken from the
    // response; the shared page drops it, as the phone's does.
    val shownSuggestions = if (searchTyping && query.isNotBlank()) {
        listOf(query) + searchSuggestions.filterNot { it.equals(query, ignoreCase = true) }
    } else {
        emptyList()
    }

    fun openMoodGenre(item: MoodGenre) {
        selectedMoodGenre = item
        moodGenreShelves = UiState.Loading
    }

    LaunchedEffect(selectedMoodGenre, moodGenreReloads) {
        val item = selectedMoodGenre ?: return@LaunchedEffect
        if (moodGenreShelves !is UiState.Loading) return@LaunchedEffect
        DesktopSearchClient.moodGenreShelves(item.browseId, item.params).fold(
            onSuccess = { shelves ->
                moodGenreShelves = if (shelves.isEmpty()) {
                    UiState.Error("Nothing to explore here yet")
                } else {
                    UiState.Success(shelves)
                }
            },
            onFailure = { moodGenreShelves = UiState.Error(it.message ?: "Could not load this category") },
        )
    }

    // Default, Vinyl or Poster: the phone's player skins, picked by holding the artwork or in Settings.
    val nowPlayingStyle by DesktopNowPlayingStyle.layout.collectAsState()
    // The menu the shared player's "…" opens.
    var playerMenuOpen by remember(selectedSong?.videoId) { mutableStateOf(false) }
    // Requests the song menu sends the player (switch lyrics/queue, translate),
    // flipped here and consumed by it, and the player's state mirrored back so the
    // menu's rows say what is on screen. Not keyed to the track: the player's own
    // panel and translation state outlive a skip, so copies recreated per track
    // would contradict it until it next changed.
    val playerQueueToggle = remember { mutableStateOf(false) }
    val playerQueueShowing = remember { mutableStateOf(false) }
    val playerTranslateToggle = remember { mutableStateOf(false) }
    val playerShowingTranslation = remember { mutableStateOf(false) }
    // Where the player's "…" is, in window coordinates, so its menu hangs off it.
    val playerMenuAnchor = remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }

    /** The song menu's verbs for [song], as the player sheet offers them. */
    fun playerSongActions(song: Song) = DesktopSongActions(
        signedIn = youtubeSignedIn,
        disliked = song.videoId in dislikedIds,
        downloaded = downloads.any { it.videoId == song.videoId },
        downloadInProgress = song.videoId in downloadInProgress,
        sleepTimerMinutes = sleepTimerMinutes,
        sleepAfterTrack = sleepAfterTrack,
        onToggleDislike = ::toggleDislike,
        onAddToPlaylist = { playlistTarget = it },
        onDownload = ::downloadSong,
        onRemoveDownload = ::removeDownload,
        onStartRadio = ::startRadio,
        onPlayNext = ::playNext,
        onAddToQueue = ::addToQueue,
        // Both leave the player, the way opening a page from Android's sheet collapses it.
        onOpenAlbum = { id ->
            overlays.nowPlaying = false
            openAlbum(id)
        },
        onOpenArtist = { id ->
            overlays.nowPlaying = false
            openArtist(id, song.artist)
        },
        onSleepTimer = { minutes ->
            if (minutes == null) DesktopSleepTimer.cancel() else DesktopSleepTimer.start(minutes)
        },
        onSleepAfterTrack = { DesktopSleepTimer.startAfterTrack() },
        onShare = ::shareSong,
    )

    // What the shared player reads as settings, kept in step with the window's own.
    SideEffect {
        DesktopPlayerSettings.animatedCanvas.value = animatedCanvas
        DesktopPlayerSettings.fullBleedArtwork.value = fullBleedArtwork
        DesktopPlayerSettings.playerTheme.value =
            if (legacyMeshGradient) com.music.bitchord.data.settings.PlayerTheme.LEGACY
            else com.music.bitchord.data.settings.PlayerTheme.DEFAULT
        DesktopPlayerSettings.lyricsBlur.value = lyricsBlur
        DesktopPlayerSettings.syncedLyrics.value = syncedLyrics
        DesktopPlayerSettings.showNerdStats.value = showNerdStats
        DesktopPlayerSettings.smartFadeEnabled.value = automix
        DesktopPlayerSettings.smartAnalysis.value = playback.smartAnalysis
        DesktopPlayerSettings.smartMixInProgress.value = playback.mixing
        DesktopPlayerSettings.smartTransitionWindow.value = playback.transitionWindow
        DesktopPlayerSettings.lyricsSourceOrder.value =
            DesktopLyricsClient.enabledSources(lyricsOrder, lyricsOn).mapNotNull(::lyricsSourceNamed)
        DesktopPlayerHost.volumeLevel.value = volume
        DesktopPlayerHost.onVolumeChange = {
            volume = it
            persistence.saveString("volume", it.toString())
        }
        DesktopPlayerHost.openEqualizer = {
            overlays.audioOutput = false
            overlays.equalizer = true
        }
    }

    // The engine's measured stream, as the player's quality badge and stats line read it.
    // Only while it is the selected song's: after a skip, the last song's figures are nobody's.
    val measuredIsCurrent = playback.song?.videoId == selectedSong?.videoId
    LaunchedEffect(playback.streamFormat, playback.streamSourceId, measuredIsCurrent) {
        NerdStats.current.value = playback.streamFormat?.takeIf { measuredIsCurrent }?.nerdSnapshot(playback.streamSourceId)
    }
    SyncQualityIndicators(playback.phase(), selectedSong?.thumbnailUrl)
    LaunchedEffect(playback.betterCopy, audioQuality) {
        NerdStats.fallback.value = playback.betterCopy.badge(audioQuality == DesktopAudioQuality.LOSSLESS)
    }
    LaunchedEffect(playback.searchingBetter, playback.isLoading, audioQuality, selectedSong?.videoId) {
        // Before a streamed song's first sound, the sources are already being asked for its best copy.
        val choosing = playback.isLoading && audioQuality == DesktopAudioQuality.LOSSLESS &&
            selectedSong?.let { it.localPath == null && downloads.none { own -> own.videoId == it.videoId } } == true
        NerdStats.racingLossless.value = selectedSong?.videoId
            ?.takeIf { playback.searchingBetter || choosing }
            ?.let(::setOf)
            .orEmpty()
    }
    // Off the UI thread: reading the output device's name goes into Windows' audio stack, and on
    // the UI thread that call could stall and freeze the whole window on a song change.
    val exclusiveOutput by DesktopAudioDevices.exclusive.collectAsState()
    val pureOutput by DesktopPureMode.active.collectAsState()
    val pipelineViewed = DesktopPlayerHost.pipelineViewers.collectAsState().value > 0
    DesktopPlayerHost.readPipeline = playbackEngine::pipeline
    DesktopPlayerHost.levelWith = playbackEngine::levelWith
    LaunchedEffect(playback.streamFormat, playback.isPlaying, playback.volume, exclusiveOutput, pureOutput, pipelineViewed, outputPrecision) {
        // Negotiation runs on the audio thread. Refresh after it settles and while an exclusive
        // route could fall back, even if no playback metadata changed.
        do {
            DesktopPlayerHost.pipeline.value = withContext(Dispatchers.IO) { playbackEngine.pipeline() }
            kotlinx.coroutines.delay(500)
        } while (playback.isPlaying && (pipelineViewed || exclusiveOutput || pureOutput || DesktopPlayerHost.pipeline.value.device?.exclusive == true))
        DesktopPlayerHost.pipeline.value = withContext(Dispatchers.IO) { playbackEngine.pipeline() }
    }
    LaunchedEffect(Unit) { DesktopPlayerHost.pipeline.collect { NerdStats.output.value = it.outputLine?.let { line -> "Playing as $line" } } }
    DesktopAudioPages.open = { page ->
        // Brio Reference has these pages in its own sidebar.
        val own = if (workspaces.current == BrioWorkspace.REFERENCE) referencePageOf(page) else null
        if (own != null) {
            overlays.nowPlaying = false
            selectDestination(own)
        } else {
            openSettings()
            overlays.settingsPage = page
        }
    }
    DesktopPlayerHost.pipelineDialog = { onDismiss ->
        DesktopAudioPipelineDialog(
            format = playback.streamFormat,
            sourceName = playback.streamSourceId?.let { id ->
                sourceConfigs.firstOrNull { it.id == id }?.displayName
            },
            pipeline = DesktopPlayerHost.pipeline.collectAsState().value,
            onDismiss = onDismiss,
        )
    }

    // What the player and the lyrics column beside the page both read, worked out once for the two.
    val sharedLyrics = lyrics?.lines
    val sharedLyricsSource = remember(lyrics) { lyrics?.source?.let(::lyricsSourceNamed) }
    val sharedLyricsUnavailable = !lyricsLoading && sharedLyrics.isNullOrEmpty()
    val providerStates = remember(lyricsOrder, lyricsOn, sharedLyricsSource, lyricsLoading) {
        DesktopLyricsClient.enabledSources(lyricsOrder, lyricsOn)
            .mapNotNull(::lyricsSourceNamed)
            .associateWith { source ->
                when {
                    source == sharedLyricsSource -> LyricsProviderState.FOUND
                    lyricsProviderResults.value[source] != null -> lyricsProviderResults.value.getValue(source)
                    lyricsLoading -> LyricsProviderState.FETCHING
                    else -> LyricsProviderState.NOT_FETCHED
                }
            }
    }

    // Every provider the song menu's lyrics drawer lists — all of them, in the
    // saved order, not just the enabled ones — each carrying what its last race
    // turned up so the row can read "Found", "Not found" or "Searching…". The
    // winner is the one the sheet shows now.
    val menuLyricsProviders = remember(
        lyricsOrder,
        lyricsOn,
        lyricsOnly,
        lyricsLoading,
        lyrics?.source,
        lyricsProviderResults.value,
    ) {
        val currentLabel = lyrics?.source
        val asked = lyricsOnly?.let { listOf(it) } ?: DesktopLyricsClient.enabledSources(lyricsOrder, lyricsOn)
        lyricsOrder.map { label ->
            val source = lyricsSourceNamed(label)
            val state = when {
                label == currentLabel -> LyricsProviderState.FOUND
                source != null && lyricsProviderResults.value[source] != null -> lyricsProviderResults.value.getValue(source)
                lyricsLoading && label in asked -> LyricsProviderState.FETCHING
                else -> LyricsProviderState.NOT_FETCHED
            }
            DesktopLyricsProviderRow(label, state, label == currentLabel)
        }
    }

    // The queue's edits, for the player's queue and the queue column alike.
    fun removeFromQueue(at: Int) {
        if (DesktopListenTogether.state.value.controlsLocked) return
        val edited = liveQueue.removeAt(at)
        if (edited !== liveQueue) {
            liveQueue = edited
            saveQueue()
            partySyncHolder[0]?.onLocalIntent()
        }
    }

    fun moveInQueue(from: Int, to: Int) {
        if (DesktopListenTogether.state.value.controlsLocked) return
        val edited = liveQueue.move(from, to)
        if (edited !== liveQueue) {
            liveQueue = edited
            saveQueue()
            partySyncHolder[0]?.onLocalIntent()
        }
    }

    // Clears what the listener queued by hand, as the phone's Clear does; the album and AutoPlay
    // stay where they are.
    fun clearQueue() {
        if (DesktopListenTogether.state.value.controlsLocked) return
        val edited = liveQueue.withoutUserQueue()
        if (edited === liveQueue) return
        liveQueue = edited
        saveQueue()
        partySyncHolder[0]?.onLocalIntent()
    }

    fun seekPlayer(target: Long) {
        if (DesktopListenTogether.state.value.controlsLocked) return
        val duration = playback.durationMs
        playbackEngine.seekTo(
            if (duration > 0) target.coerceIn(0L, duration) else target.coerceAtLeast(0L),
        )
        partySyncHolder[0]?.onLocalIntent()
    }

    val focusManager = LocalFocusManager.current
    val keySeek = remember { longArrayOf(0L, 0L) } // last arrow-key target, and when
    DesktopKeys.playFiles = { paths ->
        val studio = DesktopKeys.dropStudio
        if (studio != null) studio(paths) else if (DesktopKeys.dropAdds) files.addFolders(paths) { localMusicRevision++ } else scope.launch {
            val songs = withContext(Dispatchers.IO) { DesktopLocalMusic.songsFrom(paths) }
            if (songs.isEmpty()) {
                DesktopTrackLog.log("drop: nothing playable in ${paths.size} item(s)")
            } else {
                DesktopTrackLog.log("drop: playing ${songs.size} file(s)")
                playSongs(songs, source = DesktopQueueSource(DesktopStrings["local_music", "Local Music"], PlaybackSourceType.BROWSE))
            }
        }
    }
    // The keyboard shortcuts, at the window, ahead of focus; see [DesktopKeys].
    DesktopKeys.handle = handler@{ event ->
        if (event.type != KeyEventType.KeyDown || DesktopKeys.menus.get() > 0) return@handler false
        val shortcut = event.isShortcutPressed()
        // In a text field only the Ctrl shortcuts that mean nothing there; the rest is typing.
        val typing = DesktopKeys.typing.get() > 0
        if (typing && !(shortcut && event.key in TYPING_SAFE_KEYS)) return@handler false
        when {
            shortcut && (event.key == Key.F || event.key == Key.K) -> {
                searchFocusRequested = true
                true
            }
            shortcut && event.key == Key.L -> {
                selectedSong?.let(::toggleLike)
                true
            }
            shortcut && event.key == Key.Comma -> {
                openSettings()
                true
            }
            event.key == Key.Spacebar && !shortcut -> {
                if (selectedSong != null) togglePlayPauseFromUser()
                true
            }
            event.key == Key.DirectionRight && shortcut -> {
                playNext()
                true
            }
            event.key == Key.DirectionLeft && shortcut -> {
                playPrevious()
                true
            }
            (event.key == Key.DirectionRight || event.key == Key.DirectionLeft) && !event.isAltPressed -> {
                if (selectedSong != null) {
                    val step = if (event.key == Key.DirectionRight) SEEK_STEP_MS else -SEEK_STEP_MS
                    // Presses in quick succession add up, before the engine has reported the first.
                    val now = System.currentTimeMillis()
                    val from = if (now - keySeek[1] < KEY_SEEK_CHAIN_MS) keySeek[0] else playbackEngine.state.value.positionMs
                    val target = (from + step).coerceAtLeast(0L)
                    keySeek[0] = target
                    keySeek[1] = now
                    seekPlayer(target)
                }
                true
            }
            (event.key == Key.DirectionUp || event.key == Key.DirectionDown) && shortcut -> {
                val step = if (event.key == Key.DirectionUp) VOLUME_STEP else -VOLUME_STEP
                volume = (volume + step).coerceIn(0f, 1f)
                persistence.saveString("volume", volume.toString())
                true
            }
            event.key == Key.Slash && event.isShiftPressed -> {
                shortcutsShown = true
                true
            }
            // Here, with the window, so it works whatever has focus; inside the page it did nothing
            // once a click on empty space had cleared focus.
            event.key == Key.F11 -> {
                DesktopWindowMode.toggle()
                true
            }
            event.key == Key.Escape && DesktopWindowMode.fullScreen.value -> {
                DesktopWindowMode.exit()
                true
            }
            else -> false
        }
    }

    // What the mini player shows and drives; see [DesktopMiniPlayer].
    SideEffect {
        DesktopMiniPlayer.connect(
            DesktopMiniPlayer.Link(
                playback = playbackEngine.state,
                controls = DesktopMiniPlayer.Controls(
                    playPause = { togglePlayPauseFromUser() },
                    next = { playNext() },
                    previous = { playPrevious() },
                    seek = { seekPlayer(it) },
                ),
            ),
        )
    }

    val look by DesktopAppearanceSettings.look.collectAsState()
    val refined = look.refined
    BrioTheme(playing = selectedSong?.thumbnailUrl) {
        val ambientBackdrop by DesktopAppearanceSettings.ambientBackdrop.collectAsState()
        val hoverEffectsOn by DesktopAppearanceSettings.hoverEffects.collectAsState()
        val windowActions = LocalDesktopWindowActions.current
        CompositionLocalProvider(
            LocalContentColor provides PanelInk,
            LocalNowPlaying provides selectedSong,
            LocalPlaying provides playback.isPlaying,
            // Home tints itself to the cover under the mouse, and lets go when the mouse leaves it.
            LocalCardHoverArt provides { url: String, hovered: Boolean ->
                if (hovered) homeHoverArt = url else if (homeHoverArt == url) homeHoverArt = null
            },
            androidx.compose.foundation.LocalIndication provides if (LocalDesktopInk.current.light) DesktopIndication.OnLight else DesktopIndication.OnDark,
        ) {
            // The lyrics or queue column, shared by the page's side panel and Hardware Mode.
            val playerSidePanel: @Composable (DesktopSidePanel, Song) -> Unit = { which, current ->
                when (which) {
                    DesktopSidePanel.LYRICS -> LyricsSidePanel(
                        song = current,
                        isPlaying = playback.isPlaying,
                        position = playerPosition,
                        lyrics = sharedLyrics,
                        lyricsSource = sharedLyricsSource,
                        lyricsProviderStates = providerStates,
                        onSelectLyricsProvider = { source -> lyricsOnly = source.label },
                        lyricsUnavailable = sharedLyricsUnavailable,
                        onSeek = ::seekPlayer,
                        modifier = Modifier.fillMaxSize(),
                    )
                    DesktopSidePanel.QUEUE -> QueueSidePanel(
                        queue = liveQueue.songs,
                        queueIndex = liveQueue.index,
                        autoplayEnabled = DesktopAutoplay.enabled(partyState, autoplay),
                        onJumpTo = ::playQueueIndex,
                        onRemove = ::removeFromQueue,
                        onMove = ::moveInQueue,
                        onClear = ::clearQueue,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            DesktopFrame(
                art = {
                    StudioArt(
                        hovered = homeHoverArt.takeIf { hoverEffectsOn },
                        playing = selectedSong?.thumbnailUrl,
                        page = (openedCollection?.let { it.thumbnailUrl ?: it.songs.firstOrNull()?.thumbnailUrl } ?: replaySummary.songs.firstOrNull()?.song?.thumbnailUrl.takeIf { overlays.replay })
                            .takeIf { overlays.settingsPage == null },
                    )
                },
                // The phone's page is black, not the near-black of its cards.
                containerColor = if (refined) LocalBrioTokens.current.ground else DesktopBackground,
                // Only Replay dresses itself unless ambient backdrop is on; everywhere else the chrome sits on the plain surface.
                backdrop = { transparentBase ->
                    val ambientArtworkUrl = replaySummary.songs.firstOrNull()?.song?.thumbnailUrl
                        .takeIf { overlays.replay }
                        ?: homeHoverArt.takeIf { hoverEffectsOn }
                        ?: selectedSong?.thumbnailUrl.takeIf { ambientBackdrop }
                    if (refined) RefinedAtmosphere(ambientArtworkUrl, transparentBase) else DesktopPageBackdrop(
                        artworkUrl = ambientArtworkUrl,
                        transparentBase = transparentBase,
                    )
                },
                // A click on nothing in particular takes focus out of a text field, as on any
                // desktop: the space bar is the player's again. Anything clickable keeps its click.
                modifier = Modifier.pointerInput(Unit) {
                    detectTapGestures { focusManager.clearFocus() }
                }.onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyUp) return@onPreviewKeyEvent false
                    when {
                        event.key == Key.MediaPlayPause -> {
                            if (selectedSong != null) togglePlayPauseFromUser()
                            true
                        }
                        event.key == Key.MediaNext -> {
                            playNext()
                            true
                        }
                        event.key == Key.MediaPrevious -> {
                            playPrevious()
                            true
                        }
                        event.key == Key.DirectionLeft && event.isAltPressed && !overlays.nowPlaying -> {
                            goBack()
                            true
                        }
                        event.key == Key.DirectionRight && event.isAltPressed && !overlays.nowPlaying -> {
                            goForward()
                            true
                        }
                        DesktopPlatform.isMac && event.isMetaPressed && event.key == Key.Comma -> {
                            openSettings()
                            true
                        }

                        DesktopPlatform.isMac && event.isMetaPressed && event.key == Key.F -> {
                            searchFocusRequested = true
                            true
                        }
                        DesktopPlatform.isMac && event.isMetaPressed && event.key == Key.W -> {
                            windowActions?.close?.invoke()
                            true
                        }
                        DesktopPlatform.isMac && event.isMetaPressed && event.key == Key.M -> {
                            windowActions?.minimize?.invoke()
                            true
                        }
                        // One layer at a time, innermost first: the player's own side panel, then
                        // the player.
                        event.key == Key.Escape -> when {
                            // The player's own layers first — the lyrics, the queue, a
                            // drawer — in the order Android's back reaches them.
                            overlays.nowPlaying && PlayerBack.dispatch() -> true
                            overlays.nowPlaying -> {
                                overlays.nowPlaying = false
                                true
                            }
                            overlays.sidePanel != null -> {
                                overlays.sidePanel = null
                                true
                            }
                            // A page of Settings steps back the way the back button does, unless
                            // one of its prompts is up over it.
                            overlays.settingsPage != null &&
                                !overlays.lastfmLogin && !overlays.listenBrainzToken && !overlays.discordToken -> {
                                goBack()
                                true
                            }
                            else -> false
                        }
                        else -> false
                    }
                },
                topBar = { compact ->
                    val avatar = activeAccount?.profiles?.firstOrNull { it.profileId == activeProfileId }?.avatar?.takeIf { it.isNotBlank() }
                        ?: activeAccount?.avatar?.takeIf { it.isNotBlank() }
                        ?: activeAccount?.profiles?.firstOrNull()?.avatar?.takeIf { it.isNotBlank() }
                    if (refined) RefinedTopBar(
                        RefinedTopBarArgs(
                            compact = compact,
                            query = query,
                            onQueryChange = { text ->
                                editQuery(text)
                                if (destination != DesktopDestination.SEARCH || overlays.settingsPage != null) {
                                    selectDestination(DesktopDestination.SEARCH)
                                }
                            },
                            onSearch = ::search,
                            focusSearch = searchFocusRequested,
                            onSearchFocused = { searchFocusRequested = false },
                            canGoBack = navHistory.isNotEmpty(),
                            onBack = ::goBack,
                            canGoForward = navForward.isNotEmpty(),
                            onForward = ::goForward,
                            avatar = avatar,
                            onOpenAccounts = { overlays.accounts = true },
                            volume = playback.volume,
                            onVolumeChange = {
                                volume = it
                                persistence.saveString("volume", it.toString())
                            },
                            onOpenAudioOutput = { overlays.audioOutput = true },
                            onOpenLyrics = { overlays.toggleSidePanel(DesktopSidePanel.LYRICS) },
                            onOpenQueue = { overlays.toggleSidePanel(DesktopSidePanel.QUEUE) },
                            sidePanel = overlays.sidePanel,
                            onOpenStudio = ::openStudioPage,
                            switch = workspaceSwitch,
                        ),
                    ) else DesktopTopBar(
                        compact = compact,
                        switch = workspaceSwitch,
                        song = selectedSong,
                        isPlaying = playback.isPlaying,
                        isLoading = playback.isLoading || playback.buffering,
                        previousEnabled = liveQueue.hasPrevious || pastStart,
                        volume = playback.volume,
                        shuffle = shuffle,
                        repeatMode = repeatMode,
                        onPlayPause = { if (selectedSong != null) togglePlayPauseFromUser() },
                        onPrevious = ::playPrevious,
                        onNext = ::playNext,
                        onShuffleChange = ::setShuffle,
                        onRepeatModeChange = {
                            repeatMode = it
                            persistence.saveString("repeat_mode", it.name)
                        },
                        onOpenNowPlaying = { overlays.nowPlaying = true },
                        onVolumeChange = {
                            volume = it
                            persistence.saveString("volume", it.toString())
                        },
                        onOpenAudioOutput = { overlays.audioOutput = true },
                        // A second click on the same button puts the column away, as in Apple Music.
                        onOpenLyrics = { overlays.toggleSidePanel(DesktopSidePanel.LYRICS) },
                        onOpenQueue = { overlays.toggleSidePanel(DesktopSidePanel.QUEUE) },
                        sidePanel = overlays.sidePanel,
                        accountAvatar = avatar,
                        onOpenAccounts = { DesktopTrackLog.log("accounts: opening the switcher"); overlays.accounts = true },
                        canGoBack = navHistory.isNotEmpty(),
                        onBack = ::goBack,
                    )
                },
                sidebar = {
                    if (refined) RefinedSidebar(
                        RefinedSidebarArgs(
                            destination = destination,
                            onDestinationPage = overlays.settingsPage == null && openedCollection == null && openedArtist == null && !overlays.replay,
                            settingsOpen = overlays.settingsPage != null && !studioPageOpen,
                            accountPlaylists = sidebarAccountPlaylists,
                            localPlaylists = playlists,
                            openedCollectionId = openedCollection?.browseId.takeIf { overlays.settingsPage == null },
                            onDestination = ::selectDestination,
                            onOpenAccountPlaylist = { openShelfItem(it, PLAYLISTS_SHELF) },
                            onOpenLocalPlaylist = ::openPlaylist,
                            onNewPlaylist = { overlays.playlistDialog = true },
                            onOpenSettings = ::openSettings,
                            switch = workspaceSwitch,
                            studioOpen = studioPageOpen,
                            onStudio = ::openStudioPage,
                            onPlayerStyle = { DesktopNowPlayingStyle.pickerOpen.value = true },
                            valueOf = { if (it == DesktopDestination.METADATA_SONGS) repairShare(metadataStudio) else "" },
                        ),
                    ) else DesktopSidebar(
                        switch = workspaceSwitch,
                        studioOpen = studioPageOpen,
                        onStudio = ::openStudioPage,
                        destination = destination,
                        settingsOpen = overlays.settingsPage != null && !studioPageOpen,
                        accountPlaylists = sidebarAccountPlaylists,
                        localPlaylists = playlists,
                        openedCollectionId = openedCollection?.browseId,
                        query = query,
                        onQueryChange = { text ->
                            editQuery(text)
                            if (destination != DesktopDestination.SEARCH || overlays.settingsPage != null) {
                                selectDestination(DesktopDestination.SEARCH)
                            }
                        },
                        onSearch = ::search,
                        onDestinationSelected = ::selectDestination,
                        onOpenAccountPlaylist = { openShelfItem(it, PLAYLISTS_SHELF) },
                        onOpenLocalPlaylist = ::openPlaylist,
                        onOpenSettings = ::openSettings,
                        focusSearch = searchFocusRequested,
                        onSearchFocused = { searchFocusRequested = false },
                    )
                },
                playerBar = {
                    Column {
                    // A playback problem worth knowing about, such as a lost device or a failed
                    // switch of version; cleared when play is pressed or the next track starts.
                    if (refined) BrioNoticeHost(Modifier.align(Alignment.CenterHorizontally))
                    playback.error?.let { DesktopPlaybackNotice(it) }
                    val current = selectedSong
                    if (current != null) {
                        DesktopPlayerBar(
                            song = current,
                            covered = overlays.nowPlaying,
                            isPlaying = playback.isPlaying,
                            isLoading = playback.isLoading || playback.buffering,
                            liked = current.videoId in likedIds,
                            previousEnabled = liveQueue.hasPrevious || pastStart,
                            positionMs = { playerPosition.positionMs },
                            durationMs = playback.durationMs,
                            volume = playback.volume,
                            shuffle = shuffle,
                            repeatMode = repeatMode,
                            sidePanel = overlays.sidePanel,
                            onPlayPause = ::togglePlayPauseFromUser,
                            onPrevious = ::playPrevious,
                            onNext = ::playNext,
                            onSeek = ::seekPlayer,
                            onShuffleChange = ::setShuffle,
                            onRepeatModeChange = {
                                repeatMode = it
                                persistence.saveString("repeat_mode", it.name)
                            },
                            onToggleLike = { toggleLike(current) },
                            onOpenNowPlaying = { overlays.nowPlaying = true },
                            onVolumeChange = {
                                volume = it
                                persistence.saveString("volume", it.toString())
                            },
                            onOpenAudioOutput = { overlays.audioOutput = true },
                            onOpenLyrics = { overlays.toggleSidePanel(DesktopSidePanel.LYRICS) },
                            onOpenQueue = { overlays.toggleSidePanel(DesktopSidePanel.QUEUE) },
                        )
                    }
                    }
                },
                bottomBar = { compact ->
                    DesktopBottomChrome(
                        compact = compact,
                        workspace = workspaces.current,
                        destination = destination,
                        song = selectedSong,
                        isPlaying = playback.isPlaying,
                        onDestinationSelected = ::selectDestination,
                        onExpand = { overlays.nowPlaying = true },
                        onPlayPause = { if (selectedSong != null) togglePlayPauseFromUser() },
                        onNext = ::playNext,
                    )
                },
                trailing = {
                    val current = selectedSong
                    DesktopSidePanelColumn(
                        panel = overlays.sidePanel.takeIf { current != null },
                        onClose = { overlays.sidePanel = null },
                        onSelect = { overlays.sidePanel = it },
                    ) { which ->
                        if (current == null) return@DesktopSidePanelColumn
                        if (refined && which == DesktopSidePanel.QUEUE) {
                            RefinedQueue(
                                RefinedQueueArgs(
                                    liveQueue.songs, liveQueue.index, playback.isPlaying,
                                    autoplay = DesktopAutoplay.enabled(partyState, autoplay),
                                    locked = partyState.controlsLocked,
                                    ::playQueueIndex, ::removeFromQueue, ::moveInQueue, ::clearQueue, ::openMenu,
                                ),
                            )
                        } else playerSidePanel(which, current)
                    }
                },
                overlay = {
                    DesktopPlayerSheet(
                        visible = overlays.nowPlaying && selectedSong != null,
                        onDismiss = {
                            DesktopWindowMode.exit()
                            overlays.nowPlaying = false
                        },
                    ) { windowWidth, windowHeight ->
                        val current = selectedSong ?: return@DesktopPlayerSheet
                        val playerSong = trackLinks?.takeIf { it.videoId == current.videoId }
                            ?.let { extra ->
                                current.copy(
                                    artistId = current.artistId ?: extra.artistId,
                                    // Same as on the phone: the watch-queue lookup
                                    // is what carries a channel per credited
                                    // artist, so it is what makes every name in
                                    // the credit line openable.
                                    artists = current.artists.ifEmpty { extra.artists },
                                    albumId = current.albumId ?: extra.albumId,
                                    albumName = current.albumName ?: extra.albumName,
                                )
                            }
                            ?: current
                        // Hardware Mode: the machine is the player, on the same engine and queue.
                        val playerStyle = DesktopNowPlayingStyle.style.collectAsState().value
                        val hardware = DesktopHardwareMode.machineFor(playerStyle, DesktopHardwareMode.boombox.collectAsState().value)
                            ?.takeIf { DesktopHardwareMode.modes.collectAsState().value[playerStyle] == DisplayMode.HARDWARE }
                        if (hardware != null) {
                            DesktopHardwarePlayer(
                                HardwarePlayerArgs(
                                    song = playerSong,
                                    queue = liveQueue.songs,
                                    queueIndex = liveQueue.index,
                                    isPlaying = playback.isPlaying,
                                    isLoading = playback.isLoading || playback.buffering,
                                    position = playerPosition,
                                    durationMs = playback.durationMs,
                                    liked = current.videoId in likedIds,
                                    shuffle = shuffle,
                                    repeat = repeatMode,
                                    hasPrevious = liveQueue.hasPrevious,
                                    hasNext = liveQueue.hasNext,
                                    onPlayPause = ::togglePlayPauseFromUser,
                                    onPrevious = ::playPrevious,
                                    onNext = ::playNext,
                                    onSeek = ::seekPlayer,
                                    onToggleLike = { toggleLike(current) },
                                    onToggleShuffle = { setShuffle(!shuffle) },
                                    onSetRepeat = {
                                        repeatMode = it
                                        persistence.saveString("repeat_mode", it.name)
                                    },
                                    onOpenOutput = { overlays.audioOutput = true },
                                    onOpenMenu = { bounds ->
                                        playerMenuAnchor.value = bounds
                                        playerMenuOpen = true
                                    },
                                    sidePanel = playerSidePanel,
                                    lyrics = sharedLyrics,
                                    lyricsUnavailable = sharedLyricsUnavailable,
                                ),
                                hardware,
                            )
                        } else
                        // The style's own record, rim and bar size; see [DesktopPlayerStyle].
                        CompositionLocalProvider(
                            com.music.bitchord.ui.player.LocalPlayerLookOverride provides
                                playerStyle.lookFor(playerPosition, edge = DesktopNowPlayingStyle.posterEdge.collectAsState().value),
                        ) {
                        NowPlayingScreen(
                            song = playerSong,
                            isPlaying = playback.isPlaying,
                            isLoading = playback.isLoading || playback.buffering,
                            position = playerPosition,
                            durationMs = playback.durationMs,
                            audioVersionSwitching = false,
                            qualityUpgraded = false,
                            queue = liveQueue.songs,
                            queueIndex = liveQueue.index,
                            hasPrevious = liveQueue.hasPrevious,
                            hasNext = liveQueue.hasNext,
                            repeatMode = when (repeatMode) {
                                DesktopRepeatMode.OFF -> RepeatModes.OFF
                                DesktopRepeatMode.ONE -> RepeatModes.ONE
                                DesktopRepeatMode.ALL -> RepeatModes.ALL
                            },
                            shuffleEnabled = shuffle,
                            autoplayEnabled = DesktopAutoplay.enabled(partyState, autoplay),
                            signedIn = youtubeSignedIn,
                            accountName = activeAccount?.profiles?.firstOrNull { it.profileId == activeProfileId }?.name?.takeIf(String::isNotBlank)
                                ?: activeAccount?.name?.takeIf(String::isNotBlank),
                            likeStatus = when (current.videoId) {
                                in likedIds -> LikeStatus.LIKE
                                in dislikedIds -> LikeStatus.DISLIKE
                                else -> LikeStatus.INDIFFERENT
                            },
                            onToggleLike = { toggleLike(current) },
                            onPlayPause = ::togglePlayPauseFromUser,
                            onNext = ::playNext,
                            onPrevious = ::playPrevious,
                            onBlockedControl = {
                                DesktopPlayerHost.showMessage("Only the party host can change playback")
                            },
                            onSeek = ::seekPlayer,
                            onSeekFraction = { fraction ->
                                val duration = playbackEngine.state.value.durationMs
                                if (duration > 0) seekPlayer((fraction * duration).toLong())
                            },
                            onToggleShuffle = { setShuffle(!shuffle) },
                            // The phone's order: off, all, one.
                            onCycleRepeat = {
                                repeatMode = when (repeatMode) {
                                    DesktopRepeatMode.OFF -> DesktopRepeatMode.ALL
                                    DesktopRepeatMode.ALL -> DesktopRepeatMode.ONE
                                    DesktopRepeatMode.ONE -> DesktopRepeatMode.OFF
                                }
                                persistence.saveString("repeat_mode", repeatMode.name)
                            },
                            onToggleAutoplay = {
                                setAutoplay(!DesktopAutoplay.enabled(DesktopListenTogether.state.value, autoplay))
                            },
                            onJumpTo = ::playQueueIndex,
                            onRemoveFromQueue = ::removeFromQueue,
                            onMoveInQueue = ::moveInQueue,
                            onClearQueue = ::clearQueue,
                            // The same song menu as every page (Download, Play next, ...). Left out, Queue and Autoplay
                            // rows opened no menu at all, so they could not be downloaded.
                            onQueueSongMenu = { _, song -> openMenu(song) },
                            onOpenMenu = {
                                // The shared player's "…" records where it was pressed.
                                playerMenuAnchor.value = com.music.bitchord.ui.components.MenuAnchor.consume()
                                playerMenuOpen = true
                            },
                            onOpenAlbum = { id ->
                                overlays.nowPlaying = false
                                openAlbum(id)
                            },
                            // The lead credit carries the track's own channel
                            // id and opens straight away; anyone else on the
                            // line has no id, so the page is found from the
                            // name — and only when the answer is that name
                            // exactly, so a fragment like "2115" opens nothing
                            // rather than White 2115.
                            onOpenArtist = { id, name ->
                                overlays.nowPlaying = false
                                if (id != null) {
                                    openArtist(id, name)
                                } else {
                                    scope.launch {
                                        YtMusicRepository.findArtistPageId(name).getOrNull()
                                            ?.let { found -> openArtist(found, name) }
                                    }
                                }
                            },
                            onOpenPlaybackSource = {
                                val id = playerSong.playbackSourceId
                                overlays.nowPlaying = false
                                if (playerSong.playbackSourceType == PlaybackSourceType.BROWSE && id != null) {
                                    openAlbum(id)
                                }
                            },
                            onListenTogether = {
                                overlays.nowPlaying = false
                                overlays.listenTogether = true
                            },
                            lyrics = sharedLyrics,
                            lyricsSource = sharedLyricsSource,
                            lyricsProviderStates = providerStates,
                            onSelectLyricsProvider = { source -> lyricsOnly = source.label },
                            lyricsUnavailable = sharedLyricsUnavailable,
                            lyricsOffsetOpen = false,
                            onDismissLyricsOffset = {},
                            windowWidth = windowWidth,
                            windowHeight = windowHeight,
                            layout = nowPlayingStyle,
                            onOpenLayoutPicker = { DesktopNowPlayingStyle.pickerOpen.value = true },
                            playerQueueToggle = playerQueueToggle,
                            playerQueueShowing = playerQueueShowing,
                            playerTranslateToggle = playerTranslateToggle,
                            playerShowingTranslation = playerShowingTranslation,
                        )
                        }
                        // The sheet's own origin in the window, so the menu below can be
                        // placed on the "…" button the player reports in window terms.
                        val sheetOrigin = remember { mutableStateOf(Offset.Zero) }
                        Spacer(
                            Modifier
                                .matchParentSize()
                                .onGloballyPositioned { sheetOrigin.value = it.positionInWindow() },
                        )
                        if (playerMenuOpen) {
                            // Hung off the "…" itself, wherever the layout put it. Read in
                            // the offset block, so the sheet moving relays this out and
                            // recomposes nothing.
                            val anchorSize = playerMenuAnchor.value?.let { anchor ->
                                with(LocalDensity.current) { DpSize(anchor.width.toDp(), anchor.height.toDp()) }
                            } ?: DpSize(34.dp, 34.dp)
                            Box(
                                Modifier
                                    .offset {
                                        val anchor = playerMenuAnchor.value
                                            ?: return@offset IntOffset(
                                                (windowWidth.roundToPx() - 34.dp.roundToPx()) / 2,
                                                (windowHeight.roundToPx() - 34.dp.roundToPx()) / 2,
                                            )
                                        IntOffset(
                                            (anchor.left - sheetOrigin.value.x).roundToInt(),
                                            (anchor.top - sheetOrigin.value.y).roundToInt(),
                                        )
                                    }
                                    .size(anchorSize),
                            ) {
                                DesktopSongMenuFor(
                                    song = playerSong,
                                    liked = current.videoId in likedIds,
                                    actions = playerSongActions(current),
                                    onToggleLike = { toggleLike(current) },
                                    onRevertToOriginal = {
                                        DesktopOriginalVersion.pin(current.videoId)
                                        playbackEngine.reloadCurrent()
                                    }.takeIf {
                                        playback.streamSourceId != null &&
                                            playback.streamSourceId != "youtube" &&
                                            DesktopMusicSources.hasYouTubeOriginal(current) &&
                                            !DesktopOriginalVersion.isPinned(current.videoId)
                                    },
                                    onUpgradeQuality = {
                                        DesktopOriginalVersion.clear(current.videoId)
                                        playbackEngine.reloadCurrent(forceSourceRefresh = true)
                                    }.takeIf { DesktopOriginalVersion.isPinned(current.videoId) },
                                    onSwitchLyricsQueue = {
                                        playerMenuOpen = false
                                        playerQueueToggle.value = true
                                    },
                                    queueShowing = playerQueueShowing.value,
                                    onTranslate = {
                                        playerMenuOpen = false
                                        playerTranslateToggle.value = true
                                    },
                                    showingTranslation = playerShowingTranslation.value,
                                    translateEnabled = !sharedLyrics.isNullOrEmpty(),
                                    lyricsProviders = menuLyricsProviders,
                                    onSelectLyricsProvider = { label ->
                                        lyricsOnly = label
                                        DesktopLyricsMemory.choose(current.videoId, label)
                                    },
                                    onSearchLyrics = { title, artist -> searchLyrics(title, artist) },
                                    onWrongLyrics = lyrics?.source?.let { shown ->
                                        {
                                            DesktopLyricsMemory.markWrong(current.videoId, shown)
                                            lyricsHidden = DesktopLyricsMemory.wrong(current.videoId).size
                                            lyricsOnly = null
                                            lyricsSearchTick++
                                            DesktopPlayerHost.showMessage("Looking for other lyrics\u2026")
                                        }
                                    }.takeIf { lyricsQuery == null },
                                    hiddenLyrics = lyricsHidden,
                                    onRestoreLyrics = {
                                        DesktopLyricsMemory.clearWrong(current.videoId)
                                        lyricsHidden = 0
                                        lyricsSearchTick++
                                    },
                                    lyricsOffsetMs = lyricsOffsetMs,
                                    onSetLyricsOffset = { DesktopPlayerSettings.setLyricsOffsetMs(it) },
                                    onDismiss = { playerMenuOpen = false },
                                )
                            }
                        }
                        val message by DesktopPlayerHost.messages.collectAsState()
                        LaunchedEffect(message) {
                            if (message != null) {
                                delay(2_500)
                                DesktopPlayerHost.messages.value = null
                            }
                        }
                        message?.let { text ->
                            Text(
                                text = text,
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 36.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.Black.copy(alpha = 0.72f))
                                    .padding(horizontal = 18.dp, vertical = 10.dp),
                            )
                        }
                    }
                    if (overlays.accounts) {
                        DesktopAccountSelector(
                            accounts = accounts,
                            activeAccountId = activeAccountId,
                            activeProfileId = activeProfileId,
                            busy = signInBusy != null,
                            onSelect = { account, profile ->
                                DesktopAccounts.select(account.accountId, profile.profileId)
                                activeAccountId = account.accountId
                                activeProfileId = profile.profileId
                            },
                            onAddAccount = { overlays.accounts = false; overlays.signIn = true },
                            onRemoveAccount = { account ->
                                scope.launch {
                                    accounts = withContext(Dispatchers.IO) {
                                        DesktopAccounts.remove(account.accountId)
                                        DesktopAccounts.accounts()
                                    }
                                    activeAccountId = DesktopAccounts.activeAccountId()
                                    activeProfileId = DesktopAccounts.activeProfileId()
                                }
                            },
                            onOpenSettings = { overlays.accounts = false; openSettings() },
                            onDismiss = { overlays.accounts = false },
                        )
                    }

                    if (spotifyImportOpen) {
                        DesktopSpotifyImportDialog(
                            signedIn = youtubeSignedIn,
                            onImported = ::importSpotifyPlaylist,
                            onDismiss = { spotifyImportOpen = false },
                        )
                    }

                    if (overlays.signIn) {
                        DesktopSignInDialog(
                            busy = signInBusy,
                            error = signInError,
                            webSignIn = DesktopWebSignIn.available,
                            onWebSignIn = {
                                webSignInJob?.cancel()
                                webSignInJob = scope.launch {
                                    signInError = null
                                    signInBusy = WEB_SIGN_IN
                                    try {
                                        val cookie = DesktopWebSignIn.captureYouTube()
                                        signIn(cookie, WEB_SIGN_IN)
                                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                        throw cancelled
                                    } catch (failure: Exception) {
                                        DesktopTrackLog.log("sign-in: YouTube Music failed: ${failure.message}")
                                        signInError = failure.message ?: "Could not complete the sign-in."
                                    } finally {
                                        signInBusy = null
                                        webSignInJob = null
                                    }
                                }
                            },
                            onImport = { profile ->
                                scope.launch {
                                    when (val found = withContext(Dispatchers.IO) { DesktopBrowserCookies.read(profile) }) {
                                        is DesktopBrowserCookies.Result.Session ->
                            signIn(found.cookie, profile.label, profile.database.toString())
                                        DesktopBrowserCookies.Result.SignedOut ->
                                            signInError = "${profile.label} is not signed in."
                                        is DesktopBrowserCookies.Result.Unavailable ->
                                            signInError = "${profile.label}: ${found.reason}."
                                    }
                                }
                            },
                            onPaste = { pasted ->
                                scope.launch {
                                    if (!DesktopBrowserCookies.hasSigningSecret(pasted)) {
                                        signInError = "That cookie has no signing secret in it — copy the whole header."
                                    } else {
                                        signIn(pasted, "the cookie you pasted")
                                    }
                                }
                            },
                            onDismiss = {
                                webSignInJob?.cancel()
                                overlays.signIn = false
                                signInError = null
                            },
                        )
                    }
                    if (overlays.playlistDialog || playlistTarget != null) {
                        DesktopPlaylistDialog(
                            song = playlistTarget,
                            accountPlaylists = accountPlaylists,
                            localPlaylists = playlists,
                            signedIn = youtubeSignedIn,
                            canUseAccount = playlistTarget
                                ?.let { DesktopSearchClient.isVideoId(it.videoId) } ?: true,
                            busy = playlistBusy,
                            error = playlistError,
                            onPickAccount = ::addToAccountPlaylist,
                            onPickLocal = ::addToPlaylist,
                            onCreate = ::createPlaylist,
                            onDismiss = ::closePlaylistDialogs,
                        )
                    }
                    if (overlays.rename) {
                        DesktopRenamePlaylistDialog(
                            current = openedCollection?.title.orEmpty(),
                            busy = playlistBusy,
                            error = playlistError,
                            onRename = ::renameOpenPlaylist,
                            onDismiss = ::closePlaylistDialogs,
                        )
                    }
                    if (overlays.delete) {
                        DesktopDeletePlaylistDialog(
                            title = openedCollection?.title.orEmpty(),
                            localPlaylist = openedCollection?.localPlaylist == true,
                            busy = playlistBusy,
                            error = playlistError,
                            onDelete = ::deleteOpenPlaylist,
                            onDismiss = ::closePlaylistDialogs,
                        )
                    }
                    val reorderCollection = openedCollection?.takeIf { overlays.reorder }
                    if (reorderCollection != null) {
                        DesktopReorderPlaylistDialog(
                            browseId = reorderCollection.browseId,
                            localSongs = reorderCollection.songs.takeIf { reorderCollection.localPlaylist },
                            busy = playlistBusy,
                            error = playlistError,
                            onSave = ::reorderOpenPlaylist,
                            onDismiss = ::closePlaylistDialogs,
                            songContextMenu = { song, onDismiss ->
                                DesktopSongMenuFor(
                                    song = song,
                                    liked = song.videoId in likedIds,
                                    actions = songActionsFor(song),
                                    onToggleLike = { toggleLike(song) },
                                    onRevertToOriginal = null,
                                    onUpgradeQuality = null,
                                    onDismiss = onDismiss,
                                )
                            },
                        )
                    }
                    if (overlays.downloadManager) {
                        DesktopDownloadManagerDialog(files.work, onDismiss = { overlays.downloadManager = false })
                    }
                    if (overlays.lastfmLogin) {
                        DesktopLastfmLoginDialog(onDismiss = { overlays.lastfmLogin = false })
                    }
                    if (overlays.listenBrainzToken) {
                        DesktopListenBrainzTokenDialog(onDismiss = { overlays.listenBrainzToken = false })
                    }
                    if (overlays.discordToken) {
                        DesktopDiscordTokenDialog(onDismiss = { overlays.discordToken = false })
                    }
                    if (overlays.listenTogether) {
                        DesktopListenTogetherDialog(
                            autoplayEnabled = autoplay,
                            onDismiss = { overlays.listenTogether = false },
                        )
                    }
                    if (overlays.audioOutput) {
                        DesktopAudioOutputDialog(
                            onDismiss = { overlays.audioOutput = false },
                            onOpenPipeline = {
                                overlays.audioOutput = false
                                overlays.pipeline = true
                            },
                        )
                    }
                    if (overlays.equalizer) {
                        DesktopEqualizerDialog(onDismiss = { overlays.equalizer = false })
                    }
                    DesktopNowPlayingStylePicker(artwork = selectedSong?.thumbnailUrl)
                    DesktopLouderQuestion()
                    MetadataStudioDialog(metadataStudio)
                    files.work?.let { DownloadDialogs(it) }
                    if (overlays.pipeline) {
                        DesktopAudioPipelineDialog(
                            format = playback.streamFormat,
                            sourceName = playback.streamSourceId?.let { id ->
                                sourceConfigs.firstOrNull { it.id == id }?.displayName
                            },
                            pipeline = DesktopPlayerHost.pipeline.collectAsState().value,
                            onDismiss = { overlays.pipeline = false },
                        )
                    }
                    DesktopSlowStreamCard(
                        playback = playback,
                        losslessChosen = audioQuality == DesktopAudioQuality.LOSSLESS,
                        onSwitchToOpus = {
                            audioQuality = DesktopAudioQuality.MEDIUM
                            persistence.saveAudioQuality(DesktopAudioQuality.MEDIUM)
                            // Set now, not on the next recomposition: the re-open below resolves at it.
                            playbackEngine.setAudioQuality(DesktopAudioQuality.MEDIUM.name)
                            playbackEngine.reloadCurrent()
                        },
                    )
                },
            ) { contentPadding ->
                // Desktop pages start at the same top edge as Library. Only preserve space for the
                // floating player/navigation bar at the bottom in compact windows.
                val sharedPagePadding = PaddingValues(bottom = contentPadding.calculateBottomPadding())
                CompositionLocalProvider(
                    LocalPullToRefreshEnabled provides false,
                    LocalShelfRowChrome provides DesktopShelfRowChrome,
                ) {
                DesktopPointerMenuHost<Song>(
                    menu = { song, onDismiss ->
                        DesktopSongMenuFor(
                            song = song,
                            liked = song.videoId in likedIds,
                            actions = songActionsFor(song),
                            onToggleLike = { toggleLike(song) },
                            onRevertToOriginal = null,
                            onUpgradeQuality = null,
                            onDismiss = onDismiss,
                        )
                    },
                ) { openMenu ->
                pageMenu = openMenu
                CompositionLocalProvider(LocalDesktopContextMenu provides openMenu) {
                // A new page settles in rather than cutting: a short fade and a few pixels of
                // rise, keyed on which page this is, not on its loading states.
                val pageKey = listOf(
                    destination, overlays.settingsPage, openedCollection?.browseId,
                    openedArtist?.browseId, selectedMoodGenre, workspaces.current,
                )
                val pageIn = remember { Animatable(1f) }
                val pageSpace = remember { arrayOf(workspaces.current) }
                val reduceMotion = com.music.bitchord.ui.components.LocalReduceMotion.current
                LaunchedEffect(pageKey) {
                    // Keyboard navigation happens many times a day and should feel instant.
                    val moved = pageSpace[0] != workspaces.current
                    pageSpace[0] = workspaces.current
                    val fromKeyboard = System.currentTimeMillis() - DesktopKeys.lastKeyDownMs < KEY_NAV_WINDOW_MS
                    if (reduceMotion || fromKeyboard || (moved && pageFade.showing)) return@LaunchedEffect pageIn.snapTo(1f)
                    pageIn.snapTo(0f)
                    pageIn.animateTo(1f, tween(if (moved) BrioMotion.PAGE else PAGE_IN_MS, easing = DesktopEaseOut))
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .then(pageFade.modifier)
                        .graphicsLayer {
                            alpha = 0.35f + 0.65f * pageIn.value
                            translationY = (1f - pageIn.value) * 6.dp.toPx()
                        }
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    if (event.type == PointerEventType.Press && event.buttons.isBackPressed) goBack()
                                    if (event.type == PointerEventType.Press && event.buttons.isForwardPressed) goForward()
                                }
                            }
                        },
                ) {
                    when {
                        // Settings and its pages stand in for the page, held to the width the
                        // Settings card had. Its prompts are still cards, over the page.
                        // The main list runs to the window's foot and pads itself clear of the player
                        // bar, so its last card scrolls into view instead of being sliced off; the
                        // sub-pages, whose bodies can't pad themselves, keep the reserved space.
                        overlays.settingsPage != null -> Box(
                            Modifier.fillMaxSize().padding(
                                bottom = if (overlays.settingsPage == DesktopSettingsPage.MAIN) 0.dp else contentPadding.calculateBottomPadding(),
                            ),
                        ) {
                            CompositionLocalProvider(
                                LocalDesktopPanelIsPage provides true,
                                LocalDesktopBottomInset provides contentPadding.calculateBottomPadding(),
                            ) {
                            when (overlays.settingsPage!!) {
                                DesktopSettingsPage.MAIN -> DesktopSettingsScreen(
                                    query = settingsQuery,
                                    onQueryChange = { settingsQuery = it },
                                    listState = settingsListState,
                                    autoplay = autoplay,
                                    onAutoplayChange = ::setAutoplay,
                                    automix = automix,
                                    onAutomixChange = {
                                        automix = it
                                        persistence.saveBoolean("automix", it)
                                    },
                                    automixOnSkip = automixOnSkip,
                                    onAutomixOnSkipChange = {
                                        automixOnSkip = it
                                        persistence.saveBoolean("automix_on_skip", it)
                                    },
                                    automixPerformance = automixPerformance,
                                    onAutomixPerformanceChange = {
                                        automixPerformance = it
                                        persistence.saveString("automix_performance", it.name)
                                    },
                                    automixPhraseBars = automixPhraseBars,
                                    onAutomixPhraseBarsChange = {
                                        automixPhraseBars = it
                                        persistence.saveString("automix_phrase_bars", it.toString())
                                    },
                                    shuffle = shuffle,
                                    onShuffleChange = ::setShuffle,
                                    repeatMode = repeatMode,
                                    onRepeatModeChange = {
                                        repeatMode = it
                                        persistence.saveString("repeat_mode", it.name)
                                    },
                                    playbackSpeed = playbackSpeed,
                                    onPlaybackSpeedChange = {
                                        playbackSpeed = it
                                        persistence.saveString("playback_speed", it.toString())
                                    },
                                    crossfadeSeconds = crossfadeSeconds,
                                    onCrossfadeSecondsChange = {
                                        crossfadeSeconds = it
                                        persistence.saveString("crossfade_seconds", it.toString())
                                    },
                                    animatedCanvas = animatedCanvas,
                                    showNerdStats = showNerdStats,
                                    fullBleedArtwork = fullBleedArtwork,
                                    onAnimatedCanvasChange = {
                                        animatedCanvas = it
                                        persistence.saveBoolean("animated_canvas", it)
                                    },
                                    spotifyCanvasReady = spotifyCanvasCookie.isNotBlank(),
                                    onOpenSpotifyCanvasSetup = { overlays.settingsPage = DesktopSettingsPage.SPOTIFY_CANVAS },
                                    dontRepeatSuggestions = dontRepeatSuggestions,
                                    onDontRepeatSuggestionsChange = {
                                        dontRepeatSuggestions = it
                                        persistence.saveBoolean(KEY_DONT_REPEAT_SUGGESTIONS, it)
                                    },
                                    onChooseLocalMusicFolder = { onChosen ->
                                        scope.launch {
                                            val start = DesktopLocalMusic.folder()
                                            DesktopFolderPicker.pick(DesktopStrings["d_local_music_folder", "Local music folder"], start).firstOrNull()?.let { chosen ->
                                                // Only the folder this row names; others were added in the Refined look.
                                                DesktopLocalMusic.setFolders((listOf(chosen) + DesktopLocalMusic.folders().drop(1)).distinct())
                                                onChosen()
                                                localMusicRevision++
                                            }
                                        }
                                    },
                                    onLocalMusicFolderChanged = { localMusicRevision++ },
                                    filterNonMusicAudio = filterNonMusicAudio,
                                    onFilterNonMusicAudioChange = {
                                        filterNonMusicAudio = it
                                        persistence.saveBoolean(DesktopLocalMusic.KEY_FILTER_NON_MUSIC_AUDIO, it)
                                        // The scan's result changes with it, so it has to be taken again.
                                        localMusicRevision++
                                    },
                                    syncedLyrics = syncedLyrics,
                                    onSyncedLyricsChange = {
                                        syncedLyrics = it
                                        persistence.saveBoolean(DesktopLyricsClient.KEY_SYNCED_LYRICS, it)
                                    },
                                    lyricsBlur = lyricsBlur,
                                    onLyricsBlurChange = {
                                        lyricsBlur = it
                                        persistence.saveBoolean(DesktopLyricsClient.KEY_LYRICS_BLUR, it)
                                    },
                                    enabledLyricsSources = DesktopLyricsClient.enabledSources(lyricsOrder, lyricsOn),
                                    onOpenLyricsSources = { overlays.settingsPage = DesktopSettingsPage.LYRICS_SOURCES },
                                    onOpenTranslationLanguage = { overlays.settingsPage = DesktopSettingsPage.TRANSLATION_LANGUAGE },
                                    onOpenEqualizer = { overlays.settingsPage = DesktopSettingsPage.EQUALIZER },
                                    onOpenAudioOutput = { overlays.settingsPage = DesktopSettingsPage.AUDIO_OUTPUT },
                                    onOpenListenTogether = { overlays.settingsPage = DesktopSettingsPage.LISTEN_TOGETHER },
                                    onShowNerdStatsChange = {
                                        showNerdStats = it
                                        persistence.saveBoolean("show_nerd_stats", it)
                                    },
                                    onFullBleedArtworkChange = {
                                        fullBleedArtwork = it
                                        persistence.saveBoolean("full_bleed_artwork", it)
                                    },
                                    legacyMeshGradient = legacyMeshGradient,
                                    onLegacyMeshGradientChange = {
                                        legacyMeshGradient = it
                                        persistence.saveBoolean("legacy_mesh_gradient", it)
                                    },
                                    spatialAudio = spatialAudio,
                                    onSpatialAudioChange = {
                                        spatialAudio = it
                                        persistence.saveBoolean("spatial_audio", it)
                                    },
                                    dolbyAtmos = dolbyAtmos,
                                    onDolbyAtmosChange = {
                                        dolbyAtmos = it
                                        DesktopAddonSettings.dolbyAtmosEnabled = it
                                        persistence.saveBoolean("dolby_atmos", it)
                                        DesktopAddonSource.clearCompletedTrackCalls()
                                    },
                                    skipSilence = skipSilence,
                                    onSkipSilenceChange = {
                                        skipSilence = it
                                        persistence.saveBoolean("skip_silence", it)
                                    },
                                    outputPrecision = outputPrecision,
                                    onOutputPrecisionChange = {
                                        outputPrecision = it
                                        persistence.saveString("output_precision", it)
                                    },
                                    outputSummary = DesktopPlayerHost.pipeline.collectAsState().value.let { pipeline ->
                                        if (pipeline.device?.exclusive == true) {
                                            "WASAPI Exclusive · ${pipeline.pcmLabel} · ${pipeline.device.sampleRateHz / 1000.0} kHz"
                                        } else playbackEngine.outputSummary()
                                    },
                                    trayIconEnabled = trayIconEnabled,
                                    onTrayIconChange = {
                                        trayIconEnabled = it
                                        persistence.saveBoolean("tray_icon", it)
                                    },
                                    downloadQuality = downloadQuality,
                                    onDownloadQualityChange = {
                                        downloadQuality = it
                                        persistence.saveString("download_quality", it)
                                    },
                                    audioQuality = audioQuality,
                                    onAudioQualityChange = {
                                        audioQuality = it
                                        persistence.saveAudioQuality(it)
                                    },
                                    sleepTimerMinutes = sleepTimerMinutes,
                                    sleepAfterTrack = sleepAfterTrack,
                                    sleepRemainingMs = sleepRemainingMs,
                                    onSleepTimerCycle = ::cycleSleepTimer,
                                    sourceConfigs = sourceConfigs,
                                    sourceStatus = sourceStatus,
                                    onSourceEnabledChange = { config, enabled ->
                                        val next = sourceConfigs.map {
                                            if (it.id == config.id && it.kind != DesktopSourceKind.YOUTUBE) {
                                                it.copy(enabled = enabled)
                                            } else {
                                                it
                                            }
                                        }
                                        persistence.saveSourceConfigs(next)
                                        sourceConfigs = persistence.sourceConfigs()
                                        DesktopModuleSource.reload()
                                    },
                                    onSaveSource = { saved ->
                                        // Replaced by id, so any number of addons can be configured.
                                        val without = sourceConfigs.filterNot {
                                            it.id == saved.id ||
                                                (saved.kind == DesktopSourceKind.CUSTOM_MODULE &&
                                                    it.kind == DesktopSourceKind.CUSTOM_MODULE)
                                        }
                                        persistence.saveSourceConfigs((without + saved).inSourceOrder())
                                        sourceConfigs = persistence.sourceConfigs()
                                        // Whatever was held for this entry describes a server that may no
                                        // longer be the one selected.
                                        DesktopAddonSource.forget(saved.id)
                                        DesktopModuleSource.reload()
                                    },
                                    onRemoveSource = { config ->
                                        if (config.isUserAdded) {
                                            persistence.saveSourceConfigs(sourceConfigs.filterNot { it.id == config.id })
                                            sourceConfigs = persistence.sourceConfigs()
                                            DesktopAddonSource.forget(config.id)
                                            DesktopModuleSource.reload()
                                        }
                                    },
                                    onMoveSource = { config, delta ->
                                        val next = moveUserSource(sourceConfigs, config.id, delta)
                                        persistence.saveSourceConfigs(next)
                                        sourceConfigs = persistence.sourceConfigs()
                                    },
                                    onTestSource = { candidate ->
                                        sourceStatus = sourceStatus + (candidate.id to "Checking source…")
                                        scope.launch {
                                            val health = if (candidate.kind == DesktopSourceKind.ADDON) {
                                                DesktopAddonSource.health(candidate)
                                            } else {
                                                DesktopModuleSource.health(candidate)
                                            }
                                            health.fold(
                                                onSuccess = { sourceStatus = sourceStatus + (candidate.id to it) },
                                                onFailure = {
                                                    sourceStatus = sourceStatus +
                                                        (candidate.id to (it.message ?: "Source unavailable"))
                                                },
                                            )
                                        }
                                    },
                                    onOpenIntegrations = { overlays.settingsPage = DesktopSettingsPage.INTEGRATIONS },
                                    onOpenLicenses = { overlays.settingsPage = DesktopSettingsPage.LICENSES },
                                    onOpenStudio = { overlays.settingsPage = DesktopSettingsPage.STUDIO },
                                    workspaces = workspaces,
                                    files = files,
                                    onManageFolders = {
                                        selectDestination(DesktopDestination.LOCAL_MUSIC)
                                        files.managing = true
                                    },
                                    localSongs = { localSongs },
                                )
                                DesktopSettingsPage.EQUALIZER -> DesktopEqualizerDialog(onDismiss = ::goBack)
                                DesktopSettingsPage.AUDIO_OUTPUT -> DesktopAudioOutputDialog(
                                    onDismiss = ::goBack,
                                    onOpenPipeline = { overlays.pipeline = true },
                                )
                                DesktopSettingsPage.LISTEN_TOGETHER -> DesktopListenTogetherDialog(
                                    autoplayEnabled = autoplay,
                                    onDismiss = ::goBack,
                                )
                                DesktopSettingsPage.LYRICS_SOURCES -> DesktopLyricsSourcesDialog(
                                    order = lyricsOrder,
                                    enabled = lyricsOn,
                                    prioritizeSyllables = prioritizeSyllables,
                                    onReorder = {
                                        lyricsOrder = it
                                        persistence.saveLyricsSourceOrder(it)
                                    },
                                    onToggle = { name ->
                                        lyricsOn = if (name in lyricsOn) lyricsOn - name else lyricsOn + name
                                        persistence.saveLyricsEnabledSources(lyricsOn)
                                    },
                                    onPrioritizeSyllables = {
                                        prioritizeSyllables = it
                                        persistence.saveBoolean(DesktopLyricsClient.KEY_PRIORITIZE_SYLLABLES, it)
                                    },
                                    onReset = {
                                        lyricsOrder = DesktopLyricsClient.sources.map { it.name }
                                        lyricsOn = lyricsOrder.toSet()
                                        prioritizeSyllables = false
                                        persistence.saveLyricsSourceOrder(lyricsOrder)
                                        persistence.saveLyricsEnabledSources(lyricsOn)
                                        persistence.saveBoolean(DesktopLyricsClient.KEY_PRIORITIZE_SYLLABLES, false)
                                    },
                                    onDismiss = ::goBack,
                                )
                                DesktopSettingsPage.TRANSLATION_LANGUAGE -> DesktopTranslationLanguageDialog(onDismiss = ::goBack)
                                DesktopSettingsPage.SPOTIFY_CANVAS -> DesktopSpotifyCanvasDialog(
                                    onDismiss = ::goBack,
                                    onSaved = { spotifyCanvasCookie = it },
                                )
                                DesktopSettingsPage.INTEGRATIONS -> DesktopIntegrationsDialog(
                                    song = playback.song,
                                    spotify = DesktopSpotifyConnection(
                                        connected = spotifyCanvasCookie.isNotBlank(),
                                        canSignIn = DesktopWebSignIn.available,
                                        signingIn = spotifySignInJob != null,
                                        error = spotifySignInError,
                                        onSignIn = ::signInToSpotify,
                                        onPasteCookie = { overlays.settingsPage = DesktopSettingsPage.SPOTIFY_CANVAS },
                                        onDisconnect = {
                                            DesktopSpotifyToken.setCookie("")
                                            spotifyCanvasCookie = ""
                                        },
                                    ),
                                    onOpenLastfm = { overlays.lastfmLogin = true },
                                    onOpenListenBrainz = { overlays.listenBrainzToken = true },
                                    onOpenDiscordToken = { overlays.discordToken = true },
                                    onDismiss = ::goBack,
                                )
                                DesktopSettingsPage.LICENSES -> DesktopLicensesPage(onDismiss = ::goBack)
                                DesktopSettingsPage.STUDIO -> StudioGallery(selectedSong, onDismiss = ::goBack)
                                DesktopSettingsPage.DEVICE_INFO -> DesktopDeviceInfoPage(onDismiss = ::goBack)
                                DesktopSettingsPage.ANALYSIS -> analysisPage(::goBack)
                            }
                            }
                        }
                        overlays.replay -> DesktopReplayPage(
                            summary = replaySummary,
                            period = replayPeriod,
                            holder = replayHolder,
                            onPeriodChange = { replayPeriod = it },
                            onPlaySong = { playSong(it) },
                            onOpenArtist = ::openArtistByName,
                            contentPadding = contentPadding,
                        )
                        refined && openedArtist != null -> {
                            val target = openedArtist!!
                            RefinedArtist(
                                RefinedArtistArgs(
                                    state = artistState,
                                    fallbackName = target.name,
                                    view = artistViews.of(target.browseId),
                                    bottom = sharedPagePadding.calculateBottomPadding(),
                                    actions = TrackActions({}, ::openMenu, likedIds, ::toggleLike),
                                    matcher = rememberPlayingRowMatcher((artistState as? UiState.Success)?.data?.songs.orEmpty()),
                                    onRetry = {
                                        artistState = UiState.Loading
                                        artistReloads++
                                    },
                                    onPlay = { songs, index -> playSongs(songs, index, artistSource(target)) },
                                    onShuffle = { songs -> playSongs(songs.shuffled(), 0, artistSource(target)) },
                                    onOpen = { item, shelfTitle -> openShelfItem(item, shelfTitle) },
                                    onMenu = { item -> if (item.videoId != null) openMenu(item.toSong()) },
                                    onAllSongs = { id ->
                                        openCollection(id, BrowseItem(id, DesktopStrings["d_songs_by", "Songs by"] + " ${target.name}", "", null, BrowseType.PLAYLIST))
                                    },
                                    onShare = {
                                        DesktopExternalLinks.copy("https://music.youtube.com/channel/${target.browseId}")
                                        BrioNotices.say(DesktopStrings["d_link_copied", "Link copied"])
                                    },
                                    onFollow = if (youtubeSignedIn) ::toggleSubscription else null,
                                ),
                            )
                        }
                        refined && openedCollection != null -> {
                            val open = openedCollection!!
                            RefinedCollection(
                                RefinedCollectionArgs(
                                    collection = open,
                                    view = collectionViews.of(open.browseId),
                                    bottom = sharedPagePadding.calculateBottomPadding(),
                                    error = collectionError,
                                    onRetry = { collectionReloads++ },
                                    loadingMore = collectionLoadingMore,
                                    onLoadMore = ::loadMoreCollectionSongs,
                                    onRetryMore = { openedCollection = openedCollection?.copy(stalled = false) },
                                    actions = TrackActions(
                                        {}, ::openMenu, likedIds, ::toggleLike,
                                        remember(downloads) { downloads.mapTo(HashSet()) { it.videoId } }, downloadsUnderWay, ::downloadSong,
                                    ),
                                    matcher = rememberPlayingRowMatcher(open.songs),
                                    onPlay = { songs, index -> playCollection(open, songs, index, shuffled = false) },
                                    onShuffle = { songs -> playCollection(open, songs, 0, shuffled = true) },
                                    onDownloadAll = { downloadCollection(open) },
                                    onOpenArtist = ::openArtistByName,
                                    animatedCanvas = animatedCanvas,
                                    onShare = {
                                        shareCollection(open)
                                        BrioNotices.say(if (open.localPlaylist) DesktopStrings["d_list_copied", "Song list copied"] else DesktopStrings["d_link_copied", "Link copied"])
                                    }.takeIf { (open.type == BrowseType.ALBUM || open.type == BrowseType.PLAYLIST) && !open.browseId.startsWith(SPOTIFY_PAGE_PREFIX) },
                                    onRename = { overlays.rename = true }.takeIf { open.owned == true },
                                    onReorder = { overlays.reorder = true }.takeIf { open.owned == true && open.type == BrowseType.PLAYLIST },
                                    onDelete = { overlays.delete = true }.takeIf { open.owned == true },
                                    onRemove = ::removeFromOpenPlaylist.takeIf { open.owned == true },
                                    foldered = files.work?.organises(open.type == BrowseType.ALBUM) == true,
                                    onOpenFolder = downloadLists.firstOrNull { it.id == open.browseId }?.let { list -> { openFolderOrSay(Path.of(list.folder)) } },
                                ),
                            )
                        }
                        openedArtist != null -> DesktopArtistPage(
                            state = artistState,
                            fallbackName = openedArtist!!.name,
                            onRetry = {
                                artistState = UiState.Loading
                                artistReloads++
                            },
                            onPlaySongs = { songs, index ->
                                playSongs(songs, index, openedArtist?.let { artistSource(it) })
                            },
                            onShuffle = { songs ->
                                playSongs(songs.shuffled(), 0, openedArtist?.let { artistSource(it) })
                            },
                            onOpenMenu = { song -> openMenu(song) },
                            onShelfItemClick = ::openShelfItem,
                            // A channel subscription is the account's, so a guest is never shown
                            // the button.
                            onToggleSubscription = if (youtubeSignedIn) ::toggleSubscription else null,
                            contentPadding = contentPadding,
                        )
                        openedCollection?.loading == true -> DesktopPageScaffold(contentPadding) {
                            Box(Modifier.fillMaxSize()) {
                                val error = collectionError
                                if (error != null) {
                                    DesktopErrorPage(error) { collectionReloads++ }
                                } else {
                                    val title = openedCollection?.title.orEmpty()
                                    DesktopLoadingPage(if (title.isBlank()) "Loading…" else "Loading $title…")
                                }
                            }
                        }
                        openedCollection != null -> DesktopCollectionPage(
                            collection = openedCollection!!,
                            loadingMore = collectionLoadingMore,
                            onLoadMore = ::loadMoreCollectionSongs,
                            onRename = { overlays.rename = true }.takeIf { openedCollection?.owned == true },
                            onShare = openedCollection
                                ?.takeIf { it.type == BrowseType.ALBUM || it.type == BrowseType.PLAYLIST }
                                ?.let { collection -> { shareCollection(collection) } },
                            onDelete = { overlays.delete = true }.takeIf { openedCollection?.owned == true },
                            onReorder = { overlays.reorder = true }.takeIf {
                                openedCollection?.owned == true && openedCollection?.type == BrowseType.PLAYLIST
                            },
                            onRemoveFromPlaylist = ::removeFromOpenPlaylist
                                .takeIf { openedCollection?.owned == true },
                            likedIds = likedIds,
                            onPlaySongs = { songs, index -> openedCollection?.let { playCollection(it, songs, index, shuffled = false) } },
                            onShuffle = { songs -> openedCollection?.let { playCollection(it, songs, 0, shuffled = true) } },
                            onDownloadAll = { openedCollection?.let(::downloadCollection) },
                            animatedCanvas = animatedCanvas,
                            onToggleLike = { song ->
                                toggleLike(song)
                            },
                            onAddToPlaylist = { playlistTarget = it },
                            onDownload = ::downloadSong,
                            downloadedIds = downloads.map(Song::videoId).toSet(),
                            downloadInProgress = downloadInProgress,
                            contentPadding = contentPadding,
                        )
                        refined && destination == DesktopDestination.LISTEN_NOW -> RefinedHome(
                            RefinedHomeArgs(
                                state = homeState,
                                listState = homeListState,
                                bottom = sharedPagePadding.calculateBottomPadding(),
                                signedIn = youtubeSignedIn,
                                recentsLoading = homeRecentsLoading,
                                loadingMore = homeLoadingMore,
                                onOpen = { item, shelfTitle -> openShelfItem(item, shelfTitle) },
                                onMenu = { item -> if (item.videoId != null) openMenu(item.toSong()) },
                                onRetry = ::loadHome,
                                onLoadMore = ::loadMoreHome,
                                onSignIn = { overlays.accounts = true },
                                onRadio = { selectDestination(DesktopDestination.RADIO) },
                            ),
                        )
                        refined && destination == DesktopDestination.RADIO -> RefinedRadio(
                            state = radioState,
                            signedIn = youtubeSignedIn,
                            listState = radioListState,
                            bottom = sharedPagePadding.calculateBottomPadding(),
                            onOpen = { item -> openShelfItem(item, "Radio") },
                            onRetry = { radioReloads++ },
                            onSignIn = { overlays.accounts = true },
                        )
                        refined && destination == DesktopDestination.EXPLORE && selectedMoodGenre != null -> RefinedCategory(
                            title = selectedMoodGenre!!.title,
                            state = moodGenreShelves,
                            listState = moodGenreListState,
                            bottom = sharedPagePadding.calculateBottomPadding(),
                            onOpen = { item -> openShelfItem(item, selectedMoodGenre?.title) },
                            onMenu = { item -> if (item.videoId != null) openMenu(item.toSong()) },
                            onRetry = {
                                moodGenreShelves = UiState.Loading
                                moodGenreReloads++
                            },
                        )
                        refined && destination == DesktopDestination.EXPLORE -> RefinedExplore(
                            state = exploreState,
                            listState = exploreListState,
                            bottom = sharedPagePadding.calculateBottomPadding(),
                            onOpen = ::openMoodGenre,
                            onRetry = { exploreReloads++ },
                        )
                        refined && destination == DesktopDestination.SEARCH -> RefinedSearch(
                            RefinedSearchArgs(
                                query = query,
                                filter = searchFilter,
                                onFilter = {
                                    searchFilter = it
                                    if (query.isNotBlank()) search()
                                },
                                results = searchResults,
                                listState = searchListState,
                                scrollReset = searchScrollReset,
                                bottom = sharedPagePadding.calculateBottomPadding(),
                                suggestions = shownSuggestions,
                                typeahead = if (searchTyping && query.isNotBlank()) searchTypeahead else emptyList(),
                                history = searchHistory,
                                similarTitle = searchSimilarTo?.let { "Similar to $it" },
                                similar = if (searchCommitted && !searchLoading) searchSimilar else emptyList(),
                                actions = TrackActions(::playFound, openMenu, likedIds = likedIds, onToggleLike = ::toggleLike),
                                onPlaySimilar = { song -> playSong(song, source = DesktopQueueSource(DesktopStrings["search", "Search"], PlaybackSourceType.SEARCH)) },
                                onOpen = { item ->
                                    recordBrowseSearch(item)
                                    openBrowseItem(item)
                                },
                                onAddToPlaylist = { song ->
                                    recordSongSearch(song)
                                    playlistTarget = song
                                },
                                onSuggestion = ::runSearch,
                                onHistory = ::openRecentSearch,
                                onHistoryRemove = DesktopSearchHistory::remove,
                                onHistoryClear = DesktopSearchHistory::clear,
                                onRetry = ::search,
                            ),
                        )
                        refined && destination == DesktopDestination.LIBRARY && libraryShowAll != null -> {
                            LaunchedEffect(spotifyCanvasCookie) {
                                if (spotifyLibraryNeedsSignIn && spotifyCanvasCookie.isNotBlank()) openSpotifyLibrary()
                            }
                            val spotify = libraryShowAll?.title == SPOTIFY_SHELF
                            RefinedShelfPage(
                                shelf = libraryShowAll!!,
                                gridState = libraryGridState,
                                bottom = sharedPagePadding.calculateBottomPadding(),
                                sort = DesktopAppUiHost.librarySort.collectAsState().value,
                                onSort = DesktopAppUiHost::setLibrarySort,
                                onOpen = ::openLibraryItem,
                                onMenu = { item -> if (item.videoId != null) openMenu(item.toSong()) },
                                onNewPlaylist = { overlays.playlistDialog = true }.takeIf { libraryShowAll?.title == PLAYLISTS_SHELF },
                                status = spotifyLibraryStatus?.takeIf { spotify },
                                onStatusAction = ::signInToSpotify
                                    .takeIf { spotify && spotifyLibraryNeedsSignIn && DesktopWebSignIn.available && spotifySignInJob == null },
                            )
                        }
                        refined && destination == DesktopDestination.LIBRARY -> {
                            // Read off the disk when the page is opened, and again as plays are counted.
                            val stats by produceState((0L to 0L) to DesktopReplaySummary(), statsRevision) {
                                value = withContext(Dispatchers.IO) { DesktopListeningStats.week() to DesktopListeningStats.summary(DesktopReplayPeriod.THIS_MONTH) }
                            }
                            RefinedLibrary(
                                RefinedLibraryArgs(
                                    signedIn = youtubeSignedIn,
                                    state = libraryState,
                                    listState = libraryListState,
                                    bottom = sharedPagePadding.calculateBottomPadding(),
                                    week = stats.first,
                                    month = stats.second,
                                    liked = likedIds.size,
                                    downloads = downloads.size,
                                    localSongs = localSongs.size,
                                    spotify = spotifyCanvasCookie.isNotBlank(),
                                    devicePlaylists = libraryDeviceItems,
                                    onOpen = ::openLibraryItem,
                                    onMenu = { item -> if (item.videoId != null) openMenu(item.toSong()) },
                                    onShowAll = { libraryShowAll = it },
                                    onNewPlaylist = { overlays.playlistDialog = true },
                                    onImport = { spotifyImportOpen = true },
                                    onReplay = { overlays.replay = true },
                                    onLiked = sidebarAccountPlaylists.firstOrNull { it.browseId == "VLLM" }?.let { liked -> { openLibraryItem(liked) } },
                                    onDownloads = { selectDestination(DesktopDestination.DOWNLOADS) },
                                    onLocalMusic = { selectDestination(DesktopDestination.LOCAL_MUSIC) },
                                    onSpotify = ::openSpotifyLibrary,
                                    onSignIn = { overlays.accounts = true },
                                    onRetry = ::reloadLibrary,
                                ),
                            )
                        }
                        refined && destination == DesktopDestination.HISTORY -> {
                            val today = java.time.LocalDate.now()
                            val groups = remember(plays, history, remoteDays, today) { historyGroups(plays, history, remoteDays, today) }
                            RefinedHistory(
                                groups, files.history, today, sharedPagePadding.calculateBottomPadding(),
                                TrackActions(
                                    onPlay = { playSong(it, source = DesktopQueueSource(DesktopStrings["history", "History"], PlaybackSourceType.HISTORY)) },
                                    onMenu = ::openMenu,
                                    likedIds = likedIds,
                                    onToggleLike = ::toggleLike,
                                ),
                                rememberPlayingRowMatcher(remember(groups) { groups.flatMap { group -> group.plays.map { it.song } } }),
                            )
                        }
                        destination == DesktopDestination.METADATA -> MetadataOverview(metadataStudio, metadataPages, sharedPagePadding.calculateBottomPadding()) { selectDestination(DesktopDestination.METADATA_HISTORY) }
                        destination == DesktopDestination.METADATA_SONGS -> MetadataSongs(metadataStudio, sharedPagePadding.calculateBottomPadding())
                        destination == DesktopDestination.METADATA_ALBUMS -> MetadataAlbums(metadataStudio, metadataPages, sharedPagePadding.calculateBottomPadding())
                        destination == DesktopDestination.METADATA_FOLDERS -> MetadataFolders(metadataStudio, metadataPages, sharedPagePadding.calculateBottomPadding())
                        destination == DesktopDestination.METADATA_DUPLICATES -> MetadataDuplicates(metadataStudio, sharedPagePadding.calculateBottomPadding())
                        destination == DesktopDestination.METADATA_ORGANISE -> MetadataOrganise(metadataStudio, sharedPagePadding.calculateBottomPadding())
                        destination == DesktopDestination.METADATA_DRIVES -> MetadataDrives(metadataStudio, sharedPagePadding.calculateBottomPadding())
                        destination == DesktopDestination.METADATA_HISTORY -> MetadataHistory(metadataStudio, metadataPages, sharedPagePadding.calculateBottomPadding())
                        destination == DesktopDestination.RESOLVE || destination == DesktopDestination.RESOLVE_MATCHES -> {
                            val args = ResolveArgs(
                                resolveDesk, sharedPagePadding.calculateBottomPadding(),
                                onPlay = { playSong(it, source = DesktopQueueSource("Brio Resolve", PlaybackSourceType.SEARCH)) },
                                onDownload = ::downloadSong,
                                onMatches = { selectDestination(DesktopDestination.RESOLVE_MATCHES) },
                                onIdentify = { recording -> identifyDesk.add { listOf(Identified.of(recording)) }; selectDestination(DesktopDestination.RESOLVE_IDENTIFY) },
                                isPlaying = { it.videoId == selectedSong?.videoId },
                                playing = playback.streamFormat,
                                downloaded = remember(downloads) { downloads.mapTo(HashSet()) { it.videoId } },
                                underWay = downloadsUnderWay,
                            )
                            if (destination == DesktopDestination.RESOLVE) ResolveHome(args, resolveScrolls.home) else ResolveMatches(args, resolveScrolls.matches)
                        }
                        destination == DesktopDestination.RESOLVE_IDENTIFY -> IdentifyPage(identifyArgs, sharedPagePadding.calculateBottomPadding(), resolveScrolls.identify, resolveScrolls.compare)
                        destination == DesktopDestination.RESOLVE_HISTORY -> ResolveHistoryPage(resolveDesk, sharedPagePadding.calculateBottomPadding(), resolveScrolls.history) { recording ->
                            resolveDesk.again(recording)
                            selectDestination(DesktopDestination.RESOLVE)
                        }
                        destination.workspace == BrioWorkspace.REFERENCE -> ReferencePage(
                            destination,
                            ReferenceArgs(
                                contentPadding.calculateBottomPadding(), ::selectDestination, analysisPage, { localSongs },
                                onAudioSettings = { SettingsPlace.tab = SettingsTab.AUDIO; openSettings() },
                            ),
                        )
                        refined && destination in DOWNLOAD_PAGES -> RefinedDownloadsRoute(
                            files, downloads, downloadQueue, sharedPagePadding.calculateBottomPadding(),
                            likedIds, ::toggleLike, ::openMenu,
                            onPlay = { list, song -> playSongs(list, list.indexOf(song).coerceAtLeast(0), DesktopQueueSource(DesktopStrings["downloads", "Downloads"], PlaybackSourceType.BROWSE)) },
                            onRemove = ::removeDownloads,
                            onFound = { found ->
                                downloads = found + downloads
                                persistence.saveDownloads(downloads)
                            },
                        )
                        refined && destination == DesktopDestination.LOCAL_MUSIC -> RefinedLocalRoute(
                            files, localSongs, localUnavailable, localScanProgress, localSkipped, localMusicRevision,
                            sharedPagePadding.calculateBottomPadding(),
                            likedIds, ::toggleLike, ::openMenu,
                            onPlay = { list, song -> playSongs(list, list.indexOf(song).coerceAtLeast(0), DesktopQueueSource(DesktopStrings["local_music", "Local Music"], PlaybackSourceType.BROWSE)) },
                            onRescan = { full -> scope.launch { refreshLocalMusic(full) } },
                            onFoldersChanged = { localMusicRevision++ },
                            takesDrops = !overlays.nowPlaying,
                        )
                        destination == DesktopDestination.LISTEN_NOW -> HomeScreen(
                            state = homeState,
                            listState = homeListState,
                            onItemClick = { item, shelfTitle -> openShelfItem(item, shelfTitle) },
                            onRetry = ::loadHome,
                            refreshing = false,
                            onRefresh = ::loadHome,
                            pullState = rememberPullToRefreshState(),
                            contentPadding = sharedPagePadding,
                            title = null,
                            signedIn = youtubeSignedIn,
                            onSignIn = { overlays.accounts = true },
                            onItemLongPress = { item -> if (item.videoId != null) openMenu(item.toSong()) },
                            onLoadMore = ::loadMoreHome,
                            loadingMore = homeLoadingMore,
                            recentlyPlayedLoading = homeRecentsLoading,
                            radioTitle = "Radio",
                            onRadioClick = { destination = DesktopDestination.RADIO },
                        )
                        destination == DesktopDestination.RADIO -> MixesScreen(
                            title = null,
                            state = radioState,
                            signedIn = youtubeSignedIn,
                            listState = radioListState,
                            onItemClick = { item -> openShelfItem(item, "Radio") },
                            onRetry = { radioReloads++ },
                            onSignIn = { overlays.accounts = true },
                            refreshing = false,
                            onRefresh = { radioReloads++ },
                            pullState = rememberPullToRefreshState(),
                            contentPadding = sharedPagePadding,
                        )
                        destination == DesktopDestination.EXPLORE && selectedMoodGenre != null -> Column(Modifier.fillMaxSize()) {
                            MoodGenrePlaylistsScreen(
                                title = selectedMoodGenre!!.title,
                                state = moodGenreShelves,
                                listState = moodGenreListState,
                                onItemClick = { item -> openShelfItem(item, selectedMoodGenre?.title) },
                                onRetry = {
                                    moodGenreShelves = UiState.Loading
                                    moodGenreReloads++
                                },
                                contentPadding = PaddingValues(bottom = sharedPagePadding.calculateBottomPadding()),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        destination == DesktopDestination.EXPLORE -> ExploreScreen(
                            state = exploreState,
                            listState = exploreListState,
                            onCategoryClick = ::openMoodGenre,
                            onRetry = { exploreReloads++ },
                            refreshing = false,
                            onRefresh = { exploreReloads++ },
                            pullState = rememberPullToRefreshState(),
                            contentPadding = sharedPagePadding,
                            showTitle = false,
                        )
                        destination == DesktopDestination.SEARCH -> SearchScreen(
                            query = query,
                            onQueryChange = ::editQuery,
                            filter = searchFilter,
                            // The playing row's indicator, as the phone passes it: the engine's
                            // live state, not the selection a track change publishes behind it.
                            currentSong = playback.song,
                            isPlaying = playback.isPlaying,
                            onFilterChange = {
                                searchFilter = it
                                if (query.isNotBlank()) search()
                            },
                            results = searchResults,
                            loadingMore = false,
                            onLoadMore = {},
                            listState = searchListState,
                            scrollResetTrigger = searchScrollReset,
                            focusRequested = searchFocusRequested,
                            onFocusHandled = { searchFocusRequested = false },
                            onSongClick = { songs, index ->
                                songs.getOrNull(index)?.let { song ->
                                    recordSongSearch(song)
                                    playSong(song, source = DesktopQueueSource(DesktopStrings["search", "Search"], PlaybackSourceType.SEARCH))
                                }
                            },
                            onSongLongPress = ::openMenu,
                            onSongSwipe = { song ->
                                if (DesktopAppUiHost.swipeToPlayNext.value) playNext(song) else addToQueue(song)
                            },
                            onTopResultPlay = ::playFound,
                            onTopResultPlaylist = { song ->
                                recordSongSearch(song)
                                playlistTarget = song
                            },
                            onBrowseClick = { item ->
                                recordBrowseSearch(item)
                                openBrowseItem(item)
                            },
                            history = searchHistory,
                            // The typed text leads the list, put there by the keystroke rather than
                            // taken from the response — the page drops it, as the phone's does.
                            suggestions = shownSuggestions,
                            typeaheadResults = if (searchTyping && query.isNotBlank()) searchTypeahead else emptyList(),
                            similarTitle = searchSimilarTo?.let { "Similar to $it" },
                            similar = if (searchCommitted && !searchLoading) searchSimilar else emptyList(),
                            onSimilarClick = { songs, index ->
                                songs.getOrNull(index)?.let { song ->
                                    playSong(song, source = DesktopQueueSource(DesktopStrings["search", "Search"], PlaybackSourceType.SEARCH))
                                }
                            },
                            onSubmit = ::search,
                            onSuggestionClick = ::runSearch,
                            onHistoryClick = ::openRecentSearch,
                            onHistoryRemove = DesktopSearchHistory::remove,
                            onHistoryClear = DesktopSearchHistory::clear,
                            onTypeaheadLongPress = ::openMenu,
                            contentPadding = sharedPagePadding,
                            topPadding = 0.dp,
                            showField = false,
                        )
                        destination == DesktopDestination.LIBRARY && libraryShowAll != null -> Column(Modifier.fillMaxSize()) {
                            // The phone keeps the grid's sort beside it, in the bar above; here it sits
                            // at the end of the row the way back is on.
                            Row(
                                Modifier.fillMaxWidth().padding(top = 8.dp, end = 12.dp),
                                horizontalArrangement = Arrangement.End,
                            ) { DesktopLibrarySortMenu() }
                            spotifyLibraryStatus?.takeIf { libraryShowAll?.title == SPOTIFY_SHELF }?.let { status ->
                                Text(
                                    status,
                                    color = DesktopSecondary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 12.dp),
                                )
                                if (spotifyLibraryNeedsSignIn && DesktopWebSignIn.available) {
                                    TextButton(
                                        onClick = ::signInToSpotify,
                                        enabled = spotifySignInJob == null,
                                        modifier = Modifier.padding(horizontal = PAGE_GUTTER - 12.dp),
                                    ) { Text("Sign in again") }
                                }
                            }
                            // A new sign-in from here, or from Settings, reloads the grid.
                            LaunchedEffect(spotifyCanvasCookie) {
                                if (spotifyLibraryNeedsSignIn && spotifyCanvasCookie.isNotBlank()) openSpotifyLibrary()
                            }
                            LibraryGridPage(
                                shelf = libraryShowAll!!,
                                gridState = libraryGridState,
                                onItemClick = ::openLibraryItem,
                                onItemLongPress = { item -> if (item.videoId != null) openMenu(item.toSong()) },
                                contentPadding = PaddingValues(bottom = sharedPagePadding.calculateBottomPadding()),
                                modifier = Modifier.weight(1f),
                                onNewPlaylist = { overlays.playlistDialog = true }
                                    .takeIf { libraryShowAll?.title == PLAYLISTS_SHELF },
                            )
                        }
                        destination == DesktopDestination.LIBRARY -> LibraryScreen(
                            signedIn = youtubeSignedIn,
                            state = libraryState,
                            listState = libraryListState,
                            onShelfItemClick = ::openLibraryItem,
                            onShelfItemLongPress = { item -> if (item.videoId != null) openMenu(item.toSong()) },
                            onNewPlaylist = { overlays.playlistDialog = true },
                            onImportSpotifyPlaylist = { spotifyImportOpen = true },
                            onShowAll = { shelf -> libraryShowAll = shelf },
                            replay = {
                                // The phone's wallet of Replay cards, or nothing until there is
                                // listening to deal them from.
                                val cards = remember(replaySummary) { replaySummary.heroCards() }
                                if (!replaySummary.isEmpty && cards.isNotEmpty()) {
                                    ShelfRow(
                                        modifier = Modifier.padding(vertical = 6.dp),
                                        contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        items(cards, key = { it.label }) { card ->
                                            ReplayCreditCard(
                                                label = card.label,
                                                value = card.value,
                                                detail = card.detail,
                                                artworkUrl = card.artworkUrl,
                                                holder = replayHolder,
                                                memberSince = replaySummary.memberSince(),
                                                onClick = { overlays.replay = true },
                                                modifier = Modifier.width(300.dp),
                                            )
                                        }
                                    }
                                }
                            },
                            onSignIn = { overlays.accounts = true },
                            onRetry = ::reloadLibrary,
                            refreshing = false,
                            onRefresh = ::reloadLibrary,
                            pullState = rememberPullToRefreshState(),
                            contentPadding = sharedPagePadding,
                            links = libraryLinks,
                            deviceItems = libraryDeviceItems,
                            showTitle = false,
                        )
                        destination == DesktopDestination.HISTORY -> DesktopHistoryPage(
                            // The account's history when there is one, and what
                            // this computer played when there is not.
                            history = remoteHistory.ifEmpty { history },
                            onSongClick = { playSong(it, source = DesktopQueueSource(DesktopStrings["history", "History"], PlaybackSourceType.HISTORY)) },
                            onDownload = ::downloadSong,
                            onAddToPlaylist = { playlistTarget = it },
                            downloadedIds = downloads.map(Song::videoId).toSet(),
                            downloadInProgress = downloadInProgress,
                            contentPadding = contentPadding,
                            menu = { song -> songMenu(song) },
                        )
                        destination in DOWNLOAD_PAGES -> Box(Modifier.fillMaxSize()) {
                            DesktopDownloadsPage(
                                downloads = downloads,
                                onSongClick = { list, song ->
                                    playSongs(list, list.indexOf(song).coerceAtLeast(0), DesktopQueueSource(DesktopStrings["downloads", "Downloads"], PlaybackSourceType.BROWSE))
                                },
                                contentPadding = contentPadding,
                                menu = { song -> songMenu(song) },
                            )
                            // Only while there is a queue to look at.
                            if (downloadInProgress.isNotEmpty() || downloadLists.isNotEmpty()) {
                                DesktopActionButton(
                                    if (downloadInProgress.isEmpty()) DesktopStrings["dl_saved_lists", "Playlists and albums"] else "Queue · ${downloadInProgress.size}",
                                    BitChordIcons.Download,
                                    onClick = { overlays.downloadManager = true },
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(end = 28.dp, bottom = 28.dp + contentPadding.calculateBottomPadding()),
                                )
                            }
                        }
                        destination == DesktopDestination.LOCAL_MUSIC -> DesktopLocalMusicPage(
                            songs = localSongs,
                            scan = DesktopLocalScanUi(
                                progress = localScanProgress,
                                skipped = localSkipped,
                                onRescan = { full -> scope.launch { refreshLocalMusic(full) } },
                            ),
                            // The list as shown (sort and filter) is the queue, so Next moves through it:
                            // a lone file left Next with nothing, since AutoPlay can't build on a local file.
                            onSongClick = { list, song ->
                                playSongs(list, list.indexOf(song).coerceAtLeast(0), DesktopQueueSource(DesktopStrings["local_music", "Local Music"], PlaybackSourceType.BROWSE))
                            },
                            contentPadding = contentPadding,
                            menu = { song -> songMenu(song) },
                        )
                    }
                }
                }
                }

            }
        }
        }
    }

}

@Composable
private fun DesktopTopBar(
    compact: Boolean,
    switch: WorkspaceSwitch,
    song: Song?,
    isPlaying: Boolean,
    isLoading: Boolean,
    previousEnabled: Boolean,
    volume: Float,
    shuffle: Boolean,
    repeatMode: DesktopRepeatMode,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onShuffleChange: (Boolean) -> Unit,
    onRepeatModeChange: (DesktopRepeatMode) -> Unit,
    onOpenNowPlaying: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onOpenAudioOutput: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    /** Which of the two the column beside the page is showing, lit on its button. */
    sidePanel: DesktopSidePanel?,
    accountAvatar: String?,
    onOpenAccounts: () -> Unit,
    /** The app's one way back — every page's own arrow was folded into this. */
    canGoBack: Boolean,
    onBack: () -> Unit,
) {
    val titleBarEnabled by DesktopTitleBarSetting.enabled.collectAsState()
    val inlineCaption = DesktopPlatform.drawsOwnWindowFrame && !titleBarEnabled
    // The same claim the player's scrubber runs through an Automix blend, but breathing slowly and
    // gently rather than strobing on the beat — the desktop's calm reading of a mix.
    val mixBlend = DesktopPlayerSettings.smartMixBlend.collectAsState()
    val reduceAnimation by DesktopPlayerSettings.reduceAnimation.collectAsState()
    val mixPulse = rememberMixPulse({ mixBlend.value }, enabled = !reduceAnimation)

    // Apple Music uses one calm strip for both player controls and window furniture. The left
    // sidebar owns the traffic lights; the rest is a balanced transport / now-playing / utility
    // layout with deliberately smaller glyphs than the phone player.
    DesktopTitleBarDragArea(Modifier.fillMaxWidth().height(64.dp)) {
        Box(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            // The window's own buttons live at the head of the sidebar; a compact window has no
            // sidebar, so there they lead this bar instead.
            if (compact && inlineCaption && !DesktopPlatform.isWindows) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .desktopWindowGlass(DesktopChromeEdge.BOTTOM)
                        .padding(start = if (DesktopPlatform.isMac) 16.dp else 10.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    DesktopWindowButtons()
                }
            }
            Row(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .desktopWindowGlass(DesktopChromeEdge.BOTTOM)
                    .padding(start = 14.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (compact) {
                    WorkspaceSwitcher(switch, null, emblem = 30.dp)
                    Spacer(Modifier.width(6.dp))
                }
                DesktopToolbarButton(onClick = onBack, enabled = canGoBack, size = 32.dp) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        DesktopStrings["back", "Back"],
                        tint = if (canGoBack) PanelInk else DesktopSecondary.copy(alpha = 0.40f),
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(6.dp))
                // The transport and what is playing live in the player bar at the foot of the window.
                Spacer(Modifier.weight(1f))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(1.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // A wide window has these in the player bar; a compact one keeps them here.
                    if (compact) {
                    Icon(
                        Icons.Rounded.VolumeUp,
                        DesktopStrings["d_volume", "Volume"],
                        tint = DesktopSecondary,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    DesktopThinSlider(
                        value = volume,
                        onValueChange = onVolumeChange,
                        idleHeight = 4.dp,
                        activeHeight = 8.dp,
                        modifier = Modifier.width(78.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    DesktopToolbarButton(onClick = onOpenAudioOutput, size = 32.dp) {
                        Icon(
                            Icons.Rounded.Headphones,
                            DesktopStrings["audio_output", "Audio output"],
                            tint = DesktopSecondary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    DesktopToolbarButton(onClick = onOpenLyrics, size = 32.dp) {
                        Icon(
                            BitChordIcons.LyricsQuote,
                            DesktopStrings["lyrics", "Lyrics"],
                            tint = if (sidePanel == DesktopSidePanel.LYRICS) PanelInk else DesktopSecondary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    DesktopToolbarButton(onClick = onOpenQueue, size = 32.dp) {
                        Icon(
                            BitChordIcons.Queue,
                            DesktopStrings["queue", "Queue"],
                            tint = if (sidePanel == DesktopSidePanel.QUEUE) PanelInk else DesktopSecondary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    }
                    DesktopAccountButton(avatar = accountAvatar, onClick = onOpenAccounts)
                }
            }
            // Windows keeps its window buttons in the top-right corner, where its users reach for them.
            if (inlineCaption) {
                DesktopWindowsCaptionButtons(Modifier.fillMaxHeight().desktopWindowGlass(DesktopChromeEdge.BOTTOM))
            }
            }
            HorizontalDivider(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                thickness = 1.dp,
                color = desktopChromeDivider(),
            )
        }
    }
}

@Composable
internal fun DesktopToolbarButton(
    onClick: () -> Unit,
    enabled: Boolean = true,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .desktopHoverWash()
            .clickable(
                enabled = enabled,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun DesktopSidebar(
    switch: WorkspaceSwitch,
    studioOpen: Boolean,
    onStudio: () -> Unit,
    destination: DesktopDestination,
    settingsOpen: Boolean,
    accountPlaylists: List<ShelfItem>,
    localPlaylists: List<DesktopPlaylist>,
    openedCollectionId: String?,
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onDestinationSelected: (DesktopDestination) -> Unit,
    onOpenAccountPlaylist: (ShelfItem) -> Unit,
    onOpenLocalPlaylist: (DesktopPlaylist) -> Unit,
    onOpenSettings: () -> Unit,
    /** Search was picked: the sidebar's box is the page's field, so it takes the focus. */
    focusSearch: Boolean,
    onSearchFocused: () -> Unit,
) {
    val searchFocusRequester = remember { FocusRequester() }
    LaunchedEffect(focusSearch) {
        if (focusSearch) {
            runCatching { searchFocusRequester.requestFocus() }
            onSearchFocused()
        }
    }
    val windowInfo = LocalWindowInfo.current
    var searchFocused by remember { mutableStateOf(false) }
    var restoreSearchFocus by remember { mutableStateOf(false) }

    LaunchedEffect(windowInfo.isWindowFocused) {
        if (!windowInfo.isWindowFocused) {
            restoreSearchFocus = searchFocused
        } else if (restoreSearchFocus) {
            // Let the desktop window finish its activation before asking Compose to put the native
            // text input target back in focus.
            yield()
            searchFocusRequester.requestFocus()
            restoreSearchFocus = false
        }
    }

    val titleBarEnabled by DesktopTitleBarSetting.enabled.collectAsState()
    val inlineCaption = DesktopPlatform.drawsOwnWindowFrame && !titleBarEnabled
    // Rows the listener has tucked away; keyed the same way the sidebar lists them.
    val hiddenSidebar by DesktopSidebarVisibility.hidden.collectAsState()
    Box(
        Modifier
            .width(220.dp)
            .fillMaxHeight()
            .desktopWindowGlass(DesktopChromeEdge.END, fade = 0.07f),
    ) {
        Column(Modifier.fillMaxSize()) {
            // The sidebar runs to the top of the window, so its head is the window's caption: the
            // three buttons, and room to take hold of the window by.
            if (inlineCaption) {
                DesktopTitleBarDragArea(Modifier.fillMaxWidth().height(SIDEBAR_CAPTION_HEIGHT)) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .padding(start = if (DesktopPlatform.isMac) 16.dp else 10.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        DesktopWindowButtons()
                    }
                }
            }
        Column(
            Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = if (inlineCaption) 4.dp else 16.dp, bottom = 16.dp),
        ) {
            // Brio's wordmark at the head of the sidebar, which also leads to the other workspaces.
            WorkspaceSwitcher(switch, 196.dp)
            Spacer(Modifier.height(14.dp))
            DesktopSearchField(
                query = query,
                onQueryChange = onQueryChange,
                onSearch = onSearch,
                focusRequester = searchFocusRequester,
                onFocusChanged = { searchFocused = it },
            )
            Spacer(Modifier.height(20.dp))
            if (switch.current.listens) {
            if (switch.current == BrioWorkspace.STUDIO) {
                DesktopSidebarItem(Icons.Rounded.Palette, DesktopStrings["ws_appearances", "Appearances"], studioOpen, onClick = onStudio)
                Spacer(Modifier.height(6.dp))
                HorizontalDivider(color = desktopChromeDivider())
                Spacer(Modifier.height(12.dp))
            }
            DesktopSidebarItem(BitChordIcons.Home, DesktopStrings["home", "Home"], destination == DesktopDestination.LISTEN_NOW) {
                onDestinationSelected(DesktopDestination.LISTEN_NOW)
            }
            DesktopSidebarItem(BitChordIcons.Explore, "Explore", destination == DesktopDestination.EXPLORE) {
                onDestinationSelected(DesktopDestination.EXPLORE)
            }
            DesktopSidebarItem(Icons.Rounded.Radio, "Radio", destination == DesktopDestination.RADIO) {
                onDestinationSelected(DesktopDestination.RADIO)
            }
            DesktopSidebarItem(BitChordIcons.Library, "Library", destination == DesktopDestination.LIBRARY) {
                onDestinationSelected(DesktopDestination.LIBRARY)
            }
            DesktopSidebarItem(BitChordIcons.Search, "Search", destination == DesktopDestination.SEARCH) {
                onDestinationSelected(DesktopDestination.SEARCH)
            }
            Spacer(Modifier.height(6.dp))
            HorizontalDivider(color = desktopChromeDivider())
            Spacer(Modifier.height(12.dp))
            if (HISTORY_KEY !in hiddenSidebar) {
                DesktopSidebarItem(
                    BitChordIcons.Clock,
                    "History",
                    destination == DesktopDestination.HISTORY,
                    onClick = { onDestinationSelected(DesktopDestination.HISTORY) },
                    onHide = { DesktopSidebarVisibility.hide(HISTORY_KEY, "History") },
                )
            }
            val queued by DesktopDownloadQueue.active.collectAsState()
            if (DOWNLOADS_KEY !in hiddenSidebar) {
                DesktopSidebarItem(
                    BitChordIcons.Download,
                    if (queued.isEmpty()) "Downloads" else "Downloads · ${queued.size}",
                    destination == DesktopDestination.DOWNLOADS,
                    onClick = { onDestinationSelected(DesktopDestination.DOWNLOADS) },
                    onHide = { DesktopSidebarVisibility.hide(DOWNLOADS_KEY, "Downloads") },
                )
            }
            if (LOCAL_MUSIC_KEY !in hiddenSidebar) {
                DesktopSidebarItem(
                    BitChordIcons.Library,
                    "Local Music",
                    destination == DesktopDestination.LOCAL_MUSIC,
                    onClick = { onDestinationSelected(DesktopDestination.LOCAL_MUSIC) },
                    onHide = { DesktopSidebarVisibility.hide(LOCAL_MUSIC_KEY, "Local Music") },
                )
            }
            Spacer(Modifier.height(6.dp))
            HorizontalDivider(color = desktopChromeDivider())
            Spacer(Modifier.height(12.dp))
            val visibleAccount = accountPlaylists.filterNot { "account:${it.browseId}" in hiddenSidebar }
            val visibleLocal = localPlaylists.filterNot { "local:${it.id}" in hiddenSidebar }
            val pageScroll = rememberLazyListState()
            LazyColumn(
                state = pageScroll,
                modifier = Modifier.fillMaxWidth().weight(1f).brioScrollbar(pageScroll),
                contentPadding = PaddingValues(bottom = 8.dp),
            ) {
                items(visibleAccount, key = { "account:${it.browseId}" }) { playlist ->
                    val liked = playlist.browseId?.removePrefix("VL") == "LM"
                    DesktopSidebarItem(
                        Icons.AutoMirrored.Rounded.PlaylistPlay,
                        playlist.title,
                        openedCollectionId == playlist.browseId,
                        artwork = playlist.thumbnailUrl,
                        liked = liked,
                        subtitle = if (liked) "Playlist \u2022 Auto" else "Playlist",
                        onClick = { onOpenAccountPlaylist(playlist) },
                        onHide = {
                            DesktopSidebarVisibility.hide("account:${playlist.browseId}", playlist.title)
                        },
                    )
                }
                items(visibleLocal, key = { "local:${it.id}" }) { playlist ->
                    DesktopSidebarItem(
                        Icons.AutoMirrored.Rounded.PlaylistPlay,
                        playlist.title,
                        openedCollectionId == playlist.id,
                        artwork = playlist.songs.firstOrNull()?.thumbnailUrl,
                        subtitle = "Playlist \u2022 ${playlist.songs.size} " + if (playlist.songs.size == 1) "song" else "songs",
                        onClick = { onOpenLocalPlaylist(playlist) },
                        onHide = { DesktopSidebarVisibility.hide("local:${playlist.id}", playlist.title) },
                    )
                }
                if (visibleAccount.isEmpty() && visibleLocal.isEmpty()) {
                    item {
                        Text(
                            "Your playlists will appear here",
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp),
                            color = DesktopSecondary.copy(alpha = 0.68f),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            } else {
                switch.current.places.forEach { place ->
                    DesktopSidebarItem(place.icon, place.label, destination == place.destination && !settingsOpen) { onDestinationSelected(place.destination) }
                }
                Spacer(Modifier.weight(1f))
            }
            HorizontalDivider(color = desktopChromeDivider())
            Spacer(Modifier.height(8.dp))
            if (hiddenSidebar.isNotEmpty() && switch.current.listens) {
                DesktopSidebarRestoreRow(hiddenSidebar)
            }
            DesktopSidebarItem(Icons.Rounded.Settings, "Settings", settingsOpen) {
                onOpenSettings()
            }
        }
        }
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .width(1.dp)
                .fillMaxHeight()
                .background(desktopChromeDivider()),
        )
    }
}

@Composable
private fun DesktopSidebarItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    /** When set, a right-click offers to hide the row — see [DesktopSidebarVisibility]. */
    onHide: (() -> Unit)? = null,
    /** A playlist row: its cover and a second line, Spotify's library way, in place of the icon. */
    artwork: String? = null,
    subtitle: String? = null,
    /** Liked Music: Brio's pink square with a heart instead of a cover. */
    liked: Boolean = false,
    onClick: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    // A playlist row tints the page to its cover under the mouse, as Home's cards do.
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val reportArt = LocalCardHoverArt.current
    if (artwork != null && reportArt != null) {
        LaunchedEffect(hovered) {
            if (hovered) {
                reportArt(artwork, true)
            } else {
                kotlinx.coroutines.delay(160)
                reportArt(artwork, false)
            }
        }
    }
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .hoverable(hover)
                .desktopHoverFill()
                .clip(RoundedCornerShape(7.dp))
                .background(if (selected) PanelInk.copy(alpha = 0.12f) else Color.Transparent)
                .clickable(onClick = onClick)
                .then(
                    if (onHide == null) Modifier
                    else Modifier.pointerInput(onHide) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                    menuOpen = true
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                    },
                )
                .padding(horizontal = if (subtitle != null) 6.dp else 9.dp, vertical = if (subtitle != null) 5.dp else 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when {
                liked -> Box(
                    Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF5B2A86), DesktopAccent))),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Favorite, null, tint = PanelInk, modifier = Modifier.size(18.dp))
                }
                subtitle != null -> if (artwork != null) {
                    DesktopArtwork(artwork, Modifier.size(40.dp).clip(RoundedCornerShape(6.dp)), px = 96)
                } else {
                    Box(
                        Modifier.size(40.dp).clip(RoundedCornerShape(6.dp)).background(PanelInk.copy(alpha = 0.08f)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(BitChordIcons.MusicNote, null, tint = DesktopSecondary, modifier = Modifier.size(18.dp)) }
                }
                else -> Icon(icon, label, tint = if (selected) DesktopAccent else DesktopSecondary, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(if (subtitle != null) 12.dp else 10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    label,
                    color = if (selected) DesktopAccent else if (subtitle != null) PanelInk else DesktopSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        subtitle,
                        color = DesktopSecondary,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (onHide != null) {
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text(DesktopStrings["hide_from_sidebar", "Hide from sidebar"]) },
                    onClick = {
                        menuOpen = false
                        onHide()
                    },
                )
            }
        }
    }
}

/** The secondary destinations that can be tucked away, by the key they hide under. */
internal const val HISTORY_KEY = "dest:HISTORY"
internal const val DOWNLOADS_KEY = "dest:DOWNLOADS"
internal const val LOCAL_MUSIC_KEY = "dest:LOCAL_MUSIC"

/**
 * The "N hidden" row that brings tucked-away rows back: a menu of everything
 * hidden, each restoring on its own, plus a "Show all". Only drawn while
 * something is hidden, so an ordinary sidebar never shows it.
 */
@Composable
private fun DesktopSidebarRestoreRow(hidden: Map<String, String>) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .desktopHoverFill()
                .clip(RoundedCornerShape(7.dp))
                .clickable { open = true }
                .padding(horizontal = 9.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.RemoveCircleOutline,
                null,
                tint = DesktopSecondary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                DesktopStrings.format("n_hidden", hidden.size, fallback = "%1\$d hidden"),
                color = DesktopSecondary,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            hidden.forEach { (key, label) ->
                DropdownMenuItem(
                    text = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    onClick = {
                        DesktopSidebarVisibility.show(key)
                        if (DesktopSidebarVisibility.hidden.value.isEmpty()) open = false
                    },
                )
            }
            if (hidden.size > 1) {
                DropdownMenuItem(
                    text = { Text(DesktopStrings["show_all", "Show all"]) },
                    onClick = {
                        DesktopSidebarVisibility.showAll()
                        open = false
                    },
                )
            }
        }
    }
}

@Composable
private fun DesktopBottomChrome(
    compact: Boolean,
    workspace: BrioWorkspace,
    destination: DesktopDestination,
    song: Song?,
    isPlaying: Boolean,
    onDestinationSelected: (DesktopDestination) -> Unit,
    onExpand: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (compact && song != null) {
            DesktopMiniPlayer(
                song = song,
                isPlaying = isPlaying,
                onExpand = onExpand,
                onPlayPause = onPlayPause,
                onNext = onNext,
            )
        }
        DesktopFloatingNavigation(workspace, destination, onDestinationSelected)
    }
}

@Composable
private fun DesktopFloatingNavigation(
    workspace: BrioWorkspace,
    destination: DesktopDestination,
    onDestinationSelected: (DesktopDestination) -> Unit,
) {
    val tabs = if (!workspace.listens) workspace.places.map { it.destination to (it.icon to it.label) } else listOf(
        DesktopDestination.LISTEN_NOW to (BitChordIcons.Play to "Play"),
        DesktopDestination.EXPLORE to (BitChordIcons.Explore to "Explore"),
        DesktopDestination.LIBRARY to (BitChordIcons.Library to "Library"),
        DesktopDestination.SEARCH to (BitChordIcons.Search to "Search"),
    )
    val selected = tabs.firstOrNull { it.first == destination }?.first ?: DesktopDestination.LIBRARY.takeIf { workspace.listens }
    val shape = RoundedCornerShape(percent = 50)
    Surface(
        modifier = Modifier
            .widthIn(max = when { workspace.places.size > 6 -> 800.dp; workspace.places.size > 4 -> 640.dp; else -> 440.dp })
            .fillMaxWidth()
            .clip(shape)
            .desktopBarGlass(shape),
        shape = shape,
        color = Color.Transparent,
        tonalElevation = 0.dp,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            tabs.forEach { (item, iconAndLabel) ->
                val isSelected = item == selected
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(if (isSelected) DesktopAccent.copy(alpha = 0.18f) else Color.Transparent)
                        .clickable { onDestinationSelected(item) }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(iconAndLabel.first, iconAndLabel.second, tint = if (isSelected) DesktopAccent else DesktopSecondary, modifier = Modifier.size(20.dp))
                    // Six pages go in the room of four, so theirs are cut rather than broken over two lines.
                    Text(iconAndLabel.second, color = if (isSelected) PanelInk else DesktopSecondary, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun DesktopMiniPlayer(
    song: Song,
    isPlaying: Boolean,
    onExpand: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
) {
    val shape = RoundedCornerShape(percent = 50)
    Row(
        Modifier
            .widthIn(max = 440.dp)
            .fillMaxWidth()
            .clip(shape)
            .desktopBarGlass(shape)
            .clickable(onClick = onExpand)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DesktopArtwork(song.thumbnailUrl, Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)), px = ROW_ART_PX)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(song.artist, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                PlaybackQualityLabel(song, isLoading = false, Modifier.padding(start = 8.dp), compact = true, showText = false)
            }
        }
        IconButton(onClick = onPlayPause) {
            Icon(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (isPlaying) "Pause" else "Play", tint = PanelInk)
        }
        IconButton(onClick = onNext) {
            Icon(Icons.Rounded.FastForward, DesktopStrings["widget_next", "Next"], tint = PanelInk)
        }
    }
}

@Composable
internal fun DesktopSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester = remember { FocusRequester() },
    onFocusChanged: (Boolean) -> Unit = {},
    placeholder: String = "Search",
) {
    val searchShape = RoundedCornerShape(7.dp)
    Box(
        modifier
            .fillMaxWidth()
            .height(36.dp)
            .clip(searchShape)
            .background(PanelInk.copy(alpha = 0.07f))
            .border(1.dp, PanelInk.copy(alpha = 0.10f), searchShape)
            .clickable { focusRequester.requestFocus() }
            .padding(horizontal = 9.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .onFocusChanged { onFocusChanged(it.isFocused) }
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.Enter) {
                        onSearch()
                        true
                    } else {
                        false
                    }
                },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = PanelInk),
            cursorBrush = SolidColor(DesktopAccent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            decorationBox = { innerTextField ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        BitChordIcons.Search,
                        contentDescription = null,
                        tint = DesktopSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isBlank()) {
                            Text(placeholder, color = DesktopSecondary, maxLines = 1)
                        }
                        innerTextField()
                    }
                }
            },
        )
    }
}

@Composable
private fun DesktopFrame(
    /** The covers a Studio background may follow. */
    art: () -> StudioArt,
    containerColor: Color,
    modifier: Modifier = Modifier,
    /**
     * The open page's own colours, painted across the whole window rather than only the content
     * area, so the title bar, top bar and sidebar take their tint from the page they are framing
     * instead of staying a flat slab beside it.
     */
    /** Receives true when its solid base should be left clear for the system material. */
    backdrop: @Composable (transparentBase: Boolean) -> Unit,
    topBar: @Composable (Boolean) -> Unit,
    sidebar: @Composable () -> Unit,
    bottomBar: @Composable (Boolean) -> Unit,
    /** The player along the foot of a wide window, under the sidebar and the page alike. */
    playerBar: @Composable () -> Unit = {},
    /** The column on the far side of the page — the lyrics or the queue, when one is open. */
    trailing: @Composable () -> Unit = {},
    overlay: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val dress by DesktopAppearanceSettings.look.collectAsState()
    // The parts move between the two frames rather than being made again, so the page keeps its place.
    val parts = remember { FrameParts() }
    parts.sidebarNow = sidebar
    parts.trailingNow = trailing
    parts.overlayNow = overlay
    parts.contentNow = content
    if (dress.studio) {
        StudioWindow(dress, art) { scene ->
            StudioFrame(StudioFrameArgs(modifier, scene, topBar, parts.sidebar, bottomBar, playerBar, parts.trailing, parts.overlay), parts.content)
        }
        return
    }
    // Held out here rather than inside the constraints box.
    val haze = remember { HazeState() }
    // With a system material active, the window stays clear under its chrome. The app-background
    // preference decides whether the page and side column also stay clear or retain their solid
    // gray ground.
    val material by DesktopWindowBackdrop.active.collectAsState()
    val appBackground by DesktopWindowBackdrop.appBackground.collectAsState()
    val glass = material != DesktopBackdrop.OFF
    val materialBehindApp = glass && appBackground
    val maximized by DesktopWindowMode.maximized.collectAsState()
    val roundCorners = DesktopPlatform.isMac && !maximized
    // Liquid glass: the bar floats over the page and blurs it, instead of sitting under it.
    val liquidGlass by DesktopAppearanceSettings.liquidGlass.collectAsState()
    val panels by DesktopAppearanceSettings.panels.collectAsState()
    // Full screen runs the page to the screen's edges, so the panels lose their gaps there.
    val fullScreen by DesktopWindowMode.fullScreen.collectAsState()
    val refinedLook by DesktopAppearanceSettings.look.collectAsState()
    val tokens = LocalBrioTokens.current
    val refined = refinedLook.refined
    CompositionLocalProvider(LocalDesktopHaze provides haze) {
        Box(
            modifier
                .fillMaxSize()
                .then(if (roundCorners) Modifier.clip(RoundedCornerShape(10.dp)) else Modifier)
                .then(
                    when {
                        // The Refined ground keeps its own colour, with a little of the material behind it.
                        glass && refined -> Modifier.background(tokens.ground.copy(alpha = 0.80f))
                        glass -> Modifier
                        refined -> Modifier.background(tokens.ground)
                        // Panels sit on a darker ground, so their edges read without lines.
                        panels -> Modifier.background(DesktopSurface)
                        else -> Modifier.background(containerColor)
                    },
                ),
        ) {
            // Both sources of the same state: the chrome blurs the backdrop behind it, and the
            // floating bottom bar blurs the page scrolling under it.
            // With panels the backdrop is drawn inside the page's panel instead (below), so the dark
            // ground stays visible in the gaps.
            if (!glass && !panels) Box(Modifier.fillMaxSize().hazeSource(haze)) { backdrop(false) }
            Column(Modifier.fillMaxSize()) {
                // Above everything, and outside the box the rest of the window is drawn in, because
                // that is what a title bar is.
                DesktopTitleBar()
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        val compact = maxWidth < 980.dp
                        // The sidebar runs the full height of the window, its head the window's
                        // caption; the player's bar and the page share the column beside it.
                        Column(Modifier.fillMaxSize()) {
                        val panelled = panels && !compact && !fullScreen
                        val panelShape = RoundedCornerShape(12.dp)
                        val panelFill = when {
                            refined -> tokens.panel.copy(alpha = if (glass) 0.55f else 1f)
                            glass -> PanelInk.copy(alpha = 0.035f)
                            else -> containerColor
                        }
                        Row(Modifier.fillMaxWidth().weight(1f)) {
                            if (!compact) {
                                Box(
                                    if (panelled) {
                                        Modifier.padding(start = 8.dp, top = 8.dp, bottom = 8.dp).clip(panelShape).background(panelFill)
                                    } else {
                                        Modifier
                                    },
                                ) { parts.sidebar() }
                            }
                            Column(Modifier.weight(1f).fillMaxHeight()) {
                            // With panels the bar sits on the ground above the page, as Spotify's
                            // does, so the window buttons meet the window's own corner, not a gap.
                            if (panelled) topBar(compact)
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .then(
                                        if (panelled) {
                                            Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp).clip(panelShape).background(panelFill)
                                        } else {
                                            Modifier
                                        },
                                    ),
                            ) {
                            if (!panelled) topBar(compact)
                            Row(Modifier.fillMaxWidth().weight(1f)) {
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .then(
                                            if (glass && !materialBehindApp) {
                                                Modifier.background(containerColor)
                                            } else {
                                                Modifier
                                            },
                                        ),
                                ) {
                                    Box(Modifier.fillMaxSize().hazeSource(haze)) {
                                        if (glass) backdrop(materialBehindApp) else if (panels) backdrop(false)
                                        parts.content(
                                            PaddingValues(
                                                start = 0.dp,
                                                end = 0.dp,
                                                // Room for the bar that floats over this, so the
                                                // last row can still be scrolled clear of it.
                                                bottom = when {
                                                    compact -> 128.dp
                                                    liquidGlass -> PLAYER_BAR_HEIGHT + 32.dp
                                                    else -> 16.dp
                                                },
                                            ),
                                        )
                                    }
                                    if (compact) {
                                        Box(Modifier.align(Alignment.BottomCenter)) { bottomBar(true) }
                                    } else if (liquidGlass) {
                                        Box(Modifier.align(Alignment.BottomCenter)) { playerBar() }
                                    }
                                }
                                Box(
                                    Modifier
                                        .fillMaxHeight()
                                        .then(
                                            if (glass && !materialBehindApp) {
                                                Modifier.background(containerColor)
                                            } else {
                                                Modifier
                                            },
                                        ),
                                ) { parts.trailing() }
                            }
                            }
                            }
                        }
                        if (!compact && !liquidGlass) playerBar()
                        }
                    }
                    parts.overlay()
                }
            }
        }
    }
}

/**
 * What [DesktopFrame] paints behind the window.
 *
 * [artworkUrl] is the page's lead artwork when it has one, and the mesh built from it is laid under
 * ink so a page of text stays readable over it.
 */
@Composable
private fun DesktopPageBackdrop(artworkUrl: String?, transparentBase: Boolean) {
    Box(
        Modifier
            .fillMaxSize()
            .then(if (transparentBase) Modifier else Modifier.background(DesktopBackground)),
    ) {
        // Remembered through a null, so the tint fades out instead of vanishing.
        var shownUrl by remember { mutableStateOf(artworkUrl) }
        if (artworkUrl != null) shownUrl = artworkUrl
        val presence by animateFloatAsState(if (artworkUrl != null) 1f else 0f, tween(450), label = "backdropPresence")
        val url = shownUrl
        if (url != null && presence > 0f) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = presence }) { DesktopMesh(url) }
            Box(
                Modifier.fillMaxSize().graphicsLayer { alpha = presence }.background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.30f),
                            Color.Black.copy(alpha = 0.72f),
                            Color.Black.copy(alpha = 0.88f),
                        ),
                    ),
                ),
            )
        }
        val grain by DesktopAppearanceSettings.grain.collectAsState()
        if (grain) DesktopGrain()
    }
}

/** A fine, still film grain over the page — the sandy texture that keeps flat colour from looking plastic. */
@Composable
internal fun DesktopGrain() {
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) { drawRect(GrainBrush, alpha = GRAIN_ALPHA) }
}

/** Made once: every place with grain draws the same tile. */
private val GrainBrush by lazy {
    val size = 192
    val random = java.util.Random(7)
    val image = java.awt.image.BufferedImage(size, size, java.awt.image.BufferedImage.TYPE_INT_ARGB)
    for (y in 0 until size) for (x in 0 until size) {
        val light = random.nextBoolean()
        val alpha = random.nextInt(256)
        image.setRGB(x, y, (alpha shl 24) or (if (light) 0xFFFFFF else 0x000000))
    }
    androidx.compose.ui.graphics.ShaderBrush(
        androidx.compose.ui.graphics.ImageShader(
            image.toComposeImageBitmap(),
            androidx.compose.ui.graphics.TileMode.Repeated,
            androidx.compose.ui.graphics.TileMode.Repeated,
        ),
    )
}

private const val GRAIN_ALPHA = 0.045f

/** What the mesh is averaged from — coarse by design. */
/** Whether AutoPlay may offer a song this session has already played or suggested. */
internal const val KEY_DONT_REPEAT_SUGGESTIONS = "dont_repeat_suggestions"

internal const val KEY_LIBRARY_SORT = "library_sort"

private const val MESH_SOURCE_PX = 120



/** Enough to scroll through, short of turning the shelf into the history page. */
/** The Library's "On device" cards — the phone's ids for the two folders, so their cards draw alike. */
private const val LOCAL_DOWNLOADS_ID = "local:downloads"
private const val LOCAL_MUSIC_ID = "local:all"
private const val LOCAL_PLAYLIST_PREFIX = "desktop-playlist:"



/**
 * An artist: their picture, the numbers under it, their top songs, and the carousels of what they
 * have released.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopArtistPage(
    state: UiState<ArtistPage>,
    fallbackName: String,
    onRetry: () -> Unit,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onShuffle: (List<Song>) -> Unit,
    /** The ⋮ on a top song, or a right-click on it. */
    onOpenMenu: (Song) -> Unit,
    onShelfItemClick: (ShelfItem, String?) -> Unit,
    /** Null for a guest: a channel subscription is the account's. */
    onToggleSubscription: ((SubscriptionState) -> Unit)?,
    contentPadding: PaddingValues,
) {
    DesktopPageScaffold(contentPadding) {
        when (state) {
            UiState.Loading -> Box(Modifier.fillMaxSize()) {
                DesktopLoadingPage("Loading $fallbackName…")
            }
            is UiState.Error -> Box(Modifier.fillMaxSize()) {
                DesktopErrorPage(state.message, onRetry)
            }
            is UiState.Success -> {
                val artist = state.data
                val name = artist.name?.takeIf(String::isNotBlank) ?: fallbackName
                val palette = rememberDesktopArtworkPalette(artist.thumbnailUrl)
                // Android caps the top-songs block and pages it sideways so the release shelves are
                // not buried under a hundred rows.
                val top = artist.songs.take(MAX_ARTIST_SONGS)
                Box(Modifier.fillMaxSize()) {
                    val pageScroll = rememberLazyListState()
                    LazyColumn(
                        state = pageScroll,
                        modifier = Modifier.brioScrollbar(pageScroll),
                        contentPadding = pagePadding(bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        item(key = "artist-header") {
                            DesktopArtistBanner(artist.thumbnailUrl, name, palette)
                        }
                        if (artist.subscriberCountText != null || artist.monthlyListenerCount != null) {
                            item(key = "artist-stats") {
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = DesktopPageGutter, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    // YouTube's own text already reads "1.2M subscribers" in full,
                                    // so only the number is kept and the label re-said in the app's
                                    // words.
                                    artist.subscriberCountText?.let {
                                        DesktopStatChip(Icons.Rounded.Person, "${it.substringBefore(' ')} subscribers")
                                    }
                                    artist.monthlyListenerCount?.let {
                                        DesktopStatChip(Icons.Rounded.GraphicEq, "${it.substringBefore(' ')} monthly listeners")
                                    }
                                }
                            }
                        }
                        item(key = "artist-actions") {
                            // The phone's artist controls: subscribing first, where saving sits on a
                            // release, then the labelled Play pill and Shuffle.
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = DesktopPageGutter, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val subscription = artist.subscription
                                if (subscription != null && onToggleSubscription != null) {
                                    DesktopCircleButton(
                                        if (subscription.subscribed) BitChordIcons.Check else BitChordIcons.Plus,
                                        if (subscription.subscribed) {
                                            DesktopStrings["unsubscribe", "Unsubscribe"]
                                        } else {
                                            DesktopStrings["subscribe", "Subscribe"]
                                        },
                                        onClick = { onToggleSubscription(subscription) },
                                    )
                                }
                                DesktopPlayPill(
                                    label = DesktopStrings["play", "Play"],
                                    onClick = { if (top.isNotEmpty()) onPlaySongs(top, 0) },
                                )
                                DesktopCircleButton(BitChordIcons.Shuffle, DesktopStrings["shuffle", "Shuffle"], onClick = { onShuffle(top) })
                            }
                        }
                        artist.description?.takeIf(String::isNotBlank)?.let { blurb ->
                            item(key = "artist-about") {
                                Column(Modifier.padding(top = 16.dp)) {
                                    SectionTitle(DesktopStrings["d_about_artist", "About artist"])
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        blurb,
                                        color = DesktopSecondary,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(horizontal = DesktopPageGutter),
                                    )
                                }
                            }
                        }
                        if (top.isNotEmpty()) {
                            // Paged sideways four to a column, the way Home lists Recents.
                            item(key = "artist-top-songs") {
                                Column(Modifier.padding(top = 20.dp, bottom = 6.dp)) {
                                    SectionTitle(DesktopStrings["top_songs", "Top songs"])
                                    Spacer(Modifier.height(8.dp))
                                    BoxWithConstraints {
                                        val columnWidth = trackColumnWidth(maxWidth)
                                        ShelfRow(
                                            contentPadding = PaddingValues(horizontal = DesktopPageGutter),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            items(top.withIndex().chunked(ARTIST_SONGS_PER_COLUMN)) { column ->
                                                Column(Modifier.width(columnWidth)) {
                                                    column.forEach { (index, song) ->
                                                        CompactTrackRow(
                                                            title = song.title,
                                                            subtitle = song.artist,
                                                            thumbnailUrl = song.thumbnailUrl,
                                                            onClick = { onPlaySongs(top, index) },
                                                            onLongPress = { onOpenMenu(song) },
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        artist.sections.forEach { shelf ->
                            item(key = "artist-shelf-${shelf.title}") {
                                Box(Modifier.padding(top = 18.dp)) {
                                    DesktopShelf(shelf, onItemClick = onShelfItemClick)
                                }
                            }
                        }
                        if (top.isEmpty() && artist.sections.isEmpty()) {
                            item {
                                DesktopEmptyPage(
                                    Icons.Rounded.Person,
                                    "Nothing to show for $name",
                                    "YouTube Music has no songs or releases on this page.",
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The photograph, and the name across the foot of it. */
@Composable
private fun DesktopArtistBanner(url: String?, name: String, palette: DesktopArtworkPalette) {
    Box(Modifier.fillMaxWidth().height(ARTIST_BANNER_HEIGHT)) {
        DesktopArtwork(url, Modifier.matchParentSize(), px = HEADER_ART_PX)
        // Two washes rather than one.
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.55f to palette.primary.copy(alpha = 0.18f),
                    1f to DesktopSurface,
                ),
            ),
        )
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.35f),
                    0.4f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.45f),
                ),
            ),
        )
        Text(
            name,
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = DesktopPageGutter, end = DesktopPageGutter, bottom = 18.dp),
        )
    }
}

@Composable
private fun DesktopStatChip(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(DesktopGlass.copy(alpha = 0.55f))
            .border(0.5.dp, Color.White.copy(alpha = 0.10f), CircleShape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = DesktopSecondary, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(7.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = Color.White)
    }
}

/** The artist page that is open, and the name to bill it under until it loads. */
/** The page an artist's tracks were started from. */
private fun artistSource(target: DesktopArtistTarget) =
    DesktopQueueSource(target.name, PlaybackSourceType.BROWSE, target.browseId)

/** The album or playlist a queue was started from. */
private fun collectionSource(collection: DesktopCollection) =
    DesktopQueueSource(collection.title, PlaybackSourceType.BROWSE, collection.browseId)

/** Where a queue was started from, for the player's "Playing from" caption. */
internal data class DesktopQueueSource(
    val title: String,
    val type: PlaybackSourceType,
    val id: String? = null,
)

/**
 * Where this row says it was played from, as the shared queue rules take it — the phone's
 * `play()` makes the same one from the first row of what it was handed.
 */
private fun Song.queueSource(): QueueSource = QueueSource(
    title = playbackSource ?: albumName ?: "Queue",
    type = playbackSourceType ?: PlaybackSourceType.QUEUE,
    id = playbackSourceId,
)

/** Stamps [source] onto a row, leaving one that already names its origin alone. */
private fun Song.withSource(source: DesktopQueueSource?): Song = when {
    source == null || playbackSource != null -> this
    else -> copy(
        playbackSource = source.title,
        playbackSourceType = source.type,
        playbackSourceId = source.id,
    )
}

private data class DesktopArtistTarget(val browseId: String, val name: String)

/** One place the window has been: which page, and whatever was open on it. */
private data class DesktopNavEntry(
    val destination: DesktopDestination,
    val artist: DesktopArtistTarget?,
    val collection: DesktopCollection?,
    val mood: MoodGenre?,
    val showAll: HomeShelf?,
    val replay: Boolean,
    val settings: DesktopSettingsPage?,
    val workspace: BrioWorkspace,
) {
    /** One of the pages where Brio listens, which Metadata and Resolve have none of. Settings belongs to all. */
    val listens: Boolean
        get() = settings == null && (destination.workspace == null || artist != null || collection != null || mood != null || showAll != null || replay)

    /** What makes two entries the same place: an album that paged in more tracks has not moved. */
    val key: List<Any?>
        get() = listOf(destination, artist?.browseId, collection?.browseId, mood?.browseId, mood?.params, showAll?.title, replay, settings)
}

/** How a workspace was left. */
private class WorkspaceSlot(
    val place: DesktopNavEntry,
    val back: List<DesktopNavEntry>,
    val forward: List<DesktopNavEntry>,
    val query: String = "",
    val filter: SearchFilter = SearchFilter.ALL,
    val rows: List<SearchResult> = emptyList(),
    val committed: Boolean = false,
    /** Its search had not come back yet. */
    val unfinished: Boolean = false,
)

/** The one Downloads page, as either workspace lists it. */
private val DOWNLOAD_PAGES = setOf(DesktopDestination.DOWNLOADS, DesktopDestination.RESOLVE_DOWNLOADS)

/** How far a repair has got, for the end of its row in the sidebar. */
private fun repairShare(studio: MetadataStudio): String =
    if (studio.page == StudioPage.WORKING) "${studio.results.size * 100 / maxOf(1, studio.workTotal)}%" else ""

/** Deep enough for any way back anyone takes; the oldest fall off. */
private const val NAV_HISTORY_LIMIT = 50

/** The strip at the head of the sidebar that holds the window's buttons and can be dragged by. */
private val SIDEBAR_CAPTION_HEIGHT = 34.dp


@Composable
private fun DesktopHistoryPage(
    history: List<Song>,
    onSongClick: (Song) -> Unit,
    onDownload: (Song) -> Unit,
    onAddToPlaylist: (Song) -> Unit,
    downloadedIds: Set<String>,
    downloadInProgress: Set<String>,
    contentPadding: PaddingValues,
    menu: (@Composable (Song) -> Unit)? = null,
) {
    DesktopPageScaffold(contentPadding) {
        val isCurrentRow = rememberPlayingRowMatcher(history)
        val pageScroll = rememberLazyListState()
        LazyColumn(
            state = pageScroll,
            modifier = Modifier.brioScrollbar(pageScroll),
            contentPadding = pagePadding(start = DesktopPageGutter, end = DesktopPageGutter, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (history.isEmpty()) item { DesktopEmptyPage(BitChordIcons.Clock, "Nothing played yet", "Songs you play will show up here.") }
            else items(history, key = Song::videoId) {
                DesktopSongRow(
                    song = it,
                    isCurrent = isCurrentRow(it),
                    liked = false,
                    onClick = onSongClick,
                    onToggleLike = null,
                    onDownload = onDownload,
                    onAddToPlaylist = onAddToPlaylist,
                    downloaded = it.videoId in downloadedIds,
                    downloadInProgress = it.videoId in downloadInProgress,
                    menu = menu,
                )
            }
        }
    }
}

@Composable
private fun DesktopDownloadsPage(
    downloads: List<Song>,
    onSongClick: (List<Song>, Song) -> Unit,
    contentPadding: PaddingValues,
    menu: (@Composable (Song) -> Unit)? = null,
) {
    DesktopLocalMusicPage(
        songs = downloads,
        onSongClick = onSongClick,
        contentPadding = contentPadding,
        menu = menu,
        title = DesktopStrings["downloads", "Downloads"],
        subtitle = DesktopStrings["d_available_offline", "Available offline"],
        emptyIcon = BitChordIcons.Download,
        emptyTitle = DesktopStrings["d_no_downloads", "No downloads"],
        emptyDescription = DesktopStrings["d_downloaded_songs_will_appear_here", "Downloaded songs will appear here."],
        persistenceKey = "downloaded",
    )
}

@Composable
private fun DesktopLocalMusicPage(
    songs: List<Song>,
    onSongClick: (List<Song>, Song) -> Unit,
    contentPadding: PaddingValues,
    title: String = "Local Music",
    subtitle: String = "Audio files found in Music and Downloads",
    emptyIcon: androidx.compose.ui.graphics.vector.ImageVector = BitChordIcons.MusicNote,
    emptyTitle: String = "No local music",
    emptyDescription: String = "Put audio files in your Music folder and reopen this page.",
    persistenceKey: String = "local",
    menu: (@Composable (Song) -> Unit)? = null,
    /** The scan controls; only the Local Music page itself has them. */
    scan: DesktopLocalScanUi? = null,
) {
    val persistence = remember { DesktopPersistence() }
    var selectedTab by remember(persistenceKey) { mutableStateOf(0) }
    var searchQuery by remember(persistenceKey) { mutableStateOf("") }
    var view by remember(persistenceKey) {
        mutableStateOf(
            if (persistence.string("${persistenceKey}_view", "LIST") == "GRID") {
                DesktopLibraryView.GRID
            } else {
                DesktopLibraryView.LIST
            },
        )
    }
    var sort by remember(persistenceKey) {
        mutableStateOf(
            runCatching {
                DesktopLibrarySort.valueOf(persistence.string("${persistenceKey}_sort", "TITLE_ASC"))
            }.getOrDefault(DesktopLibrarySort.TITLE_ASC),
        )
    }
    var drillDown by remember(persistenceKey) { mutableStateOf<Pair<String, List<Song>>?>(null) }
    val filteredSongs = remember(songs, sort, searchQuery) {
        songs.sortedForDesktopLibrary(sort).filter { song ->
            // The path too, so a folder or file name finds its songs.
            searchQuery.isBlank() || song.title.contains(searchQuery, true) || song.artist.contains(searchQuery, true) ||
                song.albumName.orEmpty().contains(searchQuery, true) || song.localPath.orEmpty().contains(searchQuery, true)
        }
    }
    val folders = remember(filteredSongs) {
        filteredSongs.filter { it.localFolder() != null }
            .groupBy { folderDisplayName(it.localFolder()!!) }
            .entries.sortedBy { it.key.lowercase() }
    }
    var sortMenu by remember { mutableStateOf(false) }
    val artists = remember(filteredSongs) {
        filteredSongs.groupBy { it.artist.ifBlank { "On This Computer" } }
            .entries.sortedBy { it.key.lowercase() }
    }
    val albums = remember(filteredSongs) { filteredSongs.groupedByLocalAlbum() }
    DesktopPageScaffold(contentPadding) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = DesktopPageGutter),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DesktopSearchField(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    onSearch = {},
                    modifier = Modifier.weight(1f),
                    placeholder = DesktopStrings["d_search_your_music", "Search your music"],
                )
                Spacer(Modifier.width(10.dp))
                // Every order the phone offers that a file here can answer, picked from a list
                // rather than cycled through one press at a time.
                Box {
                    TextButton(onClick = { sortMenu = true }) {
                        Text(sort.label())
                        Icon(Icons.Rounded.ExpandMore, null, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                        DesktopLibrarySort.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.menuLabel()) },
                                trailingIcon = if (option == sort) {
                                    { Icon(BitChordIcons.Check, null, tint = DesktopAccent, modifier = Modifier.size(18.dp)) }
                                } else null,
                                onClick = {
                                    sort = option
                                    sortMenu = false
                                    persistence.saveString("${persistenceKey}_sort", option.name)
                                },
                            )
                        }
                    }
                }
                IconButton(onClick = {
                    view = if (view == DesktopLibraryView.LIST) DesktopLibraryView.GRID else DesktopLibraryView.LIST
                    persistence.saveString("${persistenceKey}_view", view.name)
                }) {
                    Icon(if (view == DesktopLibraryView.LIST) BitChordIcons.GridView else BitChordIcons.ListView, "Change view")
                }
            }
            scan?.let { DesktopLocalScanBar(it) }
            Spacer(Modifier.height(10.dp))
            TabRow(selectedTabIndex = selectedTab, containerColor = Color.Transparent) {
                listOf("Songs", "Artists", "Albums", "Folders").forEachIndexed { index, label ->
                    Tab(selected = selectedTab == index, onClick = { selectedTab = index; drillDown = null }, text = { Text(label) })
                }
            }
            Spacer(Modifier.height(8.dp))
            if (songs.isEmpty()) {
                DesktopEmptyPage(emptyIcon, emptyTitle, emptyDescription)
            } else if (drillDown != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { drillDown = null }) { Icon(Icons.Rounded.ArrowBack, DesktopStrings["back", "Back"]) }
                    Text(drillDown!!.first, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(6.dp))
                DesktopLibrarySongContent(drillDown!!.second, view, { onSongClick(drillDown!!.second, it) }, menu)
            } else when (selectedTab) {
                0 -> DesktopLibrarySongContent(filteredSongs, view, { onSongClick(filteredSongs, it) }, menu)
                1 -> DesktopLibraryGroupingContent(artists, view, onGroupClick = { drillDown = it })
                2 -> DesktopLibraryGroupingContent(albums, view, onGroupClick = { drillDown = it })
                // Each folder that holds music, opened to just its songs: the one place to pick a folder.
                else -> DesktopLibraryGroupingContent(folders, view, onGroupClick = { drillDown = it })
            }
        }
    }
}

/** What the Local Music page shows of the scan, and how it asks for another. */
internal class DesktopLocalScanUi(
    /** Files read out of files found while a scan runs; null when none is running. */
    val progress: Pair<Int, Int>?,
    val skipped: List<DesktopLocalMusic.Skipped>,
    /** True for a full scan, which reads every file's tags again. */
    val onRescan: (full: Boolean) -> Unit,
)

/** Rescan, Full scan, how far a scan has got, and the files it had to pass over. */
@Composable
private fun DesktopLocalScanBar(scan: DesktopLocalScanUi) {
    var showSkipped by remember { mutableStateOf(false) }
    Column(Modifier.padding(top = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val running = scan.progress != null
            TextButton(onClick = { scan.onRescan(false) }, enabled = !running) {
                Text(DesktopStrings["d_rescan", "Rescan"])
            }
            TextButton(onClick = { scan.onRescan(true) }, enabled = !running) {
                Text(DesktopStrings["d_full_scan", "Full scan"])
            }
            Spacer(Modifier.width(8.dp))
            val (read, total) = scan.progress ?: (0 to 0)
            when {
                running && total > 0 -> Text(
                    DesktopStrings["d_scanning_progress", "Scanning… %1\$d of %2\$d"].format(read, total),
                    style = MaterialTheme.typography.bodySmall,
                    color = DesktopSecondary,
                )
                running -> Text(
                    DesktopStrings["d_scanning", "Looking for music…"],
                    style = MaterialTheme.typography.bodySmall,
                    color = DesktopSecondary,
                )
                scan.skipped.isNotEmpty() -> TextButton(onClick = { showSkipped = !showSkipped }) {
                    Text(
                        DesktopStrings["d_scan_skipped", "%d passed over"].format(scan.skipped.size),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Icon(
                        if (showSkipped) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        null,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        if (showSkipped && scan.progress == null && scan.skipped.isNotEmpty()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 180.dp)
                    .brioVerticalScroll()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                scan.skipped.forEach { item ->
                    Text(
                        "${item.path} — ${item.reason}",
                        style = MaterialTheme.typography.bodySmall,
                        color = DesktopSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }
            }
        }
    }
}

private fun DesktopLibrarySort.label(): String = when (this) {
    DesktopLibrarySort.TITLE_ASC -> "A–Z"
    DesktopLibrarySort.TITLE_DESC -> "Z–A"
    DesktopLibrarySort.DATE_ADDED -> "Added"
    DesktopLibrarySort.DATE_MODIFIED -> "Modified"
    DesktopLibrarySort.TRACK_NUMBER -> "Track"
    DesktopLibrarySort.DATE_ADDED_OLDEST -> "Oldest"
    DesktopLibrarySort.ARTIST_ASC -> "Artist"
    DesktopLibrarySort.ALBUM_ASC -> "Album"
    DesktopLibrarySort.FILENAME_ASC -> "File name"
    DesktopLibrarySort.FOLDER_ASC -> "Folder"
}

/** The orders that make sense on a playlist or album: no file dates, names or folders. */
private val COLLECTION_SORTS = listOf(
    DesktopLibrarySort.TITLE_ASC, DesktopLibrarySort.TITLE_DESC, DesktopLibrarySort.ARTIST_ASC, DesktopLibrarySort.ALBUM_ASC,
)

/** The sort menu's longer wording. */
internal fun DesktopLibrarySort.menuLabel(): String = when (this) {
    DesktopLibrarySort.TITLE_ASC -> "Title (A–Z)"
    DesktopLibrarySort.TITLE_DESC -> "Title (Z–A)"
    DesktopLibrarySort.DATE_ADDED -> "Recently added"
    DesktopLibrarySort.DATE_ADDED_OLDEST -> "Oldest added"
    DesktopLibrarySort.DATE_MODIFIED -> "Recently modified"
    DesktopLibrarySort.ARTIST_ASC -> "Artist"
    DesktopLibrarySort.ALBUM_ASC -> "Album"
    DesktopLibrarySort.TRACK_NUMBER -> "Track number"
    DesktopLibrarySort.FILENAME_ASC -> "File name"
    DesktopLibrarySort.FOLDER_ASC -> "Folder"
}

@Composable
private fun DesktopLibrarySongContent(
    songs: List<Song>,
    view: DesktopLibraryView,
    onSongClick: (Song) -> Unit,
    menu: (@Composable (Song) -> Unit)? = null,
) {
    if (songs.isEmpty()) {
        DesktopEmptyPage(BitChordIcons.Search, "No matching music", "Try a different search.")
    } else if (view == DesktopLibraryView.GRID) {
        val pageScroll = rememberLazyGridState()
        LazyVerticalGrid(
            state = pageScroll,
            columns = GridCells.Adaptive(minSize = 150.dp),
            modifier = Modifier.fillMaxSize().brioScrollbar(pageScroll),
            contentPadding = pagePadding(bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            gridItems(songs, key = Song::videoId) { song ->
                Column(Modifier.fillMaxWidth().clickable { onSongClick(song) }) {
                    DesktopArtwork(song.thumbnailUrl, Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(12.dp)))
                    Spacer(Modifier.height(7.dp))
                    Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                    Text(song.artist, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    } else {
        val isCurrentRow = rememberPlayingRowMatcher(songs)
        val pageScroll = rememberLazyListState()
        LazyColumn(
            state = pageScroll,
            modifier = Modifier.fillMaxSize().brioScrollbar(pageScroll),
            contentPadding = pagePadding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(songs, key = Song::videoId) { song ->
                DesktopSongRow(
                    song,
                    isCurrent = isCurrentRow(song),
                    liked = false,
                    onClick = onSongClick,
                    onToggleLike = null,
                    downloaded = song.localPath != null,
                    menu = menu,
                )
            }
        }
    }
}

@Composable
private fun DesktopLibraryGroupingContent(
    groups: List<Map.Entry<String, List<Song>>>,
    view: DesktopLibraryView,
    onGroupClick: (Pair<String, List<Song>>) -> Unit,
) {
    if (groups.isEmpty()) {
        DesktopEmptyPage(BitChordIcons.Search, "Nothing here yet", "Music will be grouped as it is added.")
    } else if (view == DesktopLibraryView.GRID) {
        val pageScroll = rememberLazyGridState()
        LazyVerticalGrid(
            state = pageScroll,
            columns = GridCells.Adaptive(minSize = 150.dp),
            modifier = Modifier.fillMaxSize().brioScrollbar(pageScroll),
            contentPadding = pagePadding(bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            gridItems(groups, key = { it.key }) { group ->
                Column(Modifier.fillMaxWidth().clickable { onGroupClick(group.key to group.value) }) {
                    DesktopArtwork(group.value.firstOrNull()?.thumbnailUrl, Modifier.fillMaxWidth().height(150.dp).clip(CircleShape))
                    Spacer(Modifier.height(7.dp))
                    Text(group.key, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                    Text("${group.value.size} songs", color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    } else {
        val pageScroll = rememberLazyListState()
        LazyColumn(
            state = pageScroll,
            modifier = Modifier.fillMaxSize().brioScrollbar(pageScroll),
            contentPadding = pagePadding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(groups, key = { it.key }) { group ->
                Row(
                    Modifier.fillMaxWidth().clickable { onGroupClick(group.key to group.value) }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DesktopArtwork(group.value.firstOrNull()?.thumbnailUrl, Modifier.size(54.dp).clip(CircleShape), px = ROW_ART_PX)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(group.key, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                        Text("${group.value.size} songs", color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(BitChordIcons.Play, DesktopStrings["open", "Open"], tint = DesktopSecondary)
                }
            }
        }
    }
}

/**
 * Grouped by what the listener came to change: who they are and how it looks, then how it plays and
 * sounds, then what plays alongside, then files, then the rarely touched. Desktop-only groups sit
 * next to their closest neighbour.
 */
internal enum class DesktopSettingsSection {
    ACCOUNT,
    APPEARANCE,
    LANGUAGE,
    PLAYBACK,
    DESKTOP_PLAYBACK,
    AUDIO_QUALITY,
    AUDIO_OUTPUT,
    PURE_MODE,
    SOUND,
    LOUDNESS,
    PROFILES,
    /** Shown as Advanced audio settings: the buffer and DSD's rate beside the precision. */
    OUTPUT_PRECISION,
    LYRICS,
    LISTEN_TOGETHER,
    DOWNLOADS,
    LOCAL_MUSIC,
    STORAGE,
    SOURCES,
    MISCELLANEOUS,
    ADVANCED,
}

/**
 * Settings as a page of inset groups, the way Android presents it, held to the width the old card
 * had so the rows do not stretch across a wide window. Its query and scroll belong to the caller,
 * so they are where they were when back returns from one of the pages it opens.
 */
@Composable
internal fun DesktopSettingsScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    listState: LazyListState,
    autoplay: Boolean,
    onAutoplayChange: (Boolean) -> Unit,
    automix: Boolean,
    onAutomixChange: (Boolean) -> Unit,
    automixOnSkip: Boolean,
    onAutomixOnSkipChange: (Boolean) -> Unit,
    automixPerformance: AutomixPerformanceMode,
    onAutomixPerformanceChange: (AutomixPerformanceMode) -> Unit,
    /** Apple-style Automix phrase length in bars: 0 = adaptive, 8 or 16 = fixed. */
    automixPhraseBars: Int,
    onAutomixPhraseBarsChange: (Int) -> Unit,
    shuffle: Boolean,
    onShuffleChange: (Boolean) -> Unit,
    repeatMode: DesktopRepeatMode,
    onRepeatModeChange: (DesktopRepeatMode) -> Unit,
    playbackSpeed: Float,
    onPlaybackSpeedChange: (Float) -> Unit,
    crossfadeSeconds: Int,
    onCrossfadeSecondsChange: (Int) -> Unit,
    animatedCanvas: Boolean,
    onAnimatedCanvasChange: (Boolean) -> Unit,
    spotifyCanvasReady: Boolean,
    onOpenSpotifyCanvasSetup: () -> Unit,
    dontRepeatSuggestions: Boolean,
    onDontRepeatSuggestionsChange: (Boolean) -> Unit,
    filterNonMusicAudio: Boolean,
    onFilterNonMusicAudioChange: (Boolean) -> Unit,
    onChooseLocalMusicFolder: (onChosen: () -> Unit) -> Unit,
    onLocalMusicFolderChanged: () -> Unit,
    syncedLyrics: Boolean,
    onSyncedLyricsChange: (Boolean) -> Unit,
    lyricsBlur: Boolean,
    onLyricsBlurChange: (Boolean) -> Unit,
    /** The sources that will actually be asked, in the order they are asked. */
    enabledLyricsSources: List<String>,
    onOpenLyricsSources: () -> Unit,
    onOpenTranslationLanguage: () -> Unit,
    onOpenEqualizer: () -> Unit,
    /** Opens the output-device picker. */
    onOpenAudioOutput: () -> Unit,
    /** Opens the listening-together party. */
    onOpenListenTogether: () -> Unit,
    showNerdStats: Boolean,
    onShowNerdStatsChange: (Boolean) -> Unit,
    fullBleedArtwork: Boolean,
    onFullBleedArtworkChange: (Boolean) -> Unit,
    legacyMeshGradient: Boolean,
    onLegacyMeshGradientChange: (Boolean) -> Unit,
    trayIconEnabled: Boolean,
    onTrayIconChange: (Boolean) -> Unit,
    spatialAudio: Boolean,
    onSpatialAudioChange: (Boolean) -> Unit,
    dolbyAtmos: Boolean,
    onDolbyAtmosChange: (Boolean) -> Unit,
    skipSilence: Boolean,
    onSkipSilenceChange: (Boolean) -> Unit,
    outputPrecision: String,
    onOutputPrecisionChange: (String) -> Unit,
    outputSummary: String,
    downloadQuality: String,
    onDownloadQualityChange: (String) -> Unit,
    audioQuality: DesktopAudioQuality,
    onAudioQualityChange: (DesktopAudioQuality) -> Unit,
    sleepTimerMinutes: Int?,
    sleepAfterTrack: Boolean,
    sleepRemainingMs: Long?,
    onSleepTimerCycle: () -> Unit,
    sourceConfigs: List<DesktopSourceConfig>,
    sourceStatus: Map<String, String>,
    onSourceEnabledChange: (DesktopSourceConfig, Boolean) -> Unit,
    onSaveSource: (DesktopSourceConfig) -> Unit,
    onRemoveSource: (DesktopSourceConfig) -> Unit,
    onMoveSource: (DesktopSourceConfig, Int) -> Unit,
    onTestSource: (DesktopSourceConfig) -> Unit,
    onOpenIntegrations: () -> Unit,
    onOpenLicenses: () -> Unit,
    onOpenStudio: () -> Unit,
    workspaces: Workspaces,
    files: RefinedFilesState,
    onManageFolders: () -> Unit,
    localSongs: () -> List<Song> = { emptyList() },
) {
    var editingSource by remember { mutableStateOf<DesktopSourceConfig?>(null) }
    val sourceProbeKey = sourceConfigs
        .filter { it.kind.needsServer && it.isComplete }
        .joinToString { "${it.id}@${it.baseUrl}" }
    LaunchedEffect(sourceProbeKey) {
        sourceConfigs
            .filter { it.kind.needsServer && it.isComplete }
            .forEach(onTestSource)
    }
    val refined = refinedLook()
    val searching = query.isNotBlank()
    val shown = SettingsPlace.tab.takeIf { refined && !searching }
    DesktopSettingsPageFrame(if (refined) 1040.dp else DesktopSettingsPageWidth) {
            Column(Modifier.fillMaxSize()) {
                val settingsQuery = query
                Row(
                    Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        DesktopStrings["settings", "Settings"],
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (refined) BrioSearchField(settingsQuery, onQueryChange, DesktopStrings["settings_search_hint", "Search settings"], Modifier.padding(start = 24.dp).width(280.dp))
                    else DesktopSearchField(
                        query = settingsQuery,
                        onQueryChange = onQueryChange,
                        onSearch = {},
                        placeholder = DesktopStrings["settings_search_hint", "Search settings"],
                        modifier = Modifier.padding(start = 24.dp).width(280.dp),
                    )
                }
                CompositionLocalProvider(LocalSettingsQuery provides settingsQuery.trim(), LocalSettingsHeading provides shown?.label.orEmpty()) {
                val scope = rememberCoroutineScope()
                SettingsBody(refined, searching, { tab ->
                    onQueryChange("")
                    scope.launch { listState.scrollToItem(0) }
                    SettingsPlace.tab = tab
                }, Modifier.weight(1f)) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().brioScrollbar(listState),
                    state = listState,
                    contentPadding = pagePadding(top = if (refined) 0.dp else 12.dp, bottom = 28.dp),
                ) {
            (shown?.sections?.asList() ?: DesktopSettingsSection.entries).forEach { section ->
            if (section == DesktopSettingsSection.PLAYBACK) item {
                    SettingsGroup(DesktopStrings["playback", "Playback"], Icons.Rounded.PlayCircle) {
                    if (!automix) {
                        if (settingsRowVisible(DesktopStrings["crossfade", "Crossfade"])) {
                        Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                            Text(DesktopStrings["crossfade", "Crossfade"], style = MaterialTheme.typography.bodyLarge)
                            Text(
                                if (crossfadeSeconds == 0) "Off" else "${crossfadeSeconds}s",
                                color = DesktopSecondary,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            DesktopBareSlider(
                                value = crossfadeSeconds.toFloat(),
                                onValueChange = { onCrossfadeSecondsChange(it.toInt()) },
                                valueRange = 0f..12f,
                                steps = 11,
                            )
                        }
                        }
                    }
                    SettingsToggle(
                        DesktopStrings["automix", "Automix [BETA]"],
                        if (automix) {
                            "Calculates timing and blends transitions from the tracks"
                        } else {
                            "Automatically calculates transition timing without a slider"
                        },
                        automix,
                        onAutomixChange,
                    )
                    SettingsToggle(
                        DesktopStrings["automix_on_skip", "Automix on skip"],
                        DesktopStrings[
                            "automix_on_skip_subtitle",
                            "When you skip ahead, mix into the next song over ~15s instead of cutting",
                        ],
                        automixOnSkip,
                        onAutomixOnSkipChange,
                    )
                    if (automix) {
                        val phraseTitle = DesktopStrings["automix_phrase_length", "Automix phrase length"]
                        val phraseSubtitle =
                            DesktopStrings["automix_phrase_length_subtitle", "Blend over a fixed number of bars, beat-aligned"]
                        if (settingsRowVisible(phraseTitle, phraseSubtitle)) {
                            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                                Text(phraseTitle, fontWeight = FontWeight.Medium)
                                Text(
                                    phraseSubtitle,
                                    color = DesktopSecondary,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Spacer(Modifier.height(10.dp))
                                SettingsChoice(listOf(0, 8, 16), automixPhraseBars, { onAutomixPhraseBarsChange(it) }) { bars -> phraseBarsLabel(bars) }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    phraseBarsDetail(automixPhraseBars),
                                    color = DesktopSecondary,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                    if (settingsRowVisible(DesktopStrings["automix_performance", "Automix performance"], DesktopStrings["automix_performance_subtitle", "Sets how much CPU background analysis may use"])) {
                        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                            Text(DesktopStrings["automix_performance", "Automix performance"], fontWeight = FontWeight.Medium)
                            Text(
                                DesktopStrings["automix_performance_subtitle", "Sets how much CPU background analysis may use"],
                                color = DesktopSecondary,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Spacer(Modifier.height(10.dp))
                            SettingsChoice(AutomixPerformanceMode.entries, automixPerformance, { onAutomixPerformanceChange(it) }) { mode -> mode.label() }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                automixPerformance.detail(),
                                color = DesktopSecondary,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    SettingsToggle(
                        DesktopStrings["skip_silence", "Skip silence"],
                        DesktopStrings["d_shorten_long_gaps_rather_than_playing_them_out", "Shorten long gaps rather than playing them out"],
                        skipSilence,
                        onSkipSilenceChange,
                    )

                    SettingsToggle(
                        DesktopStrings["dolby_atmos", "Dolby Atmos"],
                        if (DesktopCodecs.supportsDolbyAtmos) {
                            "Prefer an add-on's immersive mix and decode E-AC-3 with FFmpeg"
                        } else {
                            DesktopStrings["dolby_atmos_unavailable", "This device can't play Atmos, so these songs play in their usual version"]
                        },
                        dolbyAtmos && DesktopCodecs.supportsDolbyAtmos,
                        { if (DesktopCodecs.supportsDolbyAtmos) onDolbyAtmosChange(it) },
                    )
                }
            }
            if (section == DesktopSettingsSection.DESKTOP_PLAYBACK) item {
                SettingsGroup(DesktopStrings["d_desktop_playback", "Desktop playback"], Icons.Rounded.DesktopWindows) {
                    SettingsToggle(
                        DesktopStrings["autoplay", "Autoplay"],
                        DesktopStrings["d_keep_the_music_going_with_similar_songs", "Keep the music going with similar songs"],
                        autoplay,
                        onAutoplayChange,
                    )
                    SettingsToggle(
                        DesktopStrings["shuffle", "Shuffle"],
                        DesktopStrings["d_mix_the_order_of_the_current_queue", "Mix the order of the current queue"],
                        shuffle,
                        onShuffleChange,
                    )
                    PowerSettings()
                    SettingsRow(
                        BitChordIcons.Repeat,
                        DesktopStrings["d_repeat", "Repeat"],
                        "${repeatMode.label()} · Tap to change",
                    ) { onRepeatModeChange(repeatMode.next()) }
                    SettingsRow(
                        Icons.Rounded.Tune,
                        DesktopStrings["d_playback_speed", "Playback speed"],
                        "${"%.2f".format(playbackSpeed)}×",
                    ) {
                        val next = when {
                            playbackSpeed < 0.76f -> 1.0f
                            playbackSpeed < 1.01f -> 1.25f
                            playbackSpeed < 1.26f -> 1.5f
                            playbackSpeed < 1.51f -> 2.0f
                            else -> 0.5f
                        }
                        onPlaybackSpeedChange(next)
                    }
                    SettingsRow(
                        Icons.Rounded.Bedtime,
                        "Sleep timer",
                        when {
                            sleepRemainingMs != null -> "${formatSleepTimer(sleepRemainingMs)} until playback pauses"
                            sleepAfterTrack -> "Pausing when this song ends"
                            else -> "Pause playback after a while"
                        },
                    ) { onSleepTimerCycle() }
                }
            }
            if (section == DesktopSettingsSection.LYRICS) item {
                SettingsGroup(DesktopStrings["open_lyrics", "Lyrics"], Icons.Rounded.Lyrics) {
                    SettingsToggle(
                        DesktopStrings["synced_lyrics", "Synced lyrics"],
                        DesktopStrings["synced_lyrics_subtitle", "Lights up the words on the player as they're sung"],
                        syncedLyrics,
                        onSyncedLyricsChange,
                    )
                    // Nothing to choose between while the feature is off, and the sources are
                    // third-party services reached on the listener's connection.
                    if (syncedLyrics) {
                        SettingsToggle(
                            DesktopStrings["d_blur_unfocused_lyrics", "Blur unfocused lyrics"],
                            DesktopStrings["d_keeps_the_spotlight_on_the_current_line", "Keeps the spotlight on the current line"],
                            lyricsBlur,
                            onLyricsBlurChange,
                        )
                        SettingsNavigationRow(
                            title = DesktopStrings["lyrics_sources", "Lyrics sources"],
                            subtitle = enabledLyricsSources
                                .joinToString(", ")
                                .ifEmpty { "None. Lyrics will not be fetched." },
                            onClick = onOpenLyricsSources,
                        )
                        val translationLanguage by DesktopTranslationSetting.language.collectAsState()
                        SettingsNavigationRow(
                            title = DesktopStrings["translation_language", "Translation language"],
                            subtitle = DesktopTranslationSetting.describe(translationLanguage),
                            onClick = onOpenTranslationLanguage,
                        )
                        val translationOnTop by DesktopTranslationSetting.onTop.collectAsState()
                        SettingsToggle(
                            DesktopStrings["d_translation_on_top", "Translation on top"],
                            DesktopStrings["d_translation_on_top_subtitle", "Shows translated lyrics large, with the original lyrics smaller underneath"],
                            translationOnTop,
                            DesktopTranslationSetting::setOnTop,
                        )
                    }
                }
            }
            if (section == DesktopSettingsSection.LANGUAGE) item {
                SettingsGroup(DesktopStrings["language", "Language"], Icons.Rounded.Language) {
                    var languageMenuOpen by remember { mutableStateOf(false) }
                    val chosen by DesktopStrings.language.collectAsState()
                    Box {
                        SettingsRow(
                            Icons.Rounded.Language,
                            DesktopStrings["app_language", "App language"],
                            DesktopStrings.languageLabel(),
                        ) { languageMenuOpen = true }
                        if (refined) BrioMenu(
                            languageMenuOpen, { languageMenuOpen = false },
                            brioChoices(DesktopStrings.available, DesktopStrings.available.firstOrNull { it.tag == chosen }, { it.label }) { DesktopStrings.setLanguage(it.tag) },
                        ) else DropdownMenu(languageMenuOpen, onDismissRequest = { languageMenuOpen = false }) {
                            DesktopStrings.available.forEach { language ->
                                DropdownMenuItem(
                                    text = { Text(language.label) },
                                    trailingIcon = if (language.tag == chosen) {
                                        { Icon(BitChordIcons.Check, contentDescription = null) }
                                    } else {
                                        null
                                    },
                                    onClick = {
                                        DesktopStrings.setLanguage(language.tag)
                                        languageMenuOpen = false
                                    },
                                )
                            }
                        }
                    }
                }
            }
            if (section == DesktopSettingsSection.STORAGE) item {
                SettingsGroup(DesktopStrings["storage", "Storage"], Icons.Rounded.Storage) {
                    var limitMb by remember { mutableStateOf(DesktopMediaCache.limitMb()) }
                    var cleared by remember { mutableStateOf<String?>(null) }
                    if (settingsRowVisible(DesktopStrings["song_cache_limit", "Song cache limit"])) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                        Text(DesktopStrings["song_cache_limit", "Song cache limit"], style = MaterialTheme.typography.bodyLarge)
                        Text(
                            if (limitMb > DesktopMediaCache.WARNING_MB) {
                                "Keeps up to ${formatCacheSize(limitMb)} of downloaded audio on disk. " +
                                    "This can take a noticeable share of your free space."
                            } else {
                                "Keeps downloaded audio on disk for instant seeking and replays"
                            },
                            color = DesktopSecondary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        DesktopBareSlider(
                            value = limitMb.toFloat(),
                            onValueChange = { limitMb = it.roundToInt() },
                            onValueChangeFinished = { DesktopMediaCache.setLimitMb(limitMb) },
                            valueRange = DesktopMediaCache.MIN_LIMIT_MB.toFloat()..
                                DesktopMediaCache.MAX_LIMIT_MB.toFloat(),
                            steps = 18,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(formatCacheSize(limitMb), color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    }
                    SettingsRow(
                        Icons.Rounded.DeleteSweep,
                        "Clear song cache",
                        cleared ?: "Frees space used by downloaded audio",
                    ) {
                        DesktopMediaCache.clear()
                        cleared = "Song cache cleared"
                    }
                    var imagesCleared by remember { mutableStateOf(false) }
                    SettingsRow(
                        Icons.Rounded.DeleteSweep,
                        "Clear image cache",
                        if (imagesCleared) "Image cache cleared" else "Frees space used by album artwork",
                    ) {
                        DesktopArtworkCache.clear()
                        StudioImages.clear()
                        imagesCleared = true
                    }
                }
            }
            if (section == DesktopSettingsSection.LOCAL_MUSIC) item {
                SettingsGroup(DesktopStrings["local_music", "Local Music"], Icons.Rounded.LibraryMusic) {
                    var folderLabel by remember { mutableStateOf(DesktopLocalMusic.folderLabel()) }
                    if (refined) {
                        val folders = remember { DesktopLocalMusic.folders() }
                        SettingsNavigationRow(
                            DesktopStrings["d_music_folders", "Music folders"],
                            if (folders.isEmpty()) DesktopStrings["d_usual_folders", "The usual music folders on this PC"] else folders.joinToString(" · "),
                            onManageFolders,
                        )
                    } else SettingsRow(
                        Icons.Rounded.Folder,
                        "Local music folder",
                        folderLabel,
                    ) {
                        onChooseLocalMusicFolder { folderLabel = DesktopLocalMusic.folderLabel() }
                    }
                    if (!refined && DesktopLocalMusic.folder() != null) {
                        SettingsRow(
                            BitChordIcons.Library,
                            DesktopStrings["use_all_audio_folders", "Use all audio folders"],
                            DesktopStrings["use_all_audio_folders_subtitle", "Remove the folder limit and scan music across the device"],
                        ) {
                            DesktopLocalMusic.setFolder(null)
                            folderLabel = DesktopLocalMusic.folderLabel()
                            onLocalMusicFolderChanged()
                        }
                    }
                    SettingsToggle(
                        DesktopStrings["filter_non_music_audio", "Filter non-music audio"],
                        DesktopStrings[
                            "filter_non_music_audio_subtitle",
                            "Hides clips under 30 seconds, WAV files, voice notes, recordings and system sounds",
                        ],
                        filterNonMusicAudio,
                        onFilterNonMusicAudioChange,
                    )
                }
            }
            if (section == DesktopSettingsSection.APPEARANCE) item {
                SettingsGroup(DesktopStrings["appearance", "Appearance"], Icons.Rounded.Palette) {
                    val look by DesktopAppearanceSettings.look.collectAsState()
                    SettingsNavigationRow("BRIO Studio", "Now on: ${look.label}. Seven looks for the whole app, each with its own settings", onOpenStudio)
                    WorkspaceStartSetting(workspaces)
                    PerformanceProfileSetting()
                    val reduceDynamicBlur by DesktopAppearanceSettings.reduceDynamicBlur.collectAsState()
                    SettingsToggle(
                        DesktopStrings["reduce_dynamic_blur", "Reduce dynamic blur"],
                        DesktopStrings["reduce_dynamic_blur_subtitle", "Swaps frosted glass for solid fills across the app"],
                        reduceDynamicBlur,
                        DesktopAppearanceSettings::setReduceDynamicBlur,
                    )
                    val liquidGlass by DesktopAppearanceSettings.liquidGlass.collectAsState()
                    if (look.studio) SettingsToggle(
                        "Floating player bar",
                        "The player bar floats over the page instead of sitting under it",
                        liquidGlass,
                        DesktopAppearanceSettings::setLiquidGlass,
                    ) else SettingsToggle(
                        DesktopStrings["d_liquid_glass", "Liquid glass"],
                        DesktopStrings[
                            "d_liquid_glass_subtitle",
                            "The player bar floats over the page as frosted glass tinted by the cover, and panels are frosted",
                        ],
                        liquidGlass,
                        DesktopAppearanceSettings::setLiquidGlass,
                    )
                    // A Studio look has its own glass and grain, on its page.
                    if (liquidGlass && !look.studio) {
                        val glassBlur by DesktopAppearanceSettings.glassBlur.collectAsState()
                        val glassTint by DesktopAppearanceSettings.glassTint.collectAsState()
                        val glassShine by DesktopAppearanceSettings.glassShine.collectAsState()
                        val glassCorners by DesktopAppearanceSettings.glassCorners.collectAsState()
                        SettingsSlider("Glass blur", "How softly the page shows through", glassBlur, "${(glassBlur * 100).roundToInt()}%") {
                            DesktopAppearanceSettings.previewGlass(blur = it)
                        }
                        SettingsSlider("Cover color", "How much of the album's color the glass takes", glassTint, "${(glassTint * 100).roundToInt()}%") {
                            DesktopAppearanceSettings.previewGlass(tint = it)
                        }
                        SettingsSlider("Edge glow", "The light along the glass's edge and top", glassShine, "${(glassShine * 100).roundToInt()}%") {
                            DesktopAppearanceSettings.previewGlass(shine = it)
                        }
                        SettingsSlider(
                            "Corner roundness",
                            "How round the floating player bar is",
                            glassCorners,
                            "${glassCorners.roundToInt()} dp",
                            range = 6f..42f,
                        ) { DesktopAppearanceSettings.previewGlass(corners = it) }
                        if (settingsRowVisible("Reset glass", "Back to Brio's defaults")) {
                            TextButton(onClick = DesktopAppearanceSettings::resetGlass) { Text("Reset glass to default") }
                        }
                    }
                    SettingsPart(DesktopStrings["d_part_layout", "Layout"], searching)
                    val grainTexture by DesktopAppearanceSettings.grain.collectAsState()
                    if (!look.studio) SettingsToggle(
                        DesktopStrings["d_grain_texture", "Grain texture"],
                        DesktopStrings["d_grain_texture_subtitle", "A fine, sandy grain over the page background"],
                        grainTexture,
                        DesktopAppearanceSettings::setGrain,
                    )
                    val panelLayout by DesktopAppearanceSettings.panels.collectAsState()
                    SettingsToggle(
                        DesktopStrings["d_panel_layout", "Panel layout"],
                        DesktopStrings["d_panel_layout_subtitle", "The sidebar and the page as separate rounded panels, as in Spotify"],
                        panelLayout,
                        DesktopAppearanceSettings::setPanels,
                    )
                    SettingsPart(DesktopStrings["d_part_motion", "Motion"], searching)
                    val hoverEffects by DesktopAppearanceSettings.hoverEffects.collectAsState()
                    SettingsToggle(
                        DesktopStrings["d_hover_effects", "Hover effects"],
                        DesktopStrings["d_hover_effects_subtitle", "Player buttons grow a little under the mouse"],
                        hoverEffects,
                        DesktopAppearanceSettings::setHoverEffects,
                    )
                    val animations by DesktopAppearanceSettings.animations.collectAsState()
                    SettingsToggle(
                        DesktopStrings["d_animations", "Animations"],
                        DesktopStrings[
                            "d_animations_subtitle",
                            "Popups, pages and buttons move. Off, they fade or switch at once, as with Windows' animation effects off",
                        ],
                        animations,
                        DesktopAppearanceSettings::setAnimations,
                    )
                    QualityIndicatorSettings()
                    if (DesktopPlatform.drawsOwnWindowFrame || DesktopWindowBackdrop.available) SettingsPart(DesktopStrings["d_part_window", "Window"], searching)
                    // Window furniture belongs beside the visual settings it changes, rather than
                    // interrupting playback controls. These rows remain Windows-only.
                    if (DesktopPlatform.drawsOwnWindowFrame) {
                        val titleBar by DesktopTitleBarSetting.enabled.collectAsState()
                        SettingsToggle(
                            DesktopStrings["d_title_bar", "Title bar"],
                            DesktopStrings[
                                "d_a_slim_bar_above_the_toolbar",
                                "A slim bar above the toolbar with the window's own buttons. " +
                                    "Off, the window has no title bar at all.",
                            ],
                            titleBar,
                            DesktopTitleBarSetting::set,
                        )
                    }
                    if (DesktopWindowBackdrop.available && !look.studio) {
                        val backdropChoice by DesktopWindowBackdrop.selected.collectAsState()
                        val backdropActive by DesktopWindowBackdrop.active.collectAsState()
                        val materialTitle = DesktopStrings["d_window_material", "Window material"]
                        val materialSubtitle = DesktopStrings[
                            "d_window_material_subtitle",
                            "Sets the material for the sidebar and top bar",
                        ]
                        if (settingsRowVisible(materialTitle, materialSubtitle)) {
                            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                                Text(materialTitle, fontWeight = FontWeight.Medium)
                                Text(materialSubtitle, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.height(10.dp))
                                SettingsChoice(DesktopBackdrop.entries, backdropChoice, { DesktopWindowBackdrop.set(it) }) { option -> option.label }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    when {
                                        backdropChoice != DesktopBackdrop.OFF && backdropActive == DesktopBackdrop.OFF ->
                                            if (DesktopPlatform.isMac) "Native vibrancy could not be attached"
                                            else "Needs Windows 11 version 22H2 or later"
                                        backdropChoice == DesktopBackdrop.MICA ->
                                            if (DesktopPlatform.isMac) "A subtle blur of your desktop wallpaper"
                                            else "A soft tint taken from your wallpaper"
                                        backdropChoice == DesktopBackdrop.ACRYLIC ->
                                            "A frosted blur of whatever is behind the window"
                                        else -> "Solid, as the rest of the app"
                                    },
                                    color = DesktopSecondary,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                        val appBackground by DesktopWindowBackdrop.appBackground.collectAsState()
                        SettingsToggle(
                            DesktopStrings["d_app_background", "App background"],
                            DesktopStrings[
                                "d_app_background_subtitle",
                                "Use the window material instead of a solid gray background",
                            ],
                            appBackground,
                            DesktopWindowBackdrop::setAppBackground,
                        )
                        val ambientBackdrop by DesktopAppearanceSettings.ambientBackdrop.collectAsState()
                        SettingsToggle(
                            DesktopStrings["d_ambient_backdrop", "Ambient artwork glow"],
                            DesktopStrings[
                                "d_ambient_backdrop_subtitle",
                                "Diffuse current song artwork colors under the window glass",
                            ],
                            ambientBackdrop,
                            DesktopAppearanceSettings::setAmbientBackdrop,
                        )
                    }
                    SettingsPart(DesktopStrings["d_part_player", "Full player"], searching)
                    SettingsToggle(
                        DesktopStrings["full_screen_cover_art", "Full-screen cover art"],
                        DesktopStrings["full_screen_cover_art_subtitle", "Runs the cover to the edges of the player instead of a square sleeve"],
                        fullBleedArtwork,
                        onFullBleedArtworkChange,
                    )
                    SettingsNavigationRow(
                        title = DesktopStrings["d_player_style", "Player style"],
                        subtitle = DesktopNowPlayingStyle.style.collectAsState().value.label +
                            " · " + DesktopNowPlayingStyle.lyricsEffect.collectAsState().value.effectLabel(),
                        onClick = { DesktopNowPlayingStyle.pickerOpen.value = true },
                    )
                    SettingsToggle(
                        DesktopStrings["legacy_mesh_gradient", "Legacy mesh gradient"],
                        DesktopStrings["d_use_the_older_blob_backdrop_behind_the_player", "Use the older blob backdrop behind the player"],
                        legacyMeshGradient,
                        onLegacyMeshGradientChange,
                    )
                    SettingsToggle(
                        DesktopStrings["d_animated_canvas", "Animated canvas"],
                        DesktopStrings["d_show_motion_artwork_when_it_is_available", "Show motion artwork when it is available"],
                        animatedCanvas,
                        onAnimatedCanvasChange,
                    )
                    if (animatedCanvas) {
                        SettingsNavigationRow(
                            title = DesktopStrings["spotify_canvas_setup", "Spotify Canvas setup"],
                            subtitle = if (spotifyCanvasReady) {
                                "Connected"
                            } else {
                                "To use Spotify Canvas, provide your Spotify sp_dc cookie."
                            },
                            onClick = onOpenSpotifyCanvasSetup,
                        )
                    }
                }
            }
            if (section == DesktopSettingsSection.MISCELLANEOUS) item {
                SettingsGroup(DesktopStrings["miscellaneous", "Miscellaneous"], Icons.Rounded.Tune) {
                    SettingsToggle(
                        DesktopStrings["d_dont_repeat_songs_in_current_session", "Don\u2019t repeat songs in current session"],
                        DesktopStrings["d_autoplay_wont_suggest_a_song_already_played_or_suggested", "AutoPlay won\u2019t suggest a song already played or suggested this session"],
                        dontRepeatSuggestions,
                        onDontRepeatSuggestionsChange,
                    )
                    SettingsToggle(
                        DesktopStrings["d_tray_icon", "Tray icon"],
                        DesktopStrings[
                            "d_show_bitchord_in_the_system_tray_with_playback_controls",
                            "Show BitChord in the system tray, with playback controls",
                        ],
                        trayIconEnabled,
                        onTrayIconChange,
                    )
                    DesktopMiniPlayerSettings()
                    DesktopCloseActionSetting()
                    val hideVolumeBar by DesktopAppearanceSettings.hideVolumeBar.collectAsState()
                    SettingsToggle(
                        DesktopStrings["hide_volume_bar", "Hide volume bar"],
                        DesktopStrings["hide_volume_bar_subtitle", "Removes the volume slider from the main player"],
                        hideVolumeBar,
                        DesktopAppearanceSettings::setHideVolumeBar,
                    )
                }
            }
            if (section == DesktopSettingsSection.AUDIO_QUALITY) item {
                SettingsGroup(DesktopStrings["audio_quality", "Audio quality"], Icons.Rounded.HighQuality) {
                    if (settingsRowVisible(DesktopStrings["audio_quality", "Audio quality"])) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                        SettingsChoice(DesktopAudioQuality.entries, audioQuality, { onAudioQualityChange(it) }) { rung -> rung.label }
                        Spacer(Modifier.height(8.dp))
                        // A rung is not a bitrate: it decides which kinds of source are allowed to
                        // answer, so say which.
                        Text(
                            audioQuality.detail,
                            color = DesktopSecondary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        PlaybackDiagnosticsExport()
                    }
                    }
                    QualityUpgradeSettings()
                }
            }
            if (section == DesktopSettingsSection.LISTEN_TOGETHER) item {
                SettingsGroup(DesktopStrings["listen_together", "Listen together"], Icons.Rounded.Groups) {
                    SettingsNavigationRow(
                        DesktopStrings["listen_together", "Listen together"],
                        DesktopStrings["listen_together_create_subtitle", "Start a party and share the code."],
                    ) { onOpenListenTogether() }
                }
            }
            if (section == DesktopSettingsSection.AUDIO_OUTPUT) item {
                SettingsGroup(DesktopStrings["audio_output", "Audio output"], Icons.Rounded.Speaker) {
                    SettingsNavigationRow(
                        DesktopStrings["pipeline_output_device", "Output device"],
                        DesktopAudioDevices.label(),
                    ) { onOpenAudioOutput() }
                    DesktopAudioPages.open?.let { open ->
                        SettingsNavigationRow("Device information", "What the device reports, and what is really in use") { open(DesktopSettingsPage.DEVICE_INFO) }
                        SettingsNavigationRow("Audio analysis", "Live spectrum and levels, and the waveform and loudness of the song") { open(DesktopSettingsPage.ANALYSIS) }
                    }
                }
            }
            if (section == DesktopSettingsSection.PURE_MODE) item {
                SettingsGroup("Pure Mode", Icons.Rounded.Verified) { PureModeSettings() }
            }
            if (section == DesktopSettingsSection.SOUND) item {
                SettingsGroup("Equalizer and DSP", Icons.Rounded.Equalizer) {
                    val eqOn by DesktopEqualizerSettings.enabled.collectAsState()
                    SettingsNavigationRow(
                        title = DesktopStrings["equalizer", "Equalizer"],
                        subtitle = if (eqOn) "Tone, seven bands, parametric filters and balance" else DesktopStrings["d_off", "Off"],
                        onClick = onOpenEqualizer,
                    )
                    DspSettings()
                    SettingsToggle(
                        DesktopStrings["spatial_audio", "Spatial audio"],
                        DesktopStrings["spatial_audio_subtitle", "Widens stereo tracks for a more immersive feel"],
                        spatialAudio,
                        onSpatialAudioChange,
                    )
                }
            }
            if (section == DesktopSettingsSection.LOUDNESS) item {
                SettingsGroup("ReplayGain and loudness", Icons.Rounded.GraphicEq) { DesktopVolumeLevelingSettings(localSongs) }
            }
            if (section == DesktopSettingsSection.PROFILES) item {
                SettingsGroup("Listening profiles", Icons.Rounded.Headphones) { ListeningProfileSettings() }
            }
            if (section == DesktopSettingsSection.OUTPUT_PRECISION) item {
                SettingsGroup("Advanced audio settings", Icons.Rounded.Tune) {
                    OutputBufferSetting()
                    DsdRateSetting()
                    if (settingsRowVisible(DesktopStrings["d_output_precision", "Output precision"])) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                        Text(DesktopStrings["d_output_precision", "Output precision"], Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.bodyLarge)
                        SettingsChoice(listOf("PCM_16" to "16-bit PCM", "FLOAT_32" to "32-bit float"), outputPrecision, onOutputPrecisionChange)
                        Spacer(Modifier.height(8.dp))
                        // What was asked for and what the device agreed to are not the same
                        // question, and a setting that silently did not take is worse than one that
                        // says so.
                        Text(
                            "Playing at $outputSummary",
                            color = DesktopSecondary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    }
                }
            }
            if (section == DesktopSettingsSection.DOWNLOADS) item {
                SettingsGroup(DesktopStrings["download_channel_name", "Downloads"], Icons.Rounded.Download) {
                    if (settingsRowVisible(DesktopStrings["download_channel_name", "Downloads"])) {
                    if (refined) Text(DesktopStrings["d_download_quality", "Download quality"], Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodyLarge)
                    SettingsChoice(
                        listOf("STANDARD" to "Standard", "HIGH" to "High", "LOSSLESS" to "Lossless"),
                        downloadQuality,
                        onDownloadQualityChange,
                        Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    )
                    }
                }
            }
            if (section == DesktopSettingsSection.DOWNLOADS && refined) item {
                val title = DesktopStrings["d_download_location", "Download location"]
                SettingsGroup(title) { if (settingsRowVisible(title)) DownloadLocation(files) }
            }
            if (section == DesktopSettingsSection.DOWNLOADS) item { files.work?.let { DownloadFolderSettings(it, files.downloadFolder) } }
            if (section == DesktopSettingsSection.DOWNLOADS) item { MetadataSettingsGroup() }
            if (section == DesktopSettingsSection.SOURCES) item {
                SettingsGroup(DesktopStrings["sources_order_header", "Sources · tried in this order"], Icons.Rounded.Hub) {
                    val sourcesHeading = DesktopStrings["sources_order_header", "Sources · tried in this order"]
                    val userAddedIds = sourceConfigs.inSourceOrder()
                        .filter(DesktopSourceConfig::isUserAdded)
                        .map(DesktopSourceConfig::id)
                    sourceConfigs.inSourceOrder().forEachIndexed { index, config ->
                        if (!settingsRowVisible(sourcesHeading, config.displayName)) return@forEachIndexed
                        DesktopSourceSettingsRow(
                            position = index + 1,
                            config = config,
                            status = sourceStatus[config.id],
                            skippedByQuality = config.enabled && !audioQuality.permits(config.kind),
                            onEdit = if (config.kind.needsServer) {
                                { editingSource = config }
                            } else {
                                null
                            },
                            onToggle = if (config.kind == DesktopSourceKind.YOUTUBE) {
                                null
                            } else {
                                { onSourceEnabledChange(config, it) }
                            },
                            onMoveUp = if (userAddedIds.indexOf(config.id) > 0) {
                                { onMoveSource(config, -1) }
                            } else null,
                            onMoveDown = if (userAddedIds.indexOf(config.id) in 0 until userAddedIds.lastIndex) {
                                { onMoveSource(config, 1) }
                            } else null,
                        )
                    }
                    // One entry point, and it creates an addon.
                    SettingsRow(
                        BitChordIcons.Plus,
                        "Add a source",
                        DesktopSourceKind.ADDON.detail,
                    ) {
                        editingSource = DesktopSourceConfig(
                            id = UUID.randomUUID().toString(),
                            kind = DesktopSourceKind.ADDON,
                        )
                    }
                }
            }
            if (section == DesktopSettingsSection.ACCOUNT) item {
                // One row rather than the four groups this used to be. Every
                // integration option Android has lives behind it; inline, the
                // list was longer than the rest of Settings put together.
                SettingsGroup(DesktopStrings["d_account", "Account"], Icons.Rounded.AccountCircle) {
                    SettingsRow(
                        Icons.Rounded.Share,
                        DesktopStrings["account_integrations", "Account & integrations"],
                        DesktopStrings["d_discord_rich_presence_last_fm_and_listenbrainz", "Discord rich presence, Last.fm and ListenBrainz"],
                        onOpenIntegrations,
                    )
                }
            }
            if (section == DesktopSettingsSection.ADVANCED) item {
                SettingsGroup(DesktopStrings["advanced_options", "Advanced options"], Icons.Rounded.Build) {
                    SettingsToggle(
                        DesktopStrings["show_nerd_stats", "Show stats for nerds"],
                        DesktopStrings["show_nerd_stats_subtitle", "Codec, bitrate and sample rate on the player"],
                        showNerdStats,
                        onShowNerdStatsChange,
                    )
                }
            }
            }
            if (shown == null || shown == SettingsTab.ABOUT) item {
                DesktopSettingsFooter(onLicenses = onOpenLicenses)
            }
        }
        }
        }
            }
    }

    editingSource?.let { config ->
        DesktopSourceEditorDialog(
            config = config,
            configuredSources = sourceConfigs,
            isNew = sourceConfigs.none { it.id == config.id },
            status = sourceStatus[config.id],
            onDismiss = { editingSource = null },
            onSave = {
                onSaveSource(it)
                editingSource = null
            },
            onRemove = {
                onRemoveSource(config)
                editingSource = null
            },
            onTest = onTestSource,
        )
    }
}

/**
 * The line at the foot of the settings sheet: Brio's own links (bugs come here, not to ReChord), a
 * quiet support link, and the credit its maintainers asked for.
 */
@Composable
private fun DesktopSettingsFooter(onLicenses: () -> Unit) {
    val version = remember { System.getProperty("bitchord.version") ?: "1.21.1" }
    val linkStyles = TextLinkStyles(
        style = SpanStyle(color = DesktopAccent, textDecoration = TextDecoration.Underline),
    )
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
    Image(
        painter = painterResource(Res.drawable.logo),
        contentDescription = "Brio",
        modifier = Modifier.padding(top = 28.dp).size(48.dp),
    )
    Text(
        text = buildAnnotatedString {
            append("brio $version  ")
            withLink(LinkAnnotation.Url(BRIO_REPO_URL, linkStyles)) { append("GitHub") }
            append("  ")
            withLink(LinkAnnotation.Url("$BRIO_REPO_URL/issues", linkStyles)) { append("Report a bug") }
            append("  ")
            withLink(LinkAnnotation.Url("https://buymeacoffee.com/arcangelesk", linkStyles)) { append("Buy me a coffee") }
            append("  ")
            withLink(LinkAnnotation.Clickable("licenses", linkStyles) { onLicenses() }) { append("Licenses") }
            append("\nThe PC version of ")
            withLink(LinkAnnotation.Url("https://github.com/dabestakoh/ReChord", linkStyles)) { append("ReChord") }
            append(", a fork of ReChord, itself a fork of ")
            withLink(LinkAnnotation.Url("https://github.com/kushagrasinghx/BitChord", linkStyles)) { append("BitChord") }
            append(". Maintained independently by ")
            withLink(LinkAnnotation.Url("https://github.com/Dodzminic", linkStyles)) { append("Dodzminic") }
            append(".\n~YouTube Music Backend")
        },
        style = MaterialTheme.typography.labelSmall,
        color = DesktopSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp),
    )
    }
}

/** Where Brio lives; bug reports go here rather than to ReChord. */
private const val BRIO_REPO_URL = "https://github.com/Dodzminic/Brio"

/** Everything this build is assembled from, and the terms each part came under. A page of Settings. */
@Composable
private fun DesktopLicensesPage(onDismiss: () -> Unit) {
    DesktopSettingsPageFrame {
        Text(
            DesktopStrings["d_third_party_licenses", "Third-party licenses"],
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 20.dp, bottom = 4.dp),
        )
        Text(
            DesktopStrings["d_bitchord_is_free_software_and_so_is_everything_it_is_bui", "Brio is free software, and so is everything it is built on."],
            color = DesktopSecondary,
            style = MaterialTheme.typography.bodySmall,
        )
        val pageScroll = rememberLazyListState()
        LazyColumn(
            state = pageScroll,
            modifier = Modifier.weight(1f).brioScrollbar(pageScroll),
            contentPadding = PaddingValues(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            DesktopLicenses.groups.forEach { group ->
                item(key = group.title) {
                    SettingsGroup(group.title) {
                        group.entries.forEach { entry ->
                            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(entry.name, fontWeight = FontWeight.Medium)
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        entry.license,
                                        color = DesktopAccent,
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                                if (entry.note.isNotBlank()) {
                                    Text(
                                        entry.note,
                                        color = DesktopSecondary,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                                Text(
                                    entry.url,
                                    color = DesktopSecondary.copy(alpha = 0.7f),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 18.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = DesktopAccent, contentColor = PanelPaper),
            ) { Text(DesktopStrings["done", "Done"]) }
        }
    }
}

@Composable
private fun DesktopSourceSettingsRow(
    position: Int,
    config: DesktopSourceConfig,
    status: String?,
    skippedByQuality: Boolean = false,
    onEdit: (() -> Unit)?,
    onToggle: ((Boolean) -> Unit)?,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
) {
    val enabledAlpha = if (config.enabled) 1f else 0.45f
    Row(
        Modifier
            .fillMaxWidth()
            .desktopRowClickable(enabled = onEdit != null) { onEdit?.invoke() }
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "$position",
            color = DesktopSecondary,
            modifier = Modifier.width(20.dp).alpha(enabledAlpha),
        )
        Icon(
            when (config.kind) {
                DesktopSourceKind.ADDON -> Icons.Rounded.Extension
                DesktopSourceKind.CUSTOM_MODULE, DesktopSourceKind.MODULE -> Icons.Rounded.Extension
                DesktopSourceKind.JIOSAAVN -> Icons.Rounded.GraphicEq
                DesktopSourceKind.YOUTUBE -> Icons.Rounded.PlayCircle
            },
            contentDescription = null,
            tint = DesktopAccent,
            modifier = Modifier.size(21.dp).alpha(enabledAlpha),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).alpha(enabledAlpha)) {
            Text(config.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                when {
                    // The ceiling in force, not the switch, is why this one is being passed over —
                    // worth saying, or the row reads as enabled and silently unused.
                    skippedByQuality -> "Skipped at this audio quality"
                    status != null -> status
                    !config.isComplete -> "Setup required"
                    config.kind.needsServer -> "Checking…"
                    else -> config.kind.detail
                } + if (!config.allowDownloads) {
                    " · " + DesktopStrings["source_downloads_off", "Streaming only"]
                } else {
                    ""
                },
                color = if (skippedByQuality) DesktopAccent else DesktopSecondary,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        if (onMoveUp != null) {
            IconButton(onClick = onMoveUp, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.KeyboardArrowUp, "Move source earlier")
            }
        }
        if (onMoveDown != null) {
            IconButton(onClick = onMoveDown, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.KeyboardArrowDown, "Move source later")
            }
        }
        if (onToggle == null) {
            Text(DesktopStrings["always_on", "Always on"], color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
        } else {
            BrioSwitch(config.enabled, onToggle)
        }
    }
}

@Composable
private fun DesktopSourceEditorDialog(
    config: DesktopSourceConfig,
    configuredSources: List<DesktopSourceConfig>,
    isNew: Boolean,
    status: String?,
    onDismiss: () -> Unit,
    onSave: (DesktopSourceConfig) -> Unit,
    onRemove: () -> Unit,
    onTest: (DesktopSourceConfig) -> Unit,
) {
    var label by remember(config.id) { mutableStateOf(config.label) }
    var baseUrl by remember(config.id) { mutableStateOf(config.baseUrl) }
    var checking by remember(config.id) { mutableStateOf(false) }
    var message by remember(config.id) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val candidate = config.copy(label = label.trim(), baseUrl = baseUrl.trim())

    /** Works out what is actually on the end of the URL before storing it. */
    fun identify(thenSave: Boolean) {
        if (candidate.baseUrl.isBlank() || checking) return
        checking = true
        message = null
        scope.launch {
            val outcome = DesktopSourceFormats.identify(candidate.baseUrl)
            checking = false
            outcome.fold(
                onSuccess = { detected ->
                    when (detected) {
                        is DesktopDetectedFormat.Addon -> {
                            val named = candidate.copy(
                                kind = DesktopSourceKind.ADDON,
                                baseUrl = detected.baseUrl,
                                label = candidate.label.ifBlank { detected.manifest.displayName },
                                allowDownloads = detected.manifest.downloadsAllowed,
                            )
                            val duplicate = configuredSources.duplicateOf(named.baseUrl, exceptId = named.id)
                            if (duplicate != null) {
                                message = "Already added as ${duplicate.displayName}"
                            } else {
                                message = "Addon · ${detected.manifest.displayName}"
                                if (thenSave) onSave(named)
                            }
                        }
                        is DesktopDetectedFormat.ModuleIndex -> {
                            val asIndex = candidate.copy(
                                kind = DesktopSourceKind.CUSTOM_MODULE,
                                baseUrl = detected.url.ifBlank { candidate.baseUrl },
                            )
                            message = "Module index · ${detected.moduleCount} modules"
                            if (thenSave) onSave(asIndex)
                        }
                        is DesktopDetectedFormat.Unsupported -> message = detected.reason
                    }
                },
                onFailure = { message = it.message ?: "Nothing answered at that address" },
            )
        }
    }

    DesktopAlert(

        modifier = Modifier.desktopPopIn(),
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Add a source" else config.displayName) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = {
                        baseUrl = it
                        message = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(DesktopStrings["d_addon_url", "Addon URL"]) },
                    placeholder = { Text("https://example.com/addon") },
                    singleLine = true,
                )
                Text(
                    DesktopStrings[
                        "d_an_addon_server",
                        "An addon server — BitChord asks it over plain HTTP and runs no code from it. " +
                            "A compatible module index also works and is stored as one.",
                    ],
                    color = DesktopSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(DesktopStrings["d_name_optional", "Name (optional)"]) },
                    placeholder = { Text(DesktopStrings["d_my_music_source", "My music source"]) },
                    singleLine = true,
                )
                (message ?: status)?.let {
                    Text(it, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        dismissButton = {
            Row {
                if (!isNew) DialogAction(DesktopStrings["remove", "Remove"], onRemove)
                DialogAction(DesktopStrings["cancel", "Cancel"], onDismiss)
            }
        },
        confirmButton = {
            Row {
                DialogAction(if (checking) "Checking…" else "Test", {
                    onTest(candidate)
                    identify(thenSave = false)
                }, enabled = candidate.baseUrl.isNotBlank() && !checking)
                DialogAction(DesktopStrings["save", "Save"], { identify(thenSave = true) }, candidate.baseUrl.isNotBlank() && !checking, primary = true)
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopCollectionPage(
    collection: DesktopCollection,
    loadingMore: Boolean,
    onLoadMore: () -> Unit,
    /** The three edits only a playlist's owner is offered. */
    onRename: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    /** Opens the drag-into-order sheet; only a playlist the account owns can be rearranged. */
    onReorder: (() -> Unit)?,
    /** Copies the release's own YouTube Music link; null for anything with no link to share. */
    onShare: (() -> Unit)?,
    onRemoveFromPlaylist: ((Int, Song) -> Unit)?,
    likedIds: Set<String>,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onShuffle: (List<Song>) -> Unit,
    onDownloadAll: (List<Song>) -> Unit,
    animatedCanvas: Boolean,
    onToggleLike: (Song) -> Unit,
    onDownload: (Song) -> Unit,
    onAddToPlaylist: (Song) -> Unit,
    downloadedIds: Set<String>,
    downloadInProgress: Set<String>,
    contentPadding: PaddingValues,
) {
    val songs = collection.songs
    // The phone's "search this list": a filter over the rows already loaded.
    var searching by remember(collection.browseId) { mutableStateOf(false) }
    var listQuery by remember(collection.browseId) { mutableStateOf("") }
    // A sort for viewing only: null is the list's own order, and the saved order is never changed.
    var listSort by remember(collection.browseId) { mutableStateOf<DesktopLibrarySort?>(null) }
    var sortOpen by remember(collection.browseId) { mutableStateOf(false) }
    val shownSongs = remember(songs, listQuery, listSort) {
        val needle = listQuery.trim()
        val matching = songs.withIndex().filter { (_, song) ->
            needle.isBlank() || song.title.contains(needle, ignoreCase = true) ||
                song.artist.contains(needle, ignoreCase = true) ||
                song.albumName.orEmpty().contains(needle, ignoreCase = true)
        }
        val sort = listSort ?: return@remember matching
        val order = matching.map { it.value }.sortedForDesktopLibrary(sort)
        // Repeated songs keep their own rows: match each sorted song back to an unused original.
        val pool = matching.groupBy { it.value }.mapValues { it.value.toMutableList() }
        order.map { song -> pool.getValue(song).removeAt(0) }
    }
    var moreOpen by remember(collection.browseId) { mutableStateOf(false) }
    val subtitleParts = collection.subtitle
        .split(" • ", " · ", " | ")
        .map(String::trim)
        .filter(String::isNotBlank)
    val credit = subtitleParts.firstOrNull {
        it.lowercase() !in setOf("album", "single", "ep", "playlist", "artist") &&
            !it.matches(Regex("\\d{4}")) &&
            !it.matches(Regex("\\d{1,2}:\\d{2}(?::\\d{2})?")) &&
            !it.matches(Regex("[0-9,.]+\\s*(?:songs?|tracks?)", RegexOption.IGNORE_CASE))
    }.orEmpty()
    val typeLabel = when (collection.type) {
        BrowseType.ALBUM -> "Album"
        BrowseType.PLAYLIST -> "Playlist"
        BrowseType.ARTIST -> "Artist"
        BrowseType.OTHER -> "Collection"
    }
    val metadata = buildList {
        add(typeLabel.uppercase())
        subtitleParts.firstOrNull { it.matches(Regex("\\d{4}")) }?.let(::add)
        if (songs.isNotEmpty()) add("${songs.size} songs")
        val seconds = songs.sumOf { it.durationText.durationMillis() / 1_000L }
        if (seconds > 0) add(formatCollectionDuration(seconds))
    }.joinToString(" • ").uppercase()
    DesktopPageScaffold(contentPadding) {
        val isCurrentRow = rememberPlayingRowMatcher(songs)
        val pageScroll = rememberLazyListState()
        LazyColumn(
            state = pageScroll,
            modifier = Modifier.brioScrollbar(pageScroll),
            contentPadding = pagePadding(
                start = DesktopPageGutter,
                top = DesktopPageGutter,
                end = DesktopPageGutter,
                bottom = 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 36.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // The services hang motion artwork off the release, so a page for one asks for
                    // it directly rather than picking a track and hoping it sits on the right
                    // edition.
                    val albumCanvas by produceState<DesktopCanvasArtwork?>(null, collection.title, animatedCanvas) {
                        value = if (!animatedCanvas) {
                            null
                        } else {
                            withContext(Dispatchers.IO) {
                                DesktopCanvasClient.lookupAlbum(
                                    collection.title,
                                    songs.firstOrNull()?.artist.orEmpty(),
                                )
                            }
                        }
                    }
                    Box(Modifier.size(286.dp).clip(RoundedCornerShape(8.dp))) {
                        DesktopArtwork(
                            collection.thumbnailUrl ?: songs.firstOrNull()?.thumbnailUrl,
                            Modifier.fillMaxSize(),
                            px = 600,
                        )
                        albumCanvas?.let {
                            DesktopCanvasView(it.url, Modifier.fillMaxSize(), fallbackUrl = it.fallbackUrl)
                        }
                    }
                    Spacer(Modifier.width(30.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            typeLabel.uppercase(),
                            color = DesktopSecondary,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.2.sp,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            collection.title,
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (credit.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                credit,
                                color = DesktopAccent,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (metadata.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(metadata, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(Modifier.height(24.dp))
                        // The phone's release controls, in its order: Shuffle, Play, search this
                        // list, and everything else behind the overflow — downloading a release is
                        // done once, finding a track on it is done while reading the page.
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            DesktopCircleButton(BitChordIcons.Shuffle, DesktopStrings["shuffle", "Shuffle"], onClick = { onShuffle(songs) })
                            DesktopPlayPill(
                                label = DesktopStrings["play", "Play"],
                                onClick = { if (songs.isNotEmpty()) onPlaySongs(songs, 0) },
                                iconOnly = true,
                            )
                            DesktopCircleButton(
                                if (searching) Icons.Rounded.Close else BitChordIcons.Search,
                                if (searching) DesktopStrings["close_search", "Close search"] else DesktopStrings["search_this_list", "Search this list"],
                                onClick = {
                                    searching = !searching
                                    if (!searching) listQuery = ""
                                },
                            )
                            Box {
                                DesktopCircleButton(
                                    Icons.AutoMirrored.Rounded.Sort,
                                    DesktopStrings["sort", "Sort"],
                                    onClick = { sortOpen = true },
                                )
                                DropdownMenu(expanded = sortOpen, onDismissRequest = { sortOpen = false }) {
                                    (listOf(null) + COLLECTION_SORTS).forEach { option ->
                                        DropdownMenuItem(
                                            text = { Text(option?.menuLabel() ?: DesktopStrings["d_list_order", "List order"]) },
                                            trailingIcon = if (option == listSort) {
                                                { Icon(BitChordIcons.Check, null, tint = DesktopAccent, modifier = Modifier.size(18.dp)) }
                                            } else null,
                                            onClick = {
                                                listSort = option
                                                sortOpen = false
                                            },
                                        )
                                    }
                                }
                            }
                            Box {
                                DesktopCircleButton(Icons.Rounded.MoreHoriz, DesktopStrings["more", "More"], onClick = { moreOpen = true })
                                DropdownMenu(expanded = moreOpen, onDismissRequest = { moreOpen = false }) {
                                    DropdownMenuItem(
                                        text = { Text(DesktopStrings["download_all", "Download all"]) },
                                        leadingIcon = { Icon(BitChordIcons.Download, null) },
                                        onClick = {
                                            moreOpen = false
                                            onDownloadAll(songs)
                                        },
                                    )
                                    onShare?.let { share ->
                                        DropdownMenuItem(
                                            text = { Text(DesktopStrings["share", "Share"]) },
                                            leadingIcon = { Icon(Icons.Rounded.Share, null) },
                                            onClick = {
                                                moreOpen = false
                                                share()
                                            },
                                        )
                                    }
                                    onRename?.let { rename ->
                                        DropdownMenuItem(
                                            text = { Text(DesktopStrings["rename", "Rename"]) },
                                            leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                                            onClick = {
                                                moreOpen = false
                                                rename()
                                            },
                                        )
                                    }
                                    onReorder?.let { reorder ->
                                        DropdownMenuItem(
                                            text = { Text(DesktopStrings["reorder_playlist", "Edit order"]) },
                                            leadingIcon = { Icon(Icons.Rounded.DragHandle, null) },
                                            onClick = {
                                                moreOpen = false
                                                reorder()
                                            },
                                        )
                                    }
                                    onDelete?.let { delete ->
                                        DropdownMenuItem(
                                            text = { Text(DesktopStrings["delete", "Delete"]) },
                                            leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                                            onClick = {
                                                moreOpen = false
                                                delete()
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (searching) {
                item(key = "collection-search") {
                    DesktopSearchField(
                        query = listQuery,
                        onQueryChange = { listQuery = it },
                        onSearch = {},
                        modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                        placeholder = DesktopStrings["search_this_list", "Search this list"],
                    )
                }
            }
            itemsIndexed(shownSongs, key = { _, (index, song) -> "${song.videoId}-$index" }) { position, (index, song) ->
                DesktopCollectionSongRow(
                    // Striped by place on screen, not track number, so a filtered list still
                    // alternates.
                    striped = position % 2 == 1,
                    song = song,
                    isCurrent = isCurrentRow(song),
                    collectionType = collection.type,
                    liked = song.videoId in likedIds,
                    // Sorted, what plays next is what is shown next; otherwise the list's own order.
                    onClick = { _ ->
                        if (listSort != null) onPlaySongs(shownSongs.map { it.value }, position)
                        else onPlaySongs(songs, index)
                    },
                    onToggleLike = onToggleLike,
                    onDownload = onDownload,
                    onAddToPlaylist = onAddToPlaylist,
                    downloaded = song.videoId in downloadedIds,
                    downloadInProgress = song.videoId in downloadInProgress,
                    number = index + 1,
                    onRemove = onRemoveFromPlaylist?.takeIf { collection.localPlaylist || song.setVideoId != null }
                        ?.let { remove -> { row -> remove(index, row) } },
                )
            }
            if (collection.continuation != null && !collection.stalled) {
                // Reaching this row is what asks for the next page, the way the home feed pages.
                item(key = "collection-more") {
                    LaunchedEffect(songs.size) { onLoadMore() }
                    Box(
                        Modifier.fillMaxWidth().height(72.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (loadingMore) {
                            CircularProgressIndicator(
                                color = DesktopAccent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * The width of a collection row's action cluster, fixed so the duration column lines up down the
 * table whichever rows can be removed.
 */
private fun collectionActionsWidth(hasRemove: Boolean): Dp =
    if (hasRemove) 136.dp else 102.dp

@Composable
private fun DesktopCollectionSongRow(
    song: Song,
    /** From the list's [rememberPlayingRowMatcher]; null falls back to the name rule. */
    isCurrent: Boolean? = null,
    collectionType: BrowseType,
    liked: Boolean,
    onClick: (Song) -> Unit,
    onToggleLike: ((Song) -> Unit)?,
    onDownload: ((Song) -> Unit)?,
    onAddToPlaylist: ((Song) -> Unit)?,
    downloaded: Boolean,
    downloadInProgress: Boolean,
    number: Int,
    /** Every other row is shaded, so a wide row can be followed across to its buttons. */
    striped: Boolean,
    /** Takes this row out of the playlist being read. */
    onRemove: ((Song) -> Unit)? = null,
) {
    // A Spotify track still being matched to YouTube Music, or with no match: listed, but there is
    // nothing yet to play, like, save or remove.
    val unresolved = song.isUnresolvedSpotify
    val openContextMenu = LocalDesktopContextMenu.current
    Row(
        Modifier
            .fillMaxWidth()
            .alpha(if (song.isMatchMissing) 0.45f else 1f)
            .contextClick(if (unresolved) null else ({ openContextMenu(song) }))
            .clip(RoundedCornerShape(6.dp))
            .background(if (striped) PanelInk.copy(alpha = 0.04f) else Color.Transparent)
            .desktopHoverFill(corner = 6.dp)
            .clickable(enabled = !unresolved) { onClick(song) }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val nowPlaying = isCurrent ?: song.isNowPlaying()
        Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) {
            if (song.isMatchPending) {
                CircularProgressIndicator(color = DesktopSecondary, strokeWidth = 1.5.dp, modifier = Modifier.size(12.dp))
            } else {
                Text(
                    number.toString(),
                    color = DesktopSecondary,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        // No sleeve on an album's rows.
        if (collectionType != BrowseType.ALBUM) {
            DesktopArtwork(song.thumbnailUrl, Modifier.size(44.dp).clip(RoundedCornerShape(6.dp)), px = ROW_ART_PX)
            Spacer(Modifier.width(12.dp))
        }
        Text(
            song.title,
            Modifier.weight(0.42f),
            color = if (nowPlaying) PanelInk else PanelInk.copy(alpha = 0.75f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontWeight = FontWeight.Medium,
        )
        Text(
            song.artist,
            Modifier.weight(0.20f).padding(horizontal = 8.dp),
            color = DesktopSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        // Every row of an album is on that album; the column would only repeat the page's title.
        if (collectionType != BrowseType.ALBUM) {
            Text(
                song.albumName ?: "—",
                Modifier.weight(0.25f).padding(horizontal = 8.dp),
                color = DesktopSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            song.durationText ?: "—",
            Modifier.width(58.dp),
            color = DesktopSecondary,
            textAlign = TextAlign.End,
            style = MaterialTheme.typography.bodySmall,
        )
        Row(
            Modifier.width(collectionActionsWidth(onRemove != null)),
            horizontalArrangement = Arrangement.End,
        ) {
            if (unresolved) return@Row
            onRemove?.let { remove ->
                IconButton(onClick = { remove(song) }, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Rounded.RemoveCircleOutline,
                        DesktopStrings["d_remove_from_playlist", "Remove from playlist"],
                        tint = DesktopSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            onToggleLike?.let { onLike ->
                IconButton(onClick = { onLike(song) }, modifier = Modifier.size(34.dp)) {
                    Icon(
                        if (liked) BitChordIcons.HeartFilled else BitChordIcons.Heart,
                        "Favorite",
                        tint = if (liked) DesktopAccent else DesktopSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            onDownload?.let { onSave ->
                IconButton(onClick = { if (!downloaded) onSave(song) }, modifier = Modifier.size(34.dp)) {
                    if (downloadInProgress) {
                        CircularProgressIndicator(Modifier.size(16.dp), color = DesktopAccent, strokeWidth = 2.dp)
                    } else {
                        Icon(
                            if (downloaded) BitChordIcons.Download else BitChordIcons.Download,
                            if (downloaded) "Downloaded" else "Download",
                            tint = if (downloaded) DesktopAccent else DesktopSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            onAddToPlaylist?.let { onAdd ->
                IconButton(onClick = { onAdd(song) }, modifier = Modifier.size(34.dp)) {
                    Icon(BitChordIcons.Plus, DesktopStrings["add_to_playlist", "Add to playlist"], tint = DesktopSecondary, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}


/** The track playing, for rows that want to say so. */
internal val LocalNowPlaying = compositionLocalOf<Song?> { null }

/**
 * Opens the app's song menu where the pointer is, for the desktop's own rows.
 *
 * The pages the phone shares already hang right-click off this via their long-press call; a
 * desktop-only row has no such hook, so it reads this and calls it from a [contextClick]. The
 * pages that hold it provide it from the pointer host that plants the menu under the cursor.
 */
internal val LocalDesktopContextMenu = compositionLocalOf<(Song) -> Unit> { {} }
/** Whether this row is the track being played, for the now-playing highlight. */
@Composable
private fun Song.isNowPlaying(): Boolean = isSameTrackAs(LocalNowPlaying.current)

/** Which of [rows] is the track being played: the one that was played, not every namesake. */
@Composable
internal fun rememberPlayingRowMatcher(rows: List<Song>): (Song) -> Boolean {
    val current = LocalNowPlaying.current
    return remember(rows, current) { playingRowMatcher(rows, current) }
}

/** The frosted pane the floating bars are made of. */
@Composable
internal fun Modifier.desktopBarGlass(shape: Shape): Modifier =
    if (LocalBrioTokens.current.material != null) brioSurface(shape, 12.dp) else desktopFrosted(DesktopBarGlass, tintAlpha = 0.55f).border(0.5.dp, DesktopBarEdge, shape)

/** The edge of a chrome pane that meets the page, and so has to dissolve into it. */
internal enum class DesktopChromeEdge { NONE, BOTTOM, END }

/**
 * The same pane for the window's own chrome — square-edged, and a shade denser, because the sidebar
 * and top bar carry far more text than a floating bar does.
 *
 * [edge] names the side the page is on. The pane's tint is dissolved across the last [fade] of it so
 * the two meet in a gradient rather than on a line.
 */
@Composable
internal fun Modifier.desktopChromeGlass(
    edge: DesktopChromeEdge = DesktopChromeEdge.NONE,
    fade: Float = 0.2f,
): Modifier = desktopFrosted(
    opaque = DesktopSurface.copy(alpha = 0.88f),
    tintAlpha = 0.46f,
    edge = edge,
    fade = fade,
)

/**
 * The window's own chrome — title bar, top bar, sidebar. Over Windows 11's Mica or Acrylic
 * ([DesktopWindowBackdrop]) it is a light dark tint and nothing else, so DWM's material shows
 * through; the in-app blur would paint the page's backdrop over it. Otherwise the in-app glass.
 *
 * No dissolve over the material: it would fade the tint out into bare material right where the
 * opaque page begins, a lighter stripe along the seam rather than a softer one.
 */
@Composable
internal fun Modifier.desktopWindowGlass(
    edge: DesktopChromeEdge = DesktopChromeEdge.NONE,
    fade: Float = 0.2f,
): Modifier {
    // A Studio look's own background runs under the whole window; nothing is laid over it here.
    if (LocalBrioTokens.current.material != null) return this
    val backdrop by DesktopWindowBackdrop.active.collectAsState()
    return if (backdrop == DesktopBackdrop.OFF) {
        desktopChromeGlass(edge, fade)
    } else {
        val base = background(Color.Black.copy(alpha = WINDOW_GLASS_TINT))
        if (DesktopPlatform.isMac && edge == DesktopChromeEdge.BOTTOM) {
            base.drawBehind {
                // Subtle liquid glass specular highlight along the top edge
                drawLine(
                    color = Color.White.copy(alpha = 0.08f),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 1f,
                )
            }
        } else {
            base
        }
    }
}

/** Enough to keep white text readable over a bright wallpaper, little enough to let it through. */
private const val WINDOW_GLASS_TINT = 0.28f

/**
 * The separators in the window's chrome. Acrylic lets the wallpaper through bright, and the solid
 * dark divider cut across it as a black line; a faint white one reads as an edge in the glass
 * instead. Mica is dark enough for the usual one.
 */
@Composable
internal fun desktopChromeDivider(): Color {
    val backdrop by DesktopWindowBackdrop.active.collectAsState()
    return when {
        backdrop == DesktopBackdrop.ACRYLIC -> Color.White.copy(alpha = 0.14f)
        DesktopPlatform.isMac && backdrop != DesktopBackdrop.OFF -> Color.White.copy(alpha = 0.10f)
        else -> DesktopDivider
    }
}

@Composable
private fun Modifier.desktopFrosted(
    opaque: Color,
    tintAlpha: Float,
    edge: DesktopChromeEdge = DesktopChromeEdge.NONE,
    fade: Float = 0f,
): Modifier {
    val haze = LocalDesktopHaze.current
    val reduceDynamicBlur by DesktopAppearanceSettings.reduceDynamicBlur.collectAsState()
    if (haze == null || reduceDynamicBlur) {
        return this.background(edge.dissolve(opaque, fade) ?: SolidColor(opaque))
    }
    val dissolve = edge.dissolve(Color.Black, fade)
    return this.hazeEffect(state = haze) {
        // Spelled out rather than taken from a preset.
        blurEnabled = true
        backgroundColor = DesktopSurface
        blurRadius = 30.dp
        // Dark enough that white text on the pane always wins, translucent enough that the
        // colour of what is behind it still comes through.
        tints = listOf(HazeTint(DesktopSurface.copy(alpha = tintAlpha)))
        noiseFactor = 0.04f
        // Assigned either way: the scope belongs to the node and outlives the draw, so a pane that
        // stops dissolving — the leading stretch of the top bar, when the window grows back out of
        // compact — would otherwise keep the mask it was given in the other layout.
        mask = dissolve
    }
}

/** The gradient that takes [colour] to nothing across the pane's last [fade]. */
private fun DesktopChromeEdge.dissolve(colour: Color, fade: Float): Brush? {
    if (this == DesktopChromeEdge.NONE || fade <= 0f) return null
    val stops = arrayOf(
        0f to colour,
        (1f - fade).coerceIn(0f, 1f) to colour,
        1f to Color.Transparent,
    )
    return if (this == DesktopChromeEdge.BOTTOM) {
        Brush.verticalGradient(*stops)
    } else {
        Brush.horizontalGradient(*stops)
    }
}

private fun AutomixPerformanceMode.label(): String = when (this) {
    AutomixPerformanceMode.EFFICIENT -> "Efficient"
    AutomixPerformanceMode.BALANCED -> "Balanced"
    AutomixPerformanceMode.PERFORMANCE -> "Performance"
}

/** Android's description of each rung. */
private fun AutomixPerformanceMode.detail(): String = when (this) {
    AutomixPerformanceMode.EFFICIENT ->
        "1 thread · lowest heat and battery use · analysis may take longer"
    AutomixPerformanceMode.BALANCED ->
        "2 threads · recommended balance of speed, heat and battery"
    AutomixPerformanceMode.PERFORMANCE ->
        "4 threads · fastest analysis · higher heat and battery use"
}

/** Chip label for an Apple-style Automix phrase length, in bars; 0 is the adaptive default. */
private fun phraseBarsLabel(bars: Int): String = when (bars) {
    8 -> DesktopStrings["automix_phrase_8", "8 bars"]
    16 -> DesktopStrings["automix_phrase_16", "16 bars"]
    else -> DesktopStrings["automix_phrase_auto", "Auto"]
}

/** What the selected phrase length does, shown under the chips. */
private fun phraseBarsDetail(bars: Int): String = when (bars) {
    8 -> DesktopStrings[
        "automix_phrase_8_detail",
        "Mixes over exactly 8 bars, both edges on the beat grid",
    ]
    16 -> DesktopStrings[
        "automix_phrase_16_detail",
        "Mixes over exactly 16 bars, both edges on the beat grid",
    ]
    else -> DesktopStrings[
        "automix_phrase_auto_detail",
        "Chooses each transition's length from the two tracks",
    ]
}

/** Android's wording for the Automix line, so both players read alike. */
private fun TrackAnalysisState.label(): String = when (this) {
    TrackAnalysisState.ANALYSED -> "analysed"
    TrackAnalysisState.REFINING -> "analysed, refining…"
    TrackAnalysisState.ANALYSING -> "analysing…"
    TrackAnalysisState.WAITING -> "waiting"
    TrackAnalysisState.FAILED -> "failed"
}

@Composable
private fun DesktopShelf(
    shelf: HomeShelf,
    onItemClick: (ShelfItem, String?) -> Unit,
    gutter: Dp = DesktopPageGutter,
) {
    Column {
        SectionTitle(shelf.title, shelf.subtitle, gutter)
        DesktopScrollableRow(gutter = gutter) {
            items(shelf.items, key = { it.videoId ?: it.browseId ?: it.title }) { item ->
                DesktopShelfCard(item) { onItemClick(it, shelf.title) }
            }
        }
    }
}

/**
 * A sideways row with the affordances a desktop needs to move it.
 *
 * A carousel longer than the window has no way to be scrolled with a mouse — the wheel belongs to
 * the page underneath — so this adds the three that work: dragging it, the pointer's horizontal
 * ticks while it is hovered, and a paging arrow at whichever end still has more.
 *
 * Shared rather than repeated: every shelf-shaped row in the app wants the same three.
 */
@Composable
internal fun DesktopScrollableRow(
    gutter: Dp = DesktopPageGutter,
    spacing: Dp = 14.dp,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    val rowState = rememberLazyListState()
    DesktopShelfRowChrome.Wrap(rowState) {
        LazyRow(
            state = rowState,
            contentPadding = PaddingValues(horizontal = gutter),
            horizontalArrangement = Arrangement.spacedBy(spacing),
            content = content,
        )
    }
}

/**
 * What every sideways shelf is wrapped in on the desktop — the shared pages' rows too, through
 * [LocalShelfRowChrome]. A mouse cannot swipe a row, so it gets the arrows it pages with, a drag
 * to pull it by, and the horizontal wheel while the pointer is over it.
 */
internal object DesktopShelfRowChrome : ShelfRowChrome {
    @Composable
    override fun Wrap(state: LazyListState, row: @Composable () -> Unit) {
        val scope = rememberCoroutineScope()
        val interaction = remember { MutableInteractionSource() }
        val hovered by interaction.collectIsHoveredAsState()

        /** One screenful, less a sliver so the card at the edge stays in view. */
        fun page(forward: Boolean) {
            val viewport = state.layoutInfo.let { it.viewportEndOffset - it.viewportStartOffset }
            val distance = (viewport - SHELF_PAGE_OVERLAP_PX).coerceAtLeast(SHELF_PAGE_OVERLAP_PX)
            scope.launch { state.animateScrollBy(if (forward) distance.toFloat() else -distance.toFloat()) }
        }

        // Whichever row the pointer is in takes the horizontal ticks; the page underneath keeps the
        // wheel, as it does everywhere else.
        LaunchedEffect(hovered) {
            if (!hovered) return@LaunchedEffect
            DesktopHorizontalScroll.ticks.collect { tick -> state.scrollBy(tick * SHELF_WHEEL_STEP) }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .hoverable(interaction)
                // A row can be taken hold of and pulled, which is the first thing anyone tries.
                .draggable(
                    state = rememberDraggableState { delta -> scope.launch { state.scrollBy(-delta) } },
                    orientation = Orientation.Horizontal,
                ),
        ) {
            row()
            DesktopShelfArrow(
                alignment = Alignment.CenterStart,
                icon = Icons.Rounded.ChevronLeft,
                description = DesktopStrings["d_scroll_left", "Scroll left"],
                visible = hovered && state.canScrollBackward,
                onClick = { page(forward = false) },
            )
            DesktopShelfArrow(
                alignment = Alignment.CenterEnd,
                icon = BitChordIcons.ChevronRight,
                description = DesktopStrings["d_scroll_right", "Scroll right"],
                visible = hovered && state.canScrollForward,
                onClick = { page(forward = true) },
            )
        }
    }
}

/** How much of the outgoing card stays visible after a paged scroll. */
internal const val SHELF_PAGE_OVERLAP_PX = 120

/** How far one notch of a horizontal scroll moves a shelf. */
internal const val SHELF_WHEEL_STEP = 90f

@Composable
internal fun BoxScope.DesktopShelfArrow(
    alignment: Alignment,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    visible: Boolean,
    onClick: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.align(alignment).padding(horizontal = 6.dp),
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, description, tint = Color.White, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun DesktopShelfCard(item: ShelfItem, onClick: (ShelfItem) -> Unit) {
    val width = 158.dp
    val shape = RoundedCornerShape(10.dp)
    Column(
        Modifier
            .width(width)
            // The whole card answers the pointer, artwork and captions together, so the two do not
            // move independently of each other.
            .desktopHoverLift(shape)
            .clickable { onClick(item) },
    ) {
        Box(
            Modifier
                .size(width)
                .clip(shape)
                .background(DesktopGlass)
                .border(1.dp, PanelInk.copy(alpha = 0.12f), shape),
        ) {
            DesktopArtwork(item.thumbnailUrl, Modifier.fillMaxSize())
        }
        Spacer(Modifier.height(8.dp))
        Text(item.title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(item.subtitle, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DesktopSongRow(
    song: Song,
    /** From the list's [rememberPlayingRowMatcher]; null falls back to the name rule. */
    isCurrent: Boolean? = null,
    liked: Boolean,
    onClick: (Song) -> Unit,
    onToggleLike: ((Song) -> Unit)?,
    onDownload: ((Song) -> Unit)? = null,
    onAddToPlaylist: ((Song) -> Unit)? = null,
    downloaded: Boolean = false,
    downloadInProgress: Boolean = false,
    number: Int? = null,
    /** The row's own "…", when the page has a menu to give it. */
    menu: (@Composable (Song) -> Unit)? = null,
) {
    val openContextMenu = LocalDesktopContextMenu.current
    Row(
        Modifier
            .fillMaxWidth()
            .contextClick { openContextMenu(song) }
            .clip(RoundedCornerShape(10.dp))
            .background(DesktopGlass.copy(alpha = 0.38f))
            .desktopHoverFill(corner = 10.dp)
            .clickable { onClick(song) }
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (number != null) {
            Text(
                "$number",
                Modifier.width(28.dp),
                color = DesktopSecondary,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelSmall,
            )
            Spacer(Modifier.width(12.dp))
        }
        DesktopArtwork(
            song.thumbnailUrl,
            Modifier.size(52.dp).clip(RoundedCornerShape(8.dp)),
            px = ROW_ART_PX,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                song.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.Medium,
                color = if (isCurrent ?: song.isNowPlaying()) PanelInk else PanelInk.copy(alpha = 0.75f),
            )
            Text(listOfNotNull(song.artist.takeIf(String::isNotBlank), song.durationText).joinToString(" · "), color = DesktopSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        song.sourceQualityBadge()?.let { quality ->
            SourceQualityBadge(
                quality = quality,
                color = DesktopSecondary,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
        if (onToggleLike != null) {
            IconButton(onClick = { onToggleLike(song) }) { Icon(if (liked) BitChordIcons.HeartFilled else BitChordIcons.Heart, "Favorite", tint = if (liked) DesktopAccent else DesktopSecondary) }
        }
        if (onDownload != null) {
            if (downloadInProgress) {
                IconButton(onClick = { onDownload(song) }) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = DesktopAccent,
                        strokeWidth = 2.dp,
                    )
                }
            } else {
                IconButton(onClick = { if (!downloaded) onDownload(song) }) {
                    Icon(
                        imageVector = if (downloaded) BitChordIcons.Download else BitChordIcons.Download,
                        contentDescription = if (downloaded) "Downloaded" else "Download",
                        tint = if (downloaded) DesktopAccent else DesktopSecondary,
                    )
                }
            }
        }
        if (onAddToPlaylist != null) {
            IconButton(onClick = { onAddToPlaylist(song) }) {
                Icon(BitChordIcons.Plus, DesktopStrings["add_to_playlist", "Add to playlist"], tint = DesktopSecondary)
            }
        }
        // The same menu every other surface opens, so a row on a list page offers what a row on
        // the player does; the row itself plays.
        menu?.invoke(song)
    }
}

/** A page's box, inset from the shell's chrome. */
@Composable
private fun DesktopPageScaffold(contentPadding: PaddingValues, content: @Composable () -> Unit) {
    val direction = LocalLayoutDirection.current
    Box(
        Modifier.fillMaxSize().padding(
            start = contentPadding.calculateStartPadding(direction),
            end = contentPadding.calculateEndPadding(direction),
            top = contentPadding.calculateTopPadding(),
        ),
    ) {
        CompositionLocalProvider(
            LocalDesktopBottomInset provides contentPadding.calculateBottomPadding(),
        ) {
            content()
        }
    }
}

/** A scrollable's own padding, plus room to clear whatever floats over the page. */
@Composable
private fun pagePadding(
    start: Dp = 0.dp,
    top: Dp = 0.dp,
    end: Dp = 0.dp,
    bottom: Dp = 0.dp,
): PaddingValues = PaddingValues(
    start = start,
    top = top,
    end = end,
    bottom = bottom + LocalDesktopBottomInset.current,
)

@Composable
private fun SectionTitle(
    title: String,
    subtitle: String = "",
    gutter: Dp = DesktopPageGutter,
    /** An action belonging to this heading, drawn at the far end of it. */
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = gutter), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            if (subtitle.isNotBlank()) Text(subtitle, color = DesktopSecondary, style = MaterialTheme.typography.bodyMedium)
        }
        trailing?.invoke()
    }
}

@Composable
private fun DesktopLoadingPage(label: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = DesktopAccent)
            Spacer(Modifier.height(14.dp))
            Text(label, color = DesktopSecondary)
        }
    }
}

@Composable
private fun DesktopErrorPage(message: String, onRetry: () -> Unit) {
    DesktopEmptyPage(Icons.Rounded.Tune, "Something went wrong", message, onRetry, "Try again")
}

@Composable
private fun DesktopEmptyPage(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, message: String, onAction: (() -> Unit)? = null, actionLabel: String? = null) {
    Column(Modifier.fillMaxWidth().padding(56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = DesktopAccent, modifier = Modifier.size(42.dp))
        Spacer(Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(message, color = DesktopSecondary, textAlign = TextAlign.Center)
        if (onAction != null && actionLabel != null) TextButton(onClick = onAction) { Text(actionLabel) }
    }
}

/** A titled block of settings rows. */
@Composable
internal fun SettingsGroup(
    title: String,
    /** Marks the group at a glance while scrolling; licence groups have none. */
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    content: @Composable () -> Unit,
) {
    val query = LocalSettingsQuery.current
    // A group whose own name matches shows whole; otherwise only its matching rows do, and the
    // heading goes with them when none are left.
    val wholeGroup = query.isBlank() || title.contains(query, ignoreCase = true)
    val matched = remember(query) { androidx.compose.runtime.mutableStateListOf<String>() }
    val visible = wholeGroup || matched.isNotEmpty()
    if (refinedLook()) return RefinedSettingsGroup(title, visible) {
        CompositionLocalProvider(LocalSettingsQuery provides if (wholeGroup) "" else query, LocalSettingsMatches provides matched) { content() }
    }
    // The gap belongs to the group, not to the list: as list spacing, every filtered-out group
    // still left its 18dp behind and the surviving ones sat under a band of empty space.
    // A search opens every group, so the rows can say whether they matched.
    val collapsed = query.isBlank() && title in SettingsGroupsCollapsed
    val reduceMotion = com.music.bitchord.ui.components.LocalReduceMotion.current
    val turn by animateFloatAsState(if (collapsed) -90f else 0f, tween(if (reduceMotion) 0 else 260, easing = PopInEasing), label = "groupChevron")
    Column(
        if (visible) {
            Modifier
                .padding(bottom = 14.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(PanelInk.copy(alpha = 0.035f))
                .border(1.dp, PanelInk.copy(alpha = 0.05f), RoundedCornerShape(16.dp))
        } else {
            Modifier
        },
    ) {
        if (visible) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(enabled = query.isBlank()) {
                        if (title in SettingsGroupsCollapsed) SettingsGroupsCollapsed.remove(title) else SettingsGroupsCollapsed.add(title)
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (icon != null) {
                    Box(
                        Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(DesktopAccent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(icon, contentDescription = null, tint = DesktopAccent, modifier = Modifier.size(19.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                }
                Text(
                    title,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Icon(
                    Icons.Rounded.ExpandMore,
                    contentDescription = if (collapsed) "Expand" else "Collapse",
                    tint = DesktopSecondary,
                    modifier = Modifier.size(22.dp).graphicsLayer { rotationZ = turn },
                )
            }
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = !collapsed,
            enter = if (reduceMotion) fadeIn(tween(120)) else
                expandVertically(tween(300, easing = PopInEasing), expandFrom = Alignment.Top) + fadeIn(tween(220, delayMillis = 60)),
            exit = if (reduceMotion) fadeOut(tween(100)) else
                shrinkVertically(tween(240, easing = PopInEasing), shrinkTowards = Alignment.Top) + fadeOut(tween(140)),
        ) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = if (visible) 10.dp else 0.dp)) {
                CompositionLocalProvider(
                    LocalSettingsQuery provides if (wholeGroup) "" else query,
                    LocalSettingsMatches provides matched,
                ) {
                    content()
                }
            }
        }
    }
}

/**
 * The settings groups folded shut this session, by title.
 * shortcut: not saved between launches; persist it if people ask for their folds to stick.
 */
private val SettingsGroupsCollapsed = androidx.compose.runtime.mutableStateListOf<String>()

/** What the settings field is filtering on, or blank when it is empty. */
private val LocalSettingsQuery = compositionLocalOf { "" }

/** Where a row tells its group that it survived the filter, so an empty group can hide its name. */
private val LocalSettingsMatches = compositionLocalOf<MutableList<String>?> { null }

/**
 * Whether a row with this text belongs on screen, and registering it with its group when it does.
 * Rows call this first and return early when it is false.
 */
@Composable
internal fun settingsRowVisible(title: String, subtitle: String = ""): Boolean {
    val query = LocalSettingsQuery.current
    if (query.isBlank()) return true
    val hit = title.contains(query, ignoreCase = true) || subtitle.contains(query, ignoreCase = true)
    val matches = LocalSettingsMatches.current
    DisposableEffect(hit, title, matches) {
        if (hit) matches?.add(title)
        onDispose { if (hit) matches?.remove(title) }
    }
    return hit
}

/** What goes inside a finished download, and how much of the connection that may use. */
@Composable
private fun MetadataSettingsGroup() {
    val settings = remember { MetadataSettings() }
    var tags by remember { mutableStateOf(settings.embedTags) }
    var cover by remember { mutableStateOf(settings.embedCover) }
    var profile by remember { mutableStateOf(settings.profile) }
    var network by remember { mutableStateOf(settings.network) }
    var preserve by remember { mutableStateOf(settings.preserve) }
    var folderArt by remember { mutableStateOf(settings.folderArt) }
    SettingsGroup(DesktopStrings["md_settings", "Metadata and artwork"], Icons.Rounded.AutoFixHigh) {
        SettingsToggle(DesktopStrings["md_embed_tags", "Embed music metadata"], DesktopStrings["md_embed_tags_detail", "Writes the title, artist, album and other known details inside each download"], tags) { tags = it; settings.embedTags = it }
        SettingsToggle(DesktopStrings["md_embed_cover", "Embed cover artwork"], DesktopStrings["md_embed_cover_detail", "Puts the cover inside each download, so it shows on USB players and in other apps"], cover) { cover = it; settings.embedCover = it }
        val profileTitle = DesktopStrings["md_profile", "Artwork compatibility"]
        if (settingsRowVisible(profileTitle)) {
            Text(profileTitle, Modifier.padding(top = 13.dp), style = MaterialTheme.typography.bodyLarge)
            Text(DesktopStrings["md_profile_detail_${profile.name.lowercase()}", profile.detail], color = DesktopSecondary, style = MaterialTheme.typography.bodyMedium)
            SettingsChoice(ArtworkProfile.entries, profile, { profile = it; settings.profile = it }, Modifier.padding(vertical = 10.dp)) { DesktopStrings["md_profile_${it.name.lowercase()}", it.label] }
        }
        val networkTitle = DesktopStrings["md_network", "Metadata internet use"]
        if (settingsRowVisible(networkTitle)) {
            Text(networkTitle, Modifier.padding(top = 13.dp), style = MaterialTheme.typography.bodyLarge)
            Text(DesktopStrings["md_network_detail_${network.name.lowercase()}", network.detail], color = DesktopSecondary, style = MaterialTheme.typography.bodyMedium)
            SettingsChoice(RepairNetwork.entries, network, { network = it; settings.network = it }, Modifier.padding(vertical = 10.dp)) { DesktopStrings["md_network_${it.name.lowercase()}", it.label] }
        }
        SettingsToggle(DesktopStrings["md_preserve", "Preserve existing valid metadata"], DesktopStrings["md_preserve_detail", "Repairs only fill in what is missing or broken"], preserve) { preserve = it; settings.preserve = it }
        SettingsToggle(DesktopStrings["md_folder_art", "Export folder artwork"], DesktopStrings["md_folder_art_detail", "Repairs also save cover.jpg in folders that hold one album. A picture already there is never replaced"], folderArt) { folderArt = it; settings.folderArt = it }
        SettingsNavigationRow(DesktopStrings["md_title", "Metadata Studio"], DesktopStrings["md_open_detail", "Check and repair the tags and artwork of your music files"]) { MetadataStudioHost.studio?.showDownloads() }
    }
}

/** A settings row that opens something rather than toggling it. */
@Composable
internal fun SettingsNavigationRow(title: String, subtitle: String, onClick: () -> Unit) {
    if (!settingsRowVisible(title, subtitle)) return
    Row(
        Modifier
            .fillMaxWidth()
            .desktopRowClickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = DesktopSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(10.dp))
        Icon(
            BitChordIcons.ChevronRight,
            null,
            tint = DesktopSecondary,
            modifier = Modifier.size(18.dp),
        )
    }
}

/** A settings row whose control is a slider, with its value read out beside the title. */
/** Material's slider with the step ticks and end-stop dot taken off, as Android draws them. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DesktopBareSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    if (refinedLook()) return RefinedSlider(value, onValueChange, modifier, valueRange, steps, onValueChangeFinished)
    val colors = SliderDefaults.colors(
        thumbColor = PanelInk,
        activeTrackColor = PanelInk,
        inactiveTrackColor = PanelInk.copy(alpha = 0.24f),
    )
    Slider(
        value = value,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        valueRange = valueRange,
        steps = steps,
        colors = colors,
        track = { state ->
            SliderDefaults.Track(
                sliderState = state,
                colors = colors,
                drawStopIndicator = null,
                drawTick = { _, _ -> },
            )
        },
        modifier = modifier,
    )
}

/** The floating player left behind when the window is closed or minimized, and its look. */
@Composable
private fun DesktopMiniPlayerSettings() {
    val enabled by DesktopMiniPlayer.enabled.collectAsState()
    val style by DesktopMiniPlayer.style.collectAsState()
    SettingsToggle(
        DesktopStrings["d_mini_player", "Mini player"],
        DesktopStrings["d_mini_player_subtitle", "Closing or minimizing Brio while music plays leaves a small player on top"],
        enabled,
        DesktopMiniPlayer::setEnabled,
    )
    val title = DesktopStrings["d_mini_player_style", "Mini player look"]
    if (enabled && settingsRowVisible(title)) {
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            SettingsChoice(DesktopMiniPlayer.Style.entries, style, { DesktopMiniPlayer.setStyle(it) }, Modifier.padding(top = 8.dp)) { value -> value.label }
        }
    }
}

/** ReplayGain and Normalize volume, the phone's two ways of evening out loudness between songs. */
@Composable
internal fun DesktopVolumeLevelingSettings(localSongs: () -> List<Song>) {
    val normalize by DesktopVolumeLeveling.normalize.collectAsState()
    val mode by DesktopVolumeLeveling.replayGain.collectAsState()
    val preventClipping by DesktopVolumeLeveling.preventClipping.collectAsState()
    val title = DesktopStrings["d_replaygain", "ReplayGain"]
    AudioSetting(title, DesktopStrings["d_replaygain_subtitle", "Uses the gain tags in your own music files, ahead of Normalize volume"]) {
        SettingsChoice(
            listOf(
                DesktopVolumeLeveling.Mode.OFF to DesktopStrings["off", "Off"],
                DesktopVolumeLeveling.Mode.TRACK to DesktopStrings["d_replaygain_track", "Track"],
                DesktopVolumeLeveling.Mode.ALBUM to DesktopStrings["d_replaygain_album", "Album"],
            ),
            mode,
            DesktopVolumeLeveling::setReplayGain,
        )
    }
    if (mode != DesktopVolumeLeveling.Mode.OFF) {
        SettingsToggle(
            DesktopStrings["d_prevent_clipping", "Prevent clipping"],
            DesktopStrings["d_prevent_clipping_subtitle", "Holds the boost back when a song's peak would distort"],
            preventClipping,
            DesktopVolumeLeveling::setPreventClipping,
        )
        val preamp by DesktopVolumeLeveling.preampDb.collectAsState()
        AudioSetting("ReplayGain preamp", "Added to every song's gain. ReplayGain plays quietly on purpose, to leave room for peaks.") {
            ReleasedSlider(preamp, -15f..15f, { "%+.1f dB".format(it) }) { DesktopVolumeLeveling.setPreamp((it * 2).roundToInt() / 2f) }
        }
        val untagged by DesktopVolumeLeveling.untagged.collectAsState()
        AudioSetting("Songs without gain tags", "What to do with a song that has no ReplayGain figure of its own.") {
            SettingsChoice(DesktopVolumeLeveling.Untagged.entries, untagged, DesktopVolumeLeveling::setUntagged) { it.label }
            Text(untagged.detail, Modifier.padding(top = 8.dp), DesktopSecondary, style = MaterialTheme.typography.bodySmall)
            if (untagged == DesktopVolumeLeveling.Untagged.LOWER) {
                val lower by DesktopVolumeLeveling.untaggedDb.collectAsState()
                ReleasedSlider(lower, -15f..0f, { "%.1f dB".format(it) }) { DesktopVolumeLeveling.setUntaggedDb((it * 2).roundToInt() / 2f) }
            }
        }
    }
    SettingsToggle(
        DesktopStrings["d_normalize_volume", "Normalize volume"],
        DesktopStrings["d_normalize_volume_subtitle", "Plays every song at a similar loudness, using YouTube's figure for each"],
        normalize,
        DesktopVolumeLeveling::setNormalize,
    )
    MeasureMyMusic(localSongs)
}

/** A titled slider; the value shows on the right, and it is saved once the slider is let go. */
@Composable
private fun SettingsSlider(
    title: String,
    subtitle: String,
    value: Float,
    valueLabel: String,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
    onChange: (Float) -> Unit,
) {
    if (!settingsRowVisible(title, subtitle)) return
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(subtitle, color = DesktopSecondary, style = MaterialTheme.typography.bodyMedium)
            }
            Text(valueLabel, color = DesktopSecondary, style = MaterialTheme.typography.bodyMedium)
        }
        DesktopBareSlider(
            value = value,
            onValueChange = onChange,
            onValueChangeFinished = DesktopAppearanceSettings::saveGlass,
            valueRange = range,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
internal fun SettingsToggle(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    if (!settingsRowVisible(title, subtitle)) return
    Row(
        Modifier
            .fillMaxWidth()
            .desktopRowClickable { onCheckedChange(!checked) }
            .padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, color = DesktopSecondary, style = MaterialTheme.typography.bodyMedium, maxLines = 3)
        }
        Spacer(Modifier.width(18.dp))
        BrioSwitch(checked, onCheckedChange)
    }
}

@Composable
private fun SettingsRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)? = null,
) {
    if (!settingsRowVisible(title, subtitle)) return
    Row(
        Modifier
            .fillMaxWidth()
            .desktopRowClickable(enabled = onClick != null) { onClick?.invoke() }
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(PanelInk.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = DesktopAccent, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, color = DesktopSecondary, style = MaterialTheme.typography.bodyMedium, maxLines = 3)
        }
        if (onClick != null) {
            Spacer(Modifier.width(10.dp))
            Icon(BitChordIcons.ChevronRight, null, tint = DesktopSecondary, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun DesktopActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(modifier.clip(CircleShape).background(DesktopAccent).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = PanelPaper, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, color = PanelPaper, fontWeight = FontWeight.SemiBold)
    }
}

private fun SearchResult.key(): String = when (this) {
    is SearchResult.TopTrack -> "track:${song.videoId}"
    is SearchResult.Track -> "track:${song.videoId}"
    is SearchResult.Browse -> "browse:${item.browseId}"
}

internal fun ShelfItem.toSong(): Song {
    val parts = subtitle.split(" • ", " · ", " | ").filter(String::isNotBlank)
    // Android's InnertubeParser uses the first non-type/non-tally segment.
    val artist = parts.firstOrNull {
        !it.matches(SHELF_DURATION) &&
            it.lowercase() !in SHELF_TYPE_WORDS &&
            !it.matches(SHELF_TALLY)
    } ?: "Unknown Artist"
    return Song(
        videoId = videoId.orEmpty(),
        title = title,
        artist = artist,
        thumbnailUrl = thumbnailUrl,
        durationText = parts.firstOrNull { it.matches(SHELF_DURATION) },
        isVideo = isVideo,
    )
}

private fun String.isUnknownArtist(): Boolean =
    trim().equals("unknown", ignoreCase = true) ||
        trim().equals("unknown artist", ignoreCase = true) ||
        trim().equals("unknown artist(s)", ignoreCase = true) ||
        isBlank()

internal val SHELF_DURATION = Regex("""\d{1,2}:\d{2}(?::\d{2})?""")
private val SHELF_TALLY = Regex("[0-9,.]+\\s*(?:views?|likes?|songs?)", RegexOption.IGNORE_CASE)
private val SHELF_TYPE_WORDS = setOf("song", "video", "album", "ep", "single", "playlist", "mix")

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1_000L).coerceAtLeast(0L)
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

private fun formatCollectionDuration(totalSeconds: Long): String {
    val minutes = totalSeconds / 60L
    return if (minutes < 60L) {
        "$minutes min"
    } else {
        "${minutes / 60L} hr ${minutes % 60L} min"
    }
}

private fun formatSleepTimer(ms: Long): String = formatTime(ms)

/** "Keep playing or quit?", asked the first time the window is closed while ReChord could stay. */
@Composable
internal fun DesktopClosePrompt() {
    val asking by DesktopWindowVisibility.closePrompt.collectAsState()
    if (!asking) return
    var remember by remember { mutableStateOf(true) }
    // Asked before the app's own theme is in scope, so it brings the theme with it.
    BrioTheme {
    DesktopAlert(
        modifier = Modifier.desktopPopIn(),
        onDismissRequest = { DesktopWindowVisibility.closePrompt.value = false },
        title = { Text(DesktopStrings["d_close_prompt_title", "Keep the music playing?"]) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    DesktopStrings[
                        "d_close_prompt_body",
                        "Brio can keep playing after the window closes, in the mini player and the tray icon " +
                            "by the clock. Or quit to stop the music.",
                    ],
                )
                Row(
                    Modifier.clickable { remember = !remember },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = remember, onCheckedChange = { remember = it })
                    Text(DesktopStrings["d_remember_my_choice", "Remember my choice (change it in Settings)"])
                }
            }
        },
        confirmButton = {
            DialogAction(DesktopStrings["d_keep_playing", "Keep playing"], { DesktopWindowVisibility.answerClosePrompt(keepPlaying = true, remember = remember) }, primary = true)
        },
        dismissButton = {
            DialogAction(DesktopStrings["d_quit", "Quit"], { DesktopWindowVisibility.answerClosePrompt(keepPlaying = false, remember = remember) })
        },
    )
    }
}

/** Settings: what the window's close button does. */
@Composable
private fun DesktopCloseActionSetting() {
    val action by DesktopWindowVisibility.closeAction.collectAsState()
    val title = DesktopStrings["d_when_closing_window", "When you close the window"]
    if (!settingsRowVisible(title, "quit tray keep playing ask")) return
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        SettingsChoice(
            listOf(
                DesktopWindowVisibility.CloseAction.ASK to DesktopStrings["d_ask", "Ask"],
                DesktopWindowVisibility.CloseAction.BACKGROUND to DesktopStrings["d_keep_playing", "Keep playing"],
                DesktopWindowVisibility.CloseAction.QUIT to DesktopStrings["d_quit", "Quit"],
            ),
            action,
            DesktopWindowVisibility::setCloseAction,
        )
    }
}

/** How long a new page takes to settle in. */
private const val PAGE_IN_MS = 180

/** The update version the listener said to skip. */
private const val SKIPPED_UPDATE_KEY = "skipped_update_version"

/** A page change this soon after a key press came from the keyboard. */
private const val KEY_NAV_WINDOW_MS = 250L

/** A strong ease-out: quick to respond, soft to land. */
internal val DesktopEaseOut = androidx.compose.animation.core.CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

/** iOS-like drawer curve: moves at once and glides in, for the full-window player sheet. */
internal val DesktopEaseDrawer = androidx.compose.animation.core.CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

/** One line above the player bar while a playback problem stands; see [DesktopPlaybackState.error]. */
@Composable
private fun DesktopPlaybackNotice(message: String) {
    Text(
        message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .padding(bottom = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

/** Settings > Desktop playback: what Brio asks Windows for while music plays; see [DesktopPower]. */
@Composable
private fun PowerSettings() {
    val keepScreen by DesktopPower.keepScreenInFullScreen.collectAsState()
    val preventSleep by DesktopPower.preventSleepWhilePlaying.collectAsState()
    SettingsToggle(
        "Keep screen awake in full screen",
        "While music plays with the player filling the screen",
        keepScreen,
        DesktopPower::setKeepScreen,
    )
    SettingsToggle(
        "Keep playing when the screen turns off",
        "Stops Windows sleeping by itself while music plays. Pausing lets it sleep again",
        preventSleep,
        DesktopPower::setPreventSleep,
    )
}
