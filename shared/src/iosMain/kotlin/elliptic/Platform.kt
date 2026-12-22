package elliptic

import platform.Foundation.NSUserDefaults
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import kotlinx.cinterop.readBytes
import platform.Foundation.*

/** Implemented by the iOS host using AVAudioEngine. */
interface NativeAudioDriver {
    fun start()
    fun enqueue(interleaved: FloatArray): Boolean
    fun playedFrames(): Long
    fun isBluetooth(): Boolean
    fun pause()
    fun close()
}
private var driverFactory: ((Int) -> NativeAudioDriver)? = null
private var statusListener: ((String) -> Unit)? = null
fun configureIosAudio(factory: (Int) -> NativeAudioDriver, listener: (String) -> Unit) {
    driverFactory = factory
    statusListener = listener
}
actual fun playbackStatusChanged(status: PlayStatus) { statusListener?.invoke(status.name) }
actual class SettingsStore actual constructor() {
    actual fun read(): String? = NSUserDefaults.standardUserDefaults.stringForKey("elliptic.settings")
    actual fun write(value: String) { NSUserDefaults.standardUserDefaults.setObject(value, forKey = "elliptic.settings") }
}
actual class PlatformOutput actual constructor(rate: Int) {
    private val driver = requireNotNull(driverFactory) { "iOS audio driver is not configured" }(rate)
    actual fun playedFrames() = driver.playedFrames()
    actual fun isBluetooth() = driver.isBluetooth()
    actual fun start() = driver.start()
    actual suspend fun write(buffer: FloatArray) {
        while (!driver.enqueue(buffer)) delay(3)
    }
    actual fun pause() = driver.pause()
    actual fun close() = driver.close()
}

@OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
internal actual fun soundStoragePath(): String =
    platform.Foundation.NSHomeDirectory() + "/Library/Application Support/EllipticTunes"

@OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
internal actual suspend fun fetchSoundPack(url: String, maxBytes: Int, progress: (Int) -> Unit): ByteArray =
    kotlinx.coroutines.coroutineScope {
        var active: NSURLSessionDataTask? = null
        val monitor = launch {
            while (isActive) {
                val received = active?.countOfBytesReceived ?: 0L
                progress(received.coerceIn(0L,maxBytes.toLong()).toInt())
                delay(150)
            }
        }
        try {
            kotlinx.coroutines.suspendCancellableCoroutine { continuation ->
                require(url.startsWith("https://"))
                val address = requireNotNull(NSURL.URLWithString(url))
                val task = NSURLSession.sharedSession.dataTaskWithURL(address) { data, response, error ->
                    try {
                        val http = response as? NSHTTPURLResponse
                        require(error == null && http != null && http.statusCode == 200L && http.URL?.scheme == "https")
                        require(data != null && data.length.toLong() in 1..maxBytes.toLong())
                        val bytes = requireNotNull(data.bytes).readBytes(data.length.toInt())
                        continuation.resumeWith(Result.success(bytes))
                    } catch (e: Exception) { continuation.resumeWith(Result.failure(e)) }
                }
                active = task
                continuation.invokeOnCancellation { task.cancel() }
                task.resume()
            }
        } finally { monitor.cancel() }
    }
