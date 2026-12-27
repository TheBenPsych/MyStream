/* Glowfin web: Books (ebooks, audiobooks and manga, from Tower's own folders; manga back 2026-11-21, never on Kids).
   The same tabs as the TV (For you, All with its filters, My List), book pages, the ebook reader
   (js/reader.js, keys: arrows / Page Up / Page Down / Space), the manga page reader (one page, two pages or long
   scroll; arrows or the page edges turn pages), audiobooks in a bar along the bottom (every button:
   Back 15, Pause, Ahead 30, Speed, Sleep, Chapters, volume, Stop), and Requests > Books.
   Everything comes from the helper's /api/books. Your place is saved per profile, so it follows you to the TV and phone. */

(() => {
  const LIME = "var(--books)", ON_LIME = "#0F1521"; // the area colour, from the theme you picked (it was always the old blue here)
  const ICON = {
    book: '<path d="M4 5a2 2 0 0 1 2-2h13v16H6a2 2 0 0 0-2 2V5Z"/><path d="M4 19a2 2 0 0 1 2-2h13"/>',
    ears: '<path d="M4 15v-3a8 8 0 0 1 16 0v3"/><rect x="3" y="14" width="4" height="7" rx="1.5"/><rect x="17" y="14" width="4" height="7" rx="1.5"/>',
    b15: '<path d="M3 12a9 9 0 1 0 3-6.7L3 8"/><path d="M3 3v5h5"/><text x="12" y="15.5" text-anchor="middle" font-size="7" font-weight="700" fill="currentColor" stroke="none">15</text>',
    f30: '<path d="M21 12a9 9 0 1 1-3-6.7L21 8"/><path d="M21 3v5h-5"/><text x="12" y="15.5" text-anchor="middle" font-size="7" font-weight="700" fill="currentColor" stroke="none">30</text>',
    // Skip the pauses: a voice, then on past the quiet part (it had the same picture as Ahead 30)
    skip: '<path d="M3 10v4M6.5 6.5v11M10 10v4"/><path d="M14 7l5 5-5 5M21 7v10"/>',
    moon: '<path d="M21 12.8A9 9 0 1 1 11.2 3a7 7 0 0 0 9.8 9.8Z"/>',
    chapters: '<path d="M8 6h12M8 12h12M8 18h12"/><circle cx="4" cy="6" r="1.2" fill="currentColor"/><circle cx="4" cy="12" r="1.2" fill="currentColor"/><circle cx="4" cy="18" r="1.2" fill="currentColor"/>',
  };
  // The shared title page (title.js) draws icons with the main set, so lend it the headphones
  if (typeof P === "object" && !P.ears) P.ears = ICON.ears;
  const I = (name, cls) => (ICON[name] ? `<svg class="i ${cls || ""}" viewBox="0 0 24 24" aria-hidden="true">${ICON[name]}</svg>` : B.I(name, cls));
  B.DOORS.books = { key: "books", name: "Books", desc: "Read and listen", color: LIME, icon: "book" };
  const esc = (t) => String(t ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
  const enc = encodeURIComponent;
  const $ = (s, r) => (r || document).querySelector(s);
  const $$ = (s, r) => Array.from((r || document).querySelectorAll(s));
  const api = (method, path, body) => B.call(method, "api/books/" + path, body);
  // Pictures and files from the helper: the sign-in rides in the address (an <img> can't send a header)
  const pic = (u) => (u ? u.replace(/^\//, "") + (u.includes("?") ? "&" : "?") + "api_key=" + enc(B.me.token) : "");
  const hm = (s) => { const m = Math.round((s || 0) / 60); return m < 60 ? `${m}m` : `${Math.floor(m / 60)}h${m % 60 ? ` ${m % 60}m` : ""}`; };
  const clock = (s) => { s = Math.max(0, Math.floor(s || 0)); const h = Math.floor(s / 3600), m = Math.floor((s % 3600) / 60), x = s % 60; return (h ? h + ":" + String(m).padStart(2, "0") : m) + ":" + String(x).padStart(2, "0"); };
  const kindWord = (k) => (k === "audiobook" ? "Audiobook" : k === "manga" ? "Manga" : "Book");
  const isManga = (t) => t.kind === "manga" || t.kind === "comic";

  // ---------- cards ----------
  const card = (t, href) => {
    const tag = t.newCount > 0 ? `<span class="tag" style="background:${LIME};color:${ON_LIME}">+${t.newCount}</span>` : t.new ? '<span class="tag">NEW</span>' : t.notHere ? '<span class="tag">ASKED</span>' : "";
    const bar = t.status === "reading" && t.progress > 0.005 ? `<span class="bk-bar"><i style="width:${Math.max(3, t.progress * 100)}%"></i></span>` : "";
    const done = t.status === "done" ? `<span class="bk-tick">${B.I("check")}</span>` : "";
    const ears = t.kind === "audiobook" ? `<span class="bk-ears">${I("ears")}</span>` : "";
    // An audiobook's cover is square: all of it shows, with the same picture dimmed behind it (its sides were cut off)
    const sq = t.kind === "audiobook" && t.cover ? `<span class="bk-sq" style="background-image:url('${esc(pic(t.cover))}')"></span>` : "";
    return `<a class="poster bk${sq ? " aud" : ""}${href ? " named" : ""}" title="${esc(t.name)}" href="${href || (t.notHere ? "#/requests?tab=books" : "#/book/" + enc(t.id))}"><div class="im">${sq}${t.cover ? `<img class="art" src="${pic(t.cover)}" alt="" loading="lazy" decoding="async">` : `<div class="noart" style="--door:var(--books)"><span class="nt">${esc(t.name)}</span></div>`}${tag}${ears}${done}${bar}</div>
      <div class="cap"><span class="nm">${esc(t.name)}</span><small>${esc(t.notHere ? "Not on Glowfin yet" : t.line || "")}</small></div></a>`;
  };
  const grid = (tiles) => tiles.length ? `<div class="bk-grid">${tiles.map((t) => card(t)).join("")}</div>` : "";

  // ---------- the Books page (Glowfin B1): tabs For you | All | My List ----------
  // For you: a top area about the book you're on (its cover fades in on the right), then Keep reading (books and
  // audiobooks together), New for you, the top book lists and the rest. The other tabs are grids with chips.
  const PLACES = [["home", "For you"], ["book", "Books"], ["audiobook", "Audiobooks"], ["manga", "Manga"], ["series", "Series"], ["want", "My List"]];
  const CHIPS = [["all", "All"], ["not", "Not started"], ["reading", "In progress"], ["done", "Finished"]];
  const SORTS = [["added", "Recently added"], ["name", "A to Z"], ["author", "Author"], ["read", "Last read"]];
  const sortName = (s) => String(s || "").toLowerCase().replace(/^(the|a|an) /, "");
  // For you's rows: Keep reading first, then New for you, then the top lists and the rest (My List has its own tab)
  B.booksForYou = (rows) => {
    const kept = (rows || []).filter((r) => r.key !== "want" && r.tiles && r.tiles.length)
      .map((r) => (r.key === "deck" ? Object.assign({}, r, { title: "Keep reading" }) : r));
    const at = (k) => (k === "deck" ? 0 : k === "new" ? 1 : 2);
    return kept.map((r, i) => [r, i]).sort((a, b) => at(a[0].key) - at(b[0].key) || a[1] - b[1]).map(([r]) => r);
  };
  // "Keep reading · 64%" over the name in the top area
  const kickOf = (t) => {
    if (isManga(t) && t.status === "reading") return "Keep reading";
    if (t.status === "reading") return (t.kind === "audiobook" ? "Keep listening" : "Keep reading") + " · " + Math.round((t.progress || 0) * 100) + "%";
    if (t.status === "done") return "Finished";
    return t.new ? "New for you" : kindWord(t.kind);
  };
  const topLine = (t) => isManga(t) ? [t.author, t.line, "manga"].filter(Boolean).join(" · ") : [t.author, t.series ? (t.seriesIndex ? "Book " + String(t.seriesIndex).replace(/\.0$/, "") + " of " : "") + t.series : "", t.linked ? "ebook and audiobook" : t.kind === "audiobook" ? "audiobook" : "ebook"].filter(Boolean).join(" · ");

  B.route(/^\/books(?:\?.*)?$/, async (m, nav) => {
    const place = PLACES.some(([k]) => k === B.q("p")) && !(B.q("p") === "manga" && B.me.kids) ? B.q("p") : "home", chip = B.q("c") || "all", sort = B.q("s") || "added", group = B.q("g");
    B.page().innerHTML = B.top("Books", LIME) + (place === "home" ? B.coverGlowHtml() : "") + `<div class="mpage bkpage${place === "home" ? " bkhome" : ""}">${place === "home" ? '<section class="mtop bktop optop" id="bkTop"' + (B.me.kids ? "" : ' data-open="1"') + '><div class="art"></div><div class="info"></div></section>' : ""}<div class="bk-main${place === "home" ? " rows" : ""}" id="bkMain">${B.spinner("wall")}</div></div>`;
    B.wireTop();
    let home;
    try {
      home = await B.cached("books-home", 15000, () => api("GET", "home"));
    } catch (e) {
      if (!B.alive(nav)) return;
      if ($("#bkTop")) $("#bkTop").remove();
      $("#bkMain").innerHTML = B.loadFail(e, "Your books didn't load");
      return;
    }
    if (!B.alive(nav)) return;
    const counts = home.counts || {};
    if (B.railCounts) B.railCounts("books", counts);
    const link = (o) => "#/books?" + new URLSearchParams(Object.assign({ p: place, c: chip, s: sort }, o)).toString();
    const main = $("#bkMain");
    if (home.empty) {
      if ($("#bkTop")) $("#bkTop").remove();
      main.innerHTML = B.emptyPage("book", "No books on Glowfin yet",
        "Books and audiobooks show up here within 10 minutes of arriving.",
        (home.requests && !B.me.kids ? '<a class="btn white" href="#/requests?tab=books">Ask for a book</a>' : "") + '<a class="btn" href="#/home">Go to Home</a>',
        `Put them in Tower's ${(home.folders && Object.values(home.folders).flat().join(", ")) || "Media/Books and Audiobooks folders"}.`);
      return;
    }
    if (place === "home") {
      const rows = B.booksForYou(home.rows);
      main.innerHTML = rows.map((r) => B.row(r.title, r.tiles.map((t) => card(t)))).join("") +
        (home.requests && !B.me.kids ? '<div style="padding-top:8px"><a class="btn" href="#/requests?tab=books">' + B.I("plus") + " Ask for a book</a></div>" : "");
      const all = {};
      rows.forEach((r) => r.tiles.forEach((t) => { all[t.id] = t; }));
      wireBooksTop(all, rows[0] && rows[0].tiles[0]);
      B.startOn($("#bkMain .poster"));
      return;
    }
    if (place === "series") {
      const list = await B.cached("books-series", 60000, async () => (await api("GET", "series")).series || []).catch((e) => { if (B.alive(nav)) main.innerHTML = B.loadFail(e, "Your series didn't load"); });
      if (!list) return;
      if (!B.alive(nav)) return;
      const g = group != null ? list.find((x) => x.name === group) : null;
      if (g) {
        main.innerHTML = `<a class="btn small" href="${link({ g: "" }).replace(/&?g=/, "")}">${B.I("left")} Series</a><div class="h1">${esc(g.name)}</div><p class="sub">${esc(g.line || "")}</p>${grid(g.titles)}`;
        return;
      }
      main.innerHTML = list.length ? `<div class="bk-grid">${list.map((x) => card({ id: x.name, name: x.name, cover: x.cover, line: x.line, kind: x.kind }, link({ g: x.name }))).join("")}</div>` : `<p class="sub">Books in a series show up here.</p>`;
      return;
    }
    const lib = await B.cached("books-lib", 15000, () => api("GET", "library")).catch((e) => { if (B.alive(nav)) main.innerHTML = B.loadFail(e, "Your books didn't load"); });
    if (!lib) return;
    if (!B.alive(nav)) return;
    let tiles = (lib.titles || []).filter((t) => (place === "want" ? t.want : t.kind === place));
    if (place === "want") tiles = tiles.concat(lib.asked || []);
    // Manga: Keep reading and New chapters sit above the grid
    const mangaRows = place === "manga" && chip === "all"
      ? [["Keep reading", tiles.filter((t) => t.status === "reading" || (t.status !== "done" && t.lastAt)).sort((a, b) => (b.lastAt || 0) - (a.lastAt || 0))],
        ["New chapters", tiles.filter((t) => t.newCount > 0).sort((a, b) => b.added - a.added)]].filter(([, l]) => l.length).map(([n, l]) => B.row(n, l.slice(0, 30).map((t) => card(t)))).join("")
      : "";
    if (place === "manga" && !tiles.length) {
      main.innerHTML = B.emptyPage("book", "No manga on Glowfin yet", "Manga you ask for shows up here within 10 minutes of arriving.",
        (home.requests && !B.me.kids ? '<a class="btn white" href="#/requests?tab=manga">Ask for manga</a>' : "") + '<a class="btn" href="#/books">Go to Books</a>',
        "Angler puts it in Tower's Media/Manga folder, one folder per series.");
      return;
    }
    if (chip !== "all") tiles = tiles.filter((t) => t.status === chip);
    const by = {
      added: (a, b) => b.added - a.added,
      name: (a, b) => sortName(a.name).localeCompare(sortName(b.name)),
      author: (a, b) => sortName(a.author).localeCompare(sortName(b.author)) || (a.seriesIndex || 0) - (b.seriesIndex || 0),
      read: (a, b) => (b.lastAt || 0) - (a.lastAt || 0),
    }[sort] || ((a, b) => b.added - a.added);
    tiles.sort(by);
    main.innerHTML = `<div class="row bk-chips">${CHIPS.map(([k, l]) => `<a class="chip ${k === chip ? "on" : ""}" style="--accent:${LIME}" href="${link({ c: k })}">${l}</a>`).join("")}
        <select class="field" id="bkSort" aria-label="Sort by">${SORTS.map(([k, l]) => `<option value="${k}" ${k === sort ? "selected" : ""}>${l}</option>`).join("")}</select></div>
      ${mangaRows}${mangaRows ? '<h3 class="bk-all">All manga</h3>' : ""}${grid(tiles) || `<p class="sub">${place === "want" ? "Nothing on your list yet. Press My List on any book's page." : chip === "reading" ? "Nothing in progress. A book you start shows up here." : chip === "done" ? "Nothing finished yet." : "Nothing here."}</p>`}`;
    $("#bkSort").onchange = (e) => B.go(link({ s: e.target.value }));
  });

  // The top area on For you: what the book you're on is, and two lines about it (never its cover: Ben 2026-12-14). It waits a moment
  // after you stop moving, so passing along a row stays smooth.
  function wireBooksTop(byId, first) {
    const top = $("#bkTop");
    if (!top) return;
    let timer, shown = null;
    const show = (t) => {
      if (!t || t === shown) return;
      shown = t;
      // Glowfin new look (part 3): the name, the facts line, then the small aqua tag (how far you are), like Home
      $(".info", top).innerHTML = `<h1>${esc(t.name)}</h1><p>${esc(topLine(t))}</p>${t.about ? `<p class="bk-about">${esc(t.about)}</p>` : ""}<span class="mtop-kick">${esc(kickOf(t))}</span>${t.status === "reading" && t.progress > 0.005 ? B.readLine(`${Math.round(t.progress * 100)}% ${t.kind === "audiobook" ? "listened" : "read"}`, t.progress) : ""}`;
      top.dataset.href = t.notHere ? "#/requests?tab=books" : "#/book/" + enc(t.id);
      B.coverGlow(t.cover ? pic(t.cover) : null);
      B.coverLight(t.cover ? pic(t.cover) : null);
      const art = $(".art", top);
      art.classList.remove("on");
      const pct = t.status === "reading" && t.progress > 0.005 ? Math.round(t.progress * 100) : 0;
      art.innerHTML = (t.cover ? `<span class="one" style="background-image:url('${esc(pic(t.cover))}')"></span>` : "") + (pct ? `<i class="bkbar"><b style="width:${pct}%"></b></i>` : "");
      requestAnimationFrame(() => art.classList.add("on"));
    };
    const pointAt = (e) => {
      if (B.phoneTop()) return;
      const a = e.target.closest("#bkMain .poster.bk");
      if (!a) return;
      if (B.openHolds(e, a)) { clearTimeout(timer); return; } // a book is open here: the top stays on it
      const id = idOf(a);
      clearTimeout(timer);
      timer = setTimeout(() => show(byId[id]), shown ? 350 : 0);
    };
    B.page().addEventListener("mouseover", pointAt);
    B.page().addEventListener("focusin", pointAt);
    B.onLeave(() => { B.page().removeEventListener("mouseover", pointAt); B.page().removeEventListener("focusin", pointAt); });
    top.onclick = () => { if (B.phoneTop() && top.dataset.href) B.go(top.dataset.href); };
    B.wireCoverGlow();
    B.lightLeave();
    show(first);
    const rows = $("#bkMain");
    if (!B.phoneTop()) B.lockTop(top, rows);
    B.wireOpen(top, rows, (a) => { clearTimeout(timer); show(byId[idOf(a)]); }, { kind: (a) => openKind(byId[idOf(a)]) });
  }
  const idOf = (a) => decodeURIComponent((a.getAttribute("href") || "").replace(/^#\/book\//, ""));
  // New UI 4 (Ben 2026-12-21): a book, audiobook or manga opens in place (open.js): Read or Listen, My List, chapters
  const openKind = (tile) => {
    if (!tile || tile.notHere) return null;
    const audio = tile.kind === "audiobook", manga = isManga(tile);
    const listen = (t, chapter) => (chapter == null && BK.now && BK.now.t.id === t.id ? BK.resume() : BK.play(t, chapter));
    const read = (t) => { if (t.file === ".pdf") window.open(`api/books/file/${enc(t.id)}?api_key=${enc(B.me.token)}`, "_blank", "noopener"); else B.go(`#/books/read/${enc(t.id)}`); };
    // The other way you have it (ebook or audiobook) opens where you are in this one
    const swap = async (t) => {
      if (t.handoff) { await api("POST", "handoff/" + enc(t.id)); B.cache = {}; }
      if (t.other.kind === "audiobook") BK.play(await api("GET", "title/" + enc(t.other.id))); else B.go(`#/books/read/${enc(t.other.id)}`);
    };
    return {
      words: `<div class="dt-name"><div class="t">${esc(tile.name)}</div></div><div class="meta"><span>${esc(topLine(tile))}</span></div>${tile.about ? `<div class="ov">${esc(tile.about)}</div>` : ""}`,
      load: async () => { const t = await api("GET", "title/" + enc(tile.id)); api("POST", "opened/" + enc(tile.id)).catch(() => {}); return t; },
      buttons: (d) => {
        const t = d || tile, pct = Math.round(((t.place || {}).pct || tile.progress || 0) * 100), going = pct > 0 && t.status !== "done";
        const nv = manga && d ? (d.volumes || []).find((v) => v.id === d.next) : null, begun = manga && d && (d.volumes || []).some((v) => v.done || v.progress > 0);
        const main = manga ? { icon: "book", word: `${begun || tile.status === "reading" ? "Keep reading" : "Read"}${nv && nv.name !== "Read" ? " " + nv.name : ""}`, off: d && !nv ? "Nothing to open yet." : "", run: () => B.go(`#/books/pages/${enc(nv.id)}`) }
          : audio ? { icon: "ears", word: going || (t.place || {}).pos ? "Keep listening" : "Listen", left: d && d.secondsLeft && d.secondsLeft < d.seconds ? hm(d.secondsLeft) + " left" : "", pct: going ? pct : 0, run: () => listen(d) }
          : { icon: "book", word: going ? "Keep reading" : "Read", left: going ? pct + "%" : "", pct: going ? pct : 0, off: d && !d.readable ? "This kind of file can't be opened in Glowfin. EPUB and PDF can." : "", run: () => read(d) };
        const other = d && d.other;
        return [
          main,
          other ? { icon: other.kind === "audiobook" ? "ears" : "book", word: other.kind === "audiobook" ? "Listen" : "Read", run: () => swap(d) } : null,
          { icon: t.want ? "check" : "plus", word: B.listWord(t.want), run: async () => { await api("POST", "want", { id: d.id, want: !d.want }); d.want = !d.want; B.cache = {}; } },
        ].filter(Boolean);
      },
      line: audio || manga ? (d) => {
        if (manga) return (d.volumes || []).map((v, i) => ({ name: v.title || v.name, no: (String(v.name).match(/[\d.]+$/) || [i + 1])[0], on: v.id === d.next, seen: v.done, pct: !v.done && v.progress > 0.01 ? v.progress * 100 : 0, run: () => B.go(`#/books/pages/${enc(v.id)}`) }));
        const pos = (d.place || {}).pos || 0, list = d.chapters || [];
        const at = pos > 0 ? list.reduce((a, c, i) => (c.at <= pos + 0.5 ? i : a), 0) : -1;
        return list.length > 1 ? list.map((c, i) => ({ name: c.title, no: i + 1, time: c.seconds ? hm(c.seconds) : "", on: i === at, seen: i < at, run: () => listen(d, i) })) : [];
      } : null,
    };
  };
  // ---------- a book's page ----------
  B.route(/^\/book\/([^?]+)/, async (m, nav) => {
    const id = decodeURIComponent(m[1]);
    B.page().innerHTML = B.top("Books", LIME) + `<div id="bk">${B.spinner("rows")}</div>`;
    B.wireTop();
    const t = await api("GET", "title/" + enc(id));
    if (!B.alive(nav)) return;
    const audio = t.kind === "audiobook";
    if (isManga(t)) return mangaPage(t);
    const place = t.place || {};
    // Glowfin B1: the D1 title page. Cover on the right; Read / Listen (the other way you have it gets its own
    // button), Want to read, More. Under the buttons: About this book in big words, then In this series, More by
    // the author and More like this, one row after another.
    let main = null;
    if (audio) {
      main = { label: place.pos ? "Keep listening" : "Listen", icon: "ears", onClick: () => (BK.now && BK.now.t.id === t.id ? BK.resume() : BK.play(t)), note: t.secondsLeft && t.secondsLeft < t.seconds ? hm(t.secondsLeft) + " left" : "" };
    } else if (t.readable) {
      main = t.file === ".pdf"
        ? { label: "Open the PDF", icon: "book", onClick: () => window.open(`api/books/file/${enc(t.id)}?api_key=${enc(B.me.token)}`, "_blank", "noopener") }
        : { label: place.pct > 0.005 && t.status !== "done" ? "Keep reading " + Math.round(place.pct * 100) + "%" : "Read", icon: "book", href: `#/books/read/${enc(t.id)}` };
    }
    if (!main) main = { label: "Read", icon: "book", off: !t.readable && !audio ? "This kind of file can't be opened in Glowfin. EPUB and PDF can." : "Nothing to open yet" };
    const series = t.series ? [...(t.moreBy || []), ...(t.moreLike || [])].filter((x, i, all) => x.series === t.series && x.id !== t.id && all.findIndex((y) => y.id === x.id) === i) : [];
    const grid = (list) => (list.length ? `<div class="grid tp-grid">${list.map((x) => card(x)).join("")}</div>` : "");
    const strip = B.tpStrip([...(t.scores || []).map((s) => [s.site, (+s.score).toFixed(1)]), t.narrator ? ["Read by", t.narrator, true] : null]);
    const notes = [t.missing ? `<p class="sub" >Tower is missing ${t.missing} part${t.missing === 1 ? "" : "s"} of this audiobook.</p>` : "",
      audio && (t.chapters || []).length > 1 ? `${t.desc ? `<h4 style="margin:12px 0 8px">${t.chapters.length} chapters</h4>` : ""}<div class="row" style="flex-wrap:wrap;gap:8px">${t.chapters.slice(0, 80).map((c, i) => `<button class="chip" data-ch="${i}">${i + 1}. ${esc(c.title)}${c.seconds ? " · " + hm(c.seconds) : ""}</button>`).join("")}</div>` : ""].join("");
    const tp = B.titlePage({
      title: t.name,
      color: LIME,
      rows: true,
      aboutFirst: true,
      aboutName: t.desc || !(audio && (t.chapters || []).length > 1) ? "About this book" : `${t.chapters.length} chapters`,
      aboutStory: t.desc || "",
      cover: { url: t.cover ? pic(t.cover.replace("w=320", "w=640")) : "", ratio: audio ? 1 : 2 / 3 },
      info: [kindWord(t.kind), t.author, t.year || "", audio && t.seconds ? hm(t.seconds) : "", !audio && t.minutes ? "About " + hm(t.minutes * 60) + " to read" : "", t.series ? t.series + (t.seriesIndex ? " #" + t.seriesIndex : "") : ""],
      // "Listening is at the same spot" (in aqua under the buttons)
      status: t.placeLine || "",
      buttons: [
        main,
        // Idea Box 29: "Listen from here" / "Read from here" carries your place over to the other way of the book
        t.other && t.handoff ? (t.other.kind === "audiobook"
          ? { label: "Listen from here", icon: "ears", note: `Starts ${t.handoff}, where you are in the book`, onClick: async () => { await api("POST", "handoff/" + enc(t.id)); B.cache = {}; BK.play(await api("GET", "title/" + enc(t.other.id))); } }
          : { label: "Read from here", icon: "book", note: `Opens at ${t.handoff}, where you are in the audiobook`, onClick: async () => { await api("POST", "handoff/" + enc(t.id)); B.cache = {}; B.go(`#/books/read/${enc(t.other.id)}`); } })
        : t.other ? (t.other.kind === "audiobook" ? { label: "Listen", icon: "ears", onClick: async () => BK.play(await api("GET", "title/" + enc(t.other.id))) } : { label: "Read", icon: "book", href: `#/books/read/${enc(t.other.id)}` }) : null,
        { label: t.want ? "On My List" : "My List", icon: t.want ? "check" : "plus", onClick: async () => { await api("POST", "want", { id: t.id, want: !t.want }); B.cache = {}; B.render(); } },
        { label: "More", icon: "more", onClick: () => B.tpMore(t.name, [
          { label: t.status === "done" ? "Mark not finished" : "Mark finished", icon: "check", onClick: async () => { await api("POST", "mark", { id: t.id, done: t.status !== "done" }); B.cache = {}; B.render(); } },
          t.kind === "book" && t.readable && t.file === ".epub" ? { label: "Download", icon: "dl", href: `api/books/file/${enc(t.id)}?api_key=${enc(B.me.token)}` } : null,
          t.kind === "book" && t.file === ".epub" && !B.me.kids ? { label: "Send to Kindle", icon: "phone", onClick: () => kindle(t) } : null,
        ]) },
      ].filter(Boolean),
      strip,
      overviewExtra: notes ? `<div class="wrap0" style="max-width:760px;margin-top:10px">${notes}</div>` : "",
      tabs: [
        { name: "In this series", id: "tpSeries", html: grid(series) },
        { name: "More by " + (t.author || "this author"), id: "tpBy", html: grid(t.moreBy || []) },
        { name: "More like this", id: "tpLike", html: grid(t.moreLike || []) },
      ],
    });
    if (t.placeLine) { const w = $("#tpWhy"); if (w) w.classList.add("bk-place"); }
    tp.root.addEventListener("click", (e) => {
      const ch = e.target.closest("[data-ch]");
      if (ch) BK.play(t, +ch.dataset.ch);
    });
    api("POST", "opened/" + enc(t.id)).catch(() => {});
  });

  // ---------- a manga series' page ----------
  // The same D1 title page: Read (or Keep reading Chapter 12), Want to read, More. Under the buttons: About this
  // manga, then every chapter in reading order (a tick on the ones you've read), then More like this.
  function mangaPage(t) {
    const vols = t.volumes || [];
    const nv = vols.find((v) => v.id === t.next);
    const unit = t.unit === "ch" ? "chapter" : "volume";
    const main = nv
      ? { label: `${vols.some((v) => v.done || v.progress > 0) ? "Keep reading" : "Read"} ${nv.name === "Read" ? "" : nv.name}`.trim(), icon: "book", href: `#/books/pages/${enc(nv.id)}` }
      : { label: "Read", icon: "book", off: "Nothing to open yet" };
    const strip = B.tpStrip((t.scores || []).map((s) => [s.site, (+s.score).toFixed(1)]));
    const grid = (list) => (list.length ? `<div class="grid tp-grid">${list.map((x) => card(x)).join("")}</div>` : "");
    const many = vols.length > 60;
    const chapter = (v) => `<a class="bk-ch ${v.done ? "done" : ""} ${v.id === t.next ? "next" : ""}" href="#/books/pages/${enc(v.id)}" data-vol="${esc(v.id)}" title="${esc([v.name, v.title, v.source ? (v.official ? "Official · " : "") + v.source : ""].filter(Boolean).join(" · "))}">
      <b>${esc(v.name === "Read" ? "Read" : v.name.replace(/^(Chapter|Volume) /, many ? "" : "$1 "))}</b>${!many && v.title ? `<small>${esc(v.title)}</small>` : ""}${v.new ? '<span class="tag">NEW</span>' : ""}${v.done ? B.I("check") : ""}${!v.done && v.progress > 0.01 ? `<span class="bk-bar"><i style="width:${Math.max(4, v.progress * 100)}%"></i></span>` : ""}</a>`;
    const left = vols.filter((v) => !v.done).length;
    const chaptersHtml = `<p class="dim wrap0" style="margin-bottom:10px">${vols.length} ${unit}${vols.length === 1 ? "" : "s"}${t.totalChapters > vols.length && t.unit === "ch" ? " of " + t.totalChapters : ""}${left && left < vols.length ? " · " + left + " left" : ""} · ${B.touchScreen() ? "hold" : "right-click"} one to mark it read</p>
      <div class="bk-chs ${many ? "many" : ""}">${vols.map(chapter).join("")}</div>`;
    const markAll = async (done) => { await api("POST", "mark", { id: t.id, done }); B.cache = {}; B.render(); };
    const tp = B.titlePage({
      title: t.name,
      color: LIME,
      rows: true,
      aboutFirst: true,
      aboutName: "About this manga",
      aboutStory: t.desc || "",
      cover: { url: t.cover ? pic(t.cover.replace("w=320", "w=640")) : "", ratio: 2 / 3 },
      info: ["Manga", t.author, t.year || "", t.pubStatus || "", t.line || ""],
      buttons: [
        main,
        { label: t.want ? "On My List" : "My List", icon: t.want ? "check" : "plus", onClick: async () => { await api("POST", "want", { id: t.id, want: !t.want }); B.cache = {}; B.render(); } },
        { label: "More", icon: "more", onClick: () => B.tpMore(t.name, [
          { label: "Mark every " + unit + " read", icon: "check", onClick: () => markAll(true) },
          { label: "Mark every " + unit + " not read", icon: "x", onClick: () => markAll(false) },
        ]) },
      ].filter(Boolean),
      strip,
      tabs: [
        { name: t.unit === "ch" ? "Chapters" : "Volumes", id: "tpSeries", html: chaptersHtml },
        { name: "More like this", id: "tpLike", html: grid((t.moreLike || []).concat(t.moreBy || [])) },
      ],
    });
    // Right-click (or hold, on a touch screen) a chapter: mark it read, on its own or with every one before it
    const mark = async (body) => { try { await api("POST", "mark", body); B.cache = {}; B.render(); } catch (e) { B.toast(B.say(e)); } };
    const markMenu = (el) => {
      const i = vols.findIndex((x) => x.id === el.dataset.vol), v = vols[i];
      if (!v) return;
      const p = B.side(`<h3>${esc(v.name === "Read" ? t.name : v.name)}</h3><p class="dim">${esc(v.name === "Read" ? "" : t.name)}</p>`
        + (v.done ? '<button class="opt" data-m="un">Mark not read</button>' : `<button class="opt" data-m="one">Mark read</button>${i > 0 ? `<button class="opt" data-m="before">Mark read, with every ${unit} before it</button>` : ""}`));
      p.addEventListener("click", (e) => {
        const o = e.target.closest("[data-m]");
        if (!o) return;
        B.closeAll();
        mark({ id: v.id, done: o.dataset.m !== "un", before: o.dataset.m === "before" });
      });
    };
    let holdT = null, held = false;
    tp.root.addEventListener("contextmenu", (e) => {
      const v = e.target.closest("[data-vol]");
      if (!v) return;
      e.preventDefault();
      clearTimeout(holdT);
      if (!held) markMenu(v);
    });
    tp.root.addEventListener("touchstart", (e) => { // an iPhone never sends a right-click for a hold
      const v = e.target.closest("[data-vol]");
      clearTimeout(holdT);
      held = false;
      if (v) holdT = setTimeout(() => { held = true; markMenu(v); }, 550);
    }, { passive: true });
    ["touchmove", "touchend"].forEach((n) => tp.root.addEventListener(n, () => clearTimeout(holdT), { passive: true }));
    tp.root.addEventListener("click", (e) => { if (held && e.target.closest("[data-vol]")) { e.preventDefault(); held = false; } }, true);
    const cur = tp.root.querySelector(".bk-ch.next");
    if (cur && many) { const box = cur.parentElement; box.scrollTop = Math.max(0, cur.offsetTop - box.offsetTop - 80); }
    api("POST", "opened/" + enc(t.id)).catch(() => {});
  }

  // ---------- the manga page reader ----------
  // One page (the default), two pages side by side, or one long scroll, remembered for each series. Right to left
  // for manga unless you switch it. Tower shrinks every page to this screen's size and gets the next three ready,
  // and the browser loads those three ahead too, so a page turn never waits.
  const PAGE_MODES = [["page", "One page"], ["spread", "Two pages"], ["scroll", "Long scroll"]];
  B.route(/^\/books\/pages\/([^?]+)/, async (m, nav) => {
    const id = decodeURIComponent(m[1]);
    if (B.me.kids) return B.go("#/books");
    B.page().innerHTML = `<div class="bk-pages" id="bkp" tabindex="0">${B.spinner()}</div>`;
    let v;
    try {
      v = await api("GET", "vol/" + enc(id));
    } catch (e) {
      if (!B.alive(nav)) return;
      $("#bkp").innerHTML = `<div class="center"><div><div class="h1">Couldn't open it</div><p class="sub">${esc(B.say(e))}</p><button class="btn" onclick="B.back()">Back</button></div></div>`;
      return;
    }
    if (!B.alive(nav)) return;
    const box = $("#bkp");
    const home = () => B.go("#/book/" + enc(v.title));
    if (v.pdf) {
      box.innerHTML = `<div class="center"><div><div class="h1">${esc(v.name)}</div><p class="sub">This one is a PDF.</p><a class="btn white" target="_blank" rel="noopener" href="api/books/file/${enc(id)}?api_key=${enc(B.me.token)}">Open the PDF</a> <button class="btn" onclick="B.back()">Back</button></div></div>`;
      return;
    }
    if (!v.pages) {
      box.innerHTML = `<div class="center"><div><div class="h1">Couldn't open it</div><p class="sub">It has no pages Glowfin can read.</p><button class="btn" onclick="B.back()">Back</button></div></div>`;
      return;
    }
    let mode = (v.mode && v.mode.mode) || "page";
    let rtl = ((v.mode && v.mode.dir) || (v.rtl ? "rtl" : "ltr")) === "rtl";
    let page = Math.min(Math.max(0, (v.place && v.place.page) || 0), v.pages - 1), since = Date.now(), ended = false;
    if (v.place && (v.place.pct || 0) >= 0.98) page = 0; // reading it again starts at the front
    // The page width Tower shrinks to: this screen's real pixels (half of it for two pages), no more than 1600
    const width = () => Math.round(Math.min(1600, Math.max(480, window.innerWidth * (window.devicePixelRatio || 1) * (mode === "spread" ? 0.5 : mode === "scroll" ? Math.min(1, 900 / window.innerWidth) : 1))));
    const src = (n) => `api/books/vol/${enc(id)}/p/${n}?w=${width()}&v=${v.stamp || 0}&api_key=${enc(B.me.token)}`;
    const ahead = [];
    const preload = (from) => { ahead.length = 0; for (let n = from; n < Math.min(v.pages, from + 3); n++) { const im = new Image(); im.decoding = "async"; im.src = src(n); ahead.push(im); } };
    const save = (finished) => {
      const secs = Math.round((Date.now() - since) / 1000); since = Date.now();
      return api("POST", "place/" + enc(id), { page: Math.min(page, v.pages - 1), pages: v.pages, pct: finished ? 1 : page / v.pages, seconds: Math.min(secs, 3000), finished: !!finished }).catch(() => {});
    };
    const saveMode = () => api("POST", "place/" + enc(id), { readerMode: { mode, dir: rtl ? "rtl" : "ltr" } }).catch(() => {});
    let saveT, countT;
    // Phones (2026-12-21): Back, where you are, and one View button. The four choices ran off the side and hid the page number
    const small = () => window.innerWidth <= 700;
    const where = () => {
      const name = v.name === "Read" ? v.series : v.name, at = mode === "scroll" ? "" : `${Math.min(page + 1, v.pages)} of ${v.pages}`;
      return small() ? [name, at].filter(Boolean).join(" · ") : [v.series, v.name === "Read" ? "" : v.name, v.chapterName, at ? "page " + at : ""].filter(Boolean).join(" · ");
    };
    const dirWord = () => (rtl ? "Right to left" : "Left to right");
    const bar = () => `<div class="bk-pbar"><button class="btn small" data-back>${B.I("left")} Back</button><span>${esc(where())}</span>
        ${small() ? '<button class="btn small" data-view>View</button>' : PAGE_MODES.map(([k, l]) => `<button class="chip ${k === mode ? "on" : ""}" data-mode="${k}">${l}</button>`).join("") + (mode === "scroll" ? "" : `<button class="chip" data-dir>${dirWord()}</button>`)}</div>`;
    const setMode = (k) => { mode = k; if (mode === "scroll") rtl = false; saveMode(); draw(); };
    const flip = () => { rtl = !rtl; saveMode(); draw(); };
    const viewMenu = () => {
      const p = B.side(`<h3>View</h3><p class="dim">For ${esc(v.series || v.name)}</p>`
        + PAGE_MODES.map(([k, l]) => `<button class="opt" data-vm="${k}"><span>${l}</span>${k === mode ? B.I("check") : ""}</button>`).join("")
        + (mode === "scroll" ? "" : `<button class="opt" data-vd>${rtl ? "Read left to right" : "Read right to left"}</button>`));
      p.addEventListener("click", (e) => {
        const k = e.target.closest("[data-vm]"), d = e.target.closest("[data-vd]");
        if (!k && !d) return;
        B.closeAll();
        if (k) setMode(k.dataset.vm); else flip();
      });
    };
    const endCard = () => {
      ended = true;
      save(true);
      clearInterval(countT);
      let left = 5;
      const word = v.unit === "vol" ? "VOLUME" : "CHAPTER";
      box.innerHTML = `<div class="center"><div>${v.next ? `<div class="kick" style="color:${LIME}">NEXT ${word}</div><div class="h1">${esc(v.next.name)}</div><a class="btn white" id="bkNext" href="#/books/pages/${enc(v.next.id)}">Read it (<span id="bkLeft">${left}</span>)</a> <button class="btn" data-stay>Not now</button>` : `<div class="h1">You're all caught up</div><p class="sub">That was the last ${word.toLowerCase()} of ${esc(v.series)} on Glowfin.</p>`} <button class="btn" data-back>Back to the series</button></div></div>`;
      if (v.next) {
        const a = $("#bkNext"); if (a) a.focus();
        countT = setInterval(() => {
          left--;
          const el = $("#bkLeft");
          if (!el) return clearInterval(countT);
          el.textContent = left;
          if (left <= 0) { clearInterval(countT); B.go("#/books/pages/" + enc(v.next.id), { replace: true }); }
        }, 1000);
      }
    };
    const draw = () => {
      clearInterval(countT);
      if (page >= v.pages) return endCard();
      ended = false;
      if (mode === "scroll") {
        box.innerHTML = bar() + `<div class="bk-strip">${Array.from({ length: v.pages }, (_, n) => `<img ${n > page + 2 ? 'loading="lazy"' : ""} decoding="async" src="${src(n)}" alt="Page ${n + 1}" data-n="${n}">`).join("")}<button class="btn white" style="margin:30px auto;display:block" data-end>${v.next ? "Next " + (v.unit === "vol" ? "volume" : "chapter") : "Done"}</button></div>`;
        const img = box.querySelector(`[data-n="${page}"]`);
        if (img && page > 0) img.scrollIntoView();
        return;
      }
      const two = mode === "spread" && page > 0 && page + 1 < v.pages;
      const shown = two ? [page, page + 1] : [page];
      box.innerHTML = `<div class="bk-spread ${rtl ? "rtl" : ""}">${shown.map((n) => `<img src="${src(n)}" alt="Page ${n + 1}" decoding="async">`).join("")}</div>` + bar();
      preload(page + shown.length);
      clearTimeout(saveT); saveT = setTimeout(() => save(false), 1500);
    };
    const step = (d) => {
      if (ended) { if (d < 0) { page = v.pages - 1; draw(); } return; }
      const two = mode === "spread" && page > 0;
      page = Math.max(0, Math.min(v.pages, page + d * (two ? 2 : 1)));
      if (mode === "spread" && page > 0 && page < v.pages && page % 2 === 0) page--; // pairs stay 1-2, 3-4 after the cover
      draw();
    };
    box.onclick = (e) => {
      if (e.target.closest("[data-back]")) return home();
      if (e.target.closest("[data-stay]")) { clearInterval(countT); const a = $("#bkNext"); if (a) a.textContent = "Read it"; e.target.closest("[data-stay]").remove(); return; }
      if (e.target.closest("[data-end]")) { page = v.pages; return draw(); }
      if (e.target.closest("[data-view]")) return viewMenu();
      const mb = e.target.closest("[data-mode]");
      if (mb) return setMode(mb.dataset.mode);
      if (e.target.closest("[data-dir]")) return flip();
      if (mode === "scroll" || ended || e.target.closest("a,button")) return;
      const left = e.clientX < window.innerWidth / 2;
      step(left === rtl ? 1 : -1);
    };
    // A swipe turns the page too
    let sx = null, sy = 0;
    box.addEventListener("touchstart", (e) => { sx = e.touches.length === 1 ? e.touches[0].clientX : null; sy = e.touches[0].clientY; }, { passive: true });
    box.addEventListener("touchend", (e) => {
      if (sx == null || mode === "scroll" || ended || (window.visualViewport && visualViewport.scale > 1.05)) return;
      const dx = e.changedTouches[0].clientX - sx, dy = e.changedTouches[0].clientY - sy;
      sx = null;
      if (Math.abs(dx) > 45 && Math.abs(dx) > Math.abs(dy) * 1.5) step((dx < 0) === rtl ? -1 : 1);
    }, { passive: true });
    const keys = (e) => {
      if ($(".side")) return;
      if (e.key === "Escape") { e.preventDefault(); return home(); }
      if (mode === "scroll" && !ended) return;
      if (e.key === "ArrowRight") step(rtl ? -1 : 1);
      else if (e.key === "ArrowLeft") step(rtl ? 1 : -1);
      else if (e.key === " " || e.key === "PageDown") { if (ended && v.next) return; step(1); }
      else if (e.key === "PageUp") step(-1);
      else return;
      e.preventDefault();
    };
    document.addEventListener("keydown", keys);
    // Long scroll: the page you're on is the first one still showing; the bottom of the strip is the end
    const watch = setInterval(() => {
      if (mode !== "scroll" || ended) return;
      const imgs = $$("img[data-n]", box);
      const top = imgs.find((im) => im.getBoundingClientRect().bottom > 80);
      if (top && +top.dataset.n !== page) { page = +top.dataset.n; save(false); }
      const last = imgs[imgs.length - 1];
      // Saved as finished once (it was saved again every 2 seconds while the end showed)
      if (last && last.complete && last.getBoundingClientRect().bottom < window.innerHeight * 0.6) { if (!stripDone) { stripDone = true; save(true); } }
      else stripDone = false;
    }, 2000);
    let stripDone = false;
    B.onLeave(() => { clearInterval(watch); clearInterval(countT); clearTimeout(saveT); document.removeEventListener("keydown", keys); if (!ended && page < v.pages) save(false); B.cache = {}; });
    draw();
    box.focus({ preventScroll: true });
    api("POST", "opened/" + enc(v.title)).catch(() => {});
  });

  // ---------- the ebook reader (full page) ----------
  B.route(/^\/books\/read\/([^?]+)/, async (m, nav) => {
    const id = decodeURIComponent(m[1]);
    if (B.music) B.music.stop();
    B.page().innerHTML = `<div id="bkReader" style="position:fixed;inset:0;z-index:90"></div>`;
    document.body.classList.add("reading");
    const r = window.BookReader.open($("#bkReader"), {
      id, token: B.me.token, tv: false, base: "",
      onClose: () => B.back(),
      onPick: (pick) => B.go("#/book/" + enc(pick)),
    });
    const keys = (e) => { if (e.key === "Escape" && !r.back()) r.close(); };
    document.addEventListener("keydown", keys);
    B.onLeave(() => { document.removeEventListener("keydown", keys); document.body.classList.remove("reading"); r.stopAloud(); r.leave(); B.cache = {}; });
  });

  // ---------- Send to Kindle (2026-11-21): Tower emails the EPUB to your Kindle's address. EPUB only. ----------
  async function kindle(t) {
    const d = await api("GET", "kindle").catch((e) => ({ err: B.say(e) }));
    B.closeAll();
    B.shade(() => B.closeAll());
    const m = document.createElement("form");
    m.className = "modal";
    const mail = d.mail;
    m.innerHTML = `<h3>Send to Kindle</h3>
      <p>Tower emails "${esc(t.name)}" to your Kindle. It shows up there in a few minutes.</p>
      ${d.err ? `<p class="dim">${esc(d.err)}</p>` : ""}
      <input class="field" name="address" type="email" maxlength="120" autocomplete="off" placeholder="Your Kindle's address, like name@kindle.com" value="${esc(d.address || "")}">
      <p class="dim" style="font-size:13px">Find it on Amazon under Manage Your Content and Devices, Preferences, Personal Document Settings.${d.ready ? "" : " Ben still has to give Tower an email account to send from."}</p>
      ${mail ? `<details style="margin:10px 0"${d.ready ? "" : " open"}><summary>Tower's email account (only you see this)</summary>
        <p class="dim" style="font-size:13px">For Gmail: server smtp.gmail.com, port 587, your Gmail address, and an "app password" (not your normal password). Then add that Gmail address to Amazon's "Approved Personal Document E-mail List" on the same Amazon page.</p>
        <input class="field" name="host" type="text" placeholder="Mail server, like smtp.gmail.com" value="${esc(mail.host)}" style="margin-top:6px">
        <input class="field" name="port" type="number" placeholder="Port (587)" value="${esc(mail.port || 587)}" style="margin-top:6px">
        <input class="field" name="user" type="email" placeholder="The email address Tower sends from" value="${esc(mail.user)}" style="margin-top:6px">
        <input class="field" name="password" type="password" autocomplete="new-password" placeholder="${mail.set ? "Password saved. Type a new one to change it" : "App password"}" style="margin-top:6px">
        <div class="acts"><button class="btn small" type="button" data-mail>Save email account</button></div></details>` : ""}
      <div class="acts"><button class="btn white" type="submit">Send</button><button class="btn" type="button" data-x>Cancel</button></div>`;
    m.onclick = async (e) => {
      if (e.target.closest("[data-x]")) return B.closeAll();
      if (e.target.closest("[data-mail]")) {
        const f = m.elements;
        try {
          await api("POST", "kindle/mail", { host: f.host.value.trim(), port: +f.port.value || 587, user: f.user.value.trim(), password: f.password.value });
          B.toast("Saved Tower's email account.");
        } catch (err) { B.toast(B.say(err)); }
      }
    };
    m.onsubmit = async (e) => {
      e.preventDefault();
      const address = m.elements.address.value.trim();
      if (!address) return B.toast("Type your Kindle's address first.");
      try {
        await api("POST", "kindle", { address });
        B.closeAll();
        B.toast("Sending to your Kindle…");
        const j = await api("POST", "kindle/" + enc(t.id));
        B.toast(j.words || "Sent.");
      } catch (err) { B.toast(B.say(err)); }
    };
    document.body.appendChild(m);
    m.elements.address.focus();
  }

  // ---------- audiobooks: a bar along the bottom of every page ----------
  const audio = new Audio();
  audio.preload = "auto";
  const BK = (B.books = { now: null, file: 0, listened: 0 });
  let bar, lastSave = 0;
  BK.play = (t, chapter) => {
    if (B.music) B.music.stop();
    const files = t.fileSeconds && t.fileSeconds.length ? t.fileSeconds : [t.seconds || 0];
    const starts = files.reduce((a, s, i) => (a.push(i ? a[i - 1] + files[i - 1] : 0), a), []);
    BK.now = { t, starts, chapters: t.chapters || [] };
    const p = t.place || {};
    let file = 0, at = 0;
    if (chapter != null && BK.now.chapters[chapter]) { file = BK.now.chapters[chapter].file || 0; at = BK.now.chapters[chapter].start || 0; }
    else if (p.pos) { file = Math.min(p.file || 0, files.length - 1); at = Math.max(0, (p.cpos != null ? p.cpos : p.pos - starts[file]) - 3); }
    rate = +(load("benflix.bk.speed." + t.id) || 1);
    BK.load(file, at);
    draw();
  };
  const load = (k) => { try { return localStorage.getItem(k); } catch (e) { return null; } };
  // Skip the pauses (2026-11-21): while the book is quiet for over half a second it runs fast, then drops back
  // to your speed the moment the voice returns. Off until switched on; the listening part starts on that click.
  let rate = 1, skipOn = load("benflix.bk.skip") === "1", ear = null, quietSince = 0, skipT = null;
  function skipPauses(on) {
    skipOn = on;
    try { localStorage.setItem("benflix.bk.skip", on ? "1" : "0"); } catch (e) {}
    clearInterval(skipT);
    skipT = null;
    audio.playbackRate = rate;
    if (!on) return true;
    try {
      if (!ear) {
        const Ctx = window.AudioContext || window.webkitAudioContext;
        const ctx = new Ctx();
        const src = ctx.createMediaElementSource(audio);
        const an = ctx.createAnalyser();
        an.fftSize = 1024;
        src.connect(an);
        src.connect(ctx.destination);
        ear = { ctx, an, buf: new Uint8Array(an.fftSize) };
      }
      if (ear.ctx.state === "suspended") ear.ctx.resume();
    } catch (e) { skipOn = false; return false; }
    skipT = setInterval(() => {
      if (audio.paused || !BK.now) { quietSince = 0; return; }
      ear.an.getByteTimeDomainData(ear.buf);
      let peak = 0;
      for (let i = 0; i < ear.buf.length; i += 4) peak = Math.max(peak, Math.abs(ear.buf[i] - 128));
      const now = Date.now();
      if (peak > 3) { quietSince = 0; if (audio.playbackRate !== rate) audio.playbackRate = rate; }
      else if (!quietSince) quietSince = now;
      else if (now - quietSince > 500 && audio.playbackRate === rate) audio.playbackRate = Math.min(4, Math.max(3, rate * 2));
    }, 60);
    return true;
  }
  BK.load = (file, at) => {
    BK.file = file;
    lastAt = at || 0;
    audio.src = `api/books/file/${enc(BK.now.t.id)}/${file}?api_key=${enc(B.me.token)}`;
    // Check 2026-12-01: a new file puts the browser's speed back to 1x, so books in many parts lost your speed
    // at every new part. The speed is set again on each part.
    audio.defaultPlaybackRate = rate;
    audio.playbackRate = rate;
    audio.addEventListener("loadedmetadata", function once() { audio.removeEventListener("loadedmetadata", once); if (at) audio.currentTime = at; }, { once: true });
    audio.play().catch(() => {});
  };
  const pos = () => (BK.now ? (BK.now.starts[BK.file] || 0) + (audio.currentTime || 0) : 0);
  const chapterAt = (p) => { const c = BK.now.chapters; let i = 0; c.forEach((x, j) => { if ((x.at || 0) <= p + 0.5) i = j; }); return i; };
  BK.save = (finished) => {
    if (!BK.now || !B.me) return;
    const p = pos();
    const body = { pos: p, file: BK.file, cpos: audio.currentTime || 0, chapter: chapterAt(p), pct: BK.now.t.seconds ? Math.min(1, p / BK.now.t.seconds) : 0, seconds: Math.round(BK.listened), finished: !!finished };
    BK.listened = 0; lastSave = Date.now();
    api("POST", "place/" + enc(BK.now.t.id), body).catch(() => {});
  };
  // Media keys, headphones and a phone's lock screen work the audiobook (they still worked the music): next and
  // back move a chapter, and music gets them back when the book is closed
  BK.keys = (on) => {
    if (!B.videoKeys || !("mediaSession" in navigator)) return;
    const seek = (name, fn) => { try { navigator.mediaSession.setActionHandler(name, fn); } catch (e) {} };
    if (!on) { seek("seekbackward", null); seek("seekforward", null); return B.videoKeys(null); }
    const t = BK.now.t;
    const hop = (d) => () => {
      const c = BK.now ? BK.now.chapters : [];
      if (c.length < 2) return BK.seek(d * 30);
      const i = chapterAt(pos());
      // Back goes to the start of this chapter first, like a CD player
      const to = d < 0 && pos() - (c[i].at || 0) > 5 ? i : Math.min(c.length - 1, Math.max(0, i + d));
      BK.seek((c[to].at || 0) - pos());
    };
    B.videoKeys(audio, { title: t.name, artist: t.author || "", art: t.cover ? pic(t.cover) : "", next: hop(1), prev: hop(-1) });
    seek("seekbackward", () => BK.seek(-15));
    seek("seekforward", () => BK.seek(30));
  };
  BK.stop = () => { if (!BK.now) return; BK.save(); audio.pause(); BK.now = null; BK.keys(false); draw(); };
  BK.seek = (d) => {
    if (!BK.now) return;
    const target = Math.max(0, pos() + d);
    let f = 0; BK.now.starts.forEach((s, i) => { if (s <= target) f = i; });
    if (f === BK.file) audio.currentTime = target - BK.now.starts[f]; else BK.load(f, target - BK.now.starts[f]);
  };
  audio.addEventListener("ended", () => {
    if (!BK.now) return;
    if (BK.file + 1 < BK.now.starts.length) BK.load(BK.file + 1, 0);
    else { BK.save(true); BK.now = null; BK.keys(false); draw(); }
  });
  audio.addEventListener("play", () => {
    if (B.music && B.music.audio && !B.music.audio.paused) B.music.audio.pause();
    if (BK.now) BK.keys(true);
    // Skip the pauses stays on between visits; its listening part can only start once something plays
    if (skipOn && !skipT) skipPauses(true);
    if (ear && ear.ctx.state === "suspended") ear.ctx.resume().catch(() => {});
    draw();
  });
  audio.addEventListener("pause", () => { BK.save(); draw(); });
  // Check 2026-12-01: a part that wouldn't load (Tower busy, Wi-Fi blip) left the bar stuck; the same spot is
  // tried again twice by itself, and Play tries again after that
  let lastAt = 0, errTries = 0;
  audio.addEventListener("timeupdate", () => { if (audio.currentTime) lastAt = audio.currentTime; });
  audio.addEventListener("playing", () => { errTries = 0; });
  audio.addEventListener("error", () => {
    if (!BK.now || !audio.getAttribute("src")) return;
    if (errTries < 2) {
      errTries++;
      const at = lastAt;
      setTimeout(() => { if (BK.now) BK.load(BK.file, at); }, 2000 * errTries);
    } else B.toast("Couldn't play this part of the book. Tower may be busy; press play to try again.");
  });
  const resume = () => {
    if (audio.error && BK.now) { errTries = 0; BK.load(BK.file, lastAt); } else audio.play().catch(() => {});
  };
  BK.resume = resume;
  setInterval(() => {
    if (!BK.now) return;
    if (!audio.paused) BK.listened += 1;
    if (!audio.paused && Date.now() - lastSave > 15000) BK.save();
    if (sleepAt && Date.now() >= sleepAt && !audio.paused) { sleepAt = 0; fade(); }
    draw(true);
  }, 1000);
  let sleepAt = 0;
  const fade = () => {
    // Fades from your own volume and puts it back after (it used to come back at full volume)
    const v0 = audio.volume;
    let v = v0;
    const t = setInterval(() => { v -= 0.05 * v0; audio.volume = Math.max(0, v); if (v <= 0) { clearInterval(t); audio.pause(); audio.volume = v0; } }, 500);
  };
  // Music starting (or a movie) stops the audiobook
  document.addEventListener("play", (e) => { if (e.target !== audio && BK.now && !audio.paused && e.target.tagName) audio.pause(); }, true);

  function draw(tick) {
    if (!bar) {
      bar = document.createElement("div");
      bar.className = "mbar bk-mbar hidden";
      bar.innerHTML = `<button class="mbar-open" data-open title="Open the book"><span class="mbar-cover"></span><span class="mbar-words"><b></b><small></small></span></button>
        <div class="mbar-ctl"><button class="circle" data-a="b15" title="Back 15 seconds">${I("b15")}</button><button class="circle white" data-a="toggle" title="Play or pause"></button><button class="circle" data-a="f30" title="Ahead 30 seconds">${I("f30")}</button>
        <select class="field bk-speed" title="Speed">${[0.75, 1, 1.25, 1.5, 1.75, 2, 2.5, 3].map((s) => `<option value="${s}">${s}x</option>`).join("")}</select>
        <button class="circle" data-a="skip" title="Skip the pauses">${I("skip")}</button><button class="circle" data-a="sleep" title="Sleep timer">${I("moon")}</button><button class="circle" data-a="chapters" title="Chapters">${I("chapters")}</button>${B.volume("", "circle")}<button class="circle" data-a="stop" title="Stop">${B.I("x")}</button></div>
        <div class="mbar-line"><i></i></div>`;
      bar.addEventListener("click", (e) => {
        const a = e.target.closest("[data-a]");
        if (a) {
          e.stopPropagation();
          const k = a.dataset.a;
          if (k === "toggle") audio.paused ? resume() : audio.pause();
          else if (k === "b15") BK.seek(-15);
          else if (k === "f30") BK.seek(30);
          else if (k === "stop") BK.stop();
          else if (k === "skip") {
            const ok = skipPauses(!skipOn);
            a.classList.toggle("on", skipOn);
            B.toast(!ok ? "This browser can't skip pauses." : skipOn ? "Skipping the pauses" : "Pauses back to normal");
          }
          else if (k === "sleep") {
            // Each press moves to the next choice: 15, 30, 45, 60 minutes, then off
            const left = sleepAt ? Math.ceil((sleepAt - Date.now()) / 60000) : 0;
            const next = [15, 30, 45, 60].find((x) => x > left + 1) || 0;
            sleepAt = next ? Date.now() + next * 60000 : 0;
            a.classList.toggle("on", !!sleepAt);
            B.toast(sleepAt ? `Sleep timer: ${next} minutes` : "Sleep timer off");
          } else if (k === "chapters") chapterList(a);
          return;
        }
        if (e.target.closest("[data-open]") && BK.now) B.go("#/book/" + enc(BK.now.t.id));
      });
      $(".bk-speed", bar).onchange = (e) => { rate = +e.target.value; audio.defaultPlaybackRate = rate; audio.playbackRate = rate; try { localStorage.setItem("benflix.bk.speed." + BK.now.t.id, e.target.value); } catch (x) {} };
      document.body.appendChild(bar);
      B.wireVolume($(".volw", bar), audio, "bookVolume");
    }
    const on = !!BK.now;
    bar.classList.toggle("hidden", !on);
    document.body.classList.toggle("has-bkbar", on);
    if (!on) return;
    const t = BK.now.t, p = pos();
    if (!tick) {
      $(".mbar-cover", bar).style.backgroundImage = t.cover ? `url('${pic(t.cover)}')` : "";
      $(".bk-speed", bar).value = String(rate || 1);
      $('[data-a="skip"]', bar).classList.toggle("on", skipOn);
    }
    $(".mbar-words b", bar).textContent = t.name;
    const c = BK.now.chapters[chapterAt(p)];
    $(".mbar-words small", bar).textContent = (c ? c.title + " · " : "") + clock(p) + " of " + clock(t.seconds) + (sleepAt ? " · sleep in " + Math.ceil((sleepAt - Date.now()) / 60000) + "m" : "");
    $("[data-a=toggle]", bar).innerHTML = audio.paused ? B.I("play") : B.I("pause");
    $(".mbar-line i", bar).style.width = (t.seconds ? (p / t.seconds) * 100 : 0) + "%";
  }
  // Chapters: a small list over the bar; the one you're in is lit, and picking one jumps there
  function chapterList(btn) {
    const old = $(".bk-chlist");
    if (old) { old.remove(); return; }
    if (!BK.now) return;
    // A book with no chapters gets a spot every 15 minutes, so there's a way to move through it
    let list = BK.now.chapters, len = BK.now.t.seconds || 0;
    const made = list.length < 2 && len > 1800;
    if (made) list = Array.from({ length: Math.ceil(len / 900) }, (_, i) => ({ title: clock(i * 900), at: i * 900 }));
    if (!list.length) { B.toast("This audiobook has no chapters"); return; }
    const p = pos();
    let at = 0;
    list.forEach((c, i) => { if ((c.at || 0) <= p + 0.5) at = i; });
    const box = document.createElement("div");
    box.className = "bk-chlist";
    box.innerHTML = `<b>${made ? "Jump to" : "Chapters"}</b>` + list.map((c, i) => `<button class="${i === at ? "on" : ""}" data-chi="${i}"><span>${esc(c.title || "Chapter " + (i + 1))}</span><small>${c.seconds ? hm(c.seconds) : ""}</small></button>`).join("");
    box.addEventListener("click", (e) => {
      const b = e.target.closest("[data-chi]");
      if (!b) return;
      const c = BK.now && list[+b.dataset.chi];
      if (c) BK.seek((c.at || 0) - pos());
      box.remove();
    });
    document.body.appendChild(box);
    const on = $("button.on", box); if (on) on.scrollIntoView({ block: "center" });
    setTimeout(() => document.addEventListener("click", function off(e) { if (!box.contains(e.target) && e.target !== btn) { box.remove(); document.removeEventListener("click", off); } }), 0);
  }
  window.addEventListener("beforeunload", () => { if (BK.now && !audio.paused) BK.save(); });

  // ---------- Requests > Books ----------
  // Redesign 2 (Ben 2026-11-10): Books sits on the same side list and wall as the other Requests tabs.
  // Book of the week is the first list (its cover in the line above the wall, then the NYT Fiction list).
  // ---------- Requests > Manga (Ben 2026-11-22): popular manga from AniList, genres and a page for each, like
  // Anime. Asking goes to Ben; a yes goes to Harbor, which gets it from the manga sites. Never on Kids. ----------
  // Ben 2026-12-05: MyAnimeList's score first, then AniList's ([[site, "8.6"], ...])
  const mangaScores = (c) => {
    if (!c || !c.score) return [];
    const out = [[c.scoreFrom === "mal" ? "MyAnimeList" : "AniList", (+c.score).toFixed(1)]];
    if (c.scoreFrom === "mal" && c.alScore) out.push(["AniList", (+c.alScore).toFixed(1)]);
    return out;
  };
  const mangaCard = (c) => `<a class="poster" href="#/mangaask/${enc(c.id)}" title="${esc(c.name)}">
    <div class="im" ${c.cover ? `style="background-image:url('${esc(c.cover)}')"` : ""}>${c.cover ? "" : `<div class="noart"><span class="nt">${esc(c.name)}</span></div>`}${c.here ? '<span class="newp">On Glowfin</span>' : c.asked ? '<span class="newp">Asked</span>' : ""}</div>
    <div class="cap">${esc(c.name)}<small>${esc([c.year, ...mangaScores(c).map((x) => x[1] + " " + x[0])].filter(Boolean).join(" · "))}</small></div></a>`;
  const mangaPill = (r) => ({ k: r.state === "ready" ? "ready" : r.state === "cant" || r.state === "no" ? "cant" : r.state === "waiting" ? "waiting" : "downloading", w: r.words });
  // Your own book or manga asks that aren't here yet, for the Your asks row
  const ownAsks = (r, manga) => (r.mine || []).map((x) => ({ x, pill: B.bookPill(x) })).filter(({ x, pill }) => pill.k !== "ready" && x.state !== "no").map(({ x, pill }) => ({
    id: "ask:b" + x.id, title: x.name || "", facts: [manga || "Book", x.author], cover: x.cover || "", story: "", where: B.askWhereOf(pill, x.state === "waiting"),
  }));
  B.mangaTab = async (nav) => {
    if (B.me.kids) return B.go("#/home");
    const rows = $("#rows"), input = $("#rq"), admin = B.me.admin;
    input.placeholder = "Search any manga";
    // Glowfin new look (Ben approved 2026-11-22): Manga lands straight on a row, like Anime. Rows from Tower
    // (Trending on AniList, Trending on MyAnimeList, ...), Genres pills with the picked genre's row under them, and
    // Your manga asks. The top describes the manga you point at.
    rows.innerHTML = `<div id="mfound"></div><div id="msplit">${B.spinner("rows")}</div>`;
    let d = null, req = null, genre = null, genreItems = null, t, described = false;
    const reqLine = (r, answer) => ({
      title: r.name, sub: [admin ? r.who : "", "manga"].filter(Boolean).join(" · "), cover: r.cover, pill: mangaPill(r), who: answer && admin ? r.who || "" : "",
      acts: answer ? `<button class="btn small white" data-myes="${esc(r.id)}">Yes</button><button class="btn small" data-mno="${esc(r.id)}">No</button>`
        : `${r.state === "ready" && r.title ? `<a class="btn small" href="#/book/${enc(r.title)}">Read</a>` : ""}${r.canRetry ? `<button class="btn small" data-mretry="${esc(r.id)}">Look again</button>` : ""}<button class="btn small ghost" data-mforget="${esc(r.id)}">${B.I("x")}</button>`,
    });
    const card = (c) => { B.items["mg:" + c.id] = c; return mangaCard(c).replace('<a class="poster"', `<a class="poster" data-id="mg:${c.id}"`); };
    const describe = (c) => {
      if (!c) return "";
      const tag = c.here ? ["here", "On Glowfin"] : c.asked ? ["wait", c.asked] : ["nyet", "Not on Glowfin yet"];
      const bits = ["Manga", c.year, c.status, c.chapters ? c.chapters + " chapters" : "", ...mangaScores(c).map((x) => x[0] + " " + x[1])].filter(Boolean);
      return `<div class="dt-name"><div class="t">${esc(c.name)}</div></div><div class="meta">${bits.map((x) => `<span>${esc(String(x))}</span>`).join("")}</div>
        <div class="dt-tag rqtag t-${tag[0]}">${esc(tag[1])}</div><div class="ov">${esc(c.desc || "")}</div>`;
    };
    const mineOf = (r) => (admin ? [].concat(r.mine || [], r.others || []) : r.mine || []).filter((x, i, a) => a.findIndex((y) => y.id === x.id) === i);
    const draw = () => {
      const box = $("#msplit");
      if (!box) return;
      if (!d) { box.innerHTML = B.spinner("rows"); return; }
      // An answer without the lists (Tower busy or mid-update) draws what is there instead of breaking the page
      const r = req && typeof req === "object" ? req : { mine: [], waiting: [], others: [] };
      const dRows = Array.isArray(d.rows) ? d.rows.filter((x) => x && Array.isArray(x.items)) : [], dGenres = Array.isArray(d.genres) ? d.genres : [];
      box.innerHTML = B.askWides(ownAsks(r, "Manga")) + (dRows.length ? "" : `<div class="wrap note">The manga lists aren't ready yet. Try again in a minute.</div>`)
        + dRows.map((x) => B.row(x.name, x.items.map(card))).join("")
        + `<section class="rowx"><h3>Genres</h3><div class="row" style="padding:0 var(--gutter);gap:8px;flex-wrap:wrap">${dGenres.map((x) => `<button class="chip ${x === genre ? "on" : ""}" data-mgenre="${esc(x)}">${esc(x)}</button>`).join("")}</div></section>`
        + (genre ? (genreItems ? B.row(genre, genreItems.map(card)) || `<div class="wrap empty">Nothing in ${esc(genre)} right now.</div>` : B.spinner()) : "")
        + `<section class="rowx"><h3>Your manga asks</h3><div class="row" style="padding:0 var(--gutter);gap:8px"><button class="chip" data-mlist="yours">Asked for (${mineOf(r).length})</button>${admin ? `<button class="chip" data-mlist="waiting">Waiting for you (${(r.waiting || []).length})</button>` : ""}</div></section>`;
      if (!described && dRows[0] && dRows[0].items[0]) {
        described = true;
        const own = ownAsks(r, "Manga")[0];
        B.wireDescribe((own && B.items[own.id]) || dRows[0].items[0], { describe: (c) => (c && c._ask ? B.askSay(c) : describe(c)), art: (c) => (c && (c.banner || c.cover)) || "" });
      }
    };
    const openList = (which) => {
      const r = req && typeof req === "object" ? req : { mine: [], waiting: [], others: [] }, w = which === "waiting", items = w ? r.waiting || [] : mineOf(r);
      const p = B.side(`<h3>${w ? "Waiting for you" : "Your manga asks"} (${items.length})</h3>`
        + B.rqLines(items.map((x) => reqLine(x, w)), false, w ? "Nobody is waiting on you right now." : "Nothing asked for yet. Click a cover to see the manga and ask for it."));
      p.onclick = (e) => rows.onclick(e, p, which);
    };
    const lists = async () => {
      try { req = await api("GET", "manga/requests"); } catch (e) { if (!req) B.toast(B.say(e)); }
      if (B.alive(nav) && !input.value.trim()) draw();
    };
    const search = async (text) => {
      const box = $("#mfound"), on = text.trim().length >= 2;
      $("#msplit").style.display = on ? "none" : "";
      if (!on) { box.innerHTML = ""; return draw(); }
      box.innerHTML = B.spinner();
      const res = await api("GET", "manga/search?q=" + enc(text.trim())).catch((e) => ({ items: [], error: B.say(e) }));
      if (!B.alive(nav) || input.value.trim() !== text.trim()) return;
      box.innerHTML = res.items.length ? B.row("Manga", res.items.map(mangaCard)) : `<div class="wrap empty">${esc(res.error || "Nothing found. Try the Japanese name, or fewer words.")}</div>`;
    };
    input.oninput = () => { clearTimeout(t); t = setTimeout(() => search(input.value), 450); };
    rows.onclick = async (e, panel, which) => {
      const l = e.target.closest("[data-mlist]");
      if (l) return openList(l.dataset.mlist);
      const g = e.target.closest("[data-mgenre]");
      if (g) {
        genre = g.dataset.mgenre; genreItems = null; draw();
        const r = await api("GET", "manga/genre?g=" + enc(g.dataset.mgenre)).catch(() => ({ items: [] }));
        if (B.alive(nav) && genre === g.dataset.mgenre) { genreItems = r.items; draw(); }
        return;
      }
      const b = e.target.closest("button");
      if (!b || !(b.dataset.myes || b.dataset.mno || b.dataset.mretry || b.dataset.mforget)) return;
      await B.busy(b, async () => {
        if (b.dataset.myes) await api("POST", "manga/answer", { id: b.dataset.myes, yes: true });
        if (b.dataset.mno) await api("POST", "manga/answer", { id: b.dataset.mno, yes: false });
        if (b.dataset.mretry) await api("POST", "manga/requests/" + enc(b.dataset.mretry) + "/retry");
        if (b.dataset.mforget) await api("DELETE", "manga/requests/" + enc(b.dataset.mforget));
        await lists();
        if (panel) { B.closeAll(); openList(which); }
      });
    };
    api("GET", "manga/discover").then((x) => { d = x && typeof x === "object" ? x : {}; if (B.alive(nav)) draw(); }).catch((e) => {
      if (!B.alive(nav)) return;
      const top = $("#doorTop"); if (top) top.hidden = true; // (its loading shapes used to stay for good)
      $("#msplit").innerHTML = B.loadFail(e, "The manga lists didn't load");
    });
    if (input.value.trim()) search(input.value);
    await lists();
  };
  // A manga's page in Requests: cover, the story, scores, Ask for it (or where it's at), and More like this
  B.route(/^\/mangaask\/(\d+)/, async (m, nav) => {
    if (B.me.kids) return B.go("#/home");
    B.page().innerHTML = B.top("") + B.spinner("page");
    let t;
    try { t = await api("GET", "manga/title/" + m[1]); } catch (e) { B.page().innerHTML = B.top("") + `<div class="wrap note">${esc(B.say(e))}</div>`; return; }
    if (!B.alive(nav)) return;
    const ask = t.here
      ? { label: "Read on Glowfin", icon: "book", href: `#/book/${enc(t.here)}` }
      : t.asked
        ? { label: t.asked, icon: "check", off: t.askState === "waiting" ? "Ben says yes first" : "Angler is getting it. Chapters show in Books > Manga as they arrive." }
        : { label: B.me.admin ? "Ask for it" : "Ask Ben", icon: "plus", onClick: async (e, el) => {
          await B.busy(el, async () => { const r = await api("POST", "manga/ask", { id: t.id }); B.cache = {}; setTimeout(() => B.render(), 900); return r.words || "Asked."; });
        } };
    const strip = B.tpStrip(mangaScores(t));
    B.titlePage({
      title: t.name,
      original: t.names && t.names[1] && t.names[1] !== t.name ? t.names[1] : "",
      color: LIME,
      rows: true,
      aboutFirst: true,
      aboutName: "About this manga",
      aboutStory: t.story || "",
      cover: { url: t.cover || "", ratio: 2 / 3 },
      info: ["Manga", t.author, t.year || "", t.status || "", t.chapters ? `${t.chapters} chapters` : t.volumes ? `${t.volumes} volumes` : "", (t.genres || []).join(" · ")],
      buttons: [ask],
      strip,
      tabs: [{ name: "More like this", id: "tpLike", html: (t.more || []).length ? `<div class="grid tp-grid">${t.more.map(mangaCard).join("")}</div>` : "" }],
    });
  });

  B.booksTab = async (nav) => {
    const rows = $("#rows");
    const input = $("#rq");
    const admin = B.me.admin;
    input.placeholder = "Search any book or author";
    rows.innerHTML = `<div id="bfound"></div><div id="bsplit">${B.spinner("rows")}</div>`;
    let d = null, req = null, picked = null, described = null, results = { books: [] }, t;
    const bookLists = () => {
      if (!d) return [];
      const nyt = (d.rows || []).find((r) => (r.items || []).length && /Fiction/.test(r.title) && !/Nonfiction/.test(r.title));
      const out = [];
      // Glowfin new look: "Series to finish" first, then Book of the week
      const series = (d.rows || []).find((r) => r.key === "series" && (r.items || []).length);
      if (series) out.push({ id: "series", title: series.title, items: series.items });
      if (d.hero) out.push({ id: "botw", title: "Book of the week", items: nyt ? nyt.items : d.top10 || [], ranked: true });
      if ((d.top10 || []).length) out.push({ id: "top10", title: "Top 10", items: d.top10, ranked: true });
      (d.rows || []).forEach((r) => {
        if ((r.genres || []).length) out.push({ id: "genres", title: "Genres", genres: r.genres });
        else if ((r.items || []).length && r.key !== "series") out.push({ id: r.key, title: r.title, items: r.items, ranked: r.ranked });
      });
      return out;
    };
    const reqLine = (r, answer) => ({
      title: r.name, sub: [admin ? r.who : "", r.author, (r.types || []).join(" and ")].filter(Boolean).join(" · "), cover: r.cover, pill: B.bookPill(r), who: answer && admin ? r.who || "" : "",
      acts: answer ? `<button class="btn small white" data-yes="${esc(r.id)}">Yes</button><button class="btn small" data-no="${esc(r.id)}">No</button>`
        : `${r.state === "ready" && r.title ? `<a class="btn small" href="#/book/${enc(r.title)}">Open</a>` : ""}${r.canRetry ? `<button class="btn small" data-retry="${esc(r.id)}">Look again</button>` : ""}<button class="btn small ghost" data-forget="${esc(r.id)}">${B.I("x")}</button>`,
    });
    // Glowfin new look (Ben approved 2026-11-22): Books lands straight on rows of tall covers, the cover you point at
    // standing at the top right with its colours behind. Series to finish first, then Book of the week, Top 10 and the
    // other lists, Genres pills, and Your book asks (which open in place of the rows, with a Back pill).
    const describe = (c) => {
      const tag = c.have ? "On Glowfin" : c.asked ? (B.bookPill({ state: "", words: c.asked }).w || c.asked) : c.audioOnly ? "Audiobook only" : "Click to see the book and ask for it";
      return `<h1>${esc(c.name || "")}</h1><p>${esc([c.author, c.year, c.award || c.line].filter(Boolean).join(" · "))}</p><span class="mtop-kick">${esc(tag)}</span>${c.desc ? `<p class="ov">${esc(c.desc)}</p>` : ""}`;
    };
    const card = (c, i, ranked) => {
      BQ.cards[c.key] = c;
      B.items["bk:" + c.key] = c;
      const html = BQ.card(c, false).replace('<a class="poster bk"', `<a class="poster bk" data-id="bk:${esc(c.key)}"`);
      return ranked && i < 10 ? `<div class="top10">${B.t10num(i + 1)}${html}</div>` : html;
    };
    const draw = () => {
      const box = $("#bsplit");
      if (!box) return;
      const ls = bookLists();
      const r = req || { mine: [], waiting: [], others: [], problems: [] };
      const waitIds = new Set((r.waiting || []).map((x) => x.id));
      const mine = (admin ? [].concat(r.mine || [], r.others || []) : r.mine || []).filter((x, i, a) => a.findIndex((y) => y.id === x.id) === i && !waitIds.has(x.id));
      const notes = ((admin && r.problems) || []).map((p) => `<div class="note">${esc(p)}</div>`).join("")
        + (admin && d && (d.missing || []).length ? `<div class="note">Some lists are hidden until you add the ${d.missing.join(" and ")} key on the Server page. <a href="#/server/tools/booklists">Add it</a></div>` : "");
      if (picked === "yours" || picked === "waiting") {
        const w = picked === "waiting";
        box.innerHTML = `<div class="wrap"><button class="chip" data-rqpick="">${B.I("left")} Back to books</button>${notes}<div class="rqhead"><b>${w ? "Waiting for you" : "Your book asks"}</b><span>${w ? r.waiting.length : mine.length}</span></div>`
          + B.rqLines((w ? r.waiting : mine).map((x) => reqLine(x, w)), !w, w ? "Nobody is waiting on you right now." : "Nothing asked for yet. Click a cover to see the book and ask for it.") + "</div>";
        return;
      }
      if (!d) { box.innerHTML = notes + B.spinner("rows"); return; }
      if (!ls.length) { box.innerHTML = `<div class="wrap">${notes}<p class="sub">Tower is gathering the book lists. Try again in a few minutes.</p></div>`; return; }
      const asks = [`<button class="chip" data-rqpick="yours">Asked for <b>${mine.length}</b></button>`].concat(admin ? [`<button class="chip" data-rqpick="waiting">Waiting for you <b>${(r.waiting || []).length}</b></button>`] : []);
      box.innerHTML = (notes ? `<div class="wrap">${notes}</div>` : "") + B.askWides(ownAsks(r)) + ls.map((l) => {
        if (l.genres) return B.rqPillsRow("Genres", l.genres.map((g) => `<a class="chip" href="#/bookgenre/${enc(g.slug)}?name=${enc(g.name)}">${esc(g.name)}</a>`).concat([`<a class="chip" href="#/bookgenre/all">All genres</a>`]));
        const items = (l.items || []).filter((c) => !c.have);
        return B.row(l.title, items.map((c, i) => card(c, i, l.ranked)));
      }).join("") + B.rqPillsRow("Your book asks", asks);
      if (!described) {
        described = B.wireRqCoverTop(describe, (c) => (c.cover ? outPic(c.cover) : ""));
        const first = $("#bsplit [data-id]");
        if (first) described(B.items[first.dataset.id]);
      }
    };
    const lists = async () => {
      try { req = await api("GET", "requests"); } catch (e) { if (!req) B.toast(B.say(e)); }
      if (B.alive(nav) && !input.value.trim()) draw();
    };
    const shelves = async () => {
      try { d = await api("GET", "discover"); } catch (e) { if (B.alive(nav)) $("#bsplit").innerHTML = B.loadFail(e, "The book lists didn't load"); return; }
      if (B.alive(nav)) draw();
    };
    const found = (f) => `<div class="item"><span class="bk-mini" style="${f.cover ? `background-image:url('${esc(f.cover)}')` : ""}"></span><div class="grow"><div class="t">${esc(f.name)}</div><div class="s">${esc([f.author, f.year, f.score ? "Open Library " + (+f.score).toFixed(1) : ""].filter(Boolean).join(" · "))}</div></div>
      <div class="acts">${f.have ? `<a class="btn small" href="#/book/${enc(f.have)}">Ready to read</a>` : f.asked ? B.rqPillHtml(B.bookPill({ state: "", words: f.asked })) : `<button class="btn small white" data-askfor="${esc(f.key)}">Ask for it</button>`}</div></div>`;
    const search = async (text) => {
      const box = $("#bfound");
      const on = text.trim().length >= 2;
      $("#bsplit").style.display = on ? "none" : "";
      if (!on) { box.innerHTML = ""; return draw(); }
      box.innerHTML = B.spinner();
      results = await api("GET", "search?q=" + enc(text.trim())).catch((e) => ({ books: [], error: B.say(e) }));
      if (!B.alive(nav) || input.value.trim() !== text.trim()) return;
      box.innerHTML = (results.books.length ? `<section class="rowx"><h3>Books</h3><div class="wrap" style="padding-bottom:0"><div class="list">${results.books.map((f) => found(f)).join("")}</div></div></section>` : "") ||
        `<div class="wrap empty">${esc(results.error || "Nothing found. Try the author's name, or fewer words.")}</div>`;
    };
    // The one Ask for it panel: Ebook and audiobook (first), Ebook, or Audiobook. Asking adds it to Want to read too.
    const askPanel = (f) => {
      const p = B.side(`<h3>${esc(f.name)}</h3><p class="dim">${esc(f.author || "")}</p><h4 style="margin:14px 0 8px">Ask for ${esc(f.name)}</h4>
        <p class="dim">Also adds it to My List${admin ? "" : ". Ben says yes first"}.</p>
        <button class="opt" data-types="ebook,audiobook">Ebook and audiobook</button><button class="opt" data-types="ebook">Ebook</button><button class="opt" data-types="audiobook">Audiobook</button>`);
      p.addEventListener("click", (ev) => {
        const o = ev.target.closest("[data-types]");
        if (!o) return;
        B.busy(o, async () => {
          const r = await api("POST", "request", { key: f.key, name: f.name, author: f.author, year: f.year, cover: f.cover, types: o.dataset.types ? o.dataset.types.split(",") : [] });
          B.closeAll();
          search(input.value);
          lists();
          return r.words || "Asked for it.";
        });
      });
    };
    input.oninput = () => { clearTimeout(t); t = setTimeout(() => search(input.value), 450); };
    rows.onclick = async (e) => {
      const pick = e.target.closest("#bsplit [data-rqpick]");
      if (pick) { picked = pick.dataset.rqpick || null; return draw(); }
      const b = e.target.closest("button");
      if (!b) return;
      if (b.dataset.bq != null) return BQ.quick(b, () => shelves());
      if (b.dataset.askfor != null) {
        const f = results.books.find((x) => x.key === b.dataset.askfor);
        if (f) askPanel(f);
        return;
      }
      await B.busy(b, async () => {
        if (b.dataset.yes) await api("POST", "answer", { id: b.dataset.yes, yes: true });
        if (b.dataset.no) await api("POST", "answer", { id: b.dataset.no, yes: false });
        if (b.dataset.retry) await api("POST", "retry/" + enc(b.dataset.retry));
        if (b.dataset.forget) await api("DELETE", "request/" + enc(b.dataset.forget));
        lists();
      });
    };
    shelves();
    if (input.value.trim()) search(input.value);
    await lists();
    B.every(10000, () => { if (!input.value.trim()) lists().catch(() => {}); });
  };

  // ---------- Requests > Books: the rows, genre pages and a book's details page ----------
  // Covers from NYT / Hardcover / Open Library are outside pictures: no sign-in in their address
  const outPic = (u) => (!u ? "" : /^https?:/.test(u) ? u : pic(u));
  const BQ = {};
  const aboutHref = (c) => c.have ? "#/book/" + enc(c.have) : `#/bookask?key=${enc(c.key)}&name=${enc(c.name || "")}&author=${enc(c.author || "")}${c.audioOnly ? "&audio=1" : ""}`;
  BQ.card = (c, ranked) => {
    const tag = ranked && c.rank ? `<span class="tag" style="background:${LIME};color:${ON_LIME}">#${c.rank}</span>` : "";
    const ears = c.audioOnly ? `<span class="bk-ears">${I("ears")}</span>` : "";
    const under = (c.asked && B.bookPill ? B.bookPill({ state: "", words: c.asked }).w : c.asked) || c.award || c.line || c.author || "";
    return `<a class="poster bk" href="${aboutHref(c)}"><div class="im">${c.cover ? `<img class="art" src="${esc(outPic(c.cover))}" alt="" loading="lazy" decoding="async">` : `<div class="noart" style="--door:var(--books)"><span class="nt">${esc(c.name)}</span></div>`}${tag}${ears}</div>
      <div class="cap"><span class="nm">${esc(c.name)}</span><small${c.asked ? ` style="color:${LIME};font-weight:700"` : ""}>${esc(under)}</small></div></a>`;
  };
  const genreTile = (g) => `<a class="bq-genre" href="#/bookgenre/${enc(g.slug)}?name=${enc(g.name)}" style="background:${esc(g.color)}">${esc(g.name)}</a>`;
  BQ.page = (d, inGenre) => {
    const admin = B.me.admin;
    let h = "";
    if (admin && (d.missing || []).length && !inGenre) {
      h += `<div class="wrap"><div class="note">Some rows are hidden until you add the ${d.missing.join(" and ")} key on the Server page. <a href="#/server/tools/booklists">Add it</a></div></div>`;
    }
    const hero = d.hero;
    if (hero) {
      const btn = hero.have ? `<a class="btn white big" href="#/book/${enc(hero.have)}">${B.I("check")} On Glowfin</a>`
        : hero.asked ? `<span class="btn big" style="color:${LIME}">${esc(hero.asked)}</span>`
          : `<button class="btn white big" data-bq="${esc(hero.key)}">${B.I("plus")} ${admin ? "Ask for it" : "Ask Ben"}</button>`;
      h += `<div class="wrap"><div class="bq-hero"><a class="cv" href="${aboutHref(hero)}" style="${hero.cover ? `background-image:url('${esc(outPic(hero.cover))}')` : ""}"></a><div class="grow">
        <div class="kick" style="color:${LIME}">${inGenre ? "PICK OF THE WEEK" : "BOOK OF THE WEEK"}</div><div class="t">${esc(hero.name)}</div>
        <div class="meta">${esc([hero.author, hero.line].filter(Boolean).join(" · "))}</div>${hero.desc ? `<p class="ov">${esc(hero.desc)}</p>` : ""}
        <div class="btns">${btn}<a class="btn big" href="${aboutHref(hero)}">${I("book")} About this book</a></div></div></div></div>`;
      BQ.cards[hero.key] = hero;
    }
    const remember = (list) => (list || []).forEach((c) => { BQ.cards[c.key] = c; });
    remember(d.top10);
    if ((d.top10 || []).length) {
      h += B.row(inGenre ? `Top 10 in ${d.name}` : "Top 10 books right now", d.top10.slice(0, 10).map((c, i) => `<div class="top10 bq-t10">${B.t10num(i + 1)}${BQ.card(c)}</div>`));
    }
    (d.rows || []).forEach((r) => {
      if ((r.genres || []).length) {
        h += B.row(r.title, r.genres.map(genreTile).concat([`<a class="bq-genre all" href="#/bookgenre/all">All genres</a>`]));
      } else {
        remember(r.items);
        h += B.row(r.title, (r.items || []).map((c) => BQ.card(c, r.ranked)));
      }
    });
    if (!h) h = `<div class="wrap"><p class="sub">Tower is gathering the book lists. Try again in a few minutes.</p></div>`;
    return h;
  };
  BQ.cards = {};
  // "Ask for it" on Book of the week (Both, or Audiobook on audiobooks)
  BQ.quick = (b, after) => B.busy(b, async () => {
    const c = BQ.cards[b.dataset.bq];
    if (!c) return "";
    const r = await api("POST", "request", { key: c.key, name: c.name, author: c.author, year: c.year, cover: c.cover, types: c.audioOnly ? ["audiobook"] : ["ebook", "audiobook"] });
    if (after) after();
    return r.words || "Asked for it.";
  });

  B.route(/^\/bookgenre\/(\w+)/, async (m, nav) => {
    if (B.me.kids) return B.go("#/home");
    const slug = m[1];
    B.page().innerHTML = B.top("Requests", null, { solid: false }) + `<div class="wrap" style="padding-bottom:6px"><a class="chip" href="#/requests?tab=books">${B.I("left")} Books requests</a>
      <div class="h1" style="margin-top:12px">${esc(B.q("name") || (slug === "all" ? "All genres" : ""))}</div></div><div class="rows" id="bqg">${B.spinner("rows")}</div>`;
    B.wireTop();
    const el = $("#bqg");
    const draw = async () => {
      try {
        if (slug === "all") {
          const g = await api("GET", "discover/genres");
          if (B.alive(nav)) el.innerHTML = `<div class="wrap"><div class="bq-genres">${(g.genres || []).map(genreTile).join("")}</div></div>`;
          return;
        }
        const d = await api("GET", "discover/genre/" + enc(slug));
        if (!B.alive(nav)) return;
        el.innerHTML = BQ.page(d, true);
      } catch (e) {
        if (B.alive(nav)) el.innerHTML = B.loadFail(e);
      }
    };
    el.onclick = (e) => { const b = e.target.closest("[data-bq]"); if (b) BQ.quick(b, draw); };
    draw();
  });

  B.route(/^\/bookask/, async (m, nav) => {
    if (B.me.kids) return B.go("#/home");
    const key = B.q("key") || "", audioOnly = B.q("audio") === "1";
    B.page().innerHTML = B.top("Requests", null, { solid: false }) + `<div class="wrap" style="padding-bottom:0"><a class="chip" href="#/requests?tab=books">${B.I("left")} Books requests</a></div><div id="bqa">${B.spinner("list")}</div>`;
    B.wireTop();
    const el = $("#bqa");
    let a, pick = audioOnly ? "audiobook" : "both";
    const draw = async () => {
      try {
        a = await api("GET", `about?key=${enc(key)}&name=${enc(B.q("name") || "")}&author=${enc(B.q("author") || "")}`);
      } catch (e) {
        if (B.alive(nav)) el.innerHTML = B.loadFail(e);
        return;
      }
      if (!B.alive(nav)) return;
      const admin = B.me.admin;
      const scores = [a.score ? `<span><b>${(+a.score).toFixed(1)}</b>${esc(a.scoreFrom || "Score")} /5</span>` : "",
        a.nyt && a.nyt.rank ? `<span><b>#${a.nyt.rank}</b>NYT ${esc(a.nyt.list || "")}${a.nyt.weeks > 1 ? `, ${a.nyt.weeks} weeks` : ""}</span>` : "",
        a.award ? `<span>${esc(a.award)}</span>` : ""].join("");
      const chips = (audioOnly ? [["audiobook", "Audiobook"]] : [["ebook", "Ebook"], ["audiobook", "Audiobook"], ["both", "Both"]])
        .map(([k, l]) => `<button class="chip ${pick === k ? "on" : ""}" data-pick="${k}">${l}</button>`).join("");
      const ask = a.have ? `<a class="btn white big" href="#/book/${enc(a.have)}">${B.I("check")} On Glowfin</a>`
        : a.asked ? `<span class="btn big" style="color:${LIME}">${esc(a.asked)}</span>`
          : `${chips}<button class="btn white big" data-act="ask">${B.I("plus")} ${admin ? "Ask for it" : "Ask Ben"}</button>`;
      const s = a.series;
      const missing = s ? s.books.filter((b) => !b.have && !b.asked && !b.isThis) : [];
      const missWords = missing.length === 1 ? "book " + missing[0].pos : missing.length === 2 ? `books ${missing[0].pos} and ${missing[1].pos}` : `the other ${missing.length} books`;
      const seriesRow = s && s.books.length > 1 ? `<section class="rowx"><h3>${esc(s.name)} · ${s.books.length} books ${missing.length ? `<button class="btn small" data-act="series">${B.I("plus")} ${admin ? "Ask for" : "Ask Ben for"} ${missWords}</button>` : ""}</h3>
        <button class="arrow l" data-scroll="-1" aria-label="Scroll left">${B.I("left")}</button><div class="strip">${s.books.map((b) => {
          const img = b.cover ? `background-image:url('${esc(outPic(b.cover))}')` : "";
          const href = b.have ? "#/book/" + enc(b.have) : b.isThis ? "" : `#/bookask?key=${enc(b.key)}&name=${enc(b.name)}&author=${enc(b.author || "")}`;
          return `<a class="poster bk" ${href ? `href="${href}"` : ""}><div class="im" style="${img}">${b.cover ? "" : `<span class="bk-name">${esc(b.name)}</span>`}${b.have ? `<span class="bk-tick">${B.I("check")}</span>` : ""}</div>
            <div class="cap" ${b.isThis ? `style="color:${LIME}"` : ""}><span class="nm">${b.pos}. ${esc(b.name)}</span><small${b.have || b.asked ? ` style="color:${LIME}"` : ""}>${esc(b.have ? "On Glowfin" : b.asked || (b.isThis ? "This book" : ""))}</small></div></a>`;
        }).join("")}</div><button class="arrow r" data-scroll="1" aria-label="Scroll right">${B.I("right")}</button></section>` : "";
      const back = `<div class="back"><b style="color:${LIME}">${esc((a.name || "").toUpperCase())}</b><p>${esc((a.back && a.back.blurb) || "No blurb yet.")}</p>${((a.back && a.back.quotes) || []).slice(0, 2).map((q) => `<p class="q">“${esc(q.text)}”</p>`).join("")}</div>`;
      el.innerHTML = `<div class="wrap bq-top"><div><button class="bq-flip" data-act="flip" title="Turn the cover over"><div class="front" style="${a.cover ? `background-image:url('${esc(outPic(a.cover))}')` : ""}">${a.cover ? "" : `<span class="bk-name">${esc(a.name)}</span>`}</div>${back}</button>
          <div class="dim" style="font-size:13px;margin-top:8px;text-align:center">${B.touchScreen() ? "Tap" : "Click"} the cover to turn it over</div></div>
        <div class="grow"><div class="kick" style="color:${LIME}">${audioOnly ? "AUDIOBOOK" : "BOOK"}</div><div class="h1" style="font-size:40px;margin:4px 0">${esc(a.name)}</div>
          <div class="meta">${esc([a.author, a.year, (a.genres || []).slice(0, 2).join(", ")].filter(Boolean).join(" · "))}</div>
          ${scores ? `<div class="scores">${scores}</div>` : ""}
          <div class="btns" style="flex-wrap:wrap">${ask}${a.have ? "" : `<button class="btn big" data-act="want">${B.I(a.want ? "check" : "plus")} ${a.want ? "On My List" : "My List"}</button>`}</div>
          <h3 style="margin:22px 0 8px">About this book</h3><p class="bq-about">${esc(a.desc || "No description yet.")}</p></div></div>
        ${seriesRow}
        ${(a.facts || []).length ? `<div class="wrap"><div class="bq-facts">${a.facts.map((f) => `<div class="bq-fact"><small>${esc(f.label)}</small>${esc(f.value)}</div>`).join("")}</div></div>` : ""}
        ${B.row("More by " + String(a.author || "this author").split(",")[0], (a.byAuthor || []).map((c) => BQ.card(c)))}
        ${B.row("More like this", (a.likeThis || []).map((c) => BQ.card(c)))}`;
    };
    el.onclick = async (e) => {
      const p = e.target.closest("[data-pick]");
      if (p) { pick = p.dataset.pick; el.querySelectorAll("[data-pick]").forEach((x) => x.classList.toggle("on", x === p)); return; }
      const b = e.target.closest("[data-act]");
      if (!b) return;
      const act = b.dataset.act;
      if (act === "flip") return b.classList.toggle("on");
      await B.busy(b, async () => {
        let words = "";
        if (act === "ask") words = (await api("POST", "request", { key: a.key, name: a.name, author: a.author, year: a.year, cover: a.cover, types: pick === "both" ? ["ebook", "audiobook"] : [pick] })).words;
        if (act === "series") {
          for (const x of missing()) await api("POST", "request", { key: x.key, name: x.name, author: x.author, cover: x.cover, types: ["ebook", "audiobook"] });
          words = "Asked for them.";
        }
        if (act === "want") words = (await api("POST", "want", { id: a.key, want: !a.want, name: a.name, author: a.author, cover: a.cover, kind: "book" })).want ? "Added to My List." : "Taken off My List.";
        await draw();
        return words;
      });
    };
    const missing = () => (a && a.series ? a.series.books.filter((b) => !b.have && !b.asked && !b.isThis) : []);
    draw();
  });
})();
