/* Benflix web: the Server page (main profile only). Laid out like Jellyfin's dashboard (Ben 2026-12-16): one list
   down the left with every page in it, and the Dashboard first. Everything the old Tools website did lives here. */
"use strict";

const call = (m, p, b) => B.call(m, p, b);
const jf = (m, p, b) => B.jf(m, p, b);
const tower = (fresh) => call("GET", "api/admin/tower" + (fresh ? "?fresh=1" : ""));
const every = (ms, fn) => B.every(ms, fn);
let current = null; // which tool page is showing (pages stop drawing when you move on)

function pct(v) { return v == null ? "–" : v + "%"; }
function barClass(v) { return v >= 90 ? "bad" : v >= 75 ? "warn" : ""; }
function bytes(n) {
  if (n == null) return "–";
  const u = ["B", "KB", "MB", "GB", "TB", "PB"]; let i = 0;
  while (n >= 1024 && i < u.length - 1) { n /= 1024; i++; }
  return (n >= 100 || i === 0 ? Math.round(n) : n.toFixed(1)) + " " + u[i];
}
function tile(k, v, barValue) {
  const bar = barValue == null ? "" : `<div class="bar"><i class="${barClass(barValue)}" style="width:${Math.min(100, barValue)}%"></i></div>`;
  return `<div class="tile"><div class="k">${esc(k)}</div><div class="v">${esc(v)}</div>${bar}</div>`;
}
function problemsNote(list) { return (list || []).map((p) => `<div class="note">${esc(p)}</div>`).join(""); }
function loading(text) { return `<div class="list"><div class="empty">${esc(text || "Loading…")}</div></div>`; }
B.notice = (text) => B.ask(text, "", "OK", "Close");

const PAGES = {};
// Tower cards (benflix_keeper.py): jobs, safety copy, away check, Test drive and the Fix list all come in one shape, drawn here once.
// {level, headline, reason, acts: [{label, do}], rows: [{light, t, s, acts}]}
const cardLight = (l) => (l === "ok" ? "" : l === "warn" ? "warn" : l === "bad" ? "bad" : "off");
const cardActs = (name, acts, white) => (acts || []).map((a, i) => `<button class="btn small ${white && i === 0 && !a.ask ? "white" : ""}" data-card="${esc(name)}" data-do="${esc(a.do)}"${a.ask ? ` data-sure="${esc(a.ask)}"` : ""}>${esc(a.label)}</button>`).join("");
// Some buttons come with a question from Tower ("Update Tower's apps now?"): it is asked before anything happens
const cardSure = async (b) => !b.dataset.sure || !!await B.ask(b.dataset.sure);
// Where Jellyfin's own pages live, seen from this browser: the same machine at home, the internet name when away
function jellyfinPage(c) {
  const host = location.hostname, port = c.port || 8096;
  const home = /^[\d.]+$/.test(host) || !host.includes(".") || host.includes(":");
  return (home || !c.internet ? `http://${host.includes(":") ? `[${host}]` : host}:${port}` : String(c.internet).replace(/\/+$/, "")) + "/web/";
}
// Server > Health "Last 24 hours" (Ben 2026-11-22): a small line from a row's "spark" numbers (null = no reading)
function sparkSvg(points) {
  const have = points.filter((v) => typeof v === "number");
  if (have.length < 2) return "";
  const lo = Math.min(...have), hi = Math.max(...have), span = hi - lo || 1, n = points.length - 1 || 1;
  let d = "", pen = false;
  points.forEach((v, i) => {
    if (typeof v !== "number") { pen = false; return; }
    d += `${pen ? "L" : "M"}${(i * 100 / n).toFixed(1)} ${(32 - (v - lo) * 28 / span).toFixed(1)} `;
    pen = true;
  });
  return `<svg class="spark" viewBox="0 0 100 36" preserveAspectRatio="none" role="img" aria-label="Graph of the last 24 hours, from ${lo} to ${hi}" style="display:block;width:100%;max-width:560px;height:40px;margin-top:6px"><path d="${d.trim()}" fill="none" stroke="var(--blue,#7AA7FF)" stroke-width="1.6" vector-effect="non-scaling-stroke" stroke-linejoin="round" stroke-linecap="round"/></svg>`;
}
function cardHtml(name, c, opts) {
  opts = opts || {};
  const rows = (c.rows || []).slice(0, opts.max || 999);
  // A row can start a small group of its own (r.head, Game streaming's "Rules")
  const list = rows.map((r) => `${r.head ? `<div class="card-head">${esc(r.head)}</div>` : ""}<div class="item"><span class="dot ${cardLight(r.light)}"></span><div class="grow"><div class="t">${esc(r.t)}</div><div class="s">${esc(r.s || "")}</div>${r.spark ? sparkSvg(r.spark) : ""}${r.pic && /^api\/report\/picture\/\d+\.jpg$/.test(r.pic) && B.me ? `<a target="_blank" rel="noopener" href="${esc(r.pic)}?api_key=${encodeURIComponent(B.me.token)}"><img class="report-pic" src="${esc(r.pic)}?api_key=${encodeURIComponent(B.me.token)}" alt="Picture of the screen" loading="lazy" style="display:block;max-width:320px;width:100%;border-radius:8px;margin-top:8px"></a>` : ""}</div><div class="acts">${cardActs(name, r.acts, true)}${r.copy ? `<button class="btn small" data-copy="${esc(r.copy)}">${esc(r.copy_label || "Copy for Claude")}</button>` : ""}${r.link ? `<a class="btn small" target="_blank" rel="noopener" href="${esc(jellyfinPage(c) + r.link)}">Open in Jellyfin</a>` : ""}</div></div>`).join("");
  const copy = c.copy ? `<button class="btn small" data-copy="${esc(c.copy)}">${esc(c.copy_label || "Copy the list for Claude")}</button>` : ""
  // A card can carry one web address to open (the Fix list's "Send to Claude"), always in a new tab
  const open = c.url && /^https:\/\//.test(c.url) ? `<a class="btn small" target="_blank" rel="noopener" href="${esc(c.url)}">${esc(c.url_label || "Open")}</a>` : "";
  // Report this page (R5, Ben 2026-12-18): the Fix list saves as one file with every picture, to drop into Claude
  const file = c.file && /^api\/admin\/card\/[a-z]+\/file$/.test(c.file) ? `<button class="btn small white" data-file="${esc(c.file)}">${esc(c.file_label || "Save as a file")}</button>` : "";
  const banner = opts.plain ? "" : `<div class="srv-banner ${c.level === "ok" ? "" : c.level === "bad" ? "bad" : "warn"}"${c.level === "off" ? ' style="background:var(--pg2);border-color:var(--line);--c:#5A5E6B"' : ""}><div class="h"><span class="big-dot"></span>${esc(c.headline || "")}</div>${c.reason ? `<div class="r">${esc(c.reason)}</div>` : ""}${(c.acts || []).length || copy || open || file ? `<div class="pills">${file}${open}${copy}${cardActs(name, c.acts, !file)}</div>` : ""}</div>`;
  return banner + (list ? `<div class="list">${list}</div>` : "");
}
// Save as a file: Tower makes the page, the browser saves it (Downloads folder)
function saveCardFile(btn) {
  B.busy(btn, async () => {
    const f = await call("GET", btn.dataset.file);
    const url = URL.createObjectURL(new Blob([f.html], { type: "text/html" }));
    const a = document.createElement("a");
    a.href = url; a.download = f.name || "glowfin-fix-list.html";
    document.body.appendChild(a); a.click(); a.remove();
    setTimeout(() => URL.revokeObjectURL(url), 60000);
    return `Saved ${a.download} in your Downloads. Drop it into Claude, then press Clear what's sent.`;
  });
}
// One page for a card: loads it, redraws after a button, and again every 20 seconds while it's open
function cardPage(name, el, into, onCard) {
  const box = into || el;
  const draw = async () => {
    try {
      const c = await call("GET", `api/admin/card/${name}`);
      if (!box.isConnected) return;
      if (onCard) onCard(c);
      box.innerHTML = (into ? "" : `<p class="sub">${esc(c.intro || "")}</p>`) + cardHtml(name, c);
    } catch (err) { if (box.isConnected) box.innerHTML = `<div class="note">${esc(B.say(err))}</div>`; }
  };
  box.addEventListener("click", async (e) => {
    const b = e.target.closest("[data-card]"), cp = e.target.closest("[data-copy]");
    if (cp) { B.copy(cp.dataset.copy); return; }
    const fl = e.target.closest("[data-file]");
    if (fl) { saveCardFile(fl); return; }
    if (!b || b.dataset.card !== name) return;
    e.stopPropagation();
    if (!await cardSure(b)) return;
    busy(b, async () => { const r = await call("POST", `api/admin/card/${name}/do`, { do: b.dataset.do }); setTimeout(draw, 600); setTimeout(draw, 4000); return (r && r.message) || "Done."; });
  });
  box.innerHTML = loading();
  // A folded part (Health) only needs its headline, so it asks less often
  let at = Date.now();
  draw(); every(20000, () => { if (box.closest("details:not([open])") && Date.now() - at < 55000) return; at = Date.now(); draw(); });
}
PAGES.backup = (el) => cardPage("backup", el);
PAGES.away = (el) => cardPage("away", el);
// Ben's picks, 2026-11-22: Jellyfin's add-ons, its converting settings, and shortcuts to what stays in Jellyfin
PAGES.addons = (el) => cardPage("addons", el);
// Ben 2026-11-22: anime movies that belong to a show go into its Specials (benflix_specials.py on Tower)
PAGES.animemovies = (el) => cardPage("animemovies", el);
PAGES.onepace = (el) => cardPage("onepace", el);
PAGES.specialsbonus = (el) => cardPage("specialsbonus", el);
// Ben 2026-12-15: Sonarr's missing list split in two, real episodes first and specials apart (benflix_extras.py)
PAGES.missing = (el) => cardPage("missing", el);
// Idea Box 30 (benflix_nightwatch.py): which drive each title is on, night updates, skipped release groups
PAGES.drivemap = (el) => cardPage("drivemap", el);
PAGES.updates = (el) => cardPage("updates", el);
// Batch list 1 (D2, benflix_unstick.py): an app that stops answering gets one restart by itself
PAGES.unstick = (el) => cardPage("unstick", el);
// Batch list 2 (H1, benflix_dockerspace.py): old app versions and big logs cleared at night, docker.img warning
PAGES.dockerspace = (el) => cardPage("dockerspace", el);
PAGES.groups = (el) => cardPage("groups", el);
PAGES.convert = (el) => cardPage("convert", el);
// Batch list 1 (A3 + A4, benflix_tvready.py): a sound track every TV plays, word subtitles from picture ones
PAGES.tvready = (el) => cardPage("tvready", el);
PAGES.jellyfin = (el) => cardPage("jellyfin", el);
// Games "Download or Stream", piece 3 (Ben 2026-12-22, benflix_gamestream.py): what is playing, how busy Tower is, the rules
PAGES.gamestream = (el) => cardPage("gamestream", el);
// Server > Health (Ben's picks, 2026-11-22, benflix_health.py): Tower's parts, the black box, the crash notebook and
// the changes diary, all as Tower cards on one page
const HEALTH_CARDS = [["health", ""], ["healthparts", "Parts"], ["health24", "Last 24 hours"], ["healthfix", "Warn me and fix it"], ["crashes", "Crash notebook"], ["diary", "Changes diary"], ["smallproblems", "Small problems this week"], ["speed", "Speed"], ["apphealth", "Glowfin problems"], ["devicechecks", "Device checks"], ["gamechecks", "Game checks"], ["sources", "Outside sites"]];
// Full check batch 10 (Ben 2026-12-21): how Tower is doing now stays open; every other part is one line with its dot and
// headline, and opens when you press it. The ones you open stay open while you move around the Server page.
const healthOpen = new Set();
PAGES.health = (el) => {
  el.innerHTML = `<p class="sub">How Tower's parts are doing, and what happened just before a crash.</p>` + HEALTH_CARDS.map(([n, t]) => t
    ? `<details class="srv-fold" id="hf-${n}" ${healthOpen.has(n) ? "open" : ""}><summary><span class="dot off"></span><span class="ft">${esc(t)}</span><span class="fw"></span>${B.I("down")}</summary><div id="hc-${n}"></div></details>`
    : `<div id="hc-${n}"></div>`).join("");
  HEALTH_CARDS.forEach(([n, t]) => {
    const fold = t && el.querySelector(`#hf-${n}`);
    if (fold) fold.addEventListener("toggle", () => { if (fold.open) healthOpen.add(n); else healthOpen.delete(n); });
    cardPage(n, el, el.querySelector(`#hc-${n}`), fold ? (c) => {
      fold.querySelector("summary .dot").className = `dot ${cardLight(c.level)}`;
      fold.querySelector(".fw").textContent = c.headline === t ? "" : c.headline || "";
    } : null);
  });
};
// Redesign 2 (Server and Settings, approved sv2-glance): the five sections sit on the doors' side menu
// (js/doors.js draws it). Overview puts the answer first; Tools are grouped by job in five tiles.
const TOOL_GROUPS = [
  { id: "tlib", label: "Library", icon: "film", line: "The library checkup, posters and better copies", subs: [["missing", "Missing episodes"], ["tidy", "Checkup"], ["animemovies", "Anime movies"], ["onepace", "One Pace"], ["specialsbonus", "Specials & bonus"], ["groups", "Skipped groups"], ["posters", "Fix posters"], ["find", "Find copies"], ["playtest", "Play test"]] },
  { id: "tdl", label: "Downloads", icon: "dl", line: "What's downloading, and stuck ones", subs: [["downloads", "Downloads"]] },
  { id: "tppl", label: "People", icon: "user", line: "Messages, Glowfin versions, Kids ratings and Kids games", subs: [["messages", "Messages"], ["versions", "Versions"], ["kidsratings", "Kids ratings"], ["kidsgames", "Kids games"]] },
  { id: "tfix", label: "Playback fixes", icon: "play", line: "Tidy track names, games that didn't start, game streaming, converting", subs: [["devicecheck", "Check this browser"], ["tracks", "Track names"], ["gameproblems", "Games that didn't start"], ["gamestream", "Game streaming"], ["convert", "Converting"], ["tvready", "TV sound and subtitles"]] },
  { id: "ttower", label: "Tower", icon: "server", line: "Setup command, apps, drive health, jobs, safety copy, away check", subs: [["setup", "Setup command"], ["apps", "Apps"], ["drives", "Drive health"], ["drivemap", "What's on each drive"], ["updates", "Night updates"], ["unstick", "Stuck apps"], ["dockerspace", "App space"], ["chores", "Jobs and restart"], ["backup", "Safety copy"], ["away", "Away check"], ["addons", "Jellyfin add-ons"], ["livetv", "Live TV lists"], ["booklists", "Lists and keys"], ["webversion", "Web version"], ["jellyfin", "Rarely needed"]] },
];
const SECTIONS = [
  // Polish round 4 L3: the first small choice is "At a glance", so the page never says "Overview" twice
  { id: "overview", label: "Overview", subs: [["overview", "At a glance"], ["week", "This week"], ["problems", "Problems"]] },
  { id: "watching", label: "Watching", subs: [["now", "Right now"], ["activity", "Activity"]] },
  { id: "library", label: "Library", subs: [["library", "Library"]] },
  { id: "people", label: "People", subs: [["people", "People"]] },
  { id: "health", label: "Health", subs: [["health", "Health"]] },
  { id: "tools", label: "Tools", subs: TOOL_GROUPS.flatMap((t) => t.subs) },
];
// Server redesign (Ben 2026-11-28): every tool is a tile on Tools with a short line, and opens on its own page
const TOOL_LINES = {
  missing: "Real episodes you still need, specials kept apart",
  tidy: "Missing episodes, weak copies and other gaps", animemovies: "Anime movies into their shows", onepace: "Sort One Pace into its seasons",
  specialsbonus: "Specials and bonus videos for shows", posters: "Missing, blurry or wrong-shaped posters", find: "Look for better copies", playtest: "Night-time play test", groups: "Uploaders skipped after two bad copies",
  drivemap: "If a drive dies, what was on it", updates: "Tower's apps update one at a time", unstick: "An app that stops answering gets a restart", dockerspace: "Old app versions and big logs, cleared at night",
  downloads: "What's downloading, and stuck ones",
  messages: "Send a note to someone's screen", versions: "Who needs to update", kidsratings: "Kids titles with no rating", kidsgames: "Which games Kids can play",
  devicecheck: "Find problems here, then a report for Claude", tracks: "Sound and subtitle names that read well", gameproblems: "Games that failed to open", gamestream: "Games Tower plays and sends to your TV", convert: "How Tower converts for your TVs", tvready: "Files every TV plays, fixed at night",
  setup: "Tower's setup and updates", apps: "Sonarr, Radarr and the rest", drives: "Warning signs on Tower's drives", chores: "Jellyfin's chores, and restarting it",
  backup: "A copy of Glowfin's settings", away: "Can people reach Tower from outside", addons: "Add-ons and their updates", livetv: "The free Live TV lists",
  booklists: "Lists and keys for Books", webversion: "This browser Glowfin", jellyfin: "These stay in Jellyfin",
};
// Server like Jellyfin's dashboard (Ben 2026-12-16, D1): one list down the left, under six small headings, with
// every page in it by name. Each line is [section, page, name]; the addresses (#/server/section/page) did not change.
const toolLine = (id) => ["tools", id, (TOOL_GROUPS.flatMap((t) => t.subs).find(([x]) => x === id) || [id, id])[1]];
const NAV = [
  { label: "Server", items: [["overview", "overview", "Dashboard"], ["overview", "week", "This week"], ["overview", "problems", "Problems"], ["health", "health", "Health"]] },
  { label: "Watching", items: [["watching", "now", "Right now"], ["watching", "activity", "Activity"]] },
  { label: "People", items: [["people", "people", "People"]].concat(["messages", "versions", "kidsratings", "kidsgames"].map(toolLine)) },
  { label: "Library", items: [["library", "library", "Library"]].concat(["downloads", "missing", "tidy", "posters", "find", "specialsbonus", "animemovies", "onepace", "groups", "playtest"].map(toolLine)) },
  { label: "Playback", items: ["devicecheck", "tracks", "convert", "tvready", "gameproblems", "gamestream"].map(toolLine) },
  { label: "Tower", items: TOOL_GROUPS.find((g) => g.id === "ttower").subs.map(([id]) => toolLine(id)) },
];
// D4 "Find a tool": extra words a page answers to, besides its name and its short line
const FIND_WORDS = {
  overview: "dashboard home front status scan restart", week: "week report summary", problems: "problems reports errors log", health: "health crash heat parts memory power black box",
  now: "watching now streams playing pause", activity: "activity hours who watched", people: "people users accounts passwords limits screens", library: "library scan folders space movies shows",
  downloads: "downloads stuck sonarr radarr", gamestream: "game streaming stream games cloud moonlight wolf ps2 playstation gamecube wii", apps: "apps docker restart", unstick: "stuck apps restart", chores: "jobs chores restart jellyfin tasks", backup: "backup safety copy",
  away: "away outside internet remote", versions: "versions update out of date", setup: "setup command terminal helper", drives: "drives disks smart", posters: "posters pictures art",
};
const NAV_GROUP = {};
NAV.forEach((g) => g.items.forEach(([, id]) => { NAV_GROUP[id] = g.label; }));
const SUB_HOME = {};
SECTIONS.forEach((s) => s.subs.forEach(([id]) => { SUB_HOME[id] = s.id; }));
// Settings' "Find a setting" finds these pages too (full check 9C, Ben 2026-12-21)
B.serverPages = () => NAV.flatMap((g) => g.items.map(([s, id, name]) => ({ label: name, words: `${TOOL_LINES[id] || ""} ${FIND_WORDS[id] || ""}`.toLowerCase(), place: "Server page", hash: `#/server/${s}/${id}` })));
const go = (sub) => B.go(`#/server/${SUB_HOME[sub] || "overview"}/${sub}`);

// Approved ss-p-setup: Tower's helper says which setup it came from (/health "setup"; older ones don't say = 0).
// Bump this with SETUP_VERSION in benflix-games-helper.py and SETUP_NEEDED in the app's TowerSetupCheck.kt.
const SETUP_NEEDED = 24;
const SETUP_WAITING = {
  1: ["Glowfin can tell you when Tower needs this command (this card)", "Anything from the last few updates that said it needs the setup command again"],
  2: ["Safer ebook reading: book pages can't run hidden code", "Other websites can't show Glowfin inside their pages"],
  3: ["Kids accounts in the web browser only see titles rated for kids", "Games in more console folders (like ps1 or fds) play everywhere"],
  4: ["Kids game choices, and the \"Games that didn't start\" list", "Games on more than one disc, and browser play for games made of several files", "Drive health from Scrutiny on the Server page"],
  5: ["The family can ask for music (it waits for Ben's Approve)"],
  6: ["The Lobby: a 3D room in web Glowfin to watch together, chat and play games"],
  7: ["TVs find Tower on the Wi-Fi by themselves, even after Tower's address changes"],
  8: ["Phones and TVs learn every way to reach Tower (home, internet name, Tailscale) so they never get stuck on one"],
  9: ["Tower installs helper updates by itself, only when nobody is watching (this is the last time you'll need this command)"],
  11: ["Music remembers what you played, your pins and your recent searches on every screen"],
  12: ["Artist pages show their popular songs and Fans also like, artists get photos overnight, and your playlists get Songs to add"],
  13: ["Send music to someone in the family, and find a song by a line of its words"],
  14: ["Music gets Discover weekly, Release radar, a daylist, This is mixes, Fresh on Glowfin and skip learning"],
  15: ["When Radarr or Sonarr swap in a better copy, the movie or episode keeps its first date and doesn't show as new again"],
  16: ["What's the hold-up? on request pages: why something you said yes to hasn't arrived yet"],
  17: ["Anime movies go into their show's Specials, in story order, and anime shows get Missing pieces"],
  18: ["Server > Health: Tower's black box, crash check, freeze timer and changes diary"],
  19: ["Specials & bonus: looking for missing story specials inside complete-series packs (connects Prowlarr)"],
  20: ["Angler: books, audiobook checks, just this song, playlists, follows and Drop folders"],
  21: ["TV sound and word subtitles: Tower fixes DTS-only sound and picture subtitles at night"],
  22: ["Night jobs run on your own clock, not 5 hours early", "Stuck apps: an app that stops answering gets one restart by itself"],
  23: ["App space: old app versions cleared at night, app logs kept under 50 MB, a warning at 80% full", "Report a problem keeps a picture of the screen and the last minute of the log"],
  24: ["Small problems on Tower are noted, and the repeating ones show on Server > Health"],
};
const SETUP_COMMAND = "true; curl -fsSL https://raw.githubusercontent.com/TheBenPsych/MyStream/main/server/benflix-games-helper-setup.sh | bash ; true";
const setupNeed = async () => {
  try {
    const h = await call("GET", "health");
    const have = Number((h && h.setup) || 0);
    if (have >= SETUP_NEEDED) return null;
    return Object.keys(SETUP_WAITING).filter((k) => +k > have).flatMap((k) => SETUP_WAITING[k]);
  } catch (e) { return null; }
};
function setupCard(waiting) {
  return `<div class="srv-setup"><div class="t">${B.I("info")}Tower needs the setup command</div>
    <p>This Glowfin is newer than the helper on Tower. Run the command once and these start working:</p>
    <ul>${waiting.map((w) => `<li>${esc(w)}</li>`).join("")}</ul>
    <code>${esc(SETUP_COMMAND)}</code>
    <div class="acts"><button class="btn small white" data-setup="copy">Copy</button><button class="btn small" data-setup="where">Where do I paste it?</button></div></div>`;
}
document.addEventListener("click", async (e) => {
  const b = e.target.closest("[data-setup]");
  if (!b) return;
  if (b.dataset.setup === "copy") {
    if (await B.copy(SETUP_COMMAND, "Copied.")) ($(".v", b) || b).textContent = "Copied";
  } else {
    B.ask("Where do I paste it?", `Open Unraid in your browser (http://${location.hostname.match(/^[\d.]+$/) ? location.hostname : "tower"}), click the Terminal button (the >_ icon at the top right), paste the command, and press Enter. It takes about a minute, and Glowfin keeps working while it runs.`, "OK", "Close");
  }
});

// The list keeps its place while you move between pages (the whole page is drawn again on every move)
let navScroll = 0;
// Each heading in the list folds and says how many pages it holds; the ones you opened stay open while you move around
// (phones: full check batch 10; every size: New UI 5, Ben 2026-12-21). Dashboard is always the first line.
const navOpen = new Set();
B.route(/^\/server(?:\/(\w+))?(?:\/(\w+))?/, async (m) => {
  if (!B.me.admin) return B.go("#/home");
  let sec = SECTIONS.find((s) => s.id === m[1]) || SECTIONS[0];
  // An old link to the Tools tab or its tile page lands on the Dashboard
  if (sec.id === "tools" && !sec.subs.find(([id]) => id === m[2])) sec = SECTIONS[0];
  const sub = sec.subs.find(([id]) => id === m[2]) ? m[2] : sec.subs[0][0];
  const home = sub === "overview";
  const label = (NAV.flatMap((g) => g.items).find(([, id]) => id === sub) || [0, 0, sub])[2];
  const words = (id, name) => `${name} ${TOOL_LINES[id] || ""} ${FIND_WORDS[id] || ""}`.toLowerCase();
  // D1: the list on the left never moves, and every page is one click away. The page on the right is the same as before.
  // The heading of the page you are on is open
  if (!home && NAV_GROUP[sub]) navOpen.add(NAV_GROUP[sub]);
  B.page().innerHTML = B.top("Server", null, { solid: true }) + `<div class="srv-page srv-dash ${home ? "home" : ""}">
    <nav class="srv-nav" aria-label="Server pages"><input class="field srv-find" type="search" placeholder="Find a tool" aria-label="Find a tool" autocomplete="off">
      <a href="#/server" data-nav="overview" data-find="${esc(words("overview", "Dashboard"))}" class="dash${home ? " on" : ""}"><span class="nm">Dashboard</span></a>
      ${NAV.map((g) => [g, g.items.filter(([, id]) => id !== "overview")]).map(([g, items]) => `<div class="navg${navOpen.has(g.label) ? " open" : ""}" data-navg="${esc(g.label)}"><div class="navh" role="button" tabindex="0"><span class="nm">${esc(g.label)}</span><span class="n">${items.length}</span>${B.I("down")}</div>${items.map(([s, id, name]) => `<a href="#/server/${s}/${id}" data-nav="${id}" data-find="${esc(words(id, name))}" class="${id === sub ? "on" : ""}"><span class="nm">${esc(name)}</span></a>`).join("")}</div>`).join("")}
      <div class="navnone" hidden>No tool by that name</div></nav>
    <main class="srv">
      ${home ? "" : `<a class="srv-back" href="#/server">${B.I("left")}Server</a><div class="srv-toolhead"><div class="grow"><div class="crumb">${esc(NAV_GROUP[sub] || "")}</div><h2>${esc(label)}</h2>${TOOL_LINES[sub] ? `<div class="s">${esc(TOOL_LINES[sub])}</div>` : ""}</div></div>`}
      <div id="main" class="subpage"></div></main>
  </div>`;
  B.wireTop();
  current = sub;
  B.onLeave(() => { current = null; });
  const nav = $(".srv-nav"), find = $(".srv-find");
  nav.scrollTop = navScroll;
  const on = nav.querySelector("a.on");
  if (on && (on.offsetTop < nav.scrollTop + 60 || on.offsetTop > nav.scrollTop + nav.clientHeight - 60)) nav.scrollTop = Math.max(0, on.offsetTop - nav.clientHeight / 2);
  nav.querySelectorAll(".navh").forEach((h) => {
    const g = h.parentElement, say = () => h.setAttribute("aria-expanded", g.classList.contains("open"));
    const flip = () => {
      if (g.classList.toggle("open")) navOpen.add(g.dataset.navg); else navOpen.delete(g.dataset.navg);
      say();
    };
    say();
    h.addEventListener("click", flip);
    h.addEventListener("keydown", (e) => { if (e.key === "Enter" || e.key === " ") { e.preventDefault(); flip(); } });
  });
  nav.addEventListener("scroll", () => { navScroll = nav.scrollTop; }, { passive: true });
  // D4: typing narrows the list; Enter opens the first one left
  find.addEventListener("input", () => {
    const q = find.value.trim().toLowerCase();
    let any = false;
    nav.classList.toggle("finding", !!q);
    nav.querySelectorAll(".navg").forEach((g) => {
      let shown = 0;
      g.querySelectorAll("a").forEach((a) => { const hit = !q || a.dataset.find.includes(q); a.hidden = !hit; if (hit) shown++; });
      g.hidden = !shown; any = any || shown > 0;
    });
    const dash = nav.querySelector("a.dash");
    dash.hidden = !!q && !dash.dataset.find.includes(q);
    nav.querySelector(".navnone").hidden = any || !dash.hidden;
  });
  find.addEventListener("keydown", (e) => {
    if (e.key !== "Enter") return;
    const first = $$("a[data-nav]", nav).find((a) => !a.hidden);
    if (first && find.value.trim()) location.hash = first.getAttribute("href");
  });
  PAGES[sub]($("#main"));
  navBadges(false);
  every(30000, () => navBadges(true));
});

// ---------- D2: a dot or a number beside any page in the list that needs you ----------
let navSeen = null, navSeenAt = 0;
async function navBadges(fresh) {
  if (fresh || !navSeen || Date.now() - navSeenAt > 30000) {
    const [t, waiting, miss, sessions, old] = await Promise.all([
      tower(false).catch(() => null), setupNeed(), call("GET", "api/admin/card/missing").catch(() => null),
      jf("GET", "/Sessions?activeWithinSeconds=960").catch(() => null), oldVersions().catch(() => null),
    ]);
    const st = {};
    if (t) {
      const stuck = (t.downloads || []).filter((d) => d.stuck).length, going = (t.downloads || []).length;
      if (stuck) st.downloads = ["warn", `${stuck} stuck`]; else if (going) st.downloads = ["", String(going)];
      const down = (t.apps || []).filter((a) => (a.problem ?? !a.ok) && a.status !== "Never started");
      if (down.length) st.apps = ["bad", `${down.length} not running`];
      if ((t.drives_bad || []).length) st.drives = ["warn", t.drives_bad.length === 1 ? "1 warning" : `${t.drives_bad.length} warnings`];
      const l = t.health && t.health.level;
      if (l === "warn" || l === "bad") st.health = [l, "Needs a look"];
    }
    if (waiting) st.setup = ["warn", "Needs running"];
    if (miss && miss.count) st.missing = ["", String(miss.count)];
    const watching = (Array.isArray(sessions) ? sessions : []).filter((s) => s.NowPlayingItem).length;
    if (watching) st.now = ["", String(watching)];
    if (old) st.versions = ["warn", old === 1 ? "1 needs an update" : `${old} need an update`];
    navSeen = st; navSeenAt = Date.now();
  }
  document.querySelectorAll(".srv-nav a[data-nav]").forEach((a) => {
    const b = navSeen[a.dataset.nav], had = a.querySelector(".nb");
    if (had) had.remove();
    if (b) a.insertAdjacentHTML("beforeend", `<span class="nb">${b[0] ? `<span class="dot ${b[0]}"></span>` : ""}${esc(b[1])}</span>`);
  });
  // A folded heading says how many of its pages need you
  document.querySelectorAll(".srv-nav .navg").forEach((g) => {
    const lit = [...g.querySelectorAll("a[data-nav]")].map((a) => navSeen[a.dataset.nav]).filter((b) => b && b[0]), h = g.querySelector(".navh");
    h.querySelectorAll(".nb").forEach((x) => x.remove());
    if (lit.length) h.querySelector(".nm").insertAdjacentHTML("afterend", `<span class="nb"><span class="dot ${lit.some((b) => b[0] === "bad") ? "bad" : "warn"}"></span>${lit.length === 1 ? esc(lit[0][1]) : `${lit.length} need a look`}</span>`);
  });
}

// ---------- Tools > Tower > Setup command ----------
PAGES.setup = (el) => {
  el.innerHTML = `<p class="sub">Tower keeps itself up to date every hour. When an update needs the setup command, a yellow card shows here and on the Dashboard.</p><div id="su">${loading()}</div>`;
  const sinceWords = (iso) => {
    const d = new Date(iso);
    return isNaN(d) ? "" : ` since ${d.toLocaleDateString([], { month: "short", day: "numeric" })} at ${d.toLocaleTimeString([], { hour: "numeric", minute: "2-digit" })}`;
  };
  Promise.all([setupNeed(), call("GET", "api/admin/harbor").catch(() => null)]).then(([waiting, hb]) => {
    if (current !== "setup") return;
    const row = (light, t, s) => `<div class="item"><span class="dot ${light}"></span><div class="grow"><div class="t">${esc(t)}</div><div class="s">${esc(s)}</div></div></div>`;
    // Harbor (Ben 2026-11-21): Tower's hourly update now also puts in a newer Harbor by itself
    const harbor = hb && hb.installed ? row(hb.running ? "" : "warn", "Angler", hb.running ? `Updates itself every hour. On this build${sinceWords(hb.since)}. No command needed.` : "Angler is installed but not running. Start it in Unraid's Docker tab.") : "";
    $("#su").innerHTML = (waiting ? setupCard(waiting) : "") + `<div class="list">${waiting ? "" : row("", "Glowfin on Tower", "Up to date. You only need the setup command again when a yellow card asks.")}${harbor}</div>`;
  });
};

// ---------- Dashboard (approved sv2-glance, then D3 of Ben 2026-12-16): the big line, the three things pressed
// most, the glance tiles, Needs you, then Watching now and Latest side by side ----------
PAGES.overview = (el) => {
  el.innerHTML = `<div id="ov">${loading()}</div>`;
  let setupWaiting = null;
  setupNeed().then((w) => { setupWaiting = w; });
  const draw = async (fresh) => {
    try {
      const [t, sessions, info, reqs, signs, tryCard, harborNow, fixCard, log] = await Promise.all([
        tower(fresh).catch((e) => ({ problems: [B.say(e)] })),
        jf("GET", "/Sessions?activeWithinSeconds=960").catch(() => null),
        jf("GET", "/System/Info").catch(() => null),
        jf("GET", "/JellyfinEnhanced/jellyseerr/request?take=50&filter=pending").catch(() => null),
        call("GET", "api/admin/care/signins").catch(() => null),
        call("GET", "api/admin/card/try").catch(() => null),
        // Harbor on the TV (part 6): when Harbor is on Tower, its Tower line, tiles, requests and Coming in
        call("GET", "api/admin/harbor/glance" + (fresh ? "?fresh=1" : "")).catch(() => null),
        // Batch list 1 (E2): Not right + Report a problem, ready to send to Claude
        call("GET", "api/admin/card/fixlist").catch(() => null),
        // D3 "Latest": the newest few lines of Jellyfin's own activity list
        jf("GET", "/System/ActivityLog/Entries?startIndex=0&limit=4").catch(() => null),
      ]);
      const hb = harborNow && harborNow.linked ? harborNow : null;
      if (current !== "overview") return;
      const watching = (Array.isArray(sessions) ? sessions : []).filter((s) => s.NowPlayingItem);
      const apps = t.apps || [];
      const down = apps.filter((a) => (a.problem ?? !a.ok) && a.status !== "Never started");
      const stuck = (t.downloads || []).filter((d) => d.stuck);
      const disksFull = (t.disks || []).filter((d) => d.used / (d.used + d.free) > 0.9);
      const pending = ((reqs && reqs.results) || []).filter((r) => r.status === 1);
      const need = (light, title, sub, acts) => `<div class="srv-need"><span class="dot ${light}"></span><div class="grow"><div class="t">${esc(title)}</div>${sub ? `<div class="s">${esc(sub)}</div>` : ""}</div><div class="acts">${acts || ""}</div></div>`;
      // Health first (these colour the big line), then requests
      const health = [];
      if (!info) health.push(["bad", "Glowfin can't reach Jellyfin. Is Tower on?", "", ""]);
      down.forEach((a) => health.push(["bad", `${a.nice} isn't running properly`, a.status, `<a class="btn small white" href="#/server/tools/apps">Go</a>`]));
      stuck.forEach((d) => health.push(["warn", `Stuck download: ${d.title}`, d.why || "It stopped moving", `<button class="btn small white" data-replace="${esc(d.app)}/${esc(String(d.id))}" data-title="${esc(d.title)}" data-episodes="${d.episodes || 1}">Find another</button>`]));
      if (setupWaiting) health.push(["warn", "Tower needs the setup command", "The yellow card above has it, with Copy", ""]);
      (t.drives_bad || []).forEach((d) => health.push([d.words.startsWith("Failing") ? "bad" : "warn", `Drive ${d.name}: ${d.words}`, d.where, `<a class="btn small white" href="#/server/tools/drives">Go</a>`]));
      disksFull.forEach((d) => health.push(["warn", `The disk with ${d.name} is nearly full`, `${bytes(d.free)} free`, `<a class="btn small" href="#/server/library/library">Go</a>`]));
      const asks = hb ? (hb.needs || []).map((a) => ["warn", a.name || "A request", [`${a.who || "Someone"} asked`, a.kind, a.what, a.year].filter(Boolean).join(" · "), `<button class="btn small white" data-hb="${a.id}" data-yes="1">Approve</button><button class="btn small" data-hb="${a.id}">Turn down</button>`]) : pending.map((r) => ["warn", (r.media && (r.media.title || r.media.name)) || "A request", `Asked by ${(r.requestedBy && (r.requestedBy.displayName || r.requestedBy.username)) || "someone"}`, `<button class="btn small white" data-rq="${r.id}" data-yes="1">Yes</button><button class="btn small" data-rq="${r.id}">No</button>`]);
      // Idea Box 25 "New sign-in alert": a family account signed in on a device Tower hasn't seen before
      const ago = (secs) => {
        if (!secs) return "";
        const m = Math.max(0, Math.floor((Date.now() / 1000 - secs) / 60));
        const say = (n, w) => `${n} ${w}${n === 1 ? "" : "s"} ago`;
        return m < 1 ? "just now" : m < 60 ? say(m, "minute") : m < 1440 ? say(Math.floor(m / 60), "hour") : say(Math.floor(m / 1440), "day");
      };
      const newSigns = ((signs && signs.items) || []).map((n) => ["warn", `New sign-in on ${n.user}'s account`, [n.device, n.away === true ? "away from home" : n.away === false ? "at home" : "", ago(n.at)].filter(Boolean).join(" · "), `<button class="btn small white" data-sign="${esc(n.id)}">That's fine</button><button class="btn small" data-sign="${esc(n.id)}" data-out="1" data-dev="${esc(n.device)}">Sign it out</button>`]);
      // Safety copy and away check only speak up here when one has a problem
      (t.notes || []).forEach((n) => health.push([n.light === "bad" ? "bad" : "warn", n.t, n.s, `<a class="btn small white" href="#/server/tools/${esc(n.go)}">Go</a>`]));
      if (t.health && (t.health.level === "warn" || t.health.level === "bad")) health.push([t.health.level, t.health.headline, "Server > Health has the details", `<a class="btn small white" href="#/server/health/health">Go</a>`]);
      const hbAlerts = (hb && hb.alerts) || [];
      const bad = health.some((h) => h[0] === "bad") || hbAlerts.some((a) => a.level === "red");
      const level = !info && !sessions ? "bad" : bad ? "bad" : health.length || hbAlerts.length ? "warn" : "ok";
      const reason = health.length ? health[0][1] + (health.length > 1 ? ` (and ${health.length - 1} more below)` : "") : hbAlerts.length ? hbAlerts[0].title : "";
      // Server redesign (Ben 2026-11-28): one big line, five glance tiles, then Needs you
      const used = (t.disks || []).reduce((n, d) => n + (d.used || 0), 0), free = (t.disks || []).reduce((n, d) => n + (d.free || 0), 0);
      const going = (t.downloads || []).length;
      const healthWord = !info ? ["bad", "Off?"] : down.length || (t.health && t.health.level === "bad") ? ["bad", "Problem"] : t.health && t.health.level === "warn" ? ["warn", "Check"] : t.apps ? ["ok", "OK"] : ["", "…"];
      const glance = (href, icon, label, value, light, line, lineLight) => `<a class="srv-glance" href="${href}"><span class="l">${B.I(icon)}${esc(label)}</span><b class="${light || ""}">${esc(value)}</b><span class="s ${lineLight || ""}">${esc(line)}</span></a>`;
      const who = [...new Set(watching.map((s) => s.UserName || "Someone"))].join(", ");
      const needs = health.concat(newSigns, asks), things = needs.length === 1 ? "One thing needs you." : needs.length ? `${needs.length} things need you.` : "Nothing needs you.";
      const headline = level === "ok" ? `Tower is fine. ${things}` : level === "bad" ? "Something isn't working." : needs.length ? things : "Something needs a look.";
      let html = problemsNote(t.problems);
      html += `<div class="srv-status ${level}"><span class="big-dot"></span><div class="grow"><div class="h">${esc(headline)}</div><div class="r">${esc([reason, info ? `${info.ServerName} · Jellyfin ${info.Version}` : ""].filter(Boolean).join(" · "))}</div></div></div>`;
      // New UI 5 (Ben 2026-12-21): what needs you, then the things you do most, one line each, then the numbers
      if (setupWaiting) html += setupCard(setupWaiting);
      if (needs.length) html += `<h3 class="srv-rowname">Needs you</h3><div class="srv-needs">${needs.map((n) => need(...n)).join("")}</div>`;
      const most = (act, title, sub, val) => {
        const link = act.startsWith("#"), tag = link ? "a" : "button";
        return `<${tag} ${link ? `href="${act}"` : `type="button" ${act}`} class="srv-most"><span class="grow"><b>${esc(title)}</b><small>${esc(sub)}</small></span><span class="v">${esc(val)}</span></${tag}>`;
      };
      html += `<h3 class="srv-rowname">You do these most</h3><div class="srv-mosts">
        ${most('data-quick="scan"', "Scan the library", "Looks for new files and tidies names", "Start")}
        ${most("#/server/watching/now", "Right now", who || "Nobody is watching", watching.length ? `${watching.length} watching` : "Open")}
        ${most("#/server/tools/messages", "Message everyone", "A short note on every screen", "Write")}
        ${most('data-quick="restart"', "Restart Jellyfin", "Asks you once more first. Takes about a minute", "Restart")}
        ${most('data-setup="copy"', "Copy the setup command", "For Unraid's Terminal, when a yellow card asks for it", "Copy")}
      </div>`;
      if (hb) {
        const a = hbAlerts[0];
        if (a) html += `<div class="srv-hb-alert ${a.level === "red" ? "bad" : "warn"}">${B.I("server")}<div class="grow"><b>${esc(a.title)}</b> ${esc(a.text || "")}</div>${hbAlerts.length > 1 ? `<span class="dim">+${hbAlerts.length - 1} more</span>` : ""}</div>`;
        const tl = hb.tiles || {}, deg = (v) => (v == null ? "–" : `${v}°C`), hot = (v, w, r) => (v == null ? "" : v >= r ? "bad" : v >= w ? "warn" : "");
        html += `<div class="srv-glances six">
          ${glance("#/server/health", "server", "Processor", deg(tl.cpu_temp), hot(tl.cpu_temp, 80, 90), "Heat")}
          ${glance("#/server/health", "star", "Arc", deg(tl.arc_temp), hot(tl.arc_temp, 85, 95), !tl.arc_jobs ? "Resting" : tl.arc_jobs === 1 ? "1 job" : `${tl.arc_jobs} jobs`)}
          ${glance("#/server/health", "chart", "Memory", tl.mem_used_gb == null ? "–" : `${tl.mem_used_gb} GB`, "", tl.mem_all_gb ? `of ${tl.mem_all_gb} GB` : "In use")}
          ${glance("#/server/watching", "play", "Watching", String(watching.length), "", who || "Nobody right now")}
          ${glance("#/server/library", "list", "Space", used + free ? bytes(free) : "–", disksFull.length ? "warn" : "", "Free")}
          ${glance("#/server/health", "heart", "Power", tl.power === "mains" ? "Mains" : tl.power === "battery" ? "Battery" : "–", tl.power === "battery" ? "bad" : "", tl.power === "battery" ? "Power is out" : "Power")}
        </div>`;
      } else html += `<div class="srv-glances">
        ${glance("#/server/health", "server", "Tower", healthWord[1], healthWord[0], down.length ? `${down.length} app${down.length === 1 ? "" : "s"} down` : "Health and parts", down.length ? "bad" : "")}
        ${glance("#/server/library", "chart", "Space", used + free ? Math.round(100 * used / (used + free)) + "%" : "…", disksFull.length ? "warn" : "", used + free ? `${bytes(free)} free` : "Disk space")}
        ${glance("#/server/watching", "play", "Watching", String(watching.length), "", who || "Nobody right now")}
        ${glance("#/server/tools/downloads", "dl", "Downloads", String(going), "", stuck.length ? `${stuck.length} stuck` : going ? "None stuck" : "Nothing going", stuck.length ? "warn" : "")}
        ${glance("#/requests", "bell", "Requests", reqs ? String(pending.length) : "–", "", !reqs ? "Seerr isn't connected" : pending.length ? "Waiting for you" : "None waiting", pending.length ? "warn" : "")}
      </div>`;
      const coming = (hb && hb.coming) || [];
      const eta = (s) => { const m = Math.ceil(s / 60); return m < 60 ? `${m} min` : m < 1440 ? `${Math.floor(m / 60)} h${m % 60 ? ` ${m % 60} min` : ""}` : `${Math.floor(m / 1440)} day${m >= 2880 ? "s" : ""}`; };
      if (coming.length) html += `<h3 class="srv-rowname">Coming in <small>${coming.length === 1 ? "1 thing" : coming.length + " things"}</small></h3><div class="srv-coming">${coming.map((c) => `<div class="srv-come"><div class="t">${esc(c.name)}</div><div class="bar"><i class="${c.stuck ? "warn" : ""}" style="width:${Math.max(2, Math.round(c.progress * 100))}%"></i></div><div class="s ${c.stuck ? "warn" : ""}">${c.stuck ? `Stuck at ${Math.round(c.progress * 100)}%` : c.eta ? `${eta(c.eta)} left` : `${Math.round(c.progress * 100)}%`}</div></div>`).join("")}</div>`;
      // D3: who is watching and what just happened, side by side
      const leftWords = (s) => {
        const pos = s.PlayState && s.PlayState.PositionTicks, len = s.NowPlayingItem.RunTimeTicks;
        const left = pos != null && len > pos ? Math.round((len - pos) / TICKS_PER_MIN) : null;
        return left == null ? "" : left < 1 ? "almost done" : left < 60 ? `${left} min left` : `${Math.floor(left / 60)} h ${left % 60} min left`;
      };
      const nowRows = watching.slice(0, 4).map((s) => {
        const it = s.NowPlayingItem, title = it.Type === "Episode" ? [it.SeriesName, it.Name].filter(Boolean).join(" · ") : it.Name;
        return `<a class="item" href="#/server/watching/now"><div class="grow"><div class="t">${esc(s.UserName || "Someone")} · ${esc(title)}</div><div class="s">${esc([s.DeviceName, s.PlayState && s.PlayState.IsPaused ? "paused" : "", leftWords(s)].filter(Boolean).join(" · "))}</div></div></a>`;
      }).join("");
      const logRows = ((log && log.Items) || []).slice(0, 4).map((e) => `<div class="item"><div class="grow"><div class="t">${esc(e.Name)}</div><div class="s">${esc(when(e.Date))}</div></div></div>`).join("");
      html += `<div class="srv-two"><div><h3 class="srv-rowname">Watching now</h3><div class="list">${nowRows || `<div class="empty">Nobody is watching right now.</div>`}</div></div>
        <div><h3 class="srv-rowname">Latest</h3><div class="list">${logRows || `<div class="empty">Nothing yet.</div>`}</div></div></div>`;
      // Test drive (Batch list 1, E1; replaced the "Try these" list): one new thing at a time, Works / Not right / Skip
      if (tryCard && (tryCard.rows || []).length) html += `<section class="srv-card" id="tryCard" style="margin:16px 0"><h3>Test drive${tryCard.count ? ` <span class="cnt">${tryCard.count}</span>` : ""}</h3><div class="s dim" style="margin:-4px 0 4px">${esc(tryCard.intro || "")}</div>${cardHtml("try", tryCard)}</section>`;
      // Fix list for Claude (E2): Send to Claude opens a ready-made GitHub note
      if (fixCard && (fixCard.rows || []).length) html += `<section class="srv-card" id="fixCard" style="margin:16px 0"><h3>Fix list for Claude <span class="cnt">${fixCard.rows.length}</span></h3><div class="s dim" style="margin:-4px 0 4px">${esc(fixCard.intro || "")}</div>${cardHtml("fixlist", fixCard, { max: 6 })}</section>`;
      $("#ov").innerHTML = html;
    } catch (err) {
      if (current === "overview") $("#ov").innerHTML = `<div class="note">${esc(B.say(err))}</div>`;
    }
  };
  el.onclick = async (e) => {
    const r = e.target.closest("[data-rq]"), d = e.target.closest("[data-replace]"), sg = e.target.closest("[data-sign]"), hbq = e.target.closest("[data-hb]");
    const qk = e.target.closest("[data-quick]");
    if (qk && qk.dataset.quick === "scan") { busy(qk, async () => { await jf("POST", "/Library/Refresh"); return "Scanning every library. New things show up as they're found."; }); return; }
    if (qk) {
      if (!await B.ask("Restart Jellyfin now? Everyone watching is cut off for about a minute.")) return;
      busy(qk, async () => { await jf("POST", "/System/Restart"); return "Jellyfin is restarting. Give it a minute."; });
      return;
    }
    if (hbq) {
      const yes = !!hbq.dataset.yes;
      B.busy(hbq, async () => {
        await call("POST", "api/admin/harbor/answer", { id: Number(hbq.dataset.hb), yes });
        draw(false);
        return yes ? "Approved. Angler is on it." : "Turned down.";
      });
      return;
    }
    const tc = e.target.closest("[data-card]"), cp = e.target.closest("[data-copy]");
    if (cp) { B.copy(cp.dataset.copy); return; }
    const fl = e.target.closest("[data-file]");
    if (fl) { saveCardFile(fl); return; }
    if (tc) { if (!await cardSure(tc)) return; B.busy(tc, async () => { const a = await call("POST", `api/admin/card/${tc.dataset.card}/do`, { do: tc.dataset.do }); draw(false); return (a && a.message) || "Done."; }); return; }
    if (sg) {
      const out = !!sg.dataset.out;
      if (out && !await B.ask(`Sign out ${sg.dataset.dev || "this device"}? It will need the password to come back.`)) return;
      B.busy(sg, async () => {
        await call("POST", `api/admin/care/signins/${out ? "out" : "ok"}`, { id: sg.dataset.sign });
        draw(false);
        return out ? "Signed it out." : "Okay, it won't show again.";
      });
    }
    if (r) {
      const yes = !!r.dataset.yes;
      B.busy(r, async () => {
        await (yes ? jf("POST", `/JellyfinEnhanced/arr/requests/${r.dataset.rq}/approve`) : B.sayNo(r.dataset.rq));
        if (!yes) await B.whyNo("seerr:" + r.dataset.rq);
        draw(false);
        return yes ? "Said yes. It's on its way." : "Said no.";
      });
    }
    if (d) {
      const episodes = Number(d.dataset.episodes || 1);
      const ask = episodes > 1
        ? `${d.dataset.title} is one download with all ${episodes} episodes in it. Remove the whole pack and look for another copy of each episode?`
        : `Remove this download of ${d.dataset.title} and look for a different copy?`;
      if (!await B.ask(ask)) return;
      d.disabled = true;
      const was = d.textContent;
      d.textContent = "Removing…";
      try { B.toast((await call("POST", `api/admin/downloads/${d.dataset.replace}/replace`)).message, 6000); } catch (err) { B.toast(B.say(err), 8000); d.textContent = was; d.disabled = false; }
      draw(true);
    }
  };
  draw(true); every(15000, () => draw(false));
};

// ---------- Live TV lists (the M3U and guide Jellyfin reads from this helper) ----------
PAGES.livetv = (el) => {
  const host = location.hostname + (location.port ? ":" + location.port : "");
  el.innerHTML = `<p class="sub">The free Live TV channel list and guide that Jellyfin reads from Tower. It rebuilds itself every night.</p>
    <div class="list">
      <div class="item"><div class="grow"><div class="t">Tuner (M3U)</div><div class="s">http://${esc(host)}/livetv/channels.m3u</div></div></div>
      <div class="item"><div class="grow"><div class="t">Guide (XMLTV)</div><div class="s">http://${esc(host)}/livetv/guide.xml</div></div></div>
    </div><div id="lt">${loading()}</div>`;
  const draw = async () => {
    try {
      const s = await fetch("livetv/status").then((r) => r.json());
      if (current !== "livetv") return;
      const ago = (t) => t ? B.when(new Date(t * 1000).toISOString()) : "never";
      const types = Object.entries(s.types || {}).filter(([, n]) => n).map(([k, n]) => `${esc(k)} ${n}`).join(" · ");
      const src = Object.entries(s.sources || {}).map(([k, v]) => `<div class="item"><div class="grow"><div class="t">${esc(k)}</div><div class="s">${v.error ? esc(v.error) : `${v.listed || 0} channels, ${v.english || 0} in English`}</div></div><span class="word-${v.error ? "bad" : "ok"}">${v.error ? "Problem" : "OK"}</span></div>`).join("");
      const line = (t, v) => `<div class="item"><div class="grow"><div class="t">${t}</div><div class="s">${v}</div></div></div>`;
      const rows = !s.ready && !s.running ? "" : [
        line("Right now", s.running ? "Making the list. This takes about 15 minutes." : s.ready ? "The list is ready." : "Not made yet."),
        line("Last made", `${ago(s.finished)}${s.minutes ? ` · took ${Math.round(s.minutes)} min` : ""}`),
        s.checked != null ? line("Channels", `${s.kept || 0} kept out of ${s.checked} checked${s.dead ? ` (${s.dead} weren't working)` : ""}`) : "",
        types ? line("By type", types) : "",
      ].join("") + src;
      $("#lt").innerHTML = `<div class="list">${rows || '<div class="empty">No status yet.</div>'}</div><button class="btn white" id="ltRefresh">Rebuild the list now</button>`;
      $("#ltRefresh").onclick = (e) => B.busy(e.target, async () => { await call("POST", "api/admin/livetv/refresh"); setTimeout(draw, 1000); return "Rebuilding. It checks every channel, so it takes about 15 minutes."; });
    } catch (err) { if (current === "livetv") $("#lt").innerHTML = `<div class="note">${esc(B.say(err))}</div>`; }
  };
  draw(); every(10000, draw);
};

// ---------- Book lists: the free NYT key and Hardcover token for Requests > Books ----------
PAGES.booklists = (el) => {
  el.innerHTML = `<p class="sub">These free keys fill Requests &gt; Books: NYT best sellers and Book of the week (NYT), and Top 10 books right now, Next in your series, scores and reader quotes (Hardcover). Tower tries each one straight away and gathers the lists once a day. The keys stay on Tower.</p><div id="bl">${loading()}</div>`;
  const draw = (s) => {
    if (current !== "booklists") return;
    const one = (k, name, what, link) => {
      const v = s[k] || {};
      const state = !v.set ? ["Not added yet", "check"] : v.ok === false ? ["Not working", "bad"] : ["Working", "ok"];
      return `<div class="item"><div class="grow"><div class="t">${name} <span class="word-${state[1]}">${state[0]}</span></div>
        <div class="s">${esc(v.ok === false && v.problem ? v.problem : what)} <a href="${link}" target="_blank" rel="noopener">Get one</a></div>
        <div class="row" style="margin-top:8px;gap:8px"><input class="field" data-key="${k}" type="password" autocomplete="off" placeholder="${v.set ? "Paste a new one to change it" : "Paste it here"}" style="max-width:420px">
        <button class="btn small white" data-save="${k}">Save</button>${v.set ? `<button class="btn small" data-clear="${k}">Remove</button>` : ""}</div></div></div>`;
    };
    const c = s.counts || {};
    const m = s.mal || {};
    const malState = !m.set ? ["Not added yet", "check"] : m.ok === false ? ["Not working", "bad"] : ["Working", "ok"];
    $("#bl").innerHTML = `<div class="list">
      ${one("nyt", "NYT Books key", "NYT best sellers (Fiction, Nonfiction, audiobooks) and Book of the week.", "https://developer.nytimes.com/get-started")}
      ${one("hardcover", "Hardcover token", "Top 10 books right now, Next in your series, scores and reader quotes.", "https://hardcover.app/account/api")}
      <div class="item"><div class="grow"><div class="t">TMDb key <span class="word-${s.reviews ? "ok" : "check"}">${s.reviews ? "Added" : "Not added yet"}</span></div>
        <div class="s">"What people said": two short reviews on movie and show pages. Either the "API Key" or the long "API Read Access Token" works. <a href="https://www.themoviedb.org/settings/api" target="_blank" rel="noopener">Get one</a></div>
        <div class="row" style="margin-top:8px;gap:8px"><input class="field" id="rvKey" type="password" autocomplete="off" placeholder="${s.reviews ? "Paste a new one to change it" : "Paste it here"}" style="max-width:420px">
        <button class="btn small white" id="rvSave">Save</button>${s.reviews ? `<button class="btn small" id="rvClear">Remove</button>` : ""}</div></div></div>
      <div class="item"><div class="grow"><div class="t">MyAnimeList Client ID <span class="word-${malState[1]}">${malState[0]}</span></div>
        <div class="s">${esc(m.ok === false && m.problem ? m.problem : "Anime and manga scores, covers, Top 10 and Requests rows from MyAnimeList's own site whenever Jikan can't be reached." + (m.jikanOut ? " Jikan can't be reached right now" + (m.jikanOutSince ? " (since " + B.when(new Date(m.jikanOutSince * 1000).toISOString()) + ")" : "") + "." : ""))} <a href="https://myanimelist.net/apiconfig" target="_blank" rel="noopener">Get one</a></div>
        <div class="row" style="margin-top:8px;gap:8px"><input class="field" id="malKey" type="password" autocomplete="off" placeholder="${m.set ? "Paste a new one to change it" : "Paste the Client ID here"}" style="max-width:420px">
        <button class="btn small white" id="malSave">Save</button>${m.set ? `<button class="btn small" id="malClear">Remove</button>` : ""}</div></div></div>
      <div class="item"><div class="grow"><div class="t">Last gathered</div><div class="s">${s.gatheredAt ? esc(B.when(new Date(s.gatheredAt * 1000).toISOString())) + ` · ${c.nytFiction || 0} NYT fiction, ${c.top10 || 0} Hardcover trending, ${c.trending || 0} Open Library trending` : "Not yet"}</div></div>
        <div class="acts"><button class="btn small" id="blGather">Gather now</button></div></div>
    </div>`;
    el.querySelectorAll("[data-save],[data-clear]").forEach((b) => {
      b.onclick = () => B.busy(b, async () => {
        const k = b.dataset.save || b.dataset.clear;
        const v = b.dataset.save ? el.querySelector(`[data-key="${k}"]`).value.trim() : "";
        if (b.dataset.save && !v) return "Paste it in the box first.";
        const r = await call("POST", "api/books/lists/keys", { [k]: v });
        draw(Object.assign(r, { reviews: s.reviews, mal: s.mal }));
        return r.message;
      });
    });
    const saveReviews = (b, clear) => B.busy(b, async () => {
      const v = clear ? "" : $("#rvKey").value.trim();
      if (!clear && !v) return "Paste it in the box first.";
      const r = await call("POST", "api/reviews/key", { key: v });
      draw(Object.assign({}, s, { reviews: r.set }));
      return r.set ? "Saved. Reviews show on title pages now." : "Removed.";
    });
    const saveMal = (b, clear) => B.busy(b, async () => {
      const v = clear ? "" : $("#malKey").value.trim();
      if (!clear && !v) return "Paste it in the box first.";
      const r = await call("POST", "api/anime/mal-key", { clientId: v });
      draw(Object.assign({}, s, { mal: r }));
      return r.message;
    });
    $("#malSave").onclick = (e) => saveMal(e.target, false);
    if ($("#malClear")) $("#malClear").onclick = (e) => saveMal(e.target, true);
    $("#rvSave").onclick = (e) => saveReviews(e.target, false);
    if ($("#rvClear")) $("#rvClear").onclick = (e) => saveReviews(e.target, true);
    $("#blGather").onclick = (e) => B.busy(e.target, async () => (await call("POST", "api/books/lists/gather")).message);
  };
  Promise.all([call("GET", "api/books/lists/keys"), call("GET", "api/reviews/key").catch(() => ({})), call("GET", "api/anime/mal-key").catch(() => ({}))]).then(([k, r, mal]) => draw(Object.assign(k, { reviews: !!r.set, mal }))).catch((err) => { $("#bl").innerHTML = `<div class="note">${esc(B.say(err))}</div>`; });
};

// ---------- Kids ratings: kids-looking titles with no rating (Redesign 2, section 11) ----------
// Kids leaves out anything with no rating, so some kids shows and anime never showed up. This lists the
// family, kids and animation movies and shows with no rating, so each can be given one in one place (it's locked so
// Jellyfin doesn't take it away again).
const KIDS_MOVIE_RATINGS = ["G", "PG", "PG-13", "R"];
const KIDS_SHOW_RATINGS = ["TV-Y", "TV-Y7", "TV-G", "TV-PG", "TV-14", "TV-MA"];
PAGES.kidsratings = (el) => {
  el.innerHTML = `<p class="sub">Kids leaves out anything with no rating. These family, kids and animation titles have none, so Kids never sees them. Give each one a rating: G, PG, TV-Y, TV-Y7, TV-G and TV-PG are for Kids.</p><div id="kr">${loading()}</div>`;
  const draw = async () => {
    try {
      const r = await B.get(`/Items?userId=${B.uid()}&IncludeItemTypes=Movie,Series&Recursive=true&Genres=${enc("Family|Kids|Children|Animation")}&HasParentalRating=false&SortBy=SortName&Limit=300&EnableImages=false&Fields=ProductionYear,OfficialRating`);
      if (current !== "kidsratings") return;
      const list = (r.Items || []).filter((it) => !it.OfficialRating);
      $("#kr").innerHTML = list.length
        ? `<div class="list">${list.map((it) => `<div class="item"><div class="grow"><div class="t">${esc(it.Name)}</div><div class="s">${it.Type === "Series" ? "Show" : "Movie"}${it.ProductionYear ? " · " + it.ProductionYear : ""}</div></div>
            <div class="acts"><button class="btn small" data-rate="${esc(it.Id)}" data-show="${it.Type === "Series" ? 1 : 0}">Give it a rating</button></div></div>`).join("")}</div>`
        : `<div class="list"><div class="item"><span class="dot ok"></span><div class="grow"><div class="t">Every kids title has a rating</div><div class="s">Family, kids and animation movies and shows all have one, so Kids can find them.</div></div></div></div>`;
      el.querySelectorAll("[data-rate]").forEach((b) => {
        b.onclick = () => {
          const choices = b.dataset.show === "1" ? KIDS_SHOW_RATINGS : KIDS_MOVIE_RATINGS;
          B.dropdown(b, choices.map((v) => ({ value: v, label: v })), null, (rating) => B.busy(b, async () => {
            const id = b.dataset.rate;
            const it = await B.get(`/Users/${B.uid()}/Items/${enc(id)}`);
            it.OfficialRating = rating;
            it.LockedFields = Array.from(new Set((it.LockedFields || []).concat(["OfficialRating"])));
            await B.jf("POST", `/Items/${enc(id)}`, it);
            const row = b.closest(".item"); if (row) row.remove();
            return `${it.Name} is now ${rating}.`;
          }));
        };
      });
    } catch (err) { if (current === "kidsratings") $("#kr").innerHTML = `<div class="note">${esc(B.say(err))}</div>`; }
  };
  draw();
};

// ---------- Kids games (Idea Box 24): which games Kids get ----------
// Games rated E start on for Kids. Games with no rating start off (listed first), so they
// can be switched on here. Tower keeps the choices, so every TV, phone and browser follows them.
// Calm D3 (Ben 2026-12-02): Big kids is gone, so a game is simply on or off for Kids
const KIDS_GAME_WHO = (g) => (g.kids ? "On for Kids" : "Not on Kids");
PAGES.kidsgames = (el) => {
  el.innerHTML = `<p class="sub">Games rated E start on for Kids. Games with no rating start off, so they're listed first. Pick Change to switch a game on or off.</p><div id="kg">${loading()}</div>`;
  let all = [], showAll = false;
  const paint = () => {
    const unrated = all.filter((g) => g.level === "none" && !g.chosen).length;
    const shown = showAll ? all : all.slice(0, 40);
    $("#kg").innerHTML = `<div class="list"><div class="item"><span class="dot ${unrated ? "warn" : "ok"}"></span><div class="grow"><div class="t">${all.filter((g) => g.kids).length} for Kids${unrated ? ` · ${unrated} with no rating` : ""}</div></div></div>
      ${shown.map((g) => `<div class="item"><div class="grow"><div class="t">${esc(g.name)}</div><div class="s">${esc([g.console, g.rating, KIDS_GAME_WHO(g) + (g.chosen ? " (your pick)" : "")].filter(Boolean).join(" · "))}</div></div>
        <div class="acts"><button class="btn small" data-kg="${g.id}">Change</button></div></div>`).join("")}
      ${!showAll && all.length > shown.length ? `<div class="item"><div class="grow"><div class="t">${all.length - shown.length} more</div></div><div class="acts"><button class="btn small" id="kgAll">Show all</button></div></div>` : ""}</div>`;
    const more = $("#kgAll"); if (more) more.onclick = () => { showAll = true; paint(); };
    el.querySelectorAll("[data-kg]").forEach((b) => {
      b.onclick = () => {
        const g = all.find((x) => x.id === +b.dataset.kg); if (!g) return;
        const choices = [{ value: "both", label: "On for Kids" }, { value: "off", label: "Not on Kids" }];
        if (g.chosen) choices.push({ value: "reset", label: "Follow its age rating" });
        B.dropdown(b, choices, null, (v) => B.busy(b, async () => {
          const body = v === "reset" ? { id: g.id, reset: true } : { id: g.id, kids: v === "both" };
          await call("POST", "api/games/kids", body);
          await load();
          return v === "reset" ? `${g.name} follows its age rating again.` : v === "both" ? `${g.name} is on for Kids.` : `${g.name} is off for Kids.`;
        }));
      };
    });
  };
  const load = async () => {
    try {
      const r = await call("GET", "api/games/kids");
      if (current !== "kidsgames") return;
      all = r.games || [];
      if (!all.length) { $("#kg").innerHTML = `<div class="list"><div class="item"><div class="grow"><div class="t">No games yet</div><div class="s">Games you add to RomM show up here.</div></div></div></div>`; return; }
      paint();
    } catch (err) { if (current === "kidsgames") $("#kg").innerHTML = `<div class="note">${esc(B.say(err))}</div>`; }
  };
  load();
};

// ---------- Drive health (Idea Box 24, from the Scrutiny app) ----------
const hoursText = (h) => (h == null ? "" : h >= 8760 ? `${(h / 8760).toFixed(1)} years switched on` : `${Math.round(h / 24)} days switched on`);
PAGES.drives = (el) => {
  el.innerHTML = `<p class="sub">Every drive in Tower checks its own health. Scrutiny reads those checks and spots the warning signs of a drive that's wearing out, so you can swap it before anything is lost.</p><div id="dh">${loading()}</div>`;
  const draw = async (fresh) => {
    let r;
    try { r = await call("GET", "api/admin/drives" + (fresh ? "?fresh=1" : "")); } catch (err) { if (current === "drives") $("#dh").innerHTML = `<div class="note">${esc(B.say(err))}</div>`; return; }
    if (current !== "drives") return;
    if (!r.set_up) { $("#dh").innerHTML = `<div class="note">Scrutiny isn't connected yet. Install Scrutiny from Apps on Tower (search "scrutiny"), then run the setup command again (Tools, Tower, Setup command).</div>`; return; }
    const list = r.drives || [];
    $("#dh").innerHTML = `<div class="list">${list.map((d) => `<div class="item"><span class="dot ${d.ok ? "ok" : d.words.startsWith("Failing") ? "bad" : "warn"}"></span><div class="grow"><div class="t">${esc(d.name)}</div><div class="s">${esc([d.words, d.size ? bytes(d.size) : "", d.temp != null ? `${d.temp}°C` : "", hoursText(d.hours), d.where].filter(Boolean).join(" · "))}</div></div></div>`).join("") || `<div class="empty">Scrutiny hasn't checked any drives yet. It checks once a day.</div>`}</div>
      <div class="acts" style="margin-top:14px"><button class="btn small" id="dhFresh">${B.I("restart")} Check again now</button></div>`;
    $("#dhFresh").onclick = () => draw(true);
  };
  draw(false);
};

// ---------- Games that didn't start (Idea Box 24) ----------
// TVs, phones and browsers quietly tell Tower when a game showed only a black screen, couldn't load, or closed by
// itself in its first half minute. Usually that means a damaged copy (replace it in RomM) or a missing BIOS file.
const agoText = (at) => { const d = Math.round((Date.now() / 1000 - at) / 86400); return d <= 0 ? "Today" : d === 1 ? "Yesterday" : `${d} days ago`; };
PAGES.gameproblems = (el) => {
  el.innerHTML = `<p class="sub">Games that showed only a black screen, couldn't load, or closed by themselves in their first half minute. Usually the copy is damaged (replace it in RomM) or the console needs a BIOS file in Games/bios.</p><div id="gp">${loading()}</div>`;
  const load = async () => {
    try {
      const r = await call("GET", "api/games/problems");
      if (current !== "gameproblems") return;
      const list = r.problems || [];
      $("#gp").innerHTML = list.length
        ? `<div class="list">${list.map((p) => `<div class="item"><span class="dot warn"></span><div class="grow"><div class="t">${esc(p.name || "Game " + p.id)}</div><div class="s">${esc([p.what, p.console, p.device, p.who, agoText(p.at)].filter(Boolean).join(" · "))}</div></div>
            <div class="acts"><button class="btn small" data-gpx="${p.id}">Fixed</button></div></div>`).join("")}</div><div class="row" style="margin-top:12px"><button class="btn small" id="gpAll">Clear the list</button></div>`
        : `<div class="list"><div class="item"><span class="dot ok"></span><div class="grow"><div class="t">Every game started fine</div><div class="s">Nothing to fix.</div></div></div></div>`;
      el.querySelectorAll("[data-gpx]").forEach((b) => { b.onclick = () => B.busy(b, async () => { await call("DELETE", `api/games/problems?id=${b.dataset.gpx}`); await load(); return "Taken off the list."; }); });
      const all = $("#gpAll"); if (all) all.onclick = () => B.busy(all, async () => { await call("DELETE", "api/games/problems"); await load(); return "List cleared."; });
    } catch (err) { if (current === "gameproblems") $("#gp").innerHTML = `<div class="note">${esc(B.say(err))}</div>`; }
  };
  load();
};

// ---------- Web version: where these files came from ----------
PAGES.webversion = (el) => {
  el.innerHTML = `<p class="sub">Glowfin in a browser gets its newest version from GitHub by itself, when Tower's helper starts and then every hour.</p><div id="wv">${loading()}</div>`;
  call("GET", "api/web/version").then((s) => {
    if (current !== "webversion") return;
    $("#wv").innerHTML = `<div class="list">
      <div class="item"><div class="grow"><div class="t">Using</div><div class="s">${s.source === "github" ? "The newest version from GitHub" : "The copy from the setup command"}</div></div></div>
      <div class="item"><div class="grow"><div class="t">Last checked</div><div class="s">${s.checked ? esc(B.when(new Date(s.checked * 1000).toISOString())) : "Not yet"}</div></div></div>
      ${s.problem ? `<div class="item"><span class="dot warn"></span><div class="grow"><div class="t">Problem</div><div class="s">${esc(s.problem)}</div></div></div>` : ""}
    </div>`;
  }).catch((err) => { $("#wv").innerHTML = `<div class="note">${esc(B.say(err))}</div>`; });
};

// ---------- the old Tools website's pages, moved here ----------
PAGES.apps = (el) => {
  el.innerHTML = `<h2>Apps</h2><p class="sub">Everything running in Unraid's Docker tab. Restart one if it's acting up.</p><div id="ap">${loading()}</div>`;
  const draw = async (fresh) => {
    try {
      const t = await tower(fresh);
      if (current !== "apps") return;
      let html = problemsNote(t.problems);
      if (!t.apps) { $("#ap").innerHTML = html || loading("No apps found."); return; }
      html += `<div class="list">` + t.apps.map((a) => `
        <div class="item"><span class="dot ${a.ok ? "" : a.running ? "warn" : (a.problem ?? true) ? "bad" : "off"}"></span>
          <div class="grow"><div class="t">${esc(a.nice)}</div><div class="s">${esc(a.status)}</div></div>
          <div class="acts">${a.restartable ? `<button class="btn small" data-restart="${esc(a.name)}" data-nice="${esc(a.nice)}">Restart</button>` : ""}</div>
        </div>`).join("") + `</div>`;
      $("#ap").innerHTML = html;
    } catch (err) { if (current === "apps") $("#ap").innerHTML = `<div class="note">${esc(B.say(err))}</div>`; }
  };
  el.onclick = async (e) => {
    const b = e.target.closest("[data-restart]"); if (!b) return;
    if (!await B.ask(`Restart ${b.dataset.nice}? Anyone using it will be cut off for about a minute.`)) return;
    b.disabled = true; b.textContent = "Restarting…";
    try { B.toast((await call("POST", `api/admin/apps/${encodeURIComponent(b.dataset.restart)}/restart`)).message); }
    catch (err) { B.toast(B.say(err)); }
    draw(true);
  };
  draw(true); every(20000, () => draw(false));
};

PAGES.downloads = (el) => {
  el.innerHTML = `<h2>Downloads</h2><p class="sub">What Sonarr and Radarr are getting. Stuck ones are at the top.</p><div id="dl">${loading()}</div>`;
  const draw = async (fresh) => {
    try {
      const t = await tower(fresh);
      if (current !== "downloads") return;
      let html = problemsNote(t.problems);
      if (!t.sonarr && !t.radarr) html += `<div class="note">Sonarr and Radarr aren't connected to the helper yet. Run the Glowfin setup command on Tower again.</div>`;
      const list = t.downloads || [];
      html += `<div class="list">` + (list.map((d) => `
        <div class="item"><span class="dot ${d.stuck ? "bad" : d.paused || d.queued ? "off" : ""}"></span>
          <div class="grow"><div class="t">${esc(d.title)}</div>
            <div class="s">${d.stuck ? esc(d.why || "Stuck") : d.paused ? "Paused" : d.queued ? "Waiting to start" : `${d.pct}%${d.left ? " · " + esc(d.left) + " left" : ""}`} · ${d.app === "sonarr" ? "Sonarr" : "Radarr"}</div>
            ${d.stuck ? "" : `<div class="bar"><i style="width:${d.pct}%"></i></div>`}
          </div>
          <div class="acts">
            <button class="btn small" data-act="retry" data-app="${d.app}" data-id="${d.id}">Try again</button>
            <button class="btn small" data-act="replace" data-app="${d.app}" data-id="${d.id}" data-title="${esc(d.title)}" data-episodes="${d.episodes || 1}">${(d.episodes || 1) > 1 ? "Get a different copy of the whole pack" : "Get a different copy"}</button>
          </div>
        </div>`).join("") || `<div class="empty">Nothing downloading right now.</div>`) + `</div>`;
      $("#dl").innerHTML = html;
    } catch (err) { if (current === "downloads") $("#dl").innerHTML = `<div class="note">${esc(B.say(err))}</div>`; }
  };
  el.onclick = async (e) => {
    const b = e.target.closest("[data-act]"); if (!b) return;
    const episodes = Number(b.dataset.episodes || 1);
    const ask = episodes > 1
      ? `${b.dataset.title} is one download with all ${episodes} episodes in it. Remove the whole pack and look for another copy of each episode?`
      : `Remove this download of ${b.dataset.title} and look for a different copy?`;
    if (b.dataset.act === "replace" && !await B.ask(ask)) return;
    // Ben 2026-12-04: the button shows it's working (removing + checking takes a few seconds), and the answer stays up
    b.disabled = true;
    const was = b.textContent;
    b.textContent = b.dataset.act === "replace" ? "Removing…" : "Checking…";
    try { B.toast((await call("POST", `api/admin/downloads/${b.dataset.app}/${b.dataset.id}/${b.dataset.act}`)).message, 6000); }
    catch (err) { B.toast(B.say(err), 8000); b.textContent = was; b.disabled = false; }
    draw(true);
  };
  draw(true); every(15000, () => draw(true));
};

PAGES.find = (el) => {
  el.innerHTML = `<h2>Find copies</h2>
    <p class="sub">Search your library. For a show, Sonarr looks for every missing episode. For a movie, Radarr looks for a better copy.</p>
    <form class="row" id="fForm" style="margin-bottom:16px">
      <input class="field inline" id="fText" placeholder="Show or movie name" autocomplete="off">
      <button class="btn red" type="submit">Search</button>
    </form>
    <div id="fRes"></div>`;
  $("#fText").focus();
  $("#fForm").onsubmit = async (e) => {
    e.preventDefault();
    const q = $("#fText").value.trim(); if (!q) return;
    $("#fRes").innerHTML = loading("Searching…");
    try {
      const r = await jf("GET", `/Items?userId=${encodeURIComponent(B.me.id)}&searchTerm=${encodeURIComponent(q)}&IncludeItemTypes=Series,Movie&Recursive=true&Fields=ProviderIds&Limit=20`);
      const items = (r && r.Items) || [];
      $("#fRes").innerHTML = `<div class="list">` + (items.map((it, i) => `
        <div class="item"><div class="grow"><div class="t">${esc(it.Name)}${it.ProductionYear ? ` (${it.ProductionYear})` : ""}</div>
          <div class="s">${it.Type === "Series" ? "Show" : "Movie"}</div></div>
          <div class="acts"><button class="btn small" data-i="${i}">${it.Type === "Series" ? "Find missing episodes" : "Find a better copy"}</button></div>
        </div>`).join("") || `<div class="empty">Nothing in your library matches “${esc(q)}”.</div>`) + `</div>`;
      $("#fRes").onclick = async (ev) => {
        const b = ev.target.closest("[data-i]"); if (!b) return;
        const it = items[+b.dataset.i], ids = it.ProviderIds || {};
        const info = { name: it.Name, tmdb: ids.Tmdb || ids.tmdb, tvdb: ids.Tvdb || ids.tvdb, imdb: ids.Imdb || ids.imdb };
        b.disabled = true;
        try { B.toast((await call("POST", it.Type === "Series" ? "api/admin/search/missing" : "api/admin/search/better", info)).message); }
        catch (err) { B.toast(B.say(err)); }
        b.disabled = false;
      };
    } catch (err) { $("#fRes").innerHTML = `<div class="note">${esc(B.say(err))}</div>`; }
  };
};

PAGES.tracks = (el) => {
  el.innerHTML = `<h2>Track tidy</h2>
    <p class="sub">Gives audio and subtitle tracks clear names (like “English · 5.1”) without re-encoding anything.
    Try <b>Preview</b> first: it only shows what it would change.</p><div id="tr">${loading()}</div>`;
  let picked = load("benflix_web_folder") || "";
  const draw = async () => {
    try {
      const s = await call("GET", "api/admin/tracks");
      if (current !== "tracks") return;
      if (!s.ready) { $("#tr").innerHTML = `<div class="note">${esc(s.problem)}</div>`; return; }
      if (!s.folders.includes(picked)) picked = s.folders[0] || "";
      const state = s.running ? `Running: ${esc(s.mode)} on ${esc(s.folder)}…`
        : s.finished ? `Last run: ${esc(s.mode)} on ${esc(s.folder)} ${s.result === "done" ? "finished" : "had a problem"} at ${new Date(s.finished * 1000).toLocaleTimeString()}.`
        : "Not run yet since the helper started.";
      const keepFocus = document.activeElement && document.activeElement.id;
      $("#tr").innerHTML = `
        <div class="list"><div class="item" style="flex-wrap:wrap">
          <div class="grow" style="min-width:200px"><div class="t">Folder</div>
            <select class="field" id="trFolder" ${s.running ? "disabled" : ""}>${s.folders.map((f) => `<option ${f === picked ? "selected" : ""}>${esc(f)}</option>`).join("")}</select></div>
          <div class="acts">
            <button class="btn small" data-mode="preview" ${s.running ? "disabled" : ""}>Preview</button>
            <button class="btn small red" data-mode="apply" ${s.running ? "disabled" : ""}>Fix names</button>
          </div>
        </div>
        ${(s.undo_files || []).length ? `<div class="item"><div class="grow"><div class="t">Undo a past fix</div><div class="s">Puts the old names back.</div></div>
          <div class="acts">${s.undo_files.map((u) => `<button class="btn small" data-undo="${esc(u)}" ${s.running ? "disabled" : ""}>${esc(u.replace(/^undo-|\.json$/g, ""))}</button>`).join("")}</div></div>` : ""}
        </div>
        <p class="sub" style="margin-bottom:10px">${state}</p>
        <pre class="log">${s.lines.length ? s.lines.map(esc).join("\n") : "What the tool does will show here."}</pre>`;
      const log = $("#tr pre.log"); log.scrollTop = log.scrollHeight;
      $("#trFolder").onchange = (e) => { picked = e.target.value; store("benflix_web_folder", picked); };
      if (keepFocus === "trFolder") $("#trFolder").focus();
    } catch (err) { if (current === "tracks") $("#tr").innerHTML = `<div class="note">${esc(B.say(err))}</div>`; }
  };
  el.onclick = async (e) => {
    const b = e.target.closest("[data-mode],[data-undo]"); if (!b) return;
    let body;
    if (b.dataset.undo) {
      if (!await B.ask("Put back the old track names from that fix?")) return;
      body = { mode: "undo", undo: b.dataset.undo };
    } else {
      if (b.dataset.mode === "apply" && !await B.ask(`Fix the track names in ${picked}? You can undo it afterwards.`)) return;
      body = { mode: b.dataset.mode, folder: picked };
    }
    try { await call("POST", "api/admin/tracks", body); } catch (err) { B.toast(B.say(err)); }
    draw();
  };
  draw(); every(2000, () => { if (document.activeElement?.id !== "trFolder") draw(); });
};

// ---------- Jellyfin tools (part 2) ----------
const TICKS_PER_MIN = 600000000;
const PREFS_CLIENT = "Wholphin"; // where the Glowfin app keeps notes and problem reports
const imgUrl = (id, h) => `api/web/jf/Items/${encodeURIComponent(id)}/Images/Primary?maxHeight=${h || 180}&api_key=${encodeURIComponent(B.me.token)}`;
function when(iso) {
  const d = new Date(iso); if (isNaN(d)) return "";
  const today = new Date(); const sameDay = d.toDateString() === today.toDateString();
  return sameDay ? d.toLocaleTimeString([], { hour: "numeric", minute: "2-digit" })
    : d.toLocaleDateString([], { weekday: "short", month: "short", day: "numeric" }) + ", " + d.toLocaleTimeString([], { hour: "numeric", minute: "2-digit" });
}
function isAway(ip) {
  if (!ip) return false;
  ip = ip.replace(/^::ffff:/, "");
  const [a, b] = ip.split(".").map(Number);
  if (ip.includes(":")) return !(ip === "::1" || ip.startsWith("fe80") || ip.startsWith("fd") || ip.startsWith("fc"));
  return !(a === 10 || a === 127 || (a === 192 && b === 168) || (a === 172 && b >= 16 && b <= 31) || (a === 100 && b >= 64 && b <= 127));
}
function whyConverting(t) {
  const r = (t.TranscodeReasons || []).map((x) => String(x).toLowerCase());
  if (r.some((x) => x.startsWith("subtitle"))) return "Subtitles have to be burned into the picture. Tip: pick a different subtitle (SRT), or turn subtitles off.";
  if (r.some((x) => x.includes("bitrate"))) return "The file is bigger than their quality limit (often the away-from-home limit).";
  if (r.some((x) => x.startsWith("audio") || x.includes("secondaryaudio")) && t.IsVideoDirect) return "Their device can't play this sound format, so only the sound is converted (light work).";
  if (r.some((x) => x.includes("range") || x.includes("bitdepth"))) return "Their screen can't show this HDR video, so colours are converted.";
  if (r.some((x) => x.startsWith("video") || x.includes("container") || x.includes("refframes"))) return "Their device can't play this video format.";
  return r.length ? r.join(", ") : "Jellyfin didn't say why.";
}
function plainProblem(name, type, detail) {
  const t = String(type || "").toLowerCase(), n = String(name || "").trim();
  if (t.includes("authenticationfailed") || /failed login/i.test(n)) return [n, "Fine if it was a typo. Lots in a row from away from home could be a stranger guessing."];
  if (t.includes("userlockedout") || /locked out/i.test(n)) return [n, "Too many wrong passwords. Give them a new password in People to let them back in."];
  if (t.includes("subtitledownloadfailure") || /subtitles failed/i.test(n)) return [n, "Usually nothing to worry about. The subtitle site may be busy or have none for it."];
  if (t.includes("scheduledtaskfailed")) return [n, "Jellyfin tries again on its next run. If it keeps failing, restart Jellyfin (Chores)."];
  if (t.includes("plugin")) return ["A plugin had a problem: " + n, "Check the plugin in Jellyfin's Dashboard > Plugins."];
  if (/playback|transcod/i.test(n)) return ["A video wouldn't play: " + n, "Ask who was watching, or check Problems reported."];
  return [n, detail && detail !== n ? detail : null];
}
async function getPrefs(userId) {
  return jf("GET", `/DisplayPreferences/default?userId=${encodeURIComponent(userId)}&client=${PREFS_CLIENT}`);
}
async function updatePrefs(userId, change) {
  const p = await getPrefs(userId);
  const custom = Object.assign({}, p.CustomPrefs || {});
  change(custom);
  Object.keys(custom).forEach((k) => { if (custom[k] == null) delete custom[k]; });
  p.CustomPrefs = custom;
  await jf("POST", `/DisplayPreferences/default?userId=${encodeURIComponent(userId)}&client=${PREFS_CLIENT}`, p);
}
const users = () => jf("GET", "/Users").then((u) => (u || []).sort((a, b) => a.Name.localeCompare(b.Name)));
const busy = async (b, fn) => {
  b.disabled = true;
  try { const msg = await fn(); if (msg) B.toast(msg); } catch (err) { B.toast(B.say(err)); }
  b.disabled = false;
};

// Activity (2026-11-21): hours watched by each person this month, the most watched, and the busiest times.
// Tower counts a minute for everyone who is playing something; the counting started the day this was added.
PAGES.activity = (el) => {
  el.innerHTML = `<h2>Activity</h2><p class="sub">Who watches what, and when. Tower counts this itself, one minute at a time.</p><div id="act">${loading()}</div>`;
  const hrs = (sec) => { const h = sec / 3600; return h >= 10 ? Math.round(h) + " h" : h >= 1 ? h.toFixed(1).replace(/\.0$/, "") + " h" : Math.max(1, Math.round(sec / 60)) + " min"; };
  const DAYS = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"];
  const PARTS = [["Night", 0], ["Morning", 6], ["Afternoon", 12], ["Evening", 18]];
  const monthName = (k) => new Date(k + "-15T12:00:00").toLocaleDateString(undefined, { month: "long", year: "numeric" });
  const draw = async (month) => {
    let d;
    try { d = await call("GET", "api/activity" + (month ? "?month=" + encodeURIComponent(month) : "")); }
    catch (err) { if (current === "activity") $("#act").innerHTML = `<div class="note">${esc(B.say(err))}</div>`; return; }
    if (current !== "activity") return;
    // Tower keeps the week in world time (UTC); move every hour onto this screen's own clock
    const shift = Math.round(-new Date().getTimezoneOffset() / 60);
    const local = DAYS.map(() => new Array(24).fill(0));
    (d.grid || []).forEach((row, day) => row.forEach((sec, hour) => {
      const at = (((day * 24 + hour + shift) % 168) + 168) % 168;
      local[Math.floor(at / 24)][at % 24] += sec;
    }));
    const blocks = DAYS.map((_, day) => PARTS.map(([, from]) => local[day].slice(from, from + 6).reduce((a, b) => a + b, 0)));
    const top = Math.max(1, ...blocks.flat());
    const total = (d.people || []).reduce((a, p) => a + p.s, 0);
    let quiet = null;
    blocks.forEach((row, day) => row.forEach((sec, part) => { if (part > 0 && (!quiet || sec < quiet.sec)) quiet = { sec, day, part }; }));
    const most = Math.max(1, ...(d.people || []).map((p) => p.s));
    const since = d.since ? new Date(d.since * 1000).toLocaleDateString(undefined, { month: "long", day: "numeric" }) : "";
    $("#act").innerHTML = (d.months && d.months.length > 1 ? `<div class="tabs">${d.months.slice(0, 6).map((k) => `<button class="chip ${k === d.month ? "on" : ""}" data-month="${esc(k)}">${esc(monthName(k))}</button>`).join("")}</div>` : `<p class="dim">${esc(monthName(d.month))}</p>`)
      + (!total ? `<div class="empty">Nothing counted yet${since ? `. Tower started counting on ${esc(since)}` : ""}. Come back after a movie night.</div>` : `<div class="act-grid">
        <section class="srv-card"><h3>Hours watched</h3>${d.people.map((p) => `<div class="act-row"><span class="act-name">${esc(p.name)}</span><span class="act-bar"><i style="width:${Math.max(3, Math.round(100 * p.s / most))}%"></i></span><b>${hrs(p.s)}</b></div>`).join("")}</section>
        <section class="srv-card"><h3>Most watched</h3>${d.titles.map((t, i) => `<div class="act-row"><span class="act-n">${i + 1}</span><span class="act-name wide">${esc(t.name)}</span><b>${hrs(t.s)}</b></div>`).join("")}</section>
        <section class="srv-card act-wide"><h3>Busiest times</h3>
          <p class="dim">${quiet && total ? `Quietest: ${DAYS[quiet.day]} ${PARTS[quiet.part][0].toLowerCase()}. A good time to restart Tower.` : ""}</p>
          <div class="act-week"><span></span>${DAYS.map((x) => `<span class="act-h">${x}</span>`).join("")}
            ${PARTS.map(([name], part) => `<span class="act-h left">${name}</span>` + DAYS.map((_, day) => `<span class="act-cell" title="${DAYS[day]} ${name.toLowerCase()}: ${blocks[day][part] ? hrs(blocks[day][part]) : "nothing"}" style="opacity:${blocks[day][part] ? (0.18 + 0.82 * blocks[day][part] / top).toFixed(2) : 0.06}"></span>`).join("")).join("")}
          </div></section></div>`)
      + (since ? `<p class="dim" style="margin-top:14px">Counting since ${esc(since)}. Paused time isn't counted.</p>` : "");
  };
  el.onclick = (e) => { const b = e.target.closest("[data-month]"); if (b) draw(b.dataset.month); };
  draw();
};

// Watched this week, one line for each person and show (it was one line for every press of play, so one evening of one
// show filled the page): "Ben · Severance" with how many episodes, and where and when last
function watchedLines(list) {
  const out = new Map();
  list.forEach((e) => {
    const m = /^(.+?) is playing (.+) on (.+?)$/.exec(e.Name || "");
    if (!m) { out.set(e.Name + e.Date, { t: e.Name || "", s: when(e.Date) }); return; }
    const cut = m[2].indexOf(" - "), show = cut > 0 ? m[2].slice(0, cut) : m[2], key = `${m[1]}|${show}`;
    const x = out.get(key) || { t: `${m[1]} · ${show}`, what: new Set(), last: m[2].slice(cut > 0 ? cut + 3 : 0), at: e.Date, on: m[3], ep: cut > 0 };
    x.what.add(m[2]);
    out.set(key, x);
  });
  return [...out.values()].map((x) => (x.what ? { t: x.t, s: [x.ep ? (x.what.size > 1 ? `${x.what.size} episodes, last ${x.last}` : x.last) : "", x.on, when(x.at)].filter(Boolean).join(" · ") } : x));
}
PAGES.now = (el) => {
  el.innerHTML = `<h2>Right now</h2><p class="sub">Who's watching, and how hard the server works for it. Updates every 10 seconds.</p>
    <div id="nw">${loading()}</div><h3 class="section-title">Watched this week</h3><div id="hist">${loading()}</div>`;
  let sessions = [];
  const draw = async () => {
    try {
      sessions = ((await jf("GET", "/Sessions?activeWithinSeconds=960")) || []).filter((s) => s.NowPlayingItem);
      if (current !== "now") return;
      $("#nw").innerHTML = `<div class="list">` + (sessions.map((s, i) => {
        const it = s.NowPlayingItem, ps = s.PlayState || {}, tr = s.TranscodingInfo;
        const converting = ps.PlayMethod === "Transcode";
        const title = it.Type === "Episode" ? [it.SeriesName, it.Name].filter(Boolean).join(" · ") : it.Name;
        const pos = ps.PositionTicks, len = it.RunTimeTicks;
        const prog = pos != null && len ? Math.min(100, Math.round(100 * pos / len)) : null;
        const left = pos != null && len > pos ? Math.round((len - pos) / TICKS_PER_MIN) : null;
        const how = converting ? (tr && tr.VideoCodec ? `Converting to ${tr.VideoCodec.toUpperCase()} (server is working hard)` : "Converting (server is working hard)")
          : ps.PlayMethod === "DirectStream" ? "Direct stream (light work)" : "Direct play (no work for the server)";
        const poster = it.Type === "Episode" ? (it.SeriesId || it.Id) : it.Id;
        return `<div class="item">
          <img src="${imgUrl(poster, 120)}" alt="" style="width:48px;height:72px;object-fit:cover;border-radius:4px;background:#333;flex:none" onerror="this.style.visibility='hidden'">
          <div class="grow"><div class="t">${esc(s.UserName || "Someone")} · ${esc(title)}</div>
            <div class="s">${esc(s.DeviceName || "")} · ${esc([s.Client, s.ApplicationVersion].filter(Boolean).join(" "))}${isAway(s.RemoteEndPoint) ? " · away from home" : ""}</div>
            <div class="s">${ps.IsPaused ? "Paused · " : ""}${esc(how)}${left != null ? " · " + (left < 1 ? "almost done" : left < 60 ? left + " min left" : Math.floor(left / 60) + " h " + (left % 60) + " min left") : ""}</div>
            ${converting && tr ? `<div class="s" style="color:#f3dc94">${esc(whyConverting(tr))}</div>` : ""}
            ${prog != null ? `<div class="bar"><i style="width:${prog}%"></i></div>` : ""}
          </div>
          <div class="acts">${s.SupportsRemoteControl ? `<button class="btn small" data-pp="${i}">${ps.IsPaused ? "Resume" : "Pause"}</button><button class="btn small" data-msg="${i}">Message</button>` : ""}</div>
        </div>`;
      }).join("") || `<div class="empty">Nobody is watching right now.</div>`) + `</div>`;
    } catch (err) { if (current === "now") $("#nw").innerHTML = `<div class="note">${esc(B.say(err))}</div>`; }
  };
  const history = async () => {
    try {
      const since = new Date(Date.now() - 7 * 86400000).toISOString();
      const r = await jf("GET", `/System/ActivityLog/Entries?startIndex=0&limit=300&minDate=${encodeURIComponent(since)}&hasUserId=true`);
      if (current !== "now") return;
      const plays = watchedLines(((r && r.Items) || []).filter((e) => e.Type === "VideoPlayback"));
      const fill = (all) => {
        $("#hist").innerHTML = `<div class="list">` + (plays.slice(0, all ? 999 : 12).map((x) => `<div class="item"><div class="grow"><div class="t">${esc(x.t)}</div><div class="s">${esc(x.s)}</div></div></div>`).join("")
          || `<div class="empty">Nothing watched this week.</div>`) + `</div>${!all && plays.length > 12 ? `<button class="btn small" id="histAll" style="margin-top:12px">Show all ${plays.length}</button>` : ""}`;
        if ($("#histAll")) $("#histAll").onclick = () => fill(true);
      };
      fill(false);
    } catch (err) { if (current === "now") $("#hist").innerHTML = `<div class="note">${esc(B.say(err))}</div>`; }
  };
  el.onclick = async (e) => {
    const pp = e.target.closest("[data-pp]"), m = e.target.closest("[data-msg]");
    if (pp) {
      const s = sessions[+pp.dataset.pp]; const paused = s.PlayState && s.PlayState.IsPaused;
      await busy(pp, async () => { await jf("POST", `/Sessions/${encodeURIComponent(s.Id)}/Playing/${paused ? "Unpause" : "Pause"}`); });
      setTimeout(draw, 800);
    } else if (m) {
      const s = sessions[+m.dataset.msg];
      const text = await B.askText(`Message for ${s.UserName || "them"} on ${s.DeviceName || "their screen"}:`);
      if (!text || !text.trim()) return;
      await busy(m, async () => {
        await jf("POST", `/Sessions/${encodeURIComponent(s.Id)}/Message`, { Header: "Message from " + B.me.name, Text: text.trim(), TimeoutMs: 15000 });
        return "Sent.";
      });
    }
  };
  draw(); history(); every(10000, draw);
};

// ---------- Library: Fix posters, one title at a time ----------
// No poster, seasons with no poster, blurry (Tower measures them), wrong shape, no title logo. Pictures come
// from TMDB, TheTVDB and Fanart.tv through Jellyfin. Missing ones are also filled in by Tower every night.
async function posterProblems() {
  const [skip, kept, sizes, titles, seasons] = await Promise.all([
    B.posters.skipped().catch(() => new Set()),
    B.posters.kept().catch(() => new Set()),
    call("GET", "api/admin/posters/status").catch(() => null),
    jf("GET", `/Users/${B.uid()}/Items?IncludeItemTypes=Movie,Series,BoxSet&Recursive=true&Fields=PrimaryImageAspectRatio,ProductionYear&EnableImageTypes=Primary,Logo&SortBy=SortName&EnableUserData=false`),
    jf("GET", `/Users/${B.uid()}/Items?IncludeItemTypes=Season&Recursive=true&EnableImageTypes=Primary&SortBy=SortName&EnableUserData=false`).catch(() => null),
  ]);
  const small = {};
  ((sizes && sizes.small) || []).forEach((x) => { small[x.id] = x; });
  const kind = (t) => (t === "Series" ? "Show" : t === "BoxSet" ? "Collection" : "Movie");
  const noPoster = [], blurry = [], shape = [], noLogo = [];
  ((titles && titles.Items) || []).filter((x) => !skip.has(x.Id)).forEach((x) => {
    const tag = (x.ImageTags || {}).Primary;
    const base = { id: x.Id, title: x.Name, sub: [kind(x.Type), x.ProductionYear].filter(Boolean).join(" · "), img: "Primary", tag };
    if (!tag) noPoster.push(Object.assign(base, { problem: "No poster" }));
    else if (kept.has(x.Id)) { /* you picked this one */ }
    else if (small[x.Id]) blurry.push(Object.assign(base, { problem: `Blurry: only ${small[x.Id].w} × ${small[x.Id].h}` }));
    else if ((x.PrimaryImageAspectRatio || 0.67) > 0.85) shape.push(Object.assign(base, { problem: "Wrong shape: a wide picture in a tall spot" }));
    if (x.Type !== "BoxSet" && !(x.ImageTags || {}).Logo) noLogo.push({ id: x.Id, title: x.Name, sub: base.sub, img: "Logo", tag: null, problem: "No title logo" });
  });
  const seasonList = ((seasons && seasons.Items) || []).filter((x) => !(x.ImageTags || {}).Primary && !skip.has(x.Id) && !skip.has(x.SeriesId))
    .map((x) => ({ id: x.Id, title: x.SeriesName || "", sub: x.Name || "Season " + x.IndexNumber, img: "Primary", tag: null, problem: `${x.Name || "This season"} has no poster` }));
  return { list: [...noPoster, ...seasonList, ...blurry, ...shape, ...noLogo], night: sizes && sizes.night };
}

PAGES.posters = (el) => {
  el.innerHTML = `<p class="sub">Posters that need a look, one at a time. Skip asks again next time; Leave it never asks about that one again.</p><div id="fp">${loading("Looking for posters that need a look…")}</div>`;
  let list = null, done = 0, best = null, saving = false, night = null;
  const box = () => $("#fp");
  const tall = (pr) => pr.img === "Primary";
  const pic = (url, pr, caption) => `<div class="fixer-pic ${tall(pr) ? "tall" : ""}">${url ? `<img src="${esc(url)}" alt="" style="object-fit:${pr.img === "Logo" ? "contain" : "cover"}">` : `<span class="dim">None</span>`}</div><div class="dim fixer-cap">${esc(caption)}</div>`;
  const draw = () => {
    if (current !== "posters" || !box()) return;
    const nightLine = night && night.filled > 0 ? `<p class="dim">Last night Glowfin filled in ${night.filled} missing picture${night.filled === 1 ? "" : "s"} by itself.</p>` : "";
    const pr = list && list[0];
    if (!pr) {
      box().innerHTML = nightLine + `<div class="list"><div class="empty">${done ? `All done! You fixed ${done}.` : "Nothing needs a look. Every poster looks good."}</div></div><button class="btn white" id="fpAgain">Check again</button>`;
      $("#fpAgain").onclick = start;
      return;
    }
    const nowUrl = pr.tag ? B.img(pr.id, pr.img, { h: 600, tag: pr.tag }) : "";
    box().innerHTML = nightLine + `<div class="fixer">
      <div class="fixer-pics"><div>${pic(nowUrl, pr, pr.problem)}</div><div class="fixer-arrow">→</div><div>${pic(best && best.Url, pr, best ? B.posters.describe(best) : best === false ? "Nothing found online" : "Looking…")}</div></div>
      <div class="fixer-acts"><div class="dim">${done + 1} of ${done + list.length}</div><h3>${esc(pr.title)}</h3><div class="dim">${esc(pr.sub)}</div><div class="word-bad">${esc(pr.problem)}</div>
        <button class="btn white" data-f="use" ${best && !saving ? "" : "disabled"}>${saving ? "Saving…" : "Use this one"}</button>
        <button class="btn" data-f="pick">Pick another</button><button class="btn" data-f="skip">Skip</button><button class="btn" data-f="leave">Leave it</button></div></div>`;
    const u = box().querySelector('[data-f="use"]');
    if (u && !u.disabled) u.focus();
    box().querySelectorAll("[data-f]").forEach((b) => { b.onclick = () => act(b.dataset.f); });
  };
  const suggest = async () => {
    best = null; draw();
    const pr = list && list[0];
    if (!pr) return;
    const found = await B.posters.choices(pr.id, pr.img).catch(() => []);
    if (list[0] !== pr) return;
    best = found.find((x) => pr.img === "Backdrop" || !x.Language || String(x.Language).toLowerCase() === "en") || false;
    draw();
  };
  const next = (fixed) => { list.shift(); if (fixed) done++; saving = false; suggest(); };
  const act = async (what) => {
    const pr = list[0];
    if (what === "use" && best) {
      saving = true; draw();
      try { await B.posters.use(pr.id, pr.img, best); next(true); } catch (e) { saving = false; B.toast(B.say(e)); draw(); }
    } else if (what === "skip") {
      if (list.length > 1) { list.push(list.shift()); suggest(); } else next(false);
    } else if (what === "leave") {
      B.posters.leave(pr.id).catch(() => null); next(false);
    } else if (what === "pick") {
      const item = await B.get(`/Users/${B.uid()}/Items/${pr.id}`).catch(() => null);
      if (item) B.fixItem(Object.assign(item, { fixTab: pr.img === "Logo" ? "Logo" : "Primary" }));
    }
  };
  const start = async () => {
    list = null; done = 0;
    if (box()) box().innerHTML = loading("Looking for posters that need a look…");
    try { const r = await posterProblems(); list = r.list; night = r.night; } catch (err) { if (box()) box().innerHTML = `<div class="note">${esc(B.say(err))}</div>`; return; }
    suggest();
  };
  start();
};

PAGES.library = (el) => {
  el.innerHTML = `<h2>Library</h2><p class="sub">How much is on Glowfin, and scanning for new files.</p><div id="lb">${loading()}</div>`;
  const draw = async () => {
    try {
      const weekAgo = new Date(Date.now() - 7 * 86400000);
      const [c, libs, recent] = await Promise.all([
        jf("GET", "/Items/Counts"),
        jf("GET", "/Library/MediaFolders?isHidden=false"),
        jf("GET", `/Items?userId=${encodeURIComponent(B.me.id)}&IncludeItemTypes=Movie,Episode&Recursive=true&SortBy=DateCreated&SortOrder=Descending&Fields=DateCreated&Limit=500&EnableImages=false&EnableUserData=false`),
      ]);
      if (current !== "library") return;
      const added = ((recent && recent.Items) || []).filter((i) => new Date(i.DateCreated) > weekAgo).length;
      const list = ((libs && libs.Items) || []).sort((a, b) => a.Name.localeCompare(b.Name));
      $("#lb").innerHTML = `<div class="tiles">${tile("Movies", (c.MovieCount || 0).toLocaleString())}${tile("Shows", (c.SeriesCount || 0).toLocaleString())}${tile("Episodes", (c.EpisodeCount || 0).toLocaleString())}${tile("Added this week", added >= 500 ? "500+" : added)}</div>
        <h3 class="section-title">Scan for new files</h3>
        <div class="list"><div class="item"><div class="grow"><div class="t">Every library</div><div class="s">Finds new and changed files everywhere. Can take a while.</div></div><div class="acts"><button class="btn small red" data-scan="">Scan all</button></div></div>
        ${list.map((l) => `<div class="item"><div class="grow"><div class="t">${esc(l.Name)}</div></div><div class="acts"><button class="btn small" data-scan="${esc(l.Id)}" data-name="${esc(l.Name)}">Scan</button></div></div>`).join("")}</div>`;
    } catch (err) { if (current === "library") $("#lb").innerHTML = `<div class="note">${esc(B.say(err))}</div>`; }
  };
  el.onclick = async (e) => {
    const b = e.target.closest("[data-scan]"); if (!b) return;
    const id = b.dataset.scan;
    busy(b, async () => {
      if (id) await jf("POST", `/Items/${encodeURIComponent(id)}/Refresh?metadataRefreshMode=Default&imageRefreshMode=Default&recursive=true`);
      else await jf("POST", "/Library/Refresh");
      return id ? `Scanning ${b.dataset.name}.` : "Scanning every library. New things show up as they're found.";
    });
  };
  draw();
};

// What each person may do (Jellyfin's user policy). flip: the switch reads the other way round from Jellyfin's.
const ALLOWED = [
  { key: "EnableRemoteAccess", t: "Watch away from home", s: "Off means {name} can only watch on your home Wi-Fi" },
  { key: "EnableContentDownloading", t: "Download to a phone or tablet", s: "Save movies and shows to watch without internet" },
  { key: "EnableContentDeletion", t: "Delete movies and shows", s: "Removes the file from Tower for everyone" },
  { key: "EnableLiveTvAccess", t: "Live TV", s: "Watch the Live TV channels" },
  { key: "IsDisabled", flip: true, t: "Account switched on", s: "Off keeps {name}'s history and lists, but they can't sign in" },
];
PAGES.people = (el) => {
  el.innerHTML = `<h2>People</h2><p class="sub">Accounts for family and friends.</p>
    <div class="row" style="margin-bottom:16px"><button class="btn red" id="addPerson">Add a person</button></div><div id="pp">${loading()}</div>`;
  let list = [], libs = [];
  const draw = async () => {
    try {
      [list, libs] = await Promise.all([users(), jf("GET", "/Library/MediaFolders?isHidden=false").then((r) => (r && r.Items) || [])]);
      if (current !== "people") return;
      $("#pp").innerHTML = `<div class="list">` + list.map((u, i) => {
        const p = u.Policy || {};
        const seen = u.LastActivityDate ? "Last seen " + when(u.LastActivityDate) : "Never signed in";
        const bits = [p.IsAdministrator ? "Admin" : null, p.IsDisabled ? "Turned off" : null, p.EnableRemoteAccess === false ? "Home Wi-Fi only" : null, p.EnableContentDeletion ? "Can delete" : null, p.MaxParentalRating != null ? "Kids limits" : null,
          p.MaxActiveSessions ? `${p.MaxActiveSessions} screen${p.MaxActiveSessions === 1 ? "" : "s"} at once` : "Any number of screens",
          p.EnableAllFolders ? "All libraries" : `${(p.EnabledFolders || []).length} of ${libs.length} libraries`].filter(Boolean);
        return `<div class="item">
          <img src="api/web/jf/Users/${encodeURIComponent(u.Id)}/Images/Primary?maxHeight=96&api_key=${encodeURIComponent(B.me.token)}" alt="" style="width:40px;height:40px;border-radius:6px;object-fit:cover;background:#333;flex:none" onerror="this.style.visibility='hidden'">
          <div class="grow"><div class="t">${esc(u.Name)}</div><div class="s">${esc(seen)} · ${esc(bits.join(" · "))}</div></div>
          <div class="acts">
            <button class="btn small" data-a="allowed" data-i="${i}">Allowed</button>
            <button class="btn small" data-a="screens" data-i="${i}">Screens</button>
            <button class="btn small" data-a="libs" data-i="${i}">Libraries</button>
            <button class="btn small" data-a="password" data-i="${i}">New password</button>
            <button class="btn small" data-a="signout" data-i="${i}">Sign out everywhere</button>
            ${u.Id === B.me.id ? "" : `<button class="btn small" data-a="remove" data-i="${i}">Remove</button>`}
          </div></div>`;
      }).join("") + `</div><div id="libPick"></div>`;
    } catch (err) { if (current === "people") $("#pp").innerHTML = `<div class="note">${esc(B.say(err))}</div>`; }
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
  $("#addPerson").onclick = async (e) => {
    const name = await B.askText("Their name (this is what they type to sign in):");
    if (!name || !name.trim()) return;
    busy(e.target, async () => {
      const pw = newPassword();
      await jf("POST", "/Users/New", { Name: name.trim(), Password: pw });
      B.notice(`${name.trim()} is ready.\n\nUser name: ${name.trim()}\nPassword: ${pw}\n\nWrite it down: it won't show again.`);
      draw();
    });
  };
  el.onclick = async (e) => {
    const b = e.target.closest("[data-a]"); if (!b) return;
    const u = list[+b.dataset.i];
    if (b.dataset.a === "screens") {
      const cur = (u.Policy && u.Policy.MaxActiveSessions) || 0;
      const v = await B.askText(`How many screens can ${u.Name} watch on at once?`, "0 means no limit.", String(cur));
      if (v == null || !/^\d+$/.test(v.trim())) return;
      busy(b, async () => { await setPolicy(u, (p) => { p.MaxActiveSessions = +v.trim(); }); draw(); return "Saved."; });
    } else if (b.dataset.a === "allowed") {
      // Ben's pick, 2026-11-22: Jellyfin's per-person switches that matter, in plain words
      const p = u.Policy || {};
      const rows = ALLOWED.filter((r) => r.key !== "IsDisabled" || u.Id !== B.me.id);
      $("#libPick").innerHTML = `<h3 class="section-title" style="margin-top:8px">What ${esc(u.Name)} may do</h3><div class="list">
        ${rows.map((r) => `<label class="item" style="cursor:pointer"><input type="checkbox" value="${r.key}" ${(r.flip ? !p[r.key] : p[r.key] !== false && p[r.key] != null) ? "checked" : ""}> <div class="grow"><div class="t">${esc(r.t)}</div><div class="s">${esc(r.s.replace("{name}", u.Name))}</div></div></label>`).join("")}
        <div class="item"><div class="grow"></div><div class="acts"><button class="btn small" id="libCancel">Cancel</button><button class="btn small red" id="libSave">Save</button></div></div></div>`;
      $("#libPick").scrollIntoView({ behavior: "smooth" });
      $("#libCancel").onclick = () => { $("#libPick").innerHTML = ""; };
      $("#libSave").onclick = (ev) => {
        const on = new Set([...document.querySelectorAll("#libPick input:checked")].map((c) => c.value));
        busy(ev.target, async () => {
          await setPolicy(u, (pol) => {
            rows.forEach((r) => { pol[r.key] = r.flip ? !on.has(r.key) : on.has(r.key); });
            if (!pol.EnableContentDeletion) pol.EnableContentDeletionFromFolders = [];
            if ("EnableLiveTvManagement" in pol && !pol.EnableLiveTvAccess) pol.EnableLiveTvManagement = false;
          });
          $("#libPick").innerHTML = ""; draw(); return "Saved.";
        });
      };
    } else if (b.dataset.a === "libs") {
      const p = u.Policy || {};
      $("#libPick").innerHTML = `<h3 class="section-title" style="margin-top:8px">Libraries ${esc(u.Name)} can see</h3><div class="list">
        ${libs.map((l) => `<label class="item" style="cursor:pointer"><input type="checkbox" value="${esc(l.Id)}" ${p.EnableAllFolders || (p.EnabledFolders || []).includes(l.Id) ? "checked" : ""}> <div class="grow">${esc(l.Name)}</div></label>`).join("")}
        <div class="item"><div class="grow"></div><div class="acts"><button class="btn small" id="libCancel">Cancel</button><button class="btn small red" id="libSave">Save</button></div></div></div>`;
      $("#libPick").scrollIntoView({ behavior: "smooth" });
      $("#libCancel").onclick = () => { $("#libPick").innerHTML = ""; };
      $("#libSave").onclick = (ev) => {
        const ids = [...document.querySelectorAll("#libPick input:checked")].map((c) => c.value);
        busy(ev.target, async () => {
          await setPolicy(u, (pol) => { if (ids.length === libs.length) { pol.EnableAllFolders = true; } else { pol.EnableAllFolders = false; pol.EnabledFolders = ids; } });
          $("#libPick").innerHTML = ""; draw(); return "Saved.";
        });
      };
    } else if (b.dataset.a === "password") {
      if (!await B.ask(`Give ${u.Name} a new password? Their old one stops working.`)) return;
      busy(b, async () => {
        const pw = newPassword();
        const body = { NewPw: pw, ResetPassword: false };
        try { await jf("POST", `/Users/Password?userId=${encodeURIComponent(u.Id)}`, body); }
        catch (err) { await jf("POST", `/Users/${encodeURIComponent(u.Id)}/Password`, body); } // older Jellyfin
        B.notice(`${u.Name}'s new password: ${pw}`);
      });
    } else if (b.dataset.a === "signout") {
      if (!await B.ask(`Sign ${u.Name} out on every TV, phone and browser?${u.Id === B.me.id ? " (Not this page.)" : ""}`)) return;
      busy(b, async () => {
        // Jellyfin lists every device the person may use (one row per signed-in account), and deleting a
        // device id signs out everyone on it. Profiles on one Benflix TV share an id, so only devices this
        // person is signed in on are used, and ones someone else is also signed in on are left alone.
        const d = await jf("GET", `/Devices`);
        const rows = (d && d.Items) || [];
        const mine = "benflix-web-" + B.me.device;
        const shared = new Set(rows.filter((x) => x.LastUserId && x.LastUserId !== u.Id).map((x) => x.Id));
        const ids = [...new Set(rows.filter((x) => x.Id && x.Id !== mine && x.LastUserId === u.Id).map((x) => x.Id))];
        const devs = ids.filter((x) => !shared.has(x));
        const skipped = ids.length - devs.length;
        let n = 0;
        for (const x of devs) { try { await jf("DELETE", `/Devices?id=${encodeURIComponent(x)}`); n++; } catch (err) {} }
        return `Signed out on ${n} device${n === 1 ? "" : "s"}.` +
          (skipped ? ` ${skipped} left alone because other people are signed in on ${skipped === 1 ? "it" : "them"} too.` : "");
      });
    } else if (b.dataset.a === "remove") {
      if (!await B.ask(`Remove ${u.Name}'s account? Their watch history goes too. This can't be undone.`)) return;
      busy(b, async () => { await jf("DELETE", `/Users/${encodeURIComponent(u.Id)}`); draw(); return `${u.Name} was removed.`; });
    }
  };
  draw();
};

PAGES.problems = (el) => {
  el.innerHTML = `<h2>Problems</h2><p class="sub">Problems people reported from Glowfin, and problems from the server in the last day.</p>
    <h3 class="section-title">Reported by people</h3><div id="rep">${loading()}</div>
    <h3 class="section-title">From the server</h3><div id="srv">${loading()}</div>`;
  let reports = [];
  const drawReports = async () => {
    try {
      const all = await users();
      const per = await Promise.all(all.map(async (u) => {
        try {
          const p = await getPrefs(u.Id);
          return String((p.CustomPrefs || {})["benflix.problems"] || "").split("\n").filter(Boolean).map((line) => {
            const f = line.split("|"); if (f.length < 5) return null;
            return { at: +f[0], raw: f[0], userId: u.Id, user: u.Name, itemId: f[1], title: f[2], problem: f[3], device: f[4], where: f[5] || "" };
          }).filter(Boolean);
        } catch (err) { return []; }
      }));
      reports = per.flat().sort((a, b) => b.at - a.at);
      if (current !== "problems") return;
      $("#rep").innerHTML = `<div class="list">` + (reports.map((r, i) => `<div class="item"><span class="dot warn"></span>
        <div class="grow"><div class="t">${esc(r.problem)} · ${esc(r.title)}</div><div class="s">${esc(r.user)} on ${esc(r.device)} · ${esc(when(new Date(r.at).toISOString()))}</div></div>
        <div class="acts"><button class="btn small" data-fix="${i}">Fixed</button></div></div>`).join("")
        || `<div class="empty">Nobody reported a problem. 🎉</div>`) + `</div>`;
    } catch (err) { if (current === "problems") $("#rep").innerHTML = `<div class="note">${esc(B.say(err))}</div>`; }
  };
  const drawServer = async () => {
    try {
      const since = new Date(Date.now() - 86400000).toISOString();
      const r = await jf("GET", `/System/ActivityLog/Entries?startIndex=0&limit=300&minDate=${encodeURIComponent(since)}`);
      const errs = ((r && r.Items) || []).filter((e) => e.Severity === "Error" || e.Severity === "Critical");
      const groups = new Map();
      errs.forEach((e) => {
        const [text, tip] = plainProblem(e.Name, e.Type, e.ShortOverview);
        const g = groups.get(text) || { text, tip, count: 0, date: e.Date };
        g.count++; if (e.Date > g.date) g.date = e.Date; groups.set(text, g);
      });
      const list = [...groups.values()].sort((a, b) => (a.date < b.date ? 1 : -1));
      if (current !== "problems") return;
      $("#srv").innerHTML = `<div class="list">` + (list.map((g) => `<div class="item"><span class="dot bad"></span><div class="grow">
        <div class="t">${esc(g.text)}${g.count > 1 ? ` ×${g.count}` : ""}</div><div class="s">${esc(when(g.date))}${g.tip ? " · " + esc(g.tip) : ""}</div></div></div>`).join("")
        || `<div class="empty">No server problems in the last day.</div>`) + `</div>`;
    } catch (err) { if (current === "problems") $("#srv").innerHTML = `<div class="note">${esc(B.say(err))}</div>`; }
  };
  el.onclick = async (e) => {
    const b = e.target.closest("[data-fix]"); if (!b) return;
    const r = reports[+b.dataset.fix];
    busy(b, async () => {
      await updatePrefs(r.userId, (c) => {
        const left = String(c["benflix.problems"] || "").split("\n").filter((l) => l && !l.startsWith(r.raw + "|"));
        c["benflix.problems"] = left.length ? left.join("\n") : null;
        c["benflix.fixed"] = null;
      });
      drawReports();
      return `Done. ${r.title} is off the list.`;
    });
  };
  drawReports(); drawServer();
};

PAGES.messages = (el) => {
  el.innerHTML = `<h2>Messages</h2><p class="sub">Pop-ups on screens that are on right now.</p><div id="ms">
        <h3 class="section-title">Pop-up right now</h3>
        <div class="list"><div class="item" style="flex-direction:column;align-items:stretch">
          <input class="field" id="popText" placeholder="Like: Restarting the server in 5 minutes" style="margin:0">
          <div class="row"><span class="s" style="flex:1">Shows for 15 seconds on every Glowfin screen that's on.</span><button class="btn small red" id="popSend">Send pop-up</button></div>
        </div></div></div>`;
  el.onclick = async (e) => {
    const pb = e.target.closest("#popSend");
    if (pb) {
      const text = $("#popText").value.trim(); if (!text) return B.toast("Type the pop-up first.");
      busy(pb, async () => {
        const s = ((await jf("GET", "/Sessions?activeWithinSeconds=960")) || []).filter((x) => x.SupportsRemoteControl && x.Id);
        let n = 0;
        for (const x of s) { try { await jf("POST", `/Sessions/${encodeURIComponent(x.Id)}/Message`, { Header: "Message from " + B.me.name, Text: text, TimeoutMs: 15000 }); n++; } catch (err) {} }
        $("#popText").value = "";
        return n ? `Sent to ${n} screen${n === 1 ? "" : "s"}.` : "No Glowfin screens are on right now.";
      });
    }
  };
};

// ---------- Versions: which Benflix each TV and phone had when it last connected ----------
const UPDATE_MESSAGE = "There's a new Glowfin update! Go to Settings > Help > Install update to get it.";
const verParts = (v) => { const m = /(\d+)\.(\d+)\.(\d+)/.exec(String(v || "")); return m ? [+m[1], +m[2], +m[3]] : null; };
const verCmp = (a, b) => { for (let i = 0; i < 3; i++) { if (a[i] !== b[i]) return a[i] - b[i]; } return 0; };
function seenAgo(iso) {
  const t = new Date(iso).getTime(); if (!t) return "not known";
  const min = Math.round((Date.now() - t) / 60000);
  if (min < 2) return "just now"; if (min < 60) return `${min} min ago`; if (min < 120) return "1 hour ago";
  if (min < 1440) return `${Math.floor(min / 60)} hours ago`; if (min < 2880) return "yesterday";
  return `${Math.floor(min / 1440)} days ago`;
}
// Saves a message the same way the TV and phone app do, so it pops up the next time they open Benflix
async function saveMessageFor(userId, header, text) {
  await updatePrefs(userId, (c) => {
    const list = String(c["benflix.messages"] || "").split("\u001E").filter((r) => r.split("\u001F").length >= 3);
    list.push([Date.now(), header, text].join("\u001F"));
    c["benflix.messages"] = list.slice(-5).join("\u001E");
  });
}
async function messagePeople(ids, text) {
  const header = "Message from " + B.me.name;
  let saved = 0, live = 0;
  for (const id of ids) { try { await saveMessageFor(id, header, text); saved++; } catch (err) {} }
  const s = ((await jf("GET", "/Sessions?activeWithinSeconds=960").catch(() => [])) || [])
    .filter((x) => x.SupportsRemoteControl && x.Id && ids.includes(x.UserId) && !String(x.DeviceId || "").startsWith("benflix-web-"));
  for (const x of s) { try { await jf("POST", `/Sessions/${encodeURIComponent(x.Id)}/Message`, { Header: header, Text: text, TimeoutMs: 15000 }); live++; } catch (err) {} }
  if (!saved && !live) throw new Error("The message couldn't be sent. Try again in a moment.");
  return live ? `Popped up on ${live} screen${live === 1 ? "" : "s"} now. Anyone else sees it the next time they open Glowfin.` : "Saved. They'll see it the next time they open Glowfin.";
}

// Who is on which Glowfin version, most behind first (the Versions page and the dot beside it in the list)
function versionRows(devs, rel) {
  const latest = verParts(rel && rel.name);
  const known = [];
  String((rel && rel.body) || "").replace(/<!-- app-change:([^|]+)\|/g, (_, v) => { const p = verParts(v); if (p && !known.some((k) => !verCmp(k, p))) known.push(p); return ""; });
  if (latest && !known.some((k) => !verCmp(k, latest))) known.push(latest);
  const oldest = known.reduce((a, b) => (a && verCmp(a, b) < 0 ? a : b), null);
  const seen = new Set();
  return (((devs && devs.Items) || devs || []))
    .filter((d) => { const id = String(d.Id || ""); return (id.startsWith("benflix-") || /^(benflix|glowfin)$/i.test(d.AppName || "")) && !id.startsWith("benflix-web-"); })
    .filter((d) => { const k = d.Id + "|" + d.LastUserId; if (seen.has(k)) return false; seen.add(k); return true; })
    .map((d) => {
      const v = verParts(d.AppVersion);
      let behind = null, plus = false;
      if (v && latest) {
        behind = verCmp(latest, v) <= 0 ? 0 : Math.max(1, known.filter((k) => verCmp(k, v) > 0).length);
        plus = behind > 0 && !!oldest && verCmp(v, oldest) < 0;
      }
      return { id: d.LastUserId, user: d.LastUserName || "Someone", device: d.CustomName || d.Name || "A device", version: d.AppVersion, seen: d.DateLastActivity, behind, plus };
    })
    .sort((a, b) => (b.behind || 0) - (a.behind || 0) || new Date(b.seen || 0) - new Date(a.seen || 0));
}
const oldVersions = async () => {
  const [devs, rel] = await Promise.all([jf("GET", "/Devices"), B.release().catch(() => null)]);
  return versionRows(devs, rel).filter((r) => r.behind > 0).length;
};
PAGES.versions = (el) => {
  el.innerHTML = `<h2>Glowfin versions</h2><p class="sub">The Glowfin version on each TV and phone the last time it connected. Message anyone who's out of date, or everyone after a big change.</p><div id="vr">${loading()}</div>`;
  let rows = [];
  const draw = async () => {
    try {
      const [devs, rel] = await Promise.all([
        jf("GET", "/Devices"),
        B.release().catch(() => null),
      ]);
      if (current !== "versions") return;
      const latest = verParts(rel && rel.name);
      rows = versionRows(devs, rel);
      const old = rows.filter((r) => r.behind > 0);
      const behindText = (r) => r.behind == null ? "Can't tell if it's up to date" : !r.behind ? "Up to date" : `${r.behind}${r.plus ? "+" : ""} update${r.behind === 1 && !r.plus ? "" : "s"} behind`;
      const dot = (r) => r.behind == null ? "off" : !r.behind ? "" : (r.behind >= 10 || r.plus) ? "bad" : "warn";
      $("#vr").innerHTML = `<div class="list"><div class="item"><span class="dot ${old.length ? "warn" : ""}"></span><div class="grow">
          <div class="t">${!rows.length ? "No Glowfin TVs or phones have connected yet" : !old.length ? "Everyone is up to date" : `${old.length} of ${rows.length} Glowfin device${rows.length === 1 ? " is" : "s are"} out of date`}</div>
          <div class="s">${latest ? `The newest version is ${esc(latest.join("."))}.` : "Couldn't check the newest version right now."} The web version is always the newest.</div></div>
          <div class="acts">${old.length ? `<button class="btn small red" data-v="old">Message everyone out of date</button>` : ""}<button class="btn small" data-v="again">Check again</button></div></div>
        ${rows.map((r, i) => `<div class="item"><span class="dot ${dot(r)}"></span><div class="grow"><div class="t">${esc(r.user)} · ${esc(r.device)}</div>
          <div class="s">Version ${esc(r.version || "not known")} · ${esc(behindText(r))} · Last on ${esc(seenAgo(r.seen))}</div></div>
          <div class="acts">${r.id ? `<button class="btn small" data-v="one" data-i="${i}">Message</button>` : ""}</div></div>`).join("")}</div>`;
    } catch (err) { if (current === "versions") $("#vr").innerHTML = `<div class="note">${esc(B.say(err))}</div>`; }
  };
  el.onclick = async (e) => {
    const b = e.target.closest("[data-v]"); if (!b) return;
    if (b.dataset.v === "again") { $("#vr").innerHTML = loading(); return draw(); }
    const old = rows.filter((r) => r.behind > 0);
    const r = b.dataset.v === "one" ? rows[+b.dataset.i] : null;
    const ids = r ? [r.id] : [...new Set(old.map((x) => x.id).filter(Boolean))];
    const text = await B.askText(r ? `Message to ${r.user}` : "Message everyone out of date", "It pops up now if Glowfin is open, or the next time they open it.", r && !r.behind ? "" : UPDATE_MESSAGE, { ok: "Send" });
    if (!text || !text.trim()) return;
    busy(b, () => messagePeople(ids, text.trim()));
  };
  draw();
};

PAGES.chores = (el) => {
  el.innerHTML = `<h2>Jobs</h2><p class="sub">Everything Tower does by itself: its own jobs first, then Jellyfin's. Run one now if you don't want to wait for its turn.</p>
    <div id="tj" style="margin-bottom:16px"></div><h3 class="section-title">Jellyfin's jobs</h3>
    <div class="list" style="margin-bottom:16px"><div class="item"><span class="dot warn"></span><div class="grow"><div class="t">Restart Jellyfin</div><div class="s">Fixes most odd problems. Everyone watching is cut off for about a minute.</div></div><div class="acts"><button class="btn small" id="restartJf">Restart Jellyfin</button></div></div></div>
    <div id="ch">${loading()}</div>`;
  const draw = async () => {
    try {
      const tasks = ((await jf("GET", "/ScheduledTasks?isHidden=false")) || []).sort((a, b) => (b.State === "Running") - (a.State === "Running") || a.Name.localeCompare(b.Name));
      if (current !== "chores") return;
      $("#ch").innerHTML = `<div class="list">` + tasks.map((t) => {
        const r = t.LastExecutionResult, running = t.State !== "Idle";
        const failed = r && (r.Status === "Failed" || r.Status === "Aborted");
        return `<div class="item"><span class="dot ${running ? "" : failed ? "bad" : "off"}"></span>
          <div class="grow"><div class="t">${esc(t.Name)}</div>
            <div class="s">${running ? `Running${t.CurrentProgressPercentage != null ? " · " + Math.round(t.CurrentProgressPercentage) + "%" : ""}` : r ? (failed ? "Failed " : "Last ran ") + esc(when(r.EndTimeUtc)) : "Hasn't run yet"}${failed && r.ErrorMessage ? " · " + esc(r.ErrorMessage) : ""}</div>
            ${running && t.CurrentProgressPercentage != null ? `<div class="bar"><i style="width:${t.CurrentProgressPercentage}%"></i></div>` : ""}</div>
          <div class="acts">${running ? "" : `<button class="btn small" data-run="${esc(t.Id)}" data-name="${esc(t.Name)}">Run now</button>`}</div></div>`;
      }).join("") + `</div>`;
    } catch (err) { if (current === "chores") $("#ch").innerHTML = `<div class="note">${esc(B.say(err))}</div>`; }
  };
  el.onclick = async (e) => {
    const b = e.target.closest("[data-run]");
    if (b) busy(b, async () => { await jf("POST", `/ScheduledTasks/Running/${encodeURIComponent(b.dataset.run)}`); setTimeout(draw, 800); return `${b.dataset.name} started.`; });
    if (e.target.id === "restartJf") {
      if (!await B.ask("Restart Jellyfin now? Everyone watching is cut off for about a minute.")) return;
      busy(e.target, async () => { await jf("POST", "/System/Restart"); return "Jellyfin is restarting. Give it a minute."; });
    }
  };
  cardPage("jobs", el, $("#tj"));
  draw(); every(5000, draw);
};


// ---------- This week: the Sunday report card ----------
const shortDay = (sec) => new Date(sec * 1000).toLocaleDateString(undefined, { weekday: "short", day: "numeric", month: "short" });
PAGES.week = (el) => {
  el.innerHTML = `<p class="sub">A short look back at the last 7 days. It's ready fresh every Sunday morning.</p><div id="wk">${loading()}</div>`;
  const draw = async (fresh) => {
    let r;
    try { r = await call("GET", "api/admin/care/report" + (fresh ? "?fresh=1" : "")); } catch (err) { if (current === "week") $("#wk").innerHTML = `<div class="note">${esc(B.say(err))}</div>`; return; }
    if (current !== "week") return;
    const sundayNote = new Date().getDay() === 0 ? `<div class="note">It's Sunday: here's your report card.</div>` : "";
    const watchers = (r.watchers || []).map((w, i) => `<div class="item"><div class="grow"><div class="t">${i === 0 ? "🏆 " : ""}${esc(w.name)}</div><div class="s">${w.plays} thing${w.plays === 1 ? "" : "s"} played</div></div></div>`).join("");
    $("#wk").innerHTML = sundayNote + `<p class="sub">${esc(shortDay(r.from))} to ${esc(shortDay(r.to))}</p>
      <div class="tiles">
        ${tile("Movies added", String(r.added_movies))}${tile("Episodes added", String(r.added_episodes))}
        ${tile("Files play-tested", String(r.checked))}${tile("Subtitles fixed", String(r.subtitles_fixed))}
        ${(r.disks || []).map((d) => tile("Space left", bytes(d.free), Math.round(100 * d.used / (d.used + d.free)))).join("")}
      </div>
      <h3 class="section-title">Needs you</h3><div class="list">${(r.needs || []).map((n) => `<div class="item needs"><div class="grow"><div class="t">${esc(n)}</div></div></div>`).join("") || `<div class="empty">Nothing needs you. Nice week.</div>`}</div>
      <h3 class="section-title">Who watched the most</h3><div class="list">${watchers || `<div class="empty">Nobody watched anything this week.</div>`}</div>
      <h3 class="section-title">New this week</h3><div class="list">
        ${(r.movie_names || []).length ? `<div class="item"><div class="grow"><div class="t">Movies</div><div class="s">${esc(r.movie_names.join(", "))}${r.added_movies > r.movie_names.length ? ` and ${r.added_movies - r.movie_names.length} more` : ""}</div></div></div>` : ""}
        ${(r.show_names || []).length ? `<div class="item"><div class="grow"><div class="t">Shows</div><div class="s">${esc(r.show_names.join(", "))}</div></div></div>` : ""}
        ${!(r.movie_names || []).length && !(r.show_names || []).length ? `<div class="empty">Nothing new this week.</div>` : ""}
      </div>
      <h3 class="section-title">Fixed by itself</h3><div class="list"><div class="item"><div class="grow"><div class="t">${r.subtitles_fixed} subtitle file${r.subtitles_fixed === 1 ? "" : "s"} lined up, ${r.broken} file${r.broken === 1 ? "" : "s"} flagged by the play test, ${r.removed} thing${r.removed === 1 ? "" : "s"} tidied away</div></div></div></div>
      <div class="acts" style="margin-top:14px"><button class="btn small" id="wkFresh">${B.I("restart")} Check again now</button></div>`;
    $("#wkFresh").onclick = (e) => B.busy(e.target, async () => { await draw(true); });
  };
  draw(false);
};

// ---------- Tidy-up: things nobody watched in a year, and the biggest ----------
PAGES.tidy = (el) => {
  el.innerHTML = `<p class="sub">Things nobody has watched in over a year, and the biggest files. Nothing is removed unless you tick it and press Remove. Removing goes through Radarr or Sonarr, so they won't download it again.</p><div id="td">${loading("Looking through the whole library… this can take a minute.")}</div>`;
  const ticked = new Map();
  let data = null, view = "old";
  const row = (r) => {
    const key = r.app + ":" + r.id;
    const seen = r.watched > 1 ? `last watched ${new Date(r.watched * 1000).toLocaleDateString(undefined, { month: "short", year: "numeric" })}` : r.watched === 1 ? "watched once, a long time ago" : "never watched";
    return `<label class="item" style="cursor:pointer"><input type="checkbox" data-k="${esc(key)}" ${ticked.has(key) ? "checked" : ""} style="width:20px;height:20px;flex:none">
      ${r.jellyfin_id ? `<img src="api/web/jf/Items/${encodeURIComponent(r.jellyfin_id)}/Images/Primary?maxHeight=90&api_key=${encodeURIComponent(B.me.token)}" alt="" style="width:40px;height:60px;border-radius:4px;object-fit:cover;background:#333;flex:none" onerror="this.style.visibility='hidden'">` : ""}
      <div class="grow"><div class="t">${esc(r.title)}${r.year ? ` (${r.year})` : ""}</div><div class="s">${esc(r.kind)} · ${bytes(r.size)} · ${esc(seen)} · added ${new Date(r.added * 1000).toLocaleDateString(undefined, { month: "short", year: "numeric" })}</div></div></label>`;
  };
  const draw = () => {
    if (current !== "tidy") return;
    const list = view === "old" ? data.old : data.big;
    const all = new Map([...data.old, ...data.big].map((r) => [r.app + ":" + r.id, r]));
    const total = [...ticked.keys()].reduce((n, k) => n + ((all.get(k) || {}).size || 0), 0);
    $("#td").innerHTML = `${!data.radarr && !data.sonarr ? `<div class="note">Radarr and Sonarr aren't connected to Tower's helper. Run the Glowfin setup command again.</div>` : ""}
      <div class="tabs" style="margin-bottom:12px"><button class="chip ${view === "old" ? "on" : ""}" data-v="old">Not watched in a year (${data.old_count}, ${bytes(data.old_total)})</button><button class="chip ${view === "big" ? "on" : ""}" data-v="big">Biggest</button></div>
      <div class="list">${list.map(row).join("") || `<div class="empty">${view === "old" ? "Everything has been watched in the last year." : "Nothing found."}</div>`}</div>
      <div class="acts" style="margin-top:14px;position:sticky;bottom:12px"><button class="btn white" id="tdGo" ${ticked.size ? "" : "disabled"}>Remove ${ticked.size || ""} ticked${ticked.size ? " (frees " + bytes(total) + ")" : ""}</button></div>`;
    el.querySelectorAll("[data-v]").forEach((b) => { b.onclick = () => { view = b.dataset.v; draw(); }; });
    el.querySelectorAll("[data-k]").forEach((c) => { c.onchange = () => { if (c.checked) ticked.set(c.dataset.k, all.get(c.dataset.k)); else ticked.delete(c.dataset.k); draw(); }; });
    $("#tdGo").onclick = async (e) => {
      const picks = [...ticked.values()];
      const names = picks.slice(0, 6).map((r) => r.title).join(", ") + (picks.length > 6 ? ` and ${picks.length - 6} more` : "");
      if (!(await B.ask(`Remove ${picks.length} for good?`, `${names}. The files are deleted from Tower and Radarr/Sonarr forget them. This can't be undone.`, "Remove", "Cancel").catch(() => false))) return;
      B.busy(e.target, async () => {
        const res = await call("POST", "api/admin/care/tidy/remove", { sure: true, items: picks.map((r) => ({ app: r.app, id: r.id, title: r.title })) });
        ticked.clear();
        $("#td").innerHTML = loading("Updating the lists…");
        fetchLists(true);
        return res.message;
      });
    };
  };
  const fetchLists = async (fresh) => {
    try {
      for (let i = 0; i < 60; i++) {
        const d = await call("GET", "api/admin/care/tidy" + (fresh && i === 0 ? "?fresh=1" : ""));
        if (current !== "tidy") return;
        if (!d.working) { data = d; if (d.problem) $("#td").innerHTML = `<div class="note">${esc(d.problem)}</div>`; else draw(); return; }
        await new Promise((r) => setTimeout(r, 5000));
      }
    } catch (err) { if (current === "tidy") $("#td").innerHTML = `<div class="note">${esc(B.say(err))}</div>`; }
  };
  fetchLists(false);
};

// ---------- Night-time play test ----------
PAGES.playtest = (el) => {
  el.innerHTML = `<p class="sub">Every night Tower opens each new file for a few seconds to check it plays, has sound and is in the right language.</p><div id="pt">${loading()}</div>`;
  const item = (r, kind) => `<div class="item ${kind === "bad" ? "needs" : ""}"><div class="grow"><div class="t">${esc(r.name)}</div><div class="s">${esc((kind === "bad" ? r.problems : r.notes).join(" · "))} · checked ${esc(B.when ? B.when(new Date(r.at * 1000).toISOString()) : "")}</div></div>
    <div class="acts"><button class="btn small" data-again="${esc(r.id)}">Check again</button><button class="btn small" data-ok="${esc(r.id)}">It's fine</button></div></div>`;
  const draw = (s) => {
    if (current !== "playtest") return;
    $("#pt").innerHTML = `${s.on ? "" : `<div class="note">The play test isn't on Tower yet. Run the Glowfin setup command again.</div>`}
      <div class="tiles">${tile("Checked this week", String(s.checked_this_week))}${tile("Broken", String(s.broken.length))}${tile("Worth a look", String(s.look.length))}${tile("Last check", s.last ? shortDay(s.last) : "Not yet")}</div>
      <h3 class="section-title">Broken</h3><div class="list">${s.broken.map((r) => item(r, "bad")).join("") || `<div class="empty">Every new file played fine.</div>`}</div>
      <h3 class="section-title">Worth a look</h3><div class="list">${s.look.map((r) => item(r, "look")).join("") || `<div class="empty">Nothing odd.</div>`}</div>`;
    el.querySelectorAll("[data-ok]").forEach((b) => { b.onclick = () => B.busy(b, async () => { draw(await call("POST", `api/admin/care/playtest/${encodeURIComponent(b.dataset.ok)}/ok`)); }); });
    el.querySelectorAll("[data-again]").forEach((b) => { b.onclick = () => B.busy(b, async () => (await call("POST", `api/admin/care/playtest/${encodeURIComponent(b.dataset.again)}/again`)).message); });
  };
  call("GET", "api/admin/care/playtest").then(draw).catch((err) => { if (current === "playtest") $("#pt").innerHTML = `<div class="note">${esc(B.say(err))}</div>`; });
};
