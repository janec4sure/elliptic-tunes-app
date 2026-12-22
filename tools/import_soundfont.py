"""Inspect or convert an authorized SF2 archive into an Elliptic sound pack.

Usage: python3 tools/import_soundfont.py source.zip [--preset N --id NAME --output DIR]
Outputs local files only. Review the source rights before publishing any output.
"""
import argparse
import hashlib
import io
import json
import pathlib
import struct
import wave
import zipfile


def sha(data):
    return hashlib.sha256(data).hexdigest()


def chunks(data):
    pos = 0
    while pos + 8 <= len(data):
        tag, size = struct.unpack_from("<4sI", data, pos)
        end = pos + 8 + size
        if end > len(data):
            raise ValueError("Truncated RIFF chunk")
        yield tag, data[pos + 8:end]
        pos = end + (size & 1)


def records(data, fmt):
    size = struct.calcsize(fmt)
    if len(data) % size:
        raise ValueError("Invalid SoundFont table")
    return list(struct.iter_unpack(fmt, data))


def read_source(path):
    data = path.read_bytes()
    notices = {}
    if zipfile.is_zipfile(io.BytesIO(data)):
        with zipfile.ZipFile(io.BytesIO(data)) as archive:
            fonts = [n for n in archive.namelist() if n.lower().endswith(".sf2")]
            if len(fonts) != 1:
                raise ValueError("Archive must contain exactly one SF2 file")
            if archive.getinfo(fonts[0]).file_size > 512 * 1024 * 1024:
                raise ValueError("SoundFont exceeds 512 MB")
            notices = {n: archive.read(n).decode("utf-8", errors="replace")
                       for n in archive.namelist() if n.lower().endswith((".txt", ".md"))
                       and archive.getinfo(n).file_size < 100_000}
            data = archive.read(fonts[0])
    if data[:4] != b"RIFF" or data[8:12] != b"sfbk":
        raise ValueError("Expected SF2 RIFF bank")
    lists = {}
    for tag, body in chunks(data[12:]):
        if tag == b"LIST":
            lists[body[:4]] = dict(chunks(body[4:]))
    return data, lists, notices


def zones(headers, bags, generators, index, bag_field):
    start, end = headers[index][bag_field], headers[index + 1][bag_field]
    result = []
    global_zone = {}
    for bag in range(start, end):
        values = dict(generators[bags[bag][0]:bags[bag + 1][0]])
        if 41 not in values and 53 not in values:
            global_zone.update(values)
        else:
            result.append(global_zone | values)
    return result


def bounds(value):
    return (value & 255, value >> 8)


def intersect(a, b):
    return max(a[0], b[0]), min(a[1], b[1])


def convert(lists, preset, name, output, provenance):
    pdta = lists[b"pdta"]
    ph = records(pdta[b"phdr"], "<20sHHHIII")
    pb = records(pdta[b"pbag"], "<HH")
    pg = records(pdta[b"pgen"], "<HH")
    ins = records(pdta[b"inst"], "<20sH")
    ib = records(pdta[b"ibag"], "<HH")
    ig = records(pdta[b"igen"], "<HH")
    sh = records(pdta[b"shdr"], "<20sIIIIIBbHH")
    pcm = lists[b"sdta"][b"smpl"]
    files, zones_out, seen = {}, [], set()
    for p in zones(ph, pb, pg, preset, 3):
        if 41 not in p:
            continue
        for z in zones(ins, ib, ig, p[41], 1):
            if 53 not in z:
                continue
            key = intersect(bounds(p.get(43, 0x7f00)), bounds(z.get(43, 0x7f00)))
            vel = intersect(bounds(p.get(44, 0x7f00)), bounds(z.get(44, 0x7f00)))
            if key[0] > key[1] or vel[0] > vel[1]:
                continue
            sample = sh[z[53]]
            _, start, end, loop_start, loop_end, rate, root, correction, link, kind = sample
            if correction or z.get(51, 0) or z.get(52, 0) or p.get(51, 0) or p.get(52, 0):
                raise ValueError("Tuned zones need manual review before conversion")
            root = z.get(58, root)
            if not 0 <= root <= 127 or not 0 <= start < end <= len(pcm) // 2:
                raise ValueError("Invalid sample mapping")
            if kind & 0x8000:
                raise ValueError("ROM samples cannot be exported")
            channels = [pcm[start * 2:end * 2]]
            if kind & 6:
                other = sh[link]
                if abs((other[2] - other[1]) - (end - start)) > 128 or other[5] != rate:
                    raise ValueError("Incompatible stereo sample pair")
                linked = pcm[other[1] * 2:other[2] * 2]
                length = min(len(linked), len(channels[0]))
                channels[0] = channels[0][:length]
                linked = linked[:length]
                channels = [channels[0], linked] if kind & 4 else [linked, channels[0]]
            identity = (root, key, vel, start, end)
            if identity in seen:
                continue
            seen.add(identity)
            label = f"N{root}_{len(zones_out)}"
            wav = io.BytesIO()
            with wave.open(wav, "wb") as out:
                out.setnchannels(len(channels))
                out.setsampwidth(2)
                out.setframerate(rate)
                if len(channels) == 1:
                    out.writeframes(channels[0])
                else:
                    interleaved = bytearray(len(channels[0]) * 2)
                    interleaved[0::4], interleaved[1::4] = channels[0][0::2], channels[0][1::2]
                    interleaved[2::4], interleaved[3::4] = channels[1][0::2], channels[1][1::2]
                    out.writeframes(interleaved)
            encoded = wav.getvalue()
            if len(encoded) > 16_000_000:
                raise ValueError("Sample exceeds current pack limit; trim or extend pack format")
            files[f"{name}-{label}.wav"] = encoded
            zones_out.append({"label": label, "root": root, "keyRange": key, "velocityRange": vel,
                              "loop": [loop_start-start, loop_end-start] if z.get(54, 0) & 1 else None})
    if not files:
        raise ValueError("Preset has no exportable samples")
    pack = bytearray(b"ETPACK1\n" + struct.pack(">I", len(files)))
    for filename, data in sorted(files.items()):
        encoded = filename.encode()
        pack += struct.pack(">I", len(encoded)) + encoded + struct.pack(">I", len(data)) + data
    output.mkdir(parents=True, exist_ok=True)
    (output / f"{name}.etpack").write_bytes(pack)
    metadata = provenance | {"preset": preset, "name": ph[preset][0].rstrip(b"\0").decode(errors="replace"),
                             "id": name, "zones": zones_out, "bytes": len(pack), "sha256": sha(pack),
                             "review": "Local conversion. Verify rights, mappings, loops and sound before publishing."}
    (output / f"{name}.json").write_text(json.dumps(metadata, indent=2) + "\n")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=pathlib.Path)
    parser.add_argument("--preset", type=int)
    parser.add_argument("--id")
    parser.add_argument("--output", type=pathlib.Path)
    args = parser.parse_args()
    data, lists, notices = read_source(args.source)
    ph = records(lists[b"pdta"][b"phdr"], "<20sHHHIII")
    if args.preset is None:
        for index, p in enumerate(ph[:-1]):
            print(index, p[0].rstrip(b"\0").decode(errors="replace"), "bank", p[2], "program", p[1])
        return
    if not args.id or not args.output or not 0 <= args.preset < len(ph)-1:
        parser.error("Conversion requires a valid --preset, --id and --output")
    if not all(c.isalnum() or c == "-" for c in args.id):
        parser.error("ID must contain letters, digits or hyphens")
    convert(lists, args.preset, args.id, args.output,
            {"archiveSha256": sha(args.source.read_bytes()), "sf2Sha256": sha(data), "notices": notices})


if __name__ == "__main__":
    main()
