"""Glowfin: swaps the old sea friend drawings on people's accounts for the new pictures (Ben 2026-12-23).

The profile pictures are new: the same 8 animals in the same 8 colours, made in 3D. The TV and phone app draws a picked
one by itself, but the copy saved on the person's Jellyfin account (what the browser, a new TV and Jellyfin's own apps
show) is still the old drawing, and one picked in the browser is only saved there. So Tower looks at every account's
picture once: when it is one of Glowfin's old drawings, it is replaced by the same animal in the same colour.

- Only a picture that matches an old drawing is ever touched. Someone's own photo stays.
- A picture is looked at once and remembered by its tag, so this costs next to nothing. It keeps looking, because a TV
  with an older Glowfin can still save an old drawing.
- LOOKS holds how the old drawings look (8 x 8 squares of colour each), made with server/tools/seafriends_looks.py.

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

KEEP_FILE = "/saves/.benflix/sea-friends.json"
FIRST_WAIT_S = 120
CHECK_EVERY_S = 900

ANIMALS = ("fish", "whale", "octopus", "jelly", "turtle", "crab", "puffer", "star")
SIDE = 256  # every old drawing was saved as a 256 x 256 PNG
SQUARES = 8
CLOSE = 5.0  # the most a saved drawing may differ from the one it is (average step of 0-255 per square)
# 2 sets of drawings (Nov 18 and Dec 3) x 8 animals x 8 colours (the app's order) x 64 squares x red, green, blue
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
    """(width, height, rows of red-green-blue-see-through bytes) of an 8-bit colour PNG, or None"""
    if png[:8] != b"\x89PNG\r\n\x1a\n":
        return None
    at, packed, head = 8, [], None
    while at + 8 <= len(png):
        size, kind = struct.unpack(">I4s", png[at : at + 8])
        data = png[at + 8 : at + 8 + size]
        if kind == b"IHDR":
            head = struct.unpack(">IIBBBBB", data)
            # Anything but a drawing's own size is somebody's own picture, no need to unpack it
            if head[:3] != (SIDE, SIDE, 8) or head[3] not in (2, 6) or head[6]:
                return None
        elif kind == b"IDAT":
            packed.append(data)
        elif kind == b"IEND":
            break
        at += size + 12
    if not head:
        return None
    step = 4 if head[3] == 6 else 3
    line = SIDE * step
    raw = zlib.decompressobj().decompress(b"".join(packed), (line + 1) * SIDE)
    if len(raw) != (line + 1) * SIDE:
        return None
    rows, last = [], bytearray(line)
    for y in range(SIDE):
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
    return step, rows


def look(png):
    """How a picture looks: the average colour of 8 x 8 squares, or None when it can't be one of the drawings"""
    got = pixels(png)
    if not got:
        return None
    step, rows = got
    # The drawings are round, so their corners are see-through
    if step != 4 or rows[0][3] or rows[-1][-1]:
        return None
    size = SIDE // SQUARES
    out = []
    for sy in range(SQUARES):
        for sx in range(SQUARES):
            total = [0, 0, 0]
            for y in range(sy * size + 1, (sy + 1) * size, 3):
                row = rows[y]
                for x in range(sx * size + 1, (sx + 1) * size, 3):
                    i = x * 4
                    clear = row[i + 3]
                    for c in range(3):
                        total[c] += row[i + c] * clear
            n = len(range(1, size, 3)) ** 2 * 255
            out += [t // n for t in total]
    return out


_looks = []


def known():
    """The old drawings' looks, unpacked on first use: [(animal, colour, look)]"""
    if not _looks:
        data = zlib.decompress(base64.b64decode(LOOKS))
        size = SQUARES * SQUARES * 3
        for n in range(len(data) // size):
            _looks.append((n // 8 % 8, n % 8, data[n * size : (n + 1) * size]))
    return _looks


def which(png):
    """(animal 0-7, colour 0-7) when the picture is one of Glowfin's old drawings, otherwise None"""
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
        # The picture as it was saved (a drawing is a PNG already, so Jellyfin sends the very same file)
        status, png, _ = _jf("GET", f"/Users/{uid}/Images/Primary?format=Png&quality=100", token=token, device_id="benflix-helper")
        if status != 200:
            continue
        found = which(png)
        if found and not _swap(uid, token, *found):
            continue  # not saved: try again next time
        if found:
            swapped += 1
            log(f"{user.get('Name')}: {ANIMALS[found[0]]} swapped for the new picture")
        else:
            kept[uid], changed = tag, True
    if changed:
        _write_kept(kept)
    return swapped


def _swap(uid, token, animal, colour):
    """Saves the new picture of the same animal and colour on the account. True when Jellyfin took it."""
    new = _file_for(f"img/sea/{ANIMALS[animal]}_{colour}.jpg")
    if not new:
        log("the new pictures aren't here yet, trying again later")
        return False
    with open(new[0], "rb") as f:
        body = base64.b64encode(f.read())  # Jellyfin takes the picture as base64 text
    status, _, _ = _jf("POST", f"/Users/{uid}/Images/Primary", token=token, body=body, device_id="benflix-helper", content_type="image/jpeg")
    if status >= 300:
        log(f"Jellyfin answered {status} when saving a new picture")
    return status < 300
