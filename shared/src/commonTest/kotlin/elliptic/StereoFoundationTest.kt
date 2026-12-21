package elliptic

import kotlin.test.*
import kotlin.math.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

class StereoFoundationTest {
    private fun wav(channels: Int, frames: List<Int>): ByteArray {
        val b = mutableListOf<Byte>()
        fun tag(s: String) { s.forEach { b.add(it.code.toByte()) } }
        fun le(x: Int, n: Int) { repeat(n) { b.add((x shr (8*it)).toByte()) } }
        tag("RIFF"); le(36+frames.size*2,4); tag("WAVE"); tag("fmt "); le(16,4)
        le(1,2); le(channels,2); le(8000,4); le(8000*channels*2,4); le(channels*2,2); le(16,2)
        tag("data"); le(frames.size*2,4); frames.forEach { le(it,2) }
        return b.toByteArray()
    }

    @Test fun decodingAndNormalizationPreserveChannels() {
        val sample = decodeWave(wav(2,listOf(1000, -2000, 3000, -6000)),60)
        assertContentEquals(floatArrayOf(1000/32768f,3000/32768f),sample.pcm)
        assertContentEquals(floatArrayOf(-2000/32768f,-6000/32768f),sample.right!!)
        val normalized = normalizeSamples(listOf(sample)).first()
        assertEquals(0.72f,abs(normalized.right!!.last()),0.0001f)
        assertEquals(-2f*normalized.pcm.last(),normalized.right!!.last(),0.0001f)
        assertNull(decodeWave(wav(1,listOf(1,2)),60).right)
        assertFails { decodeWave(wav(3,listOf(1,2,3)),60) }
    }

    private fun render(i: Instrument, sample: Sample? = null, pitch: Int = 60): FloatArray {
        val r = PcmRenderer(8000,if (sample == null) emptyMap() else mapOf("test" to listOf(sample)))
        r.enqueue(listOf(RenderEvent(0,6000,pitch,0.5,i)))
        return FloatArray(12000).also { r.render(it) }
    }
    private fun difference(a: FloatArray, b: FloatArray) = a.indices.maxOf { abs(a[it]-b[it]) }

    @Test fun stereoPlaybackWidthBalanceAndLooping() {
        val left = FloatArray(1000) { (0.3*sin(it*0.14)).toFloat() }
        val right = FloatArray(1000) { (0.2*sin(it*0.23)).toFloat() }
        val sample = Sample(60,8000,left,200,800,right)
        val i = Instrument(sample = "test",envelope = Envelope(0.001,0.01,1.0,0.1))
        val stereo = render(i,sample)
        assertTrue(stereo.indices.filter { it%2 == 0 }.any { abs(stereo[it]-stereo[it+1]) > 0.01f })
        val mono = render(i.copy(stereoWidth = 0.0),sample)
        assertTrue(mono.indices.filter { it%2 == 0 }.all { abs(mono[it]-mono[it+1]) < 0.00001f })
        val balanced = render(i.copy(pan = 1.0),sample)
        assertTrue(balanced.indices.filter { it%2 == 0 }.all { abs(balanced[it]) < 0.00001f })
        assertTrue(balanced.indices.filter { it%2 == 1 }.any { abs(balanced[it]) > 0.01f })
        assertContentEquals(stereo,render(i,sample))
        assertTrue(stereo.all { it.isFinite() && abs(it) <= 1f })
        assertTrue(stereo.sliceArray(9000..11000).any { abs(it) > 0.01f })
        val isolated = render(i,sample.copy(right = FloatArray(1000)))
        assertTrue(isolated.indices.filter { it%2 == 1 }.all { abs(isolated[it]) < 0.00001f })
    }

    @Test fun resampledStereoLoopsCrossfadeWithoutBoundaryJumps() {
        val left = FloatArray(1000) { (-0.25 + it*0.0005).toFloat() }
        val sample = Sample(60,8000,left,200,800,FloatArray(left.size) { left[it]*0.5f })
        val i = Instrument(sample = "test",envelope = Envelope(0.001,0.01,1.0,0.1))
        val out = render(i,sample,pitch = 63)
        // The resampling step is fractional and the loop wraps repeatedly.
        val maxJump = (2000 until 10000 step 2).maxOf { abs(out[it+2]-out[it]) }
        assertTrue(maxJump < 0.03f,"Loop discontinuity: $maxJump")
        assertTrue((2000 until 10000 step 2).all { abs(out[it+1]-out[it]*0.5f) < 0.002f })
    }

    @Test fun maximumVoiceSpreadStress() {
        val renderer = PcmRenderer(44100,emptyMap(),voices = 48)
        val synth = Instrument(timbre = SynthTimbre.Supersaw,synthSpread = 1.0)
        renderer.enqueue(List(48) { n -> RenderEvent(0,11025,60+n%12,0.05,synth) })
        val out = FloatArray(22050)
        val start = kotlin.time.TimeSource.Monotonic.markNow()
        renderer.render(out)
        val elapsed = start.elapsedNow()
        println("48 spread voices, 250 ms audio at 44.1 kHz: $elapsed")
        assertTrue(out.all { it.isFinite() && abs(it) <= 1f })
        assertTrue(out.any { abs(it) > 0.001f })
    }

    @Test fun synthSpreadIsDeterministicAndKeepsLowBassCentered() {
        val i = Instrument(timbre = SynthTimbre.Supersaw,synthSpread = 1.0,
            envelope = Envelope(0.001,0.01,1.0,0.1))
        val wide = render(i,pitch = 69)
        assertContentEquals(wide,render(i,pitch = 69))
        assertTrue(wide.indices.filter { it%2 == 0 }.any { abs(wide[it]-wide[it+1]) > 0.01f })
        val low = render(i,pitch = 36)
        assertTrue(low.indices.filter { it%2 == 0 }.all { abs(low[it]-low[it+1]) < 0.00001f })
        assertContentEquals(render(i.copy(synthSpread = 0.0),pitch = 36),low)
    }

    @Test fun oldPresetsHaveCompatibleDefaults() {
        val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
        val i = json.decodeFromString<Instrument>("""{"gain":0.4,"pan":0.2}""")
        assertEquals(1.0,i.stereoWidth)
        assertEquals(0.0,i.synthSpread)
        val edited = i.copy(stereoWidth = 0.3,synthSpread = 0.6)
        assertEquals(edited,json.decodeFromString<Instrument>(json.encodeToString(edited)))
    }

    @Test fun liveSpatialUpdatesPreserveTheVoiceAndApplyToQueuedNotes() {
        val i = Instrument(timbre = SynthTimbre.CloudPad,synthSpread = 0.0,
            envelope = Envelope(0.001,0.01,1.0,0.1))
        val track = MusicTrack("pad","Pad",TrackRole.Harmony,i,participation = TrackParticipation.On)
        val c = GenerationConfig(tracks = listOf(track))
        val r = PcmRenderer(8000,emptyMap())
        r.scheduleScene(0,c,emptySet())
        r.enqueue(listOf(RenderEvent(0,6000,69,0.5,i,trackId = "pad"),
            RenderEvent(6500,2000,69,0.5,i,trackId = "pad")))
        r.render(FloatArray(2000))
        r.updateSpatial(c.copy(tracks = listOf(track.copy(instrument = i.copy(synthSpread = 1.0)))))
        val out = FloatArray(16000)
        r.render(out)
        assertTrue(out.all { it.isFinite() })
        assertTrue((2000 until 6000 step 2).any { abs(out[it]-out[it+1]) > 0.005f })
        assertTrue((12000 until 15000 step 2).any { abs(out[it]-out[it+1]) > 0.005f })
    }

    @Test fun liveWidthChangesRemainFinite() {
        val samples = mapOf("test" to listOf(Sample(60,8000,
            FloatArray(1000) { (0.2*sin(it*0.2)).toFloat() },200,800,
            FloatArray(1000) { (0.2*sin(it*0.3)).toFloat() })))
        val i = Instrument(sample = "test",envelope = Envelope(0.001,0.01,1.0,0.1))
        val track = MusicTrack("p","Piano",TrackRole.Melody,i,participation = TrackParticipation.On)
        val c = GenerationConfig(tracks = listOf(track))
        val r = PcmRenderer(8000,samples)
        r.scheduleScene(0,c,emptySet())
        r.enqueue(listOf(RenderEvent(0,6000,60,0.5,i,trackId = "p")))
        r.render(FloatArray(2048))
        r.scheduleScene(r.frame,c.copy(tracks = listOf(track.copy(instrument = i.copy(stereoWidth = 0.0)))),emptySet())
        val out = FloatArray(8000)
        r.render(out)
        assertTrue(out.all { it.isFinite() && abs(it) <= 1f })
        assertTrue((out.size-1000 until out.size step 2).all { abs(out[it]-out[it+1]) < 0.0001f })
    }
}
