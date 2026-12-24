package elliptic

import kotlinx.serialization.json.Json
import kotlin.test.*

class ThemeDevelopmentTest {
    private val engine = CompositionEngine()

    @Test fun melodyDevelopsPastOldFourPhraseLimit() {
        val config = GenerationConfig(themePace = 8, themeIntensity = 0.5,
            arrangement = ArrangementSettings(enabled = false))
        var state = engine.initial(config.seed)
        val first = engine.generate(config,state)
        val motif = first.next.melodyStates.getValue("melody").motif
        state = first.next
        repeat(4) { state = engine.generate(config,state).next }
        assertEquals(motif,state.melodyStates.getValue("melody").motif)
        repeat(16) { state = engine.generate(config,state).next }
        assertTrue(state.melodyStates.getValue("melody").generation >= 1)
    }

    @Test fun bassDevelopmentIsDeterministicAndKeepsBarAnchors() {
        val config = GenerationConfig(themeIntensity = 1.0,themePace = 2)
        val notes = (0 until 8).map { ScoreEvent(Voice.Bass,36,it*QUARTER.toLong(),QUARTER,0.8) }
        val a = renderBassArticulation(config,8,"sub",notes)
        assertEquals(a,renderBassArticulation(config,8,"sub",notes))
        assertEquals(notes.first(),a.first())
        assertTrue(a.zipWithNext().all { (x,y) -> x.start+x.duration <= y.start })
        assertEquals(notes,renderBassArticulation(config.copy(themeIntensity = 0.0),8,"sub",notes))
    }

    @Test fun oldPresetsUseNewEngineAndKeepTheirSettings() {
        val json = Json { ignoreUnknownKeys = true }
        val old = json.decodeFromString<GenerationConfig>("""{"melodyEngine":"Legacy","variation":0.6,"periodPhrases":4,"mixing":{"enabled":true}}""").validated()
        assertEquals(0.6,old.themeIntensity)
        assertEquals(16,old.themePace)
        assertFalse(old.evolution.permits(EvolutionKey.BassPatternChoice))
        assertFalse(old.evolution.permits(EvolutionKey.MelodyLayer))
    }
}

class ThemeCycleTest {
    @Test fun boundedHistoryRecallsEarlierMaterial() {
        var cycle = ThemeCycle<Int>()
        var serial = 0
        val selections = mutableListOf<List<Int>>()
        repeat(12) {
            cycle = ThemeDevelopment.advance(cycle,1,1.0,compatible = { true },create = { listOf(++serial) })
            selections += cycle.current
            assertTrue(cycle.history.size <= 4)
        }
        assertEquals(listOf(1),selections[3])
        assertTrue(selections.distinct().size > 3)
    }

    @Test fun incompatibleHarmonyCannotRecallStaleNotes() {
        val old = ThemeCycle(listOf(1),listOf(listOf(2)),age = 5,generation = 2)
        val next = ThemeDevelopment.advance(old,2,1.0,compatible = { 3 in it },create = { listOf(3) })
        assertEquals(listOf(3),next.current)
        assertTrue(next.history.size <= 4)
    }

    @Test fun pitchedTracksHaveIndependentBoundedHistories() {
        val engine = CompositionEngine()
        val config = FactoryPresets.all.getValue("Neuro DnB").copy(themePace = 2,themeIntensity = 1.0)
        var state = engine.initial(config.seed)
        val roles = config.tracks!!.filter { it.role in setOf(TrackRole.Bass,TrackRole.Harmony,TrackRole.Atmosphere) && it.follows == null }
        var sawThemes = false
        repeat(24) {
            val segment = engine.generate(config,state)
            assertEquals(segment,engine.generate(config,state))
            state = segment.next
            sawThemes = sawThemes || state.roleThemes.values.any { it.history.isNotEmpty() }
            assertTrue(state.roleThemes.values.all { it.history.size <= 4 })
            assertTrue(state.roleThemes.keys.all { id -> roles.any { it.id == id } })
        }
        assertTrue(sawThemes)
        assertTrue(engine.initial(config.seed).roleThemes.isEmpty())
    }
}

class RoleMaterialBoundaryTest {
    @Test fun roleMemoryContainsUnshapedMaterialAndRejectsChangedChords() {
        val c = GenerationConfig(themeIntensity = 1.0, themePace = 8)
        val chords = listOf(0L to 0)
        val notes = listOf(ScoreEvent(Voice.Harmony,57,0L,QUARTER,0.8))
        val (first, memory) = developRoleTheme(c,0,chords,notes,null,"pad")
        assertEquals(notes,first)
        val nextStart = c.phraseBars.toLong()*c.meter.ticks
        val quieter = listOf(notes.first().copy(start = nextStart,velocity = 0.3))
        val (recalled, _) = developRoleTheme(c, c.phraseBars.toLong(),listOf(nextStart to 0),quieter,memory,"pad")
        assertEquals(0.8,recalled.first().velocity)
        assertEquals(nextStart,recalled.first().start)
        val changed = c.copy(chordQuality = ChordQuality.Major)
        val (replacement, _) = developRoleTheme(changed,c.phraseBars.toLong(),listOf(nextStart to 0),quieter,memory,"pad")
        assertEquals(0.3,replacement.first().velocity)
    }

    @Test fun harmonyEditsInvalidateMelodyAndRoleMemory() {
        val c = GenerationConfig()
        val edited = c.copy(chordQuality = ChordQuality.Major7)
        val melodies = mapOf("melody" to MelodyMemory(1u))
        val roles = mapOf("pad" to ThemeCycle<Int>())
        assertTrue(retainedMelodyStates(c,edited,melodies).isEmpty())
        val roleStates = roles.mapValues { ThemeCycle<ThemeEvent>() }
        assertTrue(retainedRoleThemes(c,edited,roleStates).isEmpty())
    }
}
