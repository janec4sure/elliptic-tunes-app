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
        val a = developBass(config,8,"sub",notes)
        assertEquals(a,developBass(config,8,"sub",notes))
        assertEquals(notes.first(),a.first())
        assertTrue(a.zipWithNext().all { (x,y) -> x.start+x.duration <= y.start })
        assertEquals(notes,developBass(config.copy(themeIntensity = 0.0),8,"sub",notes))
    }

    @Test fun oldPresetsUseNewEngineAndKeepTheirSettings() {
        val json = Json { ignoreUnknownKeys = true }
        val old = json.decodeFromString<GenerationConfig>("""{"melodyEngine":"Legacy","variation":0.6,"periodPhrases":4,"mixing":{"enabled":true}}""").validated()
        assertEquals(MelodyEngine.Phrase,old.melodyEngine)
        assertEquals(0.6,old.themeIntensity)
        assertEquals(16,old.themePace)
        assertFalse(old.evolution.permits(EvolutionKey.BassPatternChoice))
        assertFalse(old.evolution.permits(EvolutionKey.MelodyLayer))
    }
}
