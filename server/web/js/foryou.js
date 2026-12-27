/* Glowfin web: Requests > For you and Browse (Ben 2026-12-26, "feel like its own portal"). The same two pages as the TV
   and phone app (RequestsForYou.kt, RequestsBrowse.kt). Tower picks the titles and says why (server/benflix_foryou.py). */
"use strict";

// ---------- Browse: six pictures to pick from, and a line of plain words under them ----------
// On a computer they stand where the top describes a title, and give way to it while you're on the covers. On a phone
// they are simply the first thing on the page.
B.browseHead = (kind) => `<div class="rqhead6"><div class="rqkinds">${B.RQ_KINDS.filter(([k]) => (k !== "books" && k !== "manga") || B.booksTab).map(([k, name]) =>
  `<a class="${k === kind ? "on" : ""}" href="#/requests?tab=${k}"${k === kind ? ' aria-current="page"' : ""}><span class="im" style="background-image:url('web/img/light/${k}.webp')"></span><b>${name}</b></a>`).join("")}</div><div class="rqwords" id="rqwords"></div></div>`;
// words: [{ label, on, pick() or href }]
B.browseWords = (words) => {
  const box = $("#rqwords");
  if (!box) return;
  const at = box.scrollLeft;
  box.innerHTML = words.map((w, i) => (w.href ? `<a class="chip" href="${esc(w.href)}">${esc(w.label)}</a>` : `<button class="chip ${w.on ? "on" : ""}" data-w="${i}">${esc(w.label)}</button>`)).join("");
  box.scrollLeft = at;
  box.onclick = (e) => {
    const b = e.target.closest("[data-w]"), w = b && words[+b.dataset.w];
    if (!w || !w.pick) return;
    w.pick();
    const now = $(`#rqwords [data-w="${b.dataset.w}"]`);
    if (now) now.focus({ preventScroll: true });
  };
};
B.wireBrowseHead = () => {
  const stage = $(".choosing"), page = B.page();
  if (!stage || B.touchScreen()) return;
  let timer;
  const rows = $("#rows");
  const move = (e) => {
    if (stage.classList.contains("alone")) return;
    const card = rows.contains(e.target) && e.target.closest("[data-id]"), up = !rows.contains(e.target) && stage.contains(e.target);
    if (!card && !up) return;
    clearTimeout(timer);
    // (a moment's rest first, so crossing the covers on the way to a button doesn't take the button away)
    timer = setTimeout(() => stage.classList.toggle("choosing", up), e.type === "focusin" ? 0 : up ? 120 : 300);
  };
  page.addEventListener("mouseover", move);
  page.addEventListener("focusin", move);
  B.onLeave(() => { clearTimeout(timer); page.removeEventListener("mouseover", move); page.removeEventListener("focusin", move); });
};

// ---------- See all: every long row in Requests opens as a wall in the same place (Back closes it) ----------
const SEE_ALL_FROM = 12;
B.wireSeeAll = (nav) => {
  const rows = $("#rows");
  if (!rows) return;
  const mark = () => rows.querySelectorAll(".rowx:not([data-all]):not(.askrow)").forEach((r) => {
    const strip = $(".strip", r), h = $("h3", r);
    if (!strip || !h) return;
    r.dataset.all = "1";
    if (strip.querySelector(".top10") || strip.children.length < SEE_ALL_FROM || $(".more", h)) return;
    h.insertAdjacentHTML("beforeend", '<button class="more" data-rqall>See all</button>');
  });
  const seen = new MutationObserver(mark);
  seen.observe(rows, { childList: true, subtree: true });
  mark();
  let was = 0;
  const close = () => {
    const wall = $("#rqall");
    if (!wall) return;
    wall.remove();
    rows.classList.remove("showall");
    rows.scrollTop = was;
  };
  const click = (e) => {
    if (e.target.closest("[data-rqallback]")) return history.back();
    const b = e.target.closest("[data-rqall]");
    if (!b) return;
    const row = b.closest(".rowx"), name = row.querySelector("h3").firstChild.textContent;
    was = rows.scrollTop;
    rows.classList.add("showall");
    rows.insertAdjacentHTML("afterbegin", `<section class="rowx" id="rqall" data-all="1"><h3><button class="chip" data-rqallback>${B.I("left")} Back</button>${esc(name)}</h3><div class="grid rqwall">${[...$(".strip", row).children].map((c) => c.outerHTML).join("")}</div></section>`);
    rows.scrollTop = 0;
    if (!document.body.classList.contains("locked-top")) $("#rqall").scrollIntoView();
    history.pushState({ rqall: 1 }, "", location.href);
  };
  rows.addEventListener("click", click);
  window.addEventListener("popstate", close);
  B.onLeave(() => { seen.disconnect(); window.removeEventListener("popstate", close); });
};

// ---------- For you ----------
const youWait = (ms) => new Promise((ok) => setTimeout(ok, ms));
const youMine = (what) => `${what} for ${B.me.name}`;
// "today", "yesterday", "on Tuesday" or "on December 3"
const dayAsked = (stamp) => {
  const d = new Date(stamp || "");
  if (isNaN(d)) return "";
  const today = new Date(), day = Math.round((new Date(today.toDateString()) - new Date(d.toDateString())) / 864e5);
  return day <= 0 ? "today" : day === 1 ? "yesterday" : "on " + d.toLocaleDateString("en-US", day < 7 ? { weekday: "long" } : { month: "long", day: "numeric" });
};
const missingOf = (s) => s.parts.filter((p) => !p.have && !p.asked);
// Long lists are picked from one by one: nobody wants 36 movies by one press
const MOST_AT_ONCE = 3;
// The music catalogue sends its covers small: this is the same one, big enough for the top
const bigCover = (url) => (url || "").replace(/\/(56x56|120x120|250x250)-/, "/500x500-");

B.forYouTab = async (nav) => {
  const touch = B.touchScreen(), rows = $("#rows");
  const st = { d: null, arrived: [], asks: [], songs: [], books: [], failed: false };
  const gone = new Set();
  let described = false;
  const tell = (body) => B.call("POST", "api/requests/foryou/no", body).catch(() => {});
  const describe = (x) => {
    if (!x) return "";
    if (x._ask) return B.askSay(x);
    const y = x._you;
    if (!y) return B.rqDescribe(x);
    return `<div class="dt-name"><div class="t why">${esc(y.reason)}</div></div><div class="youname">${esc(y.title)}</div>
      <div class="meta">${y.facts.filter(Boolean).map((f) => `<span>${esc(String(f))}</span>`).join("")}</div><div class="ov">${esc(y.story || "")}</div>`;
  };
  const art = (x) => (!x ? "" : x._ask ? x.art : x._you ? x._you.art : B.tmdbImg(x.backdropPath, "w1280"));

  // ---- one kind of card each: B.items holds what the top says about it
  const pickCard = (p) => {
    const html = B.askCard(p), kept = B.ageKept(p.mediaType + ":" + p.id);
    p._you = { reason: p.reason, title: p.title || p.name || "", art: B.tmdbImg(p.backdropPath, "w1280") || B.tmdbImg(p.posterPath, "w500"), story: p.overview,
      facts: [p.mediaType === "tv" ? "Show" : "Movie", (p.releaseDate || p.firstAirDate || "").slice(0, 4), kept && kept.a, p.voteAverage ? "★ " + p.voteAverage.toFixed(1) : ""] };
    return html.replace("<button ", `<button data-pickid="${esc(p.mediaType)}:${esc(p.id)}" `);
  };
  const setCard = (s) => {
    const miss = missingOf(s), first = miss[0];
    // The four that say most: the ones you have next to the first one missing
    const at = Math.max(0, Math.min(s.parts.indexOf(first) - 2, s.parts.length - 4)), four = s.parts.slice(at, at + 4);
    B.items["set:" + s.key] = { _you: { reason: s.reason, title: s.title, facts: [`You have ${s.have} of ${s.total}`, miss.length === 1 ? "1 missing" : miss.length + " missing"], story: first ? `Missing: ${miss.slice(0, 3).map((p) => p.title + (p.year && !p.season ? ` (${p.year})` : "")).join(", ")}${miss.length > 3 ? " and more" : ""}.` : "",
      art: B.tmdbImg((first || {}).backdropPath || (s.parts.find((p) => p.backdropPath) || {}).backdropPath, "w1280") || B.tmdbImg((first || s.parts[0]).posterPath, "w500") } };
    return `<button class="setcard" data-set="${esc(s.key)}" data-id="set:${esc(s.key)}" title="${esc(s.title)}"><span class="four">${four.map((p) => `<i class="${p.have ? "" : "gap"}"${p.posterPath ? ` style="background-image:url('${B.tmdbImg(p.posterPath, "w185")}')"` : ""}></i>`).join("")}</span><span class="nm"><b>${esc(s.title)}</b><small>${s.have} of ${s.total}</small></span></button>`;
  };
  const songCard = ({ song, from }) => {
    const id = "song:" + song.id;
    B.items[id] = { _you: { reason: from.played ? `Because you play ${from.artist}` : `Because you have music by ${from.artist}`, title: song.title, facts: ["Song", song.artist, song.album], story: "Click to hear 30 seconds and ask for it.", art: bigCover(song.cover) } };
    return B.songCard(song).replace('<button class="poster"', `<button class="poster" data-id="${id}"`);
  };
  const bookCard = ({ book, reason }) => {
    const id = "book:" + book.key;
    B.items[id] = { _you: { reason, title: book.name, facts: ["Book", book.author, book.year], story: book.desc || "", art: B.bookPicture(book.cover) } };
    return B.bookCard(book).replace('<a class="poster bk"', `<a class="poster bk" data-id="${esc(id)}"`);
  };

  const picks = () => {
    const seen = new Set();
    return st.arrived.concat((st.d && st.d.picks) || []).filter((p) => { const k = p.mediaType + ":" + p.id; return !gone.has(k) && !B.isExplicit(p) && !seen.has(k) && seen.add(k); });
  };
  const sets = () => ((st.d && st.d.sets) || []).filter((s) => !gone.has(s.key) && missingOf(s).length);
  const firstCard = (p) => {
    const s = B.rqStatus(p), here = s.k === "here";
    return `<section class="youfirst"><button data-ask="${esc(p.mediaType)}:${esc(p.id)}" data-pickid="${esc(p.mediaType)}:${esc(p.id)}"><span class="im" style="background-image:url('${B.tmdbImg(p.backdropPath, "w780") || B.tmdbImg(p.posterPath, "w500")}')"></span><span class="why">${esc(p.reason)}</span><b>${esc(p.title || p.name || "")}</b><span class="btn white">${here ? "Open" : s.k === "nyet" || s.k === "out" ? "Ask for it" : esc(s.w)}</span></button></section>`;
  };
  const draw = () => {
    if (!B.alive(nav)) return;
    const ps = picks(), d = st.d;
    const waiting = !d && !st.failed ? `<section class="rowx"><h3>${esc(youMine("Movies and shows"))}</h3>${B.spinner("rows")}</section>` : "";
    const note = st.failed && !ps.length ? `<div class="wrap note">Your picks aren't ready yet. Tower is still working on them, and they show up here by themselves. <button class="btn small" data-youagain>Try again</button></div>` : "";
    const cards = ps.map(pickCard), at = rows.scrollTop;
    const html = (touch && ps.length ? firstCard(ps[0]) : "") + waiting + note
      + B.row(d && d.standIn ? "Popular until your own picks are ready" : d && d.new ? "Popular picks to start with" : youMine("Movies and shows"), touch ? cards.slice(1) : cards)
      + B.row("Finish what you started", sets().map(setCard))
      + B.row(youMine("Music"), st.songs.map(songCard)) + B.row(youMine("Books"), st.books.map(bookCard))
      + B.askWides(st.asks).replace("Your asks", "On the way to you");
    if (html === draw.was) return;
    draw.was = html;
    rows.innerHTML = html;
    rows.scrollTop = at;
    const first = rows.querySelector("[data-id]");
    if (!described && first && (d || st.failed)) {
      described = true;
      B.wireDescribe(B.items[first.dataset.id], { describe, art });
    }
    const top = $("#doorTop");
    if (top) top.hidden = !first && !waiting;
  };

  // ---- the parts, each as it arrives
  // Popular titles straight from the request server, until Tower has this person's own picks
  const popular = async () => {
    const lists = await Promise.all([["/discover/movies?page=1", "movie"], ["/discover/tv?page=1", "tv"]].map(([path, mediaType]) =>
      B.seerr(path).then((r) => (r.results || []).map((x) => ({ ...x, mediaType })), () => [])));
    const picks = lists[0].flatMap((x, i) => [x, lists[1][i]]).concat(lists[1].slice(lists[0].length))
      .filter((x) => x && x.posterPath && !((x.mediaInfo || {}).status > 1)).slice(0, 24)
      .map((x) => ({ ...x, reason: "A lot of people are watching this right now" }));
    return picks.length ? { standIn: true, picks, sets: [] } : null;
  };
  // Keeps asking until this person's own picks are here (Tower may be busy, or a version behind)
  let asking = 0;
  const loadPicks = async () => {
    const mine = ++asking;
    for (let i = 0; B.alive(nav) && mine === asking; i++) {
      const now = await B.call("GET", "api/requests/foryou").catch(() => null), good = now && Array.isArray(now.picks);
      if (mine !== asking) return;
      if (good && !now.building) { st.d = now; st.failed = false; return draw(); }
      if (!st.d) { st.d = await popular(); st.failed = !st.d; draw(); }
      await youWait(good && i < 45 ? 4000 : 20000);
    }
  };
  const loadAsks = async () => {
    const me = await B.seerrMe();
    if (!me || !me.active) return;
    const mine = await B.seerr(`/request?take=40&skip=0&sort=added&requestedBy=${me.jellyseerrUserId}`);
    const named = await B.seerrNamed(mine);
    st.arrived = named.filter((r) => (r.media || {}).status === 5 && r.status !== 3 && B.askNews(r)).slice(0, 3).map((r) => {
      const m = r.media, day = dayAsked(r.createdAt);
      return { id: +m.tmdbId, mediaType: r.type, title: m.title || m.name, overview: m.overview, posterPath: m.poster, backdropPath: m.backdrop, releaseDate: m.year ? m.year + "-01-01" : "", mediaInfo: { status: 5 }, reason: `It's here. You asked for it${day ? " " + day : ""}.` };
    });
    st.asks = named.filter(B.askNews).map(B.askWideOf).filter((c) => c.where.m !== "stuck" && c.where.p < 4);
    draw();
  };
  const loadSongs = async () => {
    const d = await B.call("GET", "api/music/discover");
    const each = (d.because || []).map((b) => (b.songs || []).filter((s) => !s.have && s.cover).slice(0, 6).map((song) => ({ song, from: b })));
    const seen = new Set();
    st.songs = [0, 1, 2, 3, 4, 5].flatMap((i) => each.map((l) => l[i]).filter(Boolean)).filter((x) => !seen.has(x.song.id) && seen.add(x.song.id)).slice(0, 20);
    draw();
  };
  const loadBooks = async () => {
    if (!B.booksTab) return;
    const d = await B.call("GET", "api/books/discover"), of = (key) => ((d.rows || []).find((r) => r.key === key) || {}).items || [], seen = new Set();
    st.books = of("series").map((book) => ({ book, reason: book.line ? `Next for you: ${book.line}` : "Next in a series you read" }))
      .concat(of("authors").map((book) => ({ book, reason: `Because you read ${book.author}` })))
      .filter(({ book }) => !book.have && book.cover && !seen.has(book.key) && seen.add(book.key)).slice(0, 20);
    draw();
  };

  // ---- a set, in a panel: what you have, what's missing, and one button for the rest
  const askPart = (p) => B.seerr("/request", "POST", p.mediaType === "movie" ? { mediaType: "movie", mediaId: p.id } : { mediaType: "tv", mediaId: p.id, seasons: p.season ? [p.season] : "all" });
  const openSet = (key) => {
    const s = sets().find((x) => x.key === key);
    if (!s) return;
    const miss = missingOf(s), all = miss.length <= MOST_AT_ONCE;
    const cover = (p) => {
      const words = p.have ? "You have it" : p.asked ? "Asked for" : "Missing";
      const pic = `<span class="im" ${p.posterPath ? `style="background-image:url('${B.tmdbImg(p.posterPath)}')"` : ""}></span><small>${esc([p.year, words].filter(Boolean).join(" · "))}</small>`;
      return p.have && !p.season ? `<a class="setpart" href="#/ask/${esc(p.mediaType)}/${+p.id}" title="${esc(p.title)}">${pic}</a>` : `<button class="setpart ${p.have ? "" : "gap"}" data-ask="${esc(p.mediaType)}:${+p.id}" title="${esc(p.title)}">${pic}</button>`;
    };
    const p = B.side(`<h3>${esc(s.title)}</h3><p class="dim">You have ${s.have} of ${s.total}. ${esc(s.reason)}</p>
      <div class="acts" style="justify-content:flex-start;margin:14px 0 18px">${all ? `<button class="btn white" data-setall>${miss.length === 1 ? "Ask for the missing one" : miss.length === 2 ? "Ask for both" : `Ask for all ${miss.length}`}</button>` : ""}<button class="btn ghost" data-setno>Not for me</button></div>
      <div class="setparts">${s.parts.map(cover).join("")}</div>`);
    $("[data-setno]", p).onclick = () => { B.closeAll(); no(s.key, s.title); };
    const go = $("[data-setall]", p);
    if (go) go.onclick = () => B.busy(go, async () => {
      let asked = 0, last = null;
      for (const x of miss) {
        // (409 = someone asked for it already, which is just as good)
        try { await askPart(x); x.asked = true; asked++; } catch (e) { if (e.status === 409) { x.asked = true; asked++; } else last = e; }
      }
      B.cache["seerr-mine"] = null;
      if (!asked && last) throw last;
      if (!last) tell({ key: s.key, asked: true });
      B.closeAll();
      draw();
      loadAsks().catch(() => {});
      return last ? `Asked for ${asked} of ${miss.length}. The rest didn't go through, so try those again.` : `Asked for ${miss.length === 1 ? miss[0].title : `all ${miss.length}`}. You can follow it in ${B.me.admin ? "Manage" : "Your asks"}.`;
    });
  };
  // "Not for me" on a title or a set: gone at once, with a way back
  const no = (key, title) => {
    gone.add(key);
    tell({ key, title });
    draw();
    B.toast(`${title || "That one"} won't come back.`);
  };
  B.forYouNo = (key) => { const x = B.items["s" + key.replace(":", "")] || {}; no(key, x.title || x.name || ""); };
  B.onLeave(() => { B.forYouNo = null; });

  const click = (e) => {
    const s = e.target.closest("[data-set]"), song = e.target.closest("[data-msong]");
    if (s) return openSet(s.dataset.set);
    if (song) {
      const d = song.dataset;
      return B.songPanel(d, async (kind) => {
        await B.call("POST", "api/music/request", { kind, id: +(kind === "song" ? d.msong : d.malbum) });
        B.previewStop();
        st.songs.forEach((x) => { if (String(x.song.id) === d.msong) x.song.asked = "Asked for"; });
        B.closeAll();
        draw();
        const name = kind === "song" ? d.mname : d.maname;
        return B.me.admin ? `Asked for ${name}. You can follow it in Manage.` : `Asked Ben for ${name}. He says yes before it downloads.`;
      });
    }
    if (e.target.closest("[data-youagain]")) loadPicks();
  };
  rows.addEventListener("click", click);
  rows.innerHTML = B.spinner("rows");
  loadAsks().catch(() => {});
  loadSongs().catch(() => {});
  loadBooks().catch(() => {});
  await loadPicks();
};
