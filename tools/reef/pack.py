#!/usr/bin/env python3
"""
Packs the big aquarium (the fish tank screensaver) into app/src/main/assets/reef.

  pip install numpy pillow etcpak fast_simplification scipy
  python3 tools/reef/pack.py <folder>

The folder is kept in the project's files (aquarium-screensaver/big-tank/tv/src). It holds
  img/          the painted skins, the shapes of the skins (_n), the reef in slices, the light (caustic.png)
  lod/          every animal as a 3D shape, in a few sizes: hi, mid, and for school fish hi, lo, tiny
  people2.json  the visitors and their things
  moves2.bin    recordings of how real people stand, walk and sit, 30 moments a second (floats)

The recordings: "The data used in this project was obtained from mocap.cs.cmu.edu. The database was created
with funding from NSF EIA-0196217." Free to use, also in apps.

Everything is made as small as a TV can use it, so a slow TV has little to read and little to draw:
  meshes.bin    for each shape: corner count, index count (ints), then the corners, then the indices
                (shorts, padded to an even number). Corners are whole numbers, 16 or 20 bytes each
  people.bin    for each visitor: how tall, then x, y, z of 17 joints (floats)
  moves.bin     how many recordings, then for each one: what it shows (ReefMoveKind), how many moments
                (ints), seconds, leg lengths a second (floats), and for each moment how 17 joints are
                turned (4 shorts each) and where the hips are (3 shorts)
  *.etc1        skins packed the way graphics chips read them (an eighth of the memory), with
                all their smaller copies. Two ints first: width and height
  still.webp    one finished picture for a TV that cannot draw the tank (saved from the app, not made here)
  *.webp        the reef slices (see-through parts allowed) and the shapes of the skins
Everything is little-endian. ReefPainter.kt reads the shapes in the order they are written here.
"""
import base64
import json
import os
import struct
import sys

import etcpak
import fast_simplification
import numpy as np
from PIL import Image
from scipy.spatial import cKDTree

SRC = sys.argv[1]
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../app/src/main/assets/reef")
os.makedirs(OUT, exist_ok=True)

# The order of ReefKind, ReefSchoolKind, ReefPerson and ReefProp in the app
SINGLES = {
    "whaleshark": 2048, "shark": 1024, "hammer": 1024, "sawfish": 1024, "manta": 1024, "turtle": 1024,
    "cownose": 512, "eagle": 512, "grouper": 512, "napoleon": 512, "angel": 512, "remora": 256,
}
SCHOOLS = {"golden": 512, "spade": 512, "jack": 512, "barra": 512, "snapper": 512, "anthias": 256, "chromis": 256, "tang": 256}
PEOPLE = (
    "man dad big coat woman lady mum afro curvy scarf girl boy kid girl2 boy2 tot teen gramps gran teacher"
).split()
PROPS = {"bench": 0.6, "stroller": 0.35, "chair": 0.35, "cane": 1, "phone": 0.3, "balloon": 1}
SLICES = ["sand", "xfar", "far", "near", "soft", "front", "softf"]
SLICE_WIDTH = 2048

POINT = 16384.0  # one metre (or one body length); reaches from -2 to 2

shapes = []
report = []


def whole(a, one):
    """Numbers as whole numbers: 1 becomes [one]"""
    most = {POINT: 32767, 127: 127, 65535: 65535}[one]
    n = np.round(np.asarray(a, float) * one)
    assert n.max() <= most * 1.02 and n.min() >= -most * 1.02, "Too big to keep"
    return np.clip(n, 0 if one == 65535 else -most, most)


def add(name, corners, faces):
    assert len(corners) < 65536 and len(faces)
    idx = np.asarray(faces, "<u2").ravel()
    shapes.append(struct.pack("<ii", len(corners), len(idx)) + corners.tobytes() + idx.tobytes() + b"\0" * (len(idx) % 2 * 2))
    report.append(f"{name}: {len(corners)} corners, {len(faces)} triangles")


def fast_order(faces):
    """Triangles next to each other in the list share corners, so the chip works each corner out once"""
    faces = [tuple(int(i) for i in f) for f in faces]
    at = {}
    for n, f in enumerate(faces):
        for i in f:
            at.setdefault(i, []).append(n)
    done, out, recent = [False] * len(faces), [], []
    nxt = 0
    while len(out) < len(faces):
        best, most = None, 0
        for i in recent:
            for n in at[i]:
                if not done[n]:
                    k = sum(j in recent for j in faces[n])
                    if k > most:
                        best, most = n, k
            if most == 3:
                break
        if best is None:
            while done[nxt]:
                nxt += 1
            best = nxt
        done[best] = True
        out.append(faces[best])
        recent = (list(faces[best]) + [i for i in recent if i not in faces[best]])[:16]
    return np.array(out)


def directions(v, n, f):
    """Which way every corner faces. On the thinnest fins the two sides cancel out; those get their own side's"""
    lost = np.linalg.norm(n, axis=1) < 0.9
    flat = np.cross(v[f[:, 1]] - v[f[:, 0]], v[f[:, 2]] - v[f[:, 0]])
    own = np.zeros_like(n)
    for k in range(3):
        np.add.at(own, f[:, k], flat)
    size = np.linalg.norm(own, axis=1)
    own = np.where(size[:, None] > 1e-12, own / (size[:, None] + 1e-30), [0, 1, 0])
    return np.where(lost[:, None], own, n)


def outward(v, n, f):
    """The app only draws the outside of a shape, so every triangle has to agree on what the outside is"""
    same = np.unique(np.round(v, 5), axis=0, return_inverse=True)[1].ravel()
    edges = {}
    for i, t in enumerate(same[f]):
        for a, b in ((t[0], t[1]), (t[1], t[2]), (t[2], t[0])):
            edges.setdefault((min(a, b), max(a, b)), []).append((i, a < b))
    beside = [[] for _ in f]
    for (a, b), both in edges.items():
        if len(both) == 2 and a != b:
            (i, x), (j, y) = both
            beside[i].append((j, x == y))
            beside[j].append((i, x == y))
    turn, part = np.zeros(len(f), bool), np.full(len(f), -1)
    for start in range(len(f)):
        if part[start] >= 0:
            continue
        part[start], todo = start, [start]
        while todo:
            i = todo.pop()
            for j, other in beside[i]:
                if part[j] < 0:
                    part[j], turn[j] = start, turn[i] ^ other
                    todo.append(j)
        mine = part == start
        q = v[f[mine]] - v[f[mine]].mean((0, 1))
        room = np.einsum("ij,ij->i", q[:, 0], np.cross(q[:, 1], q[:, 2])) * np.where(turn[mine], -1, 1)
        if room.sum() < -1e-9:  # inside out
            turn[mine] ^= True
    if not turn.any():
        return n, f
    f = np.where(turn[:, None], f[:, ::-1], f)
    flat = np.cross(v[f[:, 1]] - v[f[:, 0]], v[f[:, 2]] - v[f[:, 0]])
    new = np.zeros_like(n)
    for k in range(3):
        np.add.at(new, same[f[:, k]], flat)
    new = new[same] / (np.linalg.norm(new[same], axis=1)[:, None] + 1e-12)
    wrong = np.isin(same, same[f[turn]])
    return np.where(wrong[:, None], new, n), f


def close_nose(z):
    """Some bodies are open at the very tip of the nose. A few triangles close them"""
    v, f = z["v"], z["f"]
    same = np.unique(np.round(v, 5), axis=0, return_inverse=True)[1].ravel()
    edges = {}
    for t in f:
        for a, b in ((t[0], t[1]), (t[1], t[2]), (t[2], t[0])):
            key = (min(same[a], same[b]), max(same[a], same[b]))
            edges.setdefault(key, []).append((a, b))
    # Only the body itself reaches this far forward
    tip = v[:, 0].min() + 0.03
    rim = [e[0] for k, e in edges.items() if len(e) == 1 and k[0] != k[1] and v[e[0][0], 0] < tip and v[e[0][1], 0] < tip]
    if len(rim) < 4:
        return 0
    ring = np.unique(np.array(rim))
    if max(np.linalg.norm(z["n"][ring], axis=1)) < 0.5:
        return 0
    middle = len(v)
    for k in ("v", "n", "uv", "w", "t"):
        z[k] = np.vstack([z[k], z[k][ring].mean(0)])
    z["n"][middle] = [-1, 0, 0]
    z["h"] = np.append(z["h"], z["h"][ring[0]])
    z["f"] = np.vstack([f, [(b, a, middle) for a, b in rim]])
    return len(rim)


def animal(name, size, school):
    z = dict(np.load(f"{SRC}/lod/{name}_{size}.npz"))
    nose = close_nose(z)
    if nose:
        report.append(f"{name} {size}: closed the nose with {nose} triangles")
    z["n"], z["f"] = outward(z["v"], z["n"], z["f"])
    n = len(z["v"])
    c = np.zeros(n, [("p", "<i2", 4), ("n", "i1", 4), ("uv", "<u2", 2)] + ([] if school else [("t", "i1", 4)]))
    c["p"][:, :3] = whole(z["v"], POINT)
    c["n"][:, :3] = whole(directions(z["v"], z["n"], z["f"]), 127)
    c["uv"] = whole(z["uv"], 65535)
    if not school:
        c["p"][:, 3] = whole(z["w"][:, 0], POINT)
        c["n"][:, 3] = whole(z["w"][:, 1], 127)
        c["t"][:, :3] = whole(z["t"], 127)
        c["t"][:, 3] = whole(z["h"], 127)
    add(f"{name} {size}", c, fast_order(z["f"]))


def body(name, m, keep):
    v = np.frombuffer(base64.b64decode(m["v"]), "<f4").reshape(-1, 12)
    f = np.frombuffer(base64.b64decode(m["i"]), "<u2").reshape(-1, 3)
    p, n = v[:, :3], v[:, 3:6]
    if keep < 1:
        # Only outlines show in the dark room, so weld the seams first and then leave out small triangles
        _, first, same = np.unique(np.round(p, 5), axis=0, return_index=True, return_inverse=True)
        welded = same.ravel()[f]
        welded = welded[(welded[:, 0] != welded[:, 1]) & (welded[:, 1] != welded[:, 2]) & (welded[:, 0] != welded[:, 2])]
        q, f = fast_simplification.simplify(p[first].astype("f4"), welded.astype("i4"), 1 - keep)
        flat = np.cross(q[f[:, 1]] - q[f[:, 0]], q[f[:, 2]] - q[f[:, 0]])
        new = np.zeros_like(q)
        for k in range(3):
            np.add.at(new, f[:, k], flat)
        near = cKDTree(p).query(q)[1]
        # Faces of the shape may be wound either way; the light follows the shape it came from
        new *= np.sign(np.sum(new * n[near], 1))[:, None]
        n = new / (np.linalg.norm(new, axis=1)[:, None] + 1e-9)
        p, v = q, v[near]
    c = np.zeros(len(p), [("p", "<i2", 4), ("n", "i1", 4), ("b", "u1", 4)])
    c["p"][:, :3] = whole(p, POINT)
    c["n"][:, :3] = whole(n, 127)
    # Two bones for every corner are plenty: how much the first one pulls is kept, the second gets the rest
    order = np.argsort(-v[:, 9:12], axis=1, kind="stable")
    bone, pull = np.take_along_axis(v[:, 6:9], order, 1), np.take_along_axis(v[:, 9:12], order, 1)
    c["b"][:, 0], c["b"][:, 1] = bone[:, 0], np.where(pull[:, 1] > 0, bone[:, 1], bone[:, 0])
    c["b"][:, 2] = np.round(255 * pull[:, 0] / (pull[:, 0] + pull[:, 1] + 1e-9))
    add(name, c, fast_order(f))


for kind in SINGLES:
    animal(kind, "hi", False)
    animal(kind, "mid", False)
for kind in SCHOOLS:
    for size in ("hi", "lo", "tiny"):
        animal(kind, size, True)
people = json.load(open(f"{SRC}/people2.json"))
frames = b""
for who in PEOPLE:
    m = people["people"][who]
    frames += struct.pack("<52f", m["h"], *np.array(m["j"], float).ravel())
    body(who, m, 1)
with open(f"{OUT}/people.bin", "wb") as f:
    f.write(frames)


def moves():
    """Half as many moments and half as many bytes per number are plenty: people here move slowly"""
    data = np.fromfile(f"{SRC}/moves2.bin", "<f4")
    out, at, kept = b"", 1, 0
    for _ in range(int(data[0])):
        kind, count, speed = int(data[at]), int(data[at + 1]), float(data[at + 2])
        a = data[at + 3 : at + 3 + count * 71].reshape(count, 71)
        at += 3 + count * 71
        if kind > 3:
            continue
        loops = kind == 1
        n = round(count / 2)
        # A walk goes on from its last moment to its first one
        where = np.arange(n) * count / n if loops else np.linspace(0, count - 1, n)
        i = where.astype(int)
        j = (i + 1) % count if loops else np.minimum(i + 1, count - 1)
        w = (where - i)[:, None]
        q0, q1 = a[i, :68].reshape(n, 17, 4), a[j, :68].reshape(n, 17, 4)
        q1 = q1 * np.where((q0 * q1).sum(-1, keepdims=True) < 0, -1, 1)
        q = q0 * (1 - w[..., None]) + q1 * w[..., None]
        q /= np.linalg.norm(q, axis=-1, keepdims=True)
        hips = a[i, 68:] * (1 - w) + a[j, 68:] * w
        assert np.abs(hips).max() < 4
        rows = np.hstack([q.reshape(n, 68) * 32767, hips * 8192]).round().astype("<i2")
        out += struct.pack("<iiff", kind, n, count / 30, speed) + rows.tobytes()
        kept += 1
    with open(f"{OUT}/moves.bin", "wb") as f:
        f.write(struct.pack("<i", kept) + out)
    report.append(f"moves: {kept} recordings, {len(out) // 1024} KB")


moves()
for prop, keep in PROPS.items():
    body(prop, people["props"][prop], keep)


def picture(name):
    return Image.open(f"{SRC}/img/{name}")


# The slices. Only the squares of a slice with something in them are drawn
def slice_(name):
    img = picture(name + ".webp").convert("RGBA")
    a = np.asarray(img).astype(np.float32)
    h = round(img.height * SLICE_WIDTH / img.width)
    if name == "sand":
        # Its see-through value is how much of the sunlight lands on the sand
        Image.fromarray(a[..., :3].astype(np.uint8)).resize((SLICE_WIDTH, h), Image.LANCZOS).save(f"{OUT}/sand.webp", quality=88, method=6)
        Image.fromarray(a[..., 3].astype(np.uint8)).resize((512, 64), Image.BOX).convert("RGB").save(f"{OUT}/sand_light.webp", quality=85, method=6)
        return [(0, 0, 1, 1)]
    # The colours were already multiplied by how solid they are; saved pictures want them plain
    small = np.stack([np.asarray(Image.fromarray(a[..., i]).resize((SLICE_WIDTH, h), Image.BOX)) for i in range(4)], -1)
    solid = small[..., 3:]
    plain = np.where(solid > 0, small[..., :3] * 255 / np.maximum(solid, 1), 0)
    Image.fromarray(np.dstack([np.clip(plain, 0, 255), solid]).round().astype(np.uint8), "RGBA").save(
        f"{OUT}/{name}.webp", quality=88, alpha_quality=90, method=6
    )
    across, down = 32, 6
    parts = []
    for j in range(down):
        run = None
        for i in range(across + 1):
            y0, y1 = int(h * j / down), int(np.ceil(h * (j + 1) / down))
            x0, x1 = int(SLICE_WIDTH * i / across), int(np.ceil(SLICE_WIDTH * (i + 1) / across))
            # A little room around, because soft corals sway
            full = i < across and solid[max(0, y0 - 6) : y1 + 6, max(0, x0 - 8) : x1 + 8].max() > 2
            if full and run is None:
                run = i
            if not full and run is not None:
                parts.append((run / across, j / down, i / across, (j + 1) / down))
                run = None
    report.append(f"{name}: {sum((q[2] - q[0]) * across for q in parts):.0f} of {across * down} squares in {len(parts)} strips")
    return parts


art = json.load(open(f"{SRC}/boxes.json"))
for name in SLICES:
    x0, y0, x1, y1 = art["low"] if name == "sand" else art["boxes"][name]
    c, f = [], []
    for u0, v0, u1, v1 in slice_(name):
        # Cut into short pieces so the shader can work out more per corner
        n = max(1, round((u1 - u0) * 16))
        for i in range(n):
            a, b = u0 + (u1 - u0) * i / n, u0 + (u1 - u0) * (i + 1) / n
            o = len(c)
            for u, v in ((a, v0), (b, v0), (a, v1), (b, v1)):
                c.append((x0 + (x1 - x0) * u, y0 + (y1 - y0) * v, u, v))
            f += [(o, o + 2, o + 1), (o + 1, o + 2, o + 3)]
    add(name, np.array(c, "<f4"), np.array(f))

with open(f"{OUT}/meshes.bin", "wb") as f:
    for s in shapes:
        f.write(s)


def skin(name, width):
    img = picture(name + ".webp").convert("RGB")
    w, h = width, width * img.height // img.width
    data = struct.pack("<ii", w, h)
    while True:
        small = img.resize((w, h), Image.BOX if img.width % w == 0 else Image.LANCZOS)
        # Blocks are 4 by 4, so the smallest copies are filled up to that
        full = np.asarray(small)
        full = np.pad(full, ((0, max(0, 4 - h)), (0, max(0, 4 - w)), (0, 0)), "edge")
        rgba = np.dstack([full, np.full(full.shape[:2], 255, np.uint8)])
        data += etcpak.compress_etc1_rgb(rgba.tobytes(), full.shape[1], full.shape[0])
        if w == 1 and h == 1:
            break
        w, h = max(1, w // 2), max(1, h // 2)
    with open(f"{OUT}/{name}.etc1", "wb") as f:
        f.write(data)


for kind, width in SINGLES.items():
    skin(kind, width)
    n = picture(kind + "_n.webp").convert("RGB")
    size = min(width // 2, 512) if kind != "remora" else 128
    n.resize((size, size * n.height // n.width), Image.BOX).save(f"{OUT}/{kind}_shape.webp", quality=88, method=6)
for kind, width in SCHOOLS.items():
    skin(kind, width)
picture("caustic.png").convert("RGB").save(f"{OUT}/light.webp", lossless=True, method=6)

print("\n".join(report))
print(sum(os.path.getsize(os.path.join(OUT, f)) for f in os.listdir(OUT)) // 1024, "KB")
