package elliptic

/** Compatibility facade used by phrase planning; method selection lives behind the strategy seam. */
internal class MotifGenerator {
    fun create(c: GenerationConfig, previousPitch: Int?, previousInterval: Int, random: RandomBits, rhythm: LayerRhythm,
        length: Int, barTicks: Int, selector: PitchSelector): List<PhraseTone> =
        MelodyStrategies.forAlgorithm(c.melodyAlgorithm).create(
            MelodyGenerationInput(c,previousPitch,previousInterval,random,rhythm,length,barTicks,selector))
}
