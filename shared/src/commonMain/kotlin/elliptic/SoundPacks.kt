package elliptic

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import okio.Source
import okio.HashingSource
import okio.buffer
import okio.blackholeSink
import okio.Buffer
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.ByteString.Companion.toByteString

internal expect fun soundStoragePath(): String
internal expect suspend fun fetchSoundPack(url: String, maxBytes: Int, progress: (Int) -> Unit): ByteArray

data class PackStatus(val installed: Set<String> = emptySet(), val busy: String? = null,
    val message: String? = null, val mirror: String = "", val receivedBytes: Int = 0)

object SoundPacks {
    private val fs = FileSystem.SYSTEM
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutable = MutableStateFlow(PackStatus())
    val status = mutable.asStateFlow()
    private val directory: Path get() = soundStoragePath().toPath() / "sound-packs"
    private fun file(id: String) = directory / "$id.etpack"
    private var initialized = false
    fun refresh() {
        if (initialized) return
        runCatching {
            val installed = PackCatalog.packs.filter { spec ->
                runCatching { verifyStoredPack(spec); true }.getOrDefault(false)
            }.map { it.id }.toSet()
            val mirrorFile = directory / "mirror.txt"
            val mirror = if (fs.exists(mirrorFile)) fs.read(mirrorFile) { readUtf8() } else ""
            mutable.update { it.copy(installed = installed,mirror = mirror) }
            initialized = true
        }
    }
    fun setMirror(value: String) {
        val url = value.trim().trimEnd('/')
        if (url.isNotEmpty() && !url.startsWith("https://")) {
            mutable.update { it.copy(message = "Use an HTTPS mirror URL.") }; return
        }
        scope.launch {
            runCatching {
                fs.createDirectories(directory)
                fs.write(directory / "mirror.txt") { writeUtf8(url) }
                mutable.update { it.copy(mirror = url,message = "Mirror saved.") }
            }.onFailure { mutable.update { it.copy(message = "Could not save mirror.") } }
        }
    }
    fun download(id: String, useMirror: Boolean = false) {
        val spec = PackCatalog.find(id) ?: return
        if (mutable.value.busy != null) return
        val mirror = mutable.value.mirror
        if (useMirror && !mirror.startsWith("https://")) {
            mutable.update { it.copy(message = "Configure an HTTPS mirror first.") }; return
        }
        mutable.update { it.copy(busy = id,receivedBytes = 0,message = "Downloading ${spec.title}…") }
        scope.launch {
            val temp = directory / "$id.part"
            try {
                val bytes = fetchSoundPack(if (useMirror) "$mirror/${spec.asset}" else spec.releaseUrl,spec.bytes) { received ->
                    mutable.update { it.copy(receivedBytes = received.coerceIn(0,spec.bytes)) }
                }
                verifyPack(spec,bytes)
                fs.createDirectories(directory)
                fs.write(temp) { write(bytes) }
                fs.atomicMove(temp,file(id))
                mutable.update { it.copy(installed = it.installed+id,busy = null,message = "${spec.title} installed.") }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                runCatching { fs.delete(temp, mustExist = false) }
                mutable.update { it.copy(busy = null,message = "Download failed or failed verification. Try again.") }
            }
        }
    }
    fun remove(id: String) {
        if (PackCatalog.find(id) == null || mutable.value.busy != null) return
        scope.launch {
            runCatching { fs.delete(file(id),mustExist = false) }
                .onSuccess { mutable.update { it.copy(installed = it.installed-id,message = "Pack removed.") } }
                .onFailure { mutable.update { it.copy(message = "Could not remove pack.") } }
        }
    }
    private fun verifyStoredPack(spec: PackSpec) {
        val path = file(spec.id)
        require(fs.metadata(path).size == spec.bytes.toLong())
        val hashing = HashingSource.sha256(fs.source(path))
        val input = hashing.buffer()
        try { input.readAll(blackholeSink()) } finally { input.close() }
        require(hashing.hash.hex() == spec.sha256)
    }

    /** Read only requested WAVs. Large packs must never be copied into a single byte array. */
    internal fun read(id: String, patches: List<SamplePatch>): Map<String,ByteArray> {
        val spec = requireNotNull(PackCatalog.find(id))
        val expected = InstrumentCatalog.patches.filter { it.pack == id }.flatMap { p ->
            p.roots.keys.map { "${p.id}-$it.wav" }
        }.toSet()
        val wanted = patches.flatMap { p -> p.roots.keys.map { "${p.id}-$it.wav" } }.toSet()
        return readSelectedPack(fs.source(file(id)),spec,expected,wanted)
    }

    internal fun readBreak(): ByteArray {
        val spec = requireNotNull(PackCatalog.find("break-recordings"))
        val files = setOf("eatme-108.wav")
        return readSelectedPack(fs.source(file(spec.id)),spec,files,files).getValue("eatme-108.wav")
    }
}

internal fun readSelectedPack(source: Source, spec: PackSpec, expected: Set<String>,
    wanted: Set<String>): Map<String,ByteArray> {
    require(wanted.all { it in expected })
    val result = mutableMapOf<String,ByteArray>()
    val seen = mutableSetOf<String>()
    val hashing = HashingSource.sha256(source)
    val input = hashing.buffer()
    try {
        require(input.readUtf8(8) == "ETPACK1\n" && input.readInt() == expected.size)
        repeat(expected.size) {
            val length = input.readInt()
            require(length in 1..128)
            val name = input.readUtf8(length.toLong())
            val size = input.readInt()
            require(name in expected && seen.add(name) && size in 44..16_000_000)
            if (name in wanted) result[name] = input.readByteArray(size.toLong())
            else input.skip(size.toLong())
        }
        require(input.exhausted())
    } finally { input.close() }
    require(hashing.hash.hex() == spec.sha256 && result.keys == wanted)
    return result
}

internal fun verifyPack(spec: PackSpec, bytes: ByteArray) {
    require(bytes.size == spec.bytes && bytes.toByteString().sha256().hex() == spec.sha256)
    unpackSoundPack(bytes,spec.id)
}
internal fun unpackSoundPack(bytes: ByteArray, id: String): Map<String,ByteArray> {
    val expected = if (id == "break-recordings") setOf("eatme-108.wav") else InstrumentCatalog.patches.filter { it.pack == id }.flatMap { p ->
        p.roots.keys.map { "${p.id}-$it.wav" }
    }.toSet()
    val buffer = Buffer().write(bytes)
    require(buffer.readUtf8(8) == "ETPACK1\n" && buffer.readInt() == expected.size)
    val result = mutableMapOf<String,ByteArray>()
    repeat(expected.size) {
        val length = buffer.readInt()
        require(length in 1..128)
        val name = buffer.readUtf8(length.toLong())
        val size = buffer.readInt()
        require(name in expected && name !in result && size in 44..16_000_000 && size.toLong() <= buffer.size)
        result[name] = buffer.readByteArray(size.toLong())
    }
    require(result.keys == expected && buffer.exhausted())
    return result
}

internal fun GenerationConfig.requiredPacks(): Set<String> =
    (listOf(melody,bass,harmony) + tracks.orEmpty().map { it.instrument })
        .mapNotNull { InstrumentCatalog.find(it.sample)?.pack }.toSet() +
        if ((breakSettings.enabled || breakSettings.allowEvolution) && breakSettings.source == BreakSource.EatMe)
            setOf("break-recordings") else emptySet()
