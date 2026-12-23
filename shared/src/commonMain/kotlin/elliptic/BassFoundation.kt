package elliptic

import kotlin.math.*

/** One voice per note. The sub is rendered separately as a centered sine. */
internal class BassMidVoice(private val rate: Int) {
    private var center = 0.0
    private var leftPhase = 0.13
    private var rightPhase = 0.37
    private var lfo = 0.0
    private var tick = 0
    private var hpL = 0.0; private var hpR = 0.0
    private var hp2L = 0.0; private var hp2R = 0.0
    private var lpL = 0.0; private var lpR = 0.0
    private var hp = 0.0; private var lp = 0.0
    private var hpDelta = 0.0; private var lpDelta = 0.0
    private var ratio = 1.0; private var ratioDelta = 0.0
    private var movement = 0.0; private var detune = 0.0
    private var color = 0.0; private var hz = 0.0
    private var highPass = 110.0; private var cutoff = 2400.0
    private var width = 1.0
    private var fm = 0.0; private var drive = 0.0
    private var levelTrim = 1.0
    private var target = BassDesign()
    private var targetCutoff = 2400.0
    private var targetWidth = 1.0
    private var bpm = 120.0
    private val smooth = 1.0-exp(-1.0/(rate*0.035))
    var left = 0.0; private set
    var right = 0.0; private set

    fun start(design: BassDesign, cutoffHz: Double, stereoWidth: Double, tempo: Double, frame: Long) {
        target = design.validated()
        targetCutoff = cutoffHz.coerceIn(100.0,rate*0.43)
        targetWidth = stereoWidth.coerceIn(0.0,1.0)
        bpm = tempo.coerceIn(40.0,240.0)
        center = 0.0; leftPhase = 0.13; rightPhase = 0.37
        val cycles = if (target.sync) frame*bpm/(rate*60.0*target.division.beats) else 0.0
        lfo = cycles-floor(cycles)
        movement = target.movement; detune = target.detuneCents
        highPass = target.highPassHz; cutoff = targetCutoff; width = targetWidth
        color = characterValue(target.character)
        fm = target.fm; drive = target.drive
        levelTrim = target.levelTrim
        hz = if (target.sync) bpm/(60*target.division.beats) else target.rateHz
        hpL = 0.0; hpR = 0.0; hp2L = 0.0; hp2R = 0.0; lpL = 0.0; lpR = 0.0
        tick = 0; hp = 0.0; lp = 0.0; ratio = 1.0; ratioDelta = 0.0
    }

    fun update(design: BassDesign, cutoffHz: Double, stereoWidth: Double, tempo: Double) {
        target = design.validated()
        targetCutoff = cutoffHz.coerceIn(100.0,rate*0.43)
        targetWidth = stereoWidth.coerceIn(0.0,1.0)
        bpm = tempo.coerceIn(40.0,240.0)
    }

    private fun characterValue(c: BassCharacter) = when(c) {
        BassCharacter.Warm -> 0.0
        BassCharacter.Reese -> 0.5
        BassCharacter.Neuro -> 1.0
    }
    private fun saw(p: Double, dt: Double): Double {
        return 2*p-1-blep(p,dt)
    }
    private fun blep(p: Double, dt: Double): Double =
        when {
            p < dt -> { val x = p/dt; x+x-x*x-1.0 }
            p > 1.0-dt -> { val x = (p-1.0)/dt; x*x+x+x+1.0 }
            else -> 0.0
        }
    private fun pulse(p: Double, dt: Double): Double {
        val edge = if (p+0.62 >= 1.0) p-0.38 else p+0.62
        return (if (p < 0.38) 1.0 else -1.0)+blep(p,dt)-blep(edge,dt)+0.24
    }
    private fun advance(p: Double, step: Double): Double {
        val next = p+step
        return next-floor(next)
    }
    fun process(step: Double) {
        // Smooth controls continuously and interpolate filter coefficients over 16 samples.
        movement += smooth*(target.movement-movement)
        detune += smooth*(target.detuneCents-detune)
        highPass += smooth*(target.highPassHz-highPass)
        cutoff += smooth*(targetCutoff-cutoff)
        width += smooth*(targetWidth-width)
        color += smooth*(characterValue(target.character)-color)
        fm += smooth*(target.fm-fm)
        drive += smooth*(target.drive-drive)
        levelTrim += smooth*(target.levelTrim-levelTrim)
        val targetHz = if (target.sync) bpm/(60*target.division.beats) else target.rateHz
        hz += smooth*(targetHz-hz)
        if (tick == 0) {
            val wave = sin(2*PI*lfo)
            val low = (cutoff*2.0.pow(movement*0.8*wave)).coerceIn(highPass,rate*0.43)
            val nextHp = 1-exp(-2*PI*highPass/rate)
            val nextLp = 1-exp(-2*PI*low/rate)
            hpDelta = (nextHp-hp)/16; lpDelta = (nextLp-lp)/16
            ratioDelta = (2.0.pow((detune+movement*wave*1.5)/1200.0)-ratio)/16
        }
        hp += hpDelta; lp += lpDelta
        ratio += ratioDelta
        val a = step.coerceIn(0.000001,0.44)
        val b = (a/ratio).coerceAtMost(0.45)
        val c = (a*ratio).coerceAtMost(0.45)
        val fundamental = sin(2*PI*center)
        // Phase modulation with a 2:1 modulator. Reduce depth near Nyquist.
        val safeFm = fm*(1.0-a/0.18).coerceIn(0.0,1.0)
        val modulated = if (safeFm > 0.0001)
            sin(2*PI*center + 2.8*safeFm*sin(4*PI*center)) else fundamental
        val base = (fundamental*(1-safeFm)+modulated*safeFm)*(0.30-0.14*color)+saw(center,a)*(0.04+0.23*color)
        fun sideVoice(phase: Double, dt: Double): Double {
            val wave = saw(phase,dt)*(0.2+0.8*color) + pulse(phase,dt)*maxOf(0.0,2*color-1)*0.5
            return wave*(0.14+0.17*color)
        }
        val l = base+sideVoice(leftPhase,b)
        val r = base+sideVoice(rightPhase,c)
        val mid = (l+r)*0.5
        val side = (l-r)*0.5*width
        fun saturate(x: Double): Double {
            if (drive < 0.0001) return x
            val k = 1.0+drive*3.0
            return x*(1.0-drive) + (tanh(x*k)/k)*drive
        }
        val inL = saturate(mid+side); val inR = saturate(mid-side)
        hpL += hp*(inL-hpL); hpR += hp*(inR-hpR)
        val highL = inL-hpL; val highR = inR-hpR
        hp2L += hp*(highL-hp2L); hp2R += hp*(highR-hp2R)
        lpL += lp*((highL-hp2L)-lpL); lpR += lp*((highR-hp2R)-lpR)
        left = lpL*levelTrim; right = lpR*levelTrim
        center = advance(center,a); leftPhase = advance(leftPhase,b); rightPhase = advance(rightPhase,c)
        lfo = advance(lfo,hz/rate)
        tick = (tick+1) and 15
    }
}
