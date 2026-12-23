package elliptic

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.pow

const val QUARTER = 960
val NOTE_NAMES = listOf("C", "C♯", "D", "E♭", "E", "F", "F♯", "G", "A♭", "A", "B♭", "B")

@Serializable enum class Scale(val intervals: List<Int>) {
    Major(listOf(0,2,4,5,7,9,11)), NaturalMinor(listOf(0,2,3,5,7,8,10)),
    HarmonicMinor(listOf(0,2,3,5,7,8,11)), MelodicMinor(listOf(0,2,3,5,7,9,11)),
    Dorian(listOf(0,2,3,5,7,9,10)), Phrygian(listOf(0,1,3,5,7,8,10)),
    Lydian(listOf(0,2,4,6,7,9,11)), Mixolydian(listOf(0,2,4,5,7,9,10)),
    Locrian(listOf(0,1,3,5,6,8,10)), MajorPentatonic(listOf(0,2,4,7,9)),
    MinorPentatonic(listOf(0,3,5,7,10)), Blues(listOf(0,3,5,6,7,10)),
    Hirajoshi(listOf(0,2,3,7,8)), InSen(listOf(0,1,5,7,10)), Yo(listOf(0,2,5,7,9))
}

@Serializable enum class Contour { Free, Ascending, Descending, Arch, Valley }
@Serializable enum class ChordQuality(val offsets: List<Int>) {
    Diatonic(emptyList()), Major(listOf(0,4,7)), Minor(listOf(0,3,7)),
    Diminished(listOf(0,3,6)), Augmented(listOf(0,4,8)), Sus2(listOf(0,2,7)),
    Sus4(listOf(0,5,7)), Dominant7(listOf(0,4,7,10)), Major7(listOf(0,4,7,11)), Minor7(listOf(0,3,7,10)),
    Major9(listOf(0,4,7,11,14)), Minor9(listOf(0,3,7,10,14)), Dominant9(listOf(0,4,7,10,14))
}
@Serializable enum class Texture { Blocks, Arpeggio, Off, Stabs, Metered }
@Serializable enum class BassPattern { Root, RootFifth, Walking, House, Metered, ChillHop, DrumAndBass, Dancefloor, Neuro, DanceDnB, Dancehall, NeuroAnswer, NeuroMid }
@Serializable enum class DrumGroove { Off, DeepHouse, ChillHop, Backbeat, Latin, DrumAndBass, Dancefloor, Neuro, DanceDnB, Dancehall }
@Serializable enum class DrumKit { Synth, Liquid, House, Dusty, Studio }
@Serializable enum class Drum { Kick, Clap, Hat, ClosedHat, Snare, Rim, OpenHat }
@Serializable enum class ArpPattern { Up, Down, UpDown }
@Serializable enum class PhraseRelation { Repeat, Vary, Contrast }
@Serializable enum class Development { Repeat, Transpose, Invert, Fragment }
@Serializable enum class Wave { Sine, Triangle, Square, Saw }
@Serializable enum class Voice { Melody, Bass, Harmony }
@Serializable data class Meter(val numerator: Int = 4, val denominator: Int = 4, val groups: List<Int> = listOf(2,2)) {
    val ticks: Int get() = numerator * QUARTER * 4 / denominator
    val unit: Int get() = QUARTER * 4 / denominator
}
@Serializable data class Envelope(val attack: Double = 0.08, val decay: Double = 0.2, val sustain: Double = 0.7, val release: Double = 0.25)
@Serializable enum class DelayMode { Stereo, PingPong }
@Serializable data class ChorusSettings(
    val mix: Double = 0.0, val rateHz: Double = 0.8, val depthMs: Double = 3.0
) {
    fun validated() = copy(mix = mix.coerceIn(0.0,1.0), rateHz = rateHz.coerceIn(0.1,5.0),
        depthMs = depthMs.coerceIn(0.1,8.0))
}
@Serializable data class Effects(
    val echo: Double = 0.0, val delayMs: Double = 320.0, val feedback: Double = 0.35,
    val reverb: Double = 0.0, val room: Double = 0.6,
    val delayMode: DelayMode = DelayMode.PingPong, val syncBeats: Double = 0.0,
    val early: Double = 0.0, val preDelayMs: Double = 0.0, val damping: Double = 0.45,
    val wetWidth: Double = 1.0
) {
    fun validated() = copy(echo = echo.coerceIn(0.0,1.0), delayMs = delayMs.coerceIn(40.0,1500.0),
        feedback = feedback.coerceIn(0.0,0.85), reverb = reverb.coerceIn(0.0,1.0), room = room.coerceIn(0.0,1.0),
        syncBeats = syncBeats.coerceIn(0.0,2.0), early = early.coerceIn(0.0,1.0),
        preDelayMs = preDelayMs.coerceIn(0.0,150.0), damping = damping.coerceIn(0.0,1.0), wetWidth = wetWidth.coerceIn(0.0,1.0))
}
@Serializable data class LoFiEffects(
    val warmth: Double = 0.0, val noise: Double = 0.0, val flutter: Double = 0.0
) {
    fun validated() = copy(warmth = warmth.coerceIn(0.0,1.0), noise = noise.coerceIn(0.0,1.0),
        flutter = flutter.coerceIn(0.0,1.0))
}
@Serializable enum class SynthTimbre { Basic, ElectricPiano, WarmBass, Supersaw, Pluck, CloudPad, DrawbarOrgan, MutedGuitar, VocalFormant, Reese, Growl, FoundationSub, FoundationMid }
@Serializable enum class BassCharacter { Warm, Reese, Neuro }
@Serializable enum class BassDivision(val beats: Double) {
    Half(0.5), Beat(1.0), TwoBeats(2.0), FourBeats(4.0)
}
@Serializable data class BassDesign(
    val character: BassCharacter = BassCharacter.Reese, val movement: Double = 0.35,
    val detuneCents: Double = 9.0, val highPassHz: Double = 110.0,
    val sync: Boolean = true, val division: BassDivision = BassDivision.TwoBeats,
    val rateHz: Double = 0.7, val fm: Double = 0.0, val drive: Double = 0.0,
    val patch: BassPatch? = null, val extraFamilies: Set<BassFamily> = emptySet(),
    val levelTrim: Double = 1.0
) {
    fun validated() = copy(movement = movement.takeIf { it.isFinite() }?.coerceIn(0.0,1.0) ?: 0.35,
        detuneCents = detuneCents.takeIf { it.isFinite() }?.coerceIn(0.0,24.0) ?: 9.0,
        highPassHz = highPassHz.takeIf { it.isFinite() }?.coerceIn(60.0,250.0) ?: 110.0,
        rateHz = rateHz.takeIf { it.isFinite() }?.coerceIn(0.1,8.0) ?: 0.7,
        fm = fm.takeIf { it.isFinite() }?.coerceIn(0.0,1.0) ?: 0.0,
        drive = drive.takeIf { it.isFinite() }?.coerceIn(0.0,1.0) ?: 0.0,
        levelTrim = levelTrim.takeIf { it.isFinite() }?.coerceIn(0.65,1.5) ?: 1.0)
}
@Serializable data class Instrument(
    val wave: Wave = Wave.Triangle, val sample: String? = null,
    val envelope: Envelope = Envelope(), val gain: Double = 0.6, val pan: Double = 0.0,
    val octave: Int = 0, val cutoff: Double = 16000.0, val resonance: Double = 0.707,
    val effects: Effects = Effects(), val timbre: SynthTimbre = SynthTimbre.Basic,
    val harmonicContent: Double = 0.5,
    val stereoWidth: Double = 1.0, val synthSpread: Double = 0.0,
    val chorus: ChorusSettings = ChorusSettings(), val bassDesign: BassDesign = BassDesign()
)
/** Transfer sound identity while retaining the track's mix settings. */
internal fun Instrument.withSoundFrom(sound: Instrument): Instrument {
    val mid = sound.sample == null && sound.timbre == SynthTimbre.FoundationMid
    return copy(sample = sound.sample,timbre = sound.timbre,wave = sound.wave,envelope = sound.envelope,
        harmonicContent = sound.harmonicContent,bassDesign = if (mid) sound.bassDesign else bassDesign,
        cutoff = if (mid) sound.cutoff else cutoff,stereoWidth = if (mid) sound.stereoWidth else stereoWidth)
}
@Serializable data class WeightedDuration(val ticks: Int, val weight: Double = 1.0)
@Serializable data class GenerationConfig(
    val tonic: Int = 9, val scale: Scale = Scale.NaturalMinor,
    val bpm: Int = 80, val meter: Meter = Meter(),
    val progression: List<Int> = listOf(0,5,2,6),
    val randomHarmony: Boolean = false, val fixedChord: Boolean = false,
    val chordSize: Int = 3, val smoothVoicing: Boolean = true,
    val chordQuality: ChordQuality = ChordQuality.Diatonic, val harmonicTension: Double = 0.3,
    val chordBars: Int = 1, val texture: Texture = Texture.Arpeggio,
    val bassPattern: BassPattern = BassPattern.Root, val arpPattern: ArpPattern = ArpPattern.UpDown,
    val drumGroove: DrumGroove = DrumGroove.Off, val drumLevel: Double = 0.75,
    val arpUnit: Int = 480, val bassUnit: Int = 1920,
    val durations: List<WeightedDuration> = listOf(WeightedDuration(480), WeightedDuration(960, 2.0), WeightedDuration(1920)),
    val restDurations: List<WeightedDuration> = listOf(WeightedDuration(480), WeightedDuration(960), WeightedDuration(1920)),
    val density: Double = 0.5, val metricAccent: Double = 0.6,
    val crossBarTies: Boolean = false, val tieChance: Double = 0.25,
    val bassRhythm: LayerRhythm = LayerRhythm(),
    val harmonyRhythm: LayerRhythm = LayerRhythm(restChance = 0.4),
    val restChance: Double = 0.12, val syncopation: Double = 0.2, val swing: Double = 0.0,
    val gate: Double = 0.9, val contour: Contour = Contour.Arch,
    val lowOctave: Int = 4, val highOctave: Int = 5, val maxLeap: Int = 7,
    val stepWeight: Double = 0.75, val chordWeight: Double = 0.7,
    val variation: Double = 0.25, val chromatic: Boolean = false,
    val motifBars: Int = 2, val phraseBars: Int = 4, val periodPhrases: Int = 2,
    val cellBeats: Int = 2, val relation: PhraseRelation = PhraseRelation.Vary,
    val development: Development = Development.Transpose,
    val resolution: Double = 0.8, val seed: Int = 42,
    val melody: Instrument = Instrument(),
    val bass: Instrument = Instrument(Wave.Sine, envelope = Envelope(0.02,0.15,0.7,0.12)),
    val harmony: Instrument = Instrument(Wave.Sine, envelope = Envelope(0.15,0.3,0.65,0.35)),
    val volume: Double = 1.0,
    val loFi: LoFiEffects = LoFiEffects(), val drumEffects: Effects = Effects(),
    val drumVariation: Double = 0.35, val fluteResponses: Boolean = false,
    val pentatonicMelody: Boolean = false, val ornamentChance: Double = 0.0,
    val drumLevels: Map<Drum,Double> = emptyMap(), val soloDrum: Drum? = null,
    val drumTone: Double = 0.45, val drumPartEffects: Map<Drum,Effects> = emptyMap(),
    val enabledLayers: Set<Voice> = Voice.entries.toSet(), val drumsEnabled: Boolean = true,
    val trackMix: TrackMixSettings = TrackMixSettings(),
    val arrangement: ArrangementSettings = ArrangementSettings(), val mixing: MixingSettings = MixingSettings(),
    val evolution: EvolutionSettings = EvolutionSettings(), val tracks: List<MusicTrack>? = null,
    val drumKit: DrumKit = DrumKit.Synth,
    val melodyEngine: MelodyEngine = MelodyEngine.Legacy,
    val leapRecovery: Double = 0.65, val melodyTemperature: Double = 1.0,
    val dnbPhrasePlanner: Boolean = false, val dnbDrumDetail: DnbDrumDetail = DnbDrumDetail(),
    val breakSettings: BreakSettings = BreakSettings()
) {
    fun validated(): GenerationConfig {
        val m = meter.takeIf { it.numerator in 1..12 && it.denominator in listOf(2,4,8,16) } ?: Meter()
        val safeMeter = if (m.groups.isNotEmpty() && m.groups.all { it > 0 } && m.groups.sum() == m.numerator) m else m.copy(groups = List(m.numerator) { 1 })
        fun inst(i: Instrument) = InstrumentLibrary.migrate(i).let { i -> i.copy(sample = i.sample?.takeIf { InstrumentCatalog.find(it) != null }, gain = i.gain.coerceIn(0.0,1.0), pan = i.pan.coerceIn(-1.0,1.0),
            harmonicContent = i.harmonicContent.coerceIn(0.0,1.0),
            stereoWidth = i.stereoWidth.coerceIn(0.0,1.0), synthSpread = i.synthSpread.coerceIn(0.0,1.0),
            octave = i.octave.coerceIn(-2,2), cutoff = i.cutoff.coerceIn(40.0,20000.0), resonance = i.resonance.coerceIn(0.5,8.0),
            effects = i.effects.validated(), chorus = i.chorus.validated(), bassDesign = i.bassDesign.validated(),
            envelope = i.envelope.let { Envelope(it.attack.coerceIn(0.001,5.0), it.decay.coerceIn(0.001,5.0), it.sustain.coerceIn(0.0,1.0), it.release.coerceIn(0.005,5.0)) }) }
        val lo = lowOctave.coerceIn(1,6)
        return copy(tracks = validTracks(), breakSettings = breakSettings.validated(), dnbDrumDetail = dnbDrumDetail.validated(), trackMix = trackMix.validated(), arrangement = arrangement.validated(), mixing = mixing.validated(), evolution = evolution.validated(), tonic = ((tonic % 12)+12)%12, bpm = bpm.coerceIn(40,240), meter = safeMeter,
            progression = progression.filter { it in scale.intervals.indices }.take(32).ifEmpty { listOf(0) },
            harmonicTension = harmonicTension.coerceIn(0.0,1.0), drumLevel = drumLevel.coerceIn(0.0,1.0),
            chordSize = chordSize.coerceIn(3,5), chordBars = chordBars.coerceIn(1,8),
            arpUnit = arpUnit.takeIf { it in listOf(240,320,480,640,960,1920) } ?: 480,
            bassUnit = bassUnit.takeIf { it in listOf(480,960,1920,3840) } ?: 1920,
            cellBeats = cellBeats.coerceIn(1,4),
            durations = cleanDurations(durations), restDurations = cleanDurations(restDurations),
            density = density.coerceIn(0.0,1.0), metricAccent = metricAccent.coerceIn(0.0,1.0), tieChance = tieChance.coerceIn(0.0,1.0),
            bassRhythm = bassRhythm.validated(), harmonyRhythm = harmonyRhythm.validated(),
            restChance = restChance.coerceIn(0.0,1.0), syncopation = syncopation.coerceIn(0.0,1.0), swing = swing.coerceIn(0.0,0.45),
            gate = gate.coerceIn(0.1,1.0), lowOctave = lo, highOctave = highOctave.coerceIn(lo,7),
            maxLeap = maxLeap.coerceIn(1,12), stepWeight = stepWeight.coerceIn(0.0,1.0), chordWeight = chordWeight.coerceIn(0.0,1.0),
            variation = variation.coerceIn(0.0,1.0), motifBars = motifBars.coerceIn(1,8).coerceAtMost(phraseBars.coerceIn(1,8)),
            phraseBars = phraseBars.coerceIn(1,8), periodPhrases = periodPhrases.coerceIn(1,4),
            resolution = resolution.coerceIn(0.0,1.0), volume = volume.coerceIn(0.0,1.0),
            leapRecovery = leapRecovery.takeIf { it.isFinite() }?.coerceIn(0.0,1.0) ?: 0.65,
            melodyTemperature = melodyTemperature.takeIf { it.isFinite() }?.coerceIn(0.25,2.0) ?: 1.0,
            loFi = loFi.validated(), drumEffects = drumEffects.validated(), drumVariation = drumVariation.coerceIn(0.0,1.0),
            ornamentChance = ornamentChance.coerceIn(0.0,1.0),
            drumLevels = drumLevels.mapValues { it.value.coerceIn(0.0,1.0) }, drumTone = drumTone.coerceIn(0.0,1.0),
            drumPartEffects = drumPartEffects.mapValues { it.value.validated() },
            melody = inst(melody), bass = inst(bass), harmony = inst(harmony))
    }
    fun instrument(v: Voice) = when(v) { Voice.Melody -> melody; Voice.Bass -> bass; Voice.Harmony -> harmony }
    fun pitch(degree: Int, octave: Int): Int {
        val s = scale.intervals
        val i = ((degree % s.size) + s.size) % s.size
        val oct = (degree - i) / s.size
        return 12 * (octave + 1 + oct) + tonic + s[i]
    }
    fun chord(degree: Int, octave: Int): List<Int> {
        if (chordQuality != ChordQuality.Diatonic) return chordQuality.offsets.map { pitch(degree,octave)+it }
        if (scale.intervals.size == 7) return (0 until chordSize).map { pitch(degree + it*2, octave) }
        // Non-heptatonic scales use the nearest available scale tones to thirds.
        val root = pitch(degree, octave)
        val candidates = (-7..20).map { pitch(degree + it, octave) }.distinct().sorted()
        val third = candidates.filter { it > root }.minBy { abs(it-root-4) }
        val fifth = candidates.filter { it > third }.minBy { abs(it-root-7) }
        val result = mutableListOf(root, third, fifth)
        if (chordSize >= 4) result += candidates.filter { it > fifth }.minBy { abs(it-root-10) }
        if (chordSize >= 5) result += candidates.filter { it > result.last() }.minBy { abs(it-root-14) }
        return result
    }
}
fun midiFrequency(note: Double) = 440.0 * 2.0.pow((note-69.0)/12.0)

data class ScoreEvent(val voice: Voice, val pitch: Int, val start: Long, val duration: Int, val velocity: Double,
    val drum: Drum? = null, val response: Boolean = false, val toneFactor: Double = 1.0, val trackId: String? = null,
    val breakSlice: BreakSlice? = null)

/** A lighter pulse for automatic groove sections. Explicit track choices bypass this reduction. */
private fun keepSparseDrum(e: ScoreEvent, meter: Meter, section: SectionType): Boolean {
    val local = (e.start % meter.ticks).toInt()
    return when(e.drum) {
        Drum.Kick -> local == 0 || local == meter.ticks/2
        Drum.Snare, Drum.Clap -> section == SectionType.Breakdown && local == meter.ticks-meter.unit
        Drum.Hat, Drum.ClosedHat, Drum.OpenHat -> local % meter.unit == meter.unit/2
        Drum.Rim -> false
        null -> true
    }
}
data class MotifNote(val offset: Int, val duration: Int, val degree: Int, val rest: Boolean)
data class CompositionState(val random: UInt, val bar: Long = 0, val previousPitch: Int? = null,
    val motif: List<MotifNote> = emptyList(), val previousChord: List<Int> = emptyList(),
    val currentDegree: Int = 0, val lastPhrase: List<ScoreEvent> = emptyList(),
    val theme: List<ThemeTone> = emptyList(), val trackStates: Map<String,CompositionState> = emptyMap(),
    val melodyStates: Map<String,MelodyMemory> = emptyMap())
data class Segment(val events: List<ScoreEvent>, val next: CompositionState, val chords: List<Pair<Long, Int>>)
internal class RandomBits(var state: UInt) {
    fun next(): Double {
        state = state * 1664525u + 1013904223u
        return state.toDouble() / 4294967296.0
    }
    fun <T> pick(items: List<T>): T = items[(next()*items.size).toInt().coerceAtMost(items.lastIndex)]
    fun <T> weighted(items: List<T>, weight: (T)->Double): T {
        val total = items.sumOf { weight(it).coerceAtLeast(0.0) }
        if (total <= 0) return pick(items)
        var x = next()*total
        for (item in items) { x -= weight(item).coerceAtLeast(0.0); if (x < 0) return item }
        return items.last()
    }
}
class CompositionEngine {
    fun initial(seed: Int) = CompositionState(seed.toUInt())

    fun generate(config: GenerationConfig, state: CompositionState): Segment {
        val c = config.validated()
        if (c.tracks != null) return generateTracks(c,state)
        val harmonyConfig = if (c.arrangement.enabled && c.arrangement.form == MusicalForm.Blues &&
            c.scale.intervals.size == 7) c.copy(progression = listOf(0,0,0,0,3,3,0,0,4,3,0,4),
            fixedChord = false, randomHarmony = false, chordBars = 1, chordQuality = ChordQuality.Dominant7)
            else c
        if (c.melodyEngine == MelodyEngine.Phrase) {
            // Retain the existing accompaniment and arrangement processing.
            val legacy = generate(c.copy(melodyEngine = MelodyEngine.Legacy),state)
            val id = "melody"
            val (melody,memory) = PhraseMelody().generate(harmonyConfig,melodyMemory(c,state,id),
                MelodyPart.Hook,legacy.chords,state.bar*c.meter.ticks)
            val accompaniment = legacy.events.filterNot { it.voice == Voice.Melody && it.drum == null }
            val shaped = shapePhraseMelody(c,state,melody)
            return legacy.copy(events = (accompaniment+shaped).sortedBy { it.start },
                next = legacy.next.copy(melodyStates = mapOf(id to memory)))
        }
        val raw = generatePhrase(harmonyConfig, state)
        if (!c.arrangement.enabled) return raw
        val pos = c.arrangement.position(state.bar,c.phraseBars)
        val section = c.arrangement.timeline()[pos.section]
        val level = c.arrangement.level(section,pos.progress)
        val start = state.bar*c.meter.ticks
        val original = raw.events.filter { it.voice == Voice.Melody && it.drum == null && !it.response }
        val theme = state.theme.ifEmpty {
            original.map { ThemeTone(it.pitch,it.start-start,it.duration,it.velocity) }
        }
        val form = c.arrangement.form
        val contrasting = form in setOf(MusicalForm.Ternary,MusicalForm.Rondo,MusicalForm.AABA) &&
            section.type == SectionType.Breakdown
        val use = when(section.type) {
            SectionType.Intro, SectionType.Build -> ThemeUse.Fragment
            SectionType.Breakdown -> ThemeUse.Answer
            SectionType.Return -> ThemeUse.Variation
            else -> if (form == MusicalForm.StyleDefault && pos.phrase % 2 == 1) ThemeUse.Answer else ThemeUse.Hook
        }
        fun shift(p: Int, steps: Int): Int {
            val scale = c.scale.intervals
            val candidates = (-3..12).flatMap { oct -> scale.map { 12*oct+c.tonic+it } }.sorted()
            val index = candidates.indices.minBy { kotlin.math.abs(candidates[it]-p) }
            return candidates[(index+steps).coerceIn(0,candidates.lastIndex)].coerceIn(0,127)
        }
        val melody = when(use) {
            ThemeUse.Hook -> theme
            ThemeUse.Fragment -> theme.filter { it.offset < c.meter.ticks*maxOf(1,c.phraseBars/2) }
            ThemeUse.Answer -> theme.mapIndexed { i,t ->
                if (i >= theme.size*3/4) t.copy(pitch = shift(t.pitch, -1)) else t
            }
            ThemeUse.Variation -> theme.mapIndexed { i,t ->
                if (i >= theme.size*3/4) t.copy(pitch = shift(t.pitch,1)) else t
            }
        }.map { ScoreEvent(Voice.Melody,if (contrasting) shift(it.pitch,if (form == MusicalForm.Rondo && pos.section == 3) 4 else 3) else it.pitch,
            start+it.offset,it.duration,it.velocity) }
        val end = start+c.phraseBars.toLong()*c.meter.ticks
        val boundary = pos.phrase == section.phrases-1
        val fills = if (boundary && section.type == SectionType.Build && section.drums) {
            val beat = c.meter.unit
            (0 until 4).map { i ->
                ScoreEvent(Voice.Harmony,60,end-beat+i*beat/4,beat/8,
                    0.35+i*0.08,Drum.Snare)
            }.filterNot { fill -> c.dnbPhrasePlanner && raw.events.any {
                it.drum == fill.drum && it.start == fill.start
            } }
        } else emptyList()
        val events = (raw.events.filter { it.voice != Voice.Melody || it.drum != null || it.response } + melody + fills)
            .filter { if (it.drum != null) section.drums else it.voice in section.layers }
            .filter { e ->
                // Keep the pulse through quieter sections while leaving room for the theme.
                val sparse = c.arrangement.automatic && c.arrangement.style != ArrangementStyle.Ambient &&
                    section.type in setOf(SectionType.Intro,SectionType.Breakdown)
                !sparse || keepSparseDrum(e,c.meter,section.type)
            }
            .filterNot { boundary && section.type == SectionType.Build && it.start >= end-c.meter.unit/2 }
            .map { e ->
                val progress = (e.start-start).toDouble()/(end-start).coerceAtLeast(1)
                val rise = if (section.type == SectionType.Build)
                    (pos.phrase+progress)/section.phrases else 0.5
                val drumLevel = if (c.arrangement.automatic && c.arrangement.style != ArrangementStyle.Ambient &&
                    section.type in setOf(SectionType.Intro,SectionType.Breakdown) && e.drum != null) 0.7 else 1.0
                e.copy(velocity = (e.velocity*(0.65+0.35*level)*drumLevel).coerceIn(0.0,1.0),
                    toneFactor = (0.45+0.4*level+0.15*rise).coerceIn(0.3,1.0))
            }
        return raw.copy(events = events.sortedBy { it.start }, next = raw.next.copy(theme = theme))
    }

    private fun generateTracks(c: GenerationConfig, state: CompositionState): Segment {
        val tracks = c.tracks.orEmpty()
        val section = c.arrangement.timeline()[c.arrangement.position(state.bar,c.phraseBars).section]
        val open = c.arrangement.copy(automatic = false, sections = c.arrangement.timeline().map {
            it.copy(layers = Voice.entries.toSet(), drums = true)
        })
        // The original generator owns the shared harmony and the legacy theme.
        val canonical = generate(c.copy(tracks = null,melodyEngine = MelodyEngine.Legacy),state.copy(trackStates = emptyMap()))
        val degrees = canonical.chords.map { it.second }
        val aligned = if (degrees.size == c.phraseBars) List(c.phraseBars) { index ->
            val offset = (state.bar % c.phraseBars).toInt()
            degrees[(index-offset+c.phraseBars)%c.phraseBars]
        } else c.progression
        val events = mutableMapOf<String,List<ScoreEvent>>()
        val next = mutableMapOf<String,CompositionState>()
        val drumSegments = mutableMapOf<Pair<DrumGroove,Boolean>,Segment>()
        val melodyStates = mutableMapOf<String,MelodyMemory>()
        val phraseTracks = if (c.melodyEngine == MelodyEngine.Phrase)
            tracks.filter { it.role == TrackRole.Melody && it.follows == null } else emptyList()
        val phraseIds = phraseTracks.map { it.id }.toSet()
        val melodyEvents = mutableMapOf<String,List<ScoreEvent>>()
        val hooks = mutableListOf<ScoreEvent>()
        // Hooks are generated first, including muted sources used by followers.
        for (track in phraseTracks.sortedWith(compareBy<MusicTrack> { it.melodyPart == MelodyPart.Answer }.thenBy { it.id })) {
            val (notes,memory) = PhraseMelody().generate(c.copy(density = track.density ?: c.density),melodyMemory(c,state,track.id),track.melodyPart,
                canonical.chords,state.bar*c.meter.ticks,if (track.melodyPart == MelodyPart.Answer) hooks else emptyList())
            melodyStates[track.id] = memory
            val shaped = shapePhraseMelody(c,state,notes,respectLayers = false)
            if (track.melodyPart != MelodyPart.Answer && track.participates(section,c.arrangement.enabled)) hooks += shaped
            melodyEvents[track.id] = shaped.map { it.copy(trackId = track.id, pitch = (it.pitch+track.transpose).coerceIn(0,127)) }
        }
        for (track in tracks) {
            if (track.id == BREAK_TRACK) {
                val firstBar = state.bar
                events[track.id] = (firstBar until firstBar+c.phraseBars).flatMap { breakEvents(c,it) }
                continue
            }
            if (track.id in phraseIds) {
                events[track.id] = melodyEvents[track.id].orEmpty()
                continue
            }
            val role = track.role.voice()
            val legacyRole = when(track.id) {
                "melody" -> TrackRole.Melody
                "harmony" -> TrackRole.Harmony
                "bass" -> TrackRole.Bass
                "drums" -> TrackRole.Drums
                else -> null
            }
            val unchangedPattern = track.legacy && track.role == legacyRole &&
                track.density == null && track.bassPattern == null && track.texture == null &&
                track.drumGroove == null && track.participation == TrackParticipation.Auto && track.sections.isEmpty()
            val segment = if (track.role == TrackRole.Drums && track.density == null) {
                val groove = track.drumGroove ?: c.drumGroove
                val forced = track.participation == TrackParticipation.On || section.type in track.sections
                drumSegments.getOrPut(groove to forced) {
                    // Generate the full groove before applying track participation. A forced-on
                    // track must still have notes when the section's drums are disabled.
                    if (!forced && groove == c.drumGroove && c.drumsEnabled &&
                        (!c.arrangement.enabled || section.drums)) canonical
                    else generate(c.copy(tracks = null, arrangement = open, drumsEnabled = true, drumGroove = groove),
                            state.copy(trackStates = emptyMap()))
                }
            } else if (unchangedPattern) canonical else {
                val prior = state.trackStates[track.id] ?: CompositionState(
                    state.random xor track.id.hashCode().toUInt(),bar = state.bar)
                val local = c.copy(tracks = null, melodyEngine = MelodyEngine.Legacy, arrangement = open,
                    enabledLayers = Voice.entries.toSet(), drumsEnabled = true,
                    progression = aligned, fixedChord = false, randomHarmony = false, chordBars = 1,
                    density = track.density ?: c.density,
                    bassPattern = track.bassPattern ?: c.bassPattern,
                    texture = track.texture ?: c.texture,
                    drumGroove = track.drumGroove ?: c.drumGroove)
                generate(local,prior.copy(bar = state.bar,trackStates = emptyMap()))
            }
            next[track.id] = segment.next.copy(trackStates = emptyMap())
            val raw = segment.events.filter { e ->
                if (track.id == BREAK_TRACK) e.breakSlice != null else if (track.role == TrackRole.Drums) e.drum != null && (track.drumParts.isEmpty() || e.drum in track.drumParts) else e.drum == null && e.voice == role
            }
            val sparseDrums = c.arrangement.enabled && c.arrangement.automatic &&
                c.arrangement.style != ArrangementStyle.Ambient &&
                section.type in setOf(SectionType.Intro,SectionType.Breakdown) &&
                track.participation == TrackParticipation.Auto && section.type !in track.sections
            val arrangedRaw = if (track.id == BREAK_TRACK) raw else if (track.role == TrackRole.Drums && sparseDrums)
                raw.filter { keepSparseDrum(it,c.meter,section.type) } else raw
            val shaped = if (track.id == BREAK_TRACK) arrangedRaw else if (track.role == TrackRole.Atmosphere || track.role == TrackRole.FX)
                arrangedRaw.filterIndexed { index, _ -> index % (if (track.role == TrackRole.Atmosphere) 4 else 8) == 0 }
                    .map { it.copy(duration = (it.duration * 2).coerceAtMost((c.meter.ticks-it.start % c.meter.ticks).toInt()),velocity = it.velocity*0.65) }
                else arrangedRaw
            events[track.id] = shaped.map { it.copy(trackId = track.id, pitch = (it.pitch+track.transpose).coerceIn(0,127)) }
        }
        val result = tracks.filter {
            it.participates(section,c.arrangement.enabled) &&
                !(it.legacy && it.role == TrackRole.Drums && (!c.drumsEnabled || c.drumGroove == DrumGroove.Off))
        }.flatMap { t ->
            // Follow one source only. Cycles cannot recurse and muted sources still supply notes.
            val source = t.follows?.let { events[it] }
            if (source != null) source.map { it.copy(trackId = t.id, voice = t.role.voice(),
                drum = if (t.role == TrackRole.Drums) it.drum ?: Drum.Hat else null,
                pitch = (it.pitch+t.transpose).coerceIn(0,127)) } else events[t.id].orEmpty()
        }.sortedBy { it.start }
        return Segment(result,canonical.next.copy(trackStates = next,melodyStates = melodyStates),canonical.chords)
    }

    private fun generatePhrase(config: GenerationConfig, state: CompositionState): Segment {
        val c = config.validated()
        val r = RandomBits(state.random)
        val barTicks = c.meter.ticks
        val accents = c.meter.groups.runningFold(0) { a,b -> a+b }.dropLast(1).map { it*c.meter.unit }.toSet()
        val start = state.bar * barTicks
        val events = mutableListOf<ScoreEvent>()
        val chords = mutableListOf<Pair<Long, Int>>()
        var previous = state.previousPitch
        var voicing = state.previousChord
        var degree = state.currentDegree.coerceIn(c.scale.intervals.indices)
        val planner = RhythmPlanner()
        val melodyRhythm = LayerRhythm(c.durations,c.restDurations,c.restChance,c.density,c.metricAccent,c.syncopation)
        val motif = if (state.motif.isEmpty() || state.bar % (c.phraseBars*c.periodPhrases) == 0L) {
            val notes = mutableListOf<MotifNote>()
            var previousBar = emptyList<MotifNote>()
            for (bar in 0 until c.motifBars) {
                val barNotes = if (previousBar.isNotEmpty() && r.next() >= c.variation) previousBar else {
                    val cellDegrees = mutableMapOf<Int,Int>()
                    planner.plan(c.meter,melodyRhythm,r::next).map { step ->
                        val cellPosition = step.offset % (c.cellBeats*QUARTER)
                        val pitchDegree = if (r.next() < c.variation) r.pick((-2..4).toList())
                            else cellDegrees.getOrPut(cellPosition) { r.pick((-2..4).toList()) }
                        MotifNote(step.offset,step.duration,pitchDegree,step.rest)
                    }
                }
                notes += barNotes.map { it.copy(offset = it.offset+bar*barTicks) }
                previousBar = barNotes
            }
            notes
        } else state.motif
        val phraseIndex = (state.bar/c.phraseBars % c.periodPhrases).toInt()
        val repeatPhrase = phraseIndex%2 == 1 && c.relation == PhraseRelation.Repeat && state.lastPhrase.isNotEmpty()
        val melodyDegrees = if (c.pentatonicMelody && c.scale == Scale.NaturalMinor)
            listOf(0,2,3,4,6) else if (c.pentatonicMelody && c.scale == Scale.Major)
            listOf(0,1,2,4,5) else c.scale.intervals.indices.toList()
        val pitches = (c.lowOctave..c.highOctave).flatMap { oct -> melodyDegrees.map { c.pitch(it,oct) } }
            .filter { it in 0..127 }
        val low = pitches.minOrNull() ?: 0
        val high = pitches.maxOrNull() ?: 127
        var lastMelodyIndex = -1
        var lastMelodyEnd = -1L
        for (bar in 0 until c.phraseBars) {
            val globalBar = state.bar+bar
            val position = if ((c.dnbPhrasePlanner || c.dnbDrumDetail.enabled) && c.arrangement.enabled)
                c.arrangement.position(globalBar,c.phraseBars) else null
            val sectionBar = if (position != null) {
                position.phrase.toLong()*c.phraseBars + globalBar%c.phraseBars
            } else globalBar
            val timeline = if (position != null) c.arrangement.timeline() else emptyList()
            val transition = position != null && timeline.isNotEmpty() &&
                sectionBar == timeline[position.section].phrases.toLong()*c.phraseBars-1 &&
                timeline[(position.section+1)%timeline.size].type in setOf(SectionType.Drop,SectionType.Return)
            val at = start+bar.toLong()*barTicks
            if (c.fixedChord) degree = c.progression.first()
            else if (c.randomHarmony) {
                if (globalBar % c.chordBars == 0L || voicing.isEmpty())
                    degree = r.weighted(c.scale.intervals.indices.toList()) {
                        if (it == 0) 1.0+5*(1.0-c.harmonicTension) else 1.0+3*c.harmonicTension
                    }
            } else degree = c.progression[(globalBar/c.chordBars % c.progression.size).toInt()]
            chords += at to degree
            val rootChord = c.chord(degree,3)
            val chord = if (c.smoothVoicing && voicing.isNotEmpty()) {
                (0 until rootChord.size).flatMap { inversion ->
                    val v = (rootChord.drop(inversion) + rootChord.take(inversion).map { it+12 }).sorted()
                    (-1..1).map { shift -> v.map { it+shift*12 } }
                }.minBy { v -> v.mapIndexed { i,p -> abs(p-voicing.getOrElse(i) { p }) }.sum() }
            } else rootChord
            voicing = chord
            val bassRoot = c.pitch(degree,2)
            var bassAt = 0
            var bassStep = 0
            val bassDuration = if (c.bassPattern == BassPattern.Root) barTicks else c.bassUnit
            if (c.bassPattern == BassPattern.House) {
                // Offbeat roots leave space for the kick.
                var beatAt = 0
                while (beatAt < barTicks) {
                    val off = beatAt + QUARTER/2
                    if (off < barTicks) events += ScoreEvent(Voice.Bass,bassRoot.coerceIn(0,127),at+off,
                        minOf(QUARTER*3/8,barTicks-off),0.85)
                    beatAt += QUARTER
                }
            }
            if (c.bassPattern == BassPattern.ChillHop) {
                val offsets = listOf(0, QUARTER*3/2, QUARTER*5/2, QUARTER*7/2)
                val notes = listOf(bassRoot,bassRoot+7,bassRoot,bassRoot+12)
                offsets.forEachIndexed { index, offset ->
                    if (offset < barTicks && (index == 0 || r.next() >= if (index == 3) 0.55 else 0.2)) {
                        val end = minOf(barTicks, offsets.getOrElse(index+1) { barTicks })
                        events += ScoreEvent(Voice.Bass,notes[index].coerceIn(0,127),at+offset,
                            ((end-offset)*0.82).toInt().coerceAtLeast(1),if (index == 0) 0.8 else 0.62)
                    }
                }
            }
            val useDnbPlan = c.dnbPhrasePlanner && c.meter.numerator == 4 && c.meter.denominator == 4
            fun plannedBass(notes: List<DnbPhraseNote>) {
                for (note in notes) {
                    val unit = QUARTER/4
                    events += ScoreEvent(Voice.Bass,(bassRoot+note.pitch).coerceIn(0,127),
                        at+note.step*unit,note.length*unit,note.level)
                }
            }
            if (c.bassPattern == BassPattern.DrumAndBass && useDnbPlan)
                plannedBass(DnbPhrasePlanner.bar(c.seed,globalBar,c.drumVariation,sectionBar).sub)
            else if (c.bassPattern == BassPattern.DrumAndBass) {
                val offsets = listOf(0, QUARTER*3/2, QUARTER*5/2, QUARTER*7/2)
                val notes = listOf(bassRoot, bassRoot, bassRoot+12, bassRoot)
                offsets.forEachIndexed { index, offset ->
                    if (offset < barTicks && (index == 0 || index == 2 || r.next() >= 0.25)) {
                        val end = minOf(barTicks,offsets.getOrElse(index+1) { barTicks })
                        events += ScoreEvent(Voice.Bass,notes[index].coerceIn(0,127),at+offset,
                            ((end-offset)*0.74).toInt().coerceAtLeast(1),if (index == 0) 0.86 else 0.66)
                    }
                }
            }
            if (c.bassPattern in dnbBassPatterns) {
                if (useDnbPlan) {
                    val plan = DnbPhrasePlanner.bar(c.seed,globalBar,c.drumVariation,sectionBar)
                    val notes = when(c.bassPattern) {
                        BassPattern.NeuroMid -> plan.mid
                        BassPattern.NeuroAnswer -> plan.answer
                        else -> plan.sub
                    }
                    plannedBass(notes)
                } else dnbBassNotes(c.bassPattern,globalBar).forEach { note ->
                    val offset = note.eighths*QUARTER/2
                    val duration = (note.length*QUARTER/2).toInt()
                    if (offset < barTicks) events += ScoreEvent(Voice.Bass,(bassRoot+note.pitch).coerceIn(0,127),
                        at+offset,minOf(duration,barTicks-offset).coerceAtLeast(1),note.level)
                }
            }
            if (c.bassPattern == BassPattern.Metered) {
                planner.plan(c.meter,c.bassRhythm,r::next).filterNot { it.rest }.forEach {
                    events += ScoreEvent(Voice.Bass,bassRoot.coerceIn(0,127),at+it.offset,
                        (it.duration*0.92).toInt().coerceAtLeast(1),0.7*it.strength)
                }
            }
            while (bassAt < barTicks) {
                if (c.bassPattern in dnbBassPatterns || c.bassPattern in listOf(BassPattern.House, BassPattern.Metered, BassPattern.ChillHop, BassPattern.DrumAndBass)) break
                val dur = minOf(bassDuration,barTicks-bassAt)
                val p = when(c.bassPattern) {
                    BassPattern.Root -> bassRoot
                    BassPattern.RootFifth -> bassRoot + if (bassStep%2 == 1) 7 else 0
                    BassPattern.Walking -> if (bassStep%2 == 0) bassRoot else c.pitch(degree+1,2)
                    BassPattern.House -> bassRoot
                    BassPattern.Metered -> bassRoot
                    BassPattern.ChillHop, BassPattern.DrumAndBass, BassPattern.Dancefloor, BassPattern.Neuro, BassPattern.DanceDnB, BassPattern.Dancehall, BassPattern.NeuroAnswer, BassPattern.NeuroMid -> bassRoot
                }
                events += ScoreEvent(Voice.Bass,p.coerceIn(0,127),at+bassAt,(dur*0.92).toInt().coerceAtLeast(1),0.7)
                bassAt += dur; bassStep++
            }
            if (!(c.drumGroove == DrumGroove.ChillHop && globalBar % 8 == 7L)) when(c.texture) {
                Texture.Blocks -> chord.forEach { events += ScoreEvent(Voice.Harmony,it.coerceIn(0,127),at,(barTicks*0.94).toInt(),0.42) }
                Texture.Arpeggio -> {
                    val pattern = when(c.arpPattern) {
                        ArpPattern.Up -> chord
                        ArpPattern.Down -> chord.reversed()
                        ArpPattern.UpDown -> chord + chord.drop(1).dropLast(1).reversed()
                    }
                    var t = 0
                    var n = 0
                    while (t < barTicks) {
                        val d = minOf(c.arpUnit,barTicks-t)
                        events += ScoreEvent(Voice.Harmony,pattern[n++ % pattern.size].coerceIn(0,127),at+t,(d*0.85).toInt().coerceAtLeast(1),0.42)
                        t += d
                    }
                }
                Texture.Off -> Unit
                Texture.Stabs -> {
                    val offsets = listOf(QUARTER/2, QUARTER*7/4, QUARTER*5/2, QUARTER*7/2)
                    for (offset in offsets.filter { it < barTicks }) {
                        chord.forEach { events += ScoreEvent(Voice.Harmony,it.coerceIn(0,127),at+offset,
                            minOf(QUARTER*3/16,barTicks-offset),0.55) }
                    }
                }
                Texture.Metered -> {
                    planner.plan(c.meter,c.harmonyRhythm,r::next).filterNot { it.rest }.forEach { step ->
                        chord.forEach { p -> events += ScoreEvent(Voice.Harmony,p.coerceIn(0,127),at+step.offset,
                            (step.duration*0.85).toInt().coerceAtLeast(1),0.42*step.strength) }
                    }
                }
            }
            // A deterministic per-hit variation keeps the pulse stable when other layers change.
            fun humanLevel(kind: Drum, offset: Int, level: Double): Double {
                var x = (c.seed.toLong() + globalBar*104729 + offset*31L + kind.ordinal*997L).toUInt()
                x = (x xor (x shr 16))*0x45d9f3bu
                x = (x xor (x shr 16))*0x45d9f3bu
                x = x xor (x shr 16)
                val variation = x.toDouble()/UInt.MAX_VALUE.toDouble()
                return (level*(1.0-c.drumVariation*variation*0.24)*c.drumLevel).coerceIn(0.0,1.0)
            }
            fun drum(kind: Drum, offset: Int, duration: Int, level: Double) {
                if (offset in 0 until barTicks) events += ScoreEvent(Voice.Harmony,60,at+offset,
                    minOf(duration,barTicks-offset),humanLevel(kind,offset,level),kind)
            }
            if (c.drumGroove != DrumGroove.Off && c.drumLevel > 0 && barTicks != QUARTER*4) {
                // Follow the meter's groups in odd meters, keeping every hit inside the bar.
                var tick = 0
                c.meter.groups.forEachIndexed { index, group ->
                    drum(if (index%2 == 0) Drum.Kick else Drum.Rim,tick,QUARTER/2,0.8)
                    tick += group*c.meter.unit
                }
                var t = 0
                while (t < barTicks) {
                    drum(Drum.ClosedHat,t,QUARTER/6,if (t%QUARTER == 0) 0.32 else 0.18)
                    t += QUARTER/2
                }
            } else if (c.drumGroove != DrumGroove.Off && c.drumLevel > 0) {
                when (c.drumGroove) {
                    DrumGroove.Dancefloor, DrumGroove.Neuro, DrumGroove.DanceDnB, DrumGroove.Dancehall -> {
                        val hits = if (c.dnbPhrasePlanner &&
                            c.meter.numerator == 4 && c.meter.denominator == 4)
                            dnbPlannedDrums(c.seed,globalBar,c.drumVariation,sectionBar)
                            else dnbDrumHits(c.drumGroove,globalBar,c.drumVariation)
                        detailedDnbDrums(hits,c.seed,globalBar,sectionBar,c.dnbDrumDetail,transition).forEach { hit ->
                            drum(hit.kind,hit.sixteenths*QUARTER/4+hit.tickOffset,hit.length*QUARTER/4,hit.level)
                        }
                    }
                    DrumGroove.DrumAndBass -> {
                        if (useDnbPlan || c.dnbDrumDetail.enabled) {
                            detailedDnbDrums(dnbPlannedDrums(c.seed,globalBar,c.drumVariation,sectionBar),
                                c.seed,globalBar,sectionBar,c.dnbDrumDetail,transition).forEach { hit ->
                                drum(hit.kind,hit.sixteenths*QUARTER/4+hit.tickOffset,hit.length*QUARTER/4,hit.level)
                            }
                            continue
                        }
                        // Two step break with a stable backbeat and alternating kick syncopation.
                        val kicks = if (globalBar%2 == 0L) listOf(0,QUARTER*5/2)
                            else listOf(0,QUARTER*3/2,QUARTER*5/2)
                        kicks.forEach { drum(Drum.Kick,it,QUARTER/2,0.95) }
                        for (beat in listOf(1,3)) drum(Drum.Snare,beat*QUARTER,QUARTER/3,0.95)
                        for (eighth in 0 until 8) {
                            val t = eighth*QUARTER/2
                            drum(if (eighth == 7 && globalBar%4 == 2L) Drum.OpenHat else Drum.ClosedHat,
                                t,QUARTER/6,if (eighth%2 == 0) 0.38 else 0.24)
                        }
                        if (globalBar%2 == 1L && c.drumVariation > 0)
                            drum(Drum.Snare,QUARTER*7/4,QUARTER/8,0.18+0.15*c.drumVariation)
                        if (globalBar%8 == 7L && c.drumVariation > 0)
                            drum(Drum.Snare,QUARTER*15/4,QUARTER/8,0.28+0.2*c.drumVariation)
                    }
                    DrumGroove.DeepHouse -> {
                        for (beat in 0 until 4) {
                            val t = beat*QUARTER
                            drum(Drum.Kick,t,QUARTER*3/4,1.0)
                            if (beat%2 == 1) drum(Drum.Clap,t,QUARTER/2,0.78)
                            val off = t+QUARTER/2+(c.swing*QUARTER/4).toInt()
                            drum(Drum.OpenHat,off,QUARTER/3,0.48)
                            if (globalBar%4 == 3L && beat == 3)
                                drum(Drum.ClosedHat,t+QUARTER*3/4,QUARTER/8,0.2)
                        }
                    }
                    DrumGroove.ChillHop -> {
                        val kicks = if (globalBar%2 == 0L) listOf(0,1440,2400) else listOf(0,1920,3120)
                        kicks.forEach { drum(Drum.Kick,it + if (it%QUARTER != 0) (c.swing*QUARTER/2).toInt() else 0,
                            QUARTER*3/4,0.95) }
                        for (beat in listOf(1,3)) drum(Drum.Snare,beat*QUARTER+(c.drumVariation*12).toInt(),QUARTER/2,0.78)
                        for (eighth in 0 until 8) {
                            val t = eighth*QUARTER/2 + if (eighth%2 == 1) (c.swing*QUARTER/2).toInt() else 0
                            val open = eighth == 7 && globalBar%4 == 2L
                            drum(if (open) Drum.OpenHat else Drum.ClosedHat,t,QUARTER/5,
                                if (eighth%2 == 0) 0.38 else 0.22)
                        }
                        if (globalBar%8 == 7L) drum(Drum.Rim,QUARTER*13/4,QUARTER/8,0.4)
                        else if (globalBar%4 == 2L) drum(Drum.Rim,QUARTER*9/4,QUARTER/8,0.25)
                    }
                    DrumGroove.Backbeat -> {
                        val kicks = if (globalBar%2 == 0L) listOf(0,1920) else listOf(0,1440,1920)
                        kicks.forEach { drum(Drum.Kick,it,QUARTER*3/4,0.95) }
                        for (beat in listOf(1,3)) drum(Drum.Snare,beat*QUARTER,QUARTER/2,0.9)
                        for (eighth in 0 until 8) {
                            val open = globalBar%4 == 3L && eighth == 7
                            drum(if (open) Drum.OpenHat else Drum.ClosedHat,eighth*QUARTER/2,QUARTER/5,
                                if (eighth%2 == 0) 0.4 else 0.27)
                        }
                    }
                    DrumGroove.Latin -> {
                        // Alternating 3–2 son clave on rim, with a lighter syncopated bass drum.
                        val threeSide = globalBar%2 == 0L
                        val clave = if (threeSide) listOf(0,1440,2880) else listOf(960,1920)
                        clave.forEach { drum(Drum.Rim,it,QUARTER/4,0.75) }
                        listOf(0,1440,2400,3360).forEach { drum(Drum.Kick,it,QUARTER/2,0.65) }
                        for (eighth in 0 until 8) drum(Drum.ClosedHat,eighth*QUARTER/2,QUARTER/5,
                            if (eighth%2 == 0) 0.25 else 0.36)
                    }
                    DrumGroove.Off -> Unit
                }
            }
            if (repeatPhrase) continue
            val barOffset = (bar % c.motifBars)*barTicks
            val barNotes = motif.filter { it.offset in barOffset until barOffset+barTicks }.sortedBy { it.offset }
            for ((index,note) in barNotes.withIndex()) {
                if (note.rest) continue
                val local = note.offset-barOffset
                val phraseOffset = bar*barTicks+local
                val target = when(c.contour) {
                    Contour.Free -> 0.5
                    Contour.Ascending -> phraseOffset.toDouble()/(barTicks*c.phraseBars)
                    Contour.Descending -> 1.0-phraseOffset.toDouble()/(barTicks*c.phraseBars)
                    Contour.Arch -> kotlin.math.sin(kotlin.math.PI*phraseOffset/(barTicks*c.phraseBars))
                    Contour.Valley -> 1.0-kotlin.math.sin(kotlin.math.PI*phraseOffset/(barTicks*c.phraseBars))
                }
                val near = pitches.filter { previous == null || abs(it-previous!!) <= c.maxLeap }.ifEmpty { pitches }
                val chordClasses = rootChord.map { it%12 }
                val accent = local in accents
                val beat = local % c.meter.unit == 0
                val ending = barTicks*c.phraseBars-phraseOffset <= c.meter.unit*2
                var motifDegree = note.degree
                val repeat = globalBar/c.motifBars > 0
                val phraseIndex = (globalBar/c.phraseBars % c.periodPhrases).toInt()
                if (repeat && r.next() < c.variation) {
                    motifDegree = when(c.development) {
                        Development.Repeat -> motifDegree
                        Development.Transpose -> motifDegree + if (phraseIndex%2 == 0) 1 else -1
                        Development.Invert -> -motifDegree
                        Development.Fragment -> if (index%2 == 0) motifDegree else motifDegree-1
                    }
                }
                if (phraseIndex%2 == 1 && c.relation == PhraseRelation.Contrast) motifDegree += 2
                val motifClass = c.pitch(motifDegree,4)%12
                var pitch = r.weighted(near) { p ->
                    val distance = previous?.let { abs(p-it) } ?: 0
                    val step = if (distance <= 2) 1.0+5*c.stepWeight else 1.0
                    val chordBias = if (p%12 in chordClasses) 1.0+5*c.chordWeight*(if (accent) 1.5 else 0.5) else 1.0
                    val resolve = if (ending && p%12 == c.tonic) 1.0+12*c.resolution else 1.0
                    val contour = if (c.contour == Contour.Free) 1.0 else 1.0/(1.0+abs(p-(low+target*(high-low)))*0.18)
                    val motifBias = if (p%12 == motifClass) 40.0 else 1.0
                    step*chordBias*resolve*contour*motifBias
                }
                if (c.chromatic && !accent && r.next() < 0.08 && previous != null) {
                    val passing = previous!! + if (pitch >= previous!!) 1 else -1
                    if (passing in low..high && abs(passing-pitch) <= 2) pitch = passing
                }
                fun swung(t: Int): Int {
                    val beatStart = t/QUARTER*QUARTER
                    if (beatStart+QUARTER > barTicks) return t
                    val phase = t%QUARTER
                    val shift = c.swing*QUARTER/2
                    val warped = if (phase <= QUARTER/2) phase*(1+c.swing)
                        else phase+shift*(QUARTER-phase)/(QUARTER/2)
                    return beatStart+warped.toInt()
                }
                val offset = swung(local)
                val dur = (swung(local+note.duration)-offset).coerceAtLeast(1)
                if (c.crossBarTies && offset == 0 && lastMelodyIndex >= 0 && lastMelodyEnd == at && r.next() < c.tieChance) {
                    val prior = events[lastMelodyIndex]
                    val end = at+offset+(dur*c.gate).toLong().coerceAtLeast(1)
                    events[lastMelodyIndex] = prior.copy(duration = (end-prior.start).toInt())
                    lastMelodyEnd = at+local+note.duration
                    previous = prior.pitch
                    continue
                }
                val strength = if (local == 0) 1.0 else if (accent) 0.85 else if (beat) 0.65 else 0.4
                val length = (dur*c.gate).toInt().coerceAtLeast(1)
                val velocity = 0.8*(1-c.metricAccent*(1-strength))
                if (c.ornamentChance > 0 && length >= QUARTER/2 && r.next() < c.ornamentChance) {
                    val grace = QUARTER/8
                    val neighbor = pitches.filter { it < pitch }.maxOrNull() ?: pitch
                    events += ScoreEvent(Voice.Melody,neighbor,at+offset,grace,velocity*0.65)
                    events += ScoreEvent(Voice.Melody,pitch,at+offset+grace,length-grace,velocity)
                } else events += ScoreEvent(Voice.Melody,pitch,at+offset,length,velocity)
                lastMelodyIndex = events.lastIndex
                lastMelodyEnd = at+local+note.duration
                previous = pitch
            }
        }
        if (c.fluteResponses && !repeatPhrase && c.meter.ticks >= QUARTER*2) {
            for (bar in 1 until c.phraseBars step 2) {
                val end = start+(bar+1L)*barTicks
                val responseStart = end-QUARTER/2
                if (events.none { it.voice == Voice.Melody && it.start < end && it.start+it.duration > responseStart }) {
                    events += ScoreEvent(Voice.Melody,c.pitch(4,4).coerceIn(0,127),responseStart,QUARTER*3/8,0.36,response = true)
                }
            }
        }
        if (repeatPhrase) {
            state.lastPhrase.forEach { e -> events += e.copy(start = start+e.start) }
            previous = state.lastPhrase.lastOrNull()?.pitch ?: previous
        }
        val phrase = events.filter { it.voice == Voice.Melody }.sortedBy { it.start }.map { it.copy(start = it.start-start) }
        return Segment(events.sortedBy { it.start }, CompositionState(r.state,state.bar+c.phraseBars,previous,motif,voicing,degree,phrase),chords)
    }
}
