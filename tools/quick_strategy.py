"""Compile WSD1 and reviewed 13-column effect fixtures to WSQS v1 data.

python tools/quick_strategy.py RZ-deck.txt fixture.tsv build/strategy.tsv
No card text, model calls, executable rules or executable templates are shipped.
The checksum detects accidental changes, not the identity of a publisher.
"""
import argparse
import base64
import hashlib
from pathlib import Path
import re
import struct
import zlib


# Complete programs, not keyword matches. One primary role per effect profile.
ROLES = {
    "LONE;MEM4": "SCOUT",
    "GROW2;RESCUE": "RESCUE",
    "SAVE;REST15": "GUARD",
    "CLOCKFIND;ALARM2": "ALARM",
    "GLOBAL5;BOOKLOOT": "AURA",
    "SPIRIT4;GIVE10": "SEARCH",
    "CLOCKBOMB": "BOMB",
    "BACKPLUS;B1000": "BACKUP",
    "PAIR40;ATK_DOUBLE": "DOUBLE",
    "GROW1;SELFLOW": "RETURN",
    "CX4": "COMBO",
    "SUP3;LOOT;FREEZE": "ASSIST",
    "ANTIHIGH;B2500": "COUNTER",
    "EARLY_CX2;SCALE5;PLAY_DROP_HEAL_STOCK": "HEAL",
    "EXILE3;CALL": "CALL",
    "EARLY_CLOCK;LOOK3;SHIELD": "SHIELD",
    "CX:book": "BOOK",
}

# Planner v1. Positive magnitudes; the engine fixes the context and sign.
TUNING = {
    "CLOCK_HAND": 5,
    "CLOCK_LATE": 5,
    "CLOCK_HEAL_STOCK": 3,
    "HEAL_DECK": 5,
    "HEAL_CLOCK": 3,
    "RESERVE": 2,
    "SEARCH_HAND": 5,
    "SEARCH_LIMIT": 7,
    "SEARCH_DECK": 8,
    "SEARCH_URGENT": 4,
    "FREEZE_STOCK": 3,
    "CALL_STOCK": 4,
    "CX_DECK_MIN": 3,
    "CX_DECK_MAX": 5,
    "CALL_DECK_MIN": 2,
    "CALL_DECK_MAX": 3,
    "CALL_ATTACKERS": 2,
    "RANK_CX_STAGE": 32,
    "RANK_CX_HAND": 19,
    "RANK_CX": 3,
    "RANK_URGENT": 120,
    "RANK_HEAL_LATE": 95,
    "RANK_SHIELD_READY": 70,
    "RANK_SEARCH": 44,
    "RANK_COMBO": 54,
    "RANK_SHIELD": 57,
    "RANK_ALARM": 39,
    "RANK_CALL": 66,
    "RANK_HEAL": 48,
    "RANK_DOUBLE": 34,
    "RANK_AURA": 29,
    "RANK_READY": 12,
    "RANK_OTHER": 3,
    "RANK_POWER_UNIT": 600,
    "RANK_ZERO": 9,
    "CLOCK_ALARM": 200,
    "LEVEL_PRIMARY": 75,
    "LEVEL_OTHER": 45,
    "LEVEL_KEY": 20,
    "LEVEL_CX": 25,
    "DISCARD_RETURN": 9,
    "SAVE_SUPPORT": 9,
    "BOOST_FRONT": 50,
    "BOOST_WIN": 55,
    "BOOST_GAP": 2000,
    "CX_SHIELD": 80,
    "CX_COMBO": 60,
    "BACK_SEARCH": 53,
    "BACK_DUPLICATE": 6,
    "BACK_AURA": 45,
    "BACK_ASSIST": 46,
    "BACK_EARLY": 7,
    "BACK_GUARD": 17,
    "BACK_COVER": 8,
    "BACK_SHORT": 32,
    "FRONT_BASE": 25,
    "FRONT_POWER_UNIT": 500,
    "FRONT_SOUL": 5,
    "FRONT_COST": 3,
    "FRONT_SEARCH": 27,
    "FRONT_SUPPORT": 14,
    "FRONT_COUNTER": 15,
    "FRONT_LONE": 8,
    "FRONT_RESCUE": 9,
    "FRONT_SHIELD": 36,
    "FRONT_COMBO": 32,
    "FRONT_URGENT": 140,
    "FRONT_HEAL": 22,
    "FRONT_BOMB": 45,
    "FRONT_CALL": 42,
    "REPLACE_UNIT": 300,
    "FRONT_HEAL_LATE": 44,
    "FRONT_SHORT": 14,
    "FRONT_SHIELD_FULL": 12,
    "LANE_DIRECT": 9,
    "LANE_WIN": 15,
    "LANE_EQUAL": 3,
    "LANE_LOSE": 8,
    "FRONT_LOOK": 14,
    "FRONT_FIND": 22,
    "FRONT_SCOUT": 9,
    "FRONT_RESERVE": 40,
    "ACT_URGENT": 58,
    "ACT_SEARCH": 23,
    "ACT_FREEZE": 16,
    "ACT_GUARD": 18,
    "ACT_SCOUT": 28,
    "ORDER_DEFAULT": 4,
    "ORDER_DOUBLE": 100,
    "ORDER_RESCUE_WAIT": 18,
    "ORDER_COMBO": 24,
    "ORDER_CALL_FIRST": 65,
    "ORDER_CALL_WAIT": 16,
    "ORDER_CALL_LAST": 45,
    "ORDER_BASE": 8,
    "ORDER_SOUL": 4,
    "ORDER_EXACT": 18,
    "ORDER_OVER": 12,
    "ORDER_ZERO": 60,
    "ORDER_RESCUE_LAST": 30,
    "ORDER_WIN": 7,
    "ORDER_EQUAL": 1,
    "ORDER_LOSE": 6,
    "ORDER_BOMB": 34,
    "ORDER_SIDE_CALL": 35,
}


def require(ok, message):
    if not ok:
        raise ValueError(message)


def decode(path):
    """Strict bounded subset of DeckCode.java for a single 50-card list."""
    require(path.stat().st_size <= 65536, "oversized deck code")
    code = "".join(path.read_text("utf-8-sig").split())
    require(code.startswith("WSD1:"), "expected WSD1")
    payload = code[5:].encode("ascii")
    raw = base64.urlsafe_b64decode(payload + b"=" * (-len(payload) % 4))
    require(len(raw) > 4 and base64.urlsafe_b64encode(raw).rstrip(b"=") == payload,
            "invalid WSD1 encoding")
    require(zlib.crc32(raw[:-4]) == int.from_bytes(raw[-4:], "big"), "invalid WSD1 CRC")
    stream = zlib.decompressobj()
    data = stream.decompress(raw[:-4], 20000)
    require(stream.eof and not stream.unused_data and not stream.unconsumed_tail,
            "invalid or oversized WSD1 stream")
    pos = 0

    def number(fmt):
        nonlocal pos
        value, = struct.unpack_from(fmt, data, pos)
        pos += struct.calcsize(fmt)
        return value

    def string(limit):
        nonlocal pos
        size = number(">H")
        require(0 < size <= limit * 3 and pos + size <= len(data), "invalid string size")
        value = data[pos:pos + size].decode("utf-8")
        pos += size
        require(value.strip() and len(value.encode("utf-16-le")) <= 2 * limit
                and not re.search(r"[\x00-\x1f\x7f-\x9f]", value), "invalid WSD1 text")
        return value

    string(100)  # Deck names and card order are deliberately not binding.
    size = number(">H")
    require(0 < size <= 50, "invalid number of entries")
    counts = {}
    for _ in range(size):
        card, copies, sid = string(120), number(">i"), number(">i")
        require(re.fullmatch(r"RZ/[A-Za-z0-9.-]+", card) and card not in counts
                and 1 <= copies <= 4 and sid in (72, -2147483648), "invalid RZ entry")
        counts[card] = copies
    require(pos == len(data) and sum(counts.values()) == 50, "expected exactly 50 cards")
    return counts


def compile_strategy(deck, fixture):
    counts = decode(deck)
    require(fixture.stat().st_size <= 262144, "oversized fixture")
    cards, titles, targets = {}, {}, {}
    colors = {}
    for line in fixture.read_text("utf-8-sig").splitlines():
        fields = line.split("\t")
        require(len(fields) == 13, "expected 13 fixture fields")
        card, qty, title, color, kind, trigger, rule, lv, cost, power, soul, traits, names = fields
        require(card in counts and card not in cards and str(counts[card]) == qty,
                "fixture does not match WSD1")
        role = ROLES.get(rule)
        require(role and title.strip() and color in ("blue", "green"), "unsupported effect or color")
        if role == "BOOK":
            require((kind, trigger, color, lv, cost, power, soul) ==
                    ("cx", "book", "blue", "0", "0", "0", "0"), "invalid book")
        else:
            require(kind == "char" and trigger in ("none", "soul")
                    and lv in ("0", "1", "2", "3") and cost in ("0", "1", "2")
                    and re.fullmatch("[1-9][0-9]{2,4}", power) and soul in ("1", "2")
                    and "精霊" in traits.split(",") and {"魔法", "武器"}.intersection(traits.split(",")),
                    "invalid spirit")
        colors[color] = colors.get(color, 0) + counts[card]
        cards[card] = "\t".join(("CARD", card, qty, role, rule))
        titles.setdefault(role, set()).add(title)
        targets.setdefault(role, []).append(names.split(","))

    require(cards.keys() == counts.keys() and titles.keys() == set(ROLES.values()),
            "incomplete effect coverage")
    require(len(titles["BOOK"]) == 2 and
            sum(counts[c] for c in cards if "\tBOOK\t" in cards[c]) == 8,
            "expected two book climaxes, eight copies")
    for role, target in (("DOUBLE", "SEARCH"), ("CALL", "RETURN"), ("SHIELD", "ALARM")):
        require(all(t and t[0] in titles[target] for t in targets[role]), "missing " + target)
    books = [t[-1] for role in ("SHIELD", "COMBO") for t in targets[role]]
    require(set(books) == titles["BOOK"], "missing climax link")
    primary = max(colors, key=colors.get)
    require(primary == "blue", "not a blue book deck")
    rows = ["WSQS\t1\tBLUE_BOOK\t" + primary]
    rows += [f"PARAM\t{k}\t{v}" for k, v in TUNING.items()]
    rows += [cards[card] for card in sorted(cards)]
    body = ("\n".join(rows) + "\n").encode("ascii")
    return body + b"SHA256\t" + hashlib.sha256(body).hexdigest().encode("ascii") + b"\n"


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("deck", type=Path)
    parser.add_argument("fixture", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    try:
        require(args.output.resolve() not in (args.deck.resolve(), args.fixture.resolve()),
                "cannot overwrite input")
        result = compile_strategy(args.deck, args.fixture)
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_bytes(result)
        print(f"WSQS v1 BLUE_BOOK: 50 cards, {len(ROLES)} roles, {len(TUNING)} parameters")
    except (ValueError, OSError, zlib.error, struct.error) as exc:
        parser.error(str(exc))
