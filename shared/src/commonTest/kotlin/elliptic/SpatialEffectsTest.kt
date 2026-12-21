package elliptic

import kotlin.test.*
import kotlin.math.abs
import kotlinx.serialization.json.Json

class SpatialEffectsTest {
    private fun impulse(settings: Effects): DoubleArray {
        val fx = LayerEffects(8000,wetOnly = true)
        fx.settings = settings
        val out = DoubleArray(24000)
        for (n in 0 until 12000) {
            fx.inputL = if (n == 0) 1.0 else 0.0
            fx.process()
            assertTrue(fx.outputL.isFinite() && fx.outputR.isFinite())
            out[n*2] = fx.outputL; out[n*2+1] = fx.outputR
        }
        return out
    }

    @Test fun delayModesAndRoomRemainBounded() {
        val stereo = impulse(Effects(echo = 1.0,delayMs = 100.0,feedback = 0.8,delayMode = DelayMode.Stereo))
        val ping = impulse(Effects(echo = 1.0,delayMs = 100.0,feedback = 0.8,delayMode = DelayMode.PingPong))
        assertTrue(abs(stereo[1600]) > 0.9)
        assertTrue(abs(stereo[3201]) < 0.001)
        assertTrue(abs(ping[3201]) > 0.5)
        val room = impulse(Effects(reverb = 1.0,early = 0.5,preDelayMs = 30.0,damping = 0.8,wetWidth = 0.0))
        assertTrue(room.take(400).all { abs(it) < 0.0001 })
        assertTrue(room.any { abs(it) > 0.001 })
        assertTrue((0 until room.size-1 step 2).all { abs(room[it]-room[it+1]) < 0.0001 })
    }

    @Test fun changingDelayTimeCrossfadesFixedReadPositions() {
        val rate = 8000
        val fx = LayerEffects(rate,wetOnly = true)
        fx.settings = Effects(echo = 1.0,delayMs = 100.0,feedback = 0.0,delayMode = DelayMode.Stereo)
        val frequency = 137.0
        fun tone(n: Int) = kotlin.math.sin(2*kotlin.math.PI*frequency*n/rate)
        for (n in 0 until 3000) {
            if (n == 2400) fx.settings = fx.settings.copy(delayMs = 200.0)
            fx.inputL = tone(n)
            fx.process()
            if (n in 2400 until 2720) {
                val blend = (n-2400)/320.0
                val expected = tone(n-800)*(1-blend)+tone(n-1600)*blend
                assertTrue(abs(fx.outputL-expected) < 0.0001,"Frame $n")
            }
        }
    }

    @Test fun chorusAndMacrosAreDeterministic() {
        fun chorus(): List<Double> {
            val fx = ChorusProcessor(8000)
            fx.settings = ChorusSettings(mix = 0.8)
            return List(2000) { n ->
                fx.process(if (n == 0) 1.0 else 0.0,0.0)
                fx.outputL
            }
        }
        assertEquals(chorus(),chorus())
        val base = GenerationConfig().migrateTrackMix()
        val changed = base.withSpatialMacro("Space",0.8).withSpatialMacro("Width",0.6)
        assertEquals(0.8,changed.trackMix.spatialMacros.space)
        assertEquals(0.6,changed.trackMix.roomSettings.wetWidth)
        assertEquals(base,Json.decodeFromString<GenerationConfig>(Json.encodeToString(GenerationConfig.serializer(),base)))
        assertEquals(changed,Json.decodeFromString<GenerationConfig>(Json.encodeToString(GenerationConfig.serializer(),changed)))
    }

    @Test fun factoryDefaultsProtectIdentityAndInactiveEffects() {
        for (c in FactoryPresets.all.values) {
            assertEquals(EvolutionMode.Fixed,c.evolution.rule(EvolutionKey.Tempo).mode)
            assertEquals(EvolutionMode.Fixed,c.evolution.rule(EvolutionKey.DrumGrooveChoice).mode)
            assertTrue(c.resolvedTracks().filter { it.role == TrackRole.Bass }.all { it.reverbSend == 0.0 })
            assertTrue(c.evolution.permits(EvolutionKey.ReverbSend))
            assertFalse(c.evolution.permits(EvolutionKey.ReverbSend,inactive = true))
        }
    }
}
