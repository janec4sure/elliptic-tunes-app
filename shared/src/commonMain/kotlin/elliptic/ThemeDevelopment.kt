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
    /** Transform a motif in scale degrees, keeping it inside the caller's range. */
    fun transformMelody(motif: List<PhraseTone>, transform: Boolean, phase: Int,
        intensity: Double, scaleSize: Int, allowed: Set<Int>): List<PhraseTone> {
        val pivot = motif.firstOrNull()?.degree ?: 0
        val desired = motif.map { tone ->
            val degree = if (!transform) tone.degree else if (intensity > 0.7 && phase == 3)
                2*pivot-tone.degree else tone.degree + if (phase == 2) 1 else -1
            tone.copy(degree = degree)
        }
        val shift = listOf(0,-scaleSize,scaleSize).firstOrNull { amount ->
            desired.all { it.degree+amount in allowed }
        } ?: return motif
        return desired.map { it.copy(degree = it.degree+shift) }
    }

}

/** A role event stored relative to the phrase start and the chord that supplied its pitches. */
data class ThemeEvent(val event: ScoreEvent, val chordDegree: Int)

/** Reuse role material only where its original harmony still matches. */
internal fun developRoleTheme(c: GenerationConfig, bar: Long, chords: List<Pair<Long,Int>>,
    events: List<ScoreEvent>, prior: ThemeCycle<ThemeEvent>?, trackId: String, preserveOnsets: Boolean = false): Pair<List<ScoreEvent>,ThemeCycle<ThemeEvent>> {
    val start = bar*c.meter.ticks
    fun chordAt(offset: Long) = chords.lastOrNull { it.first <= start+offset }?.second ?: c.progression.first()
    val fresh = events.map { e -> ThemeEvent(e.copy(start = e.start-start),chordAt(e.start-start)) }
    val cycle = prior ?: ThemeCycle()
    if (fresh.isEmpty()) return emptyList<ScoreEvent>() to cycle
    var hash = 2166136261u
    for (ch in trackId) hash = (hash xor ch.code.toUInt()) * 16777619u
    val next = ThemeDevelopment.advance(cycle,c.themePace+(hash % 3u).toInt(),c.themeIntensity,
        compatible = { notes -> notes.all { it.event.start in 0 until (c.phraseBars.toLong()*c.meter.ticks) &&
            chordAt(it.event.start) == it.chordDegree } &&
            (!preserveOnsets || notes.map { it.event.start } == fresh.map { it.event.start }) }, create = { fresh })
    val rendered = next.current.mapIndexed { index, tone ->
        tone.event.copy(start = tone.event.start+start,
            duration = if (preserveOnsets) events[index].duration else tone.event.duration)
    }
    return rendered to next
}

/** Retain unaffected tracks through live edits. Changes to musical constraints invalidate their history. */
internal fun retainedRoleThemes(old: GenerationConfig, new: GenerationConfig,
    states: Map<String,ThemeCycle<ThemeEvent>>): Map<String,ThemeCycle<ThemeEvent>> {
    fun settings(c: GenerationConfig) = listOf(c.tonic,c.scale,c.meter,c.phraseBars,c.progression,
        c.chordBars,c.chordQuality,c.chordSize,c.themeIntensity,c.themePace,c.bassPattern,c.texture,
        c.bassRhythm,c.harmonyRhythm,c.density)
    if (settings(old) != settings(new)) return emptyMap()
    fun tracks(c: GenerationConfig) = c.tracks.orEmpty().associate {
        it.id to listOf(it.role,it.density,it.bassPattern,it.texture,it.follows,it.transpose)
    }
    val before = tracks(old)
    val after = tracks(new)
    return states.filterKeys { before[it] == after[it] }
}
