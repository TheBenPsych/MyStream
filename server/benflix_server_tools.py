"""
Benflix Server page tools (admin only). The Benflix helper on Tower (port 8097) loads this file, so the
Server page in Benflix can show and fix things that Jellyfin alone can't see:

- How long Tower has been on, and how hard it's working (processor, memory, graphics chip)
- Which apps (Docker containers) are running, and a Restart button for a stuck one
- What Sonarr and Radarr are downloading, which downloads are stuck, and buttons to fix them
- "Search for missing episodes" (Sonarr) and "Find a better copy" (Radarr)
- The track tidy tool (benflix-fix-tracks.py) with Preview, Fix and Undo

Settings come from environment variables written by benflix-games-helper-setup.sh:
SONARR_URL, SONARR_KEY, RADARR_URL, RADARR_KEY. Only uses the Python standard library.
"""

import http.client
import json
import os
import re
import socket
import subprocess
import sys
import threading
import time
import urllib.error
import urllib.parse
import urllib.request

try:  # Batch list 4 (M1): small problems are noted (log + Server > Health) instead of vanishing
    import benflix_quiet as _quiet
except ImportError:  # the setup command hasn't copied it to Tower yet

    class _quiet:  # noqa: N801
        noted = staticmethod(lambda where, err=None: None)

DOCKER_SOCK = "/var/run/docker.sock"
MEDIA = "/media"  # Homelab/Media on the server
TRACKS_SCRIPT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "benflix-fix-tracks.py")
TRACK_LOGS = "/tracks"  # appdata/benflix-tracks on the server: reports and undo files
CACHE_SECONDS = 20
HEALTH = None  # benflix_health.summary, set by the helper: {"level", "headline"} for the Server page's Health dot
SKIP_MEDIA_FOLDERS = {"downloads", "incomplete", "trailers", "torrents"}

ARRS = {
    "sonarr": (os.environ.get("SONARR_URL", "").rstrip("/"), os.environ.get("SONARR_KEY", "")),
    "radarr": (os.environ.get("RADARR_URL", "").rstrip("/"), os.environ.get("RADARR_KEY", "")),
}

# Friendly names for apps, in the order they show (anything else shows after these, by its own name)
APP_NAMES = (
    ("jellyfin", "Jellyfin"),
    ("jellyseerr", "Seerr"),
    ("overseerr", "Seerr"),
    ("seerr", "Seerr"),
    ("sonarr", "Sonarr (shows)"),
    ("radarr", "Radarr (movies)"),
    ("qbittorrent", "qBittorrent"),
    ("prowlarr", "Prowlarr"),
    ("bazarr", "Bazarr"),
    ("trailarr", "Trailarr"),
    ("harbor-manga-engine", "Angler's manga engine"),
    ("harbor", "Angler"),  # the app's old name, which its container keeps
    ("romm", "Games library (RomM)"),
    ("glowfin-stream-players", "Game streaming's download (never runs)"),
    ("glowfin-stream", "Game streaming"),
    ("wolfpulse", "Game streaming's sound"),
    ("mariadb", "Games database"),
    ("benflix-games", "Glowfin helper"),
)
SELF = "benflix-games"  # Restarting the helper from itself would cut off its own answer

_lock = threading.Lock()
_cache = {"at": 0.0, "data": None}
_tracks = {"running": False, "mode": None, "folder": None, "lines": [], "started": None, "finished": None, "result": None}


class ToolError(Exception):
    def __init__(self, status, message):
        super().__init__(message)
        self.status = status
        self.message = message


# ---------------------------------------------------------------------------
# Tower: up since, how busy
# ---------------------------------------------------------------------------


def _cpu_times():
    with open("/proc/stat") as f:
        vals = [int(v) for v in f.readline().split()[1:9]]
    return vals[3] + vals[4], sum(vals)


def cpu_busy():
    """Processor use in % over half a second"""
    try:
        idle1, total1 = _cpu_times()
        time.sleep(0.5)
        idle2, total2 = _cpu_times()
        total = total2 - total1
        return round(100 * (1 - (idle2 - idle1) / total)) if total > 0 else 0
    except (OSError, ValueError, IndexError):
        return None


def memory_busy():
    try:
        info = {}
        with open("/proc/meminfo") as f:
            for line in f:
                k, v = line.split(":", 1)
                info[k] = int(v.split()[0])
        return round(100 * (1 - info["MemAvailable"] / info["MemTotal"]))
    except (OSError, ValueError, KeyError, ZeroDivisionError):
        return None


def gpu_busy():
    """Intel graphics chip: how fast it's running compared to its top speed (a good sign of how busy it is)"""
    try:
        for card in sorted(os.listdir("/sys/class/drm")):
            base = os.path.join("/sys/class/drm", card)
            act, top = os.path.join(base, "gt_act_freq_mhz"), os.path.join(base, "gt_RP0_freq_mhz")
            if os.path.isfile(act) and os.path.isfile(top):
                with open(act) as a, open(top) as t:
                    now, most = int(a.read().strip()), int(t.read().strip())
                return round(100 * now / most) if most > 0 else None
    except (OSError, ValueError) as _qe:
        _quiet.noted("tools:gpu_busy", _qe)
    return None


def disks():
    """Free space where the movies and shows live, straight from Tower (instant, unlike Jellyfin's check)"""
    try:
        st = os.statvfs(MEDIA)
    except OSError:
        return []
    total, free = st.f_blocks * st.f_frsize, st.f_bavail * st.f_frsize
    if total <= 0:
        return []
    return [{"name": "Movies and shows", "used": total - free, "free": free}]


# Drive health (Idea Box 24): Scrutiny reads each drive's own health report (SMART) and spots the warning signs
# of a drive that's about to fail. The setup command finds the Scrutiny app and saves its address.
_drives_cache = {"at": 0.0, "data": None}
DRIVES_SECONDS = 600


def _drive_words(status):
    """Scrutiny's status number in plain words (0 is healthy)"""
    if not status:
        return "Healthy"
    if status & 1:
        return "Failing: the drive says it's going wrong"
    return "Warning signs: back up anything you can't download again"


def drives(fresh=False):
    """Each drive's health from Scrutiny, worst first. {"set_up": False} when Scrutiny isn't connected."""
    url = os.environ.get("SCRUTINY_URL", "").rstrip("/")
    if not url:
        return {"set_up": False, "drives": []}
    with _lock:
        if not fresh and _drives_cache["data"] is not None and time.time() - _drives_cache["at"] < DRIVES_SECONDS:
            return _drives_cache["data"]
    try:
        with urllib.request.urlopen(url + "/api/summary", timeout=15) as r:
            summary = (json.loads(r.read()).get("data") or {}).get("summary") or {}
    except (OSError, ValueError, urllib.error.URLError):
        raise ToolError(502, "Couldn't reach Scrutiny (the drive health app). Is it running?")
    out = []
    for one in summary.values():
        dev = one.get("device") or {}
        smart = one.get("smart") or {}
        status = int(dev.get("device_status") or 0)
        size = int(dev.get("capacity") or 0)
        name = " ".join(x for x in (dev.get("label") or "", dev.get("model_name") or "") if x).strip()
        out.append(
            {
                "name": name or dev.get("device_name") or "Drive",
                "where": "/dev/" + dev["device_name"] if dev.get("device_name") else "",
                "size": size,
                "ok": status == 0,
                "words": _drive_words(status),
                "temp": smart.get("temp"),
                "hours": smart.get("power_on_hours"),
                "checked": smart.get("collector_date") or "",
            }
        )
    out.sort(key=lambda d: (d["ok"], d["name"].lower()))
    data = {"set_up": True, "drives": out, "link": url}
    with _lock:
        _drives_cache.update(at=time.time(), data=data)
    return data


def up_seconds():
    try:
        with open("/proc/uptime") as f:
            return int(float(f.read().split()[0]))
    except (OSError, ValueError, IndexError):
        return None


# ---------------------------------------------------------------------------
# Apps (Docker containers)
# ---------------------------------------------------------------------------


def _docker(method, path, timeout=30):
    if not os.path.exists(DOCKER_SOCK):
        raise ToolError(503, "The helper can't see your apps yet. Run the Glowfin setup command on the server again.")
    conn = http.client.HTTPConnection("localhost", timeout=timeout)
    sock = socket.socket(socket.AF_UNIX, socket.SOCK_STREAM)
    sock.settimeout(timeout)
    try:
        sock.connect(DOCKER_SOCK)
        conn.sock = sock
        conn.request(method, path)
        r = conn.getresponse()
        body = r.read()
    except OSError:
        raise ToolError(502, "Couldn't talk to Docker on the server.")
    finally:
        conn.close()
    if r.status >= 400:
        raise ToolError(502, f"Docker answered with an error ({r.status}).")
    return json.loads(body) if body else None


def _app_rank(low):
    for i, (key, _) in enumerate(APP_NAMES):
        if key in low:
            return i
    return len(APP_NAMES)


def _nice_name(name):
    low = name.lower()
    for key, nice in APP_NAMES:
        if key in low:
            return nice
    return name


# Exit codes Docker gives an app that was stopped on purpose: 0 (stopped cleanly), 143 (asked to stop) and
# 137 (made to stop after it didn't in time, unless it ran out of memory)
STOPPED_CODES = (0, 137, 143)


def _exit_code(status):
    m = re.search(r"Exited \((-?\d+)\)", status or "")
    return int(m.group(1)) if m else None


def _out_of_memory(container_id):
    if not container_id:
        return False
    try:
        info = _docker("GET", f"/containers/{urllib.parse.quote(container_id)}/json", timeout=10) or {}
        return bool((info.get("State") or {}).get("OOMKilled"))
    except ToolError:
        return False


def _problem(state, status, code, oom):
    """True when an app needs a look: keeps restarting, not answering, or stopped by itself with an error"""
    if state == "running":
        return "unhealthy" in (status or "")
    if state in ("restarting", "dead"):
        return True
    if state == "exited":
        return oom or (code is not None and code not in STOPPED_CODES)
    return False  # paused, created (never started) and the like were left that way on purpose


def _plain_status(state, status, code=None, oom=False):
    status = status or ""
    if state == "running":
        if "unhealthy" in status:
            return "Running, but not answering properly"
        m = re.match(r"Up (.+?)(?: \(.*\))?$", status)
        return f"Running for {m.group(1)}" if m else "Running"
    if state == "restarting":
        return "Keeps restarting (something is wrong)"
    if state == "paused":
        return "Paused"
    if state == "created":
        return "Never started"
    if state == "dead":
        return "Broken (Docker couldn't stop it properly)"
    m = re.search(r"Exited \((-?\d+)\) (.+)", status)
    when = f" {m.group(2)}" if m else ""
    if oom:
        return f"Ran out of memory and stopped{when}"
    if code is not None and code not in STOPPED_CODES:
        return f"Stopped by itself with an error{when}"
    return f"Stopped{when}"


# Docker's "unhealthy" comes from a little self-test baked into some app images (slskd, some Sonarr builds). That
# self-test often fails while the app itself is fine (a changed port, web sign-in turned on, a tool missing inside the
# image, a network change), which made the Server page cry wolf. So before calling an app broken, the helper knocks on
# the app's door itself. If the app answers, it's working, whatever Docker's self-test says.
KNOWN_ADDRESSES = {
    "sonarr": lambda: [ARRS["sonarr"][0] + "/ping"] if ARRS["sonarr"][0] else [],
    "radarr": lambda: [ARRS["radarr"][0] + "/ping"] if ARRS["radarr"][0] else [],
    "harbor": lambda: [_harbor_where()[0] + "/api/v1/health"] if _harbor_where()[0] else [],
    "slskd": lambda: [os.environ.get("SLSKD_URL", "").rstrip("/") + "/health"] if os.environ.get("SLSKD_URL") else [],
    "lidarr": lambda: [os.environ.get("LIDARR_URL", "").rstrip("/") + "/ping"] if os.environ.get("LIDARR_URL") else [],
}
CHECK_SECONDS = 4


def _http_answers(url):
    """True when something answers at this web address at all (even "sign in first" counts: the app is awake)"""
    try:
        with urllib.request.urlopen(urllib.request.Request(url, headers={"Accept": "*/*"}), timeout=CHECK_SECONDS):
            return True
    except urllib.error.HTTPError as e:
        return e.code < 500
    except (urllib.error.URLError, OSError, ValueError):
        return False


def _port_open(host, port):
    try:
        with socket.create_connection((host, int(port)), timeout=CHECK_SECONDS):
            return True
    except (OSError, ValueError):
        return False


def _app_doors(c, info):
    """Web addresses the helper (on Tower's own network) can try for this app, best first"""
    low = ((c.get("Names") or ["/?"])[0]).lower()
    urls = []
    for key, known in KNOWN_ADDRESSES.items():
        if key in low:
            urls += known()
    ports = set()
    for p in c.get("Ports") or []:
        if p.get("PublicPort") and p.get("Type", "tcp") == "tcp":
            ports.add(("127.0.0.1", p["PublicPort"]))
    exposed = [k.split("/")[0] for k in ((info.get("Config") or {}).get("ExposedPorts") or {}) if k.endswith("/tcp")]
    nets = (info.get("NetworkSettings") or {}).get("Networks") or {}
    mode = ((info.get("HostConfig") or {}).get("NetworkMode") or "").lower()
    for port in exposed:
        if mode == "host":
            ports.add(("127.0.0.1", port))
        for net in nets.values():
            if net.get("IPAddress"):
                ports.add((net["IPAddress"], port))
    for host, port in sorted(ports, key=lambda hp: (hp[0] != "127.0.0.1", str(hp[1]))):
        urls.append(f"http://{host}:{port}/")
    return urls, ports


def _health_note(info):
    """The last thing Docker's self-test said, in short, for when the app really doesn't answer"""
    log = ((info.get("State") or {}).get("Health") or {}).get("Log") or []
    text = " ".join(((log[-1] if log else {}).get("Output") or "").split())
    return text[:140]


def _second_opinion(c):
    """(answers, note). answers is True when the app answers the helper, so Docker's "unhealthy" was a false alarm."""
    try:
        info = _docker("GET", f"/containers/{urllib.parse.quote(c.get('Id') or '')}/json", timeout=10) or {}
    except ToolError:
        return None, ""
    urls, ports = _app_doors(c, info)
    for url in urls[:6]:
        if _http_answers(url):
            return True, ""
    # Apps that don't speak web (like a database) still count as awake when their port takes a call
    for host, port in list(ports)[:4]:
        if _port_open(host, port):
            return True, ""
    return (False if urls or ports else None), _health_note(info)


def apps():
    containers = _docker("GET", "/containers/json?all=1")
    # Ask the apps Docker calls "unhealthy" ourselves, all at once so the page doesn't wait long
    opinions = {}
    sick = [c for c in containers or [] if c.get("State") == "running" and "unhealthy" in (c.get("Status") or "")]

    def ask(c):
        opinions[c.get("Id")] = _second_opinion(c)

    threads = [threading.Thread(target=ask, args=(c,), daemon=True) for c in sick]
    for t in threads:
        t.start()
    for t in threads:
        t.join(CHECK_SECONDS * 4)
    out = []
    for c in containers or []:
        name = (c.get("Names") or ["/?"])[0].lstrip("/")
        state = c.get("State") or ""
        status = c.get("Status") or ""
        answers, note = opinions.get(c.get("Id"), (None, ""))
        if answers:
            # It answers the helper, so it's working. Drop Docker's false "unhealthy" from what Benflix shows.
            status = re.sub(r"\s*\((?:unhealthy|health: starting)\)", "", status)
        code = _exit_code(status) if state == "exited" else None
        # 137 can also mean it ran out of memory, which is worth knowing about
        oom = code == 137 and _out_of_memory(c.get("Id"))
        problem = _problem(state, status, code, oom)
        out.append(
            {
                "name": name,
                "nice": _nice_name(name),
                "running": state == "running",
                "ok": state == "running" and "unhealthy" not in status,
                # Needs a look (red). An app stopped on purpose isn't a problem, it just shows as Stopped (grey).
                "problem": problem,
                "state": state,
                "exit_code": code,
                "status": _plain_status(state, status, code, oom) + (f" ({note})" if problem and state == "running" and note else ""),
                "restartable": name.lower() != SELF,
            }
        )
    out.sort(key=lambda a: (_app_rank(a["name"].lower()), a["nice"].lower()))
    return out


def restart_app(name):
    known = {a["name"]: a for a in apps()}
    app = known.get(name)
    if app is None:
        raise ToolError(404, "That app isn't on the server.")
    if not app["restartable"]:
        raise ToolError(400, "The Glowfin helper can't restart itself. Restart it in Unraid's Docker tab.")
    _docker("POST", f"/containers/{urllib.parse.quote(name)}/restart?t=15", timeout=90)
    _forget()
    return {"message": f"{app['nice']} restarted. Give it a minute to wake up."}


# ---------------------------------------------------------------------------
# Sonarr and Radarr
# ---------------------------------------------------------------------------


# ---------------------------------------------------------------------------
# The Harbor link (fixer pick 2, "Connect Glowfin to Harbor"). Harbor answers in Radarr's, Sonarr's and Lidarr's own
# language at /radarr, /sonarr and /lidarr. Once an app is switched over to Harbor (fixer pick 3, done on Harbor's
# switch-over page, one app at a time), Harbor's link answer says so and every fixer here talks to Harbor instead,
# with the key Harbor made for Glowfin. Before that, everything keeps using the old app, exactly as today.
# ---------------------------------------------------------------------------

LINK_SECONDS = 300
_link = {"at": 0.0, "apps": {}}


def harbor_link(fresh=False):
    """Harbor's link answer: {"radarr": {"by": "old"|"harbor", "path", "key", "note"}, ...}; {} when Harbor isn't there."""
    if not fresh and time.time() - _link["at"] < LINK_SECONDS:
        return _link["apps"]
    try:
        apps = (_harbor_call("GET", "/harbor/link", timeout=15) or {}).get("apps") or {}
    except ToolError:
        apps = _link["apps"] if time.time() - _link["at"] < 3600 else {}
    _link.update(at=time.time(), apps=apps)
    _follow_lidarr(apps)
    return apps


def _harbor_side(app):
    """(url, key) of Harbor's look-alike for an app, or (None, None)."""
    a = (harbor_link() or {}).get(app) or {}
    base, _ = _harbor_where()
    if not base or not a.get("path") or not a.get("key"):
        return None, None
    return base + a["path"], a["key"]


def arr_target(app):
    """Where the fixers send an app's calls: Harbor once the app is switched over, else the old app."""
    a = (harbor_link() or {}).get(app) or {}
    if a.get("by") == "harbor":
        url, key = _harbor_side(app)
        if url:
            return url, key, "Angler"
    url, key = ARRS.get(app, ("", ""))
    return url, key, "Sonarr" if app == "sonarr" else "Radarr"


def _follow_lidarr(apps):
    """benflix_music keeps Lidarr's address in two module values; point them at Harbor after Lidarr's switch."""
    try:
        import benflix_music as music
    except Exception:
        return
    if not hasattr(music, "_LIDARR_OLD"):
        music._LIDARR_OLD = (music.LIDARR_URL, music.LIDARR_KEY, music.LIDARR_MUSIC)
    a = (apps or {}).get("lidarr") or {}
    base, _ = _harbor_where()
    if a.get("by") == "harbor" and base and a.get("path") and a.get("key"):
        # Harbor's own music folder is read from it (its root folder), not the old Lidarr's
        music.lidarr_moved(base + a["path"], a["key"], "")
    else:
        music.lidarr_moved(*music._LIDARR_OLD)


# The calls the fixers make that only read, tried on Harbor (the changing ones are in _LINK_WRITE_TESTS). name -> path builder.
_LINK_TESTS = {
    "radarr": [
        ("Is it there", lambda s: "/api/v3/system/status"),
        ("All movies", lambda s: "/api/v3/movie"),
        ("One movie by TMDB number", lambda s: f"/api/v3/movie?tmdbId={s.get('tmdb') or 603}"),
        ("One movie's page", lambda s: f"/api/v3/movie/{s.get('movie') or 1}"),
        ("A movie's history", lambda s: f"/api/v3/history/movie?movieId={s.get('movie') or 1}"),
        ("Look up a new movie", lambda s: "/api/v3/movie/lookup/tmdb?tmdbId=603"),
        ("Downloads list", lambda s: "/api/v3/queue?page=1&pageSize=20"),
        ("A movie's downloads", lambda s: f"/api/v3/queue/details?movieId={s.get('movie') or 1}&includeMovie=true"),
        ("Folders", lambda s: "/api/v3/rootfolder"),
        ("Quality profiles", lambda s: "/api/v3/qualityprofile"),
        ("Skipped groups list", lambda s: "/api/v3/releaseprofile"),
        ("Download apps", lambda s: "/api/v3/downloadclient"),
    ],
    "sonarr": [
        ("Is it there", lambda s: "/api/v3/system/status"),
        ("All shows", lambda s: "/api/v3/series"),
        ("One show by TVDB number", lambda s: f"/api/v3/series?tvdbId={s.get('tvdb') or 81189}"),
        ("A show's episodes", lambda s: f"/api/v3/episode?seriesId={s.get('series') or 1}"),
        ("A show's files", lambda s: f"/api/v3/episodefile?seriesId={s.get('series') or 1}"),
        ("A season's history", lambda s: f"/api/v3/history/series?seriesId={s.get('series') or 1}&seasonNumber=1"),
        ("Downloads list", lambda s: "/api/v3/queue?page=1&pageSize=20"),
        ("A show's downloads", lambda s: f"/api/v3/queue/details?seriesId={s.get('series') or 1}&includeSeries=true&includeEpisode=true"),
        ("File names", lambda s: "/api/v3/config/naming"),
        ("Skipped groups list", lambda s: "/api/v3/releaseprofile"),
        ("Download apps", lambda s: "/api/v3/downloadclient"),
    ],
    "lidarr": [
        ("Is it there", lambda s: "/api/v1/system/status"),
        ("All artists", lambda s: "/api/v1/artist"),
        ("An artist's albums", lambda s: f"/api/v1/album?artistId={s.get('artist') or 1}"),
        ("An artist's songs", lambda s: f"/api/v1/track?artistId={s.get('artist') or 1}"),
        ("An artist's song files", lambda s: f"/api/v1/trackfile?artistId={s.get('artist') or 1}"),
        ("An artist's history", lambda s: f"/api/v1/history/artist?artistId={s.get('artist') or 1}"),
        ("Downloads list", lambda s: "/api/v1/queue?page=1&pageSize=20"),
        ("Quality profiles", lambda s: "/api/v1/qualityprofile"),
        ("Album kinds", lambda s: "/api/v1/metadataprofile"),
        ("Folders", lambda s: "/api/v1/rootfolder"),
        ("File names", lambda s: "/api/v1/config/naming"),
        ("Song tags", lambda s: "/api/v1/config/metadataProvider"),
        ("Search sites", lambda s: "/api/v1/indexer"),
        ("Download apps", lambda s: "/api/v1/downloadclient"),
    ],
}


# Gap check S4 (Ben 2026-12-17): the calls that CHANGE something, tried in a way that changes nothing (empty
# lists, or number 0 that no title has). Any answer that isn't "no such address", "method not allowed",
# "not built" or a crash means Harbor knows the call. name -> (method, path, body).
_LINK_WRITE_TESTS = {
    "radarr": [
        ("Search again", "POST", "/api/v3/command", {"name": "MoviesSearch", "movieIds": []}),
        ("Sort a finished download", "POST", "/api/v3/command", {"name": "ManualImport", "files": [], "importMode": "auto"}),
        ("Mark a bad copy", "POST", "/api/v3/history/failed/0", None),
        ("Remove a file", "DELETE", "/api/v3/moviefile/0", None),
        ("Remove a download", "DELETE", "/api/v3/queue/0?removeFromClient=false&blocklist=false", None),
    ],
    "sonarr": [
        ("Search again", "POST", "/api/v3/command", {"name": "EpisodeSearch", "episodeIds": []}),
        ("Sort a finished download", "POST", "/api/v3/command", {"name": "ManualImport", "files": [], "importMode": "auto"}),
        ("Files of a finished download", "GET", "/api/v3/manualimport?downloadId=none&seriesId=0&filterExistingFiles=true", None),
        ("Watch or stop watching episodes", "PUT", "/api/v3/episode/monitor", {"episodeIds": [], "monitored": True}),
        ("Mark a bad copy", "POST", "/api/v3/history/failed/0", None),
        ("Remove a file", "DELETE", "/api/v3/episodefile/0", None),
        ("Remove a download", "DELETE", "/api/v3/queue/0?removeFromClient=false&blocklist=false", None),
    ],
}


def _try_write(url, key, method, body, timeout=30):
    """True when the app knows the call. 404 for number 0, or a 400 for an empty list, still means it does."""
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(url, data=data, method=method, headers={"X-Api-Key": key, "Content-Type": "application/json", "Accept": "application/json"})
    try:
        with urllib.request.urlopen(req, timeout=timeout):
            return True, ""
    except urllib.error.HTTPError as e:
        if e.code in (400, 404, 409, 422):
            try:
                text = e.read(2000).decode("utf-8", "replace").lower()
            except Exception:  # noqa: BLE001
                text = ""
            # a bare 404 page for an address nobody answers is not "no such movie"
            if e.code == 404 and "404 page not found" in text:
                return False, "no such call"
            return True, ""
        return False, f"answered {e.code}"
    except (urllib.error.URLError, OSError):
        return False, "no answer"


def _try_get(url, key, timeout=20):
    req = urllib.request.Request(url, headers={"X-Api-Key": key, "Accept": "application/json"})
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            raw = r.read()
            return True, json.loads(raw) if raw else None, ""
    except urllib.error.HTTPError as e:
        return False, None, f"answered {e.code}"
    except (urllib.error.URLError, OSError):
        return False, None, "no answer"
    except ValueError:
        return False, None, "answer wasn't readable"


def link_test():
    """Tries every call the fixers make on Harbor's Radarr, Sonarr and Lidarr addresses. Changes nothing."""
    apps = harbor_link(fresh=True)
    if not apps:
        raise ToolError(503, "Angler isn't linked yet.")
    out = {}
    for app, tests in _LINK_TESTS.items():
        a = apps.get(app) or {}
        url, key = _harbor_side(app)
        row = {"by": a.get("by") or "old", "checks": [], "ok": False, "note": a.get("note") or ""}
        if not url:
            row["note"] = row["note"] or "Angler hasn't handed Glowfin a key for this yet."
            out[app] = row
            continue
        seeds = {}
        ok, first, _ = _try_get(url + ("/api/v3/movie" if app == "radarr" else "/api/v3/series" if app == "sonarr" else "/api/v1/artist"), key, 60)
        if ok and isinstance(first, list) and first:
            f = first[0]
            seeds = {"movie": f.get("id"), "series": f.get("id"), "artist": f.get("id"), "tmdb": f.get("tmdbId"), "tvdb": f.get("tvdbId")}
        good = 0
        for name, path in tests:
            ok, _, why = _try_get(url + path(seeds), key, 60)
            good += 1 if ok else 0
            row["checks"].append({"app": app, "name": name, "ok": ok, "note": why})
        writes = _LINK_WRITE_TESTS.get(app) or []
        for name, method, path, body in writes:
            ok, why = _try_write(url + path, key, method, body)
            good += 1 if ok else 0
            row["checks"].append({"app": app, "name": name, "ok": ok, "note": why})
        row["ok"] = good == len(tests) + len(writes)
        out[app] = row
    return {"apps": out, "ran": time.strftime("%Y-%m-%dT%H:%M:%S%z")}


def arr_ready(app):
    url, key, _ = arr_target(app)
    return bool(url and key)


def _arr(app, method, path, body=None, timeout=20):
    url, key, nice = arr_target(app)
    if not (url and key):
        raise ToolError(503, f"{nice} isn't connected to the helper yet. Run the Glowfin setup command on the server again.")
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(
        url + path,
        data=data,
        method=method,
        headers={"X-Api-Key": key, "Content-Type": "application/json", "Accept": "application/json"},
    )
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            raw = r.read()
            return json.loads(raw) if raw else None
    except urllib.error.HTTPError as e:
        if e.code in (401, 403):
            if nice == "Angler":
                _link["at"] = 0.0  # Harbor may have a new key: ask again next time
                raise ToolError(502, "Angler didn't accept Glowfin's key. It fixes itself within a few minutes.")
            raise ToolError(502, f"{nice} didn't accept the helper's key. Run the Glowfin setup command again.")
        raise ToolError(502, f"{nice} answered with an error ({e.code}).")
    except (urllib.error.URLError, OSError):
        raise ToolError(502, f"Couldn't reach {nice}. Check it's running.")


def _time_left(text):
    """"01:02:03" or "1.02:03:04" -> "about 1 hour" """
    if not text:
        return None
    m = re.match(r"(?:(\d+)\.)?(\d+):(\d+):(\d+)", text)
    if not m:
        return None
    days, hours, minutes = int(m.group(1) or 0), int(m.group(2)), int(m.group(3))
    total = days * 24 * 60 + hours * 60 + minutes
    if total < 1:
        return "less than a minute left"
    if total < 60:
        return f"{total} min left"
    if total < 48 * 60:
        h = round(total / 60)
        return f"about {h} hour{'s' if h != 1 else ''} left"
    return f"about {round(total / 1440)} days left"


def _plain_why(message, state, status):
    m = (message or "").lower()
    if "stalled" in m or status == "warning" and not m:
        return "Stalled: nobody is sharing it right now"
    if "no files found are eligible" in m or "no video files" in m:
        return "The download has no video file that can be used"
    if "sample" in m:
        return "It's only a short sample, not the real thing"
    if "not an upgrade" in m:
        return "It's not better than the copy you already have"
    if "unable to determine if file is a sample" in m:
        return "Couldn't check the file, it may be broken"
    if "manual import required" in m or "matched to series by id" in m or "was not found in the grabbed" in m:
        return "Downloaded, but couldn't be matched to the right episode or movie"
    if state in ("importblocked", "importpending") and message:
        return "Downloaded, but couldn't be added to the library: " + message
    if state in ("failedpending", "failed") or status == "failed":
        return "The download failed" + (": " + message if message else "")
    return message


def _download(app, r):
    size = r.get("size") or 0
    left = r.get("sizeleft") or 0
    pct = int(round(100 * (size - left) / size)) if size else 0
    series, season = None, None
    if app == "sonarr":
        series = (r.get("series") or {}).get("title")
        ep = r.get("episode") or {}
        season = ep.get("seasonNumber") if ep else r.get("seasonNumber")
        if series and ep:
            title = f"{series} S{ep.get('seasonNumber', 0):02d}E{ep.get('episodeNumber', 0):02d}"
        else:
            title = series or r.get("title") or "Unknown"
    else:
        movie = r.get("movie") or {}
        title = f"{movie['title']} ({movie.get('year')})" if movie.get("title") else (r.get("title") or "Unknown")
    state = (r.get("trackedDownloadState") or "").lower()
    tracked = (r.get("trackedDownloadStatus") or "").lower()
    status = (r.get("status") or "").lower()
    messages = [m for sm in r.get("statusMessages") or [] for m in sm.get("messages") or []]
    message = r.get("errorMessage") or (messages[0] if messages else None)
    stuck = (
        tracked in ("warning", "error")
        or state in ("importblocked", "importfailed", "failedpending", "failed")
        or status in ("failed", "warning")
    )
    return {
        "app": app,
        "id": r.get("id"),
        "title": title,
        "pct": pct,
        "left": None if stuck else _time_left(r.get("timeleft")),
        "stuck": stuck,
        "paused": status == "paused",
        "queued": status in ("queued", "delay"),
        "why": _plain_why(message, state, status) if stuck else None,
        # A season pack is one download with a row per episode; these let the rows be shown as one
        "download_id": r.get("downloadId"),
        "series": series,
        "season": season,
        "episodes": 1,
        "pack": False,
    }


def _group_packs(rows):
    """Sonarr lists a season pack once per episode. Shows it once: "Show – Season 2 (10 episodes)"."""
    out, groups = [], {}
    for d in rows:
        key = d.get("download_id")
        if not key:
            out.append(d)
            continue
        if key not in groups:
            groups[key] = []
            out.append(key)
        groups[key].append(d)
    result = []
    for item in out:
        if not isinstance(item, str):
            result.append(item)
            continue
        rows = groups[item]
        if len(rows) == 1:
            result.append(rows[0])
            continue
        first = dict(rows[0])
        seasons = sorted({r["season"] for r in rows if r.get("season") is not None})
        show = first.get("series") or "Unknown"
        if len(seasons) == 1:
            first["title"] = f"{show} – Season {seasons[0]} ({len(rows)} episodes)"
        else:
            first["title"] = f"{show} – {len(rows)} episodes"
        stuck = [r for r in rows if r["stuck"]]
        first["stuck"] = bool(stuck)
        first["why"] = stuck[0]["why"] if stuck else None
        first["left"] = None if stuck else next((r["left"] for r in rows if r.get("left")), None)
        first["pct"] = min(r["pct"] for r in rows)
        first["paused"] = all(r["paused"] for r in rows)
        first["queued"] = all(r["queued"] for r in rows)
        first["episodes"] = len(rows)
        first["pack"] = True
        result.append(first)
    return result


def downloads():
    out, problems = [], []
    for app in ("sonarr", "radarr"):
        if not arr_ready(app):
            continue
        extra = "includeSeries=true&includeEpisode=true" if app == "sonarr" else "includeMovie=true"
        try:
            page = _arr(app, "GET", f"/api/v3/queue?page=1&pageSize=100&{extra}") or {}
            rows = [_download(app, r) for r in page.get("records") or []]
            out.extend(_group_packs(rows) if app == "sonarr" else rows)
        except ToolError as e:
            problems.append(e.message)
    out.sort(key=lambda d: (not d["stuck"], d["queued"], -d["pct"]))
    return out, problems


def _queue_rows(app):
    return (_arr(app, "GET", "/api/v3/queue?page=1&pageSize=500") or {}).get("records") or []


def _replace_download(app, queue_id, nice):
    """"Get a different copy" (Ben 2026-12-04: pressing it on a stalled Focus (2015) did nothing).
    Takes the download out of Radarr/Sonarr and qBittorrent, blocklists that release, and starts a search
    for another copy. Each step is checked: when Radarr/Sonarr leaves the torrent behind, it's taken out of
    qBittorrent directly, and the search is started here because Radarr/Sonarr only search again on their own
    when their "Redownload failed" setting is on."""
    rows = _queue_rows(app)
    mine = next((r for r in rows if r.get("id") == queue_id), None)
    if not mine:
        _forget()
        raise ToolError(404, f"{nice} doesn't list that download any more. The page shows the newest list now.")
    dl = mine.get("downloadId") or ""
    group = [r for r in rows if dl and r.get("downloadId") == dl] or [mine]
    episodes = len(group) if app == "sonarr" else 1
    movie_ids = sorted({r["movieId"] for r in group if r.get("movieId")})
    episode_ids = sorted({r["episodeId"] for r in group if r.get("episodeId")})
    problem = None
    # One delete removes the whole download (every episode in a season pack goes with it)
    try:
        _arr(app, "DELETE", f"/api/v3/queue/{queue_id}?removeFromClient=true&blocklist=true&skipRedownload=true", timeout=30)
    except ToolError as e:
        problem = e.message
    still = lambda: any(r.get("id") in {g.get("id") for g in group} or (dl and r.get("downloadId") == dl) for r in _queue_rows(app))
    left = True
    for _ in range(3):
        time.sleep(1.5)
        try:
            left = still()
        except ToolError:
            left = True
        if not left:
            break
    if left and dl:
        # Radarr/Sonarr kept it: take it out of qBittorrent here, then blocklist it in the app
        try:
            import benflix_onepace_get as qbit

            qbit.qb("/api/v2/torrents/delete", {"hashes": dl.lower(), "deleteFiles": "true"})
        except Exception as e:  # noqa: BLE001 - qBittorrent sign-in not saved, or it's off
            problem = problem or f"qBittorrent: {e}"
        for r in group:
            try:
                _arr(app, "DELETE", f"/api/v3/queue/{r['id']}?removeFromClient=false&blocklist=true&skipRedownload=true", timeout=30)
            except ToolError as _qe:
                _quiet.noted("tools:_replace_download", _qe)
        time.sleep(2)
        try:
            left = still()
        except ToolError:
            left = True
    if left:
        _forget()
        raise ToolError(
            502,
            f"{nice} didn't let go of that download"
            + (f" ({problem})" if problem else "")
            + ". Remove it in qBittorrent by hand, then press Try again.",
        )
    searched = False
    try:
        if app == "radarr" and movie_ids:
            _arr(app, "POST", "/api/v3/command", {"name": "MoviesSearch", "movieIds": movie_ids})
            searched = True
        elif app == "sonarr" and episode_ids:
            _arr(app, "POST", "/api/v3/command", {"name": "EpisodeSearch", "episodeIds": episode_ids})
            searched = True
    except ToolError as _qe:
        _quiet.noted("tools:_replace_download", _qe)
    look = "is looking for another one" if searched else "will look for another one on its next check"
    if episodes > 1:
        each = "is looking for another copy of each episode" if searched else "will look for each episode again on its next check"
        return f"Removed the whole pack ({episodes} episodes). {nice} won't pick it again and {each}."
    return f"Removed. {nice} won't pick that download again and {look}."


def download_action(app, queue_id, action):
    if app not in ARRS:
        raise ToolError(404, "Not found")
    nice = "Sonarr" if app == "sonarr" else "Radarr"
    if action == "retry":
        _arr(app, "POST", "/api/v3/command", {"name": "RefreshMonitoredDownloads"})
        message = f"{nice} is checking its downloads again."
    elif action == "replace":
        message = _replace_download(app, int(queue_id), nice)
    else:
        raise ToolError(404, "Not found")
    _forget()
    return {"message": message}


def _drop_queue(app, wanted):
    """Takes waiting or running downloads out of Sonarr's / Radarr's list (and out of the download program)"""
    try:
        queue = (_arr(app, "GET", "/api/v3/queue?page=1&pageSize=500&includeUnknownSeriesItems=false&includeUnknownMovieItems=false") or {}).get("records") or []
    except ToolError:
        return 0
    n = 0
    for item in queue:
        if not wanted(item):
            continue
        try:
            _arr(app, "DELETE", f"/api/v3/queue/{item['id']}?removeFromClient=true&blocklist=false")
            n += 1
        except ToolError as _qe:
            _quiet.noted("tools:_drop_queue", _qe)
    return n


def stop_movie(tmdb, delete):
    """Ben pressed Stop on a movie request: Radarr forgets the movie. A copy that already arrived stays unless
    Ben ticked delete."""
    movie = _find_movie(tmdb)
    if not movie:
        return "Stopped. Radarr wasn't looking for it."
    _drop_queue("radarr", lambda q: q.get("movieId") == movie["id"])
    has_file = bool(movie.get("hasFile"))
    if has_file and not delete:
        movie["monitored"] = False
        _arr("radarr", "PUT", f"/api/v3/movie/{movie['id']}", movie)
        _forget()
        return f"Stopped. The copy of {movie['title']} that already arrived stays on Glowfin."
    _arr("radarr", "DELETE", f"/api/v3/movie/{movie['id']}?deleteFiles={'true' if delete else 'false'}&addImportExclusion=false")
    _forget()
    return f"Stopped. Tower no longer looks for {movie['title']}" + (", and the copy that arrived is deleted." if has_file else ".")


def stop_show(info, seasons, delete):
    """Ben pressed Stop on a show request: Sonarr stops looking for the seasons that were asked for. Episodes
    that already arrived stay unless Ben ticked delete. Seasons from other requests are left alone."""
    series = _find_series(info)
    if not series:
        return "Stopped. Sonarr wasn't looking for it."
    all_seasons = [s.get("seasonNumber") for s in series.get("seasons") or []]
    stop = set(seasons) if seasons else set(all_seasons)
    _drop_queue("sonarr", lambda q: q.get("seriesId") == series["id"] and (q.get("seasonNumber") in stop))
    for s in series.get("seasons") or []:
        if s.get("seasonNumber") in stop:
            s["monitored"] = False
    deleted = 0
    if delete:
        files = _arr("sonarr", "GET", f"/api/v3/episodefile?seriesId={series['id']}") or []
        ids = [f["id"] for f in files if f.get("seasonNumber") in stop]
        if ids:
            _arr("sonarr", "DELETE", "/api/v3/episodefile/bulk", {"episodeFileIds": ids})
            deleted = len(ids)
    left = [s for s in series.get("seasons") or [] if s.get("monitored")]
    files_left = (series.get("statistics") or {}).get("episodeFileCount", 0) - deleted
    if not left and files_left <= 0:
        _arr("sonarr", "DELETE", f"/api/v3/series/{series['id']}?deleteFiles=false&addImportListExclusion=false")
        _forget()
        return f"Stopped. Tower no longer looks for {series['title']}" + (f", and {deleted} episode{'s' if deleted != 1 else ''} that arrived {'are' if deleted != 1 else 'is'} deleted." if deleted else ".")
    if not left:
        series["monitored"] = False
    _arr("sonarr", "PUT", f"/api/v3/series/{series['id']}", series)
    _forget()
    if deleted:
        return f"Stopped. {deleted} episode{'s' if deleted != 1 else ''} of {series['title']} that arrived {'are' if deleted != 1 else 'is'} deleted."
    return f"Stopped. Episodes of {series['title']} that already arrived stay on Glowfin."


def _find_series(info):
    tvdb, name = str(info.get("tvdb") or ""), (info.get("name") or "").strip().lower()
    if tvdb.isdigit():
        found = _arr("sonarr", "GET", f"/api/v3/series?tvdbId={tvdb}") or []
        if found:
            return found[0]
    every = _arr("sonarr", "GET", "/api/v3/series") or []
    tmdb = str(info.get("tmdb") or "")
    for s in every:
        if tmdb and str(s.get("tmdbId") or "") == tmdb:
            return s
    for s in every:
        if name and (s.get("title") or "").strip().lower() == name:
            return s
    return None


def search_missing(info):
    """Asks Sonarr to look for every episode of a show that has aired but isn't on the server"""
    series = _find_series(info)
    if not series:
        raise ToolError(404, "Sonarr doesn't have this show. Add it in Sonarr (or request it) first.")
    episodes = _arr("sonarr", "GET", f"/api/v3/episode?seriesId={series['id']}") or []
    now = time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime())
    missing = [
        e["id"]
        for e in episodes
        if not e.get("hasFile") and e.get("airDateUtc") and e["airDateUtc"] < now and e.get("seasonNumber", 0) > 0
    ]
    if not missing:
        return {"message": f"Sonarr thinks {series['title']} has every episode already. Try Scan for new stuff."}
    _arr("sonarr", "POST", "/api/v3/command", {"name": "EpisodeSearch", "episodeIds": missing[:300]})
    _forget()
    n = len(missing)
    return {"message": f"Sonarr is looking for {n} missing episode{'s' if n != 1 else ''} of {series['title']}."}


def search_better(info):
    """Asks Radarr to look for a better copy of a movie"""
    tmdb, imdb = str(info.get("tmdb") or ""), str(info.get("imdb") or "")
    name = (info.get("name") or "").strip().lower()
    movie = None
    if tmdb.isdigit():
        found = _arr("radarr", "GET", f"/api/v3/movie?tmdbId={tmdb}") or []
        movie = found[0] if found else None
    if movie is None:
        for m in _arr("radarr", "GET", "/api/v3/movie") or []:
            if (imdb and m.get("imdbId") == imdb) or (name and (m.get("title") or "").strip().lower() == name):
                movie = m
                break
    if not movie:
        raise ToolError(404, "Radarr doesn't have this movie. Add it in Radarr (or request it) first.")
    _arr("radarr", "POST", "/api/v3/command", {"name": "MoviesSearch", "movieIds": [movie["id"]]})
    _forget()
    return {
        "message": f"Radarr is looking for a better copy of {movie['title']}. "
        "If your quality settings allow an upgrade, it downloads by itself."
    }


# ---------------------------------------------------------------------------
# "What's the hold-up?" on a request page (Ben, 2026-11-21): why something that was asked for and
# approved hasn't arrived yet, in plain words, straight from Radarr or Sonarr.
# ---------------------------------------------------------------------------


def _find_movie(tmdb):
    tmdb = str(tmdb or "")
    if not tmdb.isdigit():
        raise ToolError(400, "That isn't a movie number.")
    found = _arr("radarr", "GET", f"/api/v3/movie?tmdbId={tmdb}") or []
    return found[0] if found else None


def _nice_day(text):
    """"2026-10-28T00:00:00Z" -> "October 28" (with the year when it isn't this year)"""
    try:
        day = time.strptime((text or "")[:10], "%Y-%m-%d")
    except ValueError:
        return None
    words = time.strftime("%B", day) + " " + str(day.tm_mday)
    return words if day.tm_year == time.gmtime().tm_year else f"{words}, {day.tm_year}"


def _queue_words(app, rows):
    """One hold-up answer from the downloads Radarr / Sonarr have going for this title, or None"""
    if not rows:
        return None
    stuck = [d for d in rows if d["stuck"]]
    if stuck:
        d = stuck[0]
        return {
            "state": "stuck",
            "line": "The download is stuck." if len(rows) == 1 else f"{len(stuck)} of {len(rows)} downloads are stuck.",
            "detail": d["why"] or "It stopped moving.",
            "replace": {"app": app, "id": d["id"]},
            "search": False,
        }
    going = [d for d in rows if not d["paused"] and not d["queued"]]
    if not going:
        return {
            "state": "waiting",
            "line": "It's found, and waiting its turn to download.",
            "detail": "Other downloads are ahead of it. Nothing is wrong.",
            "search": False,
        }
    d = max(going, key=lambda x: x["pct"])
    left = f", {d['left']} left" if d.get("left") else ""
    many = "" if len(rows) == 1 else f" ({len(rows)} downloads going)"
    return {
        "state": "downloading",
        "line": f"Downloading now: {d['pct']}% done{left}{many}.",
        "detail": "Nothing is wrong. It shows up on Glowfin when it finishes.",
        "search": False,
    }


def _movie_holdup(tmdb):
    movie = _find_movie(tmdb)
    if not movie:
        return {
            "state": "notsent",
            "line": "Radarr doesn't have this movie yet.",
            "detail": "The ask never got there, or got lost on the way. Look again now sends it over again.",
            "search": True,
        }
    if movie.get("hasFile"):
        return {
            "state": "here",
            "line": "It's downloaded.",
            "detail": "It shows up on Glowfin after the next library scan, usually within a few minutes.",
            "search": False,
        }
    queue = _arr("radarr", "GET", f"/api/v3/queue/details?movieId={movie['id']}&includeMovie=true") or []
    words = _queue_words("radarr", [_download("radarr", r) for r in queue])
    if words:
        return words
    if not movie.get("monitored", True):
        return {
            "state": "off",
            "line": "Radarr has stopped looking for it.",
            "detail": "It was switched off in Radarr (not monitored). Look again now switches it back on.",
            "search": True,
        }
    if not movie.get("isAvailable", True):
        home = _nice_day(movie.get("digitalRelease") or movie.get("physicalRelease"))
        cinema = _nice_day(movie.get("inCinemas"))
        when = f"It comes out at home on {home}." if home else "No home release day is known yet."
        return {
            "state": "notout",
            "line": "It isn't out at home yet.",
            "detail": (f"In cinemas since {cinema}. " if cinema and movie.get("status") != "announced" else "")
            + when
            + " Radarr waits for a proper copy and grabs it by itself.",
            "search": True,
        }
    history = _arr("radarr", "GET", f"/api/v3/history/movie?movieId={movie['id']}") or []
    failed = sum(1 for h in history if (h.get("eventType") or "").lower() == "downloadfailed")
    looked = _nice_day(movie.get("lastSearchTime"))
    detail = "It's out, but Radarr hasn't found a copy that passes your quality rules."
    if failed:
        detail = f"{failed} download{'s' if failed != 1 else ''} failed and {'were' if failed != 1 else 'was'} thrown away. " + detail
    if looked:
        detail += f" It last looked on {looked}, and checks for new copies by itself all day."
    return {"state": "nothing", "line": "No good copy has turned up yet.", "detail": detail, "search": True, "copies": True}


def _show_holdup(tmdb):
    series = _find_series({"tmdb": tmdb})
    if not series:
        return {
            "state": "notsent",
            "line": "Sonarr doesn't have this show yet.",
            "detail": "The ask never got there, or got lost on the way. Look again now sends it over again.",
            "search": True,
        }
    queue = _arr("sonarr", "GET", f"/api/v3/queue/details?seriesId={series['id']}&includeSeries=true&includeEpisode=true") or []
    rows = _group_packs([_download("sonarr", r) for r in queue])
    episodes = _arr("sonarr", "GET", f"/api/v3/episode?seriesId={series['id']}") or []
    now = time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime())
    aired = [e for e in episodes if e.get("seasonNumber", 0) > 0 and e.get("monitored") and e.get("airDateUtc") and e["airDateUtc"] < now]
    missing = [e for e in aired if not e.get("hasFile")]
    have = len(aired) - len(missing)
    count = f"{have} of {len(aired)} aired episodes are here."
    words = _queue_words("sonarr", rows)
    if words:
        words["detail"] = count + " " + words["detail"]
        return words
    if not aired and not _show_wanted(series):
        return {
            "state": "off",
            "line": "Sonarr has stopped looking for it.",
            "detail": "It was switched off in Sonarr (not monitored). Look again now switches it back on.",
            "search": True,
        }
    if not aired:
        return {
            "state": "notout",
            "line": "Nothing you asked for has aired yet.",
            "detail": "Sonarr grabs each episode by itself once it airs.",
            "search": False,
        }
    if not missing:
        return {
            "state": "here",
            "line": "Every aired episode is downloaded.",
            "detail": "They show up on Glowfin after the next library scan, usually within a few minutes.",
            "search": False,
        }
    return {
        "state": "nothing",
        "line": f"{len(missing)} aired episode{'s are' if len(missing) != 1 else ' is'} still missing.",
        "detail": count + " Sonarr hasn't found copies that pass your quality rules, and keeps checking by itself all day.",
        "search": True,
    }


def _show_wanted(series):
    """Sonarr is looking after at least one real season of this show"""
    return bool(series.get("monitored", True)) and any(s.get("monitored") for s in series.get("seasons") or [] if s.get("seasonNumber", 0) > 0)


def holdup(kind, tmdb):
    app = "radarr" if kind == "movie" else "sonarr"
    if not arr_ready(app):
        raise ToolError(503, f"{'Radarr' if app == 'radarr' else 'Sonarr'} isn't connected to the helper yet.")
    return _movie_holdup(tmdb) if kind == "movie" else _show_holdup(tmdb)


def holdup_search(kind, tmdb, how=None):
    """Look again now: asks Radarr / Sonarr to search for it this minute. One that was switched off is switched back
    on, and one they never got is handed over again, set up the way [how] says (see _ask_how in the helper)."""
    how = how or {}
    if kind == "movie":
        movie = _find_movie(tmdb)
        if not movie:
            return {"message": hand_over(kind, tmdb, how)}
        if not movie.get("monitored", True) and not movie.get("hasFile"):
            movie["monitored"] = True
            _arr("radarr", "PUT", f"/api/v3/movie/{movie['id']}", movie)
        _arr("radarr", "POST", "/api/v3/command", {"name": "MoviesSearch", "movieIds": [movie["id"]]})
        _forget()
        return {"message": f"Radarr is looking for {movie['title']} right now. If it finds a good copy, the download starts by itself."}
    series = _find_series({"tmdb": tmdb, "tvdb": how.get("tvdb")})
    if not series:
        return {"message": hand_over(kind, tmdb, how)}
    if not _show_wanted(series):
        wanted = set(how.get("seasons") or []) or {s.get("seasonNumber") for s in series.get("seasons") or [] if s.get("seasonNumber", 0) > 0}
        series["monitored"] = True
        for s in series.get("seasons") or []:
            if s.get("seasonNumber") in wanted:
                s["monitored"] = True
        _arr("sonarr", "PUT", f"/api/v3/series/{series['id']}", series)
        search_missing({"tmdb": tmdb, "tvdb": how.get("tvdb")})
        return {"message": f"Sonarr is looking for {series['title']} again."}
    return search_missing({"tmdb": tmdb, "tvdb": how.get("tvdb")})


def arr_numbers(app):
    """Every TMDB number (Radarr) or TVDB number (Sonarr) it has, with whether it's still looking after it"""
    if app == "radarr":
        return {m["tmdbId"]: bool(m.get("monitored")) or bool(m.get("hasFile")) for m in _arr("radarr", "GET", "/api/v3/movie", timeout=60) or [] if m.get("tmdbId")}
    return {s["tvdbId"]: _show_wanted(s) for s in _arr("sonarr", "GET", "/api/v3/series", timeout=60) or [] if s.get("tvdbId")}


def hand_over(kind, tmdb, how):
    """Adds something that was asked for to Radarr / Sonarr and has it searched for, the way Seerr does. For an ask
    that never got there (Ben 2026-12-26: Jim Gaffigan: Noble Ape could be asked for, but only ever said "already")."""
    app, nice = ("radarr", "Radarr") if kind == "movie" else ("sonarr", "Sonarr")
    term = f"tmdb:{tmdb}" if kind == "movie" else f"tvdb:{how.get('tvdb')}"
    if kind != "movie" and not how.get("tvdb"):
        raise ToolError(404, "Sonarr doesn't know this show yet, so it can't be sent over.")
    found = _arr(app, "GET", f"/api/v3/{'movie' if kind == 'movie' else 'series'}/lookup?term={urllib.parse.quote(term)}", timeout=60) or []
    if not found:
        raise ToolError(404, f"{nice} couldn't find it by its number.")
    # The ask may name a profile or folder from before Angler took over: only ones that are still there count
    profiles = [p.get("id") for p in _arr(app, "GET", "/api/v3/qualityprofile") or []]
    folders = [str(f.get("path") or "").rstrip("/") for f in _arr(app, "GET", "/api/v3/rootfolder") or []]
    profile = next((p for p in how.get("profiles") or [] if p in profiles), None) or (profiles or [None])[0]
    # No folder named: never the anime one, which can be first in the list (Ben 2026-12-29: Mystery Team in Anime movies)
    plain = [f for f in folders if "anime" not in f.rsplit("/", 1)[-1].lower()] or folders
    folder = next((f for f in how.get("folders") or [] if f and f.rstrip("/") in folders), None) or (plain or [None])[0]
    if not profile or not folder:
        raise ToolError(502, f"{nice} has no folder or quality rules to put it with.")
    body = {**found[0], "qualityProfileId": profile, "rootFolderPath": folder, "monitored": True, "tags": how.get("tags") or []}
    if kind == "movie":
        body.update({"minimumAvailability": how.get("minimum") or "released", "addOptions": {"searchForMovie": True}})
        _arr(app, "POST", "/api/v3/movie", body, timeout=60)
    else:
        wanted = set(how.get("seasons") or [])
        body.update({
            "seasons": [{**s, "monitored": s.get("seasonNumber") in wanted if wanted else s.get("seasonNumber", 0) > 0} for s in found[0].get("seasons") or []],
            "seasonFolder": bool(how.get("seasonFolder", True)),
            "seriesType": how.get("seriesType") or "standard",
            "addOptions": {"ignoreEpisodesWithFiles": True, "searchForMissingEpisodes": True},
        })
        if how.get("language"):
            body["languageProfileId"] = how["language"]
        _arr(app, "POST", "/api/v3/series", body, timeout=60)
    _forget()
    return f"Sent {found[0].get('title') or 'it'} over again. Tower is looking for it now."


_PLAIN_REJECTS = (
    ("cam", "filmed in a cinema"),
    ("telesync", "filmed in a cinema"),
    ("not wanted in profile", "a quality you don't allow"),
    ("quality profile", "a quality you don't allow"),
    ("custom format", "blocked by your quality rules"),
    ("blocklist", "already tried and thrown away"),
    ("seeder", "too few people sharing it"),
    ("size", "the wrong size (too big or too small)"),
    ("language", "the wrong language"),
    ("unknown movie", "not clearly this movie"),
    ("release date", "from before the movie was out"),
)


def holdup_copies(tmdb):
    """What's out there right now for a movie: how many copies, and why none of them were taken. Slow (up to a minute)."""
    movie = _find_movie(tmdb)
    if not movie:
        raise ToolError(404, "Radarr doesn't have this movie yet.")
    found = _arr("radarr", "GET", f"/api/v3/release?movieId={movie['id']}", timeout=90) or []
    if not found:
        return {"line": "No copies are out there at all right now.", "detail": "That usually means it isn't out at home yet."}
    good = [r for r in found if not r.get("rejected")]
    if good:
        return {
            "line": f"Found {len(found)} cop{'ies' if len(found) != 1 else 'y'}, and {len(good)} look{'s' if len(good) == 1 else ''} good.",
            "detail": "Press Look again now and Radarr takes the best one.",
        }
    reasons = {}
    for r in found:
        text = " ".join(r.get("rejections") or []).lower()
        plain = next((words for key, words in _PLAIN_REJECTS if key in text), None) or "not good enough for your quality rules"
        reasons[plain] = reasons.get(plain, 0) + 1
    top = sorted(reasons.items(), key=lambda kv: -kv[1])[:3]
    return {
        "line": f"Found {len(found)} cop{'ies' if len(found) != 1 else 'y'}, but none are good enough yet.",
        "detail": "Why: " + ", ".join(f"{n} {words}" for words, n in top) + ".",
    }


# ---------------------------------------------------------------------------
# "This copy is bad" in the player's Fix a problem list (Idea Box 29, Ben 2026-11-24): anyone but Kids can
# throw away a broken movie or episode file. Radarr / Sonarr mark the download it came from as failed (so
# that copy is never picked again), the file is deleted, and they look for a new one straight away.
# ---------------------------------------------------------------------------

_bad_copy_uses = {}  # person -> times they used it in the last day (so one person can't empty Tower)
BAD_COPY_PER_DAY = 5


def _bad_copy_allowed(who):
    now = time.time()
    with _lock:
        times = [t for t in _bad_copy_uses.get(who, []) if now - t < 86400]
        if len(times) >= BAD_COPY_PER_DAY:
            _bad_copy_uses[who] = times
            return False
        times.append(now)
        _bad_copy_uses[who] = times
        return True


def _grab_for(app, history, file_id_key, file_id):
    """The "grabbed" history line of the download a file came from (newest import of that file first)"""
    history = sorted(history or [], key=lambda h: str(h.get("date") or ""), reverse=True)
    download = None
    for h in history:
        kind = (h.get("eventType") or "").lower()
        if kind in ("downloadfolderimported", "episodefileimported", "moviefileimported") and h.get("downloadId"):
            data = h.get("data") or {}
            if not file_id or str(data.get(file_id_key) or "") in ("", str(file_id)):
                download = h["downloadId"]
                break
    grabs = [h for h in history if (h.get("eventType") or "").lower() == "grabbed"]
    if download:
        return next((h for h in grabs if h.get("downloadId") == download), None)
    return None


def _mark_failed(app, grab):
    if not grab:
        return False
    try:
        _arr(app, "POST", f"/api/v3/history/failed/{grab['id']}")
        return True
    except ToolError:
        return False


def bad_copy(info, who):
    """info: {"type": "Movie"|"Episode", "tmdb", "tvdb", "name", "season", "episode"}. Returns {"message"}."""
    kind = info.get("type")
    if kind not in ("Movie", "Episode"):
        raise ToolError(400, "Only movies and episodes can be swapped for a new copy.")
    app = "radarr" if kind == "Movie" else "sonarr"
    if not arr_ready(app):
        raise ToolError(503, f"{'Radarr' if app == 'radarr' else 'Sonarr'} isn't connected to the helper yet.")
    if not _bad_copy_allowed(who):
        raise ToolError(429, "That's a lot of bad copies today. Report a problem instead and Ben will look.")
    if kind == "Movie":
        movie = _find_movie(info.get("tmdb")) if str(info.get("tmdb") or "").isdigit() else None
        if not movie:
            raise ToolError(404, "Radarr doesn't know this movie, so Ben has to swap it by hand. Report a problem instead.")
        file = movie.get("movieFile") or {}
        if not movie.get("hasFile") or not file.get("id"):
            raise ToolError(404, "Radarr has no file for this movie. Report a problem instead.")
        history = _arr("radarr", "GET", f"/api/v3/history/movie?movieId={movie['id']}") or []
        grab = _grab_for("radarr", history, "movieFileId", file["id"])
        blocked = _mark_failed("radarr", grab)
        _arr("radarr", "DELETE", f"/api/v3/moviefile/{file['id']}")
        _arr("radarr", "POST", "/api/v3/command", {"name": "MoviesSearch", "movieIds": [movie["id"]]})
        name = movie.get("title") or "this movie"
    else:
        series = _find_series(info)
        if not series:
            raise ToolError(404, "Sonarr doesn't know this show, so Ben has to swap it by hand. Report a problem instead.")
        try:
            season, number = int(info.get("season")), int(info.get("episode"))
        except (TypeError, ValueError):
            raise ToolError(400, "Which episode?")
        episodes = _arr("sonarr", "GET", f"/api/v3/episode?seriesId={series['id']}&seasonNumber={season}") or []
        ep = next((e for e in episodes if e.get("episodeNumber") == number and e.get("seasonNumber") == season), None)
        if not ep or not ep.get("hasFile") or not ep.get("episodeFileId"):
            raise ToolError(404, "Sonarr has no file for this episode. Report a problem instead.")
        history = _arr("sonarr", "GET", f"/api/v3/history/series?seriesId={series['id']}&seasonNumber={season}") or []
        if isinstance(history, dict):
            history = history.get("records") or []
        history = [h for h in history if h.get("episodeId") in (None, ep["id"]) or (h.get("eventType") or "").lower() == "grabbed"]
        grab = _grab_for("sonarr", history, "episodeFileId", ep["episodeFileId"])
        blocked = _mark_failed("sonarr", grab)
        _arr("sonarr", "DELETE", f"/api/v3/episodefile/{ep['episodeFileId']}")
        _arr("sonarr", "POST", "/api/v3/command", {"name": "EpisodeSearch", "episodeIds": [ep["id"]]})
        name = f"{series.get('title') or 'this show'} S{season} E{number}"
    _forget()
    print(f"bad copy: {who or 'someone'} threw away {name} (blocked: {blocked})", flush=True)
    # Idea Box 30: a release group with two bad copies is skipped from then on (benflix_nightwatch.py)
    group = ((grab or {}).get("data") or {}).get("releaseGroup")
    if group:
        try:
            import benflix_nightwatch

            benflix_nightwatch.bad_copy_group(group, name)
        except Exception as e:  # noqa: BLE001 - the bad copy is already thrown away either way
            print(f"bad copy: couldn't note the release group ({e})", flush=True)
    return {
        "message": f"Tower threw away this copy of {name} and is finding a new one."
        + (" It won't pick that copy again." if blocked else "")
        + " It's usually back within an hour.",
        "blocked": blocked,
    }


# ---------------------------------------------------------------------------
# Everything on the Server page in one answer (saved for 20 seconds)
# ---------------------------------------------------------------------------


def harbor():
    """Harbor on Tower: is it there, and since when has its current build been running?
    Tower's hourly self-update (benflix-autosetup.sh) puts a newer Harbor in by itself."""
    try:
        info = _docker("GET", "/containers/harbor/json", timeout=10) or {}
    except ToolError:
        return {"installed": False}
    labels = (info.get("Config") or {}).get("Labels") or {}
    return {
        "installed": True,
        "running": bool((info.get("State") or {}).get("Running")),
        "mode": labels.get("harbor.mode") or "",
        "since": info.get("Created") or "",
    }


# ---------------------------------------------------------------------------
# Harbor on the TV (Harbor redesign 3, part 6; Ben 2026-11-30): the Server page's Tower line, tiles, requests
# to approve and "Coming in" are read from Harbor. Harbor makes its own key for Glowfin and keeps it in its
# config folder (glowfin-key), which the helper sees read-only under /appdata. Nobody copies a key by hand.
# ---------------------------------------------------------------------------

APPDATA = "/appdata"  # /mnt/user/appdata on Tower, read-only
_harbor_link = {"at": 0.0, "base": None, "key": None}
_harbor_glance = {"at": 0.0, "data": None}
HARBOR_GLANCE_SECONDS = 15
HARBOR_COMING = ("waiting", "downloading", "stalled", "paused")


def _harbor_where():
    """Harbor's address (from the helper, which shares Tower's network) and its Glowfin key, or (None, None)."""
    if time.time() - _harbor_link["at"] < 300 and _harbor_link["base"]:
        return _harbor_link["base"], _harbor_link["key"]
    base = key = None
    try:
        info = _docker("GET", "/containers/harbor/json", timeout=10) or {}
    except ToolError:
        info = {}
    if (info.get("State") or {}).get("Running"):
        port = "6262"
        for b in ((info.get("HostConfig") or {}).get("PortBindings") or {}).get("6262/tcp") or []:
            port = b.get("HostPort") or port
        base = f"http://127.0.0.1:{port}"
        config = next((m.get("Source") for m in info.get("Mounts") or [] if m.get("Destination") == "/config"), "")
        # /mnt/user/appdata/harbor, /mnt/cache/appdata/harbor... are all /appdata/harbor here
        m = re.match(r"^/mnt/[^/]+/appdata/(.+)$", config or "")
        for folder in ([os.path.join(APPDATA, m.group(1))] if m else []) + [os.path.join(APPDATA, "harbor")]:
            try:
                with open(os.path.join(folder, "glowfin-key"), encoding="utf-8") as f:
                    key = f.read().strip() or None
                break
            except OSError:
                continue
    _harbor_link.update(at=time.time(), base=base, key=key)
    return base, key


def _harbor_call(method, path, body=None, timeout=12):
    base, key = _harbor_where()
    if not base or not key:
        raise ToolError(503, "Angler isn't linked yet.")
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(base + "/api/v1" + path, data=data, method=method)
    req.add_header("X-Api-Key", key)
    req.add_header("Accept", "application/json")
    if data is not None:
        req.add_header("Content-Type", "application/json")
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            raw = r.read()
    except urllib.error.HTTPError as e:
        if e.code in (401, 403):
            _harbor_link["at"] = 0.0  # Harbor may have made a new key: read the file again next time
        try:
            words = json.loads(e.read() or b"{}").get("error") or ""
        except ValueError:
            words = ""
        raise ToolError(502, words or f"Angler answered {e.code}.")
    except (urllib.error.URLError, OSError):
        _harbor_link["at"] = 0.0
        raise ToolError(502, "Couldn't reach Angler.")
    return json.loads(raw) if raw else {}


def _harbor_poster(p):
    p = p or ""
    if p.startswith("https://"):
        return p
    m = re.search(r"/api/v1/artwork/tmdb/w\d+/([^/?]+)$", p)
    return f"https://image.tmdb.org/t/p/w185/{m.group(1)}" if m else None


def harbor_glance(fresh=False):
    """What the Server page shows from Harbor: {"linked": bool, "alerts", "tiles", "needs", "coming"}."""
    if not fresh and _harbor_glance["data"] is not None and time.time() - _harbor_glance["at"] < HARBOR_GLANCE_SECONDS:
        return _harbor_glance["data"]
    try:
        tower = _harbor_call("GET", "/harbor/home/tower")
    except ToolError as e:
        out = {"linked": False, "why": e.message}
        _harbor_glance.update(at=time.time(), data=out)
        return out
    needs, coming = [], []
    try:
        for a in (_harbor_call("GET", "/asks?state=asked") or {}).get("asks") or []:
            who = (a.get("asked_by") or {}).get("name") or "Someone"
            needs.append(
                {
                    "id": a.get("id"),
                    "name": a.get("name") or "A request",
                    "kind": {"movie": "Movie", "show": "Show", "artist": "Music"}.get(a.get("kind"), (a.get("kind") or "").title()),
                    "year": a.get("year"),
                    "who": who,
                    "what": a.get("season_words") or a.get("album_words") or "",
                    "poster": _harbor_poster(a.get("poster")),
                    "asked_at": a.get("asked_at") or "",
                }
            )
    except ToolError as _qe:
        _quiet.noted("tools:harbor_glance", _qe)
    try:
        rows = (_harbor_call("GET", "/downloads/view?limit=100") or {}).get("downloads") or []
        for d in rows:
            if d.get("phase") not in HARBOR_COMING or (d.get("progress") or 0) >= 1:
                continue
            name = d.get("title") or d.get("name") or "A download"
            eps = d.get("episodes") or []
            if len(eps) == 1 and isinstance(eps[0], dict) and eps[0].get("season") is not None:
                e = eps[0]
                name += f" S{e.get('season')} E{e.get('episode') or e.get('number') or ''}".rstrip(" E")
            coming.append(
                {
                    "name": name,
                    "progress": max(0.0, min(1.0, float(d.get("progress") or 0))),
                    "eta": int(d.get("eta") or 0) if (d.get("eta") or 0) > 0 else None,
                    "stuck": d.get("phase") in ("stalled", "paused"),
                }
            )
        coming.sort(key=lambda c: -c["progress"])
    except (ToolError, ValueError, TypeError) as _qe:
        _quiet.noted("tools:harbor_glance", _qe)
    alerts = [
        {"level": a.get("level"), "title": a.get("title") or "", "text": a.get("text") or ""}
        for a in tower.get("alerts") or []
        if a.get("level") in ("red", "amber")
    ]
    alerts.sort(key=lambda a: a["level"] != "red")
    out = {"linked": True, "alerts": alerts, "tiles": tower.get("tiles") or {}, "needs": needs, "coming": coming[:6]}
    _harbor_glance.update(at=time.time(), data=out)
    return out


def harbor_answer(ask_id, yes):
    """Approve or turn down a request in Harbor, from the TV remote."""
    _harbor_call("POST", f"/asks/{int(ask_id)}/{'approve' if yes else 'turn-down'}", {})
    _harbor_glance["at"] = 0.0
    return harbor_glance(fresh=True)


def _forget():
    with _lock:
        _cache["at"] = 0.0


def _keeper_notes():
    """Lines for "Needs you" from the safety copy and the away check (benflix_keeper.py), only when one has a problem."""
    try:
        import benflix_keeper

        return benflix_keeper.notes()
    except Exception:  # noqa: BLE001 - an older Tower without the keeper
        return []


def tower(fresh=False):
    with _lock:
        if not fresh and _cache["data"] is not None and time.time() - _cache["at"] < CACHE_SECONDS:
            return _cache["data"]
    result = {"up_seconds": up_seconds(), "memory": memory_busy(), "gpu": gpu_busy(), "disks": disks()}
    if HEALTH is not None:
        try:
            result["health"] = HEALTH()
        except Exception:  # noqa: BLE001 - the Health page is extra, never a reason for Overview to fail
            result["health"] = None
    try:  # Drives with warning signs show on the Server page's first screen
        result["drives_bad"] = [d for d in drives().get("drives", []) if not d["ok"]]
    except ToolError:
        result["drives_bad"] = []
    problems = []
    holder = {}

    def load_apps():
        try:
            holder["apps"] = apps()
        except ToolError as e:
            holder["apps"] = None
            problems.append(e.message)

    def load_downloads():
        holder["downloads"], more = downloads()
        problems.extend(more)

    threads = [threading.Thread(target=load_apps), threading.Thread(target=load_downloads)]
    for t in threads:
        t.start()
    result["cpu"] = cpu_busy()  # Takes half a second, while the others load
    for t in threads:
        t.join(40)
    result.update(
        {
            "apps": holder.get("apps"),
            "downloads": holder.get("downloads") or [],
            "sonarr": arr_ready("sonarr"),
            "radarr": arr_ready("radarr"),
            "problems": problems,
            "tracks": tracks_ready(),
            "notes": _keeper_notes(),
        }
    )
    with _lock:
        _cache.update(at=time.time(), data=result)
    return result


# ---------------------------------------------------------------------------
# Track tidy (benflix-fix-tracks.py)
# ---------------------------------------------------------------------------


def tracks_ready():
    return os.path.isfile(TRACKS_SCRIPT) and os.path.isdir(MEDIA) and _has_mkvtoolnix()


def _has_mkvtoolnix():
    return any(os.access(os.path.join(p, "mkvpropedit"), os.X_OK) for p in os.environ.get("PATH", "").split(":"))


def _folders():
    try:
        return sorted(
            d
            for d in os.listdir(MEDIA)
            if os.path.isdir(os.path.join(MEDIA, d)) and not d.startswith(".") and d.lower() not in SKIP_MEDIA_FOLDERS
        )
    except OSError:
        return []


def _undo_files():
    try:
        names = [n for n in os.listdir(TRACK_LOGS) if re.fullmatch(r"undo-[\w-]+\.json", n)]
    except OSError:
        return []
    return sorted(names, reverse=True)[:5]


def tracks_status():
    with _lock:
        state = dict(_tracks, lines=list(_tracks["lines"]))
    state.update(ready=tracks_ready(), folders=_folders(), undo_files=_undo_files())
    if not state["ready"]:
        state["problem"] = "The track tool isn't set up on the server yet. Run the Glowfin setup command on the server again."
    return state


def tracks_start(mode, folder=None, undo_file=None):
    if not tracks_ready():
        raise ToolError(503, "The track tool isn't set up on the server yet. Run the Glowfin setup command again.")
    # Ben's qBittorrent stops seeding after a minute, so files that still have a second copy in Downloads
    # are safe to edit (otherwise most new episodes would be skipped)
    cmd = [sys.executable, "-u", TRACKS_SCRIPT, "--log-dir", TRACK_LOGS, "--include-hardlinked"]
    if mode in ("preview", "apply"):
        if folder not in _folders():
            raise ToolError(400, "Pick one of the folders.")
        cmd.append(os.path.join(MEDIA, folder))
        if mode == "apply":
            cmd.append("--apply")
    elif mode == "undo":
        if undo_file not in _undo_files():
            raise ToolError(400, "That undo file isn't there any more.")
        cmd += ["--undo", os.path.join(TRACK_LOGS, undo_file)]
    else:
        raise ToolError(400, "Unknown choice.")
    with _lock:
        if _tracks["running"]:
            raise ToolError(409, "The track tool is already running. Wait for it to finish.")
        _tracks.update(running=True, mode=mode, folder=folder or undo_file, lines=[], started=int(time.time()), finished=None, result=None)
    try:
        os.makedirs(TRACK_LOGS, exist_ok=True)
        threading.Thread(target=_run_tracks, args=(cmd,), daemon=True).start()
    except Exception as e:  # so the tool doesn't stay "running" until the helper restarts
        with _lock:
            _tracks["lines"].append(f"Couldn't start the track tool: {e}")
            _tracks.update(running=False, finished=int(time.time()), result="failed")
        raise ToolError(500, f"Couldn't start the track tool: {e}")
    return tracks_status()


_tracks_new = []  # new files Harbor brought in that still need the tidy-up (fixer 13)


def tracks_files(paths):
    """Fixer 13: the same tidy-up the track tool does, on just the files Harbor brought in, as they arrive"""
    if not tracks_ready():
        return
    with _lock:
        for p in paths:
            d = os.path.dirname(p)
            if d not in _tracks_new:
                _tracks_new.append(d)
        del _tracks_new[:-200]
        if _tracks.get("new_running"):
            return
        _tracks["new_running"] = True
    threading.Thread(target=_tidy_new, daemon=True).start()


def _tidy_new():
    env = dict(os.environ, LC_ALL="C.UTF-8", LANG="C.UTF-8", PYTHONIOENCODING="utf-8")
    try:
        time.sleep(30)  # Harbor may still be putting the subtitles beside it
        while True:
            with _lock:
                if not _tracks_new:
                    break
                folder = _tracks_new.pop(0)
                busy = _tracks["running"]
            if busy:  # the Server page's run comes first; try again shortly
                with _lock:
                    _tracks_new.insert(0, folder)
                time.sleep(60)
                continue
            if not os.path.isdir(folder):
                continue
            cmd = [sys.executable, "-u", TRACKS_SCRIPT, "--log-dir", TRACK_LOGS, "--include-hardlinked", "--newer-than-days", "1", "--apply", folder]
            try:
                subprocess.run(cmd, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, env=env, timeout=1800, check=False)
            except (OSError, subprocess.SubprocessError) as e:
                print(f"track tidy of a new file failed: {e}", flush=True)
    finally:
        with _lock:
            _tracks["new_running"] = False


def _run_tracks(cmd):
    env = dict(os.environ, LC_ALL="C.UTF-8", LANG="C.UTF-8", PYTHONIOENCODING="utf-8")
    code = None
    try:
        proc = subprocess.Popen(cmd, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, env=env, errors="replace")
        for line in proc.stdout:
            line = line.rstrip()
            if not line:
                continue
            with _lock:
                lines = _tracks["lines"]
                lines.append(line.replace(MEDIA + "/", ""))
                del lines[:-80]
        code = proc.wait()
    except OSError as e:
        with _lock:
            _tracks["lines"].append(f"Couldn't start the track tool: {e}")
    with _lock:
        _tracks.update(running=False, finished=int(time.time()), result="done" if code == 0 else "failed")


# ---------------------------------------------------------------------------
# Every new season from now on (Glowfin new look, Ben approved 2026-11-22). The season picker on Requests can
# ask for a show's seasons AND every season that comes out later. Tower remembers the show, and once Sonarr has
# it (after Ben's yes) it tells Sonarr to watch for new seasons too (Sonarr's "monitor new seasons: all"), so a
# new season is looked for as soon as it airs. Saved in /tracks/follow-shows.json.

FOLLOW_EVERY = 1800  # seconds between checks
_follow = {"started": False}


def _follow_file():
    for d in (TRACK_LOGS, "/skips", os.path.dirname(os.path.abspath(__file__))):
        if os.path.isdir(d) and os.access(d, os.W_OK):
            return os.path.join(d, "follow-shows.json")
    return None


def _follow_read():
    path = _follow_file()
    try:
        with open(path) as f:
            data = json.load(f)
        return data if isinstance(data, list) else []
    except (OSError, ValueError, TypeError):
        return []


def _follow_write(items):
    path = _follow_file()
    if not path:
        return
    tmp = path + ".tmp"
    with open(tmp, "w") as f:
        json.dump(items, f)
    os.replace(tmp, path)


def _follow_apply(item):
    """True once Sonarr watches the show for new seasons"""
    series = _find_series({"tmdb": item.get("tmdb"), "name": item.get("name")})
    if not series:
        return False
    if series.get("monitorNewItems") == "all" and series.get("monitored"):
        return True
    series["monitorNewItems"] = "all"
    series["monitored"] = True
    _arr("sonarr", "PUT", f"/api/v3/series/{series['id']}", series)
    _forget()
    return True


def _follow_check():
    with _lock:
        items = _follow_read()
    changed = False
    for it in items:
        if it.get("done"):
            continue
        try:
            if _follow_apply(it):
                it["done"] = int(time.time())
                changed = True
        except ToolError:
            return  # Sonarr isn't reachable right now; try again next time
        except Exception:  # noqa: BLE001 - one odd show never stops the rest
            continue
    if changed:
        with _lock:
            fresh = {str(x.get("tmdb")): x for x in _follow_read()}
            for it in items:
                if it.get("done") and str(it.get("tmdb")) in fresh:
                    fresh[str(it.get("tmdb"))]["done"] = it["done"]
            _follow_write(list(fresh.values()))


def _follow_loop():
    while True:
        try:
            _follow_check()
        except Exception as e:  # noqa: BLE001 - keep looking
            print(f"follow shows: {e}", flush=True)
        time.sleep(FOLLOW_EVERY)


def follow_show(body, who=""):
    """Remembers a show for "Every new season from now on" and tells Sonarr straight away if it already has it"""
    tmdb = str((body or {}).get("tmdb") or "")
    if not tmdb.isdigit():
        raise ToolError(400, "Which show?")
    name = str((body or {}).get("name") or "")[:200]
    with _lock:
        items = [x for x in _follow_read() if str(x.get("tmdb")) != tmdb]
        items.append({"tmdb": int(tmdb), "name": name, "who": who, "at": int(time.time())})
        _follow_write(items[-500:])
    if not _follow["started"]:
        _follow["started"] = True
        threading.Thread(target=_follow_loop, name="follow-shows", daemon=True).start()
    try:
        now = _follow_apply({"tmdb": tmdb, "name": name})
    except ToolError:
        now = False
    return {
        "ok": True,
        "message": "Every new season will be asked for too."
        if now
        else "Every new season will be asked for too, once Ben says yes.",
    }


def start_follow():
    """Called when the helper starts, so shows asked for earlier keep being checked"""
    if not _follow["started"] and _follow_read():
        _follow["started"] = True
        threading.Thread(target=_follow_loop, name="follow-shows", daemon=True).start()
