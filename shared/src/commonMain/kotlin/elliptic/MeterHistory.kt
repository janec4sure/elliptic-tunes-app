package elliptic

import kotlin.math.log10
import kotlin.math.pow

/** Meter snapshots are indexed by output PCM frames, after the master lookahead.
 * The output device clock selects the snapshot that is actually being presented.
 */
class MeterHistory(private val rate: Int, capacity: Int = 2048) {
    private val frames = LongArray(capacity.coerceAtLeast(2))
    private val values = Array(frames.size) { MixMeter() }
    private var first = 0
    private var count = 0
    private var leftDb = -120.0
    private var rightDb = -120.0
    private var leftUntil = 0L
    private var rightUntil = 0L
    private var previousFrame = 0L

    fun record(endFrame: Long, meter: MixMeter) {
        require(endFrame >= previousFrame)
        val decayFrames = rate.coerceAtLeast(1)
        fun decay(db: Double, until: Long): Double {
            val elapsed = (endFrame-maxOf(previousFrame,until)).coerceAtLeast(0)
            return (db-12.0*elapsed/decayFrames).coerceAtLeast(-120.0)
        }
        fun db(peak: Double) = if (peak > 0) 20*log10(peak) else -120.0
        leftDb = decay(leftDb,leftUntil)
        rightDb = decay(rightDb,rightUntil)
        val l = db(meter.leftPeak)
        val r = db(meter.rightPeak)
        if (l >= leftDb && l > -120) { leftDb = l; leftUntil = endFrame+rate }
        if (r >= rightDb && r > -120) { rightDb = r; rightUntil = endFrame+rate }
        previousFrame = endFrame
        if (count == frames.size) { first = (first+1)%frames.size; count-- }
        val slot = (first+count)%frames.size
        frames[slot] = endFrame
        values[slot] = meter.copy(leftHold = if (leftDb <= -120) 0.0 else 10.0.pow(leftDb/20),
            rightHold = if (rightDb <= -120) 0.0 else 10.0.pow(rightDb/20))
        count++
    }

    fun at(outputFrame: Long): MixMeter {
        while (count > 1 && frames[(first+1)%frames.size] <= outputFrame) {
            first = (first+1)%frames.size
            count--
        }
        return if (count > 0 && frames[first] <= outputFrame) values[first] else MixMeter()
    }
}
