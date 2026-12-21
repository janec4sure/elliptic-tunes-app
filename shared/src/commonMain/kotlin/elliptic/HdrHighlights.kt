package elliptic

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Bounds are fractions of the track canvas. Color is an opaque sRGB value. */
data class HighlightNote(val left: Float, val top: Float, val right: Float, val bottom: Float,
    val rgb: Int, val glow: Boolean = false)

@Composable
expect fun HdrHighlights(modifier: Modifier, notes: List<HighlightNote>)
