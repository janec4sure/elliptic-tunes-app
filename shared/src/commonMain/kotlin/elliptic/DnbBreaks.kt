package elliptic

import kotlinx.serialization.Serializable
import kotlin.math.pow
import kotlin.math.roundToInt

@Serializable enum class BreakSource(val label: String, val sampleId: String, val bpm: Double) {
    Original("Original 174", "break-original",174.0),
    EatMe("EatMe acoustic 108", "break-eatme",108.0)
}

@Serializable data class BreakSettings(
    val enabled: Boolean = false, val allowEvolution: Boolean = false,
    val source: BreakSource = BreakSource.Original, val intensity: Double = 0.55,
    val variation: Double = 0.5, val pitch: Double = 0.0, val fadeMs: Double = 4.0,
    val sliceLength: Double = 0.95
) {
    fun validated(): BreakSettings {
        fun bounded(x: Double, lo: Double, hi: Double, fallback: Double) =
            x.takeIf { it.isFinite() }?.coerceIn(lo,hi) ?: fallback
        return copy(intensity = bounded(intensity,0.0,1.0,0.55),variation = bounded(variation,0.0,1.0,0.5),
            pitch = bounded(pitch,-5.0,5.0,0.0),fadeMs = bounded(fadeMs,1.0,30.0,4.0),
            sliceLength = bounded(sliceLength,0.2,1.0,0.95))
    }
}

/** Source positions are in source frames, independent of the output sample rate. */
data class BreakSlice(val sampleId: String, val start: Int, val end: Int,
    val rate: Double, val fadeMs: Double, val targetBpm: Double)

internal const val BREAK_TRACK = "dnb-break"
internal fun breakTrack() = MusicTrack(BREAK_TRACK,"Break slices",TrackRole.Drums,
    Instrument(Wave.Sine,gain = 0.48),evolution = TrackEvolution.Fixed)
internal fun GenerationConfig.withBreakTrack(): GenerationConfig {
    val list = resolvedTracks()
    return if (list.any { it.id == BREAK_TRACK } || list.size >= MAX_TRACKS) this
        else copy(tracks = list + breakTrack())
}

// Markers are measured in seconds at the source rate. Each slice ends at the next transient.
private val originalTimes = listOf(0,2,4,6,7,8,10,12,14,15,16,18,20,22,23,24,26,28,30,31,32)
    .map { it*60.0/174/4 }
private val recordedTimes = listOf(0.0,0.47,0.99,1.13,1.67,1.955,2.235,2.70,3.215,
    3.62,4.085,4.365,4.46,4.925,5.445,5.74,5.84,6.01,6.30,6.65,7.10,7.65,8.15,8.60,8.88888)

internal fun breakEvents(c: GenerationConfig, bar: Long): List<ScoreEvent> {
    val d = c.breakSettings.validated()
    if (!d.enabled || d.intensity <= 0 || c.meter.numerator != 4 || c.meter.denominator != 4) return emptyList()
    val times = (if (d.source == BreakSource.Original) originalTimes else recordedTimes).sorted().distinct()
    val sampleRate = 22050
    val pitchRate = (c.bpm/d.source.bpm)*2.0.pow(d.pitch/12.0)
    val rate = pitchRate.coerceIn(0.5,2.0)
    val steps = mutableListOf(0,4,6,8,12,14)
    fun hash(n: Int): Int {
        var x = c.seed xor (bar.toInt()*1103515245) xor (n*12345)
        x = x xor (x ushr 16); x *= 0x45d9f3b; return x xor (x ushr 16)
    }
    if (d.variation > 0.25) steps += if (hash(1) and 1 == 0) 7 else 11
    if (d.variation > 0.65 && bar%4 == 3L) steps += listOf(13,15)
    val start = bar*QUARTER*4
    return steps.distinct().sorted().map { step ->
        // Alternate related source transients while retaining the main backbeat.
        val bars = if (d.source == BreakSource.Original) 2 else 4
        val alternate = step !in listOf(0,4,12) &&
            (hash(step).toUInt().toDouble()/UInt.MAX_VALUE.toDouble()) < d.variation*0.45
        val sourceBar = ((bar + if (alternate) 1 else 0) % bars).toInt()
        val targetTime = (sourceBar*16+step)*60.0/d.source.bpm/4
        val marker = (0 until times.lastIndex).minBy { kotlin.math.abs(times[it]-targetTime) }
        val sourceStart = (times[marker]*sampleRate).roundToInt()
        val sourceEnd = (times[marker+1]*sampleRate).roundToInt().coerceAtLeast(sourceStart+2)
        val next = steps.filter { it > step }.minOrNull() ?: 16
        val duration = ((next-step)*QUARTER/4*d.sliceLength).roundToInt().coerceAtLeast(1)
        ScoreEvent(Voice.Harmony,60,start+step*QUARTER/4,duration,
            (d.intensity*(if (step == 4 || step == 12) 1.0 else 0.72)).coerceIn(0.0,1.0),
            trackId = BREAK_TRACK,breakSlice = BreakSlice(d.source.sampleId,sourceStart,sourceEnd,rate,d.fadeMs,c.bpm.toDouble()))
    }
}
