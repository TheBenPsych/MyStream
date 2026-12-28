/* Benflix web: the Live TV door: On now (rows with a reason), Guide (big rows, now and the next two shows) and All
   channels (every type). Watching: banner at the bottom, Up/Down change channel by number, Left opens the side guide,
   Right goes back to the last channel. */
"use strict";

// A type's first channel number (keep in step with CATEGORIES in benflix_livetv.py and LiveTvGroups in the app). The old
// numbers, from before 2026-12-28, never went above 1399; they are for a Tower that hasn't got the longer list yet.
const TYPES = [[100, "News"], [200, "Local News"], [300, "Movies"], [500, "Drama & Crime"], [700, "True Crime"], [900, "Comedy"], [1100, "Reality"], [1300, "Game Shows"], [1400, "Kids & Family"], [1600, "Sports"], [1800, "Sci-Fi & Anime"], [1900, "Classic TV"], [2000, "Westerns"], [2100, "Documentaries & Nature"], [2300, "Food & Home"], [2500, "Cars & Outdoors"], [2600, "Music"], [2800, "Relax & Scenery"], [2900, "Holiday"], [3000, "Shopping & Faith"], [3100, "More channels"]];
const OLD_TYPES = [[100, "News"], [200, "Movies"], [300, "Comedy"], [400, "Drama & Crime"], [500, "Reality"], [600, "Kids & Family"], [700, "Sports"], [800, "Sci-Fi & Anime"], [900, "Classic TV"], [1100, "Documentaries & Nature"], [1200, "Food & Home"], [1300, "Holiday"]];
const typesOf = (chs) => {
  const blocks = chs.some((c) => { const n = parseFloat(c.ChannelNumber); return n >= 1400 && n < 3100; }) ? TYPES : OLD_TYPES;
  return (num) => { const n = parseFloat(num), t = blocks.filter((x) => n >= x[0]).pop(); return t ? t[1] : "More channels"; };
};
// A type's name on the screen (its saved name never changes, so the types someone switched off stay off)
const TYPE_WORDS = { "Documentaries & Nature": "Nature and history", "Sci-Fi & Anime": "Sci-fi and anime", "Classic TV": "Classic TV" };
const typeWords = (t) => TYPE_WORDS[t] || (t.charAt(0) + t.slice(1).toLowerCase()).replace(" & ", " and ");
// Favourites, recently watched and hidden types follow the person (same place the TV app keeps them).
// Full check 7A: the app saves a channel as "live:cnn" and a type without a number as "Live TV", the browser saved "CNN"
// and "More channels", so neither ever saw the other's favourites. The browser now uses the app's names, and turns its
// own old ones into them as it reads.
const tvKey = (c) => "live:" + String((c && c.Name) || c || "").toLowerCase();
const tvKeys = (l) => [...new Set((l || []).filter(Boolean).map((k) => (/^live:/.test(k) ? k : tvKey(k))))];
const tvTypes = (l, from, to) => [...new Set((l || []).map((t) => (t === from ? to : t)))];
const chPrefs = {
  async read() {
    const p = await B.prefs();
    let extras = {};
    try { extras = JSON.parse((p.CustomPrefs || {})["benflix.extras.v1"] || "{}"); } catch (e) {}
    const c = extras.channels || {};
    return { favourites: tvKeys(c.favourites), recent: tvKeys(c.recent), hidden: tvTypes(c.hidden, "Live TV", "More channels"), counts: c.counts || {} };
  },
  // Watched for a while (not flipped past): counts for Your channels, shared with the app
  counted: (key) => B.savePrefs((c) => {
    let extras = {};
    try { extras = JSON.parse(c["benflix.extras.v1"] || "{}"); } catch (e) {}
    const ch = extras.channels = extras.channels || {}, counts = Object.assign({}, ch.counts);
    counts[key] = (counts[key] || 0) + 1;
    ch.counts = Object.fromEntries(Object.entries(counts).sort((a, b) => b[1] - a[1]).slice(0, 40));
    c["benflix.extras.v1"] = JSON.stringify(extras);
  }),
  async save(prefs) {
    await B.savePrefs((c) => {
      let extras = {};
      try { extras = JSON.parse(c["benflix.extras.v1"] || "{}"); } catch (e) {}
      extras.channels = Object.assign({}, extras.channels, { favourites: prefs.favourites, recent: prefs.recent, hidden: tvTypes(prefs.hidden, "More channels", "Live TV") });
      c["benflix.extras.v1"] = JSON.stringify(extras);
    });
  },
};
B.chPrefs = chPrefs;
const tvFav = (prefs, c) => prefs.favourites.includes(tvKey(c));

// Speed batch 9 (I3): the channel list on its own (with what's on now), kept 15 minutes. Search and anything that
// only needs names and "on now" use this instead of waiting for the whole guide.
const CHANNEL_KEEP_MS = 15 * 60000;
const channelAsk = () => B.get(`/LiveTv/Channels?userId=${B.uid()}&EnableImages=true&EnableUserData=false&Fields=ChannelInfo&SortBy=SortName&AddCurrentProgram=true`);
B.channelList = () => (B.cache.channels && Date.now() - B.cache.channels.t < CHANNEL_KEEP_MS
  ? Promise.resolve(B.cache.channels.v)
  : B.cached("channel-list", CHANNEL_KEEP_MS, async () => {
    const ch = await channelAsk(), typeOf = typesOf(ch.Items || []);
    return (ch.Items || []).map((c) => Object.assign({}, c, { _progs: [], _type: typeOf(c.ChannelNumber) }))
      .sort((a, b) => parseFloat(a.ChannelNumber || 99999) - parseFloat(b.ChannelNumber || 99999));
  }));
B.channels = () => B.cached("channels", CHANNEL_KEEP_MS, async () => {
  const ch = await channelAsk(), typeOf = typesOf(ch.Items || []);
  // The next 3 hours of the guide, asked for 100 channels at a time all at once (Jellyfin answers the pieces side by
  // side), instead of one ask for every programme on ~570 channels
  const ids = (ch.Items || []).map((c) => c.Id);
  const until = new Date(Date.now() + 3 * 3600000).toISOString(), from = new Date().toISOString();
  const parts = [];
  for (let i = 0; i < ids.length; i += 100) parts.push(ids.slice(i, i + 100));
  const answers = await Promise.all(parts.map((p) => B.get(`/LiveTv/Programs?userId=${B.uid()}&ChannelIds=${p.join(",")}&MaxStartDate=${until}&MinEndDate=${from}&Fields=Overview&EnableTotalRecordCount=false&Limit=5000`).catch(() => ({ Items: [] }))));
  const progs = { Items: answers.flatMap((a) => a.Items || []) };
  const byCh = {};
  (progs.Items || []).forEach((p) => { (byCh[p.ChannelId] = byCh[p.ChannelId] || []).push(p); });
  Object.values(byCh).forEach((l) => l.sort((a, b) => new Date(a.StartDate) - new Date(b.StartDate)));
  const list = (ch.Items || []).map((c) => Object.assign(c, { _progs: byCh[c.Id] || [], _type: typeOf(c.ChannelNumber) }));
  list.sort((a, b) => parseFloat(a.ChannelNumber || 99999) - parseFloat(b.ChannelNumber || 99999));
  return list;
});
const nowOn = (c) => { const t = Date.now(); return c._progs.find((p) => new Date(p.StartDate) <= t && new Date(p.EndDate) > t) || c.CurrentProgram || null; };
const logo = (c, h) => (c.ImageTags && c.ImageTags.Primary ? B.img(c.Id, "Primary", { h: h || 120, tag: c.ImageTags.Primary }) : "");
// Easier-to-see logos (2026-11-18): logos sit on white plates, but some stations (Bloomberg, CBS...)
// send a white logo with a see-through background that vanished on white. Look at each logo once and
// give the white ones a dark slate plate instead. Answers are remembered by picture address.
const logoTones = new Map();
const LOGO_SPOTS = ".chcard .im img, .sideguide img, #pl .topline img.chlogo, .lv-pic img.logo";
// "light": mostly white marks, "dark": mostly near-black marks, both on a see-through background; "" = anything else
const logoTone = (img) => {
  try {
    const w = 48, h = Math.max(1, Math.round(48 * (img.naturalHeight || 1) / (img.naturalWidth || 1)));
    const cv = document.createElement("canvas");
    cv.width = w; cv.height = h;
    const cx = cv.getContext("2d", { willReadFrequently: true });
    cx.drawImage(img, 0, 0, w, h);
    const d = cx.getImageData(0, 0, w, h).data;
    let solid = 0, light = 0, dark = 0;
    for (let i = 0; i < d.length; i += 4) {
      if (d[i + 3] <= 140) continue;
      const seen = d[i] * 299 + d[i + 1] * 587 + d[i + 2] * 114;
      solid++;
      if (seen > 205000) light++;
      if (seen < 70000) dark++;
    }
    if (!solid || solid >= (d.length / 4) * 0.92) return "";
    return light > solid * 0.55 ? "light" : dark > solid * 0.4 ? "dark" : "";
  } catch (e) { return ""; }
};
// V30 (Ben 2026-12-15): the logos come straight from Jellyfin, another address than this page, and a browser won't
// let a page look at the dots of such a picture unless it was asked for with crossorigin (Jellyfin allows it). Without
// it the check above always failed, so white logos stayed on white plates and looked blank. If a logo ever fails to
// load that way, it is asked for again the plain way so it still shows.
document.addEventListener("error", (e) => {
  const img = e.target;
  if (!(img instanceof HTMLImageElement) || !img.hasAttribute("crossorigin") || !img.closest(".chcard, .sideguide, #pl, .lv-pic")) return;
  const src = img.getAttribute("src");
  img.removeAttribute("crossorigin");
  img.src = src;
}, true);
document.addEventListener("load", (e) => {
  const img = e.target;
  if (!(img instanceof HTMLImageElement) || !img.matches(LOGO_SPOTS)) return;
  if (!logoTones.has(img.src)) logoTones.set(img.src, logoTone(img));
  img.classList.toggle("lightlogo", logoTones.get(img.src) === "light");
  img.classList.toggle("darklogo", logoTones.get(img.src) === "dark");
}, true);
// A picture that can't be had makes room for the channel's logo
document.addEventListener("error", (e) => {
  const img = e.target;
  if (!(img instanceof HTMLImageElement) || !img.matches(".lv-pic img:not(.logo)")) return;
  const src = img.dataset.logo;
  if (!src) return img.remove();
  img.className = "logo";
  img.crossOrigin = "anonymous";
  img.src = src;
}, true);
const chCard = (c) => {
  const p = nowOn(c);
  B.items[c.Id] = c;
  return `<a class="chcard" href="#/watch/${c.Id}" data-id="${esc(c.Id)}"><div class="im">${logo(c) ? `<img class="logo-in" crossorigin="anonymous" src="${logo(c)}" alt="" loading="lazy">` : `<b>${esc(c.Name)}</b>`}</div>
    <div class="cap"><span class="nm">${esc(c.ChannelNumber ? c.ChannelNumber + " · " : "")}${esc(c.Name)}</span><small>${esc(p ? p.Name : "")}</small></div></a>`;
};
B.chCard = chCard;
const minsLeft = (p) => Math.max(0, Math.round((new Date(p.EndDate) - Date.now()) / 60000));
const tvLeft = (p) => { const m = minsLeft(p); return m < 1 ? "ending now" : m < 60 ? `${m} min left` : `${Math.floor(m / 60)} h ${m % 60} min left`; };

// ---------- On now: what goes into each row ----------
// The app makes the same rows in services/LiveRows.kt, so change both (Ben 2026-12-28, "Build it with all four").
const TV_MIN = 60000;
// Channels to leave on without following them; only these offer the sleep timer
const TV_BACKGROUND = ["Relax & Scenery", "Music"];
const tvStart = (p) => Date.parse(p.StartDate), tvEnd = (p) => Date.parse(p.EndDate);
// A channel without a guide plays one thing around the clock
const tvAllDay = (c) => !c._progs.length;
const tvShow = (p) => p.SeriesName || p.Name || "";
// A name two lists can be compared by: "The Nanny (1993)" and "Nanny" are the same
const tvTitleKey = (n) => String(n || "").toLowerCase().replace(/\s*\((19|20)\d\d\)\s*$/, "").replace(/&/g, " and ").replace(/[^\p{L}\p{N}]+/gu, " ").trim().replace(/^the /, "").replace(/ /g, "");
// The guide often doesn't say that something is a movie: a long one on a movie channel is
const tvIsMovie = (p, type) => {
  const long = tvEnd(p) - tvStart(p);
  return long >= 75 * TV_MIN && long <= 300 * TV_MIN && !p.IsSeries && p.IndexNumber == null && (p.IsMovie || type === "Movies" || type === "Westerns");
};
const NEVER_ONE_SHOW = [...TV_BACKGROUND, "News", "Local News", "Movies", "Sports", "Holiday", "Shopping & Faith", "More channels"];
const TV_ROW = 24;
const liveRows = (list, counts, known, now) => {
  const card = (c, p, k) => ({ c, p: p || (tvAllDay(c) ? null : nowOn(c)), k });
  const once = (cards, key) => { const seen = new Set(); return cards.filter((x) => { const k = key(x); return !seen.has(k) && seen.add(k); }); };
  const on = (c) => tvAllDay(c) || !!c._progs.find((p) => tvStart(p) <= now && tvEnd(p) > now);
  const ofTypes = (types) => list.filter((c) => types.includes(c._type)).sort((a, b) => types.indexOf(a._type) - types.indexOf(b._type));
  const long = (kind, title, types) => { const all = ofTypes(types); return { kind, title, cards: all.slice(0, TV_ROW).filter(on).map((c) => card(c)), more: all.length > TV_ROW ? types[0] : "" }; };
  const yours = list.filter((c) => (counts[tvKey(c)] || 0) >= 2).sort((a, b) => counts[tvKey(b)] - counts[tvKey(a)]).slice(0, 12).filter(on).map((c) => card(c));
  // The movie that began last is the one you missed least of; then the ones about to start, soonest first
  const movies = list.flatMap((c) => c._progs.filter((p) => tvStart(p) >= now - 15 * TV_MIN && tvStart(p) <= now + 30 * TV_MIN && tvIsMovie(p, c._type)).map((p) => card(c, p)))
    .sort((a, b) => (tvStart(a.p) > now) - (tvStart(b.p) > now) || Math.abs(tvStart(a.p) - now) - Math.abs(tvStart(b.p) - now));
  const playing = list.filter((c) => !tvAllDay(c) && on(c)).map((c) => card(c));
  const shows = playing.map((x) => Object.assign(x, { k: known[tvTitleKey(tvShow(x.p))] })).filter((x) => x.k).sort((a, b) => tvStart(b.p) - tvStart(a.p));
  const oneShow = playing.filter(({ c, p }) => {
    if (NEVER_ONE_SHOW.includes(c._type)) return false;
    const show = tvTitleKey(tvShow(p)), name = tvTitleKey(c.Name);
    return show === name || (show.length >= 5 && name.includes(show));
  });
  return [
    { kind: "yours", title: "Your channels", cards: yours },
    { kind: "movies", title: "Movies just starting", cards: once(movies, (x) => tvTitleKey(tvShow(x.p))).slice(0, TV_ROW) },
    { kind: "known", title: "Shows you know", cards: once(shows, (x) => x.k.id).slice(0, TV_ROW) },
    long("news", "News right now", ["News"]),
    { kind: "oneshow", title: "One show, all day", cards: once(oneShow, (x) => tvTitleKey(tvShow(x.p))).slice(0, TV_ROW).map((x) => card(x.c, x.p)) },
    long("background", "Something in the background", TV_BACKGROUND),
  ].filter((r) => r.cards.length);
};
// The movies and shows you watched or hearted on Glowfin, by name
const tvKnown = () => B.cached("live-known", 10 * TV_MIN, async () => {
  const ask = (q) => B.get(`/Items?userId=${B.uid()}&Recursive=true&EnableTotalRecordCount=false&${q}`).then((r) => r.Items || []).catch(() => []);
  const [episodes, movies, hearts] = await Promise.all([
    ask("IncludeItemTypes=Episode&IsPlayed=true&SortBy=DatePlayed&SortOrder=Descending&Limit=600&EnableImages=false"),
    ask("IncludeItemTypes=Movie&IsPlayed=true&SortBy=DatePlayed&SortOrder=Descending&Limit=400"),
    ask("IncludeItemTypes=Movie,Series&IsFavorite=true"),
  ]);
  const known = {};
  hearts.forEach((x) => { known[tvTitleKey(x.Name)] = { id: x.Id, watched: false }; });
  movies.forEach((x) => { known[tvTitleKey(x.Name)] = { id: x.Id, watched: true }; });
  episodes.forEach((x) => { if (x.SeriesId) known[tvTitleKey(x.SeriesName)] = { id: x.SeriesId, watched: true }; });
  delete known[""];
  return known;
});
const spoken = (mins) => {
  const h = Math.floor(mins / 60), m = mins % 60, hours = h === 1 ? "1 hour" : `${h} hours`, rest = m === 1 ? "1 minute" : `${m} minutes`;
  return !h ? rest : !m ? hours : `${hours} and ${rest}`;
};
const minsTo = (t) => Math.max(1, Math.ceil((t - Date.now()) / TV_MIN));
// The one useful thing about the card you point at
const liveReason = (kind, { c, p, k }) => {
  if (kind === "movies") {
    const since = Math.floor((Date.now() - tvStart(p)) / TV_MIN);
    return tvStart(p) > Date.now() ? `Starts in ${spoken(minsTo(tvStart(p)))}. Right from the beginning.` : since < 1 ? "Starting right now."
      : `Started ${spoken(since)} ago. ${since <= 7 ? "You’ve hardly missed a thing." : "Easy to catch up."}`;
  }
  if (kind === "known") return `You ${k.watched ? "watched this one" : "gave this one a heart"}. It’s on right now.`;
  if (kind === "news") return "What’s happening right now.";
  if (kind === "oneshow") return "One after the other, all day long.";
  if (kind === "background") return "Nothing to follow. Just leave it on.";
  if (!p) return "On right now, all day long.";
  if (tvEnd(p) <= Date.now()) return "Something new just started.";
  const next = c._progs.find((x) => tvStart(x) >= tvEnd(p)), left = spoken(minsTo(tvEnd(p)));
  return `${left} left.${next ? ` ${tvShow(next) === tvShow(p) ? "Another one" : "The next show"} starts at ${B.clock(new Date(next.StartDate))}.` : ""}`;
};
const tvPic = (p, o) => (p && p.Id && p.ImageTags && p.ImageTags.Primary ? B.img(p.Id, "Primary", Object.assign({ tag: p.ImageTags.Primary }, o)) : "");
// The show's own picture fills one wide spot, the same for every show (Ben 2026-12-28: "Build it", no bars beside it);
// without one it holds the channel's logo. src = an upright cover of a title you know from Glowfin.
const tvPicture = (c, p, src) => {
  const own = src || tvPic(p, { w: 420 }), plain = logo(c, 120);
  return `<span class="lv-pic${src ? " up" : ""}">${own ? `<img src="${esc(own)}" data-logo="${esc(plain)}" alt="" loading="lazy">` : plain ? `<img class="logo" crossorigin="anonymous" src="${esc(plain)}" alt="" loading="lazy">` : ""}</span>`;
};
const tvBar = (p) => `<i class="lv-bar"><b style="width:${Math.round(Math.max(0, Math.min(1, (Date.now() - tvStart(p)) / (tvEnd(p) - tvStart(p)))) * 100)}%"></b></i>`;
const tvLeftWords = (p) => (!p ? "On all day" : tvEnd(p) <= Date.now() ? "Just ended" : tvLeft(p));
const tvLater = (p) => p && tvStart(p) > Date.now();

// ---------- is what's on also on Glowfin? ----------
// Only when the guide names it clearly: the same name, the same year where both say one, and for a show the very
// episode. When in doubt it finds nothing, so a button never plays the wrong thing (the app: services/LiveTitles.kt).
const NEVER_LOOKED_UP = [...TV_BACKGROUND, "News", "Local News", "Sports", "Shopping & Faith"];
const NOT_A_TITLE = ["movie", "movies", "news", "live", "tobeannounced", "tba", "paidprogramming", "infomercial"];
const sameYear = (a, b) => !a || !b || Math.abs(a - b) <= 1;
const pickEpisode = (episodes, called, season, number) => {
  const byNumber = season != null && number != null ? episodes.find((e) => e.ParentIndexNumber === season && e.IndexNumber === number) : null;
  if (!called) return byNumber || null;
  // Two episodes called "Pilot": the numbers say which. A guide that counts differently never plays the wrong one.
  const byName = episodes.filter((e) => tvTitleKey(e.Name) === called);
  return byName.find((e) => e === byNumber) || (byName.length === 1 ? byName[0] : null);
};
B.liveMatch = (c, p) => {
  const name = p ? tvShow(p) : "", key = tvTitleKey(name);
  if (!p || !c._progs || !c._progs.length || key.length < 2 || NEVER_LOOKED_UP.includes(c._type) || NOT_A_TITLE.includes(key)) return Promise.resolve(null);
  const movie = tvIsMovie(p, c._type), year = p.ProductionYear, plain = name.replace(/\s*\((19|20)\d\d\)\s*$/, "").trim();
  return B.cached(`live-match|${key}|${movie}|${year || ""}|${p.ParentIndexNumber || ""}|${p.IndexNumber || ""}|${p.EpisodeTitle || ""}`, 20 * TV_MIN, async () => {
    const r = await B.get(`/Items?userId=${B.uid()}&searchTerm=${enc(plain)}&IncludeItemTypes=${movie ? "Movie" : "Series"}&Recursive=true&Limit=30`);
    const named = (r.Items || []).filter((x) => tvTitleKey(x.Name) === key);
    if (movie) {
      const same = named.filter((x) => sameYear(x.ProductionYear, year));
      if (same.length === 1) return { have: same[0].Id };
      if (same.length > 1) return null;
    } else if (named.length) {
      if (named.length > 1) return null;
      const all = await B.get(`/Shows/${named[0].Id}/Episodes?userId=${B.uid()}`);
      const ep = pickEpisode((all.Items || []).filter((e) => e.LocationType !== "Virtual"), tvTitleKey(p.EpisodeTitle), p.ParentIndexNumber, p.IndexNumber);
      return ep ? { have: ep.Id } : null;
    }
    if (!(await B.seerrMe())) return null;
    const type = movie ? "movie" : "tv", found = (await B.seerr(`/search?query=${enc(plain)}&page=1`)).results || [];
    const asks = found.filter((x) => x.mediaType === type && !x.adult && tvTitleKey(x.title || x.name) === key && sameYear(+(x.releaseDate || x.firstAirDate || "").slice(0, 4), year));
    // A movie with a namesake and no year in the guide: it could be either
    return asks.length && !(movie && !year && asks.length > 1) ? { ask: asks[0].id, type } : null;
  }).catch(() => null);
};
const matchWords = (m) => (m.have ? "Watch from the start" : "Ask for it");
const openMatch = (m) => (m.have ? B.go(`#/play/${m.have}`) : B.askPanel(m.type, m.ask));

// ---------- Live TV's three pages ----------
// Ben 2026-12-28, "Build it with all four": On now, Guide and All channels, the same as on the TV and the phone.
const guideLink = (type) => "#/live?v=guide" + (type ? `&t=${enc(type)}` : "");
B.route(/^\/live(?:\?(.*))?$/, async (m, nav) => {
  // Kids don't get live channels, like the TV and phone app: live programmes have no age ratings
  if (B.me.kids) return B.go("#/home");
  const ask = new URLSearchParams(m[1] || ""), v = ask.get("v") || "", view = v === "all" || v === "edit" ? v : v ? "guide" : "now";
  if (view === "now") { B.lightDoor("Live TV", DOORS.live.color); $("#page .home").classList.add("lvhome"); }
  else B.page().innerHTML = B.top("Live TV", DOORS.live.color) + `<div class="rows" id="rows">${B.spinner("rows")}</div>`;
  B.wireTop();
  let list, prefs;
  try { [list, prefs] = await Promise.all([B.channels(), chPrefs.read()]); }
  catch (e) { if (!B.alive(nav)) return; $("#rows").innerHTML = B.loadFail(e, "The channels didn't load"); return; }
  if (!B.alive(nav)) return;
  const bare = (html) => { const top = $("#doorTop"); if (top) { top.hidden = true; $("#page .hlines")?.remove(); } $("#rows").innerHTML = html; };
  if (!list.length) return bare(B.emptyPage("live", "No channels yet", "Channels show up here once Tower has a channel list.", '<a class="btn" href="#/home">Go to Home</a>', "Add them in Jellyfin's Dashboard, under Live TV."));
  list.forEach((c) => { B.items[c.Id] = c; });
  // The guide is asked for again every 15 minutes; the same channels keep their place
  const fresh = async () => {
    const next = await B.channels().catch(() => null), by = {};
    (next || []).forEach((c) => { by[c.Id] = c; });
    list.forEach((c) => { const n = by[c.Id]; if (n && n !== c) { c._progs = n._progs; c.CurrentProgram = n.CurrentProgram; } });
  };
  const page = { nav, list, prefs, fresh, bare, shown: () => list.filter((c) => !prefs.hidden.includes(c._type)) };
  if (view === "now") return liveNow(page);
  if (view === "guide") return liveGuide(page, ask.get("t") || "");
  return view === "all" ? liveAll(page) : liveEdit(page);
});

// On now: the top says the one useful thing about the card you point at, with its picture on the lines, and only the
// rows under it move. Phones have the same rows and no top.
const liveNow = async ({ nav, prefs, fresh, bare, shown }) => {
  const top = $("#doorTop"), box = $("#rows");
  let known = await Promise.race([tvKnown(), new Promise((r) => setTimeout(r, 2500))]);
  if (!B.alive(nav)) return;
  if (!known) { known = {}; tvKnown().then((k) => { known = k; if (B.alive(nav) && !box.contains(document.activeElement) && !box.matches(":hover")) draw(); }); }
  let cards = {}, lit = "", timer = 0, drawn = "";
  const cardHtml = (kind, x) => {
    const { c, p, k } = x, id = `${kind}|${c.Id}`;
    cards[id] = [kind, x];
    const start = `<a class="lvc ${kind === "movies" || kind === "known" ? "cov" : ""}" href="#/watch/${esc(c.Id)}" data-id="${esc(c.Id)}" data-p="${esc((p && p.Id) || "")}" data-lv="${esc(id)}">`;
    if (kind === "movies") return `${start}${tvPicture(c, p)}<span class="say"><b>${esc(tvShow(p))}</b><small>${tvLater(p) ? "Starts" : "Started"} ${esc(B.clock(new Date(p.StartDate)))}</small><small>Ends ${esc(B.clock(new Date(p.EndDate)))}</small></span></a>`;
    if (kind === "known") return `${start}${tvPicture(c, p, B.img(k.id, "Primary", { h: 320 }))}<span class="say"><b>${esc(tvShow(p))}</b><small>${esc(c.Name)}</small><small>${esc(tvLeftWords(p))}</small></span></a>`;
    return `${start}<small>${esc(p ? c.Name : `channel ${c.ChannelNumber || ""}`)}</small><b>${esc(p ? tvShow(p) : c.Name)}</b><small class="end">${esc(tvLeftWords(p))}</small>${p ? tvBar(p) : ""}</a>`;
  };
  const show = (id) => {
    if (!cards[id] || !top) return;
    const [kind, x] = cards[id], { c, p, k } = x, why = liveReason(kind, x), same = lit === id;
    lit = id;
    const facts = [p && c.Name, `channel ${c.ChannelNumber || ""}`, p && (kind === "movies" ? `ends at ${B.clock(new Date(p.EndDate))}` : kind === "yours" ? "" : tvLeftWords(p))].filter(Boolean).join(" · ");
    $(".info", top).innerHTML = `<div class="dt-name"><div class="t why">${esc(why)}</div></div><div class="youname">${esc(p ? tvShow(p) : c.Name)}</div><div class="meta"><span>${esc(facts)}</span></div><div class="ov">${esc((p && p.Overview) || "")}</div>`;
    if (same) return;
    // A title you know has its own wide picture on Glowfin, sharper than the guide's
    const art = $(".art", top), src = k ? B.img(k.id, "Backdrop", { w: 1280 }) : tvPic(p, { h: 620 });
    art.classList.remove("on");
    if (!src) return B.coverLight(null);
    const img = new Image();
    img.onload = () => {
      if (lit !== id) return;
      art.style.backgroundImage = `url('${src}')`;
      art.style.width = `calc((var(--foot) - var(--htop)) * ${Math.max(0.66, Math.min(1.8, img.naturalWidth / img.naturalHeight)).toFixed(3)})`;
      art.classList.add("on");
      B.coverLight(src);
    };
    img.onerror = () => { if (lit === id) B.coverLight(null); };
    img.src = src;
  };
  const draw = () => {
    const act = document.activeElement, was = act && box.contains(act) && act.dataset.lv, at = {}, down = box.scrollTop;
    $$(".rowx", box).forEach((x) => { at[x.id] = $(".strip", x).scrollLeft; });
    cards = {};
    const rows = liveRows(shown(), prefs.counts, known, Date.now());
    if (!rows.length) return bare(B.emptyPage("live", "Nothing on right now", "Every type is switched off. Edit guide brings them back.", '<a class="btn white" href="#/live?v=edit">Edit guide</a>'));
    const html = rows.map((r) => B.row(r.title, r.cards.map((x) => cardHtml(r.kind, x)).concat(r.more ? `<a class="lvc" href="${esc(guideLink(r.more))}"><b>More</b><small>${esc(typeWords(r.more))} in the guide</small></a>` : []), { id: `lv-${r.kind}` })).join("");
    if (html === drawn) return;
    const first = !drawn;
    box.innerHTML = drawn = html;
    box.scrollTop = down;
    $$(".rowx", box).forEach((x) => { const s = $(".strip", x); s.style.scrollBehavior = "auto"; s.scrollLeft = at[x.id] || 0; s.style.scrollBehavior = ""; });
    const lead = $(".lvc", box), back = was && $$(".lvc", box).find((x) => x.dataset.lv === was);
    if (first || was) B.startOn(back || lead);
    show(back ? was : cards[lit] ? lit : lead.dataset.lv);
  };
  const point = (e) => {
    const card = e.target.closest("#rows .lvc[data-lv]");
    clearTimeout(timer);
    if (card) timer = setTimeout(() => show(card.dataset.lv), 350);
  };
  B.page().addEventListener("mouseover", point); B.page().addEventListener("focusin", point);
  B.onLeave(() => { clearTimeout(timer); B.page().removeEventListener("mouseover", point); B.page().removeEventListener("focusin", point); });
  if (top) B.lockTop(top, box);
  draw();
  // Each minute, but never while you're moving through the cards
  B.every(TV_MIN, async () => { if (document.hidden) return; await fresh(); if (B.alive(nav) && !box.matches(":hover") && !$(".side")) draw(); });
};

// The guide: big rows, what's on now with its picture, and the next two shows beside it. The arrows go on to later
// shows for every channel at once, and what's on now always stays. An upright phone has one card for each channel.
const GUIDE_PART = 24;
const liveGuide = ({ nav, list, prefs, fresh, shown }, type) => {
  const mouse = matchMedia("(hover: hover) and (pointer: fine)").matches, box = $("#rows");
  let shift = 0, asked = "", parts = [], io = null;
  const later = {}, progsOf = (c) => later[c.Id] || c._progs;
  const coming = (c) => progsOf(c).filter((p) => tvStart(p) > Date.now());
  const byKey = {}; list.forEach((c) => { byKey[tvKey(c)] = c; });
  // Your favorites first, then every type. A favorite is under its own type too.
  const lines = () => {
    if (asked) { const q = asked.toLowerCase(); return list.filter((c) => c.Name.toLowerCase().includes(q) || String(c.ChannelNumber || "").startsWith(q) || tvShow(nowOn(c) || {}).toLowerCase().includes(q)).map((c) => ({ c, s: "" })); }
    return [...prefs.favourites.map((k) => byKey[k]).filter(Boolean).map((c) => ({ c, s: "Your favorites" })), ...shown().map((c) => ({ c, s: c._type }))];
  };
  const row = (c) => {
    const p = tvAllDay(c) ? null : nowOn(c), next = coming(c), fav = tvFav(prefs, c), first = next[0];
    const cell = (n) => {
      const x = next[shift + n];
      return x ? `<button class="lv-next" data-id="${esc(c.Id)}" data-p="${esc(x.Id)}"><small>${B.reminded(c, x) ? I("bell") : ""}${esc(B.clock(new Date(x.StartDate)))}</small><span>${esc(tvShow(x))}</span></button>`
        : `<span class="lv-next none"><small>${tvAllDay(c) ? "The same all day" : "Not in the guide yet"}</small></span>`;
    };
    return `<div class="lv-row"><a class="lv-ch" href="#/watch/${esc(c.Id)}" data-id="${esc(c.Id)}"><span>${esc(c.Name)}</span><small>${esc(c.ChannelNumber || "")}${fav ? I("heart") : ""}</small></a>
      <a class="lv-on" href="#/watch/${esc(c.Id)}" data-id="${esc(c.Id)}" data-p="${esc((p && p.Id) || "")}">${tvPicture(c, p)}<span class="say"><small class="lv-name">${esc(c.Name)}${fav ? I("heart") : ""}</small><b>${esc(p ? tvShow(p) : "Live")}</b><small>${esc(tvLeftWords(p))}</small>${p ? tvBar(p) : ""}${first ? `<small class="lv-then">${esc(B.clock(new Date(first.StartDate)))} · ${esc(tvShow(first))}</small>` : ""}</span></a>${cell(0)}${cell(1)}</div>`;
  };
  const fill = (part) => { part.el.innerHTML = part.lines.map((x) => (x.head ? `<h3>${esc(x.s === "Your favorites" ? x.s : typeWords(x.s))}</h3>` : "") + row(x.c)).join(""); part.on = true; };
  const refill = () => parts.filter((p) => p.on).forEach(fill);
  // Later shows than the guide's first three hours, for the channels on the screen
  const askLater = async () => {
    const ids = parts.filter((p) => p.on).flatMap((p) => p.lines.map((x) => x.c)).filter((c) => !tvAllDay(c) && !later[c.Id]).map((c) => c.Id);
    if (!ids.length) return;
    const until = new Date(Date.now() + 12 * 60 * TV_MIN).toISOString(), from = new Date().toISOString();
    const r = await B.get(`/LiveTv/Programs?userId=${B.uid()}&ChannelIds=${[...new Set(ids)].join(",")}&MaxStartDate=${until}&MinEndDate=${from}&Fields=Overview&EnableTotalRecordCount=false&Limit=5000`).catch(() => null);
    if (!r || !B.alive(nav)) return;
    const by = {};
    (r.Items || []).forEach((p) => { (by[p.ChannelId] = by[p.ChannelId] || []).push(p); });
    ids.forEach((id) => { if (by[id]) later[id] = by[id].sort((a, b) => tvStart(a) - tvStart(b)); });
    refill();
  };
  box.innerHTML = `<section class="lv-guide"><div class="lv-heads"><input class="search-in" id="chSearch" placeholder="Find a channel" aria-label="Find a channel or a show"><b class="now">On now</b><b id="lvA"></b><b id="lvB"></b><span class="lv-move"><button class="circle" data-move="-1" title="Earlier shows">${I("left")}</button><button class="circle" data-move="1" title="Later shows">${I("right")}</button></span></div><div id="lvList"></div></section>${mouse ? '<div class="lv-story" id="lvStory"></div>' : ""}`;
  const heads = () => {
    const name = (n) => (n === 0 ? "Next" : n === 1 ? "After that" : "Later");
    $("#lvA").textContent = name(shift); $("#lvB").textContent = name(shift + 1);
    $('[data-move="-1"]').disabled = !shift; $('[data-move="1"]').disabled = shift > 20;
  };
  // Every channel has its place from the start (so a type far down opens right there), but only the ones near the
  // screen are drawn
  const build = () => {
    if (io) io.disconnect();
    const all = lines();
    all.forEach((x, i) => { x.head = x.s && (!i || all[i - 1].s !== x.s); });
    const wrap = $("#lvList");
    if (!all.length) { parts = []; wrap.innerHTML = `<div class="empty lt-none">${asked ? `No channel or show called “${esc(asked)}” right now.` : "Every type is switched off. All channels, then Edit guide, brings them back."}</div>`; return; }
    wrap.innerHTML = "";
    parts = [];
    for (let i = 0; i < all.length; i += GUIDE_PART) {
      const some = all.slice(i, i + GUIDE_PART), el = document.createElement("div");
      el.className = "lv-part";
      el.style.cssText = `--n:${some.length};--k:${some.filter((x) => x.head).length}`;
      wrap.appendChild(el);
      parts.push({ el, lines: some, on: false });
    }
    if (!window.IntersectionObserver) return parts.forEach(fill);
    io = new IntersectionObserver((es) => {
      es.forEach((e) => { const p = parts.find((x) => x.el === e.target); if (!p) return; if (e.isIntersecting && !p.on) fill(p); else if (!e.isIntersecting && p.on && !p.el.contains(document.activeElement)) { p.el.innerHTML = ""; p.on = false; } });
      if (shift > 1) askLater();
    }, { rootMargin: "900px" });
    parts.forEach((p) => io.observe(p.el));
  };
  B.onLeave(() => { if (io) io.disconnect(); });
  // The names of the columns stay right under the words along the top
  const place = () => { const words = $("#page > .ptabs"); if (words && $(".lv-guide")) $(".lv-guide").style.setProperty("--words", words.offsetHeight + "px"); };
  place(); addEventListener("resize", place); B.onLeave(() => removeEventListener("resize", place));
  heads(); build();
  const part = type && parts.find((p) => p.lines.some((x) => x.head && x.s === type));
  if (part) {
    fill(part);
    const head = $$("h3", part.el).find((h) => h.textContent === typeWords(type));
    if (head) scrollTo({ top: Math.max(0, scrollY + head.getBoundingClientRect().top - $(".lv-heads").getBoundingClientRect().bottom), behavior: "instant" });
  } else if (parts[0] && !parts[0].on) fill(parts[0]);
  // The line along the bottom: the story of what's on, or what a click on a later show does
  const story = (e) => {
    const el = e.target.closest(".lv-row [data-id]"), box2 = $("#lvStory");
    if (!el || !box2) return;
    const c = B.items[el.dataset.id], p = c && progsOf(c).find((x) => x.Id === el.dataset.p);
    box2.textContent = !c ? "" : tvLater(p) ? `${B.reminded(c, p) ? "Glowfin reminds you a minute before it starts." : `Starts in ${spoken(minsTo(tvStart(p)))}. Click and Glowfin can remind you.`}${p.Overview ? ` ${p.Overview}` : ""}`
      : ((nowOn(c) || {}).Overview || `Click to watch ${c.Name}. Right-click for more.`);
  };
  if (mouse) { $("#lvList").addEventListener("mouseover", story); $("#lvList").addEventListener("focusin", story); }
  // After a favorite or a reminder: the marks change in place, and the page stays where you are
  B.liveRefresh = async () => {
    const was = prefs.favourites.join();
    Object.assign(prefs, await chPrefs.read().catch(() => prefs));
    if (!B.alive(nav)) return;
    if (was === prefs.favourites.join()) return refill();
    const at = scrollY, more = (prefs.favourites.length - was.split(",").filter(Boolean).length);
    build();
    const one = $(".lv-row");
    scrollTo({ top: at > 200 && one ? at + more * (one.offsetHeight + 8) : at, behavior: "instant" });
  };
  B.onLeave(() => { B.liveRefresh = null; });
  B.every(TV_MIN, async () => {
    if (document.hidden) return;
    await fresh();
    if (B.alive(nav) && !$(".side") && !$("#lvList").contains(document.activeElement)) refill();
  });
  $("#chSearch").oninput = (e) => { asked = e.target.value.trim(); build(); };
  box.addEventListener("click", (e) => {
    const move = e.target.closest("[data-move]"), next = e.target.closest("button.lv-next");
    if (move) { shift = Math.max(0, shift + +move.dataset.move); heads(); refill(); if (shift > 1) askLater(); return; }
    if (!next) return;
    const c = B.items[next.dataset.id], p = progsOf(c).find((x) => x.Id === next.dataset.p);
    if (p) B.programMenu(c, p);
  });
};

// All channels: every type with how many channels it has; it opens the guide there. Edit guide is at the end.
const liveAll = ({ shown }) => {
  const counts = new Map();
  shown().forEach((c) => counts.set(c._type, (counts.get(c._type) || 0) + 1));
  // Channels with a number that fits no type come last, not first
  const types = [...counts].sort((a, b) => (a[0] === "More channels") - (b[0] === "More channels"));
  $("#rows").innerHTML = `<section class="lv-all"><h2>${shown().length.toLocaleString("en-US")} channels, all in English</h2><div class="lv-types">${types.map(([t, n]) => `<a class="lvc" href="${esc(guideLink(t))}"><b>${esc(typeWords(t))}</b><small>${n}</small></a>`).join("")}<a class="lvc" href="#/live?v=edit"><b>Edit guide</b><small>Hide some types</small></a></div></section>`;
};
const liveEdit = ({ list, prefs }) => {
  const types = [...new Set(list.map((c) => c._type))].sort((a, b) => (a === "More channels") - (b === "More channels")), off = (t) => prefs.hidden.includes(t);
  $("#rows").innerHTML = `<section class="rowx lg-edit"><p class="dim">Switch off the types you never watch. They leave Live TV, and you skip them when you change channels.</p><div class="lt-types">${types.map((x) => `<button class="opt ${off(x) ? "" : "on"}" data-t="${esc(x)}">${esc(typeWords(x))}<small>${off(x) ? "Off" : "On"}</small></button>`).join("")}</div></section>`;
  $("#rows").addEventListener("click", async (e) => {
    const b = e.target.closest(".lt-types [data-t]"); if (!b) return;
    const t = b.dataset.t;
    prefs.hidden = off(t) ? prefs.hidden.filter((x) => x !== t) : [...prefs.hidden, t];
    b.classList.toggle("on", !off(t)); $("small", b).textContent = off(t) ? "Off" : "On";
    await chPrefs.save(prefs).catch(() => B.toast("That didn't save. Try again."));
  });
};

B.toggleFav = async (c, prefs) => {
  prefs = prefs || (await chPrefs.read());
  const k = tvKey(c), i = prefs.favourites.indexOf(k);
  if (i >= 0) prefs.favourites.splice(i, 1); else prefs.favourites.push(k);
  await chPrefs.save(prefs);
  B.toast(i >= 0 ? `${c.Name} is no longer a favorite.` : `${c.Name} added to your favorites.`);
  return prefs;
};
// Hold (or right-click) a channel or a show: its story and everything you can do with it. Watch from the start and Ask
// for it only show when Glowfin is sure what's on. What's coming up is under it, each show with a reminder (full check
// 7D: on a phone there was no way to star a channel or see past the next show).
const tvSoonRow = (c, p, i) => `<button class="opt lt-soon${B.reminded(c, p) ? " on" : ""}" data-soon="${i}">${I("bell")}<span>${esc(tvShow(p))}<small>${esc(B.clock(new Date(p.StartDate)))}</small></span></button>`;
B.programMenu = async (c, p) => {
  const prefs = await chPrefs.read().catch(() => null), fav = prefs && tvFav(prefs, c), next = tvLater(p), on = next && B.reminded(c, p);
  const soon = next ? [] : (c._progs || []).filter(tvLater).slice(0, 6), guide = p && c._progs && c._progs.length;
  const opt = (a, icon, words) => `<button class="opt" data-a="${a}">${I(icon)} ${esc(words)}</button>`;
  const favorite = prefs ? opt("fav", "star", fav ? "Remove from favorites" : "Add to favorites") : "";
  const panel = B.side(`<h3>${esc(guide ? tvShow(p) : c.Name)}</h3><p class="dim">${esc([guide && c.Name, c.ChannelNumber && `channel ${c.ChannelNumber}`, guide && `${B.clock(new Date(p.StartDate))} to ${B.clock(new Date(p.EndDate))}`].filter(Boolean).join(" · "))}</p>${p && p.Overview ? `<p>${esc(p.Overview)}</p>` : ""}
    ${next ? opt("remind", "bell", on ? "Cancel the reminder" : "Remind me") : opt("watch", "play", "Watch live")}<span id="lvMatch"></span>${next ? opt("watch", "play", "Watch this channel now") : ""}${favorite}
    ${soon.length ? `<h4>Coming up</h4><p class="dim lt-tip">Pick a show and we'll remind you a minute before it starts.</p>${soon.map((x, i) => tvSoonRow(c, x, i)).join("")}` : ""}`);
  let match = null;
  if (guide) B.liveMatch(c, p).then((m) => { const spot = $("#lvMatch", panel); if (m && spot) { match = m; spot.outerHTML = opt("match", m.have ? "restart" : "plus", matchWords(m)); } });
  panel.addEventListener("click", async (e) => {
    const b = e.target.closest("[data-a],[data-soon]"); if (!b) return;
    if (b.dataset.soon) { b.classList.toggle("on", B.remind(c, soon[+b.dataset.soon])); if (B.liveRefresh) B.liveRefresh(); return; }
    B.closeAll();
    if (b.dataset.a === "watch") return B.go(`#/watch/${c.Id}`);
    if (b.dataset.a === "match") return openMatch(match);
    if (b.dataset.a === "fav") await B.toggleFav(c, prefs).catch(() => B.toast("That didn't save. Try again."));
    if (b.dataset.a === "remind") B.remind(c, p);
    if (B.liveRefresh) B.liveRefresh();
  });
};
// (from Search a channel comes without its guide)
B.channelMenu = async (c, programId) => {
  if (!(c._progs || []).length) { const l = await B.channels().catch(() => []); c = l.find((x) => x.Id === c.Id) || c; }
  return B.programMenu(c, (programId && (c._progs || []).find((x) => x.Id === programId)) || nowOn(c));
};
// "Orbit starts in 0:45" corner note, a minute early, anywhere in Glowfin while it's open. Kept in this browser, so a
// reload or a new tab doesn't lose it (full check 7E).
const REMIND_KEPT = "gf.tvreminders";
const tvReminders = () => { try { return JSON.parse(localStorage.getItem(REMIND_KEPT) || "[]").filter((r) => r.s > Date.now() - 60000); } catch (e) { return []; } };
const tvRemindSave = (l) => { try { localStorage.setItem(REMIND_KEPT, JSON.stringify(l)); } catch (e) {} };
const tvSame = (r, c, p) => r.c === c.Id && r.s === new Date(p.StartDate).getTime();
B.reminded = (c, p) => !!(p && p.StartDate) && tvReminders().some((r) => tvSame(r, c, p));
// Turns a reminder on or off; true when it's on
B.remind = (c, p) => {
  const l = tvReminders(), had = l.some((r) => tvSame(r, c, p));
  tvRemindSave(had ? l.filter((r) => !tvSame(r, c, p)) : [...l, { c: c.Id, n: c.Name, p: p.Name, s: new Date(p.StartDate).getTime(), u: B.uid() }]);
  B.toast(had ? `No reminder for ${p.Name} any more.` : `We'll remind you a minute before ${p.Name} starts, while Glowfin is open.`);
  return !had;
};
setInterval(() => {
  if (!B.me || B.me.kids) return;
  const l = tvReminders(), due = l.find((r) => r.u === B.uid() && r.s - Date.now() <= 60000);
  if (!due) return;
  tvRemindSave(l.filter((r) => r !== due));
  if (location.hash === `#/watch/${due.c}`) return; // already on that channel
  $$(".lt-remind").forEach((x) => x.remove());
  const n = document.createElement("div");
  n.className = "modal lt-remind";
  n.innerHTML = `<h3>${esc(due.p)} ${due.s > Date.now() ? "starts soon" : "just started"}</h3><p>On ${esc(due.n)} at ${esc(B.clock(new Date(due.s)))}</p><div class="acts"><a class="btn white" href="#/watch/${esc(due.c)}">Go to channel</a><button class="btn" data-x>Not now</button></div>`;
  n.onclick = (e) => { if (e.target.closest("[data-x],a")) n.remove(); };
  document.body.appendChild(n);
  B.keepClear(n, "bottom", true);
}, 5000);

// The sleep timer: 30, 60 or 90 minutes. A card a minute before, so whoever is still awake can keep it on.
let tvSleep = null;
const sleepCheck = (changed) => {
  if (!tvSleep) return;
  if (tvSleep.at <= Date.now()) { tvSleep = null; $$(".lt-remind.sleep").forEach((n) => n.remove()); return B.go("#/live"); }
  if (tvSleep.asked || tvSleep.at - Date.now() > TV_MIN) return;
  tvSleep.asked = true;
  const n = document.createElement("div");
  n.className = "modal lt-remind sleep";
  n.innerHTML = '<h3>Turning off in 1 minute</h3><p>The sleep timer is almost up.</p><div class="acts"><button class="btn white">Keep it on</button></div>';
  $("button", n).onclick = () => { tvSleep = null; n.remove(); changed(); };
  (document.fullscreenElement || document.body).appendChild(n);
  B.keepClear(n, "bottom", true);
};

// ---------- watching a channel ----------
B.route(/^\/watch\/([\w-]+)/, async (m, nav) => {
  if (B.me.kids) return B.go("#/home");
  // Starting a movie, show, channel or game stops the music
  if (B.music) B.music.stop();
  if (B.kept) B.dropKept(); // a video still playing in the pop-out window stops
  let list, prefs;
  try { [list, prefs] = await Promise.all([B.channels(), chPrefs.read().catch(() => null)]); }
  catch (e) { if (B.alive(nav)) B.page().innerHTML = B.top("Live TV", DOORS.live.color) + `<div class="rows">${B.loadFail(e, "The channels didn't load")}</div>`; return; }
  // Favourites that couldn't be read are never saved over
  const canSave = !!prefs;
  prefs = prefs || { favourites: [], recent: [], hidden: [], counts: {} };
  if (!B.alive(nav)) return;
  const hidden = new Set(prefs.hidden);
  const usable = list.filter((c) => !hidden.has(c._type) || c.Id === m[1]);
  const c = list.find((x) => x.Id === m[1]);
  if (!c) return B.go("#/live");
  B.lastPlayed = { id: c.Id, title: c.Name };
  // Recently watched (10)
  prefs.recent = [tvKey(c), ...prefs.recent.filter((k) => k !== tvKey(c))].slice(0, 10);
  if (canSave) chPrefs.save(prefs).catch(() => {});
  // The channel you were on before this one
  const before = prefs.recent.slice(1).map((k) => list.find((x) => tvKey(x) === k)).find(Boolean);
  if (canSave) { const counts = setTimeout(() => chPrefs.counted(tvKey(c)).catch(() => {}), 2 * TV_MIN); B.onLeave(() => clearTimeout(counts)); }
  // The same bar as movies and episodes (full check 7B): Play in the middle, the show and what's next on the left, the
  // rest on the right. Where a movie has its times, this has when the show started and when it ends.
  B.page().innerHTML = `<div class="player ui lt-player" id="pl"><video id="v" playsinline autoplay></video><div class="shadeT"></div><div class="shadeB"></div><div class="center-msg" id="msg"></div>
    <div class="topline"><button class="pbtn" id="pBack" title="Back">${I("left")}</button>
      ${logo(c, 160) ? `<img class="chlogo" crossorigin="anonymous" src="${logo(c, 160)}" alt="">` : ""}
      <div><div class="tt">${esc([c.ChannelNumber, c.Name].filter(Boolean).join("  "))}</div><div class="rating" id="bTop"></div></div></div>
    <div class="controls p1 p4" id="banner">
      <div class="lv-extras" id="lvExtras"></div>
      <div class="srow"><span id="pTime"></span><div class="bar"><div class="track"><b id="bFill" style="width:100%"></b></div></div><span id="pLeft"></span></div>
      <div class="row2 p1row sp1">
        <div class="p1l"><span class="tt" id="bName"></span><span class="st" id="bNext"></span></div>
        <div class="p1c">
          <button class="pbtn lab" id="pDown" title="Channel down (down arrow)">${I("prev")}</button>
          <button class="pbtn lab play" id="pPause" title="Pause (space)">${I("pause")}</button>
          <button class="pbtn lab" id="pUp" title="Channel up (up arrow)">${I("next")}</button>
        </div>
        <div class="p1r">
          <button class="livepill" id="pLive" title="You're watching live">LIVE</button>
          <button class="pbtn lab" id="pGuide" title="Guide (left arrow)">${I("list")}</button>
          <button class="pbtn lab" id="pStar">${I("star")}</button>
          <span class="vlab">${B.volume("pVol")}</span>
          <button class="pbtn lab" id="pGear" title="Settings and Something wrong?">${I("gear")}</button>
          <span class="extra"><button class="pbtn" id="pFull" title="Full screen (double-click)">${I("full")}</button></span>
        </div>
      </div></div></div>`;
  const pl = $("#pl"), v = $("#v");
  B.wireVolume($("#pVol").parentNode, v, "volume");
  const msg = (t) => { $("#msg").innerHTML = t ? `<div><div class="spin"></div><div>${esc(t)}</div></div>` : ""; };
  // A channel that can't play says so and offers a way on (it was a circle that spun for ever)
  const nogo = (t) => {
    const m = $("#msg"); if (!m || !B.alive(nav)) return;
    clearTimeout(slow);
    if ($("#pLive")) $("#pLive").hidden = true;
    m.innerHTML = `<div class="nogo"><div class="t">${esc(t)}</div><div class="row"><button class="btn white" data-again>Try again</button><button class="btn" data-next>Next channel</button><button class="btn" data-leave>Back</button></div></div>`;
    m.onclick = (e) => {
      if (e.target.closest("[data-again]")) B.go(`#/watch/${c.Id}`, { replace: true });
      else if (e.target.closest("[data-next]")) zap(1);
      else if (e.target.closest("[data-leave]")) B.go("#/live");
    };
    $("[data-again]", m).focus();
    poke();
  };
  const BROKEN = "This channel isn't working right now.";
  const placeCorner = () => { const ctl = $("#banner"); if (ctl) document.documentElement.style.setProperty("--pctl", `${ctl.offsetHeight + 26}px`); };
  const paint = () => {
    const p = nowOn(c), next = c._progs.find((x) => new Date(x.StartDate) > Date.now());
    const known = p && c._progs.length;
    $("#bName").textContent = p ? p.Name : "Live";
    $("#bNext").textContent = next ? `Next: ${next.Name}` : "";
    $("#bTop").textContent = known ? tvLeft(p) : "";
    pl.classList.toggle("noguide", !known);
    if (known) {
      const start = new Date(p.StartDate), end = new Date(p.EndDate);
      $("#pTime").textContent = B.clock(start); $("#pLeft").textContent = B.clock(end);
      $("#bFill").style.width = Math.max(0, Math.min(100, ((Date.now() - start) / Math.max(1, end - start)) * 100)) + "%";
    }
    placeCorner();
  };
  const starred = () => { const on = tvFav(prefs, c), b = $("#pStar"); b.classList.toggle("on", on); b.title = `${on ? "Remove from favorites" : "Add to favorites"} (F)`; };
  // Watch from the start (or Ask for it), Back to the last channel, and the sleep timer on fireplace, rain and music
  // channels (Ben 2026-12-28, "Build it with all four")
  let match = null, matchFor = "";
  const extras = () => {
    const box = $("#lvExtras"); if (!box) return;
    const b = (a, icon, words) => `<button class="btn small" data-x="${a}">${I(icon)} ${esc(words)}</button>`;
    box.innerHTML = (match ? b("match", match.have ? "restart" : "plus", match.have ? "Watch from the start, no ads" : "Ask for it") : "") + (before ? b("back", "swap", `Back to ${before.Name}`) : "")
      + (tvSleep || TV_BACKGROUND.includes(c._type) ? b("sleep", "moon", tvSleep ? `Turns off at ${B.clock(new Date(tvSleep.at))}` : "Sleep timer") : "");
  };
  const findMatch = () => {
    const p = nowOn(c), id = (p && p.Id) || "";
    if (matchFor === id) return;
    matchFor = id; match = null;
    if (p) B.liveMatch(c, p).then((m) => { if (m && matchFor === id && B.alive(nav)) { match = m; extras(); } });
  };
  $("#lvExtras").onclick = (e) => {
    const x = e.target.closest("[data-x]"); if (!x) return;
    if (x.dataset.x === "match") return openMatch(match);
    if (x.dataset.x === "back") return B.go(`#/watch/${before.Id}`);
    const next = ((tvSleep && tvSleep.mins) || 0) + 30;
    $$(".lt-remind.sleep").forEach((n) => n.remove());
    tvSleep = next > 90 ? null : { mins: next, at: Date.now() + next * TV_MIN };
    extras();
  };
  B.every(5000, () => sleepCheck(extras));
  // It stays on while you change channel, and goes when you leave Live TV
  B.onLeave(() => setTimeout(() => { if (!/^#\/watch\//.test(location.hash)) { tvSleep = null; $$(".lt-remind.sleep").forEach((n) => n.remove()); } }, 0));
  let hls = null, uiTimer, info = null, finger = false;
  const mouseHover = matchMedia("(hover: hover) and (pointer: fine)").matches;
  // The buttons go away after 1 second, like in a movie (Ben 2026-12-09). They wait while paused, while a menu is open or
  // while the mouse rests on them. A new channel shows what's on for 5 seconds, like the TV app.
  const poke = (ms) => {
    pl.classList.add("ui");
    clearTimeout(uiTimer);
    const tick = () => {
      if (v.paused || $(".sideguide") || $(".player .panel") || $(".player .nogo") || (mouseHover && pl.querySelector(".controls:hover"))) uiTimer = setTimeout(tick, 1000);
      else pl.classList.remove("ui");
    };
    uiTimer = setTimeout(tick, typeof ms === "number" ? ms : 1000);
  };
  const closeMenus = () => { const open = $(".player .panel, .player .sideguide"); if (open) open.remove(); return !!open; };
  pl.addEventListener("pointerdown", (e) => { finger = e.pointerType === "touch"; }, true);
  pl.addEventListener("mousemove", () => { if (!finger) poke(); });
  // One tap (or click) on the picture shows or hides the buttons; beside an open menu it only closes the menu
  pl.addEventListener("click", (e) => {
    const used = e.detail > 0 && e.target.closest(".controls button");
    if (used && document.activeElement === used) used.blur();
    if (e.target !== v && !e.target.classList.contains("center-msg")) { if (!e.target.closest(".sideguide, .panel")) poke(); return; }
    if (closeMenus() || !finger) return poke();
    if (pl.classList.contains("ui") && !v.paused) { clearTimeout(uiTimer); pl.classList.remove("ui"); } else poke(3000);
  });
  if (window.ResizeObserver) { const ro = new ResizeObserver(placeCorner); ro.observe($("#banner")); B.onLeave(() => ro.disconnect()); }
  const slow = setTimeout(() => { if (B.alive(nav) && v.readyState < 2) nogo("This channel is taking too long."); }, 40000);
  B.onLeave(() => { clearTimeout(slow); clearTimeout(uiTimer); });
  msg("Tuning in…");
  const tryUrl = (url, onFail) => {
    if (hls) { hls.destroy(); hls = null; }
    if (window.Hls && Hls.isSupported()) {
      // Jellyfin leaves the sign-in off a channel's pieces, so Tower turned every one of them away
      hls = new Hls({ liveSyncDurationCount: 3, xhrSetup: (xhr, u) => {
        if (!u.startsWith(new URL("api/web/stream/", location.href).href)) return;
        xhr.open("GET", u, true); xhr.setRequestHeader("X-Benflix-Token", B.me.token);
      } });
      hls.loadSource(url); hls.attachMedia(v);
      hls.on(Hls.Events.ERROR, (e, d) => { if (d.fatal) { if (onFail) { const f = onFail; onFail = null; f(); } else nogo(BROKEN); } });
    } else { v.src = url; v.onerror = () => { if (onFail) { const f = onFail; onFail = null; f(); } else nogo(BROKEN); }; }
    v.play().catch(() => {});
  };
  // (not waited for: Back and the guide work while a slow channel is still being asked for)
  const closeStream = () => {
    const src = info && (info.MediaSources || [])[0];
    if (src && src.LiveStreamId) B.jf("POST", `/LiveStreams/Close?liveStreamId=${enc(src.LiveStreamId)}`).catch(() => {});
    if (info) B.jf("DELETE", `/Videos/ActiveEncodings?deviceId=${enc("benflix-web-" + B.me.device)}&playSessionId=${enc(info.PlaySessionId || "")}`).catch(() => {});
  };
  const tune = async () => { try {
    info = await B.jf("POST", `/Items/${c.Id}/PlaybackInfo?userId=${B.uid()}`, { DeviceProfile: B.deviceProfile(20000000), AutoOpenLiveStream: true, EnableDirectPlay: true, EnableDirectStream: true, EnableTranscoding: true });
    if (!B.alive(nav)) return closeStream();
    const src = (info.MediaSources || [])[0] || {};
    const viaJellyfin = () => {
      if (src.TranscodingUrl) tryUrl("api/web/stream" + src.TranscodingUrl + (src.TranscodingUrl.includes("api_key") ? "" : `&api_key=${enc(B.me.token)}`));
      else nogo(BROKEN);
    };
    // The channel's own stream first (quick, like the TV app), then through Jellyfin if the browser can't reach it
    // Tower's own channel address (it picks a copy of the channel that plays right now): asked from this page's
    // own address, so it works at home and away. If that copy won't play, the next one, then through Jellyfin
    const tower = (src.Path || "").match(/\/livetv\/play\/[a-z0-9]+\.m3u8/);
    if (tower) tryUrl(tower[0].slice(1), () => tryUrl(tower[0].slice(1) + "?skip=1", viaJellyfin));
    else if (src.Path && /^https?:\/\/.*\.m3u8/i.test(src.Path) && location.protocol === "http:") tryUrl(src.Path, viaJellyfin);
    else viaJellyfin();
  } catch (e) { nogo(B.say(e)); } };
  tune();
  v.addEventListener("playing", () => { clearTimeout(slow); msg(""); });
  paint(); starred(); extras(); findMatch(); poke(5000);
  B.every(30000, () => { paint(); extras(); findMatch(); });
  const zap = (dir) => {
    const i = usable.findIndex((x) => x.Id === c.Id);
    const n = usable[(i + dir + usable.length) % usable.length];
    if (n) B.go(`#/watch/${n.Id}`);
  };
  // The side guide: a heading with Close (on a phone it covered the whole screen with no way out), a box to find a
  // channel, then every channel with what's on
  const guide = () => {
    if ($(".sideguide")) return $(".sideguide")?.remove();
    const old = $(".player .panel"); if (old) old.remove();
    const g = document.createElement("div");
    g.className = "sideguide";
    g.innerHTML = `<div class="sg-top"><b>Guide</b><button class="circle" data-x title="Close">${I("x")}</button><input class="search-in" placeholder="Find a channel" aria-label="Find a channel or a show"></div><div class="sg-list"></div>`;
    const draw = (q) => {
      const l = usable.filter((x) => !q || (x.Name || "").toLowerCase().includes(q) || String(x.ChannelNumber || "").startsWith(q) || ((nowOn(x) || {}).Name || "").toLowerCase().includes(q));
      $(".sg-list", g).innerHTML = l.map((x) => { const p = nowOn(x); return `<button data-go="${esc(x.Id)}" class="${x.Id === c.Id ? "on" : ""}">${logo(x, 100) ? `<img crossorigin="anonymous" src="${logo(x, 100)}" alt="" loading="lazy">` : `<i class="sg-nologo"></i>`}<span><b>${esc([x.ChannelNumber, x.Name].filter(Boolean).join(" "))}${tvFav(prefs, x) ? ` <i class="star">★</i>` : ""}</b><small>${x.Id === c.Id ? "Playing now" : esc(p ? (x._progs.length ? `${p.Name} · ${tvLeft(p)}` : p.Name) : "")}</small></span></button>`; }).join("")
        || `<p class="dim">No channel or show called “${esc(q)}”.</p>`;
    };
    draw("");
    pl.appendChild(g);
    pl.classList.add("ui");
    $("input", g).oninput = (e) => { draw(e.target.value.trim().toLowerCase()); $(".sg-list", g).scrollTop = 0; };
    g.onclick = (e) => {
      if (e.target.closest("[data-x]")) { g.remove(); return poke(); }
      const b = e.target.closest("[data-go]"); if (!b) return;
      if (b.dataset.go === c.Id) { g.remove(); return poke(); }
      B.go(`#/watch/${b.dataset.go}`);
    };
    const cur = $(".sg-list .on", g); if (cur) { cur.scrollIntoView({ block: "center" }); cur.focus({ preventScroll: true }); }
  };
  const full = () => B.fullScreen(v);
  // Pause live TV: it picks up where you left off (as far back as the channel keeps), like the TV app
  const pause = () => {
    if (v.paused) v.play().catch(() => {}); else v.pause();
    poke();
  };
  const paused = () => { const b = $("#pPause"); if (!b) return; b.innerHTML = I(v.paused ? "play" : "pause"); b.title = v.paused ? "Play (space)" : "Pause (space)"; };
  v.addEventListener("pause", paused); v.addEventListener("play", paused);
  // The red LIVE turns into "Go to live" once you're behind (after a pause)
  const edge = () => (v.seekable && v.seekable.length ? v.seekable.end(v.seekable.length - 1) : 0);
  B.every(1000, () => {
    const b = $("#pLive"); if (!b) return;
    const behind = v.readyState >= 2 && (hls && hls.liveSyncPosition ? hls.liveSyncPosition - v.currentTime > 15 : edge() - v.currentTime > 45);
    if (behind === b.classList.contains("behind")) return;
    b.classList.toggle("behind", behind); b.textContent = behind ? "Go to live" : "LIVE"; b.title = behind ? "Jump to what's on right now" : "You're watching live";
  });
  $("#pPause").onclick = pause;
  // The same settings panel as the movie player, with Live TV's own Something wrong? list
  const openPanel = () => {
    if ($(".player .panel")) return $(".player .panel")?.remove();
    if ($(".sideguide")) $(".sideguide")?.remove();
    const p = document.createElement("div");
    p.className = "panel";
    p.innerHTML = `<button class="circle" style="float:right" data-x>${I("x")}</button><h3 style="margin:4px 0 0">Settings</h3>
      <p class="dim" style="font-size:13px;margin:2px 0 0">${esc(c.Name)}</p>
      <h4>Something wrong?</h4>
      <button class="opt" data-nosound>${I("flag")} No sound<small>Tunes in again</small></button>
      <button class="opt" data-stutter>${I("flag")} Picture stutters<small>Tunes in again</small></button>
      <button class="opt" data-broken>${I("flag")} This channel is broken<small>Tower swaps it tonight</small></button>
      <button class="opt" data-report>${I("flag")} Something else, tell Ben<small>He gets a note</small></button>
      ${mouseHover ? `<h4>Keys</h4><p class="dim">Up and Down change the channel. Left opens the guide, Right goes back to the last channel. Type a number to jump to it. Space pauses, F makes it a favorite.</p>` : ""}`;
    pl.appendChild(p);
    pl.classList.add("ui");
    p.onclick = (e) => {
      if (e.target.closest("[data-x]")) return p.remove();
      if (e.target.closest("[data-nosound],[data-stutter]")) { p.remove(); B.toast("Tuning in again…"); return B.go(`#/watch/${c.Id}`, { replace: true }); }
      if (e.target.closest("[data-broken]")) { p.remove(); return broken(); }
      if (e.target.closest("[data-report]")) { p.remove(); return B.report(B.lastPlayed); }
    };
  };
  $("#pGear").onclick = openPanel;
  $("#pLive").onclick = () => { try { const e = hls && hls.liveSyncPosition ? hls.liveSyncPosition : edge(); if (e) v.currentTime = e; } catch (e) {} v.play().catch(() => {}); };
  $("#pUp").onclick = () => zap(1);
  $("#pDown").onclick = () => zap(-1);
  v.addEventListener("dblclick", () => full());
  // "This channel is broken": tells Tower, whose nightly channel check swaps it for a working one
  const broken = async () => {
    if (!(await B.ask("Is this channel broken?", `Tower's nightly channel check will swap ${c.Name} for a working copy.`, "Yes, it's broken", "Cancel"))) return;
    const src = info && (info.MediaSources || [])[0];
    B.busy(null, async () => (await B.call("POST", "api/livetv/broken", { name: c.Name, number: String(c.ChannelNumber || ""), url: (src && /^https?:/.test(src.Path || "") && src.Path) || "" })).message || "Thanks! Tonight's check swaps it.");
  };
  $("#pGuide").onclick = guide;
  $("#pFull").onclick = full;
  $("#pBack").onclick = () => B.go("#/live");
  $("#pStar").onclick = async () => { await B.toggleFav(c, prefs).catch(() => B.toast("That didn't save. Try again.")); starred(); };
  let digits = "", digitTimer;
  const keys = (e) => {
    if ($(".shade")) return;
    const g = $(".sideguide");
    if (g && (e.key === "ArrowUp" || e.key === "ArrowDown")) {
      // In the open guide the arrows walk the list (they changed the channel behind it)
      e.preventDefault();
      const l = $$(".sg-list button", g), at = l.indexOf(document.activeElement), n = l[at < 0 ? 0 : at + (e.key === "ArrowDown" ? 1 : -1)];
      if (n) n.focus(); else if (e.key === "ArrowUp") $("input", g).focus();
      return;
    }
    if (e.key === "Escape" && closeMenus()) return poke();
    if (e.target.tagName === "INPUT") return;
    if (e.key === "ArrowUp") { e.preventDefault(); zap(1); }
    else if (e.key === "ArrowDown") { e.preventDefault(); zap(-1); }
    else if (e.key === "ArrowLeft") guide();
    else if (e.key === "ArrowRight") { if (before) B.go(`#/watch/${before.Id}`); }
    else if (e.key === "f") $("#pStar").click();
    else if (e.key === " ") { e.preventDefault(); pause(); }
    else if (e.key === "Escape") { if (!document.fullscreenElement) B.go("#/live"); }
    else if (/^\d$/.test(e.key)) {
      digits += e.key; B.toast("Channel " + digits);
      clearTimeout(digitTimer);
      digitTimer = setTimeout(() => { const n = list.find((x) => String(x.ChannelNumber) === digits); digits = ""; if (n) B.go(`#/watch/${n.Id}`); else B.toast("No channel with that number."); }, 1200);
    } else return;
    poke();
  };
  document.addEventListener("keydown", keys);
  B.videoKeys(v, { title: c.Name, artist: "Live TV", art: logo(c, 512), next: () => zap(1), prev: () => zap(-1) });
  B.onLeave(() => {
    document.removeEventListener("keydown", keys);
    B.videoKeys(null);
    if (hls) hls.destroy();
    v.removeAttribute("src"); try { v.load(); } catch (e) {}
    closeStream();
  });
});
