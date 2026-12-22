package elliptic

import kotlin.test.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class StageZeroTest {
    private val engine = CompositionEngine()

    @Test fun drumPartsShareTimingWhenOtherPartsAreMuted() {
        val base = FactoryPresets.all.getValue("Liquid DnB (Legacy)").copy(arrangement = ArrangementSettings(enabled = false))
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
                EvolutionKey.BassCutoff,EvolutionKey.BassSound,EvolutionKey.EqLow,
                EvolutionKey.EqMid,EvolutionKey.EqHigh).associateWith { EvolutionRule(EvolutionMode.Fixed) })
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
    @Test fun trackMuteAndInactiveOptInAreAppliedToEffectiveScenes() {
        val gain = EvolutionKey.BassGain
        val track = MusicTrack("sub","Sub",TrackRole.Bass,Instrument(gain = 0.7),
            evolutionRules = mapOf(gain to EvolutionRule(EvolutionMode.Off)))
        val base = GenerationConfig(tracks = listOf(track))
        val (scene,_) = EvolutionPlanner().plan(base,0, EvolutionMemory())
        assertEquals(0.0,scene.config.tracks!!.first().instrument.gain)
        assertEquals(0.7,base.tracks!!.first().instrument.gain)

        val rules = listOf(EvolutionKey.BassPan,EvolutionKey.BassCutoff,EvolutionKey.BassSound)
            .associateWith { EvolutionRule(EvolutionMode.Fixed) } +
            (gain to EvolutionRule(allowInactive = true,low = 0.0,high = 0.6))
        val silent = track.copy(instrument = track.instrument.copy(gain = 0.0),evolutionRules = rules)
        val c = base.copy(tracks = listOf(silent),evolution = EvolutionSettings(amount = 1.0))
        val gains = (1L..80L).map { evolveTracks(c,it,listOf(silent))!!.first().instrument.gain }
        assertTrue(gains.any { it > 0.0 })
        assertTrue(gains.all { it in 0.0..0.6 })
        assertEquals(0.0,c.tracks!!.first().instrument.gain)
        val noOptIn = c.copy(tracks = listOf(silent.copy(evolutionRules = rules+(gain to EvolutionRule()))))
        assertEquals(0.0,evolveTracks(noOptIn,12,listOf(silent))!!.first().instrument.gain)
    }

    @Test fun trackEffectsRespectOverridesAndInactivePermissions() {
        val track = MusicTrack("sub","Sub",TrackRole.Bass,Instrument(gain = 0.7,
            effects = Effects(reverb = 0.3)))
        val fixed = listOf(EvolutionKey.BassGain,EvolutionKey.BassPan,EvolutionKey.BassCutoff,
            EvolutionKey.BassSound,EvolutionKey.BassEcho,EvolutionKey.BassDelay,EvolutionKey.BassFeedback,
            EvolutionKey.BassRoom).associateWith { EvolutionRule(EvolutionMode.Fixed) }
        val c = GenerationConfig(tracks = listOf(track.copy(evolutionRules = fixed)),
            evolution = EvolutionSettings(amount = 1.0))
        val reverbs = (1L..30L).map { evolveTracks(c,it,c.tracks)!!.first().instrument.effects.reverb }
        assertTrue(reverbs.any { it != 0.3 })
        val muted = c.copy(tracks = listOf(track.copy(evolutionRules = fixed+
            (EvolutionKey.BassReverb to EvolutionRule(EvolutionMode.Off)))))
        val (scene,_) = EvolutionPlanner().plan(muted,0,EvolutionMemory())
        assertEquals(0.0,scene.config.tracks!!.first().instrument.effects.reverb)
        val dry = c.copy(tracks = listOf(track.copy(instrument = track.instrument.copy(effects = Effects()),
            evolutionRules = fixed)))
        assertTrue((1L..30L).all { evolveTracks(dry,it,dry.tracks)!!.first().instrument.effects.reverb == 0.0 })
    }

    @Test fun danglingDoublingReferencesAreRemovedAfterTrackLimit() {
        val tracks = List(MAX_TRACKS+1) { MusicTrack("t$it","Track $it",TrackRole.Melody) }.toMutableList()
        tracks[0] = tracks[0].copy(follows = "t$MAX_TRACKS")
        val c = GenerationConfig(tracks = tracks).validated()
        assertNull(c.tracks!!.first().follows)
        assertEquals(MAX_TRACKS,c.tracks!!.size)
    }

    @Test fun presetFilesMigrateOldAndPreserveNewMixes() {
        PresetFiles.clear(); PresetFiles.dismissError()
        PresetFiles.receive("""{"format":"elliptic-tunes-preset","version":1,"name":"Old","config":{"bpm":91}}""")
        val old = PresetFiles.pending.value!!.config
        assertEquals(91,old.bpm)
        assertEquals(4,old.tracks!!.size)
        val custom = old.copy(tracks = old.tracks!!.map { it.copy(reverbSend = 0.0,delaySend = 0.0) })
        PresetFiles.receive(PresetFiles.encode("New",custom))
        assertEquals(custom,PresetFiles.pending.value!!.config)
        PresetFiles.clear()
    }

    @Test fun roleBusGainAlsoControlsNewSendInput() {
        val sound = Instrument(Wave.Sine,gain = 0.8)
        val track = MusicTrack("sub","Sub",TrackRole.Bass,sound,delaySend = 1.0)
        val c = GenerationConfig(tracks = listOf(track),
            trackMix = TrackMixSettings(roleGains = mapOf(TrackRole.Bass to 0.0)))
        val renderer = PcmRenderer(8000,emptyMap())
        renderer.scheduleScene(0,c,emptySet())
        renderer.enqueue(listOf(RenderEvent(8000,800,60,0.8,sound,layer = Voice.Bass,trackId = "sub")))
        val warm = FloatArray(16000)
        renderer.render(warm)
        val out = FloatArray(12000)
        renderer.render(out)
        assertTrue(out.all { kotlin.math.abs(it) < 0.0001f })
    }

    @Test fun sectionMuteFadesSustainedNotesAndRapidRemovalStaysFinite() {
        val sound = Instrument(Wave.Sine,gain = 0.7)
        val track = MusicTrack("pad","Pad",TrackRole.Harmony,sound,participation = TrackParticipation.On)
        val c = GenerationConfig(tracks = listOf(track))
        val renderer = PcmRenderer(8000,emptyMap())
        renderer.scheduleScene(0,c,emptySet())
        renderer.enqueue(listOf(RenderEvent(0,16000,60,0.8,sound,layer = Voice.Harmony,trackId = "pad")))
        renderer.render(FloatArray(1024))
        renderer.scheduleScene(renderer.frame,c.copy(tracks = listOf(track.copy(participation = TrackParticipation.Off))),emptySet())
        val out = FloatArray(16000)
        renderer.render(out)
        assertTrue(out.take(1000).any { kotlin.math.abs(it) > 0.001f })
        assertTrue(out.takeLast(1000).all { kotlin.math.abs(it) < 0.0001f })
        repeat(20) { n ->
            val id = "part-$n"
            val next = c.copy(tracks = listOf(track.copy(id = id,instrument = sound.copy(effects = Effects(reverb = 0.3)))))
            renderer.scheduleScene(renderer.frame,next,emptySet())
            renderer.enqueue(listOf(RenderEvent(renderer.frame,300,60,0.8,sound,trackId = id)))
            val block = FloatArray(256)
            renderer.render(block)
            assertTrue(block.all { it.isFinite() && it in -1f..1f })
        }
    }

}
