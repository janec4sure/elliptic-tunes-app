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

    @Test fun sparseAndDensePresetsUseDifferentLayers() {
        val presets = FactoryPresets.all
        assertEquals(setOf(Voice.Melody), presets.getValue("Bamboo Night").enabledLayers)
        assertEquals(setOf(Voice.Melody,Voice.Harmony), presets.getValue("Koto Dawn").enabledLayers)
        assertEquals(SynthTimbre.CloudPad, presets.getValue("Ambient").harmony.timbre)
        assertEquals("cello", presets.getValue("Cinematic").melody.sample)
        assertNotEquals(presets.getValue("Pop").harmony, presets.getValue("Deep House").harmony)
    }
}
