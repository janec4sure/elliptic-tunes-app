package elliptic

import platform.Foundation.NSUserDefaults
import kotlinx.coroutines.delay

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
