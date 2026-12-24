package elliptic

/** Coordinates phrase planning and realization. */
internal class MelodyComposer {
    fun generate(c: GenerationConfig, state: MelodyMemory, part: MelodyPart,
        chords: List<Pair<Long,Int>>, start: Long, occupied: List<ScoreEvent> = emptyList()
    ): Pair<List<ScoreEvent>,MelodyMemory> {
        val random = RandomBits(state.random)
        val selector = PitchSelector(c,chords,start)
        if (selector.isEmpty) return emptyList<ScoreEvent>() to state.copy(phrase = state.phrase+1)
        val plan = PhrasePlanner().plan(c,state,part,selector,random)
        return MelodyRenderer().render(c,state,plan,selector,random,start,occupied)
    }
}

internal data class MelodyPhrasePlan(val part: MelodyPart, val theme: ThemeCycle<PhraseTone>, val phase: Int)

internal class PhrasePlanner {
    fun plan(c: GenerationConfig, state: MelodyMemory, part: MelodyPart, selector: PitchSelector, random: RandomBits): MelodyPhrasePlan {
        val barTicks = c.meter.ticks
        val motifLength = barTicks * c.motifBars.coerceAtMost(c.phraseBars)
        val durations = if (part == MelodyPart.Flow) c.durations.map {
            it.copy(weight = it.weight * (0.75+it.ticks/QUARTER.toDouble()))
        } else c.durations
        val rhythm = LayerRhythm(durations,c.restDurations,c.restChance,c.density,c.metricAccent,c.syncopation)
        val phase = state.themeAge % 4
        val generator = MotifGenerator()
        val theme = ThemeDevelopment.advance(state.theme,c.themePace+state.paceOffset,c.themeIntensity,
            compatible = { notes -> notes.all { it.offset < motifLength && it.degree in selector.pitches } },
            create = {
                generator.create(c,state.previousPitch,state.previousInterval,random,rhythm,motifLength,barTicks,selector)
            },
            vary = { old, fresh ->
                if (state.generation % 3 != 2L && c.themeIntensity < 0.8) {
                    val split = motifLength*2/3
                    (old.filter { it.offset < split } + fresh.filter { it.offset >= split }).sortedBy { it.offset }
                } else fresh
            })
        return MelodyPhrasePlan(part,theme,phase)
    }
    fun cell(c: GenerationConfig, plan: MelodyPhrasePlan, selector: PitchSelector, random: RandomBits,
        repeat: Int, repeats: Int, motifLength: Int, length: Int): MelodyPhraseCell {
        val (part,theme,phase) = plan
        val motif = theme.current
        val transform = (phase == 2 && c.themeIntensity >= 0.25) ||
            (repeat > 0 && random.next() < c.themeIntensity*0.5)
        val realized = MelodyMotifTransform.apply(motif,transform,phase,c.themeIntensity,selector.size,selector.pitches.keys)
        val fragment = part == MelodyPart.Answer || (phase == 3 && c.themeIntensity > 0.85)
        val finalOffset = (0 until repeats).flatMap { cell ->
            realized.filter { !fragment || it.offset >= motifLength/2 }
                .map { cell*motifLength+it.offset }.filter { it < length }
        }.maxOrNull()
        return MelodyPhraseCell(realized,fragment,finalOffset)
    }

}


internal data class MelodyPhraseCell(val tones: List<PhraseTone>, val fragment: Boolean, val finalOffset: Int?)
