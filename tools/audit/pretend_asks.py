#!/usr/bin/env python3
"""A pretend Requests (Seerr behind the Jellyfin Enhanced plugin) for the test robots.

It stands in front of the private test Jellyfin: everything is passed on, except the Requests addresses, which get
made-up answers with an ask in every place it can be in (waiting, looking, found, coming, stuck, ready, said no).
The robot's account is an admin here, so Manage shows too. Nothing is saved and nothing on Tower is used.

Usage: pretend_asks.py <port> <the real Jellyfin, like http://127.0.0.1:8096> [<port> <the real helper>]
With the last two it also stands in front of the helper, and answers Requests > For you with made-up picks and sets.
"""

import json
import re
import sys
import threading
import time
import urllib.error
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlsplit

# port -> what stands behind it
BEHIND = {int(port): real.rstrip("/") for port, real in zip(sys.argv[1::2], sys.argv[2::2])}
DAY = 86400
ME = 7
# What For you gets: "own" picks, only "popular" titles (Tower is a version behind the app), or "nothing"
HAS = {"picks": "own"}

# (TMDB number, kind, name, year, cover, wide picture, story)
TITLES = [
    (27205, "movie", "Inception", 2010, "/oYuLEt3zVCKq57qu2F8dT7NIa6f.jpg", "/8ZTVqvKDQ8emSGUEMjsS4yHAwrp.jpg", "A thief who steals secrets from dreams is asked to plant one instead."),
    (157336, "movie", "Interstellar", 2014, "/gEU2QniE6E77NI6lCU6MxlNBvIx.jpg", "/xJHokMbljvjADYdit5fK5VQsXEG.jpg", "Explorers go through a wormhole to look for a new home."),
    (550, "movie", "Fight Club", 1999, "/pB8BM7pdSp6B6Ih7QZ4DrQ3PmJK.jpg", "/hZkgoQYus5vegHoetLkCJzb17zJ.jpg", "An office worker who can't sleep meets a man who sells soap."),
    (603, "movie", "The Matrix", 1999, "/f89U3ADr1oiB1s9GkdPOEpXUk5H.jpg", "/fNG7i7RqMErkcqhohV2a6cV1Ehy.jpg", "A computer hacker learns what the world really is."),
    (155, "movie", "The Dark Knight", 2008, "/qJ2tW6WMUDux911r6m7haRef0WH.jpg", "/nMKdUUepR0i5zn0y1T4CsSB5chy.jpg", "Batman meets the Joker."),
    (680, "movie", "Pulp Fiction", 1994, "/d5iIlFn5s0ImszYzBPb8JPIfbXD.jpg", "/suaEOtk1N1sgg2MTM7oZd2cfVp3.jpg", "Four stories in Los Angeles cross each other."),
    (13, "movie", "Forrest Gump", 1994, "/arw2vcBveWOVZr6pxd9XTd1TdQa.jpg", "/3h1JZGDhZ8nzxdgvkxha0qBqi05.jpg", "A kind man runs through forty years of history."),
    (1396, "tv", "Breaking Bad", 2008, "/ztkUQFLlC19CCMYHW9o1zWhJRNq.jpg", "/tsRy63Mu5cu8etL1X7ZLyf7UP1M.jpg", "A chemistry teacher starts cooking something else."),
    (66732, "tv", "Stranger Things", 2016, "/49WJfeN0moxb9IPfGn8AIqMGskD.jpg", "/56v2KjBlU4XaOv9rVYEQypROD7P.jpg", "A boy goes missing in a small town."),
    (1399, "tv", "Game of Thrones", 2011, "/1XS1oqL89opfnbLl8WnZY1O1uJx.jpg", "/suopoADq0k8YZr4dQXcU6pToj6s.jpg", "Noble families fight over one chair."),
]
# (which title, answer 1 waiting / 2 yes / 3 no, title's state 5 here / 3 not yet, percent here, whose, days ago)
ASKS = [
    (0, 2, 3, 62, "demo", 1), (1, 2, 3, 0, "demo", 2), (2, 2, 3, None, "demo", 12), (3, 1, 3, None, "Ann", 0), (4, 2, 5, None, "demo", 1),
    (5, 1, 3, None, "Cole", 1), (6, 3, 3, None, "Dana", 3), (7, 2, 3, 35, "demo", 1), (8, 1, 3, None, "Dana", 0), (9, 2, 3, None, "Ann", 9),
]


def stamp(days):
    return time.strftime("%Y-%m-%dT%H:%M:%S.000Z", time.gmtime(time.time() - days * DAY))


def title(row, info=True):
    tid, kind, name, year, cover, wide, story = row
    out = {
        "id": tid, "mediaType": kind, "adult": False, "genreIds": [18], "genres": [{"id": 18, "name": "Drama"}], "originalLanguage": "en",
        "overview": story, "popularity": 50.0, "posterPath": cover, "backdropPath": wide, "voteAverage": 8.1, "voteCount": 900, "status": "Released",
    }
    day = f"{year}-03-02"
    out.update({"title": name, "originalTitle": name, "releaseDate": day, "video": False, "runtime": 128} if kind == "movie" else {
        "name": name, "originalName": name, "firstAirDate": day, "lastAirDate": day, "originCountry": ["US"], "numberOfSeasons": 1,
        "seasons": [{"id": tid * 10, "seasonNumber": 1, "name": "Season 1", "episodeCount": 8, "airDate": day}],
    })
    mine = next((a for a in asks() if a["media"]["tmdbId"] == tid), None) if info else None
    if mine:
        out["mediaInfo"] = dict(mine["media"], requests=[{k: v for k, v in mine.items() if k != "media"}])
    return out


def asks():
    out = []
    for n, (i, answer, state, percent, who, days) in enumerate(ASKS):
        row = TITLES[i]
        media = {"id": n + 1, "tmdbId": row[0], "mediaType": row[1], "status": state, "createdAt": stamp(days), "updatedAt": stamp(days), "downloadStatus": []}
        if percent is not None:
            media["downloadStatus"] = [{"title": row[2], "size": 1000, "sizeLeft": 1000 - percent * 10, "status": "downloading", "timeLeft": "00:20:00",
                                        "estimatedCompletionTime": time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime(time.time() + (100 - percent) * 32))}]
        out.append({
            "id": n + 1, "status": answer, "type": row[1], "media": media, "createdAt": stamp(days), "updatedAt": stamp(days), "is4k": False,
            "requestedBy": {"id": ME if who == "demo" else 20 + n, "displayName": who, "username": who, "jellyfinUsername": who},
            "seasons": [{"id": n + 1, "seasonNumber": 1, "status": answer}] if row[1] == "tv" else [],
        })
    return out


def answer(path, query):
    if path == "/user-status":
        return {"active": True, "userFound": True, "jellyseerrUserId": ME}
    if path == "/request/count":
        return {"total": len(ASKS), "pending": sum(1 for a in ASKS if a[1] == 1)}
    if path == "/request" or re.fullmatch(r"/user/\d+/requests", path):
        items = asks()
        if query.get("requestedBy") or path != "/request":
            items = [a for a in items if a["requestedBy"]["id"] == ME]
        if query.get("filter") == ["pending"]:
            items = [a for a in items if a["status"] == 1]
        return {"pageInfo": {"page": 1, "pages": 1, "pageSize": 100, "results": len(items)}, "results": items}
    one = re.fullmatch(r"/(movie|tv)/(\d+)", path)
    if one:
        return next((title(t) for t in TITLES if t[0] == int(one.group(2))), None)
    if path.startswith("/discover") or path.startswith("/search") or path.endswith("/similar") or path.endswith("/recommendations"):
        kind = "movie" if "/movies" in path else "tv" if "/tv" in path else None
        found = [title(t, HAS["picks"] == "own") for t in TITLES if kind in (None, t[1])] if query.get("page", ["1"]) == ["1"] and HAS["picks"] != "nothing" else []
        return {"page": 1, "totalPages": 1, "totalResults": len(found), "results": found}
    return {}


# (title, why it is on the page)
PICKS = [
    (1, "Because you finished The Quiet Coast in three nights"), (3, "Because you've watched Night Ferry four times"),
    (8, "Because Low Light is one of your favorites"), (5, "You've seen five films by Quentin Tarantino"), (6, "Because you watched Salt Road"),
    (2, "Because you watched Avalanche"), (4, "Because you've watched Open Water three times"), (7, "Because you're watching Second Sun"),
]


def for_you():
    def part(i, have, season=None, name=None):
        row = TITLES[i]
        return {"id": row[0], "mediaType": row[1], "title": name or row[2], "year": str(row[3]), "posterPath": row[4], "backdropPath": row[5],
                "overview": row[6], "have": have, "asked": False, "jellyfinId": None, **({"season": season} if season else {})}

    def one(key, name, reason, parts, have=None, total=None):
        here = sum(p["have"] for p in parts)
        return {"key": key, "kind": key.split(":")[0], "title": name, "name": name, "have": have or here, "total": total or len(parts), "reason": reason, "parts": parts}

    picks = [dict(title(TITLES[i], info=False), mediaInfo={"status": 1}, reason=why) for i, why in PICKS]
    sets = [
        one("films:1", "The Orbit films", "One more and you have all the Orbit films", [part(0, True), part(1, True), part(3, True), part(2, False)]),
        one("seasons:66732", "Stranger Things", "Season 4 of Stranger Things is out", [part(8, n < 4, n, f"Season {n}") for n in range(1, 5)]),
        one("famous:oscars", "Best Picture winners", "You have 61 of the 97 Best Picture winners", [dict(part(i, i > 6), backdropPath=None) for i in (4, 5, 6, 7, 8, 9)], 61, 97),
        one("films:2", "The Harbor films", "Two more and you have all the Harbor films", [part(4, True), part(5, False), part(6, False)]),
    ]
    return {"at": int(time.time()), "new": False, "building": False, "picks": picks, "sets": sets}


def coming():
    """Requests > Coming soon: covers by day, and what is only in theaters"""
    def day(n):
        return time.strftime("%Y-%m-%d", time.localtime(time.time() + n * 86400))

    def one(i, home, season=None, why=""):
        t = title(TITLES[i % len(TITLES)], info=False)
        kind = "tv" if season else "movie"
        name = t.get("title") or t.get("name")
        return dict(t, id=7000 + i, mediaType=kind, title=name, name=name, mediaInfo={"status": 1}, homeDay=home, season=season, reason=why)

    home = [one(0, day(0)), one(8, day(0), 3), one(1, day(2), why="From the director of The Harbor"), one(2, day(2)), one(3, day(3)), one(9, day(4), 2), one(4, day(4)), one(5, day(5))]
    theaters = [one(10 + i, "" if i % 3 == 2 else day(20 + i * 6)) for i in range(12)]
    return {"at": int(time.time()), "building": False, "home": home, "homeAll": home + [one(40 + i, day(6)) for i in range(9)], "theaters": theaters, "theatersAll": theaters + [one(60 + i, "") for i in range(14)]}


def cover(i):
    return "https://image.tmdb.org/t/p/w342" + TITLES[i % len(TITLES)][4]


def songs(first, many):
    return [{"id": first + i, "title": f"Song {first + i}", "artist": f"The Band {i % 4 + 1}", "album": "An album", "album_id": 50 + i, "cover": cover(i), "seconds": 200} for i in range(many)]


def book(i):
    return {"key": f"b{i}", "name": f"Book {i}", "author": f"Writer {i % 3 + 1}", "year": 2020, "cover": cover(i), "line": f"The Tide, book {i + 2}", "desc": "A quiet book about the sea."}


def manga(i):
    return {"id": i + 1, "name": f"Manga {i + 1}", "cover": cover(i), "year": 2020, "desc": "A story."}


def anime(i):
    return {"id": i + 1, "idMal": i + 1, "titles": [f"Anime {i + 1}"], "format": "MOVIE" if i % 5 == 3 else "TV", "year": 2026 - i % 4, "score": 80, "malScore": 7.6 + i % 3 / 2, "episodes": 12,
            "status": "RELEASING", "cover": cover(i), "banner": None, "story": "A story.", "age": "R+" if i % 7 == 4 else "PG-13"}


def lists(path, query):
    """Requests' music, books, manga and anime lists, which Tower makes; None = not one of them"""
    if path == "/api/music/discover":
        return {"songs": songs(1, 20), "trending": [{"id": 1, "genre": "Rock", "songs": songs(30, 20)}], "new": [], "picks": [], "artists": [], "albums": [],
                "because": [{"artist": "The Band 1", "played": True, "song": "Song 1", "songs": songs(60, 6)}], "genres": [{"id": 1, "name": "Rock"}, {"id": 2, "name": "Pop"}, {"id": 3, "name": "Jazz"}]}
    if path == "/api/music/genre":
        albums = [{"id": 500 + i, "title": f"Album {i + 1}", "artist": "The Band 2", "cover": cover(i + 3), "year": "2025", "type": "album", "songs": 11} for i in range(12)]
        return {"genre": {"id": 2, "name": "Pop"}, "songs": songs(200, 20), "albums": albums, "new": albums[6:], "artists": [{"id": 900 + i, "name": f"The Band {i + 1}", "picture": cover(i)} for i in range(8)]}
    if path == "/api/music/status":
        song = {"artist": "The Band 1", "album": "An album", "bar": 0, "bad": False, "can_retry": True, "why": ""}
        return {"requests": [
            dict(song, id="m1", kind="album", title="Low Season", cover=cover(4), words="Looking for a good copy", pill="looking", who="demo", days=2, ready=False, waiting=False),
            dict(song, id="m2", kind="song", title="Night Drive", cover=cover(7), words="Ready to play", pill="ready", state="ready", who="demo", days=1, ready=True, waiting=False),
            dict(song, id="m3", kind="song", title="Static", cover=cover(2), words="Asked", pill="asked", who="Ann", days=0, ready=False, waiting=True)],
            "playlists": [], "problems": [], "drop_folder": "Media/Music Drop", "drop_lines": [],
            "tidy": {"folders": ["SoulSync", "Old Music"], "running": False, "mode": None, "result": "12 songs would move.",
                     "lines": ["Queen/x.mp3 > Queen/A Night at the Opera/01 - Song.mp3"], "undo_files": ["last.json"]}}
    if path == "/api/books/discover":
        return {"hero": book(0), "top10": [dict(book(i), rank=i + 1) for i in range(10)], "rows": [
            {"key": "series", "title": "Series to finish", "items": [book(i) for i in range(10, 18)]}, {"key": "authors", "title": "By authors you read", "items": [book(i) for i in range(20, 28)]},
            {"key": "genres", "title": "Genres", "genres": [{"slug": "f", "name": "Fantasy", "color": "#333344"}, {"slug": "r", "name": "Romance", "color": "#443333"}]}]}
    if path.startswith("/api/books/discover/genre/"):
        return {"name": "Fantasy", "hero": book(30), "top10": [dict(book(i), rank=i + 1) for i in range(30, 40)], "rows": [{"key": "more", "title": "More to read", "items": [book(i) for i in range(40, 55)]}]}
    if path in ("/api/books/requests", "/api/books/manga/requests"):
        mine = [] if "manga" in path else [{"id": "k1", "key": "b3", "name": "Iron Lake", "author": "Writer 1", "cover": cover(6), "types": ["ebook"], "state": "waiting", "words": "Asked, waiting", "who": "demo"}]
        return {"mine": mine, "waiting": [], "others": [], "connected": True}
    if path == "/api/books/manga/discover":
        return {"rows": [{"name": "Trending", "items": [manga(i) for i in range(20)]}, {"name": "Popular", "items": [manga(i) for i in range(20, 40)]}], "genres": ["Action", "Comedy", "Romance"]}
    if path == "/api/books/manga/genre":
        return {"items": [manga(i) for i in range(20)]}
    if path == "/api/anime/requests":
        first = {"top": 0, "upcoming": 40}.get(query.get("list", [""])[0], 100)
        return {"items": [] if query.get("list") == ["week"] else [anime(first + i) for i in range(30)]}
    return None


class Front(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, fmt, *args):
        print(fmt % args, flush=True)

    def say(self, status, body, headers):
        self.send_response(status)
        for k, v in headers:
            self.send_header(k, v)
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        if self.command != "HEAD":
            self.wfile.write(body)

    def go(self):
        body = self.rfile.read(int(self.headers.get("Content-Length") or 0))
        at = urlsplit(self.path)
        if "/JellyfinEnhanced/" in at.path:
            path = at.path.split("/JellyfinEnhanced/", 1)[1]
            got = answer(path[len("jellyseerr"):], parse_qs(at.query)) if path.startswith("jellyseerr") else {}
            return self.say(200 if got is not None else 404, json.dumps(got or {}).encode(), [("Content-Type", "application/json")])
        if at.path.startswith("/pretend/picks/"):  # (the robot chooses)
            HAS["picks"] = at.path.rsplit("/", 1)[1]
            return self.say(200, b"{}", [])
        if at.path == "/api/requests/foryou" and HAS["picks"] != "own":
            return self.say(404, b'{"error": "Tower\'s helper isn\'t up to date yet."}', [("Content-Type", "application/json")])
        if at.path == "/api/requests/coming":
            return self.say(200, json.dumps(coming()).encode(), [("Content-Type", "application/json")])
        if at.path == "/api/requests/foryou":
            return self.say(200, json.dumps(for_you()).encode(), [("Content-Type", "application/json")])
        if at.path == "/api/requests/foryou/no" and self.command == "GET":
            return self.say(200, b'{"items": [{"key": "movie:13", "title": "Forrest Gump", "at": 5}, {"key": "films:9", "title": "The Lake films", "at": 3, "all": true}]}', [("Content-Type", "application/json")])
        if at.path == "/api/requests/foryou/no":
            return self.say(200, json.dumps({"ok": True, "all": bool(json.loads(body or b"{}").get("all"))}).encode(), [("Content-Type", "application/json")])
        listed = lists(at.path, parse_qs(at.query)) if self.command == "GET" else None
        if listed is not None:
            return self.say(200, json.dumps(listed).encode(), [("Content-Type", "application/json")])
        skip = ("host", "connection", "accept-encoding", "content-length")
        ask = urllib.request.Request(BEHIND[self.server.server_port] + self.path, data=body or None, method=self.command, headers={k: v for k, v in self.headers.items() if k.lower() not in skip})
        try:
            got = urllib.request.urlopen(ask, timeout=60)
        except urllib.error.HTTPError as e:
            got = e
        except OSError:
            return self.say(502, b"", [])
        with got:
            data = got.read()
            kept = [(k, v) for k, v in got.headers.items() if k.lower() not in ("content-length", "transfer-encoding", "connection")]
            self.say(got.status, data.replace(b'"IsAdministrator":false', b'"IsAdministrator":true'), kept)

    do_GET = do_POST = do_DELETE = do_HEAD = do_PUT = go


if __name__ == "__main__":
    for port in BEHIND:
        threading.Thread(target=ThreadingHTTPServer(("0.0.0.0", port), Front).serve_forever).start()
