package elliptic

enum class SoundFamily { Keys, Bass, Strings, Winds, Synths, Percussion, Voices }
enum class SoundUse { Melody, Bass, Harmony, Texture }

data class LibrarySound(val id: String, val label: String, val family: SoundFamily,
    val uses: Set<SoundUse>, val instrument: Instrument, val pack: String? = null)

object InstrumentLibrary {
    private val retired = mapOf("piano" to "steinway-grand", "vibraphone" to "stereo-vibraphone")
    fun isRetired(id: String) = id in retired
    fun migrate(i: Instrument): Instrument {
        val replacement = retired[i.sample] ?: if (i.sample == null && i.timbre == SynthTimbre.DrawbarOrgan)
            "steinway-grand" else null
        val patch = InstrumentCatalog.find(replacement) ?: return i
        return i.copy(sample = patch.id, envelope = patch.envelope,
            timbre = if (i.sample == null) SynthTimbre.Basic else i.timbre)
    }
    private fun family(id: String): SoundFamily = when {
        id in setOf("pizzicato-bass","stereo-growl") -> SoundFamily.Bass
        id in ImportedSounds.families -> ImportedSounds.families.getValue(id)
        id.contains("voice") || id.startsWith("vocal") -> SoundFamily.Voices
        id in setOf("koto","shamisen","psaltery","cello","harp") -> SoundFamily.Strings
        id.startsWith("pipe-organ-") -> SoundFamily.Winds
        id in setOf("flute","shakuhachi","tenor-sax") -> SoundFamily.Winds
        id in setOf("glockenspiel","marimba","xylophone","hard-vibes","stereo-vibraphone","tubular-bells","taiko") -> SoundFamily.Percussion
        id in setOf("clavisynth","fm-piano","digital-piano") -> SoundFamily.Synths
        else -> SoundFamily.Keys
    }
    private fun uses(f: SoundFamily): Set<SoundUse> = when (f) {
        SoundFamily.Voices -> setOf(SoundUse.Texture,SoundUse.Harmony)
        SoundFamily.Winds -> setOf(SoundUse.Melody,SoundUse.Texture)
        SoundFamily.Strings -> setOf(SoundUse.Melody,SoundUse.Harmony,SoundUse.Texture)
        SoundFamily.Percussion -> setOf(SoundUse.Melody,SoundUse.Harmony)
        else -> setOf(SoundUse.Melody,SoundUse.Harmony)
    }
    val sounds: List<LibrarySound> by lazy {
        val patches = InstrumentCatalog.patches.filter { it.id !in retired }.map {
            val family = family(it.id)
            val roles = if (it.id in setOf("pizzicato-bass","stereo-growl")) setOf(SoundUse.Bass)
                else if (it.id.startsWith("pipe-organ-")) setOf(SoundUse.Melody,SoundUse.Harmony,SoundUse.Texture)
                else uses(family)
            LibrarySound(it.id,it.label,family,ImportedSounds.uses[it.id] ?: roles,Instrument(sample = it.id,envelope = it.envelope),it.pack)
        }
        val synths = SynthTimbre.entries.filter { it != SynthTimbre.Basic && it != SynthTimbre.DrawbarOrgan }.map {
            val uses = if (it in setOf(SynthTimbre.WarmBass,SynthTimbre.Reese,SynthTimbre.Growl))
                setOf(SoundUse.Bass) else setOf(SoundUse.Melody,SoundUse.Harmony,SoundUse.Texture)
            LibrarySound("synth-${it.name}",it.name,if (SoundUse.Bass in uses) SoundFamily.Bass else SoundFamily.Synths,uses,Instrument(timbre = it))
        }
        val waves = Wave.entries.map {
            LibrarySound("wave-${it.name}", "${it.name} wave",SoundFamily.Synths,
                setOf(SoundUse.Bass,SoundUse.Melody,SoundUse.Harmony),Instrument(wave = it))
        }
        patches + synths + waves
    }
    fun id(i: Instrument): String = i.sample ?: if (i.timbre == SynthTimbre.Basic) "wave-${i.wave.name}" else "synth-${i.timbre.name}"
    fun available(s: LibrarySound, installed: Set<String>) = s.pack == null || s.pack in installed
}
