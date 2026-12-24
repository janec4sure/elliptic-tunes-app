package elliptic

import kotlin.math.abs

/** Creates and evaluates candidates using the caller's pitch and harmony constraints. */
internal class MotifGenerator {
    fun create(c: GenerationConfig, previousPitch: Int?, previousInterval: Int, random: RandomBits, rhythm: LayerRhythm,
        length: Int, barTicks: Int, pitches: Map<Int,Int>, target: (Int) -> Double,
        chordAt: (Int) -> Set<Int>, choose: (Int,Int?,Int,Int?,Boolean) -> Int): List<PhraseTone> {
        val planner = RhythmPlanner()
        fun candidate(): List<PhraseTone> {
            var previous = previousPitch
            var interval = previousInterval
            val notes = mutableListOf<PhraseTone>()
            for (bar in 0 until length/barTicks) {
                for (step in planner.plan(c.meter,rhythm,random::next)) {
                    if (step.rest) continue
                    val offset = bar*barTicks+step.offset
                    val degree = choose(offset,previous,interval,null,false)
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
            val contour = notes.map { -abs(pitches.getValue(it.degree)-target(it.offset))/12.0 }.average()
            val movement = notes.zipWithNext().map { (a,b) ->
                val distance = abs(pitches.getValue(a.degree)-pitches.getValue(b.degree))
                if (distance <= 2) 0.4 else -distance/12.0
            }.average().takeIf { it.isFinite() } ?: 0.0
            val tonal = notes.count { pitches.getValue(it.degree)%12 in chordAt(it.offset) }.toDouble()/notes.size
            return contour+movement+tonal*c.chordWeight
        }
        return List(3) { candidate() }.maxByOrNull { score(it) } ?: emptyList()
    }
}
