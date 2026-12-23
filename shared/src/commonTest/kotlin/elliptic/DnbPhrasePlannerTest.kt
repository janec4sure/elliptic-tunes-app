package elliptic

import kotlin.test.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class DnbPhrasePlannerTest {
    private val engine = CompositionEngine()
    private val neuro get() = FactoryPresets.all.getValue("Neuro DnB")

    @Test fun defaultsAndPersistence() {
        assertTrue(neuro.dnbPhrasePlanner)
        assertTrue(FactoryPresets.all.filterKeys { it !in listOf("Neuro DnB") + breakStyleNames }.values.none { it.dnbPhrasePlanner })
        val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
        val off = neuro.copy(dnbPhrasePlanner = false)
        assertEquals(off,json.decodeFromString<GenerationConfig>(json.encodeToString(off)))
        assertFalse(Json.decodeFromString<GenerationConfig>("{}").dnbPhrasePlanner)
    }

    @Test fun sharedPlanCoordinatesTracksAcrossAnArc() {
        val c = neuro.copy(tracks = neuro.tracks!!.map { it.copy(participation = TrackParticipation.On) },
            phraseBars = 4)
        var a = engine.initial(c.seed)
        var b = engine.initial(c.seed)
        repeat(8) {
            val segment = engine.generate(c,a)
            assertEquals(segment,engine.generate(c,b))
            for (bar in a.bar until segment.next.bar) {
                val start = bar*QUARTER*4
                val events = segment.events.filter { it.start in start until start+QUARTER*4 }
                val kicks = events.filter { it.trackId == "kick" && it.drum == Drum.Kick }
                val snares = events.filter { it.trackId == "snare" && it.drum == Drum.Snare &&
                    it.start-start in listOf(QUARTER.toLong(),3L*QUARTER) }
                val sub = events.filter { it.trackId == "sub" }
                val mid = events.filter { it.trackId == "mid" }
                assertEquals(kicks.map { it.start },sub.map { it.start })
                assertEquals(listOf(start+QUARTER,start+3*QUARTER),snares.map { it.start })
                assertTrue(mid.isNotEmpty())
                assertTrue(mid.none { m -> sub.any { s -> m.start < s.start+s.duration && s.start < m.start+m.duration } })
            }
            a = segment.next
            b = segment.next
        }
        val bars = (0L until 16L).map { DnbPhrasePlanner.bar(c.seed,it,0.5) }
        assertTrue(bars[7].fill && bars[15].fill)
        assertEquals(2,bars.count { it.fill })
        assertTrue(bars.map { it.kicks }.distinct().size > 1)
    }

    @Test fun overridesAndUnsupportedMetersRemainSafe() {
        val tracks = neuro.tracks!!.map {
            if (it.id == "sub") it.copy(participation = TrackParticipation.Off)
            else if (it.id == "mid") it.copy(participation = TrackParticipation.On)
            else it
        }
        val c = neuro.copy(tracks = tracks)
        val events = engine.generate(c,engine.initial(c.seed)).events
        assertTrue(events.none { it.trackId == "sub" })
        assertTrue(events.any { it.trackId == "mid" })
        val odd = c.copy(meter = Meter(7,8,listOf(2,2,3)))
        assertEquals(engine.generate(odd,engine.initial(c.seed)),
            engine.generate(odd.copy(dnbPhrasePlanner = false),engine.initial(c.seed)))
        val follower = MusicTrack("double","Double",TrackRole.Bass,participation = TrackParticipation.On,
            follows = "sub",transpose = 12)
        val doubled = engine.generate(c.copy(tracks = tracks+follower),engine.initial(c.seed)).events
        assertTrue(doubled.any { it.trackId == "double" })
    }

    @Test fun developmentRestartsAtSectionBoundaries() {
        val c = neuro.copy(phraseBars = 4,
            arrangement = ArrangementSettings(automatic = false, sections = listOf(
                ArrangementSection(SectionType.Main,phrases = 1),
                ArrangementSection(SectionType.Return,phrases = 4))),
            tracks = neuro.tracks!!.map { it.copy(participation = TrackParticipation.On) })
        var state = engine.initial(c.seed)
        val first = engine.generate(c,state)
        state = first.next
        val second = engine.generate(c,state)
        fun kicks(segment: Segment, start: Long) = segment.events.filter {
            it.trackId == "kick" && it.drum == Drum.Kick &&
                it.start in start until start+4L*QUARTER
        }.map { it.start-start }
        assertEquals(kicks(first,0),kicks(second,4L*QUARTER*4))
    }

    @Test fun phraseLengthsAndFillPermission() {
        val bars = (0L until 32L).map { DnbPhrasePlanner.bar(123,it,0.5) }
        assertEquals(listOf(7,15,23,31),bars.indices.filter { bars[it].fill })
        assertTrue(bars.all { it.kicks.first() == 0 })
        assertTrue((0L until 32L).none { DnbPhrasePlanner.bar(123,it,0.0).fill })
        assertEquals(bars,(0L until 32L).map { DnbPhrasePlanner.bar(123,it,0.5) })
    }

    @Test fun evolutionKeepsPlannerAndManualMute() {
        val c = neuro.copy(tracks = neuro.tracks!!.map {
            if (it.id == "mid") it.copy(participation = TrackParticipation.Off) else it
        })
        val planner = EvolutionPlanner()
        var memory = EvolutionMemory()
        var state = engine.initial(c.seed)
        repeat(20) {
            val (scene,nextMemory) = planner.plan(c,state.bar,memory)
            assertTrue(scene.config.dnbPhrasePlanner)
            val segment = engine.generate(scene.config,state)
            assertTrue(segment.events.none { it.trackId == "mid" })
            state = segment.next
            memory = nextMemory
        }
    }
}
