package elliptic

import android.content.Context
import android.content.Intent
import android.media.*
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext

private lateinit var appContext: Context
fun initializeAndroid(context: Context) { appContext = context.applicationContext }
actual class SettingsStore actual constructor() {
    private val prefs get() = appContext.getSharedPreferences("elliptic", Context.MODE_PRIVATE)
    actual fun read(): String? = prefs.getString("settings", null)
    actual fun write(value: String) { prefs.edit().putString("settings", value).apply() }
}
actual fun playbackStatusChanged(status: PlayStatus) {
    val intent = Intent().setClassName(appContext, "elliptic.android.PlaybackService")
    if (status == PlayStatus.Loading) appContext.startForegroundService(intent)
    if (status == PlayStatus.Stopped || status == PlayStatus.Error) appContext.stopService(intent)
}
actual class PlatformOutput actual constructor(private val rate: Int) {
    private val track: AudioTrack
    private var lastHead = 0L
    private var headEpoch = 0L
    private val timestamp = AudioTimestamp()
    private var timestampValid = false
    private var lastPoll = 0L
    private var submittedFrames = 0L
    private var running = false
    private var frozenFrame = 0L
    init {
        val min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT)
        require(min > 0) { "Unsupported audio format" }
        track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                .setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
            .setBufferSizeInBytes(maxOf(min, 8192)).setTransferMode(AudioTrack.MODE_STREAM).build()
        check(track.state == AudioTrack.STATE_INITIALIZED)
    }
    actual fun isBluetooth(): Boolean = when (track.routedDevice?.type) {
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER -> true
        else -> false
    }
    actual fun playedFrames(): Long {
        if (!running) return frozenFrame
        val head = track.playbackHeadPosition.toLong() and 0xffffffffL
        if (head < lastHead && lastHead-head > 0x80000000L) headEpoch += 0x100000000L
        lastHead = head
        val now = System.nanoTime()
        // Audio timestamps describe presentation at the output device. The playback
        // head can be ahead of the speaker by the hardware pipeline latency.
        val fresh = timestampValid && presentationTimestampFresh(timestamp.nanoTime, now)
        val pollInterval = if (fresh) PRESENTATION_POLL_NS else 100_000_000L
        if (lastPoll == 0L || now-lastPoll >= pollInterval) {
            lastPoll = now
            timestampValid = track.getTimestamp(timestamp) && presentationTimestampFresh(timestamp.nanoTime, now)
        }
        val estimate = if (timestampValid && presentationTimestampFresh(timestamp.nanoTime, now)) {
            presentationFrame(timestamp.framePosition, timestamp.nanoTime, now, rate, submittedFrames)
        } else (headEpoch+head).coerceAtMost(submittedFrames)
        frozenFrame = maxOf(frozenFrame, estimate)
        return frozenFrame
    }
    actual fun start() {
        track.play()
        running = true
        timestampValid = false
        lastPoll = 0L
    }
    actual suspend fun write(buffer: FloatArray) {
        var offset = 0
        while (offset < buffer.size) {
            currentCoroutineContext().ensureActive()
            val count = track.write(buffer, offset, buffer.size-offset, AudioTrack.WRITE_NON_BLOCKING)
            if (count < 0) error("AudioTrack write failed: $count")
            if (count == 0) kotlinx.coroutines.delay(3) else {
                offset += count
                submittedFrames += count/2
            }
        }
    }
    actual fun pause() {
        frozenFrame = playedFrames()
        running = false
        track.pause()
    }
    actual fun close() { runCatching { track.pause(); track.flush(); track.release() } }
}

internal actual fun soundStoragePath(): String = appContext.noBackupFilesDir.absolutePath

internal actual suspend fun fetchSoundPack(url: String, maxBytes: Int, progress: (Int) -> Unit): ByteArray =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        var current = java.net.URL(url)
        repeat(8) {
            require(current.protocol == "https")
            val connection = current.openConnection() as java.net.HttpURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15000
            connection.readTimeout = 30000
            try {
                val code = connection.responseCode
                if (code in 300..399) {
                    current = java.net.URL(current, requireNotNull(connection.getHeaderField("Location")))
                } else {
                    require(code == 200 && connection.contentLengthLong <= maxBytes)
                    return@withContext connection.inputStream.use { input ->
                        val out = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        while (true) {
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            require(out.size()+n <= maxBytes)
                            out.write(buffer,0,n)
                            progress(out.size())
                        }
                        out.toByteArray()
                    }
                }
            } finally { connection.disconnect() }
        }
        error("Too many redirects")
    }
