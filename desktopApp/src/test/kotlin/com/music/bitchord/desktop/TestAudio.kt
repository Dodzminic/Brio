package com.music.bitchord.desktop

import java.nio.file.Path
import kotlin.math.PI
import kotlin.math.sin
import org.bytedeco.ffmpeg.avformat.AVFormatContext
import org.bytedeco.ffmpeg.avformat.AVIOContext
import org.bytedeco.ffmpeg.avutil.AVDictionary
import org.bytedeco.ffmpeg.global.avcodec.*
import org.bytedeco.ffmpeg.global.avformat.*
import org.bytedeco.ffmpeg.global.avutil.*
import org.bytedeco.javacpp.FloatPointer
import org.bytedeco.javacpp.ShortPointer

/** Writes a short quiet tone to a file, so tests need no music of anybody's. */
internal object TestAudio {
    fun write(file: Path, container: String, codec: String, vararg options: Pair<String, String>, seconds: Int = 2): Path {
        av_log_set_level(AV_LOG_ERROR)
        val format = AVFormatContext(null)
        ok(avformat_alloc_output_context2(format, null, container, file.toString()))
        val encoder = avcodec_find_encoder_by_name(if (codec == "mp3") "libmp3lame" else codec)
        checkNotNull(encoder) { "no $codec encoder" }
        val context = avcodec_alloc_context3(encoder)
        val pcm = codec.startsWith("pcm_")
        val floats = codec != "flac" && codec != "alac" && codec != "libopus" && !pcm
        val rate = if (codec == "libopus") 48_000 else RATE
        context.sample_fmt(if (floats) AV_SAMPLE_FMT_FLTP else if (codec == "alac" || codec == "wavpack") AV_SAMPLE_FMT_S16P else AV_SAMPLE_FMT_S16)
        context.sample_rate(rate)
        av_channel_layout_default(context.ch_layout(), if (codec == "vorbis") 2 else 1)
        if (codec == "vorbis") context.strict_std_compliance(FF_COMPLIANCE_EXPERIMENTAL)
        if (floats || codec == "libopus") context.bit_rate(128_000)
        if (format.oformat().flags() and AVFMT_GLOBALHEADER != 0) context.flags(context.flags() or AV_CODEC_FLAG_GLOBAL_HEADER)
        ok(avcodec_open2(context, encoder, null as AVDictionary?))
        val stream = avformat_new_stream(format, null)
        ok(avcodec_parameters_from_context(stream.codecpar(), context))
        stream.time_base(context.time_base())
        val io = AVIOContext(null)
        ok(avio_open(io, file.toString(), AVIO_FLAG_WRITE))
        format.pb(io)
        val settings = AVDictionary(null)
        options.forEach { (name, value) -> av_dict_set(settings, name, value, 0) }
        ok(avformat_write_header(format, settings))

        val packet = av_packet_alloc()
        fun drain() {
            while (avcodec_receive_packet(context, packet) >= 0) {
                av_packet_rescale_ts(packet, context.time_base(), stream.time_base())
                packet.stream_index(stream.index())
                ok(av_interleaved_write_frame(format, packet))
            }
        }
        val size = context.frame_size().takeIf { it > 0 } ?: 1024
        for (start in 0 until rate * seconds step size) {
            val frame = av_frame_alloc()
            // The last block is short, as a real song's is.
            val length = minOf(size, rate * seconds - start)
            frame.nb_samples(length)
            frame.format(context.sample_fmt())
            frame.sample_rate(rate)
            av_channel_layout_copy(frame.ch_layout(), context.ch_layout())
            ok(av_frame_get_buffer(frame, 0))
            repeat(length) { at ->
                val level = 0.2 * sin(2 * PI * 440 * (start + at) / rate)
                if (floats) repeat(context.ch_layout().nb_channels()) { side -> FloatPointer(frame.data(side)).put(at.toLong(), level.toFloat()) }
                else ShortPointer(frame.data(0)).put(at.toLong(), (level * Short.MAX_VALUE).toInt().toShort())
            }
            frame.pts(start.toLong())
            ok(avcodec_send_frame(context, frame))
            drain()
            av_frame_free(frame)
        }
        avcodec_send_frame(context, null)
        drain()
        ok(av_write_trailer(format))
        avio_closep(io)
        av_packet_free(packet)
        avcodec_free_context(context)
        avformat_free_context(format)
        return file
    }

    private fun ok(result: Int) = check(result >= 0) { "FFmpeg said $result" }

    private const val RATE = 44_100
}
