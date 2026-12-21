package elliptic

/** Additional parts are voiced for each factory preset. User presets are left untouched. */
internal fun GenerationConfig.expandFactoryTracks(name: String): GenerationConfig {
    val base = migrateTrackMix()
    val tracks = base.resolvedTracks().filter { it.role != TrackRole.Drums && it.participation != TrackParticipation.Off }
        .map { t -> when(t.role) {
            TrackRole.Bass -> t.copy(name = "Bass")
            else -> t
        } }.toMutableList()
    fun sample(id: String, gain: Double, pan: Double, cutoff: Double = 8000.0): Instrument =
        Instrument(sample = id, gain = gain, pan = pan, cutoff = cutoff,
            envelope = requireNotNull(InstrumentCatalog.find(id)).envelope)
    fun synth(timbre: SynthTimbre, gain: Double, pan: Double, cutoff: Double,
              envelope: Envelope) = Instrument(timbre = timbre,gain = gain,pan = pan,
        cutoff = cutoff,envelope = envelope)
    val pluck = Envelope(0.006,0.22,0.35,0.14)
    val pad = Envelope(0.35,0.6,0.72,0.8)
    fun add(id: String, label: String, role: TrackRole, sound: Instrument,
            density: Double? = null, texture: Texture? = null, transpose: Int = 0,
            follows: String? = null, room: Double = 0.1, delay: Double = 0.0,
            sections: Map<SectionType,Boolean> = emptyMap()) {
        tracks += MusicTrack(id,label,role,sound, density = density,texture = texture,
            transpose = transpose,follows = follows,reverbSend = room,delaySend = delay,sections = sections)
    }
    fun answer(label: String, sound: Instrument, transpose: Int = 0) =
        add("answer",label,TrackRole.Melody,sound,density = 0.23,transpose = transpose,
            room = 0.16,delay = 0.05,sections = mapOf(SectionType.Intro to false))
    fun chords(label: String, sound: Instrument, texture: Texture = Texture.Stabs) =
        add("chord-accent",label,TrackRole.Harmony,sound,density = 0.38,texture = texture,room = 0.12)
    fun air(label: String, sound: Instrument) =
        add("air",label,TrackRole.Atmosphere,sound,texture = Texture.Blocks,room = 0.24,
            sections = mapOf(SectionType.Intro to true))
    fun drums(parts: List<Triple<String,String,Set<Drum>>>) {
        if (!drumsEnabled || drumGroove == DrumGroove.Off) return
        for ((id,label,selection) in parts) {
            val pan = when(id) { "hats" -> 0.18; "perc" -> -0.2; else -> 0.0 }
            tracks += MusicTrack(id,label,TrackRole.Drums,Instrument(Wave.Sine,gain = 0.95,pan = pan),
                drumParts = selection,legacy = true,
                reverbSend = when(id) { "snare" -> 0.06; "perc" -> 0.09; else -> 0.0 })
        }
    }
    val kick = Triple("kick","Kick",setOf(Drum.Kick))
    val snare = Triple("snare","Snare / clap",setOf(Drum.Snare,Drum.Clap))
    val hats = Triple("hats","Hats",setOf(Drum.Hat,Drum.ClosedHat,Drum.OpenHat))
    val perc = Triple("perc","Percussion",setOf(Drum.Rim))
    when(name) {
        "Deep House" -> {
            tracks.replaceAllCompat { if (it.id == "harmony") it.copy(name = "Electric keys") else it }
            chords("Organ stabs",synth(SynthTimbre.DrawbarOrgan,0.18,-0.25,3000.0,pluck))
            answer("Plucked answer",synth(SynthTimbre.Pluck,0.16,0.3,4200.0,pluck),12)
            air("Room pad",synth(SynthTimbre.CloudPad,0.12,0.2,1700.0,pad))
        }
        "Pop" -> {
            chords("Rhythm keys",sample("electric-piano",0.2,-0.24,4500.0))
            answer("Guitar response",synth(SynthTimbre.MutedGuitar,0.19,0.27,4800.0,pluck))
        }
        "Rock" -> {
            chords("Rhythm guitar",synth(SynthTimbre.MutedGuitar,0.23,-0.32,3200.0,pluck))
            answer("Lead response",synth(SynthTimbre.Supersaw,0.19,0.28,3600.0,pluck))
        }
        "R&B Soul" -> {
            chords("Soft keys",sample("piano",0.18,-0.22,3800.0))
            answer("Flute response",sample("flute",0.17,0.25,4800.0),12)
            air("Soul pad",synth(SynthTimbre.CloudPad,0.1,0.12,1600.0,pad))
        }
        "Latin Dance" -> {
            chords("Piano montuno",sample("electric-piano",0.2,-0.25,5800.0))
            answer("Flute response",sample("flute",0.18,0.28,6000.0))
        }
        "Electronic Dance" -> {
            chords("Pulse chords",synth(SynthTimbre.Pluck,0.21,-0.25,4100.0,pluck))
            answer("High synth answer",synth(SynthTimbre.Supersaw,0.17,0.28,5000.0,pluck),12)
            air("Synth bed",synth(SynthTimbre.CloudPad,0.12,0.18,2400.0,pad))
        }
        "Japanese Chill Hop" -> {
            chords("Soft piano",sample("piano",0.2,-0.22,3600.0),Texture.Metered)
            answer("Shakuhachi answer",sample("shakuhachi",0.17,0.25,4200.0))
            air("Bowed texture",sample("psaltery",0.1,0.16,1800.0))
        }
        "Ambient" -> {
            air("Slow cloud",synth(SynthTimbre.CloudPad,0.16,-0.35,1300.0,pad))
            answer("Distant flute",sample("flute",0.12,0.34,2500.0),-12)
        }
        "Reflective" -> {
            air("String haze",sample("cello",0.12,0.22,1700.0))
            answer("Distant harp",sample("harp",0.15,0.3,3600.0),12)
        }
        "Cinematic" -> {
            chords("Harp pulses",sample("harp",0.19,-0.25,4700.0),Texture.Arpeggio)
            air("Low strings",sample("cello",0.16,-0.25,1600.0))
            answer("High flute",sample("flute",0.16,0.3,5100.0),12)
        }
        "Koto Dawn" -> {
            chords("Harp accents",sample("harp",0.16,0.28,4800.0),Texture.Arpeggio)
            answer("Shakuhachi",sample("shakuhachi",0.16,0.2,3900.0),-12)
            air("Bowed drone",sample("psaltery",0.1,-0.2,1800.0))
        }
        "Bamboo Night" -> {
            air("Bamboo drone",synth(SynthTimbre.CloudPad,0.12,-0.2,1200.0,pad))
            add("answer","Distant flute",TrackRole.Melody,sample("flute",0.12,0.25,3500.0),
                density = 0.17,transpose = -12,room = 0.25,
                sections = mapOf(SectionType.Intro to false,SectionType.Breakdown to false))
            add("koto","Sparse koto",TrackRole.Harmony,sample("koto",0.12,-0.25,3800.0),
                density = 0.12,texture = Texture.Arpeggio,room = 0.22,
                sections = mapOf(SectionType.Intro to false,SectionType.Breakdown to false,SectionType.Build to false))
        }
        "Playful" -> {
            chords("Piano bounce",sample("piano",0.2,-0.24,6000.0))
            answer("Vibes answer",sample("vibraphone",0.18,0.26,6500.0),12)
            air("Light pad",synth(SynthTimbre.CloudPad,0.1,0.18,2800.0,pad))
        }
        else -> return base
    }
    drums(listOf(kick,snare,hats,perc))
    return base.copy(tracks = tracks).validated()
}

private inline fun <T> MutableList<T>.replaceAllCompat(transform: (T) -> T) {
    for (index in indices) this[index] = transform(this[index])
}
