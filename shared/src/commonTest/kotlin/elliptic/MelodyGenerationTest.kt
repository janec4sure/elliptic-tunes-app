package elliptic

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MelodyGenerationTest {
    private val engine = CompositionEngine()

    @Test fun everyStrategyIsDeterministicAndProducesConstrainedPhrases() {
        for (algorithm in MelodyAlgorithm.entries) {
            val config = FactoryPresets.all.getValue("Deep House").copy(
                melodyAlgorithm = algorithm,
                arrangement = ArrangementSettings(enabled = false))
            var state = engine.initial(config.seed)
            repeat(16) {
                val first = engine.generate(config,state)
                assertEquals(first,engine.generate(config,state),algorithm.label)
                for (track in config.tracks.orEmpty().filter { it.role == TrackRole.Melody || it.role == TrackRole.FX }) {
                    val notes = first.events.filter { it.trackId == track.id }
                    assertTrue(notes.all { it.pitch in 0..127 && it.duration > 0 },algorithm.label)
                    assertTrue(notes.zipWithNext().all { (a,b) -> a.start+a.duration <= b.start },algorithm.label)
                }
                state = first.next
            }
        }
    }

    @Test fun algorithmSettingRoundTripsAndOldPresetsDefaultToCompatibilityMethod() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val selected = GenerationConfig(melodyAlgorithm = MelodyAlgorithm.IntervalMarkov)
        assertEquals(selected,json.decodeFromString<GenerationConfig>(json.encodeToString(selected)))
        val old = json.decodeFromString<GenerationConfig>("""{"tonic":2}""")
        assertEquals(MelodyAlgorithm.MotifWeighted,old.validated().melodyAlgorithm)
    }

    @Test fun changingAlgorithmResetsOnlyMelodyMemory() {
        val config = FactoryPresets.all.getValue("Deep House")
        val states = engine.generate(config,engine.initial(config.seed)).next.melodyStates
        val changed = config.copy(melodyAlgorithm = MelodyAlgorithm.RhythmMotif)
        assertTrue(retainedMelodyStates(config,changed,states).isEmpty())
    }
}
