"""Stage explicitly approved Android shards for a GitHub release. Never connects to a network."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import shutil
import tempfile
import zipfile


def require(ok, message):
    if not ok:
        raise ValueError(message)


def unique(pairs):
    result = {}
    for key, value in pairs:
        require(key not in result, "Duplicate JSON key")
        result[key] = value
    return result


def load(path):
    return json.loads(path.read_text(encoding="utf-8-sig"), object_pairs_hook=unique)


def valid_tag(tag):
    return bool(isinstance(tag, str) and re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9._-]{0,63}", tag)
                and ".." not in tag and not tag.endswith((".", ".lock")) and tag != "latest")


def checksum(value):
    require(isinstance(value, str) and re.fullmatch("[0-9a-f]{64}", value), "Invalid SHA-256")
    return value


def filtered_series(row):
    sid, n = row["id"], row["count"]
    require(type(sid) is int and abs(sid) < 100000000, "Invalid series ID")
    require(type(n) is int and 1 <= n <= 12000, "Invalid card count")
    result = dict(id=sid, count=n, hash=checksum(row["hash"]))
    for key in ("code", "name", "zh", "tw"):
        label = row.get(key) or ""
        require(isinstance(label, str) and len(label) <= 256 and "://" not in label
                and not re.search(r"[\x00-\x1f\\]", label), "Unsafe series label")
        result[key] = label
    return result


def verify_zip(path, pack, series):
    """Check ZIP CRCs, path allowlist, counts and the unpacked hash used by Android."""
    kind, sid = pack["kind"], pack["sid"]
    with zipfile.ZipFile(path) as z:
        members = z.infolist()
        n = {"base": 1, "index": 1, "images": pack["images"]}[kind]
        require(not z.comment and len(members) == n, "Unexpected ZIP member count or comment")
        require(len(set(z.namelist())) == n, "Duplicate ZIP path")
        require(sum(m.file_size for m in members) <= 6 * 1024**3, "Expanded ZIP too large")
        for m in members:
            name = m.filename
            require(not m.comment and not m.extra and m.orig_filename == name
                    and m.compress_type in (zipfile.ZIP_STORED, zipfile.ZIP_DEFLATED)
                    and not m.flag_bits & 1 and m.file_size > 0, "Unexpected ZIP metadata")
            if kind == "images":
                require(re.fullmatch(r"images/[A-Za-z0-9%_.!~*'()+-]{1,190}\.webp", name)
                        and ".." not in name and m.file_size <= 3 * 1024**2, "Invalid image path or size")
                data = z.read(m)
                require(data[:4] == b"RIFF" and data[8:12] == b"WEBP", "Missing WebP signature")
            elif kind == "base":
                require(name == f"catalog/{sid}.json" and m.file_size <= 32000000, "Invalid catalog entry")
                raw = z.read(m)
                require(hashlib.sha256(raw).hexdigest() == series["hash"], "Stale card data")
                rows = json.loads(raw.decode("utf-8"), object_pairs_hook=unique)
                require(isinstance(rows, list) and len(rows) == series["count"]
                        and all(isinstance(c, dict) and c.get("id") and c.get("title")
                                and "jp" in c and "img" in c for c in rows), "Invalid card data")
            else:
                require(name == f"indexes/{sid}.wsi" and m.file_size <= 1100000000, "Invalid index entry")
                with z.open(m) as f:
                    header = f.read(8)
                    require(header == b"WSI2" + pack["refs"].to_bytes(4, "big"), "Unexpected WSI2 header")
                    h = hashlib.sha256(header)
                    while block := f.read(1024 * 1024):
                        h.update(block)
                require(h.hexdigest() == pack["indexSha256"], "Stale index")


def stage(args, output):
    allow = load(args.allow) if args.allow else {}
    require(isinstance(allow, dict), "Approval file must map logical ZIP names to approved SHA-256 values")
    require(valid_tag(args.tag), "Invalid release tag")
    manifest = load(args.manifest)
    require(manifest["version"] == 1, "Unsupported sync version")
    previous = load(args.previous)["packs"] if args.previous else []
    old_tags = {}
    for row in previous:
        digest = checksum(row["sha256"])
        require(valid_tag(row["tag"]) and row["tag"] != args.tag and row["asset"] == digest + ".zip",
                "Invalid earlier asset or reused release tag")
        old_tags[digest] = row["tag"]
    series, packs = {}, []
    upload = set()
    for name, pin in sorted(allow.items()):
        digest = checksum(pin)
        candidates = [p for p in manifest["packs"] if p.get("name") == name]
        require(len(candidates) == 1, "Missing or duplicate approved shard")
        p = candidates[0]
        sid, kind, length = p["sid"], p["kind"], p["bytes"]
        require(type(sid) is int and kind in ("base", "images", "index"), "Invalid shard ID or kind")
        suffix = "" if kind == "base" else "-" + kind
        require(name == f"{sid}{suffix}.zip" and p["url"] == "packs/" + name, "Invalid logical path")
        require(p["sha256"] == digest, "Approval no longer matches input manifest: " + name)
        require(type(length) is int and 0 < length < 2 * 1024**3, "Invalid release file size")
        rows = [s for s in manifest["series"] if s["id"] == sid]
        require(len(rows) == 1, "Missing or ambiguous series")
        series[sid] = record = filtered_series(rows[0])
        pack = dict(sid=sid, kind=kind, name=name, url="packs/" + name, bytes=length, sha256=digest,
                    count=record["count"], images=0, refs=0, asset=digest + ".zip",
                    tag=old_tags.get(digest, args.tag))
        if kind != "base":
            key = "refs" if kind == "index" else "images"
            require(type(p[key]) is int and 0 < p[key] <= record["count"], "Invalid pack count")
            pack[key] = p[key]
        if kind == "index":
            pack["indexSha256"] = checksum(p["indexSha256"])
        src = args.packs / name
        require(src.is_file() and not src.is_symlink() and src.stat().st_size == length, "Invalid local ZIP: " + name)
        dest = output / pack["asset"]
        if digest not in old_tags and digest not in upload:
            shutil.copyfile(src, dest)
            upload.add(digest)
        with (dest if dest.is_file() else src).open("rb") as stream:
            require(hashlib.file_digest(stream, "sha256").hexdigest() == digest, "ZIP digest mismatch: " + name)
            stream.seek(0)
            verify_zip(stream, pack, record)
        packs.append(pack)
    require(len(series) <= 2000 and len(packs) <= 6000 and len(upload) <= 999, "Too many shards or assets")
    result = dict(version=1, series=[series[k] for k in sorted(series)], packs=packs)
    data = json.dumps(result, ensure_ascii=False, separators=(",", ":")).encode()
    require(len(data) <= 4000000, "Manifest too large")
    (output / "sync.json").write_bytes(data)
    return len(packs), len(upload)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--manifest", type=Path, required=True, help="Saved /sync JSON")
    parser.add_argument("--packs", type=Path, required=True, help="Directory of local single-series ZIPs")
    parser.add_argument("--allow", type=Path, help="JSON object mapping approved ZIP names to SHA-256 (default: none)")
    parser.add_argument("--previous", type=Path, help="Earlier public sync.json from the SAME resource repository")
    parser.add_argument("--tag", required=True, help="New, unique resource release tag")
    parser.add_argument("--out", type=Path, required=True, help="New output directory; must not exist")
    args = parser.parse_args()
    if args.out.exists() or args.out.is_symlink():
        parser.error("Use a new output directory; existing releases are not overwritten")
    try:
        with tempfile.TemporaryDirectory(prefix="stage-", dir=args.out.parent) as temp:
            result = Path(temp) / "assets"
            result.mkdir()
            count, new = stage(args, result)
            result.rename(args.out)
    except (OSError, ValueError, TypeError, KeyError, AttributeError, zipfile.BadZipFile) as exc:
        parser.error(str(exc))
    print(f"Staged sync.json: {count} approved shards, {new} new ZIPs, {count-new} reused. Nothing uploaded.")


if __name__ == "__main__":
    main()
