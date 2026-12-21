package elliptic

import kotlin.test.Test
import kotlin.test.assertEquals

class ScoreClockTest {
    @Test fun presentationTimeAccountsForFutureDeviceTimestamps() {
        assertEquals(22050L, presentationFrame(26460, 1_100_000_000, 1_000_000_000, 44100, 30000))
        assertEquals(30000L, presentationFrame(29900, 1_000_000_000, 1_100_000_000, 44100, 30000))
        assertEquals(0L, presentationFrame(100, 1_100_000_000, 1_000_000_000, 44100, 30000))
    }

    @Test fun playheadAndNotesUseTheSameDeviceFrame() {
        val clock = ScoreClock(44100, 3840, 88200.0, 3840)
        val eighth = 4320L
        val onset = clock.frameAt(eighth)
        assertEquals(eighth.toDouble(), clock.tickAt(onset), 0.00001)
        assertEquals(3840.0, clock.tickAt(44100.0), 0.00001)
    }

    @Test fun differentMetersAndTemposShareTheFrameClock() {
        val old = ScoreClock(0, 0, 88200.0, 3840)
        val next = ScoreClock(88200, 3840, 66150.0, 2880)
        val frame = old.frameAt(1920)
        assertEquals(1920.0, next.tickAt(frame), 0.00001)
        assertEquals(5280.0, next.tickAt(next.frameAt(5280)), 0.00001)
    }
}
