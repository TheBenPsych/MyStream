/* The pages before Home (Ben 2026-12-27, "elegant"): Who's watching, Watching together, signing in, and letting a TV in
   from a phone. Each page is one flat color with one big thin sentence and its answer under it, the same as on the TV.
   Everything sits in one closure: the web scripts share one scope, so nothing here is a top-level name. */
"use strict";
(() => {
  const NIGHT = "#0f1b33", PLUM = "#3b2440", VIOLET = "#2c2c5e";

  // ---------- the look ----------
  // The page of someone's picture: its color, calm and dark enough for white words (QuietLook.kt has the same numbers)
  const hueOf = (r, g, b) => {
    const top = Math.max(r, g, b), gap = top - Math.min(r, g, b);
    if (gap < 10) return null;
    const sixth = top === r ? ((g - b) / gap + 6) % 6 : top === g ? (b - r) / gap + 2 : (r - g) / gap + 4;
    return Math.round(sixth * 60);
  };
  const looks = (rgb) => {
    const h = rgb && hueOf(...rgb);
    if (rgb && h === null) return { page: "hsl(0 0% 22%)", from: "#c9d1dc", to: "#8f9bb0" };
    if (!rgb) return { page: PLUM, from: "#d79be0", to: "#e98bb4" };
    return { page: `hsl(${h} 40% 22%)`, from: `hsl(${h} 80% 72%)`, to: `hsl(${(h + 38) % 360} 75% 62%)` };
  };
  // The color behind a picture: the middle of its left and right edges
  const backdrops = {};
  const backdropOf = (key, url, crossed) => (backdrops[key] = backdrops[key] || new Promise((done) => {
    const img = new Image();
    if (crossed) img.crossOrigin = "anonymous";
    img.onload = () => {
      try {
        const c = document.createElement("canvas"); c.width = c.height = 16;
        const x = c.getContext("2d", { willReadFrequently: true }); x.drawImage(img, 0, 0, 16, 16);
        const a = x.getImageData(0, 6, 1, 4).data, b = x.getImageData(15, 6, 1, 4).data, sum = [0, 0, 0];
        for (let i = 0; i < 16; i += 4) for (let k = 0; k < 3; k++) sum[k] += (a[i + k] + b[i + k]) / 8;
        done(sum);
      } catch (e) { done(null); }
    };
    img.onerror = () => done(null);
    img.src = B.readable(url);
  }));
  const looksOf = async (p) => {
    const url = B.picOf(p, 100).url || (B.drawnSrc && B.drawnSrc(B.autoPic(p.name, p.kids)));
    const rgb = url && await backdropOf(p.id + url, url);
    return rgb ? looks(rgb) : { page: NIGHT, from: "#42e5dc", to: "#a45cf0" };
  };
  const paint = (el, look) => {
    el.style.setProperty("--qpage", look.page);
    if (look.from) { el.style.setProperty("--qfrom", look.from); el.style.setProperty("--qto", look.to); }
  };
  // The logo's five lines (Ben: "Add the lines"): they sweep in once under the faces, never over a face, a name or a button
  const lines = (cls) => `<svg class="qlines ${cls}" viewBox="0 0 960 155" preserveAspectRatio="none" aria-hidden="true"><defs>
    <linearGradient id="qfade-${cls}"><stop offset="0" stop-color="#fff" stop-opacity="0"/><stop offset=".4" stop-color="#fff" stop-opacity=".45"/><stop offset="1" stop-color="#fff"/></linearGradient>
    <mask id="qmask-${cls}" maskUnits="userSpaceOnUse" x="0" y="-10" width="960" height="175"><rect y="-10" width="960" height="175" fill="url(#qfade-${cls})"/></mask></defs>
    <g mask="url(#qmask-${cls})">${[0, 1, 2, 3, 4].map((i) => `<path pathLength="1" style="--i:${i}" d="M-10 ${(139.5 + i * 2.8).toFixed(1)} C384 ${(133.3 + i * 1.55).toFixed(1)} 662 ${(72.9 + i * 11.8).toFixed(1)} 980 ${(i * 24.8).toFixed(1)}"/>`).join("")}</g></svg>`;
  const shell = (cls, inner, look, step) => {
    B.page().innerHTML = `<div class="quiet ${cls}"><header>${B.logo()}<span class="${step ? "qstep" : "qclock"}">${esc(step || B.clock(new Date()))}</span></header>${inner}</div>`;
    const el = $(".quiet");
    paint(el, look);
    B.every(20000, () => { const c = $(".qclock"); if (c) c.textContent = B.clock(new Date()); });
    return el;
  };

  // The welcome (js/welcome.js) looks the same
  B.quiet = { shell, paint, looks, looksOf };

  // ---------- a square for a phone's camera ----------
  // A small QR code maker: up to 230 letters, always the lightest error check (screens have no scratches)
  const EC = [0, [7, 1, 19], [10, 1, 34], [15, 1, 55], [20, 1, 80], [26, 1, 108], [18, 2, 68], [20, 2, 78], [24, 2, 97], [30, 2, 116]];
  const LINED = [0, [], [6, 18], [6, 22], [6, 26], [6, 30], [6, 34], [6, 22, 38], [6, 24, 42], [6, 26, 46]];
  const EXP = [], LOG = [];
  for (let i = 0, x = 1; i < 255; i++) { EXP[i] = x; LOG[x] = i; x <<= 1; if (x & 256) x ^= 285; }
  const times = (a, b) => (a && b ? EXP[(LOG[a] + LOG[b]) % 255] : 0);
  const checkWords = (data, n) => {
    let gen = [1];
    for (let i = 0; i < n; i++) { const next = gen.concat(0); gen.forEach((g, k) => { next[k + 1] ^= times(g, EXP[i]); }); gen = next; }
    const rest = data.concat(Array(n).fill(0));
    for (let i = 0; i < data.length; i++) { const f = rest[i]; if (f) gen.forEach((g, k) => { rest[i + k] ^= times(g, f); }); }
    return rest.slice(data.length);
  };
  const remainder = (value, poly, bits) => {
    let v = value << bits;
    for (let i = 31 - Math.clz32(v); i >= bits; i = 31 - Math.clz32(v)) v ^= poly << (i - bits);
    return (value << bits) | v;
  };
  B.qr = (text) => {
    const bytes = Array.from(new TextEncoder().encode(text));
    const version = EC.findIndex((e, i) => i && e[1] * e[2] >= bytes.length + 2);
    if (version < 0) return "";
    const [ecc, blocks, size] = EC[version], n = 17 + version * 4;
    // The words: what kind (bytes), how many, the letters, then filling
    const bits = [0, 1, 0, 0], add = (v, long) => { for (let i = long - 1; i >= 0; i--) bits.push((v >> i) & 1); };
    add(bytes.length, 8); bytes.forEach((b) => add(b, 8)); add(0, 4);
    const words = []; for (let i = 0; i < bits.length; i += 8) words.push(parseInt(bits.slice(i, i + 8).join(""), 2));
    for (let i = 0; words.length < blocks * size; i++) words.push(i % 2 ? 17 : 236);
    const parts = Array.from({ length: blocks }, (_, i) => words.slice(i * size, (i + 1) * size)), checks = parts.map((p) => checkWords(p, ecc)), all = [];
    for (let i = 0; i < size; i++) parts.forEach((p) => all.push(p[i]));
    for (let i = 0; i < ecc; i++) checks.forEach((c) => all.push(c[i]));
    // The fixed marks
    const grid = Array.from({ length: n }, () => Array(n).fill(null)), set = (y, x, v) => { if (y >= 0 && x >= 0 && y < n && x < n) grid[y][x] = v; };
    [[3, 3], [3, n - 4], [n - 4, 3]].forEach(([cy, cx]) => { for (let y = -4; y <= 4; y++) for (let x = -4; x <= 4; x++) { const d = Math.max(Math.abs(y), Math.abs(x)); set(cy + y, cx + x, d !== 2 && d !== 4 ? 1 : 0); } });
    LINED[version].forEach((cy) => LINED[version].forEach((cx) => { if (grid[cy][cx] !== null) return; for (let y = -2; y <= 2; y++) for (let x = -2; x <= 2; x++) set(cy + y, cx + x, Math.max(Math.abs(y), Math.abs(x)) !== 1 ? 1 : 0); }));
    for (let i = 8; i < n - 8; i++) { grid[6][i] = grid[i][6] = i % 2 ? 0 : 1; }
    if (version > 6) { const v = remainder(version, 0x1f25, 12); for (let i = 0; i < 18; i++) { const b = (v >> i) & 1, a = Math.floor(i / 3), c = n - 11 + (i % 3); grid[a][c] = b; grid[c][a] = b; } }
    const format = (g, mask) => {
      const v = remainder(8 | mask, 0x537, 10) ^ 0x5412, bit = (i) => (v >> i) & 1;
      for (let i = 0; i < 6; i++) { g[i][8] = bit(i); g[8][5 - i] = bit(9 + i); }
      g[7][8] = bit(6); g[8][8] = bit(7); g[8][7] = bit(8);
      for (let i = 0; i < 8; i++) g[8][n - 1 - i] = bit(i);
      for (let i = 8; i < 15; i++) g[n - 15 + i][8] = bit(i);
      g[n - 8][8] = 1;
    };
    format(grid, 0);
    const free = [];
    for (let right = n - 1, up = true; right > 0; right -= 2, up = !up) {
      if (right === 6) right = 5;
      for (let i = 0; i < n; i++) { const y = up ? n - 1 - i : i; [right, right - 1].forEach((x) => { if (grid[y][x] === null) free.push([y, x]); }); }
    }
    const MASKS = [(y, x) => (y + x) % 2, (y) => y % 2, (y, x) => x % 3, (y, x) => (y + x) % 3, (y, x) => (Math.floor(y / 2) + Math.floor(x / 3)) % 2, (y, x) => ((y * x) % 2) + ((y * x) % 3), (y, x) => (((y * x) % 2) + ((y * x) % 3)) % 2, (y, x) => (((y + x) % 2) + ((y * x) % 3)) % 2];
    // The pattern with the fewest big plain patches reads best
    const ugly = (g) => {
      let bad = 0;
      for (let y = 0; y < n; y++) { let a = 1, b = 1; for (let x = 1; x < n; x++) { a = g[y][x] === g[y][x - 1] ? a + 1 : 1; b = g[x][y] === g[x - 1][y] ? b + 1 : 1; bad += (a === 5 ? 3 : a > 5 ? 1 : 0) + (b === 5 ? 3 : b > 5 ? 1 : 0); if (y && g[y][x] === g[y][x - 1] && g[y][x] === g[y - 1][x] && g[y][x] === g[y - 1][x - 1]) bad += 3; } }
      return bad;
    };
    let best = null, least = Infinity;
    MASKS.forEach((mask, m) => {
      const g = grid.map((row) => row.slice());
      free.forEach(([y, x], i) => { const b = i >> 3 < all.length ? (all[i >> 3] >> (7 - (i & 7))) & 1 : 0; g[y][x] = b ^ (mask(y, x) ? 0 : 1); });
      format(g, m);
      const bad = ugly(g); if (bad < least) { least = bad; best = g; }
    });
    const path = best.map((row, y) => row.map((v, x) => (v ? `M${x} ${y}h1v1h-1z` : "")).join("")).join("");
    return `<svg class="qr" viewBox="-2 -2 ${n + 4} ${n + 4}" shape-rendering="crispEdges" role="img" aria-label="A square for your phone's camera"><path d="${path}"/></svg>`;
  };
  // This Glowfin's own address, for a phone
  const here = () => location.origin + location.pathname;
  const spaced = (code) => (code.length === 6 ? `${code.slice(0, 3)} ${code.slice(3)}` : code);

  // ---------- Who's watching ----------
  // It never says what anyone has been watching (Ben): not everybody needs to see that.
  const byName = (a, b) => (!!a.kids - !!b.kids) || a.name.localeCompare(b.name);
  const face = (p, extra) => `<button type="button" class="person" data-id="${esc(p.id)}"${extra || ""}>${B.picHtml(p, "", 340)}<span class="nm">${esc(p.name)}</span>${p.expired ? '<span class="gone">Sign in again</span>' : ""}</button>`;
  // The page takes the color of the picture you're on. A touch screen has no such thing, so there it stays blue.
  const followLit = (el, people) => {
    if (B.touchScreen()) return;
    let last = null;
    const go = async (e) => {
      const b = e.target.closest(".person"); if (!b || b === last) return;
      last = b;
      const p = people.find((x) => x.id === b.dataset.id), look = p ? await looksOf(p) : looks(null);
      if (last === b) paint(el, look);
    };
    el.addEventListener("focusin", go);
    el.addEventListener("mouseover", go);
  };
  const enter = async (p, where) => {
    if (await B.leavingKids(p) === false) return false;
    B.pick(p.id);
    sessionStorage.setItem("benflix.picked", p.id);
    B.doorsGrow = true;
    B.go(where || "#/home");
    return true;
  };
  B.route(/^\/who$/, async () => {
    // Issue hunt 2026-12-07 (R6): the time spent here choosing (and typing a PIN) isn't part of how long Glowfin took to open
    if (!B.openSent && !B.whoAt) B.whoAt = performance.now();
    // Switching profile stops the last person's music and forgets their hearts
    if (B.music) { B.music.stop(); B.music.liked.clear(); }
    B.me = null; B.couch = null;
    const list = B.profiles();
    if (!list.length) return B.go("#/signin");
    const people = list.slice().sort(byName), grownUps = people.filter((p) => !p.kids && !p.expired);
    const first = people.find((p) => p.id === load("benflix.last")) || people[0];
    const el = shell("who", `${lines("low")}<main><h1>Who's watching?</h1>
      <div class="people">${people.map((p) => face(p)).join("")}<button type="button" class="person" id="addSomeone"><span class="pic plus">${I("plus")}</span><span class="nm">Someone new</span></button></div>
      <div class="qbtns">${grownUps.length > 1 ? '<button type="button" class="qbtn" id="together">Watching together</button>' : ""}</div></main>`, { page: NIGHT });
    if (!B.touchScreen()) looksOf(first).then((look) => { if (el.isConnected && !el.dataset.moved) paint(el, look); });
    followLit(el, people);
    const b = $(`.person[data-id="${CSS.escape(first.id)}"]`, el);
    if (b) b.focus();
    $(".people", el).onclick = (e) => {
      const t = e.target.closest(".person"); if (!t) return;
      if (t.id === "addSomeone") return B.go("#/signin");
      const p = B.profiles().find((x) => x.id === t.dataset.id);
      if (!p) return;
      if (p.expired) return B.go(`#/signin?name=${enc(p.name)}`);
      enter(p);
    };
    const t = $("#together"); if (t) t.onclick = () => together(grownUps);
    B.freshPics(list);
  });

  // Watching together: tick everyone on the couch, and Home opens on What fits tonight with things none of you have seen
  const together = (people) => {
    const last = load("benflix.last"), on = new Set(people.some((p) => p.id === last) ? [last] : []);
    const el = shell("who couch", `<main><h1>Who's on the couch?</h1><p class="ql">You'll only see things none of you have watched.</p>
      <div class="people">${people.map((p) => face(p, ' aria-pressed="false"')).join("")}</div>
      <div class="qbtns"><button type="button" class="qbtn main" id="find">Find something</button><button type="button" class="qbtn" id="alone">Just one of us</button></div></main>`, { page: NIGHT });
    const draw = () => {
      $$(".person", el).forEach((b) => b.setAttribute("aria-pressed", on.has(b.dataset.id)));
      $("#find").disabled = on.size < 2;
    };
    followLit(el, people);
    draw();
    $(".person", el).focus();
    $(".people", el).onclick = (e) => {
      const b = e.target.closest(".person"); if (!b) return;
      if (!on.delete(b.dataset.id)) on.add(b.dataset.id);
      draw();
    };
    $("#alone").onclick = () => B.render();
    $("#find").onclick = async () => {
      const [me, ...others] = people.filter((p) => on.has(p.id));
      B.couch = others.map((p) => p.id);
      if (!(await enter(me, "#/home?v=fits"))) B.couch = null;
    };
  };

  // ---------- signing in ----------
  // What went wrong, in plain words. What you typed stays.
  B.signInProblem = (err, name) => {
    const st = err && err.status, msg = String((err && err.message) || "");
    const who = String(name || "").trim();
    if (st === 0 || /couldn't reach|is it on/i.test(msg)) return { kind: "reach", title: "Tower isn't answering", line: "If it's restarting, it's back in a few minutes. Try again then." };
    if (st === 403 || /too many|limit how many devices/i.test(msg)) {
      const whose = who ? `${who}'s account` : "This account";
      return { kind: "many", title: "On too many TVs", line: `${whose} is on too many TVs. Sign out on one${/^ben$/i.test(who) ? "" : ", or ask Ben"}.` };
    }
    if (st === 401 || /accept that name and password|wrong password/i.test(msg)) return { kind: "wrong", title: "That's not the password", line: `${who ? `Signing in as ${who}. ` : ""}Capital letters count, and Show lets you check.` };
    if (st === 400 && /name/i.test(msg)) return { kind: "name", title: "What's your name?", line: "The one Ben set up for you." };
    return { kind: "other", title: "That didn't work", line: msg || "Something went wrong signing in. Try again in a minute." };
  };
  B.route(/^\/signin/, async () => {
    if (!B.openSent && !B.whoAt) B.whoAt = performance.now();
    B.me = null;
    const name0 = B.q("name") || "";
    // Letting a TV in, and nobody is signed in on this phone yet: sign in first, then the page with the Yes
    const then = /^#\/letin\?/.test(B.q("then") || "") ? B.q("then") : "";
    const tv = then ? new URLSearchParams(then.split("?")[1]).get("tv") || "" : "";
    const wide = matchMedia("(min-width: 900px)").matches && !then;
    const people = B.profiles().length > 0;
    let gen = 0; // each new code gets a number, so old waits stop
    const form = () => {
      gen++;
      shell(`signin${wide ? " two" : ""}`, `${wide ? '<img class="sweep" src="web/img/light/who.webp" alt="" aria-hidden="true">' : ""}<main><form id="f">
          <h1 id="qh">Sign in</h1><p class="ql" id="ql" role="status">${then ? `Then tap Yes to let ${esc(theTv(tv))} in.` : ""}</p>
          <label for="nm">Name</label><input class="qfield" id="nm" autocomplete="username" autocapitalize="none" spellcheck="false" value="${esc(name0)}">
          <label for="pw">Password, if you have one</label><span class="qpass"><input class="qfield" id="pw" type="password" autocomplete="current-password"><button type="button" id="show" aria-pressed="false">Show</button></span>
          <div class="qbtns"><button class="qbtn main" type="submit" id="go">Sign in</button>${!wide && !then ? '<button type="button" class="qbtn" id="useCode">Use a code instead</button>' : ""}${people ? `<button type="button" class="qbtn" id="toWho">Back to Who's watching</button>` : ""}</div>
        </form>${wide ? `<section class="cam" id="code">${B.spinner()}</section>` : ""}</main>`, { page: PLUM });
      const nm = $("#nm"), pw = $("#pw");
      (name0 ? pw : nm).focus();
      $("#show").onclick = (e) => {
        const on = pw.type === "password";
        pw.type = on ? "text" : "password";
        e.currentTarget.textContent = on ? "Hide" : "Show";
        e.currentTarget.setAttribute("aria-pressed", on);
        pw.focus();
      };
      if ($("#useCode")) $("#useCode").onclick = codePage;
      if ($("#toWho")) $("#toWho").onclick = () => B.go("#/who");
      const say = (title, line) => { $("#qh").textContent = title; $("#ql").textContent = line; };
      $("#f").onsubmit = async (e) => {
        e.preventDefault();
        const name = nm.value.trim(), go = $("#go");
        if (!name) { say("What's your name?", "The one Ben set up for you."); nm.focus(); return; }
        go.disabled = true; go.textContent = "Signing in";
        const device = B.newDevice();
        try {
          finish(await B.call("POST", "api/web/login", { username: name, password: pw.value, device }, { device }), device);
        } catch (err) {
          if (!go.isConnected) return;
          go.disabled = false; go.textContent = "Try again";
          const p = B.signInProblem(err, name);
          say(p.title, p.line);
          (p.kind === "wrong" ? pw : p.kind === "name" ? nm : go).focus();
        }
      };
      if (wide) waitForPhone();
    };
    const codePage = () => {
      gen++;
      shell("signin", `<main><h1>Sign in with a code</h1><p class="ql">On a TV or phone that's already in, open your picture, then Sign in a phone or TV, and type this there.</p>
        <div id="code">${B.spinner()}</div><div class="qbtns"><button type="button" class="qbtn" id="useForm">Type it in instead</button></div></main>`, { page: PLUM });
      $("#useForm").onclick = form;
      $("#useForm").focus();
      waitForPhone();
    };
    const waitForPhone = async () => {
      const my = ++gen, device = B.newDevice(), box = $("#code");
      const stop = () => my !== gen || !box.isConnected;
      try {
        const s = await B.call("POST", "api/web/qc/start", {}, { device });
        if (stop()) return;
        const code = String(s.code || ""), shown = `<b class="num">${esc(spaced(code))}</b>`;
        box.innerHTML = wide
          ? `${B.qr(`${here()}#/letin?code=${enc(code)}&tv=computer`)}<h2>Or use your phone</h2><p class="ql">Point its camera at the square and tap Yes. Or type ${shown} in Sign in a TV or phone.</p>`
          : `<p class="big">${shown}</p>`;
        const tick = async () => {
          if (stop()) return;
          try {
            const c = await B.call("POST", "api/web/qc/check", { secret: s.secret }, { device });
            if (c.ok) return finish(await B.call("POST", "api/web/qc/finish", { secret: s.secret }, { device }), device);
            // the code ran out: get a fresh one
            if (c.gone) return waitForPhone();
          } catch (err) { /* asked again in a moment */ }
          setTimeout(tick, 2500);
        };
        setTimeout(tick, 2500);
      } catch (err) {
        if (stop()) return;
        const off = /turned off/i.test(err.message);
        box.innerHTML = `<p class="ql">${off ? "Signing in with a phone is switched off on Tower. Type it in instead." : "No code right now."}</p>${off ? "" : '<button type="button" class="qbtn" id="again">Try again</button>'}`;
        if ($("#again")) $("#again").onclick = () => { box.innerHTML = B.spinner(); waitForPhone(); };
      }
    };
    const finish = (s, device) => {
      gen++;
      const p = { id: s.id, name: s.name, token: s.token, admin: !!s.admin, kids: !!s.kids, image: s.image || null, device };
      const old = B.profiles().find((x) => x.id === p.id);
      if (old && old.token !== p.token) {
        // Signed in again: the old sign-in isn't needed any more
        B.call("POST", "api/web/jf/Sessions/Logout", undefined, { profile: old, quiet401: true }).catch(() => {});
      }
      B.addProfile(p);
      if (then) { letAs = p.id; return B.go(then); }
      B.pick(p.id);
      sessionStorage.setItem("benflix.picked", p.id);
      B.doorsGrow = true;
      B.go("#/home");
    };
    form();
  });

  // ---------- letting a TV in ----------
  // What a TV's square opens on a phone. Nothing happens without a Yes: a link someone sends you can't sign them in.
  let letAs = "";
  const theTv = (tv) => (tv ? `the ${tv.replace(/^the /i, "").slice(0, 40)}` : "that TV");
  B.route(/^\/letin/, async () => {
    const code = String(B.q("code") || "").replace(/[^\w-]/g, "").slice(0, 12), tv = B.q("tv") || "";
    const people = B.profiles().filter((p) => !p.kids && !p.expired).sort(byName);
    if (!code) return B.go("#/who");
    if (!people.length) return B.go(`#/signin?then=${enc(location.hash)}`, { replace: true });
    const p = people.find((x) => x.id === letAs) || people.find((x) => x.id === (B.me && B.me.id)) || people.find((x) => x.id === load("benflix.last")) || people[0];
    const done = (title, line) => {
      shell("letin", `<main><h1>${esc(title)}</h1><p class="ql">${esc(line)}</p><div class="qbtns"><button type="button" class="qbtn" id="open">Open Glowfin here</button></div></main>`, { page: VIOLET });
      $("#open").onclick = () => B.go("#/who");
    };
    shell("letin", `<main>${B.picHtml(p, "", 240)}<h1>Let ${esc(theTv(tv))} in as ${esc(p.name)}?</h1><p class="ql" id="ql" role="status">Only tap Yes if you're the one ${/computer/i.test(tv) ? "using" : "standing in front of"} it.</p>
      <div class="qbtns"><button type="button" class="qbtn main" id="yes">Yes, let it in</button><button type="button" class="qbtn" id="no">No</button><button type="button" class="linkbtn" id="other">Not ${esc(p.name)}? Pick someone else</button></div></main>`, { page: VIOLET });
    $("#no").onclick = () => done("OK, it stays out", "Nobody was signed in. You can close this page.");
    $("#yes").onclick = async (e) => {
      // (a phone that Kids used last asks for the parent PIN first)
      if (await B.leavingKids(p) === false) return;
      const b = e.target; b.disabled = true; b.textContent = "One moment";
      try {
        await B.call("POST", `api/web/jf/QuickConnect/Authorize?code=${enc(code)}&userId=${enc(p.id)}`, undefined, { profile: p, quiet401: true });
        done("You're in", `Look at ${theTv(tv)}. You can close this page.`);
      } catch (err) {
        if (err.status === 401) { B.saveProfiles(B.profiles().map((x) => (x.id === p.id ? Object.assign(x, { expired: true }) : x))); return B.go(`#/signin?name=${enc(p.name)}&then=${enc(location.hash)}`); }
        if (!b.isConnected) return;
        b.disabled = false; b.textContent = "Try again";
        $("#ql").textContent = err.status === 404 ? "That square is too old. Point your camera at the one on the screen now." : err.message;
      }
    };
    $("#other").onclick = () => {
      const el = shell("who letwho", `<main><h1>Who are you?</h1><div class="people">${people.map((x) => face(x)).join("")}<button type="button" class="person" id="addSomeone"><span class="pic plus">${I("plus")}</span><span class="nm">Someone else</span></button></div></main>`, { page: VIOLET });
      $(".people", el).onclick = (e) => {
        const t = e.target.closest(".person"); if (!t) return;
        if (t.id === "addSomeone") return B.go(`#/signin?then=${enc(location.hash)}`);
        letAs = t.dataset.id; B.render();
      };
    };
  });
})();
