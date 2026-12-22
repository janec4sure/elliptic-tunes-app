package elliptic

import kotlin.math.*
import kotlin.test.*

class StageFourTest {
    @Test fun impulseRetainsAttackAndStaysBelowCeiling() {
        val master = MasterProcessor(8000)
        val input = FloatArray(2048)
        input[0] = 0.5f; input[1] = 0.25f
        master.process(input)
        val at = master.latencyFrames*2
        assertEquals(0.5f,input[at],0.00001f)
        assertEquals(0.25f,input[at+1],0.00001f)
        assertTrue(input.take(at).all { it == 0f })
        assertTrue(input.all { abs(it) <= 1f })
    }

    @Test fun linkedMasterPreservesMonoAndDetectsOppositePhase() {
        fun signal(sign: Float) = FloatArray(16000) { i ->
            val wave = (0.4*sin(2*PI*440*(i/2)/8000)).toFloat()
            if (i%2 == 0) wave else wave*sign
        }
        val mono = signal(1f)
        val positive = MasterProcessor(8000)
        positive.process(mono)
        assertTrue(positive.meter.correlation > 0.99)
        for (i in mono.indices step 2) assertEquals(mono[i],mono[i+1],0.00001f)
        val opposite = signal(-1f)
        val negative = MasterProcessor(8000)
        negative.process(opposite)
        assertTrue(negative.meter.correlation < -0.99)
        val foldPeak = (opposite.indices step 2).maxOf { abs((opposite[it]+opposite[it+1])*0.5f) }
        assertTrue(foldPeak < 0.00001f)
    }

    @Test fun factoryProfilesStayOfflineAndRespectTrackBudget() {
        for ((name, config) in FactoryPresets.all) {
            assertEquals(when {
                name in keyboardPresetNames -> setOf("rk-keys","organ-keys")
                name == "Atmospheric Liquid DnB" -> setOf("atmospheric-voices")
                name == "Japanese Chill Hop" -> setOf("acoustic-bass")
                else -> emptySet()
            },
                config.requiredPacks(),name)
            assertTrue(config.tracks.orEmpty().size <= MAX_TRACKS,name)
        }
        assertEquals(DrumKit.Liquid,FactoryPresets.all.getValue("Liquid DnB (Legacy)").drumKit)
        assertEquals(DrumKit.House,FactoryPresets.all.getValue("Deep House").drumKit)
        assertEquals(DrumKit.Dusty,FactoryPresets.all.getValue("Japanese Chill Hop").drumKit)
    }
}
