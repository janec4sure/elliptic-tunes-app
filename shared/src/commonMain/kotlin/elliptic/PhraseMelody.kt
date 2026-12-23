package elliptic

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

@Serializable enum class MelodyEngine { Legacy, Phrase }
@Serializable enum class MelodyPart { Hook, Answer, Flow }

/** A scale degree includes its octave. Offsets and lengths are in score ticks. */
data class PhraseTone(val offset: Int, val duration: Int, val degree: Int, val velocity: Double)
data class MelodyMemory(
    val random: UInt,
    val motif: List<PhraseTone> = emptyList(),
    val previousPitch: Int? = null,
    val previousInterval: Int = 0,
    val phrase: Long = 0,
    val themeAge: Int = 0, val generation: Long = 0, val paceOffset: Int = 0
)

/** Pure, bounded phrase generation. Harmony supplies preferences without emitting notes. */
internal class PhraseMelody {
    fun generate(
        c: GenerationConfig, state: MelodyMemory, part: MelodyPart,
        chords: List<Pair<Long,Int>>, start: Long, occupied: List<ScoreEvent> = emptyList()
    ): Pair<List<ScoreEvent>,MelodyMemory> {
        val random = RandomBits(state.random)
        val barTicks = c.meter.ticks
        val length = barTicks * c.phraseBars
        val size = c.scale.intervals.size
        val allowedDegrees = if (c.pentatonicMelody && c.scale == Scale.NaturalMinor)
            listOf(0,2,3,4,6) else if (c.pentatonicMelody && c.scale == Scale.Major)
            listOf(0,1,2,4,5) else c.scale.intervals.indices.toList()
        val degrees = (c.lowOctave..c.highOctave).flatMap { octave ->
            allowedDegrees.map { octave*size+it }
        }.filter { c.pitch(it,0) in 0..127 }
        if (degrees.isEmpty()) return emptyList<ScoreEvent>() to state.copy(phrase = state.phrase+1)
        val pitches = degrees.associateWith { c.pitch(it,0) }
        val low = pitches.values.minOrNull()!!
        val high = pitches.values.maxOrNull()!!
        val motifLength = barTicks * c.motifBars.coerceAtMost(c.phraseBars)
        val planner = RhythmPlanner()
        val durations = if (part == MelodyPart.Flow) c.durations.map {
            it.copy(weight = it.weight * (0.75+it.ticks/QUARTER.toDouble()))
        } else c.durations
        val rhythm = LayerRhythm(durations,c.restDurations,c.restChance,c.density,c.metricAccent,c.syncopation)
        fun chordAt(offset: Int): Set<Int> {
            val degree = chords.lastOrNull { it.first <= start+offset }?.second ?: c.progression.first()
            return c.chord(degree,3).map { ((it%12)+12)%12 }.toSet()
        }
        fun target(offset: Int): Double {
            val x = offset.toDouble()/length
            val f = when(c.contour) {
                Contour.Free -> 0.5
                Contour.Ascending -> x
                Contour.Descending -> 1-x
                Contour.Arch -> sin(PI*x)
                Contour.Valley -> 1-sin(PI*x)
            }
            return low+(high-low)*f
        }
        fun choose(offset: Int, previous: Int?, interval: Int, preferred: Int? = null, ending: Boolean = false): Int {
            val nearby = degrees.filter { previous == null || abs(pitches.getValue(it)-previous) <= c.maxLeap }
                .ifEmpty { degrees }
            if (preferred != null && preferred in nearby && !ending &&
                (offset % c.meter.unit != 0 || pitches.getValue(preferred)%12 in chordAt(offset))) return preferred
            val chord = chordAt(offset)
            val scores = nearby.map { degree ->
                val p = pitches.getValue(degree)
                val delta = if (previous == null) 0 else p-previous
                val step = if (abs(delta) <= 2) c.stepWeight*1.8 else 0.0
                val contour = if (c.contour == Contour.Free) 0.0 else -abs(p-target(offset))/5.0
                val harmony = if (p%12 in chord) c.chordWeight else 0.0
                val recover = if (abs(interval) >= 5 && delta*interval < 0) 1.5*c.leapRecovery else 0.0
                val resolve = if (ending && p%12 == c.tonic) 3*c.resolution else 0.0
                val motif = if (degree == preferred) (if (ending) 2.0 else 4.0) else 0.0
                step+contour+harmony+recover+resolve+motif
            }
            val max = scores.maxOrNull()!!
            return nearby[random.weighted(nearby.indices.toList()) {
                exp((scores[it]-max)/c.melodyTemperature)
            }]
        }
        fun newMotif(): List<PhraseTone> {
            var prev = state.previousPitch
            var interval = state.previousInterval
            val result = mutableListOf<PhraseTone>()
            for (bar in 0 until motifLength/barTicks) {
                for (step in planner.plan(c.meter,rhythm,random::next)) {
                    if (step.rest) continue
                    val offset = bar*barTicks+step.offset
                    val d = choose(offset,prev,interval)
                    val p = pitches.getValue(d)
                    result += PhraseTone(offset,step.duration,d,step.strength)
                    interval = if (prev == null) 0 else p-prev
                    prev = p
                }
            }
            return result
        }
        fun motifScore(notes: List<PhraseTone>): Double {
            if (notes.isEmpty()) return -100.0
            val contourFit = notes.map { -abs(pitches.getValue(it.degree)-target(it.offset))/12.0 }.average()
            val leaps = notes.zipWithNext().map { (a,b) ->
                val distance = abs(pitches.getValue(a.degree)-pitches.getValue(b.degree))
                if (distance <= 2) 0.4 else -distance/12.0
            }.average().takeIf { it.isFinite() } ?: 0.0
            val tonal = notes.count { pitches.getValue(it.degree)%12 in chordAt(it.offset) }.toDouble()/notes.size
            return contourFit+leaps+tonal*c.chordWeight
        }
        val phase = state.themeAge % 4
        val refresh = state.motif.isEmpty() || (c.themeIntensity > 0 && state.themeAge >= c.themePace+state.paceOffset) ||
            state.motif.any { it.offset >= motifLength || it.degree !in pitches }
        val motif = if (refresh) {
            val fresh = List(3) { newMotif() }.sortedByDescending { motifScore(it) }
            if (state.motif.isNotEmpty() && state.generation % 3 != 2L && c.themeIntensity < 0.8 &&
                state.motif.all { it.degree in pitches && it.offset < motifLength }) {
                // Preserve the opening and compose a new ending at each handoff.
                val split = motifLength*2/3
                (state.motif.filter { it.offset < split } + fresh.first().filter { it.offset >= split })
                    .sortedBy { it.offset }
            } else fresh[0]
        } else state.motif
        var previous = state.previousPitch
        var interval = state.previousInterval
        val result = mutableListOf<ScoreEvent>()
        var logicalEnd: Long? = null
        val repeats = (length+motifLength-1)/motifLength
        for (repeat in 0 until repeats) {
            val shift = repeat*motifLength
            val transform = (phase == 2 && c.themeIntensity >= 0.25) ||
                (repeat > 0 && random.next() < c.themeIntensity*0.5)
            val pivot = motif.firstOrNull()?.degree ?: 0
            val desired = motif.map { tone ->
                val d = if (!transform) tone.degree else if (c.themeIntensity > 0.7 && phase == 3)
                    2*pivot-tone.degree else tone.degree + if (phase == 2) 1 else -1
                tone.copy(degree = d)
            }
            val shiftDegrees = (listOf(0,-size,size)).firstOrNull { amount ->
                desired.all { it.degree+amount in pitches }
            }
            val realized = if (shiftDegrees != null) desired.map { it.copy(degree = it.degree+shiftDegrees) } else motif
            val fragment = part == MelodyPart.Answer || (phase == 3 && c.themeIntensity > 0.85)
            val finalOffset = (0 until repeats).flatMap { cell ->
                realized.filter { !fragment || it.offset >= motifLength/2 }
                    .map { cell*motifLength+it.offset }.filter { it < length }
            }.maxOrNull()
            for (tone in realized) {
                val offset = shift+tone.offset
                if (offset >= length || (fragment && tone.offset < motifLength/2)) continue
                val resolve = offset == finalOffset && c.resolution > 0 && repeat == repeats-1
                val at = start+offset
                val swing = if ((offset%barTicks)%QUARTER == QUARTER/2) (c.swing*QUARTER/2).toInt() else 0
                val tie = c.crossBarTies && offset%barTicks == 0 && logicalEnd == at+swing &&
                    previous in pitches.values && random.next() < c.tieChance
                val degree = choose(offset,previous,interval,tone.degree,resolve)
                var pitch = if (tie) previous!! else pitches.getValue(degree)
                if (c.chromatic && previous != null && offset%c.meter.unit != 0 && random.next() < 0.08) {
                    val passing = previous + if (pitch >= previous) 1 else -1
                    if (passing in low..high && abs(passing-pitch) <= 2 && abs(passing-previous) <= c.maxLeap)
                        pitch = passing
                }
                val duration = (minOf(tone.duration,length-offset)*c.gate).toInt().coerceAtLeast(1)
                // Keep swing on the same bar and leave enough space before the next onset.
                val local = offset%barTicks
                val actualAt = at+swing
                val safeDuration = minOf(duration,barTicks-local-swing).coerceAtLeast(1)
                if (occupied.any { it.start < actualAt+safeDuration && it.start+it.duration > actualAt }) continue
                if (result.isNotEmpty() && result.last().start+result.last().duration > actualAt) continue
                val velocity = (0.8*(1-c.metricAccent*(1-tone.velocity)) *
                    if (part == MelodyPart.Answer) 0.85 else 1.0).coerceIn(0.0,1.0)
                val canTie = tie && result.lastOrNull()?.pitch == pitch
                if (canTie) {
                    val prior = result.last()
                    result[result.lastIndex] = prior.copy(duration = (actualAt+safeDuration-prior.start).toInt())
                } else if (c.ornamentChance > 0 && safeDuration >= QUARTER/2 && random.next() < c.ornamentChance) {
                    val grace = QUARTER/8
                    val neighbor = pitches.values.filter { it < pitch }.maxOrNull()
                    if (neighbor != null) {
                        result += ScoreEvent(Voice.Melody,neighbor,actualAt,grace,velocity*0.65)
                        result += ScoreEvent(Voice.Melody,pitch,actualAt+grace,safeDuration-grace,velocity,response = part == MelodyPart.Answer)
                    } else result += ScoreEvent(Voice.Melody,pitch,actualAt,safeDuration,velocity,response = part == MelodyPart.Answer)
                } else result += ScoreEvent(Voice.Melody,pitch,actualAt,safeDuration,velocity,response = part == MelodyPart.Answer)
                logicalEnd = if (local+tone.duration == barTicks) at+tone.duration else null
                interval = if (previous == null) 0 else pitch-previous
                previous = pitch
            }
        }
        return result to MelodyMemory(random.state,motif,previous,interval,state.phrase+1,
            if (refresh) 1 else state.themeAge+1, state.generation + if (refresh && state.motif.isNotEmpty()) 1 else 0, state.paceOffset)
    }
}

internal fun melodyMemory(c: GenerationConfig, state: CompositionState, id: String): MelodyMemory {
    // FNV-1a makes track streams independent of list order and platform hash implementations.
    var hash = 2166136261u
    for (ch in id) hash = (hash xor ch.code.toUInt()) * 16777619u
    return state.melodyStates[id] ?: MelodyMemory(c.seed.toUInt() xor hash, phrase = state.bar/c.phraseBars,
        paceOffset = (hash % 3u).toInt())
}

internal fun shapePhraseMelody(
    c: GenerationConfig, state: CompositionState, events: List<ScoreEvent>, respectLayers: Boolean = true
): List<ScoreEvent> {
    if (!c.arrangement.enabled) return events
    val pos = c.arrangement.position(state.bar,c.phraseBars)
    val section = c.arrangement.timeline()[pos.section]
    if (respectLayers && Voice.Melody !in section.layers) return emptyList()
    val end = (state.bar+c.phraseBars)*c.meter.ticks
    val boundary = pos.phrase == section.phrases-1
    val level = c.arrangement.level(section,pos.progress)
    return events.filterNot { boundary && section.type == SectionType.Build && it.start >= end-c.meter.unit/2 }
        .map { it.copy(velocity = (it.velocity*(0.65+0.35*level)).coerceIn(0.0,1.0),
            toneFactor = (0.45+0.4*level+0.15*0.5).coerceIn(0.3,1.0)) }
}

/** Keep unaffected track memories when editing during playback. */
internal fun retainedMelodyStates(
    old: GenerationConfig, new: GenerationConfig, states: Map<String,MelodyMemory>
): Map<String,MelodyMemory> {
    fun settings(c: GenerationConfig) = listOf(c.melodyEngine,c.tonic,c.scale,c.meter,c.phraseBars,c.motifBars,
        c.durations,c.restDurations,c.density,c.restChance,c.metricAccent,c.syncopation,c.swing,c.gate,
        c.contour,c.lowOctave,c.highOctave,c.maxLeap,c.stepWeight,c.chordWeight,c.variation,c.development,
        c.resolution,c.chromatic,c.pentatonicMelody,c.ornamentChance,c.crossBarTies,c.tieChance,
        c.leapRecovery,c.melodyTemperature)
    if (settings(old) != settings(new)) return emptyMap()
    fun parts(c: GenerationConfig) = c.tracks.orEmpty().associate { it.id to (it.melodyPart to it.density) }
    val before = parts(old)
    val after = parts(new)
    return states.filterKeys { before[it] == after[it] }
}
