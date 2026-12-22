package elliptic

internal val keyboardPresetNames = listOf("Liquid DnB · Rhodes","Deep House · Rhodes")

/** Keyboard-led variations of the existing arrangements. */
internal fun keyboardPreset(dnb: Boolean): GenerationConfig {
    val name = keyboardPresetNames[if (dnb) 0 else 1]
    val base = if (dnb) atmosphericLiquidDnb() else modernDeepHouse()
    fun sound(id: String, original: Instrument, gain: Double = original.gain) =
        original.copy(sample = id,timbre = SynthTimbre.Basic,gain = gain,
            envelope = requireNotNull(InstrumentCatalog.find(id)).envelope)
    val tracks = base.tracks!!.map { t ->
        when {
            dnb && t.id == "keys" -> t.copy(name = "Rhodes chords",
                instrument = sound("rk-jrhodes-clean",t.instrument,0.20),evolution = TrackEvolution.Fixed)
            dnb && t.id == "piano" -> t.copy(name = "Steinway room chords",
                instrument = sound("steinway-grand",t.instrument,0.13))
            dnb && t.id == "bloom" -> t.copy(name = "Pipe organ air",
                instrument = sound("pipe-organ-quiet",t.instrument,0.065))
            dnb && t.id == "velvet" -> t.copy(name = "Soft synth harmony",
                instrument = Instrument(timbre = SynthTimbre.CloudPad,gain = 0.065,pan = -0.13,
                    envelope = Envelope(0.4,0.6,0.72,0.9),synthSpread = 0.5))
            dnb && t.id == "spark" -> t.copy(name = "Distant bell echoes",
                instrument = sound("stereo-vibraphone",t.instrument,0.055))
            !dnb && t.id == "keys" -> t.copy(name = "Steinway chord stabs",
                instrument = sound("steinway-grand",t.instrument,0.22))
            !dnb && t.id == "hook" -> t.copy(name = "Rhodes hook",
                instrument = sound("rk-jrhodes-clean",t.instrument,0.25),evolution = TrackEvolution.Fixed)
            !dnb && t.id == "vocal" -> t.copy(name = "Plucked answer",
                instrument = Instrument(timbre = SynthTimbre.Pluck,gain = 0.12,pan = 0.28,
                    cutoff = 4100.0,envelope = Envelope(0.009,0.22,0.28,0.16)))
            !dnb && t.id == "vocal-air" -> t.copy(name = "Pipe organ haze",
                instrument = sound("pipe-organ-quiet",t.instrument,0.055))
            else -> t
        }
    }
    val melody = tracks.filter { it.role == TrackRole.Melody }.map { it.instrument }
    val harmony = tracks.filter { it.role == TrackRole.Harmony }.map { it.instrument }
    return base.copy(tracks = tracks,seed = if (dnb) 192608731 else 84219603,
        evolution = base.evolution.copy(melodySets = listOf(InstrumentSet(name,melody)),
            harmonySets = listOf(InstrumentSet(name,harmony)),melodySet = name,harmonySet = name)).validated()
}
