#!/usr/bin/env python3
"""Twelve pretend live channels and their guide for the robots' Jellyfin (see test_server.sh).

Makes a minute of picture that loops for ever as a live stream, a channel list (M3U) and a guide (XMLTV), serves them
from this computer on port 8095, and tells Jellyfin about them. Nothing here comes from Tower or from the internet.
Usage: live_channels.py <jellyfin address> <token> <media dir>
       live_channels.py serve <folder>            (what the line above starts by itself)
"""
import datetime
import http.server
import json
import os
import subprocess
import sys
import time
import urllib.request

PORT = 8095
SECONDS = 4
# How Jellyfin, inside Docker, reaches this computer
HOST = os.environ.get("LIVE_HOST", "http://172.17.0.1:%d" % PORT)
CHANNELS = [
    (101, "Robot News", "News", ["Morning Report", "The Long Interview", "Weather and Roads"]),
    (102, "Robot World News", "News", ["The Evening Report", "Late Headlines"]),
    (301, "Robot Movies", "Movie", ["A Quiet Winter", "The Last Ferry Home"]),
    (302, "Robot Late Movies", "Movie", ["Big Buck Bunny", "Salt Road"]),
    (501, "Night Desk", "Drama", ["The Night Desk"]),
    (901, "Robot Comedy", "Comedy", ["Two Left Feet", "The Night Desk", "Two Left Feet"]),
    (1401, "Robot Kids", "Kids", ["Paper Boats", "Story Time", "Bear Next Door"]),
    (1801, "Robot Space", "Drama", ["Station Nine: The Long Way Round to the Other Side", "Signal"]),
    (2101, "Robot Nature", "Documentary", ["Rivers of Ice", "Night Garden"]),
    (2601, "Robot 80s", "Music", ["Songs of the 80s"]),
    (2801, "Robot Rain", "Relax", ["Rainy Cottage"]),
    (2802, "Robot Fireplace", "Relax", ["Crackling Fire"]),
]


class Channel(http.server.SimpleHTTPRequestHandler):
    """The channel list, the guide and the live picture, open to any page like most real channels"""

    extensions_map = {**http.server.SimpleHTTPRequestHandler.extensions_map,
                      ".m3u8": "application/vnd.apple.mpegurl", ".ts": "video/mp2t"}

    def end_headers(self):
        self.send_header("Access-Control-Allow-Origin", "*")
        super().end_headers()

    def log_message(self, *_):
        pass


def call(jellyfin, token, method, path, body=None):
    request = urllib.request.Request(
        jellyfin + path,
        method=method,
        data=None if body is None else json.dumps(body).encode(),
        headers={"X-Emby-Token": token, "Authorization": 'MediaBrowser Client="robot", Device="robot", DeviceId="robot", Version="1", Token="%s"' % token,
                 "Content-Type": "application/json"},
    )
    with urllib.request.urlopen(request, timeout=30) as answer:
        text = answer.read()
    return json.loads(text) if text else None


def make_files(folder):
    os.makedirs(folder, exist_ok=True)
    subprocess.run(
        ["ffmpeg", "-loglevel", "error", "-y", "-f", "lavfi", "-i", "testsrc2=size=1280x720:rate=24:duration=60",
         "-f", "lavfi", "-i", "sine=frequency=500:duration=60", "-c:v", "libx264", "-preset", "ultrafast",
         "-pix_fmt", "yuv420p", "-g", str(24 * SECONDS), "-keyint_min", str(24 * SECONDS), "-sc_threshold", "0", "-c:a", "aac",
         os.path.join(folder, "minute.mp4")],
        check=True,
    )
    lines, guide = ["#EXTM3U"], ['<?xml version="1.0" encoding="UTF-8"?>', "<tv>"]
    now = datetime.datetime.now(datetime.timezone.utc).replace(second=0, microsecond=0)
    stamp = lambda t: t.strftime("%Y%m%d%H%M%S +0000")
    for number, name, _, _ in CHANNELS:
        lines += ['#EXTINF:-1 tvg-id="r%d" tvg-chno="%d" tvg-name="%s",%s' % (number, number, name, name),
                  "%s/live.m3u8?c=%d" % (HOST, number)]
        guide.append('<channel id="r%d"><display-name>%s</display-name></channel>' % (number, name))
    for place, (number, _, kind, shows) in enumerate(CHANNELS):
        start, turn = now - datetime.timedelta(minutes=12 + place * 5), 0
        while start < now + datetime.timedelta(hours=12):
            end = start + datetime.timedelta(minutes=[30, 60, 90][(turn + place) % 3])
            guide.append(
                '<programme start="%s" stop="%s" channel="r%d"><title>%s</title><desc>A pretend show for the robots, '
                "long enough to fill two lines on a TV so the page can be checked.</desc><category>%s</category></programme>"
                % (stamp(start), stamp(end), number, shows[turn % len(shows)], kind))
            start, turn = end, turn + 1
    guide.append("</tv>")
    with open(os.path.join(folder, "channels.m3u"), "w") as f:
        f.write("\n".join(lines) + "\n")
    with open(os.path.join(folder, "guide.xml"), "w") as f:
        f.write("\n".join(guide) + "\n")


def serve(folder):
    """Plays the minute over and over at normal speed, with a clock that only goes up, like a real channel"""
    os.chdir(folder)
    subprocess.Popen(
        ["ffmpeg", "-loglevel", "error", "-y", "-re", "-stream_loop", "-1", "-i", "minute.mp4", "-c", "copy",
         "-f", "hls", "-hls_time", str(SECONDS), "-hls_list_size", "8", "-hls_flags", "delete_segments", "live.m3u8"],
        stdin=subprocess.DEVNULL,
    )
    http.server.ThreadingHTTPServer(("0.0.0.0", PORT), Channel).serve_forever()


def main(jellyfin, token, media):
    folder = os.path.join(media, "live")
    make_files(folder)
    subprocess.Popen(
        [sys.executable, os.path.abspath(__file__), "serve", folder],
        stdin=subprocess.DEVNULL, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, start_new_session=True,
    )
    time.sleep(1)
    call(jellyfin, token, "POST", "/LiveTv/TunerHosts", {"Type": "m3u", "Url": HOST + "/channels.m3u", "TunerCount": 0, "AllowHWTranscoding": False})
    call(jellyfin, token, "POST", "/LiveTv/ListingProviders?validateListings=false&validateLogin=false",
         {"Type": "xmltv", "Path": HOST + "/guide.xml", "EnableAllTuners": True,
          "MovieCategories": ["Movie"], "NewsCategories": ["News"], "KidsCategories": ["Kids"], "SportsCategories": ["Sports"]})
    task = next(t for t in call(jellyfin, token, "GET", "/ScheduledTasks") if t["Key"] == "RefreshGuide")
    call(jellyfin, token, "POST", "/ScheduledTasks/Running/" + task["Id"])
    for _ in range(30):
        time.sleep(2)
        found = call(jellyfin, token, "GET", "/LiveTv/Channels")["TotalRecordCount"]
        shows = call(jellyfin, token, "GET", "/LiveTv/Programs?limit=1")["TotalRecordCount"]
        if found >= len(CHANNELS) and shows:
            print("Live TV ready with %d channels and %d shows" % (found, shows))
            return
    raise SystemExit("The channels never showed up (%d found)" % found)


if sys.argv[1] == "serve":
    serve(sys.argv[2])
else:
    main(*sys.argv[1:4])
