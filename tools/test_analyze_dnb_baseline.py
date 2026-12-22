import math
import struct
import tempfile
import unittest
import wave
from pathlib import Path
from analyze_dnb_baseline import measure


class MeasurementTest(unittest.TestCase):
    def test_center_and_cancel(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "test.wav"
            for sign in (1, -1):
                with wave.open(str(path), "wb") as out:
                    out.setparams((2, 2, 44100, 0, "NONE", "not compressed"))
                    out.writeframes(b"".join(struct.pack("<hh", x, sign*x) for x in
                        (int(12000*math.sin(i*0.1)) for i in range(1000))))
                m = measure(path)
                self.assertAlmostEqual(m["correlation"], sign)
                self.assertEqual(m["monoFoldChangeDb"], 0 if sign == 1 else None)
                self.assertEqual(m["clippedSamples"], 0)


if __name__ == "__main__":
    unittest.main()
