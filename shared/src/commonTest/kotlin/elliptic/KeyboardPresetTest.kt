package elliptic

import kotlin.test.*

class KeyboardPresetTest {
    @Test fun keyboardVariationsUseNewPacksAndKeepTheirHooks() {
        for (name in keyboardPresetNames) {
            val preset = FactoryPresets.all.getValue(name)
            assertFalse(FactoryPresets.isLegacy(name))
            assertEquals(setOf("rk-keys","organ-keys"),preset.requiredPacks())
            val tracks = preset.tracks!!
            val rhodes = tracks.single { it.instrument.sample == "rk-jrhodes-clean" }
            assertEquals(TrackEvolution.Fixed,rhodes.evolution)
            assertTrue(tracks.any { it.instrument.sample == "pipe-organ-quiet" })
            assertTrue(tracks.any { it.role == TrackRole.Drums })
            val engine = CompositionEngine()
            val open = preset.copy(arrangement = ArrangementSettings(enabled = false))
            val first = engine.generate(open,engine.initial(open.seed))
            assertTrue(first.events.any { it.trackId == rhodes.id })
        }
    }
}
