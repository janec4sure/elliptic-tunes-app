package elliptic

import kotlinx.serialization.Serializable

@Serializable enum class EvolutionGroup { Melody, Harmony, Bass, Drums, Instruments, Effects, Tempo }
@Serializable enum class EvolutionMode { Evolving, Fixed, Off }

/** Musical patterns and participation are owned by Theme Development and Arrangement. */
internal fun EvolutionKey.isSoundControl() = group in setOf(
    EvolutionGroup.Instruments, EvolutionGroup.Effects, EvolutionGroup.Tempo
) || this == EvolutionKey.BassArticulation || this == EvolutionKey.DrumTone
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
@Serializable data class InstrumentSet(val name: String, val sounds: List<Instrument>, val exceptions: Set<String> = emptySet())
@Serializable data class EvolutionSettings(
    val enabled: Boolean = true, val amount: Double = 0.12,
    val fixedGroups: Set<EvolutionGroup> = emptySet(),
    val rules: Map<EvolutionKey,EvolutionRule> = emptyMap(),
    val melodySets: List<InstrumentSet> = emptyList(),
    val bassSets: List<InstrumentSet> = emptyList(),
    val harmonySets: List<InstrumentSet> = emptyList(),
    val melodySet: String = "All instruments", val bassSet: String = "All instruments", val harmonySet: String = "All instruments",
    val phrasesPerChange: Int = 8, val maxGroupsPerChange: Int = 2,
    val roleRules: Map<TrackRole,Map<EvolutionKey,EvolutionRule>> = emptyMap(),
    val extraSets: Map<SoundUse,List<InstrumentSet>> = emptyMap(),
    val extraSelections: Map<SoundUse,String> = emptyMap()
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
        melodySets = PaletteCatalog.migrateSets(melodySets, SoundUse.Melody),
        bassSets = PaletteCatalog.migrateSets(bassSets, SoundUse.Bass),
        harmonySets = PaletteCatalog.migrateSets(harmonySets, SoundUse.Harmony),
        extraSets = extraSets.filterKeys { it == SoundUse.Texture || it == SoundUse.FX }
            .mapValues { PaletteCatalog.migrateSets(it.value, it.key) },
        extraSelections = extraSelections.filterKeys { it == SoundUse.Texture || it == SoundUse.FX })
    fun forTrack(track: MusicTrack) = copy(rules = rules + roleRules[track.role].orEmpty() + track.evolutionRules)
    fun rule(key: EvolutionKey) = rules[key] ?: EvolutionRule(
        if (key in setOf(EvolutionKey.DrumGrooveChoice,EvolutionKey.BassPatternChoice,
            EvolutionKey.BassPan,EvolutionKey.BassArticulation,EvolutionKey.Tempo,
            EvolutionKey.MelodySound,EvolutionKey.BassSound,EvolutionKey.HarmonySound)) EvolutionMode.Fixed else EvolutionMode.Evolving)
    fun permits(key: EvolutionKey, inactive: Boolean = false): Boolean =
        enabled && key.isSoundControl() && key.group !in fixedGroups && rule(key).mode == EvolutionMode.Evolving &&
            (!inactive || rule(key).allowInactive)
}

/** Compatibility facade for callers using the three synthesis voices. */
object EvolutionSounds {
    val builtInNames get() = PaletteCatalog.builtInNames
    fun curated(voice: Voice) = PaletteCatalog.builtIn("Curated", voice.soundUse()).map { it.instrument }
    fun sets(settings: EvolutionSettings, voice: Voice) = PaletteCatalog.sets(settings, voice.soundUse())
    fun selected(settings: EvolutionSettings, voice: Voice) = PaletteCatalog.resolve(settings, voice.soundUse()).sounds
    fun selected(settings: EvolutionSettings, track: MusicTrack): List<Instrument> {
        val use = track.role.soundUse() ?: return emptyList()
        return PaletteCatalog.resolve(settings, use, track.paletteOverride).sounds
    }
    fun pick(sounds: List<Instrument>, voice: Voice, random: Double): Instrument {
        require(sounds.isNotEmpty())
        if (voice != Voice.Bass) return sounds[(random.coerceIn(0.0,1.0)*sounds.size).toInt().coerceIn(0,sounds.lastIndex)]
        val weights = sounds.map {
            if (it.sample == null && (it.timbre == SynthTimbre.WarmBass ||
                it.timbre == SynthTimbre.Basic && it.wave in setOf(Wave.Sine,Wave.Triangle))) 3.0 else 1.0
        }
        var point = random.coerceIn(0.0,1.0)*weights.sum()
        for (index in sounds.indices) {
            point -= weights[index]
            if (point < 0) return sounds[index]
        }
        return sounds.last()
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

data class EvolutionScene(val name: String, val config: GenerationConfig, val handoffTrackId: String? = null)
data class EvolutionMemory(val activeTracks: List<MusicTrack>? = null,
    val pendingTracks: List<MusicTrack>? = null, val lastHandoffPhrase: Long = -1,
    val lastHandoffTrackId: String? = null, val preparedCycle: Long = -1,
    val handoffOpen: Boolean = false)

class EvolutionPlanner {
    fun plan(base: GenerationConfig, bar: Long, memory: EvolutionMemory, requested: Boolean = false): Pair<EvolutionScene,EvolutionMemory> {
        val trackConfig = if (base.tracks != null) base else base.copy(tracks = base.resolvedTracks())
        return planTrackSuccessors(trackConfig,bar,memory,requested)
    }

    /** Track Evolution prepares successor versions; Arrangement chooses when they enter. */
    private fun planTrackSuccessors(base: GenerationConfig, bar: Long, memory: EvolutionMemory,
        requested: Boolean): Pair<EvolutionScene,EvolutionMemory> {
        val position = base.arrangement.position(bar,base.phraseBars)
        val timeline = base.arrangement.timeline()
        val section = timeline[position.section]
        val current = memory.activeTracks ?: base.tracks.orEmpty()
        val atReturn = section.type == SectionType.Return
        val fallbackHandoff = timeline.none { it.type == SectionType.Return } &&
            section.type == SectionType.Main && position.phrase == 0
        val canPrepare = atReturn || (section.type == SectionType.Main &&
            position.phrase == section.phrases-1)
        var pending = memory.pendingTracks
        var preparedCycle = memory.preparedCycle
        if (pending == null && canPrepare && preparedCycle != position.cycle &&
            base.evolution.enabled && base.evolution.amount > 0.0) {
            pending = evolveTrackSuccessor(base,current,position.cycle)
            preparedCycle = position.cycle
        }
        if (requested && base.evolution.enabled && base.evolution.amount > 0.0) {
            pending = evolveTrackSuccessor(base,current,position.cycle+bar/base.phraseBars+1)
            preparedCycle = position.cycle
        }
        val planned = pending
        val eligible = current.indices.filter { index ->
            val track = current[index]
            val successor = planned?.firstOrNull { it.id == track.id }
            successor != null && successor != track && track.evolution == TrackEvolution.Evolving &&
                track.participation != TrackParticipation.Off && track.follows == null
        }
        // A single role handoff per Return phrase keeps the groove anchored and bass ownership clear.
        val handoffIndex = if ((atReturn || fallbackHandoff || memory.handoffOpen) && eligible.isNotEmpty()) {
            val index = eligible.firstOrNull { current[it].role == TrackRole.Drums }
                ?: eligible.firstOrNull { current[it].role == TrackRole.Bass }
                ?: eligible.first()
            index.takeIf { memory.lastHandoffPhrase != bar/base.phraseBars }
        } else null
        var active = current
        var handoff = false
        if (handoffIndex != null && planned != null) {
            val id = current[handoffIndex].id
            active = current.map { track -> planned.firstOrNull { it.id == track.id }?.takeIf { track.id == id } ?: track }
            handoff = true
        }
        val done = planned != null && active.all { track -> planned.firstOrNull { it.id == track.id } == null ||
            planned.first { it.id == track.id } == track }
        val repeatedHandoff = memory.lastHandoffPhrase == bar/base.phraseBars &&
            memory.lastHandoffTrackId != null
        val name = when {
            handoff || repeatedHandoff -> "Track handoff · ${active.firstOrNull { it.id ==
                (handoffIndex?.let { active[it].id } ?: memory.lastHandoffTrackId) }?.name ?: "Track"}"
            else -> "Track arrangement"
        }
        val config = base.copy(tracks = active).withLegacyTrackSwitches(base).applyTrackMutes().validated()
        val handoffId = handoffIndex?.let { active[it].id } ?: memory.lastHandoffTrackId.takeIf { repeatedHandoff }
        val nextMemory = memory.copy(activeTracks = active,
            pendingTracks = if (done) null else pending,
            lastHandoffPhrase = if (handoff) bar/base.phraseBars else memory.lastHandoffPhrase,
            lastHandoffTrackId = handoffId ?: memory.lastHandoffTrackId,
            preparedCycle = preparedCycle,
            handoffOpen = !done && (memory.handoffOpen || (atReturn || fallbackHandoff) && planned != null))
        return EvolutionScene(name,config,handoffId) to nextMemory
    }

    private fun evolveTrackSuccessor(base: GenerationConfig, active: List<MusicTrack>, cycle: Long): List<MusicTrack> {
        return active.map { track ->
            val isolated = base.copy(tracks = listOf(track))
            evolveTracks(isolated,cycle*997+track.id.hashCode(),listOf(track))?.singleOrNull() ?: track
        }
    }
}

internal fun validateRules(rules: Map<EvolutionKey,EvolutionRule>): Map<EvolutionKey,EvolutionRule> =
    rules.mapValues { (key,r) ->
        val low = r.low?.takeIf { it.isFinite() }?.coerceIn(key.minimum,key.maximum)
        val high = r.high?.takeIf { it.isFinite() }?.coerceIn(key.minimum,key.maximum)
        r.copy(low = if (low != null && high != null) minOf(low,high) else low,
            high = if (low != null && high != null) maxOf(low,high) else high)
    }
