package elliptic

import kotlin.test.*

class MusicTest {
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
        val c = GenerationConfig(relation = PhraseRelation.Repeat, chordQuality = ChordQuality.Sus4)
        assertEquals(listOf(48,53,55),c.copy(tonic = 0).chord(0,3))
        val engine = CompositionEngine()
        val first = engine.generate(c,engine.initial(42))
        val second = engine.generate(c,first.next)
        val length = c.phraseBars.toLong()*c.meter.ticks
        val a = first.events.filter { it.voice == Voice.Melody }
        val b = second.events.filter { it.voice == Voice.Melody }.map { it.copy(start = it.start-length) }
        assertEquals(a,b)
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
