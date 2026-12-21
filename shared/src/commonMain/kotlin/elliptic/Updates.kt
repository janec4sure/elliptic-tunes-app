package elliptic

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

interface UpdateDriver {
    fun check()
    fun openRelease(tag: String)
}

data class UpdateStatus(val message: String = "Check GitHub Releases for a newer version.",
    val available: String? = null, val busy: Boolean = false)

@Serializable private data class GitHubRelease(val tag_name: String, val draft: Boolean = false,
    val prerelease: Boolean = false)

object Updates {
    var driver: UpdateDriver? = null
    private val mutable = MutableStateFlow(UpdateStatus())
    val status = mutable.asStateFlow()
    private val json = Json { ignoreUnknownKeys = true }
    private val versionPattern = Regex("""v(\d{1,6})\.(\d{1,6})\.(\d{1,6})""")
    fun version(tag: String): List<Int>? = versionPattern.matchEntire(tag)?.groupValues
        ?.drop(1)?.map { it.toInt() }
    fun newer(tag: String, current: String): Boolean {
        val a = version(tag) ?: return false
        val b = version("v" + current.removePrefix("v")) ?: return false
        for (i in a.indices) if (a[i] != b[i]) return a[i] > b[i]
        return false
    }
    fun check() {
        if (mutable.value.busy) return
        val d = driver ?: return
        mutable.value = UpdateStatus("Checking GitHub Releases…",busy = true)
        d.check()
    }
    fun receive(content: String, current: String) {
        try {
            require(content.length <= 100_000)
            val release = json.decodeFromString<GitHubRelease>(content)
            require(version(release.tag_name) != null && !release.draft && !release.prerelease)
            mutable.value = if (newer(release.tag_name,current))
                UpdateStatus("Version ${release.tag_name} is available.",release.tag_name)
            else UpdateStatus("You have the latest release.")
        } catch (_: Exception) { fail("Could not read the latest release.") }
    }
    fun working(message: String) { mutable.value = UpdateStatus(message,busy = true) }
    fun fail(message: String) { mutable.value = UpdateStatus(message) }
    fun ready(tag: String, message: String) { mutable.value = UpdateStatus(message,tag) }
    fun install() { mutable.value.available?.let { driver?.openRelease(it) } }
}
