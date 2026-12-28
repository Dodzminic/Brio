package com.music.bitchord.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import com.music.bitchord.data.settings.VinylAppearance

/**
 * A player style's own vinyl and poster options, standing in for the saved ones: how a host with
 * more styles than layouts (the PC's Turntable) previews and plays each of them.
 */
data class PlayerLookOverride(
    val vinylAppearance: VinylAppearance? = null,
    val vinylFullDisc: Boolean? = null,
    val posterVisualizer: Boolean? = null,
    /** How much longer the poster's rim bars run than the phone's; a monitor needs them bolder. */
    val visualizerBoost: Float? = null,
    /** How quickly the rim follows the music; 1 is the phone's pace, less is smoother. */
    val visualizerPace: Float? = null,
    /** A style preview's rim may listen to the music that is playing, so its settings can be judged. */
    val visualizerPreview: Boolean = false,
    /** Optional desktop transport artwork, rendered in place of the poster. */
    val artworkContent: (@Composable (PlayerArtworkFrame, Modifier) -> Unit)? = null,
    /** The landscape player's cover runs edge to edge down the left side, fading into the controls. */
    val landscapeHeroArt: Boolean? = null,
    /**
     * The same look on a touch screen, asked for by Android alone: held upright the cover fills the top edge to edge at any
     * width and melts into the controls, the credits stand as on the PC, and a music video keeps the look lying down.
     */
    val uprightHeroArt: Boolean = false,
)

val LocalPlayerLookOverride = compositionLocalOf<PlayerLookOverride?> { null }
