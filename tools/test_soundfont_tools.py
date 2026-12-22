import io
import struct
import unittest
import wave

import import_soundfont as sf
import register_soundfonts as register


class SoundfontToolsTest(unittest.TestCase):
    def test_chunk_bounds(self):
        self.assertEqual(list(sf.chunks(b"test" + struct.pack("<I", 2) + b"ab")), [(b"test", b"ab")])
        with self.assertRaises(ValueError):
            list(sf.chunks(b"test" + struct.pack("<I", 5) + b"ab"))

    def test_pack_round_trip(self):
        wav = io.BytesIO()
        with wave.open(wav,"wb") as out:
            out.setnchannels(1)
            out.setsampwidth(2)
            out.setframerate(22050)
            out.writeframes(b"\x00\x00" * 32)
        name = b"test-N60_0.wav"
        raw = wav.getvalue()
        pack = b"ETPACK1\n" + struct.pack(">II",1,len(name)) + name + struct.pack(">I",len(raw)) + raw
        self.assertEqual(register.read_pack(pack),{name.decode():raw})
        with self.assertRaises(ValueError):
            register.read_pack(pack + b"x")

    def test_zone_ranges(self):
        self.assertEqual(sf.bounds(0x6432),(50,100))
        self.assertEqual(sf.intersect((20,80),(40,90)),(40,80))


if __name__ == "__main__":
    unittest.main()
