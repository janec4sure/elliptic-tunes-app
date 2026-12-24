package elliptic

import kotlin.test.*
import kotlinx.serialization.json.Json

class EvolutionTest {
    @Test fun plansAreReproducibleAndDoNotMutateThePreset() {
        val base = FactoryPresets.all.getValue("Deep House")
        val original = Json.encodeToString(GenerationConfig.serializer(),base)
        fun run(): List<EvolutionScene> {
            val planner = EvolutionPlanner()
            var memory = EvolutionMemory()
            return (0L..base.arrangement.timeline().sumOf { it.phrases }.toLong()*base.phraseBars*2 step base.phraseBars.toLong()).map { bar ->
                val (scene,next) = planner.plan(base,bar,memory)
                memory = next
                scene
            }
        }
        val scenes = run()
        assertEquals(scenes,run())
        assertTrue(scenes.any { it.handoffTrackId != null })
        assertEquals(original,Json.encodeToString(GenerationConfig.serializer(),base))
    }

    @Test fun requestedEvolutionCanAdvanceBeforeCadence() {
        val base = GenerationConfig(tracks = listOf(MusicTrack("lead","Lead",TrackRole.Melody,
            Instrument(Wave.Saw,gain = 0.5),evolutionRules = mapOf(EvolutionKey.MelodyPan to
                EvolutionRule(EvolutionMode.Evolving)))))
        val planner = EvolutionPlanner()
        val (first,memory) = planner.plan(base,0,EvolutionMemory())
        val (rolled,next) = planner.plan(base,base.phraseBars.toLong(),memory,requested = true)
        assertEquals(first.config.tracks,rolled.config.tracks)
        assertNotNull(next.pendingTracks)
    }

    @Test fun evolutionHoldsScenesAcrossPhrases() {
        val base = GenerationConfig(phraseBars = 1,tracks = listOf(MusicTrack("lead","Lead",TrackRole.Melody,
            Instrument(Wave.Saw,gain = 0.5,pan = 0.3),evolutionRules = mapOf(EvolutionKey.MelodyPan to
                EvolutionRule(EvolutionMode.Evolving)))),arrangement = ArrangementSettings(automatic = false,
                sections = listOf(ArrangementSection(SectionType.Main,2),ArrangementSection(SectionType.Return,2))))
        val planner = EvolutionPlanner()
        val (first,memory) = planner.plan(base,0,EvolutionMemory())
        val (_,prepared) = planner.plan(base,1,memory)
        val (next,_) = planner.plan(base,2,prepared)
        assertNull(first.handoffTrackId)
        assertNotNull(next.handoffTrackId)
    }

    @Test fun fixedGroupsMutedLayersAndZeroEffectsStayProtected() {
        val track = MusicTrack("lead","Lead",TrackRole.Melody,Instrument(gain = 0.6,
            effects = Effects(echo = 0.0)),evolutionRules = mapOf(EvolutionKey.MelodyGain to
                EvolutionRule(EvolutionMode.Fixed)))
        val base = GenerationConfig(tracks = listOf(track),evolution = EvolutionSettings(amount = 1.0))
        val (scene,_) = EvolutionPlanner().plan(base,0,EvolutionMemory())
        assertEquals(track,scene.config.tracks!!.single())
        assertEquals(1.0,GenerationConfig().drumLevels[Drum.Kick] ?: 1.0)
    }

    @Test fun optedInZeroCanActivateAndReturnToZero() {
        val track = MusicTrack("lead","Lead",TrackRole.Melody,Instrument(gain = 0.0),
            evolutionRules = mapOf(EvolutionKey.MelodyGain to EvolutionRule(low = 0.0,high = 0.7,allowInactive = true),
                EvolutionKey.MelodyPan to EvolutionRule(EvolutionMode.Fixed),
                EvolutionKey.MelodyCutoff to EvolutionRule(EvolutionMode.Fixed),
                EvolutionKey.MelodySound to EvolutionRule(EvolutionMode.Fixed)))
        val base = GenerationConfig(tracks = listOf(track),evolution = EvolutionSettings(amount = 1.0))
        val values = (1L..80L).map { evolveTracks(base,it,listOf(track))!!.single().instrument.gain }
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

    @Test fun trackSuccessorWaitsForReturnAndHandsOffOnlyAtItsBoundary() {
        val track = MusicTrack("lead","Lead",TrackRole.Melody,
            Instrument(Wave.Saw,gain = 0.5,pan = 0.3),evolution = TrackEvolution.Evolving)
        val base = GenerationConfig(phraseBars = 1,tracks = listOf(track),
            arrangement = ArrangementSettings(automatic = false,sections = listOf(
                ArrangementSection(SectionType.Main,2),ArrangementSection(SectionType.Return,3))),
            evolution = EvolutionSettings(amount = 1.0,rules = mapOf(
                EvolutionKey.MelodyPan to EvolutionRule(EvolutionMode.Evolving))))
        val planner = EvolutionPlanner()
        val (first,m1) = planner.plan(base,0,EvolutionMemory())
        val (prepared,m2) = planner.plan(base,1,m1)
        assertNull(first.handoffTrackId)
        assertNull(prepared.handoffTrackId)
        assertEquals(track,prepared.config.tracks!!.single())
        val (handoff,m3) = planner.plan(base,2,m2)
        assertEquals(track.id,handoff.handoffTrackId)
        assertNotEquals(track, handoff.config.tracks!!.single())
        val (held,_) = planner.plan(base,3,m3)
        assertNull(held.handoffTrackId)
        assertEquals(handoff.config.tracks,held.config.tracks)
    }

    @Test fun rampClockIsInvertibleAcrossAndBeyondTheRamp() {
        val clock = ScoreClock(400,3840,88200.0,3840,80000.0,15360)
        for (tick in 0L..25000L step 117) {
            assertEquals(tick.toDouble(),clock.tickAt(clock.frameAt(tick)),0.00001)
        }
    }
}
