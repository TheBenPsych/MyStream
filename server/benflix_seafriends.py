"""Glowfin: swaps the old sea friend pictures on people's accounts for the new profile pictures (Ben 2026-12-23).

The sea friends (8 animals in 8 colours) are gone; there are 100 new pictures, every one different. The TV and phone app
shows a picked one's new picture by itself, but the copy saved on the person's Jellyfin account (what the browser, a new
TV and Jellyfin's own apps show) is still the sea friend, and one picked in the browser is only saved there. So Tower
looks at every account's picture once: when it is one of the old sea friends, it is replaced by the new picture closest
to its colour (NEW_PICTURE).

- Only a picture that matches an old one is ever touched. Someone's own photo stays.
- A picture is looked at once and remembered by its tag, so this costs next to nothing. It keeps looking, because a TV
  with an older Glowfin can still save an old picture.
- LOOKS holds how the old pictures look (8 x 8 squares of colour each), made with server/tools/seafriends_looks.py.

Only uses the Python standard library.
"""

import base64
import json
import os
import struct
import threading
import time
import zlib

_jf = None  # helper's jellyfin_call(method, path, token=None, body=None, device_id=..., content_type=...)
_admin = None  # () -> (admin token, admin user id)
_file_for = None  # benflix_web.file_for: where one of the browser's files is, (path, type) or None

KEEP_FILE = "/saves/.benflix/sea-friends-2.json"  # a new name whenever LOOKS grows, so everyone is looked at again
FIRST_WAIT_S = 120
CHECK_EVERY_S = 900

ANIMALS = ("fish", "whale", "octopus", "jelly", "turtle", "crab", "puffer", "star")
# What each one turned into: a row per animal, in the order of the 8 old colours (the app's order). The app
# (ProfilePicture.kt) and the browser (js/pictures.js) have the same list.
NEW_PICTURE = (
    "planet island pirate heroine headphones tv gamepad viking".split(),
    "wizard astronaut diver lighthouse farm castle pizza igloo".split(),
    "cinema arcade robot detective city ninja archer city".split(),
    "vinyl orbit wave popcorn knot bloom wave peaks".split(),
    "spiral diver mushrooms desert cabin pagoda treehouse cabin".split(),
    "headphones pilot ticket cowboy popstar samurai mushrooms windmill".split(),
    "ferris windmill clapper soda rocket popstar ticket rocket".split(),
    "knot rocket camp reel orbit sunrise robot orbit".split(),
)
ROUND = 256  # the two sets of drawings were saved as round 256 x 256 PNGs
SQUARE = 400  # the lifelike 3D set of Dec 23 was saved as square 400 x 400 JPEGs
SQUARES = 8
CLOSE = 5.0  # the most a saved drawing may differ from the one it is (average step of 0-255 per square)
# 3 sets (drawings of Nov 18 and Dec 3, lifelike 3D of Dec 23 2026) x 8 animals x 8 colours (the app's order) x 64 squares x red, green, blue
LOOKS = (
    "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"
)


def log(text):
    print("sea friends: " + text, flush=True)


def start(jellyfin_call, admin, file_for):
    """Called once by the helper when it starts"""
    global _jf, _admin, _file_for
    _jf, _admin, _file_for = jellyfin_call, admin, file_for
    threading.Thread(target=_loop, name="sea-friends", daemon=True).start()


def _loop():
    time.sleep(FIRST_WAIT_S)
    while True:
        try:
            check()
        except Exception as e:  # noqa: BLE001
            log(f"check failed ({e}), trying again later")
        time.sleep(CHECK_EVERY_S)


def pixels(png):
    """(side, bytes per dot, rows of red-green-blue(-see-through) bytes) of a PNG in one of the known sizes, or None"""
    if png[:8] != b"\x89PNG\r\n\x1a\n":
        return None
    at, packed, head = 8, [], None
    while at + 8 <= len(png):
        size, kind = struct.unpack(">I4s", png[at : at + 8])
        data = png[at + 8 : at + 8 + size]
        if kind == b"IHDR":
            head = struct.unpack(">IIBBBBB", data)
            # Anything but one of the old pictures' own sizes is somebody's own picture, no need to unpack it
            if head[:3] not in ((ROUND, ROUND, 8), (SQUARE, SQUARE, 8)) or head[3] not in (2, 6) or head[6]:
                return None
        elif kind == b"IDAT":
            packed.append(data)
        elif kind == b"IEND":
            break
        at += size + 12
    if not head:
        return None
    step = 4 if head[3] == 6 else 3
    side = head[0]
    line = side * step
    raw = zlib.decompressobj().decompress(b"".join(packed), (line + 1) * side)
    if len(raw) != (line + 1) * side:
        return None
    rows, last = [], bytearray(line)
    for y in range(side):
        how = raw[y * (line + 1)]
        row = bytearray(raw[y * (line + 1) + 1 : (y + 1) * (line + 1)])
        if how == 1:
            for i in range(step, line):
                row[i] = (row[i] + row[i - step]) & 255
        elif how == 2:
            row = bytearray((a + b) & 255 for a, b in zip(row, last))
        elif how == 3:
            for i in range(line):
                row[i] = (row[i] + (((row[i - step] if i >= step else 0) + last[i]) >> 1)) & 255
        elif how == 4:
            for i in range(line):
                a, b, c = (row[i - step], last[i], last[i - step]) if i >= step else (0, last[i], 0)
                p = a + b - c
                da, db, dc = abs(p - a), abs(p - b), abs(p - c)
                row[i] = (row[i] + (a if da <= db and da <= dc else b if db <= dc else c)) & 255
        rows.append(row)
        last = row
    return side, step, rows


def look(png):
    """How a picture looks: the average colour of 8 x 8 squares, or None when it can't be one of the old ones"""
    got = pixels(png)
    if not got:
        return None
    side, step, rows = got
    # The drawings are round, so their corners are see-through
    if side == ROUND and (step != 4 or rows[0][3] or rows[-1][-1]):
        return None
    size = side // SQUARES
    out = []
    for sy in range(SQUARES):
        for sx in range(SQUARES):
            total = [0, 0, 0]
            for y in range(sy * size + 1, (sy + 1) * size, 3):
                row = rows[y]
                for x in range(sx * size + 1, (sx + 1) * size, 3):
                    i = x * step
                    clear = row[i + 3] if step == 4 else 255
                    for c in range(3):
                        total[c] += row[i + c] * clear
            n = len(range(1, size, 3)) ** 2 * 255
            out += [t // n for t in total]
    return out


_looks = []


def known():
    """The old pictures' looks, unpacked on first use: [(animal, colour, look)]"""
    if not _looks:
        data = zlib.decompress(base64.b64decode(LOOKS))
        size = SQUARES * SQUARES * 3
        for n in range(len(data) // size):
            _looks.append((n // 8 % 8, n % 8, data[n * size : (n + 1) * size]))
    return _looks


def which(png):
    """(animal 0-7, colour 0-7) when the picture is one of Glowfin's old ones, otherwise None"""
    seen = look(png)
    if not seen:
        return None
    best, animal, colour = min((sum(abs(a - b) for a, b in zip(seen, old)) / len(old), an, co) for an, co, old in known())
    return (animal, colour) if best <= CLOSE else None


def _read_kept():
    try:
        with open(KEEP_FILE) as f:
            kept = json.load(f)
        return kept if isinstance(kept, dict) else {}
    except (OSError, ValueError):
        return {}


def _write_kept(kept):
    try:
        os.makedirs(os.path.dirname(KEEP_FILE), exist_ok=True)
        with open(KEEP_FILE + ".tmp", "w") as f:
            json.dump(kept, f)
        os.replace(KEEP_FILE + ".tmp", KEEP_FILE)
    except OSError as e:
        log(f"couldn't save which pictures were looked at ({e})")


def check():
    """Looks at every account's picture that hasn't been looked at yet. Returns how many were swapped."""
    token = (_admin() or (None, None))[0]
    if not token:
        return 0
    status, data, _ = _jf("GET", "/Users", token=token, device_id="benflix-helper")
    if status != 200:
        raise RuntimeError(f"Jellyfin answered {status} for the list of people")
    kept, swapped, changed = _read_kept(), 0, False
    for user in json.loads(data or b"[]"):
        uid, tag = user.get("Id"), user.get("PrimaryImageTag")
        if not uid or not tag or kept.get(uid) == tag:
            continue
        # As a PNG: the drawings already are, and Jellyfin turns the 3D ones (JPEG) into one at the same size
        status, png, _ = _jf("GET", f"/Users/{uid}/Images/Primary?format=Png&quality=100", token=token, device_id="benflix-helper")
        if status != 200:
            continue
        found = which(png)
        if found and not _swap(uid, token, *found):
            continue  # not saved: try again next time
        if found:
            swapped += 1
            log(f"{user.get('Name')}: {ANIMALS[found[0]]} swapped for {NEW_PICTURE[found[0]][found[1]]}")
        else:
            kept[uid], changed = tag, True
    if changed:
        _write_kept(kept)
    return swapped


def _swap(uid, token, animal, colour):
    """Saves the picture this old one turned into on the account. True when Jellyfin took it."""
    new = _file_for(f"img/pic/{NEW_PICTURE[animal][colour]}.jpg")
    if not new:
        log("the new pictures aren't here yet, trying again later")
        return False
    with open(new[0], "rb") as f:
        body = base64.b64encode(f.read())  # Jellyfin takes the picture as base64 text
    status, _, _ = _jf("POST", f"/Users/{uid}/Images/Primary", token=token, body=body, device_id="benflix-helper", content_type="image/jpeg")
    if status >= 300:
        log(f"Jellyfin answered {status} when saving a new picture")
    return status < 300
