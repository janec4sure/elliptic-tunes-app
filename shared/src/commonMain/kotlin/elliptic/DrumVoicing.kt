package elliptic

/** Starting balances for the synthesized kit. Effects are intentionally short and selective. */
fun GenerationConfig.withDrumVoicing(groove: DrumGroove): GenerationConfig {
    fun levels(kick: Double, snare: Double, clap: Double, hat: Double, closed: Double, open: Double, rim: Double) =
        mapOf(Drum.Kick to kick, Drum.Snare to snare, Drum.Clap to clap, Drum.Hat to hat,
            Drum.ClosedHat to closed, Drum.OpenHat to open, Drum.Rim to rim)
    return when (groove) {
        DrumGroove.Dancefloor, DrumGroove.Neuro, DrumGroove.DanceDnB, DrumGroove.Dancehall ->
            copy(drumGroove = groove,drumTone = 0.62,drumVariation = 0.35,
                drumLevels = levels(1.0,0.98,0.35,0.4,0.42,0.4,0.48),
                drumEffects = Effects(),drumPartEffects = mapOf(Drum.Snare to Effects(reverb = 0.09,room = 0.28)))
        DrumGroove.Off -> copy(drumGroove = groove)
        DrumGroove.DrumAndBass -> copy(drumGroove = groove, drumTone = 0.58, drumVariation = 0.42,
            drumLevels = levels(1.0,0.96,0.35,0.4,0.43,0.42,0.42), drumEffects = Effects(),
            drumPartEffects = mapOf(Drum.Snare to Effects(reverb = 0.14, room = 0.3)))
        DrumGroove.DeepHouse -> copy(drumGroove = groove, drumTone = 0.48, drumVariation = 0.16,
            drumLevels = levels(1.0,0.65,0.72,0.48,0.40,0.55,0.5),
            drumEffects = Effects(), drumPartEffects = mapOf(
                Drum.Clap to Effects(reverb = 0.18, room = 0.35)))
        DrumGroove.ChillHop -> copy(drumGroove = groove, drumTone = 0.29, drumVariation = 0.5,
            drumLevels = levels(1.0,0.85,0.5,0.42,0.40,0.38,0.58),
            drumEffects = Effects(), drumPartEffects = mapOf(
                Drum.Snare to Effects(reverb = 0.12, room = 0.28),
                Drum.Rim to Effects(echo = 0.09, delayMs = 240.0, feedback = 0.2)))
        DrumGroove.Backbeat -> copy(drumGroove = groove, drumTone = 0.48, drumVariation = 0.22,
            drumLevels = levels(0.95,0.95,0.55,0.5,0.48,0.48,0.5),
            drumEffects = Effects(), drumPartEffects = mapOf(
                Drum.Snare to Effects(reverb = 0.19, room = 0.4)))
        DrumGroove.Latin -> copy(drumGroove = groove, drumTone = 0.42, drumVariation = 0.25,
            drumLevels = levels(0.78,0.65,0.5,0.5,0.43,0.45,0.88),
            drumEffects = Effects(), drumPartEffects = mapOf(
                Drum.Rim to Effects(reverb = 0.1, room = 0.24)))
    }
}
