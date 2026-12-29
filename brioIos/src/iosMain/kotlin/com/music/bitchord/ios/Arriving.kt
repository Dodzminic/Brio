@file:OptIn(ExperimentalForeignApi::class)

package com.music.bitchord.ios

import com.music.bitchord.Web
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.data.sources.ServerProblem
import com.music.bitchord.data.sources.SubsonicServer
import com.music.bitchord.playback.ArrivingFile
import kotlin.concurrent.Volatile
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.LongVar
import kotlinx.cinterop.StableRef
import kotlinx.cinterop.UIntVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.asStableRef
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.plus
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.staticCFunction
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import platform.AVFAudio.AVAudioFormat
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVAudioPCMFormatFloat32
import platform.AudioToolbox.AudioFileClose
import platform.AudioToolbox.AudioFileID
import platform.AudioToolbox.AudioFileIDVar
import platform.AudioToolbox.AudioFileOpenWithCallbacks
import platform.AudioToolbox.ExtAudioFileDispose
import platform.AudioToolbox.ExtAudioFileGetProperty
import platform.AudioToolbox.ExtAudioFileRead
import platform.AudioToolbox.ExtAudioFileRef
import platform.AudioToolbox.ExtAudioFileRefVar
import platform.AudioToolbox.ExtAudioFileSeek
import platform.AudioToolbox.ExtAudioFileSetProperty
import platform.AudioToolbox.ExtAudioFileWrapAudioFileID
import platform.AudioToolbox.kAudioFileAAC_ADTSType
import platform.AudioToolbox.kAudioFileAIFFType
import platform.AudioToolbox.kAudioFileCAFType
import platform.AudioToolbox.kAudioFileFLACType
import platform.AudioToolbox.kAudioFileM4AType
import platform.AudioToolbox.kAudioFileMP3Type
import platform.AudioToolbox.kAudioFileUnspecifiedError
import platform.AudioToolbox.kAudioFileWAVEType
import platform.AudioToolbox.kExtAudioFileProperty_ClientDataFormat
import platform.AudioToolbox.kExtAudioFileProperty_FileDataFormat
import platform.AudioToolbox.kExtAudioFileProperty_FileLengthFrames
import platform.CoreAudioTypes.AudioStreamBasicDescription
import platform.Foundation.NSCondition
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSThread
import platform.Foundation.NSURL
import platform.Foundation.NSURLRequest
import platform.Foundation.NSURLResponse
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionDataDelegateProtocol
import platform.Foundation.NSURLSessionDataTask
import platform.Foundation.NSURLSessionResponseAllow
import platform.Foundation.NSURLSessionResponseCancel
import platform.Foundation.NSURLSessionResponseDisposition
import platform.Foundation.NSURLSessionTask
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.setValue
import platform.darwin.NSObject
import platform.posix.O_CREAT
import platform.posix.O_RDWR
import platform.posix.O_TRUNC
import platform.posix.close
import platform.posix.open
import platform.posix.pread
import platform.posix.pwrite
import platform.posix.rename
import platform.posix.unlink

/**
 * A song of the private server on its way into Brio's temporary folder. It can be read while it comes ([read]), and is an
 * ordinary file at [path] once it is [whole]. What to ask for, and how often, is [ArrivingFile]'s business.
 */
internal class Arriving(private val server: SubsonicServer, private val id: String, private val converted: Boolean, private val path: String, private val over: (Arriving) -> Unit) {
    /** Asked for by the listener for good, so it comes also when it is not going to be played. Main thread only. */
    var kept = false
    /** The path, or a [ServerProblem]. */
    val whole = CompletableDeferred<String>()
    /** True as soon as it can be read, false when only the whole file can be. */
    val readable = CompletableDeferred<Boolean>()
    /** Why nothing more will come. */
    @Volatile var problem: String? = null
        private set

    private val lock = NSCondition()
    /** Told to others when the lock is open again. */
    private var after: (() -> Unit)? = null
    private val file = ArrivingFile(sized = !converted)
    private val part = "$path.part"
    private val disk = open(part, O_RDWR or O_CREAT or O_TRUNC, 0x180)
    /** This and every reader; the last one closes the file. */
    private var users = 1
    private val session = Web.session(Ear())
    private var task: NSURLSessionDataTask? = null
    /** An error of the server's comes as a small text where the song should be. */
    private var text: ByteArray? = null
    private var finished = false

    val size: Long get() = held { file.size }

    private fun <T> held(work: () -> T): T {
        lock.lock()
        val said: (() -> Unit)?
        val answer = try { work() } finally { said = after; after = null; lock.unlock() }
        said?.invoke()
        return answer
    }

    fun start() = held { if (disk < 0) fail(NO_ROOM) else connect() }
    /** Nobody wants it any more, or the listener disconnected the server, which is what somebody who still hears it is told. */
    fun cancel() = held { fail("The private server is not connected.") }

    // ── The connection. All of this with the lock closed.

    private fun connect() {
        task?.cancel()
        task = null
        text = null
        val from = file.ask()
        val url = try { NSURL.URLWithString(server.fileAddress(id, converted)) } catch (e: ServerProblem) { return fail(e.message.orEmpty()) }
        val request = Web.request(url ?: return fail("That is not a server address"))
        // Packed on the way it would have another length.
        request.setValue("identity", forHTTPHeaderField = "Accept-Encoding")
        if (from > 0) request.setValue("bytes=$from-", forHTTPHeaderField = "Range")
        task = session.dataTaskWithRequest(request).also { it.resume() }
    }

    private fun lose() {
        task = null
        val wait = file.lost() ?: return fail(if (file.size < 0) "The server did not answer" else "The connection to the server was lost")
        Player.main.launch { delay(wait); held { if (!finished && task == null) connect() } }
    }

    private fun fail(why: String) {
        if (finished) return
        finished = true
        problem = why
        session.invalidateAndCancel()
        task = null
        unlink(part)
        left()
        lock.broadcast()
        after = { readable.complete(false); whole.completeExceptionally(ServerProblem(why)); over(this) }
    }

    private fun finish() {
        if (finished) return
        if (rename(part, path) != 0) return fail(NO_ROOM)
        finished = true
        task = null
        session.finishTasksAndInvalidate()
        left()
        lock.broadcast()
        after = { readable.complete(false); whole.complete(path); over(this) }
    }

    private fun answered(response: NSHTTPURLResponse): Boolean {
        fun header(name: String) = response.valueForHTTPHeaderField(name)
        val status = response.statusCode.toInt()
        val kind = header("Content-Type").orEmpty().lowercase()
        if (status in 500..599) { lose(); return false }
        if (status !in 200..299) {
            fail(try { server.checked(SubsonicServer.Reply(status, "", header("Retry-After")?.toLongOrNull())); REFUSED } catch (e: ServerProblem) { e.message.orEmpty() })
            return false
        }
        if ("json" in kind || "xml" in kind || "html" in kind) { text = ByteArray(0); return true }
        val range = ArrivingFile.part(header("Content-Range"))
        when (file.answered(status, response.expectedContentLength, range?.first ?: -1, range?.second ?: -1, givesParts = header("Accept-Ranges") != "none")) {
            ArrivingFile.Answer.USELESS -> { fail(REFUSED); return false }
            ArrivingFile.Answer.CHANGED -> { fail("The file on the server changed on the way. Start the song again"); return false }
            ArrivingFile.Answer.GOES_ON -> Unit
        }
        if (file.size > 0) after = { readable.complete(true) }
        return true
    }

    private fun came(data: NSData) {
        text?.let { if (it.size < 64_000) text = it + data.raw(); return }
        val count = file.fits(data.length.toLong())
        if (count > 0 && pwrite(disk, data.bytes, count.toULong(), file.place) != count) return fail(NO_ROOM)
        val more = file.arrived(count)
        lock.broadcast()
        if (file.complete) finish() else if (!more) connect()
    }

    private fun closed(error: NSError?) {
        text?.let { said ->
            if (error != null) return lose()
            return fail(try { server.checked(SubsonicServer.Reply(200, said.decodeToString())); REFUSED } catch (e: ServerProblem) { e.message.orEmpty() })
        }
        if (error == null && file.ended()) finish() else lose()
    }

    /** What an earlier connection still has to say is not listened to. */
    private inner class Ear : NSObject(), NSURLSessionDataDelegateProtocol {
        private fun ours(it: NSURLSessionTask) = task?.taskIdentifier == it.taskIdentifier
        override fun URLSession(session: NSURLSession, task: NSURLSessionTask, willPerformHTTPRedirection: NSHTTPURLResponse, newRequest: NSURLRequest, completionHandler: (NSURLRequest?) -> Unit) = completionHandler(null)
        override fun URLSession(session: NSURLSession, dataTask: NSURLSessionDataTask, didReceiveResponse: NSURLResponse, completionHandler: (NSURLSessionResponseDisposition) -> Unit) {
            val go = held { ours(dataTask) && (didReceiveResponse as? NSHTTPURLResponse)?.let(::answered) == true }
            completionHandler(if (go) NSURLSessionResponseAllow else NSURLSessionResponseCancel)
        }
        override fun URLSession(session: NSURLSession, dataTask: NSURLSessionDataTask, didReceiveData: NSData) = held { if (ours(dataTask)) came(didReceiveData) }
        override fun URLSession(session: NSURLSession, task: NSURLSessionTask, didCompleteWithError: NSError?) = held { if (ours(task)) closed(didCompleteWithError) }
    }

    // ── For a reader, on its own thread.

    fun enter(): Boolean = held { (users > 0 && disk >= 0).also { if (it) users++ } }
    fun leave() = held { left() }
    private fun left() { if (--users == 0 && disk >= 0) close(disk) }
    /** Wakes a reader that waits, so that it sees that it is not needed any more. */
    fun wake() = held { lock.broadcast() }

    /** The beginning, as far as it is here. */
    fun head(): ByteArray? = held {
        val bytes = ByteArray(file.here(0).coerceAtMost(64L * 1024).toInt())
        if (bytes.isNotEmpty() && bytes.usePinned { pread(disk, it.addressOf(0), bytes.size.toULong(), 0) } == bytes.size.toLong()) bytes else null
    }

    /** Waits until all of it is here, except beyond the end. -1 when it will not come, or [stop] says so. */
    fun read(from: Long, count: Int, to: CPointer<ByteVar>, stop: () -> Boolean): Int {
        val whole = minOf(count.toLong(), size - from).toInt()
        var done = 0
        while (done < whole) {
            val at = from + done
            val here = held {
                while (file.here(at) == 0L) {
                    if (finished || stop()) return@held 0L
                    if (file.want(at) && task != null) connect()
                    if (!finished) lock.wait()
                }
                file.here(at)
            }
            if (here == 0L) return -1
            val got = pread(disk, to + done.toLong(), minOf(here, (whole - done).toLong()).toULong(), at)
            if (got <= 0) return -1
            done += got.toInt()
        }
        return done
    }

    private companion object {
        const val NO_ROOM = "There is no room for this song"
        const val REFUSED = "The server would not give this song"
    }
}

/**
 * The sound of a file that is still [from] on its way, through Apple's own decoders. They ask for bytes and wait until they
 * have them, so they have a thread of their own; what is decoded lies ready for the sound thread, which never waits.
 */
internal class ArrivingSound(private val from: Arriving, private val song: Song) : Sound {
    /** What it turned out to be, or why it cannot be read this way. */
    val opened = CompletableDeferred<LocalSong>()
    override lateinit var format: AVAudioFormat
        private set
    override var frames = 0L
        private set

    private val turn = NSCondition()
    private val ready = ArrayDeque<AVAudioPCMBuffer>()
    private var wake: () -> Unit = {}
    /** Counts the places asked for, so that nothing read for an earlier one is heard. */
    private var place = 0
    private var target = 0L
    private var done = false
    private var hungry = false
    private var stalled = false
    @Volatile private var closed = false
    @Volatile private var broken = false

    private var audio: AudioFileID? = null
    private var reader: ExtAudioFileRef? = null

    init {
        NSThread.detachNewThreadWithBlock {
            val entered = from.enter()
            val self = StableRef.create(this)
            try {
                if (!entered) throw AppleError("This file cannot be read")
                opened.complete(autoreleasepool { open(self) })
                work()
            } catch (e: Throwable) {
                opened.completeExceptionally(e)
                held { done = true }
                wake()
            } finally {
                reader?.let { ExtAudioFileDispose(it) }
                audio?.let { AudioFileClose(it) }
                self.dispose()
                if (entered) from.leave()
            }
        }
    }

    private fun <T> held(act: () -> T): T { turn.lock(); try { return act() } finally { turn.unlock() } }

    private fun open(self: StableRef<ArrivingSound>): LocalSong = memScoped {
        fun must(status: Int) { if (status != 0) throw AppleError("This file cannot be read ($status)") }
        val file = alloc<AudioFileIDVar>()
        must(AudioFileOpenWithCallbacks(self.asCPointer(),
            staticCFunction { who: COpaquePointer?, at: Long, count: UInt, to: COpaquePointer?, got: CPointer<UIntVar>? -> who!!.asStableRef<ArrivingSound>().get().bytes(at, count, to, got) }, null,
            staticCFunction { who: COpaquePointer? -> who!!.asStableRef<ArrivingSound>().get().from.size }, null,
            KINDS[song.localFormat] ?: 0u, file.ptr))
        audio = file.value
        val wrapped = alloc<ExtAudioFileRefVar>()
        must(ExtAudioFileWrapAudioFileID(audio, false, wrapped.ptr))
        reader = wrapped.value
        val room = alloc<UIntVar>()
        val about = alloc<AudioStreamBasicDescription>()
        room.value = sizeOf<AudioStreamBasicDescription>().toUInt()
        must(ExtAudioFileGetProperty(reader, kExtAudioFileProperty_FileDataFormat, room.ptr, about.ptr))
        val rate = about.mSampleRate
        // More than two channels need a layout, which Apple's own way of opening a whole file finds.
        if (rate <= 0 || about.mChannelsPerFrame !in 1u..2u) throw AppleError("Only as a whole file")
        format = AVAudioFormat(commonFormat = AVAudioPCMFormatFloat32, sampleRate = rate, channels = about.mChannelsPerFrame, interleaved = false)
        must(ExtAudioFileSetProperty(reader, kExtAudioFileProperty_ClientDataFormat, sizeOf<AudioStreamBasicDescription>().toUInt(), format.streamDescription))
        // An MP3 may have to be read to its end to be measured; the server knows how long it is.
        frames = song.durationMillis()?.takeIf { song.localFormat == "mp3" && it > 0 }?.let { (it * rate / 1000).toLong() } ?: run {
            val length = alloc<LongVar>()
            room.value = sizeOf<LongVar>().toUInt()
            must(ExtAudioFileGetProperty(reader, kExtAudioFileProperty_FileLengthFrames, room.ptr, length.ptr))
            length.value
        }
        LocalSong(song, NSURL.fileURLWithPath("/"), (frames * 1000 / rate).toLong(), LocalFiles.format(about.ptr, from.size, false) { from.head() })
    }

    /** Apple's decoder wants bytes. */
    private fun bytes(at: Long, count: UInt, to: COpaquePointer?, got: CPointer<UIntVar>?): Int {
        val read = if (at >= from.size) 0 else from.read(at, count.toInt(), to!!.reinterpret()) { closed }
        got?.pointed?.value = read.coerceAtLeast(0).toUInt()
        if (read < 0) broken = true
        return if (read < 0) kAudioFileUnspecifiedError else 0
    }

    private fun work() {
        var mine = 0
        while (true) {
            var to = -1L
            held {
                while (!closed && (place == 0 || place == mine && (done || ready.size >= AHEAD))) turn.wait()
                if (place != mine) { mine = place; to = target }
            }
            if (closed) return
            val piece = autoreleasepool { if (to >= 0) ExtAudioFileSeek(reader, to); decode() }
            val call = held {
                if (mine == place) { if (piece == null) done = true else ready.addLast(piece) }
                (hungry && (done || ready.size >= if (stalled) AHEAD else ENOUGH)).also { if (it) hungry = false }
            }
            if (call) wake()
        }
    }

    private fun decode(): AVAudioPCMBuffer? = memScoped {
        val most = (format.sampleRate / 10).toUInt().coerceAtLeast(1024u)
        val buffer = AVAudioPCMBuffer(format, frameCapacity = most)
        buffer.frameLength = most
        val count = alloc<UIntVar>()
        count.value = most
        if (ExtAudioFileRead(reader, count.ptr, buffer.mutableAudioBufferList) != 0 || count.value == 0u) return null
        buffer.frameLength = count.value
        buffer
    }

    // ── For the sound thread

    override fun from(frame: Long, wake: () -> Unit) = held {
        this.wake = wake
        target = frame
        place++
        ready.clear()
        done = false
        hungry = false
        stalled = false
        turn.broadcast()
    }
    override fun piece(): AVAudioPCMBuffer? = held {
        val next = ready.removeFirstOrNull()
        if (next == null) hungry = !done else turn.broadcast()
        next
    }
    override fun ranDry() = held { stalled = true }
    override val over get() = held { done && ready.isEmpty() }
    override val problem get() = if (broken) from.problem else null

    override fun close() {
        closed = true
        held { turn.broadcast() }
        from.wake()
    }

    private companion object {
        /** In tenths of a second: as much is decoded ahead, and as much has to be there before it begins. After it once ran dry, all of it. */
        const val AHEAD = 30
        const val ENOUGH = 10
        val KINDS = mapOf("flac" to kAudioFileFLACType, "mp3" to kAudioFileMP3Type, "m4a" to kAudioFileM4AType, "alac" to kAudioFileM4AType, "wav" to kAudioFileWAVEType,
            "aif" to kAudioFileAIFFType, "aiff" to kAudioFileAIFFType, "aac" to kAudioFileAAC_ADTSType, "caf" to kAudioFileCAFType)
    }
}
