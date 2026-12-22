package elliptic

import kotlin.test.*
import kotlinx.serialization.json.Json

class EvolutionTest {
    @Test fun plansAreReproducibleAndDoNotMutateThePreset() {
        val preset = FactoryPresets.all.getValue("Pop")
        val base = preset.copy(evolution = preset.evolution.copy(rules = preset.evolution.rules +
            (EvolutionKey.Tempo to EvolutionRule(EvolutionMode.Evolving))))
        val original = Json.encodeToString(GenerationConfig.serializer(),base)
        fun run(): List<EvolutionScene> {
            val planner = EvolutionPlanner()
            var memory = EvolutionMemory()
            return (0L..2000L step base.phraseBars.toLong()).map { bar ->
                val (scene,next) = planner.plan(base,bar,memory)
                memory = next
                scene
            }
        }
        val scenes = run()
        assertEquals(scenes,run())
        assertTrue(scenes.map { it.config.bpm }.distinct().size > 1)
        assertEquals(original,Json.encodeToString(GenerationConfig.serializer(),base))
    }

    @Test fun requestedEvolutionCanAdvanceBeforeCadence() {
        val base = GenerationConfig()
        val planner = EvolutionPlanner()
        val (first,memory) = planner.plan(base,0,EvolutionMemory())
        val (held,_) = planner.plan(base,base.phraseBars.toLong(),memory)
        val (rolled,_) = planner.plan(base,base.phraseBars.toLong(),memory,requested = true)
        assertEquals(first,held)
        assertNotEquals(first.name,rolled.name)
    }

    @Test fun evolutionHoldsScenesAcrossPhrases() {
        val base = GenerationConfig()
        val planner = EvolutionPlanner()
        val (first,memory) = planner.plan(base,0,EvolutionMemory())
        assertEquals(base,first.config)
        val cadence = base.phraseBars * base.evolution.phrasesPerChange
        for (bar in base.phraseBars until cadence step base.phraseBars) {
            val (held,_) = planner.plan(base,bar.toLong(),memory)
            assertEquals(first,held)
        }
        val (next,_) = planner.plan(base,cadence.toLong(),memory)
        assertNotEquals(first.config,next.config)
    }

    @Test fun fixedGroupsMutedLayersAndZeroEffectsStayProtected() {
        val base = GenerationConfig(bpm = 100,drumGroove = DrumGroove.Backbeat,
            enabledLayers = setOf(Voice.Melody),drumsEnabled = false,
            melody = Instrument(gain = 0.6,effects = Effects(echo = 0.0)),
            evolution = EvolutionSettings(fixedGroups = setOf(EvolutionGroup.Tempo),
                rules = mapOf(EvolutionKey.Density to EvolutionRule(EvolutionMode.Fixed))))
        var memory = EvolutionMemory()
        for (bar in 0L..60L step base.phraseBars.toLong()) {
            val (scene,next) = EvolutionPlanner().plan(base,bar,memory)
            memory = next
            assertEquals(base.bpm,scene.config.bpm)
            assertEquals(base.density,scene.config.density)
            assertEquals(base.enabledLayers,scene.config.enabledLayers)
            assertFalse(scene.config.drumsEnabled)
            assertEquals(0.0,scene.config.melody.effects.echo)
        }
        assertEquals(1.0,GenerationConfig().drumLevels[Drum.Kick] ?: 1.0)
    }

    @Test fun optedInZeroCanActivateAndReturnToZero() {
        val base = GenerationConfig(melody = Instrument(effects = Effects(echo = 0.0)),
            evolution = EvolutionSettings(rules = mapOf(EvolutionKey.MelodyEcho to
                EvolutionRule(low = 0.0,high = 0.7,allowInactive = true))))
        val values = (0L..400L step base.phraseBars.toLong()).map {
            EvolutionPlanner().plan(base,it,EvolutionMemory()).first.config.melody.effects.echo
        }
        assertTrue(values.any { it == 0.0 })
        assertTrue(values.any { it > 0.0 })
    }

    @Test fun instrumentSetsAndPermissionsRoundTrip() {
        val set = InstrumentSet("Keys",listOf(Instrument(sample = "piano"),Instrument(sample = "harp")))
        val base = GenerationConfig(evolution = EvolutionSettings(melodySets = listOf(set),melodySet = "Keys",
            rules = mapOf(EvolutionKey.MelodyEcho to EvolutionRule(allowInactive = true))))
        val json = Json.encodeToString(GenerationConfig.serializer(),base)
        assertEquals(base,Json.decodeFromString(GenerationConfig.serializer(),json))
        assertEquals(set.sounds.map(InstrumentLibrary::migrate),EvolutionSounds.selected(base.evolution,Voice.Melody))
        Voice.entries.forEach { assertTrue(EvolutionSounds.curated(it).isNotEmpty()) }
    }

    @Test fun rampClockIsInvertibleAcrossAndBeyondTheRamp() {
        val clock = ScoreClock(400,3840,88200.0,3840,80000.0,15360)
        for (tick in 0L..25000L step 117) {
            assertEquals(tick.toDouble(),clock.tickAt(clock.frameAt(tick)),0.00001)
        }
    }
}
