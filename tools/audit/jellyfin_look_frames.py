#!/usr/bin/env python3
"""
Turns the clips filmed by jellyfin_look.py into something that can be read: for every clip, each burst of
movement (one press of the remote) becomes one sheet of its frames in order, and a text file says when each
burst started and how long the screen kept moving. The big clips are replaced by small copies.

Usage: jellyfin_look_frames.py <results dir>
"""
import glob
import os
import shutil
import subprocess
import sys

from PIL import Image, ImageChops, ImageStat

OUT = sys.argv[1]
FPS = 30
STILL = 0.8  # average change per dot (0-255) below which two frames count as the same
TILE = (320, 180)

for clip in sorted(glob.glob(f"{OUT}/film-*.mp4")):
    name = os.path.basename(clip)[5:-4]
    tmp = f"/tmp/frames-{name}"
    shutil.rmtree(tmp, ignore_errors=True)
    os.makedirs(tmp)
    subprocess.run(["ffmpeg", "-loglevel", "error", "-i", clip, "-vf", f"fps={FPS},scale=640:360", f"{tmp}/%05d.png"], check=False)
    frames = sorted(glob.glob(f"{tmp}/*.png"))
    lines = [f"{name}: {len(frames)} frames at {FPS} a second"]
    change = [0.0]
    prev = None
    for p in frames:
        im = Image.open(p).convert("L").resize((160, 90))
        if prev is not None:
            change.append(ImageStat.Stat(ImageChops.difference(im, prev)).mean[0])
        prev = im
    bursts, start, quiet = [], None, 0
    for i, c in enumerate(change):
        if c > STILL:
            if start is None:
                start = i
            quiet = 0
        elif start is not None:
            quiet += 1
            if quiet >= 4:
                bursts.append((start, i - quiet))
                start = None
    if start is not None:
        bursts.append((start, len(change) - 1))
    for n, (a, b) in enumerate(bursts, 1):
        lines.append(f"  move {n}: starts {a * 1000 // FPS} ms, screen keeps changing for {(b - a + 1) * 1000 // FPS} ms, biggest change {max(change[a:b + 1]):.1f}")
        picks = frames[max(0, a - 2):a + 22]
        sheet = Image.new("RGB", (TILE[0] * 6, TILE[1] * 4), "black")
        for k, p in enumerate(picks):
            sheet.paste(Image.open(p).convert("RGB").resize(TILE), ((k % 6) * TILE[0], (k // 6) * TILE[1]))
        sheet.save(f"{OUT}/film-{name}-move{n:02d}.jpg", quality=70)
    with open(f"{OUT}/film-{name}.txt", "w") as f:
        f.write("\n".join(lines) + "\n")
    print("\n".join(lines))
    small = f"{OUT}/clip-{name}.mp4"
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", clip, "-vf", "scale=960:540", "-crf", "30", "-an", small], check=False)
    os.remove(clip)
    shutil.rmtree(tmp, ignore_errors=True)
