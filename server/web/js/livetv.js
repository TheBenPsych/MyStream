/* Benflix web: the Live TV door. Top area describes the channel you point at; a Recently
   watched row, then the full guide (favourites first, 2 hours across). Watching: banner at the bottom,
   Up/Down change channel by number, Left opens the side guide. */
"use strict";

const TYPES = [[100, "News"], [200, "Movies"], [300, "Comedy"], [400, "Drama & Crime"], [500, "Reality"], [600, "Kids & Family"], [700, "Sports"], [800, "Sci-Fi & Anime"], [900, "Classic TV"], [1100, "Documentaries & Nature"], [1200, "Food & Home"], [1300, "Holiday"]];
const typeOf = (num) => { const n = Math.floor(parseFloat(num) / 100) * 100; const t = TYPES.find((x) => x[0] === n); return t ? t[1] : "More channels"; };
// Favourites, recently watched and hidden types follow the person (same place the TV app keeps them)
const chPrefs = {
  async read() {
    const p = await B.prefs();
    let extras = {};
    try { extras = JSON.parse((p.CustomPrefs || {})["benflix.extras.v1"] || "{}"); } catch (e) {}
    const c = extras.channels || {};
    return { favourites: c.favourites || [], recent: c.recent || [], hidden: c.hidden || [] };
  },
  async save(prefs) {
    await B.savePrefs((c) => {
      let extras = {};
      try { extras = JSON.parse(c["benflix.extras.v1"] || "{}"); } catch (e) {}
      extras.channels = prefs;
      c["benflix.extras.v1"] = JSON.stringify(extras);
    });
  },
};
B.chPrefs = chPrefs;

// Speed batch 9 (I3): the channel list on its own (with what's on now), kept 15 minutes. Search and anything that
// only needs names and "on now" use this instead of waiting for the whole guide.
const CHANNEL_KEEP_MS = 15 * 60000;
const channelAsk = () => B.get(`/LiveTv/Channels?userId=${B.uid()}&EnableImages=true&EnableUserData=false&Fields=ChannelInfo&SortBy=SortName&AddCurrentProgram=true`);
B.channelList = () => (B.cache.channels && Date.now() - B.cache.channels.t < CHANNEL_KEEP_MS
  ? Promise.resolve(B.cache.channels.v)
  : B.cached("channel-list", CHANNEL_KEEP_MS, async () => {
    const ch = await channelAsk();
    return (ch.Items || []).map((c) => Object.assign({}, c, { _progs: [], _type: typeOf(c.ChannelNumber) }))
      .sort((a, b) => parseFloat(a.ChannelNumber || 99999) - parseFloat(b.ChannelNumber || 99999));
  }));
B.channels = () => B.cached("channels", CHANNEL_KEEP_MS, async () => {
  const ch = await channelAsk();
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
const LOGO_SPOTS = ".chcard .im img, .guide .ch img, .nnrow img, .sideguide img, #pl .topline img.chlogo, .lt-plate img";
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
  if (!(img instanceof HTMLImageElement) || !img.hasAttribute("crossorigin") || !img.closest(".chcard, .guide, .nnrow, .sideguide, #pl, .lt-plate")) return;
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

// Ben 2026-11-18: tabs along the top (Guide, Favourites, Recently watched) instead of the slide-out menu
B.route(/^\/live(?:\?(.*))?$/, async (m, nav) => {
  // Kids don't get live channels, like the TV and phone app: live programmes have no age ratings
  if (B.me.kids) return B.go("#/home");
  // New look (Part 4): what's on now fills the window (your first favourite on now), the guide peeks under it
  B.page().innerHTML = B.top("Live TV", DOORS.live.color) + `<section class="door-top live-top" id="liveTop"><div class="art" id="liveArt"></div><div class="info" id="liveInfo"></div></section><div class="rows" id="rows">${B.spinner("rows")}</div>`;
  B.wireTop();
  let list, prefs;
  try { [list, prefs] = await Promise.all([B.channels(), chPrefs.read()]); }
  catch (e) { $("#liveTop").remove(); $("#rows").innerHTML = B.emptyPage("live", "Live TV isn't set up yet", "Channels show up here once Tower has a channel list. Nothing is wrong with your device.", '<button class="btn white" onclick="location.reload()">Try again</button><a class="btn" href="#/home">Go to Home</a>', "Add them in Jellyfin's Dashboard, under Live TV."); return; }
  if (!B.alive(nav)) return;
  if (!list.length) { $("#liveTop").remove(); $("#rows").innerHTML = B.emptyPage("live", "No channels yet", "Channels show up here once Tower has a channel list.", '<a class="btn" href="#/home">Go to Home</a>', "Add them in Jellyfin's Dashboard, under Live TV."); return; }
  const byName = {}; list.forEach((c) => { byName[c.Name] = c; });
  const favs = prefs.favourites.map((n) => byName[n]).filter(Boolean);
  const recent = prefs.recent.map((n) => byName[n]).filter(Boolean);
  const hidden = new Set(prefs.hidden);
  // Ben (2026-11-16): no separate Favourites row; favourites are the first channels in the guide
  // (and the "★ Favourites" chip shows just them)
  const view = new URLSearchParams(m[1] || "").get("v") || "guide";
  const onlyFavs = view === "fav", onlyRecent = view === "recent";
  // Favourites and Recently watched show only those channels; Guide shows everything (favourites first)
  const shown = onlyFavs ? favs : onlyRecent ? recent : [...favs, ...list.filter((c) => !hidden.has(c._type) && !favs.includes(c))];
  // Calm V1 + no sports events (Ben 2026-12-02): the page opens on your first favourite with something on now, else
  // the channel you watched last, else the first channel in the guide. Never re-add the sports and big-event picking.
  const pickNow = () => [...favs, ...recent, ...shown, ...list].find((c) => nowOn(c)) || null;
  let artFor = "";
  const setArt = (p, c) => {
    const el = $("#liveArt"); if (!el) return;
    const want = p && p.Id && c._progs.length ? B.img(p.Id, "Primary", { w: 1280 }) : "";
    if (want === artFor) return;
    artFor = want; el.classList.remove("on");
    if (!want) return;
    const im = new Image();
    im.onload = () => { if (artFor === want && $("#liveArt")) { el.style.backgroundImage = `url("${want}")`; el.classList.add("on"); } };
    im.src = want;
  };
  const describe = (c) => {
    if (!$("#liveInfo") || !c) return; // already left the page
    const p = nowOn(c);
    const fav = prefs.favourites.includes(c.Name);
    const pct = p ? Math.round(Math.max(0, Math.min(1, (Date.now() - new Date(p.StartDate)) / (new Date(p.EndDate) - new Date(p.StartDate)))) * 100) : 0;
    const kind = p && p.IsSports ? "Sports" : p && p.IsNews ? "News" : p && p.IsMovie ? "Movie" : p && p.IsKids ? "Kids" : c._type;
    const hasGuide = c._progs.length > 0;
    // Calm V1: red-dot LIVE, the thin aqua line with Ends and Next, dark round buttons beside a white Watch live
    const calm = B.isCalm();
    const nx = p && c._progs.find((x) => new Date(x.StartDate) >= new Date(p.EndDate));
    $("#liveInfo").innerHTML = `<div class="lt-ch">${logo(c, 80) ? `<span class="lt-plate"><img crossorigin="anonymous" src="${logo(c, 80)}" alt=""></span>` : ""}<b>${esc(c.ChannelNumber || "")} ${esc(c.Name)}</b></div>
      <div class="t">${esc(p ? p.Name : c.Name)}</div>
      <div class="meta">${calm ? "" : "<span>Now</span>"}${p && hasGuide ? `<span>${B.clock(new Date(p.StartDate))} to ${B.clock(new Date(p.EndDate))}</span>` : ""}${kind && kind !== "More channels" ? `<span>${esc(kind)}</span>` : ""}</div>
      ${calm ? `<div class="lt-tags lt-calm"><span class="lt-dot">LIVE</span>${p && hasGuide ? `<i class="lt-line"><b style="width:${pct}%"></b></i><span class="lt-ends">Ends ${B.clock(new Date(p.EndDate))}${nx ? ` · Next: ${esc(nx.Name)}` : ""}</span>` : ""}</div>`
      : `<div class="lt-tags"><span class="lt-live">LIVE</span>${p && hasGuide ? `<span class="dt-tag">Ends ${B.clock(new Date(p.EndDate))}</span>` : ""}</div>`}
      <div class="ov">${esc((p && p.Overview) || c.Overview || "")}</div>
      ${calm ? `<div class="lt-btns lt-calmbtns"><a class="btn white lt-watch" href="#/watch/${c.Id}">${I("play")} Watch live</a><button class="lt-round" data-a="guide" aria-label="Full guide">${I("list")}<span>Full guide</span></button><button class="lt-round" data-a="fav" data-c="${esc(c.Id)}" aria-label="${fav ? "Favourite" : "Add to favourites"}">${I("star")}<span>${fav ? "Favourite" : "Add to favourites"}</span></button></div>`
      : `<div class="lt-btns"><a class="btn white lt-watch" href="#/watch/${c.Id}">${I("play")} Watch live${p && hasGuide ? `<i class="lt-prog"><b style="width:${pct}%"></b></i>` : ""}</a><button class="btn" data-a="guide">${I("list")} Full guide</button><button class="btn" data-a="fav" data-c="${esc(c.Id)}">${I("star")} ${fav ? "Favourite" : "Add to favourites"}</button></div>`}`;
    setArt(p, c);
  };
  // the guide: 2 hours across, starting now
  const start = new Date(); start.setMinutes(start.getMinutes() < 30 ? 0 : 30, 0, 0);
  const span = 2 * 3600000, t0 = start.getTime();
  const pctX = (t) => Math.max(0, Math.min(100, ((t - t0) / span) * 100));
  // Glowfin L1: an upright phone gets a simple Now / Next list instead of the grid
  const narrow = window.matchMedia("(max-width: 600px)").matches;
  const nowNextRows = (chs) => chs.map((c) => {
    const p = nowOn(c), n = c._progs.find((x) => new Date(x.StartDate) > Date.now());
    return `<a class="nnrow" href="#/watch/${c.Id}" data-id="${esc(c.Id)}"><span class="nnch">${logo(c, 100) ? `<img crossorigin="anonymous" src="${logo(c, 100)}" alt="" loading="lazy">` : ""}<span class="num">${prefs.favourites.includes(c.Name) ? `<span class="star">★</span> ` : ""}${esc(c.ChannelNumber || "")}</span></span><span class="nnnow">${esc(p ? p.Name : c.Name)}</span><span class="nnnext">${esc(n ? n.Name : "")}</span></a>`;
  }).join("");
  const nowLeft = () => pctX(Date.now());
  const guideRows = (chs) => narrow ? nowNextRows(chs) : chs.map((c) => `<div class="grow-ch"><a class="ch" href="#/watch/${c.Id}" data-id="${esc(c.Id)}"><span class="num">${esc(c.ChannelNumber || "")}</span>${logo(c, 120) ? `<img crossorigin="anonymous" src="${logo(c, 120)}" alt="" loading="lazy">` : ""}<span class="nm">${esc(c.Name)}</span>${prefs.favourites.includes(c.Name) ? `<span class="star">★</span>` : ""}</a>
    <div class="progs">${(c._progs.length ? c._progs : [{ Name: "No guide for this channel", StartDate: new Date(t0).toISOString(), EndDate: new Date(t0 + span).toISOString(), _none: true }]).filter((p) => new Date(p.EndDate) > t0 && new Date(p.StartDate) < t0 + span).map((p) => {
      const a = pctX(new Date(p.StartDate)), b = pctX(new Date(p.EndDate)), on = new Date(p.StartDate) <= Date.now() && new Date(p.EndDate) > Date.now();
      return `<button class="prog ${on ? "now" : ""}" style="left:${a}%;width:calc(${b - a}% - 4px)" data-ch="${esc(c.Id)}" data-p="${esc(p.Id || "")}">${esc(p.Name)}<small>${esc(B.clock(new Date(p.StartDate)))}</small>${on ? `<i class="pbar" style="width:${Math.round(((Date.now() - new Date(p.StartDate)) / (new Date(p.EndDate) - new Date(p.StartDate))) * 100)}%"></i>` : ""}</button>`;
    }).join("")}<i class="nowl" style="left:${nowLeft()}%"></i></div></div>`).join("");
  const types = [...new Set(list.map((c) => c._type))];
  $("#rows").innerHTML = [
    `<section class="rowx"><h3>${onlyFavs ? "Favourites" : onlyRecent ? "Recently watched" : "Guide"}</h3>
      <div class="gridbar" style="--accent:${DOORS.live.color};top:var(--bar)"><input class="search-in" id="chSearch" placeholder="Find a channel">
      ${view === "guide" ? `${favs.length ? `<button class="chip" data-type="__fav">★ Favourites</button>` : ""}${types.map((t) => `<button class="chip" data-type="${esc(t)}">${esc(t)}</button>`).join("")}
      <button class="chip" id="editTypes">Edit types</button>` : ""}</div>
      ${!shown.length ? `<div class="wrap empty">${onlyFavs ? "No favourites yet. Click a programme in the Guide and pick Add to favourites." : "No channels watched lately."}</div>` : ""}
      <div class="guide${narrow ? " nn" : ""}"><div class="ghead">${narrow ? `<span>Channel</span><span>Now</span><span>Next</span>` : `<span></span>`}<div class="times">${[0, 30, 60, 90].map((mm) => `<span style="left:${(mm / 120) * 100}%">${B.clock(new Date(t0 + mm * 60000))}</span>`).join("")}</div></div><div id="gRows">${guideRows(shown.slice(0, 120))}</div></div></section>`,
  ].join("");
  // Guide tab: what's on now, big. Favourites and Recently watched: their first channel.
  describe(view === "guide" ? pickNow() || shown[0] || list[0] : shown[0] || list[0]);
  $("#liveTop").addEventListener("click", async (e) => {
    const b = e.target.closest("[data-a]"); if (!b) return;
    if (b.dataset.a === "guide") { const g = $(".guide"); if (g) g.scrollIntoView({ behavior: "smooth", block: "start" }); }
    if (b.dataset.a === "fav") {
      const c = list.find((x) => x.Id === b.dataset.c); if (!c) return;
      prefs = await B.toggleFav(c, prefs);
      describe(c);
    }
  });
  let filtered = shown;
  const redraw = () => { $("#gRows").innerHTML = guideRows(filtered.slice(0, 300)); };
  $("#chSearch").oninput = (e) => {
    const v = e.target.value.trim().toLowerCase();
    filtered = v ? (view === "guide" ? list : shown).filter((c) => (c.Name || "").toLowerCase().includes(v) || String(c.ChannelNumber || "").startsWith(v) || ((nowOn(c) || {}).Name || "").toLowerCase().includes(v)) : shown;
    redraw();
  };
  $("#rows").addEventListener("click", async (e) => {
    const t = e.target.closest("[data-type]");
    if (t) {
      const on = !t.classList.contains("on");
      $$("[data-type]").forEach((x) => x.classList.toggle("on", on && x === t));
      filtered = !on ? shown : t.dataset.type === "__fav" ? favs : shown.filter((c) => c._type === t.dataset.type);
      return redraw();
    }
    const pr = e.target.closest(".prog");
    if (pr) {
      const c = list.find((x) => x.Id === pr.dataset.ch), p = c && c._progs.find((x) => x.Id === pr.dataset.p);
      if (!c) return;
      if (!p || new Date(p.StartDate) <= Date.now()) return B.go(`#/watch/${c.Id}`);
      const fav = prefs.favourites.includes(c.Name);
      const panel = B.side(`<h3>${esc(p.Name)}</h3><p class="dim">${esc(c.Name)} · ${esc(B.clock(new Date(p.StartDate)))} – ${esc(B.clock(new Date(p.EndDate)))}</p><p>${esc(p.Overview || "")}</p>
        <button class="opt" data-a="remind">${I("bell")} Remind me</button><button class="opt" data-a="watch">${I("play")} Watch channel now</button><button class="opt" data-a="fav">${I("star")} ${fav ? "Take off favourites" : "Add to favourites"}</button>`);
      panel.onclick = async (ev) => {
        const b = ev.target.closest("[data-a]"); if (!b) return;
        B.closeAll();
        if (b.dataset.a === "watch") B.go(`#/watch/${c.Id}`);
        if (b.dataset.a === "fav") { await B.toggleFav(c, prefs); B.render(); }
        if (b.dataset.a === "remind") B.remind(c, p);
      };
    }
    if (e.target.id === "editTypes") {
      const p = B.side(`<h3>Channel types</h3><p class="dim">Hidden types don't show in the guide or when you change channels.</p>${types.map((t) => `<button class="opt ${hidden.has(t) ? "" : "on"}" data-t="${esc(t)}">${esc(t)}<small>${hidden.has(t) ? "Hidden" : "Shown"}</small></button>`).join("")}`, () => B.render());
      p.onclick = async (ev) => {
        const b = ev.target.closest("[data-t]"); if (!b) return;
        const t2 = b.dataset.t;
        hidden.has(t2) ? hidden.delete(t2) : hidden.add(t2);
        b.classList.toggle("on", !hidden.has(t2)); b.querySelector("small").textContent = hidden.has(t2) ? "Hidden" : "Shown";
        prefs.hidden = [...hidden]; await chPrefs.save(prefs).catch(() => {});
      };
    }
  });
});

B.toggleFav = async (c, prefs) => {
  prefs = prefs || (await chPrefs.read());
  const i = prefs.favourites.indexOf(c.Name);
  if (i >= 0) prefs.favourites.splice(i, 1); else prefs.favourites.push(c.Name);
  await chPrefs.save(prefs);
  B.toast(i >= 0 ? `${c.Name} taken off favourites.` : `${c.Name} added to favourites.`);
  return prefs;
};
// "Orbit starts in 0:45" corner note, a minute early, anywhere in Benflix (while this tab is open)
B.remind = (c, p) => {
  const at = new Date(p.StartDate).getTime() - 60000;
  const wait = Math.max(0, at - Date.now());
  setTimeout(() => {
    B.closeAll();
    const n = document.createElement("div");
    n.className = "modal"; n.style.cssText = "left:auto;right:24px;top:auto;bottom:24px;transform:none;width:360px";
    n.innerHTML = `<h3>${esc(p.Name)} starts soon</h3><p>On ${esc(c.Name)} at ${esc(B.clock(new Date(p.StartDate)))}</p><div class="acts"><a class="btn white" href="#/watch/${c.Id}">Go to channel</a><button class="btn" data-x>Dismiss</button></div>`;
    n.onclick = (e) => { if (e.target.closest("[data-x],a")) n.remove(); };
    document.body.appendChild(n);
  }, wait);
  B.toast(`We'll remind you a minute before ${p.Name} starts.`);
};

// ---------- watching a channel ----------
B.route(/^\/watch\/([\w-]+)/, async (m, nav) => {
  if (B.me.kids) return B.go("#/home");
  // Starting a movie, show, channel or game stops the music
  if (B.music) B.music.stop();
  if (B.kept) B.dropKept(); // a video still playing in the pop-out window stops
  const [list, prefs] = await Promise.all([B.channels(), chPrefs.read().catch(() => ({ favourites: [], recent: [], hidden: [] }))]);
  if (!B.alive(nav)) return;
  const hidden = new Set(prefs.hidden);
  const usable = list.filter((c) => !hidden.has(c._type) || c.Id === m[1]);
  const c = list.find((x) => x.Id === m[1]);
  if (!c) return B.go("#/live");
  B.lastPlayed = { id: c.Id, title: c.Name };
  // Recently watched (10)
  prefs.recent = [c.Name, ...prefs.recent.filter((n) => n !== c.Name)].slice(0, 10);
  chPrefs.save(prefs).catch(() => {});
  // Redesign 2 (pl-family): the same bar as movies and episodes, with a LIVE pill and the programme's
  // times in place of chapters. The side guide still opens with the left arrow.
  B.page().innerHTML = `<div class="player ui" id="pl"><video id="v" playsinline autoplay></video><div class="shadeT"></div><div class="shadeB"></div><div class="center-msg" id="msg"></div>
    <div class="topline"><button class="pbtn" id="pBack" title="Back">${I("left")}</button>
      ${logo(c, 160) ? `<img class="chlogo" crossorigin="anonymous" src="${logo(c, 160)}" alt="">` : ""}
      <div><div class="tt">${esc(c.ChannelNumber || "")} · ${esc(c.Name)} ${prefs.favourites.includes(c.Name) ? "★" : ""}</div><div class="rating" id="bTop">Tuning in…</div></div></div>
    <div class="controls" id="banner">
      <div class="chap" id="bChap"></div>
      <div class="bar"><div class="segs"><i style="flex:1"><b id="bFill" style="width:100%"></b></i></div></div>
      <div class="row2">
        <button class="pbtn play" id="pPause" title="Pause (space)">${I("pause")}</button>
        <button class="livepill" id="pLive" title="Live">● LIVE</button>
        <span class="time" id="bTimes"></span>
        <span class="grow"></span>
        <button class="pbtn" id="pGuide" title="Guide (left arrow)">${I("list")}</button>
        <button class="pbtn" id="pStar" title="Favourite (F)">${I("star")}</button>
        <button class="pbtn" id="pGear" title="Settings and Fix a problem">${I("gear")}</button>
        ${B.volume("pVol")}
        <button class="pbtn" id="pFull" title="Full screen (double-click)">${I("full")}</button>
      </div><div class="dim keyhint" style="font-size:13px;margin-top:8px">Up and down arrows change channel · Left opens the guide · type a number to jump · space pauses</div></div></div>`;
  const pl = $("#pl"), v = $("#v");
  B.wireVolume($("#pVol").parentNode, v, "volume");
  const msg = (t) => { $("#msg").innerHTML = t ? `<div><div class="spin"></div><div>${esc(t)}</div></div>` : ""; };
  const paint = () => {
    const p = nowOn(c), next = c._progs.find((x) => new Date(x.StartDate) > Date.now());
    if (!p) { $("#bTop").textContent = "Live"; $("#bChap").textContent = "Live"; $("#bTimes").textContent = ""; $("#bFill").style.width = "100%"; return; }
    const start = new Date(p.StartDate), end = new Date(p.EndDate), mins = Math.max(0, Math.round((Date.now() - start) / 60000));
    $("#bTop").textContent = `${p.Name} · ${B.clock(start)} to ${B.clock(end)}`;
    $("#bChap").textContent = (mins < 1 ? "Just started" : mins < 60 ? `Started ${mins} min ago` : `Started ${Math.floor(mins / 60)} h ${mins % 60} min ago`) + (next ? ` · Next: ${next.Name}` : "");
    $("#bTimes").textContent = `${B.clock(start)} / ${B.clock(end)}`;
    $("#bFill").style.width = Math.max(0, Math.min(100, ((Date.now() - start) / Math.max(1, end - start)) * 100)) + "%";
  };
  let hls = null, uiTimer, info = null;
  const poke = () => { pl.classList.add("ui"); clearTimeout(uiTimer); uiTimer = setTimeout(() => { if (!$(".sideguide") && !$(".player .panel")) pl.classList.remove("ui"); }, 5000); };
  pl.addEventListener("mousemove", poke);
  msg("Tuning in…");
  const tryUrl = (url, onFail) => {
    if (hls) { hls.destroy(); hls = null; }
    if (window.Hls && Hls.isSupported()) {
      hls = new Hls({ liveSyncDurationCount: 3 });
      hls.loadSource(url); hls.attachMedia(v);
      hls.on(Hls.Events.ERROR, (e, d) => { if (d.fatal) { if (onFail) { const f = onFail; onFail = null; f(); } else msg("This channel isn't working right now. Try another one."); } });
    } else { v.src = url; v.onerror = () => onFail && onFail(); }
    v.play().catch(() => {});
  };
  try {
    info = await B.jf("POST", `/Items/${c.Id}/PlaybackInfo?userId=${B.uid()}`, { DeviceProfile: B.deviceProfile(20000000), AutoOpenLiveStream: true, EnableDirectPlay: true, EnableDirectStream: true, EnableTranscoding: true });
    const src = (info.MediaSources || [])[0] || {};
    const viaJellyfin = () => {
      if (src.TranscodingUrl) tryUrl("api/web/stream" + src.TranscodingUrl + (src.TranscodingUrl.includes("api_key") ? "" : `&api_key=${enc(B.me.token)}`));
      else msg("This channel isn't working right now. Try another one.");
    };
    // The channel's own stream first (quick, like the TV app), then through Jellyfin if the browser can't reach it
    // Tower's own channel address (it picks a copy of the channel that plays right now): asked from this page's
    // own address, so it works at home and away. If that copy won't play, the next one, then through Jellyfin
    const tower = (src.Path || "").match(/\/livetv\/play\/[a-z0-9]+\.m3u8/);
    if (tower) tryUrl(tower[0].slice(1), () => tryUrl(tower[0].slice(1) + "?skip=1", viaJellyfin));
    else if (src.Path && /^https?:\/\/.*\.m3u8/i.test(src.Path) && location.protocol === "http:") tryUrl(src.Path, viaJellyfin);
    else viaJellyfin();
  } catch (e) { msg(B.say(e)); }
  v.addEventListener("playing", () => msg(""));
  paint(); poke();
  B.every(30000, paint);
  const zap = (dir) => {
    const i = usable.findIndex((x) => x.Id === c.Id);
    const n = usable[(i + dir + usable.length) % usable.length];
    if (n) B.go(`#/watch/${n.Id}`);
  };
  const guide = () => {
    if ($(".sideguide")) return $(".sideguide").remove();
    const g = document.createElement("div");
    g.className = "sideguide";
    g.innerHTML = usable.map((x) => { const p = nowOn(x); return `<button data-go="${esc(x.Id)}" class="${x.Id === c.Id ? "on" : ""}">${logo(x, 100) ? `<img crossorigin="anonymous" src="${logo(x, 100)}" alt="" loading="lazy">` : ""}<span><b>${esc(x.ChannelNumber || "")} ${esc(x.Name)}</b><br><span class="dim">${esc(p ? `${p.Name} · ${minsLeft(p)} min left` : "")}</span></span></button>`; }).join("");
    pl.appendChild(g);
    pl.classList.add("ui");
    g.onclick = (e) => { const b = e.target.closest("[data-go]"); if (b) B.go(`#/watch/${b.dataset.go}`); };
    const cur = $(".sideguide .on"); if (cur) cur.scrollIntoView({ block: "center" });
  };
  const full = () => B.fullScreen(v);
  // Pause live TV: it picks up where you left off (as far back as the channel keeps), like the TV app
  const pause = () => {
    if (v.paused) { v.play().catch(() => {}); $("#pPause").innerHTML = I("pause"); $("#pPause").title = "Pause (space)"; }
    else { v.pause(); $("#pPause").innerHTML = I("play"); $("#pPause").title = "Play (space)"; }
  };
  $("#pPause").onclick = pause;
  // The same settings panel as the movie player, with Live TV's own Fix a problem list
  const openPanel = () => {
    if ($(".player .panel")) return $(".player .panel").remove();
    const p = document.createElement("div");
    p.className = "panel";
    p.innerHTML = `<button class="circle" style="float:right" data-x>${I("x")}</button><h3 style="margin:4px 0 0">Settings</h3>
      <p class="dim" style="font-size:13px;margin:2px 0 0">${esc(c.Name)}</p>
      <h4>Fix a problem</h4>
      <button class="opt" data-nosound>${I("flag")} No sound<small>Tunes in again</small></button>
      <button class="opt" data-stutter>${I("flag")} Picture stutters<small>Tunes in again</small></button>
      <button class="opt" data-broken>${I("flag")} This channel is broken<small>Tower swaps it tonight</small></button>
      <button class="opt" data-report>${I("flag")} Report a problem<small>Ben gets a note</small></button>`;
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
  $("#pLive").onclick = () => { try { if (v.seekable && v.seekable.length) v.currentTime = v.seekable.end(v.seekable.length - 1); } catch (e) {} v.play().catch(() => {}); $("#pPause").innerHTML = I("pause"); };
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
  $("#pStar").onclick = async () => { await B.toggleFav(c, prefs); };
  let digits = "", digitTimer;
  const keys = (e) => {
    if (e.target.tagName === "INPUT" || $(".shade")) return;
    if (e.key === "ArrowUp") { e.preventDefault(); zap(1); }
    else if (e.key === "ArrowDown") { e.preventDefault(); zap(-1); }
    else if (e.key === "ArrowLeft") guide();
    else if (e.key === "f") $("#pStar").click();
    else if (e.key === " ") { e.preventDefault(); pause(); }
    else if (e.key === "Escape") { if ($(".sideguide")) $(".sideguide").remove(); else if (!document.fullscreenElement) B.go("#/live"); }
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
    const src = info && (info.MediaSources || [])[0];
    if (src && src.LiveStreamId) B.jf("POST", `/LiveStreams/Close?liveStreamId=${enc(src.LiveStreamId)}`).catch(() => {});
    if (info) B.jf("DELETE", `/Videos/ActiveEncodings?deviceId=${enc("benflix-web-" + B.me.device)}&playSessionId=${enc(info.PlaySessionId || "")}`).catch(() => {});
  });
});
