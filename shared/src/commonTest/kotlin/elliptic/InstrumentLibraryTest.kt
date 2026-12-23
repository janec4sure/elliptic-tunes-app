package elliptic

import kotlin.test.*

class InstrumentLibraryTest {
    @Test fun bassArticulationsAreDistinctLibrarySounds() {
        val ids = BassPatch.entries.map { patch ->
            val instrument = patch.applyTo(Instrument())
            val id = InstrumentLibrary.id(instrument)
            val entry = InstrumentLibrary.sounds.single { it.id == id }
            assertEquals(patch.label,entry.label)
            assertEquals(SoundFamily.Bass,entry.family)
            assertTrue(SoundUse.Bass in entry.uses)
            assertEquals(patch,entry.instrument.bassDesign.patch)
            val selected = Instrument(gain = 0.3,pan = -0.2).withSoundFrom(entry.instrument)
            assertEquals(patch,selected.bassDesign.patch)
            assertEquals(0.3,selected.gain)
            assertEquals(-0.2,selected.pan)
            assertTrue(EvolutionSounds.selected(EvolutionSettings(),Voice.Bass)
                .any { InstrumentLibrary.id(it) == id })
            id
        }
        assertEquals(BassPatch.entries.size,ids.distinct().size)
    }

    @Test fun retiredSoundsMigrateAndStayOutOfBrowser() {
        val piano = Instrument(sample = "piano",gain = 0.42,pan = -0.3)
        val migrated = InstrumentLibrary.migrate(piano)
        assertEquals("steinway-grand",migrated.sample)
        assertEquals(piano.gain,migrated.gain)
        assertEquals(piano.pan,migrated.pan)
        assertEquals("stereo-vibraphone",InstrumentLibrary.migrate(Instrument(sample = "vibraphone")).sample)
        assertEquals("steinway-grand",InstrumentLibrary.migrate(Instrument(timbre = SynthTimbre.DrawbarOrgan)).sample)
        assertFalse(InstrumentLibrary.sounds.any { it.id in setOf("piano","vibraphone","synth-DrawbarOrgan") })
        assertEquals(SynthTimbre.WarmBass,InstrumentLibrary.migrate(Instrument(timbre = SynthTimbre.WarmBass)).timbre)
    }

    @Test fun roleSelectionAndVelocityMetadata() {
        val bass = EvolutionSounds.selected(EvolutionSettings(),Voice.Bass)
        assertTrue(bass.isNotEmpty())
        assertTrue(bass.all { i -> InstrumentLibrary.sounds.first { it.id == InstrumentLibrary.id(i) }.uses.contains(SoundUse.Bass) })
        val piano = InstrumentCatalog.find("steinway-grand")!!
        assertEquals(18,piano.roots.size)
        assertEquals(0..49,piano.velocityBands["C4_v2"])
        assertEquals(95..127,piano.velocityBands["C4_v4"])
    }
    @Test fun rhodesPackFitsMobileBudget() {
        val patch = InstrumentCatalog.find("rk-jrhodes-clean")!!
        val pack = PackCatalog.find(patch.pack!!)!!
        assertTrue(pack.bytes < 8_000_000)
        assertTrue(patch.roots.size <= 36)
        assertEquals(3,patch.velocityBands.values.distinct().size)
    }
}
