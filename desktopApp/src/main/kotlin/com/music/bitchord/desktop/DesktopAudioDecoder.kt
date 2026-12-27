package com.music.bitchord.desktop

import org.bytedeco.ffmpeg.avcodec.AVCodecContext
import org.bytedeco.ffmpeg.avcodec.AVPacket
import org.bytedeco.ffmpeg.avformat.AVFormatContext
import org.bytedeco.ffmpeg.avformat.AVInputFormat
import org.bytedeco.ffmpeg.avutil.AVChannelLayout
import org.bytedeco.ffmpeg.avutil.AVDictionary
import org.bytedeco.ffmpeg.avutil.AVFrame
import org.bytedeco.ffmpeg.global.avcodec.av_packet_alloc
import org.bytedeco.ffmpeg.global.avcodec.av_packet_free
import org.bytedeco.ffmpeg.global.avcodec.av_packet_unref
import org.bytedeco.ffmpeg.global.avcodec.avcodec_alloc_context3
import org.bytedeco.ffmpeg.global.avcodec.AVDISCARD_ALL
import org.bytedeco.ffmpeg.global.avcodec.avcodec_find_decoder
import org.bytedeco.ffmpeg.global.avcodec.avcodec_get_name
import org.bytedeco.ffmpeg.global.avcodec.avcodec_flush_buffers
import org.bytedeco.ffmpeg.global.avcodec.avcodec_free_context
import org.bytedeco.ffmpeg.global.avcodec.avcodec_open2
import org.bytedeco.ffmpeg.global.avcodec.avcodec_parameters_to_context
import org.bytedeco.ffmpeg.global.avcodec.avcodec_receive_frame
import org.bytedeco.ffmpeg.global.avcodec.avcodec_send_packet
import org.bytedeco.ffmpeg.global.avformat.AVSEEK_FLAG_BACKWARD
import org.bytedeco.ffmpeg.global.avformat.av_find_best_stream
import org.bytedeco.ffmpeg.global.avformat.av_find_input_format
import org.bytedeco.ffmpeg.global.avformat.av_read_frame
import org.bytedeco.ffmpeg.global.avformat.av_seek_frame
import org.bytedeco.ffmpeg.global.avformat.avformat_close_input
import org.bytedeco.ffmpeg.global.avformat.avformat_find_stream_info
import org.bytedeco.ffmpeg.global.avformat.avformat_network_init
import org.bytedeco.ffmpeg.global.avformat.avformat_open_input
import org.bytedeco.ffmpeg.global.avutil.AVERROR_EOF
import org.bytedeco.ffmpeg.global.avutil.AVMEDIA_TYPE_AUDIO
import org.bytedeco.ffmpeg.global.avutil.AV_LOG_ERROR
import org.bytedeco.ffmpeg.global.avutil.AV_NOPTS_VALUE
import org.bytedeco.ffmpeg.global.avutil.AV_SAMPLE_FMT_FLT
import org.bytedeco.ffmpeg.global.avutil.AV_SAMPLE_FMT_S16
import org.bytedeco.ffmpeg.global.avutil.AV_SAMPLE_FMT_S32
import org.bytedeco.ffmpeg.global.avutil.av_channel_layout_default
import org.bytedeco.ffmpeg.global.avutil.av_dict_get
import org.bytedeco.ffmpeg.global.avutil.av_dict_set
import org.bytedeco.ffmpeg.global.avutil.av_frame_alloc
import org.bytedeco.ffmpeg.global.avutil.av_get_bytes_per_sample
import org.bytedeco.ffmpeg.global.avutil.av_strerror
import org.bytedeco.ffmpeg.global.avutil.av_malloc
import org.bytedeco.ffmpeg.global.avutil.av_free
import org.bytedeco.ffmpeg.avformat.AVIOContext
import org.bytedeco.ffmpeg.avformat.Read_packet_Pointer_BytePointer_int
import org.bytedeco.ffmpeg.avformat.Seek_Pointer_long_int
import org.bytedeco.ffmpeg.global.avformat.AVSEEK_SIZE
import org.bytedeco.ffmpeg.global.avformat.avformat_alloc_context
import org.bytedeco.ffmpeg.global.avformat.avio_alloc_context
import org.bytedeco.ffmpeg.global.avformat.avio_context_free
import org.bytedeco.javacpp.Pointer
import org.bytedeco.ffmpeg.global.avutil.av_frame_free
import org.bytedeco.ffmpeg.global.avutil.av_log_set_level
import org.bytedeco.ffmpeg.global.swresample.swr_alloc_set_opts2
import org.bytedeco.ffmpeg.global.swresample.swr_convert
import org.bytedeco.ffmpeg.global.swresample.swr_free
import org.bytedeco.ffmpeg.global.swresample.swr_get_out_samples
import org.bytedeco.ffmpeg.global.swresample.swr_init
import org.bytedeco.ffmpeg.swresample.SwrContext
import org.bytedeco.javacpp.BytePointer
import org.bytedeco.javacpp.PointerPointer

/** What a buffer of decoded audio looks like on its way to the speakers. */
internal data class DesktopPcmFormat(
    val sampleRate: Int,
    val channels: Int,
    val bytesPerSample: Int,
    val isFloat: Boolean = false,
    /** The samples are DSD bits in DoP frames, not sound: nothing may scale, mix or resample them. */
    val dop: Boolean = false,
) {
    /** Whether audio in [other] can follow on the same open output. */
    fun sameLine(other: DesktopPcmFormat) = sampleRate == other.sampleRate && channels == other.channels && dop == other.dop

    val frameBytes: Int get() = channels * bytesPerSample

    /** Bytes per second, which is what turns a buffer length into a duration. */
    val byteRate: Int get() = sampleRate * frameBytes

    fun durationUsOf(bytes: Int): Long =
        if (byteRate == 0) 0L else bytes.toLong() * 1_000_000L / byteRate
}

/** Audio decoding, by way of FFmpeg. */
internal class DesktopAudioDecoder : DesktopSampleSource {

    private var format: AVFormatContext? = null
    private var codec: AVCodecContext? = null
    private var resampler: SwrContext? = null
    private var packet: AVPacket? = null
    private var frame: AVFrame? = null

    private var streamIndex = -1
    private var streamTimeBase = 1.0
    private var outputBuffer: BytePointer? = null
    private var outputBufferSamples = 0
    private var outputPlanes: PointerPointer<BytePointer>? = null
    private var scratch = ByteArray(0)
    private var samples = FloatArray(0)

    /** Set once the container is exhausted, so the drain runs exactly once. */
    private var drained = false

    /** Live only while this decoder reads through windowed HTTP; see [open]. */
    private var rangeSource: DesktopRangeStream? = null
    private var avio: AVIOContext? = null
    private var readPacket: Read_packet_Pointer_BytePointer_int? = null
    private var seekPacket: Seek_Pointer_long_int? = null

    /** The format samples arrive in, once [open] has succeeded. */
    var outputFormat: DesktopPcmFormat = DesktopPcmFormat(44_100, 2, 2)
        private set

    /** Total length, or null when the source will not say. */
    var durationUs: Long? = null
        private set

    /** Where the last decoded frame sat, for position reporting after a seek. */
    var positionUs: Long = 0L
        private set

    /** The stream's first timestamp: song position 0, which an HLS or MPEG-TS stream puts well past 0. */
    private var streamStartUs = 0L

    /** After a seek, decoded audio before this song position is dropped; see [seek]. */
    private var trimBeforeUs: Long? = null

    /** The file's ReplayGain tags, when it has any. */
    var replayGainTags: DesktopVolumeLeveling.Tags? = null
        private set

    /** What is actually being decoded, once [open] has succeeded. */
    var measuredFormat: DesktopStreamFormat? = null
        private set

    /** How this file's DSD is being sent, when it is DSD and the caller had a say. */
    var dsdPlan: DesktopDsd.Plan? = null
        private set

    /** Packs the file's own DSD bits when they go out as they are; see [readDop]. */
    private var dop: DesktopDopFrames? = null

    /** Opens [url] and prepares to decode it as [requested]. */
    fun open(
        url: String,
        headers: Map<String, String> = emptyMap(),
        requested: DesktopPcmFormat,
        /**
         * Whether this server refuses to hand over a whole file at once and has to be asked for it
         * a window at a time — see [DesktopRangeStream].
         */
        windowed: Boolean = false,
        /** Explicit demuxer for an extensionless add-on manifest. */
        transport: String? = null,
        /** The one stretch of the file to play, for a song from a cue sheet. */
        segment: DesktopCueSheet.Segment? = null,
        /** Whether [requested]'s rate must be met. The player wants the file's own; an analyser has one it was made for. */
        fixedRate: Boolean = false,
        /** Decides how a DSD file is sent, from its measured format. Without it, it becomes PCM at the rate set. */
        dsd: ((DesktopStreamFormat) -> DesktopDsd.Plan)? = null,
    ): Result<Unit> = runCatching {
        av_log_set_level(AV_LOG_ERROR)
        ensureNetwork()

        val options = AVDictionary(null)
        if (headers.isNotEmpty()) {
            // FFmpeg wants one blob with CRLF between fields, not a dictionary.
            val block = headers.entries.joinToString("") { (name, value) -> "$name: $value\r\n" }
            av_dict_set(options, "headers", block, 0)
            headers["User-Agent"]?.let { av_dict_set(options, "user_agent", it, 0) }
        }
        // A stream that stalls mid-track should be retried rather than ending the song, which is
        // what a bare read error would look like upstream.
        av_dict_set(options, "reconnect", "1", 0)
        av_dict_set(options, "reconnect_streamed", "1", 0)
        av_dict_set(options, "reconnect_on_network_error", "1", 0)
        av_dict_set(options, "reconnect_delay_max", "5", 0)
        av_dict_set(options, "rw_timeout", "15000000", 0)

        val opened = if (windowed) windowedContext(url, headers) else AVFormatContext(null)
        // The code matters.
        val inputFormat: AVInputFormat? = when (transport?.lowercase()) {
            DesktopAddonStream.HLS -> av_find_input_format("hls")
            DesktopAddonStream.DASH -> av_find_input_format("dash")
            else -> null
        }
        val status = avformat_open_input(opened, if (windowed) null as String? else url, inputFormat, options)
        check(status >= 0) { "could not open stream (${describe(status)})" }
        format = opened
        check(avformat_find_stream_info(opened, null as AVDictionary?) >= 0) { "no stream info" }

        streamIndex = bestRendition(opened)
            ?: av_find_best_stream(opened, AVMEDIA_TYPE_AUDIO, -1, -1, null as org.bytedeco.ffmpeg.avcodec.AVCodec?, 0)
        check(streamIndex >= 0) { "no audio stream" }
        // The rest of a manifest's renditions are not fetched: FFmpeg's DASH and HLS demuxers
        // only download segments for streams that are not discarded.
        for (i in 0 until opened.nb_streams()) {
            if (i != streamIndex) opened.streams(i).discard(AVDISCARD_ALL)
        }

        val stream = opened.streams(streamIndex)
        // FLAC and Opus keep them on the stream, MP3 and M4A on the container; lookups ignore case.
        replayGainTags = DesktopVolumeLeveling.Tags.read { key ->
            (av_dict_get(stream.metadata(), key, null, 0) ?: av_dict_get(opened.metadata(), key, null, 0))
                ?.value()?.string
        }
        val timeBase = stream.time_base()
        streamTimeBase = timeBase.num().toDouble() / timeBase.den().toDouble()
        streamStartUs = stream.start_time()
            .takeIf { it != AV_NOPTS_VALUE }
            ?.let { (it * streamTimeBase * 1_000_000L).toLong() }
            ?: 0L

        val parameters = stream.codecpar()
        val decoder = avcodec_find_decoder(parameters.codec_id()) ?: error("no decoder for stream")
        val context = avcodec_alloc_context3(decoder)
        check(avcodec_parameters_to_context(context, parameters) >= 0) { "bad codec parameters" }
        // Lets the decoder keep frame timestamps right when it trims priming samples (Opus's
        // pre-skip, an MP3's encoder delay), which the seek trim in [convert] reads.
        context.pkt_timebase(timeBase)
        check(avcodec_open2(context, decoder, null as AVDictionary?) >= 0) { "decoder refused to open" }
        codec = context

        durationUs = when {
            opened.duration() != AV_NOPTS_VALUE && opened.duration() > 0 -> opened.duration()
            stream.duration() > 0 -> (stream.duration() * streamTimeBase * 1_000_000L).toLong()
            else -> null
        }

        measuredFormat = measure(decoder.name()?.string, context, opened)
        val rate = context.sample_rate()
        val isDsd = !fixedRate && DesktopDsd.isDsd(measuredFormat?.codec)
        dsdPlan = if (isDsd) measuredFormat?.let { dsd?.invoke(it) } else null
        outputFormat = requested.copy(
            sampleRate = when {
                fixedRate -> requested.sampleRate
                isDsd -> dsdPlan?.sampleRate ?: DesktopDsd.pcmRateFor(rate, DesktopDsd.pcmRate.value)
                else -> rate
            },
            dop = dsdPlan?.dop == true,
        )
        if (outputFormat.dop) dop = DesktopDopFrames(measuredFormat?.codec.orEmpty(), outputFormat.channels)
        else resampler = buildResampler(context, outputFormat)
        packet = av_packet_alloc()
        frame = av_frame_alloc()
        drained = false
        flushed = false
        if (segment != null) limitTo(segment)
        else trueLength(stream, context.sample_rate())?.let {
            windowFrames = it * outputFormat.sampleRate / context.sample_rate()
            windowLeft = windowFrames
        }
        Unit
    }.onFailure { close() }

    /**
     * How long an AAC file's song really is, in samples. Its last block is filled up with silence,
     * which FFmpeg leaves on: up to 20 ms between two songs of a continuous album. Null unless the
     * file's own numbers agree, as a length that is merely wrong must not cut a song short.
     */
    private fun trueLength(stream: org.bytedeco.ffmpeg.avformat.AVStream, rate: Int): Long? {
        if (stream.codecpar().codec_id() != org.bytedeco.ffmpeg.global.avcodec.AV_CODEC_ID_AAC) return null
        // Only where the file counts time in samples, which leaves out HE-AAC's doubled rate.
        if (stream.time_base().num() != 1 || stream.time_base().den() != rate) return null
        val length = stream.duration().takeIf { it != AV_NOPTS_VALUE && it > 0 } ?: return null
        val filling = stream.nb_frames() * AAC_BLOCK - length
        return length.takeIf { filling in 0..AAC_BLOCK * 4 }
    }

    /** Where the stretch being played starts in the file, and its length and what is left of it, in samples. */
    private var windowStartUs = 0L
    private var windowFrames = Long.MAX_VALUE
    private var windowLeft = Long.MAX_VALUE

    /** From here on position 0 is the segment's start and the end is its end, to the sample. */
    private fun limitTo(segment: DesktopCueSheet.Segment) {
        val perSecond = DesktopCueSheet.FRAMES_PER_SECOND
        val whole = durationUs
        windowStartUs = segment.start * 1_000_000L / perSecond
        check(whole == null || windowStartUs < whole) { "the cue sheet starts this song past the file's end" }
        durationUs = segment.end?.let { it * 1_000_000L / perSecond }.let { end ->
            if (whole == null) end else minOf(end ?: whole, whole)
        }?.minus(windowStartUs)
        windowFrames = segment.end?.let { it * outputFormat.sampleRate / perSecond - segment.start * outputFormat.sampleRate / perSecond }
            ?: Long.MAX_VALUE
        windowLeft = windowFrames
        check(windowStartUs == 0L || seek(0L)) { "could not reach the song inside its file" }
    }

    /**
     * The rendition to play when a container offers more than one audio stream — lossless first,
     * then the highest bitrate — or null when there is nothing to choose between.
     *
     * A Tidal DASH manifest, which addons pass straight through, lists HE-AAC (~97kbps), AAC-LC
     * (~320kbps) and FLAC as separate streams, and `av_find_best_stream` has no notion of
     * lossless: it chose AAC-LC, so a track the addon served as FLAC played at 320kbps. The phone
     * never had this problem because Media3 makes the choice itself.
     */
    private fun bestRendition(container: AVFormatContext): Int? {
        val audio = (0 until container.nb_streams()).filter { i ->
            val parameters = container.streams(i).codecpar()
            parameters.codec_type() == AVMEDIA_TYPE_AUDIO && avcodec_find_decoder(parameters.codec_id()) != null
        }
        if (audio.size < 2) return null
        return audio.maxWithOrNull(
            compareBy<Int> { i ->
                val name = avcodec_get_name(container.streams(i).codecpar().codec_id())?.string
                DesktopStreamFormat(codec = name).isLossless
            }.thenBy { i -> renditionBitrate(container, i) },
        )
    }

    /** A stream's bitrate, from its parameters or, in a manifest, the bandwidth it advertises. */
    private fun renditionBitrate(container: AVFormatContext, index: Int): Long {
        val stream = container.streams(index)
        stream.codecpar().bit_rate().takeIf { it > 0 }?.let { return it }
        return av_dict_get(stream.metadata(), "variant_bitrate", null, 0)
            ?.value()?.string?.toLongOrNull() ?: 0L
    }

    /** The decoded stream's own figures. */
    private fun measure(
        codecName: String?,
        context: AVCodecContext,
        container: AVFormatContext,
    ): DesktopStreamFormat {
        val channels = context.ch_layout().nb_channels().takeIf { it > 0 }
        val lossless = DesktopStreamFormat(codec = codecName).isLossless
        val depth = if (DesktopDsd.isDsd(codecName)) 1 else context.bits_per_raw_sample()
            .takeIf { it > 0 }
            ?: av_get_bytes_per_sample(context.sample_fmt()).takeIf { it > 0 }?.times(8)
        val bits = context.bit_rate().takeIf { it > 0 } ?: container.bit_rate().takeIf { it > 0 }
        return DesktopStreamFormat(
            codec = codecName,
            kbps = bits?.let { (it / 1_000).toInt() }?.takeIf { it > 0 },
            // FFmpeg counts DSD in bytes of eight one-bit samples.
            sampleRateHz = context.sample_rate().takeIf { it > 0 }?.let { if (DesktopDsd.isDsd(codecName)) it * 8 else it },
            bitDepth = depth?.takeIf { lossless },
            channels = channels,
        )
    }

    /**
     * A format context reading through [DesktopRangeStream] rather than through FFmpeg's own HTTP
     * client.
     */
    private fun windowedContext(url: String, headers: Map<String, String>): AVFormatContext {
        val source = DesktopRangeStream(url, headers)
        val scratch = ByteArray(IO_BUFFER_BYTES)
        val read = object : Read_packet_Pointer_BytePointer_int() {
            override fun call(opaque: Pointer?, buffer: BytePointer?, size: Int): Int {
                if (buffer == null) return AVERROR_EOF
                // An error that left through FFmpeg's own code would take the whole program down.
                val taken = runCatching { source.read(scratch, minOf(size, scratch.size)) }
                    .onFailure { DesktopTrackLog.log("range read failed, ending there: $it") }
                    .getOrDefault(-1)
                if (taken <= 0) return AVERROR_EOF
                buffer.put(scratch, 0, taken)
                return taken
            }
        }
        val seek = object : Seek_Pointer_long_int() {
            override fun call(opaque: Pointer?, offset: Long, whence: Int): Long {
                // FFmpeg asks for the length this way rather than with a seek.
                if (whence == AVSEEK_SIZE) return source.length
                val target = when (whence) {
                    SEEK_CUR -> source.position() + offset
                    SEEK_END -> source.length + offset
                    else -> offset
                }
                source.seek(target)
                return target
            }
        }
        val buffer = BytePointer(av_malloc(IO_BUFFER_BYTES.toLong()))
        val io = avio_alloc_context(buffer, IO_BUFFER_BYTES, 0, null, read, null, seek)
        val context = avformat_alloc_context()
        // avformat_open_input sets AVFMT_FLAG_CUSTOM_IO itself when it finds a context that already
        // has a pb, so there is no flag to set here.
        context.pb(io)
        rangeSource = source
        readPacket = read
        seekPacket = seek
        avio = io
        return context
    }

    /** FFmpeg's own words for an AVERROR, so a failure says what it was. */
    private fun describe(status: Int): String {
        val text = ByteArray(256)
        av_strerror(status, text, text.size.toLong())
        val message = String(text, Charsets.UTF_8).substringBefore('\u0000').trim()
        return message.ifBlank { "error $status" }
    }

    private fun buildResampler(context: AVCodecContext, target: DesktopPcmFormat): SwrContext {
        val outLayout = AVChannelLayout()
        av_channel_layout_default(outLayout, target.channels)
        val swr = SwrContext(null)
        val status = swr_alloc_set_opts2(
            swr,
            outLayout,
            target.sampleFormat(),
            target.sampleRate,
            context.ch_layout(),
            context.sample_fmt(),
            context.sample_rate(),
            0,
            null,
        )
        check(status >= 0) { "could not configure resampler" }
        check(swr_init(swr) >= 0) { "resampler refused these formats" }
        return swr
    }

    /** The next block of PCM, or null at the end of the stream. */
    fun read(): ByteArray? {
        val context = codec ?: return null
        val container = format ?: return null
        val pkt = packet ?: return null
        val decoded = frame ?: return null

        while (true) {
            // Whatever the decoder is already holding, before asking for more.
            val received = avcodec_receive_frame(context, decoded)
            if (received == 0) {
                val block = convert(decoded) ?: return null
                // Empty when the whole frame fell before a seek target; on to the next one.
                if (block.isNotEmpty()) return block
                continue
            }
            if (received == AVERROR_EOF) return flushResampler()
            // Every other negative means "not enough input yet".
            if (!pump(container, pkt, context)) return null
        }
    }

    /** The next block as interleaved floats, or null at the end of the stream. */
    override fun readSamples(): FloatArray? {
        if (windowLeft <= 0L) return null
        val channels = outputFormat.channels
        dop?.let { frames ->
            val packed = readDop(frames) ?: return null
            sampleCount = minOf(frames.count.toLong(), windowLeft.coerceAtMost(Int.MAX_VALUE.toLong()) * channels).toInt()
            if (windowFrames != Long.MAX_VALUE) windowLeft -= sampleCount / channels
            return packed
        }
        val block = read() ?: return null
        val count = minOf(block.size / 4L, windowLeft.coerceAtMost(Int.MAX_VALUE.toLong()) * channels).toInt()
        if (windowFrames != Long.MAX_VALUE) windowLeft -= count / channels
        if (samples.size < count) samples = FloatArray(count)
        for (index in 0 until count) {
            val at = index * 4
            samples[index] = Float.fromBits(
                (block[at].toInt() and 0xFF) or
                    ((block[at + 1].toInt() and 0xFF) shl 8) or
                    ((block[at + 2].toInt() and 0xFF) shl 16) or
                    (block[at + 3].toInt() shl 24),
            )
        }
        sampleCount = count
        return samples
    }

    /** The next packet of the file's own DSD bits, undecoded, or null at the end. */
    private fun readDop(frames: DesktopDopFrames): FloatArray? {
        val container = format ?: return null
        val pkt = packet ?: return null
        while (av_read_frame(container, pkt) >= 0) {
            val mine = pkt.stream_index() == streamIndex
            val bytes = if (mine) ByteArray(pkt.size()).also { pkt.data().get(it) } else null
            val stamp = pkt.pts().takeIf { it != AV_NOPTS_VALUE } ?: pkt.dts()
            av_packet_unref(pkt)
            if (bytes == null) continue
            var skip = 0L
            val trimTo = trimBeforeUs
            if (stamp != AV_NOPTS_VALUE) positionUs = (stamp * streamTimeBase * 1_000_000L).toLong() - streamStartUs
            if (trimTo != null) {
                // Two bytes a side make one frame. Without a time to trim by, it plays from where the seek landed.
                if (stamp == AV_NOPTS_VALUE || trimTo - positionUs > MAX_SEEK_TRIM_US) trimBeforeUs = null
                else {
                    skip = (((trimTo - positionUs) * outputFormat.sampleRate + 500_000L) / 1_000_000L).coerceAtLeast(0L) * 2
                    if (skip < bytes.size / outputFormat.channels) trimBeforeUs = null
                }
            }
            if (skip >= bytes.size / outputFormat.channels) continue
            val packed = frames.pack(bytes, skip.toInt())
            if (frames.count > 0) return packed
        }
        return null
    }

    /** How much of the array [readSamples] returned is actually this block. */
    override var sampleCount: Int = 0
        private set

    /** Feeds the decoder one more packet. */
    private fun pump(container: AVFormatContext, pkt: AVPacket, context: AVCodecContext): Boolean {
        if (drained) return false
        val read = av_read_frame(container, pkt)
        if (read < 0) {
            avcodec_send_packet(context, null as AVPacket?)
            drained = true
            return true
        }
        if (pkt.stream_index() == streamIndex) avcodec_send_packet(context, pkt)
        av_packet_unref(pkt)
        return true
    }

    /** Set once what a rate change still held at the end of the file has been given out. */
    private var flushed = false

    /** The last few samples a rate change holds back; nothing where the rate is the file's own. */
    private fun flushResampler(): ByteArray? {
        val swr = resampler ?: return null
        val context = codec ?: return null
        if (flushed || context.sample_rate() == outputFormat.sampleRate) return null
        flushed = true
        val capacity = swr_get_out_samples(swr, 0)
        if (capacity <= 0) return null
        ensureOutputCapacity(capacity, outputFormat)
        val produced = swr_convert(swr, outputPlanes ?: return null, capacity, null as PointerPointer<*>?, 0)
        if (produced <= 0) return null
        val bytes = produced * outputFormat.frameBytes
        return ByteArray(bytes).also { outputBuffer?.position(0)?.get(it, 0, bytes) }
    }

    private fun convert(decoded: AVFrame): ByteArray? {
        val swr = resampler ?: return null
        val target = outputFormat
        val capacity = swr_get_out_samples(swr, decoded.nb_samples()).coerceAtLeast(decoded.nb_samples())
        ensureOutputCapacity(capacity, target)
        val planes = outputPlanes ?: return null

        val produced = swr_convert(swr, planes, capacity, decoded.data(), decoded.nb_samples())
        if (produced <= 0) return ByteArray(0)

        val stamp = decoded.best_effort_timestamp().takeIf { it != AV_NOPTS_VALUE } ?: decoded.pts()
        val frameUs = if (stamp != AV_NOPTS_VALUE) {
            (stamp * streamTimeBase * 1_000_000L).toLong() - streamStartUs
        } else {
            null
        }
        if (frameUs != null) positionUs = frameUs

        // Frames before a seek target: the demuxer landed on the index point before it.
        var skip = 0
        val trimTo = trimBeforeUs
        if (trimTo != null) {
            if (frameUs == null || trimTo - frameUs > MAX_SEEK_TRIM_US) {
                // No timestamp to trim against — or one so far short of the target that it is on
                // another clock than the seek was — so play from wherever the seek landed.
                trimBeforeUs = null
            } else {
                // To the nearest sample: both times were cut to whole microseconds on the way here.
                skip = (((trimTo - frameUs) * target.sampleRate + 500_000L) / 1_000_000L)
                    .coerceIn(0L, produced.toLong())
                    .toInt()
                if (skip < produced) trimBeforeUs = null
            }
        }
        if (skip >= produced) return ByteArray(0)

        val bytes = (produced - skip) * target.frameBytes
        if (scratch.size < bytes) scratch = ByteArray(bytes)
        val buffer = outputBuffer ?: return null
        buffer.position(skip.toLong() * target.frameBytes)
        buffer.limit(produced.toLong() * target.frameBytes)
        buffer.get(scratch, 0, bytes)
        return scratch.copyOf(bytes)
    }

    private fun ensureOutputCapacity(samples: Int, target: DesktopPcmFormat) {
        if (outputBuffer != null && samples <= outputBufferSamples) return
        outputBuffer?.deallocate()
        val bytes = samples.toLong() * target.frameBytes
        val buffer = BytePointer(bytes)
        outputBuffer = buffer
        outputBufferSamples = samples
        outputPlanes = PointerPointer<BytePointer>(1L).apply { put(0L, buffer) }
    }

    /**
     * Jumps to exactly [micros], leaving the decoder with nothing stale in it.
     *
     * A backward seek lands on the index point at or before the target: a WebM cue, an fMP4/DASH
     * fragment, an HLS segment, a FLAC seek point — seconds early, routinely. The engine counts
     * the position from the target it asked for, so audio from the landing point played under a
     * position (and lyrics) that far ahead of it, for the rest of the track. Decoding from the
     * landing point and dropping everything before the target is what Media3 does on the phone.
     */
    override fun seek(micros: Long): Boolean {
        val container = format ?: return false
        val context = codec ?: return false
        val inFile = micros + windowStartUs
        val target = ((inFile + streamStartUs) / 1_000_000.0 / streamTimeBase).toLong()
        if (av_seek_frame(container, streamIndex, target, AVSEEK_FLAG_BACKWARD) < 0) return false
        avcodec_flush_buffers(context)
        dop?.reset()
        drained = false
        flushed = false
        // Rebuilt rather than emptied: it holds samples from before the seek.
        if (dop == null && context.sample_rate() != outputFormat.sampleRate) {
            resampler?.let { swr_free(it) }
            resampler = buildResampler(context, outputFormat)
        }
        if (windowFrames != Long.MAX_VALUE) {
            windowLeft = (windowFrames - (micros * outputFormat.sampleRate + 500_000L) / 1_000_000L).coerceAtLeast(0L)
        }
        positionUs = inFile
        trimBeforeUs = inFile.takeIf { it > 0 }
        return true
    }

    override fun close() {
        frame?.let { av_frame_free(it) }
        packet?.let { av_packet_free(it) }
        resampler?.let { swr_free(it) }
        codec?.let { avcodec_free_context(it) }
        format?.let { avformat_close_input(it) }
        outputBuffer?.deallocate()
        frame = null
        packet = null
        resampler = null
        codec = null
        format = null
        outputBuffer = null
        outputPlanes = null
        outputBufferSamples = 0
        measuredFormat = null
        dop = null
        // Custom I/O is not freed by avformat_close_input.
        avio?.let {
            av_free(it.buffer())
            it.buffer(null as BytePointer?)
            avio_context_free(it)
        }
        avio = null
        readPacket?.deallocate()
        seekPacket?.deallocate()
        readPacket = null
        seekPacket = null
        rangeSource = null
    }

    internal companion object {
        /** Shared with the canvas decoder, which needs the same one-time init. */
        fun ensureNetworkReady() = ensureNetwork()

        /** How much FFmpeg buffers between calls into [DesktopRangeStream]. */
        const val IO_BUFFER_BYTES = 64 * 1024

        /** Further apart than any index point, cue or segment lands before its target. */
        const val MAX_SEEK_TRIM_US = 30_000_000L

        /** The samples in one AAC block. */
        const val AAC_BLOCK = 1_024L

        /** `whence` values, which FFmpeg takes straight from stdio. */
        const val SEEK_CUR = 1
        const val SEEK_END = 2

        private var networkReady = false

        fun ensureNetwork() {
            if (networkReady) return
            avformat_network_init()
            networkReady = true
        }
    }
}

/** How this format is spelled in FFmpeg's own vocabulary. */
internal fun DesktopPcmFormat.sampleFormat(): Int = when {
    isFloat -> AV_SAMPLE_FMT_FLT
    bytesPerSample >= 4 -> AV_SAMPLE_FMT_S32
    else -> AV_SAMPLE_FMT_S16
}
