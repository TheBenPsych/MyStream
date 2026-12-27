#!/usr/bin/env python3
"""A pretend book shelf for the test robots: made-up ebooks, audiobooks and a manga, some of them started.

Writes real files where Tower's helper looks (/media/Books, /media/Audiobooks, /media/Manga) and what the helper would
have looked up about them (/booksdata), so the Books page can be seen as it looks at home. Everything in it is invented;
nothing comes from Tower or from the internet. Run it before the helper starts.

Usage: pretend_books.py <the test Jellyfin, like http://127.0.0.1:8096>   (or: pretend_books.py user <an account's id>)
"""

import json
import os
import random
import shutil
import struct
import subprocess
import sys
import time
import urllib.request
import zipfile
import zlib

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "server"))
import benflix_books as books  # noqa: E402

DAY = 86400
NOW = int(time.time())
DATA = "/booksdata"

# (name, writer, series, number, year, pages, genres, score, colour, days here, story)
SHELF = [
    ("A Map of Snow", "Elin Marsh", "The White Maps", 1, 2017, 288, ["Fantasy"], 4.2, (150, 180, 215), 90, "A mapmaker's apprentice is sent north to draw a valley that nobody has come back from."),
    ("The Cartographer's Winter", "Elin Marsh", "The White Maps", 2, 2019, 301, ["Fantasy"], 4.3, (28, 52, 120), 60, "Ilse draws maps for a country at peace. Then the villages she draws begin to go missing."),
    ("The Low Lamp", "Joan Okafor", "The Long Shore", 1, 2014, 340, ["History"], 4.0, (180, 170, 150), 80, "One stretch of coast, told by the people who keep its light."),
    ("Tidewater", "Joan Okafor", "The Long Shore", 2, 2016, 352, ["History"], 4.4, (120, 160, 165), 70, "A lighthouse keeper's daughter finds a name in the log that should not be there."),
    ("The Salt House", "Joan Okafor", "The Long Shore", 3, 2018, 366, ["History"], 4.1, (130, 40, 90), 50, "Two sisters inherit a house that the tide visits."),
    ("Last Boat Out", "Joan Okafor", "The Long Shore", 4, 2021, 371, ["History"], 4.3, (60, 60, 130), 30, "The last keeper of the light has to decide who gets a seat."),
    ("The Long Dark", "N. Aldous", "Deep Signal", 1, 2015, 410, ["Science fiction"], 4.2, (16, 70, 76), 100, "A freighter hears its own distress call, eleven days early."),
    ("Quiet Engines", "N. Aldous", "Deep Signal", 2, 2017, 398, ["Science fiction"], 4.0, (60, 40, 100), 95, "The crew that came home is not quite the crew that left."),
    ("Six Bad Picnics", "Pia Holm", "", None, 2021, 164, ["Humor"], 4.1, (235, 205, 70), 12, "One family, one tartan blanket, and six chances to have a nice day out."),
    ("The Wrong House", "Pia Holm", "", None, 2018, 210, ["Humor"], 3.9, (225, 220, 205), 25, "A piano is delivered next door. Nobody wants to be the one to say so."),
    ("Small Hours", "R. K. Dunn", "", None, 2020, 330, ["Mystery", "Humor"], 4.2, (240, 180, 40), 9, "The night porter of a tired hotel solves things, mostly by accident."),
    ("Iron Lake", "Sam Whitlock", "", None, 2012, 280, ["Mystery", "Thriller"], 4.0, (110, 30, 55), 6, "A town drains its lake and wishes it hadn't."),
    ("Dry Country", "Sam Whitlock", "", None, 2010, 265, ["Mystery"], 3.8, (225, 180, 130), 40, "A sheriff, a well and a very long list of names."),
    ("The Glass Orchard", "Tomas Vire", "", None, 2019, 312, ["Fantasy"], 4.5, (20, 110, 90), 4, "Every tree remembers one person. Somebody is cutting them down."),
    ("Breath", "Tomas Vire", "", None, 2022, 190, ["Science", "Biography"], 4.6, (20, 90, 150), 2, "A free diver writes about the four minutes that changed how he lives."),
    ("A Field Guide to Leaving", "Maya Brandt", "", None, 2023, 176, ["Biography"], 4.3, (215, 215, 195), 3, "Letters from eleven kitchens in eleven countries."),
    ("Dust and Honey", "Lena Ortiz", "", None, 2016, 290, ["Romance", "Humor"], 3.9, (205, 100, 40), 18, "A beekeeper and a sign painter share one stall at the market."),
    ("The First Lighthouse", "Joan Okafor", "", None, 2008, 420, ["History", "Biography"], 4.0, (90, 100, 120), 75, "How people learned to leave a light on for strangers."),
]
# (name, writer, chapter names)
LISTEN = [
    ("The Last Signal", "N. Aldous", ["The Second Voice", "Nobody on Deck Four", "What the Radio Said", "A Door in the Dark", "The Last Signal", "Home by Morning"]),
    ("The Cartographer's Winter", "Elin Marsh", ["One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight"]),
]
SAID = [
    "The lamp was older than the house, and the house was older than anyone who could be asked about it.",
    "Ilse unrolled the map on the cold table and set a cup on each corner.",
    "The valley was there, and the river, and the road they had come by.",
    "The village was not.",
    "She had drawn it herself, in good ink, on the first clear day of the year.",
    "Somebody had lit the stove again and gone out without a word.",
    "He counted the steps down to the water, because counting was easier than thinking.",
    "Nobody at the table said anything for a while, and then everybody did.",
    "It rained the way it does in stories, sideways and with an opinion.",
    "By the time the kettle was ready the visitor had changed her mind twice.",
    "\u201cThat is not what I asked,\u201d she said, and moved the lamp a little closer.",
    "There were four boats that morning, and by noon there were three.",
    "The letter had been folded so many times that it came apart in his hands.",
    "They walked back the long way, past the chapel and the closed shop with the blue door.",
]
CHAPTERS = 14


def png(wide, tall, dot):
    rows = b"".join(b"\0" + b"".join(bytes(dot(x, y)) for x in range(wide)) for y in range(tall))
    part = lambda kind, data: struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))  # noqa: E731
    return b"\x89PNG\r\n\x1a\n" + part(b"IHDR", struct.pack(">IIBBBBB", wide, tall, 8, 2, 0, 0, 0)) + part(b"IDAT", zlib.compress(rows, 6)) + part(b"IEND", b"")


def cover(color, square=False):
    """A plain colour with a paler half and a moon, so every book looks different"""
    wide, tall = 120, 120 if square else 180

    def dot(x, y):
        if (x - 80) ** 2 + (y - tall * 0.68) ** 2 < 225:
            return (250, 244, 225)
        if y > tall * 0.55:
            k = (y / tall - 0.55) * 1.2
            return tuple(min(255, int(c * (0.55 + k) + 40 * k)) for c in color)
        return color

    return png(wide, tall, dot)


def manga_page(n):
    """Four boxes on white paper, each with its own grey"""
    wide, tall = 240, 360
    rng = random.Random(n)
    split, row = rng.randint(100, 160), rng.randint(120, 200)
    greys = [rng.randint(20, 210) for _ in range(4)]

    def dot(x, y):
        edge = x < 8 or x > wide - 9 or y < 8 or y > tall - 9 or abs(y - row) < 4 or abs(x - (split if y < row else wide - split)) < 4
        if edge:
            return (255, 255, 255)
        i = (0 if y < row else 2) + (0 if x < (split if y < row else wide - split) else 1)
        g = max(0, min(255, greys[i] + (x + y * 2) // 9 % 60))
        return (g, g, g)

    return png(wide, tall, dot)


def epub(path, row):
    name, writer, series, number, year, _pages, _genres, _score, color, _days, story = row
    rng = random.Random(name)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    page = lambda title, body: f'<?xml version="1.0" encoding="utf-8"?>\n<html xmlns="http://www.w3.org/1999/xhtml"><head><title>{title}</title><style>p {{ margin: 0 }}</style></head><body>{body}</body></html>'  # noqa: E731
    with zipfile.ZipFile(path, "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr("mimetype", "application/epub+zip", zipfile.ZIP_STORED)
        z.writestr("META-INF/container.xml", '<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="OEBPS/book.opf" media-type="application/oebps-package+xml"/></rootfiles></container>')
        z.writestr("OEBPS/cover.png", cover(color))
        files = [("front", "Copyright", "<p>All of this is made up.</p>")]
        for i in range(CHAPTERS):
            said = "".join("<p>" + " ".join(rng.sample(SAID, rng.randint(2, 5))) + "</p>" for _ in range(60))
            files.append((f"c{i + 1}", str(i + 1), f"<h2>{i + 1}</h2>{said}"))
        for key, title, body in files:
            z.writestr(f"OEBPS/{key}.xhtml", page(title, body))
        z.writestr("OEBPS/nav.xhtml", page("Contents", '<nav epub:type="toc" xmlns:epub="http://www.idpf.org/2007/ops"><ol>' + "".join(f'<li><a href="{k}.xhtml">{t}</a></li>' for k, t, _b in files) + "</ol></nav>"))
        inside = f'<meta name="calibre:series" content="{series}"/><meta name="calibre:series_index" content="{number}"/>' if series else ""
        z.writestr(
            "OEBPS/book.opf",
            '<package xmlns="http://www.idpf.org/2007/opf" version="3.0"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/">'
            f"<dc:title>{name}</dc:title><dc:creator>{writer}</dc:creator><dc:date>{year}</dc:date><dc:description>{story}</dc:description><dc:language>en</dc:language>{inside}</metadata><manifest>"
            '<item id="cover" href="cover.png" media-type="image/png" properties="cover-image"/><item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>'
            + "".join(f'<item id="{k}" href="{k}.xhtml" media-type="application/xhtml+xml"/>' for k, _t, _b in files)
            + "</manifest><spine>" + "".join(f'<itemref idref="{k}"/>' for k, _t, _b in files) + "</spine></package>",
        )


def make():
    for d in ("Books", "Audiobooks", "Manga"):
        shutil.rmtree(os.path.join(books.MEDIA, d), ignore_errors=True)
    shutil.rmtree(DATA, ignore_errors=True)
    os.makedirs(DATA, exist_ok=True)
    for row in SHELF:
        path = os.path.join(books.MEDIA, "Books", row[1], row[0], row[0] + ".epub")
        epub(path, row)
        os.utime(path, (NOW - row[9] * DAY,) * 2)
    for name, writer, chapters in LISTEN:
        folder = os.path.join(books.MEDIA, "Audiobooks", writer, name)
        os.makedirs(folder, exist_ok=True)
        with open(os.path.join(folder, "cover.png"), "wb") as f:
            f.write(cover(next((r[8] for r in SHELF if r[0] == name), (16, 70, 76)), square=True))
        for i, c in enumerate(chapters):
            subprocess.run(
                ["ffmpeg", "-loglevel", "error", "-y", "-f", "lavfi", "-i", "anullsrc=r=8000:cl=mono", "-t", str(1500 + i * 130), "-b:a", "8k",
                 "-metadata", f"title={c}", "-metadata", f"artist={writer}", "-metadata", "composer=Mara Quill", os.path.join(folder, f"{i + 1:02d} - {c}.mp3")],
                check=True,
            )
    series = os.path.join(books.MEDIA, "Manga", "Star Diver")
    os.makedirs(series, exist_ok=True)
    with open(os.path.join(series, "series.json"), "w") as f:
        json.dump({"title": "Star Diver", "author": "Rin Asahara", "status": "Still coming out", "story": "Two salvage kids and a dead star that keeps answering the radio.", "genres": ["Adventure"], "year": 2020}, f)
    pages = [manga_page(n) for n in range(6)]
    for c in range(1, 9):
        with zipfile.ZipFile(os.path.join(series, f"Star Diver Chapter {c}.cbz"), "w") as z:
            for n, p in enumerate(pages):
                z.writestr(f"{n + 1:03d}.png", p)


def looked_up():
    """What the helper would have found out about each book on the internet"""
    books.scan()
    known = {row[0]: row for row in SHELF}
    meta = {}
    for t in books._lib["titles"].values():
        row = known.get(t["name"])
        meta[books.meta_key(t)] = {
            "genres": row[6] if row else ["Science fiction"], "subjects": row[6] if row else ["Science fiction"], "pages": row[5] if row else None, "score": row[7] if row else 4.1,
            "votes": 80, "year": row[4] if row else 2020, "desc": row[10] if row else "Two salvage kids and a dead star that keeps answering the radio." if t["kind"] == "manga" else "Somebody answers a radio that was switched off years ago.", "author": t["author"],
        }
    write("meta.json", meta)
    lists = {
        "at": NOW, "nyt_fiction": [{"key": f"ol:L{i}", "name": n, "author": a, "rank": i + 1} for i, (n, a) in enumerate([("Dust and Honey", "Lena Ortiz"), ("Dry Country", "Sam Whitlock"), ("The Wrong House", "Pia Holm")])],
        "awards": [{"key": "ol:A1", "name": "The Long Dark", "author": "N. Aldous", "award": "Northern Prize 2016"}],
        "series_next": {"The White Maps": {"at": NOW, "v": 2, "books": [{"key": "hc:1", "name": "The Ember Road", "author": "Elin Marsh", "pos": 3, "year": 2022, "cover": None}]}},
    }
    write("lists.json", lists)


def start_some(user):
    """The account has read some, is in the middle of others and hasn't touched the rest"""
    at = {(t["name"], t["kind"]): t for t in books._lib["titles"].values()}
    place, done, finished, opened = {}, {}, {}, {}

    def begin(name, kind, days, **where):
        t = at[(name, kind)]
        place[t["id"]] = dict(where, at=NOW - days * DAY)
        opened[t["id"]] = NOW - days * DAY

    begin("The Cartographer's Winter", "book", 0, pct=0.52, chapter=8, cpos=0.4)
    begin("The Last Signal", "audiobook", 1, pct=0.4, pos=4100, file=2, cpos=900, chapter=2)
    begin("Small Hours", "book", 2, pct=0.12, chapter=2, cpos=0.7)
    manga = at[("Star Diver", "manga")]
    for v in manga["vols"][:2]:
        done[v] = NOW - 3 * DAY
    place[manga["vols"][2]] = {"page": 3, "pages": 6, "pct": 0.5, "at": NOW - 3 * DAY}
    place[manga["id"]] = {"vol": manga["vols"][2], "pct": 0.5, "at": NOW - 3 * DAY}
    opened[manga["id"]] = NOW - 3 * DAY
    for name, days in (("A Map of Snow", 20), ("The Low Lamp", 4), ("Quiet Engines", 45), ("The Long Dark", 60)):
        finished[at[(name, "book")]["id"]] = NOW - days * DAY
    os.makedirs(os.path.join(DATA, "users"), exist_ok=True)
    write(f"users/{user}.json", {"place": place, "done": done, "finished": finished, "opened": opened, "want": {at[("Breath", "book")]["id"]: {"at": NOW}}})


def write(name, data):
    with open(os.path.join(DATA, name), "w") as f:
        json.dump(data, f)


def account(server):
    ask = urllib.request.Request(
        server + "/Users/AuthenticateByName", data=json.dumps({"Username": "demo", "Pw": ""}).encode(),
        headers={"Content-Type": "application/json", "X-Emby-Authorization": 'MediaBrowser Client="robot", Device="robot", DeviceId="books", Version="1"'},
    )
    with urllib.request.urlopen(ask, timeout=30) as r:
        return json.load(r)["User"]["Id"]


if __name__ == "__main__":
    make()
    looked_up()
    start_some(sys.argv[2] if sys.argv[1] == "user" else account(sys.argv[1]))
    print(f"A shelf with {len(books._lib['titles'])} pretend books")
