package elliptic

import kotlin.test.*
import kotlin.math.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class BassFoundationTest {
    private fun render(i: Instrument, chunks: Int = 1, pitch: Int = 38): FloatArray {
        val r = PcmRenderer(22050,emptyMap(),rawOutput = true)
        r.enqueue(listOf(RenderEvent(0,12000,pitch,0.8,i,bpm = 172.0)))
        val out = FloatArray(20000)
        val size = out.size/chunks
        repeat(chunks) { n ->
            val block = FloatArray(size)
            r.render(block)
            block.copyInto(out,n*size)
        }
        return out
    }
    @Test fun subIsCenteredAndTracksPitch() {
        val out = render(Instrument(timbre = SynthTimbre.FoundationSub,pan = 0.9,
            envelope = Envelope(0.005,0.1,1.0,0.1)))
        for (n in out.indices step 2) assertEquals(out[n],out[n+1])
        val hz = 440*2.0.pow((38-69)/12.0)
        val lag = (22050/hz).roundToInt()
        var error = 0.0
        for (n in 1000 until 6000) error += abs(out[n*2]-out[(n+lag)*2])
        assertTrue(error/5000 < 0.012)
    }
    @Test fun midIsStereoDeterministicAndIndependentOfBlockSize() {
        val i = Instrument(timbre = SynthTimbre.FoundationMid,cutoff = 2600.0,
            bassDesign = BassDesign(character = BassCharacter.Neuro,movement = 0.6))
        val wide = render(i)
        assertContentEquals(wide,render(i,10))
        assertTrue(wide.all { it.isFinite() })
        assertTrue((0 until wide.size step 2).any { abs(wide[it]-wide[it+1]) > 0.001 })
        val mono = render(i.copy(stereoWidth = 0.0))
        for (n in mono.indices step 2) assertEquals(mono[n],mono[n+1],0.000001f)
    }
    @Test fun movementAndCharacterChangeSoundAndSettingsPersist() {
        val i = Instrument(timbre = SynthTimbre.FoundationMid,cutoff = 2600.0)
        assertFalse(render(i).contentEquals(render(i.copy(bassDesign = i.bassDesign.copy(movement = 0.0)))))
        assertFalse(render(i).contentEquals(render(i.copy(bassDesign = i.bassDesign.copy(character = BassCharacter.Warm)))))
        val json = Json { encodeDefaults = true }
        assertEquals(i,json.decodeFromString<Instrument>(json.encodeToString(i)))
        val safe = BassDesign(movement = 9.0,detuneCents = -1.0,highPassHz = 500.0,rateHz = 99.0).validated()
        assertEquals(1.0,safe.movement); assertEquals(0.0,safe.detuneCents)
        assertEquals(250.0,safe.highPassHz); assertEquals(8.0,safe.rateHz)
    }
    @Test fun neuroUsesDedicatedBassAndLegacySampleRemainsLoadable() {
        val c = FactoryPresets.all.getValue("Neuro DnB")
        assertEquals(SynthTimbre.FoundationSub,c.tracks!!.first { it.id == "sub" }.instrument.timbre)
        assertEquals(SynthTimbre.FoundationMid,c.tracks.first { it.id == "mid" }.instrument.timbre)
        assertNotNull(InstrumentCatalog.find("stereo-growl"))
        assertTrue(InstrumentLibrary.sounds.none { it.id == "stereo-growl" })
        assertEquals("stereo-growl",InstrumentLibrary.migrate(Instrument(sample = "stereo-growl")).sample)
    }
    @Test fun soundSelectionCarriesBassDesignAndKeepsMix() {
        val track = Instrument(gain = 0.3,pan = -0.4)
        val sound = Instrument(timbre = SynthTimbre.FoundationMid,cutoff = 3100.0,stereoWidth = 0.6,
            bassDesign = BassDesign(character = BassCharacter.Neuro,movement = 0.8))
        val selected = track.withSoundFrom(sound)
        assertEquals(track.gain,selected.gain); assertEquals(track.pan,selected.pan)
        assertEquals(sound.bassDesign,selected.bassDesign)
        assertEquals(sound.cutoff,selected.cutoff); assertEquals(sound.stereoWidth,selected.stereoWidth)
    }
    @Test fun liveChangesAreSmoothed() {
        val voice = BassMidVoice(22050)
        voice.start(BassDesign(),2600.0,0.7,172.0,0)
        repeat(2000) { voice.process(110.0/22050) }
        val before = voice.left
        voice.update(BassDesign(character = BassCharacter.Neuro,movement = 1.0,highPassHz = 250.0,
            detuneCents = 24.0),1000.0,0.0,200.0)
        voice.process(110.0/22050)
        assertTrue(abs(voice.left-before) < 0.2)
        repeat(10000) { voice.process(110.0/22050); assertTrue(voice.left.isFinite() && voice.right.isFinite()) }
    }
}
