package elliptic

/** Acoustic Japanese fusion over a steady, relaxed hip-hop pocket. */
internal fun japaneseChillHop(): GenerationConfig {
    fun sections(vararg types: SectionType) = SectionType.entries.associateWith { it in types }
    fun section(type: SectionType, phrases: Int, energy: Double) =
        ArrangementSection(type,phrases,energy,Voice.entries.toSet(),true)
    fun sample(id: String, gain: Double, pan: Double, cutoff: Double): Instrument =
        Instrument(sample = id,gain = gain,pan = pan,cutoff = cutoff,
            envelope = requireNotNull(InstrumentCatalog.find(id)).envelope)
    val groove = sections(SectionType.Main,SectionType.Build,SectionType.Drop,SectionType.Return)
    val full = sections(SectionType.Main,SectionType.Drop,SectionType.Return)
    val sparse = sections(SectionType.Intro,SectionType.Breakdown,SectionType.Build)
    fun drum(id: String, name: String, parts: Set<Drum>, gain: Double, pan: Double,
             participation: Map<SectionType,Boolean>, room: Double) =
        MusicTrack(id,name,TrackRole.Drums,Instrument(Wave.Sine,gain = gain,pan = pan),
            sections = participation,drumParts = parts,drumGroove = DrumGroove.ChillHop,
            reverbSend = room,evolution = TrackEvolution.Fixed)
    val tracks = listOf(
        drum("kick","Dusty kick",setOf(Drum.Kick),0.88,0.0,groove,0.0),
        drum("snare","Soft snare",setOf(Drum.Snare,Drum.Clap),0.76,0.02,groove,0.08),
        drum("hats","Swing hats",setOf(Drum.Hat,Drum.ClosedHat,Drum.OpenHat),0.49,0.23,groove,0.03),
        drum("rim","Rim accents",setOf(Drum.Rim),0.38,-0.28,full,0.12),
        MusicTrack("bass","Pizzicato bass",TrackRole.Bass,sample("pizzicato-bass",0.66,0.0,2500.0),
            bassPattern = BassPattern.ChillHop,sections = groove,evolution = TrackEvolution.Fixed),
        MusicTrack("keys","Steinway open voicings",TrackRole.Harmony,sample("steinway-grand",0.21,-0.25,4200.0),
            texture = Texture.Metered,density = 0.22,sections = sections(*SectionType.entries.toTypedArray()),
            reverbSend = 0.24,delaySend = 0.04),
        MusicTrack("koto","Koto hook",TrackRole.Melody,sample("koto",0.36,-0.12,6500.0),
            density = 0.29,sections = full,melodyPart = MelodyPart.Hook,
            reverbSend = 0.31,delaySend = 0.16,evolution = TrackEvolution.Fixed),
        MusicTrack("flute","Shakuhachi response",TrackRole.Melody,sample("shakuhachi",0.20,0.30,4400.0),
            density = 0.16,sections = sparse,melodyPart = MelodyPart.Answer,
            reverbSend = 0.40,delaySend = 0.14),
        MusicTrack("shamisen","Shamisen accents",TrackRole.Melody,sample("shamisen",0.12,-0.3,4200.0),
            density = 0.12,sections = sections(SectionType.Build,SectionType.Return),
            melodyPart = MelodyPart.Answer,reverbSend = 0.22,delaySend = 0.07),
        MusicTrack("bell","Distant bell",TrackRole.Melody,sample("glockenspiel",0.065,0.37,3100.0),
            density = 0.08,sections = sections(SectionType.Intro,SectionType.Breakdown,SectionType.Return),
            melodyPart = MelodyPart.Answer,reverbSend = 0.48,delaySend = 0.19),
        MusicTrack("air","Bowed room texture",TrackRole.Atmosphere,sample("psaltery",0.07,0.24,1800.0),
            texture = Texture.Blocks,sections = sparse,reverbSend = 0.42)
    )
    fun sound(id: String) = sample(id,0.6,0.0,8000.0)
    val config = GenerationConfig(tonic = 2,scale = Scale.Hirajoshi,bpm = 78,
        progression = listOf(0,3,4,2),chordSize = 3,chordBars = 2,smoothVoicing = true,harmonicTension = 0.25,
        texture = Texture.Metered,bassPattern = BassPattern.ChillHop,drumGroove = DrumGroove.ChillHop,
        swing = 0.18,density = 0.34,restChance = 0.47,syncopation = 0.42,gate = 0.85,
        motifBars = 2,phraseBars = 4,periodPhrases = 2,variation = 0.16,
        melodyEngine = MelodyEngine.Phrase,pentatonicMelody = false,ornamentChance = 0.16,
        lowOctave = 4,highOctave = 5,stepWeight = 0.96,maxLeap = 7,leapRecovery = 0.9,
        melodyTemperature = 0.85,seed = 934168207,tracks = tracks,
        harmonyRhythm = LayerRhythm(restChance = 0.4,density = 0.35,syncopation = 0.45),
        arrangement = ArrangementSettings(style = ArrangementStyle.Groove,automatic = false,sections = listOf(
            section(SectionType.Intro,2,0.4),section(SectionType.Main,6,0.7),
            section(SectionType.Build,2,0.76),section(SectionType.Return,6,0.82),
            section(SectionType.Breakdown,2,0.38),section(SectionType.Return,6,0.86))),
        evolution = EvolutionSettings(amount = 0.1,phrasesPerChange = 16,maxGroupsPerChange = 2,
            rules = listOf(EvolutionKey.DrumGrooveChoice,EvolutionKey.BassPatternChoice,EvolutionKey.BassSound,
                EvolutionKey.BassPan,EvolutionKey.Tempo).associateWith { EvolutionRule(EvolutionMode.Fixed) },
            melodySets = listOf(InstrumentSet("Japanese acoustic",listOf(sound("koto"),sound("shakuhachi"),sound("shamisen")))),
            harmonySets = listOf(InstrumentSet("Jazz piano",listOf(sound("steinway-grand")))),
            bassSets = listOf(InstrumentSet("Acoustic bass",listOf(sound("pizzicato-bass")))),
            melodySet = "Japanese acoustic",harmonySet = "Jazz piano",bassSet = "Acoustic bass"))
    val mixed = config.withDrumVoicing(DrumGroove.ChillHop).withFactoryDynamics("Japanese Chill Hop")
    return mixed.copy(drumKit = DrumKit.Dusty,drumVariation = 0.42,drumLevel = 0.78,
        loFi = LoFiEffects(warmth = 0.12,noise = 0.0,flutter = 0.0),
        trackMix = mixed.trackMix.copy(spatialMacros = SpatialMacros(space = 0.76,width = 0.9,depth = 0.7),
            roomSettings = mixed.trackMix.roomSettings.copy(room = 0.73,early = 0.55,preDelayMs = 27.0,
                damping = 0.62,wetWidth = 0.9),
            delaySettings = mixed.trackMix.delaySettings.copy(syncBeats = 0.75,delayMode = DelayMode.PingPong,
                feedback = 0.31,wetWidth = 0.85))).validated()
}
