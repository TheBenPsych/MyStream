/* Benflix web: the Games door. Your RomM console games, played right in the browser with
   EmulatorJS. In-game saves are shared with the TV and phone (kept on Tower per person). */
"use strict";

// RomM console folder -> EmulatorJS system
const EJS_CORES = {
  nes: "nes", famicom: "nes", snes: "snes", sfam: "snes", n64: "n64", gb: "gb", gbc: "gb", gba: "gba", nds: "nds",
  genesis: "segaMD", megadrive: "segaMD", "genesis-slash-megadrive": "segaMD", sms: "segaMS", gamegear: "segaGG", segacd: "segaCD", sega32: "sega32x",
  psx: "psx", saturn: "segaSaturn", tg16: "pce", pce: "pce", "turbografx16--1": "pce", "turbografx-16": "pce", "pc-engine": "pce", pcengine: "pce",
  atari2600: "atari2600", "atari-2600": "atari2600", atari7800: "atari7800", "atari-7800": "atari7800", lynx: "lynx", "atari-lynx": "lynx",
  ngp: "ngp", ngpc: "ngp", "neo-geo-pocket": "ngp", "neo-geo-pocket-color": "ngp", ws: "ws", wsc: "ws", wonderswan: "ws", "wonderswan-color": "ws",
  virtualboy: "vb", "virtual-boy": "vb", arcade: "arcade", fbneo: "arcade", mame: "arcade", cps1: "arcade", cps2: "arcade", cps3: "arcade", neogeoaes: "arcade", neogeomvs: "arcade",
  coleco: "coleco", colecovision: "coleco", "3do": "3do",
  // Other folder names the TV and phone app know (games/Consoles.kt)
  fds: "nes", "sega-cd": "segaCD", ps1: "psx", playstation: "psx", a2600: "atari2600", 2600: "atari2600", a7800: "atari7800", 7800: "atari7800",
  atarilynx: "lynx", neogeopocket: "ngp", neogeopocketcolor: "ngp", wonderswancolor: "ws", vb: "vb", "neo-geo": "arcade", "nintendo-64": "n64", nintendo64: "n64",
  turbografx16: "pce", "tg-cd": "pce", "pce-cd": "pce", pcecd: "pce",
};
// ---------- how strong is this computer? ----------
// Like the TV and phone app (games/DevicePower.kt): look at this computer, work out roughly how fast it is, and say
// which consoles run well here. A browser can't read the chip's name, so Glowfin times a short bit of maths
// instead (about a tenth of a second, once a month), and also looks at the graphics. The Glowfin app for
// computers adds the real chip name and memory size.
// How much each console needs. Anything not listed is light and runs anywhere.
const EJS_NEED = { psx: 1, sega32x: 1, "3do": 1, n64: 2, nds: 2, segaSaturn: 2 };
const POWER_KEY = "glowfin.power.v2"; // v2: the old saved check could hold a wrong graphics card name
const powerSpeed = () => {
  // The same sort of work an emulator does all day; the best of five tries, so a busy moment doesn't count
  const N = 4e6, a = new Int32Array(4096);
  let best = 1e9;
  for (let r = 0; r < 5; r++) {
    const t = performance.now();
    let x = 0x9E3779B9 | 0, sum = 0;
    for (let i = 0; i < N; i++) { x ^= x << 13; x ^= x >>> 17; x ^= x << 5; const k = x & 4095; a[k] = (a[k] + (x >>> 3)) | 0; sum = (sum + a[(k * 7) & 4095]) | 0; }
    const d = performance.now() - t;
    if (d < best) best = d;
    if (sum === 1) a[0] = 1;
  }
  // 1.0 is about a 2019 laptop; a new desktop is near 2, a Steam Deck near 1, a cheap phone near 0.2
  return 8 / Math.max(best, 0.5);
};
const powerGraphics = () => {
  try {
    const c = document.createElement("canvas");
    const gl2 = c.getContext("webgl2");
    const gl = gl2 || c.getContext("webgl");
    if (!gl) return { gl: 0, name: "" };
    const ext = gl.getExtension("WEBGL_debug_renderer_info");
    let name = String((ext && gl.getParameter(ext.UNMASKED_RENDERER_WEBGL)) || "");
    // Firefox hides the real card and says a stand-in like "NVIDIA GeForce GTX 980, or similar" (Ben has an RTX 3090)
    const vague = /,\s*or similar/i.test(name);
    name = name.replace(/,\s*or similar/i, "");
    // "ANGLE (AMD, AMD Radeon Graphics (radeonsi vangogh), OpenGL 4.6)" -> "AMD Radeon Graphics"
    const m = /^ANGLE \(([^,]+),\s*([^,]+)/.exec(name);
    if (m) name = m[2];
    name = name.replace(/\s*\(.*$/, "").replace(/\s*(Direct3D|OpenGL|Vulkan).*$/i, "").replace(/^ANGLE\s*/i, "").trim();
    const soft = /swiftshader|llvmpipe|software|basic render/i.test(name);
    return { gl: soft ? 1 : gl2 ? 2 : 1, name: soft ? "" : name, soft, vague };
  } catch (e) { return { gl: 0, name: "" }; }
};
// WebGPU tells which family of card it is, even when WebGL is hiding the name (Firefox)
const GPU_FAMILY = {
  nvidia: { blackwell: "RTX 50 series", lovelace: "RTX 40 series", ada: "RTX 40 series", ampere: "RTX 30 series", turing: "RTX 20 / GTX 16 series", pascal: "GTX 10 series", maxwell: "GTX 900 series" },
  amd: { "rdna-4": "Radeon RX 9000 series", "rdna-3": "Radeon RX 7000 series", "rdna-2": "Radeon RX 6000 series", "rdna-1": "Radeon RX 5000 series", "gcn-5": "Radeon Vega", "gcn-4": "Radeon RX 400/500 series" },
  intel: { alchemist: "Arc A series", battlemage: "Arc B series" },
};
const VENDOR_NAME = { nvidia: "NVIDIA", amd: "AMD", intel: "Intel", apple: "Apple", qualcomm: "Qualcomm", arm: "Arm" };
const powerWebGpu = async () => {
  try {
    if (!navigator.gpu) return null;
    const ad = await Promise.race([navigator.gpu.requestAdapter({ powerPreference: "high-performance" }), new Promise((r) => setTimeout(() => r(null), 2500))]);
    const info = ad && (ad.info || (ad.requestAdapterInfo && await ad.requestAdapterInfo()));
    if (!info) return null;
    const vendor = String(info.vendor || "").toLowerCase(), arch = String(info.architecture || "").toLowerCase();
    const desc = String(info.description || "").replace(/\s*\(.*$/, "").trim();
    if (desc && !/basic render|swiftshader|llvmpipe|or similar/i.test(desc)) return desc;
    const fam = (GPU_FAMILY[vendor] || {})[arch];
    const v = VENDOR_NAME[vendor] || "";
    return fam ? `${v} ${fam}`.trim() : "";
  } catch (e) { return null; }
};
// Big cards (NVIDIA, AMD RX, Intel Arc) draw the heavy consoles easily
const gpuStrong = (n) => /geforce|rtx|gtx|quadro|radeon\s*(rx|pro|vii)|\brx\s*\d|arc\s*[ab]\d|arc [ab] series/i.test(n || "");
const powerKind = (hw) => ((hw && hw.steamDeck) ? "Steam Deck" : /Android|iPhone|iPod/i.test(navigator.userAgent) && /Mobile/i.test(navigator.userAgent) ? "phone" : /iPad|Android/i.test(navigator.userAgent) ? "tablet" : "computer");
const powerFit = (p, core) => {
  const need = EJS_NEED[core] || 0;
  if (!need || !p) return "good";
  if (need === 1) return p.score >= 0.3 ? "good" : p.score >= 0.15 ? "slow" : "no";
  // The big ones also draw with the graphics chip; without one they crawl
  if (p.gl < 2 && !p.gpuStrong && (core === "n64" || core === "nds")) return p.score >= 0.75 && p.gl ? "slow" : "no";
  return p.score >= 0.65 ? "good" : p.score >= 0.35 ? "slow" : "no";
};
let powerNow = loadJson(POWER_KEY, null);
if (powerNow && !(powerNow.at > Date.now() - 30 * 86400000 && powerNow.score > 0)) powerNow = null;
// Glowfin: this computer's strength. Measured once, then remembered for a month (again: true measures now).
B.power = async (again) => {
  if (powerNow && !again) return powerNow;
  let hw = null;
  try { if (window.glowfinDesktop && window.glowfinDesktop.hardware) hw = await window.glowfinDesktop.hardware(); } catch (e) {}
  await new Promise((r) => setTimeout(r, 30)); // let the page draw first
  const g = powerGraphics();
  // The graphics card's name: the Glowfin app asks the computer itself; a browser says what it's allowed to.
  // Firefox swaps in a stand-in name, so then try WebGPU, and if that can't say either, don't guess a model.
  let gpu = (hw && hw.gpuName) || "";
  if (!gpu && g.vague) {
    gpu = (await powerWebGpu()) || "";
    if (!gpu) { const v = (g.name.match(/^(NVIDIA|AMD|Intel|Apple)/i) || [])[1]; gpu = v ? `${v} graphics (this browser hides the exact model)` : ""; }
  }
  if (!gpu) gpu = g.name;
  const cores = (hw && hw.cores) || navigator.hardwareConcurrency || 0;
  const ram = (hw && hw.ramGb) || navigator.deviceMemory || 0;
  const chip = hw && hw.cpu ? hw.cpu.replace(/\((R|TM)\)/gi, "").replace(/\b(CPU|Processor)\b/gi, "").replace(/@.*$/, "").replace(/\s+/g, " ").trim() : "";
  const parts = [chip, cores ? `${cores} cores` : "", ram ? (hw ? `${Math.round(ram)} GB memory` : ram >= 8 ? "8 GB memory or more" : `${ram} GB memory`) : "", gpu].filter(Boolean);
  powerNow = { at: Date.now(), score: Math.round(powerSpeed() * 100) / 100, gl: g.gl, kind: powerKind(hw), gpuStrong: gpuStrong(gpu), summary: parts.join(" · "), app: !!hw };
  store(POWER_KEY, JSON.stringify(powerNow));
  return powerNow;
};
// "good", "slow" (may be slow here) or "no" (too much for this computer) for a console folder
B.gameFit = (slug) => (EJS_CORES[slug] ? powerFit(powerNow, EJS_CORES[slug]) : "no");
// Benflix: whether this console's games play in the browser (Search uses it too)
B.webPlayable = (slug) => !!EJS_CORES[slug] && B.gameFit(slug) !== "no";
// Benflix security: one fixed version of the game player, never "whatever is newest today", so a change on
// their website can't reach Benflix by itself. To update: check the newest at https://www.npmjs.com/package/@emulatorjs/emulatorjs
// Backups (Ben 2026-12-08, F9): the game player comes through Tower, which keeps a copy of every file it hands
// out, so games still start when the EmulatorJS site is down. Their site is only the backup.
const EJS_SITE = "https://cdn.emulatorjs.org/4.2.3/data/";
const EJS_DATA = "ejs/4.2.3/data/";
B.gamesList = () => B.cached("games", 300000, () => B.call("GET", "api/games"));
const cover = (g) => (g.cover ? `${g.cover}?api_key=${enc(B.me.token)}` : "");
const playableHere = (c) => B.webPlayable(c.slug);
const slowNote = (slug) => (B.gameFit(slug) === "slow" ? `May be slow on this ${powerNow ? powerNow.kind : "computer"}` : "");
const gameCard = (g, sub) => {
  B.items["g" + g.id] = g;
  return `<a class="poster gm" href="#/game/${g.id}" data-id="g${g.id}" title="${esc(g.name)}"><div class="im" style="position:relative">${g.players >= 2 ? `<span class="gplayers">${g.players}P</span>` : ""}${cover(g) ? `<i class="gbk" style="background-image:url('${cover(g)}')"></i><img class="art" src="${cover(g)}" alt="" loading="lazy" decoding="async">` : `<div class="noart" style="--door:var(--games)"><span class="nt">${esc(g.name)}</span></div>`}</div><div class="cap"><span class="nm">${esc(g.name)}</span><small>${esc(sub || g.console || "")}</small></div></a>`;
};
const favKey = () => "benflix.gamefavs." + B.me.id;
const favs = () => loadJson(favKey(), []);
// Hearts used to stay in the browser (or on the TV) they were pressed in. They now live on the person's profile, in the
// same place the TV and phone app keep them ("benflix_gamefavs": the game numbers, "0" when there are none).
// The first time, the hearts already in this browser are added to the ones on the profile.
const FAV_PREF = "benflix_gamefavs";
const favList = (v) => String(v || "").split(",").map((x) => +x).filter((x) => x > 0);
const favWords = (l) => l.join(",") || "0";
let favSaving = 0; // hearts on their way to the profile
const favJoined = () => favKey() + ".joined";
const syncFavs = () => (B.me.kids ? Promise.resolve() : B.cached("game-favs-" + B.me.id, 60000, async () => {
  const before = JSON.stringify(favs());
  const c = ((await B.prefs()) || {}).CustomPrefs || {};
  const saved = favList(c[FAV_PREF]);
  const joined = loadJson(favJoined(), false) && c[FAV_PREF] != null;
  const all = joined ? saved : [...new Set([...saved, ...favs()])];
  if (favWords(all) !== favWords(saved)) await B.savePrefs((p) => { p[FAV_PREF] = favWords([...new Set([...favList(p[FAV_PREF]), ...all])]); });
  // A heart pressed while this was on its way wins
  if (JSON.stringify(favs()) === before && !favSaving) store(favKey(), JSON.stringify(all));
  store(favJoined(), "true");
  return true;
})).catch((e) => console.warn("Couldn't read the game hearts", e));
const saveFav = (id, on) => {
  if (B.me.kids) return;
  favSaving++;
  B.savePrefs((p) => { const l = favList(p[FAV_PREF]).filter((x) => x !== id); if (on) l.unshift(id); p[FAV_PREF] = favWords(l); })
    .catch((e) => { console.warn("Couldn't save the heart", e); store(favJoined(), "false"); }).finally(() => { favSaving--; });
};

// Glowfin G1 (Ben's pick, Nov 2026): the same word tabs as Movies and Music: For you | Consoles | Movie games |
// Party | Scores. For you = the top area (the game you're on and what it works with), then Continue playing,
// Movie puzzles, Favourites and Arcade. Each other tab holds one kind of game.
const GAME_PLACES = ["home", "movie", "consoles", "party", "table", "scores", "mine"];
const worksWith = (remote) => `<span class="gw-chips">${[remote ? "Remote" : "", "Controller", "Phone"].filter(Boolean).map((x) => `<span class="gw-chip">${x}</span>`).join("")}</span>`;
const describeGame = (g, kick) => `<div class="kick">${esc(kick || [g.console, g.year || ""].filter(Boolean).join(" · "))}</div><div class="t">${esc(g.name)}</div><div class="ov">Plays in your browser. Use the keyboard or a controller.</div>${worksWith(false)}`;

// Under the console tiles: what this computer is, and which consoles were left out for being too much for it
const powerLine = (consoles) => {
  const p = powerNow;
  if (!p) return "";
  const tooMuch = consoles.filter((c) => EJS_CORES[c.slug] && B.gameFit(c.slug) === "no" && c.games.length).map((c) => c.name);
  const slow = consoles.filter((c) => B.gameFit(c.slug) === "slow" && c.games.length).map((c) => c.name);
  const good = consoles.filter((c) => B.gameFit(c.slug) === "good" && c.games.length).map((c) => c.name);
  const say = `Too much for this ${p.kind}, so not shown: ${tooMuch.join(", ")}.`;
  // Easier to use 14 (Ben 2026-12-26): what plays well here comes first, the part names go last and small
  const some = good.length > 8 ? `${good.slice(0, 7).join(", ")} and ${good.length - 7} more` : good.join(", ");
  const lead = !good.length ? `Consoles may be slow on this ${p.kind}` : good.length === 1 ? `1 console plays well on this ${p.kind}` : `${good.length} consoles play well on this ${p.kind}`;
  return `<div class="wrap gpower"><p class="dim" style="max-width:80ch;margin:0 0 10px"><b style="color:var(--ink)">${esc(lead)}</b>${some ? `<br>${esc(some)}` : ""}${slow.length ? `<br>May be slow: ${esc(slow.join(", "))}.` : ""}${tooMuch.length ? `<br>${esc(say)}` : ""}${p.summary ? `<br><small>${esc(p.summary)}</small>` : ""}</p><button class="btn small" id="gPower">Check again</button></div>`;
};

// The cover of the game you're on stands at the top right of For you (box art keeps its shape)
const setGameCover = (src) => {
  const art = $("#gTop .art");
  if (!art) return;
  if (!src) { art.classList.remove("on"); return; }
  if (art.dataset.src === src) return;
  art.dataset.src = src;
  B.coverLight(src);
  art.classList.remove("on");
  const probe = new Image();
  probe.onload = () => {
    if (art.dataset.src !== src || !art.isConnected) return;
    art.style.aspectRatio = probe.naturalWidth && probe.naturalHeight ? Math.min(1.5, Math.max(0.5, probe.naturalWidth / probe.naturalHeight)) : "";
    art.style.backgroundImage = `url('${src.replace(/'/g, "%27")}')`;
    requestAnimationFrame(() => art.classList.add("on"));
  };
  probe.src = src;
};
const wireGameCover = () => {
  let timer;
  const point = (e) => {
    const c = e.target.closest("#rows .poster, #rows [data-bg]");
    const img = c && c.querySelector("img");
    if (!img || B.titleOpen()) return;
    clearTimeout(timer);
    timer = setTimeout(() => setGameCover(img.currentSrc || img.src), 250);
  };
  B.page().addEventListener("mouseover", point);
  B.page().addEventListener("focusin", point);
  // The wait stops with the page: a cover you had just passed used to turn up on the next tab
  B.onLeave(() => { clearTimeout(timer); B.page().removeEventListener("mouseover", point); B.page().removeEventListener("focusin", point); });
};

// Keep playing's place on For you while the console games are on their way: the same height as the real row
const KEEP_WAIT = `<section class="rowx at0" id="gKeep" aria-busy="true"><h3>Keep playing</h3><div class="strip">${`<div class="poster gm gwait"><div class="im"></div><div class="cap"><span class="nm">&nbsp;</span><small>&nbsp;</small></div></div>`.repeat(12)}</div></section>`;
const firstGameCover = () => { const f = $("#rows [data-bg] img"); if (f) setGameCover(f.currentSrc || f.src); };

B.route(/^\/games(?:\?.*)?$/, async (m, nav) => {
  // Ember Road leads Party games (Ben 2026-12-23), so its old address goes there
  const place = B.q("p") === "ember" ? "party" : GAME_PLACES.includes(B.q("p")) ? B.q("p") : "home";
  const home = place === "home";
  // Glowfin new look (part 3): For you gets the top, which says what the game you're on is
  const withTop = home;
  B.page().innerHTML = B.top("Games", DOORS.games.color) + (withTop ? `<section class="door-top gtop${home ? " optop" : ""}" id="gTop"${home && !B.me.kids ? ' data-open="1"' : ""}><div class="art"></div><div class="info" id="gInfo"></div></section>` : "") + `<div class="rows gpage${withTop ? " ghome" : ""}" id="rows">${B.spinner("rows")}</div>`;
  B.wireTop();
  const rows = $("#rows");
  if (withTop) { B.lightLeave(); wireGameCover(); }
  // Glowfin's own games (puzzles, party games, table games, Ember Road) don't need RomM
  if (place === "movie" || place === "party" || place === "table" || place === "scores") {
    if (!B.bgRows) { rows.innerHTML = ""; return; }
    try {
      rows.innerHTML = place === "scores" ? await B.bgScores() : B.bgRows(place === "movie" ? ["puzzles"] : place === "table" ? ["table"] : ["ember", "party"]);
    } catch (e) { rows.innerHTML = `<div class="wrap empty">${esc(B.say(e))}</div>`; }
    if (place === "party") rows.insertAdjacentHTML("beforeend", `<div class="wrap"><p class="dim" style="max-width:62ch">Party games run on the TV. Everyone opens Glowfin on their Android phone, goes to Games and presses Join a party, then answers on the phone. 3 to 8 players.</p></div>`);
    if (place === "table") rows.insertAdjacentHTML("beforeend", `<div class="wrap"><p class="dim" style="max-width:62ch">Every table game plays right here. Pass the ${powerNow ? powerNow.kind : powerKind()} to a friend, or play against Glowfin. On the TV app, friends can join a card game with their phones.</p></div>`);
    if (B.bgWire) B.bgWire(rows, null);
    if (place === "movie") B.bgFill(rows, null);
    return;
  }
  // For you: Glowfin's own games show at once, without waiting for the console games or the profile's settings.
  // Rows already on screen never move: Keep playing keeps its place on top from the last visit (keepKey), and anything
  // else that arrives goes underneath.
  const own = home && B.bgRows && !B.q("q") ? B.bgRows(["puzzles"]) : "";
  const keepKey = "benflix.gamekeep." + B.me.id;
  let pointed = false;
  if (own) {
    rows.innerHTML = (loadJson(keepKey, false) ? KEEP_WAIT : "") + own + `<i id="gMore" hidden></i>`;
    B.bgWire(rows, $("#gInfo"), !!$("#gKeep"));
    B.bgFill(rows, $("#gInfo"));
    const touched = (e) => { if (e.target.closest("#rows .poster")) pointed = true; };
    rows.addEventListener("mouseover", touched);
    rows.addEventListener("focusin", touched);
    if (!$("#gKeep")) firstGameCover();
    if (!B.phoneTop()) B.lockTop($("#gTop"), rows);
  }
  let data, recent;
  try { [data, recent] = await Promise.all([B.gamesList(), B.call("GET", "api/saves/recent").catch(() => ({ games: [], failed: true })), B.power(), syncFavs()]); }
  catch (e) {
    if (!B.alive(nav)) return;
    // Polish round 4 L2: Live TV's shape, plain words for the family, the technical line (RomM) only for the main profile
    const sorry = B.emptyPage("pad", "Console games can't be reached right now", own ? "Glowfin's own games still work. Try the console games again in a minute." : "Try again in a minute. If it stays like this, tell Ben.",
      '<button class="btn white" onclick="B.render()">Try again</button><a class="btn" href="#/home">Go to Home</a>', B.say(e));
    if (!own) { rows.innerHTML = sorry; return; }
    // For you still has Glowfin's own games when the console games can't load
    const wait = $("#gKeep");
    B.bgFill(rows, $("#gInfo"));
    $("#gMore").outerHTML = sorry;
    if (!wait) return;
    // Keep playing's place stays as tall as it was, so the games under it don't move
    wait.style.height = wait.getBoundingClientRect().height + "px";
    wait.querySelector(".strip").outerHTML = `<div class="wrap"><p class="dim">These come back when the console games do.</p></div>`;
    wait.removeAttribute("aria-busy");
    if (!pointed) { B.bgFirst(rows, $("#gInfo")); firstGameCover(); }
    return;
  }
  if (!B.alive(nav)) return;
  const consoles = data.consoles.filter(playableHere).map((c) => Object.assign({}, c, { games: c.games.map((g) => Object.assign({ console: c.name, slug: c.slug }, g)) }));
  const all = consoles.flatMap((c) => c.games);
  const byId = {}; all.forEach((g) => { byId[g.id] = g; });
  const text = (B.q("q") || "").toLowerCase();
  const cont = (recent.games || []).map((r) => byId[r.id]).filter(Boolean);
  const fav = favs().map((id) => byId[id]).filter(Boolean);
  if (text) {
    rows.innerHTML = B.row(`Games matching “${B.q("q")}”`, all.filter((g) => g.name.toLowerCase().includes(text)).slice(0, 60).map((g) => gameCard(g))) || `<div class="wrap empty">No games match that.</div>`;
    return;
  }
  // New UI 4: My List = the console games with a heart, as a wall
  if (place === "mine") {
    rows.innerHTML = fav.length ? `<div class="wrap"><div class="grid">${fav.map((g) => gameCard(g)).join("")}</div></div>`
      : `<div class="wrap empty">Nothing on your list yet. Open a console game and press its heart.</div>`;
    return;
  }
  if (home) {
    const keep = B.row("Keep playing", cont.map((g) => gameCard(g, "Keep playing")));
    const more = B.row("Favourites", fav.map((g) => gameCard(g)));
    const wait = $("#gKeep");
    if (!own) rows.innerHTML = keep + more;
    else {
      if (wait) wait.outerHTML = keep;
      $("#gMore").outerHTML = (wait ? "" : keep) + more;
    }
    if (!recent.failed) store(keepKey, cont.length ? "true" : "false");
    // The top says what the first cover is, unless you're already looking at another one
    if (!pointed && (wait || !own)) {
      const first = cont[0] || (own ? null : fav[0]);
      if (first) { $("#gInfo").innerHTML = describeGame(first, "Keep playing · " + first.console); setGameCover(cover(first)); }
      else if (own) { B.bgFirst(rows, $("#gInfo")); firstGameCover(); }
    }
    if (!own && !B.phoneTop()) B.lockTop($("#gTop"), rows);
    B.wireOpen($("#gTop"), rows, (a) => { const g = B.items[a.dataset.id]; if (g) { $("#gInfo").innerHTML = describeGame(g); setGameCover(cover(g)); } }, { kind: gameKind });
  } else {
    const arcade = consoles.filter((c) => EJS_CORES[c.slug] === "arcade").flatMap((c) => c.games);
    rows.innerHTML = [
      `<section class="rowx"><h3>Consoles</h3><div class="tiles2">${consoles.map((c) => `<a class="tile2" href="#/console/${enc(c.slug)}" style="flex-direction:column;align-items:flex-start;justify-content:flex-end"><span class="tname">${esc(c.name)}</span><small class="dim" style="font-size:14px;font-weight:600">${c.games.length} games${slowNote(c.slug) ? " · may be slow" : ""}</small></a>`).join("") || '<div class="empty">No consoles that play in a browser yet.</div>'}</div></section>`,
      // Idea Box 25: the best-loved games two or more can play at once
      B.row("Games for two", all.filter((g) => g.players >= 2).sort((a, b) => (b.rating || 0) - (a.rating || 0)).slice(0, 20).map((g) => gameCard(g))),
      B.row("Arcade machines", arcade.slice(0, 30).map((g) => gameCard(g))),
      all.length > 1 ? `<div class="wrap"><button class="btn" id="gSpin" style="white-space:normal;max-width:100%">${I("pad")} ${B.isCalm() ? "Surprise me" : "Game roulette"} <span class="dim" style="font-weight:500">· ${B.isCalm() ? "a random game to play" : "spin for a random game"}</span></button></div>` : "",
      powerLine(data.consoles),
      '<div id="gCheck"></div>',
    ].join("");
    if (B.gameCheckCard) B.gameCheckCard($("#gCheck"));
    if ($("#gSpin")) $("#gSpin").onclick = () => B.gameRoulette(all);
    // Checking again measures this computer afresh (after closing other programs, or on a new computer)
    if ($("#gPower")) $("#gPower").onclick = async (e) => { e.currentTarget.disabled = true; e.currentTarget.textContent = "Checking"; await B.power(true); B.render(); };
  }
  const point = (e) => { const c = e.target.closest("[data-id^='g']"); if (!c || !$("#gInfo") || B.openHolds(e, c)) return; const g = B.items[c.dataset.id]; if (g) $("#gInfo").innerHTML = describeGame(g); };
  B.page().addEventListener("mouseover", point);
  B.page().addEventListener("focusin", point);
  B.onLeave(() => { B.page().removeEventListener("mouseover", point); B.page().removeEventListener("focusin", point); });
});

// ---------- one console: A to Z grid with a search box ----------
B.route(/^\/console\/([^?]+)/, async (m, nav) => {
  const slug = decodeURIComponent(m[1]);
  const [data] = await Promise.all([B.gamesList(), B.power()]);
  if (!B.alive(nav)) return;
  const c = data.consoles.find((x) => x.slug === slug);
  if (!c) return B.go("#/games");
  const games = c.games.map((g) => Object.assign({ console: c.name, slug }, g));
  B.page().innerHTML = B.top("Games", DOORS.games.color) + `<div class="wrap" style="padding-bottom:0"><div class="h1">${esc(c.name)}</div>${slowNote(slug) ? `<p class="dim" style="margin:6px 0 0">${esc(slowNote(slug))}. Closing other programs can help.</p>` : ""}</div>
    <div class="gridbar" style="--accent:${DOORS.games.color}"><input class="search-in" id="cq" placeholder="Search ${esc(c.name)}">${games.some((g) => g.players >= 2) ? `<button class="chip onoff" id="cTwo" aria-pressed="false">2 players</button>` : ""}</div><div class="grid-wrap"><div class="grid-body" id="cg"></div></div>`;
  B.wireTop();
  // Letters only help when there are pages of games; with a few dozen they left one or two covers on each line
  const letters = games.length > 80;
  const draw = (t) => {
    let html = "", last = null;
    games.filter((g) => (!t || g.name.toLowerCase().includes(t)) && (!twoOnly || g.players >= 2)).forEach((g) => {
      const h = !letters ? "all" : /[a-z]/i.test(g.name[0]) ? g.name[0].toUpperCase() : "#";
      if (h !== last) { html += (last ? "</div>" : "") + (letters ? `<div class="grid-head">${h}</div>` : "") + `<div class="grid">`; last = h; }
      html += gameCard(g, g.year || "");
    });
    $("#cg").innerHTML = html ? html + "</div>" : `<div class="empty">No games match that.</div>`;
  };
  let twoOnly = false;
  if ($("#cTwo")) $("#cTwo").onclick = (e) => { twoOnly = !twoOnly; e.currentTarget.classList.toggle("on", twoOnly); e.currentTarget.setAttribute("aria-pressed", twoOnly); draw($("#cq").value.toLowerCase()); };
  $("#cq").oninput = (e) => { $("#cBest") && ($("#cBest").hidden = !!e.target.value); draw(e.target.value.toLowerCase()); };
  draw("");
  // "Best on <console>": the 10 best-loved games, from RomM's ratings (only when at least 5 are rated)
  const rated = games.filter((g) => (g.rating || 0) > 0);
  if (rated.length >= 5) {
    const best = rated.sort((a, b) => b.rating - a.rating || a.name.localeCompare(b.name)).slice(0, 10);
    $(".gridbar").insertAdjacentHTML("beforebegin", `<div id="cBest">${B.row(`Best on ${c.name}`, best.map((g) => gameCard(g, g.year || "")))}</div>`);
  }
});

// ---------- Game roulette: a slot-machine roll through your games that slows down and lands on one ----------
B.gameRoulette = (all) => {
  const p = B.side(`<h3>Game roulette</h3><p class="dim">Rolling through your games…</p><div class="roulette" id="rl"></div><div class="acts" id="rlActs" style="margin-top:18px;visibility:hidden">
    <a class="btn white" id="rlPlay">${I("play")} Play</a><a class="btn" id="rlLook">${I("info")} Look at it</a><button class="btn" id="rlAgain">Spin again</button></div>`);
  const spin = () => {
    $("#rlActs", p).style.visibility = "hidden";
    let n = 0, wait = 50;
    const steps = 22 + Math.floor(Math.random() * 8);
    const tick = () => {
      if (!document.body.contains(p)) return;
      const g = all[Math.floor(Math.random() * all.length)];
      $("#rl", p).innerHTML = `<div class="rl-card ${n >= steps ? "landed" : ""}"><span class="pic" style="${cover(g) ? `background-image:url('${cover(g)}')` : ""}"></span><b>${esc(g.name)}</b><small class="dim">${esc([g.console, g.year].filter(Boolean).join(" · "))}</small></div>`;
      if (n++ < steps) { wait *= 1.12; setTimeout(tick, wait); return; }
      $("#rlPlay", p).href = `#/playgame/${g.id}`;
      $("#rlLook", p).href = `#/game/${g.id}`;
      $("#rlActs", p).style.visibility = "visible";
      $("#rlPlay", p).focus();
    };
    tick();
  };
  p.addEventListener("click", (e) => { if (e.target.closest("#rlAgain")) spin(); if (e.target.closest("#rlPlay,#rlLook")) B.closeAll(); });
  spin();
};

// New UI 4 (Ben 2026-12-21): a console game opens in place (open.js): Play or Keep playing, My List, its own page.
// Glowfin's own games start right away, as before.
const gameKind = (card) => {
  const m = (card.getAttribute("href") || "").match(/^#\/game\/(\d+)$/), g = m && B.items["g" + m[1]];
  if (!g) return null;
  const ok = !!EJS_CORES[g.slug];
  return {
    words: `<div class="dt-name"><div class="t">${esc(g.name)}</div></div><div class="meta">${[g.console, g.year || ""].filter(Boolean).map((x) => `<span>${esc(String(x))}</span>`).join("")}</div>`,
    load: () => B.call("GET", `api/save/${g.id}`).catch(() => ({})),
    buttons: (saves) => {
      const kept = saves && (saves.srm || saves.state), on = favs().includes(g.id);
      return [
        { icon: "play", word: kept ? "Keep playing" : "Play", off: ok ? "" : "This console doesn't play in a browser. Play it on the TV or phone.", run: () => B.go(`#/playgame/${g.id}`) },
        { icon: on ? "check" : "plus", word: B.listWord(on), run: () => {
          const l = favs().filter((x) => x !== g.id);
          store(favKey(), JSON.stringify(on ? l : [g.id].concat(l)));
          saveFav(g.id, !on);
        } },
      ];
    },
  };
};

// ---------- a game's own page ----------
B.route(/^\/game\/(\d+)/, async (m, nav) => {
  const id = +m[1];
  const [data, info, saves] = await Promise.all([B.gamesList(), B.call("GET", `api/info/${id}`).catch(() => ({})), B.call("GET", `api/save/${id}`).catch(() => ({})), B.power(), syncFavs()]);
  if (!B.alive(nav)) return;
  let g = null, c = null;
  data.consoles.forEach((x) => { const f = x.games.find((y) => y.id === id); if (f) { g = f; c = x; } });
  if (!g) return B.go("#/games");
  const isFav = favs().includes(id);
  const ok = !!EJS_CORES[c.slug];
  const fit = B.gameFit(c.slug); // "no" still lets you try: the button says it will struggle
  const kindWord = powerNow ? powerNow.kind : "computer";
  // Glowfin G1 game page: movie-page rows. Keep playing first, then Saves, the heart and More; what it works with
  // under the buttons; Your saves (+ New game) and More like this underneath.
  const kept = saves.srm || saves.state;
  const genres = info.genres || g.genres || [];
  const like = c.games.filter((x) => x.id !== id && (x.genres || []).some((gg) => genres.includes(gg))).slice(0, 20).map((x) => Object.assign({ console: c.name, slug: c.slug }, x));
  const saveCards = kept ? `<h3 class="tp-h">Your saves</h3><div class="gsaves"><a class="gsave" href="#/playgame/${id}"><b>${saves.srm ? "In-game save" : "Where you stopped"}</b><small>On Tower · plays on any TV, phone or here</small></a></div>` : "";
  const tp = B.titlePage({
    title: g.name,
    color: DOORS.games.color,
    rows: true,
    kicker: c.name,
    cover: { url: cover(g), ratio: 3 / 4 },
    info: [info.year || g.year || "", genres.slice(0, 2).join(", "), info.players ? `${info.players} player${info.players > 1 ? "s" : ""}` : "1 player"],
    story: info.summary || "",
    aboutStory: info.summary || "",
    status: (B.touchScreen() ? "Works with: Touch · Controller" : "Works with: Keyboard · Controller") + (ok && fit === "slow" ? ` · May be slow on this ${kindWord}` : ok && fit === "no" ? ` · Too much for this ${kindWord}, it will stutter` : ""),
    buttons: [
      { label: kept ? "Keep playing" : "Play", icon: "play", href: ok ? `#/playgame/${id}` : "", off: ok ? "" : "This console doesn't play in a browser. Play it on the TV or phone.", note: B.touchScreen() ? "The buttons show on the screen. A controller works too." : "Arrow keys move. Z and X are the main buttons, Enter is Start. A controller works too." },
      kept ? { label: "Saves", icon: "list", onClick: () => tp.open("tpSaves") } : null,
      { id: "gFav", label: isFav ? "Favourite" : "Add to favourites", icon: isFav ? "check" : "heart", onClick: (e, el) => {
        const l = favs(), i = l.indexOf(id);
        i >= 0 ? l.splice(i, 1) : l.unshift(id);
        store(favKey(), JSON.stringify(l));
        saveFav(id, i < 0);
        el.innerHTML = `${I(i >= 0 ? "heart" : "check")} <span>${i >= 0 ? "Add to favourites" : "Favourite"}</span>`;
      } },
      { label: "More", icon: "more", onClick: () => B.tpMore(g.name, [
        { label: "See all " + c.name + " games", icon: "pad", href: `#/console/${enc(c.slug)}` },
        { label: "Back to Games", icon: "left", href: "#/games" },
      ]) },
    ].filter(Boolean),
    strip: B.tpStrip([
      (info.companies || []).length ? ["Made by", info.companies.slice(0, 2).join(", "), true] : null,
      g.size ? ["MB", (g.size / 1048576).toFixed(1)] : null,
    ]),
    tabs: [
      { name: "Your saves", id: "tpSaves", html: saveCards, skip: !saveCards },
      { name: "More like this", id: "tpLike", html: like.length ? `<h3 class="tp-h">More like this</h3><div class="grid">${like.map((x) => gameCard(x)).join("")}</div>` : "", skip: !like.length },
    ],
  });
});

// ---------- playing ----------
B.route(/^\/playgame\/(\d+)/, async (m, nav) => {
  // Starting a movie, show, channel or game stops the music
  if (B.music) B.music.stop();
  if (B.kept) B.dropKept(); // a video still playing in the pop-out window stops
  const id = +m[1];
  const [data, files, saves, bios] = await Promise.all([B.gamesList(), B.call("GET", `api/rom/${id}`), B.call("GET", `api/save/${id}`).catch(() => ({})), B.call("GET", "api/bios").catch(() => ({ files: [] }))]);
  if (!B.alive(nav)) return;
  let g = null, c = null;
  data.consoles.forEach((x) => { const f = x.games.find((y) => y.id === id); if (f) { g = f; c = x; } });
  const core = c && EJS_CORES[c.slug];
  if (!g || !core) return B.go(`#/game/${id}`);
  // A game made of several files (a .cue with its .bin files, or several discs) comes from Tower as one .zip
  const many = files.files.length > 1 && !/\.(chd|pbp|iso|zip|7z)$/i.test(files.start);
  const key = enc(B.me.token);
  const biosFile = core === "psx" ? (bios.files || []).find((b) => /^scph(5501|1001|5500|5502)\.bin$/i.test(b.name)) : core === "gba" ? (bios.files || []).find((b) => /^gba_bios\.bin$/i.test(b.name)) : null;
  B.page().innerHTML = `<div class="emu"><div id="game"></div><button class="btn quit" id="quit">${I("x")} Quit and save</button></div>`;
  Object.assign(window, {
    EJS_player: "#game", EJS_core: core, EJS_gameName: g.name, EJS_color: "#FF6F91", EJS_startOnLoaded: true, EJS_pathtodata: EJS_DATA,
    EJS_gameUrl: many ? `api/rom/${id}/zip?api_key=${key}` : `api/rom/${id}/file?name=${enc(files.start)}&api_key=${key}`,
    EJS_biosUrl: biosFile ? `api/bios/file?path=${enc(biosFile.path)}&api_key=${key}` : "",
    EJS_defaultOptions: { "save-state-location": "browser" },
  });
  // "Didn't start" list (Idea Box 24): if the game hasn't started after 45 seconds, Tower hears about it
  let started = false;
  const tellTower = (what) => { if (!started) B.call("POST", "api/games/problems", { id, name: g.name, console: c.name, what, device: "Browser" }).catch(() => {}); };
  const noStart = setTimeout(() => { if (B.alive(nav)) tellTower("Didn't start in the browser"); }, 45000);
  B.onLeave(() => clearTimeout(noStart));
  // Put the shared in-game save in place once the game has started
  window.EJS_onGameStart = async () => {
    started = true; clearTimeout(noStart);
    if (!saves.srm) return;
    try {
      const buf = new Uint8Array(await (await fetch(`api/save/${id}/srm`, { headers: { "X-Benflix-Token": B.me.token } })).arrayBuffer());
      const gm = window.EJS_emulator.gameManager, path = gm.getSaveFilePath();
      const dir = path.split("/").slice(0, -1).join("/");
      try { gm.FS.mkdirTree ? gm.FS.mkdirTree(dir) : gm.FS.mkdir(dir); } catch (e) {}
      gm.FS.writeFile(path, buf);
      gm.loadSaveFiles();
      B.toast("Your save from Tower is loaded.");
    } catch (e) { console.warn("Couldn't load the save", e); }
  };
  const s = document.createElement("script");
  s.src = EJS_DATA + "loader.js";
  s.onerror = () => {
    // Tower couldn't hand out the player: straight from the EmulatorJS site instead
    window.EJS_pathtodata = EJS_SITE;
    const s2 = document.createElement("script");
    s2.src = EJS_SITE + "loader.js";
    s2.onerror = () => B.toast("Couldn't load the game player. Check the internet is working.");
    document.body.appendChild(s2);
  };
  document.body.appendChild(s);
  let saved = false;
  const saveNow = async () => {
    if (saved) return; saved = true;
    try {
      const gm = window.EJS_emulator && window.EJS_emulator.gameManager;
      if (!gm) return;
      const data2 = gm.getSaveFile();
      if (data2 && data2.length) {
        await fetch(`api/save/${id}/srm?time=${Date.now()}`, { method: "PUT", headers: { "X-Benflix-Token": B.me.token, "Content-Type": "application/octet-stream" }, body: data2 });
        B.toast("Saved to Tower.");
      }
    } catch (e) { console.warn("Couldn't save", e); }
  };
  $("#quit").onclick = async () => { await saveNow(); B.go(`#/game/${id}`); };
  B.onLeave(() => {
    saveNow();
    try { window.EJS_emulator && window.EJS_emulator.callEvent && window.EJS_emulator.callEvent("exit"); } catch (e) {}
    // The emulator can't be cleanly unloaded, so start the page fresh next time
    s.remove();
    setTimeout(() => { if (!/playgame/.test(location.hash)) location.reload(); }, 300);
  });
});
