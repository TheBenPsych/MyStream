"""Report a problem, with a picture and the log (Batch list 2, I1; Ben 2026-12-05 "yes").

When someone presses Report a problem, the app (TV, phone or browser) also sends a picture of the screen as it was
and the last minute of the app's log. Tower keeps them with the report (the 40 newest), so Ben sees what they saw,
and the Fix list for Claude gets the log's warning and error lines (names, addresses and folders left out).

POST /api/report/picture?at=<report time, ms>   body: the JPEG (signed in, up to 1.5 MB)
POST /api/report/log                            {"at": <ms>, "log": "..."} (signed in, up to 60 KB)
GET  /api/report/picture/<at>.jpg               the picture (admin; the browser's <img> sends ?api_key=)
"""

import os
import re
import threading

try:  # Batch list 4 (M1): small problems are noted (log + Server > Health) instead of vanishing
    import benflix_quiet as _quiet
except ImportError:  # the setup command hasn't copied it to Tower yet

    class _quiet:  # noqa: N801
        noted = staticmethod(lambda where, err=None: None)

DIRS = ("/skips/reports", "/saves/.benflix/reports", "/tmp/benflix-reports")
KEEP = 100  # Report this page (R5, Ben 2026-12-18): the list keeps 100 reports
MAX_PICTURE = 1_500_000
MAX_LOG = 60_000

_lock = threading.Lock()
_dir = None


def log(text):
    print(f"Reports: {text}", flush=True)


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


def start():
    global _dir
    _dir = _pick_dir()
    log(f"ready (kept in {_dir})")


def _at(value):
    text = str(value or "")
    return text if re.fullmatch(r"\d{10,14}", text) else None


def _write(name, data):
    tmp = os.path.join(_dir, f".{name}.tmp")
    with open(tmp, "wb") as f:
        f.write(data)
    os.replace(tmp, os.path.join(_dir, name))
    _tidy()


def _tidy():
    """Keeps the newest reports' files only"""
    try:
        stamps = sorted({n.split(".")[0] for n in os.listdir(_dir) if re.fullmatch(r"\d+\.(?:jpg|log)", n)}, key=int)
    except OSError:
        return
    for old in stamps[:-KEEP]:
        for ext in ("jpg", "log"):
            try:
                os.remove(os.path.join(_dir, f"{old}.{ext}"))
            except OSError as _qe:
                _quiet.noted("reports:_tidy", _qe)


def has_picture(at):
    return bool(_dir) and os.path.exists(os.path.join(_dir, f"{int(at)}.jpg"))


def picture_bytes(at):
    """The report's picture, for the fix list file (Report this page, R5)"""
    if not _dir:
        return None
    try:
        with open(os.path.join(_dir, f"{int(at)}.jpg"), "rb") as f:
            return f.read()
    except (OSError, ValueError):
        return None


def log_lines(at, limit=8):
    """The warning and error lines of a report's log, for the Fix list"""
    if not _dir:
        return []
    try:
        with open(os.path.join(_dir, f"{int(at)}.log"), encoding="utf-8", errors="replace") as f:
            lines = f.read().splitlines()
    except (OSError, ValueError):
        return []
    picked = [x for x in lines if re.search(r"\s[WEF][/ ]|Exception|Error|error:|failed", x)]
    return picked[-limit:]


def route(method, path, query, handler, user_id, is_admin):
    """Returns (status, body, content type or None)"""
    if not _dir:
        return 503, {"error": "Tower has nowhere to keep report pictures."}, None
    if method == "POST" and path == "/api/report/picture":
        at = _at((query.get("at") or [""])[0])
        length = int(handler.headers.get("Content-Length") or 0)
        if not at or length <= 0:
            return 400, {"error": "Which report?"}, None
        if length > MAX_PICTURE:
            return 413, {"error": "That picture is too big."}, None
        data = handler.rfile.read(length)
        if not data.startswith(b"\xff\xd8"):
            return 400, {"error": "That isn't a picture."}, None
        with _lock:
            _write(f"{at}.jpg", data)
        return 200, {"ok": True}, None
    if method == "POST" and path == "/api/report/log":
        body = handler.read_json()
        at = _at(body.get("at"))
        if not at:
            return 400, {"error": "Which report?"}, None
        text = str(body.get("log") or "")[-MAX_LOG:]
        with _lock:
            _write(f"{at}.log", text.encode("utf-8", "replace"))
        return 200, {"ok": True}, None
    m = re.fullmatch(r"/api/report/picture/(\d{10,14})\.jpg", path)
    if method in ("GET", "HEAD") and m:
        if not is_admin:
            return 403, {"error": "Only Ben can see report pictures."}, None
        try:
            with open(os.path.join(_dir, f"{m.group(1)}.jpg"), "rb") as f:
                return 200, f.read(), "image/jpeg"
        except OSError:
            return 404, {"error": "No picture with that report."}, None
    return 404, {"error": "Not found"}, None
