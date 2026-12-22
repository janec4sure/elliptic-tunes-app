package elliptic

import kotlin.test.*

class DrumVoicingTest {
    @Test fun profilesHaveDistinctBalancesAndSelectiveEffects() {
        val base = GenerationConfig()
        val house = base.withDrumVoicing(DrumGroove.DeepHouse)
        val lofi = base.withDrumVoicing(DrumGroove.ChillHop)
        assertTrue(lofi.drumTone < house.drumTone)
        assertTrue(lofi.drumLevels.getValue(Drum.ClosedHat) < 0.5)
        assertTrue(Drum.Snare in lofi.drumPartEffects)
        assertFalse(Drum.Kick in lofi.drumPartEffects)
        for (groove in DrumGroove.entries.filter { it != DrumGroove.Off }) {
            val voiced = base.withDrumVoicing(groove)
            assertEquals(Drum.entries.toSet(), voiced.drumLevels.keys)
            assertEquals(voiced, voiced.validated())
        }
    }

    @Test fun houseKeepsFourOnFloorAndBackbeat() {
        val engine = CompositionEngine()
        val config = GenerationConfig(drumLevel = 1.0).withDrumVoicing(DrumGroove.DeepHouse)
        val events = engine.generate(config.copy(arrangement = ArrangementSettings(enabled = false)), engine.initial(42)).events.filter { it.drum != null }
        assertEquals(listOf(0L, 960L, 1920L, 2880L),
            events.filter { it.drum == Drum.Kick && it.start < 3840 }.map { it.start })
        assertEquals(listOf(960L, 2880L),
            events.filter { it.drum == Drum.Clap && it.start < 3840 }.map { it.start })
    }

    @Test fun liquidDnbKeepsTheBackbeatAndSubWithinBars() {
        val engine = CompositionEngine()
        val preset = FactoryPresets.all.getValue("Liquid DnB (Legacy)")
        assertEquals(174,preset.bpm)
        val events = engine.generate(preset.copy(arrangement = ArrangementSettings(enabled = false)),engine.initial(preset.seed)).events
        val bar = preset.meter.ticks
        assertTrue(events.all { it.start % bar + it.duration <= bar })
        val snares = events.filter { it.drum == Drum.Snare }.map { it.start % bar }.toSet()
        assertTrue(960L in snares && 2880L in snares)
        assertTrue(events.any { it.voice == Voice.Bass && it.drum == null })
    }

    @Test fun groovesStayInsideOddBars() {
        val engine = CompositionEngine()
        for (groove in DrumGroove.entries) {
            val c = GenerationConfig(meter = Meter(7,8,listOf(2,2,3))).withDrumVoicing(groove)
            val events = engine.generate(c,engine.initial(42)).events.filter { it.drum != null }
            assertTrue(events.all { it.start % c.meter.ticks + it.duration <= c.meter.ticks })
        }
    }
}
