package elliptic

import kotlin.test.*

class MeterHistoryTest {
    @Test fun selectsPresentedFramesInsteadOfRenderedAhead() {
        val history = MeterHistory(1000)
        history.record(100,MixMeter(leftPeak = 0.5))
        history.record(200,MixMeter(leftPeak = 0.8))
        assertEquals(0.0,history.at(99).leftPeak)
        assertEquals(0.5,history.at(150).leftPeak)
        assertEquals(0.8,history.at(200).leftPeak)
    }

    @Test fun holdsThenDecaysAndBoundsHistory() {
        val history = MeterHistory(1000,3)
        history.record(100,MixMeter(leftPeak = 1.0))
        history.record(600,MixMeter())
        assertEquals(1.0,history.at(600).leftHold,0.00001)
        history.record(2100,MixMeter())
        assertEquals(0.2511886,history.at(2100).leftHold,0.00001)
        history.record(3100,MixMeter())
        assertEquals(0.0,history.at(100).leftPeak)
        assertEquals(0.0,history.at(3100).rightHold)
    }
}
