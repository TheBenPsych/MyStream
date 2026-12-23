/* Benflix web: the startup intro, signing in, Who's watching, Home with the four doors and the
   profile menu. Follows the approved redesign (setup screens, intro, Home, menu). */
"use strict";

// ---------- intro: logo fades in, holds, then glides up into Who's watching ----------
B.intro = () => new Promise((done) => {
  const lite = matchMedia("(prefers-reduced-motion: reduce)").matches;
  const el = document.createElement("div");
  el.id = "intro";
  el.innerHTML = B.logo();
  document.body.appendChild(el);
  requestAnimationFrame(() => el.classList.add("on"));
  // Calm startup (Ben 2026-12-02, batch 3b G5): the calm logo fades in once on black, then goes straight to
  // Who's watching (no glide)
  const calm = document.documentElement.classList.contains("calm");
  setTimeout(() => {
    if (!lite && !calm) el.classList.add("glide");
    setTimeout(() => { el.classList.add("done"); done(); setTimeout(() => el.remove(), 300); }, lite || calm ? 250 : 750);
  }, 700);
});

// ---------- Who's watching ----------
// Redesign 2 (su-family): the night sea behind, the grown-ups as big round pictures in one row,
// and Kids profiles a little smaller at the end with the names lined up.
B.route(/^\/who$/, async () => {
  // Issue hunt 2026-12-07 (R6): the time spent here choosing (and typing a PIN) isn't part of how long Glowfin took to open
  if (!B.openSent && !B.whoAt) B.whoAt = performance.now();
  // Switching profile stops the last person's music and forgets their hearts
  if (B.music) { B.music.stop(); B.music.liked.clear(); }
  B.me = null;
  const list = B.profiles();
  if (!list.length) return B.go("#/signin");
  const last = load("benflix.last");
  const order = list.slice().sort((a, b) => (!!a.kids - !!b.kids) || a.name.localeCompare(b.name));
  B.page().innerHTML = `<div class="who fade-in">
    ${B.nightSea()}
    ${B.logo()}
    <h1>Who's watching?</h1>
    <div class="people">${order.map((p) => `<button class="person${p.kids ? " small" : ""}" data-id="${esc(p.id)}">${B.picHtml(p, "", 260)}<span>${esc(p.name)}</span>${p.expired ? '<span class="gone">Sign in again</span>' : ""}</button>`).join("")}</div>
    <p class="hint">Change your picture any time in Settings › You</p>
    <div class="add"><button class="linkbtn" id="addSomeone">Add someone</button></div>
  </div>`;
  const focus = $(`.person[data-id="${CSS.escape(last || "")}"]`) || $(".person");
  if (focus) focus.focus();
  $(".people").onclick = (e) => {
    const b = e.target.closest(".person"); if (!b) return;
    const p = B.profiles().find((x) => x.id === b.dataset.id);
    if (!p) return;
    if (p.expired) return B.go(`#/signin?name=${enc(p.name)}`);
    const open = async () => {
      if (await B.leavingKids(p) === false) return;
      B.pick(p.id);
      sessionStorage.setItem("benflix.picked", p.id);
      B.doorsGrow = true;
      B.go("#/home");
    };
    open();
  };
  $("#addSomeone").onclick = () => B.go("#/signin");
  B.freshPics(list);
});

// ---------- leaving Kids ----------
// Full check 1C (Ben 2026-12-21): going from Kids to a grown-up asks for the parent PIN, when one was set in the app
// (Settings on a TV or phone). Whoever watched last is kept on this computer, so closing the browser or loading the
// page again doesn't get around it. Tower checks the PIN. Resolves false to stay on Who's watching.
B.leavingKids = async (to) => {
  const last = B.profiles().find((x) => x.id === load("benflix.last"));
  if (!last || !last.kids || to.kids) return true;
  const people = B.profiles().filter((x) => !x.kids && !x.expired).map((x) => ({ id: x.id, token: x.token, device: x.device }));
  const check = (pin) => B.call("POST", "api/web/pin", { people, pin }, { quiet401: true });
  try {
    if (!(await check("")).set) return true;
  } catch (err) {
    // A Tower that hasn't updated itself yet doesn't know this question: nobody gets locked out
    if (err.status === 401 || err.status === 404) return true;
    B.toast(err.message);
    return false;
  }
  return B.askPin("Leaving Kids", "Ask a grown-up to enter the parent PIN", check, () => {
    B.pick(last.id);
    sessionStorage.setItem("benflix.picked", last.id);
    B.go("#/home");
  });
};
// Number keys plus the TV remote's arrows, because a PIN made on a TV can have arrows in it (same as the phone app).
// [check] gets the PIN and answers {ok}. Resolves true when it's right, false when closed.
B.askPin = (title, line, check, onStay) => new Promise((done) => {
  B.closeAll();
  B.shade(() => done(false));
  const m = document.createElement("div");
  m.className = "modal pinpad";
  m.setAttribute("role", "dialog");
  m.setAttribute("aria-label", title);
  const key = (k, words, label) => `<button type="button" class="btn" data-k="${k}"${label ? ` aria-label="${label}"` : ""}>${words}</button>`;
  m.innerHTML = `<h3>${esc(title)}</h3><p>${esc(line)}</p><div class="dots" aria-live="polite"></div>
    <div class="keys">${["1", "2", "3", "4", "5", "6", "7", "8", "9"].map((k) => key(k, k)).join("")}${key("DEL", "Delete")}${key("0", "0")}<button type="button" class="btn white" data-k="OK">OK</button></div>
    <div class="arrows">${key("L", I("left"), "Left")}${key("U", I("up"), "Up")}${key("R", I("right"), "Right")}${key("D", I("down"), "Down")}</div>
    <button type="button" class="btn stay" data-k="STAY">Stay in Kids</button>`;
  let pin = "", busy = false;
  const dots = $(".dots", m);
  const show = (words) => { dots.textContent = words || (pin ? "\u25CF".repeat(pin.length) : "\u00A0"); };
  const press = async (k) => {
    if (busy) return;
    if (k === "STAY") { B.closeAll(); done(false); onStay(); return; }
    if (k === "DEL") { pin = pin.slice(0, -1); return show(); }
    if (k !== "OK") { if (pin.length < 12) pin += k; return show(); }
    if (!pin) return;
    busy = true; show("Checking\u2026");
    let r = null, words = "Wrong PIN. Try again.";
    try { r = await check(pin); } catch (err) { words = err.message; }
    busy = false; pin = "";
    if (!m.isConnected) return;
    if (r && r.ok) { B.closeAll(); done(true); return; }
    show(words);
  };
  m.onclick = (e) => { const b = e.target.closest("[data-k]"); if (b) press(b.dataset.k); };
  m.onkeydown = (e) => {
    if (/^[0-9]$/.test(e.key)) press(e.key);
    else if (e.key === "Backspace") { e.preventDefault(); press("DEL"); }
  };
  show();
  document.body.appendChild(m);
  $("button", m).focus();
});

// Ben 2026-11-18: the still "night sea" behind Who's watching and sign-in (same as the TV and phone app).
// Night sky + faint stars, violet glow on the horizon, calm water, and the Glowfin fin with its mirror
// image in the water. No animations and no lines on the water (Ben). Nothing to load from the Tower.
B.nightSea = () => {
  // The fin on the horizon (y 64 in this drawing) is the logo's own picture, so the two always match
  const fin = `<image href="web/img/glowfin-mark.svg" x="18" y="8.5" width="59" height="59" clip-path="url(#nsC)"/>`;
  return `<div class="nsea" aria-hidden="true"><div class="sky"></div><div class="haze"></div>
    <div class="water"><div class="pool"></div><div class="line"></div></div>
    <svg class="far" viewBox="8 8 80 104"><defs>
      <clipPath id="nsC"><rect x="0" y="0" width="100" height="64"/></clipPath>
      <linearGradient id="nsF" gradientUnits="userSpaceOnUse" x1="0" y1="64" x2="0" y2="108"><stop offset="0" stop-color="#fff" stop-opacity=".75"/><stop offset=".45" stop-color="#fff" stop-opacity=".3"/><stop offset="1" stop-color="#fff" stop-opacity="0"/></linearGradient>
      <mask id="nsM" maskUnits="userSpaceOnUse" x="0" y="64" width="100" height="50"><rect x="0" y="64" width="100" height="50" fill="url(#nsF)"/></mask>
      <radialGradient id="nsR"><stop offset="0" stop-color="#1fa8e6" stop-opacity=".45"/><stop offset="1" stop-color="#1fa8e6" stop-opacity="0"/></radialGradient></defs>
      <ellipse cx="50" cy="64" rx="48" ry="9" fill="url(#nsR)"/>
      <g mask="url(#nsM)"><g transform="matrix(1 0 0 -0.85 0 118.4)">${fin}</g></g>
      ${fin}</svg></div>`;
};

// ---------- sign in ----------
// Redesign 2 (su-s-quick): on a wide screen the left half is "Sign in with your phone" (a Quick Connect
// code and the steps) and the right half is "Or type it in". Narrow screens get just the form, with a
// line about signing in with a code. When it doesn't work, plain words and one button.
B.signInProblem = (err, name) => {
  const st = err && err.status, msg = String((err && err.message) || "");
  const who = String(name || "").trim();
  if (st === 0 || /couldn't reach|is it on/i.test(msg)) return { kind: "reach", title: "Tower is restarting or offline", line: "If it's restarting, it's back in a few minutes. Try again then.", button: "Try again" };
  if (st === 403 || /too many|limit how many devices/i.test(msg)) {
    const whose = who ? `${who}'s account` : "This account";
    return { kind: "many", title: "On too many TVs", line: `${whose} is on too many TVs. Sign out on one${/^ben$/i.test(who) ? "" : ", or ask Ben"}.`, button: "OK" };
  }
  if (st === 401 || /accept that name and password|wrong password/i.test(msg)) return { kind: "wrong", title: "Wrong password", line: "Check the name and password and try again. Capital letters count.", button: "Type it again" };
  if (st === 400 && /name/i.test(msg)) return { kind: "wrong", title: "Type your name first", line: "Your name is the one you use for Glowfin on the TV.", button: "OK" };
  return { kind: "other", title: "That didn't work", line: msg || "Something went wrong signing in. Try again in a minute.", button: "Try again" };
};
B.route(/^\/signin/, async () => {
  if (!B.openSent && !B.whoAt) B.whoAt = performance.now();
  B.me = null;
  const name0 = B.q("name") || "";
  const back = B.profiles().length ? `<button class="linkbtn" id="toWho">Back to Who's watching</button>` : "";
  const wide = () => matchMedia("(min-width: 820px)").matches;
  let gen = 0, codeOnPhone = false; // gen: each new code wait gets a number, so old waits stop
  const draw = () => {
    gen++;
    const form = `<form id="f" class="half type">
        <h2>${wide() ? "Or type it in" : "Sign in to Glowfin"}</h2>
        <label>Name<input class="field" id="nm" autocomplete="username" value="${esc(name0)}"></label>
        <label>Password<input class="field" id="pw" type="password" autocomplete="current-password" placeholder="Leave it empty if you don't have one"></label>
        <div id="prob"></div>
        <div class="btns"><button class="btn white" type="submit" id="go">Sign in</button></div>
        ${wide() ? "" : `<p class="dim small">Already signed in on a TV or phone? <button class="linkbtn" type="button" id="useCode">Sign in with a code instead</button></p>`}
      </form>`;
    const phone = `<div class="half phone">
        <h2>Sign in with your phone</h2>
        <p>On your phone, open Glowfin, then My Glowfin › Quick Connect, and type this code:</p>
        <div id="code">${B.spinner()}</div>
        <div id="qcProb"></div>
        ${wide() ? "" : `<button class="btn" type="button" id="useForm">Type it in instead</button>`}
      </div>`;
    const inner = wide() ? `${phone}<div class="divider"></div>${form}` : (codeOnPhone ? phone : form);
    B.page().innerHTML = `<div class="signin">${B.nightSea()}<div class="card ${wide() ? "two" : ""} fade-in">${B.logo()}<div class="halves">${inner}</div><div style="margin-top:22px">${back}</div></div></div>`;
    const w = $("#toWho"); if (w) w.onclick = () => { gen++; B.go("#/who"); };
    const uc = $("#useCode"); if (uc) uc.onclick = () => { codeOnPhone = true; draw(); };
    const uf = $("#useForm"); if (uf) uf.onclick = () => { codeOnPhone = false; draw(); };
    if ($("#f")) wireForm();
    if ($("#code")) quickConnect();
  };
  const showProblem = (box, p, onButton) => {
    box.innerHTML = `<div class="problem"><b>${esc(p.title)}</b><p>${esc(p.line)}</p><button class="btn white" type="button">${esc(p.button)}</button></div>`;
    const b = box.querySelector("button"); b.focus();
    b.onclick = () => { box.innerHTML = ""; onButton(); };
  };
  const wireForm = () => {
    const nm = $("#nm"), pw = $("#pw");
    (name0 ? pw : nm).focus();
    $("#f").onsubmit = async (e) => {
      e.preventDefault();
      const name = nm.value.trim();
      if (!name) { nm.classList.add("bad"); nm.focus(); return; }
      const go = $("#go"); go.disabled = true; go.textContent = "Signing in…"; $("#prob").innerHTML = "";
      const device = B.newDevice();
      try {
        const s = await B.call("POST", "api/web/login", { username: name, password: pw.value, device }, { device });
        finish(s, device);
      } catch (err) {
        go.disabled = false; go.textContent = "Sign in";
        const p = B.signInProblem(err, name);
        if (p.kind === "wrong") pw.classList.add("bad");
        showProblem($("#prob"), p, () => {
          pw.classList.remove("bad");
          if (p.kind === "wrong") { pw.value = ""; pw.focus(); }
          else if (p.kind === "reach" || p.kind === "other") $("#f").requestSubmit();
          else nm.focus();
        });
      }
    };
    nm.oninput = () => nm.classList.remove("bad");
  };
  const quickConnect = async () => {
    const my = ++gen, device = B.newDevice();
    const stop = () => my !== gen || !$("#code") || !location.hash.startsWith("#/signin");
    try {
      const s = await B.call("POST", "api/web/qc/start", {}, { device });
      if (stop()) return;
      $("#code").innerHTML = `<div class="code">${String(s.code || "").split("").map((c) => `<b>${esc(c)}</b>`).join("")}</div><p class="dim">Waiting for your phone…</p>`;
      const tick = async () => {
        if (stop()) return;
        try {
          const c = await B.call("POST", "api/web/qc/check", { secret: s.secret }, { device });
          if (c.ok) return finish(await B.call("POST", "api/web/qc/finish", { secret: s.secret }, { device }), device);
          // the code ran out: get a fresh one
          if (c.gone) return quickConnect();
        } catch (err) {}
        setTimeout(tick, 3000);
      };
      setTimeout(tick, 3000);
    } catch (err) {
      if (stop()) return;
      $("#code").innerHTML = "";
      const p = B.signInProblem(err, "");
      showProblem($("#qcProb"), Object.assign({}, p, { title: /turned off/i.test(err.message) ? "Quick Connect is off" : "No code right now", line: /turned off/i.test(err.message) ? err.message : p.line, button: "Try again" }), () => { $("#code").innerHTML = B.spinner(); quickConnect(); });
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
    B.pick(p.id);
    sessionStorage.setItem("benflix.picked", p.id);
    B.doorsGrow = true;
    B.go("#/home");
  };
  draw();
});

// ---------- Home ----------
// Grown-ups get the Glowfin Home (ui-6): the top area and rows (no news row, Ben 2026-11-18).
// Kids (Ben's pick K1, ui-17): "Hi there! What do you want to watch?" (no names: Kids is shared), three big round
// buttons (Movies lilac, Shows sky blue, Games mint), then Picked for you and Keep watching. Easy mode is gone.
B.route(/^\/home$/, async (m, nav) => {
  // Someone has the Lobby open: a tap on the shoulder to join (lobby.js)
  if (B.lobby) B.lobby.homeNudge(nav);
  const grow = B.doorsGrow; B.doorsGrow = false;
  if (!B.me.kids) {
    B.page().innerHTML = B.top("") + `<div class="home ghome"><p class="tline" id="tline" aria-live="polite"></p>${B.doorTop(true)}<div class="rows" id="rows">${B.spinner("rows")}</div></div>`;
    B.wireTop();
    B.loadHomeRows(nav);
    return;
  }
  const btn = (k) => { const d = DOORS[k]; return d ? `<a class="kbtn" data-door="${k}" href="#/${k}">${B.glowIcon ? B.glowIcon(k) : I(d.icon)}<span>${esc(d.name)}</span></a>` : ""; };
  B.page().innerHTML = B.top("") + `<div class="home fam kidsh">
    <div class="greet">Hi there!<small class="kq">What do you want to watch?</small></div>
    <div class="kbtns">${["movies", "shows", "games"].map(btn).join("")}</div>
    <div id="famrow">${B.spinner()}</div>
  </div>`;
  B.wireTop();
  // When Glowfin opens, the rail's icons light up one after another
  if (grow && B.railLightUp) setTimeout(() => B.railLightUp(), 60);
  const f = $(".kbtns .kbtn"); if (f) f.focus({ preventScroll: true });
  B.loadFamilyRow(nav, true);
});

// New UI 2 (Ben 2026-12-21, "Home about tonight"): Home's one first row, the same as the TV app (ui/door/Tonight.kt):
// what you're watching, what arrived today and what's coming up, each part under its own name, then the rest of what
// you're watching. Gives { items, parts: [{ name, at }], notes: { id: words }, line }.
B.tonight = ({ partWay, nextUp, newest, asked, soon }) => {
  const idOf = (it) => it.SeriesId || it.Id;
  const dayOf = (d) => { const x = new Date(d); return new Date(x.getFullYear(), x.getMonth(), x.getDate()).getTime(); };
  const today = dayOf(Date.now());
  const daysTo = (d) => Math.round((dayOf(d) - today) / 86400000);
  const added = (it) => (it.DateCreated ? daysTo(it.DateCreated) : -999);
  const once = (list) => { const seen = new Set(); return list.filter((it) => !seen.has(idOf(it)) && seen.add(idOf(it))); };
  const resuming = once(partWay), on = new Set(resuming.map(idOf));
  const next = once(nextUp).filter((it) => !on.has(idOf(it)));
  const freshEps = next.filter((it) => added(it) === 0), later = next.filter((it) => added(it) !== 0);
  const first = resuming.slice(0, 4);
  first.push(...later.slice(0, 7 - first.length));
  first.push(...resuming.slice(4, 4 + 7 - first.length));
  next.forEach((it) => on.add(idOf(it)));
  const titles = newest.filter((it) => !on.has(idOf(it)) && !(it.UserData || {}).Played);
  const todays = titles.filter((it) => added(it) === 0);
  const isAsked = (it) => asked.includes(it.Id);
  const arrivedToday = todays.filter(isAsked).concat(freshEps, todays.filter((it) => !isAsked(it))).slice(0, 10);
  const arrived = arrivedToday.length ? arrivedToday : titles.filter((it) => added(it) > -7).slice(0, 10);
  const placed = new Set(first.concat(arrived).map(idOf));
  const rest = resuming.concat(next).filter((it) => !placed.has(idOf(it)));
  const coming = soon.filter((x) => !on.has(x.item.Id) && !placed.has(x.item.Id));
  const items = [], parts = [], notes = {};
  const part = (name, list) => { if (list.length) { parts.push({ name, at: items.length }); items.push(...list); } };
  part("Keep watching", first);
  part(arrivedToday.length ? "Arrived today" : "Arrived this week", arrived);
  part("Coming up", coming.map((x) => x.item));
  part("More you're watching", rest);
  arrived.forEach((it) => {
    notes[it.Id] = isAsked(it) ? "You asked for this" : it.Type === "Episode" ? `New episode \u00B7 S${it.ParentIndexNumber || 1} \u00B7 E${it.IndexNumber || 1}` : it.Type === "Series" ? "New show" : "New movie";
  });
  const when = (at) => {
    const n = daysTo(at * 1000), d = new Date(at * 1000);
    return n <= 0 ? "Today" : n === 1 ? "Tomorrow" : d.toLocaleDateString("en-US", n < 7 ? { weekday: "long" } : { month: "long", day: "numeric" });
  };
  coming.forEach((x) => { notes[x.item.Id] = `${when(x.at)} \u00B7 S${x.season} \u00B7 E${x.episode}`; });
  const words = ["none", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten"];
  const num = (n) => words[n] || String(n), big = (t) => t[0].toUpperCase() + t.slice(1);
  const n = arrivedToday.length, m = coming.length;
  const fresh = n ? `${big(num(n))} new thing${n === 1 ? "" : "s"} today` : "Nothing new today";
  return { items, parts, notes, line: m ? `${fresh}, ${num(m)} on the way.` : n ? `${fresh}.` : "" };
};

// The names of the row's parts: each stands over its part's first card and waits at the left while its part goes by
B.placeParts = (sec) => {
  const strip = $(".strip", sec), names = sec.querySelectorAll(".pnames > span");
  if (!strip || !names.length) return;
  const cards = strip.querySelectorAll(".poster"), left0 = strip.getBoundingClientRect().left;
  const x0 = cards[0].getBoundingClientRect().left + strip.scrollLeft - left0; // the row's own left line
  const at = [...names].map((n) => { const c = cards[+n.dataset.at]; return c ? c.getBoundingClientRect().left - left0 : 1e5; });
  names.forEach((n, i) => {
    let x = Math.max(at[i], x0);
    if (i + 1 < at.length) x = Math.min(x, at[i + 1] - n.offsetWidth - 24);
    n.style.transform = `translateX(${Math.round(x - x0)}px)`;
    n.style.opacity = x < x0 - 8 ? Math.max(0, 1 - (x0 - x) / 60) : 1;
  });
};
document.addEventListener("scroll", (e) => {
  const sec = e.target.classList && e.target.classList.contains("strip") ? e.target.closest(".hasparts") : null;
  if (sec) B.placeParts(sec);
}, true);
window.addEventListener("resize", () => document.querySelectorAll(".hasparts").forEach(B.placeParts));

// The next episode on its way of each show you've started or hearted. Tower asks Sonarr (or Harbor); a Tower that
// hasn't updated itself yet, or that can't be reached, just means there is no Coming up this time.
const comingUp = async (get, F) => {
  const r = await B.call("GET", "api/home/soon").catch(() => null);
  const shows = ((r && r.shows) || []).filter((x) => x.id);
  if (!shows.length) return [];
  const items = await get(`/Items?userId=${B.uid()}&Ids=${shows.map((x) => x.id).join(",")}&Fields=${F}`);
  return shows.map((x) => Object.assign({ item: items.find((it) => it.Id === x.id) }, x)).filter((x) => x.item);
};
// What you asked for in Requests that is here now
const askedHere = async () => {
  const me = B.seerr && B.seerrMe ? await B.seerrMe().catch(() => null) : null;
  if (!me || !me.active || !me.userFound) return [];
  const list = await B.seerr(`/request?take=20&skip=0&sort=added&requestedBy=${me.jellyseerrUserId}`).catch(() => null);
  return ((list && list.results) || []).map((r) => r.media && r.media.jellyfinMediaId).filter(Boolean);
};

// Glowfin Home rows: the row about tonight, the holiday row, My List, Top 10 this week and Because you watched. The
// rows people rarely open stand as one line at the bottom, and aren't even asked for until that line brings them back.
B.loadHomeRows = async (nav) => {
  // Back from the player: Keep watching waits for the spot you stopped at (a few seconds at most)
  if (B.savingSpot) await B.savingSpot;
  if (!B.alive(nav)) return;
  const u = B.uid(), F = B.ROW_FIELDS;
  // Speed batch 1 (A3 + W3): slim rows, and Jellyfin isn't asked to count every match (no row shows a total)
  const get = (path) => B.get(path + (path.includes("?") ? "&" : "?") + "EnableTotalRecordCount=false").then((r) => B.keep(r.Items || [])).catch(() => []);
  const foldKey = "gf-unfold-" + u;
  let unfolded = false;
  try { unfolded = localStorage.getItem(foldKey) === "1"; } catch (e) { /* stays folded */ }
  // Speed check 2026-11-24: the first row draws as soon as it's ready, and the slower rows join below it when they
  // arrive, so Home never waits for its slowest row. Everything is asked for at the same time.
  // Ben 2026-12-02: the holiday row (Christmas all of December) goes right under the first row when it's ready
  const holiday = B.holidayRow ? B.holidayRow("all").catch(() => "") : Promise.resolve("");
  const byDate = (a, b) => String(b.DateCreated || "").localeCompare(String(a.DateCreated || ""));
  const mine = (type) => get(`/Items?userId=${u}&IncludeItemTypes=${type}&Recursive=true&Filters=IsFavorite&SortBy=DateCreated&SortOrder=Descending&Limit=20&Fields=${F}`);
  const later = Promise.all([
    Promise.all([mine("Movie"), mine("Series")]).then(([a, b]) => a.concat(b).sort(byDate).slice(0, 20)),
    B.trending ? B.trending("Movie").catch(() => []) : [],
    B.trending ? B.trending("Series").catch(() => []) : [],
    get(`/Items?userId=${u}&IncludeItemTypes=Movie&Recursive=true&Filters=IsPlayed&SortBy=DatePlayed&SortOrder=Descending&Limit=1&Fields=${F}`)
      .then(async (played) => ({ played: played[0], because: played[0] ? await get(`/Items/${played[0].Id}/Similar?userId=${u}&Limit=20&Fields=${F}`) : [] })),
  ]);
  // The folded rows, as [name, cards], in the TV app's order
  const newest = Promise.all([
    get(`/Items?userId=${u}&IncludeItemTypes=Movie&Recursive=true&SortBy=DateCreated&SortOrder=Descending&Limit=20&Fields=${F}`),
    get(`/Items?userId=${u}&IncludeItemTypes=Series&Recursive=true&SortBy=DateCreated&SortOrder=Descending&Limit=20&Fields=${F}`),
  ]).then(([m, s]) => m.concat(s).sort(byDate).slice(0, 20));
  const foldedRows = async () => {
    const [fresh, released, missing, airing, again] = await Promise.all([
      newest,
      B.justReleased ? B.justReleased({ movies: true, shows: true }).catch(() => []) : [],
      B.trendingMissing ? B.trendingMissing().catch(() => []) : [],
      B.libs("shows").then((libs) => Promise.all(libs.filter(B.isAnimeLib).map((l) => get(`/Items?userId=${u}&ParentId=${l.Id}&IncludeItemTypes=Series&Recursive=true&SeriesStatus=Continuing&SortBy=DateLastContentAdded&SortOrder=Descending&Limit=20&ImageTypes=Primary&Fields=${F}`)))).then((x) => x.flat()).catch(() => []),
      get(`/Items?userId=${u}&IncludeItemTypes=Movie,Series&Recursive=true&Filters=IsPlayed&MinCommunityRating=7&SortBy=Random&Limit=20&ImageTypes=Primary&Fields=${F}`),
    ]);
    return [
      B.row("Recently added", fresh.map((it) => B.posterCard(it, { markNew: true }))),
      B.row("Just released", released),
      B.row("Trending, not on Glowfin", missing.map(({ r, kind }) => (B.askCard ? B.askCard(Object.assign({ mediaType: kind === "movies" ? "movie" : "tv" }, r)) : ""))),
      B.row("Anime airing this season", airing.slice(0, 20).map((it) => B.posterCard(it))),
      B.row("Watch it again", again.map((it) => B.posterCard(it))),
    ].join("");
  };
  const foldLine = (open) => `<button type="button" class="foldline" id="foldline" aria-expanded="${open}"><b>${open ? "Fold these rows away" : "5 rows you rarely open"}</b>
    <span>Recently added, Just released, Trending, Anime airing this season and Watch it again${open ? " go back into one line." : ". Press to bring them back."}</span></button>`;
  // Glowfin Finish (B4): wide cards with the show's wallpaper
  const card = (it, note) => (it.Type === "Episode"
    ? B.keepCard(Object.assign({}, it, { Name: it.SeriesName, EpisodeName: it.Name }), { href: B.hrefOf(it), note })
    : B.keepCard(it, { note }));
  const firstRow = (t) => {
    if (!t.items.length) return "";
    const starts = new Set(t.parts.map((p) => p.at));
    const cards = t.items.map((it, i) => { const c = card(it, t.notes[it.Id]); return i && starts.has(i) ? c.replace('class="poster kw', 'class="poster partstart kw') : c; });
    return B.row("Tonight", cards, { id: "tonight" })
      .replace('class="rowx', 'class="hasparts rowx')
      .replace(/<h3>.*?<\/h3>/, `<h3 class="pnames">${t.parts.map((p) => `<span data-at="${p.at}">${esc(p.name)}</span>`).join("")}</h3>`);
  };
  const say = (t) => { const el = $("#tline"); if (el) el.textContent = t.line; };
  // Speed batch 8 (H4): last time's first row (kept on this computer for each profile) shows at once while the
  // fresh one loads, like the TV app's saved Home
  const savedKey = "gf-tonight-" + u;
  let shownHtml = null;
  try {
    const saved = JSON.parse(localStorage.getItem(savedKey) || "null");
    if (saved && Date.now() - saved.t < 86400000 && $("#rows")) {
      [...saved.d.partWay, ...saved.d.nextUp, ...saved.d.newest, ...saved.d.soon.map((x) => x.item)].forEach((it) => { B.items[it.Id] = it; });
      const t = B.tonight(saved.d);
      shownHtml = firstRow(t);
      $("#rows").innerHTML = shownHtml;
      say(t);
      const f0 = $("#rows .poster"); if (f0) { B.placeParts($("#tonight")); f0.focus({ preventScroll: true }); }
    }
    localStorage.removeItem("gf-home-" + u); // the saved copy of the old Home
  } catch (e) { /* a broken saved copy is ignored */ }
  const soonP = comingUp(get, F), askedP = askedHere();
  const quick = (p, ms) => Promise.race([p, new Promise((done) => setTimeout(() => done(null), ms))]);
  const [movies, eps, nextUp, fresh] = await Promise.all([
    get(`/UserItems/Resume?userId=${u}&IncludeItemTypes=Movie&Limit=20&Fields=${F}`),
    get(`/UserItems/Resume?userId=${u}&IncludeItemTypes=Episode&Limit=20&Fields=${F}`).then(B.keepResume),
    get(`/Shows/NextUp?userId=${u}&Limit=24&Fields=${F}&enableResumable=false&enableRewatching=true`).then((l) => B.fixNextUp(l, F)).then(B.keep),
    newest,
  ]);
  const [soon0, asked0] = await Promise.all([quick(soonP, 1200), quick(askedP, 1200)]);
  if (!B.alive(nav) || !$("#rows")) return;
  const partWay = movies.concat(eps).sort((a, b) => String((b.UserData || {}).LastPlayedDate || "").localeCompare(String((a.UserData || {}).LastPlayedDate || "")));
  const rowsEl = $("#rows");
  // Issue hunt 2026-12-07 (R1): the fresh row swaps in quietly over last time's copy: nothing is redrawn when it's
  // the same, and otherwise the card you're on and how far the row is scrolled stay where they were
  const draw = (soon, asked) => {
    const d = { partWay, nextUp, newest: fresh, soon, asked }, t = B.tonight(d), html = firstRow(t);
    try { localStorage.setItem(savedKey, JSON.stringify({ t: Date.now(), d })); } catch (e) { /* full: not kept */ }
    say(t);
    if (html === shownHtml) return t;
    const old = $("#tonight");
    const onEl = rowsEl.contains(document.activeElement) ? document.activeElement : null;
    const onHref = onEl && old && old.contains(onEl) ? onEl.getAttribute("href") : null;
    const moved = !!onEl && onEl !== rowsEl.querySelector(".poster");
    const x = old ? $(".strip", old).scrollLeft : 0;
    if (old) old.outerHTML = html;
    else if (shownHtml === null) rowsEl.innerHTML = html;
    else rowsEl.insertAdjacentHTML("afterbegin", html);
    shownHtml = html;
    const now = $("#tonight");
    if (!now) return t;
    if (x) $(".strip", now).scrollLeft = x;
    B.placeParts(now);
    const back = moved && onHref ? [...now.querySelectorAll("a.poster")].find((a) => a.getAttribute("href") === onHref) : null;
    if (back) back.focus({ preventScroll: true });
    else if (!moved || onHref) $(".poster", now).focus({ preventScroll: true });
    return t;
  };
  const t0 = draw(soon0 || [], asked0 || []);
  // Speed batch 6 (F6): the first Home of this visit says how long the browser took to open, for Server > Health > Speed
  if (!B.openSent) { B.openSent = true; B.call("POST", "api/speed/report", { kind: "open", ms: Math.round(performance.now() - (B.whoAt && B.pickedAt > B.whoAt ? B.pickedAt - B.whoAt : 0)), device: /Mobi/.test(navigator.userAgent) ? "Phone browser" : "Browser" }).catch(() => {}); }
  B.wireDescribe(t0.items[0]);
  B.loadHomeNotices(nav);
  // Tower had to look for a while: what's coming up joins the row once it's known (not while a title is open)
  if (!soon0 || !asked0) Promise.all([soonP, askedP]).then(([soon, asked]) => { if (B.alive(nav) && $("#rows") && !document.body.classList.contains("title-open")) draw(soon, asked); });
  holiday.then((html) => {
    if (!html || !B.alive(nav) || $("#holidayRow")) return;
    const above = $("#tonight");
    if (above) above.insertAdjacentHTML("afterend", html); else rowsEl.insertAdjacentHTML("afterbegin", html);
  });
  const [[list, topM, topS, bec], folded] = await Promise.all([later, unfolded ? foldedRows() : ""]);
  if (!B.alive(nav) || !$("#rows")) return;
  const top = [];
  for (let i = 0; i < 10 && top.length < 10; i++) { if (topM[i]) top.push(topM[i]); if (topS[i]) top.push(topS[i]); }
  rowsEl.insertAdjacentHTML("beforeend", [
    B.row("My List", list.map((it) => B.posterCard(it))),
    B.row("Top 10 this week", B.top10(top.slice(0, 10))),
    bec.played && bec.because.length >= 5 ? B.row(`Because you watched ${bec.played.Name}`, bec.because.map((it) => B.posterCard(it))) : "",
    `<div id="folded">${folded}</div>${foldLine(unfolded)}`,
  ].join(""));
  rowsEl.addEventListener("click", async (e) => {
    const b = e.target.closest("#foldline");
    if (!b || b.disabled) return;
    unfolded = !unfolded;
    try { localStorage.setItem(foldKey, unfolded ? "1" : "0"); } catch (err) { /* only for this visit */ }
    const box = $("#folded");
    if (unfolded) {
      b.disabled = true; $("b", b).textContent = "Bringing them back\u2026";
      const html = await foldedRows();
      if (!box.isConnected) return;
      box.innerHTML = html;
    } else box.innerHTML = "";
    b.outerHTML = foldLine(unfolded);
    // The highlight goes to the first row that came back, or stays on the line
    const to = unfolded ? $(".poster", box) : $("#foldline");
    if (to) { to.focus({ preventScroll: true }); (to.closest(".rowx") || to).scrollIntoView({ block: unfolded ? "start" : "nearest", behavior: "smooth" }); }
  });
  // Nothing in the first row (a brand new profile): the highlight goes to the first row that arrived later
  if (!$("#rows .poster:focus") && !t0.items.length) { const g = $("#rows .poster"); if (g) g.focus({ preventScroll: true }); }
};

// Kids: Picked for you (Ben's picks), then one Keep watching row with names under the pictures
B.loadFamilyRow = async (nav, kids) => {
  const u = B.uid(), F = B.ROW_FIELDS;
  const get = (path) => B.get(path + (path.includes("?") ? "&" : "?") + "EnableTotalRecordCount=false").then((r) => B.keep(r.Items || [])).catch(() => []);
  const [movies, eps, next] = await Promise.all([
    get(`/UserItems/Resume?userId=${u}&IncludeItemTypes=Movie&Limit=12&Fields=${F}`),
    get(`/UserItems/Resume?userId=${u}&IncludeItemTypes=Episode&Limit=12&Fields=${F}`).then(B.keepResume),
    get(`/Shows/NextUp?userId=${u}&Limit=12&Fields=${F}&enableResumable=false&enableRewatching=true`).then((l) => B.fixNextUp(l, F)).then(B.keep),
  ]);
  if (!B.alive(nav)) return;
  const seen = new Set();
  const list = movies.concat(eps, next)
    .sort((a, b) => String((b.UserData || {}).LastPlayedDate || "").localeCompare(String((a.UserData || {}).LastPlayedDate || "")))
    .filter((it) => { const k = it.SeriesId || it.Id; if (seen.has(k)) return false; seen.add(k); return true; })
    .slice(0, 12);
  const card = (it) => (it.Type === "Episode"
    ? B.posterCard(Object.assign({}, it, { Name: it.SeriesName, EpisodeName: it.Name }), { href: B.hrefOf(it), sub: `S${it.ParentIndexNumber} E${it.IndexNumber}`, noTick: true })
    : B.posterCard(it, { progress: true }));
  // Idea Box 25: titles Ben put on the Kids home come first ("Picked for you")
  const picks = kids ? await get(`/Items?userId=${u}&Tags=benflix-kids-pick&IncludeItemTypes=Movie,Series&Recursive=true&SortBy=SortName&Limit=30&Fields=${F}`) : [];
  if (!B.alive(nav)) return;
  const box = $("#famrow");
  if (box) {
    box.innerHTML = (picks.length ? B.row("Picked for you", picks.map((it) => B.posterCard(it))) : "") + (list.length
      ? B.row("Keep watching", list.map(card))
      : `<section class="rowx"><h3>Keep watching</h3><p class="sub">Nothing started yet. Pick Movies or Shows to find something fun!</p></section>`);
  }
};

// Home has no news list any more (Ben 2026-11-18). It still gives a corner card for each request of yours
// that's newly ready (once per browser), and shows messages from Ben (the Needs-you card waits for Got it).
const myReady = async () => {
  if (!B.seerr || !B.seerrMe) return [];
  const me = await B.seerrMe();
  if (!me || !me.active || !me.userFound) return [];
  const list = await B.seerr(`/request?take=20&skip=0&sort=added&requestedBy=${me.jellyseerrUserId}`).catch(() => null);
  const mine = ((list && list.results) || []).filter((r) => r.media && r.media.tmdbId && r.media.status === 5 && r.media.jellyfinMediaId
    && Date.now() - Date.parse(r.media.updatedAt || r.updatedAt || 0) < 3 * 86400000);
  const ready = await Promise.all(mine.slice(0, 12).map(async (r) => {
    const md = r.media;
    const d = await B.cached(`seerr-${r.type}-${md.tmdbId}-home`, 300000, () => B.seerr(`/${r.type}/${md.tmdbId}`)).catch(() => null);
    if (!d) return null;
    const title = d.title || d.name || "";
    const img = B.tmdbImg ? B.tmdbImg(d.posterPath, "w185") : "";
    return { id: `req-${md.jellyfinMediaId}`, name: title, img: B.img(md.jellyfinMediaId, "Primary", { h: 240 }) || img, href: `#/${r.type === "tv" ? "show" : "movie"}/${md.jellyfinMediaId}`, at: r.createdAt };
  }));
  return ready.filter(Boolean).sort((a, b) => String(b.at).localeCompare(String(a.at))).slice(0, 2);
};
B.loadHomeNotices = async (nav) => {
  const [prefs, ready] = await Promise.all([B.prefs().catch(() => null), myReady().catch(() => [])]);
  if (!B.alive(nav) || !$("#rows")) return;
  homeNotices((prefs && prefs.CustomPrefs) || {}, ready);
};

const homeNotices = async (c, ready) => {
  let carded = [];
  try { carded = JSON.parse(localStorage.getItem("benflix.carded") || "[]"); } catch (e) {}
  const fresh = ready.filter((r) => !carded.includes(r.id));
  // The very first time, only remember what's already here (no pile of old cards)
  if (localStorage.getItem("benflix.carded") !== null) fresh.slice().reverse().forEach((r) => B.corner({ id: r.id, title: `${r.name} is ready`, line: "You asked for it", img: r.img }));
  try { localStorage.setItem("benflix.carded", JSON.stringify(carded.concat(fresh.map((r) => r.id)).slice(-60))); } catch (e) {}
  const saved = String(c["benflix.messages"] || "").split("\u001E").map((r) => r.split("\u001F")).filter((f) => f.length >= 3 && f[1] !== "Message from " + B.me.name);
  if (!saved.length) return;
  // Take them off the profile first, so the TV or phone doesn't show the same one again
  await B.savePrefs((p) => {
    p["benflix.messages"] = String(p["benflix.messages"] || "").split("\u001E").filter((r) => !saved.some((f) => r === f.join("\u001F"))).join("\u001E");
  }).catch(() => {});
  for (const f of saved) {
    if (!$("#rows")) return;
    await B.needsYou(f[1] || "Message from Ben", f.slice(2).join("\u001F"), "");
  }
};

// ---------- your page (Me) ----------
// Ben 2026-11-18 (approved profile-page-1): your picture opens a full page like every other menu spot, with
// big tiles for My watching, Settings, Server, Lobby, Help and Report a problem. Requests isn't listed: it has
// its own spot on the rail and in More. [where, icon, name, short line]
B.profileItems = () => [
  ["#/mine", "chart", "My watching", "Your hours, top shows and history"],
  ["#/settings", "gear", "Settings", "Subtitles, sound, theme, text size"],
  B.offline && B.offline.can() ? ["#/downloads", "dl", "Downloads", "Watch on this computer with no connection"] : null,
  B.me && B.me.admin ? ["#/server", "server", "Server", "Who's watching and how Tower is doing"] : null,
  B.lobby && B.lobby.allowed() ? ["#/lobby", "tv", "Lobby: watch together", "Start or join a room"] : null,
  ["#/help", "help", "Help and updates", "Guides and what's new"],
  ["report", "flag", "Report a problem", "Send a note about what went wrong"],
].filter(Boolean);
// Where a Me page tile goes
B.profileGo = (where) => {
  B.closeAll();
  if (where === "signout") return B.signOut();
  if (where === "report") return B.report();
  B.go(where);
};
B.openMenu = async (byKeys) => {
  if (!B.me) return;
  if (B.me.kids) return B.go("#/who");
  B.meByKeys = !!byKeys;
  if (location.hash === "#/me") {
    // Already here: go back to the first tile (My watching)
    const first = byKeys && $(".mepage .me-tile");
    if (first) { B.meByKeys = false; first.focus({ preventScroll: true }); }
    return;
  }
  B.go("#/me");
};
B.route(/^\/me$/, async (m, nav) => {
  if (!B.me) return B.go("#/who");
  if (B.me.kids) return B.go("#/who");
  const items = B.profileItems();
  B.page().innerHTML = B.top("Me", null) + `<div class="wrap mepage">
    <div class="me-hero">${B.picHtml(B.me, "", 220)}<div><h1>${esc(B.me.name)}</h1><div class="me-wt" id="meWt">&nbsp;</div>
      <button type="button" class="btn small" data-go="#/who">${I("swap")} Switch profile</button></div></div>
    <div class="me-tiles">${items.map(([where, icon, label, line]) => `<button type="button" class="me-tile ${where === "#/server" ? "admin" : ""}" data-go="${esc(where)}"><span class="me-ic">${I(icon)}</span><span class="me-tx"><b>${esc(label)}</b><small>${esc(line || "")}</small></span></button>`).join("")}</div>
    <button type="button" class="me-out" data-go="signout">${I("out")}<span>Sign out</span></button>
    ${window.glowfinDesktop ? `<div class="me-app"><span class="dim">Glowfin on this computer</span><button type="button" class="btn small" data-app="fullscreen">Full screen on or off</button><button type="button" class="btn small" data-app="changeServer">Change Tower's address</button><button type="button" class="btn small" data-app="quit">Close Glowfin</button></div>` : ""}
  </div>`;
  B.wireTop();
  const page = $(".mepage");
  page.addEventListener("click", (e) => {
    // The Glowfin app for computers (Linux, Steam Deck, Windows): its own window buttons, reachable by controller
    const app = e.target.closest("[data-app]");
    if (app && window.glowfinDesktop && window.glowfinDesktop[app.dataset.app]) { window.glowfinDesktop[app.dataset.app](); return; }
    const b = e.target.closest("[data-go]"); if (!b) return;
    B.profileGo(b.dataset.go);
  });
  if (B.meByKeys) { B.meByKeys = false; const first = $(".me-tile", page); if (first) first.focus({ preventScroll: true }); }
  // The month in one line (Idea Box 31), the same numbers My watching shows
  B.watched("month").then((w) => {
    const el = $("#meWt"); if (!el || !B.alive(nav)) return;
    const n = (x, word) => (x.n ? `${x.n} ${word}${x.n === 1 ? "" : "s"}` : "");
    el.textContent = w.secs < 60 ? "Nothing watched yet this month" : ["This month: " + B.hm(w.secs), n(w.films, "movie"), n(w.episodes, "episode")].filter(Boolean).join(" · ");
  }).catch(() => {});
});

B.signOut = async () => {
  if (!(await B.ask(`Sign ${B.me.name} out of Glowfin in this browser?`, "Your lists and settings stay safe on Tower. Sign back in any time.", "Sign out"))) return;
  const me = B.me;
  try { await B.jf("POST", "/Sessions/Logout", undefined, { quiet401: true }); } catch (e) {}
  B.forget(me.id);
  B.me = null;
  sessionStorage.removeItem("benflix.picked");
  B.go("#/who");
};

// Report a problem: pick what's wrong; it lands on the Server page's Fix list.
// Report this page (Ben 2026-12-18, R2 R3 R4): opened from anywhere (the Report flag by the clock, Shift+R, the Me
// page), it takes the picture first, before its own panel covers the page, and says where you were: the page,
// tab and the cover under the mouse or keys. After Send you're straight back on the page, to report the next one.
const PAGE_KINDS = ["Looks wrong", "A button does nothing", "Wrong name, picture or info", "Slow to move", "Won't play", "Something else"];
const PLAY_KINDS = ["No sound", "Keeps stopping to load", "Subtitles are wrong", "Will not play", "Something else"];
B.report = async (item) => {
  if (!B.me || $(".side.rp")) return;
  const at = Date.now();
  const where = B.whereNow ? B.whereNow() : "";
  const playing = !!document.querySelector("video") && /^#\/play\//.test(location.hash);
  const what = item || (playing ? B.lastPlayed : null) || null;
  const kinds = what ? PLAY_KINDS : PAGE_KINDS;
  // The picture before anything covers the page (a short wait at most)
  const pic = B.reportPicture ? await B.reportPicture() : null;
  const today = B.reportsToday ? B.reportsToday() : 0;
  const panel = B.side(`<h3>Report this page</h3><p class="dim">${where ? `On <b>${esc(where)}</b>. ` : ""}${what ? `It's about <b>${esc(what.title)}</b>. ` : ""}${pic ? "A picture of the page goes with it. " : ""}It goes on the Fix list.</p>
    ${kinds.map((k) => `<button class="opt" data-k="${esc(k)}">${esc(k)}</button>`).join("")}
    ${today ? `<p class="dim" style="margin-top:12px">${today} on today's list so far.</p>` : ""}`);
  panel.classList.add("rp");
  panel.onclick = async (e) => {
    const b = e.target.closest("[data-k]"); if (!b) return;
    let problem = b.dataset.k;
    if (problem === "Something else") {
      const t = await B.askText("What's wrong?", "A few words is fine.", "", { long: true, ok: "Send" });
      if (!t || !t.trim()) return;
      problem = t.trim();
    }
    B.closeAll();
    B.busy(null, async () => {
      B.sendReportExtras(at, pic); // Batch list 2 (I1): the picture and the last minute of the log go to Tower too
      const clean = (x) => String(x || "").replace(/[|\n]/g, " ");
      const line = [at, what ? what.id : "", clean(what ? what.title : where || "Glowfin web"), clean(problem), /Mobi/.test(navigator.userAgent) ? "Phone browser" : "Web browser", clean(where)].join("|");
      await B.savePrefs((c) => {
        const lines = String(c["benflix.problems"] || "").split("\n").filter(Boolean);
        lines.push(line);
        c["benflix.problems"] = lines.slice(-100).join("\n");
      });
      if (B.reportsToday) B.reportsToday(1);
      const n = B.reportsToday ? B.reportsToday() : 1;
      return `Sent. ${n} on today's list. Press Shift+R or Report on the next page that's off.`;
    });
  };
};

// ---------- start ----------
B.start = async () => {
  const picked = sessionStorage.getItem("benflix.picked");
  if (picked && B.profiles().some((p) => p.id === picked && !p.expired)) {
    B.pick(picked);
    B.freshPics([B.me]);
    return B.render();
  }
  if (!location.hash || location.hash === "#/" || location.hash === "#/who") {
    if (B.profiles().length) {
      history.replaceState(null, "", "#/who");
      await B.intro();
    }
  }
  B.render();
};
document.addEventListener("DOMContentLoaded", B.start);
