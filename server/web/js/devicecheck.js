/* Benflix web: Check this browser (Ben 2026-12-09, "an all in one tester ... then it creates a report to give to you").
   Server > Tools > Check this browser. The same checks as the TV and phone where a browser can see them: Tower's test
   clips (benflix_devicecheck.py) played muted, the line to Tower, a sleeping drive, Wi-Fi drops, freezes and what the
   browser says it can play. The report goes to Tower (Server > Health > Device checks) and can be copied for Claude. */
"use strict";
(() => {
  const call = (m, p, b) => B.call(m, p, b);
  const KEY = "benflix.devicecheck.last";
  const mobile = /Mobi|Android|iPhone|iPad/.test(navigator.userAgent);
  const device = mobile ? "Phone browser" : "Browser";
  const word = mobile ? "phone browser" : "browser";
  const WORDS = { good: "Good", warn: "Look at this", bad: "Problem", skip: "Skipped" };
  const LIGHT = { good: "", warn: "warn", bad: "bad", skip: "off" };
  const secs = (ms) => (ms < 0 || ms == null ? "-" : (ms / 1000).toFixed(1) + " s");
  const size = (n) => (n >= 1e9 ? (n / 1e9).toFixed(1) + " GB" : Math.round(n / 1e6) + " MB");
  const wait = (ms) => new Promise((r) => setTimeout(r, ms));
  const line = (title, verdict, short, why, detail) => ({ title, verdict, short, why: why || "", detail: detail || short });
  const towerUrl = (path) => path + (path.includes("?") ? "&" : "?") + "api_key=" + encodeURIComponent(B.me.token);
  const browserName = () => {
    const ua = navigator.userAgent;
    const name = /Edg\//.test(ua) ? "Edge" : /Firefox\//.test(ua) ? "Firefox" : /Chrome\//.test(ua) ? "Chrome" : /Safari\//.test(ua) ? "Safari" : "a browser";
    const os = /Windows/.test(ua) ? "Windows" : /Android/.test(ua) ? "Android" : /iPhone|iPad/.test(ua) ? "iOS" : /Mac OS/.test(ua) ? "Mac" : /Linux/.test(ua) ? "Linux" : "?";
    return `${name} on ${os}`;
  };
  const canPlay = (type) => {
    const v = document.createElement("video");
    const a = v.canPlayType(type) !== "";
    const m = window.MediaSource && MediaSource.isTypeSupported ? MediaSource.isTypeSupported(type) : false;
    return a || m;
  };

  let run = null; // the check that's running

  function lastSaved() {
    try { return JSON.parse(localStorage.getItem(KEY) || "null"); } catch (e) { return null; }
  }

  async function speed(long) {
    const began = performance.now();
    let bytes = 0;
    try {
      const r = await fetch(`api/devicecheck/speed?mb=${long ? 300 : 120}`, { headers: { "X-Benflix-Token": B.me.token }, cache: "no-store" });
      const reader = r.body.getReader();
      const limit = long ? 20000 : 10000;
      while (performance.now() - began < limit) {
        const { done, value } = await reader.read();
        if (done) break;
        bytes += value.length;
      }
      reader.cancel().catch(() => {});
    } catch (e) {
      return line("Line to Tower", "bad", "Couldn't time it", "Tower didn't send the test data.", String(e));
    }
    const ms = performance.now() - began;
    const mbps = (bytes * 8) / 1000 / ms;
    const net = navigator.connection ? `${navigator.connection.effectiveType || ""} ${navigator.connection.downlink ? navigator.connection.downlink + " Mbps link" : ""}`.trim() : "network unknown";
    return line(
      "Line to Tower",
      mbps < 25 ? "bad" : mbps < 60 ? "warn" : "good",
      `${Math.round(mbps)} Mbps`,
      mbps < 25 ? "Too slow for most movies, so they'll stop to load. A cable or moving closer to the router helps." : mbps < 60 ? "Fine for 1080p, too slow for big 4K copies." : "",
      `${mbps.toFixed(0)} Mbps down (${size(bytes)} in ${(ms / 1000).toFixed(1)} s) | ${net}`,
    );
  }

  // Plays a clip muted in the page's small window: frames shown and lost, pauses, first picture
  async function play(url, seconds, hls, box, label) {
    box.innerHTML = `<video muted playsinline style="width:100%;border-radius:10px;background:#0b1a22;aspect-ratio:16/9"></video><div class="s dim" style="margin-top:6px">${esc(label)}</div>`;
    const v = box.querySelector("video");
    let hlsPlayer = null;
    const out = { error: null, first: -1, waits: 0, stallMs: 0, shown: 0, lost: 0 };
    const began = performance.now();
    let ready = false, stallAt = 0;
    v.addEventListener("playing", () => { if (out.first < 0) out.first = performance.now() - began; if (stallAt) { out.stallMs += performance.now() - stallAt; stallAt = 0; } ready = true; });
    v.addEventListener("waiting", () => { if (ready) { out.waits++; stallAt = performance.now(); } });
    v.addEventListener("error", () => { out.error = (v.error && v.error.message) || `media error ${v.error && v.error.code}`; });
    if (hls && !v.canPlayType("application/vnd.apple.mpegurl") && window.Hls && Hls.isSupported()) {
      hlsPlayer = new Hls();
      hlsPlayer.on(Hls.Events.ERROR, (_, d) => { if (d.fatal) out.error = `HLS ${d.type} ${d.details}`; });
      hlsPlayer.loadSource(url);
      hlsPlayer.attachMedia(v);
    } else {
      v.src = url;
    }
    v.play().catch((e) => { if (!out.error) out.error = String(e && e.message || e); });
    const t0 = performance.now();
    while (out.first < 0 && !out.error && performance.now() - t0 < 20000) await wait(100);
    if (out.first < 0 && !out.error) out.error = "No picture after 20 seconds";
    if (!out.error) {
      const q0 = v.getVideoPlaybackQuality ? v.getVideoPlaybackQuality() : null;
      const end = performance.now() + seconds * 1000;
      while (performance.now() < end && !out.error && !v.ended && run && !run.stop) await wait(250);
      const q = v.getVideoPlaybackQuality ? v.getVideoPlaybackQuality() : null;
      if (q && q0) { out.shown = q.totalVideoFrames - q0.totalVideoFrames - (q.droppedVideoFrames - q0.droppedVideoFrames); out.lost = q.droppedVideoFrames - q0.droppedVideoFrames; }
      out.w = v.videoWidth; out.h = v.videoHeight;
    }
    v.pause();
    if (hlsPlayer) hlsPlayer.destroy();
    v.removeAttribute("src"); v.load();
    return out;
  }

  async function clipLine(clips, name, title, seconds, type, box) {
    const c = clips[name];
    const says = type ? canPlay(type) : true;
    if (!c) return line(title, "skip", `No test clip yet (browser says it ${says ? "can" : "can't"})`, "", `no Tower clip; browser says ${says ? "yes" : "no"} to ${type || "-"}`);
    if (c.kind === "mkv") return line(title, "skip", "Browsers use Tower's converted subtitles", "", "styled (ASS) subtitles: browsers get Tower's converted subtitles, so not tested here");
    const r = await play(towerUrl(c.path), seconds, c.kind === "hls", box, `Test clip · ${c.what} · muted`);
    const total = r.shown + r.lost;
    const share = total ? r.lost / total : 0;
    const verdict = r.error ? (says ? "bad" : "warn") : share > 0.05 ? "bad" : share > 0.01 || r.waits > 0 || r.first > 10000 ? "warn" : "good";
    const why = r.error ? (says ? `This ${word} says it can play it but the test clip failed.` : `This ${word} can't play it itself, so Tower converts these videos.`)
      : share > 0.01 ? `The picture lost ${Math.round(share * 100)}% of its frames, so it looks jerky.`
      : r.waits > 0 ? `It stopped to load ${r.waits} time${r.waits !== 1 ? "s" : ""}.`
      : r.first > 10000 ? `It took ${secs(r.first)} to show the first picture.` : "";
    return line(title, verdict, r.error ? "Didn't play" : `${r.lost} of ${total} frames lost${r.waits ? `, ${r.waits} pauses` : ""}`, why,
      r.error ? `${c.what}: ERROR ${r.error} | browser says ${says ? "yes" : "no"}` : `${c.what}: ${r.lost}/${total} frames lost in ${seconds}s, first picture ${secs(r.first)}${r.waits ? `, ${r.waits} pauses (${secs(r.stallMs)})` : ""}, ${r.w}x${r.h}`);
  }

  function dropsLine(pings, began) {
    if (pings.length < 5) return line("Wi-Fi drops", "skip", "Not enough time to tell", "", `${pings.length} pings`);
    const gaps = [];
    let lastOk = pings[0].at, inGap = false;
    for (const p of pings) {
      if (p.ok) { const since = p.at - lastOk; if (inGap || since > 2500) gaps.push([lastOk - began, since]); inGap = false; lastOk = p.at + p.ms; } else inGap = true;
    }
    const real = gaps.filter((g) => g[1] > 2000);
    return line("Wi-Fi drops", !real.length ? "good" : real.length === 1 && real[0][1] < 4000 ? "warn" : "bad", real.length ? `${real.length} drop${real.length !== 1 ? "s" : ""}` : "None",
      real.length ? `The line to Tower stopped ${real.length} time${real.length !== 1 ? "s" : ""} for a few seconds. That's the kind of stop that freezes a movie.` : "",
      `${pings.length} pings, ${pings.filter((p) => !p.ok).length} unanswered` + (real.length ? " | gaps: " + real.map(([at, len]) => `${secs(len)} at ${Math.floor(at / 60000)}:${String(Math.floor(at / 1000) % 60).padStart(2, "0")}`).join(", ") : ""));
  }

  async function check(long, el) {
    const steps = ["Browser and computer", "Tower's apps", "Line to Tower", "Wake a sleeping drive", "1080p H.264", "1080p 10-bit HEVC", "4K HDR10", "Dolby Vision", "AV1", "Anime subtitles", "Converted copy (H.264)", "Converted copy (HEVC)", "Sound"]
      .concat(long ? ["Stall watch"] : [], ["Wi-Fi drops", "Delay to Tower", "Memory and freezes"]);
    run = { long, lines: [], stop: false, steps };
    const me = run;
    const began = performance.now();
    const pings = [];
    let freeze = 0, lastFrame = 0;
    const frame = (t) => { if (me.done) return; if (lastFrame && !document.hidden) freeze = Math.max(freeze, t - lastFrame); lastFrame = t; requestAnimationFrame(frame); };
    requestAnimationFrame(frame);
    // Time spent in another tab isn't a freeze: the count starts again when the page is back
    const unseen = () => { lastFrame = 0; };
    document.addEventListener("visibilitychange", unseen);
    (async () => {
      while (!me.done) {
        const t = performance.now();
        let ok = false;
        try { const c = new AbortController(); const tm = setTimeout(() => c.abort(), 2000); const r = await fetch("api/devicecheck/ping", { headers: { "X-Benflix-Token": B.me.token }, cache: "no-store", signal: c.signal }); clearTimeout(tm); ok = r.ok; } catch (e) { ok = false; }
        const ms = performance.now() - t;
        pings.push({ at: t, ok, ms });
        await wait(Math.max(100, 1000 - ms));
      }
    })();
    const draw = (now) => drawRunning(el, me, now);
    const add = (l) => { me.lines.push(l); draw(""); };
    const box = () => el.querySelector("#dcClip");
    const body = async () => {
      draw("Looking over this browser");
      // Screen refresh, from the browser's own frame timing over half a second
      let frames = 0; const f0 = performance.now();
      await new Promise((res) => { const tick = () => { frames++; if (performance.now() - f0 < 500) requestAnimationFrame(tick); else res(); }; requestAnimationFrame(tick); });
      const hz = Math.round(frames / ((performance.now() - f0) / 1000));
      add(line("Browser and computer", "good", browserName(), "",
        `${navigator.userAgent} | ${navigator.hardwareConcurrency || "?"} cores, ${navigator.deviceMemory ? navigator.deviceMemory + " GB" : "memory ?"} | screen ${screen.width}x${screen.height} @${devicePixelRatio}x, about ${hz} Hz | HDR screen ${matchMedia("(dynamic-range: high)").matches ? "yes" : "no"}`));
      if (me.stop) return;
      draw("Asking Tower");
      let helperOk = false, jfOk = false;
      try { helperOk = (await fetch("health", { cache: "no-store" })).ok; } catch (e) {}
      try { await B.jf("GET", "/System/Info/Public"); jfOk = true; } catch (e) {}
      add(line("Tower's apps", helperOk && jfOk ? "good" : "bad", helperOk && jfOk ? "Both answer" : !jfOk ? "Jellyfin doesn't answer" : "Tower's helper doesn't answer",
        helperOk && jfOk ? "" : "Without both, videos or this check can't work.", `helper ${helperOk ? "ok" : "no answer"} | Jellyfin ${jfOk ? "ok" : "no answer"} | ${location.host}`));
      if (me.stop) return;
      draw("Timing the line to Tower");
      add(await speed(long));
      if (me.stop) return;
      draw("Waking a sleeping drive on Tower");
      let wake = null;
      try { wake = await call("GET", "api/devicecheck/wake"); } catch (e) { wake = { ok: false, error: B.say(e) }; }
      me.wakeMs = wake.ok ? wake.ms : -1;
      add(wake.ok
        ? line("Wake a sleeping drive", wake.ms > 15000 ? "bad" : wake.ms > 10000 ? "warn" : "good", `${secs(wake.ms)} (${wake.asleep ? "it was asleep" : "already awake"})`,
          wake.ms > 10000 ? "A sleeping drive took a long time to wake, so the first video of the day can sit on loading." : "", `Tower read ${wake.folder} in ${wake.ms} ms`)
        : line("Wake a sleeping drive", "skip", "Couldn't try", "", `couldn't: ${wake.error}`));
      if (me.stop) return;
      draw("Asking Tower for the test clips");
      let clips = {};
      try { clips = (await call("GET", "api/devicecheck/clips")).ready || {}; } catch (e) {}
      const s = long ? 30 : 10;
      const plan = [
        ["h264", "1080p H.264", s, 'video/mp4; codecs="avc1.640029"'],
        ["hevc10", "1080p 10-bit HEVC", s, 'video/mp4; codecs="hvc1.2.4.L120.B0"'],
        ["hdr10", "4K HDR10", s, 'video/mp4; codecs="hvc1.2.4.L153.B0"'],
      ];
      for (const [n, t, sec, type] of plan) {
        if (me.stop) return;
        draw(`Playing the ${t} test clip`);
        add(await clipLine(clips, n, t, sec, type, box()));
      }
      const dv = canPlay('video/mp4; codecs="dvh1.05.06"');
      add(line("Dolby Vision", "good", dv ? "This browser can show it" : "Not in this browser, the HDR10 picture plays instead", "", `dvh1 ${dv ? "yes" : "no"}`));
      for (const [n, t, sec, type] of [["av1", "AV1", s, 'video/mp4; codecs="av01.0.08M.08"'], ["ass", "Anime subtitles", 8, ""], ["hls_h264", "Converted copy (H.264)", s, ""], ["hls_hevc", "Converted copy (HEVC)", long ? 360 : 10, 'video/mp4; codecs="hvc1.1.6.L120.B0"']]) {
        if (me.stop) return;
        draw(`Playing the ${t} test clip`);
        add(await clipLine(clips, n, t, sec, type, box()));
      }
      const sound = { "Stereo AAC": 'audio/mp4; codecs="mp4a.40.2"', "AC3": 'audio/mp4; codecs="ac-3"', "E-AC3": 'audio/mp4; codecs="ec-3"', "DTS": 'audio/mp4; codecs="dtsc"', "TrueHD": 'audio/mp4; codecs="mlpa"' };
      const plays = Object.entries(sound).map(([k, t]) => [k, canPlay(t)]);
      const aac = plays[0][1];
      add(line("Sound", aac ? "good" : "bad", aac ? `Plays ${plays.filter((p) => p[1]).map((p) => p[0]).join(", ")}` : "Stereo sound can't play",
        aac ? "" : "This browser can't play normal stereo sound.", plays.map(([k, y]) => `${k} ${y ? "yes" : "no (Tower converts)"}`).join(" | ")));
      if (long && !me.stop) {
        draw("Playing a real movie from Tower for a minute");
        let mv = null;
        try { mv = await call("GET", "api/devicecheck/movie"); } catch (e) { mv = { ok: false, error: B.say(e) }; }
        if (!mv.ok) add(line("Stall watch", "skip", "Couldn't try", "", `no movie: ${mv.error}`));
        else {
          const r = await play(towerUrl(mv.path), 60, false, box(), "A movie from Tower · muted");
          add(r.error
            ? line("Stall watch", "skip", "This browser can't open the file", "", `${mv.name} (${mv.codec}): ${r.error} (browsers often can't open .mkv straight from the drive)`)
            : line("Stall watch", r.waits > 1 ? "bad" : r.waits === 1 ? "warn" : "good", r.waits ? `${r.waits} pauses to load` : "No pauses in a minute",
              r.waits ? `A real movie stopped to load ${r.waits} time${r.waits !== 1 ? "s" : ""} in a minute (${secs(r.stallMs)} in all).` : "",
              `${mv.name} (${mv.codec} ${mv.height}p): ${r.waits} pauses, ${r.lost}/${r.shown + r.lost} frames lost, first picture ${secs(r.first)}`));
        }
      }
    };
    try {
      await body();
    } catch (e) {
      add(line("The check itself", "bad", "Stopped by an error", "Glowfin hit a problem running the check.", String(e && e.stack || e)));
    } finally {
      me.done = true;
      document.removeEventListener("visibilitychange", unseen);
    }
    add(dropsLine(pings, began));
    const ok = pings.filter((p) => p.ok).map((p) => p.ms).sort((a, b) => a - b);
    if (ok.length) {
      const mid = Math.round(ok[Math.floor(ok.length / 2)]);
      add(line("Delay to Tower", mid > 150 ? "bad" : mid > 60 ? "warn" : "good", `${mid} ms`, mid > 60 ? `Tower is slow to answer (${mid} ms).` : "", `typical ${mid} ms, worst ${Math.round(ok[ok.length - 1])} ms over ${ok.length} answers`));
    } else add(line("Delay to Tower", "skip", "Tower never answered", "", "no answers"));
    const heap = performance.memory ? `heap ${size(performance.memory.usedJSHeapSize)} of ${size(performance.memory.jsHeapSizeLimit)}` : "heap not shown by this browser";
    add(line("Memory and freezes", freeze > 1000 ? "warn" : "good", freeze > 500 ? `Froze ${secs(freeze)} once` : "Smooth", freeze > 1000 ? `The page froze for ${secs(freeze)} at one point.` : "",
      `${heap} | longest page freeze ${Math.round(freeze)} ms`));
    await finish(me, el);
  }

  async function finish(me, el) {
    const bad = me.lines.filter((l) => l.verdict === "bad"), warn = me.lines.filter((l) => l.verdict === "warn");
    const good = me.lines.filter((l) => l.verdict === "good"), skip = me.lines.filter((l) => l.verdict === "skip");
    const n = (k, w) => `${k} ${w}${k !== 1 && w === "problem" ? "s" : ""}`;
    const headline = (!bad.length && !warn.length ? "All good" : !bad.length ? `${warn.length} to look at` : !warn.length ? n(bad.length, "problem") : `${n(bad.length, "problem")}, ${warn.length} to look at`) + (me.stop ? " (stopped early)" : "");
    const level = bad.length ? "bad" : warn.length ? "warn" : "ok";
    const sec = (t, list) => (list.length ? `\n${t}\n` + list.map((l) => `- ${l.title}: ${l.detail}`).join("\n") + "\n" : "");
    let text = `Glowfin device check: ${browserName()} (${word})\nGlowfin web | ${navigator.userAgent} | ${new Date().toString()}\n` +
      `${me.long ? "Long" : "Quick"} check. Result: ${headline}, ${good.length} good${skip.length ? `, ${skip.length} skipped` : ""}\n` +
      sec("PROBLEMS", bad) + sec("LOOK AT THIS", warn) + sec("GOOD", good) + sec("SKIPPED", skip);
    me.headline = headline; me.level = level; me.text = text; me.saved = null;
    drawResult(el, me);
    try {
      const r = await call("POST", "api/devicecheck/report", { device, label: `${browserName()} (${word})`, kind: "browser", version: "web", level, headline, text });
      if (r && r.ok) { me.text = r.text || text; me.saved = true; } else me.saved = (r && r.error) || "Tower didn't keep it.";
    } catch (e) { me.saved = B.say(e); }
    try { localStorage.setItem(KEY, JSON.stringify({ at: Date.now(), headline, level, text: me.text })); } catch (e) {}
    if (el.isConnected) drawResult(el, me);
  }

  function rowHtml(l) {
    return `<div class="item"><span class="dot ${LIGHT[l.verdict]}"></span><div class="grow"><div class="t">${esc(l.title)} · ${esc(WORDS[l.verdict])}</div><div class="s">${esc([l.why, l.short].filter(Boolean).join(" · "))}</div></div></div>`;
  }

  function drawRunning(el, me, now) {
    if (!el.isConnected) { me.stop = true; return; }
    if (now) me.now = now;
    let top = el.querySelector("#dcRun");
    if (!top) {
      el.innerHTML = `<div id="dcRun" style="display:flex;gap:28px;flex-wrap:wrap;align-items:flex-start"><div style="flex:1 1 380px;min-width:0"><div class="s dim" id="dcStep"></div><h3 id="dcNow" style="margin:4px 0 10px"></h3><div class="bar"><i id="dcBar" style="width:0"></i></div><div class="list" id="dcList"></div><button class="btn small" id="dcStop" style="margin-top:12px">Stop</button></div><div id="dcClip" style="flex:0 1 320px;min-width:240px"><div style="aspect-ratio:16/9;border-radius:10px;background:#0b1a22"></div><div class="s dim" style="margin-top:6px">The test clip plays here</div></div></div>`;
      el.querySelector("#dcStop").onclick = () => { me.stop = true; B.toast("Stopping after this step. What's done is kept."); };
      top = el.querySelector("#dcRun");
    }
    const done = me.lines.length, total = me.steps.length + 0;
    el.querySelector("#dcStep").textContent = `${me.long ? "Long" : "Quick"} check · ${Math.min(done + 1, total)} of ${total}`;
    el.querySelector("#dcNow").textContent = me.now || "";
    el.querySelector("#dcBar").style.width = `${Math.min(100, (100 * done) / total)}%`;
    el.querySelector("#dcList").innerHTML = me.lines.slice(-6).map(rowHtml).join("") + me.steps.slice(done, done + 3).map((s, i) => `<div class="item"><span class="dot off"></span><div class="grow"><div class="t dim">${esc(s)}</div></div><div class="s dim">${i === 0 ? "Checking…" : "Next"}</div></div>`).join("");
  }

  function drawResult(el, me) {
    if (!el.isConnected) return;
    const needs = me.lines.filter((l) => l.verdict === "bad").concat(me.lines.filter((l) => l.verdict === "warn"));
    const fine = me.lines.filter((l) => l.verdict === "good" || l.verdict === "skip");
    const saved = me.saved === true ? "Saved on Tower: Server > Health > Device checks." : me.saved ? `Couldn't save it on Tower (${me.saved}).` : "Saving it on Tower…";
    el.innerHTML = `<div class="srv-banner ${me.level === "ok" ? "" : me.level}"><div class="h"><span class="big-dot"></span>${esc(me.headline)}</div><div class="r">${esc(saved)}</div><div class="pills"><button class="btn small white" id="dcCopy">Copy report for Claude</button><button class="btn small" id="dcAgain">Check again</button><button class="btn small" id="dcDone">Done</button></div></div>` +
      (needs.length ? `<div class="list">${needs.map(rowHtml).join("")}</div>` : "") +
      `<details style="margin-top:12px"><summary class="btn small">${fine.filter((l) => l.verdict === "good").length} things are fine</summary><div class="list">${fine.map(rowHtml).join("")}</div></details>` +
      `<details style="margin-top:12px"><summary class="btn small">Show report</summary><pre style="white-space:pre-wrap;font-size:12px;margin-top:8px">${esc(me.text)}</pre></details>`;
    el.querySelector("#dcCopy").onclick = () => navigator.clipboard.writeText(me.text).then(() => B.toast("Copied. Paste it to Claude."), () => B.toast("Couldn't copy. Open Show report and copy it from there."));
    el.querySelector("#dcAgain").onclick = () => check(me.long, el);
    el.querySelector("#dcDone").onclick = () => drawStart(el);
  }

  function drawStart(el) {
    const last = lastSaved();
    el.innerHTML = `<p class="sub">Plays short test clips with the sound off, tests the line to Tower and looks over this ${word}. Keep this tab open until it's done. It only looks, and never changes a setting.</p>` +
      `<div class="list"><div class="item"><span class="dot off"></span><div class="grow"><div class="t">Quick check · about 2 minutes</div><div class="s">Every check a browser can do, with short test clips.</div></div><div class="acts"><button class="btn small white" data-dc="quick">Start</button></div></div>` +
      `<div class="item"><span class="dot off"></span><div class="grow"><div class="t">Long check · about 9 minutes</div><div class="s">Adds a 6-minute play of Tower's converted copy and a minute of a real movie.</div></div><div class="acts"><button class="btn small" data-dc="long">Start</button></div></div>` +
      (last ? `<div class="item"><span class="dot ${last.level === "ok" ? "" : last.level}"></span><div class="grow"><div class="t">Last check: ${esc(last.headline)}</div><div class="s">${esc(new Date(last.at).toLocaleString())} in this ${word}</div></div><div class="acts"><button class="btn small" data-dc="copy">Copy report</button></div></div>` : "") + `</div>`;
    el.onclick = (e) => {
      const b = e.target.closest("[data-dc]");
      if (!b) return;
      if (b.dataset.dc === "copy") { navigator.clipboard.writeText((lastSaved() || {}).text || "").then(() => B.toast("Copied. Paste it to Claude.")); return; }
      el.onclick = null;
      check(b.dataset.dc === "long", el);
    };
  }

  PAGES.devicecheck = (el) => {
    if (run && !run.done) run.stop = true;
    drawStart(el);
  };
})();
