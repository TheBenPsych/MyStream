/* Glowfin web: the games a whole room plays with one remote, or one mouse (the same as the app's ui/games/oneremote).
   One more roll, Don't wake the bear, Back to the TV and Ten days on the island. The words and stories are in
   web/one-remote.json, the same file the app carries. */
"use strict";
(() => {
  const css = `
  .or{position:relative;width:100%;min-height:100%;align-self:stretch;display:flex;flex-direction:column;gap:14px;box-sizing:border-box;padding:14px clamp(14px,4vw,40px) 18px;isolation:isolate;text-align:left}
  .or-top{display:flex;justify-content:space-between;align-items:center;gap:16px;min-height:44px}.or-top>div:first-child{min-width:0}
  .or-top b{font-size:20px;font-weight:600;display:block}.or-top small{font-size:14px;opacity:.8}
  .or-gap{flex:1}
  .or-pick{display:flex;gap:14px}.or-pick button{flex:1;min-height:60px;padding:10px 16px;border:0;border-radius:14px;background:#1f2430;color:#fff;font:inherit;font-size:20px;font-weight:600;line-height:1.2;cursor:pointer}
  html:not(.touch) .or-pick button:hover,.or-pick button:focus-visible{background:#fff;color:#000;outline:0}
  html.touch .or-pick button:active{background:#fff;color:#000}
  .or-all{display:flex;flex-wrap:wrap;gap:10px 22px}.or-all>div{display:flex;align-items:center;gap:8px;font-size:14px;color:var(--ink2);min-width:0}
  .or-all .on b{color:var(--ink);font-weight:700}.or-all b{font-weight:400;display:block;max-width:120px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
  .or-big{font-size:clamp(28px,4.4vw,44px);font-weight:600;line-height:1.15}.or-mid{font-size:20px;line-height:1.35}
  .or-roll{display:flex;align-items:center;gap:clamp(20px,5vw,48px);flex-wrap:wrap}.or-dice{display:flex;gap:16px}.or-dice svg{width:clamp(104px,16vw,150px);height:auto;display:block}
  .or-turn{font-size:clamp(64px,10vw,100px);font-weight:600;line-height:1.05}
  .or-bear{background:url(web/img/games/art_cave.webp) center/cover}
  .or-bear:before{content:"";position:absolute;inset:0;z-index:-1;background:linear-gradient(90deg,rgba(6,9,22,.8),transparent 46%),linear-gradient(rgba(6,9,22,.6),transparent 30%)}
  .or-bear .mid{position:relative;flex:1;min-height:230px}.or-bear .say{position:absolute;left:0;top:0;width:min(270px,100%);z-index:1}
  .or-bear .mid>img{position:absolute;bottom:0;left:50%;height:min(100%,310px);transform:translateX(-50%);transform-origin:50% 100%}
  .or-bear .mid>img.up{animation:orUp .5s cubic-bezier(.3,1.8,.5,1) both}@keyframes orUp{from{transform:translateX(-50%) scale(.7)}to{transform:translateX(-50%) scale(1.08)}}
  .or-bear .or-all{position:absolute;left:0;bottom:8px;width:250px}
  .or-jars{display:grid;grid-template-columns:repeat(8,minmax(0,100px));justify-content:center;gap:8px;min-height:96px;align-items:center}
  .or-jars [data-j]{aspect-ratio:1;border:3px solid transparent;border-radius:16px;background:none;padding:8px;cursor:pointer;min-width:0}.or-jars [data-j] img{width:100%;height:100%;object-fit:contain;display:block;transition:transform .15s}
  html:not(.touch) .or-jars [data-j]:hover:not(:disabled),.or-jars [data-j]:focus-visible,.or-jars [data-j].on{border-color:#fff;outline:0}.or-jars .on img{transform:scale(1.12)}.or-jars [data-j]:disabled img{visibility:hidden}.or-jars [data-j].on:disabled img{visibility:visible}
  .or-word{font-size:clamp(44px,9vw,88px);font-weight:600;line-height:1.08;overflow-wrap:anywhere}.or-soft{color:var(--ink2);font-size:clamp(20px,2.6vw,26px);line-height:1.3}
  .or-clock{font-size:44px;font-weight:600;line-height:1}.or-clock.hurry{color:#ffb454}
  .or-words{display:flex;flex-wrap:wrap;gap:8px 28px;font-size:26px;font-weight:600}.or-words s{opacity:.5}
  .or-isle{padding-top:0}.or-pic{position:relative;margin:0 calc(-1*clamp(14px,4vw,40px));height:clamp(190px,44vh,420px);background-position:50% 74%;background-size:cover;flex:none}
  .or-pic .or-top{padding:14px clamp(14px,4vw,40px) 30px;background:linear-gradient(rgba(0,0,0,.7),transparent)}
  .or-pic.end{height:clamp(150px,32vh,300px)}
  .or-bars{display:grid;grid-template-columns:repeat(4,1fr);gap:clamp(12px,2vw,24px);font-size:14px}.or-bars i{display:block;height:9px;border-radius:9px;background:#262c38;margin-top:6px;overflow:hidden}.or-bars i i{margin:0;width:var(--v);background:var(--c);transition:width .5s}.or-bars em{font-style:normal;color:var(--ink2)}.or-bars em.up{color:#5eead4}
  .or-fame{display:grid;grid-template-columns:1fr 1fr;gap:4px 20px;font-size:15px;color:var(--ink2)}
  @media (orientation:portrait){.or-pick:not(.row){flex-direction:column;gap:10px}.or-jars{grid-template-columns:repeat(4,minmax(0,90px))}.or-top b{font-size:17px}.or-top .tn-badge{flex:none;font-size:17px}.or-bear .or-all,.or-bear .say{position:static;width:auto;margin-bottom:10px}.or-bear .mid{display:flex;flex-direction:column}.or-bear .or-all{order:-1}.or-bear .mid>img{height:min(62%,300px)}.or-fame{grid-template-columns:1fr}}
  `;
  let styled = false;
  const style = () => { if (styled) return; styled = true; const s = document.createElement("style"); s.textContent = css; document.head.appendChild(s); };
  const any = (list) => list[Math.floor(Math.random() * list.length)];

  // ======================================================= rules (the app's OneRemoteRules.kt)

  /** Add up two dice for as long as you dare. A one wipes out the turn. */
  class Roll {
    constructor(players) { this.players = players; this.goal = players > 4 ? 50 : 100; this.totals = new Array(players).fill(0); this.at = 0; this.dice = [6, 5]; this.turn = 0; this.lost = null; this.winner = null; }
    roll() {
      if (this.lost !== null || this.winner !== null) return;
      this.dice = [0, 0].map(() => 1 + Math.floor(Math.random() * 6));
      if (this.dice.includes(1)) { this.lost = this.turn; this.turn = 0; } else this.turn += this.dice[0] + this.dice[1];
    }
    keep() { if (!this.turn || this.lost !== null || this.winner !== null) return; this.totals[this.at] += this.turn; this.turn = 0; if (this.totals[this.at] >= this.goal) this.winner = this.at; else this.at = B.turns.next(this.at, this.players); }
    next() { if (this.lost === null) return; this.lost = null; this.at = B.turns.next(this.at, this.players); }
  }

  /** One jar in the row wakes the bear, and nobody knows which. The last player left wins. */
  const JARS = 8;
  class Bear {
    constructor(players) { this.players = players; const each = players <= 3 ? 3 : players <= 5 ? 2 : 1; this.lives = new Array(players).fill(each); this.at = 0; this.fresh(); }
    fresh() { this.awake = false; this.taken = new Set(); this.trap = Math.floor(Math.random() * JARS); }
    get winner() { const l = this.lives.map((x, i) => (x > 0 ? i : -1)).filter((i) => i >= 0); return l.length === 1 ? l[0] : null; }
    get following() { return B.turns.next(this.at, this.players, (i) => this.lives[i] === 0); }
    pick(jar) {
      if (this.awake || this.winner !== null || this.taken.has(jar)) return false;
      if (jar === this.trap) { this.awake = true; this.lives[this.at]--; } else { this.taken.add(jar); this.at = this.following; }
      return true;
    }
    sleep() { if (!this.awake || this.winner !== null) return; this.at = this.following; this.fresh(); }
  }

  /** Everybody but the guesser sees the word and describes it, for a minute */
  const SECONDS = 60;
  class Back {
    constructor(players, word) { this.players = players; this.nextWord = word; this.rounds = players <= 3 ? 2 : 1; this.scores = new Array(players).fill(0); this.step = "ready"; this.at = 0; this.round = 1; this.left = SECONDS; this.seen = []; }
    get right() { return this.seen.filter((x) => x[1]).length; }
    get last() { return this.round === this.rounds && this.at === this.players - 1; }
    start() { this.seen = []; this.left = SECONDS; this.word = this.nextWord(); this.step = "play"; }
    answer(got) { if (this.step !== "play") return; this.seen.push([this.word.w, got]); this.word = this.nextWord(); }
    tick() { if (this.step !== "play") return; if (--this.left <= 0) { this.scores[this.at] += this.right; this.step = "done"; } }
    next() { if (this.step !== "done") return; if (this.last) { this.step = "over"; return; } if (this.at === this.players - 1) this.round++; this.at = B.turns.next(this.at, this.players); this.step = "ready"; }
  }

  /** One team. Every day somebody else decides for everyone. */
  const DAYS = 10, BARS = ["Food", "Water", "Boat", "Spirits"], NIGHT = [6, 6, 0, 3];
  const FAME = ["kept everybody fed", "always found something to drink", "built most of the boat", "kept everybody smiling"];
  class Island {
    constructor(story, names, seen) { this.story = story; this.names = names; this.seen = seen; this.bars = [60, 60, 0, 60]; this.day = 1; this.at = 0; this.end = null; this.used = new Set(); this.flags = new Set(); this.did = names.map(() => [0, 0, 0, 0]); this.wake(); }
    wake() {
      const can = this.story.events.filter((e) => !this.used.has(e) && (!e.needs || this.flags.has(e.needs)));
      const next = can.filter((e) => e.needs), fresh = can.filter((e) => !this.seen.has(e.t));
      this.event = any(next.length && Math.random() < 0.5 ? next : fresh.length ? fresh : can);
      this.used.add(this.event); this.seen.add(this.event.t);
      if (this.seen.size >= this.story.events.length - DAYS) this.seen.clear();
      this.pal = any(this.names.filter((_, i) => i !== this.at)) || this.story.solo; this.outcome = null;
    }
    choose(i) {
      if (this.outcome || this.end) return;
      const o = this.outcome = any(this.event.c[i].o);
      if (o.flag) this.flags.add(o.flag);
      o.e.forEach((by, k) => { this.bars[k] = Math.min(100, Math.max(0, this.bars[k] + by)); this.did[this.at][k] += by; });
    }
    next() {
      if (!this.outcome || this.end) return;
      if (this.bars[2] >= 100) { this.end = "boat"; return; }
      NIGHT.forEach((by, k) => { this.bars[k] = Math.max(0, this.bars[k] - by); });
      this.end = !this.bars[0] ? "food" : !this.bars[1] ? "water" : !this.bars[3] ? "spirits" : this.day === DAYS ? "rescue" : null;
      if (this.end) return;
      this.day++; this.at = B.turns.next(this.at, this.names.length); this.wake();
    }
    say(t) { return t.replaceAll("{who}", this.names[this.at]).replaceAll("{pal}", this.pal); }
    remembered() { return this.names.map((n, i) => { const m = this.did[i], best = m.indexOf(Math.max(...m)); return `${n} ${m[best] <= 0 ? "caused most of the trouble" : FAME[best]}.`; }); }
  }

  // ======================================================= words

  let words = null, deck = [];
  const storiesSeen = new Set();
  const nextWord = () => {
    if (!deck.length) { deck = words.words.slice(); for (let i = deck.length - 1; i > 0; i--) { const j = Math.floor(Math.random() * (i + 1)); [deck[i], deck[j]] = [deck[j], deck[i]]; } }
    return deck.pop();
  };
  const load = async () => { if (!words) words = await fetch("web/one-remote.json").then((r) => { if (!r.ok) throw new Error("The words didn't load."); return r.json(); }); };

  // ======================================================= screens

  const PIPS = [[[0, 0]], [[-1, -1], [1, 1]], [[-1, -1], [0, 0], [1, 1]], [[-1, -1], [1, -1], [-1, 1], [1, 1]], [[-1, -1], [1, -1], [0, 0], [-1, 1], [1, 1]], [[-1, -1], [1, -1], [-1, 0], [1, 0], [-1, 1], [1, 1]]];
  const die = (n, paper, ink) => `<svg viewBox="0 0 100 100" role="img" aria-label="${n}"><rect width="100" height="100" rx="20" fill="${paper}"/>${PIPS[n - 1].map(([x, y]) => `<circle cx="${50 + x * 27}" cy="${50 + y * 27}" r="9.2" fill="${ink}"/>`).join("")}</svg>`;
  const top = (title, note, p, seat) => `<div class="or-top"><div><b>${esc(title)}</b><small>${esc(note)}</small></div>${p ? B.turns.badge(p, seat) : ""}</div>`;
  const all = (names, at, line, out) => `<div class="or-all">${names.map((p, i) => `<div class="${i === at ? "on" : ""}">${B.turns.face(p, i, 36, out && out(i))}<span><b>${esc(p.name)}</b>${esc(line(i))}</span></div>`).join("")}</div>`;
  const picks = (labels, row) => `<div class="or-pick${row ? " row" : ""}">${labels.map((l, i) => `<button data-p="${i}">${esc(l)}</button>`).join("")}</div>`;
  const lives = (n) => (n === 0 ? "Out" : n === 1 ? "1 life" : `${n} lives`);
  const SAFE = ["Safe! The bear rolls over.", "Safe! The bear mumbles about fish.", "Safe! One ear moved. Just one.", "Safe! The bear is smiling in its sleep.", "Safe! It scratched its nose and kept on snoring.", "Safe! It said a name. It was yours.", "Safe! Nobody breathe."];

  const play = async (ctx) => {
    style();
    const g = ctx.game, stage = ctx.stage;
    const token = {};
    stage.tbToken = token;
    const alive = () => ctx.alive() && stage.isConnected && stage.tbToken === token;
    const later = (fn, ms) => setTimeout(() => { if (alive()) fn(); }, ms);
    let open = null; // the menu or the end card over the game
    const overlay = (title, lines, buttons, stay) => {
      const box = document.createElement("div");
      box.className = "bg-over";
      box.innerHTML = `<div class="bg-card"><h2>${esc(title)}</h2>${lines.map((l) => `<p>${esc(l)}</p>`).join("")}<div class="acts">${buttons.map((b, i) => `<button class="btn${i === 0 ? " white" : ""}" data-i="${i}">${esc(b[0])}</button>`).join("")}</div></div>`;
      stage.appendChild(box);
      const close = () => { box.remove(); open = null; focus(); };
      open = { close: stay ? () => {} : close };
      box.querySelectorAll("button").forEach((b) => { b.onclick = () => { close(); buttons[+b.dataset.i][1](); }; });
      setTimeout(() => { const b = box.querySelector("button"); if (b) b.focus(); }, 50);
    };
    // What a game wants in its menu instead of "New game". An empty list: nothing has begun, so Back leaves.
    let own = null;
    const menu = () => { if (open) return; if (own && !own.length) { ctx.quit(); return; } overlay(g.title, [], [["Keep playing", () => {}], ...(own || [["New game", ctx.again]]), ["Leave", ctx.quit]]); };
    const theEnd = (title, lines, ways) => overlay(title, lines, [...(ways || [["Play again", ctx.again]]), ["Leave", ctx.quit]], true);
    const onKey = (e) => {
      if (!alive()) { document.removeEventListener("keydown", onKey, true); return; }
      let used = true;
      if (e.key === "Escape") { if (open) open.close(); else if (started) menu(); else used = false; } else if (started && /^Arrow/.test(e.key)) {
        const box = open ? stage.querySelector(".bg-over") : stage, list = [...box.querySelectorAll("button:not(:disabled)")];
        const by = e.key === "ArrowLeft" || e.key === "ArrowUp" ? -1 : 1, at = list.indexOf(document.activeElement);
        const to = list[at < 0 ? 0 : Math.min(list.length - 1, Math.max(0, at + by))]; if (to) to.focus();
      } else used = false;
      if (used) { e.preventDefault(); e.stopPropagation(); }
    };
    let started = false;
    document.addEventListener("keydown", onKey, true);
    if (B.onLeave) B.onLeave(() => document.removeEventListener("keydown", onKey, true));
    const focus = () => { const b = stage.querySelector(".or-pick button,.or-jars button:not(:disabled),.tn-card .btn"); if (b && !open) b.focus(); };
    // What just happened sits where the last button was: a second press must not skip it
    let since = 0, moment = "";
    const at = (now) => { if (now !== moment) { moment = now; since = Date.now(); } };
    const settled = (ms) => Date.now() - since > (ms || 800);
    const show = (html, onPick, wait) => {
      stage.innerHTML = html;
      stage.querySelectorAll("[data-p]").forEach((b) => { b.onclick = () => { if (!open && settled(wait)) onPick(+b.dataset.p); }; });
      ctx.setMenu(menu);
      focus();
    };

    const roll = (names) => {
      const game = new Roll(names.length);
      let tumbling = false;
      const draw = (faces) => {
        const p = names[game.at], lost = faces ? null : game.lost, dice = faces || game.dice;
        at(`${game.at} ${lost} ${game.winner}`);
        show(`<div class="or">${top(g.title, `First to ${game.goal} points wins`, p, game.at)}<div class="or-gap"></div><div class="or-roll"><div class="or-dice">${dice.map((d) => (lost === null ? die(d, "#f3f5f9", "#0b0d12") : d === 1 ? die(d, "#ff5a4d", "#fff") : die(d, "#2a303d", "#8d96a8"))).join("")}</div>
          <div>${lost === null ? `<div class="or-mid" style="color:var(--ink2)">This turn</div><div class="or-turn">${game.turn}</div>` : `<div class="or-big">Oh no!</div><div class="or-mid">${esc(p.name)} ${lost === 0 ? "rolled a one straight away." : `rolled a one and lost ${lost} points.`}</div>`}</div></div><div class="or-gap"></div>
          ${picks(lost !== null ? [`${names[(game.at + 1) % names.length].name} is next`] : game.turn ? ["Roll again", `Stop and keep ${game.turn}`] : ["Roll"])}${all(names, game.at, (i) => `${game.totals[i]} points`)}</div>`, (i) => {
          if (tumbling) return;
          if (game.lost !== null) { game.next(); return draw(); }
          if (i === 1) { game.keep(); return draw(); }
          tumbling = true;
          let n = 0;
          const step = () => { if (n++ < 5) { draw([0, 0].map(() => 1 + Math.floor(Math.random() * 6))); later(step, 75); } else { tumbling = false; game.roll(); draw(); } };
          step();
        });
        if (game.winner !== null && !open) theEnd(`${names[game.winner].name} wins!`, names.map((x, i) => [x.name, game.totals[i]]).sort((a, b) => b[1] - a[1]).map((x) => `${x[0]}: ${x[1]}`));
      };
      draw();
    };

    const bear = (names) => {
      const game = new Bear(names.length);
      let reaching = -1, said = "", cursor = 0;
      const draw = () => {
        const p = names[game.at], up = game.awake;
        at(`${up}`);
        const line = up ? (game.lives[game.at] ? `${p.name} has ${lives(game.lives[game.at])} left.` : `${p.name} is out.`) : reaching >= 0 ? "" : said;
        const list = all(names, game.at, (i) => lives(game.lives[i]), (i) => !game.lives[i]);
        show(`<div class="or or-bear">${top(g.title, "Last one in wins the honey", p, game.at)}<div class="mid"><div class="say"><div class="or-big">${up ? "It's awake!" : reaching >= 0 ? "Shhh…" : "Pick a jar"}</div><div class="or-mid">${esc(line)}</div></div><img class="${up ? "up" : ""}" src="web/img/games/art_bear_${up ? "awake" : "asleep"}.webp" alt="${up ? "The bear is awake" : "The bear is asleep"}">${list}</div>
          ${up && game.winner === null ? `<div class="or-jars" style="display:grid;grid-template-columns:minmax(0,560px)">${picks([`It fell asleep again. ${names[game.following].name} is next`])}</div>` : `<div class="or-jars">${Array.from({ length: JARS }, (_, j) => `<button data-j="${j}" class="${reaching === j ? "on" : ""}" aria-label="Jar ${j + 1}"${game.taken.has(j) || reaching >= 0 || up ? " disabled" : ""}${!game.taken.has(j) && up ? ' style="visibility:hidden"' : ""}><img src="web/img/games/art_jar.webp" alt=""${!game.taken.has(j) && reaching >= 0 ? ' style="visibility:visible"' : ""}></button>`).join("")}</div>`}</div>`, () => { game.sleep(); said = ""; cursor = 0; draw(); }, 1000);
        stage.querySelectorAll("[data-j]").forEach((b) => {
          b.onclick = () => {
            if (open || reaching >= 0 || game.awake) return;
            reaching = cursor = +b.dataset.j; draw();
            later(() => { const jar = reaching; reaching = -1; game.pick(jar); said = any(SAFE); draw(); }, 750);
          };
        });
        const free = [...stage.querySelectorAll("[data-j]:not(:disabled)")].sort((a, b) => Math.abs(+a.dataset.j - cursor) - Math.abs(+b.dataset.j - cursor))[0];
        if (free && !open) free.focus();
        if (game.winner !== null) later(() => theEnd(`${names[game.winner].name} wins the honey!`, [`${p.name} woke the bear last.`]), 1000);
      };
      draw();
    };

    const back = (names) => {
      const game = new Back(names.length, nextWord);
      const tick = () => { if (game.step !== "play") return; if (!open) { game.tick(); if (game.step === "play") { const c = stage.querySelector(".or-clock"); if (c) { c.textContent = game.left; c.classList.toggle("hurry", game.left <= 10); } } else draw(); } later(tick, 1000); };
      const draw = () => {
        const p = names[game.at];
        at(`${game.step} ${game.round} ${game.at}`);
        if (game.step === "ready") {
          B.turns.card(stage, p, game.at, { kicker: game.rounds > 1 ? `${g.title} · Round ${game.round} of ${game.rounds}` : g.title, line: `Turn your back to the screen, ${p.name}. Everybody else describes the words without saying them. You have a minute.`, button: "Start" }, () => { if (open || !settled()) return; game.start(); draw(); later(tick, 1000); });
          ctx.setMenu(menu);
        } else if (game.step === "play") {
          const w = game.word;
          show(`<div class="or"><div class="or-top"><div class="tn-badge">${B.turns.face(p, game.at, 40)}<span>${esc(p.name)} is guessing</span></div><div class="or-clock${game.left <= 10 ? " hurry" : ""}">${game.left}</div></div><div class="or-gap"></div><div class="or-soft">Get ${esc(p.name)} to say</div><div class="or-word">${esc(w.w)}</div><div class="or-soft">Don't say: ${esc(w.no.slice(0, 2).join(", "))} or ${esc(w.no[2])}</div><div class="or-gap"></div><div class="or-mid"><b>${game.right} right so far</b></div>${picks(["Got it", "Skip"], true)}</div>`, (i) => { game.answer(i === 0); draw(); }, 1);
        } else {
          show(`<div class="or"><div class="or-top"><div class="tn-badge" style="font-size:clamp(30px,5vw,46px)">${B.turns.face(p, game.at, 60)}<span>${esc(p.name)} got ${game.right}</span></div></div><div class="or-words">${game.seen.length ? game.seen.map(([w, ok]) => (ok ? `<span>${esc(w)}</span>` : `<s>${esc(w)}</s>`)).join("") : `<span class="or-soft">No words this time. It happens.</span>`}</div><div class="or-gap"></div>${all(names, game.at, (i) => `${game.scores[i]} words`)}${picks([game.last ? "See who won" : `${names[(game.at + 1) % names.length].name} is next`])}</div>`, () => {
            game.next();
            if (game.step !== "over") return draw();
            const best = Math.max(...game.scores), win = names.filter((_, i) => game.scores[i] === best);
            theEnd(win.length > 1 ? "It's a tie!" : `${win[0].name} wins!`, names.map((x, i) => [x.name, game.scores[i]]).sort((a, b) => b[1] - a[1]).map((x) => `${x[0]}: ${x[1]} words`));
          }, 1200);
        }
      };
      draw();
    };

    const island = (names) => {
      const game = new Island(words.island, names.map((x) => x.name), storiesSeen);
      const colours = ["#ffb454", "#45cdee", "#5eead4", "#a78bfa"];
      const draw = () => {
        const o = game.outcome, end = game.end, night = o && end !== "boat";
        at(`${game.day} ${!o} ${end}`);
        const pic = `<div class="or-pic${end ? " end" : ""}" style="background-image:url(web/img/games/art_island_${night ? "night" : "day"}.webp)">${top(g.title, `Day ${game.day} of ${DAYS}`, end ? null : names[game.at], game.at)}</div>`;
        if (end) {
          const [first, last] = game.story.ends[end];
          return show(`<div class="or or-isle">${pic}<div class="or-big" style="font-size:26px">${esc(game.say(first))}</div><div class="or-mid">${esc(game.say(last))}</div><div class="or-fame">${game.remembered().map((l) => `<span>${esc(l)}</span>`).join("")}</div><div class="or-gap"></div>${picks(["Play again", "Leave"])}</div>`, (i) => (i ? ctx.quit : ctx.again)());
        }
        const go = game.bars[2] >= 100 ? "The boat is ready!" : game.day === DAYS ? "Wait for the morning" : "Go to sleep";
        show(`<div class="or or-isle">${pic}<div class="or-big" style="font-size:26px">${esc(game.say(o ? o.t : game.event.t))}</div><div class="or-gap"></div>${picks(o ? [go] : game.event.c.map((c) => game.say(c.b)))}<div class="or-bars">${BARS.map((n, k) => `<div>${n}${o && o.e[k] ? ` <em class="${o.e[k] > 0 ? "up" : ""}">${o.e[k] > 0 ? "▲" : "▼"}</em>` : ""}<i><i style="--v:${game.bars[k]}%;--c:${colours[k]}"></i></i></div>`).join("")}</div></div>`, (i) => { if (game.outcome) game.next(); else game.choose(i); draw(); });
      };
      draw();
    };

    // The elevator has a file of its own
    const ride = () => B.ride.play({ ctx, stage, title: g.title, alive, busy: () => !!open, menu, setOwn: (list) => { own = list; }, theEnd });

    if (g.game === "GOING_DOWN") { started = true; ride(); return; }
    await load();
    if (!alive()) return;
    B.turns.who(stage, { title: g.title, least: g.game === "ISLAND" ? 1 : 2, most: 8, leave: ctx.quit }, (names) => { started = true; ({ ONE_MORE_ROLL: roll, BEAR: bear, BACK_TO_TV: back, ISLAND: island })[g.game](names); });
  };

  B.oneRemote = { games: ["ONE_MORE_ROLL", "BEAR", "BACK_TO_TV", "ISLAND", "GOING_DOWN"], play, rules: { Roll, Bear, Back, Island } };
})();
