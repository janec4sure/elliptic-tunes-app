package elliptic

internal val dnbBassPatterns = setOf(BassPattern.Dancefloor,BassPattern.Neuro,BassPattern.DanceDnB,BassPattern.Dancehall,BassPattern.NeuroAnswer,BassPattern.NeuroMid)

/** Eighth-note positions and lengths within a four-beat bar. */
internal data class DnbBassNote(val eighths: Int,val length: Double,val pitch: Int = 0,val level: Double = 0.8)
internal fun dnbBassNotes(pattern: BassPattern,bar: Long): List<DnbBassNote> {
    fun n(at: Int,len: Double,pitch: Int = 0,level: Double = 0.8) = DnbBassNote(at,len,pitch,level)
    return when(pattern) {
        BassPattern.Dancefloor -> if (bar%2 == 0L)
            listOf(n(0,1.4),n(2,0.7),n(3,1.4,12,0.68),n(5,1.5),n(7,0.6,7,0.62))
            else listOf(n(0,1.8),n(3,0.8),n(4,1.5,12),n(6,1.5))
        BassPattern.Neuro, BassPattern.NeuroMid -> if (bar%2 == 0L)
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
internal data class DnbDrumHit(val kind: Drum,val sixteenths: Int,val length: Int,val level: Double,
    val tickOffset: Int = 0)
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

/** Shared sixteenth note positions for the drum and bass tracks in one bar.
 * The plan depends only on the seed and absolute bar, so track order and mutes
 * cannot change the groove.
 */
internal data class DnbPhraseNote(val step: Int, val length: Int, val pitch: Int, val level: Double)
internal data class DnbPhraseBar(
    val kicks: List<Int>, val sub: List<DnbPhraseNote>, val mid: List<DnbPhraseNote>,
    val answer: List<DnbPhraseNote>, val fill: Boolean, val openHat: Boolean
)

internal object DnbPhrasePlanner {
    private fun choice(seed: Int, position: Long, salt: UInt): UInt {
        var x = seed.toUInt() xor (position.toUInt()*2654435761u) xor salt
        x = (x xor (x shr 16))*0x7feb352du
        x = (x xor (x shr 15))*0x846ca68bu
        return x xor (x shr 16)
    }

    fun bar(seed: Int, bar: Long, variation: Double, sectionBar: Long = bar): DnbPhraseBar {
        val position = ((sectionBar%16+16)%16).toInt()
        val quarter = position/4
        val odd = position%2 != 0
        val variant = (choice(seed,bar/4,17u)%3u).toInt()
        val kicks = when (quarter) {
            0 -> if (odd) listOf(0,6,10) else listOf(0,10)
            1 -> if (odd) listOf(0,3,10) else listOf(0,6,10)
            2 -> if (variant == 0) listOf(0,7,10,14) else if (odd) listOf(0,3,10,14) else listOf(0,6,10)
            else -> if (odd) listOf(0,10) else listOf(0,6,10)
        }
        val sub = kicks.mapIndexed { i, step ->
            val next = kicks.getOrElse(i+1) { 16 }
            DnbPhraseNote(step,minOf(if (i == 0) 3 else 2,next-step),0,if (i == 0) 0.88 else 0.74)
        }
        // Responses occupy the spaces after the sub releases. The second
        // response is reserved for a separate answer track when present.
        val gaps = (0 until 16).filter { step ->
            step !in 4..5 && step !in 12..13 &&
                sub.none { step in it.step until it.step+it.length }
        }
        fun notes(candidates: List<Int>, level: Double): List<DnbPhraseNote> =
            candidates.mapIndexed { i, step ->
                DnbPhraseNote(step,1,if (i%2 == 1 && quarter == 2) 7 else 0,level)
            }
        val preferred = when (quarter) {
            0,3 -> if (odd) listOf(7,15) else listOf(3,8,14)
            1 -> if (odd) listOf(2,8,15) else listOf(3,9,14)
            else -> if (odd) listOf(2,8,15) else listOf(3,8,11,15)
        }
        val selected = preferred.filter { it in gaps }
        val midSteps = if (selected.any { it < 14 }) selected else
            (selected + gaps.filter { it < 14 }.sortedBy { kotlin.math.abs(it-8) }.take(1)).sorted()
        val answerSteps = listOf(7,15,3,11,8).filter { it in gaps && it !in midSteps }.take(2)
        return DnbPhraseBar(kicks,sub,notes(midSteps,0.72),notes(answerSteps,0.62),
            variation > 0 && position in listOf(7,15),position%4 == 2)
    }
}

internal fun dnbPlannedDrums(seed: Int, bar: Long, variation: Double, sectionBar: Long = bar): List<DnbDrumHit> = buildList {
    val plan = DnbPhrasePlanner.bar(seed,bar,variation,sectionBar)
    plan.kicks.forEach { add(DnbDrumHit(Drum.Kick,it,2,0.96)) }
    listOf(4,12).forEach { add(DnbDrumHit(Drum.Snare,it,2,0.98)) }
    for (step in 0 until 16 step 2) {
        val kind = if (step == 14 && plan.openHat) Drum.OpenHat else Drum.ClosedHat
        add(DnbDrumHit(kind,step,1,if (step%4 == 0) 0.38 else 0.23))
    }
    if (variation > 0 && bar%2 == 1L)
        add(DnbDrumHit(Drum.Snare,7,1,0.13+0.12*variation))
    if (plan.fill) {
        add(DnbDrumHit(Drum.Snare,14,1,0.27))
        add(DnbDrumHit(Drum.Snare,15,1,0.34))
    }
}
