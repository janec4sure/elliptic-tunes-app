package elliptic

/** GM program numbers are zero-based internally. */
data class SamplePatch(val id: String, val label: String, val program: Int?, val roots: Map<String,Int>,
    val sustained: Boolean = false, val envelope: Envelope = Envelope(0.004,0.12,1.0,0.18),
    val stereo: Boolean = false, val pack: String? = null,
    val velocityBands: Map<String,IntRange> = emptyMap(), val loops: Map<String,IntRange> = emptyMap(),
    val keyRanges: Map<String,IntRange> = emptyMap())

object InstrumentCatalog {
    private val cRoots = mapOf("C3" to 48,"C4" to 60,"C5" to 72)
    val patches = listOf(
        // Freesound CC0 stereo recording. Pitch is approximate for this modulated one-shot.
        SamplePatch("stereo-growl","Legacy growl · FX one-shot",null,mapOf("D2" to 38),
            envelope = Envelope(0.006,0.12,0.72,0.08),stereo = true),
        SamplePatch("pizzicato-bass","Contrabass · Pizzicato",null,
            // VSCO labels contrabass at written pitch. Roots here use sounding MIDI pitch.
            mapOf("E1" to 40,"A1" to 45,"Cs2" to 49,"E2" to 52,"Gs2" to 56,"B2" to 59),
            envelope = Envelope(0.004,0.2,0.85,0.12),pack = "acoustic-bass"),
        SamplePatch("pipe-organ-quiet","Pipe organ · Quiet",null,
            mapOf("C3" to 48,"Fs3" to 54,"C4" to 60,"Fs4" to 66,"C5" to 72),true,
            Envelope(0.035,0.1,0.95,0.18),pack = "organ-keys"),
        SamplePatch("pipe-organ-full","Pipe organ · Full",null,
            mapOf("C3" to 48,"Fs3" to 54,"C4" to 60,"Fs4" to 66,"C5" to 72),true,
            Envelope(0.025,0.1,0.95,0.16),pack = "organ-keys"),
        SamplePatch("voice-glint","Voice · Glint chop",null,mapOf("C5" to 72),
            envelope = Envelope(0.008,0.12,0.62,0.12),pack = "atmospheric-voices"),
        SamplePatch("voice-bloom","Voice · Bloom sustain",null,mapOf("Db5" to 73),
            sustained = true,envelope = Envelope(0.18,0.3,0.8,0.65),pack = "atmospheric-voices"),
        SamplePatch("voice-velvet","Voice · Velvet harmony",null,mapOf("C4" to 60),
            sustained = true,envelope = Envelope(0.14,0.3,0.75,0.5),pack = "atmospheric-voices"),
        SamplePatch("voice-echo","Voice · Echo chop",null,mapOf("C4" to 60),
            envelope = Envelope(0.01,0.14,0.5,0.16),pack = "atmospheric-voices"),
        SamplePatch("vocal-ah","Wordless vocal · Ah",null,mapOf("A3" to 57,"C4" to 60,"A4" to 69),
            sustained = true,envelope = Envelope(0.035,0.14,0.9,0.28)),
        SamplePatch("vocal-cut","Vocal cut · Ah",null,mapOf("A3" to 57,"C4" to 60,"A4" to 69),
            envelope = Envelope(0.012,0.15,0.72,0.18)),
        SamplePatch("clavisynth","Clavisynth",null,cRoots),
        SamplePatch("glockenspiel","Glockenspiel",null,mapOf("G4" to 67,"G5" to 79)),
        SamplePatch("upright-piano","Upright piano",null,cRoots,pack = "organic-colors"),
        SamplePatch("tenor-sax","Tenor sax",null,cRoots,true,Envelope(0.04,0.12,0.9,0.2),pack = "organic-colors"),
        SamplePatch("harpsichord","Harpsichord",null,cRoots,pack = "organic-colors"),
        SamplePatch("xylophone","Xylophone",null,mapOf("C4" to 60,"C5" to 72),pack = "organic-colors"),
        SamplePatch("fm-piano","FM piano",null,cRoots,pack = "digital-keys"),
        SamplePatch("digital-piano","Digital piano",null,cRoots,pack = "digital-keys"),
        SamplePatch("hard-vibes","Hard mallet vibes",null,mapOf("C3" to 48,"C5" to 72),pack = "bells-and-mallets"),
        SamplePatch("tubular-bells","Tubular bells",null,mapOf("C3" to 48,"C4" to 60),pack = "bells-and-mallets"),
        SamplePatch("steinway-grand","Steinway B grand",0,
            listOf("C3" to 48,"Fs3" to 54,"C4" to 60,"Fs4" to 66,"C5" to 72,"Fs5" to 78)
                .flatMap { (label,root) -> (2..4).map { v -> "${label}_v$v" to root } }.toMap(),stereo = true,
            velocityBands = (2..4).flatMap { v ->
                listOf("C3","Fs3","C4","Fs4","C5","Fs5").map { "${it}_v$v" to
                    when(v) { 2 -> 0..49; 3 -> 50..94; else -> 95..127 } }
            }.toMap(),
            envelope = Envelope(0.004,0.18,0.96,0.3)),
        SamplePatch("stereo-piano","Stereo grand piano",0,cRoots,stereo = true),
        SamplePatch("stereo-vibraphone","Stereo vibraphone",11,mapOf("C3" to 48,"C5" to 72),stereo = true),
        SamplePatch("piano","Piano",0,cRoots),
        SamplePatch("electric-piano","Electric piano",4,cRoots),
        SamplePatch("marimba","Marimba",12,mapOf("F3" to 53,"C4" to 60,"B4" to 71)),
        SamplePatch("psaltery","Bowed psaltery",null,mapOf("As3" to 58,"C4" to 60,"C5" to 72),true,Envelope()),
        SamplePatch("koto","Koto",107,cRoots),
        SamplePatch("shamisen","Shamisen",106,cRoots),
        SamplePatch("shakuhachi","Shakuhachi",77,cRoots,true,Envelope(0.04,0.12,0.9,0.2)),
        SamplePatch("taiko","Taiko drum",116,cRoots),
        SamplePatch("flute","Flute",73,cRoots,true,Envelope(0.04,0.12,0.9,0.2)),
        SamplePatch("cello","Cello",42,cRoots,true,Envelope(0.06,0.15,0.9,0.25)),
        SamplePatch("harp","Orchestral harp",46,cRoots),
        SamplePatch("vibraphone","Vibraphone",11,cRoots)
    ) + ImportedSounds.patches
    fun find(id: String?) = patches.firstOrNull { it.id == id }
    fun instrument(patch: SamplePatch, previous: Instrument) = previous.copy(sample = patch.id, envelope = patch.envelope)
}
