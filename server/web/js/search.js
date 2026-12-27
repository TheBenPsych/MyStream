/* Glowfin web: Search, designed from scratch (Ben 2026-12-26: "throw out everything we know now"). There is only this
   one Search. The word you type is the title of the page. Under it stands the result you're on, with its picture at the
   right, and the page takes its colour. Then one row per kind of thing, where what is on Glowfin and what can be asked
   for stand side by side: the closest name first, then the order they came out.
   A letter changes the word and nothing else. Everything waits until you stop for a moment, and then the page changes
   once; answers that take longer join at the end of a row or underneath, so nothing moves under your mouse.
   The app has the same page: ui/search/SearchPage.kt, and the same rules for the rows: SearchRows.kt. */
"use strict";

(() => {
  const PAUSE = 400; // how long you stop typing before anything is looked up
  const TOGETHER = 900; // answers in by then show at once, slower ones join later
  const LIBRARY_WAIT = 4000;
  const KEEP = 600000; // Back from a title within this time finds the same results
  const FITS = 9;
  const latelyKey = () => "benflix.found." + B.me.id;

  // ---------- how well a name fits the words (the app: Closeness) ----------
  const plain = (x) => String(x || "").replace(/&/g, " and ").normalize("NFKD").replace(/[\u0300-\u036f]/g, "").toLowerCase().replace(/[(\[].*?[)\]]/g, " ").replace(/['’]/g, "").replace(/[^\p{L}\p{N}]+/gu, " ").trim();
  const noThe = (x) => x.replace(/^the /, "");
  const EXACT = 0, STARTS_PART = 2, INSIDE = 3, NONE = 5;
  const close = (name, words) => {
    const n = plain(name), w = plain(words);
    if (!n || !w) return NONE;
    const a = noThe(n), b = noThe(w);
    if (a === b || n === w) return EXACT;
    if (a.startsWith(b + " ") || n.startsWith(w + " ")) return 1;
    if (a.startsWith(b) || n.startsWith(w)) return STARTS_PART;
    if (n.includes(" " + w)) return INSIDE;
    return n.includes(w) ? 4 : NONE;
  };

  // ---------- one cover ----------
  // k its own key, n its name, s the line of facts, img its cover, sh its shape (sq, round or nothing), href where it goes
  const WORD = { Movie: "Movie", BoxSet: "Movie set", Series: "Show", Episode: "Episode", Audio: "Song", MusicAlbum: "Album", MusicArtist: "Artist", Playlist: "Playlist" };
  const MUSIC = ["Audio", "MusicAlbum", "MusicArtist", "Playlist"];
  const facts = (list) => list.filter(Boolean).join(" · ");
  const ownPic = (u) => (!u ? "" : /^https?:/.test(u) ? u : u.replace(/^\//, "") + (u.includes("?") ? "&" : "?") + "api_key=" + enc(B.me.token));
  const itemLine = (x) => {
    B.items[x.Id] = x;
    const music = MUSIC.includes(x.Type), tag = x.ImageTags && x.ImageTags.Primary;
    const img = music ? (tag ? B.img(x.Id, "Primary", { h: 360, tag }) : x.AlbumId ? B.img(x.AlbumId, "Primary", { h: 360 }) : "") : B.poster(x, B.posterH());
    const href = x.Type === "Audio" ? (x.AlbumId ? `#/album/${x.AlbumId}` : "#/songs") : x.Type === "MusicAlbum" ? `#/album/${x.Id}` : x.Type === "MusicArtist" ? `#/artist/${x.Id}` : x.Type === "Playlist" ? `#/playlist/${x.Id}` : B.hrefOf(x);
    const s = x.Type === "Episode" ? facts([x.SeriesName, x.ParentIndexNumber != null ? `S${x.ParentIndexNumber} E${x.IndexNumber}` : ""])
      : music ? facts([WORD[x.Type], x.Type === "MusicArtist" ? "" : x.AlbumArtist || (x.Artists || [])[0]])
      : facts([WORD[x.Type], x.ProductionYear, x.Type === "Movie" && x.RunTimeTicks ? B.len(B.minutes(x.RunTimeTicks)) : "", x.OfficialRating]);
    return { k: "i-" + x.Id, n: x.Name || "", s, img, sh: x.Type === "MusicArtist" ? "round" : music ? "sq" : "", href, it: x, keep: { i: x.Id } };
  };
  const SLIM = ["id", "mediaType", "title", "name", "posterPath", "backdropPath", "releaseDate", "firstAirDate", "overview", "mediaInfo", "originCountry"];
  const titleLine = (r) => {
    B.askCard(r); // (puts it where the Ask panel looks)
    const slim = {};
    SLIM.forEach((x) => { if (r[x] != null) slim[x] = r[x]; });
    const year = (r.releaseDate || r.firstAirDate || "").slice(0, 4);
    return { k: `a-${r.mediaType}-${r.id}`, n: r.title || r.name || "", s: facts([r.mediaType === "tv" ? "Show" : "Movie", year]), img: r.posterPath ? `https://image.tmdb.org/t/p/w342${r.posterPath}` : "", sh: "", ask: `${r.mediaType}:${r.id}`, r, explicit: !!r.adult, keep: r.adult ? null : { r: slim } };
  };
  // What a cover to ask for says: Ask in yellow, and in black what became of it when someone did
  const askWord = (l) => {
    if (l.r) {
      const st = B.rqStatus(l.r);
      if (st.k === "here") return "";
      const w = st.k === "wait" ? "Asked" : (/>([^<]*)<\/span>/.exec(B.rqLabel(st.k, st.w)) || [])[1] || "";
      return w || "Ask";
    }
    return l.asked ? "Asked" : l.toAsk ? "Ask" : "";
  };
  const cover = (l) => {
    const w = l.explicit ? "" : askWord(l);
    const tag = l.href ? "a" : "button";
    const attrs = l.href ? `href="${esc(l.href)}"` : l.ask && !l.explicit ? `data-ask="${esc(l.ask)}"` : "";
    const id = l.it ? l.it.Id : l.ask ? "s" + l.ask.replace(":", "") : "";
    return `<${tag} class="poster fnd-c ${l.sh}${l.ask && !l.explicit ? " askcard" : ""}" data-f="${esc(l.k)}" ${attrs}${id ? ` data-id="${esc(id)}"` : ""} title="${esc(l.n)}" aria-label="${esc(facts([l.n, l.s, w]))}"><div class="im">${l.explicit ? `<div class="noart fnd-hid"><span class="nt">Explicit</span></div>` : l.img ? `<img class="art" src="${esc(l.img)}" alt="" loading="lazy" decoding="async">` : `<div class="noart"><span class="nt">${esc(l.n)}</span></div>`}${w ? `<span class="fnd-say${w === "Ask" ? " ask" : ""}">${w}${l.which ? `<small>${esc(l.which)}</small>` : ""}</span>` : l.sh === "round" || !l.which ? "" : `<span class="fnd-say">${esc(l.which)}</span>`}</div></${tag}>`;
  };

  // ---------- what was found, put in rows ----------
  const ordered = (list) => list.sort((a, b) => a.p - b.p || a.y - b.y).map((x) => x.l);
  // Names just as close read in the order they came out; the very name and loose finds keep the order they came in
  const then = (c, year, i) => (c === EXACT || c === NONE ? i : +year || 9999);
  const only = (lines) => { const seen = new Set(); return lines.filter((l) => !seen.has(l.k) && seen.add(l.k)); };
  const rowsOf = (f) => {
    const t = f.words;
    const own = [...f.titles, ...f.idea.filter((x) => !f.titles.some((y) => y.Id === x.Id))];
    const count = {};
    f.ask.forEach((r) => { const k = plain(r.title || r.name); count[k] = (count[k] || 0) + 1; });
    const titles = ordered([
      ...own.map((x, i) => { const c = close(x.Name, t); return { l: itemLine(x), p: c * 10 + (x.Type === "Episode" ? 100 : x.Type === "BoxSet" ? 5 : 0), y: then(c, x.ProductionYear, i) }; }),
      ...f.ask.map((r, i) => {
        const name = r.title || r.name, c = close(name, t), year = (r.releaseDate || r.firstAirDate || "").slice(0, 4), l = titleLine(r);
        // Covers that share a name say which is which: the year and the country
        if (count[plain(name)] > 1) l.which = facts([year, (r.originCountry || [])[0]]);
        // The very name: yours first, then the best known. A film series is mixed in by year, but names hardly anyone
        // knows would bury it, so they stay behind.
        return { l, p: c === EXACT ? 1 : i < 14 && c !== NONE ? c * 10 : 60 + c * 10, y: then(c, year, i) };
      }),
    ]);
    const have = new Set(f.music.map((x) => plain(x.Name) + "|" + plain(x.AlbumArtist || (x.Artists || [])[0])));
    const music = ordered([
      ...f.music.map((x, i) => ({ l: itemLine(x), p: close(x.Name, t) * 10 + ["MusicArtist", "MusicAlbum", "Playlist", "Audio"].indexOf(x.Type), y: i })),
      ...f.askMusic.filter((x) => !have.has(plain(x.title) + "|" + plain(x.artist)))
        .map((x, i) => ({ l: { k: `m-${x.kind}-${x.id}`, n: x.title, s: facts([x.kind === "album" ? "Album" : "Song", x.artist]), img: x.cover, sh: "sq", m: x, toAsk: true, asked: !!x.asked }, p: close(x.title, t) * 10 + 4, y: i })),
    ]);
    const here = new Set(f.books.map((b) => String(b.id)));
    const read = (x, i) => ({ l: Object.assign({ sh: "", toAsk: !x.have, asked: !!x.asked, keep: { b: { href: x.href, pic: x.cover, n: x.name, s: x.s } } }, { k: x.k, n: x.name, s: x.s, img: ownPic(x.cover), href: x.href }), p: close(x.name, t) * 10 + 1, y: i });
    const books = ordered([
      ...f.books.map((b, i) => {
        const s = facts([b.kind === "audiobook" ? "Audiobook" : b.kind === "manga" ? "Manga" : "Book", b.author]), href = `#/book/${enc(b.id)}`;
        return { l: { k: "b-" + b.id, n: b.name, s, img: ownPic(b.cover), sh: "", href, keep: { b: { href, pic: b.cover, n: b.name, s } } }, p: close(b.name, t) * 10, y: i };
      }),
      ...f.askBooks.filter((b) => !b.have || !here.has(String(b.have))).map((b, i) => read({ k: "r-" + b.key, name: b.name, cover: b.cover, have: b.have, asked: b.asked, s: facts(["Book", b.author, b.year]), href: b.have ? `#/book/${enc(b.have)}` : `#/bookask?key=${enc(b.key)}&name=${enc(b.name || "")}&author=${enc(b.author || "")}` }, i)),
      ...f.askManga.map((c, i) => read({ k: "r-manga-" + c.id, name: c.name, cover: c.cover, have: c.here, asked: c.asked, s: facts(["Manga", c.year]), href: `#/mangaask/${enc(c.id)}` }, i)),
    ]);
    const face = (x, href, s, sh) => ({ k: "i-" + x.Id, n: x.Name, s, img: x.ImageTags && x.ImageTags.Primary ? B.img(x.Id, "Primary", { h: 300, tag: x.ImageTags.Primary }) : "", sh, href });
    // The row with the closest name goes on top. Movies and shows win when it's as good as even, and half a word is
    // nearly always the exact name of some song, so only a whole name that means something counts for the others.
    const place = (kind, lines) => {
      const best = Math.min(...lines.map((l) => close(l.n, t)));
      if (kind === "titles") return best <= STARTS_PART ? best : INSIDE;
      const sure = best === EXACT && (kind === "music" ? lines.some((l) => !(l.it && l.it.Type === "Audio") && !(l.m && l.m.kind === "song") && close(l.n, t) === EXACT) : kind === "books" || kind === "people" ? plain(t).includes(" ") : true);
      return sure ? EXACT : Math.max(best, STARTS_PART) + 1;
    };
    const rows = [
      { kind: "titles", title: "Movies and shows", lines: titles },
      { kind: "music", title: "Music", lines: music },
      { kind: "books", title: "Books and manga", lines: books },
      { kind: "people", title: "People", lines: f.people.map((x) => face(x, `#/person/${x.Id}`, "Person", "round")) },
      { kind: "live", title: "Live TV", lines: f.live.map((c) => face(c, `#/watch/${c.Id}`, facts(["Live channel", c.ChannelNumber]), "sq")) },
      { kind: "games", title: "Games", lines: f.games.map((g) => ({ k: "g-" + g.id, n: g.name, s: facts(["Game", g.console]), img: ownPic(g.cover), sh: "gm", href: `#/game/${g.id}` })) },
    ].filter((r) => r.lines.length).map((r, i) => ({ r, i, p: place(r.kind, r.lines) })).sort((a, b) => a.p - b.p || a.i - b.i).map((x) => Object.assign(x.r, { lines: only(x.r.lines) }));
    if (f.more.length && rows.length) {
      const shown = new Set(rows.flatMap((r) => r.lines.map((l) => l.k))), lines = only(f.more).filter((l) => !shown.has(l.k));
      if (lines.length) rows.push({ kind: "more", title: "More like " + f.moreLike, lines });
    }
    return rows;
  };
  // A slower answer came in: every cover and row keeps its place, and what is new goes to the end
  const keepPlaces = (old, now) => {
    if (!old.length) return now;
    const kept = old.map((o) => {
      const r = now.find((x) => x.kind === o.kind);
      if (!r) return null;
      const by = new Map(r.lines.map((l) => [l.k, l])), before = o.lines.map((l) => by.get(l.k)).filter(Boolean), known = new Set(before.map((l) => l.k));
      return Object.assign({}, r, { lines: before.concat(r.lines.filter((l) => !known.has(l.k))) });
    }).filter(Boolean);
    return kept.concat(now.filter((r) => !kept.some((x) => x.kind === r.kind)));
  };
  // True when some name found really has the words in it, so they were spelled right
  const spelledRight = (f) => {
    if (f.label) return true;
    const has = (n) => close(n, f.words) !== NONE;
    return [...f.titles, ...f.music, ...f.people, ...f.live, ...f.games.map((g) => ({ Name: g.name }))].some((x) => has(x.Name)) || f.ask.some((r) => has(r.title || r.name))
      || f.askMusic.some((x) => has(x.title) || has(x.artist)) || [...f.books, ...f.askBooks, ...f.askManga].some((b) => has(b.name) || has(b.author) || has(b.series));
  };

  // ---------- looking it up ----------
  let games = null;
  const NC = "&EnableTotalRecordCount=false";
  const found = (words) => ({ words, titles: [], music: [], people: [], live: [], books: [], games: [], ask: [], askMusic: [], askBooks: [], askManga: [], idea: [], label: "", more: [], moreLike: "", askFailed: false, failed: false });
  const wantIt = (x) => (x.mediaType === "movie" || x.mediaType === "tv") && !B.onBenflix(x);
  // Every place starts at once and fills in its own part of [f]
  const lookUp = (t, f) => {
    const u = B.uid(), q = enc(t), low = t.toLowerCase(), pt = plain(t);
    const items = (types, limit, fields) => B.get(`/Items?userId=${u}&searchTerm=${q}&IncludeItemTypes=${types}&Recursive=true&Limit=${limit}&Fields=${fields}${NC}`).then((r) => B.keep(r.Items || []));
    const library = Promise.all([
      Promise.all([items("Movie", 30, B.FIELDS), items("Series", 30, B.FIELDS), items("BoxSet", 6, B.ROW_FIELDS)]).then((l) => { f.titles = l.flat().concat(f.titles); }).catch(() => { f.failed = true; }),
      t.length < 3 ? null : items("Episode", 12, B.ROW_FIELDS).then((l) => { f.titles = f.titles.concat(l); }).catch(() => {}),
      B.get(`/Persons?userId=${u}&searchTerm=${q}&Limit=16&EnableImages=true`).then((r) => { f.people = r.Items || []; }).catch(() => {}),
    ]);
    const words = B.extras ? B.extras.parseWords(t) : null;
    const slow = [
      items("Audio,MusicAlbum,MusicArtist,Playlist", 40, "ChildCount,ProductionYear").then((l) => { f.music = l.filter((x) => x.Type !== "Playlist" || x.MediaType !== "Video"); }),
      (B.channelList || B.channels)().then((l) => {
        f.live = l.filter((c) => {
          const now = (c._progs || []).find((p) => new Date(p.StartDate) <= Date.now() && new Date(p.EndDate) > Date.now()) || c.CurrentProgram;
          return (c.Name || "").toLowerCase().includes(low) || ((now && now.Name) || "").toLowerCase().includes(low);
        });
      }),
      B.cached("books-lib", 15000, () => B.call("GET", "api/books/library")).then((l) => { f.books = (l.titles || []).filter((b) => !b.notHere && [b.name, b.author, b.series].some((x) => plain(x).includes(pt))).slice(0, 40); }),
      (games ? Promise.resolve(games) : B.call("GET", "api/games").then((g) => (games = g.consoles.flatMap((c) => c.games.filter((x) => (B.webPlayable ? B.webPlayable(c.slug) : x.playable)).map((x) => Object.assign({ console: c.name }, x)))))).then((l) => { f.games = l.filter((g) => g.name.toLowerCase().includes(low)); }),
      // "funny 90s movie under 2 hours": the words become filters (extras.js), beside the names
      words ? B.extras.searchWords(words).then((l) => { f.idea = l; f.label = l.length ? words.label : ""; }) : null,
      // Movies and shows to ask for. A failed look says so: it used to look the same as nothing to ask for.
      // Porn and hentai stay out, unless you typed the very name (Ben 2026-12-26)
      Promise.all([B.seerrSearch(t), t.length < 4 ? null : B.seerr(`/search?query=${q}&page=1&includeAdult=true`).catch(() => null), B.libTmdb().catch(() => null)]).then(([r, all]) => {
        const exact = (x) => close(x.title || x.name, t) === EXACT, usual = (r.results || []).filter(wantIt);
        const l = usual.some(exact) ? usual : ((all && all.results) || []).filter((x) => x.adult && exact(x) && wantIt(x)).concat(usual);
        const seen = new Set();
        f.ask = l.filter((x) => (!x.adult || exact(x)) && !seen.has(x.mediaType + x.id) && seen.add(x.mediaType + x.id));
      }).catch(() => { f.askFailed = true; }),
      t.length < 2 ? null : B.call("GET", `api/music/search?q=${q}`).then((c) => {
        f.askMusic = [...(c.songs || []).slice(0, 12).map((x) => Object.assign({ kind: "song" }, x)), ...(c.albums || []).slice(0, 6).map((x) => Object.assign({ kind: "album", album_id: x.id, album: x.title }, x))].filter((x) => !x.have && x.asked !== "In your music");
      }),
      t.length < 2 ? null : B.call("GET", `api/books/search?q=${q}`).then((r) => { f.askBooks = ((r && r.books) || []).slice(0, 30); }),
      t.length < 2 ? null : B.call("GET", `api/books/manga/search?q=${q}`).then((r) => { f.askManga = ((r && r.items) || []).slice(0, 30); }),
    ].map((p) => Promise.resolve(p).catch(() => {}));
    return { library, slow, titles: slow[5] };
  };
  const moreLike = async (f, rows) => {
    const best = rows[0] && rows[0].kind === "titles" && rows[0].lines[0];
    if (!best) return;
    f.moreLike = best.n;
    if (best.it) f.more = ((await B.get(`/Items/${best.it.Id}/Similar?userId=${B.uid()}&Limit=20&Fields=${B.ROW_FIELDS}`).catch(() => ({}))).Items || []).map(itemLine);
    else if (best.r) f.more = ((await B.seerr(`/${best.r.mediaType}/${best.r.id}/recommendations?page=1`).catch(() => ({}))).results || []).map((x) => Object.assign({ mediaType: best.r.mediaType }, x)).filter((x) => wantIt(x) && !x.adult).map(titleLine);
  };

  // ---------- Found lately: the covers you opened from Search ----------
  const remember = (l) => {
    if (!l || !l.keep) return;
    const me = JSON.stringify(l.keep.i || (l.keep.r && l.ask) || l.keep.b.href);
    store(latelyKey(), JSON.stringify([Object.assign({ me }, l.keep), ...loadJson(latelyKey(), []).filter((x) => x.me !== me)].slice(0, 12)));
  };
  const lately = async () => {
    const kept = loadJson(latelyKey(), []), ids = kept.map((x) => x.i).filter(Boolean);
    if (!kept.length) return [];
    const [own] = await Promise.all([ids.length ? B.get(`/Items?userId=${B.uid()}&Ids=${ids.join(",")}&Fields=${B.FIELDS}`).catch(() => ({})) : {}, B.libTmdb().catch(() => null)]);
    const by = new Map((own.Items || []).map((x) => [x.Id, x]));
    return kept.map((x) => (x.i ? by.has(x.i) && itemLine(by.get(x.i)) : x.r ? titleLine(x.r) : x.b ? { k: "l-" + x.b.href, n: x.b.n, s: x.b.s, img: ownPic(x.b.pic), sh: "", href: x.b.href, keep: { b: x.b } } : null)).filter(Boolean);
  };
  const popular = async () => {
    const [m, t] = await Promise.all([B.trending("Movie").catch(() => []), B.trending("Series").catch(() => [])]);
    return only(m.flatMap((x, i) => [x, t[i]]).concat(t.slice(m.length)).filter(Boolean).map(itemLine));
  };
  const newest = () => B.get(`/Items?userId=${B.uid()}&IncludeItemTypes=Movie,Series&Recursive=true&SortBy=DateCreated&SortOrder=Descending&Limit=18&Fields=${B.ROW_FIELDS}${NC}`).then((r) => (r.Items || []).filter((x) => Date.now() - new Date(x.DateCreated) < 7 * 864e5).map(itemLine)).catch(() => []);

  // ---------- the page ----------
  let kept = null; // the last results, for Back and See all
  B.route(/^\/search/, async (m, nav) => {
    const all = B.q("all"), start = (B.q("q") || "").trim();
    const mine = kept && kept.me === B.me.id && Date.now() - kept.at < KEEP ? kept : null;
    const addr = (v, more) => "#/search" + (v ? "?q=" + enc(v) + (more ? "&all=" + more : "") : "");
    const lines = new Map();
    const know = (l) => { lines.set(l.k, l); return l; };

    // See all: every cover of one row on its own page. Back goes to the results as they were.
    if (all) {
      const row = mine && mine.q === start && mine.rows.find((r) => r.kind === all);
      if (!row) { history.replaceState(null, "", addr(start)); return B.go(addr(start), { replace: true }); }
      B.page().innerHTML = B.top("Search", null) + `<div class="fnd fnd-all"><h2>${esc(row.title)}<small>${esc(row.kind === "more" ? "" : mine.fixed || start)}</small></h2><div class="fnd-grid">${row.lines.map(know).map(cover).join("")}</div></div>`;
      B.wireTop();
      wirePresses($(".fnd"));
      const back = mine.on && $(`[data-f="${CSS.escape(mine.on)}"]`);
      B.startOn(back || $(".fnd-c"));
      return;
    }

    B.page().innerHTML = B.top("Search", null) + `<div class="fnd" id="fnd">
      <div class="fnd-art" id="fndArt" aria-hidden="true"></div>
      <label class="fnd-word"><input id="sq" type="search" enterkeyhint="search" placeholder="What are you looking for?" aria-label="What are you looking for?" autocomplete="off" autocapitalize="off" spellcheck="false" value="${esc(start)}"><button type="button" class="fnd-x" id="fndX" aria-label="Clear" title="Clear"${start ? "" : " hidden"}>${I("x")}</button></label>
      <p class="fnd-as" id="fndAs" role="status"></p>
      <div class="fnd-lead" id="fndLead"></div>
      <div class="rows" id="sres"></div></div>`;
    B.wireTop();
    B.lightLeave();
    const root = $("#fnd"), box = $("#sq"), res = $("#sres"), lead = $("#fndLead"), art = $("#fndArt"), as = $("#fndAs"), clear = $("#fndX");
    const touch = () => B.phoneLayout() || document.documentElement.classList.contains("touch");
    let seq = 0, timer = 0, shown = { q: null, rows: [] }, aimed = null, aimTimer = 0, land = false;

    // ---- the result you're on ----
    const buttons = (l) => {
      const b = (words, attrs, main) => `<${/href=/.test(attrs) ? "a" : "button"} class="fnd-b${main ? " main" : ""}" ${attrs}>${words}</${/href=/.test(attrs) ? "a" : "button"}>`;
      if (l.explicit) return "";
      if (l.r) {
        const page = "#/ask/" + l.ask.replace(":", "/");
        return (askWord(l) === "Ask" ? b("Ask for it", 'data-do="ask"', true) : b("More about it", `href="${esc(page)}"`, true)) + b("Trailer", 'data-do="trailer"');
      }
      if (l.m) return b(l.asked ? "Asked for" : "Ask for it", 'data-do="music"', true);
      if (l.toAsk) return b(l.asked ? "More about it" : "Ask for it", `href="${esc(l.href)}"`, true);
      if (l.it && /^(Movie|Episode)$/.test(l.it.Type)) return b("Play", `href="#/play/${esc(l.it.Id)}"`, true) + b("More about it", `href="${esc(l.href)}"`);
      return b(l.k.startsWith("i-") && /^#\/watch\//.test(l.href) ? "Watch" : "Open", `href="${esc(l.href)}"`, true);
    };
    const aim = (l) => {
      if (l === aimed) return;
      aimed = l;
      if (!l || touch()) { lead.innerHTML = ""; return; }
      const story = l.explicit ? "Only for adults. The cover stays hidden until you open it." : (l.it && l.it.Overview) || (l.r && l.r.overview) || "";
      lead.innerHTML = `<h2 class="${l.n.length > 34 ? "long" : ""}">${esc(l.n)}</h2><p class="fnd-facts">${esc(l.s)}</p>${story ? `<p class="fnd-story">${esc(story)}</p>` : ""}<div class="fnd-bs">${buttons(l)}</div>`;
      const wide = l.explicit ? "" : l.r ? (l.r.backdropPath ? `https://image.tmdb.org/t/p/w1280${l.r.backdropPath}` : "") : l.it && !MUSIC.includes(l.it.Type) ? B.backdrop(l.it, 1280) : "";
      const show = (src) => { if (aimed !== l) return; art.style.backgroundImage = src ? `url("${src}")` : ""; art.classList.toggle("on", !!src); };
      if (wide) {
        const img = new Image();
        img.onload = () => { show(wide); if (aimed === l) B.coverLight(wide.replace("/w1280/", "/w300/")); };
        img.onerror = () => show("");
        img.src = wide;
      } else { show(""); B.coverLight(l.explicit || l.sh === "round" ? "" : l.img); }
      // Something to ask for: how long it is and its age rating come from Requests a moment later
      if (l.r && !l.explicit) {
        B.cached("fnd-" + l.ask, KEEP, () => B.seerr("/" + l.ask.replace(":", "/"))).then((d) => {
          l.d = d;
          const seasons = (d.seasons || []).filter((x) => x.seasonNumber > 0).length;
          if (aimed === l) $(".fnd-facts", lead).textContent = facts([l.s, d.runtime ? B.len(d.runtime) : seasons ? B.many(seasons, "season") : "", B.ageOf(d, l.r.mediaType === "movie")]);
        }).catch(() => {});
      }
    };
    const pointAt = (e) => {
      const c = e.target.closest("[data-f]"), l = c && lines.get(c.dataset.f);
      if (!l) return;
      clearTimeout(aimTimer);
      aimTimer = setTimeout(() => aim(l), 300);
    };
    res.addEventListener("mouseover", pointAt);
    res.addEventListener("mouseout", () => clearTimeout(aimTimer));
    res.addEventListener("focusin", (e) => {
      pointAt(e);
      const r = e.target.closest(".rowx");
      if (r && e.target.matches(":focus-visible")) res.scrollTo({ top: r.offsetTop - res.offsetTop, behavior: "smooth" });
    });

    // ---- drawing ----
    const rowHtml = (r) => `<section class="rowx fnd-row" data-kind="${r.kind}"><h3>${esc(r.title)}${r.lines.length > (touch() ? 3 : FITS) && !r.start ? `<a class="fnd-more" href="${esc(addr(shown.q, r.kind))}">See all ${r.lines.length}</a>` : ""}</h3>
      <button class="arrow l" data-scroll="-1" aria-label="Scroll left">${I("left")}</button><div class="strip">${r.lines.map(cover).join("")}</div><button class="arrow r" data-scroll="1" aria-label="Scroll right">${I("right")}</button></section>`;
    const draw = (rows, fresh) => {
      rows.forEach((r) => r.lines.forEach(know));
      const on = res.contains(document.activeElement) && document.activeElement.dataset.f;
      const old = fresh ? [] : $$(".fnd-row", res);
      if (!old.length) { res.innerHTML = rows.map(rowHtml).join(""); if (fresh) res.scrollTop = 0; } else {
        rows.forEach((r) => {
          const el = old.find((x) => x.dataset.kind === r.kind);
          if (!el) { res.insertAdjacentHTML("beforeend", rowHtml(r)); return; }
          const has = $$("[data-f]", el).map((x) => x.dataset.f);
          if (has.length === r.lines.length && has.every((k, i) => k === r.lines[i].k)) return;
          const at = $(".strip", el).scrollLeft, t = document.createElement("template");
          t.innerHTML = rowHtml(r);
          const n = t.content.firstElementChild;
          el.replaceWith(n);
          $(".strip", n).scrollLeft = at;
        });
        old.forEach((el) => { if (!rows.some((r) => r.kind === el.dataset.kind)) el.remove(); });
      }
      const back = on && $(`[data-f="${CSS.escape(on)}"]`, res);
      if (back && back !== document.activeElement) back.focus({ preventScroll: true });
      if (fresh || !aimed || !lines.has(aimed.k)) { clearTimeout(aimTimer); aim(rows[0] ? rows[0].lines[0] : null); }
    };
    const say = (f, typed) => {
      const about = f.label || (f.words !== typed ? f.words : "");
      as.innerHTML = about ? `Showing <b>${esc(about)}</b>` : "";
    };
    const nothing = (f, typed) => {
      aim(null); art.classList.remove("on"); B.titleLight(null);
      res.innerHTML = f.failed ? `<div class="fnd-none"><b>Couldn’t reach Tower</b><p>It may be restarting, which takes a few minutes.</p><button class="fnd-b" data-do="again">Try again</button></div>`
        : `<div class="fnd-none"><b>Nothing called “${esc(typed)}”</b><p>Try fewer letters, or another way to spell it.</p></div>`;
    };
    const paint = (f, typed, done) => {
      const same = shown.q === typed;
      const rows = same ? keepPlaces(shown.rows, rowsOf(f)) : rowsOf(f);
      if (!rows.length && !done) return;
      shown = { q: typed, rows, words: f.words };
      kept = { me: B.me.id, q: typed, rows, fixed: f.words !== typed ? f.words : "", label: f.label, at: Date.now(), on: null };
      say(f, typed);
      if (!rows.length) return nothing(f, typed);
      draw(rows, !same);
      const old = $(".fnd-off", res);
      if (old) old.remove();
      if (f.askFailed) res.insertAdjacentHTML("beforeend", `<div class="fnd-off">Couldn’t reach Requests just now, so things to ask for aren’t showing. <button class="fnd-b" data-do="again">Try again</button></div>`);
      if (land) { land = false; const c = $(".fnd-c", res); if (c) c.focus(); }
    };

    // ---- a search ----
    const wait = (ms) => new Promise((r) => setTimeout(r, ms));
    const run = async (typed, words) => {
      const my = ++seq, live = () => my === seq && B.alive(nav), f = found(words || typed), from = Date.now();
      // Nothing to look at yet: grey shapes, but only when it takes a while
      if (!$(".fnd-row", res)) wait(500).then(() => { if (live() && !$(".fnd-row", res)) res.innerHTML = `<div class="fnd-wait" aria-hidden="true"><i></i><div>${"<b></b>".repeat(9)}</div></div>`; });
      wait(1000).then(() => { if (live() && shown.q !== typed) as.textContent = "Looking"; });
      const { library, slow, titles } = lookUp(f.words, f), others = Promise.all(slow);
      await Promise.race([library, wait(LIBRARY_WAIT)]);
      await Promise.race([others, wait(Math.max(0, TOGETHER - (Date.now() - from)))]);
      if (!live()) return;
      if (!words && !spelledRight(f)) {
        // Nothing has these letters in its name: Tower may know which well-known name was meant (books and manga can
        // take long, so they are only waited for a little)
        await Promise.all([library, titles]);
        await Promise.race([others, wait(Math.max(0, 2 * TOGETHER - (Date.now() - from)))]);
        if (!live()) return;
        if (!spelledRight(f) && typed.length >= 4) {
          const right = await B.call("GET", `api/search/spelling?q=${enc(typed)}`).catch(() => null);
          if (!live()) return;
          if (right && right.name) return run(typed, right.name);
        }
      }
      paint(f, typed, false);
      let soon = 0;
      [library, ...slow].forEach((p) => p.then(() => { if (!soon) soon = setTimeout(() => { soon = 0; if (live()) paint(f, typed, false); }, 250); }));
      await Promise.all([library, others]);
      if (!live()) return;
      if (words) await moreLike(f, rowsOf(f));
      clearTimeout(soon); soon = 1;
      if (live()) paint(f, typed, true);
    };
    const home = async () => {
      const my = ++seq;
      as.innerHTML = "";
      const [late, pop, fresh] = await Promise.all([Promise.race([lately().catch(() => []), wait(2500).then(() => [])]), popular().catch(() => []), touch() ? newest() : []]);
      if (my !== seq || !B.alive(nav)) return;
      shown = { q: "", rows: [{ kind: "lately", title: "Found lately", lines: late, start: true }, { kind: "popular", title: "Popular on Glowfin", lines: pop, start: true }, { kind: "fresh", title: "New this week", lines: fresh, start: true }].filter((r) => r.lines.length) };
      draw(shown.rows, true);
    };
    const go = () => {
      clearTimeout(timer); timer = 0;
      const t = box.value.trim();
      if (t === (shown.q || "") && $(".fnd-row", res)) { seq++; return; }
      history.replaceState(null, "", addr(t));
      if (t) run(t); else home();
    };
    box.addEventListener("input", () => {
      // A letter only changes the word. What was being looked up for the older letters is dropped.
      seq++;
      clear.hidden = !box.value;
      clearTimeout(timer);
      timer = setTimeout(go, box.value.trim() ? PAUSE : 0);
    });
    box.addEventListener("keydown", (e) => {
      if (e.key === "Enter" || e.key === "ArrowDown") {
        e.preventDefault();
        if (timer) { land = !touch(); go(); } else { const c = $(".fnd-c", res); if (c && !touch()) c.focus(); }
        if (touch()) box.blur();
      }
    });
    clear.onclick = () => { box.value = ""; clear.hidden = true; box.focus(); go(); };
    // Type anywhere on the page (or press /) and the words go into the box
    const typeAnywhere = (e) => {
      if (e.ctrlKey || e.metaKey || e.altKey || $(".side, .modal")) return;
      const t = e.target;
      if (t && (t.tagName === "INPUT" || t.tagName === "TEXTAREA" || t.isContentEditable)) return;
      if (e.key === "/") { e.preventDefault(); box.focus(); box.select(); } else if (e.key.length === 1 && /\S/.test(e.key)) box.focus();
    };
    document.addEventListener("keydown", typeAnywhere);
    B.onLeave(() => { document.removeEventListener("keydown", typeAnywhere); clearTimeout(timer); clearTimeout(aimTimer); seq++; });
    wirePresses(root);

    // ---- presses ----
    function wirePresses(el) {
      el.addEventListener("click", (e) => {
        const act = e.target.closest("[data-do]");
        if (act) {
          const l = aimed;
          if (act.dataset.do === "again") { B.cache = {}; shown = { q: null, rows: [] }; go(); }
          else if (act.dataset.do === "ask") { remember(l); B.askPanel(...l.ask.split(":")); }
          else if (act.dataset.do === "music") askMusic(l);
          else if (act.dataset.do === "trailer") B.busy(act, async () => {
            const d = l.d || await B.seerr("/" + l.ask.replace(":", "/")).catch(() => ({})), v = (d.relatedVideos || []).filter((x) => x.site === "YouTube"), t = v.find((x) => x.type === "Trailer") || v.find((x) => x.type === "Teaser");
            if (t) B.trailer({ RemoteTrailers: [{ Url: `https://www.youtube.com/watch?v=${t.key}` }] }); else B.toast("No trailer for this one yet.");
          });
          return;
        }
        const c = e.target.closest("[data-f]"), l = c && lines.get(c.dataset.f);
        if (!l) return;
        if (kept) { kept.on = l.k; kept.at = Date.now(); }
        if (l.explicit) return warn(l);
        remember(l);
        if (l.m) askMusic(l);
      });
    }
    // Porn or hentai whose very name was typed: a warning first
    function warn(l) {
      const s = B.side(`<h3>This is explicit</h3><p class="dim">“${esc(l.n)}” is porn or hentai. Its cover is hidden until you say so.</p><button class="opt" data-close>Go back</button><button class="opt" data-any>Show it anyway</button>`);
      $("[data-any]", s).onclick = () => { B.closeAll(); B.askPanel(...l.ask.split(":"), { info: true }); };
      $("[data-close].opt", s).focus();
    }
    function askMusic(l) {
      const x = l.m;
      const ask = async (kind, id, name) => {
        await B.call("POST", "api/music/request", { kind, id: +id });
        x.asked = "Asked"; l.asked = true;
        const c = $(`[data-f="${CSS.escape(l.k)}"] .fnd-say`);
        if (c) { c.textContent = "Asked"; c.classList.remove("ask"); }
        return B.me.admin ? `Asked for ${name}. Tower is getting it.` : `Asked Ben for ${name}. He says yes before it downloads.`;
      };
      const s = B.side(`<h3>${esc(x.title)}</h3><p class="dim">${esc(x.artist)}${x.asked ? ` · Already asked for: ${esc(x.asked)}` : ""}</p>
        ${x.kind === "song" ? `<div class="acts" style="justify-content:flex-start;margin:4px 0 12px">${B.previewBtn(x.id)}<span class="dim">Hear 30 seconds</span></div>` : ""}
        ${x.kind === "song" ? `<button class="opt" data-pick="song">Ask for this song</button>${x.album_id && plain(x.album) !== plain(x.title) ? `<button class="opt" data-pick="album">Ask for the whole album (${esc(x.album)})</button>` : ""}` : `<button class="opt" data-pick="album">Ask for this album</button>`}`);
      s.addEventListener("click", (ev) => {
        const pick = ev.target.closest("[data-pick]");
        if (pick) B.busy(pick, async () => { const said = await (pick.dataset.pick === "song" ? ask("song", x.id, x.title) : ask("album", x.album_id || x.id, x.album || x.title)); B.closeAll(); return said; });
      });
    }

    // The first look at what can be asked for after a while takes about 3 seconds on Tower: a small hello wakes it up
    B.seerr("/status").catch(() => {});
    if (mine && start && mine.q === start) {
      // Back from a title: the same results and the same cover, at once
      shown = { q: start, rows: mine.rows, words: mine.fixed || start };
      say({ label: mine.label, words: mine.fixed || start }, start);
      draw(mine.rows, true);
      const c = mine.on && $(`[data-f="${CSS.escape(mine.on)}"]`, res);
      if (c) { aim(lines.get(mine.on)); c.scrollIntoView({ block: "nearest", inline: "center", behavior: "instant" }); B.startOn(c); }
      return;
    }
    box.focus();
    box.setSelectionRange(box.value.length, box.value.length);
    if (start) run(start); else home();
  });
})();
