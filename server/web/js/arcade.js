/* Glowfin Lobby: the Tidepool Arcade (see web/arcade.html). Made from the design demo by build_web.py. */
"use strict";
(() => {
  const T = THREE, $ = (s) => document.querySelector(s);
  const FONT = '"Glowfin Lexend", system-ui, sans-serif';
  // In the Lobby this page sits in a frame; GF_ARCADE_HOST is the Lobby page (doors, chat, emotes, the saved wallet)
  const host = () => { try { return (window.parent !== window && window.parent.GF_ARCADE_HOST) || {}; } catch (e) { return {}; } };
  const IN_LOBBY = !!host().ready; if (IN_LOBBY) document.body.classList.add("lobby");
  const cv = $("#c");
  if (!window.WebGLRenderingContext) { $("#ldT").textContent = "This demo needs a browser with 3D turned on."; return; }
  const R = new T.WebGLRenderer({ canvas: cv, antialias: true, powerPreference: "high-performance" });
  R.setPixelRatio(Math.min(devicePixelRatio || 1, 1.5)); R.outputEncoding = T.sRGBEncoding;
  const S = new T.Scene(); S.background = new T.Color("#07081a"); S.fog = new T.Fog("#07081a", 26, 46);
  const cam = new T.PerspectiveCamera(70, 1, 0.02, 80); cam.rotation.order = "YXZ";
  const resize = () => { R.setSize(innerWidth, innerHeight, false); cam.aspect = innerWidth / innerHeight; cam.updateProjectionMatrix(); };
  addEventListener("resize", resize); resize();

  // ---------- little helpers ----------
  const tex = (w, h, draw, rep) => { const c = document.createElement("canvas"); c.width = w; c.height = h; const g = c.getContext("2d"); draw(g, w, h); const t = new T.CanvasTexture(c); t.encoding = T.sRGBEncoding; t.anisotropy = 4; if (rep) { t.wrapS = t.wrapT = T.RepeatWrapping; t.repeat.set(rep[0], rep[1]); } t.userData = { c, g }; return t; };
  const lam = (c, e) => new T.MeshLambertMaterial({ color: c, emissive: e || "#000000" });
  const phong = (c, sh, e) => new T.MeshPhongMaterial({ color: c, shininess: sh || 60, emissive: e || "#000000" });
  const glow = (c) => new T.MeshBasicMaterial({ color: c, toneMapped: false });
  const add = (m, x, y, z, p) => { m.position.set(x, y, z); (p || S).add(m); return m; };
  const box = (w, h, d, mat, x, y, z, p) => add(new T.Mesh(new T.BoxGeometry(w, h, d), mat), x, y, z, p);
  const textTex = (lines, o = {}) => tex(o.w || 512, o.h || 128, (g, w, h) => {
    if (o.bg) { g.fillStyle = o.bg; g.fillRect(0, 0, w, h); }
    g.textAlign = "center"; g.textBaseline = "middle";
    lines.forEach(([s, size, col, wt, y, gl]) => { g.font = `${wt || 700} ${size}px ${FONT}`; if (gl) { g.shadowColor = gl; g.shadowBlur = size * 0.35; } g.fillStyle = col; g.fillText(s, w / 2, h * y); g.shadowBlur = 0; });
  });
  const sign = (lines, w, h, o, x, y, z, ry, p) => { const t = textTex(lines, o); const m = new T.Mesh(new T.PlaneGeometry(w, h), new T.MeshBasicMaterial({ map: t, transparent: !o.bg, toneMapped: false, depthWrite: !!o.bg })); m.rotation.y = ry || 0; return add(m, x, y, z, p); };
  const COLL = []; // [x1, z1, x2, z2] blocks for walking
  const block = (x1, z1, x2, z2) => COLL.push([Math.min(x1, x2), Math.min(z1, z2), Math.max(x1, x2), Math.max(z1, z2)]);
  const USE = []; // things you can press E at: {x, z, r, label, act}
  const PILL = [], HANG = [], BALL2 = [], CABS = [], CLAW = {}, FOUNT = {};
  const SLUSH = (() => { const c = document.createElement("canvas"); c.width = 256; c.height = 64; const g = c.getContext("2d"); for (let x = 0; x < 256; x++) { g.fillStyle = `hsl(${x < 128 ? 200 + Math.sin(x / 10) * 20 : 330 + Math.sin(x / 10) * 20},90%,${55 + Math.sin(x / 6) * 8}%)`; g.fillRect(x, 0, 1, 64); } const t = new T.CanvasTexture(c); t.wrapS = T.RepeatWrapping; t.encoding = T.sRGBEncoding; return t; })();

  // ---------- sounds (made on the fly, no files) ----------
  let AC = null, MUTED = false; const audio = () => { if (MUTED) return null; if (!AC) try { AC = new (window.AudioContext || window.webkitAudioContext)(); } catch (e) {} return AC; };
  const beep = (f, d, type, vol, slide) => { const a = AC; if (!a) return; const o = a.createOscillator(), g = a.createGain(); o.type = type || "sine"; o.frequency.value = f; if (slide) o.frequency.exponentialRampToValueAtTime(slide, a.currentTime + d); g.gain.value = vol || 0.08; g.gain.exponentialRampToValueAtTime(0.0001, a.currentTime + d); o.connect(g).connect(a.destination); o.start(); o.stop(a.currentTime + d); };
  const clink = () => { beep(2400 + Math.random() * 900, 0.08, "triangle", 0.035); beep(3600 + Math.random() * 700, 0.05, "sine", 0.02); };
  const thock = (v) => beep(180 + Math.random() * 40, 0.07, "triangle", Math.min(0.12, 0.03 + v * 0.03));
  const ding = (n) => { [0, 1, 2].slice(0, n).forEach((k) => setTimeout(() => beep(880 * Math.pow(1.26, k), 0.18, "square", 0.04), k * 90)); };
  let rollG = null; const rollSound = (v) => { const a = AC; if (!a) return; if (!rollG) { const n = a.createBufferSource(), b = a.createBuffer(1, a.sampleRate, a.sampleRate), d = b.getChannelData(0); for (let i = 0; i < d.length; i++) d[i] = Math.random() * 2 - 1; n.buffer = b; n.loop = true; const f = a.createBiquadFilter(); f.type = "lowpass"; f.frequency.value = 260; rollG = a.createGain(); rollG.gain.value = 0; n.connect(f).connect(rollG).connect(a.destination); n.start(); } rollG.gain.value = Math.min(0.12, v * 0.035); };

  // ---------- HUD ----------
  const ME = { tickets: 0, tokens: 30, prizes: [], best: {}, fountain: "", mode: "walk", st: null };
  // Everything you win is kept on your account: in Glowfin, Tower saves it for your Jellyfin user; in this demo, this browser keeps it.
  const SAVE_KEY = "tidepool-demo-v1";
  const takeWallet = (d) => { if (d && typeof d === "object") Object.assign(ME, { tickets: d.tickets | 0, tokens: d.tokens == null ? 30 : d.tokens | 0, prizes: Array.isArray(d.prizes) ? d.prizes.map(String) : [], best: d.best && typeof d.best === "object" ? d.best : {}, fountain: String(d.fountain || "") }); };
  let walletOk = !IN_LOBBY; // in the Lobby nothing is saved until Tower has answered, so an empty wallet never overwrites yours
  if (!IN_LOBBY) { try { takeWallet(JSON.parse(localStorage.getItem(SAVE_KEY) || "null")); } catch (e) {} }
  const loadWallet = (tries) => { const h = host(); if (!h.wallet) { walletOk = true; return; } Promise.resolve(h.wallet()).then((d) => { takeWallet(d && d.wallet); walletOk = true; $("#tN").textContent = ME.tickets; $("#kN").textContent = ME.tokens; }).catch(() => { if (tries < 5) setTimeout(() => loadWallet(tries + 1), 3000 * (tries + 1)); }); };
  if (IN_LOBBY) loadWallet(0);
  let saveT = 0; const save = () => { if (!walletOk) return; clearTimeout(saveT); saveT = setTimeout(() => { const w = { tickets: ME.tickets, tokens: ME.tokens, prizes: ME.prizes, best: ME.best, fountain: ME.fountain }; const h = host(); if (h.wallet) Promise.resolve(h.wallet(w)).catch(() => {}); else try { localStorage.setItem(SAVE_KEY, JSON.stringify(w)); } catch (e) {} const el = $("#saved"); if (el) { el.textContent = "Saved to your account"; el.classList.add("on"); setTimeout(() => el.classList.remove("on"), 1400); } }, 400); };
  const today = () => { const d = new Date(); return `${d.getFullYear()}-${d.getMonth() + 1}-${d.getDate()}`; };
  let toastT = 0; const toast = (s, ms) => { const el = $("#toast"); el.innerHTML = s; el.style.opacity = 1; clearTimeout(toastT); toastT = setTimeout(() => (el.style.opacity = 0), ms || 2400); };
  const hudT = () => { $("#tN").textContent = ME.tickets; $("#kN").textContent = ME.tokens; save(); };
  const keysFor = { walk: "<kbd>W A S D</kbd>walk <kbd>mouse</kbd>look <kbd>E</kbd>play", ride: "<kbd>E</kbd>hop off", show: "", lane: "<kbd>mouse</kbd>line up · hold <kbd>click</kbd> + push forward to roll · or hold <kbd>Space</kbd> · <kbd>E</kbd>step away", push: "<kbd>mouse</kbd>/<kbd>A D</kbd>move the chute · <kbd>click</kbd>/<kbd>Space</kbd>drop a coin · <kbd>E</kbd>step away" };
  const setKeys = () => ($("#keys").innerHTML = keysFor[ME.mode]);

  // ================= THE HALL =================
  // 32 m by 24 m, door in the middle of the front wall (z = +12) back out to the Boardwalk.
  const HW = 16, HD = 12, HH = 6.2;
  const carpet = tex(512, 512, (g) => { // classic 80s arcade carpet: neon planets, zigzags, triangles and squiggles on black
    g.fillStyle = "#06051a"; g.fillRect(0, 0, 512, 512);
    const C = ["#ff3bb0", "#25e8ff", "#ffe23a", "#5bff6a", "#a06bff", "#ff7a2a"];
    let s = 11; const rnd = () => ((s = (s * 16807) % 2147483647) - 1) / 2147483646;
    for (let i = 0; i < 70; i++) { const x = rnd() * 512, y = rnd() * 512, c = C[i % 6], k = i % 7; g.strokeStyle = c; g.fillStyle = c; g.lineWidth = 4; g.lineJoin = "round"; g.save(); g.translate(x, y); g.rotate(rnd() * 6.28);
      if (k === 0) { g.beginPath(); g.arc(0, 0, 13, 0, 7); g.stroke(); g.beginPath(); g.ellipse(0, 0, 24, 6, 0.3, 0, 7); g.stroke(); }
      else if (k === 1) { g.beginPath(); g.moveTo(-24, -6); for (let a = 0; a < 6; a++) g.lineTo(-24 + a * 9 + 4, a % 2 ? -6 : 6); g.stroke(); }
      else if (k === 2) { g.beginPath(); g.moveTo(0, -14); g.lineTo(13, 10); g.lineTo(-13, 10); g.closePath(); g.stroke(); }
      else if (k === 3) { g.beginPath(); for (let a = 0; a < 30; a++) g.lineTo(a * 1.6 - 24, Math.sin(a * 0.6) * 6); g.stroke(); }
      else if (k === 4) { g.beginPath(); g.moveTo(-4, -16); g.lineTo(6, -2); g.lineTo(-2, -2); g.lineTo(6, 16); g.lineTo(-8, 0); g.lineTo(0, 0); g.closePath(); g.fill(); }
      else if (k === 5) { g.fillRect(-2, -10, 4, 20); g.fillRect(-10, -2, 20, 4); }
      else { g.beginPath(); g.arc(0, 0, 5, 0, 7); g.fill(); g.beginPath(); g.arc(12, 6, 3, 0, 7); g.fill(); }
      g.restore(); }
  }, [10, 7.5]);
  const floor = new T.Mesh(new T.PlaneGeometry(HW * 2, HD * 2), new T.MeshLambertMaterial({ map: carpet })); floor.rotation.x = -Math.PI / 2; S.add(floor);
  const wallT = tex(256, 256, (g) => { const gr = g.createLinearGradient(0, 0, 0, 256); gr.addColorStop(0, "#14123a"); gr.addColorStop(1, "#1d1846"); g.fillStyle = gr; g.fillRect(0, 0, 256, 256); g.strokeStyle = "rgba(255,255,255,.05)"; for (let x = 0; x < 256; x += 32) { g.beginPath(); g.moveTo(x, 0); g.lineTo(x, 256); g.stroke(); } }, [8, 1]);
  const wallM = new T.MeshLambertMaterial({ map: wallT });
  box(HW * 2, HH, 0.3, wallM, 0, HH / 2, -HD - 0.15); box(0.3, HH, HD * 2, wallM, -HW - 0.15, HH / 2, 0); box(0.3, HH, HD * 2, wallM, HW + 0.15, HH / 2, 0);
  box(HW - 1.6, HH, 0.3, wallM, -(HW + 1.6) / 2, HH / 2, HD + 0.15); box(HW - 1.6, HH, 0.3, wallM, (HW + 1.6) / 2, HH / 2, HD + 0.15); box(3.2, HH - 3, 0.3, wallM, 0, 3 + (HH - 3) / 2, HD + 0.15);
  block(-HW - 1, -HD - 1, HW + 1, -HD); block(-HW - 1, -HD, -HW, HD); block(HW, -HD, HW + 1, HD); block(-HW, HD, -1.6, HD + 1); block(1.6, HD, HW, HD + 1);
  const ceil = new T.Mesh(new T.PlaneGeometry(HW * 2, HD * 2), lam("#0c0b22")); ceil.rotation.x = Math.PI / 2; ceil.position.y = HH; S.add(ceil);
  // ceiling trusses with little lights
  for (let z = -9; z <= 9; z += 6) { box(HW * 2, 0.25, 0.25, lam("#2a2850"), 0, HH - 0.5, z); for (let x = -14; x <= 14; x += 4) box(0.18, 0.18, 0.18, glow(["#ff5bd0", "#3fe0e8", "#ffd84a"][(x / 4 + z / 6 + 9) % 3 | 0]), x, HH - 0.68, z); }
  // neon strips along the walls (top and skirting)
  const strip = (w, d, c, x, y, z) => box(w, 0.06, d, glow(c), x, y, z);
  [["#ff5bd0", 4.6], ["#3fe0e8", 0.12]].forEach(([c, y]) => { strip(HW * 2, 0.05, c, 0, y, -HD + 0.02); strip(0.05, HD * 2, c, -HW + 0.02, y, 0); strip(0.05, HD * 2, c, HW - 0.02, y, 0); strip(HW - 1.6, 0.05, c, -(HW + 1.6) / 2, y, HD - 0.02); strip(HW - 1.6, 0.05, c, (HW + 1.6) / 2, y, HD - 0.02); });
  // doors back out to the Boardwalk, with the night outside
  { const night = tex(256, 256, (g) => { const gr = g.createLinearGradient(0, 0, 0, 256); gr.addColorStop(0, "#0b1440"); gr.addColorStop(0.7, "#2a2060"); gr.addColorStop(1, "#5a3a3a"); g.fillStyle = gr; g.fillRect(0, 0, 256, 256); g.fillStyle = "#ffd9a8"; for (let i = 0; i < 14; i++) g.fillRect(i * 19 + 4, 196 + (i % 3) * 6, 5, 5); g.fillStyle = "#fff"; for (let i = 0; i < 30; i++) g.fillRect(Math.random() * 256, Math.random() * 150, 1.5, 1.5); });
    const d = new T.Mesh(new T.PlaneGeometry(3.2, 3), new T.MeshBasicMaterial({ map: night, toneMapped: false })); d.rotation.y = Math.PI; add(d, 0, 1.5, HD + 0.32);
    box(0.08, 3, 0.1, lam("#8a7a5a"), 0, 1.5, HD + 0.1);
    sign([["OUT TO THE BOARDWALK", 64, "#7cff7a", 700, 0.5, "#7cff7a"]], 2.6, 0.45, { w: 1024, h: 180 }, 0, 3.35, HD - 0.05, Math.PI);
    USE.push({ x: 0, z: HD - 0.6, r: 1.4, label: "Back out to the Boardwalk", act: () => { const h = host(); if (h.go) { leaveGame(); h.go("boardwalk"); } else toast("This door goes back out to the Boardwalk in the Glowfin Lobby."); } }); }
  // zone signs hanging from the ceiling
  const hang = (txt, col, x, z, ry, w) => { const s = sign([[txt, 110, "#ffffff", 800, 0.52, col]], w || 4.2, 0.95, { w: 1024, h: 230 }, x, 3.9, z, ry || 0); [-1, 1].forEach((k) => box(0.02, HH - 4.4, 0.02, lam("#555"), x + Math.cos(ry || 0) * k * (w || 4.2) * 0.4, 4.4 + (HH - 4.4) / 2, z - Math.sin(ry || 0) * k * (w || 4.2) * 0.4)); return s; };
  hang("SHELL ROLL", "#ff8a4a", -12, -5.6, 0, 4.6);
  hang("DOUBLOON DROP", "#ffd84a", -0.5, -1.7, 0, 5.2);
  hang("PRIZES", "#7cff7a", 13.2, 8.2, -Math.PI / 2, 3.6);

  const LIGHTS = [["#ffb87a", 1.2, 14, -12, 4.4, -8.5], ["#ffe6a0", 1.25, 13, -0.5, 4.4, -4.5], ["#c9a6ff", 0.9, 14, 10.5, 4.4, -6], ["#9fffd0", 0.9, 12, 12.5, 4.0, 8], ["#ff9ad8", 0.8, 14, -9, 4.2, 6], ["#9ae6ff", 0.7, 12, 3, 4.2, 6]];
  LIGHTS.forEach(([c, i, d, x, y, z]) => { const l = new T.PointLight(c, i, d, 1.6); l.position.set(x, y, z); S.add(l); });
  S.add(new T.HemisphereLight("#8f9cff", "#2a1846", 0.55)); S.add(new T.AmbientLight("#ffffff", 0.18));

  // ================= SHELL ROLL (skee ball lanes) =================
  // Lane frame: x across, z = 0 at the foul line, the lane climbs away from you towards -z.
  const SR = { lanes: [], r: 0.034, W: 0.40, tan: Math.tan(8 * Math.PI / 180), zH0: -2.25, zH1: -2.6, HUMP: 0.175, zB: -2.68, L: 1.15, C: 0.52, s: Math.sin(35 * Math.PI / 180), c: Math.cos(35 * Math.PI / 180), y0: 0.80 };
  SR.base = (z) => SR.y0 + -z * SR.tan;
  SR.yb = SR.base(SR.zB) - 0.03;
  SR.RINGS = [[0.37, 10], [0.285, 20], [0.205, 30], [0.13, 40]];
  SR.HOLES = [{ u: 0, v: SR.C - 0.3275, p: 10 }, { u: 0, v: SR.C - 0.245, p: 20 }, { u: 0, v: SR.C - 0.1675, p: 30 }, { u: 0, v: SR.C - 0.086, p: 40 }, { u: 0, v: SR.C, p: 50 }, { u: -0.30, v: 0.98, p: 100 }, { u: 0.30, v: 0.98, p: 100 }];
  SR.RIMN = 0.016; SR.TUBE = 0.012;
  const toB = (p) => { const y = p.y - SR.yb, z = p.z - SR.zB; return [p.x, y * SR.s - z * SR.c, y * SR.c + z * SR.s]; };
  const boardT = tex(512, 736, (g, w, h) => {
    const U = (u) => (u + SR.W) / (2 * SR.W) * w, V = (v) => (1 - v / SR.L) * h, K = w / (2 * SR.W);
    g.fillStyle = "#1a2a5a"; g.fillRect(0, 0, w, h);
    const ringC = ["#2a6fd6", "#ff5bd0", "#ffd84a", "#3fe0e8"];
    SR.RINGS.forEach(([rr], i) => { g.fillStyle = i % 2 ? "#22336e" : "#1c2b60"; g.beginPath(); g.arc(U(0), V(SR.C), rr * K, 0, 7); g.fill(); g.strokeStyle = ringC[i]; g.lineWidth = 6; g.stroke(); });
    SR.HOLES.forEach((hh) => { g.fillStyle = "#05060f"; g.beginPath(); g.arc(U(hh.u), V(hh.v), (hh.p === 50 ? 0.045 : hh.p === 100 ? 0.042 : 0.04) * K, 0, 7); g.fill(); g.font = `800 ${hh.p === 100 ? 26 : 22}px ${FONT}`; g.textAlign = "center"; g.fillStyle = hh.p === 100 ? "#ff5bd0" : "#ffffff"; g.fillText(String(hh.p), U(hh.u), V(hh.v) - (hh.p === 50 ? 0.075 : hh.p === 100 ? 0.075 : 0.054) * K + 8); });
    g.fillStyle = "#05060f"; g.fillRect(U(-0.36), V(0.05), 0.72 * K, 0.05 * K); g.fillStyle = "#ffd84a"; g.font = `800 26px ${FONT}`; g.textAlign = "center"; g.fillText("10", U(0), V(0.075) + 9);
  });
  const woodT = tex(128, 512, (g, w, h) => { g.fillStyle = "#c48a52"; g.fillRect(0, 0, w, h); for (let x = 0; x < w; x += 16) { g.fillStyle = `rgba(90,50,20,${0.12 + (x % 48) / 400})`; g.fillRect(x, 0, 2, h); } for (let i = 0; i < 90; i++) { g.fillStyle = "rgba(80,40,10,.12)"; g.fillRect(Math.random() * w, Math.random() * h, 1, 20 + Math.random() * 50); } g.fillStyle = "rgba(255,255,255,.5)"; g.fillRect(0, h - 10, w, 4); });
  const ballT = tex(128, 64, (g, w, h) => { g.fillStyle = "#ff8a4a"; g.fillRect(0, 0, w, h); g.fillStyle = "#ffd0a0"; g.fillRect(0, h * 0.42, w, h * 0.16); g.fillRect(w * 0.48, 0, w * 0.08, h); });
  const ballGeo = new T.SphereGeometry(SR.r, 18, 12), ballMat = phong("#ffffff", 80); ballMat.map = ballT;
  const netT = tex(128, 128, (g, w, h) => { g.strokeStyle = "rgba(210,220,255,.55)"; g.lineWidth = 2; for (let i = -128; i < 256; i += 16) { g.beginPath(); g.moveTo(i, 0); g.lineTo(i + 128, 128); g.stroke(); g.beginPath(); g.moveTo(i + 128, 0); g.lineTo(i, 128); g.stroke(); } }, [3, 3]);
  const netM = new T.MeshBasicMaterial({ map: netT, transparent: true, depthWrite: false, side: T.DoubleSide });

  function scoreTex(L) { const t = tex(256, 128, () => {}); L.scr = t; drawScore(L); return t; }
  function drawScore(L) { const g = L.scr.userData.g; g.fillStyle = "#06070f"; g.fillRect(0, 0, 256, 128); g.textAlign = "center"; g.fillStyle = "#ff8a4a"; g.font = `800 64px ${FONT}`; g.shadowColor = "#ff8a4a"; g.shadowBlur = 16; g.fillText(String(L.score).padStart(3, "0"), 128, 64); g.shadowBlur = 0; g.font = `600 20px ${FONT}`; g.fillStyle = "#b9bdd8"; g.fillText(L.inPlay ? `BALLS ${L.left}` : L.last != null ? `LAST ${L.last}` : "PRESS E TO PLAY", 128, 106); L.scr.needsUpdate = true; }

  function makeLane(i, x0, zf) {
    const G = new T.Group(); G.position.set(x0, 0, zf); S.add(G);
    const L = { i, G, x0, zf, balls: [], score: 0, left: 9, inPlay: false, last: null, best: 0, bulbs: null, flash: 0 };
    // body: dark cabinet sides with lit stripes, wooden lane, hump, gutter trough, the target board in a net cage
    const side = lam("#1b1c3a"), trim = glow(["#ff8a4a", "#3fe0e8", "#ff5bd0", "#ffd84a", "#7cff7a", "#9b7bff"][i % 6]);
    const len = -SR.zB + 1.3;
    [-1, 1].forEach((k) => { box(0.08, 1.05, len, side, k * 0.48, 0.52, -len / 2 + 0.3, G); box(0.02, 0.04, len, trim, k * 0.52, 1.0, -len / 2 + 0.3, G); });
    box(0.88, 0.75, 0.3, side, 0, 0.375, 0.15, G);
    const lane = new T.Mesh(new T.PlaneGeometry(SR.W * 2, -SR.zH0 / Math.cos(8 * Math.PI / 180)), new T.MeshLambertMaterial({ map: woodT })); lane.rotation.x = -Math.PI / 2 + 8 * Math.PI / 180; lane.position.set(0, (SR.base(0) + SR.base(SR.zH0)) / 2, SR.zH0 / 2); G.add(lane);
    // slope underneath
    const under = new T.Mesh(new T.BoxGeometry(SR.W * 2, 0.06, -SR.zH0 / Math.cos(8 * Math.PI / 180)), side); under.rotation.x = 8 * Math.PI / 180; under.position.set(0, (SR.base(0) + SR.base(SR.zH0)) / 2 - 0.035, SR.zH0 / 2); G.add(under);
    box(SR.W * 2, 0.75, 2.6, side, 0, 0.375, -1.3, G);
    // the ramp at the top of the lane: curves up and stops sharp, so a good roll jumps into the rings
    const hg = new T.PlaneGeometry(SR.W * 2, 1, 1, 10); hg.rotateX(-Math.PI / 2); const hp = hg.attributes.position;
    for (let k = 0; k < hp.count; k++) { const s = 0.5 - hp.getZ(k), z = SR.zH0 - s * (SR.zH0 - SR.zH1); hp.setZ(k, z); hp.setY(k, SR.base(z) + SR.HUMP * s * s); } hg.computeVertexNormals();
    G.add(new T.Mesh(hg, new T.MeshLambertMaterial({ map: woodT })));
    box(SR.W * 2, 0.5, 0.02, side, 0, SR.base(SR.zH1) + SR.HUMP - 0.25, SR.zH1 - 0.01, G);
    box(SR.W * 2, 0.3, 0.16, lam("#05060f"), 0, SR.base(-2.675) - 0.4, -2.675, G);
    // the target board in its own frame: local y climbs the board, local z sticks out of it
    const B = new T.Group(); B.position.set(0, SR.yb, SR.zB); B.rotation.x = -(Math.PI / 2 - 35 * Math.PI / 180); G.add(B);
    add(new T.Mesh(new T.PlaneGeometry(SR.W * 2, SR.L), new T.MeshLambertMaterial({ map: boardT })), 0, SR.L / 2, 0, B);
    box(SR.W * 2 + 0.1, SR.L + 0.1, 0.04, side, 0, SR.L / 2, -0.03, B);
    const RC = ["#2a6fd6", "#ff5bd0", "#ffd84a", "#3fe0e8"];
    SR.RINGS.forEach(([rr], k) => add(new T.Mesh(new T.TorusGeometry(rr, SR.TUBE, 8, 56), phong(RC[k], 90, RC[k] === "#ffd84a" ? "#3a2a00" : "#101030")), 0, SR.C, SR.RIMN, B));
    [-0.30, 0.30].forEach((u) => add(new T.Mesh(new T.TorusGeometry(0.058, SR.TUBE, 8, 24), phong("#ff5bd0", 90, "#300020")), u, 0.98, SR.RIMN, B));
    // cage: side glass, net over the top, back wall with the marquee and the score screen
    const cage = new T.Group(); G.add(cage);
    [-1, 1].forEach((k) => { const n = new T.Mesh(new T.PlaneGeometry(1.35, 1.25), netM); n.rotation.y = Math.PI / 2; n.position.set(k * 0.44, SR.yb + 0.55, SR.zB - 0.55); cage.add(n); });
    const top = new T.Mesh(new T.PlaneGeometry(0.88, 1.3), netM); top.rotation.x = -Math.PI / 2 + 0.25; top.position.set(0, SR.yb + 1.05, SR.zB - 0.55); cage.add(top);
    box(0.96, 2.1, 0.12, side, 0, SR.yb + 0.9, SR.zB - 1.06, G);
    sign([["SHELL ROLL", 120, "#ffffff", 800, 0.52, ["#ff8a4a", "#3fe0e8", "#ff5bd0", "#ffd84a", "#7cff7a", "#9b7bff"][i % 6]]], 0.92, 0.26, { w: 1024, h: 290, bg: "#0b0a26" }, 0, SR.yb + 1.78, SR.zB - 0.99, 0, G);
    const sc = new T.Mesh(new T.PlaneGeometry(0.5, 0.25), new T.MeshBasicMaterial({ map: scoreTex(L), toneMapped: false })); sc.position.set(0, SR.yb + 1.47, SR.zB - 0.99); G.add(sc);
    sign([[`LANE ${i + 1}`, 60, "#b9bdd8", 700, 0.5]], 0.4, 0.1, { w: 512, h: 128, bg: "#1b1c3a" }, 0, 0.62, 0.305, 0, G);
    // chasing bulbs up both sides of the lane
    const pts = []; for (let k = 0; k < 14; k++) [-0.52, 0.52].forEach((x) => pts.push([x, 1.04, 0.2 - k * 0.27]));
    const im = new T.InstancedMesh(new T.SphereGeometry(0.022, 8, 6), new T.MeshBasicMaterial({ toneMapped: false }), pts.length); const o = new T.Object3D();
    pts.forEach((p, k) => { o.position.set(...p); o.updateMatrix(); im.setMatrixAt(k, o.matrix); im.setColorAt(k, new T.Color("#ffd84a")); }); G.add(im); L.bulbs = im; L.nb = pts.length;
    // ball return tray at the front: 9 balls wait here
    box(0.56, 0.05, 0.16, lam("#0b0a26"), 0, 0.77, 0.2, G);
    for (let k = 0; k < 9; k++) { const m = new T.Mesh(ballGeo, ballMat); G.add(m); const b = { m, p: new T.Vector3(), v: new T.Vector3(), st: "tray", t: 0, k }; L.balls.push(b); }
    trayBalls(L);
    block(x0 - 0.5, zf + 0.32, x0 + 0.5, zf - 4.0);
    USE.push({ x: x0, z: zf + 0.75, r: 0.55, label: `Play Shell Roll on lane ${i + 1}`, act: () => enterLane(L) });
    SR.lanes.push(L); return L;
  }
  function trayBalls(L) { let n = 0; L.balls.forEach((b) => { if (b.st === "tray") { b.m.position.set(-0.24 + n * 0.06, 0.835, 0.2); b.m.visible = true; n++; } else if (b.st === "gone") b.m.visible = false; }); }
  for (let i = 0; i < 6; i++) makeLane(i, -14.9 + i * 1.12, -6.9);

  // ball physics: one step of dt seconds (lane frame). Returns nothing; sets b.st when the ball scores.
  function ballStep(L, b, dt) {
    const p = b.p, v = b.v, r = SR.r; const z0 = p.z; v.y -= 9.81 * dt; p.addScaledVector(v, dt);
    // the back face of the ramp: a ball coming back down off the board can't climb onto it
    if (z0 <= SR.zH1 && p.z > SR.zH1 - r && p.y < SR.base(SR.zH1) + SR.HUMP + r * 0.6) { p.z = SR.zH1 - r; if (v.z > 0) { v.z *= -0.3; thock(0.5); } }
    if (Math.abs(p.x) > SR.W - r) { p.x = Math.sign(p.x) * (SR.W - r); if (v.x * p.x > 0) { v.x *= -0.35; if (Math.abs(v.x) > 0.3) thock(0.4); } }
    if (p.z > SR.zH1) { // the lane and the hump
      let h = SR.base(p.z), dh = -SR.tan; // dh = dy/dz
      if (p.z < SR.zH0) { const s = (SR.zH0 - p.z) / (SR.zH0 - SR.zH1); h += SR.HUMP * s * s; dh += -2 * SR.HUMP * s / (SR.zH0 - SR.zH1); }
      const ny = 1 / Math.hypot(1, dh), nz = -dh * ny, gap = (p.y - h) * ny;
      if (gap < r) { const pen = r - gap; p.y += ny * pen; p.z += nz * pen; const vn = v.y * ny + v.z * nz; if (vn < 0) { v.y -= vn * ny * 1.12; v.z -= vn * nz * 1.12; if (vn < -0.8) thock(-vn); } v.x *= 1 - 0.5 * dt; v.y *= 1 - 0.06 * dt; v.z *= 1 - 0.06 * dt; b.ground = true; } else b.ground = false;
      if (p.z > 0.25) { b.st = "back"; return; } // rolled back to you: no ball used
    } else if (p.z > SR.zB) { // the gutter gap in front of the board
      if (p.y < SR.base(p.z) - 0.12) { b.st = "score"; b.pts = b.onBoard ? 10 : 0; return; }
    } else { // over the board
      b.onBoard = true;
      let [u, vv, n] = toB(p); const S2 = SR.s, C2 = SR.c;
      const vu = v.x, vvv = v.y * S2 - v.z * C2; let vn = v.y * C2 + v.z * S2; let du = 0, dv = 0, dn = 0, bvu = vu, bvv = vvv, bvn = vn;
      if (n < r && vv > -0.02 && vv < SR.L) { b.onBoard = true; dn += r - n; n = r; if (bvn < 0) { if (bvn < -0.7) thock(-bvn); bvn *= -0.22; } bvu *= 1 - 0.35 * dt; bvv *= 1 - 0.35 * dt; }
      const rim = (cu, cv, R) => { const ru = u - cu, rv = vv - cv, rho = Math.hypot(ru, rv) || 1e-6, dr = rho - R, dz = n - SR.RIMN, d = Math.hypot(dr, dz); if (d < r + SR.TUBE && d > 1e-6) { const pen = r + SR.TUBE - d, kr = dr / d, kz = dz / d, eu = ru / rho * kr, ev = rv / rho * kr; u += eu * pen; vv += ev * pen; n += kz * pen; du += eu * pen; dv += ev * pen; dn += kz * pen; const vd = bvu * eu + bvv * ev + bvn * kz; if (vd < 0) { bvu -= 1.45 * vd * eu; bvv -= 1.45 * vd * ev; bvn -= 1.45 * vd * kz; if (vd < -0.5) thock(-vd * 0.7); } } };
      SR.RINGS.forEach(([R]) => rim(0, SR.C, R)); rim(-0.30, 0.98, 0.058); rim(0.30, 0.98, 0.058);
      if (vv > SR.L - r) { dv -= vv - (SR.L - r); if (bvv > 0) bvv *= -0.3; }
      if (n > 0.55) { dn -= n - 0.55; if (bvn > 0) bvn *= -0.3; }
      // back to world
      p.y += dv * S2 + dn * C2; p.z += -dv * C2 + dn * S2; p.x += du;
      v.x = bvu; v.y = bvv * S2 + bvn * C2; v.z = -bvv * C2 + bvn * S2;
      if (n < r + 0.012) { const sp = Math.hypot(bvu, bvv); for (const hh of SR.HOLES) { const d = Math.hypot(u - hh.u, vv - hh.v); if (d < (hh.p === 50 ? 0.03 : 0.026) && sp < 2.4) { b.st = "score"; b.pts = hh.p; return; } }
        // settled somewhere (balanced on a lip): give it a nudge, and after a moment it drops into the ring it sits in
        if (sp < 0.06) { b.still = (b.still || 0) + dt; v.x += (Math.random() - 0.5) * 0.08; if (b.still > 0.8) { const rho = Math.hypot(u, vv - SR.C); let pts = 0; SR.RINGS.forEach(([R, q]) => { if (rho < R) pts = q; }); if (rho < 0.05) pts = 50; if (Math.hypot(Math.abs(u) - 0.30, vv - 0.98) < 0.06) pts = 100; b.st = "score"; b.pts = pts; return; } } else b.still = 0; }
    }
    if (p.y < 0.2 || b.t > 9) { b.st = "score"; b.pts = 0; }
  }
  const rollQ = new T.Quaternion(), rollAx = new T.Vector3();
  function lanesTick(dt, now) {
    SR.lanes.forEach((L) => {
      // bulbs: slow chase when idle, fast when someone plays, all flash on a big hole
      const c = new T.Color(); for (let k = 0; k < L.nb; k++) { const ph = (Math.floor(k / 2) + Math.floor(now * (L.inPlay ? 9 : 3))) % 4; c.set(L.flash > 0 ? (Math.floor(now * 14) % 2 ? "#ffffff" : "#ff5bd0") : ph === 0 ? "#ffd84a" : "#3a2a10"); L.bulbs.setColorAt(k, c); } L.bulbs.instanceColor.needsUpdate = true; L.flash = Math.max(0, L.flash - dt);
      let rolling = 0;
      L.balls.forEach((b) => {
        if (b.st === "fly") { const n = 6; for (let k = 0; k < n; k++) { b.t += dt / n; ballStep(L, b, dt / n); if (b.st !== "fly") break; }
          b.m.position.copy(b.p); const sp = b.v.length(); if (sp > 0.01) { rollAx.set(-b.v.z, 0, b.v.x).normalize(); rollQ.setFromAxisAngle(rollAx, sp * dt / SR.r); b.m.quaternion.premultiply(rollQ); } if (b.ground) rolling = Math.max(rolling, sp);
          if (b.st === "back") { b.st = "tray"; L.left++; trayBalls(L); drawScore(L); sideLane(L); toast("It rolled back to you. Try a harder push."); }
          else if (b.st === "score") laneScore(L, b); }
        else if (b.st === "ret") { b.t -= dt; if (b.t <= 0) { b.st = "tray"; trayBalls(L); clink(); } }
      });
      if (L === ME.st) rollSound(rolling);
    });
  }
  function laneScore(L, b) {
    b.st = L.inPlay ? "ret" : "tray"; b.t = 1.1; b.m.visible = false; const pts = b.pts;
    if (L.inPlay) { L.score += pts; if (pts >= 50) L.flash = pts === 100 ? 1.6 : 0.8; if (ME.st === L) { ding(pts === 100 ? 3 : pts >= 40 ? 2 : pts ? 1 : 0); toast(pts ? `<b style="font-size:26px">${pts}</b>` : "Gutter. 0", 1200); } drawScore(L); sideLane(L); laneDone(L); } else trayBalls(L);
  }
  function laneDone(L) {
    if (!L.inPlay || L.left > 0 || L.balls.some((b) => b.st === "fly")) return;
    L.inPlay = false; L.last = L.score; L.best = Math.max(L.best, L.score);
    const t = Math.floor(L.score / 20) + (L.score >= 600 ? 25 : L.score >= 400 ? 10 : 0);
    ticketsOut(L.G, new T.Vector3(0.38, 0.55, 0.31), t); if (ME.st !== L) { drawScore(L); return; }
    ME.tickets += t; ME.best.shell = Math.max(ME.best.shell || 0, L.score); hudT();
    toast(`Game over: <b>${L.score}</b> points, <b>${t}</b> tickets${L.score >= 400 ? " (bonus!)" : ""}. Press <kbd>Space</kbd> or click for another game.`, 4200);
    drawScore(L); sideLane(L);
  }
  function startLaneGame(L) { L.inPlay = true; L.score = 0; L.left = 9; L.balls.forEach((b) => { if (b.st !== "fly") b.st = "tray"; }); trayBalls(L); drawScore(L); sideLane(L); if (ME.st === L) beep(523, 0.12, "square", 0.05); setTimeout(() => beep(784, 0.16, "square", 0.05), 120); }
  function throwBall(L, x, speed, side) {
    if (!L.inPlay) { startLaneGame(L); return false; }
    const b = L.balls.find((q) => q.st === "tray"); if (!b || L.left <= 0) return false;
    b.st = "fly"; b.t = 0; b.onBoard = false; b.still = 0; b.m.visible = true; L.left--; b.p.set(Math.max(-0.33, Math.min(0.33, x)), SR.base(-0.05) + SR.r + 0.002, -0.05);
    b.v.set(side || 0, speed * SR.tan / Math.hypot(1, SR.tan), -speed / Math.hypot(1, SR.tan)); trayBalls(L); drawScore(L); sideLane(L); return true;
  }
  function sideLane(L) { if (ME.st !== L) return; const el = $("#side"); el.style.display = "grid"; el.innerHTML = `<h3>Shell Roll · lane ${L.i + 1}</h3><div class="big">${L.score}</div><div class="balls">${Array.from({ length: 9 }, (_, k) => `<span class="${k < 9 - L.left ? "used" : ""}"></span>`).join("")}</div><div class="row"><span>Your best ever</span><b>${Math.max(L.best, ME.best.shell || 0)}</b></div><div class="row"><span>Tickets</span><span>1 per 20 points</span></div><div class="row"><span>Bonus</span><span>400+ = +10 · 600+ = +25</span></div>`; }

  // ================= DOUBLOON DROP (coin pushers) =================
  // Field frame: x across (-0.30..0.30), z = 0 is the front edge, the bed runs back to -0.60. y = 0 is the bed.
  const CP = { st: [], r: 0.02, th: 0.0042, W: 0.30, back: -0.60, wallU: -0.585, shelfH: 0.055, win: 0.22 };
  CP.pz = (t) => -0.36 + 0.06 * Math.sin((t / 3.0) * Math.PI * 2);
  const coinGeo = new T.CylinderGeometry(1, 1, 1, 22); const coinMat = phong("#ffffff", 110, "#1a1400");
  const BULB_ON = new T.Color("#ffd84a"), BULB_OFF = new T.Color("#3a2a10");
  const COLS = { 0: new T.Color("#e7b94a"), 1: new T.Color("#fff07a"), 2: new T.Color("#ff6fb5") };
  function makeStation(cab, side) {
    const G = new T.Group(); cab.add(G); G.rotation.y = side ? Math.PI : 0; const Gs = new T.Group(); G.add(Gs); Gs.position.set(0, 0, 0.92);
    const F = new T.Group(); F.position.set(0, 1.0, -0.06); Gs.add(F);
    const st = { cab, G: Gs, F, coins: [], falls: [], t: Math.random() * 3, aim: 0, tokens: 0, walls: 0, clamOpen: true, reel: 0, active: false, cool: 0, queue: [] };
    // bed, pusher block (moves), back scraper wall, side walls, front lip, glass
    const bedM = lam("#3a1f6b", "#0a0418"); box(0.62, 0.02, 0.62, bedM, 0, -0.01, -0.30, F);
    st.push = box(0.6, CP.shelfH, 0.42, phong("#c9c2e8", 50, "#141024"), 0, CP.shelfH / 2, 0, F); st.pushTop = box(0.6, 0.004, 0.42, lam("#5a2f9b", "#120828"), 0, CP.shelfH + 0.002, 0, F);
    box(0.62, 0.16, 0.02, lam("#2a1450"), 0, CP.shelfH + 0.08, CP.wallU - 0.01, F);
    [-1, 1].forEach((k) => { box(0.02, 0.4, 0.64, new T.MeshLambertMaterial({ color: "#bfe6ff", transparent: true, opacity: 0.16, depthWrite: false }), k * 0.31, 0.18, -0.3, F); box(0.012, 0.012, 0.64, glow("#ffd84a"), k * 0.305, 0.38, -0.3, F); });
    st.wallsUp = [-1, 1].map((k) => box(0.08, 0.035, 0.012, glow("#7cff7a"), k * 0.26, 0.017, 0.006, F)); st.wallsUp.forEach((m) => (m.visible = false));
    box(0.08, 0.012, 0.03, lam("#05060f"), -0.26, -0.004, 0.01, F); box(0.08, 0.012, 0.03, lam("#05060f"), 0.26, -0.004, 0.01, F); // side holes
    // the clam that slides along the back and opens and shuts
    const clam = new T.Group(); F.add(clam); clam.position.set(0, CP.shelfH + 0.11, CP.wallU + 0.02);
    const sh = (up) => { const m = new T.Mesh(new T.SphereGeometry(0.035, 14, 8, 0, Math.PI * 2, 0, Math.PI / 2), phong("#ffb0d8", 70, "#3a0a20")); m.scale.set(1, 0.45, 0.8); if (!up) m.rotation.x = Math.PI; clam.add(m); return m; };
    st.clamTop = sh(true); sh(false); const pearl = new T.Mesh(new T.SphereGeometry(0.012, 10, 8), phong("#ffffff", 120, "#555")); pearl.position.y = 0.006; clam.add(pearl); st.clam = clam;
    // drop chute that you slide along the top rail
    box(0.62, 0.02, 0.02, lam("#cfd6df"), 0, 0.42, CP.back + 0.04, F); st.chute = box(0.06, 0.07, 0.05, phong("#ffd84a", 90, "#3a2a00"), 0, 0.42, CP.back + 0.04, F);
    st.aimLine = box(0.003, 0.3, 0.003, glow("#3fe0e8"), 0, 0.26, CP.back + 0.06, F);
    // cabinet front: lit panel, win tray, token cup, the bonus screen and the marquee
    box(0.78, 0.66, 0.16, lam("#2a1450", "#0a0418"), 0, 0.33, 0.06, Gs);
    box(0.5, 0.08, 0.02, lam("#05060f"), 0, 0.76, 0.035, Gs); sign([["WIN", 60, "#ffd84a", 800, 0.5, "#ffd84a"]], 0.16, 0.05, { w: 256, h: 80 }, 0, 0.87, 0.036, 0, Gs);
    st.tray = box(0.46, 0.012, 0.12, phong("#cfd6df", 80), 0, 0.705, 0.15, Gs);
    st.trayCoins = new T.InstancedMesh(coinGeo, coinMat, 40); for (let k = 0; k < 40; k++) st.trayCoins.setColorAt(k, COLS[0]); st.trayCoins.count = 0; Gs.add(st.trayCoins);
    const scr = tex(256, 96, () => {}); st.scr = scr; const sm = new T.Mesh(new T.PlaneGeometry(0.42, 0.16), new T.MeshBasicMaterial({ map: scr, toneMapped: false })); sm.position.set(0, 1.56, -0.62); Gs.add(sm); drawCP(st);
    // coins on the bed, drawn as one instanced mesh
    st.im = new T.InstancedMesh(coinGeo, coinMat, 520); for (let k = 0; k < 520; k++) st.im.setColorAt(k, COLS[0]); st.im.instanceMatrix.setUsage(T.DynamicDrawUsage); F.add(st.im);
    fillCoins(st); for (let k = 0; k < 240; k++) cpStep(st, 1 / 60, true); drawCoins(st);
    const stool = new T.Mesh(new T.CylinderGeometry(0.2, 0.2, 0.07, 16), lam("#ff5bd0")); add(stool, 0, 0.62, 0.62, Gs); box(0.05, 0.6, 0.05, lam("#333"), 0, 0.3, 0.62, Gs);
    const cup = new T.Mesh(new T.CylinderGeometry(0.05, 0.04, 0.09, 14), new T.MeshLambertMaterial({ color: "#dff6ff", transparent: true, opacity: 0.45 })); add(cup, 0.3, 0.73, 0.16, Gs);
    const pts = []; for (let k = 0; k < 16; k++) pts.push([-0.43 + k * 0.0573, 2.39]); for (let k = 0; k < 16; k++) pts.push([-0.43 + k * 0.0573, 2.01]);
    st.bulbs = new T.InstancedMesh(new T.SphereGeometry(0.016, 6, 4), new T.MeshBasicMaterial({ toneMapped: false }), pts.length); const ob = new T.Object3D(); pts.forEach(([x, y], k) => { ob.position.set(x, y, 0.07); ob.updateMatrix(); st.bulbs.setMatrixAt(k, ob.matrix); st.bulbs.setColorAt(k, COLS[0]); }); Gs.add(st.bulbs);
    st.use = { x: 0, z: 0, r: 0.5, label: "Play Doubloon Drop", act: () => enterPush(st) }; USE.push(st.use);
    CP.st.push(st); return st;
  }
  function drawCP(st) { const g = st.scr.userData.g; g.fillStyle = "#06070f"; g.fillRect(0, 0, 256, 96); g.textAlign = "center"; g.font = `800 30px ${FONT}`; g.fillStyle = st.reelTxt ? "#ffd84a" : "#ff5bd0"; g.shadowColor = g.fillStyle; g.shadowBlur = 12; g.fillText(st.reelTxt || "LUCKY CLAM", 128, 40); g.shadowBlur = 0; g.font = `600 17px ${FONT}`; g.fillStyle = "#b9bdd8"; g.fillText(st.walls > 0 ? `WALLS UP ${Math.ceil(st.walls)}s` : "drop a coin in the open clam", 128, 76); st.scr.needsUpdate = true; }
  function addCoin(st, x, z, shelf, kind, layer) { const r = kind === 1 ? 0.032 : kind === 2 ? 0.03 : CP.r; st.coins.push({ x, z, px: x, pz: z, shelf, kind: kind || 0, r, L: layer || 0, tilt: Math.random() * 6.28 }); }
  function fillCoins(st) {
    st.coins.length = 0; let s = 3 + CP.st.length * 17; const rnd = () => ((s = (s * 16807) % 2147483647) - 1) / 2147483646;
    for (let i = 0; i < 130; i++) addCoin(st, (rnd() - 0.5) * 0.54, -0.29 + rnd() * 0.27, 0, 0, i > 95 ? 1 : 0);
    for (let i = 0; i < 52; i++) addCoin(st, (rnd() - 0.5) * 0.54, -0.57 + rnd() * 0.16, 1, 0, i > 44 ? 1 : 0);
    addCoin(st, -0.08, -0.12, 0, 1, 1); addCoin(st, 0.12, -0.2, 0, 2, 0);
    st.settle = true;
  }
  // one physics step: the pusher carries the top shelf, its face shoves the bottom bed, coins push each other along, things fall off edges
  const GRID = new Map();
  function cpStep(st, dt, settle) {
    const t0 = st.t, t1 = (st.t += dt), z0 = CP.pz(t0), z1 = CP.pz(t1), dz = z1 - z0;
    st.coins.forEach((c) => { c.px = c.x; c.pz = c.z; if (c.shelf === 1) c.z += dz; });
    for (let it = 0; it < 4; it++) {
      for (const shelf of [0, 1]) for (const L of [0, 1]) {
        GRID.clear(); const list = st.coins.filter((c) => c.shelf === shelf && c.L === L);
        list.forEach((c, i) => { const k = ((c.x * 20 + 50) | 0) * 1000 + ((c.z * 20 + 50) | 0); let a = GRID.get(k); if (!a) GRID.set(k, (a = [])); a.push(c); });
        list.forEach((c) => { const gx = (c.x * 20 + 50) | 0, gz = (c.z * 20 + 50) | 0;
          for (let ax = gx - 1; ax <= gx + 1; ax++) for (let az = gz - 1; az <= gz + 1; az++) { const a = GRID.get(ax * 1000 + az); if (!a) continue;
            for (const o of a) { if (o === c) continue; const ex = o.x - c.x, ez = o.z - c.z, d2 = ex * ex + ez * ez, rr = c.r + o.r; if (d2 < rr * rr && d2 > 1e-10) { const d = Math.sqrt(d2), k = (rr - d) / d * 0.5; c.x -= ex * k; c.z -= ez * k; o.x += ex * k; o.z += ez * k; } } } });
      }
      st.coins.forEach((c) => { // walls and the pusher
        const lim = CP.W - c.r; if (c.x < -lim) c.x = -lim; if (c.x > lim) c.x = lim;
        if (c.shelf === 1) { if (c.z < CP.wallU + c.r) c.z = CP.wallU + c.r; }
        else { if (c.z < z1 + c.r) c.z = z1 + c.r; if (settle && c.z > -0.02) c.z = -0.02; }
      });
    }
    // stacked coins ride along on the coins under them, or slide off when nothing holds them up
    st.coins.forEach((c) => { if (c.L !== 1) return; let n = 0, mx = 0, mz = 0; for (const o of st.coins) { if (o.L || o.shelf !== c.shelf) continue; const d = Math.hypot(o.x - c.x, o.z - c.z); if (d < (c.r + o.r) * 0.8) { n++; mx += o.x - o.px; mz += o.z - o.pz; } } if (n) { c.x += mx / n * 0.8; c.z += mz / n * 0.8; } else c.L = 0; });
    // edges
    for (let i = st.coins.length - 1; i >= 0; i--) { const c = st.coins[i];
      if (c.shelf === 1 && c.z > z1 + 0.004) { st.coins.splice(i, 1); st.falls.push({ c, y: CP.shelfH + c.L * CP.th, vy: 0, to: "bed" }); }
      else if (c.shelf === 0 && c.z > 0.004 && !settle) { st.coins.splice(i, 1); const win = Math.abs(c.x) < CP.win || st.walls > 0; st.falls.push({ c, y: c.L * CP.th, vy: 0.1, vz: 0.25, to: win ? "win" : "lost" }); }
    }
    // falling coins: land on the bed (stacking if it's crowded) or drop into the win tray
    for (let i = st.falls.length - 1; i >= 0; i--) { const f = st.falls[i]; f.vy -= 9.81 * dt; f.y += f.vy * dt; if (f.vz) f.c.z += f.vz * dt;
      if (f.to === "bed" && f.y <= 0) { st.falls.splice(i, 1); const c = f.c; c.shelf = 0; c.L = 0; let over = 0; for (const o of st.coins) if (!o.shelf && !o.L && Math.hypot(o.x - c.x, o.z - c.z) < (c.r + o.r) * 0.75) over++; if (over) c.L = 1; c.px = c.x; c.pz = c.z; st.coins.push(c); if (st.active) clink(); }
      else if (f.to === "drop" && f.y <= CP.shelfH) { st.falls.splice(i, 1); const c = f.c; let over = 0; for (const o of st.coins) if (o.shelf === 1 && !o.L && Math.hypot(o.x - c.x, o.z - c.z) < (c.r + o.r) * 0.75) over++; c.L = over ? 1 : 0; c.px = c.x; c.pz = c.z; st.coins.push(c); if (st.active) clink(); }
      else if ((f.to === "win" || f.to === "lost") && f.y < -0.25) { st.falls.splice(i, 1); if (f.to === "win") coinWon(st, f.c); else if (st.active) beep(160, 0.12, "sine", 0.05); }
    }
  }
  function coinWon(st, c) {
    if (!st.active) return; const k = c.kind;
    if (k === 0) { ME.tickets += 1; ME.tokens += 1; st.won = (st.won || 0) + 1; ME.best.coins = (ME.best.coins || 0) + 1; }
    else if (k === 1) { ME.tickets += 25; ME.tokens += 1; toast("The <b>gold fish</b> fell off: <b>+25 tickets</b>!", 2600); ding(3); }
    else { const pz = ["Pearl keychain", "Glow octopus", "Tiny treasure chest"][Math.floor(Math.random() * 3)]; ME.prizes.push(pz); toast(`A prize capsule fell off: you got a <b>${pz}</b>!`, 2800); ding(3); }
    st.trayN = Math.min(40, (st.trayN || 0) + 1); clink(); hudT(); sidePush(st);
  }
  const mtx = new T.Matrix4(), q = new T.Quaternion(), e3 = new T.Euler(), v3 = new T.Vector3(), s3 = new T.Vector3();
  function drawCoins(st) {
    const zP = CP.pz(st.t); st.push.position.z = (zP + (zP - 0.42)) / 2; st.pushTop.position.z = st.push.position.z;
    let n = 0; const put = (c, y, tilt) => { e3.set(tilt ? 0.12 * Math.cos(c.tilt) : 0, 0, tilt ? 0.12 * Math.sin(c.tilt) : 0); q.setFromEuler(e3); const th = c.kind === 2 ? 0.03 : c.kind === 1 ? 0.006 : CP.th; v3.set(c.x, y + th / 2, c.z); s3.set(c.r, th, c.r); mtx.compose(v3, q, s3); st.im.setMatrixAt(n, mtx); st.im.setColorAt(n, COLS[c.kind]); n++; };
    st.coins.forEach((c) => put(c, (c.shelf ? CP.shelfH : 0) + c.L * CP.th, c.L === 1));
    st.falls.forEach((f) => put(f.c, f.y, true));
    st.im.count = n; st.im.instanceMatrix.needsUpdate = true; if (st.im.instanceColor) st.im.instanceColor.needsUpdate = true;
    // the clam slides along the back and opens for 2.2 s in every 3.4 s
    const cx = 0.2 * Math.sin(st.t * 0.9); st.clam.position.x = cx; st.clamX = cx; const ph = st.t % 3.4; st.clamOpen = ph < 2.2; st.clamTop.rotation.x = st.clamOpen ? -0.75 : 0;
    st.chute.position.x = st.aim; st.aimLine.position.x = st.aim; st.aimLine.visible = st.active;
    st.wallsUp.forEach((m) => (m.visible = st.walls > 0));
    if (st.bulbs) { const ph = Math.floor(st.t * (st.active ? 10 : 4)); for (let k = 0; k < 32; k++) st.bulbs.setColorAt(k, (k + ph) % 4 === 0 ? BULB_ON : BULB_OFF); st.bulbs.instanceColor.needsUpdate = true; }
    // coins piling up in the win tray
    const tn = st.trayN || 0; for (let k = 0; k < tn; k++) { v3.set(-0.2 + (k % 10) * 0.044, 0.714 + Math.floor(k / 10) * 0.005, 0.12 + ((k * 7) % 3) * 0.02); s3.set(CP.r, CP.th, CP.r); q.identity(); mtx.compose(v3, q, s3); st.trayCoins.setMatrixAt(k, mtx); st.trayCoins.setColorAt(k, COLS[0]); } st.trayCoins.count = tn; st.trayCoins.instanceMatrix.needsUpdate = true; if (st.trayCoins.instanceColor) st.trayCoins.instanceColor.needsUpdate = true;
  }
  function dropCoin(st, npc) {
    if (st.cool > 0) return; if (!npc && ME.tokens <= 0) { toast("Out of tokens. The Token Fountain by the door gives 30 free once a day, and the prize counter swaps 10 tickets for 25 tokens.", 3600); return; }
    if (!npc) { ME.tokens--; hudT(); beep(1500, 0.05, "triangle", 0.03); } st.cool = 0.32;
    const x = st.aim + (Math.random() - 0.5) * 0.012, tFall = 0.12;
    // the coin drops past the clam: if the clam is open and right under the chute, it catches the coin
    const cx = 0.2 * Math.sin((st.t + tFall) * 0.9), open = ((st.t + tFall) % 3.4) < 2.2;
    if (open && Math.abs(cx - x) < 0.03 && !npc) { setTimeout(() => bonus(st), tFall * 1000); return; }
    const c = { x, z: CP.wallU + CP.r + 0.002 + Math.random() * 0.03, px: 0, pz: 0, shelf: 1, kind: 0, r: CP.r, L: 0, tilt: Math.random() * 6.28 };
    st.falls.push({ c, y: 0.4, vy: -0.3, to: "drop" });
  }
  const REEL = [["COIN SHOWER ×8", 30], ["BIG SHOWER ×15", 14], ["GOLD FISH", 16], ["WALLS UP 20s", 16], ["PRIZE CAPSULE", 12], ["SO CLOSE!", 9], ["JACKPOT ×40", 3]];
  function bonus(st) {
    ding(2); let tot = REEL.reduce((a, b) => a + b[1], 0), pick = Math.random() * tot, res = REEL[0][0]; for (const [n, w] of REEL) { if ((pick -= w) < 0) { res = n; break; } }
    let spins = 0; const el = $("#reel"); if (st.active) el.style.display = "block"; $("#reelS").textContent = "The clam caught your coin!";
    const iv = setInterval(() => { spins++; const n = spins < 16 ? REEL[spins % REEL.length][0] : res; st.reelTxt = n; $("#reelR").textContent = n; drawCP(st); beep(600 + (spins % 4) * 120, 0.04, "square", 0.025);
      if (spins >= 16) { clearInterval(iv); ding(3); setTimeout(() => { el.style.display = "none"; st.reelTxt = null; drawCP(st); }, 1800); payBonus(st, res); } }, 85);
  }
  function payBonus(st, res) {
    const shower = (n) => { for (let k = 0; k < n; k++) setTimeout(() => { const c = { x: (Math.random() - 0.5) * 0.5, z: CP.wallU + CP.r + Math.random() * 0.08, px: 0, pz: 0, shelf: 1, kind: 0, r: CP.r, L: 0, tilt: Math.random() * 6.28 }; st.falls.push({ c, y: 0.4, vy: -0.2, to: "drop" }); }, k * 70); };
    if (res.startsWith("COIN")) shower(8); else if (res.startsWith("BIG")) shower(15); else if (res.startsWith("JACK")) { shower(40); toast("<b>JACKPOT!</b> 40 coins rain down.", 3000); }
    else if (res === "GOLD FISH") { const c = { x: (Math.random() - 0.5) * 0.3, z: CP.wallU + 0.05, px: 0, pz: 0, shelf: 1, kind: 1, r: 0.032, L: 0, tilt: 0 }; st.falls.push({ c, y: 0.4, vy: 0, to: "drop" }); toast("A <b>gold fish</b> token drops in. Push it off for 25 tickets.", 2600); }
    else if (res === "PRIZE CAPSULE") { const c = { x: (Math.random() - 0.5) * 0.3, z: CP.wallU + 0.05, px: 0, pz: 0, shelf: 1, kind: 2, r: 0.03, L: 0, tilt: 0 }; st.falls.push({ c, y: 0.4, vy: 0, to: "drop" }); toast("A <b>prize capsule</b> drops in. Push it off to win what's inside.", 2600); }
    else if (res.startsWith("WALLS")) { st.walls = 20; toast("<b>Walls up!</b> Nothing falls down the sides for 20 seconds.", 2600); }
    else toast("So close! Nothing this time.", 1600);
  }
  function sidePush(st) { if (ME.st !== st) return; const el = $("#side"); el.style.display = "grid"; el.innerHTML = `<h3>Doubloon Drop</h3><div class="row"><span>Won this visit</span><b>${st.won || 0} coins</b></div><div class="row"><span>Each coin in the WIN tray</span><span>+1 ticket, coin back</span></div><div class="row"><span>Gold fish</span><span>+25 tickets</span></div><div class="row"><span>Side holes</span><span>lost</span></div><div class="row"><span>Clam bonus</span><span>shower, gold fish, walls, prize, jackpot</span></div>`; }
  // two twin cabinets (a station on each side), under the DOUBLOON DROP sign
  [[-3, -4.5], [2, -4.5]].forEach(([x, z], k) => {
    const cab = new T.Group(); cab.position.set(x, 0, z); S.add(cab);
    box(0.86, 0.98, 1.9, lam("#1e1040", "#08031a"), 0, 0.49, 0, cab); box(0.86, 1.07, 0.5, lam("#1e1040", "#08031a"), 0, 1.515, 0, cab);
    box(0.9, 0.34, 1.94, lam("#2a1450", "#0a0418"), 0, 2.2, 0, cab);
    [-1, 1].forEach((s) => { sign([["DOUBLOON DROP", 92, "#ffd84a", 800, 0.52, "#ffd84a"]], 0.84, 0.28, { w: 1024, h: 300, bg: "#16082e" }, 0, 2.2, s * 0.975, s > 0 ? 0 : Math.PI, cab); });
    [-0.44, 0.44].forEach((sx) => [-1, 1].forEach((s) => box(0.012, 1.9, 0.012, glow(k ? "#3fe0e8" : "#ff5bd0"), sx, 1.0, s * 0.95, cab)));
    [0, 1].forEach((sd) => { const st = makeStation(cab, sd); const wp = new T.Vector3(0, 0, 0.92 + 0.5).applyAxisAngle(new T.Vector3(0, 1, 0), sd ? Math.PI : 0).add(cab.position); st.use.x = wp.x; st.use.z = wp.z; st.wx = wp.x; st.wz = wp.z; });
    block(x - 0.45, z - 1.0, x + 0.45, z + 1.0);
  });

  // ================= PRIZE COUNTER, TOKEN FOUNTAIN, TICKET MUNCHER =================
  const PRIZES = [["Sticky hand", 10], ["Glow stick", 15], ["Rubber duck", 25], ["Shark tooth necklace", 40], ["Pearl keychain", 60], ["Little Glowfin plush", 120], ["Big octopus plush", 300], ["Giant whale plush", 600]];
  // a plush toy: round body, head, ears or fins, eyes and a smile facing into the hall (-x)
  function plush(x, y, z, sc, col, kind) {
    const g = new T.Group(); g.position.set(x, y, z); g.scale.setScalar(sc); g.rotation.y = -Math.PI / 2; S.add(g); const m = lam(col), dk = lam("#141420"), wh = lam("#ffffff");
    const body = new T.Mesh(new T.SphereGeometry(0.12, 12, 10), m); body.scale.set(1, 0.95, 0.85); body.position.y = 0.11; g.add(body);
    const head = new T.Mesh(new T.SphereGeometry(0.1, 12, 10), m); head.position.y = 0.28; g.add(head);
    const belly = new T.Mesh(new T.CircleGeometry(0.07, 14), wh); belly.position.set(0, 0.1, 0.1); g.add(belly);
    [-1, 1].forEach((k) => { const e = new T.Mesh(new T.SphereGeometry(0.016, 8, 6), dk); e.position.set(k * 0.035, 0.3, 0.088); g.add(e);
      if (kind % 3 === 0) { const ear = new T.Mesh(new T.SphereGeometry(0.035, 8, 6), m); ear.position.set(k * 0.07, 0.37, 0); g.add(ear); }
      else if (kind % 3 === 1) { const fin = new T.Mesh(new T.ConeGeometry(0.03, 0.08, 6), m); fin.position.set(k * 0.13, 0.13, 0); fin.rotation.z = -k * 1.2; g.add(fin); }
      else { const arm = new T.Mesh(new T.SphereGeometry(0.035, 8, 6), m); arm.scale.set(1.6, 0.8, 0.8); arm.position.set(k * 0.12, 0.12, 0.02); g.add(arm); } });
    const mouth = new T.Mesh(new T.TorusGeometry(0.018, 0.004, 4, 10, Math.PI), dk); mouth.rotation.z = Math.PI; mouth.position.set(0, 0.265, 0.097); g.add(mouth);
    if (kind % 3 === 1) { const top = new T.Mesh(new T.ConeGeometry(0.04, 0.09, 6), m); top.position.set(0, 0.4, 0); g.add(top); }
    return g;
  }
  { const x = 12.8;
    box(0.8, 1.05, 6.0, lam("#16304a", "#03101a"), x, 0.52, 8.2); box(0.95, 0.06, 6.15, phong("#cfe9ff", 90), x, 1.08, 8.2); box(0.02, 0.03, 6.0, glow("#7cff7a"), x - 0.42, 0.95, 8.2);
    const gl = new T.Mesh(new T.BoxGeometry(0.6, 0.5, 5.6), new T.MeshLambertMaterial({ color: "#dff6ff", transparent: true, opacity: 0.15, depthWrite: false })); add(gl, x, 1.36, 8.2);
    const C = ["#ff6fa8", "#3fe0e8", "#ffd84a", "#9b7bff", "#7cff7a", "#ff8a4a"];
    // small prizes in the glass case: ducks, glow sticks, sticky hands, keychains
    for (let k = 0; k < 22; k++) { const zz = 5.6 + k * 0.24, xx = x - 0.12 + (k % 2) * 0.22, kind = k % 4, c = C[k % 6];
      if (kind === 0) { const d = new T.Mesh(new T.SphereGeometry(0.05, 10, 8), lam("#ffd84a")); add(d, xx, 1.16, zz); const h = new T.Mesh(new T.SphereGeometry(0.032, 8, 6), lam("#ffd84a")); add(h, xx - 0.03, 1.22, zz); const bk = new T.Mesh(new T.ConeGeometry(0.012, 0.03, 6), lam("#ff8a4a")); bk.rotation.z = Math.PI / 2; add(bk, xx - 0.07, 1.22, zz); }
      else if (kind === 1) { const gsk = new T.Mesh(new T.CylinderGeometry(0.008, 0.008, 0.18, 6), glow(c)); gsk.rotation.x = Math.PI / 2 - 0.3; add(gsk, xx, 1.13, zz); }
      else if (kind === 2) { const hnd = new T.Mesh(new T.SphereGeometry(0.04, 8, 6), new T.MeshLambertMaterial({ color: c, transparent: true, opacity: 0.8 })); hnd.scale.set(1.3, 0.3, 1); add(hnd, xx, 1.13, zz); }
      else { const ring = new T.Mesh(new T.TorusGeometry(0.025, 0.005, 6, 12), phong("#cfd6df", 90)); add(ring, xx, 1.14, zz); const pz = new T.Mesh(new T.SphereGeometry(0.022, 8, 6), phong("#ffffff", 120, "#333")); add(pz, xx, 1.12, zz + 0.035); } }
    // shelves on the wall behind with big plush
    for (let s = 0; s < 3; s++) { box(0.5, 0.05, 6.4, lam("#2a2850"), 15.6, 1.2 + s * 0.85, 8.2); box(0.5, 0.02, 6.4, glow("#7cff7a"), 15.6, 1.17 + s * 0.85, 8.2);
      for (let k = 0; k < (s === 2 ? 6 : 8); k++) { const big = s === 2, z = big ? 5.6 + k * 1.05 : 5.4 + k * 0.78; plush(15.5, 1.225 + s * 0.85, z, big ? 1.5 : 0.95, C[(k + s * 2) % 6], k + s); } }
    block(x - 0.45, 5.1, x + 0.45, 11.3);
    USE.push({ x: x - 0.9, z: 8.2, r: 1.6, label: "Prize counter: swap tickets for prizes", act: openPrizes });
    // ticket muncher at the end of the counter: feed it the paper tickets, it counts them onto your card
    const mu = new T.Group(); mu.position.set(x, 0, 4.4); S.add(mu); box(0.6, 1.3, 0.6, lam("#ff5bd0", "#2a0a20"), 0, 0.65, 0, mu); const mouth = box(0.3, 0.12, 0.05, lam("#05060f"), -0.28, 1.0, 0, mu); mouth.rotation.y = Math.PI / 2;
    sign([["TICKET", 80, "#ffffff", 800, 0.35, "#ff5bd0"], ["MUNCHER", 80, "#ffffff", 800, 0.75, "#ff5bd0"]], 0.5, 0.36, { w: 512, h: 360, bg: "#3a0a2a" }, -0.31, 1.45, 0, -Math.PI / 2, mu);
    const eyes = [-0.1, 0.1].map((z) => { const e = new T.Mesh(new T.SphereGeometry(0.05, 10, 8), lam("#fff")); add(e, -0.3, 1.2, z, mu); return e; });
    block(x - 0.32, 4.1, x + 0.32, 4.7); USE.push({ x: x - 0.9, z: 4.4, r: 0.8, label: "Ticket Muncher: check your ticket card", act: () => { toast(`Om nom nom… your Tide Card holds <b>${ME.tickets}</b> tickets. (Tickets go on your card by themselves; the paper strips are just for fun.)`, 3600); beep(220, 0.3, "sawtooth", 0.04, 110); } });
    // token fountain by the door: a little lit fountain of coins, fills your cup for free
    const tf = new T.Group(); tf.position.set(-3.2, 0, 10.6); S.add(tf); const bs = new T.Mesh(new T.CylinderGeometry(0.55, 0.62, 0.55, 24), lam("#16304a", "#03101a")); add(bs, 0, 0.27, 0, tf); const bw = new T.Mesh(new T.CylinderGeometry(0.5, 0.5, 0.05, 24), glow("#3fe0e8")); add(bw, 0, 0.56, 0, tf);
    const pil = new T.Mesh(new T.CylinderGeometry(0.08, 0.1, 1.1, 12), phong("#e7b94a", 100, "#2a1a00")); add(pil, 0, 1.1, 0, tf); const bowl = new T.Mesh(new T.SphereGeometry(0.3, 16, 8, 0, Math.PI * 2, Math.PI / 2, Math.PI / 2), phong("#e7b94a", 100, "#2a1a00")); add(bowl, 0, 1.75, 0, tf);
    sign([["TOKEN FOUNTAIN", 70, "#ffd84a", 800, 0.4, "#ffd84a"], ["30 free tokens every day", 40, "#ffffff", 500, 0.78]], 1.2, 0.36, { w: 640, h: 190 }, 0, 2.35, 0.02, 0, tf);
    block(-3.8, 10.0, -2.6, 11.2); USE.push({ x: -3.2, z: 9.6, r: 0.9, label: "Token Fountain: 30 free tokens a day", act: () => { if (ME.fountain === today()) { toast("You already had today's free tokens. Come back tomorrow, or swap tickets for tokens at the prize counter.", 3200); return; } ME.fountain = today(); ME.tokens += 30; hudT(); [0, 80, 160, 240, 320].forEach((d) => setTimeout(clink, d)); FOUNT.burst = 1.2; toast("<b>+30 tokens</b> in your cup. They stay on your account until you spend them."); } });
  }
  function openPrizes() {
    document.exitPointerLock && document.exitPointerLock();
    const draw = () => { $("#prizeCard").innerHTML = `<h1>Prize counter<small>${ME.tickets} tickets on your card</small></h1><div class="pz" style="margin-bottom:8px"><div><b>Swap tickets for tokens</b><span>10 tickets = 25 tokens for Doubloon Drop · you have ${ME.tokens} tokens</span></div><button class="btn" id="pzTok" type="button" ${ME.tickets < 10 ? "disabled" : ""}>Swap</button></div><div class="plist">${PRIZES.map(([n, c], i) => `<div class="pz"><div><b>${n}</b><span>${c} tickets</span></div><button class="btn" data-i="${i}" type="button" ${ME.tickets < c ? "disabled" : ""}>Get it</button></div>`).join("")}</div><p>Your prizes: ${ME.prizes.length ? ME.prizes.join(", ") : "none yet"}. Your tickets, tokens, prizes and best scores are saved to your account, so they are all still here next time. You can carry a prize around the Boardwalk.</p><div><button class="btn alt" id="pzX" type="button">Close</button></div>`;
      $("#prizeCard").querySelectorAll("[data-i]").forEach((b) => (b.onclick = () => { const [n, c] = PRIZES[+b.dataset.i]; if (ME.tickets < c) return; ME.tickets -= c; ME.prizes.push(n); hudT(); ding(2); draw(); })); $("#pzX").onclick = () => ($("#prizes").hidden = true); $("#pzTok").onclick = () => { if (ME.tickets < 10) return; ME.tickets -= 10; ME.tokens += 25; hudT(); clink(); draw(); }; };
    draw(); $("#prizes").hidden = false;
  }
  // paper tickets coming out of a machine after a game (they also go straight onto your card)
  const PAPER = { n: 0, strips: [] };
  const ticketT = tex(64, 256, (g) => { for (let y = 0; y < 256; y += 32) { g.fillStyle = "#ffcf3a"; g.fillRect(0, y, 64, 30); g.fillStyle = "#c8202c"; g.font = `800 14px ${FONT}`; g.textAlign = "center"; g.fillText("TIX", 32, y + 20); } }, [1, 1]); ticketT.wrapT = T.RepeatWrapping;
  function ticketsOut(parent, at, n) { if (!n) return; const m = new T.Mesh(new T.PlaneGeometry(0.05, 1), new T.MeshBasicMaterial({ map: ticketT.clone(), side: T.DoubleSide })); m.material.map.needsUpdate = true; m.position.copy(at); m.scale.y = 0.001; parent.add(m); PAPER.strips.push({ m, len: Math.min(0.5, n * 0.012), t: 0 }); PAPER.n += 0; for (let k = 0; k < Math.min(n, 30); k++) setTimeout(() => beep(1800, 0.02, "square", 0.015), k * 45); }
  function papersTick(dt) { PAPER.strips.forEach((s) => { s.t += dt; const l = Math.min(s.len, s.t * 0.25); s.m.scale.y = Math.max(0.001, l); s.m.position.y = s.base == null ? (s.base = s.m.position.y) : s.base - l / 2; s.m.material.map.repeat.set(1, l * 6.4); if (s.t > 9) { s.m.parent.remove(s.m); s.dead = true; } }); PAPER.strips = PAPER.strips.filter((s) => !s.dead); }

  // ================= WHAT COMES NEXT: taped-out spots with stand-up signs =================
  const taped = (x1, z1, x2, z2, col, title, sub, sx, sz, ry) => {
    const w = x2 - x1, d = z2 - z1, m = glow(col); [[w, 0.05, x1 + w / 2, z1], [w, 0.05, x1 + w / 2, z2], [0.05, d, x1, z1 + d / 2], [0.05, d, x2, z1 + d / 2]].forEach(([a, b, x, z]) => box(a, 0.01, b, m, x, 0.006, z));
    const g = new T.Group(); g.position.set(sx, 0, sz); g.rotation.y = ry || 0; S.add(g); box(0.04, 1.2, 0.04, lam("#444"), 0, 0.6, 0, g);
    sign([[title, 64, "#ffffff", 800, 0.3, col], [sub, 38, "#b9bdd8", 500, 0.62], ["coming soon", 34, col, 600, 0.85]], 1.5, 0.75, { w: 768, h: 384, bg: "#0b0a26" }, 0, 1.5, 0.03, 0, g);
  };
  taped(8.4, -11.6, 15.6, -7.2, "#7cff7a", "FOSSIL ISLE SAFARI", "two-seat ride-in dinosaur shooter", 10.5, -6.8, 0);
  taped(13.6, -4.6, 15.6, 3.6, "#3fe0e8", "PINBALL ROW", "four tables", 12.9, -0.5, -Math.PI / 2);
  taped(-2.2, 1.4, 2.2, 4.6, "#ff5bd0", "AIR HOCKEY", "two players", 0, 5.0, 0);
  taped(-15.6, -3.2, -13.4, 3.6, "#ff8a4a", "HOOP SHOT", "basketball, three nets", -12.9, 0.2, Math.PI / 2);
  taped(6.2, 0.4, 10.6, 3.4, "#9b7bff", "WHACK-A-CRAB · STACKER", "more family classics", 8.4, 3.8, 0);
  { const games = [["REEF RACER", "#3fe0e8", "#1f3a6b"], ["STAR BLASTER", "#ff5bd0", "#3a1f6b"], ["CORAL QUEST", "#ffd84a", "#6b1f4a"], ["DEEP DIVE", "#7cff7a", "#173a3a"]];
    games.forEach(([nm, ac, bg], k) => { const x = -11 + k * 1.15, c = new T.Group(); c.position.set(x, 0, 11.35); c.rotation.y = Math.PI; S.add(c); CABS.push({ c, k, ac });
      box(0.86, 1.95, 0.72, lam("#111219"), 0, 0.975, 0, c); [-0.44, 0.44].forEach((sx) => { box(0.03, 1.95, 0.74, lam(bg), sx, 0.975, 0, c); box(0.035, 0.08, 0.76, glow(ac), sx, 1.5, 0, c); });
      const scr = tex(160, 128, () => {}); CABS[k].scr = scr; const sm = new T.Mesh(new T.PlaneGeometry(0.66, 0.53), new T.MeshBasicMaterial({ map: scr, toneMapped: false })); sm.position.set(0, 1.42, 0.375); sm.rotation.x = -0.18; c.add(sm);
      sign([[nm, 70, "#ffffff", 800, 0.55, ac]], 0.8, 0.22, { w: 512, h: 140, bg }, 0, 1.83, 0.37, 0, c);
      const panel = box(0.86, 0.1, 0.32, lam(bg), 0, 1.0, 0.5, c); panel.rotation.x = 0.25; const ball = new T.Mesh(new T.SphereGeometry(0.04, 8, 6), lam("#e83a3a")); add(ball, -0.2, 1.17, 0.5, c); box(0.012, 0.12, 0.012, lam("#111"), -0.2, 1.1, 0.5, c);
      ["#ff3b6b", "#3fe0e8", "#ffd84a"].forEach((bc, j) => { const b = new T.Mesh(new T.CylinderGeometry(0.03, 0.03, 0.03, 10), glow(bc)); b.position.set(0.04 + j * 0.11, 1.07, 0.5); b.rotation.x = 0.25; c.add(b); });
      USE.push({ x, z: 10.6, r: 0.5, label: `Play ${nm[0] + nm.slice(1).toLowerCase()}`, act: () => playCab(nm) }); });
    block(-11.5, 10.9, -6.9, 11.8);
    // the claw machine, Grab a Fish
    const c = new T.Group(); c.position.set(-6.0, 0, 11.1); c.rotation.y = Math.PI; S.add(c);
    box(1.2, 0.9, 1.0, lam("#ff5bd0", "#2a0a20"), 0, 0.45, 0, c); box(1.24, 0.32, 1.04, lam("#ff5bd0", "#2a0a20"), 0, 2.11, 0, c);
    add(new T.Mesh(new T.BoxGeometry(1.16, 1.05, 0.96), new T.MeshLambertMaterial({ color: "#dff6ff", transparent: true, opacity: 0.16, depthWrite: false })), 0, 1.43, 0, c);
    [[-0.58, -0.48], [0.58, -0.48], [-0.58, 0.48], [0.58, 0.48]].forEach(([a, b]) => box(0.04, 1.05, 0.04, glow("#ffe6a0"), a, 1.43, b, c));
    sign([["GRAB A FISH", 74, "#ffffff", 800, 0.55, "#3fe0e8"]], 1.1, 0.26, { w: 512, h: 120, bg: "#2a0a20" }, 0, 2.11, 0.53, 0, c);
    const PC = ["#ff6fa8", "#3fe0e8", "#ffd84a", "#9b7bff", "#4AC37A", "#ff8a4a"]; for (let k = 0; k < 20; k++) { const p = new T.Mesh(new T.SphereGeometry(0.1, 8, 6), lam(PC[k % 6])); p.scale.set(1.3, 0.8, 0.8); add(p, -0.45 + (k % 5) * 0.2, 0.98 + Math.floor(k / 5) * 0.06, -0.35 + Math.floor(k / 5) * 0.16, c); }
    const claw = new T.Group(); c.add(claw); box(0.008, 0.5, 0.008, lam("#cfd6df"), 0, 0.25, 0, claw); for (let k = 0; k < 3; k++) { const f = box(0.02, 0.16, 0.02, lam("#cfd6df"), Math.cos(k * 2.09) * 0.05, -0.06, Math.sin(k * 2.09) * 0.05, claw); f.rotation.z = Math.cos(k * 2.09) * 0.4; } CLAW.g = claw;
    block(-6.6, 10.6, -5.4, 11.7); USE.push({ x: -6.0, z: 10.1, r: 0.6, label: "Play Grab a Fish (claw)", act: () => playCab("GRAB A FISH") }); }

  // ================= HALL DETAILS (round 2) =================
  { // sea murals painted on the side walls (only where nothing stands in front)
    const mural = (w, h, seed) => tex(1024, Math.round(1024 * h / w), (g, W, H) => { let s = seed; const rnd = () => ((s = (s * 16807) % 2147483647) - 1) / 2147483646;
      const gr = g.createLinearGradient(0, 0, 0, H); gr.addColorStop(0, "#123a6a"); gr.addColorStop(0.6, "#0c2450"); gr.addColorStop(1, "#08163a"); g.fillStyle = gr; g.fillRect(0, 0, W, H);
      g.fillStyle = "rgba(120,220,255,.08)"; for (let i = 0; i < 9; i++) { g.beginPath(); const x = rnd() * W; g.moveTo(x, 0); g.lineTo(x + 60, 0); g.lineTo(x + 160 + rnd() * 80, H); g.lineTo(x - 40, H); g.fill(); }
      for (let i = 0; i < 16; i++) { const x = rnd() * W, hh = H * (0.3 + rnd() * 0.45); g.strokeStyle = ["#2f9a6e", "#3fbf7a", "#1f7a5a"][i % 3]; g.lineWidth = 10 + rnd() * 8; g.lineCap = "round"; g.beginPath(); g.moveTo(x, H); for (let y = 0; y < hh; y += 20) g.lineTo(x + Math.sin(y * 0.03 + i) * 18, H - y); g.stroke(); }
      for (let i = 0; i < 9; i++) { const x = rnd() * W, r = 22 + rnd() * 30; g.fillStyle = ["#ff6fa8", "#ff8a4a", "#9b7bff", "#ffd84a"][i % 4]; for (let k = 0; k < 7; k++) { g.beginPath(); g.arc(x + (k - 3) * r * 0.35, H - r * 0.5 - Math.abs(k - 3) * -4, r * 0.45, 0, 7); g.fill(); } }
      const fish = (x, y, sc, col, dir) => { g.save(); g.translate(x, y); g.scale(dir * sc, sc); g.fillStyle = col; g.beginPath(); g.ellipse(0, 0, 40, 20, 0, 0, 7); g.fill(); g.beginPath(); g.moveTo(-34, 0); g.lineTo(-62, -18); g.lineTo(-62, 18); g.fill(); g.fillStyle = "#fff"; g.beginPath(); g.arc(22, -5, 6, 0, 7); g.fill(); g.fillStyle = "#111"; g.beginPath(); g.arc(24, -5, 3, 0, 7); g.fill(); g.strokeStyle = "rgba(255,255,255,.5)"; g.lineWidth = 3; g.beginPath(); g.arc(0, 0, 14, -1, 1); g.stroke(); g.restore(); };
      for (let i = 0; i < 14; i++) fish(rnd() * W, H * (0.12 + rnd() * 0.5), 0.5 + rnd() * 0.9, ["#ffd84a", "#ff8a4a", "#3fe0e8", "#ff5bd0", "#7cff7a"][i % 5], rnd() < 0.5 ? 1 : -1);
      g.fillStyle = "rgba(255,255,255,.35)"; for (let i = 0; i < 80; i++) { g.beginPath(); g.arc(rnd() * W, rnd() * H, 2 + rnd() * 7, 0, 7); g.fill(); }
      // a big friendly turtle
      g.save(); g.translate(W * (0.3 + rnd() * 0.4), H * 0.3); g.fillStyle = "#3fbf7a"; [[-60, -30], [60, -30], [-50, 34], [50, 34]].forEach(([a, b]) => { g.beginPath(); g.ellipse(a, b, 30, 13, a * b > 0 ? 0.5 : -0.5, 0, 7); g.fill(); }); g.beginPath(); g.arc(88, 0, 22, 0, 7); g.fill(); g.fillStyle = "#1f7a5a"; g.beginPath(); g.ellipse(0, 0, 70, 50, 0, 0, 7); g.fill(); g.strokeStyle = "#7cdf8a"; g.lineWidth = 4; for (let k = -1; k <= 1; k++) { g.beginPath(); g.ellipse(k * 30, 0, 18, 30, 0, 0, 7); g.stroke(); } g.fillStyle = "#111"; g.beginPath(); g.arc(98, -6, 4, 0, 7); g.fill(); g.restore(); });
    const wallArt = (w, h, x, y, z, ry, seed) => { const m = new T.Mesh(new T.PlaneGeometry(w, h), new T.MeshLambertMaterial({ map: mural(w, h, seed), emissive: "#ffffff", emissiveIntensity: 0.18 })); m.material.emissiveMap = m.material.map; m.rotation.y = ry; add(m, x, y, z); box(ry ? 0.04 : w + 0.12, 0.06, ry ? w + 0.12 : 0.04, glow("#3fe0e8"), x + (ry ? Math.sign(-x) * 0.01 : 0), y + h / 2 + 0.04, z); box(ry ? 0.04 : w + 0.12, 0.06, ry ? w + 0.12 : 0.04, glow("#3fe0e8"), x + (ry ? Math.sign(-x) * 0.01 : 0), y - h / 2 - 0.04, z); };
    wallArt(8.6, 3.1, -15.97, 2.55, -1.0, Math.PI / 2, 21);   // left wall above Hoop Shot
    wallArt(5.4, 3.1, 15.97, 2.55, -9.2, -Math.PI / 2, 33);   // right wall behind the safari ride
    wallArt(10.0, 1.9, 1.5, 3.25, -11.97, 0, 45);            // back wall over the coin pushers
    // the big TIDEPOOL ARCADE sign on the back wall, with a neon fish
    sign([["TIDEPOOL ARCADE", 150, "#ffffff", 800, 0.5, "#ff5bd0"]], 6.6, 0.9, { w: 2048, h: 280 }, 11.9, 5.2, -11.9, 0);
  }
  { // round pillars wrapped in neon rings, and a ceiling of soft tiles
    [[6.2, -1.6], [-6.2, 6.6], [6.2, 6.6]].forEach(([x, z], k) => { const p = new T.Mesh(new T.CylinderGeometry(0.32, 0.32, HH, 20), lam("#1d1846")); add(p, x, HH / 2, z);
      [0.5, 1.8, 3.1, 4.4].forEach((y, j) => { const r = new T.Mesh(new T.TorusGeometry(0.34, 0.025, 6, 28), glow(["#ff5bd0", "#3fe0e8", "#ffd84a", "#7cff7a"][(j + k) % 4])); r.rotation.x = Math.PI / 2; add(r, x, y, z); PILL.push(r); });
      block(x - 0.35, z - 0.35, x + 0.35, z + 0.35); });
    const tiles = tex(256, 256, (g) => { g.fillStyle = "#121034"; g.fillRect(0, 0, 256, 256); g.strokeStyle = "#1e1b4a"; g.lineWidth = 6; for (let i = 0; i <= 256; i += 64) { g.beginPath(); g.moveTo(i, 0); g.lineTo(i, 256); g.stroke(); g.beginPath(); g.moveTo(0, i); g.lineTo(256, i); g.stroke(); } }, [8, 6]);
    ceil.material = new T.MeshLambertMaterial({ map: tiles });
  }
  { // big inflatable sea friends hanging from the ceiling, swaying a little
    [[-9, 1.5, "#ff8a4a", 1.4], [3.5, 3.5, "#3fe0e8", 1.8], [9.5, -4.5, "#9b7bff", 1.2], [-3, 7.5, "#ffd84a", 1.1]].forEach(([x, z, col, sc], k) => {
      const g = new T.Group(); g.position.set(x, 4.65, z); g.scale.setScalar(sc); S.add(g); const m = phong(col, 40); const wh = lam("#ffffff"), dk = lam("#111");
      const b = new T.Mesh(new T.SphereGeometry(0.5, 16, 12), m); b.scale.set(1.5, 0.75, 0.6); g.add(b);
      const tail = new T.Mesh(new T.ConeGeometry(0.32, 0.55, 4), m); tail.rotation.z = Math.PI / 2; tail.position.x = -0.95; tail.scale.z = 0.3; g.add(tail);
      const fin = new T.Mesh(new T.ConeGeometry(0.2, 0.35, 4), m); fin.position.set(0, 0.42, 0); fin.scale.z = 0.25; g.add(fin);
      [-1, 1].forEach((s) => { const e = new T.Mesh(new T.SphereGeometry(0.08, 8, 6), wh); e.position.set(0.5, 0.08, s * 0.26); g.add(e); const p = new T.Mesh(new T.SphereGeometry(0.04, 8, 6), dk); p.position.set(0.55, 0.08, s * 0.31); g.add(p); });
      box(0.01, 1.0, 0.01, lam("#666"), 0, 0.85, 0, g); HANG.push({ g, k, y: 4.65 });
    });
  }
  { // party corner: round tables with balloons, a pizza and cups, near the Snack Shack
    [].forEach(([x, z], k) => { const top = new T.Mesh(new T.CylinderGeometry(0.62, 0.62, 0.05, 24), phong("#e8e4f0", 60)); add(top, x, 0.76, z); const leg = new T.Mesh(new T.CylinderGeometry(0.06, 0.25, 0.74, 10), lam("#2a2850")); add(leg, x, 0.37, z);
      for (let j = 0; j < 4; j++) { const a = j * Math.PI / 2 + 0.4, st = new T.Mesh(new T.CylinderGeometry(0.2, 0.2, 0.06, 14), lam(["#ff5bd0", "#3fe0e8", "#ffd84a", "#7cff7a"][(j + k) % 4])); add(st, x + Math.cos(a) * 0.95, 0.48, z + Math.sin(a) * 0.95); const sl = new T.Mesh(new T.CylinderGeometry(0.04, 0.04, 0.46, 6), lam("#333")); add(sl, x + Math.cos(a) * 0.95, 0.23, z + Math.sin(a) * 0.95); }
      const pz = new T.Mesh(new T.CylinderGeometry(0.24, 0.24, 0.02, 20), lam("#e8a84a")); add(pz, x, 0.795, z); for (let j = 0; j < 7; j++) { const pp = new T.Mesh(new T.CylinderGeometry(0.025, 0.025, 0.01, 8), lam("#c8302c")); add(pp, x + Math.cos(j) * 0.14, 0.81, z + Math.sin(j * 1.7) * 0.14); }
      for (let j = 0; j < 3; j++) { const cup = new T.Mesh(new T.CylinderGeometry(0.04, 0.03, 0.12, 10), lam(["#ff5bd0", "#3fe0e8", "#ffd84a"][j])); add(cup, x + Math.cos(j * 2 + 1) * 0.42, 0.84, z + Math.sin(j * 2 + 1) * 0.42); }
      for (let j = 0; j < 3; j++) { const bl = new T.Mesh(new T.SphereGeometry(0.17, 12, 10), phong(["#ff5bd0", "#3fe0e8", "#ffd84a", "#9b7bff"][(j + k) % 4], 90)); bl.scale.y = 1.2; const bx = x + 0.25 + j * 0.16 - 0.16, bz = z - 0.2 + j * 0.1, by = 2.0 + j * 0.18; add(bl, bx, by, bz); BALL2.push({ m: bl, x: bx, y: by, z: bz, k: j + k * 3 }); const str = box(0.004, by - 0.8, 0.004, lam("#ddd"), (x + 0.25 + bx) / 2, (by + 0.8) / 2 - 0.1, (z + bz) / 2); }
      block(x - 0.7, z - 0.7, x + 0.7, z + 0.7); });
    // Snack Shack against the left wall: counter, menu board, a slushie machine with swirling colours, popcorn
    const x = -15.2, z = 6.4; box(0.9, 1.05, 3.2, lam("#c8202c", "#200404"), x + 0.2, 0.52, z); box(1.0, 0.06, 3.3, phong("#f4f1e8", 60), x + 0.2, 1.08, z);
    plate2(textTex([["STARLITE DINER", 92, "#ff3b6b", 800, 0.2, "#ff3b6b"], ["Burgers · Fries · Pizza · Milkshakes · Slushies", 34, "#ffffff", 500, 0.47], ["Free for everyone in the Lobby", 30, "#7cff7a", 600, 0.7]], { w: 1024, h: 420, bg: "#14102e" }), x - 0.78, 2.6, z, 3.0, 1.25, Math.PI / 2);
    for (let k = 0; k < 2; k++) { const sm = new T.Mesh(new T.CylinderGeometry(0.17, 0.17, 0.42, 16), new T.MeshBasicMaterial({ map: SLUSH, toneMapped: false })); add(sm, x + 0.15, 1.32, z - 1.1 + k * 0.42); }
    const pc = new T.Mesh(new T.BoxGeometry(0.45, 0.55, 0.45), new T.MeshLambertMaterial({ color: "#ffe9a0", transparent: true, opacity: 0.5 })); add(pc, x + 0.15, 1.38, z + 1.0); for (let k = 0; k < 18; k++) { const pk = new T.Mesh(new T.SphereGeometry(0.03, 6, 4), lam("#fff6d8")); add(pk, x + 0.15 + (Math.random() - 0.5) * 0.35, 1.13 + Math.random() * 0.14, z + 1.0 + (Math.random() - 0.5) * 0.35); }
    block(x - 0.3, z - 1.65, x + 0.7, z + 1.65); USE.push({ x: x + 1.3, z, r: 0.8, label: "Starlite Diner: order food (free)", act: () => orderFood() });
  }
  function plate2(t, x, y, z, w, h, ry) { const m = new T.Mesh(new T.PlaneGeometry(w, h), new T.MeshBasicMaterial({ map: t, toneMapped: false })); m.rotation.y = ry || 0; return add(m, x, y, z); }
  { // glass doors with frames and push bars, a mat, and the Boardwalk night through the glass
    const fr = lam("#8a8fa8"); [-1.6, 0, 1.6].forEach((x) => box(0.1, 3.0, 0.14, fr, x, 1.5, HD + 0.05)); box(3.3, 0.12, 0.14, fr, 0, 3.0, HD + 0.05);
    [-0.8, 0.8].forEach((x) => { box(1.2, 0.05, 0.05, phong("#e0e4ee", 100), x, 1.05, HD - 0.04); add(new T.Mesh(new T.PlaneGeometry(1.5, 2.9), new T.MeshLambertMaterial({ color: "#bfe6ff", transparent: true, opacity: 0.1, depthWrite: false })), x, 1.5, HD + 0.02); });
    const mat = new T.Mesh(new T.PlaneGeometry(3.0, 1.4), new T.MeshLambertMaterial({ map: tex(256, 128, (g) => { g.fillStyle = "#1a1d2e"; g.fillRect(0, 0, 256, 128); g.fillStyle = "#ff5bd0"; g.font = `800 26px ${FONT}`; g.textAlign = "center"; g.fillText("WELCOME, PLAYER ONE", 128, 72); }) })); mat.rotation.x = -Math.PI / 2; add(mat, 0, 0.012, HD - 0.9);
  }

  // ---------- other visitors: a few Toy Blocks people having fun (in Glowfin, these are the real people in your Lobby) ----------
  // ===== Toy Blocks people: copied as is from the Boardwalk (boardwalk-19), so everyone in every Lobby place looks the same =====
  // ---------- Toy Blocks people: boy and girl bodies, hair, clothes, accessories ----------
  // Every character is 5 meshes (body+head, 2 legs, 2 arms) sharing ONE vertex-coloured material, so crowds stay cheap.
  const BLOCK_M = new T.MeshLambertMaterial({ vertexColors: true });
  const SKINS = ["#f6d2b4", "#e9b48c", "#c98e62", "#9a6440", "#6e4428", "#ffdcc2"];
  const HAIRC = ["#2a1a12", "#5a3418", "#a8642a", "#e8c46a", "#d8d2c8", "#1a1a22", "#c8402c", "#6a3a8a", "#3fa0d0", "#ff8fb1"];
  const CLOTH = ["#e33a3a", "#2a6fd6", "#1f8f6e", "#ffd84a", "#9b4fd6", "#ff8a4a", "#f4f1e8", "#2b3138", "#ff6fa8", "#3fe0e8", "#7a5232", "#4a7a3a"];
  const HAIR_B = ["short", "spiky", "buzz", "curly", "swoop", "mohawk"], HAIR_G = ["long", "ponytail", "bob", "buns", "pigtails", "braid"];
  const ACCS = ["none", "cap", "beanie", "glasses", "headphones", "backpack", "scarf", "bow", "sunglasses", "flower", "bucket", "necklace"];
  // later boxes are drawn a hair bigger than earlier ones, so two colours never share a surface (that flickers on TVs)
  function layered(boxes) { return boxes.map((b, i) => { const e = i * 0.0007; const c = b.slice(); c[0] += e; c[1] += e; c[2] += e; return c; }); }
  function blockGeo(boxes) { // boxes: [w,h,d, x,y,z, colour, rx?]
    boxes = layered(boxes);
    const pos = [], nor = [], col = [], c = new T.Color(), m4 = new T.Matrix4(), eu = new T.Euler();
    boxes.forEach(([w, h, d, x, y, z, hex, rx, ry, rz]) => { const g = new T.BoxGeometry(w, h, d).toNonIndexed(); eu.set(rx || 0, ry || 0, rz || 0); m4.makeRotationFromEuler(eu); m4.setPosition(x, y, z); g.applyMatrix4(m4);
      c.set(hex); const p = g.attributes.position.array, n = g.attributes.normal.array; for (let i = 0; i < p.length; i += 3) { pos.push(p[i], p[i + 1], p[i + 2]); nor.push(n[i], n[i + 1], n[i + 2]); col.push(c.r, c.g, c.b); } g.dispose(); });
    const g = new T.BufferGeometry(); g.setAttribute("position", new T.Float32BufferAttribute(pos, 3)); g.setAttribute("normal", new T.Float32BufferAttribute(nor, 3)); g.setAttribute("color", new T.Float32BufferAttribute(col, 3)); return g;
  }
  let OUTFIT_N = 0;
  function randomOutfit(seed) { let s = (seed * 9301 + 49297) % 233280 || 7; const r = () => { s = (s * 16807) % 2147483647; return (s - 1) / 2147483646; }; const pick = (a) => a[Math.floor(r() * a.length)];
    const girl = r() < 0.5; return { girl, skin: pick(SKINS), hair: girl ? pick(HAIR_G) : pick(HAIR_B), hairC: pick(HAIRC), top: pick(CLOTH), topStyle: pick(girl ? ["tee", "tee", "dress", "hoodie", "stripes"] : ["tee", "tee", "hoodie", "stripes", "jacket"]), bottom: pick(["#2a3a8a", "#2b3138", "#7a5232", "#3a5a8a", "#e9e2cf", "#4a4a52"]), bottomStyle: girl ? pick(["pants", "skirt", "shorts"]) : pick(["pants", "pants", "shorts"]), shoes: pick(["#f4f1e8", "#1d1e24", "#e33a3a", "#2a6fd6", "#ffd84a"]), acc: r() < 0.55 ? pick(ACCS.filter((a) => girl || (a !== "bow" && a !== "flower"))) : "none", accC: pick(CLOTH) }; }
  function hairBoxes(o, H) { const c = o.hairC, B = [], y = H.headY, hs = H.head / 2;
    const cap = () => { B.push([H.head + 0.04, 0.1, H.head + 0.04, 0, y + hs + 0.03, 0, c], [H.head + 0.04, 0.22, 0.06, 0, y + hs - 0.08, -hs - 0.01, c]); };
    switch (o.hair) {
      case "short": cap(); B.push([0.06, 0.12, H.head + 0.02, -hs - 0.01, y + hs - 0.06, -0.02, c], [0.06, 0.12, H.head + 0.02, hs + 0.01, y + hs - 0.06, -0.02, c], [H.head + 0.04, 0.06, 0.08, 0, y + hs - 0.01, hs - 0.02, c]); break;
      case "spiky": cap(); for (let k = 0; k < 6; k++) B.push([0.09, 0.14, 0.09, -0.13 + (k % 3) * 0.13, y + hs + 0.12, -0.06 + Math.floor(k / 3) * 0.12, c, 0.3 - Math.floor(k / 3) * 0.6, 0, ((k % 3) - 1) * 0.4]); break;
      case "buzz": B.push([H.head + 0.02, 0.04, H.head + 0.02, 0, y + hs + 0.01, 0, c]); break;
      case "curly": for (let k = 0; k < 12; k++) B.push([0.12, 0.12, 0.12, -0.15 + (k % 4) * 0.1, y + hs + 0.02 + (k % 2) * 0.03, -0.15 + Math.floor(k / 4) * 0.13, c]); B.push([H.head + 0.06, 0.2, 0.08, 0, y + hs - 0.08, -hs - 0.02, c]); break;
      case "swoop": cap(); B.push([H.head * 0.7, 0.08, 0.14, 0.05, y + hs + 0.06, hs - 0.03, c, 0, 0, -0.25]); break;
      case "mohawk": B.push([0.08, 0.16, H.head + 0.04, 0, y + hs + 0.08, 0, c]); break;
      case "long": cap(); B.push([H.head + 0.06, 0.55, 0.08, 0, y + hs - 0.3, -hs - 0.02, c], [0.06, 0.38, 0.2, -hs - 0.02, y + hs - 0.21, -0.06, c], [0.06, 0.38, 0.2, hs + 0.02, y + hs - 0.21, -0.06, c], [H.head + 0.04, 0.07, 0.07, 0, y + hs - 0.02, hs - 0.02, c]); break;
      case "ponytail": cap(); B.push([H.head + 0.04, 0.07, 0.07, 0, y + hs - 0.02, hs - 0.02, c], [0.12, 0.12, 0.1, 0, y + hs - 0.02, -hs - 0.06, o.accC], [0.12, 0.4, 0.12, 0, y + hs - 0.24, -hs - 0.12, c, 0.25]); break;
      case "bob": cap(); B.push([0.07, 0.32, H.head + 0.04, -hs - 0.02, y + hs - 0.14, -0.01, c], [0.07, 0.32, H.head + 0.04, hs + 0.02, y + hs - 0.14, -0.01, c], [H.head + 0.06, 0.32, 0.07, 0, y + hs - 0.14, -hs - 0.02, c], [H.head + 0.04, 0.08, 0.07, 0, y + hs - 0.03, hs - 0.02, c]); break;
      case "buns": cap(); B.push([0.15, 0.15, 0.15, -0.13, y + hs + 0.1, -0.03, c], [0.15, 0.15, 0.15, 0.13, y + hs + 0.1, -0.03, c], [H.head + 0.04, 0.07, 0.07, 0, y + hs - 0.02, hs - 0.02, c]); break;
      case "pigtails": cap(); B.push([H.head + 0.04, 0.07, 0.07, 0, y + hs - 0.02, hs - 0.02, c]); [-1, 1].forEach((sd) => B.push([0.12, 0.1, 0.1, sd * (hs + 0.05), y + hs - 0.08, -0.04, o.accC], [0.11, 0.28, 0.11, sd * (hs + 0.08), y + hs - 0.27, -0.04, c, 0, 0, sd * 0.15])); break;
      case "braid": cap(); B.push([H.head + 0.04, 0.07, 0.07, 0, y + hs - 0.02, hs - 0.02, c]); for (let k = 0; k < 5; k++) B.push([0.12 - k * 0.01, 0.1, 0.12 - k * 0.01, 0, y + hs - 0.12 - k * 0.1, -hs - 0.08, c, 0, 0.4 * (k % 2 ? 1 : -1)]); B.push([0.09, 0.05, 0.09, 0, y + hs - 0.62, -hs - 0.08, o.accC]); break; }
    if (["cap", "beanie", "bucket"].includes(o.acc)) return B.filter((b) => b[4] - b[1] / 2 < y + hs - 0.01);
    return B; }
  // how far each hairstyle sticks out at the sides and the top of the head, so ear-level extras touch the hair instead of floating
  const HAIR_SIDE = { short: 0.04, long: 0.05, bob: 0.055 }, HAIR_TOP = { buzz: 0.03, spiky: 0.12, curly: 0.11, swoop: 0.1, mohawk: 0.09 };
  function accBoxes(o, H) { const B = [], y = H.headY, hs = H.head / 2, c = o.accC, side = hs + (HAIR_SIDE[o.hair] || 0), top = y + hs + (HAIR_TOP[o.hair] || 0.08);
    switch (o.acc) {
      case "cap": case "beanie": case "bucket": {
        // hats grow to fit over the hair underneath them (long hair at the back, bob sides), so no hair pokes through
        const pad = { cap: 0.025, beanie: 0.03, bucket: 0.04 }[o.acc]; let x0 = -hs - pad, x1 = hs + pad, z0 = -hs - pad, z1 = hs + pad;
        hairBoxes(Object.assign({}, o, { acc: "none" }), H).forEach(([w, h2, d, bx, by, bz]) => { if (by + h2 / 2 < y + hs - 0.07 || by - h2 / 2 > y + hs + 0.02 || Math.abs(bx) > hs + 0.03 || Math.abs(bz) > hs + 0.03) return; /* ties, ponytails and pigtails hang outside the hat */ x0 = Math.min(x0, bx - w / 2 - 0.012); x1 = Math.max(x1, bx + w / 2 + 0.012); z0 = Math.min(z0, bz - d / 2 - 0.012); z1 = Math.max(z1, bz + d / 2 + 0.012); });
        const W = x1 - x0, D = z1 - z0, cx = (x0 + x1) / 2, cz = (z0 + z1) / 2;
        if (o.acc === "cap") B.push([W, 0.13, D, cx, y + hs + 0.05, cz, c], [H.head * 0.9, 0.03, 0.18, 0, y + hs - 0.01, z1 + 0.07, c]);
        if (o.acc === "beanie") B.push([W, 0.18, D, cx, y + hs + 0.05, cz, c], [W + 0.02, 0.06, D + 0.02, cx, y + hs - 0.04, cz, "#f4f1e8"], [0.08, 0.08, 0.08, cx, y + hs + 0.18, cz, "#f4f1e8"]);
        if (o.acc === "bucket") B.push([W, 0.16, D, cx, y + hs + 0.06, cz, c], [W + 0.18, 0.03, D + 0.18, cx, y + hs - 0.02, cz, c]);
        break; }
      case "glasses": case "sunglasses": { const f = o.acc === "glasses" ? "#1d1e24" : "#111111", l = o.acc === "glasses" ? "#bfe6ff" : "#151520"; [-1, 1].forEach((s) => B.push([0.12, 0.09, 0.02, s * 0.085, y + 0.02, hs + 0.02, f], [0.09, 0.06, 0.01, s * 0.085, y + 0.02, hs + 0.032, l])); B.push([0.06, 0.02, 0.02, 0, y + 0.04, hs + 0.02, f]); break; }
      case "headphones": { const bx = side + 0.04, by = top + 0.025, cy = y + hs - 0.08; B.push([bx * 2 + 0.05, 0.05, 0.08, 0, by, 0, "#2b3138"]); [-1, 1].forEach((s) => B.push([0.05, by - cy, 0.06, s * bx, (by + cy) / 2, 0, "#2b3138"], [0.08, 0.17, 0.17, s * bx, y, 0, c])); break; }
      case "backpack": B.push([0.32, 0.36, 0.14, 0, H.torsoY + 0.02, -H.torsoD / 2 - 0.07, c], [0.26, 0.12, 0.04, 0, H.torsoY - 0.08, -H.torsoD / 2 - 0.15, "#2b3138"]); [-1, 1].forEach((s) => B.push([0.05, 0.02, H.torsoD + 0.03, s * 0.1, H.leg + H.torsoH + 0.008, -0.005, "#2b3138"], [0.05, 0.36, 0.02, s * 0.1, H.torsoY + 0.06, H.torsoD / 2 + 0.012, "#2b3138"])); break;   // straps over the shoulders
      case "scarf": B.push([H.torsoW - 0.03, 0.1, H.torsoD + 0.06, 0, H.torsoY + H.torsoH / 2 - 0.02, 0, c], [0.1, 0.28, 0.04, 0.1, H.torsoY + 0.08, H.torsoD / 2 + 0.03, c]); break;
      case "bow": B.push([0.05, 0.1, 0.1, side + 0.025, y + hs - 0.03, -0.06, c], [0.05, 0.1, 0.1, side + 0.025, y + hs - 0.03, 0.1, c], [0.06, 0.06, 0.06, side + 0.03, y + hs - 0.03, 0.02, c]); break;   // on the side of the head, above the ear
      case "flower": B.push([0.06, 0.12, 0.12, side + 0.03, y + hs - 0.03, 0.06, "#ff6fa8"], [0.04, 0.05, 0.05, side + 0.065, y + hs - 0.03, 0.06, "#ffd84a"]); break;   // tucked above the ear
      case "necklace": B.push([H.torsoW * 0.55, 0.03, 0.02, 0, H.torsoY + H.torsoH / 2 - 0.06, H.torsoD / 2 + 0.01, "#e6c25a"], [0.05, 0.05, 0.02, 0, H.torsoY + H.torsoH / 2 - 0.11, H.torsoD / 2 + 0.015, "#3fe0e8"]); break; }
    return B; }
  function blockPerson(o) {
    const g = new T.Group(), girl = o.girl, H = { leg: 0.56, torsoH: 0.5, torsoW: girl ? 0.38 : 0.42, torsoD: 0.22, head: 0.36 }; H.torsoY = H.leg + H.torsoH / 2; H.headY = H.leg + H.torsoH + 0.02 + H.head / 2;
    const top = o.top, dark = new T.Color(top).multiplyScalar(0.7).getStyle();
    // body: torso + clothes details + head, face, hair, accessories
    const B = [[H.torsoW, H.torsoH, H.torsoD, 0, H.torsoY, 0, top], [0.14, 0.04, H.torsoD + 0.01, 0, H.leg + H.torsoH - 0.01, 0, o.skin]];
    if (o.topStyle === "stripes") for (let k = 0; k < 3; k++) B.push([H.torsoW + 0.01, 0.05, H.torsoD + 0.01, 0, H.leg + 0.12 + k * 0.14, 0, "#f4f1e8"]);
    if (o.topStyle === "hoodie") B.push([H.torsoW * 0.8, 0.12, 0.03, 0, H.torsoY - 0.12, H.torsoD / 2 + 0.01, dark], [H.torsoW - 0.05, 0.14, 0.1, 0, H.leg + H.torsoH + 0.02, -H.torsoD / 2, dark]);
    if (o.topStyle === "jacket") B.push([0.04, H.torsoH, 0.01, 0, H.torsoY, H.torsoD / 2 + 0.005, "#e9e2cf"], [H.torsoW / 2 - 0.02, H.torsoH, 0.02, -H.torsoW / 4 - 0.01, H.torsoY, H.torsoD / 2 + 0.01, dark], [H.torsoW / 2 - 0.02, H.torsoH, 0.02, H.torsoW / 4 + 0.01, H.torsoY, H.torsoD / 2 + 0.01, dark]);
    if (o.topStyle === "tee") B.push([0.1, 0.1, 0.01, 0.08, H.torsoY + 0.08, H.torsoD / 2 + 0.005, "#f4f1e8"]);
    if (o.topStyle === "dress" || o.bottomStyle === "skirt") { const sc = o.topStyle === "dress" ? top : o.bottom; B.push([H.torsoW + 0.04, 0.26, H.torsoD + 0.1, 0, H.leg - 0.06, 0, sc]); }
    else B.push([H.torsoW + 0.006, 0.1, H.torsoD + 0.01, 0, H.leg + 0.04, 0, o.bottom], [H.torsoW + 0.012, 0.03, H.torsoD + 0.02, 0, H.leg + 0.1, 0, "#2b2b30"]);
    // head and face
    B.push([H.head, H.head, H.head, 0, H.headY, 0, o.skin]);
    [-1, 1].forEach((s) => { B.push([0.05, 0.075, 0.01, s * 0.08, H.headY + 0.02, H.head / 2 + 0.005, "#1a1a1a"], [0.02, 0.025, 0.01, s * 0.07, H.headY + 0.035, H.head / 2 + 0.011, "#ffffff"]);
      if (girl) B.push([0.06, 0.014, 0.01, s * 0.085, H.headY + 0.085, H.head / 2 + 0.005, "#3a2a22", 0, 0, -s * 0.12], [0.025, 0.012, 0.01, s * 0.115, H.headY + 0.058, H.head / 2 + 0.006, "#1a1a1a", 0, 0, s * 0.35], [0.06, 0.03, 0.01, s * 0.12, H.headY - 0.06, H.head / 2 + 0.004, "#ff9aa8"]);
      else B.push([0.07, 0.018, 0.01, s * 0.08, H.headY + 0.08, H.head / 2 + 0.005, o.hairC]); });
    B.push([0.1, 0.022, 0.01, 0, H.headY - 0.07, H.head / 2 + 0.005, "#7a2a2a"], [0.03, 0.02, 0.01, -0.05, H.headY - 0.06, H.head / 2 + 0.005, "#7a2a2a"], [0.03, 0.02, 0.01, 0.05, H.headY - 0.06, H.head / 2 + 0.005, "#7a2a2a"]);
    B.push(...hairBoxes(o, H), ...accBoxes(o, H));
    const body = new T.Mesh(blockGeo(B), BLOCK_M); g.add(body);
    // legs (pivot at the hip) and arms (pivot at the shoulder)
    const legs = [-1, 1].map((s) => { const L = [];
      if (o.bottomStyle === "shorts") L.push([0.17, 0.22, 0.18, 0, -0.11, 0, o.bottom], [0.15, 0.3, 0.16, 0, -0.37, 0, o.skin]);
      else if (o.bottomStyle === "skirt" || o.topStyle === "dress") L.push([0.15, 0.48, 0.16, 0, -0.28, 0, o.skin], [0.155, 0.14, 0.165, 0, -0.44, 0, "#f4f1e8"]);
      else L.push([0.17, 0.5, 0.18, 0, -0.25, 0, o.bottom]);
      L.push([0.18, 0.08, 0.24, 0, -0.52, 0.03, o.shoes], [0.185, 0.02, 0.245, 0, -0.555, 0.03, "#f4f1e8"]);
      const m = new T.Mesh(blockGeo(L), BLOCK_M); m.position.set(s * (H.torsoW / 4 + 0.005), H.leg, 0); g.add(m); return m; });
    const arms = [-1, 1].map((s) => { const sl = o.topStyle === "tee" || o.topStyle === "stripes" || o.topStyle === "dress"; const A = sl ? [[0.14, 0.18, 0.15, 0, -0.07, 0, top], [0.12, 0.3, 0.13, 0, -0.3, 0, o.skin]] : [[0.14, 0.42, 0.15, 0, -0.19, 0, top], [0.145, 0.05, 0.155, 0, -0.39, 0, o.topStyle === "hoodie" ? dark : top]];
      A.push([0.12, 0.1, 0.12, 0, -0.48, 0, o.skin]); const m = new T.Mesh(blockGeo(A), BLOCK_M); m.position.set(s * (H.torsoW / 2 + 0.075), H.leg + H.torsoH - 0.06, 0); m.rotation.z = s * 0.06; g.add(m); return m; });
    g.userData.limbs = { legs, arms }; g.userData.H = H; return g;
  }
  function poseSit(g) { const L = g.userData.limbs; if (!L) return; L.legs.forEach((l) => (l.rotation.x = -Math.PI / 2)); L.arms.forEach((a) => (a.rotation.x = -0.5)); }
  function poseWalk(g, ph, amt) { const L = g.userData.limbs; if (!L) return; const w = Math.sin(ph) * (amt || 0.55); L.legs[0].rotation.x = w; L.legs[1].rotation.x = -w; L.arms[0].rotation.x = -w * 0.8; L.arms[1].rotation.x = w * 0.8; }
  function poseCheer(g, t) { const L = g.userData.limbs; if (!L) return; L.arms.forEach((a, i) => { a.rotation.x = -2.9 + Math.sin(t * 3 + i) * 0.15; }); }
  // keeps the old call signature: friend(colour, size). The colour becomes the shirt; everything else comes from a seeded outfit.
  function friend(col, s, outfit) { const o = Object.assign(randomOutfit(++OUTFIT_N * 7 + (col ? parseInt(col.slice(1, 4), 16) : 0)), col ? { top: col } : {}, outfit || {});
    const g = blockPerson(o); g.scale.setScalar((s || 1) * 1.08); g.userData.outfit = o; return g; }

  // arcade wrapper: an outer group that faces -z like the rest of this file, holding a Boardwalk person turned round
  function person(col, x, z, ry, outfit) { const g = new T.Group(); g.position.set(x, 0, z); g.rotation.y = ry; S.add(g); const inner = friend(col, 1.0, outfit); inner.rotation.y = Math.PI; g.add(inner); const L = inner.userData.limbs; return { g, inner, arms: L.arms, legs: L.legs }; }
  const NPC = [];
  { const L = SR.lanes[5]; const p = person("#3fe0e8", L.x0 + 0.05, L.zf + 0.62, 0); L.npc = { p, t: 2 }; NPC.push({ kind: "lane", L, p }); startLaneGame(L); }
  { const L = SR.lanes[4]; const p = person("#ff8a4a", L.x0 + 0.85, L.zf + 1.2, -0.5); NPC.push({ kind: "watch", p }); }
  { const st = CP.st[3]; const wp = new T.Vector3(); st.G.localToWorld(wp.set(0, 0, 0.55)); const p = person("#ff5bd0", wp.x, wp.z, Math.PI); st.npc = { t: 1 }; NPC.push({ kind: "push", st, p }); }
  { const p = person("#7cff7a", 11.7, 7.4, -Math.PI / 2); NPC.push({ kind: "shop", p }); }
  { const p = person("#ffd84a", -9.7, 10.4, Math.PI); NPC.push({ kind: "cab", p }); }
  function npcTick(dt, now) {
    NPC.forEach((n) => { const a = n.p.arms;
      if (n.kind === "lane") { const L = n.L, nx = L.npc; nx.t -= dt; a[1].rotation.x = nx.t > 0.5 ? -0.3 + Math.sin(Math.min(1, (2.2 - nx.t) / 0.6) * Math.PI) * 0.0 : -0.3 - (0.5 - nx.t) * 2.4;
        if (nx.t <= 0) { if (!L.inPlay) startLaneGame(L); throwBall(L, (Math.random() - 0.5) * 0.1, 3.95 + Math.random() * 0.5, 0); nx.t = 3.2 + Math.random() * 1.5; } }
      else if (n.kind === "watch") { a[0].rotation.x = -0.4 + Math.sin(now * 2) * 0.05; a[1].rotation.x = Math.sin(now * 1.3) > 0.85 ? -2.6 : -0.2; n.p.inner.rotation.y = Math.PI + Math.sin(now * 0.7) * 0.3; }
      else if (n.kind === "push") { const st = n.st; st.npc.t -= dt; a[1].rotation.x = -1.1 + Math.max(0, st.npc.t - 0.8) * -0.6; if (st.npc.t <= 0) { st.aim = Math.sin(now * 0.4) * 0.2; st.cool = 0; dropCoin(st, true); st.npc.t = 1.6 + Math.random(); } }
      else if (n.kind === "shop") { a[1].rotation.x = -0.6 + Math.sin(now * 1.5) * 0.4; a[0].rotation.x = -0.2; }
      else { a[0].rotation.x = -1.05 + Math.sin(now * 9) * 0.06; a[1].rotation.x = -1.05 + Math.sin(now * 13 + 1) * 0.08; }
    });
  }
  // little background arcade sounds: far-off jingles and coin drops, softly
  let amb = 2; function ambient(dt) { if (!AC || ME.mode === "lane") return; amb -= dt; if (amb > 0) return; amb = 1.5 + Math.random() * 3; const k = Math.random(); if (k < 0.4) [0, 1, 2].forEach((j) => setTimeout(() => beep(660 * Math.pow(1.19, j + Math.floor(Math.random() * 3)), 0.09, "square", 0.008), j * 110)); else if (k < 0.7) beep(2600 + Math.random() * 900, 0.05, "triangle", 0.007); else beep(330, 0.25, "sine", 0.008, 220); }
  function detailTick(dt, now) {
    PILL.forEach((r, k) => (r.material.color.setHSL(((now * 0.05 + k * 0.07) % 1), 1, 0.6)));
    HANG.forEach((h) => { h.g.rotation.y = Math.sin(now * 0.25 + h.k) * 0.5 + h.k; h.g.position.y = h.y + Math.sin(now * 0.6 + h.k) * 0.05; });
    BALL2.forEach((b) => { b.m.position.set(b.x + Math.sin(now * 0.7 + b.k) * 0.04, b.y + Math.sin(now * 0.9 + b.k) * 0.03, b.z); });
    SLUSH.offset.x = (now * 0.08) % 1;
    CABS.forEach((c) => { const g = c.scr.userData.g; if (!g) return; if ((Math.floor(now * 8) + c.k) % 2) return; g.fillStyle = ["#123a6a", "#1a0a3a", "#3a1030", "#0a3a4a"][c.k]; g.fillRect(0, 0, 160, 128); g.fillStyle = c.ac; const t2 = now * (1 + c.k * 0.3);
      if (c.k === 0) { g.fillStyle = "#3a4a6a"; g.fillRect(40, 0, 80, 128); g.fillStyle = "#fff"; for (let y = (t2 * 120) % 32 - 32; y < 128; y += 32) g.fillRect(78, y, 4, 16); g.fillStyle = c.ac; g.fillRect(70 + Math.sin(t2) * 25, 96, 20, 24); }
      else if (c.k === 1) { g.fillStyle = "#fff"; for (let i = 0; i < 20; i++) g.fillRect((i * 37) % 160, (i * 53 + t2 * 60) % 128, 2, 2); g.fillStyle = c.ac; g.fillRect(70 + Math.sin(t2 * 1.7) * 50, 108, 20, 10); g.fillStyle = "#ffd84a"; for (let i = 0; i < 6; i++) g.fillRect(20 + i * 22, 20 + Math.sin(t2 + i) * 4, 14, 10); }
      else if (c.k === 2) { g.fillStyle = "#2a8f6e"; for (let i = 0; i < 4; i++) g.fillRect(0, 30 + i * 24, 160, 4); g.fillStyle = c.ac; g.fillRect((t2 * 40) % 160, 100 - Math.abs(Math.sin(t2 * 3)) * 20, 10, 12); }
      else { g.fillStyle = c.ac; g.beginPath(); g.ellipse(80 + Math.sin(t2) * 40, 64 + Math.cos(t2 * 0.7) * 30, 16, 8, 0, 0, 7); g.fill(); g.fillStyle = "rgba(255,255,255,.4)"; for (let i = 0; i < 8; i++) { g.beginPath(); g.arc((i * 29) % 160, 128 - ((t2 * 30 + i * 20) % 128), 3, 0, 7); g.fill(); } }
      g.fillStyle = "#fff"; g.font = `700 11px ${FONT}`; g.fillText("SCORE " + Math.floor(t2 * 137 % 99999), 6, 14); c.scr.needsUpdate = true; });
    if (CLAW.g) { CLAW.g.position.set(Math.sin(now * 0.6) * 0.4, 1.75 - Math.max(0, Math.sin(now * 0.9)) * 0.45, Math.cos(now * 0.45) * 0.3); }
    if (FOUNT.drops) { FOUNT.burst = Math.max(0, (FOUNT.burst || 0) - dt); FOUNT.drops.forEach((d, k) => { const ph = ((now * (FOUNT.burst ? 1.8 : 0.6) + k / FOUNT.drops.length) % 1); const a = k * 2.4; d.position.set(-3.2 + Math.cos(a) * 0.32 * ph, 1.82 - ph * ph * 1.25, 10.6 + Math.sin(a) * 0.32 * ph); d.rotation.x = now * 6 + k; }); }
  }
  { FOUNT.drops = []; for (let k = 0; k < 14; k++) { const d = new T.Mesh(new T.CylinderGeometry(0.03, 0.03, 0.006, 12), phong("#e7b94a", 110, "#2a1a00")); S.add(d); FOUNT.drops.push(d); } }

  // ================= ROUND 3: new things to fill the hall, and far more detail =================
  const R3 = { spots: [], fish: [], bub: [], show: { t: -1, next: 25 }, rides: [], pen: [], flash: 0 };
  const radial = (c) => tex(128, 128, (g) => { const gr = g.createRadialGradient(64, 64, 0, 64, 64, 64); gr.addColorStop(0, c); gr.addColorStop(1, "rgba(0,0,0,0)"); g.fillStyle = gr; g.fillRect(0, 0, 128, 128); });
  const NAMES = ["Mia", "Leo", "Sam", "Ava", "Noah", "Zoe"];

  { // ---- THE TIDEPOOL TRIO: a little show stage on the front wall, a sea-critter band plays a tune every so often ----
    const S3 = new T.Group(); S3.position.set(8, 0, 10.9); S.add(S3); R3.stage = S3;
    box(6.2, 0.6, 2.2, lam("#3a1f5a", "#0a0418"), 0, 0.3, 0, S3); box(6.3, 0.04, 2.3, phong("#c48a52", 60), 0, 0.62, 0, S3);
    box(6.2, 0.06, 0.06, glow("#ffd84a"), 0, 0.59, -1.12, S3);
    for (let k = 0; k < 13; k++) { const b = new T.Mesh(new T.SphereGeometry(0.05, 8, 6), glow("#ffe6a0")); add(b, -3 + k * 0.5, 0.42, -1.13, S3); }
    box(6.6, 4.0, 0.2, lam("#14102e"), 0, 2.6, 1.1, S3);                                            // back wall of the stage
    box(6.8, 0.6, 0.3, lam("#c8202c", "#200404"), 0, 4.5, -0.6, S3);                               // valance
    sign([["THE TIDEPOOL TRIO", 110, "#ffd84a", 800, 0.52, "#ffd84a"]], 4.6, 0.5, { w: 1536, h: 170 }, 0, 4.5, -0.76, Math.PI, S3);
    // curtains that open for the show (folds drawn in the texture)
    const curT = tex(128, 256, (g) => { for (let x = 0; x < 128; x += 16) { const gr = g.createLinearGradient(x, 0, x + 16, 0); gr.addColorStop(0, "#7a0a1a"); gr.addColorStop(0.5, "#d0263a"); gr.addColorStop(1, "#7a0a1a"); g.fillStyle = gr; g.fillRect(x, 0, 16, 256); } });
    R3.cur = [-1, 1].map((k) => { const m = new T.Mesh(new T.PlaneGeometry(3.2, 3.6), new T.MeshLambertMaterial({ map: curT, side: T.DoubleSide })); m.position.set(k * 1.6, 2.42, -0.5); S3.add(m); return { m, k }; });
    // the band: Clawdia the crab on drums, Inky the octopus on keys, Sealy the seal singing
    const crab = new T.Group(); crab.position.set(-1.9, 0.64, 0.1); S3.add(crab);
    { const red = phong("#e8432c", 60), wh = lam("#fff"), dk = lam("#111"); const b = new T.Mesh(new T.SphereGeometry(0.42, 16, 12), red); b.scale.set(1.2, 0.7, 0.9); b.position.y = 0.75; crab.add(b);
      [-1, 1].forEach((k) => { const st = box(0.05, 0.3, 0.05, red, k * 0.16, 1.15, 0, crab); const e = new T.Mesh(new T.SphereGeometry(0.08, 10, 8), wh); add(e, k * 0.16, 1.32, -0.03, crab); add(new T.Mesh(new T.SphereGeometry(0.04, 8, 6), dk), k * 0.16, 1.33, -0.1, crab);
        for (let j = 0; j < 3; j++) { const lg = box(0.05, 0.5, 0.05, red, k * (0.4 + j * 0.06), 0.4, -0.1 + j * 0.12, crab); lg.rotation.z = k * 0.6; } });
      R3.crabArms = [-1, 1].map((k) => { const a = new T.Group(); a.position.set(k * 0.48, 0.85, -0.1); crab.add(a); const cl = new T.Mesh(new T.SphereGeometry(0.14, 10, 8), red); cl.scale.set(1, 0.6, 1.4); cl.position.set(0, 0, -0.32); a.add(cl); box(0.02, 0.02, 0.45, lam("#f4e2b8"), 0, 0.02, -0.55, a); return a; });
      // drum kit
      const dr = (x, z, r, h, y) => { const d = new T.Mesh(new T.CylinderGeometry(r, r, h, 20), lam("#2a6fd6")); add(d, x, y, z, S3); const tp = new T.Mesh(new T.CircleGeometry(r * 0.95, 20), lam("#f4f1e8")); tp.rotation.x = -Math.PI / 2; add(tp, x, y + h / 2 + 0.002, z, S3); };
      dr(-1.9, -0.55, 0.32, 0.4, 0.95); dr(-2.45, -0.4, 0.2, 0.2, 1.15); dr(-1.35, -0.4, 0.2, 0.2, 1.15); const cym = new T.Mesh(new T.CylinderGeometry(0.25, 0.25, 0.01, 18), phong("#e7b94a", 120)); add(cym, -2.6, 1.55, -0.1, S3); R3.cym = cym; }
    const oct = new T.Group(); oct.position.set(0, 0.64, 0.35); S3.add(oct);
    { const pu = phong("#9b5bd6", 50); const hd = new T.Mesh(new T.SphereGeometry(0.5, 16, 12), pu); hd.scale.set(1, 1.15, 1); hd.position.y = 1.45; oct.add(hd); const wh = lam("#fff"), dk = lam("#111");
      [-1, 1].forEach((k) => { add(new T.Mesh(new T.SphereGeometry(0.11, 10, 8), wh), k * 0.18, 1.45, -0.42, oct); add(new T.Mesh(new T.SphereGeometry(0.055, 8, 6), dk), k * 0.18, 1.45, -0.52, oct); });
      R3.tent = []; for (let k = 0; k < 8; k++) { const a = k / 8 * Math.PI * 2, t2 = new T.Group(); t2.position.set(Math.cos(a) * 0.3, 1.05, Math.sin(a) * 0.3); t2.rotation.y = -a; oct.add(t2); const c = new T.Mesh(new T.CylinderGeometry(0.03, 0.08, 0.95, 8), pu); c.position.set(0.0, -0.4, 0); c.rotation.z = 0.35; t2.add(c); R3.tent.push(t2); }
      const kb = new T.Group(); kb.position.set(0, 1.0, -0.75); oct.add(kb); box(1.3, 0.1, 0.4, lam("#111"), 0, 0, 0, kb); box(1.2, 0.02, 0.2, lam("#f4f1e8"), 0, 0.06, -0.06, kb); for (let k = 0; k < 9; k++) box(0.05, 0.03, 0.11, lam("#111"), -0.5 + k * 0.125, 0.08, 0.0, kb); box(0.06, 0.9, 0.06, lam("#555"), -0.5, -0.45, 0, kb); box(0.06, 0.9, 0.06, lam("#555"), 0.5, -0.45, 0, kb); R3.oct = oct; }
    const seal = new T.Group(); seal.position.set(1.9, 0.64, 0.1); S3.add(seal);
    { const gr = phong("#8a97a8", 70); const b = new T.Mesh(new T.SphereGeometry(0.45, 16, 12), gr); b.scale.set(0.8, 1.3, 0.8); b.position.y = 0.7; seal.add(b); const hd = new T.Mesh(new T.SphereGeometry(0.3, 14, 10), gr); hd.position.set(0, 1.42, -0.05); seal.add(hd);
      const sn = new T.Mesh(new T.SphereGeometry(0.12, 10, 8), lam("#c9d2de")); sn.position.set(0, 1.36, -0.3); seal.add(sn); add(new T.Mesh(new T.SphereGeometry(0.04, 8, 6), lam("#111")), 0, 1.4, -0.42, seal);
      [-1, 1].forEach((k) => add(new T.Mesh(new T.SphereGeometry(0.05, 8, 6), lam("#111")), k * 0.12, 1.52, -0.25, seal));
      const bow = new T.Mesh(new T.TorusGeometry(0.06, 0.025, 6, 10), lam("#ff5bd0")); bow.position.set(0, 1.1, -0.36); seal.add(bow);
      R3.flip = new T.Group(); R3.flip.position.set(0.32, 0.95, -0.1); seal.add(R3.flip); const fl = new T.Mesh(new T.SphereGeometry(0.12, 8, 6), gr); fl.scale.set(0.5, 1.4, 0.8); fl.position.y = -0.15; R3.flip.add(fl);
      box(0.03, 1.35, 0.03, lam("#444"), 0, 0.68, -0.6, seal); const mic = new T.Mesh(new T.SphereGeometry(0.05, 8, 6), lam("#222")); add(mic, 0, 1.38, -0.58, seal); R3.seal = seal; }
    R3.bandParts = { crab, oct, seal };
    // stage lights on a bar above, and floor glow
    R3.stageSpots = ["#ff5bd0", "#3fe0e8", "#ffd84a"].map((c, k) => { const sp = new T.Mesh(new T.PlaneGeometry(2.0, 2.0), new T.MeshBasicMaterial({ map: radial(c), transparent: true, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false })); sp.rotation.x = -Math.PI / 2; sp.position.set(-1.9 + k * 1.9, 0.66, 0); S3.add(sp); return sp; });
    box(6.4, 0.08, 0.08, lam("#222"), 0, 4.1, -0.9, S3); for (let k = 0; k < 6; k++) { const can = new T.Mesh(new T.CylinderGeometry(0.1, 0.14, 0.3, 10), lam("#111")); can.rotation.x = 0.8; add(can, -2.5 + k, 3.9, -0.95, S3); add(new T.Mesh(new T.CircleGeometry(0.1, 12), glow(["#ff5bd0", "#3fe0e8", "#ffd84a"][k % 3])), -2.5 + k, 3.82, -1.06, S3).rotation.y = Math.PI; }
    block(4.8, 9.7, 11.2, 12.2);
    // benches for the audience
    [[8.6, 7.9], [8.6, 6.7]].forEach(([x, z]) => { box(3.0, 0.08, 0.45, phong("#c48a52", 40), x, 0.46, z); [-1.3, 0, 1.3].forEach((o) => box(0.08, 0.44, 0.38, lam("#2a2850"), x + o, 0.22, z)); block(x - 1.5, z - 0.25, x + 1.5, z + 0.25); });
    USE.push({ x: 8, z: 9.1, r: 1.6, label: "Watch the Tidepool Trio (start the show)", act: () => { if (R3.show.t < 0) { R3.show.t = 0; toast("Lights down… the Tidepool Trio!", 2000); } } });
  }
  // the Trio's song: a cheerful little tune made from beeps
  const TUNE = [[523, 0], [659, 1], [784, 2], [659, 3], [698, 4], [880, 5], [784, 6], [0, 7], [784, 8], [698, 9], [659, 10], [587, 11], [523, 12], [587, 13], [659, 14], [523, 15], [523, 16], [659, 17], [784, 18], [1046, 19], [880, 20], [784, 21], [698, 22], [659, 23], [587, 24], [659, 25], [523, 26], [0, 27], [523, 28]];
  function playShow() { if (!AC) return; const d = Math.hypot(P.x - 8, P.z - 9.5), v = d < 14 ? 0.05 * (1 - d / 14) + 0.004 : 0.004; TUNE.forEach(([f, b]) => { if (f) setTimeout(() => { beep(f, 0.24, "square", v); beep(f / 2, 0.3, "triangle", v * 0.8); }, b * 260); if (b % 2 === 0) setTimeout(() => beep(90, 0.08, "sine", v * 1.4), b * 260); }); }

  { // ---- kiddie rides: Bubbles the whale (rocks) and the Little Tugboat (bobs). 1 token, E to ride ----
    const mk = (x, z, ry, kind) => { const g = new T.Group(); g.position.set(x, 0, z); g.rotation.y = ry; S.add(g); const base = new T.Mesh(new T.CylinderGeometry(0.7, 0.8, 0.25, 24), lam("#1f8fd6", "#04101a")); add(base, 0, 0.12, 0, g); add(new T.Mesh(new T.TorusGeometry(0.75, 0.03, 6, 30), glow("#ffd84a")), 0, 0.25, 0, g).rotation.x = Math.PI / 2;
      const body = new T.Group(); body.position.y = 0.3; g.add(body);
      if (kind === "whale") { const m = phong("#5ab8ff", 60); const b = new T.Mesh(new T.SphereGeometry(0.45, 16, 12), m); b.scale.set(0.8, 0.75, 1.5); b.position.y = 0.45; body.add(b); const t2 = new T.Mesh(new T.ConeGeometry(0.3, 0.4, 4), m); t2.scale.z = 0.25; t2.rotation.x = -Math.PI / 2; t2.position.set(0, 0.6, 0.75); body.add(t2); const bel = new T.Mesh(new T.SphereGeometry(0.4, 14, 10), lam("#e8f6ff")); bel.scale.set(0.7, 0.5, 1.3); bel.position.set(0, 0.32, -0.02); body.add(bel); [-1, 1].forEach((k) => { add(new T.Mesh(new T.SphereGeometry(0.07, 8, 6), lam("#fff")), k * 0.3, 0.55, -0.5, body); add(new T.Mesh(new T.SphereGeometry(0.035, 8, 6), lam("#111")), k * 0.33, 0.55, -0.55, body); }); const sp = new T.Mesh(new T.ConeGeometry(0.08, 0.35, 8), new T.MeshLambertMaterial({ color: "#bfe6ff", transparent: true, opacity: 0.6 })); sp.rotation.x = Math.PI; sp.position.set(0, 1.05, -0.2); body.add(sp); box(0.36, 0.06, 0.4, lam("#ff5bd0"), 0, 0.82, 0.05, body); }
      else { const hull = new T.Mesh(new T.CylinderGeometry(0.5, 0.42, 0.45, 18), phong("#e8432c", 60)); hull.scale.z = 1.5; hull.position.y = 0.35; body.add(hull); box(0.5, 0.45, 0.45, phong("#f4f1e8", 60), 0, 0.8, 0.15, body); const st = new T.Mesh(new T.CylinderGeometry(0.1, 0.12, 0.45, 12), lam("#ffd84a")); st.position.set(0, 1.2, 0.25); body.add(st); box(0.08, 0.08, 0.08, lam("#111"), 0, 1.44, 0.25, body); add(new T.Mesh(new T.TorusGeometry(0.16, 0.04, 6, 14), lam("#ff8a4a")), 0, 0.55, -0.72, body); const wh = new T.Mesh(new T.TorusGeometry(0.12, 0.02, 6, 14), lam("#7a4a2a")); wh.position.set(0, 0.72, -0.15); wh.rotation.x = 0.6; body.add(wh); }
      const coin = box(0.12, 0.25, 0.1, lam("#222"), 0.55, 0.38, 0.2, g); sign([[kind === "whale" ? "BUBBLES" : "LITTLE TUG", 54, "#fff", 800, 0.5, "#3fe0e8"]], 0.6, 0.15, { w: 512, h: 128, bg: "#1f8fd6" }, 0, 0.13, -0.81, Math.PI, g);
      const R = { g, body, kind, t: 0, on: false }; R3.rides.push(R); block(x - 0.7, z - 0.75, x + 0.7, z + 0.75);
      USE.push({ x: x - Math.sin(ry) * 1.1, z: z - Math.cos(ry) * 1.1, r: 0.6, label: `Ride ${kind === "whale" ? "Bubbles the whale" : "the Little Tugboat"} (1 token)`, act: () => { if (R.kid) { toast("A little one is riding this. Wait your turn!"); return; } if (ME.tokens < 1) { toast("You need 1 token. The Token Fountain by the door has free ones once a day."); return; } ME.tokens--; hudT(); R.on = true; R.t = 0; ME.mode = "ride"; ME.st = R; setKeys(); playRideSong(); } });
      return R; };
    mk(3.2, 6.4, Math.PI, "whale"); const tug = mk(4.7, 8.0, Math.PI * 0.85, "tug"); tug.kid = true;
  }
  function playRideSong() { [392, 440, 494, 523, 494, 440, 392, 330, 392, 440, 392, 330, 294, 330, 392].forEach((f, k) => setTimeout(() => beep(f, 0.3, "triangle", 0.035), k * 400)); }
  const rideV = new T.Vector3(), rideL = new T.Vector3();
  function rideCam(dt, now) { const R = ME.st; R.t += dt; R.body.updateWorldMatrix(true, false); R.body.localToWorld(rideV.set(0, 1.55, 0.1)); R.body.localToWorld(rideL.set(0, 1.3, -3)); cam.position.copy(rideV); cam.lookAt(rideL); $("#prompt").style.display = "none"; if (R.t > 14) { R.on = false; leaveGame(); toast("That was fun! Rides cost 1 token."); } }

  { // ---- photo booth on the back wall: step in, 4 poses, a photo strip for your prizes ----
    const g = new T.Group(); g.position.set(-6.0, 0, -11.05); S.add(g);
    box(1.7, 2.3, 1.5, lam("#ff5bd0", "#2a0a20"), 0, 1.15, 0, g); box(1.75, 0.35, 1.55, lam("#14102e"), 0, 2.45, 0, g);
    sign([["PHOTO BOOTH", 96, "#ffffff", 800, 0.55, "#ff5bd0"]], 1.6, 0.3, { w: 1024, h: 200, bg: "#14102e" }, 0, 2.45, 0.78, 0, g);
    const curT = tex(64, 128, (gg) => { for (let x = 0; x < 64; x += 8) { gg.fillStyle = x % 16 ? "#2a2850" : "#3a3870"; gg.fillRect(x, 0, 8, 128); } });
    const cur = new T.Mesh(new T.PlaneGeometry(0.9, 1.6), new T.MeshLambertMaterial({ map: curT })); add(cur, -0.25, 1.25, 0.76, g); box(1.0, 0.03, 0.03, lam("#ccc"), -0.25, 2.06, 0.77, g);
    // sample strips on the side, with four little drawn faces
    const strip = tex(64, 224, (gg) => { gg.fillStyle = "#fff"; gg.fillRect(0, 0, 64, 224); ["#ffd0b0", "#e8b896", "#c48a62", "#8a5a3a"].forEach((c, k) => { gg.fillStyle = ["#3fe0e8", "#ff5bd0", "#ffd84a", "#7cff7a"][k]; gg.fillRect(6, 6 + k * 54, 52, 48); gg.fillStyle = c; gg.beginPath(); gg.arc(32, 30 + k * 54, 14, 0, 7); gg.fill(); gg.fillStyle = "#111"; gg.fillRect(26, 26 + k * 54, 3, 3); gg.fillRect(36, 26 + k * 54, 3, 3); gg.beginPath(); gg.arc(32, 34 + k * 54, 6, 0, k % 2 ? Math.PI : 7); gg.stroke(); }); });
    [0.3, 0.52].forEach((x) => { const m = new T.Mesh(new T.PlaneGeometry(0.16, 0.56), new T.MeshLambertMaterial({ map: strip })); add(m, x, 1.4, 0.765, g); });
    R3.boothLight = add(new T.Mesh(new T.PlaneGeometry(0.5, 0.3), new T.MeshBasicMaterial({ color: "#ffffff", transparent: true, opacity: 0, toneMapped: false })), -0.25, 1.95, 0.78, g);
    block(-6.9, -11.9, -5.1, -10.25);
    USE.push({ x: -6.0, z: -9.6, r: 0.7, label: "Photo booth: take a photo strip (free)", act: () => { document.body.classList.add("flash"); let n = 0; const go = () => { R3.flash = 0.25; beep(2400, 0.06, "square", 0.03); $("#flashEl").style.opacity = 0.85; setTimeout(() => ($("#flashEl").style.opacity = 0), 120); if (++n < 4) setTimeout(go, 700); else { ME.prizes.push("Photo strip"); hudT(); toast("Your <b>photo strip</b> prints out. It's saved with your prizes, so you can show it off later."); } }; toast("Smile! 4 poses…", 1400); setTimeout(go, 900); } });
  }

  { // ---- aquarium pillar: a round glass tank with fish swimming round, bubbles and lit gravel ----
    const x = -6.2, z = -1.6, g = new T.Group(); g.position.set(x, 0, z); S.add(g);
    const base = new T.Mesh(new T.CylinderGeometry(0.85, 0.9, 0.7, 28), lam("#1d1846")); add(base, 0, 0.35, 0, g); const cap = new T.Mesh(new T.CylinderGeometry(0.9, 0.85, 0.5, 28), lam("#1d1846")); add(cap, 0, 3.15, 0, g);
    add(new T.Mesh(new T.CylinderGeometry(0.33, 0.33, HH - 3.4, 16), lam("#1d1846")), 0, 3.4 + (HH - 3.4) / 2, 0, g);
    const water = new T.Mesh(new T.CylinderGeometry(0.78, 0.78, 2.2, 28, 1, true), new T.MeshBasicMaterial({ color: "#0e4f8f", transparent: true, opacity: 0.6, side: T.DoubleSide, depthWrite: false, toneMapped: false })); add(water, 0, 1.8, 0, g);
    const glass = new T.Mesh(new T.CylinderGeometry(0.8, 0.8, 2.2, 28, 1, true), new T.MeshPhongMaterial({ color: "#dff6ff", transparent: true, opacity: 0.12, shininess: 120, depthWrite: false })); add(glass, 0, 1.8, 0, g);
    const grav = new T.Mesh(new T.CylinderGeometry(0.77, 0.77, 0.12, 28), lam("#e8d2a0")); add(grav, 0, 0.76, 0, g); for (let k = 0; k < 10; k++) { const a = k * 0.63; const c = new T.Mesh(new T.ConeGeometry(0.06, 0.25 + (k % 3) * 0.1, 6), lam(["#ff6fa8", "#ff8a4a", "#7cff7a"][k % 3], "#200a10")); add(c, Math.cos(a) * 0.5, 0.95, Math.sin(a) * 0.5, g); }
    for (let k = 0; k < 4; k++) { const kel = new T.Mesh(new T.CylinderGeometry(0.02, 0.03, 1.4, 6), lam("#3fbf7a")); add(kel, Math.cos(k * 1.6 + 0.4) * 0.3, 1.5, Math.sin(k * 1.6 + 0.4) * 0.3, g); }
    const FC = ["#ffd84a", "#ff8a4a", "#3fe0e8", "#ff5bd0", "#7cff7a", "#ffffff"]; for (let k = 0; k < 9; k++) { const f = new T.Group(); g.add(f); const b = new T.Mesh(new T.SphereGeometry(0.07, 10, 8), lam(FC[k % 6], "#202020")); b.scale.set(1.6, 1, 0.6); f.add(b); const t2 = new T.Mesh(new T.ConeGeometry(0.05, 0.08, 4), lam(FC[k % 6])); t2.rotation.z = Math.PI / 2; t2.position.x = -0.14; t2.scale.z = 0.3; f.add(t2); R3.fish.push({ f, r: 0.35 + (k % 3) * 0.13, y: 1.1 + (k % 5) * 0.32, sp: (0.5 + (k % 4) * 0.18) * (k % 2 ? 1 : -1), ph: k * 0.7 }); }
    for (let k = 0; k < 14; k++) { const b = new T.Mesh(new T.SphereGeometry(0.02, 6, 4), new T.MeshBasicMaterial({ color: "#dff6ff", transparent: true, opacity: 0.7 })); g.add(b); R3.bub.push({ b, ph: k / 14, a: k * 0.9 }); }
    add(new T.Mesh(new T.TorusGeometry(0.85, 0.03, 6, 30), glow("#3fe0e8")), 0, 0.72, 0, g).rotation.x = Math.PI / 2; add(new T.Mesh(new T.TorusGeometry(0.88, 0.03, 6, 30), glow("#3fe0e8")), 0, 2.9, 0, g).rotation.x = Math.PI / 2;
    block(x - 0.9, z - 0.9, x + 0.9, z + 0.9);
  }

  { // ---- screens: today's best on Shell Roll, and the Ticket Champions board ----
    const board = (title, col, x, y, z, ry, rows) => { const t = tex(512, 300, () => {}); const m = new T.Mesh(new T.PlaneGeometry(2.4, 1.4), new T.MeshBasicMaterial({ map: t, toneMapped: false })); m.rotation.y = ry; add(m, x, y, z); box(ry ? 0.08 : 2.55, 1.55, ry ? 2.55 : 0.08, lam("#111"), x - Math.sin(ry) * 0.05, y, z - Math.cos(ry) * 0.05); const B = { t, title, col, rows }; R3.boards = R3.boards || []; R3.boards.push(B); drawBoard(B); return B; };
    board("SHELL ROLL · TODAY'S BEST", "#ff8a4a", -15.92, 3.4, -8.2, Math.PI / 2, () => [["You", ME.best.shell || 0], ["Mia", 380], ["Leo", 340], ["Sam", 290], ["Ava", 260]]);
    board("TICKET CHAMPIONS", "#ffd84a", -2.5, 4.9, -11.9, 0, () => [["You", ME.tickets], ["Noah", 1240], ["Zoe", 860], ["Mia", 455], ["Leo", 300]]);
  }
  function drawBoard(B) { const g = B.t.userData.g; g.fillStyle = "#06070f"; g.fillRect(0, 0, 512, 300); g.fillStyle = B.col; g.font = `800 30px ${FONT}`; g.textAlign = "center"; g.shadowColor = B.col; g.shadowBlur = 12; g.fillText(B.title, 256, 44); g.shadowBlur = 0; const rows = B.rows().sort((a, b) => b[1] - a[1]);
    rows.forEach(([n, v], k) => { const y = 92 + k * 44; g.fillStyle = n === "You" ? "#3fe0e8" : "#ecEEFB"; g.font = `700 26px ${FONT}`; g.textAlign = "left"; g.fillText(`${k + 1}. ${n}`, 40, y); g.textAlign = "right"; g.fillText(String(v), 470, y); }); B.t.needsUpdate = true; }

  { // ---- party banner and pennant strings ----
    const pen = (x1, z1, x2, z2, y, sag, n) => { for (let k = 0; k <= n; k++) { const f = k / n, x = x1 + (x2 - x1) * f, z = z1 + (z2 - z1) * f, yy = y - Math.sin(f * Math.PI) * sag; R3.pen.push([x, yy, z, Math.atan2(x2 - x1, z2 - z1)]); } };
    pen(-15.8, 4.3, -6.5, 4.3, 3.3, 0.5, 26); pen(-15.8, 9.0, -6.5, 9.0, 3.4, 0.5, 26); pen(-6.2, 2.4, 6.2, 2.4, 4.9, 0.6, 34); pen(-6.2, 6.6, 6.2, 6.6, 4.6, 0.7, 34);
    const geo = new T.BufferGeometry(); geo.setAttribute("position", new T.Float32BufferAttribute([-0.13, 0, 0, 0.13, 0, 0, 0, -0.28, 0], 3)); geo.computeVertexNormals();
    const im = new T.InstancedMesh(geo, new T.MeshBasicMaterial({ side: T.DoubleSide }), R3.pen.length); const o = new T.Object3D(); const PCOL = ["#ff5bd0", "#3fe0e8", "#ffd84a", "#7cff7a", "#9b7bff", "#ff8a4a"].map((c) => new T.Color(c));
    R3.pen.forEach(([x, y, z, a], k) => { o.position.set(x, y, z); o.rotation.set(0, a + Math.PI / 2, 0); o.updateMatrix(); im.setMatrixAt(k, o.matrix); im.setColorAt(k, PCOL[k % 6]); }); S.add(im);
    // a HAPPY BIRTHDAY banner over the party corner
    const letters = "HAPPY BIRTHDAY!"; [...letters].forEach((ch, k) => { if (ch === " ") return; const x = -14.2 + k * 0.52, y = 2.85 - Math.sin(k / (letters.length - 1) * Math.PI) * 0.25; sign([[ch, 150, "#ffffff", 800, 0.56]], 0.42, 0.5, { w: 200, h: 240, bg: ["#ff5bd0", "#3fe0e8", "#ffd84a", "#7cff7a"][k % 4] }, x, y, 4.35, 0); });
    box(7.7, 0.01, 0.01, lam("#ddd"), -10.55, 3.1, 4.33);
  }

  { // ---- moving floor spotlights, exit signs, speakers, bins, a change machine, a whale over the prize counter ----
    ["#ff5bd0", "#3fe0e8", "#ffd84a", "#9b7bff", "#7cff7a", "#ff8a4a"].forEach((c, k) => { const m = new T.Mesh(new T.PlaneGeometry(2.6, 2.6), new T.MeshBasicMaterial({ map: radial(c), transparent: true, opacity: 0.55, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false })); m.rotation.x = -Math.PI / 2; m.position.y = 0.02; S.add(m); R3.spots.push({ m, k }); });
    const exitT = textTex([["EXIT", 90, "#7cff7a", 800, 0.55, "#7cff7a"]], { w: 256, h: 120, bg: "#0a1a0a" });
    [[0, 3.75, HD - 0.08, Math.PI], [-15.9, 3.3, 10.5, Math.PI / 2], [15.9, 3.3, -6.0, -Math.PI / 2]].forEach(([x, y, z, ry]) => { const m = new T.Mesh(new T.PlaneGeometry(0.6, 0.28), new T.MeshBasicMaterial({ map: exitT, toneMapped: false })); m.rotation.y = ry; add(m, x, y, z); });
    [[-15.7, 4.9, -11.7, 0.6], [15.7, 4.9, -11.7, -0.6], [-15.7, 4.9, 11.7, 2.5], [15.7, 4.9, 11.7, -2.5]].forEach(([x, y, z, ry]) => { const g = new T.Group(); g.position.set(x, y, z); g.rotation.y = ry; S.add(g); box(0.45, 0.7, 0.35, lam("#16161c"), 0, 0, 0, g); [0.15, -0.12].forEach((yy, k) => { const c = new T.Mesh(new T.CircleGeometry(k ? 0.15 : 0.08, 16), lam("#2a2a33")); add(c, 0, yy, 0.18, g); }); });
    [[-1.0, 6.2], [5.6, -5.2], [-8.4, -3.6], [11.6, 3.0]].forEach(([x, z]) => { const b = new T.Mesh(new T.CylinderGeometry(0.25, 0.22, 0.85, 16), lam("#2a6fd6")); add(b, x, 0.43, z); const l = new T.Mesh(new T.CylinderGeometry(0.27, 0.27, 0.06, 16), lam("#1f4fa6")); add(l, x, 0.88, z); add(new T.Mesh(new T.CircleGeometry(0.1, 12), lam("#ffffff")), x, 0.5, z + 0.251); block(x - 0.27, z - 0.27, x + 0.27, z + 0.27); });
    { const g = new T.Group(); g.position.set(-0.5, 0, -11.55); S.add(g); box(0.9, 1.8, 0.6, lam("#cfd6df", "#101418"), 0, 0.9, 0, g); box(0.92, 0.3, 0.62, lam("#2a6fd6"), 0, 1.65, 0, g); sign([["TOKENS", 70, "#ffffff", 800, 0.5]], 0.8, 0.22, { w: 512, h: 140, bg: "#2a6fd6" }, 0, 1.65, 0.315, 0, g); box(0.3, 0.2, 0.05, lam("#05060f"), 0, 1.15, 0.31, g); box(0.4, 0.06, 0.15, phong("#cfd6df", 90), 0, 0.6, 0.35, g); add(new T.Mesh(new T.CircleGeometry(0.05, 12), glow("#7cff7a")), 0.3, 1.3, 0.305, g); block(-0.95, -11.9, -0.05, -11.2);
      USE.push({ x: -0.5, z: -10.7, r: 0.6, label: "Token machine: swap 10 tickets for 25 tokens", act: () => { if (ME.tickets < 10) { toast("You need 10 tickets for 25 tokens."); return; } ME.tickets -= 10; ME.tokens += 25; hudT(); [0, 70, 140, 210].forEach((d) => setTimeout(clink, d)); toast("<b>+25 tokens</b> (10 tickets)."); } }); }
    { const g = new T.Group(); g.position.set(12.9, 3.5, 8.2); g.rotation.y = Math.PI / 2; S.add(g); const m = phong("#3a7ad6", 50); const b = new T.Mesh(new T.SphereGeometry(0.8, 18, 12), m); b.scale.set(0.8, 0.7, 1.6); g.add(b); const bel = new T.Mesh(new T.SphereGeometry(0.72, 16, 10), lam("#e8f6ff")); bel.scale.set(0.7, 0.45, 1.45); bel.position.y = -0.18; g.add(bel); const t2 = new T.Mesh(new T.ConeGeometry(0.5, 0.6, 4), m); t2.scale.z = 0.25; t2.rotation.x = -Math.PI / 2; t2.position.set(0, 0.15, 1.35); g.add(t2); [-1, 1].forEach((k) => { add(new T.Mesh(new T.SphereGeometry(0.1, 8, 6), lam("#fff")), k * 0.5, 0.15, -0.95, g); add(new T.Mesh(new T.SphereGeometry(0.05, 8, 6), lam("#111")), k * 0.54, 0.15, -1.03, g); }); box(0.01, 2.2, 0.01, lam("#888"), 0, 1.3, 0, g); sign([["600 TICKETS!", 80, "#ffd84a", 800, 0.5, "#ffd84a"]], 1.3, 0.3, { w: 768, h: 170, bg: "#14102e" }, 0, -0.9, 0, 0, g).rotation.y = -Math.PI / 2; R3.whale = g; }
    // a cash register on the prize counter
    box(0.35, 0.22, 0.3, lam("#2a2850"), 12.8, 1.22, 10.6); const scr = box(0.25, 0.1, 0.02, glow("#7cff7a"), 12.62, 1.38, 10.6); scr.rotation.y = Math.PI / 2;
  }

  { // ---- more visitors ----
    const kid = person("#ff8a4a", 0, 0, 0); kid.g.scale.setScalar(0.62); const tug = R3.rides[1]; tug.body.add(kid.g); kid.g.position.set(0, 0.55, 0.1); kid.g.rotation.y = 0; kid.legs.forEach((l) => (l.rotation.x = -Math.PI / 2)); kid.g.position.y = 0.42; kid.arms.forEach((a) => (a.rotation.x = -1.2));
    const fans = [["#3fe0e8", 7.3, 7.4], ["#ffd84a", 9.4, 7.3], ["#ff5bd0", 8.2, 6.2]].map(([c, x, z]) => { const p = person(c, x, z, Math.PI); return p; }); NPC.push({ kind: "fans", list: fans, p: fans[0] });
    const legsOut = person("#7cff7a", -6.25, -10.25, Math.PI); legsOut.inner.children[0].visible = false; legsOut.arms.forEach((a) => (a.visible = false)); // feet under the photo booth curtain
    const pz = person("#9b7bff", 2.8, -6.6, 0); NPC.push({ kind: "watch2", p: pz });
  }
  function r3Tick(dt, now) {
    R3.spots.forEach(({ m, k }) => { m.position.x = Math.sin(now * 0.23 + k * 1.7) * 9 + Math.sin(now * 0.07 + k) * 3; m.position.z = Math.cos(now * 0.19 + k * 2.3) * 6 + 1; });
    R3.fish.forEach((f) => { const a = now * f.sp + f.ph; f.f.position.set(Math.cos(a) * f.r, f.y + Math.sin(now + f.ph) * 0.06, Math.sin(a) * f.r); f.f.rotation.y = -a + (f.sp > 0 ? -Math.PI / 2 : Math.PI / 2); });
    R3.bub.forEach((b) => { const ph = (now * 0.35 + b.ph) % 1; b.b.position.set(Math.cos(b.a) * 0.45, 0.85 + ph * 2.0, Math.sin(b.a) * 0.45); });
    if (R3.whale) R3.whale.rotation.y = Math.PI / 2 + Math.sin(now * 0.3) * 0.25;
    R3.rides.forEach((R) => { if (R.on || R.kid) { const t2 = now; if (R.kind === "whale") R.body.rotation.x = Math.sin(t2 * 2.2) * 0.18; else { R.body.position.y = 0.3 + Math.abs(Math.sin(t2 * 1.8)) * 0.12; R.body.rotation.z = Math.sin(t2 * 1.8) * 0.08; } } else { R.body.rotation.x *= 0.9; R.body.rotation.z *= 0.9; } });
    // the show: every couple of minutes (or when you press E), curtains open and the band plays for about 9 seconds
    const sh = R3.show; if (sh.t < 0) { sh.next -= dt; if (sh.next <= 0) sh.t = 0; }
    let open = 0; if (sh.t >= 0) { if (sh.t === 0) { sh.played = false; } sh.t += dt; if (sh.t > 1.2 && !sh.played) { sh.played = true; playShow(); } open = Math.min(1, sh.t / 1.2) * (sh.t > 9.8 ? Math.max(0, 1 - (sh.t - 9.8) / 1.2) : 1); if (sh.t > 11) { sh.t = -1; sh.next = 110; } }
    R3.cur.forEach(({ m, k }) => { m.position.x = k * (1.6 + open * 1.5); m.scale.x = 1 - open * 0.55; });
    const playing = sh.t > 1.2 && sh.t < 9.8, beat = now * 4.3;
    R3.crabArms.forEach((a, k) => (a.rotation.x = playing ? Math.sin(beat * Math.PI + k * Math.PI) * 0.6 : 0)); if (R3.cym) R3.cym.rotation.z = playing ? Math.sin(beat * Math.PI) * 0.15 : 0;
    R3.tent.forEach((t2, k) => (t2.rotation.z = Math.sin(now * (playing ? 5 : 1.2) + k) * (playing ? 0.35 : 0.12))); R3.oct.position.y = 0.64 + (playing ? Math.abs(Math.sin(beat * Math.PI / 2)) * 0.06 : 0);
    R3.flip.rotation.z = playing ? -0.8 + Math.sin(beat * 1.2) * 0.6 : 0; R3.seal.rotation.y = playing ? Math.sin(now * 1.3) * 0.25 : 0; R3.seal.position.y = 0.64 + (playing ? Math.abs(Math.sin(beat * Math.PI / 2)) * 0.05 : 0);
    R3.stageSpots.forEach((sp, k) => (sp.material.opacity = open * (playing ? 0.6 + 0.4 * Math.sin(now * 6 + k * 2) : 0.6)));
    if ((Math.floor(now * 2) % 2) === 0 && !R3.bd) { R3.bd = true; (R3.boards || []).forEach(drawBoard); } else if (Math.floor(now * 2) % 2) R3.bd = false;
    NPC.forEach((n) => { if (n.kind === "fans") n.list.forEach((p, k) => { p.arms[0].rotation.x = playing ? -2.6 + Math.sin(now * 8 + k) * 0.4 : -0.1; p.arms[1].rotation.x = playing ? -2.6 + Math.sin(now * 8 + k + 1) * 0.4 : -0.1; p.g.position.y = playing ? Math.abs(Math.sin(now * 8.6 + k)) * 0.08 : 0; }); if (n.kind === "watch2") { n.p.arms[1].rotation.x = -0.3 + Math.sin(now) * 0.1; } });
  }

  // ================= ROUND 4: a classic 80s arcade, with a diner, seating and lots of people =================
  const R4 = { cabs: [], walkers: [], diners: [], jbOn: false, jbNext: 0, bar: 0, held: null, heldT: 0, fi: 0, frame: 0, warm: true };
  S.add(cam);

  { // ---- RETRO ROW: ten classic upright cabinets back to back, CRT screens running their attract modes ----
    const GAMES = [["COMET CRASH", "#25e8ff", "#1a1f6b"], ["LASER LAGOON", "#5bff6a", "#0f3a2a"], ["TURBO TIDE", "#ff7a2a", "#5a1a0a"], ["BRICK BREAKER", "#ff3bb0", "#4a0a3a"], ["MOON MINER", "#ffe23a", "#2a2a5a"],
      ["CRAB CROSSING", "#ff3b3b", "#3a0a0a"], ["SNAKE BITE", "#5bff6a", "#0a3a1a"], ["TOWER TUMBLE", "#a06bff", "#2a0a5a"], ["ROBO RUMBLE", "#25e8ff", "#0a2a4a"], ["PIXEL PIRATE", "#ffe23a", "#4a2a0a"]];
    GAMES.forEach(([nm, ac, bg], k) => { const side = k < 5 ? 0 : 1, i = k % 5, x = -11.34 + i * 0.82, z = side ? 1.25 : 0.55; const c = new T.Group(); c.position.set(x, 0, z); c.rotation.y = side ? 0 : Math.PI; S.add(c);
      box(0.74, 1.9, 0.6, lam("#0c0c12"), 0, 0.95, 0, c); [-0.385, 0.385].forEach((sx) => box(0.03, 1.94, 0.64, lam(bg, bg), sx, 0.97, 0, c));
      sign([[nm, 64, "#ffffff", 800, 0.56, ac]], 0.72, 0.2, { w: 512, h: 140, bg }, 0, 1.98, 0.27, 0, c).rotation.x = 0.0; box(0.78, 0.04, 0.1, glow(ac), 0, 2.1, 0.28, c);
      const scr = tex(128, 112, () => {}); const sm = new T.Mesh(new T.PlaneGeometry(0.56, 0.48), new T.MeshBasicMaterial({ map: scr, toneMapped: false })); sm.position.set(0, 1.47, 0.305); sm.rotation.x = -0.16; c.add(sm);
      const panel = box(0.74, 0.08, 0.3, lam(bg), 0, 1.02, 0.42, c); panel.rotation.x = 0.28; const ball = new T.Mesh(new T.SphereGeometry(0.035, 8, 6), lam("#e8303a")); add(ball, -0.16, 1.16, 0.42, c);
      box(0.012, 0.1, 0.012, lam("#111"), -0.16, 1.1, 0.42, c); [0, 1].forEach((j) => { const b = new T.Mesh(new T.CylinderGeometry(0.03, 0.03, 0.03, 10), glow(j ? "#ffe23a" : "#ff3b6b")); b.position.set(0.06 + j * 0.12, 1.08, 0.43); b.rotation.x = 0.28; c.add(b); });
      box(0.2, 0.06, 0.02, glow("#ff2a2a"), 0, 0.62, 0.305, c);
      R4.cabs.push({ c, scr, k, ac, bg, nm, t: k * 3.1, credit: 0 });
      const ux = x, uz = side ? 2.3 : -0.5; USE.push({ x: ux, z: uz, r: 0.45, label: `${nm[0] + nm.slice(1).toLowerCase()} (classic)`, act: () => { const cb = R4.cabs[k]; cb.credit = 3; clink(); setTimeout(() => [523, 659, 784, 1046].forEach((f, q) => setTimeout(() => beep(f, 0.09, "square", 0.04), q * 90)), 150); toast(`<b>CREDIT 1</b>, PLAYER 1 READY. ${nm[0] + nm.slice(1).toLowerCase()} becomes playable with the batch 3 classics. For now it shows you its attract mode.`, 3400); } }); });
    block(-11.78, 0.18, -7.66, 1.62);
    hang("RETRO ROW", "#ff3bb0", -9.7, 0.9, 0, 4.2); hang("RETRO ROW", "#25e8ff", -9.7, 0.92, Math.PI, 4.2);
    box(4.2, 0.05, 0.05, glow("#ff3bb0"), -9.7, 0.03, -0.02); box(4.2, 0.05, 0.05, glow("#25e8ff"), -9.7, 0.03, 1.82);
  }
  // attract-mode screens: each a little original game drawn in chunky pixels, with scanlines over the top
  function drawScreen(cb, dt) { const g = cb.scr.userData.g, W = 128, H = 112; cb.t += dt; const t = cb.t, ac = cb.ac, k = cb.k; g.fillStyle = "#000"; g.fillRect(0, 0, W, H); g.fillStyle = ac; g.strokeStyle = ac; g.lineWidth = 1.5;
    const px = (x, y, w, h, c) => { g.fillStyle = c || ac; g.fillRect(Math.round(x), Math.round(y), w, h); };
    if (k === 0) { g.strokeStyle = "#fff"; for (let i = 0; i < 6; i++) { const rx = (i * 41 + t * (8 + i * 3)) % (W + 20) - 10, ry = (i * 29 + t * (5 + i * 2)) % (H + 20) - 10, r = 5 + (i % 3) * 4; g.beginPath(); for (let a = 0; a < 7; a++) g.lineTo(rx + Math.cos(a + i) * r * (0.8 + (a % 2) * 0.3), ry + Math.sin(a + i) * r); g.closePath(); g.stroke(); } const a = t * 1.3; g.strokeStyle = ac; g.beginPath(); g.moveTo(64 + Math.cos(a) * 7, 56 + Math.sin(a) * 7); g.lineTo(64 + Math.cos(a + 2.5) * 5, 56 + Math.sin(a + 2.5) * 5); g.lineTo(64 + Math.cos(a - 2.5) * 5, 56 + Math.sin(a - 2.5) * 5); g.closePath(); g.stroke(); if ((t * 3 | 0) % 2) px(64 + Math.cos(a) * ((t * 90) % 60), 56 + Math.sin(a) * ((t * 90) % 60), 2, 2, "#fff"); }
    else if (k === 1) { const ox = Math.sin(t * 0.8) * 14; for (let r = 0; r < 4; r++) for (let c = 0; c < 7; c++) { const x = 18 + c * 14 + ox, y = 14 + r * 11 + (t * 2 % 10); px(x, y, 8, 5, ["#ff3b3b", "#ff7a2a", "#ffe23a", "#5bff6a"][r]); px(x - 2, y + 4, 2, 2, ["#ff3b3b", "#ff7a2a", "#ffe23a", "#5bff6a"][r]); px(x + 8, y + 4, 2, 2, ["#ff3b3b", "#ff7a2a", "#ffe23a", "#5bff6a"][r]); } const cx = 64 + Math.sin(t * 1.4) * 40; px(cx - 6, 98, 12, 5); px(cx - 1, 94, 2, 4); px(cx - 0.5, 94 - (t * 120) % 80, 1, 6, "#fff"); for (let b = 0; b < 3; b++) px(20 + b * 38, 84, 16, 5, "#25e8ff"); }
    else if (k === 2) { g.fillStyle = "#0a3a0a"; g.fillRect(0, 50, W, 62); g.fillStyle = "#333"; g.beginPath(); g.moveTo(58, 50); g.lineTo(70, 50); g.lineTo(118, H); g.lineTo(10, H); g.fill(); g.fillStyle = "#ff3bb0"; g.fillRect(0, 0, W, 50); g.fillStyle = "#ffe23a"; g.beginPath(); g.arc(64, 50, 16, Math.PI, 0); g.fill(); for (let i = 0; i < 6; i++) { const f = ((t * 1.5 + i / 6) % 1), y = 50 + f * f * 62; px(63 - f * 2, y, 2 + f * 3, 2 + f * 5, "#fff"); } const cx = 64 + Math.sin(t) * 20; px(cx - 8, 92, 16, 10, ac); px(cx - 9, 100, 4, 3, "#111"); px(cx + 5, 100, 4, 3, "#111"); }
    else if (k === 3) { const C = ["#ff3b3b", "#ff7a2a", "#ffe23a", "#5bff6a", "#25e8ff"]; for (let r = 0; r < 5; r++) for (let c = 0; c < 8; c++) if ((r * 8 + c + (t * 0.5 | 0)) % 9) px(4 + c * 15, 10 + r * 7, 13, 5, C[r]); const bx = 64 + Math.sin(t * 2.1) * 56, by = 60 + Math.sin(t * 3.3) * 18; px(bx - 2, by - 2, 4, 4, "#fff"); px(bx - 12, 100, 24, 4); }
    else if (k === 4) { g.fillStyle = "#fff"; for (let i = 0; i < 18; i++) g.fillRect((i * 37) % W, (i * 23) % 60, 1, 1); g.strokeStyle = "#fff"; g.beginPath(); g.moveTo(0, 90); [[16, 80], [28, 96], [44, 96], [56, 76], [72, 88], [86, 70], [100, 98], [114, 98], [128, 84]].forEach(([x, y]) => g.lineTo(x, y)); g.stroke(); px(28, 96, 16, 2, ac); px(100, 98, 14, 2, ac); const lx = 36 + Math.sin(t * 0.5) * 30, ly = 20 + ((t * 8) % 70); px(lx - 4, ly, 8, 6, "#ddd"); px(lx - 6, ly + 6, 2, 4, "#ddd"); px(lx + 4, ly + 6, 2, 4, "#ddd"); if ((t * 10 | 0) % 2) px(lx - 1, ly + 7, 2, 4, "#ff7a2a"); }
    else if (k === 5) { for (let l = 0; l < 5; l++) { const y = 18 + l * 16, dir = l % 2 ? 1 : -1, sp = 18 + l * 7; px(0, y + 12, W, 1, "#333"); for (let c = 0; c < 3; c++) px(((c * 50 + dir * t * sp) % 150 + 150) % 150 - 20, y + 2, 18, 8, ["#25e8ff", "#ffe23a", "#a06bff", "#ff7a2a", "#fff"][l]); } const cy = 104 - ((t * 10) % 96); px(60, cy, 8, 5, ac); px(57, cy - 2, 3, 3, ac); px(68, cy - 2, 3, 3, ac); }
    else if (k === 6) { const n = 14, step = (t * 6) | 0; for (let i = 0; i < n; i++) { const q = (step - i + 400) % 40, x = q < 10 ? q : q < 20 ? 10 : q < 30 ? 30 - q : 0, y = q < 10 ? 0 : q < 20 ? q - 10 : q < 30 ? 10 : 40 - q; px(14 + x * 10, 6 + y * 9, 9, 8, i ? ac : "#fff"); } px(64, 52, 7, 7, "#ff3b3b"); }
    else if (k === 7) { const C = ["#25e8ff", "#ffe23a", "#a06bff", "#5bff6a", "#ff7a2a", "#ff3b3b"]; for (let r = 0; r < 6; r++) for (let c = 0; c < 10; c++) if ((r * 7 + c * 3) % 5 !== 0 || r > 3) px(14 + c * 10, 102 - r * 10, 9, 9, C[(r + c) % 6]); const f = (t * 0.6) % 1; px(54, 6 + f * 40, 9, 9, ac); px(64, 6 + f * 40, 9, 9, ac); px(74, 6 + f * 40, 9, 9, ac); px(64, 16 + f * 40, 9, 9, ac); px(12, 2, 1, 110, "#444"); px(115, 2, 1, 110, "#444"); }
    else if (k === 8) { px(0, 96, W, 2, "#888"); const a = Math.sin(t * 5), b = Math.sin(t * 5 + 2); px(36, 56, 16, 40, "#25e8ff"); px(38, 44, 12, 12, "#25e8ff"); px(52 + Math.max(0, a) * 12, 62, 12, 6, "#25e8ff"); px(76, 56, 16, 40, "#ff3b3b"); px(78, 44, 12, 12, "#ff3b3b"); px(64 - Math.max(0, b) * 12, 62, 12, 6, "#ff3b3b"); px(10, 8, 40 - (t % 8) * 3, 5, "#5bff6a"); px(78, 8, 40 - ((t + 3) % 8) * 3, 5, "#5bff6a"); }
    else { px(0, 100, W, 12, "#5a3a1a"); [[10, 76, 40], [64, 60, 44], [20, 40, 30], [84, 30, 34]].forEach(([x, y, w]) => px(x, y, w, 4, "#a06bff")); for (let i = 0; i < 5; i++) if (((t * 2 | 0) + i) % 5) px(16 + i * 22, 30 + (i % 3) * 18, 4, 4, "#ffe23a"); const pxx = ((t * 20) % 140) - 10, py = 92 - Math.abs(Math.sin(t * 3)) * 26; px(pxx, py, 7, 8, "#fff"); px(pxx, py - 3, 7, 3, "#ff3b3b"); }
    g.fillStyle = "#fff"; g.font = `700 8px ${FONT}`; g.textAlign = "left"; g.fillText("1UP " + String(Math.floor(t * 173) % 99999).padStart(5, "0"), 3, 9); g.textAlign = "right"; g.fillText("HI 48210", W - 3, 9);
    if (cb.credit > 0) { cb.credit -= dt; g.textAlign = "center"; g.fillStyle = "#ffe23a"; g.font = `800 11px ${FONT}`; g.fillText("PLAYER 1", 64, 60); g.fillText("CREDIT 1", 64, 74); }
    else if ((t * 1.6 | 0) % 2) { g.textAlign = "center"; g.fillStyle = "#fff"; g.font = `800 10px ${FONT}`; g.fillText("INSERT COIN", 64, H - 4); }
    g.fillStyle = "rgba(0,0,0,.35)"; for (let y = 0; y < H; y += 3) g.fillRect(0, y, W, 1); cb.scr.needsUpdate = true; }

  { // ---- STARLITE DINER: checkered floor, red vinyl booths with chrome trim, counter stools, pendant lamps, a jukebox and food on every table ----
    const chk = tex(256, 256, (g) => { for (let y = 0; y < 8; y++) for (let x = 0; x < 8; x++) { g.fillStyle = (x + y) % 2 ? "#111118" : "#e9e6f2"; g.fillRect(x * 32, y * 32, 32, 32); } }, [4.5, 2.8]);
    const fl = new T.Mesh(new T.PlaneGeometry(9.0, 5.6), new T.MeshLambertMaterial({ map: chk, polygonOffset: true, polygonOffsetFactor: -1 })); fl.rotation.x = -Math.PI / 2; add(fl, -11.4, 0.006, 7.05);
    [[-11.4, 4.25, 9.0, 0.05], [-11.4, 9.85, 9.0, 0.05]].forEach(([x, z, w, d]) => box(w, 0.03, d, glow("#ff3b6b"), x, 0.02, z)); box(0.05, 0.03, 5.6, glow("#ff3b6b"), -6.9, 0.02, 7.05);
    const red = phong("#c8102e", 70), chrome = phong("#dfe4ee", 140), white = phong("#f4f1ea", 50);
    // stools along the counter
    for (let k = 0; k < 5; k++) { const z = 4.95 + k * 0.72, x = -14.15; const seat = new T.Mesh(new T.CylinderGeometry(0.2, 0.2, 0.09, 16), red); add(seat, x, 0.74, z); const rim = new T.Mesh(new T.CylinderGeometry(0.21, 0.21, 0.03, 16), chrome); add(rim, x, 0.69, z); const pole = new T.Mesh(new T.CylinderGeometry(0.04, 0.04, 0.68, 8), chrome); add(pole, x, 0.34, z); const ft = new T.Mesh(new T.CylinderGeometry(0.18, 0.2, 0.03, 14), chrome); add(ft, x, 0.015, z); }
    box(0.04, 0.06, 3.3, chrome, -14.73, 0.16, 6.4); // foot rail on the counter
    // food helpers
    const burger = (x, y, z) => { const b = new T.Mesh(new T.CylinderGeometry(0.075, 0.07, 0.03, 14), lam("#d99a4a")); add(b, x, y + 0.015, z); const pt = new T.Mesh(new T.CylinderGeometry(0.078, 0.078, 0.025, 14), lam("#5a2e16")); add(pt, x, y + 0.04, z); box(0.13, 0.008, 0.13, lam("#ffc72a"), x, y + 0.056, z).rotation.y = 0.5; const tp = new T.Mesh(new T.SphereGeometry(0.078, 14, 8, 0, Math.PI * 2, 0, Math.PI / 2), lam("#e0a050")); tp.scale.y = 0.65; add(tp, x, y + 0.06, z); };
    const fries = (x, y, z) => { box(0.08, 0.09, 0.05, lam("#e8202c"), x, y + 0.045, z); for (let i = 0; i < 4; i++) box(0.012, 0.08, 0.012, lam("#ffd24a"), x - 0.025 + i * 0.017, y + 0.11, z + (i % 2 ? 0.01 : -0.01)).rotation.z = (i - 1.5) * 0.12; };
    const shake = (x, y, z, col) => { const gl = new T.Mesh(new T.CylinderGeometry(0.045, 0.03, 0.17, 12), lam(col)); add(gl, x, y + 0.085, z); const cr = new T.Mesh(new T.SphereGeometry(0.045, 10, 8), lam("#fff")); cr.scale.y = 0.7; add(cr, x, y + 0.18, z); add(new T.Mesh(new T.SphereGeometry(0.014, 8, 6), lam("#d0101e")), x, y + 0.215, z); box(0.008, 0.16, 0.008, lam("#ff3bb0"), x + 0.02, y + 0.22, z).rotation.z = -0.25; };
    const slice = (x, y, z, r) => { const m = new T.Mesh(new T.CylinderGeometry(0.16, 0.16, 0.02, 3, 1, false, 0, 0.7), lam("#f0b84a")); m.rotation.y = r; add(m, x, y + 0.01, z); };
    R4.food = { burger, fries, shake, slice };
    // booths
    const BOOTHS = [[-11.4, 5.6], [-8.6, 5.6], [-11.4, 8.4], [-8.6, 8.4]];
    BOOTHS.forEach(([x, z], k) => { [-1, 1].forEach((s2) => { box(1.3, 0.14, 0.5, red, x, 0.45, z + s2 * 0.78); box(1.3, 0.38, 0.5, lam("#2a0a12"), x, 0.19, z + s2 * 0.78); box(1.3, 0.75, 0.14, red, x, 0.85, z + s2 * 1.02); box(1.32, 0.05, 0.16, chrome, x, 1.24, z + s2 * 1.02); [0.25, 0.55, 0.85].forEach((yy) => 0); });
      box(1.2, 0.05, 0.75, white, x, 0.76, z); box(1.22, 0.03, 0.77, chrome, x, 0.735, z); const ped = new T.Mesh(new T.CylinderGeometry(0.05, 0.05, 0.72, 8), chrome); add(ped, x, 0.37, z);
      const lampG = new T.Group(); lampG.position.set(x, 0, z); S.add(lampG); box(0.01, HH - 2.4, 0.01, lam("#222"), 0, 2.4 + (HH - 2.4) / 2, 0, lampG); const sh = new T.Mesh(new T.ConeGeometry(0.22, 0.2, 16, 1, true), new T.MeshLambertMaterial({ color: ["#ff3b6b", "#25e8ff", "#ffe23a", "#a06bff"][k], side: T.DoubleSide })); add(sh, 0, 2.35, 0, lampG); add(new T.Mesh(new T.CircleGeometry(0.2, 16), glow("#fff2c8")), 0, 2.255, 0, lampG).rotation.x = Math.PI / 2;
      const y = 0.785; if (k === 0) { burger(x - 0.3, y, z - 0.18); fries(x - 0.12, y, z - 0.2); shake(x + 0.3, y, z + 0.2, "#ff9ac0"); slice(x + 0.1, y, z + 0.12, 2.2); }
      else if (k === 1) { const pz = new T.Mesh(new T.CylinderGeometry(0.22, 0.22, 0.02, 20), lam("#f0b84a")); add(pz, x, y + 0.01, z); for (let i = 0; i < 6; i++) add(new T.Mesh(new T.CylinderGeometry(0.03, 0.03, 0.01, 8), lam("#c8302c")), x + Math.cos(i) * 0.12, y + 0.025, z + Math.sin(i) * 0.12); shake(x - 0.4, y, z + 0.2, "#6b3a1e"); shake(x + 0.4, y, z - 0.2, "#fff2c8"); }
      else if (k === 2) { burger(x + 0.25, y, z + 0.18); fries(x + 0.42, y, z + 0.2); burger(x - 0.28, y, z - 0.18); shake(x - 0.45, y, z - 0.2, "#ff9ac0"); }
      else { fries(x, y, z); shake(x - 0.35, y, z + 0.2, "#7cd0ff"); slice(x + 0.3, y, z - 0.1, 0.4); }
      // ketchup and mustard and a napkin box on every table
      [["#d0101e", -0.03], ["#ffd02a", 0.03]].forEach(([c, o]) => { const bt = new T.Mesh(new T.CylinderGeometry(0.022, 0.025, 0.14, 8), lam(c)); add(bt, x + o, y + 0.07, z + 0.3); }); box(0.09, 0.07, 0.06, chrome, x - 0.08, y + 0.035, z + 0.3);
      block(x - 0.68, z - 1.12, x + 0.68, z + 1.12); });
    // jukebox in the corner
    { const g = new T.Group(); g.position.set(-15.4, 0, 9.4); g.rotation.y = Math.PI / 2; S.add(g); box(0.9, 1.1, 0.55, lam("#5a2a0a"), 0, 0.55, 0, g); const top = new T.Mesh(new T.CylinderGeometry(0.45, 0.45, 0.55, 24), lam("#5a2a0a")); top.rotation.x = Math.PI / 2; add(top, 0, 1.1, 0, g);
      R4.jbArc = ["#ff3bb0", "#ffe23a", "#25e8ff"].map((c, i) => { const m = new T.Mesh(new T.TorusGeometry(0.42 - i * 0.07, 0.025, 6, 24, Math.PI), glow(c)); add(m, 0, 1.1, 0.29, g); return m; });
      [-0.4, 0.4].forEach((sx) => box(0.05, 1.05, 0.05, glow("#ff7a2a"), sx, 0.56, 0.29, g));
      const jt = tex(128, 128, () => {}); R4.jbT = jt; const fp = new T.Mesh(new T.PlaneGeometry(0.66, 0.7), new T.MeshBasicMaterial({ map: jt, toneMapped: false })); add(fp, 0, 0.62, 0.282, g);
      sign([["JUKEBOX", 70, "#ffe23a", 800, 0.55, "#ffe23a"]], 0.5, 0.12, { w: 512, h: 120 }, 0, 1.28, 0.29, 0, g);
      block(-15.9, 8.9, -14.95, 9.9);
      USE.push({ x: -14.4, z: 9.4, r: 0.7, label: "Jukebox: play some 80s synth (free)", act: () => { R4.jbOn = !R4.jbOn; R4.bar = 0; R4.jbNext = 0; toast(R4.jbOn ? "The jukebox plays <b>Neon Shoreline</b>. Press E again to stop it." : "Jukebox off."); } }); }
    // the diner's neon: EAT, a coffee cup with steam, and OPEN LATE
    sign([["EAT", 210, "#ff3b6b", 800, 0.56, "#ff3b6b"]], 1.5, 0.75, { w: 512, h: 256 }, -15.82, 3.95, 5.5, Math.PI / 2);
    sign([["OPEN LATE", 90, "#25e8ff", 800, 0.56, "#25e8ff"]], 1.6, 0.35, { w: 768, h: 170 }, -15.82, 3.95, 7.6, Math.PI / 2);
  }
  // food you hold: order at the counter, it shows in your hand and you nibble it away
  const HELD = ["cheeseburger", "basket of fries", "cherry milkshake", "slice of pizza", "blue slushie"].map((nm, k) => { const g = new T.Group(); cam.add(g); g.position.set(0.26, -0.24, -0.55); g.visible = true; const F = R4.food;
    const add2 = (fn, ...a) => { const before = S.children.length; fn(...a); const made = S.children.splice(before); made.forEach((m) => g.add(m)); };
    if (k === 0) add2(F.burger, 0, 0, 0); else if (k === 1) add2(F.fries, 0, 0, 0); else if (k === 2) add2(F.shake, 0, 0, 0, "#ff9ac0"); else if (k === 3) add2(F.slice, 0, 0, 0, 2.6); else add2(F.shake, 0, 0, 0, "#3fb8ff");
    g.scale.setScalar(1.4); return { g, nm }; });
  function orderFood() { const f = HELD[R4.fi % HELD.length]; R4.fi++; HELD.forEach((h) => (h.g.visible = false)); f.g.visible = true; f.g.scale.setScalar(1.4); R4.held = f; R4.heldT = 0; [880, 1175].forEach((q, i) => setTimeout(() => beep(q, 0.12, "triangle", 0.05), i * 140));
    toast(`Here's your <b>${f.nm}</b>, on the house! You nibble it as you walk around. Order again for something else.`, 3000); }

  { // ---- 80s neon tubes on the right wall (above Pinball Row): a big triangle, a lightning bolt and INSERT COIN ----
    const tube = (pts, col, x) => { for (let i = 0; i < pts.length - 1; i++) { const [z1, y1] = pts[i], [z2, y2] = pts[i + 1], L = Math.hypot(z2 - z1, y2 - y1); const m = new T.Mesh(new T.CylinderGeometry(0.035, 0.035, L, 6), glow(col)); m.position.set(x, (y1 + y2) / 2, (z1 + z2) / 2); m.rotation.x = Math.atan2(z2 - z1, y2 - y1); S.add(m); } };
    tube([[-3.6, 2.7], [-2.2, 4.4], [-0.8, 2.7], [-3.6, 2.7]], "#ff3bb0", 15.88); tube([[-3.2, 2.95], [-2.2, 4.1], [-1.2, 2.95], [-3.2, 2.95]], "#25e8ff", 15.86);
    tube([[0.9, 4.4], [0.3, 3.55], [1.0, 3.55], [0.4, 2.7]], "#ffe23a", 15.88);
    sign([["INSERT COIN", 110, "#5bff6a", 800, 0.56, "#5bff6a"]], 2.6, 0.5, { w: 1024, h: 200 }, 15.88, 3.5, 2.6, -Math.PI / 2);
    sign([["EST. 1984", 90, "#ff7a2a", 800, 0.56, "#ff7a2a"]], 1.5, 0.35, { w: 768, h: 170 }, 15.88, 2.6, 2.6, -Math.PI / 2);
  }

  { // ---- people: diners in the booths, players on Retro Row, a server, and visitors walking around ----
    const sitter = (col, x, z, ry, y) => { const p = person(col, x, z, ry); p.g.position.y = y || 0; p.legs.forEach((L) => (L.rotation.x = -Math.PI / 2)); return p; };
    [["#25e8ff", -11.7, 5.6 - 0.78, Math.PI], ["#ffe23a", -11.1, 5.6 + 0.78, 0], ["#ff7a2a", -8.6, 5.6 - 0.78, Math.PI], ["#a06bff", -11.2, 8.4 + 0.78, 0], ["#5bff6a", -8.9, 8.4 - 0.78, Math.PI], ["#ff3bb0", -8.3, 8.4 + 0.78, 0]].forEach(([c, x, z, ry], k) => R4.diners.push({ p: sitter(c, x, z, ry), k }));
    const sitC = sitter("#ff9ac0", -14.15, 6.4, Math.PI / 2, 0.22); R4.diners.push({ p: sitC, k: 9 });
    [[-10.52, -0.62, Math.PI, "#ffe23a"], [-8.88, 2.42, 0, "#25e8ff"], [-11.34, 2.42, 0, "#ff3bb0"]].forEach(([x, z, ry, c]) => NPC.push({ kind: "cab", p: person(c, x, z, ry) }));
    const walker = (col, pts, sp, sc) => { const p = person(col, pts[0][0], pts[0][1], 0); if (sc) p.g.scale.setScalar(sc); let L = 0; const seg = pts.map((a, i) => { const b = pts[(i + 1) % pts.length], d = Math.hypot(b[0] - a[0], b[1] - a[1]); L += d; return { a, b, d }; }); R4.walkers.push({ p, seg, L, sp, s: Math.random() * L }); return p; };
    walker("#a06bff", [[-3, -0.6], [5, -0.6], [5, 4.9], [-3, 4.9]], 1.0);
    walker("#5bff6a", [[5.4, 4.6], [5.4, -0.3], [-2.4, -0.3], [-2.4, 4.6]], 0.85);
    walker("#ffe23a", [[-5, 2.8], [-5, 9.3], [-1.6, 9.3], [-1.6, 2.8]], 2.0, 0.7);
    const server = walker("#f4f1ea", [[-13.2, 4.7], [-13.2, 9.75], [-7.3, 9.75], [-7.3, 3.9], [-13.2, 3.9]], 0.9); box(0.4, 0.02, 0.3, chrome0(), 0, 1.2, -0.3, server.g); R4.food.shake(-0.1, 1.21, -0.3, "#ff9ac0"); const sk = S.children.splice(S.children.length - 4); sk.forEach((m) => { m.position.sub(new T.Vector3(0, 0, 0)); server.g.add(m); }); server.arms.forEach((a) => (a.rotation.x = -1.4));
  }
  function chrome0() { return phong("#dfe4ee", 140); }

  function r4Tick(dt, now) {
    if (R4.warm) { R4.warm = false; HELD.forEach((h) => (h.g.visible = false)); }
    R4.frame++; const near = Math.hypot(P.x + 9.7, P.z - 0.9) < 16; if (near) { const a = R4.frame % 5, b = a + 5; [a, b].forEach((i) => drawScreen(R4.cabs[i], dt * 5)); }
    R4.walkers.forEach((w) => { w.s = (w.s + dt * w.sp) % w.L; let s2 = w.s; for (const g of w.seg) { if (s2 <= g.d) { const f = s2 / g.d, x = g.a[0] + (g.b[0] - g.a[0]) * f, z = g.a[1] + (g.b[1] - g.a[1]) * f; w.p.g.position.x = x; w.p.g.position.z = z; const want = Math.atan2(-(g.b[0] - g.a[0]), -(g.b[1] - g.a[1])); let d = want - w.p.g.rotation.y; d = Math.atan2(Math.sin(d), Math.cos(d)); w.p.g.rotation.y += d * Math.min(1, dt * 8); break; } s2 -= g.d; }
      const ph = now * w.sp * 5.5; w.p.legs[0].rotation.x = Math.sin(ph) * 0.5; w.p.legs[1].rotation.x = -Math.sin(ph) * 0.5; if (w.p.arms[0].rotation.x > -1) { w.p.arms[0].rotation.x = -Math.sin(ph) * 0.4; w.p.arms[1].rotation.x = Math.sin(ph) * 0.4; } });
    R4.diners.forEach(({ p, k }) => { const c = (now * 0.4 + k * 0.37) % 1; p.arms[1].rotation.x = c < 0.12 ? -2.1 * Math.sin(c / 0.12 * Math.PI) - 0.6 : -0.6; p.arms[0].rotation.x = -0.6; p.inner.rotation.y = Math.PI + Math.sin(now * 0.5 + k) * 0.25; });
    if (R4.held) { R4.heldT += dt; const h = R4.held; h.g.position.y = -0.24 + Math.sin(now * 6) * 0.004 * (ME.mode === "walk" ? 1 : 0); const bites = Math.floor(R4.heldT / 6); const sc = 1.4 * Math.max(0, 1 - bites * 0.22); if (h.lastB !== bites) { h.lastB = bites; if (bites) beep(220, 0.06, "square", 0.02); } h.g.scale.setScalar(sc); if (bites >= 5) { h.g.visible = false; R4.held = null; toast("All gone! The diner counter will make you another."); } }
    // jukebox front panel and arches pulse; the song plays bar by bar
    const jg = R4.jbT.userData.g; if (R4.frame % 3 === 0) { jg.fillStyle = "#2a0a12"; jg.fillRect(0, 0, 128, 128); for (let i = 0; i < 6; i++) { jg.fillStyle = `hsl(${(now * 60 + i * 50) % 360},100%,60%)`; const h2 = R4.jbOn ? 30 + Math.abs(Math.sin(now * 6 + i)) * 70 : 24; jg.fillRect(10 + i * 19, 118 - h2, 12, h2); } jg.fillStyle = "#ffe8b0"; jg.font = `700 12px ${FONT}`; jg.textAlign = "center"; jg.fillText(R4.jbOn ? "NOW PLAYING" : "PRESS E", 64, 16); R4.jbT.needsUpdate = true; }
    R4.jbArc.forEach((m, i) => m.material.color.setHSL(((now * 0.15 + i * 0.25) % 1), 1, R4.jbOn ? 0.6 + 0.1 * Math.sin(now * 8 + i) : 0.5));
    if (R4.jbOn && AC) { R4.jbNext -= dt; if (R4.jbNext <= 0) { R4.jbNext = 2.14; playBar(R4.bar++); } }
    // far-off retro bleeps when you're near Retro Row
    if (AC && Math.hypot(P.x + 9.7, P.z - 0.9) < 7 && ME.mode === "walk") { R4.rb = (R4.rb || 1) - dt; if (R4.rb <= 0) { R4.rb = 0.8 + Math.random() * 1.6; const base = [262, 330, 392, 523][Math.random() * 4 | 0], v = 0.012; [0, 1, 2].forEach((q) => setTimeout(() => beep(base * Math.pow(1.26, q), 0.07, "square", v), q * 70)); } }
  }
  // Neon Shoreline: an original 80s-style synth tune, A minor, one bar every 2.14 s (112 bpm)
  const CH = [[220, 261.6, 329.6], [174.6, 220, 261.6], [130.8, 164.8, 196], [196, 246.9, 293.7]];
  const MEL = [[659, 0, 1], [587, 1, 0.5], [523, 1.5, 0.5], [587, 2, 1], [659, 3, 1], [523, 0, 1], [523, 1, 0.5], [587, 1.5, 0.5], [659, 2, 2], [784, 0, 1.5], [659, 1.5, 0.5], [587, 2, 1], [523, 3, 1], [494, 0, 1], [523, 1, 1], [587, 2, 2]];
  function playBar(n) { const b = 2.14 / 4, ch = CH[n % 4], d = Math.hypot(P.x + 15.3, P.z - 9.4), v = 0.05 * Math.max(0.08, 1 - d / 18);
    for (let q = 0; q < 8; q++) setTimeout(() => beep(ch[0] / 2, b * 0.45, "sawtooth", v * 0.55), q * b * 500);           // driving eighth-note bass
    for (let q = 0; q < 8; q++) setTimeout(() => beep(ch[q % 3] * 2, b * 0.25, "square", v * 0.25), q * b * 500 + 60);   // arpeggio
    for (let q = 0; q < 4; q++) { setTimeout(() => beep(60, 0.12, "sine", v * 1.4, 40), q * b * 1000); if (q % 2) setTimeout(() => beep(1800, 0.05, "square", v * 0.15), q * b * 1000); }   // kick + snare tick
    if (n % 8 >= 4) MEL.filter((m, i) => Math.floor(i / 4) === n % 4).forEach(([f, at, len]) => setTimeout(() => beep(f, len * b * 0.9, "triangle", v * 0.9), at * b * 1000)); }

  // ================= ROUND 5: more kinds of arcade games =================
  const R5 = { scr: [] };
  const lampIM = (n, r, cols) => { const im = new T.InstancedMesh(new T.SphereGeometry(r, 10, 8), new T.MeshBasicMaterial({ toneMapped: false }), n); const c = new T.Color(); for (let k = 0; k < n; k++) im.setColorAt(k, c.set(cols[k])); return im; };
  const dimmed = new T.Color(), lit = new T.Color("#ffffff");
  function lampsShow(im, cols, on) { for (let k = 0; k < cols.length; k++) { dimmed.set(cols[k]); if (on(k)) dimmed.lerp(lit, 0.35); else dimmed.multiplyScalar(0.22); im.setColorAt(k, dimmed); } im.instanceColor.needsUpdate = true; }
  const giveTickets = (n, why) => { ME.tickets += n; hudT(); ding(n >= 50 ? 3 : n >= 10 ? 2 : 1); toast(`${why} <b>+${n} tickets</b>`, 2600); };
  const payToken = () => { if (ME.tokens < 1) { toast("You need 1 token. The Token Fountain by the door has free ones once a day."); return false; } ME.tokens--; hudT(); clink(); return true; };

  { // ---- LIGHTHOUSE SPIN: a ring of lights chases round; press E to stop it on the JACKPOT (playable, 1 token) ----
    const g = new T.Group(); g.position.set(6.4, 0, -11.15); S.add(g);
    box(1.7, 1.0, 1.0, lam("#1d2a6b"), 0, 0.5, 0.15, g); box(1.75, 0.05, 1.05, phong("#dfe4ee", 120), 0, 1.02, 0.15, g); box(1.8, 2.6, 0.3, lam("#14102e"), 0, 2.3, -0.32, g);
    const disp = tex(256, 256, () => {}); R5.lhT = disp; const dm = new T.Mesh(new T.CircleGeometry(0.62, 40), new T.MeshBasicMaterial({ map: disp, toneMapped: false })); add(dm, 0, 2.3, -0.165, g);
    const N = 24, cols = []; for (let k = 0; k < N; k++) cols.push(k === 0 ? "#ffd84a" : k === 12 ? "#ff3bb0" : k % 6 === 0 ? "#25e8ff" : k % 2 ? "#ffffff" : "#a06bff");
    const im = lampIM(N, 0.055, cols); const o = new T.Object3D(); for (let k = 0; k < N; k++) { const a = Math.PI / 2 - k / N * Math.PI * 2; o.position.set(Math.cos(a) * 0.82, 2.3 + Math.sin(a) * 0.82, -0.14); o.scale.setScalar(k === 0 ? 1.8 : k % 6 === 0 ? 1.35 : 1); o.updateMatrix(); im.setMatrixAt(k, o.matrix); } g.add(im);
    add(new T.Mesh(new T.TorusGeometry(0.95, 0.03, 6, 48), glow("#ffd84a")), 0, 2.3, -0.15, g);
    // a little lighthouse on top with a turning beam
    const stripe = tex(64, 64, (c) => { for (let y = 0; y < 64; y += 16) { c.fillStyle = y % 32 ? "#f4f1ea" : "#d0202c"; c.fillRect(0, y, 64, 16); } });
    const tw = new T.Mesh(new T.CylinderGeometry(0.18, 0.26, 0.9, 16), new T.MeshLambertMaterial({ map: stripe })); add(tw, 0, 4.05, -0.3, g); add(new T.Mesh(new T.CylinderGeometry(0.2, 0.2, 0.2, 12), glow("#fff2a8")), 0, 4.6, -0.3, g); add(new T.Mesh(new T.ConeGeometry(0.24, 0.22, 12), lam("#d0202c")), 0, 4.81, -0.3, g);
    const beamG = new T.Group(); beamG.position.set(0, 4.6, -0.3); g.add(beamG); const bm = new T.Mesh(new T.ConeGeometry(0.35, 2.4, 16, 1, true), new T.MeshBasicMaterial({ color: "#fff2a8", transparent: true, opacity: 0.16, depthWrite: false, blending: T.AdditiveBlending, side: T.DoubleSide, toneMapped: false })); bm.rotation.z = Math.PI / 2; bm.position.x = 1.2; beamG.add(bm);
    sign([["LIGHTHOUSE SPIN", 84, "#ffffff", 800, 0.56, "#ffd84a"]], 1.6, 0.26, { w: 1024, h: 170, bg: "#1d2a6b" }, 0, 0.82, 0.656, 0, g);
    const btn = new T.Mesh(new T.CylinderGeometry(0.12, 0.12, 0.06, 18), glow("#ff2a2a")); add(btn, 0, 1.06, 0.45, g);
    const LH = { im, cols, N, i: 0, run: false, flash: 0, res: -1, beam: beamG, btn, last: -1 }; R5.lh = LH; block(5.5, -11.9, 7.3, -10.5);
    USE.push({ x: 6.4, z: -9.85, r: 0.7, label: "Lighthouse Spin: start, then E again to stop on the JACKPOT (1 token)", act: () => {
      if (LH.run) { LH.run = false; const k = Math.round(LH.i) % N; LH.res = k; LH.i = k; LH.flash = 2.2; const pts = k === 0 ? 100 : k === 12 ? 25 : k % 6 === 0 ? 10 : 2; giveTickets(pts, k === 0 ? "<b>JACKPOT!</b> The light stopped on the lighthouse." : k === 12 ? "Pink lamp!" : k % 6 === 0 ? "A blue lamp!" : "So close!"); return; }
      if (!payToken()) return; LH.run = true; LH.res = -1; toast("The light is spinning. Press <kbd>E</kbd> to stop it on the gold JACKPOT lamp at the top.", 2600); } });
  }

  { // ---- WHEEL OF TIDES: a big ticket wheel on the back wall; press the button and see where it lands (playable, 1 token) ----
    const VALS = [5, 2, 10, 2, 4, 2, 25, 2, 4, 2, 10, 2, 4, 2, 50, 100], SC = ["#ff3bb0", "#25e8ff", "#ffe23a", "#5bff6a", "#a06bff", "#ff7a2a"]; const n = VALS.length, A = Math.PI * 2 / n;
    const wt = tex(512, 512, (c) => { c.translate(256, 256); for (let k = 0; k < n; k++) { c.beginPath(); c.moveTo(0, 0); c.arc(0, 0, 250, -(k + 1) * A, -k * A); c.closePath(); c.fillStyle = VALS[k] === 100 ? "#111" : SC[k % 6]; c.fill(); c.strokeStyle = "#fff"; c.lineWidth = 4; c.stroke();
        c.save(); c.rotate(-(k + 0.5) * A); c.fillStyle = VALS[k] === 100 ? "#ffd84a" : "#111"; c.font = `800 ${VALS[k] === 100 ? 34 : 40}px ${FONT}`; c.textAlign = "center"; c.textBaseline = "middle"; c.fillText(VALS[k] === 100 ? "100!" : String(VALS[k]), 185, 0); c.restore(); }
      c.beginPath(); c.arc(0, 0, 56, 0, 7); c.fillStyle = "#14102e"; c.fill(); c.fillStyle = "#ffd84a"; c.font = `800 22px ${FONT}`; c.textAlign = "center"; c.fillText("TIDES", 0, 8); });
    const g = new T.Group(); g.position.set(3.3, 0, -11.75); S.add(g);
    box(2.8, 2.8, 0.12, lam("#14102e"), 0, 2.75, -0.08, g);
    const wheel = new T.Group(); wheel.position.set(0, 2.75, 0.04); g.add(wheel); add(new T.Mesh(new T.CircleGeometry(1.12, 64), new T.MeshBasicMaterial({ map: wt, toneMapped: false })), 0, 0, 0, wheel);
    const bcols = []; for (let k = 0; k < n; k++) bcols.push(k % 2 ? "#ffffff" : "#ffd84a"); const bim = lampIM(n, 0.045, bcols); const o = new T.Object3D(); for (let k = 0; k < n; k++) { o.position.set(Math.cos(k * A) * 1.17, Math.sin(k * A) * 1.17, 0.03); o.updateMatrix(); bim.setMatrixAt(k, o.matrix); } wheel.add(bim);
    add(new T.Mesh(new T.TorusGeometry(1.2, 0.05, 8, 64), phong("#dfe4ee", 120)), 0, 2.75, 0.04, g);
    const ptr = new T.Mesh(new T.ConeGeometry(0.12, 0.3, 4), glow("#ff2a2a")); ptr.rotation.z = Math.PI; add(ptr, 0, 4.0, 0.1, g);
    sign([["WHEEL OF TIDES", 96, "#ffd84a", 800, 0.56, "#ffd84a"]], 2.4, 0.4, { w: 1024, h: 170 }, 0, 4.45, 0.0, 0, g);
    box(1.4, 1.0, 0.6, lam("#4a0a3a"), 0, 0.5, 0.75, g); box(1.45, 0.05, 0.65, phong("#dfe4ee", 120), 0, 1.02, 0.75, g); const btn = new T.Mesh(new T.CylinderGeometry(0.16, 0.16, 0.07, 20), glow("#ffd84a")); add(btn, 0, 1.07, 0.8, g);
    sign([["SPIN FOR TICKETS", 70, "#ffffff", 800, 0.56]], 1.3, 0.22, { w: 1024, h: 170, bg: "#4a0a3a" }, 0, 0.75, 1.056, 0, g);
    const WH = { wheel, bim, bcols, w: 0, VALS, A, n, last: 0, flash: 0, btn }; R5.wh = WH; block(2.5, -11.9, 4.1, -10.65);
    USE.push({ x: 3.3, z: -10.05, r: 0.7, label: "Wheel of Tides: spin for tickets (1 token)", act: () => { if (WH.w > 0.05) { toast("It's still spinning!"); return; } if (!payToken()) return; WH.w = 7 + Math.random() * 5; WH.going = true; } });
  }

  { // ---- REEL IT IN: a round fishing pond, the fish go round and pop up; press E when a fish is at your hook (playable, 1 token) ----
    const cx = -3.3, cz = 6.0, g = new T.Group(); g.position.set(cx, 0, cz); S.add(g);
    const tub = tex(256, 64, (c) => { for (let x = 0; x < 256; x += 32) { c.fillStyle = (x / 32) % 2 ? "#ffe23a" : "#2a6fd6"; c.fillRect(x, 0, 32, 64); } c.fillStyle = "#fff"; c.fillRect(0, 0, 256, 6); }, [3, 1]);
    add(new T.Mesh(new T.CylinderGeometry(0.95, 1.0, 0.62, 32, 1, true), new T.MeshLambertMaterial({ map: tub, side: T.DoubleSide })), 0, 0.31, 0, g); add(new T.Mesh(new T.TorusGeometry(0.95, 0.05, 8, 40), phong("#f4f1ea", 80)), 0, 0.63, 0, g).rotation.x = Math.PI / 2;
    const wtx = tex(256, 256, () => {}); R5.wT = wtx; const water = new T.Mesh(new T.CircleGeometry(0.92, 40), new T.MeshBasicMaterial({ map: wtx, toneMapped: false })); water.rotation.x = -Math.PI / 2; add(water, 0, 0.58, 0, g);
    add(new T.Mesh(new T.CylinderGeometry(0.22, 0.28, 0.3, 16), lam("#e8d2a0")), 0, 0.68, 0, g); const tw = new T.Mesh(new T.CylinderGeometry(0.06, 0.09, 0.5, 10), lam("#d0202c")); add(tw, 0, 1.05, 0, g); add(new T.Mesh(new T.SphereGeometry(0.07, 10, 8), glow("#fff2a8")), 0, 1.34, 0, g);
    box(0.05, 2.8, 0.05, lam("#555"), 0, 2.2, 0, g); sign([["REEL IT IN", 110, "#ffffff", 800, 0.56, "#25e8ff"]], 1.7, 0.35, { w: 1024, h: 200, bg: "#0a2a4a" }, 0, 3.45, 0.04, 0, g); sign([["REEL IT IN", 110, "#ffffff", 800, 0.56, "#25e8ff"]], 1.7, 0.35, { w: 1024, h: 200, bg: "#0a2a4a" }, 0, 3.45, -0.04, Math.PI, g);
    const FC = ["#ff7a2a", "#25e8ff", "#ff3bb0", "#5bff6a", "#ffd84a", "#a06bff"]; R5.fish = [];
    for (let k = 0; k < 10; k++) { const gold = k === 3 || k === 8, f = new T.Group(); g.add(f); const b = new T.Mesh(new T.CylinderGeometry(0.07, 0.09, 0.22, 10), lam(gold ? "#ffd84a" : FC[k % 6], gold ? "#4a3a00" : "#000")); f.add(b); const mouth = new T.Mesh(new T.CylinderGeometry(0.045, 0.045, 0.02, 10), lam("#111")); mouth.position.y = 0.11; f.add(mouth);
      R5.fish.push({ f, a: k / 10 * Math.PI * 2, gold, ph: k * 2.9 + Math.random() * 6, sp: 1.2 + (k % 3) * 0.45, gone: 0 }); }
    // stools and rods at four spots; yours is the one nearest the door side
    R5.rods = []; [0, 1, 2, 3].forEach((q) => { const a = Math.PI / 2 + q * Math.PI / 2, sx = Math.cos(a) * 1.4, sz = Math.sin(a) * 1.4; const st = new T.Mesh(new T.CylinderGeometry(0.18, 0.18, 0.45, 12), lam(["#ff3bb0", "#25e8ff", "#ffe23a", "#5bff6a"][q])); add(st, sx, 0.22, sz, g);
      const rod = new T.Group(); rod.position.set(Math.cos(a) * 0.98, 0.7, Math.sin(a) * 0.98); rod.rotation.y = -a + Math.PI / 2; g.add(rod); const pole = box(0.02, 0.02, 0.62, lam("#3a2416"), 0, 0.12, 0.25, rod); pole.rotation.x = -0.4; const line = box(0.004, 0.32, 0.004, lam("#dddddd"), 0, 0.08, 0.5, rod); R5.rods.push({ rod, a });
      if (q === 0) { const hook = new T.Mesh(new T.TorusGeometry(0.1, 0.012, 6, 20), glow("#ffe23a")); hook.rotation.x = Math.PI / 2; add(hook, Math.cos(a) * 0.55, 0.6, Math.sin(a) * 0.55, g); R5.hook = hook; } });
    block(cx - 1.0, cz - 1.0, cx + 1.0, cz + 1.0);
    const FI = { run: 0, cool: 0, caught: 0 }; R5.fi = FI; R5.fiC = [cx, cz];
    USE.push({ x: cx, z: cz + 1.85, r: 0.6, label: "Reel It In: catch a fish when it pops up at your yellow hook (1 token)", act: () => {
      if (FI.run > 0) { if (FI.cool > 0) return; FI.cool = 0.35; const hookA = Math.PI / 2; let best = null; R5.fish.forEach((fs) => { if (fs.gone > 0) return; let d = Math.abs(((fs.a - hookA) % (Math.PI * 2) + Math.PI * 3) % (Math.PI * 2) - Math.PI); if (d < 0.3 && fs.up > 0.25 && (!best || d < best.d)) best = { fs, d }; });
        if (best) { best.fs.gone = 3; FI.caught++; giveTickets(best.fs.gold ? 10 : 3, best.fs.gold ? "A <b>gold fish</b>!" : "Caught one!"); beep(660, 0.1, "triangle", 0.05); setTimeout(() => beep(990, 0.12, "triangle", 0.05), 90); } else { FI.cool = 1.0; beep(180, 0.12, "square", 0.025); toast("Missed! Wait till a fish pops up right at the yellow ring.", 1200); } return; }
      if (!payToken()) return; FI.run = 25; FI.caught = 0; toast("25 seconds! Press <kbd>E</kbd> when a fish pops up right at your yellow hook. Gold fish are worth 10 tickets.", 3000); } });
  }

  { // ---- WAVE RIDER: two sit-down jet-ski racers with big screens (one visitor racing) ----
    R5.wr = []; [-4.0, -2.6].forEach((x, k) => { const g = new T.Group(); g.position.set(x, 0, -11.35); S.add(g);
      box(1.25, 2.3, 0.8, lam("#0a2a4a"), 0, 1.15, 0, g); [-0.63, 0.63].forEach((sx) => box(0.04, 2.34, 0.84, lam("#25e8ff", "#04202a"), sx, 1.17, 0, g)); box(1.3, 0.06, 0.06, glow("#25e8ff"), 0, 2.33, 0.42, g);
      sign([["WAVE RIDER", 96, "#ffffff", 800, 0.56, "#25e8ff"]], 1.15, 0.28, { w: 1024, h: 230, bg: "#0a2a4a" }, 0, 2.12, 0.405, 0, g);
      const st = tex(192, 128, () => {}); const sm = new T.Mesh(new T.PlaneGeometry(1.05, 0.72), new T.MeshBasicMaterial({ map: st, toneMapped: false })); add(sm, 0, 1.45, 0.405, g); R5.scr.push({ t: st, kind: "wave", k, tt: k * 5 });
      // the jet ski you sit on
      const ski = new T.Group(); ski.position.set(0, 0, 0.95); g.add(ski); const hull = new T.Mesh(new T.CylinderGeometry(0.28, 0.2, 1.1, 12), phong(k ? "#ff3bb0" : "#ffe23a", 80)); hull.rotation.x = Math.PI / 2; hull.scale.x = 1.2; add(hull, 0, 0.42, 0.05, ski);
      box(0.3, 0.12, 0.55, lam("#111"), 0, 0.62, 0.2, ski); box(0.06, 0.35, 0.06, lam("#333"), 0, 0.72, -0.28, ski); box(0.55, 0.04, 0.04, lam("#333"), 0, 0.9, -0.3, ski); box(0.5, 0.06, 0.5, lam("#05060f"), 0, 0.03, 0.1, ski);
      R5.wr.push({ ski, k }); USE.push({ x, z: -9.6, r: 0.55, label: "Wave Rider (jet-ski racing)", act: () => toast("Wave Rider races come with the batch 3 racers: hop on, lean with <kbd>A</kbd> <kbd>D</kbd>, and race whoever sits next to you.", 3200) }); });
    block(-4.7, -11.9, -1.9, -9.95);
    const rider = person("#ff7a2a", -4.0, -10.45, 0, { acc: "cap" }); rider.g.position.y = 0.0; rider.legs.forEach((l) => (l.rotation.x = -1.2)); rider.arms.forEach((a) => (a.rotation.x = -1.3)); R5.rider = rider;
  }

  { // ---- TIDE STEP: a dance machine with a light-up floor pad (a visitor dancing) ----
    const g = new T.Group(); g.position.set(15.5, 0, -5.9); g.rotation.y = -Math.PI / 2; S.add(g);
    box(1.8, 2.5, 0.7, lam("#2a0a5a"), 0, 1.25, 0, g); box(1.84, 0.08, 0.74, glow("#a06bff"), 0, 2.5, 0, g); [-0.95, 0.95].forEach((sx) => { box(0.35, 1.4, 0.45, lam("#111"), sx, 0.7, 0.1, g); [0.95, 0.45].forEach((yy, q) => add(new T.Mesh(new T.CircleGeometry(q ? 0.13 : 0.08, 16), lam("#333")), sx, yy, 0.33, g)); });
    sign([["TIDE STEP", 110, "#ffffff", 800, 0.56, "#ff3bb0"]], 1.6, 0.36, { w: 1024, h: 230, bg: "#2a0a5a" }, 0, 2.25, 0.355, 0, g);
    const st = tex(192, 144, () => {}); add(new T.Mesh(new T.PlaneGeometry(1.2, 0.9), new T.MeshBasicMaterial({ map: st, toneMapped: false })), 0, 1.55, 0.355, g); R5.scr.push({ t: st, kind: "dance", tt: 0 });
    box(1.7, 0.12, 1.7, lam("#c8c8d8"), 0, 0.06, 1.3, g); box(0.05, 1.0, 0.05, phong("#dfe4ee", 120), -0.8, 0.6, 2.1, g); box(0.05, 1.0, 0.05, phong("#dfe4ee", 120), 0.8, 0.6, 2.1, g); box(1.65, 0.05, 0.05, phong("#dfe4ee", 120), 0, 1.1, 2.1, g);
    const arrT = tex(64, 64, (c) => { c.fillStyle = "#fff"; c.beginPath(); c.moveTo(32, 8); c.lineTo(56, 34); c.lineTo(42, 34); c.lineTo(42, 56); c.lineTo(22, 56); c.lineTo(22, 34); c.lineTo(8, 34); c.closePath(); c.fill(); });
    R5.pads = [[0, -0.5, 0, "#25e8ff"], [0, 0.5, Math.PI, "#ff3bb0"], [-0.5, 0, Math.PI / 2, "#ffe23a"], [0.5, 0, -Math.PI / 2, "#5bff6a"]].map(([px, pz, r, c]) => { const m = new T.Mesh(new T.PlaneGeometry(0.42, 0.42), new T.MeshBasicMaterial({ map: arrT, color: c, transparent: true, toneMapped: false })); m.rotation.set(-Math.PI / 2, 0, r); add(m, px, 0.125, 1.3 + pz, g); return m; });
    block(15.1, -6.85, 15.9, -4.95);
    const dancer = person("#ff3bb0", 14.2, -5.9, -Math.PI / 2, { girl: true, hair: "ponytail" }); R5.dancer = dancer; dancer.g.position.y = 0.12;
    USE.push({ x: 13.0, z: -5.9, r: 0.6, label: "Tide Step (dance game)", act: () => toast("Tide Step comes with the batch 3 classics: step on the arrows to the beat with <kbd>W A S D</kbd>, or dance against a friend.", 3000) });
  }
  hang("TICKET ALLEY", "#ffe23a", 4.9, -9.0, 0, 4.0);

  function drawWave(o, dt) { const g = o.t.userData.g, W = 192, H = 128; o.tt += dt; const t = o.tt; const gr = g.createLinearGradient(0, 0, 0, 50); gr.addColorStop(0, "#ff7a9a"); gr.addColorStop(1, "#ffd08a"); g.fillStyle = gr; g.fillRect(0, 0, W, 50); g.fillStyle = "#0a5a9a"; g.fillRect(0, 50, W, H - 50);
    g.fillStyle = "#3fb8ff"; for (let i = 0; i < 9; i++) { const f = ((t * 0.9 + i / 9) % 1), y = 50 + f * f * 78, w = 10 + f * 60; g.fillRect((i * 53 + 40) % W - w / 2 + 96 - 96, y, w, 2 + f * 3); }
    for (let i = 0; i < 3; i++) { const f = ((t * 0.5 + i / 3) % 1), y = 50 + f * f * 78; g.fillStyle = "#ff7a2a"; g.fillRect(96 + (i % 2 ? 1 : -1) * (20 + f * 70) - 2 - f * 3, y - 6 - f * 6, 4 + f * 6, 6 + f * 8); }
    const sx = 96 + Math.sin(t * 1.3 + o.k) * 30; g.fillStyle = o.k ? "#ff3bb0" : "#ffe23a"; g.fillRect(sx - 14, 98, 28, 12); g.fillStyle = "#fff"; g.fillRect(sx - 18, 110, 36, 3); g.fillStyle = "#fff"; g.font = `800 11px ${FONT}`; g.textAlign = "left"; g.fillText(`LAP ${1 + (t / 20 | 0) % 3}/3`, 6, 14); g.textAlign = "right"; g.fillText(`${o.k ? 2 : 1}${o.k ? "ND" : "ST"}`, W - 6, 14); o.t.needsUpdate = true; }
  function drawDance(o, dt, now) { const g = o.t.userData.g, W = 192, H = 144; o.tt += dt; g.fillStyle = "#0a0420"; g.fillRect(0, 0, W, H); const C = ["#ffe23a", "#25e8ff", "#ff3bb0", "#5bff6a"], beat = now * 2.1;
    for (let k = 0; k < 4; k++) { g.strokeStyle = C[k]; g.lineWidth = 2; g.strokeRect(30 + k * 36, 10, 26, 22); }
    for (let n = 0; n < 10; n++) { const k = (n * 7 + 3) % 4, y = 10 + ((n * 0.6 - beat) % 6 + 6) % 6 * 22; if (y < 140) { g.fillStyle = C[k]; g.fillRect(31 + k * 36, y, 24, 20); } }
    g.fillStyle = "#fff"; g.font = `800 12px ${FONT}`; g.textAlign = "left"; g.fillText("COMBO " + (Math.floor(o.tt * 3) % 120), 6, H - 6); g.textAlign = "right"; g.fillText(((beat | 0) % 4 === 0) ? "PERFECT!" : "GREAT", W - 6, H - 6); o.t.needsUpdate = true; }
  function drawWater(now) { const g = R5.wT.userData.g; g.fillStyle = "#1a6ab8"; g.fillRect(0, 0, 256, 256); g.strokeStyle = "rgba(255,255,255,.35)"; g.lineWidth = 3; for (let k = 0; k < 4; k++) { const r = ((now * 30 + k * 32) % 128); g.beginPath(); g.arc(128, 128, r, 0, 7); g.stroke(); } R5.wT.needsUpdate = true; }
  function drawLH(now) { const LH = R5.lh, g = R5.lhT.userData.g; g.fillStyle = "#06071a"; g.fillRect(0, 0, 256, 256); g.textAlign = "center"; g.fillStyle = "#ffd84a"; g.font = `800 30px ${FONT}`; g.fillText("JACKPOT", 128, 90); g.font = `800 64px ${FONT}`; g.fillText("100", 128, 158);
    g.font = `600 20px ${FONT}`; g.fillStyle = LH.run ? "#5bff6a" : "#ffffff"; g.fillText(LH.run ? "PRESS E TO STOP" : LH.flash > 0 ? "WINNER!" : "1 TOKEN", 128, 200); R5.lhT.needsUpdate = true; }

  function r5Tick(dt, now) {
    R5.f = (R5.f || 0) + 1;
    // Lighthouse Spin
    const LH = R5.lh; if (LH.run) { LH.i = (LH.i + dt * 15) % LH.N; } else if (LH.flash <= 0) LH.i = (LH.i + dt * 3) % LH.N; LH.flash = Math.max(0, LH.flash - dt);
    const cur = Math.round(LH.i) % LH.N; if (cur !== LH.last) { LH.last = cur; if (LH.run && AC) beep(cur === 0 ? 1320 : 880, 0.03, "square", 0.015); lampsShow(LH.im, LH.cols, (k) => (LH.flash > 0 ? (k === LH.res && (now * 8 | 0) % 2 === 0) : k === cur || (!LH.run && (k + cur) % 8 === 0))); }
    else if (LH.flash > 0) lampsShow(LH.im, LH.cols, (k) => k === LH.res && (now * 8 | 0) % 2 === 0);
    LH.beam.rotation.y = now * 1.2; LH.btn.material.color.set(LH.run && (now * 4 | 0) % 2 ? "#ffffff" : "#ff2a2a"); if (R5.f % 6 === 0) drawLH(now);
    // Wheel of Tides
    const WH = R5.wh; if (WH.w > 0) { WH.wheel.rotation.z += WH.w * dt; WH.w = Math.max(0, WH.w - 1.5 * dt); const seg = Math.floor((((Math.PI / 2 - WH.wheel.rotation.z) % (Math.PI * 2)) + Math.PI * 2) % (Math.PI * 2) / WH.A); if (seg !== WH.last) { WH.last = seg; if (AC) beep(1500, 0.02, "square", 0.02); }
      if (WH.w === 0 && WH.going) { WH.going = false; const v = WH.VALS[seg]; WH.flash = 2.5; giveTickets(v, v === 100 ? "<b>TOP PRIZE!</b> The wheel landed on 100!" : `The wheel landed on <b>${v}</b>.`); } }
    WH.flash = Math.max(0, (WH.flash || 0) - dt); if (R5.f % 3 === 0) lampsShow(WH.bim, WH.bcols, (k) => (WH.flash > 0 ? (now * 6 | 0) % 2 === 0 : (k + (now * (WH.w > 0 ? 12 : 3) | 0)) % 2 === 0));
    // Reel It In
    const FI = R5.fi; FI.cool = Math.max(0, FI.cool - dt); if (FI.run > 0) { FI.run -= dt; if (FI.run <= 0) toast(`Time's up! You caught <b>${FI.caught}</b> fish.`, 2600); }
    R5.fish.forEach((fs) => { fs.a = (fs.a + dt * 0.55) % (Math.PI * 2); fs.gone = Math.max(0, fs.gone - dt); fs.up = Math.max(0, Math.sin(now * fs.sp + fs.ph)); const r = 0.55; fs.f.position.set(Math.cos(fs.a) * r, 0.5 + fs.up * 0.18 + (fs.gone > 0 ? 0.6 * Math.min(1, (3 - fs.gone) * 2) : 0), Math.sin(fs.a) * r); fs.f.visible = !(fs.gone > 0 && fs.gone < 2.4); });
    if (R5.hook) R5.hook.material.color.set(FI.run > 0 ? ((now * 4 | 0) % 2 ? "#ffffff" : "#ffe23a") : "#ffe23a");
    const nearPond = Math.hypot(P.x - R5.fiC[0], P.z - R5.fiC[1]) < 14; if (nearPond && R5.f % 4 === 0) drawWater(now);
    // screens (wave rider + dance), only when you're close enough to see them
    R5.scr.forEach((o, q) => { if ((R5.f + q) % 3) return; if (o.kind === "wave") { if (Math.hypot(P.x + 3.3, P.z + 11) < 16) drawWave(o, dt * 3); } else if (Math.hypot(P.x - 15, P.z + 6) < 16) drawDance(o, dt * 3, now); });
    R5.wr.forEach((w) => (w.ski.rotation.z = Math.sin(now * 1.3 + w.k * 2) * 0.08)); if (R5.rider) { R5.rider.g.rotation.z = Math.sin(now * 1.3) * 0.08; }
    // dance pad lights and the dancer
    const b = Math.floor(now * 2.1) % 4; R5.pads.forEach((m, k) => (m.material.opacity = k === b ? 1 : 0.25)); const d = R5.dancer, hop = Math.abs(Math.sin(now * Math.PI * 2.1)); d.g.position.y = 0.12 + hop * 0.08; d.legs[0].rotation.x = b === 0 ? -0.5 : b === 1 ? 0.4 : 0; d.legs[1].rotation.x = b === 2 ? -0.5 : b === 3 ? 0.4 : 0; d.arms[0].rotation.x = -1.5 - Math.sin(now * 4.2) * 1.2; d.arms[1].rotation.x = -1.5 + Math.sin(now * 4.2) * 1.2;
    if (AC && ME.mode === "walk" && Math.hypot(P.x - 14.2, P.z + 5.9) < 6) { const bt = Math.floor(now * 2.1); if (bt !== R5.bt) { R5.bt = bt; beep(70, 0.1, "sine", 0.03, 45); if (bt % 2) beep(2200, 0.03, "square", 0.006); } }
  }

  // ================= WALKING AND PLAYING =================
  const P = { x: 0, z: 10.4, yaw: 0, pitch: -0.05, eye: 1.62 };
  const K = {}; let mouseDown = false, flick = [];
  const locked = () => document.pointerLockElement === cv;
  cv.addEventListener("click", () => { audio(); if (!locked() && $("#prizes").hidden && $("#cab").hidden && $("#start").hidden) cv.requestPointerLock && Promise.resolve(cv.requestPointerLock()).catch(() => {}); });
  addEventListener("keydown", (e) => { if (!$("#cab").hidden) { if (e.code === "Escape") closeCab(); else { CAB.k[e.code] = 1; if (/^(Arrow|Space)/.test(e.code)) e.preventDefault(); } return; }
    if (e.code === "Enter" && $("#prizes").hidden) { e.preventDefault(); const h = host(); if (h.chat) { leaveGame(); h.chat(); } return; }
    if (/^Digit[1-3]$/.test(e.code) && $("#prizes").hidden) { const h = host(); if (h.emote) h.emote(["wave", "clap", "laugh"][+e.code.slice(5) - 1]); }
    if (!$("#prizes").hidden) { if (e.code === "Escape") $("#prizes").hidden = true; return; } K[e.code] = true; audio();
    if (e.code === "KeyE") { if (ME.mode !== "walk") leaveGame(); else if (P.near) P.near.act(); }
    if (e.code === "Escape" && ME.mode !== "walk") leaveGame();

    if (e.code === "Space") { e.preventDefault(); if (ME.mode === "lane" && !SPACE.t) { if (!ME.st.inPlay) startLaneGame(ME.st); else SPACE.t = performance.now(); } if (ME.mode === "push") dropCoin(ME.st); } });
  addEventListener("keyup", (e) => { K[e.code] = false; CAB.k[e.code] = 0; if (e.code === "Space" && ME.mode === "lane" && SPACE.t) { const p = spacePow(); SPACE.t = 0; $("#meter u").style.left = p * 100 + "%"; throwBall(ME.st, ME.aim, 3.4 + p * 2.4, 0); } });
  const SPACE = { t: 0 }; const spacePow = () => { const s = ((performance.now() - SPACE.t) / 1100) % 2; return s < 1 ? s : 2 - s; };
  addEventListener("mousemove", (e) => {
    if (!locked() && ME.mode === "walk") return; const dx = e.movementX || 0, dy = e.movementY || 0;
    if (ME.mode === "walk") { P.yaw -= dx * 0.0024; P.pitch = Math.max(-1.3, Math.min(1.3, P.pitch - dy * 0.0024)); }
    else if (ME.mode === "lane") { ME.aim = Math.max(-0.33, Math.min(0.33, ME.aim + dx * 0.0011)); if (mouseDown) flick.push([performance.now(), dx, dy]); }
    else if (ME.mode === "push") ME.st.aim = Math.max(-0.27, Math.min(0.27, ME.st.aim + dx * 0.0009));
  });
  cv.addEventListener("mousedown", (e) => { if (e.button) return; audio(); mouseDown = true; flick = []; if (ME.mode === "lane" && !ME.st.inPlay) { startLaneGame(ME.st); mouseDown = false; } if (ME.mode === "push") dropCoin(ME.st); });
  addEventListener("mouseup", () => { if (!mouseDown) return; mouseDown = false; if (ME.mode !== "lane") return;
    // a roll: how fast the mouse went forward in the last 150 ms, and any sideways swipe
    const now = performance.now(), rec = flick.filter((f) => now - f[0] < 150); const fy = -rec.reduce((a, f) => a + f[2], 0), fx = rec.reduce((a, f) => a + f[1], 0);
    if (fy < 12) { toast("Push the mouse forward while you hold the button to roll."); return; }
    const p = Math.max(0, Math.min(1, (fy - 12) / 260)); $("#meter").style.display = "block"; $("#meter i").style.width = p * 100 + "%"; $("#meter u").style.left = p * 100 + "%";
    throwBall(ME.st, ME.aim, 3.4 + p * 2.4, Math.max(-0.35, Math.min(0.35, fx * 0.002))); });
  function enterLane(L) { if (L.npc) { toast("Someone is playing this lane. Try another one."); return; } ME.mode = "lane"; ME.st = L; ME.aim = 0; $("#meter").style.display = "block"; $("#meter i").style.width = "0"; setKeys(); sideLane(L); toast("Click or press <kbd>Space</kbd> to start: 9 balls.", 2400); }
  function enterPush(st) { if (st.npc) { toast("This seat is taken. Try another side."); return; } ME.mode = "push"; ME.st = st; st.active = true; st.aim = 0; setKeys(); sidePush(st); toast("Slide the chute and drop coins. Coins pushed into the WIN tray give tickets and come back to your cup.", 3600); }
  function leaveGame() { if (ME.st && ME.st.active != null) ME.st.active = false; if (ME.mode === "ride" && ME.st) ME.st.on = false; ME.mode = "walk"; ME.st = null; $("#side").style.display = "none"; $("#meter").style.display = "none"; $("#reel").style.display = "none"; rollSound(0); setKeys(); }
  function walk(dt) {
    const f = (K.KeyW || K.ArrowUp ? 1 : 0) - (K.KeyS || K.ArrowDown ? 1 : 0), s = (K.KeyD || K.ArrowRight ? 1 : 0) - (K.KeyA || K.ArrowLeft ? 1 : 0), sp = (K.ShiftLeft ? 5.2 : 3.2) * dt;
    if (f || s) { const nx = P.x + (-Math.sin(P.yaw) * f + Math.cos(P.yaw) * s) * sp, nz = P.z + (-Math.cos(P.yaw) * f - Math.sin(P.yaw) * s) * sp; const hit = (x, z) => COLL.some((b) => x > b[0] - 0.3 && x < b[2] + 0.3 && z > b[1] - 0.3 && z < b[3] + 0.3); if (!hit(nx, P.z)) P.x = nx; if (!hit(P.x, nz)) P.z = nz; }
    cam.position.set(P.x, P.eye, P.z); cam.rotation.set(P.pitch, P.yaw, 0);
    let best = null, bd = 9; USE.forEach((u) => { const d = Math.hypot(u.x - P.x, u.z - P.z); const ang = Math.atan2(-(u.x - P.x), -(u.z - P.z)); let da = Math.abs(((ang - P.yaw + Math.PI * 3) % (Math.PI * 2)) - Math.PI); if (d < u.r + 0.9 && d < bd && (da < 1.1 || d < u.r)) { bd = d; best = u; } });
    P.near = best; const pr = $("#prompt"); if (best) { pr.style.display = "block"; pr.innerHTML = `<kbd>E</kbd>${best.label}`; } else pr.style.display = "none";
  }
  const camT = new T.Vector3(), camL = new T.Vector3();
  function gameCam(dt) {
    $("#prompt").style.display = "none";
    if (ME.mode === "lane") { const L = ME.st; camT.set(L.x0 + ME.aim * 0.4, 1.55, L.zf + 0.62); camL.set(L.x0 + ME.aim * 0.2, SR.yb + 0.35, L.zf + SR.zB - 0.3); }
    else { const st = ME.st, wp = new T.Vector3(); st.G.localToWorld(wp.set(0, 1.62, 0.5)); camT.copy(wp); st.G.localToWorld(camL.set(st.aim * 0.3, 0.98, -0.38)); }
    cam.position.lerp(camT, Math.min(1, dt * 6)); const m = new T.Matrix4().lookAt(cam.position, camL, new T.Vector3(0, 1, 0)); const qq = new T.Quaternion().setFromRotationMatrix(m); cam.quaternion.slerp(qq, Math.min(1, dt * 6));
    if (ME.mode === "lane") { if (SPACE.t) { const p = spacePow(); $("#meter i").style.width = p * 100 + "%"; } const L = ME.st; const b = L.balls.find((q2) => q2.st === "tray"); if (b && L.inPlay) { b.m.position.set(ME.aim, SR.base(-0.05) + SR.r + 0.003, -0.05); } }
    if (ME.mode === "lane" || ME.mode === "push") { const e = new T.Euler().setFromQuaternion(cam.quaternion, "YXZ"); P.yaw = e.y; P.pitch = e.x; }
  }
  // ---------- main loop ----------
  let last = performance.now(), t = 0;
  let awake = !IN_LOBBY, running = false;
  const kick = () => { if (!running) { running = true; last = performance.now(); requestAnimationFrame(frame); } };
  function frame(now) {
    if (!awake && window.AR_READY) { running = false; return; }
    const dt = Math.min(0.05, (now - last) / 1000); last = now; t += dt;
    if (ME.mode === "walk") walk(dt); else if (ME.mode === "ride") rideCam(dt, t); else gameCam(dt);
    lanesTick(dt, t);
    CP.st.forEach((st) => { const near = st.active || st.npc || Math.hypot(st.wx - P.x, st.wz - P.z) < 7; if (!near) return; st.cool -= dt; if (st.walls > 0) { st.walls -= dt; if (Math.floor(st.walls + dt) !== Math.floor(st.walls)) drawCP(st); } cpStep(st, dt / 2, !st.active && !st.npc); cpStep(st, dt / 2, !st.active && !st.npc); drawCoins(st); });
    papersTick(dt); npcTick(dt, t); detailTick(dt, t); r3Tick(dt, t); r4Tick(dt, t); r5Tick(dt, t); ambient(dt); peopleFrame(dt);
    R.render(S, cam); requestAnimationFrame(frame);
  }
  // ---------- loading: build everything, warm every shader, one hidden full render, then the start card ----------
  $("#ldI").style.width = "60%"; $("#ldT").textContent = "Warming up the lights…";
  requestAnimationFrame(() => { if (!/[?&]nomerge/.test(location.search)) staticMerge(); cam.position.set(0, 8, 14); cam.lookAt(0, 0, 0); R.compile(S, cam); R.render(S, cam); P.x = 0; P.z = 10.4; $("#ldI").style.width = "100%"; setTimeout(() => { $("#load").hidden = true; $("#load").style.display = "none"; window.AR_READY = true; if (IN_LOBBY) { const h = host(); if (h.ready) h.ready(); } else { $("#start").hidden = false; $("#go").focus(); } }, 150); kick(); });
  $("#go").onclick = () => { audio(); $("#start").hidden = true; setKeys(); cv.requestPointerLock && Promise.resolve(cv.requestPointerLock()).catch(() => {}); };
  setKeys(); hudT();

  // ================= GLOWFIN LOBBY HOOKUP =================
  // ---- the cabinets and the claw: the Boardwalk's little game engine (moved inside with the cabinets) ----
  const ARC = {
    "REEF RACER": { col: "#3fe0e8", help: "← → to change lanes. Dodge the rocks, grab the shells.", per: 150,
      init: (S) => Object.assign(S, { lane: 1, px: 240, sp: 160, ob: [], tt: 0, sc: 0 }),
      step: (S, dt, K, P) => { if (P.ArrowLeft || P.KeyA) S.lane = Math.max(0, S.lane - 1); if (P.ArrowRight || P.KeyD) S.lane = Math.min(2, S.lane + 1); S.px += (140 + S.lane * 100 - S.px) * Math.min(1, dt * 14); S.sp += dt * 9; S.sc += dt * S.sp * 0.25; S.tt -= dt;
        if (S.tt <= 0) { S.tt = Math.max(0.35, 1.1 - S.sp / 900); const l = Math.floor(Math.random() * 3); S.ob.push({ l, y: -30, sh: Math.random() < 0.25 }); }
        S.ob.forEach((o) => (o.y += S.sp * dt)); S.ob = S.ob.filter((o) => { if (o.y > 290 && o.y < 330 && o.l === S.lane) { if (o.sh) { S.sc += 120; return false; } S.over = true; } return o.y < 380; }); },
      draw: (g, S) => { g.fillStyle = "#123a6a"; g.fillRect(0, 0, 480, 360); g.fillStyle = "#3a4a6a"; g.fillRect(90, 0, 300, 360); g.fillStyle = "#ffffff"; const off = (S.sc * 2) % 40; [190, 290].forEach((x) => { for (let y = -40 + off; y < 360; y += 40) g.fillRect(x - 2, y, 4, 22); });
        S.ob.forEach((o) => { const x = 140 + o.l * 100; if (o.sh) { g.fillStyle = "#ffd0e0"; g.beginPath(); g.arc(x, o.y, 14, Math.PI, 0); g.lineTo(x, o.y + 12); g.fill(); } else { g.fillStyle = "#6a6258"; g.beginPath(); g.ellipse(x, o.y, 30, 20, 0, 0, 7); g.fill(); g.fillStyle = "#8a8278"; g.beginPath(); g.ellipse(x - 8, o.y - 6, 12, 7, 0, 0, 7); g.fill(); } });
        g.fillStyle = "#3fe0e8"; g.fillRect(S.px - 18, 290, 36, 46); g.fillStyle = "#14151a"; g.fillRect(S.px - 13, 298, 26, 12); g.fillStyle = "#ff5b5b"; g.fillRect(S.px - 18, 330, 8, 6); g.fillRect(S.px + 10, 330, 8, 6); } },
    "STAR BLASTER": { col: "#ff5bd0", help: "← → to move, Space to fire. 60 seconds, 3 ships.", per: 200,
      init: (S) => Object.assign(S, { x: 240, sh: [], en: [], cd: 0, sc: 0, lives: 3, time: 60, wave: 0, dir: 1, eb: [], inv: 0 }),
      step: (S, dt, K, P) => { const spawn = () => { S.wave++; for (let r = 0; r < 3; r++) for (let c = 0; c < 8; c++) S.en.push({ x: 60 + c * 48, y: 40 + r * 34, t: r }); S.dir = 1; };
        if (!S.en.length) spawn(); S.time -= dt; if (S.time <= 0) S.over = true; S.inv = Math.max(0, S.inv - dt);
        if (K.ArrowLeft || K.KeyA) S.x -= 260 * dt; if (K.ArrowRight || K.KeyD) S.x += 260 * dt; S.x = Math.max(20, Math.min(460, S.x)); S.cd -= dt; if ((K.Space || K.ArrowUp) && S.cd <= 0) { S.sh.push({ x: S.x, y: 318 }); S.cd = 0.28; }
        S.sh.forEach((s) => (s.y -= 420 * dt)); S.sh = S.sh.filter((s) => s.y > -10);
        const sp = (38 + S.wave * 10) * dt * S.dir; let edge = false; S.en.forEach((e) => { e.x += sp; if (e.x < 18 || e.x > 462) edge = true; }); if (edge) { S.dir *= -1; S.en.forEach((e) => (e.y += 12)); }
        if (Math.random() < dt * (0.8 + S.wave * 0.3) && S.en.length) { const e = S.en[Math.floor(Math.random() * S.en.length)]; S.eb.push({ x: e.x, y: e.y }); }
        S.eb.forEach((b) => (b.y += 200 * dt)); S.eb = S.eb.filter((b) => { if (b.y > 312 && b.y < 340 && Math.abs(b.x - S.x) < 16 && !S.inv) { S.lives--; S.inv = 1.5; if (S.lives <= 0) S.over = true; return false; } return b.y < 370; });
        S.en = S.en.filter((e) => { const h = S.sh.find((s) => Math.abs(s.x - e.x) < 16 && Math.abs(s.y - e.y) < 14); if (h) { h.y = -99; S.sc += 100; return false; } if (e.y > 300) { S.over = true; } return true; }); },
      draw: (g, S) => { g.fillStyle = "#1a0a3a"; g.fillRect(0, 0, 480, 360); g.fillStyle = "#ffffff"; for (let i = 0; i < 40; i++) g.fillRect((i * 97) % 480, (i * 53 + S.time * 20) % 360, 2, 2);
        S.en.forEach((e) => { g.fillStyle = ["#ffd84a", "#7cff7a", "#3fe0e8"][e.t]; g.fillRect(e.x - 14, e.y - 8, 28, 16); g.fillStyle = "#1a0a3a"; g.fillRect(e.x - 8, e.y - 3, 5, 5); g.fillRect(e.x + 3, e.y - 3, 5, 5); });
        g.fillStyle = "#ffffff"; S.sh.forEach((s) => g.fillRect(s.x - 2, s.y - 8, 4, 12)); g.fillStyle = "#ff6a5a"; S.eb.forEach((b) => g.fillRect(b.x - 2, b.y, 4, 10));
        if (!S.inv || Math.floor(S.inv * 10) % 2) { g.fillStyle = "#ff5bd0"; g.beginPath(); g.moveTo(S.x, 310); g.lineTo(S.x + 18, 340); g.lineTo(S.x - 18, 340); g.fill(); }
        g.fillStyle = "#ffffff"; g.font = `600 13px ${FONT}`; g.textAlign = "right"; g.fillText(`${"▲".repeat(Math.max(0, S.lives))}  ${Math.ceil(Math.max(0, S.time))}s`, 470, 352); g.textAlign = "left"; } },
    "CORAL QUEST": { col: "#ffd84a", help: "← → to move the paddle. Break every coral block. 3 balls.", per: 150,
      init: (S) => { Object.assign(S, { px: 240, bx: 240, by: 300, vx: 150, vy: -240, sc: 0, lives: 3, lv: 1, br: [] }); S.fill = () => { S.br = []; const C = ["#ff6fa8", "#ff8a4a", "#ffd84a", "#7cdf8a", "#3fe0e8"]; for (let r = 0; r < 5; r++) for (let c = 0; c < 10; c++) S.br.push({ x: 24 + c * 44, y: 40 + r * 20, c: C[r] }); }; S.fill(); },
      step: (S, dt, K) => { if (K.ArrowLeft || K.KeyA) S.px -= 380 * dt; if (K.ArrowRight || K.KeyD) S.px += 380 * dt; S.px = Math.max(40, Math.min(440, S.px));
        S.bx += S.vx * dt; S.by += S.vy * dt; if (S.bx < 6 || S.bx > 474) { S.vx *= -1; S.bx = Math.max(6, Math.min(474, S.bx)); } if (S.by < 6) { S.vy = Math.abs(S.vy); }
        if (S.by > 322 && S.by < 334 && Math.abs(S.bx - S.px) < 46 && S.vy > 0) { S.vy = -Math.abs(S.vy); S.vx = (S.bx - S.px) * 6; }
        if (S.by > 370) { S.lives--; if (S.lives <= 0) S.over = true; S.bx = S.px; S.by = 300; S.vx = 150; S.vy = -240 - S.lv * 30; }
        const hit = S.br.findIndex((b) => S.bx > b.x - 2 && S.bx < b.x + 42 && S.by > b.y - 2 && S.by < b.y + 18); if (hit >= 0) { S.br.splice(hit, 1); S.vy *= -1; S.sc += 50; if (!S.br.length) { S.lv++; S.sc += 500; S.fill(); S.vy = -240 - S.lv * 30; S.by = 300; } } },
      draw: (g, S) => { g.fillStyle = "#3a1030"; g.fillRect(0, 0, 480, 360); S.br.forEach((b) => { g.fillStyle = b.c; g.beginPath(); g.roundRect ? g.roundRect(b.x, b.y, 40, 16, 6) : g.rect(b.x, b.y, 40, 16); g.fill(); });
        g.fillStyle = "#ffd84a"; g.fillRect(S.px - 44, 326, 88, 10); g.fillStyle = "#ffffff"; g.beginPath(); g.arc(S.bx, S.by, 6, 0, 7); g.fill(); g.font = `600 13px ${FONT}`; g.textAlign = "right"; g.fillText(`${"●".repeat(Math.max(0, S.lives))}`, 470, 352); g.textAlign = "left"; } },
    "DEEP DIVE": { col: "#7cff7a", help: "Space (or click) to swim up. Slip between the jellyfish.", per: 1, tix: (S) => Math.min(50, S.gaps * 3),
      init: (S) => Object.assign(S, { y: 160, v: 0, cols: [], tt: 0.6, sc: 0, gaps: 0 }),
      step: (S, dt, K, P) => { if (P.Space || P.ArrowUp || P.KeyW || P.click) S.v = -220; S.v += 560 * dt; S.y += S.v * dt; if (S.y < 10 || S.y > 350) S.over = true;
        S.tt -= dt; if (S.tt <= 0) { S.tt = 1.55; S.cols.push({ x: 500, gy: 80 + Math.random() * 190, ok: false }); }
        S.cols.forEach((c) => { c.x -= 130 * dt; if (!c.ok && c.x < 100) { c.ok = true; S.gaps++; S.sc = S.gaps * 100; } if (Math.abs(c.x - 100) < 26 && Math.abs(S.y - c.gy) > 58) S.over = true; }); S.cols = S.cols.filter((c) => c.x > -40); },
      draw: (g, S) => { const gr = g.createLinearGradient(0, 0, 0, 360); gr.addColorStop(0, "#0a3a5a"); gr.addColorStop(1, "#020a18"); g.fillStyle = gr; g.fillRect(0, 0, 480, 360);
        S.cols.forEach((c) => { g.fillStyle = "rgba(255,140,220,.85)"; for (let y = 10; y < 360; y += 34) { if (Math.abs(y - c.gy) < 72) continue; g.beginPath(); g.arc(c.x, y, 15, Math.PI, 0); g.fill(); g.fillRect(c.x - 12, y, 3, 14); g.fillRect(c.x - 2, y, 3, 16); g.fillRect(c.x + 8, y, 3, 13); } });
        g.fillStyle = "#7cff7a"; g.beginPath(); g.ellipse(100, S.y, 18, 10, Math.max(-0.5, Math.min(0.5, S.v / 500)), 0, 7); g.fill(); g.beginPath(); g.moveTo(82, S.y); g.lineTo(70, S.y - 9); g.lineTo(70, S.y + 9); g.fill(); g.fillStyle = "#111"; g.beginPath(); g.arc(108, S.y - 3, 2.5, 0, 7); g.fill(); } },
    "GRAB A FISH": { col: "#ff5bd0", claw: true, help: "Hold → to slide the claw over a fish, then Space to drop it. 15 seconds.", per: 0,
      init: (S) => { const PC = ["#ff6fa8", "#3fe0e8", "#ffd84a", "#9b7bff", "#4AC37A", "#ff8a4a"]; Object.assign(S, { cx: 40, cy: 50, ph: "move", time: 15, fish: [], got: null, sc: 0 }); for (let k = 0; k < 9; k++) S.fish.push({ x: 70 + k * 38 + (Math.random() - 0.5) * 14, y: 300 - (k % 3) * 8, c: PC[k % 6] }); },
      step: (S, dt, K, P) => { if (S.ph === "move") { S.time -= dt; if (K.ArrowRight || K.KeyD) S.cx = Math.min(400, S.cx + 120 * dt); if (K.ArrowLeft || K.KeyA) S.cx = Math.max(40, S.cx - 120 * dt); if (P.Space || P.ArrowDown || P.click || S.time <= 0) S.ph = "down"; }
        else if (S.ph === "down") { S.cy += 160 * dt; if (S.cy >= 288) { const f = S.fish.reduce((b, f) => (Math.abs(f.x - S.cx) < Math.abs((b || { x: 1e9 }).x - S.cx) ? f : b), null); const d = f ? Math.abs(f.x - S.cx) : 99; if (f && (d < 7 || (d < 16 && Math.random() < 0.6))) { S.got = f; S.fish.splice(S.fish.indexOf(f), 1); } S.ph = "up"; } }
        else if (S.ph === "up") { S.cy -= 140 * dt; if (S.got) { S.got.x = S.cx; S.got.y = S.cy + 22; if (S.cy < 170 && !S.slip) { S.slip = true; if (Math.random() < 0.2) { S.fish.push(Object.assign(S.got, { y: 300 })); S.got = null; } } } if (S.cy <= 50) S.ph = "home"; }
        else if (S.ph === "home") { S.cx -= 140 * dt; if (S.got) { S.got.x = S.cx; S.got.y = S.cy + 22; } if (S.cx <= 40) { S.over = true; S.win = !!S.got; } } },
      draw: (g, S) => { g.fillStyle = "#2a0a20"; g.fillRect(0, 0, 480, 360); g.fillStyle = "rgba(223,246,255,.08)"; g.fillRect(20, 20, 440, 320); g.fillStyle = "#111219"; g.fillRect(20, 310, 60, 30); g.fillStyle = "#ffffff"; g.font = `600 11px ${FONT}`; g.fillText("PRIZE", 30, 330);
        const fish = (f) => { g.fillStyle = f.c; g.beginPath(); g.ellipse(f.x, f.y, 17, 10, 0, 0, 7); g.fill(); g.beginPath(); g.moveTo(f.x - 15, f.y); g.lineTo(f.x - 27, f.y - 9); g.lineTo(f.x - 27, f.y + 9); g.fill(); g.fillStyle = "#111"; g.beginPath(); g.arc(f.x + 8, f.y - 3, 2, 0, 7); g.fill(); };
        S.fish.forEach(fish); g.strokeStyle = "#cfd6df"; g.lineWidth = 2; g.beginPath(); g.moveTo(S.cx, 20); g.lineTo(S.cx, S.cy); g.stroke(); g.fillStyle = "#cfd6df"; g.fillRect(S.cx - 8, S.cy - 4, 16, 8); const op = S.ph === "move" || S.ph === "down" ? 10 : 4;
        g.beginPath(); g.moveTo(S.cx - 6, S.cy + 3); g.lineTo(S.cx - 6 - op, S.cy + 20); g.moveTo(S.cx + 6, S.cy + 3); g.lineTo(S.cx + 6 + op, S.cy + 20); g.stroke(); if (S.got) fish(S.got);
        g.fillStyle = "#ffffff"; g.font = `600 13px ${FONT}`; g.textAlign = "right"; if (S.ph === "move") g.fillText(Math.ceil(Math.max(0, S.time)) + "s", 470, 352); g.textAlign = "left"; } } };
  const CAB = { k: {}, game: null };
  function closeCab() { if (CAB.game) CAB.game.stop = true; CAB.game = null; CAB.k = {}; $("#cab").hidden = true; cv.focus && cv.focus(); }
  function playCab(name) { const D = ARC[name]; if (!D) return;
    const start = () => { if (!payToken()) { closeCab(); return; } if (document.pointerLockElement) document.exitPointerLock(); Object.keys(K).forEach((k) => (K[k] = false));
      $("#cabCard").innerHTML = `<div class="phead"><b style="font-size:18px;color:${D.col}">${name}</b><span class="note">1 token a game · <b id="gK">${ME.tokens}</b> tokens · Esc to close</span></div>
      <canvas id="gC" width="480" height="360" aria-label="${name}"></canvas><div class="note" id="gH">${D.help}</div>
      <div id="gEnd" hidden style="display:flex;gap:8px;justify-content:flex-end;flex-wrap:wrap"><button class="btn alt" id="gX" type="button">Done</button><button class="btn" id="gA" type="button">Play again (1 token)</button></div>`;
      $("#cab").hidden = false;
      const c2 = $("#gC"), g = c2.getContext("2d"), St = {}, inst = { stop: false }; CAB.game = inst; CAB.k = {}; D.init(St); let lt = performance.now(), prev = {}, click = false; c2.onpointerdown = () => (click = true);
      const loop = (now) => { if (inst.stop) return; const dt = Math.min(0.05, (now - lt) / 1000); lt = now; const Kk = CAB.k, Pp = {}; Object.keys(Kk).forEach((k) => { if (Kk[k] && !prev[k]) Pp[k] = 1; }); prev = Object.assign({}, Kk); if (click) { Pp.click = 1; click = false; }
        if (!St.over) D.step(St, dt, Kk, Pp); D.draw(g, St); g.fillStyle = "#ffffff"; g.font = `700 14px ${FONT}`; g.textAlign = "left"; if (!D.claw) g.fillText("SCORE " + Math.floor(St.sc), 10, 20);
        if (St.over) { finish(St, g); return; } requestAnimationFrame(loop); };
      requestAnimationFrame(loop); };
    const finish = (St, g) => { CAB.game = null; let msg, sub;
      if (D.claw) { if (St.win) { ME.prizes.push("Plush fish"); hudT(); ding(3); msg = "You got one!"; sub = "A plush fish, it's in your prizes."; } else { msg = "So close!"; sub = "The claw came up empty. Try again?"; } }
      else { const tk = D.tix ? D.tix(St) : Math.min(50, Math.floor(St.sc / D.per)); const sc = Math.floor(St.sc); if (sc > (ME.best[name] | 0)) ME.best[name] = sc; ME.tickets += tk; hudT(); if (tk) ding(tk >= 20 ? 3 : 1); msg = "GAME OVER"; sub = `Score ${sc} · you won ${tk} ticket${tk === 1 ? "" : "s"} · best ${ME.best[name] | 0}`; }
      g.fillStyle = "rgba(5,7,16,.72)"; g.fillRect(0, 0, 480, 360); g.fillStyle = "#ffffff"; g.textAlign = "center"; g.font = `800 34px ${FONT}`; g.fillText(msg, 240, 160); g.font = `600 16px ${FONT}`; g.fillText(sub, 240, 196); g.textAlign = "left";
      $("#gK").textContent = ME.tokens; $("#gEnd").hidden = false; $("#gA").onclick = start; $("#gX").onclick = closeCab; $("#gA").focus(); };
    start(); }

  // ---- other people in the arcade: the same Boardwalk Toy Blocks people, with their name over their head ----
  const PEOPLE = new Map();
  const nameTag = (name, col) => { const t = textTex([[name, 46, "#ffffff", 700, 0.5]], { w: 512, h: 96 }); const g = t.userData.g; g.clearRect(0, 0, 512, 96); g.font = `700 46px ${FONT}`; const w = Math.min(500, g.measureText(name).width + 48); g.fillStyle = "rgba(7,8,26,.82)"; g.beginPath(); g.roundRect ? g.roundRect(256 - w / 2, 8, w, 80, 40) : g.rect(256 - w / 2, 8, w, 80); g.fill(); g.strokeStyle = col; g.lineWidth = 5; g.stroke(); g.fillStyle = "#ffffff"; g.textAlign = "center"; g.textBaseline = "middle"; g.fillText(name, 256, 50); t.needsUpdate = true;
    const s = new T.Sprite(new T.SpriteMaterial({ map: t, depthTest: true, transparent: true, toneMapped: false })); s.scale.set(1.1, 0.21, 1); return s; };
  { const warm = nameTag("Glowfin", "#3FE0E8"); warm.position.set(0, -4, 0); S.add(warm); } // under the floor: builds the name tag shader while loading, not when someone walks in
  function setPeople(list) {
    const seen = new Set();
    (list || []).forEach((p) => {
      const id = String(p.id); seen.add(id);
      const col = /^#[0-9a-f]{6}$/i.test(p.color || "") ? p.color : "#7AA7FF", nm = String(p.name || "Someone").slice(0, 18);
      let o = PEOPLE.get(id);
      if (o && (o.color !== col || o.name !== nm)) { S.remove(o.g); PEOPLE.delete(id); o = null; }
      if (!o) { const pp = person(col, +p.x || 0, +p.z || 0, +p.yaw || 0); const tag = nameTag(nm, col); tag.position.y = 2.05; pp.g.add(tag); o = Object.assign(pp, { name: nm, color: col, x: +p.x || 0, z: +p.z || 0, yaw: +p.yaw || 0, w: 0 }); PEOPLE.set(id, o); }
      o.tx = +p.x || 0; o.tz = +p.z || 0; o.tyaw = +p.yaw || 0; o.act = p.act || "";
    });
    PEOPLE.forEach((o, id) => { if (!seen.has(id)) { S.remove(o.g); PEOPLE.delete(id); } });
  }
  function peopleFrame(dt) {
    const k = Math.min(1, dt * 10);
    PEOPLE.forEach((o) => {
      const mv = Math.hypot(o.tx - o.x, o.tz - o.z); o.x += (o.tx - o.x) * k; o.z += (o.tz - o.z) * k;
      let d = o.tyaw - o.yaw; d = Math.atan2(Math.sin(d), Math.cos(d)); o.yaw += d * k;
      o.g.position.set(o.x, 0, o.z); o.g.rotation.y = o.yaw;
      o.w += mv > 0.02 ? dt * 9 : 0; const sw = mv > 0.02 ? Math.sin(o.w) * 0.6 : 0;
      o.legs[0].rotation.x = sw; o.legs[1].rotation.x = -sw;
      const cheer = o.act === "wave" || o.act === "clap" || o.act === "laugh";
      o.arms[0].rotation.x = cheer ? -2.6 + Math.sin(performance.now() / 120) * 0.3 : -sw; o.arms[1].rotation.x = cheer && o.act !== "wave" ? -2.6 : sw;
    });
  }


  // ---- speed: still pieces that share a look are joined into one shape per 8 m square, so the hall draws in far fewer steps.
  // Anything the code keeps hold of (games, people, lights that change colour, screens...) or that moves or changes in a short
  // test run while loading is left alone.
  function staticMerge() {
    const keep = new Set(), live = new Set(), seenV = new Set();
    const walkV = (v, d) => { if (!v || typeof v !== "object" || seenV.has(v) || d > 7) return; seenV.add(v);
      if (v.isObject3D) { if (v !== S) keep.add(v); return; }
      if (v.isMaterial) { live.add(v); return; }
      if (v.isTexture || v.isBufferGeometry || ArrayBuffer.isView(v) || v instanceof HTMLElement || v instanceof CanvasRenderingContext2D) return;
      for (const k in v) { let x; try { x = v[k]; } catch (e) { continue; } walkV(x, d + 1); } };
    [SR, CP, R3, R4, R5, ME, CAB, CLAW, FOUNT, PILL, HANG, BALL2, CABS, NPC, HELD, PAPER, LIGHTS, PEOPLE, REEL, CH].forEach((o) => walkV(o, 0));
    keep.forEach((o) => o.traverse((q) => { if (q.isMesh && keep.has(q)) [].concat(q.material).forEach((m) => live.add(m)); }));
    // a piece is joined in the space of the nearest thing the code moves (or the hall itself), so it still goes along with it
    const anchorOf = (o) => { for (let a = o.parent; a; a = a.parent) if (a === S || keep.has(a)) return a; return null; };
    const OK = { MeshBasicMaterial: 1, MeshLambertMaterial: 1, MeshPhongMaterial: 1 };
    const cand = [];
    S.traverse((o) => { if (!o.isMesh || o.isInstancedMesh || o.isSkinnedMesh || keep.has(o) || !o.geometry || !o.geometry.isBufferGeometry) return; const m = o.material;
      if (!m || Array.isArray(m) || live.has(m) || !OK[m.type] || m.transparent || !m.depthWrite || m.vertexColors || m.emissiveMap || m.alphaMap || m.envMap || m.lightMap || m.aoMap || m.normalMap || m.alphaTest || m.polygonOffset) return;
      const an = anchorOf(o); if (!an) return; let vis = o.visible; for (let a = o.parent; a && a !== an; a = a.parent) if (!a.visible) vis = false; if (!vis) return;
      if (o.geometry.morphAttributes && Object.keys(o.geometry.morphAttributes).length) return; cand.push({ o, an }); });
    // a short run of every moving part: whatever changed is left alone
    const rel = new T.Matrix4(), inv = new T.Matrix4();
    const relOf = (o, an) => { S.updateMatrixWorld(true); return an === S ? rel.copy(o.matrixWorld) : rel.copy(inv.copy(an.matrixWorld).invert()).multiply(o.matrixWorld); };
    S.updateMatrixWorld(true);
    const snap = ({ o, an }) => { const m = o.material; const r = an === S ? o.matrixWorld : rel.copy(inv.copy(an.matrixWorld).invert()).multiply(o.matrixWorld); let vis = ""; for (let a = o; a && a !== an; a = a.parent) vis += a.visible ? 1 : 0; return r.elements.map((v) => v.toFixed(4)).join() + "|" + vis + "|" + m.uuid + "|" + m.color.getHexString() + (m.emissive ? m.emissive.getHexString() : "") + m.opacity + "|" + (o.parent && o.parent.uuid); };
    const before = cand.map(snap); const sp = { x: P.x, z: P.z };
    for (let i = 0; i < 90; i++) { const now = 1 + i * 2.7, dt = 0.05; try { lanesTick(dt, now); papersTick(dt); npcTick(dt, now); detailTick(dt, now); r3Tick(dt, now); r4Tick(dt, now); r5Tick(dt, now); } catch (e) {} if (i === 45) { P.x = -9.7; P.z = 0.9; } }
    P.x = sp.x; P.z = sp.z; S.updateMatrixWorld(true);
    const still = cand.filter((c, i) => snap(c) === before[i]);
    // group by what they're joined to, by look (everything about the material except its colour, which goes into the shape) and by 8 m square
    const groups = new Map(), wp = new T.Vector3();
    still.forEach((c) => { const o = c.o, m = o.material; o.getWorldPosition(wp);
      const key = [c.an.uuid, m.type, m.map ? m.map.uuid : "", m.emissive ? m.emissive.getHexString() : "", m.emissiveIntensity, m.side, m.shininess, m.specular ? m.specular.getHexString() : "", m.toneMapped, m.fog, m.depthTest, m.flatShading, m.blending, m.wireframe, m.opacity, m.colorWrite, c.an === S ? Math.floor(wp.x / 8) + "," + Math.floor(wp.z / 8) : ""].join("/");
      if (!groups.has(key)) groups.set(key, []); groups.get(key).push(c); });
    let joined = 0, made = 0; const nm = new T.Matrix3(), M = new T.Matrix4();
    groups.forEach((list) => { if (list.length < 2) return; const an = list[0].an, first = list[0].o.material, wantUV = !!first.map;
      const parts = list.map(({ o }) => { let g = o.geometry; if (g.index) g = g.toNonIndexed(); if (!g.attributes.normal) { g = g === o.geometry ? g.clone() : g; g.computeVertexNormals(); } return { o, g }; });
      if (wantUV && parts.some((q) => !q.g.attributes.uv)) return;
      const n = parts.reduce((a, q) => a + q.g.attributes.position.count, 0); const pos = new Float32Array(n * 3), nor = new Float32Array(n * 3), col = new Float32Array(n * 3), uv = wantUV ? new Float32Array(n * 2) : null;
      const v = new T.Vector3(); let at = 0;
      parts.forEach(({ o, g }) => { const P3 = g.attributes.position, N3 = g.attributes.normal, U2 = g.attributes.uv, c = o.material.color; M.copy(relOf(o, an)); nm.getNormalMatrix(M); const flip = M.determinant() < 0, cnt = P3.count;
        for (let i = 0; i < cnt; i++) { const src = flip ? (i % 3 === 1 ? i + 1 : i % 3 === 2 ? i - 1 : i) : i, j = at + i;
          v.fromBufferAttribute(P3, src).applyMatrix4(M); pos[j * 3] = v.x; pos[j * 3 + 1] = v.y; pos[j * 3 + 2] = v.z;
          v.fromBufferAttribute(N3, src).applyMatrix3(nm).normalize(); nor[j * 3] = v.x; nor[j * 3 + 1] = v.y; nor[j * 3 + 2] = v.z;
          col[j * 3] = c.r; col[j * 3 + 1] = c.g; col[j * 3 + 2] = c.b; if (uv) { uv[j * 2] = U2.getX(src); uv[j * 2 + 1] = U2.getY(src); } }
        at += cnt; });
      const geo = new T.BufferGeometry(); geo.setAttribute("position", new T.BufferAttribute(pos, 3)); geo.setAttribute("normal", new T.BufferAttribute(nor, 3)); geo.setAttribute("color", new T.BufferAttribute(col, 3)); if (uv) geo.setAttribute("uv", new T.BufferAttribute(uv, 2)); geo.computeBoundingSphere();
      const mat = first.clone(); mat.color.setRGB(1, 1, 1); mat.vertexColors = true; mat.map = first.map;
      an.add(new T.Mesh(geo, mat)); list.forEach(({ o }) => o.parent.remove(o)); joined += list.length; made++; });
    window.AR_MERGE = { candidates: cand.length, still: still.length, joined, made };
  }

  // ---- what the Lobby page calls ----
  window.GF_ARCADE = {
    me: () => ({ x: +P.x.toFixed(3), z: +P.z.toFixed(3), yaw: +P.yaw.toFixed(3), h: 0, cr: 0, sit: -1 }),
    setPeople,
    onFull() {},
    setGame() {}, hint() {}, // Hide and seek and Tag are played in the Cinema
    arrive() { leaveGame(); closeCab(); $("#prizes").hidden = true; P.x = 0; P.z = 10.4; P.yaw = 0; P.pitch = -0.05; },
    begin() { awake = true; try { window.focus(); } catch (e) {} if (cv.focus) cv.focus({ preventScroll: true }); setKeys(); if (!MUTED) audio(); if (AC && AC.state === "suspended") AC.resume().catch(() => {}); if (cv.requestPointerLock) Promise.resolve(cv.requestPointerLock()).catch(() => {}); kick(); },
    letGo() { awake = false; Object.keys(K).forEach((k) => (K[k] = false)); closeCab(); if (ME.mode !== "walk") leaveGame(); rollSound(0); if (document.pointerLockElement === cv) document.exitPointerLock(); if (AC && AC.state === "running") AC.suspend().catch(() => {}); },
    setFast(fast) { R.setPixelRatio(fast ? 1 : Math.min(devicePixelRatio || 1, 1.5)); resize(); },
    quiet() { MUTED = true; rollSound(0); if (AC) AC.suspend().catch(() => {}); },
  };
  // for the robot checks and the screenshots
  window.AR = { PEOPLE, playCab, closeCab, CAB, USE, R5, R4, R3, SR, CP, ME, P, cam, R, S, render: () => R.render(S, cam), throwBall, startLaneGame, ballStep, cpStep, dropCoin, enterLane, enterPush, leaveGame, walk, gameCam, lanesTick, drawCoins };
})();
