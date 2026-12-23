package elliptic

import kotlin.test.*

class ArrangementTest {
    @Test fun unchangedFactorySelectionsUpgradeWithoutChangingEdits() {
        for ((name,id) in listOf("Dancefloor DnB" to "hook","Neuro DnB" to "metal",
                "Dance DnB" to "hook","Dancehall DnB" to "vocal")) {
            val current = FactoryPresets.all.getValue(name).copy(seed = 123,volume = 0.7)
            val old = current.copy(tracks = current.tracks!!.map {
                if (it.id == id) it.copy(sections = it.sections+(SectionType.Breakdown to false)) else it
            })
            assertEquals(current,old.upgradeFactoryArrangement())
            val edited = old.copy(bpm = old.bpm-1)
            assertEquals(edited,edited.upgradeFactoryArrangement())
        }
    }
    @Test fun unchangedNeuroGrowlMelodyUpgradesToPiano() {
        val current = FactoryPresets.all.getValue("Neuro DnB")
        val old = current.copy(tracks = current.tracks!!.map {
            if (it.id != "metal") it else it.copy(name = "Metallic motif",
                instrument = Instrument(timbre = SynthTimbre.Growl,gain = 0.17,pan = -0.16,
                    cutoff = 4800.0,envelope = Envelope(0.006,0.16,0.34,0.10),harmonicContent = 0.8),
                reverbSend = 0.0)
        })
        assertEquals(current,old.upgradeFactoryArrangement())
        assertEquals(old.copy(bpm = 160),old.copy(bpm = 160).upgradeFactoryArrangement())
    }
    @Test fun automaticBreakdownsKeepGrooveAndRespectAmbientStyle() {
        val engine = CompositionEngine()
        for (style in ArrangementStyle.entries) {
            val c = GenerationConfig(arrangement = ArrangementSettings(style = style),
                drumGroove = DrumGroove.DeepHouse,drumLevel = 0.8)
            val sections = c.arrangement.timeline()
            val index = sections.indexOfFirst { it.type == SectionType.Breakdown }
            val bar = sections.take(index).sumOf { it.phrases }.toLong()*c.phraseBars
            val events = engine.generate(c,engine.initial(c.seed).copy(bar = bar)).events
            assertTrue(events.any { it.voice == Voice.Melody || it.voice == Voice.Harmony })
            if (style != ArrangementStyle.Ambient) {
                assertTrue(events.any { it.voice == Voice.Bass && it.drum == null })
                assertTrue(events.any { it.drum == Drum.Kick })
            } else assertTrue(events.none { it.drum != null || it.voice == Voice.Bass })
        }
    }
    @Test fun factoryBreakdownsHaveAMusicalForeground() {
        val engine = CompositionEngine()
        for (name in modernDnbNames + listOf("Deep House","Japanese Chill Hop","Atmospheric Liquid DnB")) {
            val c = FactoryPresets.all.getValue(name)
            val sections = c.arrangement.timeline()
            val index = sections.indexOfFirst { it.type == SectionType.Breakdown }
            assertTrue(index >= 0,name)
            val start = sections.take(index).sumOf { it.phrases }.toLong()*c.phraseBars
            repeat(sections[index].phrases) { phrase ->
                val state = engine.initial(c.seed).copy(bar = start+phrase*c.phraseBars)
                val events = engine.generate(c,state).events
                val foreground = c.tracks.orEmpty().filter { it.role == TrackRole.Melody || it.role == TrackRole.Harmony }
                    .map { it.id }.toSet()
                assertTrue(events.any { it.trackId in foreground && it.drum == null }, "$name breakdown phrase $phrase")
            }
        }
    }
    @Test fun forcedTracksGenerateEvenWhenSectionIsMuted() {
        val c = GenerationConfig(drumGroove = DrumGroove.DeepHouse,
            arrangement = ArrangementSettings(automatic = false,sections = listOf(
                ArrangementSection(SectionType.Breakdown,1,0.2,emptySet(),false))),
            tracks = listOf(MusicTrack("kick","Kick",TrackRole.Drums,participation = TrackParticipation.On,
                drumParts = setOf(Drum.Kick)),MusicTrack("off","Off",TrackRole.Bass,participation = TrackParticipation.Off)))
        val engine = CompositionEngine()
        val events = engine.generate(c,engine.initial(c.seed)).events
        assertTrue(events.any { it.trackId == "kick" && it.drum == Drum.Kick })
        assertTrue(events.none { it.trackId == "off" })
    }
    @Test fun timelineAndThemeSurviveCycles() {
        val config = GenerationConfig()
        val engine = CompositionEngine()
        val first = engine.generate(config,engine.initial(config.seed))
        assertEquals(first,engine.generate(config,engine.initial(config.seed)))
        assertTrue(first.next.melodyStates.getValue("melody").motif.isNotEmpty())
        var state = first.next
        repeat(config.arrangement.timeline().sumOf { it.phrases }) {
            val segment = engine.generate(config,state)
            assertTrue(segment.next.melodyStates.getValue("melody").motif.isNotEmpty())
            assertTrue(segment.events.all { it.duration > 0 && it.pitch in 0..127 && it.velocity in 0.0..1.0 })
            state = segment.next
        }
        assertEquals(1L,config.arrangement.position(state.bar,config.phraseBars).cycle)
        assertEquals(0,config.arrangement.position(state.bar,config.phraseBars).section)
    }
    @Test fun manualLayersAndDirection() {
        val section = ArrangementSection(SectionType.Breakdown,1,0.5,setOf(Voice.Harmony),false)
        val arrangement = ArrangementSettings(automatic = false,sections = listOf(section),direction = Direction.Uplifting)
        assertTrue(arrangement.level(section,0.9) > arrangement.level(section,0.1))
        val config = GenerationConfig(arrangement = arrangement)
        val events = CompositionEngine().generate(config,CompositionEngine().initial(42)).events
        assertTrue(events.all { it.voice == Voice.Harmony && it.drum == null })
    }
}
