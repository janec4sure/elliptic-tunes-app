package elliptic

internal object MelodyMotifTransform {
    /** Transform a motif in scale degrees, keeping it inside the caller's range. */
    fun apply(motif: List<PhraseTone>, transform: Boolean, phase: Int,
        intensity: Double, scaleSize: Int, allowed: Set<Int>): List<PhraseTone> {
        val pivot = motif.firstOrNull()?.degree ?: 0
        val desired = motif.map { tone ->
            val degree = if (!transform) tone.degree else if (intensity > 0.7 && phase == 3)
                2*pivot-tone.degree else tone.degree + if (phase == 2) 1 else -1
            tone.copy(degree = degree)
        }
        val shift = listOf(0,-scaleSize,scaleSize).firstOrNull { amount ->
            desired.all { it.degree+amount in allowed }
        } ?: return motif
        return desired.map { it.copy(degree = it.degree+shift) }
    }

}
