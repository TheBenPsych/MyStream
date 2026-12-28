#!/usr/bin/env python3
"""Made-up movies, movie sets, shows and anime for the test robots, so Movies, Shows and Anime look as they do at home.

The robots' own test server only has four test videos and one show, and the public demo server has no anime. This adds
about fifty invented titles with drawn covers, puts some movies into sets (one of them half watched), makes an Anime
library, and says which anime airs on which day and which one just finished. Everything in it is invented; nothing comes
from Tower or from the internet. Run it after test_server.sh and before the helper starts.

Usage: pretend_titles.py <the test server's media folder> <the test Jellyfin, like http://127.0.0.1:8096>
       pretend_titles.py sonarr <port>     (keeps running: answers Tower's "what airs when")
"""

import base64
import json
import os
import random
import shutil
import subprocess
import sys
import time
import urllib.request
from datetime import datetime, timedelta, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from xml.sax.saxutils import escape

from pretend_books import png

SAVES = "/saves/.benflix"  # where Tower's helper keeps what MyAnimeList said
AUTH = 'MediaBrowser Client="robot", Device="robot", DeviceId="titles", Version="1"'
TMDB = 99000000  # (made-up numbers, far past the real ones)

# set -> (movies in order, how many of them are watched)
SETS = {
    "The Copper Road Collection": (["The Copper Road", "Back to Copper Road", "The Last Mile"], 1),
    "Night Ferry Collection": (["Night Ferry", "Night Ferry Returns", "The Far Harbor", "Morning Crossing"], 2),
    "Little Giants Collection": (["Little Giants of Elm Street", "Little Giants at Sea"], 0),
    "Cold Orbit Collection": (["Cold Orbit", "Cold Orbit: Burn", "Cold Orbit: Home"], 0),
    "The Marsh Files Collection": (["The Marsh Files", "The Marsh Files: Low Tide"], 0),
}
ALONE = [
    "A Quiet Drum", "Paper Lanterns", "Six Bad Picnics", "The Glass Orchard", "Dry Country", "Dust and Honey", "The Wrong House",
    "Every Other Sunday", "Salt and Static", "Two Tickets North", "The Understudy", "Slow Thunder", "Hollow Pines", "The Tall Summer",
]
SHOWS = ["Harbor Lights", "The Night Desk", "Small Town Judge", "Third Floor", "The Long Shore", "Room for One More", "Field Notes", "Iron Lake"]
# (name, days until its next episode; None = it just finished)
ANIME = [
    ("Star Diver", 0), ("Moonlit Courier", 0), ("The Baker's Familiar", 1), ("Glass Samurai", 2), ("Second Semester Wizard", 2),
    ("Tea with the Dragon", 2), ("Ember Academy", 4), ("Rooftop Signal", 5), ("Paper Fox", 6), ("Last Train to Aoi", None),
    ("Clockwork Garden", None), ("The Quiet Exorcist", None),
]
GENRES = (["Comedy"], ["Action", "Adventure"], ["Drama", "Romance"], ["Horror", "Thriller"], ["Comedy", "Romance"], ["Science Fiction", "Action"], ["Mystery", "Drama"])
STORIES = (
    "Two people who can't stand each other have to share one car, one map and four hundred miles of bad road.",
    "Someone has been turning the lights on in a house that burned down eleven years ago.",
    "The best worst idea of the summer needs six friends, a borrowed boat and nobody's permission.",
    "She came home to sell the place. The place had other plans.",
)


def picture(path, name, wide, tall):
    """A cover (or a wide background) in the title's own colours: a sky, a moon and hills"""
    rng = random.Random(name)
    sky = [rng.randint(20, 190) for _ in range(3)]
    ground = [c // 3 for c in sky]
    mx, my, r = wide * rng.uniform(0.25, 0.75), tall * rng.uniform(0.2, 0.4), min(wide, tall) * 0.13
    edge = [rng.uniform(0.55, 0.8) * tall for _ in range(5)]

    def dot(x, y):
        at = x / wide * 4
        i = min(3, int(at))
        if y > edge[i] + (edge[i + 1] - edge[i]) * (at - i):
            return ground
        if (x - mx) ** 2 + (y - my) ** 2 < r * r:
            return (250, 240, 215)
        return [min(255, int(c + 60 * y / tall)) for c in sky]

    with open(path, "wb") as f:
        f.write(png(wide, tall, dot))


def clip(path, minutes, voices):
    """A tiny, nearly empty video of a real length; voices = the languages one can listen to"""
    sound = [x for _ in voices for x in ("-f", "lavfi", "-i", "anullsrc=r=8000:cl=mono")]
    maps = [x for n, lang in enumerate(voices) for x in ("-map", f"{n + 1}:a", f"-metadata:s:a:{n}", f"language={lang}")]
    subprocess.run(
        ["ffmpeg", "-loglevel", "error", "-y", "-f", "lavfi", "-i", "color=c=0x203040:s=320x180:r=1", *sound, "-map", "0:v", *maps]
        + ["-t", str(minutes * 60), "-c:v", "libx264", "-preset", "ultrafast", "-c:a", "aac", "-b:a", "8k", path],
        check=True,
    )


def facts(kind, name, n, genres, extra=""):
    """What Jellyfin reads about a title (locked, so it doesn't look the invented name up on the internet)"""
    rng = random.Random(name)
    return (
        f'<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n<{kind}><title>{escape(name)}</title><year>{rng.randint(1998, 2026)}</year>'
        f"<mpaa>{'PG-13' if kind == 'movie' else 'TV-14'}</mpaa><plot>{rng.choice(STORIES)}</plot><rating>{rng.uniform(6.1, 8.9):.1f}</rating>"
        + "".join(f"<genre>{g}</genre>" for g in genres)
        + f'<uniqueid type="tmdb" default="true">{TMDB + n}</uniqueid><tmdbid>{TMDB + n}</tmdbid>{extra}<lockdata>true</lockdata></{kind}>\n'
    )


def write(path, words):
    with open(path, "w", encoding="utf-8") as f:
        f.write(words)


def pictures(folder, name):
    picture(os.path.join(folder, "poster.png"), name, 200, 300)
    picture(os.path.join(folder, "backdrop.png"), name, 480, 270)


def make(media):
    tmp = "/tmp/pretend-clips"
    os.makedirs(tmp, exist_ok=True)
    lengths = (82, 94, 108, 131)
    for m in lengths:
        clip(f"{tmp}/movie{m}.mp4", m, ["eng"])
    for m in (11, 24, 52):
        clip(f"{tmp}/show{m}.mp4", m, ["eng"])
    clip(f"{tmp}/dub.mp4", 24, ["jpn", "eng"])
    clip(f"{tmp}/sub.mp4", 24, ["jpn"])

    n = 0
    for name in [m for movies, _seen in SETS.values() for m in movies] + ALONE:
        n += 1
        folder = os.path.join(media, "Movies", name.replace(":", ""))
        os.makedirs(folder, exist_ok=True)
        shutil.copy(f"{tmp}/movie{lengths[n % 4]}.mp4", os.path.join(folder, name.replace(":", "") + ".mp4"))
        write(os.path.join(folder, "movie.nfo"), facts("movie", name, n, GENRES[n % len(GENRES)]))
        pictures(folder, name)
    for place, names in (("Shows", SHOWS), ("Anime", [a for a, _day in ANIME])):
        for i, name in enumerate(names):
            n += 1
            folder = os.path.join(media, place, name)
            season = os.path.join(folder, "Season 01")
            os.makedirs(season, exist_ok=True)
            anime = place == "Anime"
            genres = GENRES[n % len(GENRES)] + (["Animation"] if anime else [])
            write(os.path.join(folder, "tvshow.nfo"), facts("tvshow", name, n, genres, f'<uniqueid type="tvdb">{TMDB + n}</uniqueid><tvdbid>{TMDB + n}</tvdbid>'))
            pictures(folder, name)
            film = ("dub" if i % 2 else "sub") if anime else f"show{(11, 24, 52)[i % 3]}"
            for e in range(1, 5):
                shutil.copy(f"{tmp}/{film}.mp4", os.path.join(season, f"{name} S01E{e:02d}.mp4"))
    return n


def anime_numbers():
    first = sum(len(m) for m, _seen in SETS.values()) + len(ALONE) + len(SHOWS) + 1
    return [(name, first + i, day) for i, (name, day) in enumerate(ANIME)]


def my_anime_list():
    """What MyAnimeList would have told Tower: what airs now and what just came to its end"""
    os.makedirs(SAVES, exist_ok=True)
    keys = [(f"tv:{TMDB + n}", day) for _name, n, day in anime_numbers()]
    airing = [k for k, day in keys if day is not None]
    write(f"{SAVES}/anime-airing.json", json.dumps({"at": time.time(), "src": "mal", "items": airing, "done": [k for k, day in keys if day is None]}))


class Jellyfin:
    def __init__(self, server, name, password):
        self.server, self.token = server, ""
        got = self.ask("POST", "/Users/AuthenticateByName", {"Username": name, "Pw": password})
        self.token, self.user = got["AccessToken"], got["User"]["Id"]

    def ask(self, method, path, body=None, kind="application/json"):
        data = body if isinstance(body, bytes) else json.dumps(body).encode() if body is not None else None
        head = {"Content-Type": kind, "X-Emby-Authorization": AUTH + (f', Token="{self.token}"' if self.token else "")}
        with urllib.request.urlopen(urllib.request.Request(self.server + path, data=data, method=method, headers=head), timeout=60) as r:
            got = r.read()
        return json.loads(got) if got else None

    def ids(self, kinds):
        got = self.ask("GET", f"/Users/{self.user}/Items?Recursive=true&IncludeItemTypes={kinds}")
        return {it["Name"]: it["Id"] for it in got["Items"]}


def fill(server, wanted):
    admin = Jellyfin(server, "robotadmin", "robot-admin-pw")
    options = {"LibraryOptions": {"PathInfos": [{"Path": "/media/Anime"}], "EnableRealtimeMonitor": False}}
    admin.ask("POST", "/Library/VirtualFolders?name=Anime&collectionType=tvshows&refreshLibrary=false", options)
    admin.ask("POST", "/Library/Refresh")
    here = {}
    for _ in range(100):
        here = admin.ids("Movie,Series")
        episodes = admin.ask("GET", "/Items?Recursive=true&IncludeItemTypes=Episode&Limit=1")["TotalRecordCount"]
        if len(here) >= wanted + 5 and episodes >= 4 * (len(SHOWS) + len(ANIME)):
            break
        time.sleep(3)
    print(f"{len(here)} movies and shows on the test server")
    demo = Jellyfin(server, "demo", "")
    for name, (movies, seen) in SETS.items():
        ids = [here[m] for m in movies if m in here]
        made = admin.ask("POST", f"/Collections?name={urllib.request.quote(name)}&ids={','.join(ids)}")
        cover = f"/tmp/pretend-clips/{made['Id']}.png"
        picture(cover, movies[0], 200, 300)
        with open(cover, "rb") as f:
            admin.ask("POST", f"/Items/{made['Id']}/Images/Primary", base64.b64encode(f.read()), kind="image/png")
        for i in ids[:seen]:
            demo.ask("POST", f"/Users/{demo.user}/PlayedItems/{i}")


class Sonarr(BaseHTTPRequestHandler):
    """The two questions Tower asks about what airs when"""

    def do_GET(self):
        soon = {n: (datetime.now(timezone.utc) + timedelta(days=day, hours=2)).strftime("%Y-%m-%dT%H:%M:%SZ") for _name, n, day in anime_numbers() if day is not None}
        if self.path.startswith("/api/v3/series"):
            body = [{"id": n, "tvdbId": TMDB + n, "tmdbId": TMDB + n, "nextAiring": at} for n, at in soon.items()]
        elif self.path.startswith("/api/v3/episode?"):
            n = int(self.path.rsplit("=", 1)[1])
            body = [{"seasonNumber": 1, "episodeNumber": 5, "title": "The Next One", "airDateUtc": soon[n]}] if n in soon else []
        else:
            body = []
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.end_headers()
        self.wfile.write(json.dumps(body).encode())


if __name__ == "__main__":
    if sys.argv[1] == "sonarr":
        ThreadingHTTPServer(("127.0.0.1", int(sys.argv[2])), Sonarr).serve_forever()
    else:
        count = make(sys.argv[1])
        my_anime_list()
        fill(sys.argv[2].rstrip("/"), count)
