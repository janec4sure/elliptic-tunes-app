package elliptic

import kotlin.test.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class AtmosphericLiquidTest {
    @Test fun paletteAndPackAreExplicit() {
        val c = FactoryPresets.all.getValue("Atmospheric Liquid DnB")
        assertFalse(FactoryPresets.isLegacy("Atmospheric Liquid DnB"))
        assertEquals(MAX_TRACKS,c.tracks!!.size)
        assertEquals(setOf("atmospheric-voices"),c.requiredPacks())
        val voices = c.tracks.mapNotNull { it.instrument.sample }.filter { it.startsWith("voice-") }
        assertEquals(setOf("voice-bloom","voice-velvet","voice-echo"),voices.toSet())
        val hook = c.tracks.first { it.id == "chop" }
        assertEquals("steinway-grand",hook.instrument.sample)
        assertTrue(InstrumentCatalog.find(hook.instrument.sample)!!.stereo)
        val fx = c.tracks.first { it.id == "spark" }
        assertEquals(setOf(SectionType.Build,SectionType.Return),fx.sections.filterValues { it }.keys)
        assertTrue(voices.all { InstrumentCatalog.find(it)?.pack == "atmospheric-voices" })
        assertEquals(c,Json.decodeFromString<GenerationConfig>(Json.encodeToString(c)))
        assertNotNull(PackCatalog.find("atmospheric-voices"))
    }

    @Test fun sectionsAndVoicesGenerateDeterministically() {
        val c = FactoryPresets.all.getValue("Atmospheric Liquid DnB")
        val engine = CompositionEngine()
        var state = engine.initial(c.seed)
        val heard = mutableSetOf<String>()
        repeat(32) {
            val segment = engine.generate(c,state)
            assertEquals(segment,engine.generate(c,state))
            heard += segment.events.mapNotNull { it.trackId }
            state = segment.next
        }
        assertTrue(setOf("kick","sub","chop","bloom","velvet","spark","piano","vibes").all { it in heard })
    }
}
