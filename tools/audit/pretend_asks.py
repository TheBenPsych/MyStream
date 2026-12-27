#!/usr/bin/env python3
"""A pretend Requests (Seerr behind the Jellyfin Enhanced plugin) for the test robots.

It stands in front of the private test Jellyfin: everything is passed on, except the Requests addresses, which get
made-up answers with an ask in every place it can be in (waiting, looking, found, coming, stuck, ready, said no).
The robot's account is an admin here, so Manage shows too. Nothing is saved and nothing on Tower is used.

Usage: pretend_asks.py <port> <the real Jellyfin, like http://127.0.0.1:8096>
"""

import json
import re
import sys
import time
import urllib.error
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlsplit

PORT, REAL = int(sys.argv[1]), sys.argv[2].rstrip("/")
DAY = 86400
ME = 7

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
            media["downloadStatus"] = [{"title": row[2], "size": 1000, "sizeLeft": 1000 - percent * 10, "status": "downloading", "timeLeft": "00:20:00"}]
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
        found = [title(t) for t in TITLES if kind in (None, t[1])] if query.get("page", ["1"]) == ["1"] else []
        return {"page": 1, "totalPages": 1, "totalResults": len(found), "results": found}
    return {}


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
        skip = ("host", "connection", "accept-encoding", "content-length")
        ask = urllib.request.Request(REAL + self.path, data=body or None, method=self.command, headers={k: v for k, v in self.headers.items() if k.lower() not in skip})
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
    ThreadingHTTPServer(("0.0.0.0", PORT), Front).serve_forever()
