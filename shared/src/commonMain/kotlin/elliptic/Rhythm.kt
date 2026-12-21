package elliptic

import kotlinx.serialization.Serializable
import kotlin.math.exp

val rhythmValues = listOf(240,320,480,640,720,960,1440,1920,2880,3840)

fun cleanDurations(values: List<WeightedDuration>) =
    values.filter { it.ticks in rhythmValues && it.weight.isFinite() && it.weight > 0 }
        .ifEmpty { listOf(WeightedDuration(960)) }

@Serializable data class LayerRhythm(
    val durations: List<WeightedDuration> = listOf(WeightedDuration(480),WeightedDuration(960,2.0),WeightedDuration(1920)),
    val restDurations: List<WeightedDuration> = listOf(WeightedDuration(480),WeightedDuration(960)),
    val restChance: Double = 0.25, val density: Double = 0.5, val accent: Double = 0.6,
    val syncopation: Double = 0.0
) {
    fun validated() = copy(durations = cleanDurations(durations), restDurations = cleanDurations(restDurations),
        restChance = restChance.coerceIn(0.0,1.0), density = density.coerceIn(0.0,1.0), accent = accent.coerceIn(0.0,1.0),
        syncopation = syncopation.coerceIn(0.0,1.0))
}

data class RhythmStep(val offset: Int, val duration: Int, val rest: Boolean, val strength: Double)

/** Plans complete bars, minimizing the number of unselected values needed to close a bar. */
class RhythmPlanner {
    fun plan(meter: Meter, rhythm: LayerRhythm, random: () -> Double): List<RhythmStep> {
        val r = rhythm.validated()
        val length = meter.ticks
        val quantum = 80
        require(length > 0 && length % quantum == 0)
        val groups = meter.groups.runningFold(0) { a,b -> a+b }.dropLast(1).map { it*meter.unit }.toSet()
        data class Option(val ticks: Int, val rest: Boolean, val weight: Double, val fallback: Boolean)
        val options = mutableListOf<Option>()
        fun add(values: List<WeightedDuration>, rest: Boolean, chance: Double) {
            if (chance <= 0) return
            val sum = values.sumOf { it.weight }
            values.forEach {
                val densityBias = exp((r.density-0.5)*3.0 * (1.0-it.ticks/1920.0) * if (rest) 0.5 else 1.0)
                options += Option(it.ticks,rest,chance*it.weight/sum*densityBias,false)
            }
        }
        add(r.durations,false,1-r.restChance)
        add(r.restDurations,true,r.restChance)
        val selected = options.map { it.ticks }.toSet()
        // Short values are available only when the selected values cannot close the bar.
        for (ticks in (rhythmValues + listOf(80,160)).distinct()) {
            if (ticks in selected) continue
            if (r.restChance < 1) options += Option(ticks,false,0.01*(1-r.restChance),true)
            if (r.restChance > 0) options += Option(ticks,true,0.01*r.restChance,true)
        }
        val units = length/quantum
        val cost = IntArray(units+1) { Int.MAX_VALUE/4 }
        fun penalty(o: Option) = if (o.fallback) 1000+(3840-o.ticks.coerceAtMost(3840))/quantum else 0
        cost[0] = 0
        for (remaining in 1..units) {
            for (o in options) {
                val n = o.ticks/quantum
                if (n <= remaining) cost[remaining] = minOf(cost[remaining],cost[remaining-n]+penalty(o))
            }
        }
        val result = mutableListOf<RhythmStep>()
        var at = 0
        while (at < length) {
            val remaining = (length-at)/quantum
            val strength = when {
                at == 0 -> 1.0
                at in groups -> 0.85
                at % meter.unit == 0 -> 0.65
                else -> 0.4
            }
            val choices = options.filter {
                val n = it.ticks/quantum
                n <= remaining && cost[remaining-n]+penalty(it) == cost[remaining]
            }
            val weights = choices.map {
                val offbeat = at % meter.unit != 0
                it.weight * if (it.rest) 1.0 else
                    (1.0+r.accent*strength*(it.ticks/QUARTER.toDouble()).coerceAtMost(2.0)) *
                        (if (offbeat || (at+it.ticks > (at/meter.unit+1)*meter.unit && it.ticks % meter.unit != 0))
                            1.0+2*r.syncopation else 1.0)
            }
            var draw = random()*weights.sum()
            var chosen = choices.last()
            for (i in choices.indices) {
                draw -= weights[i]
                if (draw < 0) { chosen = choices[i]; break }
            }
            result += RhythmStep(at,chosen.ticks,chosen.rest,1.0-r.accent*(1.0-strength))
            at += chosen.ticks
        }
        return result
    }
}
