/* Glowfin new look (Ben picked 2026-11-22): Search opens nearly empty (the box, your recent searches and a
   Browse genres and moods pill; nothing else loads). Type anywhere on the page, or press /, and the words go into
   the box. Kind pills sit beside the box (Everything, Movies 6, ...), the top describes the result you point at
   (art, name, facts, 2-line story, score pill, like Home) and the cards are just cover art. With nothing on
   Glowfin, the Ask for it rows come first with a yellow "Not on Glowfin yet" tag.
   Older notes: Benflix web: Search. Typing starts in the box straight away. Before typing: your last 6 searches (each with a ✕,
   plus Clear all), Popular and Browse. While typing: whole-name suggestions as chips under the box, then rows like
   Home (Ben 2026-11-18): Movies, Shows, Anime, Music, Live TV, Games, Books, Ask for it (movies and shows, then music)
   and People, each a row of poster cards with See all at the end. Rows with nothing are named in one small line.
   Kids get Movies, Shows, Anime, Live TV and Games only. */
"use strict";

const recentKey = () => "benflix.search." + B.me.id;
// Calm Search (Ben 2026-12-02, batch 6): the same calm rules as the TV. Colours only on the calm look; the order and
// the loading shapes on every theme (Kids keeps its own look).
const CALM_GENRES = ["Action", "Comedy", "Animation", "Horror", "Science Fiction", "Drama", "Family", "Documentary", "Thriller", "Romance", "Fantasy", "Crime"];
const KIDS_HIDE = ["Horror", "Thriller", "Crime"];
// Design check (Ben 2026-11-24): Back from a result lands on the same results and the same card straight away,
// instead of "Looking…" while everything is asked for again. The last results are kept for 10 minutes.
let lastShown = null;
B.route(/^\/search/, async (m, nav) => {
  const kids = B.me.kids;
  // Find it or ask for it (Ben 2026-12-12): Requests search is this same page (#/search?rq=1). Things to ask for
  // come first there (movies, shows, anime, music, books and manga in one search), what's on Glowfin after.
  const rq = B.q("rq") === "1" && !kids;
  const addr = (v) => "#/search?q=" + enc(v) + (rq ? "&rq=1" : "");
  B.page().innerHTML = B.top(rq ? "Requests search" : "Search", null) + `<div class="srch sx-quiet"><div class="searchtop sx-top">${rq ? `<a class="pill ghost" href="#/requests">‹ Requests</a>` : ""}<label class="sx-box">${I("search")}<input class="field" id="sq" placeholder="${rq ? "Search to ask for anything" : "Movies, shows, music, books"}" autocomplete="off" value="${esc(B.q("q") || "")}"></label>
    <nav class="ptabs sx-kinds" id="skinds" aria-label="Kinds"></nav><span class="sx-tip dim">Just start typing anywhere, or press <kbd>/</kbd></span></div>
    <div class="schips" id="schips"></div><div class="bestline" id="best"></div>${B.doorTop()}<div class="rows" id="sres"></div></div>`;
  B.wireTop();
  const box = $("#sq");
  box.focus();
  try { box.setSelectionRange(box.value.length, box.value.length); } catch (e) { /* some browsers */ }
  const dtop = $("#doorTop");
  dtop.hidden = !box.value.trim();
  // The top describes the result you point at: library titles like Home, things to ask for like Requests
  // Find it or ask for it: one quiet line of facts about the result you point at, in place of the big picture top
  const infoKinds = { Movie: "Movie", BoxSet: "Collection", Series: "Show", Episode: "Episode", Audio: "Song", MusicAlbum: "Album", MusicArtist: "Artist", Playlist: "Playlist" };
  const infoLine = (it) => {
    let name = "", facts = [];
    if (it._plain) { name = it._plain.name; facts = [it._plain.sub, it._plain.ask ? (it._plain.asked ? "Asked for" : "Not on Glowfin yet") : ""]; }
    else if (it.mediaType) { name = it.title || it.name || ""; facts = [it.mediaType === "tv" ? "Show" : "Movie", (it.releaseDate || it.firstAirDate || "").slice(0, 4), B.rqStatus(it).w]; }
    else { name = it.Name || ""; facts = [infoKinds[it.Type], it.ProductionYear, it.OfficialRating, it.RunTimeTicks && it.Type === "Movie" ? B.len(Math.round(it.RunTimeTicks / 600000000)) : "", it.AlbumArtist || ""]; }
    return `<div class="sx-info"><b>${esc(name)}</b>${facts.filter(Boolean).map((f) => `<span>${esc(f)}</span>`).join("")}</div>`;
  };
  B.wireDescribe(null, { describe: infoLine, art: () => "" });
  // Type anywhere on the page (or press /) and the words go into the box
  const typeAnywhere = (e) => {
    if (e.ctrlKey || e.metaKey || e.altKey) return;
    const t = e.target, inField = t && (t.tagName === "INPUT" || t.tagName === "TEXTAREA" || t.isContentEditable);
    if (inField || $(".side, .modal")) return;
    if (e.key === "/") { e.preventDefault(); box.focus(); box.select(); return; }
    if (e.key.length === 1 && /\S/.test(e.key)) box.focus();
  };
  document.addEventListener("keydown", typeAnywhere);
  B.onLeave(() => document.removeEventListener("keydown", typeAnywhere));
  let kind = null;
  const before = async () => {
    const recent = loadJson(recentKey(), []);
    $("#best").innerHTML = "";
    $("#schips").innerHTML = "";
    $("#skinds").innerHTML = "";
    dtop.hidden = true;
    // Opens nearly empty: recent searches as pills (each with ✕) and the Browse genres and moods pill
    $("#sres").innerHTML = `<div class="wrap row sx-recent">${recent.length ? `<span class="dim sx-lab">Recent</span>` : ""}${recent.map((r) => `<span class="rchip"><button class="pill" data-recent="${esc(r)}">${esc(r)}</button><button class="pill rx" data-unrecent="${esc(r)}" title="Remove" aria-label="Remove ${esc(r)}">✕</button></span>`).join("")}${recent.length ? `<i class="sx-div" aria-hidden="true"></i>` : ""}<button class="pill ghost" data-browse>Browse genres and moods</button></div>
      <div class="wrap dim sx-empty">Results show here as you type</div>`;
    // Easier to use 10 (Ben 2026-12-26): what's popular, so there is something to pick without typing
    if (kids) return;
    const [m, t] = await Promise.all([B.trending("Movie").catch(() => []), B.trending("Series").catch(() => [])]);
    const at = $("#sres .sx-empty"), seen = new Set();
    if (!B.alive(nav) || !at || box.value.trim()) return;
    const top = m.flatMap((x, i) => [x, t[i]]).concat(t.slice(m.length)).filter((x) => x && !seen.has(x.Id) && seen.add(x.Id)).slice(0, 18);
    if (top.length) at.outerHTML = `<section class="rowx sx-pop"><h3>Popular on Glowfin</h3><div class="grid">${top.map((x) => B.posterCard(x)).join("")}</div></section>`;
  };
  // Browse genres and moods: moods, genres, channel types, consoles and Watch in order on their own view
  const browse = () => {
    if (B.calmLayout()) {
      // Calm Q8: Channel types and Consoles as dark pills on one line, then the genres as real pictures (no tint)
      const gs = CALM_GENRES.filter((g) => !(kids && KIDS_HIDE.includes(g)));
      $("#sres").innerHTML = `<section class="rowx"><h3>Browse genres and moods</h3>
        <div class="sx-blinks">${kids ? "" : `<a class="pill" href="#/browse/movies/genres">Movie genres</a><a class="pill" href="#/browse/shows/genres">Show genres</a><a class="pill" href="#/live">Channel types</a><a class="pill" href="#/games">Consoles</a>`}</div>
        <div class="grid sx-genres">${gs.map((g) => `<a class="tile2" data-g="${esc(g)}" href="#/grid/movies?genre=${enc(g)}&title=${enc(g === "Science Fiction" ? "Sci-fi" : g)}"><span class="tname">${esc(g === "Science Fiction" ? "Sci-fi" : g)}</span></a>`).join("")}</div></section>
        <div class="wrap"><button class="pill ghost" data-unbrowse>‹ Back to Search</button></div>`;
      if (B.paintGenreArt) B.paintGenreArt(nav, "IncludeItemTypes=Movie,Series");
      const f = $("#sres .sx-blinks a, #sres .tile2"); if (f) f.focus();
      return;
    }
    $("#sres").innerHTML = `<section class="rowx"><h3>Browse genres and moods</h3><div class="tiles2">
        <a class="tile2" href="#/browse/movies/genres">Movie genres</a><a class="tile2" href="#/browse/shows/genres">Show genres</a>
        <a class="tile2" href="#/live">Channel types</a><a class="tile2" href="#/games">Consoles</a></div></section>
      <div class="wrap"><button class="pill ghost" data-unbrowse>‹ Back to Search</button></div>`;
    const f = $("#sres .tile2"); if (f) f.focus();
  };
  let games = null, seq = 0, lastAsk = [], lastDoors = [], plainSeq = 0;
  // The first look at what there is to ask for after a while took about 3 seconds on Tower (later ones 0.1): a tiny
  // hello while you are still typing wakes it up
  if (!kids && B.seerr) B.seerr("/status").catch(() => {});
  // Calm Q9: rows that come back later join at the end for this search, so the row you're on never jumps
  let arrival = { q: null, order: [] };
  const skeleton = () => `<div class="sx-wait" aria-hidden="true">${[0, 1].map(() => `<div class="sx-wrow"><i class="sx-wname"></i><div class="sx-wstrip">${"<i></i>".repeat(8)}</div></div>`).join("")}</div>`;
  const plain = (x) => (x || "").normalize("NFKD").replace(/[\u0300-\u036f]/g, "").toLowerCase().replace(/[(\[].*?[)\]]/g, " ").replace(/[^a-z0-9]+/g, " ").trim();
  const run = async (text) => {
    const my = ++seq;
    const t = text.trim();
    if (!t) return before();
    dtop.hidden = false;
    if (B.calmLayout()) {
      // Calm Q9: grey shapes of the rows at once, no "Looking…" (only when nothing is showing yet)
      $("#best").innerHTML = "";
      if (!$("#sres .srow")) $("#sres").innerHTML = skeleton();
    } else $("#best").innerHTML = `<span class="dim">Looking…</span>`;
    const u = B.uid(), F = B.FIELDS;
    // Search speed (Ben 2026-11-21): everything is asked for at once. What Tower itself knows (movies, shows, music,
    // channels, books, people) is shown the moment it answers; Ask for it, plain-words results and the games list come
    // from slower places and join the rows when they arrive. Before, nothing showed until the slowest one finished.
    const NC = "&EnableTotalRecordCount=false";
    const words = B.extras ? B.extras.parseWords(t) : null;
    let askFailed = false;
    // Requests search speed (Ben 2026-12-14): each slower place joins the rows the moment it answers. They used to
    // be drawn together, so one slow lookup (manga took 20 s) held back the movies and shows that took 0.1 s.
    const got = [null, null, null, null, null, null], here = got.map(() => false);
    const slowP = [
      // (a failed look says so under the rows, with Try again: it used to look the same as nothing to ask for)
      kids ? [] : Promise.all([B.seerrSearch(t), B.libTmdb().catch(() => null)]).then(([r]) => (r.results || []).filter((x) => (x.mediaType === "movie" || x.mediaType === "tv") && !B.onBenflix(x))).catch(() => { askFailed = true; return []; }),
      kids || t.length < 2 ? null : B.call("GET", `api/music/search?q=${enc(t)}`).catch(() => null),
      // "funny 90s movie under 2 hours": the words become filters (extras.js), searched beside the names
      words ? B.extras.searchWords(words).catch(() => []) : [],
      games !== null ? games : B.call("GET", "api/games").then((g) => g.consoles.flatMap((c) => c.games.filter((x) => (B.webPlayable ? B.webPlayable(c.slug) : x.playable)).map((x) => Object.assign({ console: c.name, slug: c.slug }, x)))).catch(() => []).then((l) => (games = l)),
      // Requests search only: books and manga to ask for, from the same places their own tabs use
      rq && B.booksTab && t.length >= 2 ? B.call("GET", `api/books/search?q=${enc(t)}`).then((r) => (r && r.books) || []).catch(() => []) : [],
      rq && B.booksTab && t.length >= 2 ? B.call("GET", `api/books/manga/search?q=${enc(t)}`).then((r) => (r && r.items) || []).catch(() => []) : [],
    ].map((p, i) => Promise.resolve(p).catch(() => null).then((v) => { got[i] = v; here[i] = true; }));
    // Speed batch 8 (H5): movies, shows and people paint first. Channels (the whole guide), music and books join
    // the rows when they answer, instead of holding every result back until the slowest of them is in.
    const fastP = Promise.all([
      B.get(`/Items?userId=${u}&searchTerm=${enc(t)}&IncludeItemTypes=Movie&Recursive=true&Limit=30&Fields=${F}${NC}`).then((r) => B.keep(r.Items)).catch(() => []),
      B.get(`/Items?userId=${u}&searchTerm=${enc(t)}&IncludeItemTypes=Series&Recursive=true&Limit=30&Fields=${F}${NC}`).then((r) => B.keep(r.Items)).catch(() => []),
      kids ? [] : B.get(`/Persons?userId=${u}&searchTerm=${enc(t)}&Limit=16&EnableImages=true`).then((r) => r.Items || []).catch(() => []),
    ]);
    const sideP = Promise.all([
      // Kids search only finds kids titles: live programmes have no kids rating
      kids ? [] : (B.channelList || B.channels)().then((l) => l.filter((c) => {
        const now = c._progs.find((p) => new Date(p.StartDate) <= Date.now() && new Date(p.EndDate) > Date.now()) || c.CurrentProgram;
        const s = t.toLowerCase();
        return (c.Name || "").toLowerCase().includes(s) || ((now && now.Name) || "").toLowerCase().includes(s);
      })).catch(() => []),
      kids ? [] : B.get(`/Items?userId=${u}&searchTerm=${enc(t)}&IncludeItemTypes=Audio,MusicAlbum,MusicArtist,Playlist&Recursive=true&Limit=40&Fields=ChildCount,ProductionYear${NC}`).then((r) => (r.Items || []).filter((x) => x.Type !== "Playlist" || x.MediaType !== "Video")).catch(() => []),
      kids ? [] : B.cached("books-lib", 15000, () => B.call("GET", "api/books/library")).then((l) => (l.titles || []).filter((b) => !b.notHere)).catch(() => []),
    ]);
    const fast = await fastP;
    if (my !== seq || !B.alive(nav)) return;
    const sideNow = await Promise.race([sideP, new Promise((r) => setTimeout(r, 0, null))]);
    let quick = [...fast, ...(sideNow || [[], [], []])];
    let painted = null, lastMore = null;
    // [more] is what the slower places found, or null while they are still looking
    const paint = () => {
    // [more] is set once the movies and shows to ask for are in; music, books and manga fill their rows as they come
    const allIn = here.every(Boolean);
    const more = here[0] && here[2] ? [got[0] || [], here[1] ? got[1] : null, got[2] || [], null, (here[4] && got[4]) || [], (here[5] && got[5]) || []] : null;
    lastMore = more;
    const [movies, shows, people, chans, mine, shelf] = quick;
    const [ask, cat, described, , askBooks, askManga] = more || [[], null, [], null, [], []];
    // Not on Glowfin yet (Ben 2026-12-14): what you typed IS the name of something to ask for. English first, then
    // the best known, so the American "The Voice" leads its namesakes from other countries.
    const askName = (r) => r.title || r.name || "", noThe = (x) => plain(x).replace(/^(the|a|an) /, "");
    const exact = ask.filter((r) => noThe(askName(r)) === noThe(t))
      .sort((a, b) => (a.originalLanguage === "en" ? 0 : 1) - (b.originalLanguage === "en" ? 0 : 1) || (b.popularity || 0) - (a.popularity || 0));
    const exactSet = new Set(exact);
    // Covers that share a name say which is which (year and country)
    const sameName = {};
    ask.forEach((r) => { const k = plain(askName(r)); sameName[k] = (sameName[k] || 0) + 1; });
    const which = (r) => (sameName[plain(askName(r))] > 1 ? [(r.releaseDate || r.firstAirDate || "").slice(0, 4), (r.originCountry || [])[0]].filter(Boolean).join(" · ") : "");
    // Songs and albums to ask for: not already in your music
    const have = new Set(mine.map((x) => plain(x.Name) + "|" + plain(x.AlbumArtist || (x.Artists || [])[0] || "")));
    const mAsk = cat ? [...(cat.songs || []).slice(0, 12).map((x) => Object.assign({ kind: "song" }, x)), ...(cat.albums || []).slice(0, 6).map((x) => Object.assign({ kind: "album", album_id: x.id, album: x.title }, x))]
      .filter((x) => !x.have && x.asked !== "In your music" && !have.has(plain(x.title) + "|" + plain(x.artist))) : [];
    const gl = (games || []).filter((g) => g.name.toLowerCase().includes(t.toLowerCase()));
    // Closest name first
    const score = (n) => { n = (n || "").toLowerCase(); const s = t.toLowerCase(); return n === s ? 0 : n.startsWith(s) ? 1 : n.includes(" " + s) ? 2 : 3; };
    // Steady Search (Ben 2026-12-09): names just as close go in the order they came out, so a film series reads
    // first to last
    const inOrder = (a, b) => score(a.Name) - score(b.Name) || (a.ProductionYear || 9999) - (b.ProductionYear || 9999);
    [movies, shows].forEach((l) => l.sort(inOrder));
    const best = [...movies, ...shows].sort((a, b) => score(a.Name) - score(b.Name))[0];
    // Nothing has what was typed in its name: the matches are close spellings, so offer the closest one
    const low = t.toLowerCase();
    const typo = t.length >= 3 && !described.length && !exact.length && ![...movies, ...shows].some((x) => (x.Name || "").toLowerCase().includes(low)) ? best : null;
    // Plain-words searches say so; a typo offers the closest name
    if (more) $("#best").innerHTML = described.length ? `<span class="idea">Searching by idea</span> <b>${esc(words.label)}</b> <span class="dim">· ${described.length} found</span>`
      // Calm Q6: grey words with the suggestion as a pill you can press (it searches that name)
      : typo && B.isCalm() ? `<span class="dim">Did you mean</span> <button class="pill sg" data-sugg="${esc(typo.Name)}">${esc(typo.Name)}</button>`
      : typo ? `Did you mean <a href="${B.hrefOf(typo)}"><b>${esc(typo.Name)}</b></a>? <span class="dim">· ${esc([typo.Type === "Series" ? "Show" : "Movie", typo.ProductionYear].filter(Boolean).join(" · "))}</span>` : "";
    // Books and audiobooks on Tower: the name, author or series has the words
    const pt = plain(t);
    const books = shelf.filter((b) => [b.name, b.author, b.series].some((x) => plain(x).includes(pt)))
      .sort((a, b) => (plain(a.name).startsWith(pt) ? 0 : 1) - (plain(b.name).startsWith(pt) ? 0 : 1) || a.name.length - b.name.length).slice(0, 40);
    // Whole-name suggestions as chips under the box: the exact name first (Ben 2026-11-19: "Mulan" only offered
    // "Mulan II"), then names that start with the words
    const seen = new Set();
    const sugg = [...movies, ...shows, ...mine, ...books.map((b) => ({ Name: b.name })), ...gl.map((g) => ({ Name: g.name })), ...chans]
      .map((x) => (x.Name || "").trim()).filter((n) => { const k = plain(n); if (!k.includes(pt) || seen.has(k)) return false; seen.add(k); return true; })
      .map((n, i) => ({ n, i, s: plain(n) === pt ? 0 : plain(n).startsWith(pt) ? 1 : 2 })).sort((a, b) => a.s - b.s || a.i - b.i).slice(0, 6).map((x) => x.n);
    const bold = (n) => { const at = n.toLowerCase().indexOf(t.toLowerCase()); return at < 0 ? esc(n) : `${esc(n.slice(0, at))}<b>${esc(n.slice(at, at + t.length))}</b>${esc(n.slice(at + t.length))}`; };
    $("#schips").innerHTML = sugg.map((n) => `<button class="pill sg" data-sugg="${esc(n)}"><span>${bold(n)}</span></button>`).join("");
    // Ben 2026-11-18: rows like Home. Each thing is a poster card in its row (squares for music and channels, circles
    // for people) and the same thing as one line in the See all list
    const ASK_LABEL = `<span class="rqlabel l-ask">Ask</span>`, ASKED_LABEL = `<span class="rqlabel l-wait">Asked</span>`;
    const line = (href, attrs, img, name, sub, square, asked, round, label) => {
      // Not a library title: the top still names it when you point at it
      if (!/data-id=/.test(attrs || "")) {
        const key = "sx" + (++plainSeq);
        B.items[key] = { _plain: { name, sub, ask: /data-mask=/.test(attrs || ""), asked } };
        attrs = `${attrs || ""} data-id="${key}"`;
      }
      const tag = href ? `a href="${href}"` : "button";
      const end = href ? "a" : "button";
      const isAsk = /data-(m)?ask=/.test(attrs || "");
      const shape = round ? "rd" : square ? "sq" : "";
      return {
        c: `<${tag} class="poster scard ${shape}" ${attrs || ""} title="${esc(name)}"><div class="im">${img ? `<img class="art" src="${img}" alt="" loading="lazy" decoding="async">` : `<div class="noart"><span class="nt">${esc(name)}</span></div>`}${label != null ? label : isAsk ? (asked ? ASKED_LABEL : ASK_LABEL) : ""}</div><div class="cap"><span class="nm">${esc(name)}</span><small>${esc(sub || "")}</small></div></${end}>`,
        l: `<${tag} class="sline big" ${attrs || ""} title="${esc(name)}"><span class="pic ${square ? "sq" : ""}" ${img ? `style="background-image:url('${img}')"` : ""}></span><span class="txt"><b>${esc(name)}</b><small>${esc(sub || "")}</small>${asked ? `<em>Asked</em>` : ""}</span></${end}>`,
      };
    };
    const kindOf = { Movie: "Movie", BoxSet: "Collection", Series: "Show", Episode: "Episode", Audio: "Song", MusicAlbum: "Album", MusicArtist: "Artist", Playlist: "Playlist" };
    const itemLine = (x) => {
      B.items[x.Id] = x;
      const music = ["Audio", "MusicAlbum", "MusicArtist", "Playlist"].includes(x.Type);
      const tag = x.ImageTags && x.ImageTags.Primary;
      const img = tag ? B.img(x.Id, "Primary", { h: 360, tag }) : x.AlbumId && music ? B.img(x.AlbumId, "Primary", { h: 360 }) : "";
      const href = x.Type === "Audio" ? (x.AlbumId ? `#/album/${x.AlbumId}` : "#/songs") : x.Type === "MusicAlbum" ? `#/album/${x.Id}` : x.Type === "MusicArtist" ? `#/artist/${x.Id}` : x.Type === "Playlist" ? `#/playlist/${x.Id}` : B.hrefOf(x);
      const sub = [kindOf[x.Type], music ? x.AlbumArtist || (x.Artists || [])[0] : x.ProductionYear].filter(Boolean).join(" · ");
      return line(href, `data-id="${esc(x.Id)}"`, img, x.Name, sub, music);
    };
    const chLine = (c) => line(`#/watch/${c.Id}`, "", c.ImageTags && c.ImageTags.Primary ? B.img(c.Id, "Primary", { h: 300, tag: c.ImageTags.Primary }) : "", c.Name, [c.ChannelNumber, "Live channel"].filter(Boolean).join(" · "), true);
    const gameLine = (g) => line(`#/game/${g.id}`, "", g.cover ? `${g.cover}?api_key=${enc(B.me.token)}` : "", g.name, g.console);
    // A cover to ask for carries a word, like Requests: Ask (yellow), Asked, Coming or its Out date
    const titleLabel = (r) => { const st = B.rqStatus(r); return B.rqLabel(st.k, st.w) || ASK_LABEL; };
    const titleLine = (r) => { B.askCard(r); return line(null, `data-ask="${esc(r.mediaType)}:${esc(r.id)}" data-id="s${esc(r.mediaType + r.id)}"`, r.posterPath ? `https://image.tmdb.org/t/p/w342${r.posterPath}` : "", r.title || r.name || "", [r.mediaType === "tv" ? "Show" : "Movie", (r.releaseDate || r.firstAirDate || "").slice(0, 4), (r.originCountry || [])[0]].filter(Boolean).join(" · "), false, r.mediaInfo && r.mediaInfo.status > 1, false, titleLabel(r) + (which(r) ? `<span class="sx-which">${esc(which(r))}</span>` : "")); };
    const musicAskLine = (x) => line(null, `data-mask="${x.kind}:${x.id}"`, x.cover, x.title, `${x.kind === "album" ? "Album" : "Song"} · ${x.artist}`, true, !!x.asked);
    const bookPic = (u) => (u ? u.replace(/^\//, "") + (u.includes("?") ? "&" : "?") + "api_key=" + enc(B.me.token) : "");
    const bookLine = (b) => line(`#/book/${enc(b.id)}`, "", bookPic(b.cover), b.name, [b.kind === "audiobook" ? "Audiobook" : b.kind === "manga" ? "Manga" : "Book", b.author].filter(Boolean).join(" · "));
    const outPic = (u) => (!u ? "" : /^https?:/.test(u) ? u : bookPic(u));
    const bookAskLine = (b) => line(b.have ? `#/book/${enc(b.have)}` : `#/bookask?key=${enc(b.key)}&name=${enc(b.name || "")}&author=${enc(b.author || "")}`, "", outPic(b.cover), b.name, ["Book", b.author, b.year].filter(Boolean).join(" · "), false, false, false, b.have ? "" : b.asked ? ASKED_LABEL : ASK_LABEL);
    const mangaAskLine = (c) => line(`#/mangaask/${enc(c.id)}`, "", c.cover || "", c.name, ["Manga", c.year].filter(Boolean).join(" · "), false, false, false, c.here ? "" : c.asked ? ASKED_LABEL : ASK_LABEL);
    const personLine = (x) => line(`#/person/${x.Id}`, "", x.ImageTags && x.ImageTags.Primary ? B.img(x.Id, "Primary", { h: 300, tag: x.ImageTags.Primary }) : "", x.Name, "Person", false, false, true);
    // Ask for it (Ben 2026-11-18): movies, shows and anime always first, songs and albums after. Closest names first inside each group
    const closestFirst = (list) => list.map((e, i) => ({ e, i, s: score(e.name) })).sort((a, b) => a.s - b.s || a.i - b.i).map((x) => x.e.html);
    // The top row only goes ahead of what you own when nothing you own has that very name
    const ownedExact = [...movies, ...shows].some((x) => noThe(x.Name) === noThe(t));
    const topAsk = exact.length && (rq || !ownedExact) ? exact.slice(0, 8) : [];
    const topSet = new Set(topAsk);
    const askTitles = closestFirst([...exact, ...ask.filter((x) => !exactSet.has(x))].filter((x) => !topSet.has(x)).map((x) => ({ name: x.title || x.name, html: titleLine(x) })));
    const askMusic = closestFirst(mAsk.map((x) => ({ name: x.title, html: musicAskLine(x) })));
    // What the words describe joins the names (first when few names match, like the TV app)
    const withWords = (list, type) => {
      const have = new Set(list.map((x) => x.Id));
      const extra = described.filter((x) => x.Type === type && !have.has(x.Id));
      return list.length < 3 ? [...extra, ...list] : [...list, ...extra];
    };
    // Glowfin: anime shows and movies get their own row, like the Anime page
    const anime = (x) => /anime/i.test(x.Path || "") || (x.Genres || []).some((g) => /^anime$/i.test(g));
    const mv = withWords(movies, "Movie"), sh = withWords(shows, "Series");
    // Ben 2026-11-18: one row per kind, always in this order. Movies and shows to ask for sit above music to ask for
    // Steady Search: the closest movies and shows together, first (only when there are several)
    // Find it or ask for it: Best matches mixes what's on Glowfin with what you can ask for, closest name first, then
    // the order they came out, so a film series reads first to last even when you only own some of it
    const yearOf = (r) => +(r.releaseDate || r.firstAirDate || "").slice(0, 4) || 9999;
    const bestOwned = [...movies, ...shows].filter((x) => score(x.Name) < 3);
    const bestList = bestOwned.map((x) => ({ s: score(x.Name), y: x.ProductionYear || 9999, o: 0, x }))
      .concat(bestOwned.length ? ask.filter((r) => score(r.title || r.name) < 3).map((r) => ({ s: score(r.title || r.name), y: yearOf(r), o: 1, r })) : [])
      .sort((a, b) => a.s - b.s || a.y - b.y || a.o - b.o).slice(0, 20);
    // Full check 4B: when they are all one kind (three movies, and nothing else close), that kind's own row says the same
    // thing right under it, so Best matches stays away
    const bestKind = (b) => (b.o ? "ask" : anime(b.x) ? "anime" : b.x.Type);
    const bestRepeats = !!bestList.length && bestList.every((b) => bestKind(b) === bestKind(bestList[0]));
    // Requests search names what you already have "On Glowfin: Movies", after everything there is to ask for
    // Requests search tabs are kinds of thing (Movies and shows, Music, Books, Manga): each holds what there is to ask
    // for and what's already here
    const VID = "Movies and shows";
    const own = (d, type) => (rq ? Object.assign({}, d, { name: "On Glowfin: " + d.name, short: d.name, type }) : d);
    const topRow = [{ name: "Not on Glowfin yet", color: "#F2B33D", quiet: true, top: true, type: rq ? VID : undefined }, topAsk.map(titleLine)];
    const askRows = kids ? [] : [
      // Calm Q5: the row is named just "Ask for it" (the top says if it's a movie or a show)
      [{ name: B.isCalm() ? "Ask for it" : "Ask for it: movies and shows", short: "Ask for it", color: "#F1F2F5", wait: !more, type: rq ? VID : undefined }, askTitles],
      [{ name: "Ask for it: music", color: "#7AA7FF", quiet: true, type: rq ? "Music" : undefined }, askMusic],
      [{ name: "Ask for it: books", color: "#7AA7FF", quiet: true, type: rq ? "Books" : undefined }, (askBooks || []).slice(0, 30).map(bookAskLine)],
      [{ name: "Ask for it: manga", color: "#7AA7FF", quiet: true, type: rq ? "Manga" : undefined }, (askManga || []).slice(0, 30).map(mangaAskLine)],
    ];
    const rows = rq ? [
      topRow,
      ...askRows,
      [own(DOORS.movies, VID), mv.filter((x) => !anime(x)).map(itemLine)],
      [own(DOORS.shows, VID), sh.filter((x) => !anime(x)).map(itemLine)],
      [own({ name: "Anime", color: DOORS.shows.color, quiet: true }, VID), [...sh, ...mv].filter(anime).map(itemLine)],
      [own({ name: "Music", color: "#7AA7FF", quiet: true }, "Music"), mine.map(itemLine)],
      [own({ name: "Books", color: "#7AA7FF", quiet: true }, "Books"), books.map(bookLine)],
    ] : [
      ...(kids ? [] : [topRow]),
      [{ name: "Best matches", color: "#9AA0AE", quiet: true, best: true }, bestList.length >= 2 && !bestRepeats ? bestList.map((b) => (b.x ? itemLine(b.x) : titleLine(b.r))) : []],
      [DOORS.movies, mv.filter((x) => !anime(x)).map(itemLine)],
      [DOORS.shows, sh.filter((x) => !anime(x)).map(itemLine)],
      [{ name: "Anime", color: DOORS.shows.color, quiet: true }, [...sh, ...mv].filter(anime).map(itemLine)],
      ...(kids ? [] : [[{ name: "Music", color: "#7AA7FF" }, mine.map(itemLine)]]),
      [DOORS.live, chans.map(chLine)],
      [games === null ? Object.assign({ wait: true }, DOORS.games) : DOORS.games, gl.map(gameLine)],
      ...(kids ? [] : [
        [{ name: "Books", color: "#7AA7FF" }, books.map(bookLine)],
        ...askRows.slice(0, 2),
        [{ name: "People", color: "#9AA0AE" }, people.map(personLine)],
      ]),
    ];
    let full = rows.filter((d) => d[1].length);
    if (B.calmLayout()) {
      // (Requests search too: music, books and manga to ask for join underneath when they answer)
      const key = t + (rq ? "|rq" : "");
      if (arrival.q !== key) arrival = { q: key, order: [] };
      full.forEach((d) => { if (!arrival.order.includes(d[0].name)) arrival.order.push(d[0].name); });
      full.sort((a, b) => (b[0].top ? 1 : 0) - (a[0].top ? 1 : 0) || arrival.order.indexOf(a[0].name) - arrival.order.indexOf(b[0].name));
    }
    const none = rows.filter((d) => !d[1].length && !d[0].quiet && !d[0].wait);
    // Nothing on Glowfin (people aside): the Ask for it rows come first, and say so
    const isAsk = (d) => /^Ask for it/.test(d[0].name) || !!d[0].top;
    const askOnly = more && full.some(isAsk) && full.every((d) => isAsk(d) || d[0].name === "People");
    if (askOnly) full = [...full.filter(isAsk), ...full.filter((d) => !isAsk(d))];
    // The kind pills beside the box (both Ask for it rows share one)
    const pillOf = (d) => d[0].type || (isAsk(d) ? "Ask for it" : d[0].name);
    const kinds = [];
    full.filter((d) => !d[0].best).forEach((d) => { const k = kinds.find((x) => x.k === pillOf(d)); if (k) k.n += d[1].length; else kinds.push({ k: pillOf(d), n: d[1].length }); });
    if (kind && !kinds.some((x) => x.k === kind)) kind = null;
    $("#skinds").innerHTML = kinds.length > 1 ? [`<a href="#" data-kind="" class="${kind ? "" : "on"}">Everything</a>`, ...kinds.map((x) => `<a href="#" data-kind="${esc(x.k)}" class="${kind === x.k ? "on" : ""}">${esc(x.k)} ${x.n}</a>`)].join("") : "";
    // Steady Search (Ben 2026-12-09): a row shows everything it found (it used to stop at 10 with the rest behind
    // See all, which hid titles)
    const MAX = Infinity;
    const row = ([door, list]) => `<section class="rowx srow${isAsk([door]) ? " sx-askrow" : ""}" data-n="${esc(door.name)}" data-k="${esc(pillOf([door]))}" style="--c:${isAsk([door]) ? "#F2B33D" : door.color}"${kind && kind !== pillOf([door]) ? " hidden" : ""}><h3><i class="bar"></i>${esc(door.name)} <small class="dim">${list.length}</small>${list.length > MAX ? `<button class="more" data-seeall="${esc(door.name)}">See all ›</button>` : ""}</h3>
      <button class="arrow l" data-scroll="-1" aria-label="Scroll left">${I("left")}</button>
      <div class="strip">${list.slice(0, MAX).map((x) => x.c).join("")}${list.length > MAX ? `<button class="poster see" data-seeall="${esc(door.name)}">See all<small class="sx-n">${list.length}</small></button>` : ""}</div>
      <button class="arrow r" data-scroll="1" aria-label="Scroll right">${I("right")}</button></section>`;
    // Still waiting and nothing to show yet: what's on screen stays until there is
    // (Requests search waits for the things to ask for, so its first rows don't get pushed down by them)
    if (!more && (rq || !full.length)) return;
    // Nothing yet, and some places are still looking: no "Nothing found" until they have all answered
    if (!full.length && !allIn) return;
    lastDoors = rows;
    const calm = B.isCalm();
    const noneNames = none.map((d) => esc(d[0].short || d[0].name));
    const sentence = (l) => (l.length < 2 ? l.join("") : l.slice(0, -1).join(", ") + " and " + l[l.length - 1]);
    const html = `${askOnly ? `<div class="wrap dim sx-none">${calm ? `Nothing on Glowfin called “${esc(t)}” yet` : `Nothing on Glowfin called “${esc(t)}”, so Ask for it comes first`}</div>` : ""}
    ${full.map(row).join("")}
    ${!askOnly && full.length && none.length ? `<div class="wrap dim sx-nothing">Nothing in ${calm ? sentence(noneNames) + "." : noneNames.join(" · ")}</div>` : ""}
    ${!full.length && !(more && askFailed) ? `<div class="wrap empty">Nothing found for “${esc(t)}”. Check the spelling, or try fewer words.</div>` : ""}
    ${more && askFailed ? `<div class="wrap sx-failed"><span class="dim">Couldn't reach Requests just now, so things to ask for aren't showing.</span> <button class="pill" data-retry>Try again</button></div>` : ""}`;
    lastAsk = mAsk;
    if (html === painted) return;
    // The second look keeps each row where you scrolled it, and the card you were on
    const res = $("#sres"), at = {}, on = painted !== null && res.contains(document.activeElement) ? document.activeElement.getAttribute("href") : null;
    if (painted !== null) res.querySelectorAll(".srow").forEach((r) => { const st = r.querySelector(".strip"); if (st) at[r.dataset.n] = st.scrollLeft; });
    res.innerHTML = html;
    if (painted !== null) {
      res.querySelectorAll(".srow").forEach((r) => { const st = r.querySelector(".strip"); if (st && at[r.dataset.n]) st.scrollLeft = at[r.dataset.n]; });
      const back = on && [...res.querySelectorAll("a")].find((a) => a.getAttribute("href") === on);
      if (back) back.focus({ preventScroll: true });
    }
    painted = html;
    // The top describes the first result until you point at another
    dtop.hidden = !full.length;
    const first = res.querySelector(".srow:not([hidden]) .strip [data-id]");
    if (first) first.dispatchEvent(new Event("mouseover", { bubbles: true }));
    };
    if (!sideNow) {
      sideP.then((side) => {
        if (my !== seq || !B.alive(nav)) return;
        quick = [...fast, ...side];
        paint();
      });
    }
    // The slower places already answered (usual on a second search): one look, not two
    await new Promise((r) => setTimeout(r, 0));
    if (my !== seq || !B.alive(nav)) return;
    paint();
    slowP.forEach((p) => p.then(() => { if (my === seq && B.alive(nav)) paint(); }));
  };
  const remember = () => {
    const t = box.value.trim(); if (!t) return;
    store(recentKey(), JSON.stringify([t, ...loadJson(recentKey(), []).filter((x) => x.toLowerCase() !== t.toLowerCase())].slice(0, 6)));
  };
  let timer;
  box.oninput = () => { clearTimeout(timer); timer = setTimeout(() => { history.replaceState(null, "", addr(box.value)); run(box.value); }, 250); };
  box.onkeydown = (e) => { if (e.key === "Enter") { remember(); const f = $("#sres .strip a, #sres .strip button"); if (f) f.focus(); } };
  $("#schips").addEventListener("click", (e) => {
    const c = e.target.closest("[data-sugg]");
    if (!c) return;
    box.value = c.dataset.sugg; remember(); history.replaceState(null, "", addr(box.value)); run(box.value);
  });
  $("#best").addEventListener("click", (e) => {
    const c = e.target.closest("[data-sugg]");
    if (!c) return;
    box.value = c.dataset.sugg; remember(); history.replaceState(null, "", addr(box.value)); run(box.value);
  });
  $("#skinds").addEventListener("click", (e) => {
    const a = e.target.closest("[data-kind]");
    if (!a) return;
    e.preventDefault();
    kind = a.dataset.kind || null;
    $$("#skinds a").forEach((x) => x.classList.toggle("on", x === a));
    $$("#sres .srow").forEach((r) => { r.hidden = !!kind && r.dataset.k !== kind; });
  });
  $("#sres").addEventListener("click", (e) => {
    if (e.target.closest("[data-browse]")) { browse(); return; }
    if (e.target.closest("[data-unbrowse]")) { before(); return; }
    if (e.target.closest("[data-retry]")) { B.cache = {}; run(box.value); return; }
    const r = e.target.closest("[data-recent]");
    if (r) { box.value = r.dataset.recent; history.replaceState(null, "", addr(box.value)); run(box.value); return; }
    const un = e.target.closest("[data-unrecent]");
    if (un) { store(recentKey(), JSON.stringify(loadJson(recentKey(), []).filter((x) => x !== un.dataset.unrecent))); before(); return; }
    if (e.target.closest("[data-clearrecent]")) { store(recentKey(), JSON.stringify([])); before(); return; }
    const sa = e.target.closest("[data-seeall]");
    if (sa) {
      // See all: that door's whole list in a side panel
      const d = lastDoors.find((x) => x[0].name === sa.dataset.seeall);
      if (!d) return;
      const s = B.side(`<h3>${esc(d[0].name)} <small class="dim">${d[1].length}</small></h3><div class="dl seelist">${d[1].map((x) => x.l).join("")}</div>`);
      s.addEventListener("click", (ev) => { if (ev.target.closest("a")) { remember(); B.closeAll(); } });
      return;
    }
    const mk = e.target.closest("[data-mask]");
    if (mk) {
      const [kind, id] = mk.dataset.mask.split(":");
      const x = lastAsk.find((y) => y.kind === kind && String(y.id) === id);
      if (!x) return;
      remember();
      const ask = async (k, aid, name) => { await B.call("POST", "api/music/request", { kind: k, id: +aid }); run(box.value); return B.me.admin ? `Asked for ${name}. Tower is getting it.` : `Asked Ben for ${name}. He says yes before it downloads.`; };
      const s = B.side(`<h3>${esc(x.title)}</h3><p class="dim">${esc(x.artist)}${x.asked ? ` · Already asked for: ${esc(x.asked)}` : ""}</p>
        ${kind === "song" ? `<div class="acts" style="justify-content:flex-start;margin:4px 0 12px">${B.previewBtn(x.id)}<span class="dim">Hear 30 seconds</span></div>` : ""}
        ${kind === "song" ? `<button class="opt" data-pick="song">Ask for this song</button>${x.album_id && plain(x.album) !== plain(x.title) ? `<button class="opt" data-pick="album">Ask for the whole album (${esc(x.album)})</button>` : ""}` : `<button class="opt" data-pick="album">Ask for this album</button>`}`);
      s.addEventListener("click", (ev) => {
        const pick = ev.target.closest("[data-pick]");
        if (pick) B.busy(pick, async () => { const msg = await (pick.dataset.pick === "song" ? ask("song", x.id, x.title) : ask("album", x.album_id || x.id, x.album || x.title)); B.closeAll(); return msg; });
      });
      return;
    }
    if (e.target.closest("a,[data-ask]")) remember();
    const link = e.target.closest("#sres a[href]");
    if (link) lastShown = { q: box.value, rows: $("#sres").innerHTML, best: $("#best").innerHTML, kinds: $("#skinds").innerHTML, href: link.getAttribute("href"), at: Date.now() };
  });
  const kept = lastShown;
  lastShown = null;
  if (kept && kept.q === box.value && box.value.trim() && Date.now() - kept.at < 600000) {
    dtop.hidden = false;
    $("#sres").innerHTML = kept.rows;
    $("#best").innerHTML = kept.best;
    $("#skinds").innerHTML = kept.kinds;
    const back = Array.from(document.querySelectorAll("#sres a[href]")).find((a) => a.getAttribute("href") === kept.href);
    if (back) back.focus();
    return;
  }
  run(box.value);
});
