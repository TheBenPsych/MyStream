/* Glowfin web: console games open in place (New UI 4). On Games a console game opens without leaving the page, the same
   as on the TV and phone: a line of buttons appears under its story and the row you were on slides down but stays. On
   phones and tablets a panel opens right under the row. "Full page", or a click with Ctrl held, goes to its own page.
   The page hands over a "kind": what the card is, its buttons and its line of small pictures.
   Movies and shows did the same until Ben 2026-12-29: a click on their covers goes to the details page (trail.js).
   Everything sits in one closure: the web scripts share one scope. */
"use strict";

(() => {
  // The page you're on ({ top, rows, show, kind }), the title that is open on it, and the one to open again after its video
  let page = null, now = null, again = null, leaveTimer = 0;
  const POPUP = ".shade, .modal, .side, .menu-card, .dropdown";
  const phoneSize = () => !page || getComputedStyle(page.top).display === "none";
  const rowName = (row) => (((row && row.querySelector("h3")) || {}).textContent || "").trim();
  const opens = (card) => !!page.kind(card);

  B.titleOpen = () => !!now;

  // ---------- what stands there: the page's "kind" says it ----------
  const op = (name, icon, word, opt) => `<button type="button" class="opb${(opt || {}).off ? " off" : ""}" data-op="${name}"${(opt || {}).off ? ` aria-disabled="true" title="${esc(opt.off)}"` : ""}><i>${I(icon)}</i><span>${esc(word)}</span></button>`;
  const bigOp = (name, icon, word, left, pct) => `<button type="button" class="opb opplay" data-op="${name}"><i>${I(icon)}<b>${esc(word)}</b>${left ? `<em>${esc(left)}</em>` : ""}${pct ? `<u style="width:${Math.max(2, Math.min(100, pct))}%"></u>` : ""}</i></button>`;
  const pageOps = (t) => `<a class="opb" href="${esc(t.href)}" data-op="page"><i>${I("right")}</i><span>Full page</span></a>` + (t.phone ? "" : op("close", "x", "Close"));
  const kindButtons = (t) => t.kind.buttons(t.data).map((b, i) => (i ? op("k" + i, b.icon, b.word, b) : bigOp("k0", b.icon, b.word, b.left, b.pct))).join("") + pageOps(t);
  const kindLine = (t) => {
    if (!t.data) return t.kind.line ? `<div class="strip">${'<i class="opep wait"><span class="th"></span></i>'.repeat(8)}</div>` : "";
    t.line = (t.kind.line && t.kind.line(t.data)) || [];
    if (!t.line.length) return "";
    const tiles = t.line.map((x, i) => `<button type="button" class="opep${x.on ? " on" : ""}" data-li="${i}" title="${esc(x.name)}">
        <span class="th${x.img ? "" : " no"}">${x.img ? `<img src="${esc(x.img)}" alt="" loading="lazy" decoding="async">` : `<b class="big">${esc(x.no)}</b>`}${x.time ? `<small>${esc(x.time)}</small>` : ""}${x.pct ? `<u style="width:${x.pct}%"></u>` : ""}${x.seen ? `<b class="seen">${I("check")}</b>` : ""}</span>
        <span class="nm">${esc(x.name)}</span></button>`).join("");
    return `${t.phone ? "" : `<button class="arrow l" data-scroll="-1" aria-label="Scroll left">${I("left")}</button>`}<div class="strip">${tiles}</div>${t.phone ? "" : `<button class="arrow r" data-scroll="1" aria-label="Scroll right">${I("right")}</button>`}`;
  };
  const pressKind = async (t, e) => {
    const li = e.target.closest("[data-li]"), el = e.target.closest("[data-op]");
    if (li) { const x = t.line[+li.dataset.li]; return x && x.run(); }
    if (!el || el.dataset.op === "page") return;
    if (el.dataset.op === "close") return close(e.detail === 0);
    if (!t.data) await t.loading;
    const b = now === t && t.data && t.kind.buttons(t.data)[+el.dataset.op.slice(1)];
    if (!b) return;
    if (b.off) return B.toast(b.off);
    await B.busy(null, async () => { await b.run(); });
    if (now === t) paintButtons(t);
  };

  const paintButtons = (t) => {
    const box = t.box && t.box.querySelector(".opbtns");
    if (!box) return;
    const on = box.contains(document.activeElement) ? document.activeElement.dataset.op : null;
    const html = kindButtons(t);
    if (box.dataset.html === html) return;
    box.innerHTML = html; box.dataset.html = html;
    const back = on && box.querySelector(`[data-op="${on}"]`);
    if (back) back.focus({ preventScroll: true });
  };
  const paintEpisodes = (t) => {
    const line = t.box && t.box.querySelector(".opeps");
    if (!line) return;
    line.innerHTML = kindLine(t);
    line.hidden = !line.innerHTML;
    document.body.classList.toggle("no-line", line.hidden);
    // The one before yours stays in sight, so you can see there is more that way
    const strip = line.querySelector(".strip"), on = line.querySelector(".opep.on");
    if (strip && on && on.previousElementSibling) strip.scrollTo({ left: Math.max(0, on.previousElementSibling.offsetLeft - parseFloat(getComputedStyle(strip).paddingLeft)), behavior: "instant" });
    if (strip) { line.classList.toggle("at0", strip.scrollLeft < 8); line.classList.toggle("atend", strip.scrollLeft + strip.clientWidth >= strip.scrollWidth - 8); }
  };

  // ---------- opening and closing ----------
  const mark = (t, on) => {
    if (t.card) t.card.classList.toggle("opened", on);
    if (!on && page && page.closed) page.closed();
    if (t.row) t.row.classList.toggle("openrow", on);
  };
  // The row you're on goes to the top: inside its own scrolling part, or (phones, Music and Books) on the page itself
  const toRow = (row, behavior) => {
    if (/auto|scroll/.test(getComputedStyle(page.rows).overflowY)) page.rows.scrollTo({ top: row.offsetTop - 4, behavior });
    else row.scrollIntoView({ block: "start", behavior });
  };
  const open = (card, byKeys) => {
    const row = card.closest(".rowx"), before = now, kind = page && page.kind(card);
    if (!kind || !row) return;
    const t = { kind, card, row, href: card.getAttribute("href"), phone: phoneSize(), data: null, line: [], box: null };
    if (before) mark(before, false);
    now = t;
    again = { hash: location.hash, href: t.href, row: rowName(row) };
    mark(t, true);
    document.body.classList.add("title-open");
    if (t.phone) {
      if (before && before.box) before.box.remove();
      panel(t);
    } else {
      page.show(card);
      let dock = $("#opdock");
      if (!dock) {
        page.top.insertAdjacentHTML("afterend", `<div id="opdock"><div class="opin"><div class="opbtns"></div><div class="opeps rowx"></div></div></div>`);
        dock = $("#opdock");
        dock.addEventListener("click", (e) => { if (now) pressKind(now, e); });
        void dock.offsetWidth;
      }
      dock.classList.add("on");
      t.box = dock;
      paintButtons(t);
      paintEpisodes(t);
      if (!before || before.row !== row) toRow(row, before ? "smooth" : "instant");
      // (the last rows can not go all the way up)
      page.at = Math.min(row.offsetTop - 4, page.rows.scrollHeight - page.rows.clientHeight);
      if (byKeys) { const p = dock.querySelector(".opplay"); if (p) p.focus({ preventScroll: true }); }
    }
    t.loading = loadKind(t);
  };
  const loadKind = async (t) => {
    let data = null;
    try { data = await t.kind.load(); } catch (e) { if (now === t) B.toast(B.say(e)); }
    if (now !== t || !data) return;
    t.data = data;
    paintButtons(t);
    paintEpisodes(t);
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

  // Phones and tablets: the words, the buttons and the line right under the row you tapped
  const panel = (t) => {
    const el = document.createElement("section");
    el.className = "oppanel";
    el.innerHTML = `<button type="button" class="opclose" data-op="close" aria-label="Close">${I("x")}</button>
      <div class="opwords"><div class="info">${t.kind.words}</div><div class="opbtns"></div></div><div class="opeps at0"></div>`;
    el.addEventListener("click", (e) => { if (now === t) pressKind(t, e); });
    t.row.after(el);
    t.box = el;
    // New UI 3: the page takes a deep shade from the cover you tapped
    const cover = t.card.querySelector("img");
    B.coverShade((cover && cover.currentSrc) || "").then((c) => { if (c) el.style.setProperty("--shade", c); });
    paintButtons(t);
    paintEpisodes(t);
    // The row goes to the top, so the panel under it has the screen
    requestAnimationFrame(() => { if (now === t) toRow(t.row, "smooth"); });
  };

  // ---------- the page tells us it is ready (games.js) ----------
  // o.kind(card): what a card is (nothing = it goes to its own page). o.closed: called when it closes.
  B.wireOpen = (top, rows, show, o) => {
    if (!rows || !top.dataset.open || (B.me && B.me.kids)) return;
    page = Object.assign({ top, rows, show, at: 0 }, o);
    // Scrolling on to other rows closes it, like moving down does on the TV
    const onScroll = () => { if (now && !now.phone && Math.abs(rows.scrollTop - page.at) > 90) { page.at = rows.scrollTop; close(false); } };
    rows.addEventListener("scroll", onScroll, { passive: true });
    B.onLeave(() => {
      // Back from the game or its own page, it is still open; any other page closes it
      const keep = now && (location.hash === again.hash || /^#\/(game|playgame)(\/|$)/.test(location.hash)) ? again : null;
      if (now) close(false);
      again = keep; page = null;
      document.body.classList.remove("title-open");
    });
    const want = again && again.hash === location.hash ? again : null;
    if (!want) return;
    const cards = [...rows.querySelectorAll(CARDS)].filter((a) => a.getAttribute("href") === want.href && opens(a));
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

  const CARDS = "a.poster, a.mcard";
  document.addEventListener("click", (e) => {
    if (e.defaultPrevented || e.button || e.ctrlKey || e.metaKey || e.shiftKey || e.altKey) return;
    const card = e.target.closest && e.target.closest(".optop[data-open] ~ .rows :is(a.poster, a.mcard)");
    if (!card || !page || !page.rows.contains(card) || !opens(card)) return;
    e.preventDefault();
    clearTimeout(leaveTimer);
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
