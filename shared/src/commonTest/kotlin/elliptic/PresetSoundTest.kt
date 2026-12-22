package elliptic

import kotlin.test.*

class PresetSoundTest {
    @Test fun factorySoundsAreValidAndGenerateMusic() {
        val engine = CompositionEngine()
        for ((name, config) in FactoryPresets.all) {
            assertEquals(config, config.validated(), name)
            for (voice in Voice.entries) {
                val instrument = config.instrument(voice)
                if (instrument.sample != null) assertNotNull(InstrumentCatalog.find(instrument.sample), name)
            }
            val segment = engine.generate(config, engine.initial(config.seed))
            assertTrue(segment.events.any { it.voice in config.enabledLayers && it.drum == null }, name)
        }
    }

    @Test fun featuredPresetsAndHousePalette() {
        assertEquals(listOf("Deep House","Liquid DnB","Japanese Chill Hop"),FactoryPresets.all.keys.take(3))
        assertFalse("Japanese Lo-Fi Hip-Hop" in FactoryPresets.all)
        val house = FactoryPresets.all.getValue("Deep House (Legacy)")
        assertEquals(SynthTimbre.DrawbarOrgan,house.melody.timbre)
        assertEquals(SynthTimbre.ElectricPiano,house.harmony.timbre)
        assertEquals(EvolutionMode.Fixed,house.evolution.rule(EvolutionKey.DrumGrooveChoice).mode)
        assertTrue(EvolutionSounds.selected(house.evolution,Voice.Melody).any { it.timbre == SynthTimbre.MutedGuitar })
    }

    @Test fun sparseAndDensePresetsUseDifferentLayers() {
        val presets = FactoryPresets.all
        assertEquals(setOf(Voice.Melody), presets.getValue("Bamboo Night").enabledLayers)
        assertEquals(setOf(Voice.Melody,Voice.Harmony), presets.getValue("Koto Dawn").enabledLayers)
        assertEquals(SynthTimbre.CloudPad, presets.getValue("Ambient").harmony.timbre)
        assertEquals("cello", presets.getValue("Cinematic").melody.sample)
        assertNotEquals(presets.getValue("Pop").harmony, presets.getValue("Deep House").harmony)
    }
}
