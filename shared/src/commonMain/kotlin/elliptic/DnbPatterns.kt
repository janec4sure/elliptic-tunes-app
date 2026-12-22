package elliptic

internal val dnbBassPatterns = setOf(BassPattern.Dancefloor,BassPattern.Neuro,BassPattern.DanceDnB,BassPattern.Dancehall,BassPattern.NeuroAnswer)

/** Eighth-note positions and lengths within a four-beat bar. */
internal data class DnbBassNote(val eighths: Int,val length: Double,val pitch: Int = 0,val level: Double = 0.8)
internal fun dnbBassNotes(pattern: BassPattern,bar: Long): List<DnbBassNote> {
    fun n(at: Int,len: Double,pitch: Int = 0,level: Double = 0.8) = DnbBassNote(at,len,pitch,level)
    return when(pattern) {
        BassPattern.Dancefloor -> if (bar%2 == 0L)
            listOf(n(0,1.4),n(2,0.7),n(3,1.4,12,0.68),n(5,1.5),n(7,0.6,7,0.62))
            else listOf(n(0,1.8),n(3,0.8),n(4,1.5,12),n(6,1.5))
        BassPattern.Neuro -> if (bar%2 == 0L)
            listOf(n(0,0.8),n(1,0.65,12,0.62),n(3,1.3),n(5,0.65,7,0.68),n(6,1.2))
            else listOf(n(0,1.4),n(2,0.6,12),n(4,0.8),n(5,0.6,7),n(7,0.7))
        BassPattern.NeuroAnswer -> if (bar%2 == 0L)
            listOf(n(2,0.55,12,0.65),n(4,0.55,7,0.65),n(7,0.55,12,0.58))
            else listOf(n(1,0.45,12,0.58),n(3,0.55,7,0.65),n(6,0.55,12,0.62))
        BassPattern.DanceDnB -> if (bar%2 == 0L)
            listOf(n(0,1.5),n(2,1.3,12,0.7),n(4,1.4),n(6,1.6,7,0.68))
            else listOf(n(0,1.5),n(2,1.5),n(5,1.3,12,0.7),n(7,0.7))
        BassPattern.Dancehall -> if (bar%2 == 0L)
            listOf(n(0,1.7),n(3,0.8),n(6,1.6,0,0.72))
            else listOf(n(0,1.7),n(4,1.5),n(7,0.6,12,0.6))
        else -> emptyList()
    }
}
internal data class DnbDrumHit(val kind: Drum,val sixteenths: Int,val length: Int,val level: Double)
internal fun dnbDrumHits(groove: DrumGroove,bar: Long,variation: Double): List<DnbDrumHit> = buildList {
    fun hit(kind: Drum,at: Int,len: Int,level: Double) { add(DnbDrumHit(kind,at,len,level)) }
    val odd = bar%2 != 0L
    val kicks = when(groove) {
        DrumGroove.Dancefloor -> if (odd) listOf(0,6,10) else listOf(0,10)
        DrumGroove.Neuro -> if (odd) listOf(0,3,10,14) else listOf(0,6,10)
        DrumGroove.DanceDnB -> if (odd) listOf(0,7,10) else listOf(0,8,11)
        DrumGroove.Dancehall -> if (odd) listOf(0,6,12) else listOf(0,10)
        else -> emptyList()
    }
    kicks.forEach { hit(Drum.Kick,it,2,0.96) }
    hit(Drum.Snare,4,2,0.96)
    hit(Drum.Snare,12,2,0.98)
    val stride = if (groove == DrumGroove.Neuro) 1 else 2
    for (i in 0 until 16 step stride) {
        val level = if (i%4 == 0) 0.38 else if (i%2 == 0) 0.25 else 0.13
        hit(if (i == 14 && bar%4 == 2L) Drum.OpenHat else Drum.ClosedHat,i,1,level)
    }
    if (variation > 0 && odd) hit(Drum.Snare,7,1,0.13+0.12*variation)
    if (variation > 0 && bar%4 == 2L && groove in setOf(DrumGroove.Dancehall,DrumGroove.DanceDnB)) {
        hit(Drum.Rim,3,1,0.35); hit(Drum.Rim,11,1,0.28)
    }
    if (variation > 0 && bar%8 == 7L) {
        hit(Drum.Snare,14,1,0.27); hit(Drum.Snare,15,1,0.34)
    }
}
