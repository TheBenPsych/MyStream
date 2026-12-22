/* Benflix web: the Lobby (designed 2026-11-13, thread "Design a 3D watch-together lobby"; computers only).
   Four places to walk around together, each drawn by its own page in a frame over this one:
   - the Boardwalk (web/boardwalk.html + js/boardwalk.js, made new 2026-12-21): the bay where everyone arrives. A round
     pier with a bandstand, shops, a fairground with 7 rides, the doors to every other place, the Fin Tailor (change your
     look) and the dock-in movie screen on the water,
   - the Glowfin Cinema (web/cinema.html + js/cinema.js + js/cinema-movies.js): 3 screens that play real movies,
     a poster wall from your library, popcorn, and Hide and seek / Tag,
   - the Harbor Lounge (web/lounge.html + js/lounge.js): a boathouse full of games,
   - the Tidepool Arcade (web/arcade.html + js/arcade.js, arcade batch 1, 2026-12-06): skee ball, coin pushers, ticket
     games, the old Boardwalk cabinets and claw, Retro Row and the Starlite Diner. Tickets and tokens are kept on Tower.
   - Bayside Bowl (web/bowl.html + js/bowl.js, opened 2026-12-16): 8 bowling lanes with real ball and pin physics, shoes,
     house balls and a snack bar, in its own building at the fairground. Your best game and strikes are kept on Tower.
   - Low Tide Skate Park (web/skate.html + js/skate.js, opened 2026-12-16): a fenced night-time concrete park with real
     skate physics (bowl, quarter pipes, mini ramp, rails, ledges, stairs), through the gate at the Boardwalk's east end.
     Your best combo, finished challenges and speed are kept on Tower.
   - the Big Crate Warehouse (web/warehouse.html + js/warehouse.js, opened 2026-12-18): a huge warehouse store with
     hide and seek, prop hunt and a kart race (pickups, ramps, bridges) against computer players, through the warehouse
     door on the Boardwalk. Your wins and best lap are kept on Tower.
   Since batch 2 (2026-12-04) everyone walks between them on their own (doors), and the host can still bring everyone
   somewhere from the gear button. The old Living room, Home theater and Rooftop rooms (and their TV) are gone.
   All six pages load at the start (behind the start card) so walking through a door never stops to load.

   - Tower's room helper (server/benflix_lobby.py) keeps who's where, the chat, the 4 screens (Cinema 1-3 and the
     dock-in), popcorn and games. Each browser sends its spot about 8 times a second and gets the people in the same place back.
   - The movies: this page streams the screen you're in front of from Tower (same as the normal player) and the
     place's page paints it on the big screen. Every few seconds it checks where that screen should be and catches up.
     Screens nobody near you is watching don't stream at all.

   Everything lives inside this function or on B.lobby so nothing clashes with the other files. */
"use strict";

(() => {
  const L = (B.lobby = {});
  const ROOM_NAMES = { boardwalk: "Boardwalk", cinema: "Glowfin Cinema", lounge: "Harbor Lounge", arcade: "Tidepool Arcade", bowl: "Bayside Bowl", skate: "Low Tide Skate Park", warehouse: "Big Crate Warehouse" };
  const PLACES = Object.keys(ROOM_NAMES);
  const SCREEN_KEYS = ["1", "2", "3", "dock"];
  const SCREEN_NAMES = { 1: "Screen 1", 2: "Screen 2", 3: "Screen 3", dock: "Dock-in" };
  const SCREEN_LONG = { 1: "Screen 1 · recliners", 2: "Screen 2", 3: "Screen 3", dock: "Dock-in at the marina" };
  // each place is drawn by its own page in a frame over the Lobby
  const FRAMED = { boardwalk: { src: "web/boardwalk.html", api: "GF_BOARDWALK" }, cinema: { src: "web/cinema.html", api: "GF_CINEMA" }, lounge: { src: "web/lounge.html", api: "GF_LOUNGE" }, arcade: { src: "web/arcade.html", api: "GF_ARCADE" }, bowl: { src: "web/bowl.html", api: "GF_BOWL" }, skate: { src: "web/skate.html", api: "GF_SKATE" }, warehouse: { src: "web/warehouse.html", api: "GF_WAREHOUSE" } };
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
  const lookKey = () => "benflix.lobby.look." + (B.me ? B.me.id : "");
  // what this browser remembers for this person: drawing quality and the sound switch
  const myLook = () => Object.assign({ style: "pebble", color: B.picOf(B.me).color, quality: "auto", sound: true }, loadJson(lookKey(), {}));
  const saveLook = (l) => store(lookKey(), JSON.stringify(l));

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
  // everyone arrives on the Boardwalk; movies are picked inside, at the Cinema's poster wall or the dock-in kiosk (Ben, 2026-12-04)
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
        <p class="dim lb-small">Everyone arrives on the Boardwalk. Doors there lead to the Cinema, Lounge, Arcade, Bowl, Skate Park and Warehouse.</p>`}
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
    // First answer from Tower: are we allowed in?
    const first = await api("POST", code + "/sync", { me: { x: 0, z: -9.4, yaw: 0, sit: -1 }, chat_since: 0, pool_since: 0 });
    if (!B.alive(nav)) { api("POST", code + "/leave").catch(() => {}); return; }
    room(code, first, nav);
  });


  // =====================================================================================================
  // Inside a lobby
  // =====================================================================================================
  function room(code, first, nav) {
    const kids = !!B.me.kids;
    const look = myLook(), person = L.person;
    // the older places only know a colour for each person: the colour of your top
    const topColor = () => { const l = person.look; return (l && l.col && l.col["body.Main"]) || look.color; };
    const weak = (navigator.hardwareConcurrency || 8) <= 4;
    let closed = false;
    const cleanups = [];
    const on = (target, type, fn, opts) => { target.addEventListener(type, fn, opts); cleanups.push(() => target.removeEventListener(type, fn, opts)); };

    B.page().innerHTML = `<div class="lb" id="lb">
      <div class="lb-stage" id="lbStage">
        <video id="lbV" playsinline></video>
        <div class="lb-hud tl"><button class="lb-pill lb-btn" id="lbBack" title="Leave the lobby">${I("left")} Leave</button><div class="lb-pill" id="lbRoom"></div><button class="lb-pill lb-btn" id="lbOut" hidden>Back to the Boardwalk</button><div class="lb-pill" id="lbGame" hidden></div></div>
        <div class="lb-hud tr"><button class="lb-pill lb-btn" id="lbPlay" title="Games (G)" hidden>Games</button><button class="lb-pill lb-btn" id="lbGear" title="Lobby settings">${I("gear")}</button></div>
        <div class="lb-count" id="lbCount" hidden></div>
        <div class="lb-sub" id="lbSub" hidden></div>
        <div class="lb-toast" id="lbToast" hidden></div>
        <div class="lb-fade" id="lbFade"></div>
        <div class="lb-chat" id="lbChat"><input id="lbChatIn" maxlength="140" placeholder="Say something, then press Enter" hidden aria-label="Chat message"></div>
        <div class="lb-start" id="lbStart"><div class="lb-card-in">
          <div class="lb-big" id="lbStartTitle">${esc(first.host ? "Your lobby" : first.host_name + "'s lobby")} · code ${esc(code)}</div>
          <div class="lb-load" aria-hidden="true"><i id="lbLoadBar"></i></div>
          <p class="dim" id="lbLoadText">Filling the bay…</p>
          <button class="btn white" id="lbEnter" disabled>Walk in</button>
          <div class="lb-keys"><span><kbd>W A S D</kbd>walk</span><span><kbd>Mouse</kbd>look</span><span><kbd>Shift</kbd>hurry</span><span><kbd>E</kbd>use, sit, go through doors</span><span><kbd>Tab</kbd>map and menu</span><span><kbd>Enter</kbd>chat</span><span><kbd>1 2 3</kbd>wave, dance, cheer</span><span><kbd>Esc</kbd>free the mouse</span></div>
          <p class="dim lb-small">At a movie, <kbd>F</kbd> fills the screen and <kbd>Space</kbd> pauses it once you sit down.</p>
        </div></div>
      </div>
    </div>`;
    const stage = $("#lbStage"), video = $("#lbV");

    // ---------- little helpers ----------
    let toastTimer = 0;
    const toast = (text) => { const a = started && cur(); if (a && a.toast) return a.toast(text); const el = $("#lbToast"); if (!el) return; el.textContent = text; el.hidden = false; clearTimeout(toastTimer); toastTimer = setTimeout(() => { el.hidden = true; }, 5000); };
    const chatEl = $("#lbChat"), chatIn = $("#lbChatIn");
    const addChat = (name, color, text) => {
      const mm = document.createElement("div"); mm.className = "m";
      if (name) { const b = document.createElement("b"); b.style.color = color || "#F1F2F5"; b.textContent = name; mm.appendChild(b); } else mm.classList.add("sys");
      mm.appendChild(document.createTextNode(text));
      chatEl.insertBefore(mm, chatIn);
      const all = $$(".m", chatEl); if (all.length > 5) all[0].remove();
      setTimeout(() => { mm.style.opacity = "0"; setTimeout(() => mm.remove(), 700); }, 10000);
    };
    const say = (text) => { text = String(text || "").trim(); if (!text) return; api("POST", code + "/say", { text }).catch((e) => toast(B.say(e))); };
    const typing = () => document.activeElement === chatIn;
    let myAct = "", myActUntil = 0;
    const emote = (a) => { myAct = a; myActUntil = performance.now() + 2200; };
    const fmtTime = (sec) => new Date(sec * 1000).toLocaleTimeString([], { hour: "numeric", minute: "2-digit" });
    const nameOf = (id) => (id === B.me.id ? B.me.name : others[id] || "Someone");
    let others = {}; // account id -> name, for the people in the same place

    // ---------- the three places, each its own page in a frame. All load at the start; only the one you're in draws ----------
    let place = PLACES.includes(first.room) ? first.room : "boardwalk", lastRoom = first.room, started = false;
    const FR = {};
    const apiOf = (k) => { const f = FR[k]; try { return (f && f.el.contentWindow && f.el.contentWindow[FRAMED[k].api]) || null; } catch (e) { return null; } };
    const cur = () => apiOf(place);
    const quality = () => (look.quality === "auto" ? (weak ? "lite" : "full") : look.quality);
    const common = {
      chat: () => { const a = cur(); if (a) a.letGo(); openChat(); },
      emote: (a) => emote(a),
      games: () => playPanel(),
      room: (k) => go(k), go: (k) => go(k),
      tag: (id) => { api("POST", code + "/game", { action: "tag", target: id }).then(gotGame).catch(() => {}); },
      toast: (t) => toast(t),
      pick: (id) => pickPanel(id),
      kiosk: (scr) => kioskPanel(scr),
      screen: (key, action) => screenSend(key, action),
      pop: (from, dir) => { api("POST", code + "/popcorn", { from, dir }).catch((e) => toast(B.say(e))); },
      get popOff() { return !popcornOn; },
      // the Tidepool Arcade's tickets, tokens, prizes and best scores, kept on Tower for your Jellyfin account
      wallet: (w) => (w ? api("POST", "wallet", w) : api("GET", "wallet")),
      // Bayside Bowl: best game, strikes, shoes and ball, kept on Tower for your Jellyfin account
      bowl: (s) => (s ? api("POST", "bowl", s) : api("GET", "bowl")),
      // Low Tide Skate Park: best combo, finished challenges and speed, kept on Tower for your Jellyfin account
      skate: (s) => (s ? api("POST", "skate", s) : api("GET", "skate")),
      // Big Crate Warehouse: games played, wins and best kart lap, kept on Tower for your Jellyfin account
      warehouse: (s) => (s ? api("POST", "warehouse", s) : api("GET", "warehouse")),
      // your look, for the Boardwalk (the Fin Tailor and the Look tab change it)
      who: B.me.id, looks: lookShelf(),
      get look() { return person.look; }, get readyLook() { return person.ready; },
      saveLook: (d) => savePerson(d).catch((e) => toast(B.say(e))),
      // a menu or the Fitting room is open in the place: our own buttons step aside
      covered: (on) => stage.classList.toggle("covered", !!on),
      filled: (on) => stage.classList.toggle("filled", !!on), // the dock-in movie fills the window
      gear: () => gearPanel(),
      sound: (on) => setSound(on),
      now: () => (skew ? Date.now() / 1000 + skew : 0), // Tower's clock, so the rides go round at the same moment for everyone
    };
    // One sound switch for every place, and a place you walked out of is silent. Each place makes its own sound player;
    // they are kept here so they can all be paused and started from one spot.
    const setSound = (on) => { look.sound = !!on; saveLook(look); const b = apiOf("boardwalk"); if (b && b.setSound) b.setSound(look.sound); PLACES.forEach(hush); };
    const hush = (k) => { const f = FR[k]; if (!f) return; const on = k === place && started && look.sound && !closed; f.sounds.forEach((c) => { if (c.state === "closed") return; (on ? c.resume() : c.suspend()).catch(() => {}); }); };
    const catchSound = (k) => {
      try {
        const w = FR[k].el.contentWindow;
        ["AudioContext", "webkitAudioContext"].forEach((n) => { const Real = w[n]; if (!Real || Real.gfCaught) return; const C = function (o) { const c = new Real(o); FR[k].sounds.push(c); setTimeout(() => hush(k), 0); return c; }; C.prototype = Real.prototype; C.gfCaught = true; w[n] = C; });
      } catch (e) { /* the page isn't there yet: ready() tries again */ }
    };
    const hostFor = (k) => Object.assign(Object.create(common), {
      ready: () => {
        FR[k].ready = true; catchSound(k);
        const a = apiOf(k); if (!a) return;
        if (quality() === "lite") a.setFast(true);
        if (a.setSound) a.setSound(look.sound);
        if (k === place) { a.setPeople(people()); if (started) a.begin(); }
        if (k === "cinema") gotGame(game);
        pushScreens(); loadProgress();
      },
    });
    window.GF_BOARDWALK_HOST = hostFor("boardwalk"); window.GF_CINEMA_HOST = hostFor("cinema"); window.GF_LOUNGE_HOST = hostFor("lounge"); window.GF_ARCADE_HOST = hostFor("arcade"); window.GF_BOWL_HOST = hostFor("bowl"); window.GF_SKATE_HOST = hostFor("skate"); window.GF_WAREHOUSE_HOST = hostFor("warehouse");
    PLACES.forEach((k) => {
      const el = document.createElement("iframe");
      el.className = "lb-cine" + (k === place ? "" : " off"); el.title = ROOM_NAMES[k]; el.setAttribute("allow", "fullscreen; autoplay");
      el.src = FRAMED[k].src;
      stage.insertBefore(el, video);
      FR[k] = { el, ready: false, sounds: [] };
      el.addEventListener("load", () => catchSound(k));
    });
    // a place counts as loaded once its page has drawn everything once (the Boardwalk's own loading screen, the Cinema's movie part)
    const loaded = (k) => { const f = FR[k]; if (!f || !f.ready) return false; try { const w = f.el.contentWindow; return k === "boardwalk" ? !!w.BW_READY : k === "cinema" ? !!(w.GF_CINEMA && w.GF_CINEMA.setScreens) : k === "arcade" ? !!w.AR_READY : k === "bowl" ? !!w.BB_READY : k === "skate" ? !!w.SK_READY : k === "warehouse" ? !!w.WH_READY : true; } catch (e) { return false; } };
    function loadProgress() {
      if (started) return;
      const n = PLACES.filter(loaded).length, here = loaded(place);
      let bay = 0, broke = ""; try { const w = FR.boardwalk.el.contentWindow; bay = loaded("boardwalk") ? 1 : (w.BW_PROGRESS || 0) / 100; broke = w.BW_ERROR || ""; } catch (e) {}
      // the bay is by far the biggest of the seven, so it counts for half of the bar
      $("#lbLoadBar").style.width = Math.round(bay * 50 + ((n - (bay === 1 ? 1 : 0)) / (PLACES.length - 1)) * 50) + "%";
      $("#lbLoadText").textContent = broke || (n === PLACES.length ? "Everything is ready." : bay < .34 ? "Filling the bay…" : bay < .84 ? "People are arriving…" : bay < 1 ? "Lighting the lamps…" : `The Boardwalk is ready. Opening the other doors (${n - 1} of ${PLACES.length - 1})…`);
      const btn = $("#lbEnter"); btn.disabled = !here; if (here && !btn.dataset.on) { btn.dataset.on = "1"; btn.focus(); }
    }
    const loadTimer = setInterval(loadProgress, 400);
    function showPlace() {
      PLACES.forEach((k) => FR[k].el.classList.toggle("off", k !== place));
      $("#lbRoom").innerHTML = `<b>${esc(ROOM_NAMES[place])}</b> · code ${esc(code)}`;
      $("#lbOut").hidden = place === "boardwalk";
      drawGame();
    }
    // walking through a door (or the host bringing everyone): a short fade, then the other place, already loaded
    function go(k, why) {
      if (!FRAMED[k] || k === place || closed) return;
      const from = place, old = apiOf(from);
      if (old) { if (old.leave) old.leave(); else old.letGo(); old.setPeople([]); }
      if (why) toast(why);
      const fade = $("#lbFade"); fade.classList.add("on");
      setTimeout(() => {
        if (closed) return;
        place = k; others = {}; stage.classList.remove("covered", "filled"); showPlace(); PLACES.forEach(hush);
        const a = cur();
        if (a) { if (a.arrive) a.arrive(from); a.setPeople([]); if (started) a.begin(); }
        if (!loaded(k)) toast(`The ${ROOM_NAMES[k]} is still getting ready…`);
        pushScreens(); sync();
        setTimeout(() => fade.classList.remove("on"), 80);
      }, 360);
    }
    on(document, "fullscreenchange", () => { const a = cur(); if (a) a.onFull(); });

    // ---------- the 4 screens: Cinema 1, 2, 3 and the dock-in at the marina ----------
    let screens = {}, placesNow = {}; const scrRef = {};
    const wantPos = (k) => { const s = screens[k], r = scrRef[k]; if (!s || !r) return 0; return r.pos + (s.playing ? (performance.now() - r.t) / 1000 : 0); };
    const preLen = (s) => (s.pre || []).reduce((a, t) => a + t.len, 0);
    function gotScreens(map, rtt) {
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
    // the screen you're in front of (the Cinema room you're in, or the dock-in when you're down at the marina)
    let meNow = {};
    const activeKey = () => (meNow.scr && SCREEN_KEYS.includes(meNow.scr) && (place === "cinema" ? meNow.scr !== "dock" : place === "boardwalk" && meNow.scr === "dock") ? meNow.scr : "");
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
      const all = {}; SCREEN_KEYS.forEach((k) => (all[k] = screenInfo(k)));
      PLACES.forEach((k) => { const a = apiOf(k); if (a && a.setScreens) try { a.setScreens(all); } catch (e) {} });
      const bw = apiOf("boardwalk"); if (bw && bw.setPlaces) try { bw.setPlaces(placesNow); } catch (e) {}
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
      // sound: full in your seat, a little softer standing (in the Cinema room, or down at the marina for the dock-in)
      video.volume = Math.max(0, Math.min(1, meNow.vol == null ? (meNow.sit >= 0 ? 1 : 0.8) : meNow.vol));
      $("#lbSub").classList.toggle("big", meNow.sit >= 0);
    }
    const stepTimer = setInterval(() => { if (!closed) keepInStep(); }, 250);
    const progressTimer = setInterval(() => { if (player.item && !player.trailer && !video.paused) report("/Progress"); }, 20000);

    // ---------- picking a movie: the poster wall (E on a poster), the kiosks, or Tab ----------
    const freeScreen = () => (place === "boardwalk" ? "dock" : meNow.scr && meNow.scr !== "dock" && !(screens[meNow.scr] || {}).item ? meNow.scr : ["1", "2", "3"].find((k) => !(screens[k] || {}).item) || meNow.scr || "1");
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
    const backIn = () => { const a = cur(); if (a && started) a.begin(); };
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
      const st = { screen: prefer || freeScreen(), start: "now", at: slots[0], trailers: !it.Type || it.Type === "Movie" };
      const mins = it.RunTimeTicks ? Math.round(it.RunTimeTicks / B.TICKS / 60) : 0;
      const opt = (k, v, label, sub, onIt, off) => `<button class="opt ${onIt ? "on" : ""}" data-${k}="${esc(String(v))}" ${off ? "disabled" : ""}>${esc(label)}${sub ? `<br><span class="dim" style="font-size:13px">${esc(sub)}</span>` : ""}</button>`;
      const draw = () => {
        const ss = screenState(st.screen);
        return `<div class="lb-pick">
          <div class="lb-pick-top">${B.poster(show || it, 300) ? `<img src="${esc(B.poster(show || it, 300))}" alt="">` : ""}<div><h3>${esc(show ? L.titleOf(it) : it.Name)}</h3>
          <p class="dim">${[it.ProductionYear, mins ? `${Math.floor(mins / 60) ? Math.floor(mins / 60) + " h " : ""}${mins % 60} min` : "", it.OfficialRating].filter(Boolean).map(esc).join(" · ")}</p>
          <p class="lb-pick-ov">${esc((show || it).Overview || "")}</p></div></div>
          <h4 class="dim">Which screen</h4>${SCREEN_KEYS.map((k) => { const q = screenState(k); return opt("scr", k, SCREEN_LONG[k], q.txt, st.screen === k, q.off); }).join("")}
          <h4 class="dim">Start</h4><div class="lb-opts">${opt("start", "now", "Now", "", st.start === "now")}${opt("start", "two", "When 2 people sit down", "", st.start === "two")}${opt("start", "time", "At a time", "", st.start === "time")}</div>
          ${st.start === "time" ? `<div class="lb-opts">${slots.map((t) => opt("at", t, fmtTime(t), "", st.at === t)).join("")}</div>` : ""}
          <h4 class="dim">Trailers first</h4><div class="lb-opts">${opt("tr", "1", "2 trailers", "", st.trailers)}${opt("tr", "0", "No trailers", "", !st.trailers)}</div>
          <div class="acts"><button class="btn white" data-go>${I("play")} ${ss.busy ? "Change it on" : "Put it on"} ${esc(SCREEN_NAMES[st.screen])}</button></div>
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
          toast(st.screen === "dock" ? `${body.title} is on the dock-in screen. Sit in a boat at the marina to watch.` : `${body.title} is on ${SCREEN_NAMES[st.screen]}. Find a seat!`);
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
    // the poster wall: newest first, then favourites, then a few surprises (the Cinema shows 14)
    async function loadPosters() {
      const q = (extra) => B.get(`/Users/${B.uid()}/Items?IncludeItemTypes=Movie&Recursive=true&Limit=8&Fields=PrimaryImageAspectRatio${extra}`).then((r) => r.Items || []).catch(() => []);
      const [fresh, fav, rnd] = await Promise.all([q("&SortBy=DateCreated&SortOrder=Descending"), q("&Filters=IsFavorite&SortBy=Random"), q("&SortBy=Random")]);
      const seen = new Set(), list = [];
      [fresh.slice(0, 6), fav.slice(0, 4), rnd, fresh.slice(6), fav.slice(4)].flat().forEach((it) => { if (seen.has(it.Id) || !B.poster(it, 512) || list.length >= 14) return; seen.add(it.Id); list.push({ id: it.Id, title: it.Name, url: new URL(B.poster(it, 512), location.href).href }); }); // a full address: the Cinema page lives in web/
      return list;
    }
    let posters = null, postersSent = false;
    loadPosters().then((l) => { posters = l; });

    // ---------- games in the Cinema: Hide and seek, and Tag. Tower keeps the round; the host starts it and picks the rules ----------
    const GAME_NAMES = { hide: "Hide and seek", tag: "Tag" };
    let game = { n: 0, mode: "", state: "idle", it: [], found: [], safe: [], left: 0, set: {}, score: {}, result: "" }, gameAt = performance.now(), squeakK = -1;
    const gameKey = () => "benflix.lobby.games." + B.me.id;
    const gameSet = () => { const d = { mode: "hide", it: "", hide: { count: 45, minutes: 5, squeak: 75, join: 0 }, tag: { minutes: 3, noback: 3, infection: 0 } }, g = loadJson(gameKey(), {}); return { mode: g.mode === "tag" ? "tag" : "hide", it: "", hide: Object.assign(d.hide, g.hide), tag: Object.assign(d.tag, g.tag) }; };
    const gameOn = () => game.state === "count" || game.state === "play";
    const gameLeft = () => Math.max(0, game.left - (performance.now() - gameAt) / 1000);
    const clock = (sec) => `${Math.floor(sec / 60)}:${String(Math.floor(sec % 60)).padStart(2, "0")}`;
    function gotGame(g) {
      if (!g || !g.it) return;
      const fresh = g.state !== game.state || g.n !== game.n;
      game = g; gameAt = performance.now();
      const iAmIt = g.it.includes(B.me.id), iAmFound = g.found.includes(B.me.id);
      const c = apiOf("cinema"); if (c) c.setGame({ mode: g.mode, state: g.state, it: g.it, found: g.found, safe: g.safe, iAmIt, iAmFound, frozen: g.state === "count" && iAmIt });
      if (fresh && g.state === "over" && g.result) toast(g.result);
      if (g.mode === "hide" && g.state === "play" && g.set.squeak) { const k = Math.floor((g.set.minutes * 60 - g.left) / g.set.squeak); if (squeakK >= 0 && k > squeakK && c) c.hint(); squeakK = k; } else squeakK = -1;
      if (fresh && $(".lb-games")) playPanel();
      drawGame();
    }
    function drawGame() {
      const pill = $("#lbGame"), cnt = $("#lbCount"); if (!pill) return;
      const on = place === "cinema" && gameOn(), iAmIt = game.it.includes(B.me.id), left = gameLeft();
      $("#lbPlay").hidden = place !== "cinema";
      pill.hidden = !on; pill.classList.toggle("it", on && iAmIt);
      if (on) {
        const hiding = Object.keys(others).concat(B.me.id).filter((id) => !game.it.includes(id) && !game.found.includes(id)).length;
        let role;
        if (game.mode === "hide") role = iAmIt ? (game.state === "count" ? "You're counting" : `You're seeking · ${hiding} still hiding`) : game.found.includes(B.me.id) ? "You were found" : game.state === "count" ? "Go and hide!" : "Stay hidden";
        else role = game.state === "count" ? (iAmIt ? "You're It · get ready" : `${nameOf(game.it[0])} is It · run!`) : iAmIt ? "You're It! Catch someone" : `${game.it.map(nameOf).join(", ")} ${game.it.length > 1 ? "are" : "is"} It`;
        pill.innerHTML = `<b>${GAME_NAMES[game.mode] || "Game"}</b> · ${esc(role)} · ${clock(left)}`;
      }
      const blind = on && game.mode === "hide" && game.state === "count" && iAmIt;
      cnt.hidden = !blind;
      if (blind) cnt.innerHTML = `<div><div class="lb-big">You're the seeker</div><div class="lb-num">${Math.ceil(left)}</div><p class="dim">No peeking. Everyone else is hiding.</p></div>`;
    }
    const gameTimer = setInterval(drawGame, 250);
    function playPanel() {
      if (place !== "cinema") return;
      letGo();
      const st = gameSet();
      const pick = (k, cur0, list) => `<div class="lb-opts">${list.map(([v, l]) => `<button class="opt ${String(cur0) === String(v) ? "on" : ""}" data-gk="${k}" data-gv="${esc(String(v))}">${esc(l)}</button>`).join("")}</div>`;
      const draw = () => {
        if (gameOn()) return `<h3>${GAME_NAMES[game.mode]} is on</h3><p class="dim">${esc(game.it.map(nameOf).join(", "))} ${game.mode === "hide" ? (game.it.length > 1 ? "are seeking" : "is seeking") : (game.it.length > 1 ? "are It" : "is It")}. ${clock(gameLeft())} left.</p>
          ${hostNow ? `<div class="acts"><button class="btn white" data-gstop>Stop the game</button></div>` : ""}`;
        const rules = `<h4 class="dim">How they work</h4><p class="dim" style="font-size:14px"><b>Hide and seek:</b> the seeker waits at the front doors with a dark screen while everyone hides, then walks up to people to find them. A squeak now and then gives a hint. Anyone still hidden when the time runs out wins.</p>
          <p class="dim" style="font-size:14px"><b>Tag:</b> whoever is It (pink marker) runs into someone to make them It. The person who was It for the shortest time wins.</p>
          <p class="dim" style="font-size:14px">Everyone in the Cinema plays. People out on the Boardwalk or in the Lounge sit it out.</p>`;
        if (!hostNow) return `<h3>Games</h3><p>${esc(first.host_name)} starts the games and picks the rules.</p>${rules}`;
        const m = st.mode, people0 = [["", "Surprise us"], [B.me.id, B.me.name]].concat(Object.entries(others).map(([id, n]) => [id, n]));
        return `<h3>Games</h3>${pick("mode", m, [["hide", "Hide and seek"], ["tag", "Tag"]])}
          ${m === "hide" ? `<h4 class="dim">Who seeks first</h4>${pick("it", st.it, people0)}
            <h4 class="dim">Counting time (seeker can't see or move)</h4>${pick("count", st.hide.count, [[20, "20 s"], [30, "30 s"], [45, "45 s"], [60, "1 min"], [90, "1½ min"]])}
            <h4 class="dim">Round length</h4>${pick("minutes", st.hide.minutes, [[3, "3 min"], [5, "5 min"], [8, "8 min"], [10, "10 min"], [15, "15 min"]])}
            <h4 class="dim">When you're found</h4>${pick("join", st.hide.join, [[0, "You're out and can wander"], [1, "You become a seeker too"]])}
            <h4 class="dim">Squeak hint for the seeker</h4>${pick("squeak", st.hide.squeak, [[0, "Off"], [45, "Every 45 s"], [75, "Every 75 s"], [120, "Every 2 min"]])}`
          : `<h4 class="dim">Who is It first</h4>${pick("it", st.it, people0)}
            <h4 class="dim">Round length</h4>${pick("minutes", st.tag.minutes, [[2, "2 min"], [3, "3 min"], [5, "5 min"], [8, "8 min"], [10, "10 min"]])}
            <h4 class="dim">Kind of tag</h4>${pick("infection", st.tag.infection, [[0, "Classic: least time as It wins"], [1, "Infection: everyone tagged is It too"]])}
            ${st.tag.infection ? "" : `<h4 class="dim">No tag-backs</h4>${pick("noback", st.tag.noback, [[0, "Off"], [3, "3 s"], [5, "5 s"], [10, "10 s"]])}`}`}
          <div class="acts"><button class="btn white" data-gstart>${I("play")} Start ${GAME_NAMES[m]}</button></div>
          ${Object.keys(others).length ? "" : `<p class="dim" style="font-size:14px">You need at least two people in the Cinema to play.</p>`}${rules}`;
      };
      const p = B.side(`<div class="lb-games">${draw()}</div>`, backIn);
      p.addEventListener("click", (e) => {
        if (e.target.closest("[data-gstop]")) { B.closeAll(); api("POST", code + "/game", { action: "stop" }).then(gotGame).catch((er) => toast(B.say(er))); backIn(); return; }
        if (e.target.closest("[data-gstart]")) { B.closeAll(); api("POST", code + "/game", { action: "start", mode: st.mode, set: st[st.mode], it: st.it }).then(gotGame).catch((er) => toast(B.say(er))); backIn(); return; }
        const b = e.target.closest("[data-gk]"); if (!b) return;
        const k = b.dataset.gk, v = b.dataset.gv;
        if (k === "mode") st.mode = v; else if (k === "it") st.it = v; else st[st.mode][k] = +v;
        store(gameKey(), JSON.stringify({ mode: st.mode, hide: st.hide, tag: st.tag }));
        $(".lb-games", p).innerHTML = draw();
      });
    }

    // ---------- settings (gear): your character and quality; the host also gets the host tools ----------
    let hostNow = first.host, popcornOn = first.popcorn !== false, pauseLock = !!first.pause_lock;
    function gearPanel() {
      letGo();
      const opt = (k, v, label, onIt) => `<button class="opt ${onIt ? "on" : ""}" data-${k}="${v}">${esc(label)}</button>`;
      const screenRow = (k) => { const s = screens[k] || {}; return `<div class="lb-scr-row"><span><b>${esc(SCREEN_NAMES[k])}</b> · ${s.item ? esc(s.title) + (s.watching && s.watching.length ? ` <span class="dim">(${esc(s.watching.join(", "))})</span>` : "") : '<span class="dim">free</span>'}</span>
        <span>${s.item ? `<button class="chip" data-stop="${k}">Stop</button>` : ""}<button class="chip ${s.locked ? "on" : ""}" data-lock="${k}">${s.locked ? "Locked" : "Lock"}</button></span></div>`; };
      const draw = () => `<h3>Lobby settings</h3>
        <h4 class="dim">Your character</h4><div class="lb-me"><span>${lookPic(person)}</span><button class="opt" data-fit>Change your look</button></div>
        ${hostNow ? `<h4 class="dim">Bring everyone to</h4>${PLACES.map((k) => opt("room", k, ROOM_NAMES[k], k === lastRoom)).join("")}
          <h4 class="dim">Screens (a locked screen only you can change)</h4>${SCREEN_KEYS.map(screenRow).join("")}
          <h4 class="dim">Popcorn throwing</h4>${opt("pop", "1", "On", popcornOn)}${opt("pop", "0", "Off", !popcornOn)}
          <h4 class="dim">Who can pause a screen</h4>${opt("pl", "0", "Anyone watching it", !pauseLock)}${opt("pl", "1", "Only me", pauseLock)}` : ""}
        <h4 class="dim">Sounds of the place you're in (movies always have sound)</h4>${opt("snd", "1", "On", look.sound)}${opt("snd", "0", "Off", !look.sound)}
        <h4 class="dim">Drawing quality</h4>${opt("q", "auto", "Auto", look.quality === "auto")}${opt("q", "full", "Full", look.quality === "full")}${opt("q", "lite", "Lite (older computers)", look.quality === "lite")}`;
      const p = B.side(draw(), backIn);
      p.onclick = (e) => {
        const b = e.target.closest("[data-room],[data-stop],[data-lock],[data-pop],[data-pl],[data-fit],[data-snd],[data-q]"); if (!b) return;
        const d = b.dataset;
        const settings = (body) => api("POST", code + "/settings", body).then((r) => { popcornOn = r.popcorn; pauseLock = r.pause_lock; (r.locked ? SCREEN_KEYS : []).forEach((k) => { if (screens[k]) screens[k].locked = r.locked.includes(k); }); redraw(); }).catch((er) => toast(B.say(er)));
        if (d.room) { settings({ room: d.room }); B.closeAll(); return; }
        if (d.stop) { screenSend(d.stop, "stop").then(redraw, () => {}); }
        if (d.lock) settings({ lock: d.lock });
        if (d.pop) settings({ popcorn: d.pop === "1" });
        if (d.pl) settings({ pause_lock: d.pl === "1" });
        if (d.fit != null) { B.closeAll(); L.fitting((on) => { const w = apiOf("boardwalk"); if (on && w && w.setLook) w.setLook(person.look); backIn(); }); return; }
        if (d.snd) setSound(d.snd === "1");
        if (d.q) { look.quality = d.q; PLACES.forEach((k) => { const a = apiOf(k); if (a) a.setFast(quality() === "lite"); }); }
        saveLook(look); redraw();
      };
      const redraw = () => { if (p.isConnected) p.innerHTML = `<button class="circle x" data-close title="Close">${I("x")}</button>` + draw(); };
    }

    // ---------- chat ----------
    const openChat = () => {
      letGo();
      if (kids) {
        const p = B.side(`<h3>Say something</h3><div class="lb-phrases">${(first.kids_phrases || []).map((t) => `<button class="opt" data-say="${esc(t)}">${esc(t)}</button>`).join("")}</div>`, backIn);
        p.onclick = (e) => { const b = e.target.closest("[data-say]"); if (b) { say(b.dataset.say); B.closeAll(); } };
        return;
      }
      chatIn.hidden = false; chatIn.focus();
    };
    on(window, "keydown", (e) => {
      if (!typing()) return;
      if (e.key === "Enter") { say(chatIn.value); chatIn.value = ""; chatIn.hidden = true; backIn(); }
      else if (e.key === "Escape") { chatIn.hidden = true; backIn(); }
    });

    // ---------- buttons ----------
    const begin = () => { if (!loaded(place)) return; started = true; $("#lbStart").hidden = true; clearInterval(loadTimer); const a = cur(); if (a) a.begin(); };
    $("#lbEnter").onclick = begin;
    $("#lbBack").onclick = () => B.go("#/lobby");
    $("#lbOut").onclick = () => go("boardwalk");
    $("#lbGear").onclick = () => gearPanel();
    $("#lbPlay").onclick = () => playPanel();

    // ---------- talking to Tower: send my spot, get the people in the same place back ----------
    let chatN = 0, popN = 0, syncing = false, fails = 0, skew = 0;
    const people = () => Object.values(peopleNow);
    let peopleNow = {}, roomN = -1;
    const looksKnown = {}, looksOf = {}; // account id -> which version of their look we have, and the look
    async function sync() {
      if (closed || syncing) return;
      syncing = true;
      const sent = performance.now();
      try {
        const a = cur();
        meNow = a ? Object.assign({ x: 0, z: 0, yaw: 0, sit: -1 }, a.me()) : { x: 0, z: 0, yaw: 0, sit: -1 };
        const act = myActUntil > sent ? myAct : "";
        const me = Object.assign({}, meNow, { place, style: look.style, color: topColor(), act: act || meNow.act || "" });
        const d = await api("POST", code + "/sync", { me, chat_since: chatN, pop_since: popN, pool_since: 0, looks: looksKnown });
        if (closed) return;
        fails = 0;
        const rtt = performance.now() - sent;
        skew = d.now ? d.now - (Date.now() - rtt / 2) / 1000 : 0;
        hostNow = d.host; first.host_name = d.host_name;
        if (d.popcorn != null) popcornOn = d.popcorn; if (d.pause_lock != null) pauseLock = d.pause_lock;
        // the host brought everyone somewhere
        if (d.room !== lastRoom || (d.room_n || 0) !== roomN) { const first1 = roomN < 0; lastRoom = d.room; roomN = d.room_n || 0; if (!first1 && d.room !== place) go(d.room, `${first.host_name} brought everyone to the ${ROOM_NAMES[d.room]}.`); }
        const fresh = chatN ? d.chat : d.chat.slice(-3);
        fresh.forEach((c) => { addChat(c.name, c.color, c.text); if (a && a.hear && chatN && c.uid) a.hear(c.uid, c.text); });
        chatN = d.chat_n;
        // people in the same place as me
        Object.entries(d.looks || {}).forEach(([id, q]) => { looksKnown[id] = q.n; looksOf[id] = q.look; });
        peopleNow = {}; others = {};
        (d.people || []).forEach((p) => { others[p.id] = p.name; peopleNow[p.id] = { id: p.id, name: p.name, color: p.color, x: p.x, z: p.z, h: p.h || 0, yaw: p.yaw, cr: p.cr, act: p.act, sit: p.sit, ride: p.ride, hold: p.hold, look: looksOf[p.id] || null, ready: readyFor(p.id) }; });
        if (a && FR[place].ready) a.setPeople(people());
        if (d.game) gotGame(d.game);
        if (d.places) placesNow = d.places;
        if (d.screens) { gotScreens(d.screens, rtt); pushScreens(); }
        // popcorn other people threw in here
        (d.pop || []).forEach((q) => { const c = apiOf(place); if (c && c.throwFrom) c.throwFrom(q.from, q.dir); });
        if (d.pop_n != null) popN = d.pop_n;
        if (posters && !postersSent) { const c = apiOf("cinema"); if (c && c.setPosters) { c.setPosters(posters); postersSent = true; } }
      } catch (e) {
        if (closed) return;
        if (e.status === 404 || e.status === 403) { closed = true; showGone(B.say(e)); }
        else if (++fails === 5) toast("Lost touch with Tower. Trying again…");
      } finally { syncing = false; }
    }
    const syncTimer = setInterval(sync, 120);
    const showGone = (why) => {
      $("#lbStart").hidden = false;
      $("#lbStartTitle").textContent = why || "This lobby has closed.";
      $("#lbEnter").disabled = false; $("#lbEnter").textContent = "Back to the Lobby page"; $("#lbEnter").onclick = () => B.go("#/lobby");
      letGo(); unload();
    };

    showPlace();
    gotScreens(first.screens || {}, 0);
    sync();

    B.onLeave(() => {
      closed = true;
      [syncTimer, progressTimer, stepTimer, gameTimer, loadTimer].forEach(clearInterval);
      cleanups.forEach((f) => f());
      letGo(); unload();
      PLACES.forEach((k) => { if (FR[k]) FR[k].el.remove(); });
      delete window.GF_CINEMA_HOST; delete window.GF_LOUNGE_HOST; delete window.GF_BOARDWALK_HOST; delete window.GF_ARCADE_HOST; delete window.GF_BOWL_HOST; delete window.GF_SKATE_HOST; delete window.GF_WAREHOUSE_HOST;
      if (document.exitPointerLock && document.pointerLockElement) document.exitPointerLock();
      api("POST", code + "/leave").catch(() => {});
    });
  }
})();
