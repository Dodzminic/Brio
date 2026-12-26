package com.music.bitchord.desktop.connect

import com.music.bitchord.desktop.DesktopAudioDecoder
import com.music.bitchord.desktop.DesktopPcmFormat
import com.music.bitchord.desktop.DesktopStream
import com.music.bitchord.desktop.DesktopStreamFormat
import com.music.bitchord.desktop.DesktopTrackLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import java.util.concurrent.ConcurrentHashMap

/**
 * Opens a stream to see what it really is before anything is upgraded to it. This settles the codec,
 * bit depth and sample rate of the file, and nothing about the recording it was made from.
 */
internal object FormatCheck {
    private val opening = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Sources that sent something lossy as lossless since Brio started; their word no longer counts. */
    private val untrue = ConcurrentHashMap.newKeySet<String>()

    fun believed(stream: DesktopStream) = stream.format.isLossless && stream.sourceId !in untrue

    /** Compares what [stream] was said to be with what the decoder found. */
    fun note(stream: DesktopStream, measured: DesktopStreamFormat?) {
        if (measured?.codec == null || stream.isDolbyAtmos || !stream.format.isLossless || measured.isLossless) return
        val source = stream.sourceId ?: return
        if (untrue.add(source)) DesktopTrackLog.log("a source sent ${measured.summary} as ${stream.format.summary}; its lossless claims no longer count")
    }

    fun forget(sourceId: String) { untrue.remove(sourceId) }

    /** [stream] with its measured format, or null when it will not open or is not the lossless file it claimed to be. */
    suspend fun verified(stream: DesktopStream): DesktopStream? {
        // Its own scope: whoever asked may stop waiting, but an open that has begun still closes itself.
        val measured = opening.async {
            val decoder = DesktopAudioDecoder()
            try {
                decoder.open(
                    url = stream.url, headers = stream.headers, requested = DesktopPcmFormat(44_100, 2, bytesPerSample = 4, isFloat = true),
                    windowed = stream.windowedReads, transport = stream.transport,
                ).getOrNull()?.let { decoder.measuredFormat }
            } finally {
                decoder.close()
            }
        }.await() ?: return null
        note(stream, measured)
        return when {
            // The decoder names the carrier, not the immersive mix inside it.
            stream.isDolbyAtmos -> stream
            stream.format.isLossless && !measured.isLossless -> null
            else -> stream.copy(format = measured)
        }
    }
}
