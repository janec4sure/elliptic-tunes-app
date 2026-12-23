package elliptic

import kotlin.test.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class ModernDnbTest {
    @Test fun independentFactoryPresetsAndLegacy() {
        val all = FactoryPresets.all
        assertTrue(FactoryPresets.isLegacy("Liquid DnB (Legacy)"))
        val configs = modernDnbNames.map { all.getValue(it) }
        assertEquals(4,configs.map { it.bassPattern }.distinct().size)
        assertEquals(4,configs.map { it.drumGroove }.distinct().size)
        for ((name,c) in modernDnbNames.zip(configs)) {
            assertFalse(FactoryPresets.isLegacy(name))
            assertEquals(c,c.validated())
            assertTrue(c.requiredPacks().isEmpty())
            val tracks = c.tracks!!
            assertTrue(tracks.size <= MAX_TRACKS)
            assertEquals(tracks.size,tracks.map { it.id }.distinct().size)
            assertTrue(tracks.any { it.id == "sub" && it.evolution == TrackEvolution.Fixed })
            assertTrue(tracks.any { it.id == "mid" &&
                if (name == "Neuro DnB") it.bassPattern == BassPattern.NeuroMid && it.follows == null
                else it.follows == "sub" })
            val json = Json { encodeDefaults = true }
            assertEquals(c,json.decodeFromString<GenerationConfig>(json.encodeToString(c)))
        }
    }

    @Test fun groovesAndBassRemainDeterministicAcrossCycles() {
        val engine = CompositionEngine()
        val grooves = mutableSetOf<List<Pair<Long,Drum>>>()
        val basses = mutableSetOf<List<Pair<Long,Int>>>()
        for (name in modernDnbNames) {
            val c = FactoryPresets.all.getValue(name)
            var a = engine.initial(c.seed)
            var b = engine.initial(c.seed)
            val drums = mutableListOf<Pair<Long,Drum>>()
            val bass = mutableListOf<Pair<Long,Int>>()
            repeat(40) {
                val x = engine.generate(c,a)
                val y = engine.generate(c,b)
                assertEquals(x,y)
                drums += x.events.mapNotNull { e -> e.drum?.let { e.start to it } }
                bass += x.events.filter { it.trackId == "sub" }.map { it.start to it.pitch }
                a = x.next; b = y.next
            }
            assertTrue(drums.any { it.second == Drum.Kick })
            assertTrue(drums.any { it.second == Drum.Snare })
            assertTrue(bass.isNotEmpty())
            grooves += drums; basses += bass
        }
        assertEquals(4,grooves.size)
        assertEquals(4,basses.size)
    }

    @Test fun newBassVoicesRenderFiniteDistinctAudio() {
        fun render(t: SynthTimbre): FloatArray {
            val renderer = PcmRenderer(22050,emptyMap())
            renderer.enqueue(listOf(RenderEvent(0,4000,45,0.7,Instrument(timbre = t))))
            return FloatArray(8000).also { renderer.render(it) }
        }
        val reese = render(SynthTimbre.Reese)
        val growl = render(SynthTimbre.Growl)
        assertTrue(reese.all { it.isFinite() } && growl.all { it.isFinite() })
        assertTrue(reese.any { it != 0f } && growl.any { it != 0f })
        assertFalse(reese.contentEquals(growl))
    }
}
