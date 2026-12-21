package elliptic

/** Clip both ends of a note to the visible time window before drawing. */
internal fun noteWindowBounds(start: Long, duration: Int, windowStart: Double, span: Double): Pair<Float,Float>? {
    if (span <= 0 || duration <= 0) return null
    val left = ((start.toDouble()-windowStart)/span).coerceIn(0.0,1.0).toFloat()
    val right = ((start.toDouble()+duration-windowStart)/span).coerceIn(0.0,1.0).toFloat()
    return if (right > left) left to right else null
}

/** Positions of bar boundaries in the visible score window. */
internal fun barDividers(windowStart: Double, bar: Double, span: Double): List<Float> {
    if (bar <= 0 || span <= 0) return emptyList()
    val first = kotlin.math.ceil(windowStart/bar).toLong()
    val last = kotlin.math.floor((windowStart+span)/bar).toLong()
    return (first..last).map { ((it*bar-windowStart)/span).toFloat() }.filter { it in 0f..1f }
}
