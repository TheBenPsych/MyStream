/* Glowfin Lobby: Bayside Bowl (see web/bowl.html). Made from the design demo by tools/build_web.py.
   First part: the lane physics (one cannon.js world per lane, vendor/cannon.min.js). Second part: the alley. */
/* global CANNON */
// Bayside Bowl lane physics: one small cannon.js world per lane, so idle lanes cost nothing.
// Units are metres, kilograms and seconds. Lane frame: x across (0 = middle of the lane),
// y up (0 = lane surface), z along the lane (0 = foul line, the pins are at z = -18.29 and further).
(function (root) {
  "use strict";
  const BOWL = {
    LANE_HALF: 0.527,        // 41.5 inch lane
    GUTTER: 0.235,           // gutter width
    HEAD_PIN: -18.29,        // 60 feet from the foul line to the head pin
    PIN_GAP: 0.3048,         // 12 inches between pin centres
    PIT: -19.55,             // end of the pin deck
    BALL_R: 0.1085,          // 8.5 inch ball
    BALL_K: 0.39,            // how a ball's weight sits: a real ball with its core is about 0.39 m R^2
    PIN_H: 0.381,            // 15 inch pin
    PIN_MASS: 1.55,          // real pins weigh 1.53 to 1.64 kg
    PIN_COM: 0.147,          // and balance 5.8 inches above the base
    PIN_I: [0.0128, 0.0019], // how hard a pin is to tip over / to spin on its long axis (from the real pin shape)
    // the ball and the lane: friction on the oil, on the dry back end, and where the oil ends
    MU_OIL: 0.012, MU_EDGE: 0.02, MU_DRY: 0.32, OIL_END: 14.6, OIL_BLEND: 1.6, // a house shot: about 46 feet of oil
    FWD: 0.55,               // forward roll at release, as a share of a full roll (the rest is skid)
    SIDE: 28                 // side rotation of a full hook (rad/s); with the forward roll that is about 300 rpm
  };
  // the pin's shape, from the real pin drawing: [height of the centre above the base, radius]
  BOWL.PIN_SHAPE = [[0.06, 0.05], [0.114, 0.0605], [0.168, 0.053], [0.205, 0.038], [0.24, 0.0235], [0.285, 0.028], [0.343, 0.032]];
  // how slippery the lane is at a spot: oil in the front (a little less out by the edges), dry after the oil ends
  BOWL.mu = function (x, d) { // d = metres past the foul line
    const k = Math.max(0, Math.min(1, (d - BOWL.OIL_END + BOWL.OIL_BLEND / 2) / BOWL.OIL_BLEND)), e = Math.min(1, Math.abs(x) / BOWL.LANE_HALF);
    const oil = BOWL.MU_OIL + BOWL.MU_EDGE * e * e;
    return oil + (BOWL.MU_DRY - oil) * k * k * (3 - 2 * k);
  };
  // the spin the ball leaves the hand with: some forward roll plus side roll, turned the way it is thrown
  BOWL.release = function (ang, speed, spin) {
    const R = BOWL.BALL_R, f = BOWL.FWD * speed / R, sd = spin * BOWL.SIDE, c = Math.cos(ang), s = Math.sin(ang);
    return [-c * f - s * sd, 0, -s * f + c * sd]; // roll axis (-cos, 0, -sin) and side axis (-sin, 0, cos)
  };
  // one small time step of lane friction on a ball touching the lane. st = {vx, vz, wx, wz}. k = I / (m R^2)
  BOWL.rub = function (st, x, d, dt, k) {
    const R = BOWL.BALL_R, sx = st.vx + st.wz * R, sz = st.vz - st.wx * R, sl = Math.hypot(sx, sz);
    if (sl < 1e-6) return;
    const kk = 1 + 1 / k, need = sl / kk, can = BOWL.mu(x, d) * 9.81 * dt, dv = Math.min(need, can) / sl; // stop exactly at rolling
    const dvx = -sx * dv, dvz = -sz * dv;
    st.vx += dvx; st.vz += dvz; st.wx += -dvz / (k * R); st.wz += dvx / (k * R);
  };
  BOWL.STEP = 1 / 240;
  BOWL.ROW_GAP = BOWL.PIN_GAP * Math.sin(Math.PI / 3);
  // pin spots 1..10 in the usual order: 1 / 2 3 / 4 5 6 / 7 8 9 10
  BOWL.SPOTS = [];
  for (let r = 0; r < 4; r++) for (let i = 0; i <= r; i++) BOWL.SPOTS.push([(i - r / 2) * BOWL.PIN_GAP, BOWL.HEAD_PIN - r * BOWL.ROW_GAP]);
  // the usual numbering goes left to right in each row as the bowler sees it
  // row 2: 2 (left) 3 (right); row 3: 4 5 6; row 4: 7 8 9 10 - our loop gives exactly that order.

  BOWL.makeLane = function (C) {
    const W = new C.World();
    W.gravity.set(0, -9.81, 0);
    W.broadphase = new C.NaiveBroadphase();
    W.solver.iterations = 14;
    W.allowSleep = true;
    W.quatNormalizeFast = false;
    const mLane = new C.Material("lane"), mBall = new C.Material("ball"), mPin = new C.Material("pin"), mWall = new C.Material("wall");
    const cm = (a, b, f, r) => W.addContactMaterial(new C.ContactMaterial(a, b, { friction: f, restitution: r, contactEquationStiffness: 1e8, contactEquationRelaxation: 3 }));
    cm(mBall, mLane, 0, 0.05); // the lane's grip on the ball is worked out by BOWL.rub, so the aim line can show it exactly
    const T = BOWL.TUNE || {};
    // real numbers: a pin bounces off a ball with 0.64 to 0.76 of its speed (USBC test), less off another pin
    cm(mBall, mPin, T.bpF ?? 0.14, T.bpR ?? 0.72);
    cm(mPin, mPin, T.ppF ?? 0.16, T.ppR ?? 0.55);
    cm(mPin, mLane, T.plF ?? 0.22, T.plR ?? 0.3);
    cm(mPin, mWall, 0.2, T.pwR ?? 0.62);
    cm(mBall, mWall, 0.1, 0.3);

    const statics = [];
    const sbox = (hx, hy, hz, x, y, z, mat) => { const b = new C.Body({ mass: 0, material: mat }); b.addShape(new C.Box(new C.Vec3(hx, hy, hz))); b.position.set(x, y, z); W.addBody(b); statics.push(b); return b; };
    const L = BOWL.LANE_HALF, G = BOWL.GUTTER;
    // lane bed (top at y = 0), from just behind the foul line to the end of the pin deck
    sbox(L, 0.1, (0.6 - BOWL.PIT) / 2, 0, -0.1, (0.6 + BOWL.PIT) / 2, mLane);
    // gutters, 9 cm lower, on both sides; then a low divider
    [-1, 1].forEach((s) => {
      sbox(G / 2, 0.1, (0.6 - BOWL.PIT) / 2, s * (L + G / 2), -0.19, (0.6 + BOWL.PIT) / 2, mLane);
      sbox(0.03, 0.12, (0.6 + 17.2) / 2, s * (L + G + 0.03), 0.0, (0.6 - 17.2) / 2, mWall);
      // kickbacks: tall side walls around the pin deck that pins bounce off
      sbox(0.03, 0.5, 1.6, s * (L + G + 0.03), 0.38, -18.9, mWall);
    });
    // the pit behind the deck, and the cushion curtain at the back
    sbox(L + G + 0.06, 0.1, 0.6, 0, -0.55, BOWL.PIT - 0.6, mLane);
    sbox(L + G + 0.06, 0.6, 0.05, 0, 0.1, BOWL.PIT - 0.95, mWall);

    // the real pin's balance (cannon would guess it from a box around the pin)
    function pinMass(b) {
      b.mass = BOWL.PIN_MASS; b.updateMassProperties();
      const [I1, I2] = BOWL.PIN_I; b.inertia.set(I1, I2, I1); b.invInertia.set(1 / I1, 1 / I2, 1 / I1); b.updateInertiaWorld(true);
    }
    // ---- pins ----
    const pins = BOWL.SPOTS.map((sp, i) => {
      const b = new C.Body({ mass: BOWL.PIN_MASS, material: mPin, linearDamping: T.pLD ?? 0.01, angularDamping: T.pAD ?? 0.03, sleepSpeedLimit: 0.06, sleepTimeLimit: 0.6 });
      const c = BOWL.PIN_COM;
      b.addShape(new C.Box(new C.Vec3(0.021, 0.012, 0.021)), new C.Vec3(0, 0.012 - c, 0));   // flat base, 2 inches across
      BOWL.PIN_SHAPE.forEach(([h, r]) => b.addShape(new C.Sphere(r * (T.fat ?? 1)), new C.Vec3(0, h - c, 0))); // body, belly, neck, head
      pinMass(b);
      W.addBody(b);
      return { b, n: i + 1, spot: sp, up: true, gone: false };
    });

    // ---- ball ----
    const ball = new C.Body({ mass: 6.8, material: mBall, linearDamping: 0, angularDamping: 0, allowSleep: false });
    ball.addShape(new C.Sphere(BOWL.BALL_R));
    W.addBody(ball);

    const lane = { W, pins, ball, state: "idle", t: 0, spin: 0, gutter: false, passedT: 0, events: [], bumpers: false, hitPins: false };

    const upY = (b) => { const q = b.quaternion; return 1 - 2 * (q.x * q.x + q.z * q.z); };
    lane.isDown = (p) => p.gone || upY(p.b) < 0.8 || p.b.position.y < BOWL.PIN_COM - 0.06 || p.b.position.z < BOWL.PIT - 0.05 || Math.abs(p.b.position.x) > L + 0.02;

    function park(p) { p.b.position.set(p.spot[0], -5, p.spot[1]); p.b.velocity.setZero(); p.b.angularVelocity.setZero(); p.b.type = C.Body.STATIC; p.b.mass = 0; p.b.updateMassProperties(); p.b.collisionResponse = false; p.b.sleep(); }
    function place(p, x, z) {
      p.b.type = C.Body.DYNAMIC; pinMass(p.b); p.b.collisionResponse = true;
      p.b.position.set(x, BOWL.PIN_COM + 0.0005, z); p.b.quaternion.set(0, 0, 0, 1); p.b.velocity.setZero(); p.b.angularVelocity.setZero(); p.b.sleep();
      p.up = true; p.gone = false;
    }
    // a full rack: all ten pins on their spots
    lane.rack = () => { pins.forEach((p) => place(p, p.spot[0], p.spot[1])); lane.hideBall(); lane.state = "idle"; };
    // after a first ball: pins knocked down are swept away, standing pins go back on their spots
    lane.sweep = () => { pins.forEach((p) => { if (p.gone || lane.isDown(p)) { p.gone = true; p.up = false; park(p); } else place(p, p.spot[0], p.spot[1]); }); lane.hideBall(); lane.state = "idle"; };
    // set an exact leave (for tests and spare practice): list of standing pin numbers
    lane.setLeave = (nums) => { pins.forEach((p) => { if (nums.includes(p.n)) place(p, p.spot[0], p.spot[1]); else { p.gone = true; p.up = false; park(p); } }); };
    lane.hideBall = () => { ball.position.set(0, -3, 2); ball.velocity.setZero(); ball.angularVelocity.setZero(); ball.collisionResponse = false; ball.type = C.Body.STATIC; ball.mass = 0; ball.updateMassProperties(); };
    lane.standing = () => pins.filter((p) => !p.gone && !lane.isDown(p)).map((p) => p.n);
    lane.upBefore = [];

    // roll: x = where the ball leaves your hand, ang = direction (radians, + = to the right),
    // speed in m/s, spin -1..1 (+ hooks right to left like a right-hander's hook), kg = ball weight
    lane.roll = (x, ang, speed, spin, kg) => {
      lane.upBefore = lane.standing();
      ball.type = C.Body.DYNAMIC; ball.mass = kg || 6.8; ball.updateMassProperties(); ball.collisionResponse = true;
      { const I = BOWL.BALL_K * ball.mass * BOWL.BALL_R * BOWL.BALL_R; ball.inertia.set(I, I, I); ball.invInertia.set(1 / I, 1 / I, 1 / I); ball.updateInertiaWorld(true); } // a real ball, not a box
      ball.position.set(x, BOWL.BALL_R + 0.002, -0.05);
      ball.velocity.set(Math.sin(ang) * speed, 0, -Math.cos(ang) * speed);
      const w = BOWL.release(ang, speed, spin || 0); ball.angularVelocity.set(w[0], w[1], w[2]); // part rolling, part skidding, plus side roll
      ball.quaternion.set(0, 0, 0, 1);
      lane.spin = Math.max(-1, Math.min(1, spin || 0)); lane.gutter = false; lane.state = "rolling"; lane.t = 0; lane.passedT = 0; lane.hitPins = false;
      pins.forEach((p) => p.b.wakeUp && !p.gone && p.b.wakeUp());
    };

    const STEP = BOWL.STEP, RS = {};
    let acc = 0;
    lane.step = (dt) => {
      if (lane.state === "idle") return;
      acc += Math.min(dt, 0.05);
      while (acc >= STEP) { acc -= STEP; sub(); }
    };
    function sub() {
      lane.t += STEP;
      const p = ball.position, v = ball.velocity;
      if (ball.type === C.Body.DYNAMIC) {
        // the lane's grip: the ball skids on the oil, starts to hook where the lane gets dry, then rolls
        if (!lane.gutter && p.y < BOWL.BALL_R + 0.004 && Math.abs(p.x) < L && p.z > BOWL.PIT) {
          const w = ball.angularVelocity; RS.vx = v.x; RS.vz = v.z; RS.wx = w.x; RS.wz = w.z;
          BOWL.rub(RS, p.x, -p.z, STEP, BOWL.BALL_K);
          v.x = RS.vx; v.z = RS.vz; w.x = RS.wx; w.z = RS.wz;
        }
        // bumpers: soft rails over the gutters for kids
        if (lane.bumpers && p.z > BOWL.HEAD_PIN + 0.2 && Math.abs(p.x) > L - BOWL.BALL_R) { p.x = Math.sign(p.x) * (L - BOWL.BALL_R); v.x = -v.x * 0.55; lane.events.push(["bump"]); }
        if (!lane.gutter && Math.abs(p.x) > L + 0.01 && p.z > BOWL.HEAD_PIN + 0.1) { lane.gutter = true; lane.events.push(["gutter"]); }
        if (lane.gutter) { // a ball in the gutter runs straight along it
          v.x = (Math.sign(p.x) * (L + BOWL.GUTTER / 2) - p.x) * 6; }
        if (!lane.hitPins && p.z < BOWL.HEAD_PIN + 0.25) lane.hitPins = true;
      }
      W.step(STEP);
      if (lane.state === "rolling" && (p.z < BOWL.PIT - 0.4 || p.y < -0.3 || (lane.t > 1 && v.length() < 0.15))) { lane.state = "settling"; lane.passedT = 0; lane.events.push(["pit"]); }
      if (lane.state === "settling") {
        lane.passedT += STEP;
        const moving = pins.some((q) => !q.gone && q.b.velocity.length() + q.b.angularVelocity.length() * 0.1 > 0.05 && q.b.position.y > -0.3);
        if ((lane.passedT > 1.2 && !moving) || lane.passedT > 4.0) { lane.state = "done"; lane.events.push(["done", lane.standing()]); }
      }
      if (lane.t > 14 && lane.state !== "done") { lane.state = "done"; lane.events.push(["done", lane.standing()]); }
    }
    lane.rack();
    return lane;
  };

  // ---- scoring (ten-pin rules, ten frames, bonus balls in the tenth) ----
  // rolls: list of pins knocked down by each ball. Returns frames [{marks:[..], total|null}]
  BOWL.score = function (rolls) {
    const F = []; let i = 0, run = 0;
    for (let f = 0; f < 10; f++) {
      const fr = { marks: [], total: null };
      if (f < 9) {
        if (i >= rolls.length) { F.push(fr); continue; }
        if (rolls[i] === 10) { fr.marks = ["X"]; if (rolls.length > i + 2) { run += 10 + rolls[i + 1] + rolls[i + 2]; fr.total = run; } i += 1; }
        else {
          fr.marks = [rolls[i] === 0 ? "-" : String(rolls[i])];
          if (i + 1 < rolls.length) {
            const s = rolls[i] + rolls[i + 1];
            fr.marks.push(s === 10 ? "/" : rolls[i + 1] === 0 ? "-" : String(rolls[i + 1]));
            if (s === 10) { if (rolls.length > i + 2) { run += 10 + rolls[i + 2]; fr.total = run; } }
            else { run += s; fr.total = run; }
          }
          i += 2;
        }
      } else {
        const a = rolls[i], b = rolls[i + 1], c = rolls[i + 2];
        if (a != null) fr.marks.push(a === 10 ? "X" : a === 0 ? "-" : String(a));
        if (b != null) fr.marks.push(a === 10 ? (b === 10 ? "X" : b === 0 ? "-" : String(b)) : (a + b === 10 ? "/" : b === 0 ? "-" : String(b)));
        if (c != null) fr.marks.push((a === 10 && b !== 10) ? (b + c === 10 ? "/" : c === 0 ? "-" : String(c)) : (c === 10 ? "X" : c === 0 ? "-" : String(c)));
        const need = (a === 10 || (a + b === 10)) ? 3 : 2;
        if (rolls.length - i >= need) { run += a + (b || 0) + (need === 3 ? c : 0); fr.total = run; }
        i += 3;
      }
      F.push(fr);
    }
    return F;
  };
  // where a player is in their game: which frame, which ball, how many pins stand now, and if the game is over
  BOWL.where = function (rolls) {
    let i = 0;
    for (let f = 0; f < 9; f++) {
      if (i >= rolls.length) return { frame: f, ball: 0, fresh: true, over: false };
      if (rolls[i] === 10) { i++; continue; }
      if (i + 1 >= rolls.length) return { frame: f, ball: 1, fresh: false, pinsLeft: 10 - rolls[i], over: false };
      i += 2;
    }
    const t = rolls.slice(i);
    if (t.length === 0) return { frame: 9, ball: 0, fresh: true, over: false };
    if (t.length === 1) return t[0] === 10 ? { frame: 9, ball: 1, fresh: true, over: false } : { frame: 9, ball: 1, fresh: false, pinsLeft: 10 - t[0], over: false };
    if (t.length === 2) {
      if (t[0] === 10) return t[1] === 10 ? { frame: 9, ball: 2, fresh: true, over: false } : { frame: 9, ball: 2, fresh: false, pinsLeft: 10 - t[1], over: false };
      if (t[0] + t[1] === 10) return { frame: 9, ball: 2, fresh: true, over: false };
      return { over: true, frame: 9 };
    }
    return { over: true, frame: 9 };
  };
  BOWL.total = (rolls) => { const F = BOWL.score(rolls); let t = 0; F.forEach((f) => { if (f.total != null) t = f.total; }); return t; };


  // ---- computer bowlers: aim for the pocket on a full rack, or at the pins left for a spare ----
  // the ball's whole path down the lane, worked out with exactly the same lane grip as the real roll (no pins).
  // Gives x every 0.25 m, from the foul line to the head pin.
  const PC = new Map();
  BOWL.predict = function (bx, ang, speed, spin) {
    const key = bx.toFixed(4) + "|" + ang.toFixed(5) + "|" + speed.toFixed(3) + "|" + spin.toFixed(3);
    let r = PC.get(key); if (r) return r;
    const w = BOWL.release(ang, speed, spin), st = { vx: Math.sin(ang) * speed, vz: -Math.cos(ang) * speed, wx: w[0], wz: w[2] };
    const D = -BOWL.HEAD_PIN, dt = BOWL.STEP, xs = [bx]; let x = bx, d = 0.05, t = 0, next = 0.25, px = x, pd = d;
    while (d < D + 0.3 && t < 8) {
      if (Math.abs(x) < BOWL.LANE_HALF) BOWL.rub(st, x, d, dt, BOWL.BALL_K);
      px = x; pd = d; x += st.vx * dt; d -= st.vz * dt; t += dt;
      while (d >= next && next <= D + 0.25) { xs.push(px + (x - px) * (next - pd) / (d - pd)); next += 0.25; }
      if (st.vz > -0.2) break;
    }
    while (xs.length < (D + 0.25) / 0.25 + 1) xs.push(xs[xs.length - 1]);
    const sp = Math.hypot(st.vx, st.vz);
    r = { xs, speed: sp, angle: Math.atan2(-st.vx, -st.vz) };
    if (PC.size > 400) PC.clear(); PC.set(key, r); return r;
  };
  BOWL.where2x = function (bx, ang, speed, spin, z) {
    z = z == null ? -BOWL.HEAD_PIN : z; const xs = BOWL.predict(bx, ang, speed, spin).xs, f = Math.max(0, z) / 0.25, i = Math.min(xs.length - 2, Math.floor(f));
    return xs[i] + (xs[i + 1] - xs[i]) * (f - i);
  };
  BOWL.hookShift = (speed, spin) => BOWL.where2x(0, 0, speed, spin) - BOWL.where2x(0, 0, speed, 0);
  // find where to stand and which way to throw so the ball reaches target x at the head pin, never going wider than edge on the way
  // find where to stand and which way to throw so the ball reaches target x at the head pin, never going wider than edge
  // on the way; with a hook, the widest point (the breakpoint) should come about 12 to 14 m down, like a real bowler's line
  BOWL.line = function (target, speed, spin, hand, edge) {
    const D = -BOWL.HEAD_PIN; let best = null; edge = edge || 0.4; const hook = Math.abs(spin) > 0.12, sd = Math.sign(spin) || hand;
    for (let bx = -0.42; bx <= 0.4201; bx += 0.03) {
      let tan = (target - bx) / D;
      for (let it = 0; it < 3; it++) tan += (target - BOWL.where2x(bx, Math.atan(tan), speed, spin)) / D;
      const xs = BOWL.predict(bx, Math.atan(tan), speed, spin).xs; let mx = -9, mn = 9, bp = 0;
      xs.forEach((x, i) => { if (sd * x > (sd > 0 ? mx : -mn)) bp = i * 0.25; mx = Math.max(mx, x); mn = Math.min(mn, x); });
      const ok = Math.max(mx, -mn) <= edge;
      const score = (ok ? 0 : 10) + (hook ? Math.abs(bp - 13) * 0.08 + Math.abs(bx - sd * 0.12) * 0.3 : Math.abs(bx - target) * 0.5);
      if (!best || score < best.score) best = { bx, tan, score, bp };
    }
    return best;
  };
  BOWL.plan = function (standing, skill, hand, r) {
    r = r || Math.random; const g = () => { let s = 0; for (let k = 0; k < 4; k++) s += r(); return (s - 2) / 1.15; }; // about a normal curve
    const full = standing.length === 10;
    const speed = 7.0 + skill * 1.6 + g() * 0.35;
    let spin, target;
    if (full) { spin = hand * (0.3 + skill * 0.6); target = hand * 0.06; }
    else {
      const pins = BOWL.SPOTS.map((s, i) => ({ n: i + 1, x: s[0], z: s[1] })).filter((p) => standing.includes(p.n));
      const front = pins.reduce((a, b) => (b.z > a.z ? b : a)), mean = pins.reduce((a, b) => a + b.x, 0) / pins.length;
      target = front.x * 0.6 + mean * 0.4; spin = hand * 0.15 * skill;
    }
    const ln = BOWL.line(target, speed, spin, hand, full ? 0.36 : 0.42), bx = ln.bx, tan = ln.tan;
    const miss = g() * (0.02 + 0.3 * (1 - skill));
    return { x: Math.max(-0.45, Math.min(0.45, bx)), ang: Math.atan(tan + miss / -BOWL.HEAD_PIN), speed, spin };
  };

  root.BOWL = BOWL;
})(typeof window !== "undefined" ? window : globalThis);
"use strict";
(() => {
  const T = THREE, C = CANNON, BOWL = window.BOWL, $ = (s) => document.querySelector(s);
  const FONT = '"Glowfin Lexend", system-ui, sans-serif';
  // In the Lobby this page sits in a frame; GF_BOWL_HOST is the Lobby page (doors, chat, emotes, your saved bowling)
  const host = () => { try { return (window.parent !== window && window.parent.GF_BOWL_HOST) || {}; } catch (e) { return {}; } };
  const IN_LOBBY = !!host().ready; if (IN_LOBBY) document.body.classList.add("lobby");
  const cv = $("#c");
  if (!window.WebGLRenderingContext) { $("#ldT").textContent = "This demo needs a browser with 3D turned on."; return; }
  const R = new T.WebGLRenderer({ canvas: cv, antialias: true, powerPreference: "high-performance" });
  R.setPixelRatio(Math.min(devicePixelRatio || 1, 1.5)); R.outputEncoding = T.sRGBEncoding; R.toneMapping = T.ACESFilmicToneMapping; R.toneMappingExposure = 0.82;
  const S = new T.Scene(); S.background = new T.Color("#081820"); S.fog = new T.Fog("#081820", 30, 60);
  const cam = new T.PerspectiveCamera(66, 1, 0.03, 90); cam.rotation.order = "YXZ"; S.add(cam);
  const resize = () => { R.setSize(innerWidth, innerHeight, false); cam.aspect = innerWidth / innerHeight; cam.updateProjectionMatrix(); };
  addEventListener("resize", resize); resize();

  // ---------- little helpers ----------
  const tex = (w, h, draw, rep) => { const c = document.createElement("canvas"); c.width = w; c.height = h; const g = c.getContext("2d"); draw(g, w, h); const t = new T.CanvasTexture(c); t.encoding = T.sRGBEncoding; t.anisotropy = 8; if (rep) { t.wrapS = t.wrapT = T.RepeatWrapping; t.repeat.set(rep[0], rep[1]); } t.userData = { c, g }; return t; };
  // quality pass (2026-12-15): every surface is a physically based material lit by a soft reflection of the hall
  const lam = (c, e) => new T.MeshStandardMaterial({ color: c, emissive: e || "#000000", roughness: 0.85, metalness: 0, envMapIntensity: 0.55 });
  const isGrey = (c) => { const k = new T.Color(c); return Math.abs(k.r - k.g) < 0.05 && Math.abs(k.g - k.b) < 0.06 && k.r > 0.55; };
  const phong = (c, sh, e) => { sh = sh || 60; const metal = sh >= 80 && isGrey(c); return new T.MeshStandardMaterial({ color: c, emissive: e || "#000000", roughness: metal ? 0.28 : Math.max(0.18, Math.min(0.8, 1 - sh / 120)), metalness: metal ? 0.9 : 0, envMapIntensity: metal ? 1.1 : 0.8 }); };
  const gloss = (o) => new T.MeshPhysicalMaterial(Object.assign({ roughness: 0.25, clearcoat: 1, clearcoatRoughness: 0.05, envMapIntensity: 1 }, o));
  // the reflection the shiny things see: a dark room with the long light strips over the lanes and warm lamps by the concourse
  { const E = new T.Scene(), room = new T.Mesh(new T.BoxGeometry(40, 8, 50), new T.MeshBasicMaterial({ color: "#0c1e24", side: T.BackSide })); room.position.set(0, 3, -4); E.add(room);
    const lite = (c, k) => new T.MeshBasicMaterial({ color: new T.Color(c).multiplyScalar(k) });
    for (let i = -4; i <= 4; i++) { const m = new T.Mesh(new T.BoxGeometry(0.25, 0.05, 22), lite("#fff4e2", 3.2)); m.position.set(i * 1.72, 6.9, -9); E.add(m); }
    [[-12, 4, 6, "#ffcf98"], [12, 4, 6, "#a8fff0"], [0, 4, 20, "#ffe6c0"], [0, 2.4, -28, "#ff8a6a"]].forEach(([x, y, z, c]) => { const m = new T.Mesh(new T.BoxGeometry(x ? 0.2 : 14, 2.4, x ? 14 : 0.2), lite(c, 1.3)); m.position.set(x, y, z); E.add(m); });
    const floor = new T.Mesh(new T.PlaneGeometry(40, 50), new T.MeshBasicMaterial({ color: "#5a3e28" })); floor.rotation.x = -Math.PI / 2; floor.position.set(0, -0.99, -4); E.add(floor);
    const pm = new T.PMREMGenerator(R); S.environment = pm.fromScene(E, 0.02).texture; pm.dispose(); }
  const glow = (c) => new T.MeshBasicMaterial({ color: c, toneMapped: false });
  const add = (m, x, y, z, p) => { m.position.set(x, y, z); (p || S).add(m); return m; };
  const box = (w, h, d, mat, x, y, z, p) => add(new T.Mesh(new T.BoxGeometry(w, h, d), mat), x, y, z, p);
  const cyl = (rt, rb, h, mat, x, y, z, seg, p) => add(new T.Mesh(new T.CylinderGeometry(rt, rb, h, seg || 16), mat), x, y, z, p);
  const textTex = (lines, o = {}) => tex(o.w || 512, o.h || 128, (g, w, h) => {
    if (o.bg) { g.fillStyle = o.bg; g.fillRect(0, 0, w, h); }
    if (o.border) { g.strokeStyle = o.border; g.lineWidth = o.bw || 8; g.strokeRect(g.lineWidth / 2, g.lineWidth / 2, w - g.lineWidth, h - g.lineWidth); }
    g.textAlign = "center"; g.textBaseline = "middle";
    lines.forEach(([s, size, col, wt, y, gl]) => { g.font = `${wt || 700} ${size}px ${FONT}`; if (gl) { g.shadowColor = gl; g.shadowBlur = size * 0.35; } g.fillStyle = col; g.fillText(s, w / 2, h * y); g.shadowBlur = 0; });
  });
  const sign = (lines, w, h, o, x, y, z, ry, p) => { const t = textTex(lines, o); const m = new T.Mesh(new T.PlaneGeometry(w, h), new T.MeshBasicMaterial({ map: t, transparent: !o.bg, toneMapped: false, depthWrite: !!o.bg })); m.rotation.y = ry || 0; return add(m, x, y, z, p); };
  const COLL = []; // [x1, z1, x2, z2] blocks for walking
  const block = (x1, z1, x2, z2) => COLL.push([Math.min(x1, x2), Math.min(z1, z2), Math.max(x1, x2), Math.max(z1, z2)]);
  const USE = []; // things you can press E at: {x, z, r, label, act}
  const COSMIC = { on: false, lights: [], glow: [], show: [], hide: [] }; // cosmic bowling: lights down, blacklight on
  let seedN = 17; const rnd = () => ((seedN = (seedN * 16807) % 2147483647) - 1) / 2147483646;

  // ---------- sounds (made on the fly, no files) ----------
  let AC = null, MUTED = false; const audio = () => { if (MUTED) return null; if (!AC) try { AC = new (window.AudioContext || window.webkitAudioContext)(); } catch (e) {} return AC; };
  const beep = (f, d, type, vol, slide) => { const a = AC; if (!a) return; const o = a.createOscillator(), g = a.createGain(); o.type = type || "sine"; o.frequency.value = f; if (slide) o.frequency.exponentialRampToValueAtTime(slide, a.currentTime + d); g.gain.value = vol || 0.08; g.gain.exponentialRampToValueAtTime(0.0001, a.currentTime + d); o.connect(g).connect(a.destination); o.start(); o.stop(a.currentTime + d); };
  let NOISE = null; const noiseBuf = () => { if (!NOISE && AC) { NOISE = AC.createBuffer(1, AC.sampleRate * 2, AC.sampleRate); const d = NOISE.getChannelData(0); for (let i = 0; i < d.length; i++) d[i] = Math.random() * 2 - 1; } return NOISE; };
  const hiss = (d, vol, f0, f1, q) => { const a = AC; if (!a) return; const n = a.createBufferSource(); n.buffer = noiseBuf(); const f = a.createBiquadFilter(); f.type = "bandpass"; f.frequency.value = f0; f.Q.value = q || 1; if (f1) f.frequency.exponentialRampToValueAtTime(f1, a.currentTime + d); const g = a.createGain(); g.gain.value = vol; g.gain.exponentialRampToValueAtTime(0.0001, a.currentTime + d); n.connect(f).connect(g).connect(a.destination); n.start(); n.stop(a.currentTime + d); };
  // the pin crash: a burst of wooden clacks plus a rumble, louder for more pins and closer lanes
  const crash = (n, vol) => { if (!AC || vol < 0.004) return; hiss(0.5, vol * 0.9, 900, 300, 0.7); for (let k = 0; k < Math.min(14, 2 + n * 1.4); k++) setTimeout(() => { beep(700 + Math.random() * 900, 0.05, "triangle", vol * 0.5); hiss(0.05, vol * 0.7, 2500 + Math.random() * 1500, 0, 3); }, k * (22 + Math.random() * 40)); };
  const clunk = (vol) => { if (!AC || vol < 0.004) return; beep(90, 0.18, "square", vol * 0.35, 60); hiss(0.2, vol * 0.4, 400, 200, 2); };
  const cheer = (vol, big) => { if (!AC) return; hiss(big ? 1.6 : 0.9, vol * 0.5, 1400, 900, 0.6); for (let k = 0; k < (big ? 10 : 5); k++) setTimeout(() => hiss(0.12, vol * 0.25, 2000 + Math.random() * 2000, 0, 4), 100 + k * 90); };
  // one rolling rumble per lane (the near ones are loud)
  const rollers = new Map();
  const rollSound = (key, v) => { const a = AC; if (!a) return; let r = rollers.get(key); if (!r) { const n = a.createBufferSource(); n.buffer = noiseBuf(); n.loop = true; const f = a.createBiquadFilter(); f.type = "lowpass"; f.frequency.value = 170; const g = a.createGain(); g.gain.value = 0; n.connect(f).connect(g).connect(a.destination); n.start(); r = { g, f }; rollers.set(key, r); } r.g.gain.setTargetAtTime(Math.min(0.16, v), a.currentTime, 0.05); };

  // ---------- your account: best scores, shoes, ball ----------
  // In Glowfin these are saved on Tower for your Jellyfin account (like the arcade wallet). In this demo, this browser keeps them.
  const SAVE_KEY = "bayside-bowl-demo-v1";
  const ME = { name: "You", best: 0, games: 0, strikes: 0, spares: 0, turkeys: 0, hist: [], shoes: null, lb: 12, ball: 0, mode: "walk", lane: null };
  const takeStats = (d) => { if (d && typeof d === "object") Object.assign(ME, { best: d.best | 0, games: d.games | 0, strikes: d.strikes | 0, spares: d.spares | 0, turkeys: d.turkeys | 0, hist: Array.isArray(d.hist) ? d.hist.map((x) => x | 0) : [], shoes: d.shoes == null || d.shoes < 0 ? null : d.shoes | 0, lb: Math.max(8, Math.min(16, d.lb | 0 || 12)), ball: Math.max(0, Math.min(5, d.ball | 0)) }); };
  let statsOk = !IN_LOBBY; // in the Lobby nothing is saved until Tower has answered, so empty stats never overwrite yours
  if (!IN_LOBBY) { try { takeStats(JSON.parse(localStorage.getItem(SAVE_KEY) || "null")); } catch (e) {} }
  const loadStats = (tries) => { const h = host(); if (!h.bowl) { statsOk = true; return; } Promise.resolve(h.bowl()).then((d) => { takeStats(d && d.stats); statsOk = true; if (window.BB_READY) hud(); }).catch(() => { if (tries < 5) setTimeout(() => loadStats(tries + 1), 3000 * (tries + 1)); }); };
  if (IN_LOBBY) loadStats(0);
  let saveT = 0; const save = () => { if (!statsOk) return; clearTimeout(saveT); saveT = setTimeout(() => { const s = { best: ME.best, games: ME.games, strikes: ME.strikes, spares: ME.spares, turkeys: ME.turkeys, hist: ME.hist.slice(-10), shoes: ME.shoes == null ? -1 : ME.shoes, lb: ME.lb, ball: ME.ball }; const h = host(); if (h.bowl) Promise.resolve(h.bowl(s)).catch(() => {}); else try { localStorage.setItem(SAVE_KEY, JSON.stringify(s)); } catch (e) {} const el = $("#saved"); el.classList.add("on"); setTimeout(() => el.classList.remove("on"), 1400); }, 300); };
  let toastT = 0; const toast = (s, ms) => { const el = $("#toast"); el.innerHTML = s; el.style.opacity = 1; clearTimeout(toastT); toastT = setTimeout(() => (el.style.opacity = 0), ms || 2600); };
  let bigT = 0; const big = (s, sub, ms) => { const el = $("#big"); el.innerHTML = s + (sub ? `<small>${sub}</small>` : ""); el.classList.add("on"); clearTimeout(bigT); bigT = setTimeout(() => el.classList.remove("on"), ms || 1800); };
  const SHOES = [["Classic red", "#c8302c", "#f4f1e8"], ["Navy and tan", "#22305a", "#d8b48a"], ["Mint", "#3fc8a0", "#f4f1e8"], ["Black and white", "#1d1e24", "#f4f1e8"], ["Sunset", "#ff7a3a", "#ffd25a"], ["Glow green", "#7cff5a", "#1d1e24"]];
  const BALLS = [["Bay Blue", "#1f6fd6", "#7fd8ff"], ["Coral Swirl", "#ff6a55", "#ffd0a0"], ["Kelp", "#1f8f5a", "#c8ff7a"], ["Starfish", "#9b4fd6", "#ffb0f0"], ["Gold Rush", "#d6a02a", "#fff2b0"], ["Midnight", "#1a1d3a", "#6a7aff"]];
  const hud = () => { $("#sBest").textContent = ME.best; $("#sStr").textContent = ME.strikes; $("#sShoe").textContent = ME.shoes == null ? "Own shoes" : SHOES[ME.shoes][0] + " shoes"; $("#ballT").textContent = `${ME.lb} lb ${BALLS[ME.ball][0]}`; };
  const keysFor = {
    walk: "<kbd>W A S D</kbd>walk <kbd>mouse</kbd>look <kbd>E</kbd>use",
    aim: "<kbd>A D</kbd>step <kbd>mouse</kbd>aim <kbd>Q R</kbd>curve · hold <kbd>click</kbd> + push forward, or hold <kbd>Space</kbd> · <kbd>B</kbd>bumpers · <kbd>V</kbd>lane view · <kbd>E</kbd>step away",
    watch: "<kbd>E</kbd>step away from the lane",
    card: "" };
  const setKeys = () => ($("#keys").innerHTML = keysFor[ME.mode] || "");

  // ================= THE HALL =================
  // x across (lanes 1 to 8 from left to right), z towards the front doors. Foul line at z = 0, head pins at z = -18.29.
  const HX = 11.5, ZF = 15, ZB = -21.4, HH = 5.4, NL = 8, PITCH = 1.72;
  const laneX = (i) => (i - (NL - 1) / 2) * PITCH;
  const LX = laneX(NL - 1) + 0.86; // edge of the lane block
  // carpet: deep teal with mid-century boomerangs and starbursts
  const carpet = tex(512, 512, (g) => {
    g.fillStyle = "#0c2a33"; g.fillRect(0, 0, 512, 512);
    const C2 = ["#ff6a55", "#ffd25a", "#3fe0c8", "#ff6fb5", "#7fb8ff"];
    let s = 5; const r = () => ((s = (s * 16807) % 2147483647) - 1) / 2147483646;
    for (let i = 0; i < 46; i++) { const x = r() * 512, y = r() * 512, c = C2[i % 5]; g.save(); g.translate(x, y); g.rotate(r() * 6.28); g.strokeStyle = c; g.fillStyle = c; g.lineWidth = 5; g.lineCap = "round";
      if (i % 3 === 0) { g.beginPath(); g.moveTo(-22, 8); g.quadraticCurveTo(0, -18, 22, 8); g.quadraticCurveTo(0, -6, -22, 8); g.fill(); }
      else if (i % 3 === 1) { for (let k = 0; k < 8; k++) { g.rotate(Math.PI / 4); g.beginPath(); g.moveTo(0, 3); g.lineTo(0, k % 2 ? 9 : 15); g.stroke(); } }
      else { g.beginPath(); g.arc(0, 0, 6, 0, 7); g.fill(); g.beginPath(); g.arc(0, 0, 13, 0, 7); g.lineWidth = 2; g.stroke(); }
      g.restore(); }
  }, [9, 6]);
  const floorM = new T.MeshStandardMaterial({ map: carpet, roughness: 1, envMapIntensity: 0.3 });
  { const f = new T.Mesh(new T.PlaneGeometry(HX * 2, ZF - 4.6), floorM); f.rotation.x = -Math.PI / 2; add(f, 0, 0, (ZF + 4.6) / 2); }
  // side floors next to the lane block (under the snack bar and the shoe counter)
  [-1, 1].forEach((s) => { const f = new T.Mesh(new T.PlaneGeometry(HX - LX, 4.6 + 2), floorM); f.rotation.x = -Math.PI / 2; add(f, s * (HX + LX) / 2, 0, 1.3); });
  const wallT = tex(256, 256, (g) => { const gr = g.createLinearGradient(0, 0, 0, 256); gr.addColorStop(0, "#123a44"); gr.addColorStop(0.62, "#184a52"); gr.addColorStop(0.64, "#8a5c34"); gr.addColorStop(1, "#6a4426"); g.fillStyle = gr; g.fillRect(0, 0, 256, 256); g.strokeStyle = "rgba(0,0,0,.12)"; for (let x = 0; x < 256; x += 32) { g.beginPath(); g.moveTo(x, 164); g.lineTo(x, 256); g.stroke(); } }, [10, 1]);
  const wallM = new T.MeshStandardMaterial({ map: wallT, roughness: 0.75, envMapIntensity: 0.5 });
  // front wall with the doors, side walls, and the lane room walls
  box(HX - 1.7, HH, 0.3, wallM, -(HX + 1.7) / 2, HH / 2, ZF + 0.15); box(HX - 1.7, HH, 0.3, wallM, (HX + 1.7) / 2, HH / 2, ZF + 0.15); box(3.4, HH - 3, 0.3, wallM, 0, 3 + (HH - 3) / 2, ZF + 0.15);
  [-1, 1].forEach((s) => { box(0.3, HH, ZF + 2.2, wallM, s * (HX + 0.15), HH / 2, (ZF - 2.2) / 2); box(HX - LX, HH, 0.3, wallM, s * (HX + LX) / 2, HH / 2, -2.2); box(0.3, HH, -ZB - 2.2, lam("#0e2830"), s * (LX + 0.15), HH / 2, (ZB - 2.2) / 2); });
  box(LX * 2 + 0.6, HH, 0.3, lam("#0b1f26"), 0, HH / 2, ZB - 0.15);
  block(-HX - 1, ZF, HX + 1, ZF + 1); block(-HX - 1, -3, -HX, ZF); block(HX, -3, HX + 1, ZF); block(-HX, -3, -LX, -2.05); block(LX, -3, HX, -2.05);
  block(-LX, -30, LX, -0.12); // the lanes themselves: you stay behind the foul line
  // ceiling: dark acoustic tiles over the concourse, a long lit soffit over the approaches
  { const ct = tex(128, 128, (g) => { g.fillStyle = "#16252c"; g.fillRect(0, 0, 128, 128); g.strokeStyle = "#0b1418"; g.lineWidth = 3; g.strokeRect(0, 0, 128, 128); for (let i = 0; i < 70; i++) { g.fillStyle = "rgba(0,0,0,.25)"; g.fillRect(Math.random() * 128, Math.random() * 128, 2, 2); } }, [23, 12]);
    const c = new T.Mesh(new T.PlaneGeometry(HX * 2, ZF + 2.2), new T.MeshStandardMaterial({ map: ct, roughness: 1, envMapIntensity: 0.2 })); c.rotation.x = Math.PI / 2; add(c, 0, HH, (ZF - 2.2) / 2);
    const c2 = new T.Mesh(new T.PlaneGeometry(LX * 2, -ZB + 2.2), lam("#0a161b")); c2.rotation.x = Math.PI / 2; add(c2, 0, HH, (ZB - 2.2) / 2); }
  // the doors back out to the Boardwalk, with the night outside
  { const night = tex(256, 256, (g) => { const gr = g.createLinearGradient(0, 0, 0, 256); gr.addColorStop(0, "#0b1440"); gr.addColorStop(0.7, "#2a2060"); gr.addColorStop(1, "#5a3a3a"); g.fillStyle = gr; g.fillRect(0, 0, 256, 256); g.fillStyle = "#ffd9a8"; for (let i = 0; i < 14; i++) g.fillRect(i * 19 + 4, 196 + (i % 3) * 6, 5, 5); g.fillStyle = "#fff"; for (let i = 0; i < 30; i++) g.fillRect(Math.random() * 256, Math.random() * 150, 1.5, 1.5); });
    const d = new T.Mesh(new T.PlaneGeometry(3.4, 3), new T.MeshBasicMaterial({ map: night, toneMapped: false })); d.rotation.y = Math.PI; add(d, 0, 1.5, ZF + 0.32);
    box(0.08, 3, 0.1, lam("#c8b48a"), 0, 1.5, ZF + 0.1); box(3.5, 0.12, 0.14, lam("#c8b48a"), 0, 3.02, ZF + 0.08);
    sign([["OUT TO THE BOARDWALK", 64, "#7cff7a", 700, 0.5, "#7cff7a"]], 2.6, 0.45, { w: 1024, h: 180 }, 0, 3.4, ZF - 0.05, Math.PI);
    USE.push({ x: 0, z: ZF - 0.7, r: 1.4, label: "Back out to the Boardwalk", act: () => { const h = host(); if (h.go) { if (ME.lane) stepAway(); h.go("boardwalk"); } else toast("These doors go back out to the fairground in the Glowfin Lobby."); } }); }

  // ---------- lights ----------
  const LIGHTS = [];
  const plight = (c, i, d, x, y, z) => { const l = new T.PointLight(c, i, d, 1.5); l.position.set(x, y, z); S.add(l); LIGHTS.push([l, i]); return l; };
  const hemi = new T.HemisphereLight("#a8d8e8", "#2a2018", 0.5), amb = new T.AmbientLight("#ffffff", 0.2); S.add(hemi); S.add(amb);
  plight("#ffe6c0", 1.0, 16, -7, 4.6, 8); plight("#ffe6c0", 1.0, 16, 7, 4.6, 8); plight("#fff2dc", 0.9, 14, 0, 4.6, 11);
  plight("#ffd0a0", 0.9, 10, -9.5, 3.8, 1.5); plight("#c0fff0", 0.8, 10, 9.5, 3.8, 1.5);
  plight("#fff6e8", 1.1, 14, -3.5, 4.4, 1.5); plight("#fff6e8", 1.1, 14, 3.5, 4.4, 1.5);
  plight("#fff6e8", 0.8, 16, -3.5, 4.4, -9); plight("#fff6e8", 0.8, 16, 3.5, 4.4, -9);
  // the bright pin lights under the masking units
  plight("#ffffff", 1.6, 7, -4.3, 1.9, -17.6); plight("#ffffff", 1.6, 7, 0, 1.9, -17.6); plight("#ffffff", 1.6, 7, 4.3, 1.9, -17.6);

  // ================= THE LANES =================
  const LH = BOWL.LANE_HALF, GW = BOWL.GUTTER, LEN = -BOWL.PIT; // lane surface length past the foul line
  // maple and pine boards: 39 boards across, with a lacquer shine
  // the whole lane in one picture (top = pin end): maple for the first 4.9 m and the pin deck, pine between, joined by a dovetail splice
  const laneT = tex(512, 4096, (g, w, h) => { const bw = w / 39, M = (m) => h - (m / LEN) * h; let sd = 11; const r = () => ((sd = (sd * 16807) % 2147483647) - 1) / 2147483646;
    const deck = LEN - (-BOWL.HEAD_PIN - 0.45); // metres from the foul line where the maple pin deck starts
    for (let b = 0; b < 39; b++) {
      const x = b * bw, mapleL = 60 + r() * 6, pineL = 50 + r() * 7, hue = 32 + r() * 5;
      const dv = 4.9 + (b % 2 ? 0.18 : -0.18); // the dovetail splice
      g.fillStyle = `hsl(${hue},48%,${mapleL}%)`; g.fillRect(x, M(dv), bw, h - M(dv));
      g.fillStyle = `hsl(${hue - 4},55%,${pineL}%)`; g.fillRect(x, M(deck), bw, M(dv) - M(deck));
      g.fillStyle = `hsl(${hue},46%,${mapleL + 2}%)`; g.fillRect(x, 0, bw, M(deck));
      // grain: long thin streaks with knots of darker figure in the pine
      for (let k = 0; k < 9; k++) { g.strokeStyle = `rgba(${90 + r() * 40},${50 + r() * 20},20,${0.08 + r() * 0.12})`; g.lineWidth = 0.6 + r() * 1.1; const gx = x + 1 + r() * (bw - 2); g.beginPath(); g.moveTo(gx, 0); for (let y = 0; y <= h; y += 64) g.lineTo(gx + Math.sin(y / (180 + r() * 90) + k) * 0.9, y); g.stroke(); }
      for (let k = 0; k < 7; k++) { const y = M(4.9) - r() * (M(4.9) - M(deck)); g.fillStyle = `rgba(110,60,25,${0.1 + r() * 0.12})`; g.beginPath(); g.ellipse(x + bw / 2, y, bw * 0.35, 10 + r() * 26, 0, 0, 7); g.fill(); }
      g.fillStyle = "rgba(70,38,14,.55)"; g.fillRect(x, 0, 1, h);
    }
    // the dovetail and deck joints, and a faint oil sheen down the middle
    g.strokeStyle = "rgba(60,30,10,.5)"; g.lineWidth = 1.2; g.beginPath(); for (let b = 0; b <= 39; b++) g.lineTo(b * bw, M(4.9 + (b % 2 ? 0.18 : -0.18))); g.stroke();
    g.beginPath(); g.moveTo(0, M(deck)); g.lineTo(w, M(deck)); g.stroke();
    const oil = g.createLinearGradient(0, 0, w, 0); oil.addColorStop(0, "rgba(255,240,220,0)"); oil.addColorStop(0.5, "rgba(255,240,220,.08)"); oil.addColorStop(1, "rgba(255,240,220,0)"); g.fillStyle = oil; g.fillRect(0, M(12), w, M(0) - M(12));
  });
  const laneM = gloss({ map: laneT, roughness: 0.4, clearcoat: 1, clearcoatRoughness: 0.03, envMapIntensity: 0.9 });
  const appT = tex(512, 256, (g, w, h) => { const bw = w / 39; for (let b = 0; b < 39; b++) { g.fillStyle = `hsl(36,${40 + (b % 4) * 3}%,${70 + ((b * 13) % 7) - 3}%)`; g.fillRect(b * bw, 0, bw, h); g.fillStyle = "rgba(90,50,20,.3)"; g.fillRect(b * bw, 0, 1, h); } });
  const approachM = gloss({ map: appT, roughness: 0.45, clearcoatRoughness: 0.12, envMapIntensity: 0.9 });
  // the front markings: foul line, guide dots at 7 feet, the seven arrows at 15 feet
  const markT = tex(256, 1024, (g, w, h) => { const bw = w / 39, Z = (m) => h - (m / 5.2) * h; // 5.2 m of lane
    g.fillStyle = "#1a1a1a"; g.fillRect(0, Z(0.03), w, (0.03 / 5.2) * h);
    [3, 5, 8, 11, 14].forEach((b) => [b, 40 - b].forEach((bb) => { g.fillStyle = "#3a2a1a"; g.beginPath(); g.arc((bb - 0.5) * bw, Z(2.13), 2.6, 0, 7); g.fill(); }));
    [5, 10, 15, 20, 25, 30, 35].forEach((b) => { const off = Math.abs(20 - b) / 5 * 0.15; const zc = 4.57 - off; g.fillStyle = "#2a1a10"; g.beginPath(); g.moveTo((b - 0.5) * bw, Z(zc + 0.2)); g.lineTo((b - 0.5) * bw - bw * 0.55, Z(zc - 0.08)); g.lineTo((b - 0.5) * bw + bw * 0.55, Z(zc - 0.08)); g.closePath(); g.fill(); });
  });
  const markM = new T.MeshBasicMaterial({ map: markT, transparent: true, depthWrite: false, opacity: 0.85 });
  // approach dots (where you stand)
  const appDotT = tex(256, 512, (g, w, h) => { const bw = w / 39; [[0.6, [3, 5, 8, 11, 14, 20, 26, 29, 32, 35, 37]], [3.66, [3, 5, 8, 11, 14, 20, 26, 29, 32, 35, 37]], [4.57, [5, 10, 15, 20, 25, 30, 35]]].forEach(([m, bs]) => bs.forEach((b) => { g.fillStyle = "#3a2a1a"; g.beginPath(); g.arc((b - 0.5) * bw, (m / 4.8) * h, 3, 0, 7); g.fill(); })); });
  const appDotM = new T.MeshBasicMaterial({ map: appDotT, transparent: true, depthWrite: false, opacity: 0.8 });
  // pin spots on the deck
  const deckT = tex(256, 256, (g, w, h) => { const K = w / 1.054; BOWL.SPOTS.forEach(([x, z]) => { g.strokeStyle = "rgba(60,30,10,.7)"; g.lineWidth = 2; g.beginPath(); g.arc(w / 2 + x * K, (-(z - BOWL.HEAD_PIN) / 1.2 + 0.1) * h, 0.03 * K, 0, 7); g.stroke(); }); });
  const deckM = new T.MeshBasicMaterial({ map: deckT, transparent: true, depthWrite: false });
  const gutterM = new T.MeshStandardMaterial({ color: "#b4bcc4", roughness: 0.25, metalness: 0.9, side: T.DoubleSide }), capM = phong("#1c2a30", 40), capGlowM = glow("#2a5aff");
  const laneGeo = new T.PlaneGeometry(LH * 2, LEN); const appGeo = new T.PlaneGeometry(PITCH - 0.04, 4.8);
  const gutterGeo = new T.CylinderGeometry(GW / 2, GW / 2, LEN + 0.4, 12, 1, true, -Math.PI / 2, Math.PI); gutterGeo.rotateX(Math.PI / 2);
  const LANES = [];
  for (let i = 0; i < NL; i++) {
    const x = laneX(i), L = { i, x, n: i + 1 };
    const lane = new T.Mesh(laneGeo, laneM); lane.rotation.x = -Math.PI / 2; add(lane, x, 0, -LEN / 2);
    const mk = new T.Mesh(new T.PlaneGeometry(LH * 2, 5.2), markM); mk.rotation.x = -Math.PI / 2; add(mk, x, 0.002, -2.6);
    const dk = new T.Mesh(new T.PlaneGeometry(LH * 2, 1.2), deckM); dk.rotation.x = -Math.PI / 2; add(dk, x, 0.002, BOWL.HEAD_PIN - 0.48);
    const ap = new T.Mesh(appGeo, approachM); ap.rotation.x = -Math.PI / 2; add(ap, x, 0.001, 2.4);
    const ad = new T.Mesh(new T.PlaneGeometry(LH * 2, 4.8), appDotM); ad.rotation.x = -Math.PI / 2; add(ad, x, 0.003, 2.4);
    [-1, 1].forEach((s) => { const gm = new T.Mesh(gutterGeo, gutterM); add(gm, x + s * (LH + GW / 2), GW / 2 - 0.09, -LEN / 2); });
    // the foul line lights and the lane number on the capping
    [-1, 1].forEach((s) => box(0.05, 0.12, 0.08, lam("#2b3138"), x + s * (LH + GW + 0.02), 0.06, 0.02));
    sign([[String(i + 1), 150, "#ffffff", 800, 0.5]], 0.22, 0.22, { w: 256, h: 256, bg: "#c8302c" }, x - LH - GW - 0.12, 0.012, 0.25, 0).rotation.x = -Math.PI / 2;
    // bumpers: padded rails that rise over the gutters for players who want them
    L.bump = [-1, 1].map((s) => { const b = box(0.07, 0.11, LEN - 1.6, phong("#ffb02a", 30), x + s * (LH + 0.05), -0.2, -LEN / 2 - 0.4); return b; });
    LANES.push(L);
  }
  // capping between the lanes (the "ball return" lane pairs get the wide ones), with a blacklight stripe
  for (let k = 0; k <= NL; k++) { const cx = laneX(k) - PITCH / 2, w = PITCH - 2 * (LH + GW); box(w + 0.01, 0.06, LEN + 4.8, capM, cx, 0.0, -LEN / 2 + 2.4); const gl = box(0.02, 0.005, LEN, capGlowM, cx, 0.032, -LEN / 2); COSMIC.show.push(gl); }
  // the side kickbacks and the dark pit behind the pins
  for (let k = 0; k <= NL; k++) { const cx = laneX(k) - PITCH / 2; box(0.1, 0.8, 2.2, lam("#151c20"), cx, 0.35, BOWL.HEAD_PIN - 0.9); }
  box(LX * 2, 0.02, 1.4, lam("#05080a"), 0, -0.3, BOWL.PIT - 0.6);
  box(LX * 2, 1.4, 0.06, lam("#0a0d10"), 0, 0.4, BOWL.PIT - 1.05);
  // the masking unit: one long painted panel across all eight lanes hiding the pinsetters, a bayside sunset
  { const mT = tex(2048, 256, (g, w, h) => {
      const gr = g.createLinearGradient(0, 0, 0, h); gr.addColorStop(0, "#1a2a6a"); gr.addColorStop(0.45, "#ff6a55"); gr.addColorStop(0.62, "#ffd25a"); gr.addColorStop(0.63, "#1f6f8a"); gr.addColorStop(1, "#0c3a4a"); g.fillStyle = gr; g.fillRect(0, 0, w, h);
      g.fillStyle = "#ffe8a0"; g.beginPath(); g.arc(w * 0.5, h * 0.62, 70, Math.PI, 0); g.fill();
      g.strokeStyle = "rgba(255,255,255,.45)"; g.lineWidth = 3; for (let y = 0; y < 6; y++) { g.beginPath(); for (let x = 0; x <= w; x += 16) g.lineTo(x, h * 0.7 + y * 14 + Math.sin(x / 40 + y) * 4); g.stroke(); }
      // a lighthouse, sailboats, gulls and a big bowling pin on the left
      g.fillStyle = "#f4f1e8"; g.fillRect(w * 0.82, h * 0.25, 26, h * 0.4); g.fillStyle = "#c8302c"; for (let k = 0; k < 3; k++) g.fillRect(w * 0.82, h * 0.3 + k * 26, 26, 12); g.fillStyle = "#ffd25a"; g.fillRect(w * 0.82 - 4, h * 0.18, 34, 18);
      [[0.25, 0.6], [0.66, 0.58], [0.4, 0.64]].forEach(([u, v]) => { g.fillStyle = "#f4f1e8"; g.beginPath(); g.moveTo(w * u, h * v); g.lineTo(w * u + 30, h * v); g.lineTo(w * u + 4, h * v - 50); g.closePath(); g.fill(); g.fillStyle = "#2a2a2a"; g.fillRect(w * u - 10, h * v, 50, 8); });
      g.strokeStyle = "#20202a"; g.lineWidth = 3; [[0.12, 0.2], [0.15, 0.25], [0.58, 0.15], [0.62, 0.22], [0.92, 0.12]].forEach(([u, v]) => { g.beginPath(); g.moveTo(w * u - 14, h * v); g.quadraticCurveTo(w * u - 7, h * v - 9, w * u, h * v); g.quadraticCurveTo(w * u + 7, h * v - 9, w * u + 14, h * v); g.stroke(); });
      g.font = `800 64px ${FONT}`; g.textAlign = "center"; g.fillStyle = "#fff"; g.shadowColor = "#ff6a55"; g.shadowBlur = 18; g.fillText("BAYSIDE BOWL", w * 0.5, h * 0.3); g.shadowBlur = 0;
    });
    const mm = new T.Mesh(new T.PlaneGeometry(LX * 2, 1.4), new T.MeshStandardMaterial({ map: mT, emissive: "#ffffff", emissiveMap: mT, emissiveIntensity: 0.35, roughness: 0.6 })); add(mm, 0, 1.75 + 0.7, BOWL.HEAD_PIN + 0.55);
    box(LX * 2, 0.1, 0.4, lam("#0e1418"), 0, 1.72, BOWL.HEAD_PIN + 0.5); box(LX * 2, HH - 3.1, 0.2, lam("#0b1f26"), 0, 3.1 + (HH - 3.1) / 2, BOWL.HEAD_PIN + 0.45);
    // lane numbers over each pin deck
    LANES.forEach((L) => sign([[String(L.n), 110, "#ffffff", 800, 0.5, "#3fe0c8"]], 0.42, 0.3, { w: 256, h: 180, bg: "#0e1418" }, L.x, 1.6, BOWL.HEAD_PIN + 0.76, 0));
    // the pinsetter sweep bars (they drop and push the fallen pins into the pit)
    LANES.forEach((L) => { L.sweepBar = box(LH * 2 + 0.3, 0.14, 0.04, phong("#c8ccd2", 80), L.x, 1.4, BOWL.HEAD_PIN + 0.32); });
  }

  // ---------- pins: one instanced mesh for all 80, white with two red neck stripes ----------
  const PIN_PTS = [[0, 0], [0.026, 0], [0.032, 0.012], [0.046, 0.04], [0.057, 0.078], [0.0605, 0.114], [0.058, 0.15], [0.049, 0.19], [0.036, 0.222], [0.0262, 0.2429], [0.0258, 0.2431], [0.0232, 0.2559], [0.0231, 0.2561], [0.0228, 0.2659], [0.0229, 0.2661], [0.0245, 0.2789], [0.0246, 0.2791], [0.029, 0.3], [0.0318, 0.322], [0.0322, 0.342], [0.029, 0.362], [0.02, 0.376], [0.008, 0.381], [0, 0.381]];
  const pinGeo = new T.LatheGeometry(PIN_PTS.map(([r, y]) => new T.Vector2(r, y)), 18);
  { const p = pinGeo.attributes.position, col = []; for (let k = 0; k < p.count; k++) { const y = p.getY(k), red = (y > 0.243 && y < 0.2565) || (y > 0.266 && y < 0.2795); col.push(...(red ? [0.82, 0.08, 0.08] : [0.97, 0.96, 0.93])); } pinGeo.setAttribute("color", new T.Float32BufferAttribute(col, 3)); }
  const pinM = gloss({ vertexColors: true, roughness: 0.3, clearcoat: 1, clearcoatRoughness: 0.04 });
  const PINS = new T.InstancedMesh(pinGeo, pinM, NL * 10); PINS.instanceMatrix.setUsage(T.DynamicDrawUsage); S.add(PINS);
  const pinD = new T.Object3D(), qT = new T.Quaternion(), vT = new T.Vector3(), ZERO = new T.Matrix4().makeScale(0, 0, 0);

  // ---------- balls: marbled with finger holes ----------
  const ballTex = (c1, c2) => tex(256, 128, (g, w, h) => { g.fillStyle = c1; g.fillRect(0, 0, w, h); for (let k = 0; k < 9; k++) { g.strokeStyle = k % 2 ? c2 : "rgba(255,255,255,.25)"; g.globalAlpha = 0.55; g.lineWidth = 4 + Math.random() * 8; g.beginPath(); let y = Math.random() * h; g.moveTo(0, y); for (let x = 0; x <= w; x += 16) g.lineTo(x, y += (Math.random() - 0.5) * 18); g.stroke(); } g.globalAlpha = 1; g.fillStyle = "#0a0a0a"; [[0.25, 0.3, 7], [0.21, 0.42, 7], [0.29, 0.42, 7]].forEach(([u, v, r]) => { g.beginPath(); g.arc(u * w, v * h, r, 0, 7); g.fill(); }); });
  const ballGeo = new T.SphereGeometry(BOWL.BALL_R, 24, 16);
  const BALLM = BALLS.map(([, a, b]) => gloss({ map: ballTex(a, b), roughness: 0.22, clearcoat: 1, clearcoatRoughness: 0.02, envMapIntensity: 1.3 }));
  const BALLM2 = [["#3a3f48", "#8a929e"], ["#c8302c", "#ffb0a0"], ["#2a8a3a", "#c8ff7a"], ["#e8a020", "#fff2b0"], ["#4a2a8a", "#b08aff"], ["#18a0b8", "#aaf4ff"]].map(([a, b]) => gloss({ map: ballTex(a, b), roughness: 0.22, clearcoat: 1, clearcoatRoughness: 0.02, envMapIntensity: 1.3 }));

  // ---------- ball returns (between each pair of lanes) and the overhead score screens ----------
  const RET = [];
  for (let p = 0; p < NL / 2; p++) {
    const x = (laneX(p * 2) + laneX(p * 2 + 1)) / 2, z = 3.6;
    const hc = ["#ff6a55", "#3fe0c8", "#ffd25a", "#ff6fb5"][p];
    box(0.6, 0.5, 0.9, phong("#1c2a30", 40), x, 0.25, z - 0.45);
    const hood = new T.Mesh(new T.CylinderGeometry(0.3, 0.3, 0.9, 18, 1, false, -Math.PI / 2, Math.PI), phong(hc, 80)); hood.rotation.x = Math.PI / 2; hood.rotation.z = 0; add(hood, x, 0.5, z - 0.45); hood.rotation.set(Math.PI / 2, 0, Math.PI / 2); hood.scale.set(1, 1, 0.55);
    box(0.62, 0.04, 0.92, glow(hc), x, 0.5, z - 0.45); box(0.16, 0.06, 1.5, phong("#c8ccd2", 90), x, 0.56, z + 0.55);
    // the hand dryer and a little sign
    box(0.14, 0.16, 0.14, phong("#c8ccd2", 80), x, 0.68, z - 0.95);
    const balls = [];
    for (let k = 0; k < 4; k++) { const b = new T.Mesh(ballGeo, (k % 2 ? BALLM2 : BALLM)[(p + k * 2) % 6]); add(b, x + (k % 2 ? 0.04 : -0.04), 0.56 + BOWL.BALL_R, z + 0.05 + k * 0.23); b.rotation.set(rnd() * 6, rnd() * 6, 0); balls.push(b); }
    block(x - 0.35, z - 0.9, x + 0.35, z + 1.3);
    RET.push({ x, z, balls });
  }
  // each lane's overhead screen
  LANES.forEach((L) => {
    const t = tex(1024, 512, () => {}); L.monT = t;
    const m = new T.Mesh(new T.PlaneGeometry(1.5, 0.75), new T.MeshBasicMaterial({ map: t, toneMapped: false })); m.rotation.x = -0.18; add(m, L.x, 3.35, 1.2);
    box(1.6, 0.85, 0.06, lam("#0e1418"), L.x, 3.35, 1.16).rotation.x = -0.18; box(0.04, HH - 3.7, 0.04, lam("#333a40"), L.x, 3.7 + (HH - 3.7) / 2, 1.1);
  });
  // ---------- settees: a curved bench for each lane pair, a little scoring table in front ----------
  const SEATS = [];
  for (let p = 0; p < NL / 2; p++) {
    const x = (laneX(p * 2) + laneX(p * 2 + 1)) / 2, z = 6.8, col = ["#c8302c", "#1f8f8a", "#d6902a", "#2a6fd6"][p];
    const seatM = phong(col, 40);
    for (let k = -2; k <= 2; k++) { const a = k * 0.25, sx = x + Math.sin(a) * 1.9, sz = z + 0.9 - Math.cos(a) * 0.9; const s = box(0.46, 0.42, 0.5, seatM, sx, 0.21, sz); s.rotation.y = -a; const bk = box(0.46, 0.55, 0.12, seatM, sx - Math.sin(a) * 0.28, 0.6, sz + Math.cos(a) * 0.28); bk.rotation.y = -a; SEATS.push({ x: sx, z: sz, ry: -a, p, used: false }); }
    // scoring table with the old-style console
    cyl(0.45, 0.45, 0.05, phong("#f4f1e8", 60), x, 0.72, z - 0.75, 20); cyl(0.05, 0.08, 0.7, phong("#c8ccd2", 80), x, 0.36, z - 0.75, 8);
    box(0.35, 0.05, 0.25, phong("#1c2a30", 40), x, 0.78, z - 0.75); box(0.3, 0.02, 0.18, glow("#3fe0c8"), x, 0.81, z - 0.74);
    block(x - 1.15, z + 0.1, x + 1.15, z + 1.3); block(x - 0.5, z - 1.25, x + 0.5, z - 0.25);
  }
  // a low divider wall between the settees and the concourse, with ball racks on the concourse side
  const RACKS = [];
  const divT = tex(512, 128, (g, w, h) => { for (let k = 0; k < 16; k++) { g.fillStyle = `hsl(28,${42 + (k % 3) * 5}%,${30 + (k * 7) % 8}%)`; g.fillRect(k * 32, 0, 32, h); g.fillStyle = "rgba(0,0,0,.4)"; g.fillRect(k * 32 + 31, 0, 1, h); } g.fillStyle = "#3fe0c8"; g.fillRect(0, h * 0.12, w, 3); }, [4, 1]);
  const divM = new T.MeshStandardMaterial({ map: divT, roughness: 0.4, envMapIntensity: 0.9 });
  { const z = 8.8; [-1, 1].forEach((s) => { box(LX - 1.0, 0.95, 0.25, divM, s * (LX + 1.0) / 2, 0.475, z); box(LX - 1.0, 0.06, 0.4, gloss({ color: "#5a3a22", roughness: 0.3 }), s * (LX + 1.0) / 2, 0.98, z); block(s * 1.0, z - 0.2, s * LX, z + 0.2); });
    // house ball racks: three tiers of balls by weight, every colour
    [[-5.2, 0], [5.2, 1]].forEach(([x, k]) => { const g = new T.Group(); g.position.set(x, 0, z + 0.75); S.add(g);
      [0, 1, 2].forEach((tier) => { box(2.6, 0.05, 0.36, phong("#c8ccd2", 90), 0, 0.35 + tier * 0.38, 0, g); for (let n = 0; n < 9; n++) { const b = new T.Mesh(ballGeo, (n % 2 ? BALLM2 : BALLM)[(n + tier + k) % 6]); add(b, -1.15 + n * 0.29, 0.38 + tier * 0.38 + BOWL.BALL_R, 0, g); b.rotation.set(n, tier, 0); } });
      [-1.32, 1.32].forEach((px) => box(0.05, 1.3, 0.4, phong("#c8ccd2", 90), px, 0.65, 0, g));
      sign([["HOUSE BALLS", 70, "#ffffff", 800, 0.4], ["8 to 16 lb", 46, "#ffd25a", 600, 0.78]], 1.4, 0.4, { w: 512, h: 150, bg: "#0e1f2a" }, 0, 1.55, 0.05, 0, g);
      block(x - 1.35, z + 0.5, x + 1.35, z + 1.0);
      RACKS.push({ x, z: z + 1.5 });
      USE.push({ x, z: z + 1.45, r: 1.1, label: "Pick a house ball", act: () => openBalls() }); }); }

  // ================= SHOE COUNTER (right) and SNACK BAR (left) =================
  // shoe counter: an L-shaped desk with cubbies of rental shoes behind it
  { const x = 9.2, z0 = -0.6, z1 = 5.2, deskM = phong("#f4f1e8", 50), topM = phong("#c8302c", 60);
    box(0.7, 1.05, z1 - z0, deskM, x, 0.525, (z0 + z1) / 2); box(0.85, 0.06, z1 - z0 + 0.1, topM, x, 1.08, (z0 + z1) / 2);
    box(0.06, 0.5, z1 - z0, glow("#3fe0c8"), x - 0.36, 0.55, (z0 + z1) / 2);
    block(x - 0.45, z0, HX, z1 + 0.1);
    // cubbies of shoes on the back wall
    const cub = new T.Group(); cub.position.set(HX - 0.25, 0, 2.3); cub.rotation.y = -Math.PI / 2; S.add(cub);
    box(5.2, 2.2, 0.4, phong("#7a5232", 30), 0, 1.6, 0, cub);
    const sm = SHOES.map(([, a]) => lam(a)); for (let r = 0; r < 5; r++) for (let c = 0; c < 12; c++) { const k = (r * 5 + c * 7) % 6; box(0.3, 0.12, 0.2, sm[k], -2.35 + c * 0.43, 0.68 + r * 0.42, 0.18, cub); box(0.3, 0.12, 0.2, sm[k], -2.35 + c * 0.43, 0.68 + r * 0.42 + 0.13, 0.18, cub); }
    sign([["SHOES", 140, "#ffffff", 800, 0.5, "#ff6a55"]], 2.2, 0.62, { w: 768, h: 210 }, HX - 0.05, 3.25, 2.3, -Math.PI / 2);
    sign([["Lanes · Shoes · Cosmic nights", 44, "#ffd25a", 600, 0.5]], 2.4, 0.22, { w: 1024, h: 96 }, x - 0.37, 0.86, 2.3, -Math.PI / 2);
    // a little cash register and a spray can of shoe freshener
    box(0.32, 0.2, 0.28, phong("#2b3138", 40), x, 1.21, 0.4); box(0.26, 0.1, 0.02, glow("#7cff7a"), x - 0.08, 1.33, 0.4).rotation.y = -Math.PI / 2;
    cyl(0.03, 0.03, 0.18, phong("#3fe0c8", 80), x + 0.1, 1.2, 4.6, 10);
    USE.push({ x: x - 0.9, z: 2.0, r: 1.3, label: "Rent bowling shoes", act: () => openShoes() });
    USE.push({ x: x - 0.9, z: 4.4, r: 0.9, label: () => COSMIC.on ? "Turn cosmic bowling off" : "Turn on cosmic bowling (lights down, glow pins)", act: () => setCosmic(!COSMIC.on) });
  }
  // snack bar: counter, menu board, popcorn machine, soda fountain, hot dog roller, stools
  const SNACK = { x: -9.2 };
  { const x = SNACK.x, z0 = -0.6, z1 = 5.6, deskM = phong("#3fe0c8", 40), topM = phong("#f4f1e8", 80);
    box(0.7, 1.05, z1 - z0, deskM, x, 0.525, (z0 + z1) / 2); box(0.85, 0.06, z1 - z0 + 0.1, topM, x, 1.08, (z0 + z1) / 2);
    for (let k = 0; k < 12; k++) box(0.04, 0.9, 0.12, phong(k % 2 ? "#ffd25a" : "#ff6a55", 40), x + 0.36, 0.5, z0 + 0.3 + k * 0.5);
    block(-HX, z0, x + 0.45, z1 + 0.1);
    // stools
    for (let k = 0; k < 5; k++) { const sz = z0 + 0.8 + k * 1.15; cyl(0.2, 0.2, 0.08, phong("#c8302c", 50), x + 0.85, 0.72, sz, 16); cyl(0.03, 0.03, 0.7, phong("#c8ccd2", 90), x + 0.85, 0.35, sz, 8); cyl(0.18, 0.18, 0.03, phong("#c8ccd2", 90), x + 0.85, 0.02, sz, 16); }
    // back counter with machines
    box(0.6, 0.95, z1 - z0, phong("#f4f1e8", 40), -HX + 0.35, 0.475, (z0 + z1) / 2);
    // popcorn machine
    { const pz = 0.4; box(0.5, 0.6, 0.5, new T.MeshPhongMaterial({ color: "#ffefc0", transparent: true, opacity: 0.45, shininess: 100 }), -HX + 0.4, 1.25, pz); box(0.52, 0.1, 0.52, phong("#c8302c", 60), -HX + 0.4, 1.6, pz); box(0.44, 0.25, 0.44, lam("#ffe08a", "#664400"), -HX + 0.4, 1.08, pz); }
    // soda fountain
    { const pz = 2.0; box(0.4, 0.7, 0.9, phong("#2b3138", 40), -HX + 0.45, 1.3, pz); ["#ff6a55", "#3fe0c8", "#ffd25a", "#7fb8ff"].forEach((c, k) => box(0.03, 0.14, 0.16, glow(c), -HX + 0.66, 1.45, pz - 0.3 + k * 0.2)); }
    // hot dog roller
    { const pz = 3.4; box(0.45, 0.12, 0.7, phong("#c8ccd2", 90), -HX + 0.45, 1.01, pz); for (let k = 0; k < 6; k++) { const d = cyl(0.025, 0.025, 0.5, lam("#c86a3a", "#331100"), -HX + 0.45, 1.1, pz - 0.25 + k * 0.1, 8); d.rotation.x = Math.PI / 2; d.rotation.z = Math.PI / 2; } }
    // the menu board
    const menuT = textTex([["BAYSIDE BITES", 64, "#ffd25a", 800, 0.12], ["Nachos ............ 4", 40, "#ffffff", 500, 0.3], ["Pizza slice ....... 3", 40, "#ffffff", 500, 0.42], ["Hot dog ........... 3", 40, "#ffffff", 500, 0.54], ["Soft pretzel ...... 3", 40, "#ffffff", 500, 0.66], ["Big soda .......... 2", 40, "#ffffff", 500, 0.78], ["Ice cream sundae .. 4", 40, "#ffffff", 500, 0.9]], { w: 640, h: 640, bg: "#10232a", border: "#ffd25a", bw: 12 });
    const mb = new T.Mesh(new T.PlaneGeometry(2.0, 2.0), new T.MeshBasicMaterial({ map: menuT, toneMapped: false })); mb.rotation.y = Math.PI / 2; add(mb, -HX + 0.02, 2.9, 2.4);
    sign([["SNACK BAR", 140, "#ffffff", 800, 0.5, "#3fe0c8"]], 2.6, 0.6, { w: 1024, h: 230 }, x + 0.5, 3.5, 2.5, Math.PI / 2);
    USE.push({ x: x + 0.95, z: 2.3, r: 1.5, label: "Order at the snack bar", act: () => openSnack() });
  }
  // snack tables with chairs at the front left of the concourse
  const TABLES = [[-8.6, 10.6], [-6.0, 12.6], [-8.6, 13.2], [6.4, 12.8]];
  TABLES.forEach(([x, z], k) => { cyl(0.55, 0.55, 0.05, phong(["#ff6a55", "#3fe0c8", "#ffd25a", "#ff6fb5"][k], 70), x, 0.75, z, 24); cyl(0.05, 0.1, 0.75, phong("#c8ccd2", 90), x, 0.375, z, 8);
    [0, 1, 2, 3].forEach((c) => { const a = c * Math.PI / 2 + 0.4, cx = x + Math.cos(a) * 0.9, cz = z + Math.sin(a) * 0.9; cyl(0.22, 0.22, 0.06, phong("#f4f1e8", 50), cx, 0.46, cz, 14); cyl(0.03, 0.03, 0.46, phong("#c8ccd2", 90), cx, 0.23, cz, 6); });
    block(x - 0.6, z - 0.6, x + 0.6, z + 0.6); });
  // a basket of nachos and some drinks on the tables
  const nachoM = lam("#f0b43a", "#332200");
  [[-8.6, 10.6], [-6.0, 12.6]].forEach(([x, z]) => { const n = cyl(0.14, 0.1, 0.07, nachoM, x + 0.1, 0.81, z, 12); cyl(0.04, 0.035, 0.16, phong("#ff6a55", 60), x - 0.25, 0.86, z + 0.15, 10); });

  // ================= DECOR: leaderboard, neon, pro shop, starbursts =================
  const BOARD = {};
  { const t = tex(1024, 768, () => {}); BOARD.t = t; const m = new T.Mesh(new T.PlaneGeometry(2.8, 2.1), new T.MeshBasicMaterial({ map: t, toneMapped: false })); m.rotation.y = -Math.PI / 2; add(m, HX - 0.08, 2.3, 11.0); box(0.06, 2.3, 3.0, lam("#0e1418"), HX - 0.02, 2.3, 11.0); }
  // starburst neon on the front wall, and a big retro BAYSIDE BOWL sign over the lanes
  const starburst = (x, y, z, ry, col, r) => { const g = new T.Group(); g.position.set(x, y, z); g.rotation.y = ry; S.add(g); for (let k = 0; k < 12; k++) { const m = new T.Mesh(new T.BoxGeometry(0.035, r * (k % 2 ? 0.6 : 1), 0.02), glow(col)); m.rotation.z = k * Math.PI / 12; g.add(m); } const c = new T.Mesh(new T.SphereGeometry(r * 0.1, 10, 8), glow("#ffffff")); g.add(c); return g; };
  starburst(-6.2, 3.6, ZF - 0.05, Math.PI, "#ffd25a", 0.9); starburst(6.2, 3.6, ZF - 0.05, Math.PI, "#3fe0c8", 0.9); starburst(-9.6, 4.1, ZF - 0.05, Math.PI, "#ff6fb5", 0.5); starburst(9.6, 4.1, ZF - 0.05, Math.PI, "#ff6a55", 0.5);
  sign([["BAYSIDE BOWL", 180, "#ffffff", 800, 0.5, "#ff6a55"]], 5.6, 0.85, { w: 1600, h: 240 }, 0, 4.45, -1.72, 0);
  // pin and ball shapes in neon over the lane room door frame
  sign([["STRIKES · SPARES · SNACKS", 64, "#3fe0c8", 700, 0.5, "#3fe0c8"]], 4.6, 0.38, { w: 1400, h: 120 }, 0, 4.75, ZF - 0.05, Math.PI);
  // the lane room front: a beam with lane lights
  box(LX * 2 + 0.3, 0.5, 0.5, lam("#0b1f26"), 0, HH - 0.25, -2.0);
  // wall art on the sides of the concourse: big retro pins and a lane photo wall
  [[-HX + 0.03, 11.5, Math.PI / 2]].forEach(([x, z, ry]) => {
    const t = tex(1024, 512, (g, w, h) => { g.fillStyle = "#0e2830"; g.fillRect(0, 0, w, h); g.font = `800 72px ${FONT}`; g.textAlign = "center"; g.fillStyle = "#ffd25a"; g.fillText("BOWLED OVER SINCE 1961", w / 2, 90);
      for (let k = 0; k < 5; k++) { const px = 160 + k * 175, py = 400; g.fillStyle = "#f4f1e8"; g.beginPath(); g.ellipse(px, py - 30, 34, 70, 0, 0, 7); g.fill(); g.beginPath(); g.ellipse(px, py - 135, 20, 34, 0, 0, 7); g.fill(); g.fillStyle = "#c8302c"; g.fillRect(px - 19, py - 112, 38, 8); g.fillRect(px - 19, py - 100, 38, 8); }
      g.fillStyle = "#ff6a55"; g.beginPath(); g.arc(880, 330, 70, 0, 7); g.fill(); g.fillStyle = "#1a1a1a"; [[860, 300], [895, 296], [878, 330]].forEach(([a, b]) => { g.beginPath(); g.arc(a, b, 9, 0, 7); g.fill(); }); });
    const m = new T.Mesh(new T.PlaneGeometry(3.6, 1.8), new T.MeshLambertMaterial({ map: t, emissive: "#111111" })); m.rotation.y = ry; add(m, x, 2.6, z); });
  // pro shop window by the doors
  { const t = textTex([["PRO SHOP", 90, "#ffffff", 800, 0.3, "#ff6fb5"], ["balls drilled to fit · open weekends", 40, "#b8cfd6", 500, 0.72]], { w: 1024, h: 256, bg: "#16303e", border: "#ff6fb5", bw: 10 });
    const m = new T.Mesh(new T.PlaneGeometry(2.6, 0.65), new T.MeshBasicMaterial({ map: t, toneMapped: false })); m.rotation.y = Math.PI; add(m, 6.4, 2.7, ZF - 0.04);
    box(2.6, 1.3, 0.05, new T.MeshPhongMaterial({ color: "#9fd8e8", transparent: true, opacity: 0.25, shininess: 120 }), 6.4, 1.55, ZF - 0.05);
    for (let k = 0; k < 5; k++) { const b = new T.Mesh(ballGeo, BALLM[k]); add(b, 5.6 + k * 0.4, 1.12, ZF - 0.25); } box(2.4, 0.06, 0.35, phong("#c8ccd2", 80), 6.4, 1.0, ZF - 0.22); }
  // potted palms by the doors, trash bins, a water cooler
  const palm = (x, z) => { cyl(0.28, 0.22, 0.6, phong("#c8302c", 40), x, 0.3, z, 14); cyl(0.04, 0.06, 1.6, lam("#7a5232"), x, 1.4, z, 6); for (let k = 0; k < 9; k++) { const l = box(0.75, 0.02, 0.13, lam(k % 2 ? "#2a8a4a" : "#3aa05a"), x, 2.2, z); l.rotation.set(0, k * 0.7, -0.5 - (k % 3) * 0.12); l.translateX(0.33); } block(x - 0.3, z - 0.3, x + 0.3, z + 0.3); };
  palm(-2.4, ZF - 0.6); palm(2.4, ZF - 0.6); palm(-HX + 0.6, 8.0); palm(HX - 0.6, 7.6);
  [[-1.2, 9.4], [1.2, 9.4]].forEach(([x, z]) => { cyl(0.2, 0.18, 0.7, phong("#2b3138", 40), x, 0.35, z, 12); block(x - 0.2, z - 0.2, x + 0.2, z + 0.2); });
  // blacklight extras for cosmic bowling: stars and planets on the walls that only glow when the lights are down
  { const t = tex(1024, 256, (g, w, h) => { for (let k = 0; k < 90; k++) { g.fillStyle = ["#7cff5a", "#ff6fb5", "#3fe0ff", "#ffe23a"][k % 4]; const x = Math.random() * w, y = Math.random() * h, r = 1 + Math.random() * 3; g.beginPath(); g.arc(x, y, r, 0, 7); g.fill(); } [[120, 120, 40, "#ff6fb5"], [620, 90, 28, "#7cff5a"], [900, 160, 34, "#3fe0ff"]].forEach(([x, y, r, c]) => { g.strokeStyle = c; g.lineWidth = 4; g.beginPath(); g.arc(x, y, r, 0, 7); g.stroke(); g.beginPath(); g.ellipse(x, y, r * 1.8, r * 0.45, -0.3, 0, 7); g.stroke(); }); });
    [-1, 1].forEach((s) => { const m = new T.Mesh(new T.PlaneGeometry(-ZB - 3, 2.4), new T.MeshBasicMaterial({ map: t, transparent: true, toneMapped: false, depthWrite: false })); m.rotation.y = -s * Math.PI / 2; add(m, s * (LX - 0.02), 3.2, (ZB - 2.2) / 2); m.visible = false; COSMIC.show.push(m); }); }

  // ================= QUALITY PASS (2026-12-15): light strips, lamps, murals, soft shadows =================
  { // long light strips over every lane, hung from black bulkheads, like a real centre
    const stripM = glow("#fff3df"), bulkM = lam("#0b1418"), coveM = glow("#3fe0c8");
    LANES.forEach((L) => { box(0.12, 0.03, 15.5, stripM, L.x, HH - 0.07, -9.6); box(0.34, 0.06, 15.6, lam("#1a252b"), L.x, HH - 0.03, -9.6); });
    [-3.2, -7.4, -11.6, -15.6].forEach((z) => { box(LX * 2, 0.55, 0.3, bulkM, 0, HH - 0.28, z); box(LX * 2, 0.025, 0.02, coveM, 0, HH - 0.56, z + 0.16); });
    // the lane room side walls: a wave mural over warm wood panelling
    const muralT = tex(2048, 512, (g, w, h) => {
      const gr = g.createLinearGradient(0, 0, 0, h); gr.addColorStop(0, "#0c2a4a"); gr.addColorStop(0.55, "#16507a"); gr.addColorStop(1, "#0a3046"); g.fillStyle = gr; g.fillRect(0, 0, w, h);
      for (let k = 0; k < 6; k++) { g.fillStyle = ["#1f6f8a", "#2a8aa0", "#3fb8c0", "#7fe0d8", "#c8f4ee", "#ffffff"][k]; g.globalAlpha = 0.85; g.beginPath(); g.moveTo(0, h); for (let x = 0; x <= w; x += 8) g.lineTo(x, h * (0.45 + k * 0.09) + Math.sin(x / (90 + k * 14) + k * 1.7) * (26 - k * 3) + Math.sin(x / 31 + k) * 5); g.lineTo(w, h); g.closePath(); g.fill(); }
      g.globalAlpha = 1; g.fillStyle = "#ffd25a"; g.beginPath(); g.arc(w * 0.78, h * 0.3, 58, 0, 7); g.fill();
      g.strokeStyle = "#f4f1e8"; g.lineWidth = 4; [[0.2, 0.2], [0.24, 0.26], [0.52, 0.16], [0.56, 0.23]].forEach(([u, v]) => { g.beginPath(); g.moveTo(w * u - 16, h * v); g.quadraticCurveTo(w * u - 8, h * v - 10, w * u, h * v); g.quadraticCurveTo(w * u + 8, h * v - 10, w * u + 16, h * v); g.stroke(); });
    });
    const panT = tex(512, 256, (g, w, h) => { g.fillStyle = "#6a4426"; g.fillRect(0, 0, w, h); for (let k = 0; k < 16; k++) { g.fillStyle = `hsl(26,${40 + (k % 3) * 5}%,${24 + (k * 7) % 9}%)`; g.fillRect(k * 32, 0, 31, h); g.fillStyle = "rgba(0,0,0,.35)"; g.fillRect(k * 32 + 31, 0, 1, h); } g.fillStyle = "#c9a26a"; g.fillRect(0, 0, w, 8); }, [6, 1]);
    [-1, 1].forEach((s) => {
      const m = new T.Mesh(new T.PlaneGeometry(-ZB - 3.5, 2.4), new T.MeshStandardMaterial({ map: muralT, roughness: 0.9, emissive: "#ffffff", emissiveMap: muralT, emissiveIntensity: 0.18 })); m.rotation.y = -s * Math.PI / 2; add(m, s * (LX - 0.01), 2.55, (ZB - 2.5) / 2 + 0.2);
      const pn = new T.Mesh(new T.PlaneGeometry(-ZB - 3.5, 1.25), new T.MeshStandardMaterial({ map: panT, roughness: 0.45, envMapIntensity: 0.8 })); pn.rotation.y = -s * Math.PI / 2; add(pn, s * (LX - 0.012), 0.66, (ZB - 2.5) / 2 + 0.2);
      // wall sconces with a soft glow every few metres
      [-4, -8, -12].forEach((z) => { cyl(0.1, 0.14, 0.24, glow("#ffe2b0"), s * (LX - 0.1), 1.5, z, 12); }); });
    // pendant lamps over the concourse where the ceiling lights are
    const shadeM = phong("#ff6a55", 40);
    [[-7, 8], [7, 8], [0, 11], [-3.5, 1.5], [3.5, 1.5], [-9.5, 1.5], [9.5, 1.5]].forEach(([x, z]) => { cyl(0.006, 0.006, 0.7, lam("#111111"), x, HH - 0.35, z, 4); const sh = new T.Mesh(new T.CylinderGeometry(0.12, 0.32, 0.26, 20, 1, true), shadeM); add(sh, x, HH - 0.82, z); shadeM.side = T.DoubleSide; cyl(0.1, 0.1, 0.04, glow("#fff1d6"), x, HH - 0.94, z, 16); });
    // soft contact shadows under the furniture, so nothing floats
    const aoT = tex(128, 128, (g, w, h) => { const gr = g.createRadialGradient(w / 2, h / 2, 4, w / 2, h / 2, w / 2); gr.addColorStop(0, "rgba(0,0,0,.55)"); gr.addColorStop(1, "rgba(0,0,0,0)"); g.fillStyle = gr; g.fillRect(0, 0, w, h); });
    const aoM = new T.MeshBasicMaterial({ map: aoT, transparent: true, depthWrite: false, toneMapped: false });
    const ao = (x, z, w, d) => { const m = new T.Mesh(new T.PlaneGeometry(w, d), aoM); m.rotation.x = -Math.PI / 2; add(m, x, 0.006, z); };
    RET.forEach((r) => ao(r.x, r.z, 1.2, 2.8));
    for (let p = 0; p < NL / 2; p++) { const x = (laneX(p * 2) + laneX(p * 2 + 1)) / 2; ao(x, 7.3, 4.6, 2.0); ao(x, 6.05, 1.5, 1.5); }
    TABLES.forEach(([x, z]) => ao(x, z, 2.8, 2.8)); RACKS.forEach((r) => ao(r.x, r.z - 0.75, 3.4, 1.0));
    ao(9.2, 2.3, 1.6, 7.2); ao(SNACK.x, 2.5, 1.6, 7.2); ao(-HX + 0.35, 2.5, 1.3, 7.2);
  }

  // ================= TOY BLOCKS PEOPLE (the same code as the Boardwalk) =================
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

  // a person facing -z (towards the pins) when ry = 0; arms[0] is the right arm
  function person(col, x, z, ry, outfit) { const g = new T.Group(); g.position.set(x, 0, z); g.rotation.y = ry || 0; S.add(g); const inner = friend(col, 1.0, outfit); inner.rotation.y = Math.PI; g.add(inner); const L = inner.userData.limbs; return { g, inner, arms: L.arms, legs: L.legs }; }
  const rest = (p) => { p.arms.forEach((a) => a.rotation.set(0, 0, a.rotation.z)); p.legs.forEach((l) => (l.rotation.x = 0)); p.inner.rotation.x = 0; p.inner.position.y = 0; };

  // ================= GAMES ON THE LANES =================
  const DIST = (x, z) => Math.hypot(x - cam.position.x, z - cam.position.z);
  const volAt = (x, z, v) => (v || 0.1) * Math.max(0, 1 - DIST(x, z) / 32);
  LANES.forEach((L) => {
    L.phys = BOWL.makeLane(C); L.phase = "idle"; L.t = 0; L.game = null; L.pinsDirty = true; L.flash = null; L.monDirty = true;
    L.ballM = add(new T.Mesh(ballGeo, BALLM[0]), L.x, -2, 2); L.ballM.visible = false;
    L.guide = add(new T.Mesh(new T.PlaneGeometry(0.03, 4.4), new T.MeshBasicMaterial({ color: "#3fe0c8", transparent: true, opacity: 0.7, toneMapped: false, depthWrite: false })), L.x, 0.004, -2.4); L.guide.rotation.x = -Math.PI / 2; L.guide.visible = false;
  });
  const PAIR_SEATS = (L) => SEATS.filter((s) => s.p === (L.i >> 1));
  const sitAt = (pl, seat) => { if (pl.seat) pl.seat.used = false; pl.seat = seat; if (!seat) return; seat.used = true; const p = pl.p; p.g.position.set(seat.x, -0.18 * pl.sc, seat.z); p.g.rotation.y = seat.ry; rest(p); poseSit(p.inner); pl.at = "seat"; };
  const freeSeat = (L) => PAIR_SEATS(L).find((s) => !s.used);
  function makePlayer(L, o) {
    const pl = Object.assign({ rolls: [], bump: false, skill: 0.55, hand: 1, sc: 1, kind: "cpu", lb: 12, mat: BALLM[(L.i + 2) % 6] }, o);
    pl.p = pl.kind === "me" ? meBody() : person(pl.col || null, 0, 0, 0, pl.outfit || { shoes: SHOES[(L.i + (pl.name || "").length) % 6][1] });
    pl.p.g.scale.setScalar(pl.sc); sitAt(pl, freeSeat(L)); return pl;
  }
  // you, as a Toy Blocks person (only seen when you bowl), wearing the shoes you rented
  let ME_P = null, ME_OUTFIT = null;
  function meBody() { if (!ME_OUTFIT) ME_OUTFIT = randomOutfit(4242); const o = Object.assign({}, ME_OUTFIT, { shoes: ME.shoes == null ? "#2b3138" : SHOES[ME.shoes][1] }); if (ME_P) { S.remove(ME_P.g); } ME_P = person(null, 0, -50, 0, o); return ME_P; }

  function startGame(L, players, own) {
    if (L.game) L.game.players.forEach((pl) => { sitAt(pl, null); if (pl.kind !== "me") S.remove(pl.p.g); });
    PAIR_SEATS(L).forEach((s) => { if (LANES[L.i ^ 1].game && LANES[L.i ^ 1].game.players.some((q) => q.seat === s)) return; s.used = false; });
    L.game = { players: [], cur: 0, own, started: performance.now() };
    players.forEach((o) => L.game.players.push(makePlayer(L, o)));
    L.phys.rack(); L.pinsDirty = true; L.phase = "next"; L.t = 0; L.monDirty = true; L.strk = 0;
  }
  const curP = (L) => L.game && L.game.players[L.game.cur];
  const gameOver = (g) => g.players.every((pl) => BOWL.where(pl.rolls).over);

  // ---- one ball, from walking up to the pins settling ----
  const SWING = 1.35, RELEASE = 1.12;
  function beginSwing(L, shot) { // shot: {x, ang, speed, spin}
    const pl = curP(L); L.shot = shot; L.phase = "swing"; L.t = 0; L.st = 0; L.guide.visible = false;
    L.phys.bumpers = pl.bump; L.bump.forEach((b) => (b.position.y = pl.bump ? 0.04 : -0.2));
    L.ballM.material = pl.kind === "me" ? BALLM[ME.ball] : pl.mat; L.ballM.visible = true; L.kg = (pl.kind === "me" ? ME.lb : pl.lb) * 0.4536;
  }
  const handV = new T.Vector3();
  function swingTick(L, dt) {
    const pl = curP(L), p = pl.p, t = (L.st += dt), s = L.shot, hand = pl.hand, arm = p.arms[hand > 0 ? 0 : 1], other = p.arms[hand > 0 ? 1 : 0];
    const k = Math.min(1, t / RELEASE), e = k * k * (3 - 2 * k), z = 3.9 - e * 3.45;
    p.g.position.set(L.x + s.x - hand * 0.2 * pl.sc, 0, z); p.g.rotation.y = 0;
    if (t < RELEASE - 0.25) poseWalk(p.inner, e * 12, 0.5); else { p.legs[hand > 0 ? 1 : 0].rotation.x = -0.9; p.legs[hand > 0 ? 0 : 1].rotation.x = 0.75; }
    const crouch = Math.max(0, Math.min(1, (t - 0.75) / 0.4)); p.inner.position.y = -0.14 * crouch * (t < 1.3 ? 1 : 0.6); p.inner.rotation.x = 0.28 * crouch;
    arm.rotation.x = t < 0.3 ? -0.7 * (t / 0.3) : t < 0.78 ? -0.7 + 2.0 * ((t - 0.3) / 0.48) : t < RELEASE ? 1.3 - 2.3 * ((t - 0.78) / (RELEASE - 0.78)) : -1.0 - 1.4 * Math.min(1, (t - RELEASE) / 0.25);
    other.rotation.x = -0.4 * crouch; other.rotation.z = (hand > 0 ? 1 : -1) * 0.7 * crouch;
    if (t < RELEASE) { p.g.updateMatrixWorld(true); arm.localToWorld(handV.set(0, -0.58, 0.04)); L.ballM.position.copy(handV); if (L.ballM.position.y < BOWL.BALL_R) L.ballM.position.y = BOWL.BALL_R; }
    else if (L.phase === "swing") { L.phys.roll(s.x, s.ang, s.speed, s.spin, L.kg); L.phase = "roll"; L.t = 0; L.rollT = 0; L.lastSpeed = s.speed; }
  }
  function rollTick(L, dt) {
    const ph = L.phys, pl = curP(L), p = pl.p;
    ph.step(dt); L.pinsDirty = true;
    const b = ph.ball.position; L.ballM.position.set(L.x + b.x, b.y, b.z); L.ballM.quaternion.set(ph.ball.quaternion.x, ph.ball.quaternion.y, ph.ball.quaternion.z, ph.ball.quaternion.w);
    rollSound(L.i, b.z > BOWL.PIT && b.y > -0.1 && ph.state === "rolling" ? volAt(L.x + b.x, b.z, 0.22) * (ph.ball.velocity.length() / 8) : 0);
    while (ph.events.length) { const ev = ph.events.shift();
      if (ev[0] === "gutter") clunk(volAt(L.x, b.z, 0.5));
      if (ev[0] === "bump") beep(140, 0.08, "triangle", volAt(L.x, b.z, 0.06));
      if (ev[0] === "done") { L.phase = "result"; L.t = 0; afterBall(L, ev[1]); } }
    if (!L.crashed && ph.hitPins) { L.crashed = true; setTimeout(() => crash(ph.upBefore.length - ph.standing().length + 2, volAt(L.x, BOWL.HEAD_PIN, 0.14)), 60); }
  }
  // ---- what the ball did: score it, show it, and decide what the pinsetter does next ----
  const NEIGH = BOWL.SPOTS.map((a, i) => BOWL.SPOTS.map((b, j) => (i !== j && Math.hypot(a[0] - b[0], a[1] - b[1]) < 0.33 ? j + 1 : 0)).filter(Boolean));
  const isSplit = (st) => { if (st.includes(1) || st.length < 2) return false; const seen = new Set([st[0]]), q = [st[0]]; while (q.length) { const n = q.shift(); NEIGH[n - 1].forEach((m) => { if (st.includes(m) && !seen.has(m)) { seen.add(m); q.push(m); } }); } return seen.size < st.length; };
  function afterBall(L, standing) {
    const ph = L.phys, pl = curP(L), knocked = ph.upBefore.length - standing.length, fresh = ph.upBefore.length === 10;
    const w0 = BOWL.where(pl.rolls); pl.rolls.push(knocked); const w1 = BOWL.where(pl.rolls);
    L.crashed = false; rollSound(L.i, 0);
    const mine = pl.kind === "me" || pl.kind === "pass", watching = ME.lane === L;
    let txt = null, sub = null, cheerBig = false;
    if (fresh && knocked === 10) { L.strk = (L.strk || 0) + 1; pl.str = (pl.str || 0) + 1; pl.inRow = (pl.inRow || 0) + 1; txt = pl.inRow >= 3 ? (pl.inRow === 3 ? "TURKEY!" : `${pl.inRow} IN A ROW!`) : "STRIKE!"; cheerBig = true; if (pl.kind === "me") { ME.strikes++; if (pl.inRow === 3) ME.turkeys++; hud(); save(); } }
    else pl.inRow = 0;
    if (!txt) { if (!fresh && standing.length === 0) { txt = "SPARE!"; cheerBig = true; if (pl.kind === "me") { ME.spares++; hud(); save(); } }
      else if (ph.gutter && knocked === 0) { txt = "Gutter ball"; sub = "it happens to everyone"; }
      else if (fresh && isSplit(standing)) { txt = "Split!"; sub = `${standing.join(" - ")} left`; }
      else if (knocked === 0) { txt = "Missed"; }
      else { txt = String(knocked); sub = fresh && w1.frame === w0.frame && !w1.over ? `${standing.length} left` : null; } }
    L.flash = { txt, sub, t0: performance.now(), big: cheerBig }; L.monDirty = true; L.lastMph = (L.lastSpeed * 2.237).toFixed(1);
    if (watching) { big(txt, sub, 1700); $("#mph").textContent = `${L.lastMph} mph`; }
    if (cheerBig) { cheer(volAt(L.x, 4, 0.12), true); L.cheerT = 1.8; }
    // next: a full new rack, or sweep the fallen pins and leave the rest
    const frameDone = w1.over || w1.frame !== w0.frame;
    L.next = { rack: frameDone || w1.fresh, frameDone };
    if (mine && watching) renderSheet(L);
  }
  // ---- the pinsetter: drop the sweep bar, lift the standing pins, rake the deadwood into the pit, set the pins back ----
  const SW = 2.4;
  function beginSweep(L) {
    const ph = L.phys; L.phase = "sweep"; L.t = 0; clunk(volAt(L.x, BOWL.HEAD_PIN, 0.25));
    L.snap = ph.pins.map((p) => ({ x: p.b.position.x, y: p.b.position.y, z: p.b.position.z, q: new T.Quaternion(p.b.quaternion.x, p.b.quaternion.y, p.b.quaternion.z, p.b.quaternion.w), down: p.gone || ph.isDown(p), gone: p.gone, hide: false }));
    if (L.next.rack) L.snap.forEach((s) => (s.down = true));
    ph.hideBall(); L.ballM.visible = false;
  }
  function sweepTick(L, dt) {
    const t = (L.t += dt), bar = L.sweepBar, head = BOWL.HEAD_PIN;
    bar.position.y = t < 0.45 ? 1.4 - (t / 0.45) * 1.28 : t < 1.6 ? 0.12 : t < 1.95 ? 0.12 + ((t - 1.6) / 0.35) * 1.28 : 1.4;
    bar.position.z = t < 0.85 ? head + 0.32 : t < 1.45 ? head + 0.32 - ((t - 0.85) / 0.6) * 1.75 : t < 1.95 ? BOWL.PIT - 0.18 + ((t - 1.45) / 0.5) * 0.68 : head + 0.32;
    L.lift = t < 0.45 ? 0 : t < 0.85 ? (t - 0.45) / 0.4 : t < 1.9 ? 1 : t < 2.35 ? 1 - (t - 1.9) / 0.45 : 0;
    if (t > 0.85 && t < 1.45) L.snap.forEach((s) => { if (s.down && !s.gone && s.z > bar.position.z - 0.08) { s.z = bar.position.z - 0.08; if (s.y < 0) s.y = BOWL.PIN_COM; } if (s.down && s.z < BOWL.PIT - 0.15) s.hide = true; });
    if (t > 1.45) L.snap.forEach((s) => { if (s.down) s.hide = true; });
    L.pinsDirty = true;
    if (t >= SW) { if (L.next.rack) L.phys.rack(); else L.phys.sweep(); L.lift = 0; L.snap = null; L.phase = "next"; L.t = 0; L.pinsDirty = true; L.newRack = L.next.rack; }
  }
  // after a full new rack, the fresh pins come down from above
  const PIN_OFF = new T.Vector3(0, -BOWL.PIN_COM, 0);
  function drawPins(L) {
    const ph = L.phys, base = L.i * 10;
    ph.pins.forEach((p, k) => {
      let px, py, pz, q, hide = false, up = 0;
      if (L.snap) { const s = L.snap[k]; if (s.gone || s.hide) hide = true; px = s.x; py = s.y; pz = s.z; q = s.q; if (!s.down) up = 0.34 * L.lift; }
      else { if (p.gone) hide = true; px = p.b.position.x; py = p.b.position.y; pz = p.b.position.z; q = qT.set(p.b.quaternion.x, p.b.quaternion.y, p.b.quaternion.z, p.b.quaternion.w); }
      if (L.drop > 0 && !hide) up += L.drop * 0.5;
      if (hide) { PINS.setMatrixAt(base + k, ZERO); return; }
      vT.copy(PIN_OFF).applyQuaternion(q); pinD.position.set(L.x + px + vT.x, py + vT.y + up, pz + vT.z); pinD.quaternion.copy(q); pinD.scale.set(1, 1, 1); pinD.updateMatrix(); PINS.setMatrixAt(base + k, pinD.matrix);
    });
    PINS.instanceMatrix.needsUpdate = true;
  }

  // ---- computer players: walk up, think a moment, roll ----
  function cpuTurn(L, dt) {
    const pl = curP(L), p = pl.p; L.t += dt;
    if (pl.at === "seat" || pl.at === "up" || !pl.at) { if (pl.seat) sitAt(pl, null); pl.at = "walk"; pl.from = [p.g.position.x, p.g.position.z]; pl.wt = 0; rest(p); p.g.position.y = 0; L.plan = BOWL.plan(L.phys.standing(), pl.skill, pl.hand, Math.random); }
    if (pl.at === "walk") { pl.wt += dt; const k = Math.min(1, pl.wt / 1.8), tx = L.x + L.plan.x - pl.hand * 0.2 * pl.sc, tz = 3.9; const x = pl.from[0] + (tx - pl.from[0]) * k, z = pl.from[1] + (tz - pl.from[1]) * k; p.g.position.set(x, 0, z); p.g.rotation.y = k < 0.92 ? Math.atan2(-(tx - pl.from[0]), -(tz - pl.from[1])) : 0; poseWalk(p.inner, pl.wt * 7, 0.5); if (k >= 1) { pl.at = "stand"; pl.wt = 0; rest(p); } return; }
    if (pl.at === "stand") { if (!L.plan) L.plan = BOWL.plan(L.phys.standing(), pl.skill, pl.hand, Math.random); pl.wt += dt; p.arms[pl.hand > 0 ? 0 : 1].rotation.x = -0.9; L.ballM.material = pl.mat; L.ballM.visible = true; p.g.updateMatrixWorld(true); p.arms[pl.hand > 0 ? 0 : 1].localToWorld(handV.set(0, -0.58, 0.04)); L.ballM.position.copy(handV); if (pl.wt > 0.9) { pl.at = "up"; beginSwing(L, L.plan); L.plan = null; } }
  }
  function backToSeat(L, pl) { if (pl.kind === "me") { pl.p.g.position.set(0, 0, -50); pl.at = "seat"; return; } const s = freeSeat(L); if (s) sitAt(pl, s); }

  // ---- the lane's brain: called every frame ----
  function laneTick(L, dt) {
    if (L.drop > 0) { L.drop = Math.max(0, L.drop - dt * 2.2); L.pinsDirty = true; }
    if (L.cheerT > 0) { L.cheerT -= dt; L.game && L.game.players.forEach((pl, k) => { if (pl.at === "seat") { poseSit(pl.p.inner); poseCheer(pl.p.inner, performance.now() / 1000 + k); } else if (pl.p && pl.at !== "up") poseCheer(pl.p.inner, performance.now() / 1000); if (L.cheerT <= 0) { if (pl.at === "seat") { rest(pl.p); poseSit(pl.p.inner); } } }); }
    if (!L.game) return;
    const g = L.game;
    switch (L.phase) {
      case "next": {
        if (L.newRack) { L.newRack = false; L.drop = 1; }
        if (gameOver(g)) { L.phase = "over"; L.t = 0; L.monDirty = true; g.players.forEach((pl) => { if (pl.at !== "seat") backToSeat(L, pl); }); onGameOver(L); break; }
        // whose turn: stay on the same player until their frame is done
        if (L.next && L.next.frameDone) { const prev = curP(L); backToSeat(L, prev); do { g.cur = (g.cur + 1) % g.players.length; } while (BOWL.where(curP(L).rolls).over); L.next = null; }
        else if (BOWL.where(curP(L).rolls).over) { do { g.cur = (g.cur + 1) % g.players.length; } while (BOWL.where(curP(L).rolls).over); }
        L.next = null; L.monDirty = true; const pl = curP(L);
        if (pl.kind === "cpu") { L.phase = "cpu"; L.t = 0; if (pl.at !== "stand") pl.at = "seat"; }
        else { L.phase = "aim"; L.t = 0; L.aim = { x: pl.lastX ?? 0.18 * pl.hand, ang: 0, spin: pl.lastSpin ?? 0.4 * pl.hand }; if (ME.lane === L) enterAim(L); }
        break; }
      case "cpu": cpuTurn(L, dt); break;
      case "aim": if (ME.lane === L && ME.mode === "aim") aimTick(L, dt); else { const pl = curP(L); pl.p.g.position.set(0, 0, -50); } break;
      case "swing": swingTick(L, dt); break;
      case "roll": L.t += dt; if (L.st < RELEASE + 0.5) swingTick(L, dt); else if (curP(L).at === "up" && L.st < 9) { rest(curP(L).p); L.st = 9; } rollTick(L, dt); break;
      case "result": L.t += dt; if (L.t > 1.4) beginSweep(L); break;
      case "sweep": sweepTick(L, dt); break;
      case "over": L.t += dt; if (g.own === "npc" && L.t > 7) startGame(L, g.players.map((pl) => ({ name: pl.name, kind: "cpu", skill: pl.skill, hand: pl.hand, sc: pl.sc, bump: pl.bump, outfit: pl.p.inner.userData.outfit, lb: pl.lb })), "npc"); break;
    }
  }

  // ================= THE OVERHEAD SCORE SCREENS =================
  function drawMon(L) {
    const g = L.monT.userData.g, W = 1024, H = 512; L.monDirty = false;
    const gr = g.createLinearGradient(0, 0, 0, H); gr.addColorStop(0, "#0c2a44"); gr.addColorStop(1, "#06121a"); g.fillStyle = gr; g.fillRect(0, 0, W, H);
    g.textBaseline = "middle"; g.textAlign = "left"; g.fillStyle = "#3fe0c8"; g.font = `800 34px ${FONT}`; g.fillText(`LANE ${L.n}`, 24, 34);
    g.textAlign = "right"; g.fillStyle = "#ff6a55"; g.fillText("BAYSIDE BOWL", W - 24, 34);
    if (!L.game) { g.textAlign = "center"; g.fillStyle = "#eef6f8"; g.font = `800 64px ${FONT}`; g.fillText("OPEN LANE", W / 2, 230); g.font = `500 30px ${FONT}`; g.fillStyle = "#b8cfd6"; g.fillText("walk up and press E to bowl", W / 2, 300); L.monT.needsUpdate = true; return; }
    const ps = L.game.players, rowH = Math.min(100, 420 / ps.length), x0 = 170, fw = 70, tw = 96;
    ps.forEach((pl, r) => {
      const y = 70 + r * rowH, cur = r === L.game.cur && L.phase !== "over", F = BOWL.score(pl.rolls), w = BOWL.where(pl.rolls);
      if (cur) { g.fillStyle = "rgba(63,224,200,.16)"; g.fillRect(8, y, W - 16, rowH - 6); }
      g.textAlign = "left"; g.fillStyle = cur ? "#ffd25a" : "#eef6f8"; g.font = `700 ${Math.min(32, rowH * 0.36)}px ${FONT}`; g.fillText(pl.name.slice(0, 9).toUpperCase(), 20, y + rowH * 0.32);
      if (pl.bump) { g.fillStyle = "#ffb02a"; g.font = `600 18px ${FONT}`; g.fillText("bumpers", 20, y + rowH * 0.7); }
      for (let f = 0; f < 10; f++) {
        const fx = x0 + f * fw + (f === 9 ? 0 : 0), ww = f === 9 ? tw : fw - 4;
        g.strokeStyle = cur && w.frame === f && !w.over ? "#ffd25a" : "#2a4a5a"; g.lineWidth = 2; g.strokeRect(fx, y + 4, ww, rowH - 16);
        const mk = F[f].marks, nb = f === 9 ? 3 : 2;
        for (let b = 0; b < nb; b++) { const bx = fx + ww - (nb - b) * 24; g.strokeStyle = "#2a4a5a"; g.strokeRect(bx, y + 4, 24, 26); const m = f === 9 ? mk[b] : (mk[0] === "X" ? (b === 1 ? "X" : "") : mk[b]); if (m) { g.textAlign = "center"; g.font = `800 20px ${FONT}`; g.fillStyle = m === "X" ? "#ff6a55" : m === "/" ? "#3fe0c8" : "#eef6f8"; g.fillText(m, bx + 12, y + 18); } }
        if (F[f].total != null) { g.textAlign = "center"; g.fillStyle = "#eef6f8"; g.font = `700 ${Math.min(26, rowH * 0.3)}px ${FONT}`; g.fillText(String(F[f].total), fx + ww / 2, y + 4 + (rowH - 16) * 0.68); }
      }
      g.textAlign = "right"; g.fillStyle = "#ffd25a"; g.font = `800 ${Math.min(40, rowH * 0.45)}px ${FONT}`; g.fillText(String(BOWL.total(pl.rolls)), W - 18, y + rowH * 0.45);
    });
    if (L.phase === "over") { g.fillStyle = "rgba(6,18,26,.75)"; g.fillRect(0, H - 70, W, 70); g.textAlign = "center"; g.fillStyle = "#ffd25a"; g.font = `800 36px ${FONT}`; const best = ps.reduce((a, b) => (BOWL.total(b.rolls) > BOWL.total(a.rolls) ? b : a)); g.fillText(`GAME OVER · ${best.name.toUpperCase()} WINS WITH ${BOWL.total(best.rolls)}`, W / 2, H - 35); }
    // the big moment: STRIKE / SPARE / TURKEY with flying pins, or the count
    const fl = L.flash; if (fl) { const a = (performance.now() - fl.t0) / 1000; if (a > 2.4) L.flash = null; else {
      g.fillStyle = `rgba(6,18,26,${Math.min(0.85, a * 3)})`; g.fillRect(0, 0, W, H);
      if (fl.big) for (let k = 0; k < 10; k++) { const ang = k * 0.63 + a * 3, r = 60 + a * 260; const px = W / 2 + Math.cos(ang) * r, py = H / 2 + Math.sin(ang) * r * 0.55; g.save(); g.translate(px, py); g.rotate(ang * 2); g.fillStyle = "#f4f1e8"; g.beginPath(); g.ellipse(0, 10, 12, 24, 0, 0, 7); g.fill(); g.beginPath(); g.ellipse(0, -22, 7, 11, 0, 0, 7); g.fill(); g.fillStyle = "#c8302c"; g.fillRect(-7, -12, 14, 4); g.restore(); }
      const s = 1 + Math.max(0, 0.4 - a) * 1.5; g.save(); g.translate(W / 2, H / 2 - 10); g.scale(s, s); g.textAlign = "center"; g.font = `800 ${fl.txt.length > 8 ? 96 : 130}px ${FONT}`; g.fillStyle = fl.big ? "#ffd25a" : "#eef6f8"; g.shadowColor = fl.big ? "#ff6a55" : "#3fe0c8"; g.shadowBlur = 30; g.fillText(fl.txt, 0, 0); g.shadowBlur = 0; g.restore();
      if (fl.sub) { g.textAlign = "center"; g.font = `600 34px ${FONT}`; g.fillStyle = "#b8cfd6"; g.fillText(fl.sub, W / 2, H / 2 + 90); } } }
    L.monT.needsUpdate = true;
  }
  // the score sheet on your screen while you bowl
  function renderSheet(L) {
    const el = $("#sheet"); if (!L || !L.game) { el.style.display = "none"; return; }
    const g = L.game, rows = g.players.map((pl, r) => { const F = BOWL.score(pl.rolls), w = BOWL.where(pl.rolls);
      const cells = F.map((f, k) => { const nb = k === 9 ? 3 : 2, mk = k === 9 ? f.marks : (f.marks[0] === "X" ? ["", "X"] : f.marks); const st = BOWL.where(pl.rolls.slice(0, 0));
        return `<td class="fr${k === 9 ? " t" : ""}${r === g.cur && w.frame === k && !w.over ? " on" : ""}"><div class="mk">${Array.from({ length: nb }, (_, b) => `<span class="${mk[b] === "X" ? "x" : mk[b] === "/" ? "s" : ""}">${mk[b] || ""}</span>`).join("")}</div><div class="tt">${f.total ?? ""}</div></td>`; }).join("");
      return `<tr class="${r === g.cur && L.phase !== "over" ? "cur" : ""}"><td class="nm">${esc(pl.name)}${pl.bump ? ' <span style="color:#ffb02a;font-size:11px">bumpers</span>' : ""}</td>${cells}<td class="sum">${BOWL.total(pl.rolls)}</td></tr>`; }).join("");
    el.innerHTML = `<h3><b>Lane ${L.n}</b> · ${L.phase === "over" ? "game over" : (curP(L).kind === "me" ? "your turn" : esc(curP(L).name) + (curP(L).kind === "cpu" ? " is up" : "'s turn"))}</h3><table>${rows}</table>`; el.style.display = "block";
  }
  const esc = (s) => String(s).replace(/[&<>"]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" }[c]));

  // the leaderboard on the wall: your best, and the Lobby's (in Glowfin these come from Tower)
  const LOBBY_BEST = [["Sam", 214], ["Mia", 188], ["Leo", 171], ["Nia", 166], ["Kai", 152]];
  function drawBoard() { const g = BOARD.t.userData.g, W = 1024, H = 768; g.fillStyle = "#0c1a22"; g.fillRect(0, 0, W, H); g.strokeStyle = "#ffd25a"; g.lineWidth = 10; g.strokeRect(5, 5, W - 10, H - 10);
    g.textAlign = "center"; g.fillStyle = "#ffd25a"; g.font = `800 70px ${FONT}`; g.fillText("BAYSIDE BEST", W / 2, 90); g.font = `500 30px ${FONT}`; g.fillStyle = "#b8cfd6"; g.fillText("top games in the Lobby", W / 2, 140);
    const rows = LOBBY_BEST.concat(ME.best ? [["You", ME.best]] : []).sort((a, b) => b[1] - a[1]).slice(0, 6);
    rows.forEach(([n, s], k) => { const y = 220 + k * 82, me = n === "You"; g.fillStyle = me ? "rgba(63,224,200,.2)" : k % 2 ? "rgba(255,255,255,.04)" : "rgba(0,0,0,0)"; g.fillRect(60, y - 36, W - 120, 72); g.textAlign = "left"; g.font = `800 44px ${FONT}`; g.fillStyle = k === 0 ? "#ffd25a" : "#eef6f8"; g.fillText(`${k + 1}. ${n}`, 90, y + 14); g.textAlign = "right"; g.fillStyle = me ? "#3fe0c8" : "#ff6a55"; g.fillText(String(s), W - 90, y + 14); });
    BOARD.t.needsUpdate = true; }

  // ================= OTHER BOWLERS AND STAFF =================
  const NPC_GROUPS = [
    [0, [["Rosa", 0.75, 1], ["Dev", 0.6, 1], ["Ama", 0.5, -1]]],
    [2, [["Gus", 0.85, 1], ["Lou", 0.7, -1]]],
    [5, [["Jo", 0.55, 1], ["Remy", 0.65, 1], ["Tess", 0.45, 1]]],
    [7, [["Pip", 0.3, 1, 0.78, true], ["Ivy", 0.35, -1, 0.74, true], ["Mom", 0.6, 1, 1, false]]] // a kids party with bumpers
  ];
  const STAFF = [];
  function npcSetup() {
    NPC_GROUPS.forEach(([i, ps]) => startGame(LANES[i], ps.map(([name, skill, hand, sc, bump]) => ({ name, kind: "cpu", skill, hand, sc: sc || 1, bump: !!bump, lb: 9 + Math.round(skill * 6) })), "npc"));
    // stagger them so they are not all bowling at once
    NPC_GROUPS.forEach(([i], k) => { const L = LANES[i]; L.t = -k * 2.2; L.phase = "cpu"; L.game.players[0].at = "seat"; });
    const staff = (x, z, ry, col, outfit) => { const p = person(col, x, z, ry, outfit); STAFF.push(p); return p; };
    staff(10.2, 2.2, Math.PI / 2, "#c8302c", { acc: "cap", accC: "#c8302c" });            // shoe counter
    staff(-10.3, 2.4, -Math.PI / 2, "#f4f1e8", { acc: "cap", accC: "#f4f1e8" });          // snack bar cook
    const sitter = (x, z, ry, y) => { const p = person(null, x, z, ry); p.g.position.y = y; poseSit(p.inner); STAFF.push(p); p.sit = true; return p; };
    sitter(-8.35, 1.35, Math.PI / 2, 0.75 - 0.6); sitter(-8.35, 3.65, Math.PI / 2, 0.75 - 0.6);
    [[-8.6, 10.6, 0], [-8.6, 10.6, 2], [-6.0, 12.6, 1], [6.4, 12.8, 3]].forEach(([x, z, c]) => { const a = c * Math.PI / 2 + 0.4, cx = x + Math.cos(a) * 0.9, cz = z + Math.sin(a) * 0.9; sitter(cx, cz, Math.atan2(cx - x, cz - z), 0.49 - 0.6); });
    // people walking the concourse, one carrying a ball
    WALKERS.push({ p: person(null, -5, 10.3, 0), a: [-5.5, 10.3], b: [8.0, 10.3], k: 0, sp: 1.1 });
    WALKERS.push({ p: person(null, 3, 11.9, 0), a: [-4.5, 11.9], b: [4.5, 11.9], k: 0.4, sp: 0.9, ball: true });
    WALKERS.push({ p: person(null, 8, 6, 0), a: [8.1, 9.8], b: [8.1, 5.9], k: 0.7, sp: 0.8 });
    WALKERS.forEach((w) => { if (w.ball) { w.bm = add(new T.Mesh(ballGeo, BALLM[3]), 0, 0, 0); } });
  }
  const WALKERS = [];
  function walkersTick(dt, now) {
    WALKERS.forEach((w) => { const len = Math.hypot(w.b[0] - w.a[0], w.b[1] - w.a[1]); w.k += dt * w.sp / len; const u = w.k % 2, f = u < 1 ? u : 2 - u, dir = u < 1 ? 1 : -1;
      const x = w.a[0] + (w.b[0] - w.a[0]) * f, z = w.a[1] + (w.b[1] - w.a[1]) * f; w.p.g.position.set(x, 0, z); w.p.g.rotation.y = Math.atan2(-(w.b[0] - w.a[0]) * dir, -(w.b[1] - w.a[1]) * dir); poseWalk(w.p.inner, now * 7 + w.k * 3, 0.5);
      if (w.bm) { w.p.arms[0].rotation.x = -0.9; w.p.g.updateMatrixWorld(true); w.p.arms[0].localToWorld(handV.set(0, -0.58, 0.04)); w.bm.position.copy(handV); } });
    STAFF.forEach((p, k) => { if (p.sit) return; p.inner.rotation.y = Math.PI + Math.sin(now * 0.5 + k) * 0.25; p.arms[0].rotation.x = -0.3 - Math.max(0, Math.sin(now * 1.3 + k * 2)) * 0.5; });
  }

  // ================= COSMIC BOWLING =================
  const discoL = [plight("#ff4aff", 0, 18, -3, 3.8, -6), plight("#3affff", 0, 18, 3, 3.8, -10)]; LIGHTS.length -= 2;
  const disco = new T.Mesh(new T.SphereGeometry(0.35, 16, 12), new T.MeshPhongMaterial({ color: "#dfe4ee", shininess: 200, flatShading: true, emissive: "#333333" })); add(disco, 0, 4.4, -6); disco.visible = false; COSMIC.show.push(disco);
  function setCosmic(on) {
    COSMIC.on = on; LIGHTS.forEach(([l, i]) => (l.intensity = on ? i * 0.18 : i)); hemi.intensity = on ? 0.12 : 0.5; amb.intensity = on ? 0.06 : 0.2;
    discoL.forEach((l) => (l.intensity = on ? 1.4 : 0)); COSMIC.show.forEach((m) => (m.visible = on));
    pinM.emissive.set(on ? "#5a3aa8" : "#000000"); capGlowM.color.set(on ? "#5a7aff" : "#2a5aff"); markM.color.set(on ? "#b0ffb0" : "#ffffff"); laneM.emissive.set(on ? "#0a0820" : "#000000");
    S.background.set(on ? "#04030c" : "#081820"); S.fog.color.copy(S.background);
    toast(on ? "Cosmic bowling! Lights down, pins glowing." : "Lights back up.");
    beep(on ? 330 : 523, 0.2, "triangle", 0.05); setTimeout(() => beep(on ? 523 : 330, 0.25, "triangle", 0.05), 160);
  }

  // ================= CARDS: lane setup, shoes, balls, snacks, game over =================
  let cardBack = null;
  function openCard(html, mount, back) { ME.prev = ME.mode; ME.mode = "card"; setKeys(); if (document.pointerLockElement) document.exitPointerLock(); $("#cardIn").innerHTML = html; $("#card").hidden = false; cardBack = back || null; if (mount) mount($("#cardIn")); const f = $("#cardIn").querySelector(".btn"); f && f.focus(); }
  function closeCard() { $("#card").hidden = true; ME.mode = ME.prev === "card" ? "walk" : ME.prev || "walk"; if (ME.lane && ME.lane.phase === "aim" && ME.mode !== "walk") ME.mode = "aim"; setKeys(); if (cardBack) { const b = cardBack; cardBack = null; b(); } }
  function openSetup(L) {
    const FR = ["Sam", "Mia", "Leo", "Nia"]; const st = [{ name: ME.name, kind: "me", bump: false }];
    const draw = (el) => {
      el.querySelector("#pls").innerHTML = st.map((p, k) => `<div class="pl"><b>${k + 1}</b><input data-k="${k}" value="${esc(p.name)}" maxlength="10" aria-label="Name for player ${k + 1}"><button class="chip ${p.bump ? "on" : ""}" data-b="${k}" type="button">Bumpers ${p.bump ? "on" : "off"}</button>${k ? `<button class="chip" data-x="${k}" type="button" aria-label="Remove player ${k + 1}">Remove</button>` : `<span style="color:#86a3ad;font-size:12px">you</span>`}</div><div style="color:#86a3ad;font-size:12px;margin:-4px 0 0 44px">${p.kind === "me" ? "you bowl with your mouse" : p.kind === "pass" ? "a friend at this computer: pass the mouse when it is their turn" : "a computer bowler: it takes its own turns"}</div>`).join("");
      el.querySelector("#addP").disabled = st.length >= 4; el.querySelector("#addC").disabled = st.length >= 4;
      el.querySelectorAll("input[data-k]").forEach((i) => (i.oninput = () => (st[+i.dataset.k].name = i.value.trim() || `Player ${+i.dataset.k + 1}`)));
      el.querySelectorAll("[data-b]").forEach((b) => (b.onclick = () => { st[+b.dataset.b].bump = !st[+b.dataset.b].bump; draw(el); }));
      el.querySelectorAll("[data-x]").forEach((b) => (b.onclick = () => { st.splice(+b.dataset.x, 1); draw(el); }));
    };
    openCard(`<h2>Lane ${L.n}: start a game</h2><p>One to four players take turns on this lane, ten frames each. The screen over the lane keeps score. Bumpers keep the ball out of the gutters.</p><div id="pls" style="display:grid;gap:10px"></div>
      <div class="row"><button class="btn alt" id="addP" type="button">Add a friend at this computer</button><button class="btn alt" id="addC" type="button">Add a computer bowler</button></div>
      <div class="row"><button class="btn" id="startG" type="button">Start bowling</button><button class="btn alt" id="cancelG" type="button">Not now</button></div>`, (el) => {
      draw(el);
      el.querySelector("#addP").onclick = () => { st.push({ name: `Player ${st.length + 1}`, kind: "pass", bump: false }); draw(el); };
      el.querySelector("#addC").onclick = () => { const n = FR.find((f) => !st.some((p) => p.name === f)) || "Pal"; st.push({ name: n, kind: "cpu", bump: false }); draw(el); };
      el.querySelector("#cancelG").onclick = () => closeCard();
      el.querySelector("#startG").onclick = () => { ME.prev = "watch"; closeCard(); ME.lane = L; ME.mode = "watch"; startGame(L, st.map((p, k) => ({ name: p.name, kind: p.kind, bump: p.bump, skill: 0.55, hand: k === 2 ? -1 : 1, lb: 12 })), "me"); renderSheet(L); setKeys(); if (ME.shoes == null) toast("Tip: the shoe counter on the right rents bowling shoes.", 2600); lock(); };
    });
  }
  function openShoes() {
    openCard(`<h2>Rent bowling shoes</h2><p>Free, any size. Your shoes show on you when you bowl, and Glowfin remembers your pick for next time.</p><div class="grid">${SHOES.map(([n, a, b], k) => `<button class="opt ${ME.shoes === k ? "on" : ""}" data-s="${k}" type="button"><div class="shoe" style="background:linear-gradient(90deg,${a} 0 55%,${b} 55% 100%)"></div>${n}</button>`).join("")}<button class="opt ${ME.shoes == null ? "on" : ""}" data-s="-1" type="button"><div class="shoe" style="background:#2b3138"></div>My own shoes</button></div><div class="row"><button class="btn" id="okS" type="button">Done</button></div>`, (el) => {
      el.querySelectorAll("[data-s]").forEach((b) => (b.onclick = () => { const k = +b.dataset.s; ME.shoes = k < 0 ? null : k; meBody(); LANES.forEach((L) => L.game && L.game.players.forEach((pl) => { if (pl.kind === "me") pl.p = ME_P; })); hud(); save(); el.querySelectorAll("[data-s]").forEach((q) => q.classList.toggle("on", q === b)); beep(660, 0.08, "triangle", 0.04); }));
      el.querySelector("#okS").onclick = () => { closeCard(); if (ME.shoes != null) toast(`${SHOES[ME.shoes][0]} shoes on. Lace up!`); lock(); };
    });
  }
  function openBalls() {
    let lb = ME.lb, b = ME.ball;
    const draw = (el) => { el.querySelector("#lbs").innerHTML = [8, 9, 10, 11, 12, 13, 14, 15, 16].map((w) => `<button class="chip ${w === lb ? "on" : ""}" data-w="${w}" type="button">${w} lb</button>`).join(""); el.querySelector("#bcs").innerHTML = BALLS.map(([n, c1, c2], k) => `<button class="opt ${k === b ? "on" : ""}" data-c="${k}" type="button"><div class="sw" style="background:radial-gradient(circle at 35% 30%,${c2},${c1} 60%)"></div>${n}</button>`).join("");
      el.querySelectorAll("[data-w]").forEach((q) => (q.onclick = () => { lb = +q.dataset.w; draw(el); })); el.querySelectorAll("[data-c]").forEach((q) => (q.onclick = () => { b = +q.dataset.c; draw(el); })); };
    openCard(`<h2>Pick a house ball</h2><p>Lighter balls roll a little faster; heavier ones knock pins around harder. Most grown-ups like 12 to 15 lb.</p><div class="row" id="lbs"></div><div class="grid" id="bcs"></div><div class="row"><button class="btn" id="okB" type="button">Take this ball</button></div>`, (el) => {
      draw(el); el.querySelector("#okB").onclick = () => { ME.lb = lb; ME.ball = b; hud(); save(); closeCard(); toast(`${lb} lb ${BALLS[b][0]} ball. It's yours for the night.`); lock(); }; });
  }
  // food you can carry around and nibble (click to take a bite)
  const FOOD = {};
  const HELD = [["Nachos", "nachos"], ["Pizza slice", "pizza"], ["Hot dog", "hotdog"], ["Soft pretzel", "pretzel"], ["Big soda", "soda"], ["Ice cream sundae", "sundae"]].map(([n, k]) => {
    const g = new T.Group(); cam.add(g); g.position.set(0.26, -0.24, -0.55); g.visible = true;
    if (k === "nachos") { cyl(0.08, 0.06, 0.04, phong("#c8302c", 40), 0, 0, 0, 14, g); for (let i = 0; i < 9; i++) { const c = add(new T.Mesh(new T.ConeGeometry(0.03, 0.005, 3), nachoM), (Math.random() - 0.5) * 0.1, 0.025 + Math.random() * 0.02, (Math.random() - 0.5) * 0.1, g); c.rotation.set(Math.random(), Math.random() * 6, Math.random()); } cyl(0.05, 0.05, 0.01, lam("#ffd25a", "#553300"), 0, 0.03, 0, 12, g); }
    if (k === "pizza") { const sh = new T.Shape(); sh.moveTo(0, 0); sh.lineTo(-0.06, 0.16); sh.lineTo(0.06, 0.16); sh.lineTo(0, 0); const m = add(new T.Mesh(new T.ExtrudeGeometry(sh, { depth: 0.012, bevelEnabled: false }), lam("#ffcf5a", "#442200")), 0, 0, 0, g); m.rotation.x = -1.2; for (let i = 0; i < 4; i++) cyl(0.012, 0.012, 0.004, lam("#c8302c"), (i % 2 - 0.5) * 0.04, 0.04 + i * 0.012, -0.02 - i * 0.025, 8, g); }
    if (k === "hotdog") { const bn = cyl(0.03, 0.03, 0.16, lam("#e0a860"), 0, 0, 0, 10, g); bn.rotation.z = Math.PI / 2; const d = cyl(0.018, 0.018, 0.19, lam("#c8603a"), 0, 0.02, 0, 10, g); d.rotation.z = Math.PI / 2; box(0.15, 0.004, 0.008, lam("#ffd23a"), 0, 0.04, 0, g); }
    if (k === "pretzel") { const t = add(new T.Mesh(new T.TorusGeometry(0.05, 0.016, 8, 18), lam("#b8702a", "#221000")), 0, 0.02, 0, g); t.rotation.x = -1.1; }
    if (k === "soda") { cyl(0.04, 0.034, 0.16, phong("#ff6a55", 60), 0, 0.05, 0, 14, g); cyl(0.042, 0.042, 0.01, phong("#f4f1e8", 60), 0, 0.135, 0, 14, g); const s = cyl(0.004, 0.004, 0.14, glow("#3fe0c8"), 0.01, 0.19, 0, 6, g); s.rotation.z = 0.2; }
    if (k === "sundae") { cyl(0.05, 0.025, 0.06, phong("#f4f1e8", 90), 0, 0, 0, 14, g); [["#fff4e0", 0.04], ["#ff9ec0", 0.07]].forEach(([c, y], i) => add(new T.Mesh(new T.SphereGeometry(0.035 - i * 0.004, 12, 10), lam(c, "#222222")), 0, y, 0, g)); add(new T.Mesh(new T.SphereGeometry(0.01, 8, 6), glow("#ff2a4a")), 0, 0.105, 0, g); }
    return { n, g };
  });
  function openSnack() {
    openCard(`<h2>Bayside Bites</h2><p>Pick something to carry around. Click to take a bite. (In Glowfin it's all free, like the arcade diner.)</p><div class="grid">${HELD.map((h, k) => `<button class="opt" data-f="${k}" type="button">${h.n}</button>`).join("")}</div><div class="row"><button class="btn alt" id="noF" type="button">Nothing for now</button></div>`, (el) => {
      el.querySelectorAll("[data-f]").forEach((b) => (b.onclick = () => { HELD.forEach((h) => (h.g.visible = false)); FOOD.held = HELD[+b.dataset.f]; FOOD.held.g.visible = true; FOOD.held.g.scale.setScalar(1); FOOD.bites = 0; [880, 1175].forEach((q, i) => setTimeout(() => beep(q, 0.12, "triangle", 0.05), i * 140)); closeCard(); toast(`One ${FOOD.held.n.toLowerCase()}, coming right up!`); lock(); }));
      el.querySelector("#noF").onclick = () => { closeCard(); lock(); }; });
  }
  const bite = () => { if (!FOOD.held) return; FOOD.bites++; beep(220, 0.06, "square", 0.02); FOOD.held.g.scale.setScalar(Math.max(0.2, 1 - FOOD.bites * 0.2)); if (FOOD.bites >= 5) { FOOD.held.g.visible = false; FOOD.held = null; toast("All gone! The snack bar will make you another."); } };
  function onGameOver(L) {
    const g = L.game; L.monDirty = true; if (g.own !== "me") return;
    const me = g.players.find((p) => p.kind === "me"), sc = me ? BOWL.total(me.rolls) : 0, newBest = me && sc > ME.best;
    if (me) { ME.games++; if (newBest) ME.best = sc; ME.hist.push({ s: sc, d: new Date().toISOString().slice(0, 10) }); hud(); save(); drawBoard(); }
    if (ME.lane !== L) return;
    const rows = g.players.map((p) => [p.name, BOWL.total(p.rolls), p.str || 0]).sort((a, b) => b[1] - a[1]);
    setTimeout(() => { if (ME.lane !== L) return; big(newBest ? "NEW BEST!" : "GAME OVER", newBest ? `${sc}, saved to your account` : `${rows[0][0]} wins with ${rows[0][1]}`, 2200); }, 400);
    setTimeout(() => { if (ME.lane !== L) return; openCard(`<h2>Game over on lane ${L.n}</h2><div class="res">${rows.map(([n, s, x], k) => `<div><span>${k + 1}. ${esc(n)} <span style="color:#86a3ad">· ${x} strike${x === 1 ? "" : "s"}</span></span><b>${s}</b></div>`).join("")}</div>
      <p>${me ? `Your best ever: <b style="color:#ffd25a">${ME.best}</b> · games bowled: ${ME.games} · strikes: ${ME.strikes} · spares: ${ME.spares}${ME.turkeys ? ` · turkeys: ${ME.turkeys}` : ""}. Saved to your account.` : ""}</p>
      <div class="row"><button class="btn" id="again" type="button">Bowl again</button><button class="btn alt" id="done" type="button">Step away</button></div>`, (el) => {
        el.querySelector("#again").onclick = () => { ME.prev = "watch"; closeCard(); startGame(L, g.players.map((p) => ({ name: p.name, kind: p.kind, bump: p.bump, skill: p.skill, hand: p.hand, lb: p.lb })), "me"); renderSheet(L); lock(); };
        el.querySelector("#done").onclick = () => { closeCard(); endMyGame(L); stepAway(); lock(); }; }); }, 2700);
  }
  function endMyGame(L) { if (!L.game) return; L.game.players.forEach((pl) => { sitAt(pl, null); if (pl.kind !== "me") S.remove(pl.p.g); else pl.p.g.position.set(0, 0, -50); }); L.game = null; L.phase = "idle"; L.phys.rack(); L.pinsDirty = true; L.monDirty = true; L.guide.visible = false; L.bump.forEach((b) => (b.position.y = -0.2)); }

  // lanes you can walk up to
  LANES.forEach((L) => USE.push({ x: L.x, z: 4.7, r: 0.75, label: () => !L.game ? `Bowl on lane ${L.n}` : L.game.own === "me" ? `Back to your game on lane ${L.n}` : `Lane ${L.n}: ${L.game.players.map((p) => p.name).join(", ")} are bowling`,
    act: () => { if (!L.game) openSetup(L); else if (L.game.own === "me") { ME.lane = L; ME.mode = L.phase === "aim" ? "aim" : "watch"; if (ME.mode === "aim") enterAim(L); renderSheet(L); setKeys(); } else toast(`That's ${L.game.players[0].name}'s group. Lanes ${LANES.filter((q) => !q.game || q.game.own === "me").map((q) => q.n).join(", ")} are free.`); } }));

  // ================= YOUR TURN: aim, curve, power, roll =================
  const SPACE = { t: 0 }; const spacePow = () => { const s = ((performance.now() - SPACE.t) / 1100) % 2; return s < 1 ? s : 2 - s; };
  function enterAim(L) {
    ME.lane = L; ME.mode = "aim"; setKeys(); $("#aim").style.display = "flex"; renderSheet(L);
    const pl = curP(L); if (pl.kind === "pass") toast(`${esc(pl.name)}'s turn: pass the mouse!`, 2400); else if (pl.kind === "me" && BOWL.where(pl.rolls).frame === 0 && !pl.rolls.length) toast("Line up with <kbd>A</kbd><kbd>D</kbd>, aim with the mouse, then hold click and push forward to roll.", 3600);
    pl.p.g.position.set(L.x + L.aim.x - 0.2, 0, 3.9); rest(pl.p); pl.at = "stand"; L.guide.visible = true;
    L.phys.bumpers = pl.bump; L.bump.forEach((b) => (b.position.y = pl.bump ? 0.04 : -0.2)); curveUI(L);
  }
  // the full ball path, drawn as dashes from your feet to the pins (it bends where the lane gets dry, like your real ball)
  const NDASH = 46, PATH = new T.InstancedMesh(new T.PlaneGeometry(0.075, 0.26), new T.MeshBasicMaterial({ color: "#ffffff", transparent: true, opacity: 0.9, toneMapped: false, depthWrite: false }), NDASH);
  PATH.renderOrder = 5; PATH.frustumCulled = false; S.add(PATH); PATH.visible = false;
  for (let k = 0; k < NDASH; k++) PATH.setColorAt(k, new T.Color("#3fe0c8")); // made now so the loader warms the coloured version
  const ring = new T.Mesh(new T.RingGeometry(0.075, 0.115, 32), new T.MeshBasicMaterial({ color: "#ffd25a", transparent: true, toneMapped: false, depthWrite: false })); ring.rotation.x = -Math.PI / 2; ring.renderOrder = 5; S.add(ring); ring.visible = false;
  const dO = new T.Object3D(), cNear = new T.Color("#3fe0c8"), cFar = new T.Color("#ffd25a");
  const expectSpeed = (pl) => (5.6 + 0.6 * 3.8) * (1 - ((pl.kind === "me" ? ME.lb : pl.lb) - 12) * 0.012);
  function drawPath(L, pl) {
    const a = L.aim, v = expectSpeed(pl), D = -BOWL.HEAD_PIN, X = (z) => Math.max(-BOWL.LANE_HALF, Math.min(BOWL.LANE_HALF, BOWL.where2x(a.x, a.ang, v, a.spin, z)));
    for (let k = 0; k < NDASH; k++) { const z0 = (k + 0.25) / NDASH * D, z1 = z0 + 0.22, x0 = X(z0), x1 = X(z1);
      dO.position.set(L.x + (x0 + x1) / 2, 0.006, -(z0 + z1) / 2); dO.rotation.set(-Math.PI / 2, 0, Math.atan2(x1 - x0, z1 - z0)); dO.updateMatrix(); PATH.setMatrixAt(k, dO.matrix);
      PATH.setColorAt(k, z0 < 4.8 ? cNear : cFar); }
    PATH.instanceMatrix.needsUpdate = true; if (PATH.instanceColor) PATH.instanceColor.needsUpdate = true; PATH.visible = true;
    ring.position.set(L.x + X(D), 0.007, BOWL.HEAD_PIN); ring.visible = true;
    L.target = X(D);
  }
  const VIEW = { lane: false };
  const curveUI = (L) => { const s = L.aim.spin; $("#curve i").style.left = 50 - s * 45 + "%"; $("#cvT").textContent = Math.abs(s) < 0.08 ? "straight" : (s > 0 ? "hooks left" : "hooks right") + (Math.abs(s) > 0.66 ? ", big" : ""); };
  const K = {}; let mouseDown = false, flick = [];
  function aimTick(L, dt) {
    const pl = curP(L), a = L.aim, mv = (K.KeyD || K.ArrowRight ? 1 : 0) - (K.KeyA || K.ArrowLeft ? 1 : 0);
    if (mv) a.x = Math.max(-0.42, Math.min(0.42, a.x + mv * 0.7 * dt));
    if (K.KeyQ) { a.spin = Math.min(1, a.spin + dt * 1.2); curveUI(L); } if (K.KeyR) { a.spin = Math.max(-1, a.spin - dt * 1.2); curveUI(L); }
    const p = pl.p; p.g.position.set(L.x + a.x - pl.hand * 0.2, 0, 3.9); p.g.rotation.y = 0; p.arms[pl.hand > 0 ? 0 : 1].rotation.x = -1.25; p.arms[pl.hand > 0 ? 1 : 0].rotation.x = -1.0;
    p.g.updateMatrixWorld(true); p.arms[pl.hand > 0 ? 0 : 1].localToWorld(handV.set(0, -0.58, 0.04)); L.ballM.visible = true; L.ballM.material = pl.kind === "me" ? BALLM[ME.ball] : pl.mat; L.ballM.position.copy(handV);
    L.guide.visible = false; drawPath(L, pl);
    if (SPACE.t) $("#meter i").style.width = spacePow() * 100 + "%";
  }
  function roll(L, p01, side) {
    const pl = curP(L), a = L.aim, lb = pl.kind === "me" ? ME.lb : pl.lb;
    const speed = (5.6 + p01 * 3.8) * (1 - (lb - 12) * 0.012), spin = Math.max(-1, Math.min(1, a.spin + side));
    pl.lastX = a.x; pl.lastSpin = a.spin; $("#meter i").style.width = p01 * 100 + "%";
    beginSwing(L, { x: a.x, ang: a.ang, speed, spin }); ME.mode = "watch"; setKeys();
  }
  function stepAway() { const L = ME.lane; ME.lane = null; ME.mode = "walk"; $("#aim").style.display = "none"; $("#sheet").style.display = "none"; if (L) { P.x = L.x; P.z = 5.3; P.yaw = 0; P.pitch = -0.1; if (L.phase === "aim") { curP(L).p.g.position.set(0, 0, -50); L.guide.visible = false; L.ballM.visible = false; } } setKeys(); }

  // ================= WALKING =================
  const P = { x: 0, z: ZF - 1.4, yaw: 0, pitch: -0.04, eye: 1.62 };
  const locked = () => document.pointerLockElement === cv;
  const lock = () => { if (!locked() && cv.requestPointerLock) Promise.resolve(cv.requestPointerLock()).catch(() => {}); };
  cv.addEventListener("click", () => { audio(); if ($("#card").hidden && $("#start").hidden) lock(); });
  addEventListener("keydown", (e) => {
    if (!$("#card").hidden) { if (e.code === "Escape") closeCard(); return; }
    if (!$("#start").hidden) return;
    if (e.code === "Enter") { e.preventDefault(); const h = host(); if (h.chat) { if (document.pointerLockElement) document.exitPointerLock(); h.chat(); } return; }
    if (/^Digit[1-3]$/.test(e.code)) { const h = host(); if (h.emote) h.emote(["wave", "clap", "laugh"][+e.code.slice(5) - 1]); }
    K[e.code] = true; audio();
    if (e.code === "KeyE") { if (ME.lane) stepAway(); else if (P.near) P.near.act(); }
    if (e.code === "Escape" && ME.lane) stepAway();
    const L = ME.lane;
    if (L && ME.mode === "aim") {
      if (e.code === "KeyB") { const pl = curP(L); pl.bump = !pl.bump; L.phys.bumpers = pl.bump; L.bump.forEach((b) => (b.position.y = pl.bump ? 0.04 : -0.2)); toast(`Bumpers ${pl.bump ? "up" : "down"} for ${esc(pl.name)}`); L.monDirty = true; renderSheet(L); }
      if (e.code === "Space") { e.preventDefault(); if (!SPACE.t) SPACE.t = performance.now(); }
      if (e.code === "KeyV") { VIEW.lane = !VIEW.lane; toast(VIEW.lane ? "Lane view: out over the lane. <kbd>V</kbd> to go back." : "Back behind your bowler.", 1800); }
    }
    if (e.code === "Space") e.preventDefault();
  });
  addEventListener("keyup", (e) => { K[e.code] = false; if (e.code === "Space" && SPACE.t) { const p = spacePow(); SPACE.t = 0; if (ME.lane && ME.mode === "aim") roll(ME.lane, p, 0); } });
  addEventListener("wheel", (e) => { if (ME.mode === "aim" && ME.lane) { ME.lane.aim.spin = Math.max(-1, Math.min(1, ME.lane.aim.spin - Math.sign(e.deltaY) * 0.1)); curveUI(ME.lane); } }, { passive: true });
  addEventListener("mousemove", (e) => {
    const dx = e.movementX || 0, dy = e.movementY || 0;
    if (ME.mode === "walk") { if (!locked()) return; P.yaw -= dx * 0.0024; P.pitch = Math.max(-1.3, Math.min(1.3, P.pitch - dy * 0.0024)); }
    else if (ME.mode === "aim" && ME.lane) { if (!mouseDown) ME.lane.aim.ang = Math.max(-0.045, Math.min(0.045, ME.lane.aim.ang + dx * 0.00009)); else flick.push([performance.now(), dx, dy]); }
  });
  cv.addEventListener("mousedown", (e) => { if (e.button) return; audio(); if (ME.mode === "walk" && locked()) bite(); if (ME.mode === "aim") { mouseDown = true; flick = []; } });
  addEventListener("mouseup", () => { if (!mouseDown) return; mouseDown = false; if (ME.mode !== "aim" || !ME.lane) return;
    const now = performance.now(), rec = flick.filter((f) => now - f[0] < 160); const fy = -rec.reduce((a, f) => a + f[2], 0), fx = rec.reduce((a, f) => a + f[1], 0);
    if (fy < 14) { toast("Push the mouse forward while you hold the button to roll."); return; }
    roll(ME.lane, Math.max(0, Math.min(1, (fy - 14) / 300)), Math.max(-0.4, Math.min(0.4, -fx * 0.0025))); });
  function walk(dt) {
    const f = (K.KeyW || K.ArrowUp ? 1 : 0) - (K.KeyS || K.ArrowDown ? 1 : 0), s = (K.KeyD || K.ArrowRight ? 1 : 0) - (K.KeyA || K.ArrowLeft ? 1 : 0), sp = (K.ShiftLeft ? 5.2 : 3.2) * dt;
    if (f || s) { const nx = P.x + (-Math.sin(P.yaw) * f + Math.cos(P.yaw) * s) * sp, nz = P.z + (-Math.cos(P.yaw) * f - Math.sin(P.yaw) * s) * sp; const hit = (x, z) => COLL.some((b) => x > b[0] - 0.28 && x < b[2] + 0.28 && z > b[1] - 0.28 && z < b[3] + 0.28); if (!hit(nx, P.z)) P.x = nx; if (!hit(P.x, nz)) P.z = nz; }
    cam.position.set(P.x, P.eye, P.z); cam.rotation.set(P.pitch, P.yaw, 0); if (cam.fov !== 66) { cam.fov += (66 - cam.fov) * Math.min(1, dt * 5); if (Math.abs(cam.fov - 66) < 0.05) cam.fov = 66; cam.updateProjectionMatrix(); }
    let best = null, bd = 9; USE.forEach((u) => { const d = Math.hypot(u.x - P.x, u.z - P.z); const ang = Math.atan2(-(u.x - P.x), -(u.z - P.z)); const da = Math.abs(((ang - P.yaw + Math.PI * 3) % (Math.PI * 2)) - Math.PI); if (d < u.r + 0.9 && d < bd && (da < 1.1 || d < u.r)) { bd = d; best = u; } });
    P.near = best; const pr = $("#prompt"); if (best) { pr.style.display = "block"; pr.innerHTML = `<kbd>E</kbd>${typeof best.label === "function" ? best.label() : best.label}`; } else pr.style.display = "none";
  }
  // ================= CAMERA ON YOUR LANE =================
  const camT = new T.Vector3(), camL = new T.Vector3(), camLs = new T.Vector3(), mtx = new T.Matrix4(), qq = new T.Quaternion(), UP = new T.Vector3(0, 1, 0);
  let camK = 1;
  function laneCam(L, dt) {
    $("#prompt").style.display = "none"; const ph = L.phys, b = ph.ball.position; let k = 5;
    if ((L.phase === "roll" && ph.state === "rolling" && b.z < -1.5) || (L.phase === "roll" && ph.state === "settling")) { const bz = Math.max(b.z, -16.2); camT.set(L.x + b.x * 0.6, 0.85 + Math.max(0, bz + 4) * -0.004, Math.max(bz + 2.6, -14.2)); camL.set(L.x + b.x * 0.4, 0.12, Math.max(bz - 5, BOWL.HEAD_PIN - 0.5)); k = 7; }
    else if (L.phase === "result" || L.phase === "sweep" || (L.phase === "roll" && ph.state === "done")) { camT.set(L.x, 1.0, -14.4); camL.set(L.x, 0.35, BOWL.HEAD_PIN - 0.4); k = 3; }
    else if (L.phase === "aim" || L.phase === "swing" || (L.phase === "roll" && L.t < 0.5)) { const a = L.aim || { x: 0, ang: 0 }, tg = L.target ?? (a.x || 0), hand = L.game ? curP(L).hand || 1 : 1;
      // V: out over the lane, the arrows and the pins big in front of you
      if (VIEW.lane && L.phase === "aim") { camT.set(L.x + tg * 0.3, 2.9, -0.4); camL.set(L.x + tg * 0.6, 0, -13.5); }
      // normal: high behind your bowler, looking over their head, so nobody blocks the lane
      else { camT.set(L.x + (a.x || 0) * 0.5 - hand * 0.25, 3.05, 5.6); camL.set(L.x + tg * 0.5, 0, -12.5); }
      k = 4; }
    else { camT.set(L.x, 1.75, 7.9); camL.set(L.x, 0.5, -10); k = 2.5; }
    const fovT = L.phase === "aim" ? (VIEW.lane ? 50 : 46) : 62; if (Math.abs(cam.fov - fovT) > 0.05) { cam.fov += (fovT - cam.fov) * Math.min(1, dt * 4); cam.updateProjectionMatrix(); }
    cam.position.lerp(camT, Math.min(1, dt * k)); camLs.lerp(camL, Math.min(1, dt * k * 1.4)); mtx.lookAt(cam.position, camLs, UP); qq.setFromRotationMatrix(mtx); cam.quaternion.copy(qq);
    const e = new T.Euler().setFromQuaternion(cam.quaternion, "YXZ"); P.yaw = e.y; P.pitch = e.x;
  }

  // ================= MAIN LOOP =================
  let last = performance.now(), monTick = 0;
  let awake = !IN_LOBBY, running = false;
  const kick = () => { if (!running) { running = true; last = performance.now(); requestAnimationFrame(frame); } };
  function frame(now) {
    if (!awake && window.BB_READY) { running = false; return; }
    const dt = Math.min(0.05, (now - last) / 1000); last = now; const ts = now / 1000;
    LANES.forEach((L) => laneTick(L, dt));
    if (ME.mode === "card") {} else if (ME.lane) laneCam(ME.lane, dt); else walk(dt);
    LANES.forEach((L) => { if (L.pinsDirty || L.snap || L.drop > 0) { drawPins(L); L.pinsDirty = false; } });
    monTick += dt; if (monTick > 0.066) { monTick = 0; LANES.forEach((L) => { if (L.monDirty || L.flash) drawMon(L); }); if (ME.lane && ME.lane.flash == null && ME.lane.sheetDirty) renderSheet(ME.lane); }
    walkersTick(dt, ts); peopleFrame(dt);
    if (COSMIC.on) { disco.rotation.y += dt * 0.6; discoL[0].position.set(Math.sin(ts * 0.7) * 5, 3.6, -6 + Math.cos(ts * 0.5) * 6); discoL[1].position.set(Math.cos(ts * 0.6) * 5, 3.6, -9 + Math.sin(ts * 0.8) * 6); }
    if (FOOD.held) FOOD.held.g.position.y = -0.24 + (ME.mode === "walk" ? Math.sin(ts * 6) * 0.004 : 0);
    if (ME.lane && ME.mode !== "card" && ME.lane.phase !== "aim" && $("#aim").style.display !== "none" && ME.lane.phase === "over") $("#aim").style.display = "none";
    if (!(ME.lane && ME.mode === "aim" && ME.lane.phase === "aim")) { PATH.visible = false; ring.visible = false; }
    R.render(S, cam); requestAnimationFrame(frame);
  }
  // keep the on-screen sheet in step with the lane
  setInterval(() => { if (ME.lane) renderSheet(ME.lane); }, 500);

  // ================= LOADING: build everything, warm every shader, one hidden full render =================
  $("#ldI").style.width = "40%"; $("#ldT").textContent = "Setting the pins…";
  hud(); drawBoard(); LANES.forEach(drawMon); npcSetup(); LANES.forEach(drawPins);
  requestAnimationFrame(() => {
    // show every hidden thing once so its shader is built now, not when you first see it
    const hidden = []; S.traverse((o) => { if (o.isMesh && !o.visible) { hidden.push(o); o.visible = true; } }); HELD.forEach((h) => (h.g.visible = true));
    discoL.forEach((l) => (l.intensity = 0.001));
    $("#ldI").style.width = "70%"; $("#ldT").textContent = "Warming up the lights…";
    [[0, 8, 14, 0, 0, -6], [0, 1.6, 4, 0, 0.3, -18], [9, 1.6, 6, 11, 1, 2], [-9, 1.6, 6, -11, 1, 2]].forEach(([x, y, z, lx, ly, lz]) => { cam.position.set(x, y, z); cam.lookAt(lx, ly, lz); R.compile(S, cam); R.render(S, cam); });
    hidden.forEach((o) => (o.visible = false)); HELD.forEach((h) => (h.g.visible = false)); discoL.forEach((l) => (l.intensity = 0));
    cam.position.set(P.x, P.eye, P.z); cam.rotation.set(P.pitch, P.yaw, 0); R.render(S, cam);
    $("#ldI").style.width = "100%";
    setTimeout(() => { $("#load").hidden = true; $("#load").style.display = "none"; window.BB_READY = true; hud(); if (IN_LOBBY) { const h = host(); if (h.ready) h.ready(); } else { $("#start").hidden = false; $("#go").focus(); } }, 150);
    kick();
  });
  $("#go").onclick = () => { audio(); $("#start").hidden = true; setKeys(); lock(); };
  setKeys();

  // ================= GLOWFIN LOBBY HOOKUP =================
  // ---- other people in the alley: the same Boardwalk Toy Blocks people, with their name over their head ----
  const PEOPLE = new Map();
  const nameTag = (name, col) => { const t = tex(512, 96, (g) => { g.font = `700 46px ${FONT}`; const w = Math.min(500, g.measureText(name).width + 48); g.fillStyle = "rgba(7,8,26,.82)"; g.beginPath(); if (g.roundRect) g.roundRect(256 - w / 2, 8, w, 80, 40); else g.rect(256 - w / 2, 8, w, 80); g.fill(); g.strokeStyle = col; g.lineWidth = 5; g.stroke(); g.fillStyle = "#ffffff"; g.textAlign = "center"; g.textBaseline = "middle"; g.fillText(name, 256, 50); });
    const s = new T.Sprite(new T.SpriteMaterial({ map: t, depthTest: true, transparent: true, toneMapped: false })); s.scale.set(1.1, 0.21, 1); return s; };
  { const warm = nameTag("Glowfin", "#3FE0E8"); warm.position.set(0, -4, 0); S.add(warm); } // under the floor: builds the name tag shader while loading
  function setPeople(list) {
    const seen = new Set();
    (list || []).forEach((p) => {
      if (!p || p.id == null) return; const id = String(p.id); seen.add(id);
      const col = /^#[0-9a-f]{6}$/i.test(p.color || "") ? p.color : "#7AA7FF", nm = String(p.name || "Someone").slice(0, 18);
      let o = PEOPLE.get(id);
      if (o && (o.color !== col || o.name !== nm)) { S.remove(o.g); PEOPLE.delete(id); o = null; }
      if (!o) { const g = friend(col, 1); const tag = nameTag(nm, col); tag.position.y = 2.05 / 1.08; g.add(tag); S.add(g); o = { g, name: nm, color: col, x: +p.x || 0, z: +p.z || 0, yaw: +p.yaw || 0, w: 0 }; PEOPLE.set(id, o); }
      o.tx = +p.x || 0; o.tz = +p.z || 0; o.tyaw = +p.yaw || 0; o.act = p.act || "";
    });
    PEOPLE.forEach((o, id) => { if (!seen.has(id)) { S.remove(o.g); PEOPLE.delete(id); } });
  }
  function peopleFrame(dt) {
    const k = Math.min(1, dt * 10), now = performance.now() / 1000;
    PEOPLE.forEach((o) => {
      const mv = Math.hypot(o.tx - o.x, o.tz - o.z); o.x += (o.tx - o.x) * k; o.z += (o.tz - o.z) * k;
      let d = o.tyaw - o.yaw; d = Math.atan2(Math.sin(d), Math.cos(d)); o.yaw += d * k;
      o.g.position.set(o.x, 0, o.z); o.g.rotation.y = o.yaw + Math.PI;
      if (o.act === "wave" || o.act === "clap" || o.act === "laugh") poseCheer(o.g, now);
      else { o.w += mv > 0.02 ? dt * 9 : 0; poseWalk(o.g, o.w, mv > 0.02 ? 0.6 : 0); }
    });
  }
  // where you are, for the other people in the alley: on a lane you stand on its approach
  const meSpot = () => { const L = ME.lane; if (L) return { x: L.x + ((L.aim && L.aim.x) || 0), z: 3.9, yaw: 0 }; return { x: P.x, z: P.z, yaw: P.yaw }; };

  // ---- what the Lobby page calls ----
  window.GF_BOWL = {
    me: () => { const m = meSpot(); return { x: +m.x.toFixed(3), z: +m.z.toFixed(3), yaw: +m.yaw.toFixed(3), h: 0, cr: 0, sit: -1 }; },
    setPeople,
    onFull() {},
    setGame() {}, hint() {}, // Hide and seek and Tag are played in the Cinema
    arrive() { if (ME.lane) stepAway(); if (!$("#card").hidden) closeCard(); P.x = 0; P.z = ZF - 1.4; P.yaw = 0; P.pitch = -0.04; },
    begin() { awake = true; try { window.focus(); } catch (e) {} if (cv.focus) cv.focus({ preventScroll: true }); setKeys(); if (!MUTED) audio(); if (AC && AC.state === "suspended") AC.resume().catch(() => {}); if (cv.requestPointerLock) Promise.resolve(cv.requestPointerLock()).catch(() => {}); kick(); },
    letGo() { awake = false; Object.keys(K).forEach((k) => (K[k] = false)); if (document.pointerLockElement === cv) document.exitPointerLock(); if (AC && AC.state === "running") AC.suspend().catch(() => {}); },
    setFast(fast) { R.setPixelRatio(fast ? 1 : Math.min(devicePixelRatio || 1, 1.5)); resize(); },
    quiet() { MUTED = true; if (AC) AC.suspend().catch(() => {}); },
  };
  // for the robot checks and the screenshots
  window.BB = { PEOPLE, PATH, ring, VIEW, LANES, ME, P, cam, R, S, BOWL, USE, COLL, render: () => R.render(S, cam), startGame, enterAim, roll, stepAway, openSetup, openShoes, openBalls, openSnack, setCosmic, laneTick, walk, laneCam, curP, renderSheet, closeCard, drawMon, K };
})();
