package elliptic

import kotlin.math.abs

/** Realizes a planned phrase as timed score events. */
internal class MelodyRenderer {
    fun render(c: GenerationConfig, state: MelodyMemory, plan: MelodyPhrasePlan, selector: PitchSelector,
        random: RandomBits, start: Long, occupied: List<ScoreEvent>): Pair<List<ScoreEvent>,MelodyMemory> {
        val barTicks = c.meter.ticks
        val length = barTicks*c.phraseBars
        val motifLength = barTicks*c.motifBars.coerceAtMost(c.phraseBars)
        val part = plan.part
        val theme = plan.theme
        var previous = state.previousPitch
        var interval = state.previousInterval
        val result = mutableListOf<ScoreEvent>()
        var logicalEnd: Long? = null
        val repeats = (length+motifLength-1)/motifLength
        for (repeat in 0 until repeats) {
            val shift = repeat*motifLength
            val (realized,fragment,finalOffset) = PhrasePlanner().cell(
                c,plan,selector,random,repeat,repeats,motifLength,length)
            for (tone in realized) {
                val offset = shift+tone.offset
                if (offset >= length || (fragment && tone.offset < motifLength/2)) continue
                val resolve = offset == finalOffset && c.resolution > 0 && repeat == repeats-1
                val at = start+offset
                val swing = if ((offset%barTicks)%QUARTER == QUARTER/2) (c.swing*QUARTER/2).toInt() else 0
                val tie = c.crossBarTies && offset%barTicks == 0 && logicalEnd == at+swing &&
                    previous in selector.pitches.values && random.next() < c.tieChance
                val degree = selector.choose(random,offset,previous,interval,tone.degree,resolve)
                var pitch = if (tie) previous!! else selector.pitches.getValue(degree)
                if (c.chromatic && previous != null && offset%c.meter.unit != 0 && random.next() < 0.08) {
                    val passing = previous + if (pitch >= previous) 1 else -1
                    if (passing in selector.low..selector.high && abs(passing-pitch) <= 2 && abs(passing-previous) <= c.maxLeap)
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
                    val neighbor = selector.pitches.values.filter { it < pitch }.maxOrNull()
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
        return result to MelodyMemory(random.state,theme,previous,interval,state.phrase+1,state.paceOffset)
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
    fun settings(c: GenerationConfig) = listOf(c.tonic,c.scale,c.meter,c.phraseBars,c.motifBars,
        c.progression,c.chordBars,c.chordQuality,c.chordSize,c.fixedChord,c.randomHarmony,c.harmonicTension,
        c.durations,c.restDurations,c.density,c.restChance,c.metricAccent,c.syncopation,c.swing,c.gate,
        c.contour,c.lowOctave,c.highOctave,c.maxLeap,c.stepWeight,c.chordWeight,
        c.resolution,c.chromatic,c.pentatonicMelody,c.ornamentChance,c.crossBarTies,c.tieChance,c.melodyAlgorithm,
        c.leapRecovery,c.melodyTemperature,c.themeIntensity,c.themePace)
    if (settings(old) != settings(new)) return emptyMap()
    fun parts(c: GenerationConfig) = c.tracks.orEmpty().associate { it.id to (listOf(it.role,it.melodyPart,it.density,it.follows,it.transpose)) }
    val before = parts(old)
    val after = parts(new)
    return states.filterKeys { before[it] == after[it] }
}
