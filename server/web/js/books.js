/* Glowfin web: Books (ebooks, audiobooks and manga, from Tower's own folders; manga back 2026-11-21, never on Kids).
   The same tabs as the TV (Your books, Find a book, Series, Manga, My List), book pages, the ebook reader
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

  // ---------- Kids' Books page: tabs For you | All | My List ----------
  // For you: a top area about the book you're on (its cover fades in on the right), then Keep reading (books and
  // audiobooks together), New for you, the top book lists and the rest. The other tabs are grids with chips.
  const PLACES = [["home", "For you"], ["book", "Books"], ["audiobook", "Audiobooks"], ["series", "Series"], ["want", "My List"]];
  const CHIPS = [["all", "All"], ["not", "Not started"], ["reading", "In progress"], ["done", "Finished"]];
  const SORTS = [["added", "Recently added"], ["name", "A to Z"], ["author", "Author"], ["read", "Last read"]];
  const sortName = (s) => String(s || "").toLowerCase().replace(/^(the|a|an) /, "");
  const BY = {
    added: (a, b) => b.added - a.added,
    name: (a, b) => sortName(a.name).localeCompare(sortName(b.name)),
    author: (a, b) => sortName(a.author).localeCompare(sortName(b.author)) || (a.seriesIndex || 0) - (b.seriesIndex || 0),
    read: (a, b) => (b.lastAt || 0) - (a.lastAt || 0),
  };
  // For you's rows: Keep reading first, then New for you, then the top lists and the rest (My List has its own tab)
  const kidsRows = (rows) => {
    const kept = (rows || []).filter((r) => r.key !== "want" && r.tiles && r.tiles.length)
      .map((r) => (r.key === "deck" ? Object.assign({}, r, { title: "Keep reading" }) : r));
    const at = (k) => (k === "deck" ? 0 : k === "new" ? 1 : 2);
    return kept.map((r, i) => [r, i]).sort((a, b) => at(a[0].key) - at(b[0].key) || a[1] - b[1]).map(([r]) => r);
  };
  // "Keep reading · 64%" over the name in the top area
  const kickOf = (t) => {
    if (t.status === "reading") return (t.kind === "audiobook" ? "Keep listening" : "Keep reading") + " · " + Math.round((t.progress || 0) * 100) + "%";
    if (t.status === "done") return "Finished";
    return t.new ? "New for you" : kindWord(t.kind);
  };
  const topLine = (t) => [t.author, t.series ? (t.seriesIndex ? "Book " + String(t.seriesIndex).replace(/\.0$/, "") + " of " : "") + t.series : "", t.linked ? "ebook and audiobook" : t.kind === "audiobook" ? "audiobook" : "ebook"].filter(Boolean).join(" · ");

  B.route(/^\/books(?:\?.*)?$/, async (m, nav) => {
    if (!B.me.kids) return shelves(nav);
    const place = PLACES.some(([k]) => k === B.q("p")) ? B.q("p") : "home", chip = B.q("c") || "all", sort = B.q("s") || "added", group = B.q("g");
    B.page().innerHTML = B.top("Books", LIME) + (place === "home" ? B.coverGlowHtml() : "") + `<div class="mpage bkpage${place === "home" ? " bkhome" : ""}">${place === "home" ? '<section class="mtop bktop optop" id="bkTop"><div class="art"></div><div class="info"></div></section>' : ""}<div class="bk-main${place === "home" ? " rows" : ""}" id="bkMain">${B.spinner("wall")}</div></div>`;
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
        '<a class="btn" href="#/home">Go to Home</a>',
        `Put them in Tower's ${(home.folders && Object.values(home.folders).flat().join(", ")) || "Media/Books and Audiobooks folders"}.`);
      return;
    }
    if (place === "home") {
      const rows = kidsRows(home.rows);
      main.innerHTML = rows.map((r) => B.row(r.title, r.tiles.map((t) => card(t)))).join("");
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
    if (chip !== "all") tiles = tiles.filter((t) => t.status === chip);
    tiles.sort(BY[sort] || BY.added);
    main.innerHTML = `<div class="row bk-chips">${CHIPS.map(([k, l]) => `<a class="chip ${k === chip ? "on" : ""}" style="--accent:${LIME}" href="${link({ c: k })}">${l}</a>`).join("")}
        <select class="field" id="bkSort" aria-label="Sort by">${SORTS.map(([k, l]) => `<option value="${k}" ${k === sort ? "selected" : ""}>${l}</option>`).join("")}</select></div>
      ${grid(tiles) || `<p class="sub">${place === "want" ? "Nothing on your list yet. Press My List on any book's page." : chip === "reading" ? "Nothing in progress. A book you start shows up here." : chip === "done" ? "Nothing finished yet." : "Nothing here."}</p>`}`;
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
  }
  const idOf = (a) => decodeURIComponent((a.getAttribute("href") || "").replace(/^#\/book\//, ""));

  // ---------- Books, opened on its page (Ben 2026-12-27, "Build it") ----------
  // The top is the page the book is open on, in Literata on paper, standing on the lines: where you stopped, the first
  // page of one you haven't started, the chapters of an audiobook, the real page of a manga. Tower reads it from the
  // file (server/benflix_openbook.py). Never the cover: that one is in the row. The same pages as the TV and phone app
  // (ui/books/). Kids keeps the page it had.
  const askHref = (t) => (t.ask ? aboutHref({ key: t.id, name: t.name, author: t.author, audioOnly: t.kind === "audiobook" }) : "#/requests?tab=books");
  const hrefOf = (t) => (t.notHere ? askHref(t) : "#/book/" + enc(t.id));
  const coverPic = (t) => (!t.cover ? "" : /^https?:/.test(t.cover) ? t.cover : pic(t.cover));
  const dots = (list) => list.filter(Boolean).join(" · ");
  const bookNo = (t) => String(t.seriesIndex).replace(/\.0$/, "");

  const onTheBack = (t) => (t.about ? { kind: "about", head: "On the back", text: t.about } : { kind: "about", head: "", title: t.name, read: t.author });
  const leaves = new Map();
  const leafOf = (t) => {
    if (t.notHere) return Promise.resolve(onTheBack(t));
    const key = [B.me.id, t.id, t.progress, t.lastAt, t.where].join(" "); // another page once you have read on
    if (!leaves.has(key)) {
      if (leaves.size > 80) leaves.clear();
      leaves.set(key, api("GET", "leaf/" + enc(t.id)).then((l) => (l.kind === "about" && !l.text ? onTheBack(t) : l)).catch(() => { leaves.delete(key); return onTheBack(t); }));
    }
    return leaves.get(key);
  };
  const paper = (l, t) => {
    if (l.kind === "page" && l.picture) return `<div class="bkpaper pg"><img src="${esc(pic(l.picture))}" alt="The page you are on"></div>`;
    const head = l.head || l.number ? `<p class="bkp-h"><span>${esc(l.head || "")}</span><span>${esc(l.number || "")}</span></p>` : "";
    const body = l.kind === "chapters"
      ? `<ol>${(l.lines || []).map((x) => `<li class="${esc(x.state || "")}"><span>${esc(x.number)}</span><b>${esc(x.title)}</b><small>${esc(x.state === "now" ? "you are here" : x.time || "")}</small></li>`).join("")}</ol>`
      : (l.title ? `<h4>${esc(l.title)}</h4>` : "") + (l.read ? `<p class="old">${esc(l.read)}</p>` : "") + String(l.text || "").split("\n").filter(Boolean).map((p) => `<p>${esc(p)}</p>`).join("");
    return `<div class="bkpaper${head ? "" : " bare"}">${head}<div class="bkp-in">${body}</div>${t.status === "reading" ? '<i class="bkp-rib"></i>' : ""}</div>`;
  };

  // What stands beside the page
  const factsOf = (t) => dots([t.author, t.series ? (t.seriesIndex ? `Book ${bookNo(t)} of ` : "") + t.series : "", t.year,
    isManga(t) ? "Manga" : t.kind === "audiobook" ? "Audiobook" : t.pages ? t.pages + " pages" : "", t.linked && t.status === "not" ? "to read or listen to" : ""]);
  const whereOf = (t) => {
    const place = dots([t.where, t.left]);
    return t.asked ? t.asked : t.notHere ? "Not on Glowfin yet" : t.newCount > 0 ? dots([t.newCount + " new", place]) : place || (t.status === "done" ? "Finished" : t.status === "reading" ? t.line || "" : "");
  };
  const goWord = (t) => (t.kind === "audiobook" ? (t.status === "reading" ? "Keep listening" : "Listen") : t.status === "reading" ? "Keep reading" : "Read");
  const wordsOf = (t) => ({
    title: t.name, facts: factsOf(t), why: t.why, where: whereOf(t), story: t.status === "reading" ? "" : t.about, tile: t,
    buttons: t.notHere ? `<a class="btn" href="${esc(askHref(t))}">${t.ask && !t.asked ? "Ask for it" : "See your asks"}</a>`
      : `<button class="btn white" data-go="${esc(t.id)}">${goWord(t)}</button>${t.linked ? `<button class="btn" data-other="${esc(t.id)}">${t.kind === "audiobook" ? "Read" : "Listen"}${t.status === "reading" ? " from here" : ""}</button>` : ""}<a class="btn" href="${esc(hrefOf(t))}">About it</a>`,
  });
  const nextIn = (g) => { const all = g.order && g.order.length ? g.order : g.titles || []; return all.find((t) => t.status === "reading") || all.find((t) => !t.notHere && t.status !== "done") || all[0]; };
  const wordsOfSeries = (g) => {
    const all = g.order && g.order.length ? g.order : g.titles || [], next = nextIn(g), away = all.filter((t) => t.notHere).length;
    const done = (g.titles || []).length > 0 && g.titles.every((t) => t.status === "done");
    return {
      title: g.name, facts: dots([next.author, `${all.length} books, ${away ? away + " not here yet" : "all here"}`]), tile: next,
      where: done ? "You read all of it" : next.status === "reading" ? `${g.read} read · you're in ${next.name}` : g.started ? `${g.read} read · next is ${next.name}` : "",
      story: next.status === "reading" ? "" : next.about, head: next.status === "reading" ? "" : `${done ? "Book 1" : "Next"}: ${next.name}`,
      buttons: next.notHere ? "" : `<button class="btn white" data-go="${esc(next.id)}">${goWord(next)}${next.status === "reading" ? "" : " " + esc(next.name)}</button>`,
    };
  };
  const infoHtml = (w) => `${w.why ? `<div class="bkt-why">${esc(w.why)}</div>` : ""}<div class="dt-name"><div class="t${w.title.length > 20 ? " long" : ""}">${esc(w.title)}</div></div>
    <div class="bkt-f">${esc(w.facts)}</div>${w.where ? `<div class="bkt-w">${esc(w.where)}</div>` : ""}${w.story ? `<div class="ov">${esc(w.story)}</div>` : ""}<div class="acts bkt-b">${w.buttons || ""}</div>`;

  const frame = (cls, rows) => `<div class="home ghome bkopen ${cls}"><section class="door-top" id="doorTop" data-open="1"><div class="art"></div>${B.LIGHT_LINES}<div class="info"></div></section><div class="rows" id="rows">${rows}</div></div>`;
  // The words at once, the page behind them; a page that comes late never stands next to another book's words
  const wireOpenTop = () => {
    const top = $("#doorTop"), art = $(".art", top);
    let now = null;
    B.lightLeave();
    if (!B.phoneTop()) B.lockTop(top, $("#rows"));
    return (w) => {
      if (!w || w.title + w.where === now) return;
      now = w.title + w.where;
      const mine = now;
      $(".info", top).innerHTML = infoHtml(w);
      art.classList.remove("on");
      B.coverLight(coverPic(w.tile));
      leafOf(w.tile).then((l) => {
        if (now !== mine || !art.isConnected) return;
        art.innerHTML = paper(w.head && l.head ? Object.assign({}, l, { head: w.head }) : l, w.tile);
        requestAnimationFrame(() => art.classList.add("on"));
      });
    };
  };

  // Straight to your spot, or the same spot the other way (the ebook of an audiobook, the audiobook of an ebook)
  const begin = (t) => {
    if (isManga(t)) return t.next ? B.go("#/books/pages/" + enc(t.next)) : B.go("#/book/" + enc(t.id));
    if (t.kind === "audiobook") return BK.now && BK.now.t.id === t.id ? BK.resume() : BK.play(t);
    if (!t.readable) return B.go("#/book/" + enc(t.id));
    if (t.file === ".pdf") return window.open(`api/books/file/${enc(t.id)}?api_key=${enc(B.me.token)}`, "_blank", "noopener");
    B.go("#/books/read/" + enc(t.id));
  };
  const beginOther = async (t) => {
    if (!t.other) return B.go("#/book/" + enc(t.id));
    if (t.handoff) { await api("POST", "handoff/" + enc(t.id)); B.cache = {}; }
    begin(await api("GET", "title/" + enc(t.other.id)));
  };
  const wireGo = (root) => root.addEventListener("click", (e) => {
    const go = e.target.closest("[data-go], [data-other]");
    if (!go || e.ctrlKey || e.metaKey || e.shiftKey) return;
    e.preventDefault();
    B.busy(null, async () => {
      const t = await api("GET", "title/" + enc(go.dataset.go || go.dataset.other));
      await (go.dataset.go ? begin(t) : beginOther(t));
    });
  });

  // ---------- the cards ----------
  const coverHtml = (t) => (t.kind === "audiobook" && t.cover ? `<span class="bk-sq" style="background-image:url('${esc(coverPic(t))}')"></span>` : "") +
    (t.cover ? `<img class="art" src="${esc(coverPic(t))}" alt="" loading="lazy" decoding="async">` : `<div class="noart" style="--door:var(--books)"><span class="nt">${esc(t.name)}</span></div>`);
  const wordOn = (t) => (t.notHere ? (t.ask && !t.asked ? '<span class="bkw ask">Ask</span>' : '<span class="bkw">Asked</span>') : t.newCount > 0 ? `<span class="bkw">${t.newCount} new</span>` : t.status === "done" ? '<span class="bkw">Finished</span>' : "");
  const bookCard = (t) => `<a class="poster bk${t.kind === "audiobook" ? " aud" : ""}${t.notHere ? " away" : ""}" data-bk="${esc(t.id)}" aria-label="${esc(t.name)}" href="${esc(hrefOf(t))}"><div class="im">${coverHtml(t)}${wordOn(t)}${t.kind === "audiobook" ? `<span class="bk-ears">${I("ears")}</span>` : ""}${t.status === "reading" && t.progress > 0.005 ? `<span class="bk-bar"><i style="width:${Math.max(3, t.progress * 100)}%"></i></span>` : ""}</div></a>`;
  const readCard = (t) => {
    const audio = t.kind === "audiobook";
    return `<div class="bkrd"><a data-bk="${esc(t.id)}" data-go="${esc(t.id)}" href="${esc(hrefOf(t))}"><span class="im${audio ? " sq" : ""}">${coverHtml(t)}</span><span class="tx"><b>${esc(t.name)}</b><small>${esc(t.where || (audio ? "Listening" : t.line || ""))}</small><small>${esc(t.left || "")}</small><i class="pb"><i style="width:${Math.max(3, (t.progress || 0) * 100)}%"></i></i></span></a>
      <div class="ph"><button class="btn white" data-go="${esc(t.id)}">${audio ? "Listen" : "Read"}</button>${t.linked ? `<button class="btn" data-other="${esc(t.id)}">${audio ? "Read" : "Listen"}</button>` : `<a class="btn" href="${esc(hrefOf(t))}">About it</a>`}</div></div>`;
  };
  const setCard = (g) => {
    const all = g.order && g.order.length ? g.order : g.titles || [];
    return `<a class="bkset" data-bk="set:${esc(g.name)}" href="#/books?p=series&g=${enc(g.name)}"><span class="cv">${all.slice(0, 5).map((t) => `<span class="im${t.notHere ? " away" : ""}">${coverHtml(t)}${t.status === "done" ? '<span class="bkw">Read</span>' : wordOn(t)}</span>`).join("")}</span><span class="tx"><b>${esc(g.name)}</b><small>${g.started ? `${g.read} of ${all.length} read` : all.length + " books"}</small></span></a>`;
  };
  const wall = (title, tiles) => (tiles.length ? `<section class="rowx">${title ? `<h3>${esc(title)}</h3>` : ""}<div class="bkwall">${tiles.map(bookCard).join("")}</div></section>` : "");

  // ---------- Your books, Find a book, Series, Manga, My List ----------
  const OLD_PLACES = { book: "find", audiobook: "find" }; // a link from before the new page
  const shelves = async (nav) => {
    const asked = B.q("p") || "home", place = OLD_PLACES[asked] || (["find", "series", "manga", "want"].includes(asked) ? asked : "home");
    const st = { word: asked === "audiobook" ? "listen" : B.q("w") || "", only: B.q("c") || "all", order: B.q("s") || "added" }, group = B.q("g");
    B.page().innerHTML = B.top("Books", LIME) + frame("bkshelf", B.spinner("rows"));
    B.wireTop();
    const rows = $("#rows"), fail = (e) => { if (B.alive(nav)) rows.innerHTML = B.loadFail(e, "Your books didn't load"); };
    let home, more = null;
    try {
      [home, more] = await Promise.all([
        B.cached("books-home2", 15000, () => api("GET", "home?v=2")),
        place === "home" ? null : place === "series" ? B.cached("books-series", 60000, async () => (await api("GET", "series")).series || []) : B.cached("books-lib", 15000, () => api("GET", "library")),
      ]);
    } catch (e) { return fail(e); }
    if (!B.alive(nav)) return;
    if (B.railCounts) B.railCounts("books", home.counts || {});
    const alone = (html) => { $("#doorTop").remove(); rows.innerHTML = html; };
    if (home.empty) {
      return alone(B.emptyPage("book", "No books on Glowfin yet", "Books and audiobooks show up here within 10 minutes of arriving.",
        (home.requests ? '<a class="btn white" href="#/requests?tab=books">Ask for a book</a>' : "") + '<a class="btn" href="#/home">Go to Home</a>',
        `Put them in Tower's ${(home.folders && Object.values(home.folders).flat().join(", ")) || "Media/Books and Audiobooks folders"}.`));
    }
    const say = {}, keep = (list) => { list.forEach((t) => { say[t.id] = () => wordsOf(t); }); return list; };
    const show = wireOpenTop();
    const first = () => { const a = $("#rows [data-bk]"); return a && say[a.dataset.bk] && say[a.dataset.bk](); };
    const row = (title, list) => B.row(title, keep(list).map(bookCard));
    const lib = Array.isArray(more) ? null : more, titles = (lib && lib.titles) || [];

    if (place === "home") {
      rows.innerHTML = (home.rows || []).filter((r) => r.key !== "want" && (r.tiles || []).length).sort((a, b) => (b.key === "deck") - (a.key === "deck"))
        .map((r) => (r.key === "deck" ? B.row("Keep reading", keep(r.tiles).map(readCard)) : row(r.title, r.tiles))).join("") +
        (home.requests ? '<p class="bkask"><a class="btn" href="#/requests?tab=books">Ask for a book</a></p>' : "");
    } else if (place === "series") {
      const g = group != null ? more.find((x) => x.name === group) : null;
      if (g) {
        rows.innerHTML = wall(g.name + ", in order", keep(g.order && g.order.length ? g.order : g.titles));
        show(wordsOfSeries(g));
      } else {
        more.forEach((x) => { say["set:" + x.name] = () => wordsOfSeries(x); });
        const mine = more.filter((x) => x.started).sort((a, b) => (b.lastAt || 0) - (a.lastAt || 0)), rest = more.filter((x) => !x.started);
        const sets = (title, list) => (list.length ? `<section class="rowx"><h3>${title}</h3><div class="bksets">${list.map(setCard).join("")}</div></section>` : "");
        rows.innerHTML = sets("Your series", mine) + sets(mine.length ? "Not started yet" : "Series", rest) || '<p class="bknone">Books in a series show up here.</p>';
      }
    } else if (place === "manga") {
      const all = titles.filter(isManga), going = all.filter((t) => t.status === "reading" || (t.status !== "done" && t.lastAt)).sort((a, b) => (b.lastAt || 0) - (a.lastAt || 0));
      if (!all.length) {
        return alone(B.emptyPage("book", "No manga on Glowfin yet", "Manga you ask for shows up here within 10 minutes of arriving.",
          (home.requests ? '<a class="btn white" href="#/requests?tab=manga">Ask for manga</a>' : "") + '<a class="btn" href="#/books">Go to Books</a>',
          "Angler puts it in Tower's Media/Manga folder, one folder per series."));
      }
      const fresh = all.filter((t) => t.newCount > 0 && !going.includes(t)).sort((a, b) => b.added - a.added);
      rows.innerHTML = B.row("Keep reading", keep(going.slice(0, 20)).map(readCard)) + row("New chapters", fresh.slice(0, 30)) + wall("All manga", keep(all.slice().sort((a, b) => sortName(a.name).localeCompare(sortName(b.name)))));
    } else if (place === "want") {
      rows.innerHTML = wall("On your list", keep(titles.filter((t) => t.want).sort((a, b) => b.added - a.added))) + wall("Asked for", keep(lib.asked || [])) ||
        '<p class="bknone">Nothing on your list yet. Press My List on any book\'s page.</p>';
    } else {
      // Find a book: plain words, and under the picked one its covers. A book to read and to listen to is there once.
      const books = titles.filter((t) => !isManga(t) && !(t.kind === "audiobook" && t.linked));
      const last = (n) => String(n).split(" ").pop().toLowerCase();
      const draw = () => {
        const usual = st.only === "all" && st.order === "added";
        const chips = [["", "Everything"], ...(lib.words || []).map((w) => [w.key, w.label]), ["writer", "By writer"]];
        const some = books.filter((t) => st.only === "all" || t.status === st.only);
        let found;
        if (st.word === "writer") {
          const by = {};
          keep(some).forEach((t) => { if (t.author) (by[t.author] = by[t.author] || []).push(t); });
          found = Object.keys(by).sort((a, b) => last(a).localeCompare(last(b)) || a.localeCompare(b))
            .map((n) => B.row(n, by[n].sort((a, b) => (a.series || "").localeCompare(b.series || "") || (a.seriesIndex || 0) - (b.seriesIndex || 0)).map(bookCard))).join("");
        } else found = wall("", keep(some.filter((t) => !st.word || (t.words || []).includes(st.word)).sort(BY[st.order] || BY.added)));
        rows.innerHTML = `<nav class="bkwords" aria-label="What to read">${chips.map(([k, l]) => `<button class="chip ${k === st.word && (k || usual) ? "on" : ""}" data-word="${esc(k)}">${esc(l)}</button>`).join("")}<button class="chip ${usual ? "" : "on"}" data-word="+">More</button></nav>${found || '<p class="bknone">No books like that here yet.</p>'}`;
        history.replaceState(history.state, "", "#/books?" + new URLSearchParams(Object.assign({ p: "find" }, st.word && { w: st.word }, st.only !== "all" && { c: st.only }, st.order !== "added" && { s: st.order })).toString());
        show(first());
      };
      const choices = () => {
        const p = B.side("<h3>Which books, and in which order</h3>" + CHIPS.map(([k, l]) => `<button class="opt" data-only="${k}"><span>${k === "all" ? "All of them" : l}</span>${k === st.only ? B.I("check") : ""}</button>`).join("")
          + "<h4>Order</h4>" + SORTS.map(([k, l]) => `<button class="opt" data-order="${k}"><span>${l}</span>${k === st.order ? B.I("check") : ""}</button>`).join(""));
        p.addEventListener("click", (e) => {
          const o = e.target.closest("[data-only], [data-order]");
          if (!o) return;
          if (o.dataset.only) st.only = o.dataset.only; else st.order = o.dataset.order;
          B.closeAll();
          draw();
        });
      };
      rows.addEventListener("click", (e) => {
        const b = e.target.closest("[data-word]");
        if (!b) return;
        if (b.dataset.word === "+") return choices();
        st.word = b.dataset.word;
        if (!st.word) { st.only = "all"; st.order = "added"; }
        draw();
        const on = $(`.bkwords [data-word="${st.word}"]`);
        if (on) on.focus({ preventScroll: true });
      });
      draw();
    }
    wireGo($(".bkopen"));
    if (B.phoneTop()) return;
    show(first());
    let timer;
    const at = (e) => {
      const a = e.target.closest("#rows [data-bk]");
      clearTimeout(timer);
      // (the mouse crosses covers on its way to the buttons, so it rests a moment first; the keys never do)
      if (a && say[a.dataset.bk]) timer = setTimeout(() => show(say[a.dataset.bk]()), e.type === "focusin" ? 0 : 300);
    };
    B.page().addEventListener("mouseover", at);
    B.page().addEventListener("focusin", at);
    B.onLeave(() => { clearTimeout(timer); B.page().removeEventListener("mouseover", at); B.page().removeEventListener("focusin", at); });
    B.startOn($("#rows [data-bk]"));
  };

  // ---------- one book's page ----------
  const onePage = (t) => {
    const audio = t.kind === "audiobook", manga = isManga(t), pl = t.place || {}, chapters = t.chapters || [];
    const vols = t.volumes || [], nv = vols.find((v) => v.id === t.next), begun = vols.some((v) => v.done || v.progress > 0);
    const going = t.status !== "done" && (audio ? pl.pos > 0 : manga ? begun : pl.pct > 0.005);
    const off = manga ? !nv : audio ? false : !t.readable;
    const main = manga ? `${begun ? "Keep reading" : "Read"}${nv && nv.name !== "Read" ? " " + nv.name : ""}` : audio ? (going ? "Keep listening" : "Listen") : t.file === ".pdf" ? "Open the PDF" : going ? "Keep reading" : "Read";
    const score = (t.scores || []).map((s) => `${s.site} ${(+s.score).toFixed(1)}`);
    const facts = dots([factsOf(Object.assign({}, t, { linked: "" })), audio && t.seconds ? hm(t.seconds) : "", t.narrator ? "Read by " + t.narrator : "", manga ? t.pubStatus : "", !audio && t.minutes ? "about " + hm(t.minutes * 60) + " to read" : "", ...score]);
    B.page().innerHTML = B.top("Books", LIME) + frame("bkone", "");
    B.wireTop();
    const top = $("#doorTop");
    const epub = t.kind === "book" && t.readable && t.file === ".epub", file = `api/books/file/${enc(t.id)}?api_key=${enc(B.me.token)}`;
    wireOpenTop()({
      title: t.name, facts, where: dots([t.where, t.left]) || (t.status === "done" ? "Finished" : t.placeLine || ""), story: t.desc || t.about || "", tile: t,
      buttons: `<button class="btn white" data-main${off ? ` disabled title="${manga ? "Nothing to open yet" : "This kind of file can't be opened in Glowfin. EPUB and PDF can."}"` : ""}>${esc(main)}</button>`
        + (t.other ? `<button class="btn" data-way title="${esc(t.handoff ? "Opens at " + t.handoff : "")}">${t.other.kind === "audiobook" ? "Listen" : "Read"}${t.handoff ? " from here" : ""}</button>` : "")
        + `<span class="less"><button class="btn" data-list>${B.listWord(t.want)}</button>${epub ? `<a class="btn ph" href="${file}" download>Download</a>` : ""}<button class="btn" data-more>More</button></span>`,
    });
    $(".info", top).insertAdjacentHTML("afterbegin", `<span class="bkcov${audio ? " sq" : ""}">${coverHtml(t)}</span>`);
    const unit = t.unit === "ch" ? "chapter" : "volume", left = vols.filter((v) => !v.done).length, many = vols.length > 60;
    const at = pl.pos > 0 ? chapters.reduce((a, c, i) => ((c.at || 0) <= pl.pos + 0.5 ? i : a), 0) : -1;
    const volume = (v) => `<a class="bk-ch ${v.done ? "done" : ""} ${v.id === t.next ? "next" : ""}" href="#/books/pages/${enc(v.id)}" data-vol="${esc(v.id)}" title="${esc([v.name, v.title, v.source ? (v.official ? "Official · " : "") + v.source : ""].filter(Boolean).join(" · "))}">
      <b>${esc(v.name === "Read" ? "Read" : v.name.replace(/^(Chapter|Volume) /, many ? "" : "$1 "))}</b>${!many && v.title ? `<small>${esc(v.title)}</small>` : ""}${v.new ? '<span class="tag">NEW</span>' : ""}${v.done ? B.I("check") : ""}${!v.done && v.progress > 0.01 ? `<span class="bk-bar"><i style="width:${Math.max(4, v.progress * 100)}%"></i></span>` : ""}</a>`;
    const box = (title, html) => `<section class="rowx"><h3>${esc(title)}</h3><div class="bkbox">${html}</div></section>`;
    const row = (title, list) => B.row(title, (list || []).map(bookCard));
    const vol = vols.length ? box(`${vols.length} ${unit}${vols.length === 1 ? "" : "s"}${t.totalChapters > vols.length && t.unit === "ch" ? " of " + t.totalChapters : ""}${left && left < vols.length ? ", " + left + " to go" : ""}`,
      `<p class="dim">${B.touchScreen() ? "Hold" : "Right-click"} one to mark it read.</p><div class="bk-chs ${many ? "many" : ""}">${vols.map(volume).join("")}</div>`) : "";
    $("#rows").innerHTML = (t.missing ? `<p class="bknone">Tower is missing ${t.missing} part${t.missing === 1 ? "" : "s"} of this audiobook.</p>` : "")
      + row(t.series + ", in order", (t.seriesOrder || []).length > 1 ? t.seriesOrder : []) + vol
      + (audio && chapters.length > 1 ? box(chapters.length + " chapters", `<div class="bkwords">${chapters.map((c, i) => `<button class="chip ${i === at ? "on" : ""}" data-ch="${i}">${i + 1}. ${esc(c.title)}${c.seconds ? " · " + hm(c.seconds) : ""}</button>`).join("")}</div>`) : "")
      + (t.desc ? box("About it", `<p class="bkstory">${esc(t.desc)}</p>`) : "")
      + row("More by " + (t.author || "this writer"), t.moreBy) + row("More like this", t.moreLike);
    const redraw = () => { B.cache = {}; B.render(); };
    const markAll = async (done) => { await api("POST", "mark", { id: t.id, done }); redraw(); };
    const root = $(".bkopen");
    root.addEventListener("click", (e) => {
      const ch = e.target.closest("[data-ch]");
      if (ch) return BK.play(t, +ch.dataset.ch);
      if (e.target.closest("[data-main]")) return begin(t);
      if (e.target.closest("[data-way]")) return B.busy(null, () => beginOther(t).then(() => ""));
      if (e.target.closest("[data-list]")) return B.busy(null, async () => { await api("POST", "want", { id: t.id, want: !t.want }); redraw(); });
      if (e.target.closest("[data-more]")) {
        B.tpMore(t.name, manga ? [
          { label: "Mark every " + unit + " read", icon: "check", onClick: () => markAll(true) },
          { label: "Mark every " + unit + " not read", icon: "x", onClick: () => markAll(false) },
        ] : [
          { label: t.status === "done" ? "Mark not finished" : "Mark finished", icon: "check", onClick: () => markAll(t.status !== "done") },
          epub ? { label: "Download", icon: "dl", href: file } : null,
          epub ? { label: "Send to Kindle", icon: "phone", onClick: () => kindle(t) } : null,
        ]);
      }
    });
    if (manga) wireVolumes(root, t, vols, unit);
    B.startOn($("[data-main]"));
    api("POST", "opened/" + enc(t.id)).catch(() => {});
  };

  // ---------- a book's page (Kids keeps the shared title page) ----------
  B.route(/^\/book\/([^?]+)/, async (m, nav) => {
    const id = decodeURIComponent(m[1]);
    B.page().innerHTML = B.top("Books", LIME) + `<div id="bk">${B.spinner("rows")}</div>`;
    B.wireTop();
    const t = await api("GET", "title/" + enc(id));
    if (!B.alive(nav)) return;
    const audio = t.kind === "audiobook";
    if (!B.me.kids) return onePage(t);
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

  // ---------- a manga's chapters ----------
  const wireVolumes = (root, t, vols, unit) => {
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
    root.addEventListener("contextmenu", (e) => {
      const v = e.target.closest("[data-vol]");
      if (!v) return;
      e.preventDefault();
      clearTimeout(holdT);
      if (!held) markMenu(v);
    });
    root.addEventListener("touchstart", (e) => { // an iPhone never sends a right-click for a hold
      const v = e.target.closest("[data-vol]");
      clearTimeout(holdT);
      held = false;
      if (v) holdT = setTimeout(() => { held = true; markMenu(v); }, 550);
    }, { passive: true });
    ["touchmove", "touchend"].forEach((n) => root.addEventListener(n, () => clearTimeout(holdT), { passive: true }));
    root.addEventListener("click", (e) => { if (held && e.target.closest("[data-vol]")) { e.preventDefault(); held = false; } }, true);
    const cur = root.querySelector(".many .bk-ch.next");
    if (cur) { const box = cur.parentElement; box.scrollTop = Math.max(0, cur.offsetTop - box.offsetTop - 80); }
  };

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
    <div class="im" ${c.cover ? `style="background-image:url('${esc(c.cover)}')"` : ""}>${c.cover ? "" : `<div class="noart"><span class="nt">${esc(c.name)}</span></div>`}${c.here ? '<span class="relchip">On Glowfin</span>' : c.asked ? '<span class="relchip">Asked</span>' : ""}</div>
    <div class="cap">${esc(c.name)}<small>${esc([c.year, ...mangaScores(c).map((x) => x[1] + " " + x[0])].filter(Boolean).join(" · "))}</small></div></a>`;
  const mangaPill = (r) => ({ k: r.state === "ready" ? "ready" : r.state === "cant" || r.state === "no" ? "cant" : r.state === "waiting" ? "waiting" : "downloading", w: r.words });
  // Your own book or manga asks that aren't here yet, for the Your asks row
  const ownAsks = (r, manga) => (r.mine || []).map((x) => ({ x, pill: B.bookPill(x) })).filter(({ x, pill }) => pill.k !== "ready" && x.state !== "no").map(({ x, pill }) => ({
    id: "ask:b" + x.id, title: x.name || "", facts: [manga || "Book", x.author], cover: x.cover || "", story: "", where: B.askWhereOf(pill, x.state === "waiting"),
  }));
  B.mangaTab = async (nav) => {
    if (B.me.kids) return B.go("#/home");
    const rows = $("#rows"), admin = B.me.admin;
    // Glowfin new look (Ben approved 2026-11-22): Manga lands straight on a row, like Anime. Rows from Tower
    // (Trending on AniList, Trending on MyAnimeList, ...), Genres pills with the picked genre's row under them, and
    // Your manga asks. The top describes the manga you point at.
    rows.innerHTML = `<div id="msplit">${B.spinner("rows")}</div>`;
    let d = null, req = null, genre = null, genreItems = null, described = false;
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
        + (genre ? (genreItems ? wall(genre, genreItems) : B.spinner("rows")) : dRows.map((x) => B.row(x.name, x.items.map(card))).join(""))
        + `<section class="rowx"><h3>Your manga asks</h3><div class="row" style="padding:0 var(--gutter);gap:8px"><button class="chip" data-mlist="yours">Asked for (${mineOf(r).length})</button>${admin ? `<button class="chip" data-mlist="waiting">Waiting for you (${(r.waiting || []).length})</button>` : ""}</div></section>`;
      B.browseWords([{ label: "Everything", on: !genre, pick: () => { genre = null; draw(); } }].concat(dGenres.map((x) => ({ label: x, on: x === genre, pick: () => pickGenre(x) }))));
      if (!described && dRows[0] && dRows[0].items[0]) {
        described = true;
        const own = ownAsks(r, "Manga")[0];
        B.wireDescribe((own && B.items[own.id]) || dRows[0].items[0], { describe: (c) => (c && c._ask ? B.askSay(c) : describe(c)), art: (c) => (c && (c.banner || c.cover)) || "" });
      }
    };
    const wall = (name, items) => `<section class="rowx"><h3>${esc(name)}</h3>${items.length ? `<div class="grid rqwall">${items.map(card).join("")}</div>` : `<div class="wrap empty">Nothing in ${esc(name)} right now.</div>`}</section>`;
    const pickGenre = async (g) => {
      genre = g; genreItems = null; draw();
      const r = await api("GET", "manga/genre?g=" + enc(g)).catch(() => ({ items: [] }));
      if (B.alive(nav) && genre === g) { genreItems = r.items || []; draw(); }
    };
    const openList = (which) => {
      const r = req && typeof req === "object" ? req : { mine: [], waiting: [], others: [] }, w = which === "waiting", items = w ? r.waiting || [] : mineOf(r);
      const p = B.side(`<h3>${w ? "Waiting for you" : "Your manga asks"} (${items.length})</h3>`
        + B.rqLines(items.map((x) => reqLine(x, w)), false, w ? "Nobody is waiting on you right now." : "Nothing asked for yet. Click a cover to see the manga and ask for it."));
      p.onclick = (e) => rows.onclick(e, p, which);
    };
    const lists = async () => {
      try { req = await api("GET", "manga/requests"); } catch (e) { if (!req) B.toast(B.say(e)); }
      if (B.alive(nav)) draw();
    };
    rows.onclick = async (e, panel, which) => {
      const l = e.target.closest("[data-mlist]");
      if (l) return openList(l.dataset.mlist);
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
    const admin = B.me.admin;
    rows.innerHTML = `<div id="bsplit">${B.spinner("rows")}</div>`;
    let d = null, req = null, picked = null, described = null;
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
        if ((r.items || []).length && r.key !== "series") out.push({ id: r.key, title: r.title, items: r.items, ranked: r.ranked });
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
        const items = (l.items || []).filter((c) => !c.have);
        return B.row(l.title, items.map((c, i) => card(c, i, l.ranked)));
      }).join("") + B.rqPillsRow("Your book asks", asks);
      const genres = (d.rows || []).flatMap((x) => x.genres || []);
      if (genres.length) B.browseWords([{ label: "Everything", on: true }].concat(genres.map((g) => ({ label: g.name, href: `#/bookgenre/${enc(g.slug)}?name=${enc(g.name)}` })), [{ label: "More choices", href: "#/bookgenre/all" }]));
      if (!described) {
        described = B.wireRqCoverTop(describe, (c) => (c.cover ? outPic(c.cover) : ""));
        const first = $("#bsplit [data-id]");
        if (first) described(B.items[first.dataset.id]);
      }
    };
    const lists = async () => {
      try { req = await api("GET", "requests"); } catch (e) { if (!req) B.toast(B.say(e)); }
      if (B.alive(nav)) draw();
    };
    const shelves = async () => {
      try { d = await api("GET", "discover"); } catch (e) { if (B.alive(nav)) $("#bsplit").innerHTML = B.loadFail(e, "The book lists didn't load"); return; }
      if (B.alive(nav)) draw();
    };
    rows.onclick = async (e) => {
      const pick = e.target.closest("#bsplit [data-rqpick]");
      if (pick) { picked = pick.dataset.rqpick || null; return draw(); }
      const b = e.target.closest("button");
      if (!b) return;
      if (b.dataset.bq != null) return BQ.quick(b, () => shelves());
      await B.busy(b, async () => {
        if (b.dataset.yes) await api("POST", "answer", { id: b.dataset.yes, yes: true });
        if (b.dataset.no) await api("POST", "answer", { id: b.dataset.no, yes: false });
        if (b.dataset.retry) await api("POST", "retry/" + enc(b.dataset.retry));
        if (b.dataset.forget) await api("DELETE", "request/" + enc(b.dataset.forget));
        lists();
      });
    };
    shelves();
    await lists();
    B.every(10000, () => { lists().catch(() => {}); });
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
  B.bookCard = (c) => { BQ.cards[c.key] = c; return BQ.card(c, false); };
  B.bookPicture = outPic;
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
