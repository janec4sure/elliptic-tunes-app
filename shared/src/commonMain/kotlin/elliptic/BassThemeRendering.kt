package elliptic

/** Develop a bass pattern without changing its genre, root movement or groove clock.
 * Each track gets a stable sequence of variations. The first note of each bar stays intact.
 */
internal fun renderBassArticulation(c: GenerationConfig, bar: Long, id: String, events: List<ScoreEvent>): List<ScoreEvent> {
    if (c.themeIntensity <= 0.0) return events
    var trackHash = 2166136261u
    for (ch in id) trackHash = (trackHash xor ch.code.toUInt()) * 16777619u
    val phrase = bar / c.phraseBars
    val pace = c.themePace + (trackHash % 3u).toInt()
    val generation = phrase / pace
    val progress = (phrase % pace + 1).toDouble() / pace
    fun hash(slot: Long, salt: UInt): Double {
        var x = c.seed.toUInt() xor trackHash xor (generation.toUInt()*2654435761u) xor
            (slot.toUInt()*2246822519u) xor salt
        x = (x xor (x shr 16))*0x7feb352du
        return (x xor (x shr 15)).toDouble()/4294967296.0
    }
    val barTicks = c.meter.ticks
    return events.flatMap { note ->
        if (note.voice != Voice.Bass || note.drum != null || note.start % barTicks == 0L ||
            note.duration < QUARTER/2 || hash(note.start % (c.phraseBars.toLong()*barTicks), 17u) >= c.themeIntensity*progress*0.55)
            listOf(note)
        else {
            // Preserve onsets so bass and drums keep their groove. Change the space
            // between notes and occasionally lift an upper bass note by an octave.
            val upper = id != "sub" && !c.dnbPhrasePlanner &&
                hash(note.start % (c.phraseBars.toLong()*barTicks),31u) < 0.18 &&
                note.pitch+12 <= 127
            val barIndex = note.start / barTicks
            val chordIndex = if (c.fixedChord) 0 else ((barIndex / c.chordBars) % c.progression.size).toInt()
            val chord = c.chord(c.progression[chordIndex],3)
            val fifthClass = chord.getOrNull(2)?.let { ((it % 12)+12)%12 }
            val passing = if (id == "sub" && barIndex % c.phraseBars == (c.phraseBars-1).toLong() &&
                fifthClass != null && hash(note.start,61u) < c.themeIntensity*0.3)
                (maxOf(24,note.pitch-7)..minOf(55,note.pitch+7)).filter { it%12 == fifthClass }
                    .minByOrNull { kotlin.math.abs(it-note.pitch) } ?: note.pitch else note.pitch
            listOf(note.copy(duration = (note.duration*(0.72+0.20*hash(note.start,43u))).toInt().coerceAtLeast(1),
                pitch = if (upper) note.pitch+12 else passing, velocity = note.velocity*0.94))
        }
    }
}
