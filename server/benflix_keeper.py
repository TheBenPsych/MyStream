"""Glowfin's keeper (Ben's picks, 2026-11-21): four small Server page cards that all speak the same shape.

  jobs    One list of everything Tower's helper does by itself: when it last ran, if it worked, Run now.
  backup  A nightly safety copy of the small things that would be painful to lose (not the movies).
  away    A nightly check that the family can still reach Glowfin from outside the house.
  try     Test drive: new things only the test robot has checked, one at a time, with Works / Not right / Skip.
  fixlist Fix list for Claude: Not right + Report a problem, private bits taken out, sent as a GitHub issue.
  addons  Jellyfin's add-ons (plugins) in plain words, with Update (Ben's picks, 2026-11-22).
  convert The few converting settings that matter, checked against what Tower has inside.
  jellyfin Shortcuts to the Jellyfin pages that are set once and left alone (rows carry "link").

Every card answers GET /api/admin/card/<name> with
  {"title", "intro", "level": ok|warn|bad|off, "headline", "reason",
   "acts": [{"label", "do", "ask"?}], "rows": [{"light", "t", "s", "acts": [...]}]}
and takes POST /api/admin/card/<name>/do {"do": "<id>"} -> {"message"}. The browser, TV and phone each draw
that shape once, so a new card needs no new screen.
"""

import datetime
import json
import os
import re
import shutil
import socket
import sqlite3
import ssl
import tarfile
import threading
import time
import urllib.parse
import urllib.request

try:  # Batch list 4 (M1): small problems are noted (log + Server > Health) instead of vanishing
    import benflix_quiet as _quiet
except ImportError:  # the setup command hasn't copied it to Tower yet

    class _quiet:  # noqa: N801
        noted = staticmethod(lambda where, err=None: None)

STATE_DIRS = ("/saves/.benflix", "/skips/keeper", "/tmp/benflix-keeper")
APPDATA = "/appdata"  # Tower's appdata folder, read-only (the setup command mounts it)
BACKUPS = "/backups"  # where safety copies go (the setup command mounts it)
TRY_FILE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "web", "try-list.json")
KEEP_NIGHTS = 7
KEEP_SUNDAYS = 4
BIG = 300 * 1024 * 1024  # one file bigger than this is left out of the safety copy (databases are always kept)
CERT_WARN_DAYS = 14

_lock = threading.Lock()
_dir = None
_jobs = {}  # id -> {"title", "when", "run"}
_order = []
_running = set()
_addresses = None
_docker = None
_jellyfin = None  # the helper's jellyfin_call(method, path, token, body)
GAME_ON = None  # benflix_gamestream.playing, set by the helper: is someone streaming a game right now?
_admin = {"token": None}  # the admin's sign-in from their last Server page visit, used for Jellyfin's own settings


def log(text):
    print(f"Keeper: {text}", flush=True)


class CardError(Exception):
    def __init__(self, status, message):
        super().__init__(message)
        self.status = status
        self.message = message


# --------------------------------------------------------------------------- small saved notes


def _pick_dir():
    for d in STATE_DIRS:
        try:
            os.makedirs(d, exist_ok=True)
            test = os.path.join(d, ".write-test")
            with open(test, "w") as f:
                f.write("ok")
            os.remove(test)
            return d
        except OSError:
            continue
    return None


def _read(name, default):
    try:
        with open(os.path.join(_dir or "", name)) as f:
            return json.load(f)
    except (OSError, ValueError):
        return default


def _write(name, data):
    if not _dir:
        return
    tmp = os.path.join(_dir, name + ".tmp")
    try:
        with open(tmp, "w") as f:
            json.dump(data, f)
        os.replace(tmp, os.path.join(_dir, name))
    except OSError as _qe:
        _quiet.noted("keeper:_write", _qe)


def _ago(at):
    if not at:
        return ""
    mins = max(0, int((time.time() - at) / 60))
    if mins < 1:
        return "just now"
    if mins < 60:
        return f"{mins} minute{'' if mins == 1 else 's'} ago"
    if mins < 1440:
        h = mins // 60
        return f"{h} hour{'' if h == 1 else 's'} ago"
    d = mins // 1440
    return "yesterday" if d == 1 else f"{d} days ago"


def _size(n):
    if n >= 1e9:
        return f"{n / 1e9:.1f} GB"
    if n >= 1e6:
        return f"{n / 1e6:.0f} MB"
    return f"{max(1, int(n / 1e3))} KB"


def _plain(e):
    return str(getattr(e, "message", None) or e)[:160] or "It stopped without saying why"


# --------------------------------------------------------------------------- jobs


def _after_the_game():
    """Heavy night jobs wait while someone streams a game (up to 3 hours, so the night still gets done)"""
    until = time.time() + 3 * 3600
    while GAME_ON is not None and GAME_ON() and time.time() < until:
        time.sleep(60)


def job(job_id, title, when, module=None, name=None, run=None):
    """Lists one of Tower's own jobs. With module + name, that function is wrapped so every run is noted
    (when, how long, did it work) without changing the module. run, when given, is what Run now calls."""
    if module is not None and name and hasattr(module, name):
        inner = getattr(module, name)

        def noted(*args, **kwargs):
            # Turned off on "What Tower does by itself" (Ben 2026-12-27): only a run someone asked for goes ahead
            if is_off(job_id) and not any(a == "asked" or a is True for a in (*args, *kwargs.values())):
                return None
            if when.startswith("Every night"):
                _after_the_game()
            started = time.time()
            try:
                out = inner(*args, **kwargs)
            except Exception as e:
                ran(job_id, False, _plain(e), started)
                raise
            ran(job_id, True, "", started)
            return out

        noted.__name__ = getattr(inner, "__name__", name)
        noted.__doc__ = inner.__doc__
        setattr(module, name, noted)
    elif module is not None and name:
        return
    with _lock:
        if job_id not in _jobs:
            _order.append(job_id)
        _jobs[job_id] = {"title": title, "when": when, "run": run}


def is_off(job_id):
    """Did Ben turn this job off on "What Tower does by itself"?"""
    return bool(_read("off.json", {}).get(job_id))


def set_off(job_id, off):
    with _lock:
        all_off = _read("off.json", {})
        if off:
            all_off[job_id] = int(time.time())
        else:
            all_off.pop(job_id, None)
        _write("off.json", all_off)


def ran(job_id, ok=True, note="", started=None):
    """Notes that a job just finished."""
    with _lock:
        all_runs = _read("jobs.json", {})
        all_runs[job_id] = {"at": int(time.time()), "ok": bool(ok), "note": note, "secs": int(time.time() - started) if started else 0}
        _write("jobs.json", all_runs)


def _self_update_line():
    """The hourly self-update writes its own notes on Tower (autosetup.log beside the helper's files)."""
    try:
        with open("/app/autosetup.log") as f:
            lines = [ln.strip() for ln in f.readlines()[-40:] if ln.strip()]
    except OSError:
        return None
    if not lines:
        return None
    last = lines[-1]
    return {"bad": "PROBLEM" in last, "text": last}


def _jobs_card():
    runs = _read("jobs.json", {})
    rows = []
    bad = 0
    up = _self_update_line()
    rows.append(
        {
            "light": "warn" if up and up["bad"] else "ok",
            "t": "Update Glowfin and Angler on Tower",
            "s": "Every hour, waiting while anyone is watching" + (f" · last note: {up['text']}" if up else " · nothing to do so far"),
        }
    )
    bad += 1 if up and up["bad"] else 0
    with _lock:
        listed = [(i, dict(_jobs[i])) for i in _order]
    for job_id, j in listed:
        r = runs.get(job_id)
        busy = job_id in _running
        if busy:
            light, last = "ok", "running now"
        elif not r:
            light, last = "off", "hasn't run since Tower's helper last started"
        elif r.get("ok"):
            light, last = "ok", f"last ran {_ago(r.get('at'))}, it worked"
        else:
            light, last = "warn", f"last ran {_ago(r.get('at'))}, it didn't finish: {r.get('note') or 'no reason given'}"
            bad += 1
        row = {"light": light, "t": j["title"], "s": f"{j['when']} · {last}"}
        if j["run"] and not busy:
            row["acts"] = [{"label": "Run now", "do": "run:" + job_id}]
        rows.append(row)
    return {
        "title": "Tower's own jobs",
        "intro": "Everything Tower's helper does by itself. Jellyfin's chores are listed underneath. Angler's jobs join this list when Angler is linked to Glowfin.",
        "level": "warn" if bad else "ok",
        "headline": f"{bad} job{'' if bad == 1 else 's'} didn't finish last time" if bad else "Every job ran fine",
        "reason": "",
        "rows": rows,
    }


def _run_job(job_id):
    with _lock:
        j = _jobs.get(job_id)
        if not j or not j["run"]:
            raise CardError(404, "That job can't be started from here.")
        if job_id in _running:
            return "It's already running."
        _running.add(job_id)

    def work():
        started = time.time()
        try:
            j["run"]()
            # (a wrapped job notes itself; this covers the ones that are not wrapped)
            if (_read("jobs.json", {}).get(job_id) or {}).get("at", 0) < int(started):
                ran(job_id, True, "", started)
        except Exception as e:  # noqa: BLE001 - whatever went wrong is shown on the list
            ran(job_id, False, _plain(e), started)
        finally:
            with _lock:
                _running.discard(job_id)

    threading.Thread(target=work, name="keeper-run-" + job_id, daemon=True).start()
    return f"Started: {j['title']}. The list shows how it went."


# --------------------------------------------------------------------------- safety copy


def _appdata_of(container, inside="/config"):
    """Where a container keeps its settings, as this helper can see it (under /appdata), or None."""
    if not _docker or not os.path.isdir(APPDATA):
        return None
    try:
        info = _docker("GET", f"/containers/{urllib.parse.quote(container)}/json", timeout=10) or {}
    except Exception:  # noqa: BLE001 - not installed
        return None
    for m in info.get("Mounts") or []:
        if m.get("Destination") == inside:
            src = m.get("Source") or ""
            for root in ("/mnt/user/appdata/", "/mnt/cache/appdata/"):
                if src.startswith(root):
                    p = os.path.join(APPDATA, src[len(root):])
                    return p if os.path.isdir(p) else None
            parts = src.split("/appdata/", 1)  # another pool, like /mnt/fast/appdata/harbor
            if len(parts) == 2:
                p = os.path.join(APPDATA, parts[1])
                return p if os.path.isdir(p) else None
    return None


def _find_container(*words):
    if not _docker:
        return None
    try:
        for c in _docker("GET", "/containers/json?all=1", timeout=10) or []:
            name = ((c.get("Names") or ["/"])[0]).lstrip("/")
            if any(w in name.lower() for w in words):
                return name
    except Exception as _qe:  # noqa: BLE001
        _quiet.noted("keeper:_find_container", _qe)
    return None


def _copy_db(src, dest):
    """A database is copied through SQLite itself so it isn't caught half-written; a plain copy if that can't be done.
    Ben 2026-12-15 (Fix list, "unable to open database file" most nights): some apps' databases can't be opened
    read-only where they are (a busy write-ahead log, or a folder Tower can't write in), so the plain copy is made
    first and SQLite then tidies that copy into one whole file. Only noted when that doesn't work either."""
    try:
        a = sqlite3.connect(f"file:{urllib.parse.quote(src)}?mode=ro", uri=True, timeout=20)
        try:
            b = sqlite3.connect(dest)
            try:
                a.backup(b)
            finally:
                b.close()
        finally:
            a.close()
        return
    except sqlite3.Error:
        pass
    for extra in ("", "-wal", "-shm"):
        if os.path.exists(dest + extra):
            os.remove(dest + extra)
    raw = dest + ".raw"
    for extra in ("", "-wal", "-shm"):
        if os.path.exists(raw + extra):
            os.remove(raw + extra)
        if os.path.exists(src + extra):
            shutil.copy2(src + extra, raw + extra)
    try:
        a = sqlite3.connect(raw, timeout=20)  # opening the copy takes in its write-ahead log
        try:
            b = sqlite3.connect(dest)
            try:
                a.backup(b)
            finally:
                b.close()
        finally:
            a.close()
        for extra in ("", "-wal", "-shm"):
            if os.path.exists(raw + extra):
                os.remove(raw + extra)
        return
    except sqlite3.Error as _qe:
        _quiet.noted("keeper:_copy_db", _qe)
    for extra in ("", "-wal", "-shm"):
        if os.path.exists(dest + extra):
            os.remove(dest + extra)
        if os.path.exists(raw + extra):
            os.replace(raw + extra, dest + extra)


SKIP_DIRS = {"cache", "transcodes", "transcoding-temp", "metadata", "log", "logs", "trickplay", "subtitles", "web", ".last-good", ".rejected", ".new", "backups", "mediacover", "__pycache__"}


class _Exact:
    """Hands tarfile exactly `size` bytes even when the file grows or shrinks while it's read, so the copy stays whole."""

    def __init__(self, fh, size):
        self.fh, self.left = fh, size

    def read(self, n=-1):
        if self.left <= 0:
            return b""
        n = self.left if n is None or n < 0 else min(n, self.left)
        data = self.fh.read(n)
        if len(data) < n:
            data += b"\0" * (n - len(data))
        self.left -= len(data)
        return data


def _gather(src, tar, arc, work, only=None):
    """Puts the small things from src straight into the open safety copy under `arc`. Returns bytes added.
    Files go straight into the packed copy (never unpacked onto the share first): thousands of loose little files
    there made Unraid's mover log every one of them and fill Tower's 128 MB log space (2026-12-09).
    Only a database is first snapshotted to one file in `work`, so it isn't caught half-written."""
    total = 0
    for root, dirs, files in os.walk(src):
        rel = os.path.relpath(root, src)
        dirs[:] = [d for d in dirs if d.lower() not in SKIP_DIRS]
        if only and rel == ".":
            dirs[:] = [d for d in dirs if d in only]
            files = [f for f in files if f in only]
        for f in files:
            p = os.path.join(root, f)
            name = os.path.normpath(os.path.join(arc, rel, f))
            try:
                if os.path.islink(p) or not os.path.isfile(p):
                    continue
                is_db = f.endswith((".db", ".sqlite", ".sqlite3"))
                if f.endswith(("-wal", "-shm")) or (not is_db and os.path.getsize(p) > BIG):
                    continue
                if is_db:
                    snap = os.path.join(work, "snapshot.db")
                    for extra in ("", "-wal", "-shm"):
                        if os.path.exists(snap + extra):
                            os.remove(snap + extra)
                    _copy_db(p, snap)
                    tar.add(snap, arcname=name, recursive=False)
                    total += os.path.getsize(snap)
                    for extra in ("-wal", "-shm"):
                        if os.path.exists(snap + extra):
                            tar.add(snap + extra, arcname=name + extra, recursive=False)
                    continue
                info = tar.gettarinfo(p, arcname=name)
                with open(p, "rb") as fh:
                    tar.addfile(info, _Exact(fh, info.size))
                total += info.size
            except (OSError, sqlite3.Error):
                continue
    return total


def _parts():
    """What goes in the safety copy: (name on the page, folder name in the copy, source folder, only these)."""
    out = []
    jf = _find_container("jellyfin")
    jf_dir = _appdata_of(jf) if jf else None
    if jf_dir:
        out.append(("Everyone's profiles, watch history and My List", "jellyfin", jf_dir, {"data", "config", "root", "plugins"}))
    for name, folder, src in (
        ("Glowfin's own saved things", "glowfin-saves", "/saves"),
        ("Skip times, play test notes and Tower's addresses", "glowfin-skips", "/skips"),
        ("Music mixes, pins and playlists", "glowfin-music", "/musicdata"),
        ("Book notes, highlights and places", "glowfin-books", "/booksdata"),
        ("Tower's helper and its keys", "glowfin-helper", "/app"),
    ):
        if os.path.isdir(src):
            out.append((name, folder, src, None))
    hb = _appdata_of("harbor")
    if hb:
        out.append(("Angler's rules, asks and history", "harbor", hb, None))
    return out


def backup_now(why="night"):
    """Makes one safety copy. Returns a short line about how it went."""
    started = time.time()
    if not os.path.isdir(BACKUPS) or not os.access(BACKUPS, os.W_OK):
        raise CardError(503, "Tower hasn't made the safety copy folder yet. It appears by itself within the hour.")
    day = time.strftime("%Y-%m-%d")
    work = os.path.join(BACKUPS, ".working")
    shutil.rmtree(work, ignore_errors=True)
    os.makedirs(work, exist_ok=True)
    done = []
    target = os.path.join(BACKUPS, f"glowfin-{day}.tar.gz")
    try:
        with tarfile.open(target + ".tmp", "w:gz", compresslevel=3) as tar:
            for name, folder, src, only in _parts():
                size = _gather(src, tar, f"glowfin-{day}/{folder}", work, only)
                done.append({"name": name, "bytes": size})
        os.replace(target + ".tmp", target)
        total = os.path.getsize(target)
    finally:
        shutil.rmtree(work, ignore_errors=True)
    _trim()
    _write("backup.json", {"at": int(time.time()), "ok": True, "bytes": total, "parts": done, "file": os.path.basename(target), "why": why})
    log(f"safety copy made ({_size(total)}, {int(time.time() - started)} s)")
    return f"Safety copy made: {_size(total)}."


def _copies():
    try:
        return sorted(f for f in os.listdir(BACKUPS) if f.startswith("glowfin-") and f.endswith(".tar.gz"))
    except OSError:
        return []


def _trim():
    """Keeps the last 7 nights and the last 4 Sundays."""
    files = _copies()
    keep = set(files[-KEEP_NIGHTS:])
    sundays = []
    for f in files:
        try:
            if datetime.date.fromisoformat(f[len("glowfin-"):-len(".tar.gz")]).weekday() == 6:
                sundays.append(f)
        except ValueError:
            keep.add(f)
    keep.update(sundays[-KEEP_SUNDAYS:])
    for f in files:
        if f not in keep:
            try:
                os.remove(os.path.join(BACKUPS, f))
            except OSError as _qe:
                _quiet.noted("keeper:_trim", _qe)


def copy_check():
    """Batch list 3 (K1): once a week, opens the newest safety copy and reads every file in it, and checks the
    Jellyfin and Harbor databases inside it are whole (SQLite's integrity check), so a broken copy is found before
    it's needed. Returns a short line about how it went."""
    copies = _copies()
    if not copies:
        raise CardError(503, "There's no safety copy to check yet.")
    name = copies[-1]
    path = os.path.join(BACKUPS, name)
    files, size, bad_dbs, dbs = 0, 0, [], 0
    work = os.path.join(BACKUPS, ".checking")
    shutil.rmtree(work, ignore_errors=True)
    os.makedirs(work, exist_ok=True)
    try:
        with tarfile.open(path, "r:gz") as tar:
            for member in tar:
                if not member.isfile():
                    continue
                f = tar.extractfile(member)
                if f is None:
                    continue
                is_db = member.name.endswith((".db", ".sqlite", ".sqlite3")) and ("/jellyfin/" in member.name or "/harbor/" in member.name)
                out = open(os.path.join(work, "check.db"), "wb") if is_db else None
                try:
                    while True:
                        chunk = f.read(1024 * 1024)
                        if not chunk:
                            break
                        size += len(chunk)
                        if out:
                            out.write(chunk)
                finally:
                    if out:
                        out.close()
                files += 1
                if is_db:
                    dbs += 1
                    try:
                        con = sqlite3.connect(f"file:{os.path.join(work, 'check.db')}?mode=ro", uri=True)
                        try:
                            answer = con.execute("PRAGMA integrity_check").fetchone()
                        finally:
                            con.close()
                        if not answer or answer[0] != "ok":
                            bad_dbs.append(member.name.split("/", 1)[-1])
                    except sqlite3.Error:
                        bad_dbs.append(member.name.split("/", 1)[-1])
                    os.remove(os.path.join(work, "check.db"))
        ok = not bad_dbs
        note = f"{files} files ({_size(size)}) read back fine, {dbs} database{'' if dbs == 1 else 's'} whole" if ok else "Damaged: " + ", ".join(bad_dbs[:4])
        _write("copycheck.json", {"at": int(time.time()), "ok": ok, "file": name, "files": files, "bytes": size, "dbs": dbs, "bad": bad_dbs, "note": note})
    except (OSError, tarfile.TarError, EOFError) as e:
        _write("copycheck.json", {"at": int(time.time()), "ok": False, "file": name, "note": f"The copy couldn't be read back ({_plain(e)})"})
        log(f"copy check: {name} couldn't be read ({e})")
        return f"The copy {name} couldn't be read back. Make one now, then check again."
    finally:
        shutil.rmtree(work, ignore_errors=True)
    log(f"copy check: {name}: {note}")
    return ("Checked: " if ok else "Problem: ") + note + "."


def _backup_card():
    last = _read("backup.json", {})
    ready = os.path.isdir(BACKUPS) and os.access(BACKUPS, os.W_OK)
    rows = []
    if not ready:
        level, headline = "off", "The safety copy isn't set up yet"
        reason = "Tower sets up the folder by itself with its next hourly update. Nothing for you to do."
    elif not last.get("at"):
        level, headline = "warn", "No safety copy has been made yet"
        reason = "The first one is made tonight between 5 and 6 AM. Or make one now."
    else:
        old = time.time() - last["at"] > 36 * 3600
        ok = last.get("ok") and not old
        level = "ok" if ok else "warn"
        headline = f"Last safety copy: {_ago(last['at'])}" if last.get("ok") else "Last night's safety copy didn't finish"
        reason = (
            f"{_size(last.get('bytes') or 0)}, in the Backups folder next to your Media folder. Tower keeps the last {KEEP_NIGHTS} nights and {KEEP_SUNDAYS} Sundays ({len(_copies())} copies now)."
            if last.get("ok")
            else (last.get("note") or "It stopped without saying why.")
        )
        if old and last.get("ok"):
            reason = "That is more than a day and a half ago. " + reason
        for p in last.get("parts") or []:
            rows.append({"light": "ok" if p.get("bytes") else "off", "t": p.get("name"), "s": _size(p["bytes"]) if p.get("bytes") else "Nothing found to copy"})
    # Batch list 3 (K1): the weekly check that the newest copy really opens
    check = _read("copycheck.json", {})
    if check.get("at"):
        stale = time.time() - check["at"] > 9 * 86400
        rows.insert(
            0,
            {
                "light": "ok" if check.get("ok") and not stale else "bad" if not check.get("ok") else "warn",
                "t": ("Weekly check: the newest copy opens fine" if check.get("ok") else "Weekly check found a problem") + f" ({_ago(check['at'])})",
                "s": check.get("note") or "",
            },
        )
        if not check.get("ok") and level == "ok":
            level, reason = "warn", "The weekly check couldn't read the newest copy back. Make one now, then press Check the copy. " + reason
    elif ready and last.get("ok"):
        rows.insert(0, {"light": "off", "t": "Weekly check: not run yet", "s": "Every Sunday Tower opens the newest copy and reads every file in it."})
    rows.append({"light": "off", "t": "Not in the copy", "s": "Movies, shows, music, books and games themselves (far too big), and the game library's database."})
    rows.append(
        {
            "light": "off",
            "t": "How to put a copy back",
            "s": "Ask Claude. Each copy is one file named glowfin-(date).tar.gz in the Backups folder; Claude gives you the exact steps for what was lost.",
        }
    )
    return {
        "title": "Safety copy",
        "intro": "A small copy of everything that would be painful to lose, made every night. Not the movies themselves.",
        "level": level,
        "headline": headline,
        "reason": reason,
        "acts": [{"label": "Make one now", "do": "now"}, {"label": "Check the copy", "do": "check"}] if ready else [],
        "rows": rows,
    }


def _backup_job():
    _after_the_game()
    try:
        return backup_now("night")
    except Exception as e:
        _write("backup.json", dict(_read("backup.json", {}), ok=False, note=_plain(e), tried=int(time.time())))
        raise


# --------------------------------------------------------------------------- away check


def _cert_days(host, connect_to=None):
    """Days until the lock (https certificate) for host runs out."""
    ctx = ssl.create_default_context()
    with socket.create_connection((connect_to or host, 443), timeout=8) as raw:
        with ctx.wrap_socket(raw, server_hostname=host) as s:
            cert = s.getpeercert()
    return int((ssl.cert_time_to_seconds(cert["notAfter"]) - time.time()) / 86400)


def _public_ip():
    for url in ("https://api.ipify.org", "https://checkip.amazonaws.com"):
        try:
            ip = urllib.request.urlopen(url, timeout=8).read().decode().strip()
            socket.inet_aton(ip)
            return ip
        except (OSError, ValueError):
            continue
    return None


def away_check():
    found = _addresses() if _addresses else {}
    addrs = found.get("addresses") or []
    names = [a["url"] for a in addrs if a.get("kind") == "internet"]
    home = next((urllib.parse.urlparse(a["url"]).hostname for a in addrs if a.get("kind") == "home"), None)
    out = {"at": int(time.time()), "rows": [], "level": "ok"}

    def row(light, t, s):
        out["rows"].append({"light": light, "t": t, "s": s})
        order = ["ok", "off", "warn", "bad"]
        if light in ("warn", "bad") and order.index(light) > order.index(out["level"]):
            out["level"] = light

    if not names:
        out["level"] = "off"
        out["headline"] = "Tower doesn't know its internet name yet"
        row("off", "No internet name seen", "It learns the name the first time someone opens Glowfin from outside the house.")
        _write("away.json", out)
        return out
    url = names[0]
    host = urllib.parse.urlparse(url).hostname
    out["host"] = host
    # 1. the name points at this house
    mine = _public_ip()
    try:
        points = socket.gethostbyname(host)
    except OSError:
        points = None
    if not points and not mine:
        row("off", "Couldn't look anything up", "Tower had no internet for a moment. It checks again tonight.")
    elif not points:
        row("bad", "Your internet name doesn't lead anywhere", f"{host} could not be looked up. Check DuckDNS.")
    elif not mine:
        row("off", "Your internet name", f"{host} leads to {points}. Tower couldn't look up your home's own address to compare.")
    elif points == mine:
        row("ok", "Your internet name points at your house", host)
    else:
        row("bad", "Your internet name points somewhere else", f"{host} leads to {points}, but your house is at {mine}. DuckDNS needs updating.")
    # 2. the lock
    days = None
    if url.startswith("https://"):
        for target in (None, home):
            try:
                days = _cert_days(host, target)
                break
            except ssl.SSLCertVerificationError as e:
                days = -1 if "expired" in str(e).lower() else None
                if days == -1:
                    break
            except (OSError, ValueError, KeyError):
                continue
        if days is None:
            row("warn", "The lock (https certificate) couldn't be read", "Tower couldn't reach its own front door on port 443 to look at it.")
        elif days < 0:
            row("bad", "The lock (https certificate) has run out", "Phones and TVs outside the house will refuse to connect. In NGINX Proxy Manager: SSL Certificates, then Renew.")
        elif days <= CERT_WARN_DAYS:
            row("warn", f"The lock (https certificate) runs out in {days} day{'' if days == 1 else 's'}", "It normally renews itself around 30 days before. It hasn't, so open NGINX Proxy Manager: SSL Certificates, then Renew.")
        else:
            row("ok", "The lock (https certificate)", f"Good for {days} more days. It renews by itself.")
    out["days"] = days
    # 3. does Glowfin answer at that name
    try:
        req = urllib.request.Request(url.rstrip("/") + "/System/Info/Public", headers={"User-Agent": "Glowfin-away-check"})
        with urllib.request.urlopen(req, timeout=10) as r:
            answered = r.status < 500
        row("ok" if answered else "warn", "Jellyfin answers at your internet name", "Asked from inside your house, through the front door.")
    except Exception:  # noqa: BLE001 - many home routers won't loop back; that is not a fault
        row("off", "Couldn't ask through the front door from inside", "Many home routers don't allow that. It doesn't mean anything is wrong outside.")
    # 4. the back-up way in
    if any(a.get("kind") == "tailscale" for a in addrs):
        row("ok", "Tailscale (the back-up way in)", "On")
    words = {"ok": "The family can reach Glowfin from outside", "warn": "Works, but something needs a look", "bad": "The family may not be able to reach Glowfin from outside", "off": "Checked what could be checked"}
    out["headline"] = next((r["t"] for r in out["rows"] if r["light"] == out["level"] and out["level"] in ("warn", "bad")), words[out["level"]])
    _write("away.json", out)
    return out


def _away_card():
    last = _read("away.json", {})
    if not last.get("at"):
        return {
            "title": "Away check",
            "intro": "Can the family reach Glowfin when they are not at your house? Tower checks every night.",
            "level": "off",
            "headline": "Not checked yet",
            "reason": "Tower checks tonight. Or check now.",
            "acts": [{"label": "Check now", "do": "now"}],
            "rows": [],
        }
    return {
        "title": "Away check",
        "intro": "Can the family reach Glowfin when they are not at your house? Tower checks every night.",
        "level": last.get("level") or "off",
        "headline": last.get("headline") or "",
        "reason": f"Checked {_ago(last['at'])}. Tower checks from inside your house, so it can't prove the router's open doors; everything else it can.",
        "acts": [{"label": "Check again", "do": "now"}],
        "rows": last.get("rows") or [],
    }


def notes():
    """Lines for the Server page's "Needs you" card: only when the safety copy or the away check has a problem."""
    out = []
    away = _read("away.json", {})
    if away.get("level") in ("warn", "bad"):
        out.append({"light": away["level"], "t": away.get("headline") or "The away check found a problem", "s": "People may not be able to watch away from home", "go": "away"})
    b = _read("backup.json", {})
    if b.get("at") and not is_off("backup") and (not b.get("ok") or time.time() - b["at"] > 60 * 3600):
        out.append({"light": "warn", "t": "The nightly safety copy hasn't worked lately", "s": "Open it to make one now", "go": "backup"})
    return out


# --------------------------------------------------------------------------- try these


def _try_list():
    try:
        with open(TRY_FILE) as f:
            items = json.load(f).get("items") or []
    except (OSError, ValueError):
        return []
    return [i for i in items if isinstance(i, dict) and i.get("id") and i.get("title")]


TRY_MANY = 20  # this many untried steps or more, and the card offers to put the old ones away


def _try_card():
    """Test drive (Batch list 1, E1; replaces the "Try these" list): the same new things, one at a time, in a
    guided walk on any screen. Works / Not right / Skip moves on; skipped ones come back at the end."""
    marks = _read("try-marks.json", {})
    items = [i for i in _try_list() if (marks.get(i["id"]) or {}).get("mark") != "away"]
    mark = lambda i: (marks.get(i["id"]) or {}).get("mark")  # noqa: E731
    todo = [i for i in items if i["id"] not in marks]
    skipped = [i for i in items if mark(i) == "skip"]
    wrong = [i for i in items if mark(i) == "bad"]
    works = [i for i in items if mark(i) == "works"]
    queue = todo + skipped
    total = len(items)
    rows = []
    if queue:
        cur = queue[0]
        rows.append(
            {
                "light": "warn",
                "t": cur["title"],
                "s": "How to try it: " + (cur.get("where") or "any screen") + (f" · went in {cur['date']}" if cur.get("date") else ""),
                "acts": [{"label": "Works", "do": "works:" + cur["id"]}, {"label": "Not right", "do": "bad:" + cur["id"]}, {"label": "Skip for now", "do": "skip:" + cur["id"]}],
            }
        )
    for i in wrong[:6]:
        rows.append({"light": "bad", "t": "Not right: " + i["title"], "s": "On the Fix list for Claude.", "acts": [{"label": "It works now", "do": "works:" + i["id"]}]})
    step = total - len(todo) + 1
    tally = f"{len(works)} work" + (f", {len(wrong)} not right" if wrong else "") + (f", {len(skipped)} skipped" if skipped else "")
    acts = []
    if len(todo) > TRY_MANY:
        acts.append({"label": "Start fresh", "do": "fresh", "ask": f"Put away the {len(todo)} old steps? The ones you marked stay, and new things show up here as they arrive."})
    acts += [{"label": "Start over", "do": "restart", "ask": "Start the test drive from the first step again?"}] if marks else []
    return {
        "title": "Test drive",
        "intro": "New things the test robot checked, one at a time. Try each one on a real screen and say how it went.",
        "level": "warn" if queue else ("bad" if wrong else "ok"),
        "headline": (f"Step {step} of {total}" if todo else f"{len(skipped)} skipped, back for another try" if skipped else "Test drive done" if total else "Nothing new to try"),
        "reason": tally + ". Not right ones go on the Fix list for Claude." if marks else "",
        "count": len(queue),
        "acts": acts,
        "rows": rows,
    }


def _try_mark(what, item_id):
    if not any(i["id"] == item_id for i in _try_list()):
        raise CardError(404, "That one isn't on the list any more.")
    marks = _read("try-marks.json", {})
    marks[item_id] = {"mark": what, "at": int(time.time())}
    _write("try-marks.json", marks)
    return {"works": "Works. Next step.", "skip": "Skipped for now. It comes back at the end."}.get(what, "Not right. It's on the Fix list for Claude.")


def _try_fresh():
    """Start fresh (full check batch 10): a long pile of old steps is put away, so only what arrives next shows here"""
    marks = _read("try-marks.json", {})
    left = [i["id"] for i in _try_list() if i["id"] not in marks]
    for i in left:
        marks[i] = {"mark": "away", "at": int(time.time())}
    _write("try-marks.json", marks)
    return f"Put away {len(left)} old steps. New things show up here as they arrive."


def _try_restart():
    _write("try-marks.json", {})
    return "Started over from the first step."


# --------------------------------------------------------------------------- fix list for Claude (Batch list 1, E2)

FIX_REPO_NEW_ISSUE = "https://github.com/TheBenPsych/MyStream/issues/new"


def _private_out(text):
    """Takes out what shouldn't leave the house: addresses, emails, keys and folder paths"""
    text = re.sub(r"[\w.+-]+@[\w-]+\.[\w.]+", "[email]", str(text or ""))
    text = re.sub(r"\b(?:\d{1,3}\.){3}\d{1,3}(?::\d+)?\b", "[address]", text)
    text = re.sub(r"https?://\S+", "[link]", text)
    text = re.sub(r"\b[0-9a-fA-F]{24,}\b", "[id]", text)
    text = re.sub(r"(?:/mnt|/media|/data|/config|[A-Za-z]:\\)[^\s|]*", "[folder]", text)
    return " ".join(text.split())[:300]


def _reports():
    """Report a problem from everyone (newest first), without names"""
    out = []
    for u in _jf("GET", "/Users") or []:
        try:
            p = _jf("GET", f"/DisplayPreferences/default?userId={urllib.parse.quote(u.get('Id') or '')}&client=Wholphin") or {}
        except CardError:
            continue
        for line in str((p.get("CustomPrefs") or {}).get("benflix.problems") or "").split("\n"):
            f = line.split("|")
            if len(f) < 5 or not f[0].isdigit():
                continue
            # Report this page (R2, Ben 2026-12-18): a 6th field says where it was sent from (page, tab, lit item)
            where = _private_out(f[5]) if len(f) > 5 else ""
            out.append({"ms": f[0], "at": int(f[0]) / 1000, "title": _private_out(f[2]), "problem": _private_out(f[3]), "device": _private_out(f[4]), "where": where})
    return sorted(out, key=lambda r: -r["at"])


# Report this page (R6): "Clear what's sent" hides the reports sent so far, so the next list only has new ones.
# They can be put back for 30 days.
FIX_SENT = "fix-sent.json"
FIX_SENT_DAYS = 30


def _fix_sent():
    s = _read(FIX_SENT, {}) or {}
    if s.get("at") and time.time() - float(s["at"]) > FIX_SENT_DAYS * 86400:
        return {}
    return s


def _fix_do(do):
    if do == "clear":
        reports = _reports()
        if not reports:
            return "Nothing to clear."
        _write(FIX_SENT, {"before": max(int(r["ms"]) for r in reports), "at": time.time(), "count": len([r for r in reports if int(r["ms"]) > int(_fix_sent().get("before") or 0)])})
        return "Cleared. New reports start a fresh list."
    if do == "unclear":
        _write(FIX_SENT, {})
        return "Put back."
    raise CardError(400, "Glowfin didn't understand that button.")


def _report_where(r):
    """Where a report came from, for a row: "Shows › Overlord › Episodes (lit S4 E10)" or the title"""
    return r["where"] or r["title"]


def _fix_file():
    """Report this page (R5): the whole fix list as one web page, every picture inside it, to drop into Claude"""
    import base64
    import html as _h

    try:
        import benflix_reports as _attached
    except ImportError:
        _attached = None
    before = int(_fix_sent().get("before") or 0)
    reports = [r for r in _reports() if int(r["ms"]) > before]
    card = _fix_card()
    day = time.strftime("%b %d, %Y")
    items = []
    for r in reports[:100]:
        when = time.strftime("%b %d, %I:%M %p", time.localtime(r["at"]))
        pic = ""
        if _attached is not None:
            data = _attached.picture_bytes(r["ms"]) if hasattr(_attached, "picture_bytes") else None
            if data:
                pic = f'<img src="data:image/jpeg;base64,{base64.b64encode(data).decode()}" alt="Picture of the screen">'
            logs = [_private_out(x)[:240] for x in _attached.log_lines(r["ms"], limit=20)]
        else:
            logs = []
        where = f" · {_h.escape(r['where'])}" if r["where"] and r["where"] != r["title"] else ""
        log = f"<pre>{_h.escape(chr(10).join(logs))}</pre>" if logs else ""
        items.append(f'<section>{pic}<div><h2>{_h.escape(r["problem"])} · {_h.escape(r["title"])}{where}</h2><p>{_h.escape(r["device"])} · {_h.escape(when)} · report {r["ms"]}</p>{log}</div></section>')
    rest = _h.escape(card.get("copy") or "")
    page = f"""<!DOCTYPE html><html lang="en"><head><meta charset="utf-8"><title>Glowfin fix list {day}</title>
<style>body{{font:15px/1.5 system-ui,sans-serif;margin:24px;color:#1b1b1b;background:#f6f6f4}}h1{{margin:0}}section{{display:grid;grid-template-columns:minmax(0,420px) minmax(0,1fr);gap:16px;padding:14px 0;border-top:1px solid #ccc}}img{{width:100%;border-radius:6px}}h2{{font-size:17px;margin:0 0 4px}}p{{margin:0;color:#555}}pre{{white-space:pre-wrap;font-size:12px;background:#eee;padding:8px;border-radius:6px}}@media(max-width:700px){{section{{grid-template-columns:1fr}}}}</style></head>
<body><h1>Glowfin fix list · {day}</h1><p>{len(reports)} report{'' if len(reports) == 1 else 's'} with pictures. Names, addresses and folders are left out.</p>
{''.join(items)}<h2 style="margin-top:24px">The whole list as text</h2><pre>{rest}</pre></body></html>"""
    return {"name": f"glowfin-fix-list-{time.strftime('%Y-%m-%d')}.html", "html": page}


def _fix_card():
    sent = _fix_sent()
    before = int(sent.get("before") or 0)
    reports = [r for r in _reports() if int(r["ms"]) > before]
    marks = _read("try-marks.json", {})
    wrong = [i for i in _try_list() if (marks.get(i["id"]) or {}).get("mark") == "bad"]
    rows = []
    lines = [f"Glowfin fix list from Tower, {time.strftime('%b %d, %Y')}", ""]
    if reports:
        lines.append("Report a problem:")
    try:  # Batch list 2 (I1): the picture of the screen and the log sent with each report
        import benflix_reports as _attached
    except ImportError:
        _attached = None
    for r in reports[:100]:
        day = time.strftime("%b %d", time.localtime(r["at"]))
        where = f" · on {r['where']}" if r["where"] and r["where"] != r["title"] else ""
        lines.append(f"- {r['problem']} · {r['title']}{where} ({r['device']}, {day}, report {r['ms']})")
        row = {"light": "warn", "t": f"{r['problem']} · {_report_where(r)}", "s": f"On {r['device']}, {day}", "acts": []}
        if _attached is not None:
            if _attached.has_picture(r["ms"]):
                row["pic"] = f"api/report/picture/{r['ms']}.jpg"
                row["s"] += " · picture of the screen below"
            for x in _attached.log_lines(r["ms"]):
                lines.append(f"    log: {_private_out(x)[:200]}")
        rows.append(row)
    if wrong:
        lines += ["", "Test drive, not right:"]
    for i in wrong:
        lines.append(f"- {_private_out(i['title'])} [{i['id']}]")
        rows.append({"light": "bad", "t": "Not right: " + i["title"], "s": "From the test drive", "acts": []})
    # Batch list 4 (M1): small problems on Tower that keep coming back
    small = _quiet.fix_lines() if hasattr(_quiet, "fix_lines") else []
    if small:
        lines += ["", "Small problems on Tower this week (they keep coming back):"] + [_private_out(x) for x in small]
        rows.append({"light": "off", "t": ("1 small problem on Tower keeps coming back" if len(small) == 1 else f"{len(small)} small problems on Tower keep coming back"), "s": "Nothing is broken, but it keeps happening", "acts": []})
    n = len(reports) + len(wrong) + len(small)
    text = "\n".join(lines)
    card = {
        "title": "Fix list for Claude",
        "intro": "Everything marked Not right, every Report a problem and Tower's repeating small problems, in one list Claude can read. Names, addresses and folders are left out.",
        "level": "warn" if n else "ok",
        "headline": f"{n} thing{'' if n == 1 else 's'} to fix" if n else "Nothing to fix",
        "reason": "On a computer, press Save as a file and drop the file into Claude: it has every picture. Send to Claude sends the words only, from any phone or computer." if n else "",
        "acts": [],
        "rows": rows[:12],
    }
    if reports:
        card["acts"].append({"do": "clear", "label": "Clear what's sent"})
    elif sent.get("before"):
        cnt = int(sent.get("count") or 0)
        card["reason"] = f"{cnt or 'The'} report{'' if cnt == 1 else 's'} sent on {time.strftime('%b %d', time.localtime(float(sent.get('at') or 0)))} are kept for {FIX_SENT_DAYS} days."
        card["acts"].append({"do": "unclear", "label": "Put them back"})
    if reports:
        card["file"] = "api/admin/card/fixlist/file"
        card["file_label"] = "Save as a file"
    if n:
        title = f"Fix list from Glowfin ({n} thing{'' if n == 1 else 's'}, {time.strftime('%b %d')})"
        card["copy"] = text
        card["copy_label"] = "Copy the fix list"
        card["url"] = FIX_REPO_NEW_ISSUE + "?" + urllib.parse.urlencode({"title": title, "labels": "fix-list", "body": text[:6000]})
        card["url_label"] = "Send to Claude"
    return card


# --------------------------------------------------------------------------- Jellyfin's own settings (2026-11-22)

ADDON_WORDS = (
    ("intro skipper", "Finds intros and credits for Skip intro"),
    ("jellyfin enhanced", "Powers Requests inside Glowfin"),
    ("omdb", "Rotten Tomatoes and IMDb scores"),
    ("tvdb", "Episode names and pictures for shows"),
    ("anilist", "Anime names and scores"),
    ("anidb", "Anime names and episode order"),
    ("tmdb", "Names, posters and descriptions for movies and shows"),
    ("open subtitles", "Finds subtitles online"),
    ("opensubtitles", "Finds subtitles online"),
    ("musicbrainz", "Album and artist details for music"),
    ("audiodb", "Artist photos and album art for music"),
    ("studio images", "Studio logos"),
    ("trakt", "Sends what you watch to Trakt"),
    ("playback reporting", "Keeps a history of what was played"),
    ("bookshelf", "Details and covers for books"),
    ("lyrics", "Finds song words"),
    ("fanart", "Extra artwork"),
    ("kodi", "Keeps Kodi in step with Jellyfin"),
    ("webhook", "Tells other apps when something happens in Jellyfin"),
)
HW_NAMES = {"qsv": "Intel Quick Sync", "vaapi": "VA-API", "nvenc": "Nvidia", "amf": "AMD", "videotoolbox": "Apple", "v4l2m2m": "V4L2", "rkmpp": "Rockchip"}
HW_CODECS = ["h264", "hevc", "mpeg2video", "vc1", "vp8", "vp9", "av1"]
CODEC_WORDS = {"h264": "H.264", "hevc": "HEVC (most 4K)", "vp9": "VP9", "av1": "AV1 (the newest)"}
WHY_WORDS = (
    ("AudioCodecNotSupported", "it can't play this sound type"),
    ("VideoCodecNotSupported", "it can't play this video type"),
    ("ContainerNotSupported", "it can't open this kind of file"),
    ("SubtitleCodecNotSupported", "the subtitles have to be drawn into the picture"),
    ("ContainerBitrateExceedsLimit", "its quality limit is lower than the file"),
    ("VideoBitrateNotSupported", "its quality limit is lower than the file"),
    ("VideoResolutionNotSupported", "the picture is bigger than it can show"),
    ("VideoRangeTypeNotSupported", "it can't show this kind of HDR"),
    ("VideoLevelNotSupported", "the video is too demanding for it"),
    ("VideoProfileNotSupported", "the video is too demanding for it"),
    ("AudioChannelsNotSupported", "it can't play surround sound"),
)
JELLYFIN_PAGES = (
    ("Add or remove a library folder", "Dashboard > Libraries", "#/dashboard/libraries"),
    ("Internet address, ports and the safety lock", "Dashboard > Networking. A mistake here can lock everyone out.", "#/dashboard/networking"),
    ("Fine tuning for converting", "Dashboard > Playback > Transcoding", "#/dashboard/playback/transcoding"),
    ("Live TV tuners and recording", "Dashboard > Live TV", "#/dashboard/livetv"),
    ("Where names and pictures come from, and in which language", "Dashboard > Libraries > Metadata", "#/dashboard/libraries/metadata"),
    ("Finding and adding brand new add-ons", "Dashboard > Plugins", "#/dashboard/plugins"),
    ("Keys for other apps", "Dashboard > API Keys", "#/dashboard/keys"),
    ("Jellyfin's full log files", "Dashboard > Logs", "#/dashboard/logs"),
    ("Jellyfin's own look and login message", "Dashboard > General", "#/dashboard/settings"),
)


def _jf(method, path, body=None):
    """One question to Jellyfin as the admin. Returns the parsed answer (None when Jellyfin sends nothing back)."""
    if not _jellyfin or not _admin.get("token"):
        raise CardError(503, "Tower couldn't ask Jellyfin. Open the Server page again and try once more.")
    try:
        status, raw, _ = _jellyfin(method, path, _admin["token"], None if body is None else json.dumps(body).encode())
    except CardError:
        raise
    except Exception as e:  # noqa: BLE001 - the helper's own "couldn't reach Jellyfin"
        raise CardError(502, _plain(e))
    if status in (401, 403):
        raise CardError(403, "Jellyfin said no. Sign in again as the admin and try once more.")
    if status >= 400:
        raise CardError(502, f"Jellyfin answered with a problem ({status}). Try again in a minute.")
    try:
        return json.loads(raw) if raw else None
    except ValueError:
        return None


def _ver(text):
    out = []
    for part in str(text or "").split("."):
        digits = "".join(ch for ch in part if ch.isdigit())
        out.append(int(digits) if digits else 0)
    return tuple(out)


def _watching():
    """Names of the people playing something right now."""
    try:
        return [s.get("UserName") or "Someone" for s in (_jf("GET", "/Sessions") or []) if isinstance(s, dict) and s.get("NowPlayingItem")]
    except CardError:
        return []


def _addons():
    """Installed add-ons, one per name (the newest copy), each with the newest version Jellyfin's catalog offers."""
    have = {}
    for p in _jf("GET", "/Plugins") or []:
        if not isinstance(p, dict) or not p.get("Name"):
            continue
        key = str(p.get("Id") or p["Name"]).replace("-", "").lower()
        old = have.get(key)
        if p.get("Status") in ("Superceded", "Deleted") and old:
            continue
        if not old or old.get("Status") in ("Superceded", "Deleted") or _ver(p.get("Version")) > _ver(old.get("Version")):
            have[key] = p
    try:
        catalog = _jf("GET", "/Packages") or []
    except CardError:
        catalog = []
    newest = {}
    for c in catalog:
        if not isinstance(c, dict):
            continue
        versions = sorted((v for v in c.get("versions") or [] if isinstance(v, dict) and v.get("version")), key=lambda v: _ver(v["version"]), reverse=True)
        if versions:
            newest[str(c.get("guid") or "").replace("-", "").lower()] = (c.get("name"), c.get("guid"), versions[0])
    out = []
    for key, p in sorted(have.items(), key=lambda kv: kv[1]["Name"].lower()):
        offer = newest.get(key)
        behind = bool(offer and _ver(offer[2]["version"]) > _ver(p.get("Version")) and p.get("Status") != "Restart")
        out.append({"key": key, "plugin": p, "offer": offer if behind else None})
    return out


def _addon_words(p):
    low = p["Name"].lower()
    for word, plain in ADDON_WORDS:
        if word in low:
            return plain
    text = " ".join(str(p.get("Description") or "").split())
    return text[:90] + ("…" if len(text) > 90 else "")


def _addons_card():
    items = _addons()
    waiting = _read("addons.json", {}).get("restart_wanted")
    rows, behind, broken, restart = [], 0, 0, 0
    for it in items:
        p, offer = it["plugin"], it["offer"]
        status = p.get("Status") or "Active"
        bits = [b for b in (_addon_words(p), f"version {p.get('Version')}") if b]
        row = {"light": "ok", "t": p["Name"]}
        if status == "Restart":
            restart += 1
            row["light"] = "warn"
            bits.append("starts working after Jellyfin restarts")
        elif status == "Disabled":
            row["light"] = "off"
            bits.append("switched off in Jellyfin")
        elif status in ("Malfunctioned", "NotSupported"):
            broken += 1
            row["light"] = "bad"
            bits.append("it stopped working" if status == "Malfunctioned" else "it doesn't fit this Jellyfin version")
        if offer:
            behind += 1
            if row["light"] == "ok":
                row["light"] = "warn"
            bits.append(f"{offer[2]['version']} is out")
            row["acts"] = [{"label": "Update", "do": "update:" + it["key"]}]
        elif status == "Active":
            bits.append("up to date")
        row["s"] = " · ".join(bits)
        rows.append(row)
    rows.sort(key=lambda r: {"bad": 0, "warn": 1, "ok": 2, "off": 3}.get(r["light"], 2))
    acts = []
    if behind > 1:
        acts.append({"label": f"Update the {behind} that are behind", "do": "updateall"})
    if restart or waiting:
        acts.append({"label": "Restart Jellyfin now", "do": "restart", "ask": "Restart Jellyfin now? Everyone watching is cut off for about a minute."})
    if broken:
        level, headline = "bad", f"{broken} add-on{'' if broken == 1 else 's'} stopped working"
        reason = "Updating it usually fixes this. If there is no Update button, look in Jellyfin (Tools > Tower > Rarely needed)."
    elif behind:
        level, headline = "warn", f"{behind} add-on{' is' if behind == 1 else 's are'} behind"
        reason = "Update puts the new version in, then Jellyfin restarts by itself as soon as nobody is watching."
    elif restart or waiting:
        level, headline = "warn", "Jellyfin needs a restart to finish an update"
        reason = "It restarts by itself as soon as nobody is watching. That takes about a minute."
    elif not rows:
        level, headline, reason = "off", "Jellyfin has no add-ons", ""
    else:
        level, headline, reason = "ok", "Every add-on is up to date", ""
    return {
        "title": "Jellyfin add-ons",
        "intro": "The extra parts added to Jellyfin that Glowfin leans on. Finding brand new ones stays in Jellyfin.",
        "level": level,
        "headline": headline,
        "reason": reason,
        "acts": acts,
        "rows": rows,
    }


def _restart_jellyfin_when_quiet():
    """After an add-on update: restart Jellyfin once nobody is playing anything. Gives up after 12 hours."""
    with _lock:
        if "addon-restart" in _running:
            return
        _running.add("addon-restart")
    notes = _read("addons.json", {})
    notes["restart_wanted"] = int(time.time())
    _write("addons.json", notes)

    def work():
        try:
            time.sleep(45)  # Jellyfin downloads the new version first
            for _ in range(144):
                if not _read("addons.json", {}).get("restart_wanted"):
                    return  # someone restarted it by hand
                if not _watching():
                    _jf("POST", "/System/Restart")
                    log("restarted Jellyfin to finish an add-on update")
                    break
                time.sleep(300)
        except Exception as e:  # noqa: BLE001 - the card still shows the Restart button
            log(f"couldn't restart Jellyfin after an add-on update: {_plain(e)}")
        finally:
            notes = _read("addons.json", {})
            notes.pop("restart_wanted", None)
            _write("addons.json", notes)
            with _lock:
                _running.discard("addon-restart")

    threading.Thread(target=work, name="keeper-addon-restart", daemon=True).start()


def _addons_do(do):
    if do == "restart":
        who = _watching()
        if who:
            raise CardError(409, f"{', '.join(sorted(set(who)))} {'is' if len(set(who)) == 1 else 'are'} watching right now. Jellyfin restarts by itself when they finish.")
        notes = _read("addons.json", {})
        notes.pop("restart_wanted", None)
        _write("addons.json", notes)
        _jf("POST", "/System/Restart")
        return "Jellyfin is restarting. Give it a minute."
    todo = [it for it in _addons() if it["offer"] and (do == "updateall" or do == "update:" + it["key"])]
    if not todo:
        return "Nothing to update. It may already be done."
    done = []
    for it in todo:
        name, guid, v = it["offer"]
        q = urllib.parse.urlencode({k: val for k, val in (("assemblyGuid", guid), ("version", v["version"]), ("repositoryUrl", v.get("repositoryUrl"))) if val})
        _jf("POST", f"/Packages/Installed/{urllib.parse.quote(str(name), safe='')}?{q}")
        done.append(it["plugin"]["Name"])
    _restart_jellyfin_when_quiet()
    who = _watching()
    after = "as soon as nobody is watching" if who else "in about a minute"
    return f"Updating {', '.join(done)}. Jellyfin restarts by itself {after} to finish."


def _jellyfin_sees_chip():
    """True when Jellyfin's container was given Tower's graphics chip (/dev/dri), False when not, None when unknown."""
    name = _find_container("jellyfin")
    if not name:
        return None
    try:
        info = _docker("GET", f"/containers/{urllib.parse.quote(name)}/json", timeout=10) or {}
    except Exception:  # noqa: BLE001
        return None
    host = info.get("HostConfig") or {}
    paths = [d.get("PathOnHost") or "" for d in host.get("Devices") or []] + [m.get("Source") or "" for m in info.get("Mounts") or []]
    return bool(host.get("Privileged")) or any(p.startswith("/dev/dri") for p in paths)


def _convert_card():
    conf = _jf("GET", "/System/Configuration/encoding") or {}
    kind = str(conf.get("HardwareAccelerationType") or "none").lower()
    chip_on = kind != "none"
    saved = _read("convert.json", {}).get("before")
    rows, wrong = [], 0
    if chip_on:
        rows.append({"light": "ok", "t": "Tower's graphics chip does the converting", "s": f"On · {HW_NAMES.get(kind, kind.upper())}. Tower can convert several movies at once."})
    else:
        wrong += 1
        sees = _jellyfin_sees_chip()
        row = {"light": "warn", "t": "Tower's graphics chip is not being used", "s": "The main processor does all the converting, so two or three people watching away from home can make everything stutter."}
        if sees:
            row["acts"] = [{"label": "Turn it on", "do": "chip"}]
        elif sees is False:
            row["s"] += " Jellyfin's app in Unraid hasn't been given the graphics chip yet, so this can't be switched on from here."
        rows.append(row)
    if chip_on:
        tone = bool(conf.get("EnableTonemapping"))
        row = {"light": "ok" if tone else "warn", "t": "4K HDR on older TVs keeps its colours", "s": "On" if tone else "Off. HDR movies look grey and washed out on screens that can't show HDR."}
        if not tone:
            wrong += 1
            row["acts"] = [{"label": "Turn it on", "do": "tone"}]
        rows.append(row)
        if kind in ("qsv", "vaapi"):
            have = {str(c).lower() for c in conf.get("HardwareDecodingCodecs") or []}
            missing = [CODEC_WORDS[c] for c in CODEC_WORDS if c not in have]
            row = {"light": "warn" if missing else "ok", "t": "The chip also opens every common video type", "s": ("Not yet for " + ", ".join(missing) + ". Those are opened the slow way.") if missing else "H.264, HEVC, VP9 and AV1"}
            if missing:
                wrong += 1
                row["acts"] = [{"label": "Turn them on", "do": "codecs"}]
            rows.append(row)
    try:
        sessions = [s for s in (_jf("GET", "/Sessions") or []) if isinstance(s, dict) and s.get("NowPlayingItem")]
    except CardError:
        sessions = []
    busy = [s for s in sessions if (s.get("TranscodingInfo") or {}).get("IsVideoDirect") is False]
    if busy:
        for s in busy[:4]:
            why = next((plain for word, plain in WHY_WORDS if word in ((s.get("TranscodingInfo") or {}).get("TranscodeReasons") or [])), "")
            rows.append({"light": "ok", "t": f"Converting now: {s['NowPlayingItem'].get('Name') or 'a title'}", "s": f"For {s.get('UserName') or 'someone'} on {s.get('DeviceName') or 'a screen'}" + (f" · {why}" if why else "")})
    else:
        rows.append({"light": "off", "t": "Nothing is being converted right now", "s": f"{len(sessions)} playing as they are, which is the best case" if sessions else "Nobody is watching"})
    if saved:
        rows.append({"light": "off", "t": "Movies stopped playing after a change here?", "s": "This puts Jellyfin's converting settings back to how they were before Glowfin changed them.", "acts": [{"label": "Put it back", "do": "undo"}]})
    return {
        "title": "Converting",
        "intro": "When a screen can't play a file as it is, Tower converts it while you watch. These are Jellyfin's settings for that, the few that matter.",
        "level": "warn" if wrong else "ok",
        "headline": f"{wrong} converting setting{'' if wrong == 1 else 's'} could be better" if wrong else "Converting is set up well",
        "reason": "" if wrong else "Everything else on Jellyfin's converting page can stay as it is.",
        "rows": rows,
    }


def _convert_do(do):
    if do not in ("chip", "tone", "codecs", "undo"):
        raise CardError(400, "Glowfin didn't understand that button.")
    notes = _read("convert.json", {})
    if do == "undo":
        if not notes.get("before"):
            return "There is nothing to put back."
        _jf("POST", "/System/Configuration/encoding", notes["before"])
        _write("convert.json", {})
        return "Converting settings are back to how they were."
    conf = _jf("GET", "/System/Configuration/encoding")
    if not isinstance(conf, dict) or "HardwareAccelerationType" not in conf:
        raise CardError(502, "Jellyfin didn't send its converting settings. Nothing was changed.")
    if not notes.get("before"):
        notes["before"] = json.loads(json.dumps(conf))
    codecs = sorted({str(c).lower() for c in conf.get("HardwareDecodingCodecs") or []} | set(HW_CODECS))
    if do == "chip":
        if not _jellyfin_sees_chip():
            raise CardError(409, "Jellyfin's app in Unraid hasn't been given the graphics chip, so nothing was changed.")
        conf.update({"HardwareAccelerationType": "qsv", "EnableHardwareEncoding": True, "HardwareDecodingCodecs": codecs, "EnableDecodingColorDepth10Hevc": True, "EnableDecodingColorDepth10Vp9": True})
        said = "The graphics chip is on. Play something away from home to try it. If it won't play, press Put it back."
    elif do == "tone":
        conf["EnableTonemapping"] = True
        said = "HDR colours are on."
    else:
        conf.update({"HardwareDecodingCodecs": codecs, "EnableDecodingColorDepth10Hevc": True, "EnableDecodingColorDepth10Vp9": True})
        said = "The chip now opens every common video type. If something won't play, press Put it back."
    _jf("POST", "/System/Configuration/encoding", conf)
    _write("convert.json", notes)
    return said


def _jellyfin_card():
    port, internet = 8096, None
    try:
        for a in ((_addresses() or {}).get("addresses") or []) if _addresses else []:
            if a.get("kind") == "home":
                port = urllib.parse.urlparse(a["url"]).port or port
            elif a.get("kind") == "internet" and not internet:
                internet = a["url"]
    except Exception as _qe:  # noqa: BLE001 - the browser falls back to this page's own address
        _quiet.noted("keeper:_jellyfin_card", _qe)
    return {
        "title": "Rarely needed",
        "intro": "Things you set once and leave. They stay in Jellyfin, and each button opens the exact Jellyfin page.",
        "level": "off",
        "headline": "These stay in Jellyfin",
        "reason": "They are set once and left alone, and Jellyfin's own page is the safer place to change them. Sign in there as the admin.",
        "port": port,
        "internet": internet,
        "rows": [{"light": "off", "t": t, "s": s, "link": link} for t, s, link in JELLYFIN_PAGES],
    }



# --------------------------------------------------------------------------- the helper's side

# Speed batch 6 (F6): how fast Glowfin opens and starts videos on each screen, kept on Tower for 2 weeks
# (each TV and phone only remembered its own last opening). Shown on Server > Health > Speed.
SPEED_KEEP_DAYS = 14
_speed_lock = threading.Lock()


def note_speed(body, who=""):
    kind = str(body.get("kind") or "")
    if kind not in ("open", "play", "page", "wake"):
        return {"ok": False}
    try:
        ms = int(body.get("ms") or 0)
    except (TypeError, ValueError):
        return {"ok": False}
    if not 0 < ms < 300000:
        return {"ok": False}
    device = re.sub(r"[^\w .()'-]", "", str(body.get("device") or "A screen"))[:40] or "A screen"
    # A slow video start says where the time went ("the screen's speed 3.1 s, loading 1.2 s"), so it gets more room
    what = re.sub(r"[^\w .,:()'-]", "", str(body.get("what") or ""))[:220 if kind == "play" else 40]
    now = time.time()
    with _speed_lock:
        log_ = [x for x in _read("speed.json", []) if now - x.get("at", 0) < SPEED_KEEP_DAYS * 86400]
        log_.append({"at": now, "kind": kind, "ms": ms, "device": device, "what": what, "who": str(who)[:30]})
        _write("speed.json", log_[-3000:])
    return {"ok": True}


def _median(values):
    v = sorted(values)
    return v[len(v) // 2] if v else 0


def _speed_card():
    now = time.time()
    log_ = [x for x in _read("speed.json", []) if now - x.get("at", 0) < SPEED_KEEP_DAYS * 86400]
    # "wake": how long a sleeping Tower drive took to spin up once Play was pressed (only sent when it was asleep)
    words = {"open": "Opening Glowfin", "play": "Play to picture", "page": "Opening a page", "wake": "Waking a sleeping drive"}
    rows, slow = [], 0
    for kind in ("open", "play", "page", "wake"):
        mine = [x for x in log_ if x.get("kind") == kind]
        if not mine:
            continue
        devices = sorted({x.get("device") for x in mine})
        for d in devices:
            these = [x["ms"] for x in mine if x.get("device") == d]
            week = [x["ms"] for x in mine if x.get("device") == d and now - x["at"] < 7 * 86400]
            before = [x["ms"] for x in mine if x.get("device") == d and now - x["at"] >= 7 * 86400]
            mid = _median(week or these)
            limit = {"open": 5000, "play": 4000, "page": 2000, "wake": 10000}[kind]
            light = "warn" if mid > limit else "ok"
            if light == "warn":
                slow += 1
            change = ""
            if week and before:
                diff = _median(before) - _median(week)
                if abs(diff) >= 200:
                    change = f" · {abs(diff) / 1000:.1f} s {'quicker' if diff > 0 else 'slower'} than the week before"
            # Speed (Ben 2026-12-26): right after an update a TV runs slower until Android has prepared Glowfin
            latest = max((x for x in mine if x.get("device") == d), key=lambda x: x["at"]).get("what") or ""
            if kind == "open" and latest.startswith("unprepared"):
                change += " · Android has not prepared this version yet, so it runs slower for now"
            if kind == "open" and "plain updates" in latest:
                change += " · updates do not arrive prepared here"
            if kind == "play" and light == "warn":
                told = [x for x in mine if x.get("device") == d and x.get("what")]
                if told:
                    change += f" · the latest slow one: {max(told, key=lambda x: x['at'])['what']}"
            rows.append({"light": light, "t": f"{words[kind]} on {d}: {mid / 1000:.1f} s", "s": f"Middle of {len(week or these)} times this week, quickest {min(these) / 1000:.1f} s{change}", "acts": []})
    if not rows:
        return {"title": "Speed", "intro": "How fast Glowfin opens and starts videos on each screen.", "level": "off", "headline": "No timings yet", "reason": "Each TV and phone sends its timings after its next update.", "rows": []}
    return {
        "title": "Speed",
        "intro": "How fast Glowfin opens and starts videos on each screen, over the last two weeks.",
        "level": "warn" if slow else "ok",
        "headline": f"{slow} slower than it should be" if slow else "Everything opens quickly",
        "reason": "The middle time of the last week on each screen.",
        "rows": rows,
    }


# Glowfin (Ben 2026-12-08, W1 + W2): crashes and playback problems each TV, phone and browser sends by itself, kept
# 30 days and shown on Server > Health > Glowfin problems, so a problem is seen before anyone has to report it.
PROBLEM_KEEP_DAYS = 30
PROBLEM_KINDS = {
    "crash": "Glowfin crashed",
    "fail": "A video hit an error",
    "stuck": "The player got stuck",
    "fallback": "Switched to Tower's converted copy",
    "fixer": "A player check stepped in",
    "slow": "Slow to start",
    "hidden": "Something behind the scenes failed (Glowfin stayed open)",
}
_problem_lock = threading.Lock()


def _clean(value, limit):
    return re.sub(r"[^\w .,:;()'/%+#&!?=-]", "", str(value or ""))[:limit]


def note_problem(body, who=""):
    kind = str(body.get("kind") or "")
    if kind not in PROBLEM_KINDS:
        return {"ok": False}
    detail = str(body.get("detail") or "")
    # A crash keeps its first lines (what went wrong and where); everything else is one short line
    if kind == "crash":
        detail = "\n".join(_clean(x, 200) for x in detail.splitlines()[:12])[:1500]
    else:
        detail = _clean(detail, 300)
    row = {
        "at": time.time(),
        "kind": kind,
        "what": _clean(body.get("what"), 80),
        "detail": detail,
        "device": _clean(body.get("device") or "A screen", 40) or "A screen",
        "version": _clean(body.get("version"), 30),
        "who": str(who)[:30],
    }
    now = row["at"]
    with _problem_lock:
        log_ = [x for x in _read("problems.json", []) if now - x.get("at", 0) < PROBLEM_KEEP_DAYS * 86400]
        log_.append(row)
        _write("problems.json", log_[-2000:])
    return {"ok": True}


def problems_list(days=7):
    """Every problem of the last few days, newest first (for the card and for Claude's Fix list)"""
    now = time.time()
    return sorted(
        (x for x in _read("problems.json", []) if now - x.get("at", 0) < days * 86400),
        key=lambda x: -x.get("at", 0),
    )


def _apphealth_card():
    week = problems_list(7)
    now = time.time()
    plays = [x for x in _read("speed.json", []) if x.get("kind") == "play" and now - x.get("at", 0) < 7 * 86400]
    crashes = [x for x in week if x["kind"] == "crash"]
    fails = [x for x in week if x["kind"] in ("fail", "stuck")]
    rows = []
    # Plays that started, against plays that hit trouble, per screen
    for d in sorted({x.get("device") for x in plays} | {x.get("device") for x in week}):
        ok = sum(1 for x in plays if x.get("device") == d)
        bad = sum(1 for x in fails if x.get("device") == d)
        crash = sum(1 for x in crashes if x.get("device") == d)
        if not ok and not bad and not crash:
            continue
        share = f"{round(100 * ok / (ok + bad))}% of plays went smoothly" if ok + bad else "No plays this week"
        extra = f", {crash} crash{'es' if crash != 1 else ''}" if crash else ""
        light = "warn" if bad or crash else "ok"
        rows.append({"light": light, "t": f"{d}: {share}{extra}", "s": f"{ok} started, {bad} hit trouble this week (most then played another way)", "acts": []})
    for x in week[:15]:
        when = time.strftime("%a %-I:%M %p", time.localtime(x["at"]))
        what = f" · {x['what']}" if x.get("what") else ""
        first = (x.get("detail") or "").splitlines()[:2]
        rows.append({
            "light": "warn" if x["kind"] in ("crash", "fail", "stuck") else "off",
            "t": f"{PROBLEM_KINDS[x['kind']]}{what}",
            "s": f"{when} on {x['device']} (Glowfin {x.get('version') or '?'}) · " + " / ".join(first),
            "acts": [],
        })
    if not rows:
        return {"title": "Glowfin problems", "intro": "Crashes and playback problems each screen sends by itself.", "level": "ok", "headline": "No problems this week", "reason": "Each TV, phone and browser sends one after its next update.", "rows": []}
    bad_count = len(crashes) + len(fails)
    return {
        "title": "Glowfin problems",
        "intro": "Crashes and playback problems each screen sends by itself, over the last week.",
        "level": "warn" if bad_count else "ok",
        "headline": (f"{len(crashes)} crash{'es' if len(crashes) != 1 else ''} and {len(fails)} play{'s' if len(fails) != 1 else ''} with trouble this week") if bad_count else "Every play started this week",
        "reason": "Claude reads these too, so problems can be fixed before you mention them.",
        "rows": rows,
    }


CARDS = {"jobs": _jobs_card, "backup": _backup_card, "away": _away_card, "try": _try_card, "fixlist": _fix_card, "addons": _addons_card, "convert": _convert_card, "jellyfin": _jellyfin_card, "speed": _speed_card, "apphealth": _apphealth_card}


_EXTRA_DO = {}  # cards other modules add: name -> do(button id) -> message


def add_card(name, fn, do):
    """Lets another module add a card in the same shape (fn() -> card, do(button id) -> message)"""
    CARDS[name] = fn
    _EXTRA_DO[name] = do


def admin_route(method, path, read_json, token=None):
    """GET /api/admin/card/<name> and POST /api/admin/card/<name>/do. Returns (status, answer) or None."""
    if token:
        _admin["token"] = token
    parts = path.strip("/").split("/")
    if len(parts) < 4 or parts[:3] != ["api", "admin", "card"] or parts[3] not in CARDS:
        return None
    name = parts[3]
    try:
        if method == "GET" and len(parts) == 4:
            return 200, CARDS[name]()
        if method == "GET" and len(parts) == 5 and name == "fixlist" and parts[4] == "file":
            return 200, _fix_file()
        if method == "POST" and len(parts) == 5 and parts[4] == "do":
            do = str((read_json() or {}).get("do") or "")
            if name == "jobs" and do.startswith("run:"):
                return 200, {"message": _run_job(do[4:])}
            if name in ("backup", "away") and do == "now":
                return 200, {"message": _run_job(name)}
            if name == "backup" and do == "check":
                return 200, {"message": _run_job("copycheck")}
            if name == "addons" and (do in ("updateall", "restart") or do.startswith("update:")):
                return 200, {"message": _addons_do(do)}
            if name == "convert":
                return 200, {"message": _convert_do(do)}
            if name == "fixlist":
                return 200, {"message": _fix_do(do)}
            if name in _EXTRA_DO:
                try:
                    return 200, {"message": _EXTRA_DO[name](do)}
                except Exception as e:  # noqa: BLE001
                    return 502, {"message": _plain(e)}
            if name == "try" and do == "restart":
                return 200, {"message": _try_restart()}
            if name == "try" and do == "fresh":
                return 200, {"message": _try_fresh()}
            if name == "try" and do.split(":")[0] in ("works", "bad", "skip") and ":" in do:
                return 200, {"message": _try_mark(*do.split(":", 1))}
            return 400, {"message": "Glowfin didn't understand that button."}
    except CardError as e:
        return e.status, {"message": e.message}
    return None


def _speed_settings():
    """Speed batch 9 (I1, I2), done once: Jellyfin keeps far more of the library in memory (CacheSize, used after
    Jellyfin's next restart) and makes scrub pictures from key frames only, on the graphics chip when it has one.
    Remembered in speedset.json, so if Ben turns either back off on Jellyfin's pages it stays off."""
    if _read("speedset.json", {}).get("done") or not _jellyfin or not _admin.get("token"):
        return
    conf = _jf("GET", "/System/Configuration")
    if not isinstance(conf, dict) or "CacheSize" not in conf:
        return
    changed = []
    if int(conf.get("CacheSize") or 0) < CACHE_SIZE:
        conf["CacheSize"] = CACHE_SIZE
        changed.append("cache")
    trick = conf.get("TrickplayOptions")
    if isinstance(trick, dict):
        if not trick.get("EnableKeyFrameOnlyExtraction"):
            trick["EnableKeyFrameOnlyExtraction"] = True
            changed.append("keyframes")
        enc = _jf("GET", "/System/Configuration/encoding") or {}
        if str(enc.get("HardwareAccelerationType") or "none").lower() != "none" and not trick.get("EnableHwAcceleration"):
            trick["EnableHwAcceleration"] = True
            changed.append("chip")
    if changed:
        _jf("POST", "/System/Configuration", conf)
        log("Jellyfin speed settings set: " + ", ".join(changed))
    _write("speedset.json", {"done": True, "at": time.time(), "changed": changed})


CACHE_SIZE = 20000

# Ben 2026-12-17 (E3): Jellyfin's saved-spot rules are made for movies. Out of the box it saves no spot in the
# first 5% (the first ~70 s of an anime episode), counts anything past 90% as watched (2 minutes of story left in
# an episode with no ending song) and never saves a spot on videos under 5 minutes. Glowfin's players already
# count "stopped in the credits" as watched, so the end can be much later.
RESUME_MIN_PCT, RESUME_MAX_PCT, RESUME_MIN_SECONDS = 1, 97, 60


def _resume_settings():
    """E3, done once: Jellyfin saves a spot after 1%, counts watched at 97% and saves spots on videos over a minute.
    Remembered in resumeset.json, so a value Ben changes back on Jellyfin's pages stays as he set it."""
    if _read("resumeset.json", {}).get("done") or not _jellyfin or not _admin.get("token"):
        return
    conf = _jf("GET", "/System/Configuration")
    if not isinstance(conf, dict) or "MaxResumePct" not in conf:
        return
    changed = []
    for key, want, later in (("MinResumePct", RESUME_MIN_PCT, False), ("MaxResumePct", RESUME_MAX_PCT, True),
                             ("MinResumeDurationSeconds", RESUME_MIN_SECONDS, False)):
        now = int(conf.get(key) or 0)
        if (now < want) if later else (now > want):
            conf[key] = want
            changed.append(f"{key} {now} -> {want}")
    if changed:
        _jf("POST", "/System/Configuration", conf)
        log("Jellyfin saved-spot settings set: " + ", ".join(changed))
    _write("resumeset.json", {"done": True, "at": time.time(), "changed": changed})


def _nightly():
    time.sleep(300)
    done_day = None
    while True:
        try:
            _speed_settings()
        except CardError as _qe:
            _quiet.noted("keeper:_speed_settings", _qe)
        try:
            _resume_settings()
        except CardError as _qe:
            _quiet.noted("keeper:_resume_settings", _qe)
        now = time.localtime()
        if 5 <= now.tm_hour < 6 and done_day != now.tm_yday:
            done_day = now.tm_yday
            # Batch list 3 (K1): Sundays, the new copy is opened and read back once it's made
            for job_id in ("backup", "away") + (("copycheck",) if now.tm_wday == 6 else ()):
                if is_off("backup") and job_id in ("backup", "copycheck"):
                    continue
                try:
                    _run_job(job_id)
                except CardError as _qe:
                    _quiet.noted("keeper:_nightly", _qe)
                time.sleep(120)
        time.sleep(600)


def start(addresses=None, docker=None, jellyfin=None):
    """Called once by the helper when it starts. addresses() lists Tower's addresses; docker(method, path) asks Docker;
    jellyfin(method, path, token, body) asks Jellyfin."""
    global _dir, _addresses, _docker, _jellyfin
    _dir = _pick_dir()
    _addresses, _docker, _jellyfin = addresses, docker, jellyfin
    if not _dir:
        log("no folder to save notes in, so the jobs list forgets when Tower restarts")
    job("backup", "Make the nightly safety copy", "Every night between 5 and 6 AM", run=_backup_job)
    job("away", "Check Glowfin can be reached from outside", "Every night between 5 and 6 AM", run=away_check)
    job("copycheck", "Open the newest safety copy and check it", "Sundays after the safety copy", run=copy_check)
    threading.Thread(target=_nightly, name="keeper-nightly", daemon=True).start()
    log(f"ready (notes in {_dir})")
