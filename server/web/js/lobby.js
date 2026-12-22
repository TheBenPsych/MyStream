/* Glowfin web: the Lobby (designed 2026-11-13; made completely new 2026-12-22; computers only).
   A town by the sea to walk around in together. Nine places, each drawn by its own page in a frame over this one:
   - the Boardwalk (web/boardwalk.html), where everyone arrives: rides, boats, the doors to everything else, and your own
     movies on the water,
   - every inside (web/lobby-place.html?place=...): the Glowfin Cinema, Harbor Lounge, Tidepool Arcade, Bayside Bowl,
     Low Tide Skate Park, the Warehouse, Rooftop Golf and the cabins.
   Both pages are built from /mnt/project-files/benflix/lobby/bay (README there), so change them there and build again.

   All nine load behind the start card and stay loaded, so walking through a door never stops to load. Only the one you
   are in draws; the others rest.

   What this page does for them:
   - Tower's room helper (server/benflix_lobby.py) keeps who is where, the chat, the screens and the little messages the
     games between friends send each other. This page sends your spot about 8 times a second, gets everyone else's back,
     and passes it all on to the place you are in (postMessage: app/net.js in the source explains the messages).
   - The movies: this page streams the screen you're in front of from Tower (same as the normal player) and the
     place's page paints it on the big screen. Every few seconds it checks where that screen should be and catches up.
     Screens nobody near you is watching don't stream at all.
   - Scores, tickets, golf rounds, Warehouse wins and your cabin are kept on Tower for your account (GF_LOBBY_HOST.save).

   Everything lives inside this function or on B.lobby so nothing clashes with the other files. */
"use strict";

(() => {
  const L = (B.lobby = {});
  const ROOM_NAMES = { boardwalk: "Boardwalk", cinema: "Glowfin Cinema", lounge: "Harbor Lounge", arcade: "Tidepool Arcade", bowl: "Bayside Bowl", skate: "Low Tide Skate Park", warehouse: "Warehouse", golf: "Rooftop Golf", cabin: "cabins" };
  const PLACES = Object.keys(ROOM_NAMES);
  const SCREEN_KEYS = ["1", "2", "3", "lounge", "dock"]; // plus one TV for every cabin: "cabin:" and the account id
  const SCREEN_NAMES = { 1: "Screen 1", 2: "Screen 2", 3: "Screen 3", lounge: "the Lounge screen", dock: "the dock-in" };
  const SCREEN_LONG = { 1: "Screen 1 · The Grand", 2: "Screen 2 · The Reef", 3: "Screen 3 · Starlight Drive-In", lounge: "Harbor Lounge · big screen", dock: "Dock-in at the marina" };
  const isScreen = (k) => SCREEN_KEYS.includes(k) || /^cabin:./.test(k);
  const srcOf = (k) => (k === "boardwalk" ? "web/boardwalk.html" : "web/lobby-place.html?place=" + k);
  const KIDS_RATINGS = ["G", "PG", "TV-Y", "TV-Y7", "TV-Y7-FV", "TV-G", "TV-PG", "APPROVED"];
  L.kidsOk = (rating) => KIDS_RATINGS.includes(String(rating || "").toUpperCase());
  // Only on a computer (web browser or the desktop app), never on phones or tablets, and never for Kids (Ben, 2026-11-15)
  L.onPhone = () => /Android|iPhone|iPad|iPod|Mobile/i.test(navigator.userAgent) || (matchMedia("(pointer: coarse)").matches && !matchMedia("(pointer: fine)").matches);
  L.allowed = () => !!(B.me && !B.me.kids && !L.onPhone());
  const notHere = () => {
    B.page().innerHTML = B.top("Lobby") + `<div class="center"><div><div class="h1">${B.me && B.me.kids ? "The Lobby isn't for Kids" : "The Lobby is for computers"}</div>
      <p class="sub">${B.me && B.me.kids ? "Ask a grown-up to pick something to watch together." : "Open Glowfin in a web browser on a computer, or the Glowfin desktop app, to walk into the Lobby."}</p>
      <a class="btn white" href="#/home">Back to Home</a></div></div>`;
    B.wireTop();
  };
  const api = (method, path, body) => B.call(method, "api/lobby/" + path, body);

  // ---------- your character: one look per account, kept on Tower and worn on the Boardwalk ----------
  // someone who never picked one wears one of the 12 ready-made looks, always the same one for the same person
  const READY_LOOKS = 12;
  const readyFor = (id) => { let h = 7; for (const c of String(id)) h = (h * 31 + c.charCodeAt(0)) >>> 0; return h % READY_LOOKS; };
  L.person = null; // { id, look, pic, ready, saved } once Tower answered
  L.loadPerson = async () => {
    if (L.person && L.person.id === B.me.id) return L.person;
    const id = B.me.id, got = await api("GET", "look").catch(() => ({}));
    return (L.person = { id, look: got.look || null, pic: got.pic || "", ready: got.look ? (got.ready == null ? -1 : got.ready) : readyFor(id), saved: got.saved || [] });
  };
  const savePerson = (d) => { Object.assign(L.person, { look: d.look, pic: d.pic, ready: d.ready }); return api("POST", "look", { look: d.look, pic: d.pic, ready: d.ready }); };
  // the Fitting room's "My looks", kept on Tower too, so they are there on every computer
  const lookShelf = () => Promise.resolve({
    doc: (path) => { const id = path.split("/")[1]; return {
      set: (m) => { L.person.saved = [m].concat(L.person.saved.filter((q) => q.id !== id)); return api("POST", "look", { keep: Object.assign({}, m, { id }) }); },
      delete: () => { L.person.saved = L.person.saved.filter((q) => q.id !== id); return api("POST", "look", { drop: id }); },
    }; },
    collection: () => ({ onSnapshot: (fn) => fn({ docs: L.person.saved.map((m) => ({ id: m.id, data: () => m })) }) }),
  });
  const lookPic = (p) => (p.pic ? `<img src="${esc(p.pic)}" alt="">` : p.ready >= 0 ? `<i style="background:url(web/img/lobby/looks.jpg) ${((p.ready % 6) / 5) * 100}% ${Math.floor(p.ready / 6) * 100}%/600% 200%"></i>` : "");
  // the Fitting room over everything (from the Lobby page, or the gear button). Calls done() when a new look is on
  L.fitting = async (done) => {
    const p = await L.loadPerson();
    if ($(".lb-fit")) return;
    const box = document.createElement("div"); box.className = "lb-fit";
    const el = document.createElement("iframe"); el.title = "Fitting room"; el.src = "web/boardwalk.html#fit"; box.appendChild(el);
    const leave = () => { box.remove(); delete window.GF_LOOK_HOST; window.removeEventListener("hashchange", leave); };
    window.GF_LOOK_HOST = { who: p.id, look: p.look, readyLook: p.ready, looks: lookShelf(), leave: () => { leave(); if (done) done(false); },
      save: (d) => { leave(); savePerson(d).catch((e) => B.toast(B.say(e))); if (done) done(true); } };
    window.addEventListener("hashchange", leave);
    document.body.appendChild(box); el.focus();
  };

  // ---------- opening a lobby (from a title page's More menu, or the Lobby page) ----------
  // everyone arrives on the Boardwalk; movies are picked inside, at the Cinema's poster wall and the kiosks (Ben, 2026-12-04)
  L.open = async () => {
    if (!L.allowed()) return notHere();
    const lob = await api("POST", "open", { room: "boardwalk" });
    B.go("#/lobby/" + lob.code);
  };
  L.titleOf = (it) => (it.Type === "Episode" ? `${it.SeriesName} · S${it.ParentIndexNumber} E${it.IndexNumber} · ${it.Name}` : it.Name);

  // Home: a tap on the shoulder when someone else has a lobby open
  L.homeNudge = async (nav) => {
    if (!L.allowed()) return;
    const got = await api("GET", "list").catch(() => null);
    if (!got || !B.alive(nav)) return;
    got.lobbies.filter((l) => !l.mine && l.people.length).forEach((l) => B.corner({
      id: "lobby-" + l.code,
      title: `${l.host_name} opened the Lobby`,
      line: l.title ? `Watching ${l.title}` : `${l.people.length} inside`,
      href: "#/lobby/" + l.code,
    }));
  };

  // ---------- the Lobby page: open lobbies, open your own, or type a code ----------
  B.route(/^\/lobby$/, async (m, nav) => {
    if (!L.allowed()) return notHere();
    B.page().innerHTML = B.top("Lobby") + `<div class="lb-list"><div class="h1">The Lobby</div>
      <p class="sub">A place by the sea to walk around together, watch movies and play.</p>
      <div id="lbOpen">${B.spinner()}</div></div>`;
    B.wireTop();
    const [got, person] = await Promise.all([api("GET", "list"), L.loadPerson()]);
    if (!B.alive(nav)) return;
    const lobs = got.lobbies;
    const card = (l) => `<a class="lb-card" href="#/lobby/${esc(l.code)}"><b>${esc(l.mine ? "Your lobby" : l.host_name + "'s lobby")}</b>
      <span>${esc(ROOM_NAMES[l.room] || "")} · ${l.people.length ? esc(l.people.join(", ")) : "nobody inside yet"}</span>
      <span class="dim">${l.title ? "Showing: " + esc(l.title) : "No movies on yet"}</span><span class="lb-code">${esc(l.code)}</span></a>`;
    $("#lbOpen").innerHTML = `
      ${lobs.length ? `<h3>Open now</h3><div class="lb-cards">${lobs.map(card).join("")}</div>` : `<p class="dim">No lobbies are open right now.</p>`}
      ${B.me.kids ? "" : `<h3>Open your own</h3><div class="lb-rooms"><button class="chip" data-room="boardwalk">Open my lobby</button></div>
        <p class="dim lb-small">Everyone arrives on the Boardwalk. Doors there lead to the Cinema, Lounge, Arcade, Bowl, Skate Park, Warehouse, Rooftop Golf and your own cabin.</p>`}
      <h3>Your character</h3><div class="lb-me"><span id="lbMePic">${lookPic(person)}</span><button class="btn white" id="lbFit">Change your look</button></div>
      <h3>Have a code?</h3><form class="lb-code-form" id="lbCode"><input id="lbCodeIn" maxlength="4" autocomplete="off" placeholder="ABCD" aria-label="Lobby code"><button class="btn white">Join</button></form>`;
    $("#lbOpen").onclick = (e) => {
      const r = e.target.closest("[data-room]");
      if (r) return B.busy(r, () => L.open());
      const f = e.target.closest("#lbFit");
      if (f) B.busy(f, () => L.fitting(() => { if ($("#lbMePic")) { $("#lbMePic").innerHTML = lookPic(L.person); $("#lbFit").focus(); } }));
    };
    $("#lbCode").onsubmit = (e) => { e.preventDefault(); const c = $("#lbCodeIn").value.trim().toUpperCase(); if (/^[A-Z]{4}$/.test(c)) B.go("#/lobby/" + c); else B.toast("Codes are 4 letters."); };
  });

  B.route(/^\/lobby\/([A-Za-z]{4})/, async (m, nav) => {
    if (!L.allowed()) return notHere();
    const code = m[1].toUpperCase();
    B.page().innerHTML = `<div class="center"><div>${B.spinner()}<p class="dim">Opening the lobby…</p></div></div>`;
    await L.loadPerson(); // your look
    // First answer from Tower: are we allowed in? (cid = this window; the newest window of an account is the one that counts)
    const cid = Math.random().toString(36).slice(2, 10);
    const first = await api("POST", code + "/sync", { cid, hello: true, chat_since: 0, s: { p: "" } });
    if (first.v !== 2) throw new Error("Tower is still bringing in the new Lobby. It arrives by itself within the hour, so try again a little later.");
    const kept = await api("GET", "saves");
    if (!B.alive(nav)) { api("POST", code + "/leave", { cid }).catch(() => {}); return; }
    room(code, cid, first, kept, nav);
  });


  // =====================================================================================================
  // Inside a lobby
  // =====================================================================================================
  function room(code, cid, first, kept, nav) {
    const person = L.person;
    let closed = false, started = false;
    const cleanups = [];
    const on = (target, type, fn, opts) => { target.addEventListener(type, fn, opts); cleanups.push(() => target.removeEventListener(type, fn, opts)); };

    B.page().innerHTML = `<div class="lb" id="lb">
      <div class="lb-stage" id="lbStage">
        <video id="lbV" playsinline></video>
        <div class="lb-sub" id="lbSub" hidden></div>
        <div class="lb-toast" id="lbToast" hidden></div>
        <div class="lb-fade" id="lbFade"></div>
        <div class="lb-start" id="lbStart"><div class="lb-card-in">
          <div class="lb-big" id="lbStartTitle">${esc(first.host ? "Your lobby" : first.host_name + "'s lobby")} · code ${esc(code)}</div>
          <div class="lb-load" aria-hidden="true"><i id="lbLoadBar"></i></div>
          <p class="dim" id="lbLoadText" role="status">Filling the bay…</p>
          <div class="lb-go"><button class="btn white" id="lbEnter" disabled>Walk in</button><button class="btn" id="lbNow" hidden>Go in now</button><button class="btn" id="lbBack">Leave</button></div>
          <div class="lb-keys"><span><kbd>W A S D</kbd>walk</span><span><kbd>Mouse</kbd>look</span><span><kbd>Shift</kbd>hurry</span><span><kbd>E</kbd>use, sit, go through doors</span><span><kbd>Tab</kbd>map, people and menu</span><span><kbd>Enter</kbd>talk</span><span><kbd>G</kbd>wave, dance, high five</span><span><kbd>Esc</kbd>free the mouse</span></div>
          <p class="dim lb-small">At a movie, <kbd>F</kbd> fills the screen and <kbd>Space</kbd> pauses it once you sit down.</p>
        </div></div>
      </div>
    </div>`;
    const stage = $("#lbStage"), video = $("#lbV");

    // ---------- little helpers ----------
    let toastTimer = 0;
    const toast = (text) => { const a = started && cur(); if (a) return a.toast(text); const el = $("#lbToast"); if (!el) return; el.textContent = text; el.hidden = false; clearTimeout(toastTimer); toastTimer = setTimeout(() => { el.hidden = true; }, 5000); };
    const fmtTime = (sec) => new Date(sec * 1000).toLocaleTimeString([], { hour: "numeric", minute: "2-digit" });

    // ---------- what is kept for you on Tower ----------
    // Tower only takes them from the window that opened the Lobby last (cid), so one that was left open somewhere can never
    // put yesterday's tickets over today's.
    const saves = kept.saves || {}, waiting = {};
    const sendSave = async (k) => {
      const w = waiting[k]; if (!w || w.busy) return;
      clearTimeout(w.t); w.busy = true; const v = w.v; w.v = undefined;
      try { await api("POST", "saves", { k, v, cid }); w.fails = 0; } catch (e) {
        w.fails = (w.fails || 0) + 1;
        if (![400, 409].includes(e.status) && !closed && w.fails < 8 && w.v === undefined) w.v = v; // try the same one again, unless there is a newer one
        if (w.fails === 3) toast("Tower couldn't save that just now. Trying again…");
      }
      w.busy = false; if (w.v !== undefined) w.t = setTimeout(sendSave, 1200 * ((w.fails || 0) + 1), k);
    };
    const save = (k, v) => { saves[k] = v; const w = (waiting[k] ||= {}); w.v = v; if (!w.busy) { clearTimeout(w.t); w.t = setTimeout(sendSave, 900, k); } };
    const saveAll = () => Object.keys(waiting).forEach((k) => { if (waiting[k].v !== undefined) sendSave(k); });
    on(window, "pagehide", saveAll);

    // ---------- the nine places, each its own page in a frame ----------
    let place = PLACES.includes(first.room) ? first.room : "boardwalk";
    const FR = {};
    const apiOf = (k) => { try { return (FR[k] && FR[k].ready && FR[k].el.contentWindow.GF_PLACE) || null; } catch (e) { return null; } };
    const cur = () => apiOf(place);
    const post = (t, d, k) => { const f = FR[k || place]; if (f && f.el.contentWindow) f.el.contentWindow.postMessage(Object.assign({ gf: 1, t }, d), location.origin); };
    const cabinName = (k) => { const id = k.slice(6); return id === B.me.id ? "your cabin's TV" : `${(peopleNow[id] || {}).name || "their"}${peopleNow[id] ? "'s" : ""} cabin TV`; };
    const screenName = (k) => SCREEN_NAMES[k] || cabinName(k);
    // what a place can ask this page
    window.GF_LOBBY_HOST = {
      ready: (k) => { const f = FR[k]; if (!f) return; f.ready = true; const a = apiOf(k); if (a && posters && a.setPosters) a.setPosters(posters); if (k === place && f.want) wake(f.want.from, f.want.near); pushScreens(); loadNext(); loadProgress(); },
      saves, save, code, who: B.me.id, looks: lookShelf(),
      get look() { return person.look; }, get readyLook() { return person.ready; },
      saveLook: (d) => { savePerson(d).catch((e) => toast(B.say(e))); PLACES.forEach((k) => { const a = k !== place && apiOf(k); if (a) a.setLook(d.look); }); },
      kiosk: (scr) => kioskPanel(scr), pick: (id) => pickPanel(id),
      screen: (key, action) => { screenSend(key, action).catch(() => {}); },
      gear: () => gearPanel(), quit: () => B.go("#/lobby"),
      get popOff() { return !popcornOn; }, get mine() { return hostNow; }, get hostName() { return first.host_name; },
      now: () => (skew === null ? 0 : Date.now() / 1000 + skew), // Tower's clock, so the rides go round at the same moment for everyone
    };
    // One after the other, the Boardwalk first: they share one browser thread, so loading them all at once is no faster
    const queue = [place].concat(PLACES.filter((k) => k !== place));
    function loadNext() {
      if (closed) return;
      const k = queue.shift(); if (!k) return;
      const el = document.createElement("iframe");
      el.className = "lb-cine" + (k === place ? "" : " off"); el.title = ROOM_NAMES[k]; el.setAttribute("allow", "fullscreen; autoplay; pointer-lock");
      FR[k] = { el, ready: false }; el.src = srcOf(k);
      stage.insertBefore(el, video);
    }
    const peek = (k) => { try { const w = FR[k].el.contentWindow; return { at: FR[k].ready ? 100 : w.BW_PROGRESS || 0, broke: w.BW_ERROR || "" }; } catch (e) { return { at: 0, broke: "" }; } };
    function loadProgress() {
      if (closed) return;
      const last = Object.keys(FR).pop();
      if (last && !FR[last].ready && !FR[last].broke) { const p = peek(last); if (p.broke) { FR[last].broke = p.broke; loadNext(); } }
      const n = PLACES.filter((k) => FR[k] && FR[k].ready).length, done = PLACES.every((k) => FR[k] && (FR[k].ready || FR[k].broke)), here = FR[place] || {};
      if (started) { if (done) clearInterval(loadTimer); return; }
      // the bay is by far the biggest of the nine, so it counts for a third of the bar
      const part = (k) => (FR[k] ? peek(k).at / 100 : 0), bay = part("boardwalk");
      $("#lbLoadBar").style.width = Math.round(bay * 34 + (PLACES.reduce((a, k) => a + (k === "boardwalk" ? 0 : part(k)), 0) / (PLACES.length - 1)) * 66) + "%";
      const now = queue.length || !done ? last : "";
      $("#lbLoadText").textContent = here.broke || (done ? (n === PLACES.length ? "Everything is ready." : "Ready, but one of the places could not load.") : !here.ready ? (bay < .34 ? "Filling the bay…" : bay < .84 ? "People are arriving…" : "Lighting the lamps…") : `Opening the ${ROOM_NAMES[now] || "doors"}… (${n} of ${PLACES.length})`);
      $("#lbNow").hidden = done || !here.ready;
      const btn = $("#lbEnter"); btn.disabled = !(done && here.ready); if (!btn.disabled && !btn.dataset.on) { btn.dataset.on = "1"; btn.focus(); }
    }
    const loadTimer = setInterval(loadProgress, 300);
    const showPlace = () => PLACES.forEach((k) => { if (FR[k]) FR[k].el.classList.toggle("off", k !== place); });
    // you are in this place now: tell it who else is about, then let it start
    function wake(from, near) {
      const f = FR[place]; f.want = null; meNow = {};
      post("me", { id: B.me.id, name: B.me.name, again: 1, people: Object.values(peopleNow).map((p) => ({ id: p.id, s: p.s })) });
      post("wake", { from: from || "", near: near || "" });
      try { f.el.contentWindow.focus(); } catch (e) { /* not there yet */ }
      pushScreens();
    }
    // walking through a door (or the host bringing everyone): a short fade, then the other place, already loaded
    function go(k, near, why) {
      if (!PLACES.includes(k) || closed) k = "boardwalk";
      const from = place, old = cur();
      if (FR[k] && FR[k].broke) { toast(`The ${ROOM_NAMES[k]} could not load. Reload the page to try again.`); k = place; }
      if (old && started) old.sleep();
      state = null; place = k; const fade = $("#lbFade"); fade.classList.add("on"); showPlace();
      if (FR[k] && FR[k].ready) { wake(from, near); setTimeout(() => fade.classList.remove("on"), 90); if (why) setTimeout(() => toast(why), 1200); } else {
        const i = queue.indexOf(k); if (i > 0) { queue.splice(i, 1); queue.unshift(k); }
        const wait = $("#lbToast"); wait.textContent = `The ${ROOM_NAMES[k]} is still getting ready…`; wait.hidden = false;
        const t = setInterval(() => { if (closed || place !== k || (FR[k] && (FR[k].ready || FR[k].broke))) { clearInterval(t); if (closed) return; if (place === k && FR[k].broke) go("boardwalk"); else if (place === k) { wait.hidden = true; wake(from, near); fade.classList.remove("on"); } } }, 150);
      }
      soon();
    }

    // ---------- the people, and everything the places say to each other ----------
    let state = null, out = [], batch = null, batchN = 0, gotN = 0, peopleNow = {}; // state = what my place last said about me; peopleNow = account id -> { id, name, s }
    const chatKept = [];
    on(window, "message", (e) => {
      if (e.origin !== location.origin || !e.data || !e.data.gf) return;
      const m = e.data, k = PLACES.find((q) => FR[q] && FR[q].el.contentWindow === e.source); if (!k) return;
      if (m.t === "hi") { post("me", { id: B.me.id, name: B.me.name, chat: chatKept.slice(-12), people: [] }, k); return; }
      if (m.t === "g") { const to = (Array.isArray(m.to) ? m.to : [m.to]).map(String).filter((id) => peopleNow[id]); if (to.length && out.length < 200) { out.push({ to, k: m.k, e: m.e, d: m.d === undefined ? null : m.d }); soon(); } return; }
      if (k !== place) return;
      if (m.t === "s") { const s = Object.assign({}, m.s); delete s.lk; const tab = JSON.stringify(s.tb), was = state && JSON.stringify(state.tb); state = s; if (tab !== was) soon(); }
      if (m.t === "go") go(m.place, m.near);
      if (m.t === "say") { const text = String(m.text || "").trim(); if (text) api("POST", code + "/say", { text }).then(soon).catch((er) => toast(B.say(er))); }
    });

    // ---------- the screens: Cinema 1, 2 and 3, the Lounge, the dock-in at the marina, and the cabins' TVs ----------
    let screens = {}; const scrRef = {};
    const wantPos = (k) => { const s = screens[k], r = scrRef[k]; if (!s || !r) return 0; return r.pos + (s.playing ? (performance.now() - r.t) / 1000 : 0); };
    const preLen = (s) => (s.pre || []).reduce((a, t) => a + t.len, 0);
    function gotScreens(map, rtt, all) {
      if (all) Object.keys(screens).forEach((k) => { if (!map[k]) { delete screens[k]; delete scrRef[k]; } });
      Object.entries(map || {}).forEach(([k, s]) => {
        const old = screens[k], p = s.pos + (s.playing ? (rtt || 0) / 2000 : 0);
        screens[k] = s;
        if (!old || old.n !== s.n || old.item !== s.item || Math.abs(p - wantPos(k)) > 0.25) scrRef[k] = { pos: p, t: performance.now() };
      });
    }
    // what's on a screen right now: one of its trailers, or the movie, and how far in
    function segment(k) {
      const s = screens[k]; if (!s || !s.item) return null;
      let p = wantPos(k);
      for (const t of s.pre || []) { if (p < t.len) return { item: t.item, at: p, trailer: true }; p -= t.len; }
      return { item: s.item, at: p, trailer: false };
    }
    // the screen you're in front of: the place says which
    let meNow = {};
    const activeKey = () => (started && isScreen(meNow.scr || "") ? meNow.scr : "");
    function screenInfo(k) {
      const s = screens[k]; if (!s || !s.item) return { state: "off" };
      const info = screenInfo0(k, s); info.watching = s.watching || []; return info;
    }
    function screenInfo0(k, s) {
      const yr = s.year ? ` (${s.year})` : "", who = (s.watching || []).join(", ");
      if (s.wait) return { state: "wait", title: s.title + yr, line: s.wait === "two" ? "Starts when 2 people sit down" : `Starts at ${fmtTime(s.start_at)}`, at: s.start_at };
      const seg = segment(k), live = player.key === k && seg && player.item === seg.item && video.readyState >= 2 ? video : null;
      if (!s.playing) return { state: "paused", title: s.title + yr, line: `${s.by || "Someone"} paused · Space carries on`, video: live };
      if (seg && seg.trailer) return { state: "trailer", title: s.title + yr, line: "Trailers first", video: live };
      return { state: "movie", title: s.title + yr, line: live ? "" : player.key === k && player.err ? player.err : player.key === k ? "Getting it ready…" : who ? `Now showing · ${who} watching` : "Now showing", video: live };
    }
    function pushScreens() {
      const all = {}; Object.keys(screens).concat(SCREEN_KEYS).forEach((k) => (all[k] = screenInfo(k)));
      PLACES.forEach((k) => { const a = apiOf(k); if (a && a.setScreens) try { a.setScreens(all); } catch (e) {} });
    }
    const screenSend = (key, action, extra) => api("POST", code + "/screen", Object.assign({ screen: key, action, pos: +wantPos(key).toFixed(2) }, extra || {}))
      .then((s) => { gotScreens({ [key]: s }, 0); pushScreens(); return s; }).catch((e) => { toast(B.say(e)); throw e; });

    // ---------- the video: streams only the screen you're in front of ----------
    const player = { key: "", item: "", trailer: false, err: "", busy: false };
    let hls = null, playSession = null, sourceId = null, method = "DirectPlay";
    const streamUrl = (url) => "api/web/stream" + (url.startsWith("/") ? url : "/" + url);
    const withKey = (url) => url + (url.includes("?") ? "&" : "?") + "api_key=" + enc(B.me.token);
    const report = (what) => {
      if (!player.item || player.trailer) return Promise.resolve();
      return B.jf("POST", `/Sessions/Playing${what}`, { ItemId: player.item, MediaSourceId: sourceId, PlaySessionId: playSession, PositionTicks: Math.round(video.currentTime * B.TICKS), IsPaused: video.paused, PlayMethod: method, CanSeek: true }).catch(() => {});
    };
    function unload() {
      if (player.item) report("/Stopped");
      if (hls) { hls.destroy(); hls = null; }
      video.pause(); video.removeAttribute("src"); $$("track", video).forEach((t) => t.remove()); video.load();
      player.item = ""; player.err = ""; $("#lbSub").hidden = true;
    }
    async function loadInto(key, itemId, trailer) {
      unload();
      player.key = key; player.trailer = trailer;
      if (!itemId) return;
      player.item = itemId; player.busy = true;
      try {
        const info = await B.jf("POST", `/Items/${itemId}/PlaybackInfo?userId=${B.uid()}`, {
          DeviceProfile: B.deviceProfile(20000000), MaxStreamingBitrate: 20000000, StartTimeTicks: 0,
          EnableDirectPlay: true, EnableDirectStream: true, EnableTranscoding: true, AutoOpenLiveStream: true,
        });
        if (closed || player.item !== itemId) return;
        const source = (info.MediaSources || [])[0];
        if (!source) throw new Error("Tower couldn't find a way to play this.");
        playSession = info.PlaySessionId; sourceId = source.Id;
        if (source.SupportsDirectPlay && !source.TranscodingUrl) {
          method = "DirectPlay";
          video.src = streamUrl(`/Videos/${itemId}/stream?static=true&mediaSourceId=${enc(source.Id)}&api_key=${enc(B.me.token)}`);
        } else if (source.TranscodingUrl) {
          method = "Transcode";
          const url = streamUrl(withKey(source.TranscodingUrl));
          if (window.Hls && Hls.isSupported()) {
            hls = new Hls({ maxBufferLength: 40, backBufferLength: 60 });
            hls.loadSource(url); hls.attachMedia(video);
            hls.on(Hls.Events.ERROR, (e, d) => { if (!d.fatal) return; if (d.type === Hls.ErrorTypes.NETWORK_ERROR) hls.startLoad(); else if (d.type === Hls.ErrorTypes.MEDIA_ERROR) hls.recoverMediaError(); });
          } else video.src = url;
        } else throw new Error("This one can't play in a browser.");
        // your own subtitles (big, under the picture, for you only), when your profile has them on
        if (!trailer) {
          const subPick = B.autoSub(source.MediaStreams, source.DefaultSubtitleStreamIndex ?? -1, source.DefaultAudioStreamIndex);
          const sub = (source.MediaStreams || []).find((s) => s.Index === subPick && s.DeliveryMethod === "External" && s.DeliveryUrl);
          if (sub) {
            const tr = document.createElement("track"); tr.kind = "subtitles"; tr.srclang = sub.Language || "en";
            tr.src = streamUrl(withKey(sub.DeliveryUrl.replace(/\/Stream\.\w+/, "/Stream.vtt")));
            video.appendChild(tr);
            const tt = video.textTracks[0]; if (tt) { tt.mode = "hidden"; tt.oncuechange = () => { const c = tt.activeCues && tt.activeCues[0]; const el = $("#lbSub"); if (!el) return; el.textContent = c ? c.text.replace(/<[^>]+>/g, "") : ""; el.hidden = !c; }; }
          }
        }
        video.addEventListener("loadeddata", () => { pushScreens(); report(""); }, { once: true });
      } catch (e) {
        if (player.item === itemId) { player.err = "This one won't play here"; toast(B.say(e)); }
      } finally { player.busy = false; }
    }
    // 4 times a second: the right thing loaded, at the right spot, at the right loudness
    function keepInStep() {
      const k = activeKey(), seg = k ? segment(k) : null, s = screens[k];
      const want = seg ? seg.item : "";
      if (k !== player.key || want !== player.item) { if (!player.busy || want !== player.item) loadInto(k, want, !!(seg && seg.trailer)).then(pushScreens); pushScreens(); return; }
      if (!want || player.err || video.readyState < 1) return;
      const diff = seg.at - video.currentTime, playing = s.playing && !s.wait;
      if (Math.abs(diff) > 2 || (!playing && Math.abs(diff) > 0.3)) { try { video.currentTime = Math.max(0, seg.at); } catch (e) {} video.playbackRate = 1; }
      else if (playing && Math.abs(diff) > 0.15) video.playbackRate = diff > 0 ? 1.05 : 0.95;
      else video.playbackRate = 1;
      if (playing && video.paused && started) video.play().catch(() => {});
      if (!playing && !video.paused) video.pause();
      // sound: the place says how loud, by how close you are and whether you sit
      video.volume = Math.max(0, Math.min(1, meNow.vol == null ? 0.8 : meNow.vol));
      $("#lbSub").classList.toggle("big", !!meNow.sit);
    }
    const stepTimer = setInterval(() => { if (!closed) keepInStep(); }, 250);
    const progressTimer = setInterval(() => { if (player.item && !player.trailer && !video.paused) report("/Progress"); }, 20000);

    // ---------- picking a movie: the poster wall (E on a poster), the kiosks, or your cabin's TV ----------
    const freeScreen = () => (place === "boardwalk" ? "dock" : place === "lounge" ? "lounge" : place === "cabin" ? "cabin:" + B.me.id : meNow.scr && !(screens[meNow.scr] || {}).item ? meNow.scr : ["1", "2", "3"].find((k) => !(screens[k] || {}).item) || meNow.scr || "1");
    const pickable = (prefer) => { const mine = "cabin:" + B.me.id, tv = place === "cabin" || /"k":"tv"/.test(JSON.stringify((saves["bay-cabin"] || {}).room || "")), l = SCREEN_KEYS.concat(tv ? mine : []); // your own TV, once you have put one in your cabin
      if (prefer && !l.includes(prefer)) l.push(prefer); return prefer ? [prefer].concat(l.filter((k) => k !== prefer)) : l; };
    const longName = (k) => SCREEN_LONG[k] || cabinName(k).replace(/^./, (c) => c.toUpperCase());
    const screenState = (k) => {
      const s = screens[k] || {};
      if (s.locked && !hostNow) return { txt: `Locked by ${first.host_name}`, off: true };
      if (!s.item) return { txt: "Free" };
      const who = (s.watching || []).join(", ") || s.by || "Someone";
      const mayChange = hostNow || meNow.scr === k;
      return { txt: `${who} ${s.watching && s.watching.length > 1 ? "are" : "is"} watching ${s.title}${mayChange ? "" : " · ask first"}`, busy: true };
    };
    async function trailersFor(exceptId) {
      const get = (p) => Promise.race([B.get(p), new Promise((_, no) => setTimeout(() => no(new Error("slow")), 4000))]);
      try {
        const r = await get(`/Users/${B.uid()}/Items?IncludeItemTypes=Movie&Recursive=true&HasTrailer=true&SortBy=Random&Limit=10&Fields=LocalTrailerCount`);
        const out = [];
        for (const m of r.Items || []) {
          if (m.Id === exceptId || !m.LocalTrailerCount) continue;
          const ts = await get(`/Items/${m.Id}/LocalTrailers?userId=${B.uid()}`).catch(() => get(`/Users/${B.uid()}/Items/${m.Id}/LocalTrailers`)).catch(() => []);
          const t = (ts || [])[0];
          if (t && t.RunTimeTicks) out.push({ item: t.Id, len: +Math.min(300, t.RunTimeTicks / B.TICKS).toFixed(2) });
          if (out.length === 2) break;
        }
        return out;
      } catch (e) { return []; }
    }
    const letGo = () => { const a = cur(); if (a) a.letGo(); };
    const backIn = () => { const a = cur(); if (a && started) { try { FR[place].el.contentWindow.focus(); } catch (e) { /* gone */ } a.back(); } };
    async function pickPanel(id, prefer) {
      letGo();
      let it = await B.get(`/Users/${B.uid()}/Items/${id}?Fields=Overview,OfficialRating`).catch(() => null);
      if (!it) return toast("Couldn't find that one.");
      let show = null;
      if (it.Type === "Series") {
        const next = await B.seriesNextEp(id).catch(() => null);
        if (!next) return toast("No episodes of that one yet.");
        show = it; it = Object.assign(next, { OfficialRating: next.OfficialRating || it.OfficialRating });
      }
      const slots = (() => { const out = [], d = new Date(); d.setSeconds(0, 0); d.setMinutes(Math.ceil((d.getMinutes() + 5) / 15) * 15); for (let i = 0; i < 4; i++) { out.push(d.getTime() / 1000); d.setMinutes(d.getMinutes() + 15); } return out; })();
      const list = pickable(prefer || (place === "cabin" ? "cabin:" + B.me.id : ""));
      const st = { screen: prefer || freeScreen(), start: "now", at: slots[0], trailers: !it.Type || it.Type === "Movie" };
      const mins = it.RunTimeTicks ? Math.round(it.RunTimeTicks / B.TICKS / 60) : 0;
      const opt = (k, v, label, sub, onIt, off) => `<button class="opt ${onIt ? "on" : ""}" data-${k}="${esc(String(v))}" ${off ? "disabled" : ""}>${esc(label)}${sub ? `<br><span class="dim" style="font-size:13px">${esc(sub)}</span>` : ""}</button>`;
      const draw = () => {
        const ss = screenState(st.screen);
        return `<div class="lb-pick">
          <div class="lb-pick-top">${B.poster(show || it, 300) ? `<img src="${esc(B.poster(show || it, 300))}" alt="">` : ""}<div><h3>${esc(show ? L.titleOf(it) : it.Name)}</h3>
          <p class="dim">${[it.ProductionYear, mins ? `${Math.floor(mins / 60) ? Math.floor(mins / 60) + " h " : ""}${mins % 60} min` : "", it.OfficialRating].filter(Boolean).map(esc).join(" · ")}</p>
          <p class="lb-pick-ov">${esc((show || it).Overview || "")}</p></div></div>
          <h4 class="dim">Which screen</h4>${list.map((k) => { const q = screenState(k); return opt("scr", k, longName(k), q.txt, st.screen === k, q.off); }).join("")}
          <h4 class="dim">Start</h4><div class="lb-opts">${opt("start", "now", "Now", "", st.start === "now")}${opt("start", "two", "When 2 people sit down", "", st.start === "two")}${opt("start", "time", "At a time", "", st.start === "time")}</div>
          ${st.start === "time" ? `<div class="lb-opts">${slots.map((t) => opt("at", t, fmtTime(t), "", st.at === t)).join("")}</div>` : ""}
          <h4 class="dim">Trailers first</h4><div class="lb-opts">${opt("tr", "1", "2 trailers", "", st.trailers)}${opt("tr", "0", "No trailers", "", !st.trailers)}</div>
          <div class="acts"><button class="btn white" data-go>${I("play")} ${ss.busy ? "Change it on" : "Put it on"} ${esc(screenName(st.screen))}</button></div>
          <p class="dim lb-pick-err" id="lbPickErr"></p></div>`;
      };
      const p = B.side(draw(), backIn);
      p.onclick = async (e) => {
        const b = e.target.closest("[data-scr],[data-start],[data-at],[data-tr],[data-go]"); if (!b || b.disabled) return;
        const d = b.dataset;
        if (d.scr) st.screen = d.scr; if (d.start) st.start = d.start; if (d.at) st.at = +d.at; if (d.tr) st.trailers = d.tr === "1";
        if (d.go == null) { p.innerHTML = `<button class="circle x" data-close title="Close">${I("x")}</button>` + draw(); return; }
        b.disabled = true; b.textContent = st.trailers ? "Finding 2 trailers…" : "Putting it on…";
        const pre = st.trailers ? await trailersFor(it.Id) : [];
        const body = { item: it.Id, title: L.titleOf(it), kids_ok: L.kidsOk(it.OfficialRating), year: it.ProductionYear ? String(it.ProductionYear) : "", runtime: mins, pre,
          wait: st.start === "now" ? "" : st.start, start_at: st.start === "time" ? st.at + skew : 0 };
        try {
          await api("POST", code + "/screen", Object.assign({ screen: st.screen, action: "set" }, body)).then((s) => { gotScreens({ [st.screen]: s }, 0); pushScreens(); });
          B.closeAll(); backIn();
          toast(st.screen === "dock" ? `${body.title} is on the dock-in screen. Sit in a boat at the marina to watch.` : `${body.title} is on ${screenName(st.screen)}. Find a seat!`);
        } catch (er) { const el = $("#lbPickErr"); if (el) el.textContent = B.say(er); b.disabled = false; b.textContent = "Try again"; }
      };
    }
    async function kioskPanel(prefer) {
      letGo();
      const row = (it) => `<button class="opt lb-found" data-pick="${esc(it.Id)}">${esc(it.Type === "Episode" ? L.titleOf(it) : it.Name)}${it.ProductionYear ? ` <span class="dim">${it.ProductionYear}</span>` : ""}</button>`;
      const p = B.side(`<h3>${prefer === "dock" ? "Dock-in movies" : "Find a movie or show"}</h3><input class="lb-find" id="lbFind" placeholder="Find a movie or show" aria-label="Find a movie or show"><div id="lbFound">${B.spinner()}</div>`, backIn);
      p.addEventListener("click", (e) => { const b = e.target.closest("[data-pick]"); if (b) { B.closeAll(); pickPanel(b.dataset.pick, prefer); } });
      const resume = await B.get(`/Users/${B.uid()}/Items/Resume?Limit=8&MediaTypes=Video&Fields=OfficialRating`).then((r) => r.Items || []).catch(() => []);
      const found = $("#lbFound"); if (!found) return;
      found.innerHTML = resume.length ? `<p class="dim" style="font-size:14px">Keep watching</p>${resume.map(row).join("")}` : "";
      let timer;
      $("#lbFind").oninput = (e) => {
        clearTimeout(timer);
        timer = setTimeout(async () => {
          const q = e.target.value.trim(); if (!q) return;
          const got = await B.get(`/Users/${B.uid()}/Items?SearchTerm=${enc(q)}&IncludeItemTypes=Movie,Series&Recursive=true&Limit=12&Fields=ProductionYear`).then((r) => r.Items || []).catch(() => []);
          if ($("#lbFound")) $("#lbFound").innerHTML = got.map(row).join("") || '<p class="dim">Nothing found.</p>';
        }, 300);
      };
      $("#lbFind").focus();
    }
    // the poster walls: newest first, then favourites, then a few surprises (the Cinema has room for 23)
    async function loadPosters() {
      const q = (extra) => B.get(`/Users/${B.uid()}/Items?IncludeItemTypes=Movie&Recursive=true&Limit=14&Fields=PrimaryImageAspectRatio${extra}`).then((r) => r.Items || []).catch(() => []);
      const [fresh, fav, rnd] = await Promise.all([q("&SortBy=DateCreated&SortOrder=Descending"), q("&Filters=IsFavorite&SortBy=Random"), q("&SortBy=Random")]);
      const seen = new Set(), list = [];
      [fresh.slice(0, 12), fav.slice(0, 6), rnd, fav.slice(6), fresh.slice(12)].flat().forEach((it) => { if (seen.has(it.Id) || !B.poster(it, 512) || list.length >= 23) return; seen.add(it.Id); list.push({ id: it.Id, title: it.Name, url: new URL(B.poster(it, 512), location.href).href }); }); // a full address: the places live in web/
      return list;
    }
    let posters = null;
    loadPosters().then((l) => { posters = l; const a = apiOf("cinema"); if (a && !closed) a.setPosters(l); });

    // ---------- the host's tools (Lobby in the Tab menu) ----------
    let hostNow = first.host, popcornOn = first.popcorn !== false, pauseLock = !!first.pause_lock;
    function gearPanel() {
      letGo();
      const opt = (k, v, label, onIt) => `<button class="opt ${onIt ? "on" : ""}" data-${k}="${v}">${esc(label)}</button>`;
      const screenRow = (k) => { const s = screens[k] || {}; return `<div class="lb-scr-row"><span><b>${esc(SCREEN_LONG[k])}</b> · ${s.item ? esc(s.title) + (s.watching && s.watching.length ? ` <span class="dim">(${esc(s.watching.join(", "))})</span>` : "") : '<span class="dim">free</span>'}</span>
        ${hostNow ? `<span>${s.item ? `<button class="chip" data-stop="${k}">Stop</button>` : ""}<button class="chip ${s.locked ? "on" : ""}" data-lock="${k}">${s.locked ? "Locked" : "Lock"}</button></span>` : ""}</div>`; };
      const draw = () => (hostNow ? `<h3>Host tools</h3>
          <h4 class="dim">Bring everyone to</h4>${PLACES.map((k) => opt("room", k, k === "cabin" ? "Your own cabins" : k === "boardwalk" || k === "warehouse" ? "The " + ROOM_NAMES[k] : ROOM_NAMES[k], false)).join("")}
          <h4 class="dim">Screens (a locked screen only you can change)</h4>${SCREEN_KEYS.map(screenRow).join("")}
          <h4 class="dim">Popcorn throwing</h4>${opt("pop", "1", "On", popcornOn)}${opt("pop", "0", "Off", !popcornOn)}
          <h4 class="dim">Who can pause a screen</h4>${opt("pl", "0", "Anyone watching it", !pauseLock)}${opt("pl", "1", "Only me", pauseLock)}`
        : `<h3>${esc(first.host_name)}'s lobby</h3><p>${esc(first.host_name)} is the host. Popcorn throwing is ${popcornOn ? "on" : "off"}. ${pauseLock ? `Only ${esc(first.host_name)} can pause a movie.` : "Anyone watching a movie can pause it."}</p><h4 class="dim">What's on</h4>${SCREEN_KEYS.map(screenRow).join("")}`);
      const p = B.side(draw(), backIn);
      const redraw = () => { if (p.isConnected) p.innerHTML = `<button class="circle x" data-close title="Close">${I("x")}</button>` + draw(); };
      p.onclick = (e) => {
        const b = e.target.closest("[data-room],[data-stop],[data-lock],[data-pop],[data-pl]"); if (!b) return;
        const d = b.dataset;
        const settings = (body) => api("POST", code + "/settings", body).then((r) => { popcornOn = r.popcorn; pauseLock = r.pause_lock; Object.keys(screens).forEach((k) => { screens[k].locked = r.locked.includes(k); }); redraw(); }).catch((er) => toast(B.say(er)));
        if (d.room) { settings({ room: d.room }); B.closeAll(); backIn(); return; }
        if (d.stop) { screenSend(d.stop, "stop").then(redraw, () => {}); }
        if (d.lock) settings({ lock: d.lock });
        if (d.pop) settings({ popcorn: d.pop === "1" });
        if (d.pl) settings({ pause_lock: d.pl === "1" });
      };
    }

    // ---------- buttons ----------
    const begin = () => { if (started || !(FR[place] && FR[place].ready)) return; started = true; $("#lbStart").hidden = true; wake("", ""); soon(); };
    $("#lbEnter").onclick = begin; $("#lbNow").onclick = begin;
    $("#lbBack").onclick = () => B.go("#/lobby");

    // ---------- talking to Tower: send my spot and what my game says, get everyone else's back ----------
    let chatN = first.chat_n || 0, fails = 0, skew = null, roomN = first.room_n || 0, brought = -9999, syncing = false, again = false, timer = 0, lastAt = 0;
    const looksKnown = {}, looksOf = {}; // account id -> which version of their look we have, and the look
    // a message for a friend shouldn't wait for the next round, but never more than about 25 rounds a second
    function soon() { if (closed) return; if (syncing) { again = true; return; } clearTimeout(timer); timer = setTimeout(sync, Math.max(0, 40 - (performance.now() - lastAt))); }
    function gotPeople(list) {
      const next = {};
      list.forEach((p) => {
        const was = peopleNow[p.id], s = Object.assign({}, p.s, { n: p.name, lk: looksOf[p.id] || null, rd: readyFor(p.id) });
        const key = JSON.stringify(s.p === place ? s : [s.p, s.n, s.tb]); // somebody in another place: only what the People list shows
        next[p.id] = { id: p.id, name: p.name, s, key, at: s.p || (was ? was.at : "") };
        if (!started || (was && was.key === key)) return;
        post("s", { id: p.id, s, fresh: !was });
        if (s.p && was && was.at && was.at !== s.p && performance.now() - brought > 4000) post("note", { text: `${p.name} went to ${s.p === "cabin" ? "the cabins" : s.p === "boardwalk" || s.p === "warehouse" ? "the " + ROOM_NAMES[s.p] : ROOM_NAMES[s.p]}` });
      });
      Object.keys(peopleNow).forEach((id) => { if (!next[id] && started) post("gone", { id }); });
      peopleNow = next;
    }
    async function sync() {
      if (closed || syncing) return;
      syncing = true; again = false; lastAt = performance.now();
      const sent = lastAt;
      if (!batch && out.length) batch = { b: ++batchN, out: out.splice(0, 40) }; // kept until Tower has it, so nothing gets lost or counts twice
      try {
        const a = started && cur();
        meNow = a ? a.me() : {};
        const d = await api("POST", code + "/sync", { cid, s: started && state ? Object.assign({}, state, { p: place }) : { p: "" }, scr: meNow.scr || "", sit: meNow.sit ? 1 : 0, got: gotN, ...(batch || {}), chat_since: chatN, looks: looksKnown });
        if (closed) return;
        fails = 0; batch = null;
        const rtt = performance.now() - sent;
        skew = d.now - (Date.now() - rtt / 2) / 1000;
        hostNow = d.host; first.host_name = d.host_name; popcornOn = d.popcorn; pauseLock = d.pause_lock;
        Object.entries(d.looks || {}).forEach(([id, q]) => { looksKnown[id] = q.n; looksOf[id] = q.look; });
        if (d.room_n !== roomN) brought = performance.now(); // everybody moves at once: no "went to" line for each
        gotPeople(d.people || []);
        d.chat.forEach((c) => { chatKept.push(c); if (chatKept.length > 40) chatKept.shift(); if (started) post(c.uid ? "say" : "note", c.uid ? { id: c.uid, n: c.name, text: c.text } : { text: c.text }); });
        chatN = d.chat_n;
        d.g.forEach((m) => { if (m.n <= gotN) return; gotN = m.n; if (started) post("g", m); });
        gotScreens(d.screens, rtt, true); pushScreens();
        if (d.room_n !== roomN) { roomN = d.room_n; if (d.room !== place) { if (started) { B.closeAll(); go(d.room, "", `${first.host_name} brought everyone here.`); } else if (FR[d.room] && FR[d.room].ready) { place = d.room; showPlace(); } } }
      } catch (e) {
        if (closed) return;
        if ([403, 404, 409].includes(e.status)) { closed = true; showGone(B.say(e)); }
        else if (++fails === 5) toast("Lost touch with Tower. Trying again…");
      } finally {
        syncing = false;
        if (!closed) { const quick = state && state.tb && state.tb.n && state.tb.n.length > 1; clearTimeout(timer); timer = setTimeout(sync, Math.max(again || out.length ? 10 : 30, (fails ? 1500 : quick ? (state.tb.n.length < 3 ? 45 : 65) : 120) - (performance.now() - sent))); }
      }
    }
    const showGone = (why) => {
      const a = cur(); if (a && started) a.sleep();
      $("#lbStart").hidden = false; $$(".lb-load,.lb-keys,.lb-small").forEach((el) => { el.hidden = true; }); $("#lbNow").hidden = true; $("#lbBack").hidden = true; $("#lbLoadText").textContent = "";
      $("#lbStartTitle").textContent = why || "This lobby has closed.";
      $("#lbEnter").disabled = false; $("#lbEnter").textContent = "Back to the Lobby page"; $("#lbEnter").onclick = () => B.go("#/lobby");
      unload();
    };

    loadNext();
    gotScreens(first.screens || {}, 0);
    sync();

    B.onLeave(() => {
      const a = cur(); if (a && started && !closed) a.sleep();
      saveAll(); closed = true;
      [progressTimer, stepTimer, loadTimer].forEach(clearInterval); clearTimeout(timer);
      cleanups.forEach((f) => f());
      unload(); B.closeAll();
      PLACES.forEach((k) => { if (FR[k]) FR[k].el.remove(); });
      delete window.GF_LOBBY_HOST;
      if (document.exitPointerLock && document.pointerLockElement) document.exitPointerLock();
      api("POST", code + "/leave", { cid }).catch(() => {});
    });
  }
})();
