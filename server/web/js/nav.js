/* Glowfin web: the menu. Light Trails (Ben approved 2026-12-23), the same as the TV and phone app:
   - Computers: a slim menu down the left of every page, icon and name always showing; it never opens or slides
     over the page. Aqua is the place you're on, white the line you point at. Rest on another place and its section
     picture stands where the page is (js/light.js).
   - Phone-sized windows: a bottom bar (Home, Movies, Shows, Anime, Music, More). Tap the door you're in again for its places.
   - Kids: a bigger rail with only Movies, Shows and Games, and no Requests.
   - When Glowfin opens, the rail's icons light up one after another in their door colours (in place of the doors
     growing on Home), with the same door notes.
   Everything sits in one closure: the web scripts share one scope, so nothing here is a top-level name. */

(() => {
  const $ = (s, r) => (r || document).querySelector(s);
  const $$ = (s, r) => Array.from((r || document).querySelectorAll(s));
  const esc = (t) => String(t ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
  // The doors' own few extra icons (Collections, Audiobooks, Guide) come from js/doors.js
  const I = (n) => (B.doorIcon ? B.doorIcon(n) : B.I(n));
  // Calm F1/F3 (Ben 2026-12-02): narrow windows and upright touch tablets get the phone bar
  const narrow = () => B.phoneLayout();
  const isLight = () => !(B.me && B.me.kids);
  // Pages that fill the whole window (the player, a game, a book, signing in) have no menu
  // (play\/ with its slash: without it a music playlist's page counted as the video player and had no side menu)
  const FULL = /^#\/(who|signin|play\/|playgame|read|lobby\/)/;
  // Glowfin menu order (ui-2): Movies, Shows, (Anime), Live TV, Music, Games, Books
  const ORDER = ["movies", "shows", "live", "music", "games", "books"];
  const TEAL = "#3DD6C6";
  // Glowfin (ui-7): Anime has its own page with its own tabs
  const ANIME = "#/anime";
  // Calm menu icons (Ben 2026-12-02, batch 3b G4 round 2, the same drawings as the TV and phone app): a line
  // drawing each, and a filled twin shown on the page you're on. s = lines, dots; f = filled shapes, t = thick
  // lines kept in the filled one, fd = its dots; c, ct, cd = holes cut out of it (see-through); m = moved to sit
  // in the middle of the box; k = drawn smaller (the cog)
  const GI = {
    search: {"s":["M10.5 4a6.5 6.5 0 1 0 0 13a6.5 6.5 0 1 0 0-13z","M15.4 15.4 20 20"],"f":[],"t":[["M10.5 4.6a5.9 5.9 0 1 0 0 11.8a5.9 5.9 0 1 0 0-11.8z",2.8],["M15.6 15.6 20 20",2.8]]},
    home: {"s":["M4 10.4 12 4l8 6.4V19a1.6 1.6 0 0 1-1.6 1.6H5.6A1.6 1.6 0 0 1 4 19z","M9.8 20.6v-5.2a1 1 0 0 1 1-1h2.4a1 1 0 0 1 1 1v5.2"],"f":["M3.2 10.4 12 3.2l8.8 7.2V19a2.2 2.2 0 0 1-2.2 2.2H5.4A2.2 2.2 0 0 1 3.2 19z"],"c":["M10 21.4v-5.6a1 1 0 0 1 1-1h2a1 1 0 0 1 1 1v5.6z"],"m":[0.0,-0.3]},
    movies: {"s":["M4 10h16v8.4a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2z","M3.6 6.6 18.8 3.4l.7 3.3L4.3 9.9z","M8.4 5.6l2 3","M13.4 4.5l2 3"],"f":["M3.4 10.2h17.2v8.2a2.6 2.6 0 0 1-2.6 2.6H6a2.6 2.6 0 0 1-2.6-2.6z","M3 6.5 19.2 3l.9 4.2L3.9 10.7z"],"c":["M7.6 5.6l2.6 3.8-1.6.35L6 5.95z","M13 4.4l2.6 3.8-1.6.35-2.6-3.8z"],"m":[0.2,0.1]},
    shows: {"s":["M5.4 7.6h13.2a2.4 2.4 0 0 1 2.4 2.4v7.6a2.4 2.4 0 0 1-2.4 2.4H5.4A2.4 2.4 0 0 1 3 17.6V10a2.4 2.4 0 0 1 2.4-2.4z","M8.6 3.6 12 7.2l3.4-3.6"],"f":["M5.4 7h13.2a3 3 0 0 1 3 3v7.6a3 3 0 0 1-3 3H5.4a3 3 0 0 1-3-3V10a3 3 0 0 1 3-3z"],"t":[["M8.6 3.4 12 6.8l3.4-3.4",2]],"m":[0.0,0.2]},
    anime: {"s":["M8.51 7.60A3.5 3.5 0 1 1 15.49 7.60A3.5 3.5 0 1 1 17.64 14.23A3.5 3.5 0 1 1 12.00 18.33A3.5 3.5 0 1 1 6.36 14.23A3.5 3.5 0 1 1 8.51 7.60z","M10.6 12.4a1.4 1.4 0 1 0 2.8 0a1.4 1.4 0 1 0-2.8 0z"],"f":["M8.10 7.80a3.9 3.9 0 1 0 7.8 0a3.9 3.9 0 1 0-7.8 0z","M12.47 10.98a3.9 3.9 0 1 0 7.8 0a3.9 3.9 0 1 0-7.8 0z","M10.80 16.12a3.9 3.9 0 1 0 7.8 0a3.9 3.9 0 1 0-7.8 0z","M5.40 16.12a3.9 3.9 0 1 0 7.8 0a3.9 3.9 0 1 0-7.8 0z","M3.73 10.98a3.9 3.9 0 1 0 7.8 0a3.9 3.9 0 1 0-7.8 0z"],"c":["M10.3 12.4a1.7 1.7 0 1 0 3.4 0a1.7 1.7 0 1 0-3.4 0z"],"m":[0.0,0.07]},
    live: {"s":["M12 10a2 2 0 1 0 0 4a2 2 0 1 0 0-4z","M8.2 8.2a5.4 5.4 0 0 0 0 7.6","M15.8 8.2a5.4 5.4 0 0 1 0 7.6","M5.4 5.4a9.3 9.3 0 0 0 0 13.2","M18.6 5.4a9.3 9.3 0 0 1 0 13.2"],"f":["M12 9.2a2.8 2.8 0 1 0 0 5.6a2.8 2.8 0 1 0 0-5.6z"],"t":[["M8.2 8.2a5.4 5.4 0 0 0 0 7.6",2.4],["M15.8 8.2a5.4 5.4 0 0 1 0 7.6",2.4],["M5.4 5.4a9.3 9.3 0 0 0 0 13.2",2.4],["M18.6 5.4a9.3 9.3 0 0 1 0 13.2",2.4]]},
    music: {"s":["M6.8 15a2.6 2.6 0 1 0 0 5.2a2.6 2.6 0 1 0 0-5.2z","M16.6 13a2.6 2.6 0 1 0 0 5.2a2.6 2.6 0 1 0 0-5.2z","M9.4 17.6V6.6l9.8-2.2v11.2","M9.4 9.6l9.8-2.2"],"f":["M6.8 14.4a3.2 3.2 0 1 0 0 6.4a3.2 3.2 0 1 0 0-6.4z","M16.6 12.4a3.2 3.2 0 1 0 0 6.4a3.2 3.2 0 1 0 0-6.4z","M8.6 6l11.4-2.6v4.6L8.6 10.6z"],"t":[["M9.6 17.6V7",2.2],["M19.4 15.6V5",2.2]],"m":[0.3,-0.3]},
    games: {"s":["M7.6 7.4h8.8a4.5 4.5 0 0 1 4.4 3.6l.9 4.7a2.4 2.4 0 0 1-4.1 2.1L15.6 16H8.4l-2 1.8a2.4 2.4 0 0 1-4.1-2.1l.9-4.7a4.5 4.5 0 0 1 4.4-3.6z","M8 10.4v3.4","M6.3 12.1h3.4"],"dots":[[15.6,11.1],[17.6,13.1]],"r":1.15,"f":["M7.6 6.8h8.8a5 5 0 0 1 4.9 4l.95 4.8a2.9 2.9 0 0 1-5 2.5L15.4 16.6H8.6l-1.85 1.5a2.9 2.9 0 0 1-5-2.5l.95-4.8a5 5 0 0 1 4.9-4z"],"ct":[["M8 10.2v3.8",1.9],["M6.1 12.1h3.8",1.9]],"cd":[[15.6,11],[17.7,13.1]],"m":[0.0,-0.97]},
    books: {"s":["M3.4 5.4h5.4a3.2 3.2 0 0 1 3.2 3.2V20a2.2 2.2 0 0 0-2.2-2H3.4z","M20.6 5.4h-5.4a3.2 3.2 0 0 0-3.2 3.2V20a2.2 2.2 0 0 1 2.2-2h6.4z"],"f":["M2.8 4.8h6a3.6 3.6 0 0 1 3.2 2v14a2.6 2.6 0 0 0-2.4-1.6H2.8z","M21.2 4.8h-6a3.6 3.6 0 0 0-3.2 2v14a2.6 2.6 0 0 1 2.4-1.6h6.8z"],"ct":[["M12 7v13.6",1.2]],"m":[0.0,-0.7]},
    requests: {"s":["M12 3.6a8.4 8.4 0 1 0 0 16.8a8.4 8.4 0 1 0 0-16.8z","M12 8.4v7.2","M8.4 12h7.2"],"f":["M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18z"],"ct":[["M12 8v8",2.2],["M8 12h8",2.2]]},
    settings: {"s":["M10.3 2.5h3.4l.5 2.6 1.9.8 2.2-1.5 2.4 2.4-1.5 2.2.8 1.9 2.6.5v3.4l-2.6.5-.8 1.9 1.5 2.2-2.4 2.4-2.2-1.5-1.9.8-.5 2.6h-3.4l-.5-2.6-1.9-.8-2.2 1.5-2.4-2.4 1.5-2.2-.8-1.9-2.6-.5v-3.4l2.6-.5.8-1.9-1.5-2.2 2.4-2.4 2.2 1.5 1.9-.8z","M12 9.9a3.2 3.2 0 1 0 0 6.4a3.2 3.2 0 1 0 0-6.4z"],"f":["M10.3 2.5h3.4l.5 2.6 1.9.8 2.2-1.5 2.4 2.4-1.5 2.2.8 1.9 2.6.5v3.4l-2.6.5-.8 1.9 1.5 2.2-2.4 2.4-2.2-1.5-1.9.8-.5 2.6h-3.4l-.5-2.6-1.9-.8-2.2 1.5-2.4-2.4 1.5-2.2-.8-1.9-2.6-.5v-3.4l2.6-.5.8-1.9-1.5-2.2 2.4-2.4 2.2 1.5 1.9-.8z"],"c":["M12 10.1a3 3 0 1 0 0 6a3 3 0 1 0 0-6z"],"m":[0.0,-1.1],"k":0.82},
    update: {"s":["M12 3.6a8.4 8.4 0 1 0 0 16.8a8.4 8.4 0 1 0 0-16.8z","M12 8v7.6","M8.8 12.4 12 15.6l3.2-3.2"],"f":["M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18z"],"ct":[["M12 7.6v8",2.2],["M8.6 12.4 12 15.8l3.4-3.4",2.2]]},
    more: {"s":[],"dots":[[5,12],[12,12],[19,12]],"r":1.8,"f":[],"fd":[[5,12],[12,12],[19,12]]},
  };
  const P = (d, a) => `<path d="${d}"${a || ""}/>`;
  const O = ([x, y], r, a) => `<circle cx="${x}" cy="${y}" r="${r}"${a || ""}/>`;
  // The holes, as one hidden set of masks for the whole page (white = keep, black = cut out)
  const masks = () => {
    if (document.getElementById("giMasks")) return;
    const m = Object.entries(GI).filter(([, g]) => g.c || g.ct || g.cd).map(([n, g]) => `<mask id="gim-${n}" maskUnits="userSpaceOnUse" x="-2" y="-2" width="28" height="28"><rect x="-2" y="-2" width="28" height="28" fill="#fff"/>${(g.c || []).map((d) => P(d, ' fill="#000"')).join("")}${(g.ct || []).map(([d, w]) => P(d, ` fill="none" stroke="#000" stroke-width="${w}" stroke-linecap="round"`)).join("")}${(g.cd || []).map((p) => O(p, 1.25, ' fill="#000"')).join("")}</mask>`).join("");
    const box = document.createElement("div");
    box.innerHTML = `<svg id="giMasks" width="0" height="0" style="position:absolute" aria-hidden="true"><defs>${m}</defs></svg>`;
    document.body.appendChild(box.firstChild);
  };
  const G = (n) => {
    // Light Trails (Ben 2026-12-23): flat icons, one line weight, one colour. Kids keeps its own.
    const flat = isLight() && B.lightIcon(n);
    if (flat) return flat;
    const g = GI[n];
    if (!g) return I(n);
    masks();
    const [dx, dy] = g.m || [0, 0];
    const t = `translate(${dx} ${dy})${g.k ? ` translate(12 12) scale(${g.k}) translate(-12 -12)` : ""}`;
    const line = g.s.map((d) => P(d)).join("") + (g.dots || []).map((p) => O(p, g.r, ' class="gdot"')).join("");
    const solid = g.f.map((d) => P(d, ' class="gfill"')).join("") + (g.t || []).map(([d, w]) => P(d, ` stroke-width="${w}"`)).join("") + (g.fd || []).map((p) => O(p, 2.1, ' class="gdot"')).join("");
    const cut = g.c || g.ct || g.cd ? ` mask="url(#gim-${n})"` : "";
    return `<svg class="i gi" viewBox="0 0 24 24" aria-hidden="true"><g transform="${t}"><g class="gl">${line}</g><g class="gs"${cut}>${solid}</g></g></svg>`;
  };
  B.glowIcon = G;

  const doors = () => {
    const D = B.DOORS;
    if (B.me && B.me.kids) return ["movies", "shows", "games"].filter((k) => D[k]).map((k) => D[k]);
    return ORDER.filter((k) => D[k]).map((k) => D[k]);
  };
  // Which door the page you're on belongs to (title pages count too, so the right icon stays lit)
  const doorOf = (hash) => {
    if (/^#\/(movies$|grid\/movies|browse\/movies|movie\/|collection\/|famous\/movies)/.test(hash)) return "movies";
    if (/^#\/(shows$|grid\/shows|browse\/shows|show\/|season\/|famous\/shows)/.test(hash)) return "shows";
    // Ben 2026-12-18: a Live TV channel you're watching keeps Live TV lit
    if (/^#\/(live|watch\/)/.test(hash)) return "live";
    if (/^#\/(games$|games\?|console\/|game\/|bgame\/)/.test(hash)) return "games";
    if (/^#\/(music$|msearch|mlibrary|mthemes\/|songs$|liked$|mgrid\/|album\/|artist\/|playlist\/|mix\/|song\/|queue|upnext$)/.test(hash)) return "music";
    if (/^#\/(books(\?|\/|$)|book\/)/.test(hash)) return "books";
    return null;
  };
  // Ben 2026-12-18 ("why does an anime show move the menu from Anime to Shows?"): an anime show or anime movie
  // belongs to Anime, wherever you opened it from. The anime list is usually already kept (Home and the doors ask
  // for it); when it isn't, it's asked for once and the menu repaints when it's back.
  const animeAsked = {};
  const isAnimeTitle = (hash) => {
    const m = /^#\/(show|movie)\/([\w-]+)/.exec(hash);
    if (!m || !B.animeIds) return false;
    const type = m[1] === "movie" ? "Movie" : "Series";
    const kept = B.cache && B.cache["animeIds-" + type];
    if (kept && kept.v && kept.v.has) return kept.v.has(m[2]);
    // Asked at most once a minute, so a Tower that can't answer isn't asked on every repaint
    if (Date.now() - (animeAsked[type] || 0) > 60000) {
      animeAsked[type] = Date.now();
      B.animeIds(type).then(() => { if (rail) paint(); }, () => {});
    }
    return false;
  };
  const spotOfHash = (hash) => {
    if (/^#\/home/.test(hash)) return "home";
    const row = hash.match(/^#\/row\/(home|movies|shows|anime)\//);
    if (row) return row[1];
    if (/^#\/(anime$|browse\/anime)/.test(hash) || /^#\/grid\/(shows|movies)\?(.*&)?anime=only/.test(hash)) return "anime";
    if (isAnimeTitle(hash)) return "anime";
    // Ben 2026-11-18: your page and everything it opens light up your picture
    if (/^#\/(me|settings|server|help|mine|lobby|history|downloads)(\/|\?|$)/.test(hash)) return "me";
    if (/^#\/search/.test(hash)) return "search";
    // Asking for something (a movie, show, book or manga page from Requests) stays on Requests
    if (/^#\/(requests|ask\/|studio\/|bookask|bookgenre\/|mangaask\/)/.test(hash)) return "requests";
    if (/^#\/more$/.test(hash)) return "more";
    return doorOf(hash) || "";
  };
  // Pages that belong to no one door (a person's page) keep lit the spot you came from, so the menu doesn't go dark
  let lastSpot = "";
  const spotOf = (hash) => {
    const s = spotOfHash(hash);
    if (s) lastSpot = s;
    return s || (/^#\/person\//.test(hash) ? lastSpot : "");
  };

  // An empty page shows the picture of the place it belongs to, or the dark one when Tower doesn't answer (Kids
  // keeps its own little picture)
  B.sectionArt = (icon) => {
    const spot = spotOf(location.hash), art = icon === "server" ? "off" : /^#\/server/.test(location.hash) ? "server" : { me: "mine", more: "home" }[spot] || spot || "home";
    return isLight() ? B.lightArt(art, "soloart") : `<span class="tile">${I(icon)}</span>`;
  };

  // ---------- the rail ----------
  let rail, panel, bar, openDoor = null, reqCount = 0, nowSong = null, updateReady = false;
  // music.js tells the menu what's playing ({ name, artist, art, playing }, or null when nothing is)
  B.railNow = (n) => {
    const same = JSON.stringify(n || null) === JSON.stringify(nowSong);
    nowSong = n || null;
    if (!same && rail) paint();
  };
  const railHtml = () => {
    const kids = !!(B.me && B.me.kids);
    const spot = spotOf(location.hash);
    const item = (key, icon, label, href, extra) => `<a class="rl-i ${spot === key ? "on" : ""}" data-k="${key}" href="${href || "#/" + key}" title="${esc(label)}">${G(icon)}<span class="rl-t">${esc(label)}</span>${extra || ""}</a>`;
    // Glowfin menu (ui-2): Search, Home, Movies, Shows, Anime, Live TV, Music, Games, Books, Requests, then your
    // picture at the bottom (Ben 2026-11-18: it opens the Me page, where Settings lives, so no second Settings
    // spot). Kids (K1, ui-17): Home, Movies, Shows and Games, then the picture.
    // Ben 2026-11-18 (approved music-reach-1): while a song plays, its cover sits right under the logo (Now playing)
    const now = nowSong && !kids
      ? `<button type="button" class="rl-i rl-now ${nowSong.playing ? "playing" : ""}" data-k="now" title="Now playing: ${esc(nowSong.name)}"><span class="rl-cov" style="background-image:url('${esc(nowSong.art || "")}')"><i></i><i></i><i></i><i></i></span><span class="rl-t"><b>${esc(nowSong.name)}</b><small>${esc(nowSong.artist || "Now playing")}</small></span></button>`
      : "";
    // (Kids: the page you're on has its icon painted in the logo's purple-to-aqua gradient)
    return `<svg width="0" height="0" style="position:absolute" aria-hidden="true"><defs><linearGradient id="rlOn" gradientUnits="userSpaceOnUse" x1="3" y1="3" x2="21" y2="21"><stop offset="0" stop-color="#A55BE0"/><stop offset=".55" stop-color="#1FA8E6"/><stop offset="1" stop-color="#3FE0E8"/></linearGradient></defs></svg>
      <a class="rl-logo" href="#/home" title="Home">${B.logo()}</a>
      ${now}
      ${kids ? "" : item("search", "search", "Search")}
      ${item("home", "home", "Home")}
      ${doors().map((d) => `<button type="button" class="rl-i rl-door ${spot === d.key ? "on" : ""} ${openDoor === d.key ? "open" : ""}" data-door="${d.key}" title="${esc(d.name)}">${G(d.key)}<span class="rl-t">${esc(d.name)}</span></button>${d.key === "shows" && !kids ? item("anime", "anime", "Anime", ANIME) : ""}`).join("")}
      ${kids ? "" : item("requests", "requests", "Requests", "", `<b class="rl-count" ${reqCount ? "" : "hidden"}>${reqCount}</b>`)}
      <div class="rl-gap"></div>
      ${updateReady && !kids ? `<button type="button" class="rl-i" data-k="update" title="Update">${G("update")}<span class="rl-t">Update</span></button>` : ""}
      <button type="button" class="rl-i rl-me ${spot === "me" ? "on" : ""}" data-k="me" title="${esc(B.me ? B.me.name : "")}">${B.me ? B.picHtml(B.me, "", 100) : ""}<span class="rl-t">${esc(B.me ? B.me.name : "")}</span></button>`;
  };
  const paint = () => {
    const hash = location.hash || "";
    const show = !!B.me && !FULL.test(hash);
    document.body.classList.toggle("nav-on", show);
    document.body.classList.toggle("nav-kids", show && !!B.me.kids);
    document.documentElement.classList.toggle("nav-phone", show && narrow());
    if (!show) { closePanel(); B.sectionDoor(null); if (rail) rail.hidden = true; if (bar) bar.hidden = true; return; }
    if (!rail) {
      rail = document.createElement("nav");
      rail.id = "brail"; rail.className = "brail"; rail.setAttribute("aria-label", "Glowfin menu");
      document.body.appendChild(rail);
      rail.addEventListener("click", onRail);
      // Speed check (Ben 2026-11-24): the page slides right while the menu is open. A plain class on <body>, set
      // here, instead of a CSS :has(:hover) rule that made the browser re-check the whole page on every mouse move.
      const pushed = () => {
        const open = !isLight() && !rail.hidden && !rail.classList.contains("always") && !rail.classList.contains("tucked")
          && (rail.matches(":hover") || rail.contains(document.activeElement));
        document.body.classList.toggle("rail-push", open);
      };
      ["mouseenter", "mouseleave", "focusin", "focusout"].forEach((t) => rail.addEventListener(t, () => setTimeout(pushed, 0)));
      new MutationObserver(pushed).observe(rail, { attributes: true, attributeFilter: ["class", "hidden"] });
      // Rest on another place (mouse or keys) and its picture shows; leave the menu and it's gone
      const rest = (e) => {
        const x = isLight() && !rail.hidden && e.target.closest(".rl-i");
        const key = x && !x.classList.contains("on") ? x.dataset.door || x.dataset.k : "";
        // The menu stays small under the mouse after a pick, until you point at another place
        if (rail.classList.contains("tucked")) {
          if (!key || key === "now" || key === picked) return;
          rail.classList.remove("tucked");
        }
        B.sectionDoor(key, key ? $(".rl-t", x).textContent : "");
      };
      rail.addEventListener("focusin", rest);
      if (matchMedia("(hover: hover)").matches) rail.addEventListener("mouseover", rest);
      rail.addEventListener("mouseleave", () => B.sectionDoor(null));
      rail.addEventListener("focusout", (e) => { if (!rail.contains(e.relatedTarget)) B.sectionDoor(null); });
      rail.addEventListener("keydown", (e) => {
        // Arrow keys move up and down the rail; Right opens a door's panel
        const items = $$(".rl-i, .rl-logo", rail);
        const at = items.indexOf(document.activeElement);
        if (at < 0) return;
        if (e.key === "ArrowDown" || e.key === "ArrowUp") { e.preventDefault(); const n = items[at + (e.key === "ArrowDown" ? 1 : -1)]; if (n) n.focus(); }
        // Ben 2026-11-18: no slide-out menus for pages any more, so Right goes into the page you're on
        if (e.key === "ArrowRight" && document.activeElement.dataset.door) { e.preventDefault(); landOnPage(true); }
      });
    }
    rail.hidden = false;
    rail.classList.toggle("kids", !!B.me.kids);
    rail.classList.toggle("always", alwaysOpen());
    document.body.classList.toggle("nav-names", alwaysOpen());
    const html = railHtml();
    if (rail.dataset.html !== html) {
      const had = document.activeElement && rail.contains(document.activeElement) ? (document.activeElement.dataset.door || document.activeElement.dataset.k) : null;
      rail.innerHTML = html; rail.dataset.html = html;
      if (had) { const again = $(`[data-door="${had}"], [data-k="${had}"]`, rail); if (again) again.focus({ preventScroll: true }); }
      if (lighting) $$(".rl-i", rail).forEach((x) => x.classList.add("dark"));
    }
    paintBar();
  };
  // Wide touch screens (a tablet on its side, F3) keep the rail open with names: there's nothing to point with
  // Everywhere else the menu is icons only and its names come up over the page's edge when you go into it (Ben
  // 2026-12-24); Settings > Look > Side menu names keeps them showing
  const alwaysOpen = () => !narrow() && (B.touchScreen() || (isLight() && !!B.webSettings().menuNames));

  // Ben 2026-11-18: picking a page from the menu tucks the menu away for good and lands on the first card of
  // the page's first row (it used to stay open, or open itself again, while the new page loaded)
  let landing = 0;
  const landOnPage = (byKeys) => {
    if (document.activeElement && document.activeElement.blur) document.activeElement.blur();
    if (!byKeys) return;
    const n = ++landing;
    const until = Date.now() + 4000;
    const tryIt = () => {
      if (n !== landing) return;
      // Ben 2026-11-19: you went back into the menu while the page loaded, so it stays with you
      if (rail && rail.contains(document.activeElement)) return;
      const page = $("#page");
      const first = page && ($(".rowx .strip > a, .rowx .strip > button, .rowx .strip .poster", page) || $(".poster, .card", page));
      if (first && first.offsetParent !== null) { first.focus({ preventScroll: true }); return; }
      if (Date.now() < until) setTimeout(tryIt, 120);
    };
    setTimeout(tryIt, 60);
  };
  // Picking a spot with the mouse: the pointer is still over the menu, so keep it tucked until the pointer leaves
  let picked = "";
  const tuck = (key) => {
    picked = key || "";
    if (document.activeElement && document.activeElement.blur) document.activeElement.blur();
    if (!rail || rail.classList.contains("always")) return;
    rail.classList.add("tucked");
    rail.addEventListener("mouseleave", () => rail && rail.classList.remove("tucked"), { once: true });
  };
  const onRail = (e) => {
    const d = e.target.closest("[data-door]");
    // Glowfin (ui-7) + Ben 2026-11-18: every page has its places as tabs along its top, so it opens straight away
    // (Live TV, Music, Games and Books no longer slide out a second menu)
    if (d) { e.preventDefault(); closePanel(); if (e.detail > 0) tuck(d.dataset.door); B.go("#/" + d.dataset.door); landOnPage(e.detail === 0); return; }
    const k = e.target.closest("[data-k]");
    if (!k) return;
    if (k.dataset.k === "now") {
      e.preventDefault();
      closePanel();
      tuck();
      if (B.music && B.music.openNow) B.music.openNow();
      return;
    }
    if (k.dataset.k === "update") { e.preventDefault(); location.reload(); return; }
    if (k.dataset.k === "me") {
      // Ben 2026-11-18: your picture tucks the menu away and lands on the Me page's first tile (My watching),
      // with the mouse too. The menu stays tucked until the pointer leaves it.
      e.preventDefault();
      closePanel();
      tuck("me");
      B.openMenu(true);
      return;
    }
    closePanel();
    if (e.detail > 0) tuck(k.dataset.k);
    landOnPage(e.detail === 0 && k.dataset.k !== "search");
  };

  // ---------- the slide-out panel (only your picture's menu now: pages have tabs along their top) ----------
  const closePanel = () => {
    if (!panel) return;
    const was = openDoor;
    panel.remove(); panel = null; openDoor = null;
    document.body.classList.remove("nav-panel");
    if (rail) $$(".rl-door, .rl-me", rail).forEach((x) => x.classList.remove("open"));
    return was;
  };
  // The rail button a panel belongs to (a door, or your picture)
  const railBtn = (key) => rail && (key === "me" ? $('[data-k="me"]', rail) : $(`[data-door="${key}"]`, rail));
  // ---------- phones: the bottom bar ----------
  // Glowfin (Ben, 2026-11-18): Home, Movies, Shows, Anime and More (Kids: Games in Anime's place)
  const tabs = () => {
    const kids = !!(B.me && B.me.kids);
    // Ben 2026-12-07: Music gets its own spot right before More (Home, Movies, Shows, Anime, Music, More); Kids unchanged
    const ds = doors().filter((d) => (kids ? ["movies", "shows", "games"] : ["movies", "shows"]).includes(d.key)).slice(0, kids ? 3 : 2);
    const music = kids ? [] : doors().filter((d) => d.key === "music");
    return [{ key: "home", label: "Home", icon: "home" }]
      .concat(ds.map((d) => ({ key: d.key, label: d.name, icon: d.key, door: true })))
      .concat(kids ? [] : [{ key: "anime", label: "Anime", icon: "anime" }])
      .concat(music.map((d) => ({ key: d.key, label: d.name, icon: d.key, door: true })))
      .concat([{ key: "more", label: "More", icon: "more" }]);
  };
  const paintBar = () => {
    if (!narrow()) { if (bar) bar.hidden = true; return; }
    if (!bar) {
      bar = document.createElement("nav");
      bar.id = "bbar"; bar.className = "bbar"; bar.setAttribute("aria-label", "Glowfin menu");
      document.body.appendChild(bar);
      bar.addEventListener("click", onTab);
    }
    bar.hidden = false;
    const spot = spotOf(location.hash);
    const list = tabs();
    const on = list.some((t) => t.key === spot) ? spot : "more";
    const html = list.map((t) => `<button type="button" class="bt ${t.key === on ? "on" : ""}" data-tab="${t.key}"><i>${G(t.icon)}</i><span>${esc(t.label)}</span></button>`).join("");
    if (bar.dataset.html !== html) { bar.innerHTML = html; bar.dataset.html = html; }
  };
  const onTab = (e) => {
    const b = e.target.closest("[data-tab]");
    if (!b) return;
    const k = b.dataset.tab;
    // Easier to use 27 (Ben 2026-12-26): far down the page you're in, the first tap goes to its top. The next goes to For you
    const here = /^#\/(movie|show|person|play)\//.test(location.hash) ? "" : spotOf(location.hash);
    if (here === k && window.scrollY > 40) {
      if (window.scrollY > innerHeight * 4) window.scrollTo({ top: innerHeight * 2, behavior: "instant" });
      return window.scrollTo({ top: 0, behavior: "smooth" });
    }
    if (k === "home") return B.go("#/home");
    if (k === "more") return B.go("#/more");
    if (k === "anime") return B.go(ANIME);
    B.go("#/" + k);
  };
  // Calm X1 (Ben 2026-12-03): on phones More is a whole page (not a side sheet): the title, a Search box,
  // the other places one per line, Requests with its number, My List, then you at the bottom.
  // Light Trails (Ben 2026-12-23): each place is a tile with its section picture, the name under it (never on it)
  const moreTile = (href, key, label, note) => `<a class="mo-tile" href="${esc(href)}">${B.lightArt(key)}<b>${esc(label)}</b>${note ? `<small>${esc(note)}</small>` : ""}</a>`;
  const moreLine = (href, icon, label, note) => `<a class="mo-row" href="${esc(href)}">${G(icon)}<span>${esc(label)}</span>${note ? `<small>${esc(note)}</small>` : ""}${I("right")}</a>`;
  B.route(/^\/more$/, () => {
    if (!narrow()) return B.go("#/home", { replace: true });
    const kids = !!(B.me && B.me.kids);
    const shown = tabs().map((t) => t.key);
    const rest = doors().filter((d) => !shown.includes(d.key));
    B.page().innerHTML = `<div class="morepage">
      <h1>More</h1>
      ${updateReady && !kids ? `<button type="button" class="mo-me mo-update" data-update>${G("update")}<span><b>Update</b><small>A newer Glowfin is ready</small></span>${I("right")}</button>` : ""}
      ${kids ? "" : `<a class="mo-search" href="#/search">${I("search")}<span>Search</span></a>`}
      ${kids ? "" : `<div class="mo-tiles">${rest.map((d) => moreTile("#/" + d.key, d.key, d.name)).join("")}${moreTile("#/requests", "requests", "Requests", reqCount ? `${reqCount} ready` : "")}</div>`}
      <div class="mo-list">
        ${kids ? rest.map((d) => moreLine("#/" + d.key, d.key, d.name)).join("") : ""}
        ${kids ? "" : moreLine("#/grid/movies?mine=1&title=My%20List", "plus", "My List")}
      </div>
      <button type="button" class="mo-me" data-me>${B.me ? B.picHtml(B.me, "", 100) : ""}<span><b>${esc(B.me ? B.me.name : "")}</b><small>${kids ? "Switch profile" : `My watching, Settings, Help${B.me && B.me.admin ? ", Server" : ""}`}</small></span>${I("right")}</button>
    </div>`;
    const me = B.page().querySelector("[data-me]");
    if (me) me.onclick = () => B.openMenu();
    const up = B.page().querySelector("[data-update]");
    if (up) up.onclick = () => location.reload();
  });
  // ---------- Requests: the teal number (requests that are ready for you) ----------
  B.setRailCount = (n) => {
    n = Math.max(0, n | 0);
    if (n === reqCount) return;
    reqCount = n;
    paint();
  };

  // ---------- Update (Ben 2026-12-03): no pop-up, ever. When Tower has a newer browser Glowfin than the one this tab
  // opened with, Update shows in the side menu (and on the phone's More page). It loads the page again.
  let firstBuild;
  const checkUpdate = async () => {
    if (!B.me || document.hidden) return;
    try {
      const build = ((await B.call("GET", "api/web/version")) || {}).build;
      if (!build) return; // the helper has just started and is still looking
      if (!firstBuild) { firstBuild = build; return; }
      if (updateReady !== (build !== firstBuild)) { updateReady = !updateReady; paint(); }
    } catch (e) { /* Tower is busy or away: the next look finds it */ }
  };
  B.checkUpdate = checkUpdate;
  setTimeout(checkUpdate, 5000);
  setInterval(checkUpdate, 20 * 60 * 1000);

  // ---------- start-up: the icons light up one after another (replaces the doors growing on Home) ----------
  let lighting = false;
  // Glowfin: menus stay still (no start-up light-up), so nothing runs while the page loads
  B.railLightUp = () => {};

  // ---------- keys: Esc closes the panel; M opens the menu (like ☰ on a remote) ----------
  document.addEventListener("keydown", (e) => {
    if (e.key === "Escape" && panel) {
      e.preventDefault(); e.stopPropagation();
      const door = closePanel();
      const back = railBtn(door);
      if (back) back.focus();
    }
  }, true);
  document.addEventListener("click", (e) => {
    if (!panel) return;
    if (panel.contains(e.target) || (rail && rail.contains(e.target))) return;
    closePanel();
  });
  // The rail tucks back in when the pointer or keyboard leaves it (the panel closes with it)
  document.addEventListener("focusin", (e) => {
    if (!panel) return;
    if (panel.contains(e.target) || (rail && rail.contains(e.target))) return;
    closePanel();
  });

  window.addEventListener("hashchange", () => { closePanel(); B.sectionDoor(null); setTimeout(paint, 0); });
  addEventListener("resize", () => paint());
  const start = () => {
    paint();
    // Pages redraw by replacing #page; signing in and switching profile change who's watching
    const page = $("#page");
    if (page) new MutationObserver(() => paint()).observe(page, { childList: true });
  };
  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", start); else start();
})();
