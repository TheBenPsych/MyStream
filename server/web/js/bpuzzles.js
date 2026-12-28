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
  const { at, words, page, lives: livesHtml, yours, ribbon, win } = B.glook;
  const message = (ctx, title, text, again) => {
    ctx.stage.innerHTML = `<div class="bg-msg"><h2>${esc(title)}</h2><p class="dim">${esc(text)}</p>${again ? `<button class="btn white" id="bgRetry">Try again</button> ` : ""}<button class="btn${again ? "" : " white"}" id="bgBack">Back</button></div>`;
    if (again) $("#bgRetry").onclick = again;
    $("#bgBack").onclick = ctx.quit;
  };
  const notEnough = (ctx, text) => message(ctx, "Not enough to play yet", text);
  const failed = (ctx, e) => { console.warn(e); message(ctx, "Couldn't load from Tower", "Try again in a moment.", ctx.again); };
  /** The top of a page: how far it is in the middle, and end (points, seconds or lives) on the right */
  const head = (note, end) => `<div class="pz-head">${words(note || "", 15, "dim one")}<div class="end">${end || ""}</div></div>`;
  const points = (n) => `${n.toLocaleString()} points`;
  const rightNote = (n) => `${n} right`;
  /** Points a run earned, for the end screen's "Your run" posters */
  const runPick = (t, badge) => ({ t, badge });
  const poster = (t, cls) => `<div class="pz-p ${cls || ""}">${t.poster ? `<img src="${t.poster}" alt="${esc(t.name)}">` : `<b>${esc(t.name)}</b>`}</div>`;
  /** Choice buttons; number keys pick them too */
  const choice = (label, i, number) => `<button class="gl-b bg-choice" data-i="${i}">${number ? `<span class="n">${i + 1}</span>` : ""}<span>${esc(label)}</span></button>`;
  const choices = (q, names, onPick) => {
    $$(".bg-choice[data-i]", q).forEach((b) => { b.onclick = () => onPick(names[+b.dataset.i], b); });
    const first = $(".bg-choice", q); if (first) setTimeout(() => first.focus({ preventScroll: true }), 30);
  };
  /** Once an answer is in: the right one turns white, the others step back */
  const reveal = (q, isRight, mine) => $$(".bg-choice[data-i]", q).forEach((b) => { b.disabled = true; b.classList.add(isRight(+b.dataset.i) ? "right" : "back"); if (b === mine && !isRight(+b.dataset.i)) b.classList.add("mine"); });

  // Who plays, whose turn it is and how everyone does (the app's PuzzleTable). One person alone is a table for one.
  const MOST = 8;
  const livesFor = (n) => (n <= 1 ? 3 : 2);
  const guessRounds = (n) => (n <= 1 ? 10 : Math.max(2, Math.ceil(10 / n)) * n);
  const table = (players, withLives) => {
    const t = { players, at: 0, scores: players.map(() => 0), rows: players.map(() => 0), lives: withLives ? players.map(() => livesFor(players.length)) : null, alone: players.length <= 1 };
    t.player = () => players[t.at];
    t.score = () => t.scores[t.at];
    t.left = () => t.lives[t.at];
    t.done = () => Math.floor(t.scores.reduce((a, b) => a + b, 0) / players.length);
    t.over = () => !!t.lives && t.lives.every((l) => l <= 0);
    t.right = (n) => { t.scores[t.at] += n == null ? 1 : n; t.rows[t.at]++; };
    t.wrong = () => { t.rows[t.at] = 0; if (t.lives) t.lives[t.at]--; };
    t.next = () => { t.at = B.turns.next(t.at, players.length, (i) => !!t.lives && t.lives[i] <= 0); };
    t.who = (note) => yours(t.player(), t.at, note);
    return t;
  };
  /** "Who's playing?" and then the game: play(players, change) */
  const ask = (ctx, play) => {
    const change = () => { ctx.stage.innerHTML = ""; B.turns.who(ctx.stage, { title: ctx.game.title, least: 1, most: MOST, leave: ctx.quit }, (players) => { keyFn = true; play(players, change); }); };
    change();
  };
  /** How a game with more people ends. more = [words, go] for a button of the game's own */
  const winners = (ctx, t, note, again, change, more) => win(ctx.stage, ctx.game.title, t.players.map((p, i) => ({ p, seat: i, score: t.scores[i], note: note(t.scores[i]) })), [["bgAgain", "Play again", again], ...(more ? [["bgOther", more[0], more[1]]] : []), ["bgPlayers", "Change players", change]]);

  let keyFn = null;
  document.addEventListener("keydown", (e) => {
    if (!keyFn || !/^#\/playb\//.test(location.hash)) return;
    if (/^[1-9]$/.test(e.key)) { const b = $$(".glk .bg-choice")[+e.key - 1]; if (b && !b.disabled) { e.preventDefault(); b.click(); } }
    else if (/^Arrow/.test(e.key)) {
      const list = $$(".glk .bg-choice:not([disabled]), .glk .bg-slot:not([disabled]), .glk.end .gl-b");
      const i = list.indexOf(document.activeElement);
      if (i < 0) { if (list[0]) { e.preventDefault(); list[0].focus(); } return; }
      const n = list[i + (/Left|Up/.test(e.key) ? -1 : 1)]; if (n) { e.preventDefault(); n.focus(); }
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

  // The easier rules (the same as the app's PuzzleRules.kt): the first ones far apart then closer,
  // and a third right answer in a row (and every one after) counts double
  const easing = (start, end, done) => start - Math.trunc((start - end) * Math.min(done, 10) / 10);
  const pickFar = (deck, want, gap) => {
    const gaps = deck.slice(0, 40).map(gap), far = gaps.findIndex((g) => g >= want);
    return deck.splice(far >= 0 ? far : Math.max(0, gaps.indexOf(Math.max(...gaps))), 1)[0];
  };

  // The logo's five lines run together at the moment you are at, which moves to the left
  const timeLine = (share) => { const x = 864 * share; return LINES.map((c, i) => { const y = 12 + (i - 2) * 4.6; return `<path d="M0 ${y}C${(x * 0.55).toFixed(1)} ${y} ${(x * 0.8).toFixed(1)} 12 ${x.toFixed(1)} 12" fill="none" stroke="${c}" stroke-width="2" vector-effect="non-scaling-stroke"/>`; }).join("") + `<path d="M${x.toFixed(1)} 12H864" stroke="#2b2e3b" stroke-width="2" vector-effect="non-scaling-stroke"/>`; };

  const PUZ = {};

  // Scene by scene: 400 / 300 / 200 / 100 points for each scene shown; out of scenes ends the run
  // Scenes are real frames Tower takes from the movie file itself (benflix_scenes.py), spread across the movie,
  // so every scene is different. Without them (older Tower) it falls back to chapter and background pictures.
  const frames = (t) => shuffle([0, 1, 2, 3, 4, 5]).slice(0, 4).map((n) => `api/scenes/${t.id.replace(/-/g, "")}/${n}.jpg?api_key=${encodeURIComponent(B.me.token)}`);
  // Timeline: slot each poster into a growing line of years; a miss shows where it goes and costs a life (score = placed
  // right). More people build one line together, a poster each in turn.
  const LINES = ["#5EEAD4", "#4DAAF9", "#6B8CFF", "#A56BF5", "#E077D8"];
  const lightLines = `<svg class="pz-lines" viewBox="0 0 960 30" preserveAspectRatio="none" aria-hidden="true">${LINES.map((c, i) => { const a = 13 + i, b = 15 + (i - 2) * 4.6; return `<path d="M0 ${a}C192 ${a} 499 ${b} 960 ${b}" fill="none" stroke="${c}" stroke-width="2" vector-effect="non-scaling-stroke"/>`; }).join("")}</svg>`;
  PUZ.TIMELINE = async (ctx) => {
    // Names with a year in them ("Halloween 2018") would give the answer away
    const pool = (await titles()).filter((t) => t.year && t.poster && !YEAR_IN_NAME.test(t.name));
    if (pool.length < 8) return notEnough(ctx, "Timeline needs at least 8 titles with a year on Tower." + tip());
    const play = (players, change) => {
      const deck = fresh("TIMELINE", pool), line = [deck.shift()], tb = table(players, true), again = () => play(players, change);
      let busy = false;
      const deal = () => { const t = pickFar(deck, easing(10, 1, tb.done()), (x) => Math.min(...line.map((l) => Math.abs(l.year - x.year)))); saw("TIMELINE", t.id); return t; };
      const end = (title, body, answer) => {
        if (tb.alone) B.bgOver(ctx, title, body, tb.score(), { run: line.map((t) => runPick(t, String(t.year))), answer, again, players: change });
        else winners(ctx, tb, (n) => `${n} placed right`, again, change);
      };
      // here = where the card just went, once it is on the line
      const draw = (cur, here, missed) => {
        const done = here != null, note = `${tb.score()} right${tb.alone && ctx.best() ? `, your best is ${ctx.best()}` : ""}`;
        const big = missed ? "Just missed! It goes right here" : done ? `Right! It came out in ${cur.year}` : cur.name;
        const small = missed ? (tb.left() <= 0 ? `${label(cur)} stays on the line. You are out of lives.` : `${cur.name} came out in ${cur.year}. It stays on your line, and you keep going.`) : done ? cur.name : "Where does it go? Older is on the left, newer is on the right.";
        const x = done ? 48 : 188;
        const placed = (t, i) => `<div class="pz-tl${i === here ? " here" : ""}"><span>${t.year}</span><em></em>${poster(t)}</div>`;
        const slot = (i) => `<button class="bg-slot" data-s="${i}" aria-label="Here"${done ? " disabled" : ""}>+</button>`;
        const q = page(ctx.stage, head(tb.alone ? note : "", livesHtml(tb.left(), livesFor(players.length)))
          + `<div class="pz-top">${done ? "" : at(48, 66, 118, 0, poster(cur), "pz-new")}${at(x, 76, 912 - x, 0, words(big, big.length > 40 ? 24 : 32, "b two", 22) + words(small, 18, "soft", 16) + (tb.alone ? "" : tb.who(note)), "pz-say")}</div>`
          + `<div class="pz-year">${lightLines}<div class="bg-line" id="bgLn">${line.map((t, i) => slot(i) + placed(t, i)).join("")}${slot(line.length)}</div></div>`, "timeline");
        setTimeout(() => { const el = done ? $(".pz-tl.here", q) : $$(".bg-slot", q)[Math.floor((line.length + 1) / 2)]; if (!el) return; if (!done) el.focus({ preventScroll: true }); el.scrollIntoView({ inline: "center", block: "nearest" }); }, 30);
        if (done) return;
        $("#bgLn", q).onclick = (e) => {
          const b = e.target.closest(".bg-slot"); if (!b || busy) return;
          busy = true;
          const s = +b.dataset.s;
          const before = s > 0 ? line[s - 1].year : -1e9, after = s < line.length ? line[s].year : 1e9;
          const ok = cur.year >= before && cur.year <= after;
          const later = line.findIndex((t) => t.year > cur.year), to = ok ? s : later < 0 ? line.length : later;
          const A = line[to - 1], Bt = line[to];
          const where = !A ? `before ${label(Bt)}` : !Bt ? `after ${label(A)}` : `between ${label(A)} and ${label(Bt)}`;
          line.splice(to, 0, cur);
          if (ok) { tb.right(); B.bgSound("point"); } else { tb.wrong(); B.bgSound("miss"); }
          // A missed one goes on the line where it belongs, and stays there
          draw(cur, to, !ok);
          setTimeout(() => {
            busy = false;
            if (!ctx.alive()) return;
            if (!deck.length) end("You placed every title!", `Your line has ${line.length} titles.`);
            else if (tb.over()) end("Good game!", `${label(cur)} goes ${where}.\nYou placed ${tb.score()} right.`, cur);
            else { tb.next(); draw(deal()); }
          }, ok ? 1100 : 2800);
        };
      };
      draw(deal());
    };
    ask(ctx, play);
  };

  // Guess the movie (Ben 2026-12-07: Guess the movie, Movie riddle, Poster puzzle and Scene by scene folded into
  // one): 10 rounds, each a different kind in turn: a blurry picture that sharpens, clues that get easier, a poster
  // under tiles that flip away, and a real scene from the movie. Up to 1,000 points for speed.
  // More people take turns, a movie each, and everyone gets the same number.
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
  const KIND_SAY = { pic: "The picture gets sharper as you wait.", clues: "Another clue comes as you wait.", poster: "More of the poster opens as you wait.", scene: "This is a scene from the movie." };
  PUZ.GUESS = async (ctx) => {
    const [all, real] = await Promise.all([titles(), B.call("GET", "api/scenes/ok").then((r) => !!(r && r.ok)).catch(() => false)]);
    const pool = all.filter((t) => !t.series && t.backdrop);
    if (pool.length < 4) return notEnough(ctx, "Guess the movie needs at least 4 movies with pictures on Tower." + tip());
    const every = timers(ctx);
    const BLUR = [60, 35, 20, 10, 4, 0];
    const play = (players, change) => {
      const tb = table(players, false), dealt = fresh("GUESS", pool).slice(0, guessRounds(players.length));
      // Everyone gets the same number of movies
      const rounds = dealt.slice(0, dealt.length - (dealt.length % players.length));
      if (rounds.length < 4) return notEnough(ctx, `You need at least ${Math.max(4, players.length)} movies with pictures to play.` + tip());
      rounds.forEach((t) => saw("GUESS", t.id));
      let i = 0, correct = 0;
      const next = () => {
        if (i >= rounds.length) {
          const again = () => play(players, change);
          if (tb.alone) B.bgOver(ctx, "All done!", `You got ${correct} of ${rounds.length} right for ${points(tb.score())}.`, tb.score(), { again, players: change });
          else winners(ctx, tb, points, again, change);
          return;
        }
        if (i > 0) tb.next();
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
        const clue =
          kind === "pic" ? `<div class="pz-pic"><img id="bgPic" src="${base}&blur=${BLUR[0]}" alt=""></div>`
          : kind === "scene" ? `<div class="pz-pic"><img id="bgPic" src="${sceneUrl}" alt=""></div>`
          : kind === "poster" ? `<div class="pz-p"><img src="${m.poster}" alt=""><div class="bg-tiles">${"<i></i>".repeat(16)}</div></div>`
          : `<div class="pz-clue" id="bgClues"></div>`;
        // A poster is narrow; a scene and the clues need more room
        const wide = kind === "poster" ? 264 : 440, x = 88 + wide, room = 912 - x;
        const row = tb.rows[tb.at], best = ctx.best();
        const q = page(ctx.stage, head(`Movie ${i} of ${rounds.length}`, tb.alone ? words(tb.score().toLocaleString(), 28, "b", 24) : "")
          + at(48, kind === "poster" ? 96 : 162, wide, 0, clue, `pz-see k-${kind}`)
          + at(x, 92, room, 0, tb.alone ? words("Which movie is this?", 18, "b one") + words(best ? `Your best is ${points(best)}` : "Faster answers get more points", 15, "dim one") : tb.who(points(tb.score())), "pz-who")
          + at(x, 162, room, 0, names.map((n, k) => choice(n, k, true)).join(""), "pz-list")
          + at(x, 446, 180, 46, `<button class="gl-b bg-choice" id="bgTwo">Take two away</button>`, "pz-two")
          + at(x + 196, 440, room - 196, 58, `<div class="gl-w dim" style="--f:16" id="bgSay">${row >= 2 ? `${row} in a row! This one counts double.` : KIND_SAY[kind]}</div>`, "pz-hint"), "guess");
        if (kind === "pic") BLUR.slice(1).forEach((b) => { const im = new Image(); im.src = `${base}&blur=${b}`; });
        // Tower couldn't take a frame from this one: show one of its own pictures instead
        if (kind === "scene") $("#bgPic", q).onerror = (e) => { if (m.stills[0] && !e.target.src.endsWith(m.stills[0])) e.target.src = m.stills[0]; else if (!e.target.src.startsWith(base)) e.target.src = base; };
        const tiles = kind === "poster" ? $$(".bg-tiles i", q) : [];
        const order = shuffle(tiles.map((_, k) => k));
        const started = Date.now();
        let step = 0, done = false, two = false;
        const say = (text) => { const s = $("#bgSay", q); s.textContent = text; s.classList.remove("dim"); s.classList.add("b"); };
        const clueHtml = (n) => cl.slice(0, n).map((c) => `<p>${esc(c).replace(/\n/g, "<br>")}</p>`).join("");
        const paintClues = () => { $("#bgClues", q).innerHTML = clueHtml(Math.min(cl.length, 1 + Math.floor((Date.now() - started) / 5000))); };
        if (kind === "clues") paintClues();
        const t = every(() => {
          if (done) return;
          if (kind === "pic" && step < BLUR.length - 1) { step++; $("#bgPic", q).src = `${base}${BLUR[step] ? `&blur=${BLUR[step]}` : ""}`; }
          if (kind === "clues") paintClues();
          // At most 10 of the 16 tiles flip: the whole poster never shows
          if (kind === "poster" && step < 10) { tiles[order[step++]].classList.add("off"); B.bgSound("flip"); }
        }, kind === "poster" ? 900 : kind === "clues" ? 500 : 2000);
        choices(q, names, (n, b) => {
          if (done) return;
          done = true; clearInterval(t);
          reveal(q, (k) => names[k] === m.name, b);
          $("#bgTwo", q).disabled = true;
          if (kind === "pic") $("#bgPic", q).src = base;
          if (kind === "poster") tiles.forEach((c) => c.classList.add("off"));
          if (kind === "clues") $("#bgClues", q).innerHTML = clueHtml(cl.length);
          if (n === m.name) {
            let pts = Math.max(300, Math.round(1000 - (Date.now() - started) / 25));
            if (two) pts = Math.floor(pts / 2);
            if (row >= 2) pts *= 2;
            tb.right(pts); correct++; B.bgSound("point"); say(`Right! +${points(pts)}`);
          } else { tb.wrong(); B.bgSound("miss"); say(`It was ${label(m)}`); }
          setTimeout(() => ctx.alive() && next(), 1800);
        });
        $("#bgTwo", q).onclick = () => {
          if (done || two) return;
          two = true;
          const wrong = pickN(names.filter((n) => n !== m.name), 2);
          $$(".bg-choice[data-i]", q).forEach((c) => { if (wrong.includes(names[+c.dataset.i])) { c.disabled = true; c.classList.add("gone"); } });
          $("#bgTwo", q).disabled = true; $("#bgTwo", q).textContent = "Two are gone"; $("#bgSay", q).textContent = "This one is worth half the points now.";
          const left = $(".bg-choice[data-i]:not([disabled])", q); if (left) left.focus({ preventScroll: true });
        };
      };
      next();
    };
    ask(ctx, play);
  };

  // Higher or Lower: is the next one's number higher or lower? The first pairs are far apart, then they get
  // closer; three lives (score = right answers). More people take turns, a pair each, with their own lives.
  // Modes (Ben's pick): IMDb rating, release year, running time, Rotten Tomatoes, or a mix. Each keeps its own
  // best; IMDb keeps the old best and is the one on the "Highest scores" board.
  const HL = {
    IMDB: { title: "IMDb rating", q: "Is the second one rated higher or lower on IMDb?", ask: (n) => `Is ${n} rated higher or lower on IMDb?`, v: (t) => t.rating || null, show: (t) => (t.rating / 10).toFixed(1), unit: " on IMDb", up: "Higher", down: "Lower", far: 15, close: 2 },
    YEAR: { title: "Release year", q: "Did the second one come out later or earlier?", ask: (n) => `Did ${n} come out later or earlier?`, v: (t) => t.year || null, show: (t) => String(t.year), unit: "", up: "Later", down: "Earlier", far: 15, close: 2 },
    LENGTH: { title: "Running time", q: "Is the second one longer or shorter?", ask: (n) => `Is ${n} longer or shorter?`, v: (t) => (!t.series && t.runtime >= 20 ? t.runtime : null), show: (t) => (t.runtime >= 60 ? `${Math.floor(t.runtime / 60)}h ${t.runtime % 60}m` : `${t.runtime}m`), unit: "", up: "Longer", down: "Shorter", far: 40, close: 5 },
    CRITICS: { title: "Rotten Tomatoes", q: "Did critics score the second one higher or lower?", ask: (n) => `Did critics score ${n} higher or lower?`, v: (t) => (t.critics > 0 ? t.critics : null), show: (t) => `${t.critics}%`, unit: " from critics", up: "Higher", down: "Lower", far: 35, close: 5 },
    MIX: { title: "Mix", q: "A different question every round." },
  };
  const MIXED = ["IMDB", "YEAR", "LENGTH", "CRITICS"];
  const hlBestKey = (m) => `benflix.hl.${B.me.id}.${m}`;
  const hlBest = (m, ctx) => { if (m === "IMDB") return ctx.best(); try { return +localStorage.getItem(hlBestKey(m)) || 0; } catch (e) { return 0; } };
  PUZ.HIGHER_LOWER = async (ctx) => {
    const all = (await titles()).filter((t) => t.poster);
    const playable = (m) => (m === "MIX" ? all.filter((t) => MIXED.filter((k) => HL[k].v(t) != null).length >= 2) : all.filter((t) => HL[m].v(t) != null));
    if (Object.keys(HL).every((m) => playable(m).length < 6)) return notEnough(ctx, "Higher or Lower needs at least 6 titles with an IMDb rating on Tower." + tip());
    // Two lines of light from the number you know, one to each answer; the one you are on is lit
    const way = (up, on) => ribbon([308, 272], [400, 272], [420, up ? 176 : 368], [476, up ? 151 : 393], on ? 26 : 18);
    const ways = `<svg class="pz-ways" viewBox="0 0 960 540" aria-hidden="true"><defs>${[["pzOn", "#4fe3d3"], ["pzOff", "#9498a8"]].map(([id, c]) => `<linearGradient id="${id}" gradientUnits="userSpaceOnUse" x1="308" y1="0" x2="476" y2="0"><stop offset="0" stop-color="${c}" stop-opacity=".35"/><stop offset=".55" stop-color="${c}" stop-opacity=".8"/><stop offset="1" stop-color="${c}"/></linearGradient>`).join("")}</defs>${[true, false].map((hi) => `<g class="${hi ? "up" : "down"}"><path d="${way(!hi, false)}" fill="url(#pzOff)"/><path d="${way(hi, true)}" fill="url(#pzOn)"/></g>`).join("")}</svg>`;
    const start = (players, change) => {
      const alone = players.length <= 1;
      // What to compare
      const pick = () => {
        const q = page(ctx.stage, head("") + at(48, 56, 864, 0, words("What do you want to compare?", 28, "b", 22))
          + at(48, 118, 864, 0, Object.keys(HL).map((m) => { const ok = playable(m).length >= 6, best = hlBest(m, ctx); return `<button class="gl-b bg-choice bg-mode" data-m="${m}"${ok ? "" : " disabled"}><span><b>${esc(HL[m].title)}</b><small>${esc(ok ? HL[m].q : "Not enough titles with this on Tower yet")}</small></span>${alone && best ? `<em>Best ${best}</em>` : ""}</button>`; }).join(""), "pz-modes"), "modes");
        const first = $(".bg-mode:not([disabled])", q); if (first) setTimeout(() => first.focus({ preventScroll: true }), 30);
        $$(".bg-mode", q).forEach((b) => { b.onclick = () => play(b.dataset.m); });
      };
      const play = (mode) => {
        const pool = playable(mode), dk = mode === "IMDB" ? "HIGHER_LOWER" : `HIGHER_LOWER_${mode}`, tb = table(players, true);
        let deck = fresh(dk, pool), a = deck.shift();
        const statFor = (x, y) => (mode !== "MIX" ? mode : pickN(MIXED.filter((k) => HL[k].v(x) != null && HL[k].v(y) != null), 1)[0] || "YEAR");
        const over = (b, stat) => {
          const again = () => play(mode), other = ["Change question", pick], score = tb.score();
          if (!alone) { winners(ctx, tb, rightNote, again, change, other); return; }
          const extra = { again, other, players: change, answer: b }, was = `${label(b)}: ${HL[stat].show(b)}${HL[stat].unit}.\nYou got ${score} right.`;
          if (mode === "IMDB") { B.bgOver(ctx, "Good game!", was, score, extra); return; }
          let best = hlBest(mode, ctx), newBest = false;
          if (score > best) { newBest = true; best = score; try { localStorage.setItem(hlBestKey(mode), String(score)); } catch (e) { /* private window */ } }
          B.bgOver(ctx, "Good game!", `${was} Your best in ${HL[mode].title}: ${best}.`, score, Object.assign({ local: { best, newBest } }, extra));
        };
        const next = () => {
          if (!deck.length) deck = fresh(dk, pool.filter((t) => t !== a));
          let stat = mode !== "MIX" ? mode : pickN(MIXED.filter((k) => HL[k].v(a) != null), 1)[0] || "YEAR";
          const b = pickFar(deck, easing(HL[stat].far, HL[stat].close, tb.done()), (t) => (HL[stat].v(t) == null ? -1 : Math.abs(HL[stat].v(t) - (HL[stat].v(a) || 0))));
          if (HL[stat].v(b) == null) stat = statFor(a, b);
          saw(dk, b.id);
          const s = HL[stat], best = hlBest(mode, ctx), size = (n) => (n.length > 4 ? 30 : 40);
          const line = tb.score() === 0 ? "Easy at first, then closer." : rightNote(tb.score()) + (best ? `, your best is ${best}` : "");
          const q = page(ctx.stage, ways + head("", livesHtml(tb.left(), livesFor(players.length)))
            + at(48, 88, 250, 0, poster(a), "pz-l") + at(662, 88, 250, 0, poster(b, "fadein"), "pz-r")
            + at(312, 92, 156, 0, words(a.name, 16, "soft two", 15), "pz-ln") + at(312, 148, 130, 0, words(s.show(a), size(s.show(a)), "b one", 28), "pz-lv")
            + `<div class="pz-rv">${words("?", 28, "b one")}${words(b.name, 15, "soft two")}</div>`
            + at(478, 192, 166, 160, `<div>${words(s.ask(b.name), b.name.length > 28 ? 16 : 18, "", 18)}</div>`, "pz-q")
            + at(478, 116, 166, 68, choice(s.up, 0), "pz-up") + at(478, 360, 166, 68, choice(s.down, 1), "pz-down")
            + at(48, 474, 864, 50, alone ? words(line, 18, "b", 16) : tb.who(rightNote(tb.score())), "pz-foot"), "higher");
          const light = (hi) => q.classList.toggle("low", !hi);
          let done = false;
          $$(".bg-choice", q).forEach((c) => { c.onfocus = c.onmouseenter = () => { if (!done) light(c.dataset.i === "0"); }; });
          choices(q, [true, false], (hi, btn) => {
            if (done) return;
            done = true;
            const diff = (s.v(b) || 0) - (s.v(a) || 0), up = diff === 0 ? hi : diff > 0, right = up === hi;
            reveal(q, (k) => (k === 0) === up, btn);
            light(up);
            if (right) tb.right(); else tb.wrong();
            B.bgSound(right ? "point" : "miss");
            $(".pz-q", q).innerHTML = `<div>${words(s.show(b), size(s.show(b)), "b one num", 28)}${words(right ? "Right!" : "Not this time", 18, "soft one")}</div>`;
            $(".pz-rv .gl-w", q).textContent = s.show(b);
            setTimeout(() => { if (!ctx.alive()) return; if (tb.over()) return over(b, stat); a = b; tb.next(); next(); }, 1600);
          });
        };
        next();
      };
      pick();
    };
    ask(ctx, start);
  };

  // 60-second blitz: true or false lines about what's on Tower; a wrong answer costs nothing (score = right answers).
  // More people get their own 60 seconds each, one after the other.
  PUZ.BLITZ = async (ctx) => {
    const pool = (await titles()).filter((t) => t.year);
    if (pool.length < 12) return notEnough(ctx, "60-second blitz needs at least 12 titles on Tower." + tip());
    const every = timers(ctx);
    const genres = [...new Set(pool.flatMap((t) => t.genres))];
    let deck = fresh("BLITZ", pool);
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
    const play = (players, change) => {
      const tb = table(players, false), again = () => play(players, change);
      const before = () => (tb.at > 0 ? `${players[tb.at - 1].name} got ${tb.scores[tb.at - 1]}` : "");
      const ready = () => B.turns.card(ctx.stage, tb.player(), tb.at, { kicker: before() || ctx.game.title, line: "You get 60 seconds of true or false. A wrong answer costs nothing.", button: "Start my 60 seconds" }, run);
      const run = () => {
        const endsAt = Date.now() + 60000, got = [], best = ctx.best();
        let f = fact(), right = 0, wrong = 0, busy = false, over = false, q = null;
        const tick = () => {
          const left = Math.max(0, endsAt - Date.now()), share = left / 60000;
          const n = $("#bgSec", q); if (n) n.textContent = Math.ceil(left / 1000);
          const c = $("#bgClk", q); if (c) { $("svg", c).innerHTML = timeLine(share); $("i", c).style.left = `${(share * 100).toFixed(2)}%`; }
          return left;
        };
        const draw = () => {
          q = page(ctx.stage, head(rightNote(right), `<div class="gl-w b" style="--f:28;--m:24" id="bgSec"></div>`)
            + at(48, 54, 864, 24, `<svg viewBox="0 0 864 24" preserveAspectRatio="none" aria-hidden="true"></svg><i></i>`, "pz-clock").replace("<div", '<div id="bgClk"')
            + at(48, 104, 226, 0, poster(f.t), "pz-l")
            + at(318, 100, 594, 0, tb.alone ? words(best ? `Your best is ${best}` : "True or false?", 18, "soft one", 16) : tb.who(before() || "You go first"), "pz-who")
            + at(318, 164, 594, 144, words(f.text, f.text.length > 62 ? 28 : 36, "b", 22), "pz-fact")
            + at(318, 322, 594, 84, choice("True", 0) + choice("False", 1), "pz-tf")
            + at(318, 424, 594, 0, `<div class="gl-w dim" style="--f:16" id="bgSay">A wrong answer costs nothing. Just keep going.</div>`, "pz-hint"), "blitz");
          tick();
          choices(q, [true, false], (yes, b) => {
            if (busy || over) return;
            busy = true;
            const ok = yes === f.truth, say = $("#bgSay", q);
            reveal(q, (k) => (k === 0) === f.truth, b);
            say.classList.remove("dim");
            if (ok) { right++; got.push(runPick(f.t, "✓")); B.bgSound("point"); say.textContent = "Right!"; } else { wrong++; B.bgSound("miss"); say.textContent = `It was ${f.truth ? "true" : "false"}. Keep going!`; }
            setTimeout(() => { busy = false; if (!over && ctx.alive()) { f = fact(); draw(); } }, ok ? 350 : 900);
          });
        };
        draw();
        const t = every(() => {
          if (over || tick() > 0) return;
          over = true; clearInterval(t);
          tb.right(right);
          if (tb.at < players.length - 1) { tb.next(); ready(); }
          else if (tb.alone) B.bgOver(ctx, "Time's up!", `${right} right and ${wrong} wrong in 60 seconds.`, right, { run: got, again, players: change });
          else winners(ctx, tb, rightNote, again, change);
        }, 200);
      };
      if (tb.alone) run(); else ready();
    };
    ask(ctx, play);
  };

  // What Quiz night, Closest wins and Name that intro use too (js/bquiz.js)
  B.puz = { PUZ, titles, tip, notEnough, failed, head, points, choice, choices, reveal, runPick, poster, table, ask, winners, guessRounds, timers, otherNames, fresh, saw, shuffle, pickN, timeLine, YEAR_IN_NAME };

  B.bgPuzzle = async (ctx) => {
    const fn = PUZ[ctx.game.key];
    if (!fn) throw new Error("This puzzle isn't in the browser yet.");
    keyFn = null;
    ctx.stage.innerHTML = `<div class="bg-msg">${B.spinner()}</div>`;
    try { await fn(ctx); } catch (e) { if (ctx.alive()) failed(ctx, e); }
  };
})();
