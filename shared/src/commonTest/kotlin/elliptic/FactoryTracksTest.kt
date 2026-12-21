package elliptic

import kotlin.test.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class FactoryTracksTest {
    @Test fun everyFactoryPresetHasPlayableDistinctParts() {
        val engine = CompositionEngine()
        for ((name,c) in FactoryPresets.all) {
            val tracks = c.tracks ?: error("$name has no tracks")
            assertTrue(tracks.size >= 4,"$name has too few tracks")
            assertEquals(tracks.size,tracks.map { it.id }.distinct().size,name)
            assertTrue(tracks.size <= MAX_TRACKS,name)
            tracks.forEach { t ->
                assertTrue(t.instrument.sample == null || InstrumentCatalog.find(t.instrument.sample) != null,name)
            }
            val open = c.copy(arrangement = ArrangementSettings(enabled = false))
            val first = engine.generate(open,engine.initial(c.seed))
            assertEquals(first,engine.generate(open,engine.initial(c.seed)),name)
            val ids = first.events.mapNotNull { it.trackId }.toSet()
            assertTrue(ids.size >= 3,"$name has too few sounding tracks: $ids")
            val json = Json { encodeDefaults = true }
            assertEquals(c,json.decodeFromString<GenerationConfig>(json.encodeToString(c)),name)
        }
    }

    @Test fun sparsePresetsStayDrumlessAndGroovesCanBeMutedIndependently() {
        for (name in listOf("Ambient","Reflective","Cinematic","Koto Dawn","Bamboo Night")) {
            assertTrue(FactoryPresets.all.getValue(name).tracks!!.none { it.role == TrackRole.Drums },name)
        }
        val engine = CompositionEngine()
        val c = FactoryPresets.all.getValue("Deep House").copy(arrangement = ArrangementSettings(enabled = false))
        val events = engine.generate(c,engine.initial(c.seed)).events
        val muted = c.copy(tracks = c.tracks!!.map { if (it.id == "hats") it.copy(participation = TrackParticipation.Off) else it })
        assertEquals(events.filterNot { it.trackId == "hats" },engine.generate(muted,engine.initial(c.seed)).events)
    }
}
