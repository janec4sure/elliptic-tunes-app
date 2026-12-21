package elliptic

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

@Serializable private data class PresetDocument(val format: String = "elliptic-tunes-preset",
    val version: Int = 2, val name: String, val config: GenerationConfig)

interface PresetFileDriver {
    fun importFile()
    fun exportFile(name: String, content: String)
}

data class ImportedPreset(val name: String, val config: GenerationConfig)

object PresetFiles {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }
    var driver: PresetFileDriver? = null
    private val incoming = MutableStateFlow<ImportedPreset?>(null)
    val pending = incoming.asStateFlow()
    private val failure = MutableStateFlow<String?>(null)
    val error = failure.asStateFlow()

    fun encode(name: String, config: GenerationConfig): String =
        json.encodeToString(PresetDocument.serializer(), PresetDocument(name = name, config = config))

    fun receive(content: String) {
        try {
            require(content.length <= 1_000_000) { "Preset file is too large" }
            val doc = json.decodeFromString<PresetDocument>(content)
            require(doc.format == "elliptic-tunes-preset" && doc.version in 1..2) { "Unsupported preset file" }
            require(doc.name.isNotBlank()) { "Preset has no name" }
            incoming.value = ImportedPreset(doc.name.trim().take(60), if (doc.version == 1) doc.config.migrateTrackMix() else doc.config.validated())
        } catch (e: Exception) {
            failure.value = e.message ?: "Could not read preset"
        }
    }
    fun clear() { incoming.value = null }
    fun dismissError() { failure.value = null }
}
