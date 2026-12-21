package elliptic

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.Paint
import android.os.Build
import android.view.Display
import android.view.View
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import java.util.function.Consumer

@RequiresApi(34)
private class HighlightView(context: android.content.Context) : View(context) {
    private val paint = Paint()
    private val linear = ColorSpace.get(ColorSpace.Named.LINEAR_EXTENDED_SRGB)
    private var observedDisplay: Display? = null
    private val ratioListener = Consumer<Display> { invalidate() }
    var notes: List<HighlightNote> = emptyList()
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        isClickable = false
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        display?.takeIf { it.isHdrSdrRatioAvailable }?.let {
            it.registerHdrSdrRatioChangedListener(context.mainExecutor, ratioListener)
            observedDisplay = it
        }
        invalidate()
    }

    override fun onDetachedFromWindow() {
        observedDisplay?.unregisterHdrSdrRatioChangedListener(ratioListener)
        observedDisplay = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (display?.isHdr != true) return
        val gain = HighlightBrightness.gainFor(display?.hdrSdrRatio ?: 1f)
        fun linearChannel(channel: Int): Float {
            val v = channel / 255f
            return (if (v <= 0.04045f) v/12.92f else Math.pow(((v+0.055f)/1.055f).toDouble(), 2.4).toFloat()) * gain
        }
        notes.forEach { note ->
            val rgb = note.rgb
            if (note.glow && gain > 1.01f) {
                paint.setColor(Color.pack(linearChannel((rgb shr 16) and 255),
                    linearChannel((rgb shr 8) and 255), linearChannel(rgb and 255), 1f, linear))
            } else {
                paint.color = if (note.glow) note.sdrRgb else rgb
            }
            canvas.drawRect(note.left*width, note.top*height, note.right*width, note.bottom*height, paint)
        }
    }
}

@Composable
actual fun HdrHighlights(modifier: Modifier, notes: List<HighlightNote>) {
    // Android added HDR support for the UI toolkit in API 34.
    if (Build.VERSION.SDK_INT >= 34) {
        AndroidView(factory = { HighlightView(it) }, modifier = modifier, update = { it.notes = notes })
    }
}
