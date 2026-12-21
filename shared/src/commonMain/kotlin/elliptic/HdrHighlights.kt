package elliptic

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import kotlin.math.roundToInt

object HighlightBrightness {
    // A 300% increase over the original linear-light intensity.
    val maxGain = 4f

    fun gainFor(headroom: Float): Float =
        if (headroom.isFinite()) headroom.coerceIn(1f, maxGain) else 1f
}

/** Bounds are fractions of the track canvas. Color is an opaque sRGB value. */
data class HighlightNote(val left: Float, val top: Float, val right: Float, val bottom: Float,
    val rgb: Int, val glow: Boolean = false) {
    /** Match the Compose sounding-note color when HDR headroom is unavailable. */
    val sdrRgb: Int get() {
        fun lighten(shift: Int): Int {
            val channel = (rgb shr shift) and 255
            return (channel + (255 - channel) * 0.22f).roundToInt()
        }
        return (rgb and -0x1000000) or (lighten(16) shl 16) or (lighten(8) shl 8) or lighten(0)
    }
}

@Composable
expect fun HdrHighlights(modifier: Modifier, notes: List<HighlightNote>)
