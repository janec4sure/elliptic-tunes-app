package elliptic

/** Runtime history for any kind of pitched material. Each track owns its own cycle. */
data class ThemeCycle<T>(
    val current: List<T> = emptyList(), val history: List<List<T>> = emptyList(),
    val age: Int = 0, val generation: Long = 0
)

/** Select material only at phrase boundaries. History is bounded and contains no playback resources. */
internal object ThemeDevelopment {
    private const val HISTORY_LIMIT = 4

    fun <T> advance(cycle: ThemeCycle<T>, pace: Int, intensity: Double,
        compatible: (List<T>) -> Boolean, create: () -> List<T>,
        vary: (List<T>,List<T>) -> List<T> = { _, fresh -> fresh }): ThemeCycle<T> {
        val valid = cycle.current.isNotEmpty() && compatible(cycle.current)
        if (valid && (intensity <= 0.0 || cycle.age < pace.coerceAtLeast(1)))
            return cycle.copy(age = cycle.age+1)
        val history = (cycle.history + if (cycle.current.isNotEmpty()) listOf(cycle.current) else emptyList())
            .takeLast(HISTORY_LIMIT)
        val recall = if (cycle.current.isNotEmpty() && (!valid || cycle.generation % 3 == 2L))
            history.firstOrNull { it != cycle.current && compatible(it) } else null
        val next = recall ?: create().let { fresh ->
            if (valid && fresh.isNotEmpty()) vary(cycle.current,fresh) else fresh
        }
        if (next.isEmpty()) return cycle.copy(history = history)
        return ThemeCycle(next,history,1,cycle.generation + if (cycle.current.isNotEmpty()) 1 else 0)
    }

}

/** Pitched material in score time, before arrangement and articulation. */
data class ThemeEvent(val offset: Long, val duration: Int, val pitch: Int, val velocity: Double,
    val voice: Voice, val chordDegree: Int, val chordClasses: Set<Int>)

/** Reuse role material only where its original harmony still matches. */
internal fun developRoleTheme(c: GenerationConfig, bar: Long, chords: List<Pair<Long,Int>>,
    events: List<ScoreEvent>, prior: ThemeCycle<ThemeEvent>?, trackId: String, preserveOnsets: Boolean = false): Pair<List<ScoreEvent>,ThemeCycle<ThemeEvent>> {
    val start = bar*c.meter.ticks
    fun chordAt(offset: Long) = chords.lastOrNull { it.first <= start+offset }?.second ?: c.progression.first()
    fun chordClasses(degree: Int) = c.chord(degree,3).map { ((it%12)+12)%12 }.toSet()
    val fresh = events.map { e ->
        val degree = chordAt(e.start-start)
        ThemeEvent(e.start-start,e.duration,e.pitch,e.velocity,e.voice,degree,chordClasses(degree))
    }
    val cycle = prior ?: ThemeCycle()
    if (fresh.isEmpty()) return emptyList<ScoreEvent>() to cycle
    var hash = 2166136261u
    for (ch in trackId) hash = (hash xor ch.code.toUInt()) * 16777619u
    val next = ThemeDevelopment.advance(cycle,c.themePace+(hash % 3u).toInt(),c.themeIntensity,
        compatible = { notes -> notes.all { it.offset in 0 until (c.phraseBars.toLong()*c.meter.ticks) &&
            chordAt(it.offset) == it.chordDegree && chordClasses(it.chordDegree) == it.chordClasses } &&
            (!preserveOnsets || notes.map { it.offset } == fresh.map { it.offset }) }, create = { fresh })
    val rendered = next.current.mapIndexed { index, tone ->
        ScoreEvent(tone.voice,tone.pitch,tone.offset+start,
            if (preserveOnsets) events[index].duration else tone.duration,tone.velocity)
    }
    return rendered to next
}

/** Retain unaffected tracks through live edits. Changes to musical constraints invalidate their history. */
internal fun retainedRoleThemes(old: GenerationConfig, new: GenerationConfig,
    states: Map<String,ThemeCycle<ThemeEvent>>): Map<String,ThemeCycle<ThemeEvent>> {
    fun settings(c: GenerationConfig) = listOf(c.tonic,c.scale,c.meter,c.phraseBars,c.progression,
        c.chordBars,c.chordQuality,c.chordSize,c.fixedChord,c.randomHarmony,c.themeIntensity,c.themePace,c.bassPattern,c.texture,
        c.bassRhythm,c.harmonyRhythm,c.density)
    if (settings(old) != settings(new)) return emptyMap()
    fun tracks(c: GenerationConfig) = c.tracks.orEmpty().associate {
        it.id to listOf(it.role,it.density,it.bassPattern,it.texture,it.follows,it.transpose)
    }
    val before = tracks(old)
    val after = tracks(new)
    return states.filterKeys { before[it] == after[it] }
}
