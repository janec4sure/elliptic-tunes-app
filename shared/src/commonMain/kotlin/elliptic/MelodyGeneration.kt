package elliptic

import kotlinx.serialization.Serializable
import kotlin.math.abs

@Serializable
enum class MelodyAlgorithm(val label: String, val description: String) {
    MotifWeighted("Motif + weighted", "Builds a phrase motif and chooses the strongest fit from weighted candidates."),
    IntervalMarkov("Interval Markov", "Uses built-in interval transition priors with your harmony and range constraints."),
    ContourConditioned("Contour-led", "Follows the selected phrase contour while keeping notes inside the shared constraints."),
    RhythmMotif("Rhythm motif", "Repeats a generated rhythmic shape while pitch develops within the phrase.")
}

/** Shared contract: strategies create phrase material; planning and rendering remain common. */
internal interface MelodyGenerationStrategy {
    fun create(input: MelodyGenerationInput): List<PhraseTone>
}

internal data class MelodyGenerationInput(
    val config: GenerationConfig,
    val previousPitch: Int?,
    val previousInterval: Int,
    val random: RandomBits,
    val rhythm: LayerRhythm,
    val length: Int,
    val barTicks: Int,
    val selector: PitchSelector
)

internal object MelodyStrategies {
    fun forAlgorithm(algorithm: MelodyAlgorithm): MelodyGenerationStrategy = when (algorithm) {
        MelodyAlgorithm.MotifWeighted -> MotifWeightedStrategy
        MelodyAlgorithm.IntervalMarkov -> IntervalMarkovStrategy
        MelodyAlgorithm.ContourConditioned -> ContourConditionedStrategy
        MelodyAlgorithm.RhythmMotif -> RhythmMotifStrategy
    }
}

/** Existing three-candidate motif scorer, retained as the compatibility default. */
private object MotifWeightedStrategy : MelodyGenerationStrategy {
    override fun create(input: MelodyGenerationInput): List<PhraseTone> {
        val (c,previousPitch,previousInterval,random,rhythm,length,barTicks,selector) = input
        val pitches = selector.pitches
        fun candidate(): List<PhraseTone> {
            var previous = previousPitch
            var interval = previousInterval
            val notes = mutableListOf<PhraseTone>()
            for (bar in 0 until length/barTicks) {
                for (step in RhythmPlanner().plan(c.meter,rhythm,random::next)) {
                    if (step.rest) continue
                    val offset = bar*barTicks+step.offset
                    val degree = selector.choose(random,offset,previous,interval)
                    val pitch = pitches.getValue(degree)
                    notes += PhraseTone(offset,step.duration,degree,step.strength)
                    interval = if (previous == null) 0 else pitch-previous
                    previous = pitch
                }
            }
            return notes
        }
        fun score(notes: List<PhraseTone>): Double {
            if (notes.isEmpty()) return -100.0
            val contour = notes.map { -abs(pitches.getValue(it.degree)-selector.target(it.offset))/12.0 }.average()
            val movement = notes.zipWithNext().map { (a,b) ->
                val distance = abs(pitches.getValue(a.degree)-pitches.getValue(b.degree))
                if (distance <= 2) 0.4 else -distance/12.0
            }.average().takeIf { it.isFinite() } ?: 0.0
            val tonal = notes.count { pitches.getValue(it.degree)%12 in selector.chordAt(it.offset) }.toDouble()/notes.size
            return contour+movement+tonal*c.chordWeight
        }
        return List(3) { candidate() }.maxByOrNull { score(it) } ?: emptyList()
    }
}

/** App-authored interval priors are combined with, never substituted for, common note constraints. */
private object IntervalMarkovStrategy : MelodyGenerationStrategy {
    private val intervalPrior = mapOf(
        0 to 0.12, 1 to 0.30, 2 to 0.80, 3 to 0.42, 4 to 0.30, 5 to 0.20, 6 to 0.08,
        7 to 0.16, 8 to 0.06, 9 to 0.04, 10 to 0.025, 11 to 0.02, 12 to 0.01
    )

    override fun create(input: MelodyGenerationInput): List<PhraseTone> {
        val (c,initialPitch,initialInterval,random,rhythm,length,barTicks,selector) = input
        var previous = initialPitch
        var interval = initialInterval
        return (0 until length/barTicks).flatMap { bar ->
            RhythmPlanner().plan(c.meter,rhythm,random::next).mapNotNull { step ->
                if (step.rest) return@mapNotNull null
                val offset = bar*barTicks+step.offset
                val degree = selector.choose(random,offset,previous,interval) { movement ->
                    val magnitude = abs(movement).coerceAtMost(12)
                    val base = intervalPrior[magnitude] ?: 0.01
                    val reversal = interval != 0 && movement != 0 && (movement < 0) != (interval < 0)
                    base * if (reversal && abs(interval) >= 5) 1.45 else 1.0
                }
                val pitch = selector.pitches.getValue(degree)
                interval = previous?.let { pitch-it } ?: 0
                previous = pitch
                PhraseTone(offset,step.duration,degree,step.strength)
            }
        }
    }
}

/** Gives the configured contour a phrase-level target at each onset. */
private object ContourConditionedStrategy : MelodyGenerationStrategy {
    override fun create(input: MelodyGenerationInput): List<PhraseTone> {
        val (c,initialPitch,initialInterval,random,rhythm,length,barTicks,selector) = input
        var previous = initialPitch
        var interval = initialInterval
        return (0 until length/barTicks).flatMap { bar ->
            RhythmPlanner().plan(c.meter,rhythm,random::next).mapNotNull { step ->
                if (step.rest) return@mapNotNull null
                val offset = bar*barTicks+step.offset
                val preferred = selector.pitches.minByOrNull { (_,pitch) -> abs(pitch-selector.target(offset)) }?.key
                val degree = selector.choose(random,offset,previous,interval,preferred)
                val pitch = selector.pitches.getValue(degree)
                interval = previous?.let { pitch-it } ?: 0
                previous = pitch
                PhraseTone(offset,step.duration,degree,step.strength)
            }
        }
    }
}

/** Generates one bar of rhythm and repeats it across the motif length. */
private object RhythmMotifStrategy : MelodyGenerationStrategy {
    override fun create(input: MelodyGenerationInput): List<PhraseTone> {
        val (c,initialPitch,initialInterval,random,rhythm,length,barTicks,selector) = input
        val motif = RhythmPlanner().plan(c.meter,rhythm,random::next)
        var previous = initialPitch
        var interval = initialInterval
        return (0 until length/barTicks).flatMap { bar ->
            motif.mapNotNull { step ->
                if (step.rest) return@mapNotNull null
                val offset = bar*barTicks+step.offset
                val degree = selector.choose(random,offset,previous,interval)
                val pitch = selector.pitches.getValue(degree)
                interval = previous?.let { pitch-it } ?: 0
                previous = pitch
                PhraseTone(offset,step.duration,degree,step.strength)
            }
        }
    }
}
