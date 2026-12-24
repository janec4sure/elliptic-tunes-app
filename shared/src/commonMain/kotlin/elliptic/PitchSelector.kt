package elliptic

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/** Pitch constraints and weighted selection for one phrase. */
internal class PitchSelector(private val c: GenerationConfig,
    private val chords: List<Pair<Long,Int>>, private val start: Long) {
    val length = c.meter.ticks * c.phraseBars
    val size = c.scale.intervals.size
    private val allowedDegrees = if (c.pentatonicMelody && c.scale == Scale.NaturalMinor)
            listOf(0,2,3,4,6) else if (c.pentatonicMelody && c.scale == Scale.Major)
            listOf(0,1,2,4,5) else c.scale.intervals.indices.toList()
    private val degrees = (c.lowOctave..c.highOctave).flatMap { octave ->
            allowedDegrees.map { octave*size+it }
        }.filter { c.pitch(it,0) in 0..127 }
    val pitches = degrees.associateWith { c.pitch(it,0) }
    val low = pitches.values.minOrNull() ?: 0
    val high = pitches.values.maxOrNull() ?: 0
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

    val isEmpty get() = pitches.isEmpty()
    fun choose(random: RandomBits, offset: Int, previous: Int?, interval: Int, preferred: Int? = null, ending: Boolean = false,
        intervalPrior: ((Int)->Double)? = null): Int {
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
            val movement = if (previous == null) 0 else pitches.getValue(nearby[it])-previous
            exp((scores[it]-max)/c.melodyTemperature) * (intervalPrior?.invoke(movement) ?: 1.0)
        }]
    }
}
