package elliptic

import kotlinx.serialization.Serializable
import kotlin.math.abs

@Serializable enum class EvolutionGroup { Melody, Harmony, Bass, Drums, Instruments, Effects, Tempo }
@Serializable enum class EvolutionMode { Evolving, Fixed, Off }
@Serializable enum class EvolutionKey(val group: EvolutionGroup, val minimum: Double = 0.0, val maximum: Double = 1.0) {
    Density(EvolutionGroup.Melody), Variation(EvolutionGroup.Melody), Rest(EvolutionGroup.Melody),
    Syncopation(EvolutionGroup.Melody), Swing(EvolutionGroup.Melody,0.0,0.45), Ornament(EvolutionGroup.Melody),
    ChordTension(EvolutionGroup.Harmony), ChordWeight(EvolutionGroup.Harmony),
    BassPatternChoice(EvolutionGroup.Bass), TextureChoice(EvolutionGroup.Harmony),
    DrumGrooveChoice(EvolutionGroup.Drums), DrumLevel(EvolutionGroup.Drums),
    DrumVariation(EvolutionGroup.Drums), DrumTone(EvolutionGroup.Drums),
    MelodyLayer(EvolutionGroup.Melody), BassLayer(EvolutionGroup.Bass),
    HarmonyLayer(EvolutionGroup.Harmony), DrumsLayer(EvolutionGroup.Drums),
    MelodySound(EvolutionGroup.Instruments), BassSound(EvolutionGroup.Instruments), HarmonySound(EvolutionGroup.Instruments),
    MelodyGain(EvolutionGroup.Instruments), BassGain(EvolutionGroup.Instruments), HarmonyGain(EvolutionGroup.Instruments),
    MelodyPan(EvolutionGroup.Instruments,-1.0,1.0), BassPan(EvolutionGroup.Instruments,-1.0,1.0),
    HarmonyPan(EvolutionGroup.Instruments,-1.0,1.0), DrumPan(EvolutionGroup.Instruments,-1.0,1.0),
    MelodyCutoff(EvolutionGroup.Instruments,40.0,20000.0), BassCutoff(EvolutionGroup.Instruments,40.0,20000.0),
    HarmonyCutoff(EvolutionGroup.Instruments,40.0,20000.0),
    MelodyEcho(EvolutionGroup.Effects), BassEcho(EvolutionGroup.Effects), HarmonyEcho(EvolutionGroup.Effects),
    DrumEcho(EvolutionGroup.Effects), MelodyReverb(EvolutionGroup.Effects), BassReverb(EvolutionGroup.Effects),
    HarmonyReverb(EvolutionGroup.Effects), DrumReverb(EvolutionGroup.Effects),
    MelodyDelay(EvolutionGroup.Effects,40.0,1500.0), BassDelay(EvolutionGroup.Effects,40.0,1500.0),
    HarmonyDelay(EvolutionGroup.Effects,40.0,1500.0), DrumDelay(EvolutionGroup.Effects,40.0,1500.0),
    MelodyFeedback(EvolutionGroup.Effects,0.0,0.85), BassFeedback(EvolutionGroup.Effects,0.0,0.85),
    HarmonyFeedback(EvolutionGroup.Effects,0.0,0.85), DrumFeedback(EvolutionGroup.Effects,0.0,0.85),
    MelodyRoom(EvolutionGroup.Effects), BassRoom(EvolutionGroup.Effects), HarmonyRoom(EvolutionGroup.Effects),
    DrumRoom(EvolutionGroup.Effects), ChorusMix(EvolutionGroup.Effects), ReverbSend(EvolutionGroup.Effects), DelaySend(EvolutionGroup.Effects), Warmth(EvolutionGroup.Effects), Noise(EvolutionGroup.Effects), Flutter(EvolutionGroup.Effects),
    DuckDepth(EvolutionGroup.Effects,0.0,18.0), DrumThreshold(EvolutionGroup.Drums,-40.0,0.0),
    DrumRatio(EvolutionGroup.Drums,1.0,8.0), EqLow(EvolutionGroup.Instruments,-12.0,12.0),
    EqMid(EvolutionGroup.Instruments,-12.0,12.0), EqHigh(EvolutionGroup.Instruments,-12.0,12.0),
    Tempo(EvolutionGroup.Tempo,40.0,240.0), HarmonyChange(EvolutionGroup.Harmony),
    BassArticulation(EvolutionGroup.Bass)
}

@Serializable data class EvolutionRule(
    val mode: EvolutionMode = EvolutionMode.Evolving,
    val low: Double? = null, val high: Double? = null,
    val allowInactive: Boolean = false
)
@Serializable data class InstrumentSet(val name: String, val sounds: List<Instrument>)
private fun migrateSets(sets: List<InstrumentSet>) = sets.take(16).map { set ->
    set.copy(sounds = set.sounds.map(InstrumentLibrary::migrate).distinctBy(InstrumentLibrary::id))
}
@Serializable data class EvolutionSettings(
    val enabled: Boolean = true, val amount: Double = 0.12,
    val fixedGroups: Set<EvolutionGroup> = emptySet(),
    val rules: Map<EvolutionKey,EvolutionRule> = emptyMap(),
    val melodySets: List<InstrumentSet> = emptyList(),
    val bassSets: List<InstrumentSet> = emptyList(),
    val harmonySets: List<InstrumentSet> = emptyList(),
    val melodySet: String = "All instruments", val bassSet: String = "All instruments", val harmonySet: String = "All instruments",
    val phrasesPerChange: Int = 8, val maxGroupsPerChange: Int = 2,
    val roleRules: Map<TrackRole,Map<EvolutionKey,EvolutionRule>> = emptyMap()
) {
    fun validated() = copy(amount = amount.coerceIn(0.0,1.0),
        phrasesPerChange = if (phrasesPerChange in listOf(4,8,16,32)) phrasesPerChange else 8,
        maxGroupsPerChange = maxGroupsPerChange.coerceIn(1,7),
        rules = rules.mapValues { (key,r) ->
            val low = r.low?.takeIf { it.isFinite() }?.coerceIn(key.minimum,key.maximum)
            val high = r.high?.takeIf { it.isFinite() }?.coerceIn(key.minimum,key.maximum)
            r.copy(low = if (low != null && high != null) minOf(low,high) else low,
                high = if (low != null && high != null) maxOf(low,high) else high)
        }, roleRules = roleRules.mapValues { validateRules(it.value) },
        melodySets = migrateSets(melodySets), bassSets = migrateSets(bassSets), harmonySets = migrateSets(harmonySets))
    fun forTrack(track: MusicTrack) = copy(rules = rules + roleRules[track.role].orEmpty() + track.evolutionRules)
    fun rule(key: EvolutionKey) = rules[key] ?: EvolutionRule(
        if (key in setOf(EvolutionKey.DrumGrooveChoice,EvolutionKey.BassPatternChoice,
            EvolutionKey.BassPan,EvolutionKey.BassArticulation,EvolutionKey.Tempo)) EvolutionMode.Fixed else EvolutionMode.Evolving)
    fun permits(key: EvolutionKey, inactive: Boolean = false): Boolean =
        enabled && key.group !in fixedGroups && rule(key).mode == EvolutionMode.Evolving &&
            (!inactive || rule(key).allowInactive)
}

object EvolutionSounds {
    private fun sampled(id: String) = Instrument(sample = id, envelope = InstrumentCatalog.find(id)!!.envelope)
    fun curated(voice: Voice): List<Instrument> = when(voice) {
        Voice.Melody -> listOf(sampled("steinway-grand"),sampled("stereo-piano"),sampled("stereo-vibraphone"),sampled("koto"),sampled("flute"),
            Instrument(timbre = SynthTimbre.Pluck),Instrument(timbre = SynthTimbre.CloudPad))
        Voice.Bass -> listOf(Instrument(timbre = SynthTimbre.WarmBass),Instrument(Wave.Sine),sampled("cello"))
        Voice.Harmony -> listOf(sampled("electric-piano"),sampled("harp"),sampled("steinway-grand"),
            Instrument(timbre = SynthTimbre.CloudPad),Instrument(timbre = SynthTimbre.ElectricPiano))
    }
    val builtInNames = setOf("All instruments","Curated","Deep House")
    private fun allInstruments(): List<Instrument> =
        InstrumentLibrary.sounds.map { it.instrument }

    private fun house(voice: Voice): List<Instrument> = when (voice) {
        Voice.Melody -> listOf(sampled("vocal-cut"),sampled("vocal-ah"),sampled("stereo-piano"),
            Instrument(timbre = SynthTimbre.VocalFormant),Instrument(timbre = SynthTimbre.Pluck),
            Instrument(timbre = SynthTimbre.DrawbarOrgan))
        Voice.Bass -> listOf(Instrument(timbre = SynthTimbre.WarmBass),Instrument(wave = Wave.Sine),
            Instrument(wave = Wave.Triangle))
        Voice.Harmony -> listOf(sampled("electric-piano"),sampled("stereo-piano"),
            Instrument(timbre = SynthTimbre.DrawbarOrgan),Instrument(timbre = SynthTimbre.CloudPad),
            Instrument(timbre = SynthTimbre.VocalFormant),sampled("vocal-ah"))
    }
    fun sets(settings: EvolutionSettings, voice: Voice): List<InstrumentSet> =
        listOf(InstrumentSet("All instruments",allInstruments()),InstrumentSet("Deep House",house(voice)),
            InstrumentSet("Curated",curated(voice))) + when(voice) {
            Voice.Melody -> settings.melodySets
            Voice.Bass -> settings.bassSets
            Voice.Harmony -> settings.harmonySets
        }.filter { it.name !in builtInNames }

    /** Every installed sound remains possible, with a preference for bass-friendly timbres. */
    fun pick(sounds: List<Instrument>, voice: Voice, random: Double): Instrument {
        if (voice != Voice.Bass) return sounds[(random*sounds.size).toInt().coerceIn(0,sounds.lastIndex)]
        val weights = sounds.map {
            when {
                it.sample == null && (it.timbre == SynthTimbre.WarmBass ||
                    it.timbre == SynthTimbre.Basic && it.wave in setOf(Wave.Sine,Wave.Triangle)) -> 3.0
                it.sample in setOf("vocal-ah","vocal-cut") || it.timbre == SynthTimbre.VocalFormant -> 0.35
                else -> 1.0
            }
        }
        var point = random.coerceIn(0.0,1.0)*weights.sum()
        for (index in sounds.indices) {
            point -= weights[index]
            if (point < 0) return sounds[index]
        }
        return sounds.last()
    }

    fun selected(settings: EvolutionSettings, voice: Voice): List<Instrument> {
        val name = when(voice) {
            Voice.Melody -> settings.melodySet
            Voice.Bass -> settings.bassSet
            Voice.Harmony -> settings.harmonySet
        }
        val sounds = sets(settings,voice).firstOrNull { it.name == name }?.sounds ?: curated(voice)
        val installed = SoundPacks.status.value.installed
        val use = when (voice) { Voice.Melody -> SoundUse.Melody; Voice.Bass -> SoundUse.Bass; Voice.Harmony -> SoundUse.Harmony }
        return sounds.map(InstrumentLibrary::migrate).filter { sound ->
            val entry = InstrumentLibrary.sounds.firstOrNull { it.id == InstrumentLibrary.id(sound) }
            entry != null && (entry.pack == null || entry.pack in installed) &&
                (name != "All instruments" || use in entry.uses)
        }.distinctBy { InstrumentLibrary.id(it) }
    }
}

/** Values are read from the base preset on every plan, never from the previous variation. */
object EvolutionValues {
    val switchable = setOf(EvolutionKey.MelodyGain,EvolutionKey.BassGain,EvolutionKey.HarmonyGain,
        EvolutionKey.MelodyEcho,EvolutionKey.BassEcho,EvolutionKey.HarmonyEcho,EvolutionKey.DrumEcho,
        EvolutionKey.MelodyReverb,EvolutionKey.BassReverb,EvolutionKey.HarmonyReverb,EvolutionKey.DrumReverb,
        EvolutionKey.Warmth,EvolutionKey.Noise,EvolutionKey.Flutter,EvolutionKey.Ornament,EvolutionKey.DrumLevel)
    private val instrumentKeys = mapOf(
        EvolutionKey.MelodyGain to (Voice.Melody to "gain"), EvolutionKey.BassGain to (Voice.Bass to "gain"),
        EvolutionKey.HarmonyGain to (Voice.Harmony to "gain"), EvolutionKey.MelodyPan to (Voice.Melody to "pan"),
        EvolutionKey.BassPan to (Voice.Bass to "pan"), EvolutionKey.HarmonyPan to (Voice.Harmony to "pan"),
        EvolutionKey.MelodyCutoff to (Voice.Melody to "cutoff"), EvolutionKey.BassCutoff to (Voice.Bass to "cutoff"),
        EvolutionKey.HarmonyCutoff to (Voice.Harmony to "cutoff"))
    private val effectKeys = mapOf(EvolutionKey.MelodyEcho to (Voice.Melody to true),
        EvolutionKey.BassEcho to (Voice.Bass to true), EvolutionKey.HarmonyEcho to (Voice.Harmony to true),
        EvolutionKey.MelodyReverb to (Voice.Melody to false), EvolutionKey.BassReverb to (Voice.Bass to false),
        EvolutionKey.HarmonyReverb to (Voice.Harmony to false))
    private val extraEffects = mapOf(
        EvolutionKey.MelodyDelay to (0 to "delay"), EvolutionKey.BassDelay to (1 to "delay"),
        EvolutionKey.HarmonyDelay to (2 to "delay"), EvolutionKey.DrumDelay to (3 to "delay"),
        EvolutionKey.MelodyFeedback to (0 to "feedback"), EvolutionKey.BassFeedback to (1 to "feedback"),
        EvolutionKey.HarmonyFeedback to (2 to "feedback"), EvolutionKey.DrumFeedback to (3 to "feedback"),
        EvolutionKey.MelodyRoom to (0 to "room"), EvolutionKey.BassRoom to (1 to "room"),
        EvolutionKey.HarmonyRoom to (2 to "room"), EvolutionKey.DrumRoom to (3 to "room"))
    private fun effect(c: GenerationConfig, index: Int) = when(index) {
        0 -> c.melody.effects; 1 -> c.bass.effects; 2 -> c.harmony.effects; else -> c.drumEffects
    }
    fun get(c: GenerationConfig, k: EvolutionKey): Double {
        extraEffects[k]?.let { (i,f) -> val e = effect(c,i)
            return when(f) { "delay" -> e.delayMs; "feedback" -> e.feedback; else -> e.room } }
        return getValue(c,k)
    }
    fun effectInactive(c: GenerationConfig, key: EvolutionKey): Boolean {
        if (key == EvolutionKey.DuckDepth) return !c.trackMix.dynamics.duck.enabled
        if (key == EvolutionKey.DrumThreshold || key == EvolutionKey.DrumRatio) return !c.trackMix.dynamics.drums.enabled
        val (i,field) = extraEffects[key] ?: return false
        val e = effect(c,i)
        return if (field == "room") e.reverb == 0.0 else e.echo == 0.0
    }
    val numeric = (instrumentKeys.keys + effectKeys.keys + setOf(EvolutionKey.Density,EvolutionKey.Variation,
        EvolutionKey.Rest,EvolutionKey.Syncopation,EvolutionKey.Swing,EvolutionKey.Ornament,EvolutionKey.ChordTension,
        EvolutionKey.ChordWeight,EvolutionKey.DrumLevel,EvolutionKey.DrumVariation,EvolutionKey.DrumTone,
        EvolutionKey.DrumEcho,EvolutionKey.DrumReverb,
        EvolutionKey.Warmth,EvolutionKey.Noise,EvolutionKey.Flutter,EvolutionKey.Tempo,EvolutionKey.ChorusMix,
        EvolutionKey.DuckDepth,EvolutionKey.DrumThreshold,EvolutionKey.DrumRatio) + extraEffects.keys).toList()
    private fun inst(c: GenerationConfig, v: Voice, i: Instrument) = when(v) {
        Voice.Melody -> c.copy(melody = i)
        Voice.Bass -> c.copy(bass = i)
        Voice.Harmony -> c.copy(harmony = i)
    }
    fun instrument(c: GenerationConfig, v: Voice, i: Instrument) = inst(c,v,i)
    private fun getValue(c: GenerationConfig, k: EvolutionKey): Double {
        instrumentKeys[k]?.let { (v,f) -> return when(f) {
            "gain" -> c.instrument(v).gain
            "pan" -> c.instrument(v).pan
            else -> c.instrument(v).cutoff
        } }
        effectKeys[k]?.let { (v,echo) -> return if (echo) c.instrument(v).effects.echo else c.instrument(v).effects.reverb }
        return when(k) {
            EvolutionKey.Density -> c.density
            EvolutionKey.Variation -> c.variation
            EvolutionKey.Rest -> c.restChance
            EvolutionKey.Syncopation -> c.syncopation
            EvolutionKey.Swing -> c.swing
            EvolutionKey.Ornament -> c.ornamentChance
            EvolutionKey.ChordTension -> c.harmonicTension
            EvolutionKey.ChordWeight -> c.chordWeight
            EvolutionKey.DrumLevel -> c.drumLevel
            EvolutionKey.DrumVariation -> c.drumVariation
            EvolutionKey.DrumTone -> c.drumTone
            EvolutionKey.DrumEcho -> c.drumEffects.echo
            EvolutionKey.DrumReverb -> c.drumEffects.reverb
            EvolutionKey.DuckDepth -> c.trackMix.dynamics.duck.depthDb
            EvolutionKey.DrumThreshold -> c.trackMix.dynamics.drums.thresholdDb
            EvolutionKey.DrumRatio -> c.trackMix.dynamics.drums.ratio
            EvolutionKey.ChorusMix -> c.melody.chorus.mix
            EvolutionKey.Warmth -> c.loFi.warmth
            EvolutionKey.Noise -> c.loFi.noise
            EvolutionKey.Flutter -> c.loFi.flutter
            EvolutionKey.Tempo -> c.bpm.toDouble()
            else -> 0.0
        }
    }
    fun set(c: GenerationConfig, k: EvolutionKey, value: Double): GenerationConfig {
        val x = value.coerceIn(k.minimum,k.maximum)
        extraEffects[k]?.let { (index,field) ->
            val e = effect(c,index)
            val next = when(field) { "delay" -> e.copy(delayMs = x); "feedback" -> e.copy(feedback = x); else -> e.copy(room = x) }
            return when(index) {
                0 -> c.copy(melody = c.melody.copy(effects = next))
                1 -> c.copy(bass = c.bass.copy(effects = next))
                2 -> c.copy(harmony = c.harmony.copy(effects = next))
                else -> c.copy(drumEffects = next)
            }
        }
        instrumentKeys[k]?.let { (v,f) -> val i = c.instrument(v)
            return inst(c,v,when(f) { "gain" -> i.copy(gain = x); "pan" -> i.copy(pan = x); else -> i.copy(cutoff = x) }) }
        effectKeys[k]?.let { (v,echo) -> val i = c.instrument(v)
            return inst(c,v,i.copy(effects = if (echo) i.effects.copy(echo = x) else i.effects.copy(reverb = x))) }
        return when(k) {
            EvolutionKey.Density -> c.copy(density = x)
            EvolutionKey.Variation -> c.copy(variation = x)
            EvolutionKey.Rest -> c.copy(restChance = x)
            EvolutionKey.Syncopation -> c.copy(syncopation = x)
            EvolutionKey.Swing -> c.copy(swing = x.coerceAtMost(0.45))
            EvolutionKey.Ornament -> c.copy(ornamentChance = x)
            EvolutionKey.ChordTension -> c.copy(harmonicTension = x)
            EvolutionKey.ChordWeight -> c.copy(chordWeight = x)
            EvolutionKey.DrumLevel -> c.copy(drumLevel = x)
            EvolutionKey.DrumVariation -> c.copy(drumVariation = x)
            EvolutionKey.DrumTone -> c.copy(drumTone = x)
            EvolutionKey.DrumEcho -> c.copy(drumEffects = c.drumEffects.copy(echo = x))
            EvolutionKey.DrumReverb -> c.copy(drumEffects = c.drumEffects.copy(reverb = x))
            EvolutionKey.DuckDepth -> c.copy(trackMix = c.trackMix.copy(dynamics = c.trackMix.dynamics.copy(
                duck = c.trackMix.dynamics.duck.copy(depthDb = x))))
            EvolutionKey.DrumThreshold -> c.copy(trackMix = c.trackMix.copy(dynamics = c.trackMix.dynamics.copy(
                drums = c.trackMix.dynamics.drums.copy(thresholdDb = x))))
            EvolutionKey.DrumRatio -> c.copy(trackMix = c.trackMix.copy(dynamics = c.trackMix.dynamics.copy(
                drums = c.trackMix.dynamics.drums.copy(ratio = x))))
            EvolutionKey.ChorusMix -> c.copy(melody = c.melody.copy(chorus = c.melody.chorus.copy(mix = x)))
            EvolutionKey.Warmth -> c.copy(loFi = c.loFi.copy(warmth = x))
            EvolutionKey.Noise -> c.copy(loFi = c.loFi.copy(noise = x))
            EvolutionKey.Flutter -> c.copy(loFi = c.loFi.copy(flutter = x))
            EvolutionKey.Tempo -> c.copy(bpm = x.toInt())
            else -> c
        }
    }
}

data class EvolutionScene(val name: String, val config: GenerationConfig)
data class EvolutionMemory(val previous: String = "", val scenes: Map<Int, EvolutionScene> = emptyMap(),
    val lastBassPhrase: Long = -1)

class EvolutionPlanner {
    private val names = listOf("1 · Establish", "2 · Answer", "3 · Develop", "4 · Space", "5 · Return")
    private fun hash(seed: Int, position: Long, salt: Int): Double {
        var x = seed.toUInt() xor (position.toUInt()*2654435761u) xor (salt.toUInt()*2246822519u)
        x = (x xor (x shr 16))*0x7feb352du
        x = (x xor (x shr 15))*0x846ca68bu
        return (x xor (x shr 16)).toDouble()/4294967296.0
    }
    /** Carry forward unselected groups so only selected groups change at this boundary. */
    private fun mergeGroups(previous: GenerationConfig, next: GenerationConfig, groups: Set<EvolutionGroup>): GenerationConfig {
        var c = previous
        for (key in EvolutionValues.numeric) if (key.group in groups)
            c = EvolutionValues.set(c,key,EvolutionValues.get(next,key))
        if (EvolutionGroup.Melody in groups)
            c = c.copy(enabledLayers = if (Voice.Melody in next.enabledLayers) c.enabledLayers+Voice.Melody else c.enabledLayers-Voice.Melody)
        if (EvolutionGroup.Bass in groups)
            c = c.copy(bassPattern = next.bassPattern,enabledLayers = if (Voice.Bass in next.enabledLayers) c.enabledLayers+Voice.Bass else c.enabledLayers-Voice.Bass)
        if (EvolutionGroup.Harmony in groups)
            c = c.copy(texture = next.texture,progression = next.progression,
                enabledLayers = if (Voice.Harmony in next.enabledLayers) c.enabledLayers+Voice.Harmony else c.enabledLayers-Voice.Harmony)
        if (EvolutionGroup.Drums in groups) c = c.copy(drumsEnabled = next.drumsEnabled,
            drumGroove = next.drumGroove,breakSettings = next.breakSettings)
        if (EvolutionGroup.Instruments in groups) for (v in Voice.entries) {
            val a = c.instrument(v); val b = next.instrument(v)
            c = EvolutionValues.instrument(c,v,a.withSoundFrom(b))
        }
        return c
    }
    fun plan(base: GenerationConfig, bar: Long, memory: EvolutionMemory, requested: Boolean = false): Pair<EvolutionScene,EvolutionMemory> {
        val settings = base.evolution
        if (!settings.enabled || settings.amount <= 0) return EvolutionScene("Original",base) to memory
        val pos = base.arrangement.position(bar,base.phraseBars)
        val phrase = bar/base.phraseBars
        val cadence = settings.phrasesPerChange.coerceAtLeast(1)
        val previous = memory.scenes[-1]
        if (previous == null && bar == 0L) {
            var initial = base
            for (key in EvolutionValues.switchable) if (settings.rule(key).mode == EvolutionMode.Off)
                initial = EvolutionValues.set(initial,key,0.0)
            val muted = setOf(EvolutionKey.MelodyLayer to Voice.Melody, EvolutionKey.BassLayer to Voice.Bass,
                EvolutionKey.HarmonyLayer to Voice.Harmony).filter { settings.rule(it.first).mode == EvolutionMode.Off }
                .map { it.second }.toSet()
            initial = initial.copy(enabledLayers = initial.enabledLayers-muted,
                drumsEnabled = initial.drumsEnabled && settings.rule(EvolutionKey.DrumsLayer).mode != EvolutionMode.Off,
                texture = if (settings.rule(EvolutionKey.TextureChoice).mode == EvolutionMode.Off) Texture.Off else initial.texture,
                drumGroove = if (settings.rule(EvolutionKey.DrumGrooveChoice).mode == EvolutionMode.Off) DrumGroove.Off else initial.drumGroove)
            val scene = EvolutionScene(names[0],initial.withLegacyTrackSwitches(base).applyTrackMutes())
            return scene to EvolutionMemory(scene.name,mapOf(0 to scene,-1 to scene),phrase)
        }
        if (!requested && previous != null && phrase % cadence != 0L) {
            if (memory.lastBassPhrase == phrase) return previous to memory
            val tracks = previous.config.tracks?.let { evolveBassArticulation(base,phrase,it) }
            val scene = if (tracks == null) previous else previous.copy(config = previous.config.copy(tracks = tracks))
            return scene to memory.copy(scenes = memory.scenes+(-1 to scene),lastBassPhrase = phrase)
        }
        val sectionStart = pos.phrase == 0
        val role = when(base.arrangement.timeline()[pos.section].type) {
            SectionType.Intro -> 0
            SectionType.Breakdown -> 3
            SectionType.Build -> 2
            SectionType.Return -> 4
            else -> if (pos.phrase == 0) 0 else if (pos.phrase % 2 == 0) 2 else 1
        }
        val choice = if (sectionStart) role else {
            val candidates = (0..4).filter { names[it] != memory.previous }
            candidates[(hash(base.seed,phrase,99)*candidates.size).toInt().coerceAtMost(candidates.lastIndex)]
        }
        // Revisit the first scene of each section role when the role returns.
        val cached = if (sectionStart && role == 4) memory.scenes[0] else null
        var c = base
        val amount = settings.amount
        if (base.breakSettings.allowEvolution && EvolutionGroup.Drums !in settings.fixedGroups) {
            val active = previous?.config?.breakSettings?.enabled ?: base.breakSettings.enabled
            val change = hash(base.seed,phrase,7301) < amount*0.65
            c = c.copy(breakSettings = base.breakSettings.copy(enabled = if (change) !active else active))
        }
        for ((index,key) in EvolutionValues.numeric.withIndex()) {
            val value = EvolutionValues.get(base,key)
            val inactive = value == 0.0 || EvolutionValues.effectInactive(base,key) || when(key) {
                EvolutionKey.MelodyGain, EvolutionKey.MelodyEcho, EvolutionKey.MelodyReverb,
                EvolutionKey.MelodyPan, EvolutionKey.MelodyCutoff -> Voice.Melody !in base.enabledLayers
                EvolutionKey.BassGain, EvolutionKey.BassEcho, EvolutionKey.BassReverb,
                EvolutionKey.BassPan, EvolutionKey.BassCutoff -> Voice.Bass !in base.enabledLayers
                EvolutionKey.HarmonyGain, EvolutionKey.HarmonyEcho, EvolutionKey.HarmonyReverb,
                EvolutionKey.HarmonyPan, EvolutionKey.HarmonyCutoff -> Voice.Harmony !in base.enabledLayers
                EvolutionKey.DrumLevel, EvolutionKey.DrumEcho, EvolutionKey.DrumReverb,
                EvolutionKey.DrumTone, EvolutionKey.DrumVariation -> !base.drumsEnabled || base.drumGroove == DrumGroove.Off
                else -> false
            }
            if (!settings.permits(key,inactive)) continue
            val rule = settings.rule(key)
            val range = key.maximum-key.minimum
            val radius = when(key) {
                EvolutionKey.Tempo -> 12.0*amount
                EvolutionKey.MelodyCutoff, EvolutionKey.BassCutoff, EvolutionKey.HarmonyCutoff ->
                    maxOf(200.0,value*0.45)*amount
                EvolutionKey.MelodyDelay, EvolutionKey.BassDelay, EvolutionKey.HarmonyDelay, EvolutionKey.DrumDelay -> 180.0*amount
                else -> range*0.35*amount
            }
            val low = rule.low ?: if (inactive && rule.allowInactive) key.minimum else maxOf(key.minimum,value-radius)
            val high = rule.high ?: if (inactive && rule.allowInactive) minOf(key.maximum,key.minimum+range*0.5)
                else minOf(key.maximum,value+radius)
            val sceneDirection = when(choice) { 0 -> -0.25; 1 -> 0.0; 2 -> 0.3; 3 -> -0.35; else -> -0.1 }
            val random = hash(base.seed,phrase,index+choice*131)
            val fraction = if (key in setOf(EvolutionKey.Density,EvolutionKey.Variation,EvolutionKey.DrumVariation,
                EvolutionKey.ChordTension,EvolutionKey.Syncopation)) (random+sceneDirection).coerceIn(0.0,1.0) else random
            val target = minOf(low,high)+(abs(high-low))*fraction
            // Tempo advances by at most two BPM per phrase.
            val x = if (inactive && rule.allowInactive && key.minimum == 0.0 &&
                (rule.low == null || rule.low == 0.0) && hash(base.seed,phrase,index+701) < 0.25) 0.0
            else if (key == EvolutionKey.Tempo) {
                val prior = memory.scenes[-1]?.config?.bpm?.toDouble() ?: value
                target.coerceIn(prior-2.0,prior+2.0)
            } else target
            c = EvolutionValues.set(c,key,x)
        }
        for (key in EvolutionValues.switchable) {
            if (settings.rule(key).mode == EvolutionMode.Off) c = EvolutionValues.set(c,key,0.0)
        }
        if (settings.rule(EvolutionKey.TextureChoice).mode == EvolutionMode.Off) c = c.copy(texture = Texture.Off)
        if (settings.rule(EvolutionKey.DrumGrooveChoice).mode == EvolutionMode.Off) c = c.copy(drumGroove = DrumGroove.Off)
        fun permits(key: EvolutionKey, inactive: Boolean) = settings.permits(key,inactive)
        fun layer(key: EvolutionKey, voice: Voice) {
            val active = voice in base.enabledLayers
            if (permits(key,!active)) {
                val probability = if (key in settings.rules) 0.3 else when(voice) {
                    Voice.Melody -> 0.04
                    Voice.Bass -> 0.06
                    Voice.Harmony -> 0.18
                }
                val on = hash(base.seed,phrase,key.ordinal) > amount*probability
                c = c.copy(enabledLayers = if (on) c.enabledLayers+voice else c.enabledLayers-voice)
            }
            if (key in settings.rules && settings.rule(key).mode == EvolutionMode.Off)
                c = c.copy(enabledLayers = c.enabledLayers-voice)
        }
        layer(EvolutionKey.MelodyLayer,Voice.Melody)
        layer(EvolutionKey.BassLayer,Voice.Bass)
        layer(EvolutionKey.HarmonyLayer,Voice.Harmony)
        if (permits(EvolutionKey.DrumsLayer,!base.drumsEnabled))
            c = c.copy(drumsEnabled = hash(base.seed,phrase,17) > amount*
                (if (EvolutionKey.DrumsLayer in settings.rules) 0.25 else 0.04))
        if (settings.rule(EvolutionKey.DrumsLayer).mode == EvolutionMode.Off) c = c.copy(drumsEnabled = false)
        val soundKeys = listOf(EvolutionKey.MelodySound,EvolutionKey.BassSound,EvolutionKey.HarmonySound)
            .sortedBy { hash(base.seed,phrase,it.ordinal+400) }
        val changedSound = soundKeys.firstOrNull { key ->
            val voice = when(key) { EvolutionKey.MelodySound -> Voice.Melody; EvolutionKey.BassSound -> Voice.Bass; else -> Voice.Harmony }
            permits(key,voice !in base.enabledLayers || base.instrument(voice).gain == 0.0)
        }
        for ((key,voice) in listOf(EvolutionKey.MelodySound to Voice.Melody,
            EvolutionKey.BassSound to Voice.Bass,EvolutionKey.HarmonySound to Voice.Harmony)) {
            val i = c.instrument(voice)
            if (!permits(key, voice !in base.enabledLayers || i.gain == 0.0)) continue
            val sounds = EvolutionSounds.selected(settings,voice).filter { it.sample == null || InstrumentCatalog.find(it.sample) != null }
            if (key == changedSound && sounds.isNotEmpty() && hash(base.seed,phrase,key.ordinal) < amount*0.65) {
                val sound = EvolutionSounds.pick(sounds,voice,hash(base.seed,phrase,key.ordinal+100))
                c = EvolutionValues.instrument(c,voice,i.withSoundFrom(sound))
            }
        }
        fun pickIndex(size: Int, key: EvolutionKey) = (hash(base.seed,phrase,key.ordinal)*size).toInt().coerceIn(0,size-1)
        if (permits(EvolutionKey.TextureChoice,base.texture == Texture.Off))
            c = c.copy(texture = listOf(base.texture,Texture.Blocks,Texture.Stabs,Texture.Arpeggio)[pickIndex(4,EvolutionKey.TextureChoice)])
        if (permits(EvolutionKey.BassPatternChoice,Voice.Bass !in base.enabledLayers))
            c = c.copy(bassPattern = listOf(base.bassPattern,BassPattern.Root,BassPattern.RootFifth)[pickIndex(3,EvolutionKey.BassPatternChoice)])
        if (permits(EvolutionKey.DrumGrooveChoice,base.drumGroove == DrumGroove.Off || !base.drumsEnabled)) {
            val grooves = listOf(base.drumGroove) + DrumGroove.entries.filter { it != DrumGroove.Off }
            c = c.copy(drumGroove = grooves[pickIndex(grooves.size,EvolutionKey.DrumGrooveChoice)])
        }
        if (sectionStart && permits(EvolutionKey.HarmonyChange,base.fixedChord || base.randomHarmony) && base.scale.intervals.size == 7 &&
            base.progression.size > 1 && hash(base.seed,phrase,37) < amount) {
            val p = base.progression.toMutableList()
            p[p.lastIndex] = if (p.last() == 4) 0 else 4
            c = c.copy(progression = p)
        }
        // A return restores the scene's musical choices while tempo continues from the current clock.
        if (cached != null) c = cached.config.copy(bpm = c.bpm, evolution = base.evolution)
        if (previous != null && settings.maxGroupsPerChange < EvolutionGroup.entries.size) {
            val groups = EvolutionGroup.entries.filter { it !in settings.fixedGroups }
                .sortedBy { hash(base.seed,phrase,it.ordinal+901) }
                .take(settings.maxGroupsPerChange).toSet()
            c = mergeGroups(previous.config,c,groups)
        }
        c = c.copy(tracks = evolveTracks(base,phrase,previous?.config?.tracks),
            breakSettings = if (!base.breakSettings.allowEvolution) base.breakSettings
                else base.breakSettings.copy(enabled = c.breakSettings.enabled)).applyTrackMutes()
        val scene = EvolutionScene(names[choice],c.withLegacyTrackSwitches(base).validated())
        val scenes = memory.scenes.toMutableMap()
        scenes[choice] = scene
        scenes[-1] = scene
        return scene to EvolutionMemory(scene.name,scenes,phrase)
    }
}

internal fun validateRules(rules: Map<EvolutionKey,EvolutionRule>): Map<EvolutionKey,EvolutionRule> =
    rules.mapValues { (key,r) ->
        val low = r.low?.takeIf { it.isFinite() }?.coerceIn(key.minimum,key.maximum)
        val high = r.high?.takeIf { it.isFinite() }?.coerceIn(key.minimum,key.maximum)
        r.copy(low = if (low != null && high != null) minOf(low,high) else low,
            high = if (low != null && high != null) maxOf(low,high) else high)
    }
