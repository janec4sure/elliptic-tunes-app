package elliptic

import kotlinx.serialization.Serializable
import kotlin.math.*

@Serializable data class EqBand(val gainDb: Double = 0.0, val frequency: Double = 1000.0, val q: Double = 0.707) {
    fun validated() = copy(gainDb = gainDb.coerceIn(-12.0,12.0),
        frequency = frequency.coerceIn(30.0,20000.0),q = q.coerceIn(0.3,4.0))
}
@Serializable data class TrackEq(
    val low: EqBand = EqBand(frequency = 120.0),
    val mid: EqBand = EqBand(),
    val high: EqBand = EqBand(frequency = 6000.0)
) {
    fun validated() = copy(low = low.validated(),mid = mid.validated(),high = high.validated())
}
@Serializable data class DuckSettings(
    val enabled: Boolean = true, val depthDb: Double = 3.0,
    val attackMs: Double = 5.0, val releaseMs: Double = 120.0
) {
    fun validated() = copy(depthDb = depthDb.coerceIn(0.0,18.0),attackMs = attackMs.coerceIn(1.0,50.0),
        releaseMs = releaseMs.coerceIn(20.0,600.0))
}
@Serializable data class CompressorSettings(
    val enabled: Boolean = true, val thresholdDb: Double = -16.0, val ratio: Double = 1.5,
    val attackMs: Double = 20.0, val releaseMs: Double = 120.0, val makeupDb: Double = 0.0
) {
    fun validated() = copy(thresholdDb = thresholdDb.coerceIn(-40.0,0.0),ratio = ratio.coerceIn(1.0,8.0),
        attackMs = attackMs.coerceIn(1.0,100.0),releaseMs = releaseMs.coerceIn(20.0,600.0),
        makeupDb = makeupDb.coerceIn(-12.0,12.0))
}
@Serializable enum class LoudnessMode(val target: Double?) {
    Off(null), Dynamic(-18.0), Normal(-14.0), Loud(-11.0)
}

@Serializable data class MasterSettings(
    val enabled: Boolean = true, val gainDb: Double = 0.0, val ceilingDb: Double = -1.0,
    val releaseMs: Double = 90.0, val loudnessMode: LoudnessMode = LoudnessMode.Normal
) {
    fun validated() = copy(gainDb = gainDb.coerceIn(-12.0,12.0),ceilingDb = ceilingDb.coerceIn(-12.0,0.0),
        releaseMs = releaseMs.coerceIn(20.0,500.0))
}
@Serializable data class DynamicsMix(
    val duck: DuckSettings = DuckSettings(),
    val drums: CompressorSettings = CompressorSettings(),
    val master: MasterSettings = MasterSettings(),
    val roleEq: Map<TrackRole,TrackEq> = emptyMap(),
    val punch: Double = 0.35
) {
    fun validated() = copy(duck = duck.validated(),drums = drums.validated(),master = master.validated(),
        roleEq = roleEq.mapValues { it.value.validated() },punch = punch.coerceIn(0.0,1.0))
}

private fun dbGain(db: Double) = 10.0.pow(db/20.0)
private fun gainDb(gain: Double) = 20.0*log10(gain.coerceAtLeast(1e-9))
private fun coefficient(ms: Double, rate: Int) = 1.0-exp(-1.0/(ms*0.001*rate).coerceAtLeast(1.0))

/** Stereo biquads share coefficients and keep independent channel histories. */
class StereoEq(private val rate: Int) {
    private class Band {
        var b0 = 1.0; var b1 = 0.0; var b2 = 0.0; var a1 = 0.0; var a2 = 0.0
        var tb0 = 1.0; var tb1 = 0.0; var tb2 = 0.0; var ta1 = 0.0; var ta2 = 0.0
        var l1 = 0.0; var l2 = 0.0; var r1 = 0.0; var r2 = 0.0
        fun set(gain: Double, frequency: Double, q: Double, kind: Int, rate: Int) {
            val a = 10.0.pow(gain/40)
            val w = 2*PI*frequency.coerceIn(20.0,rate*0.45)/rate
            val c = cos(w); val alpha = sin(w)/(2*q); val beta = 2*sqrt(a)*alpha
            val b: DoubleArray
            val d: DoubleArray
            when(kind) {
                0 -> {
                    b = doubleArrayOf(a*((a+1)-(a-1)*c+beta),2*a*((a-1)-(a+1)*c),a*((a+1)-(a-1)*c-beta))
                    d = doubleArrayOf((a+1)+(a-1)*c+beta,-2*((a-1)+(a+1)*c),(a+1)+(a-1)*c-beta)
                }
                2 -> {
                    b = doubleArrayOf(a*((a+1)+(a-1)*c+beta),-2*a*((a-1)+(a+1)*c),a*((a+1)+(a-1)*c-beta))
                    d = doubleArrayOf((a+1)-(a-1)*c+beta,2*((a-1)-(a+1)*c),(a+1)-(a-1)*c-beta)
                }
                else -> {
                    b = doubleArrayOf(1+alpha*a,-2*c,1-alpha*a)
                    d = doubleArrayOf(1+alpha/a,-2*c,1-alpha/a)
                }
            }
            tb0 = b[0]/d[0]; tb1 = b[1]/d[0]; tb2 = b[2]/d[0]; ta1 = d[1]/d[0]; ta2 = d[2]/d[0]
        }
        fun smooth() {
            b0 += (tb0-b0)*0.002; b1 += (tb1-b1)*0.002; b2 += (tb2-b2)*0.002
            a1 += (ta1-a1)*0.002; a2 += (ta2-a2)*0.002
        }
        fun left(x: Double): Double {
            val y = b0*x+l1
            l1 = b1*x-a1*y+l2; l2 = b2*x-a2*y
            return y
        }
        fun right(x: Double): Double {
            val y = b0*x+r1
            r1 = b1*x-a1*y+r2; r2 = b2*x-a2*y
            return y
        }
    }
    private val bands = Array(3) { Band() }
    private var settings: TrackEq? = null
    var left = 0.0
    var right = 0.0
    fun configure(eq: TrackEq) {
        if (eq == settings) return
        settings = eq
        bands[0].set(eq.low.gainDb,eq.low.frequency,eq.low.q,0,rate)
        bands[1].set(eq.mid.gainDb,eq.mid.frequency,eq.mid.q,1,rate)
        bands[2].set(eq.high.gainDb,eq.high.frequency,eq.high.q,2,rate)
    }
    fun process(l: Double, r: Double) {
        var a = l; var b = r
        for (band in bands) { band.smooth(); a = band.left(a); b = band.right(b) }
        left = a; right = b
    }
}

/** A short hold and exponential release follow each audible kick. */
class KickDucker(private val rate: Int) {
    private var envelope = 0.0
    private var hold = 0
    private var strength = 0.0
    private var attack = coefficient(5.0,rate)
    private var release = coefficient(120.0,rate)
    private var settings: DuckSettings? = null
    fun configure(next: DuckSettings) {
        if (settings == next) return
        settings = next
        attack = coefficient(next.attackMs,rate); release = coefficient(next.releaseMs,rate)
    }
    fun kick(level: Double) {
        strength = maxOf(strength,level.coerceIn(0.0,1.0))
        hold = (rate*0.018).toInt()
    }
    fun next(): Double {
        val target = if (hold > 0) strength else 0.0
        if (hold > 0) hold-- else strength = 0.0
        envelope += (target-envelope)*(if (target > envelope) attack else release)
        return envelope
    }
}

class DrumCompressor(private val rate: Int) {
    private var settings = CompressorSettings()
    private var attack = coefficient(20.0,rate)
    private var release = coefficient(120.0,rate)
    private var reduction = 0.0
    private var makeup = 0.0
    var left = 0.0
    var right = 0.0
    fun configure(s: CompressorSettings) {
        if (s == settings) return
        settings = s
        attack = coefficient(s.attackMs,rate); release = coefficient(s.releaseMs,rate)
    }
    fun process(l: Double, r: Double) {
        val peak = maxOf(abs(l),abs(r))
        val over = (gainDb(peak)-settings.thresholdDb).coerceAtLeast(0.0)
        val target = if (settings.enabled) -over*(1.0-1.0/settings.ratio) else 0.0
        reduction += (target-reduction)*(if (target < reduction) attack else release)
        makeup += ((if (settings.enabled) settings.makeupDb else 0.0)-makeup)*0.002
        val gain = dbGain(reduction+makeup)
        left = l*gain; right = r*gain
    }
}

data class MixMeter(val leftPeak: Double = 0.0, val rightPeak: Double = 0.0,
    val loudness: Double? = null, val correlation: Double = 0.0,
    val leftHold: Double = 0.0, val rightHold: Double = 0.0,
    val integratedLufs: Double? = null, val normalizationDb: Double = 0.0, val reductionDb: Double = 0.0)

/** Gated 400 ms blocks, updated every 100 ms over a rolling 90 second window. */
internal class LoudnessWindow(rate: Int) {
    private val blockSize = (rate/10).coerceAtLeast(1)
    private val recent = DoubleArray(4)
    private val history = DoubleArray(900)
    private var blockSum = 0.0
    private var samples = 0
    private var recentPos = 0
    private var blocks = 0L
    private var historyPos = 0
    private var count = 0
    var loudness: Double? = null
        private set
    var shortTerm: Double? = null
        private set
    var momentary: Double? = null
        private set
    val ready get() = blocks >= 30
    fun add(energy: Double): Boolean {
        blockSum += energy
        if (++samples < blockSize) return false
        recent[recentPos] = blockSum/blockSize
        recentPos = (recentPos+1)%4
        blockSum = 0.0; samples = 0; blocks++
        if (blocks < 4) return false
        val e = recent.sum()/4
        momentary = if (e > 0.0) -0.691+10*log10(e) else null
        history[historyPos] = e
        historyPos = (historyPos+1)%history.size
        count = (count+1).coerceAtMost(history.size)
        val absolute = 10.0.pow((-70.0+0.691)/10)
        var sum = 0.0
        var n = 0
        for (i in 0 until count) if (history[i] >= absolute) { sum += history[i]; n++ }
        if (n == 0) { loudness = null; shortTerm = null; return true }
        val gate = maxOf(absolute,sum/n*0.1)
        sum = 0.0; n = 0
        for (i in 0 until count) if (history[i] >= gate) { sum += history[i]; n++ }
        loudness = if (n > 0) -0.691+10*log10(sum/n) else null
        var shortSum = 0.0
        val shortCount = minOf(count,27)
        for (i in 1..shortCount) shortSum += history[(historyPos-i+history.size)%history.size]
        shortTerm = if (shortSum > 0) -0.691+10*log10(shortSum/shortCount) else null
        return true
    }
}

/** Four-times windowed-sinc estimate of intersample peaks for the linked limiter. */
private class PeakEstimator {
    private val left = DoubleArray(12)
    private val right = DoubleArray(12)
    private var pos = 0
    private val coefficients = Array(3) { phase ->
        val taps = DoubleArray(12) { k ->
            val x = k-6.0+(phase+1)/4.0
            if (abs(x) >= 6) 0.0 else {
                val sinc = if (abs(x) < 1e-9) 1.0 else sin(PI*x)/(PI*x)
                sinc*(0.5+0.5*cos(PI*x/6))
            }
        }
        val sum = taps.sum()
        DoubleArray(taps.size) { taps[it]/sum }
    }
    fun peak(l: Double, r: Double): Double {
        left[pos] = l; right[pos] = r
        var peak = maxOf(abs(l),abs(r))
        for (taps in coefficients) {
            var a = 0.0; var b = 0.0
            for (k in taps.indices) {
                val index = (pos-k+12)%12
                a += taps[k]*left[index]; b += taps[k]*right[index]
            }
            peak = maxOf(peak,abs(a),abs(b))
        }
        pos = (pos+1)%12
        return peak
    }
}

/** Linked lookahead limiter and a bounded, K weighted momentary loudness meter. */
class MasterProcessor(private val rate: Int) {
    val latencyFrames = (rate*0.005).toInt().coerceAtLeast(1)
    private val lbuf = DoubleArray(latencyFrames+1)
    private val rbuf = DoubleArray(latencyFrames+1)
    private var pos = 0
    private var gain = 1.0
    private var smoothedGain = 0.0
    private var inputGain = 1.0
    private var ceiling = dbGain(-1.0)
    private var release = coefficient(90.0,rate)
    private var settings = MasterSettings()
    // A running maximum over the lookahead window, maintained without scanning audio buffers.
    private val peakValues = DoubleArray(latencyFrames+2)
    private val peakFrames = LongArray(latencyFrames+2)
    private var head = 0
    private var tail = 0
    private var frame = 0L
    private val shelfL = KWeight(rate); private val shelfR = KWeight(rate)
    private val inputL = KWeight(rate); private val inputR = KWeight(rate)
    private val inputLoudness = LoudnessWindow(rate)
    private val outputLoudness = LoudnessWindow(rate)
    private val truePeak = PeakEstimator()
    private var normalizationDb = 0.0
    private var targetNormalizationDb = 0.0
    private var normalizationGain = 1.0
    // A short input window acquires gain before the 400 ms loudness window fills.
    private val acquisition = DoubleArray((rate*0.08).toInt().coerceAtLeast(1))
    private val acquisitionHop = (rate/100).coerceAtLeast(1)
    private var acquisitionPos = 0
    private var acquisitionCount = 0
    private var acquisitionSum = 0.0
    private var acquisitionClock = 0
    private val boostResponse = 1.0 - kotlin.math.exp(-1.0/(rate*0.12))
    private val cutResponse = 1.0 - kotlin.math.exp(-1.0/(rate*0.045))
    private var outputVolume = 1.0
    private val energyWindow = DoubleArray((rate*0.4).toInt().coerceAtLeast(1))
    private var energyPos = 0
    private var energyCount = 0
    private var energySum = 0.0
    private var ll = 0.0; private var rr = 0.0; private var lr = 0.0
    private var peakL = 0.0; private var peakR = 0.0
    var meter = MixMeter()
        private set
    fun configure(s: MasterSettings) {
        if (s == settings) return
        settings = s; release = coefficient(s.releaseMs,rate); ceiling = dbGain(s.ceilingDb)
    }
    fun process(out: FloatArray, frames: Int = out.size/2, volume: Double = 1.0) {
        for (i in 0 until frames) {
            if (abs(settings.gainDb-smoothedGain) > 0.0001) {
                smoothedGain += (settings.gainDb-smoothedGain)*0.002
                inputGain = dbGain(smoothedGain)
            }
            val rawL = out[i*2].toDouble(); val rawR = out[i*2+1].toDouble()
            val il = inputL.process(rawL); val ir = inputR.process(rawR)
            val inputEnergy = il*il+ir*ir
            val updatedMomentary = inputLoudness.add(inputEnergy)
            acquisitionSum += inputEnergy-acquisition[acquisitionPos]
            acquisition[acquisitionPos] = inputEnergy
            acquisitionPos = (acquisitionPos+1)%acquisition.size
            if (acquisitionCount < acquisition.size) acquisitionCount++
            acquisitionClock++
            if (acquisitionClock >= acquisitionHop || updatedMomentary) {
                acquisitionClock = 0
                val target = settings.loudnessMode.target
                val fast = if (acquisitionCount >= rate/25 && acquisitionSum > 0.0)
                    -0.691+10*log10(acquisitionSum/acquisitionCount) else null
                val measured = inputLoudness.momentary ?: fast
                targetNormalizationDb = when {
                    target == null -> 0.0
                    measured == null || measured < -55.0 -> normalizationDb
                    else -> (target-measured).coerceIn(-12.0,18.0)
                }
            }
            val response = if (targetNormalizationDb > normalizationDb) boostResponse else cutResponse
            normalizationDb += (targetNormalizationDb-normalizationDb)*response
            if (frame%32L == 0L) normalizationGain = dbGain(normalizationDb)
            val l = rawL*inputGain*normalizationGain; val r = rawR*inputGain*normalizationGain
            val peak = truePeak.peak(l,r)
            val size = peakValues.size
            while (head != tail && peakFrames[head] < frame-latencyFrames) head = (head+1)%size
            while (head != tail) {
                val prev = (tail-1+size)%size
                if (peakValues[prev] > peak) break
                tail = prev
            }
            peakValues[tail] = peak; peakFrames[tail] = frame; tail = (tail+1)%size
            val target = if (settings.enabled && peakValues[head] > ceiling) ceiling/peakValues[head] else 1.0
            gain = if (target < gain) target else gain+(target-gain)*release
            lbuf[pos] = l; rbuf[pos] = r
            val read = (pos+1)%lbuf.size
            outputVolume += (volume.coerceIn(0.0,1.0)-outputVolume)*0.002
            val a = lbuf[read]*gain*outputVolume; val b = rbuf[read]*gain*outputVolume
            out[i*2] = a.toFloat(); out[i*2+1] = b.toFloat()
            pos = read; frame++
            peakL = maxOf(abs(a),peakL*0.9998); peakR = maxOf(abs(b),peakR*0.9998)
            ll += (a*a-ll)*0.0005; rr += (b*b-rr)*0.0005; lr += (a*b-lr)*0.0005
            val kl = shelfL.process(a); val kr = shelfR.process(b)
            val energy = kl*kl+kr*kr
            outputLoudness.add(energy)
            energySum += energy-energyWindow[energyPos]
            energyWindow[energyPos] = energy
            energyPos = (energyPos+1)%energyWindow.size
            if (energyCount < energyWindow.size) energyCount++
        }
        val energy = energySum/energyCount.coerceAtLeast(1)
        meter = MixMeter(peakL,peakR,if (energy > 1e-9) -0.691+10*log10(energy) else null,
            if (ll*rr > 1e-12) (lr/sqrt(ll*rr)).coerceIn(-1.0,1.0) else 0.0,
            integratedLufs = outputLoudness.loudness,normalizationDb = normalizationDb,
            reductionDb = gainDb(gain))
    }
}

/** K weighting filters from the BS.1770 reference coefficients at 48 kHz. */
private class KWeight(rate: Int) {
    private val shelf = Filter(rate,1681.97445,3.99984,0.707175, true)
    private val high = Filter(rate,38.13547,0.0,0.500327, false)
    fun process(x: Double) = high.process(shelf.process(x))
    private class Filter(rate: Int, hz: Double, db: Double, q: Double, shelf: Boolean) {
        private val b0: Double; private val b1: Double; private val b2: Double
        private val a1: Double; private val a2: Double
        private var z1 = 0.0; private var z2 = 0.0
        init {
            val k = tan(PI*hz/rate)
            val norm = 1/(1+k/q+k*k)
            if (shelf) {
                val vh = 10.0.pow(db/20); val vb = vh.pow(0.4996668)
                b0 = (vh+vb*k/q+k*k)*norm; b1 = 2*(k*k-vh)*norm; b2 = (vh-vb*k/q+k*k)*norm
            } else { b0 = norm; b1 = -2*norm; b2 = norm }
            a1 = 2*(k*k-1)*norm; a2 = (1-k/q+k*k)*norm
        }
        fun process(x: Double): Double {
            val y = b0*x+z1
            z1 = b1*x-a1*y+z2; z2 = b2*x-a2*y
            return y
        }
    }
}

/** Conservative genre-specific starting points. Factory choices remain editable. */
fun GenerationConfig.withFactoryDynamics(name: String): GenerationConfig {
    val d = when (name) {
        "Liquid DnB" -> DynamicsMix(duck = DuckSettings(depthDb = 6.0,attackMs = 2.0,releaseMs = 110.0),
            drums = CompressorSettings(thresholdDb = -18.0,ratio = 2.0,attackMs = 15.0,releaseMs = 85.0),punch = 0.65)
        "Deep House", "Electronic Dance", "Latin Dance" -> DynamicsMix(
            duck = DuckSettings(depthDb = 4.5,attackMs = 3.0,releaseMs = 140.0),
            drums = CompressorSettings(thresholdDb = -17.0,ratio = 1.8,attackMs = 18.0,releaseMs = 110.0),punch = 0.5)
        "Japanese Chill Hop", "R&B Soul" -> DynamicsMix(
            duck = DuckSettings(depthDb = 2.5,attackMs = 8.0,releaseMs = 160.0),
            drums = CompressorSettings(thresholdDb = -18.0,ratio = 1.6,attackMs = 25.0,releaseMs = 160.0),punch = 0.3)
        "Rock", "Pop", "Playful" -> DynamicsMix(
            duck = DuckSettings(depthDb = 2.0,attackMs = 6.0,releaseMs = 100.0),
            drums = CompressorSettings(thresholdDb = -16.0,ratio = 2.0,attackMs = 20.0,releaseMs = 100.0),punch = 0.45)
        else -> DynamicsMix(duck = DuckSettings(enabled = false),
            drums = CompressorSettings(enabled = false),punch = 0.15)
    }
    return copy(trackMix = trackMix.copy(dynamics = d))
}
