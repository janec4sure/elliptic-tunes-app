package elliptic

/** Factory voicings use the bundled palette so every preset works offline. */
internal fun GenerationConfig.withStageFourSound(name: String): GenerationConfig {
    val kit = when (name) {
        "Liquid DnB" -> DrumKit.Liquid
        "Deep House", "Electronic Dance" -> DrumKit.House
        "Japanese Chill Hop", "R&B Soul" -> DrumKit.Dusty
        else -> DrumKit.Studio
    }
    fun band(low: Double = 0.0, mid: Double = 0.0, high: Double = 0.0) =
        TrackEq(EqBand(low,110.0),EqBand(mid,420.0,0.85),EqBand(high,6500.0))
    val eq = when (name) {
        "Liquid DnB" -> mapOf(TrackRole.Bass to band(low = -0.5,mid = -0.7),
            TrackRole.Drums to band(mid = -0.8,high = 0.7),TrackRole.Harmony to band(low = -1.5,high = 0.5))
        "Deep House" -> mapOf(TrackRole.Drums to band(high = 0.5),
            TrackRole.Harmony to band(low = -1.8,mid = -0.5),TrackRole.Bass to band(mid = 0.7))
        "Japanese Chill Hop", "R&B Soul" -> mapOf(TrackRole.Drums to band(high = -1.5),
            TrackRole.Harmony to band(low = -1.0,high = -0.8))
        "Ambient", "Cinematic", "Reflective", "Koto Dawn", "Bamboo Night" ->
            mapOf(TrackRole.Atmosphere to band(low = -2.0),TrackRole.Harmony to band(low = -1.0))
        else -> mapOf(TrackRole.Drums to band(mid = -0.5),TrackRole.Harmony to band(low = -1.0))
    }
    val parts = tracks.orEmpty().map { t ->
        when {
            name == "Deep House" && t.id == "chord-accent" ->
                t.copy(name = "Clavi stabs",instrument = Instrument(sample = "clavisynth",
                    gain = 0.16,pan = -0.25,cutoff = 3400.0,envelope = InstrumentCatalog.find("clavisynth")!!.envelope))
            name == "Liquid DnB" && t.id == "harmony" ->
                t.copy(instrument = t.instrument.copy(stereoWidth = 1.0,synthSpread = 0.16),
                    reverbSend = 0.16)
            name == "Liquid DnB" && t.id == "atmosphere" ->
                t.copy(instrument = t.instrument.copy(synthSpread = 0.32),reverbSend = 0.28)
            name == "Japanese Chill Hop" && t.id == "harmony" ->
                t.copy(instrument = t.instrument.copy(cutoff = 3400.0),reverbSend = 0.14)
            else -> t
        }
    }.toMutableList()
    fun accent(id: String, label: String, sound: String, role: TrackRole, gain: Double, pan: Double, cutoff: Double) {
        if (parts.size >= MAX_TRACKS || parts.any { it.id == id }) return
        parts += MusicTrack(id,label,role,Instrument(sample = sound,gain = gain,pan = pan,cutoff = cutoff,
            envelope = InstrumentCatalog.find(sound)!!.envelope),density = 0.18,
            texture = Texture.Stabs,reverbSend = 0.12,delaySend = 0.03,
            sections = mapOf(SectionType.Intro to false,SectionType.Breakdown to false))
    }
    when (name) {
        "Liquid DnB" -> accent("key-flecks","Key flecks","clavisynth",TrackRole.Harmony,0.08,-0.3,3900.0)
        "Japanese Chill Hop" -> accent("bell-flecks","Bell flecks","glockenspiel",TrackRole.Melody,0.07,0.25,4600.0)
        "Ambient", "Cinematic" -> accent("bell-flecks","Distant bells","glockenspiel",TrackRole.Atmosphere,0.06,0.3,3000.0)
    }
    return copy(drumKit = kit,tracks = if (tracks == null) null else parts,
        trackMix = trackMix.copy(dynamics = trackMix.dynamics.copy(roleEq = eq))).validated()
}
