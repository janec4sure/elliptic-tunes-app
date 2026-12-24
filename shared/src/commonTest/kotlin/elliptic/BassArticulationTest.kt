package elliptic

import kotlin.test.*
import kotlin.math.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class BassArticulationTest {
    @Test fun patchesPreserveMixAndRoundTrip() {
        val source = Instrument(gain = 0.27,pan = -0.4,stereoWidth = 0.62,
            bassDesign = BassDesign(extraFamilies = setOf(BassFamily.Roller)))
        for (patch in BassPatch.entries) {
            val sound = patch.applyTo(source)
            assertEquals(source.gain,sound.gain)
            assertEquals(source.pan,sound.pan)
            assertEquals(source.stereoWidth,sound.stereoWidth)
            assertEquals(patch,sound.bassDesign.patch)
            assertEquals(source.bassDesign.extraFamilies,sound.bassDesign.extraFamilies)
            assertEquals(sound,Json.decodeFromString<Instrument>(Json.encodeToString(sound)))
            assertTrue(sound.bassDesign.fm in 0.0..1.0)
            assertTrue(sound.bassDesign.drive in 0.0..1.0)
        }
        val safe = BassDesign(fm = Double.NaN,drive = 8.0).validated()
        assertEquals(0.0,safe.fm); assertEquals(1.0,safe.drive)
    }

    @Test fun automaticSelectionHonorsFamilyAndPermissions() {
        val sound = BassPatch.NeuroVowel.applyTo(Instrument())
        val track = MusicTrack("mid","Mid",TrackRole.Bass,sound)
        val rules = EvolutionKey.entries.associateWith { EvolutionRule(EvolutionMode.Fixed) } +
            (EvolutionKey.BassArticulation to EvolutionRule(EvolutionMode.Evolving))
        val base = GenerationConfig(tracks = listOf(track),evolution = EvolutionSettings(amount = 1.0,rules = rules),
            arrangement = ArrangementSettings(automatic = false,sections = listOf(
                ArrangementSection(SectionType.Main,1),ArrangementSection(SectionType.Return,2))))
        val next = evolveTracks(base,4,listOf(track))!!.single()
        assertEquals(BassFamily.Neuro,next.instrument.bassDesign.patch?.family)
        assertNotEquals(sound.bassDesign.patch,next.instrument.bassDesign.patch)
        assertEquals(next,evolveTracks(base,4,listOf(track))!!.single())
        val locked = track.copy(evolutionRules = mapOf(EvolutionKey.BassArticulation to EvolutionRule(EvolutionMode.Fixed)))
        assertEquals(locked,evolveTracks(base.copy(tracks = listOf(locked)),4,listOf(locked))!!.single())
        val expanded = sound.bassDesign.copy(extraFamilies = setOf(BassFamily.Roller))
        val choices = (0u..20u).mapNotNull { nextBassPatch(expanded,it)?.family }.toSet()
        assertEquals(setOf(BassFamily.Neuro,BassFamily.Roller),choices)
        val planner = EvolutionPlanner()
        val first = planner.plan(base,0, EvolutionMemory())
        val second = planner.plan(base,base.phraseBars.toLong(),first.second)
        assertNotEquals(first.first.config.tracks!!.single().instrument.bassDesign.patch,
            second.first.config.tracks!!.single().instrument.bassDesign.patch)
        assertEquals(second,planner.plan(base,base.phraseBars.toLong(),second.second))
    }

    @Test fun patchesRenderFiniteDistinctStereoAndBypassRemainsStable() {
        fun render(sound: Instrument): FloatArray {
            val renderer = PcmRenderer(44100,emptyMap(),rawOutput = true)
            renderer.enqueue(listOf(RenderEvent(0,12000,43,0.8,sound,bpm = 172.0)))
            return FloatArray(24000).also { renderer.render(it) }
        }
        val sounds = BassPatch.entries.map { it.applyTo(Instrument(gain = 0.4)) }
        val renders = sounds.map(::render)
        val levels = renders.map { data ->
            sqrt((0 until 4096).sumOf { data[it].toDouble()*data[it] }/4096)
        }
        assertTrue(levels.max() / levels.min() < 1.5, "Patch attack levels: $levels")
        assertTrue(renders.all { data -> data.all { it.isFinite() } })
        assertTrue(renders.all { data -> data.any { abs(it) > 0.001f } })
        assertFalse(renders[0].contentEquals(renders[1]))
        assertContentEquals(renders[0],render(sounds[0]))
        val voice = BassMidVoice(44100)
        voice.start(BassDesign(),2600.0,0.7,172.0,0)
        repeat(2000) { voice.process(110.0/44100) }
        val before = voice.left
        voice.update(BassPatch.NeuroMetal.applyTo(Instrument()).bassDesign,2600.0,0.7,172.0)
        voice.process(110.0/44100)
        assertTrue(abs(voice.left-before) < 0.2)
    }

    @Test fun factoryDnbUsesArticulationsWithoutChangingSub() {
        for (name in FactoryPresets.all.keys.filter { it.contains("DnB",ignoreCase = true) }) {
            val config = FactoryPresets.all.getValue(name)
            val tracks = config.tracks!!
            assertTrue(tracks.any { it.instrument.bassDesign.patch != null },name)
            assertTrue(config.evolution.permits(EvolutionKey.BassArticulation),name)
            tracks.filter { it.id == "sub" || it.name == "Sub bass" }.forEach {
                assertNull(it.instrument.bassDesign.patch)
            }
        }
    }

    @Test fun patchesStayBoundedAcrossRatesAndPitches() {
        for (rate in listOf(22050,44100,48000)) for (pitch in listOf(28,43,62,86)) {
            for (patch in BassPatch.entries) {
                val voice = BassMidVoice(rate)
                val sound = patch.applyTo(Instrument())
                voice.start(sound.bassDesign,sound.cutoff,sound.stereoWidth,172.0,0)
                val step = 440.0*2.0.pow((pitch-69)/12.0)/rate
                var peak = 0.0
                var previous = 0.0
                var largestStep = 0.0
                repeat(rate/10) {
                    voice.process(step)
                    assertTrue(voice.left.isFinite() && voice.right.isFinite())
                    peak = maxOf(peak,abs(voice.left),abs(voice.right))
                    largestStep = maxOf(largestStep,abs(voice.left-previous))
                    previous = voice.left
                }
                assertTrue(peak in 0.001..1.0,"$patch at $pitch / $rate: $peak")
                assertTrue(largestStep < 0.8,"$patch at $pitch / $rate: step $largestStep")
            }
        }
    }
}
