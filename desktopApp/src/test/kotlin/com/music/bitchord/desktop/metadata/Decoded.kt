package com.music.bitchord.desktop.metadata

import java.nio.file.Path
import org.bytedeco.ffmpeg.avformat.AVFormatContext
import org.bytedeco.ffmpeg.avutil.AVDictionary
import org.bytedeco.ffmpeg.global.avcodec.*
import org.bytedeco.ffmpeg.global.avformat.*
import org.bytedeco.ffmpeg.global.avutil.*

/** Every sample of [file] as it comes out of the decoder. */
internal fun decoded(file: Path): ByteArray {
    val input = AVFormatContext(null)
    check(avformat_open_input(input, file.toString(), null, null as AVDictionary?) >= 0)
    avformat_find_stream_info(input, null as AVDictionary?)
    val index = (0 until input.nb_streams()).first { input.streams(it).codecpar().codec_type() == AVMEDIA_TYPE_AUDIO }
    val about = input.streams(index).codecpar()
    val decoder = avcodec_find_decoder(about.codec_id())
    val context = avcodec_alloc_context3(decoder)
    avcodec_parameters_to_context(context, about)
    check(avcodec_open2(context, decoder, null as AVDictionary?) >= 0)
    val packet = av_packet_alloc()
    val frame = av_frame_alloc()
    val out = java.io.ByteArrayOutputStream()
    fun drain() {
        while (avcodec_receive_frame(context, frame) >= 0) {
            val each = av_get_bytes_per_sample(frame.format())
            val planar = av_sample_fmt_is_planar(frame.format()) != 0
            val channels = frame.ch_layout().nb_channels()
            repeat(if (planar) channels else 1) { plane ->
                val size = frame.nb_samples() * each * if (planar) 1 else channels
                out.write(ByteArray(size).also { frame.data(plane).position(0).get(it) })
            }
        }
    }
    while (av_read_frame(input, packet) >= 0) {
        if (packet.stream_index() == index) { avcodec_send_packet(context, packet); drain() }
        av_packet_unref(packet)
    }
    avcodec_send_packet(context, null)
    drain()
    av_frame_free(frame); av_packet_free(packet); avcodec_free_context(context); avformat_close_input(input)
    check(out.size() > 0) { "nothing decoded" }
    return out.toByteArray()
}
