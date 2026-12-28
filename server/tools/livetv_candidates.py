"""Plays every English channel the free lists carry, in and out of the line-up, down to a real video piece, and
writes what plays to /tmp/benflix-livetv/candidates.json. It changes nothing; it is how channels are picked for
benflix_livetv_lineup.py. Run by hand: python server/tools/livetv_candidates.py"""

import collections
import json
import os
import re
import sys
import threading
import time
import urllib.error
import urllib.parse
import xml.etree.ElementTree as ET
from concurrent.futures import ThreadPoolExecutor

sys.path.insert(0, os.path.join(os.path.dirname(__file__), ".."))
import benflix_livetv as lt  # noqa: E402

# The other English-speaking countries' lists of the same services
OTHERS = [
    ("pluto_ca", "/plutotv_ca.m3u", "/PlutoTV/ca.xml.gz"),
    ("pluto_gb", "/plutotv_gb.m3u", "/PlutoTV/gb.xml.gz"),
    ("samsung_ca", "/samsungtvplus_ca.m3u", "/SamsungTVPlus/ca.xml.gz"),
    ("samsung_gb", "/samsungtvplus_gb.m3u", "/SamsungTVPlus/gb.xml.gz"),
    ("plex_ca", "/plex_ca.m3u", "/Plex/ca.xml.gz"),
    ("plex_gb", "/plex_gb.m3u", "/Plex/gb.xml.gz"),
    ("plex_au", "/plex_au.m3u", "/Plex/au.xml.gz"),
]
SLOW = threading.Semaphore(3)  # Plex and Tubi answer "too many at once" when asked quickly


def plays(url):
    """"" when a real piece of video comes back, else why not."""
    try:
        for step in range(4):
            status, final, data = lt._get(url, limit=512 * 1024, timeout=12)
            if status != 200 or not data:
                return f"answer {status}"
            if data[:7] != b"#EXTM3U":
                if step == 0 and data[:1] != b"\x47":
                    return "not video"
                return "" if len(data) > 1000 and data[:1] not in (b"<", b"{") else "not video"
            lines = [x.strip() for x in data.decode("utf-8", "replace").splitlines()]
            places = [x for x in lines if x and not x.startswith("#")]
            if not places:
                return "empty list"
            sizes = any(x.startswith("#EXT-X-STREAM-INF") for x in lines)
            url = urllib.parse.urljoin(final, places[0] if sizes else places[-1])
        return "too deep"
    except urllib.error.HTTPError as e:
        return f"answer {e.code}"
    except Exception as e:
        return type(e).__name__


def patient(url):
    slow = "plex" in url or "tubi" in url
    for wait in (0, 4, 15, 40):
        time.sleep(wait)
        if slow:
            with SLOW:
                why = plays(url)
        else:
            why = plays(url)
        if why != "answer 429":
            break
    return why


def shows(data):
    """{channel id: its next shows, and the languages its guide is written in}"""
    out = {}
    if not data:
        return out
    now = time.strftime("%Y%m%d%H%M%S", time.gmtime())
    import io

    for _, el in ET.iterparse(io.BytesIO(data), events=("end",)):
        if el.tag != "programme":
            continue
        got = out.setdefault(el.get("channel"), [])
        title = el.find("title")
        if title is not None and title.text and (el.get("stop") or "")[:14] > now and len(got) < 6:
            got.append([title.text.strip(), title.get("lang") or "", (el.findtext("desc") or "")[:160], el.get("start"), el.get("stop")])
        el.clear()
    return out


def main():
    chans, guides = [], {}
    lists = [(k, u, g) for k, _, u, g in lt.SOURCES] + [(k, lt.PLAYLISTS + u, lt.GUIDES + g) for k, u, g in OTHERS]
    for key, url, guide in lists:
        _, _, data = lt._get(url, timeout=60)
        found, named = lt.parse_m3u(data.decode("utf-8", "replace"), key)
        guides[key] = guide or named
        chans += [c for c in found if lt.wanted(c)]
        print(key, len(found), flush=True)
    guide_data = {k: shows(d) for k, (d, _) in lt.load_guides(guides).items()}
    lineup = {lt._key(n) for names in lt.LINEUP.values() for n in names}
    groups = collections.OrderedDict()
    for c in chans:
        c["shows"] = guide_data.get(c["source"], {}).get(c["id"], [])
        if lt._key(c["name"]):
            groups.setdefault(lt._key(c["name"]), []).append(c)

    def check(item):
        key, copies = item
        tried, good = [], None
        for c in sorted(copies, key=lambda c: "plex" in c["source"] or "tubi" in c["source"])[:6]:
            why = patient(c["url"])
            tried.append([c["source"], why])
            if not why:
                good = c
                break
        c = next((x for x in copies if x["shows"]), good or copies[0])
        return {
            "key": key, "name": lt.tidy_name(copies[0]["name"]), "in_lineup": key in lineup, "plays": bool(good),
            "source": (good or copies[0])["source"], "sources": sorted({x["source"] for x in copies}),
            "ids": sorted({x["id"] for x in copies}), "group": sorted({x["group"] for x in copies}),
            "logo": c["logo"], "shows": c["shows"], "tried": tried,
        }

    with ThreadPoolExecutor(max_workers=64) as pool:
        out = list(pool.map(check, groups.items()))
    os.makedirs(lt.DIR, exist_ok=True)
    with open(os.path.join(lt.DIR, "candidates.json"), "w") as f:
        json.dump(out, f)
    for part in (True, False):
        some = [r for r in out if r["in_lineup"] == part]
        print("in the line-up" if part else "not in it", len(some), "play:", sum(r["plays"] for r in some))
    print(collections.Counter(r["source"] for r in out if r["plays"] and not r["in_lineup"]))
    print(collections.Counter(re.sub(r"\d{6,}", "", r["tried"][-1][1]) for r in out if not r["plays"]).most_common(12))


main()
