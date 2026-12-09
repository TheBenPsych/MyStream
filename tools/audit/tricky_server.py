#!/usr/bin/env python3
"""
Glowfin tricky-video shelf (W3): sets up a fresh Jellyfin (running in Docker on the robot's computer) with
the clips from tricky_clips.sh, then writes the shelf list (name + item id) for drive.py's SHELF mode.
Usage: tricky_server.py <server url> <expected clip count> <shelf.json>
"""
import json
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

URL, WANT, OUT = sys.argv[1].rstrip("/"), int(sys.argv[2]), sys.argv[3]
AUTH = 'MediaBrowser Client="Glowfin robot", Device="CI", DeviceId="glowfin-robot", Version="1.0"'
USER = "demo"
ADMIN_PW = "glowfin-robot"


def call(method, path, body=None, token=None, timeout=30):
    head = {"Content-Type": "application/json", "Authorization": AUTH + (f', Token="{token}"' if token else "")}
    data = json.dumps(body).encode() if body is not None else (b"" if method == "POST" else None)
    req = urllib.request.Request(URL + path, data=data, method=method, headers=head)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            raw = r.read()
            return json.loads(raw) if raw.strip() else None
    except urllib.error.HTTPError as e:
        print(f"{method} {path}: {e.code} {e.read()[:300]!r}", flush=True)
        raise


def wait(what, fn, secs):
    end = time.time() + secs
    last = None
    while time.time() < end:
        try:
            got = fn()
            if got:
                return got
        except (urllib.error.URLError, OSError, ValueError) as e:
            last = e
        time.sleep(3)
    sys.exit(f"Jellyfin never got ready ({what}): {last}")


# While Jellyfin is still starting it answers with a "Jellyfin Startup" page and 503s, so wait for a real version
info = wait("start", lambda: (lambda i: i if isinstance(i, dict) and i.get("Version") else None)(call("GET", "/System/Info/Public")), 300)
print("Jellyfin", info.get("Version"), flush=True)
if not info.get("StartupWizardCompleted"):
    call("POST", "/Startup/Configuration", {"UICulture": "en-US", "MetadataCountryCode": "US", "PreferredMetadataLanguage": "en"})
    call("GET", "/Startup/User")  # makes the first user, so it can be named next
    # Jellyfin 10.11 wants a password for the first (admin) user; the robot signs in as a second user with none
    call("POST", "/Startup/User", {"Name": "admin", "Password": ADMIN_PW})
    call("POST", "/Startup/RemoteAccess", {"EnableRemoteAccess": True, "EnableAutomaticPortMapping": False})
    call("POST", "/Startup/Complete")
login = wait("sign in", lambda: call("POST", "/Users/AuthenticateByName", {"Username": "admin", "Pw": ADMIN_PW}), 120)
token = login["AccessToken"]
users = call("GET", "/Users", token=token)
robot = next((u for u in users if u["Name"] == USER), None) or call("POST", "/Users/New", {"Name": USER}, token)
uid = robot["Id"]
q = urllib.parse.urlencode({"name": "Movies", "collectionType": "movies", "paths": "/media", "refreshLibrary": "true"})
try:
    call("POST", f"/Library/VirtualFolders?{q}", {"LibraryOptions": {"EnableRealtimeMonitor": False}}, token, timeout=120)
except urllib.error.HTTPError as e:
    print("library add:", e, flush=True)


def items():
    got = call("GET", f"/Items?Recursive=true&IncludeItemTypes=Movie&userId={uid}", token=token)["Items"]
    return got if len(got) >= WANT else None


found = wait("library scan", items, 600)
clips = sorted(({"name": i["Name"], "id": i["Id"]} for i in found), key=lambda x: x["name"])
# The server and user ids let the play link sign the robot straight in (no "Who's watching?" in between)
shelf = {"server": call("GET", "/System/Info/Public")["Id"], "user": uid, "clips": clips}
with open(OUT, "w") as f:
    json.dump(shelf, f, indent=1)
print(json.dumps(shelf, indent=1))
