/* Benflix web: the movie puzzles, made from what's on Tower (the same games and scoring as the app,
   ui/games/puzzles/*.kt, GuessTheMovie.kt and HigherLower.kt).
   Kids profiles only get titles rated for kids (the helper filters every list it passes on). */
"use strict";
(() => {
  const shuffle = (a) => { a = a.slice(); for (let i = a.length - 1; i > 0; i--) { const j = Math.floor(Math.random() * (i + 1)); [a[i], a[j]] = [a[j], a[i]]; } return a; };
  const pickN = (a, n) => shuffle(a).slice(0, n);
  const label = (t) => t.name + (t.year ? ` (${t.year})` : "");

  // ---------- the titles every puzzle picks from (kept 30 minutes) ----------
  const idsIn = async (re) => {
    const libs = (await B.views()).filter((l) => re.test(l.Name || ""));
    const lists = await Promise.all(libs.map((l) => B.get(`/Items?userId=${B.uid()}&ParentId=${l.Id}&IncludeItemTypes=Movie,Series&Recursive=true&EnableImages=false&EnableUserData=false&Limit=3000`).catch(() => ({ Items: [] }))));
    return new Set(lists.flatMap((r) => (r.Items || []).map((x) => x.Id)));
  };
  const toTitle = (it, anime, stand) => {
    if (!it.Name) return null;
    // Jellyfin sometimes keeps the year on the end of a name ("Doctor Who (2005)"): the games show it without
    const name = it.Name.replace(/\s*[(\[](18|19|20)\d{2}[)\]]\s*$/, "").trim() || it.Name;
    let ch = (it.Chapters || []).map((c, i) => ({ c, i })).filter((x) => x.c.ImageTag);
    if (ch.length > 4) ch = ch.slice(1, -1);
    const chapters = shuffle(ch).slice(0, 4).map(({ c, i }) => B.img(it.Id, "Chapter", { w: 1280, tag: c.ImageTag, index: i }));
    const backs = (it.BackdropImageTags || []).map((tag, i) => ({ tag, i })).reverse().slice(0, 3).map(({ tag, i }) => B.img(it.Id, "Backdrop", { w: 1280, tag, index: i }));
    return {
      id: it.Id, name, year: it.ProductionYear || null, series: it.Type === "Series", anime, stand,
      poster: it.ImageTags && it.ImageTags.Primary ? B.img(it.Id, "Primary", { h: 600, tag: it.ImageTags.Primary }) : "",
      backdrop: (it.BackdropImageTags || [])[0] ? { tag: it.BackdropImageTags[0] } : null,
      stills: Array.from(new Set(chapters.concat(backs))),
      overview: it.Overview || "", genres: it.Genres || [], studios: (it.Studios || []).map((s) => s.Name).filter(Boolean),
      tagline: (it.Taglines || [])[0] || "",
      actors: (it.People || []).filter((p) => p.Type === "Actor" && p.Name).slice(0, 12).map((p) => ({ id: p.Id, name: p.Name, role: p.Role || "", photo: p.PrimaryImageTag ? B.img(p.Id, "Primary", { h: 900, tag: p.PrimaryImageTag }) : "" })),
      runtime: it.RunTimeTicks ? Math.round(it.RunTimeTicks / 600000000) : null,
      rating: it.CommunityRating ? Math.round(it.CommunityRating * 10) : 0,
      critics: it.CriticRating ? Math.round(it.CriticRating) : 0,
      watched: !!(it.UserData && it.UserData.Played),
    };
  };
  // One pool per anime mix. "Anime only" loads straight from the anime libraries (it used to pick 500
  // random titles from everything and keep only the anime, which left too few to play).
  const FIELDS = "ImageTypes=Primary&SortBy=Random&Fields=Overview,People,Genres,Studios,Chapters,Taglines&EnableUserData=true";
  const pool = (mode) => B.cached("bgpool-" + mode, 1800000, async () => {
    const [anime, stand] = await Promise.all([idsIn(/anime/i).catch(() => new Set()), idsIn(/stand/i).catch(() => new Set())]);
    let items;
    if (mode === "ONLY") {
      const libs = (await B.views()).filter((l) => /anime/i.test(l.Name || ""));
      const each = Math.max(150, Math.floor(500 / Math.max(1, libs.length)));
      const lists = await Promise.all(libs.map((l) => B.get(`/Items?userId=${B.uid()}&ParentId=${l.Id}&IncludeItemTypes=Movie,Series&Recursive=true&${FIELDS}&Limit=${each}`)));
      items = lists.flatMap((r) => r.Items || []);
    } else {
      const extra = mode === "NONE" ? Math.min(500, anime.size) : 0;
      items = ((await B.get(`/Items?userId=${B.uid()}&IncludeItemTypes=Movie,Series&Recursive=true&${FIELDS}&Limit=${500 + extra}`)).Items || []);
    }
    // Movies this person has watched, so there are always some they know (none if Tower can't say)
    const known = ((await B.get(`/Items?userId=${B.uid()}&IncludeItemTypes=Movie&Recursive=true&${FIELDS}&IsPlayed=true&Limit=150`).catch(() => ({}))).Items || []);
    items = known.concat(items);
    const seen = new Set();
    return items.map((it) => toTitle(it, anime.has(it.Id), stand.has(it.Id)))
      .filter((t) => t && (mode === "ONLY" ? t.anime : mode === "NONE" ? !t.anime : true))
      .filter((t) => !seen.has(t.name.toLowerCase()) && seen.add(t.name.toLowerCase()))
      .slice(0, 650);
  });
  const mode = () => (B.me.kids ? "MIXED" : B.bgAnime());
  const titles = () => pool(mode());
  // Only points at the anime switch when it is narrowing the titles
  const tip = () => ({ MIXED: "", ONLY: " There isn't enough anime yet. Set the game's page to \"Mixed in\".", NONE: " Set the game's page to \"Mixed in\"." })[mode()];

  // ---------- shared screen pieces ----------
  const screen = (ctx, html) => { ctx.stage.innerHTML = `<div class="bgq">${html}</div>`; return $(".bgq", ctx.stage); };
  const notEnough = (ctx, text) => {
    screen(ctx, `<div class="bg-msg"><h2>Not enough to play yet</h2><p class="dim">${esc(text)}</p><button class="btn white" id="bgBack">Back</button></div>`);
    $("#bgBack").onclick = ctx.quit;
  };
  const failed = (ctx, e) => {
    console.warn(e);
    screen(ctx, `<div class="bg-msg"><h2>Couldn't load from Tower</h2><p class="dim">Try again in a moment.</p><button class="btn white" id="bgRetry">Try again</button> <button class="btn" id="bgBack">Back</button></div>`);
    $("#bgRetry").onclick = ctx.again; $("#bgBack").onclick = ctx.quit;
  };
  // The scoreboard bar (Ben's pick: the new game look): the game's colour square and name, then round, points
  // and best as chips, and dots for lives left when the game has them
  const chips = (line) => line.split("·").map((x) => x.trim()).filter((x) => x && !/best 0$/i.test(x)).map((x) => `<i class="${/best/i.test(x) ? "best" : ""}">${esc(x)}</i>`).join("");
  const dots = (left, of) => `<i class="gs">Lives ${Array.from({ length: of }, (_, k) => `<u class="${k < left ? "on" : ""}"></u>`).join("")}</i>`;
  const head = (title, line, guesses) => `<div class="bgq-head" aria-label="${esc(title)}"><span id="bgLine">${chips(line)}${guesses ? `<em id="bgGs">${dots(guesses[0], guesses[1])}</em>` : ""}</span></div>`;
  /** Points a run earned, for the end screen's "Your run" posters */
  const runPick = (t, badge) => ({ t, badge });
  /** Choice buttons; number keys pick them too. Returns a function that turns them off. */
  const choices = (box, names, onPick) => {
    box.innerHTML = names.map((n, i) => `<button class="btn bg-choice" data-i="${i}"><span class="n">${i + 1}</span>${esc(n)}</button>`).join("");
    box.onclick = (e) => { const b = e.target.closest(".bg-choice"); if (b && !b.disabled) onPick(names[+b.dataset.i], b); };
    const first = $(".bg-choice", box); if (first) setTimeout(() => first.focus({ preventScroll: true }), 30);
  };
  let keyFn = null;
  document.addEventListener("keydown", (e) => {
    if (!keyFn || !/^#\/playb\//.test(location.hash)) return;
    if (/^[1-9]$/.test(e.key)) { const b = $$(".bgq .bg-choice")[+e.key - 1]; if (b && !b.disabled) { e.preventDefault(); b.click(); } }
    else if (/^Arrow/.test(e.key)) {
      const list = $$(".bgq .bg-choice:not([disabled]), .bgq .bg-slot, .bgq .bg-cell:not([disabled])");
      const i = list.indexOf(document.activeElement);
      if (i < 0) { if (list[0]) { e.preventDefault(); list[0].focus(); } return; }
      const cols = Math.max(1, Math.round(list[0].parentElement.clientWidth / (list[0].offsetWidth || 1)));
      const step = { ArrowLeft: -1, ArrowRight: 1, ArrowUp: -cols, ArrowDown: cols }[e.key];
      const n = list[i + step]; if (n) { e.preventDefault(); n.focus(); }
    }
  });
  const timers = (ctx) => { const list = []; B.onLeave(() => list.forEach(clearInterval)); return (fn, ms) => { const t = setInterval(() => { if (!ctx.alive()) clearInterval(t); else fn(); }, ms); list.push(t); return t; }; };
  // Wrong answers that look just as likely (same kind, shared genres, around the same year), so it's not a
  // guess by elimination (Ben 2026-11-22). A little randomness keeps them from always being the same few.
  const lookAlikes = (pool, answer, n, keep) => {
    const g = new Set(answer.genres || []);
    // Anime answers get anime choices and the other way round (Ben: one anime choice gives it away)
    let from = pool.filter((t) => t.name !== answer.name && (!keep || keep(t)));
    const same = from.filter((t) => !!t.anime === !!answer.anime);
    if (same.length >= n) from = same;
    const scored = from.map((t) => {
      let sc = Math.random() * 3 + (t.genres || []).filter((x) => g.has(x)).length * 3 + (t.series === answer.series ? 4 : 0);
      if (t.year && answer.year) sc += Math.max(0, 6 - Math.floor(Math.abs(t.year - answer.year) / 2));
      return [t, sc];
    }).sort((a, b) => b[1] - a[1]);
    const seen = new Set(), out = [];
    for (const [t] of scored) { if (!seen.has(t.name)) { seen.add(t.name); out.push(t); } if (out.length >= n * 3) break; }
    return pickN(out, n);
  };
  const otherNames = (pool, answer, n, keep) => lookAlikes(pool, answer, n, keep).map((t) => t.name);
  // Fewer repeats: each game remembers the last 80 titles this person saw and deals unseen ones first
  const seenKey = (game) => `benflix.seen.${B.me.id}.${game}`;
  const seenList = (game) => { try { return JSON.parse(localStorage.getItem(seenKey(game)) || "[]"); } catch (e) { return []; } };
  const saw = (game, id) => { try { const l = seenList(game).filter((x) => x !== id); l.push(id); localStorage.setItem(seenKey(game), JSON.stringify(l.slice(-80))); } catch (e) { /* private window */ } };
  const fresh = (game, list, id) => { const seen = seenList(game), key = id || ((t) => t.id); const sh = shuffle(list); const nw = sh.filter((t) => !seen.includes(key(t))); return nw.filter((t) => t.watched).concat(nw.filter((t) => !t.watched), sh.filter((t) => seen.includes(key(t))).sort((a, b) => seen.indexOf(key(a)) - seen.indexOf(key(b)))); };
  const YEAR_IN_NAME = /\b(18|19|20)\d{2}\b/;

  // The easier rules (the same as the app's PuzzleRules.kt): three lives, the first ones far apart then closer,
  // and a third right answer in a row (and every one after) counts double
  const LIVES = 3;
  const easing = (start, end, done) => start - Math.trunc((start - end) * Math.min(done, 10) / 10);
  const pickFar = (deck, want, gap) => {
    const gaps = deck.slice(0, 40).map(gap), far = gaps.findIndex((g) => g >= want);
    return deck.splice(far >= 0 ? far : Math.max(0, gaps.indexOf(Math.max(...gaps))), 1)[0];
  };

  const PUZ = {};

  // Scene by scene: 400 / 300 / 200 / 100 points for each scene shown; out of scenes ends the run
  // Scenes are real frames Tower takes from the movie file itself (benflix_scenes.py), spread across the movie,
  // so every scene is different. Without them (older Tower) it falls back to chapter and background pictures.
  const frames = (t) => shuffle([0, 1, 2, 3, 4, 5]).slice(0, 4).map((n) => `api/scenes/${t.id.replace(/-/g, "")}/${n}.jpg?api_key=${encodeURIComponent(B.me.token)}`);
  // Timeline: slot each poster into a growing line of years; a miss shows where it goes and costs a life (score = placed right)
  PUZ.TIMELINE = async (ctx) => {
    // Names with a year in them ("Halloween 2018") would give the answer away
    const pool = (await titles()).filter((t) => t.year && t.poster && !YEAR_IN_NAME.test(t.name));
    if (pool.length < 8) return notEnough(ctx, "Timeline needs at least 8 titles with a year on Tower." + tip());
    const deck = fresh("TIMELINE", pool);
    const line = [deck.shift()];
    let score = 0, lives = LIVES, busy = false;
    const deal = () => { const t = pickFar(deck, easing(10, 1, score), (x) => Math.min(...line.map((l) => Math.abs(l.year - x.year)))); saw("TIMELINE", t.id); return t; };
    const end = (title, body, answer) => B.bgOver(ctx, title, body, score, { run: line.map((t) => runPick(t, String(t.year))), answer });
    const card = (t, year) => `<div class="bg-tl"><img src="${t.poster}" alt=""><b>${esc(t.name)}</b>${year ? `<span>${t.year}</span>` : ""}</div>`;
    // The line (Ben's pick: the new Timeline look): a real line with a tick and year for each poster, the
    // posters taking turns above and below it, and a round + spot on the line before, between and after them
    const placed = (t, i) => `<div class="bg-tlp ${i % 2 ? "down" : "up"}"><div class="bg-tl"><img src="${t.poster}" alt=""><span>${t.year}</span></div><em></em></div>`;
    const draw = (cur, msg, at) => {
      const q = screen(ctx, `${head("Timeline", `${score} right · Best ${ctx.best()}`, [lives, LIVES])}<div class="bg-tl-new">${card(cur, false)}<div><div class="bgq-say">${esc(msg || "Where does it go? Pick a + spot on the line. Older on the left.")}</div></div></div><div class="bg-line" id="bgLn">${line.map((t, i) => `<button class="bg-slot" data-s="${i}" aria-label="Here">+</button>${placed(t, i)}`).join("")}<button class="bg-slot" data-s="${line.length}" aria-label="Here">+</button></div>`);
      const slots = $$(".bg-slot", q);
      setTimeout(() => { const mid = slots[at == null ? Math.floor(slots.length / 2) : at]; if (mid) { mid.focus({ preventScroll: true }); mid.scrollIntoView({ inline: "center", block: "nearest" }); } }, 30);
      $("#bgLn", q).onclick = (e) => {
        const b = e.target.closest(".bg-slot"); if (!b || busy) return;
        const s = +b.dataset.s;
        const before = s > 0 ? line[s - 1].year : -1e9, after = s < line.length ? line[s].year : 1e9;
        if (cur.year >= before && cur.year <= after) {
          line.splice(s, 0, cur); score++; B.bgSound("point");
          if (!deck.length) { end("You placed every title!", `Your line has ${line.length} titles.`); return; }
          draw(deal(), `Right! ${label(cur)}`);
        } else {
          B.bgSound("miss");
          const r = line.findIndex((t) => t.year > cur.year), ri = r < 0 ? line.length : r;
          const A = line[ri - 1], Bt = line[ri];
          const where = !A ? `before ${label(Bt)}` : !Bt ? `after ${label(A)}` : `between ${label(A)} and ${label(Bt)}`;
          line.splice(ri, 0, cur); lives--;
          if (lives <= 0) { end("Good game!", `${label(cur)} goes ${where}.\nYou placed ${score} right.`, cur); return; }
          // The missed one goes on the line where it belongs, and stays there
          busy = true; draw(cur, `Just missed! It goes here: ${label(cur)}. Keep going!`, ri);
          setTimeout(() => { busy = false; if (!ctx.alive()) return; if (deck.length) draw(deal()); else end("Good game!", `You placed ${score} right.`); }, 2800);
        }
      };
    };
    keyFn = true; draw(deal());
  };

  // Guess the movie (Ben 2026-12-07: Guess the movie, Movie riddle, Poster puzzle and Scene by scene folded into
  // one): 10 rounds, each a different kind in turn: a blurry picture that sharpens, clues that get easier, a poster
  // under tiles that flip away, and a real scene from the movie. Up to 1,000 points for speed.
  const hideIn = (m, text) => {
    const re = (x) => new RegExp(x.replace(/[.*+?^${}()|[\]\\]/g, "\\$&"), "ig");
    let out = m.name.length > 2 ? text.replace(re(m.name), "▇▇▇▇") : text;
    const sr = m.name.split(":")[0].trim();
    if (sr.length > 3 && sr !== m.name) out = out.replace(re(sr), "▇▇▇▇");
    return out;
  };
  const riddleClues = (m) => {
    const g = m.genres.slice(0, 2);
    const first = `A ${m.year ? m.year + " " : ""}${g.length ? g.join(" and ").toLowerCase() + " movie" : "movie"}${m.tagline ? `:\n“${hideIn(m, m.tagline)}”` : ""}`;
    const s = (m.overview.split(/(?<=[.!?])\s+/)[0] || "");
    const cast = m.actors.slice(0, 3).map((a) => a.name);
    return [first, s.length > 20 ? `“${hideIn(m, s)}”` : null, cast.length ? "Starring " + cast.join(", ") : null].filter(Boolean);
  };
  const KINDS = ["pic", "clues", "poster", "scene"];
  const KIND_SAY = { pic: "The picture gets sharper", clues: "More clues show as you wait", poster: "Tiles flip off the poster", scene: "A scene from the movie" };
  PUZ.GUESS = async (ctx) => {
    const [all, real] = await Promise.all([titles(), B.call("GET", "api/scenes/ok").then((r) => !!(r && r.ok)).catch(() => false)]);
    const pool = all.filter((t) => !t.series && t.backdrop);
    if (pool.length < 4) return notEnough(ctx, "Guess the movie needs at least 4 movies with pictures on Tower." + tip());
    const every = timers(ctx);
    const rounds = fresh("GUESS", pool).slice(0, 10);
    rounds.forEach((t) => saw("GUESS", t.id));
    let i = 0, score = 0, correct = 0, row = 0;
    const BLUR = [60, 35, 20, 10, 4, 0];
    const play = () => {
      if (i >= rounds.length) { B.bgOver(ctx, "All done!", `You got ${correct} of ${rounds.length} right for ${score.toLocaleString()} points.`, score); return; }
      const m = rounds[i++];
      const cl = riddleClues(m);
      // Each round a different kind in turn; a kind this movie can't do falls back to the blurry picture
      let kind = KINDS[(i - 1) % KINDS.length];
      if (kind === "clues" && cl.length < 2) kind = "pic";
      if (kind === "poster" && !m.poster) kind = "pic";
      const sceneUrl = kind === "scene" ? (real ? frames(m)[0] : m.stills[0]) : null;
      if (kind === "scene" && !sceneUrl) kind = "pic";
      const names = shuffle(otherNames(pool, m, 3).concat(m.name));
      const base = B.img(m.id, "Backdrop", { w: 1280, tag: m.backdrop.tag, index: 0 });
      const stage =
        kind === "pic" ? `<div class="bgq-pic wide"><img id="bgPic" src="${base}&blur=${BLUR[0]}" alt=""></div>`
        : kind === "scene" ? `<div class="bgq-pic wide"><img id="bgPic" src="${sceneUrl}" alt=""></div>`
        : kind === "poster" ? `<div class="bgq-pic tall"><img src="${m.poster}" alt=""><div class="bg-tiles">${"<i></i>".repeat(16)}</div></div>`
        : `<div class="bgq-clue" id="bgClues"></div>`;
      const q = screen(ctx, `${head("Guess the movie", `Round ${i} of ${rounds.length} · ${score.toLocaleString()} points · Your best ${ctx.best().toLocaleString()}`)}${stage}<div class="bgq-say" id="bgSay">${row >= 2 ? `${row} in a row! This one counts double.` : KIND_SAY[kind]}</div><div class="bgq-choices four" id="bgCh"></div><p style="text-align:center;margin:12px 0 0"><button class="btn bg-choice" id="bgTwo" style="width:auto">Take two away (half the points)</button></p>`);
      if (kind === "pic") BLUR.slice(1).forEach((b) => { const im = new Image(); im.src = `${base}&blur=${b}`; });
      // Tower couldn't take a frame from this one: show one of its own pictures instead
      if (kind === "scene") $("#bgPic", q).onerror = (e) => { if (m.stills[0] && !e.target.src.endsWith(m.stills[0])) e.target.src = m.stills[0]; else if (!e.target.src.startsWith(base)) e.target.src = base; };
      const tiles = kind === "poster" ? $$(".bg-tiles i", q) : [];
      const order = shuffle(tiles.map((_, k) => k));
      const started = Date.now();
      let step = 0, done = false, two = false;
      $("#bgTwo", q).onclick = () => {
        if (done || two) return;
        two = true;
        const wrong = pickN(names.filter((n) => n !== m.name), 2);
        $$("#bgCh .bg-choice", q).forEach((x) => { if (wrong.includes(names[+x.dataset.i])) { x.disabled = true; x.style.visibility = "hidden"; } });
        $("#bgTwo", q).disabled = true; $("#bgTwo", q).textContent = "Two are gone";
        const left = $("#bgCh .bg-choice:not([disabled])", q); if (left) left.focus({ preventScroll: true });
      };
      const paintClues = () => { const shown = Math.min(cl.length, 1 + Math.floor((Date.now() - started) / 5000)); $("#bgClues", q).innerHTML = cl.slice(0, shown).map((c) => `<p>${esc(c).replace(/\n/g, "<br>")}</p>`).join(""); };
      if (kind === "clues") paintClues();
      const t = every(() => {
        if (done) return;
        if (kind === "pic" && step < BLUR.length - 1) { step++; $("#bgPic", q).src = `${base}${BLUR[step] ? `&blur=${BLUR[step]}` : ""}`; }
        if (kind === "clues") paintClues();
        // At most 10 of the 16 tiles flip: the whole poster never shows
        if (kind === "poster" && step < 10) { tiles[order[step++]].classList.add("off"); B.bgSound("flip"); }
      }, kind === "poster" ? 900 : kind === "clues" ? 500 : 2000);
      choices($("#bgCh", q), names, (n, b) => {
        if (done) return;
        done = true; clearInterval(t);
        $$(".bg-choice", q).forEach((x) => { x.disabled = true; if (x.textContent.slice(1) === m.name) x.classList.add("right"); });
        if (kind === "pic") $("#bgPic", q).src = base;
        if (kind === "poster") tiles.forEach((x) => x.classList.add("off"));
        if (kind === "clues") $("#bgClues", q).innerHTML = cl.map((c) => `<p>${esc(c).replace(/\n/g, "<br>")}</p>`).join("");
        if (n === m.name) {
          let pts = Math.max(300, Math.round(1000 - (Date.now() - started) / 25));
          if (two) pts = Math.floor(pts / 2);
          if (row++ >= 2) pts *= 2;
          score += pts; correct++; B.bgSound("point"); $("#bgSay", q).textContent = `Right! +${pts}`;
        } else { row = 0; b.classList.add("wrong"); B.bgSound("miss"); $("#bgSay", q).textContent = `It was ${label(m)}.`; }
        setTimeout(() => ctx.alive() && play(), 1600);
      });
    };
    keyFn = true; play();
  };

  // Higher or Lower: is the next one's number higher or lower? The first pairs are far apart, then they get
  // closer; three lives (score = right answers).
  // Modes (Ben's pick): IMDb rating, release year, running time, Rotten Tomatoes, or a mix. Each keeps its own
  // best; IMDb keeps the old best and is the one on the "Highest scores" board.
  const HL = {
    IMDB: { title: "IMDb rating", q: "Is the second one rated higher or lower on IMDb?", v: (t) => t.rating || null, show: (t) => `IMDb ${(t.rating / 10).toFixed(1)}`, hide: "IMDb ?", up: "▲ Higher", down: "▼ Lower", far: 15, close: 2 },
    YEAR: { title: "Release year", q: "Did the second one come out later or earlier?", v: (t) => t.year || null, show: (t) => String(t.year), hide: "?", up: "▲ Later", down: "▼ Earlier", far: 15, close: 2 },
    LENGTH: { title: "Running time", q: "Is the second one longer or shorter?", v: (t) => (!t.series && t.runtime >= 20 ? t.runtime : null), show: (t) => (t.runtime >= 60 ? `${Math.floor(t.runtime / 60)}h ${t.runtime % 60}m` : `${t.runtime}m`), hide: "?", up: "▲ Longer", down: "▼ Shorter", far: 40, close: 5 },
    CRITICS: { title: "Rotten Tomatoes", q: "Did critics score the second one higher or lower?", v: (t) => (t.critics > 0 ? t.critics : null), show: (t) => `🍅 ${t.critics}%`, hide: "🍅 ?", up: "▲ Higher", down: "▼ Lower", far: 35, close: 5 },
    MIX: { title: "Mix", q: "A different question every round." },
  };
  const MIXED = ["IMDB", "YEAR", "LENGTH", "CRITICS"];
  const hlBestKey = (m) => `benflix.hl.${B.me.id}.${m}`;
  const hlBest = (m, ctx) => { if (m === "IMDB") return ctx.best(); try { return +localStorage.getItem(hlBestKey(m)) || 0; } catch (e) { return 0; } };
  PUZ.HIGHER_LOWER = async (ctx) => {
    const all = (await titles()).filter((t) => t.poster);
    const playable = (m) => (m === "MIX" ? all.filter((t) => MIXED.filter((k) => HL[k].v(t) != null).length >= 2) : all.filter((t) => HL[m].v(t) != null));
    if (Object.keys(HL).every((m) => playable(m).length < 6)) return notEnough(ctx, "Higher or Lower needs at least 6 titles with an IMDb rating on Tower." + tip());
    // The mode picker
    const pick = () => {
      const q = screen(ctx, `${head("Higher or Lower", "Pick what to compare")}<div class="bg-modes" id="bgModes">${Object.keys(HL).map((m) => { const ok = playable(m).length >= 6; return `<button class="btn bg-choice bg-mode" data-m="${m}" ${ok ? "" : "disabled"}><span><b>${esc(HL[m].title)}</b><small>${esc(ok ? HL[m].q : "Not enough titles with this on Tower yet")}</small></span><em>Best ${hlBest(m, ctx)}</em></button>`; }).join("")}</div>`);
      const first = $(".bg-mode:not([disabled])", q); if (first) setTimeout(() => first.focus({ preventScroll: true }), 30);
      $("#bgModes", q).onclick = (e) => { const b = e.target.closest(".bg-mode"); if (b && !b.disabled) play(b.dataset.m); };
    };
    const play = (mode) => {
      const pool = playable(mode), dk = mode === "IMDB" ? "HIGHER_LOWER" : `HIGHER_LOWER_${mode}`;
      let deck = fresh(dk, pool), score = 0, lives = LIVES;
      let a = deck.shift();
      const statFor = (x, y) => (mode !== "MIX" ? mode : pickN(MIXED.filter((k) => HL[k].v(x) != null && HL[k].v(y) != null), 1)[0] || "YEAR");
      const extra = { again: () => play(mode), other: ["Change mode", pick] };
      const over = (b, stat) => {
        if (mode === "IMDB") { B.bgOver(ctx, "Good game!", `${label(b)}: ${HL[stat].show(b)}.\nYou got ${score} right.`, score, Object.assign({ answer: b }, extra)); return; }
        let best = hlBest(mode, ctx), newBest = false;
        if (score > best) { newBest = true; best = score; try { localStorage.setItem(hlBestKey(mode), String(score)); } catch (e) { /* private window */ } }
        B.bgOver(ctx, newBest ? `New best: ${score}!` : "Good game!", `${label(b)}: ${HL[stat].show(b)}.\nYou got ${score} right. Your best in ${HL[mode].title}: ${best}.`, score, Object.assign({ answer: b, local: { best, newBest } }, extra));
      };
      // The face-off (Ben's pick): each movie on its own half with its background picture behind it and a VS badge
      const side = (t, stat, show, cls) => `<div class="bg-hl ${cls || ""}">${t.backdrop ? `<img class="bk" src="${B.img(t.id, "Backdrop", { w: 960, tag: t.backdrop.tag, index: 0 })}" alt="">` : ""}<img class="p" src="${t.poster}" alt=""><div class="w"><b class="${t.name.length > 38 ? "xl" : t.name.length > 22 ? "l" : ""}" title="${esc(t.name)}">${esc(t.name)}</b>${stat !== "YEAR" && t.year ? `<small>${t.year}</small>` : ""}<span class="r">${show ? esc(HL[stat].show(t)) : esc(HL[stat].hide)}</span></div></div>`;
      const next = () => {
        if (!deck.length) deck = fresh(dk, pool.filter((t) => t !== a));
        let stat = mode !== "MIX" ? mode : pickN(MIXED.filter((k) => HL[k].v(a) != null), 1)[0] || "YEAR";
        const b = pickFar(deck, easing(HL[stat].far, HL[stat].close, score), (t) => (HL[stat].v(t) == null ? -1 : Math.abs(HL[stat].v(t) - (HL[stat].v(a) || 0))));
        if (HL[stat].v(b) == null) stat = statFor(a, b);
        saw(dk, b.id);
        const q = screen(ctx, `${head("Higher or Lower", `${HL[mode].title} · ${score} right · Best ${Math.max(hlBest(mode, ctx), score)}`, [lives, LIVES])}<div class="bgq-say">${esc(HL[stat].q)}</div><div class="bg-hls">${side(a, stat, true)}<div class="bg-vs">VS</div><div id="bgB" class="fadein">${side(b, stat, false)}</div></div><div class="bgq-say" id="bgSay"> </div><div class="bgq-choices two" id="bgCh"></div>`);
        choices($("#bgCh", q), [HL[stat].up, HL[stat].down], (n, btn) => {
          $$(".bg-choice", q).forEach((x) => { x.disabled = true; });
          const va = HL[stat].v(a) || 0, vb = HL[stat].v(b) || 0;
          const right = va === vb || (n === HL[stat].up ? vb > va : vb < va);
          $("#bgB", q).innerHTML = side(b, stat, true, right ? "good" : "bad");
          if (right) {
            score++; btn.classList.add("right"); B.bgSound("point"); $("#bgSay", q).textContent = `Right! It's ${HL[stat].show(b)}`;
            a = b; setTimeout(() => ctx.alive() && next(), 1300);
          } else {
            btn.classList.add("wrong"); B.bgSound("miss"); $("#bgSay", q).textContent = `Nope, it's ${HL[stat].show(b)}`;
            lives--;
            const g = $("#bgGs", q); if (g) g.innerHTML = dots(lives, LIVES);
            setTimeout(() => { if (!ctx.alive()) return; if (lives > 0) { a = b; next(); } else over(b, stat); }, 1500);
          }
        });
      };
      next();
    };
    keyFn = true; pick();
  };

  // 60-second blitz: true or false lines about what's on Tower; a wrong answer costs nothing (score = right answers)
  PUZ.BLITZ = async (ctx) => {
    const pool = (await titles()).filter((t) => t.year);
    if (pool.length < 12) return notEnough(ctx, "60-second blitz needs at least 12 titles on Tower." + tip());
    const every = timers(ctx);
    const genres = [...new Set(pool.flatMap((t) => t.genres))];
    let deck = fresh("BLITZ", pool), right = 0, wrong = 0, busy = false;
    const run = [];
    const nextTitle = () => { if (!deck.length) deck = fresh("BLITZ", pool); const t = deck.shift(); saw("BLITZ", t.id); return t; };
    const fact = () => {
      const t = nextTitle(), yes = Math.random() < 0.5;
      const lines = [60, 70, 80].filter((x) => Math.abs(t.rating - x) >= 5);
      const far = pickN(pool.filter((x) => Math.abs(x.year - t.year) >= 8 && x.name !== t.name), 1)[0];
      const kinds = ["decade"].concat(far ? ["before"] : [], t.actors.length ? ["actor"] : [], t.rating && lines.length ? ["rating"] : [], !t.series && t.runtime && Math.abs(t.runtime - 120) >= 15 ? ["length"] : [], t.genres.length ? ["genre"] : []);
      const k = pickN(kinds, 1)[0];
      if (k === "actor") {
        const other = pickN(pool.filter((x) => x.id !== t.id && x.genres.some((g) => t.genres.includes(g))).flatMap((x) => x.actors.slice(0, 5)).filter((a) => !t.actors.some((b) => b.name === a.name)), 1)[0];
        const real = yes || !other;
        return { t, text: `${real ? pickN(t.actors.slice(0, 3), 1)[0].name : other.name} is in ${t.name}`, truth: real };
      }
      if (k === "rating") { const line = pickN(lines, 1)[0]; return { t, text: `${t.name} is rated ${(line / 10).toFixed(1)} or more on IMDb`, truth: t.rating >= line }; }
      if (k === "length") return { t, text: `${t.name} is longer than 2 hours`, truth: t.runtime > 120 };
      if (k === "genre") {
        const g = yes ? pickN(t.genres, 1)[0] : (pickN(genres.filter((x) => !t.genres.includes(x)), 1)[0] || t.genres[0]);
        return { t, text: `${t.name} is ${/^[aeiou]/i.test(g) ? "an" : "a"} ${g.toLowerCase()} ${t.series ? "show" : "movie"}`, truth: t.genres.includes(g) };
      }
      if (k === "before") return { t, text: `${t.name} came out before ${far.name}`, truth: t.year < far.year };
      const real = Math.floor(t.year / 10) * 10, last = Math.floor(Math.max(...pool.map((x) => x.year)) / 10) * 10, off = [];
      for (let d = 1950; d <= last; d += 10) if (Math.abs(d - real) >= 20) off.push(d);
      const shown = yes ? real : pickN(off, 1)[0] || real;
      return { t, text: `${t.name} came out in the ${shown}s`, truth: shown === real };
    };
    const endsAt = Date.now() + 60000;
    let f = fact(), over = false;
    const draw = (say, good) => {
      const left = Math.max(0, endsAt - Date.now());
      const q = screen(ctx, `${head("60-second blitz", `${Math.ceil(left / 1000)}s left · ${right} right · Best ${ctx.best()}`)}<div class="bg-clock"><i id="bgClk" style="width:${(left / 600).toFixed(1)}%"></i></div><div class="bg-blitz">${f.t.poster ? `<img src="${f.t.poster}" alt="">` : ""}<b>${esc(f.text)}</b></div><div class="bgq-say ${good === false ? "bad" : ""}" id="bgSay">${esc(say || "True or false?")}</div><div class="bgq-choices two" id="bgCh"></div>`);
      choices($("#bgCh", q), ["✓ True", "✗ False"], (n, b) => {
        if (busy || over) return;
        busy = true;
        const ok = (n === "✓ True") === f.truth;
        $$(".bg-choice", q).forEach((x) => { x.disabled = true; });
        b.classList.add(ok ? "right" : "wrong");
        if (ok) { right++; run.push(runPick(f.t, "✓")); B.bgSound("point"); } else { wrong++; B.bgSound("miss"); $("#bgSay", q).textContent = `It was ${f.truth ? "true" : "false"}. Keep going!`; }
        setTimeout(() => { busy = false; if (!over && ctx.alive()) { f = fact(); draw(); } }, ok ? 350 : 900);
      });
    };
    draw();
    const t = every(() => {
      if (over) return;
      const left = Math.max(0, endsAt - Date.now());
      const c = $("#bgClk"); if (c) { c.style.width = `${(left / 600).toFixed(1)}%`; }
      const line = $("#bgLine"); if (line) line.innerHTML = chips(`${Math.ceil(left / 1000)}s left · ${right} right · Best ${ctx.best()}`);
      if (left <= 0) { over = true; clearInterval(t); B.bgOver(ctx, "Time's up!", `${right} right and ${wrong} wrong in 60 seconds.`, right, { run }); }
    }, 200);
    keyFn = true;
  };

  B.bgPuzzle = async (ctx) => {
    const fn = PUZ[ctx.game.key];
    if (!fn) throw new Error("This puzzle isn't in the browser yet.");
    ctx.stage.innerHTML = `<div class="bgq">${B.spinner()}</div>`;
    try { await fn(ctx); } catch (e) { if (ctx.alive()) failed(ctx, e); }
  };
})();
