package elliptic

import kotlin.test.*

class SessionMixerTest {
    @Test fun formsHaveExpectedLengths() {
        val blues = ArrangementSettings(form = MusicalForm.Blues)
        assertEquals(12,blues.timeline().sumOf { it.phrases }*4)
        val rondo = ArrangementSettings(form = MusicalForm.Rondo)
        assertEquals(5,rondo.timeline().size)
    }
    @Test fun blendKeepsClockAndRetiresOutgoing() {
        val mixer = SessionMixer(8000,emptyMap())
        val instrument = Instrument(Wave.Sine)
        mixer.enqueue(listOf(RenderEvent(0,8000,60,0.7,instrument)))
        mixer.begin(1000,2000)
        mixer.enqueue(listOf(RenderEvent(1000,4000,67,0.7,instrument)))
        val buffer = FloatArray(1024)
        repeat(16) {
            mixer.render(buffer)
            assertTrue(buffer.all { it.isFinite() && it in -1f..1f })
        }
        assertFalse(mixer.blending)
        assertEquals(8192L,mixer.frame)
    }
}
