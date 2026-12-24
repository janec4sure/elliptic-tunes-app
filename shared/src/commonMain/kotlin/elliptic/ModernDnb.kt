package elliptic

/** Four independent factory compositions, sharing only construction helpers. */
internal val modernDnbNames = listOf("Dancefloor DnB","Neuro DnB","Dance DnB","Dancehall DnB")
internal val breakStyleNames = listOf("Jungle DnB","Drumfunk DnB")

/** Starter arrangements for the break player. Full style curation remains a later phase. */
internal fun breakStyleDnb(drumfunk: Boolean): GenerationConfig {
    val base = modernDnb("Dancefloor DnB")
    val groove = DrumGroove.DrumAndBass
    return base.copy(bpm = if (drumfunk) 170 else 164,drumGroove = groove,dnbPhrasePlanner = true,
        drumVariation = if (drumfunk) 0.72 else 0.48,seed = if (drumfunk) 538281 else 817432,
        tracks = base.tracks?.map { t -> if (t.role == TrackRole.Drums) t.copy(drumGroove = groove) else t },
        dnbDrumDetail = DnbDrumDetail(enabled = true,intensity = 0.7,ghosts = 0.7,
            fills = if (drumfunk) 0.7 else 0.5,swing = if (drumfunk) 0.16 else 0.08),
        breakSettings = BreakSettings(enabled = true,allowEvolution = true,
            intensity = if (drumfunk) 0.7 else 0.6,variation = if (drumfunk) 0.85 else 0.55)
    ).withBreakTrack()
}

/** Upgrade unchanged factory selections while preserving edited compositions. */
internal fun GenerationConfig.upgradeFactoryArrangement(): GenerationConfig {
    val anchors = mapOf("Dancefloor DnB" to "hook","Neuro DnB" to "metal",
        "Dance DnB" to "hook","Dancehall DnB" to "vocal")
    for ((name,id) in anchors) {
        val current = FactoryPresets.all[name] ?: continue
        val previous = current.copy(tracks = current.tracks?.map { t ->
            if (t.id == id) t.copy(sections = t.sections+(SectionType.Breakdown to false)) else t
        }).validated().copy(seed = seed,volume = volume)
        if (validated() == previous) return current.copy(seed = seed,volume = volume)
        if (name == "Neuro DnB") {
            for (breakdown in listOf(false,true)) {
                val old = current.copy(tracks = current.tracks?.map { t ->
                    if (t.id != id) t else t.copy(name = "Metallic motif",
                        instrument = Instrument(timbre = SynthTimbre.Growl,gain = 0.17,pan = -0.16,
                            cutoff = 4800.0,envelope = Envelope(0.006,0.16,0.34,0.10),harmonicContent = 0.8),
                        reverbSend = 0.0,sections = t.sections+(SectionType.Breakdown to breakdown))
                }).validated().copy(seed = seed,volume = volume)
                if (validated() == old) return current.copy(seed = seed,volume = volume)
            }
        }
    }
    return this
}

internal fun modernDnb(name: String): GenerationConfig {
    val index = modernDnbNames.indexOf(name)
    require(index >= 0)
    val bassPattern = listOf(BassPattern.Dancefloor,BassPattern.Neuro,BassPattern.DanceDnB,BassPattern.Dancehall)[index]
    val groove = listOf(DrumGroove.Dancefloor,DrumGroove.Neuro,DrumGroove.DanceDnB,DrumGroove.Dancehall)[index]
    val pluck = Envelope(0.006,0.16,0.34,0.10)
    val stab = Envelope(0.008,0.13,0.58,0.08)
    val pad = Envelope(0.3,0.5,0.65,0.65)
    fun synth(t: SynthTimbre,g: Double,pan: Double,cut: Double,env: Envelope,color: Double = 0.5,spread: Double = 0.0) =
        Instrument(timbre = t,gain = g,pan = pan,cutoff = cut,envelope = env,harmonicContent = color,synthSpread = spread)
    fun sample(id: String,g: Double,pan: Double,cut: Double) = Instrument(sample = id,gain = g,pan = pan,
        cutoff = cut,envelope = requireNotNull(InstrumentCatalog.find(id)).envelope)
    fun sections(vararg types: SectionType) = SectionType.entries.associateWith { it in types }
    val full = sections(SectionType.Main,SectionType.Drop,SectionType.Return,SectionType.Build)
    val drops = sections(SectionType.Drop,SectionType.Return)
    val tracks = mutableListOf<MusicTrack>()
    fun drum(id: String,label: String,parts: Set<Drum>,gain: Double,pan: Double,send: Double = 0.0) {
        tracks += MusicTrack(id,label,TrackRole.Drums,Instrument(Wave.Sine,gain = gain,pan = pan),
            drumParts = parts,drumGroove = groove,reverbSend = send,evolution = TrackEvolution.Fixed)
    }
    drum("kick","Kick",setOf(Drum.Kick),0.91,0.0)
    drum("snare","Backbeat",setOf(Drum.Snare,Drum.Clap),0.84,0.0,0.07)
    drum("tops","Hats",setOf(Drum.Hat,Drum.ClosedHat,Drum.OpenHat),0.48,0.19)
    drum("perc","Percussion",setOf(Drum.Rim),if (index == 3) 0.67 else 0.38,-0.25,0.08)
    tracks += MusicTrack("sub","Sub",TrackRole.Bass,
        synth(if (index == 1) SynthTimbre.FoundationSub else SynthTimbre.Basic,
            if (index == 1) 0.68 else 0.72,0.0,160.0,Envelope(0.009,0.12,0.85,0.07)).copy(wave = Wave.Sine),
        bassPattern = bassPattern,sections = full,evolution = TrackEvolution.Fixed)
    tracks += MusicTrack("mid","Mid bass",TrackRole.Bass,
        if (index == 1) synth(SynthTimbre.FoundationMid,0.58,0.0,2600.0,stab,0.65)
            .copy(stereoWidth = 0.85,bassDesign = BassDesign(character = BassCharacter.Neuro)) else
            synth(SynthTimbre.Reese,0.29,0.0,2100.0,stab,0.65),follows = if (index == 1) null else "sub",
        bassPattern = if (index == 1) BassPattern.NeuroMid else null,transpose = 12,sections = full)
    when(index) {
        0 -> {
            tracks += MusicTrack("hook","Synth hook",TrackRole.Melody,synth(SynthTimbre.Supersaw,0.28,-0.1,4900.0,pluck,0.6,0.45),
                melodyPart = MelodyPart.Hook,sections = full+(SectionType.Breakdown to true),reverbSend = 0.19,delaySend = 0.12)
            tracks += MusicTrack("chords","Chord pulse",TrackRole.Harmony,synth(SynthTimbre.Pluck,0.17,0.22,3400.0,stab),
                texture = Texture.Stabs,sections = drops,reverbSend = 0.14)
            tracks += MusicTrack("air","Wide pad",TrackRole.Atmosphere,synth(SynthTimbre.CloudPad,0.13,0.0,2300.0,pad,0.6,0.8),
                texture = Texture.Blocks,reverbSend = 0.24)
            tracks += MusicTrack("answer","Synth answer",TrackRole.Melody,synth(SynthTimbre.Pluck,0.13,0.25,3800.0,pluck),
                melodyPart = MelodyPart.Answer,sections = drops,delaySend = 0.16)
        }
        1 -> {
            tracks += MusicTrack("growl","Growl answer",TrackRole.Bass,
                synth(SynthTimbre.FoundationMid,0.30,0.0,3100.0,pluck,0.9)
                    .copy(stereoWidth = 0.8,bassDesign = BassDesign(character = BassCharacter.Reese,
                        movement = 0.55,division = BassDivision.Beat)),
                bassPattern = BassPattern.NeuroAnswer,transpose = 12,sections = drops)
            tracks += MusicTrack("metal","Grand piano motif",TrackRole.Melody,
                sample("steinway-grand",0.24,-0.12,7500.0).copy(envelope = Envelope(0.008,0.35,0.8,1.1)),
                melodyPart = MelodyPart.Hook,sections = full+(SectionType.Breakdown to true),
                reverbSend = 0.22,delaySend = 0.08)
            tracks += MusicTrack("fx","Distant texture",TrackRole.Atmosphere,synth(SynthTimbre.CloudPad,0.07,0.2,1800.0,pad),
                texture = Texture.Blocks,sections = sections(SectionType.Intro,SectionType.Breakdown),reverbSend = 0.3)
        }
        2 -> {
            tracks += MusicTrack("hook","Dance hook",TrackRole.Melody,synth(SynthTimbre.Pluck,0.31,-0.08,5300.0,pluck),
                melodyPart = MelodyPart.Hook,sections = sections(SectionType.Intro,SectionType.Main,SectionType.Build,SectionType.Drop,SectionType.Breakdown,SectionType.Return),delaySend = 0.12,reverbSend = 0.13)
            tracks += MusicTrack("answer","Vocal chop",TrackRole.Melody,sample("vocal-cut",0.18,0.22,4800.0),
                melodyPart = MelodyPart.Answer,sections = drops,delaySend = 0.13)
            tracks += MusicTrack("chords","Organ stabs",TrackRole.Harmony,synth(SynthTimbre.Pluck,0.15,-0.22,3000.0,stab),
                texture = Texture.Stabs,sections = full,reverbSend = 0.1)
        }
        3 -> {
            tracks += MusicTrack("vocal","Wordless vocal rhythm",TrackRole.Melody,sample("vocal-cut",0.25,-0.08,4700.0),
                melodyPart = MelodyPart.Hook,sections = sections(SectionType.Intro,SectionType.Main,SectionType.Build,SectionType.Drop,SectionType.Breakdown,SectionType.Return),delaySend = 0.08,reverbSend = 0.09)
            tracks += MusicTrack("reply","Vocal synth reply",TrackRole.Melody,synth(SynthTimbre.VocalFormant,0.17,0.23,3500.0,pluck,0.8),
                melodyPart = MelodyPart.Answer,sections = drops)
            tracks += MusicTrack("stab","Dark stabs",TrackRole.Harmony,synth(SynthTimbre.Pluck,0.12,-0.2,2200.0,stab),
                texture = Texture.Stabs,sections = drops)
        }
    }
    val arrangement = listOf(
        ArrangementSection(SectionType.Intro,2,0.5,Voice.entries.toSet(),true),
        ArrangementSection(SectionType.Main,4,0.76,Voice.entries.toSet(),true),
        ArrangementSection(SectionType.Build,2,0.85,Voice.entries.toSet(),true),
        ArrangementSection(SectionType.Drop,8,0.97,Voice.entries.toSet(),true),
        ArrangementSection(SectionType.Breakdown,4,0.45,Voice.entries.toSet(),false),
        ArrangementSection(SectionType.Return,8,0.93,Voice.entries.toSet(),true))
    val config = GenerationConfig(tonic = listOf(2,1,5,2)[index],scale = Scale.NaturalMinor,
        bpm = listOf(174,172,175,174)[index],
        progression = listOf(listOf(0,5,2,6),listOf(0,0,1,0),listOf(0,3,5,4),listOf(0,0,5,0))[index],
        chordSize = if (index == 0) 3 else 2,texture = Texture.Stabs,bassPattern = bassPattern,
        drumGroove = groove,drumKit = if (index == 1) DrumKit.Studio else DrumKit.Liquid,
        drumLevel = 0.9,drumTone = 0.62,drumVariation = 0.35,swing = if (index == 3) 0.045 else 0.01,
        density = if (index == 1) 0.33 else 0.48,restChance = 0.42,syncopation = 0.68,
        motifBars = 2,phraseBars = 4,periodPhrases = 2,lowOctave = 4,highOctave = 5,
        stepWeight = 0.8,maxLeap = 7,gate = 0.78,tracks = tracks,seed = 91374021+index*13471,
        dnbPhrasePlanner = index == 1,
        arrangement = ArrangementSettings(style = ArrangementStyle.Dance,automatic = false,sections = arrangement),
        evolution = EvolutionSettings(amount = 0.10,phrasesPerChange = 16,maxGroupsPerChange = 2,
            rules = listOf(EvolutionKey.DrumGrooveChoice,EvolutionKey.BassPatternChoice,EvolutionKey.BassSound,
                EvolutionKey.Tempo).associateWith { EvolutionRule(EvolutionMode.Fixed) } + mapOf(
                EvolutionKey.MelodySound to EvolutionRule(EvolutionMode.Evolving),
                EvolutionKey.HarmonySound to EvolutionRule(EvolutionMode.Evolving)),
            melodySets = listOf(InstrumentSet(name,tracks.filter { it.role == TrackRole.Melody }.map { it.instrument })),
            bassSets = listOf(InstrumentSet(name,tracks.filter { it.role == TrackRole.Bass &&
                it.instrument.timbre != SynthTimbre.FoundationSub }.map { it.instrument })),
            harmonySets = listOf(InstrumentSet(name,tracks.filter { it.role == TrackRole.Harmony }.map { it.instrument }
                .ifEmpty { listOf(Instrument(timbre = SynthTimbre.CloudPad)) })),
            melodySet = name,bassSet = name,harmonySet = name))
    val clean = if (name == "Neuro DnB") config.copy(evolution = config.evolution.copy(
        melodySets = emptyList(), bassSets = emptyList(), harmonySets = emptyList(),
        melodySet = name, bassSet = name, harmonySet = name,
        extraSelections = mapOf(SoundUse.Texture to name, SoundUse.FX to name))) else config
    val mixed = clean.withFactorySpatial("Liquid DnB").withFactoryDynamics("Liquid DnB")
    val eq = mapOf(TrackRole.Bass to TrackEq(low = EqBand(-0.5,110.0),mid = EqBand(-0.7,420.0)),
        TrackRole.Drums to TrackEq(high = EqBand(0.5,6500.0)),
        TrackRole.Harmony to TrackEq(low = EqBand(-1.5,110.0)))
    return mixed.copy(trackMix = mixed.trackMix.copy(dynamics = mixed.trackMix.dynamics.copy(roleEq = eq))).validated()
}
