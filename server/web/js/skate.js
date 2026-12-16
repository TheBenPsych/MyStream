/* Glowfin Lobby: Low Tide Skate Park (see web/skate.html). Made from the design demo by tools/build_web.py. */
"use strict";
const T = THREE, G = 9.81;
const $ = (id) => document.getElementById(id);
const clamp = (v, a, b) => Math.max(a, Math.min(b, v));
const lerp = (a, b, t) => a + (b - a) * t;

/* =====================================================================
   1. THE COURSE: one height function the physics and the meshes share
   ===================================================================== */
const PAD = { x0: -38, x1: 40, z0: -19, z1: 18 };
// The park is fenced in (Ben 2026-12-16: "add boundaries"): the pad, plus a paved plaza by the Board Shack
// that the arch opens onto, plus a short gate path back to the Boardwalk. Anything else is fence.
const PLAZA = { x0: -56, x1: -38, z0: -3, z1: 12 };
const GATE = { z0: 2.1, z1: 6.3 };                 // the arch opening between plaza and park
const EXIT = { x0: -61, z0: 2.6, z1: 5.8 };        // the gate path back to the Boardwalk
const SHACK = { x0: -49.6, x1: -44.1, z0: 8.2, z1: 11.8 };
function inLot(x, z) {
  if (x >= PAD.x0 && x <= PAD.x1 && z >= PAD.z0 && z <= PAD.z1) return true;
  if (x >= PLAZA.x0 && x < PAD.x0 && z >= PLAZA.z0 && z <= PLAZA.z1) {
    if (x > -40.5 && x < -39.9 && (z < GATE.z0 || z > GATE.z1)) return false; // fence between plaza and park
    if (x >= SHACK.x0 && x <= SHACK.x1 && z >= SHACK.z0 && z <= SHACK.z1) return false;
    if (x >= -55.5 && x <= -54.3 && z >= 10.1 && z <= 11.1) return false; // drinks machine
    return true; }
  if (x >= EXIT.x0 && x < PLAZA.x0 && z >= EXIT.z0 && z <= EXIT.z1) return true;
  return false;
}
const QPS = [], BOXES = [], BANKS = [], LINES = [];
function addQP(o) { // axis = direction you climb, at = lip position on that axis
  o.R = o.H / o.ratio; o.Tt = Math.sqrt(o.R * o.R - (o.R - o.H) ** 2);
  o.alongZ = o.ax === 0; o.lipA = o.ax * (o.alongZ ? 0 : o.at) + o.az * (o.alongZ ? o.at : 0);
  QPS.push(o);
  const wp = (w) => o.alongZ ? [w, o.H, o.at] : [o.at, o.H, w];
  LINES.push({ a: wp(o.w0), b: wp(o.w1), kind: "coping", name: o.name, inx: -o.ax, inz: -o.az });
  return o;
}
function qpH(o, x, z) {
  const a = x * o.ax + z * o.az, w = o.alongZ ? x : z;
  if (w < o.w0 || w > o.w1) return -1e9;
  const u = a - (o.lipA - o.Tt);
  if (u < 0) return -1e9;
  if (u <= o.Tt) return o.R - Math.sqrt(Math.max(0, o.R * o.R - u * u));
  if (u <= o.Tt + o.deck) return o.H;
  return -1e9;
}
const BOWL = { cx: -24, cz: -4, D: 2.3 };
BOWL.R = BOWL.D / 0.96; BOWL.Tt = Math.sqrt(BOWL.R ** 2 - (BOWL.R - BOWL.D) ** 2);
BOWL.r = (t) => 9.2 + 2.3 * Math.cos(2 * t) - 1.4 * Math.cos(t) + 0.5 * Math.sin(3 * t);
function bowlH(x, z) {
  const dx = x - BOWL.cx, dz = z - BOWL.cz, rho = Math.hypot(dx, dz);
  if (rho > 13.5) return null;
  const d = BOWL.r(Math.atan2(dz, dx)) - rho;
  if (d <= 0) return null;
  if (d >= BOWL.Tt) return -BOWL.D;
  const u = BOWL.Tt - d;
  return -BOWL.D + BOWL.R - Math.sqrt(Math.max(0, BOWL.R ** 2 - u * u));
}
const box = (x0, x1, z0, z1, h, name) => BOXES.push({ x0, x1, z0, z1, h, name });
const bank = (x0, x1, z0, z1, h0, h1, dir) => BANKS.push({ x0, x1, z0, z1, h0, h1, dir });
const line = (a, b, kind, name, extra) => LINES.push(Object.assign({ a, b, kind, name }, extra || {}));
function bankH(b, x, z) {
  if (x < b.x0 || x > b.x1 || z < b.z0 || z > b.z1) return -1e9;
  let t = b.dir === "x" ? (x - b.x0) / (b.x1 - b.x0) : (z - b.z0) / (b.z1 - b.z0);
  // a short curved start at the low end so the board rolls onto the slope instead of hitting a crease
  const up = b.h1 > b.h0, lo = Math.min(b.h0, b.h1), hi = Math.max(b.h0, b.h1); if (!up) t = 1 - t;
  const a = 0.22, f = t < a ? t * t / (2 * a * (1 - a / 2)) : (t - a / 2) / (1 - a / 2);
  return lo + (hi - lo) * f;
}

// The Swell (big near-vert quarter pipe along the back)
const SWELL = addQP({ name: "swell", ax: 0, az: -1, at: -16.6, w0: -8, w1: 28, H: 3.0, ratio: 0.96, deck: 1.6 });
// East quarter pipe
const EASTQP = addQP({ name: "east", ax: 1, az: 0, at: 38.4, w0: -12, w1: 16, H: 2.4, ratio: 0.88, deck: 1.4 });
// The Ripple mini ramp (two quarters facing each other)
const RIP_N = addQP({ name: "ripple", ax: 0, az: -1, at: 7.6, w0: -36, w1: -16, H: 1.9, ratio: 0.8, deck: 1.4 });
const RIP_S = addQP({ name: "ripple", ax: 0, az: 1, at: 16.8, w0: -36, w1: -16, H: 1.9, ratio: 0.8, deck: 1.2 });
// Pier Plaza
box(4, 12, -5, -1, 0.55, "funbox");
bank(1.6, 4, -5, -1, 0, 0.55, "x"); bank(12, 14.4, -5, -1, 0.55, 0, "x");
bank(-5, -2, -4.5, -1.5, 0, 0.75, "x"); // kicker
box(18, 32, 8, 16.5, 1.2, "platform");
box(22, 28, 7.25, 8, 0.9, "step"); box(22, 28, 6.5, 7.25, 0.6, "step"); box(22, 28, 5.75, 6.5, 0.3, "step");
bank(18, 22, 5, 8, 0, 1.2, "z"); bank(28, 32, 5, 8, 0, 1.2, "z");
box(21, 29, 13, 13.6, 1.65, "bench");
// railings at the back of each deck stop you rolling off (you can still ride off the open ends)
box(-8, 28, -18.24, -18.14, 4.2, "railing"); box(39.66, 39.76, -12, 16, 3.6, "railing"); box(-36, -16, 17.9, 18.0, 3.1, "railing"); box(-36, -16, 6.2, 6.3, 3.1, "railing");
line([4, 0.55, -5], [12, 0.55, -5], "ledge", "funbox"); line([4, 0.55, -1], [12, 0.55, -1], "ledge", "funbox");
line([-2, 0.45, 4], [14, 0.45, 4], "rail", "flatrail");
line([25, 2.05, 8.6], [25, 0.85, 5.6], "rail", "handrail");
line([21, 1.65, 13], [29, 1.65, 13], "ledge", "bench"); line([21, 1.65, 13.6], [29, 1.65, 13.6], "ledge", "bench");
line([18, 1.2, 8], [18, 1.2, 16.5], "ledge", "platform"); line([32, 1.2, 8], [32, 1.2, 16.5], "ledge", "platform");
// Bowl coping as a ring of short lines
{ const N = 72; for (let i = 0; i < N; i++) { const t0 = i / N * Math.PI * 2, t1 = (i + 1) / N * Math.PI * 2;
  const P = (t) => { const r = BOWL.r(t) + 0.02; return [BOWL.cx + Math.cos(t) * r, 0, BOWL.cz + Math.sin(t) * r]; };
  const a = P(t0), b = P(t1), m = (t0 + t1) / 2; line(a, b, "coping", "bowl", { inx: -Math.cos(m), inz: -Math.sin(m) }); } }

function hAt(x, z) {
  if (!inLot(x, z)) return 9; // the fence
  let h = 0;
  const b = bowlH(x, z); if (b !== null) h = b;
  for (const q of QPS) { const v = qpH(q, x, z); if (v > h) h = v; }
  for (const o of BOXES) if (x >= o.x0 && x <= o.x1 && z >= o.z0 && z <= o.z1 && o.h > h) h = o.h;
  for (const o of BANKS) { const v = bankH(o, x, z); if (v > h) h = v; }
  return h;
}
const onSand = (x, z) => !inLot(x, z); // the park is fenced now, so you can't reach the sand
function slope1(x, z, alongX) { // central difference, but ignore a side that is a sudden step (box edge, stair, curb)
  const e = 0.002, h0 = hAt(x, z), H = (d) => alongX ? hAt(x + d, z) : hAt(x, z + d);
  const df = H(e) - h0, db = h0 - H(-e);
  const step = (d, half) => Math.abs(d) > 0.004 && (Math.abs(half) < 0.2 * Math.abs(d) || Math.abs(d - half) < 0.2 * Math.abs(d));
  const jf = step(df, H(e / 2) - h0), jb = step(db, h0 - H(-e / 2));
  if (jf && jb) return 0; if (jf) return db / e; if (jb) return df / e;
  return (df + db) / (2 * e);
}
function isJump(x0, z0, x1, z1) { // true when the height changes as a sudden step between two points (not a curve)
  let h0 = hAt(x0, z0), h1 = hAt(x1, z1); if (Math.abs(h1 - h0) < 0.05) return false;
  let lo = 0, hi = 1; const mid = (h0 + h1) / 2, up = h1 > h0;
  for (let i = 0; i < 24; i++) { const m = (lo + hi) / 2, hm = hAt(lerp(x0, x1, m), lerp(z0, z1, m)); if ((hm > mid) === up) hi = m; else lo = m; }
  return Math.abs(hAt(lerp(x0, x1, hi), lerp(z0, z1, hi)) - hAt(lerp(x0, x1, lo), lerp(z0, z1, lo))) > 0.05;
}
function normalAt(x, z, out) { return out.set(-slope1(x, z, true), 1, -slope1(x, z, false)).normalize(); }

/* =====================================================================
   2. SKATE PHYSICS (shared by you and the local skaters)
   ===================================================================== */
const UP = new T.Vector3(0, 1, 0), GRAV = new T.Vector3(0, -G, 0);
const _n = new T.Vector3(), _n2 = new T.Vector3(), _a = new T.Vector3(), _t = new T.Vector3(), _q = new T.Quaternion(), _v3 = new T.Vector3();
const heading = (x, z) => Math.atan2(x, z);
const dirOf = (yaw, out) => out.set(Math.sin(yaw), 0, Math.cos(yaw));
const wrapA = (a) => { while (a > Math.PI) a -= 2 * Math.PI; while (a < -Math.PI) a += 2 * Math.PI; return a; };

// Speed settings. Real skaters cruise 12-19 km/h and push hard to ~20-25 km/h; arcade skate games run about twice that.
const SPEEDS = {
  chill: { name: "Real life", cap: 6.2, acc: 4.6, every: 0.55, pump: 1.9, roll: 0.09, drag: 0.0021, landLoss: 0.22 },
  fast:  { name: "Fast", cap: 12.5, acc: 9.0, every: 0.42, pump: 3.2, roll: 0.06, drag: 0.0012, landLoss: 0.06, maxAir: 3.2 },
  turbo: { name: "Turbo", cap: 16.5, acc: 12.0, every: 0.36, pump: 4.2, roll: 0.05, drag: 0.0008, landLoss: 0.03, maxAir: 4.0 },
};
const NPC_SPEED = { cap: 9.4, acc: 5.2, every: 0.55, pump: 1.9, roll: 0.09, drag: 0.0021 };
let speedMode = "fast";
const SAND_SPEED = { cap: 2.5, acc: 3, every: 0.6, pump: 0, roll: 0.09, drag: 0.0021 }; // wheels dig into sand
class Rider {
  constructor(opts) {
    this.npc = !!opts.npc; this.p = new T.Vector3(); this.v = new T.Vector3(); this.f = new T.Vector3(1, 0, 0); this.n = new T.Vector3(0, 1, 0);
    this.state = "ground"; this.yaw = 0; this.charge = 0; this.crouch = 0; this.pushT = 0; this.pushCool = 0;
    this.flip = null; this.flipVis = { rx: 0, ry: 0 }; this.grab = 0; this.airT = 0; this.spin = 0; this.autoLeft = 0; this.autoRate = 0; this.airOut = false;
    this.grind = null; this.bal = 0; this.grindCool = 0; this.bailT = 0; this.lastSafe = new T.Vector3(); this.lastSafeYaw = 0; this.safeT = 0;
    this.pending = []; this.takeoff = new T.Vector3(); this.peakY = 0; this.airFrom = ""; this.events = opts.events || (() => {});
    this.steerVis = 0; this.upVis = new T.Vector3(0, 1, 0); this.visOff = new T.Vector3(); this.wheelRot = 0;
  }
  place(x, z, yaw) {
    this.p.set(x, hAt(x, z), z); this.v.set(0, 0, 0); normalAt(x, z, this.n); dirOf(yaw, this.f); this.yaw = yaw;
    this.state = "ground"; this.grind = null; this.flip = null; this.flipVis.rx = this.flipVis.ry = 0; this.grab = 0; this.pending = []; this.bailT = 0;
    this.lastSafe.copy(this.p); this.lastSafeYaw = yaw;
  }
  ollie(power) {
    if (this.state === "ground") {
      const k = 2.7 + 1.6 * power; this.popped = true; this.v.addScaledVector(this.n, k); this.v.y = Math.max(this.v.y, k * 0.75);
      this.goAir(false); this.p.addScaledVector(this.n, 0.03); this.events("pop");
    } else if (this.state === "grind") {
      const g = this.grind; this.v.copy(g.dir).multiplyScalar(g.u); this.v.y += 3.4 + 1.2 * power;
      if (g.L.inx !== undefined) { this.v.x += g.L.inx * 1.0; this.v.z += g.L.inz * 1.0; }
      this.endGrind(); this.goAir(false); this.p.y += 0.05; this.events("pop");
    }
  }
  goAir(airOut) {
    if (!airOut && this.state !== "ground") this.popped = false; if (airOut) this.popped = false;
    this.state = "air"; this.airT = 0; this.spin = 0; this.airOut = airOut; this.takeoff.copy(this.p); this.peakY = this.p.y; this.grindCool = 0.12;
    const fh = Math.hypot(this.f.x, this.f.z);
    if (fh > 0.3) this.yaw = heading(this.f.x, this.f.z);
    else { const nh = Math.hypot(this.n.x, this.n.z) || 1; const s = this.f.y > 0 ? -1 : 1; this.yaw = heading(s * this.n.x / nh, s * this.n.z / nh); }
    this.autoLeft = 0;
  }
  bail(why) {
    if (this.state === "bail") return;
    this.state = "bail"; this.bailT = 1.5; this.flip = null; this.grind = null; this.pending = [];
    this.events("bail", why);
  }
  endGrind() { if (this.grind) this.events("grindEnd", this.grind); this.grind = null; }
  step(dt, inp) {
    if (this.grindCool > 0) this.grindCool -= dt;
    this.visOff.multiplyScalar(Math.exp(-18 * dt));
    if (this.state === "bail") {
      this.bailT -= dt; this.v.multiplyScalar(Math.exp(-3 * dt)); this.v.y = 0;
      const nx = this.p.x + this.v.x * dt, nz = this.p.z + this.v.z * dt, hn = hAt(nx, nz);
      if (Math.abs(hn - this.p.y) < 0.4) { this.p.set(nx, hn, nz); } else this.v.set(0, 0, 0);
      if (this.bailT <= 0) { this.place(this.lastSafe.x, this.lastSafe.z, this.lastSafeYaw); this.visOff.set(0, 0, 0); this.events("respawn"); }
      return;
    }
    // tricks animate in any state
    if (this.flip) { this.flip.t += dt; const k = clamp(this.flip.t / this.flip.dur, 0, 1); const e = 1 - Math.pow(1 - k, 2);
      this.flipVis.rx = this.flip.rx * e; this.flipVis.ry = this.flip.ry * e; if (k >= 1) { this.pending.push(this.flip.name); this.flip = null; this.flipVis.rx = this.flipVis.ry = 0; } }
    if (this.state === "ground") this.stepGround(dt, inp);
    else if (this.state === "air") this.stepAir(dt, inp);
    else if (this.state === "grind") this.stepGrind(dt, inp);
  }
  unstick() { // never rest on the edge of a box: step to the nearest spot whose surface matches our height
    const p = this.p; if (Math.abs(hAt(p.x, p.z) - p.y) < 0.04) return;
    for (let r = 0.02; r < 0.6; r += 0.02) for (let a = 0; a < 16; a++) { const x = p.x + Math.cos(a / 16 * 6.283) * r, z = p.z + Math.sin(a / 16 * 6.283) * r, h = hAt(x, z);
      if (Math.abs(h - p.y) < 0.04 && Math.abs(hAt(x + 0.01, z) - h) < 0.05 && Math.abs(hAt(x, z + 0.01) - h) < 0.05) { p.set(x, h, z); return; } }
  }
  capAir() { // fast modes: keep vert airs a fun height so you can land them (like arcade skate games do)
    const m = this.npc ? null : SPEEDS[speedMode].maxAir; if (m) this.v.y = Math.min(this.v.y, Math.sqrt(2 * G * m));
  }
  stepGround(dt, inp) {
    this.unstick();
    const SP = this.npc ? NPC_SPEED : onSand(this.p.x, this.p.z) ? SAND_SPEED : SPEEDS[speedMode];
    const p = this.p, v = this.v, n = normalAt(p.x, p.z, this.n);
    const sand = onSand(p.x, p.z);
    _a.copy(GRAV).addScaledVector(n, -n.dot(GRAV)); // gravity along the surface
    let speed = v.length();
    const fv = v.dot(this.f), sgn = fv < -0.2 ? -1 : 1;
    // push / pump
    this.pushCool -= dt; if (this.pushT > 0) this.pushT -= dt;
    if (inp.push && this.crouch < 0.3) {
      if (n.y > 0.94) { if (this.pushT <= 0 && this.pushCool <= 0 && speed < SP.cap) { this.pushT = 0.5; this.pushCool = SP.every; this.events("push"); } }
      else if (speed > 0.5 && v.dot(_a) > 0) v.addScaledVector(v, SP.pump * dt / speed);
    }
    if (this.pushT > 0.18 && speed < SP.cap) v.addScaledVector(this.f, sgn * SP.acc * Math.min(1, (SP.cap - speed) / 2 + 0.25) * dt);
    if (inp.brake && speed > 0) { const d = Math.min(speed, 5.0 * dt); v.addScaledVector(v, -d / speed); }
    v.addScaledVector(_a, dt);
    speed = v.length();
    if (speed > 0) { const fr = (sand ? 2.6 : SP.roll) + SP.drag * speed * speed; v.addScaledVector(v, -Math.min(speed, fr * dt) / speed); }
    // carve: turn board + velocity together around the surface normal
    const turn = (inp.steer || 0) * clamp(2.8 - 0.12 * speed, 1.15, 2.8) * dt;
    if (turn) { _q.setFromAxisAngle(n, -turn); this.f.applyQuaternion(_q); v.applyQuaternion(_q); }
    // wheel grip: kill sideways slide
    const fv2 = v.dot(this.f); _t.copy(v).addScaledVector(this.f, -fv2).addScaledVector(n, -v.dot(n));
    v.copy(this.f).multiplyScalar(fv2).addScaledVector(_t, Math.exp(-(inp.brake ? 4 : 11) * dt));
    v.addScaledVector(n, -v.dot(n));
    speed = v.length();
    if (speed < 0.06 && !inp.push && n.y > 0.97) { v.set(0, 0, 0); speed = 0; }
    // move
    const nx = p.x + v.x * dt, ny = p.y + v.y * dt, nz = p.z + v.z * dt;
    const hn = hAt(nx, nz);
    const steepUp = v.y > 0.2 && (n.y < 0.7 || Math.hypot(v.x, v.z) < v.y * 0.5);
    if (steepUp && inp.push && !this.npc && n.y < 0.7 && (ny - hn > 0.04 || (() => { const nh = Math.hypot(n.x, n.z) || 1; return normalAt(nx - n.x / nh * 0.012, nz - n.z / nh * 0.012, _n2).y > 0.9; })())) {
      // hold W at the top: roll out onto the deck
      const nh = Math.hypot(n.x, n.z) || 1, hx = -n.x / nh, hz = -n.z / nh, sp = Math.max(1.6, speed * 0.5);
      let dx = p.x, dz = p.z; for (let i = 0; i < 40 && hAt(dx, dz) < p.y - 0.5; i++) { dx += hx * 0.02; dz += hz * 0.02; }
      dx += hx * 0.15; dz += hz * 0.15; p.set(dx, hAt(dx, dz), dz); v.set(hx * sp, 0, hz * sp); this.f.set(hx, 0, hz); this.n.set(0, 1, 0); return;
    }
    if (ny - hn > 0.04 && !steepUp && speed < 7.5 && !isJump(p.x, p.z, nx, nz) && hn > p.y - 1.5) {
      // rolling over a coping or crest onto a curve: lean in and stay on the surface (drop in)
    } else if (ny - hn > 0.04) {
      // the ground falls away: launch
      if (steepUp) { // top of a near-vertical wall: air out straight up
        const nh = Math.hypot(n.x, n.z) || 1, hx = n.x / nh, hz = n.z / nh, k = v.x * hx + v.z * hz;
        v.x += hx * (0.35 - k); v.z += hz * (0.35 - k);
        p.set(p.x, ny, p.z); this.capAir(); this.goAir(true);
        const air = 2 * v.y / G; this.autoLeft = Math.PI; this.autoRate = Math.PI / Math.max(0.28, air * 0.92); this.autoDir = inp.steer ? Math.sign(inp.steer) : 1;
        this.airFrom = this.nearQP(p.x, p.z);
      } else { p.set(nx, ny, nz); this.goAir(false); this.airFrom = ""; }
      return;
    }
    const lipQ = () => { const nh = Math.hypot(n.x, n.z) || 1, qx = nx - n.x / nh * 0.012, qz = nz - n.z / nh * 0.012; return normalAt(qx, qz, _n2).y > 0.9 && hAt(qx, qz) <= ny + 0.06; };
    if (steepUp && lipQ()) { // reached the lip: pop up and fall back in
      const nh = Math.hypot(n.x, n.z) || 1, hx = n.x / nh, hz = n.z / nh, k = v.x * hx + v.z * hz;
      v.x += hx * (0.35 - k); v.z += hz * (0.35 - k); v.y = Math.max(v.y, 0.4); this.capAir(); p.y += 0.02; this.goAir(true);
      const air = 2 * v.y / G; this.autoLeft = Math.PI; this.autoRate = Math.PI / Math.max(0.28, air * 0.92); this.autoDir = inp.steer ? Math.sign(inp.steer) : 1; this.airFrom = this.nearQP(p.x, p.z);
      return;
    }
    if (hn - ny > 0.06) {
      // rising faster than the board: is it a wall or a ramp?
      const hit = sweep(p.x, p.y + 0.02, p.z, nx, ny + 0.02, nz);
      if (hit.wall) { this.wallHit(nx, nz); return; }
    }
    normalAt(nx, nz, _n2);
    if (n.y > 0.9 && _n2.y < 0.5 && hn > p.y + 0.01) { this.wallHit(nx, nz); return; } // real ramps curve up gradually; a sudden wall is a wall
    p.set(nx, hn, nz);
    v.addScaledVector(_n2, -v.dot(_n2)); const s2 = v.length(); if (s2 > 1e-6 && speed > 0) v.multiplyScalar(speed / s2);
    this.f.addScaledVector(_n2, -this.f.dot(_n2)); if (this.f.lengthSq() > 1e-4) this.f.normalize();
    this.n.copy(_n2);
    if (_n2.y > 0.985 && !sand) { this.safeT += dt; if (this.safeT > 0.4) { this.safeT = 0; this.lastSafe.copy(p); this.lastSafeYaw = heading(this.f.x, this.f.z); } }
    if (this.state === "ground") this.yaw = Math.hypot(this.f.x, this.f.z) > 0.3 ? heading(this.f.x, this.f.z) : this.yaw;
  }
  nearQP(x, z) { let best = "", bd = 3; for (const q of QPS) { const a = x * q.ax + z * q.az, d = Math.abs(a - q.lipA); if (d < bd) { bd = d; best = q.name; } } const b = bowlH(x, z); return b !== null || (Math.hypot(x - BOWL.cx, z - BOWL.cz) < 13.5 && !best) ? "bowl" : best; }
  wallHit(nx, nz) {
    const p = this.p, v = this.v, sp = Math.hypot(v.x, v.z);
    const mx = nx - p.x, mz = nz - p.z, ml = Math.hypot(mx, mz) || 1; // back off the wall a little
    for (let k = 0; k < 15 && hAt(p.x, p.z) > p.y + 0.03; k++) { p.x -= mx / ml * 0.02; p.z -= mz / ml * 0.02; }
    p.x -= mx / ml * 0.01; p.z -= mz / ml * 0.01;
    if (hAt(nx, nz) > 8) { // the park fence: glance off and roll along it, never stuck facing it
      const bx = hAt(nx, p.z) > 8, bz = hAt(p.x, nz) > 8; let vn;
      if (bx && !bz) { vn = Math.abs(v.x); v.x *= -0.12; v.z = Math.sign(v.z || this.f.z || 1) * Math.max(Math.abs(v.z) * 0.85, sp * 0.45); }
      else if (bz && !bx) { vn = Math.abs(v.z); v.z *= -0.12; v.x = Math.sign(v.x || this.f.x || 1) * Math.max(Math.abs(v.x) * 0.85, sp * 0.45); }
      else { vn = sp; v.x *= -0.3; v.z *= -0.3; }
      if (this.state === "ground") { const h = Math.hypot(v.x, v.z); if (h > 0.2) { this.f.set(v.x / h, 0, v.z / h); this.yaw = heading(this.f.x, this.f.z); } }
      this.events("thud", vn);
      if (vn > 7 && !this.npc) this.bail("Hit the fence");
      return;
    }
    const bx = hAt(nx, p.z) - p.y > 0.08, bz = hAt(p.x, nz) - p.y > 0.08;
    if (bx || (!bx && !bz)) v.x *= -0.25;
    if (bz || (!bx && !bz)) v.z *= -0.25;
    this.events("thud", sp);
    if (sp > 5.5 && !this.npc) this.bail("Hit the wall");
  }
  stepAir(dt, inp) {
    const p = this.p, v = this.v;
    this.airT += dt; v.y -= G * dt; v.multiplyScalar(1 - 0.002 * dt * v.length());
    const sp = (inp.steer || 0) * 6.3 * dt; this.yaw += sp; this.spin += sp;
    if (this.autoLeft > 0) { const s = Math.min(this.autoLeft, this.autoRate * dt); this.autoLeft -= s; this.yaw += s * this.autoDir; }
    this.grab = inp.grab ? this.grab + dt : 0;
    const nx = p.x + v.x * dt, ny = p.y + v.y * dt, nz = p.z + v.z * dt;
    if (ny > this.peakY) this.peakY = ny;
    // rails and coping lock on when you come down onto them
    if (this.grindCool <= 0 && v.y < 1.5) {
      const rad = inp.grind ? 0.8 : 0.32;
      for (const L of LINES) {
        if (L.kind === "coping" && !inp.grind && !this.npc) continue;
        if (this.npc) continue;
        const c = closestOn(L, nx, ny, nz); const dh = Math.hypot(nx - c.x, nz - c.z), dy = ny - c.y;
        // arcade rail magnet: coming down onto a rail that runs the way you're going pulls you onto it, even at speed
        let mag = 0.16;
        if (L.kind !== "coping" && v.y < 0 && c.t > 0.02 && c.t < 0.95) { const lx = L.b[0] - L.a[0], lz = L.b[2] - L.a[2], ll = Math.hypot(lx, lz) || 1, hv = Math.hypot(v.x, v.z) || 1; if (Math.abs((lx * v.x + lz * v.z) / (ll * hv)) > 0.82) mag = 0.75; }
        if (dh < rad && dy > -0.15 && dy < mag && p.y >= c.y - 0.12) { this.visOff.set(nx - c.x, ny - c.y, nz - c.z); this.startGrind(L, c.t); return; }
      }
    }
    const hn = hAt(nx, nz);
    if (ny <= hn) {
      const hit = sweep(p.x, p.y, p.z, nx, ny, nz);
      if (hit.wall) { this.wallHit(nx, nz); p.y = Math.max(ny, hAt(p.x, p.z) + 0.001); return; }
      p.set(hit.x, hAt(hit.x, hit.z), hit.z); this.land();
      return;
    }
    p.set(nx, ny, nz);
  }
  land() {
    const p = this.p, v = this.v, n = normalAt(p.x, p.z, this.n);
    const vn = v.dot(n); _t.copy(v).addScaledVector(n, -vn); const vts = _t.length();
    if (this.flip && !this.npc) { this.bail("Landed mid-flip"); return; }
    if (this.flip) { this.flip = null; this.flipVis.rx = this.flipVis.ry = 0; }
    if (vn < -14 && !this.npc) { this.bail("Too big a drop"); return; }
    const fh = dirOf(this.yaw, _v3); const t = _a.copy(fh).addScaledVector(n, -n.dot(fh));
    if (t.length() < 0.3) {
      const down = _n2.copy(GRAV).addScaledVector(n, -n.dot(GRAV)).normalize();
      const nh = n.x * fh.x + n.z * fh.z; t.copy(down).multiplyScalar(nh >= 0 ? 1 : -1);
    }
    t.normalize();
    if (vts > 1.0) {
      const c = t.dot(_t) / vts;
      if (n.y > 0.6 && Math.abs(c) < 0.5 && !this.npc) { this.bail("Landed sideways"); return; }
      t.copy(_t).multiplyScalar((c >= 0 ? 1 : -1) / vts);
    }
    this.f.copy(t); v.copy(_t).multiplyScalar(1 - Math.min(this.npc ? 0.22 : SPEEDS[speedMode].landLoss, -vn * 0.012));
    this.state = "ground"; this.grab = 0;
    const popped = this.popped; this.popped = false;
    this.events("land", { popped, vn, air: this.airT, spin: this.spin, airOut: this.airOut, from: this.airFrom, height: this.peakY - this.takeoff.y, takeoff: this.takeoff.clone(), fakie: v.dot(this.f) < -0.2 });
  }
  startGrind(L, t) {
    const a = L.a, b = L.b, dir = new T.Vector3(b[0] - a[0], b[1] - a[1], b[2] - a[2]); const len = dir.length(); dir.multiplyScalar(1 / len);
    const fh = dirOf(this.yaw, _v3); const par = Math.abs(fh.x * dir.x + fh.z * dir.z) > 0.6;
    if (this.flip && !this.npc) { this.bail("Landed mid-flip"); return; }
    let u = this.v.dot(dir);
    if (L.kind !== "coping" && Math.abs(u) < 1.2) u = Math.sign(u || 1) * 1.2;
    const style = L.kind === "coping" ? (par ? "50-50" : "Rock 'n' Roll") : par ? (this.lastInp && this.lastInp.push ? "Nosegrind" : this.lastInp && this.lastInp.brake ? "5-0" : "50-50") : "Boardslide";
    this.grind = { L, dir, len, s: t * len, u, style, time: 0, par };
    if (par) this.yaw = heading(dir.x * Math.sign(u || 1), dir.z * Math.sign(u || 1)); else this.yaw = heading(dir.x, dir.z) + Math.PI / 2;
    this.state = "grind"; this.bal = (Math.random() - 0.5) * 0.3;
    this.pending.forEach((x) => 0);
    this.events("grind", { L, style, airOut: this.airOut, spin: this.spin, air: this.airT, height: this.peakY - this.takeoff.y });
  }
  stepGrind(dt, inp) {
    const g = this.grind, L = g.L; g.time += dt;
    g.u += -G * g.dir.y * dt; g.u -= Math.sign(g.u) * Math.min(Math.abs(g.u), 0.45 * dt);
    g.s += g.u * dt;
    this.bal += (this.bal * 1.1 + (Math.random() - 0.5) * 2.2) * dt + (inp.steer || 0) * 2.4 * dt;
    if (this.npc) this.bal *= 0.5;
    const a = L.a; this.p.set(a[0] + g.dir.x * g.s, a[1] + g.dir.y * g.s + 0.01, a[2] + g.dir.z * g.s);
    this.v.copy(g.dir).multiplyScalar(g.u);
    if (Math.abs(this.bal) > 1) { if (L.kind === "coping") { this.dropIn(); } else { this.bail("Lost balance"); } return; }
    const off = g.s < 0 || g.s > g.len;
    const stalled = Math.abs(g.u) < 0.35 && g.time > 0.6;
    if (off || stalled) {
      if (L.inx !== undefined) this.dropIn();
      else { this.v.y += 0.6; const side = Math.sign(this.bal || 1); this.v.x += -g.dir.z * side * 0.4; this.v.z += g.dir.x * side * 0.4; this.endGrind(); this.goAir(false); }
    }
  }
  dropIn() {
    const L = this.grind.L; this.v.x += L.inx * 1.3; this.v.z += L.inz * 1.3; this.v.y = 0.2;
    this.p.x += L.inx * 0.08; this.p.z += L.inz * 0.08;
    this.endGrind(); this.goAir(false); this.yaw = heading(L.inx, L.inz);
  }
  startFlip(kind) {
    if (this.state !== "air" || this.flip) return;
    const F = { kick: ["Kickflip", Math.PI * 2, 0, 0.42], heel: ["Heelflip", -Math.PI * 2, 0, 0.42], shove: ["Pop Shove-it", 0, Math.PI, 0.38] }[kind];
    this.flip = { name: F[0], rx: F[1], ry: F[2], dur: F[3], t: 0 };
  }
}
function closestOn(L, x, y, z) {
  const a = L.a, b = L.b, abx = b[0] - a[0], aby = b[1] - a[1], abz = b[2] - a[2];
  const t = clamp(((x - a[0]) * abx + (y - a[1]) * aby + (z - a[2]) * abz) / (abx * abx + aby * aby + abz * abz), 0, 1);
  return { x: a[0] + abx * t, y: a[1] + aby * t, z: a[2] + abz * t, t };
}
function sweep(x0, y0, z0, x1, y1, z1) { // first point where the path meets the surface; wall = a jump in height
  const f = (t) => lerp(y0, y1, t) - hAt(lerp(x0, x1, t), lerp(z0, z1, t));
  let lo = 0, hi = 1; if (f(0) < 0) return { x: x0, z: z0, wall: f(0) < -0.08 };
  for (let i = 0; i < 22; i++) { const m = (lo + hi) / 2; if (f(m) > 0) lo = m; else hi = m; }
  return { x: lerp(x0, x1, lo), z: lerp(z0, z1, lo), wall: f(hi) < -0.08 };
}

/* =====================================================================
   3. RENDERER, SKY, SEA, BEACH
   ===================================================================== */
const canvas = $("c");
const renderer = new T.WebGLRenderer({ canvas, antialias: true, powerPreference: "high-performance" });
const PR = { max: Math.min(window.devicePixelRatio || 1, 1.5), cur: 0, acc: 0, n: 0 }; PR.cur = PR.max; renderer.setPixelRatio(PR.cur);
renderer.outputEncoding = T.sRGBEncoding; renderer.toneMapping = T.ACESFilmicToneMapping; renderer.toneMappingExposure = 0.8;
renderer.shadowMap.enabled = true; renderer.shadowMap.type = T.PCFSoftShadowMap;
const scene = new T.Scene(); scene.fog = new T.FogExp2(0x0b1024, 0.0065);
const camera = new T.PerspectiveCamera(62, 1, 0.1, 2500);
function resize() { const w = innerWidth, h = innerHeight; renderer.setSize(w, h, false); camera.aspect = w / h; camera.updateProjectionMatrix(); }
addEventListener("resize", resize); resize();

const FONT = '"Glowfin Lexend", system-ui, sans-serif';
// In the Lobby this page sits in a frame; GF_SKATE_HOST is the Lobby page (the gate back, chat, emotes, your saved skating)
const host = () => { try { return (window.parent !== window && window.parent.GF_SKATE_HOST) || {}; } catch (e) { return {}; } };
const IN_LOBBY = !!host().ready; if (IN_LOBBY) document.body.classList.add("lobby");
const TEXLIST = [];
function canvasTex(w, h, draw, rep) { const c = document.createElement("canvas"); c.width = w; c.height = h; const g = c.getContext("2d"); draw(g, w, h); const t = new T.CanvasTexture(c); t.encoding = T.sRGBEncoding; t.anisotropy = 8; if (rep) { t.wrapS = t.wrapT = T.RepeatWrapping; } TEXLIST.push({ c, g, draw, t }); return t; }
function redrawTextures() { TEXLIST.forEach((o) => { o.g.clearRect(0, 0, o.c.width, o.c.height); o.g.save(); o.draw(o.g, o.c.width, o.c.height); o.g.restore(); o.t.needsUpdate = true; }); if (typeof drawBoard === "function") drawBoard(); }
function rnd(seed) { let s = seed >>> 0; return () => { s = (s * 1664525 + 1013904223) >>> 0; return s / 4294967296; }; }

// sky dome
{ const geo = new T.SphereGeometry(1800, 32, 16), col = [], pos = geo.attributes.position;
  for (let i = 0; i < pos.count; i++) { const y = pos.getY(i) / 1800, c = new T.Color().lerpColors(new T.Color(0x1a2450), new T.Color(0x04060f), clamp(y * 1.6, 0, 1)); col.push(c.r, c.g, c.b); }
  geo.setAttribute("color", new T.Float32BufferAttribute(col, 3));
  scene.add(new T.Mesh(geo, new T.MeshBasicMaterial({ vertexColors: true, side: T.BackSide, fog: false }))); }
{ const r = rnd(7), pts = []; for (let i = 0; i < 1600; i++) { const th = r() * Math.PI * 2, ph = Math.acos(1 - r() * 0.95); pts.push(Math.sin(ph) * Math.cos(th) * 1500, Math.cos(ph) * 1500, Math.sin(ph) * Math.sin(th) * 1500); }
  const g = new T.BufferGeometry(); g.setAttribute("position", new T.Float32BufferAttribute(pts, 3));
  scene.add(new T.Points(g, new T.PointsMaterial({ color: 0xdfe8ff, size: 2.2, sizeAttenuation: false, fog: false }))); }
// moon over the sea
const MOONPOS = new T.Vector3(-260, 260, 900);
{ const t = canvasTex(256, 256, (g) => { const gr = g.createRadialGradient(128, 128, 30, 128, 128, 128); gr.addColorStop(0, "rgba(255,250,235,1)"); gr.addColorStop(0.36, "rgba(255,248,230,1)"); gr.addColorStop(0.42, "rgba(200,215,255,.35)"); gr.addColorStop(1, "rgba(120,150,255,0)"); g.fillStyle = gr; g.fillRect(0, 0, 256, 256);
  g.fillStyle = "rgba(200,190,170,.35)"; [[105, 110, 12], [150, 140, 9], [120, 155, 7], [140, 100, 6]].forEach(([x, y, r]) => { g.beginPath(); g.arc(x, y, r, 0, 7); g.fill(); }); });
  const s = new T.Sprite(new T.SpriteMaterial({ map: t, fog: false, depthWrite: false })); s.position.copy(MOONPOS); s.scale.set(190, 190, 1); scene.add(s); }
scene.add(new T.HemisphereLight(0x6c82c8, 0x2a2418, 0.42));
const moon = new T.DirectionalLight(0xb9c8ff, 0.55); moon.position.set(-30, 60, 90); moon.target.position.set(0, 0, 0);
moon.castShadow = true; moon.shadow.mapSize.set(2048, 2048); Object.assign(moon.shadow.camera, { left: -60, right: 60, top: 45, bottom: -45, near: 10, far: 220 }); moon.shadow.bias = -0.0004; moon.shadow.normalBias = 0.02;
scene.add(moon, moon.target);
// sand + sea
const sandTex = canvasTex(256, 256, (g, w, h) => { g.fillStyle = "#b9a37a"; g.fillRect(0, 0, w, h); const r = rnd(3); for (let i = 0; i < 5000; i++) { g.fillStyle = `rgba(${r() < 0.5 ? "255,240,210" : "90,70,40"},${0.05 + r() * 0.1})`; g.fillRect(r() * w, r() * h, 1.5, 1.5); } }, true);

{ const sh = new T.Shape(); sh.moveTo(-370, -50); sh.lineTo(330, -50); sh.lineTo(330, 110); sh.lineTo(-370, 110); sh.lineTo(-370, -50);
  const hole = new T.Path(); hole.moveTo(PAD.x0, -PAD.z1); hole.lineTo(PAD.x1, -PAD.z1); hole.lineTo(PAD.x1, -PAD.z0); hole.lineTo(PAD.x0, -PAD.z0); hole.lineTo(PAD.x0, -PAD.z1); sh.holes.push(hole);
  const g = new T.ShapeGeometry(sh); g.rotateX(-Math.PI / 2); const uv = g.attributes.uv; for (let i = 0; i < uv.count; i++) uv.setXY(i, uv.getX(i) / 12, uv.getY(i) / 12);
  const sand = new T.Mesh(g, new T.MeshStandardMaterial({ map: sandTex, roughness: 1, polygonOffset: true, polygonOffsetFactor: 3, polygonOffsetUnits: 6 })); sand.position.y = -0.06; sand.receiveShadow = true; scene.add(sand); }
const seaMat = new T.MeshStandardMaterial({ color: 0x0b2a52, roughness: 0.22, metalness: 0.35 });
seaMat.onBeforeCompile = (sh) => { sh.uniforms.uT = { value: 0 }; seaMat.userData.sh = sh;
  sh.vertexShader = "uniform float uT;\n" + sh.vertexShader.replace("#include <begin_vertex>", "vec3 transformed = position; float w1 = sin(position.x*0.08+uT*0.9)*0.25 + sin(position.y*0.11-uT*1.3)*0.18; transformed.z += w1;")
    .replace("#include <beginnormal_vertex>", "vec3 objectNormal = normalize(vec3(-cos(position.x*0.08+uT*0.9)*0.02, cos(position.y*0.11-uT*1.3)*0.0198, 1.0));"); };
const sea = new T.Mesh(new T.PlaneGeometry(2400, 1200, 160, 80), seaMat); sea.rotation.x = -Math.PI / 2; sea.position.set(0, -0.7, 650); scene.add(sea);
{ // wet sand edge + foam line
  const foam = new T.Mesh(new T.PlaneGeometry(700, 1.2), new T.MeshBasicMaterial({ color: 0xcfe6ff, transparent: true, opacity: 0.35 })); foam.rotation.x = -Math.PI / 2; foam.position.set(-20, -0.5, 50.6); scene.add(foam); window._foam = foam;
  const wet = new T.Mesh(new T.PlaneGeometry(700, 12), new T.MeshStandardMaterial({ color: 0x6b5a40, roughness: 0.4 })); wet.rotation.x = -Math.PI / 2; wet.position.set(-20, -0.02, 45); scene.add(wet);
  const ramp = new T.Mesh(new T.PlaneGeometry(700, 12), new T.MeshStandardMaterial({ color: 0x4e4231, roughness: 0.4 })); ramp.rotation.x = -Math.PI / 2 + 0.05; ramp.position.set(-20, -0.35, 55.5); scene.add(ramp); }
// moon glitter on water
{ const t = canvasTex(64, 512, (g, w, h) => { const gr = g.createLinearGradient(0, 0, 0, h); gr.addColorStop(0, "rgba(255,245,220,0)"); gr.addColorStop(0.5, "rgba(255,245,220,.55)"); gr.addColorStop(1, "rgba(255,245,220,0)"); g.fillStyle = gr; for (let y = 0; y < h; y += 3) { const ww = (Math.random() * 0.8 + 0.2) * w; g.globalAlpha = Math.random(); g.fillRect((w - ww) / 2, y, ww, 2); } });
  const m = new T.Mesh(new T.PlaneGeometry(40, 700), new T.MeshBasicMaterial({ map: t, transparent: true, blending: T.AdditiveBlending, depthWrite: false, opacity: 0.6 })); m.rotation.x = -Math.PI / 2; m.position.set(-90, -0.45, 420); m.rotation.z = 0.28; scene.add(m); }

/* =====================================================================
   4. MATERIALS + MURALS
   ===================================================================== */
const concreteTex = canvasTex(1024, 1024, (g, w, h) => { // one 4 m square of poured concrete
  g.fillStyle = "#9aa1a8"; g.fillRect(0, 0, w, h); const r = rnd(11);
  for (let i = 0; i < 18; i++) { const x = r() * w, y = r() * h, rr = 80 + r() * 220, gr = g.createRadialGradient(x, y, 0, x, y, rr), d = r() < 0.5; gr.addColorStop(0, d ? "rgba(60,64,72,.10)" : "rgba(255,255,255,.07)"); gr.addColorStop(1, "rgba(0,0,0,0)"); g.fillStyle = gr; g.fillRect(x - rr, y - rr, rr * 2, rr * 2); }
  for (let i = 0; i < 46000; i++) { const s = r(); g.fillStyle = s < 0.45 ? `rgba(255,255,255,${0.04 + r() * 0.08})` : s < 0.9 ? `rgba(40,45,55,${0.04 + r() * 0.1})` : `rgba(${150 + r() * 60 | 0},${130 + r() * 40 | 0},${100 + r() * 30 | 0},.25)`; const z = 1 + r() * 2.2; g.fillRect(r() * w, r() * h, z, z); }
  g.lineWidth = 1.2; for (let i = 0; i < 26; i++) { g.strokeStyle = `rgba(${r() < 0.5 ? "255,255,255" : "30,34,40"},.05)`; const x = r() * w, y = r() * h, rr = 30 + r() * 90; g.beginPath(); g.arc(x, y, rr, r() * 6, r() * 6 + 2.4); g.stroke(); } // trowel swirls
  g.strokeStyle = "rgba(20,20,24,.16)"; g.lineWidth = 1; for (let i = 0; i < 4; i++) { g.beginPath(); let x = r() * w, y = r() * h; g.moveTo(x, y); for (let k = 0; k < 9; k++) { x += 10 + r() * 22; y += (r() - 0.5) * 22; g.lineTo(x, y); } g.stroke(); } // hairline cracks
  g.fillStyle = "rgba(28,30,36,.5)"; g.fillRect(0, 0, w, 4); g.fillRect(0, 0, 4, h); g.fillStyle = "rgba(255,255,255,.18)"; g.fillRect(0, 5, w, 2); g.fillRect(5, 0, 2, h); // saw-cut joint
}, true);
const ramTex = concreteTex.clone(); ramTex.needsUpdate = true; ramTex.repeat.set(0.4, 0.4);
const matConc = new T.MeshStandardMaterial({ map: concreteTex, roughness: 0.78, color: 0x8d949c, polygonOffset: true, polygonOffsetFactor: 2, polygonOffsetUnits: 4 });
const matConc2 = new T.MeshStandardMaterial({ map: ramTex, roughness: 0.6, color: 0x8c939c, side: T.DoubleSide }); // ramps are smooth trowelled, a little shinier
const matSteel = new T.MeshStandardMaterial({ color: 0xcfd6de, metalness: 0.9, roughness: 0.28 });
const matDark = new T.MeshStandardMaterial({ color: 0x2a2f3a, roughness: 0.7 });
const matWood = new T.MeshStandardMaterial({ color: 0x7a5636, roughness: 0.8 });
const matPly = new T.MeshStandardMaterial({ color: 0xb98d5a, roughness: 0.7, side: T.DoubleSide });
const matRed = new T.MeshStandardMaterial({ color: 0xe0503e, roughness: 0.6, metalness: 0.2 });
const matYel = new T.MeshStandardMaterial({ color: 0xffd84a, roughness: 0.5, metalness: 0.2 });
function strip(w, h, text, cols, ink) { // a wall painting drawn at the wall's own shape
  const W = 1024, H = Math.max(48, Math.round(W * h / w));
  return canvasTex(W, H, (g) => { const gr = g.createLinearGradient(0, 0, W, 0); gr.addColorStop(0, cols[0]); gr.addColorStop(1, cols[1]); g.fillStyle = gr; g.fillRect(0, 0, W, H);
    g.strokeStyle = "rgba(255,255,255,.16)"; g.lineWidth = Math.max(2, H * 0.05); for (let k = 0; k < 3; k++) { g.beginPath(); for (let x = 0; x <= W; x += 8) { const y = H * (0.25 + k * 0.25) + Math.sin(x / (W / 9) + k) * H * 0.07; x ? g.lineTo(x, y) : g.moveTo(x, y); } g.stroke(); }
    let fs = H * 0.72; g.font = `800 ${fs}px ${FONT}`; const tw = g.measureText(text).width; if (tw > W * 0.86) { fs *= W * 0.86 / tw; g.font = `800 ${fs}px ${FONT}`; }
    g.fillStyle = ink; g.textAlign = "center"; g.textBaseline = "middle"; g.fillText(text, W / 2, H * 0.54); });
}
function mural(kind) {
  return canvasTex(1024, 384, (g, w, h) => {
    if (kind === 0) { // big wave at sunset
      const gr = g.createLinearGradient(0, 0, 0, h); gr.addColorStop(0, "#ff7a6b"); gr.addColorStop(0.5, "#ffb36b"); gr.addColorStop(1, "#ffd84a"); g.fillStyle = gr; g.fillRect(0, 0, w, h);
      g.fillStyle = "#fff4c8"; g.beginPath(); g.arc(760, 150, 80, 0, 7); g.fill();
      g.fillStyle = "#1b4f8a"; g.beginPath(); g.moveTo(0, h); g.bezierCurveTo(100, 160, 330, 30, 520, 120); g.bezierCurveTo(600, 160, 560, 240, 470, 230); g.bezierCurveTo(430, 225, 440, 180, 480, 185); g.bezierCurveTo(420, 120, 250, 220, 330, h); g.fill();
      g.fillStyle = "#3fe0e8"; g.beginPath(); g.moveTo(0, h); g.bezierCurveTo(150, 260, 300, 240, 420, h); g.fill();
      g.fillStyle = "#0B0D1A"; g.font = `800 110px ${FONT}`; g.textAlign = "right"; g.fillText("LOW TIDE", w - 40, h - 50);
    } else if (kind === 1) { // glowing fin
      g.fillStyle = "#101a3a"; g.fillRect(0, 0, w, h);
      for (let i = 0; i < 40; i++) { g.strokeStyle = `rgba(63,224,232,${0.05 + Math.random() * 0.12})`; g.lineWidth = 2 + Math.random() * 3; g.beginPath(); g.arc(Math.random() * w, Math.random() * h, 10 + Math.random() * 40, 0, 7); g.stroke(); }
      const gr = g.createLinearGradient(200, 300, 380, 40); gr.addColorStop(0, "#2b6cff"); gr.addColorStop(1, "#3fe0e8"); g.fillStyle = gr;
      g.beginPath(); g.moveTo(140, 320); g.bezierCurveTo(220, 260, 300, 120, 330, 40); g.bezierCurveTo(360, 160, 420, 260, 470, 320); g.closePath(); g.fill();
      g.shadowColor = "#3fe0e8"; g.shadowBlur = 30; g.fillStyle = "#eafcff"; g.font = `800 120px ${FONT}`; g.textAlign = "left"; g.fillText("GLOWFIN", 470, 250); g.shadowBlur = 0;
      g.fillStyle = "#ffd84a"; g.font = `600 34px ${FONT}`; g.fillText("skate at your own risk", 480, 310);
    } else { // kelp + bubbles
      g.fillStyle = "#0f3a3a"; g.fillRect(0, 0, w, h);
      for (let k = 0; k < 9; k++) { g.strokeStyle = ["#2fa36b", "#6ff0a0", "#1d7a52"][k % 3]; g.lineWidth = 18; g.beginPath(); const x = 40 + k * 115; g.moveTo(x, h); g.bezierCurveTo(x - 50, 250, x + 50, 150, x - 10, 40); g.stroke(); }
      for (let i = 0; i < 50; i++) { g.strokeStyle = "rgba(220,255,250,.6)"; g.lineWidth = 3; g.beginPath(); g.arc(Math.random() * w, Math.random() * h, 4 + Math.random() * 16, 0, 7); g.stroke(); }
      g.fillStyle = "#ffd84a"; g.font = `800 96px ${FONT}`; g.textAlign = "center"; g.fillText("SKATE OR SWIM", w / 2, h / 2 + 36);
    }
  });
}

/* =====================================================================
   5. BUILD THE PARK MESHES
   ===================================================================== */
const park = new T.Group(); scene.add(park);
const add = (m, cast = true, recv = true) => { m.castShadow = cast; m.receiveShadow = recv; park.add(m); return m; };
// pad with a hole for the bowl
{ const sh = new T.Shape(); sh.moveTo(PAD.x0, -PAD.z0); sh.lineTo(PAD.x1, -PAD.z0); sh.lineTo(PAD.x1, -PAD.z1); sh.lineTo(PAD.x0, -PAD.z1); sh.lineTo(PAD.x0, -PAD.z0);
  const hole = new T.Path(), N = 180; for (let i = N; i >= 0; i--) { const t = i / N * Math.PI * 2, r = BOWL.r(t); const x = BOWL.cx + Math.cos(t) * r, z = BOWL.cz + Math.sin(t) * r; if (i === N) hole.moveTo(x, -z); else hole.lineTo(x, -z); }
  sh.holes.push(hole);
  const g = new T.ShapeGeometry(sh, 4); g.rotateX(-Math.PI / 2);
  const uv = g.attributes.uv; for (let i = 0; i < uv.count; i++) uv.setXY(i, uv.getX(i) / 4, uv.getY(i) / 4);
  add(new T.Mesh(g, matConc), false, true);
  // one big picture over the whole pad: what years of skating leave behind
  const PW = PAD.x1 - PAD.x0, PD = PAD.z1 - PAD.z0, CW = 3072, CH = Math.round(CW * PD / PW), K = CW / PW;
  const X = (x) => (x - PAD.x0) * K, Z = (z) => (z - PAD.z0) * K;
  const grime = canvasTex(CW, CH, (c) => { const r = rnd(41);
    const blob = (x, y, rr, col) => { const gr = c.createRadialGradient(x, y, 0, x, y, rr); gr.addColorStop(0, col); gr.addColorStop(1, "rgba(0,0,0,0)"); c.fillStyle = gr; c.fillRect(x - rr, y - rr, rr * 2, rr * 2); };
    for (let i = 0; i < 70; i++) blob(r() * CW, r() * CH, 60 + r() * 260, r() < 0.65 ? `rgba(30,34,42,${0.08 + r() * 0.1})` : `rgba(255,250,240,${0.05 + r() * 0.05})`); // weathering
    for (let i = 0; i < 14; i++) blob(r() * CW, r() * CH, 14 + r() * 30, "rgba(15,15,18,.35)"); // oil and soda stains
    // wax and black rubbing along every ledge, rail and box edge
    BOXES.forEach((b) => { if (b.name === "railing") return; c.strokeStyle = "rgba(20,20,26,.32)"; c.lineWidth = 0.35 * K; c.strokeRect(X(b.x0) - 0.1 * K, Z(b.z0) - 0.1 * K, (b.x1 - b.x0 + 0.2) * K, (b.z1 - b.z0 + 0.2) * K); });
    LINES.forEach((L) => { if (L.kind === "coping") return; const a = L.a, b = L.b; c.strokeStyle = "rgba(15,15,20,.28)"; c.lineWidth = 0.55 * K; c.beginPath(); c.moveTo(X(a.x !== undefined ? a.x : a[0]), Z(a.z !== undefined ? a.z : a[2])); c.lineTo(X(b.x !== undefined ? b.x : b[0]), Z(b.z !== undefined ? b.z : b[2])); c.stroke(); });
    // skid marks and powerslides
    c.lineCap = "round"; for (let i = 0; i < 60; i++) { const x = r() * CW, y = r() * CH, a = r() * 6.3, l = (0.8 + r() * 2.6) * K; c.strokeStyle = `rgba(10,10,12,${0.12 + r() * 0.2})`; c.lineWidth = (0.04 + r() * 0.05) * K; c.beginPath(); c.moveTo(x, y); c.quadraticCurveTo(x + Math.cos(a) * l * 0.5 + (r() - 0.5) * K, y + Math.sin(a) * l * 0.5 + (r() - 0.5) * K, x + Math.cos(a) * l, y + Math.sin(a) * l); c.stroke(); }
    // the park's painted logo in the open middle, worn by wheels
    c.save(); c.translate(X(-4), Z(8.5)); c.rotate(-0.08); c.globalAlpha = 0.55; c.strokeStyle = "#3fe0e8"; c.lineWidth = 0.22 * K; c.beginPath(); c.arc(0, 0, 2.6 * K, 0, 7); c.stroke();
      c.fillStyle = "#ffd84a"; c.font = `800 ${1.15 * K}px ${FONT}`; c.textAlign = "center"; c.textBaseline = "middle"; c.fillText("LOW TIDE", 0, -0.3 * K); c.fillStyle = "#f4f1e8"; c.font = `700 ${0.6 * K}px ${FONT}`; c.fillText("SKATE PARK", 0, 0.85 * K);
      c.globalCompositeOperation = "destination-out"; for (let i = 0; i < 900; i++) { c.fillStyle = `rgba(0,0,0,${0.2 + r() * 0.5})`; c.fillRect((r() - 0.5) * 6 * K, (r() - 0.5) * 6 * K, 2 + r() * 10, 2 + r() * 10); } c.restore();
    // stickers and chalk tags near the benches and boxes
    const TAG = ["SK8", "LT", "GLOW", "RIP", "TIDE", "SHRED"]; for (let i = 0; i < 16; i++) { c.save(); c.translate(r() * CW, r() * CH); c.rotate((r() - 0.5) * 1.2); c.globalAlpha = 0.35 + r() * 0.3; c.fillStyle = ["#ff7a6b", "#3fe0e8", "#ffd84a", "#f4f1e8", "#b68cff"][i % 5]; c.font = `800 ${(0.35 + r() * 0.4) * K}px ${FONT}`; c.fillText(TAG[i % TAG.length], 0, 0); c.restore(); }
  });
  const g2 = g.clone(), uv2 = g2.attributes.uv, P2 = g2.attributes.position; for (let i = 0; i < uv2.count; i++) uv2.setXY(i, (P2.getX(i) - PAD.x0) / PW, (PAD.z1 - P2.getZ(i)) / PD);
  const gm = add(new T.Mesh(g2, new T.MeshStandardMaterial({ map: grime, transparent: true, roughness: 0.7, depthWrite: false, polygonOffset: true, polygonOffsetFactor: -1, polygonOffsetUnits: -2 })), false, true); gm.position.y = 0.003; gm.renderOrder = 1;
  // curb around the pad
  const curbM = new T.MeshStandardMaterial({ color: 0x8b9198, roughness: 0.9 });
  [[PAD.x0, PAD.z0, PAD.x1, PAD.z0], [PAD.x0, PAD.z1, PAD.x1, PAD.z1], [PAD.x1, PAD.z0, PAD.x1, PAD.z1]].forEach(([x0, z0, x1, z1]) => { const m = add(new T.Mesh(new T.BoxGeometry(Math.abs(x1 - x0) + 0.3, 0.08, Math.abs(z1 - z0) + 0.3), curbM)); m.position.set((x0 + x1) / 2, -0.02, (z0 + z1) / 2); });
}
// bowl
{ const TH = 192, K = 26, pos = [], col = [], idx = [], uvs = [];
  // pool tiles along the top, plaster below (one tile column, repeated around)
  const poolTex = canvasTex(64, 1024, (g, w, h) => { g.fillStyle = "#86a9b8"; g.fillRect(0, 0, w, h); const r = rnd(21); for (let i = 0; i < 900; i++) { g.fillStyle = `rgba(${r() < 0.5 ? "255,255,255" : "30,60,80"},${0.05 + r() * 0.08})`; g.fillRect(r() * w, 150 + r() * (h - 150), 1.5, 1.5); }
    const tile = 64; for (let row = 0; row < 2; row++) { const y = row * tile; const gr = g.createLinearGradient(0, y, 0, y + tile); gr.addColorStop(0, row ? "#1b5a88" : "#2470a6"); gr.addColorStop(1, row ? "#164c74" : "#1d6496"); g.fillStyle = gr; g.fillRect(0, y, w, tile); g.fillStyle = "rgba(230,240,250,.85)"; g.fillRect(0, y, w, 3); g.fillRect(0, y, 3, tile); }
    g.fillStyle = "#13375a"; g.fillRect(0, 2 * tile, w, 12); });
  poolTex.wrapS = T.RepeatWrapping; poolTex.wrapT = T.ClampToEdgeWrapping;
  const ring = []; for (let k = 0; k <= K; k++) { const u = BOWL.Tt * Math.sin(Math.PI / 2 * k / K); ring.push({ d: BOWL.Tt - u, y: -BOWL.D + BOWL.R - Math.sqrt(Math.max(0, BOWL.R ** 2 - u * u)) }); }
  let acc = 0; for (let k = K; k >= 0; k--) { if (k < K) acc += Math.hypot(ring[k].d - ring[k + 1].d, ring[k].y - ring[k + 1].y); ring[k].s = acc; }
  const TV = 4.0, TILES = 210;
  for (let k = 0; k <= K; k++) for (let i = 0; i <= TH; i++) { const t = i / TH * Math.PI * 2, rho = BOWL.r(t) - ring[k].d; pos.push(BOWL.cx + Math.cos(t) * rho, ring[k].y, BOWL.cz + Math.sin(t) * rho); uvs.push(i / TH * TILES, 1 - ring[k].s / TV); }
  for (let k = 0; k < K; k++) for (let i = 0; i < TH; i++) { const a = k * (TH + 1) + i, b = a + TH + 1; idx.push(a, b, a + 1, b, b + 1, a + 1); }
  // floor: a fan, with its own centre point per slice so the texture lines up
  for (let i = 0; i < TH; i++) { const c0 = pos.length / 3; pos.push(BOWL.cx, -BOWL.D, BOWL.cz); uvs.push((i + 0.5) / TH * TILES, 0); idx.push(c0, i, i + 1); }
  const g = new T.BufferGeometry(); g.setAttribute("position", new T.Float32BufferAttribute(pos, 3)); g.setAttribute("uv", new T.Float32BufferAttribute(uvs, 2)); g.setIndex(idx); g.computeVertexNormals();
  add(new T.Mesh(g, new T.MeshStandardMaterial({ map: poolTex, roughness: 0.5, side: T.DoubleSide })), false, true);
  // pool coping stones
  const pts = []; for (let i = 0; i < 160; i++) { const t = i / 160 * Math.PI * 2, r = BOWL.r(t) + 0.05; pts.push(new T.Vector3(BOWL.cx + Math.cos(t) * r, 0.02, BOWL.cz + Math.sin(t) * r)); }
  add(new T.Mesh(new T.TubeGeometry(new T.CatmullRomCurve3(pts, true), 320, 0.075, 8, true), new T.MeshStandardMaterial({ color: 0xe6dfcf, roughness: 0.6 })));
  // drain + depth text
  const drain = add(new T.Mesh(new T.CircleGeometry(0.35, 24), new T.MeshStandardMaterial({ color: 0x1a1d24, metalness: 0.6, roughness: 0.4 }))); drain.rotation.x = -Math.PI / 2; drain.position.set(BOWL.cx - 2, -BOWL.D + 0.01, BOWL.cz);
  const dt = canvasTex(512, 128, (gg, w, h) => { gg.fillStyle = "#13375a"; gg.font = `800 70px ${FONT}`; gg.textAlign = "center"; gg.fillText("DEEP END 2.3 M", w / 2, 92); });
  const dm = add(new T.Mesh(new T.PlaneGeometry(4.2, 1.05), new T.MeshStandardMaterial({ map: dt, transparent: true, roughness: 0.6 })), false, true); dm.rotation.x = -Math.PI / 2; dm.rotation.z = Math.PI / 2; dm.position.set(BOWL.cx - 7.6, -BOWL.D + 0.02, BOWL.cz);
}
// quarter pipes
function buildQP(o, mat, side, muralTex) {
  const prof = [], N = 34; for (let i = 0; i <= N; i++) { const u = o.Tt * Math.sin(Math.PI / 2 * i / N); prof.push([u, o.R - Math.sqrt(Math.max(0, o.R * o.R - u * u))]); } prof.push([o.Tt + o.deck, o.H]);
  const W = (u, w, y) => { const a = o.lipA - o.Tt + u; return o.alongZ ? [w, y, a * o.az] : [a * o.ax, y, w]; };
  const pos = [], uv = [], idx = [];
  prof.forEach(([u, y], i) => { const s = i ? Math.hypot(u - prof[i - 1][0], y - prof[i - 1][1]) : 0; uv.acc = (uv.acc || 0) + s; [o.w0, o.w1].forEach((w) => { pos.push(...W(u, w, y)); uv.push(w / 4, uv.acc / 4); }); });
  for (let i = 0; i < prof.length - 1; i++) { const a = i * 2; idx.push(a, a + 2, a + 1, a + 1, a + 2, a + 3); }
  const g = new T.BufferGeometry(); g.setAttribute("position", new T.Float32BufferAttribute(pos, 3)); g.setAttribute("uv", new T.Float32BufferAttribute(uv, 2)); g.setIndex(idx); g.computeVertexNormals();
  // make the normals face up
  const nrm = g.attributes.normal; let flip = 0; for (let i = 0; i < nrm.count; i++) flip += nrm.getY(i); if (flip < 0) { const ix = g.index.array; for (let i = 0; i < ix.length; i += 3) { const t = ix[i]; ix[i] = ix[i + 1]; ix[i + 1] = t; } g.computeVertexNormals(); }
  add(new T.Mesh(g, mat), true, true);
  // side walls
  [o.w0, o.w1].forEach((w) => { const sp = [], si = []; const U = o.Tt + o.deck; sp.push(...W(U, w, 0)); prof.forEach(([u, y]) => sp.push(...W(u, w, y))); sp.push(...W(0, w, 0));
    for (let i = 1; i < prof.length + 1; i++) si.push(0, i, i + 1);
    const sg = new T.BufferGeometry(); sg.setAttribute("position", new T.Float32BufferAttribute(sp, 3)); sg.setIndex(si); sg.computeVertexNormals();
    const suv = []; for (let i = 0; i < sp.length; i += 3) suv.push((o.alongZ ? sp[i + 2] : sp[i]) / 4, sp[i + 1] / 4); sg.setAttribute("uv", new T.Float32BufferAttribute(suv, 2));
    add(new T.Mesh(sg, side), true, true); });
  // back wall
  { const U = o.Tt + o.deck, a = W(U, o.w0, 0), b = W(U, o.w1, o.H); const len = Math.abs(o.w1 - o.w0);
    const m = add(new T.Mesh(new T.PlaneGeometry(len, o.H), side)); m.position.set((a[0] + b[0]) / 2, o.H / 2, (a[2] + b[2]) / 2); m.rotation.y = o.alongZ ? 0 : Math.PI / 2; }
  // coping
  const ca = W(o.Tt, o.w0, o.H), cb = W(o.Tt, o.w1, o.H); const len = Math.abs(o.w1 - o.w0);
  const cp = add(new T.Mesh(new T.CylinderGeometry(0.055, 0.055, len, 10), matSteel)); cp.position.set((ca[0] + cb[0]) / 2, o.H - 0.02, (ca[2] + cb[2]) / 2); cp.rotation.z = o.alongZ ? Math.PI / 2 : 0; if (!o.alongZ) cp.rotation.x = Math.PI / 2;
  // deck railing at the back
  const rail = add(new T.Mesh(new T.BoxGeometry(o.alongZ ? len : 0.06, 0.06, o.alongZ ? 0.06 : len), matSteel)); const rb = W(o.Tt + o.deck - 0.1, (o.w0 + o.w1) / 2, o.H + 1.0); rail.position.set(...rb);
  for (let w = o.w0 + 0.1; w <= o.w1; w += 3) { const pp = add(new T.Mesh(new T.CylinderGeometry(0.035, 0.035, 1.0, 6), matSteel)); const q = W(o.Tt + o.deck - 0.1, w, o.H + 0.5); pp.position.set(...q); }
  return o;
}
buildQP(SWELL, matConc2, matConc2); buildQP(EASTQP, matConc2, matConc2);
const plyTop = new T.MeshStandardMaterial({ color: 0x5f5448, roughness: 0.55, side: T.DoubleSide });
buildQP(RIP_N, plyTop, matPly); buildQP(RIP_S, plyTop, matPly);
// boxes, banks, stairs
function boxMesh(o, mat) { const m = add(new T.Mesh(new T.BoxGeometry(o.x1 - o.x0, o.h, o.z1 - o.z0), mat)); m.position.set((o.x0 + o.x1) / 2, o.h / 2, (o.z0 + o.z1) / 2); return m; }
BOXES.forEach((o) => { if (o.name !== "railing") boxMesh(o, matConc2); });
BANKS.forEach((b) => { const g = new T.BoxGeometry(b.x1 - b.x0, 1, b.z1 - b.z0), p = g.attributes.position; const cx = (b.x0 + b.x1) / 2, cz = (b.z0 + b.z1) / 2;
  for (let i = 0; i < p.count; i++) { const x = p.getX(i) + cx, z = p.getZ(i) + cz; p.setY(i, p.getY(i) > 0 ? Math.max(0.001, bankH(b, clamp(x, b.x0, b.x1), clamp(z, b.z0, b.z1))) : 0); }
  g.computeVertexNormals(); const m = add(new T.Mesh(g, matConc2)); m.position.set(cx, 0, cz); });
// steel edges on ledges + rails
LINES.forEach((L) => {
  if (L.kind === "coping") return;
  const a = new T.Vector3(...L.a), b = new T.Vector3(...L.b), len = a.distanceTo(b), mid = a.clone().add(b).multiplyScalar(0.5);
  if (L.kind === "ledge") { const m = add(new T.Mesh(new T.BoxGeometry(0.07, 0.07, len), matSteel)); m.position.copy(mid).y -= 0.03; m.lookAt(b.x, b.y - 0.03, b.z); }
  else { const m = add(new T.Mesh(new T.CylinderGeometry(0.04, 0.04, len, 10), L.name === "handrail" ? matYel : matRed)); m.position.copy(mid); m.quaternion.setFromUnitVectors(UP, b.clone().sub(a).normalize());
    [a, b].forEach((e) => { const pg = hAt(e.x, e.z), ph = e.y - pg; const post = add(new T.Mesh(new T.CylinderGeometry(0.035, 0.035, ph, 8), L.name === "handrail" ? matYel : matRed)); post.position.set(e.x, pg + ph / 2, e.z); }); }
});
// murals on visible faces
{ const placeMural = (tex, w, h, x, y, z, ry) => { const m = add(new T.Mesh(new T.PlaneGeometry(w, h), new T.MeshStandardMaterial({ map: tex, roughness: 0.75 })), false, true); m.position.set(x, y, z); m.rotation.y = ry; return m; };
  const M0 = mural(0), M1 = mural(1), M2 = mural(2);
  placeMural(strip(8, 1.1, "GLOWFIN", ["#101a3a", "#2b6cff"], "#3fe0e8"), 8, 1.1, 17.97, 0.6, 12.25, -Math.PI / 2); // platform west face
  placeMural(M0, 2.9, 1.09, 32.03, 0.6, 12.25, Math.PI / 2); // platform east face
  placeMural(strip(7.8, 0.5, "SKATE OR SWIM", ["#0f3a3a", "#1d7a52"], "#ffd84a"), 7.8, 0.5, 8, 0.27, -0.98, 0); // funbox south face
  placeMural(strip(7.8, 0.5, "LOW TIDE", ["#ff7a6b", "#ffb36b"], "#0B0D1A"), 7.8, 0.5, 8, 0.27, -5.02, Math.PI); // funbox north face
  placeMural(strip(19.6, 1.8, "THE RIPPLE", ["#1b4f8a", "#3fe0e8"], "#fff4c8"), 19.6, 1.8, -26, 0.95, 6.18, Math.PI); // ripple back wall, seen from the bowl
}

/* =====================================================================
   6. DRESSING: lights, arch, shack, bleachers, scoreboard, palms, boardwalk end
   ===================================================================== */
const glowTex = canvasTex(128, 128, (g) => { const gr = g.createRadialGradient(64, 64, 0, 64, 64, 64); gr.addColorStop(0, "rgba(255,255,255,1)"); gr.addColorStop(0.25, "rgba(255,240,210,.5)"); gr.addColorStop(1, "rgba(255,230,200,0)"); g.fillStyle = gr; g.fillRect(0, 0, 128, 128); });
const halo = (x, y, z, s, color) => { const sp = new T.Sprite(new T.SpriteMaterial({ map: glowTex, color, transparent: true, blending: T.AdditiveBlending, depthWrite: false })); sp.position.set(x, y, z); sp.scale.set(s, s, 1); scene.add(sp); return sp; };
const FLOODS = [[-39.5, -19.6], [-39.5, 18.8], [-6, 19.2], [17, 19.2], [41.5, -19.6], [41.5, 19.2], [10, -19.9]];
FLOODS.forEach(([x, z], i) => {
  const pole = add(new T.Mesh(new T.CylinderGeometry(0.12, 0.18, 11, 10), matDark)); pole.position.set(x, 5.5, z);
  const head = add(new T.Mesh(new T.BoxGeometry(1.4, 0.4, 0.5), matDark)); head.position.set(x, 11, z); head.lookAt(0, 0, 0);
  const lens = new T.Mesh(new T.PlaneGeometry(1.2, 0.3), new T.MeshBasicMaterial({ color: 0xfff3d6 })); lens.position.set(0, 0, 0.26); head.add(lens);
  halo(x, 11, z, 5, 0xfff0d0);
  const s = new T.SpotLight(0xffe2bd, 1.25, 60, 0.75, 0.7, 1.3); s.position.set(x, 11, z); s.target.position.set(x * 0.45, 0, z * 0.35); scene.add(s, s.target);
});
// string lights between floods along the sea side
{ const bulbs = []; const pairs = [[-39.5, 18.8, -6, 19.2], [-6, 19.2, 17, 19.2], [17, 19.2, 41.5, 19.2]];
  pairs.forEach(([x0, z0, x1, z1]) => { for (let i = 1; i < 18; i++) { const t = i / 18, y = 7.5 - Math.sin(t * Math.PI) * 1.6; bulbs.push([lerp(x0, x1, t), y, lerp(z0, z1, t)]); }
    const pts = []; for (let i = 0; i <= 20; i++) { const t = i / 20; pts.push(new T.Vector3(lerp(x0, x1, t), 7.5 - Math.sin(t * Math.PI) * 1.6, lerp(z0, z1, t))); }
    scene.add(new T.Line(new T.BufferGeometry().setFromPoints(pts), new T.LineBasicMaterial({ color: 0x222222 }))); });
  const cols = [0xffd84a, 0x3fe0e8, 0xff7a6b, 0x6ff0a0];
  const im = new T.InstancedMesh(new T.SphereGeometry(0.09, 8, 6), new T.MeshBasicMaterial(), bulbs.length); const m4 = new T.Matrix4();
  bulbs.forEach((b, i) => { m4.makeTranslation(...b); im.setMatrixAt(i, m4); im.setColorAt(i, new T.Color(cols[i % 4])); if (i % 2 === 0) halo(b[0], b[1], b[2], 0.9, cols[i % 4]); }); scene.add(im); }
// entrance arch with neon sign (west side, facing the boardwalk path)
const NEON = [];
{ const ax = -40.2, az = 4.2; [[az - 2.4], [az + 2.4]].forEach(([z]) => { const p = add(new T.Mesh(new T.BoxGeometry(0.4, 5, 0.4), matDark)); p.position.set(ax, 2.5, z); });
  const beam = add(new T.Mesh(new T.BoxGeometry(0.5, 1.3, 5.6), matDark)); beam.position.set(ax, 5.2, az);
  const t = canvasTex(1024, 256, (g, w, h) => { g.fillStyle = "#0B0D1A"; g.fillRect(0, 0, w, h); g.shadowColor = "#3fe0e8"; g.shadowBlur = 28; g.strokeStyle = "#3fe0e8"; g.lineWidth = 7; g.font = `800 120px ${FONT}`; g.textAlign = "center"; g.strokeText("LOW TIDE", w / 2 - 80, 150); g.fillStyle = "#eafcff"; g.fillText("LOW TIDE", w / 2 - 80, 150);
    g.shadowColor = "#ff7a6b"; g.fillStyle = "#ffd0c8"; g.font = `700 52px ${FONT}`; g.fillText("SKATE PARK", w / 2 - 80, 218);
    g.shadowColor = "#ffd84a"; g.fillStyle = "#ffd84a"; g.beginPath(); g.moveTo(840, 200); g.bezierCurveTo(870, 160, 900, 90, 910, 40); g.bezierCurveTo(930, 110, 960, 170, 990, 200); g.closePath(); g.fill(); });
  const sign = new T.Mesh(new T.PlaneGeometry(5.2, 1.3), new T.MeshBasicMaterial({ map: t })); sign.position.set(ax - 0.27, 5.2, az); sign.rotation.y = -Math.PI / 2; park.add(sign); NEON.push(sign);
  const s2 = sign.clone(); s2.position.x = ax + 0.27; s2.rotation.y = Math.PI / 2; park.add(s2);
  halo(ax - 0.8, 5.2, az, 7, 0x3fe0e8).material.opacity = 0.35;
  const pl = new T.PointLight(0x3fe0e8, 1.2, 14, 2); pl.position.set(ax - 1, 5, az); scene.add(pl); }
// Board Shack (where you grab a board in the real Lobby)
{ const sx = -47, sz = 10; const body = add(new T.Mesh(new T.BoxGeometry(5, 3, 3.4), new T.MeshStandardMaterial({ color: 0x2a6f9e, roughness: 0.7 }))); body.position.set(sx, 1.5, sz);
  const roof = add(new T.Mesh(new T.BoxGeometry(5.8, 0.25, 4.4), matWood)); roof.position.set(sx + 0.2, 3.15, sz); roof.rotation.z = -0.06;
  const counter = add(new T.Mesh(new T.BoxGeometry(0.4, 1.1, 2.8), matWood)); counter.position.set(sx + 2.7, 0.55, sz);
  const t = canvasTex(512, 128, (g, w, h) => { g.fillStyle = "#ffd84a"; g.fillRect(0, 0, w, h); g.fillStyle = "#0B0D1A"; g.font = `800 64px ${FONT}`; g.textAlign = "center"; g.fillText("BOARD SHACK", w / 2, 86); });
  const sg = new T.Mesh(new T.PlaneGeometry(4, 1), new T.MeshStandardMaterial({ map: t, emissive: 0x332200, roughness: 0.6 })); sg.position.set(sx + 2.52, 2.55, sz); sg.rotation.y = Math.PI / 2; park.add(sg);
  // rack of decks
  const deckCols = [0xff7a6b, 0x3fe0e8, 0xffd84a, 0x6ff0a0, 0xb68cff, 0xffffff];
  deckCols.forEach((c, i) => { const d = add(new T.Mesh(new T.BoxGeometry(0.05, 0.8, 0.21), new T.MeshStandardMaterial({ color: c, roughness: 0.5 }))); d.position.set(sx + 2.55, 1.5, sz - 1.25 + i * 0.5); d.rotation.x = 0.08; });
  const pl = new T.PointLight(0xffd9a0, 1.0, 10, 2); pl.position.set(sx + 3.5, 2.8, sz); scene.add(pl); halo(sx + 2.8, 2.9, sz, 2.2, 0xffd9a0); }
// bleachers on the sand side with a few people
const PEOPLE = [];
// every person is a Boardwalk Toy Blocks person (Ben's rule 2026-12-05), same code as the Boardwalk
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

{ const bx = -2, bz = 21.2; for (let r = 0; r < 3; r++) { const m = add(new T.Mesh(new T.BoxGeometry(14, 0.12, 0.6), matWood)); m.position.set(bx, 0.45 + r * 0.45, bz + r * 0.7); const s = add(new T.Mesh(new T.BoxGeometry(14, 0.45 + r * 0.45, 0.08), matDark)); s.position.set(bx, (0.45 + r * 0.45) / 2, bz + r * 0.7 + 0.3); }
  const cols = [0xff7a6b, 0x3fe0e8, 0xffd84a, 0x6ff0a0, 0xb68cff];
  [[-6, 0], [-4.8, 0], [-1, 1], [2.5, 0], [4.6, 2], [0.4, 2]].forEach(([dx, r], i) => { const p = friend(new T.Color(cols[i % 5]).getStyle(), 1); poseSit(p); p.traverse((m) => { if (m.isMesh) m.castShadow = true; }); p.position.set(bx + dx, 0.45 + r * 0.45 + 0.06 - 0.605, bz + r * 0.7 + 0.12); p.rotation.y = Math.PI; scene.add(p); PEOPLE.push({ g: p, ph: i * 1.3 }); }); }
// scoreboard on the Swell deck
const SCORE = { c: document.createElement("canvas"), tex: null, rows: [["Sam", 12450], ["Mia", 8120], ["Leo", 5980], ["Usher", 2210]] };
SCORE.c.width = 1024; SCORE.c.height = 512;
function drawBoard() { const g = SCORE.c.getContext("2d"), w = 1024, h = 512; g.fillStyle = "#0B0D1A"; g.fillRect(0, 0, w, h); g.strokeStyle = "#3fe0e8"; g.lineWidth = 8; g.strokeRect(8, 8, w - 16, h - 16);
  g.fillStyle = "#3fe0e8"; g.font = `800 64px ${FONT}`; g.textAlign = "left"; g.fillText("TONIGHT'S BEST COMBOS", 44, 96);
  const rows = SCORE.rows.slice().sort((a, b) => b[1] - a[1]).slice(0, 5);
  rows.forEach(([n, s], i) => { const y = 180 + i * 64; g.fillStyle = n === "You" ? "#ffd84a" : "#eceefb"; g.font = `700 50px ${FONT}`; g.fillText(`${i + 1}. ${n}`, 60, y); g.textAlign = "right"; g.fillText(s.toLocaleString(), w - 60, y); g.textAlign = "left"; });
  if (SCORE.tex) SCORE.tex.needsUpdate = true; }
{ drawBoard(); SCORE.tex = new T.CanvasTexture(SCORE.c); SCORE.tex.encoding = T.sRGBEncoding;
  const m = new T.Mesh(new T.PlaneGeometry(7, 3.5), new T.MeshBasicMaterial({ map: SCORE.tex })); m.position.set(10, 6.6, -18.6); park.add(m);
  [[7, -18.7], [13, -18.7]].forEach(([x, z]) => { const p = add(new T.Mesh(new T.BoxGeometry(0.25, 3.6, 0.25), matDark)); p.position.set(x, 4.8, z - 0.1); });
  const back = add(new T.Mesh(new T.BoxGeometry(7.3, 3.8, 0.2), matDark)); back.position.set(10, 6.6, -18.75); }
// palms, tiki bar, boardwalk end, path, road, jungle
function palm(x, z, h, lean) { const g = new T.Group(); const tm = new T.MeshStandardMaterial({ color: 0x6b5236, roughness: 0.9 }); const lm = new T.MeshStandardMaterial({ color: 0x2f7a4a, roughness: 0.8, side: T.DoubleSide });
  let px = 0, py = 0; for (let i = 0; i < 7; i++) { const s = new T.Mesh(new T.CylinderGeometry(0.17 - i * 0.012, 0.2 - i * 0.012, h / 7, 7), tm); px += lean * 0.12 * i / 7; py += h / 7; s.position.set(px, py - h / 14, 0); s.rotation.z = -lean * 0.12; g.add(s); }
  for (let i = 0; i < 8; i++) { const lf = new T.Mesh(new T.PlaneGeometry(3.2, 0.7, 4, 1), lm); const pa = lf.geometry.attributes.position; for (let k = 0; k < pa.count; k++) pa.setZ(k, -Math.pow(Math.abs(pa.getX(k)) / 1.6, 2) * 0.9); lf.geometry.computeVertexNormals(); lf.geometry.translate(1.6, 0, 0); lf.rotation.y = i / 8 * Math.PI * 2; lf.rotation.z = -0.35; lf.position.set(px, py, 0); g.add(lf); }
  g.position.set(x, 0, z); g.traverse((o) => { if (o.isMesh) o.castShadow = true; }); scene.add(g); return g; }
[[-44, -14, 7, 1], [-43, 22, 8, -1], [44, 22, 7.5, 1], [24, 23.5, 6.5, -1], [-20, 24, 7, 1], [46, 4, 8, 1]].forEach(([x, z, h, l]) => palm(x, z, h, l));
{ // tiki bar (map 215,-18 → local -43,-6)
  const tx = -50, tz = -6; const bar = add(new T.Mesh(new T.BoxGeometry(4, 1.1, 1.2), matWood)); bar.position.set(tx, 0.55, tz);
  const roof = add(new T.Mesh(new T.ConeGeometry(3.6, 1.6, 8), new T.MeshStandardMaterial({ color: 0xc9a36b, roughness: 1 }))); roof.position.set(tx, 3.4, tz);
  [[-1.8, -1.2], [1.8, -1.2], [-1.8, 1.2], [1.8, 1.2]].forEach(([dx, dz]) => { const p = add(new T.Mesh(new T.CylinderGeometry(0.1, 0.1, 2.8, 6), matWood)); p.position.set(tx + dx, 1.4, tz + dz); });
  const pl = new T.PointLight(0xffa860, 1.0, 10, 2); pl.position.set(tx, 2.4, tz); scene.add(pl); halo(tx, 2.4, tz, 3, 0xffa860); }
{ // boardwalk end (to the west) + path
  const bw = add(new T.Mesh(new T.BoxGeometry(80, 0.4, 13), new T.MeshStandardMaterial({ color: 0x7a5636, roughness: 0.85 }))); bw.position.set(-121, 0.0, 19);
  for (let x = -158; x <= -82; x += 8) { const p = add(new T.Mesh(new T.CylinderGeometry(0.08, 0.1, 4, 8), matDark)); p.position.set(x, 2.2, 25.2); halo(x, 4.3, 25.2, 2.6, 0xffd9a0); const b = new T.Mesh(new T.SphereGeometry(0.2, 10, 8), new T.MeshBasicMaterial({ color: 0xfff0d0 })); b.position.set(x, 4.3, 25.2); scene.add(b); }
  const path = new T.Mesh(new T.PlaneGeometry(40, 3.6), new T.MeshStandardMaterial({ color: 0x8d8576, roughness: 0.9 })); path.rotation.x = -Math.PI / 2; path.position.set(-60.5, -0.03, 4.2 + 0); path.rotation.z = -0.24; path.receiveShadow = true; scene.add(path);
  for (let x = -76; x <= -60; x += 8) { const p = add(new T.Mesh(new T.CylinderGeometry(0.06, 0.08, 3, 8), matDark)); const z = 4.2 + (x + 60.5) * 0.245 - 2.4; p.position.set(x, 1.5, z); halo(x, 3.1, z, 2.2, 0xffd9a0); }
  // road + buildings north
  const road = new T.Mesh(new T.PlaneGeometry(400, 8), new T.MeshStandardMaterial({ color: 0x2b2e36, roughness: 0.95 })); road.rotation.x = -Math.PI / 2; road.position.set(-20, -0.04, -25); road.receiveShadow = true; scene.add(road);
  // jungle gate + trees east
  [[42, -28.5], [42, -21.5]].forEach(([x, z]) => { const t = add(new T.Mesh(new T.CylinderGeometry(0.6, 0.7, 9, 8), matWood)); t.position.set(x + 4, 4.5, z); halo(x + 4, 9.4, z, 4, 0xff9a40); });
  const r = rnd(5); const trees = new T.InstancedMesh(new T.IcosahedronGeometry(1, 1), new T.MeshStandardMaterial({ color: 0x2c6e4c, roughness: 0.9 }), 160); const m4 = new T.Matrix4();
  for (let i = 0; i < 160; i++) { const s = 2.5 + r() * 3; m4.compose(new T.Vector3(50 + r() * 60, s * 1.2 + 1 + r() * 4, -30 + r() * 60), new T.Quaternion(), new T.Vector3(s, s, s)); trees.setMatrixAt(i, m4); trees.setColorAt(i, new T.Color().setHSL(0.36 + r() * 0.08, 0.45, 0.22 + r() * 0.12)); }
  scene.add(trees);
}
/* ---------- 6b. FENCE round the park + the plaza (Ben 2026-12-16: "add boundaries to the park") ---------- */
const BGANIM = [];
const linkTex = canvasTex(128, 128, (g, w, h) => { g.strokeStyle = "rgba(205,214,222,1)"; g.lineWidth = 4; g.lineCap = "round";
  for (let i = -w; i <= w * 2; i += 64) { g.beginPath(); g.moveTo(i, 0); g.lineTo(i + h, h); g.stroke(); g.beginPath(); g.moveTo(i + h, 0); g.lineTo(i, h); g.stroke(); } }, true);
const matLink = new T.MeshStandardMaterial({ map: linkTex, alphaTest: 0.45, side: T.DoubleSide, color: 0xaeb6bf, metalness: 0.55, roughness: 0.45 });
const matPost = new T.MeshStandardMaterial({ color: 0x8a939c, metalness: 0.6, roughness: 0.4 });
const matCurbW = new T.MeshStandardMaterial({ color: 0x8f959b, roughness: 0.9 });
function fence(x0, z0, x1, z1, opts) {
  const o = opts || {}, len = Math.hypot(x1 - x0, z1 - z0), ang = Math.atan2(z1 - z0, x1 - x0), mx = (x0 + x1) / 2, mz = (z0 + z1) / 2, H = o.h || 2.6;
  const base = add(new T.Mesh(new T.BoxGeometry(len + 0.28, 0.45, 0.28), matCurbW)); base.position.set(mx, 0.2, mz); base.rotation.y = -ang;
  const pg = new T.PlaneGeometry(len, H - 0.45); const uv = pg.attributes.uv; for (let i = 0; i < uv.count; i++) uv.setXY(i, uv.getX(i) * len / 1.1, uv.getY(i) * (H - 0.45) / 1.1);
  const link = add(new T.Mesh(pg, matLink), false, false); link.position.set(mx, 0.45 + (H - 0.45) / 2, mz); link.rotation.y = -ang;
  const n = Math.max(1, Math.round(len / 3));
  for (let i = 0; i <= n; i++) { const t = i / n, p = add(new T.Mesh(new T.CylinderGeometry(0.05, 0.05, H, 8), matPost)); p.position.set(lerp(x0, x1, t), H / 2, lerp(z0, z1, t)); }
  const rail = add(new T.Mesh(new T.CylinderGeometry(0.035, 0.035, len, 6), matPost)); rail.position.set(mx, H, mz); rail.rotation.set(0, -ang, Math.PI / 2);
}
[[-38.2, -19.2, 40.2, -19.2], [-38.2, 18.2, 40.2, 18.2], [40.2, -19.2, 40.2, 18.2], [-38.2, -19.2, -38.2, -3.2], [-38.2, 12.2, -38.2, 18.2],
 [-40.2, -3.2, -40.2, 1.65], [-40.2, 6.75, -40.2, 12.2], [-56.2, -3.2, -38.2, -3.2], [-56.2, 12.2, -38.2, 12.2],
 [-56.2, -3.2, -56.2, 2.45], [-56.2, 5.95, -56.2, 12.2], [-61.2, 2.45, -56.2, 2.45], [-61.2, 5.95, -56.2, 5.95]].forEach((s) => fence(...s));
// banners zip-tied to the fence (they face into the park)
function banner(text, sub, bg, fg, x, z, ry, w) {
  const t = canvasTex(1024, 256, (g, cw, ch) => { g.fillStyle = bg; g.fillRect(0, 0, cw, ch); g.fillStyle = fg; g.textAlign = "center"; g.font = `800 ${sub ? 96 : 120}px ${FONT}`; g.fillText(text, cw / 2, sub ? 128 : 168);
    if (sub) { g.font = `600 48px ${FONT}`; g.globalAlpha = 0.85; g.fillText(sub, cw / 2, 204); g.globalAlpha = 1; }
    g.fillStyle = "rgba(255,255,255,.9)"; [[24, 24], [cw - 24, 24], [24, ch - 24], [cw - 24, ch - 24]].forEach(([a, b]) => { g.beginPath(); g.arc(a, b, 9, 0, 7); g.fill(); }); });
  const m = new T.Mesh(new T.PlaneGeometry(w || 6, (w || 6) / 4), new T.MeshStandardMaterial({ map: t, roughness: 0.8, side: T.DoubleSide })); m.position.set(x, 1.6, z); m.rotation.y = ry; scene.add(m); }
banner("LOW TIDE SKATE PARK", "OPEN TILL LATE · FREE FOR EVERYONE", "#0B0D1A", "#3fe0e8", -24, 18.05, Math.PI, 7);
banner("SKATE AT YOUR OWN RISK", "HELMETS ENCOURAGED · BE KIND TO GROMS", "#ffd84a", "#0B0D1A", 8, 18.05, Math.PI);
banner("BOARD SHACK", "FREE BOARDS · WAX · SNACKS", "#ff7a6b", "#0B0D1A", 30, -19.05, 0);
banner("LOW TIDE", "SUMMER JAM · EVERY FRIDAY", "#3fe0e8", "#0B0D1A", -28, -19.05, 0, 5);
banner("NO BIKES ON THE RAMPS", "", "#f4f1e8", "#c8402c", 40.05, -15, -Math.PI / 2, 5.4);
// plaza paving (pavers) + the gate path
{ const pv = canvasTex(256, 256, (g, w, h) => { g.fillStyle = "#6f6a62"; g.fillRect(0, 0, w, h); const r = rnd(11);
    for (let y = 0; y < 8; y++) for (let x = 0; x < 4; x++) { const off = (y % 2) * 32; const c = 98 + r() * 26 | 0; g.fillStyle = `rgb(${c},${c - 6},${c - 14})`; g.fillRect(x * 64 + off + 2, y * 32 + 2, 60, 28); g.fillRect(x * 64 + off - 256 + 2, y * 32 + 2, 60, 28); }
    for (let i = 0; i < 900; i++) { g.fillStyle = `rgba(0,0,0,${r() * 0.12})`; g.fillRect(r() * w, r() * h, 2, 2); } }, true);
  const mat = new T.MeshStandardMaterial({ map: pv, roughness: 0.85, polygonOffset: true, polygonOffsetFactor: -1, polygonOffsetUnits: -2 });
  [[PLAZA.x0, PAD.x0, PLAZA.z0, PLAZA.z1], [EXIT.x0 - 1, PLAZA.x0, EXIT.z0 - 0.2, EXIT.z1 + 0.2]].forEach(([x0, x1, z0, z1]) => {
    const g = new T.PlaneGeometry(x1 - x0, z1 - z0); g.rotateX(-Math.PI / 2); const uv = g.attributes.uv; for (let i = 0; i < uv.count; i++) uv.setXY(i, uv.getX(i) * (x1 - x0) / 2.4, uv.getY(i) * (z1 - z0) / 2.4);
    const m = new T.Mesh(g, mat); m.position.set((x0 + x1) / 2, 0.001, (z0 + z1) / 2); m.receiveShadow = true; scene.add(m); }); }
// gate back to the Boardwalk (an arch over the path, west end of the plaza)
{ const gx = -56.2, gz = 4.2; [gz - 1.75, gz + 1.75].forEach((z) => { const p = add(new T.Mesh(new T.BoxGeometry(0.3, 3.4, 0.3), matDark)); p.position.set(gx, 1.7, z); });
  const beam = add(new T.Mesh(new T.BoxGeometry(0.35, 0.7, 4.0), matDark)); beam.position.set(gx, 3.5, gz);
  const t = canvasTex(512, 128, (g, w, h) => { g.fillStyle = "#0B0D1A"; g.fillRect(0, 0, w, h); g.shadowColor = "#ffd84a"; g.shadowBlur = 18; g.fillStyle = "#ffd84a"; g.font = `800 60px ${FONT}`; g.textAlign = "center"; g.fillText("◀  BOARDWALK", w / 2, 86); });
  const s = new T.Mesh(new T.PlaneGeometry(3.6, 0.9), new T.MeshBasicMaterial({ map: t })); s.position.set(gx + 0.19, 3.5, gz); s.rotation.y = Math.PI / 2; scene.add(s); NEON.push(s);
  halo(gx + 0.6, 3.5, gz, 4, 0xffd84a).material.opacity = 0.3; }
// plaza furniture: benches, bike rack, drinks machine, bins, water fountain
{ const bench = (x, z, ry) => { const g = new T.Group(); for (let i = 0; i < 3; i++) { const s = new T.Mesh(new T.BoxGeometry(2.2, 0.05, 0.12), matWood); s.position.set(0, 0.46, -0.14 + i * 0.14); g.add(s); }
    for (let i = 0; i < 2; i++) { const s = new T.Mesh(new T.BoxGeometry(2.2, 0.12, 0.04), matWood); s.position.set(0, 0.66 + i * 0.16, 0.24); s.rotation.x = -0.15; g.add(s); }
    [-0.9, 0.9].forEach((x) => { const l = new T.Mesh(new T.BoxGeometry(0.08, 0.46, 0.5), matDark); l.position.set(x, 0.23, 0); g.add(l); });
    g.position.set(x, 0, z); g.rotation.y = ry; g.updateMatrixWorld(true); g.children.slice().forEach((c) => { c.applyMatrix4(g.matrixWorld); add(c); }); };
  bench(-52, -2.3, Math.PI); bench(-45, -2.3, Math.PI); bench(-41.4, 10, -Math.PI / 2);
  for (let i = 0; i < 5; i++) { const r = add(new T.Mesh(new T.TorusGeometry(0.38, 0.03, 6, 14, Math.PI), matPost)); r.position.set(-55.4, 0, -1.2 + i * 0.6); r.rotation.y = Math.PI / 2; }
  const vt = canvasTex(256, 512, (g, w, h) => { const gr = g.createLinearGradient(0, 0, 0, h); gr.addColorStop(0, "#3fe0e8"); gr.addColorStop(1, "#1a6fa0"); g.fillStyle = gr; g.fillRect(0, 0, w, h);
    g.fillStyle = "#0B0D1A"; g.font = `800 64px ${FONT}`; g.textAlign = "center"; g.fillText("TIDE", w / 2, 90); g.fillText("POP", w / 2, 160);
    const cols = ["#ff7a6b", "#ffd84a", "#6ff0a0", "#b68cff"]; for (let r = 0; r < 4; r++) for (let c = 0; c < 3; c++) { g.fillStyle = cols[(r + c) % 4]; g.fillRect(30 + c * 70, 200 + r * 62, 50, 44); } g.fillStyle = "#0B0D1A"; g.fillRect(40, 460, 176, 30); });
  const vm = new T.Mesh(new T.BoxGeometry(1.0, 2.0, 0.8), [matDark, matDark, matDark, matDark, new T.MeshStandardMaterial({ map: vt, emissive: 0xffffff, emissiveMap: vt, emissiveIntensity: 0.55, roughness: 0.4 }), matDark]);
  vm.position.set(-54.9, 1.0, 10.6); vm.rotation.y = Math.PI / 2; vm.castShadow = true; scene.add(vm); halo(-54.2, 1.3, 10.6, 2.4, 0x3fe0e8).material.opacity = 0.35;
  const binM = new T.MeshStandardMaterial({ color: 0x2f6f5a, roughness: 0.6 });
  [[-53.5, -2.4], [-39, -2.4], [-55.2, 7.5], [-30, 17.6], [12, 17.6], [36, -18.6]].forEach(([x, z]) => { const b = add(new T.Mesh(new T.CylinderGeometry(0.32, 0.28, 0.95, 12), binM)); b.position.set(x, 0.48, z); const l = add(new T.Mesh(new T.CylinderGeometry(0.35, 0.35, 0.08, 12), matDark)); l.position.set(x, 0.99, z); });
  const ft = add(new T.Mesh(new T.CylinderGeometry(0.22, 0.3, 0.9, 10), matPost)); ft.position.set(-50.5, 0.45, 11.3); const bowlF = add(new T.Mesh(new T.CylinderGeometry(0.32, 0.2, 0.12, 12), matPost)); bowlF.position.set(-50.5, 0.95, 11.3);
  // a few skaters hanging out by the shack (Toy Blocks people)
  [[-42.6, 7.8, -2.2, 0xff7a6b], [-41.6, 8.6, 2.6, 0x3fe0e8], [-52.6, -2.45, 0, 0xffd84a], [-51.4, -2.45, 0, 0x6ff0a0]].forEach(([x, z, ry, c], i) => {
    const p = friend(new T.Color(c).getStyle(), 1, i % 2 ? { acc: "cap" } : {}); if (i >= 2) { poseSit(p); p.position.set(x, 0.46 + 0.06 - 0.605, z); } else p.position.set(x, 0, z);
    p.rotation.y = ry; p.traverse((m) => { if (m.isMesh) m.castShadow = true; }); scene.add(p); PEOPLE.push({ g: p, ph: i * 2.1 + 3, base: ry, amp: 0.25 });
    if (i < 2) { const d = new T.Mesh(new T.BoxGeometry(0.21, 0.8, 0.05), new T.MeshStandardMaterial({ color: [0xb68cff, 0xffd84a][i], roughness: 0.5 })); d.position.set(x + Math.sin(ry) * 0.35 + Math.cos(ry) * 0.3, 0.42, z + Math.cos(ry) * 0.35 - Math.sin(ry) * 0.3); d.rotation.set(-0.12, ry, 0); d.castShadow = true; scene.add(d); } }); }

/* ---------- 6c. THE BEACH between the park and the sea ---------- */
{ // lifeguard tower
  const lx = 22, lz = 33; const legM = new T.MeshStandardMaterial({ color: 0xe8e2d4, roughness: 0.8 });
  [[-1, -1], [1, -1], [-1, 1], [1, 1]].forEach(([dx, dz]) => { const l = new T.Mesh(new T.BoxGeometry(0.16, 2.6, 0.16), legM); l.position.set(lx + dx, 1.3, lz + dz); l.castShadow = true; scene.add(l); });
  const hut = new T.Mesh(new T.BoxGeometry(2.6, 1.9, 2.6), new T.MeshStandardMaterial({ color: 0xc8402c, roughness: 0.7 })); hut.position.set(lx, 3.55, lz); hut.castShadow = true; scene.add(hut);
  const roof = new T.Mesh(new T.ConeGeometry(2.3, 0.9, 4), new T.MeshStandardMaterial({ color: 0xf4f1e8, roughness: 0.7 })); roof.position.set(lx, 4.95, lz); roof.rotation.y = Math.PI / 4; scene.add(roof);
  const ramp = new T.Mesh(new T.BoxGeometry(1, 0.1, 4), legM); ramp.position.set(lx, 1.3, lz - 3.1); ramp.rotation.x = -0.62; scene.add(ramp);
  const wt = canvasTex(256, 64, (g, w, h) => { g.fillStyle = "#f4f1e8"; g.fillRect(0, 0, w, h); g.fillStyle = "#c8402c"; g.font = `800 40px ${FONT}`; g.textAlign = "center"; g.fillText("TOWER 7", w / 2, 46); });
  const s = new T.Mesh(new T.PlaneGeometry(2.2, 0.55), new T.MeshStandardMaterial({ map: wt })); s.position.set(lx, 3.9, lz - 1.31); s.rotation.y = Math.PI; scene.add(s);
  const lamp = new T.Mesh(new T.SphereGeometry(0.14, 8, 6), new T.MeshBasicMaterial({ color: 0xffe0a0 })); lamp.position.set(lx, 4.6, lz - 1.35); scene.add(lamp); halo(lx, 4.6, lz - 1.4, 2.6, 0xffd9a0); }
{ // volleyball net
  const vx = -8, vz = 32; [-4.6, 4.6].forEach((d) => { const p = new T.Mesh(new T.CylinderGeometry(0.06, 0.06, 2.6, 8), matPost); p.position.set(vx + d, 1.3, vz); scene.add(p); });
  const nt = canvasTex(256, 64, (g, w, h) => { g.strokeStyle = "rgba(240,240,240,1)"; g.lineWidth = 2; for (let x = 0; x <= w; x += 10) { g.beginPath(); g.moveTo(x, 0); g.lineTo(x, h); g.stroke(); } for (let y = 0; y <= h; y += 10) { g.beginPath(); g.moveTo(0, y); g.lineTo(w, y); g.stroke(); } g.fillStyle = "#f4f1e8"; g.fillRect(0, 0, w, 7); });
  const net = new T.Mesh(new T.PlaneGeometry(9.2, 1.0), new T.MeshBasicMaterial({ map: nt, transparent: true, alphaTest: 0.3, side: T.DoubleSide })); net.position.set(vx, 2.0, vz); scene.add(net);
  const ball = new T.Mesh(new T.SphereGeometry(0.11, 12, 8), new T.MeshStandardMaterial({ color: 0xf4f1e8, roughness: 0.6 })); ball.position.set(vx + 2, 0.05, vz + 2.4); scene.add(ball); }
{ // bonfire with friends on logs (Toy Blocks people)
  const fx = -30, fz = 34; const stoneM = new T.MeshStandardMaterial({ color: 0x5a5a5e, roughness: 1 });
  for (let i = 0; i < 10; i++) { const a = i / 10 * Math.PI * 2, st = new T.Mesh(new T.DodecahedronGeometry(0.22, 0), stoneM); st.position.set(fx + Math.cos(a) * 0.8, 0.08, fz + Math.sin(a) * 0.8); st.rotation.set(a, a * 2, 0); scene.add(st); }
  for (let i = 0; i < 4; i++) { const w = new T.Mesh(new T.CylinderGeometry(0.07, 0.08, 1.0, 6), matWood); w.position.set(fx, 0.2, fz); w.rotation.set(Math.PI / 2 - 0.5, i * Math.PI / 2, 0); scene.add(w); }
  const fire = new T.Sprite(new T.SpriteMaterial({ map: glowTex, color: 0xff8a3a, transparent: true, blending: T.AdditiveBlending, depthWrite: false })); fire.position.set(fx, 0.7, fz); fire.scale.set(1.6, 2.0, 1); scene.add(fire);
  const fl = new T.PointLight(0xff8a3a, 1.6, 12, 2); fl.position.set(fx, 1.0, fz); scene.add(fl);
  BGANIM.push((t) => { const k = 0.85 + Math.sin(t * 0.013) * 0.08 + Math.sin(t * 0.031) * 0.06 + Math.sin(t * 0.007) * 0.05; fl.intensity = 1.6 * k; fire.scale.set(1.5 * k, 2.0 * k, 1); });
  [[0, 2.0], [Math.PI * 0.75, 2.0], [Math.PI * 1.35, 2.0]].forEach(([a, r], i) => { const lx = fx + Math.cos(a) * r, lz = fz + Math.sin(a) * r;
    const log = new T.Mesh(new T.CylinderGeometry(0.2, 0.22, 1.8, 8), matWood); log.position.set(lx, 0.15, lz); log.rotation.set(0, -a + Math.PI / 2, Math.PI / 2); scene.add(log);
    const p = friend(new T.Color([0xb68cff, 0xff7a6b, 0x3fe0e8][i]).getStyle(), 1); poseSit(p); const ry = Math.atan2(fx - lx, fz - lz); p.position.set(lx, 0.32 + 0.06 - 0.605, lz); p.rotation.y = ry; scene.add(p); PEOPLE.push({ g: p, ph: i * 1.7, base: ry, amp: 0.2 }); }); }
{ // surfboards stuck in the sand, closed umbrellas, dune grass
  [[33, 26, 0xffd84a], [34.2, 26.4, 0x3fe0e8], [35.3, 26.1, 0xff7a6b], [-44, 30, 0x6ff0a0]].forEach(([x, z, c], i) => { const b = new T.Mesh(new T.BoxGeometry(0.5, 2.1, 0.07), new T.MeshStandardMaterial({ color: c, roughness: 0.4 })); b.position.set(x, 0.95, z); b.rotation.set(0.08, i * 0.4, (i - 1) * 0.06); b.castShadow = true; scene.add(b); });
  [[6, 38, 0xff7a6b], [-18, 39, 0x3fe0e8], [40, 38, 0xffd84a]].forEach(([x, z, c]) => { const p = new T.Mesh(new T.CylinderGeometry(0.03, 0.03, 2.4, 6), matPost); p.position.set(x, 1.2, z); scene.add(p); const u = new T.Mesh(new T.ConeGeometry(0.28, 1.5, 8), new T.MeshStandardMaterial({ color: c, roughness: 0.7 })); u.position.set(x, 1.85, z); u.rotation.x = Math.PI; scene.add(u); });
  const r = rnd(21); const grass = new T.InstancedMesh(new T.ConeGeometry(0.06, 0.7, 3), new T.MeshStandardMaterial({ color: 0x7d8a4a, roughness: 1 }), 900); const m4 = new T.Matrix4(), q = new T.Quaternion(), e = new T.Euler(); let n = 0;
  for (let c = 0; c < 60; c++) { const cx = -75 + r() * 130, cz = 21 + r() * 18; if (Math.abs(cx - 22) < 3 && Math.abs(cz - 33) < 4) continue; for (let k = 0; k < 15 && n < 900; k++) { e.set((r() - 0.5) * 0.6, r() * 6, (r() - 0.5) * 0.6); q.setFromEuler(e); const s = 0.6 + r() * 0.8; m4.compose(new T.Vector3(cx + (r() - 0.5) * 1.4, 0.2 * s, cz + (r() - 0.5) * 1.4), q, new T.Vector3(s, s, s)); grass.setMatrixAt(n++, m4); } }
  grass.count = n; scene.add(grass); }

/* ---------- 6d. THE TOWN across the road (north): shops, motel, signs, street lamps, cars, power lines ---------- */
{ const winTex = (seed, lit) => canvasTex(256, 256, (g, w, h) => { const r = rnd(seed); g.fillStyle = "#1e2236"; g.fillRect(0, 0, w, h);
    for (let y = 18; y < h - 10; y += 46) for (let x = 14; x < w - 10; x += 40) { const on = r() < lit; g.fillStyle = on ? ["#ffd99a", "#ffe9c2", "#9fd8ff", "#ffb877"][r() * 4 | 0] : "#141726"; g.fillRect(x, y, 24, 30);
      if (on && r() < 0.4) { g.fillStyle = "rgba(0,0,0,.35)"; g.fillRect(x, y, 24, 12); } g.fillStyle = "rgba(255,255,255,.06)"; g.fillRect(x - 2, y + 30, 28, 3); } }, true);
  const WT = [winTex(31, 0.45), winTex(32, 0.3), winTex(33, 0.6)];
  const SIGNS = [["SURF SHOP", "#3fe0e8"], ["TACO CABANA", "#ffd84a"], ["SEA BREEZE MOTEL", "#ff7a6b"], ["SCOOPS", "#ff9fd0"], ["BAIT & TACKLE", "#6ff0a0"], ["SLICE OF THE SEA", "#ffb877"], ["SPIN CYCLE LAUNDRY", "#9fd8ff"], ["HARBOR VIDEO", "#b68cff"]];
  const signTex = (txt, col) => canvasTex(1024, 192, (g, w, h) => { g.fillStyle = "rgba(0,0,0,0)"; g.clearRect(0, 0, w, h); g.shadowColor = col; g.shadowBlur = 26; g.strokeStyle = col; g.lineWidth = 6; g.font = `800 112px ${FONT}`; g.textAlign = "center"; g.strokeText(txt, w / 2, 136); g.fillStyle = "#fffaf0"; g.shadowBlur = 12; g.fillText(txt, w / 2, 136); });
  const town = new T.Group(); scene.add(town); const r = rnd(41);
  const colors = [0x8a6a8a, 0x6a8aa0, 0x9a7a60, 0x6a9080, 0x8080a8, 0xa86a5a, 0x5a7a9a, 0xb0a070, 0x7aa0a0];
  let x = -150, i = 0;
  while (x < 120) { const w = 12 + r() * 14, h = 5 + r() * (i % 4 === 2 ? 16 : 8), d = 10 + r() * 6, cx = x + w / 2, cz = -36 - d / 2 - r() * 3;
    const tex = WT[i % 3]; const mat = new T.MeshStandardMaterial({ map: tex, color: colors[i % colors.length], roughness: 0.85, emissive: 0xffffff, emissiveMap: tex, emissiveIntensity: 0.25 });
    const b = new T.Mesh(new T.BoxGeometry(w, h, d), mat); b.position.set(cx, h / 2, cz); const uv = b.geometry.attributes.uv; for (let k = 0; k < uv.count; k++) uv.setXY(k, uv.getX(k) * w / 9, uv.getY(k) * h / 9); town.add(b);
    const par = new T.Mesh(new T.BoxGeometry(w + 0.4, 0.5, d + 0.4), matDark); par.position.set(cx, h + 0.25, cz); town.add(par);
    if (r() < 0.7) { const ac = new T.Mesh(new T.BoxGeometry(1.6, 1, 1.2), matPost); ac.position.set(cx - w / 4 + r() * w / 2, h + 1, cz); town.add(ac); }
    if (h < 11) { const aw = new T.Mesh(new T.BoxGeometry(w * 0.8, 0.12, 2.2), new T.MeshStandardMaterial({ color: [0xc8402c, 0x2a6fd6, 0x1f8f6e, 0xffd84a][i % 4], roughness: 0.8 })); aw.position.set(cx, 3.2, cz + d / 2 + 1.0); aw.rotation.x = 0.25; town.add(aw);
      const sh = new T.Mesh(new T.PlaneGeometry(w * 0.7, 2.4), new T.MeshBasicMaterial({ color: [0xffe2b0, 0xbfe6ff, 0xffd0e0][i % 3] })); sh.position.set(cx, 1.4, cz + d / 2 + 0.02); town.add(sh); }
    const S = SIGNS[i % SIGNS.length]; const sg = new T.Mesh(new T.PlaneGeometry(Math.min(w * 0.85, 11), Math.min(w * 0.85, 11) * 0.1875), new T.MeshBasicMaterial({ map: signTex(S[0], S[1]), transparent: true, depthWrite: false, fog: false }));
    sg.position.set(cx, Math.min(h - 0.8, 5.2), cz + d / 2 + 0.06); scene.add(sg); NEON.push(sg); halo(cx, sg.position.y, cz + d / 2 + 1, Math.min(w, 10), new T.Color(S[1]).getHex()).material.opacity = 0.18;
    x += w + 1 + r() * 3; i++; }
  // water tower behind the shops
  { const tx = 64, tz = -66; for (let k = 0; k < 4; k++) { const a = k * Math.PI / 2 + Math.PI / 4, l = new T.Mesh(new T.CylinderGeometry(0.25, 0.3, 18, 6), matDark); l.position.set(tx + Math.cos(a) * 3, 9, tz + Math.sin(a) * 3); town.add(l); }
    const tank = new T.Mesh(new T.CylinderGeometry(5, 5, 6, 20), new T.MeshStandardMaterial({ color: 0x9aa6b4, roughness: 0.6, metalness: 0.3 })); tank.position.set(tx, 21, tz); town.add(tank);
    const cap = new T.Mesh(new T.ConeGeometry(5.3, 2.4, 20), matDark); cap.position.set(tx, 25.2, tz); town.add(cap);
    const wt = canvasTex(1024, 128, (g, w, h) => { g.fillStyle = "#9aa6b4"; g.fillRect(0, 0, w, h); g.fillStyle = "#1a6fa0"; g.font = `800 96px ${FONT}`; g.textAlign = "center"; g.fillText("LOW TIDE BAY", w / 2, 100); });
    const band = new T.Mesh(new T.CylinderGeometry(5.02, 5.02, 1.4, 20, 1, true, -0.9, 1.8), new T.MeshStandardMaterial({ map: wt, roughness: 0.6 })); band.position.set(tx, 21.5, tz); town.add(band);
    const bl = new T.Mesh(new T.SphereGeometry(0.25, 8, 6), new T.MeshBasicMaterial({ color: 0xff3030 })); bl.position.set(tx, 26.6, tz); scene.add(bl); BGANIM.push((t) => { bl.visible = (t % 1600) < 700; }); }
  // sidewalk, kerb, road lines
  const walkM = new T.MeshStandardMaterial({ color: 0x6d6a66, roughness: 0.95 });
  [[-20.3, 1.6], [-30.4, 2.8]].forEach(([z, wd]) => { const s = new T.Mesh(new T.BoxGeometry(400, 0.14, wd), walkM); s.position.set(-20, 0.02, z); s.receiveShadow = true; scene.add(s); });
  const dash = new T.InstancedMesh(new T.PlaneGeometry(3, 0.16), new T.MeshBasicMaterial({ color: 0xd9c46a }), 60); { const m4 = new T.Matrix4(); for (let k = 0; k < 60; k++) { m4.makeRotationX(-Math.PI / 2); m4.setPosition(-210 + k * 7, -0.03, -25); dash.setMatrixAt(k, m4); } } scene.add(dash);
  // street lamps (glow only: cheap) + power poles with sagging wires
  for (let lx = -120; lx <= 110; lx += 18) { const p = new T.Mesh(new T.CylinderGeometry(0.07, 0.1, 6, 8), matDark); p.position.set(lx, 3, -20.2); town.add(p); const arm = new T.Mesh(new T.BoxGeometry(0.08, 0.08, 1.4), matDark); arm.position.set(lx, 6, -20.8); town.add(arm);
    const b = new T.Mesh(new T.SphereGeometry(0.16, 8, 6), new T.MeshBasicMaterial({ color: 0xffe4b0 })); b.position.set(lx, 5.9, -21.4); scene.add(b); halo(lx, 5.9, -21.4, 3.2, 0xffd9a0); }
  const poles = []; for (let px = -140; px <= 120; px += 26) { const p = new T.Mesh(new T.CylinderGeometry(0.13, 0.16, 9, 6), matWood); p.position.set(px, 4.5, -31.6); town.add(p); const cr = new T.Mesh(new T.BoxGeometry(0.12, 0.12, 2.2), matWood); cr.position.set(px, 8.4, -31.6); town.add(cr); poles.push(px); }
  [-0.9, 0, 0.9].forEach((off) => { const pts = []; for (let k = 0; k < poles.length - 1; k++) for (let s = 0; s <= 10; s++) { const t = s / 10; pts.push(new T.Vector3(lerp(poles[k], poles[k + 1], t), 8.45 - Math.sin(t * Math.PI) * 0.7, -31.6 + off)); }
    scene.add(new T.Line(new T.BufferGeometry().setFromPoints(pts), new T.LineBasicMaterial({ color: 0x111318 }))); });
  // parked cars (little toy-block cars, like the Boardwalk)
  const carCols = [0xc8402c, 0x2a6fd6, 0xf4f1e8, 0x1f8f6e, 0xffd84a, 0x6a3a8a, 0x2b3138]; const glass = new T.MeshStandardMaterial({ color: 0x1a2430, roughness: 0.2, metalness: 0.5 }); const tyre = new T.MeshStandardMaterial({ color: 0x111111, roughness: 0.9 });
  for (let k = 0; k < 9; k++) { const cx = -100 + k * 21 + r() * 6, cz = k % 2 ? -22.6 : -27.4, ry = k % 2 ? 0 : Math.PI; const g = new T.Group();
    const body = new T.Mesh(new T.BoxGeometry(4.2, 0.8, 1.8), new T.MeshStandardMaterial({ color: carCols[k % carCols.length], roughness: 0.35, metalness: 0.4 })); body.position.y = 0.65; g.add(body);
    const top = new T.Mesh(new T.BoxGeometry(2.2, 0.7, 1.6), glass); top.position.set(-0.2, 1.4, 0); g.add(top);
    [[-1.3, -0.9], [1.3, -0.9], [-1.3, 0.9], [1.3, 0.9]].forEach(([wx, wz]) => { const w = new T.Mesh(new T.CylinderGeometry(0.36, 0.36, 0.25, 12), tyre); w.rotation.x = Math.PI / 2; w.position.set(wx, 0.36, wz); g.add(w); });
    const tl = new T.Mesh(new T.BoxGeometry(0.05, 0.16, 1.4), new T.MeshBasicMaterial({ color: 0x801818 })); tl.position.set(-2.11, 0.8, 0); g.add(tl);
    g.position.set(cx, 0, cz); g.rotation.y = ry; g.updateMatrixWorld(true); g.children.slice().forEach((c) => { c.applyMatrix4(g.matrixWorld); c.castShadow = true; town.add(c); }); }
  mergeStatic(town);
  // the hills behind town, dotted with house lights
  const hr = rnd(77), hp = [], hc = [];
  for (let layer = 0; layer < 3; layer++) { const R0 = 260 + layer * 120, col = new T.Color([0x1a2238, 0x141a2e, 0x0f1424][layer]);
    const shape = []; for (let k = 0; k <= 90; k++) { const a = Math.PI * (1.05 + k / 90 * 0.9); shape.push([Math.cos(a) * R0, Math.sin(a) * R0, 30 + layer * 25 + Math.sin(k * 0.37 + layer) * 18 + Math.sin(k * 0.11 + layer * 2) * 26 + hr() * 6]); }
    const pos = []; for (let k = 0; k < shape.length - 1; k++) { const [x0, z0, y0] = shape[k], [x1, z1, y1] = shape[k + 1]; pos.push(x0, -1, z0, x1, -1, z1, x1, y1, z1, x0, -1, z0, x1, y1, z1, x0, y0, z0); }
    const g = new T.BufferGeometry(); g.setAttribute("position", new T.Float32BufferAttribute(pos, 3)); g.computeVertexNormals();
    scene.add(new T.Mesh(g, new T.MeshBasicMaterial({ color: col, side: T.DoubleSide, fog: false })));
    if (layer < 2) for (let k = 0; k < 160; k++) { const s = hr() * (shape.length - 1) | 0, t = hr(); const [x0, z0, y0] = shape[s], [x1, z1, y1] = shape[s + 1]; const yy = lerp(y0, y1, t) * (0.15 + hr() * 0.7);
      hp.push(lerp(x0, x1, t) * 0.995, yy, lerp(z0, z1, t) * 0.995); const c = new T.Color([0xffd99a, 0xffe9c2, 0xffb877][k % 3]); hc.push(c.r, c.g, c.b); } }
  const hg = new T.BufferGeometry(); hg.setAttribute("position", new T.Float32BufferAttribute(hp, 3)); hg.setAttribute("color", new T.Float32BufferAttribute(hc, 3));
  scene.add(new T.Points(hg, new T.PointsMaterial({ size: 2.2, sizeAttenuation: false, vertexColors: true, fog: false }))); }

/* ---------- 6e. THE SEA: lighthouse on the point, boats, a ship far out, clouds ---------- */
{ const lx = 190, lz = 140; const rock = new T.Mesh(new T.DodecahedronGeometry(26, 1), new T.MeshStandardMaterial({ color: 0x2a2a30, roughness: 1, flatShading: true, fog: false })); rock.position.set(lx, -12, lz); rock.scale.set(1.6, 0.7, 1); scene.add(rock);
  const towerM = new T.MeshStandardMaterial({ color: 0xf4f1e8, roughness: 0.6, emissive: 0x334055, fog: false }), redM = new T.MeshStandardMaterial({ color: 0xc8402c, roughness: 0.6, emissive: 0x301018, fog: false });
  for (let k = 0; k < 5; k++) { const s = new T.Mesh(new T.CylinderGeometry(2.6 - (k + 1) * 0.22, 2.6 - k * 0.22, 4.4, 16), k % 2 ? redM : towerM); s.position.set(lx, 6 + k * 4.4, lz); scene.add(s); }
  const lamp = new T.Mesh(new T.CylinderGeometry(1.3, 1.3, 2, 12), new T.MeshBasicMaterial({ color: 0xfff3c0, fog: false })); lamp.position.set(lx, 30, lz); scene.add(lamp);
  const capL = new T.Mesh(new T.ConeGeometry(1.8, 1.8, 12), new T.MeshBasicMaterial({ color: 0x14161c, fog: false })); capL.position.set(lx, 31.9, lz); scene.add(capL); { const hl = halo(lx, 30, lz, 16, 0xfff0c0); hl.material.opacity = 0.7; hl.material.fog = false; }
  const bt = canvasTex(256, 64, (g, w, h) => { const gr = g.createLinearGradient(0, 0, w, 0); gr.addColorStop(0, "rgba(255,245,200,.4)"); gr.addColorStop(1, "rgba(255,245,200,0)"); g.fillStyle = gr; g.fillRect(0, 0, w, h);
    g.globalCompositeOperation = "destination-in"; const v = g.createLinearGradient(0, 0, 0, h); v.addColorStop(0, "rgba(0,0,0,0)"); v.addColorStop(0.5, "rgba(0,0,0,1)"); v.addColorStop(1, "rgba(0,0,0,0)"); g.fillStyle = v; g.fillRect(0, 0, w, h); g.globalCompositeOperation = "source-over"; });
  const beam = new T.Group(); beam.position.set(lx, 30, lz); scene.add(beam);
  [0, Math.PI].forEach((a) => { const m = new T.Mesh(new T.PlaneGeometry(180, 14), new T.MeshBasicMaterial({ map: bt, transparent: true, blending: T.AdditiveBlending, depthWrite: false, side: T.DoubleSide, fog: false })); m.geometry.translate(90, 0, 0); m.rotation.y = a; beam.add(m);
    const m2 = m.clone(); m2.rotation.x = Math.PI / 2; m2.rotation.order = "YXZ"; m2.rotation.y = a; beam.add(m2); });
  BGANIM.push((t) => { beam.rotation.y = t * 0.0006; }); }
{ const boats = []; const hullM = new T.MeshStandardMaterial({ color: 0xe8e2d4, roughness: 0.6, emissive: 0x2a3040, fog: false }), boatDark = new T.MeshBasicMaterial({ color: 0x15171d, fog: false });
  [[-60, 140, 0.4], [40, 210, -0.8], [120, 110, 1.6], [-150, 260, 0.2]].forEach(([x, z, ry], k) => { const g = new T.Group();
    const hull = new T.Mesh(new T.BoxGeometry(7, 1.4, 2.6), hullM); hull.position.y = 0.4; g.add(hull); const cab = new T.Mesh(new T.BoxGeometry(2.6, 1.6, 2), new T.MeshStandardMaterial({ color: 0xffe9c2, emissive: 0xffd99a, emissiveIntensity: 0.5, fog: false })); cab.position.set(-0.8, 1.8, 0); g.add(cab);
    if (k % 2) { const mast = new T.Mesh(new T.CylinderGeometry(0.06, 0.06, 9, 6), boatDark); mast.position.set(0.8, 5, 0); g.add(mast); }
    const red = new T.Mesh(new T.SphereGeometry(0.2, 6, 4), new T.MeshBasicMaterial({ color: 0xff3030, fog: false })); red.position.set(3.4, 1.3, -1.2); g.add(red); const grn = new T.Mesh(new T.SphereGeometry(0.2, 6, 4), new T.MeshBasicMaterial({ color: 0x30ff70, fog: false })); grn.position.set(3.4, 1.3, 1.2); g.add(grn);
    g.position.set(x, -0.6, z); g.rotation.y = ry; scene.add(g); { const hb = halo(x, 1.6, z, 6, 0xffd99a); hb.material.opacity = 0.4; hb.material.fog = false; } boats.push([g, k]); });
  BGANIM.push((t) => { boats.forEach(([g, k]) => { g.position.y = -0.6 + Math.sin(t * 0.0012 + k) * 0.25; g.rotation.z = Math.sin(t * 0.0009 + k * 2) * 0.05; }); });
  const ship = new T.Group(); const sh = new T.Mesh(new T.BoxGeometry(90, 8, 12), new T.MeshBasicMaterial({ color: 0x10131a, fog: false })); sh.position.y = 3; ship.add(sh);
  const br = new T.Mesh(new T.BoxGeometry(12, 12, 11), new T.MeshBasicMaterial({ color: 0x3a3c44, fog: false })); br.position.set(-36, 12, 0); ship.add(br);
  const cg = new T.Mesh(new T.BoxGeometry(60, 6, 11), new T.MeshBasicMaterial({ color: 0x2a1612, fog: false })); cg.position.set(8, 10, 0); ship.add(cg);
  [[-36, 15, -5.6], [-36, 15, 5.6], [-36, 19, 0], [44, 8, 0], [-44, 8, 0], [10, 14, -5.6], [-20, 14, -5.6]].forEach(([dx, dy, dz], k) => { const l = new T.Mesh(new T.SphereGeometry(0.7, 6, 4), new T.MeshBasicMaterial({ color: k === 2 ? 0xff3030 : 0xffe0a0, fog: false })); l.position.set(dx, dy, dz); ship.add(l); });
  ship.position.set(-120, -1, 620); scene.add(ship);
  BGANIM.push((t) => { ship.position.x = -120 + Math.sin(t * 0.00002) * 220; }); }
{ // moonlit clouds
  const ct = canvasTex(256, 128, (g, w, h) => { const r = rnd(9); for (let k = 0; k < 22; k++) { const x = 30 + r() * 196, y = 50 + r() * 40, rr = 18 + r() * 30, gr = g.createRadialGradient(x, y, 0, x, y, rr); gr.addColorStop(0, "rgba(180,195,235,.5)"); gr.addColorStop(1, "rgba(180,195,235,0)"); g.fillStyle = gr; g.fillRect(0, 0, w, h); } });
  const r = rnd(13); for (let k = 0; k < 12; k++) { const a = r() * Math.PI * 2, d = 600 + r() * 500; const s = new T.Sprite(new T.SpriteMaterial({ map: ct, transparent: true, depthWrite: false, fog: false, opacity: 0.45 + r() * 0.3 })); s.position.set(Math.cos(a) * d, 160 + r() * 220, Math.sin(a) * d); s.scale.set(380 + r() * 300, 150 + r() * 80, 1); scene.add(s); } }
{ // the jungle gate (east): a proper arch with torches, and trees with trunks under the canopy
  const gx = 46, gz = -25; const beam = add(new T.Mesh(new T.BoxGeometry(1.2, 1.0, 9), matWood)); beam.position.set(gx, 9.2, gz);
  const jt = canvasTex(1024, 192, (g, w, h) => { g.fillStyle = "#3a2a18"; g.fillRect(0, 0, w, h); g.fillStyle = "#ffcf6a"; g.font = `800 110px ${FONT}`; g.textAlign = "center"; g.shadowColor = "#ff9a40"; g.shadowBlur = 20; g.fillText("JUNGLE TRAIL", w / 2, 136); });
  const js = new T.Mesh(new T.PlaneGeometry(7.6, 1.4), new T.MeshStandardMaterial({ map: jt, emissive: 0xffffff, emissiveMap: jt, emissiveIntensity: 0.35 })); js.position.set(gx - 0.62, 9.2, gz); js.rotation.y = -Math.PI / 2; scene.add(js);
  const r = rnd(5); const tr = new T.InstancedMesh(new T.CylinderGeometry(0.3, 0.45, 1, 6), new T.MeshStandardMaterial({ color: 0x4a3626, roughness: 1 }), 160); const m4 = new T.Matrix4();
  for (let k = 0; k < 160; k++) { const s = 2.5 + r() * 3; const x = 50 + r() * 60, y = s * 1.2 + 1 + r() * 4, z = -30 + r() * 60; m4.compose(new T.Vector3(x, y / 2, z), new T.Quaternion(), new T.Vector3(1, y, 1)); tr.setMatrixAt(k, m4); }
  scene.add(tr);
  const fern = new T.InstancedMesh(new T.ConeGeometry(1.2, 1.4, 5), new T.MeshStandardMaterial({ color: 0x2f6a3e, roughness: 1 }), 120);
  for (let k = 0; k < 120; k++) { const s = 0.7 + r() * 0.9; m4.compose(new T.Vector3(44 + r() * 20, 0.5 * s, -28 + r() * 56), new T.Quaternion().setFromEuler(new T.Euler(0, r() * 6, 0)), new T.Vector3(s, s, s)); fern.setMatrixAt(k, m4); } scene.add(fern); }
// SPEED: merge the park's still pieces that share a material into one draw each
function mergeStatic(root) {
  root.updateMatrixWorld(true); const groups = new Map();
  root.children.slice().forEach((m) => { if (!m.isMesh || m.children.length || Array.isArray(m.material)) return; const g = m.geometry; if (!g.attributes.normal || !g.attributes.uv) return;
    const k = m.material.uuid + (m.castShadow ? "c" : "") + (m.receiveShadow ? "r" : ""); if (!groups.has(k)) groups.set(k, []); groups.get(k).push(m); });
  let saved = 0;
  groups.forEach((list) => { if (list.length < 2) return; const P = [], N = [], U = [], nm = new T.Matrix3();
    list.forEach((m) => { const g = m.geometry.index ? m.geometry.toNonIndexed() : m.geometry; const pa = g.attributes.position, na = g.attributes.normal, ua = g.attributes.uv; nm.getNormalMatrix(m.matrixWorld);
      for (let i = 0; i < pa.count; i++) { _v3.fromBufferAttribute(pa, i).applyMatrix4(m.matrixWorld); P.push(_v3.x, _v3.y, _v3.z); _v3.fromBufferAttribute(na, i).applyMatrix3(nm).normalize(); N.push(_v3.x, _v3.y, _v3.z); U.push(ua.getX(i), ua.getY(i)); }
      root.remove(m); });
    const g = new T.BufferGeometry(); g.setAttribute("position", new T.Float32BufferAttribute(P, 3)); g.setAttribute("normal", new T.Float32BufferAttribute(N, 3)); g.setAttribute("uv", new T.Float32BufferAttribute(U, 2)); g.computeBoundingSphere();
    const mm = new T.Mesh(g, list[0].material); mm.castShadow = list[0].castShadow; mm.receiveShadow = list[0].receiveShadow; root.add(mm); saved += list.length - 1; });
  return saved;
}
mergeStatic(park);
// S-K-A-T-E letters
const LETTERS = [["S", 0, 2.0, -3], ["K", 10, 4.2, -16.4], ["A", 25, 2.6, 6.6], ["T", -36.2, 1.0, -4], ["E", -26, 2.7, 16.4]].map(([ch, x, y, z]) => {
  const t = canvasTex(256, 256, (g, w, h) => { g.shadowColor = "#ffd84a"; g.shadowBlur = 30; g.fillStyle = "#ffd84a"; g.font = `800 200px ${FONT}`; g.textAlign = "center"; g.fillText(ch, w / 2, 200); });
  const s = new T.Sprite(new T.SpriteMaterial({ map: t, transparent: true, depthWrite: false })); s.position.set(x, y, z); s.scale.set(1.3, 1.3, 1); scene.add(s);
  const h = halo(x, y, z, 3, 0xffd84a); h.material.opacity = 0.5; return { ch, s, h, got: false, x, y, z }; });

/* =====================================================================
   7. THE SKATER MODEL (toy blocks, like the Boardwalk people)
   ===================================================================== */
function makeSkater(o) {
  const root = new T.Group(), boardG = new T.Group(), body = new T.Group(); root.add(boardG, body);
  const deck = new T.Group(); boardG.add(deck); deck.position.y = -0.105; boardG.position.y = 0.105; const wheels = [];
  const grip = new T.MeshStandardMaterial({ color: 0x151515, roughness: 0.95 }), graphic = new T.MeshStandardMaterial({ color: o.deck, roughness: 0.5 });
  const mid = new T.Mesh(new T.BoxGeometry(0.56, 0.025, 0.21), [graphic, graphic, grip, graphic, graphic, graphic]); mid.position.y = 0.105; deck.add(mid);
  [1, -1].forEach((s) => { const k = new T.Mesh(new T.BoxGeometry(0.16, 0.025, 0.21), [graphic, graphic, grip, graphic, graphic, graphic]); k.position.set(s * 0.35, 0.125, 0); k.rotation.z = s * 0.3; deck.add(k);
    const tr = new T.Mesh(new T.BoxGeometry(0.06, 0.04, 0.18), matSteel); tr.position.set(s * 0.21, 0.075, 0); deck.add(tr);
    [1, -1].forEach((w) => { const wh = new T.Mesh(new T.CylinderGeometry(0.03, 0.03, 0.035, 12), new T.MeshStandardMaterial({ color: o.wheel, emissive: o.wheel, emissiveIntensity: 0.7, roughness: 0.4 })); wh.rotation.x = Math.PI / 2; wh.position.set(s * 0.21, 0.03, w * 0.095); deck.add(wh); wheels.push(wh); }); });
  // the rider: a Toy Blocks person standing sideways on the board (face +z, feet along the board)
  const hips = new T.Group(); body.add(hips);
  const person = friend(new T.Color(o.shirt).getStyle(), 1, Object.assign({ acc: "cap", accC: new T.Color(o.cap).getStyle() }, o.look || {})); hips.add(person);
  const legs = person.userData.limbs.legs, arms = person.userData.limbs.arms, head = null;
  root.traverse((m) => { if (m.isMesh) { m.castShadow = true; } });
  const shadow = new T.Mesh(new T.CircleGeometry(0.55, 20), new T.MeshBasicMaterial({ color: 0x000000, transparent: true, opacity: 0.35, depthWrite: false, polygonOffset: true, polygonOffsetFactor: -2, polygonOffsetUnits: -4 })); scene.add(shadow);
  scene.add(root);
  return { root, boardG, deck, body, hips, person, legs, arms, shadow, wheels, up: new T.Vector3(0, 1, 0), bailRot: 0 };
}
const _X = new T.Vector3(), _Y = new T.Vector3(), _Z = new T.Vector3(), _M = new T.Matrix4(), _Zax = new T.Vector3(0, 0, 1);
function poseSkater(V, R, dt, inp) {
  const target = (R.state === "ground") ? R.n : UP;
  V.up.lerp(target, 1 - Math.exp(-(R.state === "air" ? 5 : 22) * dt)).normalize();
  _Y.copy(V.up);
  if (R.state === "ground") _X.copy(R.f); else dirOf(R.yaw, _X);
  _X.addScaledVector(_Y, -_X.dot(_Y)); if (_X.lengthSq() < 1e-4) _X.set(1, 0, 0).addScaledVector(_Y, -_Y.x); _X.normalize();
  _Z.crossVectors(_X, _Y); _M.makeBasis(_X, _Y, _Z); V.root.quaternion.setFromRotationMatrix(_M);
  V.root.position.copy(R.p).add(R.visOff);
  // crouch, lean, push, grab, flips
  const c = R.crouch, lean = R.state === "ground" ? -(inp.steer || 0) * clamp(R.v.length() / 6, 0, 1) * 0.28 : 0;
  R.steerVis = lerp(R.steerVis, lean, 1 - Math.exp(-8 * dt));
  const grabK = R.grab > 0 ? Math.min(1, R.grab * 6) : 0;
  const ck = Math.max(c, R.state === "air" ? 0.45 + grabK * 0.3 : 0, R.state === "grind" ? 0.3 : 0);
  // knees can't bend on a Toy Blocks person, so a crouch spreads the legs along the board and leans in
  const LEG = 0.605, DECK = 0.14, spread = 0.2 + ck * 0.42; let pushK = 0;
  V.body.position.set(0, 0, 0); V.body.rotation.set(R.steerVis, 0, 0); V.person.rotation.set(ck * 0.22, 0, 0);
  V.legs.forEach((L, i) => { const s = i ? 1 : -1; L.rotation.set(0, 0, s * spread); });
  let hipDrop = LEG * (1 - Math.cos(spread));
  if (R.state === "ground" && R.pushT > 0) { // back foot steps down beside the board and kicks back
    const ph = (0.5 - R.pushT) / 0.5; pushK = Math.sin(ph * Math.PI); const L = V.legs[0];
    L.rotation.set(-0.5 * pushK, 0, -spread - 0.25 * Math.sin(ph * Math.PI * 2 - 0.6) * pushK); hipDrop += 0.05 * pushK; }
  V.hips.position.set(0, DECK - hipDrop - (pushK ? 0.0 : 0), 0);
  // wheels roll; the rider turns their shoulders the way they're going
  const roll = R.v.dot(R.f); R.wheelRot += (R.state === "ground" ? roll : 0) * dt / 0.03; V.wheels.forEach((w) => { w.rotation.y = R.wheelRot; });
  V.person.rotation.y = lerp(V.person.rotation.y, roll < -0.3 ? 0.35 : -0.35, 1 - Math.exp(-5 * dt));
  V.arms.forEach((A, i) => { const s = i ? 1 : -1; A.rotation.set(0, 0, s * (0.42 + Math.sin(performance.now() / 700 + i) * 0.05)); });
  if (grabK > 0) { V.arms[1].rotation.set(-0.35 * grabK, 0, 0.15); V.arms[0].rotation.set(0, 0, -1.2); }
  if (R.state === "grind") { V.arms[0].rotation.set(0, 0, -1.3); V.arms[1].rotation.set(0, 0, 1.3); V.body.rotation.x = R.bal * 0.5; }
    V.boardG.rotation.set(R.flipVis.rx, R.flipVis.ry, 0); V.boardG.position.y = 0.105 + (R.flip ? 0.2 * Math.sin(Math.PI * R.flip.t / R.flip.dur) : 0);
  // bail tumble
  if (R.state === "bail") { V.bailRot = Math.min(1.45, V.bailRot + dt * 4); V.body.rotation.x = V.bailRot; V.body.position.y = -0.2 * V.bailRot; V.boardG.rotation.z += dt * 9; V.boardG.position.y = 0.105 + Math.max(0, 0.6 * Math.sin((1.5 - R.bailT) * 3)); }
  else V.bailRot = 0;
  const hg = hAt(R.p.x, R.p.z), hh = R.p.y - hg; normalAt(R.p.x, R.p.z, _n); V.shadow.position.set(R.p.x, hg, R.p.z).addScaledVector(_n, 0.02); V.shadow.quaternion.setFromUnitVectors(_Zax, _n); V.shadow.material.opacity = 0.35 * clamp(1 - hh / 4, 0, 1); V.shadow.visible = _n.y > 0.25 && hh < 6;
}

/* =====================================================================
   8. PLAYER, LOCALS, SCORING, CHALLENGES
   ===================================================================== */
const audio = { ctx: null, on: true };
function sfx(kind, amt) {
  if (!audio.ctx || !audio.on) return; const a = audio.ctx, t = a.currentTime;
  const noise = (dur, f, q, g0) => { const src = a.createBufferSource(); src.buffer = audio.noiseBuf; const bp = a.createBiquadFilter(); bp.type = "bandpass"; bp.frequency.value = f; bp.Q.value = q; const g = a.createGain(); g.gain.setValueAtTime(g0, t); g.gain.exponentialRampToValueAtTime(0.001, t + dur); src.connect(bp).connect(g).connect(a.destination); src.start(t, Math.random()); src.stop(t + dur); };
  if (kind === "pop") { noise(0.12, 1800, 1.2, 0.5); const o = a.createOscillator(), g = a.createGain(); o.frequency.setValueAtTime(220, t); o.frequency.exponentialRampToValueAtTime(60, t + 0.1); g.gain.setValueAtTime(0.35, t); g.gain.exponentialRampToValueAtTime(0.001, t + 0.12); o.connect(g).connect(a.destination); o.start(t); o.stop(t + 0.13); }
  if (kind === "land") { noise(0.22, 300, 0.8, clamp(amt, 0.15, 0.9)); }
  if (kind === "push") { noise(0.18, 700, 1, 0.12); }
  if (kind === "thud") { noise(0.3, 160, 0.7, 0.7); }
  if (kind === "bail") { noise(0.5, 250, 0.5, 0.8); }
  if (kind === "ding") { [880, 1320].forEach((f, i) => { const o = a.createOscillator(), g = a.createGain(); o.type = "triangle"; o.frequency.value = f; g.gain.setValueAtTime(0.0001, t + i * 0.09); g.gain.exponentialRampToValueAtTime(0.25, t + i * 0.09 + 0.01); g.gain.exponentialRampToValueAtTime(0.001, t + i * 0.09 + 0.4); o.connect(g).connect(a.destination); o.start(t + i * 0.09); o.stop(t + i * 0.09 + 0.45); }); }
}
function startAudio() {
  if (audio.ctx) return; try { const a = new (window.AudioContext || window.webkitAudioContext)(); audio.ctx = a;
    const buf = a.createBuffer(1, a.sampleRate * 2, a.sampleRate), d = buf.getChannelData(0); for (let i = 0; i < d.length; i++) d[i] = Math.random() * 2 - 1; audio.noiseBuf = buf;
    const mk = (type, f) => { const s = a.createBufferSource(); s.buffer = buf; s.loop = true; const fl = a.createBiquadFilter(); fl.type = type; fl.frequency.value = f; const g = a.createGain(); g.gain.value = 0; s.connect(fl).connect(g).connect(a.destination); s.start(); return { g, fl }; };
    audio.roll = mk("lowpass", 500); audio.grind = mk("bandpass", 2600); audio.grind.fl.Q.value = 2; } catch (e) { audio.ctx = null; }
}

const state = { score: 0, best: 0, combo: { names: [], base: 0, mult: 0, landT: 0, active: false }, bankMsg: "", bankT: 0, chal: {}, toastT: 0 };
const CHAL = [["skate", "Collect S-K-A-T-E"], ["coping", "Grind the bowl coping"], ["rail", "Boardslide the handrail"], ["stairs", "Kickflip down the stairs"], ["swell", "Air out of the Swell 1 m high"], ["spin", "Land a 360"], ["combo", "Land a 5,000 point combo"]];
function renderChal() { const el = $("chalList"); el.textContent = ""; let n = 0; CHAL.forEach(([id, txt]) => { const d = document.createElement("div"); const done = !!state.chal[id]; if (done) n++; d.className = done ? "done" : ""; const b = document.createElement("b"); b.textContent = done ? "✓" : "○"; d.append(b, document.createTextNode(txt)); el.append(d); }); $("chal").querySelector("h3 span").textContent = `${n}/7 · Tab hides`; }
function exitPark() { if (window.SK_ON_EXIT) { window.SK_ON_EXIT(); return; } toast("This gate goes back to the Boardwalk"); player.place(-52, 4.2, Math.PI / 2); }
function toast(msg) { const t = $("toast"); t.textContent = msg; t.style.opacity = 1; state.toastT = 2.4; }
function complete(id) { if (state.chal[id]) return; state.chal[id] = true; renderChal(); const c = CHAL.find((x) => x[0] === id); toast("Challenge done: " + c[1]); sfx("ding"); saveStats(); }
function addTrick(name, pts) { const c = state.combo; c.names.push(name); c.base += pts; c.mult += 1; c.active = true; c.landT = 0; }
function bankCombo() { const c = state.combo; if (!c.active) return; const total = Math.round(c.base * c.mult); state.score += total; if (total > state.best) { state.best = total; const you = SCORE.rows.find((r) => r[0] === "You"); if (you) you[1] = Math.max(you[1], total); else SCORE.rows.push(["You", total]); drawBoard(); saveStats(); }
  if (total >= 5000) complete("combo"); state.bankMsg = "+" + total.toLocaleString(); state.bankBad = false; state.bankT = 1.6; c.names = []; c.base = 0; c.mult = 0; c.active = false; }
const spinName = (deg) => deg >= 1000 ? "1080" : deg >= 820 ? "900" : deg >= 640 ? "720" : deg >= 460 ? "540" : deg >= 290 ? "360" : deg >= 140 ? "180" : "";
function playerEvent(kind, d) {
  const c = state.combo;
  if (kind === "pop") sfx("pop");
  if (kind === "push") sfx("push");
  if (kind === "thud") sfx("thud");
  if (kind === "bail") { sfx("bail"); if (c.active) { state.bankMsg = "Bail! " + d; state.bankBad = true; state.bankT = 1.6; } else { state.bankMsg = d; state.bankBad = true; state.bankT = 1.4; } c.names = []; c.base = 0; c.mult = 0; c.active = false; }
  if (kind === "grind") { airTricks(d, true); addTrick(d.style + (d.L.name === "bowl" ? " (coping)" : d.L.name === "handrail" ? " (handrail)" : ""), 80); if (d.L.name === "bowl") complete("coping"); if (d.L.name === "handrail" && d.style === "Boardslide") complete("rail"); }
  if (kind === "land") { sfx("land", -d.vn / 10); airTricks(d, false); if (player.flipLanded && d.takeoff.y > 1.0 && d.takeoff.z > 7.9 && player.p.y < 0.1 && player.p.z < 7) complete("stairs"); player.flipLanded = false; }
}
function airTricks(d, toGrind) {
  const R = player, deg = Math.abs(d.spin) * 180 / Math.PI;
  let any = false;
  if (d.airOut) { const nm = { swell: "the Swell", east: "the East quarter", ripple: "the Ripple", bowl: "the bowl" }[d.from] || ""; const dir = R.autoDir > 0 ? "Backside" : "Frontside";
    addTrick(`${dir} Air${nm ? " on " + nm : ""}`, Math.round(250 + Math.max(0, d.height) * 150)); any = true;
    if (d.from === "swell" && R.peakY - SWELL.H >= 1.0) complete("swell"); }
  const sn = spinName(deg); if (sn) { addTrick((d.spin > 0 ? "BS " : "FS ") + sn, deg >= 290 ? Math.round(deg * 1.6) : 200); any = true; if (deg >= 290 && !toGrind) complete("spin"); }
  R.pending.forEach((n) => { addTrick(n, n === "Pop Shove-it" ? 220 : 320); any = true; if (/flip/.test(n)) R.flipLanded = true; });
  R.pending = [];
  if (R.lastGrab > 0.25) { addTrick(R.autoDir > 0 && d.airOut ? "Indy Grab" : "Melon Grab", Math.round(120 + R.lastGrab * 300)); any = true; }
  R.lastGrab = 0;
  if (!any && !toGrind && d.popped && d.air > 0.3 && !d.airOut) addTrick(d.fakie ? "Fakie Ollie" : "Ollie", Math.round(60 + Math.max(0, d.height) * 80));
}
const player = new Rider({ events: playerEvent });
player.place(8, 11, Math.PI);
const PV = makeSkater({ deck: 0xff7a6b, wheel: 0x3fe0e8, shirt: 0x3fe0e8, cap: 0x0B0D1A });
const locals = [-31, -21].map((lane, i) => { const R = new Rider({ npc: true, events: () => {} }); R.place(lane, 12.2, 0); R.v.set(0, 0, 5.5 + i); R.lane = lane; R.flatSpeed = 6;
  const V = makeSkater({ deck: [0xffd84a, 0x6ff0a0][i], wheel: [0xff7a6b, 0xffd84a][i], shirt: [0xff7a6b, 0xb68cff][i], cap: [0xffd84a, 0x2b3350][i] }); return { R, V, inp: { steer: 0 }, t: i * 3 }; });
const SAVE_KEY = "glowfin-skate";
const takeStats = (d) => { if (!d || typeof d !== "object") return; state.best = Math.max(0, d.best | 0); state.chal = {}; (Array.isArray(d.chal) ? d.chal : []).forEach((id) => { if (CHAL.some((c) => c[0] === id)) state.chal[id] = true; });
  if (SPEEDS[d.speed]) { speedMode = d.speed; markSpeed(); }
  const you = SCORE.rows.find((r) => r[0] === "You"); if (state.best) { if (you) you[1] = state.best; else SCORE.rows.push(["You", state.best]); drawBoard(); } renderChal(); };
let statsOk = !IN_LOBBY; // in the Lobby nothing is saved until Tower has answered, so empty stats never overwrite yours
if (!IN_LOBBY) { try { takeStats(JSON.parse(localStorage.getItem(SAVE_KEY) || "null")); } catch (e) {} }
const loadStats = (tries) => { const h = host(); if (!h.skate) { statsOk = true; return; } Promise.resolve(h.skate()).then((d) => { takeStats(d && d.stats); statsOk = true; }).catch(() => { if (tries < 5) setTimeout(() => loadStats(tries + 1), 3000 * (tries + 1)); }); };
let saveT = 0;
function saveStats() { if (!statsOk) return; clearTimeout(saveT); saveT = setTimeout(() => { const s = { best: state.best, chal: Object.keys(state.chal).filter((k) => state.chal[k]), speed: speedMode }; const h = host(); if (h.skate) Promise.resolve(h.skate(s)).catch(() => {}); else try { localStorage.setItem(SAVE_KEY, JSON.stringify(s)); } catch (e) {} }, 800); }
renderChal();

/* =====================================================================
   9. INPUT, CAMERA, LOOP
   ===================================================================== */
const keys = {}; let camFlat = 0, running = false, camMode = 0, camYaw = Math.PI, camOff = 0, dragging = false, lastMX = 0;
const inputNow = () => ({ push: keys.KeyW || keys.ArrowUp, brake: keys.KeyS || keys.ArrowDown, steer: (keys.KeyD || keys.ArrowRight ? 1 : 0) - (keys.KeyA || keys.ArrowLeft ? 1 : 0), grab: keys.KeyI, grind: keys.ShiftLeft || keys.ShiftRight, crouch: keys.Space });
addEventListener("keydown", (e) => {
  if (!running) { if (e.code === "Escape" && (!IN_LOBBY || awake)) resume(); return; }
  if (e.code === "Enter") { e.preventDefault(); const h = host(); if (h.chat) { for (const k in keys) keys[k] = false; h.chat(); } return; }
  if (/^Digit[1-3]$/.test(e.code)) { const h = host(); if (h.emote) h.emote(["wave", "clap", "laugh"][+e.code.slice(5) - 1]); }
  if (["Space", "Tab", "ArrowUp", "ArrowDown", "ArrowLeft", "ArrowRight"].includes(e.code)) e.preventDefault();
  if (e.repeat) return; keys[e.code] = true;
  if (e.code === "KeyJ" || e.code === "KeyF") player.startFlip("kick");
  if (e.code === "KeyK") player.startFlip("heel");
  if (e.code === "KeyL") player.startFlip("shove");
  if (e.code === "KeyR") { player.place(player.lastSafe.x, player.lastSafe.z, player.lastSafeYaw); state.combo = { names: [], base: 0, mult: 0, landT: 0, active: false }; }
  if (e.code === "KeyC") camMode = (camMode + 1) % 3;
  if (e.code === "KeyV") { const o = ["chill", "fast", "turbo"]; speedMode = o[(o.indexOf(speedMode) + 1) % 3]; toast("Speed: " + SPEEDS[speedMode].name); markSpeed(); saveStats(); }
  if (e.code === "KeyM") { audio.on = !audio.on; toast(audio.on ? "Sound on" : "Sound off"); }
  if (e.code === "Tab") $("chal").hidden = !$("chal").hidden;
  if (e.code === "Escape") pause();
});
addEventListener("keyup", (e) => { keys[e.code] = false; if (e.code === "Space" && running) { player.ollie(clamp(player.charge / 0.4, 0, 1)); player.charge = 0; } });
addEventListener("blur", () => { for (const k in keys) keys[k] = false; });
canvas.addEventListener("pointerdown", (e) => { dragging = true; lastMX = e.clientX; canvas.focus(); });
addEventListener("pointerup", () => { dragging = false; });
addEventListener("pointermove", (e) => { if (dragging) { camOff -= (e.clientX - lastMX) * 0.006; lastMX = e.clientX; } });

const camPos = new T.Vector3(8, 4, 18), camLook = new T.Vector3();
function updateCamera(dt) {
  const R = player, p = R.p;
  const hv = Math.hypot(R.v.x, R.v.z);
  camFlat = (R.state === "ground" && R.n.y > 0.9) ? camFlat + dt : 0;
  if (camFlat > 0.25 && hv > 1.5) camYaw += wrapA(heading(R.v.x, R.v.z) - camYaw) * (1 - Math.exp(-2.0 * dt));
  else if (R.state === "grind" && hv > 0.5) camYaw += wrapA(heading(R.v.x, R.v.z) - camYaw) * (1 - Math.exp(-2 * dt));
  if (!dragging) camOff *= Math.exp(-1.2 * dt);
  const yaw = camYaw + camOff, dist = [5.6, 9, 3.6][camMode], hgt = [2.3, 4.2, 1.5][camMode];
  // keep the camera out of ramps and decks: pull it in if anything is between it and the rider
  let dUse = dist;
  for (let i = 1; i <= 8; i++) {
    const f = i / 8, sx = p.x - Math.sin(yaw) * dist * f, sz = p.z - Math.cos(yaw) * dist * f;
    const hs = hAt(sx, sz);
    if (hs > p.y + 1.0 + (hgt - 1.0) * f + 0.35 || (hs > 0.5 && hs > p.y + 1.0)) { dUse = Math.max(1.6, dist * (f - 0.125)); break; }
  }
  const tx = p.x - Math.sin(yaw) * dUse, tz = p.z - Math.cos(yaw) * dUse;
  const ground = Math.max(hAt(tx, tz), -BOWL.D);
  const ty = Math.max(p.y + hgt, ground + 1.0, R.state === "air" ? camPos.y - 3 : -9);
  camPos.lerp(_v3.set(tx, ty, tz), 1 - Math.exp(-(R.state === "air" ? 3 : 6) * dt));
  camLook.lerp(_t.set(p.x, p.y + 1.0, p.z), 1 - Math.exp(-10 * dt));
  camPos.y = Math.max(camPos.y, Math.max(hAt(camPos.x, camPos.z), -BOWL.D) + 0.6);
  const fov = 62 + clamp((R.v.length() - 6) * 1.1, 0, 12); if (Math.abs(camera.fov - fov) > 0.05) { camera.fov += (fov - camera.fov) * (1 - Math.exp(-4 * dt)); camera.updateProjectionMatrix(); }
  camera.position.copy(camPos); camera.lookAt(camLook);
  moon.position.set(p.x - 30, 60, p.z + 90); moon.target.position.set(p.x, 0, p.z);
}
function npcInput(L) {
  const R = L.R, inp = L.inp; inp.push = false; inp.steer = 0; inp.grab = false;
  if (R.state === "ground") {
    const sp = R.v.length(); if (R.n.y > 0.97) R.flatSpeed = sp;
    if (R.n.y > 0.94 && R.p.z > 9.8 && R.p.z < 14.6) { const dirz = Math.sign(R.v.z || 1), e = wrapA(heading(R.f.x, R.f.z) - (dirz > 0 ? 0 : Math.PI)); inp.steer = clamp(e * 2.5 + (R.p.x - R.lane) * 0.35 * dirz, -1, 1); if (sp < 2.5) inp.push = true; }
    else inp.push = R.flatSpeed < 7.0;
  } else if (R.state === "air") { inp.grab = R.v.y < 1.5 && R.airOut; }
  return inp;
}
let last = performance.now(), fpsAcc = 0;
let awake = !IN_LOBBY, looping = true;
function kick() { if (!looping) { looping = true; last = performance.now(); requestAnimationFrame(frame); } }
function frame(now) {
  if (!awake && window.SK_READY) { looping = false; return; }
  requestAnimationFrame(frame);
  let dt = Math.min(0.05, (now - last) / 1000); last = now;
  if (!running) { renderer.render(scene, camera); return; }
  const inp = inputNow(); player.lastInp = inp;
  if (inp.crouch && (player.state === "ground" || player.state === "grind")) player.charge += dt; player.crouch = lerp(player.crouch, inp.crouch ? 1 : 0, 1 - Math.exp(-14 * dt));
  if (player.state === "air" && inp.grab) player.lastGrab = (player.lastGrab || 0) + dt;
  const steps = Math.ceil(dt / (1 / 240)), h = dt / steps;
  for (let i = 0; i < steps; i++) { player.step(h, inp); locals.forEach((L) => L.R.step(h, npcInput(L))); }
  // combo timer
  const c = state.combo; if (c.active && player.state === "ground") { c.landT += dt; if (c.landT > 0.9) bankCombo(); }
  if (player.state === "grind") { c.base += 110 * dt; }
  poseSkater(PV, player, dt, inp); locals.forEach((L) => poseSkater(L.V, L.R, dt, L.inp));
  // letters
  LETTERS.forEach((L, i) => { if (L.got) return; L.s.position.y = L.y + Math.sin(now / 500 + i) * 0.12; L.s.material.rotation = Math.sin(now / 800 + i) * 0.15;
    if (player.p.distanceTo(_v3.set(L.x, L.y - 0.8, L.z)) < 1.25 || player.p.distanceTo(_v3.set(L.x, L.y, L.z)) < 1.0) { L.got = true; L.s.visible = false; L.h.visible = false; sfx("ding"); addTrick(L.ch + " letter", 150); renderLetters(); if (LETTERS.every((q) => q.got)) complete("skate"); } });
  // audio
  if (audio.ctx && audio.roll) { const on = audio.on ? 1 : 0, sp = player.v.length(); audio.roll.g.gain.value = on * (player.state === "ground" ? clamp(sp / 10, 0, 0.35) : 0); audio.roll.fl.frequency.value = 280 + sp * 60; audio.grind.g.gain.value = on * (player.state === "grind" ? 0.22 : 0); }
  // sea + people
  if (seaMat.userData.sh) seaMat.userData.sh.uniforms.uT.value = now / 1000;
  window._foam.position.z = 50.6 + Math.sin(now / 2400) * 0.8; window._foam.material.opacity = 0.25 + 0.15 * Math.sin(now / 1200);
  PEOPLE.forEach((P, i) => { P.g.rotation.y = (P.base === undefined ? Math.PI : P.base) + Math.sin(now / 1500 + P.ph) * (P.amp || 0.35); });
  BGANIM.forEach((f) => f(now)); peopleFrame(dt);
  if (player.p.x < EXIT.x0 + 2 && player.state !== "air") exitPark();
  updateCamera(dt); hud(dt, inp);
  PR.acc += dt; PR.n++; if (PR.acc > 2) { const avg = PR.acc / PR.n; const want = avg > 0.022 ? Math.max(1, PR.cur - 0.25) : avg < 0.0135 ? Math.min(PR.max, PR.cur + 0.25) : PR.cur; if (want !== PR.cur) { PR.cur = want; renderer.setPixelRatio(want); resize(); } PR.acc = 0; PR.n = 0; }
  renderer.render(scene, camera);
}
function renderLetters() { const sp = $("letters").children; LETTERS.forEach((L, i) => sp[i].classList.toggle("got", L.got)); }
let lastNames = "", lastPts = "";
function hud(dt) {
  const c = state.combo, R = player;
  const names = c.names.slice(-4).join(" + ") + (c.names.length > 4 ? ` (+${c.names.length - 4})` : "");
  if (names !== lastNames) { $("tNames").textContent = names; lastNames = names; }
  const pts = c.active ? `${Math.round(c.base).toLocaleString()} × ${c.mult}` : ""; if (pts !== lastPts) { $("tPts").textContent = pts; lastPts = pts; }
  if (state.bankT > 0) { state.bankT -= dt; $("tBank").textContent = state.bankMsg; $("tBank").classList.toggle("bad", !!state.bankBad); $("tBank").style.opacity = clamp(state.bankT * 2, 0, 1); } else $("tBank").style.opacity = 0;
  $("sNow").textContent = state.score.toLocaleString(); $("sBest").textContent = "Best combo " + state.best.toLocaleString();
  $("speed").textContent = Math.round(R.v.length() * 3.6) + " km/h" + (R.state === "grind" ? " · grinding" : R.state === "air" ? " · air" : "");
  const bal = $("bal"); if (R.state === "grind") { bal.style.display = "block"; $("balDot").style.left = `calc(${50 + clamp(R.bal, -1, 1) * 48}% - 5px)`; } else bal.style.display = "none";
  if (state.toastT > 0) { state.toastT -= dt; if (state.toastT <= 0) $("toast").style.opacity = 0; }
}
function pause() { running = false; $("start").hidden = false; $("go").textContent = "Keep skating"; for (const k in keys) keys[k] = false; }
function resume() { $("start").hidden = true; running = true; last = performance.now(); startAudio(); if (audio.ctx && audio.ctx.state === "suspended") audio.ctx.resume(); canvas.focus(); }
$("go").addEventListener("click", resume);
$("backBw").addEventListener("click", () => { const h = host(); if (h.go) h.go("boardwalk"); else toast("This goes back to the Boardwalk in the Glowfin Lobby."); });
canvas.tabIndex = 0;

/* ---------- loading: fonts, murals, shader warm-up (same rule as the Boardwalk loader) ---------- */
(async () => {
  const bar = $("lbar"), txt = $("ltext");
  bar.style.width = "30%";
  try { await Promise.race([Promise.all([document.fonts.load(`800 40px "Glowfin Lexend"`), document.fonts.load(`700 40px "Glowfin Lexend"`), document.fonts.load(`600 40px "Glowfin Lexend"`)]), new Promise((r) => setTimeout(r, 3000))]); } catch (e) {}
  redrawTextures();
  bar.style.width = "60%"; txt.textContent = "Warming up the lights...";
  camera.position.set(8, 6, 22); camera.lookAt(0, 0, 0);
  locals.forEach((L) => { L.R.lastInp = {}; });
  try { renderer.compile(scene, camera); } catch (e) {}
  for (let i = 0; i < 2; i++) { poseSkater(PV, player, 0.016, {}); locals.forEach((L) => poseSkater(L.V, L.R, 0.016, {})); updateCamera(0.5); renderer.render(scene, camera); await new Promise((r) => setTimeout(r, 30)); }
  bar.style.width = "100%"; $("loading").remove(); window.SK_READY = true; if (IN_LOBBY) { loadStats(0); const h = host(); if (h.ready) h.ready(); } else $("start").hidden = false;
  requestAnimationFrame(frame);
})();
function simFor(sec, inp) { const h = 1 / 240; for (let i = 0; i < sec * 240; i++) { player.lastInp = inp; if (inp.crouch) player.charge += h; player.step(h, inp); locals.forEach((L) => L.R.step(h, npcInput(L))); if (state.combo.active && player.state === "ground") { state.combo.landT += h; if (state.combo.landT > 0.9) bankCombo(); } } }
function markSpeed() { document.querySelectorAll(".spd").forEach((b) => { const on = b.dataset.m === speedMode; b.style.outline = on ? "2px solid var(--gold)" : "none"; b.style.fontWeight = on ? "800" : "500"; }); }
document.querySelectorAll(".spd").forEach((b) => b.addEventListener("click", () => { speedMode = b.dataset.m; markSpeed(); saveStats(); }));
markSpeed();

/* ================= GLOWFIN LOBBY HOOKUP ================= */
// ---- other people in the park: the same Boardwalk Toy Blocks people, riding a board, with their name over their head ----
const OTHERS = new Map();
function nameTag(name, col) { const c = document.createElement("canvas"); c.width = 512; c.height = 96; const g = c.getContext("2d"); g.font = `700 46px ${FONT}`; const w = Math.min(500, g.measureText(name).width + 48);
  g.fillStyle = "rgba(7,8,26,.82)"; g.beginPath(); if (g.roundRect) g.roundRect(256 - w / 2, 8, w, 80, 40); else g.rect(256 - w / 2, 8, w, 80); g.fill(); g.strokeStyle = col; g.lineWidth = 5; g.stroke(); g.fillStyle = "#ffffff"; g.textAlign = "center"; g.textBaseline = "middle"; g.fillText(name, 256, 50);
  const t = new T.CanvasTexture(c); t.encoding = T.sRGBEncoding; const s = new T.Sprite(new T.SpriteMaterial({ map: t, transparent: true, depthWrite: false })); s.scale.set(1.1, 0.21, 1); return s; }
{ const warm = nameTag("Glowfin", "#3FE0E8"); warm.position.set(0, -6, 0); scene.add(warm); } // under the ground: builds the name tag shader while loading
const H_OFF = 3; // Tower keeps heights from 0 up, and the bowl floor is 2.3 m down, so heights travel 3 m higher
function setPeople(list) {
  const seen = new Set();
  (list || []).forEach((p) => {
    if (!p || p.id == null) return; const id = String(p.id); seen.add(id);
    const col = /^#[0-9a-f]{6}$/i.test(p.color || "") ? p.color : "#7AA7FF", nm = String(p.name || "Someone").slice(0, 18);
    let o = OTHERS.get(id);
    if (o && (o.color !== col || o.name !== nm)) { scene.remove(o.g); OTHERS.delete(id); o = null; }
    if (!o) { const g = new T.Group(), body = friend(col, 1); body.rotation.y = Math.PI / 2; body.position.y = 0.1; g.add(body);
      const deck = new T.Mesh(new T.BoxGeometry(0.21, 0.04, 0.8), new T.MeshStandardMaterial({ color: col, roughness: 0.5 })); deck.position.y = 0.08; g.add(deck);
      const tag = nameTag(nm, col); tag.position.y = 2.25; g.add(tag); g.traverse((m) => { if (m.isMesh) m.castShadow = true; }); scene.add(g);
      o = { g, body, name: nm, color: col, x: +p.x || 0, z: +p.z || 0, y: (+p.h || 0) - H_OFF, yaw: +p.yaw || 0 }; OTHERS.set(id, o); }
    o.tx = +p.x || 0; o.tz = +p.z || 0; o.ty = (+p.h || 0) - H_OFF; o.tyaw = +p.yaw || 0; o.cr = !!p.cr; o.act = p.act || "";
  });
  OTHERS.forEach((o, id) => { if (!seen.has(id)) { scene.remove(o.g); OTHERS.delete(id); } });
}
function peopleFrame(dt) {
  const k = Math.min(1, dt * 8), t = performance.now() / 1000;
  OTHERS.forEach((o) => {
    o.x += (o.tx - o.x) * k; o.z += (o.tz - o.z) * k; o.y += (o.ty - o.y) * k;
    let d = o.tyaw - o.yaw; d = Math.atan2(Math.sin(d), Math.cos(d)); o.yaw += d * k;
    o.g.position.set(o.x, Math.max(o.y, hAt(o.x, o.z) - 0.05), o.z); o.g.rotation.y = o.yaw;
    const L = o.body.userData.limbs; if (!L) return;
    if (o.act === "wave" || o.act === "clap" || o.act === "laugh") poseCheer(o.body, t);
    else { const s = o.cr ? 0.55 : 0.22; L.legs[0].rotation.z = s; L.legs[1].rotation.z = -s; L.arms[0].rotation.z = 0.42; L.arms[1].rotation.z = -0.42; L.legs.forEach((l) => (l.rotation.x = 0)); L.arms.forEach((a) => (a.rotation.x = 0)); }
  });
}
window.SK_ON_EXIT = () => { const h = host(); player.place(-52, 4.2, Math.PI / 2); if (h.go) h.go("boardwalk"); else toast("This gate goes back to the Boardwalk in the Glowfin Lobby."); };

// ---- what the Lobby page calls ----
window.GF_SKATE = {
  me: () => ({ x: +player.p.x.toFixed(3), z: +player.p.z.toFixed(3), yaw: +heading(player.f.x, player.f.z).toFixed(3), h: +Math.max(0, player.p.y + H_OFF).toFixed(2), cr: player.crouch > 0.5 ? 1 : 0, sit: -1 }),
  setPeople,
  onFull() {},
  setGame() {}, hint() {}, // Hide and seek and Tag are played in the Cinema
  arrive() { player.place(-52, 4.2, Math.PI / 2); state.combo = { names: [], base: 0, mult: 0, landT: 0, active: false }; camYaw = Math.PI; },
  begin() { awake = true; try { window.focus(); } catch (e) {} resume(); kick(); },
  letGo() { awake = false; running = false; for (const k in keys) keys[k] = false; if (audio.ctx && audio.ctx.state === "running") audio.ctx.suspend().catch(() => {}); },
  setFast(fast) { PR.max = fast ? 1 : Math.min(window.devicePixelRatio || 1, 1.5); PR.cur = PR.max; renderer.setPixelRatio(PR.cur); resize(); },
  quiet() { audio.on = false; if (audio.ctx) audio.ctx.suspend().catch(() => {}); },
};
window.SK = { OTHERS, inLot, exitPark, setSpeed: (m) => { speedMode = m; }, simFor, player, locals, hAt, state, keys, BOWL, LINES, resume, camera, renderer, scene };
