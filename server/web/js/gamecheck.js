/* Glowfin web: the game check (Games: Download or Stream, piece 2). About ten seconds: how fast and steady the link to
   the server is, and how long this browser takes to unpack a picture like a streamed game's. The same pass marks and
   words as the TV and phone app (games/GameCheck.kt, GameWords.kt): change them in both. Only the person who runs the
   server sees it until streaming is built; the numbers go to Server > Health > Game checks. */
"use strict";
(() => {
  const KEY = "glowfin.gamecheck.v1", ID = "glowfin.gamecheck.id";
  const FIT = ["good", "ok", "bad"]; // best first, so the worst of a few is the highest place
  const WORD = { good: "Good", ok: "OK", bad: "Not good enough" };
  const LIGHT = { good: "ok", ok: "warn", bad: "bad" };
  const wait = (ms) => new Promise((r) => setTimeout(r, ms));
  const worst = (...f) => FIT[Math.max(...f.map((x) => FIT.indexOf(x)))];
  const median = (l) => (l.length ? l.slice().sort((a, b) => a - b)[Math.floor(l.length / 2)] : 0);
  const speedFit = (mbps) => (mbps >= 25 ? "good" : mbps >= 12 ? "ok" : "bad");
  const steadyFit = (late) => (late <= 0.02 ? "good" : late <= 0.1 ? "ok" : "bad");
  const delayFit = (ms) => (ms < 40 ? "good" : ms <= 70 ? "ok" : "bad");
  const asked = (path, more) => fetch(path, Object.assign({ headers: { "X-Benflix-Token": B.me.token }, cache: "no-store" }, more));
  const last = () => { try { return JSON.parse(localStorage.getItem(KEY) || "null"); } catch (e) { return null; } };
  // Away from home Glowfin sits under /benflix-games on the internet address, and streamed games are for home only
  const away = () => location.pathname.includes("/benflix-games");
  let running = null, problem = "";

  // The first moment is left out, because every download starts slowly
  async function speed() {
    const stop = new AbortController();
    const r = await asked("api/devicecheck/speed?mb=400", { signal: stop.signal });
    if (!r.ok || !r.body) throw new Error("no speed test");
    const reader = r.body.getReader();
    const began = performance.now();
    let from = 0, bytes = 0, early = 0, now = began;
    while (now - began < 3500) {
      const { done, value } = await reader.read();
      if (done) break;
      now = performance.now();
      if (from) bytes += value.length; else { early += value.length; if (now - began >= 700) from = now; }
    }
    stop.abort();
    // A link so quick that everything arrived before the count began: then the whole of it counts
    return bytes && now > from ? (bytes * 8) / 1000 / (now - from) : (early * 8) / 1000 / Math.max(1, now - began);
  }

  async function answers() {
    const times = [];
    let lost = 0;
    for (let i = 0; i < 70; i++) {
      const path = `api/devicecheck/ping?n=${i}-${Date.now()}`;
      const began = performance.now();
      let ms = -1;
      try {
        const r = await asked(path, { signal: AbortSignal.timeout(1000) });
        if (r.ok) ms = performance.now() - began;
        await r.text();
      } catch (e) { ms = -1; }
      if (i >= 10) { if (ms >= 0) times.push(ms); else lost++; }
      if (lost > 15) throw new Error("the server stopped answering");
      await wait(15);
    }
    const usual = median(times);
    return { ms: usual, late: (times.filter((t) => t > usual + 30).length + lost) / (times.length + lost) };
  }

  // Plays one clip out of sight and reads how long the browser says each picture took to unpack. Null = it can't say
  async function decode(clip, codec) {
    const v = document.createElement("video");
    v.muted = true;
    v.playsInline = true;
    if (!v.requestVideoFrameCallback) return null;
    v.style.cssText = "position:fixed;right:0;bottom:0;width:2px;height:2px;opacity:.01;pointer-events:none";
    let url = "";
    const times = [];
    let over = false;
    const each = (t, m) => { if (m.processingDuration > 0) times.push(m.processingDuration * 1000); if (!over) v.requestVideoFrameCallback(each); };
    try {
      // The whole clip first, so the link's speed doesn't count here
      url = URL.createObjectURL(await (await asked(clip.path)).blob());
      document.body.appendChild(v);
      v.requestVideoFrameCallback(each);
      v.src = url;
      await v.play();
      for (let i = 0; i < 80 && !v.ended && !v.error; i++) await wait(100);
      if (v.error) return null;
      const q = v.getVideoPlaybackQuality ? v.getVideoPlaybackQuality() : null;
      const lost = q && q.totalVideoFrames ? q.droppedVideoFrames / q.totalVideoFrames : 0;
      const steady = times.slice(15);
      return steady.length < 15 ? null : { height: clip.height, codec, ms: median(steady), keepsUp: lost <= 0.05 };
    } catch (e) { return null; } finally {
      over = true;
      v.remove();
      v.removeAttribute("src");
      v.load();
      if (url) URL.revokeObjectURL(url);
    }
  }

  async function decodes() {
    let ready = {};
    try { ready = (await B.call("GET", "api/devicecheck/clips")).ready || {}; } catch (e) { return []; }
    const can = (t) => document.createElement("video").canPlayType(t) !== "";
    const runs = [];
    for (const [name, codec, type] of [["game_hevc_1080", "HEVC", 'video/mp4; codecs="hvc1.1.6.L123.B0"'], ["game_h264_1080", "H.264", 'video/mp4; codecs="avc1.64002a"'], ["game_hevc_720", "HEVC", 'video/mp4; codecs="hvc1.1.6.L120.B0"'], ["game_h264_720", "H.264", 'video/mp4; codecs="avc1.640020"']]) {
      if (!ready[name] || !can(type)) continue;
      // The smaller picture only matters when the full one is slow here
      if (ready[name].height === 720 && runs.some((r) => r.height === 1080 && r.keepsUp && r.ms < 30)) continue;
      const r = await decode(ready[name], codec);
      if (r) runs.push(r);
    }
    return runs;
  }

  function judge(mbps, link, runs) {
    const pick = (h) => runs.filter((r) => r.height === h && r.keepsUp).sort((a, b) => a.ms - b.ms)[0];
    const sharp = pick(1080), lighter = pick(720);
    let picture = mbps >= 25 ? "1080p" : "720p", run = null, extra = 0;
    if (runs.length) {
      if (sharp && mbps >= 25 && (link.ms + sharp.ms < 40 || !lighter || lighter.ms > sharp.ms - 2)) { picture = "1080p"; run = sharp; }
      else if (lighter || sharp) { picture = "720p"; run = lighter || sharp; }
      else { picture = "720p at half the pictures"; run = runs.sort((a, b) => a.ms - b.ms)[0]; extra = 17; }
    }
    const delay = delayFit(link.ms + (run ? run.ms : 0) + extra);
    let fit = worst(speedFit(mbps), steadyFit(link.late), delay);
    if (picture !== "1080p") fit = worst(fit, "ok");
    return { at: Date.now(), fit, mbps, ms: link.ms, late: link.late, picture, chip: run ? run.ms : -1, codec: run ? run.codec : "", delay };
  }

  const badLine = (r) => (r.away ? "Streaming games only works at home."
    : speedFit(r.mbps) === "bad" ? "The connection here is too slow to stream games. Try closer to the Wi-Fi box."
    : steadyFit(r.late) === "bad" ? "The connection here keeps stopping, so streamed games would stutter. Try closer to the Wi-Fi box."
    : "This device takes too long to show a streamed game. Downloaded games play fine.");
  const line = (r) => (r.fit === "good" ? "Big games should stream well here, once streaming is ready."
    : r.fit === "ok" ? "Big games should stream here with a lighter picture at times, once streaming is ready. Fighting, music and shooting games may feel late."
    : badLine(r));
  const word = (r) => (r.away ? "Only at home" : WORD[r.fit]);

  function report(r) {
    let id = localStorage.getItem(ID);
    if (!id) { id = Math.random().toString(36).slice(2, 10); try { localStorage.setItem(ID, id); } catch (e) {} }
    const ua = navigator.userAgent;
    const name = window.glowfinDesktop ? "Glowfin for computers" : /Edg\//.test(ua) ? "Edge" : /Firefox\//.test(ua) ? "Firefox" : /Chrome\//.test(ua) ? "Chrome" : /Safari\//.test(ua) ? "Safari" : "A browser";
    const on = /Windows/.test(ua) ? "Windows" : /Android/.test(ua) ? "Android" : /iPhone|iPad/.test(ua) ? "iPhone or iPad" : /Mac OS/.test(ua) ? "a Mac" : /Linux/.test(ua) ? "Linux" : "";
    const detail = r.away ? "Checked away from home" : [
      `${Math.round(r.mbps)} Mbps`, `network ${Math.round(r.ms)} ms`,
      r.chip >= 0 ? `video ${Math.round(r.chip)} ms (${r.codec})` : "video not measured",
      r.late > 0.02 ? `${Math.round(r.late * 100)}% late` : "", r.fit === "bad" ? "" : r.picture,
    ].filter(Boolean).join(", ");
    B.call("POST", "api/devicecheck/game", { device: `browser ${id}`, label: name + (on ? ` on ${on}` : ""), level: r.away ? "off" : LIGHT[r.fit], headline: word(r), detail }).catch(() => {});
  }

  function run(say) {
    if (running) return running;
    problem = "";
    running = (async () => {
      try {
        let r;
        if (away()) r = { at: Date.now(), fit: "bad", away: true, mbps: 0, ms: 0, late: 0, chip: -1 };
        else {
          say("Looking at the connection");
          const mbps = await speed();
          say("Timing how quickly it answers");
          const link = await answers();
          let runs = [];
          if (speedFit(mbps) !== "bad") { say("Timing how fast pictures show here"); runs = await decodes(); }
          r = judge(mbps, link, runs);
        }
        try { localStorage.setItem(KEY, JSON.stringify(r)); } catch (e) {}
        report(r);
      } catch (e) { problem = "Your Glowfin server didn't answer. Try again in a minute."; } finally { running = null; }
    })();
    return running;
  }

  B.gameCheckSees = () => !!(B.me && B.me.admin && !B.me.kids);

  // The line under Games > Consoles, next to what this computer can run
  B.gameCheckCard = (box) => {
    if (!box || !B.gameCheckSees()) return;
    const draw = (now) => {
      if (!box.isConnected) return;
      const r = last();
      const dot = running || !r || problem ? "off" : r.away ? "off" : { good: "", ok: "warn", bad: "bad" }[r.fit];
      const say = running ? now : problem || (r ? line(r) : "See how well big games will stream here. Takes about ten seconds.");
      box.innerHTML = `<div class="wrap gpower gcheck"><p class="dim"><b><span class="dot ${dot}"></span>Game check${running ? "" : r && !problem ? ": " + esc(word(r)) : ""}</b><br><span role="status">${esc(say)}</span></p><button class="btn small"${running ? " disabled" : ""}>${running ? "Checking" : r ? "Check again" : "Check"}</button></div>`;
      const go = box.querySelector("button");
      go.onclick = async () => { const p = run(draw); draw("Looking at the connection"); await p; draw(""); };
    };
    draw("");
  };
})();
