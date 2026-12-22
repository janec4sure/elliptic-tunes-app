package elliptic

import kotlin.test.*

class JapaneseChillHopTest {
    @Test fun fusionPresetPreservesLegacyAndUsesAcousticBass() {
        val preset = FactoryPresets.all.getValue("Japanese Chill Hop")
        assertFalse(FactoryPresets.isLegacy("Japanese Chill Hop"))
        assertTrue(FactoryPresets.isLegacy("Japanese Chill Hop (Legacy)"))
        assertEquals(setOf("acoustic-bass"),preset.requiredPacks())
        assertEquals(MelodyEngine.Phrase,preset.melodyEngine)
        val tracks = preset.tracks!!
        assertTrue(tracks.size <= MAX_TRACKS)
        assertEquals(TrackEvolution.Fixed,tracks.single { it.id == "koto" }.evolution)
        assertEquals("pizzicato-bass",tracks.single { it.role == TrackRole.Bass }.instrument.sample)
        val engine = CompositionEngine()
        val open = preset.copy(arrangement = ArrangementSettings(enabled = false))
        val first = engine.generate(open,engine.initial(open.seed))
        assertEquals(first,engine.generate(open,engine.initial(open.seed)))
        assertTrue(first.events.any { it.trackId == "koto" })
        assertTrue(first.events.any { it.trackId == "bass" })
        assertTrue(first.events.any { it.drum == Drum.Snare })
        assertEquals(preset,preset.validated())
    }
}
