/* Glowfin web: games everyone plays on one screen, taking turns (the same as the app's ui/games/turns/*.kt).
   B.turns.who asks "Who's playing?": the profiles this browser knows, and anyone else types a name or an initial.
   B.turns.badge says whose turn it is in a corner, B.turns.card on the whole screen before a turn starts. */
"use strict";
(() => {
  const css = `
  .tn-who{margin:auto;display:flex;flex-direction:column;gap:14px;align-items:center;text-align:center;width:min(100%,900px);padding:16px;box-sizing:border-box;max-height:100%;overflow-y:auto}
  .tn-who h2,.tn-who p{margin:0}.tn-who h2{font-size:30px}
  .tn-faces{display:flex;flex-wrap:wrap;gap:8px;justify-content:center}
  .tn-face{width:104px;padding:10px 4px;border:0;border-radius:14px;background:transparent;color:var(--ink2);font:inherit;font-size:15px;cursor:pointer;display:flex;flex-direction:column;align-items:center;gap:8px}
  .tn-face span.nm{max-width:100%;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
  .tn-face.on{color:var(--ink);font-weight:600}
  html:not(.touch) .tn-face:hover,.tn-face:focus-visible{background:#fff;color:#0b0d12;outline:0}
  html.touch .tn-face:focus-visible{background:transparent;color:inherit}
  .tn-pic{width:var(--s);height:var(--s);border-radius:50%;border:clamp(2px,calc(var(--s)*.045),4px) solid var(--c);box-sizing:border-box;padding:1px;flex:none;display:block}
  .tn-pic .pic,.tn-pic img{width:100%;height:100%;border-radius:50%;display:block;object-fit:cover;background-size:cover;background-position:center}
  .tn-pic.off{border-color:var(--line,#2a2f3a)}.tn-pic.off>*{opacity:.45}
  .tn-pic.add{border:2px dashed currentColor;display:grid;place-items:center;font-size:34px;font-weight:300}
  .tn-acts{display:flex;gap:10px;width:min(100%,440px)}.tn-acts .btn{flex:1;justify-content:center}.tn-acts .btn:last-child{flex:2}
  .tn-name{width:min(100%,440px);box-sizing:border-box;padding:12px 16px;border-radius:14px;border:2px solid var(--aqua);background:var(--pg2);color:var(--ink);font:inherit;font-size:28px;font-weight:600;text-align:center;outline:0}
  .tn-badge{display:inline-flex;align-items:center;gap:10px;font-size:20px;font-weight:600;min-width:0;max-width:100%}
  .tn-badge>span:first-child{overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
  .tn-card{position:relative;width:100%;min-height:100%;display:flex;align-items:center;justify-content:center;gap:48px;padding:24px 7vw;box-sizing:border-box;overflow:hidden;isolation:isolate}
  .tn-card>svg{position:absolute;inset:0;width:100%;height:100%;z-index:-1}
  .tn-card .w{flex:1;max-width:620px;display:flex;flex-direction:column;gap:14px;align-items:flex-start;font-size:20px;line-height:1.35}
  .tn-card h2{margin:0;font-size:clamp(34px,6vw,60px);line-height:1.1}.tn-card .k{color:var(--ink2)}.tn-card .btn{margin-top:10px}
  @media (orientation:portrait){.tn-card{flex-direction:column-reverse;justify-content:flex-end;gap:28px;text-align:center}.tn-card .w{flex:none;align-items:center}.tn-card>svg{display:none}}
  `;
  let styled = false;
  const style = () => { if (styled) return; styled = true; const s = document.createElement("style"); s.textContent = css; document.head.appendChild(s); };

  const COLOURS = ["#5EEAD4", "#45CDEE", "#4DAAF9", "#6B8CFF", "#8B7CF8", "#A56BF5", "#C264F2", "#E077D8"];
  const LONGEST = 12, GUESTS_MOST = 8;
  const colour = (seat) => COLOURS[Math.max(0, seat) % COLOURS.length];
  const clean = (t) => String(t || "").trim().replace(/\s+/g, " ").slice(0, LONGEST).trim();
  const saveKey = () => "benflix.turns." + (B.me ? B.me.id : "");

  const face = (p, seat, size, off) => `<span class="tn-pic${off ? " off" : ""}" style="--s:${size}px;--c:${colour(seat)}">${p.pic ? B.drawnPic(p.pic) : B.picHtml(p.profile, "", 200)}</span>`;
  const badge = (p, seat, words) => { style(); return `<div class="tn-badge"><span>${esc(words || `${p.name}'s turn`)}</span>${face(p, seat, 40)}</div>`; };

  /** A whole screen that says whose turn it is. It never asks to hand the remote over. o = { kicker, line, button } */
  const card = (stage, p, seat, o, go) => {
    style();
    const c = colour(seat);
    stage.innerHTML = `<div class="tn-card"><svg viewBox="0 0 960 540" preserveAspectRatio="none" aria-hidden="true"><defs><linearGradient id="tnG" x1="0" y1="1" x2="1" y2="0"><stop offset="0" stop-color="${c}" stop-opacity=".3"/><stop offset="1" stop-color="${c}"/></linearGradient></defs><path d="M520 540C650 540 650 250 780 250V292C680 292 690 540 528 540z" fill="url(#tnG)"/></svg>
      <div class="w">${o.kicker ? `<div class="k">${esc(o.kicker)}</div>` : ""}<h2>${esc(p.name)}'s turn</h2><div>${esc(o.line)}</div><button class="btn white" data-a="go">${esc(o.button)}</button></div>${face(p, seat, Math.round(Math.min(240, window.innerWidth * 0.42)))}</div>`;
    const b = stage.querySelector('[data-a="go"]');
    b.onclick = go;
    setTimeout(() => { if (b.isConnected) b.focus(); }, 30);
  };

  /** Everyone who could play: { key, name, profile } or, without a profile, { key, name, pic } */
  const everyone = (guests) => {
    const seen = new Set(), out = [];
    [B.me, ...B.profiles()].forEach((p) => {
      if (!p || !p.id || seen.has(p.id)) return;
      seen.add(p.id);
      out.push({ key: "u:" + p.id, name: clean(String(p.name || "").trim().split(/\s+/)[0]) || "Player", profile: p });
    });
    return out.concat(guests);
  };

  /**
   * "Who's playing?" o = { title, least, most, extra(people) -> { html, wire(box, draw) }, leave }. start gets the
   * players in the order they were picked, which is the order they take turns in.
   */
  const who = (stage, o, start) => {
    style();
    const saved = loadJson(saveKey(), {});
    let people = everyone((saved.guests || []).filter((x) => x && x.key && x.name && x.pic));
    let picked = (saved.played || []).filter((k) => people.some((p) => p.key === k)).slice(0, o.most);
    if (!picked.length && people.length) picked = [people[0].key];
    const keep = () => store(saveKey(), JSON.stringify({ played: picked, guests: people.filter((p) => p.pic) }));

    const draw = (at) => {
      const n = picked.length, ready = n >= o.least, full = n >= o.most;
      const extra = o.extra ? o.extra(n) : null;
      stage.innerHTML = `<div class="tn-who"><div class="dim">${esc(o.title)}</div><h2>Who's playing?</h2><div class="tn-faces">${people.map((p, i) => { const seat = picked.indexOf(p.key); return `<button class="tn-face${seat >= 0 ? " on" : ""}" data-p="${i}" aria-pressed="${seat >= 0}">${face(p, seat, 76, seat < 0)}<span class="nm">${esc(p.name)}</span></button>`; }).join("")}<button class="tn-face" data-a="add"><span class="tn-pic add" style="--s:76px">+</span><span class="nm">Add someone</span></button></div>
        <p class="dim">${!ready ? (o.least - n === 1 ? "Pick one more player." : `Pick at least ${o.least} players.`) : full ? `That's everyone: ${o.most} is the most for this game.` : n === 1 ? "1 player. Pick more people to take turns." : `${n} players. You take turns in the order you picked.`}</p>
        ${extra ? extra.html : ""}<div class="tn-acts"><button class="btn" data-a="back">Back</button><button class="btn${ready ? " white" : ""}" data-a="go"${ready ? "" : " disabled"}>Start</button></div></div>`;
      stage.querySelectorAll("[data-p]").forEach((b) => {
        b.onclick = () => {
          const k = people[+b.dataset.p].key;
          if (picked.includes(k)) picked = picked.filter((x) => x !== k);
          else if (picked.length < o.most) picked.push(k);
          draw(`[data-p="${b.dataset.p}"]`);
        };
      });
      stage.querySelector('[data-a="add"]').onclick = () => { if (picked.length < o.most) name(); };
      stage.querySelector('[data-a="back"]').onclick = o.leave;
      stage.querySelector('[data-a="go"]').onclick = () => { keep(); start(picked.map((k) => people.find((p) => p.key === k))); };
      if (extra) extra.wire(stage, draw);
      const f = stage.querySelector(at || (ready ? '[data-a="go"]' : '[data-a="add"]')); if (f) f.focus();
    };

    const add = (typed) => {
      const nm = clean(typed);
      const known = people.find((p) => p.name.toLowerCase() === nm.toLowerCase());
      if (known) { if (!picked.includes(known.key)) picked.push(known.key); return; }
      const taken = new Set(people.map((p) => p.pic || (p.profile && !p.profile.image ? B.autoPic(p.profile.name, p.profile.kids) : "")));
      const all = B.PIC_GROUPS[0].pics.map((x) => x[1]), free = all.filter((k) => !taken.has(k));
      const from = free.length ? free : all;
      const at = Array.from(nm).reduce((a, c) => a + c.charCodeAt(0), 0) % from.length;
      if (people.filter((p) => p.pic).length >= GUESTS_MOST) {
        const old = people.find((p) => p.pic && !picked.includes(p.key));
        if (old) people = people.filter((p) => p !== old);
      }
      const p = { key: "g:" + nm.toLowerCase(), name: nm, pic: from[at] };
      people.push(p); picked.push(p.key);
    };

    const name = () => {
      stage.innerHTML = `<form class="tn-who"><h2>Who else is playing?</h2><p class="dim">Type a name, or just a letter.</p><input class="tn-name" maxlength="${LONGEST}" autocomplete="off" autocapitalize="words" enterkeyhint="done" aria-label="Name"><div class="tn-acts"><button type="button" class="btn" data-a="cancel">Cancel</button><button type="submit" class="btn white" data-a="ok">Add</button></div></form>`;
      const form = stage.querySelector("form"), box = stage.querySelector("input");
      form.onsubmit = (e) => { e.preventDefault(); if (!clean(box.value)) return box.focus(); add(box.value); draw('[data-a="add"]'); };
      form.onkeydown = (e) => { if (e.key === "Escape") { e.preventDefault(); e.stopPropagation(); draw('[data-a="add"]'); } };
      stage.querySelector('[data-a="cancel"]').onclick = () => draw('[data-a="add"]');
      box.focus();
    };
    draw();
  };

  /** The seat after at, going round past everyone who is out. Stays when nobody else is left. */
  const next = (at, seats, out) => {
    for (let s = 1; s <= seats; s++) { const i = (at + s) % seats; if (!out || !out(i)) return i; }
    return at;
  };

  B.turns = { who, badge, card, face, colour, next };

  // ---------- the look of a game on one screen (the same as the app's ui/games/look/GameLook.kt) ----------
  // On a wide window a page is 960 by 540 and grows with it, so everything stands where it does on the TV. On a phone the
  // same pieces stand one under the other. at() puts a piece on the page, words() is text in the page's own size.
  const at = (x, y, w, h, html, cls) => `<div class="gl-a ${cls || ""}" style="--x:${x};--y:${y};--w:${w}${h ? `;--h:${h}` : ""}">${html}</div>`;
  const words = (text, size, cls, small) => `<div class="gl-w ${cls || ""}" style="--f:${size}${small ? `;--m:${small}` : ""}">${esc(text)}</div>`;
  const page = (stage, html, cls) => { stage.innerHTML = `<div class="glk ${cls || ""}"><div class="gl-in">${html}</div></div>`; return stage.querySelector(".glk"); };
  const lives = (left, of) => `<div class="gl-lives">${Array.from({ length: of }, (_, k) => `<i class="${k < left ? "on" : ""}"></i>`).join("")}<span>${left === 1 ? "1 life" : `${left} lives`}</span></div>`;
  const yours = (p, seat, note) => `<div class="gl-who">${face(p, seat, 46)}<div>${words(`${p.name}, it's your turn`, 18, "b one")}${words(note, 15, "dim one")}</div></div>`;

  /** A line of light as an svg path: a point where it starts and width wide where it ends */
  const ribbon = (a, b, c, d, width) => {
    const L = [], R = [];
    for (let k = 0; k <= 40; k++) {
      const s = k / 40, u = 1 - s;
      const p = [0, 1].map((i) => a[i] * u * u * u + b[i] * 3 * u * u * s + c[i] * 3 * u * s * s + d[i] * s * s * s);
      const v = [0, 1].map((i) => (b[i] - a[i]) * 3 * u * u + (c[i] - b[i]) * 6 * u * s + (d[i] - c[i]) * 3 * s * s);
      const far = Math.hypot(v[0], v[1]) || 1, half = (1 + (width - 1) * Math.pow(s, 1.25)) / 2;
      L.push([p[0] - (v[1] / far) * half, p[1] + (v[0] / far) * half]);
      R.push([p[0] + (v[1] / far) * half, p[1] - (v[0] / far) * half]);
    }
    return "M" + L.concat(R.reverse()).map((p) => p.map((n) => n.toFixed(1)).join(" ")).join("L") + "Z";
  };

  // Where everyone's line ends (the app's FanShape): more points reach further, and nobody stands on a better line
  const START = [-10, 528];
  const bends = (to, i) => [[START[0] + 90 + i * 6, START[1] - 6 - i * 2], [to[0] - 150, to[1] + (START[1] - to[1]) * 0.1]];
  const clear = (line, i, x, y, size) => {
    const [a, b] = bends(line.at, i), pts = [];
    for (let k = 0; k <= 60; k++) { const s = k / 60, u = 1 - s; pts.push([0, 1].map((n) => START[n] * u * u * u + a[n] * 3 * u * u * s + b[n] * 3 * u * s * s + line.at[n] * s * s * s)); }
    const over = pts.find((p) => p[0] >= x) || pts[pts.length - 1];
    return over[1] < y && pts.every((p) => Math.hypot(p[0] - x, p[1] - y) >= (size + line.width) / 2 + 5);
  };
  const finish = (scores) => {
    const top = scores[0], many = scores.length > 6, gaps = scores.length - 1;
    const wanted = scores.map((s) => (top > 0 && s === top ? (many ? 70 : 84) : many ? 42 : 54)), all = wanted.reduce((a, b) => a + b, 0);
    const fit = Math.min(1, (414 - 5 * gaps) / all), gap = gaps ? (414 - all * fit) / gaps : 0, spots = [];
    let y = 70;
    scores.forEach((s, i) => {
      const size = wanted[i] * fit, won = top > 0 && s === top, mid = y + size / 2;
      y += size + gap;
      const most = spots.length ? spots[spots.length - 1].at[0] : 692;
      let x = 430 + 262 * (top > 0 ? Math.max(0, s) / top : 1);
      while (x < most && spots.some((l, k) => !clear(l, k, x, mid, size))) x += 4;
      spots.push({ at: [Math.min(x, most), mid], size, width: won ? 30 * fit : 21 - i * 1.4, won });
    });
    return spots;
  };

  /** The end of a game with more than one player. places = [{ p, seat, score, note }], buttons = [[id, words, go]] */
  const win = (stage, title, places, buttons, headline) => {
    style();
    const list = places.slice().sort((a, b) => b.score - a.score), top = list[0].score, first = list.filter((x) => x.score === top);
    const head = headline || (top <= 0 ? "Nobody scored" : first.length > 1 ? `It's a tie: ${first.map((x) => x.p.name).join(" and ")}` : `${first[0].p.name} wins!`);
    const spots = finish(list.map((x) => x.score));
    const svg = `<svg class="gl-fan" viewBox="0 0 960 540" aria-hidden="true"><defs>${list.map((x, i) => `<linearGradient id="glf${i}" gradientUnits="userSpaceOnUse" x1="${START[0]}" y1="${START[1]}" x2="${spots[i].at[0]}" y2="${spots[i].at[1]}"><stop offset="0" stop-color="${colour(x.seat)}" stop-opacity=".35"/><stop offset=".55" stop-color="${colour(x.seat)}" stop-opacity=".8"/><stop offset="1" stop-color="${colour(x.seat)}"/></linearGradient>`).join("")}</defs>${spots.map((s, i) => `<path d="${ribbon(START, ...bends(s.at, i), s.at, s.width)}" fill="url(#glf${i})"/>`).join("")}</svg>`;
    const el = page(stage, svg
      + at(48, 46, 330, 0, words(head, head.length > 14 ? 28 : 40, "b", 30) + words(title, 18, "soft"))
      + list.map((x, i) => { const s = spots[i], big = s.won && s.size > 66; return at(s.at[0] - 4, s.at[1] - s.size / 2, 940 - s.at[0], s.size, `${face(x.p, x.seat, 0).replace("--s:0px", `--s:calc(${s.size.toFixed(1)}*var(--u))`)}<div>${words(x.p.name, big ? 28 : 18, "b one", 20)}${words(x.note, big ? 18 : 15, "soft one", 16)}</div>`, "gl-place"); }).join("")
      + at(48, 176, 190, 0, buttons.map(([id, label]) => `<button class="gl-b" id="${id}">${esc(label)}</button>`).join(""), "gl-acts"), "end");
    buttons.forEach(([id, , go]) => { el.querySelector("#" + id).onclick = go; });
    setTimeout(() => { const b = el.querySelector(".gl-b"); if (b) b.focus({ preventScroll: true }); }, 300);
  };

  B.glook = { at, words, page, lives, yours, ribbon, win };
})();
