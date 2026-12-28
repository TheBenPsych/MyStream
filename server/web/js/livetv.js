/* Benflix web: the Live TV door. Top area describes the channel you point at; a Recently
   watched row, then the full guide (favourites first, 2 hours across). Watching: banner at the bottom,
   Up/Down change channel by number, Left opens the side guide. */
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
    return { favourites: tvKeys(c.favourites), recent: tvKeys(c.recent), hidden: tvTypes(c.hidden, "Live TV", "More channels") };
  },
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
  const answers = await Promise.all(parts.map((p) => B.get(`/LiveTv/Programs?userId=${B.uid()}&ChannelIds=${p.join(",")}&MaxStartDate=${until}&MinEndDate=${from}&Fields=Overview&EnableImages=false&EnableTotalRecordCount=false&Limit=5000`).catch(() => ({ Items: [] }))));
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
const lightLogos = new Map();
const LOGO_SPOTS = ".chcard .im img, .nnrow img, .sideguide img, #pl .topline img.chlogo, .lg-pic img.logo";
const isLightLogo = (img) => {
  try {
    const w = 48, h = Math.max(1, Math.round(48 * (img.naturalHeight || 1) / (img.naturalWidth || 1)));
    const cv = document.createElement("canvas");
    cv.width = w; cv.height = h;
    const cx = cv.getContext("2d", { willReadFrequently: true });
    cx.drawImage(img, 0, 0, w, h);
    const d = cx.getImageData(0, 0, w, h).data;
    let solid = 0, light = 0;
    for (let i = 0; i < d.length; i += 4) {
      if (d[i + 3] > 140) { solid++; if (d[i] * 299 + d[i + 1] * 587 + d[i + 2] * 114 > 205000) light++; }
    }
    return solid > 0 && solid < (d.length / 4) * 0.92 && light > solid * 0.55;
  } catch (e) { return false; }
};
// V30 (Ben 2026-12-15): the logos come straight from Jellyfin, another address than this page, and a browser won't
// let a page look at the dots of such a picture unless it was asked for with crossorigin (Jellyfin allows it). Without
// it the check above always failed, so white logos stayed on white plates and looked blank. If a logo ever fails to
// load that way, it is asked for again the plain way so it still shows.
document.addEventListener("error", (e) => {
  const img = e.target;
  if (!(img instanceof HTMLImageElement) || !img.hasAttribute("crossorigin") || !img.closest(".chcard, .guide, .nnrow, .sideguide, #pl, .lg-pic")) return;
  const src = img.getAttribute("src");
  img.removeAttribute("crossorigin");
  img.src = src;
}, true);
document.addEventListener("load", (e) => {
  const img = e.target;
  if (!(img instanceof HTMLImageElement) || !img.matches(LOGO_SPOTS)) return;
  if (!lightLogos.has(img.src)) lightLogos.set(img.src, isLightLogo(img));
  img.classList.toggle("lightlogo", lightLogos.get(img.src));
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

// Live TV (Light Trails, Ben 2026-12-26 "Build it then"): the guide is the page. The words along the top are its pages
// (Guide, Favourites, Recently watched, every channel type, Edit guide); the times stay under them, and a strip along the
// bottom tells about the show you point at. An upright phone keeps its Now / Next list with the types as chips.
const LIVE_WORDS = B.PAGE_TABS.live.slice(0, 3);
const typeLink = (type) => `#/live?v=type&t=${encodeURIComponent(type)}`;
B.route(/^\/live(?:\?(.*))?$/, async (m, nav) => {
  // Kids don't get live channels, like the TV and phone app: live programmes have no age ratings
  if (B.me.kids) return B.go("#/home");
  const ask = new URLSearchParams(m[1] || ""), view = ask.get("v") || "guide", oneType = view === "type" ? ask.get("t") : "";
  const narrow = window.matchMedia("(max-width: 600px)").matches;
  B.page().innerHTML = B.top("Live TV", DOORS.live.color) + `<div class="rows" id="rows">${B.spinner("rows")}</div>`;
  B.wireTop();
  let list, prefs;
  try { [list, prefs] = await Promise.all([B.channels(), chPrefs.read()]); }
  catch (e) { if (!B.alive(nav)) return; $("#rows").innerHTML = B.loadFail(e, "The channels didn't load"); return; }
  if (!B.alive(nav)) return;
  if (!list.length) { $("#rows").innerHTML = B.emptyPage("live", "No channels yet", "Channels show up here once Tower has a channel list.", '<a class="btn" href="#/home">Go to Home</a>', "Add them in Jellyfin's Dashboard, under Live TV."); return; }
  const byKey = {}; list.forEach((c) => { byKey[tvKey(c)] = c; B.items[c.Id] = c; });
  const favs = prefs.favourites.map((k) => byKey[k]).filter(Boolean);
  const recent = prefs.recent.map((k) => byKey[k]).filter(Boolean);
  const hidden = new Set(prefs.hidden);
  // Channels with a number that fits no type come last, not first
  const types = [...new Set(list.map((c) => c._type))].sort((a, b) => (a === "More channels") - (b === "More channels"));
  // The types you haven't switched off are words along the top, each a page of its own
  const setWords = () => {
    if (narrow) return;
    B.PAGE_TABS.live = [...LIVE_WORDS, ...types.filter((x) => !hidden.has(x)).map((x) => [typeWords(x), typeLink(x)]), ["Edit guide", "#/live?v=edit"]];
    const line = $("#page > .ptabs"), words = B.pageTabs(location.hash);
    if (line) line.outerHTML = words; else $("#page > .top").insertAdjacentHTML("afterend", words);
    B.wireTop();
  };
  setWords();
  const typeList = () => `<div class="lt-types">${types.map((x) => `<button class="opt ${hidden.has(x) ? "" : "on"}" data-t="${esc(x)}">${esc(typeWords(x))}<small>${hidden.has(x) ? "Off" : "On"}</small></button>`).join("")}</div>`;
  const typeHelp = "Switch off the types you never watch. They leave the guide, and you skip them when you change channels.";
  const switchType = async (e) => {
    const b = e.target.closest(".lt-types [data-t]"); if (!b) return;
    const x = b.dataset.t;
    hidden.has(x) ? hidden.delete(x) : hidden.add(x);
    b.classList.toggle("on", !hidden.has(x)); b.querySelector("small").textContent = hidden.has(x) ? "Off" : "On";
    prefs.hidden = [...hidden];
    setWords();
    await chPrefs.save(prefs).catch(() => {});
  };
  if (view === "edit") {
    $("#rows").innerHTML = `<section class="rowx lg-edit"><p class="dim">${typeHelp}</p>${typeList()}</section>`;
    $("#rows").addEventListener("click", switchType);
    return;
  }
  const onlyFavs = view === "fav", onlyRecent = view === "recent";
  // Guide: your favourites first, then everything else by number. The other words show just their own channels.
  const shown = onlyFavs ? favs : onlyRecent ? recent : oneType ? list.filter((c) => c._type === oneType)
    : [...favs, ...list.filter((c) => !hidden.has(c._type) && !favs.includes(c))];
  // The strip along the bottom: the show you point at (or the first one). Its picture waits until you stop.
  let told = null, picWait = 0;
  const describe = (c, show) => {
    const el = $("#lgStrip"); if (!el || !c) return;
    const p = show || nowOn(c), has = p && c._progs.length > 0;
    if (told && told.c === c && told.p === p && !el.hidden && el.dataset.at === String(new Date().getMinutes())) return;
    told = { c, p }; el.dataset.at = String(new Date().getMinutes());
    const start = has && new Date(p.StartDate), on = !has || start <= Date.now();
    const mins = has && !on ? Math.max(1, Math.round((start - Date.now()) / 60000)) : 0;
    const when = has ? `${B.clock(start)} to ${B.clock(new Date(p.EndDate))} · ${on ? (new Date(p.EndDate) <= Date.now() ? "just ended" : tvLeft(p)) : `in ${mins < 60 ? `${mins} min` : `${Math.floor(mins / 60)} h ${mins % 60} min`}`}` : "";
    const part = p && p.ParentIndexNumber && p.IndexNumber ? `S${p.ParentIndexNumber} E${p.IndexNumber}` : "";
    el.hidden = false;
    if (!$(".lg-pic", el)) el.innerHTML = `<div class="lg-pic"></div><div class="lg-words"></div><div class="lg-help"></div>`;
    $(".lg-words", el).innerHTML = `<h2>${esc(p ? p.Name : c.Name)}${when ? ` <small>${esc(when)}</small>` : ""}</h2><p>${esc([c.Name, part, (p && p.Overview) || c.Overview].filter(Boolean).join(". "))}</p>`;
    $(".lg-help", el).innerHTML = `<span><b>Click</b> ${on ? "Watch" : "Remind me and more"}</span><span><b>Right-click</b> Favourite and coming up</span>`;
    clearTimeout(picWait);
    picWait = setTimeout(() => {
      const box = $("#lgStrip .lg-pic"); if (!box) return;
      const plate = logo(c, 120) ? `<img class="logo" crossorigin="anonymous" src="${logo(c, 120)}" alt="">` : "";
      if (!has || !p.Id) { box.innerHTML = plate; return; }
      const im = new Image();
      im.alt = "";
      im.onload = () => { if (told && told.p === p) box.replaceChildren(im); };
      im.onerror = () => { if (told && told.p === p) box.innerHTML = plate; };
      im.src = B.img(p.Id, "Primary", { w: 480 });
    }, box0() ? 250 : 0);
  };
  const box0 = () => $("#lgStrip .lg-pic > img");
  B.onLeave(() => clearTimeout(picWait));
  // the guide: 2 hours across, starting now
  const halfHour = () => { const d = new Date(); d.setMinutes(d.getMinutes() < 30 ? 0 : 30, 0, 0); return d.getTime(); };
  const span = 2 * 3600000; let t0 = halfHour();
  const pctX = (t) => Math.max(0, Math.min(100, ((t - t0) / span) * 100));
  const nowNextRows = (chs) => chs.map((c) => {
    const p = nowOn(c), n = c._progs.find((x) => new Date(x.StartDate) > Date.now());
    return `<a class="nnrow" href="#/watch/${c.Id}" data-id="${esc(c.Id)}"><span class="nnch">${logo(c, 100) ? `<img crossorigin="anonymous" src="${logo(c, 100)}" alt="" loading="lazy">` : `<b class="nnname">${esc(c.Name)}</b>`}<span class="num">${tvFav(prefs, c) ? `<span class="star">★</span> ` : ""}${esc(c.ChannelNumber || "")}</span></span><span class="nnnow">${esc(p ? p.Name : c.Name)}${p && c._progs.length ? `<i class="nnbar"><b style="width:${Math.round(Math.max(0, Math.min(1, (Date.now() - new Date(p.StartDate)) / (new Date(p.EndDate) - new Date(p.StartDate)))) * 100)}%"></b></i>` : ""}</span><span class="nnnext">${esc(n ? n.Name : "")}</span></a>`;
  }).join("");
  const guideRows = (chs) => narrow ? nowNextRows(chs) : chs.map((c) => `<div class="grow-ch"><a class="ch" href="#/watch/${c.Id}" data-id="${esc(c.Id)}"><span class="num">${esc(c.ChannelNumber || "")}</span><span class="nm">${esc(c.Name)}</span>${tvFav(prefs, c) ? I("heart") : ""}</a>
    <div class="progs">${(c._progs.length ? c._progs : [{ Name: "No guide for this channel", StartDate: new Date(t0).toISOString(), EndDate: new Date(t0 + span).toISOString(), _none: true }]).filter((p) => new Date(p.EndDate) > t0 && new Date(p.StartDate) < t0 + span).map((p) => {
      const a = pctX(new Date(p.StartDate)), b = pctX(new Date(p.EndDate)), on = new Date(p.StartDate) <= Date.now() && new Date(p.EndDate) > Date.now();
      return `<button class="prog ${on ? "now" : ""}" style="left:${a}%;width:calc(${b - a}% - 4px)" data-ch="${esc(c.Id)}" data-p="${esc(p.Id || "")}">${B.reminded(c, p) ? I("bell") : ""}${esc(p.Name)}</button>`;
    }).join("")}</div></div>`).join("");
  const mouse = matchMedia("(hover: hover) and (pointer: fine)").matches;
  // 8:00, 8:30, 9:00, 9:30 and an aqua Now where the time is; a time that Now would cover is left out
  const timesRow = () => {
    const wide = $("#gTimes") ? $("#gTimes").clientWidth || 900 : 900, at = (pctX(Date.now()) / 100) * wide, pill = Math.max(0, at - 24);
    return [0, 30, 60, 90].map((mm) => { const x = (mm / 120) * wide; return pill > x + 68 || pill + 48 < x ? `<span style="left:${(mm / 120) * 100}%">${B.clock(new Date(t0 + mm * 60000))}</span>` : ""; }).join("")
      + `<b class="nowp" style="left:${pill}px">Now</b>`;
  };
  const find = '<input class="search-in" id="chSearch" placeholder="Find a channel" aria-label="Find a channel or a show">';
  const none = shown.length ? "" : `<div class="wrap empty">${onlyFavs ? `No favourites yet. ${mouse ? "Right-click" : "Hold"} a channel in the Guide, then pick Add to favourites.` : onlyRecent ? "Channels you watch show up here." : "No channels here."}</div>`;
  $("#rows").innerHTML = narrow
    ? `<section class="rowx lt-guide">
      <div class="gridbar" style="--accent:${DOORS.live.color};top:var(--bar)">${find}
      ${view === "guide" ? `${favs.length ? `<button class="chip" data-type="__fav">★ Favourites</button>` : ""}${types.map((x) => `<button class="chip" data-type="${esc(x)}">${esc(typeWords(x))}</button>`).join("")}
      <button class="chip" id="editTypes">Edit types</button>` : ""}</div>${none}
      <div class="guide nn"${shown.length ? "" : " hidden"}><div class="ghead"><span>Channel</span><span>Now</span><span>Next</span></div><div id="gRows"></div><div id="gMore"></div></div></section>`
    : `<section class="rowx lg"><div class="guide"><div class="ghead">${find}<div class="times" id="gTimes"></div></div>${none}<div id="gRows"></div><div id="gMore"></div></div><div class="lg-strip" id="lgStrip" hidden></div></section>`;
  const placeNow = () => {
    if (!$("#gTimes")) return;
    // The times stay right under the words along the top
    const line = $("#page > .ptabs"); if (line) $(".lg").style.setProperty("--words", line.offsetHeight + "px");
    $("#gTimes").innerHTML = timesRow();
  };
  placeNow(); addEventListener("resize", placeNow); B.onLeave(() => removeEventListener("resize", placeNow));
  if (!narrow && mouse) {
    describe(shown[0]);
    // The mouse or the keyboard on a channel or a show: the strip tells about it
    const point = (e) => {
      const pr = e.target.closest(".prog"), ch = !pr && e.target.closest(".ch"); if (!pr && !ch) return;
      const c = list.find((x) => x.Id === (pr ? pr.dataset.ch : ch.dataset.id));
      if (c) describe(c, pr ? c._progs.find((x) => x.Id === pr.dataset.p) : null);
    };
    $("#gRows").addEventListener("mouseover", point); $("#gRows").addEventListener("focusin", point);
  }
  let filtered = shown, drawn = 0, asked = "";
  // Every channel can be reached now: the guide stopped at 120 of them. The next ones are added as you scroll.
  const PART = 80;
  const more = () => {
    if (!$("#gRows") || drawn >= filtered.length) return;
    $("#gRows").insertAdjacentHTML("beforeend", guideRows(filtered.slice(drawn, drawn + PART)));
    drawn = Math.min(filtered.length, drawn + PART);
  };
  const redraw = (keep) => {
    if (!$("#gRows")) return;
    const want = keep ? Math.max(drawn, PART) : PART;
    $("#gRows").innerHTML = filtered.length ? guideRows(filtered.slice(0, want))
      : asked ? `<div class="empty lt-none">No channel or show called “${esc(asked)}” right now.</div>` : "";
    drawn = Math.min(filtered.length, want);
  };
  redraw();
  // After a star or a reminder: the marks change in place, and the page stays where you are
  B.liveRefresh = async () => {
    if (view !== "guide") return B.render();
    prefs = await chPrefs.read().catch(() => prefs);
    favs.splice(0, favs.length, ...prefs.favourites.map((k) => byKey[k]).filter(Boolean));
    if (B.alive(nav)) redraw(true);
  };
  B.onLeave(() => { B.liveRefresh = null; });
  if (window.IntersectionObserver) {
    const io = new IntersectionObserver((es) => { if (es.some((x) => x.isIntersecting)) more(); }, { rootMargin: "900px" });
    io.observe($("#gMore")); B.onLeave(() => io.disconnect());
  } else while (drawn < filtered.length) more();
  // Phones: the names of the columns stay in view under the chips, however many lines the chips take
  const chipBar = $(".lt-guide .gridbar"), placeTimes = () => { if (chipBar && chipBar.isConnected) chipBar.parentNode.style.setProperty("--gbar", chipBar.offsetHeight + "px"); };
  placeTimes();
  if (chipBar && window.ResizeObserver) { const ro = new ResizeObserver(placeTimes); ro.observe(chipBar); B.onLeave(() => ro.disconnect()); }
  // Each minute: what's on now, the line for now and the half hours along the top (they stood still while the page stayed open)
  B.every(60000, async () => {
    if (!B.alive(nav) || document.hidden) return;
    t0 = halfHour();
    // The guide itself is asked for again every 15 minutes; the same channels keep their place
    const fresh = await B.channels().catch(() => null);
    if (!B.alive(nav)) return;
    if (fresh) { const by = {}; fresh.forEach((c) => { by[c.Id] = c; }); list.forEach((c) => { const n = by[c.Id]; if (n && n !== c) { c._progs = n._progs; c.CurrentProgram = n.CurrentProgram; } }); }
    placeNow();
    if (!(document.activeElement && document.activeElement.closest && document.activeElement.closest("#gRows")) && !$(".side")) redraw(true);
    if (told) describe(told.c, told.p && new Date(told.p.EndDate) > Date.now() ? told.p : null);
  });
  $("#chSearch").oninput = (e) => {
    const v = e.target.value.trim().toLowerCase();
    asked = e.target.value.trim();
    $$("[data-type]").forEach((x) => x.classList.remove("on"));
    if (narrow) $(".guide").hidden = !v && !shown.length;
    filtered = v ? (view === "guide" ? list : shown).filter((c) => (c.Name || "").toLowerCase().includes(v) || String(c.ChannelNumber || "").startsWith(v) || ((nowOn(c) || {}).Name || "").toLowerCase().includes(v)) : shown;
    redraw();
  };
  $("#rows").addEventListener("click", async (e) => {
    const t = e.target.closest("[data-type]");
    if (t) {
      const on = !t.classList.contains("on");
      $$("[data-type]").forEach((x) => x.classList.toggle("on", on && x === t));
      asked = ""; $("#chSearch").value = "";
      filtered = !on ? shown : t.dataset.type === "__fav" ? favs : shown.filter((c) => c._type === t.dataset.type);
      return redraw();
    }
    const pr = e.target.closest(".prog");
    if (pr) {
      const c = list.find((x) => x.Id === pr.dataset.ch), p = c && c._progs.find((x) => x.Id === pr.dataset.p);
      if (!c) return;
      if (!p || new Date(p.StartDate) <= Date.now()) return B.go(`#/watch/${c.Id}`);
      return B.programMenu(c, p);
    }
    if (e.target.id === "editTypes") {
      B.side(`<h3>Channel types</h3><p class="dim">${typeHelp}</p>${typeList()}`).addEventListener("click", switchType);
    }
  });
});

B.toggleFav = async (c, prefs) => {
  prefs = prefs || (await chPrefs.read());
  const k = tvKey(c), i = prefs.favourites.indexOf(k);
  if (i >= 0) prefs.favourites.splice(i, 1); else prefs.favourites.push(k);
  await chPrefs.save(prefs);
  B.toast(i >= 0 ? `${c.Name} taken off favourites.` : `${c.Name} added to favourites.`);
  return prefs;
};
// Hold (or right-click) a channel: watch it, star it, and what's coming up, each with a reminder (full check 7D: on a
// phone there was no way to star a channel or see past the next show)
const tvComing = (c) => (c._progs || []).filter((p) => new Date(p.StartDate) > Date.now()).slice(0, 6);
const tvSoonRow = (c, p, i) => `<button class="opt lt-soon${B.reminded(c, p) ? " on" : ""}" data-soon="${i}">${I("bell")}<span>${esc(p.Name)}<small>${esc(B.clock(new Date(p.StartDate)))}</small></span></button>`;
B.channelMenu = async (c) => {
  const prefs = await chPrefs.read().catch(() => null);
  if (!(c._progs || []).length) { const l = await B.channels().catch(() => []); c = l.find((x) => x.Id === c.Id) || c; }
  const p = nowOn(c), soon = tvComing(c), fav = prefs && tvFav(prefs, c);
  const panel = B.side(`<h3>${esc([c.ChannelNumber, c.Name].filter(Boolean).join(" "))}</h3>${p ? `<p class="dim">${esc(p.Name)}${c._progs && c._progs.length ? ` · ${tvLeft(p)}` : ""}</p>` : ""}
    <button class="opt" data-a="watch">${I("play")} Watch live</button>${prefs ? `<button class="opt" data-a="fav">${I("star")} ${fav ? "Take off favourites" : "Add to favourites"}</button>` : ""}
    ${soon.length ? `<h4>Coming up</h4><p class="dim lt-tip">Pick a show and we'll remind you a minute before it starts.</p>${soon.map((x, i) => tvSoonRow(c, x, i)).join("")}` : ""}`);
  panel.addEventListener("click", async (e) => {
    const b = e.target.closest("[data-a],[data-soon]"); if (!b) return;
    if (b.dataset.soon) { b.classList.toggle("on", B.remind(c, soon[+b.dataset.soon])); if (B.liveRefresh) B.liveRefresh(); return; }
    B.closeAll();
    if (b.dataset.a === "watch") return B.go(`#/watch/${c.Id}`);
    await B.toggleFav(c, prefs); if (B.liveRefresh) B.liveRefresh();
  });
};
// A later show in the guide
B.programMenu = async (c, p) => {
  const prefs = await chPrefs.read().catch(() => null), on = B.reminded(c, p), fav = prefs && tvFav(prefs, c);
  const panel = B.side(`<h3>${esc(p.Name)}</h3><p class="dim">${esc(c.Name)} · ${esc(B.clock(new Date(p.StartDate)))} to ${esc(B.clock(new Date(p.EndDate)))}</p>${p.Overview ? `<p>${esc(p.Overview)}</p>` : ""}
    <button class="opt" data-a="remind">${I("bell")} ${on ? "Cancel the reminder" : "Remind me"}</button><button class="opt" data-a="watch">${I("play")} Watch this channel now</button>${prefs ? `<button class="opt" data-a="fav">${I("star")} ${fav ? "Take off favourites" : "Add to favourites"}</button>` : ""}`);
  panel.addEventListener("click", async (ev) => {
    const b = ev.target.closest("[data-a]"); if (!b) return;
    B.closeAll();
    if (b.dataset.a === "watch") return B.go(`#/watch/${c.Id}`);
    if (b.dataset.a === "fav") await B.toggleFav(c, prefs);
    if (b.dataset.a === "remind") B.remind(c, p);
    if (B.liveRefresh) B.liveRefresh();
  });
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
}, 5000);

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
  prefs = prefs || { favourites: [], recent: [], hidden: [] };
  if (!B.alive(nav)) return;
  const hidden = new Set(prefs.hidden);
  const usable = list.filter((c) => !hidden.has(c._type) || c.Id === m[1]);
  const c = list.find((x) => x.Id === m[1]);
  if (!c) return B.go("#/live");
  B.lastPlayed = { id: c.Id, title: c.Name };
  // Recently watched (10)
  prefs.recent = [tvKey(c), ...prefs.recent.filter((k) => k !== tvKey(c))].slice(0, 10);
  if (canSave) chPrefs.save(prefs).catch(() => {});
  // The same bar as movies and episodes (full check 7B): Play in the middle, the show and what's next on the left, the
  // rest on the right. Where a movie has its times, this has when the show started and when it ends.
  B.page().innerHTML = `<div class="player ui lt-player" id="pl"><video id="v" playsinline autoplay></video><div class="shadeT"></div><div class="shadeB"></div><div class="center-msg" id="msg"></div>
    <div class="topline"><button class="pbtn" id="pBack" title="Back">${I("left")}</button>
      ${logo(c, 160) ? `<img class="chlogo" crossorigin="anonymous" src="${logo(c, 160)}" alt="">` : ""}
      <div><div class="tt">${esc([c.ChannelNumber, c.Name].filter(Boolean).join("  "))}</div><div class="rating" id="bTop"></div></div></div>
    <div class="controls p1 p4" id="banner">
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
  const starred = () => { const on = tvFav(prefs, c), b = $("#pStar"); b.classList.toggle("on", on); b.title = `${on ? "Take off favourites" : "Add to favourites"} (F)`; };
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
  paint(); starred(); poke(5000);
  B.every(30000, paint);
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
      ${mouseHover ? `<h4>Keys</h4><p class="dim">Up and Down change the channel. Left opens the guide. Type a number to jump to it. Space pauses, F stars the channel.</p>` : ""}`;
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
