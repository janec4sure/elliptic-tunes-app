package elliptic

enum class SoundFamily { Keys, Bass, Strings, Winds, Synths, Percussion, Voices }
enum class SoundUse { Melody, Bass, Harmony, Texture, FX }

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
    // Eligibility is deliberately independent of the browsing family.
    private val melodicKeys = setOf(SoundUse.Melody, SoundUse.Harmony)
    private val sampleUses: Map<String, Set<SoundUse>> = buildMap {
        for (id in listOf("steinway-grand","stereo-piano","electric-piano","upright-piano",
            "harpsichord","fm-piano","digital-piano","clavisynth","harp","koto","shamisen",
            "stereo-vibraphone","marimba","xylophone","hard-vibes","glockenspiel")) put(id, melodicKeys)
        for (id in listOf("flute","shakuhachi","tenor-sax","cello","psaltery"))
            put(id, setOf(SoundUse.Melody, SoundUse.Texture))
        for (id in listOf("pipe-organ-quiet","pipe-organ-full"))
            put(id, setOf(SoundUse.Harmony, SoundUse.Texture))
        for (id in listOf("vocal-ah","vocal-cut","voice-glint","voice-bloom","voice-velvet","voice-echo"))
            put(id, setOf(SoundUse.Melody, SoundUse.Texture, SoundUse.FX))
        for (id in listOf("tubular-bells","taiko")) put(id, setOf(SoundUse.FX))
        put("pizzicato-bass", setOf(SoundUse.Bass))
    }
    val sounds: List<LibrarySound> by lazy {
        // Keep the old one-shot loadable for saved presets, outside pitched sound selection.
        val patches = InstrumentCatalog.patches.filter { it.id !in retired && it.id != "stereo-growl" }.map {
            val family = family(it.id)
            val roles = sampleUses[it.id].orEmpty()
            LibrarySound(it.id,it.label,family,ImportedSounds.uses[it.id] ?: roles,Instrument(sample = it.id,envelope = it.envelope),it.pack)
        }
        val synths = SynthTimbre.entries.filter { it != SynthTimbre.Basic && it != SynthTimbre.DrawbarOrgan }.map {
            val uses = if (it in setOf(SynthTimbre.WarmBass,SynthTimbre.Reese,SynthTimbre.Growl,
                    SynthTimbre.FoundationSub,SynthTimbre.FoundationMid))
                setOf(SoundUse.Bass) else when (it) {
                    SynthTimbre.CloudPad -> setOf(SoundUse.Harmony,SoundUse.Texture)
                    SynthTimbre.VocalFormant -> setOf(SoundUse.Melody,SoundUse.Texture,SoundUse.FX)
                    else -> setOf(SoundUse.Melody,SoundUse.Harmony,SoundUse.FX)
                }
            val label = when(it) {
                SynthTimbre.FoundationSub -> "Sub · Sine"
                SynthTimbre.FoundationMid -> "Mid bass · Synth"
                else -> it.name
            }
            val sound = when(it) {
                SynthTimbre.FoundationSub -> Instrument(timbre = it, envelope = Envelope(0.009,0.12,0.85,0.07))
                SynthTimbre.FoundationMid -> Instrument(timbre = it,cutoff = 2600.0,stereoWidth = 0.7,
                    envelope = Envelope(0.008,0.13,0.58,0.08))
                else -> Instrument(timbre = it)
            }
            LibrarySound("synth-${it.name}",label,if (SoundUse.Bass in uses) SoundFamily.Bass else SoundFamily.Synths,uses,sound)
        }
        val waves = Wave.entries.map {
            LibrarySound("wave-${it.name}", "${it.name} wave",SoundFamily.Synths,
                if (it == Wave.Sine || it == Wave.Triangle) setOf(SoundUse.Bass,SoundUse.Melody,SoundUse.Harmony)
                else setOf(SoundUse.Melody,SoundUse.Harmony,SoundUse.FX),Instrument(wave = it))
        }
        val bassPatches = BassPatch.entries.map { patch ->
            LibrarySound("bass-patch-${patch.name}",patch.label,SoundFamily.Bass,setOf(SoundUse.Bass),
                patch.applyTo(Instrument(stereoWidth = 0.7)))
        }
        patches + synths + bassPatches + waves
    }
    fun id(i: Instrument): String = i.sample ?: if (i.timbre == SynthTimbre.FoundationMid && i.bassDesign.patch != null)
        "bass-patch-${i.bassDesign.patch.name}"
        else if (i.timbre == SynthTimbre.Basic) "wave-${i.wave.name}" else "synth-${i.timbre.name}"
    fun find(id: String): LibrarySound? = sounds.firstOrNull { it.id == id }
    fun eligible(id: String, use: SoundUse, exceptions: Set<String> = emptySet()): Boolean =
        find(id)?.let { use in it.uses || id in exceptions } == true
    fun available(s: LibrarySound, installed: Set<String>) = s.pack == null || s.pack in installed
}
