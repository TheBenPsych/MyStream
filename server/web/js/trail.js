/* Glowfin web: the row you came from (Ben 2026-12-29: the browser does what the TV does). A click on a movie's or show's
   cover opens its details page. That page offers the title before and after it in the row ("‹ Dracula", "Next: Sahara ›",
   the app's TitleTrail.kt), and Back comes back to the row, on the title you stopped at.
   Both are kept with the browser's own history (history.state), so Back and Forward always find the right row.
   Everything sits in one closure: the web scripts share one scope. */
"use strict";

(() => {
  const TITLE = /^#\/(movie|show)\/[\w-]+/, MOST = 60;
  const place = (hash) => (String(hash).match(TITLE) || [hash])[0];
  const rowName = (row) => (((row && row.querySelector("h3")) || {}).textContent || "").trim();
  const keep = (more) => { try { history.replaceState(Object.assign({}, history.state, more), ""); } catch (e) { /* too much for this browser: no trail */ } };
  // The row a title is being opened from, until its page is up; and the title you stopped at, for each row left
  let pending = null, landing = 0;
  const stopped = {};

  const nameOf = (a) => { const it = B.items[a.dataset.id]; return (it && (it.SeriesName || it.Name)) || a.title || ""; };
  document.addEventListener("click", (e) => {
    const a = e.target.closest && e.target.closest('a[href^="#/movie/"], a[href^="#/show/"]');
    if (!a || a.closest(".tp-trail")) return;
    pending = null;
    if (e.defaultPrevented || e.button || e.ctrlKey || e.metaKey || e.shiftKey || e.altKey) return;
    const line = a.closest(".strip, .grid");
    if (!line) return;
    const all = [...line.querySelectorAll('a[href^="#/movie/"], a[href^="#/show/"]')], mine = all.indexOf(a), from = Math.max(0, mine - MOST / 2);
    const key = Math.random().toString(36).slice(2), href = a.getAttribute("href");
    pending = { key, at: mine - from, items: all.slice(from, from + MOST).map((x) => [x.getAttribute("href"), nameOf(x)]) };
    const box = a.closest(".rows");
    keep({ spot: { key, href, row: rowName(a.closest(".rowx")), left: line.scrollLeft, top: box ? box.scrollTop : 0 } });
  });

  // ---------- on the details page ----------
  // A long name ends after a whole word
  const short = (name) => (name.length <= 28 ? name : (name.slice(0, 27).replace(/[\s,;:.&-]+\S*$/, "") || name.slice(0, 26)) + "\u2026");
  const link = (t, by) => {
    const x = t.items[t.at + by];
    return x ? `<a href="${esc(x[0])}" data-by="${by}" title="${esc(x[1])}">${by < 0 ? `\u2039\u2002${esc(short(x[1]))}` : `Next:\u00A0${esc(short(x[1]))}\u2002\u203A`}</a>` : "";
  };
  B.trailWords = (root) => {
    if (pending && pending.items[pending.at] && place(pending.items[pending.at][0]) === place(location.hash)) keep({ trail: pending });
    pending = null;
    const t = (history.state || {}).trail, by = landing;
    landing = 0;
    if (!t || t.items.length < 2) return;
    const box = document.createElement("nav");
    box.className = "tp-trail"; box.setAttribute("aria-label", "The row you came from");
    box.innerHTML = link(t, -1) + link(t, 1);
    box.addEventListener("click", (e) => {
      const a = e.target.closest("[data-by]");
      if (!a || e.ctrlKey || e.metaKey || e.shiftKey) return;
      e.preventDefault();
      const at = t.at + +a.dataset.by;
      pending = Object.assign({}, t, { at });
      stopped[t.key] = t.items[at][0];
      // (with the keyboard the next page lands on the same word, so you can keep pressing)
      if (e.detail === 0) landing = +a.dataset.by;
      B.whereSwap();
      B.go(t.items[at][0], { replace: true });
    });
    root.querySelector(".main").prepend(box);
    const on = by && (box.querySelector(`[data-by="${by}"]`) || box.querySelector("a"));
    if (on) setTimeout(() => { if (on.isConnected) on.focus({ preventScroll: true }); });
  };

  // ---------- back on the page with the rows ----------
  // Rows come in one after another, so it looks again each time one does, until you move yourself
  B.comeBack = (rows) => {
    const spot = (history.state || {}).spot;
    if (!rows || !spot) return;
    const want = stopped[spot.key] || spot.href, started = Date.now();
    let last = null;
    const put = () => {
      const all = [...rows.querySelectorAll("a[href]")].filter((a) => a.getAttribute("href") === want);
      const card = all.find((a) => rowName(a.closest(".rowx")) === spot.row) || (Date.now() - started > 2500 ? all[0] : null);
      const row = card && card.closest(".rowx"), strip = card && card.closest(".strip");
      if (!row) return;
      if (/auto|scroll/.test(getComputedStyle(rows).overflowY)) rows.scrollTo({ top: row.offsetTop - 4, behavior: "instant" });
      if (strip) {
        strip.scrollTo({ left: spot.left, behavior: "instant" });
        const c = card.getBoundingClientRect(), s = strip.getBoundingClientRect();
        if (c.left < s.left || c.right > s.right) strip.scrollTo({ left: strip.scrollLeft + c.left - s.left - 60, behavior: "instant" });
      }
      if (last !== card) { last = card; B.startOn(card); }
    };
    const look = new MutationObserver(put), MOVES = ["wheel", "pointerdown", "keydown", "touchstart"];
    const stop = () => { look.disconnect(); clearTimeout(late); clearTimeout(end); MOVES.forEach((k) => removeEventListener(k, stop, true)); };
    const late = setTimeout(put, 2600), end = setTimeout(stop, 5000);
    look.observe(rows, { childList: true, subtree: true });
    MOVES.forEach((k) => addEventListener(k, stop, { capture: true, passive: true }));
    B.onLeave(stop);
    put();
  };
})();
