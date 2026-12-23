package elliptic

import kotlin.test.*
import kotlinx.serialization.json.Json

class PaletteCatalogTest {
    @Test fun builtInsAndFallbacksRespectEveryRole() {
        for (use in SoundUse.entries) {
            for (name in PaletteCatalog.builtInNames) {
                val sounds = PaletteCatalog.builtIn(name,use)
                assertTrue(sounds.isNotEmpty(), "$name / $use")
                assertTrue(sounds.all { use in it.uses }, "$name / $use")
                val settings = EvolutionSettings().withPalette(use,emptyList(),name)
                val resolved = PaletteCatalog.resolve(settings,use,installed = emptySet())
                assertTrue(resolved.sounds.isNotEmpty())
                assertTrue(resolved.sounds.all { InstrumentLibrary.find(InstrumentLibrary.id(it))?.uses?.contains(use) == true })
            }
            val fallback = PaletteCatalog.resolve(EvolutionSettings(),use,TrackPalette(emptyList()),emptySet())
            assertTrue(fallback.usedFallback)
            val entry = InstrumentLibrary.find(InstrumentLibrary.id(fallback.sounds.single()))!!
            assertNull(entry.pack)
            assertTrue(use in entry.uses)
        }
    }

    @Test fun overridesRequireExplicitExceptionsAndAvailability() {
        val bass = "synth-WarmBass"
        val settings = EvolutionSettings()
        assertTrue(PaletteCatalog.resolve(settings,SoundUse.Melody,TrackPalette(listOf(bass))).usedFallback)
        val allowed = PaletteCatalog.resolve(settings,SoundUse.Melody,TrackPalette(listOf(bass),setOf(bass)))
        assertFalse(allowed.usedFallback)
        assertEquals(bass,InstrumentLibrary.id(allowed.sounds.single()))
        val pack = InstrumentLibrary.find("rk-jrhodes-clean")!!
        assertTrue(PaletteCatalog.resolve(settings,SoundUse.Harmony,TrackPalette(listOf(pack.id)),emptySet()).usedFallback)
        assertFalse(PaletteCatalog.resolve(settings,SoundUse.Harmony,TrackPalette(listOf(pack.id)),setOf(pack.pack!!)).usedFallback)
    }

    @Test fun migrationDropsUnknownAndIneligibleSoundsAndDeduplicates() {
        val old = InstrumentSet("Old",listOf(Instrument(sample = "piano"),Instrument(sample = "steinway-grand"),
            Instrument(sample = "missing"),Instrument(timbre = SynthTimbre.WarmBass)))
        val migrated = PaletteCatalog.migrateSets(listOf(old),SoundUse.Melody).single()
        assertEquals(listOf("steinway-grand"),migrated.sounds.map(InstrumentLibrary::id))
        assertTrue(PaletteCatalog.migrateSets(listOf(InstrumentSet("Lost",listOf(Instrument(sample = "missing")))),SoundUse.Bass).isEmpty())
    }

    @Test fun roleInheritanceAndOverridesRoundTrip() {
        assertEquals(SoundUse.Texture,TrackRole.Atmosphere.soundUse())
        assertEquals(SoundUse.FX,TrackRole.FX.soundUse())
        assertNull(TrackRole.Drums.soundUse())
        val settings = EvolutionSettings(melodySet = "Deep House")
        val track = MusicTrack("lead","Lead",TrackRole.Melody)
        assertEquals(PaletteCatalog.resolve(settings,SoundUse.Melody).sounds,EvolutionSounds.selected(settings,track))
        val custom = track.copy(paletteOverride = TrackPalette(listOf("steinway-grand")))
        val restored = Json.decodeFromString<MusicTrack>(Json.encodeToString(MusicTrack.serializer(),custom))
        assertEquals(custom,restored)
        assertEquals(listOf("steinway-grand"),EvolutionSounds.selected(settings,restored).map(InstrumentLibrary::id))
    }

    @Test fun featuredPresetsUseNamedRolePalettes() {
        for (name in listOf("Neuro DnB","Deep House")) {
            val settings = FactoryPresets.all.getValue(name).evolution
            for (use in SoundUse.entries) {
                assertEquals(name,PaletteCatalog.selectedName(settings,use))
                assertFalse(PaletteCatalog.resolve(settings,use,installed = emptySet()).usedFallback)
            }
        }
    }
}
