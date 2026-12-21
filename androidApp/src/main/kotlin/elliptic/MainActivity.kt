package elliptic.android

import android.app.Application
import android.os.Bundle
import android.os.Build
import android.content.pm.ActivityInfo
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import java.io.File
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import elliptic.*

class TunesApplication : Application() {
    override fun onCreate() { super.onCreate(); initializeAndroid(this) }
}
class MainActivity : ComponentActivity() {
    private lateinit var updater: ReleaseUpdater
    private val displays by lazy { getSystemService(DisplayManager::class.java) }
    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = updateHdrMode()
        override fun onDisplayRemoved(displayId: Int) = updateHdrMode()
        override fun onDisplayChanged(displayId: Int) = updateHdrMode()
    }
    private fun updateHdrMode() {
        if (Build.VERSION.SDK_INT >= 34) {
            val mode = if (window.decorView.display?.isHdr == true) ActivityInfo.COLOR_MODE_HDR
                else ActivityInfo.COLOR_MODE_DEFAULT
            if (window.colorMode != mode) window.colorMode = mode
            if (Build.VERSION.SDK_INT >= 35) {
                // Limit requested HDR headroom without changing the app's SDR colors.
                val headroom = if (mode == ActivityInfo.COLOR_MODE_HDR) HighlightBrightness.maxGain else 0f
                if (window.desiredHdrHeadroom != headroom) window.desiredHdrHeadroom = headroom
            }
        }
    }
    override fun onStart() {
        super.onStart()
        displays.registerDisplayListener(displayListener, Handler(Looper.getMainLooper()))
        window.decorView.post { updateHdrMode() }
    }
    override fun onStop() {
        displays.unregisterDisplayListener(displayListener)
        super.onStop()
    }
    private val openPreset = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { runCatching {
            val content = contentResolver.openInputStream(it)?.bufferedReader()?.use { reader ->
                val buffer = CharArray(1_000_001)
                var count = 0
                while (count < buffer.size) {
                    val n = reader.read(buffer, count, buffer.size-count)
                    if (n < 0) break
                    count += n
                }
                String(buffer, 0, count)
            } ?: error("Could not open preset")
            PresetFiles.receive(content)
        }.onFailure { PresetFiles.receive("") } }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        updater = ReleaseUpdater(this)
        Updates.driver = updater
        Updates.check()
        PresetFiles.driver = object : PresetFileDriver {
            override fun importFile() { openPreset.launch(arrayOf("*/*")) }
            override fun exportFile(name: String, content: String) {
                runCatching {
                    val dir = File(cacheDir, "shared-presets").apply { mkdirs() }
                    val file = File(dir, name.replace(Regex("[^a-zA-Z0-9 _-]"), "_")+".etpreset")
                    file.writeText(content)
                    val uri = FileProvider.getUriForFile(this@MainActivity, "${packageName}.presets", file)
                    val intent = Intent(Intent.ACTION_SEND).setType(PRESET_MIME)
                        .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    startActivity(Intent.createChooser(intent, "Share preset"))
                }.onFailure { PresetFiles.receive("") }
            }
        }
        if (savedInstanceState == null) readIncoming(intent)
        setContent { TunesApp() }
    }
    override fun onResume() { super.onResume(); if (::updater.isInitialized) updater.resume() }
    override fun onDestroy() {
        if (Updates.driver === updater) Updates.driver = null
        super.onDestroy()
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); readIncoming(intent) }
    private fun readIncoming(intent: Intent?) {
        val uri = when (intent?.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            else -> null
        } ?: return
        if (uri.scheme !in listOf("content", "file")) return
        runCatching {
            val content = contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                val buffer = CharArray(1_000_001)
                var count = 0
                while (count < buffer.size) {
                    val n = reader.read(buffer, count, buffer.size-count)
                    if (n < 0) break
                    count += n
                }
                String(buffer, 0, count)
            }
                ?: error("Could not open preset")
            PresetFiles.receive(content)
        }.onFailure { PresetFiles.receive("") }
    }
}
