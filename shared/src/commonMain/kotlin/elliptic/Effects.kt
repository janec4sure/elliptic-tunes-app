package elliptic

import kotlin.math.*

/** Shared, optional coloration applied after the layer buses. */
class LoFiProcessor(private val rate: Int) {
    var settings = LoFiEffects()
    private var warmth = 0.0
    private var noise = 0.0
    private var flutter = 0.0
    private var lowL = 0.0
    private var lowR = 0.0
    private val delayL = FloatArray((rate*0.025).toInt().coerceAtLeast(4))
    private val delayR = FloatArray(delayL.size)
    private var position = 0
    private var phase = 0.0
    private var random = 0x1234567u
    private var crackle = 0.0
    private val brightCoefficient = 1.0-exp(-2*PI*minOf(18000.0,rate*0.45)/rate)
    private val darkCoefficient = 1.0-exp(-2*PI*minOf(3500.0,rate*0.45)/rate)
    var outputL = 0.0
        private set
    var outputR = 0.0
        private set

    fun reset() {
        warmth = 0.0; noise = 0.0; flutter = 0.0; lowL = 0.0; lowR = 0.0
        delayL.fill(0f); delayR.fill(0f); position = 0; phase = 0.0
        random = 0x1234567u; crackle = 0.0
    }

    fun process(left: Double, right: Double) {
        val smoothing = 0.001
        warmth += (settings.warmth-warmth)*smoothing
        noise += (settings.noise-noise)*smoothing
        flutter += (settings.flutter-flutter)*smoothing
        // Keep the delay history ready when modulation is enabled live.
        var l = left
        var r = right
        if (warmth > 0.00001) {
            val coefficient = brightCoefficient+(darkCoefficient-brightCoefficient)*warmth
            lowL += (l-lowL)*coefficient; lowR += (r-lowR)*coefficient
            l += (lowL-l)*warmth; r += (lowR-r)*warmth
            val drive = 1.0+2.0*warmth
            l = tanh(l*drive)/drive; r = tanh(r*drive)/drive
        } else { lowL = l; lowR = r }
        delayL[position] = l.toFloat(); delayR[position] = r.toFloat()
        if (flutter > 0.00001) {
            val delay = rate*(0.008+flutter*(0.0012*sin(phase)+0.0003*sin(phase*4.7)))
            var read = position-delay
            while (read < 0) read += delayL.size
            val a = read.toInt() % delayL.size
            val f = read-floor(read)
            val delayedL = delayL[a]*(1-f)+delayL[(a+1)%delayL.size]*f
            val delayedR = delayR[a]*(1-f)+delayR[(a+1)%delayR.size]*f
            l += (delayedL-l)*flutter
            r += (delayedR-r)*flutter
        }
        if (noise > 0.00001) {
            var x = random
            x = x xor (x shl 13); x = x xor (x shr 17); x = x xor (x shl 5)
            random = x
            val white = x.toDouble()/4294967296.0*2-1
            crackle *= 0.975
            if (x % 1800u == 0u) crackle = white
            val n = noise*(white*0.008+crackle*0.08)
            l += n; r += n
        }
        position = (position+1)%delayL.size
        phase = (phase+2*PI*0.65/rate)%(2*PI*10)
        outputL = l; outputR = r
    }
}

/** Parallel stereo feedback delay and damped, parallel-comb room reverb. */
class LayerEffects(private val rate: Int, private val wetOnly: Boolean = false) {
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
    var smoothChanges = false
    private var wetEcho = 0.0
    private var wetRoom = 0.0
    private var feedback = 0.35
    private var room = 0.6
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
        val smoothing = if (smoothChanges) 0.0015 else 1.0
        wetEcho += (e.echo-wetEcho)*smoothing
        wetRoom += (e.reverb-wetRoom)*smoothing
        feedback += (e.feedback-feedback)*smoothing
        room += (e.room-room)*smoothing
        if (wetEcho < 0.00001 && e.echo == 0.0) wetEcho = 0.0
        if (wetRoom < 0.00001 && e.reverb == 0.0) wetRoom = 0.0
        val l = inputL
        val r = inputR
        inputL = 0.0; inputR = 0.0
        if (wetEcho <= 0 && wetRoom <= 0) {
            if (active) reset()
            outputL = if (wetOnly) 0.0 else l; outputR = if (wetOnly) 0.0 else r
            return
        }
        if (!active) { delayFrames = (rate*e.delayMs/1000).coerceIn(1.0,(delayL.size-2).toDouble()); active = true }
        delayFrames += ((rate*e.delayMs/1000).coerceIn(1.0,(delayL.size-2).toDouble())-delayFrames)*0.001
        val dl = if (wetEcho > 0) delayed(delayL) else 0.0
        val dr = if (wetEcho > 0) delayed(delayR) else 0.0
        delayL[delayPos] = (l+dr*feedback).toFloat()
        delayR[delayPos] = (r+dl*feedback).toFloat()
        delayPos = (delayPos+1)%delayL.size
        var rl = 0.0
        var rr = 0.0
        if (wetRoom > 0) {
            val feedback = 0.52+0.43*room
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
        outputL = (if (wetOnly) 0.0 else l)+dl*wetEcho+rl*wetRoom
        outputR = (if (wetOnly) 0.0 else r)+dr*wetEcho+rr*wetRoom
    }
}
