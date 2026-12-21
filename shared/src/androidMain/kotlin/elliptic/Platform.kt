package elliptic

import android.content.Context
import android.content.Intent
import android.media.*
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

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
    actual fun playedFrames(): Long {
        val head = track.playbackHeadPosition.toLong() and 0xffffffffL
        if (head < lastHead && lastHead-head > 0x80000000L) headEpoch += 0x100000000L
        lastHead = head
        return headEpoch+head
    }
    actual fun start() { track.play() }
    actual suspend fun write(buffer: FloatArray) {
        var offset = 0
        while (offset < buffer.size) {
            currentCoroutineContext().ensureActive()
            val count = track.write(buffer, offset, buffer.size-offset, AudioTrack.WRITE_NON_BLOCKING)
            if (count < 0) error("AudioTrack write failed: $count")
            if (count == 0) kotlinx.coroutines.delay(3) else offset += count
        }
    }
    actual fun pause() { track.pause() }
    actual fun close() { runCatching { track.pause(); track.flush(); track.release() } }
}
