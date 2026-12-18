/* Glowfin Lobby: Big Crate Warehouse (see web/warehouse.html). Made from the design demo by tools/build_web.py. */
// ---- the 16 hiding spots (shared by the 3D, the blueprint and the cards) ----
window.WH_SPOTS = [
 { name: "Top of the racks", area: "Grocery, between aisles 5 and 6, 6 m up", x: 25.5, y: 28.4, f: 5.85, s: .8, face: Math.PI / 2, room: 0, enc: [24.9, 27.45, 27.55, 30.2, 5, 9], see: [28.1, 19.8, 0], lab: [21.6, 27.4], look: [28, 30, 5],
   how: "Climb the rolling stair ladder parked in aisle 6. At the top, crawl off the platform into the gap between the shrink-wrapped pallets.",
   why: "Nobody on the floor can see the top of a 6 m rack. Pallets box you in at both ends, a row of cases blocks the aisle 5 side, and the ladder's solid top rail blocks the aisle 6 side.",
   catch: "The ladder stays parked right next to you. A smart seeker climbs any ladder they find.", out: "Only the ladder." },
 { name: "Produce cooler roof", area: "Back wall, on top of the walk-in cooler, 4 m up", x: 68.55, y: 16.65, f: 4.0, s: .85, face: Math.PI / 2, room: 0, enc: [66.5, 14.75, 69.05, 17.25, 3.9, 9], see: [68.1, 25.3, 0], lab: [68.3, 12.3], look: [67, 14, 4.6],
   how: "Climb the yellow stair ladder in the back right corner beside the cooler, walk across the roof, and slip into the ring of stacked produce crates, round the inner crate.",
   why: "Nobody on the floor can see onto a roof. The crates are taller than a seeker standing on the roof, and the way in bends round an inner crate, so even someone up on the roof can't see in.",
   catch: "The ladder clangs when you climb it, so anyone near the back wall hears you go up.", out: "Back down the same ladder." },
 { name: "Back of the dairy cooler", area: "Back left corner, inside the walk-in cooler", x: 1.0, y: 10.9, f: 0, s: 1, face: Math.PI, room: 0, enc: [0, 10.15, 9.8, 19.8, -1, 5], see: [5.2, 21.6, 0], lab: [3.2, 8.4], look: [9, 12, 1.2],
   how: "Push through the plastic strips, walk down the right side to the back and along the back wall to the far corner.",
   why: "Three full rows of tall milk racks stand between you and the door, and the cooler has a roof. The strips are see-through, so the racks do the hiding.",
   catch: "One way in. But the racks have a gap at one end, so you can circle round them to dodge a seeker.", out: "The strip door." },
 { name: "Garden shed", area: "Seasonal", x: 45.5, y: 25.5, f: 0, s: 1, face: Math.PI, room: 4, enc: [45.1, 25.1, 47.9, 27.9, -1, 3], see: [46.5, 29.6, 0], lab: [43.4, 24.2], look: [46.5, 28, 1.2],
   how: "Walk up to the display shed. The door swings in, you step to the back corner, and it shuts behind you.",
   why: "Four solid walls, a roof and a closed door.",
   catch: "The door creaks, so seekers close by hear you go in.", out: "The one door." },
 { name: "Play fort clubhouse", area: "Seasonal", x: 50.5, y: 25.5, f: 1.5, s: .85, face: Math.PI, room: 0, enc: [49.9, 24.9, 54.1, 29.1, -1, 4], see: [53, 33.9, 0], lab: [52, 23.2], look: [53.4, 28, 1.2],
   how: "Crouch through the little kids' door on the side of the fort, climb the steps inside and pop up through the hatch into the clubhouse.",
   why: "The clubhouse has solid walls and a roof, and the only way in is the hatch in the floor. The windows are painted on.",
   catch: "Seekers hear the steps, and the only way out is back down the hatch, so if a seeker comes in the kids' door you are stuck.", out: "Back down the hatch and out the kids' door." },
 { name: "Display hot tub", area: "Seasonal", x: 46.25, y: 31.75, f: 0.3, s: .72, face: 0, room: 6, enc: [45, 30.5, 47.5, 33, -1, 2], see: [46.2, 34.35, 0], lab: [43.4, 31.6], look: [46.2, 34, 1],
   how: "Climb the step, drop into the left hot tub and sit down. The cover closes over you.",
   why: "You're inside a solid shell with the cover on.",
   catch: "There are two hot tubs side by side. Seekers who know the map will lift both covers.", out: "Climb out the top." },
 { name: "Drink case pocket", area: "Centre court", x: 48.2, y: 35.9, f: 0, s: .8, face: Math.PI / 2, room: 0, enc: [45, 35, 49.8, 39.8, -1, 3], see: [43.2, 37.4, 0], lab: [50.4, 34.2], look: [45, 37.4, 1],
   how: "Crouch into the narrow gap in the side of the big block of drink cases, then turn right into the hidden pocket.",
   why: "The gap bends, so nobody can see round the corner, and a layer of cases sits over your head.",
   catch: "You have to crawl in and out, so it's slow to escape if someone finds the gap.", out: "The one gap." },
 { name: "Under the manager's desk", area: "Upstairs office, above the restrooms", x: 88.8, y: 54.0, f: 4.0, s: .75, face: Math.PI / 2, room: 8, enc: [82.1, 50.1, 89.9, 59.9, 3.9, 7], see: [79, 54.5, 0], lab: [87.4, 57.6], look: [84, 54, 4.7],
   how: "Climb the stairs by the hearing booth, go through the office door and crouch under the desk.",
   why: "The office window starts above head height, so from the store below you only see the office ceiling. The desk has a solid front panel and top.",
   catch: "The stairs are a dead end with only one way down.", out: "The office door and the stairs." },
 { name: "Restroom stall", area: "Restrooms, right wall", x: 88.6, y: 53.7, f: 0, s: 1, face: Math.PI / 2, room: 9, enc: [87.6, 52.8, 89.85, 54.6, -1, 3], see: [85.4, 55.4, 0], lab: [84.6, 53.4], look: [85, 53.7, 1.2],
   how: "Walk in past the privacy wall and step into the middle stall.",
   why: "The stalls go from floor to 2.4 m with no gaps, and the privacy wall stops anyone seeing in from the store.",
   catch: "There are only three stalls, so seekers check them fast. Every stall door closes on its own, so a shut door doesn't give you away.", out: "Back out the entrance." },
 { name: "Eye exam room", area: "Optical", x: 84.75, y: 43.3, f: 0, s: .9, face: Math.PI / 2, room: 10, enc: [84.1, 36.1, 89.9, 43.9, -1, 4], see: [81.7, 41, 0], lab: [81.8, 44.6], look: [87, 40, 1.2],
   how: "Go behind the optical counter, through the exam room door, and tuck into the corner behind the tall lens cabinet.",
   why: "It's a closed room. Even with the door open, the cabinet blocks the view from the doorway.",
   catch: "Only one door, so if a seeker comes in you're cornered.", out: "The one door." },
 { name: "Hearing test booth", area: "Right wall, by optical", x: 86.1, y: 45.2, f: 0, s: .9, face: Math.PI / 2, room: 11, enc: [85.5, 44.6, 89.5, 48.6, -1, 3], see: [84.3, 47, 0], lab: [83.2, 47.6], look: [84, 46.5, 1.2],
   how: "Open the booth door and sit in the corner by the door.",
   why: "A soundproof box with solid walls, a roof and a door.",
   catch: "It's tiny. If the door opens, you're right there. The upside is your squeak is half as loud in here.", out: "The one door." },
 { name: "Pharmacy back room", area: "Pharmacy", x: 88.6, y: 29.4, f: 0, s: 1, face: 0, room: 12, enc: [84.1, 28.1, 89.9, 35.9, -1, 4], see: [82.6, 34.5, 0], lab: [86.3, 26.3], look: [89, 33, 1.2],
   how: "Go round the end of the pharmacy counter, through the door in the back wall, and round the end of the tall shelf to the far side.",
   why: "It's a closed room, and the tall shelf blocks the view even with the door open.",
   catch: "To get out you have to go back past the shelf end, toward whoever is coming in.", out: "The one door." },
 { name: "Tire storage maze", area: "Tire centre", x: 89.2, y: 1.1, f: 0, s: 1, face: 0, room: 13, enc: [80.1, 0, 89.9, 7.9, -1, 5], see: [82.6, 9.4, 0], lab: [86, -1.6], look: [84, 1.1, 1.2],
   how: "Through the tire centre door, then the storage room door, then zigzag through three rows of tall tire racks to the far corner.",
   why: "A closed room, and three rows of racks stand between you and the door.",
   catch: "It's the longest dead end in the store. Get found and there's no way past the seeker.", out: "Back through the zigzag." },
 { name: "Break room supply locker", area: "Back rooms, staff break room", x: 65.5, y: 4.4, f: 0, s: .85, face: Math.PI / 2, room: 14, enc: [65.13, 4.0, 65.85, 4.8, -1, 3], see: [63.4, 4.4, 0], lab: [63.4, 2.2], look: [62, 4.4, 1.2],
   how: "Through the staff door beside the bakery, into the break room, and step into the tall supply locker at the end of the lockers.",
   why: "A closed metal locker in a closed room.",
   catch: "Only that one locker is big enough for you, so seekers who know the map check it first.", out: "Back through the break room." },
 { name: "Bakery back corner", area: "Back rooms, bakery", x: 55.3, y: 1.1, f: 0, s: .9, face: Math.PI, room: 15, enc: [40.1, 0, 55.9, 9.9, -1, 11], see: [48, 14.6, 0], lab: [55.3, -1.6], look: [50, 0.6, 1.1],
   how: "Through the staff door beside the bakery cases, then down the narrow gap behind the covered bread racks to the corner.",
   why: "The covered bread racks wall the corner in, so you can't be seen through the big bakery window or from the doorway.",
   catch: "The gap is only one person wide. If someone walks in behind you, you're cornered.", out: "Back down the gap." },
 { name: "Delivery truck", area: "Receiving dock", x: 13.3, y: -11.6, f: 0, s: .9, face: 0, room: 0, enc: [12.7, -12.45, 15.3, -9.4, -1, 4], see: [14, -2, 0], lab: [10.4, -10], look: [14.9, -8, 1.2],
   how: "Through the swinging receiving doors, out the dock door into the trailer, and squeeze past the wall of pallets to the very front.",
   why: "The pallet wall is two pallets deep and the squeeze gap is narrow, so nobody can see round it to the front of the trailer.",
   catch: "It's the deepest dead end in the store. It's very safe, but if you're found there's no way out.", out: "Back through the squeeze gap." },
];
// section labels on the blueprint: [text, x, y, size]
window.WH_LABELS = [
 ["Receiving", 7.5, 4.2, 16], ["Delivery truck", 14, -6.2, 13], ["Meat room", 32, 8.3, 15], ["Bakery", 46, 7.6, 15], ["Break room", 61, 8.6, 15], ["Produce prep", 73, 4.4, 15],
 ["Dairy cooler", 5.4, 18.6, 14], ["Meat", 21, 12.4, 13], ["Rotisserie", 38.2, 13.4, 13], ["Bakery cases", 48, 12.6, 13], ["Produce cooler (walk on the roof)", 68, 21, 14],
 ["Tire centre", 86, 15.6, 15], ["Tire storage", 85, 7.2, 13],
 ["Grocery aisles 1 to 8", 22, 35.5, 16], ["Freezers", 3.6, 44.6, 12],
 ["Seasonal", 49, 30.2, 14], ["Playground", 60, 35.4, 14], ["Clothing · books", 51, 45.6, 13], ["Pallets", 55.4, 36.4, 12],
 ["Household 9 to 12", 70.6, 36, 15], ["Pharmacy", 82.4, 33.6, 13], ["Optical", 82.2, 39.6, 13], ["Restrooms", 84.9, 59.4, 12], ["Office upstairs", 86, 50.9, 11],
 ["Electronics", 56, 51.2, 14], ["Jewelry", 46.5, 49.6, 12], ["Checkouts", 29.5, 56.4, 15], ["Food court", 6, 57.4, 14], ["Membership", 75.5, 54.2, 13],
 ["Entrance", 67, 59.2, 13], ["Exit", 7, 59.4, 12],
];
// auto tour route: [x, y, floor height]
window.WH_TOUR = [
 [67, 58.6], [67, 50.6], [63.2, 47.2], [44.6, 46.7], [42.6, 44.5], [42.6, 35.5], [3, 35.5], [3, 22.5], [12.2, 21.2], [12.2, 12.8], [12.2, 7], [14, 3], [14, -6], [14, 3], [12.2, 7], [12.2, 12.8],
 [30, 13.8], [55, 13.8], [55, 7.5], [51, 6.6], [55, 7.5], [55, 13.8], [57.1, 13.8], [57.1, 7], [62.8, 6.6], [57.1, 7], [57.1, 13.8], [57.1, 22.9], [78.7, 22.9], [78.7, 21.8, 0], [78.7, 17.7, 4], [77.3, 16.9, 4], [71, 12.6, 4], [64, 12.6, 4], [71, 12.6, 4], [77.3, 16.9, 4], [78.7, 17.7, 4], [78.7, 21.8, 0],
 [78.7, 24.6], [81.5, 24.6], [82.6, 20], [82.6, 9.4], [82.6, 20], [81.5, 24.6], [78.3, 24.6], [78.3, 47.3], [81.4, 47.6], [81.6, 49.5], [82.2, 49.5, 0], [88.5, 49.5, 4], [89.1, 49.5, 4], [89.1, 51, 4], [85.5, 55.5, 4], [89.1, 51, 4], [89.1, 49.5, 4], [88.5, 49.5, 4], [82.2, 49.5, 0], [81.2, 49.5],
 [81.2, 52.2], [82.8, 52.2], [82.8, 54.9], [86, 54.9], [82.8, 54.9], [82.8, 52.2], [81, 52.2], [79.8, 57.7], [70, 57.7],
];
(() => {
  "use strict";
  const T = window.THREE;
  if (T && !T.__look) {
    T.__look = 1;
    const sh = T.Color.prototype.setHex, ss = T.Color.prototype.setStyle;
    T.Color.prototype.setHex = function (h) { sh.call(this, h); return this.convertSRGBToLinear(); };
    T.Color.prototype.setStyle = function (v) { if (/^#[0-9a-f]{6}$/i.test(v)) return this.setHex(parseInt(v.slice(1), 16)); ss.call(this, v); return this.convertSRGBToLinear(); };
    const Std = T.MeshStandardMaterial;
    T.MeshLambertMaterial = function (p) { return new Std(Object.assign({ roughness: 0.6, metalness: 0.02, envMapIntensity: 0.35 }, p)); };
  }
  const stage = document.getElementById("stage");
  const fpsEl = document.getElementById("fps");
  if (!T || !stage) { const n = document.getElementById("noGL"); if (n) n.hidden = false; return; }
  let renderer;
  try { renderer = new T.WebGLRenderer({ canvas: stage, antialias: true, powerPreference: "high-performance" }); }
  catch (e) { document.getElementById("noGL").hidden = false; return; }
  renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 1.75));
  renderer.outputEncoding = T.sRGBEncoding; renderer.toneMapping = T.ACESFilmicToneMapping; renderer.toneMappingExposure = 0.9;
  renderer.shadowMap.enabled = true; renderer.shadowMap.type = T.PCFSoftShadowMap; renderer.shadowMap.autoUpdate = false;
  const scene = new T.Scene();
  scene.background = new T.Color(0x1c2029);
  scene.fog = new T.Fog(0x1c2029, 45, 140);
  const camera = new T.PerspectiveCamera(70, 16 / 9, 0.05, 260);
  camera.rotation.order = "YXZ";
  scene.add(new T.HemisphereLight(0xf6f7ff, 0x4d525b, 0.3));
  const sun = new T.DirectionalLight(0xfff4e2, 1.35); sun.position.set(16, 40, 11); scene.add(sun); scene.add(sun.target);
  sun.castShadow = true; sun.shadow.mapSize.set(4096, 4096); sun.shadow.bias = -0.0005; sun.shadow.normalBias = 0.04; sun.shadow.radius = 2.5;
  Object.assign(sun.shadow.camera, { left: -58, right: 58, top: 52, bottom: -52, near: 1, far: 120 }); sun.shadow.camera.updateProjectionMatrix();
  if (T.RoomEnvironment) { const pm = new T.PMREMGenerator(renderer); scene.environment = pm.fromScene(new T.RoomEnvironment(), 0.04).texture; }

  // ---------- groups ----------
  const G = { main: new T.Group(), ceil: new T.Group(), lid: new T.Group(), upper: new T.Group(), fx: new T.Group() };
  Object.values(G).forEach((g) => scene.add(g));

  // Map coords: x 0..90 left to right, y 0 (back wall) .. 60 (front wall), z = height in metres.
  const WX = (x) => x - 45, WZ = (y) => y - 30;
  const BX = {}, SOL = [], OCC = [];
  function bx(x1, y1, x2, y2, b, t, c, o) {
    o = o || {};
    if (x1 > x2) [x1, x2] = [x2, x1];
    if (y1 > y2) [y1, y2] = [y2, y1];
    const k = (o.k || "lit") + "|" + (o.g || "main");
    (BX[k] || (BX[k] = [])).push([x1, y1, x2, y2, b, t, c]);
    if (!o.ns) SOL.push({ x1, x2, y1, y2, b, t, st: o.st ? 1 : 0 });
    if (o.k !== "glass" && o.k !== "cur" && !o.see) OCC.push({ x1, x2, y1, y2, b, t });
  }
  const sol = (x1, y1, x2, y2, b, t, st) => SOL.push({ x1, x2, y1, y2, b, t, st: st ? 1 : 0 });
  const UNIT = new T.BoxGeometry(1, 1, 1);
  const ROUND = T.RoundedBoxGeometry ? new T.RoundedBoxGeometry(1, 1, 1, 2, 0.06) : UNIT;
  // ---------- surface looks: each kind of thing gets its own texture, mapped in real metres so nothing stretches ----------
  let lseed = 99; const lr = () => { lseed = (lseed * 16807) % 2147483647; return (lseed - 1) / 2147483646; };
  function looksTex(sz, paint) { const c = document.createElement("canvas"); c.width = c.height = sz; paint(c.getContext("2d"), sz); const t = new T.CanvasTexture(c); t.wrapS = t.wrapT = T.RepeatWrapping; t.anisotropy = 8; t.encoding = T.sRGBEncoding; return t; }
  const speck = (g, s, n, a) => { for (let i = 0; i < n; i++) { const v = lr() < 0.5 ? 255 : 0; g.fillStyle = `rgba(${v},${v},${v},${a * lr()})`; g.fillRect(lr() * s, lr() * s, 1 + lr() * 2, 1 + lr() * 2); } };
  const LOOK = {
    card: { tile: 0.9, rough: 0.92, metal: 0, edge: 0.03, dark: 0.62, tape: 1, tex: looksTex(256, (g, s) => { g.fillStyle = "#f2f2f2"; g.fillRect(0, 0, s, s); for (let y = 0; y < s; y += 4) { g.fillStyle = `rgba(0,0,0,${0.03 + lr() * 0.03})`; g.fillRect(0, y, s, 1.5); } speck(g, s, 1400, 0.10); g.fillStyle = "rgba(0,0,0,.18)"; g.fillRect(s * 0.12, s * 0.2, s * 0.32, s * 0.16); g.fillRect(s * 0.12, s * 0.42, s * 0.2, s * 0.05); g.strokeStyle = "rgba(0,0,0,.15)"; g.lineWidth = 3; g.strokeRect(s * 0.62, s * 0.58, s * 0.24, s * 0.24); }) },
    wrap: { tile: 1.6, rough: 0.28, metal: 0, edge: 0.05, dark: 0.7, tex: looksTex(256, (g, s) => { g.fillStyle = "#f4f4f4"; g.fillRect(0, 0, s, s); for (let i = 0; i < 40; i++) { g.strokeStyle = `rgba(${lr() < 0.5 ? "255,255,255" : "0,0,0"},${0.05 + lr() * 0.08})`; g.lineWidth = 2 + lr() * 8; const y = lr() * s; g.beginPath(); g.moveTo(0, y); g.bezierCurveTo(s * 0.3, y + 20 * (lr() - 0.5), s * 0.7, y + 30 * (lr() - 0.5), s, y + 10 * (lr() - 0.5)); g.stroke(); } }) },
    wood: { tile: 1.2, rough: 0.85, metal: 0, edge: 0.025, dark: 0.55, tex: looksTex(256, (g, s) => { g.fillStyle = "#efefef"; g.fillRect(0, 0, s, s); for (let i = 0; i < 160; i++) { g.strokeStyle = `rgba(60,30,10,${0.04 + lr() * 0.1})`; g.lineWidth = 0.5 + lr() * 1.8; const y = lr() * s; g.beginPath(); g.moveTo(0, y); for (let x = 0; x <= s; x += 32) g.lineTo(x, y + Math.sin(x * 0.05 + i) * 2); g.stroke(); } for (let y = 0; y < s; y += s / 6) { g.fillStyle = "rgba(30,15,5,.35)"; g.fillRect(0, y, s, 2.5); } speck(g, s, 300, 0.12); }) },
    metal: { tile: 1.0, rough: 0.42, metal: 0.35, edge: 0.012, dark: 0.7, tex: looksTex(128, (g, s) => { g.fillStyle = "#f0f0f0"; g.fillRect(0, 0, s, s); for (let y = 0; y < s; y++) { g.fillStyle = `rgba(0,0,0,${lr() * 0.05})`; g.fillRect(0, y, s, 1); } speck(g, s, 200, 0.12); }) },
    wall: { tile: 2.4, rough: 0.9, metal: 0, edge: 0.04, dark: 0.82, tex: looksTex(256, (g, s) => { g.fillStyle = "#f3f3f3"; g.fillRect(0, 0, s, s); speck(g, s, 2500, 0.08); g.fillStyle = "rgba(0,0,0,.16)"; const bh = s / 12; for (let r = 0; r < 12; r++) { g.fillRect(0, r * bh, s, 1.5); const off = r % 2 ? s / 6 : 0; for (let x = off; x < s; x += s / 3) g.fillRect(x, r * bh, 1.5, bh); } }) },
    product: { tile: 1.0, rough: 0.45, metal: 0.02, edge: 0.025, dark: 0.7, label: 1, tex: null },
    paint: { tile: 1.0, rough: 0.55, metal: 0.05, edge: 0.03, dark: 0.68, tex: looksTex(128, (g, s) => { g.fillStyle = "#f4f4f4"; g.fillRect(0, 0, s, s); speck(g, s, 500, 0.07); }) },
  };
  LOOK.product.tex = LOOK.paint.tex;
  const TYPE = {};
  function initTypes() {
  C.card.forEach((c) => (TYPE[c] = "card")); C.wrap.forEach((c) => (TYPE[c] = "wrap"));
  ["#a9855c", "#8a7458", "#a47648", "#8a6a4a", "#5b3d2a", "#c99a5c", "#6b4a2e", "#9b6b43", "#6a4e34", "#8b6a4a"].forEach((c) => (TYPE[c] = "wood"));
  [C.blue, C.beam, C.steel, C.trim, "#9aa0a8", "#6d737c", "#4b5058", "#3c6fb0", "#aab1ba", "#cfd5dc", "#5b616b", "#30353d", "#6a707a", "#5f656e", "#b9c0c8", "#8a9099", "#26282c"].forEach((c) => (TYPE[c] = "metal"));
  [C.wall, C.wall2, C.white, "#dfe3e6", "#e9ecef", "#3d424b", "#dfe3e7", "#c7cad0", "#d9dde2"].forEach((c) => (TYPE[c] = "wall"));
  }
  const MATS = {};
  function lookMat(type, emis) {
    const ck = type + (emis ? "|e" : "");
    if (MATS[ck]) return MATS[ck];
    const L = LOOK[type];
    const m = new T.MeshStandardMaterial({ color: 0xffffff, map: L.tex, roughness: L.rough, metalness: L.metal, envMapIntensity: 0.35, emissive: emis ? 0x2a2e36 : 0x000000 });
    m.onBeforeCompile = (sh) => {
      sh.uniforms.uTile = { value: L.tile }; sh.uniforms.uEdge = { value: L.edge }; sh.uniforms.uDark = { value: L.dark }; sh.uniforms.uTape = { value: L.tape ? 1 : 0 }; sh.uniforms.uLabel = { value: L.label ? 1 : 0 };
      sh.vertexShader = "varying vec3 vLoc; varying vec3 vScl; varying vec3 vNl; varying vec2 vSeed;\n" + sh.vertexShader.replace("#include <begin_vertex>", `#include <begin_vertex>
        vLoc = position; vNl = normal;
        #ifdef USE_INSTANCING
          vScl = vec3(length(instanceMatrix[0].xyz), length(instanceMatrix[1].xyz), length(instanceMatrix[2].xyz)); vSeed = fract(instanceMatrix[3].xz * 0.371);
        #else
          vScl = vec3(1.0); vSeed = vec2(0.0);
        #endif`);
      sh.fragmentShader = "uniform float uTile; uniform float uEdge; uniform float uDark; uniform float uTape; uniform float uLabel; varying vec3 vLoc; varying vec3 vScl; varying vec3 vNl; varying vec2 vSeed;\n" + sh.fragmentShader
        .replace("#include <map_fragment>", `
        vec3 an = abs(vNl); vec3 pm = vLoc * vScl; vec3 dd = max((0.5 - abs(vLoc)) * vScl, 0.0); vec2 tuv; float ed; bool top = false;
        if (an.x >= an.y && an.x >= an.z) { tuv = pm.zy; ed = min(dd.y, dd.z); }
        else if (an.y >= an.z) { tuv = pm.xz; ed = min(dd.x, dd.z); top = vNl.y > 0.0; }
        else { tuv = pm.xy; ed = min(dd.x, dd.y); }
        vec4 tx = texture2D(map, tuv / uTile + vSeed);
        diffuseColor.rgb *= tx.rgb;
        if (uTape > 0.5 && top && abs(pm.x) < 0.035 && vScl.x > 0.3) diffuseColor.rgb = vec3(0.55, 0.42, 0.25);
        if (uLabel > 0.5 && !top && vNl.y > -0.5 && vScl.y > 0.18 && abs(pm.y + 0.02 * vScl.y) < 0.22 * vScl.y) { diffuseColor.rgb = mix(diffuseColor.rgb, vec3(0.92), 0.82); if (abs(pm.y) < 0.05 * vScl.y && abs(tuv.x) < 0.3 * max(vScl.x, vScl.z)) diffuseColor.rgb *= 0.35; }
        diffuseColor.rgb *= mix(uDark, 1.0, smoothstep(0.0, uEdge, ed));`)
        .replace("#include <roughnessmap_fragment>", "#include <roughnessmap_fragment>\n roughnessFactor *= mix(1.15, 0.85, tx.g);");
    };
    m.customProgramCacheKey = () => "look-" + ck;
    return (MATS[ck] = m);
  }
  function flush() {
    const dummy = new T.Object3D(), col = new T.Color(); initTypes();
    Object.keys(BX).forEach((k) => {
      const [kind, grp] = k.split("|"), L = BX[k];
      const parts = {};
      L.forEach((r) => {
        let key = kind;
        if (kind === "lit") {
          const type = TYPE[r[6]] || "paint", dx = r[2] - r[0], dy = r[5] - r[4], dz = r[3] - r[1];
          const rounded = (type === "card" || type === "wrap" || type === "paint") && Math.max(dx, dy, dz) < 2.6 && Math.min(dx, dy, dz) > 0.09;
          key = (rounded && type === "paint" && Math.max(dx, dy, dz) < 1.3 ? "product" : type) + (rounded ? "|r" : "");
        }
        (parts[key] || (parts[key] = [])).push(r);
      });
      Object.keys(parts).forEach((pk) => {
        const list = parts[pk];
        let mat;
        if (kind === "glow") mat = new T.MeshBasicMaterial({ color: 0xffffff, toneMapped: false });
        else if (kind === "glass") mat = new T.MeshStandardMaterial({ color: 0xffffff, transparent: true, opacity: 0.18, roughness: 0.04, metalness: 0.1, depthWrite: false });
        else if (kind === "cur") mat = new T.MeshStandardMaterial({ color: 0xffffff, transparent: true, opacity: 0.4, roughness: 0.3, depthWrite: false });
        else mat = lookMat(pk.split("|")[0], grp === "ceil");
        const m = new T.InstancedMesh(pk.endsWith("|r") ? ROUND : UNIT, mat, list.length);
        list.forEach((r, i) => {
          dummy.position.set(WX((r[0] + r[2]) / 2), (r[4] + r[5]) / 2, WZ((r[1] + r[3]) / 2));
          dummy.scale.set(Math.max(r[2] - r[0], 0.01), Math.max(r[5] - r[4], 0.01), Math.max(r[3] - r[1], 0.01));
          dummy.updateMatrix(); m.setMatrixAt(i, dummy.matrix);
          m.setColorAt(i, col.set(r[6]));
        });
        if (m.instanceColor) m.instanceColor.needsUpdate = true;
        if (kind === "glass" || kind === "cur") m.renderOrder = 2;
        if (kind === "lit") { m.castShadow = grp !== "ceil"; m.receiveShadow = true; }
        G[grp].add(m);
      });
    });
    contactShadows();
  }
  // soft dark patches on the floor under everything that stands on it (cheap "ambient occlusion")
  function contactShadows() {
    const W = 1472, H = 1184, sx = W / 92, sy = H / 74; // floor plane: x -1..91, y -13..61
    const c = document.createElement("canvas"); c.width = W; c.height = H; const g = c.getContext("2d");
    g.fillStyle = "#000"; g.fillRect(0, 0, W, H);
    const src = document.createElement("canvas"); src.width = W; src.height = H; const q = src.getContext("2d");
    const draw = (blur, grow, a) => { q.clearRect(0, 0, W, H); q.fillStyle = "#fff";
      Object.keys(BX).forEach((k) => { if (!k.startsWith("lit|main") && !k.startsWith("lit|lid") && !k.startsWith("lit|upper")) return; BX[k].forEach((r) => { if (r[4] > 0.06 || r[5] < 0.25) return; q.fillRect((r[0] + 1 - grow) * sx, (r[1] + 13 - grow) * sy, (r[2] - r[0] + grow * 2) * sx, (r[3] - r[1] + grow * 2) * sy); }); });
      g.filter = `blur(${blur}px)`; g.globalAlpha = a; g.drawImage(src, 0, 0); g.filter = "none"; g.globalAlpha = 1; };
    draw(14, 0.25, 0.35); draw(4, 0.06, 0.45);
    const t = new T.CanvasTexture(c);
    const m = new T.Mesh(new T.PlaneGeometry(92, 74), new T.MeshBasicMaterial({ color: 0x000000, alphaMap: t, transparent: true, opacity: 0.85, depthWrite: false, toneMapped: false }));
    m.rotation.x = -Math.PI / 2; m.position.set(WX(45), 0.024, WZ(24)); m.renderOrder = 1; G.main.add(m);
  }

  // seeded random
  let seed = 7;
  const rnd = () => { seed = (seed * 16807) % 2147483647; return (seed - 1) / 2147483646; };
  const pick = (a) => a[Math.floor(rnd() * a.length)];

  // ---------- textures and signs ----------
  function canvasTex(w, h, paint) {
    const c = document.createElement("canvas"); c.width = w; c.height = h;
    paint(c.getContext("2d"), w, h);
    const t = new T.CanvasTexture(c); t.anisotropy = 4; t.encoding = T.sRGBEncoding; return t;
  }
  const FONT = '"Glowfin Lexend", system-ui, "Segoe UI", sans-serif';
  // In the Lobby this page sits in a frame; GF_WAREHOUSE_HOST is the Lobby page (the door back, chat, emotes, your saved results)
  const host = () => { try { return (window.parent !== window && window.parent.GF_WAREHOUSE_HOST) || {}; } catch (e) { return {}; } };
  const IN_LOBBY = !!host().ready; if (IN_LOBBY) document.body.classList.add("lobby");
  let awake = !IN_LOBBY;
  function signTex(text, bg, fg, sub) {
    return canvasTex(1024, 256, (g, w, h) => {
      g.fillStyle = bg; g.fillRect(0, 0, w, h);
      g.fillStyle = fg; g.textAlign = "center"; g.textBaseline = "middle";
      let size = sub ? 112 : 132; g.font = `800 ${size}px ${FONT}`;
      while (g.measureText(text).width > w - 80 && size > 40) { size -= 6; g.font = `800 ${size}px ${FONT}`; }
      g.fillText(text, w / 2, sub ? h * 0.4 : h / 2 + 4);
      if (sub) { g.font = `600 44px ${FONT}`; g.globalAlpha = 0.85; g.fillText(sub, w / 2, h * 0.8); }
    });
  }
  // a sign plane; ry=0 faces the front of the store (+y). two=true adds a back face.
  function sign(text, x, y, z, ry, w, o) {
    o = o || {};
    const h = w / 4, tex = signTex(text, o.bg || "#0f3d8a", o.fg || "#ffffff", o.sub);
    const mat = new T.MeshBasicMaterial({ map: tex, toneMapped: false });
    const grp = new T.Group(); grp.position.set(WX(x), z, WZ(y)); grp.rotation.y = ry || 0;
    const a = new T.Mesh(new T.PlaneGeometry(w, h), mat); a.position.z = 0.03; grp.add(a);
    if (o.two !== false) { const b = new T.Mesh(new T.PlaneGeometry(w, h), mat); b.rotation.y = Math.PI; b.position.z = -0.03; grp.add(b); }
    (o.g ? G[o.g] : G.main).add(grp); return grp;
  }
  function numTex(n, bg, fg) {
    return canvasTex(128, 128, (g) => {
      g.fillStyle = bg; g.beginPath(); g.arc(64, 64, 60, 0, Math.PI * 2); g.fill();
      g.fillStyle = fg; g.font = `800 66px ${FONT}`; g.textAlign = "center"; g.textBaseline = "middle"; g.fillText(String(n), 64, 68);
    });
  }

  // ---------- floor ----------
  const floorTex = canvasTex(256, 256, (g) => {
    g.fillStyle = "#a3a7ad"; g.fillRect(0, 0, 256, 256);
    for (let i = 0; i < 900; i++) { g.fillStyle = `rgba(${rnd() < 0.5 ? "255,255,255" : "40,44,52"},${0.04 + rnd() * 0.05})`; g.fillRect(rnd() * 256, rnd() * 256, 2 + rnd() * 3, 2 + rnd() * 3); }
    g.strokeStyle = "rgba(50,54,62,.35)"; g.lineWidth = 2; g.strokeRect(1, 1, 254, 254);
  });
  floorTex.wrapS = floorTex.wrapT = T.RepeatWrapping; floorTex.repeat.set(23, 37);
  const floorTex2 = looksTex(1024, (g, s) => {
    g.fillStyle = "#80858c"; g.fillRect(0, 0, s, s);
    for (let i = 0; i < 90; i++) { const x = lr() * s, y = lr() * s, r = 30 + lr() * 160; const gr = g.createRadialGradient(x, y, 0, x, y, r); const v = lr() < 0.5 ? "255,255,255" : "70,74,82"; gr.addColorStop(0, `rgba(${v},${0.04 + lr() * 0.05})`); gr.addColorStop(1, `rgba(${v},0)`); g.fillStyle = gr; g.fillRect(x - r, y - r, r * 2, r * 2); }
    speck(g, s, 9000, 0.12);
    for (let i = 0; i < 26; i++) { g.strokeStyle = `rgba(40,42,48,${0.05 + lr() * 0.08})`; g.lineWidth = 1 + lr() * 2; g.beginPath(); const x = lr() * s, y = lr() * s; g.moveTo(x, y); g.lineTo(x + (lr() - 0.5) * 140, y + (lr() - 0.5) * 30); g.stroke(); }
    g.fillStyle = "rgba(45,48,55,.55)"; g.fillRect(0, 0, s, 2); g.fillRect(0, 0, 2, s);
  });
  floorTex2.repeat.set(92 / 6, 74 / 6);
  const floor = new T.Mesh(new T.PlaneGeometry(92, 74), new T.MeshStandardMaterial({ map: floorTex2, roughness: 0.3, metalness: 0.0, envMapIntensity: 0.6 }));
  floor.receiveShadow = true;
  floor.rotation.x = -Math.PI / 2; floor.position.set(0, 0, WZ(24)); G.main.add(floor);
  // asphalt outside the dock
  bx(-1, -13, 91, -0.4, -0.05, 0.005, "#2b2e33", { ns: 1, see: 1 });
  // back-of-house floor tint
  bx(0, 0, 80, 10, 0, 0.012, "#8f949b", { ns: 1, see: 1 });

  // ---------- colours ----------
  const C = {
    wall: "#c7cad0", wall2: "#b9bdc4", trim: "#8a9099", blue: "#1f5fbf", beam: "#f08a24", deck: "#8a7458",
    card: ["#b8895a", "#a87b4f", "#c49a68", "#9c7146"], wrap: ["#e6e9ee", "#d8dde4", "#eef1f4"],
    brand: ["#d94f4f", "#2f6db5", "#f2c14e", "#3d9a5b", "#7b4fb5", "#e07b39", "#f4f4f4", "#1d8a8a", "#c2185b"],
    steel: "#b9c0c8", white: "#eef1f3", dark: "#2c3038", black: "#1c1e22", wood: "#9b6b43", red: "#c8202c",
  };

  // ---------- generic helpers ----------
  // straight wall with gaps [[from,to]] along its length, from b to t. thick = 0.3
  function wallX(x1, x2, y, b, t, col, gaps, o) {
    let p = x1; (gaps || []).slice().sort((m, n) => m[0] - n[0]).forEach(([a, c]) => { if (a > p) bx(p, y - 0.15, a, y + 0.15, b, t, col, o); p = Math.max(p, c); });
    if (x2 > p) bx(p, y - 0.15, x2, y + 0.15, b, t, col, o);
  }
  function wallY(y1, y2, x, b, t, col, gaps, o) {
    let p = y1; (gaps || []).slice().sort((m, n) => m[0] - n[0]).forEach(([a, c]) => { if (a > p) bx(x - 0.15, p, x + 0.15, a, b, t, col, o); p = Math.max(p, c); });
    if (y2 > p) bx(x - 0.15, p, x + 0.15, y2, b, t, col, o);
  }
  // stairs: rect footprint, rising from (side) "from" to "to" (n/s/e/w), from z0 to z1
  function stairs(x1, y1, x2, y2, z0, z1, n, dir, col, open) {
    for (let i = 0; i < n; i++) {
      const h = z0 + (z1 - z0) * (i + 1) / n, a = i / n, b = (i + 1) / n;
      let r;
      if (dir === "n") r = [x1, y2 - (y2 - y1) * b, x2, y2 - (y2 - y1) * a];
      else if (dir === "s") r = [x1, y1 + (y2 - y1) * a, x2, y1 + (y2 - y1) * b];
      else if (dir === "e") r = [x1 + (x2 - x1) * a, y1, x1 + (x2 - x1) * b, y2];
      else r = [x2 - (x2 - x1) * b, y1, x2 - (x2 - x1) * a, y2];
      bx(r[0], r[1], r[2], r[3], h - 0.08, h, col || "#6d737c", { ns: 1 });
      if (!open) bx(r[0], r[1], r[2], r[3], z0, h - 0.08, "#4b5058", { ns: 1, see: 1 });
      else { const cy = (r[1] + r[3]) / 2, cx = (r[0] + r[2]) / 2, ax = dir === "n" || dir === "s";
        if (ax) { bx(r[0], cy - 0.03, r[0] + 0.06, cy + 0.03, z0, h - 0.08, col || "#6d737c", { ns: 1, see: 1 }); bx(r[2] - 0.06, cy - 0.03, r[2], cy + 0.03, z0, h - 0.08, col || "#6d737c", { ns: 1, see: 1 }); }
        else { bx(cx - 0.03, r[1], cx + 0.03, r[1] + 0.06, z0, h - 0.08, col || "#6d737c", { ns: 1, see: 1 }); bx(cx - 0.03, r[3] - 0.06, cx + 0.03, r[3], z0, h - 0.08, col || "#6d737c", { ns: 1, see: 1 }); } }
      sol(r[0], r[1], r[2], r[3], z0, h, 1);
    }
  }
  const rail = (x1, y1, x2, y2, z, col) => { bx(x1, y1, x2, y2, z + 0.95, z + 1.02, col || "#f2c14e", { ns: 1, see: 1 }); };

  // ---------- pallet racking ----------
  // runs along whichever side is longer. levels: beams at 2.0 / 4.0 and a solid top deck at 5.85.
  function rack(x1, y1, x2, y2, o) {
    o = o || {};
    const alongY = (y2 - y1) > (x2 - x1);
    const L0 = alongY ? y1 : x1, L1 = alongY ? y2 : x1 + (x2 - x1), D0 = alongY ? x1 : y1, D1 = alongY ? x2 : y2;
    const R = (l0, d0, l1, d1, b, t, c, oo) => alongY ? bx(d0, l0, d1, l1, b, t, c, oo) : bx(l0, d0, l1, d1, b, t, c, oo);
    const top = o.top || 5.85, n = Math.max(1, Math.round((L1 - L0) / 2.7)), bay = (L1 - L0) / n;
    for (let i = 0; i <= n; i++) {
      const l = L0 + i * bay, a = Math.max(L0, l - 0.06), b = Math.min(L1, l + 0.06);
      R(a, D0, b, D0 + 0.1, 0, top, C.blue, { ns: 1 }); R(a, D1 - 0.1, b, D1, 0, top, C.blue, { ns: 1 });
    }
    [2.0, 4.0].forEach((z) => { if (z < top) { R(L0, D0 - 0.02, L1, D0 + 0.08, z - 0.15, z, C.beam, { ns: 1 }); R(L0, D1 - 0.08, L1, D1 + 0.02, z - 0.15, z, C.beam, { ns: 1 }); } });
    R(L0, D0 - 0.02, L1, D0 + 0.08, top - 0.15, top - 0.05, C.beam, { ns: 1 }); R(L0, D1 - 0.08, L1, D1 + 0.02, top - 0.15, top - 0.05, C.beam, { ns: 1 });
    R(L0, D0, L1, D1, top - 0.08, top, C.deck, { ns: 1 });
    // stock: ground pallets, level 2 cases, level 3 shrink-wrapped
    const lv = [[0, 2.0 - 0.15], [2.0, 4.0 - 0.15], [4.0, top - 0.15]].filter((v) => v[0] < top - 0.3);
    for (let i = 0; i < n; i++) {
      const l = L0 + i * bay;
      lv.forEach(([z0, z1], li) => {
        const half = (bay - 0.16) / 2;
        for (let k = 0; k < 2; k++) {
          const s = l + 0.08 + k * half, e = s + half - 0.04;
          const hh = Math.min(z1 - z0 - 0.12, (li === 0 ? 1.35 : 1.25) + rnd() * 0.4);
          const col = li === 2 ? pick(C.wrap) : (rnd() < 0.45 ? pick(C.brand) : pick(C.card));
          R(s, D0 + 0.12, e, D1 - 0.12, z0 + 0.12, z0 + 0.12 + hh, col, { ns: 1 });
          R(s, D0, e, D1, z0, z0 + 0.12, "#a9855c", { ns: 1, see: 1 });
        }
      });
    }
    sol(alongY ? D0 : L0, alongY ? L0 : D0, alongY ? D1 : L1, alongY ? L1 : D1, 0, top);
    // overstock on the top deck (skipped where o.gap says)
    if (o.over !== false) {
      for (let i = 0; i < n * 2; i++) {
        const s = L0 + 0.1 + i * (bay / 2), e = s + bay / 2 - 0.2;
        if (o.gap && e > o.gap[0] && s < o.gap[1]) continue;
        if (rnd() < 0.12 && !o.full) continue;
        R(s, D0 + 0.05, e, D1 - 0.05, top, top + 1.05 + rnd() * 0.4, pick(C.wrap), {});
      }
    }
  }

  // ---------- doors (swing open when you walk up; seekers have to open them) ----------
  const DOORS = [];
  function door(x1, y1, x2, y2, b, h, col, hinge, to, room) {
    const alongX = (x2 - x1) > (y2 - y1), len = alongX ? x2 - x1 : y2 - y1, th = Math.max(0.05, alongX ? y2 - y1 : x2 - x1);
    const hx = alongX ? (hinge === "a" ? x1 : x2) : (x1 + x2) / 2, hy = alongX ? (y1 + y2) / 2 : (hinge === "a" ? y1 : y2);
    const sgn = hinge === "a" ? 1 : -1;
    let rot;
    if (alongX) rot = hinge === "a" ? (to === "n" ? 1 : -1) : (to === "s" ? 1 : -1);
    else rot = hinge === "a" ? (to === "e" ? 1 : -1) : (to === "w" ? 1 : -1);
    const pv = new T.Group(); pv.position.set(WX(hx), b, WZ(hy));
    const geo = alongX ? new T.BoxGeometry(len, h, th) : new T.BoxGeometry(th, h, len);
    const p = new T.Mesh(geo, new T.MeshLambertMaterial({ color: col }));
    if (alongX) p.position.set(sgn * len / 2, h / 2, 0); else p.position.set(0, h / 2, sgn * len / 2);
    pv.add(p);
    // small window strip so doors read as doors
    const win = new T.Mesh(alongX ? new T.BoxGeometry(len * 0.3, h * 0.2, th + 0.02) : new T.BoxGeometry(th + 0.02, h * 0.2, len * 0.3), new T.MeshBasicMaterial({ color: 0x3b4150 }));
    if (alongX) win.position.set(sgn * len * 0.5, h * 0.72, 0); else win.position.set(0, h * 0.72, sgn * len * 0.5);
    if (h > 1.6) pv.add(win);
    G.main.add(pv);
    const occ = { x1, x2, y1, y2, b, t: b + h, door: room || 0 };
    OCC.push(occ);
    DOORS.push({ pv, rot, cx: (x1 + x2) / 2, cy: (y1 + y2) / 2, z: b, o: 0, kind: "door", room: room || 0 });
  }
  // a lid hinged on its back (north) edge that lifts up
  function lid(x1, y1, x2, y2, z, col, room) {
    const pv = new T.Group(); pv.position.set(WX(x1 + (x2 - x1) / 2), z, WZ(y1));
    const p = new T.Mesh(new T.BoxGeometry(x2 - x1, 0.1, y2 - y1), new T.MeshLambertMaterial({ color: col }));
    p.position.set(0, 0.05, (y2 - y1) / 2); pv.add(p); G.main.add(pv);
    OCC.push({ x1, x2, y1, y2, b: z, t: z + 0.1, door: room });
    DOORS.push({ pv, cx: (x1 + x2) / 2, cy: (y1 + y2) / 2, z, o: 0, kind: "lid", room });
  }

  // ---------- sea friend ----------
  const matCache = {};
  const lam = (c, e) => { const k = c + "|" + (e || 0); return matCache[k] || (matCache[k] = new T.MeshLambertMaterial({ color: c, emissive: e || 0 })); };
  const SPH = new T.SphereGeometry(1, 16, 12);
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

  // =====================================================================
  //  THE BUILDING  (90 m x 60 m, 10 m to the roof)
  // =====================================================================
  // outer walls
  wallX(-0.4, 90.4, -0.2, 0, 10, C.wall2, [[12.5, 15.5]]);
  bx(12.5, -0.35, 15.5, -0.05, 3.3, 10, C.wall2);
  bx(12.4, -0.6, 15.6, -0.36, 3.0, 3.35, "#e8a92a", { ns: 1 }); // rolled-up dock door housing
  wallX(-0.4, 90.4, 60.2, 0, 10, C.wall2, [[5, 9], [64, 70]]);
  [[5, 9], [64, 70]].forEach(([a, b]) => {
    bx(a, 60.05, b, 60.35, 3.0, 10, C.wall2);
    bx(a, 60.15, b, 60.25, 0, 3.0, "#9fd3ff", { k: "glass" });
    bx(a + (b - a) / 2 - 0.04, 60.1, a + (b - a) / 2 + 0.04, 60.3, 0, 3.0, C.dark, { ns: 1, see: 1 });
  });
  wallY(-0.4, 60.4, -0.2, 0, 10, C.wall2);
  wallY(-0.4, 60.4, 90.2, 0, 10, C.wall2);
  // dark band along the top of the walls
  bx(-0.05, -0.05, 90.05, 0.0, 8.4, 10, "#5b616b", { ns: 1, see: 1 });
  bx(-0.05, 60.0, 90.05, 60.05, 8.4, 10, "#5b616b", { ns: 1, see: 1 });

  // roof: deck, trusses and lights (hidden in bird's-eye and the blueprint)
  bx(-0.4, -0.4, 90.4, 60.4, 10, 10.3, "#3d424b", { k: "lit", g: "ceil", ns: 1 });
  for (let x = 3; x < 90; x += 7.5) bx(x - 0.15, 0, x + 0.15, 60, 9.2, 9.8, "#6a707a", { g: "ceil", ns: 1 });
  for (let y = 4; y < 60; y += 8) bx(0, y - 0.1, 90, y + 0.1, 9.5, 9.7, "#5f656e", { g: "ceil", ns: 1 });
  for (let x = 5; x < 90; x += 6) for (let y = 3; y < 60; y += 6) bx(x - 0.7, y - 0.17, x + 0.7, y + 0.17, 8.85, 8.95, "#fffbe8", { k: "glow", g: "ceil", ns: 1, see: 1 });

  // ---------------- BACK OF HOUSE (y 0-10) ----------------
  // wall between the sales floor and the back rooms (full height)
  wallX(0, 80, 10, 0, 10, C.wall, [[10.8, 13.6], [24.6, 25.8], [27, 35], [42, 54], [54.4, 55.6], [56.6, 57.6]]);
  bx(10.8, 9.85, 13.6, 10.15, 2.4, 10, C.wall); bx(24.6, 9.85, 25.8, 10.15, 2.3, 10, C.wall);
  bx(54.4, 9.85, 55.6, 10.15, 2.3, 10, C.wall); bx(56.6, 9.85, 57.6, 10.15, 2.3, 10, C.wall);
  [[27, 35, 1.3, 2.6], [42, 54, 1.1, 3.0]].forEach(([a, b, lo, hi]) => {
    bx(a, 9.85, b, 10.15, 0, lo, C.wall); bx(a, 9.85, b, 10.15, hi, 10, C.wall);
    bx(a, 9.95, b, 10.05, lo, hi, "#bfe6ff", { k: "glass" });
  });
  // room dividers
  wallY(0, 9.85, 24, 0, 10, C.wall);
  wallY(0, 9.85, 40, 0, 10, C.wall);
  wallY(0, 9.85, 56, 0, 10, C.wall);
  wallY(0, 9.85, 66, 0, 10, C.wall, [[8.2, 9.4]]); bx(65.85, 8.2, 66.15, 9.4, 2.3, 10, C.wall);
  // doors (all swing; they close again on their own)
  door(10.8, 9.97, 12.2, 10.03, 0, 2.4, "#8d949e", "a", "s", 16);
  door(12.2, 9.97, 13.6, 10.03, 0, 2.4, "#8d949e", "b", "s", 16);
  door(24.6, 9.97, 25.8, 10.03, 0, 2.3, "#8d949e", "a", "n");
  door(54.4, 9.97, 55.6, 10.03, 0, 2.3, "#8d949e", "a", "n", 15);
  door(56.6, 9.97, 57.6, 10.03, 0, 2.3, "#8d949e", "b", "n", 14);
  door(65.97, 8.2, 66.03, 9.4, 0, 2.3, "#8d949e", "a", "e");
  sign("STAFF ONLY", 12.2, 10.2, 2.75, 0, 2.4, { bg: "#c8202c", two: false });
  sign("STAFF ONLY", 56, 10.2, 2.65, 0, 2.2, { bg: "#c8202c", two: false });

  // --- Receiving (x 0-24) ---
  bx(0.3, 0.3, 2.6, 2.6, 0, 2.9, "#3d8a55"); bx(0.5, 2.6, 2.4, 2.7, 0.6, 1.9, C.dark, { ns: 1 }); // baler
  for (let i = 0; i < 3; i++) for (let j = 0; j < 2; j++) bx(3 + i * 1.3, 2.75, 4.2 + i * 1.3, 3.95, j * 1.05, j * 1.05 + 1.05, pick(C.card)); // cardboard bales
  rack(4.5, 0.2, 11.8, 1.4, { full: 1 }); rack(16.6, 0.2, 23.7, 1.4, { full: 1 });
  [[3, 5, 1.8], [6.5, 5.3, 1.6], [9.2, 4.6, 1.9], [17, 5.2, 1.7], [19.8, 4.4, 1.5], [21.6, 6.8, 1.8]].forEach(([x, y, h]) => {
    bx(x, y, x + 1.2, y + 1.0, 0, 0.13, "#a9855c"); bx(x + 0.05, y + 0.05, x + 1.15, y + 0.95, 0.13, h, pick(C.wrap));
  });
  // appliance boxes and a parked forklift
  bx(1, 7.3, 2.1, 8.2, 0, 1.8, "#d8c39a"); bx(2.3, 7.3, 3.4, 8.2, 0, 1.8, "#d8c39a"); bx(1, 8.4, 2.1, 9.4, 0, 1.0, "#c9b386");
  bx(18, 8.0, 19.3, 9.6, 0, 1.25, "#e8a92a"); bx(18.05, 8.0, 19.25, 8.9, 1.25, 2.2, C.dark, { ns: 1 }); bx(18.1, 7.4, 19.2, 8.0, 0, 0.1, "#555", { ns: 1, see: 1 });
  // dock: bumpers and leveler
  bx(12.5, 0.0, 15.5, 1.0, 0, 0.03, "#6f747c", { ns: 1, see: 1 });
  bx(12.1, 0.0, 12.5, 0.3, 0.6, 1.1, C.black); bx(15.5, 0.0, 15.9, 0.3, 0.6, 1.1, C.black);
  sign("RECEIVING", 12, 0.25, 4.6, 0, 3.2, { bg: "#30353d", two: false });

  // --- Delivery trailer at the dock ---
  bx(12.5, -0.45, 12.75, 0.0, 0, 3.2, C.black); bx(15.25, -0.45, 15.5, 0.0, 0, 3.2, C.black); // dock seal
  bx(12.6, -12.4, 12.75, -0.4, 0, 3.0, "#e9ecef"); bx(15.25, -12.4, 15.4, -0.4, 0, 3.0, "#e9ecef");
  bx(12.6, -12.55, 15.4, -12.4, 0, 3.0, "#e9ecef");
  bx(12.6, -12.55, 15.4, -0.4, 2.9, 3.05, "#dfe3e7", { g: "lid" });
  bx(12.75, -12.4, 15.25, -0.4, 0, 0.02, "#8a6a4a", { ns: 1, see: 1 });
  // outside the trailer you can't walk
  sol(-1, -13, 12.6, -0.4, 0, 10); sol(15.4, -13, 91, -0.4, 0, 10);
  // the pallet wall: two pallets deep, one narrow squeeze gap on the right
  [[-9.4, -8.4], [-8.4, -7.4]].forEach(([a, b]) => { [[12.75, 13.65], [13.65, 14.55]].forEach(([c, d]) => { bx(c + 0.02, a + 0.02, d - 0.02, b - 0.02, 0, 0.13, "#a9855c"); bx(c + 0.03, a + 0.03, d - 0.03, b - 0.03, 0.13, 1.85, pick(C.wrap)); }); });
  bx(14.3, -12.38, 15.24, -11.2, 0, 1.6, pick(C.card)); // a last pallet in the nose
  sign("BIG CRATE FREIGHT", 14, -12.39, 2.0, 0, 2.4, { bg: "#c8202c", two: false });

  // --- Meat room (x 24-40) ---
  [[27, 3, 33, 4.2], [27, 6, 33, 7.2], [35, 2, 39.5, 3.2]].forEach(([a, b, c, d]) => bx(a, b, c, d, 0, 0.92, C.steel));
  bx(36, 6.5, 37.2, 7.7, 0, 1.6, "#d9dde2"); bx(24.3, 0.3, 30, 1.4, 0, 2.2, "#e3e7ea");
  // --- Bakery (x 40-56) ---
  bx(40.3, 0.2, 48, 1.7, 0, 2.5, C.steel); for (let x = 41; x < 48; x += 1.9) bx(x, 1.7, x + 1.2, 1.74, 0.8, 1.9, "#ffb347", { k: "glow", ns: 1 });
  bx(42, 4.2, 50, 5.4, 0, 0.92, C.steel); bx(42.6, 4.4, 45, 5.2, 0.92, 1.0, "#e8d7b5", { ns: 1, see: 1 });
  bx(40.6, 6.6, 41.8, 7.8, 0, 1.4, "#d5d9de"); bx(50.6, 7.3, 51.6, 9.6, 0, 2.1, C.steel);
  // covered rolling bread racks, pushed tight together
  const breadRack = (a, b, c, d) => { bx(a, b, c, d, 0.08, 1.85, "#f1efe6"); bx(a, b, c, d, 0, 0.08, "#555b63", { ns: 1, see: 1 }); };
  for (let i = 0; i < 4; i++) for (let j = 0; j < 3; j++) breadRack(51.5 + i * 0.75, 0.9 + j * 0.87, 51.5 + (i + 1) * 0.75, 0.9 + (j + 1) * 0.87);
  breadRack(54.5, 1.9, 55.85, 2.75); breadRack(54.5, 2.75, 55.85, 3.6);
  // --- Break room (x 56-66) ---
  bx(57, 0.2, 58.2, 1.05, 0, 1.9, "#2f6db5"); bx(57.1, 1.05, 58.1, 1.07, 0.5, 1.7, "#bfe6ff", { k: "glow", ns: 1 });
  bx(58.5, 0.2, 59.7, 1.05, 0, 1.9, "#c8202c"); bx(58.6, 1.05, 59.6, 1.07, 0.5, 1.7, "#ffe2b8", { k: "glow", ns: 1 });
  bx(56.15, 3, 56.9, 7, 0, 0.9, "#8a6a4a"); bx(56.2, 4.2, 56.8, 4.9, 0.9, 1.25, C.dark, { ns: 1 });
  bx(59, 4, 62.2, 5.2, 0.7, 0.76, "#e0d6c2", { ns: 1 }); bx(59.1, 4.1, 59.2, 5.1, 0, 0.7, C.dark); bx(62.0, 4.1, 62.1, 5.1, 0, 0.7, C.dark);
  for (let i = 0; i < 3; i++) { bx(59.3 + i * 1, 3.3, 59.8 + i * 1, 3.8, 0, 0.46, "#2f3766"); bx(59.3 + i * 1, 5.4, 59.8 + i * 1, 5.9, 0, 0.46, "#2f3766"); }
  // lockers along the right wall; the tall supply locker at y 4.0-4.8 is hollow
  for (let y = 1.0; y < 7.0; y += 0.5) { if (y >= 3.99 && y < 4.79) continue; bx(65.15, y + 0.01, 65.85, y + 0.49, 0, 2.0, "#6f8fb5"); bx(65.13, y + 0.2, 65.15, y + 0.3, 1.2, 1.5, C.dark, { ns: 1, see: 1 }); }
  bx(65.15, 4.0, 65.85, 4.03, 0, 2.05, "#5d7ca0"); bx(65.15, 4.77, 65.85, 4.8, 0, 2.05, "#5d7ca0");
  bx(65.15, 4.0, 65.85, 4.8, 2.0, 2.05, "#5d7ca0");
  door(65.12, 4.03, 65.16, 4.77, 0, 2.0, "#7d9cc0", "a", "w", 14);
  sign("TIME CLOCK", 61, 0.2, 2.4, 0, 1.6, { bg: "#30353d", two: false });
  // --- Produce prep (x 66-80) ---
  [[68, 2, 1.6], [70, 2, 1.4], [72.5, 2, 1.7], [68, 5.5, 1.5], [74.5, 5.2, 1.6], [77, 2.2, 1.8]].forEach(([x, y, h]) => { bx(x, y, x + 1.2, y + 1.0, 0, 0.13, "#a9855c"); bx(x + 0.05, y + 0.05, x + 1.15, y + 0.95, 0.13, h, pick(["#3d9a5b", "#f2c14e", "#d94f4f", "#b8895a"])); });
  bx(70, 7.5, 76, 8.6, 0, 0.92, C.steel);

  // ---------------- SALES FLOOR: back wall row ----------------
  // Dairy walk-in cooler (x 0-10, y 10-20)
  wallX(0, 10, 19.9, 0, 4.0, C.white, [[4, 6.5]]); bx(4, 19.75, 6.5, 20.05, 2.6, 4.0, C.white);
  wallY(10.15, 20.05, 9.9, 0, 4.0, C.white);
  bx(0, 10.15, 10.05, 20.05, 3.85, 4.05, "#dfe3e6", { g: "lid" });
  for (let x = 4.1; x < 6.45; x += 0.2) bx(x, 19.88, x + 0.18, 19.92, 0, 2.6, "#cfe8f5", { k: "cur", ns: 1 });
  [11.6, 14.1, 16.6].forEach((y) => {
    bx(0.2, y + 0.38, 8.6, y + 0.42, 0, 1.95, C.steel); sol(0.2, y, 8.6, y + 0.8, 0, 1.95);
    [0.05, 0.65, 1.25, 1.85].forEach((z) => bx(0.2, y, 8.6, y + 0.8, z, z + 0.05, C.steel, { ns: 1, see: 1 }));
    [0.2, 2.95, 5.75, 8.55].forEach((x) => bx(x, y, x + 0.05, y + 0.8, 0, 1.95, C.steel, { ns: 1, see: 1 }));
    for (let x = 0.3; x < 8.4; x += 0.55) [0.1, 0.7, 1.3].forEach((z) => { if (rnd() < 0.9) { const c = pick(["#f4f4f4", "#e8eef5", "#ffe9a8", "#cfe3ff"]); bx(x, y + 0.02, x + 0.48, y + 0.37, z, z + 0.48, c, { ns: 1 }); bx(x, y + 0.43, x + 0.48, y + 0.78, z, z + 0.48, c, { ns: 1 }); } });
  });
  bx(0.2, 18.4, 3.4, 19.4, 0, 1.4, "#f6e7b3"); // pallet of eggs by the door
  sign("DAIRY", 5.25, 20.1, 3.2, 0, 3.2, { bg: "#1d6fb8", two: false });
  // meat cases + window into the meat room
  [[15, 23.8], [26.6, 36]].forEach(([a, b]) => { bx(a, 10.3, b, 11.5, 0, 1.0, C.white); bx(a + 0.1, 10.4, b - 0.1, 11.4, 1.0, 1.02, "#d0474f", { k: "glow", ns: 1, see: 1 }); });
  // rotisserie ovens and the hot case
  bx(36.5, 10.25, 40, 11.3, 0, 2.1, "#2e3238"); bx(36.7, 11.3, 39.8, 11.33, 0.4, 1.9, "#ff9a3c", { k: "glow", ns: 1 });
  bx(36.5, 11.6, 40, 12.5, 0, 1.25, "#3a3f47");
  // bakery cases
  bx(42, 10.3, 54, 11.4, 0, 1.25, "#7a5236"); bx(42.1, 10.4, 53.9, 11.3, 1.25, 1.27, "#f2d39b", { k: "glow", ns: 1, see: 1 });
  sign("MEAT", 25, 10.2, 3.4, 0, 3, { bg: "#c8202c", two: false });
  sign("ROTISSERIE", 38.2, 10.2, 3.4, 0, 3.2, { bg: "#e07b39", two: false });
  sign("BAKERY", 48, 10.2, 3.6, 0, 3.4, { bg: "#7a5236", two: false });
  // back aisle pallet displays
  [[16, 16.2, "#2f6db5"], [19.5, 16.2, "#2f6db5"], [23, 16.2, "#d94f4f"], [28, 16.2, "#f2c14e"], [31.5, 16.2, "#3d9a5b"], [46, 15.6, "#e07b39"], [50, 15.6, "#b8895a"]].forEach(([x, y, c]) => {
    bx(x, y, x + 2.4, y + 2.0, 0, 0.13, "#a9855c"); bx(x + 0.05, y + 0.05, x + 2.35, y + 1.95, 0.13, 1.35, c);
  });

  // Produce walk-in cooler with a walkable roof (x 58-78, y 10.5-22)
  wallX(58, 78, 10.6, 0, 4.0, C.white);
  wallX(58, 78, 21.9, 0, 4.0, C.white, [[61, 64], [72, 75]]);
  bx(61, 21.75, 64, 22.05, 2.7, 4.0, C.white); bx(72, 21.75, 75, 22.05, 2.7, 4.0, C.white);
  wallY(10.6, 22.05, 58.1, 0, 4.0, C.white); wallY(10.6, 22.05, 77.9, 0, 4.0, C.white);
  bx(57.95, 10.45, 78.05, 22.05, 3.85, 4.0, "#9aa0a8");
  [[61, 64], [72, 75]].forEach(([a, b]) => { for (let x = a + 0.1; x < b - 0.05; x += 0.2) bx(x, 21.88, x + 0.18, 21.92, 0, 2.7, "#cfe8f5", { k: "cur", ns: 1 }); });
  for (let x = 59; x < 77; x += 2.6) for (let y = 12; y < 20; y += 3.2) { if (x > 67 && x < 70 && y > 14) continue; bx(x, y, x + 1.6, y + 1.2, 0, 0.13, "#a9855c"); bx(x + 0.05, y + 0.05, x + 1.55, y + 1.15, 0.13, 1.0 + rnd() * 0.5, pick(["#3d9a5b", "#f2c14e", "#d94f4f", "#7b4fb5", "#e07b39"])); }
  sign("PRODUCE", 68, 22.1, 3.25, 0, 3.6, { bg: "#3d9a5b", two: false });
  // stair ladder up to the roof, in the back corner
  stairs(78.2, 18.0, 79.2, 21.6, 0, 4.0, 7, "n", "#e8a92a", true); bx(78.2, 18.0, 78.26, 21.6, 0, 0.06, "#e8a92a", { ns: 1, see: 1 }); for (let i = 0; i < 4; i++) bx(78.2, 18 + i * 1.2, 78.26, 18.06 + i * 1.2, 0, 4 - i * 1.1, "#e8a92a", { ns: 1, see: 1 });
  bx(78.0, 16.4, 79.2, 18.0, 3.92, 4.0, "#e8a92a"); rail(79.15, 16.4, 79.25, 21.6, 3.0, "#e8a92a");
  // roof stock: produce crates, with the hiding ring near the middle
  const crate = (a, b, c, d, h, col) => bx(a, b, c, d, 4.0, 4.0 + h, col || pick(["#6b8f3a", "#8a6a3a", "#b8895a", "#4f7a3a"]));
  crate(67.6, 14.2, 69.6, 14.8, 1.75); crate(66.0, 17.2, 69.6, 17.8, 1.75); crate(66.0, 14.2, 66.6, 17.2, 1.75); crate(69.0, 14.8, 69.6, 17.2, 1.75);
  crate(66.6, 15.45, 68.1, 15.95, 1.75); // inner crate so you can't see straight in through the gap
  [[59, 11.2, 61, 12.8], [62, 18, 64.5, 20], [71, 11.0, 73.5, 12.6], [73, 18.6, 76, 20.6], [59.5, 15.5, 61.2, 17.5]].forEach(([a, b, c, d]) => crate(a, b, c, d, 1.0 + rnd() * 0.7));

  // ---------------- TIRE CENTRE (x 80-90, y 0-28) ----------------
  wallY(0, 28.15, 80, 0, 10, C.wall, [[24, 25.2]]); bx(79.85, 24, 80.15, 25.2, 2.3, 10, C.wall);
  wallX(80, 90, 28, 0, 10, C.wall);
  door(79.97, 24, 80.03, 25.2, 0, 2.3, "#8d949e", "a", "e");
  sign("TIRE CENTER", 79.8, 24.6, 3.4, -Math.PI / 2, 3.6, { bg: "#30353d", two: false });
  // garage doors and lifts
  [[9.5, 15], [16.5, 22]].forEach(([a, b]) => { bx(89.75, a, 89.85, b, 0, 4.2, "#e3e6ea", { ns: 1 }); for (let z = 0.6; z < 4.2; z += 0.6) bx(89.72, a, 89.75, b, z, z + 0.04, "#aab1ba", { ns: 1, see: 1 }); });
  [[10.2, "#2f6db5"], [17.2, "#c8202c"]].forEach(([y, c]) => {
    bx(83.6, y, 83.8, y + 4.6, 0, 3.2, "#e8a92a"); bx(88.8, y, 89.0, y + 4.6, 0, 3.2, "#e8a92a");
    bx(84.4, y + 0.3, 88.2, y + 4.3, 0.9, 1.6, c); bx(83.8, y + 0.8, 84.9, y + 1.0, 0.72, 0.9, "#e8a92a", { ns: 1, see: 1 }); bx(83.8, y + 3.6, 84.9, y + 3.8, 0.72, 0.9, "#e8a92a", { ns: 1, see: 1 }); bx(87.7, y + 0.8, 88.8, y + 1.0, 0.72, 0.9, "#e8a92a", { ns: 1, see: 1 }); bx(87.7, y + 3.6, 88.8, y + 3.8, 0.72, 0.9, "#e8a92a", { ns: 1, see: 1 });
    [[84.5, y + 0.6], [84.5, y + 3.4], [87.5, y + 0.6], [87.5, y + 3.4]].forEach(([wx, wy]) => bx(wx - 0.12, wy - 0.33, wx + 0.12, wy + 0.33, 0.6, 1.25, "#1c1e22", { ns: 1, see: 1 })); bx(84.9, y + 1.2, 87.7, y + 3.6, 1.6, 2.3, c); bx(84.95, y + 1.3, 87.65, y + 3.5, 1.65, 2.25, "#9fc6e8", { ns: 1 });
  });
  for (let y = 9; y < 21.6; y += 1.4) bx(80.3, y, 81.4, y + 1.2, 0, 2.2, C.black);
  bx(82.5, 25.6, 88.5, 26.5, 0, 1.1, "#5b616b"); bx(85.5, 26.6, 87, 27.6, 0, 1.0, "#c8202c");
  // tire storage room: a maze of tall tire racks
  wallX(80.15, 89.85, 8, 0, 4.0, C.wall, [[82, 83.2]]); bx(82, 7.85, 83.2, 8.15, 2.3, 4.0, C.wall);
  bx(80.15, 0, 90, 8.15, 4.0, 4.15, "#9aa0a8", { g: "lid" });
  door(82, 7.97, 83.2, 8.03, 0, 2.3, "#8d949e", "a", "s", 13);
  const tireRack = (a, b, c, d) => { bx(a, b, c, d, 0, 2.4, "#26282c"); for (let z = 0.5; z < 2.4; z += 0.6) bx(a - 0.02, b - 0.02, c + 0.02, d + 0.02, z, z + 0.06, "#e8a92a", { ns: 1, see: 1 }); };
  tireRack(81.1, 6.0, 89.85, 6.8); tireRack(80.15, 4.0, 88.9, 4.8); tireRack(81.1, 2.0, 89.85, 2.8);
  sign("TIRE STORAGE", 82.6, 8.2, 2.75, 0, 1.8, { bg: "#30353d", two: false });

  // ---------------- RIGHT STRIP: pharmacy, optical, hearing, restrooms, office ----------------
  // Pharmacy (y 28-36): counter, shelves, back room through the door in the x=84 wall
  bx(80.2, 29, 81.0, 35, 0, 1.1, "#e9ecef"); bx(80.15, 29, 81.05, 35, 1.1, 1.15, "#5b616b", { ns: 1 });
  bx(82, 28.5, 83.0, 33, 0, 2.0, "#d5d9de");
  wallY(28.15, 36, 84, 0, 3.2, C.white, [[34, 35]]); bx(83.85, 34, 84.15, 35, 2.3, 3.2, C.white);
  wallX(84, 90, 36, 0, 3.2, C.white);
  bx(83.85, 28.15, 90, 36.15, 3.2, 3.35, "#dfe3e6", { g: "lid" });
  door(83.97, 34, 84.03, 35, 0, 2.3, "#a9b0b8", "b", "e", 12);
  bx(84.15, 31.98, 89.0, 32.02, 0, 2.2, "#cfd5dc"); sol(84.15, 31.6, 89.0, 32.4, 0, 2.2);
  [0.05, 0.6, 1.15, 1.7, 2.15].forEach((z) => bx(84.15, 31.6, 89.0, 32.4, z, z + 0.05, "#cfd5dc", { ns: 1, see: 1 }));
  for (let x = 84.3; x < 88.8; x += 0.5) [0.1, 0.65, 1.2, 1.75].forEach((z) => { const c = pick(["#ffffff", "#e9f3ff", "#ffeaea", "#eaffef"]); bx(x, 31.65, x + 0.4, 31.95, z, z + 0.32, c, { ns: 1 }); bx(x, 32.05, x + 0.4, 32.35, z, z + 0.32, c, { ns: 1 }); });
  bx(85, 35.0, 87.5, 35.85, 0, 2.2, "#cfd5dc"); bx(85, 33.0, 87, 33.8, 0, 0.9, "#8a6a4a");
  bx(84.4, 28.4, 87, 29.2, 0, 1.2, "#b8895a"); bx(85.2, 29.8, 86.6, 31.0, 0, 0.9, "#b8895a");
  sign("PHARMACY", 80.6, 32, 2.6, -Math.PI / 2, 3.2, { bg: "#1d8a8a" });
  // Optical (y 36-44): frame displays out front, the eye exam room behind
  bx(80.3, 37, 81.3, 41, 0, 1.0, "#e9ecef"); bx(82.2, 37, 83.1, 39.2, 0, 1.9, "#30353d"); bx(82.2, 42.4, 83.1, 43.8, 0, 1.9, "#30353d");
  wallY(36, 44.15, 84, 0, 3.2, C.white, [[40.5, 41.5]]); bx(83.85, 40.5, 84.15, 41.5, 2.3, 3.2, C.white);
  wallX(84, 90, 44, 0, 3.2, C.white);
  bx(83.85, 36, 90, 44.15, 3.2, 3.35, "#dfe3e6", { g: "lid" });
  door(83.97, 40.5, 84.03, 41.5, 0, 2.3, "#a9b0b8", "b", "e", 10);
  bx(84.15, 41.7, 85.2, 42.5, 0, 2.1, "#7a5236"); // tall lens cabinet beside the door
  bx(87.4, 39.4, 88.6, 40.6, 0, 1.0, "#30353d"); bx(87.6, 39.5, 88.4, 40.5, 1.0, 1.5, "#30353d", { ns: 1 }); bx(86.6, 39.8, 87.4, 40.2, 1.2, 1.5, "#9aa0a8", { ns: 1 }); bx(87.25, 39.9, 87.4, 40.1, 0, 1.2, "#9aa0a8", { ns: 1, see: 1 });
  bx(84.15, 37.0, 84.19, 38.4, 1.2, 2.2, "#ffffff", { k: "glow", ns: 1 }); bx(88.4, 42.4, 89.8, 43.6, 0, 0.76, "#8a6a4a");
  sign("OPTICAL", 80.6, 39, 2.6, -Math.PI / 2, 3.0, { bg: "#2f6db5" });
  // Hearing test booth (freestanding, soundproof)
  bx(85.5, 44.6, 89.5, 44.75, 0, 2.4, "#8fa3b8"); bx(85.5, 48.45, 89.5, 48.6, 0, 2.4, "#8fa3b8");
  bx(89.35, 44.6, 89.5, 48.6, 0, 2.4, "#8fa3b8");
  bx(85.5, 44.6, 85.65, 46.0, 0, 2.4, "#8fa3b8"); bx(85.5, 47.0, 85.65, 48.6, 0, 2.4, "#8fa3b8"); bx(85.5, 46.0, 85.65, 47.0, 2.0, 2.4, "#8fa3b8");
  bx(85.5, 44.6, 89.5, 48.6, 2.4, 2.5, "#7d90a5", { g: "lid" });
  door(85.55, 46.0, 85.6, 47.0, 0, 2.0, "#6f8297", "b", "w", 11);
  bx(87.8, 46.8, 89.3, 48.4, 0, 0.75, "#8a6a4a"); bx(88.1, 45.4, 88.7, 46.0, 0, 0.5, "#2f3766");
  sign("HEARING AIDS", 84.8, 45, 2.9, -Math.PI / 2, 2.4, { bg: "#7b4fb5" });
  // Stairs up to the manager's office (along y 49-50, rising east)
  stairs(82.2, 49.05, 88.5, 49.88, 0, 4.0, 7, "e", "#6d737c"); for (let i = 0; i < 7; i++) sol(82.2 + i * 0.9, 48.95, 83.1 + i * 0.9, 49.05, 0, (i + 1) * 4 / 7 + 1.0);
  bx(88.5, 49.05, 89.85, 49.95, 3.92, 4.0, "#6d737c"); sol(88.5, 49.05, 89.85, 49.95, 0, 4.0); bx(88.5, 48.95, 89.85, 49.03, 4.9, 4.98, "#f2c14e", { ns: 1, see: 1 }); [88.5, 89.2, 89.8].forEach((x) => bx(x, 48.95, x + 0.05, 49.03, 4.0, 4.9, "#f2c14e", { ns: 1, see: 1 })); sol(88.5, 48.9, 89.9, 49.03, 4.0, 5.0);
  for (let i = 0; i < 7; i++) { rail(82.2 + i * 0.9, 49.0, 82.2 + (i + 1) * 0.9, 49.06, (i + 1) * 4 / 7, "#f2c14e"); bx(82.2 + i * 0.9, 49.0, 82.26 + i * 0.9, 49.06, (i + 1) * 4 / 7, (i + 1) * 4 / 7 + 0.95, "#f2c14e", { ns: 1, see: 1 }); }
  // Restrooms (x 82-90, y 50-60), 3.8 m walls; their ceiling is the office floor
  wallY(49.85, 60.05, 82, 0, 3.8, C.white, [[51.6, 52.8]]); bx(81.85, 51.6, 82.15, 52.8, 2.3, 3.8, C.white);
  wallX(82, 90, 50.05, 0, 3.8, C.white);
  bx(81.85, 49.95, 90, 60.05, 3.8, 4.0, "#9aa0a8", { g: "upper" });
  bx(83.2, 50.2, 83.35, 54.4, 0, 2.4, "#7fa3c8"); // privacy wall
  for (let y = 55.2; y < 59.4; y += 1.1) { bx(82.15, y, 82.75, y + 0.8, 0, 0.9, "#e9ecef"); bx(82.15, y, 82.18, y + 0.8, 1.2, 2.0, "#cfe3f0", { k: "glow", ns: 1 }); }
  [51.0, 52.8, 54.6, 56.4].forEach((y) => bx(87.6, y - 0.03, 89.85, y + 0.03, 0, 2.4, "#7fa3c8"));
  [[51.0, 51.5, 52.3], [52.8, 53.3, 54.1], [54.6, 55.1, 55.9]].forEach(([s, d1, d2]) => {
    bx(87.57, s, 87.63, d1, 0, 2.4, "#7fa3c8"); bx(87.57, d2, 87.63, s + 1.8, 0, 2.4, "#7fa3c8"); bx(87.57, d1, 87.63, d2, 2.0, 2.4, "#7fa3c8");
    door(87.58, d1, 87.62, d2, 0, 2.0, "#6d93ba", "a", "e", 9);
    bx(89.2, s + 0.6, 89.8, s + 1.2, 0, 0.45, "#f4f4f4");
  });
  sign("RESTROOMS", 81.8, 52.2, 2.85, -Math.PI / 2, 2.6, { bg: "#30353d", two: false });
  // Manager's office on top of the restrooms
  const OFF = { g: "upper" };
  bx(81.85, 50.0, 82.15, 59.85, 4.0, 5.0, C.white, OFF); bx(81.85, 50.0, 82.15, 59.85, 6.2, 6.9, C.white, OFF);
  bx(81.85, 50.0, 82.15, 51.0, 5.0, 6.2, C.white, OFF); bx(81.85, 59.0, 82.15, 59.85, 5.0, 6.2, C.white, OFF);
  bx(81.95, 51.0, 82.05, 59.0, 5.0, 6.2, "#bfe6ff", { k: "glass", g: "upper" });
  wallX(82, 88.6, 50.07, 4.0, 6.9, C.white, [], OFF); bx(89.6, 49.92, 90, 50.22, 4.0, 6.9, C.white, OFF); bx(88.6, 49.92, 89.6, 50.22, 6.3, 6.9, C.white, OFF);
  bx(81.85, 49.92, 90, 60.05, 6.9, 7.05, "#9aa0a8", { g: "lid" });
  door(88.6, 50.04, 89.6, 50.1, 4.0, 2.3, "#8d949e", "b", "s", 8);
  bx(87.8, 53.0, 89.6, 55.0, 4.74, 4.8, "#8a6a4a", OFF); bx(87.8, 53.0, 87.85, 55.0, 4.0, 4.74, "#7a5c3e", OFF);
  bx(87.8, 53.0, 89.6, 53.05, 4.0, 4.74, "#7a5c3e", OFF); bx(89.5, 54.9, 89.6, 55.0, 4.0, 4.74, "#7a5c3e", OFF);
  bx(88.4, 53.6, 88.5, 54.6, 4.8, 5.3, "#1a1d24", OFF); bx(88.38, 53.65, 88.4, 54.55, 4.85, 5.25, "#4fa3ff", { k: "glow", ns: 1, see: 1, g: "upper" });
  bx(85.8, 55.2, 86.5, 55.9, 4.0, 4.5, "#2f3766", OFF); bx(84.0, 59.0, 87.5, 59.85, 4.0, 5.6, "#9aa0a8", OFF); bx(82.4, 50.4, 84.2, 51.4, 4.0, 5.4, "#6f7781", OFF);

  // ---------------- GROCERY: 8 tall rack runs ----------------
  for (let i = 0; i < 8; i++) {
    const x = 5 + i * 5;
    rack(x, 24, x + 1.2, 34, x === 25 ? { over: false } : {});
    rack(x, 37, x + 1.2, 46);
  }
  // top-of-rack hide: pallets packed tight on both ends of the gap, low cases on the aisle-5 side
  [[24.1, 25.25], [25.3, 26.45], [26.5, 27.6], [29.2, 30.35], [30.4, 31.55], [31.6, 32.75], [32.8, 33.9]].forEach(([a, b2]) => bx(25.05, a, 26.3, b2, 5.85, 7.25, pick(C.wrap)));
  bx(25.0, 27.6, 25.2, 29.2, 5.85, 6.95, pick(C.card));
  // rolling stair ladder parked in aisle 6, top platform at the gap, solid side panel
  stairs(26.3, 29.2, 27.3, 34.0, 0, 5.85, 10, "n", "#e8a92a", true); for (let y = 29.4; y < 34; y += 0.96) bx(26.3, y, 26.36, y + 0.06, 0, 5.85 - (y - 29.2) * 1.2, "#e8a92a", { ns: 1, see: 1 });
  bx(26.25, 27.6, 27.3, 29.2, 5.77, 5.85, "#e8a92a");
  bx(27.22, 27.6, 27.3, 34.0, 5.85, 7.3, "#e8a92a", { ns: 1 }); bx(26.25, 27.52, 27.3, 27.6, 5.85, 7.3, "#e8a92a", { ns: 1 });
  sol(27.22, 27.6, 27.4, 29.2, 5.85, 7.3); sol(26.25, 27.5, 27.3, 27.6, 5.85, 7.3); bx(26.2, 27.45, 27.3, 27.6, 5.45, 5.85, "#e8a92a", { ns: 1 });
  for (let y = 29.4; y < 34; y += 0.96) bx(27.22, y, 27.3, y + 0.06, 0, 5.85, "#e8a92a", { ns: 1, see: 1 });
  // glass-door freezers on the left wall (aisle 1)
  bx(0, 22, 1.0, 46, 2.3, 2.6, "#1d6fb8", { ns: 1 }); // (the freezers themselves are built in round 11, further down)
  // hanging aisle numbers (both ends)
  const aisleX = [3.0, 8.1, 13.1, 18.1, 23.1, 28.1, 33.1, 38.1, 63.1, 68.1, 73.1, 77.9];
  aisleX.forEach((x, i) => { [23.0, 46.8].forEach((y) => { const s = sign(String(i + 1), x, y, 7.0, 0, 1.6, { bg: "#c8202c" }); s.scale.y = 3.2; }); });

  // ---------------- MAIN AISLE + CENTRE COURT ----------------
  // Seasonal and patio (x 45-60, y 24-34)
  // garden shed: 3 x 3 m, door on the front, gable-ish roof
  bx(45, 25, 48, 25.12, 0, 2.4, "#8a6a4a"); bx(45, 25, 45.12, 28, 0, 2.4, "#8a6a4a"); bx(47.88, 25, 48, 28, 0, 2.4, "#8a6a4a");
  bx(45, 27.88, 46.0, 28, 0, 2.4, "#8a6a4a"); bx(47.0, 27.88, 48, 28, 0, 2.4, "#8a6a4a"); bx(46.0, 27.88, 47.0, 28, 2.0, 2.4, "#8a6a4a");
  bx(44.85, 24.85, 48.15, 28.15, 2.4, 2.55, "#5b3d2a", { g: "lid" });
  const shedRoof = new T.Mesh(new T.ConeGeometry(2.45, 0.8, 4, 1), lam("#5b3d2a")); shedRoof.rotation.y = Math.PI / 4; shedRoof.position.set(WX(46.5), 2.95, WZ(26.5)); G.lid.add(shedRoof);
  door(46.0, 27.91, 47.0, 27.97, 0, 2.0, "#a47648", "a", "n", 4);
  // play fort: enclosed lower level with a low kids' door, inside steps, hatch, clubhouse on top
  const FW = "#c99a5c", FW2 = "#3d9a5b";
  bx(50, 25, 54, 25.12, 0, 1.5, FW); bx(50, 28.88, 54, 29, 0, 1.5, FW); bx(53.88, 25, 54, 29, 0, 1.5, FW);
  bx(49.88, 25, 50, 26.2, 0, 1.5, FW); bx(49.88, 27.2, 50, 29, 0, 1.5, FW); bx(49.88, 26.2, 50, 27.2, 1.15, 1.5, FW);
  stairs(52.9, 27.1, 53.88, 28.88, 0, 1.5, 3, "n", "#e8a92a");
  bx(50, 25, 52.9, 29, 1.38, 1.5, "#a47648"); bx(52.9, 25, 54, 27.1, 1.38, 1.5, "#a47648");
  bx(50, 25, 54, 25.12, 1.5, 2.9, FW2); bx(50, 28.88, 54, 29, 1.5, 2.9, FW2); bx(49.88, 25, 50, 29, 1.5, 2.9, FW2); bx(53.88, 25, 54, 29, 1.5, 2.9, FW2);
  bx(50.6, 28.86, 51.6, 28.88, 2.2, 2.7, "#f2c14e", { ns: 1, see: 1 }); bx(52.4, 28.86, 53.4, 28.88, 2.2, 2.7, "#f2c14e", { ns: 1, see: 1 }); // painted windows
  bx(49.8, 24.9, 54.1, 29.1, 2.9, 3.0, "#c8202c", { g: "lid" });
  const fortRoof = new T.Mesh(new T.ConeGeometry(3.1, 1.1, 4, 1), lam("#c8202c")); fortRoof.rotation.y = Math.PI / 4; fortRoof.position.set(WX(52), 3.55, WZ(27)); G.lid.add(fortRoof);
  // hot tubs: shell, inside seat, step, and a cover that lifts
  [[45, "#5b6b7a"], [49, "#6b5a4a"]].forEach(([x, c], i) => {
    const x2 = x + 2.5;
    bx(x, 30.5, x2, 30.65, 0, 0.95, c, { st: 1 }); bx(x, 32.85, x2, 33, 0, 0.95, c, { st: 1 }); bx(x, 30.5, x + 0.15, 33, 0, 0.95, c, { st: 1 }); bx(x2 - 0.15, 30.5, x2, 33, 0, 0.95, c, { st: 1 });
    bx(x + 0.15, 30.65, x2 - 0.15, 32.85, 0, 0.3, "#2f8fb8");
    bx(x + 0.6, 33, x2 - 0.6, 33.55, 0, 0.45, c);
    lid(x, 30.5, x2, 33, 0.95, "#3a4048", i === 0 ? 6 : 0);
  });
  // ---------------- PLAYGROUND (x 55.5-64, y 24-34.6): everything here can be climbed, crawled or slid down ----------------
  bx(55.5, 24, 64.4, 34.6, 0, 0.02, "#2b5fa8", { ns: 1, see: 1 }); // soft rubber mat
  bx(55.5, 24, 64.4, 24.1, 0, 0.12, "#f2c14e", { ns: 1, see: 1 }); bx(55.5, 34.5, 64.4, 34.6, 0, 0.12, "#f2c14e", { ns: 1, see: 1 });
  bx(64.3, 24, 64.4, 34.6, 0, 0.12, "#f2c14e", { ns: 1, see: 1 });
  const PB = "#1fa8e6", PG = "#3d9a5b", PY = "#f2c14e", PR = "#d94f4f", PW = "#c99a5c", ROPE = "#d8c9a0";
  const post = (x, y, t, c) => bx(x - 0.07, y - 0.07, x + 0.07, y + 0.07, 0, t, c || PY);
  const mesh = (geo, c, x, y, z, o) => { const m = new T.Mesh(geo, o && o.basic ? new T.MeshBasicMaterial({ color: c, wireframe: !!o.wire }) : (o && o.two ? new T.MeshLambertMaterial({ color: c, side: T.DoubleSide }) : lam(c))); m.position.set(WX(x), z, WZ(y)); G.main.add(m); return m; };
  // a ramp you go down or up: small steps underfoot, a smooth tilted board on top, rising toward y1 (north)
  const SLIDES = window.WH_SLIDES = [];
  function ramp(x1, y1, x2, y2, z1, n, col, o) {
    o = o || {};
    for (let i = 0; i < n; i++) {
      const a = y1 + (y2 - y1) * i / n, b = y1 + (y2 - y1) * (i + 1) / n, h = Math.max(0.03, z1 * (1 - (i + 0.5) / n));
      sol(x1, a, x2, b, 0, h, 1);
      if (o.walls) { sol(x1 - 0.1, a, x1, b, 0, h + (o.roof ? 1.1 : 0.4)); sol(x2, a, x2 + 0.1, b, 0, h + (o.roof ? 1.1 : 0.4)); }
      if (o.roof) sol(x1 - 0.1, a, x2 + 0.1, b, h + 1.0, h + 1.1);
    }
    const L = Math.hypot(y2 - y1, z1), th = Math.atan2(z1, y2 - y1);
    if (!o.noBoard) { const m = mesh(new T.BoxGeometry(x2 - x1, 0.06, L), col, (x1 + x2) / 2, (y1 + y2) / 2, z1 / 2 + 0.03); m.rotation.x = th; }
    if (o.lips) [x1 - 0.05, x2 + 0.05].forEach((sx) => { const m = mesh(new T.BoxGeometry(0.08, 0.32, L), col, sx, (y1 + y2) / 2, z1 / 2 + 0.17); m.rotation.x = th; });
    if (o.slide) SLIDES.push({ x1, y1, x2, y2 });
    return th;
  }

  // Tower B: two decks (1.5 m and 3 m), canopy on top
  [[56, 24.5], [59, 24.5], [56, 27.5], [59, 27.5], [56, 26], [59, 26]].forEach(([x, y]) => post(x, y, 4.75));
  bx(56, 24.5, 59, 27.5, 1.38, 1.5, PW); // deck 1 (crawl underneath)
  bx(56, 24.5, 59, 26, 2.88, 3.0, PW);   // deck 2
  bx(56, 24.5, 59, 24.6, 1.5, 2.4, PG); bx(56, 24.5, 56.1, 27.5, 1.5, 2.4, PG);
  bx(56.9, 27.4, 57, 27.5, 1.5, 2.4, PG); bx(58, 27.4, 59, 27.5, 1.5, 2.4, PG);
  bx(58.9, 24.5, 59, 25, 1.5, 2.4, PG); bx(58.9, 26, 59, 27.5, 1.5, 2.4, PG);
  bx(56, 24.5, 59, 24.6, 3.0, 3.9, PR); bx(56, 24.5, 56.1, 26, 3.0, 3.9, PR); bx(58.9, 24.5, 59, 26, 3.0, 3.9, PR); bx(56.1, 25.9, 58, 26, 3.0, 3.9, PR);
  bx(56.4, 24.45, 58.6, 24.5, 1.7, 2.2, PY, { ns: 1, see: 1 }); // steering-wheel panel
  mesh(new T.TorusGeometry(0.28, 0.05, 6, 16), PR, 57.5, 24.42, 1.95);
  bx(55.9, 24.4, 59.1, 26.1, 4.75, 4.85, PB, { g: "lid" });
  const cb = mesh(new T.ConeGeometry(2.3, 1.0, 4, 1), PB, 57.5, 25.25, 5.35); cb.rotation.y = Math.PI / 4; G.main.remove(cb); G.lid.add(cb);
  stairs(57, 27.5, 58, 29.3, 0, 1.5, 5, "n", PY, true);                   // entry ladder
  [57, 57.94].forEach((x) => bx(x, 27.5, x + 0.06, 29.3, 0, 0.05, PY, { ns: 1, see: 1 }));
  stairs(58.05, 26.0, 58.9, 27.4, 1.5, 3.0, 5, "n", PB, true);           // inside ladder to the top deck
  // big open slide from deck 1, down to the south
  ramp(56.17, 27.5, 56.9, 32.3, 1.5, 15, PY, { lips: 1, slide: 1 });
  [56.1, 56.9].forEach((x) => sol(x - (x < 56.5 ? 0.1 : 0), 27.5, x + (x < 56.5 ? 0 : 0.1), 29.5, 0, 1.5));
  post(56.5, 30.6, 0.75, "#8a9099");
  // rope bridge between the towers
  bx(59, 25, 61.5, 26, 1.42, 1.5, "#a47648");
  for (let x = 59.15; x < 61.4; x += 0.3) bx(x, 25, x + 0.04, 26, 1.5, 1.51, "#6b4a2e", { ns: 1, see: 1 });
  [24.92, 26.0].forEach((y) => {
    bx(59, y, 61.5, y + 0.08, 2.35, 2.42, ROPE, { ns: 1, see: 1 }); bx(59, y, 61.5, y + 0.08, 1.85, 1.9, ROPE, { ns: 1, see: 1 });
    for (let x = 59.2; x < 61.4; x += 0.35) bx(x, y + 0.02, x + 0.03, y + 0.06, 1.42, 2.35, ROPE, { ns: 1, see: 1 });
    sol(59, y, 61.5, y + 0.08, 1.5, 2.42);
  });
  // Tower C: one deck, climbing wall up, tube slide down
  [[61.5, 24.5], [63.8, 24.5], [61.5, 27.5], [63.8, 27.5]].forEach(([x, y]) => post(x, y, 3.25, PB));
  bx(61.5, 24.5, 63.8, 27.5, 1.38, 1.5, PW);
  bx(61.5, 24.5, 63.8, 24.6, 1.5, 2.4, PY); bx(63.7, 24.5, 63.8, 27.5, 1.5, 2.4, PY);
  bx(61.5, 24.5, 61.6, 25, 1.5, 2.4, PY); bx(61.5, 26, 61.6, 27.5, 1.5, 2.4, PY);
  bx(62.5, 27.4, 62.7, 27.5, 1.5, 2.4, PY); bx(63.6, 27.4, 63.8, 27.5, 1.5, 2.4, PY);
  bx(61.4, 24.4, 63.9, 27.6, 3.25, 3.35, PG, { g: "lid" });
  const cc = mesh(new T.ConeGeometry(1.9, 0.9, 4, 1), PG, 62.65, 26, 3.8); cc.rotation.y = Math.PI / 4; G.main.remove(cc); G.lid.add(cc);
  // climbing wall with coloured holds
  const thw = ramp(61.6, 27.5, 62.5, 29.3, 1.5, 6, "#9aa7b5", {});
  for (let i = 0; i < 14; i++) { const u = (i * 0.618 + 0.1) % 1, v = (i * 0.377 + 0.2) % 1; const h = mesh(new T.SphereGeometry(0.07, 6, 4), [PR, PY, PG, PB, "#a55be0"][i % 5], 61.6 + v * 0.8, 29.3 - u * 1.8, 1.5 * u + 0.08); }
  // tube slide: you have to crouch to go in, then it carries you down and out the bottom
  ramp(62.75, 27.5, 63.55, 33.5, 1.5, 18, "#e07b39", { walls: 1, roof: 1, slide: 1, noBoard: 1 });
  { const g = new T.Group(), L = Math.hypot(6, 1.5), tube = new T.Mesh(new T.CylinderGeometry(0.5, 0.5, L, 16, 1, true), new T.MeshLambertMaterial({ color: 0xe07b39, side: T.DoubleSide }));
    tube.rotation.x = Math.PI / 2; g.add(tube); g.position.set(WX(63.15), 0.75 + 0.45, WZ(30.5)); g.rotation.x = Math.atan2(1.5, 6); G.main.add(g);
    [30.5, 32.6].forEach((y) => post(63.15, y + 0.3, Math.max(0.2, 1.5 * (33.5 - y - 0.3) / 6), "#8a9099")); }
  // crawl tunnel on the ground
  bx(58, 30.3, 58.1, 33.0, 0, 0.9, PR); bx(58.9, 30.3, 59, 33.0, 0, 0.9, PR); bx(58, 30.3, 59, 33.0, 0.9, 1.0, PR);
  [30.3, 32.9].forEach((y) => { const r = mesh(new T.TorusGeometry(0.48, 0.06, 6, 14, Math.PI), PY, 58.5, y + 0.05, 0.4); });
  // rope-net climbing pyramid
  sol(59.7, 30, 62, 32.3, 0, 0.5); sol(60.1, 30.4, 61.6, 31.9, 0, 1.0); sol(60.5, 30.8, 61.2, 31.5, 0, 1.5);
  { const n = mesh(new T.ConeGeometry(1.62, 2.1, 4, 6), ROPE, 60.85, 31.15, 1.05, { basic: 1, wire: 1 }); n.rotation.y = Math.PI / 4;
    mesh(new T.BoxGeometry(0.7, 0.06, 0.7), PB, 60.85, 31.15, 1.5); mesh(new T.CylinderGeometry(0.04, 0.04, 2.3, 6), "#8a9099", 60.85, 31.15, 1.15);
    [[59.7, 30], [62, 30], [59.7, 32.3], [62, 32.3]].forEach(([x, y]) => bx(x - 0.05, y - 0.05, x + 0.05, y + 0.05, 0, 0.12, "#8a9099", { ns: 1, see: 1 })); }
  // swing set
  [55.65, 58.45].forEach((x) => { bx(x, 33.72, x + 0.16, 33.88, 0, 2.5, PB); bx(x, 33.2, x + 0.16, 34.4, 0, 0.08, PB, { ns: 1, see: 1 }); });
  bx(55.65, 33.72, 58.61, 33.88, 2.4, 2.52, PB, { ns: 1 });
  const SWINGS = [];
  [56.3, 57.4].forEach((x, i) => { const pv = new T.Group(); pv.position.set(WX(x + 0.3), 2.46, WZ(33.8)); G.main.add(pv);
    const seat = new T.Mesh(new T.BoxGeometry(0.6, 0.05, 0.3), lam("#30353d")); seat.position.y = -1.985; pv.add(seat);
    [-0.28, 0.28].forEach((dx) => { const ch = new T.Mesh(new T.BoxGeometry(0.03, 1.95, 0.03), lam("#9aa0a8")); ch.position.set(dx, -1.0, 0); pv.add(ch); });
    SWINGS.push({ pv, ph: i * 1.9 }); });
  // benches for the grown-ups and the playground sign
  [[59.2, 33.95], [60.9, 33.95]].forEach(([x, y]) => { bx(x, y, x + 1.6, y + 0.4, 0.4, 0.46, "#5b3d2a", { ns: 1 }); sol(x, y, x + 1.6, y + 0.4, 0, 0.46); [x + 0.1, x + 1.4].forEach((l) => bx(l, y + 0.1, l + 0.1, y + 0.3, 0, 0.4, "#30353d", { ns: 1, see: 1 })); });
  sign("PLAYGROUND · TRY IT OUT!", 60, 29.6, 6.6, 0, 5.0, { bg: PB });
  sign("$1,299", 56.9, 28.2, 1.35, 0, 0.7, { bg: "#ffffff", fg: "#c8202c", two: false });
  // patio sets moved out front of the playground
  [[62.3, 38.5, "#c8202c"], [62.3, 43, "#1d6fb8"]].forEach(([x, y, c]) => {
    bx(x - 0.6, y - 0.6, x + 0.6, y + 0.6, 0.7, 0.76, "#30353d", { ns: 1 }); bx(x - 0.05, y - 0.05, x + 0.05, y + 0.05, 0, 2.2, "#30353d");
    sol(x - 0.6, y - 0.6, x + 0.6, y + 0.6, 0, 0.76);
    const u = new T.Mesh(new T.ConeGeometry(1.4, 0.5, 10), lam(c)); u.position.set(WX(x), 2.3, WZ(y)); G.main.add(u);
  });
  sign("SEASONAL · PATIO", 52.5, 29.5, 7.2, 0, 5.2, { bg: "#3d9a5b" });
  // Drink-case fort (x 45-49.8, y 35-39.8): bent gap on the west side, hollow pocket inside, cases overhead
  const dc = ["#cfe0f2", "#b8302c", "#3d8a55", "#b8895a", "#cfe0f2", "#2f5f9f"];
  const caseBlock = (a, b, c, d) => {
    for (let x = a; x < c - 0.01; x += 1.2) for (let y = b; y < d - 0.01; y += 1.0) {
      const x2 = Math.min(c, x + 1.2), y2 = Math.min(d, y + 1.0);
      bx(x, y, x2, y2, 0, 0.13, "#a9855c"); bx(x, y, x2, y2, 0.13, 1.6, pick(dc));
      for (let z = 0.45; z < 1.6; z += 0.36) bx(x - 0.01, y - 0.01, x2 + 0.01, y2 + 0.01, z, z + 0.02, "#6b6f76", { ns: 1, see: 1 });
    }
  };
  caseBlock(45, 35, 49.8, 35.6); caseBlock(45, 35.6, 46.6, 37); caseBlock(45, 37.8, 46.6, 39.8); caseBlock(46.6, 37.8, 49.8, 39.8); caseBlock(48.6, 35.6, 49.8, 37.8);
  for (let x = 45; x < 49.79; x += 1.2) for (let y = 35; y < 39.79; y += 1.0) { bx(x, y, Math.min(49.8, x + 1.2), Math.min(39.8, y + 1.0), 1.6, 1.73, "#a9855c", { g: "lid" }); bx(x, y, Math.min(49.8, x + 1.2), Math.min(39.8, y + 1.0), 1.73, 2.6, pick(dc), { g: "lid" }); }
  // pallet blocks
  [[51, 35.2, 2.4, 2.4, "#2f6db5"], [54.2, 35.2, 2.4, 2.4, "#f4f4f4"], [57.4, 35.2, 2.4, 2.4, "#e07b39"]].forEach(([x, y, w, d, c]) => {
    bx(x, y, x + w, y + d, 0, 0.13, "#a9855c"); bx(x + 0.05, y + 0.05, x + w - 0.05, y + d - 0.05, 0.13, 1.9, c);
  });
  // clothing and book tables
  for (let i = 0; i < 4; i++) for (let j = 0; j < 2; j++) {
    const x = 45.5 + i * 3.6, y = 40.6 + j * 1.9;
    bx(x, y, x + 2.6, y + 1.2, 0.72, 0.8, "#8a6a4a", { ns: 1 }); bx(x + 0.1, y + 0.1, x + 0.2, y + 1.1, 0, 0.72, "#6a4e34"); bx(x + 2.4, y + 0.1, x + 2.5, y + 1.1, 0, 0.72, "#6a4e34");
    sol(x, y, x + 2.6, y + 1.2, 0, 0.8);
    for (let k = 0; k < 4; k++) bx(x + 0.15 + k * 0.6, y + 0.2, x + 0.6 + k * 0.6, y + 1.0, 0.8, 0.95 + rnd() * 0.2, pick(i === 3 ? ["#f4f4f4", "#2f6db5", "#c8202c", "#f2c14e"] : ["#2f3766", "#556b8a", "#8a2f3a", "#3d5a3a", "#c9c2b0"]), { ns: 1 });
  }
  sign("CLOTHING · BOOKS", 51, 42.5, 7.2, 0, 5, { bg: "#7b4fb5" });

  // ---------------- HOUSEHOLD racks (x 65-76) ----------------
  [65, 70, 75].forEach((x) => { rack(x, 26, x + 1.2, 35); rack(x, 37, x + 1.2, 46); });
  sign("HOUSEHOLD · PAPER · PET", 70.6, 30.5, 7.6, 0, 6, { bg: "#1d6fb8" });
  sign("GROCERY", 22.6, 30.5, 7.6, 0, 5, { bg: "#c8202c" });

  // ---------------- FRONT OF STORE ----------------
  // electronics: two double-sided TV walls + a caged section
  [49, 52.5].forEach((y) => {
    bx(51, y, 61, y + 0.4, 0, 2.6, "#1a1d24");
    for (let x = 51.2; x < 60.8; x += 1.6) [[0.9, 1.6], [1.75, 2.45]].forEach(([a, b]) => {
      const c = pick(["#4fa3ff", "#ff9a3c", "#5bd18b", "#a55be0", "#3fe0e8", "#ffd25a"]);
      bx(x, y - 0.02, x + 1.4, y, a, b, c, { k: "glow", ns: 1, see: 1 }); bx(x, y + 0.4, x + 1.4, y + 0.42, a, b, c, { k: "glow", ns: 1, see: 1 });
    });
  });
  bx(58, 53.6, 62, 53.65, 0, 2.6, "#9aa0a8", { k: "cur" }); bx(58, 53.6, 58.05, 56, 0, 2.6, "#9aa0a8", { k: "cur" }); bx(61.95, 53.6, 62, 56, 0, 2.6, "#9aa0a8", { k: "cur" }); bx(58, 55.95, 60, 56, 0, 2.6, "#9aa0a8", { k: "cur" });
  bx(58.3, 54.8, 61.7, 55.4, 0, 1.8, "#5b616b");
  bx(51.5, 54.3, 56.5, 55.3, 0, 1.0, "#30353d");
  sign("ELECTRONICS", 56, 51, 7.0, 0, 4.6, { bg: "#30353d" });
  // jewelry case
  bx(44, 47.2, 49, 48.6, 0, 1.0, "#e9ecef"); bx(44.1, 47.3, 48.9, 48.5, 1.0, 1.05, "#fff1c4", { k: "glow", ns: 1, see: 1 });
  // checkout lanes
  for (let i = 0; i < 8; i++) {
    const x = 14.6 + i * 3.75;
    bx(x, 50, x + 0.9, 54.5, 0, 0.9, "#5b616b"); bx(x + 0.05, 50.05, x + 0.85, 53, 0.9, 0.93, C.black, { ns: 1, see: 1 });
    bx(x + 0.1, 53.4, x + 0.8, 54.1, 0.9, 1.3, "#2f3766", { ns: 1 });
    bx(x + 0.35, 49.7, x + 0.55, 49.9, 0, 2.7, "#9aa0a8");
    const s = sign(String(i + 1), x + 0.45, 49.8, 2.95, 0, 0.6, { bg: "#3d9a5b" }); s.scale.y = 2;
  }
  sign("CHECKOUT", 29.5, 52, 6.8, 0, 4.4, { bg: "#3d9a5b" });
  // food court
  bx(1, 47.2, 11, 48.4, 0, 1.1, "#c8202c"); bx(0.2, 46.3, 11.5, 47.0, 0, 2.0, C.steel); bx(1, 46.24, 11, 46.3, 1.9, 3.5, "#1a1d24", { ns: 1, see: 1 });
  for (let k = 0; k < 4; k++) bx(1.3 + k * 2.4, 46.31, 3.4 + k * 2.4, 46.33, 2.5, 3.4, pick(["#f2c14e", "#ff9a3c", "#ffd25a"]), { k: "glow", ns: 1, see: 1 });
  for (let i = 0; i < 3; i++) for (let j = 0; j < 3; j++) {
    const x = 1.5 + i * 3.6, y = 50.5 + j * 3;
    bx(x, y, x + 2.0, y + 0.8, 0.7, 0.76, "#c8202c", { ns: 1 }); bx(x, y - 0.55, x + 2.0, y - 0.2, 0.4, 0.46, "#c8202c", { ns: 1 }); bx(x, y + 1.0, x + 2.0, y + 1.35, 0.4, 0.46, "#c8202c", { ns: 1 });
    sol(x, y - 0.55, x + 2.0, y + 1.35, 0, 0.76);
    [x + 0.15, x + 1.75].forEach((lx) => { bx(lx, y - 0.5, lx + 0.1, y + 1.3, 0.3, 0.38, "#5b616b", { ns: 1, see: 1 }); bx(lx, y - 0.45, lx + 0.1, y - 0.3, 0, 0.4, "#5b616b", { ns: 1, see: 1 }); bx(lx, y + 1.1, lx + 0.1, y + 1.25, 0, 0.4, "#5b616b", { ns: 1, see: 1 }); bx(lx, y + 0.35, lx + 0.1, y + 0.45, 0, 0.7, "#5b616b", { ns: 1, see: 1 }); });
  }
  sign("FOOD COURT", 6, 49, 6.6, 0, 4, { bg: "#c8202c" });
  // exit receipt podium, greeter podium, carts, membership desk
  bx(9.6, 57.4, 10.2, 58, 0, 1.15, "#30353d"); bx(66.3, 57.6, 66.9, 58.2, 0, 1.15, "#30353d");
  for (let r = 0; r < 3; r++) bx(71 + r * 2.7, 58.5, 73.3 + r * 2.7, 59.7, 0, 1.0, "#9aa0a8", { k: "cur" });
  bx(72, 55.5, 79, 57, 0, 1.1, "#e9ecef"); bx(72, 55.5, 79, 55.6, 1.1, 1.14, "#2f6db5", { ns: 1 });
  sign("MEMBERSHIP · RETURNS", 75.5, 55.4, 3.0, 0, 3.6, { bg: "#2f6db5" });
  sign("EXIT", 7, 59.9, 3.5, 0, 1.6, { bg: "#c8202c", two: false });
  sign("BIG CRATE WAREHOUSE", 67, 59.75, 5.4, Math.PI, 8.5, { bg: "#c8202c", sub: "Welcome, members", two: false });
  sign("ENTRANCE", 67, 59.9, 3.5, 0, 2, { bg: "#3d9a5b", two: false });

  // =====================================================================
  //  ROUND 7: DETAILS THAT MAKE IT FEEL LIKE A REAL, WORKING STORE
  // =====================================================================
  // a flat label painted on the floor
  function floorText(text, x, y, w, bg, fg, rot) {
    const tex = signTex(text, bg, fg);
    const m = new T.Mesh(new T.PlaneGeometry(w, w / 4), new T.MeshBasicMaterial({ map: tex, transparent: true, opacity: 0.92 }));
    m.rotation.x = -Math.PI / 2; m.rotation.z = rot || 0; m.position.set(WX(x), 0.02, WZ(y)); G.main.add(m); return m;
  }
  function floorRing(x, y, r, col) {
    const m = new T.Mesh(new T.RingGeometry(r - 0.18, r, 40), new T.MeshBasicMaterial({ color: col, transparent: true, opacity: 0.85, side: T.DoubleSide }));
    m.rotation.x = -Math.PI / 2; m.position.set(WX(x), 0.025, WZ(y)); G.main.add(m);
  }
  // steel building columns running through the racks up to the roof
  [10, 20, 30, 40, 70].forEach((x) => [29, 40].forEach((y) => { bx(x + 0.4, y - 0.08, x + 0.8, y + 0.08, 0, 10, "#3c6fb0", { ns: 1, see: 1 }); bx(x + 0.4, y - 0.09, x + 0.8, y + 0.09, 6.0, 6.2, "#c8202c", { ns: 1, see: 1 }); }));
  [[24.6, 49.0], [37.4, 49.0], [62.6, 49.0], [62.6, 22.9], [41.4, 22.9]].forEach(([x, y]) => { bx(x - 0.2, y - 0.2, x + 0.2, y + 0.2, 0, 10, "#3c6fb0"); bx(x - 0.25, y - 0.25, x + 0.25, y + 0.25, 0, 1.0, "#f2c14e", { ns: 1, see: 1 }); bx(x + 0.2, y - 0.1, x + 0.32, y + 0.1, 1.0, 1.5, C.red, { ns: 1, see: 1 }); });
  // round air ducts, sprinkler pipes, skylights, cameras (all up in the roof)
  [18, 52, 74].forEach((x) => {
    const d = new T.Mesh(new T.CylinderGeometry(0.55, 0.55, 58, 16, 1, true), lam("#a6adb6")); d.rotation.x = Math.PI / 2; d.position.set(WX(x), 8.25, WZ(30)); G.ceil.add(d);
    for (let y = 4; y < 59; y += 9) bx(x - 0.45, y - 0.45, x + 0.45, y + 0.45, 7.6, 7.75, "#d9dde2", { g: "ceil", ns: 1, see: 1 });
  });
  for (let y = 6; y < 60; y += 12) bx(0, y - 0.04, 90, y + 0.04, 9.05, 9.13, "#c8202c", { g: "ceil", ns: 1, see: 1 });
  [[22, 30], [52, 30], [22, 44], [52, 44], [72, 36]].forEach(([x, y]) => bx(x - 1.2, y - 1.2, x + 1.2, y + 1.2, 9.98, 10.0, "#eaf6ff", { k: "glow", g: "ceil", ns: 1, see: 1 }));
  [[3, 23], [42.6, 23], [42.6, 47], [78, 23], [78, 47], [12, 49], [60, 57], [14, 1]].forEach(([x, y]) => {
    const c = new T.Mesh(new T.SphereGeometry(0.16, 10, 8, 0, Math.PI * 2, 0, Math.PI / 2), lam("#1a1d24")); c.rotation.x = Math.PI; c.position.set(WX(x), 8.7, WZ(y)); G.ceil.add(c);
  });
  // price tags along the bottom beam of every grocery and household rack
  const tagRack = (x, y1, y2) => { for (let y = y1 + 0.3; y < y2 - 0.4; y += 1.3) { bx(x - 0.06, y, x - 0.025, y + 0.32, 1.86, 1.98, "#ffffff", { ns: 1, see: 1 }); bx(x + 1.225, y, x + 1.26, y + 0.32, 1.86, 1.98, "#ffffff", { ns: 1, see: 1 }); } };
  for (let i = 0; i < 8; i++) { tagRack(5 + i * 5, 24, 34); tagRack(5 + i * 5, 37, 46); }
  [65, 70, 75].forEach((x) => { tagRack(x, 26, 35); tagRack(x, 37, 46); });
  // what's in each aisle, on the rack ends facing the front
  const aisleWhat = ["FROZEN", "SNACKS · CHIPS", "CEREAL · BREAKFAST", "CANNED · PASTA", "BAKING · SPICES", "COFFEE · TEA", "WATER · SODA", "CANDY · NUTS", "PAPER TOWELS", "LAUNDRY · CLEANING", "PET FOOD", "HEALTH · BEAUTY"];
  for (let i = 0; i < 8; i++) sign(aisleWhat[Math.min(7, i + 1)], 5.6 + i * 5, 46.06, 3.0, 0, 1.15, { bg: "#ffffff", fg: "#c8202c", two: false });
  [65, 70, 75].forEach((x, i) => sign(aisleWhat[8 + i], x + 0.6, 46.06, 3.0, 0, 1.15, { bg: "#ffffff", fg: "#1d6fb8", two: false }));
  sign("FROZEN FOODS", 0.05, 34, 3.1, Math.PI / 2, 4.2, { bg: "#1d6fb8", two: false });
  // free sample stations at the aisle ends
  [[18.1, 22.6], [33.1, 22.6], [23.1, 47.7], [68.1, 47.7]].forEach(([x, y]) => {
    bx(x - 0.6, y - 0.3, x + 0.6, y + 0.3, 0, 0.9, "#c8202c"); bx(x - 0.6, y - 0.3, x + 0.6, y + 0.3, 0.9, 0.93, "#f4f4f4", { ns: 1, see: 1 });
    bx(x - 0.35, y - 0.2, x + 0.05, y + 0.2, 0.93, 1.05, "#30353d", { ns: 1, see: 1 }); bx(x + 0.15, y - 0.15, x + 0.5, y + 0.15, 0.93, 0.97, "#f2c14e", { k: "glow", ns: 1, see: 1 });
    const s = sign("FREE SAMPLES", x, y + (y > 30 ? 0.31 : -0.31), 1.25, y > 30 ? 0 : Math.PI, 1.2, { bg: "#f2c14e", fg: "#30353d", two: false });
  });
  // carts left around by shoppers, a flatbed and a pallet jack
  const cart = (x, y, ry, load) => {
    const along = Math.abs(Math.sin(ry)) < 0.5;
    const w = along ? 0.6 : 1.0, d = along ? 1.0 : 0.6;
    bx(x - w / 2, y - d / 2, x + w / 2, y + d / 2, 0.1, 1.0, "#aab1ba", { k: "cur" }); bx(x - w / 2, y - d / 2, x + w / 2, y + d / 2, 0, 0.1, "#30353d", { ns: 1, see: 1 });
    sol(x - w / 2, y - d / 2, x + w / 2, y + d / 2, 0, 1.0); bx(x - w / 2, y - d / 2, x + w / 2, y + d / 2, 0.4, 0.45, "#8a9099", { ns: 1, see: 1 });
    (load || []).forEach((c, k) => 0.34 + k * 0.28 > d - 0.05 ? 0 : bx(x - w / 2 + 0.08, y - d / 2 + 0.1 + k * 0.28, x + w / 2 - 0.08, y - d / 2 + 0.34 + k * 0.28, 0.45, 0.72 + (k % 2) * 0.1, c, { ns: 1, see: 1 }));
  };
  cart(11.4, 28.5, 0, ["#d94f4f", "#f2c14e", "#b8895a"]); cart(33.4, 41.2, 0, ["#3d9a5b", "#f4f4f4"]); cart(60.6, 36.6, 0, ["#2f6db5"]);
  cart(18.6, 57.2, Math.PI / 2, ["#b8895a", "#d94f4f", "#f4f4f4"]); cart(56.3, 46.0, Math.PI / 2, []); cart(3.2, 27.5, 0, ["#cfe0f2", "#cfe0f2"]);
  bx(37.4, 29.6, 38.1, 31.0, 0.3, 0.36, "#5b616b"); [[37.5, 29.7], [37.9, 29.7], [37.5, 30.8], [37.9, 30.8]].forEach(([a, b2]) => bx(a, b2, a + 0.12, b2 + 0.12, 0, 0.3, "#1c1e22", { ns: 1, see: 1 })); bx(37.4, 30.9, 38.1, 31.0, 0.36, 1.2, "#5b616b", { ns: 1 }); sol(37.4, 29.6, 38.1, 31.0, 0, 1.2); bx(37.5, 29.7, 38.0, 30.6, 0.36, 0.9, "#b8895a", { ns: 1 });
  bx(12.8, 40.0, 13.5, 41.3, 0, 0.12, "#e8a92a", { ns: 1, see: 1 }); bx(12.95, 41.3, 13.35, 41.45, 0, 1.15, "#e8a92a", { ns: 1, see: 1 });
  // price placards on the pallet displays
  [[17.2, 18.25, "$3.99"], [24.2, 18.25, "$12.49"], [29.2, 18.25, "$9.99"], [52.2, 37.45, "$6.99"], [55.4, 37.45, "$18.99"], [58.6, 37.45, "$24.99"]].forEach(([x, y, t]) => sign(t, x, y + 1.25, 1.75, 0, 0.9, { bg: "#ffffff", fg: "#c8202c" }));
  [[52.6, 26.4], [46.5, 28.45]].forEach(([x, y], i) => sign(i ? "$1,299" : "$899", x, y, 0.55, 0, 0.8, { bg: "#ffffff", fg: "#30353d", two: false }));
  // checkouts: empty box bins (no bags here), card readers, lane lights
  for (let i = 0; i < 8; i++) {
    const x = 14.6 + i * 3.75;
    bx(x + 1.1, 54.9, x + 2.1, 55.7, 0, 0.9, "#b8895a"); bx(x + 1.15, 54.95, x + 1.6, 55.4, 0.9, 1.2, "#c49a68", { ns: 1, see: 1 }); bx(x + 1.65, 55.1, x + 2.05, 55.6, 0.9, 1.1, "#a87b4f", { ns: 1, see: 1 });
    bx(x + 0.65, 53.6, x + 0.8, 53.8, 0.9, 1.25, "#1a1d24", { ns: 1, see: 1 });
    bx(x + 0.33, 49.68, x + 0.57, 49.92, 2.7, 2.85, i % 3 === 1 ? "#ff5c5c" : "#5bd18b", { k: "glow", ns: 1, see: 1 });
  }
  // food court: drink fountain, condiment stand, bins, the "seekers count here" circle
  bx(9.0, 47.3, 10.6, 47.9, 1.1, 1.8, "#30353d", { ns: 1, see: 1 }); bx(9.1, 47.28, 10.5, 47.3, 1.3, 1.7, "#c8202c", { k: "glow", ns: 1, see: 1 });
  bx(12.0, 49.2, 12.9, 50.0, 0, 1.0, "#9aa0a8"); bx(12.1, 51.8, 12.7, 52.4, 0, 1.0, "#3d8a55"); bx(12.1, 56.8, 12.7, 57.4, 0, 1.0, "#30353d"); bx(12.1, 52.5, 12.7, 53.1, 0, 1.0, "#2f6db5");
  floorRing(6.5, 55.8, 1.4, "#ff5c8a"); floorText("SEEKERS COUNT HERE", 6.5, 57.6, 3.0, "rgba(0,0,0,0)", "#ff5c8a");
  // the store's TVs and menu screen run the game
  const gameBoard = (text, sub, x, y, z, ry, w, col) => sign(text, x, y, z, ry, w, { bg: col || "#0b0d1a", fg: "#3fe0e8", sub, two: false });
  gameBoard("HIDE AND SEEK", "Seekers count down: 45", 6, 46.24, 4.3, 0, 4.2, "#12152A");
  const GBOARDS = [gameBoard("GAMES TONIGHT", "Hide and seek · Prop hunt · Kart race", 56, 52.92, 3.0, 0, 3.4), gameBoard("GAMES TONIGHT", "Hide and seek · Prop hunt · Kart race", 56, 48.98, 3.0, Math.PI, 3.4)];
  floorRing(67, 55.0, 1.6, "#3fe0e8"); floorText("HIDERS START HERE", 67, 53.0, 3.0, "rgba(0,0,0,0)", "#3fe0e8");
  // a few players waiting at the start for the next round
  // exits: fire doors with push bars, glowing EXIT signs
  const fireDoor = (x, y1, y2, side) => {
    bx(x, y1, x + side * 0.06, y2, 0, 2.2, "#8d949e", { ns: 1 }); bx(x + side * 0.06, y1 + 0.1, x + side * 0.1, y2 - 0.1, 1.0, 1.08, "#d9dde2", { ns: 1, see: 1 });
    sign("EXIT", x + side * 0.03, (y1 + y2) / 2, 2.55, side > 0 ? Math.PI / 2 : -Math.PI / 2, 0.9, { bg: "#c8202c", two: false });
  };
  fireDoor(0.0, 20.4, 21.6, 1); fireDoor(0.0, 52.0, 53.2, 1);
  sign("EXIT", 14, 0.25, 3.55, 0, 0.9, { bg: "#c8202c", two: false }); sign("EXIT", 25.2, 10.2, 2.55, 0, 0.7, { bg: "#c8202c", two: false });
  sign("EMERGENCY EXIT ONLY · ALARM WILL SOUND", 0.06, 20.99, 1.7, Math.PI / 2, 1.1, { bg: "#ffffff", fg: "#c8202c", two: false });
  // fire extinguishers on the columns and walls
  [[24.9, 48.8], [62.9, 22.7], [1.12, 47.0], [89.88, 37], [79.7, 26.5], [23.8, 9.7], [55.8, 9.7]].forEach(([x, y]) => { const e = new T.Mesh(new T.CylinderGeometry(0.09, 0.09, 0.5, 10), lam("#c8202c")); e.position.set(WX(x), 1.3, WZ(y)); G.main.add(e); });
  // wet floor sign and a mop bucket by the restrooms
  bx(80.5, 54.9, 80.9, 55.3, 0, 0.6, "#f2c14e", { ns: 1, see: 1 }); bx(80.3, 56.1, 80.8, 56.6, 0, 0.45, "#f2c14e", { ns: 1, see: 1 }); bx(80.52, 56.3, 80.56, 56.34, 0.45, 1.4, "#8a6a4a", { ns: 1, see: 1 });
  sign("CAUTION · WET FLOOR", 80.7, 54.88, 0.45, 0, 0.5, { bg: "#f2c14e", fg: "#1a1d24" });
  // safety lines and floor paint in the back rooms
  bx(12.5, 1.1, 15.5, 1.2, 0.012, 0.02, "#f2c14e", { ns: 1, see: 1 }); bx(0.5, 4.2, 23.5, 4.28, 0.012, 0.02, "#f2c14e", { ns: 1, see: 1 });
  for (let x = 10.9; x < 13.6; x += 0.5) bx(x, 8.6, x + 0.25, 9.6, 0.012, 0.02, "#f2c14e", { ns: 1, see: 1 });
  bx(80.2, 8.3, 89.8, 8.38, 0.012, 0.02, "#f2c14e", { ns: 1, see: 1 }); bx(84.0, 9.5, 84.08, 22.5, 0.012, 0.02, "#f2c14e", { ns: 1, see: 1 });
  // staff touches: break room notice board, bakery trays, meat room labels, receiving paperwork
  bx(62.2, 9.83, 64.6, 9.86, 1.2, 2.1, "#b8895a", { ns: 1, see: 1 }); for (let k = 0; k < 5; k++) bx(62.4 + k * 0.42, 9.82, 62.7 + k * 0.42, 9.83, 1.4 + (k % 2) * 0.3, 1.75 + (k % 2) * 0.3, "#f4f4f4", { ns: 1, see: 1 });
  sign("WASH HANDS", 41.2, 0.06, 2.6, 0, 1.2, { bg: "#1d6fb8", two: false });
  bx(42.3, 4.4, 44.6, 5.2, 1.0, 1.08, "#c98a4b", { ns: 1, see: 1 }); bx(45.0, 4.4, 47.4, 5.2, 0.92, 1.0, "#e8d7b5", { ns: 1, see: 1 });
  bx(22.5, 8.4, 23.3, 9.0, 0, 1.1, "#5b616b"); bx(22.55, 8.45, 23.25, 8.95, 1.1, 1.13, "#f4f4f4", { ns: 1, see: 1 });
  // store hours and the membership scanner by the entrance
  sign("OPEN 10 AM to 8:30 PM", 71.2, 59.95, 2.4, Math.PI, 1.8, { bg: "#30353d", two: false });
  bx(64.6, 58.6, 64.9, 58.9, 0, 1.2, "#30353d"); bx(64.55, 58.55, 64.95, 58.95, 1.2, 1.35, "#3fe0e8", { k: "glow", ns: 1, see: 1 });

  // ---------------- ROUND 10 DETAILS ----------------
  // cart corral by the entrance, carts parked in two rows
  [57.0, 58.95].forEach((y) => { for (let x = 58.8; x < 63.0; x += 1.1) cart(x, y, Math.PI / 2, []); });
  [56.45, 58.0].forEach((y) => { bx(58.15, y, 63.4, y + 0.06, 0.9, 0.96, "#2f6db5", { ns: 1, see: 1 }); [58.15, 60.75, 63.34].forEach((x) => bx(x, y, x + 0.06, y + 0.06, 0, 0.9, "#2f6db5", { ns: 1, see: 1 })); });
  sign("CART RETURN", 60.8, 56.4, 1.35, 0, 1.6, { bg: "#2f6db5", two: false });
  // basket stack and a welcome mat at the doors
  for (let i = 0; i < 6; i++) bx(65.2, 58.9, 65.8, 59.5, i * 0.14, i * 0.14 + 0.12, i % 2 ? "#b01e28" : "#c8202c", { ns: i ? 1 : 0, see: 1 });
  bx(66.2, 58.3, 69.8, 59.8, 0, 0.015, "#2c3038", { ns: 1, see: 1 });
  // garden centre bench with potted plants next to the shed
  bx(42.4, 28.4, 44.3, 33.2, 0.7, 0.78, "#8a6a4a"); sol(42.4, 28.4, 44.3, 33.2, 0, 0.78);
  [[42.5, 28.5], [44.1, 28.5], [42.5, 33.0], [44.1, 33.0], [42.5, 30.8], [44.1, 30.8]].forEach(([x, y]) => bx(x - 0.05, y - 0.05, x + 0.05, y + 0.05, 0, 0.7, "#5b3d2a", { ns: 1, see: 1 }));
  bx(42.45, 28.45, 44.25, 33.15, 0.2, 0.25, "#8a6a4a", { ns: 1, see: 1 });
  { const pot = new T.CylinderGeometry(0.16, 0.12, 0.26, 12), leaf = new T.SphereGeometry(0.24, 10, 8), bloomG = new T.SphereGeometry(0.07, 6, 5);
    const pm = lam("#b5653a"), lm = lam("#3f8f4a"), lm2 = lam("#5aa85a");
    for (let i = 0; i < 6; i++) for (let j = 0; j < 2; j++) {
      const x = 42.85 + j * 0.95, y = 28.9 + i * 0.78;
      const p1 = new T.Mesh(pot, pm); p1.position.set(WX(x), 0.78 + 0.13, WZ(y)); G.main.add(p1);
      const l1 = new T.Mesh(leaf, (i + j) % 2 ? lm : lm2); l1.position.set(WX(x), 0.78 + 0.26 + 0.17, WZ(y)); l1.scale.set(1, 0.8, 1); G.main.add(l1);
      if ((i + j) % 3 !== 0) for (let k = 0; k < 4; k++) { const f = new T.Mesh(bloomG, lam(["#e84b6a", "#f2c14e", "#f4f4f4", "#a55be0"][(i + k) % 4])); f.position.set(WX(x + Math.cos(k * 1.6) * 0.16), 1.2 + (k % 2) * 0.05, WZ(y + Math.sin(k * 1.6) * 0.16)); G.main.add(f); }
    }
  }
  sign("GARDEN CENTRE", 43.35, 33.25, 1.15, 0, 1.6, { bg: "#3d9a5b", two: false });
  // bottled water: caps on top of the white case stack
  { const capG = new T.CylinderGeometry(0.03, 0.03, 0.03, 8), caps = []; for (let x = 54.32; x < 56.5; x += 0.09) for (let y = 35.32; y < 37.5; y += 0.09) caps.push([x, y]);
    const im = new T.InstancedMesh(capG, lam("#2f7fd6"), caps.length), dm = new T.Object3D();
    caps.forEach(([x, y], i) => { dm.position.set(WX(x), 1.915, WZ(y)); dm.updateMatrix(); im.setMatrixAt(i, dm.matrix); }); G.main.add(im); }
  // big posters on the back wall above the meat and bakery windows
  [["PRIME CUTS · CUT FRESH DAILY", 31, "#8e1b20"], ["BAKED FRESH EVERY MORNING", 48, "#b5742e"], ["MEMBERS SAVE MORE", 18, "#1d6fb8"], ["ROTISSERIE CHICKEN $4.99", 39, "#c8202c"]].forEach(([t, x, c]) => sign(t, x, 10.22, 4.6, 0, 6.4, { bg: c, two: false }));
  // hanging banners over the main aisle, on cables from the roof
  [["WAREHOUSE DEALS", 15, "#c8202c"], ["NEW THIS WEEK", 34, "#2f6db5"], ["BULK & SAVE", 72, "#3d9a5b"]].forEach(([t, x, c]) => {
    sign(t, x, 35.6, 7.2, 0, 5.2, { bg: c });
    [x - 2.3, x + 2.3].forEach((cx) => bx(cx - 0.01, 35.59, cx + 0.01, 35.61, 7.85, 9.2, "#30353d", { ns: 1, see: 1 }));
  });
  // forklift parked in receiving
  bx(4.7, 7.7, 6.1, 9.3, 0.25, 1.25, "#f2c14e"); bx(4.75, 9.0, 6.05, 9.5, 0.25, 1.15, "#30353d");
  [[4.62, 7.95], [5.94, 7.95], [4.62, 8.9], [5.94, 8.9]].forEach(([x, y]) => bx(x, y, x + 0.24, y + 0.5, 0, 0.5, "#1c1e22", { ns: 1, see: 1 }));
  [[4.72, 7.72], [6.0, 7.72], [4.72, 9.0], [6.0, 9.0]].forEach(([x, y]) => bx(x, y, x + 0.08, y + 0.08, 1.25, 2.2, "#30353d", { ns: 1, see: 1 }));
  bx(4.7, 7.7, 6.1, 9.1, 2.2, 2.26, "#30353d", { ns: 1, see: 1 });
  bx(5.15, 8.4, 5.65, 8.9, 1.25, 1.65, "#1c1e22", { ns: 1, see: 1 });
  bx(4.85, 7.45, 4.97, 7.7, 0, 2.6, "#6d737c", { ns: 1, see: 1 }); bx(5.83, 7.45, 5.95, 7.7, 0, 2.6, "#6d737c", { ns: 1, see: 1 }); bx(4.85, 7.45, 5.95, 7.55, 2.5, 2.6, "#6d737c", { ns: 1, see: 1 });
  bx(5.0, 6.4, 5.2, 7.45, 0, 0.06, "#4b5058", { ns: 1, see: 1 }); bx(5.6, 6.4, 5.8, 7.45, 0, 0.06, "#4b5058", { ns: 1, see: 1 }); bx(4.97, 7.4, 5.83, 7.45, 0, 0.9, "#4b5058", { ns: 1, see: 1 });
  sol(4.6, 6.4, 6.2, 9.5, 0, 1.25);
  // ================= ROUND 11: more life everywhere =================
  let s11 = 7311; const q11 = () => { s11 = (s11 * 16807) % 2147483647; return (s11 - 1) / 2147483646; };
  const pk11 = (a) => a[Math.floor(q11() * a.length)];
  // a flat picture on a wall or the floor, drawn on a canvas
  function plate(tex, x, y, z, ry, w, h, o) {
    o = o || {};
    const mat = new T.MeshBasicMaterial({ map: tex, toneMapped: false, transparent: !!o.alpha, depthWrite: !o.alpha });
    const m = new T.Mesh(new T.PlaneGeometry(w, h), mat); m.position.set(WX(x), z, WZ(y)); m.rotation.y = ry || 0;
    if (o.floor) { m.rotation.set(-Math.PI / 2, 0, ry || 0); }
    (o.g ? G[o.g] : G.main).add(m); return m;
  }
  const board = (w, h, paint) => canvasTex(w, h, paint);
  const lines = (g, list, x, y0, dy, font, col) => { g.fillStyle = col; g.font = font; list.forEach((t, i) => g.fillText(t, x, y0 + i * dy)); };

  // --- checkouts: belt slats and roller, lane divider, receipt printer, candy rack, LANE CLOSED ---
  for (let i = 0; i < 8; i++) {
    const x = 14.6 + i * 3.75;
    for (let yy = 50.3; yy < 52.9; yy += 0.42) bx(x + 0.06, yy, x + 0.84, yy + 0.025, 0.93, 0.933, "#3a3f47", { ns: 1, see: 1 });
    bx(x + 0.05, 52.95, x + 0.85, 53.08, 0.87, 0.95, "#9aa0a8", { ns: 1, see: 1 });
    bx(x + 0.15, 51.6, x + 0.7, 51.68, 0.933, 0.99, "#f2c14e", { ns: 1, see: 1 });
    bx(x + 0.42, 54.15, x + 0.75, 54.42, 0.9, 1.04, "#2a2d33", { ns: 1, see: 1 }); bx(x + 0.52, 54.2, x + 0.65, 54.215, 1.04, 1.2, "#ffffff", { ns: 1, see: 1 });
    // candy rack on the shopper side of the belt
    bx(x + 0.92, 50.4, x + 1.18, 51.7, 0, 1.35, "#c8202c");
    [0.3, 0.6, 0.9, 1.2].forEach((z) => { bx(x + 1.18, 50.42, x + 1.24, 51.68, z - 0.03, z, "#9aa0a8", { ns: 1, see: 1 });
      for (let yy = 50.45; yy < 51.6; yy += 0.15) bx(x + 1.18, yy, x + 1.23, yy + 0.12, z, z + 0.2, pk11(["#ffd25a", "#a55be0", "#ff5c8a", "#3fe0e8", "#ff9a3c", "#5bd18b", "#6b3d1f"]), { ns: 1, see: 1 }); });
    if (i % 3 === 1) { sign("LANE CLOSED", x + 0.45, 50.35, 1.06, 0, 0.8, { bg: "#c8202c" }); bx(x + 0.43, 50.33, x + 0.47, 50.37, 0.93, 0.96, "#30353d", { ns: 1, see: 1 }); }
  }
  // --- hanging lists in the middle of each aisle ---
  const aisleList = ["Ice cream · Pizza · Peas", "Chips · Crackers · Dips", "Cereal · Oats · Pancakes", "Soup · Pasta · Sauce", "Flour · Sugar · Spices", "Coffee · Tea · Cocoa", "Water · Soda · Juice", "Candy · Nuts · Gum", "Paper towels · Tissues", "Detergent · Bleach · Mops", "Dog · Cat · Fish", "Vitamins · Shampoo"];
  aisleX.forEach((x, i) => { sign(aisleWhat[i].split(" · ")[0], x, 34.9, 5.25, 0, 1.6, { bg: "#ffffff", fg: i < 8 ? "#c8202c" : "#1d6fb8", sub: aisleList[i] }); bx(x - 0.5, 34.88, x - 0.48, 34.92, 5.45, 9.9, "#8a9099", { ns: 1, see: 1 }); bx(x + 0.48, 34.88, x + 0.5, 34.92, 5.45, 9.9, "#8a9099", { ns: 1, see: 1 }); });
  // --- tire price board on the tire centre wall ---
  plate(board(1024, 512, (g, w, h) => {
    g.fillStyle = "#1f2329"; g.fillRect(0, 0, w, h); g.fillStyle = "#e8a92a"; g.fillRect(0, 0, w, 96);
    g.fillStyle = "#1f2329"; g.font = `800 64px ${FONT}`; g.textAlign = "center"; g.fillText("TIRE PRICES · INSTALLED", w / 2, 70);
    g.textAlign = "left"; lines(g, ["All-season 15\"", "All-season 17\"", "Truck 18\"", "Winter 16\"", "Balance & rotate"], 60, 170, 72, `700 46px ${FONT}`, "#ffffff");
    g.textAlign = "right"; lines(g, ["$89", "$119", "$169", "$109", "$24"], w - 60, 170, 72, `800 48px ${FONT}`, "#ffd25a");
  }), 79.76, 18.0, 3.0, -Math.PI / 2, 3.2, 1.6);
  bx(79.78, 16.35, 79.85, 19.65, 2.15, 3.85, "#30353d", { ns: 1, see: 1 });
  // --- pharmacy drop-off and pick-up ---
  sign("DROP-OFF", 80.6, 30.0, 1.72, -Math.PI / 2, 1.1, { bg: "#ffffff", fg: "#1d8a8a" });
  sign("PICK-UP", 80.6, 34.0, 1.72, -Math.PI / 2, 1.1, { bg: "#1d8a8a" });
  [30.0, 34.0].forEach((y) => bx(80.58, y - 0.02, 80.62, y + 0.02, 1.15, 1.58, "#9aa0a8", { ns: 1, see: 1 }));
  plate(board(512, 128, (g, w, h) => { g.fillStyle = "#ffd25a"; g.fillRect(0, 0, w, h); g.fillStyle = "#1f2329"; g.font = `800 46px ${FONT}`; g.textAlign = "center"; g.fillText("PLEASE WAIT HERE", w / 2, 82); }), 79.0, 32.0, 0.021, Math.PI / 2, 2.0, 0.5, { floor: 1 });
  // --- scuffs on the floor ---
  const scuff = board(256, 256, (g) => { for (let k = 0; k < 14; k++) { g.strokeStyle = `rgba(30,32,38,${0.1 + q11() * 0.18})`; g.lineWidth = 2 + q11() * 6; g.beginPath(); const a = q11() * 256, b = q11() * 256; g.moveTo(a, b); g.quadraticCurveTo(a + (q11() - 0.5) * 120, b + (q11() - 0.5) * 60, a + (q11() - 0.5) * 200, b + (q11() - 0.5) * 80); g.stroke(); } });
  [[20, 57.5], [34, 58.4], [47, 57.1], [8.4, 49], [62, 47.6], [71, 57.4], [40.5, 47.8], [26, 48.5], [55, 41.5], [75, 47.9]].forEach(([x, y]) => plate(scuff, x, y, 0.016, q11() * 6.28, 2.4, 2.4, { floor: 1, alpha: 1 }));
  // --- the taped-off spill in aisle 4, with cones and a wet floor sign ---
  plate(board(256, 256, (g) => { g.fillStyle = "rgba(170,210,255,.55)"; g.beginPath(); g.ellipse(128, 128, 110, 80, 0.4, 0, Math.PI * 2); g.fill(); g.beginPath(); g.ellipse(70, 190, 40, 26, 0.2, 0, Math.PI * 2); g.fill(); g.fillStyle = "rgba(255,255,255,.5)"; g.beginPath(); g.ellipse(100, 100, 30, 10, 0.4, 0, Math.PI * 2); g.fill(); }), 18.1, 39.0, 0.018, 0.3, 1.4, 1.4, { floor: 1, alpha: 1 });
  const cones = [[17.35, 38.25], [18.85, 38.25], [17.35, 39.75], [18.85, 39.75]];
  cones.forEach(([x, y]) => { const c = mesh(new T.ConeGeometry(0.15, 0.5, 14), "#ff7a1a", x, y, 0.28); c.castShadow = true; mesh(new T.CylinderGeometry(0.1, 0.12, 0.06, 14), "#ffffff", x, y, 0.28); bx(x - 0.17, y - 0.17, x + 0.17, y + 0.17, 0, 0.03, "#30353d", { ns: 1, see: 1 }); sol(x - 0.15, y - 0.15, x + 0.15, y + 0.15, 0, 0.5); });
  [[0, 1], [2, 3], [0, 2], [1, 3]].forEach(([a, b]) => { const [x1, y1] = cones[a], [x2, y2] = cones[b]; bx(Math.min(x1, x2) - 0.01, Math.min(y1, y2) - 0.01, Math.max(x1, x2) + 0.01, Math.max(y1, y2) + 0.01, 0.42, 0.45, "#ffd23f", { ns: 1, see: 1 }); });
  { const wet = sign("CAUTION · WET FLOOR", 18.1, 38.0, 0.45, 0, 0.6, { bg: "#ffd23f", fg: "#1f2329" }); wet.scale.y = 2.4; wet.rotation.x = -0.12; }

  // --- out back: baler warning stripes and label, pallet jacks, time clock, schedule board, vending labels ---
  const stripes = board(256, 64, (g, w, h) => { g.fillStyle = "#ffd23f"; g.fillRect(0, 0, w, h); g.fillStyle = "#1f2329"; for (let k = -2; k < 10; k++) { g.beginPath(); g.moveTo(k * 32, h); g.lineTo(k * 32 + 16, h); g.lineTo(k * 32 + 48, 0); g.lineTo(k * 32 + 32, 0); g.fill(); } });
  plate(stripes, 1.45, 2.72, 0.2, 0, 1.9, 0.3);
  sign("BALER · CARDBOARD ONLY", 1.45, 2.72, 2.2, 0, 1.9, { bg: "#ffffff", fg: "#1f2329", two: false });
  bx(2.62, 1.2, 2.72, 1.5, 1.1, 1.6, "#c8202c", { ns: 1, see: 1 }); // the big red stop button
  for (let k = 0; k < 3; k++) { const x = 7.0 + k * 0.85, y = 8.35; bx(x, y, x + 0.55, y + 1.15, 0, 0.12, "#c8202c"); bx(x + 0.18, y + 1.15, x + 0.37, y + 1.35, 0, 0.35, "#30353d", { ns: 1, see: 1 }); bx(x + 0.25, y + 1.3, x + 0.3, y + 1.35, 0.35, 1.1, "#30353d", { ns: 1, see: 1 }); bx(x + 0.13, y + 1.3, x + 0.42, y + 1.35, 1.05, 1.12, "#30353d", { ns: 1, see: 1 }); }
  bx(60.6, 0.2, 61.4, 0.36, 1.15, 1.65, "#2a2d33", { ns: 1, see: 1 }); bx(60.75, 0.36, 61.25, 0.37, 1.35, 1.55, "#5bd18b", { k: "glow", ns: 1, see: 1 });
  bx(59.7, 0.2, 60.45, 0.3, 0.9, 1.9, "#8a9099", { ns: 1, see: 1 }); for (let k = 0; k < 8; k++) bx(59.78 + (k % 4) * 0.17, 0.3, 59.9 + (k % 4) * 0.17, 0.31, 1.25 + Math.floor(k / 4) * 0.35, 1.5 + Math.floor(k / 4) * 0.35, "#f1efe6", { ns: 1, see: 1 });
  plate(board(512, 384, (g, w, h) => {
    g.fillStyle = "#f4f1e8"; g.fillRect(0, 0, w, h); g.fillStyle = "#1d6fb8"; g.fillRect(0, 0, w, 64); g.fillStyle = "#fff"; g.font = `800 40px ${FONT}`; g.textAlign = "center"; g.fillText("THIS WEEK", w / 2, 46);
    g.strokeStyle = "#c9c3b4"; g.lineWidth = 2; for (let r = 0; r < 6; r++) { g.beginPath(); g.moveTo(0, 64 + r * 53); g.lineTo(w, 64 + r * 53); g.stroke(); } for (let c = 1; c < 7; c++) { g.beginPath(); g.moveTo(c * 73, 64); g.lineTo(c * 73, h); g.stroke(); }
    g.font = `600 22px ${FONT}`; g.fillStyle = "#30353d"; ["M", "T", "W", "T", "F", "S", "S"].forEach((d, c) => g.fillText(d, c * 73 + 36, 92));
    for (let k = 0; k < 18; k++) { g.fillStyle = pk11(["#ffd25a", "#9fd4ff", "#ffb3c7", "#b8f0c8"]); g.fillRect(Math.floor(q11() * 7) * 73 + 6, 64 + (1 + Math.floor(q11() * 5)) * 53 + 8, 61, 36); }
  }), 62.9, 0.22, 1.55, 0, 1.3, 0.98);
  sign("SNACKS", 57.6, 1.08, 1.8, 0, 0.9, { bg: "#ffffff", fg: "#2f6db5", two: false });
  sign("COLD DRINKS", 59.1, 1.08, 1.8, 0, 0.9, { bg: "#ffffff", fg: "#c8202c", two: false });
  // --- outside the dock (seen from Bird's-eye and through the trailer door) ---
  for (let x = 19; x < 60; x += 2.8) bx(x, -6.2, x + 0.1, -1.0, 0.0, 0.035, "#e9ecef", { ns: 1, see: 1 });
  bx(19, -6.3, 60.1, -6.2, 0, 0.035, "#e9ecef", { ns: 1, see: 1 });
  bx(1.5, -3.6, 4.3, -1.6, 0.15, 1.55, "#2f6b45", { ns: 1 }); bx(1.45, -3.65, 4.35, -1.55, 1.55, 1.62, "#24553a", { ns: 1 });
  [[1.7, -3.4], [4.1, -3.4], [1.7, -1.8], [4.1, -1.8]].forEach(([x, y]) => bx(x - 0.08, y - 0.08, x + 0.08, y + 0.08, 0, 0.15, "#1c1e22", { ns: 1, see: 1 }));
  bx(5.0, -2.8, 6.0, -1.9, 0, 1.0, "#b8895a", { ns: 1 });
  bx(16.6, -12.4, 19.4, -0.9, 1.25, 4.0, "#e9ecef", { ns: 1 }); bx(16.6, -12.42, 19.4, -12.4, 1.6, 3.6, "#c8202c", { ns: 1, see: 1 });
  [-11.2, -10.0, -2.2].forEach((y) => [16.7, 19.0].forEach((x) => mesh(new T.CylinderGeometry(0.5, 0.5, 0.3, 16), "#1c1e22", x + 0.15, y, 0.5).rotation.z = Math.PI / 2));
  bx(17.0, -2.6, 19.0, -1.6, 0, 1.25, "#30353d", { ns: 1, see: 1 });
  sign("BIG CRATE FREIGHT", 18, -0.88, 2.8, 0, 2.4, { bg: "#c8202c", two: false });
  // --- easter eggs: lost and found, the store cat, Ben's pick ---
  bx(56.25, 5.25, 56.85, 5.9, 0.9, 1.22, "#b8895a", { ns: 1, see: 1 }); sign("LOST & FOUND", 56.86, 5.57, 1.1, Math.PI / 2, 0.55, { bg: "#ffffff", fg: "#30353d", two: false });
  bx(56.3, 5.3, 56.5, 5.5, 1.22, 1.35, "#c8202c", { ns: 1, see: 1 }); bx(56.55, 5.5, 56.8, 5.8, 1.22, 1.3, "#2f6db5", { ns: 1, see: 1 }); mesh(new T.SphereGeometry(0.08, 12, 10), "#a0703c", 56.45, 5.7, 1.3);
  { const bed = mesh(new T.TorusGeometry(0.33, 0.1, 10, 22), "#7a5c9e", 63.4, 8.9, 0.1); bed.rotation.x = Math.PI / 2; mesh(new T.CylinderGeometry(0.34, 0.34, 0.05, 22), "#9b7cc0", 63.4, 8.9, 0.04);
    const cat = new T.Group(); cat.position.set(WX(63.4), 0.07, WZ(8.9)); G.main.add(cat);
    const orange = lam("#e08a3c"); const add = (geo, x, y, z) => { const m = new T.Mesh(geo, orange); m.position.set(x, y, z); m.castShadow = true; cat.add(m); return m; };
    add(new T.SphereGeometry(0.2, 14, 10), 0, 0.12, 0).scale.set(1.25, 0.6, 0.95); add(new T.SphereGeometry(0.11, 12, 10), 0.2, 0.16, 0.08);
    add(new T.ConeGeometry(0.04, 0.08, 6), 0.2, 0.28, 0.03); add(new T.ConeGeometry(0.04, 0.08, 6), 0.2, 0.28, 0.13);
    const tail = add(new T.TorusGeometry(0.17, 0.03, 6, 14, Math.PI), -0.06, 0.08, 0.14); tail.rotation.x = Math.PI / 2;
    window.WH_CAT = cat; }
  sign("THE STORE CAT · PLEASE DON'T WAKE MOCHI", 63.4, 9.9, 1.25, Math.PI, 1.6, { bg: "#ffffff", fg: "#7a5c9e", two: false });
  { const t = sign("BEN'S PICK ★", 30.6, 46.07, 1.05, 0, 0.55, { bg: "#ffd23f", fg: "#1f2329", two: false }); t.rotation.z = -0.08; }
  // --- glass-door freezers (aisle 1): lit inside, shelves of food, glass that fogs when you stand close ---
  const FZ = [];
  {
    sol(0, 22, 1.0, 46, 0, 2.3); OCC.push({ x1: 0, x2: 1.0, y1: 22, y2: 46, b: 0, t: 2.3 });
    bx(0, 22, 0.1, 46, 0, 2.3, "#e9ecef", { ns: 1, see: 1 });
    bx(0.1, 22, 0.115, 46, 0.22, 2.08, "#eef7ff", { k: "glow", ns: 1, see: 1 });
    bx(0, 22, 1.0, 46, 0, 0.2, "#30353d", { ns: 1, see: 1 }); bx(0, 22, 1.0, 46, 2.1, 2.3, "#e9ecef", { ns: 1, see: 1 });
    bx(0, 21.92, 1.0, 22.0, 0, 2.3, "#d5d9de", { ns: 1, see: 1 }); bx(0, 46.0, 1.0, 46.08, 0, 2.3, "#d5d9de", { ns: 1, see: 1 });
    const lv = [0.2, 0.62, 1.04, 1.46, 1.88];
    lv.slice(1).forEach((z) => bx(0.12, 22, 0.92, 46, z - 0.025, z, "#c9d1da", { ns: 1, see: 1 }));
    const fcol = ["#2f6db5", "#c8202c", "#f2c14e", "#3d9a5b", "#f4f4f4", "#ff9a3c", "#a55be0", "#5bd18b", "#9fd4ff"];
    lv.forEach((z) => { for (let y = 22.04; y < 45.9;) { const w = 0.18 + q11() * 0.14; if (q11() < 0.88) { const h = 0.18 + q11() * 0.16; bx(0.18 + q11() * 0.1, y, 0.9, Math.min(45.96, y + w), z, z + h, pk11(fcol), { ns: 1, see: 1 }); } y += w + 0.02; } });
    for (let k = 0; k <= 24; k++) bx(0.96, 22 + k - 0.04, 1.03, 22 + k + 0.04, 0.2, 2.1, "#b8c0c8", { ns: 1, see: 1 });
    bx(0.96, 22, 1.03, 46, 0.2, 0.27, "#b8c0c8", { ns: 1, see: 1 }); bx(0.96, 22, 1.03, 46, 2.03, 2.1, "#b8c0c8", { ns: 1, see: 1 });
    const frost = canvasTex(128, 256, (g, w, h) => { const gr = g.createLinearGradient(0, 0, 0, h); gr.addColorStop(0, "rgba(255,255,255,.75)"); gr.addColorStop(0.6, "rgba(235,245,255,.55)"); gr.addColorStop(1, "rgba(220,238,255,.85)"); g.fillStyle = gr; g.fillRect(0, 0, w, h); for (let k = 0; k < 220; k++) { g.fillStyle = `rgba(255,255,255,${q11() * 0.4})`; g.beginPath(); g.arc(q11() * w, q11() * h, 1 + q11() * 5, 0, 7); g.fill(); } });
    const fgeo = new T.PlaneGeometry(0.9, 1.74);
    for (let k = 0; k < 24; k++) {
      const cy = 22.5 + k;
      bx(0.985, cy - 0.45, 1.0, cy + 0.45, 0.27, 2.03, "#d9f0ff", { k: "glass", ns: 1 });
      bx(1.03, cy + 0.36, 1.07, cy + 0.4, 0.8, 1.6, "#d5d9de", { ns: 1, see: 1 });
      const m = new T.Mesh(fgeo, new T.MeshBasicMaterial({ map: frost, transparent: true, opacity: 0, depthWrite: false, toneMapped: false }));
      m.position.set(WX(1.004), 1.15, WZ(cy)); m.rotation.y = Math.PI / 2; m.renderOrder = 3; m.visible = false; G.main.add(m);
      FZ.push({ m, cy, o: 0 });
    }
  }
  // --- lights by area: cold blue freezers, warm bakery, red glow by the exits, one flickering lamp in receiving ---
  const AREA_LIGHTS = [];
  const plight = (c, i, d, x, y, z) => { const l = new T.PointLight(c, i, d, 2); l.position.set(WX(x), z, WZ(y)); scene.add(l); AREA_LIGHTS.push(l); return l; };
  plight(0x8fcaff, 1.6, 11, 1.6, 28, 1.7); plight(0x8fcaff, 1.6, 11, 1.6, 40, 1.7);
  plight(0xffb066, 2.2, 12, 48, 12.5, 2.4);
  plight(0xff3b3b, 0.9, 4.5, 7, 59.3, 3.2); plight(0xff3b3b, 0.7, 4, 1.0, 21.0, 2.4);
  const flick = { l: plight(0xfff0d0, 1.4, 12, 8.0, 5.2, 4.1), m: null, t: 0, off: 0 };
  { const m = new T.Mesh(new T.BoxGeometry(1.3, 0.06, 0.32), new T.MeshBasicMaterial({ color: 0xfff4dc, toneMapped: false })); m.position.set(WX(8.0), 4.25, WZ(5.2)); G.ceil.add(m); flick.m = m;
    bx(7.3, 5.0, 8.7, 5.4, 4.28, 4.34, "#9aa0a8", { ns: 1, see: 1, g: "ceil" }); [7.5, 8.5].forEach((x) => bx(x - 0.01, 5.19, x + 0.01, 5.21, 4.34, 9.9, "#6d737c", { ns: 1, see: 1, g: "ceil" })); }
  // --- ceiling fans over the food court and in the break room ---
  const FANS = [];
  [[3.6, 52.6, 4.6], [8.6, 52.6, 4.6], [60.6, 6.6, 3.2]].forEach(([x, y, z], i) => {
    const pv = new T.Group(); pv.position.set(WX(x), z, WZ(y)); G.ceil.add(pv);
    const dark = lam("#30353d"), wood = lam("#8a6a4a");
    const hub = new T.Mesh(new T.CylinderGeometry(0.16, 0.2, 0.18, 16), dark); pv.add(hub);
    const rod = new T.Mesh(new T.CylinderGeometry(0.025, 0.025, 9.9 - z, 6), dark); rod.position.y = (9.9 - z) / 2; pv.add(rod);
    for (let k = 0; k < 4; k++) { const b = new T.Mesh(new T.BoxGeometry(0.95, 0.02, 0.17), wood); b.position.set(Math.cos(k * Math.PI / 2) * 0.6, -0.02, Math.sin(k * Math.PI / 2) * 0.6); b.rotation.y = -k * Math.PI / 2; b.rotation.x = 0.12; pv.add(b); }
    FANS.push({ pv, sp: 3.4 + i * 0.5 });
  });
  // --- the TVs play a looping ad ---
  const adC = document.createElement("canvas"); adC.width = 1024; adC.height = 128;
  { const g = adC.getContext("2d"); const segs = [["#c8202c", "BIG TV SALE · 65\" 4K $399"], ["#1d6fb8", "SOUNDBARS 30% OFF"], ["#3d9a5b", "FREE INSTALL THIS WEEK"], ["#a55be0", "GAME CONSOLES IN STOCK"]];
    segs.forEach(([c, t], i) => { g.fillStyle = c; g.fillRect(i * 256, 0, 256, 128); g.fillStyle = "#fff"; g.font = `800 30px ${FONT}`; g.textAlign = "center"; g.textBaseline = "middle"; const ws = t.split(" · "); ws.forEach((w, j) => g.fillText(w, i * 256 + 128, 64 + (j - (ws.length - 1) / 2) * 34)); }); }
  const adTex = new T.CanvasTexture(adC); adTex.encoding = T.sRGBEncoding; adTex.wrapS = T.RepeatWrapping; adTex.repeat.set(0.25, 1);
  { const am = new T.MeshBasicMaterial({ map: adTex, toneMapped: false }); const ag = new T.PlaneGeometry(1.36, 0.66);
    for (let x = 51.2; x < 60.8; x += 1.6) { const a = new T.Mesh(ag, am); a.position.set(WX(x + 0.7), 2.1, WZ(52.5 + 0.425)); G.main.add(a); const b = new T.Mesh(ag, am); b.position.set(WX(x + 0.7), 2.1, WZ(49 - 0.025)); b.rotation.y = Math.PI; G.main.add(b); } }
  // ================= ROUND 12: the funny stuff =================
  const FUN = { t: 0 };
  const fgrp = (x, y, z) => { const g = new T.Group(); g.position.set(WX(x), z, WZ(y)); G.main.add(g); return g; };
  const fpart = (g, geo, col, x, y, z) => { const m = new T.Mesh(geo, lam(col)); m.position.set(x, y, z); g.add(m); return m; };
  // joke signs
  const poleSign = (text, x, y, z, w, o) => { bx(x - 0.02, y - 0.02, x + 0.02, y + 0.02, 0, z, "#6d737c", { ns: 1, see: 1 }); bx(x - 0.15, y - 0.15, x + 0.15, y + 0.15, 0, 0.04, "#30353d", { ns: 1, see: 1 }); return sign(text, x, y, z, 0, w, o); };
  poleSign("DAYS SINCE LAST SPILL: 0", 18.1, 40.9, 1.7, 1.3, { bg: "#ffffff", fg: "#c8202c", sub: "Our record is 2" });
  poleSign("PLEASE DO NOT HIDE IN THE HOT TUBS", 48.25, 30.1, 1.55, 1.3, { bg: "#ffffff", fg: "#1f2329", sub: "We always check. Always." });
  sign("EMPLOYEES MUST WASH HANDS", 56.2, 6.4, 1.75, Math.PI / 2, 1.3, { bg: "#ffffff", fg: "#1d6fb8", sub: "Hiders too.", two: false });
  sign("NO RUNNING", 45, 46.4, 6.2, 0, 2.6, { bg: "#ffd23f", fg: "#1f2329", sub: "We know you are going to anyway" });
  sign("THIS DOOR SQUEAKS ON PURPOSE", 55, 10.2, 2.05, 0, 1.0, { bg: "#ffffff", fg: "#30353d", two: false });
  // decoy shoes poking out from behind a pallet in aisle 4 (nobody is there)
  [30.24, 30.4].forEach((y) => { bx(21.22, y, 21.5, y + 0.11, 0, 0.09, "#c8202c", { ns: 1, see: 1 }); bx(21.42, y, 21.5, y + 0.11, 0.09, 0.12, "#ffffff", { ns: 1, see: 1 }); bx(21.2, y + 0.01, 21.3, y + 0.1, 0.09, 0.2, "#2f3766", { ns: 1, see: 1 }); });
  // the squeaky rubber chicken on top of a candy rack
  { const g = fgrp(23.15, 51.05, 1.35); fpart(g, new T.SphereGeometry(0.1, 14, 10), "#ffd23f", 0, 0.1, 0).scale.set(0.8, 1.15, 0.8); fpart(g, new T.SphereGeometry(0.065, 12, 10), "#ffd23f", 0, 0.27, 0.02);
    fpart(g, new T.ConeGeometry(0.025, 0.07, 8), "#ff7a1a", 0, 0.26, 0.09).rotation.x = Math.PI / 2; fpart(g, new T.BoxGeometry(0.02, 0.05, 0.07), "#c8202c", 0, 0.34, 0.02);
    [-0.04, 0.04].forEach((dx) => fpart(g, new T.CylinderGeometry(0.012, 0.012, 0.06, 6), "#ff7a1a", dx, 0.0, 0)); FUN.chick = { g, x: 23.15, y: 51.05, cd: 0, sq: 0 }; }
  // the shopping cart with one bad wheel: walk into it and it rolls off sideways, squeaking
  { const g = fgrp(64, 54.5, 0), s = "#b8c0c8"; fpart(g, new T.BoxGeometry(0.5, 0.03, 0.85), s, 0, 0.3, 0);
    [[-0.25, 0], [0.25, 0]].forEach(([x]) => fpart(g, new T.BoxGeometry(0.02, 0.4, 0.85), s, x, 0.72, 0)); [[-0.42], [0.42]].forEach(([z]) => fpart(g, new T.BoxGeometry(0.5, 0.4, 0.02), s, 0, 0.72, z));
    fpart(g, new T.BoxGeometry(0.5, 0.03, 0.85), s, 0, 0.52, 0); fpart(g, new T.BoxGeometry(0.56, 0.04, 0.04), "#c8202c", 0, 1.0, -0.5);
    [-0.24, 0.24].forEach((x) => { fpart(g, new T.BoxGeometry(0.03, 0.75, 0.03), s, x, 0.63, -0.46).rotation.x = 0.25; [-0.36, 0.36].forEach((z) => fpart(g, new T.CylinderGeometry(0.06, 0.06, 0.04, 10), "#1c1e22", x, 0.06, z).rotation.z = Math.PI / 2); });
    FUN.cart = { g, x: 64, y: 54.5, vx: 0, vy: 0, yaw: 0, sq: 0 }; }
  // the toilet paper tower: run into it and it falls over, then stacks itself back up
  { const geo = new T.CylinderGeometry(0.11, 0.11, 0.2, 14), rolls = [], bx0 = 63, by0 = 47.5;
    for (let L = 0; L < 4; L++) { const m = 4 - L; for (let i = 0; i < m; i++) for (let j = 0; j < m; j++) { const r = new T.Mesh(geo, lam("#f4f4f4")); const h = [bx0 + (i - (m - 1) / 2) * 0.23, by0 + (j - (m - 1) / 2) * 0.23, 0.1 + L * 0.2]; r.position.set(WX(h[0]), h[2], WZ(h[1])); G.main.add(r); rolls.push({ r, h, p: h.slice(), v: [0, 0, 0] }); } }
    FUN.tp = { rolls, x: bx0, y: by0, st: 0, t: 0 }; sign("MEGA ROLL · 30 PACK", bx0, by0 + 0.6, 0.25, 0, 0.7, { bg: "#ffffff", fg: "#1d6fb8", two: false }); }
  // the DO NOT PRESS button in the break room
  { bx(64.0, 0.2, 64.6, 0.3, 1.0, 1.45, "#ffd23f", { ns: 1, see: 1 }); const b = new T.Mesh(new T.CylinderGeometry(0.11, 0.11, 0.08, 18), new T.MeshBasicMaterial({ color: 0xff2b2b, toneMapped: false })); b.rotation.x = Math.PI / 2; b.position.set(WX(64.3), 1.2, WZ(0.34)); G.main.add(b);
    sign("DO NOT PRESS", 64.3, 0.22, 1.62, 0, 0.9, { bg: "#1f2329", fg: "#ffd23f", two: false });
    const l = new T.PointLight(0xff00ff, 0, 14, 2); l.position.set(WX(61), 2.6, WZ(4.5)); scene.add(l); FUN.btn = { b, l, x: 64.3, y: 0.34, on: 0, cd: 0, armed: true }; }
  // the vending machine that eats your coin: jump next to it and a can drops out
  { const c = new T.Mesh(new T.CylinderGeometry(0.035, 0.035, 0.12, 12), lam("#c8202c")); c.rotation.z = Math.PI / 2; c.visible = false; G.main.add(c); FUN.vend = { c, x: 59.1, y: 1.6, near: false, t: -1, cd: 0 }; }
  // the singing fish on the wall by the tire centre
  { bx(79.79, 26.85, 79.85, 27.55, 1.4, 1.8, "#7a5236", { ns: 1, see: 1 }); const g = fgrp(79.74, 27.2, 1.6); fpart(g, new T.SphereGeometry(0.12, 14, 10), "#5d8a6b", 0, 0, 0).scale.set(0.35, 0.8, 2.1); const tail = fpart(g, new T.ConeGeometry(0.1, 0.16, 4), "#4a735a", 0, 0, -0.3); tail.rotation.x = Math.PI / 2; fpart(g, new T.SphereGeometry(0.02, 8, 6), "#111111", -0.04, 0.04, 0.17);
    sign("BARRY THE BASS", 79.78, 27.2, 1.33, -Math.PI / 2, 0.5, { bg: "#d8b26a", fg: "#30353d", two: false }); FUN.fish = { g, y: 27.2, cd: 0, t: 0 }; }
  // Mochi's other nap spots: a cardboard box, a closed checkout belt, the top of a vending machine
  bx(61.75, 7.0, 62.45, 7.03, 0, 0.35, "#b8895a", { ns: 1, see: 1 }); bx(61.75, 7.57, 62.45, 7.6, 0, 0.35, "#b8895a", { ns: 1, see: 1 }); bx(61.75, 7.0, 61.78, 7.6, 0, 0.35, "#b8895a", { ns: 1, see: 1 }); bx(62.42, 7.0, 62.45, 7.6, 0, 0.35, "#b8895a", { ns: 1, see: 1 }); bx(61.75, 7.0, 62.45, 7.6, 0, 0.02, "#a87b4f", { ns: 1, see: 1 });
  const CAT_SPOTS = [[63.4, 8.9, 0.07, "her bed"], [62.1, 7.3, 0.03, "a cardboard box"], [18.8, 52.25, 0.94, "checkout lane 2"], [57.6, 0.62, 1.9, "the top of the snack machine"]];
  flush();
  // ---------- picture quality: "Pretty" adds glow (bloom) and soft shadows; drops to "Fast" by itself on a slow computer ----------
  let pretty = true, composer = null, bloom = null, shadowDirty = true, slowT = 0, autoDropped = false;
  scene.traverse((o) => { if (o.isMesh && !o.isInstancedMesh && o.material && o.material.isMeshStandardMaterial && !o.material.transparent) { o.castShadow = true; o.receiveShadow = true; } });
  G.ceil.traverse((o) => { o.castShadow = false; });
  try {
    if (T.EffectComposer && T.UnrealBloomPass) {
      const rt = renderer.capabilities.isWebGL2 && T.WebGLMultisampleRenderTarget ? new T.WebGLMultisampleRenderTarget(16, 16, { format: T.RGBAFormat, encoding: T.sRGBEncoding }) : new T.WebGLRenderTarget(16, 16, { format: T.RGBAFormat, encoding: T.sRGBEncoding });
      composer = new T.EffectComposer(renderer, rt);
      composer.addPass(new T.RenderPass(scene, camera));
      bloom = new T.UnrealBloomPass(new T.Vector2(256, 256), 0.45, 0.45, 0.97); composer.addPass(bloom);
    }
  } catch (e) { composer = null; }
  function setPretty(on) {
    pretty = on; shadowDirty = true; renderer.setPixelRatio(on ? Math.min(window.devicePixelRatio || 1, 1.75) : 1); resize();
    const b = document.getElementById("look"); if (b) { b.setAttribute("aria-pressed", on ? "true" : "false"); b.textContent = on ? "Look: Pretty" : "Look: Fast"; }
    kick && kick();
  }
  function autoQuality(dt) {
    if (!pretty || autoDropped) return;
    if (dt > 1 / 28) slowT += dt; else slowT = Math.max(0, slowT - dt * 0.5);
    if (slowT > 4) { autoDropped = true; setPretty(false); }
  }
  document.addEventListener("click", (e) => { if (e.target.closest("#look")) { autoDropped = true; setPretty(!pretty); } });

  // =====================================================================
  //  THE 16 HIDING SPOTS
  // =====================================================================
  // f = floor height under the hider, s = size of the hider, enc = the hiding place itself [x1,y1,x2,y2,z1,z2]
  // (seeker spots inside enc are not counted), see = where a seeker stands for "Seeker's view"
  const SPOTS = window.WH_SPOTS;
  const COLS = ["#3FE0E8", "#7AA7FF", "#F5C04A", "#5BD18B", "#A55BE0", "#ff9a3c", "#1FA8E6", "#e3e6ff"];
  const hiders = [], pins = [];

  // =====================================================================
  //  WALKING
  // =====================================================================
  const R = 0.28, STEP = 0.6, JUMP_V = 4.3, GRAV = 18;
  const P = { x: 67.6, y: 57.2, f: 0, H: 1.7, vy: 0, eye: 1.6, air: false, jf: 0 };
  let yaw = 0, pitch = 0.02, crouchHeld = false, ctrlHeld = false, cDown = 0;
  const MOUSE = { sens: (() => { try { return +(localStorage.getItem("wh_sens") || 1) || 1; } catch (e) { return 1; } })() };
  // raw mouse movement (no Windows mouse speed-up) where the browser allows it
  function lockMouse() { const st = document.getElementById("stage"); try { const r = st.requestPointerLock({ unadjustedMovement: true }); if (r && r.catch) r.catch(() => { try { st.requestPointerLock(); } catch (e) {} }); } catch (e) { try { st.requestPointerLock(); } catch (e2) {} } }
  window.WH_LOCK = lockMouse;
  const overlap = (b, x, y) => x + R > b.x1 && x - R < b.x2 && y + R > b.y1 && y - R < b.y2;
  // you can only stand on stairs, ladders and things at least 40 cm across (no balancing on railings or wall tops)
  const standable = (b) => b.st || Math.min(b.x2 - b.x1, b.y2 - b.y1) >= 0.4;
  // a jump can lift you onto things up to 1.25 m off the floor (tables, counters), never onto roofs or shelves
  const lim = (feet) => (P.air ? Math.min(feet + STEP, Math.max(P.jf + STEP, 1.25)) : feet + STEP);
  let GRID = null, gridN = 0; const GB = 2;
  function near(x, y) {
    if (!GRID || gridN !== SOL.length) {
      GRID = new Map(); gridN = SOL.length;
      SOL.forEach((b) => { for (let i = Math.floor((b.x1 - R) / GB); i <= Math.floor((b.x2 + R) / GB); i++) for (let j = Math.floor((b.y1 - R + 20) / GB); j <= Math.floor((b.y2 + R + 20) / GB); j++) { const k = i * 1000 + j; (GRID.get(k) || GRID.set(k, []).get(k)).push(b); } });
    }
    return GRID.get(Math.floor(x / GB) * 1000 + Math.floor((y + 20) / GB)) || [];
  }
  function supportAt(x, y, feet, L) {
    const top = (L === undefined ? lim(feet) : L) + 1e-6; let best = 0;
    for (const b of near(x, y)) if (b.t <= top && b.t > best && standable(b) && overlap(b, x, y)) best = b.t;
    return best;
  }
  function hitAt(x, y, feet, H, ex, L) {
    const top = (L === undefined ? lim(feet) : L) + 1e-6;
    for (const b of near(x, y)) {
      if (b.b < feet + H - 0.02 && (b.t > top || (!standable(b) && b.t > feet + 0.05)) && overlap(b, x, y)) {
        if (ex && b.b < ex.f + ex.H - 0.02 && (b.t > ex.f + STEP || (!standable(b) && b.t > ex.f + 0.05)) && overlap(b, ex.x, ex.y)) continue;
        return true;
      }
    }
    return false;
  }
  function tryMove(nx, ny) {
    const heights = crouchHeld || ctrlHeld ? [0.9, 0.6] : [1.7, 0.9, 0.6];
    const sup = supportAt(nx, ny, P.f), f2 = Math.max(P.f, sup);
    for (const H of heights) {
      if (!hitAt(nx, ny, f2, H, P)) { P.x = nx; P.y = ny; P.H = H; if (f2 > P.f) { P.f = f2; P.vy = 0; P.air = false; } return true; }
    }
    return false;
  }
  function jump() {
    if (P.air || P.vy !== 0 || Math.abs(supportAt(P.x, P.y, P.f) - P.f) > 0.02) return;
    P.air = true; P.jf = P.f; P.vy = -JUMP_V;
  }
  function physics(dt) {
    for (const z of (window.WH_SLIDES || [])) if (P.f > 0.04 && P.x > z.x1 - 0.05 && P.x < z.x2 + 0.05 && P.y > z.y1 - 0.05 && P.y < z.y2) { const n = 4; for (let k = 0; k < n; k++) tryMove(P.x, P.y + 5.5 * dt / n); break; }
    const sup = supportAt(P.x, P.y, P.f);
    if (P.vy < 0) { // going up
      const nf = P.f - P.vy * dt; P.vy += GRAV * dt;
      if (hitAt(P.x, P.y, nf, P.H, null, Infinity)) P.vy = 0; else P.f = nf;
    } else if (sup < P.f - 0.001) { P.vy += GRAV * dt; P.f = Math.max(sup, P.f - P.vy * dt); if (P.f <= sup + 0.0001) { P.vy = 0; P.air = false; } }
    else { P.f = sup; P.vy = 0; P.air = false; }
    const crouch = crouchHeld || ctrlHeld;
    if (P.H < 1.7) { const up = crouch ? [0.9] : [1.7, 0.9]; for (const h of up) { if (h > P.H && !hitAt(P.x, P.y, P.f, h)) { P.H = h; break; } } }
    if (crouch && P.H > 0.9) P.H = 0.9;
    const want = P.f + (P.H > 1 ? 1.6 : P.H > 0.7 ? 0.72 : 0.45);
    P.eye += (want - P.eye) * Math.min(1, dt * (P.air ? 30 : 10));
  }
  // safety net: never end up inside something or outside the building
  const SAFE = { x: P.x, y: P.y, f: P.f };
  function inBounds(x, y) { return (x > 0.15 && x < 89.85 && y > 0.15 && y < 59.85) || (x > 12.4 && x < 15.6 && y > -12.7 && y <= 0.5); }
  function keepSafe() {
    if (!inBounds(P.x, P.y) || hitAt(P.x, P.y, P.f, P.H, null, P.f + STEP)) { P.x = SAFE.x; P.y = SAFE.y; P.f = SAFE.f; P.vy = 0; P.air = false; }
    else { SAFE.x = P.x; SAFE.y = P.y; SAFE.f = P.f; }
  }

  // =====================================================================
  //  MODES: walk / bird's-eye / tour
  // =====================================================================
  let mode = "walk", orbit = { a: -0.5, e: 1.0, r: 74 };
  const tourPts = window.WH_TOUR;
  let tourLen = 0; const tourCum = [0];
  for (let i = 1; i < tourPts.length; i++) { tourLen += Math.hypot(tourPts[i][0] - tourPts[i - 1][0], tourPts[i][1] - tourPts[i - 1][1]); tourCum.push(tourLen); }
  let tourD = 0;
  function tourAt(d) {
    d = ((d % tourLen) + tourLen) % tourLen;
    let i = 1; while (i < tourCum.length - 1 && tourCum[i] < d) i++;
    const a = tourPts[i - 1], b = tourPts[i], u = (d - tourCum[i - 1]) / Math.max(0.001, tourCum[i] - tourCum[i - 1]);
    return [a[0] + (b[0] - a[0]) * u, a[1] + (b[1] - a[1]) * u, (a[2] || 0) + ((b[2] || 0) - (a[2] || 0)) * u];
  }
  function setVisibility() {
    const top = mode === "bird";
    G.ceil.visible = !top; G.lid.visible = !top;
  }
  const keys = {};
  let armed = true;
  stage.addEventListener("pointerdown", () => { armed = true; stage.focus({ preventScroll: true }); });

  const KEYMAP = { KeyW: "f", ArrowUp: "f", KeyS: "b", ArrowDown: "b", KeyA: "l", KeyD: "r", ArrowLeft: "tl", ArrowRight: "tr", };
  window.addEventListener("keydown", (e) => {
    if (!armed) return;
    if (e.code === "KeyC") { e.preventDefault(); if (e.repeat) return; cDown = e.timeStamp; crouchHeld = !crouchHeld; syncCrouch(); return; }
    if (e.code === "Space") { keys.jump = 1; e.preventDefault(); if (mode !== "walk") setMode("walk"); return; }
    if (e.code === "ControlLeft") { ctrlHeld = true; e.preventDefault(); if (!kbLocked) showTip("Tip: in full screen, Left Ctrl is safe to hold. Outside it, Ctrl + W closes the tab, so use C there."); return; }
    const k = KEYMAP[e.code]; if (k) { keys[k] = 1; e.preventDefault(); if (mode !== "walk") setMode("walk"); }
    if (e.shiftKey) keys.run = 1;
  });
  window.addEventListener("keyup", (e) => { const k = KEYMAP[e.code]; if (k) keys[k] = 0; if (!e.shiftKey) keys.run = 0; if (e.code === "ControlLeft") ctrlHeld = false; if (e.code === "KeyC" && cDown && e.timeStamp - cDown > 450 && crouchHeld) { crouchHeld = false; syncCrouch(); } if (e.code === "KeyC") cDown = 0; });
  window.addEventListener("blur", () => { Object.keys(keys).forEach((k) => (keys[k] = 0)); ctrlHeld = false; });
  // ---- full screen: the 3D view fills the screen, the mouse turns you (no dragging), and the keyboard is locked so shortcuts can't close the tab ----
  let kbLocked = false, tipT = 0;
  const box = document.querySelector(".stagebox"), fsBtn = document.getElementById("fs"), jumpBtn = document.getElementById("jumpBtn"), tipEl = document.getElementById("tip");
  function showTip(t) { if (!tipEl || performance.now() - tipT < 6000) return; tipT = performance.now(); tipEl.textContent = t; tipEl.hidden = false; setTimeout(() => (tipEl.hidden = true), 4500); }
  const isFull = () => document.fullscreenElement === box || box.classList.contains("big");
  async function enterFull() {
    armed = true;
    try { await box.requestFullscreen({ navigationUI: "hide" }); } catch (e) { box.classList.add("big"); document.body.classList.add("noscroll"); onFull(); }
  }
  function exitFull() {
    if (document.fullscreenElement) document.exitFullscreen().catch(() => {});
    box.classList.remove("big"); document.body.classList.remove("noscroll"); onFull();
  }
  async function onFull() {
    const on = isFull();
    if (fsBtn) { fsBtn.textContent = on ? "Exit full screen" : "Full screen"; fsBtn.setAttribute("aria-pressed", String(on)); }
    kbLocked = false;
    if (document.fullscreenElement === box) {
      try { if (navigator.keyboard && navigator.keyboard.lock) { await navigator.keyboard.lock(); kbLocked = true; } } catch (e) {}
      try { lockMouse(); } catch (e) {}
    } else if (navigator.keyboard && navigator.keyboard.unlock) navigator.keyboard.unlock();
    resize(); kick();
  }
  document.addEventListener("fullscreenchange", onFull);
  if (fsBtn) fsBtn.addEventListener("click", () => (isFull() ? exitFull() : enterFull()));
  if (jumpBtn) { const j = (e) => { e.preventDefault(); armed = true; keys.jump = 1; if (mode !== "walk") setMode("walk"); kick(); }; jumpBtn.addEventListener("pointerdown", j); }
  window.addEventListener("keydown", (e) => { if (e.code === "Escape" && box.classList.contains("big")) exitFull(); if (e.code === "KeyF" && armed && !e.ctrlKey && !e.metaKey) { e.preventDefault(); isFull() ? exitFull() : enterFull(); } });
  stage.addEventListener("click", () => { if (document.fullscreenElement === box && document.pointerLockElement !== stage) { try { lockMouse(); } catch (e) {} } });
  let lockSkip = 0;
  document.addEventListener("pointerlockchange", () => { lockSkip = 2; drag = null; });
  document.addEventListener("mousemove", (e) => {
    if (document.pointerLockElement !== stage) return;
    if (lockSkip > 0) { lockSkip--; return; }
    if (mode === "tour") setMode("walk");
    if (mode === "bird") return;
    const mx = e.movementX, my = e.movementY;
    if (Math.abs(mx) > 260 || Math.abs(my) > 260) return;
    yaw -= mx * 0.0024 * MOUSE.sens; pitch = Math.max(-1.35, Math.min(1.35, pitch - my * 0.0024 * MOUSE.sens)); kick();
  });
  document.querySelectorAll(".pad button[data-k]").forEach((b) => {
    const k = b.dataset.k;
    const on = (e) => { e.preventDefault(); keys[k] = 1; b.classList.add("on"); armed = true; if (mode !== "walk") setMode("walk"); };
    const off = () => { keys[k] = 0; b.classList.remove("on"); };
    b.addEventListener("pointerdown", on); b.addEventListener("pointerup", off); b.addEventListener("pointerleave", off); b.addEventListener("pointercancel", off);
  });
  const crouchBtn = document.getElementById("crouch");
  function syncCrouch() { if (crouchBtn) { crouchBtn.setAttribute("aria-pressed", String(crouchHeld)); crouchBtn.classList.toggle("on", crouchHeld); } }
  if (crouchBtn) crouchBtn.addEventListener("click", (e) => { e.preventDefault(); crouchHeld = !crouchHeld; syncCrouch(); });
  // drag to look
  let drag = null;
  stage.addEventListener("pointerdown", (e) => { if (document.pointerLockElement === stage || GM_LOCKING()) return; drag = { x: e.clientX, y: e.clientY }; stage.setPointerCapture(e.pointerId); });
  stage.addEventListener("pointermove", (e) => {
    if (!drag || document.pointerLockElement === stage) { drag = null; return; }
    const dx = e.clientX - drag.x, dy = e.clientY - drag.y; drag = { x: e.clientX, y: e.clientY };
    if (mode === "bird") { orbit.a -= dx * 0.006; orbit.e = Math.max(0.35, Math.min(1.45, orbit.e + dy * 0.004)); }
    else { if (mode === "tour") setMode("walk"); yaw -= dx * 0.0045; pitch = Math.max(-1.35, Math.min(1.35, pitch - dy * 0.0045)); }
  });
  const endDrag = () => { drag = null; };
  stage.addEventListener("pointerup", endDrag); stage.addEventListener("pointercancel", endDrag);
  stage.addEventListener("wheel", (e) => { if (mode === "bird") { orbit.r = Math.max(35, Math.min(130, orbit.r + e.deltaY * 0.05)); e.preventDefault(); } }, { passive: false });

  const modeBtns = document.querySelectorAll("[data-mode]");
  const capL = document.getElementById("capL");
  function setMode(m) {
    mode = m;
    modeBtns.forEach((b) => b.setAttribute("aria-pressed", String(b.dataset.mode === m)));
    setVisibility();
    if (capL) capL.textContent = m === "bird" ? "Bird's-eye · roof off" : m === "tour" ? "Auto tour" : "Big Crate Warehouse";
    if (m === "tour") { // start the tour from the nearest point
      let best = 0, bd = 1e9; for (let d = 0; d < tourLen; d += 1) { const p = tourAt(d), q = Math.hypot(p[0] - P.x, p[1] - P.y); if (q < bd) { bd = q; best = d; } } tourD = best;
    }
    if (m === "walk" && P._fromTour) { P._fromTour = false; }
    kick();
  }
  modeBtns.forEach((b) => b.addEventListener("click", () => setMode(b.dataset.mode)));
  const xray = document.getElementById("xray");
  if (xray) xray.addEventListener("click", () => { const on = xray.getAttribute("aria-pressed") !== "true"; xray.setAttribute("aria-pressed", String(on)); pins.forEach((p) => (p.visible = on)); kick(); });

  function lookAt(tx, ty, tz) {
    const dx = tx - P.x, dy = ty - P.y, dz = tz - (P.f + P.eye - P.f);
    yaw = Math.atan2(-dx, -dy); pitch = Math.atan2(tz - P.eye, Math.hypot(dx, dy));
  }
  // jump to a spot: as the seeker outside, or as the hider inside
  function goSpot(i, asHider) {
    const s = SPOTS[i];
    setMode("walk");
    if (asHider) {
      P.x = s.x; P.y = s.y; P.f = s.f; P.H = 0.9; crouchHeld = true; syncCrouch(); P.eye = s.f + 0.72; P.vy = 0;
      const t = s.look || [s.see[0], s.see[1], (s.see[2] || 0) + 1.2];
      yaw = Math.atan2(-(t[0] - s.x), -(t[1] - s.y)); pitch = Math.atan2(t[2] - P.eye, Math.hypot(t[0] - s.x, t[1] - s.y));
      hiders[i].visible = false;
    } else {
      crouchHeld = false; syncCrouch(); P.H = 1.7;
      P.x = s.see[0]; P.y = s.see[1]; P.f = s.see[2] || 0; P.vy = 0; P.eye = P.f + 1.6;
      hiders.forEach((h) => (h.visible = true));
      yaw = Math.atan2(-(s.x - P.x), -(s.y - P.y)); pitch = Math.atan2(s.f + 0.4 - P.eye, Math.hypot(s.x - P.x, s.y - P.y));
    }
    if (capL) capL.textContent = (asHider ? "Hiding in spot " : "Seeker looking at spot ") + (i + 1);
    armed = true; stage.focus({ preventScroll: true });
    document.querySelector(".stagebox").scrollIntoView({ behavior: "smooth", block: "center" });
    kick();
  }
  function goPlace(x, y, f, yw, label) {
    setMode("walk"); crouchHeld = false; syncCrouch(); P.H = 1.7; P.x = x; P.y = y; P.f = f; P.vy = 0; P.eye = f + 1.6; yaw = yw; pitch = -0.05;
    hiders.forEach((h) => (h.visible = true));
    if (capL) capL.textContent = label;
    armed = true; stage.focus({ preventScroll: true });
    document.querySelector(".stagebox").scrollIntoView({ behavior: "smooth", block: "center" });
    kick();
  }
  document.addEventListener("click", (e) => {
    if (e.target.closest("#goPlay")) return goPlace(57.5, 37.2, 0, 0, "Playground · walk up the yellow ladder");
    if (e.target.closest("#goPlayTop")) return goPlace(57.5, 25.0, 3.0, Math.PI - 0.3, "Playground · top deck");
    const b = e.target.closest("[data-go]"); if (!b) return;
    goSpot(+b.dataset.go - 1, b.dataset.as === "hider");
  });

  // =====================================================================
  //  LOOP
  // =====================================================================
  function resize() {
    const w = stage.clientWidth, h = stage.clientHeight || w * 9 / 16;
    renderer.setSize(w, h, false); camera.aspect = w / h; camera.updateProjectionMatrix();
    if (composer) { const pr = renderer.getPixelRatio(); composer.setSize(w, h); if (bloom) bloom.resolution.set(w * pr, h * pr); }
  }
  window.addEventListener("resize", () => { resize(); kick(); });
  resize();
  let last = performance.now(), frames = 0, fpsT = last, running = false, visible = true, itD = 0;
  const io = new IntersectionObserver((es) => { visible = es[0].isIntersecting; if (visible) kick(); }, { threshold: 0.01 });
  io.observe(stage);
  function kick() { if (!awake && window.WH_READY) return; if (!running) { running = true; last = performance.now(); requestAnimationFrame(frame); } }
  // ---------- sound: all made live in the browser, no sound files ----------
  const SND = { on: true, ctx: null, acc: 0, px: null, py: 0, pf: 0, air: false, creakT: 0 };
  function sndStart() {
    if (!SND.on) return;
    if (SND.ctx) { if (SND.ctx.state === "suspended") SND.ctx.resume(); return; }
    const AC = window.AudioContext || window.webkitAudioContext; if (!AC) return;
    let a; try { a = SND.ctx = new AC(); } catch (e) { return; }
    const out = a.createGain(); out.gain.value = 0.9; out.connect(a.destination); SND.out = out;
    const mk = (f) => { const b = a.createBuffer(1, a.sampleRate * 2, a.sampleRate), d = b.getChannelData(0); let l = 0; for (let i = 0; i < d.length; i++) { const w = Math.random() * 2 - 1; d[i] = f ? (l = (l + 0.02 * w) / 1.02) * 3.5 : w; } return b; };
    SND.noise = mk(0); const brown = mk(1);
    const hs = a.createBufferSource(); hs.buffer = brown; hs.loop = true; const hl = a.createBiquadFilter(); hl.type = "lowpass"; hl.frequency.value = 200; const hg = a.createGain(); hg.gain.value = 0.06; hs.connect(hl); hl.connect(hg); hg.connect(out); hs.start();
    const o60 = a.createOscillator(); o60.frequency.value = 60; const g60 = a.createGain(); g60.gain.value = 0.01; o60.connect(g60); g60.connect(out); o60.start();
    const fz = a.createOscillator(); fz.type = "sawtooth"; fz.frequency.value = 120; const fl = a.createBiquadFilter(); fl.type = "lowpass"; fl.frequency.value = 320; const fg = a.createGain(); fg.gain.value = 0; fz.connect(fl); fl.connect(fg); fg.connect(out); fz.start(); SND.fridge = fg;
    SND.nextBeep = a.currentTime + 1.5; SND.nextPA = a.currentTime + 20;
  }
  function blip(f, t0, dur, vol, type, f2) { const a = SND.ctx, o = a.createOscillator(), g = a.createGain(); o.type = type || "sine"; o.frequency.setValueAtTime(f, t0); if (f2) o.frequency.exponentialRampToValueAtTime(f2, t0 + dur); g.gain.setValueAtTime(0.0001, t0); g.gain.exponentialRampToValueAtTime(vol, t0 + 0.012); g.gain.exponentialRampToValueAtTime(0.0001, t0 + dur); o.connect(g); g.connect(SND.out); o.start(t0); o.stop(t0 + dur + 0.05); }
  function hiss(t0, dur, vol, type, freq, q) { const a = SND.ctx, s = a.createBufferSource(), f = a.createBiquadFilter(), g = a.createGain(); s.buffer = SND.noise; f.type = type; f.frequency.value = freq; f.Q.value = q || 1; g.gain.setValueAtTime(vol, t0); g.gain.exponentialRampToValueAtTime(0.0001, t0 + dur); s.connect(f); f.connect(g); g.connect(SND.out); s.start(t0, Math.random() * 1.5); s.stop(t0 + dur + 0.05); }
  const PLAY_BOX = [49.5, 23.5, 66, 36.5];
  const surface = () => (P.f < 0.05 ? "floor" : (P.x > PLAY_BOX[0] && P.x < PLAY_BOX[2] && P.y > PLAY_BOX[1] && P.y < PLAY_BOX[3] ? "wood" : "metal"));
  function footstep(kind, hard) {
    const t = SND.ctx.currentTime, k = hard ? 1.5 : (keys.run ? 0.6 : 0.8);
    if (kind === "metal") { hiss(t, 0.1, 0.3 * k, "bandpass", 2600, 3); blip(560 + Math.random() * 120, t, 0.22, 0.05 * k, "triangle"); }
    else if (kind === "wood") { hiss(t, 0.07, 0.2 * k, "lowpass", 700, 1); blip(170, t, 0.09, 0.07 * k); }
    else hiss(t, 0.07, 0.09 * k, "bandpass", 800, 1);
  }
  function creak() { const t = SND.ctx.currentTime, a = SND.ctx, o = a.createOscillator(), f = a.createBiquadFilter(), g = a.createGain(); o.type = "sawtooth"; o.frequency.setValueAtTime(120, t); o.frequency.linearRampToValueAtTime(240, t + 0.35); o.frequency.linearRampToValueAtTime(160, t + 0.5); f.type = "bandpass"; f.frequency.value = 900; f.Q.value = 6; g.gain.setValueAtTime(0.0001, t); g.gain.exponentialRampToValueAtTime(0.09, t + 0.05); g.gain.exponentialRampToValueAtTime(0.0001, t + 0.55); o.connect(f); f.connect(g); g.connect(SND.out); o.start(t); o.stop(t + 0.6); }
  function squeak(vol) { const t = SND.ctx.currentTime; blip(850, t, 0.45, 0.035 * vol, "triangle", 1500); blip(1500, t + 0.25, 0.35, 0.025 * vol, "triangle", 1100); }
  const PA_LINES = ["Whoever is hiding in the hot tub, we can see your shoes.", "Mochi has woken up and is judging you.", "Free samples in aisle 6. They are gone now.", "Seeker, you have checked the shed four times. They are not in the shed.", "Seeker, you are getting colder. Much colder.", "Hiders, please stop giggling. We can hear you from the bakery.", "Will the person on top of the racks please come down. Just kidding, stay there.", "Reminder. The button in the break room says do not press. Do not press it.", "A rubber chicken has been reported at the checkouts. Do not make eye contact.", "Clean-up in aisle 4, please. Clean-up in aisle 4.", "Attention shoppers. Hide and seek starts in one minute.", "Price check on register 3.", "The store cat is asleep in the break room. Please let Mochi nap.", "Would the owner of a blue shopping cart please come to the front desk."];
  function pa() {
    const t = SND.ctx.currentTime; [659, 523, 392].forEach((f, i) => blip(f, t + i * 0.42, 1.1, 0.07, "triangle"));
    if (window.speechSynthesis && window.SpeechSynthesisUtterance) setTimeout(() => { if (!SND.on) return; try { const line = FUN.catSay || PA_LINES[Math.floor(Math.random() * PA_LINES.length)]; FUN.catSay = null; const u = new SpeechSynthesisUtterance(line); u.rate = 0.95; u.pitch = 0.9; u.volume = 0.7; speechSynthesis.speak(u); } catch (e) {} }, 1600);
  }
  function sndFrame(dt) {
    const a = SND.ctx; if (!a || !SND.on || a.state !== "running") return;
    const t = a.currentTime, walking = mode === "walk", px = walking ? P.x : 45, py = walking ? P.y : 30;
    // fridge buzz: louder the closer you are to the freezers or the dairy cooler
    const dF = Math.hypot(Math.max(0, px - 1), py < 22 ? 22 - py : py > 46 ? py - 46 : 0), dD = Math.hypot(px < 10 ? 0 : px - 10, py < 10 ? 10 - py : py > 20 ? py - 20 : 0);
    SND.fridge.gain.setTargetAtTime(0.06 / (1 + Math.min(dF, dD) ** 2 * 0.12), t, 0.2);
    if (t > SND.nextBeep) { const d = Math.hypot(Math.max(0, Math.abs(px - 29) - 15), Math.max(0, Math.abs(py - 52.5) - 2.5)), v = 0.07 / (1 + (d / 5) ** 2); if (v > 0.003) { blip(1850, t, 0.09, v); if (Math.random() < 0.4) blip(1850, t + 0.15, 0.09, v); } SND.nextBeep = t + 0.9 + Math.random() * 3.2; }
    if (t > SND.nextPA) { pa(); SND.nextPA = t + 75 + Math.random() * 45; }
    if (!walking) { SND.px = null; return; }
    if (SND.px === null) { SND.px = P.x; SND.py = P.y; SND.pf = P.f; SND.air = P.air; }
    const moved = Math.hypot(P.x - SND.px, P.y - SND.py), kind = surface();
    if (!P.air) { SND.acc += moved; if (SND.acc > (keys.run ? 2.0 : 1.7) * (P.H < 1 ? 0.55 : 1)) { SND.acc = 0; if (FUN.sneak > 3) { SND.pl = !SND.pl; blip(SND.pl ? 392 : 330, t, 0.12, 0.05, "triangle"); } else footstep(kind); } }
    if (SND.air && !P.air) footstep(kind, true);
    if (!P.air && P.f > SND.pf + 0.04 && kind === "metal" && t > SND.creakT) { creak(); SND.creakT = t + 0.9; }
    SND.px = P.x; SND.py = P.y; SND.pf = P.f; SND.air = P.air;
  }
  function setSound(on) {
    SND.on = on; const b = document.getElementById("snd"); if (b) { b.setAttribute("aria-pressed", on ? "true" : "false"); b.textContent = on ? "Sound: On" : "Sound: Off"; }
    if (on) sndStart(); else { if (SND.ctx) SND.ctx.suspend(); try { window.speechSynthesis && speechSynthesis.cancel(); } catch (e) {} }
  }
  document.addEventListener("click", (e) => { if (e.target.closest("#snd")) setSound(!SND.on); });
  ["pointerdown", "keydown"].forEach((ev) => document.addEventListener(ev, (e) => { if (e.target && e.target.closest && e.target.closest("#snd")) return; sndStart(); }, { passive: true }));
  // ---------- things that move ----------
  function liveFrame(dt, now) {
    const s = now / 1000;
    FANS.forEach((f) => (f.pv.rotation.y += dt * f.sp));
    SWINGS.forEach((w) => (w.pv.rotation.x = Math.sin(s * 1.7 + w.ph) * 0.32));
    adTex.offset.x = (s * 0.06) % 1;
    const near = mode === "walk" || mode === "tour";
    FZ.forEach((f) => { const tgt = near && P.x < 2.7 && Math.abs(P.y - f.cy) < 1.4 ? 0.62 : 0; f.o += (tgt - f.o) * Math.min(1, dt * (tgt > f.o ? 1.6 : 0.3)); f.m.material.opacity = f.o; f.m.visible = f.o > 0.01; });
    flick.t -= dt; if (flick.t <= 0) { flick.off = flick.off ? 0 : (Math.random() < 0.5 ? 1 : 0); flick.t = flick.off ? 0.04 + Math.random() * 0.12 : 0.3 + Math.random() * 3; }
    const lv = flick.off ? 0.12 : 1; flick.l.intensity = 1.4 * lv; flick.m.material.color.setRGB(lv, lv * 0.95, lv * 0.85);
    if (window.WH_CAT) window.WH_CAT.scale.y = 1 + Math.sin(s * 1.3) * 0.04;
    funFrame(dt, s);
    sndFrame(dt);
  }
  // ---------- round 12: the funny stuff, live ----------
  const sndOK = () => SND.ctx && SND.on && SND.ctx.state === "running";
  function honk() { const t = SND.ctx.currentTime; blip(520, t, 0.16, 0.12, "sawtooth", 380); blip(760, t + 0.14, 0.3, 0.12, "sawtooth", 300); }
  function meow() { const t = SND.ctx.currentTime; blip(620, t, 0.5, 0.09, "sawtooth", 380); blip(1240, t, 0.45, 0.03, "triangle", 760); }
  function trombone() { const t = SND.ctx.currentTime; [[294, 277], [277, 262], [262, 247], [247, 196]].forEach(([a, b], i) => blip(a, t + i * 0.45, i === 3 ? 1.2 : 0.42, 0.1, "sawtooth", b)); }
  function note(f, d, v, at) { blip(f, SND.ctx.currentTime + (at || 0), d, v, "triangle"); }
  function whee() { const t = SND.ctx.currentTime; blip(500, t, 0.9, 0.06, "sine", 1300); hiss(t, 0.9, 0.12, "bandpass", 1800, 0.8); }
  function splash() { const t = SND.ctx.currentTime; hiss(t, 0.7, 0.35, "bandpass", 1400, 0.6); hiss(t + 0.05, 0.9, 0.2, "highpass", 3000, 0.5); blip(180, t, 0.25, 0.1, "sine", 70); }
  function thump(v) { hiss(SND.ctx.currentTime + Math.random() * 0.5, 0.08, v, "lowpass", 300, 1); }
  let purr = null;
  function funFrame(dt, s) {
    const walking = mode === "walk", px = P.x, py = P.y, ok = sndOK(), moving = walking && (keys.f || keys.b || keys.l || keys.r);
    // Mochi: moves nap spot every few minutes, purrs when you are close, meows if you jump beside her
    const cat = window.WH_CAT;
    if (cat) {
      FUN.catT = (FUN.catT || 0) + dt; if (FUN.catI === undefined) FUN.catI = 0;
      if (FUN.catT > 150 && Math.hypot(px - CAT_SPOTS[FUN.catI][0], py - CAT_SPOTS[FUN.catI][1]) > 12) { FUN.catT = 0; FUN.catI = (FUN.catI + 1) % CAT_SPOTS.length; const c = CAT_SPOTS[FUN.catI]; cat.position.set(WX(c[0]), c[2], WZ(c[1])); FUN.catSay = "Mochi update. The store cat is now asleep in " + c[3] + "."; }
      const c = CAT_SPOTS[FUN.catI], d = walking ? Math.hypot(px - c[0], py - c[1]) : 99;
      if (ok) { if (!purr) { const a = SND.ctx, o = a.createOscillator(), lf = a.createOscillator(), lg = a.createGain(), f = a.createBiquadFilter(), g = a.createGain(); o.type = "sawtooth"; o.frequency.value = 26; lf.frequency.value = 1.6; lg.gain.value = 5; lf.connect(lg); lg.connect(o.frequency); f.type = "lowpass"; f.frequency.value = 260; g.gain.value = 0; o.connect(f); f.connect(g); g.connect(SND.out); o.start(); lf.start(); purr = g; }
        purr.gain.setTargetAtTime(d < 2.6 ? 0.16 * (1 - d / 2.6) : 0, SND.ctx.currentTime, 0.25);
        if (d < 2.4 && P.air && !FUN.meowed) { FUN.meowed = 1; meow(); } if (!P.air) FUN.meowed = 0; }
    }
    // rubber chicken
    const ch = FUN.chick; ch.cd -= dt; if (walking && ch.cd <= 0 && Math.hypot(px - ch.x, py - ch.y) < 0.95) { ch.cd = 1.6; ch.sq = 1; if (ok) honk(); }
    ch.sq = Math.max(0, ch.sq - dt * 2.5); ch.g.scale.set(1 + ch.sq * 0.35, 1 - ch.sq * 0.45, 1 + ch.sq * 0.35);
    // wobbly cart
    const ct = FUN.cart; if (walking && moving) { const d = Math.hypot(px - ct.x, py - ct.y); if (d < 0.8 && d > 0.01) { const sp = keys.run ? 5 : 3; ct.vx = (ct.x - px) / d * sp; ct.vy = (ct.y - py) / d * sp; } }
    const cs = Math.hypot(ct.vx, ct.vy);
    if (cs > 0.05) { const dr = Math.sin(s * 9) * 0.25 + 0.35, nx = ct.x + (ct.vx - ct.vy * dr) * dt, ny = ct.y + (ct.vy + ct.vx * dr) * dt;
      if (inBounds(nx, ny) && ny > 0.6 && !hitAt(nx, ny, 0, 1.0, null, 0.05)) { ct.x = nx; ct.y = ny; } else { ct.vx *= -0.4; ct.vy *= -0.4; if (ok) thump(0.25); }
      ct.yaw = Math.atan2(ct.vx, ct.vy) + Math.sin(s * 9) * 0.12; const k = Math.pow(0.25, dt); ct.vx *= k; ct.vy *= k;
      ct.g.position.set(WX(ct.x), 0, WZ(ct.y)); ct.g.rotation.y = ct.yaw; ct.sq -= dt; if (ok && ct.sq <= 0) { ct.sq = 0.28; blip(2100 + Math.random() * 300, SND.ctx.currentTime, 0.07, 0.02 * Math.min(1, cs / 2), "triangle", 2600); } }
    // toilet paper tower
    const tp = FUN.tp; tp.t += dt;
    if (tp.st === 0 && walking && moving && Math.hypot(px - tp.x, py - tp.y) < 0.95) { tp.st = 1; tp.t = 0; const fx = -Math.sin(yaw), fy = -Math.cos(yaw); tp.rolls.forEach((r) => { r.v = [fx * (1.5 + Math.random() * 2.5) + (Math.random() - 0.5) * 2, fy * (1.5 + Math.random() * 2.5) + (Math.random() - 0.5) * 2, 1 + Math.random() * 2.5]; r.sp = [(Math.random() - 0.5) * 8, (Math.random() - 0.5) * 8]; }); if (ok) for (let k = 0; k < 7; k++) thump(0.22); }
    if (tp.st === 1) { tp.rolls.forEach((r) => { r.v[2] -= 9.8 * dt; const nx = r.p[0] + r.v[0] * dt, ny = r.p[1] + r.v[1] * dt; if (inBounds(nx, ny) && !hitAt(nx, ny, 0, 0.3, null, 0.05)) { r.p[0] = nx; r.p[1] = ny; } else { r.v[0] *= -0.4; r.v[1] *= -0.4; } r.p[2] += r.v[2] * dt; if (r.p[2] < 0.11) { r.p[2] = 0.11; r.v[2] = Math.abs(r.v[2]) * 0.3; const k = Math.pow(0.12, dt); r.v[0] *= k; r.v[1] *= k; } r.r.position.set(WX(r.p[0]), r.p[2], WZ(r.p[1])); r.r.rotation.x += r.sp[0] * dt * Math.min(1, Math.hypot(r.v[0], r.v[1])); r.r.rotation.z += r.sp[1] * dt * Math.min(1, Math.hypot(r.v[0], r.v[1])); }); if (tp.t > 7 && Math.hypot(px - tp.x, py - tp.y) > 1.6) { tp.st = 2; tp.t = 0; } }
    if (tp.st === 2) { const k = Math.min(1, dt * 4); tp.rolls.forEach((r) => { for (let q = 0; q < 3; q++) r.p[q] += (r.h[q] - r.p[q]) * k; r.r.position.set(WX(r.p[0]), r.p[2], WZ(r.p[1])); r.r.rotation.x *= 1 - k; r.r.rotation.z *= 1 - k; }); if (tp.t > 1.6) { tp.rolls.forEach((r) => { r.p = r.h.slice(); r.r.position.set(WX(r.h[0]), r.h[2], WZ(r.h[1])); r.r.rotation.set(0, 0, 0); }); tp.st = 0; } }
    // DO NOT PRESS
    const bt = FUN.btn, bd = walking ? Math.hypot(px - bt.x, py - bt.y) : 99; if (bd > 1.6) bt.armed = true;
    if (bt.armed && bd < 0.85 && bt.on <= 0) { bt.armed = false; bt.on = 10; if (ok) trombone(); }
    if (bt.on > 0) { bt.on -= dt; bt.l.intensity = pretty ? 3.2 : 0; bt.l.color.setHSL((s * 0.9) % 1, 1, 0.55); bt.l.position.set(WX(61 + Math.sin(s * 2.3) * 2.5), 2.6, WZ(4.5 + Math.cos(s * 1.7) * 2.5)); bt.b.position.z = WZ(0.31); bt.b.material.color.setHSL((s * 2) % 1, 1, 0.55); if (bt.on <= 0) { bt.l.intensity = 0; bt.b.position.z = WZ(0.34); bt.b.material.color.setRGB(1, 0.03, 0.03); } }
    // vending machine
    const vd = FUN.vend, vdist = walking ? Math.hypot(px - vd.x, py - vd.y) : 99; vd.cd -= dt;
    if (vdist < 0.9 && !vd.near) { vd.near = true; if (ok) { const t = SND.ctx.currentTime; blip(2400, t, 0.08, 0.05, "triangle"); blip(3100, t + 0.07, 0.1, 0.04, "triangle"); hiss(t + 0.5, 0.12, 0.2, "lowpass", 250, 1); blip(160, t + 1.0, 0.5, 0.06, "sawtooth", 110); } } if (vdist > 1.6) vd.near = false;
    if (vdist < 1.2 && P.air && vd.cd <= 0 && vd.t < 0) { vd.cd = 4; vd.t = 0; if (ok) { hiss(SND.ctx.currentTime + 0.25, 0.1, 0.4, "lowpass", 400, 1); blip(900, SND.ctx.currentTime + 0.3, 0.2, 0.06, "triangle", 500); } }
    if (vd.t >= 0) { vd.t += dt; const z = Math.max(0.035, 0.45 - vd.t * vd.t * 4), roll = Math.max(0, vd.t - 0.33); vd.c.visible = true; vd.c.position.set(WX(59.1), z, WZ(1.12 + Math.min(0.9, roll * 1.2))); vd.c.rotation.x = roll * 8; if (vd.t > 30) { vd.t = -1; vd.c.visible = false; } }
    // Barry the bass
    const fi = FUN.fish; fi.cd -= dt; if (walking && fi.cd <= 0 && px > 77 && Math.abs(py - fi.y) < 1.6 && px < 79.6) { fi.cd = 9; fi.t = 2.2; if (ok) [[392, 0], [494, 0.25], [587, 0.5], [784, 0.8]].forEach(([f, at]) => blip(f, SND.ctx.currentTime + at, 0.4, 0.07, "sawtooth", f * 1.02)); }
    if (fi.t > 0) { fi.t -= dt; fi.g.rotation.y = Math.sin(s * 14) * 0.5 * Math.min(1, fi.t); } else fi.g.rotation.y = 0;
    // sneaking on tiptoe, the slide and the hot tub
    if (walking && P.H < 1 && moving) FUN.sneak = (FUN.sneak || 0) + dt; else FUN.sneak = 0;
    let onSlide = false; for (const z of (window.WH_SLIDES || [])) if (P.f > 0.3 && px > z.x1 - 0.05 && px < z.x2 + 0.05 && py > z.y1 - 0.05 && py < z.y2) onSlide = true;
    if (onSlide && !FUN.sl && ok && walking) whee(); FUN.sl = onSlide;
    const inTub = walking && py > 30.6 && py < 32.9 && ((px > 45.1 && px < 47.4) || (px > 49.1 && px < 51.4)) && P.f < 0.5 && P.f > 0.2;
    if (inTub && !FUN.tub && ok) splash(); FUN.tub = inTub;
  }
  function frame(now) {
    const dt = Math.min(0.05, (now - last) / 1000); last = now;
    // move
    if (GAME.owns()) GAME.drive(dt);
    else if (mode === "walk") {
      const turn = (keys.tl ? 1 : 0) - (keys.tr ? 1 : 0); yaw += turn * dt * 1.9;
      const fwd = (keys.f ? 1 : 0) - (keys.b ? 1 : 0), side = (keys.r ? 1 : 0) - (keys.l ? 1 : 0);
      if (fwd || side) {
        const sp = GAME.walkSpeed(keys.run ? 7 : 3.6) * (P.H < 1 ? 0.55 : 1) * dt;
        const fx = -Math.sin(yaw), fy = -Math.cos(yaw), rx = Math.cos(yaw), ry = -Math.sin(yaw);
        let mx = (fx * fwd + rx * side), my = (fy * fwd + ry * side); const l = Math.hypot(mx, my); mx = mx / l * sp; my = my / l * sp;
        const n = Math.ceil(sp / 0.12);
        for (let k = 0; k < n; k++) { if (!tryMove(P.x + mx / n, P.y + my / n)) { if (!tryMove(P.x + mx / n, P.y)) tryMove(P.x, P.y + my / n); } }
      }
      if (keys.jump) { jump(); keys.jump = 0; }
      physics(dt); keepSafe();
      camera.position.set(WX(P.x), P.eye, WZ(P.y)); camera.rotation.set(pitch, yaw, 0);
    } else if (mode === "tour") {
      tourD += dt * 3.3;
      const p = tourAt(tourD), q = tourAt(tourD + 3.5);
      P.x = p[0]; P.y = p[1]; P.f = p[2]; P.H = 1.7; P.eye = P.f + 1.6;
      const ty = Math.atan2(-(q[0] - p[0]), -(q[1] - p[1]));
      let d = ty - yaw; while (d > Math.PI) d -= Math.PI * 2; while (d < -Math.PI) d += Math.PI * 2; yaw += d * Math.min(1, dt * 2.2);
      pitch += ((q[2] - p[2]) * 0.15 - pitch) * Math.min(1, dt * 2);
      camera.position.set(WX(P.x), P.eye, WZ(P.y)); camera.rotation.set(pitch, yaw, 0);
    } else {
      orbit.a += dt * 0.04;
      const cx = 0, cz = WZ(25);
      camera.position.set(cx + Math.sin(orbit.a) * Math.cos(orbit.e) * orbit.r, Math.sin(orbit.e) * orbit.r, cz + Math.cos(orbit.a) * Math.cos(orbit.e) * orbit.r);
      camera.lookAt(cx, 0, cz);
    }
    // doors open when you walk up to them
    const ex = mode === "bird" ? -999 : P.x, ey = mode === "bird" ? -999 : P.y, ef = P.f;
    DOORS.forEach((d) => {
      const near = (Math.hypot(d.cx - ex, d.cy - ey) < (d.kind === "lid" ? 1.5 : 1.9) && Math.abs(d.z - ef) < 2.2) || GAME.nearDoor(d);
      const tgt = near ? 1 : 0; if (near && d.o < 0.05 && !d.sq) { d.sq = 1; if (SND.ctx && SND.on && SND.ctx.state === "running") squeak(d.kind === "lid" ? 0.6 : 1); } if (!near && d.o < 0.05) d.sq = 0; d.o += (tgt - d.o) * Math.min(1, dt * 5);
      if (d.kind === "lid") d.pv.rotation.x = -d.o * 1.15; else d.pv.rotation.y = d.rot * d.o * Math.PI * 0.48;
    });
    GAME.frame(dt, now); peopleFrame(dt, now);
    liveFrame(dt, now);
    if (shadowDirty) { renderer.shadowMap.needsUpdate = true; shadowDirty = false; }
    if (composer && pretty) composer.render(); else renderer.render(scene, camera);
    autoQuality(dt);
    drawMini();
    frames++; if (now - fpsT > 1000) { if (fpsEl) fpsEl.textContent = Math.round(frames * 1000 / (now - fpsT)); frames = 0; fpsT = now; }
    if (visible && !document.hidden && (awake || !window.WH_READY)) requestAnimationFrame(frame); else running = false;
  }
  document.addEventListener("visibilitychange", () => { if (!document.hidden) kick(); });

  // =====================================================================
  //  BLUEPRINT (drawn from this same 3D model, straight down)
  // =====================================================================
  const MAP = { x0: -1, x1: 91, y0: -13, y1: 61 };
  const mapC = document.getElementById("map") || Object.assign(document.createElement("canvas"), { width: 1200, height: 965 }), mini = document.getElementById("mini");
  let mapImg = null;
  function drawBlueprint() {
    if (!mapC) return;
    const W = mapC.width, H = mapC.height, sx = W / (MAP.x1 - MAP.x0);
    const px = (x) => (x - MAP.x0) * sx, py = (y) => (y - MAP.y0) * sx;
    const save = { ceil: G.ceil.visible, lid: G.lid.visible, upper: G.upper.visible, fx: G.fx.visible, fog: scene.fog };
    G.ceil.visible = false; G.lid.visible = false; G.upper.visible = false; G.fx.visible = false; pins.forEach((p) => (p.oldV = p.visible, p.visible = false)); scene.fog = null;
    const oc = new T.OrthographicCamera(-46, 46, 37, -37, 1, 80);
    oc.up.set(0, 0, -1); oc.position.set(0, 40, WZ(24)); oc.lookAt(0, 0, WZ(24));
    const off = document.createElement("canvas"); off.width = W; off.height = H;
    let r2;
    try { r2 = new T.WebGLRenderer({ canvas: off, antialias: true, preserveDrawingBuffer: true }); } catch (e) { r2 = null; }
    const g = mapC.getContext("2d");
    g.fillStyle = "#12152A"; g.fillRect(0, 0, W, H);
    if (r2) { r2.setPixelRatio(1); r2.setSize(W, H, false); r2.setClearColor(0x2b2e33); r2.render(scene, oc); g.drawImage(off, 0, 0); r2.dispose(); try { r2.forceContextLoss(); } catch (e) { } }
    G.ceil.visible = save.ceil; G.lid.visible = save.lid; G.upper.visible = save.upper; G.fx.visible = save.fx; scene.fog = save.fog; pins.forEach((p) => (p.visible = p.oldV));
    // soften it a little so labels read
    g.fillStyle = "rgba(11,13,26,.18)"; g.fillRect(0, 0, W, H);
    // mezzanine office outline (it's upstairs)
    g.setLineDash([8, 6]); g.strokeStyle = "#F5C04A"; g.lineWidth = 2; g.strokeRect(px(82), py(50), px(90) - px(82), py(60) - py(50)); g.setLineDash([]);
    const label = (t, x, y, size, col, align) => {
      g.font = `700 ${size || 15}px ${FONT}`; g.textAlign = align || "left"; g.textBaseline = "middle";
      const w = g.measureText(t).width, X = align === "center" ? px(x) - w / 2 : px(x);
      g.fillStyle = "rgba(11,13,26,.82)"; g.beginPath(); g.roundRect ? g.roundRect(X - 6, py(y) - (size || 15) * 0.75, w + 12, (size || 15) * 1.5, 6) : g.rect(X - 6, py(y) - (size || 15) * 0.75, w + 12, (size || 15) * 1.5); g.fill();
      g.fillStyle = col || "#ECEEFB"; g.fillText(t, X, py(y));
    };
    window.WH_LABELS.forEach((l) => label(l[0], l[1], l[2], l[3], l[4], "center"));
    mapImg = mapC;
  }
  function drawMini() {
    if (!mini || !mapImg) return;
    const g = mini.getContext("2d"), W = mini.width, H = mini.height, s = mapImg.width / (MAP.x1 - MAP.x0);
    const span = 34, sw = span * s, sh = sw * H / W;
    const MP = GAME.miniAt(); let cx = (MP[0] - MAP.x0) * s, cy = (MP[1] - MAP.y0) * s;
    const ocx = cx, ocy = cy;
    cx = Math.max(sw / 2, Math.min(mapImg.width - sw / 2, cx)); cy = Math.max(sh / 2, Math.min(mapImg.height - sh / 2, cy));
    if (mode === "bird") { g.drawImage(mapImg, 0, 0, W, H); return; }
    g.fillStyle = "#12152A"; g.fillRect(0, 0, W, H);
    g.drawImage(mapImg, cx - sw / 2, cy - sh / 2, sw, sh, 0, 0, W, H);
    g.save(); g.translate(W / 2 + (ocx - cx) * W / sw, H / 2 + (ocy - cy) * W / sw); g.rotate(-MP[2]);
    g.fillStyle = "rgba(63,224,232,.25)"; g.beginPath(); g.moveTo(0, 0); g.arc(0, 0, 26, -Math.PI / 2 - 0.6, -Math.PI / 2 + 0.6); g.closePath(); g.fill();
    g.fillStyle = "#3FE0E8"; g.beginPath(); g.moveTo(0, -8); g.lineTo(6, 6); g.lineTo(-6, 6); g.closePath(); g.fill();
    g.restore();
    GAME.mini(g, W, H, (x) => W / 2 + ((x - MAP.x0) * s - cx) * W / sw, (y) => H / 2 + ((y - MAP.y0) * s - cy) * W / sw);
  }

  // =====================================================================
  //  LINE-OF-SIGHT CHECK: can a seeker anywhere see the hider?
  // =====================================================================
  function seg(ax, ay, az, bx2, by, bz, o) {
    let t0 = 0, t1 = 1;
    const d = [bx2 - ax, by - ay, bz - az], a = [ax, ay, az], mn = [o.x1, o.y1, o.b], mx = [o.x2, o.y2, o.t];
    for (let k = 0; k < 3; k++) {
      if (Math.abs(d[k]) < 1e-9) { if (a[k] <= mn[k] || a[k] >= mx[k]) return false; }
      else { let ta = (mn[k] - a[k]) / d[k], tb = (mx[k] - a[k]) / d[k]; if (ta > tb) { const q = ta; ta = tb; tb = q; } if (ta > t0) t0 = ta; if (tb < t1) t1 = tb; if (t0 >= t1) return false; }
    }
    return t1 > 0.001 && t0 < 0.999;
  }
  // every place a player can reach (walking, climbing, crouching, jumping), found by flooding out from the entrance
  let REACHED = null;
  function reach(stepSz) {
    const S = stepSz || 0.25, JH = JUMP_V * JUMP_V / (2 * GRAV), seen = new Map(), q = [];
    const fitH = (x, y, f) => [1.7, 0.9, 0.6].find((H) => !hitAt(x, y, f, H, null, f + STEP)) || 0;
    const add = (x, y, f, from) => { const k = Math.round(x / S) + "," + Math.round(y / S) + "," + Math.round(f * 10); if (seen.has(k)) return; const h = fitH(x, y, f); if (!h) return; seen.set(k, [x, y, f, h, from]); q.push(k); };
    add(67.6, 57.2, 0);
    for (let qi = 0; qi < q.length; qi++) {
      const [x, y, f] = seen.get(q[qi]);
      for (const [dx, dy] of [[S, 0], [-S, 0], [0, S], [0, -S]]) {
        const nx = +(x + dx).toFixed(3), ny = +(y + dy).toFixed(3);
        if (!inBounds(nx, ny)) continue;
        for (const [up, jmp] of [[f + STEP, 0], [Math.min(f + STEP + JH, Math.max(f + STEP, 1.25)), 1]]) {
          const s2 = supportAt(nx, ny, f, up), f2 = Math.max(f, s2);
          if (hitAt(nx, ny, f2, 0.6, null, jmp ? up : f2 + STEP)) continue;
          add(nx, ny, s2, q[qi]);
        }
      }
    }
    return seen;
  }
  function viewers() {
    const out = [];
    for (let x = 0.6; x < 90; x += 1.2) for (let y = -12.2; y < 60; y += 1.2) {
      if (y < 0 && !(x > 12.8 && x < 15.2)) continue;
      if (hitAt(x, y, 0, 1.7)) continue;
      if (supportAt(x, y, 0) > 0.05) continue;
      out.push([x, y, 1.6]);
    }
    // every raised place a seeker can get to, standing or crouched
    if (!REACHED) REACHED = reach(0.25);
    const used = new Set();
    REACHED.forEach(([x, y, f, h]) => { if (f < 0.05) return; const k = Math.round(x / 0.8) + "," + Math.round(y / 0.8) + "," + Math.round(f * 4); if (used.has(k)) return; used.add(k); out.push([x, y, f + (h > 1 ? 1.6 : h > 0.7 ? 0.72 : 0.45)]); });
    return out;
  }
  function losCheck(i, openDoors) {
    const s = SPOTS[i], e = s.enc, V = viewers();
    const occ = OCC.filter((o) => !(openDoors && o.door === s.room && o.door))
      .map((o) => ({ o, d: Math.hypot((o.x1 + o.x2) / 2 - s.x, (o.y1 + o.y2) / 2 - s.y) })).sort((a, b) => a.d - b.d).map((q) => q.o);
    const sz = (s.s || 1), top = s.f + 0.78 * sz, mid = s.f + 0.45 * sz;
    const tg = [[s.x, s.y, top], [s.x, s.y, mid], [s.x + 0.2 * sz, s.y, mid], [s.x - 0.2 * sz, s.y, mid], [s.x, s.y + 0.2 * sz, mid], [s.x, s.y - 0.2 * sz, mid]];
    let n = 0, seen = 0; const where = [];
    for (const v of V) {
      if (v[0] > e[0] && v[0] < e[2] && v[1] > e[1] && v[1] < e[3] && v[2] > e[4] && v[2] < e[5]) continue;
      n++;
      let vis = false;
      for (const t of tg) { let blocked = false; for (const o of occ) { if (seg(v[0], v[1], v[2], t[0], t[1], t[2], o)) { blocked = true; break; } } if (!blocked) { vis = true; break; } }
      if (vis) { seen++; if (where.length < 6) where.push(v.map((q) => +q.toFixed(1))); }
    }
    return { n, seen, where };
  }
  function sim(path) {
    P.x = path[0][0]; P.y = path[0][1]; P.f = path[0][2] || 0; P.H = 1.7; P.vy = 0; crouchHeld = false;
    for (let i = 1; i < path.length; i++) {
      const [tx, ty] = path[i]; let guard = 0;
      while (Math.hypot(tx - P.x, ty - P.y) > 0.04 && guard++ < 5000) {
        const d = Math.hypot(tx - P.x, ty - P.y), st = Math.min(0.08, d);
        if (!tryMove(P.x + (tx - P.x) / d * st, P.y + (ty - P.y) / d * st)) return { ok: false, seg: i, at: [P.x, P.y, P.f, P.H].map((q) => +q.toFixed(2)) };
        physics(0.03);
      }
      for (let k = 0; k < 30; k++) physics(0.03);
    }
    return { ok: true, at: [P.x, P.y, P.f, P.H].map((q) => +q.toFixed(2)) };
  }
  window.WH = { GAME: () => GAME, reach, viewers, renderer, sun, scene, BX, sim, losCheck, goSpot, setMode, P, SPOTS, OCC, SOL, supportAt, hitAt, tryMove, step: (k, ms) => { keys[k] = 1; setTimeout(() => (keys[k] = 0), ms); }, get yaw() { return yaw; }, set yaw(v) { yaw = v; }, set pitch(v) { pitch = v; }, cam: camera, render: () => renderer.render(scene, camera) };

  // =====================================================================
  //  GAMES: hide and seek, prop hunt, kart race (preview of the Lobby place)
  //  Everything below runs inside the store's own scope, so it uses the same
  //  walking rules (tryMove, supportAt, hitAt), line of sight (OCC + seg) and sounds.
  // =====================================================================
  const $ = (id) => document.getElementById(id);
  const TAU = Math.PI * 2;
  const clamp = (v, a, b) => Math.max(a, Math.min(b, v));
  const angDiff = (a, b) => { let d = a - b; while (d > Math.PI) d -= TAU; while (d < -Math.PI) d += TAU; return d; };
  let rs = 20261216; const rr = () => { rs = (rs * 16807) % 2147483647; return (rs - 1) / 2147483646; };
  const pickR = (a) => a[Math.floor(rr() * a.length)];
  const shuffle = (a) => { for (let i = a.length - 1; i > 0; i--) { const j = Math.floor(rr() * (i + 1)); const q = a[i]; a[i] = a[j]; a[j] = q; } return a; };
  const fmt = (s) => { s = Math.max(0, s); const m = Math.floor(s / 60), r = Math.floor(s % 60); return m + ":" + String(r).padStart(2, "0"); };
  const fmtT = (s) => { const m = Math.floor(s / 60), r = s - m * 60; return m + ":" + (r < 10 ? "0" : "") + r.toFixed(1); };
  const OPT = { hsRole: "hide", phRole: "prop", laps: "2", diff: "normal", len: "180", eng: "normal" };
  const DIFF = { easy: { see: 15, fov: 0.85, sp: 2.9, run: 4.6, think: 0.45, n: 1 }, normal: { see: 22, fov: 1.05, sp: 3.4, run: 5.4, think: 0.25, n: 2 }, hard: { see: 28, fov: 1.2, sp: 3.8, run: 5.9, think: 0.15, n: 3 } };
  scene.add(camera);

  // ---------------------------------------------------------------------
  //  WALKING MAP for computer players: every reachable spot on a 25 cm grid,
  //  found with the same flood as the design page's "can they see me" check,
  //  but this time remembering which step leads where.
  // ---------------------------------------------------------------------
  const NAV = { n: 0 };
  function navBuild() {
    const S = 0.25, JH = JUMP_V * JUMP_V / (2 * GRAV);
    const idx = new Map(), X = [], Y = [], F = [], HH = [], E = [], q = [];
    const fitH = (x, y, f) => [1.7, 0.9, 0.6].find((H) => !hitAt(x, y, f, H, null, f + STEP)) || 0;
    const add = (x, y, f) => {
      const k = Math.round(x / S) + "," + Math.round(y / S) + "," + Math.round(f * 10); let i = idx.get(k);
      if (i !== undefined) return i; const h = fitH(x, y, f); if (!h) return -1;
      i = X.length; idx.set(k, i); X.push(x); Y.push(y); F.push(f); HH.push(h); E.push([]); q.push(i); return i;
    };
    add(67.6, 57.2, 0);
    for (let qi = 0; qi < q.length; qi++) {
      const i = q[qi], x = X[i], y = Y[i], f = F[i];
      for (const [dx, dy] of [[S, 0], [-S, 0], [0, S], [0, -S]]) {
        const nx = +(x + dx).toFixed(3), ny = +(y + dy).toFixed(3);
        if (!inBounds(nx, ny)) continue;
        for (const [up, jmp] of [[f + STEP, 0], [Math.min(f + STEP + JH, Math.max(f + STEP, 1.25)), 1]]) {
          const s2 = supportAt(nx, ny, f, up), f2 = Math.max(f, s2);
          if (hitAt(nx, ny, f2, 0.6, null, jmp ? up : f2 + STEP)) continue;
          const j = add(nx, ny, s2); if (j >= 0 && j !== i && E[i].indexOf(j) < 0) E[i].push(j);
        }
      }
    }
    const n = X.length; let tot = 0; E.forEach((e) => (tot += e.length));
    const off = new Int32Array(n + 1), adj = new Int32Array(tot); let p = 0;
    for (let i = 0; i < n; i++) { off[i] = p; for (const j of E[i]) adj[p++] = j; } off[n] = p;
    const cells = new Map(); for (let i = 0; i < n; i++) { const k = Math.floor(X[i]) * 1000 + Math.floor(Y[i] + 20); (cells.get(k) || cells.set(k, []).get(k)).push(i); }
    Object.assign(NAV, { n, X: Float32Array.from(X), Y: Float32Array.from(Y), F: Float32Array.from(F), H: Float32Array.from(HH), off, adj, cells,
      g: new Float32Array(n), from: new Int32Array(n), stamp: new Uint32Array(n), closed: new Uint32Array(n), run: 0 });
  }
  function navNear(x, y, f, maxD) {
    maxD = maxD || 1.5; let best = -1, bd = 1e9; const r = Math.ceil(maxD);
    for (let i = Math.floor(x) - r; i <= Math.floor(x) + r; i++) for (let j = Math.floor(y + 20) - r; j <= Math.floor(y + 20) + r; j++) {
      const c = NAV.cells.get(i * 1000 + j); if (!c) continue;
      for (const k of c) { const d = Math.hypot(NAV.X[k] - x, NAV.Y[k] - y) + Math.abs(NAV.F[k] - (f || 0)) * 1.5; if (d < bd) { bd = d; best = k; } }
    }
    return bd <= maxD ? best : -1;
  }
  function navPath(a, b) {
    if (a < 0 || b < 0) return null; if (a === b) return [a];
    const N = NAV, run = ++N.run, tx = N.X[b], ty = N.Y[b], tf = N.F[b], heap = [], hp = [];
    const push = (pri, v) => { heap.push(v); hp.push(pri); let i = heap.length - 1; while (i > 0) { const pa = (i - 1) >> 1; if (hp[pa] <= hp[i]) break; let t = heap[pa]; heap[pa] = heap[i]; heap[i] = t; t = hp[pa]; hp[pa] = hp[i]; hp[i] = t; i = pa; } };
    const pop = () => { const top = heap[0], lv = heap.pop(), lp = hp.pop(); if (heap.length) { heap[0] = lv; hp[0] = lp; let i = 0; for (;;) { const l = 2 * i + 1, r = l + 1; let m = i; if (l < heap.length && hp[l] < hp[m]) m = l; if (r < heap.length && hp[r] < hp[m]) m = r; if (m === i) break; let t = heap[m]; heap[m] = heap[i]; heap[i] = t; t = hp[m]; hp[m] = hp[i]; hp[i] = t; i = m; } } return top; };
    const H = (k) => Math.hypot(N.X[k] - tx, N.Y[k] - ty) + Math.abs(N.F[k] - tf);
    N.stamp[a] = run; N.g[a] = 0; N.from[a] = -1; push(H(a), a);
    let guard = 0;
    while (heap.length && guard++ < 90000) {
      const u = pop(); if (N.closed[u] === run) continue; N.closed[u] = run;
      if (u === b) { const out = []; for (let k = b; k >= 0; k = N.from[k]) out.push(k); return out.reverse(); }
      for (let e = N.off[u]; e < N.off[u + 1]; e++) {
        const v = N.adj[e]; if (N.closed[v] === run) continue;
        const df = N.F[v] - N.F[u], c = 0.25 * (N.H[v] < 1 ? 2.2 : 1) + (df > 0 ? df * 1.2 : 0) + (Math.abs(df) > 0.01 ? 0.3 : 0), ng = N.g[u] + c;
        if (N.stamp[v] !== run || ng < N.g[v]) { N.stamp[v] = run; N.g[v] = ng; N.from[v] = u; push(ng + H(v), v); }
      }
    }
    return null;
  }
  // straight runs on one floor become one step, so people walk smooth lines instead of a 25 cm staircase
  function navStraight(path, i, j) {
    const N = NAV, a = path[i], b = path[j], f = N.F[a];
    for (let k = i; k <= j; k++) { const v = path[k]; if (Math.abs(N.F[v] - f) > 0.02 || N.H[v] < 1.7) return false; }
    const L = Math.hypot(N.X[b] - N.X[a], N.Y[b] - N.Y[a]), n = Math.ceil(L / 0.15);
    for (let s = 1; s < n; s++) { const x = N.X[a] + (N.X[b] - N.X[a]) * s / n, y = N.Y[a] + (N.Y[b] - N.Y[a]) * s / n; if (hitAt(x, y, f, 1.7, null, f + 0.05) || Math.abs(supportAt(x, y, f, f + 0.05) - f) > 0.02) return false; }
    return true;
  }
  function navWay(path) {
    const N = NAV, out = [[N.X[path[0]], N.Y[path[0]], N.F[path[0]], N.H[path[0]]]]; let i = 0;
    while (i < path.length - 1) { let j = Math.min(path.length - 1, i + 56); for (; j > i + 1; j--) if (navStraight(path, i, j)) break; const k = path[j]; out.push([N.X[k], N.Y[k], N.F[k], N.H[k]]); i = j; }
    return out;
  }

  // ---------------------------------------------------------------------
  //  LINE OF SIGHT (same boxes as the design page's check; open doors let you see through)
  // ---------------------------------------------------------------------
  const openRooms = new Set();
  function losClear(ax, ay, az, bx2, by, bz) {
    const x1 = Math.min(ax, bx2), x2 = Math.max(ax, bx2), y1 = Math.min(ay, by), y2 = Math.max(ay, by), z1 = Math.min(az, bz), z2 = Math.max(az, bz);
    for (let i = 0; i < OCC.length; i++) {
      const o = OCC[i]; if (o.x2 < x1 || o.x1 > x2 || o.y2 < y1 || o.y1 > y2 || o.t < z1 || o.b > z2) continue;
      if (o.door && openRooms.has(o.door)) continue;
      if (seg(ax, ay, az, bx2, by, bz, o)) return false;
    }
    return true;
  }

  // ---------------------------------------------------------------------
  //  SOUND AT A PLACE: louder when close, panned left/right, softer through walls
  // ---------------------------------------------------------------------
  function ear() { const m = GAME.miniAt(); return { x: m[0], y: m[1], f: P.f, yaw: m[2] }; }
  function sAt(x, y, f) {
    const L = ear(), dx = x - L.x, dy = y - L.y, d = Math.hypot(dx, dy, (f || 0) - L.f);
    let vol = 1 / (1 + d * d * 0.01); if (d > 2 && !losClear(L.x, L.y, L.f + 1.5, x, y, (f || 0) + 0.6)) vol *= 0.55;
    const pan = d > 0.2 ? clamp((dx * Math.cos(L.yaw) - dy * Math.sin(L.yaw)) / d, -1, 1) * 0.85 : 0; return { vol, pan, d };
  }
  function tn(f, t0, dur, vol, type, f2, pan) {
    const a = SND.ctx, o = a.createOscillator(), g = a.createGain(); o.type = type || "sine"; o.frequency.setValueAtTime(f, t0); if (f2) o.frequency.exponentialRampToValueAtTime(f2, t0 + dur);
    g.gain.setValueAtTime(0.0001, t0); g.gain.exponentialRampToValueAtTime(Math.max(0.0002, vol), t0 + 0.012); g.gain.exponentialRampToValueAtTime(0.0001, t0 + dur);
    let last = g; if (pan && a.createStereoPanner) { const p = a.createStereoPanner(); p.pan.value = pan; g.connect(p); last = p; }
    o.connect(g); last.connect(SND.out); o.start(t0); o.stop(t0 + dur + 0.05);
  }
  const HORN_CURVE = (() => { const n = 1024, c = new Float32Array(n); for (let i = 0; i < n; i++) { const x = i / (n - 1) * 2 - 1; c[i] = Math.tanh(x * 3.2) / Math.tanh(3.2); } return c; })();
  function horn(t0, notes, dur, vol, pan, bell, bend) {
    const a = SND.ctx, mix = a.createGain(); mix.gain.value = 0.5;
    notes.forEach((fq, i) => { [0, 1].forEach((k) => { const o = a.createOscillator(); o.type = k ? "square" : "sawtooth"; o.frequency.setValueAtTime(fq * (k ? 1.004 : 1), t0); if (bend && bend !== 1) { o.frequency.linearRampToValueAtTime(fq * bend, t0 + dur * 0.5); o.frequency.linearRampToValueAtTime(fq * 0.97, t0 + dur); } o.connect(mix); o.start(t0); o.stop(t0 + dur + 0.08); }); });
    const sh = a.createWaveShaper(); sh.curve = HORN_CURVE; const bp = a.createBiquadFilter(); bp.type = "peaking"; bp.frequency.value = bell; bp.Q.value = 1.4; bp.gain.value = 9;
    const lp = a.createBiquadFilter(); lp.type = "lowpass"; lp.frequency.value = 4200; const g = a.createGain();
    g.gain.setValueAtTime(0.0001, t0); g.gain.exponentialRampToValueAtTime(vol, t0 + 0.018); g.gain.setValueAtTime(vol, t0 + dur - 0.05); g.gain.exponentialRampToValueAtTime(0.0001, t0 + dur + 0.04);
    mix.connect(sh); sh.connect(bp); bp.connect(lp); lp.connect(g); let last = g; if (pan && a.createStereoPanner) { const p = a.createStereoPanner(); p.pan.value = pan; g.connect(p); last = p; } last.connect(SND.out);
  }
  const SFX = {
    squeak(x, y, f) { if (!sndOK()) return; const s = sAt(x, y, f), t = SND.ctx.currentTime; tn(1150, t, 0.16, 0.22 * s.vol, "triangle", 1900, s.pan); tn(1900, t + 0.14, 0.2, 0.18 * s.vol, "triangle", 1250, s.pan); },
    // horns: two reedy notes a third apart through a soft clip and a "bell" filter, like a real horn
    honk(x, y, f, kind) { if (!sndOK()) return; const s = sAt(x, y, f), t = SND.ctx.currentTime, v = s.vol;
      if (kind === 3) { tn(180, t, 0.5, 0.25 * v, "sine", 520, s.pan); tn(520, t + 0.1, 0.4, 0.08 * v, "triangle", 260, s.pan); return; }   // boing (a dart hits store stuff)
      if (kind === 1) { horn(t, [300, 378], 0.42, 0.34 * v, s.pan, 1400, 1.06); return; }                                          // clown bulb horn: one long squeeze
      if (kind === 2) { horn(t, [233, 294, 349], 0.75, 0.3 * v, s.pan, 900, 1); return; }                                          // big truck air horn
      horn(t, [415, 523], 0.2, 0.32 * v, s.pan, 2000, 1); horn(t + 0.27, [415, 523], 0.34, 0.32 * v, s.pan, 2000, 1); },               // car horn: honk honk
    tag(good) { if (!sndOK()) return; const t = SND.ctx.currentTime; (good ? [523, 659, 784, 1047] : [392, 330, 262]).forEach((f, i) => tn(f, t + i * 0.09, 0.22, 0.12, "triangle")); },
    pop(x, y, f) { if (!sndOK()) return; const s = sAt(x, y, f), t = SND.ctx.currentTime; tn(900, t, 0.06, 0.25 * s.vol, "square", 200, s.pan); hiss(t, 0.18, 0.25 * s.vol, "bandpass", 2400, 0.7); },
    dart() { if (!sndOK()) return; const t = SND.ctx.currentTime; tn(300, t, 0.07, 0.15, "square", 90); hiss(t, 0.09, 0.2, "highpass", 2500, 0.6); },
    beep(hi) { if (!sndOK()) return; tn(hi ? 1320 : 660, SND.ctx.currentTime, hi ? 0.5 : 0.22, 0.13, "square"); },
    bump(v) { if (!sndOK()) return; const t = SND.ctx.currentTime; tn(140, t, 0.16, 0.12 * v, "sine", 60); hiss(t, 0.12, 0.22 * v, "lowpass", 700, 1); tn(2600, t, 0.08, 0.03 * v, "triangle", 2200); },
    boost() { if (!sndOK()) return; const t = SND.ctx.currentTime; tn(300, t, 0.5, 0.08, "sawtooth", 900); hiss(t, 0.5, 0.15, "bandpass", 1600, 0.8); },
    spin() { if (!sndOK()) return; const t = SND.ctx.currentTime; tn(1800, t, 0.7, 0.05, "triangle", 500); splash(); },
  };
  // the store PA reads out game news (same voice as the store jokes)
  let paBusy = 0;
  function paSay(line) {
    if (!sndOK() || paBusy > performance.now()) return; paBusy = performance.now() + 7000;
    const t = SND.ctx.currentTime; [659, 523].forEach((f, i) => tn(f, t + i * 0.32, 0.8, 0.06, "triangle"));
    if (window.speechSynthesis && window.SpeechSynthesisUtterance) setTimeout(() => { try { const u = new SpeechSynthesisUtterance(line); u.rate = 1.0; u.pitch = 1.05; u.volume = 0.8; speechSynthesis.speak(u); } catch (e) { } }, 650);
  }

  // ---------------------------------------------------------------------
  //  PEOPLE: Boardwalk Toy Blocks players with name tags
  // ---------------------------------------------------------------------
  function tagTex(text, col) {
    const c = document.createElement("canvas"); c.width = 320; c.height = 80; const g = c.getContext("2d");
    g.font = `700 40px ${FONT}`; const w = Math.min(310, g.measureText(text).width + 40);
    g.fillStyle = "rgba(11,13,26,.84)"; g.beginPath(); if (g.roundRect) g.roundRect(160 - w / 2, 8, w, 62, 31); else g.rect(160 - w / 2, 8, w, 62); g.fill();
    g.lineWidth = 5; g.strokeStyle = col; g.stroke(); g.fillStyle = "#fff"; g.textAlign = "center"; g.textBaseline = "middle"; g.fillText(text, 160, 41);
    const t = new T.CanvasTexture(c); t.encoding = T.sRGBEncoding; return t;
  }
  const RINGM = new T.MeshBasicMaterial({ color: 0xff5c8a, transparent: true, opacity: 0.75, side: T.DoubleSide, depthWrite: false, toneMapped: false });
  const RINGG = new T.RingGeometry(0.42, 0.55, 32);
  function mkPerson(name, col, seed, outfit) {
    const o = Object.assign(randomOutfit(seed), { top: col }, outfit || {});
    const g = blockPerson(o); g.scale.setScalar(1.08); G.fx.add(g);
    const tag = new T.Sprite(new T.SpriteMaterial({ map: tagTex(name, col), depthTest: true, transparent: true, toneMapped: false }));
    tag.scale.set(0.98, 0.245, 1); tag.position.y = 1.86; g.add(tag);
    const ring = new T.Mesh(RINGG, RINGM); ring.rotation.x = -Math.PI / 2; ring.position.y = 0.03; ring.visible = false; g.add(ring);
    g.userData.tag = tag; g.userData.ring = ring; return g;
  }
  const NAMES = [["Mia", "#C45BE0"], ["Leo", "#4AC37A"], ["Sam", "#E8794A"], ["Ava", "#3FA0D0"], ["Kai", "#E6C02A"], ["Zoe", "#FF6FA8"], ["Max", "#2A6FD6"], ["Ivy", "#2FB8A0"]];
  const BOTS = NAMES.map(([n, col], i) => {
    const g = mkPerson(n, col, i * 37 + 11); g.visible = false;
    return { i, n, col, g, x: 60, y: 55, f: 0, yaw: 0, yawT: 0, wp: null, wi: 0, sp: 3.4, runSp: 5.4, run: false, ph: rr() * 6, crouch: false, pose: "stand", t: 0, active: false };
  });
  // you, for the third-person games (cart race, and prop hunt before you turn into something)
  const ME = { n: "You", col: "#3FE0E8", g: mkPerson("You", "#3FE0E8", 4242, { girl: false, hair: "swoop", hairC: "#2a1a12", acc: "headphones", accC: "#3FE0E8", top: "#3FE0E8", topStyle: "hoodie", bottom: "#2a3a8a", bottomStyle: "pants", shoes: "#f4f1e8", skin: "#e9b48c" }), isMe: true };
  ME.g.visible = false; ME.g.userData.tag.visible = false; Object.assign(ME, { x: 0, y: 0, f: 0, yaw: 0, yawT: 0, ph: 0, i: 9, pose: "stand" });
  const dist3 = (a, b) => Math.hypot(a.x - b.x, a.y - b.y, (a.f - b.f) * 1.4);
  function botGo(b, x, y, f, run) {
    const a = navNear(b.x, b.y, b.f, 2), z = navNear(x, y, f || 0, 2.5); const p = navPath(a, z);
    if (!p) { b.wp = null; return false; } b.wp = navWay(p); b.wi = 1; b.run = !!run; return true;
  }
  function botStep(b, dt) {
    let moving = false;
    if (b.wp && b.wi < b.wp.length) {
      const w = b.wp[b.wi], dx = w[0] - b.x, dy = w[1] - b.y, d = Math.hypot(dx, dy);
      const low = w[3] < 1.7 || b.wp[b.wi - 1][3] < 1.7;
      const sp = (b.run ? b.runSp : b.sp) * (low ? 0.5 : 1) * dt;
      if (d <= sp) { b.x = w[0]; b.y = w[1]; b.f = w[2]; b.wi++; if (b.wi >= b.wp.length) b.wp = null; }
      else { b.f += (w[2] - b.f) * Math.min(1, sp / d); b.x += dx / d * sp; b.y += dy / d * sp; }
      if (d > 0.02) b.yawT = Math.atan2(dx, dy);
      b.crouch = low; moving = true;
    } else b.wp = null;
    b.yaw += angDiff(b.yawT, b.yaw) * Math.min(1, dt * 9);
    return moving;
  }
  function botPose(b, moving, dt, now) {
    const g = b.g, L = g.userData.limbs; let y = b.f;
    if (b.pose === "sit") { poseSit(g); y += 0.0; }
    else if (b.pose === "cover") { L.legs.forEach((l) => (l.rotation.x = 0)); L.arms.forEach((a) => (a.rotation.x = -2.55)); }
    else if (b.pose === "cheer") { L.legs.forEach((l) => (l.rotation.x = 0)); poseCheer(g, now / 1000 + b.i); y += Math.abs(Math.sin(now / 160 + b.i)) * 0.12; }
    else if (b.pose === "push") { b.ph += dt * b.pushSp; poseWalk(g, b.ph, b.pushSp > 0.5 ? 0.7 : 0); L.arms.forEach((a) => (a.rotation.x = -1.35)); }
    else if (b.pose === "ride") { L.legs.forEach((l) => (l.rotation.x = 0)); L.arms.forEach((a) => (a.rotation.x = -1.2)); }
    else if (b.pose === "aim") { if (moving) { b.ph += dt * 7.5; poseWalk(g, b.ph, 0.5); } else L.legs.forEach((l) => (l.rotation.x *= 0.8)); L.arms[1].rotation.x = -1.5; L.arms[0].rotation.x = -1.3; }
    else if (moving) { b.ph += dt * (b.run ? 11 : 7.5); poseWalk(g, b.ph, b.run ? 0.85 : 0.55); }
    else { L.legs.forEach((l) => (l.rotation.x *= 0.8)); L.arms.forEach((a) => (a.rotation.x *= 0.8)); }
    if ((b.crouch || b.pose === "hide") && b.pose !== "sit") { L.legs.forEach((l, k) => (l.rotation.x = -1.2 + (moving ? Math.sin(b.ph + k * Math.PI) * 0.3 : 0))); L.arms.forEach((a) => (a.rotation.x = moving ? -0.9 : -0.5)); y -= 0.33; }
    g.position.set(WX(b.x), y, WZ(b.y)); g.rotation.y = b.yaw;
  }
  function hideAllBots() { BOTS.forEach((b) => { b.active = false; b.g.visible = false; b.wp = null; b.g.userData.ring.visible = false; if (b.prop) { b.prop.visible = false; } if (b.cart) b.cart.g.visible = false; }); }
  function useBot(b, x, y, f, yw) {
    Object.assign(b, { active: true, x, y, f: f || 0, yaw: yw || 0, yawT: yw || 0, wp: null, out: false, pose: "stand", crouch: false, run: false, t: 0, role: "", seen: 0 });
    b.g.visible = true; b.g.userData.tag.visible = true; b.g.userData.ring.visible = false; b.g.userData.tag.material.map = b.tagDef || (b.tagDef = b.g.userData.tag.material.map); b.g.userData.tag.material.needsUpdate = true;
  }
  function itTag(b) { if (!b.tagIt) b.tagIt = tagTex(b.n + " · It", "#FF5C8A"); b.g.userData.tag.material.map = b.tagIt; b.g.userData.tag.material.needsUpdate = true; b.g.userData.ring.visible = true; }

  // ---------------------------------------------------------------------
  //  HUD helpers
  // ---------------------------------------------------------------------
  let toastT = 0, bigT = 0;
  function toast(t, kind, secs) { const e = $("toast"); e.textContent = t; e.className = "hud pill" + (kind ? " " + kind : ""); e.style.opacity = 1; toastT = secs || 2.8; }
  function big(t, sub, secs) { const e = $("big"); e.innerHTML = t + (sub ? `<small>${sub}</small>` : ""); e.style.opacity = 1; bigT = secs || 1.6; }
  function showHud(which) {
    ["clock", "roster", "race", "speedo", "bars", "itemBox"].forEach((id) => ($(id).hidden = !which.includes(id)));
    $("cross").style.display = which.includes("cross") ? "block" : "none"; $("enWrap").hidden = !which.includes("en"); $("stamWrap").hidden = !which.includes("stam");
  }
  function keysLine(html) { $("keys").innerHTML = html; }
  function rosterSet(title, rows) {
    $("rosterH").textContent = title;
    $("rosterL").innerHTML = rows.map((r) => `<div class="r ${r.cls || ""}"><i style="background:${r.col}"></i><span>${r.n}</span><em>${r.s || ""}</em></div>`).join("");
  }
  const prompt = (t) => { const e = $("prompt"); if (t) { e.textContent = t; e.style.display = "block"; } else e.style.display = "none"; };

  // ---------------------------------------------------------------------
  //  RUNNING: short sprints, so a seeker can catch you and you can't just outrun everyone
  // ---------------------------------------------------------------------
  const STAM = { v: 1, tired: false };
  function sprintSpeed(base) {
    if (base < 5) return base * (GM.walkMul || 1);
    if (STAM.tired || STAM.v <= 0) return 3.6 * (GM.walkMul || 1);
    return (GM.runSp || 6.4);
  }

  // ---------------------------------------------------------------------
  //  GAME STATE
  // ---------------------------------------------------------------------
  const GM = { game: null, t: 0, walkMul: 1, runSp: 6.4, ripples: [] };
  function endGame() {
    if (GM.game && GM.game.stop) GM.game.stop();
    GM.game = null; hideAllBots(); ME.g.visible = false; showHud([]); prompt("");
    $("blind").style.display = "none"; $("clock").hidden = true; crouchHeld = false; syncCrouch();
    raceGroup.visible = false; blaster.visible = false; meProp.visible = false;
    GM.walkMul = 1; GM.runSp = 6.4; GM.ripples = [];
    setBoards("GAMES TONIGHT", "Hide and seek · Prop hunt · Kart race");
  }
  function placeMe(x, y, f, yw) { P.x = x; P.y = y; P.f = f || 0; P.vy = 0; P.air = false; P.H = 1.7; P.eye = (f || 0) + 1.6; yaw = yw || 0; pitch = -0.04; setMode("walk"); }
  // live game boards over electronics
  const boardCanvas = GBOARDS.map(() => { const c = document.createElement("canvas"); c.width = 1024; c.height = 320; const t = new T.CanvasTexture(c); t.encoding = T.sRGBEncoding; return { c, t }; });
  let boardKey = "";
  function setBoards(a, b) {
    const k = a + "|" + b; if (k === boardKey) return; boardKey = k;
    GBOARDS.forEach((m, i) => {
      const { c, t } = boardCanvas[i], g = c.getContext("2d"); g.fillStyle = "#0b0d1a"; g.fillRect(0, 0, 1024, 320);
      g.fillStyle = "#3fe0e8"; g.textAlign = "center"; g.textBaseline = "middle"; let s = 112; g.font = `800 ${s}px ${FONT}`; while (g.measureText(a).width > 940 && s > 40) { s -= 6; g.font = `800 ${s}px ${FONT}`; }
      g.fillText(a, 512, 120); g.font = `600 46px ${FONT}`; g.globalAlpha = 0.85; g.fillText(b, 512, 250); g.globalAlpha = 1; t.needsUpdate = true;
      const mm = m && m.children && m.children[0]; if (mm && mm.material) { mm.material.map = t; mm.material.needsUpdate = true; }
    });
  }

  // =====================================================================
  //  HIDE AND SEEK
  // =====================================================================
  const HS_START = [67, 55.2], HS_COUNT = [[55.2, 54.6], [56.8, 54.6], [56, 55.6]], JAIL = [[3.2, 53.1], [5.6, 53.1], [8.0, 53.1], [3.2, 55.6], [5.6, 55.6], [8.0, 55.6], [3.2, 58.0], [5.6, 58.0]];
  let PLACES = [];   // where computer hiders go: the 16 spots + low places under things
  function buildPlaces() {
    PLACES = [];
    SPOTS.forEach((s, i) => { const k = navNear(s.x, s.y, s.f, 0.9); if (k >= 0) PLACES.push({ x: NAV.X[k], y: NAV.Y[k], f: NAV.F[k], spot: i, name: s.name, face: s.face || 0, good: 1 }); });
    // under tables, desks and counters: places only a crouching person fits
    const low = []; for (let i = 0; i < NAV.n; i++) if (NAV.H[i] < 1 && NAV.F[i] < 0.05 && NAV.Y[i] > 0.5) low.push(i);
    shuffle(low);
    const chosen = [];
    for (const k of low) {
      const x = NAV.X[k], y = NAV.Y[k];
      if (PLACES.some((p) => Math.hypot(p.x - x, p.y - y) < 4) || chosen.some((p) => Math.hypot(p.x - x, p.y - y) < 6)) continue;
      chosen.push({ x, y, f: 0, spot: -1, name: placeName(x, y), face: rr() * TAU, good: 0.5 });
      if (chosen.length >= 14) break;
    }
    PLACES.push(...chosen);
  }
  function placeName(x, y) {
    let best = "the store", bd = 1e9; window.WH_LABELS.forEach((l) => { const d = Math.hypot(l[1] - x, l[2] - y); if (d < bd) { bd = d; best = l[0]; } });
    return "under something near " + best.replace(/ \(.*\)/, "").toLowerCase();
  }
  function hiderPos(h) { return h.isMe ? { x: P.x, y: P.y, f: P.f, h: P.H } : { x: h.x, y: h.y, f: h.f, h: h.crouch || h.pose === "hide" ? 0.9 : 1.7 }; }
  // can seeker s see hider h right now?
  function canSee(s, h, range, fov) {
    const p = hiderPos(h), dx = p.x - s.x, dy = p.y - s.y, d = Math.hypot(dx, dy);
    if (d > range) return false;
    if (d > 2.2 && Math.abs(angDiff(Math.atan2(dx, dy), s.yaw)) > fov) return false;
    const ez = s.f + (s.crouch ? 0.8 : 1.55);
    const pts = [[p.x, p.y, p.f + (p.h > 1 ? 1.5 : 0.75)], [p.x, p.y, p.f + p.h * 0.45]];
    for (const q of pts) if (losClear(s.x, s.y, ez, q[0], q[1], q[2])) return true;
    return false;
  }
  const HS = {
    owns: () => false,
    start() {
      endGame(); GM.game = HS; rs = (Date.now() % 100000) + 7;
      const D = DIFF[OPT.diff], len = +OPT.len; this.D = D; this.len = len; this.count = len >= 300 ? 45 : 30; this.t = -this.count; this.over = false; this.squeakT = 75; this.hints = 3;
      this.role = OPT.hsRole; this.log = []; this.checked = new Map(); this.heard = [];
      GM.walkMul = 1; GM.runSp = 6.4;
      const nBots = 6; const bots = BOTS.slice(0, nBots); this.people = [];
      ME.out = false; ME.it = this.role === "seek"; ME.startIt = ME.it; ME.foundAt = null; ME.foundBy = null; this.people.push(ME);
      const seekers = this.role === "seek" ? 0 : (OPT.diff === "easy" ? 1 : 2);
      bots.forEach((b, i) => {
        if (i < seekers) { const c = HS_COUNT[i]; useBot(b, c[0], c[1], 0, Math.PI); b.it = true; itTag(b); b.pose = "cover"; }
        else { useBot(b, HS_START[0] + (i % 3) * 0.9 - 0.9, HS_START[1] + Math.floor(i / 3) * 0.9 - 0.4, 0, Math.PI); b.it = false; }
        b.startIt = !!b.it; b.sp = D.sp; b.runSp = D.run; b.foundAt = null; b.foundBy = null; b.plan = []; b.goal = null; b.chase = null; b.think = rr() * 0.3; b.look = 0; b.lost = 0;
        this.people.push(b);
      });
      // computer hiders pick their places and run there during the count
      const pool = shuffle(PLACES.filter((p) => p.spot >= 0)).concat(shuffle(PLACES.filter((p) => p.spot < 0)));
      const hiders = this.people.filter((p) => !p.isMe && !p.it);
      const goodShare = OPT.diff === "hard" ? 0.9 : OPT.diff === "easy" ? 0.45 : 0.7;
      hiders.forEach((b, k) => {
        const spots = pool.filter((p) => p.spot >= 0 && !hiders.some((o) => o.place === p)), lows = pool.filter((p) => p.spot < 0 && !hiders.some((o) => o.place === p));
        b.place = (rr() < goodShare && spots.length ? spots : lows.length ? lows : spots)[0];
        b.hidden = false;
        if (!botGo(b, b.place.x, b.place.y, b.place.f, true)) { b.wp = null; b.teleport = true; } else b.teleport = false;
      });
      if (this.role === "hide") { placeMe(HS_START[0], HS_START[1] + 0.8, 0, 0); toast("Run and hide! The seekers are counting.", "", 3.5); }
      else { placeMe(56, 55.8, 0, Math.PI); $("blind").style.display = "grid"; }
      showHud(["clock", "roster", "bars", "stam"]);
      keysLine(this.role === "seek" ? "<kbd>WASD</kbd> walk <kbd>Shift</kbd> sprint <kbd>C</kbd> crouch <kbd>Space</kbd> jump <kbd>H</kbd> hint <kbd>Tab</kbd> menu" : "<kbd>WASD</kbd> walk <kbd>Shift</kbd> sprint <kbd>C</kbd> crouch <kbd>Space</kbd> jump <kbd>Tab</kbd> menu");
      $("placeSub").textContent = "Hide and seek";
      this.roster();
    },
    stop() { $("blind").style.display = "none"; },
    seekers() { return this.people.filter((p) => p.it && !p.isMe); },
    left() { return this.people.filter((p) => !p.it && !p.out); },
    roster() {
      const rows = this.people.map((p) => ({ n: p.isMe ? "You" : p.n, col: p.isMe ? "#3FE0E8" : p.col, cls: p.it ? "it" : p.out ? "out" : "ok", s: p.it ? (p.foundAt != null ? "found " + fmt(p.foundAt) + ", seeking" : "seeking") : this.t < 0 ? "hiding" : "still hidden" }));
      rosterSet("Hiders left " + this.left().length + " of " + this.people.filter((p) => !p.startIt).length, rows);
    },
    found(h, by) {
      if (h.it) return; h.it = true; h.out = true; h.foundAt = Math.max(0, this.t); h.foundBy = by;
      const who = by.isMe ? "You" : by.n, where = h.isMe ? "" : (h.place ? " (" + (h.place.spot >= 0 ? h.place.name.toLowerCase() : h.place.name) + ")" : "");
      if (h.isMe) { big("Found!", (by.isMe ? "" : by.n) + " found you at " + fmt(h.foundAt) + ". Now you seek too.", 3); SFX.tag(false); ME.it = true; keysLine("<kbd>WASD</kbd> walk <kbd>Shift</kbd> sprint <kbd>C</kbd> crouch <kbd>H</kbd> hint <kbd>Tab</kbd> menu"); }
      else { toast((by.isMe ? "You found " : who + " found ") + h.n + where + "!", by.isMe ? "good" : "", 3); if (by.isMe) SFX.tag(true); else SFX.pop(h.x, h.y, h.f);
        h.pose = "stand"; h.crouch = false; h.hidden = false; itTag(h); h.plan = []; h.goal = null; h.chase = null; h.think = 1.2; h.lost = 0; h.look = 0.8; h.yawT = Math.atan2(by.x - h.x, by.y - h.y); }
      this.log.push(h);
      if (this.left().length === 0) this.finish(false);
      this.roster();
    },
    finish(timeUp) {
      if (this.over) return; this.over = true;
      const mine = !ME.it ? "You stayed hidden the whole round. Hiders win!" : this.role === "seek" ? (timeUp ? "Time's up. " + this.left().length + " stayed hidden." : "Everyone found in " + fmt(this.t) + "!") : "You were found by " + (ME.foundBy ? (ME.foundBy.isMe ? "you" : ME.foundBy.n) : "a seeker") + " at " + fmt(ME.foundAt) + ".";
      const rows = this.people.filter((p) => !p.startIt).map((p) => ({ n: p.isMe ? "You" : p.n, col: p.isMe ? "#3FE0E8" : p.col, s: p.out ? "found at " + fmt(p.foundAt) + " by " + (p.foundBy.isMe ? "you" : p.foundBy.n) + (p.place && !p.isMe ? ", " + (p.place.spot >= 0 ? p.place.name.toLowerCase() : p.place.name) : "") : "stayed hidden" + (p.place && !p.isMe ? ", " + (p.place.spot >= 0 ? p.place.name.toLowerCase() : p.place.name) : "") }));
      record("hs", this.role === "seek" ? this.left().length === 0 : !ME.it, 0);
      setTimeout(() => results(timeUp && this.left().length ? "Hiders win" : "Seekers win", mine, rows, () => HS.start()), 1400);
    },
    update(dt, now) {
      const D = this.D; this.t += dt;
      // the count
      if (this.t < 0) {
        const n = Math.ceil(-this.t);
        if (this.role === "seek") { $("blindN").textContent = n; $("blindP").textContent = "Eyes shut. Counting while everyone hides... (Enter skips the count)"; }
        $("clockT").textContent = "0:" + String(n).padStart(2, "0"); $("clockS").textContent = this.role === "seek" ? "You're It. Counting..." : "Seekers counting. Hide!";
        setBoards("COUNTING " + n, this.role === "seek" ? "Eyes shut, no peeking" : "Hiders, go hide!");
        if (this.lastN !== n && n <= 5) { this.lastN = n; SFX.beep(false); }
      } else if (!this.started) {
        this.started = true; this.lastN = -1; $("blind").style.display = "none";
        this.people.forEach((p) => { p.startIt = !!p.it; if (!p.isMe && p.it) p.pose = "stand"; });
        // anyone still on the way gets there now (they would have arrived in a real game)
        this.people.forEach((b) => { if (!b.isMe && !b.it) { if (b.wp || b.teleport) { b.x = b.place.x; b.y = b.place.y; b.f = b.place.f; b.wp = null; } this.settle(b); } });
        big(this.role === "seek" ? "Ready or not!" : "Here they come!", "", 1.6); SFX.beep(true); paSay(this.role === "seek" ? "Ready or not, here you come." : "Ready or not, here they come.");
        this.roster();
      } else {
        const left = this.len - this.t;
        $("clockT").textContent = fmt(left); $("clockS").textContent = (ME.it ? "Find them: " : "Stay hidden: ") + this.left().length + " hiding · squeak in " + Math.ceil(this.squeakT) + "s";
        setBoards("HIDERS LEFT: " + this.left().length, "Squeak in 0:" + String(Math.ceil(this.squeakT)).padStart(2, "0"));
        this.squeakT -= dt; if (this.squeakT <= 0) { this.squeakT = 75; this.squeakAll(); }
        if (left <= 0) { this.finish(true); }
      }
      // computer hiders
      this.people.forEach((b) => { if (b.isMe) return; if (!b.it) this.hider(b, dt, now); else if (this.t >= 0) this.seek(b, dt, now); else botPose(b, false, dt, now); });
      // you, as a seeker, find people by getting close with a clear view
      if (ME.it && this.t >= 0 && !this.over) this.meSeek(dt);
      // a seeker sees you: warn
      if (!ME.it && this.t >= 0) { const s = this.seekers().find((q) => q.chase === ME); prompt(s ? s.n + " sees you! Run!" : ""); } else prompt("");
      // ripples on the mini map fade
      GM.ripples = GM.ripples.filter((r) => (r.t -= dt) > 0);
    },
    settle(b) { b.hidden = true; b.pose = "hide"; b.yawT = b.yaw = b.place.face + Math.PI; },
    hider(b, dt, now) {
      if (b.flee) { const mv = botStep(b, dt); if (!b.wp) { b.flee = false; b.place = b.fleeTo; this.settle(b); } botPose(b, mv, dt, now); return; }
      if (!b.hidden) { const mv = botStep(b, dt); if (!b.wp && this.t > -this.count + 0.5 && !b.teleport) this.settle(b); botPose(b, mv, dt, now); b.g.userData.tag.visible = true; return; }
      b.g.userData.tag.visible = false; botPose(b, false, dt, now);
    },
    squeakAll() {
      this.left().forEach((h) => {
        const p = hiderPos(h); SFX.squeak(p.x, p.y, p.f);
        if (ME.it) GM.ripples.push({ x: p.x + (rr() - 0.5) * 6, y: p.y + (rr() - 0.5) * 6, t: 4, col: "#FFD84A" });
        this.seekers().forEach((s) => { const d = Math.hypot(p.x - s.x, p.y - s.y), hear = OPT.diff === "hard" ? 34 : OPT.diff === "easy" ? 14 : 24; if (d < hear) s.heard = { x: p.x + (rr() - 0.5) * 4, y: p.y + (rr() - 0.5) * 4, f: p.f }; });
      });
      if (!ME.it) toast("Squeak! Every hider just squeaked.", "", 2.2); else toast("Squeak! Listen... (yellow rings on the map)", "", 2.4);
    },
    nextGoal(s) {
      if (s.heard) { const h = s.heard; s.heard = null; let best = null, bd = 1e9; PLACES.forEach((p) => { const d = Math.hypot(p.x - h.x, p.y - h.y) + Math.abs(p.f - h.f) * 3; if (d < bd) { bd = d; best = p; } }); if (best && bd < 9) return best; }
      const now = this.t, D = this.D, others = this.seekers().filter((o) => o !== s && o.goal).map((o) => o.goal);
      const cand = PLACES.filter((p) => !others.includes(p) && !(this.checked.get(p) > now - 70));
      if (!cand.length) { const k = Math.floor(rr() * NAV.n); return { x: NAV.X[k], y: NAV.Y[k], f: NAV.F[k], wander: 1 }; }
      // nearest first, with some randomness (easy seekers wander more)
      cand.sort((a, b) => Math.hypot(a.x - s.x, a.y - s.y) + Math.abs(a.f) * 4 - Math.hypot(b.x - s.x, b.y - s.y) - Math.abs(b.f) * 4);
      // pick one of the nearest few at random, and sometimes just sweep the open floor (easy seekers wander more)
      const k = Math.min(cand.length - 1, Math.floor(rr() * (OPT.diff === "easy" ? 10 : OPT.diff === "hard" ? 3 : 6)));
      if (rr() < (OPT.diff === "easy" ? 0.4 : OPT.diff === "hard" ? 0.1 : 0.25)) { for (let i = 0; i < 20; i++) { const q = Math.floor(rr() * NAV.n); if (NAV.F[q] < 0.05 && NAV.H[q] > 1 && NAV.Y[q] > 11) return { x: NAV.X[q], y: NAV.Y[q], f: 0, wander: 1 }; } }
      return cand[k];
    },
    seek(s, dt, now) {
      const D = this.D; let mv = false;
      s.think -= dt;
      if (s.think <= 0) {
        s.think = D.think;
        // look for hiders
        const tgts = this.people.filter((h) => !h.it && !h.out);
        let seen = null; for (const h of tgts) if (canSee(s, h, D.see, D.fov)) { seen = h; break; }
        if (seen) { if (s.chase !== seen) { s.chase = seen; s.repath = 0; if (seen.isMe) toast(s.n + " spotted you!", "bad", 1.8); } s.lost = 0; s.last = hiderPos(seen); }
        else if (s.chase) s.lost += D.think;
      }
      if (s.chase) {
        const h = s.chase, p = hiderPos(h);
        if (h.it) { s.chase = null; }
        else {
          const d = Math.hypot(p.x - s.x, p.y - s.y), dz = Math.abs(p.f - s.f);
          if (d < 1.05 && dz < 1.2) { this.found(h, s); s.chase = null; s.wp = null; s.look = 0.6; }
          else {
            s.repath -= dt; if (s.repath <= 0) { s.repath = h.isMe ? 0.4 : 0.8; if (!botGo(s, p.x, p.y, p.f, true)) s.wp = null; }
            if (!s.wp && d < 2.5) { const dd = Math.max(0.01, d), st = s.runSp * dt; const nx = s.x + (p.x - s.x) / dd * st, ny = s.y + (p.y - s.y) / dd * st; if (!hitAt(nx, ny, s.f, 1.7, null, s.f + STEP)) { s.x = nx; s.y = ny; } s.yawT = Math.atan2(p.x - s.x, p.y - s.y); mv = true; }
            if (s.lost > (OPT.diff === "hard" ? 5 : 3)) { s.chase = null; s.heard = s.last; s.wp = null; }
          }
        }
        mv = botStep(s, dt) || mv; botPose(s, mv, dt, now); return;
      }
      if (s.look > 0) { s.look -= dt; s.yawT = s.yaw + Math.sin(now / 300 + s.i) * 0.9; s.yaw += angDiff(s.yawT, s.yaw) * Math.min(1, dt * 3); botPose(s, false, dt, now); return; }
      if (!s.wp) {
        if (s.goal) { if (!s.goal.wander) this.checked.set(s.goal, this.t); s.goal = null; s.look = 0.9 + rr() * 0.6; }
        else { s.goal = this.nextGoal(s); if (!botGo(s, s.goal.x, s.goal.y, s.goal.f, false)) { this.checked.set(s.goal, this.t); s.goal = null; s.look = 0.2; } }
      }
      mv = botStep(s, dt); s.run = false; botPose(s, mv, dt, now);
    },
    meSeek(dt) {
      const eye = P.f + P.eye - P.f;
      for (const h of this.people) {
        if (h.isMe || h.it || h.out) continue;
        const dx = h.x - P.x, dy = h.y - P.y, d = Math.hypot(dx, dy), dz = Math.abs(h.f - P.f);
        if (d > 18) { h.seenT = 0; continue; }
        if (d < 1.3 && dz < 1.0) { this.found(h, ME); continue; }   // close enough to touch: found, even round a corner
        const hz = h.f + (h.crouch || h.pose === "hide" ? 0.75 : 1.4), clear = losClear(P.x, P.y, P.eye, h.x, h.y, hz) || losClear(P.x, P.y, P.eye, h.x, h.y, h.f + 0.45);
        if (!clear) { h.seenT = 0; continue; }
        if ((d < 2.4 && dz < 1.3) || (h.flee && d < 1.4)) { this.found(h, ME); continue; }
        const inView = Math.abs(angDiff(Math.atan2(-dx, -dy), yaw)) < 0.5;
        if (inView && !h.flee) { h.seenT = (h.seenT || 0) + dt;
          const willRun = OPT.diff === "hard" ? 1 : OPT.diff === "normal" ? 0.5 : 0;
          if (h.seenT > 0.35 && h.hidden && d > 3) { h.seenT = -99; if (rr() < willRun) this.bolt(h); else h.stay = 1; }
        }
      }
      if (keys.hint) { keys.hint = 0; this.hint(); }
    },
    bolt(h) {
      const far = PLACES.filter((p) => !this.people.some((o) => o.place === p) && Math.hypot(p.x - P.x, p.y - P.y) > 12);
      const to = far.length ? far[Math.floor(rr() * Math.min(5, far.length))] : null; if (!to) return;
      if (botGo(h, to.x, to.y, to.f, true)) { h.flee = true; h.fleeTo = to; h.hidden = false; h.pose = "stand"; h.g.userData.tag.visible = true; toast(h.n + " saw you and ran for it! Tag them!", "bad", 2.6); SFX.honk(h.x, h.y, h.f, 1); }
    },
    hint() {
      if (this.hints <= 0) { toast("No hints left this round.", "bad"); return; }
      const hs = this.people.filter((h) => !h.it && !h.isMe); if (!hs.length) return; this.hints--;
      let d = 1e9; hs.forEach((h) => (d = Math.min(d, Math.hypot(h.x - P.x, h.y - P.y) + Math.abs(h.f - P.f) * 2)));
      toast((d < 7 ? "Hot! Someone is really close." : d < 15 ? "Warm. Someone is nearby." : d < 28 ? "Cool. Keep looking." : "Cold. Nobody near here.") + " (" + this.hints + " hints left)", d < 15 ? "good" : "", 3);
    },
    mini(g, mx, my) {
      const dot = (x, y, col, r) => { g.fillStyle = col; g.beginPath(); g.arc(mx(x), my(y), r || 5, 0, TAU); g.fill(); };
      this.people.forEach((p) => { if (p.isMe) return;
        if (p.it) { const d = Math.hypot(p.x - P.x, p.y - P.y); if (ME.it || d < 12 || p.chase === ME) dot(p.x, p.y, "#FF5C8A", 5); }
        else if (!ME.it && p.out) dot(p.x, p.y, "#8E94B8", 4); });
      GM.ripples.forEach((r) => { g.strokeStyle = r.col; g.globalAlpha = Math.min(1, r.t / 1.5); g.lineWidth = 3; g.beginPath(); g.arc(mx(r.x), my(r.y), 10 + (4 - r.t) * 9, 0, TAU); g.stroke(); g.globalAlpha = 1; });
    },
  };

  // =====================================================================
  //  PROP HUNT: store things you can turn into
  // =====================================================================
  // one merged, vertex-coloured mesh per kind of thing (cheap: one draw call per kind for all the real ones)
  function partsGeo(parts) {
    const pos = [], nor = [], col = [], c = new T.Color(), m4 = new T.Matrix4(), eu = new T.Euler(), q = new T.Quaternion(), sc = new T.Vector3();
    parts.forEach(([geo, hex, x, y, z, sx, sy, sz, rx, ry, rz]) => {
      const g = geo.clone().toNonIndexed ? geo.clone().toNonIndexed() : geo.clone(); eu.set(rx || 0, ry || 0, rz || 0); q.setFromEuler(eu); sc.set(sx || 1, sy || 1, sz || 1); m4.compose(new T.Vector3(x, y, z), q, sc); g.applyMatrix4(m4);
      c.set(hex); const p = g.attributes.position.array, n = g.attributes.normal.array; for (let i = 0; i < p.length; i += 3) { pos.push(p[i], p[i + 1], p[i + 2]); nor.push(n[i], n[i + 1], n[i + 2]); col.push(c.r, c.g, c.b); } g.dispose();
    });
    const g = new T.BufferGeometry(); g.setAttribute("position", new T.Float32BufferAttribute(pos, 3)); g.setAttribute("normal", new T.Float32BufferAttribute(nor, 3)); g.setAttribute("color", new T.Float32BufferAttribute(col, 3)); g.computeBoundingSphere(); g.computeBoundingBox(); return g;
  }
  const QB = new T.BoxGeometry(1, 1, 1), QC = new T.CylinderGeometry(0.5, 0.5, 1, 18), QS = new T.SphereGeometry(0.5, 18, 12), QK = new T.ConeGeometry(0.5, 1, 18);
  const PROP_M = new T.MeshStandardMaterial({ vertexColors: true, roughness: 0.62, metalness: 0.02, envMapIntensity: 0.4 });
  const KINDS = {
    box: { name: "a cardboard box", h: 0.46, r: 0.34, geo: partsGeo([[QB, "#b8895a", 0, 0.23, 0, 0.62, 0.46, 0.48], [QB, "#d8c49a", 0, 0.461, 0, 0.62, 0.004, 0.08], [QB, "#d8c49a", 0, 0.23, 0.241, 0.08, 0.46, 0.004], [QB, "#2b3138", 0.16, 0.3, 0.2405, 0.2, 0.08, 0.002]]) },
    tp: { name: "a 12-pack of toilet paper", h: 0.44, r: 0.3, geo: partsGeo([[QB, "#f4f4f2", 0, 0.22, 0, 0.5, 0.44, 0.38], [QB, "#2f6db5", 0, 0.26, 0, 0.505, 0.12, 0.385], [QB, "#ffffff", 0, 0.32, 0.193, 0.2, 0.05, 0.002], ...[-0.17, 0, 0.17].map((x) => [QC, "#e8e8e6", x, 0.441, 0, 0.13, 0.002, 0.13])]) },
    cone: { name: "a wet floor cone", h: 0.62, r: 0.22, geo: partsGeo([[QK, "#ff7a1a", 0, 0.33, 0, 0.32, 0.58, 0.32], [QC, "#ffffff", 0, 0.33, 0, 0.24, 0.08, 0.24], [QB, "#1f2329", 0, 0.02, 0, 0.42, 0.04, 0.42]]) },
    melon: { name: "a watermelon", h: 0.3, r: 0.25, geo: partsGeo([[QS, "#2e6b2e", 0, 0.15, 0, 0.42, 0.3, 0.3], [QS, "#5f9e47", 0, 0.15, 0, 0.425, 0.24, 0.305], [QS, "#2e6b2e", 0, 0.15, 0, 0.43, 0.14, 0.31], [QC, "#6a4e34", 0.215, 0.15, 0, 0.02, 0.05, 0.02, 0, 0, Math.PI / 2]]) },
    jug: { name: "a big water jug", h: 0.5, r: 0.18, geo: partsGeo([[QC, "#7fc4ee", 0, 0.2, 0, 0.3, 0.4, 0.3], [QC, "#a9dcf8", 0, 0.42, 0, 0.18, 0.08, 0.18], [QC, "#2f6db5", 0, 0.48, 0, 0.11, 0.05, 0.11], [QB, "#ffffff", 0, 0.2, 0.15, 0.16, 0.12, 0.004]]) },
    bin: { name: "a trash can", h: 0.68, r: 0.27, geo: partsGeo([[QC, "#6d737c", 0, 0.32, 0, 0.48, 0.64, 0.48], [QC, "#4b5058", 0, 0.66, 0, 0.52, 0.05, 0.52], [QB, "#30353d", 0, 0.7, 0, 0.18, 0.04, 0.05]]) },
    plant: { name: "a potted plant", h: 0.9, r: 0.24, geo: partsGeo([[QC, "#b5653a", 0, 0.16, 0, 0.36, 0.32, 0.36], [QC, "#5b3d2a", 0, 0.31, 0, 0.32, 0.02, 0.32], [QS, "#3f8a3f", 0, 0.55, 0, 0.46, 0.42, 0.46], [QS, "#4fa04a", 0.1, 0.74, 0.05, 0.3, 0.3, 0.3], [QS, "#367a36", -0.1, 0.68, -0.06, 0.3, 0.26, 0.3]]) },
    gnome: { name: "a garden gnome", h: 0.62, r: 0.16, geo: partsGeo([[QC, "#2a5fb0", 0, 0.16, 0, 0.26, 0.3, 0.26], [QS, "#f2c9a0", 0, 0.38, 0, 0.17, 0.17, 0.17], [QK, "#d42a2a", 0, 0.54, 0, 0.2, 0.26, 0.2], [QK, "#f4f1e8", 0, 0.29, 0.06, 0.16, 0.16, 0.08, Math.PI, 0, 0], [QB, "#3a2a22", 0, 0.02, 0, 0.26, 0.04, 0.26]]) },
    ball: { name: "a beach ball", h: 0.44, r: 0.22, geo: partsGeo([[QS, "#ffffff", 0, 0.22, 0, 0.44, 0.44, 0.44], [QS, "#e33a3a", 0, 0.22, 0, 0.445, 0.445, 0.12], [QS, "#2a6fd6", 0, 0.22, 0, 0.12, 0.445, 0.445], [QS, "#ffd84a", 0, 0.22, 0, 0.445, 0.12, 0.445]]) },
    cooler: { name: "a picnic cooler", h: 0.42, r: 0.34, geo: partsGeo([[QB, "#c8202c", 0, 0.17, 0, 0.62, 0.34, 0.4], [QB, "#f4f4f2", 0, 0.37, 0, 0.64, 0.07, 0.42], [QB, "#30353d", 0, 0.43, 0, 0.3, 0.03, 0.05]]) },
    chicken: { name: "a rubber chicken", h: 0.24, r: 0.26, geo: partsGeo([[QS, "#ffd23f", 0, 0.1, 0, 0.18, 0.16, 0.46], [QS, "#ffd23f", 0, 0.16, 0.22, 0.12, 0.13, 0.12], [QK, "#ff7a1a", 0, 0.16, 0.31, 0.04, 0.08, 0.04, Math.PI / 2, 0, 0], [QB, "#c8202c", 0, 0.24, 0.22, 0.02, 0.05, 0.06]]) },
  };
  const KIND_IDS = Object.keys(KINDS);
  // which things belong where (props that don't fit their area look suspicious to hunters)
  function zoneOf(x, y) {
    if (y < 23.5) return "back"; if (y > 46.5) return "front";
    if (x < 41.5) return "grocery"; if (x < 61) return "seasonal"; return "household";
  }
  const ZONE_KINDS = { grocery: ["melon", "jug", "box", "box", "melon"], seasonal: ["plant", "gnome", "ball", "cooler", "plant"], household: ["tp", "box", "bin", "tp", "cooler"], back: ["box", "melon", "jug", "cooler", "box"], front: ["box", "bin", "cone", "tp", "cooler"] };
  const DECOYS = [];   // {k, x, y, f, yaw, inst, i}
  let DECOY_MESH = {};
  function nearSolid(x, y) { for (const [dx, dy] of [[0.5, 0], [-0.5, 0], [0, 0.5], [0, -0.5]]) if (hitAt(x + dx, y + dy, 0, 1.0, null, 0.05)) return true; return false; }
  function buildDecoys() {
    const cand = [];
    for (let i = 0; i < NAV.n; i += 3) {
      const x = NAV.X[i], y = NAV.Y[i];
      if (NAV.F[i] > 0.02 || NAV.H[i] < 1.7 || y < 11 || y > 58.5 || x < 1 || x > 81) continue;
      if (onCourse(x, y, 2.4)) continue;
      if (SPOTS.some((s) => Math.hypot(s.x - x, s.y - y) < 2 || Math.hypot(s.see[0] - x, s.see[1] - y) < 1.2)) continue;
      if (DOORS.some((d) => Math.hypot(d.cx - x, d.cy - y) < 1.8)) continue;
      if (x > 54 && x < 72 && y > 50) continue;   // keep the entrance and the cart corral clear
      if (!nearSolid(x, y)) continue;
      cand.push([x, y]);
    }
    shuffle(cand);
    const per = {}; KIND_IDS.forEach((k) => (per[k] = []));
    for (const [x, y] of cand) {
      if (DECOYS.length >= 170) break;
      if (DECOYS.some((d) => Math.hypot(d.x - x, d.y - y) < 1.5)) continue;
      const z = zoneOf(x, y), k = DECOYS.length % 47 === 5 ? "chicken" : pickR(ZONE_KINDS[z]);
      const d = { k, x, y, f: 0, yaw: Math.floor(rr() * 4) * Math.PI / 2 + (rr() - 0.5) * 0.3, i: per[k].length, boing: 0 }; per[k].push(d); DECOYS.push(d);
    }
    // a few small stacks: boxes on boxes look like real store stock
    const m4 = new T.Matrix4(), q = new T.Quaternion(), e = new T.Euler(), one = new T.Vector3(1, 1, 1);
    KIND_IDS.forEach((k) => {
      const list = per[k]; if (!list.length) return;
      const im = new T.InstancedMesh(KINDS[k].geo, PROP_M, list.length); im.castShadow = true; im.receiveShadow = true; im.userData.kind = k;
      list.forEach((d, i) => { e.set(0, d.yaw, 0); q.setFromEuler(e); m4.compose(new T.Vector3(WX(d.x), 0, WZ(d.y)), q, one); im.setMatrixAt(i, m4); d.inst = im; });
      im.instanceMatrix.needsUpdate = true; G.main.add(im); DECOY_MESH[k] = im;
    });
    shadowDirty = true;
  }
  function decoyMatrix(d, s) { const m4 = new T.Matrix4(), q = new T.Quaternion().setFromEuler(new T.Euler(0, d.yaw, 0)); m4.compose(new T.Vector3(WX(d.x), 0, WZ(d.y)), q, new T.Vector3(1 + s * 0.25, 1 - s * 0.35, 1 + s * 0.25)); d.inst.setMatrixAt(d.i, m4); d.inst.instanceMatrix.needsUpdate = true; }
  // your own prop + the foam dart popper you hold as a hunter
  const meProp = new T.Mesh(KINDS.box.geo, PROP_M); meProp.visible = false; meProp.castShadow = true; G.fx.add(meProp);
  const blaster = new T.Group();
  { const o = (geo, c, x, y, z, sx, sy, sz, rx) => { const m = new T.Mesh(geo, new T.MeshStandardMaterial({ color: c, roughness: 0.5 })); m.position.set(x, y, z); m.scale.set(sx, sy, sz); if (rx) m.rotation.x = rx; blaster.add(m); return m; };
    o(QB, "#ff7a1a", 0, 0, 0, 0.07, 0.08, 0.3); o(QC, "#2a6fd6", 0, 0.02, -0.2, 0.05, 0.14, 0.05, Math.PI / 2); o(QB, "#ffd84a", 0, -0.08, 0.07, 0.05, 0.12, 0.06, 0.3); o(QB, "#2a6fd6", 0, 0.05, 0.02, 0.03, 0.03, 0.18); }
  blaster.position.set(0.22, -0.2, -0.45); blaster.visible = false; camera.add(blaster);
  const DARTS = []; const DART_G = partsGeo([[QC, "#2a6fd6", 0, 0, 0, 0.03, 0.12, 0.03, Math.PI / 2], [QC, "#ff7a1a", 0, 0, -0.07, 0.034, 0.03, 0.034, Math.PI / 2]]);
  function dartFly(from, to, hitSomething) { const m = new T.Mesh(DART_G, PROP_M); m.position.copy(from); m.lookAt(to); G.fx.add(m); DARTS.push({ m, from: from.clone(), to: to.clone(), t: 0, stay: hitSomething ? 5 : 0.3 }); }
  // little confetti puff when a prop is found
  const PUFF = []; const PUFF_G = new T.BoxGeometry(0.06, 0.06, 0.06);
  function puff(x, y, f) { for (let i = 0; i < 26; i++) { const m = new T.Mesh(PUFF_G, lam(pickR(["#ff5c8a", "#ffd84a", "#3fe0e8", "#6ff0a0", "#ffffff"]))); m.position.set(WX(x), f + 0.4, WZ(y)); G.fx.add(m); PUFF.push({ m, v: [(rr() - 0.5) * 4, 2 + rr() * 3, (rr() - 0.5) * 4], t: 1.2 + rr() * 0.5 }); } }
  const PH = {
    owns: () => PH.role === "prop" && !PH.over && GM.game === PH,
    start() {
      endGame(); GM.game = PH; rs = (Date.now() % 100000) + 3;
      const D = DIFF[OPT.diff]; this.D = D; this.len = +OPT.len; this.t = -30; this.over = false; this.role = OPT.phRole; this.honkT = 45; this.score = 0; this.started = false; this.darts = 100;
      this.people = []; ME.out = false; ME.kind = null; ME.hunter = OPT.phRole === "hunt"; this.people.push(ME);
      const hunters = this.role === "hunt" ? 0 : D.n, bots = BOTS.slice(0, this.role === "hunt" ? 6 : hunters + 4);
      bots.forEach((b, i) => {
        if (i < hunters) { const c = HS_COUNT[i]; useBot(b, c[0], c[1], 0, Math.PI); b.hunter = true; itTag(b); b.pose = "cover"; b.darts = 100; b.susp = 0; b.shootT = 3 + rr() * 3; b.plan = null; b.look = 0; b.sp = D.sp; b.runSp = D.run; }
        else { b.hunter = false; b.out = false; useBot(b, 64 + i * 0.8, 55.4, 0, 0); b.g.visible = false; b.kind = null; b.honkT = 20 + rr() * 30; b.fid = 8 + rr() * 10; }
        this.people.push(b);
      });
      if (this.role === "prop") { placeMe(66.5, 54, 0, 0); ME.g.visible = true; meProp.visible = false; this.locked = false; this.moved = 0; this.camD = 3.4; this.camP = 0.35; toast("Look at something and press E to turn into it. You have 30 seconds!", "", 4); GM.walkMul = 0.85; GM.runSp = 5.2; }
      else { placeMe(56, 55.8, 0, Math.PI); $("blind").style.display = "grid"; blaster.visible = true; GM.walkMul = 1; GM.runSp = 6.4; }
      showHud(this.role === "hunt" ? ["clock", "roster", "bars", "cross", "en", "stam"] : ["clock", "roster", "bars", "stam"]);
      keysLine(this.role === "hunt" ? "<kbd>WASD</kbd> walk <kbd>Shift</kbd> sprint · click = foam dart · <kbd>Tab</kbd> menu" : "<kbd>WASD</kbd> move <kbd>E</kbd> become what you look at <kbd>R</kbd> lock still <kbd>Q</kbd> honk <kbd>Space</kbd> jump <kbd>Tab</kbd> menu");
      $("placeSub").textContent = "Prop hunt"; this.roster();
    },
    stop() { blaster.visible = false; meProp.visible = false; ME.g.visible = false; $("blind").style.display = "none"; },
    props() { return this.people.filter((p) => !p.hunter); },
    left() { return this.props().filter((p) => !p.out); },
    roster() {
      const rows = this.people.map((p) => ({ n: p.isMe ? "You" : p.n, col: p.isMe ? "#3FE0E8" : p.col, cls: p.hunter ? "it" : p.out ? "out" : "ok", s: p.hunter ? (p.isMe ? "you · " + this.darts + " darts" : "hunter · " + p.darts + " darts") : p.out ? "found " + fmt(p.foundAt) : p.isMe ? (p.kind ? KINDS[p.kind].name : "not hidden yet!") : this.t < 0 ? "hiding" : "a mystery" }));
      rosterSet("Props left " + this.left().length + " of " + this.props().length, rows);
    },
    become(k) {
      ME.kind = k; meProp.geometry = KINDS[k].geo; meProp.visible = true; ME.g.visible = false; crouchHeld = true; syncCrouch();
      toast("You're " + KINDS[k].name + "! Press R to lock still.", "good", 2.5); SFX.pop(P.x, P.y, P.f); puff(P.x, P.y, P.f); this.roster();
    },
    found(h, by) {
      if (h.out) return; h.out = true; h.foundAt = Math.max(0, this.t);
      puff(h.isMe ? P.x : h.x, h.isMe ? P.y : h.y, h.isMe ? P.f : h.f); SFX.pop(h.isMe ? P.x : h.x, h.isMe ? P.y : h.y, 0);
      if (h.isMe) { big("Popped!", (by ? by.n : "A hunter") + " got you at " + fmt(h.foundAt) + ". You were " + (ME.kind ? KINDS[ME.kind].name : "not hidden yet") + ".", 3); meProp.visible = false; ME.g.visible = true; crouchHeld = false; syncCrouch(); setTimeout(() => this.finish(false), 1800); }
      else { toast((by && by.isMe ? "Got " : by ? by.n + " got " : "Found ") + h.n + "! " + (h.isMe ? "" : "They were " + KINDS[h.kind].name + "."), by && by.isMe ? "good" : "", 3); if (h.prop) h.prop.visible = false; h.g.visible = true; h.g.userData.tag.visible = true; h.pose = "stand"; botGo(h, JAIL[h.i % JAIL.length][0], JAIL[h.i % JAIL.length][1], 0, false); h.toJail = true; }
      if (this.left().length === 0) this.finish(false);
      this.roster();
    },
    finish(timeUp) {
      if (this.over) return; this.over = true;
      const meWin = this.role === "prop" ? !ME.out : this.left().length === 0;
      const msg = this.role === "prop" ? (ME.out ? "Popped at " + fmt(ME.foundAt) + ". Score " + Math.round(this.score) + "." : "You lasted the whole round as " + (ME.kind ? KINDS[ME.kind].name : "yourself") + "! Score " + Math.round(this.score + 100) + ".") : (meWin ? "You found every prop with " + this.darts + " darts left!" : (this.darts <= 0 ? "Out of darts. " : "Time's up. ") + this.left().length + " props were never found.");
      const rows = this.props().map((p) => ({ n: p.isMe ? "You" : p.n, col: p.isMe ? "#3FE0E8" : p.col, s: (p.kind ? KINDS[p.kind].name : "nothing") + " · " + (p.out ? "found at " + fmt(p.foundAt) : "never found") }));
      record("ph", meWin, 0);
      setTimeout(() => results(meWin ? (this.role === "prop" ? "Props win" : "Hunters win") : (this.role === "prop" ? "Hunters win" : "Props win"), msg, rows, () => PH.start()), 1300);
    },
    update(dt, now) {
      this.t += dt;
      if (this.t < 0) {
        const n = Math.ceil(-this.t); $("clockT").textContent = "0:" + String(n).padStart(2, "0");
        $("clockS").textContent = this.role === "hunt" ? "Hunters wait. Props are hiding..." : ME.kind ? "Hunters come out in " + n + "s" : "Turn into something! (E)";
        if (this.role === "hunt") { $("blindN").textContent = n; $("blindP").textContent = "Eyes shut while the props hide... (Enter skips)"; }
        setBoards("PROPS HIDING " + n, "Hunters, eyes shut");
        if (this.lastN !== n && n <= 5) { this.lastN = n; SFX.beep(false); }
      } else if (!this.started) {
        this.started = true; $("blind").style.display = "none"; SFX.beep(true);
        this.people.forEach((b) => { if (b.isMe) return; if (b.hunter) b.pose = "aim"; else this.hideBot(b); });
        if (this.role === "prop" && !ME.kind) { toast("You didn't pick anything! You're a person in a store full of hunters...", "bad", 3); }
        big(this.role === "hunt" ? "Hunt!" : "Here come the hunters!", "", 1.6); paSay(this.role === "hunt" ? "Attention shoppers. Something in this store is not what it seems." : "Attention shoppers. Hunters are in the store.");
        this.roster();
      } else {
        const left = this.len - this.t; $("clockT").textContent = fmt(left);
        $("clockS").textContent = this.role === "prop" ? (ME.out ? "Popped" : (this.locked ? "Locked still · " : "") + "honk in " + Math.ceil(this.honkT) + "s") : this.left().length + " props left · " + this.darts + " darts";
        setBoards("PROPS LEFT: " + this.left().length, "Something here is not a " + pickName(now));
        if (left <= 0) this.finish(true);
        if (this.role === "prop" && !ME.out) { this.score += dt; this.honkT -= dt; if (this.honkT <= 0) this.honk(true); }
      }
      // you as a prop: E turns you into the thing in the middle of the screen
      if (this.role === "prop" && !ME.out) {
        const k = this.lookKind(); prompt(k && !this.over ? "E: become " + KINDS[k.k].name : "");
        if (keys.use) { keys.use = 0; if (k) this.become(k.k); }
        if (keys.lock) { keys.lock = 0; if (ME.kind) { this.locked = !this.locked; toast(this.locked ? "Locked still. Hunters can't tell you apart now... unless you move." : "Unlocked. Careful, moving gives you away.", "", 2.2); } else toast("Turn into something first (E).", "bad"); }
        if (keys.taunt) { keys.taunt = 0; if (this.t >= 0) this.honk(false); }
      }
      if (this.role === "hunt" && keys.shoot) { keys.shoot = 0; if (this.t >= 0 && !this.over) this.shoot(); }
      this.people.forEach((b) => { if (b.isMe) return; if (b.hunter) { if (this.t >= 0) this.hunt(b, dt, now); else botPose(b, false, dt, now); } else this.propBot(b, dt, now); });
      // your person / your prop in third person
      if (this.role === "prop") { const g = ME.kind && !ME.out ? meProp : ME.g; g.position.set(WX(P.x), P.f + (ME.kind ? 0 : 0), WZ(P.y)); if (!ME.kind || ME.out) { ME.g.rotation.y = this.face; ME.g.visible = true; const L = ME.g.userData.limbs; const mv = this.moved > 0.05; if (mv) { this.ph = (this.ph || 0) + dt * 8; poseWalk(ME.g, this.ph, 0.55); } else L.legs.forEach((l) => (l.rotation.x *= 0.8)); } else meProp.rotation.y = this.face; }
      this.fx(dt);
      GM.ripples = GM.ripples.filter((r) => (r.t -= dt) > 0);
    },
    fx(dt) {
      for (let i = DARTS.length - 1; i >= 0; i--) { const d = DARTS[i]; d.t += dt; const u = Math.min(1, d.t / 0.12); d.m.position.lerpVectors(d.from, d.to, u); if (d.t > 0.12 + d.stay) { G.fx.remove(d.m); DARTS.splice(i, 1); } }
      for (let i = PUFF.length - 1; i >= 0; i--) { const p = PUFF[i]; p.t -= dt; p.v[1] -= 9 * dt; p.m.position.x += p.v[0] * dt; p.m.position.y = Math.max(0.03, p.m.position.y + p.v[1] * dt); p.m.position.z += p.v[2] * dt; p.m.rotation.x += dt * 8; if (p.t <= 0) { G.fx.remove(p.m); PUFF.splice(i, 1); } }
      DECOYS.forEach((d) => { if (d.boing > 0) { d.boing = Math.max(0, d.boing - dt * 2.2); decoyMatrix(d, Math.sin(d.boing * 14) * d.boing); } });
    },
    // the thing in the middle of the screen, within 4 m
    lookKind() {
      if (this.locked) return null;
      const rc = new T.Raycaster(); rc.setFromCamera({ x: 0, y: 0 }, camera); rc.far = 7;
      const hits = rc.intersectObjects(Object.values(DECOY_MESH).concat(this.people.filter((p) => p.prop && p.prop.visible && !p.out).map((p) => p.prop)), false);
      const h = hits.find((q) => q.object !== meProp); if (!h) return null;
      const k = h.object.userData.kind || h.object.userData.botKind; const wx = h.point.x + 45, wy = h.point.z + 30;
      if (Math.hypot(wx - P.x, wy - P.y) > 4) return null; return { k };
    },
    honk(auto) {
      if (this.honkCD > performance.now()) return; this.honkCD = performance.now() + 4000;
      const kind = Math.floor(rr() * 3); SFX.honk(P.x, P.y, P.f, kind); this.honkT = 45;
      if (!auto) { this.score += 10; toast("Honk! +10 points", "good", 1.6); } else toast("You honked! (every prop must, every 45 seconds)", "", 2);
      this.people.forEach((h) => { if (h.hunter && !h.isMe && Math.hypot(h.x - P.x, h.y - P.y) < (OPT.diff === "hard" ? 34 : 24)) h.heard = { x: P.x + (rr() - 0.5) * 6, y: P.y + (rr() - 0.5) * 6 }; });
    },
    hideBot(b) {
      // copy a real thing nearby, so the prop blends in
      for (let tries = 0; tries < 40; tries++) {
        const d = pickR(DECOYS); if (this.people.some((o) => o !== b && o.near === d)) continue;
        const a = rr() * TAU, r = 0.8 + rr() * 1.1, x = d.x + Math.sin(a) * r, y = d.y + Math.cos(a) * r;
        const k = navNear(x, y, 0, 0.3); if (k < 0 || NAV.F[k] > 0.02 || NAV.H[k] < 1.7) continue;
        if (DECOYS.some((q) => Math.hypot(q.x - NAV.X[k], q.y - NAV.Y[k]) < 0.65) || this.people.some((o) => o !== b && !o.hunter && Math.hypot((o.isMe ? P.x : o.x) - NAV.X[k], (o.isMe ? P.y : o.y) - NAV.Y[k]) < 6)) continue;
        if (Math.hypot(NAV.X[k] - 56, NAV.Y[k] - 55) < 9) continue;
        const kind = rr() < (OPT.diff === "easy" ? 0.55 : OPT.diff === "hard" ? 0.95 : 0.8) ? d.k : pickR(KIND_IDS.filter((q) => q !== "chicken"));
        b.near = d; b.kind = kind; b.x = NAV.X[k]; b.y = NAV.Y[k]; b.f = 0; b.yaw = Math.floor(rr() * 4) * Math.PI / 2 + (rr() - 0.5) * 0.4;
        if (!b.prop) { b.prop = new T.Mesh(KINDS[kind].geo, PROP_M); b.prop.castShadow = true; G.fx.add(b.prop); }
        b.prop.geometry = KINDS[kind].geo; b.prop.userData.botKind = kind; b.prop.userData.bot = b; b.prop.visible = true; b.g.visible = false;
        b.prop.position.set(WX(b.x), 0, WZ(b.y)); b.prop.rotation.y = b.yaw; b.wig = 0; return;
      }
    },
    propBot(b, dt, now) {
      if (b.toJail) { const mv = botStep(b, dt); if (!b.wp) { b.toJail = false; b.pose = "cheer"; } botPose(b, mv, dt, now); return; }
      if (b.out) { botPose(b, false, dt, now); return; }
      if (!b.prop || !b.prop.visible) return;
      if (this.t < 0) return;
      // honk every 45 seconds
      b.honkT -= dt; if (b.honkT <= 0) { b.honkT = 45; SFX.honk(b.x, b.y, b.f, b.i % 3); if (this.role === "hunt") GM.ripples.push({ x: b.x + (rr() - 0.5) * 4, y: b.y + (rr() - 0.5) * 4, t: 3, col: "#FFD84A" }); }
      // fidget: when nobody is looking, sometimes shuffle a little; a nervous wiggle can give them away
      b.fid -= dt;
      if (b.fid <= 0) {
        b.fid = 10 + rr() * 12; const dx = b.x - P.x, dy = b.y - P.y, d = Math.hypot(dx, dy), looking = this.role === "hunt" && d < 14 && Math.abs(angDiff(Math.atan2(-dx, -dy), yaw)) < 0.7;
        if (!looking && rr() < 0.3) this.hideBot(b);
        else if (rr() < (OPT.diff === "easy" ? 0.5 : 0.25)) b.wig = 0.6;
      }
      if (b.wig > 0) { b.wig -= dt; b.prop.rotation.y = b.yaw + Math.sin(b.wig * 30) * 0.12 * b.wig; b.prop.position.y = Math.abs(Math.sin(b.wig * 18)) * 0.05; } else { b.prop.rotation.y = b.yaw; b.prop.position.y = 0; }
    },
    hunt(h, dt, now) {
      const D = this.D; let mv = false;
      if (h.darts <= 0) { h.pose = "stand"; botPose(h, false, dt, now); return; }
      // watch the player prop
      h.think = (h.think || 0) - dt;
      if (h.think <= 0 && this.role === "prop" && !ME.out) {
        h.think = 0.2;
        if (canSee(h, ME, 16, 1.0)) {
          const odd = !ME.kind ? 6 : ME.kind === "chicken" ? 1.4 : ZONE_KINDS[zoneOf(P.x, P.y)].includes(ME.kind) ? 0.12 : 0.6;
          const moving = this.moved > 0.08 ? (this.moved > 2.5 ? 4 : 2.2) : 0;
          const d = Math.hypot(P.x - h.x, P.y - h.y);
          h.susp += 0.2 * (moving + odd) * (d < 6 ? 1.6 : 1) * (OPT.diff === "hard" ? 1.4 : OPT.diff === "easy" ? 0.6 : 1);
          h.yawT = Math.atan2(P.x - h.x, P.y - h.y);
          if (h.susp > 1.2) { h.susp = 0; this.botShoot(h, null); }
        } else h.susp = Math.max(0, h.susp - 0.2 * 0.3);
      }
      h.shootT -= dt;
      if (h.shootT <= 0) { h.shootT = 9 + rr() * 8; const near = DECOYS.filter((d) => Math.hypot(d.x - h.x, d.y - h.y) < 8 && Math.abs(angDiff(Math.atan2(d.x - h.x, d.y - h.y), h.yaw)) < 0.8); if (near.length && rr() < 0.5) this.botShoot(h, pickR(near)); }
      if (h.look > 0) { h.look -= dt; h.yaw += angDiff(h.yawT, h.yaw) * Math.min(1, dt * 3); if (rr() < dt) h.yawT = h.yaw + (rr() - 0.5) * 2.4; botPose(h, false, dt, now); return; }
      if (!h.wp) {
        if (h.heard) { const q = h.heard; h.heard = null; if (botGo(h, q.x, q.y, 0, true)) { botPose(h, botStep(h, dt), dt, now); return; } }
        const k = this.huntSpot(h); h.look = 1 + rr() * 1.5; if (k) botGo(h, k[0], k[1], 0, false);
      }
      mv = botStep(h, dt); if (!h.wp) h.run = false; botPose(h, mv, dt, now);
    },
    huntSpot(h) { for (let i = 0; i < 20; i++) { const d = pickR(DECOYS); const a = rr() * TAU, x = d.x + Math.sin(a) * 2.5, y = d.y + Math.cos(a) * 2.5, k = navNear(x, y, 0, 1); if (k >= 0 && NAV.F[k] < 0.02 && Math.hypot(x - h.x, y - h.y) > 6) return [NAV.X[k], NAV.Y[k]]; } return null; },
    botShoot(h, decoy) {
      h.darts = Math.max(0, h.darts - (decoy ? 6 : 0)); h.pose = "aim";
      const from = new T.Vector3(WX(h.x) + Math.sin(h.yaw) * 0.4, h.f + 1.25, WZ(h.y) + Math.cos(h.yaw) * 0.4);
      if (decoy) { h.yawT = Math.atan2(decoy.x - h.x, decoy.y - h.y); dartFly(from, new T.Vector3(WX(decoy.x), (KINDS[decoy.k].h || 0.4) * 0.6, WZ(decoy.y)), true); decoy.boing = 1; SFX.dart(); SFX.honk(decoy.x, decoy.y, 0, 3); if (h.darts <= 0) toast(h.n + " is out of darts!", "good", 2); this.roster(); return; }
      dartFly(from, new T.Vector3(WX(P.x), P.f + 0.3, WZ(P.y)), true); SFX.dart(); this.found(ME, h);
    },
    shoot() {
      if (this.darts <= 0) { toast("Out of darts!", "bad"); return; }
      SFX.dart(); blaster.position.z = -0.38;
      const rc = new T.Raycaster(); rc.setFromCamera({ x: 0, y: 0 }, camera); rc.far = 40;
      const targets = Object.values(DECOY_MESH).concat(this.people.filter((p) => p.prop && p.prop.visible && !p.out).map((p) => p.prop));
      const hits = rc.intersectObjects(targets, false), from = new T.Vector3(); blaster.getWorldPosition(from);
      const dir = rc.ray.direction.clone();
      let hit = hits[0];
      if (hit) { const hp = hit.point, wx = hp.x + 45, wy = hp.z + 30; const back = hp.clone().addScaledVector(dir, -0.25); if (!losClear(P.x, P.y, P.eye, back.x + 45, back.z + 30, back.y)) hit = null; else void wx + wy; }
      if (!hit) { const end = camera.position.clone().addScaledVector(dir, 12); dartFly(from, end, false); this.darts = Math.max(0, this.darts - 2); toast("Missed. -2 darts", "bad", 1.2); }
      else {
        dartFly(from, hit.point, true);
        const bot = hit.object.userData.bot;
        if (bot) { this.found(bot, ME); this.darts = Math.min(100, this.darts + 15); }
        else { const k = hit.object.userData.kind, d = DECOYS.find((q) => q.inst === hit.object && q.i === hit.instanceId); if (d) d.boing = 1; SFX.honk(hit.point.x + 45, hit.point.z + 30, 0, 3); this.darts = Math.max(0, this.darts - 8); toast("Just " + KINDS[k].name + ". -8 darts", "bad", 1.4); }
      }
      this.roster();
      if (this.darts <= 0 && this.left().length) this.finish(true);
    },
    // third person camera for you as a prop: you need to see what you look like
    drive(dt) {
      const L = this.locked && ME.kind;
      const fwd = L ? 0 : (keys.f ? 1 : 0) - (keys.b ? 1 : 0), side = L ? 0 : (keys.r ? 1 : 0) - (keys.l ? 1 : 0);
      const turn = (keys.tl ? 1 : 0) - (keys.tr ? 1 : 0); yaw += turn * dt * 1.9;
      const ox = P.x, oy = P.y;
      if (fwd || side) {
        const sp = sprintSpeed(keys.run ? 7 : 3.6) * (ME.kind ? 0.8 : 1) * dt;
        const fx = -Math.sin(yaw), fy = -Math.cos(yaw), rx = Math.cos(yaw), ry = -Math.sin(yaw);
        let mx = fx * fwd + rx * side, my = fy * fwd + ry * side; const l = Math.hypot(mx, my); mx = mx / l * sp; my = my / l * sp;
        const n = Math.ceil(sp / 0.12); for (let k = 0; k < n; k++) { if (!tryMove(P.x + mx / n, P.y + my / n)) { if (!tryMove(P.x + mx / n, P.y)) tryMove(P.x, P.y + my / n); } }
        this.face = Math.atan2(mx, my);
      }
      if (this.face === undefined) this.face = Math.PI;
      if (keys.jump) { if (!L) jump(); keys.jump = 0; }
      physics(dt); keepSafe();
      const v = Math.hypot(P.x - ox, P.y - oy) / Math.max(dt, 1e-3); this.moved += (v - this.moved) * Math.min(1, dt * 6);
      // camera behind and above, pulled in if a wall is in the way
      const th = Math.max(0.1, Math.min(1.25, 0.35 - pitch)), D2 = this.camD, tx = P.x, ty = P.y, tz = P.f + (ME.kind ? 0.55 : 1.4);
      let d = D2; for (; d > 0.6; d -= 0.2) { const cx = tx + Math.sin(yaw) * Math.cos(th) * d, cy = ty + Math.cos(yaw) * Math.cos(th) * d, cz = tz + Math.sin(th) * d; if (losClear(tx, ty, tz, cx, cy, cz)) break; }
      const cx = tx + Math.sin(yaw) * Math.cos(th) * d, cy = ty + Math.cos(yaw) * Math.cos(th) * d, cz = tz + Math.sin(th) * d;
      camera.position.set(WX(cx), cz, WZ(cy)); camera.lookAt(WX(tx), tz, WZ(ty));
    },
    mini(g, mx, my) {
      const dot = (x, y, col, r) => { g.fillStyle = col; g.beginPath(); g.arc(mx(x), my(y), r || 5, 0, TAU); g.fill(); };
      this.people.forEach((p) => { if (p.isMe) return; if (p.hunter && Math.hypot(p.x - P.x, p.y - P.y) < 12) dot(p.x, p.y, "#FF5C8A"); if (!p.hunter && p.out) dot(p.x, p.y, "#8E94B8", 4); });
      GM.ripples.forEach((r) => { g.strokeStyle = r.col; g.globalAlpha = Math.min(1, r.t / 1.5); g.lineWidth = 3; g.beginPath(); g.arc(mx(r.x), my(r.y), 10 + (3 - r.t) * 10, 0, TAU); g.stroke(); g.globalAlpha = 1; });
    },
  };
  const BOARD_WORDS = ["box", "melon", "gnome", "cone", "chicken"];
  const pickName = (now) => BOARD_WORDS[Math.floor(now / 4000) % BOARD_WORDS.length];

  // =====================================================================
  //  KART RACE: the Big Crate Grand Prix, through the Big Crate distribution warehouse
  //  (round 3, Ben 2026-12-17: look like driving through a warehouse, longer track, no boost pads or
  //   spills, much higher quality, signs that fit)
  // =====================================================================
  // The warehouse sits east of the store (map x 96..250, y -24..84). The track runs down the aisles:
  // straight runs between 6 m pallet racks, joined by round corners. About 590 m a lap, 8.4 m wide.
  const HALL = { x0: 96, x1: 300, y0: -60, y1: 84, h: 15 };
  // corners of the route, in driving order (start straight runs east along the south side)
  // round 4 (Ben 2026-12-18: up and down, bridges, much longer): the route climbs a ramp to a mezzanine that flies over three
  // aisles, drops back down a long ramp, takes a jump, and passes under its own bridges twice. About 1 km a lap.
  const KCP = [[110, 70], [236, 70], [236, 50], [206, 50], [206, 26], [266, 26], [266, -34], [222, -34], [222, 60], [288, 60], [288, -48], [250, -48], [250, -10], [188, -10], [188, 50], [168, 50], [168, 8], [150, -10], [112, -10], [112, 12], [148, 12], [148, 32], [130, 32], [130, 52], [110, 52]];
  // heights along the route: [x, y, height, how to get there from the mark before] ("k" = a kicker that ends in a jump)
  const KZ = [[150, 70, 0], [266, 14, 0], [266, -25, 5], [222, -24, 5], [222, 6, 6.6], [222, 36, 5], [241, 60, 5], [279, 60, 0], [288, 24, 0], [288, 8, 2.0, "k"], [288, 7.2, 0], [188, 8, 0], [188, 20, 1.5], [188, 32, 0]];
  const HW = 4.2, TYRE_OFF = 4.55, KR = 0.7, DRIVE_W = TYRE_OFF - 0.33 - KR;   // half width, barrier line, kart radius, how far off the middle a kart can be
  const DS = 0.5, SX = [], SY = [], SH = [], SK = [], SZ = [];                             // samples every half metre: position, heading, signed bend (+ = bends right)
  let TLEN = 0;
  (() => {
    // every corner is rounded with an arc (radius 8 m, wider for the two gentle 45 degree bends)
    const n = KCP.length, raw = [];
    for (let i = 0; i < n; i++) {
      const A = KCP[(i - 1 + n) % n], B = KCP[i], C = KCP[(i + 1) % n];
      const l1 = Math.hypot(A[0] - B[0], A[1] - B[1]), l2 = Math.hypot(C[0] - B[0], C[1] - B[1]), u1 = [(A[0] - B[0]) / l1, (A[1] - B[1]) / l1], u2 = [(C[0] - B[0]) / l2, (C[1] - B[1]) / l2];
      const th = Math.acos(clamp(u1[0] * u2[0] + u1[1] * u2[1], -1, 1)), r = th > 2 ? 15 : 8, t = r / Math.tan(th / 2);
      const bl = Math.hypot(u1[0] + u2[0], u1[1] + u2[1]), cx = B[0] + (u1[0] + u2[0]) / bl * r / Math.sin(th / 2), cy = B[1] + (u1[1] + u2[1]) / bl * r / Math.sin(th / 2);
      const p1 = [B[0] + u1[0] * t, B[1] + u1[1] * t], p2 = [B[0] + u2[0] * t, B[1] + u2[1] * t];
      const a1 = Math.atan2(p1[1] - cy, p1[0] - cx); let da = Math.atan2(p2[1] - cy, p2[0] - cx) - a1; while (da > Math.PI) da -= TAU; while (da < -Math.PI) da += TAU;
      const steps = Math.max(4, Math.ceil(Math.abs(da) * r / 0.2));
      for (let k = 0; k <= steps; k++) raw.push([cx + Math.cos(a1 + da * k / steps) * r, cy + Math.sin(a1 + da * k / steps) * r]);
    }
    const cum = [0]; let L = 0; for (let i = 1; i <= raw.length; i++) { const a = raw[i - 1], b = raw[i % raw.length]; L += Math.hypot(b[0] - a[0], b[1] - a[1]); cum.push(L); }
    let k = 0; for (let s = 0; s < L - DS * 0.5; s += DS) { while (cum[k + 1] < s) k++; const u = (s - cum[k]) / Math.max(1e-9, cum[k + 1] - cum[k]), a = raw[k], b = raw[(k + 1) % raw.length]; SX.push(a[0] + (b[0] - a[0]) * u); SY.push(a[1] + (b[1] - a[1]) * u); }
    TLEN = SX.length * DS; const N = SX.length;
    for (let i = 0; i < N; i++) { const j = (i + 1) % N, h = (i - 1 + N) % N; SH.push(Math.atan2(-(SX[j] - SX[h]), -(SY[j] - SY[h]))); }
    for (let i = 0; i < N; i++) { const a = SH[(i - 4 + N) % N], b = SH[(i + 4) % N]; SK.push(-angDiff(b, a) / (8 * DS)); }
    // heights: find each mark on the route (marks are given in driving order), then blend from mark to mark
    let from = 0; const mk = KZ.map(([x, y, z, how]) => { let bi = from, bd = 1e9; for (let i = from; i < N; i++) { const d = (SX[i] - x) ** 2 + (SY[i] - y) ** 2; if (d < bd) { bd = d; bi = i; } } from = bi; return { i: bi, z, how }; });
    for (let i = 0; i < N; i++) SZ.push(0);
    for (let m = 0; m < mk.length; m++) { const A = mk[m], B = mk[(m + 1) % mk.length], n = ((B.i - A.i) + N) % N || 1; for (let k = 0; k <= n; k++) { const u = k / n, f = B.how === "k" ? Math.pow(u, 1.6) : u * u * (3 - 2 * u); SZ[(A.i + k) % N] = A.z + (B.z - A.z) * f; } }
  })();
  const NS = SX.length, idx = (s) => ((Math.round(s / DS) % NS) + NS) % NS;
  function trackAt(s) { const i = idx(s); return [SX[i], SY[i], SH[i]]; }
  // where along the lap (metres) and how far right of the middle (metres) a point is; hint keeps it on the nearby part of the track
  function trackPos(x, y, hint, z) {
    let bi = 0, bd = 1e9; const N = NS;
    if (hint !== undefined) { const c = idx(hint); for (let k = -50; k <= 50; k++) { const i = (c + k + N) % N, d = (SX[i] - x) ** 2 + (SY[i] - y) ** 2; if (d < bd) { bd = d; bi = i; } } }
    if (hint === undefined || bd > 64) { bd = 1e9; for (let i = 0; i < N; i++) { if (z !== undefined && Math.abs(SZ[i] - z) > 2.6) continue; const d = (SX[i] - x) ** 2 + (SY[i] - y) ** 2; if (d < bd) { bd = d; bi = i; } } }
    const h = SH[bi], off = (x - SX[bi]) * Math.cos(h) + (y - SY[bi]) * -Math.sin(h), along = (x - SX[bi]) * -Math.sin(h) + (y - SY[bi]) * -Math.cos(h);
    return { s: (((bi * DS + along) % TLEN) + TLEN) % TLEN, d: off, i: bi, dist: Math.sqrt(bd), a: along };
  }
  // how high the track surface is there
  function groundZ(tp) { const i = tp.i, j = (i + (tp.a >= 0 ? 1 : NS - 1)) % NS; return SZ[i] + (SZ[j] - SZ[i]) * Math.min(1, Math.abs(tp.a) / DS); }
  const zAt = (s) => SZ[idx(s)];
  const trackS = (x, y, hint) => trackPos(x, y, hint).s;
  const TRACK = KCP;
  function onCourse() { return false; }   // the track is in its own building, so store props never need to keep off it
  // the best speed through each half metre (bots use it; a full-power kart can't go faster round a bend of that size)
  const VPROF = new Float32Array(NS), LINE = new Float32Array(NS);
  const S0 = (() => { let b = 0, bd = 1e9; for (let i = 0; i < NS; i++) { const d = Math.abs(SX[i] - 152) + Math.abs(SY[i] - 70) * 3; if (d < bd) { bd = d; b = i; } } return b * DS; })();   // start / finish line
  const kartGroup = new T.Group(); kartGroup.visible = false; scene.add(kartGroup);
  const raceGroup = kartGroup;
  const texOf = (w, h, paint) => { const c = document.createElement("canvas"); c.width = w; c.height = h; paint(c.getContext("2d"), w, h); const t = new T.CanvasTexture(c); t.encoding = T.sRGBEncoding; t.anisotropy = 8; return t; };
  // text that always fits its board: shrink the letters until the whole line is inside
  const fitText = (g, t, x, y, maxW, px, weight) => { let s = px; g.font = `${weight || 800} ${s}px ${FONT}`; while (g.measureText(t).width > maxW && s > 12) { s -= 2; g.font = `${weight || 800} ${s}px ${FONT}`; } g.fillText(t, x, y); return s; };
  const CONES = [];
  let timingTex = null, timingCan = null, startLamps = [], kartFlag = null;
  const LAMP_OFF = new T.MeshBasicMaterial({ color: 0x2a0a0a }), LAMP_RED = new T.MeshBasicMaterial({ color: 0xff2a2a, toneMapped: false }), LAMP_GREEN = new T.MeshBasicMaterial({ color: 0x3cff7a, toneMapped: false });
  const QT = new T.TorusGeometry(0.5, 0.11, 8, 22);
  // ---- one picture sheet for everything in the warehouse (8 squares), so racks, boxes, pallets and drums share one material ----
  const SHEET = texOf(1024, 512, (g) => {
    const cell = (k, paint) => { g.save(); g.translate((k % 4) * 256, Math.floor(k / 4) * 256); g.beginPath(); g.rect(0, 0, 256, 256); g.clip(); paint(); g.restore(); };
    const speck = (n, a) => { for (let i = 0; i < n; i++) { g.fillStyle = `rgba(${rr() < 0.5 ? "255,255,255" : "0,0,0"},${a * rr()})`; g.fillRect(rr() * 256, rr() * 256, 1 + rr() * 22, 1); } };
    const card = (logo) => { g.fillStyle = "#b98d5a"; g.fillRect(0, 0, 256, 256); speck(900, 0.09); g.strokeStyle = "rgba(70,45,20,.55)"; g.lineWidth = 5; g.strokeRect(2, 2, 252, 252);
      g.fillStyle = "rgba(226,204,160,.8)"; g.fillRect(104, 0, 48, 256); g.fillStyle = "rgba(255,255,255,.18)"; g.fillRect(108, 0, 6, 256);
      if (logo) { g.fillStyle = "#b3201f"; g.fillRect(18, 150, 220, 62); g.fillStyle = "#fff"; g.font = `800 34px ${FONT}`; g.textAlign = "center"; g.textBaseline = "middle"; g.fillText("BIG CRATE", 128, 182); }
      else { g.fillStyle = "#f4f1e6"; g.fillRect(22, 160, 74, 54); g.fillStyle = "#222"; for (let x = 28; x < 90; x += 4 + (x % 3)) g.fillRect(x, 168, 2, 26); g.fillRect(28, 200, 50, 4);
        g.strokeStyle = "rgba(60,36,14,.8)"; g.lineWidth = 6; [178, 214].forEach((x) => { g.beginPath(); g.moveTo(x, 212); g.lineTo(x, 168); g.moveTo(x - 12, 180); g.lineTo(x, 166); g.lineTo(x + 12, 180); g.stroke(); }); } };
    cell(0, () => card(false)); cell(1, () => card(true));
    cell(2, () => { g.fillStyle = "#c59f69"; g.fillRect(0, 0, 256, 256); speck(700, 0.12); g.fillStyle = "rgba(60,38,16,.75)"; for (let y = 0; y < 256; y += 64) g.fillRect(0, y, 256, 7); for (let x = 0; x < 256; x += 85) g.fillRect(x, 0, 3, 256); });
    cell(3, () => { g.fillStyle = "#e9edf1"; g.fillRect(0, 0, 256, 256); for (let i = 0; i < 40; i++) { g.strokeStyle = `rgba(255,255,255,${0.3 + rr() * 0.5})`; g.lineWidth = 1 + rr() * 5; g.beginPath(); const y = rr() * 256; g.moveTo(0, y); g.lineTo(256, y + (rr() - 0.5) * 50); g.stroke(); }
      for (let i = 0; i < 26; i++) { g.strokeStyle = `rgba(90,105,125,${0.1 + rr() * 0.22})`; g.lineWidth = 1 + rr() * 3; g.beginPath(); const y = rr() * 256; g.moveTo(0, y); g.lineTo(256, y + (rr() - 0.5) * 36); g.stroke(); } g.fillStyle = "rgba(150,112,70,.5)"; g.fillRect(0, 236, 256, 20); });
    cell(4, () => { g.fillStyle = "#e4e7ea"; g.fillRect(0, 0, 256, 256); [60, 128, 196].forEach((y) => { g.fillStyle = "rgba(0,0,0,.28)"; g.fillRect(0, y - 5, 256, 10); g.fillStyle = "rgba(255,255,255,.5)"; g.fillRect(0, y - 9, 256, 4); }); g.fillStyle = "#fff"; g.fillRect(84, 78, 88, 36); g.fillStyle = "#c8202c"; g.fillRect(90, 84, 76, 8); });
    cell(5, () => { g.fillStyle = "#fff"; g.fillRect(0, 0, 256, 256); });
    cell(6, () => { g.fillStyle = "#f5c400"; g.fillRect(0, 0, 256, 256); g.fillStyle = "#16181c"; for (let k = -4; k < 8; k++) { g.beginPath(); g.moveTo(k * 64, 256); g.lineTo(k * 64 + 32, 256); g.lineTo(k * 64 + 288, 0); g.lineTo(k * 64 + 256, 0); g.closePath(); g.fill(); } });
    cell(7, () => { g.fillStyle = "#f6f6f2"; g.fillRect(0, 0, 256, 256); g.fillStyle = "#2a6fd6"; g.fillRect(0, 150, 256, 70); g.fillStyle = "#fff"; g.font = `800 30px ${FONT}`; g.textAlign = "center"; g.textBaseline = "middle"; g.fillText("PAPER TOWELS", 128, 186); g.fillStyle = "#2a6fd6"; g.font = `800 44px ${FONT}`; g.fillText("12 PACK", 128, 84); g.strokeStyle = "rgba(0,0,0,.25)"; g.lineWidth = 4; g.strokeRect(2, 2, 252, 252); });
  });
  const HM = new T.MeshStandardMaterial({ map: SHEET, vertexColors: true, roughness: 0.72, metalness: 0.04, envMapIntensity: 0.5 });
  const HMC = HM.clone();   // for copies that each carry their own colour (three r128 keeps one shader per material)
  // merge boxes and cylinders into one shape; each part picks a square of the picture sheet and a colour
  function sheetGeo(parts) {
    const pos = [], nor = [], col = [], uv = [], c = new T.Color(), m4 = new T.Matrix4(), eu = new T.Euler(), q = new T.Quaternion(), sc = new T.Vector3();
    parts.forEach(([geo, hex, cellK, x, y, z, sx, sy, sz, rx, ry, rz]) => {
      const g = geo.index ? geo.toNonIndexed() : geo.clone(); eu.set(rx || 0, ry || 0, rz || 0); q.setFromEuler(eu); sc.set(sx || 1, sy || 1, sz || 1); m4.compose(new T.Vector3(x, y, z), q, sc); g.applyMatrix4(m4);
      c.set(hex); const p = g.attributes.position.array, n = g.attributes.normal.array, u = g.attributes.uv.array, cx = cellK % 4, cy = Math.floor(cellK / 4);
      for (let i = 0; i < p.length; i += 3) { pos.push(p[i], p[i + 1], p[i + 2]); nor.push(n[i], n[i + 1], n[i + 2]); col.push(c.r, c.g, c.b); }
      for (let i = 0; i < u.length; i += 2) uv.push((cx + 0.04 + u[i] * 0.92) / 4, 1 - (cy + 0.04 + (1 - u[i + 1]) * 0.92) / 2);
      g.dispose();
    });
    const g = new T.BufferGeometry(); g.setAttribute("position", new T.Float32BufferAttribute(pos, 3)); g.setAttribute("normal", new T.Float32BufferAttribute(nor, 3)); g.setAttribute("color", new T.Float32BufferAttribute(col, 3)); g.setAttribute("uv", new T.Float32BufferAttribute(uv, 2)); g.computeBoundingSphere(); return g;
  }
  // put many copies of one shape in the warehouse in a single draw
  function many(geo, mat, list, shadow) {
    if (!list.length) return null; const im = new T.InstancedMesh(geo, mat, list.length), m4 = new T.Matrix4(), q = new T.Quaternion(), e = new T.Euler(), v = new T.Vector3(), s = new T.Vector3(), c = new T.Color();
    list.forEach((o, i) => { e.set(0, o.ry || 0, 0); q.setFromEuler(e); v.set(WX(o.x), o.z || 0, WZ(o.y)); s.set(o.sx || 1, o.sy || 1, o.sz || 1); m4.compose(v, q, s); im.setMatrixAt(i, m4); if (o.tint !== undefined) { c.setScalar(o.tint); im.setColorAt(i, c); } else if (o.col) { c.set(o.col); im.setColorAt(i, c); } });
    im.frustumCulled = false; im.castShadow = shadow !== false; im.receiveShadow = true; kartGroup.add(im); return im;
  }
  // a strip of floor paint that follows the track between two distances from its middle
  function ribbon(o1, o2, y, mat, vLen, i0, i1) {
    const pos = [], uv = [], ind = [], nor = [], a = i0 === undefined ? 0 : i0, b = i1 === undefined ? NS : i1;
    for (let k = a; k <= b; k++) { const i = ((k % NS) + NS) % NS, h = SH[i], rx = Math.cos(h), ry = -Math.sin(h), v = k * DS / (vLen || 1);
      pos.push(WX(SX[i] + rx * o1), y + SZ[i], WZ(SY[i] + ry * o1), WX(SX[i] + rx * o2), y + SZ[i], WZ(SY[i] + ry * o2)); uv.push(0, v, 1, v); nor.push(0, 1, 0, 0, 1, 0);
      if (k > a) { const n = (k - a) * 2; ind.push(n - 2, n - 1, n, n - 1, n + 1, n); } }
    const g = new T.BufferGeometry(); g.setAttribute("position", new T.Float32BufferAttribute(pos, 3)); g.setAttribute("normal", new T.Float32BufferAttribute(nor, 3)); g.setAttribute("uv", new T.Float32BufferAttribute(uv, 2)); g.setIndex(ind);
    const m = new T.Mesh(g, mat); m.receiveShadow = true; m.frustumCulled = false; kartGroup.add(m); return m;
  }
  const paintMat = (opt) => new T.MeshStandardMaterial(Object.assign({ roughness: 0.55, side: T.DoubleSide, polygonOffset: true, polygonOffsetFactor: -2, polygonOffsetUnits: -2 }, opt));
  const KFANS = [];
  let tvCan = null, tvTex = null;
  function drawTV(t) { if (!tvCan) return; const g = tvCan.getContext("2d"), w = 512, h = 256; const gr = g.createLinearGradient(0, 0, w, h); gr.addColorStop(0, `hsl(${(t * 40) % 360},80%,45%)`); gr.addColorStop(1, `hsl(${(t * 40 + 120) % 360},80%,35%)`); g.fillStyle = gr; g.fillRect(0, 0, w, h);
    for (let k = 0; k < 9; k++) { g.fillStyle = `hsla(${(k * 40 + t * 90) % 360},90%,65%,.55)`; const x = ((k * 71 + t * 60) % (w + 120)) - 60; g.fillRect(x, 150 + Math.sin(t * 2 + k) * 40, 44, 106); }
    g.fillStyle = "#fff"; g.textAlign = "center"; g.textBaseline = "middle"; g.font = `800 64px ${FONT}`; g.fillText(["BIG CRATE TV", "75 INCH · $499", "LAP RECORD 1:21", "ELECTRONICS"][Math.floor(t / 3) % 4], w / 2, 84); tvTex.needsUpdate = true; }
  function buildRace() {
    const N = NS, W = HALL.x1 - HALL.x0, D = HALL.y1 - HALL.y0, cx = (HALL.x0 + HALL.x1) / 2, cy = (HALL.y0 + HALL.y1) / 2;
    for (let i = 0; i < N; i++) { const k = SK[i]; VPROF[i] = Math.min(16.5, Math.sqrt(10.5 / Math.max(1e-4, Math.abs(k)))); }
    for (let pass = 0; pass < 3; pass++) for (let i = N - 1; i >= 0; i--) { const j = (i + 1) % N; VPROF[i] = Math.min(VPROF[i], Math.sqrt(VPROF[j] * VPROF[j] + 2 * 11 * DS)); }
    // racing line: lean to the inside of bends, a little wide before them
    for (let i = 0; i < N; i++) { let a = 0; for (let k = -12; k <= 12; k++) a += SK[(i + k + N) % N]; LINE[i] = clamp(-a / 25 * 42, -2.4, 2.4); }
    const bendy = new Uint8Array(N); for (let i = 0; i < N; i++) { let b = 0; for (let k = -5; k <= 5; k++) if (Math.abs(SK[(i + k + N) % N]) > 0.012) b = 1; bendy[i] = b; }
    const si = idx(S0), h0 = SH[si], gx = SX[si], gy = SY[si], rxv = Math.cos(h0), ryv = -Math.sin(h0);

    // ---------- FLOOR: sealed concrete slabs, the darker racing strip, crisp painted lines ----------
    const concrete = texOf(1024, 1024, (g, w, h) => {
      g.fillStyle = "#8f959b"; g.fillRect(0, 0, w, h);
      for (let k = 0; k < 26000; k++) { const v = rr(); g.fillStyle = `rgba(${v < 0.5 ? "255,255,255" : "30,34,40"},${0.02 + rr() * 0.05})`; g.fillRect(rr() * w, rr() * h, 1 + rr() * 3, 1 + rr() * 3); }
      for (let k = 0; k < 60; k++) { const r = 30 + rr() * 120, x = rr() * w, y = rr() * h, gr = g.createRadialGradient(x, y, 0, x, y, r); gr.addColorStop(0, `rgba(${rr() < 0.5 ? "60,64,70" : "200,204,210"},${0.05 + rr() * 0.06})`); gr.addColorStop(1, "rgba(0,0,0,0)"); g.fillStyle = gr; g.fillRect(x - r, y - r, r * 2, r * 2); }
      for (let k = 0; k < 16; k++) { g.strokeStyle = `rgba(20,22,26,${0.1 + rr() * 0.12})`; g.lineWidth = 1 + rr() * 2; g.beginPath(); let x = rr() * w, y = rr() * h; g.moveTo(x, y); for (let j = 0; j < 6; j++) { x += (rr() - 0.5) * 90; y += (rr() - 0.5) * 90; g.lineTo(x, y); } g.stroke(); }
      g.strokeStyle = "rgba(40,44,50,.55)"; g.lineWidth = 4; g.strokeRect(0, 0, w, h); g.strokeStyle = "rgba(255,255,255,.12)"; g.lineWidth = 2; g.strokeRect(4, 4, w - 8, h - 8);
    });
    concrete.wrapS = concrete.wrapT = T.RepeatWrapping; concrete.repeat.set(W / 7, D / 7); concrete.anisotropy = 16;
    const floor = new T.Mesh(new T.PlaneGeometry(W, D), new T.MeshStandardMaterial({ map: concrete, roughness: 0.42, metalness: 0.0, envMapIntensity: 0.75 }));
    floor.rotation.x = -Math.PI / 2; floor.position.set(WX(cx), 0, WZ(cy)); floor.receiveShadow = true; kartGroup.add(floor);
    const strip = texOf(512, 1024, (g, w, h) => {
      g.fillStyle = "#3b3f45"; g.fillRect(0, 0, w, h);
      for (let k = 0; k < 14000; k++) { g.fillStyle = `rgba(${rr() < 0.5 ? "255,255,255" : "0,0,0"},${0.03 + rr() * 0.06})`; g.fillRect(rr() * w, rr() * h, 1 + rr() * 2, 1 + rr() * 2); }
      // rubber laid down by thousands of laps: dark streaks, thickest on the racing line
      for (let k = 0; k < 130; k++) { const x = w / 2 + (rr() + rr() + rr() - 1.5) * w * 0.3; g.strokeStyle = `rgba(8,9,11,${0.05 + rr() * 0.16})`; g.lineWidth = 3 + rr() * 9; g.beginPath(); const y = rr() * h, L = 100 + rr() * 500; g.moveTo(x, y); g.bezierCurveTo(x + (rr() - 0.5) * 30, y + L * 0.3, x + (rr() - 0.5) * 30, y + L * 0.6, x + (rr() - 0.5) * 24, y + L); g.stroke(); g.beginPath(); g.moveTo(x, y - h); g.lineTo(x, y - h + L); g.stroke(); }
      const gr = g.createLinearGradient(0, 0, w, 0); gr.addColorStop(0, "rgba(120,124,130,.28)"); gr.addColorStop(0.18, "rgba(0,0,0,0)"); gr.addColorStop(0.82, "rgba(0,0,0,0)"); gr.addColorStop(1, "rgba(120,124,130,.28)"); g.fillStyle = gr; g.fillRect(0, 0, w, h);
    });
    strip.wrapS = strip.wrapT = T.RepeatWrapping; strip.anisotropy = 16;
    ribbon(-HW, HW, 0.006, paintMat({ map: strip, roughness: 0.5, envMapIntensity: 0.6 }), 20);
    const hazard = texOf(64, 256, (g, w, h) => { g.fillStyle = "#f2c200"; g.fillRect(0, 0, w, h); g.fillStyle = "#17191d"; for (let k = -2; k < 6; k++) { g.beginPath(); g.moveTo(0, k * 64); g.lineTo(w, k * 64 + 64); g.lineTo(w, k * 64 + 96); g.lineTo(0, k * 64 + 32); g.closePath(); g.fill(); } });
    hazard.wrapS = hazard.wrapT = T.RepeatWrapping; hazard.anisotropy = 16;
    const hazM = paintMat({ map: hazard }), whiteM = paintMat({ color: 0xf2f3f4 });
    [-1, 1].forEach((sd) => { ribbon(sd * (HW + 0.02), sd * (HW + 0.3), 0.008, hazM, 1.6); ribbon(sd * (HW - 0.2), sd * (HW - 0.04), 0.01, whiteM, 1); });
    // red and white kerbs on the inside of every bend
    const kerb = texOf(64, 128, (g, w, h) => { g.fillStyle = "#f4f4f4"; g.fillRect(0, 0, w, h); g.fillStyle = "#d42626"; g.fillRect(0, 0, w, h / 2); g.fillStyle = "rgba(0,0,0,.12)"; g.fillRect(0, 0, 6, h); });
    kerb.wrapS = kerb.wrapT = T.RepeatWrapping; kerb.anisotropy = 16; const kerbM = paintMat({ map: kerb });
    for (let i = 0; i < N; i++) { if (Math.abs(SK[i]) < 0.03) continue; let j = i; while (j < N - 1 && Math.abs(SK[j + 1]) >= 0.03) j++; const sd = SK[i] > 0 ? 1 : -1; ribbon(sd * (HW - 1.05), sd * (HW - 0.2), 0.012, kerbM, 2.2, i - 3, j + 3); i = j; }
    // start / finish: a checkered band and numbered grid boxes
    const checker = texOf(512, 96, (g, w, h) => { const c = w / 16; for (let a = 0; a < 16; a++) for (let b = 0; b < 3; b++) { g.fillStyle = (a + b) % 2 ? "#101114" : "#f6f6f6"; g.fillRect(a * c, b * (h / 3), c, h / 3); } });
    const flat = (tex, x, y, w, h, rot, z, opt) => { const m = new T.Mesh(new T.PlaneGeometry(w, h), new T.MeshStandardMaterial(Object.assign({ map: tex, transparent: true, depthWrite: false, roughness: 0.5, polygonOffset: true, polygonOffsetFactor: -4, polygonOffsetUnits: -4 }, opt || {}))); m.rotation.x = -Math.PI / 2; m.rotation.z = rot; m.position.set(WX(x), z || 0.014, WZ(y)); m.receiveShadow = true; kartGroup.add(m); return m; };
    flat(checker, gx, gy, HW * 2 - 0.4, 1.5, h0, 0.014);
    const gridT = [1, 2, 3, 4, 5, 6].map((n) => texOf(128, 128, (g) => { g.strokeStyle = "#f4f4f4"; g.lineWidth = 8; g.beginPath(); g.moveTo(8, 60); g.lineTo(8, 8); g.lineTo(120, 8); g.lineTo(120, 60); g.stroke(); g.fillStyle = "#f4f4f4"; g.font = `800 54px ${FONT}`; g.textAlign = "center"; g.fillText(String(n), 64, 104); }));
    for (let k = 0; k < 6; k++) { const p = gridSpot(k); flat(gridT[k], p[0], p[1], 1.9, 1.9, p[2], 0.013); }
    // yellow walkway and floor words in the open area by the stands
    const words = (t, x, y, w, h, rot, col) => flat(texOf(1024, 160, (g, cw, ch) => { g.fillStyle = col || "rgba(245,196,0,.92)"; g.textAlign = "center"; g.textBaseline = "middle"; fitText(g, t, cw / 2, ch / 2 + 4, cw - 40, 120); }), x, y, w, h, rot, 0.009);
    words("PIT LANE", 204, 76.8, 12, 1.9, Math.PI); words("KEEP CLEAR", 150, 76.4, 10, 1.6, Math.PI);

    // ---------- BARRIERS: yellow steel guard rails down the aisles, tyre stacks round the bends ----------
    const railG = sheetGeo([[QB, "#f2c200", 5, -0.95, 0.36, 0, 0.11, 0.72, 0.11], [QB, "#f2c200", 5, 0.95, 0.36, 0, 0.11, 0.72, 0.11], [QB, "#f2c200", 5, 0, 0.6, 0, 2.02, 0.15, 0.06], [QB, "#f2c200", 5, 0, 0.3, 0, 2.02, 0.15, 0.06], [QB, "#17191d", 5, -0.95, 0.03, 0, 0.26, 0.06, 0.26], [QB, "#17191d", 5, 0.95, 0.03, 0, 0.26, 0.06, 0.26]]);
    const rails = [], tyrePts = [];
    [-TYRE_OFF, TYRE_OFF].forEach((o) => {
      let accR = 2, accT = 0.66;
      for (let i = 0; i < N; i++) { const h2 = SH[i], x = SX[i] + Math.cos(h2) * o, y = SY[i] - Math.sin(h2) * o, j = (i + 1) % N, step = Math.hypot(SX[j] + Math.cos(SH[j]) * o - x, SY[j] - Math.sin(SH[j]) * o - y);
        if (bendy[i]) { accR = 2; accT += step; if (accT >= 0.66) { accT = 0; tyrePts.push([x, y, SZ[i]]); } }
        else { accT = 0.66; accR += step; if (accR >= 2) { accR = 0; const k = (i + 2) % N; if (!bendy[k] && !bendy[(i + 4) % N]) rails.push({ x: SX[k] + Math.cos(SH[k]) * o, y: SY[k] - Math.sin(SH[k]) * o, z: SZ[k], ry: SH[k] + Math.PI / 2 }); else tyrePts.push([x, y, SZ[i]], [SX[k] + Math.cos(SH[k]) * o, SY[k] - Math.sin(SH[k]) * o, SZ[k]]); } } }
    });
    many(railG, HM, rails);
    const tyreTex = texOf(256, 64, (g, w, h) => { g.fillStyle = "#fff"; g.fillRect(0, 0, w, h); for (let x = 0; x < w; x += 16) { g.fillStyle = "rgba(0,0,0,.35)"; g.fillRect(x, 0, 5, h); } g.fillStyle = "rgba(0,0,0,.3)"; g.fillRect(0, 0, w, 8); g.fillRect(0, h - 8, w, 8); });
    tyreTex.wrapS = T.RepeatWrapping;
    const tyreG = new T.CylinderGeometry(0.33, 0.33, 0.26, 18); const tyres = new T.InstancedMesh(tyreG, new T.MeshStandardMaterial({ map: tyreTex, color: 0xffffff, roughness: 0.9 }), tyrePts.length * 3);
    const m4 = new T.Matrix4(), col = new T.Color(); let n = 0;
    tyrePts.forEach(([x, y, tz], i) => [0.13, 0.39, 0.65].forEach((z, lv) => { m4.makeRotationY(i * 1.3 + lv); m4.setPosition(WX(x), z + tz, WZ(y)); tyres.setMatrixAt(n, m4); col.set((i + lv) % 5 === 0 ? "#e9e9e9" : (i + lv * 2) % 7 === 3 ? "#c8202c" : "#1e2024"); tyres.setColorAt(n, col); n++; }));
    tyres.castShadow = true; tyres.receiveShadow = true; tyres.frustumCulled = false; kartGroup.add(tyres);
    // red and white arrow boards behind the tyres on the outside of every bend
    const chev = texOf(256, 96, (g, w, h) => { g.fillStyle = "#f6f6f6"; g.fillRect(0, 0, w, h); g.fillStyle = "#d42626"; for (let k = 0; k < 3; k++) { const x = 14 + k * 84; g.beginPath(); g.moveTo(x, 8); g.lineTo(x + 34, 8); g.lineTo(x + 68, h / 2); g.lineTo(x + 34, h - 8); g.lineTo(x, h - 8); g.lineTo(x + 34, h / 2); g.closePath(); g.fill(); } g.strokeStyle = "#1e2024"; g.lineWidth = 6; g.strokeRect(3, 3, w - 6, h - 6); });
    const chevs = []; let lastC = -99;
    for (let i = 0; i < N; i++) { if (Math.abs(SK[i]) < 0.06 || i - lastC < 7) continue; lastC = i; const sd = SK[i] > 0 ? 1 : -1, h2 = SH[i], o = -sd * (TYRE_OFF + 0.75), ry = Math.atan2(sd * Math.cos(h2), -sd * Math.sin(h2)), dot = -Math.cos(ry) * Math.sin(h2) + Math.sin(ry) * Math.cos(h2);
      chevs.push({ x: SX[i] + Math.cos(h2) * o, y: SY[i] - Math.sin(h2) * o, z: 1.55 + SZ[i], ry, sx: dot < 0 ? -1 : 1 }); }
    many(new T.PlaneGeometry(2.6, 0.95), new T.MeshStandardMaterial({ map: chev, side: T.DoubleSide, roughness: 0.6 }), chevs, false);
    const legs = many(new T.BoxGeometry(0.08, 1.1, 0.08), new T.MeshStandardMaterial({ color: 0x2b2f36, roughness: 0.7 }), chevs.flatMap((c) => [-1, 1].map((s) => ({ x: c.x + Math.cos(c.ry) * s * 1.1, y: c.y - Math.sin(c.ry) * s * 1.1, z: c.z - 1.0 }))), false); void legs;

    // ---------- RAMPS, BRIDGES AND THE MEZZANINE: a steel deck wherever the track leaves the floor ----------
    const band = (fa, fb, mat, i0, i1, vLen) => { const pos = [], uv = [], ind = []; for (let k = i0; k <= i1; k++) { const i = ((k % N) + N) % N, rx = Math.cos(SH[i]), ry = -Math.sin(SH[i]), A = fa(i), B = fb(i), v = k * DS / (vLen || 2); pos.push(WX(SX[i] + rx * A[0]), A[1], WZ(SY[i] + ry * A[0]), WX(SX[i] + rx * B[0]), B[1], WZ(SY[i] + ry * B[0])); uv.push(0, v, 1, v); if (k > i0) { const n = (k - i0) * 2; ind.push(n - 2, n - 1, n, n - 1, n + 1, n); } }
      const g = new T.BufferGeometry(); g.setAttribute("position", new T.Float32BufferAttribute(pos, 3)); g.setAttribute("uv", new T.Float32BufferAttribute(uv, 2)); g.setIndex(ind); g.computeVertexNormals(); const m = new T.Mesh(g, mat); m.castShadow = true; m.receiveShadow = true; m.frustumCulled = false; kartGroup.add(m); return m; };
    const deckM = new T.MeshStandardMaterial({ color: 0x70767d, roughness: 0.6, side: T.DoubleSide }), steelSide = new T.MeshStandardMaterial({ color: 0x3f4650, roughness: 0.55, metalness: 0.35, side: T.DoubleSide }), underM = new T.MeshStandardMaterial({ color: 0x2b3038, roughness: 0.8, side: T.DoubleSide }), edgeM = new T.MeshStandardMaterial({ map: hazard, roughness: 0.55, side: T.DoubleSide });
    const EDGE = TYRE_OFF + 0.45, HIGH = 2.6, pillars = [];
    for (let i = 1; i < N; i++) { if (SZ[i] <= 0.03) continue; let j = i; while (j < N - 1 && SZ[j + 1] > 0.03) j++; const a = i - 1, b = j + 1;
      band((q) => [-EDGE, SZ[q] - 0.004], (q) => [EDGE, SZ[q] - 0.004], deckM, a, b, 4);
      [-1, 1].forEach((sd) => { band((q) => [sd * EDGE, SZ[q]], (q) => [sd * EDGE, SZ[q] > HIGH ? SZ[q] - 0.5 : 0], steelSide, a, b, 4); band((q) => [sd * (EDGE + 0.012), SZ[q] + 0.02], (q) => [sd * (EDGE + 0.012), SZ[q] - 0.2], edgeM, a, b, 1.6); });
      band((q) => [-EDGE, SZ[q] > HIGH ? SZ[q] - 0.5 : SZ[q] - 0.004], (q) => [EDGE, SZ[q] > HIGH ? SZ[q] - 0.5 : SZ[q] - 0.004], underM, a, b, 4);
      for (let q = i + 6; q < j; q += 14) { if (SZ[q] <= HIGH) continue; [-1, 1].forEach((sd) => { const x = SX[q] + Math.cos(SH[q]) * sd * (EDGE - 0.28), y = SY[q] - Math.sin(SH[q]) * sd * (EDGE - 0.28); for (let t = 0; t < N; t += 2) if (SZ[t] < 2 && (SX[t] - x) ** 2 + (SY[t] - y) ** 2 < (TYRE_OFF + 0.9) ** 2) return; pillars.push({ x, y, z: (SZ[q] - 0.5) / 2, sx: 0.42, sy: SZ[q] - 0.5, sz: 0.42, ry: SH[q] }); }); }
      i = j; }
    many(new T.BoxGeometry(1, 1, 1), new T.MeshStandardMaterial({ color: 0xf2c200, roughness: 0.6, metalness: 0.2 }), pillars);

    // ---------- PALLET RACKS: 6.3 m tall, blue uprights and orange beams, loaded with stock ----------
    const BAY = 2.7, RD = 1.1, RH = 6.3, LV = [0, 2.12, 4.24];
    const rackParts = []; [-1, 1].forEach((sx) => { [-1, 1].forEach((sz) => rackParts.push([QB, "#1c4f9f", 5, sx * (BAY / 2 - 0.05), RH / 2, sz * (RD / 2 - 0.05), 0.1, RH, 0.1]));
      [0.5, 1.9, 3.3, 4.7, 6.0].forEach((y, k) => rackParts.push([QB, "#1c4f9f", 5, sx * (BAY / 2 - 0.05), y, 0, 0.05, 0.05, RD - 0.1, k % 2 ? 0.0 : 0.0]));
      [1.2, 2.6, 4.0, 5.35].forEach((y, k) => rackParts.push([QB, "#1c4f9f", 5, sx * (BAY / 2 - 0.05), y, 0, 0.04, 0.04, 1.65, (k % 2 ? 1 : -1) * 0.92])); });
    [LV[1], LV[2], RH - 0.1].forEach((y) => { [-1, 1].forEach((sz) => rackParts.push([QB, "#e8741c", 5, 0, y - 0.07, sz * (RD / 2 - 0.05), BAY - 0.2, 0.13, 0.055])); if (y < RH - 0.5) rackParts.push([QB, "#9aa1a9", 5, 0, y - 0.005, 0, BAY - 0.24, 0.02, RD - 0.12]); });
    const rackG = sheetGeo(rackParts);
    const pal = (y) => [[QB, "#ffffff", 2, 0, (y || 0) + 0.02, 0, 1.16, 0.035, 1.0], [QB, "#ffffff", 2, 0, (y || 0) + 0.125, 0, 1.16, 0.035, 1.0], [QB, "#c9a36b", 5, -0.5, (y || 0) + 0.072, 0, 0.1, 0.07, 1.0], [QB, "#c9a36b", 5, 0, (y || 0) + 0.072, 0, 0.1, 0.07, 1.0], [QB, "#c9a36b", 5, 0.5, (y || 0) + 0.072, 0, 0.1, 0.07, 1.0]];
    const wrap = (c) => pal().concat([[QB, c, 3, 0, 0.14 + 0.7, 0, 1.1, 1.4, 0.94]]);
    const LOADS = [
      pal().concat([[QB, "#ffffff", 0, 0, 0.14 + 0.5, 0, 1.08, 1.0, 0.92]]),
      pal().concat([[QB, "#ffffff", 1, -0.28, 0.4, -0.235, 0.54, 0.5, 0.45], [QB, "#f4ead8", 0, 0.28, 0.4, -0.235, 0.54, 0.5, 0.45], [QB, "#ffffff", 0, -0.28, 0.4, 0.235, 0.54, 0.5, 0.45], [QB, "#ffffff", 1, 0.28, 0.4, 0.235, 0.54, 0.5, 0.45], [QB, "#f1e4cc", 1, -0.26, 0.9, -0.2, 0.54, 0.5, 0.45, 0, 0.12], [QB, "#ffffff", 0, 0.3, 0.9, 0.18, 0.54, 0.5, 0.45, 0, -0.08], [QB, "#ffffff", 0, -0.2, 1.4, 0.05, 0.54, 0.5, 0.45, 0, 0.3]]),
      wrap("#f1f4f7"), wrap("#3f78c9"), wrap("#2b2e34"), wrap("#d9a521"),
      pal().concat([[-0.28, -0.24], [0.28, -0.24], [-0.28, 0.24], [0.28, 0.24]].map(([x, z], k) => [QC, k === 2 ? "#c8202c" : "#2a62c4", 4, x, 0.14 + 0.44, z, 0.52, 0.88, 0.52, 0, k * 1.7])),
      pal().concat([0, 1, 2].flatMap((ly) => [[-0.29, -0.24], [0.29, -0.24], [-0.29, 0.24], [0.29, 0.24]].map(([x, z]) => [QB, "#ffffff", 7, x, 0.14 + 0.2 + ly * 0.4, z, 0.55, 0.39, 0.46]))),
      pal().concat([0, 1, 2, 3].flatMap((ly) => [[-0.29, 0], [0.29, 0]].map(([x, z], k) => [QB, ["#c8202c", "#2a6fd6", "#4ac37a", "#ff7a1a"][(ly + k) % 4], 5, x, 0.14 + 0.16 + ly * 0.31, z, 0.54, 0.3, 0.9]))),
      // 9 potted shrubs, 10 small trees, 11 trays of flowers (garden centre)
      pal().concat([[-0.29, -0.24], [0.29, -0.24], [-0.29, 0.24], [0.29, 0.24]].flatMap(([x, z], k) => [[QC, "#8a5a3a", 5, x, 0.28, z, 0.36, 0.28, 0.36], [QS, k % 2 ? "#3f9b4f" : "#2f8a46", 5, x, 0.66, z, 0.62, 0.6, 0.62]])),
      pal().concat([[-0.28, 0], [0.28, 0]].flatMap(([x, z]) => [[QC, "#3a3d44", 5, x, 0.3, z, 0.42, 0.32, 0.42], [QC, "#6a4a2a", 5, x, 0.62, z, 0.08, 0.4, 0.08], [QK, "#2f8a46", 5, x, 1.1, z, 0.74, 1.0, 0.74], [QK, "#3f9b4f", 5, x, 1.5, z, 0.52, 0.7, 0.52]])),
      pal().concat([[QB, "#3a3d44", 5, 0, 0.2, 0, 1.1, 0.12, 0.94]], [0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11].map((k) => [QS, ["#ff6fa8", "#ffd84a", "#c8202c", "#ffffff", "#C45BE0"][k % 5], 5, -0.42 + (k % 4) * 0.28, 0.36, -0.3 + Math.floor(k / 4) * 0.3, 0.24, 0.22, 0.24]), [[QB, "#3f9b4f", 5, 0, 0.28, 0, 1.06, 0.06, 0.9]]),
      // 12 boxed TVs (electronics)
      pal().concat([-0.3, 0, 0.3].flatMap((z, k) => [[QB, "#20232b", 5, 0, 0.14 + 0.42, z, 1.1, 0.84, 0.2], [QB, k % 2 ? "#3fe0e8" : "#ff6fa8", 5, 0.552, 0.14 + 0.46, z, 0.01, 0.56, 0.16], [QB, "#f4f1e8", 5, -0.552, 0.14 + 0.46, z, 0.01, 0.56, 0.16]])),
      // 13 frozen cartons, 14 frosty wrapped pallet (cold storage)
      pal().concat([0, 1, 2].flatMap((ly) => [[-0.29, -0.24], [0.29, -0.24], [-0.29, 0.24], [0.29, 0.24]].map(([x, z], k) => [QB, (ly + k) % 3 ? "#eaf6ff" : "#8fcdf5", 5, x, 0.14 + 0.2 + ly * 0.4, z, 0.55, 0.39, 0.46]))),
      wrap("#bfe6ff"),
    ].map(sheetGeo);
    // round 5: the building has departments, each with its own stock and decorations
    const zoneAt = (x, y) => (x < 160 ? "garden" : x > 238 && y < 2 ? "ship" : x > 272 && y >= 25 && y < 62 ? "cold" : x > 196 && x <= 250 && y > 2 && y < 58 ? "tv" : "bulk");
    const ZL = { garden: [9, 9, 10, 10, 11, 11, 8], tv: [12, 12, 12, 4, 2], cold: [13, 13, 14, 14, 2] };
    const bays = [], loadsAt = LOADS.map(() => []), props = [], conts = [], RES = [[124, 74.6, 230, 84], [96, 62, 106, 84]], RESC = [[gx, gy, 7.2]];
    const freeOf = (x, y, r) => bays.every((b) => (b.x - x) ** 2 + (b.y - y) ** 2 > r * r);
    const okSpot = (x, y, ry, clear) => {
      if (x < HALL.x0 + 2.2 || x > HALL.x1 - 2.2 || y < HALL.y0 + 1.6 || y > HALL.y1 - 1.6) return false;
      if (RES.some((r) => x > r[0] - 1.4 && x < r[2] + 1.4 && y > r[1] - 0.8 && y < r[3] + 0.8) || RESC.some((c) => Math.hypot(x - c[0], y - c[1]) < c[2])) return false;
      const c = Math.cos(ry), s = -Math.sin(ry);
      for (const [lx, lz] of [[0, 0], [-BAY / 2, -RD / 2], [BAY / 2, -RD / 2], [-BAY / 2, RD / 2], [BAY / 2, RD / 2]]) { const px = x + c * lx + Math.sin(ry) * lz, py = y + s * lx + Math.cos(ry) * lz; if (trackPos(px, py).dist < clear) return false; }
      return true;
    };
    const addBay = (x, y, ry, dense) => {
      bays.push({ x, y, ry });
      LV.forEach((z, lv) => [-0.66, 0.66].forEach((lx) => { if (rr() < (dense ? 0.1 : 0.2) + lv * 0.04) return; const zl = ZL[zoneAt(x, y)], k = zl && rr() < 0.82 ? zl[Math.floor(rr() * zl.length)] : Math.floor(rr() * rr() * 9 * 0.999 + (rr() < 0.35 ? rr() * 3 : 0)) % 9;
        loadsAt[k].push({ x: x + Math.cos(ry) * lx, y: y - Math.sin(ry) * lx, z: z + (lv ? 0.0 : 0.0), ry: ry + (rr() - 0.5) * 0.06 + (rr() < 0.5 ? Math.PI : 0), tint: 0.8 + rr() * 0.2 }); }));
    };
    // (1) a row of racks down both sides of every straight, like real aisles; now and then a gap with a forklift or floor stock
    [-1, 1].forEach((sd) => { const o = sd * (TYRE_OFF + 0.5 + RD / 2 + 0.25); let acc = BAY / 2, gap = 0, run = 0;
      for (let i = 0; i < N; i++) { const j = (i + 1) % N, x = SX[i] + Math.cos(SH[i]) * o, y = SY[i] - Math.sin(SH[i]) * o, step = Math.hypot(SX[j] + Math.cos(SH[j]) * o - x, SY[j] - Math.sin(SH[j]) * o - y);
        if (step < DS * 0.8) { acc = BAY * 0.8; run = 0; continue; }   // inside of a bend: no room for a rack
        acc += step; if (acc < BAY) continue; acc -= BAY; const ry = SH[i] + Math.PI / 2, x0 = x, y0 = y; { const x = x0 + Math.sin(SH[i]) * acc, y = y0 + Math.cos(SH[i]) * acc;
        if (zoneAt(x, y) === "ship" || !okSpot(x, y, ry, TYRE_OFF + 0.45) || !freeOf(x, y, 2.55)) { run = 0; continue; }
        if (gap > 0) { gap--; continue; } run++;
        if (run > 9 && !bendy[i]) { gap = 1; run = -Math.floor(rr() * 8); const k2 = idx(i * DS + BAY / 2); props.push({ x: SX[k2] + Math.cos(SH[k2]) * (o + sd * 0.5), y: SY[k2] - Math.sin(SH[k2]) * (o + sd * 0.5), ry, sd, h: SH[k2] }); continue; }
        addBay(x, y, ry, true); } } });
    // (2) more aisles behind them, filling the rest of the building
    const CCOL = ["#c8202c", "#2a6fd6", "#2f9e5b", "#f2c200", "#e8741c", "#8f959b", "#24477f", "#b3201f"];
    let contEnd = -99; for (let y = HALL.y0 + 4; y < HALL.y1 - 3; y += 4.9) for (let xi = 0, x = HALL.x0 + 4; x < HALL.x1 - 3; xi++, x = HALL.x0 + 4 + xi * BAY / 2) { if (xi === 0) contEnd = -99; if (zoneAt(x, y) === "ship") { const fits = (half) => x - half > contEnd + 0.5 && [-half, 0, half].every((dx) => okSpot(x + dx, y, 0, TYRE_OFF + 1.0) && freeOf(x + dx, y, 2.4)), big = fits(3.8), small = !big && fits(1.9);
        if (big || small) { const n = 1 + Math.floor(rr() * 3); for (let q = 0; q < n; q++) conts.push({ x, y, z: q * 2.62, ry: 0, sx: big ? 1 : 0.5, col: pickR(CCOL) }); contEnd = x + (big ? 3.8 : 1.9); } continue; }
      if (xi % 2) continue;
      if (okSpot(x, y, 0, TYRE_OFF + 2.2) && freeOf(x, y, 2.65) && ((Math.floor((x - HALL.x0) / (BAY * 9)) + Math.floor(y / 4.9)) % 7 !== 0)) addBay(x, y, 0, false); }
    many(rackG, HM, bays);
    many(sheetGeo([[QB, "#ffffff", 5, 0, 1.3, 0, 7.6, 2.6, 2.44]].concat([...Array(15)].flatMap((_, k) => [[QB, "#c9c9c9", 5, -3.5 + k * 0.5, 1.3, 1.225, 0.14, 2.4, 0.03], [QB, "#c9c9c9", 5, -3.5 + k * 0.5, 1.3, -1.225, 0.14, 2.4, 0.03]]), [[QB, "#b0b0b0", 5, 3.805, 1.3, -0.4, 0.02, 2.3, 0.06], [QB, "#b0b0b0", 5, 3.805, 1.3, 0.4, 0.02, 2.3, 0.06], [QB, "#b0b0b0", 5, -3.805, 1.3, 0, 0.02, 2.5, 2.3], [QB, "#f4f4f4", 5, 0, 2.0, 1.235, 2.2, 0.5, 0.02], [QB, "#f4f4f4", 5, 0, 2.0, -1.235, 2.2, 0.5, 0.02]])), HMC, conts);
    LOADS.forEach((g, k) => many(g, HMC, loadsAt[k]));
    // aisle end markers: a yellow and black post protector at both ends of every row, like a real warehouse
    // (3) forklifts, floor stock and workers in the gaps
    const fork = sheetGeo((() => { const Y = "#f2b600", K = "#1b1c20", Gr = "#565c66", P2 = [];
      P2.push([QB, Y, 5, 0, 0.62, -0.1, 1.1, 0.62, 1.7], [QB, K, 5, 0, 0.55, -1.05, 1.12, 0.8, 0.34], [QB, K, 5, 0, 0.3, -0.1, 1.14, 0.1, 1.72], [QB, "#2a2c31", 5, 0, 1.02, -0.35, 0.56, 0.12, 0.56], [QB, "#2a2c31", 5, 0, 1.3, -0.64, 0.56, 0.56, 0.1, -0.15]);
      [[-0.5, 0.62], [0.5, 0.62], [-0.5, -0.86], [0.5, -0.86]].forEach(([x, z]) => P2.push([QB, K, 5, x, 1.5, z, 0.06, 1.2, 0.06])); P2.push([QB, K, 5, 0, 2.12, -0.12, 1.12, 0.06, 1.62]); for (let k = -2; k <= 2; k++) P2.push([QB, K, 5, k * 0.22, 2.16, -0.12, 0.03, 0.03, 1.56]);
      [-0.36, 0.36].forEach((x) => { P2.push([QB, Gr, 5, x, 1.55, 0.9, 0.1, 3.0, 0.14]); P2.push([QB, "#7d848e", 5, x, 0.1, 1.55, 0.12, 0.05, 1.2]); P2.push([QB, "#7d848e", 5, x, 0.34, 0.99, 0.12, 0.52, 0.05]); });
      P2.push([QB, Gr, 5, 0, 3.0, 0.9, 0.82, 0.1, 0.14], [QB, Gr, 5, 0, 1.6, 0.9, 0.82, 0.08, 0.12], [QB, K, 5, 0, 0.5, 0.98, 0.95, 0.5, 0.04], [QC, K, 5, 0, 1.28, 0.34, 0.34, 0.03, 0.34, 1.0], [QB, "#c8202c", 5, 0.4, 2.26, -0.6, 0.12, 0.14, 0.12]);
      [[-0.55, 0.5, 0.33], [0.55, 0.5, 0.33], [-0.5, -0.72, 0.26], [0.5, -0.72, 0.26]].forEach(([x, z, r]) => P2.push([QC, K, 5, x, r, z, r * 2, 0.24, r * 2, 0, 0, Math.PI / 2], [QC, Y, 5, x + Math.sign(x) * 0.125, r, z, r * 0.9, 0.01, r * 0.9, 0, 0, Math.PI / 2]));
      return P2; })());
    const forks = [], workers = [];
    props.forEach((p, i) => {
      if (i % 3 === 0) { forks.push({ x: p.x, y: p.y, ry: p.ry + (p.sd > 0 ? Math.PI / 2 : -Math.PI / 2) + (rr() - 0.5) * 0.9 }); if (rr() < 0.7) workers.push({ x: p.x + Math.cos(p.h + Math.PI / 2) * 1.9, y: p.y - Math.sin(p.h + Math.PI / 2) * 1.9, sd: p.sd, h: p.h }); }
      else { const k = Math.floor(rr() * 9); [-0.7, 0.7].forEach((lx, q) => { for (let st = 0; st < 1 + Math.floor(rr() * 2); st++) loadsAt2.push({ k: (k + q) % 6, x: p.x + Math.cos(p.ry) * lx, y: p.y - Math.sin(p.ry) * lx, z: st * [1.14, 1.65, 1.54, 1.54, 1.54, 1.54][(k + q) % 6], ry: p.ry + (rr() - 0.5) * 0.3, tint: 0.85 + rr() * 0.15 }); }); if (rr() < 0.4) workers.push({ x: p.x, y: p.y + 0, sd: p.sd, h: p.h, off: 1 }); }
    });
    many(fork, HM, forks);
    LOADS.forEach((g, k) => many(g, HM, loadsAt2.filter((l) => l.k === k)));
    KFANS.length = 0;
    workers.forEach((w, i) => { const o = w.sd * (TYRE_OFF + 0.9), k = trackPos(w.x, w.y).i, x = w.off ? SX[k] + Math.cos(SH[k]) * o : w.x, y = w.off ? SY[k] - Math.sin(SH[k]) * o : w.y; if (trackPos(x, y).dist < TYRE_OFF + 0.6) return;
      const p = friend(["#f2ff3a", "#ff7a1a", "#f2ff3a", "#3fe0e8"][i % 4], 1, { acc: i % 2 ? "cap" : "none", accC: "#f2c200" }); p.position.set(WX(x), 0, WZ(y)); p.rotation.y = Math.atan2(SX[k] - x, SY[k] - y); kartGroup.add(p); KFANS.push({ g: p, i: KFANS.length, f: 0, calm: true }); });

    // ---------- THE BUILDING: steel walls, dock doors, a truss roof with skylights and rows of high-bay lights ----------
    const panel = texOf(512, 512, (g, w, h) => { const gr = g.createLinearGradient(0, 0, 0, h); gr.addColorStop(0, "#aab2bb"); gr.addColorStop(1, "#c6ccd3"); g.fillStyle = gr; g.fillRect(0, 0, w, h); for (let x = 0; x < w; x += 32) { g.fillStyle = "rgba(0,0,0,.10)"; g.fillRect(x, 0, 5, h); g.fillStyle = "rgba(255,255,255,.2)"; g.fillRect(x + 7, 0, 3, h); } g.fillStyle = "rgba(40,44,50,.25)"; g.fillRect(0, 250, w, 4); g.fillStyle = "#24477f"; g.fillRect(0, h - 96, w, 96); g.fillStyle = "#f2c200"; g.fillRect(0, h - 102, w, 8); });
    panel.wrapS = panel.wrapT = T.RepeatWrapping;
    const wall = (x1, y1, x2, y2) => { const L = Math.hypot(x2 - x1, y2 - y1), t = panel.clone(); t.needsUpdate = true; t.repeat.set(L / 12, 1); const m = new T.Mesh(new T.PlaneGeometry(L, HALL.h), new T.MeshStandardMaterial({ map: t, roughness: 0.75, metalness: 0.1, side: T.DoubleSide }));
      m.position.set(WX((x1 + x2) / 2), HALL.h / 2, WZ((y1 + y2) / 2)); m.rotation.y = Math.atan2(x2 - x1, y2 - y1) + Math.PI / 2; m.receiveShadow = true; kartGroup.add(m); };
    wall(HALL.x0, HALL.y0, HALL.x1, HALL.y0); wall(HALL.x1, HALL.y0, HALL.x1, HALL.y1); wall(HALL.x1, HALL.y1, HALL.x0, HALL.y1); wall(HALL.x0, HALL.y1, HALL.x0, HALL.y0);
    // boards on a wall: (x, y) on the wall line, facing into the building
    const onWall = (tex, x, y, w, h, z, basic) => { const m = new T.Mesh(new T.PlaneGeometry(w, h), basic ? new T.MeshBasicMaterial({ map: tex, toneMapped: false }) : new T.MeshStandardMaterial({ map: tex, roughness: 0.6 }));
      const ry = y <= HALL.y0 + 0.5 ? 0 : y >= HALL.y1 - 0.5 ? Math.PI : x <= HALL.x0 + 0.5 ? Math.PI / 2 : -Math.PI / 2; m.position.set(WX(x), z, WZ(y)); m.rotation.y = ry; m.translateZ(0.06); kartGroup.add(m); return m; };
    const dockT = (n) => texOf(256, 256, (g, w, h) => { g.fillStyle = "#3a4048"; g.fillRect(0, 0, w, h); g.fillStyle = "#d9dde2"; g.fillRect(14, 30, w - 28, h - 30); for (let y = 34; y < h; y += 14) { g.fillStyle = "rgba(0,0,0,.16)"; g.fillRect(14, y, w - 28, 3); } g.fillStyle = "#f2c200"; g.fillRect(0, 0, w, 30); g.fillStyle = "#17191d"; g.font = `800 24px ${FONT}`; g.textAlign = "center"; g.textBaseline = "middle"; g.fillText("DOCK " + n, w / 2, 16); g.fillStyle = "#17191d"; g.fillRect(14, h - 14, w - 28, 14); });
    for (let k = 0; HALL.x0 + 14 + k * 15.6 < HALL.x1 - 6; k++) onWall(dockT(k + 1), HALL.x0 + 14 + k * 15.6, HALL.y0, 5.2, 5.2, 2.6);
    for (let k = 0; k < 7; k++) onWall(dockT(k + 14), HALL.x1, HALL.y0 + 14 + k * 19, 5.2, 5.2, 2.6);
    // big banners high on the walls, above the racks: every one is drawn to fit
    const banner = (t, sub, bg, fg) => texOf(2048, 320, (g, w, h) => { g.fillStyle = bg; g.fillRect(0, 0, w, h); g.strokeStyle = fg; g.globalAlpha = 0.5; g.lineWidth = 8; g.strokeRect(14, 14, w - 28, h - 28); g.globalAlpha = 1; g.fillStyle = fg; g.textAlign = "center"; g.textBaseline = "middle"; fitText(g, t, w / 2, sub ? h * 0.4 : h / 2 + 6, w - 140, 170); if (sub) { g.globalAlpha = 0.85; fitText(g, sub, w / 2, h * 0.78, w - 200, 62, 600); g.globalAlpha = 1; } });
    const BAN = [["BIG CRATE GRAND PRIX", "Distribution Centre 7 · home of the 59 km/h forklift", "#b3201f", "#ffffff"], ["BIG CRATE WAREHOUSE", "Everything in bulk since 1987", "#17191d", "#f2c200"], ["ROTISSERIE CHICKEN $4.99", "Still. Somehow.", "#f2c200", "#17191d"], ["HOT DOG AND A DRINK $1.50", "The price that never moves", "#24477f", "#ffffff"], ["MEMBERS RACE FREE", "Show your card at the pit lane", "#2f9e5b", "#ffffff"], ["SAFETY FIRST · THEN LAP TIMES", "No bumping (some bumping)", "#f6f6f2", "#b3201f"], ["TIRE CENTRE", "Buy 3, get the 4th fitted free", "#17191d", "#ffffff"], ["CLEAN UP ON TURN 6", "Mind the forklifts", "#3fe0e8", "#0b1a2a"]].map((b) => banner(...b));
    let bn = 0; for (let x = HALL.x0 + 16; x < HALL.x1 - 10; x += 30.5) { onWall(BAN[bn++ % BAN.length], x, HALL.y0, 22, 3.44, 9.4); onWall(BAN[bn++ % BAN.length], x, HALL.y1, 22, 3.44, 9.4); }
    for (let y = HALL.y0 + 18; y < HALL.y1 - 10; y += 34) { onWall(BAN[bn++ % BAN.length], HALL.x1, y, 22, 3.44, 9.4); onWall(BAN[bn++ % BAN.length], HALL.x0, y, 22, 3.44, 9.4); }
    // roof: dark deck, steel trusses, bright skylight strips and LED high-bay lights with pools of light on the floor
    const roof = new T.Mesh(new T.PlaneGeometry(W, D), new T.MeshStandardMaterial({ color: 0x2a2e35, roughness: 0.9 })); roof.rotation.x = Math.PI / 2; roof.position.set(WX(cx), HALL.h, WZ(cy)); kartGroup.add(roof);
    const steel = []; for (let x = HALL.x0 + 7; x < HALL.x1; x += 14) { steel.push([QB, "#59616d", WX(x), HALL.h - 0.25, WZ(cy), 0.3, 0.22, D], [QB, "#59616d", WX(x), HALL.h - 1.35, WZ(cy), 0.24, 0.2, D]); for (let y = HALL.y0 + 2; y < HALL.y1 - 1; y += 4) steel.push([QB, "#4c535e", WX(x), HALL.h - 0.8, WZ(y + 2), 0.1, 0.1, 4.3, ((y / 4) % 2 ? 1 : -1) * 0.27]); for (let y = HALL.y0 + 12; y < HALL.y1; y += 24) steel.push([QB, "#3f4650", WX(x), (HALL.h - 1.4) / 2, WZ(y), 0.42, HALL.h - 1.4, 0.42]); }
    for (let y = HALL.y0 + 6; y < HALL.y1; y += 12) steel.push([QB, "#474e59", WX(cx), HALL.h - 0.42, WZ(y), W, 0.14, 0.14]);
    for (let y = HALL.y0 + 18; y < HALL.y1; y += 36) steel.push([QC, "#b9c0c8", WX(cx), HALL.h - 2.1, WZ(y), 0.9, W - 8, 0.9, 0, 0, Math.PI / 2]);
    const steelM = new T.Mesh(partsGeo(steel.filter((p) => !(p[0] === QB && p[5] === 0.42 && trackPos(p[2] + 45, p[4] + 30).dist < TYRE_OFF + 1.2))), PROP_M); steelM.frustumCulled = false; kartGroup.add(steelM);
    const glow = [], pools = [];
    for (let y = HALL.y0 + 6; y < HALL.y1; y += 12) for (let x = HALL.x0 + 7; x < HALL.x1; x += 14) { glow.push([QB, "#ffffff", WX(x + 7), HALL.h - 1.9, WZ(y), 1.5, 0.08, 0.5]); pools.push({ x: x + 7, y, z: 0.02 }); }
    for (let x = HALL.x0 + 14; x < HALL.x1; x += 28) glow.push([QB, "#dfeeff", WX(x), HALL.h - 0.03, WZ(cy), 2.2, 0.04, D - 10]);
    const glowM = new T.Mesh(partsGeo(glow), new T.MeshBasicMaterial({ vertexColors: true, toneMapped: false })); glowM.frustumCulled = false; kartGroup.add(glowM);
    const fixt = many(sheetGeo([[QB, "#2b2f36", 5, 0, HALL.h - 1.78, 0, 1.7, 0.2, 0.62], [QB, "#2b2f36", 5, -0.6, HALL.h - 1.0, 0, 0.03, 1.4, 0.03], [QB, "#2b2f36", 5, 0.6, HALL.h - 1.0, 0, 0.03, 1.4, 0.03]]), HM, pools.map((p) => ({ x: p.x, y: p.y })), false); void fixt;
    const poolT = texOf(128, 128, (g) => { const r = g.createRadialGradient(64, 64, 2, 64, 64, 62); r.addColorStop(0, "rgba(255,250,235,.85)"); r.addColorStop(0.4, "rgba(255,248,230,.32)"); r.addColorStop(1, "rgba(255,245,225,0)"); g.fillStyle = r; g.fillRect(0, 0, 128, 128); });
    const poolG = new T.PlaneGeometry(13, 10); poolG.rotateX(-Math.PI / 2);
    const pm = many(poolG, new T.MeshBasicMaterial({ map: poolT, transparent: true, opacity: 0.32, blending: T.AdditiveBlending, depthWrite: false, toneMapped: false, polygonOffset: true, polygonOffsetFactor: -6, polygonOffsetUnits: -6 }), pools, false); if (pm) { pm.receiveShadow = false; pm.renderOrder = 3; }

    // ---------- SIGNS OVER THE TRACK: aisle boards hung from the roof and turn warnings before the bends ----------
    const AISLE = [["AISLE 14", "Paper towels · Bath tissue"], ["AISLE 22", "Snacks · Candy · Nuts"], ["AISLE 31", "Patio · Seasonal"], ["AISLE 08", "Water · Juice · Soda"], ["AISLE 45", "Tires · Batteries"], ["AISLE 17", "Detergent · Cleaning"], ["AISLE 27", "Coffee · Tea"], ["AISLE 39", "Pet food"], ["AISLE 52", "Appliances"], ["AISLE 03", "Bakery supply"]];
    const aisleT = AISLE.map(([a, b2]) => texOf(1024, 320, (g, w, h) => { g.fillStyle = "#b3201f"; g.fillRect(0, 0, w, h); g.fillStyle = "#fff"; g.fillRect(0, h * 0.6, w, h * 0.4); g.textAlign = "center"; g.textBaseline = "middle"; fitText(g, a, w / 2, h * 0.32, w - 80, 170); g.fillStyle = "#17191d"; fitText(g, b2, w / 2, h * 0.8, w - 80, 84, 700); }));
    const turnT = [1, -1].map((dir) => texOf(512, 256, (g, w, h) => { g.fillStyle = "#f2c200"; g.fillRect(0, 0, w, h); g.strokeStyle = "#17191d"; g.lineWidth = 12; g.strokeRect(8, 8, w - 16, h - 16); g.fillStyle = "#17191d"; g.save(); g.translate(w / 2, h / 2); g.scale(dir, 1); g.beginPath(); g.moveTo(-170, -34); g.lineTo(40, -34); g.lineTo(40, -86); g.lineTo(180, 0); g.lineTo(40, 86); g.lineTo(40, 34); g.lineTo(-170, 34); g.closePath(); g.fill(); g.restore(); }));
    const hang = (tex, s, w, h, z0) => { const k = idx(s), z = Math.min(z0 + SZ[k], HALL.h - 1.6 - h / 2), m = new T.Mesh(new T.PlaneGeometry(w, h), new T.MeshStandardMaterial({ map: tex, roughness: 0.55 })); m.position.set(WX(SX[k]), z, WZ(SY[k])); m.rotation.y = SH[k]; kartGroup.add(m);
      const back = new T.Mesh(new T.PlaneGeometry(w, h), lam("#2b2f36")); back.position.copy(m.position); back.rotation.y = SH[k] + Math.PI; back.translateZ(0.02); kartGroup.add(back);
      [-1, 1].forEach((sd) => { const c = new T.Mesh(new T.BoxGeometry(0.03, HALL.h - z - h / 2, 0.03), lam("#30353d")); c.position.set(WX(SX[k] + Math.cos(SH[k]) * sd * (w / 2 - 0.2)), (HALL.h + z + h / 2) / 2, WZ(SY[k] - Math.sin(SH[k]) * sd * (w / 2 - 0.2))); kartGroup.add(c); }); };
    let an = 0;
    for (let i = 0; i < N;) { if (bendy[i]) { i++; continue; } let j = i; while (j < N - 1 && !bendy[j + 1]) j++; const len = (j - i) * DS;
      if (len > 14) { const dir = SK[(j + 8) % N] > 0 ? 0 : 1; hang(turnT[dir], j * DS - 4, 2.6, 1.3, 5.3); }
      if (len > 30) { const cnt = Math.max(1, Math.round(len / 45)); for (let q = 1; q <= cnt; q++) { const s = i * DS + len * q / (cnt + 1); if (Math.abs(s - S0) > 12 && Math.abs(s - (j * DS - 4)) > 10) hang(aisleT[an++ % aisleT.length], s, 5.2, 1.62, 6.1); } }
      i = j + 1; }

    // ---------- DEPARTMENTS: string lights and arbours in the garden centre, a blue cold store with strip curtains,
    //            neon arches and video walls in electronics, bunting over the paddock ----------
    const zBox = [], zGlow = [], zBulb = [], zStrip = [], zFlag = [];
    const at = (i, d, f) => [SX[i] + Math.cos(SH[i]) * d - Math.sin(SH[i]) * (f || 0), SY[i] - Math.sin(SH[i]) * d - Math.cos(SH[i]) * (f || 0)];
    const E2 = TYRE_OFF + 0.75, BULB = ["#ffd98a", "#ff8a8a", "#8affc1", "#8ad1ff"], FLAGC = ["#c8202c", "#f4f4f4", "#2a6fd6", "#ffd84a", "#4ac37a", "#ff7a1a"];
    let coldA = -1, coldB = -1;
    for (let i = 0; i < N; i++) { const zn = zoneAt(SX[i], SY[i]), z0 = SZ[i];
      if (zn === "garden") {
        if (i % 14 === 0) { const [wx, wy] = at(i, 0); zBox.push({ x: wx, y: wy, z: z0 + 5.5, ry: SH[i], sx: E2 * 2, sy: 0.025, sz: 0.025, col: "#20232b" }); for (let q = -5; q <= 5; q++) { const [bx, by] = at(i, q * E2 / 5.2); zBulb.push({ x: bx, y: by, z: z0 + 5.42 - (1 - (q / 5) ** 2) * 0.55, col: BULB[(q + 5 + i) % 4] }); } }
        if (i % 56 === 28 && !bendy[i]) { [-1, 1].forEach((sd) => { const [px, py] = at(i, sd * E2); zBox.push({ x: px, y: py, z: z0 + 2.1, ry: SH[i], sx: 0.22, sy: 4.2, sz: 0.22, col: "#8a5a3a" }); }); const [cx2, cy2] = at(i, 0); zBox.push({ x: cx2, y: cy2, z: z0 + 4.3, ry: SH[i], sx: E2 * 2 + 0.9, sy: 0.2, sz: 0.3, col: "#8a5a3a" }); for (let q = -4; q <= 4; q++) { const [vx, vy] = at(i, q * 1.2); zBox.push({ x: vx, y: vy, z: z0 + 4.46, ry: SH[i], sx: 0.12, sy: 0.12, sz: 1.5, col: "#6a4a2a" }); zBulb.push({ x: vx, y: vy, z: z0 + 4.1, sx: 4.5, sy: 3.4, sz: 4.5, col: q % 2 ? "#3f9b4f" : "#2f8a46" }); } }
      } else if (zn === "cold") { if (coldA < 0) coldA = i; coldB = i;
        if (i % 8 === 0) [-1, 1].forEach((sd) => { const [tx, ty] = at(i, sd * (E2 - 0.1)); zGlow.push({ x: tx, y: ty, z: z0 + 3.3, ry: SH[i], sx: 0.07, sy: 0.07, sz: 2.4, col: "#8fdcff" }); if (i % 16 === 0) zBox.push({ x: tx, y: ty, z: z0 + 1.65, ry: SH[i], sx: 0.1, sy: 3.3, sz: 0.1, col: "#dfe8f0" }); });
      } else if (zn === "tv" && z0 > 4 && i % 22 === 0) { const c2 = (i / 22) % 2 ? "#ff5fb0" : "#5ff0ff"; [-1, 1].forEach((sd) => { const [px, py] = at(i, sd * E2); zGlow.push({ x: px, y: py, z: z0 + 2.2, ry: SH[i], sx: 0.1, sy: 4.4, sz: 0.1, col: c2 }); }); const [cx2, cy2] = at(i, 0); zGlow.push({ x: cx2, y: cy2, z: z0 + 4.4, ry: SH[i], sx: E2 * 2 + 0.1, sy: 0.1, sz: 0.1, col: c2 }); }
      else if (zn === "bulk" && Math.abs(SY[i] - 70) < 0.3 && i % 18 === 0 && Math.abs(i * DS - S0) > 7) { const [wx, wy] = at(i, 0); zBox.push({ x: wx, y: wy, z: 4.75, ry: SH[i], sx: E2 * 2, sy: 0.02, sz: 0.02, col: "#f4f4f4" }); for (let q = -8; q <= 8; q++) { const [fx, fy] = at(i, q * E2 / 8.4); zFlag.push({ x: fx, y: fy, z: 4.75, ry: SH[i], col: FLAGC[(q + 8 + i) % 6] }); } }
    }
    if (coldA >= 0) {
      ribbon(-HW, HW, 0.011, paintMat({ color: 0xcfeaff, transparent: true, opacity: 0.3, depthWrite: false }), 8, coldA, coldB);
      [coldA + 6, coldB - 6].forEach((i) => { [-1, 1].forEach((sd) => { const [px, py] = at(i, sd * E2); zBox.push({ x: px, y: py, z: SZ[i] + 2.7, ry: SH[i], sx: 0.3, sy: 5.4, sz: 0.3, col: "#2a6fd6" }); }); const [cx2, cy2] = at(i, 0); zBox.push({ x: cx2, y: cy2, z: SZ[i] + 5.55, ry: SH[i], sx: E2 * 2 + 0.3, sy: 0.5, sz: 0.34, col: "#2a6fd6" });
        for (let q = -8; q <= 8; q++) { const [vx, vy] = at(i, q * E2 / 8.3); zStrip.push({ x: vx, y: vy, z: SZ[i] + 3.95 + (Math.abs(q) > 6 ? -0.9 : 0), ry: SH[i], sx: 0.56, sy: Math.abs(q) > 6 ? 4.5 : 2.7, sz: 0.02 }); } });
      const coldT = texOf(1024, 320, (g, w, h) => { g.fillStyle = "#0f3d7a"; g.fillRect(0, 0, w, h); g.fillStyle = "#eaf6ff"; g.textAlign = "center"; g.textBaseline = "middle"; fitText(g, "COLD STORAGE", w / 2, h * 0.36, w - 80, 150); g.fillStyle = "#8fdcff"; fitText(g, "minus 18 degrees · shut the curtain behind you", w / 2, h * 0.78, w - 80, 70, 700); });
      hang(coldT, (coldA + 14) * DS, 5.6, 1.75, 6.9);
    }
    many(new T.BoxGeometry(1, 1, 1), new T.MeshStandardMaterial({ color: 0xffffff, roughness: 0.7 }), zBox);
    many(new T.BoxGeometry(1, 1, 1), new T.MeshBasicMaterial({ color: 0xffffff, toneMapped: false }), zGlow, false);
    many(new T.SphereGeometry(0.085, 8, 6), new T.MeshBasicMaterial({ color: 0xffffff, toneMapped: false }), zBulb, false);
    many(new T.BoxGeometry(1, 1, 1), new T.MeshStandardMaterial({ color: 0xbfe6ff, transparent: true, opacity: 0.42, roughness: 0.2, depthWrite: false }), zStrip.map((o) => Object.assign(o, { col: "#ffffff" })), false);
    { const fg = new T.ConeGeometry(0.2, 0.42, 3); fg.rotateX(Math.PI); fg.scale(1, 1, 0.08); fg.translate(0, -0.21, 0); many(fg, new T.MeshStandardMaterial({ color: 0xffffff, roughness: 0.7, side: T.DoubleSide }), zFlag, false); }
    // video walls beside the mezzanine, and one big screen over it
    const tvOver = (x, y) => { const k = trackPos(x, y).i, m = new T.Mesh(new T.PlaneGeometry(9.6, 3.2), new T.MeshBasicMaterial({ map: tvTex, toneMapped: false })); m.position.set(WX(SX[k]), SZ[k] + 5.6, WZ(SY[k])); m.rotation.y = SH[k]; kartGroup.add(m); const bk = new T.Mesh(new T.BoxGeometry(10, 3.6, 0.2), lam("#17191d")); bk.position.copy(m.position); bk.rotation.y = SH[k]; bk.translateZ(-0.4); kartGroup.add(bk); };
    tvCan = document.createElement("canvas"); tvCan.width = 512; tvCan.height = 256; tvTex = new T.CanvasTexture(tvCan); tvTex.encoding = T.sRGBEncoding; drawTV(0);
    tvOver(222, 24); tvOver(222, 50);
    [[14, 1], [44, 1], [30, -1]].forEach(([y, sd]) => { const m = new T.Mesh(new T.PlaneGeometry(11, 5.5), new T.MeshBasicMaterial({ map: tvTex, toneMapped: false })); m.position.set(WX(222 + sd * (TYRE_OFF + 1.6)), 6.6 + 3.6, WZ(y)); m.rotation.y = sd > 0 ? -Math.PI / 2 : Math.PI / 2; kartGroup.add(m);
      const fr = new T.Mesh(new T.BoxGeometry(0.3, 6.0, 11.5), lam("#17191d")); fr.position.copy(m.position); fr.position.x += sd * 0.17; kartGroup.add(fr); [-4.5, 4.5].forEach((dz) => { const pp = new T.Mesh(new T.BoxGeometry(0.3, 7.4, 0.3), lam("#17191d")); pp.position.set(fr.position.x, 3.7, WZ(y + dz)); kartGroup.add(pp); }); });

    // ---------- START LINE: gantry with five lights, timing tower, flag marshal, grandstand, pit lane ----------
    const post = (o) => { const m = new T.Mesh(new T.BoxGeometry(0.34, 5.6, 0.34), lam("#2b2f36")); m.position.set(WX(gx + rxv * o), 2.8, WZ(gy + ryv * o)); m.castShadow = true; kartGroup.add(m); };
    post(-(TYRE_OFF + 0.7)); post(TYRE_OFF + 0.7);
    const beamG = new T.Mesh(new T.BoxGeometry((TYRE_OFF + 0.7) * 2 + 0.34, 1.0, 0.44), lam("#1d1f24")); beamG.position.set(WX(gx), 5.1, WZ(gy)); beamG.rotation.y = h0; beamG.castShadow = true; kartGroup.add(beamG);
    const banT = texOf(2048, 200, (g, w, h) => { for (let i = 0; i < 64; i++) for (let j = 0; j < 2; j++) { g.fillStyle = (i + j) % 2 ? "#111" : "#f4f4f4"; g.fillRect(i * 32, j * 20, 32, 20); g.fillRect(i * 32, h - 40 + j * 20, 32, 20); } g.fillStyle = "#b3201f"; g.fillRect(0, 40, w, h - 80); g.fillStyle = "#fff"; g.textAlign = "center"; g.textBaseline = "middle"; fitText(g, "BIG CRATE GRAND PRIX", w / 2, h / 2 + 4, w - 200, 104); });
    [0, Math.PI].forEach((r) => { const b = new T.Mesh(new T.PlaneGeometry((TYRE_OFF + 0.7) * 2, 1.02), new T.MeshStandardMaterial({ map: banT, roughness: 0.6 })); b.position.set(WX(gx), 6.12, WZ(gy)); b.rotation.y = h0 + r; b.translateZ(0.23); kartGroup.add(b); });
    startLamps = []; for (let k = 0; k < 5; k++) { const m = new T.Mesh(new T.SphereGeometry(0.2, 14, 10), LAMP_OFF); m.position.set(WX(gx + rxv * (k - 2) * 0.62), 5.1, WZ(gy + ryv * (k - 2) * 0.62)); m.rotation.y = h0; m.translateZ(0.24); kartGroup.add(m); startLamps.push(m); }
    timingCan = document.createElement("canvas"); timingCan.width = 256; timingCan.height = 512; timingTex = new T.CanvasTexture(timingCan); timingTex.encoding = T.sRGBEncoding;
    const tower = new T.Mesh(new T.BoxGeometry(2.4, 7.4, 1.2), lam("#1d1f24")); tower.position.set(WX(178), 3.7, WZ(78.5)); tower.castShadow = true; kartGroup.add(tower);
    [Math.PI, Math.PI / 2, -Math.PI / 2].forEach((r) => { const s = new T.Mesh(new T.PlaneGeometry(r === Math.PI ? 2.1 : 1.0, 4.2), new T.MeshBasicMaterial({ map: timingTex, toneMapped: false })); s.position.set(WX(178), 4.9, WZ(78.5)); s.rotation.y = r; s.translateZ(r === Math.PI ? 0.61 : 1.21); kartGroup.add(s); });
    kartFlag = friend("#ff7a1a", 1, { acc: "cap", accC: "#ff7a1a" }); const mo = TYRE_OFF + 1.7, fsd = ryv * mo > 0 ? 1 : -1; kartFlag.position.set(WX(gx + rxv * mo * fsd + Math.sin(h0) * 2.4), 0.4, WZ(gy + ryv * mo * fsd + Math.cos(h0) * 2.4)); kartFlag.rotation.y = Math.PI; kartGroup.add(kartFlag);
    const mstand = new T.Mesh(new T.BoxGeometry(1.3, 0.4, 1.3), lam("#f2c200")); mstand.position.copy(kartFlag.position); mstand.position.y = 0.2; mstand.castShadow = true; kartGroup.add(mstand);
    const flagTex = texOf(64, 48, (g) => { for (let i = 0; i < 8; i++) for (let j = 0; j < 6; j++) { g.fillStyle = (i + j) % 2 ? "#111" : "#fff"; g.fillRect(i * 8, j * 8, 8, 8); } });
    const flagM = new T.Mesh(new T.PlaneGeometry(0.6, 0.45), new T.MeshStandardMaterial({ map: flagTex, side: T.DoubleSide })); flagM.position.set(0.3, 0.0, 0); const stick = new T.Group(); stick.add(flagM); const st = new T.Mesh(new T.BoxGeometry(0.03, 0.9, 0.03), lam("#6a4a2a")); st.position.y = -0.2; stick.add(st); stick.position.set(-0.32, 1.9, 0.1); kartFlag.add(stick); kartFlag.userData.flag = stick;
    // grandstand on the south wall, facing the start straight
    const SX0 = 128, SX1 = 172, stand = partsGeo((() => { const P2 = []; for (let r = 0; r < 5; r++) { const top = 0.5 + r * 0.75, y = 78.3 + r * 1.15; P2.push([QB, "#59616d", WX((SX0 + SX1) / 2), top / 2, WZ(y), SX1 - SX0, top, 1.15]); P2.push([QB, ["#c8202c", "#2a6fd6", "#f2c200", "#4ac37a", "#ff7a1a"][r], WX((SX0 + SX1) / 2), top + 0.04, WZ(y + 0.25), SX1 - SX0 - 0.4, 0.08, 0.45]); }
      P2.push([QB, "#3a404a", WX((SX0 + SX1) / 2), 0.55, WZ(77.6), SX1 - SX0, 1.1, 0.08]); [SX0, SX1].forEach((x) => P2.push([QB, "#3a404a", WX(x), 2.0, WZ(80.6), 0.12, 4.0, 5.8])); return P2; })());
    const standM = new T.Mesh(stand, PROP_M); standM.castShadow = true; standM.receiveShadow = true; kartGroup.add(standM);
    for (let r = 0; r < 5; r++) for (let k = 0; k < 20; k++) { if (rr() < 0.3) continue; const p = friend(pickR(["#c8202c", "#2a6fd6", "#ffd84a", "#4ac37a", "#ff7a1a", "#ff6fa8", "#3fe0e8", "#f4f1e8"]), 1), sx = SX0 + 1.4 + k * 2.15 + (r % 2) * 0.9, sy = 78.3 + r * 1.15 - 0.1, sf = 0.5 + r * 0.75 + 0.02;
      p.position.set(WX(sx), sf, WZ(sy)); p.rotation.y = Math.PI; kartGroup.add(p); KFANS.push({ g: p, i: KFANS.length, f: sf }); }
    // pit lane: spare karts, tool chests, stacks of spare tyres, fuel drums
    for (let k = 0; k < 7; k++) { const kk = mkKart(["#c8202c", "#2a6fd6", "#ffd84a", "#4ac37a", "#ff7a1a", "#ffffff", "#C45BE0"][k], k + 7); kk.g.visible = true; kk.g.position.set(WX(186 + k * 5.2), 0, WZ(80.4)); kk.g.rotation.y = Math.PI + (rr() - 0.5) * 0.2; }
    const pit = []; for (let k = 0; k < 6; k++) { pit.push([QB, k % 2 ? "#b3201f" : "#24477f", WX(188.6 + k * 5.2), 0.55, WZ(83.2), 1.3, 1.1, 0.6], [QB, "#17191d", WX(188.6 + k * 5.2), 1.12, WZ(83.2), 1.34, 0.05, 0.64]); for (let t = 0; t < 4; t++) pit.push([QC, "#1e2024", WX(183.6 + k * 5.2), 0.12 + t * 0.24, WZ(83.1), 0.6, 0.23, 0.6]); }
    const pitM = new T.Mesh(partsGeo(pit), PROP_M); pitM.castShadow = true; kartGroup.add(pitM);
    onWall(texOf(1024, 200, (g, w, h) => { g.fillStyle = "#17191d"; g.fillRect(0, 0, w, h); g.fillStyle = "#f2c200"; g.textAlign = "center"; g.textBaseline = "middle"; fitText(g, "PIT LANE · KART SERVICE", w / 2, h / 2 + 4, w - 80, 120); }), 205, HALL.y1, 16, 3.1, 5.4);
    // the way back to the store
    onWall(texOf(1024, 200, (g, w, h) => { g.fillStyle = "#17191d"; g.fillRect(0, 0, w, h); g.fillStyle = "#fff"; g.textAlign = "center"; g.textBaseline = "middle"; fitText(g, "← TIRE CENTRE · BACK TO THE STORE", w / 2, h / 2 + 4, w - 80, 110); }), HALL.x0, 73, 12, 2.34, 5.2);
    const sd2 = new T.Mesh(new T.PlaneGeometry(5, 3.6), new T.MeshStandardMaterial({ color: 0x59616d, roughness: 0.45, metalness: 0.5 })); sd2.position.set(WX(HALL.x0 + 0.07), 1.8, WZ(73)); sd2.rotation.y = Math.PI / 2; kartGroup.add(sd2);
    // cones mark the tightest apexes (they fly when hit)
    const coneG = partsGeo([[QK, "#ff7a1a", 0, 0.3, 0, 0.3, 0.56, 0.3], [QC, "#ffffff", 0, 0.32, 0, 0.21, 0.07, 0.21], [QB, "#1f2329", 0, 0.02, 0, 0.36, 0.04, 0.36]]);
    for (let i = 0; i < N; i += 9) { if (Math.abs(SK[i]) < 0.1 || SZ[i] > 0.03) continue; const side = SK[i] > 0 ? 1 : -1, o = side * (HW - 1.25), x = SX[i] + Math.cos(SH[i]) * o, y = SY[i] - Math.sin(SH[i]) * o; const m = new T.Mesh(coneG, PROP_M); m.castShadow = true; kartGroup.add(m); CONES.push({ m, hx: x, hy: y, x, y, z: 0, vx: 0, vy: 0, vz: 0, rx: 0, rz: 0 }); }
    CONES.forEach((c) => c.m.position.set(WX(c.x), 0, WZ(c.y)));
    buildItems();
    window.WH_KART = { conts: conts.length, bays: bays.length, loads: loadsAt.reduce((a, l) => a + l.length, 0), rails: rails.length, tyres: tyrePts.length * 3, props: props.length, len: Math.round(TLEN) };
  }
  const loadsAt2 = [];
  function gridSpot(k) { const row = Math.floor(k / 2), sd = k % 2 ? 1 : -1, s = S0 - 3.2 - row * 4.2 - (k % 2) * 1.6, p = trackAt(s), o = sd * 1.7; return [p[0] + Math.cos(p[2]) * o, p[1] - Math.sin(p[2]) * o, p[2], s, o]; }
  // ---- the go-kart, like Ben's picture: white tube frame, black bucket seat, wide slicks, rear wing, engine on the left ----
  function kartGeo(col, num) {
    const Wt = "#f3f3f1", Bk = "#141518", Sv = "#b9bec6", P2 = [];
    const tube = (x1, y1, z1, x2, y2, z2, r, c) => { const dx = x2 - x1, dy = y2 - y1, dz = z2 - z1, L = Math.hypot(dx, dy, dz); const e = new T.Euler().setFromQuaternion(new T.Quaternion().setFromUnitVectors(new T.Vector3(0, 1, 0), new T.Vector3(dx / L, dy / L, dz / L))); P2.push([QC, c || Wt, (x1 + x2) / 2, (y1 + y2) / 2, (z1 + z2) / 2, r || 0.05, L, r || 0.05, e.x, e.y, e.z]); };
    // main rails, cross members, nose loop and bumpers
    [-1, 1].forEach((s) => { tube(s * 0.3, 0.1, -0.75, s * 0.3, 0.1, 0.55); tube(s * 0.3, 0.1, 0.55, s * 0.16, 0.12, 0.92); tube(s * 0.62, 0.15, -0.3, s * 0.62, 0.15, 0.3); tube(s * 0.62, 0.15, -0.3, s * 0.3, 0.1, -0.42); tube(s * 0.62, 0.15, 0.3, s * 0.3, 0.1, 0.42); tube(s * 0.3, 0.1, -0.75, s * 0.45, 0.24, -1.02); });
    tube(-0.3, 0.1, -0.2, 0.3, 0.1, -0.2); tube(-0.3, 0.1, 0.35, 0.3, 0.1, 0.35); tube(-0.3, 0.1, -0.7, 0.3, 0.1, -0.7);
    tube(-0.5, 0.14, 1.02, 0.5, 0.14, 1.02); [-1, 1].forEach((s) => { tube(s * 0.5, 0.14, 1.02, s * 0.16, 0.12, 0.92); P2.push([QC, Bk, s * 0.53, 0.14, 1.02, 0.11, 0.08, 0.11, 0, 0, Math.PI / 2]); });
    tube(-0.45, 0.24, -1.02, 0.45, 0.24, -1.02);
    P2.push([QB, "#3a3d44", 0, 0.08, 0.1, 0.56, 0.02, 0.9]);                                          // floor tray
    // bucket seat
    P2.push([QB, Bk, 0, 0.17, -0.22, 0.44, 0.08, 0.42], [QB, Bk, 0, 0.47, -0.44, 0.46, 0.6, 0.07, -0.32], [QB, Bk, -0.24, 0.32, -0.28, 0.05, 0.34, 0.46, -0.1], [QB, Bk, 0.24, 0.32, -0.28, 0.05, 0.34, 0.46, -0.1]);
    tube(-0.22, 0.12, -0.15, -0.22, 0.55, -0.5, 0.02, Sv); tube(0.22, 0.12, -0.15, 0.22, 0.55, -0.5, 0.02, Sv);
    // steering column and wheel
    tube(0, 0.12, 0.62, 0, 0.5, 0.26, 0.022, Sv);
    P2.push([QT, Bk, 0, 0.53, 0.24, 0.32, 0.32, 0.32, -0.95], [QC, Sv, 0, 0.53, 0.24, 0.06, 0.04, 0.06, 0.62]);
    // pedals
    [-0.1, 0.1].forEach((x, k) => P2.push([QB, k ? "#2a2d33" : Sv, x, 0.16, 0.74, 0.08, 0.16, 0.03, -0.4]));
    // number panel on the nose in the racer's colour
    P2.push([QB, col, 0, 0.27, 0.9, 0.5, 0.26, 0.04, 0.35], [QB, "#ffffff", 0, 0.28, 0.92, 0.18, 0.16, 0.045, 0.35]);
    // wheels: slicks with silver rims (fronts narrower)
    [[-0.55, 0.62, 0.135, 0.16], [0.55, 0.62, 0.135, 0.16], [-0.6, -0.66, 0.15, 0.23], [0.6, -0.66, 0.15, 0.23]].forEach(([x, z, r, w]) => {
      P2.push([QC, Bk, x, r, z, r * 2, w, r * 2, 0, 0, Math.PI / 2]); const s = Math.sign(x); P2.push([QC, Sv, x + s * (w / 2 + 0.003), r, z, r * 1.25, 0.01, r * 1.25, 0, 0, Math.PI / 2], [QC, "#8a9098", x + s * (w / 2 + 0.006), r, z, r * 0.45, 0.012, r * 0.45, 0, 0, Math.PI / 2]); });
    tube(-0.62, 0.15, -0.66, 0.62, 0.15, -0.66, 0.025, Sv);                                            // rear axle
    [-1, 1].forEach((s) => tube(s * 0.3, 0.12, 0.62, s * 0.46, 0.135, 0.62, 0.02, Sv));                // front stub axles
    // engine (left side behind the seat): block, finned head, red air box, silver exhaust
    P2.push([QB, "#2a2d33", -0.36, 0.3, -0.5, 0.24, 0.3, 0.3], [QB, "#c8202c", -0.36, 0.5, -0.5, 0.26, 0.08, 0.32]);
    for (let k = 0; k < 4; k++) P2.push([QB, Sv, -0.36, 0.56 + k * 0.035, -0.5, 0.2, 0.015, 0.26]);
    P2.push([QC, "#c8202c", -0.36, 0.34, -0.25, 0.14, 0.2, 0.14, Math.PI / 2]);
    tube(-0.36, 0.38, -0.66, -0.42, 0.42, -0.95, 0.04, Sv); tube(-0.42, 0.42, -0.95, -0.2, 0.42, -1.08, 0.04, Sv);
    P2.push([QB, "#2a2d33", 0.3, 0.2, -0.55, 0.12, 0.18, 0.22]);                                      // fuel tank / battery box
    // rear wing on two struts, end plates in the racer's colour
    tube(-0.28, 0.24, -0.9, -0.24, 0.98, -1.06, 0.025, "#2a2d33"); tube(0.28, 0.24, -0.9, 0.24, 0.98, -1.06, 0.025, "#2a2d33");
    P2.push([QB, Bk, 0, 1.0, -1.1, 1.05, 0.03, 0.3, 0.18], [QB, col, -0.53, 0.98, -1.1, 0.02, 0.22, 0.36], [QB, col, 0.53, 0.98, -1.1, 0.02, 0.22, 0.36]);
    void num;
    return partsGeo(P2);
  }
  const HELMET_G = partsGeo([[QB, "#ffffff", 0, 0.21, 0, 0.47, 0.12, 0.47], [QB, "#ffffff", 0, 0.02, -0.21, 0.47, 0.42, 0.07], [QB, "#ffffff", -0.215, 0.02, 0, 0.06, 0.4, 0.45], [QB, "#ffffff", 0.215, 0.02, 0, 0.06, 0.4, 0.45], [QB, "#ffffff", 0, -0.17, 0.2, 0.47, 0.07, 0.07], [QB, "#1a2a3a", 0, 0.13, 0.215, 0.43, 0.06, 0.03]]);
  function addHelmet(p, col) { if (p.helmet) return; const m = new T.Mesh(HELMET_G, new T.MeshStandardMaterial({ color: col, roughness: 0.35, metalness: 0.1 })); const H = p.g.userData.H; m.position.set(0, H.headY + 0.02, 0); m.visible = false; p.g.add(m); p.helmet = m; }
  const SHADOW_T = texOf(64, 64, (g) => { const r = g.createRadialGradient(32, 32, 4, 32, 32, 31); r.addColorStop(0, "rgba(0,0,0,.55)"); r.addColorStop(1, "rgba(0,0,0,0)"); g.fillStyle = r; g.fillRect(0, 0, 64, 64); });
  const SHADOW_M = new T.MeshBasicMaterial({ map: SHADOW_T, transparent: true, depthWrite: false });
  function mkKart(col, num) { const g = new T.Group(); const m = new T.Mesh(kartGeo(col, num), PROP_M); m.castShadow = true; g.add(m); const sh = new T.Mesh(new T.PlaneGeometry(1.6, 2.4), SHADOW_M); sh.rotation.x = -Math.PI / 2; sh.position.y = 0.008; g.add(sh); g.visible = false; kartGroup.add(g); return { g, col }; }
  // drift sparks
  const SPARK_G = new T.BoxGeometry(0.05, 0.05, 0.05), SPARK_B = new T.MeshBasicMaterial({ color: 0x55c8ff, toneMapped: false }), SPARK_O = new T.MeshBasicMaterial({ color: 0xffa62a, toneMapped: false });
  const SPARKS = []; for (let i = 0; i < 40; i++) { const m = new T.Mesh(SPARK_G, SPARK_B); m.visible = false; kartGroup.add(m); SPARKS.push({ m, t: 0, v: [0, 0, 0] }); }
  let sparkI = 0;
  let sparkZ = 0;
  function spark(x, y, h, big) { const s = SPARKS[sparkI++ % SPARKS.length]; s.m.material = big ? SPARK_O : SPARK_B; s.m.visible = true; s.t = 0.35; s.gz = sparkZ; s.m.position.set(WX(x), sparkZ + 0.08, WZ(y)); s.v = [(rr() - 0.5) * 2 + Math.sin(h) * 2, 1 + rr() * 1.5, (rr() - 0.5) * 2 + Math.cos(h) * 2]; }
  // the engine note of your own kart
  // the engine of your own kart: a small four-stroke single. Each bang of the exhaust is a short thump
  // (not a buzzing tone), slightly uneven like a real engine; revs follow your speed through a slipping clutch
  let ENG = null, ENG_BUF = null;
  function engineBuf() {
    if (ENG_BUF) return ENG_BUF; const a = SND.ctx, sr = a.sampleRate, secs = 2, N = Math.floor(sr * secs), buf = a.createBuffer(1, N, sr), d = buf.getChannelData(0), F = 30;
    let seed = 12345; const rnd = () => ((seed = (seed * 16807) % 2147483647) / 2147483647);
    for (let k = 0; k < F * secs; k++) {
      const t0 = Math.floor((k / F + (rnd() - 0.5) * 0.0016) * sr), amp = 0.75 + rnd() * 0.5, f1 = 88 + rnd() * 10, f2 = 215 + rnd() * 30, f3 = 520 + rnd() * 120, len = Math.floor(sr * 0.045);
      for (let i = 0; i < len; i++) { const t = i / sr, env = Math.exp(-t * 95) * (1 - Math.exp(-t * 1400));
        d[(t0 + i + N) % N] += amp * env * (Math.sin(TAU * f1 * t) * 0.9 + Math.sin(TAU * f2 * t + 0.7) * 0.42 + Math.sin(TAU * f3 * t) * 0.14 * Math.exp(-t * 160) + (rnd() * 2 - 1) * 0.3 * Math.exp(-t * 240)); }
    }
    let mx = 0; for (let i = 0; i < N; i++) mx = Math.max(mx, Math.abs(d[i])); for (let i = 0; i < N; i++) d[i] *= 0.9 / mx;
    return (ENG_BUF = buf);
  }
  const ENG_VOL = { off: 0, quiet: 0.45, normal: 1 };
  function engineOn() {
    if (ENG || !sndOK() || !ENG_VOL[OPT.eng]) return; const a = SND.ctx, src = a.createBufferSource(), lp = a.createBiquadFilter(), hp = a.createBiquadFilter(), g = a.createGain();
    src.buffer = engineBuf(); src.loop = true; src.playbackRate.value = 0.75; lp.type = "lowpass"; lp.frequency.value = 500; lp.Q.value = 0.4; hp.type = "highpass"; hp.frequency.value = 45; g.gain.value = 0.0001;
    src.connect(hp); hp.connect(lp); lp.connect(g); g.connect(SND.out); src.start();
    // a soft breath of intake and tyre noise that grows with speed
    const ns = a.createBufferSource(), nf = a.createBiquadFilter(), ng = a.createGain(); ns.buffer = SND.noise; ns.loop = true; nf.type = "bandpass"; nf.frequency.value = 900; nf.Q.value = 0.6; ng.gain.value = 0.0001; ns.connect(nf); nf.connect(ng); ng.connect(SND.out); ns.start();
    ENG = { src, lp, g, ns, nf, ng, rev: 0.1 };
  }
  function engineOff() { if (!ENG) return; try { const t = SND.ctx.currentTime; ENG.g.gain.setTargetAtTime(0.0001, t, 0.05); ENG.ng.gain.setTargetAtTime(0.0001, t, 0.05); ENG.src.stop(t + 0.3); ENG.ns.stop(t + 0.3); } catch (e) { } ENG = null; }
  function engineSet(v, thr, dt) {
    if (!ENG) return; const t = SND.ctx.currentTime, vol = ENG_VOL[OPT.eng] || 0, sp = Math.min(1.15, Math.abs(v) / 16.5);
    // clutch: at low speed the revs rise with the pedal, then lock to the wheels
    const want = Math.max(sp, thr > 0 ? 0.3 + (1 - sp) * 0.08 : 0.06); ENG.rev += (want - ENG.rev) * Math.min(1, (dt || 0.016) * (want > ENG.rev ? 5 : 3));
    ENG.src.playbackRate.setTargetAtTime(0.72 + ENG.rev * 1.5, t, 0.03);
    ENG.lp.frequency.setTargetAtTime(380 + ENG.rev * 900 + thr * 900, t, 0.06);
    ENG.g.gain.setTargetAtTime(vol * (0.05 + thr * 0.055 + ENG.rev * 0.02), t, 0.07);
    ENG.nf.frequency.setTargetAtTime(700 + sp * 900, t, 0.1); ENG.ng.gain.setTargetAtTime(vol * sp * sp * 0.035, t, 0.1);
  }
  const RACERS = [];
  // ---- ability pickups (round 4): drive through a mystery parcel, get one ability, Space uses it ----
  // round 5: 8 more, one for each kind of item kart racers are known for that we were missing
  const ITEMS = [
    { id: "turbo", name: "Turbo can", col: "#ff7a1a", tip: "a burst of speed", w: [2, 3, 3, 3, 2, 2] },
    { id: "tape", name: "Tape roll", col: "#c9a36b", tip: "rolls ahead and spins out the first kart it hits", w: [2, 3, 3, 3, 2, 2] },
    { id: "zap", name: "Price gun", col: "#ff3b4a", tip: "chases the racer in front of you", w: [0, 1, 2, 3, 3, 2] },
    { id: "sign", name: "Wet floor sign", col: "#f2c200", tip: "drops behind you", w: [4, 3, 2, 1, 1, 0] },
    { id: "wrap", name: "Bubble wrap", col: "#9fe8ff", tip: "blocks one hit", w: [3, 2, 2, 1, 1, 1] },
    { id: "horn", name: "Air horn", col: "#c8202c", tip: "blasts every kart near you", w: [1, 1, 2, 2, 1, 1] },
    { id: "jack", name: "Rocket pallet jack", col: "#3fe0e8", tip: "flies you up the track, nothing can stop you", w: [0, 0, 0, 1, 2, 3] },
    { id: "six", name: "Turbo six-pack", col: "#ff7a1a", tip: "three bursts of speed", w: [0, 0, 1, 2, 3, 3] },
    { id: "spring", name: "Pogo spring", col: "#4ac37a", tip: "a big hop over trouble, with a push", w: [2, 2, 2, 1, 1, 1] },
    { id: "drone", name: "Recall drone", col: "#2a6fd6", tip: "flies to 1st place and drops a crate on them", w: [0, 0, 1, 1, 2, 2] },
    { id: "cut", name: "Power cut", col: "#ffd84a", tip: "lights out: everyone else slows down", w: [0, 0, 0, 1, 1, 2] },
    { id: "nuts", name: "Packing peanuts", col: "#f4ead8", tip: "covers the view of everyone ahead of you", w: [0, 1, 2, 2, 2, 2] },
    { id: "claw", name: "Grabber claw", col: "#C45BE0", tip: "takes another racer's pickup", w: [0, 1, 1, 2, 2, 2] },
    { id: "paint", name: "Paint bomb", col: "#ff6fa8", tip: "lobbed ahead, bursts over everything near it", w: [1, 2, 2, 2, 2, 1] },
    { id: "vest", name: "Hi-vis vest", col: "#f2ff3a", tip: "faster, and nothing can hurt you for a while", w: [0, 0, 1, 1, 2, 3] },
  ];
  const ITEM = {}; ITEMS.forEach((it, k) => { it.k = k; ITEM[it.id] = it; });
  function pickItem(place) { const p = clamp(place - 1, 0, 5); let tot = 0; ITEMS.forEach((it) => (tot += it.w[p])); let r = rr() * tot; for (const it of ITEMS) { r -= it.w[p]; if (r < 0) return it; } return ITEMS[0]; }
  // little pictures for the box on screen
  function drawItem(g, it, S) {
    g.clearRect(0, 0, S, S); g.save(); g.translate(S / 2, S / 2); g.scale(S / 64, S / 64); g.lineJoin = "round"; g.lineCap = "round";
    const id = it.id;
    if (id === "turbo") { g.fillStyle = "#ff7a1a"; g.fillRect(-11, -18, 22, 38); g.fillStyle = "#d9dde2"; g.fillRect(-11, -22, 22, 5); g.fillRect(-11, 19, 22, 4); g.fillStyle = "#fff"; g.beginPath(); g.moveTo(3, -13); g.lineTo(-7, 3); g.lineTo(-1, 3); g.lineTo(-4, 15); g.lineTo(8, -3); g.lineTo(1, -3); g.closePath(); g.fill(); }
    else if (id === "tape") { g.fillStyle = "#c9a36b"; g.beginPath(); g.arc(0, 0, 22, 0, TAU); g.fill(); g.fillStyle = "#8a6a3c"; g.beginPath(); g.arc(0, 0, 12, 0, TAU); g.fill(); g.fillStyle = "#14172b"; g.beginPath(); g.arc(0, 0, 8, 0, TAU); g.fill(); g.fillStyle = "#e9d4a8"; g.fillRect(14, 12, 16, 7); }
    else if (id === "zap") { g.fillStyle = "#ff3b4a"; g.fillRect(-20, -14, 30, 14); g.fillRect(-10, 0, 10, 20); g.fillStyle = "#fff"; g.fillRect(10, -12, 14, 10); g.fillStyle = "#17191d"; g.font = "800 9px sans-serif"; g.fillText("$", 14, -4); g.fillStyle = "#b3201f"; g.fillRect(-2, 2, 8, 4); }
    else if (id === "sign") { g.fillStyle = "#f2c200"; g.beginPath(); g.moveTo(0, -24); g.lineTo(18, 22); g.lineTo(-18, 22); g.closePath(); g.fill(); g.fillStyle = "#17191d"; g.fillRect(-2.5, -8, 5, 14); g.beginPath(); g.arc(0, 13, 3, 0, TAU); g.fill(); }
    else if (id === "wrap") { g.fillStyle = "rgba(159,232,255,.35)"; g.strokeStyle = "#9fe8ff"; g.lineWidth = 3; g.beginPath(); g.arc(0, 0, 22, 0, TAU); g.fill(); g.stroke(); g.fillStyle = "rgba(255,255,255,.8)"; for (let a = 0; a < 7; a++) { g.beginPath(); g.arc(Math.cos(a * 0.9) * 11, Math.sin(a * 0.9) * 11, 3.4, 0, TAU); g.fill(); } g.beginPath(); g.arc(0, 0, 3.4, 0, TAU); g.fill(); }
    else if (id === "horn") { g.fillStyle = "#c8202c"; g.fillRect(-22, -7, 12, 24); g.fillStyle = "#d9dde2"; g.beginPath(); g.moveTo(-10, -6); g.lineTo(12, -18); g.lineTo(12, 14); g.lineTo(-10, 4); g.closePath(); g.fill(); g.strokeStyle = "#fff"; g.lineWidth = 3; [18, 24].forEach((r) => { g.beginPath(); g.arc(8, -2, r, -0.6, 0.6); g.stroke(); }); }
    else if (id === "six") { [-16, 0, 16].forEach((x) => { g.fillStyle = "#ff7a1a"; g.fillRect(x - 6, -14, 12, 30); g.fillStyle = "#d9dde2"; g.fillRect(x - 6, -17, 12, 4); g.fillStyle = "#fff"; g.fillRect(x - 2, -6, 4, 12); }); }
    else if (id === "spring") { g.strokeStyle = "#4ac37a"; g.lineWidth = 5; g.beginPath(); for (let k = 0; k <= 5; k++) g.lineTo(k % 2 ? 14 : -14, 20 - k * 7); g.stroke(); g.fillStyle = "#d9dde2"; g.fillRect(-18, 20, 36, 5); g.fillRect(-18, -22, 36, 5); }
    else if (id === "drone") { g.fillStyle = "#2a6fd6"; g.fillRect(-10, -10, 20, 10); g.strokeStyle = "#d9dde2"; g.lineWidth = 3; g.beginPath(); g.moveTo(-24, -14); g.lineTo(24, -14); g.stroke(); g.fillStyle = "#d9dde2"; g.fillRect(-26, -18, 14, 3); g.fillRect(12, -18, 14, 3); g.strokeStyle = "#fff"; g.lineWidth = 1.5; g.beginPath(); g.moveTo(-6, 0); g.lineTo(-8, 8); g.moveTo(6, 0); g.lineTo(8, 8); g.stroke(); g.fillStyle = "#c9a36b"; g.fillRect(-10, 8, 20, 15); }
    else if (id === "cut") { g.fillStyle = "#3a404a"; g.beginPath(); g.arc(0, -4, 17, 0, TAU); g.fill(); g.fillRect(-8, 12, 16, 10); g.strokeStyle = "#ffd84a"; g.lineWidth = 5; g.beginPath(); g.moveTo(-22, -24); g.lineTo(22, 22); g.stroke(); }
    else if (id === "nuts") { g.fillStyle = "#f4ead8"; g.strokeStyle = "#b9a98a"; g.lineWidth = 1.5; [[-12, -10, 0.4], [10, -12, -0.7], [0, 4, 1.2], [-14, 12, -0.3], [14, 12, 0.8]].forEach(([x, y, r]) => { g.save(); g.translate(x, y); g.rotate(r); g.beginPath(); g.arc(-4, 0, 6, 0, TAU); g.arc(5, 0, 6, 0, TAU); g.fill(); g.stroke(); g.restore(); }); }
    else if (id === "claw") { g.strokeStyle = "#C45BE0"; g.lineWidth = 5; g.beginPath(); g.moveTo(0, -24); g.lineTo(0, -4); g.moveTo(0, -4); g.lineTo(-16, 6); g.lineTo(-10, 22); g.moveTo(0, -4); g.lineTo(16, 6); g.lineTo(10, 22); g.moveTo(0, -4); g.lineTo(0, 16); g.stroke(); }
    else if (id === "paint") { g.fillStyle = "#d9dde2"; g.fillRect(-14, -8, 28, 28); g.fillStyle = "#ff6fa8"; g.fillRect(-14, -14, 28, 10); g.beginPath(); g.arc(-8, -2, 5, 0, TAU); g.arc(6, 2, 6, 0, TAU); g.fill(); g.strokeStyle = "#8a8f98"; g.lineWidth = 2.5; g.beginPath(); g.arc(0, -10, 16, Math.PI, 0); g.stroke(); }
    else if (id === "vest") { g.fillStyle = "#f2ff3a"; g.beginPath(); g.moveTo(-18, -20); g.lineTo(-6, -20); g.lineTo(0, -8); g.lineTo(6, -20); g.lineTo(18, -20); g.lineTo(18, 22); g.lineTo(-18, 22); g.closePath(); g.fill(); g.fillStyle = "#d9dde2"; g.fillRect(-18, 2, 36, 6); g.fillRect(-12, -20, 5, 42); g.fillRect(7, -20, 5, 42); }
    else { g.fillStyle = "#3fe0e8"; g.fillRect(-22, 6, 34, 6); g.fillRect(8, -20, 6, 30); g.fillStyle = "#17191d"; g.beginPath(); g.arc(-14, 16, 5, 0, TAU); g.arc(8, 16, 5, 0, TAU); g.fill(); g.fillStyle = "#ff7a1a"; g.beginPath(); g.moveTo(-22, 0); g.lineTo(-34, 4); g.lineTo(-22, 8); g.closePath(); g.fill(); g.fillStyle = "#fff"; g.fillRect(-18, -4, 22, 9); }
    g.restore();
  }
  const PARCELS = [], SHOTS = [], DROPS = [], RINGS = [], ITEM_VIS = [], BOMBS = [], DRONES = [];
  const EXPO0 = renderer.toneMappingExposure; let cutT = 0;
  let parcelIM = null, itemHudK = -2;
  const M4 = new T.Matrix4(), Q4 = new T.Quaternion(), E4 = new T.Euler(), V4 = new T.Vector3(), S4 = new T.Vector3();
  function buildItems() {
    // the mystery parcel: a kraft box with teal tape and a bright starburst sticker, turning in the air
    const pt = texOf(256, 256, (g, w, h) => { g.fillStyle = "#c9a36b"; g.fillRect(0, 0, w, h); for (let k = 0; k < 900; k++) { g.fillStyle = `rgba(${rr() < 0.5 ? "255,240,210" : "90,60,20"},${0.04 + rr() * 0.06})`; g.fillRect(rr() * w, rr() * h, 2 + rr() * 5, 1); } g.fillStyle = "#3fe0e8"; g.fillRect(w / 2 - 22, 0, 44, h); g.fillRect(0, h / 2 - 22, w, 44);
      g.translate(w / 2, h / 2); g.fillStyle = "#ffd84a"; g.beginPath(); for (let a = 0; a < 24; a++) { const r = a % 2 ? 58 : 84, an = a / 24 * TAU; g.lineTo(Math.cos(an) * r, Math.sin(an) * r); } g.closePath(); g.fill(); g.strokeStyle = "#17191d"; g.lineWidth = 5; g.stroke(); g.fillStyle = "#b3201f"; g.textAlign = "center"; g.textBaseline = "middle"; g.font = `800 40px ${FONT}`; g.fillText("FREE", 0, -12); g.font = `800 26px ${FONT}`; g.fillText("GIFT", 0, 22); });
    const rowsAt = [[200, 70], [266, -2], [222, 44], [288, 44], [212, -10], [130, 12]];
    rowsAt.forEach(([x, y]) => { const tp = trackPos(x, y); [0, 7].forEach((rank) => [-3, -1.5, 0, 1.5, 3].forEach((d0) => { const i = idx(tp.s + rank), d = d0 + (rank ? 0.75 : 0) > 3.2 ? -3.2 : d0 + (rank ? 0.75 : 0); PARCELS.push({ i, d, x: SX[i] + Math.cos(SH[i]) * d, y: SY[i] - Math.sin(SH[i]) * d, z: SZ[i], t: 0, ph: rr() * 6 }); })); });
    parcelIM = new T.InstancedMesh(new T.BoxGeometry(1.05, 1.05, 1.05), new T.MeshStandardMaterial({ map: pt, roughness: 0.6, emissive: 0xffffff, emissiveMap: pt, emissiveIntensity: 0.35 }), PARCELS.length); parcelIM.frustumCulled = false; parcelIM.castShadow = true; kartGroup.add(parcelIM);
    const glowT = texOf(64, 64, (g) => { const r = g.createRadialGradient(32, 32, 2, 32, 32, 31); r.addColorStop(0, "rgba(63,224,232,.9)"); r.addColorStop(1, "rgba(63,224,232,0)"); g.fillStyle = r; g.fillRect(0, 0, 64, 64); });
    const gg = new T.PlaneGeometry(1.9, 1.9); gg.rotateX(-Math.PI / 2);
    const gl = many(gg, new T.MeshBasicMaterial({ map: glowT, transparent: true, opacity: 0.55, depthWrite: false, toneMapped: false, polygonOffset: true, polygonOffsetFactor: -8, polygonOffsetUnits: -8 }), PARCELS.map((p) => ({ x: p.x, y: p.y, z: p.z + 0.03 })), false); if (gl) gl.receiveShadow = false;
    // things that fly or lie on the track
    const tapeM = new T.MeshStandardMaterial({ color: 0xc9a36b, roughness: 0.5 }), zapM = new T.MeshBasicMaterial({ color: 0xff3b4a, toneMapped: false }), puddleM = new T.MeshBasicMaterial({ color: 0x5ec8ff, transparent: true, opacity: 0.5, depthWrite: false, polygonOffset: true, polygonOffsetFactor: -8, polygonOffsetUnits: -8 });
    const signG = partsGeo([[QK, "#f2c200", 0, 0.42, 0, 0.62, 0.84, 0.14], [QB, "#17191d", 0, 0.42, 0.075, 0.06, 0.26, 0.01], [QB, "#17191d", 0, 0.22, 0.075, 0.07, 0.07, 0.01], [QB, "#17191d", 0, 0.42, -0.075, 0.06, 0.26, 0.01], [QB, "#17191d", 0, 0.22, -0.075, 0.07, 0.07, 0.01]]);
    const pudG = new T.CircleGeometry(0.95, 20); pudG.rotateX(-Math.PI / 2);
    for (let k = 0; k < 8; k++) { const m = new T.Mesh(QT, tapeM); m.scale.setScalar(0.62); m.castShadow = true; m.visible = false; kartGroup.add(m); const z = new T.Mesh(QS, zapM); z.scale.setScalar(0.5); z.visible = false; kartGroup.add(z); SHOTS.push({ on: false, tape: m, zap: z }); ITEM_VIS.push(m, z); }
    for (let k = 0; k < 14; k++) { const g = new T.Group(), a = new T.Mesh(signG, PROP_M); a.castShadow = true; g.add(a); const pd = new T.Mesh(pudG, puddleM); pd.position.y = 0.02; g.add(pd); g.visible = false; kartGroup.add(g); DROPS.push({ on: false, g }); ITEM_VIS.push(g); }
    // paint bombs (a can and the splat it leaves), the recall drone, the peanut screen
    const canG = partsGeo([[QC, "#d9dde2", 0, 0.24, 0, 0.42, 0.46, 0.42], [QC, "#ff6fa8", 0, 0.48, 0, 0.44, 0.04, 0.44]]);
    const splatT = texOf(128, 128, (g) => { g.fillStyle = "#fff"; for (let k = 0; k < 26; k++) { const a = rr() * TAU, r = rr() * 46; g.beginPath(); g.arc(64 + Math.cos(a) * r, 64 + Math.sin(a) * r, 6 + rr() * 16, 0, TAU); g.fill(); } });
    const splatG = new T.PlaneGeometry(9, 9); splatG.rotateX(-Math.PI / 2);
    for (let k = 0; k < 6; k++) { const m = new T.Mesh(canG, PROP_M); m.castShadow = true; m.visible = false; kartGroup.add(m); const sp = new T.Mesh(splatG, new T.MeshBasicMaterial({ map: splatT, color: 0xff6fa8, transparent: true, opacity: 0.8, depthWrite: false, polygonOffset: true, polygonOffsetFactor: -9, polygonOffsetUnits: -9 })); sp.visible = false; kartGroup.add(sp); BOMBS.push({ on: false, m, sp, fade: 0 }); ITEM_VIS.push(m, sp); }
    const droneG = partsGeo([[QB, "#2a6fd6", 0, 0, 0, 0.7, 0.22, 0.7], [QB, "#17191d", 0, 0.14, 0, 1.7, 0.05, 0.08], [QB, "#17191d", 0, 0.14, 0, 0.08, 0.05, 1.7], [QC, "#d9dde2", -0.8, 0.2, 0, 0.7, 0.02, 0.7], [QC, "#d9dde2", 0.8, 0.2, 0, 0.7, 0.02, 0.7], [QC, "#d9dde2", 0, 0.2, -0.8, 0.7, 0.02, 0.7], [QC, "#d9dde2", 0, 0.2, 0.8, 0.7, 0.02, 0.7], [QB, "#c9a36b", 0, -0.62, 0, 0.8, 0.8, 0.8], [QB, "#3fe0e8", 0, -0.62, 0, 0.82, 0.14, 0.82]]);
    for (let k = 0; k < 2; k++) { const m = new T.Mesh(droneG, PROP_M); m.castShadow = true; m.visible = false; kartGroup.add(m); DRONES.push({ on: false, m }); ITEM_VIS.push(m); }
    if (!$("peanuts")) { const cv = document.createElement("canvas"); cv.id = "peanuts"; cv.width = 960; cv.height = 540; cv.style.cssText = "position:fixed;inset:0;width:100%;height:100%;pointer-events:none;opacity:0;z-index:4;transition:opacity .35s"; const g = cv.getContext("2d");
      for (let k = 0; k < 150; k++) { const x = rr() * 960, y = rr() * 540, far = Math.hypot(x - 480, y - 300) / 520; if (rr() > 0.35 + far) continue; g.save(); g.translate(x, y); g.rotate(rr() * TAU); const sc = 1.6 + rr() * 2.4; g.scale(sc, sc); g.fillStyle = rr() < 0.5 ? "#f6eedd" : "#ece0c6"; g.strokeStyle = "rgba(120,100,70,.55)"; g.lineWidth = 0.8; g.beginPath(); g.arc(-7, 0, 9, 0, TAU); g.arc(8, 0, 9, 0, TAU); g.fill(); g.stroke(); g.restore(); }
      document.body.appendChild(cv); }
    const ringM = new T.MeshBasicMaterial({ color: 0xffffff, transparent: true, opacity: 0.6, depthWrite: false, side: T.DoubleSide, toneMapped: false });
    for (let k = 0; k < 3; k++) { const rg = new T.RingGeometry(0.85, 1, 40); rg.rotateX(-Math.PI / 2); const m = new T.Mesh(rg, ringM.clone()); m.visible = false; kartGroup.add(m); RINGS.push({ m, t: 0 }); ITEM_VIS.push(m); }
  }
  const BUBBLE_M = new T.MeshStandardMaterial({ color: 0x9fe8ff, transparent: true, opacity: 0.3, roughness: 0.15, metalness: 0.1, depthWrite: false });
  const VEST_M = new T.MeshBasicMaterial({ color: 0xf2ff3a, transparent: true, opacity: 0.3, depthWrite: false, blending: T.AdditiveBlending, toneMapped: false });
  function addBubble(c) { if (!c.glow) { const v = new T.Mesh(QS, VEST_M); v.scale.set(2.3, 1.9, 2.9); v.position.y = 0.6; v.visible = false; c.g.add(v); c.glow = v; } if (c.bub) return; const m = new T.Mesh(QS, BUBBLE_M); m.scale.set(2.5, 2.1, 3.0); m.position.y = 0.6; m.visible = false; c.g.add(m); c.bub = m; }
  const fwdS = (from, to) => (((to - from) % TLEN) + TLEN) % TLEN;   // metres along the lap from one spot forward to another
  const nameOf = (c) => (c.p.isMe ? "You" : c.p.n);
  const ITEMSFX = {
    tick() { if (sndOK()) tn(1500, SND.ctx.currentTime, 0.04, 0.06, "square"); },
    got() { if (!sndOK()) return; const t = SND.ctx.currentTime; [784, 1047, 1319].forEach((f, i) => tn(f, t + i * 0.07, 0.16, 0.1, "triangle")); },
    hit() { if (!sndOK()) return; const t = SND.ctx.currentTime; tn(500, t, 0.5, 0.14, "sawtooth", 90); hiss(t, 0.3, 0.2, "bandpass", 900, 0.8); },
    pop() { if (!sndOK()) return; const t = SND.ctx.currentTime; for (let k = 0; k < 5; k++) { tn(900 + k * 130, t + k * 0.035, 0.05, 0.16, "square", 240); hiss(t + k * 0.035, 0.06, 0.18, "highpass", 2600, 0.7); } },
    shot() { if (!sndOK()) return; const t = SND.ctx.currentTime; tn(700, t, 0.22, 0.1, "square", 180); hiss(t, 0.2, 0.14, "bandpass", 2200, 0.9); },
    zap() { if (!sndOK()) return; const t = SND.ctx.currentTime; tn(2200, t, 0.09, 0.09, "square", 1800); tn(2200, t + 0.12, 0.09, 0.09, "square", 1800); },
    drop() { if (!sndOK()) return; const t = SND.ctx.currentTime; tn(240, t, 0.12, 0.12, "triangle", 120); },
    spring() { if (!sndOK()) return; const t = SND.ctx.currentTime; tn(220, t, 0.28, 0.14, "triangle", 880); },
    cut() { if (!sndOK()) return; const t = SND.ctx.currentTime; tn(400, t, 0.9, 0.12, "sawtooth", 50); },
    boom() { if (!sndOK()) return; const t = SND.ctx.currentTime; tn(120, t, 0.4, 0.2, "sine", 40); hiss(t, 0.35, 0.3, "lowpass", 1200, 0.8); },
    lock() { if (!sndOK()) return; const t = SND.ctx.currentTime; tn(1760, t, 0.08, 0.08, "square"); tn(1760, t + 0.16, 0.08, 0.08, "square"); },
  };
  const ITEMFX = {
    reset() { PARCELS.forEach((p) => (p.t = 0)); SHOTS.forEach((s) => { s.on = false; s.tape.visible = s.zap.visible = false; }); DROPS.forEach((d) => { d.on = false; d.g.visible = false; }); RINGS.forEach((r) => { r.t = 0; r.m.visible = false; }); BOMBS.forEach((b) => { b.on = false; b.fade = 0; b.m.visible = b.sp.visible = false; }); DRONES.forEach((d) => { d.on = false; d.m.visible = false; }); cutT = 0; renderer.toneMappingExposure = EXPO0; const pn = $("peanuts"); if (pn) pn.style.opacity = 0; itemHudK = -2; },
    // a kart gets hit by something
    hit(c, by, what) {
      if (c.jack > 0 || c.vest > 0 || c.done) return false;
      if (c.shield > 0) { c.shield = 0; if (c.p.isMe || (by && by.p.isMe)) ITEMSFX.pop(); if (c.p.isMe) toast("Your bubble wrap took the hit!", "good", 1.6); else if (by && by.p.isMe) toast(c.p.n + " was wrapped in bubble wrap", "", 1.6); return false; }
      if (c.spin > 0) return false;
      c.spin = 0.9; c.spinH = c.h; c.drifting = false; c.charge = 0; c.boost = 0;
      if (c.p.isMe) { ITEMSFX.hit(); c.shake = 0.4; toast(by && by !== c ? by.p.n + "'s " + what + " got you!" : "You hit your own " + what + "!", "bad", 2); }
      else if (by && by.p.isMe) { ITEMSFX.hit(); toast("Your " + what + " hit " + c.p.n + "!", "good", 1.8); }
      return true;
    },
    ring(c, col) { const r = RINGS.find((q) => q.t <= 0) || RINGS[0]; r.t = 0.6; r.m.visible = true; r.m.material.color.set(col); r.m.position.set(WX(c.x), c.z + 0.25, WZ(c.y)); r.m.scale.setScalar(1); },
    use(c, race) {
      const it = c.item; if (!it || c.roll > 0 || c.spin > 0 || c.done || race.t < 0) return; c.item = null; const me = c.p.isMe;
      const others = RACERS.filter((o) => o !== c && !o.done), soft = (o) => { if (o.jack > 0 || o.vest > 0) return false; if (o.shield > 0) { o.shield = 0; if (o.p.isMe) { ITEMSFX.pop(); toast("Your bubble wrap took the hit!", "good", 1.6); } return false; } return true; };
      if (it.id === "six") { c.uses = (c.uses || 3) - 1; c.boost = Math.max(c.boost, 1.2); c.v += 1.5; if (me) SFX.boost(); if (c.uses > 0) { c.item = it; c.useT = 1.5 + rr() * 3; } if (me) itemHudK = -2; }
      else if (it.id === "spring") { if (!c.air) { c.vz = 6.4; c.z += 0.09; c.air = true; } c.boost = Math.max(c.boost, 0.9); if (me) { ITEMSFX.spring(); } }
      else if (it.id === "vest") { c.vest = 7; c.spin = 0; if (me) { ITEMSFX.got(); toast("Hi-vis vest: nothing can hurt you!", "good", 1.6); } }
      else if (it.id === "cut") { cutT = 3.6; others.forEach((o) => { if (soft(o)) o.slowT = 3.6; }); if (me) toast("Power cut! Everyone else slows down", "good", 2); else if (race.me.slowT > 0) toast(c.p.n + " cut the power!", "bad", 2); ITEMSFX.cut(); }
      else if (it.id === "nuts") { const ahead = others.filter((o) => o.place < c.place); (ahead.length ? ahead : others).forEach((o) => { if (soft(o)) o.blind = 4.5; }); if (me) { ITEMSFX.shot(); toast("Packing peanuts away!", "good", 1.6); } else if (race.me.blind > 0) { ITEMSFX.pop(); toast(c.p.n + "'s packing peanuts!", "bad", 2); } }
      else if (it.id === "claw") { const v = others.filter((o) => o.item && !(o.roll > 0)).sort((a, b) => fwdS(c.s, a.s) - fwdS(c.s, b.s))[0];
        if (v && soft(v)) { c.item = v.item; c.uses = v.uses; c.useT = 1 + rr() * 3; v.item = null; if (me) { ITEMSFX.got(); toast("Grabbed " + v.p.n + "'s " + c.item.name.toLowerCase() + "!", "good", 2); itemHudK = -2; } else if (v.p.isMe) { ITEMSFX.hit(); toast(c.p.n + " grabbed your " + c.item.name.toLowerCase() + "!", "bad", 2); } }
        else { c.boost = Math.max(c.boost, 1.2); if (me) { SFX.boost(); toast("Nothing to grab, so here's a push", "", 1.6); } } }
      else if (it.id === "paint") { const b = BOMBS.find((q) => !q.on) || BOMBS[0]; Object.assign(b, { on: true, s0: c.s + 1.5, d: c.d, t: 0, own: c, fade: 0, z0: c.z }); b.m.visible = true; b.sp.visible = false; if (me) ITEMSFX.shot(); }
      else if (it.id === "drone") { const lead = RACERS.find((o) => o.place === 1 && o !== c) || RACERS.find((o) => o.place === 2); const d = DRONES.find((q) => !q.on) || DRONES[0]; Object.assign(d, { on: true, s: c.s, tgt: lead, own: c, hover: 0, life: 30 }); d.m.visible = true; if (me) ITEMSFX.zap(); if (lead && lead.p.isMe) { ITEMSFX.lock(); toast(c.p.n + " sent a recall drone after you!", "bad", 2.2); } }
      else if (it.id === "turbo") { c.boost = Math.max(c.boost, 1.9); c.v += 2; if (me) SFX.boost(); }
      else if (it.id === "jack") { c.jack = 4.2; c.spin = 0; if (me) { SFX.boost(); toast("Rocket pallet jack!", "good", 1.6); } }
      else if (it.id === "wrap") { c.shield = 12; if (me) ITEMSFX.got(); }
      else if (it.id === "horn") { if (me || Math.hypot(c.x - race.me.x, c.y - race.me.y) < 30) SFX.honk(c.x, c.y, 0, 2); ITEMFX.ring(c, "#ffffff"); RACERS.forEach((o) => { if (o !== c && Math.hypot(o.x - c.x, o.y - c.y) < 9 && Math.abs(o.z - c.z) < 2) ITEMFX.hit(o, c, "air horn"); }); }
      else if (it.id === "sign") { const d = DROPS.find((q) => !q.on) || DROPS[0], s = c.s - 1.9, i = idx(s); Object.assign(d, { on: true, s: ((s % TLEN) + TLEN) % TLEN, d: c.d, x: SX[i] + Math.cos(SH[i]) * c.d, y: SY[i] - Math.sin(SH[i]) * c.d, z: SZ[i], own: c, arm: 0.6, life: 50 }); d.g.visible = true; d.g.position.set(WX(d.x), d.z, WZ(d.y)); d.g.rotation.y = SH[i]; if (me) ITEMSFX.drop(); }
      else { const sh = SHOTS.find((q) => !q.on) || SHOTS[0]; let tgt = null; if (it.id === "zap") { tgt = RACERS.find((o) => o.place === c.place - 1 && !o.done) || null; }
        Object.assign(sh, { on: true, kind: tgt ? "zap" : "tape", s: (c.s + 1.6) % TLEN, d: c.d, v: tgt ? 40 : Math.max(c.v, 8) + 13, own: c, tgt, life: tgt ? 14 : 4.5, spin: 0, what: it.id === "zap" ? "price gun" : "tape roll" }); sh.tape.visible = !tgt; sh.zap.visible = !!tgt;
        if (me) (tgt ? ITEMSFX.zap : ITEMSFX.shot)(); if (tgt && tgt.p.isMe) { ITEMSFX.lock(); toast(c.p.n + "'s price gun is after you!", "bad", 1.8); } }
    },
    update(dt, now, race) {
      // parcels turn and bob; a taken one comes back after a few seconds
      PARCELS.forEach((p, k) => { if (p.t > 0) p.t -= dt; const sc = p.t > 0 ? 0.0001 : Math.min(1, 1 - p.t * 4 < 1 ? 1 : 1); E4.set(0.5, now / 700 + p.ph, 0.3); Q4.setFromEuler(E4); V4.set(WX(p.x), p.z + 0.95 + Math.sin(now / 420 + p.ph) * 0.12, WZ(p.y)); S4.setScalar(sc); M4.compose(V4, Q4, S4); parcelIM.setMatrixAt(k, M4);
        if (p.t <= 0) for (const c of RACERS) { if (c.item || c.roll > 0 || c.done) continue; if ((c.x - p.x) ** 2 + (c.y - p.y) ** 2 < 1.25 * 1.25 && Math.abs(c.z - p.z) < 1.3) { p.t = 3; c.roll = c.p.isMe ? 1.3 : 0.8; c.rollTo = pickItem(c.place || 3); c.useT = 0.8 + rr() * (OPT.diff === "easy" ? 6 : OPT.diff === "hard" ? 2.5 : 4); if (c.p.isMe) { ITEMSFX.tick(); sparkZ = p.z + 0.8; for (let q = 0; q < 5; q++) spark(p.x, p.y, c.h, false); } break; } } });
      parcelIM.instanceMatrix.needsUpdate = true;
      RACERS.forEach((c) => { if (c.roll > 0) { c.roll -= dt; if (c.roll <= 0) { c.item = c.rollTo; c.uses = 3; if (c.p.isMe) ITEMSFX.got(); } } if (c.shield > 0) c.shield -= dt; if (c.bub) { c.bub.visible = c.shield > 0; if (c.shield > 0) c.bub.material.opacity = c.shield < 2 ? 0.14 + 0.16 * Math.abs(Math.sin(now / 90)) : 0.3; } });
      // tape rolls and price-gun bolts run along the track
      SHOTS.forEach((sh) => { if (!sh.on) return; sh.life -= dt; const step = sh.v * dt; let dead = sh.life <= 0;
        if (sh.tgt) { const t = sh.tgt, gap = fwdS(sh.s, t.s); sh.d += (t.d - sh.d) * Math.min(1, dt * 4); if (t.done) dead = true; else if (gap < step + 1.2 || gap > TLEN - 4) { ITEMFX.hit(t, sh.own, sh.what); dead = true; } }
        else for (const o of RACERS) { if (o === sh.own && sh.life > 4.0) continue; const gap = fwdS(sh.s, o.s); if ((gap < step + 1.3 || gap > TLEN - 1.2) && Math.abs(o.d - sh.d) < 1.25 && Math.abs(o.z - zAt(o.s)) < 1.2) { ITEMFX.hit(o, sh.own, sh.what); dead = true; break; } }
        sh.s = (sh.s + step) % TLEN; const i = idx(sh.s), x = SX[i] + Math.cos(SH[i]) * sh.d, y = SY[i] - Math.sin(SH[i]) * sh.d; sh.spin += dt * 14;
        if (sh.tgt) { sh.zap.position.set(WX(x), SZ[i] + 0.7, WZ(y)); sh.zap.scale.setScalar(0.42 + 0.12 * Math.sin(now / 40)); if (Math.random() < dt * 40) { sparkZ = SZ[i] + 0.5; spark(x, y, SH[i], true); } }
        else { sh.tape.position.set(WX(x), SZ[i] + 0.38, WZ(y)); sh.tape.rotation.set(0, SH[i] + Math.PI / 2, 0); sh.tape.rotateZ(-sh.spin); }
        if (dead) { sh.on = false; sh.tape.visible = sh.zap.visible = false; } });
      // wet floor signs wait for someone to drive into them
      DROPS.forEach((d) => { if (!d.on) return; d.life -= dt; d.arm -= dt; let gone = d.life <= 0; if (d.arm <= 0) for (const c of RACERS) { if ((c.x - d.x) ** 2 + (c.y - d.y) ** 2 < 1.05 * 1.05 && Math.abs(c.z - d.z) < 0.9) { ITEMFX.hit(c, d.own, "wet floor sign"); gone = true; break; } } if (gone) { d.on = false; d.g.visible = false; } });
      // paint bombs: lobbed 20 m up the track, sit a moment, then burst
      BOMBS.forEach((b) => { if (b.fade > 0) { b.fade -= dt; b.sp.material.opacity = Math.min(0.8, b.fade * 0.4); if (b.fade <= 0) b.sp.visible = false; } if (!b.on) return; b.t += dt; const u = Math.min(1, b.t / 0.75), s = b.s0 + u * 20, i = idx(s), x = SX[i] + Math.cos(SH[i]) * b.d, y = SY[i] - Math.sin(SH[i]) * b.d, gz = SZ[i], z = u < 1 ? b.z0 + (gz - b.z0) * u + Math.sin(u * Math.PI) * 2.6 : gz;
        b.m.position.set(WX(x), z, WZ(y)); b.m.rotation.x = u < 1 ? b.t * 9 : 0; b.m.scale.setScalar(u < 1 ? 1 : 1 + 0.25 * Math.abs(Math.sin(b.t * 14)));
        let boom = b.t > 1.9; if (u >= 1 && !boom) for (const c of RACERS) if (c !== b.own && (c.x - x) ** 2 + (c.y - y) ** 2 < 1.6 && Math.abs(c.z - gz) < 1) boom = true;
        if (boom) { b.on = false; b.m.visible = false; b.sp.visible = true; b.sp.position.set(WX(x), gz + 0.03, WZ(y)); b.sp.rotation.y = rr() * 6; b.fade = 7; const near = Math.hypot(x - race.me.x, y - race.me.y) < 40; if (near) ITEMSFX.boom(); RACERS.forEach((c) => { if ((c.x - x) ** 2 + (c.y - y) ** 2 < 5.2 * 5.2 && Math.abs(c.z - gz) < 1.6) ITEMFX.hit(c, b.own, "paint bomb"); }); sparkZ = gz + 0.3; for (let k = 0; k < 10; k++) spark(x + (rr() - 0.5) * 3, y + (rr() - 0.5) * 3, rr() * 6, true); } });
      // the recall drone flies over the track to whoever leads, hovers a moment, then drops its crate
      DRONES.forEach((d) => { if (!d.on) return; d.life -= dt; const t = d.tgt; if (!t || t.done || d.life <= 0) { d.on = false; d.m.visible = false; return; } const gap = fwdS(d.s, t.s);
        if (d.hover <= 0 && (gap < 3 || gap > TLEN - 3)) d.hover = 0.001; if (d.hover > 0) { d.hover += dt; d.s = t.s; } else d.s = (d.s + Math.min(gap, 52 * dt)) % TLEN;
        const i = idx(d.s), hx = d.hover > 0 ? t.x : SX[i], hy = d.hover > 0 ? t.y : SY[i]; d.m.position.set(WX(hx), (d.hover > 0 ? t.z : SZ[i]) + 3.4 - Math.max(0, d.hover - 0.7) * 6, WZ(hy)); d.m.rotation.y += dt * 3;
        if (d.hover > 1.1) { d.on = false; d.m.visible = false; ITEMFX.ring(t, "#2a6fd6"); if (Math.hypot(t.x - race.me.x, t.y - race.me.y) < 40) ITEMSFX.boom(); RACERS.forEach((c) => { if ((c.x - t.x) ** 2 + (c.y - t.y) ** 2 < 4.5 * 4.5 && Math.abs(c.z - t.z) < 2) ITEMFX.hit(c, d.own, "recall drone"); }); } });
      // power cut: the lights dip while it lasts
      if (cutT > 0) { cutT -= dt; renderer.toneMappingExposure = EXPO0 * (cutT > 0 ? 0.32 + 0.1 * Math.sin(now / 60) * (cutT > 3.2 || cutT < 0.4 ? 1 : 0.2) : 1); }
      RACERS.forEach((c) => { if (c.vest > 0) c.vest -= dt; if (c.slowT > 0) c.slowT -= dt; if (c.blind > 0) c.blind -= dt; if (c.glow) { c.glow.visible = c.vest > 0; if (c.vest > 0) c.glow.scale.set(2.3 + 0.2 * Math.sin(now / 70), 1.9, 2.9); } });
      { const pn = $("peanuts"); if (pn) pn.style.opacity = race.me.blind > 0.4 ? 1 : 0; }
      RINGS.forEach((r) => { if (r.t <= 0) return; r.t -= dt; const u = 1 - r.t / 0.6; r.m.scale.setScalar(1 + u * 12); r.m.material.opacity = 0.6 * (1 - u); if (r.t <= 0) r.m.visible = false; });
      // the box on screen
      const me = race.me, box = $("itemBox"); if (box) { const k = me.roll > 0 ? 100 + Math.floor(now / 80) % ITEMS.length : me.item ? me.item.k : -1;
        if (k !== itemHudK) { itemHudK = k; const it = k >= 100 ? ITEMS[k - 100] : k >= 0 ? ITEMS[k] : null, cv = $("itemCan"); if (it) drawItem(cv.getContext("2d"), it, cv.width); else cv.getContext("2d").clearRect(0, 0, cv.width, cv.height);
          $("itemName").textContent = k >= 100 ? "..." : it ? it.name + (it.id === "six" ? " x" + (me.uses || 3) : "") : "No pickup"; $("itemTip").innerHTML = k >= 0 && k < 100 ? "<kbd>Space</kbd> " + it.tip : k >= 100 ? "&nbsp;" : "drive through a parcel"; box.classList.toggle("has", k >= 0 && k < 100); if (k >= 100) ITEMSFX.tick(); } }
    },
    // computer racers decide when to use what they hold
    bot(c, dt, race) {
      const it = c.item; if (!it || race.t < 1) return; c.useT -= dt; if (c.useT > 0 || c.air || c.spin > 0) return; const i = idx(c.s), late = c.useT < -9; let go = false;
      if (it.id === "turbo") go = VPROF[(i + 16) % NS] > 15 && VPROF[(i + 40) % NS] > 13;
      else if (it.id === "six") go = VPROF[(i + 16) % NS] > 14;
      else if (it.id === "jack" || it.id === "wrap" || it.id === "vest" || it.id === "claw" || it.id === "cut") go = true;
      else if (it.id === "drone" || it.id === "nuts") go = c.place > 1 || late;
      else if (it.id === "spring") go = c.useT < -3 && Math.abs(SK[(i + 10) % NS]) < 0.02 || DROPS.some((d) => { const g = d.on ? fwdS(c.s, d.s) : 99; return g > 2 && g < 7 && Math.abs(d.d - c.d) < 1.2; });
      else if (it.id === "paint") go = late || RACERS.some((o) => { const g = fwdS(c.s, o.s); return o !== c && g > 12 && g < 30; });
      else if (it.id === "horn") go = late || RACERS.some((o) => o !== c && Math.hypot(o.x - c.x, o.y - c.y) < 7 && Math.abs(o.z - c.z) < 2);
      else if (it.id === "tape") go = late || RACERS.some((o) => { const g = fwdS(c.s, o.s); return o !== c && g > 3 && g < 28 && Math.abs(o.d - c.d) < 1.3 && Math.abs(SK[i]) < 0.02; });
      else if (it.id === "zap") go = c.place > 1 || late;
      else if (it.id === "sign") go = late || RACERS.some((o) => { const g = fwdS(o.s, c.s); return o !== c && g > 2 && g < 14; });
      if (go) ITEMFX.use(c, race);
    },
  };
  const STORE_GROUPS = () => [G.main, G.ceil, G.lid, G.upper];
  const SUN0 = { p: sun.position.clone(), t: sun.target.position.clone(), cam: { left: sun.shadow.camera.left, right: sun.shadow.camera.right, top: sun.shadow.camera.top, bottom: sun.shadow.camera.bottom, far: sun.shadow.camera.far } };
  const RACE = {
    owns: () => GM.game === RACE,
    start() {
      endGame(); GM.game = RACE; kartGroup.visible = true; rs = (Date.now() % 100000) + 5;
      STORE_GROUPS().forEach((g) => (g.visible = false));
      // the sun's shadow box follows the hall while racing (and the store gets it back afterwards)
      const hc = [WX((HALL.x0 + HALL.x1) / 2), WZ((HALL.y0 + HALL.y1) / 2)]; sun.target.position.set(hc[0], 0, hc[1]); sun.position.set(hc[0] + SUN0.p.x - SUN0.t.x, SUN0.p.y, hc[1] + SUN0.p.z - SUN0.t.z); sun.target.updateMatrixWorld(); Object.assign(sun.shadow.camera, { left: -104, right: 104, top: 104, bottom: -104, far: 190 }); sun.shadow.camera.updateProjectionMatrix(); shadowDirty = true;
      this.laps = +OPT.laps; this.t = -5.2; this.over = false; this.order = []; this.lastN = 99; this.finishT = 0; this.lamps = -1; this.view = 0;
      CONES.forEach((c) => { c.x = c.hx; c.y = c.hy; c.z = 0; c.vx = c.vy = c.vz = 0; c.rx = c.rz = 0; c.m.position.set(WX(c.x), 0, WZ(c.y)); c.m.rotation.set(0, 0, 0); });
      startLamps.forEach((l) => (l.material = LAMP_OFF));
      const sk = { easy: [0.82, 0.86, 0.8, 0.88, 0.84], normal: [0.92, 0.95, 0.9, 0.97, 0.93], hard: [0.99, 1.02, 0.98, 1.03, 1.0] }[OPT.diff];
      const who = [BOTS[0], BOTS[1], BOTS[2], ME, BOTS[3], BOTS[4]];
      RACERS.length = 0;
      who.forEach((p, i) => {
        const col = p.isMe ? "#3FE0E8" : p.col;
        if (!p.kart) p.kart = mkKart(col, i + 1);
        addHelmet(p, col); p.helmet.visible = true;
        const c = p.kart; c.g.visible = true; const gs = gridSpot(i);
        Object.assign(c, { p, x: gs[0], y: gs[1], h: gs[2], v: 0, lat: 0, yr: 0, charge: 0, drifting: false, dsd: 0, boost: 0, spin: 0, lap: 0, s: gs[3], d: gs[4], cps: 0, done: false, time: 0, lapT: 0, best: null, skill: p.isMe ? 1 : sk[[0, 1, 2, -1, 3, 4][i]], lane: (rr() - 0.5) * 1.2, wrong: 0, shake: 0, bumpT: 0, steerV: 0, stuck: 0, z: 0, vz: 0, gz: 0, air: false, airT: 0, pitch: 0, slope: 0, item: null, roll: 0, rollTo: null, useT: 0, shield: 0, jack: 0, vest: 0, slowT: 0, blind: 0, uses: 0 });
        addBubble(c); c.bub.visible = false; c.glow.visible = false;
        c.g.rotation.order = "YXZ"; p.g.rotation.order = "YXZ";
        c.s = ((c.s % TLEN) + TLEN) % TLEN; c.tot = c.s - S0; if (c.tot > TLEN / 2) c.tot -= TLEN; if (c.tot < -TLEN / 2) c.tot += TLEN;
        if (p.isMe) ME.g.visible = true; else useBot(p, c.x, c.y, 0, 0);
        p.g.userData.tag.visible = !p.isMe; p.g.userData.tag.position.y = 2.05;
        RACERS.push(c);
      });
      this.go = false; this.me = ME.kart; this.camH = this.me.h; this.camP = null; this.camZ = 0;
      showHud(["race", "speedo", "itemBox"]); keysLine("<kbd>W</kbd> gas <kbd>S</kbd> brake <kbd>A</kbd><kbd>D</kbd> steer <kbd>Shift</kbd> drift (hold) <kbd>Space</kbd> use pickup <kbd>R</kbd> back on track <kbd>V</kbd> camera <kbd>Tab</kbd> menu"); ITEMFX.reset();
      $("placeSub").textContent = "Kart race · Big Crate Grand Prix"; $("clock").hidden = true;
      setBoards("KART RACE", this.laps + " laps · through the Big Crate warehouse");
      engineOn();
    },
    stop() {
      ITEMFX.reset(); RACERS.forEach((c) => { if (c.bub) c.bub.visible = false; if (c.glow) c.glow.visible = false; });
      RACERS.forEach((c) => { c.g.visible = false; c.p.g.rotation.z = 0; c.p.g.rotation.x = 0; c.p.g.rotation.order = "XYZ"; if (c.p.helmet) c.p.helmet.visible = false; c.p.g.userData.tag.position.y = 1.86; }); kartGroup.visible = false; ME.g.visible = false; engineOff();
      STORE_GROUPS().forEach((g) => (g.visible = true)); sun.position.copy(SUN0.p); sun.target.position.copy(SUN0.t); sun.target.updateMatrixWorld(); Object.assign(sun.shadow.camera, SUN0.cam); sun.shadow.camera.updateProjectionMatrix(); shadowDirty = true;
      SPARKS.forEach((s) => (s.m.visible = false));
    },
    update(dt, now) {
      this.t += dt;
      // start lights: one red light a second, all out = GO
      if (this.t < 0) { const n = clamp(Math.floor(this.t + 5.2), 0, 5); if (n !== this.lamps && this.t > -5.0) { this.lamps = n; startLamps.forEach((l, k) => (l.material = k < n ? LAMP_RED : LAMP_OFF)); if (n > 0) SFX.beep(false); } }
      else if (!this.go) { this.go = true; startLamps.forEach((l) => (l.material = LAMP_GREEN)); big("GO!", "", 0.8); SFX.beep(true); paSay("And they're off! Shoppers, mind the karts."); setTimeout(() => startLamps.forEach((l) => (l.material = LAMP_OFF)), 1500); }
      RACERS.forEach((c) => { if (!c.p.isMe) { this.botInput(c, dt); ITEMFX.bot(c, dt, this); } });
      RACERS.forEach((c) => this.physics(c, c.p.isMe ? this.myInput() : c.inp, dt));
      ITEMFX.update(dt, now, this);
      // karts bump each other
      for (let i = 0; i < RACERS.length; i++) for (let j = i + 1; j < RACERS.length; j++) {
        const a = RACERS[i], b = RACERS[j], dx = b.x - a.x, dy = b.y - a.y, d = Math.hypot(dx, dy);
        if (d < KR * 2.4 && Math.abs(a.z - b.z) < 1.1 && (a.jack > 0 || a.vest > 0) !== (b.jack > 0 || b.vest > 0)) { if (a.jack > 0 || a.vest > 0) ITEMFX.hit(b, a, a.jack > 0 ? "rocket pallet jack" : "hi-vis vest"); else ITEMFX.hit(a, b, b.jack > 0 ? "rocket pallet jack" : "hi-vis vest"); }
        if (d < KR * 2 && d > 1e-3 && Math.abs(a.z - b.z) < 1.1) { const nx = dx / d, ny = dy / d, o = (KR * 2 - d) / 2; a.x -= nx * o; a.y -= ny * o; b.x += nx * o; b.y += ny * o;
          const fa = [-Math.sin(a.h), -Math.cos(a.h)], fb = [-Math.sin(b.h), -Math.cos(b.h)], va = (fa[0] * nx + fa[1] * ny) * a.v, vb = (fb[0] * nx + fb[1] * ny) * b.v, rel = va - vb;
          if (rel > 0) { a.v -= rel * 0.4; b.v += rel * 0.3; a.v = Math.max(-3, a.v); b.v = Math.min(19, b.v); if (rel > 2 && (a.p.isMe || b.p.isMe)) { SFX.bump(Math.min(1, rel / 6)); this.me.shake = 0.25; } } }
      }
      // cones
      CONES.forEach((k) => {
        RACERS.forEach((c) => { const d = Math.hypot(k.x - c.x, k.y - c.y); if (d < 0.75 && k.z < 0.2 && c.z < 0.4 && Math.abs(c.v) > 1) { const f = [-Math.sin(c.h), -Math.cos(c.h)]; k.vx = f[0] * c.v * 0.8 + (k.x - c.x) / d * 2; k.vy = f[1] * c.v * 0.8 + (k.y - c.y) / d * 2; k.vz = 2.6 + rr() * 1.6; if (c.p.isMe) SFX.bump(0.35); } });
        if (k.vz || k.z > 0 || Math.hypot(k.vx, k.vy) > 0.05) { k.vz -= 9.8 * dt; k.z = Math.max(0, k.z + k.vz * dt); if (k.z === 0) { k.vz = Math.abs(k.vz) > 1.5 ? -k.vz * 0.3 : 0; k.vx *= 0.9; k.vy *= 0.9; }
          k.x = clamp(k.x + k.vx * dt, HALL.x0 + 0.3, HALL.x1 - 0.3); k.y = clamp(k.y + k.vy * dt, HALL.y0 + 0.3, HALL.y1 - 0.3); k.rx += k.vy * dt * 3; k.rz -= k.vx * dt * 3; k.m.position.set(WX(k.x), k.z, WZ(k.y)); k.m.rotation.set(k.rx, 0, k.rz); }
      });
      // sparks
      SPARKS.forEach((s) => { if (!s.m.visible) return; s.t -= dt; if (s.t <= 0) { s.m.visible = false; return; } s.v[1] -= 9.8 * dt; s.m.position.x += s.v[0] * dt; s.m.position.y = Math.max((s.gz || 0) + 0.02, s.m.position.y + s.v[1] * dt); s.m.position.z += s.v[2] * dt; });
      // places
      const ranked = RACERS.slice().sort((a, b) => (b.done ? 1e6 - b.time : b.tot) - (a.done ? 1e6 - a.time : a.tot));
      ranked.forEach((c, i) => (c.place = i + 1));
      const me = this.me, suf = (n) => (n === 1 ? "st" : n === 2 ? "nd" : n === 3 ? "rd" : "th");
      $("rPos").innerHTML = me.place + "<small>" + suf(me.place) + " of " + RACERS.length + "</small>";
      $("rLap").textContent = me.done ? "Finished!" : "Lap " + Math.min(this.laps, me.lap + 1) + " / " + this.laps;
      $("rTime").textContent = fmtT(Math.max(0, me.done ? me.time : this.t)) + (me.best ? " · best lap " + fmtT(me.best) : "");
      $("spd").textContent = Math.round(Math.abs(me.v) * 3.6);
      $("speedo").querySelector("small").textContent = "km/h" + (me.jack > 0 ? " · rocket!" : me.vest > 0 ? " · hi-vis!" : me.slowT > 0 ? " · power cut" : "") + (me.drifting ? (me.charge > 1.1 ? " · drift ●●" : me.charge > 0.5 ? " · drift ●" : " · drift") : "") + (me.boost > 0 ? " · boost!" : "");
      prompt(me.wrong > 1.2 ? "Wrong way! Turn round (or press R)" : "");
      engineSet(me.v, this.go ? (me.thr || 0) : (keys.f ? 0.5 : 0), dt);
      if (!this.over && me.done) { this.over = true; setTimeout(() => this.results(), 2600); }
      if (!this.over && this.t > 30 && ranked.filter((c) => c.done).length >= 1 && this.t - this.finishT > 45) { this.over = true; setTimeout(() => this.results(), 600); }
      // timing tower, twice a second
      if (timingCan && (!this.tt || now - this.tt > 500)) { this.tt = now; drawTV(now / 1000); const g = timingCan.getContext("2d"); g.fillStyle = "#07080c"; g.fillRect(0, 0, 256, 512); g.fillStyle = "#ffd84a"; g.font = `800 30px ${FONT}`; g.textAlign = "center"; g.fillText("LAP " + Math.min(this.laps, (ranked[0].lap || 0) + 1) + "/" + this.laps, 128, 44);
        ranked.forEach((c, i) => { g.fillStyle = c.p.isMe ? "#3FE0E8" : c.p.col; g.fillRect(16, 72 + i * 70, 10, 52); g.fillStyle = "#fff"; g.textAlign = "left"; g.font = `800 34px ${FONT}`; g.fillText((i + 1) + " " + (c.p.isMe ? "YOU" : c.p.n.toUpperCase()), 38, 110 + i * 70); }); timingTex.needsUpdate = true; }
      // drivers in their seats, fans cheering, the flag waving
      RACERS.forEach((c) => {
        c.g.position.set(WX(c.x), c.z, WZ(c.y)); c.g.rotation.y = c.h + Math.PI; c.g.rotation.x = -c.pitch; c.g.children[1].visible = !c.air;
        const b = c.p, L = b.g.userData.limbs;
        b.g.position.set(WX(c.x) + Math.sin(c.h + Math.PI) * -0.25, -0.38 + c.z - Math.sin(c.pitch) * 0.25, WZ(c.y) + Math.cos(c.h + Math.PI) * -0.25); b.g.rotation.y = c.h + Math.PI; b.g.rotation.x = -c.pitch; b.g.rotation.z = -c.steerV * 0.08;
        L.legs.forEach((l) => (l.rotation.x = -1.45)); L.arms.forEach((a2, k) => { a2.rotation.x = -1.05 + (k ? 1 : -1) * c.steerV * 0.25; });
        b.x = c.x; b.y = c.y; b.f = 0; b.yaw = c.h + Math.PI;
      });
      KFANS.forEach((f) => { poseCheer(f.g, now / 1000 + f.i); f.g.position.y = f.f + Math.abs(Math.sin(now / 170 + f.i * 1.7)) * (this.go ? 0.12 : 0.04); });
      if (kartFlag) { const fl = kartFlag.userData.flag; fl.rotation.z = (this.go && this.t < 3) || me.done ? Math.sin(now / 90) * 0.7 : 0.2; const La = kartFlag.userData.limbs; if (La) La.arms[0].rotation.x = -2.6; }
    },
    myInput() {
      const k = keys; const inp = { thr: (k.f ? 1 : 0) - (k.b ? 1 : 0), steer: ((k.r || k.tr) ? 1 : 0) - ((k.l || k.tl) ? 1 : 0), drift: !!k.run }; if (k.jump || k.use) { k.jump = k.use = 0; ITEMFX.use(this.me, this); }
      if (keys.reset) { keys.reset = 0; this.resetKart(this.me); }
      if (keys.view) { keys.view = 0; this.view = (this.view + 1) % 2; toast(this.view ? "Close camera" : "Chase camera", "", 1); }
      return inp;
    },
    resetKart(c) { const p = trackAt(c.s + 1); c.x = p[0]; c.y = p[1]; c.h = p[2]; c.z = c.gz = zAt(c.s + 1); c.vz = 0; c.air = false; c.v = 0; c.lat = 0; c.spin = 0; c.wrong = 0; c.charge = 0; c.drifting = false; },
    botInput(c, dt) {
      const go = this.t >= 0, i = idx(c.s);
      if (c.blind > 0) { c.laneT = 0.5; c.lane = Math.sin(this.t * 3 + c.skill * 40) * 2.2; }
      c.laneT = (c.laneT || 0) - dt; if (c.laneT <= 0) { c.laneT = 3 + rr() * 4; c.lane = (rr() - 0.5) * 1.4; }
      const look = 3.2 + Math.abs(c.v) * 0.32, j = idx(c.s + look), off = clamp(LINE[j] * c.skill + c.lane * 0.6, -DRIVE_W + 0.4, DRIVE_W - 0.4);
      const off2 = off;
      let tx = SX[j] + Math.cos(SH[j]) * off2, ty = SY[j] - Math.sin(SH[j]) * off2;
      // go round a kart that's right in front
      RACERS.forEach((o) => { if (o === c) return; const dx = o.x - c.x, dy = o.y - c.y, f = [-Math.sin(c.h), -Math.cos(c.h)], ahead = dx * f[0] + dy * f[1], side = dx * Math.cos(c.h) - dy * Math.sin(c.h); if (ahead > 0 && ahead < 5 && Math.abs(side) < 1.5 && o.v < c.v + 0.5 && Math.abs(o.z - c.z) < 1.5) { const push = side > 0 ? -1.6 : 1.6; tx += Math.cos(SH[j]) * push; ty -= Math.sin(SH[j]) * push; } });
      const want = Math.atan2(-(tx - c.x), -(ty - c.y)), err = angDiff(want, c.h);
      let vt = Math.min(VPROF[(i + 4) % NS], VPROF[(i + 8) % NS]) * (0.88 + 0.12 * c.skill) * (c.skill > 0.95 ? 1 : 0.97 + 0.03 * c.skill); if (!go) vt = 0;
      const inp = { thr: c.v < vt - 0.4 ? 1 : c.v > vt + 1.0 ? -1 : c.v > vt ? 0 : 0.7, steer: clamp(-err * 2.4, -1, 1), drift: go && c.v > 9.5 && Math.abs(SK[(i + 6) % NS]) > 1 / 12 && c.skill > 0.9 && !c.noDrift };
      // pointing the wrong way after a crash: back up and turn round
      if (go && Math.abs(err) > 1.4 && c.v < 4) { inp.thr = -1; inp.steer = clamp(err * 2, -1, 1); inp.drift = false; }
      c.backT = go && Math.abs(angDiff(c.h, SH[i])) > 1.9 ? (c.backT || 0) + dt : 0;
      if (c.stuck > 2.5 || c.backT > 1.6) { c.stuck = 0; c.backT = 0; this.resetKart(c); }
      c.inp = inp;
    },
    physics(c, inp, dt) {
      c.thr = Math.max(0, inp.thr);
      c.steerV += (inp.steer - c.steerV) * Math.min(1, dt * 10);
      if (this.t < 0 || (c.done && !c.p.isMe)) { if (c.done) { c.v *= Math.pow(0.4, dt); c.drifting = false; this.move(c, dt); } return; }
      if (c.spin > 0) { c.spin -= dt; c.h += TAU / 0.9 * dt; if (c.spin <= 0) c.h = c.spinH; c.v *= Math.pow(0.35, dt); c.drifting = false; c.charge = 0; this.move(c, dt); return; }
      if (c.jack > 0) { c.jack -= dt; const j = idx(c.s + 5 + c.v * 0.2), want = Math.atan2(-(SX[j] - c.x), -(SY[j] - c.y)); c.h += angDiff(want, c.h) * Math.min(1, dt * 7); c.v = Math.min(23, c.v + 22 * dt); c.drifting = false; c.charge = 0; c.lat = 0; if (Math.random() < dt * 40) { sparkZ = c.z; spark(c.x + Math.sin(c.h) * 0.9, c.y + Math.cos(c.h) * 0.9, c.h, true); } this.move(c, dt); return; }
      const VMAX = 16.5 * (c.slowT > 0 ? 0.58 : c.blind > 0 && !c.p.isMe ? 0.9 : 1) + (c.vest > 0 ? 2.5 : 0);
      if (c.air) { /* wheels off the ground: no engine, no brakes */ }
      else if (inp.thr > 0) c.v += (9.5 * (1 - c.v / VMAX) + 0.6) * inp.thr * dt;
      else if (inp.thr < 0) c.v = c.v > 0 ? Math.max(0, c.v - 18 * dt) : Math.max(-4, c.v - 5 * dt);
      else c.v -= Math.sign(c.v) * Math.min(Math.abs(c.v), (1.4 + 0.01 * c.v * c.v) * dt);
      if (!c.air) c.v -= 9.8 * 0.55 * c.slope * dt;   // hills: slower up, quicker down
      if (c.vest > 0 && !c.air && inp.thr > 0) c.v = Math.max(c.v, Math.min(c.v + 8 * dt, 18.5));
      if (c.boost > 0) { c.boost -= dt; c.v = Math.max(c.v, Math.min(c.v + 14 * dt, 19.5)); }
      else if (c.v > VMAX) c.v -= (c.v - VMAX) * Math.min(1, dt * (c.slowT > 0 ? 4 : 1.2));
      // steering: tighter at low speed, wider at high speed; drifting turns harder and builds a mini-turbo
      const startD = inp.drift && Math.abs(inp.steer) > 0.3 && c.v > 7;
      if (startD && !c.drifting) { c.drifting = true; c.dsd = Math.sign(inp.steer); c.charge = 0; }
      if (c.drifting && (!inp.drift || c.v < 5.5)) { if (c.charge > 0.5) { const add = c.charge > 1.1 ? 3.4 : 2.0; c.boost = Math.max(c.boost, c.charge > 1.1 ? 1.0 : 0.6); c.v += add * 0.3; if (c.p.isMe) { SFX.boost(); toast(c.charge > 1.1 ? "Super drift boost!" : "Drift boost!", "good", 1); } } c.drifting = false; c.charge = 0; }
      let rate = 2.5 * clamp(Math.abs(c.v) / 3, 0, 1) / (1 + Math.abs(c.v) / 13) * (c.air ? 0.25 : 1);
      let st = c.steerV;
      if (c.drifting) { st = c.dsd * (0.75 + 0.5 * Math.max(0, inp.steer * c.dsd)); rate *= 1.3; c.charge += dt * (0.6 + Math.max(0, inp.steer * c.dsd) * 0.7); c.lat += -c.dsd * c.v * 0.25 * dt; if (Math.random() < dt * 30) { const bx = c.x + Math.sin(c.h) * 0.8, by = c.y + Math.cos(c.h) * 0.8; sparkZ = c.z; spark(bx + Math.cos(c.h) * 0.6, by - Math.sin(c.h) * 0.6, c.h, c.charge > 1.1); spark(bx - Math.cos(c.h) * 0.6, by + Math.sin(c.h) * 0.6, c.h, c.charge > 1.1); } }
      c.h -= st * rate * dt * Math.sign(c.v || 1);
      c.lat *= Math.pow(c.drifting ? 0.35 : 0.004, dt);
      this.move(c, dt);
    },
    move(c, dt) {
      const fx = -Math.sin(c.h), fy = -Math.cos(c.h), rx = Math.cos(c.h), ry = -Math.sin(c.h);
      const ox = c.x, oy = c.y, n = Math.max(1, Math.ceil(Math.abs(c.v) * dt / 0.25));
      for (let k = 0; k < n; k++) {
        c.x += (fx * c.v + rx * c.lat) * dt / n; c.y += (fy * c.v + ry * c.lat) * dt / n;
        // tyre walls: keep the kart's middle within the drivable band, slide along the wall
        const tp = trackPos(c.x, c.y, c.s, c.z);
        if (Math.abs(tp.d) > DRIVE_W) {
          const i = tp.i, h = SH[i], nx = Math.cos(h) * Math.sign(tp.d), ny = -Math.sin(h) * Math.sign(tp.d), over = Math.abs(tp.d) - DRIVE_W;
          c.x -= nx * over; c.y -= ny * over;
          const vn = (fx * c.v + rx * c.lat) * nx + (fy * c.v + ry * c.lat) * ny;
          if (vn > 0) { c.v *= 1 - Math.min(0.6, vn * 0.09); c.lat *= 0.3; if (vn > 2 && c.bumpT <= 0) { c.bumpT = 0.35; if (c.p.isMe) { SFX.bump(Math.min(1, vn / 7)); c.shake = Math.min(0.45, vn * 0.06); } c.drifting = false; c.charge = 0; }
            const along = h, alt = h + Math.PI, pickA = Math.abs(angDiff(along, c.h)) < Math.abs(angDiff(alt, c.h)) ? along : alt; c.h += angDiff(pickA, c.h) * Math.min(1, dt * 5); }
        }
      }
      c.bumpT -= dt;
      const moved = Math.hypot(c.x - ox, c.y - oy); c.stuck = this.t > 0 && !c.done && moved < 0.4 * dt ? c.stuck + dt : 0;
      const tp = trackPos(c.x, c.y, c.s, c.z); let ds = tp.s - c.s;
      // up and down: the kart follows the track surface, and flies when the surface drops away under it
      { const gz = groundZ(tp), G = 11, nz = c.z + c.vz * dt - 0.5 * G * dt * dt; c.vz -= G * dt;
        if (nz <= gz + 0.002) { if (c.air && c.airT > 0.3) { c.shake = Math.max(c.shake, 0.3); c.v *= 0.97; if (c.p.isMe) SFX.bump(0.6); sparkZ = gz; for (let k = 0; k < 4; k++) spark(c.x + (rr() - 0.5), c.y + (rr() - 0.5), c.h, true); } c.vz = clamp((gz - c.gz) / Math.max(dt, 1e-3), -6, 9); c.z = gz; c.air = false; c.airT = 0; }
        else { c.z = nz; c.air = nz - gz > 0.07; if (c.air) c.airT += dt; }
        c.gz = gz;
        const i = tp.i, along = Math.cos(angDiff(c.h, SH[i])); c.slope = clamp((SZ[(i + 1) % NS] - SZ[(i + NS - 1) % NS]) / (2 * DS), -0.3, 0.3) * along;
        const want = c.air ? Math.atan2(c.vz, Math.max(5, Math.abs(c.v))) * 0.7 : Math.atan(c.slope); c.pitch += (want - c.pitch) * Math.min(1, dt * (c.air ? 4 : 12)); } if (ds < -TLEN / 2) ds += TLEN; if (ds > TLEN / 2) ds -= TLEN;
      if (Math.abs(ds) < 10) {
        c.s = tp.s; c.d = tp.d; c.tot += ds;
        c.wrong = ds < -0.002 && c.v > 0.5 ? c.wrong + dt : Math.max(0, c.wrong - dt * 2);
        const cpN = Math.floor(c.tot / (TLEN / 4)); if (cpN > c.cps) c.cps = cpN;
        if (c.tot >= (c.lap + 1) * TLEN && c.cps >= (c.lap + 1) * 4 - 1 && this.t >= 0) {
          c.lap++; const lt = this.t - c.lapT; c.lapT = this.t; if (!c.best || lt < c.best) c.best = lt;
          if (c.p.isMe && c.lap < this.laps) { big("Lap " + (c.lap + 1), c.lap + 1 === this.laps ? "Final lap!" : "Lap time " + fmtT(lt), 1.4); SFX.beep(true); }
          if (c.lap >= this.laps && !c.done) { c.done = true; c.time = this.t; if (!this.finishT) this.finishT = this.t; this.order.push(c); if (c.p.isMe) { const pl = this.order.length; big(pl === 1 ? "1st!" : pl + (pl === 2 ? "nd" : pl === 3 ? "rd" : "th"), "Finished in " + fmtT(c.time), 2.5); SFX.tag(pl === 1); } }
        }
      }
    },
    results() {
      const rows = RACERS.slice().sort((a, b) => (b.done ? 1e6 - b.time : b.tot) - (a.done ? 1e6 - a.time : a.tot)).map((c, i) => ({ n: (i + 1) + ". " + (c.p.isMe ? "You" : c.p.n), col: c.p.isMe ? "#3FE0E8" : c.p.col, s: c.done ? fmtT(c.time) + (c.best ? " · best lap " + fmtT(c.best) : "") : "still racing" }));
      const me = this.me, pl = me.place; record("race", me.done && pl === 1, me.best || 0); results(me.done ? (pl === 1 ? "You won the Big Crate Grand Prix!" : "You came " + pl + (pl === 2 ? "nd" : pl === 3 ? "rd" : "th")) : "Race over", me.done ? "Your time " + fmtT(me.time) + (me.best ? ", best lap " + fmtT(me.best) : "") + "." : "", rows, () => RACE.start());
    },
    // chase camera low behind your kart (V: closer, just behind your helmet)
    drive(dt) {
      const c = this.me; P.x = c.x; P.y = c.y; P.f = 0; SND.acc = 0; this.camZ += (c.z - this.camZ) * Math.min(1, dt * (c.air ? 5 : 9));
      const lead = c.drifting ? c.dsd * -0.25 : 0;
      this.camH += angDiff(c.h + lead, this.camH) * Math.min(1, dt * (c.drifting ? 3 : 5));
      const close = this.view === 1, back = close ? -0.15 : 4.6 + Math.min(1.2, Math.abs(c.v) * 0.06), up = close ? 1.02 : 2.0;
      const ch = close ? c.h : this.camH, cx = c.x + Math.sin(ch) * back, cy = c.y + Math.cos(ch) * back;
      const sh = c.shake > 0 ? (c.shake -= dt, (rr() - 0.5) * c.shake * 0.25) : 0;
      if (!this.camP || close) this.camP = [cx, cy]; else { this.camP[0] += (cx - this.camP[0]) * Math.min(1, dt * 12); this.camP[1] += (cy - this.camP[1]) * Math.min(1, dt * 12); }
      const cz = close ? c.z : this.camZ - Math.sin(c.pitch) * 1.2; camera.position.set(WX(this.camP[0]) + sh, up + sh + cz, WZ(this.camP[1]));
      const la = close ? 8 : 5; camera.lookAt(WX(c.x - Math.sin(close ? c.h : this.camH) * la), (close ? 0.45 + Math.sin(c.pitch) * la : 0.55) + c.z, WZ(c.y - Math.cos(close ? c.h : this.camH) * la));
      const fov = 72 + Math.min(16, Math.max(0, Math.abs(c.v) - 5) * 1.3) + (c.boost > 0 ? 4 : 0); if (Math.abs(camera.fov - fov) > 0.2) { camera.fov += (fov - camera.fov) * Math.min(1, dt * 3); camera.updateProjectionMatrix(); }
      ME.g.visible = !close;
      yaw = this.camH;
    },
    // the mini map shows the whole track while racing
    mini(g, W, H) {
      g.setTransform(1, 0, 0, 1, 0, 0); g.fillStyle = "#12152A"; g.fillRect(0, 0, W, H);
      const pad = 18, sc = Math.min((W - pad * 2) / (HALL.x1 - HALL.x0), (H - pad * 2) / (HALL.y1 - HALL.y0)), ox = (W - (HALL.x1 - HALL.x0) * sc) / 2, oy = (H - (HALL.y1 - HALL.y0) * sc) / 2;
      const X = (x) => ox + (x - HALL.x0) * sc, Y = (y) => oy + (y - HALL.y0) * sc;
      g.strokeStyle = "#2c3050"; g.lineWidth = 2; g.strokeRect(X(HALL.x0), Y(HALL.y0), (HALL.x1 - HALL.x0) * sc, (HALL.y1 - HALL.y0) * sc);
      g.lineJoin = "round"; g.beginPath(); for (let i = 0; i <= NS; i += 4) { const q = i % NS; i ? g.lineTo(X(SX[q]), Y(SY[q])) : g.moveTo(X(SX[q]), Y(SY[q])); } g.closePath();
      g.strokeStyle = "#3a3f63"; g.lineWidth = HW * 2 * sc; g.stroke(); g.strokeStyle = "rgba(63,224,232,.55)"; g.lineWidth = 2; g.stroke();
      for (let i = 1; i < NS; i++) { if (SZ[i] < 2.6) continue; let j = i; while (j < NS - 1 && SZ[j + 1] >= 2.6) j++; g.beginPath(); for (let q = i; q <= j; q += 2) q === i ? g.moveTo(X(SX[q]), Y(SY[q])) : g.lineTo(X(SX[q]), Y(SY[q])); g.strokeStyle = "#12152A"; g.lineWidth = HW * 2 * sc + 3; g.stroke(); g.strokeStyle = "#565d8f"; g.lineWidth = HW * 2 * sc; g.stroke(); g.strokeStyle = "rgba(63,224,232,.75)"; g.lineWidth = 2; g.stroke(); i = j; }
      const si = idx(S0); g.fillStyle = "#fff"; g.fillRect(X(SX[si]) - 1.5, Y(SY[si]) - HW * sc, 3, HW * 2 * sc);
      RACERS.forEach((c) => { g.fillStyle = c.p.isMe ? "#3FE0E8" : c.p.col; g.beginPath(); g.arc(X(c.x), Y(c.y), c.p.isMe ? 6 : 4.5, 0, TAU); g.fill(); if (c.p.isMe) { g.strokeStyle = "#fff"; g.lineWidth = 2; g.stroke(); } });
    },
  };


  // =====================================================================
  //  MENUS, RESULTS, KEYS
  // =====================================================================
  let again = null;
  function results(title, msg, rows, replay) {
    $("resT").textContent = title; $("resP").textContent = msg;
    $("resL").innerHTML = rows.map((r) => `<div><i style="background:${r.col}"></i><span>${r.n}</span><em>${r.s}</em></div>`).join("");
    again = replay; $("results").hidden = false; if (document.pointerLockElement) document.exitPointerLock();
  }
  function openMenu() { endGame(); $("results").hidden = true; $("menu").hidden = false; $("placeSub").textContent = "games"; showRec(); keysLine("<kbd>WASD</kbd> walk <kbd>Shift</kbd> run <kbd>C</kbd> crouch <kbd>Space</kbd> jump <kbd>Tab</kbd> games"); if (document.pointerLockElement) document.exitPointerLock(); }
  function play(which) {
    $("menu").hidden = true; $("results").hidden = true; sndStart();
    if (camera.fov !== 70) { camera.fov = 70; camera.updateProjectionMatrix(); }
    ({ hs: HS, ph: PH, race: RACE })[which].start(); stage.focus({ preventScroll: true }); kick();
  }
  document.querySelectorAll("[data-opt]").forEach((sg) => sg.addEventListener("click", (e) => { const b = e.target.closest("button[data-v]"); if (!b) return; OPT[sg.dataset.opt] = b.dataset.v; if (sg.dataset.opt === "sens") { MOUSE.sens = +b.dataset.v; try { localStorage.setItem("wh_sens", b.dataset.v); } catch (er) { } } sg.querySelectorAll("button").forEach((q) => q.setAttribute("aria-pressed", String(q === b))); }));
  document.querySelectorAll("[data-play]").forEach((b) => b.addEventListener("click", () => play(b.dataset.play)));
  $("walkBtn").addEventListener("click", () => { $("menu").hidden = true; endGame(); placeMe(67, 56.5, 0, 0); $("placeSub").textContent = "walking around"; stage.focus({ preventScroll: true }); kick(); });
  $("backBw").addEventListener("click", () => { const h = host(); if (h.go) { endGame(); h.go("boardwalk"); } else toast("This goes back to the Boardwalk in the Glowfin Lobby."); });
  $("again").addEventListener("click", () => { $("results").hidden = true; if (again) { again(); stage.focus({ preventScroll: true }); kick(); } });
  $("toMenu").addEventListener("click", openMenu);
  stage.addEventListener("click", () => { if (GM.game && document.pointerLockElement !== stage) lockMouse(); });
  document.querySelectorAll('[data-opt="sens"] button').forEach((q) => q.setAttribute("aria-pressed", String(+q.dataset.v === MOUSE.sens)));
  function GM_LOCKING() { return !!GM.game; }
  stage.addEventListener("mousedown", (e) => { if (e.button === 0 && GM.game === PH && PH.role === "hunt" && document.pointerLockElement === stage) keys.shoot = 1; });
  window.addEventListener("keydown", (e) => {
    if (e.target && e.target.tagName === "TEXTAREA") return;
    if (e.code === "Tab") { e.preventDefault(); if ($("menu").hidden) openMenu(); else if (GM.game) $("menu").hidden = true; return; }
    if (!$("menu").hidden || !$("results").hidden) return;
    if (e.code === "KeyE") keys.use = 1; if (e.code === "KeyR") { keys.lock = 1; keys.reset = 1; } if (e.code === "KeyQ") keys.taunt = 1; if (e.code === "KeyV") keys.view = 1; if (e.code === "KeyH") keys.hint = 1;
    if (e.code === "KeyM") setSound(!SND.on);
    if (e.code === "Enter" && GM.game && GM.game.t < -1 && $("blind").style.display === "grid") GM.game.t = -0.01;
    else if (e.code === "Enter") { e.preventDefault(); const h = host(); if (h.chat) { for (const k in keys) keys[k] = 0; h.chat(); } }
    if (/^Digit[1-3]$/.test(e.code)) { const h = host(); if (h.emote) h.emote(["wave", "clap", "laugh"][+e.code.slice(5) - 1]); }
  });

  // =====================================================================
  //  THE HOOKS THE STORE CALLS
  // =====================================================================
  const TMPV = new T.Vector3();
  const GAME = {
    owns: () => !!(GM.game && GM.game.owns()),
    drive: (dt) => GM.game.drive(dt),
    walkSpeed: (base) => sprintSpeed(base),
    nearDoor: (d) => { for (const b of BOTS) if (b.active && b.g.visible && Math.hypot(d.cx - b.x, d.cy - b.y) < (d.kind === "lid" ? 1.5 : 1.9) && Math.abs(d.z - b.f) < 2.2) return true; return false; },
    miniAt: () => GM.game === RACE && RACE.me ? [RACE.me.x, RACE.me.y, RACE.me.h] : [P.x, P.y, yaw],
    mini: (g, W, H, mx, my) => { if (GM.game === RACE) RACE.mini(g, W, H); else if (GM.game && GM.game.mini) GM.game.mini(g, mx, my); },
    frame(dt, now) {
      openRooms.clear(); DOORS.forEach((d) => { if (d.o > 0.5 && d.room) openRooms.add(d.room); });
      // sprint stamina
      const sprinting = keys.run && (keys.f || keys.b || keys.l || keys.r) && GM.game !== RACE;
      if (sprinting && !STAM.tired) { STAM.v -= dt / 3.2; if (STAM.v <= 0) { STAM.v = 0; STAM.tired = true; } } else { STAM.v = Math.min(1, STAM.v + dt / 5.5); if (STAM.tired && STAM.v > 0.35) STAM.tired = false; }
      $("stam").style.width = (STAM.v * 100).toFixed(0) + "%"; $("stam").parentElement.classList.toggle("lo", STAM.tired);
      if (GM.game === PH) { $("en").style.width = PH.darts + "%"; $("enN").textContent = PH.darts; blaster.position.z += (-0.45 - blaster.position.z) * Math.min(1, dt * 12); }
      if (GM.game) GM.game.update(dt, now);
      // name tags fade out up close so a friend right next to you never fills the screen
      BOTS.forEach((b) => { const u = b.g.userData.tag; if (!u) return; const d = camera.position.distanceTo(b.g.getWorldPosition(TMPV)); u.material.opacity = GM.game === RACE ? Math.max(0, Math.min(1, (d - 6) / 4)) : Math.max(0, Math.min(1, (d - 1.8) / 1.6)); const k = Math.min(1, 0.4 + d / 12); u.scale.set(0.98 * k, 0.245 * k, 1); });
      if (toastT > 0) { toastT -= dt; if (toastT <= 0) $("toast").style.opacity = 0; }
      if (bigT > 0) { bigT -= dt; if (bigT <= 0) $("big").style.opacity = 0; }
    },
    boot() {
      const lb = $("lbar"), lt = $("ltext");
      lb.style.width = "40%"; lt.textContent = "Teaching the computer players their way round...";
      setTimeout(() => {
        const t0 = performance.now(); navBuild(); buildPlaces();
        lb.style.width = "70%"; lt.textContent = "Painting the race track...";
        setTimeout(() => {
          buildRace(); buildDecoys(); setBoards("GAMES TONIGHT", "Hide and seek · Prop hunt · Kart race");
          // warm every shader now (carts, props, darts, confetti) so nothing stutters the first time it shows
          const warm = [raceGroup, meProp, blaster, ME.g]; BOTS.forEach((b) => warm.push(b.g));
          [mkKart("#ffffff", 0)].forEach((c) => warm.push(c.g)); KFANS.forEach((f) => warm.push(f.g)); BOTS.forEach((b) => addHelmet(b, b.col)); addHelmet(ME, "#3FE0E8"); BOTS.concat([ME]).forEach((b) => (b.helmet.visible = true)); SPARKS.forEach((sp) => (sp.m.visible = true)); ITEM_VIS.forEach((m) => (m.visible = true)); const wk = mkKart("#ffffff", 0); addBubble(wk); wk.bub.visible = true; wk.glow.visible = true; warm.push(wk.g); puff(60, 50, -5); dartFly(new T.Vector3(0, -5, 0), new T.Vector3(0, -5, 1), false);
          const vis = warm.map((o) => o.visible); warm.forEach((o) => (o.visible = true)); BOTS.forEach((b) => (b.g.userData.ring.visible = true));
          try { renderer.compile(scene, camera); } catch (e) { }
          if (composer && pretty) composer.render(); else renderer.render(scene, camera);
          warm.forEach((o, i) => (o.visible = vis[i])); BOTS.forEach((b) => (b.g.userData.ring.visible = false)); BOTS.concat([ME]).forEach((b) => (b.helmet.visible = false)); SPARKS.forEach((sp) => (sp.m.visible = false)); ITEM_VIS.forEach((m) => (m.visible = false));
          window.WH_BOOT = { ms: Math.round(performance.now() - t0), nav: NAV.n, places: PLACES.length, decoys: DECOYS.length, cones: CONES.length, track: Math.round(TLEN) };
          lb.style.width = "100%"; setTimeout(() => { $("loading").hidden = true; openMenu(); window.WH_READY = true; if (IN_LOBBY) { loadStats(0); const h = host(); if (h.ready) h.ready(); } }, 150);
        }, 30);
      }, 30);
    },
  };

  // ================= GLOWFIN LOBBY HOOKUP =================
  // ---- your results: games played, wins in each game and your best kart lap ----
  const SAVE_KEY = "glowfin-warehouse", STATS = { games: 0, hs: 0, ph: 0, race: 0, lap: 0 };
  function showRec() { const el = $("rec"); if (!el) return; el.textContent = STATS.games ? "Your record: " + STATS.games + (STATS.games === 1 ? " game" : " games") + " · hide and seek wins " + STATS.hs + " · prop hunt wins " + STATS.ph + " · kart race wins " + STATS.race + (STATS.lap ? " · best lap " + fmtT(STATS.lap / 1000) : "") : "Your wins and your best lap are kept here."; }
  const takeStats = (d) => { if (!d || typeof d !== "object") return; ["games", "hs", "ph", "race", "lap"].forEach((k) => (STATS[k] = Math.max(0, d[k] | 0))); showRec(); };
  let statsOk = !IN_LOBBY; // in the Lobby nothing is saved until Tower has answered, so empty results never overwrite yours
  if (!IN_LOBBY) { try { takeStats(JSON.parse(localStorage.getItem(SAVE_KEY) || "null")); } catch (e) { } }
  const loadStats = (tries) => { const h = host(); if (!h.warehouse) { statsOk = true; return; } Promise.resolve(h.warehouse()).then((d) => { takeStats(d && d.stats); statsOk = true; }).catch(() => { if (tries < 5) setTimeout(() => loadStats(tries + 1), 3000 * (tries + 1)); }); };
  function record(kind, won, lap) {
    STATS.games++; if (won) STATS[kind]++; const ms = Math.round((lap || 0) * 1000); if (ms > 5000 && (!STATS.lap || ms < STATS.lap)) STATS.lap = ms; showRec();
    if (!statsOk) return; const s = Object.assign({}, STATS), h = host();
    if (h.warehouse) Promise.resolve(h.warehouse(s)).catch(() => { }); else try { localStorage.setItem(SAVE_KEY, JSON.stringify(s)); } catch (e) { }
  }
  // ---- other people in the store: the same Toy Blocks people as the computer players, with their name over their head ----
  const OTHERS = new Map();
  function setPeople(list) {
    const seen = new Set();
    (list || []).forEach((p) => {
      if (!p || p.id == null) return; const id = String(p.id); seen.add(id);
      const col = /^#[0-9a-f]{6}$/i.test(p.color || "") ? p.color : "#7AA7FF", nm = String(p.name || "Someone").slice(0, 18);
      let o = OTHERS.get(id);
      if (o && (o.col !== col || o.n !== nm)) { G.fx.remove(o.g); OTHERS.delete(id); o = null; }
      if (!o) { let seed = 7; for (let q = 0; q < id.length; q++) seed = (seed * 31 + id.charCodeAt(q)) % 9973;
        o = { g: mkPerson(nm, col, seed), n: nm, col, i: seed % 7, x: +p.x || 0, y: +p.z || 0, f: +p.h || 0, yaw: +p.yaw || 0, ph: 0, pose: "stand", run: false, crouch: false }; OTHERS.set(id, o); }
      o.tx = +p.x || 0; o.ty = +p.z || 0; o.tf = +p.h || 0; o.tyaw = +p.yaw || 0; o.crouch = !!p.cr; o.act = p.act || "";
    });
    OTHERS.forEach((o, id) => { if (!seen.has(id)) { G.fx.remove(o.g); OTHERS.delete(id); } });
  }
  function peopleFrame(dt, now) {
    const k = Math.min(1, dt * 8), show = GM.game !== RACE;
    OTHERS.forEach((o) => {
      o.g.visible = show; if (!show) return;
      const dx = o.tx - o.x, dy = o.ty - o.y, far = Math.hypot(dx, dy);
      if (far > 12) { o.x = o.tx; o.y = o.ty; o.f = o.tf; } else { o.x += dx * k; o.y += dy * k; o.f += (o.tf - o.f) * k; }
      o.yaw += angDiff(o.tyaw, o.yaw) * k; o.run = far > 0.9;
      o.pose = o.act === "wave" || o.act === "clap" || o.act === "laugh" ? "cheer" : "stand";
      botPose(o, far > 0.06 && far <= 12, dt, now);
      const u = o.g.userData.tag, d = camera.position.distanceTo(o.g.getWorldPosition(TMPV)); u.material.opacity = Math.max(0, Math.min(1, (d - 1.8) / 1.6));
    });
  }
  const DOOR_AT = [67, 56.5]; // just inside the store entrance
  // ---- what the Lobby page calls ----
  window.GF_WAREHOUSE = {
    me: () => (GM.game === RACE ? { x: DOOR_AT[0], z: DOOR_AT[1], yaw: 0, h: 0, cr: 0, sit: -1 } : { x: +P.x.toFixed(3), z: +P.y.toFixed(3), yaw: +(yaw + Math.PI).toFixed(3), h: +Math.max(0, P.f).toFixed(2), cr: P.H < 1 ? 1 : 0, sit: -1 }),
    setPeople,
    onFull() { },
    setGame() { }, hint() { }, // the Lobby's own Hide and seek and Tag are played in the Cinema
    arrive() { openMenu(); placeMe(DOOR_AT[0], DOOR_AT[1], 0, 0); },
    begin() { awake = true; try { window.focus(); } catch (e) { } if (SND.on && SND.ctx && SND.ctx.state === "suspended") SND.ctx.resume().catch(() => { }); kick(); },
    letGo() { awake = false; for (const k in keys) keys[k] = 0; if (document.pointerLockElement) document.exitPointerLock(); if (SND.ctx && SND.ctx.state === "running") SND.ctx.suspend().catch(() => { }); },
    setFast(fast) { autoDropped = true; if (pretty === !!fast) setPretty(!fast); },
    quiet() { setSound(false); },
  };
  window.WHG = { OTHERS, STATS, record, HS, PH, RACE, NAV, BOTS, ME, DECOYS, PLACES, TRACK, TLEN, trackS, trackAt, navNear, navPath, navWay, losClear, play, openMenu, endGame, OPT, keys, P, GM, onCourse, trackPos, RACERS, ITEMFX, ITEMS, PARCELS, SZ, HALL, S0, SX, SY, SH, SK, VPROF, get yaw() { return yaw; }, set yaw(v) { yaw = v; }, set pitch(v) { pitch = v; }, camera, renderer, scene };

  const start = () => { drawBlueprint(); setMode("walk"); yaw = 0; GAME.boot(); kick(); };
  if (document.fonts && document.fonts.ready) document.fonts.ready.then(start, start); else start();
})();
