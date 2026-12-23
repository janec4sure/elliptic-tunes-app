package elliptic

import kotlin.test.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class DnbBreaksTest {
    @Test fun defaultsAndPersistence() {
        val all = FactoryPresets.all
        for (name in breakStyleNames) {
            val c = all.getValue(name)
            assertTrue(c.breakSettings.enabled)
            assertTrue(c.tracks!!.any { it.id == BREAK_TRACK })
        }
        val neuro = all.getValue("Neuro DnB")
        assertFalse(neuro.breakSettings.enabled)
        assertTrue(neuro.breakSettings.allowEvolution)
        assertFalse(Json.decodeFromString<GenerationConfig>("{}").breakSettings.enabled)
        val recorded = neuro.copy(breakSettings = BreakSettings(enabled = true,source = BreakSource.EatMe))
        assertEquals(setOf("break-recordings"),recorded.requiredPacks())
        val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
        assertEquals(recorded,json.decodeFromString<GenerationConfig>(json.encodeToString(recorded)))
    }

    @Test fun slicesAreDeterministicBoundedAndMuted() {
        val c = FactoryPresets.all.getValue("Jungle DnB")
        val a = breakEvents(c,3)
        assertEquals(a,breakEvents(c,3))
        assertTrue(a.isNotEmpty())
        assertTrue(a.all { e -> e.breakSlice!!.let { it.start >= 0 && it.end > it.start &&
            it.end <= 60828 && it.rate in 0.5..2.0 } })
        assertTrue(breakEvents(c.copy(breakSettings = c.breakSettings.copy(enabled = false)),3).isEmpty())
        val engine = CompositionEngine()
        val muted = c.copy(tracks = c.tracks!!.map {
            if (it.id == BREAK_TRACK) it.copy(participation = TrackParticipation.Off) else it
        })
        assertTrue(engine.generate(c,engine.initial(c.seed)).events.any { it.breakSlice != null })
        assertTrue(engine.generate(muted,engine.initial(c.seed)).events.none { it.breakSlice != null })
    }

    @Test fun stereoSliceStopsAtItsBoundsAndFades() {
        val sample = Sample(60,8000,FloatArray(1000) { 0.4f },right = FloatArray(1000) { -0.2f })
        val renderer = PcmRenderer(8000,mapOf("break" to listOf(sample)),rawOutput = true)
        val slice = BreakSlice("break",100,500,1.0,4.0,174.0)
        renderer.enqueue(listOf(RenderEvent(0,900,60,0.8,Instrument(Wave.Sine,gain = 1.0),
            bpm = 174.0,breakSlice = slice)))
        val out = FloatArray(2000)
        renderer.render(out)
        assertTrue(out.take(800).any { kotlin.math.abs(it) > 0.001f })
        assertTrue(out.drop(810).all { kotlin.math.abs(it) < 0.00001f })
        assertTrue(out.take(800).chunked(2).any { it[0] > 0 && it[1] < 0 })
        assertTrue(kotlin.math.abs(out[0]) < 0.0001f)
    }

    @Test fun evolutionRespectsPermissionAndIsRepeatable() {
        val base = FactoryPresets.all.getValue("Neuro DnB").let { it.copy(
            evolution = it.evolution.copy(enabled = true,amount = 1.0,phrasesPerChange = 1),
            breakSettings = it.breakSettings.copy(allowEvolution = true)) }
        fun run(c: GenerationConfig): List<Boolean> {
            val planner = EvolutionPlanner()
            var memory = EvolutionMemory()
            return (0 until 80).map { i ->
                val (scene,next) = planner.plan(c,i*c.phraseBars.toLong(),memory)
                memory = next
                scene.config.breakSettings.enabled
            }
        }
        assertEquals(run(base),run(base))
        assertEquals(1,run(base).distinct().size)
        assertTrue(run(base.copy(breakSettings = base.breakSettings.copy(allowEvolution = false))).none { it })
    }
}
