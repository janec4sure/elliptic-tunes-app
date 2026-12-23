package elliptic

import kotlin.test.*
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class ModernHouseTest {
    @Test fun featuredHouseHasIndependentPartsAndLegacyPresetsRemainAvailable() {
        val presets = FactoryPresets.all
        val house = presets.getValue("Deep House")
        assertFalse(FactoryPresets.isLegacy("Deep House"))
        assertTrue(FactoryPresets.isLegacy("Liquid DnB (Legacy)"))
        assertTrue(modernDnbNames.none(FactoryPresets::isLegacy))
        assertTrue(presets.keys.filter { it !in (setOf("Deep House","Atmospheric Liquid DnB","Japanese Chill Hop") + modernDnbNames + breakStyleNames + keyboardPresetNames) }.all(FactoryPresets::isLegacy))
        assertTrue("Deep House (Legacy)" in presets)
        val tracks = house.resolvedTracks()
        assertTrue(tracks.any { it.instrument.sample == "vocal-cut" })
        assertTrue(tracks.any { it.instrument.timbre == SynthTimbre.VocalFormant })
        assertTrue(tracks.count { it.role == TrackRole.Drums } >= 3)
        assertTrue(house.requiredPacks().isEmpty())
        val engine = CompositionEngine()
        val a = engine.generate(house,engine.initial(house.seed))
        assertEquals(a,engine.generate(house,engine.initial(house.seed)))
        assertTrue(a.events.any { it.trackId == "kick" })
    }

    @Test fun instrumentDefaultsAndSetsAreAvailableAndSerializable() {
        val settings = EvolutionSettings()
        for (voice in Voice.entries) {
            val all = EvolutionSounds.selected(settings,voice)
            assertTrue(all.isNotEmpty())
            assertTrue(all.all { sound -> InstrumentLibrary.sounds.any { it.id == InstrumentLibrary.id(sound) } })
            if (voice == Voice.Bass) assertTrue(all.any { it.timbre == SynthTimbre.WarmBass })
            val house = EvolutionSounds.selected(when (voice) {
                Voice.Melody -> settings.copy(melodySet = "Deep House")
                Voice.Bass -> settings.copy(bassSet = "Deep House")
                Voice.Harmony -> settings.copy(harmonySet = "Deep House")
            },voice)
            assertTrue(house.isNotEmpty())
            assertEquals(EvolutionSounds.pick(house,voice,0.42),EvolutionSounds.pick(house,voice,0.42))
        }
        val custom = settings.copy(melodySets = listOf(InstrumentSet("Mine",listOf(Instrument(sample = "piano")))),
            melodySet = "Mine")
        val restored = Json.decodeFromString<EvolutionSettings>(Json.encodeToString(EvolutionSettings.serializer(),custom))
        assertEquals(custom,restored)
        assertEquals(custom.melodySets.first().sounds.map(InstrumentLibrary::migrate),EvolutionSounds.selected(restored,Voice.Melody))
    }

    @Test fun synthesizedVoiceRendersFiniteAndRespondsToVowelColor() {
        fun render(color: Double): FloatArray {
            val renderer = PcmRenderer(22050,emptyMap())
            renderer.enqueue(listOf(RenderEvent(0,4000,60,0.7,
                Instrument(timbre = SynthTimbre.VocalFormant,harmonicContent = color))))
            return FloatArray(8000).also { renderer.render(it) }
        }
        val a = render(0.1)
        val b = render(0.9)
        assertTrue(a.all { it.isFinite() })
        assertTrue(a.any { it != 0f })
        assertFalse(a.contentEquals(b))
    }
}
