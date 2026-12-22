/* Glowfin web: titles open in place (New UI 1, Ben 2026-12-21: "Yes to all"). On Home, Movies, Shows and Anime a movie
   or show opens without leaving the page, the same as on the TV and phone. On a computer its picture grows, a line of
   buttons and one line of episodes appear under its story, and the row you were on slides down but stays, so another
   cover in it is one click away. On phones and tablets a panel opens right under the row. Cast, watch order, extras and
   more like this stay on the title's own page: "Full page", or a click with Ctrl held. Kids keeps the title pages.
   Everything sits in one closure: the web scripts share one scope. */
"use strict";

(() => {
  // The page you're on ({ top, rows, show }), the title that is open on it, and the one to open again after its video
  let page = null, now = null, again = null, early = null, leaveTimer = 0;
  const POPUP = ".shade, .modal, .side, .menu-card, .dropdown";
  const phoneSize = () => !page || getComputedStyle(page.top).display === "none";
  const rowName = (row) => (((row && row.querySelector("h3")) || {}).textContent || "").trim();
  const opens = (card) => /^#\/(movie|show)\//.test(card.getAttribute("href") || "") && /^(Movie|Series|Episode)$/.test((B.items[card.dataset.id] || {}).Type || "");
  const partWay = (x) => !!x && ((x.UserData || {}).PlaybackPositionTicks || 0) > 0 && (x.Type !== "Movie" || !(x.UserData || {}).Played);
  const timeLeft = (x) => (partWay(x) && x.RunTimeTicks ? `${B.len(B.minutes(Math.max(0, x.RunTimeTicks - x.UserData.PlaybackPositionTicks)))} left` : "");

  B.titleOpen = () => !!now;

  // ---------- what the opened title shows ----------
  const playLabel = (t) => {
    const x = t.play, word = partWay(x) ? "Resume" : "Play";
    if (!t.isShow || !x) return word;
    return `${word} ${x.ParentIndexNumber === 0 ? String(x.EpisodeName || x.Name || "the movie").slice(0, 28) : `S${x.ParentIndexNumber} E${x.IndexNumber}`}`;
  };
  const buttons = (t) => {
    const x = t.play, ud = t.full.UserData || {}, left = timeLeft(x), pct = partWay(x) ? (x.UserData || {}).PlayedPercentage || 0 : 0;
    const noTrailer = t.known && !(t.full.LocalTrailerCount || (t.full.RemoteTrailers || []).length);
    const small = (op, icon, word, id, off) => `<button type="button" class="opb${off ? " off" : ""}" data-op="${op}"${id ? ` id="${id}"` : ""}${off ? ` aria-disabled="true" title="${esc(off)}"` : ""}><i>${I(icon)}</i><span>${esc(word)}</span></button>`;
    return `<button type="button" class="opb opplay" data-op="play"><i>${I("play")}<b>${esc(playLabel(t))}</b>${left ? `<em>${esc(left)}</em>` : ""}${pct ? `<u style="width:${Math.max(2, Math.min(100, pct))}%"></u>` : ""}</i></button>`
      + small("trailer", "trailer", "Trailer", "", noTrailer ? "No trailer for this one yet" : "")
      + small("list", ud.IsFavorite ? "check" : "plus", "My List")
      + small("rate", "thumb", B.rateLabel(t.full), "bRate")
      + `<a class="opb" href="${esc(t.href)}" data-op="page"><i>${I("right")}</i><span>Full page</span></a>`
      + (t.phone ? "" : small("close", "x", "Close"));
  };
  const episodes = (t) => {
    if (!t.isShow) return "";
    if (!t.episodes) return `<div class="strip">${'<i class="opep wait"><span class="th"></span></i>'.repeat(8)}</div>`;
    const season = t.seasons.find((s) => s.Id === t.season), count = t.seasons.filter((s) => s.IndexNumber !== 0).length;
    const name = season ? (season.IndexNumber === 0 ? "Specials" : season.Name) : "";
    const tiles = t.episodes.map((e) => {
      const ud = e.UserData || {}, src = B.thumb(e, 420), pct = ud.PlayedPercentage && !ud.Played ? Math.min(100, ud.PlayedPercentage) : 0;
      const soon = e.LocationType === "Virtual";
      const no = e.ParentIndexNumber === 0 || e.IndexNumber == null ? "" : `E${e.IndexNumber} · `;
      return `<${soon ? "span" : "a"} class="opep${t.play && e.Id === t.play.Id ? " on" : ""}${soon ? " soon" : ""}"${soon ? "" : ` href="#/play/${esc(e.Id)}?resume=1"`} data-ep="${esc(e.Id)}" title="${esc(e.Name || "")}">
        <span class="th">${src ? `<img src="${src}" alt="" loading="lazy" decoding="async">` : ""}${pct ? `<u style="width:${pct}%"></u>` : ""}${ud.Played ? `<b class="seen">${I("check")}</b>` : ""}</span>
        <span class="nm">${esc(no + (e.Name || ""))}</span></${soon ? "span" : "a"}>`;
    }).join("");
    if (!tiles && !name) return "";
    return `${t.phone ? "" : `<button class="arrow l" data-scroll="-1" aria-label="Scroll left">${I("left")}</button>`}<div class="strip">${name ? `<button type="button" class="opep opseason" data-op="season"${t.seasons.length > 1 ? "" : " disabled"}><b>${esc(name)}</b><small>${t.seasons.length > 1 ? `of ${count}, change` : "the only one"}</small></button>` : ""}${tiles}</div>${t.phone ? "" : `<button class="arrow r" data-scroll="1" aria-label="Scroll right">${I("right")}</button>`}`;
  };

  const paintButtons = (t) => {
    const box = t.box && t.box.querySelector(".opbtns");
    if (!box) return;
    const on = box.contains(document.activeElement) ? document.activeElement.dataset.op : null;
    const html = buttons(t);
    if (box.dataset.html === html) return;
    box.innerHTML = html; box.dataset.html = html;
    const back = on && box.querySelector(`[data-op="${on}"]`);
    if (back) back.focus({ preventScroll: true });
  };
  const paintEpisodes = (t) => {
    const line = t.box && t.box.querySelector(".opeps");
    if (!line) return;
    line.innerHTML = episodes(t);
    line.hidden = !line.innerHTML;
    // The one before the episode you're up to stays in sight, so you can see there is more that way
    const strip = line.querySelector(".strip"), on = line.querySelector(".opep.on");
    if (strip && on && on.previousElementSibling) strip.scrollTo({ left: Math.max(0, on.previousElementSibling.offsetLeft - parseFloat(getComputedStyle(strip).paddingLeft)), behavior: "instant" });
    if (strip) { line.classList.toggle("at0", strip.scrollLeft < 8); line.classList.toggle("atend", strip.scrollLeft + strip.clientWidth >= strip.scrollWidth - 8); }
  };

  // ---------- asking Tower for the rest (the card alone already draws the title at once) ----------
  const load = async (t) => {
    const u = B.uid(), here = () => now === t;
    const full = B.get(`/Users/${u}/Items/${t.id}?Fields=${B.FIELDS},RemoteTrailers,LocalTrailerCount`).then((x) => {
      if (!here() || !x) return;
      t.full = x; t.known = true;
      if (!t.isShow) t.play = x;
      paintButtons(t);
    }).catch(() => {});
    if (!t.isShow) return full;
    const [all, seasons] = await Promise.all([
      B.get(`/Shows/${t.id}/Episodes?userId=${u}&IsMissing=false&EnableUserData=true&EnableImages=false&Fields=SpecialEpisodeNumbers`).then((r) => r.Items || []).catch(() => []),
      B.get(`/Shows/${t.id}/Seasons?userId=${u}`).then((r) => r.Items || []).catch(() => []),
    ]);
    if (!here()) return;
    t.order = B.storyOrder ? B.storyOrder(all) : [];
    // The same choice as on the show's own page: the episode of the card while you're part way through it, else the next one
    const next = B.pickNextEpisode(all);
    if (!t.pinned) {
      const card = t.it.Type === "Episode" ? all.find((e) => e.Id === t.it.Id) : null;
      const at = (e) => String(((e && e.UserData) || {}).LastPlayedDate || "");
      t.play = partWay(card) && !(partWay(next) && next.Id !== card.Id && at(next) > at(card)) ? card : next || card || all[0] || null;
    }
    t.ready = true;
    t.seasons = seasons;
    const mine = t.play && all.find((e) => e.Id === t.play.Id);
    t.season = (mine && mine.SeasonId) || (seasons.find((s) => s.IndexNumber > 0) || seasons[0] || {}).Id;
    paintButtons(t);
    await season(t);
  };
  const season = async (t) => {
    const want = t.season;
    t.episodes = null;
    paintEpisodes(t);
    const list = want ? await B.get(`/Shows/${t.id}/Episodes?userId=${B.uid()}&SeasonId=${want}&Fields=PremiereDate,UserData&EnableImages=true`).then((r) => r.Items || []).catch(() => []) : [];
    if (now !== t || t.season !== want) return;
    t.episodes = list;
    paintEpisodes(t);
  };

  // ---------- pressing things ----------
  const playEpisode = (t, id) => {
    const href = `#/play/${id}?resume=1`;
    // Ben 2026-11-22: a movie comes right before this episode and you haven't seen it? Ask once (as on the show's page)
    const movie = t.order && B.story ? B.story.movieBefore(t.order, id) : null;
    if (movie) B.story.askFirst(movie, href); else B.go(href);
  };
  const press = async (t, e) => {
    const ep = e.target.closest("a.opep[data-ep]");
    if (ep) {
      if (e.ctrlKey || e.metaKey || e.shiftKey) return;
      e.preventDefault();
      playEpisode(t, ep.dataset.ep);
      return;
    }
    const el = e.target.closest("[data-op]");
    if (!el || el.dataset.op === "page") return;
    e.preventDefault();
    const op = el.dataset.op;
    if (op === "close") return close(e.detail === 0);
    if (op === "play") {
      if (t.loading && (!t.play || (t.isShow && !t.ready && !t.pinned))) await t.loading;
      if (now !== t) return;
      if (!t.play) return B.toast("No episodes on Glowfin yet.");
      return t.isShow ? playEpisode(t, t.play.Id) : B.go(`#/play/${t.play.Id}${partWay(t.play) ? "?resume=1" : ""}${cut(t.full)}`);
    }
    if (op === "season") {
      return B.dropdown(el, t.seasons.map((s) => ({ value: s.Id, label: s.IndexNumber === 0 ? "Specials" : s.Name })), t.season, (v) => { if (now === t && v !== t.season) { t.season = v; season(t); } });
    }
    // The rest is about the whole title, so it waits for Tower's own answer about it
    if (!t.known && t.loading) await t.loading;
    if (now !== t) return;
    if (op === "trailer") return B.trailer(t.full);
    if (op === "rate") return B.rate(t.full);
    if (op === "list") return B.busy(null, async () => { await B.toggleList(t.full); paintButtons(t); });
  };
  // A movie with more than one version plays the one picked on its own page
  const cut = (it) => {
    const cuts = (it.MediaSources || []).filter((x) => x.Id);
    let id = null; try { id = localStorage.getItem("glowfin.cut." + it.Id); } catch (e) {}
    return cuts.length > 1 && cuts.some((c) => c.Id === id) ? `${partWay(it) ? "&" : "?"}source=${enc(id)}` : "";
  };

  // ---------- opening and closing ----------
  const mark = (t, on) => {
    if (t.card) t.card.classList.toggle("opened", on);
    if (t.row) t.row.classList.toggle("openrow", on);
  };
  const open = (card, byKeys) => {
    const it = B.items[card.dataset.id], row = card.closest(".rowx"), before = now;
    if (!page || !it || !row) return;
    const t = {
      it, card, row, href: card.getAttribute("href"), phone: phoneSize(), isShow: it.Type !== "Movie",
      id: it.Type === "Episode" ? it.SeriesId : it.Id, pinned: /[?&]pick=1/.test(card.getAttribute("href") || ""),
      full: it.Type === "Episode" ? { Id: it.SeriesId, Name: it.SeriesName, UserData: {} } : it, play: it.Type === "Series" ? null : it,
      seasons: [], episodes: null, box: null,
    };
    if (before) mark(before, false);
    now = t;
    again = { hash: location.hash, id: it.Id, row: rowName(row) };
    mark(t, true);
    document.body.classList.add("title-open");
    if (t.phone) {
      if (before && before.box) before.box.remove();
      panel(t);
    } else {
      page.show(it);
      let dock = $("#opdock");
      if (!dock) {
        page.top.insertAdjacentHTML("afterend", `<div id="opdock"><div class="opin"><div class="opbtns"></div><div class="opeps rowx"></div></div></div>`);
        dock = $("#opdock");
        dock.addEventListener("click", (e) => { if (now) press(now, e); });
        void dock.offsetWidth;
      }
      dock.classList.add("on");
      t.box = dock;
      paintButtons(t);
      paintEpisodes(t);
      if (!before || before.row !== row) page.rows.scrollTo({ top: row.offsetTop - 4, behavior: before ? "smooth" : "instant" });
      page.at = row.offsetTop - 4;
      if (byKeys) { const p = dock.querySelector(".opplay"); if (p) p.focus({ preventScroll: true }); }
    }
    t.loading = load(t);
  };
  const close = (byKeys) => {
    const t = now;
    if (!t) return;
    now = null; again = null;
    clearTimeout(leaveTimer);
    mark(t, false);
    document.body.classList.remove("title-open");
    if (t.phone) t.box.remove(); else t.box.classList.remove("on");
    if (byKeys && t.card.isConnected) t.card.focus({ preventScroll: true });
  };

  // Phones and tablets: the picture, the words, the buttons and the episodes right under the row you tapped
  const panel = (t) => {
    const it = t.it, pic = B.backdrop(it, Math.min(1600, Math.ceil(innerWidth * (devicePixelRatio || 1) / 160) * 160));
    const el = document.createElement("section");
    el.className = "oppanel";
    el.innerHTML = `<div class="oppic">${pic ? `<img src="${pic}" alt="">` : ""}</div>
      <button type="button" class="opclose" data-op="close" aria-label="Close">${I("x")}</button>
      <div class="opwords"><div class="info">${B.describe(it)}</div><div class="opbtns"></div></div><div class="opeps at0"></div>`;
    el.addEventListener("click", (e) => { if (now === t) press(t, e); });
    t.row.after(el);
    t.box = el;
    // New UI 3: the page takes a deep shade from the cover you tapped
    const cover = t.card.querySelector("img");
    B.coverShade((cover && cover.currentSrc) || pic).then((c) => { if (c) el.style.setProperty("--shade", c); });
    paintButtons(t);
    paintEpisodes(t);
    // The row goes to the top, so the panel under it has the screen
    requestAnimationFrame(() => { if (now === t) page.rows.scrollTo({ top: t.row.offsetTop - 4, behavior: "smooth" }); });
  };

  // ---------- the page tells us it is ready (media.js, B.wireDescribe) ----------
  B.wireOpen = (top, rows, show) => {
    if (!rows || !top.dataset.open || (B.me && B.me.kids)) return;
    page = { top, rows, show, at: 0 };
    // Scrolling on to other rows closes it, like moving down does on the TV
    const onScroll = () => { if (now && !now.phone && Math.abs(rows.scrollTop - page.at) > 90) { page.at = rows.scrollTop; close(false); } };
    rows.addEventListener("scroll", onScroll, { passive: true });
    B.onLeave(() => {
      // Back from its video or its own page, the title is still open; any other page closes it
      const keep = now && (location.hash === again.hash || /^#\/(play|movie|show)\//.test(location.hash)) ? again : null;
      if (now) close(false);
      again = keep; page = null; early = null;
      document.body.classList.remove("title-open");
    });
    const want = early || (again && again.hash === location.hash ? again : null);
    early = null;
    if (!want) return;
    const cards = [...rows.querySelectorAll("a.poster[data-id]")].filter((a) => a.dataset.id === want.id && opens(a));
    const card = cards.find((a) => rowName(a.closest(".rowx")) === want.row) || cards[0];
    if (!card) { again = null; return; }
    open(card, false);
    // (after the page has put its own highlight on the first cover)
    setTimeout(() => { if (now && now.card === card && !now.phone) now.box.querySelector(".opplay").focus({ preventScroll: true }); });
  };
  // While a title is open, pointing at other covers changes nothing (the mouse passes them on its way to the buttons).
  // The keyboard's highlight does: on along the same row flips to that title, on to another row closes it.
  B.openHolds = (e, card) => {
    if (!now) return false;
    if (e.type !== "focusin" || now.phone || !card || card === now.card || !page.rows.contains(card)) return true;
    clearTimeout(leaveTimer);
    leaveTimer = setTimeout(() => {
      if (!now || document.activeElement !== card) return;
      if (card.closest(".rowx") === now.row && opens(card)) open(card, false); else close(false);
    }, 350);
    return true;
  };

  document.addEventListener("click", (e) => {
    if (e.defaultPrevented || e.button || e.ctrlKey || e.metaKey || e.shiftKey || e.altKey) return;
    const card = e.target.closest && e.target.closest("#doorTop[data-open] ~ .rows a.poster[data-id]");
    if (!card || !opens(card)) return;
    e.preventDefault();
    clearTimeout(leaveTimer);
    if (!page) { early = { id: card.dataset.id, row: rowName(card.closest(".rowx")) }; return; }
    if (!now || now.card !== card) return open(card, e.detail === 0);
    // The same cover again: with the keyboard it goes to Play, with a click or a tap it closes
    if (e.detail === 0 && !now.phone) { const p = now.box.querySelector(".opplay"); if (p) p.focus({ preventScroll: true }); } else close(false);
  });
  document.addEventListener("keydown", (e) => {
    if (!now || e.defaultPrevented || e.key !== "Escape" || $(POPUP)) return;
    const a = document.activeElement;
    if (a && a.closest && a.closest(".brail")) return;
    e.preventDefault();
    close(true);
  });
})();
