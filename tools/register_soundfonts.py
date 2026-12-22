"""Register reviewed SF2 conversions in category packs.

Input is a JSON array of objects with conversion (path to converter JSON),
family (Keys/Bass/Strings/Winds/Synths/Percussion/Voices), uses (Melody/Bass/
Harmony/Texture), source, license (CC0-1.0 or CC-BY-4.0), credit and
rightsEvidence. Run from the repository root with --release-tag vX.Y.Z.
This writes packs and the Kotlin registry. Review generated changes before release.
"""
import argparse
import hashlib
import json
import pathlib
import struct

ROOT = pathlib.Path("shared/src/commonMain/kotlin/elliptic")
FAMILIES = {"Keys","Bass","Strings","Winds","Synths","Percussion","Voices"}
USES = {"Melody","Bass","Harmony","Texture"}


def sha(data):
    return hashlib.sha256(data).hexdigest()


def read_pack(data):
    if data[:8] != b"ETPACK1\n":
        raise ValueError("Invalid pack")
    count, = struct.unpack_from(">I",data,8)
    pos, files = 12, {}
    for _ in range(count):
        n, = struct.unpack_from(">I",data,pos)
        pos += 4
        name = data[pos:pos+n].decode()
        pos += n
        size, = struct.unpack_from(">I",data,pos)
        pos += 4
        if name in files or size > 16_000_000 or pos+size > len(data):
            raise ValueError("Invalid sample")
        files[name] = data[pos:pos+size]
        pos += size
    if pos != len(data):
        raise ValueError("Trailing data")
    return files


def quote(s):
    return json.dumps(s,ensure_ascii=False).replace("$","\\$")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("review",type=pathlib.Path)
    parser.add_argument("--release-tag",required=True)
    parser.add_argument("--allow-unverified",action="store_true",
                        help="Include experimental sounds pending app-store licensing review")
    args = parser.parse_args()
    if not args.release_tag.startswith("v") or not all(c.isalnum() or c in ".-_" for c in args.release_tag):
        parser.error("Invalid release tag")
    items = json.loads(args.review.read_text())
    patches, packs, uses, families, credits = [], {}, [], [], []
    ids = set()
    for item in items:
        if item["family"] not in FAMILIES or not item["uses"] or not set(item["uses"]) <= USES:
            raise ValueError("Invalid family or uses")
        verified = item["license"] in ("CC0-1.0","CC-BY-4.0") and bool(item.get("rightsEvidence"))
        experimental = args.allow_unverified and item["license"] == "Unverified"
        if not (verified or experimental) or not all(item.get(k) for k in ("source","credit")):
            raise ValueError("License evidence or explicit experimental approval and source credit required")
        item["reviewBeforeAppStore"] = experimental
        meta_path = pathlib.Path(item["conversion"])
        meta = json.loads(meta_path.read_text())
        raw = meta_path.with_suffix(".etpack").read_bytes()
        if sha(raw) != meta["sha256"]:
            raise ValueError("Conversion hash mismatch")
        name = meta["id"]
        if name in ids or not all(c.isalnum() or c == "-" for c in name):
            raise ValueError("Invalid or duplicate ID")
        ids.add(name)
        family = item["family"]
        pack = "rk-" + family.lower()
        files = packs.setdefault(pack,{})
        incoming = read_pack(raw)
        zones = meta["zones"]
        if set(incoming) != {name+"-"+z["label"]+".wav" for z in zones}:
            raise ValueError("Zone files mismatch")
        files.update(incoming)
        roots = ",".join(quote(z["label"])+" to "+str(z["root"]) for z in zones)
        def ranges(key):
            return ",".join(quote(z["label"])+" to "+str(z[key][0])+".."+str(z[key][1]) for z in zones if z.get(key))
        loops = ",".join(quote(z["label"])+" to "+str(z["loop"][0])+".."+str(z["loop"][1])
                         for z in zones if z.get("loop") and 0 <= z["loop"][0] < z["loop"][1])
        stereo = any(int.from_bytes(v[22:24],"little") == 2 for v in incoming.values())
        patches.append("SamplePatch("+quote(name)+","+quote(item.get("label",meta["name"]))+
            ",null,mapOf("+roots+"),sustained="+str(bool(loops)).lower()+",stereo="+str(stereo).lower()+
            ",pack="+quote(pack)+",velocityBands=mapOf("+ranges("velocityRange")+"),loops=mapOf("+loops+
            "),keyRanges=mapOf("+ranges("keyRange")+"))")
        uses.append(quote(name)+" to setOf("+",".join("SoundUse."+u for u in item["uses"])+")")
        families.append(quote(name)+" to SoundFamily."+family)
        credits.append(item | {"id":name,"archiveSha256":meta["archiveSha256"],"sf2Sha256":meta["sf2Sha256"]})
    specs = []
    for name, files in packs.items():
        data = bytearray(b"ETPACK1\n"+struct.pack(">I",len(files)))
        for filename, wav in sorted(files.items()):
            key = filename.encode()
            data += struct.pack(">I",len(key))+key+struct.pack(">I",len(wav))+wav
        if len(data) > 256_000_000:
            raise ValueError("Category pack exceeds 256 MB; split the category before registration")
        pathlib.Path("sound-packs",name+".etpack").write_bytes(data)
        specs.append("PackSpec("+quote(name)+","+quote("RKhive "+name[3:].title())+","+str(len(data))+","+
                     quote(sha(data))+","+quote(args.release_tag)+")")
    source = """package elliptic

/** Generated by tools/register_soundfonts.py. */
internal object ImportedSounds {
    val patches: List<SamplePatch> = listOf(%s)
    val packs: List<PackSpec> = listOf(%s)
    val uses: Map<String,Set<SoundUse>> = mapOf(%s)
    val families: Map<String,SoundFamily> = mapOf(%s)
}
""" % (",\n        ".join(patches),",\n        ".join(specs),",\n        ".join(uses),",\n        ".join(families))
    (ROOT/"ImportedSounds.kt").write_text(source)
    pathlib.Path("docs/imported-soundfont-credits.json").write_text(json.dumps(credits,indent=2)+"\n")


if __name__ == "__main__":
    main()
