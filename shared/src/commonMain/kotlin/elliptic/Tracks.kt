package elliptic

import kotlinx.serialization.Serializable
import kotlin.math.abs

@Serializable enum class TrackRole { Melody, Harmony, Bass, Drums, Atmosphere, FX }
@Serializable enum class TrackParticipation { Auto, On, Off }
@Serializable enum class TrackEvolution { Evolving, Fixed }

/** A track is a musical part. Its ID survives renaming and reordering. */
@Serializable data class MusicTrack(
    val id: String,
    val name: String,
    val role: TrackRole,
    val instrument: Instrument = Instrument(),
    val participation: TrackParticipation = TrackParticipation.Auto,
    val sections: Map<SectionType, Boolean> = emptyMap(),
    val evolution: TrackEvolution = TrackEvolution.Evolving,
    val follows: String? = null,
    val transpose: Int = 0,
    val density: Double? = null,
    val bassPattern: BassPattern? = null,
    val texture: Texture? = null,
    val drumGroove: DrumGroove? = null,
    val legacy: Boolean = false,
    val drumParts: Set<Drum> = emptySet(),
    val reverbSend: Double = 0.0,
    val delaySend: Double = 0.0,
    val evolutionRules: Map<EvolutionKey,EvolutionRule> = emptyMap()
) {
    fun participates(section: ArrangementSection, arrangementEnabled: Boolean): Boolean = when(participation) {
        TrackParticipation.On -> true
        TrackParticipation.Off -> false
        TrackParticipation.Auto -> if (!arrangementEnabled) true else sections[section.type] ?:
            if (legacy) {
                if (role == TrackRole.Drums) section.drums else role.voice() in section.layers
            } else when(role) {
                TrackRole.Atmosphere -> section.energy >= 0.25
                TrackRole.FX -> section.type in setOf(SectionType.Build,SectionType.Drop,SectionType.Return)
                TrackRole.Bass -> Voice.Bass in section.layers && section.energy >= 0.6
                TrackRole.Drums -> section.drums && section.energy >= 0.5
                else -> role.voice() in section.layers
            }
    }
}

fun TrackRole.voice(): Voice = when(this) {
    TrackRole.Bass -> Voice.Bass
    TrackRole.Harmony, TrackRole.Atmosphere -> Voice.Harmony
    else -> Voice.Melody
}

@Serializable data class TrackMixSettings(
    val roleGains: Map<TrackRole,Double> = emptyMap(),
    val reverbReturn: Double = 1.0, val delayReturn: Double = 1.0
) {
    fun validated() = copy(roleGains = roleGains.mapValues { it.value.coerceIn(0.0,1.5) },
        reverbReturn = reverbReturn.coerceIn(0.0,1.0), delayReturn = delayReturn.coerceIn(0.0,1.0))
}

const val MAX_TRACKS = 16

/** Legacy presets stay in their original format until a user edits tracks. */
fun GenerationConfig.resolvedTracks(): List<MusicTrack> = tracks ?: listOf(
    MusicTrack("melody","Melody",TrackRole.Melody,melody,
        if (Voice.Melody in enabledLayers) TrackParticipation.Auto else TrackParticipation.Off,legacy = true),
    MusicTrack("harmony","Harmony",TrackRole.Harmony,harmony,
        if (Voice.Harmony in enabledLayers) TrackParticipation.Auto else TrackParticipation.Off,legacy = true),
    MusicTrack("bass","Bass",TrackRole.Bass,bass,
        if (Voice.Bass in enabledLayers) TrackParticipation.Auto else TrackParticipation.Off,legacy = true),
    MusicTrack("drums","Drums",TrackRole.Drums,Instrument(Wave.Sine,gain = 0.95),
        if (drumsEnabled) TrackParticipation.Auto else TrackParticipation.Off,legacy = true)
)

fun newTrack(role: TrackRole, existing: List<MusicTrack>): MusicTrack {
    var id: String
    do { id = "track-" + kotlin.random.Random.nextLong().toString(16) }
    while (existing.any { it.id == id })
    val sound = when(role) {
        TrackRole.Bass -> Instrument(timbre = SynthTimbre.WarmBass, gain = 0.7)
        TrackRole.Harmony, TrackRole.Atmosphere -> Instrument(timbre = SynthTimbre.CloudPad,
            envelope = Envelope(0.3,0.5,0.7,0.8),gain = 0.3, effects = Effects(reverb = 0.2))
        TrackRole.Drums -> Instrument(Wave.Sine,gain = 0.65)
        else -> Instrument(timbre = SynthTimbre.Pluck,gain = 0.3)
    }
    return MusicTrack(id,role.name,role,sound,drumGroove = if (role == TrackRole.Drums) DrumGroove.Backbeat else null)
}

internal fun GenerationConfig.validTracks(): List<MusicTrack>? {
    val retained = tracks?.distinctBy { it.id }?.filter { it.id.isNotBlank() }?.take(MAX_TRACKS) ?: return null
    return retained.map { t ->
        t.copy(name = t.name.trim().take(48).ifEmpty { t.role.name }, transpose = t.transpose.coerceIn(-24,24),
            density = t.density?.coerceIn(0.0,1.0),
            reverbSend = t.reverbSend.coerceIn(0.0,1.0), delaySend = t.delaySend.coerceIn(0.0,1.0),
            evolutionRules = validateRules(t.evolutionRules),
            follows = t.follows?.takeUnless { it == t.id || retained.none { other -> other.id == it && other.follows == null } },
            instrument = t.instrument.copy(gain = t.instrument.gain.coerceIn(0.0,1.0),
                pan = t.instrument.pan.coerceIn(-1.0,1.0),
                stereoWidth = t.instrument.stereoWidth.coerceIn(0.0,1.0),
                synthSpread = t.instrument.synthSpread.coerceIn(0.0,1.0), cutoff = t.instrument.cutoff.coerceIn(40.0,20000.0),
                sample = t.instrument.sample?.takeIf { InstrumentCatalog.find(it) != null },
                effects = t.instrument.effects.validated()))
    }
}

private fun MusicTrack.gainKey() = when(role) {
    TrackRole.Drums -> EvolutionKey.DrumLevel
    TrackRole.Bass -> EvolutionKey.BassGain
    TrackRole.Harmony, TrackRole.Atmosphere -> EvolutionKey.HarmonyGain
    else -> EvolutionKey.MelodyGain
}

internal fun trackEffectKeys(role: TrackRole): List<EvolutionKey> = when(role) {
    TrackRole.Drums -> listOf(EvolutionKey.DrumEcho,EvolutionKey.DrumReverb,EvolutionKey.DrumDelay,EvolutionKey.DrumFeedback,EvolutionKey.DrumRoom)
    TrackRole.Bass -> listOf(EvolutionKey.BassEcho,EvolutionKey.BassReverb,EvolutionKey.BassDelay,EvolutionKey.BassFeedback,EvolutionKey.BassRoom)
    TrackRole.Harmony, TrackRole.Atmosphere -> listOf(EvolutionKey.HarmonyEcho,EvolutionKey.HarmonyReverb,EvolutionKey.HarmonyDelay,EvolutionKey.HarmonyFeedback,EvolutionKey.HarmonyRoom)
    else -> listOf(EvolutionKey.MelodyEcho,EvolutionKey.MelodyReverb,EvolutionKey.MelodyDelay,EvolutionKey.MelodyFeedback,EvolutionKey.MelodyRoom)
}

/** Apply explicit capability mutes to the effective scene, leaving the preset intact. */
internal fun GenerationConfig.applyTrackMutes(): GenerationConfig {
    val list = tracks ?: return this
    if (!evolution.enabled) return this
    return copy(tracks = list.map { t ->
        val rules = evolution.forTrack(t)
        val keys = trackEffectKeys(t.role)
        var fx = t.instrument.effects
        if (rules.rule(keys[0]).mode == EvolutionMode.Off) fx = fx.copy(echo = 0.0)
        if (rules.rule(keys[1]).mode == EvolutionMode.Off) fx = fx.copy(reverb = 0.0)
        t.copy(instrument = t.instrument.copy(
            gain = if (rules.rule(t.gainKey()).mode == EvolutionMode.Off) 0.0 else t.instrument.gain,
            effects = fx))
    })
}

fun GenerationConfig.instrumentFor(event: ScoreEvent): Instrument {
    val track = event.trackId?.let { id -> tracks?.firstOrNull { it.id == id } }
    val sound = track?.instrument ?: instrument(event.voice)
    return if (event.response && (track == null || track.legacy))
        sound.copy(sample = "shakuhachi",envelope = InstrumentCatalog.find("shakuhachi")!!.envelope,gain = sound.gain*0.7)
    else sound
}

/** Vary one eligible track at a time, retaining the others until a later scene. */
internal fun evolveTracks(base: GenerationConfig, phrase: Long, previous: List<MusicTrack>?): List<MusicTrack>? {
    val tracks = base.tracks ?: return null
    val settings = base.evolution
    if (!settings.enabled || settings.amount <= 0) return tracks
    fun hash(salt: Int): UInt {
        var x = base.seed.toUInt() xor (phrase.toUInt()*2654435761u) xor salt.toUInt()
        x = (x xor (x shr 16))*0x7feb352du
        return x xor (x shr 15)
    }
    val result = tracks.map { t ->
        val old = previous?.firstOrNull { it.id == t.id }
        if (old == null || t.evolution == TrackEvolution.Fixed || t.participation == TrackParticipation.Off)
            t else t.copy(instrument = old.instrument)
    }.toMutableList()
    val eligible = result.indices.filter {
        val t = result[it]
        t.evolution == TrackEvolution.Evolving && t.participation != TrackParticipation.Off
    }
    if (eligible.isEmpty()) return result
    val index = eligible[(hash(1).toLong()%eligible.size).toInt()]
    val t = result[index]
    val original = tracks[index].instrument
    val v = t.role.voice()
    val panKey = if (t.role == TrackRole.Drums) EvolutionKey.DrumPan else when(v) { Voice.Melody -> EvolutionKey.MelodyPan; Voice.Bass -> EvolutionKey.BassPan; Voice.Harmony -> EvolutionKey.HarmonyPan }
    val gainKey = if (t.role == TrackRole.Drums) EvolutionKey.DrumLevel else when(v) {
        Voice.Melody -> EvolutionKey.MelodyGain; Voice.Bass -> EvolutionKey.BassGain; Voice.Harmony -> EvolutionKey.HarmonyGain
    }
    val cutoffKey = when(v) { Voice.Melody -> EvolutionKey.MelodyCutoff; Voice.Bass -> EvolutionKey.BassCutoff; Voice.Harmony -> EvolutionKey.HarmonyCutoff }
    val soundKey = when(v) { Voice.Melody -> EvolutionKey.MelodySound; Voice.Bass -> EvolutionKey.BassSound; Voice.Harmony -> EvolutionKey.HarmonySound }
    val trackSettings = settings.forTrack(t)
    fun allowed(key: EvolutionKey, inactive: Boolean = false) = trackSettings.permits(key,inactive)
    val d = (hash(2).toDouble()/4294967296.0*2-1)*settings.amount
    fun bounded(key: EvolutionKey, value: Double): Double {
        val rule = trackSettings.rule(key)
        return value.coerceIn(rule.low ?: key.minimum,rule.high ?: key.maximum)
    }
    val effectKeys = trackEffectKeys(t.role)
    val fx = original.effects
    val effectValues = listOf(fx.echo,fx.reverb,fx.delayMs,fx.feedback,fx.room)
    val effectChoices = effectKeys.filterIndexed { index, key ->
        val inactive = when(index) {
            0 -> fx.echo == 0.0
            1 -> fx.reverb == 0.0
            2,3 -> fx.echo == 0.0
            else -> fx.reverb == 0.0
        }
        allowed(key,inactive || effectValues[index] == 0.0)
    }
    val choices = (if (t.role == TrackRole.Drums) listOf(panKey,gainKey) else listOf(panKey,gainKey,cutoffKey,soundKey)).filter {
        allowed(it, (it == gainKey && original.gain == 0.0) || (it == panKey && original.pan == 0.0) ||
            (it == cutoffKey && original.cutoff == 0.0) || (it == soundKey && original.gain == 0.0))
    } + effectChoices
    if (choices.isEmpty()) return result
    val i = t.instrument
    val key = choices[(hash(3).toLong()%choices.size).toInt()]
    val sound = when(key) {
        panKey -> i.copy(pan = bounded(key,original.pan+d*0.5))
        gainKey -> {
            val gain = if (original.gain == 0.0 && trackSettings.rule(key).allowInactive) {
                if (hash(5)%4u == 0u) 0.0 else {
                    val rule = trackSettings.rule(key)
                    val low = rule.low ?: 0.0
                    val high = maxOf(low,rule.high ?: 0.5)
                    low+(high-low)*(hash(6).toDouble()/4294967296.0)
                }
            } else original.gain*(1+d*0.5)
            i.copy(gain = bounded(key,gain))
        }
        cutoffKey -> i.copy(cutoff = bounded(key,original.cutoff*(1+d*0.7)))
        in effectKeys -> {
            val field = effectKeys.indexOf(key)
            val value = if (effectValues[field] == 0.0 && trackSettings.rule(key).allowInactive) {
                val rule = trackSettings.rule(key)
                val low = rule.low ?: key.minimum
                val high = maxOf(low,rule.high ?: (key.minimum+(key.maximum-key.minimum)*0.4))
                low+(high-low)*hash(6).toDouble()/4294967296.0
            } else effectValues[field]+d*(key.maximum-key.minimum)*0.22
            val x = bounded(key,value)
            val current = i.effects
            i.copy(effects = when(field) {
                0 -> current.copy(echo = x)
                1 -> current.copy(reverb = x)
                2 -> current.copy(delayMs = x)
                3 -> current.copy(feedback = x)
                else -> current.copy(room = x)
            })
        }
        else -> {
            val sounds = EvolutionSounds.selected(settings,v)
            if (t.role == TrackRole.Drums || sounds.isEmpty()) i else {
                val s = sounds[(hash(4).toLong()%sounds.size).toInt()]
                i.copy(sample = s.sample,timbre = s.timbre,wave = s.wave,envelope = s.envelope,harmonicContent = s.harmonicContent)
            }
        }
    }
    result[index] = t.copy(instrument = sound)
    return result
}

/** Apply legacy role switches to migrated tracks while respecting explicit track overrides. */
internal fun GenerationConfig.withLegacyTrackSwitches(base: GenerationConfig): GenerationConfig {
    val list = tracks ?: return this
    return copy(tracks = list.map { t ->
        if (!t.legacy || t.participation != TrackParticipation.Auto) t else {
            val wasOn = if (t.role == TrackRole.Drums) base.drumsEnabled else t.role.voice() in base.enabledLayers
            val on = if (t.role == TrackRole.Drums) drumsEnabled else t.role.voice() in enabledLayers
            if (wasOn && !on) t.copy(participation = TrackParticipation.Off) else t
        }
    })
}

/** Track labels are presentation metadata and must never invalidate scheduled audio. */
internal fun GenerationConfig.audioSettings(): GenerationConfig =
    copy(volume = 1.0, tracks = resolvedTracks().map { it.copy(name = "") })

/** Adopt the shared mix once for legacy presets. Explicit track mixes are preserved. */
fun GenerationConfig.migrateTrackMix(): GenerationConfig {
    return copy(tracks = resolvedTracks().map { it.copy(
        reverbSend = when(it.role) { TrackRole.Harmony -> 0.16; TrackRole.Melody -> 0.10; TrackRole.Drums -> 0.035; else -> 0.0 },
        delaySend = if (it.role == TrackRole.Melody) 0.06 else 0.0
    ) }).validated()
}

/** Spatial controls can be applied to sounding voices without rebuilding the score. */
internal fun GenerationConfig.withoutSpatialControls(): GenerationConfig {
    fun plain(i: Instrument) = i.copy(pan = 0.0,stereoWidth = 1.0,synthSpread = 0.0)
    return copy(melody = plain(melody),bass = plain(bass),harmony = plain(harmony),
        tracks = tracks?.map { it.copy(instrument = plain(it.instrument)) })
}
