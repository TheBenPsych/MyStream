#!/usr/bin/env node
/*
 * Calm Glowfin logo files (calm redesign batch 3b, Ben approved G1, G3 and G7 on 2026-12-02).
 *
 * The fin is drawn crisp: the same shape and purple > blue > aqua colours as the F2 logo, but no blurred glow,
 * no bright rim and no glowing reflection. Under it sit three clean water lines that fade out. At tiny sizes
 * (the menu, a browser tab) it is the fin alone. The word "Glowfin" uses Quicksand (Lexend stays for every
 * other word). The app icon and TV banner sit on one plain night colour.
 *
 * Run from the repo root:  node tools/brand/calm-logo.js
 * Makes: the app's logo + launcher vectors and PNGs, the TV banner PNGs, the browser's icons and logo
 * pictures, and the desktop app's icon. Needs Playwright (preinstalled in the cloud sessions) for the PNGs.
 */
const fs = require("fs");
const path = require("path");

const ROOT = path.resolve(__dirname, "..", "..");
const RES = path.join(ROOT, "app/src/main/res");
const WEB = path.join(ROOT, "server/web");
const NIGHT = "#0B0C12";
const C = { purple: "#A55BE0", blue: "#1FA8E6", aqua: "#3FE0E8" };

// The fin and its water lines, in "mark units" (the same space as the approved F2 drawing)
const FIN = [["M", 17, 64], ["C", 29, 45, 46, 24, 79, 13], ["C", 72, 31, 70, 48, 81, 64], ["Z"]];
const LINES = [
  { x: 17, y: 69, w: 64, h: 4, a: 0.75 },
  { x: 25, y: 76, w: 50, h: 3.4, a: 0.5 },
  { x: 34, y: 82.4, w: 34, h: 3, a: 0.3 },
];
// Bounding boxes (mark units), used to centre the drawing in every square
const BOX_FULL = { x0: 17, y0: 13, x1: 81, y1: 85.4 };
const BOX_FIN = { x0: 17, y0: 13, x1: 81, y1: 64 };

const n = (v) => +v.toFixed(3);
/** A transform from mark units into a square of side [side], the drawing [size] tall/wide (the larger), centred */
function fit(box, side, size) {
  const w = box.x1 - box.x0, h = box.y1 - box.y0;
  const s = size / Math.max(w, h);
  const ox = side / 2 - (box.x0 + w / 2) * s;
  const oy = side / 2 - (box.y0 + h / 2) * s;
  return { s, P: (x, y) => [n(ox + x * s), n(oy + y * s)] };
}
function finPath(t) {
  return FIN.map((c) => {
    if (c[0] === "Z") return "Z";
    const pts = [];
    for (let i = 1; i < c.length; i += 2) pts.push(t.P(c[i], c[i + 1]).join(","));
    return c[0] + pts.join(" ");
  }).join(" ");
}
function pillPath(t, l) {
  const [x0, y0] = t.P(l.x, l.y), [x1, y1] = t.P(l.x + l.w, l.y + l.h);
  const r = n((y1 - y0) / 2);
  return `M${n(x0 + r)},${y0} H${n(x1 - r)} A${r},${r} 0 0 1 ${n(x1 - r)},${y1} H${n(x0 + r)} A${r},${r} 0 0 1 ${n(x0 + r)},${y0} Z`;
}
// The fin's fade runs from its bottom-left corner to its top-right corner (like the SVG objectBoundingBox 0,1 > 1,0)
const finGrad = (t) => ({ a: t.P(17, 64), b: t.P(81, 13), stops: [[0, C.purple], [0.6, C.blue], [1, C.aqua]] });
const lineGrad = (t, l) => ({ a: t.P(l.x, 0), b: t.P(l.x + l.w, 0), stops: [[0, C.purple], [1, C.aqua]] });

// ---------- Android vector drawables ----------
const hex8 = (hex, a = 1) => "#" + Math.round(a * 255).toString(16).padStart(2, "0").toUpperCase() + hex.slice(1).toUpperCase();
function vGrad(g, alpha = 1) {
  return `        <aapt:attr name="android:fillColor">
            <gradient android:type="linear" android:startX="${g.a[0]}" android:startY="${g.a[1]}" android:endX="${g.b[0]}" android:endY="${g.b[1]}">
${g.stops.map(([o, c]) => `                <item android:offset="${o}" android:color="${hex8(c, alpha)}" />`).join("\n")}
            </gradient>
        </aapt:attr>`;
}
function vector({ side, dp, body }) {
  return `<?xml version="1.0" encoding="utf-8"?>
<!-- Made by tools/brand/calm-logo.js (calm Glowfin logo, batch 3b). Don't edit by hand. -->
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
function vMark(t, lines, mono) {
  let s = mono
    ? `    <path android:fillColor="#FFFFFFFF" android:pathData="${finPath(t)}" />\n`
    : `    <path android:pathData="${finPath(t)}">\n${vGrad(finGrad(t))}\n    </path>\n`;
  if (lines) {
    for (const l of LINES) {
      s += mono
        ? `    <path android:fillColor="${hex8("#FFFFFF", l.a)}" android:pathData="${pillPath(t, l)}" />\n`
        : `    <path android:pathData="${pillPath(t, l)}">\n${vGrad(lineGrad(t, l), l.a)}\n    </path>\n`;
    }
  }
  return s.trimEnd();
}

// ---------- SVG ----------
let gid = 0;
function sGrad(g) {
  const id = "g" + gid++;
  return { id, def: `<linearGradient id="${id}" gradientUnits="userSpaceOnUse" x1="${g.a[0]}" y1="${g.a[1]}" x2="${g.b[0]}" y2="${g.b[1]}">${g.stops.map(([o, c]) => `<stop offset="${o}" stop-color="${c}"/>`).join("")}</linearGradient>` };
}
function sMark(t, lines) {
  let defs = "", body = "";
  const f = sGrad(finGrad(t));
  defs += f.def;
  body += `<path d="${finPath(t)}" fill="url(#${f.id})"/>`;
  if (lines) {
    for (const l of LINES) {
      const g = sGrad(lineGrad(t, l));
      defs += g.def;
      body += `<path d="${pillPath(t, l)}" fill="url(#${g.id})" opacity="${l.a}"/>`;
    }
  }
  return { defs, body };
}
function svg(side, { lines, size, bg, radius }) {
  gid = 0;
  const t = fit(lines ? BOX_FULL : BOX_FIN, side, size);
  const m = sMark(t, lines);
  const back = bg ? `<rect width="${side}" height="${side}" rx="${radius || 0}" fill="${bg}"/>` : "";
  return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${side} ${side}"><defs>${m.defs}</defs>${back}${m.body}</svg>\n`;
}

const write = (p, s) => {
  fs.mkdirSync(path.dirname(p), { recursive: true });
  fs.writeFileSync(p, s);
  console.log("wrote", path.relative(ROOT, p));
};

// The app's logo pictures (BenflixMark): the fin with its water lines, and the fin alone for tiny sizes
write(path.join(RES, "drawable/glowfin_mark.xml"), vector({ side: 100, dp: 48, body: vMark(fit(BOX_FULL, 100, 100), true) }));
write(path.join(RES, "drawable/glowfin_fin.xml"), vector({ side: 100, dp: 48, body: vMark(fit(BOX_FIN, 100, 100), false) }));
// Launcher (adaptive icon, 108dp, safe circle 66dp): plain night, the calm fin + lines 42dp tall, centred
const LAUNCH = fit(BOX_FULL, 108, 42);
write(path.join(RES, "drawable/ic_launcher_background.xml"), vector({ side: 108, dp: 108, body: `    <path android:fillColor="${hex8(NIGHT)}" android:pathData="M0,0H108V108H0Z" />` }));
write(path.join(RES, "drawable/ic_launcher_foreground.xml"), vector({ side: 108, dp: 108, body: vMark(LAUNCH, true) }));
write(path.join(RES, "drawable/ic_launcher_monochrome.xml"), vector({ side: 108, dp: 108, body: vMark(LAUNCH, true, true) }));
for (const old of ["drawable/ic_launcher_fin.xml", "drawable-nodpi/ic_launcher_glow.png", "drawable-nodpi/glowfin_mark.png"]) {
  const p = path.join(RES, old);
  if (fs.existsSync(p)) { fs.unlinkSync(p); console.log("removed", path.relative(ROOT, p)); }
}

// Browser + desktop pictures
const MARK_SVG = svg(100, { lines: true, size: 100 });
const FIN_SVG = svg(100, { lines: false, size: 100 });
write(path.join(WEB, "img/glowfin-mark.svg"), MARK_SVG);
write(path.join(WEB, "img/glowfin-fin.svg"), FIN_SVG);
write(path.join(ROOT, "desktop/app/glowfin-mark.svg"), MARK_SVG);
// Tab icon (G7): the fin alone on night, filling the little square
write(path.join(WEB, "icons/fin.svg"), svg(64, { lines: false, size: 50, bg: NIGHT, radius: 14 }));

// ---------- PNGs (Playwright) ----------
async function pngs() {
  const { chromium } = require("playwright");
  const browser = await chromium.launch();
  const page = await browser.newPage({ deviceScaleFactor: 1 });
  const font = (f) => "data:font/ttf;base64," + fs.readFileSync(path.join(RES, "font", f)).toString("base64");
  const css = `@font-face{font-family:Q;src:url(${font("glowfin_quicksand_medium.ttf")});font-weight:500}
@font-face{font-family:Q;src:url(${font("glowfin_quicksand_bold.ttf")});font-weight:700}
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
  // An app icon: plain night square (rounded or round), calm fin + lines, the same size as the adaptive icon
  const icon = (px, round) => {
    const r = round ? "50%" : px * 0.2 + "px";
    return `<div style="width:${px}px;height:${px}px;border-radius:${r};background:${NIGHT};display:grid;place-items:center">${img(MARK_SVG, Math.round(px * 42 / 72))}</div>`;
  };
  const dens = { mdpi: 48, hdpi: 72, xhdpi: 96, xxhdpi: 144, xxxhdpi: 192 };
  for (const [d, px] of Object.entries(dens)) {
    await shot(path.join(RES, `mipmap-${d}/ic_launcher.png`), px, px, icon(px, false));
    await shot(path.join(RES, `mipmap-${d}/ic_launcher_round.png`), px, px, icon(px, true));
  }
  // TV banner (G3): calm fin + Quicksand "Glowfin" on plain night (320 x 180 at mdpi)
  const banner = (w) => {
    const h = w * 9 / 16, word = w * 0.13;
    return `<div style="width:${w}px;height:${h}px;background:${NIGHT};display:flex;align-items:center;justify-content:center;gap:${w * 0.03}px">${img(MARK_SVG, Math.round(w * 0.17))}<span style="font-family:Q;font-size:${word}px;line-height:1;letter-spacing:-.01em;white-space:nowrap"><span style="font-weight:500;color:#F1F2F5">Glow</span><span style="font-weight:700;background:linear-gradient(60deg,${C.purple},${C.blue} 60%,${C.aqua});-webkit-background-clip:text;background-clip:text;color:transparent">fin</span></span></div>`;
  };
  const bdens = { mdpi: 320, hdpi: 480, xhdpi: 640, xxhdpi: 960, xxxhdpi: 1280 };
  for (const [d, w] of Object.entries(bdens)) await shot(path.join(RES, `mipmap-${d}/ic_banner.png`), w, w * 9 / 16, banner(w));
  // Browser tab + bookmark icons: the fin alone at tab sizes, fin + lines once there's room
  const tab = (px) => `<div style="width:${px}px;height:${px}px;border-radius:${px * 0.22}px;background:${NIGHT};display:grid;place-items:center">${img(FIN_SVG, Math.round(px * 0.78))}</div>`;
  for (const px of [16, 32, 48]) await shot(path.join(WEB, `icons/fin-${px}.png`), px, px, tab(px));
  // Big icons (phone home screen, installed app): plain night square, no rounding (the phone rounds it)
  const big = (px) => `<div style="width:${px}px;height:${px}px;background:${NIGHT};display:grid;place-items:center">${img(MARK_SVG, Math.round(px * 0.62))}</div>`;
  for (const px of [180, 192, 512]) await shot(path.join(WEB, `icons/fin-${px}.png`), px, px, big(px));
  await shot(path.join(ROOT, "desktop/app/icon.png"), 512, 512, icon(512, false));
  await browser.close();
}
pngs().catch((e) => { console.error(e); process.exit(1); });
