package elliptic

import kotlinx.serialization.Serializable

@Serializable enum class BassFamily { Neuro, Stab, Foghorn, JumpUp, Roller }

/** Named starting points. Editing a knob retains the family as the automation scope. */
@Serializable enum class BassPatch(val family: BassFamily, val label: String) {
    NeuroVowel(BassFamily.Neuro,"Neuro vowel"),
    NeuroMetal(BassFamily.Neuro,"Neuro metal"),
    StabShort(BassFamily.Stab,"Short stab"),
    StabHollow(BassFamily.Stab,"Hollow stab"),
    FoghornLow(BassFamily.Foghorn,"Low foghorn"),
    FoghornOpen(BassFamily.Foghorn,"Open foghorn"),
    JumpRound(BassFamily.JumpUp,"Round jump"),
    JumpBite(BassFamily.JumpUp,"Biting jump"),
    RollerWarm(BassFamily.Roller,"Warm roller"),
    RollerBuzz(BassFamily.Roller,"Buzz roller");

    fun applyTo(instrument: Instrument): Instrument {
        val b = instrument.bassDesign
        // character, movement, detune, high pass, FM, drive, cutoff, envelope
        val p = when (this) {
            NeuroVowel -> Spec(BassCharacter.Neuro,0.76,8.0,130.0,0.52,0.42,2500.0,0.008,0.16,0.64,0.12)
            NeuroMetal -> Spec(BassCharacter.Neuro,0.48,13.0,150.0,0.72,0.55,3400.0,0.006,0.12,0.55,0.10)
            StabShort -> Spec(BassCharacter.Reese,0.23,5.0,140.0,0.22,0.38,2200.0,0.004,0.07,0.25,0.06)
            StabHollow -> Spec(BassCharacter.Warm,0.42,4.0,160.0,0.47,0.26,1700.0,0.006,0.09,0.32,0.08)
            FoghornLow -> Spec(BassCharacter.Reese,0.18,3.0,90.0,0.25,0.36,920.0,0.06,0.22,0.86,0.32)
            FoghornOpen -> Spec(BassCharacter.Neuro,0.30,5.0,105.0,0.41,0.44,1450.0,0.04,0.18,0.78,0.26)
            JumpRound -> Spec(BassCharacter.Warm,0.58,5.0,120.0,0.35,0.25,1700.0,0.008,0.11,0.49,0.09)
            JumpBite -> Spec(BassCharacter.Neuro,0.62,7.0,135.0,0.50,0.40,2300.0,0.006,0.10,0.46,0.08)
            RollerWarm -> Spec(BassCharacter.Reese,0.16,8.0,110.0,0.08,0.16,1400.0,0.018,0.16,0.76,0.14)
            RollerBuzz -> Spec(BassCharacter.Reese,0.24,11.0,120.0,0.20,0.28,1900.0,0.014,0.14,0.70,0.12)
        }
        return instrument.copy(timbre = SynthTimbre.FoundationMid,sample = null,cutoff = p.cutoff,
            envelope = p.envelope,bassDesign = b.copy(character = p.character,movement = p.movement,
                detuneCents = p.detune,highPassHz = p.highPass,fm = p.fm,drive = p.drive,
                patch = this,levelTrim = trim))
    }

    // Calibrated against the first 46 ms at MIDI 43. Slow attacks stay softer.
    private val trim: Double get() = when (this) {
        NeuroVowel -> 0.78
        NeuroMetal -> 0.85
        StabShort -> 1.46
        StabHollow -> 1.35
        FoghornLow -> 1.50
        FoghornOpen -> 1.04
        JumpRound -> 0.95
        JumpBite -> 0.84
        RollerWarm -> 1.12
        RollerBuzz -> 1.15
    }

    private data class Spec(val character: BassCharacter,val movement: Double,val detune: Double,
        val highPass: Double,val fm: Double,val drive: Double,val cutoff: Double,
        val attack: Double,val decay: Double,val sustain: Double,val release: Double) {
        val envelope get() = Envelope(attack,decay,sustain,release)
    }
}

internal fun nextBassPatch(design: BassDesign, random: UInt): BassPatch? {
    val current = design.patch ?: return null
    val families = design.extraFamilies + current.family
    val candidates = BassPatch.entries.filter { it.family in families && it != current }
    return candidates[(random.toLong() % candidates.size).toInt()]
}

/** Upgrade factory mid layers while leaving sub tracks and user compositions alone. */
internal fun GenerationConfig.withDnbArticulations(name: String): GenerationConfig {
    if (!name.contains("DnB",ignoreCase = true)) return this
    var upgraded = false
    val patch = when {
        name.contains("Neuro",true) -> BassPatch.NeuroVowel
        name.contains("Liquid",true) -> BassPatch.RollerWarm
        name.contains("Dancehall",true) -> BassPatch.JumpRound
        else -> BassPatch.JumpBite
    }
    val next = tracks?.map { t ->
        val mid = t.role == TrackRole.Bass && t.instrument.sample == null &&
            (t.instrument.timbre == SynthTimbre.FoundationMid ||
                (t.follows != null && t.instrument.timbre in setOf(SynthTimbre.Reese,SynthTimbre.WarmBass)))
        if (!mid) t else {
            upgraded = true
            val trackPatch = if (name.contains("Neuro",true) && t.id == "growl")
                BassPatch.NeuroMetal else patch
            t.copy(instrument = trackPatch.applyTo(t.instrument),evolution = TrackEvolution.Evolving)
        }
    } ?: return this
    if (!upgraded) return this
    return copy(tracks = next,evolution = evolution.copy(
        rules = evolution.rules + (EvolutionKey.BassArticulation to EvolutionRule(EvolutionMode.Evolving))))
}
