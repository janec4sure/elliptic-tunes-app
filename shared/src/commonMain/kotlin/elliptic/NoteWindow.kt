package elliptic

/** Clip both ends of a note to the visible time window before drawing. */
internal fun noteWindowBounds(start: Long, duration: Int, windowStart: Double, span: Double): Pair<Float,Float>? {
    if (span <= 0 || duration <= 0) return null
    val left = ((start.toDouble()-windowStart)/span).coerceIn(0.0,1.0).toFloat()
    val right = ((start.toDouble()+duration-windowStart)/span).coerceIn(0.0,1.0).toFloat()
    return if (right > left) left to right else null
}
