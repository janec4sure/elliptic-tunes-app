package elliptic

import kotlin.test.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class DnbDrumDetailTest {
    private val detail = DnbDrumDetail(enabled = true)

    @Test fun anchorsStayTightAndDetailIsRepeatable() {
        val original = dnbPlannedDrums(42,3,0.5,3)
        val hits = detailedDnbDrums(original,42,3,3,detail)
        assertEquals(hits,detailedDnbDrums(original,42,3,3,detail))
        assertEquals(original,detailedDnbDrums(original,42,3,3,detail.copy(enabled = false)))
        assertEquals(original.filter { it.kind == Drum.Kick },hits.filter { it.kind == Drum.Kick })
        assertTrue(hits.filter { it.kind == Drum.Snare && it.sixteenths in listOf(4,12) }
            .all { it.tickOffset == 0 })
        assertTrue(hits.all { it.sixteenths*QUARTER/4+it.tickOffset in 0 until QUARTER*4 })
        assertEquals(hits.size,hits.map { it.kind to (it.sixteenths*QUARTER/4+it.tickOffset) }.distinct().size)
    }

    @Test fun fillsAndGhostsRespectControlsAndTransitions() {
        val original = dnbPlannedDrums(42,0,0.5,0)
        val dry = detailedDnbDrums(original,42,0,0,detail.copy(fills = 0.0,ghosts = 0.0))
        assertEquals(2,dry.count { it.kind == Drum.Snare })
        val transition = detailedDnbDrums(original,42,0,0,detail.copy(fills = 1.0,ghosts = 0.0),true)
        assertTrue(transition.count { it.kind == Drum.Snare } > 2)
        val ordinary = (0L until 16).map { bar ->
            detailedDnbDrums(dnbPlannedDrums(42,bar,0.5,bar),42,bar,bar,detail)
        }
        assertTrue(ordinary.flatten().any { it.tickOffset != 0 })
    }

    @Test fun factoryDefaultsAndPersistence() {
        assertTrue(FactoryPresets.all.getValue("Neuro DnB").dnbDrumDetail.enabled)
        assertFalse(FactoryPresets.all.getValue("Atmospheric Liquid DnB").dnbDrumDetail.enabled)
        assertFalse(Json.decodeFromString<GenerationConfig>("{}").dnbDrumDetail.enabled)
        val config = FactoryPresets.all.getValue("Neuro DnB").copy(dnbDrumDetail = detail)
        val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
        assertEquals(config,json.decodeFromString<GenerationConfig>(json.encodeToString(config)))
        assertEquals(1.0,detail.copy(intensity = 5.0).validated().intensity)
    }

    @Test fun manualDrumMuteSurvivesDetail() {
        val neuro = FactoryPresets.all.getValue("Neuro DnB")
        val config = neuro.copy(tracks = neuro.tracks!!.map {
            if (it.id == "snare") it.copy(participation = TrackParticipation.Off) else it
        })
        val engine = CompositionEngine()
        var state = engine.initial(config.seed)
        repeat(8) {
            val segment = engine.generate(config,state)
            assertTrue(segment.events.none { it.trackId == "snare" })
            state = segment.next
        }
    }
}
