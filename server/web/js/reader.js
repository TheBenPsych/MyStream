/* Benflix Books: the ebook reader (approved er-page). Used by Benflix in the browser and, inside a
   web view, by the TV and phone apps (web/reader.html), so every screen reads books the same way.

   - Pages turn left and right (two columns on TV and wide windows), dark by default, with the book's
     name and chapter on top and a thin lime line plus "12 min left in chapter" at the bottom.
   - Up (or a tap in the middle) shows the bar: Contents, Aa (text size, Dark / Sepia / Light, fonts,
     including an easy-to-read one), and on TV "Send to my phone".
   - Your place is saved on Tower for your profile, so it follows you to the phone and the browser.
   - At the end of the book a "What next?" card offers 3 picks.
   - Highlights: press and hold a sentence to mark it, add a note, find them all under Highlights. They are
     private to your profile and follow you between screens (the TV shows the list).
   - Read aloud: the device's own voice reads the page and turns it for you. The button only shows when the
     device really has a voice.
   - Time left: counted from how fast you really read; for the chapter, the whole book, or off (in Aa).
   - Looks (Ben 2026-12-09): Paper (E-ink, the default), Light, Sepia, Dark, Night (true black) and Your own
     colours. Paper turns on Grey only (no colour), pictures in 16 greys with fine dots, and pages that change
     instantly. Also: Literata font, margins, line spacing, justified text with word breaks, a page flash, a warmth
     and a brightness layer (darker than the phone's lowest), "Page X of Y" at the bottom, and full screen.
   - Books saved on an Android phone ("On this phone") open here too: the app answers every request itself.
   - Ben's picks (2026-12-09): volume buttons turn pages (phone app), a bedtime switch to Night, press and hold a
     word to look it up, search inside the book, bookmarks (tap the top-right corner), footnotes in a pop-up,
     bolder text and letter spacing, "pages left in chapter", a read aloud sleep timer, and the phone's screen
     going dark after a few minutes without a page turn.

   Each chapter loads in a frame from Tower (api/books/x/<book>/<file inside the book>), and the reader
   lays it out in columns and moves one page at a time. Only plain JavaScript. */
(function () {
  "use strict";
  // Each look: page, text, quiet text, lines, and the bar/panel colours (sheet, buttons, the picked button)
  const THEMES = {
    paper: { name: "Paper", bg: "#EDEAE2", ink: "#1E1E1E", dim: "#5C5A55", line: "#C9C5BA", sheet: "#E2DED3", btn: "#D6D1C5", btnInk: "#1E1E1E", on: "#1E1E1E", onInk: "#EDEAE2", light: true },
    light: { name: "Light", bg: "#FAFAF7", ink: "#1C1C1E", dim: "#6A6B70", line: "#E2E2DD", sheet: "#F0F0EB", btn: "#E2E2DC", btnInk: "#1C1C1E", on: "#1C1C1E", onInk: "#FAFAF7", light: true },
    sepia: { name: "Sepia", bg: "#F3E9D2", ink: "#4A3B2A", dim: "#7A6A53", line: "#DCCDAE", sheet: "#EADFC4", btn: "#DDD0B2", btnInk: "#4A3B2A", on: "#4A3B2A", onInk: "#F3E9D2", light: true },
    dark: { name: "Dark", bg: "#121318", ink: "#D9DBE1", dim: "#8D909B", line: "#2A2D35", sheet: "#16181E", btn: "#262932", btnInk: "#F1F2F5", on: "#3FE0E8", onInk: "#05222A" },
    night: { name: "Night", bg: "#000000", ink: "#8C8C8C", dim: "#5E5E5E", line: "#262626", sheet: "#0C0C0C", btn: "#1C1C1C", btnInk: "#A0A0A0", on: "#8C8C8C", onInk: "#000000" },
    custom: { name: "Your own" },
  };
  // Your own colours: the swatches offered for the text and for the page
  const INKS = ["#1E1E1E", "#3B2F23", "#22303D", "#D9DBE1", "#E8C27A", "#8C8C8C"];
  const PAPERS = ["#EDEAE2", "#E6EFE3", "#E3E8F0", "#F3E9D2", "#26282E", "#000000"];
  const MARGINS = { narrow: [0.035, 12], normal: [0.07, 22], wide: [0.11, 34] };
  const SPACING = { tight: 1.38, normal: 1.55, roomy: 1.78 };
  const FLASH = { off: 0, every: 1, five: 5, ten: 10 };
  const WEIGHT = [0, 0.3, 0.6];
  const LETTERS = { normal: 0, wide: 0.02, wider: 0.05 };
  const hourName = (h) => (h === 0 ? "Midnight" : h === 12 ? "Noon" : h < 12 ? h + " AM" : h - 12 + " PM");
  // The reader page has no Glowfin core script, so B.say may be missing (always, with no internet)
  const say = (e) => (window.B && window.B.say ? window.B.say(e) : (e && e.message) || "Couldn't reach Tower.");
  const FONTS = {
    literata: { name: "Literata", css: "'Glowfin Literata', Georgia, serif" },
    book: { name: "Book's own", css: "" },
    serif: { name: "Serif", css: "Georgia, 'Noto Serif', 'Droid Serif', serif" },
    sans: { name: "Lexend", css: "'Glowfin Lexend', 'Roboto', 'Noto Sans', sans-serif" },
    easy: { name: "Easy to read", css: "OpenDyslexic, Verdana, sans-serif" },
  };
  const SIZES = [0.8, 0.9, 1, 1.12, 1.25, 1.4, 1.6, 1.85];
  const LIME = "#7AA7FF";
  const esc = (t) => String(t ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
  const store = (k, v) => { try { localStorage.setItem(k, JSON.stringify(v)); } catch (e) {} };
  const load = (k, d) => { try { const v = JSON.parse(localStorage.getItem(k)); return v == null ? d : v; } catch (e) { return d; } };

  function open(host, opts) {
    const base = opts.base || "";
    const id = opts.id;
    const tv = !!opts.tv;
    const app = window.BenflixApp || null;
    // Someone who already picked a look, font or time left keeps it; everything new starts at the Paper defaults
    const saved = load("benflix.reader", {});
    const fresh = !saved.theme;
    const settings = Object.assign({
      theme: "paper", size: 2, font: "literata", left: "chapter", foot: saved.left === "off" || fresh ? "page" : "time",
      margin: fresh ? "wide" : "normal", spacing: "normal", justify: true, hyphens: true,
      grey: fresh, dither: fresh, flash: "off", warmth: 0, bright: 100, full: true,
      bed: true, bedFrom: 22, bedTo: 7, weight: 0, letters: "normal", volume: true, sleep: "off", screenOff: 5,
      ink: INKS[0], paper: PAPERS[0],
    }, saved);
    let turns = 0;
    let book = null, chapter = 0, page = 0, pages = 1, words = 0, sizes = [], total = 1;
    let saveTimer = null, readSince = Date.now(), lastTurn = Date.now(), idleTimer = null, ended = false;
    let pendingFrag = null, pendingCpos = null, gone = false, shut = false, pendingFind = null, held_word = null;
    let wpm = Math.max(80, Math.min(700, +load("benflix.reader.wpm", 230) || 230));
    let marks = [], aloud = null;
    const synth = !app && window.speechSynthesis && window.SpeechSynthesisUtterance ? window.speechSynthesis : null;

    try { document.cookie = "bftoken=" + encodeURIComponent(opts.token) + "; path=/; SameSite=Lax"; } catch (e) {}

    host.classList.add("rd");
    host.innerHTML = `
      <div class="rd-head"><span class="rd-name"></span></div>
      <div class="rd-stage"><iframe class="rd-frame" title="Book page" tabindex="-1"></iframe>
        <div class="rd-tap rd-l"></div><div class="rd-tap rd-m"></div><div class="rd-tap rd-r"></div>
        <button class="rd-bm" data-a="bookmark" aria-label="Bookmark this page"><i></i></button></div>
      <div class="rd-foot"><span class="rd-fpct"></span><span class="rd-left"></span><span class="rd-fpage"></span></div>
      <div class="rd-bar hidden">
        <button data-a="close">‹ Back</button>
        <button data-a="toc">Contents</button>
        <button data-a="aa">Aa</button>
        <button data-a="marks">Highlights</button>
        <button data-a="find">Search</button>
        ${tv ? '<button data-a="bookmark">Bookmark</button>' : ""}
        <button data-a="aloud" class="hidden">Read aloud</button>
        ${tv && !opts.local ? '<button data-a="send">Send to my phone</button>' : ""}
        ${!app && document.fullscreenEnabled ? '<button data-a="full">Full screen</button>' : ""}
        <span class="rd-pct"></span>
      </div>
      <div class="rd-panel hidden"></div>
      <div class="rd-msg hidden"></div>
      <div class="rd-flash hidden"></div><div class="rd-warm"></div><div class="rd-dim"></div>`;
    const $ = (s) => host.querySelector(s);
    const frame = $(".rd-frame");
    const bar = $(".rd-bar"), panel = $(".rd-panel");

    function api(method, path, body) {
      // A book on this phone: the app answers (no Tower involved)
      if (opts.local && app && app.localApi) {
        return new Promise((ok, bad) => {
          try {
            const j = JSON.parse(app.localApi(method, path, body ? JSON.stringify(body) : "") || "{}");
            if (j.error) bad(new Error(j.error)); else ok(j);
          } catch (e) { bad(e); }
        });
      }
      return fetch(base + path, {
        method,
        headers: Object.assign({ "X-Benflix-Token": opts.token, Accept: "application/json" }, body ? { "Content-Type": "application/json" } : {}),
        body: body ? JSON.stringify(body) : undefined,
      }).then(async (r) => {
        const j = await r.json().catch(() => ({}));
        if (!r.ok) throw new Error(j.error || "Couldn't reach Tower.");
        return j;
      });
    }

    /** Your own colours: the panel follows the page, light or dark */
    function customLook() {
      const hex = settings.paper || PAPERS[0];
      const n = parseInt(hex.slice(1), 16);
      const lum = (0.299 * (n >> 16) + 0.587 * ((n >> 8) & 255) + 0.114 * (n & 255)) / 255;
      const base = lum > 0.5 ? THEMES.paper : THEMES.dark;
      return Object.assign({}, base, { bg: hex, ink: settings.ink || INKS[0], light: lum > 0.5, sheet: base.sheet });
    }

    /** Bedtime: Night by itself between the hours you pick (10 PM to 7 AM to start with) */
    function bedtime() {
      if (!settings.bed) return false;
      const h = new Date().getHours(), a = +settings.bedFrom, b = +settings.bedTo;
      return a > b ? h >= a || h < b : h >= a && h < b;
    }

    function shownTheme() { return bedtime() ? "night" : settings.theme; }

    function look() { const k = shownTheme(); return k === "custom" ? customLook() : THEMES[k] || THEMES.paper; }

    function theme() {
      const t = look();
      const set = (k, v) => host.style.setProperty(k, v);
      set("--rd-bg", t.bg); set("--rd-ink", t.ink); set("--rd-dim", t.dim); set("--rd-line", t.line); set("--rd-lime", LIME);
      set("--rd-sheet", t.sheet); set("--rd-btn", t.btn); set("--rd-btn-ink", t.btnInk); set("--rd-on", t.on); set("--rd-on-ink", t.onInk);
      const m = MARGINS[settings.margin] || MARGINS.normal;
      set("--rd-mx", host.clientWidth < 640 ? m[1] + "px" : (m[0] * 100).toFixed(1) + "%");
      // Grey only: pictures, links, highlights and the reader's own buttons in greys, like an E-ink screen. The
      // page keeps its paper tone (a filter on everything would turn the paper cold grey and hide the warmth layer).
      host.classList.toggle("rd-grey", !!settings.grey);
      host.classList.toggle("rd-still", stillPages());
      // Warmth: an amber layer; brightness: a dark layer that can go below the phone's lowest setting
      const w = Math.max(0, Math.min(100, +settings.warmth || 0));
      const warm = $(".rd-warm"), dim = $(".rd-dim");
      if (warm) { warm.style.background = `rgb(255, ${Math.round(255 - w * 0.9)}, ${Math.round(255 - w * 2.2)})`; warm.style.display = w > 0 ? "" : "none"; }
      if (dim) { const b = Math.max(0, Math.min(100, +settings.bright || 0)); dim.style.opacity = ((100 - b) / 100 * 0.78).toFixed(3); dim.style.display = b < 100 ? "" : "none"; }
      if (app && app.immersive) try { app.immersive(!!settings.full); } catch (e) {}
      // The look that is really showing (Night at bedtime), so the app's bars around the page match it
      const shown = shownTheme();
      if (app && app.setLook) try { app.setLook(shown === "custom" ? (t.light ? "light" : "dark") : shown); } catch (e) {}
      return t;
    }

    /** Paper: pages change instantly (no fade), like a real E-ink screen */
    function stillPages() { return shownTheme() === "paper" || settings.grey; }

    function cols() { return tv || host.clientWidth >= 1000 ? 2 : 1; }

    function msg(text, sub) {
      const m = $(".rd-msg");
      m.classList.toggle("hidden", !text);
      m.innerHTML = text ? `<div><b>${esc(text)}</b>${sub ? `<p>${esc(sub)}</p>` : ""}</div>` : "";
    }

    // ---------- laying a chapter out in pages ----------
    function geometry() {
      const st = $(".rd-stage");
      return { w: st.clientWidth, h: st.clientHeight, gap: cols() === 2 ? Math.round(st.clientWidth * 0.07) : Math.round(Math.min(48, st.clientWidth * 0.08)) };
    }

    function style() {
      const doc = frame.contentDocument;
      if (!doc || !doc.documentElement) return;
      const t = theme();
      const g = geometry();
      const n = cols();
      const colW = Math.floor((g.w - g.gap * (n - 1)) / n);
      const basePx = (tv ? 21 : host.clientWidth < 600 ? 18 : 19) * SIZES[settings.size];
      const font = FONTS[settings.font] || FONTS.book;
      let s = doc.getElementById("benflix-reader");
      if (!s) {
        s = doc.createElement("style");
        s.id = "benflix-reader";
        (doc.head || doc.documentElement).appendChild(s);
      }
      const easy = settings.font === "easy" ? `@font-face { font-family: OpenDyslexic; src: url("${new URL(base + "web/fonts/opendyslexic_regular.woff2", location.href).href}") format("woff2"); }` : "";
      const inter = `@font-face { font-family: "Glowfin Lexend"; src: url("${new URL(base + "web/fonts/glowfin_lexend_regular.ttf", location.href).href}"); }`;
      const lit = (file, w, st) => `@font-face { font-family: "Glowfin Literata"; font-weight: ${w}; font-style: ${st}; src: url("${new URL(base + "web/fonts/" + file, location.href).href}") format("woff2"); }`;
      const literata = settings.font === "literata" ? lit("literata_regular.woff2", 400, "normal") + lit("literata_italic.woff2", 400, "italic") + lit("literata_bold.woff2", 700, "normal") + lit("literata_bolditalic.woff2", 700, "italic") : "";
      const lh = SPACING[settings.spacing] || SPACING.normal;
      const align = settings.justify ? "text-align: justify !important;" : "";
      const stroke = WEIGHT[+settings.weight || 0] || 0;
      const ls = LETTERS[settings.letters] || 0;
      const hy = settings.hyphens ? "-webkit-hyphens: auto !important; hyphens: auto !important;" : "-webkit-hyphens: manual !important; hyphens: manual !important;";
      // Word breaks need the book's language; most books say it, the rest are read as English
      if (!doc.documentElement.getAttribute("lang") && !doc.documentElement.getAttribute("xml:lang")) doc.documentElement.setAttribute("lang", "en");
      s.textContent = `${easy}${inter}${literata}
        html { margin: 0 !important; padding: 0 !important; height: ${g.h}px !important; overflow: hidden !important; background: ${t.bg} !important; font-size: ${basePx}px !important; }
        body { margin: 0 !important; padding: 0 !important; height: ${g.h}px !important; width: ${g.w}px !important; max-width: none !important;
          column-width: ${colW}px !important; column-gap: ${g.gap}px !important; column-fill: auto !important; column-count: auto !important;
          background: ${t.bg} !important; color: ${t.ink} !important; font-size: 1rem !important; line-height: ${lh} !important;
          ${font.css ? `font-family: ${font.css} !important;` : ""} -webkit-text-size-adjust: 100%; overflow-wrap: break-word;
          ${stroke ? `-webkit-text-stroke: ${stroke}px currentColor;` : ""} ${ls ? `letter-spacing: ${ls}em !important;` : ""} }
        body * { color: inherit !important; background-color: transparent !important; max-width: 100% !important; ${font.css ? `font-family: ${font.css} !important;` : ""} }
        p, li, blockquote, div { font-size: 1rem; }
        p, li, blockquote { ${align} ${hy} }
        h1, h2, h3 { line-height: 1.25 !important; break-after: avoid; }
        img, svg, video { max-width: 100% !important; max-height: ${g.h - 8}px !important; height: auto; object-fit: contain; break-inside: avoid; }
        a { color: ${settings.grey ? t.ink : LIME} !important; text-decoration: ${settings.grey ? "underline" : "none"}; }
        ${settings.grey ? "img, svg, video, picture, image { filter: grayscale(1) !important; }" : ""}
        table { break-inside: avoid; }
        ::highlight(bf-mark) { background-color: ${settings.grey ? (t.light ? "rgba(0, 0, 0, .14)" : "rgba(255, 255, 255, .18)") : t.light ? "rgba(255, 196, 0, .45)" : "rgba(255, 214, 80, .32)"}; }`;
    }

    function measure() {
      const doc = frame.contentDocument;
      const g = geometry();
      const step = g.w + g.gap;
      const sw = doc.body ? Math.max(doc.body.scrollWidth, doc.documentElement.scrollWidth) : g.w;
      pages = Math.max(1, Math.ceil((sw + g.gap - 4) / step));
      words = (doc.body ? doc.body.textContent : "").split(/\s+/).filter(Boolean).length;
    }

    function show(p) {
      const doc = frame.contentDocument;
      if (!doc) return;
      const g = geometry();
      page = Math.max(0, Math.min(pages - 1, p));
      const x = page * (g.w + g.gap);
      const el = doc.scrollingElement || doc.documentElement;
      el.scrollLeft = x;
      if (el.scrollLeft !== x && doc.body) doc.body.style.transform = `translateX(${-x}px)`;
      foot();
    }

    /** Page X of Y in the whole book: this chapter's real pages, the others guessed from their size */
    function bookPages() {
      const here = sizes[chapter] || 1;
      const per = Math.max(1, pages) / here;
      const before = sizes.slice(0, chapter).reduce((a, b) => a + b, 0);
      const all = Math.max(1, Math.round(total * per));
      const at = Math.min(all, Math.round(before * per) + page + 1);
      return { at, all };
    }

    function foot() {
      const pct = progress();
      const show = settings.foot || "page";
      const bp = bookPages();
      const leftHere = Math.max(0, pages - 1 - page);
      $(".rd-fpct").textContent = show === "off" ? "" : show === "pagesleft" ? (leftHere ? `${leftHere} page${leftHere === 1 ? "" : "s"} left in chapter` : "Last page of the chapter") : Math.round(pct * 100) + "%";
      $(".rd-fpage").textContent = show === "off" ? "" : `Page ${bp.at} of ${bp.all}`;
      // Time left, from how fast you really read (measured on page turns); for the chapter, the book, or off
      const inBook = settings.left === "book" && book;
      let wordsLeft = words * (1 - (page + 1) / pages);
      if (inBook) {
        const after = sizes.slice(chapter + 1).reduce((a, b) => a + b, 0);
        wordsLeft += after * (words / (sizes[chapter] || 1));
      }
      const left = Math.max(0, Math.round(wordsLeft / wpm));
      const what = inBook ? "book" : "chapter";
      const time = left >= 60 ? `${Math.floor(left / 60)} h ${left % 60} min` : `${left} min`;
      $(".rd-left").textContent = show !== "time" || settings.left === "off" || (pages <= 1 && !words) ? "" : left < 1 ? `Less than a minute left in ${what}` : `${time} left in ${what}`;
      $(".rd-pct").textContent = Math.round(pct * 100) + "%";
      const ch = chapterName();
      $(".rd-name").textContent = book ? book.name + (ch ? " · " + ch : "") : "";
      ribbon();
    }

    function chapterName() {
      if (!book) return "";
      let best = "";
      for (const c of book.chapters || []) if (c.index <= chapter) best = c.title;
      return best;
    }

    function progress() {
      if (!book) return 0;
      const before = sizes.slice(0, chapter).reduce((a, b) => a + b, 0);
      const here = sizes[chapter] || 0;
      return Math.min(1, (before + here * (pages > 1 ? page / (pages - 1) : 1)) / total);
    }

    function loadChapter(i, where) {
      chapter = Math.max(0, Math.min(book.spine.length - 1, i));
      return new Promise((done) => {
        frame.onload = () => {
          try {
            style();
            const doc = frame.contentDocument;
            // Let the pictures and fonts settle before counting pages
            const finish = () => {
              if (gone) return;
              if (settings.dither) dither(doc);
              measure();
              let p = 0;
              if (where === "end") p = pages - 1;
              else if (typeof where === "number") p = Math.round(where * Math.max(0, pages - 1));
              if (pendingFind) {
                const at = findPage(doc, pendingFind);
                pendingFind = null;
                if (at != null) p = at;
              }
              if (pendingFrag) {
                const el = doc.getElementById(pendingFrag) || doc.querySelector(`[name="${pendingFrag}"]`);
                pendingFrag = null;
                if (el) {
                  const g = geometry();
                  const x = el.getBoundingClientRect().left + (doc.scrollingElement || doc.documentElement).scrollLeft;
                  p = Math.floor(x / (g.w + g.gap));
                }
              }
              show(p);
              try { paint(); } catch (e) {}
              wireFrame(doc);
              done();
            };
            const imgs = Array.from(doc.images || []).filter((im) => !im.complete);
            if (!imgs.length) setTimeout(finish, 30);
            else {
              let left = imgs.length;
              const one = () => { if (--left === 0) finish(); };
              imgs.forEach((im) => { im.addEventListener("load", one); im.addEventListener("error", one); });
              setTimeout(() => { if (left > 0) { left = 0; finish(); } }, 2500);
            }
          } catch (e) {
            msg("This page wouldn't open", say(e));
            done();
          }
        };
        frame.src = base + "api/books/x/" + id + "/" + book.spine[chapter].href.split("/").map(encodeURIComponent).join("/");
      });
    }

    function wireFrame(doc) {
      // Keys pressed while the page itself has focus, and links inside the book
      doc.addEventListener("keydown", onKey);
      doc.addEventListener("click", (e) => {
        const a = e.target.closest && e.target.closest("a[href]");
        if (!a) return;
        e.preventDefault();
        openLink(a);
      });
      if (mouse) {
        doc.addEventListener("click", (e) => { if (!(e.target.closest && e.target.closest("a[href]"))) clicked(e.clientX + frame.getBoundingClientRect().left, doc, e.detail); });
        doc.addEventListener("wheel", wheeled, { passive: true });
        doc.addEventListener("mousemove", (e) => moved(e.clientY + frame.getBoundingClientRect().top));
      }
      swipes(doc);
    }

    // ---------- a mouse (2026-12-21) ----------
    // A computer has no tap areas over the page, so words can be picked out with the mouse. That left a mouse with no
    // way to turn a page or find the buttons: only keys did it. Now the sides turn pages, the wheel does too, the
    // middle shows or hides the buttons, and they show by themselves at the start and when you point at the top.
    const mouse = !tv && !app && !!window.matchMedia && matchMedia("(hover: hover) and (pointer: fine)").matches;
    let clickT = null, wheelAt = 0, peekT = null;
    function clicked(x, doc, count) {
      clearTimeout(clickT);
      const sel = doc && doc.getSelection && doc.getSelection();
      if (count > 1 || (sel && !sel.isCollapsed)) return; // picking out words
      if (!panel.classList.contains("hidden")) { if (!ended) { panel.classList.add("hidden"); host.focus(); } return; }
      const r = host.getBoundingClientRect(), at = (x - r.left) / r.width;
      // A moment's wait, so a double click on a word picks the word and doesn't turn the page
      clickT = setTimeout(() => {
        if (at < 0.22) prev(); else if (at > 0.78) next();
        else showBar(peekT ? true : bar.classList.contains("hidden"));
      }, 220);
    }
    function wheeled(e) {
      if (e.ctrlKey || !panel.classList.contains("hidden") || Math.abs(e.deltaY) < 12 || Date.now() - wheelAt < 380) return;
      wheelAt = Date.now();
      if (e.deltaY > 0) next(); else prev();
    }
    /** The buttons for a few seconds, without taking the keys (the arrows still turn pages) */
    function peek(ms) {
      if (!mouse || (!peekT && !bar.classList.contains("hidden"))) return;
      clearTimeout(peekT);
      if (bar.classList.contains("hidden")) { bar.classList.remove("hidden"); foot(); aloudButton(); panelTop(); }
      peekT = setTimeout(() => { if (bar.matches(":hover")) { peekT = null; return peek(ms); } unpeek(); }, ms);
    }
    function unpeek(keep) { if (!peekT) return; clearTimeout(peekT); peekT = null; if (!keep) bar.classList.add("hidden"); }
    function moved(y) { if (y - host.getBoundingClientRect().top < 90) peek(2500); }

    /** A link in the book: a footnote shows in a box, any other link inside the book goes there */
    function openLink(a) {
      const href = a.getAttribute("href") || "";
      if (/^https?:/i.test(href)) return;
      const [file, frag] = href.split("#");
      if (frag && isNoteLink(a)) {
        footnote(a, file, frag).then((shown) => { if (!shown) follow(file, frag); });
        return;
      }
      follow(file, frag);
    }

    /** Phones: the tap areas sit over the page, so a tap on a link (or footnote number) is looked for under them */
    function linkAt(x, y) {
      try {
        const doc = frame.contentDocument, fr = frame.getBoundingClientRect();
        const el = doc && doc.elementFromPoint(x - fr.left, y - fr.top);
        return (el && el.closest && el.closest("a[href]")) || null;
      } catch (e) { return null; }
    }

    function follow(file, frag) {
      {
        const cur = book.spine[chapter].href;
        const target = file ? new URL(file, "http://x/" + cur).pathname.slice(1) : cur;
        const at = book.spine.findIndex((s) => s.href === decodeURIComponent(target));
        if (at >= 0) { pendingFrag = frag || null; turnTo(at, 0); }
      }
    }

    // ---------- the E-ink look ----------
    /** Page flash: the quick blink a real E-ink screen does, every page or every few pages */
    function flash() {
      const every = FLASH[settings.flash] || 0;
      if (!every) return;
      turns++;
      if (turns % every) return;
      const f = $(".rd-flash");
      f.style.background = look().ink;
      f.classList.remove("hidden");
      setTimeout(() => f.classList.add("hidden"), 80);
    }

    /** Pictures in 16 greys with fine dots (Floyd-Steinberg), like a real E-ink panel. Each picture once. */
    function dither(doc) {
      for (const im of Array.from(doc.images || [])) {
        if (im.dataset.bfDots || !im.naturalWidth || /\.svg(\?|$)/i.test(im.currentSrc || im.src)) continue;
        im.dataset.bfDots = "1";
        try {
          const scale = Math.min(1, 1200 / Math.max(im.naturalWidth, im.naturalHeight));
          const w = Math.max(1, Math.round(im.naturalWidth * scale)), h = Math.max(1, Math.round(im.naturalHeight * scale));
          const c = doc.createElement("canvas");
          c.width = w; c.height = h;
          const g = c.getContext("2d");
          g.drawImage(im, 0, 0, w, h);
          const data = g.getImageData(0, 0, w, h), px = data.data;
          const grey = new Float32Array(w * h);
          for (let i = 0; i < w * h; i++) grey[i] = px[i * 4] * 0.299 + px[i * 4 + 1] * 0.587 + px[i * 4 + 2] * 0.114;
          for (let y = 0; y < h; y++) {
            for (let x = 0; x < w; x++) {
              const i = y * w + x, old = grey[i];
              const q = Math.max(0, Math.min(255, Math.round(old / 17) * 17));
              const err = old - q;
              grey[i] = q;
              if (x + 1 < w) grey[i + 1] += err * 7 / 16;
              if (y + 1 < h) {
                if (x > 0) grey[i + w - 1] += err * 3 / 16;
                grey[i + w] += err * 5 / 16;
                if (x + 1 < w) grey[i + w + 1] += err / 16;
              }
            }
          }
          for (let i = 0; i < w * h; i++) { px[i * 4] = px[i * 4 + 1] = px[i * 4 + 2] = grey[i]; }
          g.putImageData(data, 0, 0);
          if (!im.getAttribute("width") && !im.style.width) im.style.width = im.naturalWidth + "px";
          im.src = c.toDataURL("image/png");
        } catch (e) { /* a picture from somewhere else can't be read: left as it is */ }
      }
    }

    // ---------- turning pages ----------
    let busy = false;
    async function turnTo(ch, where) {
      if (busy) return;
      busy = true;
      flash();
      try { await loadChapter(ch, where); } finally { busy = false; }
      turned();
    }

    /** Learns your reading speed: the words on a page over the time you spent on it */
    function pace() {
      const dt = Date.now() - lastTurn;
      if (aloud || dt < 5000 || dt > 300000 || pages < 1 || words < 50) return;
      const sample = Math.max(80, Math.min(700, (words / pages) * 60000 / dt));
      wpm = wpm * 0.85 + sample * 0.15;
      store("benflix.reader.wpm", Math.round(wpm));
    }

    function next() {
      if (busy || !book) return;
      stopAloud();
      pace();
      if (page < pages - 1) { fade(() => show(page + 1)); turned(); return; }
      if (chapter < book.spine.length - 1) return turnTo(chapter + 1, 0);
      end();
    }

    function prev() {
      if (busy || !book) return;
      stopAloud();
      if (ended) return unend();
      if (page > 0) { fade(() => show(page - 1)); turned(); return; }
      if (chapter > 0) turnTo(chapter - 1, "end");
    }

    function fade(fn) {
      flash();
      if (stillPages()) { fn(); return; }
      frame.style.transition = "none";
      frame.style.opacity = "0.25";
      fn();
      requestAnimationFrame(() => { frame.style.transition = "opacity .14s"; frame.style.opacity = "1"; });
    }

    function turned() {
      lastTurn = Date.now();
      if (app && app.awake) try { app.awake(); } catch (e) {}
      clearTimeout(saveTimer);
      saveTimer = setTimeout(save, 1500);
    }

    function save(extra) {
      // A book that was closed or left never saves again (it used to, every time the tab was hidden, which could
      // pull the place back after reading on another device and add made-up reading time)
      if (!book || shut) return Promise.resolve();
      const now = Date.now();
      const secs = Math.min(600, Math.round((now - readSince) / 1000));
      readSince = now;
      const body = Object.assign({ pct: progress(), chapter, cpos: pages > 1 ? page / (pages - 1) : 0, seconds: secs }, extra || {});
      // Batch list 3 J1: in the phone app the app saves the place, and keeps it on the phone when Tower can't be reached
      if (app && app.savePlace) {
        try { app.savePlace(String(id), JSON.stringify(body)); return Promise.resolve(); } catch (e) {}
      }
      return api("POST", "api/books/place/" + id, body).catch(() => {});
    }

    // ---------- the end of the book ----------
    async function end() {
      ended = true;
      stopAloud();
      save({ pct: 1, finished: true });
      panel.classList.remove("hidden");
      panel.className = "rd-panel rd-end";
      panel.innerHTML = `<h2>You finished ${esc(book.name)}</h2><p class="rd-sub">What next?</p><div class="rd-picks">…</div>
        <div class="rd-acts"><button data-a="close" class="rd-white">Back to Books</button></div>`;
      try {
        const j = await api("GET", "api/books/next/" + id);
        const picks = j.picks || [];
        panel.querySelector(".rd-picks").innerHTML = picks.length
          ? picks.map((p) => `<button class="rd-pick" data-pick="${esc(p.id)}"><span class="rd-cv" style="background-image:url('${base}${p.cover.replace(/^\//, "")}&api_key=${encodeURIComponent(opts.token)}')"></span><b>${esc(p.name)}</b><small>${esc(p.author || "")}</small></button>`).join("")
          : `<p class="rd-sub">Nothing else on Glowfin yet. Ask for more in Requests.</p>`;
      } catch (e) {
        panel.querySelector(".rd-picks").innerHTML = "";
      }
      const f = panel.querySelector("button");
      if (f) f.focus();
    }

    function unend() {
      ended = false;
      panel.classList.add("hidden");
    }

    // ---------- the bar, Contents and Aa ----------
    /** Panels open just under the bar, however many rows its buttons take */
    function panelTop() { host.style.setProperty("--rd-ptop", Math.round(bar.getBoundingClientRect().bottom - host.getBoundingClientRect().top + 10) + "px"); }

    function showBar(on) {
      unpeek(true);
      bar.classList.toggle("hidden", !on);
      if (on) {
        foot(); aloudButton(); const b = bar.querySelector("button"); if (b) b.focus();
        panelTop();
      }
      else if (panel.classList.contains("hidden")) host.focus();
    }

    function toc() {
      panel.className = "rd-panel";
      const list = (book.chapters && book.chapters.length ? book.chapters : book.spine.map((s, i) => ({ title: "Part " + (i + 1), index: i })));
      const bms = marks.filter((m) => m.kind === "bookmark");
      panel.innerHTML = (bms.length ? `<h3>Bookmarks</h3><div class="rd-list">${bms.map((m) => `<button data-bgo="${esc(m.id)}">${esc(m.text || "Page")}</button>`).join("")}</div><h3 style="margin-top:16px">Contents</h3>` : `<h3>Contents</h3>`) +
        `<div class="rd-list">${list.map((c) => `<button data-go="${c.index}" data-frag="${esc(c.frag || "")}" class="${c.index === chapter ? "on" : ""}">${esc(c.title)}</button>`).join("")}</div>`;
      const on = panel.querySelector(".on") || panel.querySelector("button");
      if (on) { on.focus(); on.scrollIntoView({ block: "center" }); }
    }

    function aa(keep) {
      const was = keep && document.activeElement && panel.contains(document.activeElement) ? panelKey(document.activeElement) : null;
      const top = panel.scrollTop;
      panel.className = "rd-panel rd-aa";
      const chips = (group, items, cur) => items.map(([k, label]) => `<button data-${group}="${k}" class="${String(k) === String(cur) ? "on" : ""}">${esc(label)}</button>`).join("");
      const looks = Object.entries(THEMES).map(([k, t]) => `<button data-theme="${k}" class="rd-look${k === settings.theme ? " on" : ""}" style="${k === "custom" ? "" : `background:${t.bg};color:${t.ink}`}">${esc(t.name)}</button>`).join("");
      const swatch = (group, list, cur) => list.map((c) => `<button data-${group}="${c}" class="rd-sw${c === cur ? " on" : ""}" style="background:${c}" aria-label="${c}"></button>`).join("");
      const tog = (k, label) => `<div class="rd-row rd-tog"><em>${esc(label)}</em><button data-tog="${k}" class="${settings[k] ? "on" : ""}">${settings[k] ? "On" : "Off"}</button></div>`;
      // Sliders: a real slider on touch screens and computers; on TV, Left/Right steps so the remote can move them
      const slider = (k, label, ends) => tv
        ? `<div class="rd-row"><span>${esc(label)}</span><button data-step="${k}" data-by="-10" aria-label="Less">−</button><b>${settings[k]}</b><button data-step="${k}" data-by="10" aria-label="More">+</button></div>`
        : `<label class="rd-row rd-slide"><span>${esc(label)}</span><input type="range" min="0" max="100" step="1" data-range="${k}" value="${settings[k]}"><small>${ends[0]}</small><small>${ends[1]}</small></label>`;
      panel.innerHTML = `<h3>Aa</h3>
        ${bedtime() ? `<p class="rd-sub">Bedtime: Night is on until ${hourName(+settings.bedTo)}. Your look comes back after that.</p>` : ""}
        <div class="rd-row"><span>Look</span>${looks}</div>
        ${settings.theme === "custom" ? `<div class="rd-row rd-own"><span>Text colour</span>${swatch("ink", INKS, settings.ink)}<span>Page colour</span>${swatch("paper", PAPERS, settings.paper)}</div>` : ""}
        <div class="rd-row"><span>Font</span>${Object.entries(FONTS).map(([k, f]) => `<button data-font="${k}" class="${k === settings.font ? "on" : ""}" style="${f.css ? `font-family:${f.css}` : ""}">${esc(f.name)}</button>`).join("")}</div>
        <div class="rd-row"><span>Text size</span><button data-size="-1" aria-label="Smaller">A−</button><b>${Math.round(SIZES[settings.size] * 100)}%</b><button data-size="1" aria-label="Bigger">A+</button></div>
        <div class="rd-row"><span>Margins</span>${chips("margin", [["narrow", "Narrow"], ["normal", "Normal"], ["wide", "Wide"]], settings.margin)}</div>
        <div class="rd-row"><span>Line spacing</span>${chips("spacing", [["tight", "Tight"], ["normal", "Normal"], ["roomy", "Roomy"]], settings.spacing)}</div>
        <div class="rd-row"><span>Darker letters (like Kindle's Bold)</span>${chips("weight", [[0, "Normal"], [1, "Bolder"], [2, "Boldest"]], settings.weight)}</div>
        <div class="rd-row"><span>Letter spacing</span>${chips("letters", [["normal", "Normal"], ["wide", "Wide"], ["wider", "Wider"]], settings.letters)}</div>
        ${tog("justify", "Justified text")}
        ${tog("hyphens", "Break long words")}
        ${tog("grey", "Grey only (no colour)")}
        ${tog("dither", "Pictures in 16 greys, E-ink dots")}
        ${app && app.immersive ? tog("full", tv ? "Full screen" : "Hide the phone's top bar") : ""}
        ${app && app.volumeKeys && !tv ? tog("volume", "Volume buttons turn pages") : ""}
        ${tog("bed", "Bedtime: Night by itself")}
        ${settings.bed ? `<div class="rd-row"><span>Night from</span>${chips("bedfrom", [20, 21, 22, 23, 0].map((h) => [h, hourName(h)]), settings.bedFrom)}<span>until</span>${chips("bedto", [5, 6, 7, 8, 9].map((h) => [h, hourName(h)]), settings.bedTo)}</div>` : ""}
        <div class="rd-row"><span>Page flash (like a Kindle blink)</span>${chips("flash", [["off", "Off"], ["every", "Every page"], ["five", "Every 5"], ["ten", "Every 10"]], settings.flash)}</div>
        ${slider("warmth", "Warmth", ["Cool", "Amber"])}
        ${slider("bright", "Brightness", [tv ? "Darker" : "Darker than the screen goes", "Normal"])}
        <div class="rd-row"><span>Bottom line</span>${chips("foot", [["page", "% and Page X of Y"], ["pagesleft", "Pages left in chapter"], ["time", "+ Time left"], ["off", "Nothing"]], settings.foot)}</div>
        ${settings.foot === "time" ? `<div class="rd-row"><span>Time left (counted from how fast you read)</span>${chips("left", [["chapter", "In this chapter"], ["book", "In the book"]], settings.left === "off" ? "chapter" : settings.left)}</div>` : ""}
        ${canSpeak() ? `<div class="rd-row"><span>Read aloud sleep timer</span>${chips("sleep", [["off", "Off"], ["15", "15 min"], ["30", "30 min"], ["60", "1 hour"], ["chapter", "End of chapter"]], settings.sleep)}</div>` : ""}
        ${app && app.letSleep && !tv ? `<div class="rd-row"><span>Screen goes dark with no page turn for</span>${chips("screenoff", [[0, "Never"], [2, "2 min"], [5, "5 min"], [10, "10 min"]], settings.screenOff)}</div>` : ""}`;
      panel.scrollTop = top;
      const f = (was && panel.querySelector(was)) || panel.querySelector("button.on") || panel.querySelector("button");
      if (f) f.focus({ preventScroll: !!was });
    }

    /** The same button after the panel is drawn again (so the remote stays where it was) */
    function panelKey(el) {
      for (const k of ["theme", "ink", "paper", "font", "size", "margin", "spacing", "weight", "letters", "tog", "bedfrom", "bedto", "flash", "step", "foot", "left", "sleep", "screenoff", "range"]) {
        const v = el.dataset && el.dataset[k];
        if (v != null) return `[data-${k}="${v}"]` + (el.dataset.by ? `[data-by="${el.dataset.by}"]` : "");
      }
      return null;
    }

    function relayout(keepAt, reload) {
      const at = keepAt == null ? (pages > 1 ? page / (pages - 1) : 0) : keepAt;
      // Dotted pictures on or off: the chapter is opened again so each picture starts from the book's own file
      if (reload && book) { loadChapter(chapter, at); return; }
      style();
      setTimeout(() => { measure(); show(Math.round(at * Math.max(0, pages - 1))); try { paint(); } catch (e) {} }, 60);
    }

    // ---------- highlights and notes ----------
    /** The text under [root] with runs of spaces squeezed to one, and where each letter lives */
    function charMap(root) {
      const walk = root.ownerDocument.createTreeWalker(root, 4);
      const out = [], nodes = [], offs = [];
      let n, sp = true;
      while ((n = walk.nextNode())) {
        const v = n.nodeValue;
        for (let i = 0; i < v.length; i++) {
          const ws = /\s/.test(v[i]);
          if (ws && sp) continue;
          sp = ws;
          out.push(ws ? " " : v[i]);
          nodes.push(n);
          offs.push(i);
        }
      }
      return { text: out.join(""), nodes, offs };
    }

    /** Colours this chapter's highlights (newer browsers and web views; older ones still get the list) */
    function paint() {
      const doc = frame.contentDocument, win = frame.contentWindow;
      if (!doc || !doc.body || !win || !win.CSS || !win.CSS.highlights || !win.Highlight) return;
      win.CSS.highlights.delete("bf-mark");
      const here = marks.filter((m) => m.chapter === chapter && m.kind !== "bookmark");
      if (!here.length) return;
      const map = charMap(doc.body);
      const ranges = [];
      for (const m of here) {
        const i = map.text.indexOf(m.text);
        if (i < 0) continue;
        const j = i + m.text.length - 1;
        const r = doc.createRange();
        r.setStart(map.nodes[i], map.offs[i]);
        r.setEnd(map.nodes[j], map.offs[j] + 1);
        ranges.push(r);
      }
      if (ranges.length) win.CSS.highlights.set("bf-mark", new win.Highlight(...ranges));
    }

    /** Press and hold: highlights the sentence under the finger or mouse */
    function holdAt(x, y) {
      const doc = frame.contentDocument;
      if (!doc || !book || ended) return;
      const fr = frame.getBoundingClientRect();
      let node = null, off = 0;
      if (doc.caretRangeFromPoint) {
        const r = doc.caretRangeFromPoint(x - fr.left, y - fr.top);
        if (r) { node = r.startContainer; off = r.startOffset; }
      } else if (doc.caretPositionFromPoint) {
        const c = doc.caretPositionFromPoint(x - fr.left, y - fr.top);
        if (c) { node = c.offsetNode; off = c.offset; }
      }
      if (!node || node.nodeType !== 3 || !node.parentElement) return;
      const block = node.parentElement.closest("p,li,blockquote,h1,h2,h3,h4,h5,h6,td,dd,div") || doc.body;
      const map = charMap(block);
      let at = -1;
      for (let i = 0; i < map.nodes.length; i++) if (map.nodes[i] === node && map.offs[i] >= off) { at = i; break; }
      if (at < 0) at = map.nodes.lastIndexOf(node);
      if (at < 0) return;
      const ends = /[.!?…]+["'”’)\]]*\s/g;
      let a = 0, b = map.text.length, m;
      while ((m = ends.exec(map.text))) {
        const e = m.index + m[0].length;
        if (e <= at) a = e;
        else { b = e; break; }
      }
      const text = map.text.slice(a, b).trim().slice(0, 600).trim();
      if (text.length < 2) return;
      // The word under the finger too: the box shows what it means, with "Highlight this sentence" under it
      let w0 = at, w1 = at;
      while (w0 > 0 && /[\p{L}\p{N}'’-]/u.test(map.text[w0 - 1])) w0--;
      while (w1 < map.text.length && /[\p{L}\p{N}'’-]/u.test(map.text[w1])) w1++;
      const word = map.text.slice(w0, w1).replace(/^['’-]+|['’-]+$/g, "");
      held_word = { text, word };
      wordPanel();
    }

    /** Highlights the sentence that was pressed (from the word box) */
    function highlightHeld() {
      const h = held_word;
      if (!h) return;
      panel.classList.add("hidden");
      if (marks.some((k) => k.chapter === chapter && k.text === h.text)) { showBar(true); panel.classList.remove("hidden"); return marksPanel(); }
      api("POST", "api/books/marks/" + id, { chapter, cpos: pages > 1 ? page / (pages - 1) : 0, text: h.text })
        .then((j) => { marks = j.marks || []; try { paint(); } catch (e) {} toast("Highlighted. Open Highlights to add a note."); })
        .catch((e) => toast(say(e)));
    }

    // ---------- look up a word ----------
    const meanings = {};
    /** What a word means: a free dictionary first, Wiktionary if that one is down (both need the internet) */
    async function meaning(word) {
      const key = word.toLowerCase();
      if (meanings[key]) return meanings[key];
      const got = (list) => (list.length ? (meanings[key] = list.slice(0, 4)) : null);
      try {
        const r = await fetch("https://api.dictionaryapi.dev/api/v2/entries/en/" + encodeURIComponent(key));
        if (r.ok) {
          const j = await r.json();
          const list = [];
          for (const e of j || []) for (const m of e.meanings || []) for (const d of m.definitions || []) list.push({ kind: m.partOfSpeech || "", text: d.definition || "" });
          if (got(list.filter((x) => x.text))) return meanings[key];
        }
      } catch (e) {}
      try {
        const r = await fetch("https://en.wiktionary.org/api/rest_v1/page/definition/" + encodeURIComponent(key));
        if (r.ok) {
          const j = await r.json();
          const list = [];
          for (const m of j.en || []) for (const d of m.definitions || []) {
            const t = new DOMParser().parseFromString(d.definition || "", "text/html").body.textContent.trim();
            if (t) list.push({ kind: (m.partOfSpeech || "").toLowerCase(), text: t });
          }
          if (got(list)) return meanings[key];
        }
      } catch (e) {}
      return null;
    }

    function wordPanel() {
      const h = held_word;
      if (!h) return;
      showBar(false);
      panel.className = "rd-panel rd-word";
      panel.classList.remove("hidden");
      const top = h.word ? `<h3>${esc(h.word)}</h3><div class="rd-means"><p class="rd-sub">Looking it up…</p></div>` : "";
      panel.innerHTML = `${top}<div class="rd-row"><button data-a="hl" class="on">Highlight this sentence</button><button data-a="close-panel">Close</button></div>`;
      const f = panel.querySelector("button");
      if (f) f.focus();
      if (!h.word) return;
      meaning(h.word).then((list) => {
        const box = panel.querySelector(".rd-means");
        if (!box || held_word !== h) return;
        box.innerHTML = list
          ? list.map((d) => `<p>${d.kind ? `<em>${esc(d.kind)}</em> ` : ""}${esc(d.text)}</p>`).join("")
          : `<p class="rd-sub">No meaning found. Looking up words needs the internet.</p>`;
      });
    }

    // ---------- bookmarks ----------
    function bookmarkHere() {
      return marks.find((m) => m.kind === "bookmark" && m.chapter === chapter && Math.round((m.cpos || 0) * Math.max(0, pages - 1)) === page);
    }

    /** The ribbon in the top-right corner shows when this page has a bookmark */
    function ribbon() {
      const b = host.querySelector(".rd-bm");
      if (b) b.classList.toggle("on", !!bookmarkHere());
      const t = bar.querySelector('[data-a="bookmark"]');
      if (t) t.textContent = bookmarkHere() ? "Remove bookmark" : "Bookmark";
    }

    /** Tap the top-right corner (or Bookmark on TV): adds a bookmark to this page, or takes it away */
    function toggleBookmark() {
      if (!book) return;
      const have = bookmarkHere();
      const doc = frame.contentDocument;
      // The first words on the page name the bookmark in Contents
      let words = chapterName() || "Page";
      try {
        const g = geometry();
        const r = doc.caretRangeFromPoint ? doc.caretRangeFromPoint(24, 24) : null;
        if (r && r.startContainer.nodeType === 3) words = r.startContainer.textContent.slice(r.startOffset).replace(/\s+/g, " ").trim().slice(0, 80) || words;
        void g;
      } catch (e) {}
      const body = have ? { id: have.id, remove: true } : { kind: "bookmark", chapter, cpos: pages > 1 ? page / (pages - 1) : 0, text: words };
      api("POST", "api/books/marks/" + id, body)
        .then((j) => { marks = j.marks || []; ribbon(); toast(have ? "Bookmark removed." : "Bookmarked. Find it under Contents."); })
        .catch((e) => toast(say(e)));
    }

    // ---------- search inside the book ----------
    let lastFind = "", findRun = 0;
    function findPanel() {
      panel.className = "rd-panel rd-find";
      panel.innerHTML = `<h3>Search this book</h3>
        <form class="rd-findform"><input class="rd-findbox" type="search" enterkeyhint="search" placeholder="A name or a word" value="${esc(lastFind)}"><button class="on" type="submit">Search</button></form>
        <div class="rd-list rd-results"></div>`;
      const box = panel.querySelector(".rd-findbox");
      panel.querySelector("form").onsubmit = (e) => { e.preventDefault(); runFind(box.value); };
      box.focus();
      if (lastFind) runFind(lastFind);
    }

    async function runFind(q) {
      q = (q || "").trim();
      lastFind = q;
      const out = panel.querySelector(".rd-results");
      if (!out || q.length < 2) return;
      const run = ++findRun;
      out.innerHTML = `<p class="rd-sub">Searching…</p>`;
      const want = q.toLowerCase(), found = [];
      for (let c = 0; c < book.spine.length && found.length < 100; c++) {
        let text = "";
        try {
          const r = await fetch(base + "api/books/x/" + id + "/" + book.spine[c].href.split("/").map(encodeURIComponent).join("/"), { headers: { "X-Benflix-Token": opts.token || "" } });
          const d = new DOMParser().parseFromString(await r.text(), (r.headers.get("Content-Type") || "").includes("xml") ? "application/xhtml+xml" : "text/html");
          // A space after each paragraph, so the bits shown don't run two paragraphs together
          d.querySelectorAll("p,li,h1,h2,h3,h4,h5,h6,blockquote,div,dd,td,br").forEach((e) => e.after(" "));
          text = ((d.body || d.documentElement).textContent || "").replace(/\s+/g, " ");
        } catch (e) { continue; }
        if (run !== findRun) return;
        const low = text.toLowerCase();
        let i = low.indexOf(want), n = 0;
        while (i >= 0 && found.length < 100) {
          found.push({ c, n, bit: text.slice(Math.max(0, i - 50), i + want.length + 60) });
          n++;
          i = low.indexOf(want, i + want.length);
        }
      }
      if (run !== findRun) return;
      const nameOf = (c) => { let best = ""; for (const k of book.chapters || []) if (k.index <= c) best = k.title; return best || "Part " + (c + 1); };
      out.innerHTML = found.length
        ? `<p class="rd-sub">${found.length >= 100 ? "The first 100 places" : found.length + (found.length === 1 ? " place" : " places")}</p>` +
          found.map((f) => `<button data-fgo="${f.c}:${f.n}"><small>${esc(nameOf(f.c))}</small><br>…${esc(f.bit)}…</button>`).join("")
        : `<p class="rd-sub">"${esc(q)}" isn't in this book.</p>`;
    }

    /** The page where the nth match sits (after a search result is picked) */
    function findPage(doc, f) {
      if (!doc.body || !f || !f.text) return null;
      const map = charMap(doc.body);
      const low = map.text.toLowerCase(), want = f.text.toLowerCase();
      let i = low.indexOf(want);
      for (let k = 0; k < f.nth && i >= 0; k++) i = low.indexOf(want, i + want.length);
      if (i < 0 || !map.nodes[i]) return null;
      const r = doc.createRange();
      r.setStart(map.nodes[i], map.offs[i]);
      r.setEnd(map.nodes[i], map.offs[i] + 1);
      const rect = r.getBoundingClientRect();
      const g = geometry();
      const x = rect.left + (doc.scrollingElement || doc.documentElement).scrollLeft;
      try {
        const win = frame.contentWindow;
        if (win.CSS && win.CSS.highlights && win.Highlight) {
          const end = i + f.text.length - 1;
          const hr = doc.createRange();
          hr.setStart(map.nodes[i], map.offs[i]);
          hr.setEnd(map.nodes[end] || map.nodes[i], (map.offs[end] ?? map.offs[i]) + 1);
          win.CSS.highlights.set("bf-find", new win.Highlight(hr));
        }
      } catch (e) {}
      return Math.max(0, Math.floor(x / (g.w + g.gap)));
    }

    // ---------- footnotes ----------
    let noteAt = null;
    /** A footnote link: the note in a small box over the page, instead of jumping to the back of the book */
    async function footnote(a, file, frag) {
      const cur = book.spine[chapter].href;
      const target = file ? new URL(file, "http://x/" + cur).pathname.slice(1) : cur;
      const at = book.spine.findIndex((x) => x.href === decodeURIComponent(target));
      let el = null;
      try {
        if (!file || at === chapter) el = frame.contentDocument.getElementById(frag);
        else {
          const r = await fetch(base + "api/books/x/" + id + "/" + decodeURIComponent(target).split("/").map(encodeURIComponent).join("/"), { headers: { "X-Benflix-Token": opts.token || "" } });
          const d = new DOMParser().parseFromString(await r.text(), (r.headers.get("Content-Type") || "").includes("xml") ? "application/xhtml+xml" : "text/html");
          el = d.getElementById(frag);
        }
      } catch (e) {}
      if (!el) return false;
      // A link that only marks where the note starts: take the paragraph or note around it
      const box = el.closest("aside, li, p, div, dd") || el;
      const text = (box.textContent || "").replace(/\s+/g, " ").trim();
      if (!text) return false;
      noteAt = { chapter: at >= 0 ? at : chapter, frag };
      showBar(false);
      panel.className = "rd-panel rd-word";
      panel.classList.remove("hidden");
      panel.innerHTML = `<h3>Note</h3><p class="rd-notetext">${esc(text.slice(0, 1500))}${text.length > 1500 ? "…" : ""}</p>
        <div class="rd-row"><button data-a="close-panel" class="on">Back to the page</button>${at >= 0 ? '<button data-a="note-go">Go to the note</button>' : ""}</div>`;
      const f = panel.querySelector("button");
      if (f) f.focus();
      return true;
    }

    function isNoteLink(a) {
      const type = (a.getAttribute("epub:type") || a.getAttribute("role") || "").toLowerCase();
      if (type.includes("noteref")) return true;
      const t = (a.textContent || "").trim();
      return !!a.closest("sup") || /^\[?\(?(\d{1,3}|[a-z]|[*†‡§])\)?\]?$/i.test(t);
    }

    function marksPanel(editing) {
      panel.className = "rd-panel";
      const edit = editing && marks.find((m) => m.id === editing);
      if (edit) {
        panel.innerHTML = `<h3>Your note</h3><p class="rd-quote">${esc(edit.text)}</p>
          <textarea class="rd-note" maxlength="500" placeholder="Type a note">${esc(edit.note || "")}</textarea>
          <div class="rd-row"><button data-msave="${esc(edit.id)}" class="on">Save</button><button data-a="marks-list">Cancel</button></div>`;
        const t = panel.querySelector("textarea");
        if (t) t.focus();
        return;
      }
      const hl = marks.filter((m) => m.kind !== "bookmark");
      const none = tv ? "Nothing highlighted yet. Highlight a sentence on your phone or in the browser and it shows up here." : "Nothing highlighted yet. Press and hold a sentence to highlight it.";
      panel.innerHTML = `<h3>Highlights</h3>` + (hl.length
        ? `<div class="rd-marks">${hl.map((m) => `<div class="rd-mark"><button data-mgo="${esc(m.id)}" class="rd-quote">${esc(m.text.length > 160 ? m.text.slice(0, 160) + "…" : m.text)}${m.note ? `<small>${esc(m.note)}</small>` : ""}</button>
            <button data-mnote="${esc(m.id)}">${m.note ? "Change note" : "Add note"}</button><button data-mdel="${esc(m.id)}">Remove</button></div>`).join("")}</div>`
        : `<p class="rd-sub">${none}</p>`);
      const f = panel.querySelector("button");
      if (f) f.focus();
    }

    // ---------- read aloud ----------
    function canSpeak() {
      try {
        if (app) return !!(app.canSpeak && app.canSpeak());
        return !!(synth && synth.getVoices().length);
      } catch (e) { return false; }
    }

    function aloudButton() {
      const b = bar.querySelector('[data-a="aloud"]');
      if (!b) return;
      b.classList.toggle("hidden", !aloud && !canSpeak());
      b.textContent = aloud ? "Stop reading" : "Read aloud";
    }
    if (synth && synth.addEventListener) synth.addEventListener("voiceschanged", aloudButton);

    function blocksOf(doc) {
      if (!doc || !doc.body) return [];
      return Array.from(doc.body.querySelectorAll("p,li,h1,h2,h3,h4,h5,h6,blockquote,dd,td,div"))
        .filter((el) => el.textContent.trim() && !el.querySelector("p,li,blockquote,div,h1,h2,h3,h4,h5,h6,td,dd"));
    }

    function startAloud() {
      if (!book || ended || !canSpeak()) return;
      const blocks = blocksOf(frame.contentDocument);
      const first = (el) => el.getClientRects()[0];
      // Start with the first paragraph that begins on this page (or the one still running onto it)
      let i = blocks.findIndex((el) => { const r = first(el); return r && r.left >= -2; });
      if (i < 0) i = blocks.findIndex((el) => el.getBoundingClientRect().right > 0);
      aloud = { blocks, i: Math.max(0, i), q: [], u: null, since: Date.now(), chapter };
      aloudButton();
      showBar(false);
      speakNext();
    }

    function stopAloud() {
      if (!aloud) return;
      aloud = null;
      try { if (app) { if (app.stopSpeaking) app.stopSpeaking(); } else if (synth) synth.cancel(); } catch (e) {}
      aloudButton();
    }

    function speakNext() {
      if (!aloud || gone) return;
      if (aloud.i >= aloud.blocks.length) {
        if (chapter >= book.spine.length - 1) return stopAloud();
        // Sleep timer: "End of chapter" stops here
        if (settings.sleep === "chapter") { stopAloud(); return toast("Read aloud stopped at the end of the chapter."); }
        return turnTo(chapter + 1, 0).then(() => {
          if (!aloud) return;
          aloud.blocks = blocksOf(frame.contentDocument);
          aloud.i = 0;
          speakNext();
        });
      }
      const el = aloud.blocks[aloud.i];
      const r = el.getClientRects()[0];
      if (r) {
        const g = geometry();
        const d = Math.floor((r.left + 2) / (g.w + g.gap));
        if (d !== 0) { show(page + d); turned(); }
      }
      // Short pieces, one sentence or so each: some voices stop on long ones
      const text = el.textContent.replace(/\s+/g, " ").trim();
      aloud.q = (text.match(/[^.!?…]+[.!?…]*["'”’)\]]*\s*/g) || [text]).reduce((list, part) => {
        const last = list[list.length - 1];
        if (last != null && (last + part).length <= 220) list[list.length - 1] = last + part;
        else list.push(part);
        return list;
      }, []);
      spoke(true);
    }

    /** One piece is done (the app's voice calls this too): say the next piece, or the next paragraph */
    function spoke(first) {
      if (!aloud) return;
      // Sleep timer: stops at the end of a sentence once the time is up
      const mins = +settings.sleep || 0;
      if (mins && Date.now() - aloud.since > mins * 60000) { stopAloud(); return toast("Read aloud stopped (sleep timer)."); }
      const part = aloud.q.shift();
      if (part == null) {
        if (first !== true) lastTurn = Date.now();
        aloud.i++;
        return speakNext();
      }
      try {
        if (app) return app.speak(part);
        const u = new SpeechSynthesisUtterance(part);
        aloud.u = u;
        u.onend = () => { if (aloud && aloud.u === u) spoke(); };
        u.onerror = () => { if (aloud && aloud.u === u) stopAloud(); };
        synth.speak(u);
      } catch (e) { stopAloud(); }
    }

    function setting(k, v) {
      settings[k] = v;
      store("benflix.reader", settings);
      theme();
      relayout();
    }

    host.addEventListener("click", (e) => {
      const b = e.target.closest("button");
      if (!b) {
        // The page's own margins, for a mouse (inside the page the book itself hears the click)
        if (mouse && !e.target.closest(".rd-bar, .rd-panel")) clicked(e.clientX, null, e.detail);
        return;
      }
      if (bar.contains(b)) unpeek(true); // the buttons stay once one is pressed
      const a = b.dataset.a;
      if (a === "close") return close();
      if (a === "close-panel") { panel.classList.add("hidden"); host.focus(); return; }
      if (a === "toc") return panel.classList.contains("hidden") || !panel.querySelector("[data-go]") ? (panel.classList.remove("hidden"), toc()) : panel.classList.add("hidden");
      if (a === "aa") return panel.classList.contains("hidden") || !panel.querySelector("[data-size]") ? (panel.classList.remove("hidden"), aa()) : panel.classList.add("hidden");
      if (a === "marks") return panel.classList.contains("hidden") || !panel.querySelector(".rd-marks, .rd-sub, .rd-note") ? (panel.classList.remove("hidden"), marksPanel()) : panel.classList.add("hidden");
      if (a === "marks-list") return marksPanel();
      if (a === "aloud") return aloud ? stopAloud() : startAloud();
      if (b.dataset.mgo) {
        const m = marks.find((k) => k.id === b.dataset.mgo);
        panel.classList.add("hidden");
        showBar(false);
        if (m) turnTo(m.chapter, m.cpos);
        return;
      }
      if (b.dataset.mnote) return marksPanel(b.dataset.mnote);
      if (b.dataset.mdel || b.dataset.msave) {
        const body = b.dataset.mdel ? { id: b.dataset.mdel, remove: true } : { id: b.dataset.msave, note: (panel.querySelector(".rd-note") || {}).value || "" };
        return api("POST", "api/books/marks/" + id, body).then((j) => { marks = j.marks || []; try { paint(); } catch (e) {} marksPanel(); }).catch((err) => toast(say(err)));
      }
      if (b.dataset.left) { settings.left = b.dataset.left; store("benflix.reader", settings); foot(); return aa(true); }
      if (a === "full") {
        try { document.fullscreenElement ? document.exitFullscreen() : document.documentElement.requestFullscreen(); } catch (e) {}
        return;
      }
      if (a === "send") return api("POST", "api/books/send/" + id).then((j) => toast(j.words || "Sent.")).catch((err) => toast(say(err)));
      if (b.dataset.go != null) {
        panel.classList.add("hidden");
        showBar(false);
        pendingFrag = b.dataset.frag || null;
        return turnTo(+b.dataset.go, 0);
      }
      if (b.dataset.size) { setting("size", Math.max(0, Math.min(SIZES.length - 1, settings.size + +b.dataset.size))); return aa(true); }
      if (b.dataset.theme) {
        // Paper is the E-ink look: grey only and dotted pictures come on with it, and go off with the colour looks
        const k = b.dataset.theme;
        const dotted = !!settings.dither;
        if (k === "paper") { settings.grey = true; settings.dither = true; }
        else if (settings.theme === "paper") { settings.grey = false; settings.dither = false; }
        setting("theme", k);
        // Dots coming on or going off: this chapter's pictures are drawn again (leaving Paper kept them dotted)
        if (!!settings.dither !== dotted || settings.dither) relayout(null, true);
        return aa(true);
      }
      if (b.dataset.font) { setting("font", b.dataset.font); return aa(true); }
      if (b.dataset.ink) { setting("ink", b.dataset.ink); return aa(true); }
      if (b.dataset.paper) { setting("paper", b.dataset.paper); return aa(true); }
      if (b.dataset.margin) { setting("margin", b.dataset.margin); return aa(true); }
      if (b.dataset.spacing) { setting("spacing", b.dataset.spacing); return aa(true); }
      if (b.dataset.weight != null) { setting("weight", +b.dataset.weight); return aa(true); }
      if (b.dataset.letters) { setting("letters", b.dataset.letters); return aa(true); }
      if (b.dataset.bedfrom != null) { setting("bedFrom", +b.dataset.bedfrom); return aa(true); }
      if (b.dataset.bedto != null) { setting("bedTo", +b.dataset.bedto); return aa(true); }
      if (b.dataset.sleep) { settings.sleep = b.dataset.sleep; store("benflix.reader", settings); return aa(true); }
      if (b.dataset.screenoff != null) { settings.screenOff = +b.dataset.screenoff; store("benflix.reader", settings); return aa(true); }
      if (a === "bookmark") return toggleBookmark();
      if (a === "find") return panel.classList.contains("hidden") || !panel.querySelector(".rd-find") ? (panel.classList.remove("hidden"), findPanel()) : panel.classList.add("hidden");
      if (b.dataset.fgo != null) {
        const [c, n] = b.dataset.fgo.split(":").map(Number);
        panel.classList.add("hidden");
        showBar(false);
        pendingFind = { text: lastFind, nth: n };
        return turnTo(c, 0);
      }
      if (b.dataset.bgo) {
        const m = marks.find((k) => k.id === b.dataset.bgo);
        panel.classList.add("hidden");
        showBar(false);
        if (m) turnTo(m.chapter, m.cpos);
        return;
      }
      if (a === "hl") return highlightHeld();
      if (a === "note-go") { const at = noteAt; noteAt = null; panel.classList.add("hidden"); if (at) { pendingFrag = at.frag || null; turnTo(at.chapter, 0); } return; }
      if (b.dataset.flash) { settings.flash = b.dataset.flash; turns = 0; store("benflix.reader", settings); return aa(true); }
      if (b.dataset.foot) { settings.foot = b.dataset.foot; if (settings.foot === "time" && settings.left === "off") settings.left = "chapter"; store("benflix.reader", settings); foot(); return aa(true); }
      if (b.dataset.tog) {
        const k = b.dataset.tog;
        settings[k] = !settings[k];
        store("benflix.reader", settings);
        theme();
        if (k === "justify" || k === "hyphens") relayout();
        if (k === "dither") relayout(null, true);
        if (k === "bed") relayout();
        if (k === "volume" && app && app.volumeKeys) try { app.volumeKeys(!!settings.volume); } catch (e) {}
        return aa(true);
      }
      if (b.dataset.step) {
        const k = b.dataset.step;
        settings[k] = Math.max(0, Math.min(100, (+settings[k] || 0) + +b.dataset.by));
        store("benflix.reader", settings);
        theme();
        return aa(true);
      }
      if (b.dataset.pick) {
        save();
        if (opts.onPick) return opts.onPick(b.dataset.pick);
        if (app && app.openTitle) return app.openTitle(b.dataset.pick);
      }
    });
    // Warmth and brightness sliders change the layers as you drag
    host.addEventListener("input", (e) => {
      const k = e.target && e.target.dataset && e.target.dataset.range;
      if (!k) return;
      settings[k] = Math.max(0, Math.min(100, +e.target.value || 0));
      theme();
    });
    host.addEventListener("change", (e) => {
      if (e.target && e.target.dataset && e.target.dataset.range) store("benflix.reader", settings);
    });
    // A press and hold on the page highlights the sentence there; a quick tap turns the page as before
    let holdT = null, held = false, hx = 0, hy = 0;
    const tapped = (fn) => (e) => {
      if (held) { held = false; return; }
      const link = e && linkAt(e.clientX, e.clientY);
      if (link) return openLink(link);
      fn();
    };
    $(".rd-l").onclick = tapped(() => prev());
    $(".rd-r").onclick = tapped(() => next());
    $(".rd-m").onclick = tapped(() => { if (!panel.classList.contains("hidden")) panel.classList.add("hidden"); else showBar(bar.classList.contains("hidden")); });
    const stage = $(".rd-stage");
    stage.addEventListener("pointerdown", (e) => {
      held = false;
      hx = e.clientX; hy = e.clientY;
      clearTimeout(holdT);
      if (!panel.classList.contains("hidden")) return;
      holdT = setTimeout(() => { held = true; holdAt(hx, hy); }, 550);
    });
    stage.addEventListener("pointermove", (e) => { if (Math.abs(e.clientX - hx) + Math.abs(e.clientY - hy) > 14) clearTimeout(holdT); });
    ["pointerup", "pointercancel", "pointerleave"].forEach((n) => stage.addEventListener(n, () => clearTimeout(holdT)));
    stage.addEventListener("contextmenu", (e) => e.preventDefault());

    let toastT;
    function toast(text) {
      let t = host.querySelector(".rd-toast");
      if (!t) { t = document.createElement("div"); t.className = "rd-toast"; host.appendChild(t); }
      t.textContent = text;
      t.classList.remove("hidden");
      clearTimeout(toastT);
      toastT = setTimeout(() => t.classList.add("hidden"), 3500);
    }

    // ---------- keys (TV remote, keyboard) ----------
    function onKey(e) {
      const k = e.key;
      unpeek();
      const inPanel = !panel.classList.contains("hidden");
      const barOn = !bar.classList.contains("hidden");
      if (e.target && e.target.tagName === "TEXTAREA" && k !== "Escape" && k !== "GoBack" && k !== "BrowserBack") return;
      if (e.target && e.target.type === "range" && (k === "ArrowLeft" || k === "ArrowRight")) return;
      if (k === "Escape" || k === "GoBack" || k === "BrowserBack") { e.preventDefault(); back() || close(); return; }
      if (inPanel || barOn) {
        if (k === "ArrowDown" && barOn && !inPanel) { e.preventDefault(); showBar(false); return; }
        if (k === "ArrowLeft" || k === "ArrowRight" || k === "ArrowUp" || k === "ArrowDown") {
          e.preventDefault();
          moveFocus(k, inPanel ? panel : bar);
        }
        return;
      }
      if (k === "ArrowRight" || k === "PageDown" || k === " " || k === "MediaFastForward") { e.preventDefault(); opts.rtl ? prev() : next(); }
      else if (k === "ArrowLeft" || k === "PageUp" || k === "MediaRewind") { e.preventDefault(); opts.rtl ? next() : prev(); }
      else if (k === "ArrowUp" || k === "Enter" || k === "a" || k === "A") { e.preventDefault(); showBar(true); }
      else if (k === "ArrowDown") { e.preventDefault(); }
    }

    function moveFocus(k, root) {
      const list = Array.from(root.querySelectorAll("button"));
      if (!list.length) return;
      const cur = document.activeElement;
      const i = list.indexOf(cur);
      if (i < 0) return list[0].focus();
      const r = cur.getBoundingClientRect();
      let best = null, bestD = 1e9;
      for (const b of list) {
        if (b === cur) continue;
        const q = b.getBoundingClientRect();
        const dx = q.left + q.width / 2 - (r.left + r.width / 2), dy = q.top + q.height / 2 - (r.top + r.height / 2);
        const ok = k === "ArrowRight" ? dx > 4 : k === "ArrowLeft" ? dx < -4 : k === "ArrowDown" ? dy > 4 : dy < -4;
        if (!ok) continue;
        const d = (k === "ArrowLeft" || k === "ArrowRight") ? Math.abs(dx) + Math.abs(dy) * 3 : Math.abs(dy) + Math.abs(dx) * 0.5;
        if (d < bestD) { bestD = d; best = b; }
      }
      if (best) { best.focus(); best.scrollIntoView({ block: "nearest" }); }
      else if (k === "ArrowDown" && root === bar) showBar(false);
    }

    host.tabIndex = 0;
    host.addEventListener("keydown", onKey);

    function swipes(target) {
      let x0 = null, y0 = 0, t0 = 0;
      target.addEventListener("touchstart", (e) => { const t = e.touches[0]; x0 = t.clientX; y0 = t.clientY; t0 = Date.now(); }, { passive: true });
      target.addEventListener("touchend", (e) => {
        if (x0 == null) return;
        const t = e.changedTouches[0];
        const dx = t.clientX - x0, dy = t.clientY - y0;
        x0 = null;
        if (Math.abs(dx) > 40 && Math.abs(dx) > Math.abs(dy) && Date.now() - t0 < 800) dx < 0 ? next() : prev();
      }, { passive: true });
    }
    swipes(host);
    if (mouse) {
      host.addEventListener("wheel", (e) => { if (!e.target.closest(".rd-panel")) wheeled(e); }, { passive: true });
      host.addEventListener("mousemove", (e) => moved(e.clientY));
    }

    /** Android Back: closes a panel or the bar first. Returns true when it did something. */
    function back() {
      if (!panel.classList.contains("hidden") && !ended) { panel.classList.add("hidden"); host.focus(); return true; }
      if (!bar.classList.contains("hidden")) { showBar(false); return true; }
      return false;
    }

    /** Saves the place one last time and switches the reader fully off (timers and listeners too) */
    function leave() {
      if (shut) return Promise.resolve();
      const last = save();
      shut = true;
      gone = true;
      clearInterval(idleTimer);
      clearTimeout(saveTimer);
      clearTimeout(clickT);
      clearTimeout(peekT);
      window.removeEventListener("resize", onResize);
      document.removeEventListener("visibilitychange", onHide);
      return last;
    }

    function close() {
      if (gone) return;
      stopAloud();
      leave().finally(() => {
        if (opts.onClose) opts.onClose();
        else if (app && app.close) app.close();
      });
    }

    // The TV's screensaver comes on after 15 minutes without a page turn
    let bedWas = bedtime(), dark = false;
    idleTimer = setInterval(() => {
      // Bedtime starting or ending while you read
      if (bedtime() !== bedWas) { bedWas = bedtime(); theme(); relayout(); }
      // Phones: the screen may go dark after a few minutes with no page turn (not while reading aloud)
      const off = +settings.screenOff || 0;
      if (!tv && off && app && app.letSleep && !aloud && !dark && Date.now() - lastTurn > off * 60000) { dark = true; try { app.letSleep(); } catch (e) {} }
      if (dark && Date.now() - lastTurn < 60000) dark = false;
      if (Date.now() - lastTurn > 15 * 60 * 1000 && app && app.idle) { try { app.idle(); } catch (e) {} lastTurn = Date.now(); }
      // Keep the place fresh every 30 seconds while reading
      if (Date.now() - readSince > 30000 && Date.now() - lastTurn < 5 * 60 * 1000) save();
    }, 30000);

    let rz;
    function onResize() { clearTimeout(rz); rz = setTimeout(() => relayout(), 150); }
    window.addEventListener("resize", onResize);
    function onHide() { if (document.hidden) save(); }
    document.addEventListener("visibilitychange", onHide);

    theme();
    if (app && app.volumeKeys) try { app.volumeKeys(!!settings.volume && !tv); } catch (e) {}
    msg("Opening…");
    Promise.all([api("GET", "api/books/epub/" + id), api("GET", "api/books/title/" + id).catch(() => ({}))])
      .then(async ([b, t]) => {
        book = b;
        sizes = b.spine.map((s) => Math.max(1, s.size || 1));
        total = sizes.reduce((a, c) => a + c, 0) || 1;
        const pl = (t && t.place) || {};
        if (!b.spine.length) return msg("This book has no pages", "The file may be damaged. Try asking for it again.");
        msg("");
        pendingCpos = typeof pl.cpos === "number" ? pl.cpos : 0;
        const startAt = typeof opts.chapter === "number" ? opts.chapter : (pl.chapter || 0);
        if (typeof opts.chapter === "number") pendingCpos = 0;
        await loadChapter(Math.min(startAt, b.spine.length - 1), pendingCpos);
        host.focus();
        peek(4000);
        if (opts.onReady) opts.onReady();
        api("GET", "api/books/marks/" + id).then((j) => { marks = j.marks || []; try { paint(); } catch (e) {} }).catch(() => {});
      })
      .catch((e) => msg("Couldn't open this book", say(e)));

    return { close, back, next, prev, save, leave, spoke, stopAloud };
  }

  window.BookReader = { open };
})();
