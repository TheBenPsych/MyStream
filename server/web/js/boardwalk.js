/* Glowfin web: the Boardwalk, the Lobby's arrival place (made from the approved preview by make-web.js, see boardwalk.html). */
(() => {
  const T = window.THREE;
  const $ = (s) => document.querySelector(s);
  const IN_LOBBY = window.parent !== window; if (IN_LOBBY) document.body.classList.add("framed");
  if (!T) { $("#nogl").hidden = false; return; }
  // colours are written as sRGB hex; convert so they look the same as on the design pages
  { const sh = T.Color.prototype.setHex, ss = T.Color.prototype.setStyle;
    T.Color.prototype.setHex = function (h) { sh.call(this, h); return this.convertSRGBToLinear(); };
    T.Color.prototype.setStyle = function (v) { if (/^#[0-9a-f]{6}$/i.test(v)) return this.setHex(parseInt(v.slice(1), 16)); ss.call(this, v); return this.convertSRGBToLinear(); }; }

  const stage = $("#stage");
  let renderer;
  try { renderer = new T.WebGLRenderer({ canvas: stage, antialias: true, powerPreference: "high-performance" }); } catch (e) { $("#nogl").hidden = false; return; }
  let pretty = true;
  let prCap = 9; const setPR = () => renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, pretty ? 2 : 1, prCap));
  setPR();
  renderer.outputEncoding = T.sRGBEncoding; renderer.toneMapping = T.ACESFilmicToneMapping; renderer.toneMappingExposure = 1.5;
  const scene = new T.Scene();
  scene.background = new T.Color("#060918");
  scene.fog = new T.FogExp2("#121a3a", 0.0042);
  const camera = new T.PerspectiveCamera(70, 16 / 9, 0.1, 1200); camera.rotation.order = "YXZ";
  // map metres: x along the boardwalk (0..178), y from the shop fronts (0) towards the ocean (14 = railing). z = height.
  const WX = (x) => x - 80, WZ = (y) => y - 7;
  const MAPB = {}, MARQ = {};
  const FONT = '"Lexend", system-ui, sans-serif';

  // ---------- materials and helpers ----------
  const mats = {};
  const lam = (c, e) => mats[c + "|" + (e || "")] || (mats[c + "|" + (e || "")] = new T.MeshLambertMaterial({ color: c, emissive: e || "#000000" }));
  const glow = (c) => mats["g" + c] || (mats["g" + c] = new T.MeshBasicMaterial({ color: c, toneMapped: false }));
  const G = new T.Group(); scene.add(G);
  const SOL = []; // things you can't walk through: [x1,y1,x2,y2]
  function box(x1, y1, x2, y2, z1, z2, mat, o) {
    o = o || {};
    const m = new T.Mesh(new T.BoxGeometry(Math.abs(x2 - x1), z2 - z1, Math.abs(y2 - y1)), typeof mat === "string" ? lam(mat) : mat);
    m.position.set(WX((x1 + x2) / 2), (z1 + z2) / 2, WZ((y1 + y2) / 2)); (o.g || G).add(m);
    if (o.solid && z1 < 1.6) SOL.push([Math.min(x1, x2), Math.min(y1, y2), Math.max(x1, x2), Math.max(y1, y2)]);
    return m;
  }
  function cyl(x, y, z1, z2, r1, r2, mat, seg, o) {
    o = o || {};
    const m = new T.Mesh(new T.CylinderGeometry(r2 === undefined ? r1 : r2, r1, z2 - z1, seg || 12), typeof mat === "string" ? lam(mat) : mat);
    m.position.set(WX(x), (z1 + z2) / 2, WZ(y)); (o.g || G).add(m);
    if (o.solid) SOL.push([x - r1, y - r1, x + r1, y + r1]);
    return m;
  }
  function tex(w, h, paint, rep) {
    const c = document.createElement("canvas"); c.width = w; c.height = h; paint(c.getContext("2d"), w, h);
    const t = new T.CanvasTexture(c); t.encoding = T.sRGBEncoding; t.anisotropy = 4;
    if (rep) { t.wrapS = t.wrapT = T.RepeatWrapping; t.repeat.set(rep[0], rep[1]); }
    return t;
  }
  // a flat picture facing the ocean (+y) unless turned with ry
  function plate(t, x, y, z, w, h, o) {
    o = o || {};
    const mat = new T.MeshBasicMaterial({ map: t, transparent: !!o.alpha, depthWrite: !o.alpha, toneMapped: !!o.tone, side: o.two ? T.DoubleSide : T.FrontSide, blending: o.add ? T.AdditiveBlending : T.NormalBlending });
    const m = new T.Mesh(new T.PlaneGeometry(w, h), mat); m.position.set(WX(x), z, WZ(y)); m.rotation.y = o.ry || 0;
    if (o.floor) m.rotation.set(-Math.PI / 2, 0, o.ry || 0);
    (o.g || G).add(m); return m;
  }
  function textTex(lines, o) {
    o = o || {};
    const w = o.w || 1024, h = o.h || 256;
    return tex(w, h, (g) => {
      if (o.bg) { g.fillStyle = o.bg; g.fillRect(0, 0, w, h); }
      if (o.border) { g.strokeStyle = o.border; g.lineWidth = o.bw || 10; g.strokeRect(o.bw / 2 || 5, o.bw / 2 || 5, w - (o.bw || 10), h - (o.bw || 10)); }
      g.textAlign = o.align || "center"; g.textBaseline = "middle";
      lines.forEach(([s, size, col, wt, yy, glowC]) => {
        g.font = `${wt || 700} ${size}px ${FONT}`;
        const room = w - (o.pad || 40) * 2 - (glowC ? size * 0.5 : 0); let sz = size;
        while (sz > 10 && g.measureText(s).width > room) { sz -= 4; g.font = `${wt || 700} ${sz}px ${FONT}`; }
        if (glowC) { g.shadowColor = glowC; g.shadowBlur = size * 0.45; } else g.shadowBlur = 0;
        g.fillStyle = col; const x = o.align === "left" ? (o.pad || 40) : w / 2;
        g.fillText(s, x, yy * h); if (glowC) g.fillText(s, x, yy * h);
      });
    });
  }
  const neon = (s, col, x, y, z, w, h, o) => plate(textTex([[s, (o && o.size) || 150, "#ffffff", 800, 0.5, col]], { w: 1024, h: Math.round(1024 * h / w) }), x, y, z, w, h, Object.assign({ alpha: true }, o));
  const lights = [];
  // a tube that gets thinner along a curve (palm trunks, stems)
  function taperTube(curve, n, r0, r1, radial) {
    const fr = curve.computeFrenetFrames(n, false), pos = [], uv = [], idx = [];
    for (let i = 0; i <= n; i++) { const t = i / n, p = curve.getPointAt(t), rr = r0 + (r1 - r0) * t, N = fr.normals[i], B = fr.binormals[i];
      for (let j = 0; j <= radial; j++) { const a = j / radial * Math.PI * 2, c = Math.cos(a), sn = Math.sin(a); pos.push(p.x + rr * (c * N.x + sn * B.x), p.y + rr * (c * N.y + sn * B.y), p.z + rr * (c * N.z + sn * B.z)); uv.push(j / radial, t); } }
    for (let i = 0; i < n; i++) for (let j = 0; j < radial; j++) { const a = i * (radial + 1) + j, b = a + radial + 1; idx.push(a, a + 1, b, b, a + 1, b + 1); }
    const g = new T.BufferGeometry(); g.setAttribute("position", new T.Float32BufferAttribute(pos, 3)); g.setAttribute("uv", new T.Float32BufferAttribute(uv, 2)); g.setIndex(idx); g.computeVertexNormals(); return g;
  }
  // a real pretzel shape: two loops and the crossed arms, in the x/y plane, about 1.2 wide at s = 1
  function pretzelGeo(sc, thick) {
    const P = [[-0.44, -0.3, 0], [-0.22, 0.02, 0.03], [0, 0.3, 0.09], [0.15, 0.52, 0.03], [0.38, 0.63, 0], [0.63, 0.42, 0], [0.71, 0.0, 0], [0.53, -0.42, 0], [0, -0.57, 0], [-0.53, -0.42, 0], [-0.71, 0.0, 0], [-0.63, 0.42, 0], [-0.38, 0.63, 0], [-0.15, 0.52, -0.03], [0, 0.3, -0.09], [0.22, 0.02, -0.03], [0.44, -0.3, 0]];
    const c = new T.CatmullRomCurve3(P.map(([x, y, z]) => new T.Vector3(x * sc, y * sc, z * sc)));
    return new T.TubeGeometry(c, 120, (thick || 0.1) * sc, 8, false);
  }
  const PRETZEL_M = new T.MeshLambertMaterial({ color: "#a8602a", emissive: "#2a1205" });
  // a palm tree: curved, ringed trunk that thins out, drooping fronds with leaflets, coconuts
  const barkT = (() => { const c = document.createElement("canvas"); c.width = 64; c.height = 256; const g = c.getContext("2d"); g.fillStyle = "#7a5c3e"; g.fillRect(0, 0, 64, 256); for (let y = 0; y < 256; y += 16) { g.fillStyle = "#5a4029"; g.fillRect(0, y, 64, 5); g.fillStyle = "#94724e"; g.fillRect(0, y + 6, 64, 3); } const t = new T.CanvasTexture(c); t.encoding = T.sRGBEncoding; t.wrapS = t.wrapT = T.RepeatWrapping; t.repeat.set(2, 10); return t; })();
  const frondT = (() => { const c = document.createElement("canvas"); c.width = 512; c.height = 128; const g = c.getContext("2d");
    for (let i = 0; i < 46; i++) { const x = 14 + i * 10.6, len = 54 * Math.sin(Math.min(1, (i + 2) / 46) * Math.PI * 0.92) + 6; g.strokeStyle = `hsl(${118 + (i % 5) * 4},${46 + (i % 3) * 6}%,${26 + (i % 4) * 3}%)`; g.lineWidth = 7 - i * 0.1; g.lineCap = "round";
      g.beginPath(); g.moveTo(x, 64); g.quadraticCurveTo(x + 14, 64 - len * 0.6, x + 22, 64 - len); g.stroke(); g.beginPath(); g.moveTo(x, 64); g.quadraticCurveTo(x + 14, 64 + len * 0.6, x + 22, 64 + len); g.stroke(); }
    g.strokeStyle = "#6b7a3a"; g.lineWidth = 5; g.beginPath(); g.moveTo(0, 64); g.lineTo(512, 64); g.stroke(); const t = new T.CanvasTexture(c); t.encoding = T.sRGBEncoding; return t; })();
  const FROND_M = new T.MeshLambertMaterial({ map: frondT, alphaTest: 0.4, side: T.DoubleSide, emissive: "#061006" });
  function frondGeo(len, wid, droop) {
    const g = new T.PlaneGeometry(len, wid, 14, 2), p = g.attributes.position;
    for (let i = 0; i < p.count; i++) { const x = p.getX(i) + len / 2, u = x / len, y = p.getY(i); p.setXYZ(i, x, droop * (0.55 * u - 1.35 * u * u) * len, y * (1 - 0.55 * u) + Math.abs(y) * 0.25 * u); }
    g.computeVertexNormals(); return g;
  }
  const FRONDS = [frondGeo(2.6, 0.95, 0.55), frondGeo(2.2, 0.85, 0.7), frondGeo(2.9, 1.0, 0.45)];
  function realPalm(x, y, z0, h, leanX, leanY, grp) {
    grp = grp || G;
    const pts = [new T.Vector3(WX(x), z0, WZ(y)), new T.Vector3(WX(x + leanX * 0.15), z0 + h * 0.35, WZ(y + leanY * 0.15)), new T.Vector3(WX(x + leanX * 0.5), z0 + h * 0.7, WZ(y + leanY * 0.5)), new T.Vector3(WX(x + leanX), z0 + h, WZ(y + leanY))];
    const curve = new T.CatmullRomCurve3(pts);
    const trunk = new T.Mesh(taperTube(curve, 24, 0.2, 0.12, 10), new T.MeshLambertMaterial({ map: barkT })); grp.add(trunk);
    const top = pts[3]; const crown = new T.Mesh(new T.SphereGeometry(0.22, 10, 8), lam("#4a5a2a")); crown.position.copy(top); grp.add(crown);
    for (let k = 0; k < 11; k++) { const a = k / 11 * Math.PI * 2 + (x * 1.7 % 1), f = new T.Mesh(FRONDS[k % 3], FROND_M); f.position.copy(top); f.rotation.order = "YZX"; f.rotation.y = a; f.rotation.z = 0.35 + (k % 3) * 0.18; grp.add(f); }
    for (let k = 0; k < 4; k++) { const a = k / 4 * Math.PI * 2 + 0.4, c = new T.Mesh(new T.SphereGeometry(0.11, 8, 6), lam("#5a3a1e")); c.position.set(top.x + Math.cos(a) * 0.2, top.y - 0.2, top.z + Math.sin(a) * 0.2); grp.add(c); }
    return top;
  }
  // a round beam between two world points (map x, map y, height)
  function beam(a, b, r, mat, g) {
    const A = new T.Vector3(WX(a[0]), a[2], WZ(a[1])), B = new T.Vector3(WX(b[0]), b[2], WZ(b[1]));
    const m = new T.Mesh(new T.CylinderGeometry(r, r, A.distanceTo(B), 6), typeof mat === "string" ? lam(mat) : mat);
    m.position.copy(A).add(B).multiplyScalar(0.5); m.quaternion.setFromUnitVectors(new T.Vector3(0, 1, 0), B.clone().sub(A).normalize()); (g || G).add(m); return m;
  }
  const plight = (c, i, d, x, y, z) => { const l = new T.PointLight(c, i, d, 2); l.position.set(WX(x), z, WZ(y)); scene.add(l); lights.push(l); return l; };

  // ---------- sky, moon, stars ----------
  const skyT = tex(16, 512, (g, w, h) => { const gr = g.createLinearGradient(0, 0, 0, h); gr.addColorStop(0, "#02030a"); gr.addColorStop(0.45, "#0a0f2a"); gr.addColorStop(0.5, "#1b2350"); gr.addColorStop(0.52, "#2a2448"); gr.addColorStop(1, "#05060c"); g.fillStyle = gr; g.fillRect(0, 0, w, h); });
  const sky = new T.Mesh(new T.SphereGeometry(900, 32, 16), new T.MeshBasicMaterial({ map: skyT, side: T.BackSide, fog: false, toneMapped: false })); scene.add(sky);
  { const n = 1800, pos = new Float32Array(n * 3); let s = 7;
    const r = () => { s = (s * 16807) % 2147483647; return (s - 1) / 2147483646; };
    for (let i = 0; i < n; i++) { const a = r() * Math.PI * 2, e = 0.06 + Math.pow(r(), 0.8) * 1.4, R = 850; pos[i * 3] = Math.cos(a) * Math.cos(e) * R; pos[i * 3 + 1] = Math.sin(e) * R; pos[i * 3 + 2] = Math.sin(a) * Math.cos(e) * R; }
    const geo = new T.BufferGeometry(); geo.setAttribute("position", new T.BufferAttribute(pos, 3));
    scene.add(new T.Points(geo, new T.PointsMaterial({ color: "#dfe6ff", size: 1.6, sizeAttenuation: false, fog: false, transparent: true, opacity: 0.9 }))); }
  const moonPos = new T.Vector3(WX(40), 150, WZ(620));
  { const mt = tex(256, 256, (g) => { const gr = g.createRadialGradient(128, 128, 0, 128, 128, 128); gr.addColorStop(0, "rgba(255,250,235,1)"); gr.addColorStop(0.33, "rgba(255,248,230,1)"); gr.addColorStop(0.36, "rgba(200,210,255,.35)"); gr.addColorStop(1, "rgba(120,140,255,0)"); g.fillStyle = gr; g.fillRect(0, 0, 256, 256);
      g.fillStyle = "rgba(200,195,180,.35)"; [[110, 100, 14], [150, 140, 10], [120, 150, 8]].forEach(([x, y, r]) => { g.beginPath(); g.arc(x, y, r, 0, 7); g.fill(); }); });
    const moon = new T.Sprite(new T.SpriteMaterial({ map: mt, fog: false, toneMapped: false, depthWrite: false })); moon.position.copy(moonPos); moon.scale.set(150, 150, 1); scene.add(moon); }
  // round 15 (Ben): a second, smaller "moon" in the eastern sky that is really a grey battle station: trench round its middle, a big dish up top, rows of tiny lit windows
  { const dt = tex(512, 512, (g) => { const C = 256, R = 150;
      const hl = g.createRadialGradient(C, C, R * 0.9, C, C, 250); hl.addColorStop(0, "rgba(190,200,230,.28)"); hl.addColorStop(1, "rgba(190,200,230,0)"); g.fillStyle = hl; g.fillRect(0, 0, 512, 512);
      g.save(); g.beginPath(); g.arc(C, C, R, 0, 7); g.clip();
      const sh = g.createRadialGradient(C - 55, C - 60, 10, C, C, R * 1.15); sh.addColorStop(0, "#d4d8de"); sh.addColorStop(0.55, "#9aa0aa"); sh.addColorStop(1, "#3c4048"); g.fillStyle = sh; g.fillRect(0, 0, 512, 512);
      let sd = 3; const rr = () => { sd = (sd * 16807) % 2147483647; return (sd - 1) / 2147483646; };
      for (let k = 0; k < 900; k++) { const x = C - R + rr() * R * 2, y = C - R + rr() * R * 2, w = 3 + rr() * 14, h = 2 + rr() * 5; g.fillStyle = rr() < 0.5 ? "rgba(255,255,255,.10)" : "rgba(0,0,0,.13)"; g.fillRect(x, y, w, h); }
      for (let y = C - R; y < C + R; y += 9) { g.strokeStyle = "rgba(0,0,0,.10)"; g.lineWidth = 1; g.beginPath(); g.moveTo(C - R, y); g.lineTo(C + R, y); g.stroke(); }
      // the trench round the middle, curving a little like a band on a ball
      g.strokeStyle = "rgba(25,28,34,.9)"; g.lineWidth = 9; g.beginPath(); g.ellipse(C, C + 4, R + 2, 22, 0, 0, Math.PI); g.stroke(); g.strokeStyle = "rgba(220,225,232,.35)"; g.lineWidth = 2; g.beginPath(); g.ellipse(C, C - 2, R + 2, 22, 0, 0, Math.PI); g.stroke();
      // the big dish in the upper half
      const dx = C + 50, dy = C - 62, dr = 40; const dg = g.createRadialGradient(dx + 10, dy + 10, 2, dx, dy, dr); dg.addColorStop(0, "#5e646e"); dg.addColorStop(0.7, "#7c828c"); dg.addColorStop(1, "#4a4e56"); g.fillStyle = dg; g.beginPath(); g.arc(dx, dy, dr, 0, 7); g.fill();
      g.strokeStyle = "rgba(20,22,28,.75)"; g.lineWidth = 3; g.beginPath(); g.arc(dx, dy, dr, 0, 7); g.stroke(); [0.62, 0.36].forEach((f) => { g.lineWidth = 1.5; g.beginPath(); g.arc(dx, dy, dr * f, 0, 7); g.stroke(); });
      for (let k = 0; k < 8; k++) { const a = k / 8 * Math.PI * 2; g.lineWidth = 1; g.beginPath(); g.moveTo(dx + Math.cos(a) * dr * 0.36, dy + Math.sin(a) * dr * 0.36); g.lineTo(dx + Math.cos(a) * dr, dy + Math.sin(a) * dr); g.stroke(); }
      g.fillStyle = "#2a2d34"; g.beginPath(); g.arc(dx, dy, 5, 0, 7); g.fill(); g.fillStyle = "rgba(140,255,140,.85)"; g.beginPath(); g.arc(dx, dy, 2.2, 0, 7); g.fill();
      // tiny lit windows, mostly on the night side
      for (let k = 0; k < 260; k++) { const a = rr() * Math.PI * 2, r = Math.sqrt(rr()) * R * 0.97, x = C + Math.cos(a) * r, y = C + Math.sin(a) * r; if (Math.hypot(x - dx, y - dy) < dr + 3) continue; const night = (x - C) + (y - C) > 0; if (!night && rr() < 0.7) continue; g.fillStyle = `rgba(255,${220 + rr() * 30 | 0},170,${0.5 + rr() * 0.5})`; g.fillRect(x, y, 1.6, 1.6); }
      g.restore(); });
    const ds = new T.Sprite(new T.SpriteMaterial({ map: dt, fog: false, toneMapped: false, depthWrite: false })); ds.position.set(WX(80), 640, WZ(7)); ds.scale.set(170, 170, 1);   /* round 17 (Ben): straight above the boardwalk */   /* round 16 (Ben): top centre of the sky, straight out over the sea */ scene.add(ds); window.DEATHMOON = ds; }

  scene.add(new T.HemisphereLight("#8c96d0", "#5a3a20", 0.85));
  const moonL = new T.DirectionalLight("#c8d6ff", 0.7); moonL.position.copy(moonPos); scene.add(moonL, moonL.target);
  // PC look: soft moon shadows in a box that follows you around
  renderer.shadowMap.enabled = true; renderer.shadowMap.type = T.PCFSoftShadowMap;
  moonL.castShadow = true; moonL.shadow.mapSize.set(2048, 2048); moonL.shadow.bias = -0.0008; moonL.shadow.normalBias = 0.04;
  Object.assign(moonL.shadow.camera, { left: -45, right: 45, top: 45, bottom: -45, near: 1, far: 420 }); moonL.shadow.camera.updateProjectionMatrix();
  const MOOND = moonPos.clone().normalize();

  // ---------- the ocean ----------
  const WAVE = { geo: new T.PlaneGeometry(1400, 700, 170, 90) };
  WAVE.geo.rotateX(-Math.PI / 2); WAVE.base = WAVE.geo.attributes.position.array.slice();
  const water = new T.Mesh(WAVE.geo, new T.MeshPhongMaterial({ color: "#0a1d38", specular: "#a9b8e6", shininess: 70, emissive: "#020611" }));
  water.position.set(WX(80), -2.4, WZ(14 + 340)); scene.add(water);
  function waves(t) {
    const p = WAVE.geo.attributes.position.array, b = WAVE.base;
    if (!WAVE.amp) { WAVE.amp = new Float32Array(p.length / 3); for (let i = 0; i < p.length; i += 3) { const u = Math.min(1, Math.max(0, (354 + b[i + 2] - 26) / 60)); WAVE.amp[i / 3] = 0.18 + 0.82 * u * u * (3 - 2 * u); } }
    for (let i = 0; i < p.length; i += 3) { const x = b[i], z = b[i + 2]; p[i + 1] = (Math.sin(x * 0.045 + t * 0.9) * 0.35 + Math.sin(z * 0.06 + t * 1.3 + x * 0.01) * 0.45 + Math.sin((x + z) * 0.11 + t * 2.1) * 0.12) * WAVE.amp[i / 3]; }
    WAVE.geo.attributes.position.needsUpdate = true; WAVE.geo.computeVertexNormals();
  }
  // gentle foam line where the water meets the posts

  // ---------- the boardwalk deck, posts, railing ----------
  const plankT = tex(512, 512, (g) => { g.fillStyle = "#a07a56"; g.fillRect(0, 0, 512, 512); let s = 3; const r = () => { s = (s * 16807) % 2147483647; return (s - 1) / 2147483646; };
    for (let i = 0; i < 16; i++) { g.fillStyle = `hsl(${26 + r() * 8},${32 + r() * 10}%,${36 + r() * 9}%)`; g.fillRect(0, i * 32, 512, 30); g.fillStyle = "rgba(40,22,10,.55)"; g.fillRect(0, i * 32 + 30, 512, 2);
      const cut = r() * 512; g.fillRect(cut, i * 32, 2, 30); g.fillStyle = "rgba(30,24,20,.45)"; [cut - 5, cut + 5].forEach((nx) => { g.fillRect(nx - 1, i * 32 + 7, 3, 3); g.fillRect(nx - 1, i * 32 + 21, 3, 3); }); for (let nx = 64; nx < 512; nx += 128) { g.fillRect(nx, i * 32 + 7, 2, 2); g.fillRect(nx, i * 32 + 22, 2, 2); } for (let k = 0; k < 14; k++) { g.fillStyle = `rgba(0,0,0,${0.05 + r() * 0.08})`; g.fillRect(r() * 512, i * 32 + r() * 30, 30 + r() * 80, 1); } } }, [40, 4]);
  const deckM = new T.MeshLambertMaterial({ map: plankT });
  box(0, 0, 178, 14, -0.3, 0, deckM);
  const pierT = plankT.clone(); pierT.needsUpdate = true; pierT.repeat.set(2, 7); pierT.rotation = Math.PI / 2;
  box(146, 14, 154, 44, -0.3, 0, new T.MeshLambertMaterial({ map: pierT }));
  const grassT = tex(256, 256, (g) => { g.fillStyle = "#2c4a2a"; g.fillRect(0, 0, 256, 256); for (let i = 0; i < 2600; i++) { g.fillStyle = `hsl(${95 + Math.random() * 30},${30 + Math.random() * 20}%,${16 + Math.random() * 14}%)`; g.fillRect(Math.random() * 256, Math.random() * 256, 2, 3 + Math.random() * 4); } }, [140, 60]);
  const grassM = new T.MeshLambertMaterial({ map: grassT, emissive: "#0b140a" });
  box(-300, -260, 178, 0, -0.6, -0.01, grassM); box(178, -260, 520, -30, -0.6, -0.01, grassM); // land behind the shops
  for (let x = 2; x < 178; x += 4) { cyl(x, 13.8, -2.6, -0.3, 0.16, 0.16, "#3b2c20", 6); cyl(x, 0.3, -2.6, -0.3, 0.16, 0.16, "#3b2c20", 6); }
  for (let y = 16; y < 44; y += 4) { cyl(146.3, y, -2.6, -0.3, 0.16, 0.16, "#3b2c20", 6); cyl(153.7, y, -2.6, -0.3, 0.16, 0.16, "#3b2c20", 6); }
  const railM = lam("#2f86a8");
  function railX(x1, x2, y) { for (let x = x1; x <= x2 + 0.01; x += 2) box(x - 0.06, y - 0.06, x + 0.06, y + 0.06, 0, 1.05, railM); box(x1, y - 0.07, x2, y + 0.07, 1.0, 1.1, railM); box(x1, y - 0.03, x2, y + 0.03, 0.55, 0.6, railM); SOL.push([x1, y - 0.1, x2, y + 0.1]); }
  function railY(y1, y2, x) { for (let y = y1; y <= y2 + 0.01; y += 2) box(x - 0.06, y - 0.06, x + 0.06, y + 0.06, 0, 1.05, railM); box(x - 0.07, y1, x + 0.07, y2, 1.0, 1.1, railM); box(x - 0.03, y1, x + 0.03, y2, 0.55, 0.6, railM); SOL.push([x - 0.1, y1, x + 0.1, y2]); }
  { const pts = [], caps = []; const runX = (x1, x2, y) => { for (let x = x1 + 0.25; x < x2; x += 0.25) if (Math.abs(((x - x1) % 2)) > 0.1 && Math.abs(((x - x1) % 2) - 2) > 0.1) pts.push([x, y]); for (let x = x1; x <= x2 + 0.01; x += 2) caps.push([x, y]); };
    const runY = (y1, y2, x) => { for (let y = y1 + 0.25; y < y2; y += 0.25) if (Math.abs(((y - y1) % 2)) > 0.1 && Math.abs(((y - y1) % 2) - 2) > 0.1) pts.push([x, y]); for (let y = y1; y <= y2 + 0.01; y += 2) caps.push([x, y]); };
    runX(0, 146, 13.9); runX(154, 178, 13.9); runY(13.9, 29.2, 146.1); runY(30.8, 42, 146.1); runY(13.9, 42, 153.9); runY(12.8, 13.9, 0.1); runY(0, 4.6, 177.9); runY(7.4, 13.9, 177.9); runX(146.1, 153.9, 43.9);
    const bm = new T.InstancedMesh(new T.BoxGeometry(0.03, 0.4, 0.03), railM, pts.length), d = new T.Object3D(); pts.forEach(([x, y], i) => { d.position.set(WX(x), 0.8, WZ(y)); d.updateMatrix(); bm.setMatrixAt(i, d.matrix); }); scene.add(bm);
    const cm = new T.InstancedMesh(new T.SphereGeometry(0.075, 10, 8), lam("#e9e2cf"), caps.length); caps.forEach(([x, y], i) => { d.position.set(WX(x), 1.17, WZ(y)); d.updateMatrix(); cm.setMatrixAt(i, d.matrix); }); scene.add(cm); }
  railX(0, 146, 13.9); railX(154, 178, 13.9); railY(13.9, 29.2, 146.1); railY(30.8, 42, 146.1); railY(13.9, 42, 153.9);
  // round 15: a gate in the pier rail down to the marina: two stout posts with lamps, an arch sign, the gate swung open against the rail
  { const gm = lam("#1d6f78"); [29.2, 30.8].forEach((y) => { box(146.0, y - 0.1, 146.2, y + 0.1, 0, 1.45, gm); const c = new T.Mesh(new T.SphereGeometry(0.12, 10, 8), glow("#ffdca0")); c.position.set(WX(146.1), 1.57, WZ(y)); G.add(c); });
    box(146.04, 29.1, 146.16, 30.9, 2.35, 2.45, gm); [29.2, 30.8].forEach((y) => box(146.05, y - 0.05, 146.15, y + 0.05, 1.45, 2.4, gm));
    const smT = textTex([["MARINA", 120, "#ffffff", 800, 0.55]], { w: 512, h: 128, bg: "#1d6f78", border: "#ffffff", bw: 6 }); box(146.07, 29.25, 146.13, 30.75, 1.89, 2.35, gm); [-1, 1].forEach((sd) => { const sg = new T.Mesh(new T.PlaneGeometry(1.5, 0.46), new T.MeshBasicMaterial({ map: smT, toneMapped: false })); sg.position.set(WX(146.1 + sd * 0.035), 2.12, WZ(30)); sg.rotation.y = sd * Math.PI / 2; G.add(sg); });
    // the open gate leaf: hinged on the north post, swung back flat against the rail on the pier side
    const lf = new T.Group(); lf.position.set(WX(146.3), 0, WZ(29.2)); G.add(lf);
    [[0.06, 1.0], [0.06, 0.1]].forEach(([h, y]) => { const b = new T.Mesh(new T.BoxGeometry(0.06, h, 1.45), gm); b.position.set(0, y, -0.78); lf.add(b); });
    [0.05, 0.78, 1.5].forEach((z) => { const b = new T.Mesh(new T.BoxGeometry(0.06, 0.96, 0.06), gm); b.position.set(0, 0.55, -z); lf.add(b); });
    for (let z = 0.3; z < 1.45; z += 0.24) { const b = new T.Mesh(new T.BoxGeometry(0.03, 0.86, 0.03), gm); b.position.set(0, 0.55, -z); lf.add(b); }
    [0.3, 0.85].forEach((y) => { const h = new T.Mesh(new T.CylinderGeometry(0.04, 0.04, 0.12, 8), lam("#8a8f98")); h.position.set(-0.08, y, 0); lf.add(h); }); SOL.push([146.2, 27.7, 146.4, 29.2]); } railY(0, 4.0, 0.1); railY(12.8, 13.9, 0.1); railY(0, 4.6, 177.9); railY(7.4, 13.9, 177.9); railX(146.1, 153.9, 43.9);

function wireMesh(wire, r, col) { const n = wire.length >> 1, m = new T.InstancedMesh(new T.CylinderGeometry(r, r, 1, 4, 1, true), new T.MeshLambertMaterial({ color: col }), n), up = new T.Vector3(0, 1, 0), d = new T.Vector3(), q = new T.Quaternion(), mx = new T.Matrix4(), sc = new T.Vector3(), mid = new T.Vector3(); for (let i = 0; i < n; i++) { const a = wire[i * 2], b = wire[i * 2 + 1]; d.subVectors(b, a); const L = d.length() || 0.001; q.setFromUnitVectors(up, d.normalize()); mid.addVectors(a, b).multiplyScalar(0.5); sc.set(1, L, 1); mx.compose(mid, q, sc); m.setMatrixAt(i, mx); } return m; }
  // ---------- lamps and string lights ----------
  const LAMPS = [];
  function lamp(x, y, tall) {
    const h = tall || 4.2;
    cyl(x, y, 0, 0.35, 0.22, 0.26, "#1d2a24", 8, { solid: 1 }); cyl(x, y, 0.35, h, 0.07, 0.09, "#1d2a24", 8);
    cyl(x, y, h, h + 0.12, 0.2, 0.12, "#1d2a24", 8); cyl(x, y, 0.35, 0.5, 0.15, 0.1, "#1d2a24", 8); cyl(x, y, 1.2, 1.28, 0.12, 0.12, "#2b3d34", 10); cyl(x, y, h - 0.5, h - 0.42, 0.11, 0.11, "#2b3d34", 10);
    for (let k = 0; k < 4; k++) { const a = k / 4 * Math.PI * 2 + 0.4; beam([x + Math.cos(a) * 0.2, y + Math.sin(a) * 0.2, h + 0.12], [x + Math.cos(a) * 0.05, y + Math.sin(a) * 0.05, h + 0.66], 0.012, "#1d2a24"); }
    const bulb = new T.Mesh(new T.SphereGeometry(0.26, 14, 10), glow("#ffdca0")); bulb.position.set(WX(x), h + 0.38, WZ(y)); G.add(bulb);
    const halo = new T.Sprite(new T.SpriteMaterial({ map: haloT, color: "#ffcf8a", transparent: true, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false, opacity: 0.55 })); halo.position.copy(bulb.position); halo.scale.set(2.6, 2.6, 1); G.add(halo);
    cyl(x, y, h + 0.64, h + 0.72, 0.16, 0.05, "#1d2a24", 8);
    LAMPS.push({ x, y, z: h + 0.38 });
  }
  const haloT = tex(128, 128, (g) => { const gr = g.createRadialGradient(64, 64, 0, 64, 64, 64); gr.addColorStop(0, "rgba(255,255,255,1)"); gr.addColorStop(0.25, "rgba(255,255,255,.35)"); gr.addColorStop(1, "rgba(255,255,255,0)"); g.fillStyle = gr; g.fillRect(0, 0, 128, 128); });
  for (let x = 6; x <= 174; x += 12) if (Math.abs(x - 150) > 5) lamp(x, 13.2);
  // PC detail: a hanging flower basket on a curly arm from every boardwalk lamp
  { let sd = 5; const rr = () => { sd = (sd * 16807) % 2147483647; return (sd - 1) / 2147483646; };
    const iron = lam("#1d2a24"), moss = lam("#3a5a2a"), ivy = lam("#2f6a34"), FC = ["#ff6fa8", "#c86bff", "#ffd84a", "#ffffff", "#ff7a3a", "#e0305a"];
    for (let x = 6; x <= 174; x += 12) { if (Math.abs(x - 150) <= 5) continue; const bx = x - 0.85, z = 3.2;
      box(x - 0.9, 13.17, x, 13.23, 3.62, 3.68, iron); const sc = new T.Mesh(new T.TorusGeometry(0.22, 0.025, 5, 14, Math.PI), iron); sc.position.set(WX(x - 0.3), 3.42, WZ(13.2)); sc.rotation.z = Math.PI; G.add(sc);
      [[-0.18, -0.12], [0.18, -0.12], [0, 0.2]].forEach(([dx, dy]) => beam([bx, 13.2, 3.62], [bx + dx, 13.2 + dy, z + 0.02], 0.008, "#2b3138"));
      const bowl = new T.Mesh(new T.SphereGeometry(0.3, 14, 8, 0, Math.PI * 2, Math.PI / 2, Math.PI / 2), moss); bowl.position.set(WX(bx), z, WZ(13.2)); G.add(bowl);
      const top = new T.Mesh(new T.CylinderGeometry(0.29, 0.29, 0.03, 14), lam("#3a2a1c")); top.position.set(WX(bx), z - 0.01, WZ(13.2)); G.add(top);
      for (let k = 0; k < 16; k++) { const a = rr() * Math.PI * 2, r = rr() * 0.28, f = new T.Mesh(new T.SphereGeometry(0.055 + rr() * 0.03, 6, 5), lam(FC[(k + x) % FC.length], "#101010")); f.position.set(WX(bx) + Math.cos(a) * r, z + 0.05 + rr() * 0.1, WZ(13.2) + Math.sin(a) * r); G.add(f); }
      for (let k = 0; k < 7; k++) { const a = k / 7 * Math.PI * 2, L = 0.3 + rr() * 0.35, v = new T.Mesh(new T.BoxGeometry(0.05, L, 0.02), ivy); v.position.set(WX(bx) + Math.cos(a) * 0.28, z - L / 2, WZ(13.2) + Math.sin(a) * 0.28); v.rotation.y = -a; G.add(v); } } }
  // string lights hanging between the lamps
  { const pts = [], wire = []; for (let i = 0; i < LAMPS.length - 1; i++) { const a = LAMPS[i], b = LAMPS[i + 1]; if (b.y !== a.y || b.x - a.x > 13) continue; let prev; for (let k = 0; k <= 14; k++) { const s = k / 14, p = [a.x + (b.x - a.x) * s, a.y, a.z - 0.1 - Math.sin(s * Math.PI) * 0.9]; const v = new T.Vector3(WX(p[0]), p[2] + 0.06, WZ(p[1])); if (k) wire.push(prev, v); prev = v; if (k && k < 14) pts.push(p); } }
    G.add(wireMesh(wire.slice(0, wire.length - (wire.length % 2)), 0.03, "#7a7a86"));
    const im = new T.InstancedMesh(new T.SphereGeometry(0.07, 8, 6), new T.MeshBasicMaterial({ toneMapped: false }), pts.length);
    const cols = ["#ffd27a", "#ff8fb1", "#7ee8ff", "#b8ff9a", "#ffd27a"]; const d = new T.Object3D(), c = new T.Color();
    pts.forEach((p, i) => { d.position.set(WX(p[0]), p[2], WZ(p[1])); d.updateMatrix(); im.setMatrixAt(i, d.matrix); c.set(cols[i % cols.length]); im.setColorAt(i, c); });
    G.add(im); }
  for (let x = 12; x <= 170; x += 26) plight("#ffc98a", 2.0, 22, x, 11.5, 4.5);

  // ---------- benches facing the ocean ----------
  const BENCHES = [];
  function bench(x, y) {
    const wood = lam("#2f9aa0"), iron = lam("#1d4f5a");
    // round 15: no two faces share a plane any more (that was the flicker): frame under the slats, slats stop short of the armrests, legs stop under the frame
    box(x - 0.95, y - 0.25, x + 0.95, y + 0.25, 0.4, 0.43, iron, { solid: 1 });
    for (let k = 0; k < 5; k++) box(x - 0.925, y - 0.245 + k * 0.103, x + 0.925, y - 0.245 + k * 0.103 + 0.083, 0.43, 0.49, wood);
    for (let k = 0; k < 4; k++) box(x - 0.925, y - 0.32, x + 0.925, y - 0.265, 0.56 + k * 0.115, 0.56 + k * 0.115 + 0.09, wood);
    [-0.97, 0.97].forEach((dx) => { box(x + dx - 0.03, y - 0.28, x + dx + 0.03, y + 0.3, 0.62, 0.67, iron); const sc = new T.Mesh(new T.TorusGeometry(0.09, 0.02, 5, 12, Math.PI * 1.5), iron); sc.position.set(WX(x + dx), 0.58, WZ(y + 0.28)); sc.rotation.y = Math.PI / 2; G.add(sc); box(x + dx - 0.028, y + 0.215, x + dx + 0.028, y + 0.265, 0.41, 0.62, iron); });
    box(x - 0.12, y - 0.345, x + 0.12, y - 0.333, 0.8, 0.86, lam("#d6a84a", "#3a2a06"));
    [-0.9, 0.9].forEach((dx) => { box(x + dx - 0.04, y - 0.29, x + dx + 0.04, y + 0.24, 0, 0.4, iron); box(x + dx - 0.04, y - 0.335, x + dx + 0.04, y - 0.275, 0.4, 1.0, iron); });
    BENCHES.push({ x, y });
  }
  for (let x = 12; x <= 168; x += 12) if (Math.abs(x - 150) > 5) bench(x, 12.3);

  // ---------- palms in round planters, set out from the shop walls ----------
  const PLANTERS = [];
  function palm(x, y) {
    const st = lam("#c9bba3"), dk = lam("#9c8f78");
    cyl(x, y, 0, 0.55, 0.72, 0.62, st, 16, { solid: 1 }); cyl(x, y, 0.55, 0.64, 0.78, 0.78, dk, 16); const soil = cyl(x, y, 0.58, 0.66, 0.66, 0.66, "#3a2a1c", 16);
    realPalm(x, y, 0.6, 5.6, 0.25, 0.9); PLANTERS.push([x, y]);
  }
  [[36.0, 2.3], [46.9, 2.3], [73.2, 2.1], [86.8, 1.4], [113.0, 2.3], [124.0, 2.3], [140.4, 3.4]].forEach(([x, y]) => palm(x, y));

  // ---------- buildings ----------
  const DOORS = []; // enterable doors: {x, y, name, what, who, act}
  function front(x1, x2, h, depth, col, t) { const m = t ? new T.MeshLambertMaterial({ map: t }) : lam(col); box(x1, -depth, x2, 0, 0, h, m, { solid: 1 }); box(x1 - 0.2, -depth - 0.2, x2 + 0.2, 0.2, h, h + 0.3, lam("#15161c")); }
  function windowLit(x1, x2, z1, z2, col) { box(x1, 0.0, x2, 0.06, z1, z2, glow(col || "#ffcf8a")); box(x1 - 0.12, 0.05, x2 + 0.12, 0.12, z1 - 0.12, z1, lam("#e9e2cf")); }
  function doorSign(x, z, name, what, who) {
    const t = textTex([[name.toUpperCase(), 92, "#ffffff", 800, 0.3], [what, 56, "#b9bdd8", 500, 0.58], [who, 56, "#3FE0E8", 700, 0.84]], { w: 1024, h: 340, bg: "#0b0d1a", border: "#3FE0E8", bw: 12 });
    plate(t, x, 0.25, z, 3.6, 1.2); box(x - 1.86, 0.1, x + 1.86, 0.22, z - 0.66, z + 0.66, lam("#0b0d1a"));
    return t;
  }
  function doors(x, w, h, col, glass) { box(x - w / 2 - 0.15, 0.0, x + w / 2 + 0.15, 0.25, 0, h + 0.15, lam("#15161c")); box(x - w / 2, 0.15, x + w / 2, 0.28, 0, h, glass ? glow(col) : lam(col)); box(x - 0.03, 0.27, x + 0.03, 0.3, 0, h, lam("#15161c")); }

  // Big Crate Warehouse
  { const t = tex(512, 512, (g) => { g.fillStyle = "#56697f"; g.fillRect(0, 0, 512, 512); for (let x = 0; x < 512; x += 16) { g.fillStyle = "rgba(255,255,255,.07)"; g.fillRect(x, 0, 6, 512); g.fillStyle = "rgba(0,0,0,.18)"; g.fillRect(x + 10, 0, 4, 512); } }, [6, 2]);
    front(6, 34, 11, 26, null, t);
    plate(textTex([["BIG CRATE", 230, "#ffffff", 800, 0.36], ["WAREHOUSE", 150, "#ffd84a", 800, 0.78]], { w: 1024, h: 512, bg: "#c8202c" }), 20, 0.1, 8.6, 10, 5);
    box(14, 0, 26, 0.3, 0, 4.4, lam("#3d4a5a")); for (let z = 0.3; z < 4.4; z += 0.3) box(14.2, 0.29, 25.8, 0.33, z, z + 0.05, lam("#2c3644"));
    doors(29.5, 2.6, 2.6, "#9fd3ff", true); plight("#bfe4ff", 1.2, 10, 29.5, 3, 3.2);
    DOORS.push({ x: 29.5, y: 0.6, name: "Big Crate Warehouse", what: "Hide and seek · prop hunt · kart race", key: "warehouse", t: doorSign(29.5, 4.0, "Big Crate Warehouse", "hide and seek · prop hunt · kart race", "Leo is inside") });
    // round 16: the stack now really stacks: two crates side by side, the third sits across both of them (it hung in mid-air before)
    { const crT = tex(128, 128, (g) => { g.fillStyle = "#a57a4a"; g.fillRect(0, 0, 128, 128); for (let k = 0; k < 6; k++) { g.fillStyle = k % 2 ? "rgba(60,30,0,.16)" : "rgba(255,230,180,.08)"; g.fillRect(0, k * 21, 128, 20); } g.strokeStyle = "#6a4a2a"; g.lineWidth = 10; g.strokeRect(5, 5, 118, 118); g.beginPath(); g.moveTo(8, 8); g.lineTo(120, 120); g.stroke(); }), crM = new T.MeshLambertMaterial({ map: crT });
      [9, 10.05].forEach((x) => box(x - 0.5, 0.2, x + 0.5, 1.2, 0, 1.0, crM, { solid: 1 })); const top = box(9.15, 0.3, 9.95, 1.1, 1.0, 1.8, crM); top.rotation.y = 0.12; }
  }
  // Salt & Swirl ice cream (closed)
  function awning(x1, x2, z, colA, colB) {
    const t = tex(256, 64, (g) => { for (let i = 0; i < 8; i++) { g.fillStyle = i % 2 ? colA : colB; g.fillRect(i * 32, 0, 32, 64); } });
    const m = new T.Mesh(new T.PlaneGeometry(x2 - x1, 1.6), new T.MeshLambertMaterial({ map: t, side: T.DoubleSide })); m.position.set(WX((x1 + x2) / 2), z - 0.5, WZ(0.75)); m.rotation.x = -1.05; G.add(m);
    const v = tex(256, 32, (g) => { for (let i = 0; i < 16; i++) { g.fillStyle = i % 2 ? colA : colB; g.beginPath(); g.moveTo(i * 16, 0); g.lineTo(i * 16 + 16, 0); g.lineTo(i * 16 + 8, 30); g.fill(); } });
    plate(v, (x1 + x2) / 2, 1.42, z - 1.0, x2 - x1, 0.3, { alpha: true, tone: true });
  }
  function shop(x1, x2, h, col, name, nCol, sub, aA, aB, win) {
    front(x1, x2, h, 10, col);
    windowLit(x1 + 0.8, x2 - 0.8, 1.0, 2.6, win || "#ffd9a8");
    awning(x1 + 0.3, x2 - 0.3, 3.4, aA, aB);
    neon(name, nCol, (x1 + x2) / 2, 0.12, h - 1.0, x2 - x1 - 0.6, 1.3, { size: 120 });
    plate(textTex([[sub, 70, "#ffffff", 700, 0.5]], { w: 512, h: 128, bg: sub === "OPEN" ? "#1f8f4e" : "#c8202c" }), (x1 + x2) / 2, 0.14, 2.85, 1.2, 0.3);
    SOL.push([x1, -10, x2, 0.15]);
  }
  shop(36.5, 46, 6, "#f3c6d6", "Salt & Swirl", "#ff6fa8", "OPEN", "#ff8fb1", "#fff2f6", "#ffe4ee");
  // Glowfin Cinema
  { front(48, 72, 12.5, 26, "#4a1220");
    for (let x = 49; x < 72; x += 2.3) box(x, 0, x + 0.12, 0.1, 0, 12.5, lam("#3a0d18"));
    box(52, 0, 68, 3.0, 5.0, 7.0, lam("#14151a"));
    plate(textTex([["NOW SHOWING", 70, "#c8202c", 800, 0.22], ["THE LONG ROAD", 110, "#111111", 800, 0.5], ["HIDE & SEEK: THE MOVIE · 9:30", 66, "#111111", 700, 0.8]], { w: 1024, h: 340, bg: "#f4f0e6" }), 60, 3.02, 6.0, 15.2, 1.7);
    const bulbs = []; for (let x = 52.2; x <= 67.9; x += 0.45) bulbs.push([x, 3.05, 7.08], [x, 3.05, 4.92]);
    const im = new T.InstancedMesh(new T.SphereGeometry(0.08, 8, 6), new T.MeshBasicMaterial({ toneMapped: false }), bulbs.length); const d = new T.Object3D();
    bulbs.forEach((b, i) => { d.position.set(WX(b[0]), b[2], WZ(b[1])); d.updateMatrix(); im.setMatrixAt(i, d.matrix); im.setColorAt(i, new T.Color("#ffe6a0")); }); G.add(im);
    MARQ.im = im; MARQ.n = bulbs.length;
    neon("GLOWFIN", "#ff3b6b", 60, 0.15, 10.2, 12, 2.2, { size: 210 });
    doors(60, 4.6, 2.8, "#ffd9a8", true); plight("#ff4a6a", 1.6, 16, 60, 4, 6); plight("#ffd9a8", 1.0, 9, 60, 2.5, 2.5);
    [[52.6, 300], [55.4, 20], [64.6, 200], [67.4, 140]].forEach(([x, hue]) => { box(x - 0.95, 0.0, x + 0.95, 0.14, 0.5, 3.4, lam("#e8b23a")); plate(tex(128, 192, (g) => { g.fillStyle = `hsl(${hue},45%,32%)`; g.fillRect(0, 0, 128, 192); g.fillStyle = `hsl(${hue},55%,16%)`; g.fillRect(0, 110, 128, 82); g.fillStyle = "rgba(255,255,255,.85)"; g.fillRect(16, 150, 96, 8); g.fillRect(28, 166, 72, 6); }), x, 0.16, 1.95, 1.7, 2.7); });
    DOORS.push({ x: 60, y: 0.6, name: "Glowfin Cinema", what: "movies, poster wall, hide and seek", key: "cinema", t: doorSign(60, 3.9, "", "", "") });
    SOL.push([52, 0, 52.2, 3.0], [67.8, 0, 68, 3.0]);
  }
  // the plaza: a three-tier stone fountain with a Glowfin fish on top, real falling water, ripples, coins and lights
  const FOUNT = { cx: 80, cy: 6.8, parts: [] };
  { const cx = 80, cy = 6.8, X = WX(cx), Z = WZ(cy);
    const stoneT = tex(256, 256, (g) => { g.fillStyle = "#cfc6b4"; g.fillRect(0, 0, 256, 256); for (let i = 0; i < 1600; i++) { g.fillStyle = `rgba(${Math.random() < 0.5 ? "255,255,255" : "70,60,50"},${Math.random() * 0.12})`; g.fillRect(Math.random() * 256, Math.random() * 256, 3, 3); } g.fillStyle = "rgba(60,50,40,.25)"; for (let y = 0; y < 256; y += 64) g.fillRect(0, y, 256, 2); }, [4, 1]);
    const stone = new T.MeshLambertMaterial({ map: stoneT, side: T.DoubleSide });
    // round mosaic paving around it
    plate(tex(512, 512, (g) => { g.fillStyle = "#9c8a74"; g.fillRect(0, 0, 512, 512); for (let rr = 250; rr > 0; rr -= 22) { g.strokeStyle = rr % 44 ? "#b9a68a" : "#7d6a55"; g.lineWidth = 10; g.beginPath(); g.arc(256, 256, rr, 0, 7); g.stroke(); } for (let k = 0; k < 24; k++) { const a = k / 24 * Math.PI * 2; g.strokeStyle = "rgba(60,45,30,.35)"; g.lineWidth = 2; g.beginPath(); g.moveTo(256 + Math.cos(a) * 60, 256 + Math.sin(a) * 60); g.lineTo(256 + Math.cos(a) * 250, 256 + Math.sin(a) * 250); g.stroke(); } }), cx, cy, 0.013, 10.4, 10.4, { floor: true, tone: true, alpha: false });
    // basin: an octagonal stone wall you can sit on, open in the middle
    const basin = new T.Mesh(new T.LatheGeometry([[2.38, 0.08], [2.38, 0.62], [2.48, 0.7], [2.86, 0.7], [2.9, 0.62], [2.76, 0.55], [2.76, 0.06], [2.92, 0.0]].map(([a, b]) => new T.Vector2(a, b)), 8), stone); basin.position.set(X, 0, Z); basin.rotation.y = Math.PI / 8; G.add(basin);
    const floorIn = new T.Mesh(new T.CircleGeometry(2.4, 8), lam("#1f5f78")); floorIn.rotation.set(-Math.PI / 2, 0, Math.PI / 8); floorIn.position.set(X, 0.09, Z); G.add(floorIn);
    SOL.push([cx - 2.9, cy - 2.9, cx + 2.9, cy + 2.9]);
    // coins on the bottom
    { const im = new T.InstancedMesh(new T.CylinderGeometry(0.05, 0.05, 0.01, 10), new T.MeshPhongMaterial({ color: "#e0b84a", shininess: 80 }), 40); const d = new T.Object3D(); for (let k = 0; k < 40; k++) { const a = Math.random() * 7, rr = 0.9 + Math.random() * 1.3; d.position.set(X + Math.cos(a) * rr, 0.1, Z + Math.sin(a) * rr); d.rotation.set(Math.random() * 0.3, 0, Math.random() * 0.3); d.updateMatrix(); im.setMatrixAt(k, d.matrix); } G.add(im); }
    // underwater lights
    for (let k = 0; k < 8; k++) { const a = k / 8 * Math.PI * 2 + Math.PI / 8, l = new T.Mesh(new T.SphereGeometry(0.09, 8, 6), glow("#7ef0ff")); l.position.set(X + Math.cos(a) * 2.1, 0.14, Z + Math.sin(a) * 2.1); G.add(l); }
    // the water surface: rippling texture that drifts
    const rippleT = tex(256, 256, (g) => { g.fillStyle = "#1a7fa8"; g.fillRect(0, 0, 256, 256); for (let i = 0; i < 90; i++) { g.strokeStyle = `rgba(200,250,255,${0.08 + Math.random() * 0.18})`; g.lineWidth = 1 + Math.random() * 2; g.beginPath(); const x = Math.random() * 256, y = Math.random() * 256; g.ellipse(x, y, 10 + Math.random() * 30, 3 + Math.random() * 6, Math.random() * 3, 0, Math.PI * 2); g.stroke(); } }, [2, 2]);
    const water = new T.Mesh(new T.CircleGeometry(2.39, 8), new T.MeshPhongMaterial({ map: rippleT, color: "#9fe3ff", emissive: "#063a50", shininess: 120, specular: "#ffffff", transparent: true, opacity: 0.88 })); water.rotation.set(-Math.PI / 2, 0, Math.PI / 8); water.position.set(X, 0.5, Z); G.add(water); FOUNT.ripple = rippleT;
    // pedestal, middle bowl, upper stem, top bowl
    const lathe = (pts, y) => { const m = new T.Mesh(new T.LatheGeometry(pts.map(([a, b]) => new T.Vector2(a, b)), 24), stone); m.position.set(X, y || 0, Z); G.add(m); return m; };
    lathe([[0, 0.08], [0.62, 0.08], [0.6, 0.22], [0.42, 0.34], [0.32, 0.6], [0.28, 1.05], [0.36, 1.2], [0.3, 1.28]]);
    lathe([[0.28, 1.25], [0.5, 1.3], [1.05, 1.45], [1.38, 1.62], [1.42, 1.7], [1.32, 1.72], [1.0, 1.6], [0.3, 1.55], [0, 1.55]]);
    lathe([[0, 1.55], [0.2, 1.6], [0.17, 1.9], [0.14, 2.2], [0.2, 2.3], [0.16, 2.36]]);
    lathe([[0.16, 2.34], [0.3, 2.38], [0.6, 2.5], [0.68, 2.6], [0.6, 2.62], [0.3, 2.52], [0, 2.52]]);
    const wMid = new T.Mesh(new T.CircleGeometry(1.3, 24), water.material); wMid.rotation.x = -Math.PI / 2; wMid.position.set(X, 1.66, Z); G.add(wMid);
    const wTop = new T.Mesh(new T.CircleGeometry(0.6, 20), water.material); wTop.rotation.x = -Math.PI / 2; wTop.position.set(X, 2.58, Z); G.add(wTop);
    // a little Glowfin fish on top, spouting water up out of its mouth
    { const fg = new T.Group(); fg.position.set(X, 2.6, Z); G.add(fg); const fm = new T.MeshPhongMaterial({ color: "#2fb5c8", shininess: 60, emissive: "#06323a" });
      const body = new T.Mesh(new T.SphereGeometry(0.22, 16, 12), fm); body.scale.set(1, 1.15, 0.9); body.position.y = 0.24; fg.add(body);
      const fin = new T.Mesh(new T.ConeGeometry(0.08, 0.2, 8), fm); fin.position.set(0, 0.5, -0.05); fin.rotation.x = -0.4; fg.add(fin);
      const tail = new T.Mesh(new T.ConeGeometry(0.12, 0.2, 4), fm); tail.position.set(0, 0.1, -0.24); tail.rotation.x = -2.0; tail.scale.z = 0.3; fg.add(tail);
      [-0.08, 0.08].forEach((o) => { const e = new T.Mesh(new T.SphereGeometry(0.035, 8, 6), glow("#ffffff")); e.position.set(o, 0.32, 0.18); fg.add(e); }); }
    // falling water sheets: from the top bowl to the middle bowl, and from the middle bowl into the basin
    const sheetT = tex(64, 256, (g) => { g.clearRect(0, 0, 64, 256); for (let i = 0; i < 60; i++) { const x = Math.random() * 64; g.fillStyle = `rgba(230,250,255,${0.2 + Math.random() * 0.5})`; g.fillRect(x, Math.random() * 256, 1 + Math.random() * 2, 20 + Math.random() * 60); } }, [6, 1]);
    const sheetM = new T.MeshBasicMaterial({ map: sheetT, color: "#cfefff", transparent: true, opacity: 0.75, depthWrite: false, side: T.DoubleSide, toneMapped: false });
    const s1 = new T.Mesh(new T.CylinderGeometry(0.68, 0.8, 0.92, 28, 1, true), sheetM); s1.position.set(X, 2.14, Z); G.add(s1);
    const sheet2M = sheetM.clone(); sheet2M.map = sheetT.clone(); sheet2M.map.needsUpdate = true; sheet2M.map.repeat.set(12, 1);
    const s2 = new T.Mesh(new T.CylinderGeometry(1.43, 1.7, 1.2, 40, 1, true), sheet2M); s2.position.set(X, 1.1, Z); G.add(s2);
    FOUNT.sheets = [sheetM.map, sheet2M.map];
    // the jet: droplets shot up from the fish's mouth, falling back into the top bowl
    { const n = 260, geo = new T.BufferGeometry(); geo.setAttribute("position", new T.BufferAttribute(new Float32Array(n * 3), 3));
      const pts = new T.Points(geo, new T.PointsMaterial({ color: "#e6f8ff", size: 0.06, transparent: true, opacity: 0.85, depthWrite: false })); G.add(pts);
      FOUNT.jet = { pts, n, seed: Array.from({ length: n }, () => [Math.random(), Math.random() * Math.PI * 2, 0.6 + Math.random() * 0.4]), X, Z }; }
    // splash rings where the water lands
    FOUNT.rings = []; [[1.55, 0.52, 2.2], [0.75, 1.68, 1.1]].forEach(([rr, y, mx]) => { for (let k = 0; k < 3; k++) { const m = new T.Mesh(new T.RingGeometry(rr, rr + 0.06, 40), new T.MeshBasicMaterial({ color: "#e6f8ff", transparent: true, opacity: 0.5, depthWrite: false, side: T.DoubleSide })); m.rotation.x = -Math.PI / 2; m.position.set(X, y + 0.005, Z); G.add(m); FOUNT.rings.push({ m, base: rr, mx, ph: k / 3 }); } });
    plight("#7ee8ff", 1.0, 8, cx, cy, 1.0);
  }
  function fountFrame(t, dt) {
    FOUNT.ripple.offset.set(t * 0.03, t * 0.021); FOUNT.sheets.forEach((m, i) => (m.offset.y = t * (1.2 + i * 0.3)));
    const j = FOUNT.jet, pos = j.pts.geometry.attributes.position.array;
    for (let i = 0; i < j.n; i++) { const [ph, a, sp] = j.seed[i], life = 1.1, u = ((t / life) + ph) % 1, tt = u * life, v0 = 3.0 * sp, h = 2.95 + v0 * tt - 4.9 * tt * tt, rr = 0.06 + 0.42 * u * sp; pos[i * 3] = j.X + Math.cos(a) * rr; pos[i * 3 + 1] = Math.max(2.58, h); pos[i * 3 + 2] = j.Z + Math.sin(a) * rr; }
    j.pts.geometry.attributes.position.needsUpdate = true;
    FOUNT.rings.forEach((rg) => { const u = (t * 0.6 + rg.ph) % 1; const sc = 1 + u * (rg.mx - rg.base) / rg.base * 0.35; rg.m.scale.set(sc, sc, 1); rg.m.material.opacity = 0.45 * (1 - u); });
  }

  // Harbor Lounge
  { const t = tex(256, 256, (g) => { g.fillStyle = "#1f2f5a"; g.fillRect(0, 0, 256, 256); for (let y = 0; y < 256; y += 20) { for (let x = (y / 20) % 2 ? -10 : 0; x < 256; x += 22) { g.fillStyle = `hsl(222,${35 + Math.random() * 10}%,${20 + Math.random() * 6}%)`; g.fillRect(x + 1, y + 1, 20, 18); } } }, [8, 3]);
    front(88, 112, 9.5, 22, null, t);
    box(88, 0, 88.3, 0.25, 0, 9.5, lam("#e9e2cf")); box(111.7, 0, 112, 0.25, 0, 9.5, lam("#e9e2cf")); box(88, 0, 112, 0.25, 3.6, 3.8, lam("#e9e2cf"));
    neon("HARBOR LOUNGE", "#3fe0e8", 100, 0.15, 7.6, 15, 1.9, { size: 150 });
    [91, 95, 105, 109].forEach((x) => { const r = new T.Mesh(new T.TorusGeometry(0.62, 0.11, 8, 20), lam("#d6a84a")); r.position.set(WX(x), 2.2, WZ(0.12)); G.add(r); const gl = new T.Mesh(new T.CircleGeometry(0.58, 20), glow("#ffcf8a")); gl.position.set(WX(x), 2.2, WZ(0.08)); G.add(gl); });
    [91, 95, 105, 109].forEach((x) => { const r = new T.Mesh(new T.TorusGeometry(0.5, 0.09, 8, 18), lam("#d6a84a")); r.position.set(WX(x), 5.6, WZ(0.12)); G.add(r); const gl = new T.Mesh(new T.CircleGeometry(0.46, 18), glow("#ffcf8a")); gl.position.set(WX(x), 5.6, WZ(0.08)); G.add(gl); });
    doors(100, 3.0, 2.9, "#6b4428", false); [99.3, 100.7].forEach((x) => { const gl = new T.Mesh(new T.CircleGeometry(0.28, 16), glow("#ffcf8a")); gl.position.set(WX(x), 2.0, WZ(0.3)); G.add(gl); });

    plight("#3fe0e8", 1.4, 14, 100, 3.5, 7); plight("#ffcf8a", 1.0, 9, 100, 2.5, 2.6);
    DOORS.push({ x: 100, y: 0.6, name: "Harbor Lounge", what: "pool, games, cards, jukebox", key: "lounge", t: doorSign(100, 4.6, "", "", "") });
  }
  // Tidepool Arcade (closed for repairs) and the Fin Tailor
  shop(114, 123, 5.6, "#20253f", "Tidepool Arcade", "#b06bff", "OPEN", "#6b5bff", "#ff5bd0", "#7fd8ff");
  { doors(118.5, 1.5, 2.3, "#7fd8ff", true); const t = textTex([["", 92, "#ffffff", 800, 0.3]], { w: 1024, h: 340, bg: "#0b0d1a" });
    // the door board (what's inside, who's in there) stands on two posts at the corner, the awning covers the space over the door
    [123.25, 124.75].forEach((x) => cyl(x, 2.2, 0, 2.25, 0.05, 0.05, "#2b3138", 8)); plate(t, 124, 2.23, 1.75, 1.65, 0.55); box(123.15, 2.13, 124.85, 2.2, 1.44, 2.06, lam("#0b0d1a")); SOL.push([123.1, 2.1, 124.9, 2.3]);
    DOORS.push({ x: 118.5, y: 0.6, name: "Tidepool Arcade", what: "skee ball, coin pushers, prizes", key: "arcade", t }); }
  { front(125, 133, 6.8, 12, "#3d2a5c");
    windowLit(125.6, 128.2, 0.9, 3.0, "#ffe9c8"); windowLit(129.8, 132.4, 0.9, 3.0, "#ffe9c8");
    awning(125.3, 132.7, 3.8, "#7a4fb0", "#e8d7ff");
    neon("Fin Tailor", "#d48cff", 129, 0.14, 6.0, 7.2, 1.1, { size: 150 });
    doors(129, 1.3, 2.4, "#ffe9c8", true);
    DOORS.push({ x: 129, y: 0.6, name: "Fin Tailor", what: "change your look", key: "tailor", t: doorSign(129, 4.5, "", "", "") });
    SOL.push([125, -12, 133, 0.15]);
  }
  // Hot pretzel stand: counter, glass case of pretzels, striped roof, sign board on the roof, menu on the back wall
  { const red = lam("#c8202c"), cream = lam("#e9e2cf");
    box(136, 1.95, 140, 2.6, 0, 1.05, red); box(135.95, 1.9, 140.05, 2.75, 1.05, 1.12, cream);     // front counter
    box(136, 0.6, 136.15, 2.6, 0, 1.05, red); box(139.85, 0.6, 140, 2.6, 0, 1.05, red);           // sides
    box(136, 0.5, 140, 0.65, 0, 2.55, lam("#7a1720"));                                             // back wall
    SOL.push([135.9, 0.4, 140.1, 2.75]);
    [[136.08, 0.6], [139.92, 0.6], [136.08, 2.55], [139.92, 2.55]].forEach(([x, y]) => cyl(x, y, 1.05, 2.55, 0.05, 0.05, "#e9e2cf", 8));
    const stripe = new T.MeshLambertMaterial({ map: tex(256, 32, (g) => { for (let i = 0; i < 8; i++) { g.fillStyle = i % 2 ? "#ffd84a" : "#c8202c"; g.fillRect(i * 32, 0, 32, 32); } }) });
    box(135.7, 0.3, 140.3, 2.95, 2.55, 2.7, stripe);
    plate(tex(256, 32, (g) => { for (let i = 0; i < 16; i++) { g.fillStyle = i % 2 ? "#ffd84a" : "#c8202c"; g.beginPath(); g.moveTo(i * 16, 0); g.lineTo(i * 16 + 16, 0); g.lineTo(i * 16 + 8, 30); g.fill(); } }), 138, 2.96, 2.48, 4.6, 0.3, { alpha: true, tone: true });
    box(136.4, 2.55, 139.6, 2.7, 2.7, 3.45, lam("#1b1c24"));                                       // sign board sits on the roof
    plate(textTex([["HOT PRETZELS", 120, "#ffd84a", 800, 0.5, "#ff9a3a"]], { w: 1024, h: 240 }), 138, 2.71, 3.07, 3.1, 0.7, { alpha: true });
    // glass case on the counter, warm light inside, pretzels on two shelves
    const glass = new T.Mesh(new T.BoxGeometry(2.0, 0.5, 0.55), new T.MeshPhongMaterial({ color: "#cfe9ff", transparent: true, opacity: 0.22, shininess: 90, depthWrite: false })); glass.position.set(WX(137.3), 1.37, WZ(2.25)); G.add(glass);
    box(136.3, 1.98, 138.3, 2.52, 1.12, 1.14, glow("#ffd9a0"));
    // two glass shelves with real pretzels standing up on them, facing out
    box(136.35, 2.02, 138.25, 2.48, 1.36, 1.38, new T.MeshPhongMaterial({ color: "#dff3ff", transparent: true, opacity: 0.35, depthWrite: false }));
    const pz = new T.InstancedMesh(pretzelGeo(0.14, 0.11), PRETZEL_M, 10); const d = new T.Object3D();
    for (let k = 0; k < 10; k++) { const row = k < 5 ? 0 : 1; d.position.set(WX(136.62 + (k % 5) * 0.36), (row ? 1.38 : 1.12) + 0.57 * 0.14 + 0.015, WZ(2.25 + (row ? -0.05 : 0.08))); d.rotation.set(-0.15, (k % 2 - 0.5) * 0.2, 0); d.updateMatrix(); pz.setMatrixAt(k, d.matrix); } G.add(pz);
    // cheese dip pots and a tip jar on the right
    [138.8, 139.1].forEach((x) => cyl(x, 2.2, 1.12, 1.24, 0.09, 0.09, "#ffd84a", 10)); const jar = cyl(139.55, 2.25, 1.12, 1.36, 0.08, 0.08, new T.MeshPhongMaterial({ color: "#cfe9ff", transparent: true, opacity: 0.35 }), 10);
    plate(textTex([["OPEN", 150, "#ffffff", 800, 0.5, "#ff4a6a"]], { w: 512, h: 200, bg: "#14151a" }), 139.05, 2.61, 0.62, 1.1, 0.42, {});
    plate(textTex([["PRETZELS", 80, "#ffd84a", 800, 0.15], ["Salted ........ 3", 58, "#ffffff", 500, 0.4], ["Cinnamon ...... 3", 58, "#ffffff", 500, 0.6], ["Cheese dip .... 1", 58, "#ffffff", 500, 0.8]], { w: 640, h: 512, bg: "#22302a", border: "#8a6a48", bw: 18 }), 138, 0.66, 1.85, 1.3, 1.0, { tone: true });
    plight("#ffb86a", 0.9, 7, 138, 3.5, 2.2); }
  // the cabins, one each
  const CABINS = ["Ben", "Sam", "Mia", "Leo"];
  CABINS.forEach((n, i) => {
    const x1 = 143 + i * 8.6, x2 = x1 + 7.2, cx = (x1 + x2) / 2;
    front(x1, x2, 4.2, 8, ["#7a5a3a", "#6a4e34", "#82603e", "#5e4630"][i]);
    const roof = new T.Mesh(new T.CylinderGeometry(0.01, 5.4, 2.4, 4, 1), lam("#3a2a22")); roof.rotation.y = Math.PI / 4; roof.scale.set(1, 1, 0.75); roof.position.set(WX(cx), 5.4, WZ(-4)); G.add(roof);
    windowLit(x1 + 0.6, x1 + 2.0, 1.2, 2.4); windowLit(x2 - 2.0, x2 - 0.6, 1.2, 2.4);
    doors(cx, 1.2, 2.2, "#5a3a24", false);
    box(cx - 0.9, 0.2, cx + 0.9, 0.3, 2.45, 2.85, lam("#e9e2cf")); plate(textTex([[`${n}'s cabin`, 110, "#2a1a10", 800, 0.5]], { w: 1024, h: 220 }), cx, 0.31, 2.65, 1.7, 0.36, { alpha: true, tone: true });
    box(cx + 0.97, 0.0, cx + 1.03, 0.42, 2.58, 2.62, lam("#1d1e24")); cyl(cx + 1.0, 0.4, 2.42, 2.6, 0.01, 0.01, "#1d1e24", 4); box(cx + 0.9, 0.3, cx + 1.1, 0.5, 2.18, 2.42, new T.MeshBasicMaterial({ color: "#ffcf8a", toneMapped: false })); box(cx + 0.88, 0.28, cx + 1.12, 0.52, 2.42, 2.46, lam("#1d1e24"));
    DOORS.push({ x: cx, y: 0.6, name: `${n}'s cabin`, what: n === "Ben" ? "your own room to decorate" : `${n}'s room (knock to visit)`, key: "cabin" + n });
  });
  plight("#ffcf8a", 0.9, 14, 156, 3, 3.2); plight("#ffcf8a", 0.9, 14, 170, 3, 3.2);

  // ---------- Rooftop Golf: greens and flags on the roofs, rope bridges between them ----------
  function green(x1, x2, top) {
    box(x1 + 1, -14, x2 - 1, -1, top + 0.3, top + 0.4, lam("#2f8f4e"));
    [[x1 + 3, -4], [x2 - 3, -9]].forEach(([fx, fy], i) => { cyl(fx, fy, top + 0.4, top + 2.4, 0.03, 0.03, "#f4f4f4", 6); const f = new T.Mesh(new T.PlaneGeometry(0.8, 0.5), new T.MeshBasicMaterial({ color: ["#e2607a", "#ffd84a"][i], side: T.DoubleSide, toneMapped: false })); f.position.set(WX(fx + 0.4), top + 2.15, WZ(fy)); G.add(f); FLAGS.push(f); });
    box(x1 + 1, -1.2, x2 - 1, -1.0, top + 0.4, top + 1.2, lam("#e9e2cf"));
  }
  const FLAGS = [];
  green(6, 34, 11.3); green(48, 72, 12.8); green(88, 112, 9.8);
  function bridge(x1, x2, z1, z2, y) {
    const W = 0.75, sag = 0.55, L = x2 - x1;
    const deck = (s) => [x1 + L * s, y, z1 + (z2 - z1) * s - Math.sin(s * Math.PI) * sag];
    const plankM = lam("#8a6a48"), ropeM = lam("#d9c7a0"), postM = lam("#5a4030");
    const n = Math.round(L / 0.34);
    for (let k = 0; k <= n; k++) { const [x, yy, z] = deck(k / n); const m = box(x - 0.14, yy - W, x + 0.14, yy + W, z - 0.07, z, plankM); m.rotation.z = (k % 3 - 1) * 0.03; }
    // two stringers under the planks
    for (const dy of [-W + 0.1, W - 0.1]) for (let k = 0; k < 24; k++) { const a = deck(k / 24), b = deck((k + 1) / 24); beam([a[0], a[1] + dy, a[2] - 0.1], [b[0], b[1] + dy, b[2] - 0.1], 0.05, postM); }
    // posts at both ends with lanterns, rope handrails that sag less than the deck, hangers between
    const rail = (s) => { const [x, yy, z] = deck(s); return z + 1.0 + Math.sin(s * Math.PI) * sag * 0.45; };
    [[0, z1], [1, z2]].forEach(([s, z]) => { const x = x1 + L * s; for (const dy of [-W, W]) { beam([x, y + dy, z - 0.2], [x, y + dy, z + 1.35], 0.09, postM); cyl(x, y + dy, z + 1.35, z + 1.45, 0.13, 0.13, postM, 8); const l = new T.Mesh(new T.SphereGeometry(0.11, 8, 6), glow("#ffcf8a")); l.position.set(WX(x), z + 1.56, WZ(y + dy)); G.add(l); } });
    for (const dy of [-W, W]) {
      for (let k = 0; k < 24; k++) { const s1 = k / 24, s2 = (k + 1) / 24; beam([x1 + L * s1, y + dy, rail(s1)], [x1 + L * s2, y + dy, rail(s2)], 0.035, ropeM); }
      for (let k = 1; k < 12; k++) { const s1 = k / 12, [x, yy, z] = deck(s1); beam([x, y + dy, z], [x, y + dy, rail(s1)], 0.018, ropeM); }
    }
  }
  bridge(34, 48, 11.7, 13.2, -6); bridge(72, 88, 13.2, 10.2, -6);
  const golfSign = plate(textTex([["ROOFTOP GOLF", 120, "#ffd84a", 800, 0.5, "#ff9a3a"]], { w: 1024, h: 200 }), 80, -5.2, 13.2, 5, 1.0, { alpha: true });

  // ---------- the pier and the lighthouse ----------
  const LH = { x: 150, y: 40 };
  { const st = tex(64, 512, (g) => { for (let i = 0; i < 8; i++) { g.fillStyle = i % 2 ? "#c8202c" : "#f4f1e8"; g.fillRect(0, i * 64, 64, 64); } });
    const tower = new T.Mesh(new T.CylinderGeometry(1.7, 2.4, 16, 20), new T.MeshLambertMaterial({ map: st })); tower.position.set(WX(LH.x), 8, WZ(LH.y)); G.add(tower);
    SOL.push([LH.x - 2.4, LH.y - 2.4, LH.x + 2.4, LH.y + 2.4]);
    cyl(LH.x, LH.y, 16, 16.3, 2.4, 2.4, "#1d1f26", 20); const lr = cyl(LH.x, LH.y, 16.3, 18.0, 1.3, 1.3, new T.MeshBasicMaterial({ color: "#ffe9a8", transparent: true, opacity: 0.85, toneMapped: false }), 16);
    const cap = new T.Mesh(new T.ConeGeometry(1.7, 1.4, 16), lam("#c8202c")); cap.position.set(WX(LH.x), 18.7, WZ(LH.y)); G.add(cap);
    const beam = new T.Group(); beam.position.set(WX(LH.x), 17.2, WZ(LH.y)); scene.add(beam);
    const beamT = tex(4, 256, (g) => { const gr = g.createLinearGradient(0, 0, 0, 256); gr.addColorStop(0, "#ffffff"); gr.addColorStop(0.5, "#555555"); gr.addColorStop(1, "#000000"); g.fillStyle = gr; g.fillRect(0, 0, 4, 256); });
    const bm = new T.MeshBasicMaterial({ map: beamT, color: "#fff1c0", transparent: true, opacity: 0.09, depthWrite: false, blending: T.AdditiveBlending, side: T.DoubleSide, toneMapped: false, fog: false });
    [0, Math.PI].forEach((a) => { const c = new T.Mesh(new T.ConeGeometry(4, 60, 20, 1, true), bm); c.rotation.z = Math.PI / 2; c.position.x = 30; const holder = new T.Group(); holder.rotation.y = a; holder.add(c); beam.add(holder); });
    LH.beam = beam; plight("#ffe9a8", 1.2, 7, LH.x, LH.y, 17.2);
    box(LH.x - 0.8, LH.y - 2.45, LH.x + 0.8, LH.y - 2.25, 0, 2.3, glow("#ffd9a8"));
    plate(textTex([["LIFT TO ROOFTOP GOLF", 84, "#ffffff", 800, 0.3], ["18 holes across the roofs", 56, "#b9bdd8", 500, 0.6], ["one scorecard for the whole course", 52, "#ffd84a", 700, 0.85]], { w: 1024, h: 340, bg: "#0b0d1a", border: "#ffd84a", bw: 12 }), LH.x, LH.y - 2.5, 3.4, 3.6, 1.2, { ry: Math.PI });
    DOORS.push({ x: LH.x, y: LH.y - 3.1, name: "Lift to Rooftop Golf", what: "18 holes across the roofs", key: "golf" });
    for (let y = 18; y <= 38; y += 10) { lamp(146.6, y, 3.4); lamp(153.4, y, 3.4); }
  }

  // ---------- land past the west end (the fairground is built further down) ----------
  const pathM = new T.MeshLambertMaterial({ map: tex(128, 128, (g) => { g.fillStyle = "#8b8170"; g.fillRect(0, 0, 128, 128); for (let y = 0; y < 128; y += 16) for (let x = (y / 16) % 2 ? -8 : 0; x < 128; x += 16) { g.fillStyle = `hsl(35,${10 + Math.random() * 8}%,${44 + Math.random() * 10}%)`; g.fillRect(x + 1, y + 1, 14, 14); } }, [30, 2]) });
  box(-300, -40, 0, 13.9, -0.32, -0.02, grassM);
  box(-300, 13.9, 0, 15.5, -2.6, -0.02, "#3a3328");
  // entrance arch at the end of the boardwalk (closed tonight, so it's just to look at)
  { const archM = lam("#e9e2cf"); [4.2, 12.8].forEach((y) => { box(-1.6, y - 0.25, -1.1, y + 0.25, 0, 5.2, archM); const b = new T.Mesh(new T.SphereGeometry(0.22, 10, 8), glow("#ffe6a0")); b.position.set(WX(-1.35), 5.45, WZ(y)); G.add(b); });
    box(-1.6, 4.2, -1.1, 12.8, 4.5, 5.6, lam("#7a1f2e")); box(-1.12, 4.25, -1.06, 12.75, 4.5, 4.56, lam("#e9e2cf")); box(-1.12, 4.25, -1.06, 12.75, 5.54, 5.6, lam("#e9e2cf"));
    neon("FAIRGROUND", "#ff8fb1", -1.03, 8.5, 5.05, 7.2, 0.95, { size: 104, ry: Math.PI / 2 });
    const bl = new T.InstancedMesh(new T.SphereGeometry(0.07, 6, 5), new T.MeshBasicMaterial({ toneMapped: false, color: "#ffe6a0" }), 30); const d = new T.Object3D(); for (let k = 0; k < 30; k++) { d.position.set(WX(-1.0), k < 15 ? 4.4 : 5.7, WZ(4.4 + (k % 15) * 0.58)); d.updateMatrix(); bl.setMatrixAt(k, d.matrix); } G.add(bl);
    box(-1.7, 4.45, 0.0, 12.55, -0.3, 0.0, deckM); SOL.push([-1.6, 3.95, -1.1, 4.45], [-1.6, 12.55, -1.1, 13.05], [-1.7, -26, 0.25, 3.95], [-1.7, 13.05, 0.25, 14.4]); }
  const BOATS = [];
  [[70, 90, "#ffd27a"], [120, 150, "#7ee8ff"], [-20, 200, "#ff8fb1"], [200, 110, "#ffd27a"]].forEach(([x, y, c]) => {
    const g = new T.Group(); g.position.set(WX(x), -2.2, WZ(y)); scene.add(g);
    const hull = new T.Mesh(new T.BoxGeometry(5, 1.0, 1.8), lam("#e9e2cf")); hull.position.y = 0.4; g.add(hull);
    const cab = new T.Mesh(new T.BoxGeometry(1.8, 1.0, 1.4), glow("#ffe2b0")); cab.position.set(-0.6, 1.3, 0); g.add(cab);
    const mast = new T.Mesh(new T.CylinderGeometry(0.05, 0.05, 5, 6), lam("#cccccc")); mast.position.set(0.8, 3, 0); g.add(mast);
    const top = new T.Mesh(new T.SphereGeometry(0.16, 8, 6), glow(c)); top.position.set(0.8, 5.5, 0); g.add(top);
    BOATS.push(g);
  });
  { const hd = new T.Mesh(new T.ConeGeometry(120, 30, 7, 1), lam("#05070d")); hd.position.set(WX(380), 8, WZ(260)); hd.scale.set(1, 1, 0.5); scene.add(hd);
    const n = 160, pos = new Float32Array(n * 3); for (let i = 0; i < n; i++) { const a = Math.random() * 2 - 1; pos[i * 3] = WX(300 + Math.random() * 160); pos[i * 3 + 1] = 0.5 + Math.random() * 10 * (1 - Math.abs(a)); pos[i * 3 + 2] = WZ(230 + Math.random() * 50); }
    const geo = new T.BufferGeometry(); geo.setAttribute("position", new T.BufferAttribute(pos, 3)); scene.add(new T.Points(geo, new T.PointsMaterial({ color: "#ffd9a0", size: 2.2, sizeAttenuation: false }))); }

  // ---------- sea friends (people) ----------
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
  function nameTag(n, col) { const t = textTex([[n, 120, "#ffffff", 700, 0.5]], { w: 512, h: 200, bg: "rgba(11,13,26,.82)", border: col, bw: 10 }); const sp = new T.Sprite(new T.SpriteMaterial({ map: t, depthTest: true, toneMapped: false })); sp.scale.set(0.9, 0.35, 1); return sp; }
  const PEOPLE = []; // the real people in this lobby (filled by setPeople from the Lobby page)
  // the Usher, in his little cap, by the signs
  const USHER = { x: 83.2, y: 4.1 };
  { const u = friend("#1FA8E6", 1.05, { girl: false, hair: "short", hairC: "#2a1a12", topStyle: "jacket", bottom: "#2b3138", bottomStyle: "pants", acc: "cap", accC: "#c8202c", skin: "#e9b48c" });
    const tg = nameTag("Usher", "#ffd84a"); tg.position.y = 2.05; u.add(tg); u.position.set(WX(USHER.x), 0, WZ(USHER.y)); scene.add(u); USHER.g = u; SOL.push([USHER.x - 0.4, USHER.y - 0.4, USHER.x + 0.4, USHER.y + 0.4]); }

  // ---------- the town behind the shops (you can see it but not walk there) ----------
  const TOWN = { cars: [] };
  { const roadT = tex(256, 128, (g) => { g.fillStyle = "#2a2c31"; g.fillRect(0, 0, 256, 128); for (let i = 0; i < 1400; i++) { g.fillStyle = `rgba(255,255,255,${Math.random() * 0.05})`; g.fillRect(Math.random() * 256, Math.random() * 128, 2, 2); } g.fillStyle = "#e8c547"; for (let x = 0; x < 256; x += 64) g.fillRect(x + 8, 61, 36, 5); }, [40, 1]);
    const RY1 = -38.5, RY2 = -31.5;               // road edges (map y)
    box(-300, RY1, 520, RY2, -0.3, 0.005, new T.MeshLambertMaterial({ map: roadT }));
    const swT = tex(128, 64, (g) => { g.fillStyle = "#77736c"; g.fillRect(0, 0, 128, 64); g.fillStyle = "#5f5b55"; for (let x = 0; x < 128; x += 32) g.fillRect(x, 0, 2, 64); }, [180, 1]);
    const swM = new T.MeshLambertMaterial({ map: swT });
    box(-300, RY2, 520, RY2 + 2.2, -0.3, 0.15, swM); box(-300, RY1 - 2.4, 520, RY1, -0.3, 0.15, swM);   // sidewalks
    box(-300, RY2, 520, RY2 + 0.14, -0.3, 0.17, lam("#9a968e")); box(-300, RY1 - 0.14, 520, RY1, -0.3, 0.17, lam("#9a968e"));  // curbs
    // street lamps on both sidewalks with soft light pools on the road
    const poolT = tex(128, 128, (g) => { const gr = g.createRadialGradient(64, 64, 0, 64, 64, 64); gr.addColorStop(0, "rgba(255,200,130,.55)"); gr.addColorStop(1, "rgba(255,200,130,0)"); g.fillStyle = gr; g.fillRect(0, 0, 128, 128); });
    for (let x = -70; x <= 250; x += 18) for (const [y, side] of [[RY2 + 1.4, 1], [RY1 - 1.4, -1]]) { const xx = x + (side < 0 ? 9 : 0);
      cyl(xx, y, 0.1, 5.4, 0.07, 0.09, "#1d2a24", 6); beam([xx, y, 5.4], [xx, y - side * 1.1, 5.6], 0.05, "#1d2a24");
      const b = new T.Mesh(new T.SphereGeometry(0.2, 10, 8), glow("#ffdca0")); b.position.set(WX(xx), 5.45, WZ(y - side * 1.1)); G.add(b);
      const h = new T.Sprite(new T.SpriteMaterial({ map: haloT, color: "#ffcf8a", transparent: true, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false, opacity: 0.5 })); h.position.copy(b.position); h.scale.set(2.4, 2.4, 1); G.add(h);
      plate(poolT, xx, y - side * 1.6, 0.02, 9, 9, { alpha: true, floor: true, add: true }); }
    // town buildings facing the road: homes, shops, a diner, a motel, all with lit windows
    let seed = 11; const rnd = () => { seed = (seed * 16807) % 2147483647; return (seed - 1) / 2147483646; };
    const winTex = (wall, floors, cols, warm) => tex(256, 256, (g) => { g.fillStyle = wall; g.fillRect(0, 0, 256, 256); const fh = 256 / floors, cw = 256 / cols;
      for (let f = 0; f < floors; f++) for (let c = 0; c < cols; c++) { const lit = rnd() < 0.55; g.fillStyle = lit ? (rnd() < 0.7 ? warm : "#bfe3ff") : "#141720"; g.fillRect(c * cw + cw * 0.22, f * fh + fh * 0.25, cw * 0.56, fh * 0.45); g.fillStyle = "rgba(0,0,0,.35)"; g.fillRect(c * cw + cw * 0.22, f * fh + fh * 0.66, cw * 0.56, fh * 0.05); } });
    const WALLS = ["#3a3f52", "#4a3b36", "#2f4650", "#4b4458", "#3d4a3a", "#55413a", "#394158"];
    const SIGNS = [["DINER", "#ff4a6a"], ["BAKERY", "#ffd84a"], ["MOTEL", "#3fe0e8"], ["BOOKS", "#b98cff"], ["PIZZA", "#ff8a4a"], ["SURF SHOP", "#3fe0e8"], ["CAFE", "#ffd84a"], ["ARCADE", "#ff6fa8"], ["TACOS", "#7cff7a"], ["RECORDS", "#ff6fa8"]];
    let x = -78, si = 0;
    while (x < 256) {
      const w = 9 + Math.floor(rnd() * 9), h = 5 + Math.floor(rnd() * 4) * 3, y0 = RY1 - 2.6, y1 = y0 - 10 - rnd() * 6, floors = Math.max(2, Math.round(h / 3)), wall = WALLS[Math.floor(rnd() * WALLS.length)];
      const t = winTex(wall, floors, Math.max(3, Math.round(w / 2.6)), "#ffd49a"); const m = new T.MeshLambertMaterial({ map: t, emissive: "#ffffff", emissiveMap: t, emissiveIntensity: 0.55 });
      box(x, y1, x + w, y0, 0, h, m); box(x - 0.15, y1 - 0.15, x + w + 0.15, y0 + 0.15, h, h + 0.35, lam("#1b1c22"));
      if (rnd() < 0.4) { const roof = new T.Mesh(new T.CylinderGeometry(0.01, w * 0.72, 2.6, 4), lam("#2a2224")); roof.rotation.y = Math.PI / 4; roof.scale.set(1, 1, 0.6); roof.position.set(WX(x + w / 2), h + 1.6, WZ((y0 + y1) / 2)); G.add(roof); }
      if (rnd() < 0.55) { const [sn, sc] = SIGNS[si++ % SIGNS.length]; box(x + w * 0.15, y0, x + w * 0.85, y0 + 0.14, 3.0, 4.1, lam("#14151a")); neon(sn, sc, x + w / 2, y0 + 0.16, 3.55, w * 0.68, 1.0, { size: 170 });
        // awning over the shop door
        const aw = new T.Mesh(new T.PlaneGeometry(w * 0.7, 1.4), new T.MeshLambertMaterial({ color: sc, side: T.DoubleSide, emissive: "#111111" })); aw.position.set(WX(x + w / 2), 2.6, WZ(y0 + 0.6)); aw.rotation.x = -1.0; G.add(aw); }
      // trees in front, on the sidewalk
      if (rnd() < 0.7) tree(x + w / 2 + (rnd() - 0.5) * 3, RY1 - 1.0, 0.9 + rnd() * 0.4);
      x += w + 0.6 + rnd() * 1.5;
    }
    // hills further back, with house lights scattered on them
    [[-160, -150, 90, 26], [-20, -170, 110, 32], [140, -160, 100, 28], [290, -150, 90, 24]].forEach(([hx, hy, r, h]) => { const hm = new T.Mesh(new T.SphereGeometry(r, 24, 12, 0, Math.PI * 2, 0, Math.PI / 2), lam("#142218")); hm.scale.set(1, h / r, 0.55); hm.position.set(WX(hx), -0.6, WZ(hy)); scene.add(hm); });
    { const n = 340, pos = new Float32Array(n * 3); for (let i = 0; i < n; i++) { const hx = -220 + rnd() * 560, hy = -95 - rnd() * 60; pos[i * 3] = WX(hx); pos[i * 3 + 1] = 0.5 + rnd() * 14 * (1 - Math.abs(((hx + 220) % 150) / 75 - 1)); pos[i * 3 + 2] = WZ(hy); } const geo = new T.BufferGeometry(); geo.setAttribute("position", new T.BufferAttribute(pos, 3)); scene.add(new T.Points(geo, new T.PointsMaterial({ color: "#ffd9a0", size: 2.0, sizeAttenuation: false }))); }
    // cars driving by both ways, plus a few parked
    const CARC = ["#c8202c", "#2a6fd6", "#e8e2d0", "#2f8f4e", "#ffd84a", "#7a4fb0", "#1d1e24"];
    function car(col) { const g = new T.Group(); const body = new T.Mesh(new T.BoxGeometry(4.2, 0.75, 1.8), lam(col)); body.position.y = 0.6; g.add(body); const top = new T.Mesh(new T.BoxGeometry(2.3, 0.6, 1.6), lam(col)); top.position.set(-0.2, 1.25, 0); g.add(top);
      const gl = new T.Mesh(new T.BoxGeometry(2.36, 0.4, 1.64), lam("#1a2333", "#0a1220")); gl.position.set(-0.2, 1.27, 0); g.add(gl);
      [[-1.35, 0.9], [1.35, 0.9], [-1.35, -0.9], [1.35, -0.9]].forEach(([a, b]) => { const w = new T.Mesh(new T.CylinderGeometry(0.36, 0.36, 0.24, 12), lam("#111")); w.rotation.x = Math.PI / 2; w.position.set(a, 0.36, b); g.add(w); });
      [-0.6, 0.6].forEach((b) => { const hl = new T.Mesh(new T.BoxGeometry(0.05, 0.16, 0.34), glow("#fff4d0")); hl.position.set(2.11, 0.68, b); g.add(hl); const tl = new T.Mesh(new T.BoxGeometry(0.05, 0.14, 0.34), glow("#ff2a2a")); tl.position.set(-2.11, 0.68, b); g.add(tl); });
      const beamT = new T.Mesh(new T.PlaneGeometry(9, 2.6), new T.MeshBasicMaterial({ map: poolT, transparent: true, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false })); beamT.rotation.x = -Math.PI / 2; beamT.position.set(6.4, 0.06, 0); g.add(beamT);
      scene.add(g); return g; }
    for (let k = 0; k < 14; k++) { const dir = k % 2 ? -1 : 1; const c = car(CARC[k % CARC.length]); TOWN.cars.push({ g: c, dir, y: dir > 0 ? -33.3 : -36.7, x: -290 + k * 57, sp: 7 + (k % 3) * 2.2 }); }
  }
  function tree(x, y, sc) { sc = sc || 1; cyl(x, y, 0, 2.2 * sc, 0.12 * sc, 0.18 * sc, "#4a3524", 7); const c = ["#1f5a33", "#24683a", "#1b4d2c"][Math.floor(Math.random() * 3)];
    [[0, 3.0, 1.5], [0.6, 2.6, 1.1], [-0.5, 2.7, 1.15], [0, 3.9, 1.0]].forEach(([o, h, r]) => { const f = new T.Mesh(new T.SphereGeometry(r * sc, 10, 8), lam(c, "#06140a")); f.position.set(WX(x + o * sc), h * sc, WZ(y + o * 0.4 * sc)); G.add(f); }); }
  function townFrame(dt) { TOWN.cars.forEach((c) => { c.x += c.dir * c.sp * dt; if (c.x > 340) c.x = -296; if (c.x < -296) c.x = 340; const sw = c.dir < 0 ? Math.max(0, 1 - Math.abs(c.x + 12) / 26) : 0, y = c.y + Math.min(1, sw * 2) * 1.6; c.g.position.set(WX(c.x), 0.005, WZ(y)); c.g.rotation.y = (c.dir > 0 ? 0 : Math.PI) + (c.dir < 0 && sw > 0 && sw < 0.5 ? (c.x > 48 ? 1 : -1) * 0.12 : 0); }); }

  // grass and hedges between the buildings and the road, trees in the back yards
  { const hedgeM = lam("#1f4a2a", "#06120a");
    // little fences + hedges fill every gap between buildings, so nothing looks empty
    [[34.2, 36.3], [46.2, 47.8], [112.2, 113.8], [123.2, 124.8], [133.2, 135.6], [150.4, 151.4], [159.0, 160.0], [167.6, 168.6], [176.2, 177.8]].forEach(([a, b]) => { box(a, -0.9, b, -0.2, 0, 1.15, hedgeM); for (let x = a; x <= b + 0.01; x += 0.5) box(x - 0.04, -0.12, x + 0.04, -0.04, 0, 0.9, lam("#e9e2cf")); box(a, -0.12, b, -0.04, 0.75, 0.82, lam("#e9e2cf")); });
    let s2 = 5; const r2 = () => { s2 = (s2 * 16807) % 2147483647; return (s2 - 1) / 2147483646; };
    for (let x = -60; x < 250; x += 7 + r2() * 6) { const y = -28.5 + r2() * 1.5; if (!((x > 70 && x < 90))) tree(x, y, 0.8 + r2() * 0.5); }
    for (let x = 136; x < 143; x += 2.3) tree(x, -3.5 - (x % 2), 0.8);
  }

  // Harbor Park, behind the plaza: lawn, paths, a lit gazebo, trees, benches, flower beds (closed after dark)
  { const px1 = 72.4, px2 = 87.6;
    box(px1 - 0.05, -0.35, px2 + 0.05, -0.15, 0, 0.9, lam("#1b1c22")); for (let x = px1; x <= px2 + 0.01; x += 0.4) box(x - 0.03, -0.3, x + 0.03, -0.2, 0, 1.25, lam("#1b1c22"));
    [[px1, 1.5], [px2, 1.5]].forEach(([x]) => { box(x - 0.3, -0.5, x + 0.3, 0, 0, 1.7, lam("#6b6258")); const b = new T.Mesh(new T.SphereGeometry(0.2, 10, 8), glow("#ffdca0")); b.position.set(WX(x), 1.9, WZ(-0.25)); G.add(b); });
    plate(textTex([["HARBOR PARK", 96, "#ffffff", 800, 0.4], ["closed after dark", 60, "#b9bdd8", 500, 0.75]], { w: 1024, h: 260, bg: "#1f3a2a", border: "#d6a84a", bw: 12 }), 80, -0.1, 1.3, 2.4, 0.6, { tone: true });
    box(78.6, -30, 81.4, -0.4, -0.01, 0.012, pathM);
    // gazebo
    { const gx = 80, gy = -15; cyl(gx, gy, 0, 0.35, 4.4, 4.6, "#8b8170", 8); for (let k = 0; k < 8; k++) { const a = k / 8 * Math.PI * 2; cyl(gx + Math.cos(a) * 3.9, gy + Math.sin(a) * 3.9, 0.35, 3.4, 0.1, 0.1, "#e9e2cf", 8); }
      const rf = new T.Mesh(new T.ConeGeometry(5, 2.2, 8), lam("#3a5a48")); rf.position.set(WX(gx), 4.5, WZ(gy)); G.add(rf);
      const bl = new T.InstancedMesh(new T.SphereGeometry(0.08, 6, 5), new T.MeshBasicMaterial({ toneMapped: false, color: "#ffe6a0" }), 48); const d = new T.Object3D(); for (let k = 0; k < 48; k++) { const a = k / 48 * Math.PI * 2; d.position.set(WX(gx + Math.cos(a) * 4.6), 3.35, WZ(gy + Math.sin(a) * 4.6)); d.updateMatrix(); bl.setMatrixAt(k, d.matrix); } G.add(bl);
      plight("#ffd9a0", 1.3, 16, gx, gy, 3); }
    [[74.5, -6], [85.5, -6], [74, -24], [86, -24], [76, -10], [84.5, -21]].forEach(([x, y], i) => tree(x, y, 0.9 + (i % 3) * 0.15));
    [[76.8, -8], [83.2, -8]].forEach(([x, y]) => { box(x - 0.9, y - 0.25, x + 0.9, y + 0.25, 0.42, 0.5, lam("#2f9aa0")); box(x - 0.9, y - 0.32, x + 0.9, y - 0.26, 0.55, 0.95, lam("#2f9aa0")); [-0.8, 0.8].forEach((o) => { box(x + o - 0.04, y - 0.28, x + o + 0.04, y + 0.22, 0, 0.44, lam("#1d4f5a")); box(x + o - 0.04, y - 0.34, x + o + 0.04, y - 0.28, 0.44, 0.95, lam("#1d4f5a")); }); });
    [[75.5, -3], [84.5, -3]].forEach(([x, y], i) => { box(x - 1.3, y - 0.7, x + 1.3, y + 0.7, 0, 0.3, lam("#4a3a2c")); const im = new T.InstancedMesh(new T.SphereGeometry(0.14, 6, 5), new T.MeshLambertMaterial(), 30); const d = new T.Object3D(); for (let k = 0; k < 30; k++) { d.position.set(WX(x - 1.1 + (k % 10) * 0.24), 0.4, WZ(y - 0.5 + Math.floor(k / 10) * 0.5)); d.updateMatrix(); im.setMatrixAt(k, d.matrix); im.setColorAt(k, new T.Color(["#ff6fa8", "#ffd84a", "#c45be0", "#f4f1e8"][(k + i) % 4])); } G.add(im); });
    for (let y = -4; y > -30; y -= 8) { if (y === -12) continue; /* this one stood inside the gazebo */ cyl(78.2, y, 0, 3.4, 0.06, 0.07, "#1d2a24", 6); const b = new T.Mesh(new T.SphereGeometry(0.17, 8, 6), glow("#ffdca0")); b.position.set(WX(78.2), 3.5, WZ(y)); G.add(b); }
  }

  // the beach past the east end: sand down to the water, a bonfire with friends around it, lifeguard tower, umbrellas
  { const sandT = tex(256, 256, (g) => { g.fillStyle = "#b9a27a"; g.fillRect(0, 0, 256, 256); for (let i = 0; i < 3000; i++) { g.fillStyle = `rgba(${Math.random() < 0.5 ? "255,240,210" : "90,70,40"},${Math.random() * 0.25})`; g.fillRect(Math.random() * 256, Math.random() * 256, 2, 2); } }, [20, 10]);
    const sandM = new T.MeshLambertMaterial({ map: sandT });
    { const W = 372, D = 101.3, X0 = 148, geo = new T.PlaneGeometry(W, D, 93, 140); geo.rotateX(-Math.PI / 2); const pa = geo.attributes.position, col = [];
      const sm = (u) => u * u * (3 - 2 * u), hAt = (y) => y < -24 ? 0.06 + (-0.31) * sm((y + 29.3) / 5.3) : y < 12 ? -0.25 : y < 34 ? -0.25 - 1.75 * sm((y - 12) / 22) : -2.0 - (y - 34) * 0.32;
      for (let i = 0; i < pa.count; i++) { const y = pa.getZ(i) + D / 2 - 29.3, x = pa.getX(i) + W / 2 + X0; const sink = x < 182 ? 4.2 * sm(Math.min(1, (182 - x) / 26)) : 0; const h = hAt(y) + (y > 13 && y < 33 && x > 182 ? Math.sin(x * 0.21) * Math.sin(y * 0.37) * 0.05 : 0) - sink; pa.setY(i, h);
        const wet = 0.45 * Math.min(1, Math.max(0, (-h - 1.5) / 0.8)), dune = y < -22 ? 0.06 : 0; col.push(1.02 - wet * 0.38 - dune, 1.0 - wet * 0.36 - dune, 0.97 - wet * 0.3 - dune); }
      geo.setAttribute("color", new T.Float32BufferAttribute(col, 3)); geo.computeVertexNormals();
      const st = sandT.clone(); st.needsUpdate = true; st.wrapS = st.wrapT = T.RepeatWrapping; st.repeat.set(W / 6, D / 6);
      const sand = new T.Mesh(geo, new T.MeshLambertMaterial({ map: st, vertexColors: true })); sand.position.set(WX(X0 + W / 2), 0, WZ(-29.3 + D / 2)); G.add(sand); }
    // clumps of dune grass along the back of the beach, thin blades leaning out
    { const blade = new T.ConeGeometry(0.025, 0.75, 3); blade.translate(0, 0.375, 0); const tm = new T.MeshLambertMaterial({ color: "#7d8a4a", emissive: "#0c1006" }); let sd = 3; const rr = () => { sd = (sd * 16807) % 2147483647; return (sd - 1) / 2147483646; };
      const N = 1800, im = new T.InstancedMesh(blade, tm, N), d = new T.Object3D(); let k = 0;
      while (k < N) { const cx = 180 + rr() * 330, cy = -28.6 + rr() * 6.8, n = 10 + Math.floor(rr() * 8); for (let b = 0; b < n && k < N; b++, k++) { const a = rr() * 6.28; d.position.set(WX(cx + Math.cos(a) * 0.12), 0.02, WZ(cy + Math.sin(a) * 0.12)); d.rotation.set(Math.sin(a) * 0.45, 0, -Math.cos(a) * 0.45); d.scale.set(1, 0.6 + rr() * 0.8, 1); d.updateMatrix(); im.setMatrixAt(k, d.matrix); } }
      im.instanceMatrix.needsUpdate = true; G.add(im); }
    // bonfire
    const fx = 196, fy = 4; cyl(fx, fy, -0.27, -0.2, 1.0, 1.05, "#6a6a70", 12); for (let k = 0; k < 6; k++) { const a = k / 6 * Math.PI * 2; const lg = new T.Mesh(new T.CylinderGeometry(0.1, 0.1, 1.3, 6), lam("#4a3020")); lg.position.set(WX(fx + Math.cos(a) * 0.3), 0.1, WZ(fy + Math.sin(a) * 0.3)); lg.rotation.set(Math.sin(a) * 0.9, 0, -Math.cos(a) * 0.9); G.add(lg); }
    { // real-looking flames: crossed soft flame cards (additive) + glowing coals + rising sparks
      const ft = tex(64, 128, (g) => { const gr = g.createRadialGradient(32, 104, 2, 32, 84, 60); gr.addColorStop(0, "rgba(255,250,210,1)"); gr.addColorStop(0.25, "rgba(255,196,80,0.95)"); gr.addColorStop(0.55, "rgba(255,110,30,0.6)"); gr.addColorStop(1, "rgba(200,40,10,0)"); g.fillStyle = gr; g.beginPath(); g.moveTo(32, 2); g.bezierCurveTo(52, 40, 64, 80, 54, 112); g.bezierCurveTo(46, 128, 18, 128, 10, 112); g.bezierCurveTo(0, 80, 12, 40, 32, 2); g.fill(); });
      const fm = new T.MeshBasicMaterial({ map: ft, transparent: true, depthWrite: false, blending: T.AdditiveBlending, side: T.DoubleSide, toneMapped: false });
      TOWN.fire = [];
      for (let k = 0; k < 7; k++) { const h = 1.05 + (k % 3) * 0.22, f = new T.Mesh(new T.PlaneGeometry(0.62, h), fm); f.geometry.translate(0, h / 2, 0); f.position.set(WX(fx + Math.cos(k * 2.4) * 0.12), 0.12, WZ(fy + Math.sin(k * 2.4) * 0.12)); f.rotation.y = k / 7 * Math.PI; f.userData.h = h; G.add(f); TOWN.fire.push(f); }
      const coal = new T.Mesh(new T.CircleGeometry(0.55, 18), new T.MeshBasicMaterial({ map: tex(64, 64, (g) => { const gr = g.createRadialGradient(32, 32, 2, 32, 32, 32); gr.addColorStop(0, "#ffd070"); gr.addColorStop(0.5, "#e2501c"); gr.addColorStop(1, "rgba(60,20,10,0)"); g.fillStyle = gr; g.fillRect(0, 0, 64, 64); }), transparent: true, toneMapped: false })); coal.rotation.x = -Math.PI / 2; coal.position.set(WX(fx), 0.03, WZ(fy)); G.add(coal);
      const N = 40, sg = new T.BufferGeometry(), sp = new Float32Array(N * 3), sd = []; for (let k = 0; k < N; k++) sd.push({ a: Math.random() * 6.28, r: Math.random() * 0.25, h: Math.random() * 3, v: 0.8 + Math.random() * 0.9 });
      sg.setAttribute("position", new T.BufferAttribute(sp, 3)); const sparks = new T.Points(sg, new T.PointsMaterial({ color: "#ffb050", size: 0.06, transparent: true, opacity: 0.9, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false })); G.add(sparks);
      TOWN.sparks = { sd, sp, sg, x: WX(fx), z: WZ(fy) };
    }
    TOWN.fireL = plight("#ff8a3a", 2.2, 14, fx, fy, 1.4);
    TOWN.logs = [[193.4, 2.6], [198.6, 2.8], [196.2, 6.7], [193.6, 5.8]].map(([x, y]) => { const lg = new T.Mesh(new T.CylinderGeometry(0.22, 0.24, 1.6, 10), lam("#6b4a32")); const tl = Math.hypot(x - fx, y - fy), tx = -(y - fy) / tl, ty = (x - fx) / tl; lg.rotation.order = "YXZ"; lg.rotation.y = Math.atan2(-ty, tx); lg.rotation.z = Math.PI / 2; lg.position.set(WX(x), -0.25 + 0.21, WZ(y)); G.add(lg); return [x, y]; });
    // lifeguard tower
    { const lx = 222, ly = 6; [[-1, -1], [1, -1], [-1, 1], [1, 1]].forEach(([a, b]) => beam([lx + a * 1.1, ly + b * 1.1, -0.3], [lx + a * 0.8, ly + b * 0.8, 2.6], 0.08, "#e9e2cf")); box(lx - 1.2, ly - 1.2, lx + 1.2, ly + 1.2, 2.6, 4.4, lam("#c8202c")); box(lx - 1.4, ly - 1.4, lx + 1.4, ly + 1.4, 4.4, 4.6, lam("#e9e2cf")); box(lx - 0.9, ly + 1.19, lx + 0.9, ly + 1.25, 3.0, 4.0, glow("#ffd9a0")); }
    [[206, 2, "#ff6fa8"], [212, 8, "#3fe0e8"], [230, 0, "#ffd84a"]].forEach(([x, y, c], i) => { beam([x, y, -0.3], [x + 0.2, y, 2.3], 0.035, "#e9e2cf");
      const u = new T.Mesh(new T.ConeGeometry(1.4, 0.45, 12, 1, true), new T.MeshLambertMaterial({ side: T.DoubleSide, map: tex(256, 32, (g) => { for (let k = 0; k < 12; k++) { g.fillStyle = k % 2 ? "#ffffff" : c; g.fillRect(k * 22, 0, 22, 32); } }) })); u.position.set(WX(x + 0.2), 2.3, WZ(y)); u.rotation.z = -0.08; G.add(u);
      // two towels on the sand under each umbrella
      [[-0.7, 0.6], [0.8, -0.4]].forEach(([a, b], k) => { box(x + a - 0.4, y + b - 0.9, x + a + 0.4, y + b + 0.9, -0.25, -0.235, lam(["#3fae7a", "#ffd84a", "#2a6fd6", "#ff6fa8"][(i + k) % 4])); }); });
    [[186, -6], [208, -12], [232, -8], [250, -2], [186, 8]].forEach(([x, y], i) => palmAt(x, y, i));
    [[262, 18, 3], [270, 10, 2], [244, 22, 2.4]].forEach(([x, y, r]) => { const rk = new T.Mesh(new T.DodecahedronGeometry(r, 0), lam("#4a4a52")); rk.scale.y = 0.6; rk.position.set(WX(x), -1.2, WZ(y)); G.add(rk); });
  }
  function palmAt(x, y, i) { realPalm(x, y, -0.25, 7 + (i || 0) % 3, [0.8, -0.6, 1.2][(i || 0) % 3], 1.4); }

  // ================= round 4: brighter, livelier, like a real night boardwalk =================
  const R4 = { anim: [] };
  const pool2 = tex(128, 128, (g) => { const gr = g.createRadialGradient(64, 64, 0, 64, 64, 64); gr.addColorStop(0, "rgba(255,196,120,.6)"); gr.addColorStop(0.5, "rgba(255,180,100,.22)"); gr.addColorStop(1, "rgba(255,180,100,0)"); g.fillStyle = gr; g.fillRect(0, 0, 128, 128); });
  // warm light pools on the planks under every lamp and in front of every lit shop
  LAMPS.forEach((l) => { if (l.y > 13) plate(pool2, l.x, l.y - 1.8, 0.015, 9, 7, { alpha: true, floor: true, add: true }); });
  [[20, 9], [41.2, 7], [60, 14], [100, 14], [118.5, 7], [129, 7], [138, 5], [146.6, 4], [155.2, 4], [163.8, 4], [172.4, 4], [29.5, 5]].forEach(([x, w]) => plate(pool2, x, 2.4, 0.016, w, 4.5, { alpha: true, floor: true, add: true }));
  // paver apron along the shop fronts
  { const pavT = tex(128, 128, (g) => { g.fillStyle = "#9c8a74"; g.fillRect(0, 0, 128, 128); for (let y = 0; y < 128; y += 16) for (let x = (y / 16) % 2 ? -16 : 0; x < 128; x += 32) { g.fillStyle = `hsl(28,${14 + Math.random() * 8}%,${48 + Math.random() * 10}%)`; g.fillRect(x + 1, y + 1, 30, 14); } }, [89, 1]);
    box(0.2, 0.15, 177.8, 1.45, 0.0, 0.012, new T.MeshLambertMaterial({ map: pavT })); box(0.2, 1.45, 177.8, 1.6, 0.0, 0.02, lam("#d8cbb2")); }

  // bulbs along the rooflines and up the corners of every building (like the old boardwalk fronts)
  { const pts = []; const edge = (x1, x2, h) => { for (let x = x1 + 0.2; x <= x2 - 0.2; x += 0.45) pts.push([x, 0.3, h + 0.05]); for (let z = 0.6; z < h; z += 0.45) { pts.push([x1 + 0.12, 0.3, z]); pts.push([x2 - 0.12, 0.3, z]); } };
    [[6, 34, 11], [36.5, 46, 6], [48, 72, 12.5], [88, 112, 9.5], [114, 123, 5.6], [125, 133, 6.8]].forEach(([a, b, h]) => edge(a, b, h + 0.3));
    for (let i = 0; i < 4; i++) { const x1 = 143 + i * 8.6; for (let x = x1 + 0.2; x <= x1 + 7.0; x += 0.45) pts.push([x, 0.35, 4.55]); }
    const im = new T.InstancedMesh(new T.SphereGeometry(0.075, 6, 5), new T.MeshBasicMaterial({ toneMapped: false }), pts.length); const d = new T.Object3D();
    pts.forEach((p, i) => { d.position.set(WX(p[0]), p[2], WZ(p[1])); d.updateMatrix(); im.setMatrixAt(i, d.matrix); im.setColorAt(i, new T.Color("#ffe6b0")); }); G.add(im);
    R4.roof = { im, n: pts.length }; }
  // white trim: cornices and corner posts on the smaller shops, and a balcony on the Lounge
  [[36.5, 46, 6], [114, 123, 5.6], [125, 133, 6.8]].forEach(([a, b, h]) => { box(a - 0.1, 0, b + 0.1, 0.35, h - 0.45, h - 0.15, lam("#f4f1e8")); box(a - 0.1, 0, b + 0.1, 0.28, 3.55, 3.7, lam("#f4f1e8")); [a, b].forEach((x) => box(x - 0.18, 0, x + 0.18, 0.3, 0, h - 0.2, lam("#f4f1e8"))); });
  // big signs on the roofs
  { // a giant ice cream cone on Salt & Swirl
    box(40.45, -2.8, 42.05, -1.2, 6.3, 6.55, lam("#f4f1e8")); cyl(41.25, -2, 6.55, 6.75, 0.35, 0.25, "#f4f1e8", 12); const cone = new T.Mesh(new T.ConeGeometry(1.1, 3.2, 16), lam("#d9a05a", "#3a2008")); cone.rotation.x = Math.PI; cone.position.set(WX(41.25), 6.6 + 1.6, WZ(-2)); G.add(cone);
    [["#ff9ec0", 3.5, 0], ["#fff4e0", 4.3, 0.15], ["#7a4a2a", 5.0, -0.1]].forEach(([c, z, o]) => { const sc = new T.Mesh(new T.SphereGeometry(1.05 - (z - 3.5) * 0.18, 16, 12), lam(c, "#2a1a1a")); sc.position.set(WX(41.25 + o), 6.6 + z, WZ(-2)); G.add(sc); });
    const cherry = new T.Mesh(new T.SphereGeometry(0.22, 10, 8), glow("#ff2a4a")); cherry.position.set(WX(41.2), 12.5, WZ(-2)); G.add(cherry);
    plight("#ffb0d0", 1.4, 10, 41.25, 1, 9.5);
    // ARCADE sign board with chasing coloured bulbs, and a big neon fish
    box(115.2, -0.6, 115.4, -0.4, 5.6, 8.2, lam("#2b3138")); box(121.6, -0.6, 121.8, -0.4, 5.6, 8.2, lam("#2b3138"));
    box(114.6, -0.55, 122.4, -0.35, 7.0, 9.0, lam("#120a24")); plate(textTex([["ARCADE", 190, "#ffffff", 800, 0.5, "#ff5bd0"]], { w: 1024, h: 260 }), 118.5, -0.34, 8.0, 7.4, 1.8, { alpha: true });
    const ab = []; for (let x = 114.7; x <= 122.31; x += 0.32) ab.push([x, 7.05], [x, 8.95]); for (let z = 7.3; z < 8.9; z += 0.32) ab.push([114.65, z], [122.35, z]);
    const aim = new T.InstancedMesh(new T.SphereGeometry(0.07, 6, 5), new T.MeshBasicMaterial({ toneMapped: false }), ab.length); const d = new T.Object3D(); ab.forEach(([x, z], i) => { d.position.set(WX(x), z, WZ(-0.3)); d.updateMatrix(); aim.setMatrixAt(i, d.matrix); aim.setColorAt(i, new T.Color("#fff")); }); G.add(aim); R4.arc = { im: aim, n: ab.length };
    // a giant pretzel on the pretzel stand's sign board, held by two short posts
    { const gp = new T.Mesh(pretzelGeo(1.25, 0.11), PRETZEL_M); gp.position.set(WX(138), 3.45 + 0.3 + 0.57 * 1.25, WZ(2.62)); G.add(gp);
      beam([137.5, 2.62, 3.45], [137.6, 2.62, 3.85], 0.03, "#1b1c24"); beam([138.5, 2.62, 3.45], [138.4, 2.62, 3.85], 0.03, "#1b1c24");
      const salt = new T.InstancedMesh(new T.BoxGeometry(0.05, 0.05, 0.03), new T.MeshBasicMaterial({ color: "#ffffff" }), 40); const dd = new T.Object3D(), cv = new T.CatmullRomCurve3([[0.38, 0.63], [0.63, 0.42], [0.71, 0.0], [0.53, -0.42], [0, -0.57], [-0.53, -0.42], [-0.71, 0.0], [-0.63, 0.42], [-0.38, 0.63]].map(([a, b]) => new T.Vector3(a * 1.25, b * 1.25, 0)));
      for (let k = 0; k < 40; k++) { const q = cv.getPointAt(k / 40); dd.position.set(gp.position.x + q.x + (Math.random() - 0.5) * 0.08, gp.position.y + q.y + (Math.random() - 0.5) * 0.08, gp.position.z + 0.12); dd.rotation.z = Math.random() * 3; dd.updateMatrix(); salt.setMatrixAt(k, dd.matrix); } G.add(salt); }
    // a big glowing fin on the Fin Tailor
    const fin = new T.Mesh(new T.ConeGeometry(1.5, 3.4, 3), new T.MeshBasicMaterial({ color: "#d48cff", toneMapped: false })); fin.scale.set(1, 1, 0.25); fin.position.set(WX(129), 6.8 + 2.0, WZ(-1.5)); fin.rotation.z = -0.25; G.add(fin);
    // a lit ship's wheel on the Lounge roof
    const wheel = new T.Group(); wheel.position.set(WX(100), 12.0, WZ(-0.6)); G.add(wheel); wheel.add(new T.Mesh(new T.TorusGeometry(1.6, 0.12, 8, 30), glow("#3fe0e8"))); wheel.add(new T.Mesh(new T.TorusGeometry(0.35, 0.1, 8, 16), glow("#3fe0e8")));
    for (let k = 0; k < 8; k++) { const a = k / 8 * Math.PI * 2, sp = new T.Mesh(new T.BoxGeometry(0.1, 2.6, 0.1), glow("#3fe0e8")); sp.position.set(Math.cos(a) * 0.95, Math.sin(a) * 0.95, 0); sp.rotation.z = a - Math.PI / 2; wheel.add(sp); }
    beam([99.2, -0.6, 9.8], [99.6, -0.6, 10.8], 0.06, "#2b3138"); beam([100.8, -0.6, 9.8], [100.4, -0.6, 10.8], 0.06, "#2b3138"); R4.wheel = wheel;
  }
  // window pictures: you can see inside the open shops
  plate(tex(512, 128, (g) => { g.fillStyle = "#fff0f5"; g.fillRect(0, 0, 512, 128); g.fillStyle = "#f7c6d8"; g.fillRect(0, 70, 512, 58); g.fillStyle = "#ffffff"; g.fillRect(0, 66, 512, 6);
    ["#ff9ec0", "#fff4e0", "#7a4a2a", "#a8e6cf", "#ffd84a", "#c5a3ff", "#ff9ec0", "#fff4e0"].forEach((c, i) => { g.fillStyle = "#e0e0e0"; g.fillRect(28 + i * 60, 56, 46, 14); g.fillStyle = c; g.beginPath(); g.ellipse(51 + i * 60, 58, 20, 9, 0, 0, 7); g.fill(); });
    g.fillStyle = "#ff6fa8"; g.font = `700 26px ${FONT}`; g.textAlign = "center"; g.fillText("12 flavours · waffle cones", 256, 30); }), 41.25, 0.08, 1.8, 7.9, 1.6, { tone: true });
  plate(tex(512, 128, (g) => { g.fillStyle = "#14082a"; g.fillRect(0, 0, 512, 128); for (let i = 0; i < 7; i++) { const x = 18 + i * 70; g.fillStyle = ["#3a1f6b", "#1f3a6b", "#6b1f4a"][i % 3]; g.fillRect(x, 20, 52, 108); g.fillStyle = ["#3fe0e8", "#ff5bd0", "#ffd84a", "#7cff7a"][i % 4]; g.fillRect(x + 8, 30, 36, 28); g.fillStyle = "#ff3b6b"; g.beginPath(); g.arc(x + 18, 76, 4, 0, 7); g.fill(); g.fillStyle = "#3fe0e8"; g.beginPath(); g.arc(x + 32, 76, 4, 0, 7); g.fill(); } }), 118.5, 0.08, 1.8, 7.4, 1.6, { tone: false });
  // ice cream counter ledge with a queue
  box(37.5, 0.0, 45, 0.55, 0, 0.98, lam("#f7c6d8")); box(37.4, 0.0, 45.1, 0.65, 0.98, 1.05, lam("#f4f1e8")); SOL.push([37.4, 0, 45.1, 0.7]);

  // string lights crossing over the boardwalk, from the shop fronts to the lamps
  { const pts = [], wire = [];
    const fronts = [[6, 34, 6.5], [36.5, 46, 5.8], [48, 72, 6.5], [88, 112, 6.5], [114, 123, 5.4], [125, 133, 6.2], [143, 176, 4.0]];
    const topAt = (x) => { const f = fronts.find(([a, b]) => x >= a && x <= b); return f ? f[2] : null; };
    LAMPS.filter((l) => l.y > 13).forEach((l, i) => { [-5, 5].forEach((o) => { const fx = l.x + o, fz = topAt(fx); if (fz === null) return; const A = [fx, 0.35, fz], B = [l.x, l.y, l.z - 0.25]; const n = 22; let pv;
      for (let k = 0; k <= n; k++) { const t = k / n, p = [A[0] + (B[0] - A[0]) * t, A[1] + (B[1] - A[1]) * t, A[2] + (B[2] - A[2]) * t - Math.sin(t * Math.PI) * 0.8]; const v = new T.Vector3(WX(p[0]), p[2] + 0.05, WZ(p[1])); if (k) wire.push(pv, v); pv = v; if (k % 2 && k < n) pts.push(p); } }); });
    for (let i = wire.length % 2; i; i--) wire.pop();
    G.add(wireMesh(wire, 0.03, "#7a7a86"));
    const im = new T.InstancedMesh(new T.SphereGeometry(0.075, 6, 5), new T.MeshBasicMaterial({ toneMapped: false }), pts.length); const d = new T.Object3D();
    pts.forEach((p, i) => { d.position.set(WX(p[0]), p[2], WZ(p[1])); d.updateMatrix(); im.setMatrixAt(i, d.matrix); im.setColorAt(i, new T.Color(i % 7 === 3 ? "#ff8fb1" : i % 7 === 5 ? "#7ee8ff" : "#ffe2a8")); }); G.add(im); }

  {
    // fireworks every so often over the sea
    R4.fw = []; for (let k = 0; k < 2; k++) { const n = 140, geo = new T.BufferGeometry(); geo.setAttribute("position", new T.BufferAttribute(new Float32Array(n * 3), 3)); const pts = new T.Points(geo, new T.PointsMaterial({ size: 3.2, sizeAttenuation: false, transparent: true, color: "#ffffff", blending: T.AdditiveBlending, depthWrite: false, toneMapped: false, fog: false })); pts.visible = false; scene.add(pts); const v = []; for (let i = 0; i < n; i++) { const u = Math.random() * 2 - 1, a = Math.random() * Math.PI * 2, s = Math.sqrt(1 - u * u); v.push([s * Math.cos(a), u, s * Math.sin(a)]); } R4.fw.push({ pts, v, n, t0: -99 }); }
  }
  function fairFrame(t, dt) {
    if (R4.wheel) R4.wheel.rotation.z = Math.sin(t * 0.6) * 0.15;
    if (R4.arc && Math.floor(t * 5) !== R4.arc.k) { R4.arc.k = Math.floor(t * 5); const c = new T.Color(); for (let i = 0; i < R4.arc.n; i++) { c.setHSL(((i + R4.arc.k) % 12) / 12, 1, 0.6); R4.arc.im.setColorAt(i, c); } R4.arc.im.instanceColor.needsUpdate = true; }
    R4.fw.forEach((f, k) => { const period = 9 + k * 4, ph = (t + k * 5) % period;
      if (ph < 0.05 && t - f.t0 > 2) { f.t0 = t; f.c = [WX(20 + Math.random() * 140), 32 + Math.random() * 14, WZ(60 + Math.random() * 60)]; f.pts.material.color.setHSL(Math.random(), 1, 0.65); }
      const a = t - f.t0; if (a > 0 && a < 2.6) { f.pts.visible = true; const pos = f.pts.geometry.attributes.position.array, R = 14 * (1 - Math.exp(-a * 2.2)); for (let i = 0; i < f.n; i++) { pos[i * 3] = f.c[0] + f.v[i][0] * R; pos[i * 3 + 1] = f.c[1] + f.v[i][1] * R - a * a * 1.2; pos[i * 3 + 2] = f.c[2] + f.v[i][2] * R; } f.pts.geometry.attributes.position.needsUpdate = true; f.pts.material.opacity = Math.max(0, 1 - a / 2.6); } else f.pts.visible = false; });
  }

  // ---------- small details along the boardwalk ----------
  // life rings on the railing
  [19, 43, 65, 95, 117, 143, 167].forEach((x) => { const ring = new T.Mesh(new T.TorusGeometry(0.36, 0.1, 8, 20), new T.MeshLambertMaterial({ map: tex(64, 8, (g) => { for (let k = 0; k < 8; k++) { g.fillStyle = k % 2 ? "#f4f1e8" : "#e8502c"; g.fillRect(k * 8, 0, 8, 8); } }) })); ring.position.set(WX(x), 0.62, WZ(13.78)); G.add(ring); });
  // coin telescopes looking out to sea
  [[70.5, 13.2], [91, 13.2], [121, 13.2]].forEach(([x, y]) => { cyl(x, y, 0, 1.05, 0.07, 0.1, "#2a5b63", 8, { solid: 1 }); const b = new T.Mesh(new T.CylinderGeometry(0.16, 0.22, 0.7, 10), lam("#3a8f99")); b.rotation.x = Math.PI / 2 - 0.2; b.position.set(WX(x), 1.25, WZ(y + 0.05)); G.add(b); [-0.1, 0.1].forEach((o) => { const e = new T.Mesh(new T.CylinderGeometry(0.06, 0.06, 0.12, 8), lam("#15161c")); e.rotation.x = Math.PI / 2; e.position.set(WX(x + o), 1.32, WZ(y - 0.32)); G.add(e); }); });
  // bins next to lamps, banners on lamp posts
  for (let x = 6; x <= 174; x += 24) if (Math.abs(x - 150) > 5) { cyl(x + 1.1, 13.1, 0, 0.85, 0.24, 0.26, "#1d2a24", 10, { solid: 1 }); cyl(x + 1.1, 13.1, 0.85, 0.92, 0.28, 0.28, "#1d2a24", 10); }
  const banT = [0, 1].map((i) => textTex([["≋", 300, "#ffffff", 800, 0.42], ["GLOWFIN", 70, "#ffffff", 800, 0.85]], { w: 256, h: 512, bg: i ? "#d6337a" : "#1a8f9c" }));
  for (let x = 18; x <= 174; x += 12) if (Math.abs(x - 150) > 5) { box(x - 0.02, 13.2, x + 0.62, 13.24, 3.45, 3.5, lam("#1d2a24")); plate(banT[(x / 12) % 2 | 0], x + 0.32, 13.255, 2.9, 0.55, 1.1, { tone: true }); plate(banT[(x / 12) % 2 | 0], x + 0.32, 13.245, 2.9, 0.55, 1.1, { tone: true, ry: Math.PI }); }
  // flower planters around the plaza
  [[74.6, 11.4], [85.4, 11.4], [86.6, 11.4]].forEach(([x, y], i) => { box(x - 0.7, y - 0.4, x + 0.7, y + 0.4, 0, 0.55, lam("#6b4a32"), { solid: 1 }); const im = new T.InstancedMesh(new T.SphereGeometry(0.12, 6, 5), new T.MeshLambertMaterial(), 14); const d = new T.Object3D(); for (let k = 0; k < 14; k++) { d.position.set(WX(x - 0.55 + (k % 7) * 0.18), 0.62 + (k % 3) * 0.04, WZ(y - 0.18 + (k > 6 ? 0.32 : 0))); d.updateMatrix(); im.setMatrixAt(k, d.matrix); im.setColorAt(k, new T.Color(["#ff6fa8", "#ffd84a", "#f4f1e8", "#9b7bff"][(k + i) % 4])); } G.add(im); });
  // popcorn cart by the Cinema: four wheels, push handle, glass case full of popcorn, little sign on top
  { const x = 50.6, y = 5.4, red = lam("#c8202c");
    box(x - 0.7, y - 0.42, x + 0.7, y + 0.42, 0.42, 1.12, red, { solid: 1 }); box(x - 0.74, y - 0.46, x + 0.74, y + 0.46, 1.1, 1.16, lam("#d6a84a"));
    const glass = new T.Mesh(new T.BoxGeometry(1.4, 0.7, 0.84), new T.MeshPhongMaterial({ color: "#fff1c8", transparent: true, opacity: 0.25, shininess: 90, depthWrite: false })); glass.position.set(WX(x), 1.51, WZ(y)); G.add(glass);
    [[-0.7, -0.42], [0.7, -0.42], [-0.7, 0.42], [0.7, 0.42]].forEach(([a, b]) => cyl(x + a, y + b, 1.16, 1.86, 0.025, 0.025, "#d6a84a", 6));
    const pop = new T.InstancedMesh(new T.SphereGeometry(0.06, 6, 5), new T.MeshLambertMaterial({ emissive: "#3a3010" }), 120); const d = new T.Object3D();
    for (let k = 0; k < 120; k++) { d.position.set(WX(x - 0.62 + Math.random() * 1.24), 1.2 + Math.random() * 0.28, WZ(y - 0.36 + Math.random() * 0.72)); d.updateMatrix(); pop.setMatrixAt(k, d.matrix); pop.setColorAt(k, new T.Color(k % 3 ? "#fff4d6" : "#ffe08a")); } G.add(pop);
    const kettle = new T.Mesh(new T.SphereGeometry(0.16, 10, 8), lam("#b9bdc8")); kettle.position.set(WX(x), 1.68, WZ(y)); G.add(kettle);
    box(x - 0.66, y - 0.38, x + 0.66, y + 0.38, 1.83, 1.86, glow("#ffe9b0"));
    const roof = new T.Mesh(new T.ConeGeometry(1.08, 0.38, 4), lam("#c8202c")); roof.rotation.y = Math.PI / 4; roof.scale.set(1, 1, 0.62); roof.position.set(WX(x), 2.05, WZ(y)); G.add(roof);
    box(x - 0.6, y - 0.03, x + 0.6, y + 0.03, 2.2, 2.55, lam("#1b1c24"));
    plate(textTex([["POPCORN", 150, "#ffd84a", 800, 0.5, "#ff9a3a"]], { w: 1024, h: 300 }), x, y + 0.04, 2.375, 1.15, 0.33, { alpha: true });
    plate(textTex([["POPCORN", 150, "#ffd84a", 800, 0.5, "#ff9a3a"]], { w: 1024, h: 300 }), x, y - 0.04, 2.375, 1.15, 0.33, { alpha: true, ry: Math.PI });
    // wheels: axles run across the cart
    const wg = new T.CylinderGeometry(0.3, 0.3, 0.07, 18), wm = lam("#1d1e24"), hm = lam("#d6a84a");
    [[-0.5, -0.47], [0.5, -0.47], [-0.5, 0.47], [0.5, 0.47]].forEach(([a, b]) => { const w = new T.Mesh(wg, wm); w.rotation.x = Math.PI / 2; w.position.set(WX(x + a), 0.3, WZ(y + b)); G.add(w); const h = new T.Mesh(new T.CylinderGeometry(0.08, 0.08, 0.09, 10), hm); h.rotation.x = Math.PI / 2; h.position.copy(w.position); G.add(h); });
    beam([x + 0.7, y - 0.3, 0.95], [x + 1.15, y - 0.3, 1.05], 0.025, "#d6a84a"); beam([x + 0.7, y + 0.3, 0.95], [x + 1.15, y + 0.3, 1.05], 0.025, "#d6a84a"); beam([x + 1.15, y - 0.32, 1.05], [x + 1.15, y + 0.32, 1.05], 0.03, "#1d1e24");
    plate(textTex([["FRESH · HOT · BUTTERY", 70, "#ffffff", 700, 0.5]], { w: 1024, h: 160 }), x, y + 0.43, 0.78, 1.3, 0.2, { alpha: true, tone: true });
    plight("#ffe2a0", 0.8, 6, x, y + 1, 2.2); }
  // chalkboard outside the Lounge
  { const x = 96.2, y = 1.5, H = 1.15, A = 0.24, wood = lam("#6a4a30");
    const board = textTex([["TONIGHT", 90, "#ffd84a", 800, 0.2], ["pool night", 74, "#ffffff", 600, 0.45], ["jukebox open", 74, "#ffffff", 600, 0.65], ["cards at 10", 74, "#7ee8ff", 600, 0.85]], { w: 512, h: 640, bg: "#22302a", border: "#8a6a48", bw: 24 });
    const frame = new T.Group(); frame.position.set(WX(x), H * Math.cos(A), WZ(y)); G.add(frame);
    [1, -1].forEach((sd) => { const pv = new T.Group(); pv.rotation.x = -sd * A; frame.add(pv);
      const pan = new T.Mesh(new T.BoxGeometry(0.92, H, 0.035), wood); pan.position.set(0, -H / 2, 0); pv.add(pan);
      const face = new T.Mesh(new T.PlaneGeometry(0.84, H - 0.08), new T.MeshBasicMaterial({ map: board, toneMapped: true })); face.position.set(0, -H / 2, sd * 0.019); if (sd < 0) face.rotation.y = Math.PI; pv.add(face); });
    const hinge = new T.Mesh(new T.CylinderGeometry(0.025, 0.025, 0.96, 8), lam("#3a3a40")); hinge.rotation.z = Math.PI / 2; frame.add(hinge);
    [-0.4, 0.4].forEach((o) => { const ch = new T.Mesh(new T.CylinderGeometry(0.006, 0.006, 2 * H * Math.sin(A) * 0.55, 4), lam("#9a9aa2")); ch.rotation.x = Math.PI / 2; ch.position.set(o, -H * 0.45 * Math.cos(A), 0); frame.add(ch); });
    SOL.push([x - 0.5, y - 0.35, x + 0.5, y + 0.35]); }
  // "OPEN" sign on the pretzel stand and posters in the arcade window
    [].forEach(([x, y, c]) => plate(textTex([["HIGH", 70, c, 800, 0.3, c], ["SCORE", 70, "#fff", 800, 0.6], ["★★★", 70, c, 800, 0.85]], { w: 256, h: 320, bg: "#120a24" }), x, y + 0.02, 2.0, 0.8, 1.0, { tone: false }));
  // a mailbox and a news box against the hedge by the pretzel stand, a proper flower cart in front of the first cabin
  { // mailbox on a post
    cyl(141.4, 0.7, 0, 1.0, 0.05, 0.05, "#2b3138", 8); box(141.15, 0.45, 141.65, 0.95, 1.0, 1.3, lam("#2a4f9e")); const top = new T.Mesh(new T.CylinderGeometry(0.25, 0.25, 0.5, 14, 1, false, 0, Math.PI), lam("#2a4f9e")); top.rotation.set(0, 0, Math.PI / 2); top.rotation.order = "ZYX"; top.position.set(WX(141.4), 1.3, WZ(0.7)); top.rotation.set(Math.PI / 2, 0, Math.PI / 2); G.add(top);
    plate(textTex([["MAIL", 110, "#ffffff", 800, 0.5]], { w: 512, h: 180 }), 141.4, 0.96, 1.15, 0.4, 0.14, { tone: true }); SOL.push([141.1, 0.4, 141.7, 1.0]);
    // news box: legs, glass window with a paper inside, coin slot
    [[142.2, 0.5], [142.8, 0.5], [142.2, 0.95], [142.8, 0.95]].forEach(([x, y]) => cyl(x, y, 0, 0.35, 0.025, 0.025, "#2b3138", 6));
    box(142.1, 0.42, 142.9, 1.02, 0.35, 1.15, lam("#c8202c")); box(142.2, 1.02, 142.8, 1.04, 0.62, 1.0, new T.MeshPhongMaterial({ color: "#dff3ff", transparent: true, opacity: 0.35 }));
    plate(textTex([["THE TIDE", 70, "#111", 800, 0.2], ["Fireworks", 46, "#333", 700, 0.45], ["tonight!", 46, "#333", 700, 0.62], ["▬▬▬▬", 40, "#999", 400, 0.85]], { w: 256, h: 300, bg: "#f2efe6" }), 142.5, 1.025, 0.8, 0.5, 0.34, { tone: true });
    plate(textTex([["NEWS", 110, "#fff", 800, 0.5]], { w: 512, h: 180 }), 142.5, 1.03, 1.08, 0.5, 0.12, { tone: true }); SOL.push([142.05, 0.4, 142.95, 1.05]);
    // flower cart: wooden bed on two big spoked wheels, handle and legs, tin buckets full of real flowers, a little umbrella
    const fx = 144.6, fy = 2.0, wood = lam("#8a5a36"), dark = lam("#5a3a22");
    box(fx - 0.9, fy - 0.45, fx + 0.9, fy + 0.45, 0.62, 0.7, wood); box(fx - 0.92, fy - 0.47, fx + 0.92, fy - 0.43, 0.62, 0.95, dark); box(fx - 0.92, fy + 0.43, fx + 0.92, fy + 0.47, 0.62, 0.95, dark); box(fx - 0.92, fy - 0.47, fx - 0.88, fy + 0.47, 0.62, 0.95, dark); box(fx + 0.88, fy - 0.47, fx + 0.92, fy + 0.47, 0.62, 0.95, dark);
    [-1, 1].forEach((sd) => { const w = new T.Group(); w.position.set(WX(fx + 0.2), 0.5, WZ(fy + sd * 0.55)); G.add(w); const rim = new T.Mesh(new T.TorusGeometry(0.45, 0.04, 6, 24), dark); w.add(rim); for (let k = 0; k < 8; k++) { const sp = new T.Mesh(new T.BoxGeometry(0.03, 0.88, 0.03), dark); sp.rotation.z = k / 8 * Math.PI; w.add(sp); } const hub = new T.Mesh(new T.CylinderGeometry(0.07, 0.07, 0.1, 10), dark); hub.rotation.x = Math.PI / 2; w.add(hub); });
    beam([fx + 0.2, fy - 0.55, 0.5], [fx + 0.2, fy + 0.55, 0.5], 0.03, "#3a2a1a");
    [[-0.8, -0.38], [-0.8, 0.38]].forEach(([a, b]) => beam([fx + a, fy + b, 0], [fx + a, fy + b, 0.62], 0.035, "#5a3a22"));
    beam([fx - 0.9, fy - 0.35, 0.7], [fx - 1.5, fy - 0.35, 0.82], 0.03, "#5a3a22"); beam([fx - 0.9, fy + 0.35, 0.7], [fx - 1.5, fy + 0.35, 0.82], 0.03, "#5a3a22"); beam([fx - 1.5, fy - 0.37, 0.82], [fx - 1.5, fy + 0.37, 0.82], 0.03, "#5a3a22");
    const tin = new T.MeshPhongMaterial({ color: "#aab2bf", shininess: 70 }), stemM = lam("#3f7a32");
    const kinds = [{ c: "#e8364f", kind: "rose" }, { c: "#ffd84a", kind: "daisy" }, { c: "#ff8fb1", kind: "tulip" }, { c: "#ffffff", kind: "daisy" }, { c: "#c45be0", kind: "tulip" }];
    [[-0.55, -0.18], [-0.05, 0.15], [0.45, -0.15], [0.55, 0.22], [-0.45, 0.22]].forEach(([a, b], i) => { const bx = fx + a, by = fy + b; cyl(bx, by, 0.7, 1.0, 0.13, 0.15, tin, 12); const kd = kinds[i % kinds.length];
      for (let k = 0; k < 7; k++) { const ang = k / 7 * Math.PI * 2, rr = 0.06 + (k % 2) * 0.04, tx = bx + Math.cos(ang) * rr * 2.2, ty = by + Math.sin(ang) * rr * 2.2, tz = 1.3 + (k % 3) * 0.07; beam([bx + Math.cos(ang) * rr * 0.5, by + Math.sin(ang) * rr * 0.5, 0.95], [tx, ty, tz], 0.008, stemM);
        if (kd.kind === "tulip") { const h = new T.Mesh(new T.CylinderGeometry(0.045, 0.025, 0.09, 6), lam(kd.c, "#200810")); h.position.set(WX(tx), tz + 0.04, WZ(ty)); G.add(h); }
        else if (kd.kind === "rose") { const h = new T.Mesh(new T.SphereGeometry(0.045, 8, 6), lam(kd.c, "#200508")); h.scale.y = 0.8; h.position.set(WX(tx), tz + 0.03, WZ(ty)); G.add(h); }
        else { for (let q = 0; q < 6; q++) { const pa = q / 6 * Math.PI * 2, pe = new T.Mesh(new T.SphereGeometry(0.03, 6, 4), lam(kd.c, "#202020")); pe.scale.set(1.3, 0.35, 0.7); pe.position.set(WX(tx) + Math.cos(pa) * 0.035, tz + 0.02, WZ(ty) + Math.sin(pa) * 0.035); pe.rotation.y = -pa; G.add(pe); } const ce = new T.Mesh(new T.SphereGeometry(0.02, 6, 4), lam("#e0a020")); ce.position.set(WX(tx), tz + 0.03, WZ(ty)); G.add(ce); } } });
    cyl(fx + 0.85, fy, 0.7, 2.3, 0.025, 0.025, "#e9e2cf", 6); const um = new T.Mesh(new T.ConeGeometry(1.1, 0.4, 12, 1, true), new T.MeshLambertMaterial({ side: T.DoubleSide, map: tex(256, 32, (g) => { for (let i = 0; i < 12; i++) { g.fillStyle = i % 2 ? "#ffffff" : "#3fae7a"; g.fillRect(i * 22, 0, 22, 32); } }) })); um.position.set(WX(fx + 0.85), 2.25, WZ(fy)); G.add(um);
    box(fx - 0.5, fy + 0.47, fx + 0.3, fy + 0.49, 0.72, 0.92, lam("#22302a")); plate(textTex([["FLOWERS", 90, "#ffffff", 700, 0.5]], { w: 512, h: 200 }), fx - 0.1, fy + 0.495, 0.82, 0.76, 0.18, { alpha: true, tone: true });
    SOL.push([fx - 1.6, fy - 0.6, fx + 0.95, fy + 0.6]); }

  // ---------- sea life and buoys ----------
  const SEA = { gulls: [], buoys: [], dol: [] };
  { const gullBody = new T.SphereGeometry(1, 10, 8), wingR = (() => { const sh = new T.Shape(); sh.moveTo(0, -0.1); sh.lineTo(0.22, -0.07); sh.lineTo(0.5, 0.02); sh.lineTo(0.2, 0.06); sh.lineTo(0, 0.08); const g = new T.ExtrudeGeometry(sh, { depth: 0.02, bevelEnabled: false }); g.rotateX(Math.PI / 2); return g; })(), wingL = wingR.clone().scale(-1, 1, 1);
    const gull = (fly) => { const g = new T.Group(); const b = new T.Mesh(gullBody, lam("#f2f2f2")); b.scale.set(0.12, 0.1, 0.22); g.add(b); const h = new T.Mesh(gullBody, lam("#f2f2f2")); h.scale.setScalar(0.07); h.position.set(0, 0.08, 0.17); g.add(h); const bk = new T.Mesh(new T.ConeGeometry(0.025, 0.08, 5), lam("#ffb02e")); bk.rotation.x = Math.PI / 2; bk.position.set(0, 0.07, 0.26); g.add(bk);
      g.wings = [-1, 1].map((sd) => { const w = new T.Mesh(sd < 0 ? wingL : wingR, new T.MeshLambertMaterial({ color: "#dcdfe6", side: T.DoubleSide })); w.position.set(sd * 0.1, 0.05, 0.02); g.add(w); return w; }); if (!fly) g.wings.forEach((w, i) => { w.visible = false; const f = new T.Mesh(gullBody, lam("#b9bec8")); f.scale.set(0.035, 0.075, 0.19); f.position.set((i ? 1 : -1) * 0.095, 0.035, -0.05); f.rotation.x = 0.12; g.add(f); }); scene.add(g); return g; };
    [[10, 13.9], [58, 13.9], [104, 13.9], [146.1, 30]].forEach(([x, y], k) => { const g = gull(false); g.position.set(WX(x), 1.22, WZ(y)); g.rotation.y = [0.6, 2.2, 4.0, 5.3][k]; });
    for (let k = 0; k < 4; k++) SEA.gulls.push({ g: gull(true), cx: 30 + k * 38, cy: 24 + k * 6, r: 8 + k * 3, h: 9 + k * 2, sp: 0.25 + k * 0.05, ph: k * 1.7 }); }
  [[40, 45], [110, 60], [175, 35], [-10, 70]].forEach(([x, y], i) => { const g = new T.Group(); g.position.set(WX(x), -2.3, WZ(y)); scene.add(g); const b = new T.Mesh(new T.CylinderGeometry(0.35, 0.6, 1.6, 10), lam(i % 2 ? "#c8202c" : "#2f8f4e")); b.position.y = 0.6; g.add(b); const l = new T.Mesh(new T.SphereGeometry(0.16, 8, 6), new T.MeshBasicMaterial({ color: i % 2 ? "#ff4a4a" : "#4aff7a", toneMapped: false })); l.position.y = 1.55; g.add(l); SEA.buoys.push({ g, l, ph: i * 1.3 }); });
  { const dolG = new T.SphereGeometry(1, 12, 8);
    for (let k = 0; k < 3; k++) { const g = new T.Group(); const b = new T.Mesh(dolG, lam("#5b6b84")); b.scale.set(0.35, 0.35, 1.3); g.add(b); const f = new T.Mesh(new T.ConeGeometry(0.18, 0.5, 4), lam("#5b6b84")); f.position.set(0, 0.42, 0.05); f.rotation.x = -0.4; g.add(f); const tl = new T.Mesh(new T.BoxGeometry(0.8, 0.05, 0.3), lam("#5b6b84")); tl.position.z = -1.3; g.add(tl); scene.add(g); SEA.dol.push({ g, x: 60 + k * 4, y: 58 + k * 2.5, ph: k * 0.7 }); } }
  function seaFrame(t) {
    SEA.gulls.forEach((s) => { const a = t * s.sp + s.ph; s.g.position.set(WX(s.cx + Math.cos(a) * s.r), s.h + Math.sin(t * 0.7 + s.ph) * 0.6, WZ(s.cy + Math.sin(a) * s.r)); s.g.rotation.y = -a; s.g.rotation.z = 0.3; const f = Math.sin(t * 9 + s.ph) * 0.5; s.g.wings[0].rotation.z = f; s.g.wings[1].rotation.z = -f; });
    SEA.buoys.forEach((b) => { b.g.position.y = -2.3 + Math.sin(t * 1.1 + b.ph) * 0.2; b.g.rotation.z = Math.sin(t * 0.9 + b.ph) * 0.12; b.l.visible = ((t + b.ph) % 2.4) < 0.5; });
    // a little pod of dolphins jumps now and then, out past the railing
    const cyc = 11, ph = t % cyc, run = Math.floor(t / cyc);
    SEA.dol.forEach((d, i) => { const k = (ph - i * 0.45) / 1.6; const base = 15 + (run * 37) % 70; /* round 15: open water only, clear of the marina, pier and boats */ if (k > 0 && k < 1) { d.g.visible = true; const x = base + d.x - 60 + k * 9; d.g.position.set(WX(x), -3.9 + Math.sin(k * Math.PI) * 4.1, WZ(d.y)); d.g.rotation.set(0, Math.PI / 2, 0); d.g.rotateX(-Math.cos(k * Math.PI) * 0.9); } else d.g.visible = false; });
  }

  // ---------- NPCs: other visitors strolling, sitting, chatting ----------
  const NPCS = [];
  function bubbleTex(s) { return textTex([[s, 64, "#14151a", 700, 0.5]], { w: 640, h: 150, bg: "#ffffff" }); }
  function npc(o) {
    const g = friend(o.col, o.s || 1.0, Object.assign(o.hat ? { acc: "cap", accC: o.hat } : {}, o.look || {}));
    if (o.item === "guitar") { // body held flat against the tummy, neck out to the left hand, right hand over the sound hole
      const gw = new T.MeshLambertMaterial({ color: "#c27a34", emissive: "#1a0c04" }), gd = lam("#4a2a14"), gp = new T.Group(); gp.position.set(-0.03, 0.74, 0.2); gp.rotation.z = 0.55; g.add(gp);
      const lo = new T.Mesh(new T.CylinderGeometry(0.17, 0.17, 0.09, 18), gw); lo.rotation.x = Math.PI / 2; lo.position.y = -0.07; gp.add(lo);
      const up = new T.Mesh(new T.CylinderGeometry(0.13, 0.13, 0.09, 18), gw); up.rotation.x = Math.PI / 2; up.position.y = 0.12; gp.add(up);
      const hole = new T.Mesh(new T.CircleGeometry(0.045, 14), lam("#1a0e06")); hole.position.set(0, 0.04, 0.047); gp.add(hole);
      const br = new T.Mesh(new T.BoxGeometry(0.12, 0.025, 0.02), gd); br.position.set(0, -0.12, 0.05); gp.add(br);
      const nk = new T.Mesh(new T.BoxGeometry(0.055, 0.5, 0.035), gd); nk.position.set(0, 0.47, 0.02); gp.add(nk);
      const hd = new T.Mesh(new T.BoxGeometry(0.08, 0.13, 0.03), lam("#2a160a")); hd.position.set(0, 0.78, 0.01); hd.rotation.x = -0.25; gp.add(hd);
      for (let k = 0; k < 4; k++) { const st = new T.Mesh(new T.BoxGeometry(0.003, 0.82, 0.003), lam("#e8e2d0")); st.position.set(-0.012 + k * 0.008, 0.3, 0.05); gp.add(st); }
      const strap = new T.Mesh(new T.TorusGeometry(0.27, 0.012, 4, 20, Math.PI * 0.9), lam("#3a2a20")); strap.position.set(0.02, 0.86, 0); strap.rotation.set(0, 0, 0.9); g.add(strap);
      const L = g.userData.limbs; L.arms[0].rotation.set(-0.75, 0, 0.55); L.arms[1].rotation.set(-1.25, 0, 0.12); }
    // things people carry sit in the right hand; the hand group stays upright while the arm is held forward
    const hand = (() => { const L = g.userData.limbs; if (!L || !o.item || o.item === "guitar") return null; L.arms[1].rotation.x = -0.9; const h = new T.Group(); h.position.set(0, -0.52, 0.02); h.rotation.x = 0.9; L.arms[1].add(h); return h; })();
    if (o.item === "balloon") { const bl = new T.Mesh(new T.SphereGeometry(0.22, 12, 10), lam(o.bcol || "#ff6fa8", "#331022")); bl.scale.y = 1.15; bl.position.set(0, 1.45, 0); hand.add(bl); const kn = new T.Mesh(new T.ConeGeometry(0.04, 0.06, 6), lam(o.bcol || "#ff6fa8")); kn.position.set(0, 1.18, 0); hand.add(kn); const str = new T.Mesh(new T.CylinderGeometry(0.005, 0.005, 1.16, 4), lam("#ddd")); str.position.set(0, 0.6, 0); hand.add(str); }
    if (o.item === "icecream") { const c = new T.Mesh(new T.ConeGeometry(0.05, 0.16, 8), lam("#d6a84a")); c.rotation.x = Math.PI; c.position.set(0, 0.06, 0.02); hand.add(c); const sc = new T.Mesh(new T.SphereGeometry(0.065, 8, 6), lam("#ff9ec0")); sc.position.set(0, 0.16, 0.02); hand.add(sc); }
    if (o.item === "pretzel") { const pz = new T.Mesh(pretzelGeo(0.11, 0.12), PRETZEL_M); pz.position.set(0, 0.07, 0.05); hand.add(pz); }
    if (o.sit) poseSit(g);
    if (o.item && g.userData.limbs) g.userData.holds = 1;
    o.z0 = o.z !== undefined ? o.z : (o.sit ? 0.42 : 0); if (o.sit) o.z0 += 0.03 - 0.47 * (o.s || 1) * 1.08; g.position.set(WX(o.x || o.path[0][0]), o.z0, WZ(o.y || o.path[0][1])); g.rotation.y = o.yaw || 0; scene.add(g);
    if (o.path) { o.seg = []; o.L = 0; for (let i = 0; i < o.path.length - 1 + (o.loop ? 1 : 0); i++) { const a = o.path[i], b = o.path[(i + 1) % o.path.length], l = Math.hypot(b[0] - a[0], b[1] - a[1]); o.seg.push({ a, b, l, s: o.L }); o.L += l; } o.d = (o.start || 0) * o.L; }
    if (o.say) { o.bub = new T.Sprite(new T.SpriteMaterial({ map: bubbleTex(o.say[0]), toneMapped: false, depthWrite: false })); o.bub.scale.set(1.35, 0.32, 1); o.bub.position.y = 2.15; g.add(o.bub); o.bub.visible = false; o.bt = o.say.map(bubbleTex); }
    o.g = g; NPCS.push(o); return o;
  }
  const NPC_COLS = ["#E2607A", "#F2A541", "#5BB6E0", "#8C6BE0", "#3FBF9F", "#E07AC0", "#6F8FE8", "#D9C24A", "#EB7F5E", "#56C46A"];
  // strollers
  npc({ col: NPC_COLS[0], path: [[8, 6.2], [140, 6.2]], sp: 1.0, start: 0.1 });
  npc({ col: NPC_COLS[1], path: [[8, 7.0], [140, 7.0]], sp: 1.0, start: 0.1, item: "balloon", bcol: "#3fe0e8" });
  npc({ col: NPC_COLS[2], path: [[20, 9.6], [172, 9.6]], sp: 0.9, start: 0.55, hat: "#2b3138" });
  npc({ col: NPC_COLS[3], path: [[30, 5.2], [120, 5.2]], sp: 1.15, start: 0.8, item: "icecream" });
  npc({ col: NPC_COLS[4], path: [[4, 10.9], [174, 10.9]], sp: 3.2, start: 0.3, hop: 2 });            // a jogger
  npc({ col: NPC_COLS[5], path: [[148.5, 16], [148.5, 35], [151.5, 35], [151.5, 16]], loop: 1, sp: 0.8 }); // pier walk
  npc({ col: NPC_COLS[6], s: 0.75, path: Array.from({ length: 20 }, (_, k) => [80 + Math.cos(k / 20 * Math.PI * 2) * 3.35, 6.8 + Math.sin(k / 20 * Math.PI * 2) * 3.35]), loop: 1, sp: 1.3, ring: 1, item: "balloon", bcol: "#ffd84a" }); // kid round the fountain
  // sitting on benches, looking at the sea
  [[60, NPC_COLS[7]], [61.0, NPC_COLS[8]], [108, NPC_COLS[9]], [132, NPC_COLS[2]]].forEach(([x, c], i) => npc({ col: c, x: x - 0.5, y: 12.3, sit: true, yaw: 0, say: i === 0 ? ["Look at the moon!", "So pretty out here"] : i === 1 ? ["Movie at 9:30?", "Yes please"] : null, sayEvery: 7 + i }));
  // standing about
  npc({ col: NPC_COLS[0], x: 70.5, y: 12.35, yaw: 0, hat: "#c8202c" });                                    // at a telescope
  npc({ col: NPC_COLS[3], x: 138.6, y: 1.35, yaw: 0, s: 1.0, hat: "#f4f1e8" });                                      // pretzel seller
  npc({ col: NPC_COLS[8], x: 138.4, y: 3.6, yaw: Math.PI * 0.95, item: "pretzel" });                                // customer
  npc({ col: NPC_COLS[9], x: 51.6, y: 6.2, yaw: Math.PI * 1.2, hat: "#c8202c" });                                   // popcorn seller
  npc({ col: NPC_COLS[5], x: 85.2, y: 9.2, yaw: Math.PI * 1.25, item: "guitar", busk: 1 });                         // busker by the plaza
  npc({ col: NPC_COLS[1], x: 103.6, y: 3.4, yaw: Math.PI * 0.6, say: ["Pool after this?", "Loser buys pretzels"], sayEvery: 6 });  // chatting pair
  npc({ col: NPC_COLS[6], x: 105.0, y: 3.2, yaw: -Math.PI * 0.6, say: ["You're on!", "Ha, deal"], sayEvery: 6, sayOff: 3 });
  npc({ col: NPC_COLS[4], x: 121.6, y: 1.0, yaw: 0, s: 0.75 });                                                    // kid peeking in the arcade
  npc({ col: NPC_COLS[7], x: -20, y: 10, yaw: Math.PI * 0.5 }); npc({ col: NPC_COLS[2], x: -48, y: 10.5, yaw: 0.3, item: "balloon", bcol: "#ff6fa8" }); npc({ col: NPC_COLS[9], x: -38, y: 9.6, yaw: Math.PI });
  [[193.4, 2.6, NPC_COLS[1], ["Best spot on the beach", "Pass the marshmallows"]], [198.6, 2.8, NPC_COLS[5], null], [196.2, 6.7, NPC_COLS[9], ["Did you see that dolphin?", "No way!"]]].forEach(([x, y, c, say], i) => npc({ col: c, x, y, z: -0.25 + 0.43 - 0.06, sit: true, yaw: Math.atan2(196 - x, 4 - y), say, sayEvery: 8 + i, sayOff: i * 3 }));
  npc({ col: NPC_COLS[2], path: [[184, 9], [250, 9]], z: -0.25, sp: 0.7, start: 0.4 });
  // people in the park and on the town sidewalks
  npc({ col: NPC_COLS[4], x: 76.8, y: -7.6, sit: true, yaw: 0 }); npc({ col: NPC_COLS[7], x: 83.2, y: -7.6, sit: true, yaw: 0 }); npc({ col: NPC_COLS[0], path: [[79.2, -26], [79.2, -2]], sp: 0.8, start: 0.6 });
  npc({ col: NPC_COLS[6], path: [[-40, -30.5], [240, -30.5]], sp: 1.1, start: 0.2 }); npc({ col: NPC_COLS[3], path: [[-40, -39.6], [240, -39.6]], sp: 1.0, start: 0.7 }); npc({ col: NPC_COLS[8], path: [[-40, -39.9], [240, -39.9]], sp: 1.0, start: 0.71, item: "icecream" });
  // a bigger crowd: pairs and groups strolling at different speeds, a queue at the ice cream window, people at the arcade window
  [[3.2, 0.9, 0.05, 0], [3.7, 0.9, 0.05, 2], [8.0, 1.05, 0.35, 5], [8.5, 1.05, 0.35, 7], [4.6, 0.8, 0.62, 1], [10.2, 1.2, 0.8, 3], [5.6, 0.95, 0.9, 6], [6.0, 0.95, 0.91, 8], [9.0, 1.3, 0.15, 9], [11.6, 0.85, 0.48, 4], [4.0, 1.1, 0.27, 2], [7.6, 0.75, 0.7, 7]].forEach(([y, sp, st, c], i) => npc({ col: NPC_COLS[c], path: [[2, y], [176, y]], sp, start: st, s: i % 5 === 4 ? 0.75 : 1, item: i % 6 === 1 ? "icecream" : i % 6 === 4 ? "balloon" : i % 6 === 5 ? "pretzel" : null, bcol: ["#ff6fa8", "#3fe0e8", "#ffd84a"][i % 3], hat: i % 4 === 2 ? "#2b3138" : null }));
  [[40.2, 1.5], [41.4, 2.2], [42.3, 2.9]].forEach(([x, y], i) => npc({ col: NPC_COLS[(i * 3 + 1) % 10], x, y, yaw: Math.PI, item: i === 0 ? "icecream" : null, say: i === 1 ? ["Mint or cookie dough?", "Both. Obviously."] : null, sayEvery: 8 }));
  npc({ col: NPC_COLS[2], x: 115.35, y: 1.6, yaw: Math.PI }); npc({ col: NPC_COLS[4], x: 116.6, y: 2.2, yaw: Math.PI, s: 0.75 }); npc({ col: NPC_COLS[9], x: 120.55, y: 1.6, yaw: Math.PI * 0.9, say: ["Skee ball inside!", "I'm saving up for the whale"], sayEvery: 10, sayOff: 2 });
  // music notes over the busker
  const NOTES = []; { const nt = textTex([["♪", 200, "#ffd84a", 800, 0.5, "#ff9a3a"]], { w: 256, h: 256 }); for (let k = 0; k < 4; k++) { const sp = new T.Sprite(new T.SpriteMaterial({ map: nt, transparent: true, depthWrite: false, toneMapped: false })); sp.scale.set(0.35, 0.35, 1); scene.add(sp); NOTES.push(sp); } }
  // things walkers step around: [map x, map y, radius]
  const NPC_OBST = [[80, 6.8, 2.95], [75.0, 4.0, 0.5], [84.8, 3.3, 0.5], [86.2, 3.3, 0.5], [87.6, 3.3, 0.5], [83.2, 4.1, 0.5], [50.8, 5.4, 1.15], [85.2, 9.2, 0.6], [104.3, 3.3, 1.1], [138, 1.6, 1.3], [138.4, 3.6, 0.5], [41.3, 2.0, 1.4], [119.6, 0.5, 0.5], [96.2, 1.5, 0.6], [144.2, 2.0, 1.4], [142.1, 0.7, 1.0], [54.6, 3.2, 0.5], [10.5, 0.8, 1.6], [70.5, 12.6, 0.6], [74.6, 11.4, 0.9], [85.4, 11.4, 0.9], [86.6, 11.4, 0.9], [129, 7, 0.1]];
  [36.0, 46.9, 73.2, 113.0, 124.0].forEach((x) => NPC_OBST.push([x, 2.3, 0.85])); NPC_OBST.push([86.8, 1.4, 0.85], [140.4, 3.4, 0.85]);
  for (let x = 12; x <= 168; x += 12) if (Math.abs(x - 150) > 5) NPC_OBST.push([x, 12.3, 1.15]);
  // ================= round 7: the fairground, rebuilt =================
  // a paved midway runs west from the arch (map y 3..8). Booths line the sea side, food stands the land side.
  // Behind them: carousel, Ferris wheel, drop tower, swing ride and a roller coaster, all on proper bases, with riders.
  const FAIR = {};
  const ALL_RIDERS = [];
  function rider(col, s, grp, x, y, z, yaw) { const k = Math.max(s, 0.8); const f = friend(col, k); poseSit(f); f.position.set(x, y + 0.02 - 0.47 * k * 1.08, z); f.rotation.y = yaw || 0; grp.add(f); ALL_RIDERS.push(f); f.traverse((m) => (m.userData.dyn = true)); return f; }
  const RC = (i) => NPC_COLS[(i * 7 + 3) % 10];
  // sitting astride something (a carousel fish): legs hang down either side, hands on the pole
  function poseStraddle(g) { const L = g.userData.limbs; if (!L) return g; L.legs[0].rotation.set(-0.35, 0, -0.38); L.legs[1].rotation.set(-0.35, 0, 0.38); L.arms.forEach((a) => (a.rotation.x = -1.0)); return g; }
  {
    // ground: warm pavers over the whole fairground, a stone curb, a fence and hedge along the back
    const pv = tex(256, 256, (g) => { g.fillStyle = "#7d6f60"; g.fillRect(0, 0, 256, 256); for (let y = 0; y < 256; y += 32) for (let x = (y / 32) % 2 ? -32 : 0; x < 256; x += 64) { g.fillStyle = `hsl(${24 + Math.random() * 10},${16 + Math.random() * 10}%,${42 + Math.random() * 12}%)`; g.fillRect(x + 2, y + 2, 60, 28); } });
    pv.wrapS = pv.wrapT = T.RepeatWrapping; pv.repeat.set(123 / 4, 39.9 / 4);
    box(-124, -26, -1.6, 13.9, -0.3, 0.04, new T.MeshLambertMaterial({ map: pv }));
    const mid = tex(256, 64, (g) => { g.fillStyle = "#a08670"; g.fillRect(0, 0, 256, 64); for (let x = 0; x < 256; x += 32) for (let y = 0; y < 64; y += 32) { g.fillStyle = `hsl(30,${20 + Math.random() * 8}%,${54 + Math.random() * 8}%)`; g.fillRect(x + 2, y + 2, 28, 28); } });
    mid.wrapS = mid.wrapT = T.RepeatWrapping; mid.repeat.set(123 / 2, 3);
    box(-124, 2.6, -1.6, 8.4, 0.0, 0.07, new T.MeshLambertMaterial({ map: mid }));   // the midway itself, lighter
    box(-124.3, -26.3, -1.6, -25.75, 0, 0.18, lam("#9a968e")); box(-124.3, -26.3, -123.75, 13.9, 0, 0.18, lam("#9a968e"));
    for (let x = -124; x <= -2; x += 1.0) box(x - 0.04, -25.95, x + 0.04, -25.85, 0.18, 1.5, lam("#1d1e24"));
    box(-124, -25.97, -2, -25.83, 1.38, 1.46, lam("#1d1e24")); box(-124, -25.97, -2, -25.83, 0.5, 0.56, lam("#1d1e24"));
    for (let y = -26; y <= 13; y += 1.0) if (y < -19.6 || y > -15.0) box(-123.95, y - 0.04, -123.85, y + 0.04, 0.18, 1.5, lam("#1d1e24"));
    [-19.5, -15.1].forEach((y) => { cyl(-123.9, y, 0, 2.2, 0.12, 0.12, "#d6a84a", 10); const b = new T.Mesh(new T.SphereGeometry(0.2, 10, 8), glow("#ffe2b0")); b.position.set(WX(-123.9), 2.35, WZ(y)); G.add(b); });
    box(-123.97, -26, -123.83, -19.5, 1.38, 1.46, lam("#1d1e24")); box(-123.97, -15.1, -123.83, 13.9, 1.38, 1.46, lam("#1d1e24"));
    box(-124, -27.6, -2, -26.4, 0, 1.3, lam("#1f4a2a", "#06120a"));
    // the railing along the sea goes all the way to the west fence
    for (let x = -124; x < 0; x += 2) box(x - 0.05, 14.4, x + 0.05, 14.5, 0, 1.0, railM); box(-124, 14.38, 0, 14.52, 0.95, 1.05, railM);
    // trees and lawn beyond the west fence
  }

  // ---------- Bayside Bowl (Lobby round, 2026-12-16): x -76..-67, y -25.4..-15, doors at x -71.5 facing the midway ----------
  const BOWLPIN = new T.Group();
  { const X1 = -76, X2 = -67, YF = -15, YB = -25.4, H = 6.2, DX = -71.5;
    const wallT = tex(512, 256, (g) => { g.fillStyle = "#16707a"; g.fillRect(0, 0, 512, 256); for (let x = 0; x < 512; x += 32) { g.fillStyle = "rgba(255,255,255,.06)"; g.fillRect(x, 0, 14, 256); g.fillStyle = "rgba(0,0,0,.14)"; g.fillRect(x + 28, 0, 4, 256); } }, [3, 2]);
    box(X1, YB, X2, YF, 0, H, new T.MeshLambertMaterial({ map: wallT }), { solid: 1 });
    box(X1 - 0.2, YB - 0.2, X2 + 0.2, YF + 0.2, H, H + 0.3, lam("#15161c"));
    box(X1, YF, X2, YF + 0.12, 4.2, H, lam("#efe6cf"));                                    // cream sign band
    neon("BAYSIDE BOWL", "#ff5f8a", (X1 + X2) / 2, YF + 0.16, 5.2, 8.4, 1.5, { size: 150 });
    box(X1, YF, X2, YF + 0.14, 0, 0.35, lam("#0e3c44"));                                    // kick plate
    // glass doors with the lanes glowing behind them, and two big windows that show the alley inside
    box(DX - 1.35, YF, DX + 1.35, YF + 0.18, 0, 2.75, lam("#15161c"));
    box(DX - 1.2, YF + 0.1, DX + 1.2, YF + 0.22, 0, 2.6, glow("#9fe8ff")); box(DX - 0.03, YF + 0.2, DX + 0.03, YF + 0.25, 0, 2.6, lam("#15161c"));
    const laneT = tex(512, 256, (g) => { g.fillStyle = "#12202a"; g.fillRect(0, 0, 512, 256); const gr = g.createLinearGradient(0, 40, 0, 256); gr.addColorStop(0, "#5a4632"); gr.addColorStop(1, "#d8a868");
      for (let k = 0; k < 4; k++) { const x0 = 40 + k * 116; g.fillStyle = gr; g.beginPath(); g.moveTo(x0 + 34, 70); g.lineTo(x0 + 66, 70); g.lineTo(x0 + 100, 256); g.lineTo(x0, 256); g.fill();
        g.fillStyle = "#ffffff"; [[50, 72], [44, 80], [56, 80]].forEach(([px, py]) => g.fillRect(x0 + px - 2, py - 10, 4, 10)); g.fillStyle = "#3fe0c8"; g.fillRect(x0 + 18, 40, 64, 18); }
      g.fillStyle = "rgba(255,95,138,.9)"; g.fillRect(0, 0, 512, 10); });
    [[X1 + 0.6, DX - 1.7], [DX + 1.7, X2 - 0.6]].forEach(([a, b]) => { box(a - 0.12, YF, b + 0.12, YF + 0.16, 0.75, 3.15, lam("#efe6cf")); plate(laneT, (a + b) / 2, YF + 0.17, 1.95, b - a, 2.2); });
    // striped awning over the doors
    const awT = tex(256, 32, (g) => { for (let k = 0; k < 8; k++) { g.fillStyle = k % 2 ? "#f4f1e8" : "#d8344f"; g.fillRect(k * 32, 0, 32, 32); } });
    box(DX - 1.8, YF, DX + 1.8, YF + 1.3, 2.9, 3.05, new T.MeshLambertMaterial({ map: awT }));
    [DX - 1.7, DX + 1.7].forEach((x) => cyl(x, YF + 1.22, 0, 2.95, 0.05, 0.05, "#d6d2c4", 8, { solid: 1 }));
    // the door board (what's inside, who's in there), like the arcade's
    const t = textTex([["", 92, "#ffffff", 800, 0.3]], { w: 1024, h: 340, bg: "#0b0d1a" });
    [DX - 4.15, DX - 2.65].forEach((x) => cyl(x, YF + 1.6, 0, 2.25, 0.05, 0.05, "#2b3138", 8)); plate(t, DX - 3.4, YF + 1.63, 1.75, 1.65, 0.55); box(DX - 4.25, YF + 1.53, DX - 2.55, YF + 1.6, 1.44, 2.06, lam("#0b0d1a")); SOL.push([DX - 4.3, YF + 1.5, DX - 2.5, YF + 1.7]);
    DOORS.push({ x: DX, y: YF, name: "Bayside Bowl", what: "8 lanes, shoes, snack bar", key: "bowl", t });
    // a giant pin turning slowly on the roof
    const prof = [[0, 0], [0.26, 0], [0.38, 0.25], [0.5, 0.6], [0.53, 0.95], [0.46, 1.4], [0.27, 1.85], [0.2, 2.05], [0.24, 2.35], [0.28, 2.75], [0.2, 3.05], [0, 3.2]];
    const pin = new T.Mesh(new T.LatheGeometry(prof.map(([a, b]) => new T.Vector2(a, b)), 20), lam("#f6f3ea", "#3a3a3a")); BOWLPIN.add(pin);
    [2.12, 2.3].forEach((y) => { const r = new T.Mesh(new T.CylinderGeometry(0.235, 0.235, 0.09, 20), lam("#d8344f", "#40101a")); r.position.y = y; BOWLPIN.add(r); });
    BOWLPIN.position.set(WX(DX), H + 0.42, WZ(YF - 2.6)); BOWLPIN.scale.setScalar(1.55); BOWLPIN.userData.dyn = true; scene.add(BOWLPIN);
    cyl(DX, YF - 2.6, H + 0.3, H + 0.42, 1.0, 1.0, "#15161c", 16);
    npc({ col: NPC_COLS[2], x: DX + 2.6, y: YF + 1.4, yaw: 0, say: ["Lane 5 is open!", "Rent shoes inside", "I bowled a turkey!"] });
  }
  // ---------- Low Tide Skate Park gate (Lobby round, 2026-12-16): east end rail, y 4.6..7.4, steps down to the beach ----------
  { const GX = 177.9, Y1 = 4.6, Y2 = 7.4, gm = lam("#15161c");
    [Y1, Y2].forEach((y) => { box(GX - 0.16, y - 0.16, GX + 0.16, y + 0.16, 0, 3.6, gm, { solid: 1 }); const c = new T.Mesh(new T.SphereGeometry(0.16, 10, 8), glow("#ffdca0")); c.position.set(WX(GX), 3.78, WZ(y)); G.add(c); });
    box(GX - 0.2, Y1 - 0.5, GX + 0.2, Y2 + 0.5, 3.2, 3.6, gm);
    box(GX - 0.12, Y1 - 0.9, GX + 0.12, Y2 + 0.9, 3.6, 4.75, lam("#0b0d1a"));
    neon("LOW TIDE", "#3fe0e8", GX - 0.14, (Y1 + Y2) / 2, 4.36, 3.6, 0.72, { ry: -Math.PI / 2, size: 170 });
    neon("SKATE PARK", "#ff7a6b", GX - 0.14, (Y1 + Y2) / 2, 3.88, 3.2, 0.42, { ry: -Math.PI / 2, size: 150 });
    neon("LOW TIDE SKATE PARK", "#3fe0e8", GX + 0.14, (Y1 + Y2) / 2, 4.17, 4.4, 0.6, { ry: Math.PI / 2, size: 120 });
    // steps down to the sand and a lit path off along the beach
    for (let k = 0; k < 4; k++) box(GX + 0.1 + k * 0.45, Y1 + 0.1, GX + 0.55 + k * 0.45, Y2 - 0.1, -0.6, -0.12 - k * 0.14, lam("#8a6a48"));
    [[181.5, Y1 - 0.4], [181.5, Y2 + 0.4], [186.5, Y1 - 0.2], [186.5, Y2 + 0.6]].forEach(([x, y]) => { cyl(x, y, -0.6, 0.6, 0.05, 0.05, "#2b2018", 6); const t = new T.Mesh(new T.SphereGeometry(0.12, 8, 6), glow("#ffb877")); t.position.set(WX(x), 0.72, WZ(y)); G.add(t); });
    // the door board (what's inside, who's in there) on two posts by the rail, facing back along the Boardwalk
    const t = textTex([["", 92, "#ffffff", 800, 0.3]], { w: 1024, h: 340, bg: "#0b0d1a" });
    [8.4, 9.9].forEach((y) => cyl(177.45, y, 0, 2.25, 0.05, 0.05, "#2b3138", 8)); plate(t, 177.4, 9.15, 1.75, 1.65, 0.55, { ry: -Math.PI / 2 }); box(177.43, 8.3, 177.5, 10.0, 1.44, 2.06, lam("#0b0d1a")); SOL.push([177.3, 8.3, 177.6, 10.0]);
    DOORS.push({ x: 176.4, y: 5.0, name: "Low Tide Skate Park", what: "a big bowl, ramps, rails, challenges", key: "skate", t });
    plight("#7fe8ff", 0.7, 10, 176.4, 6.0, 3.4);
  }
  // ---------- booths and food stands ----------
  // local frame: front of the booth faces local +z, 4.2 wide, 2.6 deep
  function booth(x, y, face, name, col, kind, i) {
    const g = new T.Group(); g.position.set(WX(x), 0, WZ(y)); g.rotation.y = face > 0 ? 0 : Math.PI; G.add(g);
    const B = (w, h, d, px, py, pz, m) => { const b = new T.Mesh(new T.BoxGeometry(w, h, d), typeof m === "string" ? lam(m) : m); b.position.set(px, py, pz); g.add(b); return b; };
    const wall = lam(col), trim = lam("#f4f1e8"), dark = lam("#2a2230");
    B(4.2, 0.12, 2.6, 0, 0.06, 0, "#5a4636");                                       // floor
    B(4.2, 2.7, 0.12, 0, 1.47, -1.24, wall); B(0.12, 2.7, 2.6, -2.04, 1.47, 0, wall); B(0.12, 2.7, 2.6, 2.04, 1.47, 0, wall);
    B(4.2, 1.0, 0.18, 0, 0.62, 1.22, wall); B(4.36, 0.08, 0.36, 0, 1.16, 1.24, trim);   // counter + its wooden top
    const st = tex(256, 32, (c) => { for (let k = 0; k < 8; k++) { c.fillStyle = k % 2 ? "#f4f1e8" : col; c.fillRect(k * 32, 0, 32, 32); } }); st.wrapS = T.RepeatWrapping;
    B(4.24, 0.22, 0.2, 0, 0.3, 1.33, new T.MeshLambertMaterial({ map: st }));
    [-2.04, 2.04].forEach((px) => B(0.16, 2.7, 0.16, px, 1.47, 1.22, trim));          // front posts
    B(4.5, 0.14, 2.9, 0, 2.86, 0, trim);                                             // roof slab
    // gabled striped roof on top
    const rt = tex(256, 64, (c) => { for (let k = 0; k < 8; k++) { c.fillStyle = k % 2 ? "#f4f1e8" : col; c.fillRect(k * 32, 0, 32, 64); } });
    [-1, 1].forEach((sd) => { const p = new T.Mesh(new T.PlaneGeometry(4.6, 1.75), new T.MeshLambertMaterial({ map: rt, side: T.DoubleSide })); p.position.set(0, 3.3, sd * 0.72); p.rotation.x = -sd * 0.55 - Math.PI / 2 * 0 ; p.rotation.x = sd > 0 ? -1.02 : 1.02; g.add(p); });
    const gab = new T.Shape(); gab.moveTo(-1.45, 0); gab.lineTo(1.45, 0); gab.lineTo(0, 0.85); gab.lineTo(-1.45, 0);
    [-2.25, 2.25].forEach((px) => { const m = new T.Mesh(new T.ShapeGeometry(gab), new T.MeshLambertMaterial({ color: "#f4f1e8", side: T.DoubleSide })); m.rotation.y = Math.PI / 2; m.position.set(px, 2.93, 0); g.add(m); });
    // sign board on the front, with bulbs round it
    B(4.3, 0.74, 0.1, 0, 3.3, 1.5, dark);
    const sg = new T.Mesh(new T.PlaneGeometry(4.0, 0.6), new T.MeshBasicMaterial({ map: textTex([[name, 112, "#ffffff", 800, 0.52, col]], { w: 1024, h: 154, bg: "#2a2230" }), toneMapped: false })); sg.position.set(0, 3.3, 1.56); g.add(sg);
    const bl = new T.InstancedMesh(new T.SphereGeometry(0.05, 6, 5), new T.MeshBasicMaterial({ toneMapped: false, color: "#ffe6a0" }), 34); const d = new T.Object3D();
    for (let k = 0; k < 17; k++) { [2.96, 3.64].forEach((h, j) => { d.position.set(-2.05 + k * 0.256, h, 1.56); d.updateMatrix(); bl.setMatrixAt(k * 2 + j, d.matrix); }); } g.add(bl);
    // striped awning sloping out over the counter, with a scalloped edge
    const aw = new T.Mesh(new T.PlaneGeometry(4.3, 0.8), new T.MeshLambertMaterial({ map: st, side: T.DoubleSide })); aw.position.set(0, 2.68, 1.62); aw.rotation.x = -0.9; g.add(aw);
    const val = new T.Mesh(new T.PlaneGeometry(4.3, 0.22), new T.MeshLambertMaterial({ side: T.DoubleSide, transparent: true, alphaTest: 0.5, map: tex(256, 32, (c) => { for (let k = 0; k < 16; k++) { c.fillStyle = k % 2 ? "#f4f1e8" : col; c.beginPath(); c.arc(k * 16 + 8, 0, 8, 0, Math.PI); c.fill(); c.fillRect(k * 16, 0, 16, 6); } }) })); val.position.set(0, 2.24, 1.95); g.add(val);
    // warm light inside
    const inner = B(3.8, 0.05, 2.2, 0, 2.76, 0, glow("#ffe2b0"));
    // attendant behind the counter
    const food = kind === "candy" || kind === "lemon" || kind === "corn"; { const at = friend(RC(i + 2), 1.08); at.position.set(kind === "candy" ? -1.0 : food ? -0.4 : 1.65, 0.12, kind === "candy" ? -0.75 : food ? -0.3 : 0.05); at.userData.limbs.arms.forEach((a, j) => { a.rotation.x = -0.45; a.rotation.z = j ? -0.12 : 0.12; }); g.add(at); }
    // what's inside depends on the game
    if (kind === "prizes" || kind === "rings" || kind === "ducks" || kind === "darts" || kind === "hoops") {
      // two prize shelves on the back wall, plush toys sitting on them, more hanging from the roof
      const PC = ["#ff6fa8", "#3fe0e8", "#ffd84a", "#9b7bff", "#4AC37A", "#ff8a4a"];
      if (kind !== "darts" && kind !== "hoops") { [1.25, 1.95].forEach((h) => B(3.9, 0.06, 0.34, 0, h, -1.0, "#8a6a48"));
      for (let k = 0; k < 18; k++) { const row = k < 9 ? 0 : 1, px = -1.75 + (k % 9) * 0.44, h = row ? 1.98 : 1.28, c = PC[(k + i) % 6];
        const bd = new T.Mesh(new T.SphereGeometry(0.15, 10, 8), lam(c)); bd.scale.set(1, 1.1, 0.9); bd.position.set(px, h + 0.15, -0.98); g.add(bd);
        const hd = new T.Mesh(new T.SphereGeometry(0.11, 10, 8), lam(c)); hd.position.set(px, h + 0.38, -0.96); g.add(hd);
        [-1, 1].forEach((e) => { const ear = new T.Mesh(new T.SphereGeometry(0.045, 6, 5), lam(c)); ear.position.set(px + e * 0.08, h + 0.48, -0.96); g.add(ear); }); } }
      for (let k = 0; k < 5; k++) { const px = -1.6 + k * 0.8, c = PC[(k + i + 3) % 6]; const str = B(0.01, 0.3, 0.01, px, 2.6, 0.2, "#ddd"); const p = new T.Mesh(new T.SphereGeometry(0.17, 10, 8), lam(c)); p.position.set(px, 2.34, 0.2); g.add(p); }
      if (kind === "rings") { B(2.6, 0.7, 0.8, 0, 0.47, -0.3, "#6a4a30"); for (let k = 0; k < 15; k++) { const b = new T.Mesh(new T.CylinderGeometry(0.035, 0.06, 0.26, 8), new T.MeshLambertMaterial({ color: ["#3f9f5f", "#3f7fbf", "#bf8f3f"][k % 3], transparent: true, opacity: 0.85 })); b.position.set(-1.1 + (k % 5) * 0.55, 0.95, -0.55 + Math.floor(k / 5) * 0.25); g.add(b); } }
      if (kind === "ducks") { B(3.0, 0.5, 0.9, 0, 0.37, -0.2, "#2a6fd6"); B(2.9, 0.02, 0.8, 0, 0.63, -0.2, glow("#7fd8ff")); for (let k = 0; k < 7; k++) { const dk = new T.Mesh(new T.SphereGeometry(0.1, 8, 6), lam("#ffd84a")); dk.position.set(-1.2 + k * 0.4, 0.7, -0.2 + (k % 2) * 0.2); g.add(dk); const hd = new T.Mesh(new T.SphereGeometry(0.06, 8, 6), lam("#ffd84a")); hd.position.set(-1.14 + k * 0.4, 0.82, -0.2 + (k % 2) * 0.2); g.add(hd); FAIR.ducks = FAIR.ducks || []; FAIR.ducks.push([dk, hd, k]); } }
      if (kind === "darts") { B(3.2, 0.9, 0.06, 0, 1.7, -1.16, "#2b3138"); for (let k = 0; k < 18; k++) { const b = new T.Mesh(new T.SphereGeometry(0.11, 8, 6), lam(PC[k % 6])); b.scale.y = 1.2; b.position.set(-1.35 + (k % 6) * 0.54, 1.42 + Math.floor(k / 6) * 0.28, -1.08); g.add(b); } }
      if (kind === "hoops") { B(1.2, 0.8, 0.06, 0, 2.1, -1.16, "#f4f1e8"); const rim = new T.Mesh(new T.TorusGeometry(0.22, 0.02, 6, 16), lam("#ff6a1a")); rim.rotation.x = Math.PI / 2; rim.position.set(0, 1.8, -0.9); g.add(rim); for (let k = 0; k < 5; k++) { const bb = new T.Mesh(new T.SphereGeometry(0.12, 10, 8), lam("#e8742c")); bb.position.set(-0.9 + k * 0.45, 1.32, 1.08); g.add(bb); } }
    }
    if (kind === "candy") { // cotton candy clouds on sticks in a rack, a spinning machine
      B(1.1, 1.08, 0.8, -1.0, 0.66, 0.2, "#d8cbb2"); B(1.0, 0.5, 0.7, -1.0, 1.45, 0.2, "#e9e2cf"); const bowl = new T.Mesh(new T.CylinderGeometry(0.42, 0.3, 0.3, 16, 1, true), new T.MeshLambertMaterial({ color: "#cfd6df", side: T.DoubleSide })); bowl.position.set(-1.0, 1.85, 0.2); g.add(bowl);
      const fl = new T.Mesh(new T.SphereGeometry(0.33, 12, 10), lam("#ffb3d9", "#3a1a2a")); fl.position.set(-1.0, 1.85, 0.2); fl.scale.y = 0.5; g.add(fl); FAIR.floss = fl;
      for (let k = 0; k < 10; k++) { const px = 0.1 + (k % 5) * 0.36, pz = -0.7 + Math.floor(k / 5) * 0.4; B(0.02, 0.5, 0.02, px, 1.5, pz, "#f4f1e8"); const c = new T.Mesh(new T.SphereGeometry(0.17, 10, 8), lam(k % 2 ? "#ffb3d9" : "#a8d8ff")); c.scale.set(1, 1.25, 1); c.position.set(px, 1.9, pz); g.add(c); }
      B(1.9, 1.2, 0.9, 0.82, 0.72, -0.5, "#d8cbb2"); }
    if (kind === "lemon") { // big glass jars of lemonade, cups stacked, a giant lemon on the roof
      B(3.6, 1.1, 0.7, 0, 0.67, 0.55, "#d8cbb2");
      [-1.2, -0.4].forEach((px) => { const jar = new T.Mesh(new T.CylinderGeometry(0.28, 0.28, 0.7, 14), new T.MeshLambertMaterial({ color: "#ffe86a", transparent: true, opacity: 0.8, emissive: "#3a3000" })); jar.position.set(px, 1.56, 0.6); g.add(jar); for (let k = 0; k < 3; k++) { const l = new T.Mesh(new T.CylinderGeometry(0.1, 0.1, 0.02, 10), lam("#f7d42a")); l.rotation.x = Math.PI / 2; l.position.set(px - 0.1 + k * 0.1, 1.4 + k * 0.15, 0.85); g.add(l); } });
      for (let k = 0; k < 6; k++) { const c = new T.Mesh(new T.CylinderGeometry(0.07, 0.05, 0.18, 10), lam("#f4f1e8")); c.position.set(0.5 + (k % 3) * 0.2, 1.3 + Math.floor(k / 3) * 0.17, 0.85); g.add(c); }
      const lem = new T.Mesh(new T.SphereGeometry(0.65, 16, 12), lam("#f7d42a", "#3a3000")); lem.scale.set(1.35, 1, 1); lem.position.set(0, 4.35, 0.6); g.add(lem); [-1, 1].forEach((e) => { const tip = new T.Mesh(new T.ConeGeometry(0.16, 0.25, 10), lam("#f7d42a")); tip.rotation.z = -e * Math.PI / 2; tip.position.set(e * 0.95, 4.35, 0.6); g.add(tip); });
      B(0.06, 0.7, 0.06, 0, 3.85, 0.6, "#2b3138"); }
    if (kind === "corn") { // corn dogs in a warmer, mustard and ketchup bottles, a fryer
      B(2.4, 1.1, 0.7, -0.6, 0.67, 0.55, "#d8cbb2");
      B(1.2, 0.5, 0.6, -0.9, 1.45, 0.5, new T.MeshLambertMaterial({ color: "#ffd9a0", transparent: true, opacity: 0.55, emissive: "#3a2a10" }));
      for (let k = 0; k < 8; k++) { const cd = new T.Mesh(new T.CylinderGeometry(0.05, 0.05, 0.3, 8), lam("#c98a3a")); cd.rotation.z = Math.PI / 2; cd.position.set(-1.35 + (k % 4) * 0.3, 1.33 + Math.floor(k / 4) * 0.14, 0.5); g.add(cd); }
      [["#e8c51a", 0.3], ["#d62a2a", 0.5]].forEach(([c, px]) => { const b = new T.Mesh(new T.CylinderGeometry(0.06, 0.06, 0.26, 10), lam(c)); b.position.set(px, 1.35, 0.8); g.add(b); });
      B(1.0, 0.8, 0.7, 1.2, 0.6, -0.7, "#8a8f98"); }
    if (kind === "tickets") { B(3.0, 0.05, 0.4, 0, 2.0, -1.05, "#ffd84a"); for (let k = 0; k < 6; k++) { const r = new T.Mesh(new T.CylinderGeometry(0.16, 0.16, 0.12, 14), lam(["#c8202c", "#ffd84a", "#2a6fd6"][k % 3])); r.rotation.x = Math.PI / 2; r.position.set(-1.25 + k * 0.5, 1.36, 1.24); g.add(r); } }
    SOL.push([x - 2.3, y - 1.5, x + 2.3, y + 1.5]);
    return g;
  }
  [[-6, "TICKETS", "#c8202c", "tickets"], [-14, "RING TOSS", "#2a6fd6", "rings"], [-42, "DUCK POND", "#ff6fa8", "ducks"], [-50, "BALLOON DARTS", "#9b4fd6", "darts"], [-76, "HOOPS", "#e8742c", "hoops"], [-84, "PRIZE CORNER", "#1f8f6e", "prizes"]].forEach(([x, n, c, k], i) => booth(x, 11.2, -1, n, c, k, i));
  [[-44, "COTTON CANDY", "#ff6fa8", "candy"], [-52, "LEMONADE", "#e0b020", "lemon"], [-76, "CORN DOGS", "#c8402c", "corn"]].forEach(([x, n, c, k], i) => booth(x, -0.4, 1, n, c, k, i + 6));

  // ---------- lamps, benches, bins and string lights along the midway ----------
  { const lampM = lam("#1d2a24");
    for (let x = -10; x >= -96; x -= 8) { if (Math.abs(x + 76) < 3 || Math.abs(x + 44) < 3 || Math.abs(x + 52) < 3) continue;
      cyl(x, 9.4, 0, 0.3, 0.2, 0.24, lampM, 8); cyl(x, 9.4, 0.3, 3.6, 0.06, 0.08, lampM, 8); beam([x, 9.4, 3.5], [x, 8.9, 3.75], 0.04, lampM);
      const gl = new T.Mesh(new T.SphereGeometry(0.2, 12, 10), glow("#ffe2b0")); gl.position.set(WX(x), 3.62, WZ(8.9)); G.add(gl); }
    // benches facing the midway, with legs
    [-20, -30, -60, -68, -86].forEach((x) => { box(x - 0.9, 9.1, x + 0.9, 9.5, 0.42, 0.5, railM); box(x - 0.9, 9.55, x + 0.9, 9.62, 0.5, 0.95, railM); [-0.75, 0.75].forEach((o) => box(x + o - 0.05, 9.1, x + o + 0.05, 9.6, 0, 0.42, lam("#1d1e24"))); SOL.push([x - 0.9, 9.1, x + 0.9, 9.62]); });
    // string lights: tall poles on both sides of the midway, zig-zag wires with bulbs
    const north = [], south = []; for (let x = -4; x >= -76; x -= 12) { north.push([x, 9.0]); south.push([x - 6, 1.8]); }
    [...north, ...south].forEach(([x, y]) => { cyl(x, y, 0, 0.25, 0.16, 0.2, "#2b3138", 8); cyl(x, y, 0.25, 5.4, 0.06, 0.07, "#2b3138", 6); const cap = new T.Mesh(new T.SphereGeometry(0.1, 8, 6), lam("#d6a84a")); cap.position.set(WX(x), 5.45, WZ(y)); G.add(cap); });
    const pts = [], wire = []; const span = (A, B) => { let pv; for (let k = 0; k <= 16; k++) { const t = k / 16, p = [A[0] + (B[0] - A[0]) * t, A[1] + (B[1] - A[1]) * t, 5.3 - Math.sin(t * Math.PI) * 0.9]; const v = new T.Vector3(WX(p[0]), p[2], WZ(p[1])); if (k) wire.push(pv, v); pv = v; if (k && k < 16) pts.push(p); } };
    for (let i = 0; i < north.length; i++) { span(north[i], south[i]); if (i + 1 < north.length) span(south[i], north[i + 1]); }
    G.add(wireMesh(wire, 0.025, "#4a4a52"));
    const im = new T.InstancedMesh(new T.SphereGeometry(0.085, 6, 5), new T.MeshBasicMaterial({ toneMapped: false }), pts.length); const d = new T.Object3D();
    pts.forEach((p, i) => { d.position.set(WX(p[0]), p[2] - 0.1, WZ(p[1])); d.updateMatrix(); im.setMatrixAt(i, d.matrix); im.setColorAt(i, new T.Color(["#ffd27a", "#ff8fb1", "#7ee8ff", "#b6ff8a"][i % 4])); }); G.add(im); FAIR.bulbs = im;
    // flower barrels and bins
    [[-36, 8.8], [-62, 8.6], [-90, 2.0], [-36, 2.0], [-64, 2.0]].forEach(([x, y], i) => { cyl(x, y, 0, 0.7, 0.42, 0.46, "#7a5232", 12); const soil = new T.Mesh(new T.CircleGeometry(0.4, 12), lam("#3a2a1a")); soil.rotation.x = -Math.PI / 2; soil.position.set(WX(x), 0.69, WZ(y)); G.add(soil);
      for (let k = 0; k < 9; k++) { const a = k / 9 * 6.28, f = new T.Mesh(new T.SphereGeometry(0.1, 6, 5), lam(["#ff6fa8", "#ffd84a", "#ffffff", "#c58cff"][(k + i) % 4])); f.position.set(WX(x + Math.cos(a) * 0.25), 0.82 + (k % 3) * 0.05, WZ(y + Math.sin(a) * 0.25)); G.add(f); } });
    [-24, -58, -88].forEach((x) => { cyl(x, 9.1, 0, 0.9, 0.26, 0.28, "#2f5a44", 12); });
  }

  // ---------- carousel (south of the midway) ----------
  { const CX = -28, CY = -7, cg = new T.Group(); cg.position.set(WX(CX), 0, WZ(CY)); G.add(cg); FAIR.car = cg;
    const step = new T.Mesh(new T.CylinderGeometry(6.6, 6.8, 0.25, 40), lam("#d8cbb2")); step.position.y = 0.125; cg.add(step);
    const deck = new T.Mesh(new T.CylinderGeometry(6.2, 6.2, 0.3, 40), lam("#8a5a36")); deck.position.y = 0.4; cg.add(deck);
    const spin = new T.Group(); cg.add(spin); FAIR.carSpin = spin;
    const col = new T.Mesh(new T.CylinderGeometry(1.1, 1.1, 4.0, 16), new T.MeshLambertMaterial({ map: tex(256, 128, (g) => { g.fillStyle = "#c8202c"; g.fillRect(0, 0, 256, 128); for (let k = 0; k < 8; k++) { g.fillStyle = "#ffe6a0"; g.fillRect(k * 32 + 4, 14, 24, 100); g.fillStyle = "#9fd8ff"; g.fillRect(k * 32 + 7, 18, 18, 92); } }), emissive: "#301010" })); col.position.y = 2.55; spin.add(col);
    const roof = new T.Mesh(new T.ConeGeometry(7.0, 2.4, 32, 1), new T.MeshLambertMaterial({ map: tex(512, 64, (g) => { for (let i = 0; i < 16; i++) { g.fillStyle = i % 2 ? "#c8202c" : "#f4f1e8"; g.fillRect(i * 32, 0, 32, 64); } }) })); roof.position.y = 6.15; spin.add(roof);
    const fin = new T.Mesh(new T.ConeGeometry(0.25, 0.9, 10), lam("#d6a84a")); fin.position.y = 7.75; spin.add(fin); const flg = new T.Mesh(new T.PlaneGeometry(0.7, 0.4), new T.MeshLambertMaterial({ color: "#3fe0e8", side: T.DoubleSide })); flg.position.set(0.35, 7.95, 0); spin.add(flg);
    const rnd = new T.Mesh(new T.CylinderGeometry(6.5, 6.5, 0.8, 40, 1, true), new T.MeshLambertMaterial({ side: T.DoubleSide, map: tex(1024, 64, (g) => { g.fillStyle = "#f4f1e8"; g.fillRect(0, 0, 1024, 64); for (let k = 0; k < 16; k++) { g.fillStyle = "#d6a84a"; g.fillRect(k * 64, 0, 64, 6); g.fillRect(k * 64, 58, 64, 6); g.fillStyle = ["#c8202c", "#2a6fd6", "#1f8f6e", "#9b4fd6"][k % 4]; g.beginPath(); g.ellipse(k * 64 + 32, 32, 22, 16, 0, 0, 7); g.fill(); } }) })); rnd.position.y = 4.55; spin.add(rnd);
    const ceil = new T.Mesh(new T.CircleGeometry(6.5, 40), new T.MeshLambertMaterial({ color: "#3a2850", side: T.DoubleSide, emissive: "#1a1028" })); ceil.rotation.x = Math.PI / 2; ceil.position.y = 4.15; spin.add(ceil);
    const sc = new T.Mesh(new T.PlaneGeometry(1, 1), new T.MeshBasicMaterial({ visible: false })); spin.add(sc);
    const bulbsN = 64, bim = new T.InstancedMesh(new T.SphereGeometry(0.08, 6, 5), new T.MeshBasicMaterial({ toneMapped: false, color: "#ffe6a0" }), bulbsN * 2); const d = new T.Object3D();
    for (let k = 0; k < bulbsN; k++) { const a = k / bulbsN * Math.PI * 2; d.position.set(Math.cos(a) * 6.56, 4.55, Math.sin(a) * 6.56); d.updateMatrix(); bim.setMatrixAt(k, d.matrix); d.position.set(Math.cos(a) * 3.4, 4.1, Math.sin(a) * 3.4); d.updateMatrix(); bim.setMatrixAt(bulbsN + k, d.matrix); } spin.add(bim);
    // 16 fish to ride, on brass poles, bobbing up and down; 9 have riders
    const FC = ["#ff6fa8", "#3fe0e8", "#ffd27a", "#9b7bff", "#4AC37A", "#ff8a4a"]; FAIR.horses = [];
    for (let k = 0; k < 16; k++) { const ring = k % 2, a = k / 16 * Math.PI * 2, r = ring ? 3.6 : 5.0, x = Math.cos(a) * r, z = Math.sin(a) * r;
      const pole = new T.Mesh(new T.CylinderGeometry(0.045, 0.045, 3.6, 8), lam("#e6c25a", "#2a2000")); pole.position.set(x, 2.35, z); spin.add(pole);
      const h = new T.Group(); h.position.set(x, 1.4, z); h.rotation.y = Math.PI - a; spin.add(h);
      const body = new T.Mesh(new T.SphereGeometry(0.42, 14, 10), lam(FC[k % 6])); body.scale.set(0.55, 0.75, 1.35); h.add(body);
      const tail = new T.Mesh(new T.ConeGeometry(0.32, 0.5, 4), lam(FC[(k + 2) % 6])); tail.rotation.x = -Math.PI / 2; tail.scale.set(0.3, 1, 1); tail.position.set(0, 0.05, -0.72); h.add(tail);
      const dfin = new T.Mesh(new T.ConeGeometry(0.15, 0.35, 4), lam(FC[(k + 2) % 6])); dfin.scale.set(0.3, 1, 1); dfin.position.set(0, 0.42, -0.05); dfin.rotation.x = -0.4; h.add(dfin);
      [-1, 1].forEach((e) => { const ey = new T.Mesh(new T.SphereGeometry(0.07, 8, 6), glow("#ffffff")); ey.position.set(e * 0.2, 0.12, 0.42); h.add(ey); const pu = new T.Mesh(new T.SphereGeometry(0.035, 6, 5), glow("#111")); pu.position.set(e * 0.24, 0.12, 0.45); h.add(pu); });
      const saddle = new T.Mesh(new T.BoxGeometry(0.3, 0.06, 0.4), lam("#c8202c")); saddle.position.set(0, 0.3, -0.05); h.add(saddle);
      if (k % 3 !== 1) poseStraddle(rider(RC(k), 0.75, h, 0, 0.26, -0.05, 0)); else if (k === 1) { const st = new T.Object3D(); st.position.set(0, 0.26 + 0.68, -0.05); st.rotation.y = Math.PI; h.add(st); FAIR.carSeat = st; }
      FAIR.horses.push({ h, k }); }
    // a little bench-chariot for grown-ups
    plight("#ffd9a8", 1.8, 16, CX, CY + 3, 3.4); NPC_OBST.push([CX, CY, 7]);
    // ticket sign on a post
    cyl(CX + 4.5, CY + 6.6, 0, 1.6, 0.05, 0.05, "#2b3138", 6); plate(textTex([["CAROUSEL", 96, "#ffffff", 800, 0.5]], { w: 512, h: 130, bg: "#c8202c" }), CX + 4.5, CY + 6.66, 1.75, 1.2, 0.3, { tone: true });
  }

  // ---------- Ferris wheel: two rims, gondolas that stay level, A-frame legs, a boarding platform ----------
  { const X = -60, Y = -12, R = 12, H = R + 2.95;
    const FW = new T.Group(); FW.position.set(WX(X), H, WZ(Y)); FW.rotation.y = Math.PI / 2; scene.add(FW); FAIR.fw = FW;
    const rot = new T.Group(); FW.add(rot); FAIR.fwRot = rot;
    const white = lam("#ece6d6"), red = lam("#c8202c");
    [-1.25, 1.25].forEach((z) => { const rim = new T.Mesh(new T.TorusGeometry(R, 0.2, 8, 72), white); rim.position.z = z; rot.add(rim); const in2 = new T.Mesh(new T.TorusGeometry(R * 0.45, 0.12, 6, 40), white); in2.position.z = z; rot.add(in2);
      for (let k = 0; k < 16; k++) { const a = k / 16 * Math.PI * 2, sp = new T.Mesh(new T.CylinderGeometry(0.07, 0.07, R, 6), white); sp.position.set(Math.cos(a) * R / 2, Math.sin(a) * R / 2, z); sp.rotation.z = a - Math.PI / 2; rot.add(sp); } });
    const axle = new T.Mesh(new T.CylinderGeometry(0.3, 0.3, 4.4, 12), lam("#8a8f98")); axle.rotation.x = Math.PI / 2; FW.add(axle);
    const hub = new T.Mesh(new T.CylinderGeometry(1.0, 1.0, 2.7, 20), red); hub.rotation.x = Math.PI / 2; rot.add(hub);
    for (let k = 0; k < 12; k++) { const a = k / 12 * Math.PI * 2, pin = new T.Mesh(new T.CylinderGeometry(0.07, 0.07, 2.5, 6), white); pin.rotation.x = Math.PI / 2; pin.position.set(Math.cos(a) * R, Math.sin(a) * R, 0); rot.add(pin); }
    // bulbs along both rims and the spokes; they cycle colours
    const bp = []; [-1.25, 1.25].forEach((z) => { for (let k = 0; k < 72; k++) { const a = k / 72 * Math.PI * 2; bp.push([Math.cos(a) * (R + 0.28), Math.sin(a) * (R + 0.28), z]); } for (let s = 0; s < 16; s++) { const a = s / 16 * Math.PI * 2; for (let r = 2; r < R; r += 1.3) bp.push([Math.cos(a) * r, Math.sin(a) * r, z + (z > 0 ? 0.1 : -0.1)]); } });
    const fb = new T.InstancedMesh(new T.SphereGeometry(0.11, 6, 5), new T.MeshBasicMaterial({ toneMapped: false }), bp.length); const d = new T.Object3D(); bp.forEach((p, i) => { d.position.set(p[0], p[1], p[2]); d.updateMatrix(); fb.setMatrixAt(i, d.matrix); fb.setColorAt(i, new T.Color("#ffe6a0")); }); rot.add(fb); FAIR.fwBulbs = { im: fb, n: bp.length, ring: 72 };
    // gondolas: hang from the pins and stay level; open cars with a canopy, two riders each
    FAIR.gond = [];
    const GC = ["#ff6fa8", "#3fe0e8", "#ffd27a", "#9b7bff", "#4AC37A", "#ff8a4a"];
    for (let k = 0; k < 12; k++) { const gg = new T.Group(); FW.add(gg);
      const hang = new T.Mesh(new T.CylinderGeometry(0.05, 0.05, 0.5, 6), lam("#8a8f98")); hang.position.y = -0.25; gg.add(hang);
      const can = new T.Mesh(new T.ConeGeometry(0.95, 0.4, 12), lam(GC[k % 6])); can.position.y = -0.62; gg.add(can);
      const tub = new T.Mesh(new T.CylinderGeometry(0.8, 0.7, 0.6, 14), lam(GC[k % 6], "#1a0a14")); tub.position.y = -1.95; gg.add(tub);
      const rimT = new T.Mesh(new T.TorusGeometry(0.8, 0.05, 6, 16), white); rimT.rotation.x = Math.PI / 2; rimT.position.y = -1.65; gg.add(rimT);
      for (let p = 0; p < 4; p++) { const a = p / 4 * Math.PI * 2 + Math.PI / 4, po = new T.Mesh(new T.CylinderGeometry(0.035, 0.035, 0.95, 6), white); po.position.set(Math.cos(a) * 0.72, -1.2, Math.sin(a) * 0.72); gg.add(po); }
      const lamp = new T.Mesh(new T.SphereGeometry(0.1, 8, 6), glow("#ffe2b0")); lamp.position.y = -0.86; gg.add(lamp);
      if (k % 4 !== 3) { rider(RC(k), 0.75, gg, -0.38, -2.0, 0, Math.PI / 2); rider(RC(k + 4), 0.75, gg, 0.38, -2.0, 0, -Math.PI / 2); }
      let seat = null; if (k % 4 === 3) { seat = new T.Object3D(); seat.position.set(-0.38, -2.0 + 0.82, 0); seat.rotation.y = -Math.PI / 2; gg.add(seat); }
      FAIR.gond.push({ g: gg, a: k / 12 * Math.PI * 2, R, seat }); }
    FAIR.fwFree = (nearOnly, only) => { const th = FAIR.fwTh || 0, list = FAIR.gond.filter((g) => g.seat && (!only || g === only)); if (!nearOnly) return list[0]; return list.find((g) => { let d = (g.a + th + Math.PI / 2) % (Math.PI * 2); if (d < 0) d += Math.PI * 2; return d < 0.16 || d > Math.PI * 2 - 0.04; }) || null; };
    // A-frame legs on both sides of the wheel, braced, down to concrete footings
    [-1, 1].forEach((sx) => { const top = [X + sx * 2.0, Y, H]; [-1, 1].forEach((sy) => { const bot = [X + sx * 3.2, Y + sy * 8.2, 0.3]; beam(bot, top, 0.32, "#d8d2c2"); box(bot[0] - 0.6, bot[1] - 0.6, bot[0] + 0.6, bot[1] + 0.6, 0, 0.3, lam("#9a968e")); });
      beam([X + sx * 2.9, Y - 6.2, 3.6], [X + sx * 2.9, Y + 6.2, 3.6], 0.14, "#d8d2c2"); beam([X + sx * 2.6, Y - 3.9, 7.6], [X + sx * 2.6, Y + 3.9, 7.6], 0.12, "#d8d2c2"); });
    // boarding platform with stairs and rails, a ticket stand, a little queue
    box(X - 3.0, Y - 2.6, X + 3.0, Y + 3.2, 0, 0.6, lam("#3a3e48")); box(X - 3.0, Y - 2.6, X + 3.0, Y + 3.2, 0.6, 0.66, lam("#5a4636"));
    for (let s = 0; s < 3; s++) box(X - 1.2, Y + 3.2 + s * 0.4, X + 1.2, Y + 3.6 + s * 0.4, 0, 0.6 - (s + 1) * 0.15 + 0.0001, lam("#5a4636"));
    [[X - 3.0, X - 1.2], [X + 1.2, X + 3.0]].forEach(([a, b]) => { box(a, Y + 3.1, b, Y + 3.2, 0.66, 1.6, lam("#d6a84a")); });
    [-3.0, 3.0].forEach((ox) => box(X + ox - 0.05, Y - 2.6, X + ox + 0.05, Y + 3.2, 1.5, 1.6, lam("#d6a84a")));
    for (let k = 0; k < 4; k++) { cyl(X - 1.4 + k * 0.95, Y + 5.6, 0, 0.95, 0.05, 0.05, "#d6a84a", 6); } box(X - 1.4, Y + 5.57, X + 1.45, Y + 5.63, 0.8, 0.86, lam("#c8202c"));
    plate(textTex([["FERRIS WHEEL", 96, "#ffffff", 800, 0.5]], { w: 640, h: 130, bg: "#c8202c" }), X + 3.6, Y + 5.66, 1.8, 1.4, 0.28, { tone: true }); cyl(X + 3.6, Y + 5.6, 0, 1.65, 0.05, 0.05, "#2b3138", 6);
    [[X - 0.9, Y + 6.3], [X, Y + 6.5], [X + 0.9, Y + 6.3], [X + 1.6, Y + 7.0]].forEach(([x, y], i) => npc({ col: RC(i + 5), x, y, yaw: Math.PI, s: i === 3 ? 0.75 : 1 }));
    plight("#ff8fb1", 2.4, 40, X + 6, Y + 6, 10);
  }

  // ---------- drop tower ----------
  { const X = -10, Y = -16, dg = new T.Group(); dg.position.set(WX(X), 0, WZ(Y)); G.add(dg);
    const base = new T.Mesh(new T.CylinderGeometry(3.6, 3.8, 0.4, 24), lam("#3a3e48")); base.position.y = 0.2; dg.add(base);
    const col = new T.Mesh(new T.BoxGeometry(1.4, 28, 1.4), lam("#2b3138")); col.position.y = 14.4; dg.add(col);
    const strips = []; for (let k = 0; k < 4; k++) { const s = new T.Mesh(new T.BoxGeometry(0.1, 27.5, 0.1), new T.MeshBasicMaterial({ toneMapped: false, color: "#3fe0e8" })); s.position.set(k < 2 ? -0.74 : 0.74, 14.4, k % 2 ? -0.74 : 0.74); dg.add(s); strips.push(s); }
    const cap = new T.Mesh(new T.CylinderGeometry(1.6, 1.2, 1.0, 16), lam("#c8202c")); cap.position.y = 28.9; dg.add(cap); const bcn = new T.Mesh(new T.SphereGeometry(0.4, 10, 8), glow("#ff3b3b")); bcn.position.y = 29.6; dg.add(bcn);
    const car = new T.Group(); dg.add(car); const ring = new T.Mesh(new T.CylinderGeometry(2.0, 2.0, 0.5, 20), lam("#ffd84a", "#2a2000")); car.add(ring);
    for (let k = 0; k < 10; k++) { const a = k / 10 * Math.PI * 2, s = new T.Group(); s.position.set(Math.cos(a) * 2.05, -0.1, Math.sin(a) * 2.05); s.rotation.y = Math.PI / 2 - a; car.add(s);
      const back = new T.Mesh(new T.BoxGeometry(0.5, 0.9, 0.12), lam("#c8202c")); back.position.set(0, 0.1, -0.08); s.add(back);
      const bar = new T.Mesh(new T.TorusGeometry(0.22, 0.04, 6, 12, Math.PI), lam("#e9e2cf")); bar.position.set(0, 0.3, 0.15); bar.rotation.x = Math.PI / 2; s.add(bar);
      if (k % 3 !== 2) { const f = rider(RC(k + 1), 0.7, s, 0, -0.55, 0.12, 0); FAIR.dropR = FAIR.dropR || []; FAIR.dropR.push(f); } else if (k === 2) { const st = new T.Object3D(); st.position.set(0, 0.2, 0.12); st.rotation.y = Math.PI; s.add(st); FAIR.dropSeat = st; } }
    car.userData.dyn = true; FAIR.drop = { car, strips };
    for (let k = 0; k < 24; k++) { const a = k / 24 * Math.PI * 2; cyl(X + Math.cos(a) * 4.6, Y + Math.sin(a) * 4.6, 0, 1.1, 0.04, 0.04, "#d6a84a", 6); }
    const fen = new T.Mesh(new T.TorusGeometry(4.6, 0.04, 6, 48), lam("#d6a84a")); fen.rotation.x = Math.PI / 2; fen.position.set(WX(X), 1.1, WZ(Y)); G.add(fen);
    plate(textTex([["SKY DROP", 96, "#ffffff", 800, 0.5]], { w: 512, h: 130, bg: "#2a6fd6" }), X, Y + 4.7, 1.25, 1.2, 0.3, { tone: true });
    plight("#7fd8ff", 1.5, 20, X + 3, Y + 4, 4);
  }

  // ---------- swing ride ----------
  { const X = -106, Y = -14.0, sg = new T.Group(); sg.position.set(WX(X), 0, WZ(Y)); G.add(sg);
    const base = new T.Mesh(new T.CylinderGeometry(2.4, 2.8, 0.5, 20), lam("#3a3e48")); base.position.y = 0.25; sg.add(base);
    const pole = new T.Mesh(new T.CylinderGeometry(0.45, 0.65, 8.5, 14), lam("#ece6d6")); pole.position.y = 4.75; sg.add(pole);
    const crown = new T.Group(); crown.position.y = 9; sg.add(crown);
    const top = new T.Mesh(new T.ConeGeometry(4.6, 1.6, 24), new T.MeshLambertMaterial({ map: tex(512, 64, (g) => { for (let i = 0; i < 16; i++) { g.fillStyle = i % 2 ? "#2a6fd6" : "#f4f1e8"; g.fillRect(i * 32, 0, 32, 64); } }) })); top.position.y = 0.9; crown.add(top);
    const band = new T.Mesh(new T.CylinderGeometry(4.5, 4.5, 0.5, 24, 1, true), new T.MeshLambertMaterial({ color: "#c8202c", side: T.DoubleSide })); crown.add(band);
    const sb = new T.InstancedMesh(new T.SphereGeometry(0.08, 6, 5), new T.MeshBasicMaterial({ toneMapped: false }), 48); const d = new T.Object3D(); for (let k = 0; k < 48; k++) { const a = k / 48 * Math.PI * 2; d.position.set(Math.cos(a) * 4.56, -0.1, Math.sin(a) * 4.56); d.updateMatrix(); sb.setMatrixAt(k, d.matrix); sb.setColorAt(k, new T.Color(k % 2 ? "#ffe6a0" : "#7ee8ff")); } crown.add(sb);
    FAIR.swings = [];
    for (let k = 0; k < 16; k++) { const a = k / 16 * Math.PI * 2, arm = new T.Group(); arm.position.set(Math.cos(a) * 4.2, -0.25, Math.sin(a) * 4.2); arm.rotation.y = -a; crown.add(arm);
      const piv = new T.Group(); arm.add(piv);
      [-0.22, 0.22].forEach((o) => { const ch = new T.Mesh(new T.CylinderGeometry(0.012, 0.012, 7.5, 4), lam("#cfd6df")); ch.position.set(0, -3.75, o); piv.add(ch); });
      const seat = new T.Mesh(new T.BoxGeometry(0.5, 0.08, 0.55), lam(["#ffd84a", "#3fe0e8", "#ff6fa8", "#9b7bff"][k % 4])); seat.position.y = -7.5; piv.add(seat);
      if (k % 4 !== 1) rider(RC(k + 3), 0.72, piv, 0, -7.46, 0, Math.PI); else if (k === 1) { const st = new T.Object3D(); st.position.set(0, -7.46 + 0.62, 0); piv.add(st); FAIR.swingSeat = st; }
      FAIR.swings.push(piv); }
    crown.userData.dyn = true; FAIR.swing = { crown };
    for (let k = 0; k < 28; k++) { const a = k / 28 * Math.PI * 2; cyl(X + Math.cos(a) * 9.0, Y + Math.sin(a) * 9.0, 0, 1.0, 0.04, 0.04, "#d6a84a", 6); }
    const fen = new T.Mesh(new T.TorusGeometry(9.0, 0.04, 6, 64), lam("#d6a84a")); fen.rotation.x = Math.PI / 2; fen.position.set(WX(X), 1.0, WZ(Y)); G.add(fen);
    plight("#9fd8ff", 1.6, 22, X + 5, Y, 5);
  }

  // ---------- RIPTIDE: the giant roller coaster out past the west fence ----------
  // 35 m chain lift, a 33 m first drop, a huge banked turnaround, a camelback hill, a helix and a brake run.
  // The train's speed comes from real physics: gravity, rolling friction and air drag, the lift chain and the brakes.
  function buildTrack(T, WX, WZ) {
    // [map x, map y, height, tag]
    const CP = [
      [-134, -12, 1.0, "st"], [-146, -12, 1.0, "st"], [-158, -12, 1.0, "st"],
      [-166, -12, 2.2, "lift"], [-176, -12, 10, "lift"], [-190, -12, 23.5, "lift"], [-204, -12, 37, "lift"], [-214, -12, 46.5, "lift"],
      [-219, -12, 50, ""], [-224, -12.4, 50.8, ""], [-229, -13.8, 48.5, ""], [-233, -17, 42, ""], [-234.5, -21.5, 34, ""], [-232, -25.5, 25, ""], [-226, -27.3, 16, ""], [-216, -27.6, 7, ""], [-204, -26.9, 2.5, ""],
      [-192, -27, 9, ""], [-178, -26.5, 22, ""], [-164, -26.3, 32, ""],
      [-152, -25.8, 35, ""], [-140, -23.5, 36, ""], [-132, -17, 36.5, ""], [-130, -9, 36, ""], [-133, -1.5, 35, ""], [-141, 4, 33.5, ""], [-152, 6.5, 30, ""],
      [-164, 7, 20, ""], [-176, 7.5, 8, ""], [-188, 7.2, 3, ""], [-200, 6.6, 12, ""], [-211, 5.5, 24, ""],
      [-220, 2.5, 31, ""], [-226, -3, 34, ""], [-226, -10, 33, ""], [-221, -15.5, 30, ""], [-213, -18.5, 20, ""], [-204, -19.3, 7, "trim"], [-196, -19.5, 3, "trim"], [-190, -19.5, 3, "trim"],
      [-183, -18.5, 3, "trim"], [-178, -15, 3, ""], [-176.5, -10, 3, ""], [-175.5, -4.5, 3, ""], [-171, -0.5, 3, ""],
      [-161, 0, 3.0, "brk"], [-150, -2, 1.2, "brk"], [-140, -2, 1.0, "brk"],
      [-131, -3.2, 1.0, "brk"], [-127.5, -7, 1.0, "brk"], [-130.5, -11.2, 1.0, "brk"]];
    const c0 = new T.CatmullRomCurve3(CP.map((p) => new T.Vector3(WX(p[0]), p[2], WZ(p[1]))), true, "centripetal");
    // smooth the heights (not the station or the lift) so every dip and crest is a gentle, rideable curve
    const m0 = Math.round(c0.getLength()), raw = []; for (let i = 0; i < m0; i++) raw.push(c0.getPointAt(i / m0));
    // lock the station, the lift and the brake run (found by their control points, in track order) so smoothing never bends them
    const near = (c) => { const v = new T.Vector3(WX(c[0]), c[2], WZ(c[1])); let b = 0, bd = 1e9; raw.forEach((p, i) => { const d = p.distanceToSquared(v); if (d < bd) { bd = d; b = i; } }); return b; };
    const lastLift = CP.reduce((b, c, k) => (c[3] === "lift" ? k : b), 0), firstBrk = CP.findIndex((c) => c[3] === "brk");
    const lockA = near(CP[lastLift + 1]), lockB = near(CP[firstBrk + 1]);
    const lockH = raw.map((p, i) => i <= lockA || i >= lockB);
    for (let it = 0; it < 160; it++) { const h = raw.map((p) => p.y); for (let i = 0; i < m0; i++) { if (lockH[i]) continue; raw[i].y = 0.25 * h[(i - 1 + m0) % m0] + 0.5 * h[i] + 0.25 * h[(i + 1) % m0]; } }
    raw.forEach((p) => (p.y = Math.max(p.y, 1.0)));
    // then flatten only the spots that would push or lift riders too hard for the speed they're going (keeps g between about -0.7 and 4.3)
    { const g = 9.81, top = raw.reduce((b, p, i) => (p.y > raw[b].y ? i : b), 0), dsr = raw.map((p, i) => p.distanceTo(raw[(i + 1) % m0]));
      for (let it = 0; it < 3000; it++) { const v2 = new Float32Array(m0); let w = 16; let bad = 0;
        for (let k = 0; k < m0; k++) { const i = (top + k) % m0, j = (i + 1) % m0; v2[i] = w; w = Math.max(1, w - 2 * g * (raw[j].y - raw[i].y) - 2 * (0.012 * g + 0.0009 * w) * dsr[i]); if (lockH[j]) w = 16; }
        const fix = [], fixH = [];
        for (let i = 0; i < m0; i++) { if (lockH[i]) continue; const a = raw[(i - 2 + m0) % m0], b = raw[i], c = raw[(i + 2) % m0];
          const la = Math.hypot(b.x - a.x, b.z - a.z), lc = Math.hypot(c.x - b.x, c.z - b.z), t1 = Math.atan2(b.y - a.y, la), t2 = Math.atan2(c.y - b.y, lc), kv = (t2 - t1) / (0.5 * (a.distanceTo(b) + b.distanceTo(c)));
          const gv = Math.cos(0.5 * (t1 + t2)) + v2[i] * kv / g; if (gv > 4.3 || gv < -0.7) { fix.push(i); bad++; }
          let dh = Math.atan2(c.x - b.x, c.z - b.z) - Math.atan2(b.x - a.x, b.z - a.z); while (dh > Math.PI) dh -= 2 * Math.PI; while (dh < -Math.PI) dh += 2 * Math.PI;
          }
        if (!bad) break;
        const h = raw.map((p) => p.y); fix.forEach((i) => { for (let d = -6; d <= 6; d++) { const k = (i + d + m0) % m0; if (lockH[k]) continue; raw[k].y = 0.25 * h[(k - 1 + m0) % m0] + 0.5 * h[k] + 0.25 * h[(k + 1) % m0]; } });
        raw.forEach((p) => (p.y = Math.max(p.y, 1.0))); } }
    const curve = new T.CatmullRomCurve3(raw.filter((p, i) => i % 2 === 0), true, "centripetal");
    const ds = 0.5; let L = curve.getLength(), n = Math.round(L / ds), S = [];
    for (let i = 0; i < n; i++) { const u = i / n; S.push({ p: curve.getPointAt(u), t: curve.getTangentAt(u) }); }
    // ---- round 11: a big teardrop VERTICAL LOOP at the bottom of the first drop ----
    // The loop is built by turning the track through a full circle with a wide radius at the bottom (16 m, gentler on riders)
    // and a tight one at the top (8 m). It steps 3 m sideways so the way out runs beside the way in, and the track after it eases back.
    let LOOP = null;
    { let iL = -1, hb = 1e9; S.forEach((q, i) => { const mx = q.p.x + 80, my = q.p.z + 7; if (mx > -212 && mx < -184 && my < -24 && q.p.y < hb) { hb = q.p.y; iL = i; } });
      const P0 = S[iL].p.clone(), d = new T.Vector3(S[iL].t.x, 0, S[iL].t.z).normalize(), up = new T.Vector3(0, 1, 0), sd = new T.Vector3().crossVectors(d, up).normalize(), w = -3.0;
      const rb = 16, rt = 8, rho = (f) => rt + (rb - rt) * (1 + Math.cos(f)) / 2, sm = (u) => u * u * (3 - 2 * u);
      const pts = []; let x = 0, y = 0; const NF = 2000; for (let k = 0; k <= NF; k++) { const f = k / NF * Math.PI * 2; pts.push([x, y, f]); const df = Math.PI * 2 / NF, r = rho(f + df / 2); x += r * Math.cos(f + df / 2) * df; y += r * Math.sin(f + df / 2) * df; }
      const shift = x;   // how far forward the loop comes out
      const loopP = pts.map(([x, y, f]) => P0.clone().addScaledVector(d, x).addScaledVector(up, y).addScaledVector(sd, w * sm(f / (Math.PI * 2))));
      // the track after the loop starts 'shift' further on and w to the side, easing back onto its old line over 70 m
      const after = [], NE = 140; for (let k = 1; k < n; k++) { const q = S[(iL + k) % n].p.clone(), u = Math.min(1, k / NE), e = 1 - sm(u); after.push(q.addScaledVector(d, shift * e).addScaledVector(sd, w * e)); }
      // stitch: before the loop (from the station round to the loop), the loop, then the rest; resample every 0.5 m
      const poly = []; for (let k = 0; k <= iL; k++) poly.push(S[k].p.clone()); const nb = poly.length; loopP.slice(1).forEach((q) => poly.push(q)); const ne = poly.length; for (let k = 0; k < n - iL - 1; k++) poly.push(after[k]);
      const cum = [0]; for (let k = 1; k < poly.length; k++) cum.push(cum[k - 1] + poly[k].distanceTo(poly[k - 1])); const tot = cum[cum.length - 1] + poly[poly.length - 1].distanceTo(poly[0]);
      const NS = Math.round(tot / ds), out = []; let j = 0; const loopA = cum[nb - 1], loopB = cum[ne - 1];
      for (let k = 0; k < NS; k++) { const sk = k * tot / NS; while (j < poly.length - 2 && cum[j + 1] < sk) j++; const a = poly[j], b = j + 1 < poly.length ? poly[j + 1] : poly[0], seg = (j + 1 < poly.length ? cum[j + 1] : tot) - cum[j], u = seg > 0 ? (sk - cum[j]) / seg : 0; out.push({ p: a.clone().lerp(b, Math.min(1, Math.max(0, u))), loop: sk > loopA && sk < loopB }); }
      out.forEach((q, k) => { q.t = out[(k + 1) % NS].p.clone().sub(out[(k - 1 + NS) % NS].p).normalize(); });
      S = out; n = NS; L = n * ds; LOOP = { d, sd, P0, w, i0: Math.round(loopA / (tot / NS)), i1: Math.round(loopB / (tot / NS)) }; }
    // tag ranges: find nearest sample index for each control point
    const cpIdx = CP.map((c) => { const v = new T.Vector3(WX(c[0]), c[2], WZ(c[1])); let b = 0, bd = 1e9; S.forEach((s, i) => { const d = s.p.distanceToSquared(v); if (d < bd) { bd = d; b = i; } }); return b; });
    const tagAt = new Array(n).fill("");
    for (let k = 0; k < CP.length; k++) { const tg = CP[k][3]; if (!tg) continue; const a = cpIdx[k], b = cpIdx[(k + 1) % CP.length]; if (tg === "st" && CP[(k + 1) % CP.length][3] !== "st") continue; for (let i = a; i !== b; i = (i + 1) % n) tagAt[i] = tg; }
    // lift runs until the crest point
    const stopI = cpIdx[1];                       // the train stops here (middle of the station)
    // simulate one lap from the stop point
    const g = 9.81, v = new Float32Array(n); let s = 0, vel = 0, time = 0; const trace = [];
    const hAt = (x) => { const i = Math.floor(x / ds) % n, f = x / ds - Math.floor(x / ds), a = S[(i + stopI) % n].p.y, b = S[(i + 1 + stopI) % n].p.y; return a + (b - a) * f; };
    const tagS = (x) => tagAt[(Math.floor(x / ds) + stopI) % n];
    let dt = 0.01;
    while (s < L - 0.01 && time < 400) {
      const tg = tagS(s), slope = (hAt(s + 0.25) - hAt(s - 0.25)) / 0.5;
      let a = -g * slope - 0.012 * g - 0.0009 * vel * vel;
      if (tg === "st") { a = vel < 2.0 ? 1.2 : 0; }
      vel += a * dt;
      if (tg === "lift") vel = Math.max(vel, 4.2);
      if (tg === "brk") vel = Math.min(vel, Math.max(4.5, vel - 7 * dt));
      if (tg === "trim") vel = Math.min(vel, Math.max(7, vel - 9 * dt));
      if (tg === "st" && s > L - 30) vel = Math.max(1.0, Math.min(vel, 2.2));
      if (vel < 0.3) vel = 0.3;
      s += vel * dt; time += dt; trace.push([s, vel]);
    }
    // speed per sample (indexed from 0)
    let ti = 0; for (let j = 0; j < n; j++) { const k = (j + stopI) % n, sk = j * ds; while (ti < trace.length - 1 && trace[ti][0] < sk) ti++; v[k] = trace[ti] ? trace[ti][1] : 1; }
    // banking from speed and horizontal curvature, smoothed
    const bank = new Float32Array(n);
    for (let k = 0; k < n; k++) { const a = S[(k - 4 + n) % n].t, b = S[(k + 4) % n].t; const ha = Math.atan2(a.x, a.z), hb = Math.atan2(b.x, b.z); let dh = hb - ha; while (dh > Math.PI) dh -= 2 * Math.PI; while (dh < -Math.PI) dh += 2 * Math.PI; const kap = dh / (8 * ds); bank[k] = Math.max(-1.4, Math.min(1.4, Math.atan(v[k] * v[k] * kap / g))); }
    for (let k = LOOP.i0 - 12; k <= LOOP.i1 + 12; k++) bank[(k + n) % n] = 0;
    const bs = new Float32Array(n); for (let k = 0; k < n; k++) { let t = 0; for (let j = -10; j <= 10; j++) t += bank[(k + j + n) % n]; bs[k] = t / 21; }
    // ---- round 11: a HEARTLINE ROLL on the westbound dip: the whole track twists one full turn ----
    { let r0 = -1, r1 = -1; S.forEach((q, k) => { const mx = q.p.x + 80, my = q.p.z + 7; if (my > 4 && my < 10 && mx < -168 && mx > -188) { if (r0 < 0) r0 = k; r1 = k; } });
      if (r0 >= 0) { const sm = (u) => u * u * (3 - 2 * u); for (let k = r0; k <= r1; k++) { const u = (k - r0) / (r1 - r0); bs[k] = bs[k] * (1 - Math.sin(u * Math.PI)) + Math.PI * 2 * sm(u); S[k].roll = true; } } }
    // frames: forward, up (banked), side
    const up0 = new T.Vector3(0, 1, 0);
    S.forEach((sm, k) => { if (sm.loop) { const side = LOOP.sd.clone().addScaledVector(sm.t, -sm.t.dot(LOOP.sd)).normalize(); sm.side = side; sm.up = new T.Vector3().crossVectors(side, sm.t).normalize(); sm.v = v[k]; sm.bank = 0; sm.tag = tagAt[k]; return; }
      const side = new T.Vector3().crossVectors(sm.t, up0).normalize(); const up = new T.Vector3().crossVectors(side, sm.t).normalize(); const q = new T.Quaternion().setFromAxisAngle(sm.t, -bs[k]); sm.side = side.applyQuaternion(q); sm.up = up.applyQuaternion(q); sm.v = v[k]; sm.bank = bs[k]; sm.tag = tagAt[k]; });
    return { CP, curve, S, L, n, ds, stopI, lap: time, trace, cpIdx, LOOP };
  }

  { const TR = buildTrack(T, WX, WZ), S = TR.S, n = TR.n, ds = TR.ds;
    const steel = lam("#e9e2cf"), dark = lam("#2b3138"), teal = lam("#16a7b4");
    const wPos = (s, off) => s.p.clone().addScaledVector(s.side, off[0]).addScaledVector(s.up, off[1]);
    // two rails and a box spine under them, all following the banked track
    const rail = (off, r, m, seg) => { const pts = []; for (let i = 0; i < n; i += 2) pts.push(wPos(S[i], off)); const c = new T.CatmullRomCurve3(pts, true, "centripetal"); const me = new T.Mesh(new T.TubeGeometry(c, Math.round(n / 2), r, seg || 6, true), m); scene.add(me); return me; };
    rail([0.55, 0], 0.075, lam("#d8dde6")); rail([-0.55, 0], 0.075, lam("#d8dde6"));
    rail([0, -0.42], 0.2, teal, 8);
    const led = rail([0, -0.66], 0.03, new T.MeshBasicMaterial({ color: "#3fe0e8", toneMapped: false }), 4);
    // the lift chain between the rails
    { const pts = []; for (let i = 0; i < n; i++) if (S[i].tag === "lift") pts.push(wPos(S[i], [0, 0.02])); scene.add(new T.Mesh(new T.TubeGeometry(new T.CatmullRomCurve3(pts), pts.length, 0.05, 4, false), lam("#3a3e48"))); }
    // ties every metre, set square to the banked track
    const tie = new T.InstancedMesh(new T.BoxGeometry(1.4, 0.1, 0.16), lam("#4a5058"), Math.ceil(n / 2)), m4 = new T.Matrix4(), q = new T.Quaternion(), sc = new T.Vector3(1, 1, 1), xA = new T.Vector3();
    for (let i = 0, k = 0; i < n; i += 2, k++) { const s = S[i]; xA.crossVectors(s.up, s.t); m4.makeBasis(xA, s.up, s.t); m4.setPosition(wPos(s, [0, -0.14])); tie.setMatrixAt(k, m4); } scene.add(tie);
    // the lift's walkway with a hand rail, for the crew
    { const lift = S.filter((s) => s.tag === "lift"); const pl = new T.InstancedMesh(new T.BoxGeometry(0.8, 0.05, 1.02), lam("#6a6e76"), Math.ceil(lift.length / 2)), po = new T.InstancedMesh(new T.CylinderGeometry(0.025, 0.025, 1, 5), steel, Math.ceil(lift.length / 4));
      let a = 0, b = 0; lift.forEach((s, i) => { if (i % 2) return; xA.crossVectors(s.up, s.t); m4.makeBasis(xA, s.up, s.t); m4.setPosition(wPos(s, [-1.25, -0.2])); pl.setMatrixAt(a++, m4); if (i % 4 === 0) { m4.makeBasis(xA, s.up, s.t); m4.scale(new T.Vector3(1, 1.0, 1)); m4.setPosition(wPos(s, [-1.6, 0.3])); po.setMatrixAt(b++, m4); } }); pl.count = a; po.count = b; scene.add(pl, po);
      const hr = []; lift.forEach((s, i) => { if (i % 4 === 0) hr.push(wPos(s, [-1.6, 0.8])); }); scene.add(new T.Mesh(new T.TubeGeometry(new T.CatmullRomCurve3(hr), hr.length, 0.03, 4, false), steel)); }
    // supports: single columns where it's low, braced A-frame towers where it's high, all on concrete footings.
    // A support is left out where it would pass through another part of the track.
    const legs = [], feet = []; const clear = (x, z, top, me) => { for (let j = 0; j < n; j += 2) { if (Math.abs(j - me) < 30 || Math.abs(j - me) > n - 30) continue; const p = S[j].p; if (p.y < top - 0.3 && Math.hypot(p.x - x, p.z - z) < 1.8) return false; } return true; };
    const inPath = (x, z) => { const mx = x + 80, my = z + 7; return mx > -166 && mx < -122 && my > -24 && my < -12.6; };
    for (let i = 0; i < n; i += 8) { const s = S[i]; if (s.tag === "st" || (s.loop && s.up.y < 0.93) || s.roll) continue; const top = wPos(s, [0, -0.6]); if (top.y < 1.3) continue;
      const hs = new T.Vector3(s.side.x, 0, s.side.z).normalize(), spread = top.y > 9 ? 1.0 + top.y * 0.09 : 0;
      if (top.y > 9 && i % 16) continue;   // tall towers every 8 m, short posts every 4 m
      if (!clear(top.x, top.z, top.y, i) || inPath(top.x, top.z)) continue;
      if (!spread) { legs.push([new T.Vector3(top.x, 0.3, top.z), top, 0.2]); feet.push(new T.Vector3(top.x, 0.15, top.z)); continue; }
      const fa = new T.Vector3(top.x, 0.3, top.z).addScaledVector(hs, spread), fb = new T.Vector3(top.x, 0.3, top.z).addScaledVector(hs, -spread);
      if (!clear(fa.x, fa.z, top.y, i) || !clear(fb.x, fb.z, top.y, i)) continue;
      legs.push([fa, top, 0.2], [fb, top, 0.2]); feet.push(fa.clone().setY(0.15), fb.clone().setY(0.15));
      for (let h = 5; h < top.y - 2; h += 5.5) { const k = h / top.y; const a = fa.clone().lerp(top, k), b = fb.clone().lerp(top, k); legs.push([a, b, 0.09]); const k2 = Math.min(0.97, (h + 5.5) / top.y); legs.push([a, fb.clone().lerp(top, k2), 0.07]); } }
    const lg = new T.InstancedMesh(new T.CylinderGeometry(1, 1, 1, 8), steel, legs.length), up = new T.Vector3(0, 1, 0);
    legs.forEach(([a, b, r], k) => { const d = b.clone().sub(a), L = d.length(); q.setFromUnitVectors(up, d.normalize()); m4.compose(a.clone().add(b).multiplyScalar(0.5), q, new T.Vector3(r, L, r)); lg.setMatrixAt(k, m4); }); scene.add(lg);
    const ft = new T.InstancedMesh(new T.BoxGeometry(0.9, 0.3, 0.9), lam("#9a968e"), feet.length); feet.forEach((p, k) => { m4.makeTranslation(p.x, p.y, p.z); ft.setMatrixAt(k, m4); }); scene.add(ft);

    // ---- round 11: a lit TUNNEL over the low trim run (the train dives in at 70 km/h) ----
    { const ids = []; S.forEach((q, k) => { const mx = q.p.x + 80, my = q.p.z + 7; if (my > -21 && my < -17.5 && mx > -199 && mx < -184 && !q.loop) ids.push(k); });
      const brick = tex(128, 128, (g) => { g.fillStyle = "#3a3640"; g.fillRect(0, 0, 128, 128); for (let r = 0; r < 8; r++) for (let c = 0; c < 5; c++) { g.fillStyle = `hsl(${250 + ((r * 7 + c * 3) % 5) * 4},8%,${34 + ((r * 5 + c * 11) % 7) * 2.5}%)`; g.fillRect(c * 28 + (r % 2) * 14 - 14, r * 16 + 1, 26, 14); } }), brick2 = brick.clone(); brick2.needsUpdate = true; brick2.wrapS = brick2.wrapT = T.RepeatWrapping; brick2.repeat.set(2, 2);
      const wallM = new T.MeshLambertMaterial({ color: "#8a8494", emissive: "#0a0910", map: brick }), stone = new T.MeshLambertMaterial({ color: "#b0a8b8", map: brick2 });
      const N = Math.ceil(ids.length / 2), walls = new T.InstancedMesh(new T.BoxGeometry(1, 1, 1), wallM, N * 3), strip = new T.InstancedMesh(new T.BoxGeometry(1, 1, 1), new T.MeshBasicMaterial({ color: "#ffffff", toneMapped: false }), N * 2);
      const m = new T.Matrix4(), qq = new T.Quaternion(), e = new T.Euler(), sc3 = new T.Vector3(), cc = new T.Color(); let a = 0, b = 0;
      for (let j = 0; j < ids.length; j += 2) { const q = S[ids[j]], h = q.p.y + 4.1, yaw = Math.atan2(q.t.x, q.t.z), hs = new T.Vector3(q.t.z, 0, -q.t.x).normalize(); qq.setFromEuler(e.set(0, yaw, 0));
        [-2.4, 2.4].forEach((o) => { m.compose(new T.Vector3(q.p.x + hs.x * o, h / 2, q.p.z + hs.z * o), qq, sc3.set(0.35, h, 1.06)); walls.setMatrixAt(a++, m); });
        m.compose(new T.Vector3(q.p.x, h + 0.2, q.p.z), qq, sc3.set(5.2, 0.4, 1.06)); walls.setMatrixAt(a++, m);
        // light strips along both walls, chasing colours (set every frame)
        if (j % 4 === 0) [-2.2, 2.2].forEach((o) => { m.compose(new T.Vector3(q.p.x + hs.x * o, q.p.y + 2.4, q.p.z + hs.z * o), qq, sc3.set(0.06, 0.12, 1.6)); strip.setMatrixAt(b, m); strip.setColorAt(b, cc.set("#3fe0e8")); b++; }); }
      walls.count = a; strip.count = b; scene.add(walls, strip); FAIR.tunnel = { strip, n: b };
      // stone portals at both ends with a name board over the way in
      [ids[0], ids[ids.length - 1]].forEach((k, z) => { const q = S[k], h = q.p.y + 4.1, yaw = Math.atan2(q.t.x, q.t.z), hs = new T.Vector3(q.t.z, 0, -q.t.x).normalize(), g = new T.Group(); g.position.set(q.p.x, 0, q.p.z); g.rotation.y = yaw; scene.add(g);
        const Bx = (w, hh, d, x, y, zz, mm) => { const o = new T.Mesh(new T.BoxGeometry(w, hh, d), mm); o.position.set(x, y, zz); g.add(o); return o; };
        Bx(1.2, h + 1.0, 0.8, -2.9, (h + 1.0) / 2, 0, stone); Bx(1.2, h + 1.0, 0.8, 2.9, (h + 1.0) / 2, 0, stone); Bx(7.0, 1.2, 0.8, 0, h + 0.6, 0, stone);
        for (let r = 0; r < 9; r++) { const bl = new T.Mesh(new T.SphereGeometry(0.11, 8, 6), glow(r % 2 ? "#ffd84a" : "#ff6fa8")); bl.position.set(-3.2 + r * 0.8, h + 1.3, z ? -0.42 : 0.42); g.add(bl); }
        if (!z) { const sg = new T.Mesh(new T.PlaneGeometry(4.2, 0.9), new T.MeshBasicMaterial({ map: textTex([["THE DEEP", 150, "#3fe0e8", 900, 0.55]], { w: 1024, h: 220, bg: "#0b0d1a", border: "#3fe0e8", bw: 10 }), toneMapped: false })); sg.position.set(0, h + 0.6, -0.42); sg.rotation.y = Math.PI; g.add(sg); }
        }); }
    // the station: a raised platform beside the track, steel columns, a big roof with the RIPTIDE sign
    { box(-160, -15.0, -136, -12.85, 0, 1.0, lam("#5a4636")); box(-160, -15.0, -136, -12.85, 1.0, 1.05, lam("#8a6a48"));
      for (let k = 0; k < 6; k++) box(-136 + k * 0.67, -15.0, -136 + (k + 1) * 0.67, -12.85, 0, 1.0 - k * 0.16, lam("#7a6a5a"));   // the ramp up
      box(-160, -15.1, -136, -15.0, 1.05, 2.05, lam("#1d1e24")); box(-160, -15.12, -136, -14.98, 1.98, 2.06, lam("#d6a84a"));   // back rail
      box(-160, -11.15, -136, -9.0, 0, 1.0, lam("#5a4636")); box(-160, -11.15, -136, -9.0, 1.0, 1.05, lam("#8a6a48"));         // exit side
      for (let x = -160; x <= -135.9; x += 4) { cyl(x, -15.4, 0, 5.4, 0.13, 0.13, "#2b3138", 8); cyl(x, -8.8, 0, 5.4, 0.13, 0.13, "#2b3138", 8); }
      const rf = tex(256, 32, (g) => { for (let k = 0; k < 8; k++) { g.fillStyle = k % 2 ? "#f4f1e8" : "#16a7b4"; g.fillRect(k * 32, 0, 32, 32); } }); rf.wrapS = T.RepeatWrapping; rf.repeat.set(8, 1);
      box(-161, -16.0, -135, -8.2, 5.4, 5.7, new T.MeshLambertMaterial({ map: rf }));
      box(-161, -16.05, -135, -15.9, 5.0, 5.75, lam("#14151a")); box(-135.1, -16.05, -134.95, -8.2, 5.0, 5.75, lam("#14151a"));
      plate(textTex([["RIPTIDE", 150, "#ffffff", 800, 0.5, "#3fe0e8"]], { w: 1024, h: 180, bg: "#14151a" }), -148, -16.08, 5.37, 8, 1.4, { tone: false, ry: Math.PI });
      plate(textTex([["RIPTIDE", 150, "#ffffff", 800, 0.5, "#3fe0e8"]], { w: 1024, h: 180, bg: "#14151a" }), -134.9, -12.1, 5.37, 6, 1.05, { tone: false, ry: Math.PI / 2 });
      // a big sign at the gate in the fence, with the ride's numbers
      cyl(-125.6, -20.0, 0, 5.6, 0.1, 0.1, "#2b3138", 8); cyl(-125.6, -14.2, 0, 5.6, 0.1, 0.1, "#2b3138", 8);
      plate(textTex([["RIPTIDE", 140, "#ffffff", 800, 0.36, "#3fe0e8"], ["50 m drop · 100 km/h · loop · roll · 600 m", 50, "#ffd84a", 600, 0.76]], { w: 1024, h: 300, bg: "#14151a", border: "#3fe0e8", bw: 10 }), -125.55, -17.1, 4.75, 5.6, 1.6, { tone: false, ry: Math.PI / 2 });
      plate(textTex([["Hold on to your fins!", 80, "#ffffff", 700, 0.5]], { w: 1024, h: 140, bg: "#c8202c" }), -125.55, -17.1, 3.6, 4.2, 0.55, { tone: false, ry: Math.PI / 2 });
      plight("#7fe8ff", 1.6, 26, -148, -12, 4.6);
      // people waiting on the platform
      [[-150, -14.2], [-151.2, -14.4], [-152.5, -14.1], [-142, -14.3]].forEach(([x, y], i) => npc({ col: RC(i + 2), x, y, z: 1.05, yaw: 0, s: i === 1 ? 0.75 : 1 }));
    }
    // the train: six cars with moulded bodies, headrests, lap bars and real wheel sets; the front car has a nose and lamps
    const shp = new T.Shape(); shp.moveTo(-1.1, 0); shp.lineTo(1.05, 0); shp.quadraticCurveTo(1.25, 0.05, 1.18, 0.45); shp.quadraticCurveTo(1.1, 0.78, 0.72, 0.8); shp.lineTo(0.5, 0.62); shp.lineTo(-0.62, 0.48);
    shp.quadraticCurveTo(-0.72, 0.5, -0.78, 0.95); shp.quadraticCurveTo(-0.85, 1.12, -1.0, 1.08); shp.quadraticCurveTo(-1.14, 1.0, -1.1, 0);
    const bodyG = new T.ExtrudeGeometry(shp, { depth: 1.5, bevelEnabled: true, bevelThickness: 0.05, bevelSize: 0.05, bevelSegments: 2, curveSegments: 6 }); bodyG.rotateY(-Math.PI / 2); bodyG.translate(0.75, 0.18, 0);
    const CC = ["#16a7b4", "#1f4fb8", "#16a7b4", "#1f4fb8", "#16a7b4", "#1f4fb8"], gold = lam("#e6c25a", "#2a2000");
    const train = [], seats = [];
    for (let k = 0; k < 6; k++) { const c = new T.Group(); scene.add(c); c.userData.dyn = true;
      c.add(new T.Mesh(bodyG, lam(CC[k], "#04121a")));
      const ch = new T.Mesh(new T.BoxGeometry(1.3, 0.16, 2.0), dark); ch.position.y = 0.12; c.add(ch);
      [-0.79, 0.79].forEach((x) => { const st = new T.Mesh(new T.BoxGeometry(0.03, 0.08, 2.1), gold); st.position.set(x, 0.52, 0.05); c.add(st); });
      [-0.36, 0.36].forEach((x) => { const cu = new T.Mesh(new T.BoxGeometry(0.62, 0.12, 0.6), lam("#1d1e24")); cu.position.set(x, 0.68, -0.25); c.add(cu);
        const hr = new T.Mesh(new T.BoxGeometry(0.5, 0.55, 0.14), lam("#1d1e24")); hr.position.set(x, 1.4, -0.86); c.add(hr);
        const bar = new T.Mesh(new T.TorusGeometry(0.2, 0.035, 6, 12, Math.PI), lam("#ffd84a", "#2a2000")); bar.position.set(x, 0.86, 0.12); bar.rotation.x = -1.1; c.add(bar); });
      // wheel sets: running wheels on top of each rail and up-stop wheels underneath, front and back
      [-0.72, 0.72].forEach((z) => [-0.55, 0.55].forEach((x) => { const w = new T.Mesh(new T.CylinderGeometry(0.11, 0.11, 0.1, 10), lam("#8a8f98")); w.rotation.z = Math.PI / 2; w.position.set(x, 0.19, z); c.add(w);
        const u = w.clone(); u.position.y = -0.19; c.add(u); const yk = new T.Mesh(new T.BoxGeometry(0.06, 0.52, 0.3), dark); yk.position.set(x + Math.sign(x) * 0.1, 0.0, z); c.add(yk); }));
      if (k < 5) { const cp = new T.Mesh(new T.CylinderGeometry(0.06, 0.06, 0.5, 6), dark); cp.rotation.x = Math.PI / 2; cp.position.set(0, 0.2, -1.3); c.add(cp); }
      if (k === 0) { const nose = new T.Mesh(new T.SphereGeometry(0.55, 14, 10), lam(CC[0], "#04121a")); nose.scale.set(1.4, 0.7, 0.8); nose.position.set(0, 0.48, 1.12); c.add(nose);
        [-0.42, 0.42].forEach((x) => { const hl = new T.Mesh(new T.SphereGeometry(0.1, 10, 8), glow("#fff3c8")); hl.position.set(x, 0.55, 1.5); c.add(hl); });
        const fin = new T.Mesh(new T.ConeGeometry(0.22, 0.45, 4), lam("#ffd84a", "#2a2000")); fin.scale.set(0.25, 1, 1.4); fin.position.set(0, 0.88, 1.32); fin.rotation.x = -0.7; c.add(fin); }
      // riders: some hold on, some throw their arms up. The front-left seat stays free for you.
      [-0.36, 0.36].forEach((x, j) => { if (k === 0 && j === 0) return; if (k === 5 && j === 1) return; const r = rider(RC(k * 2 + j + 1), 0.9, c, x, 0.74, -0.22, 0); if ((k + j) % 2) poseCheer(r, k); });
      const seat = new T.Object3D(); seat.position.set(-0.36, 1.58, -0.2); seat.rotation.y = Math.PI; c.add(seat); seats.push(seat);
      train.push(c); }
    // the ride itself: load for a while, roll out, chain lift, then gravity does the rest
    const L = TR.L, g = 9.81, GAP = 2.55, stopS = TR.stopI * ds + 6, CO = { s: stopS, v: 0, phase: "load", t: 6, laps: 0, seat: seats[0], led, train };
    const at = (s) => { s = ((s % L) + L) % L; const f = s / ds, i = Math.floor(f) % n, j = (i + 1) % n, u = f - Math.floor(f); return { i, a: S[i], b: S[j], u }; };
    const hAt = (s) => { const r = at(s); return r.a.p.y + (r.b.p.y - r.a.p.y) * r.u; };
    const pp = new T.Vector3(), tt = new T.Vector3(), uu = new T.Vector3();
    CO.frame = (dt, t) => {
      if (CO.phase === "load") { CO.v = 0; CO.t -= dt; if (CO.t <= 0) { CO.phase = "run"; CO.run = 0; } }
      else { const mid = CO.s - GAP * 2.5, slope = (hAt(mid + 0.5) - hAt(mid - 0.5)), tg = at(CO.s).a.tag;
        let a = -g * slope - 0.012 * g * Math.sign(CO.v) - 0.0009 * CO.v * CO.v; CO.run += CO.v * dt;
        if (tg === "st" || CO.run < 14) a = CO.v < 2.0 ? 1.2 : -0.5;
        CO.v += a * dt;
        if (tg === "lift" || at(CO.s - GAP * 5).a.tag === "lift") CO.v = Math.max(CO.v, 4.2);
        if (tg === "brk") CO.v = Math.min(CO.v, Math.max(4.5, CO.v - 7 * dt));
        if (tg === "trim") CO.v = Math.min(CO.v, Math.max(7, CO.v - 9 * dt));
        if (CO.run > L - 40) { const left = L - CO.run; CO.v = Math.min(CO.v, Math.max(0.25, Math.sqrt(2 * 0.9 * Math.max(0, left)))); if (left <= 0.05) { CO.s = stopS; CO.v = 0; CO.phase = "load"; CO.t = 12; CO.laps++; } }
        CO.v = Math.max(0.3, CO.v); if (CO.phase === "run") CO.s += CO.v * dt; }
      train.forEach((c, k) => { const r = at(CO.s - k * GAP), u = r.u; pp.copy(r.a.p).lerp(r.b.p, u); tt.copy(r.a.t).lerp(r.b.t, u).normalize(); uu.copy(r.a.up).lerp(r.b.up, u).normalize(); xA.crossVectors(uu, tt).normalize(); uu.crossVectors(tt, xA);
        m4.makeBasis(xA, uu, tt); c.quaternion.setFromRotationMatrix(m4); c.position.copy(pp); });
      led.material.color.setHSL((t * 0.06) % 1, 1, 0.6);
    };
    FAIR.coaster = CO; CO.frame(0, 0);
    // put the trees back beyond the fence, but never where the track or its supports go
    let sd = 11; const rr = () => { sd = (sd * 16807) % 2147483647; return (sd - 1) / 2147483646; };
    for (let k = 0; k < 70; k++) { const x = -128 - rr() * 168, y = -27 + rr() * 38, wx = WX(x), wz = WZ(y); if (inPath(wx, wz)) continue; let ok = true; for (let j = 0; j < n; j += 3) { const p = S[j].p; if (Math.hypot(p.x - wx, p.z - wz) < 4.5) { ok = false; break; } } if (ok) tree(x, y, 0.9 + rr() * 0.5); }
    // ---- round 10: light the Riptide's grounds so nothing out here is a dark hole ----
    { const upT = tex(64, 64, (g) => { const gr = g.createRadialGradient(32, 32, 0, 32, 32, 32); gr.addColorStop(0, "rgba(110,225,255,.75)"); gr.addColorStop(0.5, "rgba(110,225,255,.25)"); gr.addColorStop(1, "rgba(110,225,255,0)"); g.fillStyle = gr; g.fillRect(0, 0, 64, 64); });
      const N = Math.ceil(feet.length / 2), ul = new T.InstancedMesh(new T.BoxGeometry(0.34, 0.16, 0.34), glow("#9ff3ff"), N), upPool = new T.InstancedMesh(new T.PlaneGeometry(1, 1), new T.MeshBasicMaterial({ map: upT, transparent: true, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false }), N);
      const flat = new T.Quaternion().setFromEuler(new T.Euler(-Math.PI / 2, 0, 0)); let u = 0;
      feet.forEach((p, k) => { if (k % 2) return; m4.makeTranslation(p.x + 0.65, 0.08, p.z); ul.setMatrixAt(u, m4); m4.compose(new T.Vector3(p.x, 0.035, p.z), flat, new T.Vector3(5.5, 5.5, 1)); upPool.setMatrixAt(u++, m4); });
      ul.count = upPool.count = u; scene.add(ul, upPool);
      // three soft teal floods on the big towers, and warm lamp posts with light pools all round the site
      plight("#6fe3ff", 1.3, 34, -222, -18, 9); plight("#6fe3ff", 1.1, 30, -186, -4, 7); plight("#ffcf8a", 1.0, 30, -150, -24, 6);
      const lampOK = (x, y) => { const wx = WX(x), wz = WZ(y); if (inPath(wx, wz)) return false; for (let j = 0; j < n; j += 2) { const p = S[j].p; if (p.y < 8 && Math.hypot(p.x - wx, p.z - wz) < 3) return false; } for (const f of feet) if (Math.hypot(f.x - wx, f.z - wz) < 1.6) return false; return true; };
      const spots = []; for (let x = -134; x >= -238; x -= 13) spots.push([x, -28.6], [x, 9.6]); for (let y = -22; y <= 4; y += 13) spots.push([-127.2, y], [-240, y]); spots.push([-200, -2], [-160, 2.5], [-205, -22], [-170, -21]);
      spots.forEach(([x, y]) => { if (!lampOK(x, y)) return; lamp(x, y, 4.2); plate(pool2, x, y, 0.03, 9, 9, { alpha: true, floor: true, add: true }); });
      // the station: warm strip lights under the roof edge and light spilling on the platform
      box(-160.6, -15.95, -135.4, -15.8, 5.22, 5.3, glow("#ffe2a8")); box(-160.6, -8.4, -135.4, -8.25, 5.22, 5.3, glow("#ffe2a8"));
      plate(pool2, -148, -14, 1.07, 24, 3.4, { alpha: true, floor: true, add: true }); plate(pool2, -148, -10.1, 1.07, 24, 2.6, { alpha: true, floor: true, add: true });
      plate(pool2, -125.5, -17.3, 0.03, 8, 8, { alpha: true, floor: true, add: true }); }
  }

  // ---------- pirate swing ship: a real pendulum, rows of riders facing the middle, mast, sail and a fish-bone flag ----------
  { const X = -84, Y = -15, AX = 12.2, ARM = 9.2;
    const pad = new T.Mesh(new T.BoxGeometry(17, 0.3, 8.2), lam("#3a3e48")); pad.position.set(WX(X), 0.15, WZ(Y)); G.add(pad);
    const piv = new T.Group(); piv.position.set(WX(X), AX, WZ(Y)); scene.add(piv); piv.userData.dyn = true;
    const hullS = new T.Shape(); hullS.moveTo(-7.2, 1.9); hullS.quadraticCurveTo(-6.4, 0.6, -5.0, 0.15); hullS.quadraticCurveTo(0, -0.55, 5.0, 0.15); hullS.quadraticCurveTo(6.4, 0.6, 7.2, 1.9); hullS.lineTo(6.6, 1.95); hullS.quadraticCurveTo(0, 0.95, -6.6, 1.95); hullS.lineTo(-7.2, 1.9);
    const hullG = new T.ExtrudeGeometry(hullS, { depth: 3.4, bevelEnabled: true, bevelThickness: 0.12, bevelSize: 0.1, bevelSegments: 2, curveSegments: 10 }); hullG.translate(0, 0, -1.7);
    const ship = new T.Group(); ship.position.y = -ARM - 0.4; piv.add(ship);
    const hullT = tex(512, 128, (g) => { g.fillStyle = "#5a2f1c"; g.fillRect(0, 0, 512, 128); for (let y = 0; y < 128; y += 16) { g.fillStyle = "#4a2414"; g.fillRect(0, y, 512, 3); } g.fillStyle = "#d6a84a"; g.fillRect(0, 96, 512, 10); g.fillStyle = "#1f1a18"; for (let x = 30; x < 512; x += 60) { g.beginPath(); g.arc(x, 70, 9, 0, Math.PI * 2); g.fill(); } });
    hullT.wrapS = T.RepeatWrapping; hullT.repeat.set(0.07, 0.5);
    const hull = new T.Mesh(hullG, new T.MeshLambertMaterial({ map: hullT, emissive: "#140804" })); ship.add(hull);
    const deck = new T.Mesh(new T.BoxGeometry(12.6, 0.12, 3.3), lam("#8a6a48")); deck.position.y = 1.0; ship.add(deck);
    // stepped rows: higher toward each end, everyone faces the middle
    const PS = [];
    [-5.2, -3.9, -2.6, 2.6, 3.9, 5.2].forEach((x, r) => { const hh = 1.0 + (Math.abs(x) - 2.6) * 0.32, face = x < 0 ? Math.PI / 2 : -Math.PI / 2;
      const bench = new T.Mesh(new T.BoxGeometry(0.55, hh - 0.6, 3.1), lam("#6a3e24")); bench.position.set(x, 0.6 + (hh - 0.6) / 2 + 0.4, 0); ship.add(bench);
      const back = new T.Mesh(new T.BoxGeometry(0.1, 0.7, 3.1), lam("#c8202c")); back.position.set(x + (x < 0 ? -0.3 : 0.3), hh + 0.75, 0); ship.add(back);
      const bar = new T.Mesh(new T.CylinderGeometry(0.04, 0.04, 3.0, 6), lam("#e6c25a", "#2a2000")); bar.rotation.x = Math.PI / 2; bar.position.set(x + (x < 0 ? 0.45 : -0.45), hh + 0.65, 0); ship.add(bar);
      [-1.1, -0.37, 0.37, 1.1].forEach((z, j) => { if (r === 5 && j === 1) { const st = new T.Object3D(); st.position.set(x, hh + 0.4 + 0.84, z); st.rotation.y = x < 0 ? -Math.PI / 2 : Math.PI / 2; ship.add(st); PS.push(st); return; } if ((r + j) % 4 === 3) return; const rd = rider(RC(r * 4 + j), 0.85, ship, x, hh + 0.4, z, face); if ((r + j) % 3 === 0) poseCheer(rd, r); }); });
    // mast, crow's nest, a sail and the flag
    const mast = new T.Mesh(new T.CylinderGeometry(0.12, 0.16, 6.0, 8), lam("#5a3a20")); mast.position.set(0, 4.0, 0); ship.add(mast);
    const nest = new T.Mesh(new T.CylinderGeometry(0.5, 0.4, 0.4, 10, 1, true), new T.MeshLambertMaterial({ color: "#5a3a20", side: T.DoubleSide })); nest.position.set(0, 6.0, 0); ship.add(nest);
    const sail = new T.Mesh(new T.PlaneGeometry(3.0, 2.6, 6, 4), new T.MeshLambertMaterial({ color: "#efe6cf", side: T.DoubleSide })); { const p = sail.geometry.attributes.position; for (let i = 0; i < p.count; i++) p.setZ(i, 0.35 * Math.cos(p.getX(i) / 3.0 * Math.PI)); sail.geometry.computeVertexNormals(); } sail.position.set(0, 3.9, 0); sail.rotation.y = Math.PI / 2; ship.add(sail);
    const yard = new T.Mesh(new T.CylinderGeometry(0.05, 0.05, 3.4, 6), lam("#5a3a20")); yard.rotation.x = Math.PI / 2; yard.position.set(0, 5.2, 0); ship.add(yard);
    const flg = new T.Mesh(new T.PlaneGeometry(1.1, 0.7), new T.MeshLambertMaterial({ side: T.DoubleSide, map: tex(128, 80, (g) => { g.fillStyle = "#14151a"; g.fillRect(0, 0, 128, 80); g.strokeStyle = "#f4f1e8"; g.lineWidth = 5; g.beginPath(); g.moveTo(22, 40); g.lineTo(96, 40); g.stroke(); for (let k = 0; k < 4; k++) { g.beginPath(); g.moveTo(36 + k * 14, 24); g.lineTo(36 + k * 14, 56); g.stroke(); } g.fillStyle = "#f4f1e8"; g.beginPath(); g.arc(104, 40, 12, 0, Math.PI * 2); g.fill(); g.beginPath(); g.moveTo(22, 40); g.lineTo(8, 26); g.lineTo(8, 54); g.fill(); g.fillStyle = "#14151a"; g.beginPath(); g.arc(107, 37, 3, 0, Math.PI * 2); g.fill(); }) }));
    flg.position.set(0.6, 6.7, 0); ship.add(flg);
    // the bow is a big fish head
    const head = new T.Mesh(new T.SphereGeometry(0.75, 14, 10), lam("#16a7b4", "#04121a")); head.scale.set(1.3, 0.8, 0.8); head.position.set(7.4, 2.15, 0); ship.add(head);
    [-1, 1].forEach((e) => { const ey = new T.Mesh(new T.SphereGeometry(0.16, 8, 6), glow("#ffffff")); ey.position.set(7.9, 2.35, e * 0.45); ship.add(ey); });
    // two arms from the axle to the hull on each side, and the axle housing
    [-1.55, 1.55].forEach((z) => [-1, 1].forEach((sx) => { const a = new T.Mesh(new T.CylinderGeometry(0.13, 0.13, 1, 8), lam("#d8d2c2")); const A = new T.Vector3(0, 0, z), B = new T.Vector3(sx * 3.2, -ARM + 1.1, z); a.position.copy(A).add(B).multiplyScalar(0.5); a.scale.y = A.distanceTo(B); a.quaternion.setFromUnitVectors(new T.Vector3(0, 1, 0), B.clone().sub(A).normalize()); piv.add(a); }));
    const ax = new T.Mesh(new T.CylinderGeometry(0.35, 0.35, 5.6, 12), lam("#8a8f98")); ax.rotation.x = Math.PI / 2; piv.add(ax);
    // A-frame towers either side, braced, on footings
    [-1, 1].forEach((sy) => { const top = [X, Y + sy * 2.6, AX + 0.3]; [-1, 1].forEach((sx) => { const bot = [X + sx * 6.2, Y + sy * 3.4, 0.3]; beam(bot, top, 0.3, "#c8202c"); box(bot[0] - 0.6, bot[1] - 0.6, bot[0] + 0.6, bot[1] + 0.6, 0, 0.35, lam("#9a968e")); });
      beam([X - 4.3, Y + sy * 3.15, 3.8], [X + 4.3, Y + sy * 3.15, 3.8], 0.14, "#c8202c"); });
    // boarding deck along the hull, rails, the name sign
    box(X - 6, Y - 1.95, X + 6, Y + 1.95, 0.3, 0.32, lam("#5a4636"));
    plate(textTex([["THE SALTY FIN", 110, "#ffffff", 800, 0.5, "#ffd84a"]], { w: 1024, h: 170, bg: "#5a2f1c", border: "#d6a84a", bw: 10 }), X, Y + 4.25, 1.75, 3.6, 0.6, { tone: true });
    cyl(X - 1.7, Y + 4.2, 0, 2.05, 0.06, 0.06, "#2b3138", 6); cyl(X + 1.7, Y + 4.2, 0, 2.05, 0.06, 0.06, "#2b3138", 6);
    for (let k = 0; k <= 16; k++) cyl(X - 8 + k, Y + 4.1, 0, 1.0, 0.04, 0.04, "#d6a84a", 6); box(X - 8, Y + 4.07, X + 8, Y + 4.13, 0.95, 1.02, lam("#d6a84a"));
    plight("#ffb070", 1.6, 22, X, Y + 5, 6);
    // the swing: small pushes build it up, it holds at about 75 degrees, then it settles back down
    const om = Math.sqrt(9.81 / (ARM + 0.6));
    FAIR.ship = { piv, seat: PS[0], frame: (t) => { const c = t % 50; let A = 0; if (c >= 10 && c < 46) { const k = c - 10; A = k < 14 ? k / 14 : k < 28 ? 1 : Math.max(0, 1 - (k - 28) / 8); } FAIR.ship.c = c; piv.rotation.z = A * 1.25 * Math.sin(om * (c - 10)); } };
  }

  // ---------- bumper cars: a covered rink you can drive in ----------
  { const X1 = -51, X2 = -37, Y1 = -22, Y2 = -9, cx = (X1 + X2) / 2, cy = (Y1 + Y2) / 2;
    const fl = tex(256, 256, (g) => { g.fillStyle = "#3a3e48"; g.fillRect(0, 0, 256, 256); g.strokeStyle = "#2b2f36"; g.lineWidth = 4; for (let k = 0; k <= 256; k += 64) { g.beginPath(); g.moveTo(k, 0); g.lineTo(k, 256); g.stroke(); g.beginPath(); g.moveTo(0, k); g.lineTo(256, k); g.stroke(); } for (let i = 0; i < 300; i++) { g.fillStyle = `rgba(255,255,255,${Math.random() * 0.06})`; g.fillRect(Math.random() * 256, Math.random() * 256, 3, 3); } }, [3.5, 3.25]);
    box(X1, Y1, X2, Y2, 0, 0.14, new T.MeshLambertMaterial({ map: fl }));
    // rubber bumper wall all round, yellow and black
    const bw = tex(128, 32, (g) => { for (let k = 0; k < 8; k++) { g.fillStyle = k % 2 ? "#14151a" : "#ffd84a"; g.fillRect(k * 16, 0, 16, 32); } }, [20, 1]); const bwm = new T.MeshLambertMaterial({ map: bw });
    box(X1, Y1, X2, Y1 + 0.35, 0.14, 0.7, bwm); box(X1, Y2 - 0.35, X2, Y2, 0.14, 0.7, bwm); box(X1, Y1, X1 + 0.35, Y2, 0.14, 0.7, bwm); box(X2 - 0.35, Y1, X2, Y2, 0.14, 0.7, bwm);
    // roof on posts, a ceiling grid that sparks, a neon sign facing the midway
    [[X1, Y1], [X2, Y1], [X1, Y2], [X2, Y2], [cx, Y1], [cx, Y2], [X1, cy], [X2, cy]].forEach(([x, y]) => cyl(x, y, 0, 4.6, 0.14, 0.14, "#2b3138", 8));
    const ceil = tex(256, 256, (g) => { g.fillStyle = "#1d1e24"; g.fillRect(0, 0, 256, 256); g.strokeStyle = "#5a5e68"; g.lineWidth = 3; for (let k = 0; k <= 256; k += 32) { g.beginPath(); g.moveTo(k, 0); g.lineTo(k, 256); g.stroke(); g.beginPath(); g.moveTo(0, k); g.lineTo(256, k); g.stroke(); } }, [3, 3]);
    box(X1 - 0.4, Y1 - 0.4, X2 + 0.4, Y2 + 0.4, 4.6, 4.75, new T.MeshLambertMaterial({ map: ceil, emissive: "#0a0a10" }));
    const rt = tex(256, 32, (g) => { for (let k = 0; k < 8; k++) { g.fillStyle = k % 2 ? "#f4f1e8" : "#9b4fd6"; g.fillRect(k * 32, 0, 32, 32); } }, [6, 1]);
    [[X1 - 0.5, Y2 - 0.1, X2 + 0.5, Y2 + 0.5], [X1 - 0.5, Y1 - 0.5, X2 + 0.5, Y1 + 0.1], [X1 - 0.5, Y1, X1 + 0.1, Y2], [X2 - 0.1, Y1, X2 + 0.5, Y2]].forEach(([a, b, c, d]) => box(a, b, c, d, 4.75, 5.5, new T.MeshLambertMaterial({ map: rt })));
    neon("BUMPER CARS", "#ff6fd8", cx, Y2 + 0.52, 6.2, 8, 1.2, { size: 170 }); box(cx - 4.2, Y2 + 0.4, cx + 4.2, Y2 + 0.48, 5.5, 6.9, lam("#14151a"));
    plight("#e0b0ff", 1.9, 20, cx, cy, 4.0);
    // the cars: round tubs with a fat rubber ring, a seat, a wheel, and a pole that sparks on the ceiling grid
    const CCOL = ["#ff4f6a", "#3fe0e8", "#ffd84a", "#4AC37A", "#9b7bff", "#ff8a4a", "#2a6fd6", "#ff6fa8"], cars = [];
    const spark = new T.MeshBasicMaterial({ color: "#bfe8ff", toneMapped: false });
    CCOL.forEach((col, k) => { const g = new T.Group(); scene.add(g); g.userData.dyn = true;
      const tub = new T.Mesh(new T.CylinderGeometry(0.85, 0.9, 0.42, 18), lam(col, "#120608")); tub.scale.z = 1.25; tub.position.y = 0.42; g.add(tub);
      const rub = new T.Mesh(new T.TorusGeometry(0.95, 0.15, 8, 24), lam("#1d1e24")); rub.rotation.x = Math.PI / 2; rub.scale.y = 1.25; rub.position.y = 0.3; g.add(rub);
      const bk = new T.Mesh(new T.BoxGeometry(1.1, 0.6, 0.2), lam(col, "#120608")); bk.position.set(0, 0.85, -0.75); g.add(bk);
      const cu = new T.Mesh(new T.BoxGeometry(0.8, 0.12, 0.6), lam("#1d1e24")); cu.position.set(0, 0.66, -0.35); g.add(cu);
      const sw = new T.Mesh(new T.TorusGeometry(0.17, 0.03, 6, 14), lam("#1d1e24")); sw.position.set(0, 0.95, 0.32); sw.rotation.x = -0.9; g.add(sw);
      const pole = new T.Mesh(new T.CylinderGeometry(0.025, 0.025, 3.6, 5), lam("#8a8f98")); pole.position.set(0, 2.7, -0.95); g.add(pole);
      const sp = new T.Mesh(new T.SphereGeometry(0.08, 6, 5), spark); sp.position.set(0, 4.5, -0.95); g.add(sp);
      const num = plate(textTex([[String(k + 1), 180, "#ffffff", 800, 0.5]], { w: 256, h: 256, bg: col }), 0, 0, 0, 0.35, 0.35, { g }); num.position.set(0, 0.55, 1.12);
      let seat = null; if (k === 0) { seat = new T.Object3D(); seat.position.set(0, 1.45, -0.3); seat.rotation.y = Math.PI; g.add(seat); } else rider(col === "#ffd84a" ? RC(k) : RC(k + 3), 0.8, g, 0, 0.72, -0.3, 0);
      const c = { g, x: cx - 5 + (k % 4) * 3.2, y: cy - 3 + Math.floor(k / 4) * 5, h: k * 1.7, v: 0, vx: 0, vy: 0, seat, wan: k, me: k === 0, sp }; if (k === 0) { c.x = cx - 4.5; c.y = Y2 - 1.6; c.h = Math.PI; c.parked = true; } cars.push(c); });
    const RIN = { x1: X1 + 1.25, x2: X2 - 1.25, y1: Y1 + 1.4, y2: Y2 - 1.4 };
    // NPC drivers aim for a spot in the rink and steer to it smoothly; walls and other cars push them back softly.
    // After a bump they pick a new spot; if one gets stuck it backs up and turns away. No sudden spins.
    let sd = 3; const rnd = () => { sd = (sd * 16807) % 2147483647; return (sd - 1) / 2147483646; };
    const newTarget = (c) => { c.tx = RIN.x1 + 0.8 + rnd() * (RIN.x2 - RIN.x1 - 1.6); c.ty = RIN.y1 + 0.8 + rnd() * (RIN.y2 - RIN.y1 - 1.6); c.tt = 3 + rnd() * 3; };
    cars.forEach((c) => { newTarget(c); c.stuck = 0; c.back = 0; c.tilt = 0; });
    const wrap = (a) => { while (a > Math.PI) a -= Math.PI * 2; while (a < -Math.PI) a += Math.PI * 2; return a; };
    FAIR.bump = { cars, frame: (t, dt, drive) => {
      if (!dt) { cars.forEach((c) => { c.g.position.set(WX(c.x), 0, WZ(c.y)); c.g.rotation.y = c.h; }); return; }
      cars.forEach((c) => {
        if (c.me) { if (drive) { const f = (drive.f ? 1 : 0) - (drive.b ? 1 : 0), st = (drive.r ? 1 : 0) - (drive.l ? 1 : 0); c.h -= st * 2.0 * dt; c.v += f * 4.0 * dt; } c.v *= Math.pow(0.35, dt); if (c.parked && !drive) c.v = 0; }
        else {
          c.tt -= dt; if (c.tt < 0 || Math.hypot(c.tx - c.x, c.ty - c.y) < 1.2) newTarget(c);
          if (c.back > 0) { c.back -= dt; c.v += (-1.2 - c.v) * Math.min(1, dt * 3); c.h = wrap(c.h + 1.2 * dt); }
          else { const want = Math.atan2(c.tx - c.x, c.ty - c.y), d = wrap(want - c.h); c.h = wrap(c.h + Math.max(-1.5 * dt, Math.min(1.5 * dt, d))); c.v += (2.3 * (1 - Math.min(0.6, Math.abs(d) / 2)) - c.v) * Math.min(1, dt * 1.5); }
          const sp = Math.hypot(c.vx, c.vy); c.stuck = sp < 0.35 && c.back <= 0 ? c.stuck + dt : 0; if (c.stuck > 1.2) { c.back = 0.9; c.stuck = 0; newTarget(c); } }
        c.v = Math.max(-1.5, Math.min(4.0, c.v)); const fx = Math.sin(c.h), fy = Math.cos(c.h), k = Math.min(1, dt * 2.5);
        c.vx += (fx * c.v - c.vx) * k; c.vy += (fy * c.v - c.vy) * k; c.x += c.vx * dt; c.y += c.vy * dt;
        // soft walls: stop going into the wall, keep sliding along it
        const hit = (n) => { c.bump = t; c.tilt = Math.min(0.08, c.tilt + 0.05); if (!c.me) newTarget(c); };
        if (c.x < RIN.x1) { c.x = RIN.x1; if (c.vx < 0) { c.vx *= -0.35; hit(); } } if (c.x > RIN.x2) { c.x = RIN.x2; if (c.vx > 0) { c.vx *= -0.35; hit(); } }
        if (c.y < RIN.y1) { c.y = RIN.y1; if (c.vy < 0) { c.vy *= -0.35; hit(); } } if (c.y > RIN.y2) { c.y = RIN.y2; if (c.vy > 0) { c.vy *= -0.35; hit(); } } });
      // car against car: separate gently and trade speed along the hit, only when they're moving together
      for (let i = 0; i < cars.length; i++) for (let j = i + 1; j < cars.length; j++) { const a = cars[i], b = cars[j], dx = b.x - a.x, dy = b.y - a.y, d = Math.hypot(dx, dy); if (d > 2.05 || d < 1e-4) continue; const nx = dx / d, ny = dy / d, o = (2.05 - d) * 0.5;
        const wa = a.parked ? 0 : 1, wb = b.parked ? 0 : 1, ws = wa + wb || 1; a.x -= nx * o * 2 * wa / ws; a.y -= ny * o * 2 * wa / ws; b.x += nx * o * 2 * wb / ws; b.y += ny * o * 2 * wb / ws;
        const va = a.vx * nx + a.vy * ny, vb = b.vx * nx + b.vy * ny; if (va - vb > 0.05) { const imp = (va - vb) * 0.85; if (wa) { a.vx -= nx * imp * wa / ws * 2; a.vy -= ny * imp * wa / ws * 2; a.v *= 0.6; } if (wb) { b.vx += nx * imp * wb / ws * 2; b.vy += ny * imp * wb / ws * 2; b.v *= 0.6; }
          a.bump = b.bump = t; a.tilt = b.tilt = 0.08; if (!a.me) newTarget(a); if (!b.me) newTarget(b); } }
      cars.forEach((c) => { c.tilt *= Math.pow(0.02, dt); c.g.position.set(WX(c.x), 0, WZ(c.y)); c.g.rotation.set(c.tilt * Math.sin((t - (c.bump || 0)) * 18), c.h, 0); c.sp.visible = (Math.floor(t * 12 + c.g.id) % 5) !== 0; });
    } };
    FAIR.bump.frame(0, 0, null);
  }

  // ---------- ride gates: a green ENTRANCE and a red EXIT for every ride ----------
  // [map x, map y, facing (radians, 0 = faces the sea side), kind]
  function rideGate(x, y, ry, kind) { const g = new T.Group(); g.position.set(WX(x), 0, WZ(y)); g.rotation.y = ry; G.add(g); const col = kind === "in" ? "#1f8f6e" : "#c8202c";
    [-0.75, 0.75].forEach((o) => { const p = new T.Mesh(new T.CylinderGeometry(0.07, 0.07, 2.6, 8), lam("#2b3138")); p.position.set(o, 1.3, 0); g.add(p); const k = new T.Mesh(new T.SphereGeometry(0.1, 8, 6), lam("#e6c25a", "#2a2000")); k.position.set(o, 2.65, 0); g.add(k); });
    const sg = new T.Mesh(new T.PlaneGeometry(1.7, 0.42), new T.MeshBasicMaterial({ map: textTex([[kind === "in" ? "ENTRANCE" : "EXIT", 150, "#ffffff", 800, 0.5]], { w: 1024, h: 254, bg: col }), toneMapped: false, side: T.DoubleSide })); sg.position.set(0, 2.3, 0); g.add(sg);
    const arrow = new T.Mesh(new T.ConeGeometry(0.12, 0.3, 3), glow(kind === "in" ? "#7dffb8" : "#ff8a8a")); arrow.rotation.x = kind === "in" ? -Math.PI / 2 : Math.PI / 2; arrow.position.set(0, 1.95, 0.05); g.add(arrow);
    // a turnstile at the entrance, a swing gate at the exit
    if (kind === "in") { const ts = new T.Mesh(new T.CylinderGeometry(0.12, 0.12, 0.9, 8), lam("#8a8f98")); ts.position.set(-0.45, 0.45, 0); g.add(ts); for (let k = 0; k < 3; k++) { const a = new T.Mesh(new T.CylinderGeometry(0.025, 0.025, 0.55, 5), lam("#c9ced6")); const an = k / 3 * Math.PI * 2; a.rotation.z = Math.PI / 2; a.rotation.y = an; a.position.set(-0.45 + Math.cos(an) * 0.27, 0.85, -Math.sin(an) * 0.27); g.add(a); } }
    else { const gt = new T.Mesh(new T.BoxGeometry(1.3, 0.05, 0.05), lam("#c9ced6")); gt.position.set(0.05, 0.9, 0); g.add(gt); const gt2 = gt.clone(); gt2.position.y = 0.45; g.add(gt2); }
    // short rails either side, to make a little lane
    [-0.75, 0.75].forEach((o) => { const r = new T.Mesh(new T.BoxGeometry(0.05, 0.05, 1.6), lam("#c9ced6")); r.position.set(o, 0.95, 0.8); g.add(r); const p = new T.Mesh(new T.CylinderGeometry(0.035, 0.035, 0.95, 6), lam("#2b3138")); p.position.set(o, 0.475, 1.6); g.add(p); });
    return g; }
  // where each ride's gates are: the entrance (where you press E) and the exit (where you come out after)
  const RIDE_GATES = {
    drop: { in: [-12.6, -10.5, 0], out: [-7.4, -10.5, 0] },
    carousel: { in: [-31.0, 0.6, 0], out: [-25.0, 0.6, 0] },
    bump: { in: [-47.0, -8.3, 0], out: [-41.0, -8.3, 0] },
    ferris: { in: [-61.6, -4.6, 0], out: [-54.4, -5.8, 0] },
    ship: { in: [-88.0, -10.3, 0], out: [-80.0, -10.3, 0] },
    swing: { in: [-109.0, -4.2, 0], out: [-103.0, -4.2, 0] },
    coaster: { in: [-126.4, -15.9, Math.PI / 2], out: [-126.4, -18.7, Math.PI / 2] } };
  Object.values(RIDE_GATES).forEach((r) => { rideGate(r.in[0], r.in[1], r.in[2], "in"); rideGate(r.out[0], r.out[1], r.out[2], "out"); });

  // ---------- people walking the midway, eating and carrying prizes ----------
  for (let k = 0; k < 14; k++) { const y = 3.4 + (k % 5) * 0.95; npc({ col: NPC_COLS[(k * 3) % 10], path: [[-3, y], [k % 2 ? -118 : -88, y]], sp: 0.7 + (k % 4) * 0.15, start: k / 14, s: k % 4 === 3 ? 0.75 : 1, item: ["balloon", null, "icecream", null, "pretzel", null][k % 6], bcol: ["#ff6fa8", "#ffd84a", "#3fe0e8"][k % 3], hat: k % 5 === 2 ? "#c8202c" : null }); }
  [[-14, 8.6, "Three rings, one bottle!", "So close!"], [-42, 8.6, "I got the gold duck!", null], [-76, 8.6, "Nothing but net", "Again!"], [-44, 1.8, "Pink or blue?", "Both!"]].forEach(([x, y, a, b], i) => { npc({ col: RC(i + 11), x: x - 0.5, y, yaw: y > 5 ? 0 : Math.PI, say: b ? [a, b] : [a], sayEvery: 9 + i, sayOff: i * 2 }); npc({ col: RC(i + 13), x: x + 0.6, y: y + (y > 5 ? -0.3 : 0.3), yaw: y > 5 ? 0 : Math.PI, s: 0.75 }); });
  // a balloon seller with a big bunch of balloons
  { const x = -34, y = 4.2; const sel = npc({ col: NPC_COLS[7], x, y, yaw: Math.PI / 2, hat: "#2a6fd6", bunch: 1 }); const L = sel.g.userData.limbs;
    // the bunch is tied to the seller's raised left hand: strings gather in the fist, balloons float above in a cluster
    L.arms[1].rotation.x = -2.5; const hd = new T.Group(); hd.position.set(0, -0.5, 0); hd.rotation.x = 2.5; L.arms[1].add(hd); sel.bunch = hd;
    const fist = new T.Mesh(new T.SphereGeometry(0.06, 8, 6), lam("#dddddd")); hd.add(fist);
    for (let k = 0; k < 9; k++) { const a = k * 2.4, r = k ? 0.22 + (k % 3) * 0.1 : 0, h = 1.05 + (k % 3) * 0.3 + (k ? 0 : 0.45), px = Math.cos(a) * r, pz = Math.sin(a) * r; const b = new T.Mesh(new T.SphereGeometry(0.2, 12, 10), lam(["#ff6fa8", "#3fe0e8", "#ffd84a", "#9b7bff", "#4AC37A", "#ff8a4a"][k % 6], "#200a14")); b.scale.y = 1.15; b.position.set(px, h, pz); hd.add(b);
      const kn = new T.Mesh(new T.ConeGeometry(0.035, 0.05, 6), b.material); kn.position.set(px, h - 0.25, pz); hd.add(kn);
      const s = new T.Mesh(new T.CylinderGeometry(0.004, 0.004, 1, 3), lam("#dddddd")); const A = new T.Vector3(0, 0, 0), B = new T.Vector3(px, h - 0.27, pz); s.position.copy(A).add(B).multiplyScalar(0.5); s.scale.y = A.distanceTo(B); s.quaternion.setFromUnitVectors(new T.Vector3(0, 1, 0), B.clone().sub(A).normalize()); hd.add(s); } }

  function fair2Frame(t, dt) {
    if (FAIR.carSpin) { const c = t % 70, sp = c < 58 ? 1 : c < 61 ? 1 - (c - 58) / 3 : c < 67 ? 0 : (c - 67) / 3; FAIR.carA = (FAIR.carA || 0) + sp * 0.32 * Math.min(dt, 0.1); FAIR.carSpin.rotation.y = FAIR.carA; FAIR.horses.forEach(({ h, k }) => (h.position.y = 1.4 + Math.sin(t * 1.6 + k * 1.3) * 0.3)); }
    if (FAIR.fwRot) { const th = t * 0.06; FAIR.fwTh = th; FAIR.fwRot.rotation.z = th; FAIR.gond.forEach((g) => { const a = g.a + th; g.g.position.set(Math.cos(a) * g.R, Math.sin(a) * g.R, 0); g.g.rotation.z = Math.sin(t * 0.8 + g.a * 3) * 0.04; });
      const B = FAIR.fwBulbs; if (Math.floor(t * 3) !== B.k) { B.k = Math.floor(t * 3); const c = new T.Color(); for (let i = 0; i < B.n; i++) { c.setHSL(((i % B.ring) / B.ring + t * 0.05) % 1, 0.85, 0.65); B.im.setColorAt(i, c); } B.im.instanceColor.needsUpdate = true; } }
    if (FAIR.swing) { const c = t % 30, sp = c < 5 ? c / 5 : c < 21 ? 1 : c < 26 ? 1 - (c - 21) / 5 : 0; FAIR.swingA = (FAIR.swingA || 0) + sp * 1.25 * dt; FAIR.swing.crown.rotation.y = FAIR.swingA; FAIR.swings.forEach((p) => (p.rotation.z = sp * 0.55)); }
    if (FAIR.drop) { const c = t % 16, h = c < 7 ? 1.4 + c / 7 * 23 : c < 10 ? 24.4 : c < 10.9 ? 24.4 - Math.pow((c - 10) / 0.9, 2) * 23 : 1.4; FAIR.drop.car.position.y = h; FAIR.drop.strips.forEach((s, k) => s.material.color.setHSL((t * 0.15 + k * 0.25) % 1, 0.9, 0.6)); }
    if (FAIR.tunnel && Math.floor(t * 8) !== FAIR.tunnel.k) { const U = FAIR.tunnel, c = new T.Color(); U.k = Math.floor(t * 8); for (let i = 0; i < U.n; i++) { c.setHSL((((i >> 1) - U.k) % 12 + 12) % 12 < 2 ? 0.92 : 0.5, 0.9, (((i >> 1) - U.k) % 12 + 12) % 12 < 2 ? 0.7 : 0.45); U.strip.setColorAt(i, c); } U.strip.instanceColor.needsUpdate = true; }
    if (FAIR.coaster) FAIR.coaster.frame(dt, t); if (FAIR.ship) FAIR.ship.frame(t); if (FAIR.bump) FAIR.bump.frame(t, dt, FAIR.drive);
    if (FAIR.ducks) FAIR.ducks.forEach(([b, h, k]) => { const x = -1.2 + ((k * 0.4 + t * 0.25) % 2.8); b.position.x = x; h.position.x = x + 0.06; });
    if (FAIR.floss) FAIR.floss.rotation.y = t * 4;
    if (FAIR.bulbs && Math.floor(t * 2) !== FAIR.bk) { FAIR.bk = Math.floor(t * 2); const c = new T.Color(), cols = ["#ffd27a", "#ff8fb1", "#7ee8ff", "#b6ff8a"]; for (let i = 0; i < FAIR.bulbs.count; i++) { c.set(cols[(i + FAIR.bk) % 4]); FAIR.bulbs.setColorAt(i, c); } FAIR.bulbs.instanceColor.needsUpdate = true; }
  }
  // ================= round 7: Salt & Swirl and the Tidepool Arcade, dressed up =================
  const SHOPS = {};
  { // ---- Salt & Swirl ----
    // sprinkles all over the upper front, candy stripes on the counter
    plate(tex(512, 128, (g) => { g.fillStyle = "#f3c6d6"; g.fillRect(0, 0, 512, 128); const C = ["#ff6fa8", "#3fe0e8", "#ffd84a", "#9b7bff", "#7cdf8a", "#ffffff"]; for (let k = 0; k < 700; k++) { g.save(); g.translate(Math.random() * 512, Math.random() * 128); g.rotate(Math.random() * 3.14); g.fillStyle = C[k % 6]; g.fillRect(-3, -1, 6, 2); g.restore(); } }), 41.25, 0.012, 4.9, 9.5, 2.3);
    plate(tex(512, 64, (g) => { for (let k = 0; k < 16; k++) { g.fillStyle = k % 2 ? "#ffffff" : "#ff8fb1"; g.fillRect(k * 32, 0, 32, 64); } }), 41.25, 0.56, 0.5, 7.5, 0.88);
    // glass display on the counter: tubs of ice cream, a cone stack, a tip jar, a bell
    const FL = ["#ff9ec0", "#fff4e0", "#7a4a2a", "#a8e6cf", "#ffd84a", "#c5a3ff", "#ff6a5a", "#f4e2b8", "#6ad1ff", "#9be36a", "#ffb36b", "#e8e0ff"];
    FL.forEach((c, i) => { const x = 37.95 + i * 0.58; cyl(x, 0.3, 1.05, 1.2, 0.2, 0.2, "#e6e6ea", 12); const sc = new T.Mesh(new T.SphereGeometry(0.19, 12, 8, 0, Math.PI * 2, 0, Math.PI / 2), lam(c, "#1a1010")); sc.scale.y = 0.6; sc.position.set(WX(x), 1.2, WZ(0.3)); G.add(sc); });
    const gl = new T.Mesh(new T.BoxGeometry(7.4, 0.42, 0.5), new T.MeshLambertMaterial({ color: "#dff6ff", transparent: true, opacity: 0.22, depthWrite: false })); gl.position.set(WX(41.25), 1.26, WZ(0.32)); G.add(gl);
    box(37.55, 0.06, 44.95, 0.58, 1.46, 1.49, lam("#f4f1e8"));
    for (let k = 0; k < 6; k++) { const c = new T.Mesh(new T.ConeGeometry(0.07, 0.2, 10, 1, true), new T.MeshLambertMaterial({ color: "#d9a05a", side: T.DoubleSide })); c.rotation.x = Math.PI; c.position.set(WX(45.25), 1.6 + k * 0.05, WZ(0.3)); G.add(c); }
    cyl(45.25, 0.3, 1.49, 1.52, 0.1, 0.1, "#f4f1e8", 10);
    // a giant cone hanging from a bracket on the west side, a blade sign on the east corner
    beam([37.0, 0.0, 4.35], [37.0, 1.5, 4.35], 0.04, "#2b3138"); beam([37.0, 0.0, 3.85], [37.0, 0.9, 4.35], 0.03, "#2b3138");
    beam([37.0, 1.35, 4.35], [37.0, 1.35, 4.15], 0.012, "#cfd6df");
    { const cn = new T.Mesh(new T.ConeGeometry(0.28, 0.75, 14), lam("#d9a05a", "#2a1608")); cn.rotation.x = Math.PI; cn.position.set(WX(37.0), 3.15, WZ(1.35)); G.add(cn);
      [["#ff9ec0", 3.6], ["#a8e6cf", 3.88]].forEach(([c, z]) => { const s = new T.Mesh(new T.SphereGeometry(0.27, 14, 10), lam(c, "#1a1010")); s.position.set(WX(37.0), z, WZ(1.35)); G.add(s); });
      const ch = new T.Mesh(new T.SphereGeometry(0.07, 8, 6), glow("#ff2a4a")); ch.position.set(WX(37.0), 4.18, WZ(1.35)); G.add(ch); }
    { const bx = 46.08; box(bx - 0.05, 0.0, bx + 0.05, 1.55, 3.7, 6.0, lam("#2a1a28")); const t = textTex([["ICE", 150, "#ffffff", 800, 0.3, "#ff6fa8"], ["CREAM", 120, "#ffffff", 800, 0.68, "#ff6fa8"]], { w: 512, h: 768, bg: "#2a1a28" });
      plate(t, bx + 0.06, 0.8, 4.85, 1.4, 2.15, { ry: Math.PI / 2 }); plate(t, bx - 0.06, 0.8, 4.85, 1.4, 2.15, { ry: -Math.PI / 2 }); }
    // bunting across the front, under the name
    { const pts = []; for (let k = 0; k <= 22; k++) { const t = k / 22; pts.push([36.8 + t * 8.9, 4.25 - Math.sin(t * Math.PI) * 0.22]); }
      const wire = []; for (let k = 1; k < pts.length; k++) wire.push(new T.Vector3(WX(pts[k - 1][0]), pts[k - 1][1], WZ(0.32)), new T.Vector3(WX(pts[k][0]), pts[k][1], WZ(0.32))); G.add(wireMesh(wire, 0.012, "#f4f1e8"));
      const tri = new T.Shape(); tri.moveTo(-0.17, 0); tri.lineTo(0.17, 0); tri.lineTo(0, -0.3); tri.lineTo(-0.17, 0); const tg = new T.ShapeGeometry(tri);
      pts.slice(0, -1).forEach(([x, z], k) => { const m = new T.Mesh(tg, new T.MeshLambertMaterial({ color: ["#ff6fa8", "#ffffff", "#a8e6cf", "#ffd84a"][k % 4], side: T.DoubleSide })); m.position.set(WX(x + 0.2), z, WZ(0.32)); G.add(m); }); }
    // two bistro tables with pink umbrellas, someone eating a sundae at each
    [[38.0, 4.4], [44.5, 4.4]].forEach(([x, y], i) => {
      cyl(x, y, 0, 0.04, 0.26, 0.26, "#2b3138", 12); cyl(x, y, 0.04, 0.74, 0.04, 0.04, "#2b3138", 8); cyl(x, y, 0.74, 0.78, 0.45, 0.45, "#f4f1e8", 20);
      cyl(x, y, 0.78, 2.35, 0.025, 0.025, "#f4f1e8", 6);
      const um = new T.Mesh(new T.ConeGeometry(1.25, 0.45, 16, 1, true), new T.MeshLambertMaterial({ side: T.DoubleSide, map: tex(256, 32, (g) => { for (let k = 0; k < 16; k++) { g.fillStyle = k % 2 ? "#ffffff" : "#ff8fb1"; g.fillRect(k * 16, 0, 16, 32); } }) })); um.position.set(WX(x), 2.3, WZ(y)); G.add(um);
      [[-0.72, Math.PI / 2], [0.72, -Math.PI / 2]].forEach(([o, yaw], j) => { const cx = x + o; cyl(cx, y, 0, 0.45, 0.03, 0.03, "#2b3138", 6); cyl(cx, y, 0.45, 0.5, 0.22, 0.22, "#ff8fb1", 14); [-0.17, 0.17].forEach((q) => box(cx + (o > 0 ? 0.2 : -0.23), y + q - 0.02, cx + (o > 0 ? 0.23 : -0.2), y + q + 0.02, 0.5, 1.0, lam("#f4f1e8"))); box(cx + (o > 0 ? 0.2 : -0.23), y - 0.19, cx + (o > 0 ? 0.23 : -0.2), y + 0.19, 0.82, 0.98, lam("#ff8fb1"));
        if (j === 0) npc({ col: NPC_COLS[(i * 4 + 2) % 10], x: cx, y, sit: true, z: 0.42, yaw: yaw, say: i ? ["Best sundae ever", "Brain freeze!"] : ["Want a bite?", "Mmm, mango"], sayEvery: 11, sayOff: i * 4 }); });
      const gls = new T.Mesh(new T.CylinderGeometry(0.1, 0.05, 0.2, 10), new T.MeshLambertMaterial({ color: "#dff6ff", transparent: true, opacity: 0.5 })); gls.position.set(WX(x + 0.1), 0.88, WZ(y)); G.add(gls);
      [["#ff9ec0", 0.0], ["#fff4e0", 0.06]].forEach(([c, o]) => { const s = new T.Mesh(new T.SphereGeometry(0.08, 10, 8), lam(c)); s.position.set(WX(x + 0.1 + o), 1.0, WZ(y)); G.add(s); });
      const ch = new T.Mesh(new T.SphereGeometry(0.03, 6, 5), lam("#ff2a4a")); ch.position.set(WX(x + 0.13), 1.09, WZ(y)); G.add(ch);
      SOL.push([x - 1.0, y - 0.5, x + 1.0, y + 0.5]); NPC_OBST.push([x, y, 1.1]); });
  }

  { // ---- Tidepool Arcade ----
    // a checkerboard mat out front
    plate(tex(256, 64, (g) => { for (let y = 0; y < 4; y++) for (let x = 0; x < 16; x++) { g.fillStyle = (x + y) % 2 ? "#14151a" : "#e8e4f0"; g.fillRect(x * 16, y * 16, 16, 16); } }), 118.5, 0.9, 0.02, 8.4, 1.3, { floor: true, tone: true });
    // four arcade cabinets under the awning, each with its own game on the screen
    const games = [["REEF RACER", "#3fe0e8", "#1f3a6b"], ["STAR BLASTER", "#ff5bd0", "#3a1f6b"], ["CORAL QUEST", "#ffd84a", "#6b1f4a"], ["DEEP DIVE", "#7cff7a", "#173a3a"]];
    const screenTex = (k) => tex(128, 112, (g) => { g.fillStyle = ["#123a6a", "#1a0a3a", "#3a1030", "#0a3a4a"][k]; g.fillRect(0, 0, 128, 112); const C = games[k][1];
      if (k === 0) { g.fillStyle = "#3a4a6a"; g.beginPath(); g.moveTo(54, 10); g.lineTo(74, 10); g.lineTo(124, 112); g.lineTo(4, 112); g.fill(); g.fillStyle = "#ffffff"; for (let y = 16; y < 112; y += 18) g.fillRect(62, y, 4, 9); g.fillStyle = C; g.fillRect(52, 84, 24, 14); g.fillStyle = "#ff5b5b"; g.fillRect(70, 40, 12, 8); }
      if (k === 1) { g.fillStyle = "#ffffff"; for (let i = 0; i < 30; i++) g.fillRect(Math.random() * 128, Math.random() * 112, 2, 2); g.fillStyle = C; g.beginPath(); g.moveTo(64, 82); g.lineTo(74, 100); g.lineTo(54, 100); g.fill(); g.fillStyle = "#ffd84a"; for (let i = 0; i < 6; i++) g.fillRect(16 + i * 18, 22 + (i % 2) * 10, 12, 8); g.fillStyle = "#ffffff"; g.fillRect(63, 56, 2, 14); }
      if (k === 2) { g.fillStyle = "#2a8f6e"; for (let i = 0; i < 4; i++) g.fillRect(0, 28 + i * 22, 128, 4); g.fillStyle = "#ff8a4a"; for (let i = 0; i < 5; i++) g.fillRect(14 + i * 24, 18 + i * 3, 10, 10); g.fillStyle = C; g.fillRect(20, 96, 10, 10); g.fillStyle = "#ff6fa8"; g.fillRect(100, 10, 14, 12); }
      if (k === 3) { const gr = g.createLinearGradient(0, 0, 0, 112); gr.addColorStop(0, "#0a3a5a"); gr.addColorStop(1, "#020a18"); g.fillStyle = gr; g.fillRect(0, 0, 128, 112); g.fillStyle = C; g.beginPath(); g.ellipse(60, 56, 16, 8, 0, 0, 7); g.fill(); g.fillStyle = "#ffffff"; for (let i = 0; i < 8; i++) { g.beginPath(); g.arc(80 + i * 4, 50 - i * 6, 2, 0, 7); g.fill(); } g.fillStyle = "#ff6fa8"; g.fillRect(20, 90, 8, 8); g.fillRect(100, 80, 8, 8); }
      g.fillStyle = "#ffffff"; g.font = `700 10px ${FONT}`; g.fillText("SCORE 0" + (31250 + k * 7711), 6, 12); });
    SHOPS.scr = [];
    [115.35, 116.45, 120.55, 121.65].forEach((x, k) => { const c = new T.Group(); c.position.set(WX(x), 0, WZ(0.68)); /* moved inside the arcade */ const [nm, ac, bg] = games[k];
      const side = lam(bg), blk = lam("#111219");
      const body = new T.Mesh(new T.BoxGeometry(0.86, 1.95, 0.72), blk); body.position.y = 0.975; c.add(body);
      [-0.44, 0.44].forEach((sx) => { const sp = new T.Mesh(new T.BoxGeometry(0.03, 1.95, 0.74), side); sp.position.set(sx, 0.975, 0); c.add(sp); const st = new T.Mesh(new T.BoxGeometry(0.035, 0.08, 0.76), glow(ac)); st.position.set(sx, 1.5, 0); c.add(st); });
      const scr = new T.Mesh(new T.PlaneGeometry(0.66, 0.56), new T.MeshBasicMaterial({ map: screenTex(k), toneMapped: false })); scr.position.set(0, 1.42, 0.33); scr.rotation.x = -0.18; c.add(scr); SHOPS.scr.push(scr);
      const mq = new T.Mesh(new T.PlaneGeometry(0.8, 0.22), new T.MeshBasicMaterial({ map: textTex([[nm, 70, "#ffffff", 800, 0.55, ac]], { w: 512, h: 140, bg: bg }), toneMapped: false })); mq.position.set(0, 1.83, 0.37); c.add(mq);
      const panel = new T.Mesh(new T.BoxGeometry(0.86, 0.1, 0.32), lam(bg)); panel.position.set(0, 1.0, 0.5); panel.rotation.x = 0.25; c.add(panel);
      const stick = new T.Mesh(new T.CylinderGeometry(0.015, 0.015, 0.12, 6), blk); stick.position.set(-0.2, 1.1, 0.5); c.add(stick); const ball = new T.Mesh(new T.SphereGeometry(0.04, 8, 6), lam("#e83a3a")); ball.position.set(-0.2, 1.17, 0.5); c.add(ball);
      ["#ff3b6b", "#3fe0e8", "#ffd84a"].forEach((bc, j) => { const b = new T.Mesh(new T.CylinderGeometry(0.03, 0.03, 0.03, 10), glow(bc)); b.position.set(0.04 + j * 0.11, 1.07, 0.5 - j * 0.0); b.rotation.x = 0.25; c.add(b); });
      [-0.1, 0.1].forEach((ox) => { const cs = new T.Mesh(new T.PlaneGeometry(0.07, 0.1), glow("#ff4040")); cs.position.set(ox, 0.55, 0.362); c.add(cs); });
    });
    // the claw machine in the middle, with a moving claw over a pile of plush
    { const x = 118.5, c = new T.Group(); c.position.set(WX(x), 0, WZ(0.75)); /* moved inside the arcade */
      const base = new T.Mesh(new T.BoxGeometry(1.2, 0.9, 1.0), lam("#ff5bd0", "#2a0a20")); base.position.y = 0.45; c.add(base);
      const glass = new T.Mesh(new T.BoxGeometry(1.16, 1.05, 0.96), new T.MeshLambertMaterial({ color: "#dff6ff", transparent: true, opacity: 0.18, depthWrite: false })); glass.position.y = 1.43; c.add(glass);
      [[-0.58, -0.48], [0.58, -0.48], [-0.58, 0.48], [0.58, 0.48]].forEach(([a, b]) => { const p = new T.Mesh(new T.BoxGeometry(0.05, 1.05, 0.05), glow("#ffe6a0")); p.position.set(a, 1.43, b); c.add(p); });
      const top = new T.Mesh(new T.BoxGeometry(1.24, 0.32, 1.04), lam("#ff5bd0", "#2a0a20")); top.position.y = 2.11; c.add(top);
      const mq = new T.Mesh(new T.PlaneGeometry(1.1, 0.26), new T.MeshBasicMaterial({ map: textTex([["GRAB A FISH", 74, "#ffffff", 800, 0.55, "#3fe0e8"]], { w: 512, h: 120, bg: "#2a0a20" }), toneMapped: false })); mq.position.set(0, 2.11, 0.53); c.add(mq);
      const PC = ["#ff6fa8", "#3fe0e8", "#ffd84a", "#9b7bff", "#4AC37A", "#ff8a4a"];
      for (let k = 0; k < 22; k++) { const p = new T.Mesh(new T.SphereGeometry(0.11, 8, 6), lam(PC[k % 6])); p.scale.set(1.3, 0.8, 0.8); p.position.set(-0.45 + (k % 6) * 0.18, 0.99 + Math.floor(k / 6) * 0.08 * (1 - Math.abs((k % 6) - 2.5) / 3), -0.32 + (Math.floor(k / 6) % 4) * 0.2); p.rotation.y = k; c.add(p); }
      const chute = new T.Mesh(new T.BoxGeometry(0.3, 0.02, 0.3), lam("#111219")); chute.position.set(0.4, 0.95, 0.32); c.add(chute);
      const claw = new T.Group(); c.add(claw); const cord = new T.Mesh(new T.CylinderGeometry(0.008, 0.008, 0.5, 4), lam("#cfd6df")); cord.position.y = 0.25; claw.add(cord);
      const hd = new T.Mesh(new T.CylinderGeometry(0.06, 0.06, 0.06, 10), lam("#cfd6df")); claw.add(hd); for (let k = 0; k < 3; k++) { const f = new T.Mesh(new T.BoxGeometry(0.02, 0.16, 0.02), lam("#cfd6df")); const a = k / 3 * Math.PI * 2; f.position.set(Math.cos(a) * 0.05, -0.08, Math.sin(a) * 0.05); f.rotation.set(Math.sin(a) * 0.4, 0, -Math.cos(a) * 0.4); claw.add(f); }
      const pad = new T.Mesh(new T.BoxGeometry(1.2, 0.08, 0.3), lam("#2a0a20")); pad.position.set(0, 0.92, 0.62); pad.rotation.x = 0.3; c.add(pad); const js = new T.Mesh(new T.SphereGeometry(0.04, 8, 6), lam("#ffd84a")); js.position.set(-0.2, 1.02, 0.62); c.add(js);
      SHOPS.claw = claw;
      plight("#ff7ad8", 0.9, 5, x, 1.6, 1.8); }
    // vertical neon tubes up both corners, and chasing bulbs round the window
    SHOPS.tubes = [114.25, 122.75].map((x) => { const m = new T.Mesh(new T.BoxGeometry(0.08, 0.08, 5.2), new T.MeshBasicMaterial({ toneMapped: false, color: "#ff5bd0" })); m.rotation.x = Math.PI / 2; m.position.set(WX(x), 2.9, WZ(0.36)); G.add(m); return m; });
    { const pts = []; for (let x = 114.75; x <= 122.25; x += 0.3) pts.push([x, 2.72]); const im = new T.InstancedMesh(new T.SphereGeometry(0.055, 6, 5), new T.MeshBasicMaterial({ toneMapped: false }), pts.length); const d = new T.Object3D();
      pts.forEach(([x, z], i) => { d.position.set(WX(x), z, WZ(0.14)); d.updateMatrix(); im.setMatrixAt(i, d.matrix); im.setColorAt(i, new T.Color("#ffffff")); }); G.add(im); SHOPS.chase = im; }
    SOL.push([114.9, 0.15, 118.0, 0.3], [119.0, 0.15, 122.1, 0.3]);
  }
  function shopFrame(t) {
    if (SHOPS.claw) { const c = t % 9, x = c < 3 ? -0.4 + c / 3 * 0.7 : c < 6 ? 0.3 : 0.3 - (c - 6) / 3 * 0.7 + 0.0, y = c > 3 && c < 5 ? 1.95 - Math.sin((c - 3) / 2 * Math.PI) * 0.55 : 1.95; SHOPS.claw.position.set(x, y, 0.1 * Math.sin(t)); const L = 0.08 + (1.95 - y); SHOPS.claw.children[0].scale.y = L / 0.5; SHOPS.claw.children[0].position.y = L / 2; }
    if (SHOPS.tubes) SHOPS.tubes.forEach((m, k) => m.material.color.setHSL((t * 0.1 + k * 0.5) % 1, 1, 0.6));
    if (SHOPS.chase && Math.floor(t * 8) !== SHOPS.ck) { SHOPS.ck = Math.floor(t * 8); const c = new T.Color(); for (let i = 0; i < SHOPS.chase.count; i++) { c.setHSL(((i + SHOPS.ck) % 8) / 8, 1, (i + SHOPS.ck) % 4 === 0 ? 0.75 : 0.45); SHOPS.chase.setColorAt(i, c); } SHOPS.chase.instanceColor.needsUpdate = true; }
    if (SHOPS.scr) SHOPS.scr.forEach((s, k) => { s.material.map.offset.x = Math.sin(t * (1 + k * 0.3)) * 0.01; });
  }
  function npcFrame(t, dt) {
    // walkers coming towards each other each step a little to their right
    const W = NPCS.filter((o) => o.path && !o.ring && o.px !== undefined);
    W.forEach((o) => (o.pass = 0)); for (let i = 0; i < W.length; i++) for (let j = i + 1; j < W.length; j++) { const a = W[i], b = W[j]; if (a.hx * b.hx + a.hy * b.hy > -0.5) continue; const dx = a.px - b.px, dy = a.py - b.py; if (Math.abs(dx * a.hx + dy * a.hy) < 2.2 && Math.abs(dx * a.nx + dy * a.ny) < 0.8) { a.pass = -0.45; b.pass = -0.45; } }
    NPCS.forEach((o, i) => {
      if (o.path) {
        o.d += dt * (o.sp || 1); let d = o.d, back = false;
        if (o.loop) d = d % o.L; else { d = d % (2 * o.L); if (d > o.L) { d = 2 * o.L - d; back = true; } }
        const sg = o.seg.find((q) => d <= q.s + q.l) || o.seg[o.seg.length - 1], k = (d - sg.s) / sg.l;
        const x = sg.a[0] + (sg.b[0] - sg.a[0]) * k, y = sg.a[1] + (sg.b[1] - sg.a[1]) * k;
        let dx = sg.b[0] - sg.a[0], dy = sg.b[1] - sg.a[1]; if (back) { dx = -dx; dy = -dy; }
        let px = x, py = y;
        if (!o.ring) { const L = Math.hypot(dx, dy) || 1, hx = dx / L, hy = dy / L, nx = -hy, ny = hx; let want = 0;
          for (const ob of NPC_OBST) { const ox = px - ob[0], oy = py - ob[1], a = ox * hx + oy * hy, b = ox * nx + oy * ny, win = ob[2] + 1.6; if (Math.abs(a) < win && Math.abs(b) < ob[2] + 0.5) { const w = 1 - Math.abs(a) / win, side = b >= 0 ? 1 : -1; let tgt = side * (ob[2] + 0.55) - b; const ny2 = py + ny * tgt; if (ny2 < 0.75 || ny2 > 12.9) tgt = -side * (ob[2] + 0.55) - b; tgt *= Math.min(1, w * 2.2); if (Math.abs(tgt) > Math.abs(want)) want = tgt; } }
          o.off = (o.off || 0) + (want + (o.pass || 0) - (o.off || 0)) * Math.min(1, dt * 5); px += nx * o.off; py += ny * o.off; o.nx = nx; o.ny = ny; o.hx = hx; o.hy = hy; }
        o.px = px; o.py = py;
        o.g.position.set(WX(px), (o.z0 || 0) + Math.abs(Math.sin(o.d * 3.4)) * 0.025, WZ(py)); o.g.rotation.y = Math.atan2(dx, dy); poseWalk(o.g, o.d * 3.4, 0.6); if (o.g.userData.holds) o.g.userData.limbs.arms[1].rotation.x = -0.9;
      } else if (!o.sit) { if (o.busk) { o.g.position.y = Math.abs(Math.sin(t * 4)) * 0.03; const L = o.g.userData.limbs; L.arms[0].rotation.x = -0.75 + Math.sin(t * 8) * 0.12; L.arms[0].rotation.z = 0.55; L.arms[1].rotation.x = -1.25 + Math.sin(t * 2) * 0.03; L.arms[1].rotation.z = 0.12; } else if (o.g.userData.holds) o.g.userData.limbs.arms[1].rotation.x = -0.9; }
      if (o.bub) { const per = o.sayEvery || 7, ph = (t + (o.sayOff || 0)) % per, on = ph < 2.6; if (on && !o.bub.visible) { o.sayI = ((o.sayI || 0) + 1) % o.bt.length; o.bub.material.map = o.bt[o.sayI]; o.bub.material.needsUpdate = true; } o.bub.visible = on; }
    });
    const bx = NPCS.find((o) => o.busk); if (bx) NOTES.forEach((n, k) => { const ph = (t * 0.5 + k / 4) % 1; n.position.set(WX(85.2 + Math.sin(ph * 6 + k) * 0.4), 1.2 + ph * 1.6, WZ(9.2)); n.material.opacity = 1 - ph; });
  }

  // ---------- the signposts and the map board ----------
  const DEST = [
    { key: "lounge", label: "Harbor Lounge", sub: "pool, games, cards, jukebox", x: 100, y: 1.6 },
    { key: "arcade", label: "Tidepool Arcade", sub: "skee ball, coin pushers, prizes", x: 118.5, y: 1.6 },
    { key: "cinema", label: "Glowfin Cinema", sub: "movies, poster wall, hide and seek", x: 60, y: 1.6 },
    { key: "warehouse", label: "Big Crate Warehouse", sub: "hide and seek, kart race", x: 29.5, y: 1.6 },
    { key: "golf", label: "Rooftop Golf", sub: "lift in the lighthouse", x: 150, y: 36.4 },
    { key: "tailor", label: "Fin Tailor", sub: "change your look", x: 129, y: 1.6 },
    { key: "cabinBen", label: "My cabin", sub: "your own room", x: 146.6, y: 1.6 },
    { key: "fair", label: "The Fairground", sub: "rides, booths, snacks", x: -20, y: 5.5 },
    { key: "bowl", label: "Bayside Bowl", sub: "8 lanes, shoes, snack bar", x: -71.5, y: -13.4 },
    { key: "skate", label: "Low Tide Skate Park", sub: "a big bowl, ramps, rails", x: 175.6, y: 6.0 },
    { key: "fountain", label: "The fountain", sub: "back to the start", x: 80, y: 10.2 },
  ];
  { const px = 75.0, py = 4.0; cyl(px, py, 0, 4.4, 0.1, 0.1, "#2b3138", 8, { solid: 1 }); cyl(px, py, 4.4, 4.7, 0.2, 0.02, "#d6a84a", 8);
    const arrows = [["◀  Glowfin Cinema", "#ff6f8f", 3.9, -1], ["◀  Warehouse · Fair · Bowl", "#9fd3ff", 3.3, -1], ["Lounge · Arcade  ▶", "#3FE0E8", 2.7, 1], ["Cabins · Skate Park  ▶", "#d48cff", 2.1, 1], ["Rooftop Golf  ▶", "#ffd84a", 1.5, 1]];
    arrows.forEach(([s, c, z, dir]) => { const t = textTex([[s, 96, c, 800, 0.5]], { w: 1024, h: 180, bg: "#14151a", border: c, bw: 8 }); plate(t, px + dir * 1.05, py + 0.06, z, 2.1, 0.37, {}); plate(t, px + dir * 1.05, py - 0.06, z, 2.1, 0.37, { ry: Math.PI }); });
    // map board
    const mx = 86.2, my = 3.3;
    box(mx - 1.6, my - 0.1, mx - 1.48, my + 0.1, 0, 2.9, lam("#2b3138"), { solid: 1 }); box(mx + 1.48, my - 0.1, mx + 1.6, my + 0.1, 0, 2.9, lam("#2b3138"), { solid: 1 });
    MAPB.t = tex(1024, 640, drawMapBoard); plate(MAPB.t, mx, my + 0.12, 1.85, 3.0, 1.88, {}); box(mx - 1.55, my - 0.08, mx + 1.55, my + 0.1, 0.88, 2.82, lam("#14151a"));
    SOL.push([mx - 1.6, my - 0.12, mx + 1.6, my + 0.12]);
    MAPB.x = mx; MAPB.y = my;
  }
  function drawMapBoard(g, W, H) {
    W = W || 1024; H = H || 640;
    g.fillStyle = "#1b2a44"; g.fillRect(0, 0, W, H); g.fillStyle = "#123a5c"; g.fillRect(0, H * 0.62, W, H * 0.38);
    const sx = W / 186, ox = 4;
    g.fillStyle = "#8a6a48"; g.fillRect(ox * sx, H * 0.52, 178 * sx, H * 0.1); g.fillRect(146 * sx + ox * sx, H * 0.62, 8 * sx, H * 0.3);
    const B = [[6, 34, "#3c5a78", "Warehouse"], [36.5, 46, "#f3c6d6", ""], [48, 72, "#7a1f2e", "Cinema"], [88, 112, "#2a3f8f", "Lounge"], [114, 123, "#20253f", ""], [125, 133, "#5a3f7a", "Tailor"], [143, 176, "#6a5030", "Cabins"]];
    B.forEach(([a, b, c, n]) => { g.fillStyle = c; g.fillRect((a + ox) * sx, H * 0.2, (b - a) * sx, H * 0.32); if (n) { g.fillStyle = "#fff"; g.font = `700 ${n.length > 7 ? 22 : 26}px ${FONT}`; g.textAlign = "center"; g.fillText(n, ((a + b) / 2 + ox) * sx, H * 0.38); } });
    g.fillStyle = "#e9e2cf"; g.beginPath(); g.arc((150 + ox) * sx, H * 0.9, 12, 0, 7); g.fill(); g.fillStyle = "#ffd84a"; g.font = `700 22px ${FONT}`; g.textAlign = "center"; g.fillText("Golf lift", (150 + ox) * sx, H * 0.97);
    g.fillStyle = "#ffd84a"; g.font = `800 28px ${FONT}`; g.textAlign = "left"; g.fillText("Rooftop Golf: 18 holes across the roofs", 24, 46);
    g.fillStyle = "#fff"; g.font = `800 30px ${FONT}`; g.textAlign = "center"; g.textAlign = "left"; g.fillText("THE BOARDWALK", 24, H * 0.75); g.textAlign = "center";
    PEOPLE.forEach((p) => { g.fillStyle = p.col; g.beginPath(); g.arc((p.x + ox) * sx, H * (0.52 + p.y / 14 * 0.1), 9, 0, 7); g.fill(); });
    g.fillStyle = "#3FE0E8"; g.strokeStyle = "#fff"; g.lineWidth = 4; g.beginPath(); g.arc((80 + ox) * sx, H * 0.57, 13, 0, 7); g.fill(); g.stroke();
    g.fillStyle = "#fff"; g.font = `700 22px ${FONT}`; g.fillText("You are here", (80 + ox) * sx, H * 0.69);
  }

  // ---------- door signs with real text ----------
  function paintDoor(d, pct) {
    if (!d.t) return; if (pct === undefined && d.key === "cinema" && cinemaBoard(d)) return; const c = d.t.image, g = c.getContext("2d"), w = c.width, h = c.height;
    g.fillStyle = "#0b0d1a"; g.fillRect(0, 0, w, h); g.strokeStyle = "#3FE0E8"; g.lineWidth = 12; g.strokeRect(6, 6, w - 12, h - 12);
    g.textAlign = "center"; g.textBaseline = "middle"; g.fillStyle = "#fff"; let fs = 92; g.font = `800 ${fs}px ${FONT}`; while (fs > 30 && g.measureText(d.name.toUpperCase()).width > w - 90) { fs -= 4; g.font = `800 ${fs}px ${FONT}`; } g.fillText(d.name.toUpperCase(), w / 2, h * 0.28);
    g.fillStyle = "#b9bdd8"; g.font = `500 54px ${FONT}`; g.fillText(d.what, w / 2, h * 0.56);
    if (pct === undefined) { const who = (window.BW_PLACES && window.BW_PLACES[d.key]) || PEOPLE.filter((p) => insideOf(p) === d.key).map((p) => p.n); g.fillStyle = "#3FE0E8"; g.font = `700 54px ${FONT}`; g.fillText(who.length ? `${who.join(", ")} inside` : "nobody inside yet", w / 2, h * 0.83); }
    else { g.fillStyle = "#2A2F52"; g.fillRect(160, h * 0.76, w - 320, 30); g.fillStyle = "#3FE0E8"; g.fillRect(160, h * 0.76, (w - 320) * pct, 30); }
    d.t.needsUpdate = true;
  }
  const insideOf = () => "";
  DOORS.forEach((d) => { if (d.key === "warehouse") d.what = "hide and seek, prop hunt, kart race"; });

  // ---------- walking ----------

  // ================= round 8 polish: cinema posters + doors, cabin details =================
  { const PST = [["THE LONG ROAD", "#ff9a3a", "#2a1a3a", "sun"], ["DEEP BLUE", "#3fe0e8", "#06223a", "fish"], ["STAR HARBOR", "#ffd84a", "#141a3a", "stars"], ["MIDNIGHT RACE", "#ff3b6b", "#1a0a14", "car"]];
    [52.6, 55.4, 64.6, 67.4].forEach((x, i) => { const [nm, ac, bg, art] = PST[i];
      plate(tex(256, 384, (g) => { const gr = g.createLinearGradient(0, 0, 0, 384); gr.addColorStop(0, bg); gr.addColorStop(1, "#000"); g.fillStyle = gr; g.fillRect(0, 0, 256, 384);
        g.fillStyle = ac; if (art === "sun") { g.beginPath(); g.arc(128, 170, 60, 0, 7); g.fill(); g.fillStyle = "#1a0a14"; g.beginPath(); g.moveTo(0, 260); g.lineTo(128, 190); g.lineTo(256, 260); g.lineTo(256, 384); g.lineTo(0, 384); g.fill(); g.strokeStyle = ac; g.lineWidth = 4; g.beginPath(); g.moveTo(128, 200); g.lineTo(60, 384); g.moveTo(128, 200); g.lineTo(196, 384); g.stroke(); }
        if (art === "fish") { g.beginPath(); g.ellipse(128, 180, 70, 34, 0, 0, 7); g.fill(); g.beginPath(); g.moveTo(190, 180); g.lineTo(240, 140); g.lineTo(240, 220); g.fill(); g.fillStyle = "#fff"; g.beginPath(); g.arc(88, 172, 8, 0, 7); g.fill(); for (let k = 0; k < 9; k++) { g.beginPath(); g.arc(40 + k * 20, 90 - (k % 3) * 18, 4 + (k % 2) * 3, 0, 7); g.fill(); } }
        if (art === "stars") { for (let k = 0; k < 60; k++) { g.fillRect(Math.random() * 256, Math.random() * 230, 3, 3); } g.beginPath(); g.moveTo(128, 90); for (let k = 0; k < 10; k++) { const a = k / 10 * 6.283 - 1.57, r = k % 2 ? 26 : 60; g.lineTo(128 + Math.cos(a) * r, 170 + Math.sin(a) * r); } g.fill(); g.fillStyle = "#2a3a6a"; g.fillRect(0, 280, 256, 104); }
        if (art === "car") { g.fillRect(40, 200, 176, 40); g.fillRect(80, 170, 90, 34); g.fillStyle = "#111"; g.beginPath(); g.arc(80, 244, 20, 0, 7); g.arc(180, 244, 20, 0, 7); g.fill(); g.strokeStyle = ac; g.lineWidth = 3; for (let k = 0; k < 6; k++) { g.beginPath(); g.moveTo(0, 190 + k * 10); g.lineTo(34, 190 + k * 10); g.stroke(); } }
        g.fillStyle = "#fff"; g.font = `800 28px ${FONT}`; g.textAlign = "center"; g.fillText(nm, 128, 330); g.font = `600 14px ${FONT}`; g.fillStyle = ac; g.fillText("TONIGHT · GLOWFIN CINEMA", 128, 356); }), x, 0.16, 1.95, 1.7, 2.7, { tone: true }); });
    // glass doors: frames, push bars, warm lobby glow behind
    for (const dx of [-1.15, 1.15]) { box(60 + dx - 1.1, 0.27, 60 + dx + 1.1, 0.33, 0, 0.12, lam("#d6a84a")); box(60 + dx - 1.1, 0.27, 60 + dx + 1.1, 0.33, 2.68, 2.8, lam("#d6a84a")); [-1.1, 1.1].forEach((e) => box(60 + dx + e - 0.06, 0.27, 60 + dx + e + 0.06, 0.33, 0, 2.8, lam("#d6a84a"))); box(60 + dx - 0.7, 0.33, 60 + dx + 0.7, 0.4, 1.0, 1.08, lam("#c9c9cf")); }
    plate(textTex([["PUSH", 90, "#7a4a10", 800, 0.5]], { w: 256, h: 128 }), 58.85, 0.42, 1.25, 0.5, 0.25, { alpha: true, tone: true }); plate(textTex([["PUSH", 90, "#7a4a10", 800, 0.5]], { w: 256, h: 128 }), 61.15, 0.42, 1.25, 0.5, 0.25, { alpha: true, tone: true });
    // red carpet and velvet ropes out front
    box(57.4, 0.2, 62.6, 3.2, 0.0, 0.025, lam("#9a1020")); [57.2, 62.8].forEach((x) => { [1.0, 2.8].forEach((y) => { cyl(x, y, 0, 0.95, 0.05, 0.05, "#d6a84a", 8); const k = new T.Mesh(new T.SphereGeometry(0.08, 8, 6), lam("#d6a84a")); k.position.set(WX(x), 1.0, WZ(y)); G.add(k); }); beam([x, 1.0, 0.92], [x, 2.8, 0.92], 0.035, "#8a0a18"); SOL.push([x - 0.1, 0.9, x + 0.1, 2.9]); }); }
  // cabins: framed windows with curtains and flower boxes, a porch step and a doormat
  CABINS.forEach((n, i) => { const x1 = 143 + i * 8.6, x2 = x1 + 7.2, cx = (x1 + x2) / 2;
    [[x1 + 0.6, x1 + 2.0], [x2 - 2.0, x2 - 0.6]].forEach(([a, b]) => { const wc = lam("#f4f1e8"); box(a - 0.08, 0.06, b + 0.08, 0.16, 2.4, 2.5, wc); box(a - 0.08, 0.06, b + 0.08, 0.16, 1.1, 1.2, wc); [a - 0.04, (a + b) / 2, b + 0.04].forEach((x) => box(x - 0.04, 0.06, x + 0.04, 0.16, 1.2, 2.4, wc)); box(a, 0.06, b, 0.16, 1.76, 1.84, wc);
      const cur = new T.MeshLambertMaterial({ color: ["#c8506a", "#3f8fbf", "#d6a84a", "#5aa86a"][i] }); box(a + 0.02, 0.065, a + 0.32, 0.075, 1.25, 2.38, cur); box(b - 0.32, 0.065, b - 0.02, 0.075, 1.25, 2.38, cur);
      box(a - 0.1, 0.06, b + 0.1, 0.42, 0.82, 1.08, lam("#7a5232")); for (let k = 0; k < 7; k++) { const f = new T.Mesh(new T.SphereGeometry(0.09, 6, 5), lam(["#ff6fa8", "#ffd84a", "#ffffff", "#c58cff"][(k + i) % 4])); f.position.set(WX(a + 0.1 + k * (b - a - 0.2) / 6), 1.14, WZ(0.26)); G.add(f); } });
    box(cx - 1.1, 0.0, cx + 1.1, 0.6, 0.0, 0.14, lam("#8a6a48")); box(cx - 0.6, 0.62, cx + 0.6, 1.2, 0.0, 0.03, lam(["#b0503a", "#3a5f8a", "#6a7a3a", "#7a4a7a"][i]));
    box(cx + 0.38, 0.29, cx + 0.48, 0.34, 1.05, 1.15, lam("#d6a84a")); });
  // fairground: rides, lamps, poles, bins and barrels you bump into
  SOL.push([-35, -14, -21, 0], [-64, -21, -56, -6.2], [-14.8, -20.8, -5.2, -11.2], [-115.2, -23.2, -96.8, -4.8], [-92.6, -19.6, -75.4, -10.8], [-51.2, -22.2, -36.8, -8.8]);
  // the west fence, with its gap for Riptide, and the coaster platform's back rail
  SOL.push([-124.2, -26, -123.7, -19.4], [-124.2, -15.2, -123.7, 14], [-160.5, -15.3, -136, -15.0], [-162, -12.85, -122, -12.5]);
  for (let x = -10; x >= -96; x -= 8) SOL.push([x - 0.25, 9.15, x + 0.25, 9.65]);
  for (let x = -4; x >= -76; x -= 12) SOL.push([x - 0.2, 8.8, x + 0.2, 9.2], [x - 6.2, 1.6, x - 5.8, 2.0]);
  [[-36, 8.8], [-62, 8.6], [-90, 2.0], [-36, 2.0], [-64, 2.0], [-24, 9.1], [-58, 9.1], [-88, 9.1], [-34, 4.2]].forEach(([x, y]) => SOL.push([x - 0.45, y - 0.45, x + 0.45, y + 0.45]));
  [[-60 + 3.6, -12 + 5.6], [-28 + 4.5, -7 + 6.6], [-10, -16 + 4.7]].forEach(([x, y]) => SOL.push([x - 0.15, y - 0.15, x + 0.15, y + 0.15]));
  const WALK = [[0.7, 0.6, 177.3, 13.5], [146.6, 13.0, 153.4, 43.4], [-123.6, -25.6, 1.4, 14.1], [-162, -19.8, -122.6, -12.6], [140.4, 29.05, 147.2, 30.95], [104.2, 28.95, 141.4, 31.05]].concat([109, 117, 125, 133, 141].flatMap((x) => [[x - 0.95, 30.5, x + 0.95, 40.25], [x - 0.95, 19.75, x + 0.95, 29.5]]));
  const P = { x: 80, y: 11, yaw: Math.PI * 0.12, pitch: -0.02, eye: 1.6, sit: null, ride: null, queue: null, gh: 0 };
  const R = 0.3;
  const inWalk = (x, y) => WALK.some((w) => x > w[0] + R && x < w[2] - R && y > w[1] + R && y < w[3] - R);
  const hitSol = (x, y) => SOL.some((s) => x > s[0] - R && x < s[2] + R && y > s[1] - R && y < s[3] + R);
  function tryMove(nx, ny) { if (inWalk(nx, P.y) && !hitSol(nx, P.y)) P.x = nx; if (inWalk(P.x, ny) && !hitSol(P.x, ny)) P.y = ny; }
  const keys = {}; let locked = false, started = false, uiOpen = false, mouseK = 1;
  const KM = { KeyW: "f", ArrowUp: "f", KeyS: "b", ArrowDown: "b", KeyA: "l", KeyD: "r", ArrowLeft: "l", ArrowRight: "r", ShiftLeft: "run", ShiftRight: "run" };
  addEventListener("keydown", (e) => {
    if (!$("#play").hidden) { if (e.code === "Escape" || e.code === "Tab") { e.preventDefault(); closePlay(); } return; }
    if (e.code === "Tab") { e.preventDefault(); if ($("#menu").hidden) openMenu("Map"); else closeMenu(); return; }
    if (e.code === "Escape") { if (!$("#menu").hidden) closeMenu(); else if (!$("#usher").hidden) closeUsher(); else if (P.ride) leaveRide(); else if (P.sit) stand(); return; }
    if (uiOpen) return;
    if (KM[e.code]) { keys[KM[e.code]] = 1; if (e.code.startsWith("Arrow")) e.preventDefault(); tour = null; }
    if (e.code === "KeyE") use();
    if (e.code === "KeyQ") toast("Press 1, 2 or 3 to wave, clap or laugh. The full emote wheel comes with the character update.");
    if (e.code === "Enter") { const h = lobbyHost(); if (h.chat) h.chat(); else toast("Chat works when you open the Boardwalk from Glowfin's Lobby page."); }
    if (e.code === "Digit1" || e.code === "Digit2" || e.code === "Digit3") { const h = lobbyHost(); if (h.emote) h.emote(["wave", "clap", "laugh"][+e.code.slice(5) - 1]); }
  });
  addEventListener("keyup", (e) => { if (KM[e.code]) keys[KM[e.code]] = 0; });
  addEventListener("blur", () => Object.keys(keys).forEach((k) => (keys[k] = 0)));
  stage.addEventListener("click", () => { if (!started) return; if (!locked && stage.requestPointerLock && !uiOpen) lockMouse(); });
  let lockedAt = 0;
  document.addEventListener("pointerlockchange", () => { locked = document.pointerLockElement === stage; lockedAt = performance.now(); });
  function lockMouse() { try { let r = stage.requestPointerLock({ unadjustedMovement: true }); if (r && r.catch) r.catch(() => { try { const r2 = stage.requestPointerLock(); if (r2 && r2.catch) r2.catch(() => {}); } catch (e) {} }); } catch (e) { try { stage.requestPointerLock(); } catch (e2) {} } }
  let lastMove = 0;
  document.addEventListener("mousemove", (e) => { if (!locked) return; const dx = e.movementX, dy = e.movementY, now = performance.now();
    // pointer lock sometimes reports one huge jump (the mouse "teleports"); skip those
    if (Math.abs(dx) > 160 || Math.abs(dy) > 120 || now - lockedAt < 120) return; lastMove = now; look(dx, dy); });
  let drag = null;
  stage.addEventListener("pointerdown", (e) => { if (!locked) drag = { x: e.clientX, y: e.clientY }; });
  addEventListener("pointermove", (e) => { if (!drag || locked) return; look((e.clientX - drag.x) * 1.4, (e.clientY - drag.y) * 1.4); drag = { x: e.clientX, y: e.clientY }; });
  addEventListener("pointerup", () => { drag = null; });
  function look(dx, dy) { P.yaw -= dx * 0.0022 * mouseK; P.pitch = Math.max(-1.35, Math.min(1.35, P.pitch - dy * 0.0022 * mouseK)); }

  // ---------- prompts, using things ----------
  const promptEl = $("#prompt"), toastEl = $("#toast"); let toastT = 0, near = null;
  function toast(s, ms) { toastEl.textContent = s; toastEl.hidden = false; toastT = performance.now() + (ms || 4200); }
  const shopLines = { "Salt & Swirl": "Salt & Swirl is just for show: you can look in the window, but not go inside.", "Tidepool Arcade": "Walk in the door in the middle to play: skee ball, coin pushers and lots more." };
  // ================= round 15 (Ben): Salt & Swirl and the Tidepool Arcade you can actually use =================
  // Order a cone and walk around holding it (R to lick, G to put it away). Play the four cabinets and the claw machine for tickets, spend them at the prize counter.
  const PLAY = { tickets: 0, prizes: [], held: null, game: null, k: {} }; window.PLAY = PLAY;
  const FLAV = [["Strawberry", "#ff9ec0"], ["Vanilla", "#fff4e0"], ["Chocolate", "#7a4a2a"], ["Mint Chip", "#a8e6cf"], ["Mango", "#ffd84a"], ["Ube", "#c5a3ff"], ["Raspberry Sorbet", "#ff6a5a"], ["Salted Caramel", "#e9cf9a"], ["Blue Moon", "#6ad1ff"], ["Pistachio", "#9be36a"], ["Orange Cream", "#ffb36b"], ["Lavender Honey", "#e8e0ff"]];
  const PRIZES = [["Glow stick", 10, "glow"], ["Rubber duck", 20, "duck"], ["Plush shark", 40, "shark"], ["Glowfin cap", 60, "cap"], ["Giant plush whale", 120, "whale"]];
  if (!camera.parent) scene.add(camera);
  const tixEl = $("#tix");
  function tixShow() { const h = PLAY.held; const bits = []; if (PLAY.tickets) bits.push(`<b>${PLAY.tickets}</b> tickets`); if (h) bits.push(`Holding ${h.name} · <kbd>R</kbd>${h.kind === "ice" ? "lick" : "squeeze"} <kbd>G</kbd>put away`); tixEl.innerHTML = bits.join(" &nbsp;·&nbsp; "); tixEl.hidden = !bits.length; }
  function openPlay(html) { uiOpen = true; if (document.pointerLockElement) document.exitPointerLock(); Object.keys(keys).forEach((k) => (keys[k] = 0)); $("#playCard").innerHTML = html; $("#play").hidden = false; }
  function closePlay() { if (PLAY.game) PLAY.game.stop = true; PLAY.game = null; $("#play").hidden = true; uiOpen = false; stage.focus(); tixShow(); }
  addEventListener("keydown", (e) => { if (!PLAY.game) return; PLAY.k[e.code] = 1; if (/^(Arrow|Space)/.test(e.code)) e.preventDefault(); });
  addEventListener("keyup", (e) => { PLAY.k[e.code] = 0; });
  // ---- the thing in your hand: built small and held low on the right of the view ----
  const holdG = new T.Group(); holdG.position.set(0.3, -0.3, -0.68); holdG.rotation.set(0.15, -0.25, 0.08); camera.add(holdG);
  function hold(kind, name, spec) { holdG.clear(); const g = new T.Group(); holdG.add(g); const m = (geo, c, x, y, z) => { const o = new T.Mesh(geo, typeof c === "string" ? new T.MeshLambertMaterial({ color: c, emissive: new T.Color(c).multiplyScalar(0.25) }) : c); o.position.set(x || 0, y || 0, z || 0); g.add(o); return o; };
    const h = { kind, name, g, scoops: [], bites: 0 };
    if (kind === "ice") { const { holder, scoops, top } = spec;
      if (holder === "Cup") { const cupT = tex(64, 32, (c) => { for (let k = 0; k < 8; k++) { c.fillStyle = k % 2 ? "#ffffff" : "#ff8fb1"; c.fillRect(k * 8, 0, 8, 32); } }); m(new T.CylinderGeometry(0.075, 0.052, 0.09, 18, 1, true), new T.MeshLambertMaterial({ map: cupT, side: T.DoubleSide, emissive: "#301018" }), 0, -0.045, 0); m(new T.CircleGeometry(0.052, 16), "#f4f1e8", 0, -0.089, 0).rotation.x = -Math.PI / 2; }
      else { const wT = tex(64, 64, (c) => { c.fillStyle = holder === "Waffle cone" ? "#c98a3e" : "#e6b56a"; c.fillRect(0, 0, 64, 64); if (holder === "Waffle cone") { c.strokeStyle = "rgba(90,50,10,.55)"; c.lineWidth = 3; for (let k = -64; k < 128; k += 12) { c.beginPath(); c.moveTo(k, 0); c.lineTo(k + 64, 64); c.stroke(); c.beginPath(); c.moveTo(k + 64, 0); c.lineTo(k, 64); c.stroke(); } } });
        const cn = m(new T.ConeGeometry(0.06, 0.2, 18, 1, true), new T.MeshLambertMaterial({ map: wT, side: T.DoubleSide, emissive: "#2a1606" }), 0, -0.1, 0); cn.rotation.x = Math.PI; m(new T.TorusGeometry(0.058, 0.008, 6, 18), holder === "Waffle cone" ? "#b07a34" : "#d9a05a", 0, 0.0, 0).rotation.x = Math.PI / 2; }
      scoops.forEach((fi, i) => { const s = m(new T.SphereGeometry(0.062, 18, 14), FLAV[fi][1], (i % 2 ? 0.006 : -0.004), 0.035 + i * 0.075, 0); s.scale.set(1, 0.92, 1); h.scoops.push(s);
        if (FLAV[fi][0] === "Mint Chip") for (let k = 0; k < 10; k++) { const ch = new T.Mesh(new T.BoxGeometry(0.012, 0.008, 0.012), new T.MeshLambertMaterial({ color: "#3a2416" })); const a = k * 2.4, b = 0.3 + (k % 4) * 0.3; ch.position.set(Math.cos(a) * Math.sin(b) * 0.062, Math.cos(b) * 0.062 * 0.9, Math.sin(a) * Math.sin(b) * 0.062); s.add(ch); } });
      const tp = h.scoops[h.scoops.length - 1];
      if (top.sauce) { const sc = new T.Mesh(new T.SphereGeometry(0.064, 18, 8, 0, Math.PI * 2, 0, 1.1), new T.MeshLambertMaterial({ color: "#3a1c0c", emissive: "#120602" })); tp.add(sc); }
      if (top.sprinkles) { const SC = ["#ff3b6b", "#3fe0e8", "#ffd84a", "#9b7bff", "#7cdf8a", "#ffffff"]; for (let k = 0; k < 26; k++) { const sp = new T.Mesh(new T.BoxGeometry(0.014, 0.004, 0.004), new T.MeshBasicMaterial({ color: SC[k % 6] })); const a = k * 2.39, b = 0.15 + (k % 7) * 0.14; sp.position.set(Math.cos(a) * Math.sin(b) * 0.065, Math.cos(b) * 0.065, Math.sin(a) * Math.sin(b) * 0.065); sp.rotation.set(k, k * 2, k * 3); tp.add(sp); } }
      if (top.cherry) { const ch = new T.Mesh(new T.SphereGeometry(0.017, 12, 10), new T.MeshLambertMaterial({ color: "#d8102c", emissive: "#3a0008" })); ch.position.y = 0.068; tp.add(ch); const st = new T.Mesh(new T.CylinderGeometry(0.0015, 0.0015, 0.035, 4), new T.MeshLambertMaterial({ color: "#3a6a1a" })); st.position.set(0.006, 0.09, 0); st.rotation.z = -0.4; tp.add(st); }
      if (top.wafer) { const wf = new T.Mesh(new T.BoxGeometry(0.018, 0.09, 0.008), new T.MeshLambertMaterial({ color: "#e6b56a", emissive: "#2a1606" })); wf.position.set(0.03, 0.06, 0.01); wf.rotation.z = -0.5; tp.add(wf); }
    } else if (kind === "glow") { const st = m(new T.CylinderGeometry(0.012, 0.012, 0.26, 10), new T.MeshBasicMaterial({ color: "#7cff7a", toneMapped: false }), 0, 0.06, 0); st.rotation.z = 0.35; const hl = new T.Sprite(new T.SpriteMaterial({ map: haloT, color: "#7cff7a", transparent: true, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false, opacity: 0.6 })); hl.scale.set(0.35, 0.35, 1); hl.position.y = 0.06; g.add(hl); }
    else if (kind === "duck") { m(new T.SphereGeometry(0.06, 16, 12), "#ffd84a", 0, 0, 0).scale.set(1.2, 0.85, 1); m(new T.SphereGeometry(0.04, 14, 10), "#ffd84a", 0.04, 0.06, 0); m(new T.ConeGeometry(0.015, 0.035, 8), "#ff8a1a", 0.085, 0.055, 0).rotation.z = -Math.PI / 2; [-1, 1].forEach((s) => m(new T.SphereGeometry(0.006, 6, 5), "#111111", 0.07, 0.07, s * 0.018)); }
    else if (kind === "shark" || kind === "fish" || kind === "whale") { const big = kind === "whale" ? 1.7 : kind === "fish" ? 0.8 : 1; const col = spec && spec.col ? spec.col : kind === "whale" ? "#2a6fd6" : "#8a9bb0"; const b = m(new T.SphereGeometry(0.07 * big, 18, 12), col, 0, 0, 0); b.scale.set(1.7, 0.85, 0.85);
      m(new T.SphereGeometry(0.055 * big, 14, 10), "#f4f1e8", 0.01 * big, -0.025 * big, 0).scale.set(1.5, 0.6, 0.8); const fn = m(new T.ConeGeometry(0.028 * big, 0.06 * big, 6), col, -0.01, 0.07 * big, 0); fn.rotation.z = -0.3;
      const tl = m(new T.ConeGeometry(0.035 * big, 0.07 * big, 6), col, -0.13 * big, 0.01, 0); tl.rotation.z = Math.PI / 2; tl.scale.set(1, 1, 0.3); [-1, 1].forEach((s) => m(new T.SphereGeometry(0.008 * big, 6, 5), "#111111", 0.085 * big, 0.015 * big, s * 0.04 * big)); g.rotation.y = -0.6; }
    else if (kind === "cap") { m(new T.SphereGeometry(0.075, 18, 10, 0, Math.PI * 2, 0, Math.PI / 2), "#16a7b4", 0, 0, 0); const br = m(new T.CylinderGeometry(0.06, 0.06, 0.006, 18, 1, false, -Math.PI / 2, Math.PI), "#0f6f78", 0.04, 0.002, 0); br.scale.set(1.3, 1, 1); m(new T.ConeGeometry(0.02, 0.04, 6), "#ffffff", 0, 0.085, 0); g.rotation.x = -0.3; }
    PLAY.held = h; tixShow(); return h; }
  function putAway() { if (!PLAY.held) return; holdG.clear(); PLAY.held = null; tixShow(); }
  function lick() { const h = PLAY.held; if (!h) return; if (h.kind !== "ice") { h.sq = 0.35; return; }
    const s = h.scoops[h.scoops.length - 1]; if (!s) return; h.bites++; const k = 1 - 0.24 * (h.bites % 4 || 4); s.scale.set(k, k * 0.92, k); h.sq = 0.3;
    if (h.bites % 4 === 0) { s.parent.remove(s); h.scoops.pop(); if (!h.scoops.length) { toast("All gone, crunch! Come back to Salt & Swirl for another.", 3200); putAway(); } } }
  addEventListener("keydown", (e) => { if (uiOpen || PLAY.game) return; if (e.code === "KeyR") lick(); if (e.code === "KeyG" && PLAY.held) { toast(`You put the ${PLAY.held.name} away.`, 1800); putAway(); } });
  function holdFrame(t, moving) { const h = PLAY.held; if (!h) return; h.sq = Math.max(0, (h.sq || 0) - 0.016); const b = moving ? Math.sin(t * 9) * 0.008 : Math.sin(t * 1.6) * 0.003; holdG.position.set(0.3, -0.3 + b - (h.sq > 0 ? Math.sin(h.sq / 0.35 * Math.PI) * 0.04 : 0), -0.68 + (h.sq > 0 ? Math.sin(h.sq / 0.35 * Math.PI) * 0.12 : 0)); }
  // ---- Salt & Swirl: build your order ----
  function openIce() { const st = { holder: "Waffle cone", scoops: [], top: { sprinkles: false, sauce: false, cherry: false, wafer: false } };
    openPlay(`<div class="phead"><b style="font-size:18px">Salt &amp; Swirl</b><span class="note">Esc to close</span></div>
      <div class="ice"><canvas id="icePv" width="220" height="280" aria-label="Your ice cream"></canvas><div style="display:grid;gap:10px;align-content:start">
      <div><div class="lab">1. Cone or cup</div><div class="opts" id="iceH"></div></div>
      <div><div class="lab">2. Scoops (up to 3) <button class="mini" id="iceU" type="button">Take one off</button></div><div class="opts fl" id="iceF"></div></div>
      <div><div class="lab">3. On top</div><div class="opts" id="iceT"></div></div></div></div>
      <div style="display:flex;gap:8px;justify-content:flex-end;flex-wrap:wrap"><button class="btn alt" id="iceX" type="button">Not now</button><button class="btn" id="iceGo" type="button">Hand it over</button></div>`);
    const pv = $("#icePv").getContext("2d");
    const draw = () => { pv.clearRect(0, 0, 220, 280); const g = pv.createRadialGradient(110, 150, 10, 110, 150, 160); g.addColorStop(0, "#2a2f55"); g.addColorStop(1, "#14172e"); pv.fillStyle = g; pv.fillRect(0, 0, 220, 280);
      const n = st.scoops.length, cx = 110, by = 170;
      if (st.holder === "Cup") { pv.fillStyle = "#ff8fb1"; pv.beginPath(); pv.moveTo(62, by); pv.lineTo(158, by); pv.lineTo(144, 262); pv.lineTo(76, 262); pv.fill(); pv.fillStyle = "#ffffff"; for (let k = 0; k < 5; k++) { pv.beginPath(); pv.moveTo(70 + k * 20, by); pv.lineTo(80 + k * 20, by); pv.lineTo(80 + k * 15, 262); pv.lineTo(74 + k * 15, 262); pv.fill(); } }
      else { pv.fillStyle = st.holder === "Waffle cone" ? "#c98a3e" : "#e6b56a"; pv.beginPath(); pv.moveTo(66, by); pv.lineTo(154, by); pv.lineTo(110, 272); pv.fill(); if (st.holder === "Waffle cone") { pv.save(); pv.clip(); pv.strokeStyle = "rgba(90,50,10,.55)"; pv.lineWidth = 3; for (let k = -120; k < 240; k += 16) { pv.beginPath(); pv.moveTo(k, by); pv.lineTo(k + 100, 280); pv.stroke(); pv.beginPath(); pv.moveTo(k + 100, by); pv.lineTo(k, 280); pv.stroke(); } pv.restore(); } }
      st.scoops.forEach((fi, i) => { const y = by - 18 - i * 44; pv.fillStyle = FLAV[fi][1]; pv.beginPath(); pv.arc(cx + (i % 2 ? 4 : -3), y, 46, 0, 7); pv.fill(); pv.fillStyle = "rgba(255,255,255,.28)"; pv.beginPath(); pv.arc(cx - 16, y - 16, 12, 0, 7); pv.fill(); pv.fillStyle = "rgba(0,0,0,.12)"; pv.beginPath(); pv.ellipse(cx, y + 34, 44, 10, 0, 0, 7); pv.fill(); });
      if (n) { const ty = by - 18 - (n - 1) * 44;
        if (st.top.sauce) { pv.fillStyle = "#3a1c0c"; pv.beginPath(); pv.arc(cx, ty - 6, 44, Math.PI * 1.05, Math.PI * 1.95); pv.lineTo(cx + 40, ty + 8); for (let k = 0; k < 6; k++) pv.quadraticCurveTo(cx + 34 - k * 14, ty + 26 - (k % 2) * 14, cx + 26 - k * 14, ty + 6); pv.fill(); }
        if (st.top.sprinkles) { const SC = ["#ff3b6b", "#3fe0e8", "#ffd84a", "#9b7bff", "#7cdf8a", "#ffffff"]; for (let k = 0; k < 40; k++) { pv.save(); pv.translate(cx - 34 + ((k * 37) % 68), ty - 36 + ((k * 23) % 30)); pv.rotate(k); pv.fillStyle = SC[k % 6]; pv.fillRect(-5, -1.5, 10, 3); pv.restore(); } }
        if (st.top.wafer) { pv.save(); pv.translate(cx + 26, ty - 40); pv.rotate(0.5); pv.fillStyle = "#e6b56a"; pv.fillRect(-7, -34, 14, 50); pv.strokeStyle = "#b07a34"; pv.strokeRect(-7, -34, 14, 50); pv.restore(); }
        if (st.top.cherry) { pv.strokeStyle = "#3a6a1a"; pv.lineWidth = 3; pv.beginPath(); pv.moveTo(cx, ty - 52); pv.quadraticCurveTo(cx + 6, ty - 72, cx + 16, ty - 78); pv.stroke(); pv.fillStyle = "#d8102c"; pv.beginPath(); pv.arc(cx, ty - 46, 11, 0, 7); pv.fill(); } }
      else { pv.fillStyle = "#9aa0c8"; pv.font = `600 14px ${FONT}`; pv.textAlign = "center"; pv.fillText("Pick a flavour", cx, 110); }
      $("#iceGo").disabled = !n; $("#iceGo").style.opacity = n ? 1 : 0.45; };
    const H = $("#iceH"); ["Waffle cone", "Sugar cone", "Cup"].forEach((nm) => { const b = document.createElement("button"); b.type = "button"; b.className = "opt"; b.textContent = nm; b.onclick = () => { st.holder = nm; [...H.children].forEach((c) => c.classList.toggle("on", c === b)); draw(); }; if (nm === st.holder) b.classList.add("on"); H.appendChild(b); });
    const F = $("#iceF"); FLAV.forEach(([nm, c], i) => { const b = document.createElement("button"); b.type = "button"; b.className = "opt"; b.innerHTML = `<i style="background:${c}"></i>${nm}`; b.onclick = () => { if (st.scoops.length >= 3) { toast("Three scoops is the most a cone can hold!", 1800); return; } st.scoops.push(i); draw(); }; F.appendChild(b); });
    $("#iceU").onclick = () => { st.scoops.pop(); draw(); };
    const TT = $("#iceT"); [["sprinkles", "Rainbow sprinkles"], ["sauce", "Hot fudge"], ["cherry", "Cherry"], ["wafer", "Wafer"]].forEach(([k, nm]) => { const b = document.createElement("button"); b.type = "button"; b.className = "opt"; b.textContent = nm; b.onclick = () => { st.top[k] = !st.top[k]; b.classList.toggle("on", st.top[k]); draw(); }; TT.appendChild(b); });
    $("#iceX").onclick = closePlay;
    $("#iceGo").onclick = () => { if (!st.scoops.length) return; const names = st.scoops.map((i) => FLAV[i][0]); closePlay(); hold("ice", (st.scoops.length > 1 ? st.scoops.length + " scoops of " : "") + names[names.length - 1].toLowerCase() + (st.holder === "Cup" ? " in a cup" : ""), JSON.parse(JSON.stringify(st)));
      toast(`Here you go: ${names.join(", ")}${st.holder === "Cup" ? " in a cup" : " on a " + st.holder.toLowerCase()}. Press R to take a lick.`, 4200); };
    draw(); }
  // ---- the arcade: one small engine, five games ----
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
  function playGame(name) { const D = ARC[name]; let best = 0;
    const start = () => { openPlay(`<div class="phead"><b style="font-size:18px;color:${D.col}">${name}</b><span class="note"><b id="gT">${PLAY.tickets}</b> tickets · Esc to close</span></div>
      <canvas id="gC" width="480" height="360" aria-label="${name}"></canvas><div class="note" id="gH">${D.help}</div>
      <div id="gEnd" hidden style="display:flex;gap:8px;justify-content:flex-end;flex-wrap:wrap"><button class="btn alt" id="gPz" type="button">Prize counter</button><button class="btn alt" id="gX" type="button">Done</button><button class="btn" id="gA" type="button">Play again</button></div>`);
      const cv = $("#gC"), g = cv.getContext("2d"), S = { }, inst = { stop: false }; PLAY.game = inst; PLAY.k = {}; D.init(S); let last = performance.now(), prev = {}, click = false; cv.onpointerdown = () => (click = true);
      const loop = (now) => { if (inst.stop) return; const dt = Math.min(0.05, (now - last) / 1000); last = now; const K = PLAY.k, P = {}; Object.keys(K).forEach((k) => { if (K[k] && !prev[k]) P[k] = 1; }); prev = Object.assign({}, K); if (click) { P.click = 1; click = false; }
        if (!S.over) D.step(S, dt, K, P); D.draw(g, S); g.fillStyle = "#ffffff"; g.font = `700 14px ${FONT}`; g.textAlign = "left"; if (!D.claw) g.fillText("SCORE " + Math.floor(S.sc), 10, 20);
        if (S.over) { finish(S, g); return; } requestAnimationFrame(loop); };
      requestAnimationFrame(loop); };
    const finish = (S, g) => { PLAY.game = null; let msg, sub;
      if (D.claw) { if (S.win) { const f = S.got; PLAY.prizes.push(["Plush fish", "fish", f.c]); msg = "You got one!"; sub = "A plush fish, it's in your prizes."; } else { msg = "So close!"; sub = "The claw came up empty. Try again?"; } }
      else { const t = D.tix ? D.tix(S) : Math.min(50, Math.floor(S.sc / D.per)); PLAY.tickets += t; best = Math.max(best, S.sc); msg = "GAME OVER"; sub = `Score ${Math.floor(S.sc)} · you won ${t} ticket${t === 1 ? "" : "s"}`; }
      g.fillStyle = "rgba(5,7,16,.72)"; g.fillRect(0, 0, 480, 360); g.fillStyle = "#ffffff"; g.textAlign = "center"; g.font = `800 34px ${FONT}`; g.fillText(msg, 240, 160); g.font = `600 16px ${FONT}`; g.fillText(sub, 240, 196); g.textAlign = "left";
      $("#gT").textContent = PLAY.tickets; $("#gEnd").hidden = false; $("#gA").onclick = start; $("#gX").onclick = closePlay; $("#gPz").onclick = openPrizes; $("#gA").focus(); tixShow(); };
    start(); }
  function openPrizes() { const draw = () => { openPlay(`<div class="phead"><b style="font-size:18px">Prize counter</b><span class="note"><b>${PLAY.tickets}</b> tickets · Esc to close</span></div>
      <div class="plist">${PRIZES.map(([nm, c], i) => `<div class="pl" style="grid-template-columns:1fr auto;align-items:center"><div><b>${nm}</b><br><span>${c} tickets</span></div><div class="acts"><button type="button" data-b="${i}" ${PLAY.tickets < c ? "disabled style=opacity:.45" : ""}>Get it</button></div></div>`).join("")}</div>
      <div class="lab">Your prizes</div><div class="plist">${PLAY.prizes.length ? PLAY.prizes.map(([nm], i) => `<div class="pl" style="grid-template-columns:1fr auto;align-items:center"><b>${nm}</b><div class="acts"><button type="button" data-h="${i}">Hold it</button></div></div>`).join("") : `<span class="note">Nothing yet. Win tickets on the cabinets, or try the claw machine.</span>`}</div>
      <div style="display:flex;justify-content:flex-end"><button class="btn alt" id="pzX" type="button">Done</button></div>`);
      $("#playCard").querySelectorAll("[data-b]").forEach((b) => (b.onclick = () => { const [nm, c, kind] = PRIZES[+b.dataset.b]; if (PLAY.tickets < c) return; PLAY.tickets -= c; PLAY.prizes.push([nm, kind]); toast(`You got the ${nm.toLowerCase()}!`, 2200); draw(); }));
      $("#playCard").querySelectorAll("[data-h]").forEach((b) => (b.onclick = () => { const [nm, kind, col] = PLAY.prizes[+b.dataset.h]; closePlay(); hold(kind, nm.toLowerCase(), { col }); toast(`Holding your ${nm.toLowerCase()}. R to give it a squeeze, G to put it away.`, 3200); }));
      $("#pzX").onclick = closePlay; tixShow(); }; draw(); }
  function useables() {
    const u = [];
    DOORS.forEach((d) => u.push({ x: d.x, y: d.y + (d.key === "golf" ? -0.2 : 1.0), r: 2.2, label: d.key === "golf" ? "Take the lift up" : d.key.startsWith("cabin") ? (d.key === "cabinBen" ? "Go into your cabin" : `Knock on ${d.name}`) : `Go into the ${d.name}`, act: () => enterDoor(d) }));
    u.push({ x: USHER.x, y: USHER.y + 1.0, r: 2.3, label: "Talk to the Usher", act: openUsher });
    u.push({ x: MAPB.x, y: MAPB.y + 1.0, r: 2.0, label: "Look at the map", act: () => openMenu("Map") });
    BENCHES.forEach((b) => u.push({ x: b.x, y: b.y - 0.8, r: 1.4, label: "Sit on the bench", act: () => sit(b) }));
    u.push({ x: 41.25, y: 1.0, r: 2.6, label: "Order an ice cream", act: openIce });
    Object.values(RIDES).forEach((r) => { const g = r.gate.in; u.push({ x: g[0] + Math.sin(g[2]) * 1.2, y: g[1] + Math.cos(g[2]) * 1.2, r: 2.0, label: `Ride ${r.name}`, act: () => rideAsk(r) }); });
    u.push({ x: 138, y: 3.4, r: 2.0, label: "Get a pretzel", act: () => toast("Hot pretzel! Carrying snacks around comes with the character update.") });
    return u;
  }
  let USE = null;
  function use() { if (P.ride) { leaveRide(); return; } if (P.sit) { stand(); return; } if (near) near.act(); }
  let entering = null;
  function enterDoor(d) {
    if (entering) return;
    entering = { d, t0: performance.now() };
    const msg = { skate: "Opening the Low Tide Skate Park…", bowl: "Opening Bayside Bowl…", lounge: "Opening the Harbor Lounge…", cinema: "Opening the Glowfin Cinema…", warehouse: "Opening the Big Crate Warehouse…", golf: "Going up to hole 1…", tailor: "Opening the Fin Tailor…" }[d.key] || `Opening ${d.name}…`;
    toast(msg + "", 2600);
  }
  function sit(b) { P.sit = b; P.x = b.x; P.y = b.y; P.eye = b.eye || 1.15; P.yaw = b.yaw != null ? b.yaw : Math.PI; P.pitch = b.pitch || 0.02; toast(b.msg || "Sitting on the bench. E or Esc to stand up.", 2600); }
  function stand() { if (!P.sit) return; const b = P.sit; if (b.back) { P.x = b.back[0]; P.y = b.back[1]; } else P.y = b.y - 0.9; P.sit = null; P.eye = 1.6; }
  // ---------- riding: walk up to an ENTRANCE, press E, and you're in a seat. Thrill rides keep you on till they stop. ----------
  const fadeEl = document.createElement("div"); fadeEl.style.cssText = "position:fixed;inset:0;background:#05070f;opacity:0;pointer-events:none;transition:opacity .35s ease;z-index:50"; document.body.appendChild(fadeEl);
  function fadeThen(fn) { fadeEl.style.opacity = "1"; setTimeout(() => { fn(); setTimeout(() => (fadeEl.style.opacity = "0"), 60); }, 380); }
  const near0 = (a, b) => { let d = (a - b) % (Math.PI * 2); if (d < -Math.PI) d += Math.PI * 2; if (d > Math.PI) d -= Math.PI * 2; return Math.abs(d); };
  const RIDES = {
    coaster: { name: "Riptide", thrill: true, wait: "The train is out on the track. Wait at the gate and you'll get the front seat when it's back.",
      seat: () => FAIR.coaster.seat, can: () => FAIR.coaster.phase === "load" && FAIR.coaster.t > 2, done: (r) => FAIR.coaster.laps > r.lap0, start: (r) => (r.lap0 = FAIR.coaster.laps) },
    drop: { name: "Sky Drop", thrill: true, wait: "The tower is mid-ride. You'll board when it's back down.",
      seat: () => FAIR.dropSeat, can: (t) => { const c = t % 16; return c > 11.3 && c < 15.2; }, done: (r, t) => r.el > 5 && (t % 16) > 11.3 },
    swing: { name: "Wave Swinger", thrill: true, wait: "The swings are flying. You'll get on when they stop.",
      seat: () => FAIR.swingSeat, can: (t) => { const c = t % 30; return c > 26.2 && c < 29.5; }, done: (r, t) => r.el > 6 && (t % 30) > 26.2 },
    ship: { name: "The Salty Fin", thrill: true, wait: "The ship is swinging. You'll board when it settles.",
      seat: () => FAIR.ship.seat, can: (t) => (t % 50) < 8.5, done: (r, t) => r.el > 12 && (t % 50) < 9 },
    ferris: { name: "Ferris Wheel", wait: "Waiting for an empty gondola to come round to the bottom.",
      seat: () => FAIR.fwFree().seat, can: () => !!FAIR.fwFree(true), done: (r) => r.el > 30 && FAIR.fwFree(true, r.g), start: (r) => (r.g = FAIR.fwFree(true) || FAIR.fwFree()) },
    carousel: { name: "Carousel", wait: "The carousel is turning. You'll hop on when it stops.", seat: () => FAIR.carSeat, can: (t) => (t % 70) > 61.5 && (t % 70) < 66.5, done: (r, t) => r.el > 10 && (t % 70) > 61.5 },
    bump: { name: "Bumper Cars", drive: true, seat: () => FAIR.bump.cars[0].seat, can: () => true, done: (r) => r.el > 120, start: () => { const c = FAIR.bump.cars[0]; c.parked = false; c.v = 0; } } };
  Object.entries(RIDES).forEach(([k, r]) => { r.key = k; r.gate = RIDE_GATES[k]; });

  // ================= round 11: people who queue, ride, get off and wander =================
  // Every rider on a ride is a real visitor. When a ride stops to load, its riders get off at the exit gate and walk away,
  // the people waiting at the entrance get on (their seats fill), and everyone else does little routines: snacks, games, another ride.
  const CROWD = { rides: {}, agents: [] };
  { const centre = (g) => { const a = g.in[2], mx = (g.in[0] + g.out[0]) / 2, my = (g.in[1] + g.out[1]) / 2; return [mx - Math.sin(a) * 7, my - Math.cos(a) * 7]; };
    const RK = ["drop", "carousel", "ferris", "ship", "swing", "coaster"];
    RK.forEach((k) => (CROWD.rides[k] = { key: k, c: centre(RIDE_GATES[k]), gate: RIDE_GATES[k], seats: [], line: [], was: false }));
    // the coaster's own centre is its station
    CROWD.rides.coaster.c = [-150, -12];
    scene.updateMatrixWorld(true); const wp = new T.Vector3();
    ALL_RIDERS.forEach((f) => { f.getWorldPosition(wp); const x = wp.x + 80, y = wp.z + 7; if (x > -53 && x < -35 && y > -24 && y < -7) return; // bumper cars keep their drivers
      let best = null, bd = 1e9; RK.forEach((k) => { const c = CROWD.rides[k].c, d = Math.hypot(x - c[0], y - c[1]); if (d < bd) { bd = d; best = k; } });
      let gond = null; if (best === "ferris") { let o = f.parent; while (o && !gond) { gond = FAIR.gond.find((g) => g.g === o) || null; o = o.parent; } }
      CROWD.rides[best].seats.push({ f, gond, who: null }); });
    // one visitor for every seat, plus extra people out on the midway
    const LOOKS = [0.75, 1, 1, 1, 0.75, 1, 1];
    const mk = (i) => { const sc = LOOKS[i % 7]; const g = friend(RC(i + 5), sc); g.visible = false; scene.add(g); return { g, sc, st: "idle", way: [], sp: 1.05 + (i % 5) * 0.08, lane: 3.8 + (i * 0.73) % 3.4, x: -60, y: 5, wait: 0, i }; };
    let n = 0; Object.values(CROWD.rides).forEach((R) => R.seats.forEach((S, j) => { const a = mk(n++); a.st = "ride"; a.ride = R; S.who = a; CROWD.agents.push(a); }));
    // seats with nobody assigned are people who leave the park when the ride stops (keeps the crowd light for slower TVs)
    Object.values(CROWD.rides).forEach((R) => R.seats.forEach((S) => { if (!S.who) S.ghost = true; }));
    for (let k = 0; k < 26; k++) { const a = mk(n++); a.x = -8 - ((k * 37) % 106); a.y = a.lane; a.g.visible = true; a.st = "idle"; a.wait = k * 0.7; CROWD.agents.push(a); } }
  const SNACK = [[-44, 1.9, Math.PI], [-52, 1.9, Math.PI], [-76, 1.9, Math.PI], [-14, 8.9, 0], [-42, 9.4, 0], [-50, 8.9, 0], [-84, 8.9, 0]];
  function crowdGo(a, pts, then) { a.way = pts.slice(); a.then = then; a.st = "walk"; }
  function viaLane(a, x, y) { const L = a.lane; return [[a.x, L], [x, L], [x, y]]; }
  function crowdPick(a) {
    const r = Math.floor(Math.random() * 100);
    if (r < 28) { const s = SNACK[(a.i + Math.floor(r / 3)) % SNACK.length], ox = ((a.i % 5) - 2) * 0.45; crowdGo(a, viaLane(a, s[0] + ox, s[1]), () => { a.st = "stand"; a.wait = 4 + (a.i % 4) * 1.5; a.face = s[2]; }); return; }
    if (r < 40) { const x = -6 - ((a.i * 13 + r * 7) % 108); crowdGo(a, viaLane(a, x, a.lane), () => { a.st = "stand"; a.wait = 2 + (r % 4); a.face = r % 2 ? 0 : Math.PI; }); return; }
    const keys = Object.keys(CROWD.rides).filter((k) => CROWD.rides[k].line.length < 10); keys.sort((p, q) => { const f = (k) => CROWD.rides[k].seats.filter((z) => !z.who).length - CROWD.rides[k].line.length * 1.5 + Math.random() * 4 - Math.abs(CROWD.rides[k].c[0] - a.x) / 12; return f(q) - f(p); }); const R = CROWD.rides[keys[0] || "carousel"];
    a.ride = R; R.line.push(a); const slot = R.line.length - 1, p = crowdSlot(R, slot);
    const g = R.gate.in; let pts;
    if (R.key === "coaster") pts = [[a.x, a.lane], [-119.5, a.lane], [-119.5, g[1]], p]; else pts = [[a.x, a.lane], [p[0], a.lane], p];
    crowdGo(a, pts, () => { a.st = "line"; }); }
  function crowdSlot(R, i) { const g = R.gate.in, a = g[2], sx = Math.sin(a), sy = Math.cos(a); return [g[0] + sx * (0.9 + i * 0.75) + (i % 2 ? 0.12 : -0.12) * sy, g[1] + sy * (0.9 + i * 0.75)]; }
  function crowdShuffle(R) { R.line.forEach((a, i) => { const p = crowdSlot(R, i); if (a.st === "line" || a.st === "walk" && a.then && a.way.length <= 1) { a.way = [p]; a.st = "walk"; a.then = () => { a.st = "line"; }; } }); }
  function crowdUnload(R, only) { const o = R.gate.out, oa = o[2];
    R.seats.forEach((S) => { if (only && S.gond !== only) return; if (S.ghost && S.f.visible) { S.f.visible = false; S.ghost = false; return; } if (!S.who) return; const a = S.who; S.who = null; S.f.visible = false;
      a.x = o[0] + Math.sin(oa) * 0.9; a.y = o[1] + Math.cos(oa) * 0.9; a.g.visible = true; a.st = "idle"; a.wait = 0.3 + Math.random() * 1.2; a.ride = null;
      if (R.key === "coaster") { crowdGo(a, [[-119.5, a.y], [-119.5, a.lane]], () => { a.st = "idle"; a.wait = 1; }); } else crowdGo(a, [[a.x + Math.sin(oa) * 1.2, a.y + Math.cos(oa) * 1.2], [a.x, a.lane]], () => { a.st = "idle"; a.wait = 0.5; }); }); }
  function crowdBoard(R, only, max) { let n = 0;
    while (n < (max || 99)) { const a = R.line.slice(0, 4).find((q) => q.st === "line"); if (!a) break; const S = R.seats.find((q) => !q.who && (!only || q.gond === only)); if (!S) break; R.line.splice(R.line.indexOf(a), 1); S.who = a; S.ghost = false; S.f.visible = true; a.g.visible = false; a.st = "ride"; n++; }
    if (n) crowdShuffle(R); }
  function crowdFrame(t, dt) {
    dt = Math.min(dt, 0.25);
    // ride load windows: unload on the way in, board while the window is open
    Object.values(CROWD.rides).forEach((R) => {
      if (R.key === "ferris") { const g = FAIR.gond.find((q) => { let d = (q.a + (FAIR.fwTh || 0) + Math.PI / 2) % (Math.PI * 2); if (d < 0) d += Math.PI * 2; return d < 0.16 || d > Math.PI * 2 - 0.04; });
        if (g && g !== R.at) { R.at = g; crowdUnload(R, g); } if (g) crowdBoard(R, g); else R.at = null; return; }
      const open = R.key === "coaster" ? FAIR.coaster.phase === "load" && FAIR.coaster.t > 1 : RIDES[R.key].can(t);
      if (open && !R.was) { crowdUnload(R); R.boardAt = t + 1.4; }
      if (open && t > R.boardAt) { crowdBoard(R, null, 2); R.boardAt = t + 0.25; }
      // when the ride sets off, any seats nobody queued for are taken by people who came straight in from the side gate, so rides never run empty
      if (!open && R.was) { const empty = R.seats.filter((q) => !q.who && !q.f.visible), want = Math.floor(R.seats.length * 0.8) - R.seats.filter((q) => q.f.visible).length; empty.sort(() => Math.random() - 0.5).slice(0, Math.max(0, want)).forEach((q) => { q.f.visible = true; q.ghost = true; }); }
      R.was = open; });
    CROWD.agents.forEach((a) => {
      if (a.st === "ride") return;
      if (a.st === "idle" || a.st === "stand") { a.wait -= dt; if (a.st === "stand" && a.face !== undefined) a.g.rotation.y += (((a.face - a.g.rotation.y + Math.PI * 3) % (Math.PI * 2)) - Math.PI) * Math.min(1, dt * 4); poseWalk(a.g, 0, 0); if (a.wait <= 0) { a.face = undefined; crowdPick(a); } }
      else if (a.st === "line") { const R = a.ride, i = R.line.indexOf(a), g = R.gate.in; const ty = Math.atan2(-Math.sin(g[2]), -Math.cos(g[2])); a.g.rotation.y += (((ty - a.g.rotation.y + Math.PI * 3) % (Math.PI * 2)) - Math.PI) * Math.min(1, dt * 4); poseWalk(a.g, 0, 0); if (i < 0) a.st = "idle"; }
      else if (a.st === "walk") { const w = a.way[0]; if (!w) { a.st = "idle"; if (a.then) { const f = a.then; a.then = null; f(); } }
        else { const dx = w[0] - a.x, dy = w[1] - a.y, d = Math.hypot(dx, dy), step = a.sp * dt; if (d <= step) { a.x = w[0]; a.y = w[1]; a.way.shift(); if (!a.way.length) { a.st = "idle"; const f = a.then; a.then = null; if (f) f(); } }
          else { a.x += dx / d * step; a.y += dy / d * step; const ty = Math.atan2(dx, dy); a.g.rotation.y += (((ty - a.g.rotation.y + Math.PI * 3) % (Math.PI * 2)) - Math.PI) * Math.min(1, dt * 8); a.ph = (a.ph || 0) + step * 3.4; poseWalk(a.g, a.ph, 0.6); } } }
      a.g.position.set(WX(a.x), groundH(a.x, a.y) + (a.st === "walk" ? Math.abs(Math.sin((a.ph || 0))) * 0.025 : 0), WZ(a.y)); }); }
  function rideAsk(r) {
    if (r.can(performance.now() / 1000)) { board(r); return; }
    P.queue = r; toast(r.wait, 4200);
  }
  function board(r) { P.queue = null; fadeThen(() => { const ride = { r, seat: r.seat(), el: 0, yaw0: P.yaw }; if (r.start) r.start(ride); if (ride.r.key === "ferris") ride.seat = ride.g.seat; P.ride = ride; P.yaw = 0; P.pitch = -0.05;
    toast(r.drive ? "Drive with W A S D (or the arrows). Bump into everyone! E to get out." : r.thrill ? `Hold on! ${r.name} lets you off when it stops.` : `Enjoy the ${r.name}! E or Esc to get off.`, 3600); }); }
  function leaveRide(force) { const ride = P.ride; if (!ride) return; if (ride.r.thrill && !force) { toast(`No getting off mid-ride! ${ride.r.name} lets you off when it stops.`, 2600); return; }
    fadeThen(() => { const o = ride.r.gate.out; P.ride = null; const a = o[2]; P.x = o[0] + Math.sin(a) * 1.3; P.y = o[1] + Math.cos(a) * 1.3; P.yaw = a + Math.PI; P.pitch = -0.02; if (ride.r.key === "bump") { const c = FAIR.bump.cars[0]; c.parked = true; c.v = 0; }
      toast(`Thanks for riding ${ride.r.name}!`, 2200); }); P.ride = Object.assign(ride, { leaving: true }); }
  const qv = new T.Quaternion(), ev = new T.Euler(0, 0, 0, "YXZ"), pv = new T.Vector3();
  function rideFrame(dt, t) {
    const R = P.ride; if (!R) return false; R.el += dt;
    if (!R.leaving && R.r.done(R, t)) leaveRide(true);
    R.seat.updateWorldMatrix(true, false); R.seat.getWorldPosition(pv); R.seat.getWorldQuaternion(qv);
    camera.position.copy(pv); ev.set(P.pitch, P.yaw, 0); camera.quaternion.copy(qv).multiply(new T.Quaternion().setFromEuler(ev));
    return true;
  }
  function queueFrame(t) { if (!P.queue) return; const g = P.queue.gate.in; if (Math.hypot(P.x - g[0], P.y - g[1]) > 5) { toast("You left the line.", 1800); P.queue = null; return; } if (P.queue.can(t)) board(P.queue); }
  // standing on raised floors (the coaster platform and its ramp)
  function groundH(x, y) { if (x < 146.6 && x > 103 && y > 18 && y < 42) return x > 141 ? -1.8 * Math.min(1, (146.05 - x) / 5) : -1.8; if (y > -15.0 && y < -12.85 && x > -160 && x < -132) return x < -136 ? 1.05 : Math.max(0, (-132 - x) / 4 * 1.05); return 0; }

  // ---------- the Usher: where to? and the fin trail ----------
  function openUsher() {
    uiOpen = true; if (document.pointerLockElement) document.exitPointerLock();
    const L = $("#uList"); L.textContent = "";
    DEST.forEach((d, i) => { const b = document.createElement("button"); b.type = "button"; b.className = "row"; const s1 = document.createElement("span"); s1.textContent = d.label; const s2 = document.createElement("small"); s2.textContent = d.sub; b.append(s1, s2); b.onclick = () => { closeUsher(); trailTo(d); }; L.append(b); });
    $("#usher").hidden = false; L.firstChild && L.firstChild.focus();
  }
  function closeUsher() { $("#usher").hidden = true; uiOpen = false; stage.focus(); }
  const TRAIL = { g: new T.Group(), fins: [], dest: null }; scene.add(TRAIL.g);
  const finGeo = new T.ConeGeometry(0.22, 0.5, 4); finGeo.rotateX(Math.PI / 2);
  function trailTo(d) {
    TRAIL.fins.forEach((f) => TRAIL.g.remove(f)); TRAIL.fins = []; TRAIL.dest = d;
    const lane = 8.2, pts = [[P.x, P.y]];
    if (d.key === "golf") { pts.push([P.x, lane], [150, lane], [150, d.y]); } else { pts.push([P.x, lane], [d.x, lane], [d.x, d.y + 0.6]); }
    let carry = 0;
    for (let i = 0; i < pts.length - 1; i++) {
      const [x1, y1] = pts[i], [x2, y2] = pts[i + 1], L = Math.hypot(x2 - x1, y2 - y1); if (L < 0.01) continue;
      for (let s = 1.4 - carry; s < L; s += 1.4) {
        const x = x1 + (x2 - x1) * s / L, y = y1 + (y2 - y1) * s / L;
        const m = new T.Mesh(finGeo, new T.MeshBasicMaterial({ color: "#3FE0E8", transparent: true, opacity: 0.95, toneMapped: false }));
        m.position.set(WX(x), 0.18, WZ(y)); m.rotation.y = Math.atan2(-(x2 - x1), -(y2 - y1)) + Math.PI; m.userData = { x, y, k: TRAIL.fins.length }; TRAIL.g.add(m); TRAIL.fins.push(m);
        carry = L - s;
      }
    }
    toast(`Follow the glowing fins to ${d.label}.`, 3200);
  }
  function trailFrame(t) {
    if (!TRAIL.dest) return;
    TRAIL.fins.forEach((f) => { const u = f.userData; const dd = Math.hypot(u.x - P.x, u.y - P.y); f.position.y = 0.18 + Math.sin(t * 3 - u.k * 0.5) * 0.06; f.material.opacity = dd < 1.2 ? Math.max(0, f.material.opacity - 0.08) : f.material.opacity; f.visible = f.material.opacity > 0.02; });
    if (Math.hypot(TRAIL.dest.x - P.x, TRAIL.dest.y - P.y) < 2.4) { toast(`Here's ${TRAIL.dest.label}!`, 2200); TRAIL.dest = null; TRAIL.fins.forEach((f) => TRAIL.g.remove(f)); TRAIL.fins = []; }
  }

  // ---------- the Tab menu ----------
  const TABS = ["Map", "People", "Look", "Scores", "Settings"];
  function openMenu(tab) {
    uiOpen = true; if (document.pointerLockElement) document.exitPointerLock(); Object.keys(keys).forEach((k) => (keys[k] = 0));
    const tb = $("#tabs"); tb.textContent = "";
    TABS.forEach((s) => { const b = document.createElement("button"); b.type = "button"; b.className = "tab" + (s === tab ? " on" : ""); b.textContent = s; b.onclick = () => openMenu(s); tb.append(b); });
    const mb = $("#mBody"); mb.textContent = "";
    if (tab === "Map") {
      mb.innerHTML = `<div class="mbody"><canvas id="mapc" width="1024" height="640"></canvas><div class="plist" id="plist"></div></div>`;
      drawMapBoard($("#mapc").getContext("2d"), 1024, 640);
      const g = $("#mapc").getContext("2d"), sx = 1024 / 186; g.fillStyle = "#fff"; g.beginPath(); g.arc((P.x + 4) * sx, 640 * (0.52 + Math.min(14, P.y) / 14 * 0.1), 10, 0, 7); g.fill();
      DEST.filter((d) => d.key !== "fountain").forEach((d) => {
        const who = PEOPLE.filter((p) => insideOf(p) === d.key).map((p) => p.n);
        const el = document.createElement("div"); el.className = "pl";
        const b1 = document.createElement("b"); b1.textContent = d.label; const s1 = document.createElement("span"); s1.textContent = d.sub + (who.length ? ` · ${who.join(", ")} inside` : "");
        const acts = document.createElement("div"); acts.className = "acts";
        const w = document.createElement("button"); w.type = "button"; w.textContent = "Walk there"; w.onclick = () => { closeMenu(); trailTo(d); };
        const j = document.createElement("button"); j.type = "button"; j.className = "alt"; j.textContent = "Jump there"; j.onclick = () => { closeMenu(); stand(); P.x = d.x; P.y = d.key === "golf" ? d.y - 1.2 : 4.0; P.yaw = d.key === "golf" ? Math.PI : 0; P.pitch = 0.05; };
        acts.append(w, j); el.append(b1, s1, acts); $("#plist").append(el);
      });
    } else if (tab === "People") {
      mb.innerHTML = `<div class="mbody"><div class="plist" id="pp"></div><div class="plist"><b style="color:#FFD84A">Host tools</b><span class="note">Everyone walks between places on their own. The host can bring everyone somewhere, lock screens and turn popcorn off with the gear button at the top.</span></div></div>`;
      if (!PEOPLE.length) { const e0 = document.createElement("p"); e0.className = "note"; e0.textContent = "Nobody else is here yet. Share the lobby code so friends can walk in."; $("#pp").append(e0); }
      PEOPLE.forEach((p) => { const el = document.createElement("div"); el.className = "pl"; const b = document.createElement("b"); b.textContent = p.n; b.style.color = p.col; const s = document.createElement("span"); s.textContent = p.sit ? "On a bench by the water" : insideOf(p) ? "Big Crate Warehouse" : "Walking the boardwalk"; const acts = document.createElement("div"); acts.className = "acts"; const gbtn = document.createElement("button"); gbtn.type = "button"; gbtn.textContent = "Go to"; gbtn.onclick = () => { closeMenu(); stand(); P.x = p.x; P.y = Math.min(11, p.y + 2.2); P.yaw = 0; }; acts.append(gbtn); el.append(b, s, acts); $("#pp").append(el); });
    } else if (tab === "Settings") {
      mb.innerHTML = `<div class="set"><label>Mouse speed<input type="range" id="sMouse" min="0.4" max="2" step="0.1" value="${mouseK}"></label><label>Field of view<input type="range" id="sFov" min="60" max="90" step="1" value="${camera.fov}"></label><span class="note">Text size, head bob, invert and Change keys come with the comfort settings in a later update.</span></div>`;
      $("#sMouse").oninput = (e) => { mouseK = +e.target.value; }; $("#sFov").oninput = (e) => { camera.fov = +e.target.value; camera.updateProjectionMatrix(); };
    } else {
      const p = document.createElement("p"); p.className = "note"; p.textContent = tab === "Look" ? "Body, hat, glasses and colour, with a big preview. Comes with the character update (also at the Fin Tailor)." : "Best scores for every game, with a full 18-hole golf card. Comes with the Lounge games and Rooftop Golf updates."; mb.append(p);
    }
    $("#menu").hidden = false;
  }
  function closeMenu() { $("#menu").hidden = true; uiOpen = false; stage.focus(); }

  // ---------- a short guided tour ----------
  let tour = null;
  const TOUR = [[80, 11, 0.4, "The fountain: everyone starts here. The Usher and the map are right behind it."], [60, 7, 0.0, "The Glowfin Cinema. Movies, the poster wall and hide and seek."], [36, 10.5, -1.2, "Benches all along the water."],
    [29.5, 6, 0.0, "The Big Crate Warehouse. Hide and seek, prop hunt and kart races."], [100, 7, 0.0, "The Harbor Lounge. Pool, darts, cards and the jukebox."], [129, 7, 0.0, "The Fin Tailor, to change how you look."], [155, 7, 0.2, "The cabins. One each, yours to decorate."], [150, 20, Math.PI, "The pier and the lighthouse. The lift goes up to Rooftop Golf."], [4, 10, Math.PI / 2, "The fairground past the end: a Ferris wheel, a carousel and game booths."], [80, 12.5, Math.PI, "And the view. Enjoy the walk!"]];
  function startTour() { stand(); tour = { i: 0, t: 0 }; toast(TOUR[0][3], 4000); }
  function tourFrame(dt) {
    if (!tour) return; const [tx, ty, tyaw, line] = TOUR[tour.i];
    const dx = tx - P.x, dy = ty - P.y, d = Math.hypot(dx, dy);
    if (d > 0.4) { const sp = Math.min(d, 9 * dt); P.x += dx / d * sp; P.y += dy / d * sp; const want = Math.atan2(-dx, -dy); P.yaw += angleDiff(want, P.yaw) * Math.min(1, dt * 3); }
    else { P.yaw += angleDiff(tyaw, P.yaw) * Math.min(1, dt * 2.5); tour.t += dt; if (tour.t > 3.4) { tour.i++; tour.t = 0; if (tour.i >= TOUR.length) { tour = null; return; } toast(TOUR[tour.i][3], 4000); } }
  }
  const angleDiff = (a, b) => { let d = a - b; while (d > Math.PI) d -= Math.PI * 2; while (d < -Math.PI) d += Math.PI * 2; return d; };

  // ---------- sound: waves on the shore ----------
  const SND = { on: false, ctx: null };
  function sound(on) {
    SND.on = on; $("#cSound").setAttribute("aria-pressed", String(on));
    if (on && !SND.ctx) { const AC = window.AudioContext || window.webkitAudioContext; if (!AC) return; const a = SND.ctx = new AC();
      const len = a.sampleRate * 4, buf = a.createBuffer(1, len, a.sampleRate), d = buf.getChannelData(0); let last = 0; for (let i = 0; i < len; i++) { last = (last + 0.02 * (Math.random() * 2 - 1)) / 1.02; d[i] = last * 3.5; }
      const src = a.createBufferSource(); src.buffer = buf; src.loop = true; const f = a.createBiquadFilter(); f.type = "lowpass"; f.frequency.value = 600; const g = a.createGain(); g.gain.value = 0.0; SND.g = g;
      const lfo = a.createOscillator(), lg = a.createGain(); lfo.frequency.value = 0.11; lg.gain.value = 0.25; lfo.connect(lg); lg.connect(g.gain); lfo.start();
      src.connect(f); f.connect(g); g.connect(a.destination); src.start(); }
    if (SND.ctx) { if (on) SND.ctx.resume(); SND.g.gain.setTargetAtTime(on ? 0.45 : 0, SND.ctx.currentTime, 0.4); }
  }

  // ---------- buttons ----------
  function begin(withTour) { started = true; $("#start").hidden = true; stage.focus(); if (withTour) startTour(); else if (stage.requestPointerLock) lockMouse(); }
  $("#go").onclick = () => begin(false); $("#go2").onclick = () => begin(true);
  $("#cTour").onclick = () => { if (!started) begin(true); else startTour(); };
  $("#cSound").onclick = () => sound(!SND.on);
  $("#cLook").onclick = () => { pretty = !pretty; $("#cLook").textContent = "Look: " + (pretty ? "Pretty" : "Fast"); setPR(); resize(); lights.forEach((l, i) => (l.visible = pretty || i % 2 === 0)); PERF.reset(); };
  $("#cFull").onclick = () => { const a = $("#app"); if (document.fullscreenElement) document.exitFullscreen().catch(() => {}); else if (a.requestFullscreen) a.requestFullscreen().catch(() => toast("Full screen isn't allowed here.")); };

  // ---------- speed: bake everything that never moves into a few big meshes ----------
  // Watches every mesh for a few frames. Pieces that keep the same place (relative to whatever carries them, like a
  // ride's spinning part) and the same colour get merged per material and per 40 m area, with their colour baked into
  // the vertices. Thousands of draw calls become a few hundred, which is what weak TVs choke on.
  // round 10: back-yard lamps behind the shops, so the lawns between the boardwalk and the town aren't dark
  { const free = (x, y) => !SOL.some((q) => x > q[0] - 1.2 && x < q[2] + 1.2 && y > q[1] - 1.2 && y < q[3] + 1.2);
    let k = 0; for (let x = 8; x <= 174; x += 15) { if (x > 66 && x < 94) continue; const y = k++ % 2 ? -12 : -21; if (!free(x, y)) continue; lamp(x, y, 3.6); plate(pool2, x, y, 0.03, 10, 10, { alpha: true, floor: true, add: true }); } }

  // ================= round 11: mountains round the edges, road tunnels, more to look at in the background =================
  { const N3 = (x, y, sd) => Math.sin(x * 0.021 + sd) * 0.5 + Math.sin(x * 0.047 + y * 0.03 + sd * 2.1) * 0.3 + Math.sin(x * 0.11 - y * 0.07 + sd * 3.3) * 0.14 + Math.sin(x * 0.23 + y * 0.19 + sd) * 0.06;
    // a mountain range along a line: steep at the near edge, peaks and saddles along its length, forest low down, bare rock and moonlit snow up top
    function range(x1, y1, x2, y2, depth, hmax, sd, nearSide) {
      const Lr = Math.hypot(x2 - x1, y2 - y1), ux = (x2 - x1) / Lr, uy = (y2 - y1) / Lr, nx = -uy, ny = ux, SU = Math.round(Lr / 8), SV = 30, pos = [], col = [], idx = [];
      const cF = new T.Color("#16241a"), cR = new T.Color("#2e323c"), cS = new T.Color("#9aa6bd"), c = new T.Color();
      for (let i = 0; i <= SU; i++) for (let j = 0; j <= SV; j++) { const u = i / SU * Lr, v = (j / SV - 0.5) * depth, a = Math.abs(v) / (depth / 2);
        // near side (facing the park) is steeper; far side rolls away
        const side = v * nearSide > 0 ? Math.pow(Math.max(0, 1 - a), 0.55) : Math.pow(Math.max(0, 1 - a), 1.2);
        const endF = Math.min(1, Math.min(u, Lr - u) / 60), n = N3(u, v, sd), h = -3 + (hmax * (0.62 + 0.38 * n) * side + Math.max(0, n) * 12 * side) * (0.35 + 0.65 * endF);
        const x = x1 + ux * u + nx * v, y = y1 + uy * u + ny * v; pos.push(WX(x), h, WZ(y));
        const rock = Math.min(1, Math.max(0, (h - 22) / 26)), snow = Math.min(1, Math.max(0, (h - 64) / 14)); c.copy(cF).lerp(cR, rock).lerp(cS, snow); col.push(c.r, c.g, c.b); }
      for (let i = 0; i < SU; i++) for (let j = 0; j < SV; j++) { const a = i * (SV + 1) + j, b = a + SV + 1; idx.push(a, b, a + 1, b, b + 1, a + 1); }
      const geo = new T.BufferGeometry(); geo.setAttribute("position", new T.Float32BufferAttribute(pos, 3)); geo.setAttribute("color", new T.Float32BufferAttribute(col, 3)); geo.setIndex(idx); geo.computeVertexNormals();
      const m = new T.Mesh(geo, new T.MeshLambertMaterial({ vertexColors: true, side: T.DoubleSide })); scene.add(m); return m; }
    range(-367, 90, -367, -420, 150, 95, 1.3, 1);      // west: closes off the land past the coaster and runs out into the sea as a headland
    range(588, 90, 588, -420, 150, 85, 4.1, -1);       // east: past the end of the beach
    range(-450, -330, 670, -330, 150, 110, 2.7, 1);    // south: behind the town hills

    // road tunnels: stone portals at both ends of the town road, lamps, the cars drive in and out of them
    const RY1 = -38.5, RY2 = -31.5, stoneT = tex(256, 256, (g) => { g.fillStyle = "#4a4650"; g.fillRect(0, 0, 256, 256); for (let r = 0; r < 10; r++) for (let k = 0; k < 6; k++) { g.fillStyle = `hsl(${30 + ((r + k) % 4) * 8},6%,${30 + ((r * 3 + k * 7) % 6) * 3}%)`; g.fillRect(k * 46 + (r % 2) * 22 - 22, r * 26 + 2, 43, 22); } });
    [[-297, 1]].forEach(([px, f]) =>   /* round 15: the east tunnel is gone, the road ends in the jungle gate */ { const g = new T.Group(); g.position.set(WX(px), 0, WZ((RY1 + RY2) / 2)); g.rotation.y = f > 0 ? Math.PI / 2 : -Math.PI / 2; scene.add(g);
      const sm = new T.MeshLambertMaterial({ map: stoneT }), dk = new T.MeshBasicMaterial({ color: "#05060a" });
      const B = (w, h, d, x, y, z, m) => { const o = new T.Mesh(new T.BoxGeometry(w, h, d), m); o.position.set(x, y, z); g.add(o); return o; };
      // the dark mouth, an arch on top, the face of stone around it and wing walls holding back the slope
      B(10.4, 6.2, 0.2, 0, 3.1, -0.6, dk); const arch = new T.Mesh(new T.CylinderGeometry(5.2, 5.2, 0.2, 24, 1, false, 0, Math.PI), dk); arch.rotation.set(Math.PI / 2, 0, -Math.PI / 2); arch.position.set(0, 6.2, -0.6); g.add(arch);
      B(6, 16, 3, -8.2, 8, -1.5, sm); B(6, 16, 3, 8.2, 8, -1.5, sm); B(10.4, 4.6, 3, 0, 13.7, -1.5, sm);
      const ring = new T.Mesh(new T.TorusGeometry(5.6, 0.45, 6, 24, Math.PI), sm); ring.position.set(0, 6.2, 0.1); g.add(ring);
      { const sh = new T.Shape(); sh.moveTo(0, 0); sh.lineTo(13, 0); sh.lineTo(0, 9.5); sh.lineTo(0, 0); const wg = new T.ExtrudeGeometry(sh, { depth: 1.4, bevelEnabled: false }); [-1, 1].forEach((sd) => { const w = new T.Mesh(wg, sm); w.rotation.y = -Math.PI / 2; w.position.set(sd * 5.4 + (sd > 0 ? 0 : -1.4), 0, 0); g.add(w); }); }
      // the tunnel tube inside (so you see a lit road going in, not a black wall)
      for (let k = 0; k < 6; k++) { const L1 = new T.Mesh(new T.SphereGeometry(0.16, 8, 6), glow("#ffc77a")); L1.position.set(-4.95, 5.0, -2 - k * 3); g.add(L1); const L2 = L1.clone(); L2.position.x = 4.95; g.add(L2); }
      B(10.4, 0.2, 20, 0, 6.3, -10.6, lam("#22232a")); B(0.3, 6.2, 20, -5.2, 3.1, -10.6, lam("#3a3840")); B(0.3, 6.2, 20, 5.2, 3.1, -10.6, lam("#3a3840")); B(10.4, 6.4, 0.3, 0, 3.2, -20.4, dk);
      const nm = new T.Mesh(new T.PlaneGeometry(6, 1.1), new T.MeshBasicMaterial({ map: textTex([[f > 0 ? "WEST HEADLAND TUNNEL" : "EAST CAPE TUNNEL", 82, "#ffffff", 800, 0.55]], { w: 1024, h: 180, bg: "#1d5a3a", border: "#ffffff", bw: 8 }), toneMapped: false })); nm.position.set(0, 13.9, 0.05); g.add(nm);
      [-6, 6].forEach((x) => { const lp = new T.Mesh(new T.SphereGeometry(0.28, 10, 8), glow("#ffdca0")); lp.position.set(x, 9.0, 0.4); g.add(lp); const h = new T.Sprite(new T.SpriteMaterial({ map: haloT, color: "#ffcf8a", transparent: true, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false, opacity: 0.6 })); h.position.copy(lp.position); h.scale.set(3, 3, 1); g.add(h); });
      plate(pool2, px + f * 6, (RY1 + RY2) / 2, 0.03, 12, 12, { alpha: true, floor: true, add: true }); });
    // the road and sidewalks carry on right up to the mouths; grass verges and a guard rail by the west portal
    box(-300, RY1 - 2.4, -297, RY2 + 2.2, -0.3, 0.01, lam("#2a2c31"));

    // a pine forest between the town and the hills, darker trees climbing the slopes
    { let sd = 9; const rr = () => { sd = (sd * 16807) % 2147483647; return (sd - 1) / 2147483646; };
      const N = 1400, cone = new T.ConeGeometry(1, 1, 7); cone.translate(0, 0.5, 0); const trunk = new T.CylinderGeometry(0.12, 0.16, 1, 5); trunk.translate(0, 0.5, 0);
      const cm = new T.InstancedMesh(cone, new T.MeshLambertMaterial({ color: "#1a3a24", emissive: "#040a06" }), N), tm = new T.InstancedMesh(trunk, lam("#3a2a1c"), N), d = new T.Object3D(), cc = new T.Color(); let k = 0;
      while (k < N) { const x = -290 + rr() * 800, y = -67 - rr() * 181; if (Math.abs(x + 150) < 14 && y > -100) continue; if (x > -116 && x < -72 && y > -72) continue; const h = 5 + rr() * 7, base = Math.max(0, (-60 - y) * 0.06 * (0.6 + 0.4 * Math.sin(x * 0.03)));
        d.position.set(WX(x), base + 1.2, WZ(y)); d.scale.set(h * 0.32, h, h * 0.32); d.rotation.y = rr() * 6; d.updateMatrix(); cm.setMatrixAt(k, d.matrix); cc.setHSL(0.33 + rr() * 0.06, 0.4, 0.12 + rr() * 0.08); cm.setColorAt(k, cc);
        d.position.set(WX(x), base - 0.2, WZ(y)); d.scale.set(1, 1.6, 1); d.updateMatrix(); tm.setMatrixAt(k, d.matrix); k++; }
      scene.add(cm, tm); }
    // a water tower on the hill with the town name, two radio masts with blinking red lights, a row of wind turbines on the far ridge
    { const wx = -150, wy = -85, top = 16; const steel = lam("#9aa2ae");
      for (let k = 0; k < 4; k++) { const a = k / 4 * Math.PI * 2 + 0.4; beam([wx + Math.cos(a) * 3.2, wy + Math.sin(a) * 3.2, 0], [wx + Math.cos(a) * 1.6, wy + Math.sin(a) * 1.6, top], 0.18, "#9aa2ae"); }
      for (let h = 3; h < top; h += 4.5) { const r = 3.2 - (h / top) * 1.6; const ring = new T.Mesh(new T.TorusGeometry(r, 0.07, 4, 16), steel); ring.rotation.x = Math.PI / 2; ring.position.set(WX(wx), h, WZ(wy)); G.add(ring); }
      cyl(wx, wy, top, top + 7, 4.6, 4.6, "#d8dde6", 24); const cap = new T.Mesh(new T.ConeGeometry(4.9, 2.4, 24), lam("#b8c0cc")); cap.position.set(WX(wx), top + 8.2, WZ(wy)); G.add(cap);
      const nt = textTex([["GLOWFIN BAY", 120, "#16a7b4", 900, 0.55]], { w: 1024, h: 200, bg: "#d8dde6" }); const band = new T.Mesh(new T.CylinderGeometry(4.65, 4.65, 2.2, 24, 1, true, -0.9, 1.8), new T.MeshLambertMaterial({ map: nt, emissive: "#202a30" })); band.position.set(WX(wx), top + 3.8, WZ(wy)); band.rotation.y = 0; G.add(band);
      const fl = new T.SpotLight("#ffe9c0", 1.4, 40, 0.5, 0.6); fl.position.set(WX(wx), top - 4, WZ(wy + 10)); fl.target.position.set(WX(wx), top + 4, WZ(wy)); scene.add(fl, fl.target); }
    TOWN.blink = [];
    [[-120, -205, 70], [260, -215, 82]].forEach(([x, y, h]) => { for (let k = 0; k < 3; k++) { const a = k / 3 * Math.PI * 2; beam([x + Math.cos(a) * 1.4, y + Math.sin(a) * 1.4, 0], [x + Math.cos(a) * 0.3, y + Math.sin(a) * 0.3, h], 0.12, "#c8cdd6"); }
      for (let z = 8; z < h; z += 8) { const ring = new T.Mesh(new T.TorusGeometry(1.4 - 1.1 * z / h, 0.05, 3, 3), lam("#c8cdd6")); ring.rotation.x = Math.PI / 2; ring.position.set(WX(x), z, WZ(y)); G.add(ring); }
      [h * 0.5, h].forEach((z) => { const b = new T.Mesh(new T.SphereGeometry(0.6, 8, 6), new T.MeshBasicMaterial({ color: "#ff2020", toneMapped: false })); b.position.set(WX(x), z + 0.5, WZ(y)); b.userData.dyn = true; scene.add(b); const hl = new T.Sprite(new T.SpriteMaterial({ map: haloT, color: "#ff3030", transparent: true, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false })); hl.scale.set(7, 7, 1); hl.position.copy(b.position); scene.add(hl); TOWN.blink.push(b, hl); }); });
    TOWN.fans = [];
    [[-230, -305], [-185, -308], [-140, -310], [-95, -304], [-50, -300]].forEach(([x, y], k) => { const base = 46 + (k % 2) * 6, h = base + 34; cyl(x, y, base - 4, h, 0.7, 1.3, "#dfe4ea", 10);
      const hub = new T.Group(); hub.position.set(WX(x), h, WZ(y + 1.6)); scene.add(hub); const nac = new T.Mesh(new T.BoxGeometry(1.6, 1.6, 4), lam("#dfe4ea")); nac.position.set(WX(x), h, WZ(y)); G.add(nac);
      for (let b = 0; b < 3; b++) { const bl = new T.Mesh(new T.BoxGeometry(1.0, 16, 0.3), lam("#eef1f5")); bl.geometry.translate(0, 8, 0); bl.rotation.z = b / 3 * Math.PI * 2; bl.userData.dyn = true; hub.add(bl); }
      hub.rotation.y = 0; const tip = new T.Mesh(new T.SphereGeometry(0.5, 6, 5), new T.MeshBasicMaterial({ color: "#ff2020", toneMapped: false })); tip.position.set(WX(x), h + 1.1, WZ(y)); scene.add(tip); TOWN.blink.push(tip); TOWN.fans.push({ hub, sp: 0.5 + k * 0.07 }); });
    // a parking lot by the coaster with parked cars under lamps, and a picnic lawn by the west tunnel
    { box(-296, -28, -240, -6, -0.6, 0.02, lam("#2b2d33")); for (let x = -294; x < -240; x += 3.2) { box(x, -27.6, x + 0.12, -22, 0.02, 0.03, lam("#d8d4c8")); box(x, -12, x + 0.12, -6.4, 0.02, 0.03, lam("#d8d4c8")); }
      let s3 = 4; const r3 = () => { s3 = (s3 * 16807) % 2147483647; return (s3 - 1) / 2147483646; };
      const CC = ["#c8202c", "#2a6fd6", "#e8e2d0", "#2f8f4e", "#ffd84a", "#7a4fb0", "#1d1e24", "#8a8f98"];
      for (let x = -292.4; x < -242; x += 3.2) [[-24.8, -Math.PI / 2], [-9.2, Math.PI / 2]].forEach(([y, a]) => { if (r3() < 0.3) return; const c = CC[Math.floor(r3() * CC.length)];
        const g = new T.Group(); g.position.set(WX(x), 0.02, WZ(y)); g.rotation.y = a; G.add(g); const bd = new T.Mesh(new T.BoxGeometry(4.0, 0.7, 1.75), lam(c)); bd.position.y = 0.58; g.add(bd); const tp = new T.Mesh(new T.BoxGeometry(2.1, 0.58, 1.55), lam(c)); tp.position.set(-0.2, 1.2, 0); g.add(tp); const gl = new T.Mesh(new T.BoxGeometry(2.16, 0.38, 1.59), lam("#1a2333", "#0a1220")); gl.position.set(-0.2, 1.22, 0); g.add(gl);
        [[-1.3, 0.85], [1.3, 0.85], [-1.3, -0.85], [1.3, -0.85]].forEach(([p, q]) => { const w = new T.Mesh(new T.CylinderGeometry(0.34, 0.34, 0.22, 10), lam("#111")); w.rotation.x = Math.PI / 2; w.position.set(p, 0.34, q); g.add(w); }); });
      for (let x = -286; x < -240; x += 16) { cyl(x, -17, 0, 6.5, 0.08, 0.1, "#1d2a24", 6); [-1, 1].forEach((sd) => { const b = new T.Mesh(new T.SphereGeometry(0.22, 8, 6), glow("#ffdca0")); b.position.set(WX(x), 6.4, WZ(-17 + sd * 0.9)); G.add(b); beam([x, -17, 6.4], [x, -17 + sd * 0.9, 6.4], 0.04, "#1d2a24"); }); plate(pool2, x, -17, 0.04, 16, 16, { alpha: true, floor: true, add: true }); }
      const ps = textTex([["P", 200, "#ffffff", 900, 0.5]], { w: 256, h: 256, bg: "#2a6fd6", border: "#ffffff", bw: 12 }); cyl(-242, -5, 0, 3.2, 0.05, 0.05, "#8a8f98", 6); plate(ps, -242, -5.06, 3.6, 1.0, 1.0, {}); plate(ps, -242, -4.94, 3.6, 1.0, 1.0, { ry: Math.PI }); }
  }
  // ================= round 11: movie nods (Ben's 22 yes picks, built for real) =================
  const NODS = [];
  { const P3 = (x, y, h) => new T.Vector3(WX(x), h, WZ(y));
    const grp = (x, y, h, yaw, par) => { const g = new T.Group(); g.position.copy(P3(x, y, h)); g.rotation.y = yaw || 0; (par || scene).add(g); return g; };
    const mesh = (geo, mat, g, x, y, z) => { const m = new T.Mesh(geo, mat); m.position.set(x || 0, y || 0, z || 0); g.add(m); return m; };
    const B = (w, h, d) => new T.BoxGeometry(w, h, d), C = (rt, rb, h, s) => new T.CylinderGeometry(rt, rb, h, s || 12), Sp = (r, a, b) => new T.SphereGeometry(r, a || 12, b || 10);
    const sm = (u) => u * u * (3 - 2 * u), bh = (y) => (y < -24 ? 0.06 - 0.31 * sm((y + 29.3) / 5.3) : y < 12 ? -0.25 : y < 34 ? -0.25 - 1.75 * sm((y - 12) / 22) : -2.0 - (y - 34) * 0.32);
    const addM = (c, o) => new T.MeshBasicMaterial({ color: c, transparent: true, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false, opacity: o === undefined ? 1 : o, side: T.DoubleSide });
    const nod = (id, film, title, blurb, where, cam, look, build) => { const r = build() || {}; NODS.push({ id, frame: r.frame }); };
    const person = (col, s, look) => { const f = friend(col, s || 1, look || {}); return f; };
    const spot = (x, y, h, c, i, d, real) => (real ? plight(c, i || 1.2, d || 10, x, y, h) : null);

    // 2 the old shark-hunting boat
    nod("boat", "Jaws", "The old fishing boat ORCA II", "A battered wooden fishing boat with a tall lookout pole and a harpoon pulpit, bobbing at anchor.", "Out at sea, east of the pier",
      [214, 26, 1.0], [236, 66, 0], () => {
        const g = grp(236, 66, -0.5, 0);
        mesh(B(7, 1.3, 2.4), lam("#e8e4d6", "#202020"), g, 0, 0.5, 0); mesh(B(7.04, 0.35, 2.44), lam("#8a2a24"), g, 0, 0.05, 0);
        const bow = mesh(new T.ConeGeometry(1.22, 2.2, 4), lam("#e8e4d6"), g, 4.4, 0.5, 0); bow.rotation.z = -Math.PI / 2; bow.rotation.x = Math.PI / 4; bow.scale.set(0.55, 1, 1);
        mesh(B(2.2, 1.5, 1.9), lam("#f2efe6"), g, -0.8, 1.9, 0); mesh(B(2.3, 0.12, 2.0), lam("#3a3e48"), g, -0.8, 2.7, 0);
        [-1.5, -0.8, -0.1].forEach((x) => [0.97, -0.97].forEach((z) => mesh(B(0.45, 0.4, 0.05), glow("#ffe2a8"), g, x, 2.0, z)));
        const mast = mesh(C(0.07, 0.09, 7.5, 6), lam("#8a6a48"), g, 0.4, 5.2, 0); mesh(C(0.5, 0.45, 0.5, 10), lam("#8a6a48"), g, 0.4, 7.6, 0);
        mesh(B(0.12, 0.12, 3.2), lam("#8a6a48"), g, 0.4, 5.6, 0);
        mesh(B(2.6, 0.08, 0.5), lam("#8a6a48"), g, 5.4, 1.15, 0); mesh(C(0.03, 0.03, 1.0, 6), lam("#cccccc"), g, 6.4, 1.6, 0);
        plate(textTex([["ORCA II", 150, "#1d2a3a", 800, 0.5]], { w: 512, h: 180 }), 0, 0, 0, 2.2, 0.75, { alpha: true, g, ry: Math.PI }).position.set(-2.2, 0.75, -1.23);
        const lt = mesh(Sp(0.12), glow("#7cff7a"), g, 0.4, 8.05, 0);
        spot(236, 66, 6, "#ffe2b0", 0.8, 7);
        return { frame: (t) => { g.rotation.z = Math.sin(t * 0.8) * 0.04; g.rotation.x = Math.sin(t * 0.6) * 0.03; g.position.y = -0.5 + Math.sin(t * 0.9) * 0.15; } };
      });

    // 3 a bike with a basket flies across the moon
    nod("bikemoon", "E.T.", "A bike flies across the moon", "Now and then a kid on a bike, with a little bundle in the front basket, rides across the face of the moon.", "Night sky over the sea",
      [40, 11, 1.7], [40, 620, 150], () => {
        const g = grp(40, 83, 19.5, 0), k = lam("#05060a"), add = (geo, x, y, z, rz) => { const m = mesh(geo, k, g, x, y, z); if (rz) m.rotation.z = rz; return m; };
        const wheels = [-1.05, 1.05].map((x) => { const w = add(new T.TorusGeometry(0.62, 0.06, 6, 24), x, 0.62, 0); for (let j = 0; j < 4; j++) { const sp = new T.Mesh(new T.BoxGeometry(1.2, 0.025, 0.025), k); sp.rotation.z = j * Math.PI / 4; w.add(sp); } return w; });
        add(B(1.5, 0.08, 0.08), 0, 1.0, 0, 0.15); add(B(0.08, 0.9, 0.08), -0.35, 0.85, 0, -0.4); add(B(0.08, 0.95, 0.08), 0.75, 0.95, 0, 0.35); add(B(1.1, 0.07, 0.07), -0.4, 0.65, 0, -0.2);
        add(B(0.5, 0.3, 0.5), 1.05, 1.42, 0); add(Sp(0.2), 1.1, 1.75, 0); // basket with a little head poking out
        const body = person("#05060a", 1.0); poseSit(body); body.position.set(-0.3, 0.55, 0); body.rotation.y = Math.PI / 2; g.add(body); body.traverse((o) => { if (o.isMesh) o.material = k; });
        const hood = add(Sp(0.18), -0.15, 2.15, 0);
        g.scale.setScalar(3.4); g.traverse((o) => (o.userData.dyn = true));
        return { frame: (t) => { const c = (t % 90) / 90; g.visible = c < 0.25; g.position.x = WX(c * 320); g.position.y = 19.5 + Math.sin(c * 12) * 0.5; wheels.forEach((w) => (w.rotation.z = -t * 6)); const L = body.userData.limbs; if (L) { L.legs[0].rotation.x = -Math.PI / 2 + Math.sin(t * 6) * 0.5; L.legs[1].rotation.x = -Math.PI / 2 - Math.sin(t * 6) * 0.5; } } };
      });

    // 5 a house carried away by balloons
    nod("balloonhouse", "Up", "A little house floats by on balloons", "A small blue house drifts across the sky, held up by hundreds of bright balloons.", "Sky over the boardwalk",
      [95, 11, 1.7], [100, 120, 42], () => {
        const g = grp(100, 120, 30, -0.4);
        mesh(B(5, 3.4, 4), lam("#7fb0d6", "#0a1622"), g, 0, 1.7, 0); const rf = mesh(new T.CylinderGeometry(0.01, 4.2, 2.6, 4), lam("#6a4a6a", "#100810"), g, 0, 4.7, 0); rf.rotation.y = Math.PI / 4; rf.scale.set(1.0, 1, 0.75);
        mesh(B(5.2, 0.25, 4.2), lam("#f2efe6"), g, 0, 3.45, 0); mesh(B(0.5, 1.6, 0.5), lam("#8a5a48"), g, 1.2, 5.6, 0);
        [[-1.4, 1.8], [1.4, 1.8]].forEach(([x, y]) => mesh(B(0.9, 0.9, 0.05), glow("#ffe2a8"), g, x, y, 2.02)); mesh(B(0.8, 1.6, 0.05), lam("#c8202c"), g, 0, 0.8, 2.02);
        mesh(B(6.2, 0.2, 1.2), lam("#e9e2cf"), g, 0, 0.1, 2.6);
        const cols = ["#ff4a6a", "#ffd84a", "#7cff7a", "#3fe0e8", "#b98cff", "#ff8a4a", "#ff6fa8", "#5a8aff"], N = 220, im = new T.InstancedMesh(Sp(0.55, 10, 8), new T.MeshLambertMaterial({ emissive: "#2a2a2a" }), N), d = new T.Object3D();
        let s = 3; const r = () => { s = (s * 16807) % 2147483647; return (s - 1) / 2147483646; };
        for (let i = 0; i < N; i++) { const a = r() * 6.28, rad = Math.sqrt(r()) * 5.2, h = 11 + r() * 6 - rad * 0.5; d.position.set(1.2 + Math.cos(a) * rad, h, Math.sin(a) * rad * 0.9); d.scale.set(1, 1.15, 1); d.updateMatrix(); im.setMatrixAt(i, d.matrix); im.setColorAt(i, new T.Color(cols[i % 8])); }
        g.add(im);
        const sp = []; for (let i = 0; i < 14; i++) { const a = i / 14 * 6.28; sp.push(new T.Vector3(1.2, 6.2, 0), new T.Vector3(1.2 + Math.cos(a) * 3.5, 10.5, Math.sin(a) * 3)); }
        g.add(new T.LineSegments(new T.BufferGeometry().setFromPoints(sp), new T.LineBasicMaterial({ color: "#cccccc" })));
        return { frame: (t) => { const c = (t % 140) / 140; g.position.x = WX(-60 + c * 300); g.position.y = 30 + Math.sin(t * 0.3) * 1.2; } };
      });

    // 8 clock tower with lightning
    nod("clock", "Back to the Future", "The town clock tower stopped at 10:04", "A tall old courthouse clock tower in town, its hands frozen at 10:04. Now and then lightning hits the top.", "Town, across the road",
      [96, -28.6, 1.8], [100, -48, 13], () => {
        const g = grp(100, -50, 0, 0); const wall = lam("#cbbfa6", "#141210");
        mesh(B(14, 9, 8), wall, g, 0, 4.5, 0); mesh(B(14.4, 0.6, 8.4), lam("#8a7c66"), g, 0, 9.1, 0);
        for (let k = -2; k <= 2; k++) { mesh(C(0.3, 0.3, 6, 10), lam("#e9e2cf"), g, k * 2.6, 3.4, 4.3); mesh(B(1.2, 2.6, 0.05), glow("#ffe2a8"), g, k * 2.6 + 1.3, 4.2, 4.02); }
        mesh(B(5, 6, 5), wall, g, 0, 12, 0); mesh(B(5.4, 0.4, 5.4), lam("#8a7c66"), g, 0, 15.1, 0); mesh(B(3.2, 3.5, 3.2), wall, g, 0, 17, 0);
        const sp = mesh(new T.ConeGeometry(2.4, 3.6, 4), lam("#3a5a48"), g, 0, 20.5, 0); sp.rotation.y = Math.PI / 4; mesh(C(0.05, 0.05, 2.4, 5), lam("#888"), g, 0, 23.4, 0);
        const ft = tex(256, 256, (c) => { c.fillStyle = "#f6f0dc"; c.beginPath(); c.arc(128, 128, 124, 0, 7); c.fill(); c.strokeStyle = "#1d1e24"; c.lineWidth = 8; c.stroke(); c.fillStyle = "#1d1e24"; c.font = "bold 34px Lexend, sans-serif"; c.textAlign = "center"; c.textBaseline = "middle";
          ["XII", "I", "II", "III", "IIII", "V", "VI", "VII", "VIII", "IX", "X", "XI"].forEach((n, i) => { const a = i / 12 * Math.PI * 2 - Math.PI / 2; c.fillText(n, 128 + Math.cos(a) * 96, 128 + Math.sin(a) * 96); });
          const hand = (a, l, w) => { c.lineWidth = w; c.beginPath(); c.moveTo(128, 128); c.lineTo(128 + Math.cos(a) * l, 128 + Math.sin(a) * l); c.stroke(); };
          hand((10 + 4 / 60) / 12 * Math.PI * 2 - Math.PI / 2, 56, 10); hand(4 / 60 * Math.PI * 2 - Math.PI / 2, 84, 6); });
        const face = mesh(new T.CircleGeometry(1.9, 32), new T.MeshBasicMaterial({ map: ft, toneMapped: false }), g, 0, 12.4, 2.52);
        const bolt = []; let p = new T.Vector3(0, 23.6, 0); for (let i = 0; i < 9; i++) { const q = p.clone().add(new T.Vector3((Math.random() - 0.5) * 3, 3.2, (Math.random() - 0.5) * 2)); bolt.push(p.clone(), q); p = q; }
        const bl = new T.LineSegments(new T.BufferGeometry().setFromPoints(bolt), new T.LineBasicMaterial({ color: "#e8f2ff", toneMapped: false })); g.add(bl);
        const fl = mesh(new T.PlaneGeometry(14, 30), new T.MeshBasicMaterial({ map: haloT, color: "#bcd4ff", transparent: true, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false, opacity: 0.6 }), g, 0, 30, 0);
        spot(100, -44, 8, "#ffe2b0", 1.2, 16);
        return { frame: (t) => { const on = (t % 14) < 0.25 && Math.sin(t * 60) > -0.3; bl.visible = fl.visible = on; } };
      });

    // 9 the pink hoverboard
    nod("hoverboard", "Back to the Future Part II", "A pink hoverboard by the arcade", "A pink hoverboard floats a hand's width off the planks outside the Tidepool Arcade, bobbing gently with a soft glow underneath.", "Boardwalk, outside the arcade",
      [115.4, 7.5, 1.5], [119.5, 3.6, 0.4], () => {
        const g = grp(119.5, 3.6, 0.38, 0.5);
        const sh = new T.Shape(); sh.moveTo(-0.55, -0.16); sh.lineTo(0.55, -0.16); sh.quadraticCurveTo(0.72, 0, 0.55, 0.16); sh.lineTo(-0.55, 0.16); sh.quadraticCurveTo(-0.72, 0, -0.55, -0.16);
        const bg = new T.ExtrudeGeometry(sh, { depth: 0.04, bevelEnabled: true, bevelThickness: 0.015, bevelSize: 0.015, bevelSegments: 2 }); bg.rotateX(-Math.PI / 2);
        mesh(bg, lam("#ff6fb8", "#3a0a24"), g); mesh(B(0.5, 0.012, 0.18), lam("#3fe0e8", "#0a3a3a"), g, 0.05, 0.06, 0); mesh(B(0.16, 0.013, 0.2), lam("#1d1e24"), g, -0.4, 0.06, 0);
        const gl = mesh(new T.PlaneGeometry(1.8, 0.8), new T.MeshBasicMaterial({ map: haloT, color: "#ff8fd0", transparent: true, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false }), g, 0, -0.36, 0); gl.rotation.x = -Math.PI / 2;
        return { frame: (t) => { g.position.y = 0.38 + Math.sin(t * 2.2) * 0.05; g.rotation.z = Math.sin(t * 1.4) * 0.03; } };
      });

    // 11 giant footprints and a rippling cup of water
    nod("footprints", "Jurassic Park", "Giant footprints and a rippling cup", "Huge three-toed footprints cross the beach toward a picnic table, where a cup of water ripples with every far-off thump.", "Beach, near the dunes",
      [217.5, -9.5, 1.9], [226, 1, -0.2], () => {
        const ftT = tex(128, 128, (c) => { c.fillStyle = "rgba(40,28,14,.95)"; const toe = (a) => { c.save(); c.translate(64, 78); c.rotate(a); c.beginPath(); c.ellipse(0, -36, 11, 34, 0, 0, 7); c.fill(); c.restore(); }; toe(-0.5); toe(0); toe(0.5); c.beginPath(); c.ellipse(64, 86, 22, 18, 0, 0, 7); c.fill(); });
        [[222, -6, 0.3], [225, -1.5, 0.25], [221.5, 3, 0.3], [224.5, 7.5, 0.25]].forEach(([x, y, a], i) => plate(ftT, x, y, bh(y) + 0.02, 2.4, 2.4, { alpha: true, floor: true, ry: a + (i % 2 ? 0.1 : -0.1) }));
        const tb = grp(229.5, 0.5, bh(0.5), 0.3); mesh(B(2.2, 0.08, 0.9), lam("#8a6a48"), tb, 0, 0.78, 0); [-0.9, 0.9].forEach((x) => { mesh(B(0.08, 0.78, 0.8), lam("#6a4a32"), tb, x, 0.39, 0); mesh(B(2.2, 0.06, 0.3), lam("#8a6a48"), tb, 0, 0.45, x * 0.75); });
        mesh(C(0.07, 0.055, 0.17, 14), new T.MeshPhongMaterial({ color: "#dfeaf2", transparent: true, opacity: 0.45, shininess: 90 }), tb, -0.3, 0.9, 0.1);
        const w = mesh(new T.CircleGeometry(0.064, 18), new T.MeshPhongMaterial({ color: "#7fb4d8", emissive: "#183044", shininess: 100 }), tb, -0.3, 0.95, 0.1); w.rotation.x = -Math.PI / 2;
        const rings = [0, 1, 2].map((k) => { const r = mesh(new T.RingGeometry(0.02, 0.026, 18), addM("#ffffff", 0.8), tb, -0.3, 0.952, 0.1); r.rotation.x = -Math.PI / 2; return r; });
        spot(228, 2, 2.4, "#ffe2b0", 0.9, 8);
        return { frame: (t) => { const c = t % 2.4; rings.forEach((r, k) => { const s = Math.max(0.01, (c * 1.4 - k * 0.25)); r.scale.setScalar(s); r.visible = s < 2.3 && c < 1.4; }); } };
      });

    // 12 the volleyball with a hand-print face
    nod("volleyball", "Cast Away", "A volleyball friend washed up", "A scuffed volleyball with a red hand-print face sits on the sand, propped up like it's watching the sea.", "Beach, by the water",
      [248.2, 15.6, 0.7], [250, 19.5, bh(19.5) + 0.2], () => {
        const ft = tex(256, 128, (c) => { c.fillStyle = "#f4efe2"; c.fillRect(0, 0, 256, 128); c.strokeStyle = "#cfc7b2"; c.lineWidth = 3; [32, 96, 160, 224].forEach((x) => { c.beginPath(); c.moveTo(x, 0); c.bezierCurveTo(x + 20, 40, x - 20, 88, x, 128); c.stroke(); });
          c.fillStyle = "rgba(170,30,30,.85)"; c.beginPath(); c.ellipse(128, 70, 26, 30, 0, 0, 7); c.fill(); [[-30, -40], [-12, -50], [8, -52], [27, -44]].forEach(([dx, dy]) => { c.beginPath(); c.ellipse(128 + dx, 70 + dy, 7, 16, dx * 0.012, 0, 7); c.fill(); }); c.beginPath(); c.ellipse(96, 84, 6, 14, 1.0, 0, 7); c.fill();
          c.fillStyle = "#3a1010"; c.fillRect(116, 60, 6, 6); c.fillRect(134, 60, 6, 6); c.fillRect(118, 80, 20, 4); });
        const b = new T.Mesh(Sp(0.22, 20, 14), new T.MeshLambertMaterial({ map: ft, emissive: "#1a1612" })); b.position.copy(P3(250, 19.5, bh(19.5) + 0.2)); b.rotation.y = Math.PI * 0.5 + 0.2; scene.add(b);
        spot(249, 17.5, bh(17.5) + 1.6, "#ffe2b0", 0.8, 5);
      });

    // 22 the cursed tape TV
    nod("tv", "The Ring", "An old TV that shows a well", "An old box TV on a crate, flickering static and a stone well in a field. Press E and the phone next to it rings...", "Boardwalk, by the arcade",
      [124.8, 5.3, 1.3], [122.6, 2.2, 0.85], () => {
        const g = grp(122.6, 2.2, 0, -0.5); mesh(B(0.8, 0.5, 0.6), lam("#6a4a32"), g, 0, 0.25, 0);
        mesh(B(0.7, 0.55, 0.55), lam("#2a2a2e"), g, 0, 0.78, 0); const tvT = tex(128, 96, (c) => { c.fillStyle = "#cfd8d8"; c.fillRect(0, 0, 128, 96); for (let i = 0; i < 1500; i++) { const v = Math.random() * 255 | 0; c.fillStyle = `rgba(${v},${v},${v},.5)`; c.fillRect(Math.random() * 128, Math.random() * 96, 2, 1); }
          c.fillStyle = "#3a3e3a"; c.fillRect(0, 60, 128, 36); c.fillStyle = "#5a5e5a"; c.beginPath(); c.ellipse(64, 66, 22, 7, 0, 0, 7); c.fill(); c.fillRect(42, 66, 44, 16); c.fillStyle = "#111"; c.beginPath(); c.ellipse(64, 66, 17, 5, 0, 0, 7); c.fill(); });
        const scr = mesh(new T.PlaneGeometry(0.52, 0.4), new T.MeshBasicMaterial({ map: tvT, toneMapped: false }), g, -0.03, 0.8, 0.28);
        mesh(C(0.04, 0.04, 0.02, 10), lam("#888"), g, 0.29, 0.9, 0.28).rotation.x = Math.PI / 2; mesh(C(0.003, 0.003, 0.5, 4), lam("#888"), g, 0.15, 1.25, 0).rotation.z = 0.5;
        mesh(B(0.2, 0.08, 0.14), lam("#c8c0b0"), g, 0.28, 0.55, 0.15);
        const gl = mesh(new T.PlaneGeometry(1.6, 1.6), new T.MeshBasicMaterial({ map: haloT, color: "#cfe0ff", transparent: true, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false, opacity: 0.6 }), g, 0, 0.8, 0.35);
        return { frame: (t) => { tvT.offset.y = (t * 7) % 1 * 0.03; gl.material.opacity = 0.45 + Math.random() * 0.25; } };
      });

    // 26 the crane kick
    nod("crane", "The Karate Kid", "The crane pose on a pier post", "A kid balances on one leg on top of a pier post at the water's edge, arms up like a crane. Stand on the post to try it.", "Beach, by the pier",
      [181.5, 18.3, 1.0], [178.5, 22, 1.2], () => {
        cyl(178.5, 22, -2.6, 0.6, 0.28, 0.3, "#6a4a32", 10); const k = person(RC(1), 0.9); k.position.copy(P3(178.5, 22, 0.6)); k.rotation.y = 0.6; scene.add(k);
        const L = k.userData.limbs; if (L) { L.legs[0].rotation.x = -1.35; L.arms[0].rotation.set(-0.2, 0, 2.6); L.arms[1].rotation.set(-0.2, 0, -2.6); }
        const bd = mesh(B(0.42, 0.05, 0.08), lam("#ffffff"), k, 0, 1.9, 0); spot(180, 19, 2.5, "#ffd2a0", 0.9, 7);
      });

    // 29 a cow in a waterspout
    nod("twister", "Twister", "A cow spinning in a far-off twister", "Over the woods behind the fairground a twister spins up into the clouds, and if you look closely there's a cow going round in it.", "Over the woods behind the fairground",
      [-60, -20, 1.7], [-230, -125, 22], () => {
        const g = grp(-230, -125, 0, 0); const swT = tex(64, 256, (c) => { for (let y = 0; y < 256; y += 4) { c.fillStyle = `rgba(200,210,230,${0.15 + Math.random() * 0.35})`; c.fillRect(Math.random() * 20, y, 30 + Math.random() * 34, 3); } }, [3, 2]);
        const fun = mesh(new T.CylinderGeometry(9, 1.2, 55, 24, 8, true), new T.MeshBasicMaterial({ map: swT, transparent: true, depthWrite: false, side: T.DoubleSide, opacity: 0.55, color: "#9aa8c4" }), g, 0, 27.5, 0);
        mesh(new T.CylinderGeometry(30, 9, 6, 24, 1, true), new T.MeshBasicMaterial({ color: "#2a3248", transparent: true, opacity: 0.6, side: T.DoubleSide, depthWrite: false }), g, 0, 57, 0);
        mesh(new T.CylinderGeometry(6, 9, 5, 20, 1, true), new T.MeshBasicMaterial({ color: "#6a5a48", transparent: true, opacity: 0.45, side: T.DoubleSide, depthWrite: false }), g, 0, 2.5, 0); mesh(new T.CylinderGeometry(10, 14, 2.5, 20, 1, true), new T.MeshBasicMaterial({ color: "#4a4034", transparent: true, opacity: 0.3, side: T.DoubleSide, depthWrite: false }), g, 0, 1.2, 0);
        const cow = new T.Group(); g.add(cow); const wh = lam("#f2f2f2", "#222"), bk = lam("#1d1e24");
        mesh(B(2.2, 1.1, 1.0), wh, cow, 0, 0, 0); mesh(B(0.8, 0.6, 1.02), bk, cow, -0.3, 0.2, 0); mesh(B(0.6, 0.6, 0.6), wh, cow, 1.35, 0.3, 0); mesh(B(0.3, 0.25, 0.5), lam("#e8a0a0"), cow, 1.7, 0.15, 0);
        [[-0.8, -0.35], [0.8, -0.35], [-0.8, 0.35], [0.8, 0.35]].forEach(([x, z]) => mesh(B(0.2, 0.7, 0.2), wh, cow, x, -0.85, z));
        cow.scale.setScalar(1.6);
        return { frame: (t) => { fun.rotation.y = t * 2.2; cow.position.set(Math.cos(t * 1.4) * 5.5, 24 + Math.sin(t * 0.5) * 6, Math.sin(t * 1.4) * 5.5); cow.rotation.set(t * 0.9, -t * 1.4, t * 0.5); } };
      });

    // 30 a saucer blinking five notes
    nod("ufo", "Close Encounters of the Third Kind", "A saucer blinks five lights over the hills", "A glowing saucer hovers over the hills behind town and plays a five-note tune with coloured lights. Hum it back on the jukebox to make it answer.", "Sky over the hills",
      [40, -27.5, 1.7], [40, -150, 40], () => {
        const g = grp(40, -150, 42, 0); mesh(Sp(9, 28, 12), lam("#9aa0b0", "#1a1e2a"), g, 0, 0, 0).scale.set(1, 0.22, 1); mesh(Sp(3.5, 20, 12), glow("#e8f0ff"), g, 0, 1.6, 0).scale.set(1, 0.55, 1);
        const cols = ["#ff4a6a", "#ffd84a", "#7cff7a", "#3fe0e8", "#b98cff"], L = [];
        for (let k = 0; k < 20; k++) { const a = k / 20 * Math.PI * 2; L.push(mesh(Sp(0.55, 8, 6), glow(cols[k % 5]), g, Math.cos(a) * 8.6, -0.3, Math.sin(a) * 8.6)); }
        const bm = mesh(new T.CylinderGeometry(3, 12, 40, 20, 1, true), addM("#cfe0ff", 0.12), g, 0, -21, 0);
        const hl = new T.Sprite(new T.SpriteMaterial({ map: haloT, color: "#cfe0ff", transparent: true, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false, opacity: 0.7 })); hl.scale.set(40, 22, 1); g.add(hl);
        return { frame: (t) => { const n = Math.floor(t * 2.5) % 7; L.forEach((m, k) => (m.visible = n >= 5 || k % 5 === n)); g.rotation.y = t * 0.2; g.position.y = 42 + Math.sin(t * 0.6) * 1.5; } };
      });

    // 32 the spinning top that never falls
    nod("top", "Inception", "A spinning top that never falls", "A little metal top spins on a café table outside the Harbor Lounge. It wobbles... but never quite falls over.", "Café table outside the Lounge",
      [104.4, 6.7, 1.3], [106.2, 5.2, 0.8], () => {
        const g = grp(106.2, 5.2, 0, 0); mesh(C(0.45, 0.45, 0.04, 20), lam("#e9e2cf"), g, 0, 0.75, 0); mesh(C(0.04, 0.04, 0.73, 8), lam("#2b3138"), g, 0, 0.37, 0); mesh(C(0.25, 0.28, 0.03, 14), lam("#2b3138"), g, 0, 0.015, 0);
        const tp = new T.Group(); tp.position.set(0.1, 0.77, 0.05); g.add(tp); const tm = new T.MeshPhongMaterial({ color: "#c0c6d0", specular: "#ffffff", shininess: 110 });
        mesh(new T.ConeGeometry(0.04, 0.05, 16), tm, tp, 0, 0.025, 0).rotation.x = Math.PI; mesh(C(0.04, 0.04, 0.018, 16), tm, tp, 0, 0.058, 0); mesh(C(0.006, 0.006, 0.05, 6), tm, tp, 0, 0.09, 0);
        spot(106.2, 5.2, 2, "#ffe2b0", 0.8, 4);
        return { frame: (t) => { tp.rotation.y = t * 30; tp.rotation.z = Math.sin(t * 0.7) * 0.12; tp.rotation.x = Math.cos(t * 0.7) * 0.12; } };
      });

    // 34 the giant gorilla on the tallest building
    nod("gorilla", "King Kong", "A giant gorilla balloon on the tallest tower", "A huge inflatable gorilla clings to the top of the tallest building in town, swatting at a little toy plane that circles it.", "Town skyline",
      [30, -26, 1.8], [30, -58, 26], () => {
        const tw = new T.MeshLambertMaterial({ map: tex(128, 256, (c) => { c.fillStyle = "#3a4058"; c.fillRect(0, 0, 128, 256); for (let y = 6; y < 256; y += 12) for (let x = 6; x < 128; x += 14) { c.fillStyle = Math.random() < 0.5 ? "#ffd49a" : "#151820"; c.fillRect(x, y, 7, 6); } }), emissive: "#ffffff", emissiveIntensity: 0.25 });
        tw.emissiveMap = tw.map; box(25, -66, 35, -56, 0, 30, tw); box(26.5, -64.5, 33.5, -57.5, 30, 34, tw); box(28.5, -62.5, 31.5, -59.5, 34, 37, lam("#3a4058")); cyl(30, -61, 37, 42, 0.05, 0.25, "#cfd4dc", 6);
        const g = grp(31.5, -57.4, 34.6, 0), fur = lam("#2a2624", "#0a0808"), face = lam("#5a4a42");
        mesh(Sp(2.2), fur, g, 0, 1.6, 0).scale.set(1, 1.15, 0.85); mesh(Sp(1.3), fur, g, 0, 4.0, 0.3); mesh(Sp(0.8), face, g, 0, 3.8, 1.15).scale.set(1.1, 0.8, 0.6);
        let arm; [-1, 1].forEach((s) => { const a = mesh(C(0.55, 0.45, 3.6, 10), fur, g, s * 2.2, 2.8, 0.2); a.rotation.z = s * -0.6; if (s > 0) arm = a; mesh(C(0.5, 0.45, 2, 10), fur, g, s * 1.1, -0.6, 0.4); mesh(Sp(0.13), lam("#111"), g, s * 0.35, 4.2, 1.45); });
        const pl = new T.Group(); pl.rotation.order = "YXZ"; scene.add(pl); const red = lam("#c8202c"), cr = lam("#e9e2cf");
        const fu = mesh(C(0.16, 0.08, 1.7, 10), red, pl, 0, 0, 0); fu.rotation.z = Math.PI / 2; mesh(C(0.17, 0.17, 0.12, 12), lam("#2b3138"), pl, 0.86, 0, 0).rotation.z = Math.PI / 2;
        mesh(B(0.42, 0.04, 2.6), cr, pl, 0.25, 0.26, 0); mesh(B(0.42, 0.04, 2.3), cr, pl, 0.25, -0.14, 0); [-0.9, 0.9].forEach((z) => [0.1, 0.4].forEach((x) => mesh(C(0.015, 0.015, 0.4, 4), lam("#2b3138"), pl, x, 0.06, z)));
        mesh(B(0.3, 0.03, 0.9), cr, pl, -0.8, 0.05, 0); mesh(B(0.3, 0.35, 0.03), red, pl, -0.8, 0.2, 0);
        const prop = new T.Group(); prop.position.set(0.94, 0, 0); pl.add(prop); mesh(B(0.02, 0.7, 0.06), lam("#3a2a1a"), prop, 0, 0, 0);
        const disc = mesh(new T.CircleGeometry(0.36, 16), new T.MeshBasicMaterial({ color: "#cfd6df", transparent: true, opacity: 0.18, depthWrite: false, side: T.DoubleSide }), pl, 0.95, 0, 0); disc.rotation.y = Math.PI / 2;
        pl.scale.setScalar(1.4); pl.traverse((o) => (o.userData.dyn = true));
        spot(30, -54, 36, "#ffe2b0", 1.4, 18);
        return { frame: (t) => { const a = t * 0.5; const px = 30 + Math.cos(a) * 12, py = -60 + Math.sin(a) * 9, vx = -Math.sin(a) * 12, vy = Math.cos(a) * 9; pl.position.copy(P3(px, py, 41 + Math.sin(t * 0.8) * 1.2)); pl.rotation.set(-0.42, Math.atan2(-vy, vx), Math.cos(t * 0.8) * 0.08); prop.rotation.x = t * 40; arm.rotation.z = -0.6 + Math.sin(t * 1.2) * 0.4; } };
      });

    // 7 a steel gull-wing car with fire trails (rebuilt in round 11: shaped body, brushed steel, louvres, open doors, wheels with hubs, glowing gear)
    nod("steelcar", "Back to the Future", "A steel car with fire trails", "", "Town street",
      [-12, -24, 1.9], [-20, -35.2, 0.6], () => {
        const g = grp(-20, -37.3, 0.0, Math.PI);
        const brush = tex(256, 256, (c) => { c.fillStyle = "#b9bec6"; c.fillRect(0, 0, 256, 256); for (let y = 0; y < 256; y++) { c.fillStyle = `rgba(${Math.random() < 0.5 ? "255,255,255" : "40,44,52"},${Math.random() * 0.12})`; c.fillRect(0, y, 256, 1); } }, [2, 1]);
        const st = new T.MeshPhongMaterial({ color: "#c9ced6", specular: "#ffffff", shininess: 70, emissive: "#1a1c22", map: brush }), blk = lam("#15161a"), dk = lam("#0b0d12", "#020306");
        // side profile: low wedge nose, flat roof, sloped back, extruded across the width
        const pr = new T.Shape(); pr.moveTo(-2.15, 0.28); pr.lineTo(2.2, 0.28); pr.lineTo(2.25, 0.62); pr.lineTo(1.0, 0.86); pr.lineTo(0.25, 1.32); pr.lineTo(-0.85, 1.32); pr.lineTo(-2.05, 0.98); pr.lineTo(-2.2, 0.62); pr.lineTo(-2.15, 0.28);
        const bg = new T.ExtrudeGeometry(pr, { depth: 1.86, bevelEnabled: true, bevelThickness: 0.04, bevelSize: 0.04, bevelSegments: 2 }); bg.translate(0, 0, -0.93); mesh(bg, st, g);
        // black lower band, bumpers, windows, louvres over the back glass
        mesh(B(4.5, 0.2, 1.92), blk, g, 0, 0.38, 0); mesh(B(0.12, 0.26, 1.7), blk, g, 2.28, 0.5, 0); mesh(B(0.12, 0.26, 1.7), blk, g, -2.26, 0.5, 0);
        const ws = mesh(B(0.85, 0.04, 1.6), dk, g, 0.62, 1.1, 0); ws.rotation.z = 0.55; [-0.95, 0.95].forEach((z) => { const sw = mesh(new T.PlaneGeometry(1.0, 0.36), dk, g, -0.3, 1.1, z * 0.995); if (z < 0) sw.rotation.y = Math.PI; });
        for (let k = 0; k < 7; k++) { const lv = mesh(B(0.08, 0.03, 1.5), blk, g, -1.0 - k * 0.15, 1.27 - k * 0.042, 0); lv.rotation.z = 0.3; }
        // doors swung up like wings, hinged at the roof
        [-1, 1].forEach((sd) => { const h = new T.Group(); h.position.set(-0.3, 1.32, sd * 0.93); h.rotation.x = -sd * 1.15; g.add(h); const dp = mesh(B(1.3, 0.05, 0.95), st, h, 0, 0, sd * 0.47); const dw = mesh(B(0.8, 0.052, 0.4), dk, h, 0, 0, sd * 0.3); });
        // headlights (two pairs), tail grille, number plate with a nod
        [-0.62, -0.42, 0.42, 0.62].forEach((z) => mesh(B(0.04, 0.1, 0.16), glow("#fff4d0"), g, 2.26, 0.62, z));
        for (let k = 0; k < 6; k++) mesh(B(0.03, 0.04, 1.4), blk, g, -2.22, 0.55 + k * 0.06, 0);
        plate(textTex([["OUTATIME", 70, "#1a2a6a", 800, 0.55]], { w: 512, h: 128, bg: "#f4f1e8", border: "#1a2a6a", bw: 6 }), 0, 0, 0, 0.52, 0.13, { g, tone: true, ry: -Math.PI / 2 }).position.set(-2.33, 0.45, 0);
        // wheels with silver hubs, glowing time gear on the back
        [[-1.35, 0.95], [1.4, 0.95], [-1.35, -0.95], [1.4, -0.95]].forEach(([a, b]) => { const w = mesh(C(0.36, 0.36, 0.24, 18), lam("#111"), g, a, 0.36, b); w.rotation.x = Math.PI / 2; const hb = mesh(C(0.2, 0.2, 0.25, 12), lam("#c9ced6"), g, a, 0.36, b); hb.rotation.x = Math.PI / 2; });
        mesh(B(0.9, 0.35, 1.3), lam("#3a3e48"), g, -1.5, 1.08, 0); [-0.45, 0, 0.45].forEach((z) => { const c = mesh(C(0.11, 0.11, 0.35, 10), glow("#7fd8ff"), g, -2.08, 0.9, z); c.rotation.z = Math.PI / 2; });
        for (let k = 0; k < 5; k++) { const coil = mesh(new T.TorusGeometry(0.12, 0.025, 5, 12), lam("#d6a84a"), g, -1.25 - k * 0.11, 1.3, 0.5); coil.rotation.y = Math.PI / 2; }
        const cab = mesh(B(0.3, 0.2, 0.08), glow("#ff6a30"), g, 0.1, 0.95, 0); // the glowing dash display inside
        // fire trails behind it on the road, flickering
        const fl = tex(256, 32, (c) => { const gr = c.createLinearGradient(0, 0, 256, 0); gr.addColorStop(0, "rgba(255,120,30,0)"); gr.addColorStop(0.2, "rgba(255,140,40,.9)"); gr.addColorStop(1, "rgba(255,230,140,1)"); c.fillStyle = gr; c.fillRect(0, 6, 256, 20); });
        const flames = [];
        [-0.95, 0.95].forEach((b) => { const p = mesh(new T.PlaneGeometry(24, 0.45), new T.MeshBasicMaterial({ map: fl, transparent: true, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false }), g, -14.4, 0.03, b); p.rotation.x = -Math.PI / 2;
          for (let k = 0; k < 7; k++) { const fc = mesh(new T.PlaneGeometry(0.45, 0.7), new T.MeshBasicMaterial({ map: haloT, color: "#ffb060", transparent: true, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false }), g, -3.6 - k * 3.2, 0.32, b); fc.rotation.y = Math.PI / 2; fc.userData.dyn = true; flames.push(fc); } });
        spot(-23, -37.3, 1.2, "#ff9a40", 1.4, 14);
        return { frame: (t) => { flames.forEach((m, k) => (m.scale.y = 0.8 + Math.sin(t * 9 + k * 1.7) * 0.3)); cab.material.color.setHSL(0.05, 1, 0.45 + Math.sin(t * 5) * 0.1); } };
      });

    // 10 a red balloon at a drain in the midway (moved to the fairground in round 11 so you can see it up close)
    nod("drain", "It", "A red balloon at the storm drain", "", "Fairground midway, by the entrance",
      [-24, 7, 1.6], [-24, 12.9, 0.5], () => {
        const x = -24, y = 12.9; box(x - 1.3, y - 0.35, x + 1.3, y + 0.45, 0, 0.18, lam("#8a867e")); box(x - 1.0, y - 0.36, x + 1.0, y - 0.3, 0.0, 0.15, lam("#060608"));
        for (let k = 0; k < 9; k++) box(x - 0.95 + k * 0.23, y - 0.37, x - 0.9 + k * 0.23, y - 0.29, 0.0, 0.15, lam("#2a2a2e"));
        const gr = tex(128, 64, (c) => { c.fillStyle = "#1a1a1c"; c.fillRect(0, 0, 128, 64); c.fillStyle = "#3a3a40"; for (let k = 0; k < 12; k++) c.fillRect(4 + k * 10, 6, 5, 52); }); plate(gr, x, y - 0.7, 0.012, 2.0, 0.7, { floor: true });
        plate(textTex([["DUMP NO WASTE", 46, "#e8e2d0", 700, 0.4], ["drains to ocean", 34, "#e8e2d0", 500, 0.75]], { w: 256, h: 96, bg: "rgba(0,0,0,0)" }), x, y - 0.29, 0.1, 0.9, 0.3, { tone: true, alpha: true, ry: Math.PI });
        const g = grp(x, y - 0.55, 0.02, 0); const bl = mesh(Sp(0.3, 16, 12), new T.MeshPhongMaterial({ color: "#d4141e", specular: "#ffffff", shininess: 80, emissive: "#3a0204" }), g, 0, 1.55, 0); bl.scale.y = 1.18;
        mesh(new T.ConeGeometry(0.04, 0.07, 6), lam("#d4141e"), g, 0, 1.17, 0).rotation.x = Math.PI; mesh(C(0.004, 0.004, 1.15, 4), lam("#dddddd"), g, 0, 0.58, 0);
        const hl = new T.Sprite(new T.SpriteMaterial({ map: haloT, color: "#ff3030", transparent: true, opacity: 0.35, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false })); hl.scale.set(1.4, 1.4, 1); hl.position.set(0, 1.55, 0); g.add(hl);
        g.children.forEach((m) => (m.userData.dyn = true));
        return { frame: (t) => { g.position.y = 0.02 + Math.sin(t * 0.9) * 0.08; g.rotation.z = Math.sin(t * 0.7) * 0.05; const d = Math.hypot(P.x - x, P.y - y), want = d < 3.5 ? 0 : 1; g.userData.k = (g.userData.k === undefined ? 1 : g.userData.k) + (want - (g.userData.k === undefined ? 1 : g.userData.k)) * Math.min(1, 0.02 * 1.2); const k = g.userData.k; g.position.y += -1.9 * (1 - k); g.visible = k > 0.02; } };
      });

    // 15 the edge of the world: a painted sky wall rising out of the sea near the east headland, with a door and steps
    nod("skydoor", "The Truman Show", "A door at the edge of the sky", "", "Out at sea, off to the right of the pier end",
      [153, 42, 2.0], [260, 130, 14], () => {
        const st = tex(1024, 512, (c) => { const gr = c.createLinearGradient(0, 0, 0, 512); gr.addColorStop(0, "#3d7fd0"); gr.addColorStop(0.7, "#8cc4f0"); gr.addColorStop(1, "#cfe6f8"); c.fillStyle = gr; c.fillRect(0, 0, 1024, 512);
          // a painted DAYTIME sky in the middle of the night: that's how you know it's fake
          for (let k = 0; k < 9; k++) { const cx = 60 + Math.random() * 900, cy = 80 + Math.random() * 300, n = 6 + Math.floor(Math.random() * 6); for (let j = 0; j < n; j++) { const r = 26 + Math.random() * 26, px = cx + j * 24 - n * 12, py = cy + Math.sin(j * 1.7) * 10; const g2 = c.createRadialGradient(px, py, 2, px, py, r); g2.addColorStop(0, "rgba(255,255,255,.95)"); g2.addColorStop(0.7, "rgba(255,255,255,.7)"); g2.addColorStop(1, "rgba(255,255,255,0)"); c.fillStyle = g2; c.fillRect(px - r, py - r, r * 2, r * 2); } }
          c.strokeStyle = "rgba(0,0,0,.45)"; c.lineWidth = 2; for (let x = 0; x < 1024; x += 85) { c.beginPath(); c.moveTo(x, 0); c.lineTo(x, 512); c.stroke(); } for (let y = 0; y < 512; y += 128) { c.beginPath(); c.moveTo(0, y); c.lineTo(1024, y); c.stroke(); }
          c.fillStyle = "rgba(40,60,90,.5)"; for (let x = 0; x < 1024; x += 85) for (let y = 4; y < 512; y += 16) c.fillRect(x - 1, y, 2, 2);
          // fade the edges so the painted panel melts into the real night sky
          const ed = c.getImageData(0, 0, 1024, 512); for (let y = 0; y < 512; y++) for (let x = 0; x < 1024; x++) { const e = Math.min(1, Math.min(x, 1024 - x) / 260, (512 - y) / 40 + 1, y / 160); ed.data[(y * 1024 + x) * 4 + 3] *= Math.max(0, e); } c.putImageData(ed, 0, 0); });
        const g = grp(260, 130, -2.4, -2.226);   /* faces the pier end and the boardwalk, well clear of the moon and the battle station */ const wall = mesh(new T.PlaneGeometry(96, 48), new T.MeshBasicMaterial({ map: st, transparent: true, depthWrite: false, toneMapped: false, side: T.DoubleSide, fog: false }), g, 0, 24, 0);
        // the door frame, open door, warm light spilling out, EXIT sign, a little landing and stairs down into the water with rails
        const d = new T.Group(); d.position.set(0, 0, 0.05); g.add(d); const S2 = 2.4; d.scale.setScalar(S2);
        mesh(B(1.4, 2.3, 0.05), glow("#fff1cc"), d, 0, 4.75, 0); [-0.76, 0.76].forEach((x) => mesh(B(0.12, 2.5, 0.16), lam("#e9e2cf"), d, x, 4.8, 0.02)); mesh(B(1.64, 0.14, 0.16), lam("#e9e2cf"), d, 0, 6.05, 0.02);
        const dr = new T.Group(); dr.position.set(0.7, 4.75, 0.05); dr.rotation.y = 1.15; d.add(dr); mesh(B(1.38, 2.28, 0.06), new T.MeshLambertMaterial({ map: st }), dr, -0.69, 0, 0); mesh(Sp(0.04, 8, 6), lam("#d6a84a"), dr, -1.25, 0, 0.05);
        plate(textTex([["EXIT", 120, "#ffffff", 800, 0.5]], { w: 256, h: 128, bg: "#c8202c" }), 0, 0, 0, 0.7, 0.32, { g: d, tone: false }).position.set(0, 6.45, 0.1);
        mesh(B(2.2, 0.12, 1.0), lam("#e9e2cf", "#222018"), d, 0, 3.6, 0.5);
        for (let k = 0; k < 10; k++) mesh(B(1.5, 0.2, 0.46), lam("#e9e2cf", "#222018"), d, 0, 3.42 - (k + 1) * 0.4, 1.0 + k * 0.44);
        [-0.78, 0.78].forEach((x) => { for (let k = 0; k <= 10; k += 2) mesh(C(0.025, 0.025, 0.9, 6), lam("#cfd6df"), d, x, 3.95 - k * 0.4, 0.55 + k * 0.44); const rl = mesh(C(0.03, 0.03, 6.6, 6), lam("#cfd6df"), d, x, 2.3 + 0.0, 2.75); rl.rotation.x = Math.PI / 2 - Math.atan2(0.44, 0.4); });
        const beam = mesh(new T.PlaneGeometry(1.6, 6), new T.MeshBasicMaterial({ map: haloT, color: "#ffe6b0", transparent: true, opacity: 0.55, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false, side: T.DoubleSide }), d, 0, 3.7, 2.5); beam.rotation.x = -1.25;
        const dl = mesh(new T.PlaneGeometry(6, 6), new T.MeshBasicMaterial({ map: haloT, color: "#fff0c8", transparent: true, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false }), d, 0, 4.7, 0.1);
        // a little sailboat bumped against the wall, sail sagging
        const bt = new T.Group(); bt.position.set(-9, 0, 5); bt.rotation.y = 0.5; g.add(bt); const hull = new T.Shape(); hull.moveTo(-2.4, 0.6); hull.lineTo(2.6, 0.6); hull.quadraticCurveTo(2.2, -0.3, 1.2, -0.45); hull.lineTo(-2.0, -0.45); hull.lineTo(-2.4, 0.6);
        const hg = new T.ExtrudeGeometry(hull, { depth: 1.5, bevelEnabled: false }); hg.translate(0, 0, -0.75); mesh(hg, lam("#e9e2cf", "#111"), bt, 0, 2.6, 0); mesh(C(0.06, 0.07, 6, 6), lam("#8a6a48"), bt, 0, 5.6, 0);
        const sl = new T.Shape(); sl.moveTo(0, 0); sl.lineTo(2.6, 0); sl.quadraticCurveTo(1.2, 1.5, 0, 5); sl.lineTo(0, 0); mesh(new T.ShapeGeometry(sl), new T.MeshLambertMaterial({ color: "#f4f1e8", side: T.DoubleSide, emissive: "#202020" }), bt, 0.05, 3.1, 0);
        spot(253, 124, 4, "#ffe6b0", 1.6, 30, 1);
        // a studio lighting truss along the top edge of the painted sky, the lamps hang off it
        mesh(B(97, 0.5, 0.5), lam("#2b3138"), g, 0, 48.4, 1.5); mesh(B(97, 0.25, 0.25), lam("#2b3138"), g, 0, 47.7, 1.5);
        [-34, -12, 12, 34].forEach((x) => { const lp = mesh(B(1.2, 0.8, 0.8), lam("#2b3138"), g, x, 47.7, 1.9); const sp2 = new T.Sprite(new T.SpriteMaterial({ map: haloT, color: "#fff6d8", transparent: true, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false, fog: false })); sp2.position.set(x, 47.2, 2.5); sp2.scale.set(6, 6, 1); g.add(sp2); });
        return { frame: (t) => { bt.position.y = Math.sin(t * 0.9) * 0.15 - 0.2; bt.rotation.z = Math.sin(t * 0.7) * 0.05; dl.material.opacity = 0.85 + Math.sin(t * 2) * 0.1; } };
      });

    // 20 the golden ticket, now on the pretzel stand counter
    nod("ticket", "Willy Wonka & the Chocolate Factory", "A golden ticket in a chocolate bar", "", "Pretzel stand counter",
      [139.2, 4.4, 1.5], [139.2, 2.35, 1.12], () => {
        const g = grp(139.25, 2.35, 1.12, 0.35); const wr = tex(256, 128, (c) => { c.fillStyle = "#5a1250"; c.fillRect(0, 0, 256, 128); c.fillStyle = "#ffd84a"; c.font = "bold 30px Lexend, sans-serif"; c.textAlign = "center"; c.fillText("WHIPPLE-", 128, 56); c.fillText("SCRUMPTIOUS", 128, 92); c.strokeStyle = "#ffd84a"; c.lineWidth = 4; c.strokeRect(6, 6, 244, 116); });
        mesh(B(0.36, 0.035, 0.17), new T.MeshLambertMaterial({ map: wr }), g, 0, 0.018, 0);
        const ch = mesh(B(0.14, 0.036, 0.165), lam("#4a2a1a"), g, 0.17, 0.02, 0); for (let k = 0; k < 3; k++) mesh(B(0.04, 0.012, 0.15), lam("#5a3420"), g, 0.12 + k * 0.045, 0.04, 0);
        const foil = mesh(B(0.05, 0.03, 0.17), new T.MeshPhongMaterial({ color: "#d8dde6", specular: "#ffffff", shininess: 120 }), g, 0.1, 0.02, 0);
        const tk = mesh(B(0.22, 0.004, 0.12), new T.MeshPhongMaterial({ color: "#f2c84a", emissive: "#5a3a00", specular: "#fff6c8", shininess: 120 }), g, 0.2, 0.05, 0.01); tk.rotation.z = 0.28;
        const h = new T.Sprite(new T.SpriteMaterial({ map: haloT, color: "#ffd84a", transparent: true, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false, opacity: 0.6 })); h.scale.set(0.5, 0.5, 1); h.position.set(0.2, 0.08, 0.01); g.add(h);
        plate(textTex([["1 golden ticket", 60, "#5a1250", 800, 0.5]], { w: 512, h: 120, bg: "#ffd84a" }), 139.25, 2.72, 1.22, 0.42, 0.1, { tone: true, ry: 0 });
        return { frame: (t) => { h.material.opacity = 0.45 + Math.sin(t * 3) * 0.2; } };
      });

    // 23 the giant floor piano (rebuilt in round 11): raised frame, two octaves of real keys, keys that sink and light up under feet
    nod("piano", "Big", "A giant floor piano you can play", "", "Fairground midway",
      [-26.5, 8.6, 2.2], [-31, 5.3, 0], () => {
        const g = grp(-31, 5.3, 0.0, 0), N = 15, KW = 0.62, x0 = -((N - 1) * KW) / 2;
        mesh(B(N * KW + 0.5, 0.1, 2.9), lam("#141519"), g, 0, 0.05, 0);
        [[0, 1.4], [0, -1.4]].forEach(([x, z]) => mesh(B(N * KW + 0.5, 0.16, 0.12), lam("#2a2c34"), g, x, 0.08, z)); [-1, 1].forEach((sd) => mesh(B(0.12, 0.16, 2.9), lam("#2a2c34"), g, sd * (N * KW + 0.5) / 2, 0.08, 0));
        mesh(B(N * KW + 0.2, 0.04, 0.3), new T.MeshBasicMaterial({ color: "#c8202c", toneMapped: false }), g, 0, 0.12, -1.2);
        const keys = [], wm = new T.MeshLambertMaterial({ color: "#f4f1e8", emissive: "#1a1a1a" });
        for (let k = 0; k < N; k++) { const m = mesh(B(KW - 0.05, 0.08, 2.4), wm.clone(), g, x0 + k * KW, 0.14, 0.1); keys.push(m); }
        const blacks = []; [0, 1, 3, 4, 5, 7, 8, 10, 11, 12].forEach((k) => { const m = mesh(B(0.36, 0.1, 1.4), new T.MeshLambertMaterial({ color: "#0e0f13" }), g, x0 + k * KW + KW / 2, 0.24, -0.4); blacks.push(m); });
        // a light pole sign "Play me!" and a note burst
        cyl(-31 + (N * KW) / 2 + 0.6, 4.0, 0, 2.6, 0.05, 0.05, "#2b3138", 8); plate(textTex([["Play me!", 110, "#ffd84a", 800, 0.5]], { w: 512, h: 160, bg: "#14151a", border: "#ffd84a", bw: 8 }), -31 + (N * KW) / 2 + 0.6, 3.95, 2.3, 1.2, 0.38, { tone: false, two: true });
        const notesT = tex(64, 64, (c) => { c.fillStyle = "#ffd84a"; c.font = "bold 52px sans-serif"; c.textAlign = "center"; c.fillText("♪", 32, 50); });
        const notes = []; for (let k = 0; k < 4; k++) { const s = new T.Sprite(new T.SpriteMaterial({ map: notesT, transparent: true, depthWrite: false, toneMapped: false })); s.scale.set(0.4, 0.4, 1); g.add(s); notes.push(s); }
        const kid = npc({ col: RC(3), x: -32.0, y: 5.6, z: 0.18, yaw: 0, s: 0.8 }); const kid2 = npc({ col: RC(6), x: -29.1, y: 5.6, z: 0.18, yaw: 0, s: 0.85 });
        const tune = [0, 2, 4, 5, 7, 7, 9, 7, 5, 4, 2, 0, 4, 7, 11, 14];
        spot(-31, 6.5, 3, "#fff0c8", 1.0, 8, 1);
        return { frame: (t) => { const i = Math.floor(t * 2.2) % tune.length, a = tune[i], b = Math.max(0, Math.min(N - 1, 14 - tune[(i + 7) % tune.length]));
            keys.forEach((m, k) => { const on = k === a || k === b; m.position.y = on ? 0.1 : 0.14; m.material.emissive.set(on ? "#a07000" : "#1a1a1a"); m.material.color.set(on ? "#ffe27a" : "#f4f1e8"); });
            kid.g.position.x = WX(-31 + x0 + a * KW); kid.g.position.y = 0.14 + Math.abs(Math.sin(t * 6.9)) * 0.12; kid2.g.position.x = WX(-31 + x0 + b * KW); kid2.g.position.y = 0.14 + Math.abs(Math.cos(t * 6.9)) * 0.12;
            notes.forEach((s, k) => { const ph = (t * 0.8 + k / 4) % 1, src = k % 2 ? b : a; s.position.set(x0 + src * KW + Math.sin(ph * 6 + k) * 0.2, 0.6 + ph * 2, 0.1); s.material.opacity = 1 - ph; }); } };
      });

    // 28 a bench on the boardwalk with a box of chocolates, and a feather drifting down onto it
    nod("feather", "Forrest Gump", "A box of chocolates and a feather", "", "Boardwalk bench, east end",
      [176.5, 10.2, 1.6], [176.9, 13.1, 0.5], () => {
        // its own bench at the very east end, backed against the rail and facing the shops, a man in a light suit sitting on one side
        { const x = 176.8, y = 13.15, wood = lam("#8a6a48"), iron = lam("#2b3138"); box(x - 1.0, y - 0.25, x + 1.0, y + 0.25, 0.45, 0.52, wood); box(x - 1.0, y + 0.26, x + 1.0, y + 0.32, 0.55, 1.0, wood);
          [-0.9, 0.9].forEach((dx) => { box(x + dx - 0.04, y - 0.25, x + dx + 0.04, y + 0.3, 0, 0.5, iron); box(x + dx - 0.04, y + 0.28, x + dx + 0.04, y + 0.34, 0.5, 1.0, iron); box(x + dx - 0.04, y - 0.25, x + dx + 0.04, y + 0.3, 0.6, 0.66, iron); });
          SOL.push([x - 1.05, y - 0.3, x + 1.05, y + 0.4]); NPC_OBST.push([x, y, 1.2]);
          npc({ col: "#e8e2d0", x: x - 0.45, y: y + 0.02, sit: true, z: 0.45, yaw: Math.PI, look: { hair: "short", hairC: "#6a5a40", bottom: "#e8e2d0", bottomStyle: "pants", topStyle: "jacket" }, say: ["Life is like a box of chocolates", "You never know what you're gonna get"], sayEvery: 12 });
          const cs = new T.Group(); cs.position.copy(P3(x - 0.95, y - 0.62, 0)); cs.rotation.y = 0.3; scene.add(cs); mesh(B(0.5, 0.36, 0.16), lam("#6a4a32"), cs, 0, 0.2, 0); mesh(B(0.14, 0.04, 0.04), lam("#2b2018"), cs, 0, 0.4, 0); }
        const g = grp(177.3, 13.1, 0.52, Math.PI);
        mesh(B(0.34, 0.07, 0.26), lam("#f2e6c8"), g, 0, 0.035, 0); mesh(B(0.36, 0.012, 0.28), lam("#3a2416"), g, 0, 0.002, 0);
        const lid = new T.Group(); lid.position.set(0, 0.07, -0.13); lid.rotation.x = -1.9; g.add(lid); mesh(B(0.35, 0.012, 0.27), lam("#c8a070", "#1a1006"), lid, 0, 0, 0.135);
        plate(textTex([["Chocolates", 58, "#5a2a1a", 800, 0.55]], { w: 320, h: 80, bg: "#f2e6c8" }), 0, 0, 0, 0.3, 0.06, { g, tone: true }).position.set(0, 0.036, 0.132);
        for (let i = 0; i < 8; i++) { const c = mesh(Sp(0.032, 8, 6), lam(["#4a2a1a", "#6a3a20", "#3a1c10"][i % 3]), g, -0.12 + (i % 4) * 0.08, 0.075, -0.05 + Math.floor(i / 4) * 0.1); c.scale.y = 0.7; }
        const ft = tex(64, 128, (c) => { c.fillStyle = "#ffffff"; c.beginPath(); c.ellipse(32, 64, 14, 58, 0, 0, 7); c.fill(); c.strokeStyle = "#c8c8c8"; c.lineWidth = 2; c.beginPath(); c.moveTo(32, 6); c.lineTo(32, 124); c.stroke(); for (let y = 14; y < 120; y += 6) { c.strokeStyle = "rgba(200,200,200,.6)"; c.beginPath(); c.moveTo(32, y); c.lineTo(18, y - 6); c.moveTo(32, y); c.lineTo(46, y - 6); c.stroke(); } });
        const fe = new T.Mesh(new T.PlaneGeometry(0.13, 0.28), new T.MeshBasicMaterial({ map: ft, transparent: true, side: T.DoubleSide, toneMapped: false })); fe.userData.dyn = true; scene.add(fe);
        return { frame: (t) => { const c = (t % 18) / 18, k = Math.min(1, c / 0.8), land = 0.535; const y = 6 - (6 - land) * k; fe.position.copy(P3(176.4 + Math.sin(t * 1.1) * 0.7 * (1 - k), 12.6 + Math.cos(t * 0.8) * 0.5 * (1 - k), k >= 1 ? 0.02 : Math.max(0.02, y - 0.5))); fe.rotation.set(k >= 1 ? -Math.PI / 2 : Math.sin(t * 1.7) * 0.8, t * 0.6 * (1 - k), k >= 1 ? 0 : Math.sin(t * 1.3) * 0.6); fe.visible = c < 0.97; } };
      });

    // 31 a ghost ship in the fog (rebuilt in round 11): real hull shape, deck rails, three masts with yards and torn sails, rigging, lanterns
    nod("ghostship", "The Fog", "A glowing ghost ship in a fog bank", "", "Out at sea, north of the fairground",
      [-28, 12.5, 1.7], [-45, 130, 8], () => {
        const g = grp(-45, 130, -2.2, 0.5), gm = new T.MeshBasicMaterial({ color: "#7cffc8", transparent: true, opacity: 0.4, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false, side: T.DoubleSide }), gl = gm.clone(); gl.opacity = 0.85;
        const hp = new T.Shape(); hp.moveTo(-9, 4.2); hp.lineTo(-8.6, 1.2); hp.quadraticCurveTo(-6, -0.4, 0, -0.5); hp.quadraticCurveTo(7, -0.4, 10.5, 2.4); hp.lineTo(12.5, 4.0); hp.lineTo(9, 3.4); hp.lineTo(-6, 3.4); hp.lineTo(-6.4, 5.6); hp.lineTo(-9.3, 5.8); hp.lineTo(-9, 4.2);
        const hg = new T.ExtrudeGeometry(hp, { depth: 4.2, bevelEnabled: true, bevelThickness: 0.3, bevelSize: 0.3, bevelSegments: 2 }); hg.translate(0, 0, -2.1); mesh(hg, gm, g);
        for (let x = -8.5; x < 10; x += 0.9) [-2.2, 2.2].forEach((z) => mesh(C(0.04, 0.04, 0.8, 4), gm, g, x, x < -6 ? 6.2 : 3.8, z)); [-2.2, 2.2].forEach((z) => { mesh(B(15.5, 0.08, 0.08), gm, g, 1.8, 4.2, z); mesh(B(3.3, 0.08, 0.08), gm, g, -7.8, 6.6, z); });
        for (let k = 0; k < 6; k++) mesh(B(0.5, 0.4, 0.05), gl, g, -8 + k * 0.5, 4.6, 2.32);   // stern windows
        const bs = mesh(C(0.12, 0.2, 7, 6), gm, g, 13.5, 5.2, 0); bs.rotation.z = -1.2;   // bowsprit
        const sailT = tex(128, 128, (c) => { c.fillStyle = "#ffffff"; c.fillRect(0, 0, 128, 128); c.globalCompositeOperation = "destination-out"; for (let k = 0; k < 14; k++) { c.beginPath(); c.ellipse(Math.random() * 128, Math.random() * 128, 4 + Math.random() * 12, 3 + Math.random() * 8, Math.random() * 3, 0, 7); c.fill(); } c.beginPath(); c.moveTo(0, 128); for (let x = 0; x <= 128; x += 8) c.lineTo(x, 112 + Math.random() * 16); c.lineTo(128, 128); c.fill(); });
        const sm2 = new T.MeshBasicMaterial({ map: sailT, color: "#7cffc8", transparent: true, opacity: 0.45, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false, side: T.DoubleSide });
        const sails = []; [[-3.5, 15], [2.5, 19], [7.5, 13]].forEach(([x, h]) => { mesh(C(0.18, 0.28, h, 6), gm, g, x, 3.4 + h / 2, 0); [0.35, 0.62, 0.85].forEach((f, j) => { const w = 7 - j * 1.8; const yd = mesh(C(0.08, 0.08, w, 5), gm, g, x, 3.4 + h * f + 1.6, 0); yd.rotation.x = Math.PI / 2; const s = mesh(new T.PlaneGeometry(w * 0.95, h * 0.22, 6, 2), sm2, g, x + 0.25, 3.4 + h * f + 0.3, 0); s.rotation.y = Math.PI / 2; sails.push(s); });
          [-1, 1].forEach((sd) => { const a = new T.Vector3(x, 3.4 + h, 0), b = new T.Vector3(x - 1.5, 3.8, sd * 2.2); const r = mesh(C(0.025, 0.025, a.distanceTo(b), 3), gm, g); r.position.copy(a).add(b).multiplyScalar(0.5); r.quaternion.setFromUnitVectors(new T.Vector3(0, 1, 0), b.clone().sub(a).normalize()); }); });
        const lan = []; [[-9.2, 6.4], [12.6, 4.6], [2.5, 4.4]].forEach(([x, y]) => { const l = new T.Sprite(new T.SpriteMaterial({ map: haloT, color: "#7cffb0", transparent: true, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false })); l.position.set(x, y, 0); l.scale.set(3, 3, 1); g.add(l); lan.push(l); });
        const fogT = tex(128, 64, (c) => { const gr = c.createRadialGradient(64, 32, 4, 64, 32, 64); gr.addColorStop(0, "rgba(200,220,230,.55)"); gr.addColorStop(1, "rgba(200,220,230,0)"); c.fillStyle = gr; c.fillRect(0, 0, 128, 64); });
        for (let k = 0; k < 11; k++) { const f = new T.Sprite(new T.SpriteMaterial({ map: fogT, transparent: true, depthWrite: false, opacity: 0.55, color: "#a8b8c8" })); f.position.set((k - 5) * 8, 2.5 + (k % 3) * 2, (k % 2) * 7 - 3.5); f.scale.set(30, 11, 1); g.add(f); }
        return { frame: (t) => { const o = 0.32 + Math.sin(t * 0.4) * 0.12; gm.opacity = o; sm2.opacity = o + 0.08; lan.forEach((l, k) => (l.material.opacity = 0.6 + Math.sin(t * 3 + k * 2) * 0.3)); sails.forEach((s, k) => (s.rotation.x = Math.sin(t * 0.8 + k) * 0.06)); g.position.y = -2.2 + Math.sin(t * 0.5) * 0.3; g.rotation.z = Math.sin(t * 0.4) * 0.03; } };
      });

    // 33 the ringing phone booth, moved into the fairground (by the Ferris wheel line)
    nod("phone", "The Matrix", "A ringing phone booth with green code", "", "Fairground, north side",
      [-70, 7, 1.6], [-70, 12.6, 1.3], () => {
        const g = grp(-70, 12.7, 0.0, Math.PI); const fr = lam("#1d2a24");
        mesh(B(1.15, 0.14, 1.15), fr, g, 0, 2.6, 0); mesh(B(1.15, 0.12, 1.15), fr, g, 0, 0.06, 0); [[-0.52, -0.52], [0.52, -0.52], [-0.52, 0.52], [0.52, 0.52]].forEach(([x, z]) => mesh(B(0.09, 2.5, 0.09), fr, g, x, 1.3, z));
        const code = tex(128, 256, (c) => { c.fillStyle = "rgba(0,20,8,.55)"; c.fillRect(0, 0, 128, 256); c.font = "bold 14px monospace"; for (let x = 4; x < 128; x += 12) for (let y = 0; y < 256; y += 15) { const v = Math.random(); c.fillStyle = v > 0.9 ? "#d8ffe0" : `rgba(60,255,110,${v})`; c.fillText(String.fromCharCode(0x30a0 + Math.random() * 90), x, y); } }, [1, 1]);
        const cm = new T.MeshBasicMaterial({ map: code, transparent: true, toneMapped: false, side: T.DoubleSide, depthWrite: false }); [[0, -0.52, 0], [0.52, 0, 1], [-0.52, 0, 1]].forEach(([x, z, r]) => { const p = mesh(new T.PlaneGeometry(0.95, 2.25), cm, g, x, 1.3, z); p.rotation.y = r * Math.PI / 2; });
        const dor = new T.Group(); dor.position.set(0.5, 0, 0.52); dor.rotation.y = -0.9; g.add(dor); const dp = mesh(new T.PlaneGeometry(0.95, 2.25), cm, dor, -0.48, 1.3, 0); mesh(B(0.04, 2.3, 0.04), fr, dor, -0.95, 1.3, 0);
        mesh(B(0.28, 0.4, 0.12), lam("#111"), g, 0, 1.45, -0.44); const rx = mesh(B(0.08, 0.26, 0.08), lam("#111"), g, 0.08, 1.45, -0.36);
        plate(textTex([["PHONE", 110, "#ffffff", 800, 0.5]], { w: 512, h: 128, bg: "#14151a" }), 0, 0, 0, 0.9, 0.2, { g, tone: false }).position.set(0, 2.45, 0.58);
        const gl2 = new T.Sprite(new T.SpriteMaterial({ map: haloT, color: "#4cff80", transparent: true, opacity: 0.4, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false })); gl2.scale.set(3.2, 3.2, 1); gl2.position.set(0, 1.4, 0); g.add(gl2);
        SOL.push([-70.6, 12.1, -69.4, 13.3]);
        spot(-70, 12.0, 1.5, "#4cff80", 0.9, 6);
        return { frame: (t) => { code.offset.y = -(t * 0.35) % 1; const ring = (t % 6) < 1.6; rx.position.y = 1.45 + (ring ? Math.abs(Math.sin(t * 40)) * 0.02 : 0); gl2.material.opacity = ring ? 0.6 : 0.35; } };
      });

  }
  // ================= round 12 (PC only): much more scenery all round =================
  const SCN = { anim: [] };
  { let sd = 21; const rr = () => { sd = (sd * 16807) % 2147483647; return (sd - 1) / 2147483646; };
    const P3 = (x, y, h) => new T.Vector3(WX(x), h, WZ(y));
    const grp = (x, y, h, yaw) => { const g = new T.Group(); g.position.copy(P3(x, y, h)); g.rotation.y = yaw || 0; scene.add(g); return g; };
    const M = (geo, mat, g, x, y, z) => { const m = new T.Mesh(geo, typeof mat === "string" ? lam(mat) : mat); m.position.set(x || 0, y || 0, z || 0); g.add(m); return m; };
    const Bx = (w, h, d) => new T.BoxGeometry(w, h, d), Cy = (a, b, h, s) => new T.CylinderGeometry(a, b, h, s || 10);
    const halo = (g, x, y, z, c, s, o) => { const h = new T.Sprite(new T.SpriteMaterial({ map: haloT, color: c, transparent: true, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false, opacity: o || 0.7 })); h.position.set(x, y, z); h.scale.set(s, s, 1); g.add(h); return h; };
    const winT = (w, h, cols, rows, lit, bg) => tex(w, h, (c) => { c.fillStyle = bg; c.fillRect(0, 0, w, h); for (let r = 0; r < rows; r++) for (let k = 0; k < cols; k++) { c.fillStyle = Math.random() < lit ? (Math.random() < 0.8 ? "#ffe0a8" : "#bfe3ff") : "#1a1d26"; c.fillRect(k * w / cols + 2, r * h / rows + 2, w / cols - 4, h / rows - 4); } });

    // ---- a little marina west of the pier: floating docks on pontoons, dock lamps, moored boats bobbing with cabin lights ----
    { const dockM = new T.MeshLambertMaterial({ map: (() => { const t = plankT.clone(); t.needsUpdate = true; t.repeat.set(6, 1); return t; })() });
      const DY = 30, X1 = 104, X2 = 146;
      const dg = grp(0, 0, 0, 0); dg.position.set(0, 0, 0);
      M(Bx(X2 - X1, 0.2, 2.2), dockM, dg, WX((X1 + X2) / 2), -1.9, WZ(DY));                // main walkway along the pier side
      for (let x = X1 + 5; x < X2 - 2; x += 8) { M(Bx(1.4, 0.2, 9), dockM, dg, WX(x), -1.9, WZ(DY + 5.6)); M(Bx(1.4, 0.2, 9), dockM, dg, WX(x), -1.9, WZ(DY - 5.6)); }   // finger piers
      for (let x = X1 + 1; x < X2; x += 3) [DY - 1, DY + 1].forEach((y) => M(Cy(0.28, 0.28, 0.5, 8), "#d8d4c8", dg, WX(x), -2.15, WZ(y)));   // white pontoons
      for (let x = X1 + 2; x < X2; x += 8) [DY - 1.15, DY + 1.15].forEach((y) => { M(Cy(0.14, 0.14, 4.2, 8), "#5a4030", dg, WX(x), -1.0, WZ(y)); M(Cy(0.17, 0.17, 0.08, 8), "#8a8f98", dg, WX(x), 1.1, WZ(y)); });   // piles
      // gangway down from the pier, with rails
      { const a = P3(146, DY, 0), b = P3(141, DY, -1.8), d = b.clone().sub(a), L = d.length(), ang = Math.atan2(d.y, d.x); const gw = M(Bx(L, 0.1, 1.3), dockM, dg); gw.position.copy(a.clone().add(b).multiplyScalar(0.5)).add(new T.Vector3(0, -0.05, 0)); gw.rotation.z = ang; const st = "#cfd6df";
        // posts stand straight up off the ramp edge every metre, the top and middle rails run along them
        [-0.62, 0.62].forEach((o) => { for (let k = 0; k <= 5; k++) { const q = a.clone().lerp(b, 0.02 + k * 0.96 / 5); M(Bx(0.05, 1.0, 0.05), st, dg, q.x, q.y + 0.45, q.z + o); }
          [0.95, 0.5].forEach((h) => { const r = M(Bx(L, 0.05, 0.05), st, dg); r.position.copy(gw.position).add(new T.Vector3(0, h + 0.05, o)); r.rotation.z = ang; }); });
        for (let k = 0; k < 10; k++) { const q = a.clone().lerp(b, 0.06 + k * 0.88 / 9); const c = M(Bx(0.04, 0.03, 1.2), "#8a7050", dg, q.x, q.y + 0.01, q.z); c.rotation.z = ang; }
        M(Bx(0.5, 0.06, 1.4), "#8a8f98", dg, WX(146.2), -0.03, WZ(DY)); M(Bx(1.6, 0.2, 2.2), dockM, dg, WX(140.6), -1.9, WZ(DY)); }
      for (let x = X1 + 4; x < X2 - 1; x += 10) { M(Cy(0.05, 0.06, 2.2, 6), "#1d2a24", dg, WX(x), -0.7, WZ(DY + 1.0)); const b = M(new T.SphereGeometry(0.16, 8, 6), glow("#ffdca0"), dg, WX(x), 0.45, WZ(DY + 1.0)); halo(dg, WX(x), 0.45, WZ(DY + 1.0), "#ffcf8a", 1.8, 0.55); }
      plate(pool2, 125, DY, -1.78, 40, 8, { alpha: true, floor: true, add: true });
      // the boats: sailboats (mast, boom, furled sail, cabin with lit portholes) and little motor cruisers
      const BC = ["#f4f1e8", "#2a6fd6", "#e8e2d0", "#c8202c", "#1d5a3a", "#f4f1e8", "#ffd84a", "#f4f1e8"];
      let k = 0; for (let x = X1 + 9; x < X2 - 2; x += 8) [DY + 6, DY - 6].forEach((y, s) => { if (rr() < 0.15) return; const sail = rr() < 0.55, L = sail ? 6.5 : 5.2, g = grp(x + (s ? 0 : 0) + 1.9, y, -2.25, Math.PI / 2 + (rr() - 0.5) * 0.06);
        const hs = new T.Shape(); hs.moveTo(-L / 2, 0.9); hs.lineTo(L / 2 + 0.3, 0.9); hs.quadraticCurveTo(L / 2, 0.1, L / 2 - 0.8, -0.2); hs.lineTo(-L / 2 + 0.3, -0.2); hs.lineTo(-L / 2, 0.9);
        const hg = new T.ExtrudeGeometry(hs, { depth: sail ? 2.0 : 2.1, bevelEnabled: true, bevelThickness: 0.08, bevelSize: 0.08, bevelSegments: 2 }); hg.translate(0, 0, -(sail ? 1.0 : 1.05)); M(hg, lam(BC[k % BC.length], "#0a0a0a"), g);
        M(Bx(L * 0.95, 0.06, 1.9), "#b89a70", g, 0.1, 0.95, 0); M(Bx(L, 0.12, 0.06), "#2b3138", g, 0.1, 0.55, sail ? 1.08 : 1.13).visible = true;
        const cw = winT(128, 32, 5, 1, 0.7, "#e8e2d0"), cm = new T.MeshLambertMaterial({ map: cw, emissive: "#ffffff", emissiveMap: cw, emissiveIntensity: 0.6 });
        M(Bx(L * 0.38, 0.55, 1.4), cm, g, -0.2, 1.25, 0);
        if (sail) { M(Cy(0.05, 0.07, 8.5, 6), "#d8dde6", g, 0.5, 5.2, 0); const bm = M(Cy(0.05, 0.05, 2.8, 6), "#d8dde6", g, -0.9, 2.0, 0); bm.rotation.z = Math.PI / 2; const fs = M(Cy(0.16, 0.12, 2.6, 8), "#2a4a8a", g, -0.9, 2.12, 0); fs.rotation.z = Math.PI / 2;
          const tl = M(new T.SphereGeometry(0.07, 6, 5), glow("#ffffff"), g, 0.5, 9.5, 0); halo(g, 0.5, 9.5, 0, "#ffffff", 0.9, 0.5);
          [[-L / 2 + 0.2, 1.0], [L / 2, 1.0]].forEach(([sx, sy]) => { const a = new T.Vector3(0.5, 9.4, 0), b = new T.Vector3(sx, sy, 0), r = M(Cy(0.008, 0.008, a.distanceTo(b), 3), "#cfd6df", g); r.position.copy(a).add(b).multiplyScalar(0.5); r.quaternion.setFromUnitVectors(new T.Vector3(0, 1, 0), b.clone().sub(a).normalize()); }); }
        else { M(Bx(0.9, 0.4, 1.5), "#1a2333", g, 0.6, 1.25, 0); M(Bx(1.3, 0.06, 1.6), "#f4f1e8", g, 0.2, 1.55, 0); M(Bx(0.4, 0.4, 0.4), "#3a3e48", g, -L / 2 + 0.3, 0.9, 0); }
        [[L / 2 + 0.1, "#3cff6a", 0.5], [L / 2 + 0.1, "#ff3a3a", -0.5]].forEach(([nx, c, z]) => { M(new T.SphereGeometry(0.06, 6, 5), glow(c), g, nx, 1.0, z); });
        g.traverse((o) => (o.userData.dyn = true)); SCN.anim.push((t) => { g.position.y = -2.25 + Math.sin(t * 0.9 + x * 0.3 + s) * 0.08; g.rotation.x = Math.sin(t * 0.7 + x) * 0.03; g.rotation.z = Math.sin(t * 0.6 + x * 0.5) * 0.025; }); k++; });
      }

    // ---- boats out at sea: fishing boats with deck lights, and a big cruise ship slowly crossing the horizon ----
    [[60, 150, 0.4], [210, 190, 2.4], [-80, 210, 1.1], [330, 140, 3.0]].forEach(([x, y, yaw], i) => { const g = grp(x, y, -2.3, yaw);
      const hs = new T.Shape(); hs.moveTo(-4, 1.3); hs.lineTo(4.6, 1.6); hs.quadraticCurveTo(4.2, 0, 2.5, -0.4); hs.lineTo(-3.6, -0.4); hs.lineTo(-4, 1.3); const hg = new T.ExtrudeGeometry(hs, { depth: 3, bevelEnabled: false }); hg.translate(0, 0, -1.5);
      M(hg, lam(["#c8202c", "#2a6fd6", "#1d5a3a", "#e8e2d0"][i], "#060606"), g); M(Bx(2.4, 1.8, 2.4), "#e8e2d0", g, -0.8, 2.4, 0); M(Bx(2.42, 0.5, 2.42), lam("#ffe0a8", "#a07030"), g, -0.8, 2.8, 0);
      M(Cy(0.08, 0.08, 6, 6), "#d8dde6", g, 1.6, 4.4, 0); const boom = M(Cy(0.05, 0.05, 5, 6), "#d8dde6", g, 2.6, 4.0, 0); boom.rotation.z = -0.9;
      M(new T.SphereGeometry(0.18, 8, 6), glow("#ffffff"), g, 1.6, 7.4, 0); halo(g, 1.6, 7.4, 0, "#ffffff", 3, 0.6); halo(g, 2.5, 2.4, 0, "#ffe9b0", 7, 0.35);
      g.traverse((o) => (o.userData.dyn = true)); SCN.anim.push((t) => { g.position.y = -2.3 + Math.sin(t * 0.8 + i) * 0.25; g.rotation.z = Math.sin(t * 0.6 + i * 2) * 0.05; g.rotation.x = Math.sin(t * 0.5 + i) * 0.04; }); });
    { const g = new T.Group(); scene.add(g);   // round 14: rebuilt as one solid ship, shaped hull and decks, rows of lit cabins
      const plan = (x1, x2, hw, nose) => { const s = new T.Shape(); s.moveTo(x1, -hw); s.lineTo(x2 - nose, -hw); s.quadraticCurveTo(x2 - nose * 0.25, -hw * 0.8, x2, 0); s.quadraticCurveTo(x2 - nose * 0.25, hw * 0.8, x2 - nose, hw); s.lineTo(x1, hw); s.quadraticCurveTo(x1 - 2.5, 0, x1, -hw); return s; };
      const slab = (x1, x2, hw, nose, y0, ht, mat) => { const geo = new T.ExtrudeGeometry(plan(x1, x2, hw, nose), { depth: ht, bevelEnabled: false, curveSegments: 10 }); geo.rotateX(-Math.PI / 2); const m = new T.Mesh(geo, typeof mat === "string" ? lam(mat) : mat); m.position.y = y0; g.add(m); return m; };
      const win = (n, lit) => { const t = winT(1024, 32, n, 1, lit, "#f4f1e8"); return new T.MeshLambertMaterial({ map: t, emissive: "#ffffff", emissiveMap: t, emissiveIntensity: 0.75, side: T.DoubleSide }); };
      slab(-46, 50, 7, 24, -1, 3.2, "#1d2a3a"); slab(-46, 50, 7, 24, 2.2, 0.5, "#c8202c"); slab(-46, 50, 7, 24, 2.7, 6.3, "#f4f1e8");
      slab(-41, 36, 6.4, 14, 9, 3, "#eef0f2"); slab(-37, 28, 6.0, 10, 12, 3, "#eef0f2"); slab(-32, 18, 5.4, 7, 15, 3, "#eef0f2"); slab(-26, 8, 4.6, 5, 18, 2.6, "#e2e6ea");
      [[-45, 24, 4.6, 1], [-45, 24, 7.2, 1]].forEach(([x1, x2, y]) => [-1, 1].forEach((s) => { const p = new T.Mesh(new T.PlaneGeometry(x2 - x1, 0.9), win(64, 0.8)); p.position.set((x1 + x2) / 2, y, s * 7.02); g.add(p); }));
      [[-40, 21, 6.42, 10.5], [-36, 17, 6.02, 13.5], [-31, 10, 5.42, 16.5], [-25, 2, 4.62, 19.3]].forEach(([x1, x2, z, y]) => [-1, 1].forEach((s) => { const p = new T.Mesh(new T.PlaneGeometry(x2 - x1, 1.3), win(48, 0.85)); p.position.set((x1 + x2) / 2, y, s * z); g.add(p); }));
            for (let x = -34; x <= 20; x += 6) [-1, 1].forEach((s) => { const lb = M(new T.CylinderGeometry(0.7, 0.7, 4, 8), "#ff7a1a", g, x, 12.75, s * 6.2); lb.rotation.z = Math.PI / 2; });
      [-14, -2].forEach((x) => { const f = M(new T.CylinderGeometry(2.0, 2.4, 7, 16), "#c8202c", g, x, 24, 0); f.rotation.z = 0.12; const c = M(new T.CylinderGeometry(2.02, 2.05, 1.4, 16), "#1d1e24", g, x - 0.4, 27.2, 0); c.rotation.z = 0.12; });
      M(Cy(0.25, 0.3, 14, 8), "#d8dde6", g, 40, 15, 0); M(Cy(0.25, 0.3, 12, 8), "#d8dde6", g, -38, 18, 0);
      M(new T.SphereGeometry(0.5, 8, 6), glow("#ffffff"), g, 40, 22.2, 0); halo(g, 40, 22.2, 0, "#ffffff", 6, 0.7); M(new T.SphereGeometry(0.45, 8, 6), glow("#ff3030"), g, 12, 19, -4.8); M(new T.SphereGeometry(0.45, 8, 6), glow("#30ff50"), g, 12, 19, 4.8);
      for (let k = 0; k <= 30; k++) { const u = k / 30, x = 40 - u * 78, y = (u < 0.5 ? 22 - u * 2 * 4 : 18 + (u - 0.5) * 2 * 6) - Math.sin(u * 2 * Math.PI) * 0.8; M(new T.SphereGeometry(0.32, 6, 5), glow(["#ffd84a", "#ff6fa8", "#3fe0e8"][k % 3]), g, x, y, 0); }
      halo(g, 0, 8, 0, "#ffe9b0", 60, 0.18); g.traverse((o) => (o.userData.dyn = true));
      SCN.anim.push((t) => { const x = window.SHIPX !== undefined ? window.SHIPX : -400 + ((t * 2.2) % 900); g.position.copy(P3(x, 250, -2.4)); g.visible = x > -350 && x < 450; }); }

    // ---- sky: a plane passing high up with blinking lights, now and then a shooting star, a few soft clouds drifting ----
    { const g = new T.Group(); scene.add(g); M(Cy(0.8, 0.8, 14, 8), "#c8cdd6", g, 0, 0, 0).rotation.z = Math.PI / 2; M(Bx(4, 0.3, 26), "#c8cdd6", g, 0.5, 0, 0);
      const r = M(new T.SphereGeometry(0.4, 6, 5), glow("#ff2020"), g, 0.5, 0, -13), gr = M(new T.SphereGeometry(0.4, 6, 5), glow("#20ff40"), g, 0.5, 0, 13), w = M(new T.SphereGeometry(0.5, 6, 5), glow("#ffffff"), g, -7, 1, 0);
      const hr = halo(g, 0.5, 0, -13, "#ff3030", 8), hg = halo(g, 0.5, 0, 13, "#30ff50", 8), hw = halo(g, -7, 1, 0, "#ffffff", 10); g.traverse((o) => (o.userData.dyn = true));
      SCN.anim.push((t) => { const c = (t % 140) / 140; g.visible = c < 0.5; g.position.copy(P3(-400 + c * 2 * 900, 230 - c * 120, 110)); g.rotation.y = 0.18; const on = (t % 1.2) < 0.15; hw.visible = w.visible = on; hr.material.opacity = hg.material.opacity = 0.5 + Math.sin(t * 2) * 0.2; }); }
    { const st = new T.Mesh(new T.PlaneGeometry(1, 1), new T.MeshBasicMaterial({ map: tex(256, 16, (c) => { const gr = c.createLinearGradient(0, 0, 256, 0); gr.addColorStop(0, "rgba(255,255,255,0)"); gr.addColorStop(1, "rgba(255,255,255,1)"); c.fillStyle = gr; c.fillRect(0, 6, 256, 4); }), transparent: true, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false, fog: false, side: T.DoubleSide })); scene.add(st); st.userData.dyn = true;
      SCN.anim.push((t) => { const n = Math.floor(t / 13), c = (t % 13); st.visible = c < 0.9; if (!st.visible) return; const sx = -200 + ((n * 137) % 500), sy = 300 + ((n * 71) % 200), h = 140 + ((n * 53) % 60); st.position.copy(P3(sx + c * 90, sy, h - c * 35)); st.scale.set(40, 1.2, 1); st.rotation.set(0, 0, -0.37); st.lookAt(camera.position); st.rotateZ(-0.37); st.material.opacity = Math.sin(c / 0.9 * Math.PI); }); }
    { const cT = tex(256, 128, (c) => { for (let k = 0; k < 14; k++) { const x = 30 + Math.random() * 196, y = 50 + Math.random() * 40, r = 20 + Math.random() * 26, g2 = c.createRadialGradient(x, y, 2, x, y, r); g2.addColorStop(0, "rgba(150,165,200,.42)"); g2.addColorStop(1, "rgba(150,165,200,0)"); c.fillStyle = g2; c.fillRect(x - r, y - r, r * 2, r * 2); } });
      const cl = []; for (let k = 0; k < 9; k++) { const s = new T.Sprite(new T.SpriteMaterial({ map: cT, transparent: true, depthWrite: false, opacity: 0.55, fog: false })); s.scale.set(140 + k * 10, 50, 1); scene.add(s); s.userData.dyn = true; cl.push({ s, x: -400 + k * 120, y: 280 + (k % 3) * 120, h: 110 + (k % 4) * 18 }); }
      SCN.anim.push((t) => cl.forEach((c) => { const x = ((c.x + t * 1.3 + 500) % 1100) - 500; c.s.position.copy(P3(x, c.y, c.h)); })); }

    // ---- a railway behind the town: gravel bed, rails, a lit passenger train running end to end through its own tunnels ----
    { const RYr = -62; box(-300, RYr - 2.2, -72, RYr + 2.2, -0.6, 0.12, lam("#4a4640")); [-0.72, 0.72].forEach((o) => box(-300, RYr + o - 0.05, -72, RYr + o + 0.05, 0.12, 0.3, lam("#8a8f98")));
      const ties = new T.InstancedMesh(Bx(0.25, 0.12, 2.4), lam("#3a2a1c"), 1360), d = new T.Object3D(); let n = 0; for (let x = -299; x < -73; x += 0.6) { d.position.copy(P3(x, RYr, 0.16)); d.updateMatrix(); ties.setMatrixAt(n++, d.matrix); } ties.count = n; scene.add(ties);
      for (let x = -280; x < -80; x += 40) { cyl(x, RYr - 2.6, 0, 6.5, 0.12, 0.14, "#6a5a48", 6); box(x - 0.1, RYr - 2.7, x + 0.1, RYr + 2.0, 6.2, 6.35, lam("#6a5a48")); }   // overhead wire poles
      box(-300, RYr + 0.0 - 0.02, -72, RYr + 0.02, 6.0, 6.04, lam("#1d1e24"));
      [[-297, 1], [-73, -1]].forEach(([px, f]) => { const g = grp(px, RYr, 0, f > 0 ? Math.PI / 2 : -Math.PI / 2); const sm = lam("#5a5660"); M(Bx(10, 9, 2.5), sm, g, 0, 4.5, -1.3); const mo = M(Bx(4.2, 5.6, 2.6), new T.MeshBasicMaterial({ color: "#05060a" }), g, 0, 2.8, -1.2); const ar = M(new T.CylinderGeometry(2.1, 2.1, 2.6, 16, 1, false, 0, Math.PI), new T.MeshBasicMaterial({ color: "#05060a" }), g, 0, 5.6, -1.2); ar.rotation.set(Math.PI / 2, 0, -Math.PI / 2); });
      const tr = new T.Group(); scene.add(tr); const carT = winT(256, 32, 10, 1, 0.9, "#2a4a8a"), carM = new T.MeshLambertMaterial({ map: carT, emissive: "#ffffff", emissiveMap: carT, emissiveIntensity: 0.7 });
      const loco = new T.Group(); tr.add(loco); M(Bx(14, 3.6, 3), "#c8202c", loco, 0, 2.3, 0); M(Bx(2.5, 1.4, 2.8), "#1a2333", loco, 5.6, 3.6, 0); M(Bx(14.05, 0.35, 3.05), "#ffd84a", loco, 0, 1.6, 0); M(Bx(0.06, 1.0, 2.4), glow("#bfe3ff"), loco, 7.02, 3.3, 0); [-1, 1].forEach((s) => M(Bx(1.6, 0.8, 0.04), glow("#ffe0a8"), loco, 5.4, 3.4, s * 1.52)); M(Bx(14, 0.5, 2.6), "#1d1e24", loco, 0, 0.45, 0); M(new T.SphereGeometry(0.3, 8, 6), glow("#fff4d0"), loco, 7.05, 2.4, 0); halo(loco, 7.2, 2.4, 0, "#fff4d0", 6, 0.8);
      const cars = [loco]; for (let k = 1; k < 7; k++) { const c = new T.Group(); tr.add(c); M(Bx(14, 3.4, 3), carM, c, 0, 2.2, 0); M(Bx(14.1, 0.4, 3.1), "#1d2a3a", c, 0, 4.0, 0); M(Bx(14.1, 0.5, 3.1), "#1d2a3a", c, 0, 0.6, 0); cars.push(c); }
      cars.forEach((c) => c.traverse((o) => (o.userData.dyn = true)));
      SCN.anim.push((t) => { const span = 226 + 7 * 15 + 120, head = -300 + ((t * 12) % span); cars.forEach((c, k) => { const x = head - k * 15; c.position.copy(P3(x, RYr, 0.3)); c.visible = x > -298 && x < -74; }); }); }

    // ---- the beach gets a lit tiki bar (can't go in), deck chairs, a sandcastle, kayaks on a rack, more umbrellas and towels ----
    { const bx = 215, by = -18, g = grp(bx, by, -0.25, 0); const wood = lam("#8a6040"), thatch = lam("#c8a060", "#1a1206");
      M(Bx(8, 1.15, 2.2), wood, g, 0, 0.58, 1.6); M(Bx(8.3, 0.12, 2.5), lam("#5a3a20"), g, 0, 1.2, 1.6); [-3.8, -1.3, 1.3, 3.8].forEach((x) => [-0.4, 2.8].forEach((z) => M(Cy(0.12, 0.14, 3.6, 6), wood, g, x, 1.8, z)));
      [-1, 1].forEach((s) => { const r = M(Bx(9.4, 0.35, 2.6), thatch, g, 0, 4.15, 1.2 + s * 1.05); r.rotation.x = s * 0.55; for (let k = 0; k < 24; k++) { const f = M(Bx(0.06, 0.5, 0.05), thatch, g, -4.6 + k * 0.4, 3.35, 1.2 + s * 2.15); f.rotation.x = s * 0.2; } }); M(Cy(0.16, 0.16, 9.6, 8), wood, g, 0, 4.75, 1.2).rotation.z = Math.PI / 2;
      M(Bx(7.6, 2.6, 0.2), wood, g, 0, 1.3, -0.6); for (let k = 0; k < 19; k++) M(Cy(0.09, 0.09, 2.6, 6), lam(k % 2 ? "#a8844a" : "#8f6e3a"), g, -3.6 + k * 0.4, 1.3, -0.74); plate(textTex([["TIKI BAR", 150, "#ffd84a", 900, 0.5], ["cold drinks · tacos · good vibes", 56, "#f4efe6", 600, 0.82]], { w: 1024, h: 300, bg: "#5a2a14" }), bx, by - 0.86, 1.6, 4.4, 1.3, { ry: Math.PI, g: null }); for (let k = 0; k < 14; k++) M(new T.CylinderGeometry(0.06, 0.08, 0.32, 8), glow(["#ffd84a", "#7cff7a", "#ff6fa8", "#3fe0e8"][k % 4]), g, -3.4 + k * 0.52, 2.0, -0.45);
      M(Bx(7.6, 0.06, 0.3), lam("#5a3a20"), g, 0, 1.82, -0.45); neon("TIKI BAR", "#ff9a3a", bx, by + 2.9, 3.9, 4, 0.8, { size: 150 });
      for (let k = 0; k < 6; k++) { const x = -3.3 + k * 1.3; M(Cy(0.25, 0.25, 0.08, 10), "#c8202c", g, x, 0.9, 3.2); M(Cy(0.04, 0.04, 0.85, 6), "#2b3138", g, x, 0.45, 3.2); if (k % 2 === 0) npc({ col: RC(k + 3), x: bx + x, y: by + 3.25, sit: true, z: 0.62, yaw: Math.PI, say: k === 2 ? ["Two coconut drinks!", "Best sunset spot"] : null, sayEvery: 10 }); }
      const pts = []; for (let k = 0; k <= 20; k++) pts.push(new T.Vector3(-4 + k * 0.4, 3.4 - Math.sin(k / 20 * Math.PI) * 0.35, 2.9)); for (let k = 0; k <= 20; k++) M(new T.SphereGeometry(0.08, 6, 5), glow(["#ffd84a", "#ff6fa8", "#3fe0e8"][k % 3]), g, pts[k].x, pts[k].y, pts[k].z);
      const pl = plight("#ffb070", 1.6, 16, bx, by + 3, 3); plate(pool2, bx, by + 2, -0.22, 14, 10, { alpha: true, floor: true, add: true }); SOL.push([bx - 4.2, by - 1, bx + 4.2, by + 3]);
      // deck chairs with striped cloth facing the sea
      [[238, 11], [240, 11], [246, 12], [248, 12], [256, 10]].forEach(([x, y], i) => { const c = grp(x, y, -0.25, Math.PI); [-0.3, 0.3].forEach((o) => { const l = M(Bx(0.05, 0.05, 1.3), wood, c, o, 0.35, 0); l.rotation.x = 0.5; }); const cloth = M(Bx(0.55, 0.02, 1.2), lam(["#c8202c", "#2a6fd6", "#1d8f6e"][i % 3]), c, 0, 0.42, 0); cloth.rotation.x = 0.5; });
      // sandcastle with towers and a little flag
      { const s = grp(205, 14, -0.9, 0), sand = lam("#c9b083"); M(Bx(2, 0.6, 2), sand, s, 0, 0.3, 0); [[-0.9, -0.9], [0.9, -0.9], [-0.9, 0.9], [0.9, 0.9]].forEach(([a, b]) => { M(Cy(0.3, 0.36, 1.0, 10), sand, s, a, 0.5, b); M(new T.ConeGeometry(0.34, 0.4, 10), sand, s, a, 1.2, b); }); M(Cy(0.45, 0.5, 1.4, 12), sand, s, 0, 0.9, 0); M(Cy(0.01, 0.01, 0.6, 4), "#e9e2cf", s, 0, 1.9, 0); M(Bx(0.25, 0.15, 0.01), glow("#ff3a3a"), s, 0.13, 2.1, 0); M(Cy(0.12, 0.16, 0.3, 8), "#ff6fa8", s, 1.6, 0.15, 0.6); }
      [[250, -10], [262, -6]].forEach(([x, y], i) => { const fp = grp(x, y, (y < 12 ? -0.25 : -0.25 - 1.75 * ((u) => u * u * (3 - 2 * u))(Math.min(1, (y - 12) / 22))), 0); M(Cy(0.9, 1.0, 0.25, 12), "#6a6a70", fp, 0, 0.12, 0); halo(fp, 0, 0.6, 0, "#ff9a3a", 3, 0.7); }); }
  }
  // ================= round 14: Ben's yes picks from the second movie-nod list =================
  const NODS13 = [];
  { const P3 = (x, y, h) => new T.Vector3(WX(x), h, WZ(y));
    const grp = (x, y, h, yaw, par) => { const g = new T.Group(); g.position.copy(P3(x, y, h)); g.rotation.y = yaw || 0; (par || scene).add(g); return g; };
    const mesh = (geo, mat, g, x, y, z) => { const m = new T.Mesh(geo, typeof mat === "string" ? lam(mat) : mat); m.position.set(x || 0, y || 0, z || 0); g.add(m); return m; };
    const B = (w, h, d) => new T.BoxGeometry(w, h, d), C = (rt, rb, h, s) => new T.CylinderGeometry(rt, rb, h, s || 12), Sp = (r, a, b) => new T.SphereGeometry(r, a || 12, b || 10);
    const sm = (u) => u * u * (3 - 2 * u), bh = (y) => (y < -24 ? 0.06 - 0.31 * sm((y + 29.3) / 5.3) : y < 12 ? -0.25 : y < 34 ? -0.25 - 1.75 * sm((y - 12) / 22) : -2.0 - (y - 34) * 0.32);
    const addM = (c, o) => new T.MeshBasicMaterial({ color: c, transparent: true, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false, opacity: o === undefined ? 1 : o, side: T.DoubleSide });
    const halo = (g, x, y, z, c, s, o) => { const h = new T.Sprite(new T.SpriteMaterial({ map: haloT, color: c, transparent: true, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false, opacity: o || 0.7 })); h.position.set(x, y, z); h.scale.set(s, s, 1); g.add(h); return h; };
    const dyn = (g) => g.traverse((o) => (o.userData.dyn = true));
    const nod = (id, film, title, blurb, where, cam, look, build) => { const n0 = scene.children.length; const r = build() || {}; const objs = scene.children.slice(n0); NODS13.push({ id, film, title, blurb, where, cam, look, objs, frame: r.frame }); };
    const brickT = tex(256, 256, (c) => { c.fillStyle = "#3a2a24"; c.fillRect(0, 0, 256, 256); for (let r = 0; r < 16; r++) for (let k = -1; k < 9; k++) { const o = r % 2 ? 16 : 0; c.fillStyle = `hsl(${8 + Math.random() * 10},${40 + Math.random() * 15}%,${26 + Math.random() * 10}%)`; c.fillRect(k * 32 + o + 1, r * 16 + 1, 30, 14); } });
    const woodM = lam("#8a6040"), darkW = lam("#5a3a20"), metal = lam("#8a8f98"), white = lam("#f4f1e8");
    const lampPost = (g, x, y, z, h) => { mesh(C(0.05, 0.07, h, 8), "#1d2a24", g, x, y + h / 2, z); mesh(Sp(0.17), glow("#ffdca0"), g, x, y + h + 0.1, z); halo(g, x, y + h + 0.1, z, "#ffcf8a", 2.2, 0.55); };

    // ---- the station by the fairground: platform, canopy, lamps, and two nods on it ----
    { const g = grp(-95, -57.9, 0, 0); const st = lam("#9a948a");
      mesh(B(34, 0.9, 3.4), st, g, 0, 0.45, 0); mesh(B(34, 0.06, 0.3), lam("#ffd84a"), g, 0, 0.93, -1.55);   // platform + yellow edge line
      for (let x = -15; x <= 15; x += 6) { mesh(C(0.1, 0.1, 3.2, 8), "#2a4a3a", g, x, 2.5, 0.9); } mesh(B(33, 0.18, 2.6), "#2a4a3a", g, 0, 4.15, 0.5); mesh(B(33, 0.08, 2.4), lam("#c8202c"), g, 0, 4.29, 0.5);
      plate(textTex([["GLOWFIN BAY", 120, "#ffffff", 800, 0.62]], { w: 1024, h: 160, bg: "#1d3a6a" }), 0, 0, 0, 3.6, 0.56, { g, tone: true }).position.set(0, 3.55, 0.1); plate(textTex([["GLOWFIN BAY", 120, "#ffffff", 800, 0.62]], { w: 1024, h: 160, bg: "#1d3a6a" }), 0, 0, 0, 3.6, 0.56, { g, tone: true, ry: Math.PI }).position.set(0, 3.55, 0.08);
      mesh(C(0.02, 0.02, 0.7, 4), "#2b3138", g, -1.6, 3.9, 0.09); mesh(C(0.02, 0.02, 0.7, 4), "#2b3138", g, 1.6, 3.9, 0.09);
      [-13, -4, 5, 13].forEach((x) => { mesh(B(1.1, 0.06, 0.25), glow("#fff4d8"), g, x, 4.03, 0.5); mesh(B(1.2, 0.08, 0.32), "#2b3138", g, x, 4.08, 0.5); halo(g, x, 3.98, 0.5, "#fff0c8", 1.3, 0.35);   /* round 16: small glow hugging the lamp, the big ones looked like lights floating in the air */ });
      plate(pool2, -95, -57.9, 0.92, 30, 6, { alpha: true, floor: true, add: true });
      mesh(B(2.0, 0.08, 0.5), darkW, g, 9, 1.35, 1.1); mesh(B(2.0, 0.5, 0.08), darkW, g, 9, 1.65, 1.35); [-0.9, 0.9].forEach((x) => mesh(B(0.08, 0.45, 0.5), "#2b3138", g, 9 + x, 1.12, 1.1));   // bench (Paddington's)
      [-14, 14].forEach((x) => { mesh(B(0.5, 0.9, 3.4), st, g, x * 1.2, 0.45, 0); }); }
    nod("platform", "Harry Potter", "A luggage trolley half way into a brick pillar", "On the little station by the fairground, a trolley piled with a trunk and an empty birdcage is half way through a solid brick pillar.", "The railway station, past the fairground",
      [-101.2, -60.4, 2.1], [-97.8, -58.2, 1.4], () => {
        const p = grp(-97, -58.2, 0.9, 0); mesh(B(1.3, 3.2, 1.3), new T.MeshLambertMaterial({ map: brickT }), p, 0, 1.6, 0); mesh(B(1.45, 0.15, 1.45), "#6a5a50", p, 0, 3.25, 0);
        plate(textTex([["9", 160, "#ffffff", 800, 0.7]], { w: 256, h: 256, bg: "#1d3a6a", border: "#ffffff", bw: 8 }), 0, 0, 0, 0.32, 0.32, { g: p, tone: true, ry: -Math.PI / 2 }).position.set(-0.66, 2.3, 0);
        const r = mesh(new T.RingGeometry(0.2, 0.75, 32), addM("#9fd8ff", 0.25), p, -0.66, 0.9, 0); r.rotation.y = -Math.PI / 2;
        const tr = grp(-98.4, -58.2, 0.9, -Math.PI / 2); // trolley points +x into the pillar; the front half is inside the bricks
        mesh(B(0.7, 0.05, 1.3), metal, tr, 0, 0.25, 0.3); [-0.32, 0.32].forEach((x) => { mesh(B(0.04, 1.0, 0.04), metal, tr, x, 0.75, -0.35); mesh(C(0.1, 0.1, 0.06, 10), "#1a1a1a", tr, x, 0.1, -0.3).rotation.z = Math.PI / 2; });
        const hd = mesh(C(0.025, 0.025, 0.72, 6), "#c8202c", tr, 0, 1.25, -0.38); hd.rotation.z = Math.PI / 2;
        mesh(B(0.62, 0.42, 0.95), "#6a3a1a", tr, 0, 0.5, 0.35); mesh(B(0.64, 0.05, 0.97), "#c9a14a", tr, 0, 0.72, 0.35); mesh(B(0.5, 0.3, 0.6), "#8a2a24", tr, 0, 0.87, 0.2);
        const cage = grp(-98.4, -58.35, 2.18, 0); mesh(C(0.2, 0.2, 0.04, 14), "#c9a14a", cage, 0, 0, 0); for (let k = 0; k < 10; k++) { const a = k / 10 * Math.PI * 2; mesh(C(0.008, 0.008, 0.42, 3), "#c9a14a", cage, Math.cos(a) * 0.19, 0.21, Math.sin(a) * 0.19); } mesh(new T.SphereGeometry(0.2, 12, 6, 0, Math.PI * 2, 0, Math.PI / 2), new T.MeshLambertMaterial({ color: "#c9a14a", wireframe: true }), cage, 0, 0.42, 0);
        return { frame: (t) => { r.material.opacity = 0.18 + Math.sin(t * 2) * 0.08; r.rotation.x = t * 0.4; } };
      });
    nod("standbyme", "Stand by Me", "Four kids walking the old railway line", "Four kids walk along a rusty old branch line behind the fairground, two balancing on the rails with their arms out.", "The old branch line behind the fairground",
      [-166, -50.5, 1.9], [-177, -54.6, 0.9], () => {
        const Y = -54.6; box(-282, Y - 1.2, -114, Y + 1.2, -0.2, 0.08, lam("#5a5048")); [-0.72, 0.72].forEach((o) => box(-282, Y + o - 0.05, -114, Y + o + 0.05, 0.08, 0.22, lam("#7a5a40")));
        const ties = new T.InstancedMesh(B(0.25, 0.1, 2.2), lam("#3a2a1c"), 300), d = new T.Object3D(); let n = 0; for (let x = -281; x < -115; x += 0.7) { d.position.copy(P3(x, Y, 0.12)); d.updateMatrix(); ties.setMatrixAt(n++, d.matrix); } ties.count = n; scene.add(ties);
        box(-115, Y - 1, -114.2, Y + 1, 0, 1.0, lam("#8a2a24"));   // buffer stop
        const kids = [[0.72, "#2a6fd6"], [-0.72, "#c8202c"], [1.6, "#3fae7a"], [-1.6, "#e8e2d0"]].map(([o, c], i) => { const k = friend(c, 0.8); k.position.copy(P3(-150, Y + o, i < 2 ? 0.22 : 0.08)); k.rotation.y = -Math.PI / 2; scene.add(k); dyn(k); return { k, o, i }; });
        return { frame: (t) => kids.forEach(({ k, o, i }) => { const x = -122 - ((t * 0.9 + 600) % 150) - Math.abs(i - 1.5) * 0.4; k.position.x = WX(x); k.position.y = (i < 2 ? 0.22 : 0.08) + Math.abs(Math.sin(t * 4.6 + i)) * 0.03; k.visible = x > -270; poseWalk(k, t * 4.6 + i, 0.4); if (i < 2) { const L = k.userData.limbs; L.arms.forEach((a) => { a.rotation.x = 0; a.rotation.z = (a === L.arms[0] ? -1 : 1) * (1.35 + Math.sin(t * 2 + i) * 0.15); }); k.rotation.z = Math.sin(t * 2.2 + i) * 0.06; } }) };
      });
    nod("nemo", "Finding Nemo", "A little striped fish in a tank", "A round fish tank on a stand outside the arcade, with an orange-and-white striped fish and a blue one swimming round a little castle.", "Outside the Tidepool Arcade",
      [126.8, 1.6, 1.5], [124.6, 1.4, 1.15], () => {
        const g = grp(124.6, 1.4, 0, 0); mesh(C(0.3, 0.36, 0.8, 12), "#2b3138", g, 0, 0.4, 0);
        mesh(Sp(0.42, 24, 16), new T.MeshPhongMaterial({ color: "#7fd8ff", transparent: true, opacity: 0.32, shininess: 100, specular: "#ffffff", depthWrite: false }), g, 0, 1.22, 0); mesh(C(0.3, 0.3, 0.06, 20), "#e8d8a0", g, 0, 0.88, 0);
        mesh(C(0.08, 0.1, 0.25, 8), "#9a948a", g, 0.12, 1.02, 0.05); mesh(new T.ConeGeometry(0.09, 0.12, 8), "#c8202c", g, 0.12, 1.2, 0.05); for (let k = 0; k < 5; k++) mesh(C(0.012, 0.02, 0.2 + k * 0.03, 4), "#3fae7a", g, -0.15 + k * 0.03, 1.0, -0.1 + (k % 2) * 0.08);
        const fishT = (a, b) => tex(128, 64, (c) => { c.fillStyle = a; c.fillRect(0, 0, 128, 64); if (b) { c.fillStyle = "#ffffff"; [30, 64, 96].forEach((x) => c.fillRect(x - 6, 0, 12, 64)); c.fillStyle = "#111"; [24, 36, 58, 70, 90, 102].forEach((x) => c.fillRect(x - 1, 0, 2, 64)); } });
        const f1 = new T.Group(), f2 = new T.Group(); g.add(f1, f2); const b1 = mesh(Sp(0.07, 12, 8), new T.MeshLambertMaterial({ map: fishT("#ff7a1a", 1), emissive: "#301000" }), f1, 0, 0, 0); b1.scale.set(1.5, 1, 0.7); mesh(new T.ConeGeometry(0.05, 0.06, 4), "#ff7a1a", f1, -0.12, 0, 0).rotation.z = Math.PI / 2;
        const b2 = mesh(Sp(0.08, 12, 8), new T.MeshLambertMaterial({ color: "#2a5ad6", emissive: "#050a20" }), f2, 0, 0, 0); b2.scale.set(1.5, 1.1, 0.6); mesh(new T.ConeGeometry(0.05, 0.07, 4), "#ffd84a", f2, -0.13, 0, 0).rotation.z = Math.PI / 2;
        return { frame: (t) => { [f1, f2].forEach((f, k) => { const a = t * (0.7 + k * 0.25) + k * 2; f.position.set(Math.cos(a) * 0.22, 1.2 + Math.sin(t * 1.3 + k) * 0.08, Math.sin(a) * 0.22); f.rotation.y = -a - Math.PI / 2; }); } };
      });
    nod("crate", "Raiders of the Lost Ark", "A plain wooden crate marked TOP SECRET", "Outside the Big Crate Warehouse, a plain wooden crate on a hand truck is stencilled TOP SECRET and DO NOT OPEN, waiting to be wheeled into the stacks.", "Outside the Big Crate Warehouse",
      [32.4, 4.6, 1.5], [34.2, 1.9, 0.6], () => {
        const g = grp(34.2, 1.9, 0, 0.35); const ct = tex(256, 256, (c) => { c.fillStyle = "#a8844a"; c.fillRect(0, 0, 256, 256); for (let k = 0; k < 8; k++) { c.fillStyle = k % 2 ? "rgba(60,30,0,.15)" : "rgba(255,230,180,.08)"; c.fillRect(0, k * 32, 256, 30); } c.fillStyle = "rgba(30,20,10,.85)"; c.font = "800 34px monospace"; c.textAlign = "center"; c.fillText("TOP SECRET", 128, 110); c.font = "700 22px monospace"; c.fillText("DO NOT OPEN", 128, 150); c.fillText("No. 9906753", 128, 186); c.strokeStyle = "#6a4a2a"; c.lineWidth = 10; c.strokeRect(5, 5, 246, 246); });
        mesh(B(0.9, 0.9, 0.9), new T.MeshLambertMaterial({ map: ct }), g, 0, 0.5, 0.0);
        // a proper hand truck: nose plate on the ground under the crate, two upright rails behind it joined by cross bars and a handle, axle and wheels on brackets at the foot
        const red = "#c8202c"; mesh(B(0.78, 0.04, 0.56), red, g, 0, 0.02, -0.17); mesh(B(0.78, 0.06, 0.04), red, g, 0, 0.05, 0.1);
        [-0.33, 0.33].forEach((x) => { mesh(C(0.026, 0.026, 1.4, 8), red, g, x, 0.72, -0.48); mesh(B(0.05, 0.1, 0.16), "#8a1a20", g, x, 0.17, -0.55); const w = mesh(C(0.15, 0.15, 0.08, 16), "#111", g, x + (x > 0 ? 0.1 : -0.1), 0.15, -0.6); w.rotation.z = Math.PI / 2; const hb = mesh(C(0.05, 0.05, 0.09, 10), "#9a9a9a", g, x + (x > 0 ? 0.1 : -0.1), 0.15, -0.6); hb.rotation.z = Math.PI / 2; });
        mesh(C(0.02, 0.02, 0.86, 8), "#9a9a9a", g, 0, 0.15, -0.6).rotation.z = Math.PI / 2;
        [0.45, 0.95].forEach((y) => { mesh(C(0.018, 0.018, 0.66, 6), red, g, 0, y, -0.48).rotation.z = Math.PI / 2; });
        mesh(C(0.028, 0.028, 0.72, 8), red, g, 0, 1.42, -0.48).rotation.z = Math.PI / 2; mesh(C(0.035, 0.035, 0.3, 8), "#1d1e24", g, 0, 1.42, -0.48).rotation.z = Math.PI / 2;
        [-0.33, 0.33].forEach((x) => mesh(Sp(0.03, 8, 6), red, g, x, 1.42, -0.48));
        SOL.push([33.6, 1.3, 34.8, 2.5]);
      });

    nod("signal", "Batman", "A searchlight puts a fin on the clouds", "A searchlight on a rooftop in town shines up into low cloud, showing a big fin symbol for everyone to see.", "In the sky over the town",
      [150, 36, 3], [60, -150, 80], () => {
        const ray = new T.Raycaster(new T.Vector3(WX(48), 200, WZ(-47)), new T.Vector3(0, -1, 0)); G.updateMatrixWorld(true); const ms = []; G.traverse((o) => { if (o.isMesh && !o.isInstancedMesh) ms.push(o); }); const hit = ray.intersectObjects(ms, false)[0]; const rh = hit ? hit.point.y : 12;
        const g = grp(48, -47, rh, 0); mesh(C(0.5, 0.6, 0.4, 12), "#2b3138", g, 0, 0.2, 0); mesh(B(0.2, 1.0, 0.8), "#2b3138", g, 0, 0.8, 0); const hd = new T.Group(); hd.position.y = 1.2; g.add(hd);
        const top = P3(60, -150, 92), base = P3(48, -47, rh + 1.2), dir = top.clone().sub(base), L = dir.length();
        const can = mesh(C(0.55, 0.5, 1.1, 16), "#3a3e48", hd, 0, 0, 0); mesh(C(0.5, 0.5, 0.02, 16), glow("#fff8d8"), hd, 0, 0.56, 0);
        const bm = mesh(new T.CylinderGeometry(9, 0.5, L, 20, 1, true), new T.MeshBasicMaterial({ color: "#fff6d0", transparent: true, opacity: 0.08, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false, side: T.DoubleSide, fog: false }), hd, 0, L / 2 + 0.5, 0);
        hd.quaternion.setFromUnitVectors(new T.Vector3(0, 1, 0), dir.clone().normalize());
        const sT = tex(512, 512, (c) => { const gr = c.createRadialGradient(256, 256, 40, 256, 256, 250); gr.addColorStop(0, "rgba(255,246,200,.95)"); gr.addColorStop(0.7, "rgba(255,240,190,.5)"); gr.addColorStop(1, "rgba(255,240,190,0)"); c.fillStyle = gr; c.beginPath(); c.ellipse(256, 256, 250, 170, 0, 0, 7); c.fill();
          c.fillStyle = "rgba(10,14,30,.92)"; c.beginPath(); c.moveTo(150, 330); c.quadraticCurveTo(230, 300, 255, 140); c.quadraticCurveTo(300, 250, 380, 330); c.quadraticCurveTo(260, 300, 150, 330); c.fill(); });
        const s = new T.Mesh(new T.PlaneGeometry(46, 46), new T.MeshBasicMaterial({ map: sT, transparent: true, depthWrite: false, toneMapped: false, fog: false, opacity: 0.85 })); s.position.copy(top); s.rotation.x = 0.35; scene.add(s);
        const cl = new T.Sprite(new T.SpriteMaterial({ map: haloT, color: "#5a6488", transparent: true, depthWrite: false, opacity: 0.5, fog: false })); cl.position.copy(top).add(new T.Vector3(0, 0, -2)); cl.scale.set(110, 70, 1); scene.add(cl);
        return { frame: (t) => { s.material.opacity = 0.75 + Math.sin(t * 1.7) * 0.08; } };
      });
    nod("spaghetti", "Lady and the Tramp", "A candle-lit table for two with one plate of spaghetti", "A little table with a checked cloth, a candle in a bottle and a single plate of spaghetti and meatballs, under its own string of lights on the sand.", "Harbor Park, between the buildings",
      [80, -0.6, 1.8], [80, -15, 1.0], () => {
        const g = grp(80, -15, 0.35, 0.3);   /* round 16: inside the lit gazebo, clear of the flower bed and benches */ const ck = tex(128, 128, (c) => { for (let y = 0; y < 8; y++) for (let x = 0; x < 8; x++) { c.fillStyle = (x + y) % 2 ? "#ffffff" : "#c8202c"; c.fillRect(x * 16, y * 16, 16, 16); } });
        mesh(C(0.55, 0.55, 0.04, 20), new T.MeshLambertMaterial({ map: ck }), g, 0, 0.76, 0); mesh(C(0.57, 0.57, 0.22, 20, 1, true), new T.MeshLambertMaterial({ map: ck, side: T.DoubleSide }), g, 0, 0.66, 0); mesh(C(0.05, 0.08, 0.74, 8), darkW, g, 0, 0.37, 0);
        mesh(C(0.17, 0.12, 0.03, 18), white, g, 0, 0.8, 0); mesh(Sp(0.12, 12, 6), lam("#f0d890"), g, 0, 0.8, 0).scale.set(1, 0.35, 1); [[0.03, 0.02], [-0.04, -0.03], [0.0, -0.05]].forEach(([x, z]) => mesh(Sp(0.03), "#6a2a1a", g, x, 0.84, z));
        mesh(C(0.04, 0.05, 0.22, 10), "#2a5a2a", g, 0.25, 0.89, 0.1); mesh(C(0.012, 0.012, 0.1, 6), "#f4efe6", g, 0.25, 1.05, 0.1); const fl = mesh(Sp(0.025), glow("#ffcf6a"), g, 0.25, 1.12, 0.1); const fh = halo(g, 0.25, 1.12, 0.1, "#ffb060", 1.0, 0.8);
        [-0.85, 0.85].forEach((z) => { const ch = new T.Group(); ch.position.z = z; ch.rotation.y = z > 0 ? Math.PI : 0; g.add(ch); mesh(B(0.42, 0.04, 0.42), darkW, ch, 0, 0.45, 0); mesh(B(0.42, 0.5, 0.04), darkW, ch, 0, 0.72, -0.2); [[-0.18, -0.18], [0.18, -0.18], [-0.18, 0.18], [0.18, 0.18]].forEach(([a, b]) => mesh(B(0.04, 0.45, 0.04), darkW, ch, a, 0.22, b)); });
        plate(pool2, 80, -15, 0.37, 3, 3, { alpha: true, floor: true, add: true });
        return { frame: (t) => { const f = 0.9 + Math.sin(t * 13) * 0.08 + Math.sin(t * 7.3) * 0.05; fl.scale.set(1, f * 1.4, 1); fh.material.opacity = 0.6 * f; } };
      });
    // three famous cars parked in the lot by the coaster (they replace three random cars)
    const carSlot = (x) => { G.children.slice().forEach((o) => { if (o.isGroup && Math.abs(o.position.x - WX(x)) < 0.1 && Math.abs(o.position.z - WZ(-9.2)) < 0.1) G.remove(o); }); return grp(x, -9.2, 0.02, Math.PI / 2); };
    const wheels = (g, r, xs, z) => xs.forEach((x) => [-z, z].forEach((zz) => { const w = mesh(C(r, r, 0.22, 14), "#111", g, x, r, zz); w.rotation.x = Math.PI / 2; const h = mesh(C(r * 0.5, r * 0.5, 0.23, 10), "#c8cdd6", g, x, r, zz); h.rotation.x = Math.PI / 2; }));

    nod("ecto", "Ghostbusters", "A white 1950s ambulance with roof gear", "Parked by the coaster: a long white 1959-style ambulance wagon with big tail fins, red stripes and a roof rack full of gadgets and lights.", "The car park by the coaster",
      [-241.4, -16.2, 1.8], [-244.4, -9.2, 0.9], () => {
        const g = carSlot(-244.4); const wt = lam("#f4f4f0", "#202020");
        mesh(B(5.6, 0.75, 1.9), wt, g, 0, 0.72, 0); mesh(B(3.6, 0.7, 1.75), wt, g, -0.6, 1.45, 0); mesh(B(3.62, 0.42, 1.78), lam("#1a2333", "#0a1220"), g, -0.4, 1.5, 0);
        mesh(B(5.62, 0.12, 1.92), lam("#c8202c"), g, 0, 0.95, 0); [-1, 1].forEach((s) => { const f = mesh(new T.ConeGeometry(0.22, 1.1, 4), wt, g, -2.6, 1.25, s * 0.85); f.rotation.z = Math.PI / 2 + 0.25; });
        mesh(B(3.0, 0.08, 1.5), metal, g, -0.6, 1.85, 0); mesh(B(0.8, 0.5, 0.8), "#8a8f98", g, -1.2, 2.13, 0.2); mesh(C(0.12, 0.12, 1.2, 8), "#c8cdd6", g, 0, 2.0, -0.3).rotation.z = Math.PI / 2; mesh(B(0.5, 0.3, 0.5), "#3a3e48", g, -1.8, 2.05, -0.4);
        const lb = [mesh(B(1.4, 0.15, 0.2), glow("#ff2020"), g, 0.8, 2.0, 0), mesh(Sp(0.1), glow("#ff3030"), g, 0.6, 2.18, 0.5)];
        mesh(B(0.08, 0.3, 1.5), glow("#fff4d0"), g, 2.81, 0.75, 0); wheels(g, 0.38, [-1.8, 1.8], 0.86); dyn(g);
        return { frame: (t) => lb.forEach((m, k) => (m.visible = Math.floor(t * 3 + k) % 2 === 0)) };
      });  }
  // ================= round 15 (Ben): a giant lit jungle gate where the town road leaves past the beach; cars drive through it into the jungle =================
  // the arcade's prize case, in the gap between the claw machine and the cabinets: shelves of plush, glow sticks and ducks under a PRIZES sign
  { const x1 = 119.2, x2 = 120.0; box(x1, 0.2, x2, 0.75, 0, 0.9, lam("#2a0a20", "#14040e")); box(x1 + 0.02, 0.22, x2 - 0.02, 0.73, 0.9, 0.92, lam("#ff5bd0", "#2a0a20"));
    const gl = new T.Mesh(new T.BoxGeometry(0.76, 0.7, 0.48), new T.MeshLambertMaterial({ color: "#dff6ff", transparent: true, opacity: 0.16, depthWrite: false })); gl.position.set(WX((x1 + x2) / 2), 1.27, WZ(0.475)); G.add(gl);
    [[x1, 0.22], [x2, 0.22], [x1, 0.73], [x2, 0.73]].forEach(([x, y]) => box(x - 0.02, y - 0.02, x + 0.02, y + 0.02, 0.92, 1.62, lam("#ffe6a0", "#3a2a06")));
    box(x1 - 0.02, 0.2, x2 + 0.02, 0.75, 1.62, 1.66, lam("#2a0a20")); box(x1 + 0.03, 0.25, x2 - 0.03, 0.7, 1.25, 1.27, lam("#f4f1e8"));
    const PC = ["#ff6fa8", "#3fe0e8", "#ffd84a", "#9b7bff", "#4AC37A", "#ff8a4a"];
    for (let k = 0; k < 6; k++) { const p = new T.Mesh(new T.SphereGeometry(0.07, 10, 8), lam(PC[k], "#1a1010")); p.scale.set(1.4, 0.8, 0.8); p.position.set(WX(x1 + 0.15 + (k % 3) * 0.25), k < 3 ? 0.98 : 1.33, WZ(0.37 + (k % 2) * 0.18)); G.add(p); const fn = new T.Mesh(new T.ConeGeometry(0.03, 0.06, 5), lam(PC[k])); fn.position.set(p.position.x, p.position.y + 0.07, p.position.z); G.add(fn); }
    for (let k = 0; k < 5; k++) { const g = new T.Mesh(new T.CylinderGeometry(0.008, 0.008, 0.16, 6), glow(PC[(k + 2) % 6])); g.position.set(WX(x1 + 0.12 + k * 0.13), 1.36, WZ(0.62)); g.rotation.z = 0.3; G.add(g); }
    const sg = new T.Mesh(new T.PlaneGeometry(0.76, 0.2), new T.MeshBasicMaterial({ map: textTex([["PRIZES", 80, "#ffd84a", 800, 0.55]], { w: 512, h: 135, bg: "#2a0a20", border: "#ffd84a", bw: 6 }), toneMapped: false })); sg.position.set(WX((x1 + x2) / 2), 1.76, WZ(0.76)); G.add(sg); box(x1 + 0.02, 0.74, x2 - 0.02, 0.755, 1.66, 1.86, lam("#2a0a20"));
    SOL.push([x1, 0.2, x2, 0.75]); }
  const JG = { fl: [] }; SCN.anim.push((t) => holdFrame(t, !!(keys.f || keys.b || keys.l || keys.r)));
  { const GX = 300, RYc = -35, sm = (u) => { u = Math.max(0, Math.min(1, u)); return u * u * (3 - 2 * u); };
    const hb = (y) => (y < -29.3 ? 0 : y < -24 ? 0.06 - 0.31 * sm((y + 29.3) / 5.3) : y < 12 ? -0.25 : y < 34 ? -0.25 - 1.75 * sm((y - 12) / 22) : -2.0 - (y - 34) * 0.32);
    const barkT = tex(128, 256, (g) => { g.fillStyle = "#5a3e26"; g.fillRect(0, 0, 128, 256); for (let i = 0; i < 70; i++) { g.fillStyle = `rgba(${Math.random() < 0.5 ? "30,18,8" : "140,100,60"},${0.25 + Math.random() * 0.3})`; g.fillRect(Math.random() * 128, Math.random() * 256, 2 + Math.random() * 4, 20 + Math.random() * 60); } }, [2, 3]);
    const logM = new T.MeshLambertMaterial({ map: barkT, emissive: "#1a0e06" }), darkLog = new T.MeshLambertMaterial({ map: barkT, color: "#8a7a6a" });
    const stoneM = lam("#6a6258", "#14110e");
    const L = (x, y, z1, z2, r, m) => { const c = new T.Mesh(new T.CylinderGeometry(r * 0.92, r, z2 - z1, 12), m || logM); c.position.set(WX(x), (z1 + z2) / 2, WZ(y)); G.add(c); return c; };
    // two towers, each a bundle of five giant logs on a stone footing, a pointed log cap and a fire basket on top
    [-27.4, -42.6].forEach((py) => {
      box(GX - 2.6, py - 2.6, GX + 2.6, py + 2.6, -0.2, 1.6, stoneM); box(GX - 2.8, py - 2.8, GX + 2.8, py + 2.8, 1.6, 1.9, lam("#7a7268"));
      [[0, 0, 1.15], [-1.25, -1.25, 0.8], [1.25, -1.25, 0.8], [-1.25, 1.25, 0.8], [1.25, 1.25, 0.8]].forEach(([dx, dy, r], k) => L(GX + dx, py + dy, 1.9, 17.5 - (k ? 0.8 : 0), r));
      [6, 12].forEach((h) => { const band = new T.Mesh(new T.CylinderGeometry(2.35, 2.35, 0.35, 16, 1, true), lam("#2b2420")); band.position.set(WX(GX), h, WZ(py)); G.add(band); });
      const cap = new T.Mesh(new T.ConeGeometry(2.2, 2.4, 8), darkLog); cap.position.set(WX(GX), 18.6, WZ(py)); G.add(cap);
      // iron fire basket on a short post off the cap's tip
      L(GX, py, 19.6, 20.6, 0.12, lam("#2b2420")); const bk = new T.Mesh(new T.CylinderGeometry(0.75, 0.4, 0.7, 10, 1, true), new T.MeshLambertMaterial({ color: "#2b2420", side: T.DoubleSide })); bk.position.set(WX(GX), 20.9, WZ(py)); G.add(bk);
      // torches in brackets on the front face of each tower, both sides
      [-1, 1].forEach((sd) => { const tx = GX + sd * 2.1; beam([GX + sd * 1.2, py, 8.6], [tx, py, 9.0], 0.07, "#2b2420"); L(tx, py, 8.6, 9.6, 0.13, lam("#3a2a1c")); JG.fl.push([tx, py, 9.75, 0.9]); });
      JG.fl.push([GX, py, 21.3, 2.8]);
      // warm uplights at the foot of each tower, washing the logs
      [-1, 1].forEach((sd) => { const u = new T.Mesh(new T.CylinderGeometry(0.35, 0.45, 0.4, 10), lam("#2b3138")); u.position.set(WX(GX + sd * 4), 0.2, WZ(py)); G.add(u); const lz = new T.Mesh(new T.CircleGeometry(0.3, 12), glow("#ffd9a0")); lz.rotation.x = -Math.PI / 2; lz.position.set(WX(GX + sd * 4), 0.41, WZ(py)); G.add(lz); });
    });
    // the great crossbeam: three stacked logs right across, lashed to both towers, with the name board hanging under it
    [[15.2, 0.75], [16.5, 0.7], [17.7, 0.6]].forEach(([h, r]) => { const c = new T.Mesh(new T.CylinderGeometry(r, r, 22, 12), logM); c.rotation.x = Math.PI / 2; c.position.set(WX(GX + 0.4), h, WZ(RYc)); G.add(c); });
    [-27.4, -42.6].forEach((py) => [15.2, 16.5].forEach((h) => { const ls = new T.Mesh(new T.TorusGeometry(1.05, 0.09, 6, 16), lam("#8a6a40")); ls.position.set(WX(GX + 0.4), h + 0.6, WZ(py + (py > RYc ? -1.3 : 1.3))); ls.rotation.y = Math.PI / 2; G.add(ls); }));
    const sgT = tex(1024, 412, (g) => { g.fillStyle = "#3a2414"; g.fillRect(0, 0, 1024, 320); for (let y = 0; y < 412; y += 64) { g.fillStyle = `rgba(0,0,0,.3)`; g.fillRect(0, y, 1024, 3); g.fillStyle = "rgba(150,100,60,.25)"; g.fillRect(0, y + 3, 1024, 2); }
      g.font = `900 150px ${FONT}`; g.textAlign = "center"; g.textBaseline = "middle"; g.lineJoin = "round"; g.lineWidth = 26; g.strokeStyle = "#1a0c04"; g.strokeText("JURASSIC BAY", 512, 180, 960); const gr = g.createLinearGradient(0, 110, 0, 250); gr.addColorStop(0, "#ffe060"); gr.addColorStop(0.55, "#ff8a1a"); gr.addColorStop(1, "#d8261a"); g.fillStyle = gr; g.fillText("JURASSIC BAY", 512, 180, 960);
      g.font = `700 40px ${FONT}`; g.fillStyle = "#f4e2b8"; g.fillText("ENTER AT YOUR OWN RISK", 512, 330); g.strokeStyle = "#8a6a40"; g.lineWidth = 12; g.strokeRect(6, 6, 1012, 400); });
    const sgM = new T.MeshBasicMaterial({ map: sgT, toneMapped: false });
    const board = new T.Mesh(new T.BoxGeometry(0.3, 4.1, 10.0), [lam("#3a2414"), lam("#3a2414"), lam("#3a2414"), lam("#3a2414"), lam("#3a2414"), lam("#3a2414")]); board.position.set(WX(GX - 0.2), 12.4, WZ(RYc)); G.add(board);
    [-1, 1].forEach((sd) => { const f = new T.Mesh(new T.PlaneGeometry(9.7, 3.95), sgM); f.position.set(WX(GX - 0.2 + sd * 0.16), 12.4, WZ(RYc)); f.rotation.y = sd < 0 ? -Math.PI / 2 : Math.PI / 2; G.add(f); });
    [-4.3, 4.3].forEach((o) => [-0.2].forEach((dx) => { beam([GX + dx, RYc + o, 14.5], [GX + dx, RYc + o, 15.0], 0.06, "#2b2420"); const ch = new T.Mesh(new T.BoxGeometry(0.08, 0.5, 0.08), lam("#2b2420")); ch.position.set(WX(GX + dx), 14.7, WZ(RYc + o)); G.add(ch); }));
    // a row of bulbs along the top of the board and spot lamps aimed up at the name from the crossbeam
    for (let k = 0; k < 12; k++) { const b = new T.Mesh(new T.SphereGeometry(0.13, 8, 6), glow("#ffd890")); b.position.set(WX(GX - 0.42), 14.35, WZ(RYc - 4.6 + k * 9.2 / 11)); G.add(b); }
    [-3.5, 0, 3.5].forEach((o) => { const sh = new T.Mesh(new T.CylinderGeometry(0.22, 0.32, 0.5, 10), lam("#2b3138")); sh.rotation.z = -0.9; sh.position.set(WX(GX - 1.4), 14.9, WZ(RYc + o)); G.add(sh); beam([GX - 0.6, RYc + o, 15.2], [GX - 1.25, RYc + o, 14.95], 0.05, "#2b3138"); });
    // the huge doors, swung open into the jungle on iron hinges: vertical logs, cross planks, spiked tops
    [[-29.95, 1], [-40.05, -1]].forEach(([hy, sd]) => { const d = new T.Group(); d.position.set(WX(GX + 0.6), 0, WZ(hy)); d.rotation.y = sd > 0 ? -1.25 : 1.25; scene.add(d);
      const W = 5.0; for (let k = 0; k < 10; k++) { const z = -sd * (0.3 + k * (W - 0.4) / 9); const c = new T.Mesh(new T.CylinderGeometry(0.3, 0.32, 10.2, 8), logM); c.position.set(0, 5.25, z); d.add(c); const sp = new T.Mesh(new T.ConeGeometry(0.3, 0.9, 8), darkLog); sp.position.set(0, 10.8, z); d.add(sp); }
      [2.2, 7.6].forEach((h) => { const pl = new T.Mesh(new T.BoxGeometry(0.25, 0.7, W), lam("#4a3220")); pl.position.set(0.32, h, -sd * W / 2); d.add(pl); const st = new T.Mesh(new T.BoxGeometry(0.06, 0.3, W * 0.98), lam("#2b2420")); st.position.set(0.47, h, -sd * W / 2); d.add(st); });
      [1.6, 8.4].forEach((h) => { const hg = new T.Mesh(new T.CylinderGeometry(0.16, 0.16, 0.9, 8), lam("#2b2420")); hg.position.set(0, h, sd * 0.05); d.add(hg); });
      const dg = new T.Mesh(new T.BoxGeometry(0.2, 9.8, 0.25), lam("#2b2420")); dg.position.set(0.36, 5.0, -sd * W / 2); dg.rotation.x = sd * 0.95; d.add(dg); });
    // log palisade walls running off both towers into the jungle, pointed tops, a walk-light every few logs
    const pal = (y1, y2) => { const st = y2 > y1 ? 0.62 : -0.62; for (let y = y1; st > 0 ? y < y2 : y > y2; y += st) { const g0 = hb(y), h = 8 + Math.sin(y * 3.1) * 0.6; L(GX, y, g0 - 0.3, g0 + h, 0.31); const sp = new T.Mesh(new T.ConeGeometry(0.31, 0.9, 8), darkLog); sp.position.set(WX(GX), g0 + h + 0.45, WZ(y)); G.add(sp); }
      for (let y = y1 + st * 4; st > 0 ? y < y2 : y > y2; y += st * 9) { const g0 = hb(y); const t = new T.Mesh(new T.CylinderGeometry(0.14, 0.14, 0.9, 8), lam("#3a2a1c")); t.position.set(WX(GX - 0.45), g0 + 5.0, WZ(y)); G.add(t); JG.fl.push([GX - 0.45, y, g0 + 5.6, 0.55]); }
      [2.5, 6.5].forEach((h) => { const n = Math.abs(y2 - y1); const r = new T.Mesh(new T.BoxGeometry(0.2, 0.35, n), lam("#4a3220")); r.position.set(WX(GX - 0.36), hb((y1 + y2) / 2) + h, WZ((y1 + y2) / 2)); G.add(r); }); };
    pal(-24.6, -10); pal(-45.4, -68);
    // a dark road deeper in, so the gate opens onto the night jungle, not open country
    // floodlights on poles in front of the gate, aimed back at it
    [[-25.5, 1], [-44.5, -1]].forEach(([y]) => { const px = GX - 9; L(px, y, 0, 6.2, 0.14, lam("#2b3138")); const hd = new T.Mesh(new T.BoxGeometry(0.6, 0.5, 0.9), lam("#2b3138")); hd.position.set(WX(px + 0.2), 6.4, WZ(y)); G.add(hd); const fc = new T.Mesh(new T.PlaneGeometry(0.7, 0.4), glow("#fff2d0")); fc.position.set(WX(px + 0.51), 6.4, WZ(y)); fc.rotation.y = Math.PI / 2; G.add(fc);
      const s = new T.SpotLight("#ffd8a0", 2.2, 40, 0.55, 0.5); s.position.set(WX(px + 0.6), 6.4, WZ(y)); s.target.position.set(WX(GX), 10, WZ(RYc)); scene.add(s, s.target); });
    { const pl = new T.PointLight("#ff9a40", 1.8, 34, 1.6); pl.position.set(WX(GX - 3), 10, WZ(RYc)); scene.add(pl); }
    // the flames: layered fire cards with a glow, flickering
    const fT = tex(64, 128, (g) => { const gr = g.createRadialGradient(32, 96, 2, 32, 80, 60); gr.addColorStop(0, "rgba(255,250,200,1)"); gr.addColorStop(0.3, "rgba(255,190,60,.95)"); gr.addColorStop(0.65, "rgba(255,90,20,.6)"); gr.addColorStop(1, "rgba(255,40,0,0)"); g.fillStyle = gr; g.beginPath(); g.moveTo(32, 2); g.quadraticCurveTo(62, 70, 52, 110); g.quadraticCurveTo(32, 128, 12, 110); g.quadraticCurveTo(2, 70, 32, 2); g.fill(); });
    JG.fl = JG.fl.map(([x, y, h, s], i) => { const f = new T.Sprite(new T.SpriteMaterial({ map: fT, transparent: true, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false })); f.position.set(WX(x), h + s * 0.5, WZ(y)); f.scale.set(s, s * 2, 1); scene.add(f);
      const hl = new T.Sprite(new T.SpriteMaterial({ map: haloT, color: "#ff9a40", transparent: true, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false, opacity: 0.7 })); hl.position.copy(f.position); hl.scale.set(s * 5, s * 5, 1); scene.add(hl); f.userData.dyn = hl.userData.dyn = true; return { f, hl, s, h, i }; });
    SCN.anim.push((t) => JG.fl.forEach((o) => { const k = 0.85 + Math.sin(t * 11 + o.i * 1.7) * 0.08 + Math.sin(t * 23 + o.i) * 0.06; o.f.scale.set(o.s * (0.9 + (1 - k) * 0.6), o.s * 2 * k, 1); o.hl.material.opacity = 0.55 + k * 0.2; }));
    // the jungle: tall broadleaf trees, palms and a thick understory filling everything east of the wall, right down to the water
    { let sd = 21; const rr = () => { sd = (sd * 16807) % 2147483647; return (sd - 1) / 2147483646; };
      const N = 1100, trunk = new T.CylinderGeometry(0.22, 0.36, 1, 6); trunk.translate(0, 0.5, 0); const can = new T.IcosahedronGeometry(1, 1); const bush = new T.IcosahedronGeometry(1, 0);
      const tm = new T.InstancedMesh(trunk, lam("#3a2a1c"), N), cm = new T.InstancedMesh(can, new T.MeshLambertMaterial({ color: "#ffffff", emissive: "#03100a" }), N * 2), bm = new T.InstancedMesh(bush, new T.MeshLambertMaterial({ color: "#ffffff", emissive: "#020a06" }), N), d = new T.Object3D(), cc = new T.Color();
      let k = 0, kc = 0; while (k < N) { const x = GX + 1.5 + rr() * 150, y = -78 + rr() * 110; if (y > 33 - (x - GX) * 0.02) continue; const onRoad = y > -40.5 && y < -29.5; if (onRoad && x < GX + 36) continue; if (x < GX + 3 && (y > -46 && y < -24)) continue; const g0 = hb(y);
        const h = (x < GX + 20 ? 9 : 11) + rr() * 9; d.position.set(WX(x), g0 - 0.2, WZ(y)); d.rotation.set(0, rr() * 6, (rr() - 0.5) * 0.15); d.scale.set(1 + rr() * 0.4, h, 1 + rr() * 0.4); d.updateMatrix(); tm.setMatrixAt(k, d.matrix);
        for (let j = 0; j < 2; j++) { const r = (j ? 2.2 : 3.2) + rr() * 1.6; d.position.set(WX(x + (rr() - 0.5) * 2.2), g0 + h - (j ? 2.2 : 0.4), WZ(y + (rr() - 0.5) * 2.2)); d.rotation.set(rr(), rr() * 6, rr()); d.scale.set(r, r * 0.62, r); d.updateMatrix(); cm.setMatrixAt(kc, d.matrix); cc.setHSL(0.27 + rr() * 0.1, 0.55, 0.13 + rr() * 0.09); cm.setColorAt(kc, cc); kc++; }
        const br = 1.2 + rr() * 1.6; d.position.set(WX(x + (rr() - 0.5) * 4), g0 + br * 0.35, WZ(y + (rr() - 0.5) * 4)); d.rotation.set(0, rr() * 6, 0); d.scale.set(br * 1.3, br * 0.8, br * 1.3); d.updateMatrix(); bm.setMatrixAt(k, d.matrix); cc.setHSL(0.3 + rr() * 0.08, 0.6, 0.1 + rr() * 0.08); bm.setColorAt(k, cc); k++; }
      [tm, cm, bm].forEach((m) => { m.instanceMatrix.needsUpdate = true; if (m.instanceColor) m.instanceColor.needsUpdate = true; scene.add(m); }); }
  }
  // ================= round 16 (Ben): a dogfight in front of the battle-station moon: a round freighter chased by three twin-wing fighters, lasers flying =================
  { const P3 = (x, y, h) => new T.Vector3(WX(x), h, WZ(y)), sm = (c, e) => new T.MeshLambertMaterial({ color: c, emissive: e || "#000000", fog: false }), gl = (c) => new T.MeshBasicMaterial({ color: c, toneMapped: false, fog: false });
    const M = (geo, mat, par, x, y, z) => { const o = new T.Mesh(geo, mat); o.position.set(x || 0, y || 0, z || 0); par.add(o); return o; };
    // the freighter: a flat round hull, two prongs out front, a cockpit tube off one side, a dish on top, a wide blue engine glow at the back (forward is +z)
    // round 17 (Ben): the freighter rebuilt from scratch. One smooth turned hull (no overlapping shells, that was the shimmer), painted hull plates, two prongs out front, side cockpit tube, top turret and dish, glowing engine band round the back. Forward is +z, radius 1.
    const fr = new T.Group(); {
      const plT = tex(1024, 256, (c) => { c.fillStyle = "#c9c5bb"; c.fillRect(0, 0, 1024, 256); let sd = 5; const rr = () => { sd = (sd * 16807) % 2147483647; return (sd - 1) / 2147483646; };
        for (let k = 0; k < 420; k++) { const x = rr() * 1024, y = rr() * 256, w = 12 + rr() * 60, h = 6 + rr() * 26, v = rr(); c.fillStyle = v < 0.4 ? "rgba(0,0,0,.10)" : v < 0.75 ? "rgba(255,255,255,.10)" : v < 0.9 ? "rgba(150,140,125,.18)" : "rgba(40,40,46,.28)"; c.fillRect(x, y, w, h); }
        c.strokeStyle = "rgba(40,38,34,.45)"; c.lineWidth = 2; for (let x = 0; x < 1024; x += 32) { c.beginPath(); c.moveTo(x, 0); c.lineTo(x, 256); c.stroke(); } for (let y = 0; y < 256; y += 21) { c.beginPath(); c.moveTo(0, y); c.lineTo(1024, y); c.stroke(); }
        for (let k = 0; k < 60; k++) { c.fillStyle = "rgba(30,30,34,.55)"; c.fillRect(rr() * 1024, rr() * 256, 3 + rr() * 8, 3 + rr() * 8); }
        [[300, 128], [720, 60], [860, 190]].forEach(([x, y]) => { const g = c.createRadialGradient(x, y, 2, x, y, 50); g.addColorStop(0, "rgba(20,16,12,.45)"); g.addColorStop(1, "rgba(20,16,12,0)"); c.fillStyle = g; c.fillRect(x - 50, y - 50, 100, 100); }); });
      plT.wrapS = plT.wrapT = T.RepeatWrapping; plT.anisotropy = 8;
      const hullM = new T.MeshLambertMaterial({ map: plT, emissive: "#55524c", fog: false }), dk = sm("#5e5c58", "#141412"), mid = sm("#9a968e", "#22201c");
      // the hull: a turned profile, thicker in the middle, a thin rim at the edge
      const prof = [[0.001, -0.205], [0.3, -0.2], [0.55, -0.17], [0.82, -0.105], [0.98, -0.045], [1.0, 0], [0.98, 0.045], [0.82, 0.105], [0.55, 0.17], [0.3, 0.2], [0.001, 0.205]].map(([r, y]) => new T.Vector2(r, y));
      const hull = M(new T.LatheGeometry(prof, 64), hullM, fr); hull.geometry.computeVertexNormals();
      // the two prongs: one extruded shape each, rooted inside the hull and reaching forward, with a dark loading bay between their roots
      const prongT = plT.clone(); prongT.needsUpdate = true; prongT.repeat.set(0.4, 0.4); const prongM = new T.MeshLambertMaterial({ map: prongT, emissive: "#55524c", fog: false });
      [-1, 1].forEach((s) => { const sh = new T.Shape(); sh.moveTo(0, 0.45); sh.lineTo(0.3, 0.45); sh.lineTo(0.3, 1.38); sh.lineTo(0.06, 1.46); sh.lineTo(0, 1.4); sh.lineTo(0, 0.45);
        const pg = new T.ExtrudeGeometry(sh, { depth: 0.15, bevelEnabled: true, bevelThickness: 0.015, bevelSize: 0.015, bevelSegments: 1 }); pg.rotateX(Math.PI / 2); pg.translate(0, 0.075, 0); const p = M(pg, prongM, fr, s > 0 ? 0.14 : -0.44, 0, 0); });
      M(new T.BoxGeometry(0.27, 0.11, 0.4), dk, fr, 0, 0, 0.78);
      // the side cockpit: a tube on a fairing, angled forward, with a lit window cone at the tip
      const ca = new T.Vector3(0.78, 0, 0.32), cb = new T.Vector3(1.08, 0, 0.98), cd = cb.clone().sub(ca), cl = cd.length();
      const tube = M(new T.CylinderGeometry(0.1, 0.11, cl, 16), mid, fr); tube.position.copy(ca).add(cb).multiplyScalar(0.5); tube.quaternion.setFromUnitVectors(new T.Vector3(0, 1, 0), cd.clone().normalize());
      const nose = M(new T.SphereGeometry(0.1, 16, 12), sm("#3a4a5a", "#2a4a6a"), fr); nose.position.copy(cb); nose.scale.set(1, 1, 1);
      const win = M(new T.SphereGeometry(0.102, 16, 8, 0, Math.PI * 2, 0, 0.6), new T.MeshBasicMaterial({ color: "#bfe8ff", toneMapped: false, fog: false }), fr); win.position.copy(cb); win.quaternion.setFromUnitVectors(new T.Vector3(0, 1, 0), cd.clone().normalize());
      const fair = M(new T.BoxGeometry(0.3, 0.09, 0.32), mid, fr, 0.8, 0, 0.42); fair.rotation.y = -0.45;
      // top: a turret dome with twin guns, a raised hatch ring, the slanted dish, panels of pipes
      M(new T.CylinderGeometry(0.3, 0.32, 0.04, 32), mid, fr, 0, 0.215, 0); const dome = M(new T.SphereGeometry(0.13, 20, 10, 0, Math.PI * 2, 0, Math.PI / 2), sm("#7a7670", "#1a1816"), fr, 0, 0.235, 0);
      [-0.03, 0.03].forEach((x) => { const gn = M(new T.CylinderGeometry(0.012, 0.012, 0.22, 6), dk, fr, x, 0.29, 0.12); gn.rotation.x = Math.PI / 2 - 0.15; });
      M(new T.CylinderGeometry(0.02, 0.025, 0.12, 8), dk, fr, -0.5, 0.21, 0.35); const dish = M(new T.CylinderGeometry(0.15, 0.03, 0.05, 20, 1, true), new T.MeshLambertMaterial({ color: "#b0aca4", emissive: "#22201c", side: T.DoubleSide, fog: false }), fr, -0.5, 0.28, 0.35); dish.rotation.set(0.5, 0, 0.35);
      for (let k = 0; k < 10; k++) { const a = Math.PI * (0.65 + k * 0.07); const r = 0.62; const p = M(new T.BoxGeometry(0.05, 0.028, 0.18), dk, fr, Math.sin(a) * r, 0.155, Math.cos(a) * r); p.rotation.y = a; p.rotation.x = 0.0; }
      // the engine band: a glowing strip that sits just outside the rim round the back, plus a soft glow
      const eng = M(new T.CylinderGeometry(1.012, 1.012, 0.05, 48, 1, true, Math.PI - 0.95, 1.9), new T.MeshBasicMaterial({ color: "#a8ecff", toneMapped: false, fog: false, side: T.DoubleSide }), fr, 0, 0, 0);
      const eh = new T.Sprite(new T.SpriteMaterial({ map: haloT, color: "#7fd8ff", transparent: true, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false, fog: false, opacity: 0.85 })); eh.position.set(0, 0, -1.15); eh.scale.set(2.8, 0.9, 1); fr.add(eh);
      [[0.35, 0.3], [-0.35, 0.3], [0, -0.6]].forEach(([x, z]) => M(new T.SphereGeometry(0.02, 6, 5), new T.MeshBasicMaterial({ color: "#ff5a4a", toneMapped: false, fog: false }), fr, x, -0.2, z));
    }
    fr.scale.setScalar(18); scene.add(fr);
    // the fighters: a ball cockpit on two struts between two tall six-sided wing panels (forward +z)
    const tie = () => { const g = new T.Group(), body = sm("#8a8f98", "#1a1c20"), pan = sm("#2a2e36", "#0a0c10"), fr2 = sm("#a0a6b0", "#202226");
      M(new T.SphereGeometry(0.42, 18, 14), body, g); const win = M(new T.CircleGeometry(0.2, 8), sm("#1a2a3a", "#0a1a2a"), g, 0, 0, 0.42);
      [-1, 1].forEach((s) => { const st = M(new T.CylinderGeometry(0.08, 0.1, 0.8, 8), body, g, s * 0.6, 0, 0); st.rotation.z = Math.PI / 2; const w = M(new T.CylinderGeometry(1.25, 1.25, 0.05, 6), pan, g, s * 1.0, 0, 0); w.rotation.z = Math.PI / 2;
        const rim = M(new T.TorusGeometry(1.25, 0.05, 4, 6), fr2, g, s * 1.03, 0, 0); rim.rotation.y = Math.PI / 2; for (let k = 0; k < 3; k++) { const sp = M(new T.BoxGeometry(0.03, 2.3, 0.05), fr2, g, s * 1.04, 0, 0); sp.rotation.x = k / 3 * Math.PI; } });
      [-0.1, 0.1].forEach((x) => M(new T.SphereGeometry(0.05, 6, 5), gl("#7cff7a"), g, x, -0.25, 0.36)); g.scale.setScalar(6); scene.add(g); return g; };
    const ties = [tie(), tie(), tie()];
    // a burst for when a fighter is hit
    const boom = new T.Sprite(new T.SpriteMaterial({ map: haloT, color: "#ffb060", transparent: true, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false, fog: false, opacity: 0 })); scene.add(boom);
    // laser bolts from a pool
    const bolts = []; for (let k = 0; k < 18; k++) { const b = new T.Mesh(new T.BoxGeometry(0.8, 0.8, 22), gl(k < 12 ? "#5cff6a" : "#ff4a3a")); b.visible = false; scene.add(b); bolts.push({ m: b, life: 0, v: new T.Vector3() }); }
    const fire = (from, dir, red) => { const b = bolts.find((q, i) => q.life <= 0 && (red ? i >= 12 : i < 12)); if (!b) return; b.life = 1.0; b.m.position.copy(from); b.v.copy(dir).normalize().multiplyScalar(650); b.m.lookAt(from.clone().add(b.v)); b.m.visible = true; };
    // the chase path: a big lazy figure-eight out over the sea, in front of and around the battle station
    // round 17 (Ben): faster, and all the way round the sky above the whole boardwalk, weaving up and down
    const C = P3(80, 7, 0), path = (t) => { const a = t * 0.36, R = 250 + Math.sin(t * 0.27) * 70 + Math.sin(t * 0.9) * 12; return new T.Vector3(C.x + Math.cos(a) * R, 150 + Math.sin(t * 0.41) * 45 + Math.sin(t * 0.13) * 25, C.z + Math.sin(a) * R * 0.9); };
    const look = (o, t) => { const p = path(t), q = path(t + 0.05); o.position.copy(p); o.lookAt(q); };
    const ST = { hit: -1, hitT: -99, nextHit: 14, nextShot: 0, nextRed: 3 };
    fr.traverse((o) => (o.userData.dyn = true)); ties.forEach((g) => g.traverse((o) => (o.userData.dyn = true)));
    let last = 0;
    SCN.anim.push((t) => { const dt = Math.min(0.1, Math.max(0, t - last)); last = t;
      look(fr, t); fr.rotateZ(-0.45 + Math.sin(t * 0.8) * 0.25);
      ties.forEach((g, i) => { const lag = 0.8 + i * 0.5; look(g, t - lag); const off = new T.Vector3(Math.sin(t * 0.9 + i * 2) * 10, Math.cos(t * 0.7 + i) * 8, 0).applyQuaternion(g.quaternion); g.position.add(off); g.rotateZ(Math.sin(t * 0.6 + i) * 0.6);
        g.visible = !(ST.hit === i && t - ST.hitT < 5); });
      if (t > ST.nextShot) { ST.nextShot = t + 0.25 + Math.random() * 0.35; const i = Math.floor(Math.random() * 3), g = ties[i]; if (g.visible) { const d = fr.position.clone().sub(g.position); d.add(new T.Vector3((Math.random() - 0.5) * 30, (Math.random() - 0.5) * 20, (Math.random() - 0.5) * 30)); [-1, 1].forEach((s) => fire(g.position.clone().add(new T.Vector3(s * 1.5, -1, 0).applyQuaternion(g.quaternion)), d, false)); } }
      if (t > ST.nextRed) { ST.nextRed = t + 0.5 + Math.random() * 0.8; const vis = ties.filter((g) => g.visible); if (vis.length) { const g = vis[Math.floor(Math.random() * vis.length)]; const d = g.position.clone().sub(fr.position).add(new T.Vector3((Math.random() - 0.5) * 20, (Math.random() - 0.5) * 14, 0)); fire(fr.position.clone().add(new T.Vector3(0, 4, 0)), d, true); } }
      if (t > ST.nextHit) { ST.nextHit = t + 16 + Math.random() * 10; ST.hit = Math.floor(Math.random() * 3); ST.hitT = t; boom.position.copy(ties[ST.hit].position); }
      const bt = t - ST.hitT; boom.material.opacity = bt < 1.2 ? Math.max(0, 1 - bt / 1.2) : 0; boom.scale.setScalar(10 + bt * 60);
      bolts.forEach((b) => { if (b.life <= 0) return; b.life -= dt; b.m.position.addScaledVector(b.v, dt); if (b.life <= 0) b.m.visible = false; }); });
    window.SPACE = { fr, ties }; }
  const OPT = { snaps: [], done: false, frames: 0, gone: [] };
  function optSnap() { const m = new Map(); scene.updateMatrixWorld(true); scene.traverse((o) => { if (o.isMesh || o.isGroup || o.isObject3D) m.set(o, { w: o.matrixWorld.elements.slice(), c: o.material && !Array.isArray(o.material) && o.material.color ? o.material.color.getHex() + "|" + (o.material.emissive ? o.material.emissive.getHex() : "") + "|" + o.material.opacity : "" }); }); OPT.snaps.push(m); }
  function optMerge() {
    const [A, B, C] = OPT.snaps, same = (a, b) => { for (let i = 0; i < 16; i++) if (Math.abs(a[i] - b[i]) > 1e-5) return false; return true; };
    const moved = (o) => { if (o.userData.dyn) return true; const a = A.get(o), b = B.get(o), c = C.get(o); return !a || !b || !c || !same(a.w, b.w) || !same(b.w, c.w); };
    const inv = new T.Matrix4(), rel = new T.Matrix4(), tmp = new T.Matrix4(), groups = new Map();
    const relAt = (snap, o, anc) => { const w = snap.get(o).w, aw = anc === scene ? null : snap.get(anc).w; tmp.fromArray(w); if (!aw) return tmp.clone(); inv.fromArray(aw).invert(); return inv.clone().multiply(tmp); };
    const list = []; scene.traverse((o) => list.push(o));
    list.forEach((m) => {
      if (!m.isMesh || m.isInstancedMesh || m.isSkinnedMesh || !m.geometry || !m.geometry.attributes.position || m.children.length || m.userData.keep) return;
      let v = m; while (v) { if (!v.visible) return; v = v.parent; }
      const mat = m.material; if (!mat || Array.isArray(mat) || !(mat.isMeshLambertMaterial || mat.isMeshBasicMaterial)) return;
      if ((mat.transparent && mat.blending !== T.AdditiveBlending) || (mat.blending !== T.NormalBlending && mat.blending !== T.AdditiveBlending) || mat.morphTargets) return; /* speed pass: glows that add light can be merged too, their order never matters */
      const a = A.get(m), b = B.get(m), c = C.get(m); if (!a || !b || !c || a.c !== b.c || b.c !== c.c) return;
      let anc = m.parent; while (anc && anc !== scene && !moved(anc)) anc = anc.parent; if (!anc) anc = scene;
      if (anc !== scene && (!A.get(anc) || !B.get(anc) || !C.get(anc))) return;
      const r1 = relAt(A, m, anc), r2 = relAt(B, m, anc), r3 = relAt(C, m, anc); if (!same(r1.elements, r2.elements) || !same(r2.elements, r3.elements)) return;
      if (r3.determinant() <= 0) return;
      const hasMap = !!mat.map, vc = !!mat.vertexColors && !!m.geometry.attributes.color;
      if (hasMap && !m.geometry.attributes.uv) return;
      const pos = new T.Vector3().setFromMatrixPosition(m.matrixWorld), cell = anc === scene || anc === G ? Math.floor(pos.x / 40) + "," + Math.floor(pos.z / 40) : "";
      const key = [anc.uuid, mat.type, mat.map ? mat.map.uuid : "-", mat.side, mat.alphaTest, mat.toneMapped, mat.fog, mat.emissive ? mat.emissive.getHex() : "", mat.emissiveMap ? mat.emissiveMap.uuid : "", mat.emissiveIntensity, mat.depthTest, mat.blending, mat.transparent, mat.opacity, mat.depthWrite, cell].join("|");
      let gp = groups.get(key); if (!gp) groups.set(key, (gp = { anc, mat, hasMap, items: [] }));
      gp.items.push({ m, rel: r3, vc });
    });
    let removed = 0, added = 0;
    groups.forEach((gp) => {
      if (gp.items.length < 2) return;
      let n = 0; const geos = gp.items.map(({ m, rel, vc }) => { let g = m.geometry.index ? m.geometry.toNonIndexed() : m.geometry.clone(); g.applyMatrix4(rel); n += g.attributes.position.count; return { g, m, vc }; });
      const P = new Float32Array(n * 3), N = new Float32Array(n * 3), Cc = new Float32Array(n * 3), U = gp.hasMap ? new Float32Array(n * 2) : null; let o = 0;
      geos.forEach(({ g, m, vc }) => { const p = g.attributes.position, nn = g.attributes.normal, uv = g.attributes.uv, cl = vc ? g.attributes.color : null, col = m.material.color, cnt = p.count;
        P.set(p.array.subarray(0, cnt * 3), o * 3); if (nn) N.set(nn.array.subarray(0, cnt * 3), o * 3);
        for (let i = 0; i < cnt; i++) { const k = (o + i) * 3; Cc[k] = col.r * (cl ? cl.getX(i) : 1); Cc[k + 1] = col.g * (cl ? cl.getY(i) : 1); Cc[k + 2] = col.b * (cl ? cl.getZ(i) : 1); if (U) { U[(o + i) * 2] = uv.getX(i); U[(o + i) * 2 + 1] = uv.getY(i); } }
        m.userData.optR = [o, cnt]; o += cnt; g.dispose(); });
      const geo = new T.BufferGeometry(); geo.setAttribute("position", new T.BufferAttribute(P, 3)); geo.setAttribute("normal", new T.BufferAttribute(N, 3)); geo.setAttribute("color", new T.BufferAttribute(Cc, 3)); if (U) geo.setAttribute("uv", new T.BufferAttribute(U, 2)); geo.computeBoundingSphere();
      const mat = gp.mat.clone(); mat.color = new T.Color(1, 1, 1); mat.vertexColors = true; if (gp.mat.map) mat.map = gp.mat.map;
      const mesh = new T.Mesh(geo, mat); mesh.matrixAutoUpdate = gp.anc === scene; gp.anc.add(mesh); added++;
      geos.forEach(({ m }) => { OPT.gone.push({ m, par: m.parent, anc: gp.anc, chunk: mesh, r: m.userData.optR }); m.parent.remove(m); removed++; });
    });
    OPT.done = true; OPT.stats = { removed, added };
  }
  function optFrame() { if (OPT.done) return; OPT.frames++; if (OPT.frames === 6 || OPT.frames === 14 || OPT.frames === 22) optSnap(); if (OPT.frames === 22) { optMerge(); OPT.snaps = []; } }
  // ---------- frame ----------
  // PC look: a soft glow around bright lights, signs and neon (bloom), drawn with 4x smoothing
  const FX = { comp: null };
  try { if (THREE.EffectComposer && THREE.UnrealBloomPass && THREE.GammaCorrectionShader && renderer.capabilities.isWebGL2) {
    const rt = new T.WebGLMultisampleRenderTarget(4, 4, { format: T.RGBAFormat, type: T.HalfFloatType }); rt.samples = 4;
    FX.comp = new THREE.EffectComposer(renderer, rt); FX.comp.addPass(new THREE.RenderPass(scene, camera));
    FX.bloom = new THREE.UnrealBloomPass(new T.Vector2(512, 512), 0.6, 0.45, 0.9); FX.comp.addPass(FX.bloom);
    FX.comp.addPass(new THREE.ShaderPass(THREE.GammaCorrectionShader)); } } catch (e) { FX.comp = null; }
  function pcLook() { // after the merge: shadows on everything solid near the ground, sharper textures at an angle
    const an = renderer.capabilities.getMaxAnisotropy();
    scene.traverse((o) => { if (!o.isMesh && !o.isInstancedMesh) return; const m = o.material; if (!m || Array.isArray(m)) return;
      if (m.map && m.map.anisotropy !== an) { m.map.anisotropy = an; m.map.needsUpdate = true; }
      if (m.isMeshLambertMaterial || m.isMeshStandardMaterial || m.isMeshPhongMaterial) { o.receiveShadow = true; if (!o.geometry.boundingSphere) o.geometry.computeBoundingSphere(); const r = o.geometry.boundingSphere ? o.geometry.boundingSphere.radius * Math.max(o.scale.x, o.scale.y, o.scale.z) : 0; o.castShadow = r < 80 || o.isInstancedMesh; } }); }
  function resize() { const r = stage.getBoundingClientRect(); renderer.setSize(r.width, r.height, false); if (FX.comp) { FX.comp.setPixelRatio(renderer.getPixelRatio()); FX.comp.setSize(r.width, r.height); } camera.aspect = r.width / Math.max(1, r.height); camera.updateProjectionMatrix(); }
  addEventListener("resize", resize); resize();
  USE = useables();
  let last = performance.now(), waveSkip = 0;
  function frame(now) {
    const dt = Math.min(0.05, (now - last) / 1000); last = now; const t = now / 1000;
    if (!uiOpen && !P.sit && !P.ride && !tour) {
      const f = (keys.f ? 1 : 0) - (keys.b ? 1 : 0), s = (keys.r ? 1 : 0) - (keys.l ? 1 : 0);
      if (f || s) { const sp = (keys.run ? 7.5 : 4.4) * dt, L = Math.hypot(f, s); const fx = -Math.sin(P.yaw), fy = -Math.cos(P.yaw), rx = Math.cos(P.yaw), ry = -Math.sin(P.yaw);
        tryMove(P.x + (fx * f + rx * s) / L * sp, P.y + (fy * f + ry * s) / L * sp); }
    }
    tourFrame(dt);
    if (!P.ride) { P.gh += (groundH(P.x, P.y) - P.gh) * Math.min(1, dt * 10); camera.position.set(WX(P.x), P.eye + P.gh, WZ(P.y)); camera.rotation.set(P.pitch, P.yaw, 0); }
    FAIR.drive = P.ride && P.ride.r.drive && !P.ride.leaving ? keys : null; queueFrame(t);
    PERF.waves(t);
    if (LH.beam) LH.beam.rotation.y = t * 0.6;
    fair2Frame(t, dt); crowdFrame(t, dt); SCN.anim.forEach((f) => f(t)); NODS.forEach((n) => n.frame && n.frame(t)); NODS13.forEach((n) => n.frame && n.frame(t)); shopFrame(t); rideFrame(dt, t);
    npcFrame(t, dt); seaFrame(t); townFrame(dt); if (TOWN.fans) TOWN.fans.forEach((f) => (f.hub.rotation.z += f.sp * dt)); if (TOWN.blink) { const on = (t % 1.6) < 0.5; TOWN.blink.forEach((b) => (b.visible = on)); } fairFrame(t, dt); if (TOWN.fire) { TOWN.fire.forEach((f, k) => { f.scale.set(1 + Math.sin(t * 6 + k) * 0.08, 0.85 + Math.abs(Math.sin(t * (5 + k * 0.7) + k * 2)) * 0.3, 1); f.rotation.z = Math.sin(t * 3 + k) * 0.06; }); const S = TOWN.sparks; S.sd.forEach((d, k) => { d.h += d.v * dt; if (d.h > 3) { d.h = 0.3; d.a = Math.random() * 6.28; d.r = Math.random() * 0.25; } const w = d.r + d.h * 0.12; S.sp[k * 3] = S.x + Math.cos(d.a + d.h) * w; S.sp[k * 3 + 1] = d.h; S.sp[k * 3 + 2] = S.z + Math.sin(d.a + d.h) * w; }); S.sg.attributes.position.needsUpdate = true; TOWN.fireL.intensity = 2.0 + Math.sin(t * 13) * 0.35 + Math.sin(t * 5.3) * 0.25; }
    BOATS.forEach((b, i) => { b.position.y = -2.2 + Math.sin(t * 0.8 + i) * 0.18; b.rotation.z = Math.sin(t * 0.6 + i * 2) * 0.05; });
    FLAGS.forEach((f, i) => { f.rotation.y = Math.sin(t * 2 + i) * 0.35; });
    fountFrame(t, dt);
    if (MARQ.im && (Math.floor(t * 6) !== MARQ.k)) { MARQ.k = Math.floor(t * 6); const c = new T.Color(); for (let i = 0; i < MARQ.n; i++) { c.set(((Math.floor(i / 2) + MARQ.k) % 3) ? "#ffe6a0" : "#6b4a20"); MARQ.im.setColorAt(i, c); } MARQ.im.instanceColor.needsUpdate = true; }
    realFrame(dt); BOWLPIN.rotation.y += dt * 0.6;
    PEOPLE.forEach((p) => { if (p.path) { p.t += dt * (p.sp || 1); const L = p.path[1][0] - p.path[0][0], ph = (p.t * 1.0) % (2 * L), x = ph < L ? p.path[0][0] + ph : p.path[1][0] - (ph - L); p.x = x; p.g.position.set(WX(x), Math.abs(Math.sin(p.t * 6)) * 0.02, WZ(p.y + (p.off || 0))); poseWalk(p.g, p.t * 6, 0.6); p.g.rotation.y = ph < L ? Math.PI / 2 : -Math.PI / 2; } });
    trailFrame(t);
    // the door you're walking into: fill its sign's loading bar, then say what would happen
    if (entering) { const k = Math.min(1, (now - entering.t0) / 1800); paintDoor(entering.d, k); if (k >= 1) { paintDoor(entering.d); doorDone(entering.d); entering = null; } }
    // nearest thing you can use
    near = null; let best = 1e9;
    if (!uiOpen && !P.sit && !P.ride) USE.forEach((u) => { const d = Math.hypot(u.x - P.x, u.y - P.y); if (d < u.r && d < best) { best = d; near = u; } });
    if (P.ride) { promptEl.innerHTML = P.ride.r.thrill ? "Hold on! You get off when the ride stops" : P.ride.r.drive ? "<kbd>W A S D</kbd> Drive &nbsp; <kbd>E</kbd> Get out" : "<kbd>E</kbd> Get off"; promptEl.hidden = false; }
    else if (P.queue) { promptEl.innerHTML = "Waiting in line for " + P.queue.name + "…"; promptEl.hidden = false; }
    else if (P.sit) { promptEl.innerHTML = "<kbd>E</kbd> Stand up"; promptEl.hidden = false; }
    else if (near) { promptEl.innerHTML = ""; const k = document.createElement("kbd"); k.textContent = "E"; promptEl.append(k, document.createTextNode(near.label)); promptEl.hidden = false; }
    else promptEl.hidden = true;
    if (!toastEl.hidden && now > toastT) toastEl.hidden = true;
    optFrame(); if (OPT.done && !FX.looked) { FX.looked = true; pcLook(); }
    PERF.beforeRender(now, dt);
    if (!LOAD.tick()) { /* still on the loading screen: the frame that just ran did the next loading step */ } else if (PLAY.game) { /* a cabinet game is open: let it have the whole machine */ } else if (FX.comp && pretty) FX.comp.render(); else renderer.render(scene, camera);
    if (!document.hidden && !window.BW_SLEEP) requestAnimationFrame(frame); else waiting = true;
  }
  let waiting = false;
  document.addEventListener("visibilitychange", () => { if (!document.hidden && waiting) { waiting = false; last = performance.now(); requestAnimationFrame(frame); } });
  { const q = new T.Quaternion(), nrm = new T.Vector3(), backM = new T.MeshLambertMaterial({ color: "#2c2e36" }), list = []; G.updateMatrixWorld(true);
    G.traverse((o) => { if (!o.isMesh || o.isInstancedMesh) return; const ty = o.geometry.type; if (!/^(Plane|Circle|Ring)Geometry$/.test(ty)) return; const m = o.material; if (Array.isArray(m) || m.side !== T.FrontSide) return;
      if (!m.map) { m.side = T.DoubleSide; return; }
      o.getWorldQuaternion(q); const na = o.geometry.attributes.normal; nrm.set(na ? na.getX(0) : 0, na ? na.getY(0) : 0, na ? na.getZ(0) : 1).applyQuaternion(q); /* real face direction: a plane may already be laid flat in its geometry, like the beach */ if (Math.abs(nrm.y) > 0.5 || m.blending === T.AdditiveBlending) return;
      list.push(o); });
    list.forEach((o) => { if (o.material.transparent) { o.material.side = T.DoubleSide; return; } const b = new T.Mesh(o.geometry, backM); b.rotation.y = Math.PI; b.position.z = -0.004; o.add(b); }); }
  { // every patch of grass uses the same blade size, so neighbouring lawns match
    const bx = new T.Box3(), sz = new T.Vector3(), base = grassM.map;
    G.traverse((o) => { if (!o.isMesh || o.material !== grassM) return; bx.setFromObject(o); bx.getSize(sz); const m = grassM.clone(); m.map = base.clone(); m.map.needsUpdate = true; m.map.wrapS = m.map.wrapT = T.RepeatWrapping; m.map.repeat.set(Math.max(1, sz.x / 3.4), Math.max(1, sz.z / 3.4)); o.material = m; }); }
  // ---------- SPEED PASS (perf thread, 2026-12-01): same look, much less work per frame ----------
  // 1 ocean waves worked out on the graphics card  2 lights: only the 18 that matter right now are live (the rest wait, fading in/out)
  // 3 forests, jungle, railings and other big "instanced" groups are skipped when off screen  4 moon shadows redrawn every other frame, snapped to whole pixels (no shimmer)
  // 5 if the PC can't keep up, the picture sharpness steps down a little (never below normal 1x), and back up when it can
  const PERF = (() => {
    const S = { f: 0, lastNow: 0, ms: [], drops: 0, upAt: 0, prFull: () => Math.min(window.devicePixelRatio || 1, pretty ? 2 : 1) };
    // 1) waves: the same three sine waves and the same calmer-near-shore fade as waves(), now per vertex in the shader, with exact normals
    const wU = { value: 0 }, LCH = T.ShaderChunk.lights_fragment_begin, la = LCH.indexOf("pointLight = pointLights[ i ];"), le = LCH.indexOf("#pragma unroll_loop_end", la), lc = LCH.lastIndexOf("}", le);
    const WATER_LIGHTS = la > 0 && lc > la ? LCH.slice(0, la) + "if ( UNROLLED_LOOP_INDEX < 8 ) {\n" + LCH.slice(la, lc) + "}\n" + LCH.slice(lc) : LCH; // the sea only needs the 8 nearest lamps per pixel
    water.material.onBeforeCompile = (sh) => {
      sh.uniforms.uWaveT = wU;
      sh.vertexShader = "uniform float uWaveT;\n" + sh.vertexShader.replace("#include <beginnormal_vertex>", [
        "float wx = position.x, wz = position.z;",
        "float wu = clamp((354.0 + wz - 26.0) / 60.0, 0.0, 1.0);",
        "float wA = 0.18 + 0.82 * wu * wu * (3.0 - 2.0 * wu);",
        "float wdA = 0.82 * 6.0 * wu * (1.0 - wu) / 60.0;",
        "float wa = wx * 0.045 + uWaveT * 0.9, wb = wz * 0.06 + uWaveT * 1.3 + wx * 0.01, wc = (wx + wz) * 0.11 + uWaveT * 2.1;",
        "float wF = sin(wa) * 0.35 + sin(wb) * 0.45 + sin(wc) * 0.12;",
        "float wFx = cos(wa) * 0.01575 + cos(wb) * 0.0045 + cos(wc) * 0.0132;",
        "float wFz = cos(wb) * 0.027 + cos(wc) * 0.0132;",
        "vec3 objectNormal = normalize(vec3(-wA * wFx, 1.0, -(wdA * wF + wA * wFz)));",
        "#ifdef USE_TANGENT", "vec3 objectTangent = vec3( tangent.xyz );", "#endif"].join("\n"))
        .replace("#include <begin_vertex>", "vec3 transformed = vec3(position.x, wA * wF, position.z);");
      sh.fragmentShader = sh.fragmentShader.replace("#include <lights_fragment_begin>", WATER_LIGHTS);
    };
    water.material.needsUpdate = true;
    { const p = WAVE.geo.attributes.position.array, b = WAVE.base; for (let i = 0; i < p.length; i++) p[i] = b[i]; WAVE.geo.attributes.position.needsUpdate = true; }
    S.waves = (t) => { wU.value = t; };

    // 2) light pool: every lamp/sign light stays where it is (and can still be animated or switched off), but the renderer only
    // gets a fixed set of 18 stand-ins copied from the nearest lights you can see. Fixed count = no shader rebuild hitches.
    const ORIG = [], K = 18, SLOTS = [], fr = new T.Frustum(), pm = new T.Matrix4(), sp = new T.Sphere();
    scene.traverse((o) => { if (o.isPointLight) ORIG.push(o); });
    ORIG.forEach((l) => { l.layers.set(5); l.userData.w = 0; l.userData.s = 1e9; l.userData.wp = new T.Vector3(); }); // layer 5: kept, but not handed to the renderer
    for (let i = 0; i < K; i++) { const l = new T.PointLight("#ffffff", 0, 1, 2); scene.add(l); SLOTS.push(l); }
    S.lights = (dt) => {
      camera.updateMatrixWorld(); camera.matrixWorldInverse.copy(camera.matrixWorld).invert(); pm.multiplyMatrices(camera.projectionMatrix, camera.matrixWorldInverse); fr.setFromProjectionMatrix(pm);
      const cp = camera.position;
      ORIG.forEach((l) => { let on = l.visible && l.intensity > 0, q = l.parent; while (on && q) { on = q.visible; q = q.parent; } const u = l.userData; l.getWorldPosition(u.wp);
        const R = l.distance || 300; sp.set(u.wp, R + 15); u.s = on ? Math.max(0, u.wp.distanceTo(cp) - R) + (fr.intersectsSphere(sp) ? 0 : 90) : 1e9; });
      const order = ORIG.slice().sort((a, b) => a.userData.s - b.userData.s);
      order.forEach((l, i) => { const u = l.userData, want = i < K - 3 && u.s < 1e8 ? 1 : 0; u.w += Math.max(-dt * 3, Math.min(dt * 3, want - u.w)); if (u.s >= 1e8) u.w = 0; });
      let k = 0; for (const l of order) { if (k >= K) break; const u = l.userData; if (u.w <= 0.002) continue; const s = SLOTS[k++]; s.position.copy(u.wp); s.color.copy(l.color); s.intensity = l.intensity * u.w; s.distance = l.distance; s.decay = l.decay; }
      for (; k < K; k++) SLOTS[k].intensity = 0;
    };
    S.lights(10);

    // 3) instanced groups (forests, jungle, railing posts, string-light bulbs...): give each its real size so the renderer can skip it when it's off screen
    const INST = [], m4 = new T.Matrix4(), cv = new T.Vector3(), bx = new T.Box3();
    function bound(o, bs) { bx.makeEmpty(); let r = 0;
      for (let i = 0; i < o.count; i++) { o.getMatrixAt(i, m4); cv.copy(bs.center).applyMatrix4(m4); bx.expandByPoint(cv); r = Math.max(r, bs.radius * m4.getMaxScaleOnAxis()); }
      const s = new T.Sphere(); if (bx.isEmpty()) s.set(cv.set(0, 0, 0), 0.001); else { bx.getBoundingSphere(s); s.radius += r; } return s; }
    scene.traverse((o) => { if (!o.isInstancedMesh || !o.count) return; const src = o.geometry, g = new T.BufferGeometry();
      for (const n in src.attributes) g.setAttribute(n, src.attributes[n]); if (src.index) g.setIndex(src.index); src.groups.forEach((gr) => g.addGroup(gr.start, gr.count, gr.materialIndex)); g.drawRange = src.drawRange;
      if (!src.boundingSphere) src.computeBoundingSphere(); const base = src.boundingSphere.clone(); o.geometry = g; g.boundingSphere = bound(o, base); o.frustumCulled = true; INST.push({ o, base, v: o.instanceMatrix.version, n: 0 }); });
    S.inst = () => { for (const e of INST) { if (e.o.instanceMatrix.version === e.v) continue; e.v = e.o.instanceMatrix.version; if (++e.n > 20) { e.o.frustumCulled = false; continue; } e.o.geometry.boundingSphere = bound(e.o, e.base); } };
    // (an instanced group that keeps moving every frame simply stops being skipped, like before)

    // 4) moon shadows: the shadow box still follows you, but in whole shadow-pixel steps (no crawling edges) and redrawn every other frame
    renderer.shadowMap.autoUpdate = false; renderer.shadowMap.needsUpdate = true;
    const lz = MOOND.clone(), lx = new T.Vector3(0, 1, 0).cross(lz).normalize(), ly = lz.clone().cross(lx).normalize(), TX = 90 / 2048, sv = new T.Vector3();
    S.shadow = () => { sv.set(camera.position.x, 0, camera.position.z); const a = Math.round(sv.dot(lx) / TX) * TX, b = Math.round(sv.dot(ly) / TX) * TX, c = sv.dot(lz);
      moonL.target.position.copy(lx).multiplyScalar(a).addScaledVector(ly, b).addScaledVector(lz, c); moonL.position.copy(moonL.target.position).addScaledVector(MOOND, 250);
      moonL.castShadow = pretty; renderer.shadowMap.needsUpdate = true; /* every frame again: the shadow pass is small now, and even frame times feel smoother than alternating heavy/light frames */ };

    // 5) sharpness steps: 2x -> 1.75 -> 1.5 -> 1.25 -> 1x only when frames run slow for 3 s; tries to step back up after 20 s of smooth running
    S.adapt = (now) => { const d = now - S.lastNow; S.lastNow = now; if (d > 0 && d < 250) S.ms.push(d);
      if (S.ms.length < 180) return; const ms = S.ms.slice().sort((a, b) => a - b)[S.ms.length >> 1]; S.ms.length = 0;
      const full = S.prFull(), cur = renderer.getPixelRatio();
      if (ms > 20 && cur > 1.01) { prCap = Math.max(1, cur - 0.25); S.upAt = now + 20000 * (1 + S.drops++); setPR(); resize(); }
      else if (ms < 17.5 && cur < full - 0.01 && now > S.upAt) { prCap = Math.min(full, cur + 0.25); S.upAt = now + 20000; setPR(); resize(); } };
    S.reset = () => { prCap = 9; S.drops = 0; S.ms.length = 0; renderer.shadowMap.needsUpdate = true; };


    // 6) people: each Toy Blocks person was 5 separate draws (body, 2 legs, 2 arms). After the start-up merge, every person still walking
    // or waving becomes ONE skinned mesh whose legs and arms are bones in the same places, so every pose, walk and held item works as before.
    S.skinned = 0;
    S.skin = () => { const people = []; scene.traverse((g) => { const L = g.userData.limbs; if (!L || L.legs[0].isBone) return; const parts = [...L.legs, ...L.arms]; if (parts.some((m) => !m.isMesh || m.parent !== g)) return;
        const mat = parts[0].material; if (parts.some((m) => m.material !== mat) || !mat.vertexColors) return;
        const body = g.children.find((c) => c.isMesh && !c.isSkinnedMesh && c.material === mat && !parts.includes(c) && c.geometry.attributes.color); if (!body) return; people.push({ g, L, parts, body, mat }); });
      people.forEach(({ g, L, parts, body, mat }) => {
        const all = [body, ...parts], gs = all.map((m, bi) => { let x = m.geometry.index ? m.geometry.toNonIndexed() : m.geometry.clone(); m.updateMatrix(); x.applyMatrix4(m.matrix); return { x, bi }; });
        const n = gs.reduce((a, e) => a + e.x.attributes.position.count, 0), P = new Float32Array(n * 3), N = new Float32Array(n * 3), C = new Float32Array(n * 3), SI = new Uint16Array(n * 4), SW = new Float32Array(n * 4); let o = 0;
        gs.forEach(({ x, bi }) => { const c = x.attributes.position.count; P.set(x.attributes.position.array, o * 3); N.set(x.attributes.normal.array, o * 3); C.set(x.attributes.color.array.subarray(0, c * 3), o * 3); for (let i = 0; i < c; i++) { SI[(o + i) * 4] = bi; SW[(o + i) * 4] = 1; } o += c; x.dispose(); });
        const geo = new T.BufferGeometry(); geo.setAttribute("position", new T.BufferAttribute(P, 3)); geo.setAttribute("normal", new T.BufferAttribute(N, 3)); geo.setAttribute("color", new T.BufferAttribute(C, 3)); geo.setAttribute("skinIndex", new T.Uint16BufferAttribute(SI, 4)); geo.setAttribute("skinWeight", new T.BufferAttribute(SW, 4)); geo.computeBoundingSphere(); geo.boundingSphere.radius += 0.6;
        const bones = all.map((m, bi) => { const b = new T.Bone(); if (bi) { b.position.copy(m.position); b.quaternion.copy(m.quaternion); b.scale.copy(m.scale); [...m.children].forEach((c) => b.add(c)); } else { b.position.copy(m.position); b.quaternion.copy(m.quaternion); b.scale.copy(m.scale); } return b; });
        mat.skinning = true; const sm = new T.SkinnedMesh(geo, mat); sm.castShadow = body.castShadow; sm.receiveShadow = body.receiveShadow;
        all.forEach((m) => g.remove(m)); bones.forEach((b) => g.add(b)); g.add(sm); g.updateMatrixWorld(true); sm.bind(new T.Skeleton(bones), sm.matrixWorld);
        L.legs = [bones[1], bones[2]]; L.arms = [bones[3], bones[4]]; S.skinned++; }); };

    // 7) bug fix: the start-up merge (OPT) bakes still-looking pieces into big shared meshes. Some of them only LOOK still for the first
    // half second (fountain ring lights, blinking tips, a few people's arms and legs, coins). Watch every merged piece; the moment the
    // code moves, recolours, hides or shows one, it is taken back out of the shared mesh and put back where it was, alive again.
    const GW = { list: null, i: 0, sig: null, back: 0 };
    const visChain = (e) => { if (!e.m.visible) return 0; let q = e.par; while (q && q !== e.anc) { if (!q.visible) return 0; q = q.parent; } return 1; };
    const sigOf = (e, a, k) => { const m = e.m, c = m.material; a[k] = m.position.x; a[k + 1] = m.position.y; a[k + 2] = m.position.z; a[k + 3] = m.quaternion.x; a[k + 4] = m.quaternion.y; a[k + 5] = m.quaternion.z; a[k + 6] = m.quaternion.w;
      a[k + 7] = m.scale.x; a[k + 8] = m.scale.y; a[k + 9] = m.scale.z; a[k + 10] = visChain(e); a[k + 11] = c && c.color ? c.color.r + c.color.g * 2 + c.color.b * 4 : 0; a[k + 12] = c ? c.opacity : 0; };
    function revive(e) { const pa = e.chunk.geometry.attributes.position, [st, n] = e.r, A = pa.array, x = A[st * 3], y = A[st * 3 + 1], z = A[st * 3 + 2];
      for (let i = st; i < st + n; i++) { A[i * 3] = x; A[i * 3 + 1] = y; A[i * 3 + 2] = z; } pa.needsUpdate = true; e.par.add(e.m); e.m.castShadow = e.chunk.castShadow; e.m.receiveShadow = e.chunk.receiveShadow; e.done = true; GW.back++; }
    S.watch = () => { if (!GW.list) { if (!OPT.done || !OPT.gone) return; GW.list = OPT.gone.filter((e) => e.r); GW.sig = new Float64Array(GW.list.length * 13); GW.list.forEach((e, i) => sigOf(e, GW.sig, i * 13)); return; }
      const L = GW.list, N = L.length, tmp = S.tmp || (S.tmp = new Float64Array(13)); for (let c = 0; c < 300 && N; c++) { const i = GW.i++ % N, e = L[i]; if (e.done) continue; sigOf(e, tmp, 0);
        for (let j = 0; j < 13; j++) if (Math.abs(tmp[j] - GW.sig[i * 13 + j]) > 1e-5) { revive(e); break; } } };
    S.revived = () => GW.back;

    // 8) glow halos: ~300 still, additive halo sprites (lamps, string lights, signs) were one draw each; now each kind is drawn in one go.
    // Same picture: same texture, colour, size, glow and fog. If the code later moves, hides or fades one, it goes back to being its own sprite.
    const HB = { groups: [], sig: null, list: [], i: 0 };
    const HV = "attribute vec3 iPos; attribute vec2 iScale; attribute vec4 iCol; varying vec2 vUv; varying vec4 vCol;\n#include <common>\n#include <fog_pars_vertex>\nvoid main() { vUv = uv; vCol = iCol; vec4 mvPosition = modelViewMatrix * vec4(iPos, 1.0); mvPosition.xy += position.xy * iScale; gl_Position = projectionMatrix * mvPosition;\n#include <fog_vertex>\n}";
    const HF = "uniform sampler2D map; varying vec2 vUv; varying vec4 vCol;\n#include <common>\n#include <fog_pars_fragment>\nvoid main() { vec4 c = mapTexelToLinear(texture2D(map, vUv)) * vCol; gl_FragColor = c;\n#include <tonemapping_fragment>\n#include <encodings_fragment>\n#include <fog_fragment>\n}";
    const hvis = (o) => { let q = o; while (q) { if (!q.visible) return 0; q = q.parent; } return 1; };
    const hsig = (o, a, k) => { const e = o.matrixWorld.elements, m = o.material; a[k] = e[12]; a[k + 1] = e[13]; a[k + 2] = e[14]; a[k + 3] = e[0] * e[0] + e[1] * e[1] + e[2] * e[2]; a[k + 4] = e[4] * e[4] + e[5] * e[5] + e[6] * e[6]; a[k + 5] = hvis(o); a[k + 6] = m.opacity; a[k + 7] = m.color.r + m.color.g * 2 + m.color.b * 4; a[k + 8] = m.rotation; };
    S.halos = () => { scene.updateMatrixWorld(true); const by = new Map();
      scene.traverse((o) => { if (!o.isSprite || !o.layers.test(camera.layers)) return; const m = o.material; if (!m.map || m.blending !== T.AdditiveBlending || !m.sizeAttenuation || m.rotation || o.center.x !== 0.5 || o.center.y !== 0.5 || !hvis(o)) return;
        let q = o, dyn = false; while (q) { if (q.userData.dyn) dyn = true; q = q.parent; } if (dyn) return;
        const k = [m.map.uuid, m.depthTest, m.depthWrite, m.fog, m.toneMapped].join("|"); if (!by.has(k)) by.set(k, []); by.get(k).push(o); });
      by.forEach((list) => { if (list.length < 3) return; const m0 = list[0].material, n = list.length, base = new T.PlaneGeometry(1, 1), g = new T.InstancedBufferGeometry();
        g.index = base.index; g.setAttribute("position", base.attributes.position); g.setAttribute("uv", base.attributes.uv);
        const ip = new T.InstancedBufferAttribute(new Float32Array(n * 3), 3), is = new T.InstancedBufferAttribute(new Float32Array(n * 2), 2), ic = new T.InstancedBufferAttribute(new Float32Array(n * 4), 4);
        g.setAttribute("iPos", ip); g.setAttribute("iScale", is); g.setAttribute("iCol", ic); g.instanceCount = n;
        const mat = new T.ShaderMaterial({ uniforms: T.UniformsUtils.merge([T.UniformsLib.fog, { map: { value: null } }]), vertexShader: HV, fragmentShader: HF, transparent: true, blending: T.AdditiveBlending, depthTest: m0.depthTest, depthWrite: m0.depthWrite, fog: m0.fog, toneMapped: m0.toneMapped });
        mat.uniforms.map.value = m0.map; mat.map = m0.map;
        const mesh = new T.Mesh(g, mat); mesh.frustumCulled = false; mesh.renderOrder = list[0].renderOrder; scene.add(mesh);
        const grp = { mesh, ip, is, ic, list }; list.forEach((o, i) => { const e = o.matrixWorld.elements, c = o.material.color, op = o.material.opacity;
          ip.setXYZ(i, e[12], e[13], e[14]); is.setXY(i, Math.hypot(e[0], e[1], e[2]), Math.hypot(e[4], e[5], e[6])); ic.setXYZW(i, c.r, c.g, c.b, op); o.layers.set(6); HB.list.push({ o, grp, i }); });
        HB.groups.push(grp); });
      HB.sig = new Float64Array(HB.list.length * 9); HB.list.forEach((e, i) => hsig(e.o, HB.sig, i * 9)); S.halosN = HB.list.length; S.halosG = HB.groups.length; };
    S.haloWatch = () => { const L = HB.list, N = L.length, tmp = S.htmp || (S.htmp = new Float64Array(9)); for (let c = 0; c < 150 && N; c++) { const i = HB.i++ % N, e = L[i]; if (e.done) continue; hsig(e.o, tmp, 0);
        for (let j = 0; j < 9; j++) if (Math.abs(tmp[j] - HB.sig[i * 9 + j]) > 1e-5) { e.done = true; e.o.layers.set(0); e.grp.is.setXY(e.i, 0, 0); e.grp.is.needsUpdate = true; GW.back++; break; } } };

    S.beforeRender = (now, dt) => { if (S.skinDone && !S.halosDone) { S.halosDone = true; S.halos(); } else if (S.halosDone) S.haloWatch(); S.watch(); if (!S.skinDone && OPT.done) { S.skinDone = true; S.skin(); } S.f++; S.lights(dt); S.inst(); S.shadow(); S.adapt(now); };
    return S;
  })();
  window.PERF = PERF;
  // ---------- LOADING SCREEN (perf thread, 2026-12-01): get everything ready before you can walk, so nothing loads in (and stutters) later ----------
  // steps run behind the cover, one per frame: start-up merge -> one-draw people + glows -> build every shader -> send every picture and shape to the graphics card
  const LOAD = (() => {
    const S = { step: 0, f: 0, el: $("#loading"), bar: $("#ldBar"), txt: $("#ldTxt") };
    const show = (k, msg) => { if (S.bar) S.bar.style.width = Math.round(k * 100) + "%"; if (S.txt && msg) S.txt.textContent = msg; };
    show(0.35, "Building the boardwalk");
    // everything, including things that are hidden for now (blinking lights, the cruise ship between trips, laser bolts), is shown once
    // and nothing is skipped as off screen, for one hidden frame; then every setting is put back exactly as it was
    function allOn(fn) { const saved = []; scene.traverse((o) => { if (o.isLight) return; saved.push([o, o.visible, o.frustumCulled]); o.visible = true; o.frustumCulled = false; });
      try { fn(); } finally { saved.forEach(([o, v, c]) => { o.visible = v; o.frustumCulled = c; }); } }
    S.tick = () => { if (S.step >= 4) return true; S.f++;
      if (S.step === 0) { show(0.35 + Math.min(1, S.f / 24) * 0.3, "Putting the pieces together"); if (OPT.done && PERF.skinDone && PERF.halosDone) { S.step = 1; show(0.7, "Getting the lights and shaders ready"); } return false; }
      if (S.step === 1) { allOn(() => renderer.compile(scene, camera)); S.step = 2; show(0.82, "Loading pictures and shapes"); return false; }
      if (S.step === 2) { allOn(() => { renderer.shadowMap.needsUpdate = true; if (FX.comp && pretty) FX.comp.render(); else renderer.render(scene, camera); }); S.step = 3; show(1, "Ready"); return false; }
      if (S.step === 3) { S.step = 4; if (S.el) S.el.hidden = true; $("#start").hidden = IN_LOBBY; window.BW_READY = true; if (window.BW_ONREADY) window.BW_ONREADY(); return true; } };
    window.BW_READY = false; return S;
  })();
  // ================= Glowfin Lobby hookup (added by make-web.js) =================
  // The Lobby page (js/lobby.js) holds this page in a frame. It asks where you are (GF_BOARDWALK.me) about 8 times a
  // second and tells us where everyone else is (GF_BOARDWALK.setPeople). Positions are Boardwalk map metres (x along the
  // boardwalk, z = map y towards the sea), so they only mean something to other people on the Boardwalk.
  function lobbyHost() { try { return (IN_LOBBY && window.parent.GF_BOARDWALK_HOST) || {}; } catch (e) { return {}; } }
  const OTHERS = {}; // account id -> person in PEOPLE
  const ACTS = { wave: 1, clap: 1, laugh: 1 };
  function makeReal(q) {
    const p = { id: q.id, n: q.name || "Someone", col: /^#[0-9a-f]{6}$/i.test(q.color || "") ? q.color : "#3FE0E8", real: true, ph: 0 };
    p.g = friend(p.col, 1.0); p.tag = nameTag(p.n, p.col); p.tag.position.y = 2.05; p.g.add(p.tag);
    p.x = p.tx = q.x; p.y = p.ty = q.z; p.yaw = p.tyaw = q.yaw || 0;
    scene.add(p.g); OTHERS[q.id] = p; PEOPLE.push(p);
    // Toy Blocks people share one material that the speed pass turned into a one-draw skinned body; do the same for this person
    // (same shader as everyone else, so nothing new has to be built while you walk)
    if (PERF.skinDone) PERF.skin();
    return p;
  }
  function dropReal(id) { const p = OTHERS[id]; if (!p) return; scene.remove(p.g); const i = PEOPLE.indexOf(p); if (i >= 0) PEOPLE.splice(i, 1); delete OTHERS[id]; }
  function setPeople(list) {
    const seen = new Set();
    (list || []).forEach((q) => {
      if (!q || !q.id || !isFinite(q.x) || !isFinite(q.z)) return;
      seen.add(q.id);
      let p = OTHERS[q.id];
      if (p && (p.col !== q.color || p.n !== (q.name || "Someone"))) { dropReal(q.id); p = null; }
      if (!p) p = makeReal(q);
      if (Math.hypot(q.x - p.x, q.z - p.y) > 25) { p.x = q.x; p.y = q.z; } // a jump (Jump there, a ride): no long slide
      p.tx = q.x; p.ty = q.z; p.tyaw = q.yaw || 0; p.sit = q.sit >= 0; p.act = ACTS[q.act] ? q.act : "";
    });
    Object.keys(OTHERS).forEach((id) => { if (!seen.has(id)) dropReal(id); });
  }
  function realFrame(dt) {
    const k = Math.min(1, dt * 8);
    Object.values(OTHERS).forEach((p) => {
      const dx = p.tx - p.x, dy = p.ty - p.y, moving = Math.hypot(dx, dy) > 0.03;
      p.x += dx * k; p.y += dy * k;
      let dyaw = p.tyaw - p.yaw; while (dyaw > Math.PI) dyaw -= 2 * Math.PI; while (dyaw < -Math.PI) dyaw += 2 * Math.PI; p.yaw += dyaw * k;
      const boat = p.sit && p.y > 40.5 && p.y < 42 && p.x > 104 && p.x < 146 ? DOCK.seats.find((q) => Math.hypot(q.x - p.x, q.y - p.y) < 0.3) : null; // in a dock-in boat
      p.g.position.set(WX(p.x), boat ? boat.boat.position.y + 0.59 - 0.47 * 1.08 : groundH(p.x, p.y) + (p.sit ? 0.45 - 0.47 * 1.08 : 0), WZ(p.y));
      p.g.rotation.y = p.yaw + Math.PI;
      if (p.act) poseCheer(p.g, performance.now() / 1000);
      else if (p.sit) poseSit(p.g);
      else if (moving) { p.ph += dt * 9; poseWalk(p.g, p.ph, 0.6); }
      else poseWalk(p.g, 0, 0);
    });
  }
  // walking into the Cinema, the Lounge or the Tidepool Arcade takes you in (everyone walks on their own since batch 2, 2026-12-04;
  // the arcade opened 2026-12-06)
  const OPEN_PLACES = { cinema: 1, lounge: 1, arcade: 1, bowl: 1, skate: 1, warehouse: 1 }; // Bayside Bowl and Low Tide Skate Park opened 2026-12-16, the Big Crate Warehouse 2026-12-18
  function doorDone(d) {
    const h = lobbyHost();
    if (OPEN_PLACES[d.key] && (h.go || h.room)) { (h.go || h.room)(d.key); return; }
    if (OPEN_PLACES[d.key]) { toast(`Open the Boardwalk from Glowfin's Lobby page to go into the ${d.name}.`, 3600); return; }
    toast(`The ${d.name} opens in a later Lobby update.`, 3600);
  }
  let wantBegin = false, BW_PLACES_KEY = "";
  // inside the Lobby the other places' frames sit off screen while you're there: stop drawing until we're back
  window.BW_SLEEP = false;
  if (IN_LOBBY && window.IntersectionObserver) new IntersectionObserver((es) => { window.BW_SLEEP = !es[0].isIntersecting; if (!window.BW_SLEEP && waiting) { waiting = false; last = performance.now(); requestAnimationFrame(frame); } }).observe(stage);
  function lobbyReady() { const h = lobbyHost(); if (h.ready) h.ready(); }
  window.BW_ONREADY = () => { if (wantBegin) { wantBegin = false; begin(false); } };
  window.GF_BOARDWALK = {
    me: () => ({ x: +P.x.toFixed(3), z: +P.y.toFixed(3), yaw: +P.yaw.toFixed(3), h: 0, cr: 0, sit: P.sit ? 0 : -1, scr: dockNear() ? "dock" : "", vol: dockVol() }),
    setPeople,
    // the 4 screens (Cinema 1-3 and the dock-in): the dock-in screen draws its own, the Cinema door's board lists them all
    setScreens: (map) => dockSetScreens(map),
    // who is in which place (the Lounge's and the Arcade's door signs show who's inside)
    setPlaces(pl) { const k = JSON.stringify(pl || {}); if (k === BW_PLACES_KEY) return; BW_PLACES_KEY = k; window.BW_PLACES = pl || {}; DOORS.forEach((d) => { if (d.key === "lounge" || d.key === "arcade" || d.key === "bowl" || d.key === "skate" || d.key === "warehouse") paintDoor(d); }); },
    // coming back out of the Cinema, the Lounge or the Arcade: you're standing outside its door, facing the sea
    arrive(from) { if (P.sit) stand(); const d = DOORS.find((q) => q.key === from); if (d && d.key === "skate") { P.x = 175.2; P.y = 6.0; P.yaw = Math.PI / 2; P.pitch = -0.02; } else if (d) { P.x = d.x; P.y = d.y + 2.4; P.yaw = Math.PI; P.pitch = -0.02; } },
    onFull() {},
    setGame() {}, hint() {}, // Hide and seek and Tag are played in the Cinema
    begin() {
      try { window.focus(); } catch (e) {}
      if (!window.BW_READY) { wantBegin = true; return; } // still loading: start the moment it's ready
      if (!started) begin(false); else { stage.focus({ preventScroll: true }); if (!document.pointerLockElement) lockMouse(); }
    },
    letGo() { wantBegin = false; Object.keys(keys).forEach((k) => (keys[k] = 0)); if (document.pointerLockElement === stage) document.exitPointerLock(); },
    setFast(fast) { if (pretty === !!fast) $("#cLook").click(); },
    quiet() { sound(false); },
  };
  // ================= Lobby batch 2 (Ben 2026-12-04): dock-in movies at the marina (added by make-web.js from dock-cinema.js) =================
  // A big screen floats on a raft out past the marina docks. The moored boats on the north side of the docks are the seats:
  // walk down the finger pier, press E and you sit in the boat. The Lobby page streams the movie only while you're down here
  // (GF_BOARDWALK.me().scr = "dock") and we paint its <video> on the screen. A kiosk at the MARINA gate opens the search, and
  // a lit DOCK-IN MOVIES sign sits up high over the gate (Ben: the first spot under the MARINA sign was too low).
  // The Cinema door's board lists all 4 screens (what's on, who's watching).
  const DOCK = { x: 125, y: 74, w: 24, h: 10.5, z: 1.0, info: { state: "off" }, all: {}, seats: [], vtex: null, video: null, aspect: 0, key: "", fill: false, fov0: 0 };
  const DOCK_KIOSK = { x: 147.15, y: 27.3 };
  function dockCanvas(w, h) { const c = document.createElement("canvas"); c.width = w; c.height = h; const t = new T.CanvasTexture(c); t.encoding = T.sRGBEncoding; t.anisotropy = 4; return t; }
  const fitText = (g, s, max, size, wt) => { let z = size; g.font = `${wt} ${z}px ${FONT}`; while (z > 14 && g.measureText(s).width > max) { z -= 2; g.font = `${wt} ${z}px ${FONT}`; } };
  {
    // the raft: a dark deck on white floats, with warm lights along the front edge
    const deck = lam("#2b2118"), floatM = lam("#d8d4c8"), frameM = lam("#111318"), legM = lam("#1d2a24");
    box(DOCK.x - 14, DOCK.y - 2.6, DOCK.x + 14, DOCK.y + 2.6, -2.15, -1.85, deck);
    for (let x = DOCK.x - 12; x <= DOCK.x + 12; x += 4) [DOCK.y - 2.2, DOCK.y + 2.2].forEach((y) => cyl(x, y, -2.45, -2.1, 0.32, 0.32, floatM, 10));
    // the screen's frame and two legs, braced from behind
    box(DOCK.x - 12.4, DOCK.y + 0.12, DOCK.x + 12.4, DOCK.y + 0.4, DOCK.z - 0.25, DOCK.z + DOCK.h + 0.25, frameM);
    [-12.7, 12.7].forEach((dx) => { box(DOCK.x + dx - 0.22, DOCK.y - 0.2, DOCK.x + dx + 0.22, DOCK.y + 0.6, -1.85, DOCK.z + DOCK.h + 0.5, legM); box(DOCK.x + dx - 0.15, DOCK.y + 0.6, DOCK.x + dx + 0.15, DOCK.y + 2.3, -1.85, 0.4, legM); });
    const card = dockCanvas(1100, 480);
    const m = new T.Mesh(new T.PlaneGeometry(DOCK.w, DOCK.h), new T.MeshBasicMaterial({ map: card, toneMapped: false }));
    m.position.set(WX(DOCK.x), DOCK.z + DOCK.h / 2, WZ(DOCK.y)); m.rotation.y = Math.PI; m.userData.keep = true; G.add(m);
    DOCK.m = m; DOCK.card = card;
    const bulbs = new T.InstancedMesh(new T.SphereGeometry(0.09, 8, 6), glow("#ffd27a"), 15), d = new T.Object3D();
    for (let i = 0; i < 15; i++) { d.position.set(WX(DOCK.x - 13 + i * (26 / 14)), -1.7, WZ(DOCK.y - 2.65)); d.updateMatrix(); bulbs.setMatrixAt(i, d.matrix); } G.add(bulbs);
  }
  function dockCard() {
    const i = DOCK.info || {}, k = [i.state, i.title, i.line].join("|"); if (k === DOCK.key) return; DOCK.key = k;
    const c = DOCK.card.image, g = c.getContext("2d"), w = c.width, h = c.height;
    const gr = g.createLinearGradient(0, 0, w, h);
    if (i.state === "paused") { gr.addColorStop(0, "#2a1408"); gr.addColorStop(1, "#1a0c06"); } else { gr.addColorStop(0, "#0b1a2e"); gr.addColorStop(1, "#2a1036"); }
    g.fillStyle = gr; g.fillRect(0, 0, w, h); g.textAlign = "center"; g.textBaseline = "alphabetic";
    if (i.state === "paused") {
      g.fillStyle = "#f2c14e"; g.font = `800 100px ${FONT}`; g.fillText("INTERMISSION", w / 2, h * 0.42);
      g.fillStyle = "#fff"; fitText(g, i.title || "", w - 120, 44, 700); g.fillText(i.title || "", w / 2, h * 0.6);
      g.fillStyle = "#e8d8c0"; fitText(g, i.line || "", w - 120, 32, 500); g.fillText(i.line || "", w / 2, h * 0.75);
    } else {
      g.fillStyle = "#ff9ecb"; g.font = `800 40px ${FONT}`; g.fillText("DOCK-IN MOVIES", w / 2, 80);
      if (i.state === "off" || !i.title) {
        g.fillStyle = "#fff"; g.font = `800 70px ${FONT}`; g.fillText("Nothing on yet", w / 2, h * 0.52);
        g.fillStyle = "#c8c0e0"; g.font = `500 34px ${FONT}`; g.fillText("Pick a movie at the kiosk by the MARINA gate", w / 2, h * 0.7);
      } else {
        g.fillStyle = "#fff"; fitText(g, i.title, w - 100, 76, 800); g.fillText(i.title, w / 2, h * 0.52);
        g.fillStyle = "#c8c0e0"; fitText(g, i.line || "", w - 100, 34, 500); g.fillText(i.line || "", w / 2, h * 0.7);
      }
    }
    DOCK.card.needsUpdate = true;
  }
  dockCard();
  // the picture: the video while a trailer or the movie plays (and the Lobby page has it), otherwise the card
  function dockPicture() {
    const i = DOCK.info, v = i.video, m = DOCK.m;
    if (v && (i.state === "movie" || i.state === "trailer") && v.readyState >= 2) {
      if (DOCK.video !== v) { if (DOCK.vtex) DOCK.vtex.dispose(); DOCK.vtex = new T.VideoTexture(v); DOCK.vtex.encoding = T.sRGBEncoding; DOCK.video = v; }
      if (m.material.map !== DOCK.vtex) { m.material.map = DOCK.vtex; m.material.needsUpdate = true; }
      const a = v.videoWidth && v.videoHeight ? v.videoWidth / v.videoHeight : 16 / 9;
      if (a !== DOCK.aspect) { DOCK.aspect = a; const bx = DOCK.w / DOCK.h; m.scale.set(a > bx ? 1 : a / bx, a > bx ? bx / a : 1, 1); }
    } else {
      dockCard();
      if (m.material.map !== DOCK.card) { m.material.map = DOCK.card; m.material.needsUpdate = true; m.scale.set(1, 1, 1); DOCK.aspect = 0; }
    }
  }

  // ---------- little boats moored at the end of each finger pier are the seats (2 in each), facing the screen ----------
  {
    const hullC = ["#f4f1e8", "#2a6fd6", "#c8202c", "#ffd84a", "#1d5a3a"], trim = lam("#8a6a48"), seatM = lam("#b89a70"), dark = lam("#2b3138");
    [109, 117, 125, 133, 141].forEach((px, n) => {
      const g = new T.Group(), by = 41.9; g.position.set(WX(px), -2.25, WZ(by)); scene.add(g);
      const add = (geo, m, x, y, z) => { const o = new T.Mesh(geo, m); o.position.set(x, y, z); g.add(o); return o; };
      add(new T.BoxGeometry(1.6, 0.5, 2.6), lam(hullC[n]), 0, 0.1, 0);                     // hull
      const bow = add(new T.CylinderGeometry(0.8, 0.8, 0.5, 3, 1, false, 0, Math.PI), lam(hullC[n]), 0, 0.1, 1.3); bow.rotation.y = -Math.PI / 2; bow.scale.set(1, 1, 0.9);
      add(new T.BoxGeometry(1.4, 0.05, 2.4), lam("#d9c9a8"), 0, 0.33, 0);                    // floor boards
      [-0.78, 0.78].forEach((x) => add(new T.BoxGeometry(0.08, 0.1, 2.6), trim, x, 0.4, 0));  // gunwales
      add(new T.BoxGeometry(1.5, 0.08, 0.42), seatM, 0, 0.55, -0.45);                        // the bench you sit on
      add(new T.BoxGeometry(1.5, 0.08, 0.32), seatM, 0, 0.55, 0.75);
      add(new T.CylinderGeometry(0.03, 0.03, 1.1, 6), dark, 0.62, 0.95, -1.15);              // lantern pole at the back
      add(new T.SphereGeometry(0.09, 8, 6), glow("#ffd27a"), 0.62, 1.52, -1.15);
      g.traverse((o) => (o.userData.dyn = true));
      SCN.anim.push((t) => { g.position.y = -2.25 + Math.sin(t * 0.9 + n * 1.3) * 0.06; g.rotation.z = Math.sin(t * 0.6 + n) * 0.02; });
      const seats = [-0.38, 0.38].map((dx) => {
        const sx = px + dx, sy = by - 0.45, ddx = WX(DOCK.x) - WX(sx), ddz = WZ(DOCK.y) - WZ(sy);
        return { x: sx, y: sy, boat: g, dock: true, eye: 0.8, yaw: Math.atan2(-ddx, -ddz), pitch: 0.2, back: [px, 39.6], msg: "Sitting in the boat. F fills your view with the screen, E stands up." };
      });
      DOCK.seats.push(...seats);
      const free = () => seats.find((q) => !PEOPLE.some((p) => p.sit && Math.hypot(p.x - q.x, p.y - q.y) < 0.3)) || null;
      USE.push({ x: px, y: 39.6, r: 1.2, label: "Sit in the boat", act: () => { const q = free(); if (q) sit(q); else toast("Both seats in this boat are taken. Try the next pier.", 2400); } });
    });
  }
  const dockSeat = () => (P.sit && P.sit.dock ? P.sit : null);
  // keys from your boat: F fill, Space pause, S skip the trailers (caught before the Boardwalk's own keys)
  addEventListener("keydown", (e) => {
    const s = dockSeat(); if (!s || e.repeat || e.ctrlKey || e.metaKey) return;
    const i = DOCK.info, stop = () => { e.preventDefault(); e.stopImmediatePropagation(); };
    if (e.code === "KeyF") { stop(); dockFill(!DOCK.fill); return; }
    if (e.code === "Space") { stop(); if (i.title) { const h = lobbyHost(); if (h.screen) h.screen("dock", i.state === "paused" ? "play" : "pause"); } return; }
    if (e.code === "KeyS" && i.state === "trailer") { stop(); const h = lobbyHost(); if (h.screen) h.screen("dock", "skip"); }
  }, true);
  function dockFill(on) { DOCK.fill = on; if (!on && DOCK.fov0) { camera.fov = DOCK.fov0; camera.updateProjectionMatrix(); } }
  const dockKeys = document.createElement("div");
  dockKeys.style.cssText = "position:fixed;left:50%;bottom:calc(112px + env(safe-area-inset-bottom,0px));transform:translateX(-50%);display:flex;gap:16px;background:rgba(11,12,16,.8);border:1px solid rgba(255,255,255,.12);border-radius:14px;padding:8px 14px;font:500 13.5px Lexend,system-ui,sans-serif;color:#e8e4ee;pointer-events:none;white-space:nowrap;z-index:5";
  dockKeys.hidden = true; document.body.appendChild(dockKeys);
  SCN.anim.push(() => {
    const s = dockSeat();
    if (!s && DOCK.fill) dockFill(false);
    if (s) {
      P.eye = s.eye + (s.boat.position.y + 2.25); // you bob with the boat
      if (DOCK.fill) {
        if (!DOCK.fov0) DOCK.fov0 = camera.fov;
        const dx = WX(DOCK.x) - camera.position.x, dz = WZ(DOCK.y) - camera.position.z, dy = DOCK.z + DOCK.h / 2 - camera.position.y, d = Math.hypot(dx, dz);
        P.yaw = Math.atan2(-dx, -dz); P.pitch = Math.atan2(dy, d);
        const want = 2 * Math.atan((DOCK.h / 2) / d) * 180 / Math.PI * 1.18;
        camera.fov += (Math.max(18, Math.min(DOCK.fov0, want)) - camera.fov) * 0.15; camera.updateProjectionMatrix();
      }
    } else if (!DOCK.fill && DOCK.fov0 && camera.fov !== DOCK.fov0) { camera.fov = DOCK.fov0; camera.updateProjectionMatrix(); }
    const i = DOCK.info, html = s ? [`<span><kbd>F</kbd> ${DOCK.fill ? "back to the marina" : "fill the screen"}</span>`, i.title ? `<span><kbd>Space</kbd> ${i.state === "paused" ? "carry on" : "pause"}</span>` : "", i.state === "trailer" ? "<span><kbd>S</kbd> skip trailers</span>" : "", "<span><kbd>E</kbd> stand up</span>"].join("") : "";
    if (dockKeys._h !== html) { dockKeys._h = html; dockKeys.innerHTML = html; dockKeys.hidden = !html; }
    dockPicture();
  });

  // ---------- the kiosk at the MARINA gate, and the lit sign up high over the gate ----------
  {
    box(DOCK_KIOSK.x - 0.3, DOCK_KIOSK.y - 0.25, DOCK_KIOSK.x + 0.3, DOCK_KIOSK.y + 0.25, 0, 1.1, lam("#20303a"), { solid: 1 });
    const t = textTex([["DOCK-IN", 70, "#ff9ecb", 800, 0.32], ["search a movie", 44, "#ffffff", 500, 0.62]], { w: 512, h: 320, bg: "#0e2a33", border: "#ff9ecb", bw: 10 });
    const sc = plate(t, DOCK_KIOSK.x + 0.32, DOCK_KIOSK.y, 1.25, 0.56, 0.36, { ry: Math.PI / 2 }); sc.rotateX(-0.55); // the screen leans back towards you
    USE.push({ x: DOCK_KIOSK.x + 0.9, y: DOCK_KIOSK.y, r: 1.4, label: "Pick a dock-in movie", act: () => { const h = lobbyHost(); if (h.kiosk) h.kiosk("dock"); else toast("Dock-in movies work when you open the Boardwalk from Glowfin's Lobby page.", 3200); } });
  }
  const DOCK_SIGN = { t: null, key: "" };
  {
    const gm = lam("#1d6f78");
    [28.85, 31.15].forEach((y) => box(146.03, y - 0.07, 146.17, y + 0.07, 2.45, 4.95, gm));
    box(146.02, 28.75, 146.18, 31.25, 3.72, 4.88, lam("#14121a"));
    DOCK_SIGN.t = dockCanvas(768, 320);
    [-1, 1].forEach((sd) => { const sg = new T.Mesh(new T.PlaneGeometry(2.4, 1.0), new T.MeshBasicMaterial({ map: DOCK_SIGN.t, toneMapped: false })); sg.position.set(WX(146.1 + sd * 0.1), 4.3, WZ(30)); sg.rotation.y = sd * Math.PI / 2; sg.userData.keep = true; G.add(sg); });
    const c = new T.Mesh(new T.SphereGeometry(0.1, 8, 6), glow("#ff9ecb")); c.position.set(WX(146.1), 5.05, WZ(30)); G.add(c);
  }
  function dockSign() {
    const i = DOCK.info || {}, line = !i.title ? "Pick a movie at the kiosk" : i.state === "wait" ? `${i.title} · ${i.line.replace(/^Starts /, "").replace(/^at /, "")}` : `${i.title} · on now`;
    if (line === DOCK_SIGN.key) return; DOCK_SIGN.key = line;
    const c = DOCK_SIGN.t.image, g = c.getContext("2d"), w = c.width, h = c.height;
    g.fillStyle = "#14121a"; g.fillRect(0, 0, w, h); g.strokeStyle = "#ff9ecb"; g.lineWidth = 10; g.strokeRect(5, 5, w - 10, h - 10);
    g.textAlign = "center"; g.textBaseline = "middle"; g.shadowColor = "#ff9ecb"; g.shadowBlur = 24; g.fillStyle = "#ff9ecb"; g.font = `800 84px ${FONT}`; g.fillText("DOCK-IN MOVIES", w / 2, h * 0.36); g.shadowBlur = 0;
    g.fillStyle = "#fff"; fitText(g, line, w - 60, 52, 600); g.fillText(line, w / 2, h * 0.74);
    DOCK_SIGN.t.needsUpdate = true;
  }
  dockSign();
  DEST.splice(DEST.length - 1, 0, { key: "dockin", label: "Dock-in movies", sub: "the big screen at the marina", x: 148.6, y: 27.3 });

  // ---------- the Cinema door's board: what's on each screen, and who's watching ----------
  const SCR_LABEL = { 1: "1", 2: "2", 3: "3", dock: "Dock-in" };
  function cinemaBoard(d) {
    if (!DOCK.all || !Object.keys(DOCK.all).length) return false;
    const c = d.t.image, g = c.getContext("2d"), w = c.width, h = c.height;
    g.fillStyle = "#0d0c12"; g.fillRect(0, 0, w, h); g.strokeStyle = "#c9a24a"; g.lineWidth = 12; g.strokeRect(6, 6, w - 12, h - 12);
    g.textAlign = "center"; g.textBaseline = "middle"; g.fillStyle = "#f2c14e"; g.font = `800 56px ${FONT}`; g.fillText("GLOWFIN CINEMA", w / 2, h * 0.16);
    ["1", "2", "3", "dock"].forEach((k, n) => {
      const i = DOCK.all[k] || { state: "off" }, y = h * (0.37 + n * 0.17);
      const what = !i.title ? (k === "dock" ? "Free · at the marina" : "Free · pick at the poster wall") : i.state === "wait" ? `${i.title} · ${i.line.replace(/^Starts /, "")}` : i.title;
      g.textAlign = "left"; g.fillStyle = i.title ? "#ffffff" : "#bdb6c8"; g.font = `700 40px ${FONT}`; g.fillText(SCR_LABEL[k], 40, y);
      fitText(g, what, w * 0.6, 38, i.title ? 600 : 500); g.fillText(what, k === "dock" ? 220 : 100, y);
      const who = (i.watching || []).join(", ");
      if (who) { g.textAlign = "right"; g.fillStyle = "#3fe0e8"; fitText(g, who, w * 0.24, 34, 600); g.fillText(who, w - 40, y); }
    });
    d.t.needsUpdate = true; return true;
  }
  function dockSetScreens(map) {
    DOCK.all = map || {}; DOCK.info = DOCK.all.dock || { state: "off" };
    dockSign();
    const k = JSON.stringify(["1", "2", "3", "dock"].map((q) => { const i = DOCK.all[q] || {}; return [i.title, i.state === "wait" ? i.line : "", i.watching]; }));
    if (k !== DOCK.boardKey) { DOCK.boardKey = k; DOORS.forEach((d) => { if (d.key === "cinema") paintDoor(d); }); }
  }
  // the Lobby page streams the dock-in movie while you're down here (on the pier, at the marina, or in a boat)
  const dockNear = () => !!dockSeat() || (P.x > 100 && P.x < 155 && P.y > 14 && P.y < 46);
  const dockVol = () => (dockSeat() ? 1 : P.x < 146.6 && P.y > 18 ? 0.75 : 0.4);
  window.BW_DOCK = { DOCK, sit: (i) => sit(DOCK.seats[i]), stand: () => { dockFill(false); stand(); } }; // for the screenshot tools
  const boot = () => { DOORS.forEach((d) => paintDoor(d)); if (MAPB.t) { drawMapBoard(MAPB.t.image.getContext("2d"), 1024, 640); MAPB.t.needsUpdate = true; } requestAnimationFrame(frame); setTimeout(lobbyReady, 0); };
  if (document.fonts && document.fonts.ready) document.fonts.ready.then(boot, boot); else boot();
  window.NODS13 = NODS13; window.BW = { WALK, SCN, OPT, P, FAIR, RIDES, CROWD, NODS, crowdFrame, fair2Frame, rideAsk, leaveRide, camera, renderer, scene, render: () => renderer.render(scene, camera), begin, openUsher, openMenu, closeMenu, trailTo, DEST, sit, BENCHES, SOL, inWalk, hitSol, setYaw: (y, p) => { P.yaw = y; P.pitch = p || 0; } };
})();
