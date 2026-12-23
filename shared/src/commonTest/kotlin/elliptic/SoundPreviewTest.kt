package elliptic

import kotlinx.coroutines.runBlocking
import kotlin.test.*
import kotlin.math.abs

class SoundPreviewTest {
    @Test fun bassPreviewUsesSelectedSoundAndTrackRegister() {
        val sound = BassPatch.NeuroMetal.applyTo(Instrument(gain = 0.0,octave = 1))
        val track = MusicTrack("answer","Growl answer",TrackRole.Bass,sound,transpose = 12)
        val config = GenerationConfig(tonic = 2,bpm = 172)
        val phrase = trackSoundPreview(track,config)
        assertEquals(sound.bassDesign,phrase.instrument.bassDesign)
        assertTrue(phrase.instrument.gain > 0.0)
        assertEquals(config.pitch(0,2)+12,phrase.pitches.first())
        val events = phrase.events(44100,512)
        assertEquals(512L,events.first().frame)
        assertTrue(events.zipWithNext().all { (a,b) -> a.frame < b.frame })
        val renderer = PcmRenderer(44100,emptyMap())
        renderer.enqueue(phrase.events(44100,0))
        val output = FloatArray(44100)
        renderer.render(output)
        assertTrue(output.any { abs(it) > 0.0001f })
    }

    @Test fun synthPreviewDoesNotLoadUnrelatedSamples() = runBlocking {
        val bank = mutableMapOf<String,List<Sample>>()
        loadRequiredSamples(bank,preview = Instrument(wave = Wave.Sine),previewOnly = true)
        assertTrue(bank.isEmpty())
    }
}
