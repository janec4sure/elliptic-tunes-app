package elliptic

/** Factory sound design. User presets keep their own settings. */
internal fun GenerationConfig.refineFactorySound(name: String): GenerationConfig {
    fun sample(id: String, gain: Double, pan: Double = 0.0, cutoff: Double = 16000.0,
               fx: Effects = Effects()): Instrument {
        val patch = requireNotNull(InstrumentCatalog.find(id))
        return Instrument(sample = id, envelope = patch.envelope, gain = gain, pan = pan, cutoff = cutoff, effects = fx)
    }
    fun synth(timbre: SynthTimbre, gain: Double, env: Envelope, cutoff: Double,
              pan: Double = 0.0, fx: Effects = Effects(), color: Double = 0.5) =
        Instrument(timbre = timbre, gain = gain, envelope = env, cutoff = cutoff,
            pan = pan, effects = fx, harmonicContent = color)
    val smallRoom = Effects(reverb = 0.14, room = 0.32)
    val hall = Effects(reverb = 0.32, room = 0.78)
    val ep = Envelope(0.006,0.55,0.38,0.24)
    val short = Envelope(0.008,0.12,0.42,0.10)
    val warmBass = synth(SynthTimbre.WarmBass,0.68,Envelope(0.012,0.16,0.72,0.10),1350.0)
    return when (name) {
        "Ambient" -> copy(chordBars = 2, chordSize = 4, restChance = 0.55, density = 0.28,
            durations = listOf(WeightedDuration(1920),WeightedDuration(3840,2.0)),
            restDurations = listOf(WeightedDuration(960),WeightedDuration(1920)),
            crossBarTies = true, tieChance = 0.65, contour = Contour.Arch, variation = 0.14,
            melody = synth(SynthTimbre.CloudPad,0.32,Envelope(0.7,0.8,0.75,1.6),3200.0,-0.25,hall,0.7),
            harmony = synth(SynthTimbre.CloudPad,0.27,Envelope(1.1,1.0,0.8,2.2),1800.0,0.3,hall,0.35),
            bass = synth(SynthTimbre.WarmBass,0.42,Envelope(0.45,0.6,0.75,0.9),500.0))
        "Pop" -> copy(chordSize = 3, texture = Texture.Metered, bassPattern = BassPattern.RootFifth,
            bassUnit = 960, restChance = 0.22, density = 0.58, variation = 0.28,
            harmonyRhythm = LayerRhythm(durations = listOf(WeightedDuration(480),WeightedDuration(960,2.0)),
                restChance = 0.22, density = 0.62, syncopation = 0.28),
            melody = sample("piano",0.5,-0.12,8500.0,smallRoom),
            harmony = synth(SynthTimbre.ElectricPiano,0.34,ep,4800.0,0.22,smallRoom),
            bass = warmBass)
        "Rock" -> copy(texture = Texture.Stabs, bassPattern = BassPattern.RootFifth, bassUnit = 960,
            density = 0.64, restChance = 0.20, gate = 0.78, syncopation = 0.18,
            melody = synth(SynthTimbre.Supersaw,0.38,Envelope(0.018,0.16,0.68,0.14),3900.0,-0.12,smallRoom,0.32),
            harmony = Instrument(Wave.Square, envelope = short, gain = 0.30, pan = 0.24, cutoff = 1450.0,
                resonance = 0.8, effects = smallRoom),
            bass = warmBass.copy(gain = 0.76, harmonicContent = 0.9, cutoff = 1900.0))
        "R&B Soul" -> copy(chordSize = 4, harmonicTension = 0.5, swing = 0.16,
            texture = Texture.Metered, bassPattern = BassPattern.ChillHop,
            melody = sample("vibraphone",0.40,-0.2,6500.0,Effects(echo = 0.12, delayMs = 365.0, reverb = 0.24)),
            harmony = synth(SynthTimbre.ElectricPiano,0.43,ep,4200.0,0.23,smallRoom),
            bass = warmBass.copy(cutoff = 950.0))
        "Latin Dance" -> copy(bpm = 108, chordSize = 4, swing = 0.0, bassPattern = BassPattern.ChillHop,
            melody = sample("marimba",0.44,-0.16,7000.0,smallRoom),
            harmony = sample("piano",0.34,0.22,6000.0,smallRoom),
            bass = warmBass.copy(cutoff = 1450.0, harmonicContent = 0.7))
        "Electronic Dance" -> copy(swing = 0.0, chordSize = 3, density = 0.58, restChance = 0.24,
            melody = synth(SynthTimbre.Supersaw,0.40,Envelope(0.012,0.22,0.7,0.18),5700.0,-0.12,
                Effects(echo = 0.18, delayMs = 352.0, feedback = 0.30, reverb = 0.20),0.72),
            harmony = synth(SynthTimbre.Pluck,0.36,short,3100.0,0.24,smallRoom),
            bass = warmBass.copy(gain = 0.82, cutoff = 1500.0, harmonicContent = 0.72))
        "Reflective" -> copy(texture = Texture.Arpeggio, arpUnit = 960, chordBars = 2,
            chordSize = 4, density = 0.30, restChance = 0.48, variation = 0.16,
            durations = listOf(WeightedDuration(960),WeightedDuration(1920,2.0),WeightedDuration(3840)),
            melody = sample("piano",0.40,-0.12,4400.0,hall),
            harmony = sample("harp",0.24,0.26,3600.0,Effects(reverb = 0.24, room = 0.65)),
            bass = warmBass.copy(gain = 0.36, cutoff = 480.0, envelope = Envelope(0.18,0.3,0.7,0.5)))
        "Cinematic" -> copy(texture = Texture.Arpeggio, arpUnit = 480, chordSize = 4,
            chordBars = 2, density = 0.42, restChance = 0.32, variation = 0.30,
            melody = sample("cello",0.44,-0.16,5200.0,hall),
            harmony = synth(SynthTimbre.CloudPad,0.32,Envelope(0.28,0.5,0.7,0.8),2400.0,0.2,hall,0.68),
            bass = warmBass.copy(gain = 0.52, cutoff = 620.0, envelope = Envelope(0.16,0.4,0.8,0.5)))
        "Liquid DnB" -> copy(
            melody = synth(SynthTimbre.Pluck,0.42,Envelope(0.008,0.24,0.45,0.16),6800.0,-0.14,
                Effects(echo = 0.16, delayMs = 259.0, feedback = 0.27, reverb = 0.22)),
            harmony = synth(SynthTimbre.ElectricPiano,0.43,ep,4200.0,0.22,smallRoom),
            bass = Instrument(Wave.Sine,gain = 0.88,cutoff = 420.0,
                envelope = Envelope(0.008,0.12,0.78,0.065)))
        "Deep House" -> copy(
            melody = synth(SynthTimbre.DrawbarOrgan,0.30,Envelope(0.012,0.12,0.72,0.12),4200.0,-0.14,
                Effects(echo = 0.12, delayMs = 369.0, feedback = 0.28, reverb = 0.20, room = 0.42),0.62),
            harmony = synth(SynthTimbre.ElectricPiano,0.37,Envelope(0.006,0.42,0.30,0.19),3800.0,0.24,
                Effects(reverb = 0.20, room = 0.42)),
            bass = warmBass.copy(gain = 0.77, cutoff = 620.0, harmonicContent = 0.38,
                envelope = Envelope(0.008,0.12,0.76,0.065)),
            drumEffects = Effects(reverb = 0.06, room = 0.25))
        "Koto Dawn" -> copy(enabledLayers = setOf(Voice.Melody,Voice.Harmony),
            texture = Texture.Arpeggio, arpUnit = 960, density = 0.32, restChance = 0.38,
            stepWeight = 0.88, variation = 0.18, ornamentChance = 0.12,
            melody = sample("koto",0.48,-0.18,7600.0,Effects(reverb = 0.25, room = 0.66)),
            harmony = sample("harp",0.23,0.22,5500.0,Effects(reverb = 0.30, room = 0.7)))
        "Bamboo Night" -> copy(enabledLayers = setOf(Voice.Melody), density = 0.26, restChance = 0.52,
            crossBarTies = true, tieChance = 0.65, variation = 0.12, ornamentChance = 0.08,
            durations = listOf(WeightedDuration(960),WeightedDuration(1920,2.0),WeightedDuration(3840)),
            melody = sample("shakuhachi",0.50,0.0,6000.0,Effects(reverb = 0.36, room = 0.82)))
        "Japanese Chill Hop" -> copy(
            drumPartEffects = drumPartEffects + (Drum.Rim to Effects(echo = 0.09, delayMs = 240.0, feedback = 0.2)))
        "Playful" -> copy(texture = Texture.Arpeggio, arpUnit = 480, bassPattern = BassPattern.RootFifth,
            bassUnit = 960, density = 0.62, restChance = 0.18, ornamentChance = 0.14,
            melody = sample("marimba",0.46,-0.12,9000.0,Effects(echo = 0.12, delayMs = 240.0, reverb = 0.17)),
            harmony = synth(SynthTimbre.Pluck,0.30,short,5000.0,0.22,smallRoom),
            bass = warmBass.copy(gain = 0.56, cutoff = 1600.0))
        else -> this
    }
}
