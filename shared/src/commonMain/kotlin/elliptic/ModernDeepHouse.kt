package elliptic

/** Original melodic house arrangement. Drum parts share a groove and the house kit. */
internal fun modernDeepHouse(): GenerationConfig {
    fun synth(timbre: SynthTimbre, gain: Double, pan: Double, cutoff: Double,
              envelope: Envelope, color: Double = 0.5, spread: Double = 0.0) =
        Instrument(timbre = timbre,gain = gain,pan = pan,cutoff = cutoff,envelope = envelope,
            harmonicContent = color,synthSpread = spread)
    fun sample(id: String, gain: Double, pan: Double, cutoff: Double, spread: Double = 0.0) =
        Instrument(sample = id,gain = gain,pan = pan,cutoff = cutoff,synthSpread = spread,
            envelope = requireNotNull(InstrumentCatalog.find(id)).envelope)
    val pluck = Envelope(0.009,0.22,0.28,0.16)
    val pad = Envelope(0.38,0.6,0.7,0.85)
    val open = setOf(SectionType.Main,SectionType.Build,SectionType.Drop,SectionType.Return)
    fun only(vararg sections: SectionType) = SectionType.entries.associateWith { it in sections }
    fun drum(id: String, label: String, parts: Set<Drum>, gain: Double, pan: Double, sections: Map<SectionType,Boolean> = emptyMap()) =
        MusicTrack(id,label,TrackRole.Drums,Instrument(Wave.Sine,gain = gain,pan = pan),
            drumParts = parts,sections = sections,evolution = TrackEvolution.Fixed)
    val tracks = listOf(
        drum("kick","House kick",setOf(Drum.Kick),0.88,0.0),
        drum("clap","Clap",setOf(Drum.Clap,Drum.Snare),0.68,0.03),
        drum("hats","Shuffled tops",setOf(Drum.Hat,Drum.ClosedHat,Drum.OpenHat),0.53,0.22),
        drum("perc","Rim accents",setOf(Drum.Rim),0.43,-0.3,only(SectionType.Main,SectionType.Drop,SectionType.Return)),
        MusicTrack("bass","Rolling bass",TrackRole.Bass,
            synth(SynthTimbre.WarmBass,0.68,0.0,1150.0,Envelope(0.008,0.14,0.68,0.08),0.7),
            bassPattern = BassPattern.House,sections = only(*open.toTypedArray())),
        MusicTrack("keys","Piano chords",TrackRole.Harmony,sample("stereo-piano",0.27,-0.18,4800.0),
            texture = Texture.Stabs,reverbSend = 0.13,delaySend = 0.035),
        MusicTrack("pulse","Muted synth pulse",TrackRole.Harmony,
            synth(SynthTimbre.Pluck,0.15,0.27,3200.0,pluck,0.42,0.2),texture = Texture.Arpeggio,
            density = 0.28,reverbSend = 0.1,delaySend = 0.1,sections = only(SectionType.Build,SectionType.Drop,SectionType.Return)),
        MusicTrack("hook","Melodic hook",TrackRole.Melody,
            sample("steinway-grand",0.25,0.06,5900.0),
            reverbSend = 0.17,delaySend = 0.13,melodyPart = MelodyPart.Hook,sections = only(SectionType.Main,SectionType.Drop,SectionType.Return)),
        MusicTrack("air","Wide pad",TrackRole.Atmosphere,
            synth(SynthTimbre.CloudPad,0.13,-0.12,2100.0,pad,0.55,0.8),
            texture = Texture.Blocks,density = 0.24,reverbSend = 0.3),
        MusicTrack("vocal","Vocal answer",TrackRole.Melody,sample("vocal-cut",0.14,0.28,4600.0),
            density = 0.16,reverbSend = 0.25,delaySend = 0.18,melodyPart = MelodyPart.Answer,
            sections = only(SectionType.Build,SectionType.Return)),
        MusicTrack("vocal-air","Vocal haze",TrackRole.Atmosphere,
            synth(SynthTimbre.VocalFormant,0.09,-0.3,2900.0,pad,0.7,0.55),
            texture = Texture.Blocks,density = 0.16,reverbSend = 0.33,
            sections = only(SectionType.Intro,SectionType.Breakdown,SectionType.Return))
    )
    fun section(type: SectionType, phrases: Int, energy: Double, drums: Boolean) =
        ArrangementSection(type,phrases,energy,Voice.entries.toSet(),drums)
    val config = GenerationConfig(tonic = 5,scale = Scale.Dorian,bpm = 123,
        leapRecovery = 0.7,melodyTemperature = 0.85,
        progression = listOf(0,0,3,1),chordSize = 4,smoothVoicing = true,harmonicTension = 0.42,
        texture = Texture.Stabs,bassPattern = BassPattern.House,drumGroove = DrumGroove.DeepHouse,
        drumKit = DrumKit.House,drumLevel = 0.88,drumVariation = 0.19,drumTone = 0.48,
        swing = 0.045,restChance = 0.42,density = 0.29,syncopation = 0.52,
        chordWeight = 0.88,variation = 0.14,motifBars = 2,phraseBars = 4,periodPhrases = 2,
        lowOctave = 4,highOctave = 5,stepWeight = 0.87,maxLeap = 7,gate = 0.81,
        harmonyRhythm = LayerRhythm(restChance = 0.43,density = 0.45,syncopation = 0.66),
        seed = 731926405,tracks = tracks,
        arrangement = ArrangementSettings(style = ArrangementStyle.Dance,automatic = false,sections = listOf(
            section(SectionType.Intro,2,0.55,true),section(SectionType.Main,4,0.76,true),
            section(SectionType.Build,2,0.83,true),section(SectionType.Drop,4,0.95,true),
            section(SectionType.Breakdown,2,0.43,false),section(SectionType.Main,4,0.76,true),
            section(SectionType.Return,4,0.9,true))),
        evolution = EvolutionSettings(amount = 0.10,phrasesPerChange = 16,maxGroupsPerChange = 2,
            rules = mapOf(EvolutionKey.MelodySound to EvolutionRule(EvolutionMode.Evolving),
                EvolutionKey.BassSound to EvolutionRule(EvolutionMode.Evolving),
                EvolutionKey.HarmonySound to EvolutionRule(EvolutionMode.Evolving)),
            melodySet = "Deep House",bassSet = "Deep House",harmonySet = "Deep House",
            extraSelections = mapOf(SoundUse.Texture to "Deep House", SoundUse.FX to "Deep House")))
    return config.withFactorySpatial("Deep House").withFactoryDynamics("Deep House").copy(
        trackMix = config.withFactorySpatial("Deep House").withFactoryDynamics("Deep House").trackMix.let { mix ->
            mix.copy(dynamics = mix.dynamics.copy(roleEq = mapOf(
                TrackRole.Bass to TrackEq(low = EqBand(-0.5,110.0),mid = EqBand(-0.7,420.0)),
                TrackRole.Harmony to TrackEq(low = EqBand(-1.5,110.0)),
                TrackRole.Drums to TrackEq(high = EqBand(0.5,6500.0)))))
        }).validated()
}
