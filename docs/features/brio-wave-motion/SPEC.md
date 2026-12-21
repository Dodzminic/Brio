PROJECT: BRIO
FEATURE: BRIO Wave Motion
SCOPE: Application-wide audio quality iconography,
loading feedback, and animated quality transitions.

==================================================
1. PRIMARY OBJECTIVE
==================================================

Implement a premium, refined, animated audio quality indicator
system for BRIO called BRIO Wave Motion.

BRIO is a desktop music player focused on premium listening
experiences, high-fidelity audio, and thoughtfully designed
analog and digital interfaces.

The objective is to transform the existing audio quality
indicators into a distinctive BRIO visual identity.

The result should feel like a carefully engineered premium
desktop application, combining refined software design with
the visual character of high-end audio equipment.

Prioritize:

- Minimalism.
- Luxurious detailing.
- Smooth animations.
- Precision.
- Consistency.
- Excellent performance.
- Accurate audio quality reporting.

Do not introduce unnecessary interface clutter.

Use my supplied reference images as the approved visual
direction for the icon shapes and motion sequences.

==================================================
2. APPROVED AUDIO QUALITY ICONS
==================================================

Create three distinct but visually related icons.

A. OPUS

Design:
- One continuous sinusoidal waveform.
- Smooth, rounded stroke ends.
- Balanced proportions.
- Minimalist and easily recognizable.

B. LOSSLESS

Design:
- Three intertwined sinusoidal waveform paths.
- Preserve the existing recognizable Lossless waveform motif.
- Consistent stroke thickness and flowing curves.
- No additional decorative elements.

C. HI-RES LOSSLESS

Design:
- Use the same three intertwined waveform paths as Lossless.
- Place small uppercase HI lettering in the lower-left
  negative space of the waveform.
- Place small uppercase RES lettering in the upper-right
  negative space of the waveform.
- Integrate the lettering naturally into the overall symbol.
- Use precise, clean typography.
- Avoid overlap between lettering and waveform paths.

IMPORTANT:

The supplied Hi-Res Lossless reference is the final approved
design.

Do not add:
- Corner brackets.
- Diamonds.
- Crowns.
- Sparkles.
- Extra waveform tails.
- Unnecessary borders.
- Random decorative details.

Maintain the approved design across all animation states.

==================================================
3. VECTOR ICON IMPLEMENTATION
==================================================

Inspect BRIO's existing Kotlin/JVM desktop UI architecture.

Implement the icons using lightweight native vector paths
or the existing native drawing system.

Do not use:
- Raster PNGs as the primary icon implementation.
- Animated GIFs.
- Video-based animations.
- Heavy third-party animation frameworks.
- Embedded browser rendering for these icons.

Create a reusable component, preferably following a naming
convention such as:

AudioQualityIndicator
AudioQualityIcon
AudioQualityMotion

Adapt these names to the existing project architecture.

Requirements:

- Resolution-independent rendering.
- Consistent optical weight.
- Sharp rendering at different display scales.
- Smooth path interpolation.
- Rounded stroke caps.
- Correct baseline alignment.
- Stable component dimensions.
- No adjacent text movement during animation.

Test the icons at actual desktop UI sizes, including
16px, 20px, 24px, and larger Now Playing sizes.

For very small Hi-Res indicators, adjust the lettering
and optical proportions as necessary for readability.

Do not distort the approved visual identity.

==================================================
4. COLOR SYSTEM — BRUSHED PLATINUM
==================================================

Replace the temporary lavender highlight from the reference
images with a premium metallic silver color palette.

Use the following colors as the initial design tokens:

Satin Silver:
#B8BDC5

Polished Platinum:
#E8ECF1

Pearl White:
#F8FAFC

Cool Steel:
#98A6B8

Titanium Silver:
#A6AFBC

Graphite:
#454B54

The default resting icon should have a soft silver appearance.

During animation, a refined platinum highlight should travel
through the waveform, creating the impression of light
moving across polished metal.

The highlight should feature:

- Soft steel-colored edges.
- A brighter pearl-white center.
- Smooth gradient interpolation.
- Controlled brightness.
- A gentle return to the resting color.

Do not create an exaggerated chrome effect.

Avoid:
- Neon colors.
- Rainbow gradients.
- Constant glowing.
- Strong bloom.
- Excessive reflections.
- Glitter.
- Large shadows.

The result should remain clean and monochromatic.

THEME ADAPTATION

Ensure the color system works with:

- Original BRIO appearance.
- BRIO Studio.
- Dark appearance.
- Light appearance.
- Frosted wallpaper.
- Liquid Glass appearance.
- Album-derived backgrounds.
- Hardware skins.

For light backgrounds, use appropriate darker graphite
variants and adjusted highlights to maintain contrast.

Preserve BRIO's existing appearance preferences.

Colors should be centralized in the existing theme or
design-token architecture instead of hardcoded separately
throughout the application.

==================================================
5. BRIO WAVE MOTION
==================================================

Implement recurring decorative animations while music
is actively playing.

DEFAULT SETTINGS:

Animation style: Subtle
Animation interval: Every 5 seconds

Each audio quality must have its own recognizable motion.

The animations should start with the resting icon,
perform the motion, and return to the exact same
resting appearance.

They must not imply a change in audio quality.

--------------------------------------------------
5A. OPUS — GENTLE FLOW
--------------------------------------------------

Duration: 800 milliseconds.

Sequence:

1. Display the resting single waveform.
2. Introduce a subtle platinum highlight on the left.
3. Allow the highlight to travel through the ascending
   and descending curves.
4. Introduce a minimal flowing deformation if it improves
   the natural appearance.
5. Fade the highlight at the right edge.
6. Return to the original resting waveform.

The motion should feel like a gentle, continuous flow.

--------------------------------------------------
5B. LOSSLESS — HARMONIC FLOW
--------------------------------------------------

Duration: 1,000 milliseconds.

Sequence:

1. Display the resting three intertwined waveform paths.
2. Introduce a platinum highlight on the first waveform.
3. Allow the second and third waveforms to follow with
   a subtle staggered delay.
4. Produce a graceful synchronized harmonic movement.
5. Allow the highlight to travel toward the right.
6. Return all three waveforms to their original geometry
   and resting color.

The three waveforms must remain visually interconnected.

Do not make them appear disconnected or chaotic.

--------------------------------------------------
5C. HI-RES LOSSLESS — PRECISION FLOW
--------------------------------------------------

Duration: 1,200 milliseconds.

Sequence:

1. Display the resting triple waveform with HI and RES.
2. Gradually illuminate the HI lettering.
3. Introduce a pearl-white traveling highlight into the
   intertwined waveform.
4. Move the highlight smoothly through all three curves.
5. Fade the waveform highlight toward the right.
6. Briefly illuminate the RES lettering with a refined
   platinum finish.
7. Return the entire icon to its original resting color.

HI and RES must remain visible throughout the sequence.

Do not repeatedly hide the letters.

The effect should feel precise, elegant, and luxurious.

==================================================
6. INITIAL LOADING AND BUFFERING
==================================================

Implement clear loading feedback when starting a track.

If no stream has been confirmed:

- Display a small circular loading indicator.
- Display Loading or Buffering where appropriate.
- Do not display an unconfirmed audio quality.

LOADING MOTION:

- Thin circular stroke.
- Smooth, rounded endpoints.
- Titanium silver base.
- Platinum moving highlight.
- Approximately 900ms per rotation.
- Use an indeterminate indicator when progress is unknown.

When playback successfully begins:

- Fade out the loading indicator.
- Reveal the actual confirmed quality icon.
- Introduce the corresponding waveform smoothly.
- Settle into its resting appearance.

Do not create excessive loading overlays.

For an established stream that temporarily buffers,
preserve its confirmed quality and show a separate
buffering indicator where appropriate.

==================================================
7. SEAMLESS AUDIO QUALITY UPGRADES
==================================================

Integrate the visual system with BRIO's existing audio
quality upgrade mechanism.

Do not redesign the existing audio engine merely to
implement a visual feature.

While a better stream is being prepared:

- Continue displaying the currently playing quality.
- Display a separate, understated progress indicator.
- Preserve existing playback.
- Do not prematurely show the requested higher quality.

Example:

[Opus waveform] Opus   [Small spinner]

The spinner may have a tooltip indicating that a higher
quality stream is being prepared.

Only begin the quality transformation when the playback
engine confirms that the replacement stream is actively
being used.

--------------------------------------------------
7A. OPUS TO LOSSLESS
--------------------------------------------------

Suggested duration: 650–800ms.

1. Preserve the single waveform's center alignment.
2. Smoothly reveal two additional intertwined paths.
3. Transform the icon into the approved Lossless symbol.
4. Transition the quality label.
5. Introduce a brief platinum confirmation highlight.
6. Settle into the normal Lossless appearance.

--------------------------------------------------
7B. LOSSLESS TO HI-RES LOSSLESS
--------------------------------------------------

Suggested duration: 650–800ms.

1. Preserve the triple waveform.
2. Reveal HI toward the lower-left negative space.
3. Reveal RES toward the upper-right negative space.
4. Transition the label to Hi-Res Lossless.
5. Pass a subtle platinum highlight across the symbol.
6. Settle into the approved Hi-Res appearance.

--------------------------------------------------
7C. OPUS DIRECTLY TO HI-RES LOSSLESS
--------------------------------------------------

Support direct transitions.

1. Transform the single waveform into three intertwined
   waveform paths.
2. Reveal HI and RES.
3. Display the confirmed Hi-Res Lossless label.
4. Briefly highlight the completed symbol.
5. Return to rest.

Do not falsely display Lossless as an intermediate active
quality if the audio engine did not actually play that tier.

--------------------------------------------------
7D. DOWNGRADE AND FALLBACK
--------------------------------------------------

Support all valid reverse transitions:

- Hi-Res Lossless to Lossless.
- Hi-Res Lossless to Opus.
- Lossless to Opus.

Reverse the relevant waveform transformation naturally.

When transitioning away from Hi-Res, fade the HI and RES
lettering gracefully.

Use a neutral animation without celebratory highlights.

Do not make fallback appear like an error unless playback
has actually encountered an error.

If a stream upgrade fails before switching:

- Remove the preparation indicator.
- Retain the currently playing quality.
- Continue playback when possible.
- Do not animate a successful upgrade.

==================================================
8. ANIMATION STATE MANAGEMENT
==================================================

Implement reliable animation state handling using the
existing application architecture.

Suggested conceptual states:

- Idle
- Loading
- Buffering
- Playing
- PreparingUpgrade
- ConfirmedUpgrade
- ConfirmedDowngrade
- Paused
- Error

Animation priority:

1. Loading, buffering, and error feedback.
2. Confirmed quality transformations.
3. Recurring Wave Motion decorations.
4. Static resting appearance.

Prevent conflicting animations.

If an upgrade begins during a decorative animation,
gracefully finish or cancel the decorative animation.

If the track changes rapidly:

- Cancel obsolete animation jobs.
- Cancel obsolete UI preparation states.
- Prevent stale quality indicators.
- Use the current track and playback state as the
  source of truth.

Never allow animation completion to control playback timing.

==================================================
9. APPLICATION-WIDE INTEGRATION
==================================================

Audit every location where BRIO currently displays
audio quality indicators.

Integrate the reusable component wherever appropriate:

- Main dashboard mini player.
- Full-screen Now Playing.
- Original BRIO appearance.
- BRIO Studio.
- Classic player.
- Modern player.
- Vinyl.
- Poster.
- Pulse.
- Cassette.
- Reel-to-Reel.
- Turntable.
- Hardware Mode.
- Cassette Deck.
- Boombox.
- Audio Pipeline.
- Relevant playback information panels.

Preserve the unique visual character of each player.

Hardware Mode should adopt the new icon naturally within
the existing machine display rather than introducing a
separate floating software badge where it does not belong.

Static library and track-quality indicators may use the
same vector icon family, but should not run recurring
animations simultaneously.

Only actively playing quality indicators should receive
Wave Motion.

Ensure there is no unnecessary duplication of indicators
within a single player layout.

==================================================
10. SETTINGS AND PERSONALIZATION
==================================================

Add the following settings in the appropriate existing
Appearance section.

Audio Quality Indicators

Animation:

- Off
- Subtle (Default)
- Expressive

Animation Interval:

- 3 seconds
- 5 seconds (Default)
- 10 seconds

Highlight Finish:

- Brushed Platinum (Default)
- Album Adaptive
- Monochrome

BEHAVIOR

Off:
- Static icons.
- Loading and necessary status feedback remain functional.

Subtle:
- Restrained traveling metallic highlight.
- Minimal waveform movement.
- Recommended default experience.

Expressive:
- Slightly more visible flowing waveform motion.
- Stronger but controlled highlight.
- Never excessive or distracting.

Brushed Platinum:
- Use the approved metallic silver palette.

Album Adaptive:
- Adapt the traveling highlight to the active album palette.
- Preserve sufficient contrast.

Monochrome:
- Use the current foreground color with brightness variation.

Persist these settings after restarting BRIO.

Do not reset existing appearance preferences.

==================================================
11. PERFORMANCE AND ACCESSIBILITY
==================================================

BRIO has users with lower-end laptops and integrated GPUs.

Performance is a major requirement.

Implement lightweight native rendering.

Target smooth animations on capable hardware without
creating unnecessary continuous UI work.

Requirements:

- Do not recompose the entire player for each frame.
- Isolate animation updates to the relevant component.
- Stop decorative rendering when animations finish.
- Suspend recurring animations when minimized.
- Suspend recurring animations when not visible.
- Keep icons static while paused.
- Respect existing Performance Mode.
- Respect reduced-motion preferences where available.
- Avoid resource leaks and overlapping animation jobs.
- Avoid per-frame allocation of unnecessary objects.

Use lightweight fades or static icons on lower-performance
configurations.

Do not rely on expensive blur or GPU effects for these icons.

Maintain readable labels and accessible descriptions.

Do not communicate quality exclusively through color.

==================================================
12. AUDIO ACCURACY AND PLAYBACK SAFETY
==================================================

THIS SECTION IS CRITICAL.

BRIO Wave Motion is strictly a visual feature.

Do not modify:

- Audio samples.
- Source decoding.
- Sample rates.
- Bit depth.
- ReplayGain behavior.
- Equalizer behavior.
- DSP.
- Volume.
- Output device selection.
- WASAPI Exclusive.
- Bit-perfect output.
- Existing seamless upgrade protections.

Do not introduce sound effects for these animations.

Do not delay playback to synchronize with the visuals.

Do not add audio fades, crossfades, or resampling merely
to accompany the icon animation.

Use the actual confirmed playback information as the
single source of truth for displayed quality.

Never label a stream Lossless or Hi-Res Lossless solely
because that quality was requested.

Preserve accurate existing codec, bitrate, sample rate,
bit-depth, and audio pipeline information.

Remember that source quality and bit-perfect output
are separate concepts.

Never imply bit-perfect playback through these icons.

==================================================
13. DEVELOPMENT PHASES
==================================================

PHASE 1 — AUDIT

Inspect:

- Existing audio quality components.
- Current playback quality state.
- Seamless upgrade events.
- Appearance and theme architecture.
- Existing animation utilities.
- Performance Mode integration.

Report findings and proposed implementation files.

Do not introduce unrelated architecture changes.

STOP FOR MY APPROVAL.

PHASE 2 — STATIC ICONS

Implement:

- Opus vector icon.
- Lossless vector icon.
- Hi-Res Lossless vector icon.
- Brushed Platinum design tokens.
- Light and dark appearance variants.

Show actual rendered screenshots at several icon sizes.

Verify against my approved reference images.

STOP FOR MY APPROVAL.

PHASE 3 — WAVE MOTION

Implement:

- Gentle Flow.
- Harmonic Flow.
- Precision Flow.
- Recurring 5-second interval.
- Subtle and Expressive modes.

Show working visual previews of all three animations.

STOP FOR MY APPROVAL.

PHASE 4 — LOADING AND QUALITY TRANSITIONS

Implement:

- Initial loading.
- Buffering feedback.
- Preparation indicators.
- Upgrade animations.
- Direct quality transitions.
- Downgrade animations.
- Failed-upgrade recovery.

Test these states without disrupting the existing audio
pipeline.

Show working previews.

STOP FOR MY APPROVAL.

PHASE 5 — APPLICATION-WIDE INTEGRATION

Integrate the approved components throughout BRIO.

Verify all supported appearances and relevant player skins.

Implement and persist settings.

Ensure the original BRIO appearance remains supported.

STOP FOR MY APPROVAL.

PHASE 6 — FINAL QUALITY ASSURANCE

Perform regression, appearance, playback, and performance
testing.

Prepare a concise final implementation report.

Do not publish or create a public release until I approve.

==================================================
14. REQUIRED TESTING
==================================================

Test:

- Initial online playback.
- Initial local playback.
- Slow internet buffering.
- Opus playback.
- Lossless playback.
- Hi-Res Lossless playback.
- Opus to Lossless upgrade.
- Opus directly to Hi-Res upgrade.
- Lossless to Hi-Res upgrade.
- Failed upgrade.
- Quality fallback.
- Rapid Next and Previous actions.
- Seeking.
- Pause and resume.
- Minimize and restore.
- Output device changes.
- WASAPI Exclusive.
- Theme changes during animation.
- Player skin changes.
- Album artwork changes.
- Performance Mode.
- High-DPI display scaling.
- Application restart and settings persistence.

Simulate difficult states where necessary, but clearly
distinguish simulated tests from real streaming tests.

Do not claim a test passed unless it was actually performed.

==================================================
15. FINAL ACCEPTANCE CRITERIA
==================================================

The final feature must:

- Match my approved reference iconography.
- Feature refined Brushed Platinum motion.
- Preserve BRIO's existing visual identity.
- Feel smooth and premium.
- Accurately communicate actual playback quality.
- Remain readable at small interface sizes.
- Work throughout existing appearances and supported skins.
- Remain lightweight.
- Preserve current audio playback behavior.
- Avoid additional audio stutters or quality-upgrade issues.
- Respect user animation preferences.
- Preserve the original BRIO experience.

Do not introduce unrelated features or redesign existing
layouts as part of this task.

Work carefully and incrementally.

Each development phase requires my approval before
proceeding to the next phase.

Begin with Phase 1.
