/* Glowfin web: movies in the Glowfin Cinema (Lobby batch 2, approved by Ben 2026-12-04).
   Loaded after js/cinema.js. Adds, on top of the Cinema built there:
   - the 3 screens show the real movie the Lobby page is playing for that screen (the Lobby page owns the <video>s and keeps
     everyone in step; this page only draws them), with curtains that open, house lights that dim, and an intermission card
     when someone pauses,
   - seats you sit in (E), and from your seat: F fills your view with the screen, H hides the heads in front of you,
     Space pauses for the whole screen (intermission), S skips the trailers (host or whoever started it),
   - the poster wall: real posters from your library along the lobby wall (look at one and press E), and a search kiosk,
   - popcorn: grab a bucket at the counter (E), click to throw (everyone in the Cinema sees it), it stays on the floor
     until that screen's movie ends,
   - the front doors take you back out to the Boardwalk (E).
   Talks to the Lobby page through GF_CINEMA (this page, extended here) and GF_CINEMA_HOST (the Lobby page). */
(() => {
  "use strict";
  const T = window.THREE, WH = window.WH, API = window.GF_CINEMA;
  if (!T || !WH || !API) return;
  const P = WH.P, scene = WH.scene, cam = WH.cam;
  const WX = (x) => x - 45, WZ = (y) => y - 30;
  const FONT = '"Glowfin Lexend", system-ui, "Segoe UI", sans-serif';
  const host = () => { try { return (window.parent !== window && window.parent.GF_CINEMA_HOST) || {}; } catch (e) { return {}; } };
  const KEYS = ["1", "2", "3"];
  const AUD_X = { 1: 0, 2: 30, 3: 60 };
  // which screen's room a spot is in (the three auditoriums fill map y 0..40, 30 m wide each)
  const roomOf = (x, y) => (y > 0.2 && y < 39.9 && x > 0 && x < 90 ? String(Math.min(3, Math.floor(x / 30) + 1)) : "");
  const canvasTex = (w, h, paint) => { const c = document.createElement("canvas"); c.width = w; c.height = h; paint(c.getContext("2d"), w, h); const t = new T.CanvasTexture(c); t.encoding = T.sRGBEncoding; t.anisotropy = 4; return t; };
  const repaint = (t, paint) => { const c = t.image, g = c.getContext("2d"); g.clearRect(0, 0, c.width, c.height); paint(g, c.width, c.height); t.needsUpdate = true; };
  const basic = (map) => new T.MeshBasicMaterial({ map, toneMapped: false });
  const fit = (g, text, max, size, weight) => { let s = size; g.font = `${weight} ${s}px ${FONT}`; while (s > 14 && g.measureText(text).width > max) { s -= 2; g.font = `${weight} ${s}px ${FONT}`; } };

  // ---------- on-screen bits (prompt at the bottom, keys while seated) ----------
  const css = document.createElement("style");
  css.textContent = `.cm-prompt{position:absolute;left:50%;bottom:calc(64px + env(safe-area-inset-bottom,0px));transform:translateX(-50%);background:rgba(11,12,16,.86);border:1px solid rgba(255,255,255,.14);border-radius:999px;padding:8px 16px;font:600 15px "Glowfin Lexend",system-ui,sans-serif;color:#fff;pointer-events:none;white-space:nowrap}
.cm-prompt kbd,.cm-keys kbd{display:inline-block;min-width:22px;padding:1px 6px;margin-right:6px;border-radius:6px;background:#fff;color:#111;font:700 13px "Glowfin Lexend",system-ui,sans-serif;text-align:center}
.cm-keys{position:absolute;left:50%;bottom:calc(14px + env(safe-area-inset-bottom,0px));transform:translateX(-50%);display:flex;gap:16px;background:rgba(11,12,16,.8);border:1px solid rgba(255,255,255,.12);border-radius:14px;padding:8px 14px;font:500 13.5px "Glowfin Lexend",system-ui,sans-serif;color:#e8e4ee;pointer-events:none;white-space:nowrap}
.cm-pill{position:absolute;left:14px;top:calc(62px + env(safe-area-inset-top,0px));background:rgba(11,12,16,.84);border:1px solid rgba(255,255,255,.12);border-radius:999px;padding:6px 14px;font:600 14px "Glowfin Lexend",system-ui,sans-serif;color:#fff;pointer-events:none}
body.cm-fill .chips,body.cm-fill #mini{display:none!important}`;
  document.head.appendChild(css);
  const box = document.querySelector(".stagebox") || document.body;
  const mk = (cls) => { const el = document.createElement("div"); el.className = cls; el.hidden = true; box.appendChild(el); return el; };
  const promptEl = mk("cm-prompt"), keysEl = mk("cm-keys"), pillEl = mk("cm-pill");
  const setHtml = (el, html) => { if (el._h !== html) { el._h = html; el.innerHTML = html; } el.hidden = !html; };
  const esc = (s) => String(s == null ? "" : s).replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));

  // ---------- the screens ----------
  // the Cinema draws one shared "HIDE & SEEK: THE MOVIE" picture on all three; each screen gets its own picture now
  scene.traverse((o) => { if (o.isMesh && o.geometry && o.geometry.parameters && o.geometry.parameters.width === 22 && o.geometry.parameters.height === 8.4) o.visible = false; });
  const pleats = canvasTex(512, 256, (g, w, h) => { for (let x = 0; x < w; x += 32) { const gr = g.createLinearGradient(x, 0, x + 32, 0); gr.addColorStop(0, "#5a0c18"); gr.addColorStop(0.5, "#b0182c"); gr.addColorStop(1, "#5a0c18"); g.fillStyle = gr; g.fillRect(x, 0, 32, h); } g.fillStyle = "#d8a63a"; g.fillRect(0, h - 10, w, 10); });
  pleats.wrapS = T.RepeatWrapping; pleats.repeat.set(3, 1);
  const curtainMat = new T.MeshLambertMaterial({ map: pleats });
  const SCR = {};
  KEYS.forEach((k, i) => {
    const [x, y, z] = WH.SCREENS[i];
    const card = canvasTex(1100, 420, () => {});
    const m = new T.Mesh(new T.PlaneGeometry(22, 8.4), basic(card)); m.position.set(WX(x), z, WZ(y + 0.01)); WH.G.main.add(m);
    const cl = new T.Mesh(new T.PlaneGeometry(11.4, 8.9), curtainMat), cr = new T.Mesh(new T.PlaneGeometry(11.4, 8.9), curtainMat);
    [cl, cr].forEach((c) => { c.position.set(0, z - 0.05, WZ(y + 0.12)); WH.G.main.add(c); });
    SCR[k] = { k, x, y, z, m, card, cl, cr, open: 0, info: { state: "off" }, vtex: null, video: null, aspect: 0, cardKey: "" };
    drawCard(SCR[k]);
  });
  function drawCard(s) {
    const i = s.info || {}, key = [i.state, i.title, i.line].join("|");
    if (key === s.cardKey) return; s.cardKey = key;
    repaint(s.card, (g, w, h) => {
      const gr = g.createLinearGradient(0, 0, w, h);
      if (i.state === "paused") { gr.addColorStop(0, "#2a1408"); gr.addColorStop(1, "#1a0c06"); } else { gr.addColorStop(0, "#141a3a"); gr.addColorStop(1, "#3a1430"); }
      g.fillStyle = gr; g.fillRect(0, 0, w, h); g.textAlign = "center";
      if (i.state === "paused") {
        g.fillStyle = "#f2c14e"; g.font = `800 96px ${FONT}`; g.fillText("INTERMISSION", w / 2, h * 0.42);
        g.fillStyle = "#fff"; fit(g, i.title || "", w - 120, 40, 700); g.fillText(i.title || "", w / 2, h * 0.6);
        g.fillStyle = "#e8d8c0"; fit(g, i.line || "", w - 120, 30, 500); g.fillText(i.line || "", w / 2, h * 0.75);
        g.fillStyle = "#f2c14e"; g.font = `700 70px ${FONT}`; g.fillText("♪", w * 0.12, h * 0.5); g.fillText("♫", w * 0.88, h * 0.4);
        return;
      }
      g.fillStyle = "#e8b23a"; g.font = `800 34px ${FONT}`; g.fillText(`SCREEN ${s.k}`, w / 2, 70);
      if (i.state === "off" || !i.title) {
        g.fillStyle = "#fff"; g.font = `800 64px ${FONT}`; g.fillText("Nothing on yet", w / 2, h * 0.5);
        g.fillStyle = "#c8c0e0"; g.font = `500 32px ${FONT}`; g.fillText("Pick a movie at the poster wall in the lobby", w / 2, h * 0.68);
        return;
      }
      g.fillStyle = "#fff"; fit(g, i.title, w - 100, 72, 800); g.fillText(i.title, w / 2, h * 0.5);
      g.fillStyle = "#c8c0e0"; fit(g, i.line || "", w - 100, 32, 500); g.fillText(i.line || "", w / 2, h * 0.68);
    });
  }
  // curtains: closed over an empty screen, open while something is on
  function curtainFrame(s, dt) {
    const want = s.info.state === "off" ? 0 : 1; s.open += (want - s.open) * Math.min(1, dt * 0.8);
    const o = s.open, half = 5.7;
    s.cl.scale.x = 1 - o * 0.78; s.cr.scale.x = 1 - o * 0.78;
    s.cl.position.x = WX(s.x - half * s.cl.scale.x - o * 10.2); s.cr.position.x = WX(s.x + half * s.cr.scale.x + o * 10.2);
  }
  // the picture: the video while a trailer or the movie plays, otherwise the card
  function pictureFrame(s) {
    const i = s.info, v = i.video;
    const live = v && (i.state === "movie" || i.state === "trailer") && v.readyState >= 2;
    if (live) {
      if (s.video !== v) { if (s.vtex) s.vtex.dispose(); s.vtex = new T.VideoTexture(v); s.vtex.encoding = T.sRGBEncoding; s.video = v; }
      if (s.m.material.map !== s.vtex) { s.m.material.map = s.vtex; s.m.material.needsUpdate = true; }
      const a = v.videoWidth && v.videoHeight ? v.videoWidth / v.videoHeight : 16 / 9;
      if (a !== s.aspect) { s.aspect = a; const box = 22 / 8.4; s.m.scale.set(a > box ? 1 : a / box, a > box ? box / a : 1, 1); }
    } else {
      drawCard(s);
      if (s.m.material.map !== s.card) { s.m.material.map = s.card; s.m.material.needsUpdate = true; s.m.scale.set(1, 1, 1); s.aspect = 0; }
    }
  }

  // ---------- house lights: they dim in the room you're in while its trailer or movie plays ----------
  const hemis = []; scene.traverse((o) => { if (o.isHemisphereLight) hemis.push([o, o.intensity]); });
  const sun = WH.sun, sun0 = sun.intensity;
  let dim = 0;
  function lightsFrame(dt, room) {
    const st = room && SCR[room] ? SCR[room].info.state : "";
    const want = st === "movie" || st === "trailer" ? 1 : 0;
    dim += (want - dim) * Math.min(1, dt * 0.7);
    hemis.forEach(([l, i0]) => (l.intensity = i0 * (1 - dim * 0.78)));
    sun.intensity = sun0 * (1 - dim * 0.8);
  }

  // ---------- intermission music (soft, only in the room that's paused) ----------
  let AC = null, musicG = null, musicT = 0;
  function music(on, dt) {
    if (!on && !musicG) return;
    if (on && !AC) { try { AC = new (window.AudioContext || window.webkitAudioContext)(); } catch (e) { return; } }
    if (!AC) return;
    if (!musicG) { musicG = AC.createGain(); musicG.gain.value = 0; musicG.connect(AC.destination); }
    if (AC.state === "suspended") AC.resume().catch(() => {});
    musicG.gain.setTargetAtTime(on ? 0.05 : 0, AC.currentTime, 0.6);
    if (!on) return;
    musicT -= dt; if (musicT > 0) return;
    musicT = 2.4;
    const CH = [[261.6, 329.6, 392], [220, 277.2, 329.6], [196, 246.9, 293.7], [174.6, 220, 261.6]];
    const c = CH[Math.floor(AC.currentTime / 2.4) % CH.length], t0 = AC.currentTime;
    c.forEach((f) => { const o = AC.createOscillator(), g = AC.createGain(); o.type = "sine"; o.frequency.value = f; g.gain.setValueAtTime(0, t0); g.gain.linearRampToValueAtTime(0.5, t0 + 0.4); g.gain.linearRampToValueAtTime(0, t0 + 2.6); o.connect(g); g.connect(musicG); o.start(t0); o.stop(t0 + 2.7); });
  }

  // ---------- seats ----------
  let seat = null, fill = false, hideHeads = false;
  const fov0 = cam.fov;
  const seatTaken = (s) => { let t = false; WH.PEOPLE.forEach((o) => { if (Math.hypot(o.x - WX(s[0]), o.z - WZ(s[1])) < 0.35 && Math.abs(o.h - (s[2] - 0.46)) < 0.6) t = true; }); return t; };
  function nearestSeat() {
    let best = null, bd = 1.0;
    for (const s of WH.SEATS) { if (Math.abs(s[2] - 0.46 - P.f) > 0.9) continue; const d = Math.hypot(s[0] - P.x, s[1] - P.y); if (d < bd) { bd = d; best = s; } }
    return best;
  }
  function sitDown(s) {
    seat = s; window.WH_SITTING = s; WH.yaw = 0; WH.pitch = 0.04; fill = false; hideHeads = false;
    P.vy = 0;
  }
  function standUp() {
    if (!seat) return; const s = seat; seat = null; window.WH_SITTING = null; setFill(false); hideHeads = false; showHeads();
    // step out into the leg room in front of the seat
    P.x = s[0]; P.y = s[1] - 0.62; P.f = s[2] - 0.46; P.vy = 0; P.eye = P.f + 1.6; P.H = 1.7;
  }
  function setFill(on) {
    fill = on; document.body.classList.toggle("cm-fill", on);
    if (!on) { cam.fov = fov0; cam.updateProjectionMatrix(); }
  }
  function showHeads() { WH.PEOPLE.forEach((o) => (o.av.visible = true)); }
  window.WH_AFTER = (dt) => {
    if (!seat) return;
    P.x = seat[0]; P.y = seat[1]; P.f = seat[2] - 0.46; P.vy = 0; P.air = false; P.H = 1.7;
    P.eye = seat[2] + 0.78;
    const s = SCR[roomOf(P.x, P.y)];
    if (fill && s) {
      // aim at the screen and narrow the view so it fills most of yours, with the room still round the edges
      const dx = WX(s.x) - WX(P.x), dz = WZ(s.y) - WZ(P.y), dy = s.z - P.eye, d = Math.hypot(dx, dz);
      WH.yaw = Math.atan2(-dx, -dz); WH.pitch = Math.atan2(dy, d);
      const want = 2 * Math.atan((8.4 / 2) / d) * 180 / Math.PI * 1.18;
      cam.fov += (Math.max(18, Math.min(fov0, want)) - cam.fov) * Math.min(1, dt * 5); cam.updateProjectionMatrix();
    }
    if (hideHeads) { const r = roomOf(P.x, P.y); WH.PEOPLE.forEach((o) => { const ox = o.x + 45, oy = o.z + 30; o.av.visible = !(roomOf(ox, oy) === r && oy < P.y - 0.3); }); }
  };

  // ---------- the poster wall: real posters from your library along the lobby wall ----------
  const posterLoading = canvasTex(256, 384, (g, w, h) => { const gr = g.createLinearGradient(0, 0, 0, h); gr.addColorStop(0, "#2a2f52"); gr.addColorStop(1, "#0b0d1a"); g.fillStyle = gr; g.fillRect(0, 0, w, h); g.fillStyle = "#8c8597"; g.font = `600 22px ${FONT}`; g.textAlign = "center"; g.fillText("Glowfin", w / 2, h / 2); });
  const SLOTS = []; // { m, item }
  // the Cinema's own poster frames along the lobby wall (9 of them) show real posters now, and a second row goes up
  // over the five on the long wall past the janitor's cupboard, with the library sign and the search kiosk in the gap
  scene.traverse((o) => { if (o.isMesh && o.geometry && o.geometry.parameters && o.geometry.parameters.width === 1.75 && o.geometry.parameters.height === 2.5) SLOTS.push({ m: o, item: null, x: o.position.x + 45, z: o.position.y }); });
  SLOTS.sort((a, b) => (a.x > 60) === (b.x > 60) ? a.x - b.x : a.x > 60 ? -1 : 1); // the long wall first
  [69.5, 73, 78.5, 82, 85.5].forEach((x) => {
    const frame = new T.Mesh(new T.BoxGeometry(1.9, 2.62, 0.05), new T.MeshLambertMaterial({ color: 0xc9a24a })); frame.position.set(WX(x), 4.95, WZ(40.175)); WH.G.main.add(frame);
    const m = new T.Mesh(new T.PlaneGeometry(1.75, 2.5), basic(posterLoading)); m.position.set(WX(x), 4.95, WZ(40.27)); WH.G.main.add(m);
    SLOTS.splice(5 + SLOTS.filter((q) => q.top).length, 0, { m, item: null, x, z: 4.95, top: true });
  });
  { const t = canvasTex(400, 560, (g, w, h) => { g.fillStyle = "#0b0d1a"; g.fillRect(0, 0, w, h); g.strokeStyle = "#e8b23a"; g.lineWidth = 8; g.strokeRect(4, 4, w - 8, h - 8); g.textAlign = "center"; g.fillStyle = "#e8b23a"; g.font = `800 64px ${FONT}`; g.fillText("YOUR", w / 2, 120); g.fillText("LIBRARY", w / 2, 190); g.fillStyle = "#fff"; g.font = `500 30px ${FONT}`; ["Newest first,", "then favourites,", "then a few", "surprises."].forEach((l, i) => g.fillText(l, w / 2, 270 + i * 42)); g.fillStyle = "#3fe0e8"; g.font = `600 28px ${FONT}`; g.fillText("Look at one, press E", w / 2, 500); });
    const m = new T.Mesh(new T.PlaneGeometry(1.5, 2.1), basic(t)); m.position.set(WX(75.75), 2.75, WZ(40.24)); WH.G.main.add(m); }
  // the search kiosk under the sign
  const KIOSK = { x: 75.75, y: 41.0 };
  { const body = new T.Mesh(new T.BoxGeometry(0.6, 1.1, 0.45), new T.MeshLambertMaterial({ color: 0x20303a })); body.position.set(WX(KIOSK.x), 0.55, WZ(KIOSK.y)); WH.G.main.add(body);
    const t = canvasTex(320, 220, (g, w, h) => { g.fillStyle = "#0e2a33"; g.fillRect(0, 0, w, h); g.fillStyle = "#3fe0e8"; g.font = `800 44px ${FONT}`; g.textAlign = "center"; g.fillText("SEARCH", w / 2, 64); g.fillStyle = "#fff"; g.font = `500 26px ${FONT}`; g.fillText("any movie or show", w / 2, 112); g.strokeStyle = "#3fe0e8"; g.lineWidth = 5; g.strokeRect(36, 140, w - 72, 50); });
    const sc = new T.Mesh(new T.PlaneGeometry(0.56, 0.38), basic(t)); sc.position.set(WX(KIOSK.x), 1.2, WZ(KIOSK.y + 0.12)); sc.rotation.x = -0.6; WH.G.main.add(sc); }
  const loader = new T.TextureLoader();
  function setPosters(list) {
    (list || []).slice(0, SLOTS.length).forEach((it, i) => {
      const s = SLOTS[i]; if (s.item && s.item.id === it.id) return; s.item = it;
      loader.load(it.url, (t) => { t.encoding = T.sRGBEncoding; t.anisotropy = 4; if (s.item !== it) { t.dispose(); return; } s.m.material.map = t; s.m.material.needsUpdate = true; WH.kick(); }, undefined, () => {});
    });
  }

  // ---------- popcorn ----------
  const COUNTER = { x: 43, y: 46.6 };
  let bucket = 0;
  const popMat = new T.MeshLambertMaterial({ color: 0xfff4c2 }), popGeo = new T.SphereGeometry(0.035, 6, 5);
  const KERN = [];
  for (let i = 0; i < 160; i++) { const m = new T.Mesh(popGeo, popMat); m.visible = false; WH.G.main.add(m); KERN.push({ m, p: [0, 0, 0], v: [0, 0, 0], rest: true, room: "", t: 0 }); }
  let kernI = 0;
  const bucketG = new T.Group();
  { const tx = canvasTex(256, 128, (g, w, h) => { for (let x = 0; x < w; x += 32) { g.fillStyle = (x / 32) % 2 ? "#ffffff" : "#d8283c"; g.fillRect(x, 0, 32, h); } });
    const b = new T.Mesh(new T.CylinderGeometry(0.11, 0.08, 0.2, 14, 1, true), new T.MeshLambertMaterial({ map: tx, side: T.DoubleSide })); bucketG.add(b);
    for (let i = 0; i < 9; i++) { const k = new T.Mesh(popGeo, popMat); k.position.set(Math.cos(i) * 0.06, 0.1 + (i % 3) * 0.015, Math.sin(i * 1.7) * 0.06); k.scale.setScalar(1.3); bucketG.add(k); } }
  bucketG.position.set(0.32, -0.3, -0.55); bucketG.rotation.x = 0.25; cam.add(bucketG); if (!cam.parent) scene.add(cam);
  const throwKernels = (from, dir, mine) => {
    for (let i = 0; i < 6; i++) {
      const k = KERN[kernI++ % KERN.length];
      k.p = [from[0], from[1], from[2]]; k.v = [dir[0] + (Math.random() - 0.5) * 1.4, dir[1] + (Math.random() - 0.5) * 1.4, dir[2] + (Math.random() - 0.5) * 1.0];
      k.rest = false; k.room = roomOf(from[0], from[1]); k.t = 0; k.m.visible = true;
    }
    if (mine) { const h = host(); if (h.pop) h.pop(from.map((v) => +v.toFixed(3)), dir.map((v) => +v.toFixed(3))); }
  };
  function throwPop() {
    if (bucket <= 0) return;
    bucket--;
    const fx = -Math.sin(WH.yaw) * Math.cos(WH.pitch), fy = -Math.cos(WH.yaw) * Math.cos(WH.pitch), fz = Math.sin(WH.pitch);
    throwKernels([P.x + fx * 0.4, P.y + fy * 0.4, P.eye - 0.15], [fx * 7, fy * 7, fz * 7 + 2.2], true);
    if (bucket <= 0) say("That was the last of the popcorn. Get more at the counter.");
  }
  function kernelsFrame(dt) {
    for (const k of KERN) {
      if (!k.m.visible) continue;
      if (!k.rest) {
        k.t += dt; k.v[2] -= 9.8 * dt;
        const nx = k.p[0] + k.v[0] * dt, ny = k.p[1] + k.v[1] * dt, nz = k.p[2] + k.v[2] * dt;
        const fl = WH.supportAt(nx, ny, Math.max(0, k.p[2]) + 0.05);
        if (nz <= fl + 0.035) { k.p = [nx, ny, fl + 0.035]; if (Math.abs(k.v[2]) < 1.2) { k.rest = true; } else { k.v = [k.v[0] * 0.4, k.v[1] * 0.4, Math.abs(k.v[2]) * 0.3]; } }
        else if (ny < 3.3 && k.v[1] < 0 && roomOf(nx, ny)) { k.v[1] = Math.abs(k.v[1]) * 0.3; k.p = [nx, 3.3, nz]; } // bounced off the screen
        else k.p = [nx, ny, nz];
        if (k.t > 8) k.rest = true;
      }
      k.m.position.set(WX(k.p[0]), k.p[2], WZ(k.p[1]));
    }
  }
  // the floor is swept when that screen's movie ends
  const sweep = (room) => KERN.forEach((k) => { if (k.rest && k.room === room) k.m.visible = false; });

  // ---------- what you can use with E ----------
  const ray = new T.Raycaster(), center = new T.Vector2(0, 0);
  function lookTarget() {
    if (seat) return null;
    const out = [];
    // a poster you're looking at, up to 4 m away
    ray.setFromCamera(center, cam); ray.far = 4;
    const hit = ray.intersectObjects(SLOTS.map((s) => s.m), false)[0];
    if (hit) { const s = SLOTS.find((q) => q.m === hit.object); if (s && s.item) out.push({ d: hit.distance, label: `<kbd>E</kbd>Look at ${esc(s.item.title)}`, act: () => { const h = host(); if (h.pick) h.pick(s.item.id); } }); }
    if (P.f < 0.5) {
      const dk = Math.hypot(P.x - KIOSK.x, P.y - KIOSK.y); if (dk < 1.5) out.push({ d: dk, label: "<kbd>E</kbd>Search for a movie or show", act: () => { const h = host(); if (h.kiosk) h.kiosk(); } });
      const dc = Math.hypot((P.x - COUNTER.x) / 3.5, P.y - COUNTER.y); if (dc < 1.2 && P.y > 45.6) out.push({ d: dc, label: bucket > 0 ? `<kbd>E</kbd>Top up your popcorn (${bucket} throws left)` : "<kbd>E</kbd>Grab a popcorn bucket", act: () => { if (host().popOff) return say("The host turned popcorn throwing off."); bucket = 30; say("Click to throw popcorn. 30 throws in the bucket."); } });
      const dd = Math.hypot(P.x - 45, P.y - 58.9); if (dd < 2.6) out.push({ d: dd, label: "<kbd>E</kbd>Back out to the Boardwalk", act: () => { const h = host(); if (h.go) h.go("boardwalk"); } });
    }
    const s = nearestSeat(); if (s) { const d = Math.hypot(s[0] - P.x, s[1] - P.y); out.push({ d: d + 0.5, label: seatTaken(s) ? "Someone is sitting here" : "<kbd>E</kbd>Sit down", act: seatTaken(s) ? null : () => sitDown(s) }); }
    out.sort((a, b) => a.d - b.d); return out[0] || null;
  }
  let target = null;
  const say = (t) => { const h = host(); if (h.toast) h.toast(t); };
  // E, and the keys you use from your seat (caught before the Cinema's own keys: F is full screen and Space is jump when standing)
  window.addEventListener("keydown", (e) => {
    if (e.ctrlKey || e.metaKey || e.repeat) return;
    const typing = document.activeElement && /INPUT|TEXTAREA/.test(document.activeElement.tagName); if (typing) return;
    if (e.code === "KeyE") { e.preventDefault(); if (seat) standUp(); else if (target && target.act) target.act(); return; }
    if (!seat) return;
    const room = roomOf(P.x, P.y), s = SCR[room], i = s ? s.info : {};
    const stop = () => { e.preventDefault(); e.stopImmediatePropagation(); };
    if (e.code === "KeyF") { stop(); setFill(!fill); return; }
    if (e.code === "KeyH") { stop(); hideHeads = !hideHeads; if (!hideHeads) showHeads(); return; }
    if (e.code === "Space") { stop(); if (s && i.title) { const h = host(); if (h.screen) h.screen(room, i.state === "paused" ? "play" : "pause"); } return; }
    if (e.code === "KeyS" && i.state === "trailer") { stop(); const h = host(); if (h.screen) h.screen(room, "skip"); return; }
    if (["KeyW", "KeyA", "KeyS", "KeyD", "ArrowUp", "ArrowDown", "Escape"].includes(e.code)) { stop(); standUp(); }
  }, true);
  window.addEventListener("mousedown", (e) => { if (e.button === 0 && bucket > 0 && document.pointerLockElement) throwPop(); });

  // ---------- every frame (after the Cinema has moved you) ----------
  let lastT = performance.now(), wasOn = {};
  const tick = () => {
    const now = performance.now(), dt = Math.min(0.05, (now - lastT) / 1000); lastT = now;
    const room = roomOf(P.x, P.y);
    KEYS.forEach((k) => { const s = SCR[k]; curtainFrame(s, dt); pictureFrame(s); const on = s.info.state !== "off"; if (wasOn[k] && !on) sweep(k); wasOn[k] = on; });
    lightsFrame(dt, room);
    music(!!(room && SCR[room].info.state === "paused"), dt);
    kernelsFrame(dt);
    bucketG.visible = bucket > 0 && !fill;
    target = lookTarget();
    setHtml(promptEl, target ? target.label : "");
    const i = room ? SCR[room].info : null;
    setHtml(keysEl, seat ? ["<span><kbd>F</kbd>" + (fill ? "back to the room" : "fill the screen") + "</span>", "<span><kbd>H</kbd>" + (hideHeads ? "show heads" : "hide heads") + "</span>", bucket > 0 ? "<span><kbd>Click</kbd>throw popcorn</span>" : "", i && i.title ? `<span><kbd>Space</kbd>${i.state === "paused" ? "carry on" : "pause"}</span>` : "", i && i.state === "trailer" ? "<span><kbd>S</kbd>skip trailers</span>" : "", "<span><kbd>E</kbd>stand up</span>"].join("") : "");
    setHtml(pillEl, room && i ? esc(`Screen ${room}` + (i.title ? ` · ${i.state === "trailer" ? "trailers before " : ""}${i.title}${i.state === "paused" ? " · intermission" : ""}` : " · nothing on")) : bucket > 0 ? esc(`Popcorn · ${bucket} throws left`) : "");
    requestAnimationFrame(tick);
  };
  requestAnimationFrame(tick);

  // ---------- warm-up: draw everything that only shows later once now, so nothing has to be prepared mid-walk ----------
  function warm() {
    try {
      const vis = KERN.slice(0, 1).map((k) => (k.m.visible = true, k)); bucketG.visible = true;
      WH.renderer.compile(scene, cam); WH.render();
      vis.forEach((k) => (k.m.visible = false)); bucketG.visible = false;
    } catch (e) {}
  }
  warm();

  // ---------- what the Lobby page can ask for (added to the Cinema's own GF_CINEMA) ----------
  const me0 = API.me;
  Object.assign(API, {
    me: () => Object.assign(me0(), { scr: roomOf(P.x, P.y), sit: seat ? 0 : -1, cr: seat ? 1 : me0().cr }),
    // screens: { "1": { state: "off" | "wait" | "loading" | "trailer" | "movie" | "paused", title, line, video } }
    setScreens(map) { KEYS.forEach((k) => { const v = map && map[k]; SCR[k].info = v || { state: "off" }; }); WH.kick(); },
    setPosters,
    throwFrom(from, dir) { if (Array.isArray(from) && Array.isArray(dir)) throwKernels(from, dir, false); },
    arrive() { standUp(); P.x = 45; P.y = 57.6; P.f = 0; P.vy = 0; P.eye = 1.6; WH.yaw = 0; WH.pitch = -0.03; WH.kick(); },
    warm,
  });
})();
