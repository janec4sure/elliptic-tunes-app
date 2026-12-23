package elliptic

import kotlin.test.*

class MusicTest {
    @Test fun percussionEffectsStayOnTheirSelectedSound() {
        fun render(drum: Drum): FloatArray {
            val renderer = PcmRenderer(8000,emptyMap())
            renderer.setDrumParts(emptyMap(),null,0.45,mapOf(
                Drum.Clap to Effects(echo = 1.0,delayMs = 100.0,feedback = 0.0)))
            renderer.enqueue(listOf(RenderEvent(0,200,60,0.8,Instrument(),drum)))
            return FloatArray(4000).also { renderer.render(it) }
        }
        val clap = render(Drum.Clap)
        val kick = render(Drum.Kick)
        assertTrue(clap.sliceArray(1600 until 1900).any { kotlin.math.abs(it) > 0.001f })
        assertTrue(kick.sliceArray(1600 until 1900).all { kotlin.math.abs(it) < 0.0001f })
    }
    @Test fun settingsRemainCompatible() {
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val old = json.decodeFromString<SavedSettings>("""{"version":1,"current":{"bpm":91,"drumGroove":"DeepHouse"}}""")
        assertEquals(91,old.current.bpm)
        assertEquals(LoFiEffects(),old.current.loFi)
        assertEquals(SynthTimbre.Basic,old.current.harmony.timbre)
        val preset = FactoryPresets.all.getValue("Japanese Chill Hop").copy(arrangement = ArrangementSettings(enabled = false))
        val saved = SavedSettings(current = preset, presets = mapOf("My beat" to preset))
        assertEquals(saved,json.decodeFromString<SavedSettings>(json.encodeToString(SavedSettings.serializer(),saved)))
    }
    @Test fun echoAndReverbProduceBoundedTails() {
        val echo = LayerEffects(8000)
        echo.settings = Effects(echo = 1.0,delayMs = 100.0,feedback = 0.5)
        echo.inputL = 1.0
        echo.process()
        assertEquals(1.0,echo.outputL)
        var first = 0.0
        var second = 0.0
        for (frame in 1..1600) {
            echo.process()
            if (frame == 800) first = echo.outputL
            if (frame == 1600) second = echo.outputR
        }
        assertTrue(first > 0.9)
        assertTrue(second in 0.4..0.6)
        val room = LayerEffects(8000)
        room.settings = Effects(reverb = 1.0)
        room.inputL = 1.0
        room.process()
        var peak = 0.0
        repeat(4000) {
            room.process()
            assertTrue(room.outputL.isFinite() && room.outputR.isFinite())
            peak = maxOf(peak,kotlin.math.abs(room.outputL))
        }
        assertTrue(peak > 0.01)
        room.settings = Effects()
        room.process()
        assertEquals(0.0,room.outputL)
    }
    @Test fun effectsRemainOnTheirOwnLayer() {
        val r = PcmRenderer(8000,emptyMap())
        val sound = Instrument(Wave.Sine, envelope = Envelope(0.001,0.01,1.0,0.01),
            effects = Effects(echo = 1.0,delayMs = 100.0,feedback = 0.0))
        r.enqueue(listOf(RenderEvent(0,200,60,1.0,sound,layer = Voice.Bass)))
        val out = FloatArray(2400)
        r.render(out)
        assertTrue(out.sliceArray(1500 until 2000).any { kotlin.math.abs(it) > 0.001f })
    }
    @Test fun rhythmPlansFillBarsWithoutClippingSelectedValues() {
        val planner = RhythmPlanner()
        for (meter in listOf(Meter(),Meter(3,4,listOf(3)),Meter(7,8,listOf(2,2,3)),Meter(5,8,listOf(3,2)))) {
            val rhythm = LayerRhythm(durations = listOf(WeightedDuration(480),WeightedDuration(960),WeightedDuration(1920)),
                restDurations = listOf(WeightedDuration(480)),restChance = 0.4)
            val steps = planner.plan(meter,rhythm) { 0.37 }
            assertEquals(meter.ticks,steps.sumOf { it.duration })
            assertTrue(steps.all { it.duration in listOf(480,960,1920) })
            assertTrue(steps.all { !it.rest || it.duration == 480 })
            assertEquals(steps.map { it.offset },steps.runningFold(0) { at,step -> at+step.duration }.dropLast(1))
        }
        val restricted = LayerRhythm(durations = listOf(WeightedDuration(1920)),restChance = 0.0)
        val steps = planner.plan(Meter(3,4,listOf(3)),restricted) { 0.5 }
        assertEquals(2880,steps.sumOf { it.duration })
        assertTrue(steps.all { it.duration > 0 })
    }
    @Test fun independentMeteredLayersAndTies() {
        val c = GenerationConfig(texture = Texture.Metered,bassPattern = BassPattern.Metered,
            bassRhythm = LayerRhythm(durations = listOf(WeightedDuration(1920)),restChance = 0.0),
            harmonyRhythm = LayerRhythm(restChance = 1.0), durations = listOf(WeightedDuration(1920)),
            restChance = 0.0,crossBarTies = true,tieChance = 1.0)
        val engine = CompositionEngine()
        val segment = engine.generate(c.copy(arrangement = ArrangementSettings(enabled = false)),engine.initial(42))
        assertTrue(segment.events.none { it.voice == Voice.Harmony })
        assertEquals(c.phraseBars*2,segment.events.count { it.voice == Voice.Bass })
        assertTrue(segment.events.any { it.voice == Voice.Melody && it.duration > 2*QUARTER })
    }
    @Test fun deepHouseGrooveAndRendering() {
        val c = FactoryPresets.all.getValue("Deep House")
        val engine = CompositionEngine()
        val segment = engine.generate(c.copy(arrangement = ArrangementSettings(enabled = false)),engine.initial(c.seed))
        val firstBar = segment.events.filter { it.start < c.meter.ticks }
        assertEquals(listOf(0L,960L,1920L,2880L),firstBar.filter { it.drum == Drum.Kick }.map { it.start })
        assertEquals(listOf(960L,2880L),firstBar.filter { it.drum == Drum.Clap }.map { it.start })
        assertEquals(4,firstBar.count { it.drum == Drum.OpenHat })
        assertEquals(4,firstBar.count { it.voice == Voice.Bass })
        assertTrue(firstBar.any { it.voice == Voice.Harmony && it.drum == null })
        val silent = engine.generate(c.copy(drumGroove = DrumGroove.Off, arrangement = ArrangementSettings(enabled = false)),engine.initial(c.seed))
        assertTrue(silent.events.none { it.drum != null })
        val renderer = PcmRenderer(44100,emptyMap())
        renderer.enqueue(Drum.entries.map { RenderEvent(it.ordinal*2048L,2048,60,0.8,Instrument(),it) })
        val buffer = FloatArray(Drum.entries.size*4096)
        renderer.render(buffer)
        assertTrue(buffer.all { it.isFinite() && it in -1f..1f })
        for (d in Drum.entries) {
            val start = d.ordinal*4096
            assertTrue(buffer.sliceArray(start until start+4096).any { kotlin.math.abs(it) > 0.001f })
        }
    }
    @Test fun japaneseChillHopHarmonyAndGroove() {
        val preset = FactoryPresets.all.getValue("Japanese Chill Hop (Legacy)").copy(arrangement = ArrangementSettings(enabled = false))
        val engine = CompositionEngine()
        val first = engine.generate(preset,engine.initial(preset.seed))
        assertEquals(first,engine.generate(preset,engine.initial(preset.seed)))
        assertEquals(listOf(50,53,57,60,64),preset.copy(chordSize = 5).chord(0,3))
        assertEquals(listOf(50,54,57,61,64),preset.copy(chordQuality = ChordQuality.Major9).chord(0,3))
        assertEquals(listOf(50,53,57,60,64),preset.copy(chordQuality = ChordQuality.Minor9).chord(0,3))
        assertEquals(listOf(50,54,57,60,64),preset.copy(chordQuality = ChordQuality.Dominant9).chord(0,3))
        val bar = first.events.filter { it.start < preset.meter.ticks }
        assertEquals(listOf(960L,2880L).map { it+(preset.drumVariation*12).toInt() },
            bar.filter { it.drum == Drum.Snare }.map { it.start })
        assertTrue(bar.count { it.drum == Drum.ClosedHat } >= 7)
        assertTrue(bar.count { it.voice == Voice.Bass } >= 2)
        var state = first.next
        var sawResponse = false
        var sawRim = false
        repeat(20) {
            val segment = engine.generate(preset,state)
            val end = segment.next.bar*preset.meter.ticks
            assertTrue(segment.events.all { it.duration > 0 && it.start+it.duration <= end &&
                it.pitch in 0..127 && it.velocity in 0.0..1.0 })
            sawResponse = sawResponse || segment.events.any { it.response }
            sawRim = sawRim || segment.events.any { it.drum == Drum.Rim }
            state = segment.next
        }
        assertTrue(sawResponse)
        assertTrue(sawRim)
    }
    @Test fun loFiAndNewTimbresRenderSafely() {
        val processor = LoFiProcessor(8000)
        processor.process(0.25,-0.25)
        assertEquals(0.25,processor.outputL)
        assertEquals(-0.25,processor.outputR)
        processor.settings = LoFiEffects(1.0,1.0,1.0)
        repeat(8000) {
            processor.process(0.5,-0.5)
            assertTrue(processor.outputL.isFinite() && processor.outputR.isFinite())
        }
        val renderer = PcmRenderer(44100,emptyMap())
        renderer.setLoFi(LoFiEffects(0.2,0.02,0.05))
        renderer.setDrumEffects(Effects(reverb = 0.2))
        renderer.enqueue(SynthTimbre.entries.mapIndexed { index, timbre ->
            RenderEvent(index*2048L,2048,60,0.8,Instrument(timbre = timbre))
        })
        val out = FloatArray(3*4096)
        renderer.render(out)
        assertTrue(out.all { it.isFinite() && it in -1f..1f })
        assertTrue(out.any { kotlin.math.abs(it) > 0.01f })
    }
    @Test fun scalesAndChordsTranspose() {
        for (tonic in 0..11) for (scale in Scale.entries) {
            val c = GenerationConfig(tonic = tonic, scale = scale, chordSize = 4)
            assertEquals(c.pitch(0,4)+12,c.pitch(scale.intervals.size,4))
            for (d in scale.intervals.indices) {
                val chord = c.chord(d,3)
                assertEquals(4,chord.size)
                assertTrue(chord.zipWithNext().all { (a,b) -> a < b })
                assertEquals(c.pitch(d,3),chord.first())
            }
        }
        val major = GenerationConfig(tonic = 0, scale = Scale.Major)
        assertEquals(listOf(48,52,55), major.chord(0,3))
        assertEquals(listOf(50,53,57), major.chord(1,3))
    }
    @Test fun deterministicAndContinuous() {
        val c = GenerationConfig()
        val e = CompositionEngine()
        var a = e.initial(c.seed)
        var b = e.initial(c.seed)
        repeat(100) { n ->
            val first = e.generate(c,a)
            val second = e.generate(c,b)
            assertEquals(first,second)
            val start = n.toLong()*c.phraseBars*c.meter.ticks
            val end = start+c.phraseBars*c.meter.ticks
            assertTrue(first.events.all { it.start >= start && it.duration > 0 && it.start+it.duration <= end })
            assertTrue(first.events.all { it.pitch in 0..127 && it.velocity in 0.0..1.0 })
            a = first.next; b = second.next
        }
    }
    @Test fun metersAndRhythm() {
        for (m in listOf(Meter(3,4,listOf(3)),Meter(6,8,listOf(3,3)),Meter(7,8,listOf(2,2,3)))) {
            val c = GenerationConfig(meter = m, durations = listOf(WeightedDuration(320),WeightedDuration(720)),
                swing = 0.4, syncopation = 1.0)
            val s = CompositionEngine().generate(c,CompositionEngine().initial(1))
            assertEquals(m.numerator*QUARTER*4/m.denominator, m.ticks)
            assertTrue(s.events.all { it.duration > 0 && it.start+it.duration <= c.phraseBars.toLong()*m.ticks })
        }
    }
    @Test fun repeatedPhrasesAndExplicitChords() {
        val c = GenerationConfig(relation = PhraseRelation.Repeat, chordQuality = ChordQuality.Sus4,
            arrangement = ArrangementSettings(enabled = false))
        assertEquals(listOf(48,53,55),c.copy(tonic = 0).chord(0,3))
        val engine = CompositionEngine()
        val first = engine.generate(c,engine.initial(42))
        val second = engine.generate(c,first.next)
        val length = c.phraseBars.toLong()*c.meter.ticks
        val a = first.events.filter { it.voice == Voice.Melody }
        val b = second.events.filter { it.voice == Voice.Melody }.map { it.copy(start = it.start-length) }
        assertEquals(first.next.melodyStates.getValue("melody").motif,second.next.melodyStates.getValue("melody").motif)
        assertTrue(a.isNotEmpty() && b.isNotEmpty())
    }
    @Test fun loopedSamplesRemainAudible() {
        val sample = Sample(60,44100,FloatArray(200) { 0.5f },40,160)
        val r = PcmRenderer(44100,mapOf("loop" to listOf(sample)))
        r.enqueue(listOf(RenderEvent(0,2000,60,1.0,Instrument(sample = "loop"))))
        val out = FloatArray(2048)
        r.render(out)
        assertTrue(out.takeLast(200).any { kotlin.math.abs(it) > 0f })
        r.retimeFrom(r.frame,0.5)
        r.render(out)
        assertTrue(out.all { it.isFinite() && it in -1f..1f })
    }
    @Test fun liveEditsReplaceQueuedNotesWithoutResettingClock() {
        val renderer = PcmRenderer(44100,emptyMap())
        val instrument = Instrument(Wave.Sine, envelope = Envelope(0.001,0.01,1.0,0.1))
        renderer.enqueue(listOf(RenderEvent(0,10000,60,1.0,instrument), RenderEvent(3000,1000,72,1.0,instrument)))
        renderer.render(FloatArray(2048))
        val position = renderer.frame
        renderer.replaceSchedule(100)
        val tail = FloatArray(8192)
        renderer.render(tail)
        assertEquals(position+4096,renderer.frame)
        assertTrue(tail.takeLast(1000).all { it == 0f }, "Old queued notes must be removed")
        renderer.enqueue(listOf(RenderEvent(renderer.frame,1000,67,1.0,instrument)))
        renderer.render(tail)
        assertTrue(tail.any { kotlin.math.abs(it) > 0.01f }, "New notes should play without restarting")
    }
    @Test fun rendererLimitsAndResets() {
        val r = PcmRenderer(44100,emptyMap())
        r.enqueue((0..60).map { RenderEvent(0,1000,60,1.0,Instrument(Wave.Square)) })
        val buf = FloatArray(4096)
        r.render(buf)
        assertTrue(buf.all { it.isFinite() && it in -1f..1f })
        assertEquals(2048,r.frame)
        r.reset()
        assertEquals(0,r.frame)
        r.render(buf)
        assertTrue(buf.all { it == 0f })
    }
    @Test fun validationRepairsInvalidSettings() {
        val c = GenerationConfig(tonic = -2,bpm = 999,meter = Meter(0,0),progression = emptyList(),
            durations = emptyList(),lowOctave = 99,highOctave = -3).validated()
        assertEquals(10,c.tonic); assertEquals(240,c.bpm)
        assertEquals(Meter(),c.meter); assertTrue(c.progression.isNotEmpty())
        assertTrue(c.highOctave >= c.lowOctave)
    }
}
