/* Benflix web: the shared pieces every page uses (talking to the helper and Jellyfin, profiles,
   the page switcher, the top bar, pop-ups, cards and rows). Plain JavaScript, no build step. */
"use strict";

const B = (window.B = {});
// Calm F1 (Ben 2026-12-02): a browser on a touch screen (iPhone, iPad, Android) is found by its screen, not just its
// width, so it gets the phone or tablet layout and one tap opens. A computer with a mouse keeps the TV look.
B.touchScreen = () => {
  try {
    if (matchMedia("(pointer: fine)").matches && matchMedia("(hover: hover)").matches) return false;
    return matchMedia("(pointer: coarse)").matches || (navigator.maxTouchPoints || 0) > 0;
  } catch (e) { return false; }
};
// F3: phones, and touch tablets held upright, get the phone bar; a tablet on its side gets the side menu. The look
// file hides the side menu up to 900 wide, so this has to match: a phone on its side had no menu at all, just a gap
B.phoneLayout = () => {
  try { return matchMedia("(max-width: 900px)").matches || (B.touchScreen() && matchMedia("(orientation: portrait)").matches && innerWidth <= 1100); } catch (e) { return false; }
};
try { document.documentElement.classList.toggle("touch", B.touchScreen()); } catch (e) {}
// Touch screens have no mouse, so nothing should light up as if one were there (Ben 2026-12-02: phone and tablet = touch,
// no hover). A tap used to leave the button, line or cover you pressed white or ringed until you tapped somewhere else.
// Here every "mouse is over it" look is taken out of the styles once, except the few that show words or a button.
B.noHover = () => {
  const parts = (t) => { const out = []; let d = 0, w = ""; for (const c of t) { if (c === "(") d++; if (c === ")") d--; if (c === "," && !d) { out.push(w.trim()); w = ""; } else w += c; } return out.concat(w.trim()); };
  const over = (x) => x.replace(/:not\(:hover\)/g, "").includes(":hover");
  const walk = (box) => {
    for (let i = box.cssRules.length - 1; i >= 0; i--) {
      const r = box.cssRules[i];
      if (r.selectorText) {
        if (!r.selectorText.includes(":hover") || r.style.display || r.style.visibility || r.style.opacity) continue;
        const keep = parts(r.selectorText).filter((x) => !over(x));
        if (!keep.length) box.deleteRule(i); else r.selectorText = keep.join(", ");
      } else if (r.cssRules && r.media) walk(r);
    }
  };
  [...document.styleSheets].forEach((x) => { try { walk(x); } catch (e) {} });
};
if (document.documentElement.classList.contains("touch")) B.noHover();
const $ = (s, r) => (r || document).querySelector(s);
const $$ = (s, r) => Array.from((r || document).querySelectorAll(s));
const esc = (t) => String(t ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
const enc = encodeURIComponent;

function store(k, v) { try { v === undefined ? localStorage.removeItem(k) : localStorage.setItem(k, v); } catch (e) {} }
function load(k) { try { return localStorage.getItem(k); } catch (e) { return null; } }
function loadJson(k, d) { try { const v = JSON.parse(load(k)); return v == null ? d : v; } catch (e) { return d; } }

// ---------- icons (simple line icons) ----------
const P = {
  film: '<rect x="3" y="3" width="18" height="18" rx="2"/><path d="M7 3v18M17 3v18M3 8h4M3 12h4M3 16h4M17 8h4M17 12h4M17 16h4"/>',
  tv: '<rect x="3" y="3.5" width="18" height="13" rx="2"/><path d="M8 20.5h8M12 16.5v4"/>',
  live: '<circle cx="12" cy="12" r="2"/><path d="M8.5 15.5a5 5 0 0 1 0-7M15.5 8.5a5 5 0 0 1 0 7M5.6 18.4a9 9 0 0 1 0-12.8M18.4 5.6a9 9 0 0 1 0 12.8"/>',
  // Navigation redesign: the taller Xbox-style controller, with a gap around the stick
  pad: '<path d="M7.2 4.8h9.6c2.4 0 4 1.5 4.6 3.9l1.3 6.6c.5 2.6-1.1 4.4-3.1 4.4-1.4 0-2.3-.8-3-1.9l-1.1-1.8H8.5l-1.1 1.8c-.7 1.1-1.6 1.9-3 1.9-2 0-3.6-1.8-3.1-4.4l1.3-6.6c.6-2.4 2.2-3.9 4.6-3.9z"/><path d="M7 9.4v4M5 11.4h4M12 8.3h.01M16.6 10h.01M18.2 12.6h.01"/>',
  home: '<path d="M3 11.5 12 4l9 7.5M5 10v10h14V10"/>',
  dice: '<rect x="4" y="4" width="16" height="16" rx="3"/><path d="M8.5 8.5h.01M15.5 8.5h.01M12 12h.01M8.5 15.5h.01M15.5 15.5h.01"/>',
  search: '<circle cx="11" cy="11" r="7"/><path d="m20 20-3.5-3.5"/>',
  filter: '<path d="M4 7h16M7 12h10M10 17h4"/>',
  down: '<path d="m6 9 6 6 6-6"/>', up: '<path d="m18 15-6-6-6 6"/>',
  left: '<path d="m15 18-6-6 6-6"/>', right: '<path d="m9 18 6-6-6-6"/>',
  play: '<path d="M6 4.5v15l12-7.5-12-7.5Z" fill="currentColor"/>', stop: '<rect x="6.5" y="6.5" width="11" height="11" rx="1.5" fill="currentColor"/>', pause: '<path d="M8 5v14M16 5v14" stroke-width="3.2"/>',
  plus: '<path d="M12 5v14M5 12h14"/>', check: '<path d="m5 12 5 5 9-10"/>', x: '<path d="M6 6l12 12M18 6 6 18"/>',
  star: '<path d="m12 3 2.8 5.7 6.2.9-4.5 4.4 1 6.2L12 17.3 6.5 20.2l1-6.2L3 9.6l6.2-.9L12 3Z"/>',
  thumb: '<path d="M7 10v11M7 10l4-7a2 2 0 0 1 3 2l-1 5h6a2 2 0 0 1 2 2.3l-1.4 7A2 2 0 0 1 17.6 21H7"/>',
  thumbdown: '<path d="M7 14V3M7 14l4 7a2 2 0 0 0 3-2l-1-5h6a2 2 0 0 0 2-2.3l-1.4-7A2 2 0 0 0 17.6 3H7"/>',
  eye: '<path d="M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7-10-7-10-7Z"/><circle cx="12" cy="12" r="3"/>',
  more: '<circle cx="5" cy="12" r="1.3" fill="currentColor"/><circle cx="12" cy="12" r="1.3" fill="currentColor"/><circle cx="19" cy="12" r="1.3" fill="currentColor"/>',
  gear: '<circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1Z"/>',
  server: '<rect x="3" y="4" width="18" height="7" rx="2"/><rect x="3" y="13" width="18" height="7" rx="2"/><path d="M7 7.5h.01M7 16.5h.01"/>',
  help: '<circle cx="12" cy="12" r="9"/><path d="M9.5 9.5a2.5 2.5 0 1 1 3.5 2.3c-.6.3-1 .9-1 1.5v.7M12 17h.01"/>',
  out: '<path d="M15 4h3a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2h-3M10 17l-5-5 5-5M5 12h11"/>',
  swap: '<path d="M7 7h12l-3-3M17 17H5l3 3"/>',
  chart: '<path d="M4 20V10M10 20V4M16 20v-7M22 20H2"/>',
  bell: '<path d="M6 8a6 6 0 1 1 12 0c0 7 3 9 3 9H3s3-2 3-9M10.3 21a1.9 1.9 0 0 0 3.4 0"/>',
  flag: '<path d="M4 22V4M4 4h13l-2 4 2 4H4"/>',
  moon: '<path d="M20 14.5A8.5 8.5 0 0 1 9.5 4 8.5 8.5 0 1 0 20 14.5Z"/>',
  info: '<circle cx="12" cy="12" r="9"/><path d="M12 16v-4M12 8h.01"/>',
  back10: '<path d="M3 12a9 9 0 1 0 3-6.7L3 8"/><path d="M3 3v5h5"/><text x="12" y="15.5" text-anchor="middle" font-size="7" font-weight="700" fill="currentColor" stroke="none">10</text>',
  fwd10: '<path d="M21 12a9 9 0 1 1-3-6.7L21 8"/><path d="M21 3v5h-5"/><text x="12" y="15.5" text-anchor="middle" font-size="7" font-weight="700" fill="currentColor" stroke="none">10</text>',
  next: '<path d="M5 4.5v15l10-7.5-10-7.5Z" fill="currentColor"/><path d="M19 5v14" stroke-width="2.6"/>',
  prev: '<path d="M19 4.5v15L9 12l10-7.5Z" fill="currentColor"/><path d="M5 5v14" stroke-width="2.6"/>',
  sub: '<rect x="3" y="5" width="18" height="14" rx="2"/><path d="M7 13h4M13 13h4M7 16h10"/>',
  vol: '<path d="M11 5 6 9H2v6h4l5 4V5ZM15.5 8.5a5 5 0 0 1 0 7M19 5a10 10 0 0 1 0 14"/>',
  mute: '<path d="M11 5 6 9H2v6h4l5 4V5ZM22 9l-6 6M16 9l6 6"/>',
  full: '<path d="M8 3H5a2 2 0 0 0-2 2v3M21 8V5a2 2 0 0 0-2-2h-3M3 16v3a2 2 0 0 0 2 2h3M16 21h3a2 2 0 0 0 2-2v-3"/>',
  pip: '<rect x="2" y="4" width="20" height="16" rx="2"/><rect x="12" y="11" width="8" height="7" rx="1"/>',
  // Glowfin player (P1): Audio = a speech bubble with sound lines, Episodes = a screen with a stand under it
  audio: '<path d="M4 6.5a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2h-6.5L7 20v-3.5H6a2 2 0 0 1-2-2z"/><path d="M9 9v3M12 8v5M15 9v3"/>',
  eps: '<rect x="3" y="4" width="18" height="11" rx="2"/><path d="M6 19h12"/><path d="M10.5 7.6v3.8l3.2-1.9z" fill="currentColor"/>',
  list: '<path d="M8 6h13M8 12h13M8 18h13M3 6h.01M3 12h.01M3 18h.01"/>',
  dl: '<path d="M12 3v12M7 10l5 5 5-5M5 21h14"/>',
  trailer: '<rect x="2" y="5" width="20" height="14" rx="3"/><path d="m10 9 5 3-5 3V9Z" fill="currentColor"/>',
  heart: '<path d="M20.8 4.6a5.5 5.5 0 0 0-7.8 0L12 5.7l-1-1.1a5.5 5.5 0 0 0-7.8 7.8l1 1.1L12 21l7.8-7.5 1-1.1a5.5 5.5 0 0 0 0-7.8Z"/>',
  restart: '<path d="M3 12a9 9 0 1 0 3-6.7L3 8"/><path d="M3 3v5h5"/>',
  user: '<circle cx="12" cy="8" r="4"/><path d="M4 21a8 8 0 0 1 16 0"/>',
  // Jellyfin feel S1: the Settings groups that had no picture of their own (Family, Look)
  people: '<circle cx="8.5" cy="8.5" r="3.5"/><path d="M2.5 19.5a6 6 0 0 1 12 0M15.5 5.4a3 3 0 0 1 0 5.7M17.5 14.3a5.5 5.5 0 0 1 4 5.2"/>',
  look: '<circle cx="12" cy="12" r="9"/><path d="M12 3v18M12 8h8M12 12h9M12 16h8"/>',
  phone: '<rect x="6" y="2" width="12" height="20" rx="2"/><path d="M11 18h2"/>',
  note: '<path d="M9 18V5l11-2v13"/><circle cx="6" cy="18" r="3"/><circle cx="17" cy="16" r="3"/>',
  key: '<circle cx="8" cy="15" r="4"/><path d="m10.8 12.2 9.2-9.2M17 6l3 3M14 9l2 2"/>',
  book: '<path d="M4 5a2 2 0 0 1 2-2h13v16H6a2 2 0 0 0-2 2V5Z"/><path d="M4 19a2 2 0 0 1 2-2h13"/>',
};
const I = (name, cls) => `<svg class="i ${cls || ""}" viewBox="0 0 24 24" aria-hidden="true">${P[name] || ""}</svg>`;
B.I = I;

// ---------- doors ----------
const DOORS = {
  movies: { key: "movies", name: "Movies", desc: "Films for any night", color: "#7AA7FF", icon: "film" },
  shows: { key: "shows", name: "Shows", desc: "Series and episodes", color: "#7AA7FF", icon: "tv" },
  live: { key: "live", name: "Live TV", desc: "Channels playing now", color: "#7AA7FF", icon: "live" },
  games: { key: "games", name: "Games", desc: "Play in your browser", color: "#7AA7FF", icon: "pad" },
  // Ben 2026-12-09 ("Music is gone"): Music and Books sit in the menu from the start. Their pages load just after
  // the page is up (music.js, books.js), and a slow Tower used to keep them out of the menu until then.
  music: { key: "music", name: "Music", desc: "Your songs and playlists", color: "#7AA7FF", icon: "note" },
  books: { key: "books", name: "Books", desc: "Read and listen", color: "#7AA7FF", icon: "book" },
};
B.DOORS = DOORS;
// One logo (polish round 4 L1, Ben 2026-12-15) at every size, the side menu included: "Light trails" (Ben
// 2026-12-23), five streaks of light that sweep into a fin, and the word in Sora
B.logo = () => `<span class="logo"><img class="fin" src="web/img/glowfin-mark.svg" alt=""><span class="lw">Glowfin</span><span class="kt">kids</span></span>`;

// ---------- profiles (people signed in on this browser) ----------
// Each person keeps their own Jellyfin sign-in, like profiles on the TV.
B.profiles = () => loadJson("benflix.profiles", []);
B.saveProfiles = (list) => store("benflix.profiles", JSON.stringify(list));
B.me = null;
B.pick = (id) => {
  B.me = B.profiles().find((p) => p.id === id) || null;
  B.reqFor = null;
  if (B.me) store("benflix.last", B.me.id);
  if (B.me && !B.openSent) B.pickedAt = performance.now();
  if (B.kidsLook) B.kidsLook();
  B.cache = {};
  if (B.me) B.englishSubs();
};
// Subtitles are English unless someone picked another language. A profile that never picked one
// gets English saved on the server, so Jellyfin picks English subtitle tracks for this player too.
B.englishSubs = async () => {
  const id = B.me && B.me.id;
  try {
    const me = await B.get(`/Users/${enc(id)}`);
    const cfg = me && me.Configuration;
    if (cfg && B.me && B.me.id === id) B.subPref = cfg.SubtitleLanguagePreference || "eng";
    if (!cfg || cfg.SubtitleLanguagePreference || !B.me || B.me.id !== id) return;
    cfg.SubtitleLanguagePreference = "eng";
    await B.jf("POST", `/Users/Configuration?userId=${enc(id)}`, cfg).catch(() => B.jf("POST", `/Users/${enc(id)}/Configuration`, cfg));
  } catch (e) { /* tries again next time this profile is picked */ }
};
// Jellyfin turns on any subtitle track marked "default" or "forced" inside the file, in any language.
// That showed German words for a few seconds after the intro on The Big Bang Theory. A track that
// turned on by itself must be in your subtitle language (English unless you picked another) or not marked.
// Anime groups often label their full English subtitles "Japanese" because they go with the Japanese voices
// (Gantz: "Japanese - Default - ASS" is all the dialogue, "English - ASS" is only signs and songs).
// Same rules as the TV and phone app (BenflixSubtitleFilter.kt).
{ // own block, so these short names don't clash with other files
const JA = ["jpn", "ja", "jap", "japanese"], SIGNS = ["sign", "song", "s&s", "forced", "karaoke", "lyrics", "op/ed"], FULL = ["full", "dialog", "complete"];
const subName = (s) => ((s.Title || "") + " " + (s.DisplayTitle || "")).toLowerCase();
const isSigns = (s) => !!s.IsForced || SIGNS.some((w) => subName(s).includes(w));
const isEngSub = (s) => /^(en|eng|english)(-.*)?$/i.test(s.Language || "");
// What a file's tracks look like; episodes of the same release share it, so a peek answer carries over
const layout = (streams) => (streams || []).filter((s) => !s.IsExternal && (s.Type === "Audio" || s.Type === "Subtitle"))
  .map((s) => `${s.Index}:${s.Type}:${(s.Language || "").toLowerCase()}:${(s.Codec || "").toLowerCase()}:${s.Title || ""}`).join("|");
const peeked = {}; // layout -> index of the full English track, or -1 when it isn't there
const TEXT = ["ass", "ssa", "subrip", "srt", "webvtt", "vtt", "mov_text", "text"];
B.mislabelledSub = (s, streams) => {
  if (!s || s.Type !== "Subtitle" || s.IsExternal || !JA.includes((s.Language || "").toLowerCase())) return false;
  if (peeked[layout(streams)] === s.Index) return true;
  if (!TEXT.includes((s.Codec || "").toLowerCase())) return false;
  if (!(streams || []).some((a) => a.Type === "Audio" && JA.includes((a.Language || "").toLowerCase()))) return false;
  const title = (s.Title || "").toLowerCase();
  if (["japanese", "日本", "kanji", "jpn only", "jp only"].some((w) => title.includes(w)) || isSigns(s)) return false;
  return !!s.IsDefault || FULL.some((w) => subName(s).includes(w)) || subName(s).includes("english") || /\beng\b/.test(title);
};
// Names and marks can't always tell which track has the dialogue (Gantz: English marked default but only signs
// and songs, the full English labelled "Japanese"). With Japanese voices, look inside the tracks once: a
// "Japanese" track written in English letters with far more lines is the full English one. Same as the app.
B.peekSubs = async (itemId, source, audioIndex) => {
  const streams = (source && source.MediaStreams) || [];
  const audio = streams.find((s) => s.Type === "Audio" && s.Index === audioIndex);
  if (!audio || !JA.includes((audio.Language || "").toLowerCase())) return null;
  const text = streams.filter((s) => s.Type === "Subtitle" && !s.IsExternal && TEXT.includes((s.Codec || "").toLowerCase()));
  const ja = text.filter((s) => JA.includes((s.Language || "").toLowerCase()));
  if (!ja.length) return null;
  const known = ja.find((s) => B.mislabelledSub(s, streams));
  if (known) return known.Index;
  const key = layout(streams);
  if (key in peeked) return peeked[key] >= 0 ? peeked[key] : null;
  const en = text.filter((s) => isEngSub(s) || !s.Language || s.Language === "und");
  const lines = (s) => B.jf("GET", `/Videos/${encodeURIComponent(itemId)}/${encodeURIComponent(source.Id)}/Subtitles/${s.Index}/0/Stream.js`)
    .then((r) => new Set(((r && r.TrackEvents) || []).map((e) => String(e.Text || "").replace(/\{[^}]*\}/g, "").replace(/\\[Nn]/g, " ").trim()).filter((t) => t.length >= 2)))
    .catch(() => null);
  const work = Promise.all([Promise.all(ja.map(lines)), Promise.all(en.map(lines))]);
  const res = await Promise.race([work, new Promise((r) => setTimeout(() => r(null), 8000))]);
  if (!res) return null; // too slow: try again next time
  const [jaLines, enLines] = res;
  const enCount = Math.max(0, ...enLines.map((l) => (l ? l.size : 0)));
  const english = (set) => { let lat = 0, jp = 0; set.forEach((t) => { for (const c of t) { if (/[A-Za-z]/.test(c)) lat++; else if (/[\u3040-\u30ff\u4e00-\u9fff]/.test(c)) jp++; } }); return lat > 0 && jp * 10 < lat; };
  let best = null;
  ja.forEach((s, i) => { const l = jaLines[i]; if (l && l.size >= 40 && l.size >= 2 * enCount && english(l) && (!best || l.size > best.n)) best = { i: s.Index, n: l.size }; });
  peeked[key] = best ? best.i : -1;
  return best ? best.i : null;
};
// The name shown in the subtitle lists: a clear name for confusing tracks, else Jellyfin's own
B.subLabel = (s, streams) => {
  const own = s.DisplayTitle || s.Language || "Subtitles";
  if (B.mislabelledSub(s, streams)) return "Full English subtitles · " + own;
  const lang = (s.Language || "").toLowerCase();
  if (!(isEngSub(s) || !lang || lang === "und")) return own;
  if (isSigns(s) || (!FULL.some((w) => subName(s).includes(w)) && (streams || []).some((o) => o.Index !== s.Index && B.mislabelledSub(o, streams)))) return "Signs & songs · " + own;
  return own;
};
// "Signs & songs" / forced tracks are left out of the subtitle lists (Ben 2026-11-21: they confuse people).
// Only when the video also has full subtitles to pick; the one playing right now always stays. Nothing is
// removed from the file and Glowfin still turns such a track on by itself where it always did. Same as the app.
const signsLike = (s, streams) => !B.mislabelledSub(s, streams) && (!!s.IsForced || !FULL.some((w) => subName(s).includes(w)))
  && (isSigns(s) || B.subLabel(s, streams).startsWith("Signs & songs"));
const readable = (s, streams) => { const lang = (s.Language || "").toLowerCase(); return isEngSub(s) || !lang || lang === "und" || !!s.IsExternal || B.mislabelledSub(s, streams); };
B.hiddenSigns = (s, streams) => !!s && s.Type === "Subtitle" && signsLike(s, streams)
  && (streams || []).some((o) => o.Type === "Subtitle" && o.Index !== s.Index && !signsLike(o, streams) && readable(o, streams));
B.menuSubs = (streams, keepIndex) => (streams || []).filter((s) => s.Type === "Subtitle" && (s.Index === keepIndex || !B.hiddenSigns(s, streams)));
// Ben 2026-12-23 (blocky Family Guy subtitles): subtitles copied from a disc are pictures, a DVD's are tiny and get
// stretched over the whole screen. The word subtitles saying the same thing (same language, forced or not alike)
// always go first; the index of those, or null when there are none. Same as the app (BenflixWordSubtitles).
B.wordTwin = (streams, subIndex) => {
  const pic = (streams || []).find((s) => s.Type === "Subtitle" && s.Index === subIndex);
  if (!pic || pic.IsTextSubtitleStream !== false) return null;
  const lang = (s) => (isEngSub(s) ? "eng" : (s.Language || "und").toLowerCase());
  const same = streams.filter((s) => s.Type === "Subtitle" && s.IsTextSubtitleStream && lang(s) === lang(pic) && isSigns(s) === isSigns(pic));
  const pick = same.find((s) => !!s.IsHearingImpaired === !!pic.IsHearingImpaired) || same[0];
  return pick ? pick.Index : null;
};
B.autoSub = (streams, subIndex, audioIndex) => {
  const pick = pickSub(streams, subIndex, audioIndex), words = B.wordTwin(streams, pick);
  return words == null ? pick : words;
};
const pickSub = (streams, subIndex, audioIndex) => {
  if (subIndex == null || subIndex < 0) return -1;
  // Japanese voices + full English subtitles labelled "Japanese": pick those, not the signs and songs
  const audio = (streams || []).find((s) => s.Type === "Audio" && s.Index === audioIndex);
  const full = (streams || []).find((s) => B.mislabelledSub(s, streams));
  if (full && audio && JA.includes((audio.Language || "").toLowerCase())) {
    const cur = (streams || []).find((s) => s.Type === "Subtitle" && s.Index === subIndex);
    if (!cur || !(isEngSub(cur) && FULL.some((w) => subName(cur).includes(w)))) return full.Index;
  }
  const sub = (streams || []).find((s) => s.Type === "Subtitle" && s.Index === subIndex);
  if (!sub) return subIndex;
  const lang = (sub.Language || "").toLowerCase();
  if (!lang || lang === "und" || lang === "unknown") return subIndex;
  const want = (B.subPref || "eng").toLowerCase();
  return lang === want || (want === "eng" && lang === "en") ? subIndex : -1;
};
}
B.addProfile = (s) => {
  const list = B.profiles().filter((p) => p.id !== s.id);
  list.push(s);
  B.saveProfiles(list);
};
B.forget = (id) => B.saveProfiles(B.profiles().filter((p) => p.id !== id));
B.browserId = () => {
  let d = load("benflix.browser");
  if (!d) { d = Math.random().toString(36).slice(2, 10); store("benflix.browser", d); }
  return d;
};
B.newDevice = () => B.browserId() + "-" + Math.random().toString(36).slice(2, 7);
B.initials = (n) => String(n || "?").trim().charAt(0).toUpperCase();
B.picOf = (p, size) => {
  const colors = ["#FFB547", "#7AA7FF", "#3DD6C6", "#FF6F91"];
  const c = colors[(String(p.name || "").charCodeAt(0) || 0) % 4];
  const url = p.image ? `api/web/jf/Users/${enc(p.id)}/Images/Primary?tag=${enc(p.image)}&fillHeight=${size || 200}&quality=90&api_key=${enc(p.token)}` : "";
  return { url, color: c };
};
B.picHtml = (p, cls, size) => {
  const { url, color } = B.picOf(p, size);
  const at = p.id ? ` data-pic="${esc(p.id)}" data-size="${size || 200}"` : "";
  if (url) return `<span class="pic ${cls || ""}"${at} style="background-color:${color};background-image:url('${url}')"></span>`;
  // Glowfin: no picture yet = one of ours (js/pictures.js), always the same one for the same name
  if (B.drawnPic) return `<span class="pic drawn ${cls || ""}"${at}>${B.drawnPic(B.autoPic(p.name, p.kids))}</span>`;
  return `<span class="pic ${cls || ""}" style="background-color:${color}">${esc(B.initials(p.name))}</span>`;
};
// A picture changed somewhere else (picked on a TV, or swapped for a new one by Tower, Ben 2026-12-23): this
// browser only knew the one from the day of signing in. Asks for each person's picture now and puts a new one in place.
B.freshPics = (people) => Promise.all(people.filter((p) => !p.expired).map(async (p) => {
  try {
    const r = await fetch(`api/web/jf/Users/${enc(p.id)}`, { headers: { Accept: "application/json", "X-Benflix-Token": p.token, "X-Benflix-Device": p.device || "" } });
    if (!r.ok) return;
    const image = (await r.json()).PrimaryImageTag || null;
    if (image === (p.image || null)) return;
    B.saveProfiles(B.profiles().map((x) => (x.id === p.id ? Object.assign(x, { image }) : x)));
    if (B.me && B.me.id === p.id) B.me.image = image;
    const t = document.createElement("template");
    document.querySelectorAll(`.pic[data-pic="${CSS.escape(p.id)}"]`).forEach((el) => {
      t.innerHTML = B.picHtml(Object.assign({}, p, { image }), "", +el.dataset.size);
      const n = t.content.firstElementChild;
      el.classList.toggle("drawn", n.classList.contains("drawn"));
      el.style.backgroundImage = n.style.backgroundImage;
      el.style.backgroundColor = n.style.backgroundColor;
      el.replaceChildren(...n.childNodes);
    });
  } catch (e) { /* Tower is away: the picture it had stays */ }
}));

// ---------- talking to the helper ----------
// ---------- Ben's "Request for" (2026-11-16): ask for something in someone else's name ----------
// Admins only, never Kids. It's theirs: their Your requests, their "it's ready" news. Starts on Me again
// after 20 minutes without asking, or when the profile changes.
B.reqFor = null; // { id, name, seerr, owner, at }
B.reqForNow = () => {
  const r = B.reqFor;
  if (!r || !B.me || !B.me.admin || B.me.kids || r.owner !== B.me.id || Date.now() - r.at > 20 * 60000) { B.reqFor = null; return null; }
  r.at = Date.now();
  return r;
};
B.family = () => B.cached("family", 300000, () => B.call("GET", "api/family").then((d) => (d.people || []).filter((p) => p.id.replace(/-/g, "").toLowerCase() !== String(d.me || "").replace(/-/g, "").toLowerCase())));
// A "For: Me" picker; put B.reqForHtml() in a page, then call B.reqForFill(root)
B.reqForHtml = () => (B.me && B.me.admin && !B.me.kids ? `<label class="reqfor" title="Who is this request for?">For <select data-reqfor><option value="">Me</option></select></label>` : "");
B.reqForFill = async (root) => {
  const sels = $$("[data-reqfor]", root || document);
  if (!sels.length) return;
  const people = await B.family().catch(() => []);
  const cur = B.reqForNow();
  sels.forEach((sel) => {
    sel.innerHTML = `<option value="">Me</option>` + people.map((p) => `<option value="${esc(p.id)}" ${cur && cur.id === p.id ? "selected" : ""}>${esc(p.name)}${p.seerr ? "" : " (music and books only)"}</option>`).join("");
    sel.closest(".reqfor").classList.toggle("on", !!cur);
    sel.onchange = () => {
      const p = people.find((x) => x.id === sel.value);
      B.reqFor = p ? { id: p.id, name: p.name, seerr: p.seerr || null, owner: B.me.id, at: Date.now() } : null;
      $$("[data-reqfor]").forEach((o) => { o.value = sel.value; o.closest(".reqfor").classList.toggle("on", !!p); });
      if (p) B.toast(`Anything you ask for now is ${p.name}'s. They'll be told when it's ready.`);
    };
  });
};
const reqForBody = (method, path, body) => {
  if (method !== "POST" || !body || typeof body !== "object") return body;
  const isSeerr = path === "api/web/jf/JellyfinEnhanced/jellyseerr/request";
  if (!isSeerr && path !== "api/music/request" && path !== "api/books/request") return body;
  const r = B.reqForNow();
  if (!r) return body;
  if (!isSeerr) return Object.assign({}, body, { for: r.id });
  if (!r.seerr) throw new Error(`${r.name} isn't set up in Seerr yet. Pick Me, or bring them into Seerr (Seerr > Users > Import Jellyfin users).`);
  return Object.assign({}, body, { userId: r.seerr });
};

// Batch list 2 (I1): the last few minutes of what went wrong in this tab (warnings, errors), for Report a problem
const logRing = [];
const ringAdd = (kind, args) => {
  const text = Array.from(args || []).map((a) => (a && a.stack) || (typeof a === "object" ? (() => { try { return JSON.stringify(a); } catch (e) { return String(a); } })() : String(a))).join(" ");
  logRing.push({ at: Date.now(), line: `${new Date().toISOString().slice(11, 23)} ${kind} ${text}`.slice(0, 600) });
  if (logRing.length > 300) logRing.splice(0, logRing.length - 300);
};
["warn", "error"].forEach((k) => {
  const orig = console[k].bind(console);
  console[k] = (...args) => { ringAdd(k === "warn" ? "W" : "E", args); orig(...args); };
});
// Glowfin (Ben 2026-12-08, W1 + W2): crashes and playback problems go to Server > Health > Glowfin problems by
// themselves. Only a short line: the kind, the title, a few words, "Browser" or "Phone browser". At most 5 a visit.
let problemsSent = 0;
B.problem = (kind, detail, what) => {
  if (problemsSent >= 5 || !B.call) return;
  problemsSent++;
  B.call("POST", "api/problems/report", { kind, what: String(what || "").slice(0, 80), detail: String(detail || "").slice(0, 1500), device: /Mobi/.test(navigator.userAgent) ? "Phone browser" : "Browser", version: "browser" }).catch(() => {});
};
window.addEventListener("error", (e) => {
  ringAdd("E", [e.message, `${e.filename || ""}:${e.lineno || ""}`]);
  // Only Glowfin's own scripts (an add-on or extension's error isn't ours)
  if (e.filename && /\/web\/js\//.test(e.filename)) B.problem("crash", `${e.message}\n${e.filename.split("/").pop()}:${e.lineno || ""}:${e.colno || ""}\n${(e.error && e.error.stack) || ""}`);
});
window.addEventListener("unhandledrejection", (e) => ringAdd("E", ["Unhandled", e.reason]));
B.logNote = (...args) => ringAdd("I", args);
B.lastMinuteLog = () => {
  const since = Date.now() - 60000;
  const lines = logRing.filter((x) => x.at >= since).map((x) => x.line);
  return [`page ${location.hash.split("?")[0]} · ${navigator.userAgent}`].concat(lines.length ? lines : logRing.slice(-40).map((x) => x.line)).join("\n");
};
// The picture sent with a report: the playing video's frame when a video plays. Report this page (R3, Ben
// 2026-12-18): otherwise the page itself, drawn by the small modern-screenshot library (loaded the first time),
// so the browser doesn't ask for permission. Covers from another address may come out grey. 4 s at most.
const videoPicture = async () => {
  const v = document.querySelector("video");
  if (!v || !v.videoWidth || v.readyState < 2) return null;
  try {
    const w = Math.min(1280, v.videoWidth), h = Math.round(v.videoHeight * w / v.videoWidth);
    const c = document.createElement("canvas"); c.width = w; c.height = h;
    c.getContext("2d").drawImage(v, 0, 0, w, h);
    return await new Promise((r) => c.toBlob(r, "image/jpeg", 0.7));
  } catch (e) { return null; } // a video from another address can't be read
};
let shotLib = null;
const loadShotLib = () => shotLib || (shotLib = new Promise((done, fail) => {
  if (window.modernScreenshot) return done(window.modernScreenshot);
  const s = document.createElement("script");
  s.src = "web/vendor/modern-screenshot.min.js";
  s.onload = () => (window.modernScreenshot ? done(window.modernScreenshot) : fail(new Error("no library")));
  s.onerror = () => { shotLib = null; fail(new Error("library didn't load")); };
  document.head.appendChild(s);
}));
const pagePicture = async () => {
  const lib = await loadShotLib();
  const scale = Math.min(1, 1280 / Math.max(1, window.innerWidth));
  const blob = await lib.domToBlob(document.body, {
    type: "image/jpeg", quality: 0.7, scale, width: window.innerWidth, height: window.innerHeight,
    backgroundColor: getComputedStyle(document.body).backgroundColor || "#000",
    style: { transform: `translate(${-window.scrollX}px, ${-window.scrollY}px)` },
    filter: (n) => !(n.classList && (n.classList.contains("shade") || n.id === "toast")),
    timeout: 3000,
  });
  return blob && blob.size ? blob : null;
};
B.reportPicture = async () => {
  const vid = await videoPicture();
  if (vid) return vid;
  try { return await Promise.race([pagePicture(), new Promise((r) => setTimeout(() => r(null), 4000))]); } catch (e) { return null; }
};
B.sendReportExtras = async (at, picture) => {
  if (!B.me) return;
  const pic = picture === undefined ? await B.reportPicture() : picture;
  if (pic) {
    fetch(`api/report/picture?at=${at}`, { method: "POST", headers: { "X-Benflix-Token": B.me.token, "Content-Type": "image/jpeg" }, body: pic }).catch(() => {});
  }
  B.call("POST", "api/report/log", { at, log: B.lastMinuteLog() }).catch(() => {});
};
// Report this page (R2): where you are, in words: the page trail, the tab and the cover under the mouse or keys
B.whereNow = () => {
  const parts = [];
  try { JSON.parse(sessionStorage.getItem("benflix.trail") || "[]").forEach((t) => t && t.n && parts.push(t.n)); } catch (e) {}
  if (!parts.length && B.placeName) parts.push(B.placeName);
  const tabs = B.tabsFor ? B.tabsFor(location.hash) : null;
  const tab = tabs && B.PAGE_TABS && B.PAGE_TABS[tabs.page] && B.PAGE_TABS[tabs.page][tabs.on];
  if (tab && parts[parts.length - 1] !== tab[0]) parts.push(tab[0]);
  if (!parts.length) parts.push(location.hash.split("?")[0].replace(/^#\//, "") || "Home");
  const t = document.activeElement;
  const hovered = Array.from(document.querySelectorAll(":hover")).reverse().map((x) => x.closest && x.closest("[data-id]")).find(Boolean);
  const card = (t && t.closest && t.closest("[data-id]")) || hovered;
  const it = card && B.items && B.items[card.dataset.id];
  const lit = it ? (it.Type === "Episode" && it.ParentIndexNumber != null ? `S${it.ParentIndexNumber} E${it.IndexNumber} ${it.Name || ""}` : it.Name) : "";
  return parts.slice(-4).join(" › ") + (lit ? ` (lit: ${String(lit).trim()})` : "");
};
// Report this page (R4): how many reports this browser sent today
B.reportsToday = (add) => {
  const day = new Date().toDateString();
  let s = {};
  try { s = JSON.parse(localStorage.getItem("benflix.reportsToday") || "{}"); } catch (e) {}
  if (s.day !== day) s = { day, n: 0 };
  if (add) { s.n += add; try { localStorage.setItem("benflix.reportsToday", JSON.stringify(s)); } catch (e) {} }
  return s.n;
};
document.addEventListener("click", (e) => { if (e.target.closest && e.target.closest("#rflag") && B.report) B.report(); });
// Report this page (R3): Shift+R anywhere you aren't typing
document.addEventListener("keydown", (e) => {
  if (e.key !== "R" || !e.shiftKey || e.ctrlKey || e.metaKey || e.altKey || !B.me) return;
  const t = e.target;
  if (t && (t.isContentEditable || /^(INPUT|TEXTAREA|SELECT)$/.test(t.tagName))) return;
  e.preventDefault();
  if (B.report) B.report();
});
B.call = async (method, path, body, opts) => {
  body = reqForBody(method, path, body);
  const who = (opts && opts.profile) || B.me;
  const headers = { Accept: "application/json" };
  if (who) { headers["X-Benflix-Token"] = who.token; headers["X-Benflix-Device"] = who.device || ""; }
  if (opts && opts.device) headers["X-Benflix-Device"] = opts.device;
  if (body !== undefined) headers["Content-Type"] = "application/json";
  let r;
  try {
    r = await fetch(path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
  } catch (e) {
    B.towerLost();
    // Ben 2026-11-22: say Tower may be restarting (it comes back by itself) instead of a bare error
    const err = new Error("Couldn't reach Tower. It may be restarting, which takes a few minutes."); err.status = 0; throw err;
  }
  // Tower answers but Jellyfin doesn't (it is restarting)
  if (r.status >= 502 && r.status <= 504 && /^api\/web\/jf\//.test(path)) B.towerLost();
  const text = await r.text();
  let data = null;
  try { data = text ? JSON.parse(text) : null; } catch (e) { data = text; }
  if (r.status === 401 && who && !(opts && opts.quiet401)) {
    who.expired = true;
    B.saveProfiles(B.profiles().map((p) => (p.id === who.id ? Object.assign(p, { expired: true }) : p)));
    if (who === B.me) { B.me = null; B.go("#/who"); }
    throw new Error("Please sign in again.");
  }
  // Jellyfin Enhanced answers {error: true, message: "..."}: only words count, never a bare true (Ben 2026-12-14)
  const words = data && typeof data === "object" ? [data.error, data.message, data.Message].find((x) => typeof x === "string" && x.trim()) : typeof data === "string" && data.length < 300 && !/^\s*</.test(data) ? data.trim() : "";
  if (!r.ok) { const err = new Error(seerrPlain(words, r.status, method, path) || words || `That didn't go through. Try again in a minute. (${r.status})`); err.status = r.status; throw err; }
  return data;
};
// Ben 2026-12-23 ("Seerr returned 409 from http://192.168..."): the plugin hands on Seerr's code and address as they
// are. Say what it means instead; the technical line stays in this tab's log (Report a problem sends it).
const seerrPlain = (words, status, method, path) => {
  if (!/\/JellyfinEnhanced\/jellyseerr\//.test(path)) return "";
  const raw = /^\w*seerr returned (\d{3})\b/i.exec(words || "");
  const code = raw ? +raw[1] : status;
  if (raw) console.warn(words);
  if (method === "POST" && /\/request$/.test(path) && code === 409) return `That's asked for already. You can follow it in ${B.me && B.me.admin ? "Manage" : "Your asks"}.`;
  if (!raw) return "";
  if (code === 403) return "Seerr didn't allow that. The profile may not be allowed to ask, or has used up its asks for now.";
  if (code === 404) return "Seerr doesn't know that one any more.";
  return "Seerr couldn't do that right now. Try again in a minute.";
};
// Tower stopped answering (full check batch 11, Ben 2026-12-21). Pages used to go blank or say "nothing here", and only
// a reload brought them back. Now one line says so, Glowfin keeps trying by itself, and when Tower is back the page you
// are on loads again (never while you watch, play, read or type). One lost question is not enough: it asks once more first.
let lostTry = null, lostTimer = 0;
const towerUp = async () => {
  try {
    const r = await fetch("api/web/jf/System/Info/Public", { cache: "no-store", headers: { "X-Benflix-Token": B.me.token, "X-Benflix-Device": B.me.device || "" }, signal: AbortSignal.timeout(6000) });
    return r.status < 500;
  } catch (e) { return false; }
};
const lostCheck = async () => {
  clearTimeout(lostTimer);
  if (!B.me) { lostTry = null; lostDraw(); return; }
  const up = await towerUp();
  if (lostTry === null) return;
  if (up) {
    const shown = !!$("#lost");
    lostTry = null; lostDraw();
    const a = document.activeElement, typing = a && /^(INPUT|TEXTAREA)$/.test(a.tagName) && a.value;
    if (shown && !typing && !/^#\/(play|bgame|game|books\/(read|pages)|lobby\/|who|signin|letin|welcome)/.test(location.hash)) { B.cache = {}; B.ahead = {}; B.render(); }
    return;
  }
  lostTry++; lostDraw();
  clearTimeout(lostTimer);
  lostTimer = setTimeout(lostCheck, Math.min(20000, 4000 + lostTry * 2000));
};
function lostDraw() {
  const had = $("#lost");
  if (!lostTry) { if (had) had.remove(); return; }
  if (!had) {
    const d = document.createElement("div");
    d.id = "lost"; d.setAttribute("role", "status");
    d.innerHTML = `<span class="dot warn"></span><span class="lw"><b>Can't reach Tower</b> It may be restarting. Glowfin keeps trying by itself.</span><button type="button" class="btn small">Try now</button>`;
    d.querySelector("button").onclick = (e) => B.busy(e.currentTarget, lostCheck);
    document.body.appendChild(d);
    B.keepClear(d, "bottom", true);
  }
  B.lostPage();
}
// A page that drew nothing because Tower was away says so in its middle too
B.lostPage = () => {
  if (!lostTry) return;
  const at = $("#rows") || $("#page > .rows");
  const top = $("#doorTop .sk-b"); // the grey lines of a top that will not come
  if (top) $("#doorTop")?.remove();
  if (at && !at.innerText.trim() && !at.querySelector("img, .poster")) at.innerHTML = B.emptyPage("server", "Tower isn't answering", "It may be restarting, which takes a few minutes. This page fills in by itself when it's back.");
};
B.towerLost = () => {
  if (lostTry !== null || !B.me) return;
  lostTry = 0;
  lostTimer = setTimeout(lostCheck, 1200);
};
addEventListener("online", () => { if (lostTry !== null) lostCheck(); });
B.jf = (method, path, body, opts) => {
  // Issue hunt 2026-12-07 (R3): marking watched, My List, a thumb or the saved spot makes title details asked ahead old
  if (method !== "GET" && /\/(UserPlayedItems|UserFavoriteItems|PlayedItems|FavoriteItems|Rating|UserData)\b/.test(path)) B.ahead = {};
  return B.call(method, "api/web/jf" + path, body, opts);
};
// Jellyfin's "Group movies into collections" swaps movies for their box sets in library lists, so every
// list asks for plain movies (box sets only show on the Collections tab, which asks for them by name).
B.get = (path) => {
  // Speed batch 6 (F4): asked for a moment ago because the pointer rested on its poster (used once, up to 20 s old)
  const early = B.ahead[path];
  if (early) { delete B.ahead[path]; if (Date.now() - early.t < 20000) return early.p; }
  return B.jf("GET", /\/Items\?/.test(path) && !/CollapseBoxSetItems=/.test(path) ? path + "&CollapseBoxSetItems=false" : path);
};
B.ahead = {};
// Speed batch 6 (F4): pointing at a movie or show (or touching it) asks for its title page's details right away,
// so the page usually has them by the time the click lands
B.askAhead = (href) => {
  const m = /^#\/(movie|show)\/([\w-]+)/.exec(href || "");
  if (!m || !B.me || !B.me.id) return;
  const u = B.uid();
  const paths = m[1] === "movie"
    ? [`/Users/${u}/Items/${m[2]}?Fields=${B.FIELDS},People,Studios,MediaSources,ProductionLocations,RemoteTrailers,LocalTrailerCount,Chapters`]
    : [`/Users/${u}/Items/${m[2]}?Fields=${B.FIELDS},People,Studios,RemoteTrailers,LocalTrailerCount`, `/Shows/${m[2]}/Seasons?userId=${u}&Fields=ChildCount`];
  paths.forEach((path) => {
    if (B.ahead[path] && Date.now() - B.ahead[path].t < 20000) return;
    const p = B.jf("GET", path);
    p.catch(() => { delete B.ahead[path]; });
    B.ahead[path] = { t: Date.now(), p };
  });
};
(() => {
  let timer = null;
  const pick = (e) => { const a = e.target.closest && e.target.closest("a.poster[href]"); return a ? a.getAttribute("href") : null; };
  document.addEventListener("mouseover", (e) => {
    const href = pick(e);
    clearTimeout(timer);
    if (href) timer = setTimeout(() => B.askAhead(href), 120);
  }, { passive: true });
  document.addEventListener("touchstart", (e) => { const href = pick(e); if (href) B.askAhead(href); }, { passive: true });
})();
B.uid = () => enc(B.me.id);
// Which episode a show's Play / Resume opens, by episode order (Jellyfin's next up goes by date, so an old
// episode with leftover progress could win): one part way through after the last watched, else the next unwatched.
// Anime movies filed in a show's Specials (Ben 2026-11-22): a special 40 minutes or longer is a movie
B.isMovieSpecial = (e) => !!e && e.ParentIndexNumber === 0 && (e.RunTimeTicks || 0) >= 40 * 60 * 1e7;
// The whole show in story order: seasons in order, each special where TheTVDB says it airs, else by its date
B.storyOrder = (eps) => {
  const sn = (e) => (e.ParentIndexNumber == null ? 1 : e.ParentIndexNumber);
  const out = (eps || []).filter((e) => sn(e) > 0).sort((a, b) => (sn(a) - sn(b)) || ((a.IndexNumber || 0) - (b.IndexNumber || 0)));
  const day = (e) => (e.PremiereDate ? new Date(e.PremiereDate).getTime() : null);
  (eps || []).filter((e) => e.ParentIndexNumber === 0).sort((a, b) => (day(a) || 0) - (day(b) || 0) || (a.IndexNumber || 0) - (b.IndexNumber || 0)).forEach((sp) => {
    let at = out.length;
    if (sp.AirsAfterSeasonNumber != null) {
      at = 0; out.forEach((e, i) => { if (sn(e) >= 1 && sn(e) <= sp.AirsAfterSeasonNumber) at = i + 1; });
      while (at < out.length && out[at].ParentIndexNumber === 0) at++;
    } else if (sp.AirsBeforeSeasonNumber != null) {
      const i = out.findIndex((e) => sn(e) > sp.AirsBeforeSeasonNumber || (sn(e) === sp.AirsBeforeSeasonNumber && (e.IndexNumber || 0) >= (sp.AirsBeforeEpisodeNumber || 1)));
      at = i < 0 ? out.length : i;
    } else if (day(sp)) {
      const i = out.findIndex((e) => sn(e) > 0 && day(e) && day(e) > day(sp));
      at = i < 0 ? out.length : i;
    }
    out.splice(at, 0, sp);
  });
  return out;
};
// Rewatching (Ben 2026-12-04): when the episode played most recently sits before the furthest watched one (you went
// back to an earlier episode), resume it while it's part way through, else offer the episode right after it.
// Marking a batch watched stamps them moments apart, so it only counts when played 10+ minutes after the furthest.
B.rewatchIndex = (list, last) => {
  if (last <= 0) return -1;
  const when = (e) => { const d = (e.UserData || {}).LastPlayedDate; return d ? new Date(d).getTime() : null; };
  let latest = -1;
  list.forEach((e, i) => { const d = when(e); if (d != null && (latest < 0 || d >= when(list[latest]))) latest = i; });
  if (latest < 0 || latest >= last) return -1;
  const far = when(list[last]);
  return far != null && when(list[latest]) <= far + 10 * 60 * 1000 ? -1 : latest;
};
B.pickNextEpisode = (eps) => {
  const list = B.storyOrder((eps || []).filter((e) => e.LocationType !== "Virtual" && (e.ParentIndexNumber !== 0 || B.isMovieSpecial(e))));
  // Ben 2026-12-09 (browser didn't resume): the episode you played most recently, stopped part way, is where you are,
  // whatever is marked watched around it (an episode you went back to stays "watched" in Jellyfin while it has a spot)
  const when = (e) => String((e.UserData || {}).LastPlayedDate || "");
  const latest = list.reduce((b, e) => (when(e) && (!b || when(e) >= when(b)) ? e : b), null);
  if (latest && ((latest.UserData || {}).PlaybackPositionTicks || 0) > 0) return latest;
  let last = -1;
  list.forEach((e, i) => { if ((e.UserData || {}).Played) last = i; });
  const re = B.rewatchIndex(list, last);
  if (re >= 0) return ((list[re].UserData || {}).PlaybackPositionTicks || 0) > 0 ? list[re] : list[re + 1] || null;
  // R1 (Ben 2026-12-17): the first episode after the last watched one. A saved spot further ahead (opened by mistake
  // once) used to win ("Resume E9" after finishing E5); a spot only wins when it was played most recently (above)
  return list[last + 1] || null;
};
B.watchedEp = (it) => !!it && it.Type === "Episode" && !!(it.UserData || {}).Played;
B.showEpisodes = (seriesId, fields) => B.get(`/Shows/${seriesId}/Episodes?userId=${B.uid()}&IsMissing=false&EnableUserData=true${fields ? `&Fields=${fields},SpecialEpisodeNumbers&ImageTypeLimit=1` : "&Fields=SpecialEpisodeNumbers&EnableImages=false"}`).then((r) => r.Items || []);
B.nextEpisode = (seriesId, fields) => B.showEpisodes(seriesId, fields).then((list) => B.pickNextEpisode(list)).catch(() => null);
// Next up lists: a show offered with an already-watched episode, or offered twice (Jellyfin's rewatching mode adds a
// pick after the episode played most recently), gets its real next episode above, rewatches included. Picks part way
// through are left out (they're in Keep watching). Costs nothing when no show needs it.
B.fixNextUp = async (items, fields) => {
  items = items || [];
  const count = {};
  items.forEach((it) => { if (it.SeriesId) count[it.SeriesId] = (count[it.SeriesId] || 0) + 1; });
  const check = [...new Set(items.filter((it) => it.SeriesId && (B.watchedEp(it) || count[it.SeriesId] > 1)).map((it) => it.SeriesId))];
  if (!check.length) return items;
  const picks = {};
  await Promise.all(check.map((id) => B.nextEpisode(id, fields).then((ep) => { picks[id] = ep; })));
  const done = new Set(), seen = new Set();
  return items
    .map((it) => {
      if (!it.SeriesId || !(it.SeriesId in picks)) return it;
      if (done.has(it.SeriesId)) return null;
      done.add(it.SeriesId);
      const ep = picks[it.SeriesId];
      return ep && !((ep.UserData || {}).PlaybackPositionTicks > 0) ? ep : null;
    })
    .filter((x) => x && !seen.has(x.Id) && seen.add(x.Id));
};
// The episodes this person played last, newest first (short: no pictures). Asked once when two rows want it together.
let playedAsk = null;
B.lastPlayed = () => playedAsk || (playedAsk = B.get(`/Items?userId=${B.uid()}&IncludeItemTypes=Episode&Recursive=true&IsMissing=false&SortBy=DatePlayed&SortOrder=Descending&Limit=200&EnableImages=false&EnableUserData=true&EnableTotalRecordCount=false`)
  .then((r) => r.Items || []).catch(() => []).finally(() => { playedAsk = null; }));
// When each show was watched last
B.lastWatched = async () => {
  const out = {};
  (await B.lastPlayed()).forEach((e) => { const at = (e.UserData || {}).LastPlayedDate; if (e.SeriesId && at && !(out[e.SeriesId] > at)) out[e.SeriesId] = at; });
  return out;
};
// Better rows (Ben 2026-12-26, the app's WatchingOrder.kt): Keep watching and Up next start with what you watched last,
// whether you stopped part of the way or are on to the next episode. A next episode that has just arrived counts from
// the day it arrived, so its show comes to the front.
B.begun = (it) => { const ud = it.UserData || {}; return !!ud.Played || ud.PlaybackPositionTicks > 0 || ud.PlayedPercentage > 0; };
B.isNewEp = (it) => it.Type === "Episode" && !B.begun(it) && B.isNew(it) && (!it.PremiereDate || Date.now() - new Date(it.PremiereDate) < 30 * 86400000);
B.watchingOrder = (partWay, nextUp, last) => {
  const seen = new Set(), key = (it) => it.SeriesId || it.Id;
  const at = (it) => Math.max(0, ...[(it.UserData || {}).LastPlayedDate, (last || {})[key(it)], B.isNewEp(it) ? it.DateCreated : ""].filter(Boolean).map((d) => Date.parse(d) || 0));
  return partWay.concat(nextUp).filter((it) => !seen.has(key(it)) && seen.add(key(it))).map((it) => [at(it), it]).sort((a, b) => b[0] - a[0]).map((x) => x[1]);
};
// Keep watching: an episode marked watched isn't "in progress" (old leftover progress), except the one you went back
// to and are part way through rewatching (the pick above for its show)
// R1 (Ben 2026-12-17): an unwatched episode with a stray spot (opened by mistake, further ahead than where you are) is
// left out too: each show's card is the episode B.nextEpisode picks. Kept when the show couldn't be checked.
B.keepResume = async (items) => {
  items = items || [];
  if (!items.some((it) => it.Type === "Episode")) return items;
  // Speed check 2026-12-23: a part-way episode that is its show's most recently played one is always the pick (the first
  // rule of B.pickNextEpisode). One small ask for the last ones played settles those, so the shows' whole episode lists
  // (over 1,000 for One Piece) are only asked for when there is a doubt.
  const recent = await B.lastPlayed();
  const at = (e) => String((e.UserData || {}).LastPlayedDate || ""), latest = {};
  recent.forEach((e) => { if (e.SeriesId && at(e) && (!latest[e.SeriesId] || at(e) > at(latest[e.SeriesId]))) latest[e.SeriesId] = e; });
  const sure = (it) => (it.UserData || {}).PlaybackPositionTicks > 0 && (it.ParentIndexNumber !== 0 || B.isMovieSpecial(it)) && (latest[it.SeriesId] || {}).Id === it.Id;
  const pickOf = {};
  const pick = (id) => pickOf[id] || (pickOf[id] = B.nextEpisode(id));
  const ok = await Promise.all(items.map((it) => {
    if (it.Type !== "Episode") return true;
    if (!it.SeriesId) return !B.watchedEp(it);
    if (sure(it)) return true;
    return pick(it.SeriesId).then((ep) => (B.watchedEp(it) ? !!ep && ep.Id === it.Id : !ep || ep.Id === it.Id));
  }));
  return items.filter((_, i) => ok[i]);
};
// Play button on a show: the episode above, else Jellyfin's next up, else the first episode
B.seriesNextEp = (seriesId) => B.nextEpisode(seriesId)
  .then((ep) => ep || B.get(`/Shows/NextUp?SeriesId=${seriesId}&UserId=${B.uid()}&Limit=1&EnableResumable=true`).then((r) => (r.Items || [])[0]).catch(() => null))
  .then((ep) => ep || B.get(`/Shows/${seriesId}/Episodes?UserId=${B.uid()}&Limit=1`).then((x) => (x.Items || [])[0]).catch(() => null));
B.cache = {};
// Speed batch 14 (14B): rows that needed the same list at the same moment (the libraries, the anime titles, the
// what-is-on-Glowfin list) each made their own ask, because an answer was only shared once it was back. An ask
// that is still on its way is now shared too. (Per B.cache box, so picking another profile starts clean.)
const cacheBusy = new WeakMap();
B.cached = (key, ms, fn) => {
  const box = B.cache;
  const c = box[key];
  if (c && Date.now() - c.t < ms) return Promise.resolve(c.v);
  let busy = cacheBusy.get(box);
  if (!busy) { busy = {}; cacheBusy.set(box, busy); }
  if (busy[key]) return busy[key];
  const p = cachedFetch(box, key, c, fn);
  busy[key] = p;
  const done = () => { if (busy[key] === p) delete busy[key]; };
  p.then(done, done);
  return p;
};
const cachedFetch = async (box, key, c, fn) => {
  let v;
  try {
    v = await fn();
  } catch (e) {
    // Backups (Ben 2026-12-08, F1: "We should never have an area just stop working"): when a list can't be
    // refreshed, the last good copy is shown (this tab's, else the one kept in this browser) instead of an error
    const old = c || B.keptRead(key);
    // (who you are on Requests isn't something you look at, so it needs no "saved copy" note)
    if (old && old.v != null) { if (key !== "seerr-me") B.savedCopyNote(old.t); return old.v; }
    throw e;
  }
  // Deep check 2026-11-29: an answer still on its way when someone picked another profile (which empties this)
  // was kept for the new person. It's only kept when nothing was emptied while it was fetched.
  if (box === B.cache) { box[key] = { t: Date.now(), v }; B.keptWrite(key, v); }
  return v;
};
// The last good answer of each list, kept in this browser between visits (per profile, about 80 lists, each up to
// 300 KB), so a new tab opened while Tower restarts or a site is out still shows your rows
const KEPT_MAX = 80;
const keptKey = (key) => (B.me && B.me.id ? `gf.kept.${B.me.id}.${key}` : "");
const keptList = () => { try { return JSON.parse(localStorage.getItem("gf.kept.list") || "[]"); } catch (e) { return []; } };
B.keptRead = (key) => {
  const k = keptKey(key);
  if (!k) return null;
  try { return JSON.parse(localStorage.getItem(k) || "null"); } catch (e) { return null; }
};
// Speed batch 14 (14C): the copy used to be written the instant each answer landed, which is the instant the page
// is drawing that row (ten or more within a second on Home). It's now written when the browser has a quiet moment.
// (14A) A list of thousands of titles is over the size limit anyway, so it isn't turned into text just to find out.
B.keptWrite = (key, v) => {
  const k = keptKey(key);
  if (!k || v == null) return;
  if (Array.isArray(v) && v.length > 1500) return;
  const t = Date.now();
  const run = () => keptWriteNow(k, t, v);
  if (window.requestIdleCallback) window.requestIdleCallback(run, { timeout: 3000 });
  else setTimeout(run, 300);
};
const keptWriteNow = (k, t, v) => {
  try {
    const text = JSON.stringify({ t, v });
    if (text.length > 300000) return;
    localStorage.setItem(k, text);
    const list = keptList().filter((x) => x !== k);
    list.push(k);
    while (list.length > KEPT_MAX) localStorage.removeItem(list.shift());
    localStorage.setItem("gf.kept.list", JSON.stringify(list));
  } catch (e) {
    // Browser storage full: the oldest kept lists make room next time
    try { const list = keptList(); for (const x of list.splice(0, 10)) localStorage.removeItem(x); localStorage.setItem("gf.kept.list", JSON.stringify(list)); } catch (e2) {}
  }
};
// The newest Glowfin's notes: GitHub first, Tower's kept copy when GitHub can't answer or the home's hourly limit
// is used up (Backups F8, Ben 2026-12-08)
B.release = () => B.cached("gf-release", 600000, async () => {
  try {
    const r = await fetch("https://api.github.com/repos/TheBenPsych/MyStream/releases/tags/latest-build");
    if (r.ok) return await r.json();
  } catch (e) {}
  const t = await fetch("update/release.json", { cache: "no-store" });
  if (!t.ok) throw new Error("No copy of the newest version");
  return t.json();
});
let savedNoteAt = 0;
B.savedCopyNote = (t) => {
  if (Date.now() - savedNoteAt < 300000) return;
  savedNoteAt = Date.now();
  const mins = Math.max(1, Math.round((Date.now() - (t || Date.now())) / 60000));
  const ago = mins < 60 ? `${mins} min` : mins < 1440 ? `${Math.round(mins / 60)} h` : `${Math.round(mins / 1440)} days`;
  setTimeout(() => { if (B.toast) B.toast(`Showing a saved copy from ${ago} ago. It freshens by itself.`); }, 0);
};

// Speed batch 2 (B4): at home (Glowfin opened as http://<Tower>:8097) pictures come straight from Jellyfin on the
// same computer instead of through Tower's helper. Remembered for this visit, so later pages use it from the start.
B.jfBase = sessionStorage.getItem("gf-jf-direct") || "";
if (!B.jfBase && location.protocol === "http:" && location.port === "8097") {
  const base = `http://${location.hostname}:8096`, stop = new AbortController();
  setTimeout(() => stop.abort(), 2000);
  fetch(base + "/System/Info/Public", { signal: stop.signal, cache: "no-store" })
    .then((r) => (r.ok ? r.json() : null))
    .then((j) => { if (j && j.Id) { B.jfBase = base + "/"; sessionStorage.setItem("gf-jf-direct", B.jfBase); } })
    .catch(() => {});
}
// Pictures from Jellyfin (an <img> can't send the sign-in header, so it rides in the address)
B.img = (id, type, o) => {
  o = o || {};
  if (!id) return "";
  // Speed batch 3 (C5): WebP is about a third smaller than the JPEG Jellyfin sends otherwise
  let q = `quality=${o.q || 88}&format=Webp`;
  if (o.h) q += `&fillHeight=${o.h}`;
  if (o.w) q += `&fillWidth=${o.w}`;
  if (o.tag) q += `&tag=${enc(o.tag)}`;
  return `${B.jfBase || "api/web/jf/"}Items/${enc(id)}/Images/${type || "Primary"}${o.index != null ? "/" + o.index : ""}?${q}&api_key=${enc(B.me.token)}`;
};
// At home pictures come straight from Jellyfin (B.jfBase), which to a browser is another site: it shows them, but won't
// let the page look at their colours. This is the address of a tiny copy through Tower's helper, which can be read.
B.readable = (src) => (B.jfBase && String(src).startsWith(B.jfBase)
  ? "api/web/jf/" + src.slice(B.jfBase.length).replace(/([?&])fill(Width|Height)=\d+/g, "$1fill$2=96") : src);
// Speed batch 5 (E2): posters asked for at the size they are shown (times the screen's sharpness), in steps of 60
// so the same few sizes are reused. Was a fixed 420 pixels for a 252-pixel-tall poster.
B.posterH = () => {
  if (B._posterH) return B._posterH;
  const w = parseFloat(getComputedStyle(document.documentElement).getPropertyValue("--poster-w")) || 168;
  B._posterH = Math.max(240, Math.min(900, Math.ceil((w * 1.5 * (window.devicePixelRatio || 1)) / 60) * 60));
  return B._posterH;
};
addEventListener("resize", () => { B._posterH = 0; });
// Speed batch 5 (E3): the tiny blurry preview Jellyfin sends with every picture (BlurHash), drawn as the card's
// background until the poster arrives. 4 x 6 dots, decoded once per picture and kept.
B._blur = {};
B.blurOf = (it) => {
  const hashes = (it.ImageBlurHashes || {}).Primary || {};
  const tag = it.Type === "Episode" ? null : (it.ImageTags || {}).Primary;
  const hash = tag && hashes[tag];
  if (!hash || hash.length < 6) return "";
  if (B._blur[hash] !== undefined) return B._blur[hash];
  let url = "";
  try {
    const C = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz#$%*+,-.:;=?@[]^_{|}~";
    const d83 = (t, a, b) => { let v = 0; for (let i = a; i < b; i++) v = v * 83 + C.indexOf(t[i]); return v; };
    const lin = (v) => { v /= 255; return v <= 0.04045 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4); };
    const srgb = (v) => { v = Math.max(0, Math.min(1, v)); return Math.round(v <= 0.0031308 ? v * 12.92 * 255 : (1.055 * Math.pow(v, 1 / 2.4) - 0.055) * 255); };
    const sp = (v, e) => Math.sign(v) * Math.pow(Math.abs(v), e);
    const size = d83(hash, 0, 1), nx = (size % 9) + 1, ny = Math.floor(size / 9) + 1;
    const maxV = (d83(hash, 1, 2) + 1) / 166;
    const dc = d83(hash, 2, 6);
    const cols = [[lin(dc >> 16), lin((dc >> 8) & 255), lin(dc & 255)]];
    for (let i = 1; i < nx * ny; i++) {
      const v = d83(hash, 4 + i * 2, 6 + i * 2);
      cols.push([sp((Math.floor(v / 361) - 9) / 9, 2) * maxV, sp(((Math.floor(v / 19) % 19) - 9) / 9, 2) * maxV, sp(((v % 19) - 9) / 9, 2) * maxV]);
    }
    const W = 4, H = 6, cv = document.createElement("canvas");
    cv.width = W; cv.height = H;
    const ctx = cv.getContext("2d"), img = ctx.createImageData(W, H);
    for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) {
      let rr = 0, g = 0, b = 0;
      for (let j = 0; j < ny; j++) for (let i = 0; i < nx; i++) {
        const f = Math.cos((Math.PI * x * i) / W) * Math.cos((Math.PI * y * j) / H), c = cols[i + j * nx];
        rr += c[0] * f; g += c[1] * f; b += c[2] * f;
      }
      const o = 4 * (x + y * W);
      img.data[o] = srgb(rr); img.data[o + 1] = srgb(g); img.data[o + 2] = srgb(b); img.data[o + 3] = 255;
    }
    ctx.putImageData(img, 0, 0);
    url = cv.toDataURL();
  } catch (e) { url = ""; }
  B._blur[hash] = url;
  return url;
};
// The name on a cover with no picture. Its longest word says how small the letters have to be to keep it whole.
B.longest = (name) => Math.max(1, ...String(name || "").split(/\s+/).map((w) => w.length));
B.nt = (name) => `<span class="nt" style="--n:${B.longest(name)}">${esc(name)}</span>`;
B.poster = (it, h) => {
  const tags = it.ImageTags || {};
  // Episodes show the show's own cover (the one picked in Change poster), never the episode's still
  if (it.Type === "Episode" && it.SeriesId) return B.img(it.SeriesId, "Primary", { h: h || 400, tag: it.SeriesPrimaryImageTag });
  if (tags.Primary) return B.img(it.Id, "Primary", { h: h || 400, tag: tags.Primary });
  if (it.SeriesPrimaryImageTag) return B.img(it.SeriesId, "Primary", { h: h || 400, tag: it.SeriesPrimaryImageTag });
  if (it.AlbumPrimaryImageTag) return B.img(it.AlbumId, "Primary", { h: h || 400 });
  return "";
};
// Glass theme upgrade (Ben 2026-12-12, G5): the soft colour behind the page follows the top picture. A tiny copy
// (48 wide) is asked for, so it costs next to nothing; CSS stretches and softens it. Pages with no title show the
// fixed deep-sea colour (the #glassWash element's own background). Settings > Look > Glass colour picks
// picture / deep sea / off (saved in this browser).
B.glassWash = (url) => {
  let box = document.getElementById("glassWash");
  if (!box) {
    box = document.createElement("div");
    box.id = "glassWash";
    box.setAttribute("aria-hidden", "true");
    box.innerHTML = '<div class="pic"></div><div class="pic"></div>';
    document.body.prepend(box);
  }
  const top = document.getElementById("doorTop");
  if (top) top.classList.toggle("washed", !!url);
  if (!url) return;
  // Glowfin's own look (Finish B5) paints the colour flat with no blur, so it asks for an even smaller copy (12 wide):
  // only the picture's colours are left, none of its shapes
  const px = document.documentElement.classList.contains("th-glass") ? 48 : 12;
  const tiny = url.replace(/fillWidth=\d+/, "fillWidth=" + px).replace(/fillHeight=\d+/, "fillHeight=" + px).replace(/quality=\d+/, "quality=60");
  const pics = box.querySelectorAll(".pic");
  const on = box.querySelector(".pic.on");
  if (on && on.dataset.src === tiny) return;
  const next = on === pics[0] ? pics[1] : pics[0];
  const img = new Image();
  img.onload = () => {
    next.dataset.src = tiny;
    next.style.backgroundImage = `url('${tiny}')`;
    next.classList.add("on");
    if (on) on.classList.remove("on");
  };
  img.src = tiny;
};
B.glassColour = () => { try { return localStorage.getItem("glowfin.glassColour") || "picture"; } catch (e) { return "picture"; } };
B.setGlassColour = (v) => {
  try { localStorage.setItem("glowfin.glassColour", v); } catch (e) {}
  document.documentElement.classList.toggle("gw-sea", v === "sea");
  document.documentElement.classList.toggle("gw-off", v === "off");
};
B.setGlassColour(B.glassColour());
if (document.body) B.glassWash(null);
else document.addEventListener("DOMContentLoaded", () => B.glassWash(null));
B.backdrop = (it, w) => {
  if (it.BackdropImageTags && it.BackdropImageTags.length) return B.img(it.Id, "Backdrop", { w: w || 1600, tag: it.BackdropImageTags[0], index: 0 });
  if (it.ParentBackdropImageTags && it.ParentBackdropImageTags.length) return B.img(it.ParentBackdropItemId, "Backdrop", { w: w || 1600, tag: it.ParentBackdropImageTags[0], index: 0 });
  if (it.ImageTags && it.ImageTags.Thumb) return B.img(it.Id, "Thumb", { w: w || 1600 });
  return "";
};
B.thumb = (it, w) => {
  const tags = it.ImageTags || {};
  if (it.Type === "Episode" && tags.Primary) return B.img(it.Id, "Primary", { w: w || 520, tag: tags.Primary });
  if (tags.Thumb) return B.img(it.Id, "Thumb", { w: w || 520, tag: tags.Thumb });
  if (it.ParentThumbItemId) return B.img(it.ParentThumbItemId, "Thumb", { w: w || 520 });
  return B.backdrop(it, w || 520) || B.poster(it);
};

// ---------- time words ----------
const TICKS = 10000000;
B.TICKS = TICKS;
// "1 season", "2 seasons"
B.many = (n, word) => `${n} ${word}${n === 1 ? "" : "s"}`;
B.minutes = (ticks) => Math.round((ticks || 0) / TICKS / 60);
B.len = (min) => (min >= 60 ? `${Math.floor(min / 60)} h ${min % 60 ? (min % 60) + " min" : ""}`.trim() : `${min} min`);
B.clock = (d) => d.toLocaleTimeString([], { hour: "numeric", minute: "2-digit" });
// Jellyfin feel T2 (Ben 2026-12-16): "Ends 9:42 PM" on a film's page, kept right while the page stays open
B.endsWords = (mins) => "Ends " + B.clock(new Date(Date.now() + mins * 60000));
setInterval(() => { document.querySelectorAll(".tp-ends").forEach((el) => { el.textContent = B.endsWords(+el.dataset.mins || 0); }); }, 30000);
B.hms = (s) => {
  s = isFinite(s) ? Math.max(0, Math.floor(s || 0)) : 0;
  const h = Math.floor(s / 3600), m = Math.floor((s % 3600) / 60), x = s % 60;
  return (h ? h + ":" + String(m).padStart(2, "0") : m) + ":" + String(x).padStart(2, "0");
};
B.when = (iso) => {
  const d = new Date(iso); if (isNaN(d)) return "";
  const today = new Date();
  return d.toDateString() === today.toDateString() ? B.clock(d) : d.toLocaleDateString([], { weekday: "short", month: "short", day: "numeric" }) + ", " + B.clock(d);
};
B.day = (iso) => { const d = new Date(iso); return isNaN(d) ? "" : d.toLocaleDateString([], { month: "long", day: "numeric", year: d.getFullYear() === new Date().getFullYear() ? undefined : "numeric" }); };
B.greeting = () => { const h = new Date().getHours(); return h < 12 ? "Good morning" : h < 18 ? "Good afternoon" : "Good evening"; };

// ---------- pages ----------
const ROUTES = [];
let timers = [], leaving = [];
B.route = (re, fn) => ROUTES.push([re, fn]);
B.every = (ms, fn) => timers.push(setInterval(fn, ms));
B.onLeave = (fn) => leaving.push(fn);
B.go = (hash, opts) => {
  if (location.hash === hash) B.render();
  else if (opts && opts.replace) location.replace(hash);
  else location.hash = hash;
};
B.back = () => (history.length > 1 ? history.back() : B.go("#/home"));
B.page = () => $("#page");
B.nav = 0;
// Back (or opening the same door again within 10 minutes) comes back where you were on the page, like the TV
const spots = {};
let shownHash = "";
const KEEPS_PLACE = /^#\/(home|movies|shows|music|books|live|games|requests|search|grid|mgrid|browse|songs|liked|mine|settings|sets|week)\b/;
// Pop-out player (picture in picture): leaving the player while the video is popped out keeps the
// player page alive but hidden (nothing is removed, so the small window keeps playing, like YouTube).
// B.kept = { el, hash, stop(), back(), pause() } while that is happening.
B.kept = null;
const runLeaving = () => {
  timers.forEach(clearInterval); timers = [];
  const l = leaving; leaving = [];
  l.forEach((f) => { try { f(); } catch (e) {} });
};
const keptPill = () => {
  let pill = $("#keptPill");
  if (!B.kept) return pill && pill.remove();
  if (!pill) {
    pill = document.createElement("button");
    pill.id = "keptPill"; pill.className = "kept-pill";
    pill.title = "The video is playing in the pop-out window. Click to go back to the full player.";
    pill.onclick = () => B.restoreKept();
    document.body.appendChild(pill);
  }
  pill.innerHTML = `${I("pip")}<span>Back to the video</span>`;
  B.keepClear(pill, "bottom", true);
};
B.keepPage = (hash, hooks) => {
  if (B.kept) B.dropKept();
  const el = $("#page");
  el.id = "keptPage";
  el.classList.add("kept-page");
  const fresh = document.createElement("div");
  fresh.id = "page";
  el.parentNode.insertBefore(fresh, el);
  B.kept = Object.assign({ el, hash }, hooks);
  keptPill();
};
// The pop-out was closed (or something else started playing): stop the video and throw the page away
B.dropKept = () => {
  const k = B.kept;
  if (!k) return;
  B.kept = null;
  try { k.stop && k.stop(); } catch (e) {}
  k.el.remove();
  keptPill();
};
// "Back to tab" in the pop-out, the pill, or Back/Forward to the player: show the full player again
B.restoreKept = (onHashAlready) => {
  const k = B.kept;
  if (!k) return;
  B.kept = null;
  keptPill();
  if (spots && shownHash && KEEPS_PLACE.test(shownHash)) spots[shownHash] = { y: window.scrollY, at: Date.now() };
  runLeaving();
  B.closeAll();
  const now = $("#page");
  if (now) now.remove();
  k.el.id = "page";
  k.el.classList.remove("kept-page");
  ++B.nav;
  if (!onHashAlready && location.hash !== k.hash) history.pushState(null, "", k.hash);
  shownHash = k.hash;
  try { k.back && k.back(); } catch (e) {}
  if (document.pictureInPictureElement) document.exitPictureInPicture().catch(() => {});
};
B.render = async () => {
  if (B.kept && location.hash === B.kept.hash) return B.restoreKept(true);
  if (shownHash && KEEPS_PLACE.test(shownHash)) spots[shownHash] = { y: window.scrollY, at: Date.now() };
  shownHash = location.hash || "#/who";
  runLeaving();
  B.closeAll();
  const hash = location.hash || "#/who";
  const nav = ++B.nav;
  if (!B.me && !/^#\/(who|signin|letin)/.test(hash)) {
    const last = load("benflix.last");
    if (last && sessionStorage.getItem("benflix.picked") === last) B.pick(last);
    if (!B.me) return B.go("#/who");
  }
  // No games on Kids (Ben 2026-12-26): nothing there leads to one, and an old link goes Home
  if (B.me && B.me.kids && /^#\/(games|console|game|playgame|bgame|playb)\b/.test(hash)) return B.go("#/home", { replace: true });
  // Speed batch 1 (W1): only Home, Who's watching and signing in are ready the moment Glowfin opens. Every other place
  // waits for the rest of Glowfin's files, which load just after (a moment, only on the first page of a visit).
  if (B.allLoaded && !/^#\/(who|signin|letin|home)\b/.test(hash)) {
    await B.allLoaded;
    if (nav !== B.nav) return;
  }
  for (const [re, fn] of ROUTES) {
    const m = hash.slice(1).match(re);
    if (m) {
      window.scrollTo(0, 0);
      B.placeName = "";
      if (B.me) B.subDub().catch(() => {});
      try { await fn(m, nav); } catch (e) { if (nav === B.nav) B.fail(e); }
      if (nav === B.nav && B.sd && Object.keys(B.sd).length) B.paintSubDub(document);
      if (nav === B.nav) { B.where(hash); B.tabName(); B.lostPage(); }
      const spot = spots[hash];
      if (spot && spot.y > 0 && Date.now() - spot.at < 6e5 && nav === B.nav) {
        // rows can still be loading in: try now and once more when they have
        const put = () => { if (nav === B.nav && window.scrollY < 5) window.scrollTo(0, Math.min(spot.y, document.documentElement.scrollHeight - innerHeight)); };
        put();
        setTimeout(put, 700);
      }
      return;
    }
  }
  B.go(B.me ? "#/home" : "#/who");
};
B.alive = (nav) => nav === B.nav;
// The browser tab, its history and bookmarks say which page it is (every one said just "Glowfin")
B.tabName = () => {
  const h = location.hash, id = (h.match(/^#\/play\/([\w-]+)/) || [])[1], it = id && (B.items || {})[id];
  const name = it ? it.SeriesName || it.Name : /^#\/(home|who|signin|letin)?$/.test(h) ? "" : B.placeName;
  document.title = name ? `${name} · Glowfin` : "Glowfin";
};
// Puts the remote or keyboard on a page's first button. A finger needs no starting place, and there the ring looked
// like something was already picked.
B.startOn = (el) => { if (el && !document.documentElement.classList.contains("touch")) el.focus({ preventScroll: true }); };
// One safety net for every page: code words never reach the screen. Messages Tower wrote in plain words pass through.
B.say = (e) => {
  const m = String((e && e.message) || e || "");
  if (/Failed to fetch|NetworkError|Load failed|network (error|request)/i.test(m)) return "Couldn't reach Tower. It may be restarting, which takes a few minutes. Try again then.";
  const code = e instanceof TypeError || e instanceof ReferenceError || e instanceof RangeError || e instanceof SyntaxError
    || /is not a function|is not defined|is not iterable|Cannot read|Cannot set|undefined|Unexpected (token|end)|JSON|\[object |=>|\|\||\(\)|^\w+Error\b/.test(m);
  if (!m || code) { if (m) console.error(e); return "Tower gave an answer Glowfin didn't expect. Try again in a moment."; }
  return m;
};
B.fail = (e) => {
  console.error(e);
  // An old link or bookmark to something that has been taken off Tower
  if (e && e.status === 404 && /^#\/(movie|show|collection|person|album|artist|playlist|play|book|game)\//.test(location.hash)) {
    B.page().innerHTML = B.top("") + B.emptyPage("info", "This isn't on Glowfin any more", "It may have been taken off, or swapped for a new copy. Search finds it if it's still here.", '<a class="btn white" href="#/search">Search</a><a class="btn" href="#/home">Go to Home</a>');
    B.wireTop();
    return;
  }
  // New look: the soft picture, one plain sentence and one white button
  B.page().innerHTML = B.top("") + B.emptyPage(e && e.status === 0 ? "server" : "info", e && e.status === 0 ? "Tower isn't answering" : "Something went wrong", B.say(e), `<button class="btn white" onclick="B.cache = {}; B.render()">Try again</button>`);
  B.wireTop();
};
window.addEventListener("hashchange", B.render);
// Glowfin (Ben 2026-12-08, S1): watched marks, favourites and new arrivals from any device show here too. Once a
// minute while the tab is in view, two tiny questions ask Jellyfin how many titles changed for you (or arrived) since
// this tab opened; when a number moves, Home, the movie/show/anime pages and title pages load again once you've left
// the page alone for a few seconds (your place on the page is kept).
// Speed check 2026-12-13 (Y5): a watched mark or a favourite only drops the saved answers that hold marks (the rest,
// like Top 10, the list of what's owned and which titles are anime, stay), and new arrivals drop everything at most
// once every 3 minutes, so a library scan no longer reloads the page over and over.
(() => {
  const LIVE = /^#\/(home|movies|shows|anime|movie\/|show\/)/;
  const MARKS = /^(series:|grid-|finish-sets|new-seasons|holiday:)/;
  const LIBRARY_GAP_MS = 180000;
  const from = new Date(Date.now() - 60000).toISOString();
  let seenMine = null, seenAdded = null, busy = false, waiting = false, lastTouch = Date.now(), forUser = null;
  let libraryDue = false, libraryAt = 0;
  ["keydown", "pointerdown", "wheel", "touchstart"].forEach((k) => addEventListener(k, () => { lastTouch = Date.now(); }, { passive: true }));
  const showNow = () => {
    if (libraryDue && Date.now() - libraryAt >= LIBRARY_GAP_MS) {
      libraryDue = false; libraryAt = Date.now();
      B.cache = {}; B.ahead = {};
      waiting = true;
    }
    if (!waiting || document.hidden || !LIVE.test(location.hash) || Date.now() - lastTouch < 8000) return;
    if (document.querySelector("#pl, .sheet.open, .modal.open, body.title-open")) return;
    waiting = false;
    B.render();
  };
  const check = async () => {
    if (busy || document.hidden || !B.me || !B.me.id) return;
    if (forUser !== B.me.id) { forUser = B.me.id; seenMine = seenAdded = null; libraryDue = false; }
    busy = true;
    try {
      const ask = (k) => B.jf("GET", `/Users/${B.uid()}/Items?Recursive=true&${k}=${encodeURIComponent(from)}&IncludeItemTypes=Movie,Episode,Series,Season&Limit=1&EnableImages=false&EnableUserData=false&EnableTotalRecordCount=true`);
      const [mine, added] = await Promise.all([ask("MinDateLastSavedForUser"), ask("MinDateLastSaved")]);
      const nowMine = (mine && mine.TotalRecordCount) || 0, nowAdded = (added && added.TotalRecordCount) || 0;
      if (seenMine !== null && forUser === B.me.id) {
        if (nowAdded !== seenAdded) libraryDue = true;
        else if (nowMine !== seenMine) {
          Object.keys(B.cache).forEach((k) => { if (MARKS.test(k)) delete B.cache[k]; });
          B.ahead = {};
          waiting = true;
        }
        showNow();
      }
      seenMine = nowMine; seenAdded = nowAdded;
    } catch (e) { /* Tower away for a moment: try again next time */ } finally { busy = false; }
  };
  setInterval(check, 60000);
  setInterval(showNow, 3000);
  document.addEventListener("visibilitychange", () => { if (!document.hidden) check(); });
})();
// Speed batch 1 (Ben 2026-12-06, W1): the files Home doesn't need (games, music, books, the player, the Server page,
// the Lobby...) are listed in index.html as GF_LATER and load in their usual order right after the page is up, so
// Home isn't kept waiting for them. B.allLoaded is done once they all have.
B.allLoaded = new Promise((done) => {
  const list = window.GF_LATER || [];
  if (!list.length) return done();
  const go = () => {
    let left = list.length;
    list.forEach((src) => {
      const s = document.createElement("script");
      s.src = src; s.async = false;
      s.onload = s.onerror = () => { if (--left === 0) done(); };
      document.head.appendChild(s);
    });
  };
  const soon = () => setTimeout(go, 50);
  // A file Tower is slow to send no longer holds every page that waits for these: after 20 seconds they go ahead
  setTimeout(done, 20000);
  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", soon, { once: true }); else soon();
});
B.q = (k) => new URLSearchParams((location.hash.split("?")[1] || "")).get(k);

// ---------- "Where am I" line (Idea Box 24) ----------
// Deeper pages show a small "Movies > Action > Die Hard" in the top bar, in place of the door name.
// Click any part to jump back to it. The trail lives for this tab only.
const TRAIL_KEY = "benflix.trail";
B.placeName = "";
// Next and Previous on a details page swap the page (trail.js), so the one you leave doesn't stay in the line
B.whereSwap = () => {
  try { sessionStorage.setItem(TRAIL_KEY, JSON.stringify(JSON.parse(sessionStorage.getItem(TRAIL_KEY) || "[]").filter((t) => t.h !== location.hash))); } catch (e) { /* private window: the line just grows */ }
};
B.where = (hash) => {
  let trail = [];
  try { trail = JSON.parse(sessionStorage.getItem(TRAIL_KEY) || "[]"); } catch (e) {}
  const page = hash.split("?")[0];
  if (/^#\/(home|who|signin|letin|welcome)$/.test(page)) trail = [];
  // A door or a page from the top bar starts a new line (Movies then Shows isn't "Movies > Shows")
  if (/^#\/(movies|shows|anime|live|music|games|books|requests|search|me)$/.test(page)) trail = [];
  // V12 (Ben 2026-12-14): a tab under a door (All movies, Genres, Shows under Anime...) and Settings, Help and Server
  // start a new line too, so tabs don't add the door again ("Anime > Shows > Anime") and Me pages don't chain on
  if ((B.tabsFor && B.tabsFor(hash)) || /^#\/(settings|help|server)(\/|$)/.test(page)) trail = [];
  // A phone shows Help as a list first, so one of its pages goes back to it (full check 9B)
  if (B.phoneLayout() && /^#\/help\/\w/.test(page)) trail = [{ h: "#/help", n: "Help" }];
  const name = B.placeName || "";
  const at = trail.findIndex((t) => t.h === hash);
  if (at >= 0) trail = trail.slice(0, at + 1);
  else if (name && trail.length && trail[trail.length - 1].n === name) trail[trail.length - 1] = { h: hash, n: name.slice(0, 80) };
  else if (name) trail.push({ h: hash, n: name.slice(0, 80) });
  trail = trail.slice(-6);
  try { sessionStorage.setItem(TRAIL_KEY, JSON.stringify(trail)); } catch (e) {}
  // Navigation redesign (approved pc-back): deeper pages get the named Back button ("‹ Action") and the
  // where-am-I line in the header, in place of the page's name. Phone-sized windows show only Back (full check 2I,
  // Ben 2026-12-21): there the line said the same words again, cut off.
  const top = $(".top");
  if (!top || trail.length < 2 || /^#\/(home|who|signin|letin|welcome|play\/|playgame|playb|game|read)/.test(page)) return;
  const start = $(".hstart", top);
  if (!start) return;
  const steps = B.phoneLayout() || !name ? [] : trail.slice(-4);
  const here = trail.findIndex((t) => t.h === hash);
  const prev = trail[(here >= 0 ? here : trail.length) - 1] || trail[trail.length - 2];
  start.innerHTML = `<button type="button" class="nback" id="nback" title="Back">${I("left")}<span>${esc(prev ? prev.n : "Back")}</span></button>
    ${steps.length ? `<span class="place where">${steps.map((t, i) => (i === steps.length - 1 || t.h === hash
    ? `<b role="heading" aria-level="1">${esc(t.n)}</b>`
    : `<a href="${esc(t.h)}">${esc(t.n)}</a>`)).join('<span class="sep">›</span>')}</span>` : ""}`;
  $("#nback").onclick = () => B.back();
};

// ---------- top bar ----------
// Navigation redesign (approved tb-header): the page's own header. On the left the door's name in its colour
// (deeper pages: the named Back button and the where-am-I line, see B.where); on the right the clock.
// The logo, Search and your picture live in the rail now (js/nav.js).
B.top = (place, color, opts) => {
  opts = opts || {};
  if (place) { B.placeName = place; B.tabName(); }
  const now = new Date();
  const t = B.clock(now).split(" ");
  return `<header class="top ${opts.solid ? "solid" : ""}">
    <div class="hstart">${place ? `<span class="place" role="heading" aria-level="1" style="color:${color || "var(--ink)"}">${esc(place)}</span>` : ""}</div>
    <div class="right">
      ${B.me && !B.me.kids ? `<button type="button" class="rflag" id="rflag" title="Report this page (Shift+R)" aria-label="Report this page">${I("flag")}<span>Report</span></button>` : ""}
      ${B.phoneLayout() && B.me && !B.me.kids && /^#\/(home|movies|shows|anime|music)?(\?|$)/.test(location.hash || "#/") ? `<a class="psearch" href="#/search" aria-label="Search">${I("search")}</a>` : ""}
      ${B.me && B.me.kids ? '<span class="pbadge">Kids</span>' : ""}
      <span class="clock" id="clock">${esc(t[0])}<small>${esc(t[1] || "")}</small></span>
    </div>
  </header>${B.pageTabs ? B.pageTabs(location.hash) : ""}`;
};
// Every page calls this once its top is drawn. Full check 2J (Ben 2026-12-21): when the tabs don't all fit (phones), the
// line slides so the tab you're on is in view (My List was off the side).
B.wireTop = () => {
  $$("#page > .ptabs, #page > .pfilters").forEach((line) => {
    const on = $("a.on", line);
    if (!on || line.scrollWidth <= line.clientWidth) return;
    line.scrollLeft += on.getBoundingClientRect().left - line.getBoundingClientRect().left - (line.clientWidth - on.offsetWidth) / 2;
  });
};
setInterval(() => {
  const c = $("#clock"); if (!c) return;
  const t = B.clock(new Date()).split(" ");
  c.innerHTML = `${esc(t[0])}<small>${esc(t[1] || "")}</small>`;
}, 10000);

// ---------- pop-ups ----------
B.closeAll = () => $$(".shade, .modal, .side, .menu-card, .dropdown").forEach((e) => e.remove());
B.shade = (onClose) => {
  const s = document.createElement("div");
  s.className = "shade";
  s.onclick = () => { B.closeAll(); if (onClose) onClose(); };
  document.body.appendChild(s);
  return s;
};
document.addEventListener("keydown", (e) => {
  if (e.key === "Escape" && $(".shade")) { e.stopPropagation(); B.closeAll(); }
}, true);
// Small "are you sure" pop-up. Resolves true when the person presses the main button.
B.ask = (title, text, okLabel, cancelLabel) => new Promise((done) => {
  B.closeAll();
  B.shade(() => done(false));
  const m = document.createElement("div");
  m.className = "modal";
  m.innerHTML = `<h3>${esc(title)}</h3>${text ? `<p>${esc(text)}</p>` : ""}<div class="acts"><button class="btn white" data-a="0">${esc(cancelLabel || "Stay")}</button><button class="btn" data-a="1">${esc(okLabel || "Yes")}</button></div>`;
  m.onclick = (e) => { const b = e.target.closest("[data-a]"); if (!b) return; B.closeAll(); done(b.dataset.a === "1"); };
  document.body.appendChild(m);
  $("button", m).focus();
});
// Small pop-up with a box to type in. Resolves the text, or null when cancelled.
B.askText = (title, label, value, opts) => new Promise((done) => {
  opts = opts || {};
  B.closeAll();
  B.shade(() => done(null));
  const m = document.createElement("form");
  m.className = "modal";
  m.innerHTML = `<h3>${esc(title)}</h3>${label ? `<p>${esc(label)}</p>` : ""}
    ${opts.long ? `<textarea class="field" name="v"></textarea>` : `<input class="field" name="v" type="${opts.password ? "password" : "text"}" autocomplete="off">`}
    <div class="acts"><button class="btn white" type="submit">${esc(opts.ok || "OK")}</button><button class="btn" type="button" data-c>Cancel</button></div>`;
  const f = m.elements.v;
  f.value = value || "";
  m.onsubmit = (e) => { e.preventDefault(); B.closeAll(); done(f.value); };
  m.querySelector("[data-c]").onclick = () => { B.closeAll(); done(null); };
  document.body.appendChild(m);
  f.focus(); f.select && f.select();
});
// Side panel (TV) / sheet (phone). Returns the panel element.
B.side = (html, onClose) => {
  B.closeAll();
  B.shade(onClose);
  const s = document.createElement("div");
  s.className = "side";
  s.innerHTML = `<button class="circle x" data-close title="Close">${I("x")}</button>` + html;
  s.addEventListener("click", (e) => { if (e.target.closest("[data-close]")) { B.closeAll(); if (onClose) onClose(); } });
  document.body.appendChild(s);
  const f = s.querySelector("button:not(.x), a, input");
  if (f) f.focus();
  return s;
};
// Small list that pops out beside a button. It sits above Now playing and side panels, opens upwards when
// there's no room below, and closes with a click anywhere else, Esc, or a second click on the same button.
let dropFrom = null;
// opts.side (Glowfin S1 Settings): a small list fixed on the right with the setting's name on top
B.dropdown = (anchor, options, current, onPick, opts = {}) => {
  const again = dropFrom === anchor && $(".dropdown");
  B.closeAll();
  dropFrom = null;
  if (again) return;
  const d = document.createElement("div");
  d.className = "dropdown" + (opts.side ? " sidelist" : "");
  d.innerHTML = (opts.side && opts.title ? `<div class="sl-h">${esc(opts.title)}</div>` : "")
    + options.map((o, i) => `<button data-i="${i}" class="${o.value === current ? "on" : ""}">${esc(o.label)}</button>`).join("")
    + (opts.side ? `<div class="sl-f">Saves straight away.</div>` : "");
  if (opts.side) {
    document.body.appendChild(d);
  } else {
    const r = anchor.getBoundingClientRect();
    d.style.left = Math.max(8, Math.min(r.left, window.innerWidth - 240)) + "px";
    d.style.visibility = "hidden";
    document.body.appendChild(d);
    const h = d.offsetHeight, below = window.innerHeight - r.bottom - 12;
    d.style.top = (h > below && r.top > below ? Math.max(8, r.top - h - 6) : r.bottom + 6) + "px";
    d.style.visibility = "";
  }
  dropFrom = anchor;
  const done = () => { d.remove(); dropFrom = null; document.removeEventListener("click", away, true); document.removeEventListener("keydown", esc_, true); window.removeEventListener("scroll", done); };
  const away = (e) => { if (!d.isConnected) return done(); if (!d.contains(e.target) && !anchor.contains(e.target)) done(); };
  const esc_ = (e) => { if (e.key === "Escape" && d.isConnected) { e.preventDefault(); e.stopPropagation(); done(); anchor.focus && anchor.focus(); } else if (!d.isConnected) done(); };
  setTimeout(() => document.addEventListener("click", away, true));
  document.addEventListener("keydown", esc_, true);
  // It stays put on the screen, so scrolling the page closes it (it would float away from its button)
  window.addEventListener("scroll", done, { passive: true });
  d.onclick = (e) => { const b = e.target.closest("[data-i]"); if (!b) return; done(); onPick(options[+b.dataset.i].value); };
  const on = d.querySelector(".on") || d.querySelector("button");
  if (on) on.focus();
};
// Full screen for the players (full check 3B). The whole page goes full screen, not only the video, so messages and
// pop-ups still show, and it stays full screen from one episode or channel to the next. Any other page ends it.
B.fullScreen = (video) => {
  if (document.fullscreenElement) return document.exitFullscreen().catch(() => {});
  const root = document.documentElement;
  if (root.requestFullscreen) return root.requestFullscreen().then(() => { B.fullOn = true; }).catch(() => {});
  if (video && video.webkitEnterFullscreen) try { video.webkitEnterFullscreen(); } catch (e) {} // iPhone: only the video can
};
window.addEventListener("hashchange", () => {
  if (!B.fullOn || /^#\/(play|watch)\//.test(location.hash)) return;
  B.fullOn = false;
  if (document.fullscreenElement) document.exitFullscreen().catch(() => {});
});
// Media keys (keyboard, headphones, a phone's lock screen) for a video; null gives them back to the music player
B.videoKeys = (v, about) => {
  if (!("mediaSession" in navigator)) return;
  const ms = navigator.mediaSession, set = (name, fn) => { try { ms.setActionHandler(name, fn); } catch (e) {} };
  if (!v) { ms.metadata = null; if (B.music && B.music.mediaKeys) B.music.mediaKeys(); return; }
  ms.metadata = new MediaMetadata({ title: about.title || "", artist: about.artist || "", artwork: about.art ? [{ src: about.art }] : [] });
  set("play", () => v.play().catch(() => {}));
  set("pause", () => v.pause());
  set("nexttrack", about.next || null);
  set("previoustrack", about.prev || null);
};
// Notes never sit on a button (Ben 2026-12-28: the Dislike note covered the music bar). Before a note shows, it looks at
// what can be pressed where it would sit and takes the nearest free spot: upward from the bottom, or downward from the
// top. The bars that stay put (music, player, phone tabs) are never covered; if a page is all buttons, it covers the fewest.
const PRESSABLE = "button, input, select, textarea, summary, [role=button], [role=slider], a.btn, a.circle, a.chip, .player .bar, .mbar-wave, .np-line";
const DOCKED = ".mbar, .bbar, .tp .tp-bar, .osk, .player .controls, #banner, .player .topline, #lost, .kept-pill, .modal, .side";
const NOTES = "#toast, .corner, #lost, .kept-pill, .lt-remind";
const seen = (n) => !n.checkVisibility || n.checkVisibility({ opacityProperty: true, visibilityProperty: true });
const buttonsBeside = (el, box, dockedOnly) => {
  const found = [], add = (r, weight) => { if (r.width && r.height && r.right > box.left && r.left < box.right && r.bottom > 0 && r.top < innerHeight) found.push({ top: r.top, bottom: r.bottom, weight }); };
  const mine = (n) => n === el || el.contains(n) || (n.closest(NOTES) && !n.closest("#lost, .kept-pill, .lt-remind"));
  $$(DOCKED).forEach((n) => { if (!mine(n) && seen(n)) add(n.getBoundingClientRect(), 100); });
  if (dockedOnly) return found;
  // A button under a pop-up or a full page can't be pressed anyway, so only what is really on top counts
  document.documentElement.classList.add("placing");
  $$(PRESSABLE).forEach((n) => {
    const r = n.getBoundingClientRect();
    if (r.height > 120 || r.bottom <= 0 || r.top >= innerHeight || r.right <= box.left || r.left >= box.right || mine(n) || !seen(n)) return; // taller = a cover, not a button
    const top = document.elementFromPoint(Math.min(innerWidth - 1, Math.max(0, (r.left + r.right) / 2)), Math.min(innerHeight - 1, Math.max(0, (r.top + r.bottom) / 2)));
    if (top && (n.contains(top) || top.contains(n))) add(r, 1);
  });
  document.documentElement.classList.remove("placing");
  return found;
};
B.placeNote = (el, from, dockedOnly) => {
  const GAP = 10, up = from !== "top";
  const now = el.getBoundingClientRect();
  if (!now.height) return;
  const list = buttonsBeside(el, now, dockedOnly);
  const covers = (y) => list.reduce((sum, o) => sum + (y < o.bottom + GAP - 1 && y + now.height > o.top - GAP + 1 ? o.weight : 0), 0);
  // Already up and in nobody's way: stay, so it doesn't hop about
  if (dockedOnly && el.dataset.placed && !covers(now.top)) return;
  el.style.top = el.style.bottom = "";
  const home = el.getBoundingClientRect().top;
  const spots = [home].concat(list.map((o) => (up ? o.top - GAP - now.height : o.bottom + GAP)))
    .filter((y) => (up ? y <= home && y >= innerHeight * .2 : y >= home && y + now.height <= innerHeight * .8));
  if (!spots.length) spots.push(home);
  const best = spots.sort((a, b) => covers(a) - covers(b) || Math.abs(a - home) - Math.abs(b - home))[0];
  el.dataset.placed = "1";
  if (Math.abs(best - home) < 1) { el.style.top = el.style.bottom = ""; return; }
  if (up) { el.style.top = "auto"; el.style.bottom = `${innerHeight - best - now.height}px`; } else { el.style.top = `${best}px`; }
};
// Keeps a note off the buttons for as long as it shows: a bar that comes up under it moves it, scrolling doesn't.
// always: it stays up while you browse (Can't reach Tower, Back to the video), so only the bars count.
B.keepClear = (el, from, always) => {
  clearInterval(el._clear);
  delete el.dataset.placed;
  let at = location.hash;
  B.placeNote(el, from, !!always);
  el._clear = setInterval(() => {
    if (!el.isConnected || el.classList.contains("hidden")) return clearInterval(el._clear);
    const moved = at !== location.hash; at = location.hash;
    B.placeNote(el, from, always || !moved);
  }, 300);
};
// Notices (Redesign 2, approved three levels): quick "done" words are one quiet pill at the bottom for 3 seconds.
// more: { sub: a second, quieter line, act: { label, key, run } } puts a button inside the note itself.
let toastTimer;
B.toast = (text, ms, more) => {
  let t = $("#toast");
  if (!t) { t = document.createElement("div"); t.id = "toast"; t.setAttribute("role", "status"); document.body.appendChild(t); }
  const { sub, act } = more || {};
  t.classList.toggle("rich", !!(sub || act));
  if (sub || act) {
    t.innerHTML = `<span class="tw"><b>${esc(text)}</b>${sub ? `<small>${esc(sub)}</small>` : ""}</span>${act ? `<button type="button">${esc(act.label)}${act.key ? `<kbd>${esc(act.key)}</kbd>` : ""}</button>` : ""}`;
    if (act) $("button", t).onclick = () => { t.classList.add("hidden"); act.run(); };
  } else t.textContent = text;
  t.classList.remove("hidden");
  B.keepClear(t, "bottom");
  clearTimeout(toastTimer); toastTimer = setTimeout(() => t.classList.add("hidden"), ms || 3000);
};
// Copy words for the person (Ben 2026-12-17: "Copy the fix list" did nothing). Tower is opened over plain http
// on the home network, where browsers hide navigator.clipboard, so pressing Copy threw an error and nothing
// happened. Try the clipboard, then the old select-and-copy way, and if both fail show the words in a pop-up,
// already selected, to copy by hand. Resolves true when it was copied.
B.copy = async (text, doneWords) => {
  text = String(text || "");
  let ok = false;
  try { if (navigator.clipboard && window.isSecureContext) { await navigator.clipboard.writeText(text); ok = true; } } catch (e) { ok = false; }
  if (!ok) {
    const box = document.createElement("textarea");
    box.value = text; box.setAttribute("readonly", "");
    box.style.cssText = "position:fixed;top:0;left:0;width:1px;height:1px;opacity:0;pointer-events:none";
    const had = document.activeElement;
    document.body.appendChild(box); box.focus(); box.select();
    try { ok = document.execCommand("copy"); } catch (e) { ok = false; }
    box.remove();
    if (had && had.focus) had.focus();
  }
  if (ok) { B.toast(doneWords || "Copied. Paste it to Claude."); return true; }
  B.closeAll();
  B.shade();
  const m = document.createElement("div");
  m.className = "modal";
  m.innerHTML = `<h3>Copy it by hand</h3><p>This browser didn't let Glowfin copy. The words are selected below: press Ctrl+C (or hold and pick Copy on a phone).</p><textarea class="field" readonly style="min-height:180px;width:100%"></textarea><div class="acts"><button class="btn white" data-ok>Done</button></div>`;
  const ta = m.querySelector("textarea"); ta.value = text;
  m.querySelector("[data-ok]").onclick = () => B.closeAll();
  document.body.appendChild(m);
  ta.focus(); ta.select();
  return false;
};
// Tap on the shoulder: a small card under the top bar on the right for 7 seconds, with a thin timer line.
// It never takes the keyboard's focus; clicking it opens it. One at a time, oldest first.
const cornerQueue = [];
let cornerOn = null;
B.corner = (card) => {
  if (!card || (cornerOn && cornerOn.id === card.id) || cornerQueue.some((c) => c.id === card.id)) return;
  cornerQueue.push(card);
  if (!cornerOn) nextCorner();
};
const nextCorner = () => {
  const card = cornerQueue.shift();
  cornerOn = card || null;
  if (!card) return;
  const el = document.createElement("div");
  el.className = "corner";
  el.innerHTML = `${card.img ? `<span class="cimg" style="background-image:url('${esc(card.img)}')"></span>` : ""}<div class="cw"><b>${esc(card.title)}</b><span>${esc(card.line || "")}${card.href ? " · Click to open" : ""}</span></div><i class="ctime"></i>`;
  if (card.href) el.onclick = () => { done(); B.go(card.href); };
  else if (card.run) el.onclick = () => { done(); card.run(); }; // a card that does something when clicked (F2's Ask for it)
  else el.style.pointerEvents = "none"; // only telling you: clicks go to the page under it
  document.body.appendChild(el);
  B.keepClear(el, "top");
  let gone = false;
  const done = () => { if (gone) return; gone = true; el.remove(); nextCorner(); };
  setTimeout(done, 7000);
};
// Needs you: a centre card on the web that waits for Got it (messages from Ben)
B.needsYou = (label, title, text) => new Promise((resolve) => {
  B.closeAll();
  B.shade(() => resolve());
  const m = document.createElement("div");
  m.className = "modal needs";
  m.innerHTML = `<div class="nlabel">${esc(label)}</div><h3>${esc(title)}</h3>${text ? `<p>${esc(text)}</p>` : ""}<div class="acts"><button class="btn white" data-ok>Got it</button></div>`;
  m.onclick = (e) => { if (e.target.closest("[data-ok]")) { B.closeAll(); resolve(); } };
  document.body.appendChild(m);
  $("button", m).focus();
});
B.busy = async (btn, fn) => {
  if (btn) btn.disabled = true;
  try { const msg = await fn(); if (msg) B.toast(msg); } catch (err) { B.toast(B.say(err)); }
  if (btn) btn.disabled = false;
};
// Loading (feel check 3, Ben 2026-11-21): B.spinner() is the small circle for pop-ups and little boxes.
// B.spinner("rows" | "wall" | "title" | "list" | "guide") gives grey blocks in the shape of the page that is
// coming, so nothing jumps when the pictures arrive. They stay hidden for the first quarter second.
const SK = {
  rows: () => [0, 1, 2].map(() => `<div class="sk-row"><i class="sk-h"></i><div class="sk-line">${"<i class=\"sk-p\"></i>".repeat(12)}</div></div>`).join(""),
  wall: () => `<div class="sk-wall">${"<i class=\"sk-p\"></i>".repeat(24)}</div>`,
  title: () => `<div class="sk-title"><i class="sk-b" style="width:min(60%,420px);height:44px"></i><i class="sk-b" style="width:min(40%,280px);height:18px"></i><div class="sk-btns"><i class="sk-b" style="width:150px;height:46px"></i><i class="sk-b" style="width:46px;height:46px"></i><i class="sk-b" style="width:46px;height:46px"></i></div><i class="sk-b" style="width:min(100%,620px);height:14px"></i><i class="sk-b" style="width:min(92%,570px);height:14px"></i><i class="sk-b" style="width:min(60%,370px);height:14px"></i></div>`,
  list: () => `<div class="sk-list">${[60, 45, 60, 45, 60, 45, 60, 45].map((w) => `<div class="sk-item"><i class="sk-b sk-sq"></i><div><i class="sk-b" style="width:${w}%;height:16px"></i><i class="sk-b" style="width:30%;height:12px"></i></div></div>`).join("")}</div>`,
  guide: () => `<div class="sk-guide">${[50, 30, 65, 50, 30, 65, 50, 30].map((w) => `<div class="sk-ch"><i class="sk-b sk-name"></i><i class="sk-b" style="flex:${w}"></i><i class="sk-b" style="flex:${100 - w}"></i></div>`).join("")}</div>`,
};
B.spinner = (shape) => (SK[shape] ? `<div class="sk sk-${shape}-box" aria-busy="true" aria-label="Loading">${SK[shape]()}</div>` : `<div class="spin"></div>`);
// One look for every page with nothing to show (Ben 2026-11-20): the page's icon in a soft tile, a plain heading,
// a line saying why, and buttons for what to do next. `buttons` is ready-made html (or "").
// Empty and problem pages (polish round 4 L2, Ben 2026-12-15): every page that has nothing to show, or can't reach
// something, uses this one shape (Live TV's): a small picture, a short title, one plain line and a button. Never a
// yellow box or a lone grey line. [tech] is the technical line (plugin names, where to fix it): only the main
// profile sees it, the family get the plain words alone.
B.emptyPage = (icon, title, line, buttons, tech) => `<div class="empty-page">${B.sectionArt ? B.sectionArt(icon) : `<span class="tile">${I(icon)}</span>`}<div><h2>${esc(title)}</h2><p>${esc(line)}</p>${tech && B.me && B.me.admin && !B.me.kids ? `<p class="tech">${esc(tech)}</p>` : ""}${buttons ? `<div class="acts">${buttons}</div>` : ""}</div></div>`;
// A page (or a part of one) that couldn't load: the same shape, plain words, and the real reason only for the main profile
B.loadFail = (e, title) => B.emptyPage("info", title || "That didn't load", "Try again in a minute. If it stays like this, tell Ben.",
  '<button class="btn white" onclick="B.cache = {}; B.render()">Try again</button><a class="btn" href="#/home">Go to Home</a>', B.say(e));

// ---------- cards and rows ----------
B.FIELDS = "Overview,Genres,ProductionYear,OfficialRating,CommunityRating,CriticRating,RunTimeTicks,DateCreated,PremiereDate,ChildCount,RecursiveItemCount,ProviderIds,Path,ParentId,Status,EndDate,AirDays,Taglines,PrimaryImageAspectRatio";
// Speed batch 1 (Ben 2026-12-06, W3): Home's rows only ask for what a poster and the top's description show. Left out:
// every episode counted (RecursiveItemCount, slow for Jellyfin), the file's path, taglines, air days and end dates.
B.ROW_FIELDS = "Overview,Genres,ProductionYear,OfficialRating,CommunityRating,CriticRating,RunTimeTicks,DateCreated,PremiereDate,ChildCount,ProviderIds,Status,PrimaryImageAspectRatio";
B.items = {}; // id -> item, for the focus line and clicks
// Some lists are asked for with only names (what you watched lately, what you loved). A title already here keeps its story
// and facts then, or the top of the page would have nothing to say about it.
B.keep = (list) => {
  (list || []).forEach((it) => {
    const had = B.items[it.Id];
    B.items[it.Id] = had && had.Overview && !it.Overview ? Object.assign({}, had, it) : it;
  });
  return list || [];
};
// Arrived today or in the six days before it, counted in whole days as the app does (WatchingOrder.kt)
B.isNew = (it) => !!it.DateCreated && new Date(it.DateCreated) >= new Date().setHours(0, 0, 0, 0) - 6 * 86400000;
B.hrefOf = (it) => {
  if (it.Type === "Episode") return `#/show/${it.SeriesId}?ep=${it.Id}`;
  if (it.Type === "Series") return `#/show/${it.Id}`;
  if (it.Type === "Season") return `#/show/${it.SeriesId}?season=${it.Id}`;
  if (it.Type === "BoxSet") return `#/collection/${it.Id}`;
  if (it.Type === "Person") return `#/person/${it.Id}`;
  if (it.Type === "TvChannel") return `#/watch/${it.Id}`;
  return `#/movie/${it.Id}`;
};
// Redesign 2 (rows, posters and covers): the door colour for the short line on a card with no picture
B.doorOf = (it) => {
  const t = (it && it.Type) || "";
  if (t === "Movie" || t === "BoxSet") return "var(--movies)";
  if (t === "TvChannel" || t === "Program") return "var(--live)";
  if (/^(MusicAlbum|MusicArtist|Audio|Playlist)$/.test(t)) return "var(--music)";
  if (t === "Book" || t === "AudioBook") return "var(--books)";
  return "var(--shows)";
};
// Pictures fade in when they arrive (dark card first). Covers already in the browser's memory show at once.
(() => {
  const done = (img) => img.classList.add("in");
  const isArt = (t) => t && t.tagName === "IMG" && t.classList.contains("art");
  document.addEventListener("load", (e) => { if (isArt(e.target)) done(e.target); }, true);
  document.addEventListener("error", (e) => {
    if (!isArt(e.target)) return;
    const im = e.target.parentElement;
    e.target.remove();
    // No picture after all: show the dark card with the name
    if (im && !im.querySelector(".noart")) {
      const card = im.closest(".poster, .mcard, .wide, .chcard");
      const nm = card && card.querySelector(".nm");
      const name = card ? card.getAttribute("title") || (nm ? nm.textContent : "") : "";
      if (name) {
        const d = document.createElement("div");
        d.className = "noart";
        const nt = document.createElement("span");
        nt.className = "nt";
        nt.textContent = name;
        nt.style.setProperty("--n", B.longest(name));
        d.appendChild(nt);
        const it = card.dataset.id && B.items[card.dataset.id];
        if (it && it.Type) d.style.setProperty("--door", B.doorOf(it));
        im.appendChild(d);
      }
    }
  }, true);
  // Pictures that finished before they were on the page
  new MutationObserver((list) => {
    for (const m of list) for (const n of m.addedNodes) {
      if (n.nodeType !== 1) continue;
      const imgs = n.tagName === "IMG" ? [n] : n.querySelectorAll ? n.querySelectorAll("img.art") : [];
      for (const i of imgs) if (isArt(i) && i.complete && i.naturalWidth) done(i);
    }
  }).observe(document.documentElement, { childList: true, subtree: true });
})();
// Redesign 2 (rc-q-hold): the same hold menu on every kind of card. Right-click (or hold a finger on a phone)
// any card: open, play, watched, My List, and for Ben's profile Pick a picture.
B.cardMenu = (it, href, card) => {
  if (!it || !B.tpMore) return;
  const ud = it.UserData || {};
  const video = it.Type === "Movie" || it.Type === "Episode" || it.Type === "Video";
  const watchable = video || it.Type === "Series" || it.Type === "Season";
  const word = /^(MusicAlbum|Book|AudioBook|Playlist)$/.test(it.Type) ? "cover" : /^(Movie|Series|Season|BoxSet)$/.test(it.Type) ? "poster" : "picture";
  const panel = B.tpMore(it.Name || "", [
    href ? { label: "Open", icon: "right", href } : null,
    video ? { label: ud.PlaybackPositionTicks > 0 && !ud.Played ? "Resume" : "Play", icon: "play", onClick: () => B.go(`#/play/${it.Id}${ud.PlaybackPositionTicks > 0 && !ud.Played ? "?resume=1" : ""}`) } : null,
    // Glowfin (Idea Box 26): out of Keep watching without marking it watched
    video && B.forgetSpot && ud.PlaybackPositionTicks > 0 && !ud.Played ? { label: "Remove from Keep watching", icon: "x", onClick: () => B.busy(null, async () => { await B.forgetSpot(it); B.render(); return "Removed from Keep watching."; }) } : null,
    watchable && B.markWatched ? { label: ud.Played ? "Mark as not watched" : "Mark as watched", icon: "check", onClick: () => B.busy(null, async () => { await B.markWatched(it, !ud.Played); B.render(); return ud.Played ? "Marked as not watched." : "Marked as watched."; }) } : null,
    B.toggleList && it.Type !== "TvChannel" ? { label: ud.IsFavorite ? "Take off My List" : "Add to My List", icon: ud.IsFavorite ? "check" : "plus", onClick: () => B.toggleList(it) } : null,
    B.offline ? B.offline.menu(it) : null,
    B.me && B.me.admin && B.fixItem && it.Type !== "Playlist" ? { label: "Pick a " + word, icon: "swap", youOnly: true, onClick: () => B.fixItem(Object.assign(it, { fixTab: "Primary" })) } : null,
    // Glowfin Finish (B4): the wide card's picture is the show's wallpaper; the main profile can pick another one
    B.me && B.me.admin && B.fixItem && card && card.classList.contains("kw") ? { label: "Change the wide picture", icon: "swap", youOnly: true, onClick: () => B.fixItem({ Id: it.SeriesId || it.Id, fixTab: "Backdrop" }) } : null,
    B.me && B.me.admin && !B.me.kids && B.kidsChoice && watchable ? { label: "Kids profile", icon: "star", youOnly: true, onClick: () => B.kidsChoice(it) } : null,
  ]);
  // Calm D6 (Ben 2026-12-02): with a mouse, the menu is a plain black list right beside the poster
  if (panel && card && B.isCalm && B.isCalm() && matchMedia("(hover: hover) and (pointer: fine)").matches) {
    const r = card.getBoundingClientRect();
    panel.classList.add("calm-hold");
    const w = panel.offsetWidth, h = panel.offsetHeight, edge = 16;
    const x = r.right + 16 + w <= innerWidth - edge ? r.right + 16 : Math.max(edge, r.left - 16 - w);
    const y = Math.max(edge, Math.min(r.top, innerHeight - edge - h));
    panel.style.left = `${Math.round(x)}px`;
    panel.style.top = `${Math.round(y)}px`;
  }
};
(() => {
  const CARDS = "a.poster[data-id], a.wide[data-id], a.mcard[data-id], a.chcard[data-id], a.lvc[data-id], .lv-row [data-id]";
  let timer = null, held = null;
  const open = (card) => {
    const it = B.items && B.items[card.dataset.id];
    if (!it || !it.Type) return false;
    if (it.Type === "TvChannel" && B.channelMenu) { B.channelMenu(it, card.dataset.p); return true; }
    B.cardMenu(it, card.getAttribute("href"), card);
    return true;
  };
  document.addEventListener("contextmenu", (e) => {
    if (e.defaultPrevented) return;
    const card = e.target.closest && e.target.closest(CARDS);
    if (!card) return;
    clearTimeout(timer);
    if (held === card) { e.preventDefault(); return; }
    if (open(card)) { e.preventDefault(); if ("ontouchstart" in window) { held = card; setTimeout(() => { held = null; }, 1500); } }
  });
  // Phones that don't send a right-click for a long press (iPhone): hold for half a second
  document.addEventListener("touchstart", (e) => {
    const card = e.target.closest && e.target.closest(CARDS);
    clearTimeout(timer);
    if (!card) return;
    timer = setTimeout(() => { held = card; open(card); setTimeout(() => { held = null; }, 1500); }, 550);
  }, { passive: true });
  const cancel = () => clearTimeout(timer);
  document.addEventListener("touchmove", cancel, { passive: true });
  document.addEventListener("touchend", cancel, { passive: true });
  // The press that opened the menu doesn't also open the card
  document.addEventListener("click", (e) => {
    if (held && e.target.closest && e.target.closest(CARDS) === held) { e.preventDefault(); e.stopPropagation(); }
    held = null;
  }, true);
})();
// How far through a title you are, 0 when it isn't started. Something already watched counts again once you're part
// way through it once more (the app's BaseItem.progress).
B.partSeen = (ud) => (ud && ud.PlayedPercentage > 1 && ud.PlayedPercentage < 99 && (!ud.Played || ud.PlaybackPositionTicks > 0) ? ud.PlayedPercentage : 0);
B.posterCard = (it, opts) => {
  opts = opts || {};
  B.items[it.Id] = it;
  const ud = it.UserData || {};
  const src = B.poster(it, B.posterH());
  const blur = src ? B.blurOf(it) : "";
  const pct = opts.progress ? B.partSeen(ud) : 0;
  const year = it.ProductionYear ? String(it.ProductionYear) : "";
  return `<a class="poster" href="${opts.href || B.hrefOf(it)}" data-id="${esc(it.Id)}"${opts.say ? ` data-say="${esc(opts.say)}"` : ""} title="${esc(it.Name)}">
    <div class="im"${blur ? ` style="background:url('${blur}') center/cover"` : ""}>${src ? `<img class="art" src="${src}" alt="" loading="lazy" decoding="async">` : `<div class="noart" style="--door:${B.doorOf(it)}">${B.nt(it.SeriesName || it.Name)}</div>`}
      ${pct ? `<div class="prog"><i style="width:${pct}%"></i></div>` : ""}
      ${ud.Played && !opts.noTick ? `<span class="tick">${I("check")}</span>` : ""}
      ${opts.chip ? `<span class="relchip${opts.chip === "Today" ? " today" : ""}">${esc(opts.chip)}</span>` : ""}
      ${opts.chip ? "" : B.sdTagHtml(B.sdTag(it))}
    </div>
    <div class="cap"><span class="nm">${esc(it.Type === "Episode" ? it.SeriesName : it.Name)}</span><small>${esc(opts.sub || year)}</small></div>
  </a>`;
};
// Keep watching, New episodes for you and Up next (Ben 2026-12-28): the cover on the left and the words beside it, the
// same as on the TV and as Keep reading in Books. They were wide pictures, and the top of the page then showed the same
// picture a second time. Phones get a Play button on each card. Kids keeps tall covers. opts.ep is the episode when [it]
// is its show; opts.note is said instead ("S1 · E7 · Today", "After Night Ferry").
B.keepLines = (it, ep, note) => {
  const x = ep || it, ud = x.UserData || {}, pct = note ? 0 : B.partSeen(ud);
  const where = ep && ep.ParentIndexNumber != null && ep.IndexNumber != null ? `S${ep.ParentIndexNumber} \u00B7 E${ep.IndexNumber}` : "";
  const length = x.RunTimeTicks && x.Type !== "Series" ? B.len(B.minutes(x.RunTimeTicks)) : "";
  const both = (...words) => words.filter(Boolean).join(" \u00B7 ");
  if (note) return note.startsWith(where + " \u00B7 ") && where ? [where, both(note.slice(where.length + 3), length)] : [note, "Start something new"];
  if (pct && x.RunTimeTicks) return [where || "Movie", `${B.len(B.minutes(Math.max(0, x.RunTimeTicks - (ud.PlaybackPositionTicks || 0))))} left`];
  // Better rows (Ben 2026-12-26): a brand new episode says so here, where it has no row of its own (Anime)
  return ep ? [where, both(B.isNewEp(Object.assign({ Type: "Episode" }, ep)) ? "New episode" : "Next episode", length)] : [length];
};
B.keepCard = (it, opts) => {
  opts = opts || {};
  if (B.me && B.me.kids) return B.posterCard(it, Object.assign({ progress: true }, opts));
  B.items[it.Id] = it;
  const ep = opts.ep || (it.Type === "Episode" ? it : null), x = ep || it;
  const cover = B.poster(it, B.posterH()), pct = opts.note ? 0 : B.partSeen(x.UserData || {});
  const name = (ep && ep.SeriesName) || it.SeriesName || it.Name || "";
  const lines = B.keepLines(it, ep, opts.note).filter(Boolean);
  // (a whole show has no one thing to start: a tap shows its episodes)
  const play = x.Type === "Series" ? "" : `<span class="kwplay" role="button" data-start="#/play/${esc(x.Id)}?resume=1" aria-label="Play ${esc(name)}">${I("play")}</span>`;
  return `<a class="poster kw" href="${opts.href || B.hrefOf(it)}" data-id="${esc(it.Id)}" title="${esc(name)}">
    <div class="im">${cover ? `<img class="art" src="${cover}" alt="" loading="lazy" decoding="async">` : `<div class="noart" style="--door:${B.doorOf(it)}">${B.nt(name)}</div>`}</div>
    <div class="kwtx"><b class="nm">${esc(name)}</b>${lines.map((l) => `<small>${esc(l)}</small>`).join("")}${pct ? `<i class="kwbar"><i style="width:${pct}%"></i></i>` : ""}</div>${play}
  </a>`;
};
// Before anything else on the page hears the click (a card's own click opens the title)
document.addEventListener("click", (e) => {
  const b = e.target.closest && e.target.closest("[data-start]");
  if (!b) return;
  e.preventDefault(); e.stopPropagation();
  B.go(b.dataset.start);
}, true);
// Ben 2026-11-24 "Just released": this year's movies and shows, newest first. A show counts only when brand new:
// the day season 1 episode 1 aired. keep(item) picks which ones belong on this page. Gives poster cards with a date chip.
B.releasedChip = (day) => {
  const d = new Date(day), now = new Date();
  const ymd = (x) => `${x.getFullYear()}-${x.getMonth()}-${x.getDate()}`;
  const y = new Date(now); y.setDate(now.getDate() - 1);
  if (ymd(d) === ymd(now)) return "Today";
  if (ymd(d) === ymd(y)) return "Yesterday";
  return d.toLocaleDateString("en-US", { month: "short", day: "numeric" });
};
B.justReleased = async (o) => {
  const u = B.uid(), F = B.FIELDS, now = new Date();
  const pad = (n) => String(n).padStart(2, "0");
  const from = `${now.getFullYear()}-01-01T00:00:00`;
  const until = `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}T23:59:59`;
  const keep = o.keep || (() => true);
  const range = `&Recursive=true&MinPremiereDate=${from}&MaxPremiereDate=${until}&SortBy=PremiereDate&SortOrder=Descending`;
  const get = (path) => B.get(path).then((r) => r.Items || []).catch(() => []);
  // Shown in local time: the date part of PremiereDate is the release day
  const dayOf = (iso) => { const t = String(iso || "").slice(0, 10).split("-"); return t.length === 3 ? new Date(+t[0], +t[1] - 1, +t[2]) : null; };
  const [movies, eps] = await Promise.all([
    o.movies ? get(`/Items?userId=${u}&IncludeItemTypes=Movie${range}&Limit=${o.all ? 500 : 40}&Fields=${F}`) : [],
    // Only brand new shows count: Jellyfin dates season 1 by its episode 1
    // Speed check 2026-11-24: only each season's show and date are needed, so Jellyfin isn't asked to work out
    // watched counts and pictures for 300 seasons (seconds on every Home, Shows and Anime visit). Kept 10 minutes.
    o.shows ? B.cached(`new-seasons:${u}`, 600000, () => B.get(`/Items?userId=${u}&IncludeItemTypes=Season${range}&Limit=300&Fields=SeriesId&EnableUserData=false&EnableImages=false&EnableTotalRecordCount=false`).then((r) => {
      // An empty answer (Tower busy) isn't kept
      if (!(r.Items || []).length) throw new Error("none");
      return r.Items;
    })).then((l) => l.filter((s) => s.IndexNumber === 1 && s.LocationType !== "Virtual")).catch(() => []) : [],
  ]);
  const seen = new Set(), newest = [];
  eps.forEach((e) => { if (e.SeriesId && !seen.has(e.SeriesId)) { seen.add(e.SeriesId); newest.push({ id: e.SeriesId, day: dayOf(e.PremiereDate) }); } });
  const ids = newest.slice(0, 60).map((x) => x.id);
  const series = ids.length ? await get(`/Items?userId=${u}&Ids=${ids.join(",")}&Fields=${F}`) : [];
  const byId = {}; series.forEach((x) => { byId[x.Id] = x; });
  const all = movies.map((m) => ({ it: m, day: dayOf(m.PremiereDate) }))
    .concat(newest.map((x) => ({ it: byId[x.id], day: x.day })))
    .filter((x) => x.it && x.day && keep(x.it));
  all.sort((a, b) => b.day - a.day);
  // (more than a row shows, so the row knows whether there is a See all; o.all = every one of them)
  return B.keep(all.map((x) => x.it)).slice(0, o.all ? 500 : 30).map((it) => { const { day } = all.find((x) => x.it === it); return B.posterCard(it, { chip: B.releasedChip(day), say: B.topLine.released(day) }); });
};
// Ben 2026-12-02: the holiday row (same as the TV and phone, see HolidayRows.kt). Only a row of titles that really fit
// the holiday: hand-picked names, TMDB tags, and holiday words in names.
// Only movies (Ben 2026-12-26), never a show or a show's holiday episode.
// Christmas all of December; the others around their day. No holiday near = no row.
const HOL = {
  christmas: { row: "Christmas movies",
    tags: ["christmas", "christmas eve", "santa claus", "christmas party", "christmas tree", "christmas carol"],
    words: ["Christmas", "Xmas", "Santa", "Grinch", "Scrooge", "Noelle", "Reindeer", "Christmastime"],
    titles: ["Elf", "Home Alone", "Home Alone 2: Lost in New York", "Die Hard", "The Polar Express", "Love Actually", "Klaus", "Arthur Christmas", "Jingle All the Way", "Gremlins", "It's a Wonderful Life", "Miracle on 34th Street", "The Holiday", "Scrooged", "Rise of the Guardians", "Frosty the Snowman", "Krampus", "Violent Night", "White Christmas", "Holiday Inn", "Fred Claus", "Deck the Halls", "Jack Frost", "The Nightmare Before Christmas", "Trading Places", "Spirited", "Single All the Way", "Happiest Season", "The Family Stone", "Better Watch Out", "Batman Returns", "Red One", "Carol", "The Night Before", "Bad Santa", "The Santa Clause", "Joyeux Noel", "Tokyo Godfathers", "Get Santa", "Prancer", "Babes in Toyland", "Mixed Nuts", "Surviving Christmas"] },
  newyear: { row: "New Year's Eve", tags: ["new year's eve", "new year's party", "new year", "new year's day"],
    words: ["New Year", "New Year's", "New Years"],
    titles: ["When Harry Met Sally...", "New Year's Eve", "Holiday Inn", "The Apartment", "Trading Places", "Strange Days", "200 Cigarettes", "The Poseidon Adventure", "Four Rooms", "Sunset Boulevard", "The Hudsucker Proxy", "About Time", "Bridget Jones's Diary", "Peter's Friends"] },
  valentines: { row: "Valentine's Day", tags: ["valentine's day", "valentine"], words: ["Valentine", "Valentine's"], genres: ["Romance"],
    titles: ["Valentine's Day", "When Harry Met Sally...", "The Notebook", "Pride & Prejudice", "Notting Hill", "Sleepless in Seattle", "You've Got Mail", "Crazy, Stupid, Love.", "10 Things I Hate About You", "La La Land", "Before Sunrise", "The Princess Bride", "Titanic", "Eternal Sunshine of the Spotless Mind", "Love Actually"] },
  stpatricks: { row: "St. Patrick's Day", tags: ["st. patrick's day", "saint patrick's day", "leprechaun", "ireland", "irish"],
    words: ["Leprechaun", "Irish", "Ireland", "St. Patrick's", "Patrick's Day"],
    titles: ["The Secret of Kells", "Song of the Sea", "Wolfwalkers", "Darby O'Gill and the Little People", "The Quiet Man", "The Commitments", "Sing Street", "The Banshees of Inisherin", "Waking Ned Devine", "Waking Ned", "P.S. I Love You", "Leap Year", "Brooklyn", "Once", "Belfast", "The Boondock Saints", "Finian's Rainbow", "The Wind That Shakes the Barley", "Michael Collins", "In Bruges"] },
  easter: { row: "Easter", tags: ["easter", "easter bunny", "easter egg hunt"], words: ["Easter"],
    titles: ["Hop", "Peter Rabbit", "Peter Rabbit 2: The Runaway", "Rise of the Guardians", "Here Comes Peter Cottontail", "It's the Easter Beagle, Charlie Brown", "Easter Parade", "The Velveteen Rabbit", "Zootopia", "The Tale of Peter Rabbit", "Charlotte's Web", "Babe"] },
  july4: { row: "Fourth of July", tags: ["independence day", "fourth of july", "4th of july", "american revolution", "founding fathers"],
    words: ["Independence Day", "Fourth of July", "4th of July"],
    titles: ["Independence Day", "Independence Day: Resurgence", "Jaws", "Captain America: The First Avenger", "National Treasure", "National Treasure: Book of Secrets", "Hamilton", "Born on the Fourth of July", "The Patriot", "Top Gun", "Top Gun: Maverick", "The Sandlot", "Yankee Doodle Dandy", "1776", "Air Force One", "Mr. Smith Goes to Washington", "Apollo 13", "Lincoln", "Glory"] },
  halloween: { row: "Halloween", tags: ["halloween", "trick or treating", "haunted house", "jack o'lantern"], words: ["Halloween", "Halloweentown"],
    genres: ["Horror"],
    titles: ["Hocus Pocus", "Hocus Pocus 2", "It's the Great Pumpkin, Charlie Brown", "Halloweentown", "Trick 'r Treat", "The Nightmare Before Christmas", "Casper", "Beetlejuice", "Beetlejuice Beetlejuice", "Ghostbusters", "The Addams Family", "Addams Family Values", "Hotel Transylvania", "Coraline", "ParaNorman", "Monster House", "Goosebumps", "Practical Magic", "Corpse Bride", "Frankenweenie", "Coco", "The Witches"] },
  thanksgiving: { row: "Thanksgiving", tags: ["thanksgiving"], words: ["Thanksgiving", "Friendsgiving"],
    titles: ["Planes, Trains and Automobiles", "A Charlie Brown Thanksgiving", "Free Birds", "Home for the Holidays", "Pieces of April", "Dutch", "Addams Family Values", "The Ice Storm", "Hannah and Her Sisters", "Scent of a Woman", "Friendsgiving", "Thanksgiving"] },
};
const holPlain = (t, keepThe) => {
  const p = String(t || "").normalize("NFD").replace(/\p{M}+/gu, "").toLowerCase().replace(/&/g, " and ").replace(/['’]/g, "").replace(/[^a-z0-9]+/g, " ").trim();
  return keepThe ? p : p.replace(/^(the|a|an) /, "");
};
const holWord = (name, words) => { const n = ` ${holPlain(name, true)} `; return words.some((w) => n.includes(` ${holPlain(w, true)} `)); };
const holEaster = (y) => {
  const a = y % 19, b = Math.floor(y / 100), c = y % 100, d = Math.floor(b / 4), e = b % 4, f = Math.floor((b + 8) / 25), g = Math.floor((b - f + 1) / 3);
  const h = (19 * a + b - d - g + 15) % 30, i = Math.floor(c / 4), k = c % 4, l = (32 + 2 * e + 2 * i - h - k) % 7, m = Math.floor((a + 11 * h + 22 * l) / 451);
  const n = h + l - 7 * m + 114;
  return new Date(y, Math.floor(n / 31) - 1, (n % 31) + 1);
};
B.holidayNow = (date) => {
  const t = date || new Date(), m = t.getMonth() + 1, d = t.getDate();
  const day = new Date(t.getFullYear(), t.getMonth(), d);
  const ea = holEaster(t.getFullYear());
  const nov1 = new Date(t.getFullYear(), 10, 1);
  const tg = new Date(t.getFullYear(), 10, 1 + ((4 - nov1.getDay() + 7) % 7) + 21);
  const within = (end, days) => day <= end && day >= new Date(end.getFullYear(), end.getMonth(), end.getDate() - days);
  if (m === 12 && d <= 26) return "christmas";
  if ((m === 12 && d >= 27) || (m === 1 && d === 1)) return "newyear";
  if (m === 2 && d <= 14) return "valentines";
  if (m === 3 && d >= 10 && d <= 17) return "stpatricks";
  if (within(ea, 7)) return "easter";
  if ((m === 6 && d >= 27) || (m === 7 && d <= 4)) return "july4";
  if (m === 10) return "halloween";
  if (within(tg, 10)) return "thanksgiving";
  return null;
};
// Everything that fits today's holiday (kept 3 hours), in a mix that stays the same all day
const holidayPool = (key) => {
  const u = B.uid(), F = B.FIELDS, h = HOL[key], today = new Date().toDateString();
  return B.cached(`holiday:movies:${u}:${key}:${today}`, 3 * 3600000, async () => {
    const get = (path) => B.get(path).then((r) => r.Items || []).catch(() => []);
    const picked = new Set(h.titles.map((x) => holPlain(x)));
    const lite = "&Recursive=true&EnableImages=false&EnableUserData=false&EnableTotalRecordCount=false";
    const [names, tagged, genre] = await Promise.all([
      get(`/Items?userId=${u}&IncludeItemTypes=Movie${lite}&Limit=5000`),
      get(`/Items?userId=${u}&IncludeItemTypes=Movie${lite}&Tags=${encodeURIComponent(h.tags.join("|"))}&Limit=100`),
      h.genres ? get(`/Items?userId=${u}&IncludeItemTypes=Movie${lite}&Genres=${encodeURIComponent(h.genres.join("|"))}&SortBy=Random&Limit=100`) : [],
    ]);
    // The same mix all day for this profile
    let seed = 0; for (const ch of today + u) seed = (seed * 31 + ch.charCodeAt(0)) >>> 0;
    const rnd = () => { seed = (seed * 1664525 + 1013904223) >>> 0; return seed / 4294967296; };
    const mix = (list) => { const a = list.slice(); for (let i = a.length - 1; i > 0; i--) { const j = Math.floor(rnd() * (i + 1)); [a[i], a[j]] = [a[j], a[i]]; } return a; };
    const titles = [...new Set(names.filter((x) => picked.has(holPlain(x.Name)) || holWord(x.Name, h.words)).map((x) => x.Id).concat(tagged.map((x) => x.Id)))];
    const fitting = mix(titles).slice(0, 80);
    const fits = new Set(fitting);
    const extra = genre.map((x) => x.Id).filter((id) => !fits.has(id)).slice(0, 30);
    const ids = fitting.concat(extra);
    if (!ids.length) return [];
    const got = await get(`/Items?userId=${u}&Ids=${ids.join(",")}&Fields=${F}`);
    const byId = {}; got.forEach((x) => { byId[x.Id] = x; });
    const all = ids.map((id) => byId[id]).filter(Boolean);
    // Fitting titles first, then genre picks; each group unwatched first
    const rank = (x) => (fits.has(x.Id) ? 0 : 2) + ((x.UserData || {}).Played ? 1 : 0);
    return all.map((x, i) => [x, i]).sort((a, b) => rank(a[0]) - rank(b[0]) || a[1] - b[1]).map((p) => p[0]);
  });
};
// The row for Home and Movies. keep(item) drops anime on Movies.
B.holidayRow = async (keep, place) => {
  const list = await B.holidayList(keep);
  if (list.length < 4) return "";
  return B.rowOf(HOL[B.holidayNow()].row, list, (it) => B.posterCard(it), [place || "home", "holiday"], { id: "holidayRow" });
};
B.holidayList = async (keep) => {
  const key = B.holidayNow();
  return key ? B.keep((await holidayPool(key).catch(() => [])).filter((it) => !keep || keep(it))) : [];
};
// Ben 2026-12-02: playing something picked in the holiday row carries on with the next title in that row when it
// ends (see player.js). Picking a poster in any other row ends that.
document.addEventListener("click", (e) => {
  const card = e.target.closest(".poster[data-id], .wide[data-id]");
  if (!card) return;
  const row = card.closest("#holidayRow");
  try {
    if (!row) { sessionStorage.removeItem("glowfin.holiday"); return; }
    const ids = [...row.querySelectorAll(".poster[data-id]")].map((x) => x.dataset.id);
    sessionStorage.setItem("glowfin.holiday", JSON.stringify({ ids, pos: ids.indexOf(card.dataset.id), at: Date.now() }));
  } catch (err) { /* private window: no chain */ }
}, true);
// The next title in the holiday row after the one playing (null when not playing through the row).
const holQueue = () => { try { return JSON.parse(sessionStorage.getItem("glowfin.holiday") || "null"); } catch (err) { return null; } };
B.holidayNext = async (playing) => {
  const q = holQueue();
  if (!q || !q.ids || Date.now() - q.at > 8 * 3600000) return null;
  if ((q.playing || q.ids[q.pos]) !== playing.Id) return null;
  const nextId = q.ids[q.pos + 1];
  if (!nextId) return null;
  const u = B.uid();
  return await B.get(`/Users/${u}/Items/${nextId}?Fields=Overview`).catch(() => null);
};
// The player moved on to the next title in the row ([next] is what plays)
B.holidayMovedTo = (next) => {
  const q = holQueue();
  if (!q) return;
  q.pos += 1; q.at = Date.now(); q.playing = next.Id;
  try { sessionStorage.setItem("glowfin.holiday", JSON.stringify(q)); } catch (err) { /* no chain */ }
};
B.wideCard = (it, opts) => {
  opts = opts || {};
  B.items[it.Id] = it;
  const ud = it.UserData || {};
  const src = B.thumb(it, 560);
  const pct = B.partSeen(ud);
  const soon = opts.soon;
  return `<${soon ? "div" : "a"} class="wide ${soon ? "soon" : ""}" ${soon ? "" : `href="${opts.href || B.hrefOf(it)}"`} data-id="${esc(it.Id)}" ${opts.play ? `data-play="${esc(it.Id)}"` : ""}>
    <div class="im">${src ? `<img class="art" src="${src}" alt="" loading="lazy" decoding="async">` : `<div class="noart" style="--door:${B.doorOf(it)}">${B.nt(opts.title || it.Name)}</div>`}
      ${pct ? `<div class="prog" style="position:absolute;left:10px;right:10px;bottom:9px;height:4px;border-radius:2px;background:rgba(0,0,0,.55);overflow:hidden"><i style="display:block;height:100%;width:${pct}%;background:var(--aqua)"></i></div>` : ""}
      ${ud.Played ? `<span class="tick" style="position:absolute;right:8px;top:8px;width:24px;height:24px;border-radius:50%;background:#fff;color:#000;display:grid;place-items:center">${I("check")}</span>` : ""}
      ${opts.tag ? `<span class="tag">${esc(opts.tag)}</span>` : ""}
    </div>
    <div class="cap"><span class="nm">${esc(opts.title || it.Name)}</span><small>${esc(opts.sub || "")}</small>${opts.story && it.Overview ? `<div class="story">${esc(it.Overview)}</div>` : ""}</div>
  </${soon ? "div" : "a"}>`;
};
// ---------- Song previews: 30 seconds of a song before asking for it (Requests > Music, Search's Ask for it) ----------
// Tower's helper (/api/music/preview) hands back a fresh free preview link (Deezer, or Apple's iTunes when Deezer
// has none). One plays at a time; pressing it again stops it. Benflix music pauses for it and carries on after.
const PV = { audio: null, id: null, paused: false, n: 0 };
B.previewBtn = (id, cls) => (id ? `<button class="circle pv ${cls || ""}" data-pv="${esc(String(id))}" title="Hear 30 seconds" aria-label="Hear 30 seconds">${I("play")}</button>` : "");
const pvDraw = () => $$("[data-pv]").forEach((b) => {
  const on = PV.id != null && b.dataset.pv === String(PV.id);
  b.classList.toggle("white", on);
  b.innerHTML = I(on ? "stop" : "play");
  b.title = on ? "Stop the preview" : "Hear 30 seconds";
  b.setAttribute("aria-label", b.title);
});
// Previews follow the music volume slider (the one on the music bar and Now playing), so a taste is never
// louder or quieter than the music you were just listening to. Moving the slider while one plays changes it too.
B.previewLevel = (a, now) => {
  a = a || PV.audio;
  if (!a) return;
  let v = now;
  if (v == null) { const saved = B.me ? B.webSettings().musicVolume : null; if (saved != null && isFinite(+saved)) v = +saved; }
  if (v == null) { const m = B.music && B.music.audio; v = m ? (m.muted ? 0 : (m._level != null ? m._level : m.volume)) : 1; }
  a.volume = Math.max(0, Math.min(1, v));
};
const pvQuiet = () => { if (PV.audio) { PV.audio.pause(); PV.audio.src = ""; PV.audio = null; } };
B.previewStop = () => {
  PV.chain = null;
  PV.n++;
  pvQuiet();
  PV.id = null;
  if (PV.paused && B.music && B.music.audio) B.music.audio.play().catch(() => {});
  PV.paused = false;
  pvDraw();
};
// Music redesign 3 (Discover weekly, Release radar): the previews of a list, one after another
B.previewAll = (ids) => {
  const list = (ids || []).map(String);
  if (!list.length) return;
  B.previewStop();
  PV.chain = list.slice(1);
  B.previewToggle(list[0], null, true);
};
const pvNext = () => {
  const nx = PV.chain && PV.chain.shift();
  if (nx == null) return B.previewStop();
  pvQuiet();
  B.previewToggle(nx, null, true);
};
B.previewToggle = async (id, btn, chained) => {
  if (!chained) PV.chain = null;
  if (PV.id === String(id)) return B.previewStop();
  pvQuiet();
  const n = ++PV.n;
  PV.id = String(id);
  pvDraw();
  let url = "";
  try { url = (await B.call("GET", "api/music/preview?id=" + encodeURIComponent(id))).url || ""; } catch (e) { url = ""; }
  if (n !== PV.n) return;
  if (!url && chained && PV.chain) return pvNext();
  if (!url) {
    PV.id = null;
    pvDraw();
    if (PV.paused && B.music && B.music.audio) B.music.audio.play().catch(() => {});
    PV.paused = false;
    if (btn && document.contains(btn)) { btn.innerHTML = "–"; btn.title = "No preview for this one"; setTimeout(pvDraw, 2500); }
    return;
  }
  const m = B.music && B.music.audio;
  if (m && !m.paused) { m.pause(); PV.paused = true; }
  const a = new Audio(url);
  B.previewLevel(a);
  a.onended = () => { if (PV.audio === a) { if (PV.chain && PV.chain.length) pvNext(); else B.previewStop(); } };
  a.onerror = () => { if (PV.audio === a) B.previewStop(); };
  PV.audio = a;
  a.play().catch(() => { if (PV.audio === a) B.previewStop(); });
};
// The capture phase, so pressing play never also opens the Ask for it panel underneath
document.addEventListener("click", (e) => {
  const b = e.target.closest && e.target.closest("[data-pv]");
  if (!b) return;
  e.preventDefault();
  e.stopPropagation();
  B.previewToggle(b.dataset.pv, b);
}, true);
window.addEventListener("hashchange", () => { if (PV.id) B.previewStop(); });

B.row = (title, cards, opts) => {
  opts = opts || {};
  if (!cards || !cards.length) return "";
  // Better rows (Ben 2026-12-26): See all stands beside the row's name too, not only after its last cover
  const more = opts.more || opts.seeAll;
  // Phones: Keep watching is cards under each other, the first three until Show all is pressed
  const stack = cards.length > 3 && / kw"/.test(cards[0].slice(0, 40)) ? '<button type="button" class="more kwall">Show all</button>' : "";
  return `<section class="rowx at0" ${opts.id ? `id="${opts.id}"` : ""}>
    <h3>${esc(title)}${opts.note ? `<small class="rnote">${esc(opts.note)}</small>` : ""}${(opts.ratings || []).map((r) => `<small class="rage">${esc(r)}</small>`).join("")}${more ? `<a class="more" href="${more}">See all</a>` : ""}${stack}</h3>
    <button class="arrow l" data-scroll="-1" aria-label="Scroll left">${I("left")}</button>
    <div class="strip${opts.days ? " days" : ""}">${cards.join("")}${opts.seeAll ? `<a class="poster see" href="${opts.seeAll}">See all</a>` : ""}</div>
    <button class="arrow r" data-scroll="1" aria-label="Scroll right">${I("right")}</button>
  </section>`;
};
// A row of titles: twenty covers, and See all when there are more. see = [place, row key]
B.rowOf = (title, items, card, see, opts) => {
  items = items || [];
  const all = see && items.length > 20 ? { seeAll: B.rowLink(see[0], see[1], title) } : {};
  return B.row(title, items.slice(0, 20).map(card), Object.assign(all, opts));
};
// The page with a row's whole list (media.js)
B.rowLink = (place, key, title) => `#/row/${place}/${key}?title=${encodeURIComponent(title)}`;
document.addEventListener("click", (e) => {
  const all = e.target.closest(".kwall");
  if (all) all.textContent = all.closest(".rowx").classList.toggle("kwopen") ? "Show fewer" : "Show all";
});
document.addEventListener("click", (e) => {
  const a = e.target.closest("[data-scroll]");
  if (!a) return;
  const strip = a.parentElement.querySelector(".strip");
  strip.scrollBy({ left: +a.dataset.scroll * strip.clientWidth * 0.8, behavior: "smooth" });
});
// Overhaul 2026-11-20: the left arrow only shows once a row has moved (it used to cover the first poster),
// and pages with a picture at the top get their top bar's fade back once you scroll (words no longer run through it)
document.addEventListener("scroll", (e) => {
  const t = e.target;
  if (t && t.classList && t.classList.contains("strip") && t.parentElement) {
    t.parentElement.classList.toggle("at0", t.scrollLeft < 8);
    t.parentElement.classList.toggle("atend", t.scrollLeft + t.clientWidth >= t.scrollWidth - 8);
  }
}, true);
// V27 (Ben 2026-12-14): the right arrow only shows when the row can still move right (it showed on rows that fit)
document.addEventListener("mouseover", (e) => {
  const row = e.target.closest && e.target.closest(".rowx");
  const strip = row && row.querySelector(":scope > .strip");
  if (strip) row.classList.toggle("atend", strip.scrollLeft + strip.clientWidth >= strip.scrollWidth - 8);
}, { passive: true });
window.addEventListener("scroll", () => document.body.classList.toggle("scrolled", window.scrollY > 40), { passive: true });
// Glowfin Top 10 (Ben 2026-11-22, "Glow outline"): hollow numbers outlined left to right in violet > blue > aqua,
// as tall as the cover, in the same width box fully BESIDE its poster. Hover or focus fills it (CSS).
// "10" is drawn slimmer (textLength) so it is as tall and wide as the single numbers.
B.t10num = (n) => {
  if (!document.getElementById("gfT10Defs")) {
    document.body.insertAdjacentHTML("beforeend", '<svg id="gfT10Defs" width="0" height="0" style="position:absolute" aria-hidden="true"><defs><linearGradient id="gfT10" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stop-color="#A55BE0"/><stop offset=".5" stop-color="#1FA8E6"/><stop offset="1" stop-color="#3FE0E8"/></linearGradient></defs></svg>');
  }
  return `<span class="num" aria-label="${n}"><svg viewBox="0 0 150 300" preserveAspectRatio="xMidYMax meet" aria-hidden="true"><text x="75" y="294" text-anchor="middle"${n >= 10 ? ' textLength="138" lengthAdjust="spacingAndGlyphs"' : ""}>${n}</text></svg></span>`;
};
B.top10 = (items) => items.slice(0, 10).map((it, i) => `<div class="top10">${B.t10num(i + 1)}${B.posterCard(it, { say: `Number ${i + 1} this week.` })}</div>`);

// Glowfin (ui-7): the word tabs along the top of every page (the same places as the TV and phones).
// New UI 4 (Ben 2026-12-21): Movies, Shows, Anime, Music, Books and Games all have the same three tabs, For you | All |
// My List. The places marked true (every movie, Collections, Genres...) are a line of filters inside the All tab.
const BOOKS = [["Your books", "#/books"], ["Find a book", "#/books?p=find"], ["Series", "#/books?p=series"], ["Manga", "#/books?p=manga"], ["My List", "#/books?p=want"]];
const KIDS_BOOKS = [["For you", "#/books"], ["Books", "#/books?p=book", true], ["Audiobooks", "#/books?p=audiobook", true], ["Series", "#/books?p=series", true], ["My List", "#/books?p=want"]];
const findWord = (page, label, word) => [label, `#/grid/${page === "anime" ? "shows?anime=only&both=1" : page + "?anime=hide"}&find=${word.toLowerCase()}&title=${encodeURIComponent(label)}`, true];
const FIND_NAMES = { movies: "Find a movie", shows: "Find a show", anime: "Find an anime", music: "Yours" };
const NOT_ON_KIDS = ["Movie sets", "Award winners", "Scary", "Crime", "True stories"];
B.PAGE_TABS = {
  // Light Trails (Ben 2026-12-23): Home's own three words
  home: [["For you", "#/home"], ["What fits tonight", "#/home?v=fits"], ["Choose your rows", "#/home?v=rows"]],
  // Ben 2026-12-28: the word that holds the filters is Find a movie, Find a show or Find an anime, and the filters are
  // plain words (FINDS in media.js). The app has the same ones (doorSections, Finds.kt).
  movies: [["For you", "#/movies"], ["Everything", "#/grid/movies?anime=hide&title=Everything", true], ...["Funny", "Scary", "Short", "Family"].map((w) => findWord("movies", w, w)), findWord("movies", "True stories", "true"),
    ["Award winners", "#/famous/movies", true], ["More", "#/browse/movies/genres", true], ["Movie sets", "#/sets"], ["My List", "#/grid/movies?mine=1&title=My%20List"]],
  shows: [["For you", "#/shows"], ["Everything", "#/grid/shows?anime=hide&title=Everything", true], findWord("shows", "Funny", "funny"), findWord("shows", "Crime", "crime"), findWord("shows", "Short episodes", "short"), findWord("shows", "Family", "family"),
    findWord("shows", "True stories", "true"), ["Award winners", "#/famous/shows", true], ["More", "#/browse/shows/genres", true], ["My List", "#/grid/shows?mine=1&title=My%20List"]],
  anime: [["For you", "#/anime"], ["This week", "#/week"], ["Everything", "#/grid/shows?anime=only&both=1&title=Everything", true], ...["Dubbed", "Funny", "Action", "Romance"].map((w) => findWord("anime", w, w)),
    ["Movies", "#/grid/movies?anime=only&title=Anime%20movies", true], ["More", "#/browse/anime/genres", true], ["My List", "#/grid/shows?mine=1&anime=only&title=My%20List"]],
  // Music from scratch (Ben 2026-12-27): the word that holds the filters is Yours
  music: [["Listen", "#/music"], ["Playlists", "#/mlibrary?c=playlists", true], ["Albums", "#/mlibrary?c=albums", true], ["Artists", "#/mlibrary?c=artists", true], ["Songs", "#/songs", true], ["New music", "#/newmusic"]],
  // Books (Ben 2026-12-27): Kids keeps the words it had
  get books() { return B.me && B.me.kids ? KIDS_BOOKS : BOOKS; },
  // Three words since 2026-12-28 (it had one for every channel type)
  live: [["On now", "#/live"], ["Guide", "#/live?v=guide"], ["All channels", "#/live?v=all"]],
  // Glowfin Games (G1); My List = the console games with a heart. Consoles keeps a tab of its own (Ben 2026-12-22:
  // inside All it looked like the games were gone)
  games: [["For you", "#/games"], ["Movie games", "#/games?p=movie", true], ["Consoles", "#/games?p=consoles"], ["Party", "#/games?p=party", true], ["Table", "#/games?p=table", true], ["Scores", "#/games?p=scores", true], ["My List", "#/games?p=mine"]],
};
// Which page's tabs a link belongs to, and which place is on
B.tabsFor = (hash) => {
  hash = hash || location.hash;
  const pages = Object.keys(B.PAGE_TABS);
  const at = (page, label) => ({ page, on: B.PAGE_TABS[page].findIndex(([l]) => l === label) });
  const find = (test) => {
    for (const page of pages) {
      const on = B.PAGE_TABS[page].findIndex(([, link]) => test(link, page));
      if (on >= 0) return { page, on };
    }
    return null;
  };
  const same = find((link) => hash === link);
  if (same) return same;
  // A row's See all list belongs to the page the row is on
  const row = hash.match(/^#\/row\/(home|movies|shows|anime)\//);
  if (row) return { page: row[1], on: 0 };
  const grid = hash.match(/^#\/(?:grid|browse)\/(movies|shows|anime)/);
  if (grid) {
    const has = (x) => hash.includes(x);
    if (grid[1] === "anime") return at("anime", "More");
    if (has("anime=only")) return at("anime", has("mine=1") ? "My List" : /[?&](genre|tag)=/.test(hash) ? "More" : has("voices=dub") ? "Dubbed" : grid[1] === "movies" ? "Movies" : "Everything");
    return at(grid[1], has("mine=1") ? "My List" : /genre|studio/.test(hash) ? "More" : has("BoxSet") ? "Movie sets" : "Everything");
  }
  if (/^#\/console\//.test(hash)) return at("games", "Consoles");
  if (hash === "#/live?v=edit") return at("live", "All channels");
  const own = hash.match(/^#\/(books|games)(\?|$)/);
  return find((link, page) => link !== "#/" + page && hash.split("&")[0] === link) || (own ? { page: own[1], on: 0 } : null);
};
const lastFilter = {}; // the filter you last had open on each page: All opens on it again
// Light Trails (Ben 2026-12-23): the pages behind your picture have their words along the top too (phones keep their list)
const ME_WORDS = [["You", "#/me", /^#\/me$/], ["My watching", "#/mine", /^#\/(mine|history)/], ["Settings", "#/settings", /^#\/settings/], ["Server", "#/server", /^#\/server/],
  ["Help", "#/help", /^#\/help(?!\/(updates|new)\b)/], ["Update", "#/help/updates", /^#\/help\/(updates|new)\b/], ["Switch profile", "#/who", null]];
const meWords = (hash) => {
  if (!B.me || B.me.kids || B.phoneLayout() || /^#\/server/.test(hash) || // (Server has four words of its own, js/portal.js)
     !ME_WORDS.some((w) => w[2] && w[2].test(hash))) return "";
  return `<nav class="ptabs mewords" aria-label="Your pages">${ME_WORDS.filter(([l]) => l !== "Server" || B.me.admin).map(([l, to, is]) => { const on = is && is.test(hash); return `<a class="${on ? "on" : ""}" ${on ? 'aria-current="page"' : ""} href="${to}">${l}</a>`; }).join("")}</nav>`;
};
B.pageTabs = (hash) => {
  const mine = meWords(hash || location.hash);
  if (mine) return mine;
  const t = B.tabsFor(hash);
  if (!t || (t.page === "home" && B.me && B.me.kids)) return "";
  const kids = B.me && B.me.kids, now = B.PAGE_TABS[t.page][t.on];
  const list = B.PAGE_TABS[t.page].filter(([label]) => !(kids && NOT_ON_KIDS.includes(label)));
  const filters = list.filter((x) => x[2]), tabs = list.filter((x) => !x[2]);
  if (now[2]) lastFilter[t.page] = now[0];
  if (filters.length) tabs.splice(list.indexOf(filters[0]), 0, [FIND_NAMES[t.page] || "All", (filters.find((x) => x[0] === lastFilter[t.page]) || filters[0])[1], true]);
  const link = (x, on, words) => `<a class="${on ? "on" : ""}" ${on ? 'aria-current="page"' : ""} href="${esc(x[1])}">${words}</a>`;
  return `<nav class="ptabs" aria-label="${esc(t.page)} places">${tabs.map((x) => link(x, x[2] ? now[2] : x === now, `<span class="lg">${esc(x[0])}</span><span class="sm">${esc(x[0])}</span>`)).join("")}</nav>`
    + (now[2] ? `<nav class="pfilters" aria-label="What to show">${filters.map((x) => link(x, x === now, esc(x[0]))).join("")}</nav>` : "");
};
// Glowfin (Idea Box 27, Ben 2026-11-22): every score's number sits in a box in its site's own colour
// (IMDb yellow, Rotten Tomatoes red, Metacritic green, AniList light blue, MyAnimeList dark blue, user scores grey)
B.scoreKey = (label) => {
  const l = String(label || "").toLowerCase();
  return l === "imdb" ? "imdb" : /rotten|critics/.test(l) ? "rt" : /metacritic/.test(l) ? "mc" : l === "anilist" ? "al" : /^mal$|myanimelist/.test(l) ? "mal" : /tmdb|users|audience|goodreads|open library/.test(l) ? "user" : "";
};
// "IMDb 7.8": the one score that is said beside a title's facts
B.oneScore = (it) => (B.me && B.me.kids ? "" : it.CommunityRating ? `IMDb ${(+it.CommunityRating).toFixed(1)}` : it.CriticRating ? `Rotten Tomatoes ${Math.round(it.CriticRating)}%` : "");
// It takes the place of the score that stands there (a show's on its episode, MyAnimeList's on anime)
B.putOneScore = (scope, words) => {
  const meta = scope && scope.querySelector(".meta");
  if (!meta || !words) return;
  let s = meta.querySelector("[data-one]");
  if (!s) { s = document.createElement("span"); s.dataset.one = "1"; meta.appendChild(s); }
  s.textContent = words;
};
B.scores = (it) => {
  const out = [];
  if (it.CommunityRating) out.push(`<span data-s="imdb"><b>${(+it.CommunityRating).toFixed(1)}</b>IMDb</span>`);
  if (it.CriticRating) out.push(`<span data-s="rt"><b>${Math.round(it.CriticRating)}%</b>Rotten Tomatoes</span>`);
  if (B.me && B.me.kids) return "";
  return out.length ? `<div class="scores">${out.join("")}</div>` : "";
};

// ---------- libraries (to tell anime and stand-up apart) ----------
B.views = () => B.cached("views", 600000, async () => ((await B.get(`/Users/${B.uid()}/Views`)).Items || []));
B.libs = async (kind) => {
  const v = await B.views();
  const type = kind === "movies" ? "movies" : "tvshows";
  return v.filter((l) => l.CollectionType === type);
};
B.isAnimeLib = (l) => /anime/i.test(l.Name);

// Sub and dub (Ben 2026-12-18, D1-D7): Tower reads every anime episode and movie's sound and subtitle tracks once
// (benflix_subdub.py) and keeps one list, the same one the TV and phone read. B.sd holds it once it has arrived:
// id (no dashes) -> { v: "DS" (D = English voices, S = Japanese with subtitles), d, n, s: { season: [dubbed, all] } }
B.sd = {};
B.subDub = () => B.cached("subdub", 600000, async () => {
  let d = null;
  try { d = await B.call("GET", "api/anime/subdub"); if (d && d.items && Object.keys(d.items).length) B.keptWrite("subdub", d.items); } catch (e) {}
  const items = (d && d.items && Object.keys(d.items).length ? d.items : B.keptRead("subdub")) || {};
  B.sd = items;
  B.paintSubDub(document);
  return items;
});
// The list, waiting at most a moment for it (a page never waits long on Tower for this)
B.subDubSoon = (ms) => Promise.race([B.subDub().catch(() => B.sd), new Promise((r) => setTimeout(() => r(B.sd), ms || 1500))]);
B.sdKey = (id) => String(id || "").replace(/-/g, "").toLowerCase();
B.sdInfo = (id) => B.sd[B.sdKey(id)] || null;
B.sdDub = (x) => !!x && x.v.includes("D");
B.sdSub = (x) => !!x && x.v.includes("S");
// "SUB | DUB", "DUB" or "SUB" for the facts line; "DUB" or "SUB" for a cover's corner (D2)
B.sdLabel = (x) => (B.sdDub(x) && B.sdSub(x) ? "SUB | DUB" : B.sdDub(x) ? "DUB" : B.sdSub(x) ? "SUB" : "");
B.sdTag = (it) => {
  if (!it || (it.Type !== "Series" && it.Type !== "Movie")) return "";
  const x = B.sdInfo(it.Id);
  return B.sdDub(x) ? "DUB" : B.sdSub(x) ? "SUB" : "";
};
B.sdTagHtml = (tag) => (tag ? `<span class="sdtag${tag === "SUB" ? " sub" : ""}">${tag}</span>` : "");
// Covers drawn before the list arrived get their tags once it does
B.paintSubDub = (root) => {
  if (!root || !root.querySelectorAll) return;
  root.querySelectorAll(".poster[data-id]:not(.kw)").forEach((c) => {
    if (c.querySelector(".sdtag, .relchip")) return;
    const tag = B.sdTag(B.items[c.dataset.id]);
    const im = c.querySelector(".im");
    if (tag && im) im.insertAdjacentHTML("beforeend", B.sdTagHtml(tag));
  });
};
// D4: "English dub: Seasons 1 to 4, all 52 episodes" and "Japanese with subtitles"
B.sdLines = (x, show) => {
  if (!x) return [];
  const out = [];
  const seasonWords = (nums) => {
    if (nums.length === 1) return `Season ${nums[0]}`;
    const r = [];
    nums.forEach((n) => { const l = r[r.length - 1]; if (l && n === l[1] + 1) l[1] = n; else r.push([n, n]); });
    return "Seasons " + r.map(([a, b]) => (a === b ? `${a}` : `${a} to ${b}`)).join(", ");
  };
  if (!show) {
    if (B.sdDub(x)) out.push("English dub");
    if (B.sdSub(x)) out.push("Japanese with subtitles");
    return out;
  }
  if (B.sdDub(x)) {
    const s = x.s || {}, keys = Object.keys(s).map(Number).filter((n) => !isNaN(n)).sort((a, b) => a - b);
    const full = keys.filter((k) => s[k][0] > 0), behind = keys.filter((k) => s[k][0] === 0 && s[k][1] > 0);
    const n = x.n || 0, d = x.d || 0;
    const where = keys.length > 1 && full.length ? seasonWords(full) : "";
    const count = !n ? "" : d === n ? (n === 1 ? "1 episode" : `all ${n} episodes`) : `${d} of ${n} episodes`;
    out.push("English dub: " + ([where, count].filter(Boolean).join(", ") || "yes"));
    if (d < n && behind.length && keys.length > 1) out.push(`${seasonWords(behind)} ${behind.length === 1 ? "has" : "have"} no English voices yet`);
  }
  if (B.sdSub(x)) out.push("Japanese with subtitles");
  return out;
};
// D5: which voices Play starts with, per show or movie, kept on the person's account in the same place the TV and
// phone keep it (their "benflix.extras.v1" settings, "dub": { "<id with dashes>": "DUB" or "SUB" })
const EXTRAS = "benflix.extras.v1";
const dashed = (id) => { const h = B.sdKey(id); return h.length === 32 ? `${h.slice(0, 8)}-${h.slice(8, 12)}-${h.slice(12, 16)}-${h.slice(16, 20)}-${h.slice(20)}` : h; };
B.dubChoices = () => B.cached("dub-choices", 60000, () => B.prefs().then((p) => {
  try { return JSON.parse(((p && p.CustomPrefs) || {})[EXTRAS] || "{}").dub || {}; } catch (e) { return {}; }
}).catch(() => ({})));
B.dubMode = async (id) => (await B.dubChoices())[dashed(id)] || null;
B.setDubMode = async (id, mode) => {
  await B.savePrefs((c) => {
    let x = {};
    try { x = JSON.parse(c[EXTRAS] || "{}") || {}; } catch (e) {}
    x.dub = Object.assign({}, x.dub || {}, { [dashed(id)]: mode });
    c[EXTRAS] = JSON.stringify(x);
  });
  delete B.cache["dub-choices"];
};
// D5: the Sub / Dub button beside Play on a title page that has both; pressing it switches and saves
B.voicesButton = (id, mode, x) => {
  if (!(B.sdDub(x) && B.sdSub(x)) || (B.me && B.me.kids)) return null;
  const note = (m) => (m === "DUB" ? "Plays English voices. Press to switch to Japanese with subtitles." : "Plays Japanese voices with English subtitles. Press to switch to English voices.");
  const b = { id: "bVoices", label: mode === "DUB" ? "Dub" : "Sub", icon: "audio", note: note(mode) };
  b.onClick = (e, el) => {
    mode = mode === "DUB" ? "SUB" : "DUB";
    b.label = mode === "DUB" ? "Dub" : "Sub"; b.note = note(mode);
    const span = el.querySelector("span"); if (span) span.textContent = b.label;
    const play = document.querySelector(".tp .btns [data-tpb='0'] span");
    if (play) play.textContent = play.textContent.replace(/ · (Dub|Sub)$/, "") + (mode === "DUB" ? " · Dub" : " · Sub");
    const why = document.getElementById("tpWhy"); if (why) why.textContent = b.note;
    B.setDubMode(id, mode).catch((err) => B.toast && B.toast("Couldn't save that: " + B.say(err)));
  };
  return b;
};
B.voicesPlayWords = (x, mode) => (B.sdDub(x) && B.sdSub(x) ? (mode === "DUB" ? " · Dub" : " · Sub") : "");
B.isStandLib = (l) => /stand/i.test(l.Name);

// Profile settings that follow the person (the same keys the TV and phone app use)
B.PREFS_CLIENT = "Wholphin";
B.prefs = async (id) => B.get(`/DisplayPreferences/${id || "default"}?userId=${B.uid()}&client=${B.PREFS_CLIENT}`);
B.savePrefs = async (change, id) => {
  const p = await B.prefs(id);
  const custom = Object.assign({}, p.CustomPrefs || {});
  change(custom);
  Object.keys(custom).forEach((k) => { if (custom[k] == null) delete custom[k]; });
  p.CustomPrefs = custom;
  await B.jf("POST", `/DisplayPreferences/${id || "default"}?userId=${B.uid()}&client=${B.PREFS_CLIENT}`, p);
};
B.webSettings = () => loadJson("benflix.web." + (B.me ? B.me.id : ""), {});
B.setWebSetting = (k, v) => { const s = B.webSettings(); s[k] = v; store("benflix.web." + B.me.id, JSON.stringify(s)); };

// ---------- volume button + slider (web players) ----------
// On computers (a mouse and a wide window) the slider and its % number are always showing.
// Narrow windows with a mouse slide it out when you hover the speaker; clicking the speaker mutes.
// On touch screens (no hover) the first tap opens the slider and a tap anywhere else closes it.
// The level is remembered per profile under `key`, so it is the same next visit.
B.volume = (id, cls) => `<span class="volw"><button class="${cls || "pbtn"} vbtn"${id ? ` id="${id}"` : ""} title="Sound (click to mute, M)">${I("vol")}</button><span class="vslide"><input type="range" min="0" max="100" step="1" aria-label="Volume"><b class="vnum"></b></span></span>`;
B.wireVolume = (wrap, media, key) => {
  if (!wrap || !media || wrap.dataset.wired) return;
  wrap.dataset.wired = "1";
  const btn = wrap.querySelector(".vbtn"), r = wrap.querySelector("input"), num = wrap.querySelector(".vnum");
  // A player that fades by itself (music's fade between songs) keeps your own level in media._level and its fade
  // in media._fade, so the slider shows and saves your level, never the fade (it used to snap back to 100%).
  const own = "_level" in media;
  const level = () => (own ? media._level : media.volume);
  const setLevel = (x) => {
    x = Math.max(0, Math.min(1, x));
    if (own) { media._level = x; media.volume = Math.max(0, Math.min(1, x * (media._fade == null ? 1 : media._fade))); }
    else media.volume = x;
  };
  const saved = B.me ? B.webSettings()[key] : null;
  if (saved != null && isFinite(+saved) && !(own && media._levelSet)) setLevel(+saved);
  if (own) media._levelSet = true;
  let shown = "";
  const draw = () => {
    const v = media.muted ? 0 : level();
    r.value = Math.round(v * 100);
    r.style.setProperty("--v", r.value + "%");
    if (num) num.textContent = r.value + "%";
    const ic = v === 0 ? "mute" : "vol";
    if (ic !== shown) { btn.innerHTML = I(ic); shown = ic; }
    btn.title = (v === 0 ? "Sound is off" : `Sound ${r.value}%`) + " (click to " + (v === 0 ? "turn on" : "mute") + ", M)";
  };
  let saveT;
  media.addEventListener("volumechange", () => {
    draw();
    if (key === "musicVolume") B.previewLevel(null, media.muted ? 0 : level());
    clearTimeout(saveT);
    saveT = setTimeout(() => { if (B.me) B.setWebSetting(key, level()); }, 300);
  });
  r.addEventListener("input", () => { setLevel(r.value / 100); if (+r.value > 0) media.muted = false; });
  r.addEventListener("change", () => r.blur()); // so Space and the arrow keys go back to the player
  r.addEventListener("click", (e) => e.stopPropagation());
  const touch = () => window.matchMedia && matchMedia("(hover: none)").matches;
  const outside = (e) => {
    if (!document.contains(wrap) || !wrap.contains(e.target)) { wrap.classList.remove("open"); document.removeEventListener("pointerdown", outside, true); }
  };
  btn.addEventListener("click", (e) => {
    e.stopPropagation();
    if (touch() && !wrap.classList.contains("open")) {
      wrap.classList.add("open");
      document.addEventListener("pointerdown", outside, true);
      return;
    }
    if (level() === 0) { setLevel(0.5); media.muted = false; }
    else media.muted = !media.muted;
  });
  wrap.addEventListener("wheel", (e) => {
    e.preventDefault();
    media.muted = false;
    setLevel(level() + (e.deltaY < 0 ? 0.05 : -0.05));
  }, { passive: false });
  draw();
};

// Watch time this month (adds up every TV and phone, like the app's My watching)
B.watchTime = async () => {
  const p = await B.prefs("benflix-watch-time").catch(() => null);
  const now = new Date(), month = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, "0")}`;
  const byMonth = {};
  let since = null; // when the first screen started counting
  Object.entries((p && p.CustomPrefs) || {}).forEach(([k, v]) => {
    if (!k.startsWith("device-") || !v) return;
    String(v).split(";").forEach((part) => {
      const [key, n] = part.split("=");
      if (key === "since") { if (+n && (!since || +n < since)) since = +n; return; }
      if (key && +n) byMonth[key] = (byMonth[key] || 0) + Math.round(+n / 1000);
    });
  });
  return { month: byMonth[month] || 0, byMonth, since };
};
B.hm = (sec) => { const m = Math.round(sec / 60); return m >= 60 ? `${Math.floor(m / 60)} h ${m % 60} min` : `${m} min`; };

// ---------- Benflix "Install it like an app" ----------
// Browsers only offer to install a site that comes over a secure (https) address, so at home
// (http://10.0.0.58:8097) the button explains the browser's own "open as window" shortcut instead.
B.installPrompt = null;
window.addEventListener("beforeinstallprompt", (e) => { e.preventDefault(); B.installPrompt = e; });
window.addEventListener("appinstalled", () => { B.installPrompt = null; B.toast && B.toast("Glowfin is installed. Look for it in your dock or Start menu."); });
B.installed = () => { try { return window.matchMedia("(display-mode: standalone)").matches || navigator.standalone === true; } catch (e) { return false; } };
B.installLine = () => B.installed() ? "Glowfin is open in its own window." : "Its own window and icon in the dock or Start menu, no browser tabs.";
B.install = async () => {
  if (B.installed()) return B.toast("Glowfin is already installed here.");
  if (B.installPrompt) {
    const p = B.installPrompt;
    B.installPrompt = null;
    p.prompt();
    try { await p.userChoice; } catch (e) {}
    return;
  }
  const edge = /Edg\//.test(navigator.userAgent), safari = /Safari\//.test(navigator.userAgent) && !/Chrome\//.test(navigator.userAgent);
  const steps = B.touchScreen()
    ? (/iPhone|iPad|Macintosh/.test(navigator.userAgent) ? "In Safari: the Share button > Add to Home Screen." : "In Chrome: the ⋮ menu > Add to Home screen.")
    : safari
    ? "In Safari on a Mac: File menu > Add to Dock."
    : edge
      ? "In Edge: the ⋯ menu (top right) > Apps > Install this site as an app."
      : "In Chrome: the ⋮ menu (top right) > Cast, save and share > Install page as app. If you only see Create shortcut, pick it and tick Open as window.";
  B.ask("Install Glowfin", steps, "OK").catch(() => {});
};
if ("serviceWorker" in navigator && window.isSecureContext) {
  window.addEventListener("load", () => navigator.serviceWorker.register("sw.js").catch(() => {}));
}

// Idea Box 24 "The Play button plays": press P on a poster (picked with Tab, or under the mouse) and it
// starts right away, from where you left off. A show plays its next episode. Enter still opens the page.
document.addEventListener("keydown", (e) => {
  if (e.key !== "p" && e.key !== "P") return;
  if (e.ctrlKey || e.metaKey || e.altKey || !B.me) return;
  const t = e.target;
  if (t && (t.isContentEditable || /^(INPUT|TEXTAREA|SELECT)$/.test(t.tagName))) return;
  if (/^#\/(play\/|playgame|read)/.test(location.hash)) return;
  const hovered = Array.from(document.querySelectorAll(":hover")).reverse().map((x) => x.closest && x.closest("[data-id]")).find(Boolean);
  const card = (t && t.closest && t.closest("[data-id]")) || hovered;
  if (!card) return;
  const it = B.items[card.dataset.id];
  if (!it) return;
  e.preventDefault();
  if (["Movie", "Episode", "Video", "MusicVideo"].includes(it.Type)) return B.go(`#/play/${it.Id}?resume=1`);
  if (it.Type === "Series") {
    B.seriesNextEp(it.Id)
      .then((ep) => B.go(ep ? `#/play/${ep.Id}?resume=1` : B.hrefOf(it)))
      .catch(() => B.go(B.hrefOf(it)));
    return;
  }
  B.go(B.hrefOf(it));
});

// ---------- Cover glow (Music and Books For you tops, Ben 2026-11-18) ----------
// A square album or a tall book can't fill a wide screen, so instead of the cover as a picture behind the page,
// the cover's own two main colours make a soft glow across the top that fades into the dark page. The colours
// are worked out once per cover from a tiny 24 by 24 copy; dull, grey or black covers get a faint Glowfin blue.
(() => {
  const PLAIN = ["rgba(122,167,255,.30)", "rgba(122,167,255,.16)"];
  const seen = new Map();
  const hsl = (r, g, b) => {
    const mx = Math.max(r, g, b), mn = Math.min(r, g, b), l = (mx + mn) / 2, d = mx - mn;
    if (!d) return [0, 0, l];
    const s = d / (1 - Math.abs(2 * l - 1));
    const h = mx === r ? ((g - b) / d) % 6 : mx === g ? (b - r) / d + 2 : (r - g) / d + 4;
    return [(h * 60 + 360) % 360, s, l];
  };
  // Dark enough for white words on top (like the app's forPageTop)
  const tone = (c, a) => {
    const most = Math.max(c[0], c[1], c[2]) / 255, k = most > 0.55 ? 0.55 / most : 1;
    return `rgba(${Math.round(c[0] * k)},${Math.round(c[1] * k)},${Math.round(c[2] * k)},${a})`;
  };
  const colours = (img) => {
    const cv = document.createElement("canvas");
    cv.width = cv.height = 24;
    const cx = cv.getContext("2d", { willReadFrequently: true });
    cx.drawImage(img, 0, 0, 24, 24);
    const px = cx.getImageData(0, 0, 24, 24).data;
    const bins = Array.from({ length: 12 }, () => ({ w: 0, r: 0, g: 0, b: 0, h: 0 }));
    for (let i = 0; i < px.length; i += 4) {
      const r = px[i], g = px[i + 1], b = px[i + 2];
      const [h, s, l] = hsl(r / 255, g / 255, b / 255);
      if (s < 0.18 || l < 0.1 || l > 0.92) continue;
      const bin = bins[Math.floor(h / 30) % 12], w = s;
      bin.w += w; bin.r += r * w; bin.g += g * w; bin.b += b * w; bin.h = h;
    }
    const ranked = bins.map((x, i) => ({ ...x, i })).filter((x) => x.w > 4).sort((a, b) => b.w - a.w);
    if (!ranked.length) return PLAIN;
    const avg = (x) => [x.r / x.w, x.g / x.w, x.b / x.w];
    const main = ranked[0];
    const gap = (x) => { const d = Math.abs(x.i - main.i) % 12; return Math.min(d, 12 - d); };
    const second = ranked.find((x) => gap(x) >= 1 && x.w > main.w * 0.15) || main;
    return [tone(avg(main), 0.62), tone(avg(second), 0.44)];
  };
  const read = (url) => {
    if (!url) return Promise.resolve(PLAIN);
    if (seen.has(url)) return seen.get(url);
    const p = new Promise((done) => {
      const img = new Image();
      img.decoding = "async";
      img.onload = () => { try { done(colours(img)); } catch (e) { done(PLAIN); } };
      img.onerror = () => done(PLAIN);
      img.src = B.readable(url);
    });
    seen.set(url, p);
    return p;
  };
  // Paints the glow behind the top of the page in the colours of this cover (null = faint blue)
  B.coverGlow = (url) => {
    const glow = $("#coverGlow");
    if (!glow) return;
    glow.dataset.want = url || "";
    read(url).then((c) => {
      if (glow.dataset.want !== (url || "")) return;
      glow.style.setProperty("--g1", c[0]);
      glow.style.setProperty("--g2", c[1]);
    });
  };
  // New UI 3 (Ben 2026-12-21): the one deep shade an opened title gives the page, from its cover ("" for a gray cover)
  B.coverShade = (url) => read(url).then((c) => (c === PLAIN ? "" : c[0].replace(/[\d.]+\)$/, ".4)")));
  // The page's glow layer; the header above it is see-through while you're at the very top
  // Calm U1/U7 (Ben 2026-12-02): a black page with no cover glow
  B.coverGlowHtml = () => (B.isCalm && B.isCalm() ? "" : '<div class="cglow" id="coverGlow" aria-hidden="true"></div>');
  B.wireCoverGlow = () => {
    const head = $("#page > .top");
    if (!head) return;
    const on = () => head.classList.toggle("attop", window.scrollY < 40);
    on();
    window.addEventListener("scroll", on, { passive: true });
    B.onLeave(() => window.removeEventListener("scroll", on));
  };
  // Phones can't point at cards, so the top stays on the first one and a tap on it opens it. Calm F1 (Ben 2026-12-02):
  // any touch browser (a tablet too) works the same, with no describing top
  B.phoneTop = () => matchMedia("(max-width: 760px)").matches || B.touchScreen();
})();

// Design check (Ben 2026-11-24): on a computer the title pages match the TV, with no Back pill or where-am-I line
// (CSS hides them). Esc or Backspace goes back instead, like the remote's Back. Typing, pop-ups and menus are left alone.
document.addEventListener("keydown", (e) => {
  if (e.defaultPrevented || e.altKey || e.ctrlKey || e.metaKey || (e.key !== "Escape" && e.key !== "Backspace")) return;
  const t = e.target;
  if (t && (t.isContentEditable || /^(INPUT|TEXTAREA|SELECT)$/.test(t.tagName))) return;
  if (!document.getElementById("nback") || document.querySelector(".shade") || document.body.classList.contains("rail-push")) return;
  if (!matchMedia("(hover: hover) and (pointer: fine) and (min-width: 761px)").matches) return;
  e.preventDefault();
  B.back();
});
