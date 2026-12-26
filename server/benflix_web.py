"""
Benflix in a web browser: the files for the web version and the bits of the helper only it needs.

- The web version lives in server/web/ in the MyStream repo (index.html, CSS, JavaScript, fonts, sounds).
  web/files.txt lists every file. The setup command copies them to /app/web, and the helper also
  fetches the newest copy from GitHub when it starts and then every hour, so web-only updates show up
  by themselves without running the setup command again. If GitHub can't be reached, the copy from
  the setup command is used.
- Quick Connect sign-in (type a code on a TV or phone that is already signed in).
- Video for the browser player: passes Jellyfin's video pieces through bit by bit, so long movies
  don't have to fit in memory.

Only uses the Python standard library.
"""

import hashlib
import json
import os
import shutil
import threading
import time
import urllib.error
import urllib.parse
import urllib.request

try:
    from benflix_sources import plain as _plain
except ImportError:  # the helper's files arrive one by one
    _plain = str

RAW = "https://raw.githubusercontent.com/TheBenPsych/MyStream/main/server/web"
SHIPPED = os.path.join(os.path.dirname(os.path.abspath(__file__)), "web")
CACHE = "/tmp/benflix-web"
CHECK_EVERY = 3600

TYPES = {
    ".html": "text/html; charset=utf-8",
    ".css": "text/css; charset=utf-8",
    ".js": "text/javascript; charset=utf-8",
    ".json": "application/json",
    ".webmanifest": "application/manifest+json",
    ".txt": "text/plain; charset=utf-8",
    ".svg": "image/svg+xml",
    ".png": "image/png",
    ".jpg": "image/jpeg",
    ".webp": "image/webp",
    ".ico": "image/x-icon",
    ".ttf": "font/ttf",
    ".woff2": "font/woff2",
    ".wav": "audio/wav",
    ".mp3": "audio/mpeg",
    ".wasm": "application/wasm",
}

_lock = threading.Lock()
_live = None  # folder the helper serves from right now (newest download, or None = the setup copy)
_status = {"source": "setup", "checked": None, "problem": None, "build": None}


_etags = {}  # file name -> GitHub's mark for the copy in _live, so the hourly check only downloads what changed


def _fetch_kept(name, folder):
    """A web file's newest content. When GitHub says it is still the same, the copy from last time is used (the Lobby's
    3D files are 15 MB together, no need to bring them in again every hour)."""
    old = os.path.join(folder, name) if folder else ""
    tag = _etags.get(name) if old and os.path.isfile(old) else None
    req = urllib.request.Request(RAW + "/" + name, headers={"User-Agent": "benflix-helper", "Cache-Control": "no-cache", **({"If-None-Match": tag} if tag else {})})
    try:
        with urllib.request.urlopen(req, timeout=60) as r:
            data = r.read()
            return data, r.headers.get("ETag")
    except urllib.error.HTTPError as e:
        if e.code != 304 or not tag:
            raise
        with open(old, "rb") as f:
            return f.read(), tag


def _fetch(url, timeout=30):
    req = urllib.request.Request(url, headers={"User-Agent": "benflix-helper", "Cache-Control": "no-cache"})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.read()


def _safe(name):
    name = name.strip()
    if not name or name.startswith("#") or name.startswith("/") or ".." in name.split("/"):
        return None
    return name


def update():
    """Fetches the newest web version from GitHub into a fresh folder, then switches to it."""
    global _live
    try:
        names = [n for n in (_safe(x) for x in _fetch(RAW + "/files.txt").decode().splitlines()) if n]
        if "index.html" not in names:
            raise ValueError("files.txt doesn't list index.html")
        folder = os.path.join(CACHE, str(int(time.time())))
        # A fingerprint of every file, so an open browser tab can tell when a newer version is here
        # (it then shows Update in the side menu; no pop-up)
        build = hashlib.sha1()
        tags = {}
        for n in names:
            data, tags[n] = _fetch_kept(n, _live)
            build.update(n.encode() + b"\0" + data)
            dest = os.path.join(folder, n)
            os.makedirs(os.path.dirname(dest), exist_ok=True)
            with open(dest, "wb") as f:
                f.write(data)
        with _lock:
            old, _live = _live, folder
            _etags.clear()
            _etags.update({k: v for k, v in tags.items() if v})
            _status.update(source="github", checked=int(time.time()), problem=None, build=build.hexdigest()[:12])
        if old and old != folder:
            shutil.rmtree(old, ignore_errors=True)
        return True
    except (urllib.error.URLError, OSError, ValueError) as e:
        with _lock:
            _status.update(checked=int(time.time()), problem=f"Couldn't get the newest web version from GitHub: {_plain(e)}. Tower tries again every hour.")
        return False


def _loop():
    while True:
        try:
            update()
        except Exception as e:  # noqa: BLE001 - a download cut off halfway once would have ended these checks for good
            with _lock:
                _status.update(checked=int(time.time()), problem=f"Couldn't get the newest web version from GitHub: {e!r}. Tower tries again every hour.")
        time.sleep(CHECK_EVERY)


def start():
    threading.Thread(target=_loop, daemon=True, name="benflix-web-update").start()


def status():
    with _lock:
        return dict(_status, ready=bool(_live) or os.path.isfile(os.path.join(SHIPPED, "index.html")))


def file_for(rel):
    """(full path, content type) of a web version file, or None. rel is like "index.html" or "js/app.js"."""
    rel = _safe(rel or "index.html")
    if not rel:
        return None
    with _lock:
        roots = [r for r in (_live, SHIPPED) if r]
    for root in roots:
        full = os.path.realpath(os.path.join(root, rel))
        if full.startswith(os.path.realpath(root) + os.sep) and os.path.isfile(full):
            return full, TYPES.get(os.path.splitext(full)[1].lower(), "application/octet-stream")
    return None


# ---------- Files with version stamps (Speed batch 1, Ben 2026-12-06, W2) ----------
# The pages (index.html and the Lobby's pages) and the style sheet are sent with a stamp after every file they use
# (js/core.js?v=1a2b3c...). The stamp is the file's fingerprint, so it changes exactly when the file does. A browser
# keeps a stamped file until a new stamp turns up and never asks Tower about it again; only the page itself is
# checked on each open. Each file is read, stamped and packed once per change, not on every ask.

import gzip as _gzip
import hashlib as _hashlib
import posixpath as _posixpath
import re as _re

_HTML_REF = _re.compile(r"""(?<=["'])((?:web/)?(?:js|css|vendor|fonts|icons|img|sounds)/[A-Za-z0-9_./-]+)(?=["'])""")
_CSS_REF = _re.compile(r"""url\((["']?)((?:\.\./)?(?:fonts|img|icons|sounds)/[A-Za-z0-9_./-]+)\1\)""")
_served = {}  # full path -> {"key": (mtime, size), "deps": [(full, mtime, size)], "body", "etag", "gz"}
_served_lock = threading.Lock()


def _key(full):
    st = os.stat(full)
    return st.st_mtime, st.st_size


def _fresh(hit):
    try:
        return all(_key(f) == (m, z) for f, m, z in hit["deps"])
    except OSError:
        return False


def served(rel):
    """(body, content type, etag) for a web file, with the stamps filled in for pages and style sheets, or None"""
    found = file_for(rel)
    if not found:
        return None
    full, ctype = found
    key = _key(full)
    with _served_lock:
        hit = _served.get(full)
    if hit and hit["key"] == key and _fresh(hit):
        return hit["body"], ctype, hit["etag"]
    with open(full, "rb") as f:
        body = f.read()
    rel = _safe(rel or "index.html") or "index.html"
    base = _posixpath.dirname(rel)
    deps = []

    def stamp(ref):
        r = ref[4:] if ref.startswith("web/") else _posixpath.normpath(_posixpath.join(base, ref))
        got = served(r)
        if not got:
            return ""
        dep = file_for(r)[0]
        deps.append((dep,) + _key(dep))
        with _served_lock:
            deps.extend(_served.get(dep, {}).get("deps", []))
        return "?v=" + got[2].strip('"')[:12]

    try:
        if full.endswith(".html"):
            text = _HTML_REF.sub(lambda m: m.group(1) + stamp(m.group(1)), body.decode("utf-8"))
            body = text.encode("utf-8")
        elif full.endswith(".css"):
            text = _CSS_REF.sub(lambda m: "url(" + m.group(1) + m.group(2) + stamp(m.group(2)) + m.group(1) + ")", body.decode("utf-8"))
            body = text.encode("utf-8")
    except (UnicodeDecodeError, RecursionError, OSError):
        pass
    etag = '"' + _hashlib.sha1(body).hexdigest()[:20] + '"'
    with _served_lock:
        if len(_served) > 600:
            _served.clear()
        _served[full] = {"key": key, "deps": deps, "body": body, "etag": etag, "gz": None}
    return body, ctype, etag


def packed(etag, body):
    """The gzip copy of a file, made once per version (Tower no longer packs the same file on every ask)"""
    with _served_lock:
        for v in _served.values():
            if v["etag"] == etag and v["gz"] is not None:
                return v["gz"]
    gz = _gzip.compress(body, 6)
    with _served_lock:
        for v in _served.values():
            if v["etag"] == etag:
                v["gz"] = gz
    return gz


# ---------- Quick Connect ----------


def quick_connect_start(jellyfin_call, device):
    status, data, _ = jellyfin_call("POST", "/QuickConnect/Initiate", device_id=device)
    if status == 401 or status == 403 or status == 400:
        raise ValueError("Quick Connect is turned off on the server. Turn it on in Jellyfin's Dashboard > General.")
    if status != 200:
        raise ValueError(f"Jellyfin answered with an error ({status}).")
    d = json.loads(data)
    return {"code": d.get("Code"), "secret": d.get("Secret")}


def quick_connect_check(jellyfin_call, device, secret):
    status, data, _ = jellyfin_call("GET", "/QuickConnect/Connect?secret=" + urllib.request.quote(secret), device_id=device)
    if status != 200:
        return {"ok": False, "gone": True}
    return {"ok": bool(json.loads(data).get("Authenticated"))}


def quick_connect_finish(jellyfin_call, device, secret):
    body = json.dumps({"Secret": secret}).encode()
    status, data, _ = jellyfin_call("POST", "/Users/AuthenticateWithQuickConnect", body=body, device_id=device)
    if status != 200:
        raise ValueError("That code expired. Try again.")
    return json.loads(data)


# ---------- Video for the browser player ----------

def signed_list(body, key):
    """A video list (.m3u8) with the sign-in added to every piece that has none. Jellyfin leaves it off the
    pieces of a live channel, so the browser was turned away for each one and the channel never started."""
    out = []
    for line in body.decode("utf-8", "replace").splitlines():
        if line and not line.startswith("#") and "://" not in line and "api_key=" not in line:
            line += ("&" if "?" in line else "?") + "api_key=" + urllib.parse.quote(key, safe="")
        out.append(line)
    return ("\n".join(out) + "\n").encode()


PASS_HEADERS = ("Content-Type", "Content-Length", "Content-Range", "Accept-Ranges", "Last-Modified", "ETag")


def stream(handler, url, auth, timeout=60, key=""):
    """Sends one Jellyfin video/audio/subtitle request on to the browser, a piece at a time.
    Keeps the browser's Range header so seeking in a direct-play file works."""
    headers = {"Authorization": auth}
    rng = handler.headers.get("Range")
    if rng:
        headers["Range"] = rng
    req = urllib.request.Request(url, headers=headers)
    try:
        r = urllib.request.urlopen(req, timeout=timeout)
    except urllib.error.HTTPError as e:
        r = e
    with r:
        if key and handler.command == "GET" and r.code == 200 and urllib.parse.urlsplit(url).path.lower().endswith(".m3u8"):
            body = signed_list(r.read(), key)
            handler.send_response(200)
            handler.send_header("Content-Type", r.headers.get("Content-Type") or "application/vnd.apple.mpegurl")
            handler.send_header("Content-Length", str(len(body)))
            handler.send_header("Cache-Control", "no-store")
            handler.end_headers()
            handler.wfile.write(body)
            return
        handler.send_response(r.status if hasattr(r, "status") else r.code)
        for h in PASS_HEADERS:
            v = r.headers.get(h)
            if v:
                handler.send_header(h, v)
        handler.send_header("Cache-Control", "no-store")
        handler.end_headers()
        if handler.command == "HEAD":
            return
        while True:
            chunk = r.read(256 * 1024)
            if not chunk:
                break
            handler.wfile.write(chunk)
