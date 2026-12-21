package elliptic.android

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import elliptic.UpdateDriver
import elliptic.Updates
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Downloads only the named release assets and lets Android perform the installation. */
class ReleaseUpdater(private val activity: Activity) : UpdateDriver {
    private val pm get() = activity.packageManager
    private val appId get() = activity.packageName
    private val dir get() = File(activity.cacheDir,"app-updates").apply { mkdirs() }
    private var awaitingPermission: File? = null

    @Suppress("DEprecation")
    private fun installed(): PackageInfo = pm.getPackageInfo(appId,
        if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES)
    @Suppress("DEPRECATION")
    private fun versionCode(p: PackageInfo) = if (Build.VERSION.SDK_INT >= 28) p.longVersionCode else p.versionCode.toLong()
    @Suppress("DEPRECATION")
    private fun signers(p: PackageInfo): Set<String> =
        (if (Build.VERSION.SDK_INT >= 28) p.signingInfo?.apkContentsSigners else p.signatures)
            ?.map { it.toByteArray().toHex() }?.toSet() ?: emptySet()
    private fun ByteArray.toHex() = joinToString("") { "%02x".format(it.toInt() and 255) }

    private fun connection(url: String): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 30000
        c.setRequestProperty("User-Agent","EllipticTunes-Update")
        return c
    }
    override fun check() {
        Thread {
            try {
                val c = connection("https://api.github.com/repos/janec4sure/elliptic-tunes-app/releases/latest")
                try {
                    c.setRequestProperty("Accept","application/vnd.github+json")
                    check(c.responseCode == 200)
                    val body = c.inputStream.bufferedReader().use { it.readText().also { s -> require(s.length <= 100000) } }
                    Updates.receive(body,installed().versionName ?: "")
                } finally { c.disconnect() }
            } catch (_: Exception) { Updates.fail("Could not check GitHub Releases. Check your connection and try again.") }
        }.start()
    }

    private fun download(url: String, file: File, limit: Long) {
        val c = connection(url)
        try {
            check(c.responseCode == 200 && c.url.protocol == "https")
            require(c.contentLengthLong <= limit)
            c.inputStream.use { input -> file.outputStream().use { output ->
                val buf = ByteArray(32768)
                var total = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    require(total <= limit)
                    output.write(buf,0,n)
                }
            } }
        } finally { c.disconnect() }
    }

    @Suppress("DEPRECATION")
    private fun verify(file: File) {
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val archive = requireNotNull(pm.getPackageArchiveInfo(file.absolutePath,flags))
        val current = installed()
        require(archive.packageName == appId && versionCode(archive) > versionCode(current))
        val expected = signers(current)
        require(expected.isNotEmpty() && signers(archive) == expected)
    }

    override fun openRelease(tag: String) {
        if (Updates.version(tag) == null || !Updates.newer(tag,installed().versionName ?: "")) return
        Updates.working("Downloading and verifying update…")
        Thread {
            val apk = File(dir,"update.apk")
            val sums = File(dir,"SHA256SUMS")
            try {
                val name = "EllipticTunes-$tag.apk"
                val base = "https://github.com/janec4sure/elliptic-tunes-app/releases/download/$tag"
                download("$base/SHA256SUMS",sums,4096)
                val expected = sums.readLines().map { it.trim().split(Regex("\\s+")) }
                    .single { it.size == 2 && it[1].removePrefix("*") == name }[0].lowercase()
                require(expected.matches(Regex("[a-f0-9]{64}")))
                download("$base/$name",apk,200L*1024*1024)
                val digest = MessageDigest.getInstance("SHA-256")
                apk.inputStream().use { input ->
                    val buf = ByteArray(32768)
                    while (true) { val n = input.read(buf); if (n < 0) break; digest.update(buf,0,n) }
                }
                require(digest.digest().toHex() == expected)
                verify(apk)
                sums.delete()
                activity.runOnUiThread { if (!activity.isFinishing && !activity.isDestroyed) install(apk) }
            } catch (_: Exception) {
                apk.delete(); sums.delete()
                Updates.fail("Update verification or download failed. Try again later.")
            }
        }.start()
    }

    private fun install(apk: File) {
        try {
            verify(apk)
            if (!pm.canRequestPackageInstalls()) {
                awaitingPermission = apk
                Updates.fail("Allow installs from Elliptic Tunes, then return to the app.")
                activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:$appId")))
                return
            }
            val uri = FileProvider.getUriForFile(activity,"${appId}.presets",apk)
            activity.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            Updates.fail("Update handed to the Android installer.")
        } catch (_: Exception) { Updates.fail("Android could not open the verified update.") }
    }

    fun resume() {
        val apk = awaitingPermission ?: return
        awaitingPermission = null
        if (pm.canRequestPackageInstalls()) install(apk)
        else Updates.fail("Allow installs from Elliptic Tunes to install updates.")
    }
}
