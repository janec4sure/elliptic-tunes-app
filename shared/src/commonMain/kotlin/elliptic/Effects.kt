package elliptic

/** Parallel stereo feedback delay and damped, parallel-comb room reverb. */
class LayerEffects(private val rate: Int) {
    private val delayL = FloatArray((rate*1.5).toInt()+2)
    private val delayR = FloatArray(delayL.size)
    private var delayPos = 0
    private var delayFrames = rate*0.32
    private val combL = listOf(0.0297,0.0371,0.0411,0.0437).map { FloatArray((rate*it).toInt().coerceAtLeast(1)) }
    private val combR = listOf(0.0309,0.0385,0.0425,0.0451).map { FloatArray((rate*it).toInt().coerceAtLeast(1)) }
    private val positionsL = IntArray(4)
    private val positionsR = IntArray(4)
    private val dampL = DoubleArray(4)
    private val dampR = DoubleArray(4)
    var settings = Effects()
    var inputL = 0.0
    var inputR = 0.0
    var outputL = 0.0
    var outputR = 0.0
    private var active = false

    fun reset() {
        delayL.fill(0f); delayR.fill(0f); delayPos = 0
        combL.forEach { it.fill(0f) }; combR.forEach { it.fill(0f) }
        positionsL.fill(0); positionsR.fill(0); dampL.fill(0.0); dampR.fill(0.0)
        active = false
    }

    private fun delayed(buffer: FloatArray): Double {
        var read = delayPos-delayFrames
        if (read < 0) read += buffer.size
        val a = read.toInt()
        val f = read-a
        return buffer[a]*(1-f)+buffer[(a+1)%buffer.size]*f
    }

    fun process() {
        val e = settings
        val l = inputL
        val r = inputR
        inputL = 0.0; inputR = 0.0
        if (e.echo <= 0 && e.reverb <= 0) {
            if (active) reset()
            outputL = l; outputR = r
            return
        }
        if (!active) { delayFrames = (rate*e.delayMs/1000).coerceIn(1.0,(delayL.size-2).toDouble()); active = true }
        delayFrames += ((rate*e.delayMs/1000).coerceIn(1.0,(delayL.size-2).toDouble())-delayFrames)*0.001
        val dl = if (e.echo > 0) delayed(delayL) else 0.0
        val dr = if (e.echo > 0) delayed(delayR) else 0.0
        delayL[delayPos] = (l+dr*e.feedback).toFloat()
        delayR[delayPos] = (r+dl*e.feedback).toFloat()
        delayPos = (delayPos+1)%delayL.size
        var rl = 0.0
        var rr = 0.0
        if (e.reverb > 0) {
            val feedback = 0.52+0.43*e.room
            val send = (l+r)*0.25
            for (i in 0..3) {
                val pl = positionsL[i]
                val pr = positionsR[i]
                val vl = combL[i][pl].toDouble()
                val vr = combR[i][pr].toDouble()
                dampL[i] += (vl-dampL[i])*0.55
                dampR[i] += (vr-dampR[i])*0.55
                combL[i][pl] = (send+dampL[i]*feedback).toFloat()
                combR[i][pr] = (send+dampR[i]*feedback).toFloat()
                positionsL[i] = (pl+1)%combL[i].size
                positionsR[i] = (pr+1)%combR[i].size
                rl += vl*0.35
                rr += vr*0.35
            }
        }
        outputL = l+dl*e.echo+rl*e.reverb
        outputR = r+dr*e.echo+rr*e.reverb
    }
}
