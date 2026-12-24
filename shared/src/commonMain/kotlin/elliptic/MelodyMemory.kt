package elliptic


@kotlinx.serialization.Serializable enum class MelodyPart { Hook, Answer, Flow }

/** A scale degree includes its octave. Offsets and lengths are in score ticks. */
data class PhraseTone(val offset: Int, val duration: Int, val degree: Int, val velocity: Double)
data class MelodyMemory(
    val random: UInt,
    val theme: ThemeCycle<PhraseTone> = ThemeCycle(),
    val previousPitch: Int? = null,
    val previousInterval: Int = 0,
    val phrase: Long = 0,
    val paceOffset: Int = 0
) {
    val motif get() = theme.current
    val themeAge get() = theme.age
    val generation get() = theme.generation
}
