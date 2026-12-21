"""Generate the CPK battle asset from an installed pack, without copying card text or art.

    python tools/cpk_battle.py path/to/175.zip [--check]

Review changes to card text against the battle rules before accepting new hashes.
"""
import argparse
import hashlib
import json
import zipfile
from collections import Counter
from pathlib import Path

ASSET = Path(__file__).resolve().parents[1] / "tools/cpk-battle.json"
PREFIX = "CPK/WE53-"
# Sorted print IDs only. A new print needs review, not automatic trigger inheritance.
REVIEWED_IDS = "4a0a3a4c5ca4837e5627573ae3c4230528688aec00a90d69a96183ce80f1a7d9"
TYPES = {"キャラ": "ch", "クライマックス": "cx", "イベント": "ev"}
STATS = ("level", "cost", "power", "soul")
PROMOS = {"P01": "P01", "P01EX": "P01", "P02S": "P02S", "P04EX": "P04EX"}

# Cross-checked all 168 prints against ws-tcg.com/cardlist/search/?keyword=CPK%2FWE53- (2026-12-21).
# Gate includes a soul icon here. Four PR cards verified from official trigger fields.
# This is NOT derived from level/cost: e.g. 55 is blank, 56 has soul.
TRIGGERS = {
    "none": "01 02 03 04 05 06 07 08 09 10 11 12 13 14 15 16 29 "
            "34 35 36 37 38 39 40 41 42 43 44 45 46 47 48 49 50 51 52 53 54 55 67 P01 P02S P04EX",
    "soul": "17 18 19 20 21 22 23 24 25 26 27 28 56 57 58 59 60 61 62 63 64 65 66",
    "door": "30 31 32 33",
    "gate": "68 70",
    "book": "69",
}
CX_ICONS = {"door": "salvage", "gate": "gate", "book": "draw"}

# Mono-colour practice decks with matching climaxes. Four copies plus a pair.
STARTERS = (
    ("赤色 · 快攻", "01 05 08 10 11 13 15 16 20 25 30 32", "24"),
    ("蓝色 · 协攻", "34 41 43 45 46 50 53 55 56 65 68 69", "62"),
)


def sha(text):
    return hashlib.sha256(text.encode("utf-8")).hexdigest()


def generate(rows):
    by_id = {row["id"]: row for row in rows}
    if len(rows) != len(by_id) or sha("\n".join(sorted(by_id))) != REVIEWED_IDS:
        raise ValueError("Unexpected CPK print inventory; review IDs and trigger icons")
    icons = {rule: icon for icon, rules in TRIGGERS.items() for rule in rules.split()}
    if len(icons) != sum(len(group.split()) for group in TRIGGERS.values()):
        raise ValueError("Duplicate trigger assignment")

    cards = {}
    for cid, row in sorted(by_id.items()):
        code = cid[len(PREFIX):]
        rule = PROMOS[code] if code.startswith("P") else code[:2]
        base = by_id[PREFIX + rule]
        if any(row[k] != base[k] for k in (*STATS, "type", "color", "title", "jp")):
            raise ValueError(f"Print no longer matches rule {rule}: {cid}")
        if not row["jp"] or any(type(row[k]) is not int or row[k] < 0 for k in STATS):
            raise ValueError(f"Missing text or invalid stats: {cid}")
        icon = icons[rule]
        kind = TYPES[row["type"]]
        if (kind == "cx") != (icon in CX_ICONS) or (
            kind == "cx" and f"[[{CX_ICONS[icon]}.gif]]" not in row["jp"]
        ):
            raise ValueError(f"Unexpected climax trigger: {cid}")
        cards[cid] = {
            "rule": rule, "sha256": sha(row["jp"]),
            "identity": sha("\n".join([row["title"], *row["features"]])),
            "vr": "VR" in row["features"], "trait": bool({"VR", "現実"} & set(row["features"])),
            "soulTrigger": int(icon in ("soul", "gate")),
            **{k: row[k] for k in STATS},
            "color": row["color"], "type": kind, "trigger": icon,
        }

    decks = []
    for name, fours, pair in STARTERS:
        counts = {PREFIX + code: 4 for code in fours.split()}
        counts[PREFIX + pair] = 2
        titles = Counter()
        for cid, count in counts.items():
            titles[by_id[cid]["title"]] += count
            if cards[cid]["trigger"] == "unknown":
                raise ValueError(f"Unverified trigger in {name}: {cid}")
        cx = sum(n for cid, n in counts.items() if cards[cid]["type"] == "cx")
        if sum(counts.values()) != 50 or cx != 8 or max(titles.values()) > 4:
            raise ValueError(f"Invalid starter: {name}")
        decks.append({"name": name, "cards": dict(sorted(counts.items()))})
    return {"version": 1, "sid": 175, "cards": cards, "decks": decks}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("pack", type=Path, help="CPK catalog ZIP")
    parser.add_argument("--check", action="store_true", help="verify without writing")
    args = parser.parse_args()
    with zipfile.ZipFile(args.pack) as pack:
        data = generate(json.loads(pack.read("catalog/175.json")))
    raw = (json.dumps(data, ensure_ascii=False, indent=2) + "\n").encode("utf-8")
    if args.check:
        if not ASSET.is_file() or ASSET.read_bytes().replace(b"\r\n", b"\n") != raw:
            parser.error("CPK asset missing or out of date")
    else:
        ASSET.parent.mkdir(parents=True, exist_ok=True)
        ASSET.write_bytes(raw)
    print(len(data["cards"]), "prints,", len(data["decks"]), "starter decks")
    print(Counter(c["trigger"] for c in data["cards"].values()))


if __name__ == "__main__":
    main()
