package elliptic

import kotlin.test.Test
import kotlin.test.assertEquals

class HdrHighlightsTest {
    @Test fun gainUsesAvailableHeadroomUpToRequestedMaximum() {
        assertEquals(1f, HighlightBrightness.gainFor(1f))
        assertEquals(2.5f, HighlightBrightness.gainFor(2.5f))
        assertEquals(4f, HighlightBrightness.gainFor(8f))
        assertEquals(1f, HighlightBrightness.gainFor(Float.NaN))
        assertEquals(1f, HighlightBrightness.gainFor(0f))
    }

    @Test fun sdrGlowLightensChannelsAndPreservesAlpha() {
        val note = HighlightNote(0f, 0f, 1f, 1f, 0xff0080ff.toInt(), glow = true)
        assertEquals(0xff389cff.toInt(), note.sdrRgb)
    }
}
