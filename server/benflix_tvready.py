"""TV-ready files (Batch list 1, Ben 2026-12-04 "yes" to A3 and A4). Two night jobs in one place:

  sound    A movie or episode whose only sound is DTS or Dolby TrueHD makes most TVs and streaming sticks ask
           Tower to convert the sound while you watch (or play it silent). Overnight Tower adds one Dolby
           Digital (AC3) copy of the main sound track to the file, as the first track, so every TV plays it
           as it is. The original track stays in the file for anyone with a sound bar or receiver.
           Nothing else in the file changes. Files still being shared by the download app (a second copy
           "hardlinked" in the downloads folder) wait until that copy is cleaned up, so seeding never breaks.
  subs     English subtitles that are pictures (PGS from a Blu-ray, VobSub from a DVD) can't be moved, resized or
           shown without converting the whole video, and the DVD ones look blocky on a big screen. Overnight
           Tower reads the pictures (tesseract) and writes the words next to the video as "<name>.en.srt"
           (or ".en.forced.srt"), a new English choice in Subtitles. The picture subtitles stay too.

Both only run between 1 and 6 AM Tower time, a few files a night, and stop as soon as someone starts watching.
Ben 2026-12-23 (blocky Family Guy subtitles): the episode someone is watching with picture subtitles doesn't wait
for the night. Its words are made right away, then the next episodes' (_watch_loop, one file at a time, lowest
priority). The browser player asks GET /api/subwords/<id> and switches to the words once they're there.
Card: GET /api/admin/card/tvready (benflix_keeper.add_card), with Do a few now and Turn off.
"""

import json
import os
import re
import shutil
import struct
import subprocess
import tempfile
import threading
import time
import urllib.parse

try:  # Batch list 4 (M1): small problems are noted (log + Server > Health) instead of vanishing
    import benflix_quiet as _quiet
except ImportError:  # the setup command hasn't copied it to Tower yet

    class _quiet:  # noqa: N801
        noted = staticmethod(lambda where, err=None: None)

STATE_DIRS = ("/skips/tvready", "/saves/.benflix/tvready", "/tmp/benflix-tvready")
TV_HARD = {"dts", "dca", "truehd", "mlp"}  # sound most TVs and sticks can't play themselves
DVD_SUBS = {"dvdsub", "dvd_subtitle", "vobsub"}
PICTURE_SUBS = {"pgssub", "pgs", "hdmv_pgs_subtitle"} | DVD_SUBS
NOW_BYTES = 6 * 1024**3  # bigger files (whole Blu-rays) wait for the night: reading them could make the video stutter
NEXT_EPISODES = 3  # words are also made for this many episodes after the one being watched
NIGHT_FROM, NIGHT_TO = 1, 6
SOUND_PER_NIGHT = 6
SUBS_PER_NIGHT = 10
NIGHT_BUDGET = 3 * 3600  # seconds of work a night at most
SPARE_BYTES = 5 * 1024**3  # leave this much free on the drive after making the new copy
MAX_TRIES = 2

_lock = threading.Lock()
_dir = None
_jf = None  # helper's jellyfin_call(method, path, token=None, body=None) -> (status, bytes, type)
_admin = None  # () -> (token, user id)
_running = threading.Lock()
_reading = threading.Lock()  # one file's pictures are read at a time
_now = {}  # item id -> True while its words are being made
_log_lines = []
_state = {"off": False, "sound": {}, "subs": {}, "failed": {}, "todo": {"sound": 0, "subs": 0, "seeding": 0}, "last_night": 0, "note": ""}
_tess_tried = False


def log(text):
    print(f"TV-ready: {text}", flush=True)
    with _lock:
        _log_lines.append(time.strftime("%H:%M:%S ") + text)
        del _log_lines[:-40]


def _pick_dir():
    for d in STATE_DIRS:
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


def _save():
    if not _dir:
        return
    with _lock:
        data = json.dumps(_state)
    tmp = os.path.join(_dir, "state.json.tmp")
    try:
        with open(tmp, "w") as f:
            f.write(data)
        os.replace(tmp, os.path.join(_dir, "state.json"))
    except OSError as e:
        log(f"couldn't save notes ({e})")


def _load():
    if not _dir:
        return
    try:
        with open(os.path.join(_dir, "state.json")) as f:
            saved = json.load(f)
        with _lock:
            _state.update({k: v for k, v in saved.items() if k in _state})
    except (OSError, ValueError) as _qe:
        _quiet.noted("tvready:_load", _qe)


def _get(path):
    token, _ = _admin() if _admin else (None, None)
    if not token or not _jf:
        return None
    status, raw, _ = _jf("GET", path, token=token)
    if status != 200:
        return None
    try:
        return json.loads(raw or b"null")
    except ValueError:
        return None


def _post(path):
    token, _ = _admin() if _admin else (None, None)
    if token and _jf:
        try:
            _jf("POST", path, token=token, body=b"")
        except Exception as _qe:  # noqa: BLE001
            _quiet.noted("tvready:_post", _qe)


GAME_ON = None  # benflix_gamestream.playing, set by the helper


def _watching():
    if GAME_ON is not None and GAME_ON():
        return True  # a streamed game needs the same room as a movie
    return any(isinstance(s, dict) and s.get("NowPlayingItem") for s in (_get("/Sessions?activeWithinSeconds=600") or []))


def _run(cmd, timeout):
    try:
        p = subprocess.run(cmd, capture_output=True, timeout=timeout)
        return p.returncode, p.stdout.decode("utf-8", "replace"), p.stderr.decode("utf-8", "replace")
    except subprocess.TimeoutExpired:
        return -1, "", "took too long"
    except OSError as e:
        return -1, "", str(e)


def _nice_name(it):
    if it.get("Type") == "Episode":
        s, e = it.get("ParentIndexNumber"), it.get("IndexNumber")
        code = f" S{s}E{e}" if s is not None and e is not None else ""
        return f"{it.get('SeriesName') or 'A show'}{code}"
    year = it.get("ProductionYear")
    return f"{it.get('Name') or 'A movie'}{f' ({year})' if year else ''}"


LANGS = {"eng": "English", "en": "English", "jpn": "Japanese", "ja": "Japanese", "spa": "Spanish", "fre": "French", "fra": "French",
         "ger": "German", "deu": "German", "ita": "Italian", "kor": "Korean", "chi": "Chinese", "zho": "Chinese", "rus": "Russian", "por": "Portuguese"}


def _streams(it):
    return it.get("MediaStreams") or ((it.get("MediaSources") or [{}])[0].get("MediaStreams")) or []


# ---------------------------------------------------------------- which files need what


def needs_sound(it):
    """The main audio track to copy (index among audio tracks, stream), or None when the file is fine"""
    path = str(it.get("Path") or "")
    if not path.lower().endswith(".mkv"):
        return None  # only MKV files, so the file name and type never change under Radarr and Sonarr
    audio = [s for s in _streams(it) if s.get("Type") == "Audio" and not s.get("IsExternal")]
    if not audio or any(str(s.get("Codec") or "").lower() not in TV_HARD for s in audio):
        return None
    pick = next((i for i, s in enumerate(audio) if s.get("IsDefault")), 0)
    return pick, audio[pick]


def needs_subs(it):
    """English picture subtitle tracks that have no English word subtitles beside them (forced and full apart)"""
    subs = [s for s in _streams(it) if s.get("Type") == "Subtitle"]
    eng = lambda s: str(s.get("Language") or "").lower() in ("eng", "en")  # noqa: E731
    words = {bool(s.get("IsForced")) for s in subs if eng(s) and s.get("IsTextSubtitleStream")}
    out, seen = [], set()
    for s in subs:
        if s.get("IsExternal") or not eng(s) or str(s.get("Codec") or "").lower() not in PICTURE_SUBS:
            continue
        forced = bool(s.get("IsForced"))
        if forced in words or forced in seen:
            continue
        seen.add(forced)
        out.append(s)
    return out


def _library():
    _, user = _admin() if _admin else (None, None)
    start, page = 0, 300
    while True:
        q = urllib.parse.urlencode({
            "IncludeItemTypes": "Movie,Episode", "Recursive": "true", "Fields": "Path,MediaStreams", "IsVirtualItem": "false",
            "EnableImages": "false", "EnableUserData": "false", "StartIndex": str(start), "Limit": str(page), **({"userId": user} if user else {}),
        })
        r = _get("/Items?" + q)
        items = (r or {}).get("Items") or []
        yield from items
        start += len(items)
        if not items or start >= int((r or {}).get("TotalRecordCount") or 0):
            return


# ---------------------------------------------------------------- sound: add a Dolby Digital copy


def _tries(kind, item_id):
    with _lock:
        return int(((_state["failed"].get(f"{kind}:{item_id}")) or {}).get("tries") or 0)


def _failed(kind, it, why):
    key = f"{kind}:{it['Id']}"
    with _lock:
        old = _state["failed"].get(key) or {}
        _state["failed"][key] = {"n": _nice_name(it), "why": why, "tries": int(old.get("tries") or 0) + 1, "at": time.time()}
    log(f"{kind} {_nice_name(it)}: {why}")
    _save()


def _done(kind, it, what):
    with _lock:
        _state[kind][it["Id"]] = {"n": _nice_name(it), "at": time.time(), "w": what}
        _state["failed"].pop(f"{kind}:{it['Id']}", None)
        if len(_state[kind]) > 3000:
            for k in sorted(_state[kind], key=lambda k: _state[kind][k].get("at", 0))[:500]:
                _state[kind].pop(k, None)
    log(f"{kind} {_nice_name(it)}: {what}")
    _save()


def _seeding(path):
    try:
        return os.stat(path).st_nlink > 1
    except OSError:
        return False


def add_tv_sound(it):
    """Returns True when the file got its new track"""
    found = needs_sound(it)
    if not found:
        return False
    n, src = found
    path = it["Path"]
    if not os.path.isfile(path):
        _failed("sound", it, "Tower couldn't see the file")
        return False
    st = os.stat(path)
    folder = os.path.dirname(path)
    if shutil.disk_usage(folder).free < st.st_size + SPARE_BYTES:
        _failed("sound", it, "Not enough free space on that drive for the new copy")
        return False
    audio_count = len([s for s in _streams(it) if s.get("Type") == "Audio" and not s.get("IsExternal")])
    channels = min(int(src.get("Channels") or 2), 6)
    lang = str(src.get("Language") or "und").lower()
    title = f"{LANGS.get(lang, 'Main')} {'5.1' if channels >= 6 else '2.0' if channels == 2 else f'{channels}.0'} Dolby"
    tmp = os.path.join(folder, ".glowfin-tv-" + os.path.basename(path))
    cmd = ["nice", "-n", "15", "ffmpeg", "-nostdin", "-v", "error", "-y", "-i", path,
           "-map", "0:v?", "-map", f"0:a:{n}", "-map", "0:a", "-map", "0:s?", "-map", "0:t?",
           "-c", "copy", "-c:a:0", "ac3", "-b:a:0", "640k" if channels > 2 else "224k", "-ac:a:0", str(channels),
           "-metadata:s:a:0", f"language={lang}", "-metadata:s:a:0", f"title={title}", "-disposition:a:0", "default"]
    for i in range(1, audio_count + 1):
        cmd += [f"-disposition:a:{i}", "0"]
    cmd += ["-max_muxing_queue_size", "4096", "-f", "matroska", tmp]
    started = time.time()
    code, _, err = _run(cmd, 4 * 3600)
    try:
        if code != 0:
            raise RuntimeError("ffmpeg: " + (err.strip().splitlines() or ["stopped"])[-1][:160])
        if not _same_length(path, tmp, audio_count):
            raise RuntimeError("the new copy didn't check out, so the file was left as it was")
        if os.stat(path).st_mtime != st.st_mtime:
            raise RuntimeError("the file changed while Tower worked on it (a new copy arrived?)")
        try:
            os.chown(tmp, st.st_uid, st.st_gid)
            os.chmod(tmp, st.st_mode & 0o7777)
        except OSError as _qe:
            _quiet.noted("tvready:add_tv_sound", _qe)
        os.replace(tmp, path)
    except Exception as e:  # noqa: BLE001
        try:
            os.remove(tmp)
        except OSError as _qe:
            _quiet.noted("tvready:add_tv_sound", _qe)
        _failed("sound", it, str(e))
        return False
    _post(f"/Items/{it['Id']}/Refresh?metadataRefreshMode=Default&imageRefreshMode=None")
    _done("sound", it, f"added {title} next to {str(src.get('Codec') or '').upper()} in {int(time.time() - started)} s")
    return True


def _probe(path):
    code, out, _ = _run(["ffprobe", "-v", "error", "-show_entries", "format=duration:stream=codec_type", "-of", "json", path], 120)
    if code != 0:
        return None
    try:
        return json.loads(out)
    except ValueError:
        return None


def _same_length(old, new, audio_count):
    a, b = _probe(old), _probe(new)
    if not a or not b:
        return False
    try:
        da, db = float(a["format"]["duration"]), float(b["format"]["duration"])
    except (KeyError, ValueError, TypeError):
        return False
    count = lambda p, t: sum(1 for s in p.get("streams") or [] if s.get("codec_type") == t)  # noqa: E731
    return (abs(da - db) <= 2.0 and count(b, "audio") == audio_count + 1 and count(b, "video") == count(a, "video")
            and count(b, "subtitle") == count(a, "subtitle"))


# ---------------------------------------------------------------- subtitles: read the pictures


def tesseract_ok():
    """True when tesseract can read English. Installs it once if the helper's image doesn't have it yet."""
    global _tess_tried
    if shutil.which("tesseract"):
        return True
    if not _tess_tried and shutil.which("apk"):
        _tess_tried = True
        log("installing tesseract (reads picture subtitles), once")
        _run(["apk", "add", "--no-cache", "tesseract-ocr", "tesseract-ocr-data-eng"], 600)
    return bool(shutil.which("tesseract"))


def _segments(data):
    i, n = 0, len(data)
    while i + 13 <= n:
        if data[i:i + 2] != b"PG":
            i += 1
            continue
        pts = struct.unpack(">I", data[i + 2:i + 6])[0] / 90000.0
        kind = data[i + 10]
        size = struct.unpack(">H", data[i + 11:i + 13])[0]
        yield pts, kind, data[i + 13:i + 13 + size]
        i += 13 + size


def _rle(data, width, height):
    """PGS run-length pictures -> one byte (palette entry) per pixel"""
    out = bytearray()
    i, n, row = 0, len(data), 0
    line = bytearray()
    while i < n and row < height:
        b = data[i]
        i += 1
        if b:
            line.append(b)
            continue
        if i >= n:
            break
        b2 = data[i]
        i += 1
        if b2 == 0:
            out += line[:width].ljust(width, b"\0")
            line = bytearray()
            row += 1
            continue
        flag, count = b2 >> 6, b2 & 0x3F
        if flag in (1, 3):
            count = (count << 8) | data[i]
            i += 1
        color = 0
        if flag in (2, 3):
            color = data[i]
            i += 1
        line += bytes([color]) * count
    while row < height:
        out += line[:width].ljust(width, b"\0")
        line = bytearray()
        row += 1
    return bytes(out)


def read_pgs(data):
    """A .sup file -> [(start s, end s, width, height, gray pixels)]: dark words on white, ready for tesseract"""
    cues = []
    palettes, objects, pending = {}, {}, {}
    pcs = None
    for pts, kind, body in _segments(data):
        if kind == 0x16 and len(body) >= 11:  # presentation: what shows from now
            state, pal_id, count = body[7], body[9], body[10]
            if state & 0x80:  # a new start: forget earlier pictures
                objects.clear()
            placed, j = [], 11
            for _ in range(count):
                if j + 8 > len(body):
                    break
                oid, x, y = struct.unpack(">H", body[j:j + 2])[0], struct.unpack(">H", body[j + 4:j + 6])[0], struct.unpack(">H", body[j + 6:j + 8])[0]
                cropped = body[j + 3] & 0x80
                j += 16 if cropped else 8
                placed.append((oid, x, y))
            pcs = (pts, pal_id, placed)
        elif kind == 0x14 and len(body) >= 2:  # palette: Y, Cr, Cb, alpha
            pal = palettes.setdefault(body[0], {})
            for j in range(2, len(body) - 4, 5):
                pal[body[j]] = (body[j + 1], body[j + 4])
        elif kind == 0x15 and len(body) >= 4:  # a picture, maybe in parts
            oid, flags = struct.unpack(">H", body[0:2])[0], body[3]
            if flags & 0x80 and len(body) >= 11:
                w, h = struct.unpack(">HH", body[7:11])
                pending[oid] = [w, h, bytearray(body[11:])]
            elif oid in pending:
                pending[oid][2] += body[4:]
            if flags & 0x40 and oid in pending:
                w, h, raw = pending.pop(oid)
                objects[oid] = (w, h, raw)
        elif kind == 0x80 and pcs is not None:  # end of a display set
            when, pal_id, placed = pcs
            pcs = None
            if cues and cues[-1][1] is None:
                cues[-1][1] = when
            shown = [(objects[o], x, y) for o, x, y in placed if o in objects]
            if not shown:
                continue
            pal = palettes.get(pal_id) or {}
            table = bytearray(b"\xff" * 256)
            for idx, (lum, alpha) in pal.items():
                table[idx] = 0 if lum * alpha // 255 >= 150 else 255  # bright and solid = the letters
            left, top = min(x for _, x, _ in shown), min(y for _, _, y in shown)
            right = max(x + o[0] for o, x, _ in shown)
            bottom = max(y + o[1] for o, _, y in shown)
            pad = 12
            W, H = right - left + 2 * pad, bottom - top + 2 * pad
            if W <= 0 or H <= 0 or W * H > 4_000_000:
                continue
            canvas = bytearray(b"\xff" * (W * H))
            for (w, h, raw), x, y in shown:
                px = _rle(raw, w, h).translate(table)
                for r in range(h):
                    at = (y - top + pad + r) * W + (x - left + pad)
                    canvas[at:at + w] = px[r * w:(r + 1) * w]
            cues.append([when, None, W, H, bytes(canvas)])
    for c in cues:
        if c[1] is None or c[1] <= c[0]:
            c[1] = c[0] + 4.0
    return [tuple(c) for c in cues]


# ---- DVD pictures (VobSub)


def _hex_dump(text):
    """The bytes in ffprobe's -show_data listing ("00000000: 7061 6c65  pale")"""
    out = bytearray()
    for ln in text.splitlines():
        m = re.match(r"\s*[0-9a-f]{8}: ((?:[0-9a-f]{2,4} ?)+)", ln)
        if m:
            out += bytes.fromhex(m.group(1).replace(" ", ""))
    return bytes(out)


def dvd_palette(header):
    """The 16 colours of a DVD subtitle track as brightness (0 to 255), or None when the file doesn't say"""
    m = re.search(rb"palette:\s*((?:[0-9a-fA-F]{6}[,\s]*){16})", header or b"")
    if not m:
        return None
    colours = [int(c, 16) for c in re.findall(rb"[0-9a-fA-F]{6}", m.group(1))]
    return [((c >> 16) * 299 + (c >> 8 & 255) * 587 + (c & 255) * 114) // 1000 for c in colours]


def _dvd_rows(data, at, width, rows):
    """Every other line of a DVD picture: run lengths written in half bytes, 2 bits of colour each"""
    pos, end = at * 2, len(data) * 2
    out = []
    for _ in range(rows):
        line = bytearray()
        while len(line) < width:
            v = 0
            for size in (1, 2, 3, 4):  # a longer code starts with more zero bits
                if pos >= end:
                    return out + [bytes(line).ljust(width, b"\0")] + [bytes(width)] * (rows - len(out) - 1)
                v = v << 4 | (data[pos >> 1] >> (0 if pos & 1 else 4) & 15)
                pos += 1
                if v >= 1 << (2 * size):
                    break
            run = v >> 2 or width  # length 0 = the rest of the line
            line += bytes([v & 3]) * min(run, width - len(line))
        pos += pos & 1  # every line starts on a whole byte
        out.append(bytes(line))
    return out


def _dvd_picture(data):
    """One DVD subtitle packet -> (delay s, end s or None, forced, width, height, pixels 0-3, colours, see-through) or None"""
    if len(data) < 4:
        return None
    size, ctrl = struct.unpack(">HH", data[:4])
    if size > len(data) or ctrl >= size:
        return None
    colours, alpha, area, tops, start, stop, forced = [0, 1, 2, 3], [0, 15, 15, 15], None, None, None, None, False
    at = ctrl
    while at + 4 <= size:
        delay, following = struct.unpack(">HH", data[at:at + 4])
        when, i = delay * 1024 / 90000.0, at + 4
        while i < size:
            cmd = data[i]
            i += 1
            if cmd in (0x00, 0x01):
                forced, start = forced or cmd == 0x00, when if start is None else start
            elif cmd == 0x02:
                stop = when
            elif cmd in (0x03, 0x04) and i + 2 <= size:
                four = [data[i + 1] & 15, data[i + 1] >> 4, data[i] & 15, data[i] >> 4]
                if cmd == 0x03:
                    colours = four
                elif any(four) or area is None:  # a fade out ends fully see-through: keep the readable one
                    alpha = four
                i += 2
            elif cmd == 0x05 and i + 6 <= size:
                b = data[i:i + 6]
                area = (b[0] << 4 | b[1] >> 4, (b[1] & 15) << 8 | b[2], b[3] << 4 | b[4] >> 4, (b[4] & 15) << 8 | b[5])
                i += 6
            elif cmd == 0x06 and i + 4 <= size:
                tops = struct.unpack(">HH", data[i:i + 4])
                i += 4
            elif cmd == 0x07 and i + 2 <= size:
                i += struct.unpack(">H", data[i:i + 2])[0]
            else:  # 0xFF, the end of this list
                break
        if following <= at:
            break
        at = following
    if not area or not tops or start is None:
        return None
    w, h = area[1] - area[0] + 1, area[3] - area[2] + 1
    if w <= 0 or h <= 0 or w > 1920 or h > 1088:
        return None
    even, odd = _dvd_rows(data[:size], tops[0], w, (h + 1) // 2), _dvd_rows(data[:size], tops[1], w, h // 2)
    return start, stop, forced, w, h, b"".join((odd if y & 1 else even)[y >> 1] for y in range(h)), colours, alpha


def _letter_colours(w, h, px, colours, alpha, palette):
    """Which of the 4 colours are the letters: the bright ones, or without a palette the one that touches the outside least"""
    solid = [c for c in range(4) if alpha[c] >= 4 and c in px]
    if not solid:
        return []
    if palette:
        light = {c: palette[colours[c]] * alpha[c] // 15 for c in solid}
        top = max(light.values())
        if top >= 60 and (len(solid) == 1 or min(light.values()) < top * 0.6):
            return [c for c in solid if light[c] >= top * 0.6]
    if len(solid) == 1:
        return solid
    clear = [c for c in range(4) if c not in solid]
    share = {}
    for c in solid:
        near = sum(px.count(bytes([c, o])) + px.count(bytes([o, c])) for o in clear)
        share[c] = near / px.count(bytes([c]))
    return [min(solid, key=share.get)]


def read_dvd(packets, palette):
    """[(time s, bytes)] of a DVD subtitle track -> the same list read_pgs gives"""
    cues = []
    for when, data in packets:
        pic = _dvd_picture(data)
        if not pic:
            continue
        start, stop, _, w, h, px, colours, alpha = pic
        letters = _letter_colours(w, h, px, colours, alpha, palette)
        begin = when + start
        if cues and cues[-1][1] > begin:
            cues[-1][1] = begin
        if not letters:
            continue
        gray = px.translate(bytes(0 if c in letters else 255 for c in range(256)))
        rows = [y for y in range(h) if b"\0" in gray[y * w:(y + 1) * w]]
        if not rows:
            continue
        top, bottom = rows[0], rows[-1] + 1
        # Sizes in steps, so only a few different ones have to be enlarged
        pad = 10
        W, H = -(-(w + 2 * pad) // 80) * 80, -(-(bottom - top + 2 * pad) // 20) * 20
        blank = b"\xff" * W
        lines = [b"\xff" * pad + gray[y * w:(y + 1) * w] + b"\xff" * (W - w - pad) for y in range(top, bottom)]
        canvas = b"".join([blank] * pad + lines + [blank] * (H - pad - len(lines)))
        cues.append([begin, when + stop if stop is not None and stop > start else begin + 5.0, W, H, canvas])
    return [tuple(c) for c in cues if c[1] > c[0]]


def _dvd_track(path, index, work):
    """One DVD subtitle track out of the video, in one read of the file: its packets, their times and its colours"""
    raw, times = os.path.join(work, "subs.raw"), os.path.join(work, "subs.crc")
    pick = ["-map", f"0:{index}", "-c", "copy", "-copyts"]
    code, _, err = _run(["nice", "-n", "15", "ffmpeg", "-nostdin", "-v", "error", "-y", "-i", path, *pick, "-f", "data", raw, *pick, "-f", "framecrc", times], 1800)
    if code != 0 or not os.path.isfile(raw) or not os.path.isfile(times):
        raise RuntimeError("couldn't copy the subtitles out (" + (err.strip().splitlines() or ["?"])[-1][:120] + ")")
    with open(raw, "rb") as f:
        data = f.read()
    packets, at, tick = [], 0, 1 / 1000
    with open(times) as f:
        for ln in f:
            m = re.match(r"#tb 0: (\d+)/(\d+)", ln)
            if m:
                tick = int(m.group(1)) / int(m.group(2))
            if ln.startswith("#") or not ln.strip():
                continue
            part = [x.strip() for x in ln.split(",")]
            size = int(part[4])
            packets.append((int(part[2]) * tick, data[at:at + size]))
            at += size
    _, out, _ = _run(["ffprobe", "-v", "error", "-select_streams", str(index), "-show_entries", "stream=extradata", "-show_data", "-of", "default", path], 120)
    return packets, dvd_palette(_hex_dump(out))


def _clean(text):
    lines = []
    raw = text.replace("\f", "").splitlines()
    # Two people talking ("-I like kangaroos." / "-Oh, sure you do."): their dashes stay
    two = sum(1 for ln in raw if re.match(r"\s*[-\u2013\u2014]\s?\S", ln)) >= 2
    for ln in raw:
        ln = re.sub(r"\s+", " ", ln).strip()
        if two:
            ln = re.sub(r"^[-\u2013\u2014]\s?(?=\S)", "- ", ln)
        ln = re.sub(r"(?<![A-Za-z])\|", "I", ln).replace("|", "l")
        ln = re.sub(r"^[-_~.,'`]+(?=\w)", "", ln) if not ln.startswith("- ") else ln
        # The letter I read as i or l: "i said", "l'm", and "I'll" read as "il"
        ln = re.sub(r"(?<![\w.'])[il](?=(?:'(?:m|ll|d|ve)\b|[\s,?!]|$))", "I", ln)
        ln = re.sub(r"(?<![\w.'])il\b", "I'll", ln)
        if len(re.sub(r"[^A-Za-z0-9]", "", ln)) >= 1:
            lines.append(ln)
    return "\n".join(lines)


def _ocr(pictures, workdir, bigger=1):
    """Reads every picture in one tesseract run (a list file), one page each"""
    names = []
    for k, (w, h, px) in enumerate(pictures):
        name = os.path.join(workdir, f"{k:05d}.pgm")
        with open(name, "wb") as f:
            f.write(b"P5\n%d %d\n255\n" % (w, h) + px)
        names.append(name)
    if bigger > 1:
        names = _enlarge(pictures, names, workdir, bigger)
    listing = os.path.join(workdir, "list.txt")
    with open(listing, "w") as f:
        f.write("\n".join(names) + "\n")
    code, out, err = _run(["nice", "-n", "15", "env", "OMP_THREAD_LIMIT=1", "tesseract", listing, "stdout", "-l", "eng", "--psm", "6", "-c", "page_separator=\f"], 3 * 3600)
    if code != 0:
        raise RuntimeError("tesseract: " + (err.strip().splitlines() or ["stopped"])[-1][:160])
    pages = out.split("\f")
    if len(pages) >= len(names):
        return [_clean(p) for p in pages[: len(names)]]
    # Unusual tesseract: one picture at a time
    return [_clean(_run(["tesseract", n, "stdout", "-l", "eng", "--psm", "6"], 60)[1]) for n in names]


def _enlarge(pictures, names, workdir, times):
    """DVD letters are only about 20 dots tall, too small to read well: smooth, bigger copies of every picture"""
    sizes, out = {}, list(names)
    for k, (w, h, px) in enumerate(pictures):
        sizes.setdefault((w, h), []).append((k, px))
    for (w, h), group in sizes.items():
        raw = os.path.join(workdir, "group.raw")
        with open(raw, "wb") as f:
            for _, px in group:
                f.write(px)
        pattern = os.path.join(workdir, f"big-{w}x{h}-%05d.png")
        code, _, err = _run(["nice", "-n", "15", "ffmpeg", "-nostdin", "-v", "error", "-y", "-f", "rawvideo", "-pix_fmt", "gray", "-s", f"{w}x{h}", "-i", raw,
                             "-vf", f"scale={w * times}:{h * times}:flags=bicubic", "-start_number", "0", pattern], 1800)
        if code != 0:
            raise RuntimeError("couldn't enlarge the pictures (" + (err.strip().splitlines() or ["?"])[-1][:120] + ")")
        for n, (k, _) in enumerate(group):
            os.remove(names[k])
            out[k] = pattern % n
    return out


def _stamp(t):
    ms = int(round(t * 1000))
    return f"{ms // 3600000:02d}:{ms // 60000 % 60:02d}:{ms // 1000 % 60:02d},{ms % 1000:03d}"


def words_from_pictures(it, sub):
    """Writes <video>.en[.forced].srt from one picture subtitle track. True when it did."""
    with _reading:  # one file at a time, whoever asked
        return _words_from_pictures(it, sub)


def _word_file(it, sub):
    return os.path.splitext(it["Path"])[0] + (".en.forced.srt" if sub.get("IsForced") else ".en.srt")


def _words_from_pictures(it, sub):
    path = it["Path"]
    if not os.path.isfile(path):
        _failed("subs", it, "Tower couldn't see the file")
        return False
    forced = bool(sub.get("IsForced"))
    target = _word_file(it, sub)
    if os.path.exists(target):
        _done("subs", it, "already had a word copy beside it")
        return False
    work = tempfile.mkdtemp(prefix="ocr-", dir=_dir)
    try:
        dvd = str(sub.get("Codec") or "").lower() in DVD_SUBS
        if dvd:
            cues = read_dvd(*_dvd_track(path, sub.get("Index"), work))
        else:
            sup = os.path.join(work, "subs.sup")
            code, _, err = _run(["nice", "-n", "15", "ffmpeg", "-nostdin", "-v", "error", "-y", "-i", path, "-map", f"0:{sub.get('Index')}", "-c", "copy", "-f", "sup", sup], 1800)
            if code != 0 or not os.path.isfile(sup):
                raise RuntimeError("couldn't copy the subtitles out (" + (err.strip().splitlines() or ["?"])[-1][:120] + ")")
            with open(sup, "rb") as f:
                cues = read_pgs(f.read())
        if len(cues) < (3 if forced else 20):
            raise RuntimeError(f"only {len(cues)} subtitle pictures in that track")
        texts = _ocr([(w, h, px) for _, _, w, h, px in cues], work, 3 if dvd else 1)
        out, k = [], 0
        for (start, end, *_), text in zip(cues, texts):
            if text:
                k += 1
                out.append(f"{k}\n{_stamp(start)} --> {_stamp(end)}\n{text}\n")
        if k < len(cues) // 2:
            raise RuntimeError(f"could only read {k} of {len(cues)} lines, so no word copy was made")
        with open(target + ".tmp", "w", encoding="utf-8") as f:
            f.write("\n".join(out))
        os.replace(target + ".tmp", target)
        try:
            st = os.stat(path)
            os.chown(target, st.st_uid, st.st_gid)
            os.chmod(target, 0o666)
        except OSError as _qe:
            _quiet.noted("tvready:words_from_pictures", _qe)
    except Exception as e:  # noqa: BLE001
        _failed("subs", it, str(e))
        return False
    finally:
        shutil.rmtree(work, ignore_errors=True)
    _post(f"/Items/{it['Id']}/Refresh?metadataRefreshMode=Default&imageRefreshMode=None")
    _done("subs", it, f"{k} lines of English{' forced' if forced else ''} words made from pictures")
    return True


# ---------------------------------------------------------------- the episode someone is watching


def _allowed():
    with _lock:
        if _state["off"]:
            return False
    return not (GAME_ON is not None and GAME_ON()) and bool(shutil.which("ffmpeg"))


def _item(item_id):
    _, user = _admin() if _admin else (None, None)
    it = _get(f"/Items/{item_id}?" + urllib.parse.urlencode({"userId": user or "", "Fields": "Path,MediaStreams"}))
    return it if isinstance(it, dict) and it.get("Path") and it.get("Type") in ("Episode", "Movie") else None


def _wanting(it):
    """The picture tracks of this file whose words still have to be made (and may still be tried)"""
    try:
        if _tries("subs", it["Id"]) >= MAX_TRIES or os.path.getsize(it["Path"]) > NOW_BYTES:
            return []
    except OSError:
        return []
    return [s for s in needs_subs(it) if not os.path.exists(_word_file(it, s))]


def _make_now(it):
    """Words for one file, now. Nothing happens when it's already being done."""
    key = it["Id"]
    with _lock:
        if key in _now:
            return
        _now[key] = True
    try:
        for s in _wanting(it):
            if _allowed() and tesseract_ok():
                words_from_pictures(it, s)
    finally:
        with _lock:
            _now.pop(key, None)


def words_status(item_id):
    """GET /api/subwords/<id>, from the browser player showing picture subtitles. Starts the work when it's needed.
    working = being made (or Jellyfin hasn't noticed the new file yet), ready = pick them now, none = there won't be any"""
    it = _item(item_id)
    if not it:
        return {"state": "none"}
    left = needs_subs(it)
    if not left:
        words = any(s.get("Type") == "Subtitle" and s.get("IsTextSubtitleStream") and str(s.get("Language") or "").lower() in ("eng", "en") for s in _streams(it))
        return {"state": "ready" if words else "none"}
    with _lock:
        busy = it["Id"] in _now
    if busy or any(os.path.exists(_word_file(it, s)) for s in left):
        return {"state": "working"}
    if not _wanting(it) or not _allowed():
        return {"state": "none"}
    threading.Thread(target=_safe, args=(_make_now, it), name="tvready-words", daemon=True).start()
    return {"state": "working"}


def watch_check():
    """Someone is watching with subtitles on: words for this file first, then for the next few episodes"""
    if not _allowed():
        return
    for sess in _get("/Sessions?activeWithinSeconds=120") or []:
        playing = sess.get("NowPlayingItem") if isinstance(sess, dict) else None
        picked = ((sess.get("PlayState") or {}).get("SubtitleStreamIndex")) if playing else None
        if not playing or picked is None or picked < 0:
            continue
        it = _item(playing.get("Id"))
        if not it:
            continue
        _make_now(it)
        if it.get("Type") != "Episode" or not it.get("SeriesId"):
            continue
        _, user = _admin()
        q = urllib.parse.urlencode({"userId": user or "", "StartItemId": it["Id"], "Limit": NEXT_EPISODES + 1, "Fields": "Path,MediaStreams", "IsMissing": "false"})
        for ep in (_get(f"/Shows/{it['SeriesId']}/Episodes?{q}") or {}).get("Items") or []:
            if ep.get("Id") != it["Id"] and ep.get("Path") and _allowed():
                _make_now(ep)


def _watch_loop():
    time.sleep(60)
    while True:
        _safe(watch_check)
        time.sleep(45)


# ---------------------------------------------------------------- the night run


def night_run(forced=False):
    if not _running.acquire(blocking=False):
        return "Already working on it."
    try:
        with _lock:
            if _state["off"] and not forced:
                return "Turned off."
        if not shutil.which("ffmpeg"):
            with _lock:
                _state["note"] = "ffmpeg is missing. Run the setup command again."
            return _state["note"]
        if _watching():
            return "Someone is watching, so Tower waits."
        started = time.time()
        sound, subs, seeding = [], [], 0
        with _lock:
            done_s, done_t = set(_state["sound"]), set(_state["subs"])
        for it in _library():
            if not it.get("Id"):
                continue
            if it["Id"] not in done_s and _tries("sound", it["Id"]) < MAX_TRIES and needs_sound(it):
                if _seeding(it.get("Path") or ""):
                    seeding += 1
                else:
                    sound.append(it)
            if it["Id"] not in done_t and _tries("subs", it["Id"]) < MAX_TRIES:
                for s in needs_subs(it):
                    subs.append((it, s))
        with _lock:
            _state["todo"] = {"sound": len(sound), "subs": len(subs), "seeding": seeding}
            _state["last_night"] = time.time()
            _state["note"] = ""
        _save()
        log(f"to do: {len(sound)} sound, {len(subs)} subtitles ({seeding} still seeding)")
        made = 0
        for it in sound[:SOUND_PER_NIGHT]:
            if time.time() - started > NIGHT_BUDGET or (_watching() and not forced):
                break
            made += add_tv_sound(it)
        read = 0
        if subs and tesseract_ok():
            for it, s in subs[:SUBS_PER_NIGHT]:
                if time.time() - started > NIGHT_BUDGET or (_watching() and not forced):
                    break
                read += words_from_pictures(it, s)
        elif subs:
            with _lock:
                _state["note"] = "tesseract (reads picture subtitles) is missing. Run the setup command again."
        with _lock:
            _state["todo"]["sound"] = max(0, _state["todo"]["sound"] - made)
            _state["todo"]["subs"] = max(0, _state["todo"]["subs"] - read)
        _save()
        return f"Done: {made} sound tracks added, {read} subtitles made."
    finally:
        _running.release()


def _safe(fn, *args):
    try:
        return fn(*args)
    except Exception as e:  # noqa: BLE001
        log(f"{getattr(fn, '__name__', 'job')} failed ({e})")
        return None


def _night_loop():
    time.sleep(900)
    ran = None
    while True:
        now = time.localtime()
        if NIGHT_FROM <= now.tm_hour < NIGHT_TO and ran != now.tm_yday:
            answer = _safe(night_run)
            if answer and not answer.startswith("Someone is watching"):
                ran = now.tm_yday
        time.sleep(600)


# ---------------------------------------------------------------- card


def card():
    with _lock:
        off, note, todo = _state["off"], _state["note"], dict(_state["todo"])
        sound = sorted(_state["sound"].values(), key=lambda x: -x.get("at", 0))
        subs = sorted(_state["subs"].values(), key=lambda x: -x.get("at", 0))
        failed = sorted(_state["failed"].items(), key=lambda kv: -kv[1].get("at", 0))
        last = _state["last_night"]
    rows = []
    for x in sorted(sound[:6] + subs[:6], key=lambda x: -x.get("at", 0))[:8]:
        rows.append({"light": "ok", "t": x.get("n") or "A title", "s": f"{x.get('w')}. {time.strftime('%b %d', time.localtime(x.get('at', 0)))}.", "acts": []})
    for key, x in failed[:4]:
        give_up = int(x.get("tries") or 0) >= MAX_TRIES
        rows.append({"light": "bad" if give_up else "warn", "t": x.get("n") or "A title",
                     "s": f"{'Sound' if key.startswith('sound') else 'Subtitles'}: {x.get('why')}." + (" Tower stopped trying this one." if give_up else " Tower tries again tomorrow night."), "acts": []})
    waiting = todo.get("sound", 0) + todo.get("subs", 0)
    if off:
        level, head, why = "off", "Turned off", "Turn it on to let Tower fix files at night."
    elif note:
        level, head, why = "warn", "Waiting on the setup command", note
    elif not last:
        level, head, why = "off", "Starts tonight", "Between 1 and 6 AM, only while nobody is watching. Or press Do a few now."
    else:
        level = "ok"
        head = f"{len(sound)} sound tracks added, {len(subs)} subtitles made"
        why = (f"{todo.get('sound', 0)} files still need TV sound and {todo.get('subs', 0)} need word subtitles. A few each night." if waiting else "Every file is ready for every TV.")
        if todo.get("seeding"):
            why += f" {todo['seeding']} more wait until the download app is done sharing them."
    acts = [{"label": "Turn on" if off else "Turn off", "do": "on" if off else "off"}]
    if not off:
        acts.insert(0, {"label": "Do a few now", "do": "now"})
    return {"title": "TV sound and word subtitles", "intro": "At night Tower adds a sound track every TV can play to DTS and TrueHD-only files, and turns picture subtitles (from DVDs and Blu-rays) into word subtitles. The episode you're watching goes first. The originals stay.",
            "level": level, "headline": head, "reason": why, "acts": acts, "rows": rows}


def card_do(do):
    if do in ("on", "off"):
        with _lock:
            _state["off"] = do == "off"
        _save()
        return "Turned off. Nothing changes in your files." if do == "off" else "Turned on. Tower works on files tonight."
    if do == "now":
        if _running.locked():
            return "Already working on it."
        threading.Thread(target=_safe, args=(night_run, True), daemon=True).start()
        return "Working on a few files now. Each one takes a few minutes; this card fills in as they finish."
    return "Glowfin didn't understand that button."


def status():
    with _lock:
        return {"on": not _state["off"], "sound": len(_state["sound"]), "subs": len(_state["subs"]), "todo": dict(_state["todo"]), "log": list(_log_lines[-20:])}


def start(jellyfin_call, admin, keeper=None):
    global _dir, _jf, _admin
    _jf, _admin = jellyfin_call, admin
    _dir = _pick_dir()
    _load()
    threading.Thread(target=_night_loop, name="tvready-night", daemon=True).start()
    threading.Thread(target=_watch_loop, name="tvready-watch", daemon=True).start()
    if keeper is not None:
        keeper.add_card("tvready", card, card_do)
        keeper.job("tvready", "Add TV sound and make word subtitles", "Every night between 1 and 6 AM", run=lambda: night_run(True))
    log(f"ready (notes in {_dir}; tesseract {'found' if shutil.which('tesseract') else 'not installed yet'})")
