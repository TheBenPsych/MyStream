#!/usr/bin/env node
/*
 * The Glowfin logo: "Light trails" (Ben picked it 2026-12-23: "Go with light trails").
 *
 * Five streaks of light leave one point low on the left and sweep up into the shape of a fin, purple at the
 * bottom to aqua at the top. No blur and no glow. The word "Glowfin" beside it is one white word in Sora
 * SemiBold (Lexend stays for every other word). The app icon and TV banner sit on one plain night colour.
 *
 * One logo (polish round 4 L1, Ben 2026-12-15: "Shouldn't our logo always consistently look the same?"): this
 * drawing is the logo EVERYWHERE, the side menu and small lockups included. The one exception is the browser
 * tab (16 dots tall), where five thin streaks turn to a smudge: there it is the same fin in three streaks.
 *
 * Run from the repo root:  node tools/brand/glowfin-logo.js
 * Makes: the app's logo + launcher vectors and PNGs, the TV banner PNGs, the browser's icons and logo
 * pictures, the desktop app's logo and icon, and the README's logo. Needs Playwright (preinstalled in the
 * cloud sessions) for the PNGs.
 */
const fs = require("fs");
const path = require("path");

const ROOT = path.resolve(__dirname, "..", "..");
const RES = path.join(ROOT, "app/src/main/res");
const WEB = path.join(ROOT, "server/web");
const NIGHT = "#0B0C12";

// ---------- Colours: aqua (the top streak) to purple (the bottom one) ----------
const RAY = ["#5BF0E4", "#33C9F2", "#4C97FA", "#7F6DF4", "#B45CE8"];
const rgb = (h) => [1, 3, 5].map((i) => parseInt(h.slice(i, i + 2), 16));
const blend = (a, b, k) => {
  const A = rgb(a), B = rgb(b);
  return "#" + A.map((v, i) => Math.round(v + (B[i] - v) * k).toString(16).padStart(2, "0")).join("");
};
const ray = (t) => {
  const at = Math.min(Math.max(t, 0), 1) * (RAY.length - 1), i = Math.min(Math.floor(at), RAY.length - 2);
  return blend(RAY[i], RAY[i + 1], at - i);
};

// ---------- The drawing, in a 100 x 100 space ----------
// Curve k (0 = the bottom of the fin, 1 = its top edge). Every curve leaves the same point.
const START = [3, 88];
const curve = (k) => [START, [35 - 11 * k, 93 - 41 * k], [66 - 14 * k, 93 - 76 * k], [97 - k, 87 - 84 * k]];
// The fin's back edge: the streaks end on this line
const BACK = [[96, 0], [82, 28], [79, 58], [95, 100]];

const lerp = (a, b, t) => [a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t];
/** Cuts the curve [c] at [t]: the piece before it and the piece after it */
function split(c, t) {
  const a = lerp(c[0], c[1], t), b = lerp(c[1], c[2], t), d = lerp(c[2], c[3], t);
  const e = lerp(a, b, t), f = lerp(b, d, t), g = lerp(e, f, t);
  return [[c[0], a, e, g], [g, f, d, c[3]]];
}
const pointAt = (c, t) => split(c, t)[0][3];
/** Where [test] turns true between 0 and 1 */
function solve(test) {
  let lo = 0, hi = 1;
  for (let i = 0; i < 50; i++) { const m = (lo + hi) / 2; if (test(m)) hi = m; else lo = m; }
  return hi;
}
const backAt = (y) => solve((v) => pointAt(BACK, v)[1] >= y);
/** Curve k up to the back edge, and how far down the back edge that is */
function toBack(k) {
  const c = curve(k);
  const t = solve((u) => { const p = pointAt(c, u); return p[0] >= pointAt(BACK, backAt(p[1]))[0]; });
  const cut = split(c, t)[0];
  return { cut, v: backAt(cut[3][1]) };
}
/** The streaks, bottom to top: each one's outline (three curves joined up) and its fade from dark tail to bright tip */
function streaks(count, gap) {
  const list = [];
  for (let i = 0; i < count; i++) {
    const k0 = i / count, k1 = (i + 1) / count - (i < count - 1 ? gap : 0), c = ray(1 - i / (count - 1));
    const top = toBack(k1), low = toBack(k0);
    const back = split(split(BACK, low.v)[0], top.v / low.v)[1];
    list.push({
      curves: [top.cut, back, [...low.cut].reverse()],
      from: [6, 88],
      to: [92, 88 - 42 * (k0 + k1)],
      stops: [[0, blend(c, "#1a1260", 0.5)], [0.5, c], [1, blend(c, "#ffffff", 0.4)]],
    });
  }
  return list;
}
const FULL = streaks(5, 0.055);
const SMALL = streaks(3, 0.1);

// ---------- Placing it ----------
const n = (v) => +v.toFixed(3);
/** The drawing's real edges, so it is centred by what you see */
function box(list) {
  const pts = list.flatMap((s) => s.curves.flatMap((c) => Array.from({ length: 101 }, (_, i) => pointAt(c, i / 100))));
  const xs = pts.map((p) => p[0]), ys = pts.map((p) => p[1]);
  return { x0: Math.min(...xs), y0: Math.min(...ys), x1: Math.max(...xs), y1: Math.max(...ys) };
}
/** A transform into a square of side [side], the drawing [size] tall/wide (the larger), centred */
function fit(list, side, size) {
  const b = box(list), w = b.x1 - b.x0, h = b.y1 - b.y0;
  const s = size / Math.max(w, h);
  const ox = side / 2 - (b.x0 + w / 2) * s, oy = side / 2 - (b.y0 + h / 2) * s;
  return ([x, y]) => [n(ox + x * s), n(oy + y * s)];
}
const pathOf = (P, s) => "M" + P(s.curves[0][0]).join(",") + s.curves.map((c) => ` C${c.slice(1).map((p) => P(p).join(",")).join(" ")}`).join("") + " Z";

// ---------- Android vector drawables ----------
const hex8 = (hex) => "#FF" + hex.slice(1).toUpperCase();
function vector({ side, dp, body }) {
  return `<?xml version="1.0" encoding="utf-8"?>
<!-- Made by tools/brand/glowfin-logo.js (the "Light trails" logo). Don't edit by hand. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="${dp}dp"
    android:height="${dp}dp"
    android:viewportWidth="${side}"
    android:viewportHeight="${side}">
${body}
</vector>
`;
}
function vMark(P, mono) {
  return FULL.map((s) => {
    if (mono) return `    <path android:fillColor="#FFFFFFFF" android:pathData="${pathOf(P, s)}" />`;
    const a = P(s.from), b = P(s.to);
    return `    <path android:pathData="${pathOf(P, s)}">
        <aapt:attr name="android:fillColor">
            <gradient android:type="linear" android:startX="${a[0]}" android:startY="${a[1]}" android:endX="${b[0]}" android:endY="${b[1]}">
${s.stops.map(([o, c]) => `                <item android:offset="${o}" android:color="${hex8(c)}" />`).join("\n")}
            </gradient>
        </aapt:attr>
    </path>`;
  }).join("\n");
}

// ---------- SVG ----------
/** The logo as an SVG in a square of [side], the drawing [size] wide */
function svg(list, side, size) {
  const P = fit(list, side, size);
  let defs = "", body = "";
  list.forEach((s, i) => {
    const a = P(s.from), b = P(s.to);
    defs += `<linearGradient id="g${i}" gradientUnits="userSpaceOnUse" x1="${a[0]}" y1="${a[1]}" x2="${b[0]}" y2="${b[1]}">${s.stops.map(([o, c]) => `<stop offset="${o}" stop-color="${c}"/>`).join("")}</linearGradient>`;
    body += `<path d="${pathOf(P, s)}" fill="url(#g${i})"/>`;
  });
  return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${side} ${side}"><defs>${defs}</defs>${body}</svg>\n`;
}

const write = (p, s) => {
  fs.mkdirSync(path.dirname(p), { recursive: true });
  fs.writeFileSync(p, s);
  console.log("wrote", path.relative(ROOT, p));
};

// The app's logo picture (BenflixMark), at every size
write(path.join(RES, "drawable/glowfin_mark.xml"), vector({ side: 100, dp: 48, body: vMark(fit(FULL, 100, 100)) }));
// Launcher (adaptive icon, 108dp, safe circle 66dp): plain night, the fin 42dp wide, centred
const LAUNCH = fit(FULL, 108, 42);
write(path.join(RES, "drawable/ic_launcher_background.xml"), vector({ side: 108, dp: 108, body: `    <path android:fillColor="${hex8(NIGHT)}" android:pathData="M0,0H108V108H0Z" />` }));
write(path.join(RES, "drawable/ic_launcher_foreground.xml"), vector({ side: 108, dp: 108, body: vMark(LAUNCH) }));
write(path.join(RES, "drawable/ic_launcher_monochrome.xml"), vector({ side: 108, dp: 108, body: vMark(LAUNCH, true) }));

// Browser + desktop pictures
const MARK_SVG = svg(FULL, 100, 100);
const SMALL_SVG = svg(SMALL, 64, 62);
write(path.join(WEB, "img/glowfin-mark.svg"), MARK_SVG);
write(path.join(ROOT, "desktop/app/glowfin-mark.svg"), MARK_SVG);
// Tab icon: the three-streak fin, no box behind it, filling the little square
write(path.join(WEB, "icons/fin.svg"), SMALL_SVG);

// ---------- PNGs (Playwright) ----------
async function pngs() {
  const { chromium } = require("playwright");
  const browser = await chromium.launch();
  const page = await browser.newPage({ deviceScaleFactor: 1 });
  const font = (f) => "data:font/ttf;base64," + fs.readFileSync(path.join(RES, "font", f)).toString("base64");
  const css = `@font-face{font-family:Logo;src:url(${font("glowfin_sora_semibold.ttf")})}
html,body{margin:0;background:transparent}`;
  async function shot(file, w, h, html) {
    await page.setViewportSize({ width: w, height: h });
    await page.setContent(`<!doctype html><style>${css}</style>${html}`);
    await page.evaluate(() => document.fonts.ready);
    fs.mkdirSync(path.dirname(file), { recursive: true });
    await page.screenshot({ path: file, omitBackground: true, clip: { x: 0, y: 0, width: w, height: h } });
    console.log("wrote", path.relative(ROOT, file));
  }
  const img = (s, size) => `<img src="data:image/svg+xml;base64,${Buffer.from(s).toString("base64")}" width="${size}" height="${size}" style="display:block">`;
  // An app icon: plain night square (rounded or round) with the fin, the same size as the adaptive icon
  const icon = (px, round) => {
    const r = round ? "50%" : px * 0.2 + "px";
    return `<div style="width:${px}px;height:${px}px;border-radius:${r};background:${NIGHT};display:grid;place-items:center">${img(MARK_SVG, Math.round(px * 42 / 72))}</div>`;
  };
  const dens = { mdpi: 48, hdpi: 72, xhdpi: 96, xxhdpi: 144, xxxhdpi: 192 };
  for (const [d, px] of Object.entries(dens)) {
    await shot(path.join(RES, `mipmap-${d}/ic_launcher.png`), px, px, icon(px, false));
    await shot(path.join(RES, `mipmap-${d}/ic_launcher_round.png`), px, px, icon(px, true));
  }
  // The fin beside its word (the same shape as BenflixWordLogo and the browser's .logo): [word] = the letters' size
  const lockup = (w, h, word, back) =>
    `<div style="width:${w}px;height:${h}px;background:${back};display:flex;align-items:center;justify-content:center;gap:${word * 0.38}px">${img(MARK_SVG, Math.round(word * 1.47))}<span style="font-family:Logo;font-size:${word}px;line-height:1;letter-spacing:-.045em;white-space:nowrap;color:#F1F2F5">Glowfin</span></div>`;
  // TV banner: the logo on plain night (320 x 180 at mdpi)
  const banner = (w) => lockup(w, w * 9 / 16, w * 0.137, NIGHT);
  const bdens = { mdpi: 320, hdpi: 480, xhdpi: 640, xxhdpi: 960, xxxhdpi: 1280 };
  for (const [d, w] of Object.entries(bdens)) await shot(path.join(RES, `mipmap-${d}/ic_banner.png`), w, w * 9 / 16, banner(w));
  // Browser tab + bookmark icons, no box: three streaks at 16 dots, the full logo once there's room
  await shot(path.join(WEB, "icons/fin-16.png"), 16, 16, img(SMALL_SVG, 16));
  for (const px of [32, 48]) await shot(path.join(WEB, `icons/fin-${px}.png`), px, px, img(svg(FULL, 64, 62), px));
  // Big icons (phone home screen, installed app): plain night square, no rounding (the phone rounds it, sometimes
  // to a full circle, so the fin's tips stay inside the middle 80%)
  const big = (px) => `<div style="width:${px}px;height:${px}px;background:${NIGHT};display:grid;place-items:center">${img(MARK_SVG, Math.round(px * 0.56))}</div>`;
  for (const px of [180, 192, 512]) await shot(path.join(WEB, `icons/fin-${px}.png`), px, px, big(px));
  await shot(path.join(ROOT, "desktop/app/icon.png"), 512, 512, icon(512, false));
  await shot(path.join(ROOT, "docs/readme/logo.png"), 1400, 400, lockup(1400, 400, 190, NIGHT));
  await browser.close();
}
pngs().catch((e) => { console.error(e); process.exit(1); });
