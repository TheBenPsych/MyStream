"""Check this TV / phone / browser (Ben 2026-12-09: "an all in one tester for a TV to find any issues and then it creates a
report to give to you").

The app (TV, phone, tablet) and the browser run the checks themselves. Tower's part:

GET  /api/devicecheck/clips                      which test clips are ready (and starts making the missing ones)
GET  /api/devicecheck/clip/<name>[/<file>]        a test clip (Range supported; HLS clips are a folder of TS pieces)
GET  /api/devicecheck/speed?mb=<n>               n MB of filler, to time the line to Tower
GET  /api/devicecheck/ping                       a tiny answer, asked every second to spot Wi-Fi drops
GET  /api/devicecheck/wake                       reads a bit of a random big video, to time a sleeping drive waking up
GET  /api/devicecheck/movie                      a random 1080p movie for the long check's stall watch
GET  /api/devicecheck/moviefile/<key>            that movie's file (Range supported)
POST /api/devicecheck/report                     {device, kind, version, level, headline, text}: Tower adds the last
                                                 7 days of crashes, failed plays and slow starts for that device, keeps
                                                 it and answers with the whole report
GET  /api/devicecheck/reports                    the newest report from each device (Ben only)
POST /api/devicecheck/game                       {device, label, level, headline, detail}: this device's game check
                                                 (Games: Download or Stream, piece 2). The newest one per device is
                                                 kept and listed on the "gamechecks" card, Server > Health > Game checks

Clips are made once with ffmpeg, in the background at low priority, and kept until the recipe changes. Without
ffmpeg (or before they're made) the device falls back to asking itself what it can play, and the report says so.
The "devicechecks" Tower card lists the newest report per device on Server > Health, with Copy on phones and browsers.
"""

import json
import os
import random
import re
import shutil
import subprocess
import threading
import time
import urllib.parse

try:
    import benflix_quiet as _quiet
except ImportError:  # the setup command hasn't copied it to Tower yet

    class _quiet:  # noqa: N801
        noted = staticmethod(lambda where, err=None: None)

DIRS = ("/skips/devicecheck", "/saves/.benflix/devicecheck", "/tmp/benflix-devicecheck")
MEDIA = "/media"
RECIPE = "3"  # bump when a clip recipe changes, so Tower makes them again
KEEP_REPORTS = 60
KEEP_GAME = 40
MAX_TEXT = 40_000
CHUNK = os.urandom(1024 * 1024)

# name: (what it is, seconds, how to make it). Each recipe gets the output path last.
# A gentle moving noise keeps the encoders honest, so the clips are as hard to play as real video.
_SRC = "testsrc2=size={w}x{h}:rate={r},noise=alls=10:allf=t"
_AFMT = "sine=frequency=440:sample_rate=48000"
_HDR = (
    "hdr10=1:repeat-headers=1:colorprim=bt2020:transfer=smpte2084:colormatrix=bt2020nc:"
    "master-display=G(13250,34500)B(7500,3000)R(34000,16000)WP(15635,16450)L(10000000,1):max-cll=1000,400"
)
# The game check's clips are made like a streamed game's picture: 60 pictures a second, no picture waiting for a later
# one (no B-frames, nothing held back), so the time a device takes to unpack each one is the delay a player would feel
_GAME_264 = ["-an", "-c:v", "libx264", "-preset", "veryfast", "-tune", "zerolatency", "-x264-params", "sliced-threads=0:bframes=0:scenecut=0",
             "-g", "60", "-pix_fmt", "yuv420p", "-movflags", "+faststart"]
_GAME_265 = ["-an", "-c:v", "libx265", "-preset", "ultrafast", "-tune", "zerolatency", "-g", "60", "-pix_fmt", "yuv420p",
             "-tag:v", "hvc1", "-x265-params", "bframes=0:scenecut=0:log-level=error", "-movflags", "+faststart"]


def _rate(mbps):
    return ["-b:v", f"{mbps}M", "-maxrate", f"{mbps}M", "-bufsize", f"{max(1, mbps // 4)}M"]


CLIPS = {
    "h264": ("1080p H.264, stereo AAC", 30, 1920, 1080, "30",
             ["-c:v", "libx264", "-preset", "veryfast", "-profile:v", "high", "-level", "4.1", "-pix_fmt", "yuv420p",
              "-b:v", "10M", "-maxrate", "12M", "-bufsize", "20M", "-c:a", "aac", "-ac", "2", "-b:a", "192k",
              "-movflags", "+faststart"], "mp4"),
    "hevc10": ("1080p 10-bit HEVC, 5.1 AC3", 30, 1920, 1080, "24000/1001",
               ["-c:v", "libx265", "-preset", "ultrafast", "-pix_fmt", "yuv420p10le", "-profile:v", "main10",
                "-b:v", "8M", "-tag:v", "hvc1", "-x265-params", "log-level=error", "-c:a", "ac3", "-ac", "6",
                "-b:a", "448k", "-movflags", "+faststart"], "mp4"),
    "hdr10": ("4K HDR10 HEVC, 5.1 E-AC3", 30, 3840, 2160, "24000/1001",
              ["-c:v", "libx265", "-preset", "ultrafast", "-pix_fmt", "yuv420p10le", "-profile:v", "main10",
               "-b:v", "30M", "-tag:v", "hvc1", "-x265-params", _HDR + ":log-level=error",
               "-color_primaries", "bt2020", "-color_trc", "smpte2084", "-colorspace", "bt2020nc",
               "-c:a", "eac3", "-ac", "6", "-b:a", "640k", "-movflags", "+faststart"], "mp4"),
    "av1": ("1080p AV1", 30, 1920, 1080, "30", "AV1", "mp4"),
    "ass": ("720p with styled (ASS) anime subtitles", 15, 1280, 720, "24000/1001", "ASS", "mkv"),
    "hls_h264": ("Tower's converted copy, H.264 (HLS)", 360, 1920, 1080, "24000/1001",
                 ["-c:v", "libx264", "-preset", "veryfast", "-pix_fmt", "yuv420p", "-b:v", "8M", "-maxrate", "10M",
                  "-bufsize", "16M", "-g", "72", "-c:a", "aac", "-ac", "2", "-b:a", "192k"], "hls"),
    "hls_hevc": ("Tower's converted copy, HEVC (HLS)", 360, 1920, 1080, "24000/1001",
                 ["-c:v", "libx265", "-preset", "ultrafast", "-pix_fmt", "yuv420p", "-b:v", "6M", "-g", "72",
                  "-x265-params", "log-level=error", "-c:a", "aac", "-ac", "2", "-b:a", "192k"], "hls"),
    "game_h264_1080": ("A streamed game, 1080p H.264", 3, 1920, 1080, "60", _GAME_264 + _rate(20), "mp4"),
    "game_hevc_1080": ("A streamed game, 1080p HEVC", 3, 1920, 1080, "60", _GAME_265 + _rate(20), "mp4"),
    "game_h264_720": ("A streamed game, 720p H.264", 3, 1280, 720, "60", _GAME_264 + _rate(10), "mp4"),
    "game_hevc_720": ("A streamed game, 720p HEVC", 3, 1280, 720, "60", _GAME_265 + _rate(10), "mp4"),
}
# The small game clips come first, so they don't wait behind the 4K and 6-minute ones
ORDER = ("game_h264_1080", "game_hevc_1080", "game_h264_720", "game_hevc_720",
         "h264", "hevc10", "hdr10", "av1", "ass", "hls_h264", "hls_hevc")

_lock = threading.Lock()
_dir = None
_making = {"on": False, "now": "", "failed": {}}
_movies = {"at": 0.0, "list": []}
_served = {}  # key -> movie path (the stall watch's file)
_keeper = None


def log(text):
    print(f"Device check: {text}", flush=True)


def _pick_dir():
    for d in DIRS:
        try:
            os.makedirs(d, exist_ok=True)
            probe = os.path.join(d, ".probe")
            with open(probe, "w") as f:
                f.write("ok")
            os.remove(probe)
            return d
        except OSError:
            continue
    return None


def start(keeper=None):
    """Called once when the helper starts. Clips are made 10 minutes later, so a restart stays quick."""
    global _dir, _keeper
    _dir = _pick_dir()
    _keeper = keeper
    if keeper is not None and hasattr(keeper, "add_card"):
        keeper.add_card("devicechecks", card, _card_do)
        keeper.add_card("gamechecks", game_card, _card_do)
    log(f"ready (kept in {_dir})")
    threading.Timer(600, _make_missing).start()


# ---------------------------------------------------------------------------------------------- the test clips


def _clip_dir():
    return os.path.join(_dir, "clips-" + RECIPE) if _dir else None


def _clip_path(name):
    kind = CLIPS[name][6]
    base = _clip_dir()
    if kind == "hls":
        return os.path.join(base, name, "index.m3u8")
    return os.path.join(base, f"{name}.{kind}")


def _ready(name):
    p = _clip_path(name) if _dir else None
    return bool(p and os.path.isfile(p) and os.path.getsize(p) > 0)


def _encoders():
    try:
        out = subprocess.run(["ffmpeg", "-hide_banner", "-encoders"], capture_output=True, text=True, timeout=30).stdout
    except (OSError, subprocess.SubprocessError):
        return ""
    return out


def _ass_file(path, seconds):
    # Lines with their own place on screen (top left and top centre) like anime signs, plus a normal bottom line
    lines = [
        "[Script Info]", "ScriptType: v4.00+", "PlayResX: 1280", "PlayResY: 720", "",
        "[V4+ Styles]",
        "Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, "
        "Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, "
        "MarginR, MarginV, Encoding",
        "Style: Default,Arial,48,&H00FFFFFF,&H000000FF,&H00000000,&H64000000,0,0,0,0,100,100,0,0,1,3,1,2,40,40,40,1",
        "Style: Sign,Arial,40,&H0000FFFF,&H000000FF,&H00402000,&H00000000,1,0,0,0,100,100,0,0,1,2,0,7,40,40,40,1",
        "", "[Events]", "Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text",
    ]
    for s in range(0, seconds, 3):
        a = f"0:00:{s:02d}.00"
        b = f"0:00:{min(s + 3, seconds):02d}.00"
        lines.append(f"Dialogue: 0,{a},{b},Default,,0,0,0,,Glowfin subtitle check, line {s // 3 + 1}")
        lines.append(f"Dialogue: 1,{a},{b},Sign,,0,0,0,,{{\\pos(60,60)}}Sign at the top left")
    with open(path, "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")


def _make(name):
    what, seconds, w, h, rate, recipe, kind = CLIPS[name]
    base = _clip_dir()
    os.makedirs(base, exist_ok=True)
    extra_in = []
    if recipe == "AV1":
        enc = _encoders()
        if "libsvtav1" in enc:
            recipe = ["-c:v", "libsvtav1", "-preset", "10", "-b:v", "6M", "-pix_fmt", "yuv420p"]
        elif "libaom-av1" in enc:
            recipe = ["-c:v", "libaom-av1", "-cpu-used", "8", "-row-mt", "1", "-b:v", "6M", "-pix_fmt", "yuv420p"]
        else:
            raise RuntimeError("Tower's ffmpeg can't make AV1")
        recipe += ["-c:a", "aac", "-ac", "2", "-movflags", "+faststart"]
    elif recipe == "ASS":
        ass = os.path.join(base, "ass.ass")
        _ass_file(ass, seconds)
        extra_in = ["-i", ass]
        recipe = ["-map", "0:v", "-map", "1:a", "-map", "2:s", "-c:v", "libx264", "-preset", "veryfast",
                  "-pix_fmt", "yuv420p", "-b:v", "4M", "-c:a", "aac", "-ac", "2", "-c:s", "ass",
                  "-metadata:s:s:0", "language=eng", "-disposition:s:0", "default"]
    if kind == "hls":
        out_dir = os.path.join(base, name)
        tmp_dir = out_dir + ".part"
        shutil.rmtree(tmp_dir, ignore_errors=True)
        os.makedirs(tmp_dir)
        out = os.path.join(tmp_dir, "index.m3u8")
        tail = ["-f", "hls", "-hls_time", "6", "-hls_playlist_type", "vod",
                "-hls_segment_filename", os.path.join(tmp_dir, "seg%03d.ts"), out]
    else:
        final = _clip_path(name)
        out = final + ".part." + kind
        tail = [out]
    inputs = ["-f", "lavfi", "-i", _SRC.format(w=w, h=h, r=rate), "-f", "lavfi", "-i", _AFMT] + extra_in
    cmd = ["nice", "-n", "19", "ffmpeg", "-hide_banner", "-loglevel", "error", "-y"] + inputs + ["-t", str(seconds)] + recipe + tail
    run = subprocess.run(cmd, capture_output=True, text=True, timeout=3600)
    if run.returncode != 0:
        raise RuntimeError((run.stderr or "ffmpeg failed").strip().splitlines()[-1][:200])
    if kind == "hls":
        shutil.rmtree(out_dir, ignore_errors=True)
        os.rename(tmp_dir, out_dir)
    else:
        os.replace(out, final)


def _make_missing():
    with _lock:
        if _making["on"] or not _dir:
            return
        if not (shutil.which("ffmpeg")):
            _making["failed"]["all"] = "Tower has no ffmpeg"
            return
        _making["on"] = True
    try:
        # Old recipes' clips go, so they don't pile up
        for old in os.listdir(_dir):
            if old.startswith("clips-") and old != "clips-" + RECIPE:
                shutil.rmtree(os.path.join(_dir, old), ignore_errors=True)
        for name in ORDER:
            if _ready(name) or name in _making["failed"]:
                continue
            _making["now"] = name
            began = time.time()
            try:
                _make(name)
                log(f"made the {name} clip in {time.time() - began:.0f} s")
            except Exception as e:  # noqa: BLE001
                _making["failed"][name] = str(e)[:200]
                log(f"couldn't make the {name} clip: {e}")
                _quiet.noted("Device check clips", e)
    finally:
        _making["on"] = False
        _making["now"] = ""


def clips():
    ready = {}
    for name in ORDER:
        if _dir and _ready(name):
            what, seconds, w, h, rate, _, kind = CLIPS[name]
            path = f"api/devicecheck/clip/{name}" + ("/index.m3u8" if kind == "hls" else f".{kind}")
            ready[name] = {"what": what, "seconds": seconds, "width": w, "height": h, "path": path, "kind": kind}
    missing = [n for n in ORDER if n not in ready]
    if missing and not _making["on"]:
        threading.Thread(target=_make_missing, daemon=True).start()
    return {
        "ready": ready,
        "missing": missing,
        "making": _making["now"] or (bool(missing) and not all(n in _making["failed"] for n in missing)),
        "failed": dict(_making["failed"]),
        "ffmpeg": bool(shutil.which("ffmpeg")),
    }


def _clip_file(rest):
    """rest is like h264.mp4, ass.mkv, hls_h264/index.m3u8 or hls_h264/seg004.ts"""
    m = re.fullmatch(r"(\w+)\.(mp4|mkv)", rest)
    if m and m.group(1) in CLIPS and CLIPS[m.group(1)][6] == m.group(2):
        return _clip_path(m.group(1)), "video/mp4" if m.group(2) == "mp4" else "video/x-matroska"
    m = re.fullmatch(r"(hls_\w+)/(index\.m3u8|seg\d{3}\.ts)", rest)
    if m and m.group(1) in CLIPS:
        kind = "application/vnd.apple.mpegurl" if m.group(2).endswith("m3u8") else "video/mp2t"
        return os.path.join(_clip_dir(), m.group(1), m.group(2)), kind
    return None, None


# ------------------------------------------------------------------------------------------- the drives and movies


def _movie_folders():
    try:
        tops = [os.path.join(MEDIA, d) for d in os.listdir(MEDIA) if os.path.isdir(os.path.join(MEDIA, d))]
    except OSError:
        return []
    movies = [d for d in tops if "movie" in os.path.basename(d).lower() and "kid" not in os.path.basename(d).lower()]
    return movies or [d for d in tops if re.search(r"show|tv|anime", os.path.basename(d), re.I)]


def _some_videos(limit=40):
    """A handful of big video files from random movie folders (no full walk of the library)"""
    found = []
    for top in _movie_folders():
        try:
            subs = [os.path.join(top, d) for d in os.listdir(top)]
        except OSError:
            continue
        random.shuffle(subs)
        for sub in subs[:limit]:
            try:
                names = os.listdir(sub) if os.path.isdir(sub) else [os.path.basename(sub)]
                folder = sub if os.path.isdir(sub) else top
            except OSError:
                continue
            for n in names:
                if n.lower().endswith((".mkv", ".mp4")):
                    p = os.path.join(folder, n)
                    try:
                        size = os.path.getsize(p)
                    except OSError:
                        continue
                    if 1_000_000_000 < size < 30_000_000_000:
                        found.append((p, size))
        if found:
            break
    return found


def wake():
    # The stopwatch starts before Tower looks through the folders: that look is what spins a sleeping drive up, so
    # timing only the read afterwards said "already awake" about a drive that took 10 seconds
    began = time.time()
    vids = _some_videos(15)
    if not vids:
        return {"ok": False, "error": "Tower couldn't find a movie file to read."}
    path, size = random.choice(vids)
    at = random.randint(size // 4, max(size // 4, size - 2_000_000))
    try:
        with open(path, "rb") as f:
            f.seek(at)
            f.read(256 * 1024)
    except OSError as e:
        return {"ok": False, "error": f"Couldn't read it ({e.__class__.__name__})."}
    ms = int((time.time() - began) * 1000)
    return {"ok": True, "ms": ms, "asleep": ms > 2500, "folder": os.path.basename(os.path.dirname(path))[:60]}


def _probe(path):
    try:
        out = subprocess.run(
            ["ffprobe", "-v", "error", "-select_streams", "v:0", "-show_entries", "stream=codec_name,height",
             "-of", "json", path], capture_output=True, text=True, timeout=30).stdout
        s = (json.loads(out or "{}").get("streams") or [{}])[0]
        return s.get("codec_name"), int(s.get("height") or 0)
    except (OSError, ValueError, subprocess.SubprocessError):
        return None, 0


def movie():
    """A random 1080p H.264 or HEVC movie straight from the drive, for the 60-second stall watch"""
    with _lock:
        fresh = time.time() - _movies["at"] < 6 * 3600 and _movies["list"]
    if not fresh:
        picked = []
        for path, size in _some_videos(30)[:12]:
            codec, height = _probe(path)
            if codec in ("h264", "hevc") and 700 <= height <= 1100:
                picked.append({"path": path, "size": size, "codec": codec, "height": height})
            if len(picked) >= 4:
                break
        with _lock:
            _movies["list"] = picked
            _movies["at"] = time.time()
    with _lock:
        if not _movies["list"]:
            return {"ok": False, "error": "Tower couldn't find a 1080p movie to play."}
        m = random.choice(_movies["list"])
        key = "%016x" % random.getrandbits(64)
        _served[key] = m["path"]
        while len(_served) > 20:
            _served.pop(next(iter(_served)))
    name = re.sub(r"\.(mkv|mp4)$", "", os.path.basename(m["path"]), flags=re.I)
    kind = "mkv" if m["path"].lower().endswith(".mkv") else "mp4"
    return {"ok": True, "path": f"api/devicecheck/moviefile/{key}.{kind}", "name": name[:80], "codec": m["codec"],
            "height": m["height"], "size": m["size"]}


# --------------------------------------------------------------------------------------------------- reports


def _reports_file():
    return os.path.join(_dir, "reports.json") if _dir else None


def _read_reports():
    p = _reports_file()
    try:
        with open(p, encoding="utf-8") as f:
            return json.load(f)
    except (OSError, ValueError, TypeError):
        return []


def _write_reports(rows):
    p = _reports_file()
    tmp = p + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        json.dump(rows[-KEEP_REPORTS:], f)
    os.replace(tmp, p)


def _clean(v, n):
    return re.sub(r"[\x00-\x08\x0b-\x1f]", "", str(v or ""))[:n]


def _week_for(device):
    """Tower's own notes about this device over the last 7 days (crashes, failed plays, slow starts)"""
    if _keeper is None:
        return ""
    out = []
    try:
        probs = [x for x in _keeper.problems_list(7) if x.get("device") == device]
    except Exception:  # noqa: BLE001
        probs = []
    crashes = [x for x in probs if x.get("kind") == "crash"]
    fails = [x for x in probs if x.get("kind") in ("fail", "stuck")]
    out.append(f"- {len(crashes)} crash{'es' if len(crashes) != 1 else ''}, {len(fails)} play{'s' if len(fails) != 1 else ''} with trouble")
    for x in probs[:6]:
        when = time.strftime("%a %b %-d %-I:%M %p", time.localtime(x.get("at", 0)))
        what = f" {x['what']}" if x.get("what") else ""
        detail = (x.get("detail") or "").strip()
        if x.get("kind") == "crash":
            detail = "\n    ".join(detail.splitlines()[:8])
        out.append(f"- {when} {x.get('kind')}{what} (Glowfin {x.get('version') or '?'}): {detail}")
    try:
        now = time.time()
        speed = [x for x in _keeper._read("speed.json", []) if x.get("device") == device and now - x.get("at", 0) < 7 * 86400]
    except Exception:  # noqa: BLE001
        speed = []
    for kind, word in (("open", "Opening Glowfin"), ("play", "Play to picture"), ("wake", "Waking a drive")):
        ms = sorted(int(x.get("ms") or 0) for x in speed if x.get("kind") == kind)
        if ms:
            mid = ms[len(ms) // 2] / 1000
            slow = sum(1 for v in ms if v > 15000)
            out.append(f"- {word}: usually {mid:.1f} s over {len(ms)} times" + (f", {slow} over 15 s" if slow else ""))
    return "\n".join(out)


def save_report(body, who=""):
    if not _dir:
        return {"ok": False, "error": "Tower has nowhere to keep reports."}
    device = _clean(body.get("device") or "A screen", 60)
    text = _clean(body.get("text"), MAX_TEXT)
    if not text.strip():
        return {"ok": False, "error": "The report was empty."}
    week = _week_for(device)
    if week:
        text = text.rstrip() + "\n\nLAST 7 DAYS ON THIS DEVICE (from Tower)\n" + week + "\n"
    row = {
        "at": time.time(),
        "id": "%012x" % random.getrandbits(48),
        "device": device,
        "label": _clean(body.get("label") or device, 60),
        "kind": _clean(body.get("kind"), 12),
        "version": _clean(body.get("version"), 30),
        "level": body.get("level") if body.get("level") in ("ok", "warn", "bad") else "warn",
        "headline": _clean(body.get("headline"), 120),
        "who": str(who)[:30],
        "text": text,
    }
    with _lock:
        rows = _read_reports()
        rows.append(row)
        _write_reports(rows)
    return {"ok": True, "id": row["id"], "text": text}


def newest_per_device():
    newest = {}
    for r in _read_reports():
        newest[r.get("device")] = r
    return sorted(newest.values(), key=lambda r: -r.get("at", 0))


def card():
    rows = []
    for r in newest_per_device()[:12]:
        when = time.strftime("%a %b %-d, %-I:%M %p", time.localtime(r.get("at", 0)))
        rows.append({
            "light": r.get("level", "warn"),
            "t": f"{r.get('label') or r.get('device')}: {r.get('headline') or 'Checked'}",
            "s": f"{when} · Glowfin {r.get('version') or '?'}" + (f" · {r['who']}" if r.get("who") else ""),
            "acts": [],
            "copy": r.get("text", ""),
            "copy_label": "Copy report",
        })
    if not rows:
        return {
            "title": "Device checks",
            "intro": "Each TV, phone and browser can check itself: Server > Something's wrong > A video won't play > Check this device.",
            "level": "off",
            "headline": "No device checks yet",
            "reason": "Run Check this TV (or phone, or browser) from Server > Something's wrong > A video won't play. The report lands here to copy for Claude.",
            "rows": [],
        }
    bad = sum(1 for r in rows if r["light"] == "bad")
    warn = sum(1 for r in rows if r["light"] == "warn")
    return {
        "title": "Device checks",
        "intro": "The newest check from each TV, phone and browser. Copy one and paste it to Claude.",
        "level": "bad" if bad else "warn" if warn else "ok",
        "headline": f"{len(rows)} device{'s' if len(rows) != 1 else ''} checked" + (f", {bad} with a problem" if bad else ""),
        "reason": "Copy a report and paste it to Claude to get it looked at.",
        "rows": rows,
    }


# ------------------------------------------------------------------------------------------------ game checks


def _game_file():
    return os.path.join(_dir, "gamechecks.json") if _dir else None


def _read_game():
    try:
        with open(_game_file(), encoding="utf-8") as f:
            rows = json.load(f)
    except (OSError, ValueError, TypeError):
        return []
    return [r for r in rows if isinstance(r, dict)] if isinstance(rows, list) else []


def save_game(body, who=""):
    """One device's game check. The newest per device is kept, so this list never grows with every check"""
    if not isinstance(body, dict):
        return {"ok": False, "error": "That wasn't a game check."}
    device = _clean(body.get("device") or "A screen", 80)
    row = {
        "at": time.time(),
        "device": device,
        "label": _clean(body.get("label") or device, 60),
        "level": body.get("level") if body.get("level") in ("ok", "warn", "bad", "off") else "off",
        "headline": _clean(body.get("headline"), 60),
        "detail": _clean(body.get("detail"), 300),
        "who": str(who)[:30],
    }
    with _lock:
        rows = [r for r in _read_game() if r.get("device") != device] + [row]
        path = _game_file()
        with open(path + ".tmp", "w", encoding="utf-8") as f:
            json.dump(rows[-KEEP_GAME:], f)
        os.replace(path + ".tmp", path)
    return {"ok": True}


def game_card():
    rows = [
        {
            "light": r.get("level", "off"),
            "t": f"{r.get('label') or r.get('device')}: {r.get('headline') or 'Checked'}",
            "s": " · ".join(x for x in (
                r.get("detail"), time.strftime("%a %b %-d, %-I:%M %p", time.localtime(r.get("at", 0))), r.get("who")) if x),
            "acts": [],
        }
        for r in sorted(_read_game(), key=lambda r: -r.get("at", 0))[:20]
    ]
    intro = "How well each device could play a game streamed from Tower. Streaming itself isn't built yet."
    if not rows:
        return {
            "title": "Game checks",
            "intro": intro,
            "level": "off",
            "headline": "No game checks yet",
            "reason": "On a TV, phone or browser: Games > Consoles > Game check. The result lands here.",
            "rows": [],
        }
    good = sum(1 for r in rows if r["light"] == "ok")
    return {
        "title": "Game checks",
        "intro": intro,
        # A device that can't stream is a fact about that device, not something wrong with Tower
        "level": "ok" if good else "off",
        "headline": f"{good} of {len(rows)} device{'s' if len(rows) != 1 else ''} ready for full quality",
        "reason": "The delay leaves out Tower's own part, which the streaming test measures.",
        "rows": rows,
    }


def _card_do(do):
    return "Nothing to do here."


# ------------------------------------------------------------------------------------------------------ routes


def _stream_filler(handler, mb):
    size = mb * len(CHUNK)
    handler.send_response(200)
    handler.send_header("Content-Type", "application/octet-stream")
    handler.send_header("Content-Length", str(size))
    handler.send_header("Cache-Control", "no-store")
    handler.end_headers()
    try:
        for _ in range(mb):
            handler.wfile.write(CHUNK)
    except (BrokenPipeError, ConnectionResetError):
        pass  # the device stops reading once it has timed enough


def route(method, path, query, handler, user_id, is_admin, who=""):
    """Returns (status, body) or (status, body, content type); None when the answer was streamed already"""
    if not _dir:
        return 503, {"error": "Tower has nowhere to keep the device check's files."}
    if method == "GET" and path == "/api/devicecheck/ping":
        return 200, {"ok": True, "t": time.time()}
    if method == "GET" and path == "/api/devicecheck/clips":
        return 200, clips()
    if method in ("GET", "HEAD") and path.startswith("/api/devicecheck/clip/"):
        file, kind = _clip_file(path[len("/api/devicecheck/clip/"):])
        if not file or not os.path.isfile(file):
            return 404, {"error": "That test clip isn't made yet."}
        key = (query.get("api_key") or [""])[0]
        if file.endswith(".m3u8") and key and method == "GET":
            # The list's pieces (seg000.ts...) are asked for by the player itself, which can't add the sign-in: it
            # rides along on each piece's address, the same way it does on the list's own
            try:
                with open(file, encoding="utf-8") as f:
                    lines = f.read().splitlines()
            except OSError:
                return 404, {"error": "That test clip isn't made yet."}
            tail = "?api_key=" + urllib.parse.quote(key, safe="")
            text = "\n".join((ln + tail) if ln.strip() and not ln.startswith("#") else ln for ln in lines) + "\n"
            return 200, text.encode(), kind
        handler.send_range(file, kind, head=method == "HEAD")
        return None
    if method == "GET" and path == "/api/devicecheck/speed":
        try:
            mb = max(1, min(400, int((query.get("mb") or ["20"])[0])))
        except ValueError:
            mb = 20
        _stream_filler(handler, mb)
        return None
    if method == "GET" and path == "/api/devicecheck/wake":
        return 200, wake()
    if method == "GET" and path == "/api/devicecheck/movie":
        return 200, movie()
    m = re.fullmatch(r"/api/devicecheck/moviefile/([0-9a-f]{16})\.(mkv|mp4)", path)
    if method in ("GET", "HEAD") and m:
        with _lock:
            file = _served.get(m.group(1))
        if not file or not os.path.isfile(file):
            return 404, {"error": "That movie isn't offered any more."}
        handler.send_range(file, "video/x-matroska" if m.group(2) == "mkv" else "video/mp4", head=method == "HEAD")
        return None
    if method == "POST" and path == "/api/devicecheck/report":
        return 200, save_report(handler.read_json() or {}, who)
    if method == "POST" and path == "/api/devicecheck/game":
        return 200, save_game(handler.read_json() or {}, who)
    if method == "GET" and path == "/api/devicecheck/reports":
        if not is_admin:
            return 403, {"error": "Only Ben can see device checks."}
        return 200, {"reports": newest_per_device()}
    return 404, {"error": "Not found"}
