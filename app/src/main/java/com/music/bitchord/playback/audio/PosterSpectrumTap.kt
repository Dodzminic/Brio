package com.music.bitchord.playback.audio

import com.music.bitchord.looks.BrioSpectrum

/** The effects chain's way to [BrioSpectrum]. It only reads: the samples stay as they are, bit-perfect output included. */
object PosterSpectrumTap {
    const val BAND_COUNT = BrioSpectrum.BAND_COUNT
    var active by BrioSpectrum::active
    var autoSyncActive by BrioSpectrum::autoSyncActive
    fun observe(block: AudioBlock, sampleRate: Int) = BrioSpectrum.observe(block.samples, block.frameCount * block.channelCount, block.channelCount, sampleRate)
    fun read(out: FloatArray): Boolean = BrioSpectrum.read(out)
    fun readVocalEnergy(): Float = BrioSpectrum.readVocalEnergy()
}
