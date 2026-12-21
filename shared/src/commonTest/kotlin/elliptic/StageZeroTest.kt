package elliptic

import kotlin.test.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class StageZeroTest {
    private val engine = CompositionEngine()

    @Test fun drumPartsShareTimingWhenOtherPartsAreMuted() {
        val base = FactoryPresets.all.getValue("Liquid DnB").copy(arrangement = ArrangementSettings(enabled = false))
        fun events(c: GenerationConfig) = engine.generate(c,engine.initial(c.seed)).events.filter { it.drum != null }
        val full = events(base)
        assertTrue(full.any { it.trackId == "kick" })
        assertTrue(full.any { it.trackId == "snare" })
        val muted = base.copy(tracks = base.tracks!!.map {
            if (it.id == "hats") it.copy(participation = TrackParticipation.Off) else it
        })
        assertEquals(full.filterNot { it.trackId == "hats" },events(muted))
        assertTrue(full.filter { it.trackId == "kick" }.all { it.drum == Drum.Kick })
    }

    @Test fun permissionsResolveInOrderAndSurviveSerialization() {
        val key = EvolutionKey.BassGain
        val track = MusicTrack("sub","Sub",TrackRole.Bass,
            evolutionRules = mapOf(key to EvolutionRule(EvolutionMode.Fixed)))
        val settings = EvolutionSettings(roleRules = mapOf(TrackRole.Bass to
            mapOf(key to EvolutionRule(EvolutionMode.Off))))
        assertEquals(EvolutionMode.Fixed,settings.forTrack(track).rule(key).mode)
        assertEquals(EvolutionMode.Off,settings.forTrack(track.copy(evolutionRules = emptyMap())).rule(key).mode)
        val json = Json { encodeDefaults = true }
        val c = GenerationConfig(tracks = listOf(track),evolution = settings)
        assertEquals(c,json.decodeFromString<GenerationConfig>(json.encodeToString(c)))
    }

    @Test fun fixedTrackDoesNotEvolve() {
        val track = MusicTrack("sub","Sub",TrackRole.Bass,Instrument(gain = 0.7),
            evolutionRules = listOf(EvolutionKey.BassGain,EvolutionKey.BassPan,
                EvolutionKey.BassCutoff,EvolutionKey.BassSound).associateWith { EvolutionRule(EvolutionMode.Fixed) })
        val c = GenerationConfig(tracks = listOf(track),evolution = EvolutionSettings(amount = 1.0))
        for (phrase in 1L..40L) assertEquals(listOf(track),evolveTracks(c,phrase,listOf(track)))
    }

    @Test fun legacyMigrationAndWetReturns() {
        val migrated = GenerationConfig().migrateTrackMix()
        assertEquals(4,migrated.tracks!!.size)
        assertTrue(migrated.tracks!!.first { it.role == TrackRole.Melody }.delaySend > 0)
        assertEquals(0.0,migrated.tracks!!.first { it.role == TrackRole.Bass }.reverbSend)
        val wet = LayerEffects(8000,wetOnly = true)
        wet.inputL = 1.0; wet.inputR = 1.0; wet.process()
        assertEquals(0.0,wet.outputL)
        wet.settings = Effects(echo = 1.0,delayMs = 40.0,feedback = 0.3)
        var peak = 0.0
        repeat(2000) { i ->
            wet.inputL = if (i == 0) 1.0 else 0.0
            wet.process()
            peak = maxOf(peak,kotlin.math.abs(wet.outputL))
        }
        assertTrue(peak > 0.5)
    }

    @Test fun roleFadesAreMusicalAndBounded() {
        assertTrue(roleFadeFrames(44100,TrackRole.Drums,120) < roleFadeFrames(44100,TrackRole.Bass,120))
        assertTrue(roleFadeFrames(44100,TrackRole.Bass,120) < roleFadeFrames(44100,TrackRole.Harmony,120))
        assertTrue(roleFadeFrames(44100,TrackRole.Harmony,120) < roleFadeFrames(44100,TrackRole.Atmosphere,120))
    }
}
