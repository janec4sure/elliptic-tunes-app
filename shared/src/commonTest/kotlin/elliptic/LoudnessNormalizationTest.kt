package elliptic

import kotlin.math.*
import kotlin.test.*

class LoudnessNormalizationTest {
    private fun tone(rate: Int, seconds: Int, amplitude: Double): FloatArray =
        FloatArray(rate*seconds*2) { (amplitude*sin(2*PI*440*(it/2)/rate)).toFloat() }

    @Test fun normalIsDefaultAndRaisesQuietAudioGradually() {
        assertEquals(LoudnessMode.Normal,MasterSettings().loudnessMode)
        val master = MasterProcessor(8000)
        val audio = tone(8000,12,0.04)
        master.process(audio)
        assertTrue(master.meter.normalizationDb in 8.0..10.0)
        assertNotNull(master.meter.integratedLufs)
        assertTrue(audio.all { it.isFinite() && abs(it) < 1 })
    }

    @Test fun offAndSilenceDoNotBoost() {
        val master = MasterProcessor(8000)
        master.configure(MasterSettings(loudnessMode = LoudnessMode.Off))
        master.process(tone(8000,5,0.02))
        assertEquals(0.0,master.meter.normalizationDb)
        val silent = MasterProcessor(8000)
        silent.process(FloatArray(8000*10*2))
        assertEquals(0.0,silent.meter.normalizationDb)
        assertNull(silent.meter.integratedLufs)
    }

    @Test fun playerVolumeDoesNotDriveNormalization() {
        val full = MasterProcessor(8000)
        val quiet = MasterProcessor(8000)
        full.process(tone(8000,10,0.04))
        quiet.process(tone(8000,10,0.04),volume = 0.25)
        assertEquals(full.meter.normalizationDb,quiet.meter.normalizationDb,0.0001)
        assertTrue(quiet.meter.loudness!! < full.meter.loudness!!-11)
    }
}
