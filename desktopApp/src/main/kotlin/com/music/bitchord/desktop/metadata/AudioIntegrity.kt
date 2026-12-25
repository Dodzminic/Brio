package com.music.bitchord.desktop.metadata

import java.io.RandomAccessFile
import java.nio.file.Path
import java.security.MessageDigest
import org.bytedeco.ffmpeg.avformat.AVFormatContext
import org.bytedeco.ffmpeg.avformat.AVIOContext
import org.bytedeco.ffmpeg.avutil.AVDictionary
import org.bytedeco.ffmpeg.global.avcodec.av_packet_alloc
import org.bytedeco.ffmpeg.global.avcodec.av_packet_free
import org.bytedeco.ffmpeg.global.avcodec.av_packet_rescale_ts
import org.bytedeco.ffmpeg.global.avcodec.av_packet_unref
import org.bytedeco.ffmpeg.global.avcodec.avcodec_get_name
import org.bytedeco.ffmpeg.global.avcodec.avcodec_parameters_copy
import org.bytedeco.ffmpeg.global.avformat.AVIO_FLAG_WRITE
import org.bytedeco.ffmpeg.global.avformat.av_interleaved_write_frame
import org.bytedeco.ffmpeg.global.avformat.av_read_frame
import org.bytedeco.ffmpeg.global.avformat.av_write_trailer
import org.bytedeco.ffmpeg.global.avformat.avformat_alloc_output_context2
import org.bytedeco.ffmpeg.global.avformat.avformat_close_input
import org.bytedeco.ffmpeg.global.avformat.avformat_find_stream_info
import org.bytedeco.ffmpeg.global.avformat.avformat_free_context
import org.bytedeco.ffmpeg.global.avformat.avformat_new_stream
import org.bytedeco.ffmpeg.global.avformat.avformat_open_input
import org.bytedeco.ffmpeg.global.avformat.avformat_write_header
import org.bytedeco.ffmpeg.global.avformat.avio_closep
import org.bytedeco.ffmpeg.global.avformat.avio_open
import org.bytedeco.ffmpeg.global.avutil.AVMEDIA_TYPE_AUDIO
import org.bytedeco.ffmpeg.global.avutil.AV_LOG_ERROR
import org.bytedeco.ffmpeg.global.avutil.av_log_set_level

/**
 * What must be the same before and after a file's tags change: every packet of sound in order, and
 * how it is to be played. FFmpeg tells it, so it does not rest on Brio's own reading of the file.
 */
internal data class AudioIdentity(
    val packets: Long,
    val fingerprint: String,
    val codec: String,
    val sampleRate: Int,
    val bits: Int,
    val channels: Int,
    val setup: String,
    /** The sum of what each packet says it lasts, in the stream's own ticks. */
    val length: Long,
    /** The same in seconds, or 0 when the packets do not say. */
    val seconds: Double = 0.0,
) {
    /** The same sound in another container: the ticks and the setup bytes are the container's business. */
    fun sameSound(other: AudioIdentity) = packets == other.packets && fingerprint == other.fingerprint && codec == other.codec && channels == other.channels

    companion object {
        /** Only the first [most] packets where that is enough to tell two files apart. */
        fun of(file: Path, cancelled: () -> Boolean = { false }, most: Long = Long.MAX_VALUE): AudioIdentity {
            av_log_set_level(AV_LOG_ERROR)
            val context = AVFormatContext(null)
            check(avformat_open_input(context, file.toString(), null, null as AVDictionary?) >= 0) { "FFmpeg could not open it" }
            val packet = av_packet_alloc()
            try {
                avformat_find_stream_info(context, null as AVDictionary?)
                val audio = (0 until context.nb_streams()).firstOrNull { context.streams(it).codecpar().codec_type() == AVMEDIA_TYPE_AUDIO } ?: error("no sound was found in it")
                val about = context.streams(audio).codecpar()
                val setup = ByteArray(about.extradata_size()).also { if (it.isNotEmpty()) about.extradata().position(0).get(it) }
                val digest = MessageDigest.getInstance("SHA-256")
                var count = 0L
                var length = 0L
                var bytes = ByteArray(1 shl 16)
                while (count < most && av_read_frame(context, packet) >= 0) {
                    if (packet.stream_index() == audio && packet.size() > 0) {
                        val size = packet.size()
                        if (bytes.size < size) bytes = ByteArray(size)
                        packet.data().position(0).get(bytes, 0, size)
                        digest.update(bytes, 0, size)
                        count++
                        length += packet.duration()
                    }
                    av_packet_unref(packet)
                    if (count % 256 == 0L && cancelled()) throw java.util.concurrent.CancellationException()
                }
                check(count > 0) { "no sound was found in it" }
                return AudioIdentity(
                    count, digest.digest().hex(), avcodec_get_name(about.codec_id())?.string.orEmpty(), about.sample_rate(),
                    maxOf(about.bits_per_raw_sample(), about.bits_per_coded_sample()), about.ch_layout().nb_channels(), MessageDigest.getInstance("SHA-256").digest(setup).hex(), length,
                    context.streams(audio).time_base().let { if (it.den() == 0) 0.0 else length.toDouble() * it.num() / it.den() },
                )
            } finally {
                av_packet_free(packet)
                avformat_close_input(context)
            }
        }

        /** The bytes that are the sound, by the file's own layout: a second check, made without FFmpeg. */
        fun payload(file: Path, format: TagFormat): String = RandomAccessFile(file.toFile(), "r").use { source ->
            MessageDigest.getInstance("SHA-256").also { format.sound(source, it) }.digest().hex()
        }
    }
}

internal fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

/**
 * Moves the Opus sound of a WebM into an Ogg file, which can hold a cover. Every packet is copied as
 * it is, nothing is decoded; false, with nothing left behind, when the file holds something else.
 */
internal fun opusToOgg(from: Path, to: Path): Boolean {
    val before = AudioIdentity.of(from)
    if (before.codec != "opus") return false
    val input = AVFormatContext(null)
    check(avformat_open_input(input, from.toString(), null, null as AVDictionary?) >= 0) { "FFmpeg could not open it" }
    val output = AVFormatContext(null)
    val packet = av_packet_alloc()
    val io = AVIOContext(null)
    var done = false
    fun ok(result: Int) = check(result >= 0) { "FFmpeg said $result" }
    try {
        avformat_find_stream_info(input, null as AVDictionary?)
        val audio = (0 until input.nb_streams()).first { input.streams(it).codecpar().codec_type() == AVMEDIA_TYPE_AUDIO }
        val source = input.streams(audio)
        ok(avformat_alloc_output_context2(output, null, "opus", to.toString()))
        val stream = avformat_new_stream(output, null)
        ok(avcodec_parameters_copy(stream.codecpar(), source.codecpar()))
        stream.codecpar().codec_tag(0)
        stream.time_base(source.time_base())
        ok(avio_open(io, to.toString(), AVIO_FLAG_WRITE))
        output.pb(io)
        ok(avformat_write_header(output, null as AVDictionary?))
        while (av_read_frame(input, packet) >= 0) {
            if (packet.stream_index() == audio) {
                av_packet_rescale_ts(packet, source.time_base(), stream.time_base())
                packet.stream_index(0)
                packet.pos(-1)
                ok(av_interleaved_write_frame(output, packet))
            }
            av_packet_unref(packet)
        }
        ok(av_write_trailer(output))
        done = true
    } finally {
        av_packet_free(packet)
        avformat_close_input(input)
        if (!io.isNull) avio_closep(io)
        if (!output.isNull) avformat_free_context(output)
        if (!done) java.nio.file.Files.deleteIfExists(to)
    }
    if (AudioIdentity.of(to).sameSound(before)) return true
    java.nio.file.Files.deleteIfExists(to)
    error("the sound did not come out the same")
}
