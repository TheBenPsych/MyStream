/* Glowfin web: Going down, the elevator game (the same as the app's ui/games/oneremote/RideRules.kt and GoingDown.kt).
   People and monsters come down the hallway, and one button shuts the doors. Every person can always be saved. */
"use strict";
(() => {
  // ======================================================= rules (the app's RideRules.kt: change both)
  const TOP = 50, LIGHTS = ["amber", "red", "green", "blue"], DOOR = 1.74, SHUT = 0.45, PEOPLE = 15, STOPS = 15;
  const PACE = { super: 1, nurse: 0.85, hood: 0.7, old: 1.3, welder: 1.1, singer: 0.95 }, TENANTS = Object.keys(PACE); // how long the hallway takes them
  const between = (a, b) => a + Math.random() * (b - a), dice = (n) => Math.floor(Math.random() * n);
  const shuffled = (list) => { const l = list.slice(); for (let i = l.length - 1; i > 0; i--) { const j = dice(i + 1); [l[i], l[j]] = [l[j], l[i]]; } return l; };
  const HUMAN = [[0, "human"]];

  /** path: [seconds, how far away (4 = the far end, 1 = the doors), how far off the middle]; looks: [from when, what] */
  class Walker {
    constructor(who, path, looks, side) { this.who = who; this.path = path; this.looks = looks || HUMAN; this.side = side || 0; this.monster = this.looks.some((l) => l[1] !== "human"); }
    get appears() { return this.path[0][0]; }
    get arrives() { return this.path[this.path.length - 1][0]; }
    get shows() { return Math.max(this.appears, this.looks.find((l) => l[1] !== "human")[0]); }
    look(t) { let now = this.looks[0][1]; for (const l of this.looks) if (l[0] <= t) now = l[1]; return now; }
    spot(t) {
      if (t <= this.appears) return this.path[0].slice(1);
      const n = this.path.findIndex((p) => p[0] > t);
      if (n < 0) return this.path[this.path.length - 1].slice(1);
      const a = this.path[n - 1], b = this.path[n], k = (t - a[0]) / (b[0] - a[0]);
      return [a[1] + (b[1] - a[1]) * k, a[2] + (b[2] - a[2]) * k];
    }
  }
  const hallway = (who, start, at, looks) => {
    const from = between(-0.6, 0.6), to = between(-0.4, 0.4), drift = dice(3) === 0 ? -from : (from + to) / 2;
    return new Walker(who, [[start, 4, from], [start + (at - start) * between(0.35, 0.65), 2.5, drift], [at, 1, to]], looks);
  };
  const sideDoor = (who, at, takes, looks) => {
    const side = dice(2) ? 1 : -1;
    return new Walker(who, [[at - takes, DOOR, side * 0.92], [at - takes * 0.55, DOOR - 0.12, side * 0.5], [at, 1, side * between(0, 0.3)]], looks, side);
  };
  const shadow = (who, lead, at) => {
    const beside = dice(2) ? 0.16 : -0.16, path = lead.path.map((p) => [p[0] + 0.12, Math.min(4, p[1] + 0.3), p[2] * (p[1] + 0.3) / p[1] + beside]), lane = path[path.length - 1][2];
    return new Walker(who, [...path, [at - SHUT - 0.1, 1.22, lane], [at, 1, lane * 0.6]], [[0, "face"], [lead.arrives, "full"]]);
  };
  const turning = (from, into) => (into === "full" ? [[0, "human"], [from, "face"], [from + 0.4, "full"]] : [[0, "human"], [from, into]]);

  /** Everybody human gets in before anything else does, and a monster shows itself in time to shut the doors */
  const walkers = (people, hard, first) => {
    const cast = shuffled(TENANTS), walk = 4.6 - 1.4 * hard, think = 1.25 - 0.4 * hard, pace = (who) => walk * PACE[who] * between(0.85, 1.15), out = [];
    let last = 0, chased = false;
    for (let i = 0; i < people; i++) {
      const start = i === 0 ? between(0.2, 0.9) : between(0.1, 0.6), how = first ? 0 : dice(10), next = last + between(0.55, 1.1), who = cast.shift();
      chased = false;
      if (how === 9 || (how === 8 && i > 0)) out.push(sideDoor(who, Math.max(next, between(1.4, 2.4) + 2), between(1.6, 2.3)));
      else if (how >= 6) { out.push(hallway(who, start, Math.max(next, start + walk * between(0.45, 0.6)))); chased = true; } else out.push(hallway(who, start, Math.max(next, start + pace(who))));
      last = out[out.length - 1].arrives;
    }
    if (first || (people > 0 && dice(100) >= 68)) return out;
    const who = cast.shift(), lead = out[out.length - 1], turned = dice(2) ? "full" : dice(2) ? "face" : "part", space = SHUT + think + between(0, 0.3), how = dice(10);
    if (lead && !lead.side && how < 6) {
      const at = lead.arrives + space, from = lead.path[0];
      out.push(chased ? new Walker(who, [[from[0] + 0.45, 4, from[2]], [at, 1, lead.path[lead.path.length - 1][2]]], [[0, "full"]]) : shadow(who, lead, at));
    } else if (how < 3) {
      const start = between(0.4, 1.2), at = Math.max(last + space + between(0.1, 0.9), start + pace(who));
      out.push(hallway(who, start, at, turning(at - space, turned)));
    } else if (how < 6) {
      const at = Math.max(last + space, 0.5 + space + between(0.6, 1.8)), run = Math.max(SHUT + 0.65, 1.5 - 0.4 * hard), lane = between(-0.5, 0.5);
      out.push(new Walker(who, [[0.1, 4, lane], [at - run, 3.7, lane], [at, 1, between(-0.3, 0.3)]], [[0, "full"]]));
    } else if (how < 8) out.push(sideDoor(who, Math.max(last, 0.8) + space + between(0, 0.8), space, [[0, turned]]));
    else out.push(hallway(who, 0.1, Math.max(last + space, pace(who)), [[0, turned]]));
    return out;
  };
  const plan = (count) => {
    const busy = Math.min(13, count - 3), people = new Array(count).fill(0), order = shuffled([...Array(count - 1)].map((_, i) => i + 1)).slice(0, busy - 1);
    people[0] = 1; order.forEach((i) => { people[i] = 1; });
    shuffled(order).slice(0, PEOPLE - busy).forEach((i) => { people[i]++; });
    const floors = shuffled([...Array(TOP - 2)].map((_, i) => i + 2)).slice(0, count - 1).sort((a, b) => b - a);
    return people.map((n, i) => ({ floor: i ? floors[i - 1] : TOP, light: LIGHTS[dice(4)], people: n, walkers: walkers(n, i / (count - 1), i === 0) }));
  };

  /** One player rides from floor 50 to the lobby. One monster inside ends it. */
  class Ride {
    constructor() { this.stops = plan(STOPS); this.number = 0; this.step = "riding"; this.time = 0; this.shutAt = null; this.saved = 0; this.aboard = 0; this.left = 0; this.monster = null; }
    get stop() { return this.stops[this.number]; }
    get last() { return this.number === this.stops.length - 1; }
    get doors() { return this.shutAt === null ? 0 : Math.min(1, Math.max(0, 1 - (this.shutAt - this.time) / SHUT)); }
    open() { if (this.step !== "riding") return; Object.assign(this, { time: 0, shutAt: null, aboard: 0, left: 0, step: "hall" }); }
    press() { if (this.step === "hall" && this.shutAt === null) this.shutAt = this.time + SHUT; }
    tick(seconds) {
      if (this.step !== "hall") return false;
      const before = this.time;
      this.time += seconds;
      const open = this.shutAt === null ? this.time : Math.min(this.time, this.shutAt), inside = this.stop.walkers.filter((w) => w.arrives > before && w.arrives <= open), people = inside.filter((w) => !w.monster).length;
      this.aboard += people; this.saved += people;
      this.monster = inside.find((w) => w.monster) || null;
      const done = !!this.monster || (this.shutAt !== null && this.time >= this.shutAt);
      if (done) { this.left = this.stop.people - this.aboard; this.step = "shut"; }
      return done || people > 0;
    }
    next() { if (this.step !== "shut") return; if (this.monster || this.last) this.step = "over"; else { this.number++; this.step = "riding"; } }
  }

  // ======================================================= pictures

  const src = (n) => `web/img/games/art_lift_${n}.webp`, kept = {};
  const picture = (n) => { if (!kept[n]) { const i = kept[n] = new Image(); i.src = src(n); } return kept[n]; };
  const ready = (names) => Promise.all(names.map((n) => { const i = picture(n); return i.decode ? i.decode().catch(() => {}) : null; }));
  /** Every picture is a strip of frames: standing, one foot up, the other foot up, and then the turning. Around the
      feet each frame goes from left, top, this wide and this high; then how many frames show the turning. */
  const BOX = { human: [-110, -505, 220, 525, 0], face: [-110, -505, 220, 525, 2], part: [-185, -600, 340, 625, 2], full: [-230, -610, 460, 665, 4] };
  const STEPS = [1, 0, 2, 0], TURN = 0.1; // the walk, and seconds for each frame of the turning
  /** Which frame of the strip shows after so many seconds of walking, and since it began to look like this */
  const frameAt = (look, walked, turned, fast) => (turned !== null && turned < BOX[look][4] * TURN ? 3 + Math.floor(turned / TURN) : STEPS[Math.floor(walked * (fast ? 9 : 6)) % 4]);
  const CALLED = { super: "the super", nurse: "the night nurse", hood: "the kid in 4B", old: "Mrs. Petrak", welder: "the welder", singer: "the singer" };

  /** From one floor to the next on the picture: the hallway, and what is between two floors */
  const SLAB = 100, STOREY = 540 + SLAB;
  /** Milliseconds for a ride past so many floors. A long way down goes faster. */
  const rideTime = (floors) => Math.min(3400, 1100 + 330 * floors);
  /** How much of the way is done: it starts slowly, picks up speed and slows down again */
  const eased = (k) => k * k * (3 - 2 * k);

  /** Draws the elevator on a 960 by 540 picture. show: {doors 0..1, floor, shake, lunge 0..1, after: seconds since the
      doors shut, ride: {from: the stop above, its time and shutAt, floors, gone: how many floors are behind us}} */
  const paint = (c, game, show) => {
    const put = (n, x, y, w, h) => { const i = picture(n); if (i.complete && i.naturalWidth) c.drawImage(i, x, y, w, h); };
    const strip = (n, look, frame) => { const i = picture(n), b = BOX[look], all = 3 + b[4]; if (i.complete && i.naturalWidth) { const w = i.naturalWidth / all; c.drawImage(i, w * frame, 0, w, i.naturalHeight, b[0], b[1], b[2], b[3]); } };
    const D = Math.max(0, Math.min(1, show.doors));
    /** One floor: the hallway and whoever is in it. Whoever came too late stands at the doors and looks in. */
    const storey = (stop, time, shutAt, hall) => {
      put(`hall_${stop.light}`, 214, 0, 532, 540);
      if (!hall) return;
      stop.walkers.forEach((w) => {
        if (!w.side || time < w.appears - 0.15) return;
        const X = (k) => (w.side < 0 ? 214 + 200 * k : 746 - 200 * k), Y = (k, f) => 540 - 240 * k + (412 * k - 540) * f;
        c.fillStyle = "#050505"; c.beginPath(); c.moveTo(X(0.5), Y(0.5, 0)); c.lineTo(X(0.5), Y(0.5, 0.74)); c.lineTo(X(0.63), Y(0.63, 0.74)); c.lineTo(X(0.63), Y(0.63, 0)); c.fill();
      });
      const late = stop.walkers.filter((w) => shutAt !== null && w.arrives > shutAt);
      stop.walkers.map((w) => [w, w.spot(time)]).sort((a, b) => b[1][0] - a[1][0]).forEach(([w, [depth, off]]) => {
        const gone = time - w.arrives, out = late.indexOf(w), waits = out >= 0 && gone >= 0;
        if (time < w.appears || (!waits && (gone > 0.3 || (gone >= 0 && w.monster)))) return;
        const now = w.looks.reduce((a, l, i) => (l[0] <= time ? i : a), 0), look = w.looks[now][1], turned = now ? time - w.looks[now][0] : null, near = gone > 0 && !waits ? depth - gone * 0.6 : depth, z = 1 / near;
        // In front of a window, each at their own
        const lane = waits ? off + ((out % 2 ? -1 : 1) * (late[0].spot(99)[1] < 0 ? -0.53 : 0.53) - off) * Math.min(1, gone / 0.3) : off;
        // Whoever runs takes quicker steps
        const next = w.spot(time + 0.1), fast = depth - next[0] > 0.12, still = depth === next[0], frame = still && (turned === null || turned >= BOX[look][4] * TURN) ? 0 : frameAt(look, time - w.appears, turned, fast);
        c.save();
        c.globalAlpha = Math.max(0, Math.min(1, (time - w.appears) * 4, 1.35 - depth * 0.16, gone > 0 && !waits ? 1 - gone / 0.3 : 1));
        c.translate(480 + lane * 250 * z, 220 + 320 * z);
        c.fillStyle = "rgba(0,0,0,.5)"; c.beginPath(); c.ellipse(0, 0, (look === "full" ? 120 : 70) * z, 12 * z, 0, 0, 7); c.fill();
        // A step lifts the body a little, turning shakes it, and what stands outside bangs on the glass
        const shakes = turned !== null && turned < 0.45 ? Math.sin(time * 70) * 5 * z : waits && w.monster ? Math.sin(time * 26) * 6 * Math.max(0, Math.sin(time * 5)) : 0;
        c.translate(shakes, frame === 1 || frame === 2 ? -7 * z : 0); c.scale(z, z);
        strip(`${w.who}_${look}`, look, frame);
        c.restore();
      });
    };
    c.save();
    c.translate(0, show.shake || 0);
    if (show.ride) {
      const r = show.ride;
      for (let k = Math.floor(r.gone); k <= Math.min(r.floors, Math.floor(r.gone) + 1); k++) {
        const y = (k - r.gone) * STOREY, dark = k > 0 && k < r.floors && (r.from.floor + k * 7) % 3 === 0;
        if (y >= 540) continue;
        c.save(); c.translate(0, y);
        if (k === 0) storey(r.from, r.time, r.shutAt, true); else storey(k === r.floors || k % 2 || !picture(`hall_${r.from.light}`).naturalWidth ? game.stop : r.from, 0, null, false);
        // Nobody changed the bulbs here
        if (dark) { c.fillStyle = "rgba(0,0,0,.72)"; c.fillRect(214, 0, 532, 540); }
        put("slab", 214, 540, 532, SLAB);
        c.restore();
      }
    } else storey(game.stop, game.time + (show.after || 0), game.shutAt, show.hall);
    if (D > 0) {
      put("door", 214 - 266 * (1 - D), 0, 266, 540);
      c.save(); c.translate(960, 0); c.scale(-1, 1); put("door", 214 - 266 * (1 - D), 0, 266, 540); c.restore();
    }
    if (show.lunge) {
      const z = 0.9 + 0.75 * show.lunge, w = game.monster;
      c.fillStyle = `rgba(70,4,4,${0.55 * show.lunge})`; c.fillRect(214, 0, 532, 540);
      c.save(); c.beginPath(); c.rect(214, 0, 532, 540); c.clip(); c.translate(480, 540 + 190 * show.lunge); c.scale(z, z); c.translate(Math.sin(show.age / 45) * 4, 0); strip(`${w.who}_full`, "full", STEPS[Math.floor(show.age / 130) % 4]); c.restore();
    }
    put("side", 0, 0, 214, 540);
    c.save(); c.translate(960, 0); c.scale(-1, 1); put("side", 0, 0, 214, 540); c.restore();
    put("panel", 798, 142, 112, 248);
    c.fillStyle = "#ff9a3c"; c.font = "600 34px 'Glowfin Lexend', sans-serif"; c.textAlign = "center"; c.fillText(show.floor, 854, 199);
    c.restore();
  };

  // ======================================================= the screen

  const css = `
  .rd{position:relative;width:100%;height:var(--rdh,100%);align-self:flex-start;background:#050505;display:flex;align-items:center;justify-content:center;overflow:hidden;text-align:left;color:#fff;touch-action:manipulation;user-select:none;-webkit-user-select:none}
  .rd-box{position:relative;aspect-ratio:16/9;height:auto;width:min(100%,calc(var(--rdh,100vh)*16/9));flex:none;container-type:inline-size}
  .rd canvas{width:100%;height:100%;display:block}
  .rd-who,.rd-score{position:absolute;top:3%;z-index:1;font-size:clamp(14px,2.2cqw,24px);font-weight:600;line-height:1.25}
  .rd-who{left:2.4%;width:18%}.rd-score{right:2.4%;width:18%;text-align:right}
  .rd-who small,.rd-score small{display:block;font-weight:400;font-size:.72em;opacity:.85}
  .rd-say{position:absolute;left:24%;right:24%;bottom:7%;display:flex;flex-direction:column;align-items:center;gap:14px;text-align:center;z-index:1}
  .rd-say p{margin:0;background:rgba(5,5,5,.82);border-radius:14px;padding:12px 20px;font-size:clamp(18px,2.6cqw,28px);font-weight:600;line-height:1.25}.rd-say p small{display:block;font-weight:400;font-size:.72em;margin-top:4px}
  .rd-say .btn{min-height:52px;font-size:20px;padding:10px 26px}
  @media (orientation:portrait){.rd{flex-direction:column;justify-content:center;gap:14px}.rd-box{width:100%;aspect-ratio:560/540;order:2;container-type:normal}
  .rd-who,.rd-score{position:static;width:auto;text-align:left}.rd-top{order:1;width:100%;box-sizing:border-box;padding:0 16px;display:flex;justify-content:space-between;align-items:center;font-size:18px}.rd-score{text-align:right;font-size:18px}.rd-who{font-size:18px}
  .rd-say{left:4%;right:4%}.rd-say p{font-size:20px}}
  `;
  let styled = false;

  /** talk: {ctx, stage, title, alive, busy, menu, theEnd} from js/bremote.js */
  const play = (talk) => {
    if (!styled) { styled = true; const s = document.createElement("style"); s.textContent = css; document.head.appendChild(s); }
    const { stage, alive } = talk, game = new Ride();
    stage.innerHTML = `<div class="rd" role="button" tabindex="0" aria-label="Shut the doors"><div class="rd-top"><div class="rd-who"></div><div class="rd-score"></div></div><div class="rd-box"><canvas></canvas><div class="rd-say"></div></div></div>`;
    talk.ctx.setMenu(talk.menu);
    const $ = (q) => stage.querySelector(q), root = $(".rd"), canvas = $("canvas"), c = canvas.getContext("2d");
    let phase = "ride", since = 0, above = { stop: { floor: TOP + 3, light: game.stop.light, walkers: [] }, time: 0, shutAt: null }, loaded = false, shownFloor = "", tall = null;
    const size = () => {
      const p = matchMedia("(orientation:portrait)").matches, q = Math.min(2, window.devicePixelRatio || 1), w = $(".rd-box").clientWidth || 960, high = Math.max(240, innerHeight - root.getBoundingClientRect().top);
      root.style.setProperty("--rdh", `${high}px`);
      const width = Math.round(Math.min(p ? 1120 : 1920, w * q));
      if (canvas.width !== width || tall !== p) { tall = p; canvas.width = width; canvas.height = Math.round(width * 540 / (p ? 560 : 960)); }
      if (p !== root.classList.contains("tall")) root.classList.toggle("tall", p);
    };
    const words = () => {
      const top = best();
      $(".rd-who").innerHTML = `${esc(talk.title)}${top ? `<small>Your best: ${top}</small>` : ""}`;
      $(".rd-score").innerHTML = `${game.saved} of ${PEOPLE} saved<small>Floor ${game.stop.floor}</small>`;
      const say = $(".rd-say");
      if (phase === "shut") {
        const [big, small] = verdict(game);
        say.innerHTML = `<p>${esc(big)}<small>${esc(small)}</small></p><button class="btn white">${game.monster || game.last ? "See how it ended" : "Keep going down"}</button>`;
        say.querySelector("button").onclick = (e) => { e.stopPropagation(); act(); };
        if (!talk.busy()) say.querySelector("button").focus();
      } else if (phase === "hall" && game.number === 0) say.innerHTML = `<p><small style="margin:0">${B.touchScreen() ? "Tap" : "Press OK, Space or click"} to shut the doors, but let people in first</small></p>`;
      else say.innerHTML = "";
    };
    const go = (next) => { phase = next; since = performance.now(); words(); if (next === "ride") { root.focus({ preventScroll: true }); loaded = false; ready([`hall_${game.stop.light}`, "slab", "door", "side", "panel", ...game.stop.walkers.flatMap((w) => [...w.looks.map((l) => `${w.who}_${l[1]}`), ...(w.monster ? [`${w.who}_full`] : [])])]).then(() => { loaded = true; }); } };
    const act = () => {
      if (talk.busy()) return;
      if (phase === "hall") game.press();
      else if (phase === "shut" && performance.now() - since > 900) {
        above = { stop: game.stop, time: game.time + (performance.now() - since) / 1000, shutAt: game.shutAt }; game.next();
        if (game.step === "over") { phase = "over"; talk.theEnd(...ending(game)); } else go("ride");
      }
    };
    root.addEventListener("pointerdown", (e) => { if (e.button || e.target.closest("button")) return; act(); });
    const onKey = (e) => {
      if (!stage.contains(root)) { document.removeEventListener("keydown", onKey, true); return; }
      if ((e.key !== "Enter" && e.key !== " ") || talk.busy() || !alive()) return;
      e.preventDefault(); e.stopPropagation(); if (!e.repeat) act();
    };
    document.addEventListener("keydown", onKey, true);
    if (B.onLeave) B.onLeave(() => document.removeEventListener("keydown", onKey, true));
    let was = performance.now();
    const OPEN = 450;
    const frame = (now) => {
      if (!alive() || !stage.contains(root)) return;
      // A tab that was away, or the menu, doesn't move anybody
      const passed = Math.min(50, now - was); was = now;
      if (talk.busy()) since += passed; else if (phase === "hall" && game.tick(passed / 1000)) { if (game.step === "shut") go("shut"); else words(); }
      let show = { doors: 1, floor: game.stop.floor };
      const age = now - since;
      if (phase === "ride") {
        const floors = above.stop.floor - game.stop.floor, RIDE = rideTime(floors);
        if (age > RIDE && !loaded) since = now - RIDE;
        const part = Math.min(1, age / RIDE), gone = floors * eased(part);
        show = { doors: age < RIDE ? 1 : 1 - (age - RIDE) / OPEN, floor: Math.round(above.stop.floor - gone), shake: part < 1 ? Math.sin(now / 38) * 1.4 : 0, ride: { from: above.stop, time: above.time + age / 1000, shutAt: above.shutAt, floors, gone } };
        if (age > RIDE + OPEN) { game.open(); go("hall"); }
      }
      if (phase === "hall") show = { doors: game.doors, floor: game.stop.floor, hall: true };
      if (phase === "shut" || phase === "over") show = { doors: game.monster ? 0.18 : 1, floor: game.stop.floor, hall: true, after: game.monster ? 0 : age / 1000, lunge: game.monster ? Math.min(1, age / 260) : 0, age, shake: age < 260 ? Math.sin(age / 14) * 5 * (1 - age / 260) : 0 };
      size();
      const k = canvas.width / (tall ? 560 : 960);
      c.setTransform(k, 0, 0, k, tall ? -200 * k : 0, 0);
      paint(c, game, show);
      requestAnimationFrame(frame);
    };
    go("ride");
    requestAnimationFrame(frame);
  };

  const cap = (t) => t[0].toUpperCase() + t.slice(1);
  /** What just happened, in two short lines */
  const verdict = (game) => {
    const m = game.stop.walkers.find((w) => w.monster), lost = game.stop.walkers.filter((w) => !w.monster).slice(-Math.max(1, game.left)).map((w) => CALLED[w.who]);
    if (game.monster) return ["It got in!", `That wasn't ${CALLED[game.monster.who]} anymore.`];
    if (game.left) return ["Too soon!", `You left ${lost.join(" and ")} behind.`];
    if (game.aboard && m) return ["Just in time!", `${cap(CALLED[m.who])} didn't get in.`];
    if (game.aboard) return [game.aboard > 1 ? "Both are safe" : "Safe!", "Nobody else was there."];
    return ["Good call!", `${cap(CALLED[m.who])} is not ${m.who === "old" ? "herself" : "a person"} anymore.`];
  };
  const BEST = "glowfin.goingdown.best";
  const best = () => { try { return Number(localStorage.getItem(BEST)) || 0; } catch (e) { return 0; } };
  const ending = (game) => {
    const before = best(), left = PEOPLE - game.saved;
    if (game.saved > before) try { localStorage.setItem(BEST, game.saved); } catch (e) { /* a browser that keeps nothing */ }
    return [
      game.monster ? "You let it in" : left ? "You made it down!" : "Everybody got out!",
      [`${game.saved} of ${PEOPLE} people saved`, ...(game.monster ? [`The ride ended on floor ${game.stop.floor}.`] : left ? [`${left === 1 ? "One person is" : `${left} people are`} still up there.`] : []), ...(game.saved > before ? ["That's your best ride!"] : [`Your best is ${before}.`])],
    ];
  };

  B.ride = { play, paint, ready, Ride, SHUT, PEOPLE };
})();
