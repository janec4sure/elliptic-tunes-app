package elliptic

import kotlin.test.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class TracksTest {
    @Test fun sectionParticipationOverridesRoundTrip() {
        val track = MusicTrack("a","A",TrackRole.Bass)
        assertEquals(TrackParticipation.Auto,track.sectionParticipation(SectionType.Intro))
        val edited = track.withSectionParticipation(SectionType.Intro,TrackParticipation.On)
            .withSectionParticipation(SectionType.Drop,TrackParticipation.Off)
        assertTrue(edited.participates(ArrangementSection(type = SectionType.Intro),true))
        assertFalse(edited.participates(ArrangementSection(type = SectionType.Drop),true))
        val reset = edited.withSectionParticipation(SectionType.Intro,TrackParticipation.Auto)
        assertFalse(SectionType.Intro in reset.sections)
        assertEquals(TrackParticipation.Off,reset.sectionParticipation(SectionType.Drop))
    }
    @Test fun evolutionEditsLeaveScheduledAudioIntact() {
        val base = FactoryPresets.all.getValue("Deep House")
        val edited = base.copy(evolution = base.evolution.copy(enabled = false,amount = 0.7),
            tracks = base.tracks!!.map { it.copy(evolution = TrackEvolution.Fixed,
                evolutionRules = mapOf(EvolutionKey.MelodyGain to EvolutionRule(EvolutionMode.Fixed))) })
        assertEquals(base.audioSettings(),edited.audioSettings())
        assertNotEquals(base,edited)
    }
    private val engine = CompositionEngine()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test fun legacyTracksPreserveGeneratedEvents() {
        for ((name, preset) in FactoryPresets.all) {
            if (name == "Liquid DnB (Legacy)") continue // This preset intentionally has a new arrangement.
            val base = preset.copy(tracks = null,melodyEngine = MelodyEngine.Legacy)
            val original = engine.generate(base,engine.initial(base.seed))
            val migrated = base.migrateTrackMix()
            val result = engine.generate(migrated,engine.initial(base.seed))
            val expected = original.events.filter { if (it.drum != null) base.drumsEnabled else it.voice in base.enabledLayers }
            assertEquals(expected.sortedWith(compareBy<ScoreEvent> { it.start }.thenBy { it.pitch }.thenBy { it.voice.ordinal }),
                result.events.map { it.copy(trackId = null) }.sortedWith(compareBy<ScoreEvent> { it.start }.thenBy { it.pitch }.thenBy { it.voice.ordinal }),name)
        }
    }

    @Test fun independentTracksAndDoublingSurvivePersistence() {
        val base = FactoryPresets.all.getValue("Liquid DnB (Legacy)")
        val sub = base.resolvedTracks().first { it.role == TrackRole.Bass }
        val double = MusicTrack("mid","Mid bass",TrackRole.Bass,Instrument(timbre = SynthTimbre.WarmBass),
            participation = TrackParticipation.On,follows = sub.id,transpose = 12)
        val c = base.copy(tracks = base.resolvedTracks()+double)
        assertEquals(c,json.decodeFromString<GenerationConfig>(json.encodeToString(c)))
        val a = engine.generate(c,engine.initial(c.seed))
        val b = engine.generate(c,engine.initial(c.seed))
        assertEquals(a,b)
        val source = a.events.filter { it.trackId == sub.id }
        val doubled = a.events.filter { it.trackId == double.id }
        assertTrue(source.isNotEmpty())
        assertEquals(source.map { it.start to (it.pitch+12).coerceAtMost(127) },doubled.map { it.start to it.pitch })
        assertEquals(double.instrument,c.instrumentFor(doubled.first()))
        val next = engine.generate(c,a.next)
        assertEquals(a.next.bar+c.phraseBars,next.next.bar)
    }

    @Test fun participationAndEvolutionRespectOverrides() {
        val base = FactoryPresets.all.getValue("Deep House")
        val extra = newTrack(TrackRole.Atmosphere,base.resolvedTracks()).copy(
            participation = TrackParticipation.Auto,sections = mapOf(SectionType.Drop to true,SectionType.Intro to false),
            evolution = TrackEvolution.Fixed)
        assertTrue(extra.participates(ArrangementSection(type = SectionType.Drop),true))
        assertFalse(extra.participates(ArrangementSection(type = SectionType.Intro),true))
        val c = base.copy(tracks = base.resolvedTracks()+extra)
        val varied = evolveTracks(c,16,c.tracks)!!
        assertEquals(extra,varied.last())
        assertTrue(c.copy(tracks = varied).validated().tracks!!.size <= MAX_TRACKS)
        val off = c.copy(tracks = listOf(extra.copy(participation = TrackParticipation.Off)))
        assertTrue(engine.generate(off,engine.initial(off.seed)).events.isEmpty())
    }

    @Test fun barDividersFollowTheScrollingWindow() {
        assertEquals(listOf(0.25f,0.75f),barDividers(-50.0,100.0,200.0))
        assertEquals(listOf(0f,0.5f,1f),barDividers(100.0,100.0,200.0))
        assertTrue(barDividers(0.0,0.0,100.0).isEmpty())
    }

    @Test fun notesClipAtBothWindowEdges() {
        assertEquals(0f to 0.2f,noteWindowBounds(80,40,100.0,100.0))
        assertEquals(0.8f to 1f,noteWindowBounds(180,40,100.0,100.0))
        assertEquals(0f to 1f,noteWindowBounds(50,200,100.0,100.0))
        assertNull(noteWindowBounds(60,40,100.0,100.0))
        assertNull(noteWindowBounds(200,40,100.0,100.0))
        assertEquals(0.2f to 0.4f,noteWindowBounds(120,20,100.0,100.0))
    }

    @Test fun renamingTracksDoesNotChangeAudioSettings() {
        val base = FactoryPresets.all.getValue("Liquid DnB (Legacy)")
        val tracks = base.resolvedTracks()
        val original = base.copy(tracks = tracks)
        val renamed = original.copy(tracks = tracks.map { it.copy(name = it.name + " renamed") })
        assertEquals(base.audioSettings(),renamed.audioSettings())
        assertEquals(original.audioSettings(),renamed.audioSettings())
        val changed = renamed.copy(tracks = renamed.tracks!!.mapIndexed { index, track ->
            if (index == 0) track.copy(instrument = track.instrument.copy(gain = 0.1)) else track
        })
        assertNotEquals(original.audioSettings(),changed.audioSettings())
    }

    @Test fun maximumTrackCountIsBoundedAndGenerates() {
        val base = FactoryPresets.all.getValue("Liquid DnB (Legacy)")
        val tracks = List(MAX_TRACKS+2) { index ->
            MusicTrack("part-$index","Part $index",TrackRole.Melody,
                participation = TrackParticipation.On,evolution = TrackEvolution.Fixed)
        }
        val config = base.copy(tracks = tracks).validated()
        assertEquals(MAX_TRACKS,config.tracks!!.size)
        val segment = engine.generate(config,engine.initial(config.seed))
        assertEquals(MAX_TRACKS,segment.events.mapNotNull { it.trackId }.distinct().size)
    }

    @Test fun trackRenderingAndRemovalRemainFinite() {
        val c = GenerationConfig(tracks = listOf(MusicTrack("a","Pad",TrackRole.Harmony,
            Instrument(timbre = SynthTimbre.CloudPad,effects = Effects(reverb = 0.2)))))
        val r = PcmRenderer(44100,emptyMap())
        r.scheduleScene(0,c,emptySet())
        r.enqueue(listOf(RenderEvent(0,4096,60,0.7,c.tracks!!.first().instrument,trackId = "a")))
        r.render(FloatArray(1024))
        r.scheduleScene(r.frame,c.copy(tracks = emptyList()),emptySet())
        val out = FloatArray(16384)
        r.render(out)
        assertTrue(out.all { it.isFinite() && it in -1f..1f })
    }
}
