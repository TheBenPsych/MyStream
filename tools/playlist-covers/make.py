#!/usr/bin/env python3
"""Makes server/web/playlist-covers.json: the drawn covers for music playlists (Ben 2026-12-14).

One file for the browser AND the app (the app build copies it into its assets), so a drawing only ever
changes here. Each drawing is plain SVG shapes on a 100x100 square; the bottom left is kept quiet for the
name. Shapes never use the background colour, so Change cover can put any colour behind any drawing.
Ids start with ID_ : the browser swaps that for a number so two covers on a page never share an id.

Run:  python3 tools/playlist-covers/make.py
"""
import json
import math
import os

G = ('<linearGradient id="ID_g" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#A55BE0"/>'
     '<stop offset=".55" stop-color="#3D8BF2"/><stop offset="1" stop-color="#37D6C8"/></linearGradient>')
GF = "url(#ID_g)"
MFY = "#0D1030"


def f(v):
    return ("%.2f" % v).rstrip("0").rstrip(".")


def spark(x, y, r, fill, op=1):
    a = r * .14
    return (f'<path d="M{f(x)} {f(y - r)}Q{f(x + a)} {f(y - a)} {f(x + r)} {f(y)}Q{f(x + a)} {f(y + a)} {f(x)} {f(y + r)}'
            f'Q{f(x - a)} {f(y + a)} {f(x - r)} {f(y)}Q{f(x - a)} {f(y - a)} {f(x)} {f(y - r)}Z" fill="{fill}" fill-opacity="{op}"/>')


def heart(x, y, s, fill, op=1):
    return (f'<path transform="translate({x} {y}) scale({s})" d="M0 28C-30 8-36-8-28-18C-20-28-6-26 0-14C6-26 20-28 28-18C36-8 30 8 0 28Z" '
            f'fill="{fill}" fill-opacity="{op}"/>')


def crescent(cx, cy, r, bx, by, br, fill):
    """The part of circle (cx, cy, r) that circle (bx, by, br) does not cover, as one path"""
    d = math.hypot(bx - cx, by - cy)
    a = (r * r - br * br + d * d) / (2 * d)
    h = math.sqrt(r * r - a * a)
    mx, my = cx + a * (bx - cx) / d, cy + a * (by - cy) / d
    p1 = (mx + h * (by - cy) / d, my - h * (bx - cx) / d)
    p2 = (mx - h * (by - cy) / d, my + h * (bx - cx) / d)
    return f'<path d="M{f(p1[0])} {f(p1[1])}A{r} {r} 0 1 0 {f(p2[0])} {f(p2[1])}A{br} {br} 0 0 1 {f(p1[0])} {f(p1[1])}Z" fill="{fill}"/>'


def rays(cx, cy, n, wide, fill, op):
    out = ""
    for i in range(n):
        a, b = math.radians(i * 360 / n), math.radians(i * 360 / n + wide)
        out += (f'<polygon points="{cx},{cy} {f(cx + 130 * math.cos(a))},{f(cy + 130 * math.sin(a))} '
                f'{f(cx + 130 * math.cos(b))},{f(cy + 130 * math.sin(b))}" fill="{fill}" fill-opacity="{op}"/>')
    return out


def flower(x, y, s):
    p = "".join(f'<ellipse cx="0" cy="-8" rx="5.2" ry="8" transform="rotate({i * 72})" fill="#FFC7D6"/>' for i in range(5))
    return f'<g transform="translate({x} {y}) scale({s})">{p}<circle r="3" fill="#C9303A"/></g>'


def note(x, y, fill):
    return (f'<ellipse cx="{x}" cy="{y}" rx="5" ry="3.8" transform="rotate(-20 {x} {y})" fill="{fill}"/>'
            f'<rect x="{f(x + 3.4)}" y="{y - 21}" width="1.8" height="21" fill="{fill}"/>')


def keys():
    k = "".join(f'<rect x="{8 + i * 13}" y="14" width="11.6" height="50" rx="1.5" fill="#F7EBD0"/>' for i in range(8))
    k += "".join(f'<rect x="{f(16.5 + i * 13)}" y="14" width="8" height="30" rx="1.2" fill="#082B28"/>' for i in (0, 1, 3, 4, 5))
    return k


def bars():
    h = [22, 38, 30, 52, 44, 58, 34, 46, 26]
    lines = "".join(f'<line x1="50" y1="-6" x2="{-20 + i * 23}" y2="100" stroke="{"#F706CF" if i % 2 else "#2DE2E6"}" '
                    f'stroke-opacity=".28" stroke-width="1.2"/>' for i in range(7))
    b = "".join(f'<rect x="{f(10 + i * 9.2)}" y="{68 - v}" width="6.2" height="{v}" rx="3.1" fill="url(#ID_e)"/>' for i, v in enumerate(h))
    return ('<defs><linearGradient id="ID_e" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#F706CF"/>'
            '<stop offset="1" stop-color="#2DE2E6"/></linearGradient></defs>' + lines + b)


def sunrays():
    return "".join(f'<rect x="60" y="1" width="4" height="9" rx="2" fill="#FFD23F" transform="rotate({i * 30} 62 38)"/>' for i in range(12))


def staff():
    return "".join(f'<path d="M-4 {22 + i * 8}C24 {10 + i * 8} 60 {40 + i * 8} 104 {20 + i * 8}" fill="none" stroke="#E9C46A" '
                   f'stroke-opacity=".55" stroke-width="1.2"/>' for i in range(5))


def sky(top, low, sun_y, sun, water="#141640", glint="#FFC857", moon=False):
    body = (crescent(62, 30, 15, 69, 25, 13, sun) + spark(30, 18, 4, "#fff", .8) + spark(86, 44, 3, "#fff", .6) + spark(44, 40, 2.5, "#fff", .5)
            if moon else f'<circle cx="62" cy="{sun_y}" r="17" fill="{sun}"/>')
    return (f'<defs><linearGradient id="ID_s" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="{top}"/>'
            f'<stop offset="1" stop-color="{low}"/></linearGradient></defs><rect width="100" height="58" fill="url(#ID_s)"/>{body}'
            f'<rect y="58" width="100" height="42" fill="{water}"/><rect x="50" y="63" width="24" height="2" rx="1" fill="{glint}" fill-opacity=".8"/>'
            f'<rect x="55" y="69" width="14" height="2" rx="1" fill="{glint}" fill-opacity=".5"/><rect x="59" y="75" width="6" height="2" rx="1" fill="{glint}" fill-opacity=".3"/>')


WAVES = "".join(f'<path d="M-4 {30 + i * 13}C22 {16 + i * 13} 44 {46 + i * 13} 68 {30 + i * 13}S96 {22 + i * 13} 104 {32 + i * 13}V100H-4Z" '
                f'fill="#fff" fill-opacity=".08"/>' for i in range(4))

# ---- your playlists: (key, name in the picker, colour, words in a playlist's name that pick it, shapes) ----
YOURS = [
    ("liked", "Hearts", "#17123A", [],
     f'<defs>{G}</defs>{heart(62, 44, 1.75, "#fff", .06)}{heart(58, 42, 1.02, GF)}{spark(20, 18, 6, "#fff", .8)}{spark(88, 76, 4, "#fff", .5)}'),
    ("kpop", "Light stick", "#7655DC", ["k-pop", "kpop", "k pop", "korean"],
     '<g transform="translate(10 2) rotate(-30 50 30)"><rect x="45.5" y="44" width="9" height="46" rx="4.5" fill="#EDE7FF"/>'
     '<circle cx="50" cy="30" r="25" fill="none" stroke="#fff" stroke-opacity=".28" stroke-width="2"/><circle cx="50" cy="30" r="19" fill="#B9F5E1"/>'
     f'<g transform="rotate(30 50 30)">{heart(50, 29, .34, "#FF7EBE")}</g></g>{heart(17, 22, .2, "#FF9CCB")}{spark(86, 14, 6, "#fff")}'
     f'{spark(20, 52, 4.5, "#fff", .8)}{heart(40, 14, .12, "#FFD3E8")}'),
    ("jpop", "Rising sun", "#E5484D", ["j-pop", "jpop", "j pop", "japanese", "anime", "city pop", "vocaloid"],
     f'{rays(68, 36, 12, 13, "#000", .12)}<circle cx="68" cy="36" r="21" fill="#FFF4EA"/>{flower(24, 24, 1)}{flower(92, 78, .7)}'),
    ("pop", "Bubbles", "#BF2478", ["pop", "hits", "top 40", "charts"],
     f'<circle cx="72" cy="28" r="36" fill="#E3479A"/><circle cx="40" cy="50" r="20" fill="#FF8FC4"/><circle cx="82" cy="64" r="12" fill="#FFD3E8"/>'
     f'{spark(28, 20, 13, "#FFE66D")}{spark(62, 68, 5, "#fff")}'),
    ("hiphop", "Boombox", "#D4941A", ["hip-hop", "hip hop", "hiphop", "rap", "trap", "r&b", "rnb"],
     '<g transform="rotate(-8 50 44) translate(0 -5)"><path d="M28 30V19H72V30" fill="none" stroke="#1E1509" stroke-width="5" stroke-linejoin="round"/>'
     '<rect x="12" y="29" width="76" height="40" rx="6" fill="#1E1509"/><circle cx="31" cy="50" r="13" fill="#F6E3B4"/><circle cx="31" cy="50" r="8" fill="#1E1509"/>'
     '<circle cx="31" cy="50" r="3" fill="#D4941A"/><circle cx="69" cy="50" r="13" fill="#F6E3B4"/><circle cx="69" cy="50" r="8" fill="#1E1509"/>'
     '<circle cx="69" cy="50" r="3" fill="#D4941A"/><rect x="45" y="35" width="10" height="7" rx="1.5" fill="#F6E3B4"/>'
     '<rect x="45" y="47" width="10" height="2.5" rx="1" fill="#D4941A"/><rect x="45" y="52" width="10" height="2.5" rx="1" fill="#D4941A"/>'
     '<rect x="45" y="57" width="10" height="2.5" rx="1" fill="#D4941A"/></g>'),
    ("metal", "Steel skull", "#17191D", ["metal", "metalcore", "hardcore", "screamo", "thrash"],
     '<polygon points="54,38 -6,8 12,-6" fill="#fff" fill-opacity=".08"/><polygon points="54,38 58,-10 84,-6" fill="#fff" fill-opacity=".13"/>'
     '<polygon points="54,38 110,18 108,46" fill="#fff" fill-opacity=".08"/><polygon points="54,38 106,84 84,106" fill="#fff" fill-opacity=".13"/>'
     '<polygon points="54,38 -8,52 -6,30" fill="#fff" fill-opacity=".13"/><g transform="translate(10 2) scale(.88)">'
     '<path d="M50 12C31 12 21 25 21 40C21 50 26 56 32 59V69H68V59C74 56 79 50 79 40C79 25 69 12 50 12Z" fill="#CDD2DA"/>'
     '<ellipse cx="38.5" cy="41" rx="7.5" ry="8.5" fill="#17191D" transform="rotate(-8 38.5 41)"/>'
     '<ellipse cx="61.5" cy="41" rx="7.5" ry="8.5" fill="#17191D" transform="rotate(8 61.5 41)"/><polygon points="50,49 46,57 54,57" fill="#17191D"/>'
     '<rect x="40.4" y="61" width="1.8" height="8" fill="#17191D"/><rect x="46.2" y="61" width="1.8" height="8" fill="#17191D"/>'
     '<rect x="52" y="61" width="1.8" height="8" fill="#17191D"/><rect x="57.8" y="61" width="1.8" height="8" fill="#17191D"/></g>'),
    ("rock", "Lightning bolt", "#B4231C", ["rock", "punk", "grunge", "alternative", "indie", "emo", "guitar"],
     '<polygon points="100,0 100,46 40,0" fill="#000" fill-opacity=".2"/><polygon points="100,62 100,100 62,100" fill="#000" fill-opacity=".2"/>'
     '<g transform="translate(12 0)"><polygon points="60,4 34,42 50,42 42,76 74,34 56,34 66,4" fill="#1A0706" transform="translate(4 4)"/>'
     '<polygon points="60,4 34,42 50,42 42,76 74,34 56,34 66,4" fill="#FFD23F"/></g>'),
    ("lofi", "Cassette", "#37306B", ["lofi", "lo-fi", "lo fi", "chillhop", "study", "focus", "chill", "beats"],
     '<g transform="rotate(7 50 42)"><rect x="15" y="20" width="70" height="46" rx="5" fill="#F0B59A"/><rect x="21" y="26" width="58" height="25" rx="3" fill="#FBE9DC"/>'
     '<rect x="31" y="32" width="38" height="13" rx="6.5" fill="#2B2556"/><circle cx="39" cy="38.5" r="4" fill="#F0B59A"/><circle cx="61" cy="38.5" r="4" fill="#F0B59A"/>'
     '<polygon points="29,66 33,56 67,56 71,66" fill="#D99578"/><circle cx="20" cy="61" r="1.6" fill="#D99578"/><circle cx="80" cy="61" r="1.6" fill="#D99578"/></g>'
     f'{spark(10, 12, 4, "#fff", .7)}{spark(90, 10, 3, "#fff", .5)}{spark(92, 74, 3.5, "#fff", .5)}'),
    ("goodmood", "Smiling sun", "#E88A00", ["good mood", "happy", "feel good", "feel-good", "feelgood", "sunshine", "summer", "good vibes", "vibes"],
     f'{sunrays()}<circle cx="62" cy="38" r="24" fill="#FFE169"/><g fill="none" stroke="#8A4B00" stroke-width="2.8" stroke-linecap="round">'
     '<path d="M50 35q4.5-6 9 0"/><path d="M65 35q4.5-6 9 0"/><path d="M51 44q11 11 22 0"/></g>'),
    ("edm", "Lasers and bars", "#0B1650", ["edm", "dance", "electronic", "house", "techno", "dubstep", "rave", "party", "club", "dnb"], bars()),
    ("country", "Desert cactus", "#A8632A", ["country", "western", "folk", "bluegrass", "americana"],
     '<circle cx="70" cy="50" r="19" fill="#F5B841"/><rect x="0" y="64" width="100" height="36" fill="#000" fill-opacity=".34"/>'
     '<rect x="30" y="18" width="13" height="50" rx="6.5" fill="#2F6B45"/>'
     '<path d="M31 48H21V34M42 42H53V28" fill="none" stroke="#2F6B45" stroke-width="8" stroke-linecap="round" stroke-linejoin="round"/>'),
    ("jazz", "Piano keys", "#0F4F4A", ["jazz", "blues", "piano", "soul", "swing", "funk"],
     f'<g transform="rotate(-14 50 40) translate(6 -4)">{keys()}</g><g fill="#F2C14E"><ellipse cx="80" cy="24" rx="5.5" ry="4.2" transform="rotate(-20 80 24)"/>'
     '<rect x="83.6" y="4" width="2.2" height="20"/><path d="M83.6 4q9 2 9 10q-3-5-9-5z"/></g>'),
    ("classical", "Sheet music", "#5B1D2C", ["classical", "orchestra", "orchestral", "scores", "score", "soundtrack", "soundtracks", "ost", "instrumental"],
     f'{staff()}{note(30, 40, "#F4D58D")}{note(52, 50, "#F4D58D")}{note(74, 42, "#F4D58D")}'
     '<rect x="55.4" y="29" width="24" height="3.4" fill="#F4D58D" transform="rotate(-20 55.4 29)"/>'),
    ("workout", "Dumbbell", "#1B2B12", ["gym", "workout", "run", "running", "leg day", "cardio", "lift", "lifting", "hype", "pump"],
     '<g transform="rotate(-22 50 40)" fill="#B8E23A"><rect x="22" y="37" width="56" height="6"/><rect x="16" y="24" width="11" height="32" rx="3"/>'
     '<rect x="6" y="30" width="8" height="20" rx="3"/><rect x="73" y="24" width="11" height="32" rx="3"/><rect x="86" y="30" width="8" height="20" rx="3"/></g>'
     '<g stroke="#B8E23A" stroke-opacity=".45" stroke-width="2" stroke-linecap="round" fill="none"><path d="M70 8l8-4M80 14l9-3M12 64l-8 3"/></g>'),
    ("sleep", "Moon and stars", "#0F1840", ["sleep", "sleepy", "night", "calm", "bedtime", "relax", "relaxing", "lullaby", "lullabies"],
     f'{crescent(60, 36, 24, 70, 29, 21, "#F4E7B0")}{spark(78, 30, 6, "#fff")}{spark(20, 16, 4.5, "#fff", .8)}{spark(90, 58, 3.5, "#fff", .6)}'
     f'{spark(26, 50, 3, "#fff", .5)}<path d="M-4 78C16 66 34 70 50 76C68 82 84 72 104 78V100H-4Z" fill="#fff" fill-opacity=".07"/>'),
    ("roadtrip", "Open road", "#E2683A", ["road trip", "roadtrip", "drive", "driving", "car", "travel", "commute"],
     '<circle cx="66" cy="40" r="17" fill="#FFD56B"/><polygon points="0,54 26,44 46,54 66,54 88,42 100,50 100,100 0,100" fill="#7A3B5C"/>'
     '<polygon points="61,54 71,54 112,100 44,100" fill="#2B1B2E"/><rect x="65.6" y="58" width="1.4" height="4" fill="#fff"/>'
     '<rect x="66.6" y="67" width="2.4" height="7" fill="#fff"/><rect x="69" y="80" width="4" height="11" fill="#fff"/>'),
    ("christmas", "Christmas tree", "#9B1B1B", ["christmas", "xmas", "holiday", "holidays", "winter"],
     '<g transform="translate(0 -5)"><rect x="58" y="68" width="8" height="7" fill="#5A3A1A"/><polygon points="62,40 32,70 92,70" fill="#1F7A4D"/>'
     '<polygon points="62,24 38,52 86,52" fill="#25905B"/><polygon points="62,10 44,34 80,34" fill="#2FA36B"/>'
     '<circle cx="54" cy="46" r="2.4" fill="#FFD23F"/><circle cx="70" cy="28" r="2.2" fill="#fff"/><circle cx="72" cy="62" r="2.4" fill="#FFD23F"/>'
     f'<circle cx="48" cy="64" r="2.2" fill="#fff"/>{spark(62, 10, 7, "#FFD23F")}</g>{spark(18, 18, 4, "#fff", .7)}{spark(24, 44, 3, "#fff", .5)}'),
    ("love", "Two hearts", "#A61E4D", ["love", "romance", "romantic", "valentine", "valentines", "wedding", "date night"],
     f'{heart(62, 40, 1.0, "#FF6B9A")}{heart(30, 24, .42, "#FFD3E0")}{spark(88, 12, 5, "#fff", .8)}{spark(16, 52, 3.5, "#fff", .6)}'),
    ("sad", "Rain cloud", "#2C3E5C", ["sad", "cry", "crying", "rain", "rainy", "heartbreak", "breakup", "moody"],
     '<g fill="#C9D4E5"><circle cx="50" cy="34" r="14"/><circle cx="66" cy="28" r="17"/><circle cx="80" cy="36" r="12"/><rect x="38" y="34" width="54" height="14" rx="7"/></g>'
     '<g stroke="#7FB2FF" stroke-width="2.6" stroke-linecap="round" fill="none"><path d="M50 54l-3 9M62 54l-3 9M74 54l-3 9M86 54l-3 9"/></g>'),
    ("throwback", "Vinyl record", "#C2542D", ["throwback", "oldies", "classics", "classic", "retro", "vinyl", "70s", "80s", "90s", "00s", "2000s", "60s", "50s", "old school"],
     '<circle cx="62" cy="40" r="31" fill="#15131A"/><circle cx="62" cy="40" r="25" fill="none" stroke="#fff" stroke-opacity=".12" stroke-width="1"/>'
     '<circle cx="62" cy="40" r="19" fill="none" stroke="#fff" stroke-opacity=".12" stroke-width="1"/><circle cx="62" cy="40" r="11" fill="#F2B84B"/>'
     '<circle cx="62" cy="40" r="2" fill="#15131A"/><path d="M40 28A25 25 0 0 1 52 17" fill="none" stroke="#fff" stroke-opacity=".5" stroke-width="2" stroke-linecap="round"/>'),
    ("gaming", "Game controller", "#25306E", ["game", "games", "gaming", "video game", "video games", "vgm", "chiptune", "nintendo"],
     '<g transform="rotate(-10 56 42)"><rect x="24" y="26" width="68" height="34" rx="17" fill="#E9ECFF"/><rect x="39" y="36" width="5" height="14" rx="1" fill="#2A2F6A"/>'
     '<rect x="34.5" y="40.5" width="14" height="5" rx="1" fill="#2A2F6A"/><circle cx="72" cy="39" r="3.4" fill="#FF5C8A"/><circle cx="80" cy="46" r="3.4" fill="#37D6C8"/>'
     '<rect x="54" y="38" width="8" height="2.6" rx="1.3" fill="#2A2F6A" fill-opacity=".5"/></g>'),
    ("dinner", "Dinner plate", "#7A2E1D", ["dinner", "cooking", "kitchen", "cook", "brunch", "coffee", "cafe"],
     '<circle cx="66" cy="40" r="25" fill="#F6EBD8"/><circle cx="66" cy="40" r="16" fill="none" stroke="#E0CFB3" stroke-width="1.6"/>'
     '<g fill="#F6EBD8"><rect x="22.5" y="16" width="3" height="50" rx="1.5"/><rect x="18" y="14" width="2" height="13" rx="1"/><rect x="23" y="14" width="2" height="13" rx="1"/>'
     '<rect x="28" y="14" width="2" height="13" rx="1"/><rect x="18" y="24" width="12" height="4" rx="2"/></g>'),
]

# ---- made for you: (key, the mix keys it covers, a word its name must hold or "", shapes, extras) ----
MADE = [
    ("trying", ["trying"], "", f'<defs>{G}</defs><path d="M58 64V36" stroke="#37D6C8" stroke-width="3.4" stroke-linecap="round" fill="none"/>'
     f'<path d="M58 46C58 30 45 24 34 27C34 41 46 49 58 46Z" fill="#37D6C8"/><path d="M58 38C58 22 72 13 86 16C86 31 73 41 58 38Z" fill="{GF}"/>'
     '<rect x="38" y="63" width="40" height="3" rx="1.5" fill="#2A2F6A"/>', {}),
    ("daylist-morning", ["daylist"], "morning", sky("#5B8FD9", "#FFC38B", 58, "#FFE08A", glint="#FFE08A"), {"bg": "#141640"}),
    ("daylist-afternoon", ["daylist"], "afternoon", sky("#2F7FD8", "#8CC8F5", 26, "#FFE169", glint="#BFE3FF"), {"bg": "#141640"}),
    ("daylist-evening", ["daylist"], "evening", sky("#2A1B5E", "#E0663A", 58, "#FFC857"), {"bg": "#141640"}),
    ("daylist-night", ["daylist"], "", sky("#070A24", "#1B2260", 0, "#F4E7B0", glint="#F4E7B0", moon=True), {"bg": "#141640"}),
    ("discover", ["discover"], "", f'<defs>{G}</defs><circle cx="60" cy="38" r="28" fill="none" stroke="{GF}" stroke-width="3"/>'
     f'<g transform="rotate(38 60 38)"><polygon points="60,15 67,38 53,38" fill="{GF}"/><polygon points="60,61 67,38 53,38" fill="#E9ECFF"/></g>'
     f'<circle cx="60" cy="38" r="2.6" fill="{MFY}"/>{spark(20, 16, 4, "#fff", .6)}', {}),
    ("radar", ["release-radar"], "", f'<defs>{G}</defs><path d="M62 40L62 6A34 34 0 0 1 94 29Z" fill="#37D6C8" fill-opacity=".22"/>'
     f'<g fill="none" stroke="{GF}" stroke-width="2.4"><circle cx="62" cy="40" r="11"/><circle cx="62" cy="40" r="22"/><circle cx="62" cy="40" r="33"/></g>'
     '<circle cx="62" cy="40" r="3" fill="#fff"/><circle cx="78" cy="24" r="3.4" fill="#37D6C8"/><circle cx="44" cy="30" r="2.4" fill="#A55BE0"/>'
     '<circle cx="72" cy="56" r="2.4" fill="#3D8BF2"/>', {}),
    ("daily", ["daily"], "", "", {"number": True}),
    ("repeat", ["repeat"], "", f'<defs>{G}</defs><g fill="none" stroke="{GF}" stroke-width="6" stroke-linecap="round">'
     '<path d="M36 42V36A10 10 0 0 1 46 26H74"/><path d="M84 34V40A10 10 0 0 1 74 50H46"/></g>'
     '<polygon points="72,16 86,26 72,36" fill="#3D8BF2"/><polygon points="48,40 34,50 48,60" fill="#3D8BF2"/>', {}),
    ("artist", ["radio", "thisis"], "", f'<defs>{G}</defs><g fill="none" stroke="{GF}" stroke-width="3" stroke-linecap="round">'
     '<path d="M28 24a20 20 0 0 0 0 28"/><path d="M19 17a31 31 0 0 0 0 42"/><path d="M78 24a20 20 0 0 1 0 28"/><path d="M87 17a31 31 0 0 1 0 42"/></g>'
     '<circle cx="53" cy="38" r="18" fill="#2A2F6A"/><circle cx="53" cy="33" r="7" fill="#6D74B8"/>'
     '<path d="M40.5 50.5A14 12 0 0 1 65.5 50.5A18 18 0 0 1 40.5 50.5Z" fill="#6D74B8"/>', {"artist": {"cx": 53, "cy": 38, "r": 18}}),
    ("fresh", ["fresh"], "", f'<defs>{G}</defs>{spark(60, 38, 30, GF)}{spark(28, 18, 7, "#fff", .8)}{spark(88, 64, 5, "#fff", .6)}', {}),
    ("top", ["top"], "", f'<defs>{G}</defs><polygon points="60,8 68.2,28.7 90.4,30.1 73.3,44.3 78.8,65.9 60,54 41.2,65.9 46.7,44.3 29.6,30.1 51.8,28.7" '
     f'fill="none" stroke="{GF}" stroke-width="3.4" stroke-linejoin="round"/>{spark(22, 16, 4, "#fff", .6)}', {}),
    ("mfy", [""], "", f'<defs>{G}</defs><g fill="none" stroke="{GF}" stroke-width="3.4" stroke-linecap="round">'
     '<path d="M22 24C40 10 58 38 92 20"/><path d="M22 40C40 26 58 54 92 36"/><path d="M22 56C40 42 58 70 92 52"/></g>', {}),
]

out = {
    "note": "Made by tools/playlist-covers/make.py. Do not edit by hand.",
    "version": 1,
    # One soft dark band behind the name (the only fade on a cover)
    "shade": '<defs><linearGradient id="ID_sh" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#000" stop-opacity="0"/>'
             '<stop offset="1" stop-color="#000" stop-opacity=".62"/></linearGradient></defs><rect y="52" width="100" height="48" fill="url(#ID_sh)"/>',
    "colours": ["#B4231C", "#D4941A", "#2F6B3A", "#0E6E6E", "#274690", "#4B3FA8", "#BF2478", "#3A3E46"],
    "waveColours": ["#274690", "#0E6E6E", "#7A2E6E", "#8A4B1F", "#2F6B3A", "#4B3FA8", "#8C2F45", "#2C5A78"],
    "waves": WAVES,
    "dailyTints": ["#A55BE0", "#3D8BF2", "#37D6C8", "#5B6CF2"],
    "yours": [{"key": k, "name": n, "bg": bg, "words": w, "art": art} for k, n, bg, w, art in YOURS],
    "made": [dict({"key": k, "mix": mix, "has": has, "bg": MFY, "art": art}, **extra) for k, mix, has, art, extra in MADE],
}
here = os.path.dirname(os.path.abspath(__file__))
path = os.path.join(here, "..", "..", "server", "web", "playlist-covers.json")
with open(path, "w") as fh:
    json.dump(out, fh, separators=(",", ":"))
    fh.write("\n")
print(len(out["yours"]), "of yours,", len(out["made"]), "made for you,", os.path.getsize(path), "bytes")
