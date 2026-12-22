#!/usr/bin/env python3
"""
Packs the living reef (the fish tank screensaver) into app/src/main/assets/reef.

  python3 tools/reef/pack.py <reef-pictures folder> <art.json>

The pictures come from the Blender reef in the project's files (aquarium-screensaver/living-reef).
This makes them the right size for a TV and writes meshes.bin: every grid the tank draws, ready to
hand to the graphics chip. Parts of a layer that are empty, or that sit behind solid reef, are left
out, so a slow TV never paints them. meshes.bin is, for each mesh in order (see ReefPainter.kt):
vertex count, index count (ints), then 4 floats per vertex, then the indices (shorts, padded to an
even number). Everything little-endian.
"""
import json
import os
import struct
import sys

import numpy as np
from PIL import Image

SRC, ART = sys.argv[1], sys.argv[2]
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../app/src/main/assets/reef")
os.makedirs(OUT, exist_ok=True)

HALF_W = 11.4 / 2 / 14 * 1.06  # half the picture, as a slope, with a little spare at the edges
HALF_H = HALF_W * 9 / 16
# Order matters: ReefPainter reads the meshes in this order
KINDS = ["emperor", "regal", "yellow", "idol", "copper", "flame", "gramma", "clown", "chromis", "anthias"]
SMALL = {"chromis", "anthias"}  # swim far away: a quarter of the size is plenty

art = json.load(open(ART))
meta = art["meta"]


def picture(name):
    return Image.open(os.path.join(SRC, name))


def alpha(layer, y0):
    """The layer's solidity on the full picture (0..1): (most of day and night, least of day and night)"""
    both = []
    for tag in "dn":
        a = np.asarray(picture(f"{layer}_{tag}.webp").convert("RGBA"))[..., 3] / 255.0
        top = round(a.shape[0] / (1 - y0) * y0)
        both.append(np.vstack([np.zeros((top, a.shape[1])), a]))
    return np.maximum(*both), np.minimum(*both)


def cells(gx, gy, picture_alpha, pad, test):
    """Which cells of a grid pass a test on the picture under them, looked at with some room around"""
    h, w = picture_alpha.shape
    keep = np.zeros((gy - 1, gx - 1), bool)
    for j in range(gy - 1):
        for i in range(gx - 1):
            y0, y1 = int((j / (gy - 1) - pad) * h), int(np.ceil(((j + 1) / (gy - 1) + pad) * h))
            x0, x1 = int((i / (gx - 1) - pad) * w), int(np.ceil(((i + 1) / (gx - 1) + pad) * w))
            keep[j, i] = test(picture_alpha[max(y0, 0):y1, max(x0, 0):x1])
    return keep


def indices(keep, gx):
    out = []
    for j, i in zip(*np.nonzero(keep)):
        a = int(j) * gx + int(i)
        out += [a, a + gx, a + 1, a + 1, a + gx, a + gx + 1]
    return out


def layer(name):
    grid = np.array(meta[name + "_d"])
    gy, gx = grid.shape
    verts = []
    for j in range(gy):
        for i in range(gx):
            x, y = (i / (gx - 1) * 2 - 1) * HALF_W, (1 - j / (gy - 1) * 2) * HALF_H
            sway = 0.0
            for cx, base, half, tall, strength in meta["sway"].get(name, []):
                dx, dy = abs(x - cx) / half, (y - base) / tall
                if dx < 1.25 and 0 < dy < 1.35:
                    sway = max(sway, min(1, dy) * strength * min(1, max(0, (1.25 - dx) * 4)))
            verts.append((x, y, grid[j, i], sway))
    return verts, gx, gy


meshes = []
report = []


def add(name, verts, idx, total=None):
    meshes.append((verts, idx))
    if total:
        report.append(f"{name}: {len(idx) // 6} of {total} squares")


reef_most, reef_least = alpha("reef", meta["reef_y0"])
verts, gx, gy = layer("base")
# The open water is hidden where the reef in front is solid. 2.5% room, because the two slide apart
seen = cells(gx, gy, reef_least, 0.025, lambda a: a.min() < 0.995)
row_top = np.array([(1 - j / (gy - 1) * 2) * HALF_H for j in range(gy - 1)])[:, None]
surface = row_top > 0.092  # the underside of the water's surface shows above here
rays = (row_top > -0.17) & ~surface  # light rays reach down to here
total = (gx - 1) * (gy - 1)
add("water, surface", verts, indices(seen & surface, gx), total)
add("water, rays", verts, indices(seen & rays, gx), total)
add("water, plain", verts, indices(seen & ~surface & ~rays, gx), total)
for name in ("reef", "soft", "frontsoft"):
    most = reef_most if name == "reef" else alpha(name, meta[name + "_y0"])[0]
    verts, gx, gy = layer(name)
    add(name, verts, indices(cells(gx, gy, most, 0.003, lambda a: a.size and a.max() > 0.004), gx), (gx - 1) * (gy - 1))
for kind in KINDS:
    fish = art["fish"][kind]
    thick = np.array(fish["h"])
    gy, gx = thick.shape
    y0, y1 = fish["yr"]
    skin = np.asarray(picture(f"{kind}_c.webp").convert("RGBA"))[..., 3] / 255.0
    verts = []
    for j in range(gy):
        for i in range(gx):
            x, y, h = i / (gx - 1), y1 - j / (gy - 1) * (y1 - y0), thick[j, i]
            loose = min(1, max(0, (abs(y) - 0.06) * 6)) * min(1, x * 3) if h < 0.004 else 0
            verts.append((x, y, h, loose))
    add(kind, verts, indices(cells(gx, gy, skin, 0.004, lambda a: a.max() > 0.004), gx), (gx - 1) * (gy - 1))

with open(os.path.join(OUT, "meshes.bin"), "wb") as f:
    for verts, idx in meshes:
        f.write(struct.pack("<ii", len(verts), len(idx)))
        f.write(np.array(verts, "<f4").tobytes())
        f.write(np.array(idx + [0] * (len(idx) % 2), "<u2").tobytes())

for tag in "dn":
    for name in ("base", "reef", "soft", "frontsoft"):
        with open(os.path.join(SRC, f"{name}_{tag}.webp"), "rb") as a, open(os.path.join(OUT, f"{name}_{tag}.webp"), "wb") as b:
            b.write(a.read())
for name, new in (("base_m", "base_mask_d"), ("base_mn", "base_mask_n"), ("reef_m", "reef_mask_d"), ("reef_mn", "reef_mask_n")):
    # How much sun every spot gets (the picture's red)
    picture(name + ".png").convert("RGB").getchannel(0).convert("RGB").save(os.path.join(OUT, new + ".webp"), quality=85, method=6)
picture("caustic.png").convert("RGB").save(os.path.join(OUT, "caustic.webp"), lossless=True, method=6)


def shrink(img, by):
    """Smaller, without dark edges: colours are weighed by how solid they are"""
    size = (img.width // by, img.height // by)
    if img.mode != "RGBA":
        return img.resize(size, Image.LANCZOS)
    return img.convert("RGBa").resize(size, Image.BOX).convert("RGBA")


for kind in KINDS:
    small = 2 if max(picture(f"{kind}_c.webp").size) > 512 or kind in SMALL else 1
    shrink(picture(f"{kind}_c.webp").convert("RGBA"), small).save(os.path.join(OUT, f"{kind}.webp"), quality=90, method=6)
    shrink(picture(f"{kind}_n.webp").convert("RGB"), small).save(os.path.join(OUT, f"{kind}_shape.webp"), quality=92, method=6)
    with open(os.path.join(SRC, f"{kind}_p.webp"), "rb") as a, open(os.path.join(OUT, f"{kind}_fin.webp"), "wb") as b:
        b.write(a.read())

print("\n".join(report))
print(sum(os.path.getsize(os.path.join(OUT, f)) for f in os.listdir(OUT)) // 1024, "KB")
