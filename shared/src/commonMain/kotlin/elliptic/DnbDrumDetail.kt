package elliptic

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

@Serializable data class DnbDrumDetail(
    val enabled: Boolean = false, val intensity: Double = 0.6, val fills: Double = 0.5,
    val swing: Double = 0.08, val timing: Double = 0.35, val ghosts: Double = 0.55
) {
    fun validated(): DnbDrumDetail {
        fun unit(x: Double, fallback: Double) = x.takeIf { it.isFinite() }?.coerceIn(0.0,1.0) ?: fallback
        return copy(intensity = unit(intensity,0.6),fills = unit(fills,0.5),
            swing = unit(swing,0.08).coerceAtMost(0.45),timing = unit(timing,0.35),ghosts = unit(ghosts,0.55))
    }
}

internal fun dnbDrumDefaults(groove: DrumGroove) = when (groove) {
    DrumGroove.Neuro -> DnbDrumDetail(enabled = true,intensity = 0.72,fills = 0.55,ghosts = 0.65)
    DrumGroove.Dancehall -> DnbDrumDetail(swing = 0.16,timing = 0.5,ghosts = 0.4)
    DrumGroove.DrumAndBass -> DnbDrumDetail(intensity = 0.55,fills = 0.4,swing = 0.12)
    else -> DnbDrumDetail()
}

/** Refine a planned bar without moving the kick or the two main backbeats. */
internal fun detailedDnbDrums(hits: List<DnbDrumHit>, seed: Int, bar: Long, sectionBar: Long,
    detail: DnbDrumDetail, transition: Boolean = false): List<DnbDrumHit> {
    val d = detail.validated()
    if (!d.enabled) return hits
    fun random(salt: Int): Double {
        var x = seed.toUInt() xor (bar.toUInt()*2654435761u) xor (salt.toUInt()*2246822519u)
        x = (x xor (x shr 16))*0x7feb352du
        x = (x xor (x shr 15))*0x846ca68bu
        return (x xor (x shr 16)).toDouble()/UInt.MAX_VALUE.toDouble()
    }
    val barTicks = QUARTER*4
    fun anchor(h: DnbDrumHit) = h.kind == Drum.Kick ||
        (h.kind == Drum.Snare && h.sixteenths in listOf(4,12))
    // Replace the old incidental fills and ghosts with phrase-aware choices.
    val base = hits.filter { anchor(it) || it.kind != Drum.Snare }
        .filter { it.kind !in setOf(Drum.Hat,Drum.ClosedHat,Drum.OpenHat) || it.sixteenths < 16 }
        .toMutableList()
    if (d.ghosts > 0 && d.intensity > 0) {
        for (step in listOf(3,7,10,15)) {
            if (random(100+step) < d.ghosts*d.intensity*0.48 &&
                base.none { it.kind == Drum.Snare && kotlin.math.abs(it.sixteenths-step) <= 1 })
                base += DnbDrumHit(Drum.Snare,step,1,0.10+0.13*random(130+step))
        }
    }
    val end = transition || ((sectionBar%4+4)%4 == 3L)
    val major = transition || ((sectionBar%16+16)%16 == 15L)
    if (end && d.fills > 0 && (major || random(201) < d.fills*0.55)) {
        val steps = if (major) listOf(13,14,15) else if (random(202) < 0.5) listOf(14,15) else listOf(15)
        for (step in steps) if (base.none { it.kind == Drum.Snare && it.sixteenths == step })
            base += DnbDrumHit(Drum.Snare,step,1,0.22+0.12*(step-13))
    }
    return base.map { h ->
        if (anchor(h)) h else {
            val salt = h.sixteenths*13+h.kind.ordinal*71
            val velocity = (h.level*(1.0+(random(300+salt)*2-1)*0.23*d.intensity)).coerceIn(0.0,1.0)
            val swing = if (h.sixteenths%2 == 1) QUARTER/4*d.swing*0.45 else 0.0
            val jitter = (random(400+salt)*2-1)*QUARTER*0.025*d.timing
            val tick = (h.sixteenths*QUARTER/4+swing+jitter).roundToInt().coerceIn(0,barTicks-1)
            h.copy(level = velocity,tickOffset = tick-h.sixteenths*QUARTER/4)
        }
    }
}
