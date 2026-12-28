/* Glowfin web: the startup intro, leaving Kids, Home and the profile menu. Who's watching and signing in are in
   js/signin.js. */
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

// ---------- Home ----------
// Grown-ups get the Light Trails Home (js/home.js).
// Kids: the same page with its own rows. The top tells about the cover you're on; phones and tablets have no such top, so
// they say hello instead. No big buttons, Keep watching or Games there (Ben 2026-12-26): Kids is one profile every kid
// shares, so Keep watching showed each screen what the others had started.
B.route(/^\/home(?:\?v=(\w+))?$/, async (m, nav) => {
  // Someone has the Lobby open: a tap on the shoulder to join (lobby.js)
  if (B.lobby) B.lobby.homeNudge(nav);
  // Someone new gets the welcome first, once (js/welcome.js)
  if (await B.welcomeFirst()) return B.go("#/welcome", { replace: true });
  if (!B.alive(nav)) return;
  const grow = B.doorsGrow; B.doorsGrow = false;
  if (!B.me.kids) {
    // Light Trails (Ben 2026-12-23): three words along the top, For you | What fits tonight | Choose your rows (js/home.js)
    B.openHome(m[1] || "", nav, grow);
    return;
  }
  B.lightDoor("", "");
  B.wireTop();
  const hello = '<div class="kidhi">Hi there!<small>What do you want to watch?</small></div>';
  // When Glowfin opens, the rail's icons light up one after another
  if (grow && B.railLightUp) setTimeout(() => B.railLightUp(), 60);
  // Picked for you (the titles Ben put there), then the Kids rows (js/kids.js)
  const picks = B.get(`/Items?userId=${B.uid()}&Tags=benflix-kids-pick&IncludeItemTypes=Movie,Series&Recursive=true&SortBy=SortName&Limit=30&Fields=${B.ROW_FIELDS}&EnableTotalRecordCount=false`)
    .then((r) => B.row("Picked for you", B.keep(r.Items || []).map((it) => B.posterCard(it)))).catch(() => "").then((html) => hello + html);
  await B.rowsAsTheyCome(nav, [picks, B.kidsRows("home")]);
});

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
  ["#/settings/devices", "tv", "Sign in a phone or TV", "Type the code it shows"],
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
  // A TV's square, opened on a phone: that page comes first, whoever used Glowfin here last
  if (/^#\/letin\b/.test(location.hash)) return B.render();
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
