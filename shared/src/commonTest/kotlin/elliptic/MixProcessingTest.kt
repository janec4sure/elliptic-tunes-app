package elliptic

import kotlin.test.*
import kotlin.math.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class MixProcessingTest {
    @Test fun linkedLimiterBoundsPeaksAndPreservesBalance() {
        val master = MasterProcessor(8000)
        val samples = FloatArray(8000) {
            val wave = sin(2*PI*440*(it/2)/8000)
            (wave * if (it%2 == 0) 2.0 else 0.5).toFloat()
        }
        master.process(samples)
        val ceiling = 10.0.pow(-1.0/20)
        for (i in samples.indices step 2) {
            assertTrue(abs(samples[i].toDouble()) <= ceiling+1e-5)
            if (samples[i] != 0f) assertEquals(4.0,samples[i].toDouble()/samples[i+1],0.001)
        }
        assertTrue(master.meter.leftPeak > master.meter.rightPeak)
        assertTrue(master.meter.loudness!!.isFinite())
        assertTrue(master.meter.correlation > 0.99)
        assertEquals(40,master.latencyFrames)
    }

    @Test fun normalizationAcquiresQuicklyAndAvoidsSilenceBoost() {
        val rate = 8000
        val master = MasterProcessor(rate)
        fun tone(amplitude: Double, frames: Int) = FloatArray(frames*2) {
            (amplitude*sin(2*PI*440*(it/2)/rate)).toFloat()
        }
        master.process(FloatArray(rate*2))
        assertEquals(0.0,master.meter.normalizationDb,0.01)
        master.process(tone(0.025,rate))
        assertTrue(master.meter.normalizationDb > 10.0, "Gain should settle within a second")
        master.configure(MasterSettings(loudnessMode = LoudnessMode.Off))
        master.process(tone(0.025,rate))
        assertTrue(abs(master.meter.normalizationDb) < 0.1)
    }

    @Test fun normalizationReducesGainAfterLevelIncrease() {
        val rate = 8000
        val master = MasterProcessor(rate)
        fun tone(amplitude: Double) = FloatArray(rate*2) {
            (amplitude*sin(2*PI*440*(it/2)/rate)).toFloat()
        }
        master.process(tone(0.025))
        val quietGain = master.meter.normalizationDb
        master.process(tone(0.25))
        assertTrue(master.meter.normalizationDb < quietGain-15.0)
    }

    @Test fun eqAndCompressionAffectStereoWithoutSwappingChannels() {
        val eq = StereoEq(44100)
        eq.configure(TrackEq(low = EqBand(6.0,120.0)))
        repeat(10000) { eq.process(0.2,0.0) }
        assertTrue(eq.left > 0.3)
        assertEquals(0.0,eq.right)
        val comp = DrumCompressor(8000)
        comp.configure(CompressorSettings(thresholdDb = -24.0,ratio = 4.0,attackMs = 1.0))
        repeat(2000) { comp.process(0.8,0.2) }
        assertTrue(comp.left < 0.4)
        assertEquals(4.0,comp.left/comp.right,0.0001)
    }

    @Test fun duckEnvelopeAttacksAndReleases() {
        val duck = KickDucker(8000)
        duck.configure(DuckSettings(attackMs = 1.0,releaseMs = 40.0))
        duck.kick(1.0)
        var peak = 0.0
        repeat(140) { peak = duck.next() }
        assertTrue(peak > 0.9)
        var end = peak
        repeat(4000) { end = duck.next() }
        assertTrue(end < 0.001)
    }

    @Test fun mixSettingsRoundTripAndFactoryProfilesDiffer() {
        val c = FactoryPresets.all.getValue("Liquid DnB (Legacy)")
        val json = Json { encodeDefaults = true }
        assertEquals(c,json.decodeFromString<GenerationConfig>(json.encodeToString(c)))
        assertNotEquals(c.trackMix.dynamics,FactoryPresets.all.getValue("Ambient").trackMix.dynamics)
        assertEquals(0.0,c.trackMix.dynamics.drums.makeupDb)
    }
}
