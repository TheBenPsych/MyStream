/* Glowfin: the Server page, from scratch (Ben 2026-12-27, "Build it"). Four words along the top and nothing to learn:
   Today (one sentence: fine, or what needs you with its own fix button), People (faces), Library and Tower.
   "Something's wrong" asks what is going wrong in plain sentences, runs the checks on Tower (benflix_wrong.py) and offers
   the fix. Every older page (js/server.js) still works and sits behind one of these; SPOTS says where. */
"use strict";

const SRV_WORDS = [["today", "Today", "#/server"], ["people", "People", "#/server/people"], ["library", "Library", "#/server/library"], ["tower", "Tower", "#/server/tower"]];
// Every page behind the four words: [word it belongs to, the page Back goes to, its name, words Settings' Find knows it by]
const SPOTS = {
  now: ["today", "", "Right now", "watching now streams playing pause who watched"],
  problems: ["today", "wrong", "Problems", "problems reports reported errors log"],
  fixlist: ["today", "wrong", "Tell Claude", "fix list claude report a problem"],
  smallproblems: ["today", "wrong", "Small problems this week", "small things that keep going wrong"],
  apphealth: ["today", "wrong", "Glowfin problems", "crashes and failed plays on each screen"],
  devicecheck: ["today", "wrong", "Check this browser", "find problems here report for claude"],
  devicechecks: ["today", "wrong", "Device checks", "each tv phone and browser's last check"],
  gamechecks: ["today", "wrong", "Game checks", "which devices could stream a big game"],
  gameproblems: ["today", "wrong", "Games that didn't start", "games that failed to open"],
  gamestream: ["today", "wrong", "Game streaming", "stream games cloud moonlight wolf ps2 playstation gamecube wii"],
  speed: ["today", "wrong", "Speed", "how fast each screen opens and plays slow"],
  sources: ["today", "wrong", "Outside sites", "which sites answer backups"],
  away: ["today", "wrong", "Away check", "away outside internet remote"],
  convert: ["today", "wrong", "Converting", "how tower converts for your tvs transcoding"],
  tracks: ["today", "wrong", "Track names", "sound and subtitle names that read well"],
  activity: ["people", "people", "What everyone watched", "activity hours who watched"],
  versions: ["people", "people", "Glowfin versions", "who needs to update out of date"],
  messages: ["people", "people", "Pop-up message", "send a note to someone's screen message everyone"],
  kidsratings: ["people", "people", "Kids titles with no rating", "kids ratings"],
  scanone: ["library", "library", "Look in one library", "library scan folders movies shows episodes"],
  downloads: ["library", "library", "Coming in", "downloads stuck sonarr radarr"],
  missing: ["library", "library", "Missing episodes", "episodes you still need specials"],
  posters: ["library", "library", "Posters to fix", "fix posters pictures art"],
  tidy: ["library", "library", "Biggest movies and shows", "tidy space what takes space checkup not watched"],
  find: ["library", "library", "Find a better copy", "find copies better missing"],
  musicfiles: ["library", "library", "Music files", "tidy up old music drop folder leftovers"],
  playtest: ["library", "library", "Videos that need a look", "night play test broken"],
  apps: ["tower", "tower", "Apps", "sonarr radarr docker restart your apps"],
  drives: ["tower", "tower", "Drives", "drive health disks smart what's on each drive"],
  byitself: ["tower", "tower", "What Tower does by itself", "night jobs on off switch"],
  lately: ["tower", "tower", "What happened lately", "week crash diary health"],
  setupall: ["tower", "tower", "Setup and add-ons", "setup add-ons lists"],
  restart: ["tower", "tower", "Restart", "restart jellyfin reboot"],
  health: ["tower", "lately", "How Tower is doing", "health heat parts memory power black box last 24 hours"],
  week: ["tower", "lately", "This week", "report summary"],
  crashes: ["tower", "lately", "Crash notebook", "black box crash"],
  diary: ["tower", "lately", "Changes diary", "what changed on tower"],
  healthfix: ["tower", "byitself", "Warn me and fix it", "what tower fixed by itself warnings"],
  updates: ["tower", "byitself", "Update the apps", "night updates"],
  unstick: ["tower", "byitself", "Apps that get stuck", "stuck apps restart"],
  dockerspace: ["tower", "byitself", "Clear out old files", "app space docker image logs"],
  tvready: ["tower", "byitself", "Sound and subtitles for every TV", "tv sound word subtitles"],
  animemovies: ["tower", "byitself", "Anime movies", "anime movies into their shows"],
  specialsbonus: ["tower", "byitself", "Specials and bonus videos", "specials bonus"],
  onepace: ["tower", "byitself", "One Pace", "sort one pace into its seasons"],
  groups: ["tower", "byitself", "Skipped uploaders", "skipped groups two bad copies"],
  backup: ["tower", "byitself", "Safety copy", "backup copy of glowfin settings"],
  chores: ["tower", "byitself", "Every job on Tower", "jobs chores jellyfin tasks"],
  setup: ["tower", "setupall", "Setup command", "setup command terminal helper"],
  addons: ["tower", "setupall", "Jellyfin add-ons", "add-ons plugins updates"],
  booklists: ["tower", "setupall", "Book lists and keys", "lists and keys for books myanimelist tmdb"],
  livetv: ["tower", "setupall", "Live TV lists", "free live tv lists guide m3u"],
  webversion: ["tower", "setupall", "Browser version", "this browser glowfin web version"],
  jellyfin: ["tower", "setupall", "Rarely needed", "these stay in jellyfin"],
  try: ["tower", "setupall", "Test drive", "try new things works not right"],
};
// Tower's cards name a page by its card ("go"); a few of those are called something else here
const GO_NAMES = { games: "gameproblems", space: "tidy", speedtest: "speed", tidy: "playtest", today: "", requests: "#/requests" };
const spotHash = (id) => { const x = id in GO_NAMES ? GO_NAMES[id] : id; return x.startsWith("#") ? x : `#/server${x ? "/" + x : ""}`; };
B.serverPages = () => [["Server", "", "today server status"], ["People", "people", "people users accounts passwords limits screens"], ["Library", "library", "library scan look for new files space"], ["Tower", "tower", "tower status running"], ["Something's wrong", "wrong", "something wrong won't play problem broken help"]]
  .concat(Object.keys(SPOTS).map((id) => [SPOTS[id][2], id, SPOTS[id][3]]))
  .map(([label, id, words]) => ({ label, words, place: "Server page", hash: `#/server${id ? "/" + id : ""}` }));

// The six plain sentences, and the older pages that look closer at each
const WRONGS = [
  ["wrongvideo", "A video won't play", "or it stops and stutters", ["now", "devicecheck", "devicechecks", "apphealth", "speed", "convert"]],
  ["wrongsound", "The sound or words are wrong", "no sound, wrong language, late subtitles", ["tracks", "tvready", "problems"]],
  ["wrongmissing", "A movie or episode is missing", "you asked for it and it never came", ["downloads", "missing", "find", "sources"]],
  ["wrongaccess", "Someone can't get in", "password, or not working away from home", ["people", "away", "versions"]],
  ["wronggame", "A game won't start", "or it plays badly", ["gameproblems", "gamestream", "gamechecks"]],
  ["wrongslow", "Tower is slow or off", "or a TV can't find it", ["health", "apps", "speed", "smallproblems", "sources"]],
];

// ---------- the frame: "Server" and the four words, then the page ----------
B.route(/^\/server(?:\/(\w+))?(?:\/(\w+))?/, async (m) => {
  if (!B.me.admin) return B.go("#/home");
  // Older links (#/server/tools/backup, #/server/health/health) name a section first; the page is the last word
  const [a, b] = [m[1] || "today", m[2]];
  const page = { overview: "today", tools: b || "today", watching: b || "now", health: "health" }[a] || a;
  const old = { overview: b === "week" || b === "problems" ? b : null, library: b ? "scanone" : null }[a];
  srvDraw(old || page, b);
});
function srvDraw(id, arg) {
  const own = SRV_PAGES[id], spot = SPOTS[id];
  if (!own && !(spot && PAGES[id])) return B.go("#/server");
  const word = own ? own.word : spot[0];
  B.page().innerHTML = B.top("Server", null, { solid: true }) + `<div class="srv-page sp" id="sp"><main class="srv" id="main"></main></div>`;
  $(".top .hstart").insertAdjacentHTML("beforeend", `<nav class="spwords" aria-label="Server pages">${SRV_WORDS.map(([k, name, to]) => `<a href="${to}" ${k === word ? 'class="on" aria-current="page"' : ""}>${name}${k === "today" ? '<em id="spCount" hidden></em>' : ""}</a>`).join("")}</nav>`);
  B.wireTop();
  current = id;
  B.onLeave(() => { current = null; });
  spCount();
  const main = $("#main");
  if (own) return own.draw(main, arg);
  const up = spot[1], upName = up === "wrong" ? "Something's wrong" : up ? (SPOTS[up] || [0, 0, SRV_WORDS.find(([k]) => k === up)[1]])[2] : "Today";
  main.innerHTML = spBack(up ? `#/server/${up}` : "#/server", upName) + `<h1 class="sph">${esc(spot[2])}</h1><div class="subpage"></div>`;
  PAGES[id]($(".subpage", main));
}
const spBack = (to, name) => `<a class="spback" href="${esc(to)}">${B.I("left")}${esc(name)}</a>`;
// The page's colour says how Tower is: calm blue when all is fine, warm brown when something needs you
const spMood = (warm) => { const el = $("#sp"); if (el) el.classList.toggle("warm", !!warm); };
let spNeeds = null;
function spCount() {
  const c = $("#spCount"); if (!c) return;
  c.hidden = !spNeeds; c.textContent = spNeeds || "";
}
const spLine = (o) => {
  const tag = o.to ? "a" : "button";
  return `<${tag} class="spl${o.sub ? " tall" : ""}" ${o.to ? `href="${esc(o.to)}"` : `type="button" ${o.at || ""}`}>${o.pic || ""}<span class="n">${esc(o.t)}${o.sub ? `<small class="${o.warnSub ? "w" : ""}">${esc(o.sub)}</small>` : ""}</span><span class="v">${o.warn ? "<i></i>" : ""}${esc(o.v || "")}</span></${tag}>`;
};
const spToolLines = (ids) => `<div class="spls">${ids.map((id) => spLine({ t: id === "people" ? "People" : SPOTS[id][2], to: `#/server/${id}` })).join("")}</div>`;
const spFail = (el, err) => { if (el.isConnected) el.innerHTML = `<h1 class="sph">Couldn't ask Tower</h1><p class="spp">${esc(B.say(err))}</p>`; };
const spMany = (n, one, more) => `${n.toLocaleString()} ${n === 1 ? one : more || one + "s"}`;
// Buttons from Tower's cards: "do" is pressed on Tower, "go" opens a page here
const spActs = (name, acts, first) => (acts || []).map((a, i) => (a.go != null
  ? `<a class="btn ${first && i === 0 ? "white" : ""}" href="${esc(spotHash(a.go))}">${esc(a.label)}</a>`
  : `<button type="button" class="btn ${first && i === 0 ? "white" : ""}" data-spc="${esc(name)}" data-do="${esc(a.do)}"${a.ask ? ` data-sure="${esc(a.ask)}"` : ""}>${esc(a.label)}</button>`)).join("");
function spWireCards(el, again) {
  el.addEventListener("click", async (e) => {
    const b = e.target.closest("[data-spc]"); if (!b) return;
    e.preventDefault(); e.stopPropagation();
    if (!await cardSure(b)) return;
    busy(b, async () => {
      const r = await call("POST", `api/admin/card/${b.dataset.spc}/do`, { do: b.dataset.do });
      setTimeout(again, 700);
      return (r && r.message) || "Done.";
    });
  });
}

// ---------- Today ----------
// Room in words anyone can picture. A movie on Tower is about 7 GB.
const roomWords = (free) => {
  const n = Math.floor(free / 7e9);
  return n < 10 ? spMany(n, "more movie") : `about ${(n >= 1000 ? Math.round(n / 100) * 100 : n >= 100 ? Math.round(n / 50) * 50 : Math.round(n / 10) * 10).toLocaleString()} more movies`;
};
const LEFT_KEY = "benflix.srv.left"; // stuck downloads you said to leave alone
const leftAlone = () => { try { return JSON.parse(localStorage.getItem(LEFT_KEY) || "[]"); } catch (e) { return []; } };
// Everything that needs Ben, worst first: [bad?, title, one plain line, its buttons]
async function spProblems(fresh) {
  const [t, info, signs, hbNow, waiting] = await Promise.all([
    tower(fresh).catch((e) => ({ failed: B.say(e) })), jf("GET", "/System/Info").catch(() => null),
    call("GET", "api/admin/care/signins").catch(() => null), call("GET", "api/admin/harbor/glance" + (fresh ? "?fresh=1" : "")).catch(() => null), setupNeed(),
  ]);
  const out = [], see = (id, label) => `<a class="btn" href="#/server/${id}">${esc(label)}</a>`;
  if (!info) out.push([1, "Jellyfin isn't answering", "Nothing can play until it's back.", `<a class="btn white" href="#/server/wrong/wrongslow">Find out why</a>`]);
  if (t.failed) out.push([1, "Tower's helper isn't answering", t.failed, ""]);
  (t.apps || []).filter((a) => (a.problem ?? !a.ok) && a.status !== "Never started").forEach((a) => out.push([1, `${a.nice} isn't running right`, a.status, a.restartable ? `<button type="button" class="btn white" data-spr="${esc(a.name)}" data-nice="${esc(a.nice)}">Start it again</button>` : see("apps", "See it")]));
  if (waiting) out.push([0, "Tower needs one command", "Copy it, then paste it in Unraid's Terminal. It takes about a minute.", `<button type="button" class="btn white" data-setup="copy">Copy it</button><button type="button" class="btn" data-setup="where">Where do I paste it?</button>`]);
  (t.drives_bad || []).forEach((d) => out.push([d.words.startsWith("Failing"), `The drive ${d.name} has a problem`, d.words, see("drives", "See the drives")]));
  const quiet = leftAlone(), stuck = (t.downloads || []).filter((d) => d.stuck && !quiet.includes(`${d.app}/${d.id}`));
  if (stuck.length > 3) out.push([0, `${stuck.length} downloads are stuck`, "They stopped on the way in.", see("downloads", "See them")]);
  else stuck.forEach((d) => out.push([0, `A download is stuck: ${d.title}`, d.why || "It stopped moving.", `<button type="button" class="btn white" data-replace="${esc(d.app)}/${esc(String(d.id))}" data-title="${esc(d.title)}" data-episodes="${d.episodes || 1}">Get another copy</button><button type="button" class="btn" data-left="${esc(d.app)}/${esc(String(d.id))}">Leave it</button>`]));
  (t.disks || []).filter((d) => d.free / (d.used + d.free) < 0.05).forEach((d) => out.push([0, "Tower is nearly full", `Room for ${roomWords(d.free)}.`, see("tidy", "Biggest movies and shows")]));
  ((signs && signs.items) || []).forEach((n) => out.push([0, `${n.user} signed in on something new`, [n.device, n.away === true ? "away from home" : n.away === false ? "at home" : "", n.at ? seenAgo(n.at * 1000) : ""].filter(Boolean).join(", "), `<button type="button" class="btn white" data-sign="${esc(n.id)}">That's fine</button><button type="button" class="btn" data-sign="${esc(n.id)}" data-out="1" data-dev="${esc(n.device)}">Sign it out</button>`]));
  (t.notes || []).forEach((n) => out.push([n.light === "bad", n.t, n.go === "away" ? "People may not get in when they're not at your house." : "", see(n.go, "See why")]));
  const h = t.health || {};
  if (h.level === "warn" || h.level === "bad") out.push([h.level === "bad", h.headline, "", see("health", "See how Tower is doing")]);
  if (hbNow && hbNow.linked) (hbNow.alerts || []).forEach((x) => out.push([x.level === "red", x.title, x.text || "", ""]));
  out.sort((x, y) => y[0] - x[0]);
  spNeeds = out.length; spCount();
  return { needs: out, t };
}
const leftWords = (s) => {
  const pos = s.PlayState && s.PlayState.PositionTicks, len = s.NowPlayingItem.RunTimeTicks;
  const left = pos != null && len > pos ? Math.round((len - pos) / TICKS_PER_MIN) : null;
  return s.PlayState && s.PlayState.IsPaused ? "paused" : left == null ? "" : left < 1 ? "almost done" : left < 60 ? `${left} min left` : `${Math.floor(left / 60)} h ${left % 60} min left`;
};
const spFace = (u, size) => B.picHtml({ name: u.Name, id: u.Id, image: u.PrimaryImageTag, token: B.me.token, kids: isKidsUser(u) }, "spface", size || 200);
const isKidsUser = (u) => /^kids?$/i.test(u.Name || "") || !!(u.Policy && u.Policy.MaxParentalRating != null && !u.Policy.IsAdministrator);
const spToday = (el) => {
  el.innerHTML = `<h1 class="sph">Checking Tower…</h1>`;
  let folks = null;
  const draw = async (fresh) => {
    try {
      const [{ needs, t }, sessions] = await Promise.all([spProblems(fresh), jf("GET", "/Sessions?activeWithinSeconds=960").catch(() => [])]);
      if (!folks) folks = await users().catch(() => []);
      if (current !== "today" || !el.isConnected) return;
      // A button that's being pressed keeps its place until its answer is in
      if (el.querySelector("button:disabled")) return;
      spMood(needs.length);
      const going = (t.downloads || []).filter((d) => !d.stuck).length, stuck = (t.downloads || []).length - going;
      const free = (t.disks || []).reduce((n, d) => n + (d.free || 0), 0);
      const NUM = ["", "One thing needs", "Two things need", "Three things need", "Four things need", "Five things need", "Six things need"];
      const facts = [going ? `New things are coming in: ${spMany(going, "download")}${stuck ? `, and ${stuck} stuck.` : ", all moving."}` : "Nothing new is coming in right now.", free ? `There's room for ${roomWords(free)}.` : ""];
      const now = (sessions || []).filter((s) => s.NowPlayingItem);
      el.innerHTML = (needs.length
        ? `<h1 class="sph">${NUM[needs.length] || `${needs.length} things need`} you</h1><div class="spneeds">${needs.map(([bad, title, line, acts]) => `<div class="spneed${bad ? " bad" : ""}"><div class="n"><b>${esc(title)}</b>${line ? `<p>${esc(line)}</p>` : ""}</div>${acts ? `<div class="a">${acts}</div>` : ""}</div>`).join("")}</div>`
        : `<h1 class="sph">Tower is fine.<br>Nothing needs you.</h1><p class="spp">${facts.filter(Boolean).map(esc).join("<br>")}</p>`)
        + `<div class="spa"><a class="btn ${needs.length ? "" : "white"}" href="#/server/wrong">${needs.length ? "Something else is wrong" : "Something's wrong"}</a></div>
        <h2 class="spr"><a href="#/server/now">Watching now</a></h2>
        ${now.length ? `<div class="spw">${now.map((s) => {
          const it = s.NowPlayingItem, u = folks.find((x) => x.Id === s.UserId) || { Name: s.UserName || "Someone", Id: s.UserId };
          return `<a href="#/server/now"><span class="im" style="background-image:url('${esc(B.thumb(it, 520))}')"></span><span class="spby">${spFace(u, 100)}<span><b>${esc(u.Name)}</b><small>${esc([it.SeriesName || it.Name, leftWords(s)].filter(Boolean).join(" · "))}</small></span></span></a>`;
        }).join("")}</div>` : `<p class="spq">Nobody right now.</p>`}`;
    } catch (err) { if (current === "today") spFail(el, err); }
  };
  el.addEventListener("click", async (e) => {
    const r = e.target.closest("[data-spr]"), d = e.target.closest("[data-replace]"), l = e.target.closest("[data-left]"), s = e.target.closest("[data-sign]");
    if (r) busy(r, async () => { const a = await call("POST", `api/admin/apps/${encodeURIComponent(r.dataset.spr)}/restart`); setTimeout(() => draw(true), 1500); return a.message; });
    if (l) { localStorage.setItem(LEFT_KEY, JSON.stringify(leftAlone().concat(l.dataset.left).slice(-50))); draw(false); }
    if (d) {
      const n = Number(d.dataset.episodes || 1);
      if (!await B.ask(n > 1 ? `${d.dataset.title} is one download with all ${n} episodes in it. Throw it away and look for another copy of each episode?` : `Throw this download of ${d.dataset.title} away and look for another copy?`)) return;
      busy(d, async () => { const a = await call("POST", `api/admin/downloads/${d.dataset.replace}/replace`); setTimeout(() => draw(true), 700); return a.message; });
    }
    if (s) {
      const out = !!s.dataset.out;
      if (out && !await B.ask(`Sign out ${s.dataset.dev || "this device"}? It will need the password to come back.`)) return;
      busy(s, async () => { await call("POST", `api/admin/care/signins/${out ? "out" : "ok"}`, { id: s.dataset.sign }); setTimeout(() => draw(false), 100); return out ? "Signed it out." : "Okay, it won't show again."; });
    }
  });
  draw(true); every(15000, () => draw(false));
};

// ---------- Something's wrong ----------
const spWrong = (el, id) => {
  const one = WRONGS.find(([k]) => k === id);
  if (!one) {
    el.innerHTML = spBack("#/server", "Today") + `<h1 class="sph">What's going wrong?</h1><div class="spq6">${WRONGS.map(([k, t, s]) => `<a href="#/server/wrong/${k}"><b>${esc(t)}</b><small>${esc(s)}</small></a>`).join("")}</div>
      <div class="spa"><a class="btn" href="#/server/fixlist">Something else, tell Claude</a></div>`;
    return;
  }
  el.innerHTML = spBack("#/server/wrong", "Something's wrong") + `<p class="spk">${esc(one[1])}</p><div id="spf"><h1 class="sph">Checking…</h1><p class="spp">Tower is looking at everything that could cause this.</p></div>
    <h2 class="spr">Look closer</h2>${spToolLines(one[3])}`;
  const box = $("#spf");
  const draw = async () => {
    try {
      const c = await call("GET", `api/admin/card/${id}`);
      if (!box.isConnected) return;
      spMood(c.level === "warn" || c.level === "bad");
      box.innerHTML = `<h1 class="sph">${esc(c.headline)}</h1>${c.reason ? `<p class="spp">${esc(c.reason)}</p>` : ""}<div class="spa">${spActs(id, c.acts, true)}</div>
        <h2 class="spr">What was checked</h2><div class="spchecks">${(c.rows || []).map((r) => `<div class="${esc(r.light)}"><i>${r.light === "ok" ? "✓" : r.light === "off" ? "" : "!"}</i><span><b>${esc(r.t)}</b>${r.s ? `<small>${esc(r.s)}</small>` : ""}</span>${(r.acts || []).length ? `<span class="a">${spActs(id, r.acts)}</span>` : ""}</div>`).join("")}</div>`;
    } catch (err) {
      if (!box.isConnected) return;
      box.innerHTML = err && err.status === 404
        ? `<h1 class="sph">Tower is still learning this</h1><p class="spp">It gets the new checks by itself within the hour. Until then, these pages help.</p>`
        : `<h1 class="sph">Couldn't ask Tower</h1><p class="spp">${esc(B.say(err))}</p>`;
    }
  };
  spWireCards(box, draw);
  draw();
};

// ---------- People ----------
const dayWords = (iso) => {
  if (!iso) return "Never signed in";
  const d = new Date(iso), days = Math.round((new Date().setHours(0, 0, 0, 0) - new Date(d).setHours(0, 0, 0, 0)) / 86400000);
  return days <= 0 ? "Today" : days === 1 ? "Yesterday" : days < 7 ? d.toLocaleDateString([], { weekday: "long" }) : d.toLocaleDateString([], { month: "short", day: "numeric" });
};
// Everyone, with what they are doing, which of their TVs are behind, their hours and what they watched this week
async function spFolks() {
  const since = new Date(Date.now() - 7 * 86400000).toISOString();
  const [list, sessions, devs, rel, act, log] = await Promise.all([
    users(), jf("GET", "/Sessions?activeWithinSeconds=300").catch(() => []), jf("GET", "/Devices").catch(() => null), B.release().catch(() => null),
    call("GET", "api/activity").catch(() => null), jf("GET", `/System/ActivityLog/Entries?startIndex=0&limit=500&minDate=${encodeURIComponent(since)}&hasUserId=true`).catch(() => null),
  ]);
  const rows = versionRows(devs, rel), plays = ((log && log.Items) || []).filter((e) => e.Type === "VideoPlayback");
  return list.map((u) => {
    const mine = (sessions || []).filter((s) => s.UserId === u.Id), p = u.Policy || {};
    const devices = rows.filter((r) => r.id === u.Id), behind = devices.filter((r) => r.behind > 0);
    const watched = watchedLines(plays.filter((e) => e.UserId === u.Id)).map((x) => ({ t: x.t.replace(`${u.Name} · `, ""), s: x.s }));
    const secs = (((act && act.people) || []).find((x) => x.name === u.Name) || {}).s || 0;
    const watching = mine.some((s) => s.NowPlayingItem);
    const warn = p.IsDisabled ? "Turned off" : behind.length ? "Needs an update" : "";
    return { u, p, devices, behind, watched, secs, watching, kids: isKidsUser(u), warn, state: p.IsDisabled ? "Turned off" : watching ? "Watching now" : behind.length ? "Needs an update" : mine.length ? "Here now" : dayWords(u.LastActivityDate) };
  }).sort((a, b) => (b.u.Id === B.me.id) - (a.u.Id === B.me.id) || a.kids - b.kids || b.watching - a.watching || new Date(b.u.LastActivityDate || 0) - new Date(a.u.LastActivityDate || 0));
}
const hoursWords = (secs) => (secs < 1800 ? "" : spMany(Math.max(1, Math.round(secs / 3600)), "hour") + " this month");
const canWords = (p) => `${p.EnableRemoteAccess === false ? "Can only watch at your house" : "Can watch at home and away"}, on ${p.MaxActiveSessions ? spMany(p.MaxActiveSessions, "screen") + " at once" : "any number of screens"}`;
const behindWords = (r) => `${r.device} needs an update`;
const sayPerson = (f) => {
  const name = f.u.Name;
  const big = f.p.IsDisabled ? `${name}'s profile is turned off` : f.watching ? `${name} is watching right now` : f.behind.length ? behindWords(f.behind[0]) : f.u.LastActivityDate ? `${name} was last here ${dayWords(f.u.LastActivityDate).replace(/^(Today|Yesterday)$/, (x) => x.toLowerCase())}` : `${name} never signed in yet`;
  const hours = hoursWords(f.secs), top = f.watched[0];
  return { big, small: [hours ? `Watched ${hours}${top ? `, lately ${top.t}` : ""}.` : top ? `Lately watched ${top.t}.` : "", canWords(f.p) + "."].filter(Boolean) };
};
const newPassword = () => {
  const letters = "abcdefghjkmnpqrstuvwxyz23456789", a = new Uint32Array(8);
  crypto.getRandomValues(a); return Array.from(a, (n) => letters[n % letters.length]).join("");
};
const setPolicy = async (u, change) => {
  const full = await jf("GET", `/Users/${encodeURIComponent(u.Id)}`);
  const p = Object.assign({}, full.Policy); change(p);
  await jf("POST", `/Users/${encodeURIComponent(u.Id)}/Policy`, p);
};
const askMessage = async (btn, ids, who, text) => {
  const say = await B.askText(`Message ${who}`, "It pops up now if Glowfin is open, or the next time they open it.", text || "", { ok: "Send" });
  if (say && say.trim()) busy(btn, () => messagePeople(ids, say.trim()));
};
const spPeople = (el) => {
  el.innerHTML = `<h1 class="sph">Finding everyone…</h1>`;
  let folks = [], lit = 0;
  const say = () => {
    const f = folks[lit], box = $("#spsay"); if (!f || !box) return;
    const w = sayPerson(f);
    box.innerHTML = `<h1 class="sph">${esc(w.big)}</h1><p class="spp">${w.small.map(esc).join("<br>")}</p><div class="spa"><a class="btn white" href="#/server/person/${esc(f.u.Id)}">Open ${esc(f.u.Name)}</a><button type="button" class="btn" data-all>Message everyone</button></div>`;
    $$(".spfaces a").forEach((a, i) => a.classList.toggle("lit", i === lit));
  };
  const draw = async () => {
    try {
      folks = await spFolks();
      if (current !== "people" || !el.isConnected) return;
      lit = Math.max(0, folks.findIndex((f) => f.warn));
      el.innerHTML = `<div class="spfaces">${folks.map((f, i) => `<a href="#/server/person/${esc(f.u.Id)}" data-i="${i}">${spFace(f.u, 240)}<span><b>${esc(f.u.Name)}</b><small class="${f.warn ? "w" : ""}">${esc(f.state)}</small></span></a>`).join("")}<button type="button" id="addPerson"><span class="spplus">+</span><span><b class="lg">Add</b><b class="sm">Add someone</b></span></button></div>
        <div id="spsay"></div><div class="spmore">${spToolLines(["activity", "versions", "kidsratings"])}</div>`;
      say();
      $$(".spfaces a").forEach((a) => ["mouseenter", "focus"].forEach((ev) => a.addEventListener(ev, () => { lit = +a.dataset.i; say(); })));
    } catch (err) { if (current === "people") spFail(el, err); }
  };
  el.addEventListener("click", async (e) => {
    const all = e.target.closest("[data-all]"), add = e.target.closest("#addPerson");
    if (all) askMessage(all, folks.map((f) => f.u.Id), "everyone");
    if (!add) return;
    const name = await B.askText("Their name (this is what they type to sign in):");
    if (!name || !name.trim()) return;
    busy(add, async () => {
      const pw = newPassword();
      await jf("POST", "/Users/New", { Name: name.trim(), Password: pw });
      B.notice(`${name.trim()} is ready.\n\nUser name: ${name.trim()}\nPassword: ${pw}\n\nWrite it down: it won't show again.`);
      draw();
    });
  });
  draw();
};
const spPerson = (el, arg) => {
  const [id, part] = String(arg || "").split("_");
  el.innerHTML = spBack("#/server/people", "People") + `<div id="spone"><h1 class="sph">One moment…</h1></div>`;
  const box = $("#spone"), here = `#/server/person/${id}`;
  let f = null, libs = [];
  const main = () => {
    const u = f.u, me = u.Id === B.me.id, hours = hoursWords(f.secs), name = u.Name;
    box.innerHTML = `<div class="spone"><div class="spby">${spFace(u, 300)}<div><h1 class="sph">${esc(name)}</h1><p class="spp">${esc(f.watching ? "Watching now" : u.LastActivityDate ? `Last here ${dayWords(u.LastActivityDate).replace(/^(Today|Yesterday)$/, (x) => x.toLowerCase())}` : "Never signed in")}${hours ? `<br>${esc(hours)}` : ""}</p></div></div>
      <div class="spls">${[
        { t: "Devices", v: f.behind.length ? `${f.behind[0].device} needs an update` : f.devices.length ? `${f.devices.length}, all up to date` : "None yet", warn: f.behind.length, to: `${here}_devices` },
        { t: `What ${name} can do`, v: `${f.p.IsDisabled ? "Turned off" : f.p.EnableRemoteAccess === false ? "At your house only" : "Home and away"}, ${f.p.MaxActiveSessions ? spMany(f.p.MaxActiveSessions, "screen") : "any screens"}`, warn: f.p.IsDisabled, to: `${here}_can` },
        { t: `What ${name} watched`, v: f.watched[0] ? f.watched[0].t : "Nothing this week", to: `${here}_watched` },
        f.kids ? { t: "Kids titles with no rating", v: "", to: "#/server/kidsratings" } : null,
        { t: "Send a message", at: 'data-p="message"' }, { t: "New password", at: 'data-p="password"' }, { t: "Sign out everywhere", at: 'data-p="signout"' },
        me ? null : { t: `Remove ${name}`, at: 'data-p="remove"' },
      ].filter(Boolean).map(spLine).join("")}</div></div>`;
  };
  const title = (t) => `<h1 class="sph">${esc(t)}</h1>`;
  const parts = {
    devices: () => {
      box.innerHTML = title(`${f.u.Name}'s devices`) + `<div class="spls">${f.devices.map((r) => `<div class="spl tall still"><span class="n">${esc(r.device)}<small>Glowfin ${esc(r.version || "?")}, last on ${esc(seenAgo(r.seen))}</small></span><span class="v">${r.behind > 0 ? "<i></i>" : ""}${esc(r.behind == null ? "" : r.behind ? `${r.behind}${r.plus ? "+" : ""} behind` : "Up to date")}</span></div>`).join("") || `<p class="spq">No Glowfin TVs or phones have connected yet.</p>`}</div>${f.behind.length ? `<div class="spa"><button type="button" class="btn white" data-p="nudge">Ask ${esc(f.u.Name)} to update</button></div>` : ""}`;
    },
    watched: () => {
      box.innerHTML = title(`What ${f.u.Name} watched this week`) + (f.watched.length ? `<div class="spls">${f.watched.map((x) => `<div class="spl tall still"><span class="n">${esc(x.t)}<small>${esc(x.s)}</small></span></div>`).join("")}</div>` : `<p class="spp">Nothing this week.</p>`);
    },
    can: () => {
      const p = f.p, rows = ALLOWED.filter((r) => r.key !== "IsDisabled" || f.u.Id !== B.me.id);
      const tick = (type, value, on, t, s) => `<label class="spl${s ? " tall" : ""}"><span class="n">${esc(t)}${s ? `<small>${esc(s)}</small>` : ""}</span><input class="spsw" type="checkbox" data-${type}="${esc(value)}" ${on ? "checked" : ""}></label>`;
      box.innerHTML = title(`What ${f.u.Name} can do`) + `<div class="spls">${rows.map((r) => tick("may", r.key, r.flip ? !p[r.key] : p[r.key] !== false && p[r.key] != null, r.t, r.s.replace("{name}", f.u.Name))).join("")}
        ${spLine({ t: "Screens at the same time", v: p.MaxActiveSessions ? String(p.MaxActiveSessions) : "No limit", at: 'data-p="screens"' })}</div>
        <h2 class="spr">Libraries ${esc(f.u.Name)} can see</h2><div class="spls">${libs.map((l) => tick("lib", l.Id, p.EnableAllFolders || (p.EnabledFolders || []).includes(l.Id), l.Name)).join("")}</div>`;
    },
  };
  const draw = async () => {
    try {
      const need = part === "can" ? jf("GET", "/Library/MediaFolders?isHidden=false").then((r) => (r && r.Items) || []) : [];
      const [all, l] = await Promise.all([spFolks(), need]);
      f = all.find((x) => x.u.Id === id); libs = l;
      if (current !== "person" || !box.isConnected) return;
      if (!f) return B.go("#/server/people");
      if (parts[part]) { $(".spback", el).outerHTML = spBack(here, f.u.Name); parts[part](); } else main();
    } catch (err) { if (current === "person") spFail(box, err); }
  };
  // A switch saves by itself, and goes back when Tower says no
  box.addEventListener("change", (e) => {
    const c = e.target.closest(".spsw"); if (!c) return;
    const row = ALLOWED.find((r) => r.key === c.dataset.may);
    c.disabled = true;
    setPolicy(f.u, (pol) => {
      if (row) {
        pol[row.key] = row.flip ? !c.checked : c.checked;
        if (!pol.EnableContentDeletion) pol.EnableContentDeletionFromFolders = [];
        if ("EnableLiveTvManagement" in pol && !pol.EnableLiveTvAccess) pol.EnableLiveTvManagement = false;
      } else {
        const ids = $$(".spsw[data-lib]:checked", box).map((x) => x.dataset.lib);
        pol.EnableAllFolders = ids.length === libs.length;
        pol.EnabledFolders = pol.EnableAllFolders ? [] : ids;
      }
    }).then(() => B.toast("Saved."), (err) => { c.checked = !c.checked; B.toast(B.say(err)); }).finally(() => { c.disabled = false; });
  });
  box.addEventListener("click", async (e) => {
    const b = e.target.closest("[data-p]"); if (!b || !f) return;
    const u = f.u, what = b.dataset.p;
    if (what === "message") askMessage(b, [u.Id], u.Name);
    if (what === "nudge") askMessage(b, [u.Id], u.Name, UPDATE_MESSAGE);
    if (what === "screens") {
      const v = await B.askText(`How many screens can ${u.Name} watch on at once?`, "0 means no limit.", String(f.p.MaxActiveSessions || 0));
      if (v == null || !/^\d+$/.test(v.trim())) return;
      busy(b, async () => { await setPolicy(u, (p) => { p.MaxActiveSessions = +v.trim(); }); draw(); return "Saved."; });
    }
    if (what === "password") {
      if (!await B.ask(`Give ${u.Name} a new password? Their old one stops working.`)) return;
      busy(b, async () => {
        const pw = newPassword(), body = { NewPw: pw, ResetPassword: false };
        try { await jf("POST", `/Users/Password?userId=${encodeURIComponent(u.Id)}`, body); }
        catch (err) { await jf("POST", `/Users/${encodeURIComponent(u.Id)}/Password`, body); } // older Jellyfin
        B.notice(`${u.Name}'s new password: ${pw}`);
      });
    }
    if (what === "signout") {
      if (!await B.ask(`Sign ${u.Name} out on every TV, phone and browser?${u.Id === B.me.id ? " (Not this page.)" : ""}`)) return;
      busy(b, async () => {
        // Jellyfin lists every device the person may use (one row per signed-in account), and deleting a device id signs
        // out everyone on it. Profiles on one Glowfin TV share an id, so only devices this person is signed in on are
        // used, and ones someone else is also signed in on are left alone.
        const d = await jf("GET", "/Devices"), rows = (d && d.Items) || [], mine = "benflix-web-" + B.me.device;
        const shared = new Set(rows.filter((x) => x.LastUserId && x.LastUserId !== u.Id).map((x) => x.Id));
        const ids = [...new Set(rows.filter((x) => x.Id && x.Id !== mine && x.LastUserId === u.Id).map((x) => x.Id))];
        const go = ids.filter((x) => !shared.has(x)), skipped = ids.length - go.length;
        let n = 0;
        for (const x of go) { try { await jf("DELETE", `/Devices?id=${encodeURIComponent(x)}`); n++; } catch (err) {} }
        return `Signed out on ${spMany(n, "device")}.` + (skipped ? ` ${skipped} left alone because other people are signed in there too.` : "");
      });
    }
    if (what === "remove") {
      if (!await B.ask(`Remove ${u.Name}'s account? Their watch history goes too. This can't be undone.`)) return;
      busy(b, async () => { await jf("DELETE", `/Users/${encodeURIComponent(u.Id)}`); B.go("#/server/people"); return `${u.Name} was removed.`; });
    }
  });
  draw();
};

// ---------- Library ----------
const lookForNew = async () => { await jf("POST", "/Library/Refresh"); return "Looking for new files. New things show up as they're found."; };
const spLibrary = (el) => {
  el.innerHTML = `<h1 class="sph">Counting…</h1>`;
  const draw = async () => {
    try {
      const weekAgo = Date.now() - 7 * 86400000;
      const [c, recent, t, miss, test] = await Promise.all([
        jf("GET", "/Items/Counts"),
        jf("GET", `/Items?userId=${encodeURIComponent(B.me.id)}&IncludeItemTypes=Movie,Episode&Recursive=true&SortBy=DateCreated&SortOrder=Descending&Fields=DateCreated&Limit=500&EnableImages=false&EnableUserData=false`).catch(() => null),
        tower(false).catch(() => ({})), call("GET", "api/admin/card/missing").catch(() => null), call("GET", "api/admin/care/playtest").catch(() => null),
      ]);
      if (current !== "library" || !el.isConnected) return;
      const added = ((recent && recent.Items) || []).filter((i) => new Date(i.DateCreated) > weekAgo).length;
      const free = (t.disks || []).reduce((n, d) => n + d.free, 0), used = (t.disks || []).reduce((n, d) => n + d.used, 0);
      const going = (t.downloads || []).length, stuck = (t.downloads || []).filter((d) => d.stuck).length, broken = ((test && test.broken) || []).length;
      const lines = [
        { t: "Coming in", v: stuck ? `${stuck} stuck` : going ? `${going}, all moving` : "Nothing right now", warn: stuck, to: "#/server/downloads" },
        miss && miss.count ? { t: "Missing episodes", v: String(miss.count), to: "#/server/missing" } : null,
        broken ? { t: "Videos that need a look", v: String(broken), warn: true, to: "#/server/playtest" } : null,
        { t: "Posters to fix", id: "posters", to: "#/server/posters" }, { t: "Biggest movies and shows", to: "#/server/tidy" }, { t: "Find a better copy", to: "#/server/find" }, { t: "Music files", to: "#/server/musicfiles" }, { t: "Look in one library", to: "#/server/scanone" },
      ].filter(Boolean);
      el.innerHTML = `<h1 class="sph">${free ? `Room for ${roomWords(free)}` : "Your library"}</h1>${free ? `<div class="spbar" role="img" aria-label="${Math.round(100 * used / (used + free))}% used"><i style="width:${Math.round(100 * used / (used + free))}%"></i></div>` : ""}
        <p class="spp">${esc(`${spMany(c.MovieCount || 0, "movie")} and ${spMany(c.SeriesCount || 0, "show")}. ${added >= 500 ? "500+" : added} new this week.`)}</p>
        <div class="spa"><button type="button" class="btn white" id="spscan">Look for new files</button></div><div class="spls">${lines.map(spLine).join("")}</div>`;
      $("#spscan").onclick = (e) => busy(e.currentTarget, lookForNew);
    } catch (err) { if (current === "library") spFail(el, err); }
  };
  draw();
};

// ---------- Tower ----------
const upWords = (s) => (s == null ? "Tower is running" : s >= 86400 ? `Running well for ${spMany(Math.floor(s / 86400), "day")}` : `Running well for ${spMany(Math.max(1, Math.floor(s / 3600)), "hour")}`);
const spTower = (el) => {
  el.innerHTML = `<h1 class="sph">Checking Tower…</h1>`;
  const card = (n) => call("GET", `api/admin/card/${n}`).catch(() => null);
  const draw = async () => {
    try {
      const [t, hb, self, crash, waiting, dr] = await Promise.all([tower(false), call("GET", "api/admin/harbor/glance").catch(() => null), card("byitself"), card("crashes"), setupNeed(), call("GET", "api/admin/drives").catch(() => null)]);
      if (current !== "tower" || !el.isConnected) return;
      const apps = t.apps || [], down = apps.filter((a) => (a.problem ?? !a.ok) && a.status !== "Never started"), tl = (hb && hb.tiles) || {}, h = t.health || {}, sick = h.level === "warn" || h.level === "bad";
      const drives = (dr && dr.drives) || [], badDrives = drives.filter((d) => !d.ok).length, off = ((self && self.rows) || []).filter((r) => !r.on).length, jobs = ((self && self.rows) || []).length;
      const facts = [tl.cpu_temp != null ? `${tl.cpu_temp}°` : "", t.cpu == null ? "" : t.cpu >= 85 ? "very busy" : t.cpu >= 50 ? "a bit busy" : "not busy"].filter(Boolean);
      const power = tl.power === "mains" ? "plugged into the wall" : tl.power === "battery" ? "running on its battery" : "";
      const line = facts.concat(power || []).join(", ").replace(/, ([^,]*)$/, facts.length + !!power > 2 ? ", and $1" : " and $1");
      spMood(down.length || sick || badDrives || waiting);
      el.innerHTML = `<h1 class="sph">${esc(sick ? h.headline : upWords(t.up_seconds))}</h1><p class="spp">${esc(line ? line.charAt(0).toUpperCase() + line.slice(1) + "." : "")}</p><div class="spls">${[
        { t: "Apps", v: !t.apps ? "" : down.length ? `${down.length} need${down.length === 1 ? "s" : ""} you` : `All ${apps.filter((a) => a.running).length} running`, warn: down.length, to: "#/server/apps" },
        { t: "Drives", v: !drives.length ? "" : badDrives ? `${badDrives} with warning signs` : drives.length === 1 ? "Healthy" : `All ${drives.length} healthy`, warn: badDrives, to: "#/server/drives" },
        { t: "What Tower does by itself", v: !jobs ? "" : off ? `${jobs - off} of ${jobs} on` : `${jobs} jobs, all on`, warn: self && self.level === "warn", to: "#/server/byitself" },
        { t: "What happened lately", v: crash ? crash.headline : "", to: "#/server/lately" },
        { t: "Setup and add-ons", v: waiting ? "Needs one command" : "Up to date", warn: waiting, to: "#/server/setupall" },
        { t: "Restart", to: "#/server/restart" },
      ].map(spLine).join("")}</div>`;
    } catch (err) { if (current === "tower") spFail(el, err); }
  };
  draw(); every(30000, draw);
};
// Seven jobs, one switch each. A row opens the page with everything about that job
const spByItself = (el) => {
  el.innerHTML = spBack("#/server/tower", "Tower") + `<h1 class="sph">What Tower does by itself</h1><div id="spj"><p class="spp">Asking Tower…</p></div><h2 class="spr">More</h2>${spToolLines(["healthfix", "onepace", "specialsbonus", "groups", "chores"])}`;
  const box = $("#spj");
  const draw = async () => {
    try {
      const c = await call("GET", "api/admin/card/byitself");
      if (!box.isConnected) return;
      box.innerHTML = `<div class="spls">${c.rows.map((r) => { const a = r.acts[0]; return `<div class="spl"><a class="n" href="${esc(spotHash(r.go))}">${esc(r.t)}</a><span class="v">${r.light === "warn" || r.light === "bad" ? "<i></i>" : ""}${esc(r.s)}</span><button type="button" class="spsw" role="switch" aria-checked="${!!r.on}" aria-label="${esc(r.t)}" data-spc="byitself" data-do="${esc(a.do)}"${a.ask ? ` data-sure="${esc(a.ask)}"` : ""}></button></div>`; }).join("")}</div>`;
    } catch (err) {
      if (box.isConnected) box.innerHTML = err && err.status === 404 ? spToolLines(["updates", "unstick", "dockerspace", "tvready", "animemovies", "playtest", "backup"]) : `<p class="spp">${esc(B.say(err))}</p>`;
    }
  };
  spWireCards(box, draw);
  draw();
};
const spList = (word, up, title, ids) => ({ word, draw: (el) => { el.innerHTML = spBack(`#/server/${up}`, "Tower") + `<h1 class="sph">${esc(title)}</h1>` + spToolLines(ids); } });
const spRestart = (el) => {
  el.innerHTML = spBack("#/server/tower", "Tower") + `<h1 class="sph">Restart</h1><div class="spls">
    ${spLine({ t: "Restart Jellyfin", sub: "Fixes most odd problems. Anyone watching is stopped for about a minute.", at: 'id="spjf"' })}
    ${spLine({ t: "Restart one app", sub: "Pick it from the list of apps.", to: "#/server/apps" })}
    <div class="spl tall still"><span class="n">Restart all of Tower<small>Open Unraid, then Main, and press Reboot at the bottom. It takes about five minutes.</small></span></div></div>`;
  $("#spjf").onclick = async (e) => {
    const b = e.currentTarget;
    if (!await B.ask("Restart Jellyfin now? Everyone watching is cut off for about a minute.")) return;
    busy(b, async () => { await jf("POST", "/System/Restart"); return "Jellyfin is restarting. Give it a minute."; });
  };
};
// Drives: how healthy each one is, then what is on it
const driveHealth = PAGES.drives;
PAGES.drives = (el) => {
  el.innerHTML = `<div id="spd1"></div><h2 class="spr">What's on each drive</h2><div id="spd2"></div>`;
  driveHealth($("#spd1")); cardPage("drivemap", $("#spd2"));
};

const SRV_PAGES = {
  today: { word: "today", draw: spToday }, wrong: { word: "today", draw: spWrong },
  people: { word: "people", draw: spPeople }, person: { word: "people", draw: spPerson },
  library: { word: "library", draw: spLibrary },
  tower: { word: "tower", draw: spTower }, byitself: { word: "tower", draw: spByItself }, restart: { word: "tower", draw: spRestart },
  lately: spList("tower", "tower", "What happened lately", ["health", "week", "crashes", "diary"]),
  setupall: spList("tower", "tower", "Setup and add-ons", ["setup", "addons", "booklists", "livetv", "webversion", "try", "jellyfin"]),
};
