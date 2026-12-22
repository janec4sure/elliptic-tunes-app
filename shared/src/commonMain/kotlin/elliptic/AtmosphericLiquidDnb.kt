package elliptic

/** A spacious liquid arrangement. The voices live in the optional Atmospheric Voices pack. */
internal fun atmosphericLiquidDnb(): GenerationConfig {
    val name = "Atmospheric Liquid DnB"
    fun sections(vararg types: SectionType) = SectionType.entries.associateWith { it in types }
    val groove = sections(SectionType.Main,SectionType.Build,SectionType.Drop,SectionType.Return)
    val drops = sections(SectionType.Drop,SectionType.Return)
    val space = sections(SectionType.Intro,SectionType.Breakdown,SectionType.Main,SectionType.Return)
    val short = Envelope(0.008,0.18,0.4,0.13)
    val slow = Envelope(0.38,0.6,0.72,0.95)
    fun synth(t: SynthTimbre,g: Double,pan: Double,cut: Double,env: Envelope,
              color: Double = 0.5,spread: Double = 0.0) =
        Instrument(timbre = t,gain = g,pan = pan,cutoff = cut,envelope = env,
            harmonicContent = color,synthSpread = spread)
    fun sample(id: String,g: Double,pan: Double,cut: Double) = Instrument(sample = id,gain = g,pan = pan,
        cutoff = cut,envelope = requireNotNull(InstrumentCatalog.find(id)).envelope)
    fun drum(id: String,label: String,parts: Set<Drum>,g: Double,pan: Double,send: Double,
             participation: Map<SectionType,Boolean>) =
        MusicTrack(id,label,TrackRole.Drums,Instrument(Wave.Sine,gain = g,pan = pan),
            sections = participation,drumParts = parts,drumGroove = DrumGroove.DrumAndBass,
            reverbSend = send,evolution = TrackEvolution.Fixed)
    val tracks = listOf(
        drum("kick","Kick",setOf(Drum.Kick),0.87,0.0,0.0,groove),
        drum("snare","Snare",setOf(Drum.Snare,Drum.Clap),0.80,0.0,0.08,groove),
        drum("tops","Rolling tops",setOf(Drum.Hat,Drum.ClosedHat,Drum.OpenHat),0.44,0.23,0.06,groove),
        drum("perc","Ghost percussion",setOf(Drum.Rim),0.35,-0.32,0.14,drops),
        MusicTrack("sub","Sub",TrackRole.Bass,Instrument(Wave.Sine,gain = 0.68,cutoff = 150.0,
            envelope = Envelope(0.012,0.12,0.83,0.08)),bassPattern = BassPattern.DrumAndBass,
            sections = groove,evolution = TrackEvolution.Fixed),
        MusicTrack("mid","Warm bass harmonics",TrackRole.Bass,synth(SynthTimbre.WarmBass,0.23,0.0,1250.0,short,0.8),
            follows = "sub",transpose = 12,sections = groove,evolution = TrackEvolution.Fixed),
        MusicTrack("piano","Grand piano",TrackRole.Harmony,sample("stereo-piano",0.18,-0.19,4800.0),
            texture = Texture.Blocks,sections = space,reverbSend = 0.23),
        MusicTrack("keys","Electric keys",TrackRole.Harmony,sample("electric-piano",0.17,0.22,3900.0),
            texture = Texture.Stabs,sections = groove,reverbSend = 0.13,delaySend = 0.06),
        MusicTrack("vibes","Vibraphone accents",TrackRole.Harmony,sample("stereo-vibraphone",0.09,-0.34,4500.0),
            texture = Texture.Metered,density = 0.2,sections = drops,reverbSend = 0.25,delaySend = 0.12),
        MusicTrack("lead","Soft synth reply",TrackRole.Melody,synth(SynthTimbre.Pluck,0.19,0.15,3800.0,short,0.5,0.25),
            melodyPart = MelodyPart.Answer,sections = groove,reverbSend = 0.18,delaySend = 0.14),
        MusicTrack("bell","Bell fragments",TrackRole.Melody,sample("glockenspiel",0.08,-0.27,4200.0),
            melodyPart = MelodyPart.Flow,sections = sections(SectionType.Intro,SectionType.Breakdown),
            reverbSend = 0.31,delaySend = 0.18),
        MusicTrack("chop","Soul organ hook",TrackRole.Melody,
            synth(SynthTimbre.DrawbarOrgan,0.24,-0.06,4200.0,Envelope(0.012,0.18,0.72,0.14),0.55,0.12),
            melodyPart = MelodyPart.Hook,sections = sections(SectionType.Main,SectionType.Drop,SectionType.Return),
            reverbSend = 0.16,delaySend = 0.13,evolution = TrackEvolution.Fixed),
        MusicTrack("bloom","Vocal air",TrackRole.Atmosphere,sample("voice-bloom",0.10,0.29,3600.0),
            transpose = 24,texture = Texture.Blocks,sections = space,reverbSend = 0.38),
        MusicTrack("velvet","Low vocal harmony",TrackRole.Harmony,sample("voice-velvet",0.075,-0.13,2800.0),
            transpose = 12,texture = Texture.Blocks,sections = sections(SectionType.Breakdown,SectionType.Return),
            reverbSend = 0.27),
        MusicTrack("pad","Wide pad",TrackRole.Atmosphere,synth(SynthTimbre.CloudPad,0.10,0.0,2100.0,slow,0.6,0.85),
            texture = Texture.Blocks,sections = space,reverbSend = 0.26),
        MusicTrack("spark","Distant vocal echoes",TrackRole.FX,sample("voice-echo",0.07,0.36,3100.0),
            sections = sections(SectionType.Build,SectionType.Return),reverbSend = 0.38,delaySend = 0.22)
    )
    fun section(type: SectionType,phrases: Int,energy: Double,drums: Boolean) =
        ArrangementSection(type,phrases,energy,Voice.entries.toSet(),drums)
    val config = GenerationConfig(tonic = 2,scale = Scale.Dorian,bpm = 174,
        progression = listOf(0,3,5,4),chordSize = 4,smoothVoicing = true,
        melodyEngine = MelodyEngine.Phrase,leapRecovery = 0.8,melodyTemperature = 0.85,
        texture = Texture.Stabs,bassPattern = BassPattern.DrumAndBass,drumGroove = DrumGroove.DrumAndBass,
        drumKit = DrumKit.Liquid,drumLevel = 0.88,drumVariation = 0.48,drumTone = 0.53,
        swing = 0.035,density = 0.4,restChance = 0.47,syncopation = 0.6,
        motifBars = 2,phraseBars = 4,periodPhrases = 2,lowOctave = 4,highOctave = 5,
        gate = 0.8,stepWeight = 0.88,maxLeap = 7,seed = 172904631,tracks = tracks,
        harmonyRhythm = LayerRhythm(restChance = 0.45,density = 0.35,syncopation = 0.62),
        arrangement = ArrangementSettings(style = ArrangementStyle.Dance,automatic = false,sections = listOf(
            section(SectionType.Intro,2,0.4,false),section(SectionType.Main,4,0.74,true),
            section(SectionType.Build,2,0.83,true),section(SectionType.Drop,8,0.94,true),
            section(SectionType.Breakdown,4,0.42,false),section(SectionType.Return,8,0.97,true))),
        evolution = EvolutionSettings(amount = 0.10,phrasesPerChange = 16,maxGroupsPerChange = 2,
            rules = listOf(EvolutionKey.DrumGrooveChoice,EvolutionKey.BassPatternChoice,EvolutionKey.BassSound,
                EvolutionKey.Tempo).associateWith { EvolutionRule(EvolutionMode.Fixed) },
            melodySets = listOf(InstrumentSet(name,tracks.filter { it.role == TrackRole.Melody }.map { it.instrument })),
            harmonySets = listOf(InstrumentSet(name,tracks.filter { it.role == TrackRole.Harmony }.map { it.instrument })),
            melodySet = name,harmonySet = name))
    val mixed = config.withFactoryDynamics("Liquid DnB")
    return mixed.copy(trackMix = mixed.trackMix.copy(
        spatialMacros = SpatialMacros(space = 0.72,width = 0.9,depth = 0.68),
        roomSettings = mixed.trackMix.roomSettings.copy(room = 0.74,early = 0.42,preDelayMs = 35.0,wetWidth = 0.9),
        delaySettings = mixed.trackMix.delaySettings.copy(syncBeats = 0.75,delayMode = DelayMode.PingPong,
            feedback = 0.36))).validated()
}
