package elliptic

import kotlinx.serialization.Serializable

fun Voice.soundUse(): SoundUse = when (this) {
    Voice.Melody -> SoundUse.Melody
    Voice.Bass -> SoundUse.Bass
    Voice.Harmony -> SoundUse.Harmony
}

fun TrackRole.soundUse(): SoundUse? = when (this) {
    TrackRole.Melody -> SoundUse.Melody
    TrackRole.Bass -> SoundUse.Bass
    TrackRole.Harmony -> SoundUse.Harmony
    TrackRole.Atmosphere -> SoundUse.Texture
    TrackRole.FX -> SoundUse.FX
    TrackRole.Drums -> null
}

/** Null on a track means inherit the selected palette for its role. */
@Serializable data class TrackPalette(val ids: List<String>, val exceptions: Set<String> = emptySet())
data class ResolvedPalette(val sounds: List<Instrument>, val usedFallback: Boolean)

object PaletteCatalog {
    val builtInNames = setOf("All instruments", "Curated", "Deep House", "Neuro DnB")
    private val curated = mapOf(
        SoundUse.Melody to listOf("steinway-grand","stereo-piano","stereo-vibraphone","koto","flute","synth-Pluck"),
        SoundUse.Bass to listOf("synth-WarmBass","wave-Sine","pizzicato-bass","synth-Reese"),
        SoundUse.Harmony to listOf("electric-piano","harp","steinway-grand","synth-CloudPad","synth-ElectricPiano"),
        SoundUse.Texture to listOf("synth-CloudPad","pipe-organ-quiet","cello","vocal-ah"),
        SoundUse.FX to listOf("synth-VocalFormant","vocal-cut","voice-echo","tubular-bells","wave-Saw")
    )
    private val house = mapOf(
        SoundUse.Melody to listOf("steinway-grand","stereo-piano","vocal-cut","synth-Pluck","synth-VocalFormant"),
        SoundUse.Bass to listOf("synth-WarmBass","wave-Sine","wave-Triangle"),
        SoundUse.Harmony to listOf("electric-piano","stereo-piano","synth-ElectricPiano","synth-Pluck"),
        SoundUse.Texture to listOf("synth-CloudPad","synth-VocalFormant","vocal-ah"),
        SoundUse.FX to listOf("vocal-cut","voice-echo","synth-VocalFormant")
    )
    private val neuro = mapOf(
        SoundUse.Melody to listOf("steinway-grand","synth-Pluck","synth-Supersaw","stereo-vibraphone"),
        SoundUse.Bass to listOf("synth-FoundationSub","synth-FoundationMid","synth-Reese","synth-Growl"),
        SoundUse.Harmony to listOf("synth-Pluck","synth-CloudPad","electric-piano"),
        SoundUse.Texture to listOf("synth-CloudPad","cello","pipe-organ-quiet"),
        SoundUse.FX to listOf("voice-echo","synth-VocalFormant","wave-Saw")
    )
    private val fallback = mapOf(
        SoundUse.Melody to "synth-Pluck", SoundUse.Bass to "synth-WarmBass",
        SoundUse.Harmony to "synth-ElectricPiano", SoundUse.Texture to "synth-CloudPad",
        SoundUse.FX to "synth-VocalFormant"
    )

    private fun entries(ids: List<String>, use: SoundUse, exceptions: Set<String> = emptySet()) =
        ids.distinct().mapNotNull { id -> InstrumentLibrary.find(id)?.takeIf {
            use in it.uses || id in exceptions
        } }

    fun builtIn(name: String, use: SoundUse): List<LibrarySound> {
        if (name == "All instruments") return InstrumentLibrary.sounds.filter { use in it.uses }
        val ids = when (name) { "Deep House" -> house; "Neuro DnB" -> neuro; else -> curated }[use].orEmpty()
        return entries(ids,use)
    }

    fun sets(settings: EvolutionSettings, use: SoundUse): List<InstrumentSet> {
        val custom = when (use) {
            SoundUse.Melody -> settings.melodySets
            SoundUse.Bass -> settings.bassSets
            SoundUse.Harmony -> settings.harmonySets
            else -> settings.extraSets[use].orEmpty()
        }
        return builtInNames.map { name -> InstrumentSet(name,builtIn(name,use).map { it.instrument }) } +
            custom.filter { it.name !in builtInNames }
    }

    fun selectedName(settings: EvolutionSettings, use: SoundUse): String = when (use) {
        SoundUse.Melody -> settings.melodySet
        SoundUse.Bass -> settings.bassSet
        SoundUse.Harmony -> settings.harmonySet
        else -> settings.extraSelections[use] ?: "Curated"
    }

    fun resolve(settings: EvolutionSettings, use: SoundUse, override: TrackPalette? = null,
                installed: Set<String> = SoundPacks.status.value.installed): ResolvedPalette {
        val name = selectedName(settings,use)
        val custom = sets(settings,use).firstOrNull { it.name == name }
        val customSounds = custom?.takeUnless { name in builtInNames }?.sounds.orEmpty()
            .map(InstrumentLibrary::migrate).associateBy(InstrumentLibrary::id)
        val candidates = if (override != null) entries(override.ids,use,override.exceptions)
            else if (name in builtInNames) builtIn(name,use)
            else entries(custom?.sounds.orEmpty().map(InstrumentLibrary::migrate).map(InstrumentLibrary::id),use,custom?.exceptions.orEmpty())
        val available = candidates.filter { InstrumentLibrary.available(it,installed) }
            .map { if (override == null) customSounds[it.id] ?: it.instrument else it.instrument }
        if (available.isNotEmpty()) return ResolvedPalette(available,false)
        val safe = requireNotNull(InstrumentLibrary.find(fallback.getValue(use)))
        check(use in safe.uses && safe.pack == null)
        return ResolvedPalette(listOf(safe.instrument),true)
    }

    fun migrateSets(sets: List<InstrumentSet>, use: SoundUse): List<InstrumentSet> =
        sets.take(16).mapNotNull { set ->
            val sounds = set.sounds.map(InstrumentLibrary::migrate).distinctBy(InstrumentLibrary::id)
                .filter { InstrumentLibrary.eligible(InstrumentLibrary.id(it),use,set.exceptions) }
            set.copy(sounds = sounds, exceptions = set.exceptions.intersect(sounds.map(InstrumentLibrary::id).toSet()))
                .takeIf { sounds.isNotEmpty() && it.name.isNotBlank() && it.name !in builtInNames }
        }.distinctBy { it.name }
}

fun EvolutionSettings.withPalette(use: SoundUse, sets: List<InstrumentSet>, selected: String): EvolutionSettings =
    when (use) {
        SoundUse.Melody -> copy(melodySets = sets, melodySet = selected)
        SoundUse.Bass -> copy(bassSets = sets, bassSet = selected)
        SoundUse.Harmony -> copy(harmonySets = sets, harmonySet = selected)
        else -> copy(extraSets = extraSets + (use to sets), extraSelections = extraSelections + (use to selected))
    }
