/* Glowfin web: Quiz night, Closest wins and Name that intro, with everyone on one screen (the same rules and look as the
   app's ui/games/quiz/*.kt). The titles, the turns and the end pages come from js/bpuzzles.js (B.puz). */
"use strict";
(() => {
  const { at, words, page, yours } = B.glook;
  const { PUZ, titles, tip, notEnough, failed, head, points, choice, choices, reveal, runPick, poster, table, ask, winners, guessRounds, timers, otherNames, fresh, saw, shuffle, pickN, timeLine, YEAR_IN_NAME } = B.puz;

  // ---------- the rules (the app's QuizRules.kt) ----------
  const QUESTION = 20000, GUESS = 40000, REVEAL = 2800, CLEAR_YEARS = 5;
  const speed = (left, of) => 100 + Math.floor(50 * Math.max(0, Math.min(of, left)) / of);
  const closestRounds = (n) => (n <= 4 ? 8 : n <= 6 ? 6 : 5);
  const closestPoints = (guesses, truth) => { const best = Math.min(...guesses.map((g) => Math.abs(g - truth))); return guesses.map((g) => (g === truth ? 150 : Math.abs(g - truth) === best ? 100 : 0)); };
  const stepFor = (held) => (held < 12 ? 1 : held < 36 ? 2 : 5);
  const story = (t) => t.overview.split(/(?<=[.!?])\s+/)[0].trim().replace(new RegExp(t.name.replace(/[.*+?^${}()|[\]\\]/g, "\\$&"), "ig"), "…");

  /** Four names to pick from, t and three like it */
  const four = (prompt, t, others, right) => { const names = shuffle(others.concat(right || t.name)); return { prompt, t, names, answer: names.indexOf(right || t.name) }; };
  const names = (prompt, t, all, keep) => { const o = otherNames(all, t, 3, keep); return o.length < 3 ? null : four(prompt, t, o); };
  const KINDS = {
    SCENE: (t, all) => { const still = pickN(t.stills, 1)[0], q = still && names("Which one is this scene from?", t, all); return q ? Object.assign(q, { image: still, wide: true }) : null; },
    ACTOR: (t, all) => {
      const a = t.actors[0]; if (!a) return null;
      const own = t.actors.map((x) => x.name), o = [...new Set(shuffle(all).map((x) => x.actors[0] && x.actors[0].name).filter((n) => n && !own.includes(n)))].slice(0, 3);
      return o.length < 3 ? null : Object.assign(four(`Who is in ${t.name}${t.year ? ` (${t.year})` : ""}?`, t, o, a.name), { image: t.poster });
    },
    FIRST: (t, all) => { const o = t.year ? pickN(all.filter((x) => x.name !== t.name && x.year >= t.year + CLEAR_YEARS), 3).map((x) => x.name) : []; return o.length < 3 ? null : four("Which of these came out first?", t, o); },
    STORY: (t, all) => { const plot = story(t), q = plot.length >= 40 && names("Which one is this?", t, all); return q ? Object.assign(q, { plot }) : null; },
  };

  // ---------- pieces ----------
  const secs = `<div class="gl-w b" style="--f:28;--m:24" id="bgSec"></div>`;
  const clock = at(48, 54, 864, 24, `<svg viewBox="0 0 864 24" preserveAspectRatio="none" aria-hidden="true"></svg><i></i>`, "pz-clock");
  /** Counts down on the page q and calls onEnd once. Returns { left, stop } */
  const countDown = (every, q, ms, onEnd) => {
    const endsAt = Date.now() + ms, c = $(".pz-clock", q), n = $("#bgSec", q);
    let over = false, t = 0;
    const left = () => Math.max(0, endsAt - Date.now());
    const tick = () => {
      if (over) return;
      const share = left() / ms;
      n.textContent = Math.ceil(left() / 1000);
      $("svg", c).innerHTML = timeLine(share); $("i", c).style.left = `${(share * 100).toFixed(2)}%`;
      if (left() <= 0) { over = true; clearInterval(t); onEnd(); }
    };
    tick(); t = every(tick, 100);
    return { left, stop: () => { over = true; clearInterval(t); n.style.visibility = c.style.visibility = "hidden"; } };
  };
  /** Everyone along the bottom of a wide page. note(seat, short) */
  const people = (players, lit, note) => {
    const each = Math.min(220, 864 / players.length), short = players.length > 5;
    return `<div class="qz-people${short ? " short" : ""}">${players.map((p, i) => at(48 + i * each, 440, each - 8, 0, `<div class="gl-who${lit(i) ? "" : " off"}">${B.turns.face(p, i, 46)}<div>${words(p.name, short ? 15 : 18, "b one", 16)}${words(note(i, short), short ? 14 : 15, "dim one", 15)}</div></div>`)).join("")}</div>`;
  };
  const who = (p, seat, text, note) => yours(p, seat, note).replace(esc(`${p.name}, it's your turn`), () => esc(text));

  // ---------- Quiz night and Name that intro: a question each in turn ----------
  /** deal(number) gives the next question or null; most = how many questions there can be */
  const quiz = (ctx, players, change, deal, rounds) => {
    const every = timers(ctx), tb = table(players, false), again = () => PUZ[ctx.game.key].play(players, change), run = [];
    const end = (asked) => {
      if (tb.alone) B.bgOver(ctx, points(tb.score()), `You got ${run.length} of ${asked} right.`, tb.score(), { run, again, players: change });
      else winners(ctx, tb, points, again, change);
    };
    const next = async (n) => {
      if (n > rounds) return end(rounds);
      const q = await deal(n);
      if (!ctx.alive()) return;
      if (!q) return end(n - 1);
      let picked = null, gained = 0, timer = null;
      const list = (x, y, w, h, one) => at(x, y, w, 0, q.names.map((name, k) => choice(name, k, true)).join(""), `pz-list qz-four${one ? " solo" : ""}`).replace("--x", `--c:${h};--x`);
      const turn = () => {
        const p = tb.player(), right = q.names[q.answer], best = ctx.best();
        const text = picked == null ? (tb.alone ? "Pick the right one" : `${p.name}, it's your turn`) : gained ? `Right! ${gained} points` : picked < 0 ? `Time's up. It was ${right}` : `It was ${right}`;
        return who(p, tb.at, text, points(tb.score()) + (picked != null ? " so far" : tb.alone && best ? `, your best is ${best.toLocaleString()}` : ""));
      };
      const line = (x, y, w, big) => at(x, y, w, 0, words(q.prompt, big !== false && q.prompt.length * 15 < w ? 28 : 20, "b two", 22), "qz-q");
      const parts = q.song ? line(48, 148, 864) + at(48, 192, 864, 82, `<svg viewBox="0 0 864 82" preserveAspectRatio="none" aria-hidden="true"></svg>`, "qz-song") + list(48, 284, 864, 62)
        : q.image && q.wide ? at(48, 164, 400, 225, `<div class="pz-pic"><img src="${q.image}" alt=""></div>`, "qz-see") + line(476, 160, 436, false) + list(476, 206, 436, 46, true)
        : q.image ? at(48, 160, 166, 249, poster(q.t).replace(/alt="[^"]*"/, 'alt=""'), "qz-see tall") + line(238, 164, 674) + list(238, 236, 674, 78)
        : q.plot ? line(48, 148, 864) + at(48, 194, 864, 0, words(q.plot, 18, "soft", 17), "qz-plot") + list(48, 284, 864, 62)
        : line(48, 164, 864) + list(48, 226, 864, 72);
      const note = (i, short) => (short ? String(tb.scores[i]) : i === tb.at && picked == null ? "Playing now" : i === (tb.at + 1) % players.length && n < rounds ? `Next, ${points(tb.scores[i])}` : points(tb.scores[i]));
      const row = () => (tb.alone ? "" : people(players, (i) => i === tb.at, note));
      const el = page(ctx.stage, head(`Question ${n} of ${rounds}`, secs) + clock + at(48, 92, 864, 0, turn(), "qz-turn") + parts + `<div class="qz-row">${row()}</div>`, `quiz${q.image ? (q.wide ? " scene" : " cast") : ""}`);
      const done = (i, b) => {
        if (picked != null || !ctx.alive()) return;
        picked = i;
        gained = i === q.answer ? speed(timer.left(), QUESTION) : 0;
        timer.stop(); if (q.song) q.song.stop();
        if (gained) { tb.right(gained); run.push(runPick(q.t, `+${gained}`)); } else tb.wrong();
        B.bgSound(gained ? "point" : "miss");
        reveal(el, (k) => k === q.answer, b);
        $(".qz-turn", el).innerHTML = turn(); $(".qz-row", el).innerHTML = row();
        setTimeout(() => { if (!ctx.alive()) return; tb.next(); next(n + 1); }, REVEAL);
      };
      timer = countDown(every, el, QUESTION, () => done(-1, null));
      choices(el, q.names.map((_, i) => i), done);
      if (q.song) q.song.play($(".qz-song svg", el), every);
    };
    next(1);
  };

  PUZ.QUIZ = async (ctx) => {
    const all = await titles(), kinds = Object.keys(KINDS);
    if (all.length < 12) return notEnough(ctx, "Quiz night needs at least 12 titles on Tower." + tip());
    PUZ.QUIZ.play = (players, change) => {
      const deck = fresh("QUIZ_NIGHT", all);
      // Each question is of another kind than the one before, as long as Tower knows enough
      const deal = (n) => {
        while (deck.length) {
          const t = deck.shift();
          for (let k = 0; k < kinds.length; k++) { const q = KINDS[kinds[(n - 1 + k) % kinds.length]](t, all); if (q) { saw("QUIZ_NIGHT", t.id); return q; } }
        }
        return null;
      };
      quiz(ctx, players, change, deal, guessRounds(players.length));
    };
    ask(ctx, PUZ.QUIZ.play);
  };

  // ---------- Name that intro ----------
  /** The logo's five lines, moving while the song plays (the app's SongLines) */
  const LIGHTS = ["#5EEAD4", "#4DAAF9", "#6B8CFF", "#A56BF5", "#E077D8"];
  const songLines = (t, much) => LIGHTS.map((c, i) => {
    const d = Array.from({ length: 73 }, (_, k) => { const p = k / 72, swell = Math.sin(Math.PI * p) * much * (1 - 0.06 * i), wave = 0.62 * Math.sin(p * 10.8 + i * 0.42 + t * 2.6) + 0.32 * Math.sin(p * 26.8 - i * 0.6 - t * 3.7); return `${(3 + p * 858).toFixed(1)} ${(41 + swell * wave * 38).toFixed(1)}`; }).join("L");
    return `<path d="M${d}" fill="none" stroke="${c}" stroke-width="5" stroke-linecap="round" stroke-linejoin="round" vector-effect="non-scaling-stroke"/>`;
  }).join("");
  const song = (url) => {
    const a = new Audio(url);
    return {
      stop: () => { a.pause(); },
      play: (svg, every) => {
        const began = Date.now();
        svg.innerHTML = songLines(0, 0.15);
        a.play().catch((e) => console.warn("The song didn't play", e));
        const t = every(() => { if (!svg.isConnected || a.ended || a.paused) { if (svg.isConnected && (a.ended || Date.now() - began > 3000)) { svg.innerHTML = songLines(0, 0.15); clearInterval(t); } return; } svg.innerHTML = songLines((Date.now() - began) / 1000, 1); }, 50);
        B.onLeave(() => a.pause());
      },
    };
  };
  PUZ.NAME_INTRO = async (ctx) => {
    const shows = (await titles()).filter((t) => t.series), none = "Tower doesn't have enough opening songs yet. They come from Skip intro's times, so try again later.";
    if (shows.length < 4) return notEnough(ctx, none);
    // Tower cuts each song the first time it is asked for, so they are fetched three at a time while people play
    let ready = [], tried = new Set(), busy = false, broken = null;
    const get = async (t) => {
      tried.add(t.id);
      try {
        // The sign-in goes in the header: Tower turns down an address with the sign-in in it here (only pictures may do that)
        const r = await fetch(`api/scenes/${t.id.replace(/-/g, "")}/intro.m4a`, { headers: { "X-Benflix-Token": B.me.token } });
        if (r.status === 404) return; // no opening song for this show
        if (!r.ok) throw new Error(`Tower answered ${r.status}`);
        const b = await r.blob(); if (b.size > 8000) ready.push({ t, url: URL.createObjectURL(b) });
      } catch (e) { broken = e; /* the next show */ }
    };
    const fill = async (want) => { const left = shuffle(shows.filter((t) => !tried.has(t.id))); while (left.length && ready.length < want && ctx.alive()) await Promise.all(left.splice(0, 3).map(get)); };
    const warm = (want) => { if (busy) return; busy = true; fill(want).finally(() => { busy = false; }); };
    const take = async (n) => {
      const until = Date.now() + 90000;
      warm(n * 2);
      while (ready.length < n && Date.now() < until && ctx.alive()) { if (!busy) { if (shows.every((t) => tried.has(t.id))) break; warm(n * 2); } await new Promise((r) => setTimeout(r, 200)); }
      return ready.length < n ? null : ready.splice(0, n);
    };
    PUZ.NAME_INTRO.play = async (players, change) => {
      if (!ready.length) tried = new Set();
      broken = null;
      let some = [];
      const deal = async (n) => {
        // A song for everyone at a time, so nobody gets fewer than the others
        if (!some.length) { if (n > 1) ctx.stage.innerHTML = `<div class="bg-msg">${B.spinner()}</div>`; some = (await take(players.length)) || []; }
        const s = some.shift(); if (!s) return null;
        const q = names("Which show's opening song is this?", s.t, shows);
        return q ? Object.assign(q, { song: song(s.url) }) : null;
      };
      ctx.stage.innerHTML = `<div class="bg-msg">${B.spinner()}<p class="dim">Finding opening songs…</p></div>`;
      const first = await take(players.length);
      if (!ctx.alive()) return;
      // Tower not answering is not the same as Tower having no songs
      if (!first) return broken ? failed(ctx, broken) : notEnough(ctx, none);
      some = first;
      quiz(ctx, players, change, deal, guessRounds(players.length));
    };
    ask(ctx, PUZ.NAME_INTRO.play);
  };

  // ---------- Closest wins: everyone sets a number in turn ----------
  const numbers = (t) => {
    const now = new Date().getFullYear(), out = [];
    if (t.year >= 1900 && t.year <= now && !YEAR_IN_NAME.test(t.name)) out.push({ prompt: `What year did ${t.name} come out?`, value: t.year, shown: String(t.year), said: `${t.name} came out in ${t.year}`, start: 2000, from: 1900, to: now, off: [2, 14] });
    if (!t.series && t.runtime >= 40 && t.runtime <= 300) out.push({ prompt: `How many minutes long is ${t.name}?`, value: t.runtime, shown: `${t.runtime} minutes`, said: `${t.name} is ${t.runtime} minutes long`, start: 100, from: 1, to: 400, off: [4, 35] });
    if (t.rating >= 1 && t.rating <= 100) { const s = (t.rating / 10).toFixed(1); out.push({ prompt: `What score does ${t.name} have on IMDb?`, value: t.rating, tenths: true, shown: s, said: `${t.name} has ${s} on IMDb`, start: 50, from: 10, to: 100, off: [3, 20] }); }
    return out;
  };
  const glowfinGuess = (q) => { const off = q.off[0] + Math.floor(Math.random() * (q.off[1] - q.off[0] + 1)), g = q.value + (Math.random() < 0.5 ? off : -off); return g >= q.from && g <= q.to ? g : 2 * q.value - g; };
  const say = (q, g) => (q.tenths ? (g / 10).toFixed(1) : String(g));
  /** Where the numbers go on the line (the app's NumberLine) */
  const numberLine = (guesses, truth) => {
    const off = guesses.map((g) => Math.abs(g - truth)).sort((a, b) => a - b), near = off[Math.floor((off.length - 1) / 2)] || 0, far = off[off.length - 1] || 0, least = truth < 10 ? 1 : 5;
    const reach = Math.max(least, Math.min(far, Math.max(near * 4, least * 3))) * 1.15, lo = Math.min(...guesses), hi = Math.max(...guesses);
    const from = Math.max(0, lo < truth ? Math.max(truth - reach, lo - reach * 0.1) : truth - reach * 0.25), to = hi > truth ? Math.min(truth + reach, hi + reach * 0.1) : truth + reach * 0.25;
    const rough = (to - from) / 4, ten = Math.pow(10, Math.floor(Math.log10(rough))), step = [1, 2, 5, 10].find((x) => x * ten >= rough * 0.999) * ten, marks = [];
    for (let m = Math.ceil(from / step) * step; m <= to + step / 1000; m += step) marks.push(m);
    return { marks, place: (v) => Math.max(0, Math.min(1, (v - from) / (to - from))) };
  };
  const spread = (wanted, gap, wide) => {
    const order = wanted.map((_, i) => i).sort((a, b) => wanted[a] - wanted[b]), out = [];
    let last = -gap; order.forEach((i) => { last = Math.max(wanted[i], last + gap); out[i] = last; });
    let next = wide + gap; order.reverse().forEach((i) => { next = Math.min(out[i], next - gap); out[i] = next; });
    return out;
  };

  PUZ.CLOSEST = async (ctx) => {
    const all = await titles(), every = timers(ctx);
    const play = (people1, change) => {
      const alone = people1.length === 1, players = alone ? people1.concat({ key: "glowfin:0", name: "Glowfin", pic: "robot" }) : people1;
      const rounds = closestRounds(people1.length), scores = players.map(() => 0), asks = [];
      for (const t of fresh("CLOSEST", all)) { const q = pickN(numbers(t), 1)[0]; if (q) asks.push(Object.assign(q, { t })); if (asks.length >= rounds) break; }
      if (asks.length < rounds) return notEnough(ctx, `Closest wins needs at least ${rounds} titles.` + tip());
      const end = () => winners(ctx, { players, scores }, points, () => play(people1, change), change);
      const round = (r) => {
        if (r >= rounds) return end();
        const q = asks[r], guesses = [], done = new Set(), order = people1.map((_, i) => (i + r) % people1.length);
        saw("CLOSEST", q.t.id);
        if (alone) { guesses[1] = glowfinGuess(q); done.add(1); }
        const top = head(`Question ${r + 1} of ${rounds}`, secs), pic = at(48, 152, 166, 0, poster(q.t), "qz-see tall");
        const turn = (i) => {
          if (i >= order.length) return answer();
          const seat = order[i], after = order[i + 1];
          let guess = q.start, sent = false;
          const note = after != null ? "The next player won't see your guess" : alone ? "Glowfin has a guess in already" : "Everyone else has a guess in";
          const el = page(ctx.stage, top + clock + at(48, 92, 864, 0, words(q.prompt, q.prompt.length * 15 < 864 ? 28 : 20, "b two", 22), "qz-q") + pic
            + at(250, 154, 660, 0, yours(players[seat], seat, note), "qz-turn")
            + at(250, 226, 76, 84, `<button class="gl-b" tabindex="-1" data-way="-1" aria-label="Less">−</button>`, "qz-less") + at(344, 226, 200, 84, `<div class="gl-w b" style="--f:64;--m:56" id="bgNum"></div>`, "qz-num") + at(562, 226, 76, 84, `<button class="gl-b" tabindex="-1" data-way="1" aria-label="More">+</button>`, "qz-more")
            + at(656, 226, 186, 84, `<button class="gl-b" id="qzDone">That's my guess</button>`, "qz-done")
            + at(250, 336, 660, 0, words(B.touchScreen() ? "Hold a button to go faster." : "Left and right change the number. Hold to go faster.", 16, "dim", 15), "qz-hint")
            + `<div class="qz-row">${people(players, (k) => k === seat || done.has(k), (k, short) => (k === seat ? (short ? "Now" : "Guessing now") : done.has(k) ? (short ? "In" : "Guess is in") : k === after ? "Next" : short ? "" : "Waiting"))}</div>`, "quiz closest");
          const show = () => { $("#bgNum", el).textContent = say(q, guess); };
          const nudge = (way, held) => { if (sent) return; guess = Math.max(q.from, Math.min(q.to, guess + way * stepFor(held))); show(); };
          const send = () => { if (sent || !ctx.alive()) return; sent = true; timer.stop(); guesses[seat] = guess; done.add(seat); B.bgSound("flip"); turn(i + 1); };
          show();
          const timer = countDown(every, el, GUESS, send), ok = $("#qzDone", el), began = Date.now();
          // A second press by accident must not send in the next person's number
          ok.onclick = () => { if (Date.now() - began > 500) send(); };
          let held = 0;
          el.onkeydown = (e) => { const way = { ArrowLeft: -1, ArrowDown: -1, ArrowRight: 1, ArrowUp: 1 }[e.key]; if (!way) return; e.preventDefault(); e.stopPropagation(); held = e.repeat ? held + 1 : 0; nudge(way, held); };
          $$("[data-way]", el).forEach((b) => {
            let t = 0, wait = 0;
            const stop = () => { clearTimeout(wait); clearInterval(t); };
            b.onpointerdown = (e) => { e.preventDefault(); stop(); let k = 0; nudge(+b.dataset.way, 0); wait = setTimeout(() => { t = every(() => { if (!b.isConnected) return stop(); nudge(+b.dataset.way, ++k); }, 60); }, 380); };
            b.onpointerup = b.onpointerleave = b.onpointercancel = stop;
            b.oncontextmenu = (e) => e.preventDefault();
          });
          setTimeout(() => ok.focus({ preventScroll: true }), 30);
        };
        const answer = () => {
          const got = closestPoints(guesses, q.value);
          got.forEach((g, i) => { scores[i] += g; });
          const real = (v) => (q.tenths ? v / 10 : v), nl = numberLine(guesses.map(real), real(q.value)), wide = 610, x0 = 276, y = 290;
          const own = guesses.map((g) => nl.place(real(g)) * wide), faces = spread(own, 50, wide), tx = nl.place(real(q.value)) * wide;
          const L = (x1, y1, x2, y2, c, w) => `<line x1="${x1.toFixed(1)}" y1="${y1}" x2="${x2.toFixed(1)}" y2="${y2}" stroke="${c}" stroke-width="${w}"/>`;
          const svg = `<svg class="qz-line" viewBox="0 0 960 540" aria-hidden="true">${L(x0 - 18, y, x0 + wide + 18, y, "#2b2e3b", 3)}${nl.marks.map((m) => L(x0 + nl.place(m) * wide, y - 5, x0 + nl.place(m) * wide, y + 5, "#2b2e3b", 2)).join("")}${guesses.map((g, i) => (got[i] ? L(x0 + own[i], y, x0 + tx, y, B.turns.colour(i), 6) : "") + L(x0 + faces[i], y - 60, x0 + own[i], y, B.turns.colour(i), 3)).join("")}${L(x0 + tx, y - 8, x0 + tx, y + 32, "#f4f5f9", 4)}</svg>`;
          const marks = nl.marks.filter((m) => Math.abs(nl.place(m) * wide - tx) > 56).map((m) => at(x0 + nl.place(m) * wide - 35, y + 12, 70, 0, words(q.tenths || m % 1 ? String(+m.toFixed(1)) : String(m), 14, "dim one"))).join("");
          const heads = players.map((p, i) => at(x0 + faces[i] - 24, y - 124, 48, 0, words(say(q, guesses[i]), 15, got[i] ? "b" : "dim") + B.turns.face(p, i, 42))).join("");
          const half = q.shown.length * 8.2, mid = Math.max(226 + half, Math.min(930 - half, x0 + tx));
          const list = players.map((_, i) => i).sort((a, b) => Math.abs(guesses[a] - q.value) - Math.abs(guesses[b] - q.value))
            .map((i) => `<div class="gl-who${got[i] ? "" : " off"}">${B.turns.face(players[i], i, 46)}<div>${words(players[i].name, 18, "b one")}${words(got[i] ? `+${got[i]}, now ${scores[i]}` : points(scores[i]), 15, "dim one")}</div>${words(say(q, guesses[i]), 24, got[i] ? "b" : "b dim")}</div>`).join("");
          const el = page(ctx.stage, head(`Question ${r + 1} of ${rounds}`, "") + at(48, 92, 864, 0, words(q.said, q.said.length * 15 < 864 ? 28 : 20, "b two", 24), "qz-q") + pic
            + `<div class="qz-wide">${svg}${marks}${heads}${at(mid - 120, y + 36, 240, 0, words(q.shown, 28, "b one"))}</div><div class="qz-list">${list}</div>`
            + at(722, 378, 190, 48, `<button class="gl-b" id="qzNext">${r + 1 < rounds ? "Next question" : "See who won"}</button>`, "qz-next")
            + `<div class="qz-row">${people(players, (i) => got[i] > 0, (i, short) => (got[i] ? (short ? `+${got[i]}` : `+${got[i]}, now ${scores[i]}`) : short ? String(scores[i]) : points(scores[i])))}</div>`, "quiz closest told");
          B.bgSound(people1.some((_, i) => got[i]) ? "point" : "miss");
          const b = $("#qzNext", el), began = Date.now();
          b.onclick = () => { if (Date.now() - began > 500) round(r + 1); };
          setTimeout(() => b.focus({ preventScroll: true }), 30);
        };
        turn(0);
      };
      round(0);
    };
    ask(ctx, play);
  };
})();
