/* Benflix web: the player. Glowfin P1 bar with chapter marks, white Skip pill, Up next card,
   audio + subtitles panel, ambient pause. Plays the file as it is when the browser can, otherwise
   Jellyfin converts it on the fly (HLS, played with hls.js). */
"use strict";

const canPlay = (type) => { try { return window.MediaSource && MediaSource.isTypeSupported(type); } catch (e) { return false; } };
B.deviceProfile = (maxBitrate) => {
  const vcodecs = ["h264"];
  if (canPlay('video/mp4; codecs="hvc1.1.6.L120.90"')) vcodecs.push("hevc");
  if (canPlay('video/mp4; codecs="av01.0.05M.08"')) vcodecs.push("av1");
  if (canPlay('video/webm; codecs="vp9"')) vcodecs.push("vp9");
  return {
    MaxStreamingBitrate: maxBitrate, MaxStaticBitrate: maxBitrate, MusicStreamingTranscodingBitrate: 384000,
    DirectPlayProfiles: [
      { Container: "mp4,m4v", Type: "Video", VideoCodec: vcodecs.join(","), AudioCodec: "aac,mp3,opus,flac,alac" },
      { Container: "webm", Type: "Video", VideoCodec: "vp8,vp9,av1", AudioCodec: "vorbis,opus" },
      { Container: "mp3,aac,m4a,flac,webm,ogg,opus", Type: "Audio" },
    ],
    TranscodingProfiles: [
      // Speed batch 3 (C4): Tdarr makes HEVC files. Where the browser plays HEVC (or AV1), only the sound or the
      // wrapper is changed and the picture is passed on as it is (fMP4 pieces), instead of Tower re-making every frame
      ...(vcodecs.some((c) => c === "hevc" || c === "av1")
        ? [{ Container: "mp4", Type: "Video", AudioCodec: "aac,mp3", VideoCodec: vcodecs.filter((c) => c !== "vp9").join(","), Context: "Streaming", Protocol: "hls", MaxAudioChannels: "2", MinSegments: "1", BreakOnNonKeyFrames: true }]
        : []),
      { Container: "ts", Type: "Video", AudioCodec: "aac,mp3", VideoCodec: "h264", Context: "Streaming", Protocol: "hls", MaxAudioChannels: "2", MinSegments: "1", BreakOnNonKeyFrames: true },
      { Container: "aac", Type: "Audio", AudioCodec: "aac", Context: "Streaming", Protocol: "http", MaxAudioChannels: "2" },
    ],
    ContainerProfiles: [],
    // A browser can't switch sound tracks inside a file it plays as it is: it always plays the file's first one.
    // load() handles that by asking for a converted stream when another sound track is picked. (No
    // "IsSecondaryAudio" rule here: with it, Jellyfin quietly put the FIRST sound track into the converted
    // stream too, so picking English kept the Japanese sound. Found 2026-12-01 on a test Jellyfin.)
    CodecProfiles: [
      { Type: "Video", Codec: "h264", Conditions: [{ Condition: "LessThanEqual", Property: "VideoLevel", Value: "52", IsRequired: false }, { Condition: "LessThanEqual", Property: "VideoBitDepth", Value: "8", IsRequired: false }] }],
    SubtitleProfiles: ["vtt", "srt", "subrip", "ass", "ssa"].map((f) => ({ Format: f, Method: "External" })),
  };
};
// Ben 2026-12-27 (Hope sat on 0:00): some files have no sound for their first seconds (Hope's starts at 0:15). Firefox
// doesn't play a stretch where the sound is missing, so it waited there for ever with the pieces already downloaded.
// When the piece at this spot is in and the browser still counts the spot as empty, go on to where it can play.
// hopTo: null = nothing to skip (still downloading, or it can play here).
B.hopTo = (at, ranges, pieces, now) => {
  if (ranges.some(([s, e]) => s <= at + 0.2 && e > at + 0.5)) return null; // it can play here: only slow
  const piece = pieces.find((p) => p.start <= at + 0.1 && p.end > at + 0.5);
  if (!piece || now - piece.landed < 1500) return null; // the piece for this spot isn't here yet
  const next = ranges.map(([s]) => s).filter((s) => s > at).sort((x, y) => x - y)[0];
  return next != null && next - at < 90 ? next + 0.05 : piece.end + 0.05;
};
B.skipSilentStart = (v, hls, onHop) => {
  const pieces = new Map();
  let at = -1, since = 0, hopped = 0;
  hls.on(Hls.Events.FRAG_BUFFERED, (e, d) => {
    const f = d.frag;
    if (f && f.type === "main" && typeof f.sn === "number" && !pieces.has(f.sn)) pieces.set(f.sn, { start: f.start, end: f.start + f.duration, landed: Date.now() });
  });
  const timer = setInterval(() => {
    const now = Date.now();
    if (v.paused || v.readyState >= 3 || Math.abs(v.currentTime - at) > 0.05) {
      if (v.readyState >= 3) hopped = 0;
      at = v.currentTime; since = now;
      return;
    }
    if (now - since < 1500 || hopped > 90) return; // a minute and a half at most, never through the whole video
    const to = B.hopTo(at, Array.from({ length: v.buffered.length }, (_, i) => [v.buffered.start(i), v.buffered.end(i)]), [...pieces.values()], now);
    if (to == null) return;
    hopped += to - at;
    onHop(at, to);
    v.currentTime = to;
  }, 500);
  hls.on(Hls.Events.DESTROYING, () => clearInterval(timer));
};
const QUALITY = { auto: 120000000, "1080": 20000000, "720": 8000000, "480": 3000000 };
// "Skip came at the wrong time?" choices in the player panel (Tower's benflix_skips.py FIX_KINDS)
const FIXES = [
  ["intro_start", "Intro starts here"], ["intro_end", "Intro ends here"],
  ["credits_start", "Credits start here"], ["credits_end", "Credits end here", "if a scene comes after"],
  ["no_intro", "No intro in this episode"], ["no_intro_show", "No intro in this whole show"],
  ["undo", "Undo my fixes for this episode"],
];
const withKey = (url) => url + (url.includes("?") ? "&" : "?") + "api_key=" + enc(B.me.token);
const SPEEDS = [0.75, 1, 1.25, 1.5, 2];
const streamUrl = (url) => "api/web/stream" + (url.startsWith("/") ? url : "/" + url);
// Speed batch 1 (Ben 2026-12-06, W4): at home (Glowfin opened as http://<Tower>:8097) a file that plays as it is comes
// straight from Jellyfin on the same computer, instead of being passed along by Tower's helper: quicker to start and to
// jump around in, and less work for Tower. Away from home, or if Jellyfin can't be reached, it goes through the helper
// as before. Converted videos always go through the helper.
let jfDirect = null;
if (location.protocol === "http:" && location.port === "8097") {
  const base = `http://${location.hostname}:8096`, stop = new AbortController();
  setTimeout(() => stop.abort(), 2000);
  fetch(base + "/System/Info/Public", { signal: stop.signal, cache: "no-store" })
    .then((r) => (r.ok ? r.json() : null))
    .then((j) => { if (j && j.Id) jfDirect = base; })
    .catch(() => {});
}
const fileUrl = (url) => (jfDirect ? jfDirect + url : streamUrl(url));
const playItemPath = (u, id) => `/Users/${u}/Items/${id}?Fields=${B.FIELDS},Chapters,MediaSources,People,Trickplay,ProductionLocations`;
// Batch list 2 (F1): during the credits, fetch the next episode and read the start of its file (wakes Tower's
// sleeping drive), so it starts the moment the countdown ends
let readyNext = null;
const askAhead = (n) => {
  if (!n || !n.Id || (readyNext && readyNext.id === n.Id)) return;
  const ask = B.get(playItemPath(B.uid(), n.Id));
  ask.catch(() => {});
  readyNext = { id: n.Id, at: Date.now(), ask };
  ask.then((full) => {
    const src = ((full && full.MediaSources) || [])[0];
    if (!src || !B.me) return;
    fetch(streamUrl(`/Videos/${full.Id}/stream?static=true&mediaSourceId=${encodeURIComponent(src.Id)}&api_key=${encodeURIComponent(B.me.token)}`), { headers: { Range: "bytes=0-262143" } })
      .then((r) => r.arrayBuffer()).catch(() => {});
  }).catch(() => {});
};

// Watch time: adds this browser's playing time to the person's total (like the TV and phone do)
const WT = {
  ms: 0, last: 0,
  key: () => "device-web" + B.browserId().slice(0, 5),
  local: () => loadJson("benflix.wt." + B.me.id, { since: Date.now(), months: {} }),
  add(ms) {
    const l = WT.local(), now = new Date(), month = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, "0")}`;
    l.months[month] = (l.months[month] || 0) + ms;
    store("benflix.wt." + B.me.id, JSON.stringify(l));
    if (Date.now() - WT.last > 300000) WT.send();
  },
  send() {
    WT.last = Date.now();
    const l = WT.local();
    const v = ["since=" + l.since, ...Object.entries(l.months).map(([k, n]) => `${k}=${Math.round(n)}`)].join(";");
    B.savePrefs((c) => { c[WT.key()] = v; }, "benflix-watch-time").catch(() => {});
  },
};

B.route(/^\/play\/([\w-]+)/, async (m, nav) => {
  // Starting a movie, show, channel or game stops the music
  if (B.music) B.music.stop();
  if (B.kept) B.dropKept(); // a video still playing in the pop-out window stops
  const u = B.uid();
  // Batch list 2 (F1): the next episode was fetched during the credits, so it starts at once
  const ready = readyNext && readyNext.id === m[1] && Date.now() - readyNext.at < 6 * 60000 ? readyNext.ask : null;
  readyNext = null;
  const it = (ready && await ready.catch(() => null)) || await B.get(playItemPath(u, m[1]));
  if (!B.alive(nav)) return;
  B.lastPlayed = { id: it.Id, title: it.Type === "Episode" ? `${it.SeriesName} S${it.ParentIndexNumber} E${it.IndexNumber}` : it.Name };
  const settings = B.webSettings();
  const ud = it.UserData || {};
  // A saved spot is always used, also on an episode marked watched that you went back to (Ben 2026-12-09)
  let startTicks = B.q("resume") === "1" && ud.PlaybackPositionTicks > 0 ? ud.PlaybackPositionTicks : 0;
  if (B.q("t")) startTicks = +B.q("t");
  let audioIndex = B.q("audio") != null ? +B.q("audio") : null;
  let subIndex = B.q("sub") != null ? +B.q("sub") : null;
  const isEp = it.Type === "Episode";
  // Ben (2026-12-01): sound and subtitles picked by hand stay for the whole show (or movie) until it's
  // finished. Kept with the person's Jellyfin settings, so every browser follows them.
  const TRACKS = "benflix-tracks", trackKey = "t." + (isEp ? it.SeriesId : it.Id);
  let kept = null;
  const keptAsk = audioIndex == null || subIndex == null
    ? B.prefs(TRACKS).then((pr) => { try { kept = JSON.parse(((pr && pr.CustomPrefs) || {})[trackKey] || "null"); } catch (e) {} }).catch(() => {})
    : Promise.resolve();
  // Ben 2026-12-20 (BoJack Horseman started in Italian): which country the title was made in and the person's own
  // Audio language, asked at the same time as the kept tracks, so a US show starts in English (see below)
  const originAsk = audioIndex == null ? Promise.all([
    isEp && it.SeriesId ? B.get(`/Users/${u}/Items/${it.SeriesId}?Fields=ProductionLocations,Genres,Path`).catch(() => null) : Promise.resolve(it),
    B.get(`/Users/${u}`).catch(() => null),
  ]) : Promise.resolve([null, null]);
  const saveKept = () => B.savePrefs((c) => { c[trackKey] = kept ? JSON.stringify(kept) : null; }, TRACKS).catch(() => {});
  const keepTrack = (kind) => {
    const streams = (source && source.MediaStreams) || [];
    if (kind === "a") {
      const a = streams.find((x) => x.Type === "Audio" && x.Index === audioIndex);
      if (!a) return;
      kept = Object.assign({}, kept, { a: { l: a.Language || "", t: a.DisplayTitle || "" } });
    } else {
      const st = streams.find((x) => x.Type === "Subtitle" && x.Index === subIndex);
      if (subIndex !== -1 && !st) return;
      // p: the picture ones were picked although there were words, so that stays for the show too
      kept = Object.assign({}, kept, { s: subIndex === -1 ? "off" : { l: st.Language || "", f: !!st.IsForced, t: st.DisplayTitle || "", p: B.wordTwin(streams, subIndex) != null } });
    }
    saveKept();
  };
  // Finished the movie, or the show's last episode: forget the picks, so a rewatch starts fresh
  const forgetKept = async () => {
    if (!kept) return;
    if (isEp) {
      const r = await B.get(`/Shows/${it.SeriesId}/Episodes?userId=${B.uid()}&StartItemId=${it.Id}&Limit=12`).catch(() => null);
      if (!r || (r.Items || []).some((x) => x.Id !== it.Id && (x.ParentIndexNumber || 0) > 0)) return;
    }
    kept = null;
    saveKept();
  };
  const chapters = (it.Chapters || []).filter((c) => c.StartPositionTicks != null);
  const dur = (it.RunTimeTicks || 0) / B.TICKS;
  const autoplayCount = +(sessionStorage.getItem("benflix.autoplays") || 0);

  B.page().innerHTML = `<div class="player ui" id="pl">
    <video id="v" playsinline></video>
    <div class="pause-art"><div class="t">${esc(isEp ? it.SeriesName : it.Name)}</div>${isEp ? `<div style="font-size:20px;font-weight:600;margin:4px 0 8px">S${it.ParentIndexNumber} E${it.IndexNumber} · ${esc(it.Name)}</div>` : ""}<div class="ov">${esc(it.Overview || "")}</div></div>
    <div class="shadeT"></div><div class="shadeB"></div>
    <div class="center-msg" id="msg"></div>
    <div class="topline"><button class="pbtn" id="pBack" title="Back">${I("left")}</button></div>
    <div class="pends" id="pEnds"></div>
    <div class="pcorner"><button class="skip hidden" id="pSkip"></button><div class="upnext hidden" id="pNext"></div></div>
    <div class="eprow hidden" id="pEps"></div>
    <div class="controls p1 p4">
      <div class="srow"><span id="pTime">0:00</span>
      <div class="bar" id="pBar"><div class="track"><u id="pBuf"></u><b id="pDone"></b></div><span id="pTicks"></span><span class="knob" id="pKnob"></span><span class="tpv hidden" id="pPrev"></span><span class="hovert hidden" id="pHover"></span></div>
      <span id="pLeft"></span></div>
      <div class="row2 p1row sp1">
        <div class="p1l"><span class="tt">${esc(isEp ? it.SeriesName || it.Name : it.Name)}</span><span class="st">${esc(isEp ? `S${it.ParentIndexNumber} E${it.IndexNumber} · "${it.Name}"` : [it.ProductionYear, it.OfficialRating].filter(Boolean).join(" · "))}</span></div>
        <div class="p1c">
        ${isEp ? `<button class="pbtn lab" id="pPv" title="Previous episode (P)" disabled>${I("prev")}<em>Previous</em></button>` : ""}
        <button class="pbtn lab" id="pBk" title="Back 10 seconds (left arrow)">${I("back10")}<em>Back 10</em></button>
        <button class="pbtn lab play" id="pPlay" title="Play / pause (space)">${I("pause")}<em>Pause</em></button>
        <button class="pbtn lab" id="pFw" title="Ahead 10 seconds (right arrow)">${I("fwd10")}<em>Ahead 10</em></button>
        ${isEp ? `<button class="pbtn lab" id="pNx" title="Next episode (N)">${I("next")}<em>Next</em></button>` : ""}
        </div>
        <div class="p1r">
        <button class="pbtn lab" id="pSub" title="Subtitles (C or S turns them on and off)">${I("sub")}<em>Subtitles</em></button>
        <button class="pbtn lab" id="pAud" title="Audio (M mutes)">${I("audio")}<em>Audio</em></button>
        <span class="vlab">${B.volume("pVol")}<em>Volume</em></span>
        ${isEp ? `<button class="pbtn lab" id="pList" title="Episodes (E)">${I("eps")}<em>Episodes</em></button>` : ""}
        <button class="pbtn lab" id="pGear" title="Settings: speed, quality and Something wrong?">${I("gear")}<em>Settings</em></button>
        <span class="extra">
          <button class="pbtn" id="pKeys" title="Keyboard shortcuts (?)">?</button>
          ${document.pictureInPictureEnabled ? `<button class="pbtn" id="pPip" title="Pop out: keeps playing in a small window on top">${I("pip")}</button>` : ""}
          <button class="pbtn" id="pFull" title="Full screen (F)">${I("full")}</button>
        </span>
        </div>
      </div>
    </div>
  </div>`;
  const pl = $("#pl"), v = $("#v");
  // Skip and Up next sit just above the controls, however tall they are (they wrap on small windows)
  const ctl = $(".controls", pl);
  const placeCorner = () => { if (ctl.isConnected) { pl.style.setProperty("--pctl", `${ctl.offsetHeight + 26 + 18}px`); document.documentElement.style.setProperty("--pctl", `${ctl.offsetHeight + 26}px`); } };
  placeCorner();
  if (window.ResizeObserver) { const ro = new ResizeObserver(placeCorner); ro.observe(ctl); B.onLeave(() => ro.disconnect()); } else window.addEventListener("resize", placeCorner);
  // Still this player? (true while it plays on in the pop-out window and you browse other pages)
  let myNav = nav;
  const myHash = location.hash;
  const away = () => !!(B.kept && B.kept.el.contains(v));
  const here = () => B.alive(myNav) || away();
  v.volume = settings.volume != null ? settings.volume : 1;
  // New look (Part 4): a Volume button with its slider on the bar (browser and computer apps only; TVs and
  // phones use their own volume buttons)
  B.wireVolume($("#pVol").parentNode, v, "volume");
  let hls = null, info = null, source = null, playSession = null, method = "DirectPlay", stopped = false;
  let silentSaid = false;
  let lastTick = 0, uiTimer, pausedTimer, nextShown = false, upNextBack = null, skipped = new Set();

  const msg = (t) => { if (!$("#msg")) return; $("#msg").innerHTML = t ? `<div><div class="spin"></div><div>${esc(t)}</div></div>` : ""; };
  // Full check 3J: a video that can't start says so and offers a way on, instead of a circle that spins for ever
  const fail = (t) => {
    const m = $("#msg"); if (!m) return;
    m.innerHTML = `<div class="nogo"><div class="t">${esc(t)}</div><div class="row"><button class="btn white" data-again>Try again</button><button class="btn" data-leave>Back</button></div></div>`;
    $("[data-again]", m).onclick = (e) => { e.stopPropagation(); netFails = 0; load(v.currentTime || startTicks / B.TICKS).catch((err) => fail(B.say(err))); };
    $("[data-leave]", m).onclick = (e) => { e.stopPropagation(); leave(); };
    $("[data-again]", m).focus();
  };
  let netFails = 0;
  const report = (what, extra) => B.jf("POST", `/Sessions/Playing${what}`, Object.assign({
    ItemId: it.Id, MediaSourceId: source && source.Id, PlaySessionId: playSession, PositionTicks: Math.round(v.currentTime * B.TICKS),
    IsPaused: v.paused, IsMuted: v.muted, PlayMethod: method, CanSeek: true, AudioStreamIndex: audioIndex, SubtitleStreamIndex: subIndex,
  }, extra || {})).catch(() => {});

  // Ask Jellyfin how to play it, then start
  let loadTurn = 0;
  const load = async (atSeconds, noDirect, retried) => {
    const turn = ++loadTurn;
    msg("Starting…");
    if (hls) { hls.destroy(); hls = null; }
    // Switching sound (or subtitles, or quality) while Tower converts the video: stop Tower's old conversion
    // first, like Jellyfin's own player does, so Tower isn't converting the same video twice.
    if (playSession && method !== "DirectPlay" && B.me) {
      const old = playSession;
      playSession = null;
      v.pause();
      await Promise.race([
        B.jf("DELETE", `/Videos/ActiveEncodings?deviceId=${enc("benflix-web-" + B.me.device)}&playSessionId=${enc(old)}`).catch(() => {}),
        new Promise((r) => setTimeout(r, 3000)),
      ]);
      if (turn !== loadTurn || !here()) return;
    }
    $$("track", v).forEach((t) => t.remove());
    // The first sound track in the file is the only one a browser plays when it plays the file as it is
    const firstSound = (streams) => (streams || []).find((s) => s.Type === "Audio" && !s.IsExternal);
    const otherSound = (streams) => { const f = firstSound(streams); return audioIndex != null && !!f && f.Index !== audioIndex; };
    const forceStream = !!noDirect || (source && (source.DefaultAudioStreamIndex === -99 || otherSound(source.MediaStreams)));
    info = await B.jf("POST", `/Items/${it.Id}/PlaybackInfo?userId=${u}`, {
      DeviceProfile: B.deviceProfile(QUALITY[settings.quality || "auto"] || QUALITY.auto),
      StartTimeTicks: Math.round((atSeconds || 0) * B.TICKS), AudioStreamIndex: audioIndex, SubtitleStreamIndex: subIndex,
      // Jellyfin only uses the picked sound and subtitle tracks when it is told which copy of the video they
      // belong to. Without this it quietly used the last ones it remembered, so a pick only took the second time.
      MediaSourceId: B.q("source") || (source && source.Id) || ((it.MediaSources || [])[0] || {}).Id || it.Id,
      MaxStreamingBitrate: QUALITY[settings.quality || "auto"] || QUALITY.auto,
      EnableDirectPlay: !forceStream && (settings.quality || "auto") === "auto", EnableDirectStream: true, EnableTranscoding: true, AutoOpenLiveStream: true,
    });
    if (!here() || turn !== loadTurn) return; // a newer pick came in while Tower answered: that one wins
    source = (info.MediaSources || []).find((x) => B.q("source") && x.Id === B.q("source")) || (info.MediaSources || [])[0];
    if (!source) throw new Error("Tower couldn't find a way to play this.");
    playSession = info.PlaySessionId;
    await keptAsk;
    if (!here() || turn !== loadTurn) return;
    // Sub and dub (Ben 2026-12-18, D5): the Sub / Dub switch on the title page (and the TV and phone's) picks the voices
    // Play starts with for this show or movie. Dub = an English sound track; Sub = the other voices, and the subtitle
    // pick below then finds the English subtitles for them.
    if (audioIndex == null && B.dubMode) {
      const mode = await B.dubMode(it.SeriesId || it.Id).catch(() => null);
      if (!here() || turn !== loadTurn) return;
      const sounds = (source.MediaStreams || []).filter((s) => s.Type === "Audio");
      const english = (s) => ["eng", "en", "english"].includes(String(s.Language || "").toLowerCase());
      const pick = mode === "DUB" ? sounds.find(english) : mode === "SUB" ? sounds.find((s) => /^(jpn|ja|japanese)$/i.test(s.Language || "")) || sounds.find((s) => s.Language && !english(s)) : null;
      if (pick && sounds.some(english) && sounds.some((s) => !english(s))) audioIndex = pick.Index;
    }
    if (audioIndex == null && kept && kept.a) {
      // The sound picked earlier for this show or movie (same language, the same named track when there is one)
      const sounds = (source.MediaStreams || []).filter((s) => s.Type === "Audio");
      const same = sounds.find((s) => (s.Language || "") === kept.a.l && (s.DisplayTitle || "") === kept.a.t) || sounds.find((s) => (s.Language || "") === kept.a.l);
      if (same) audioIndex = same.Index;
    }
    if (subIndex == null && kept && kept.s) {
      if (kept.s === "off") subIndex = -1;
      else {
        const subs = (source.MediaStreams || []).filter((s) => s.Type === "Subtitle");
        const same = subs.find((s) => (s.Language || "") === kept.s.l && !!s.IsForced === kept.s.f && (s.DisplayTitle || "") === kept.s.t)
          || subs.find((s) => (s.Language || "") === kept.s.l && !!s.IsForced === kept.s.f);
        const words = same && !kept.s.p ? B.wordTwin(source.MediaStreams, same.Index) : null;
        if (same) subIndex = words == null ? same.Index : words;
      }
    }
    if (audioIndex == null) {
      // Ben 2026-12-20: a show or movie made in the US (or another English-speaking country) starts in English, even
      // when the file marks another language as its default. Not for anime (Japanese voices), not when the person set
      // their own Audio language, and a title known to come from a non-English country keeps its own voices.
      const [show, user] = await originAsk;
      if (!here() || turn !== loadTurn) return;
      const owner = show || it;
      const anime = [it, owner].some((x) => x && (/anime/i.test(x.Path || "") || (x.Genres || []).some((g) => /^anime$/i.test(g))))
        || (source.Path && /anime/i.test(source.Path));
      const ownLang = user && user.Configuration && user.Configuration.AudioLanguagePreference;
      const countries = ((it.ProductionLocations && it.ProductionLocations.length ? it.ProductionLocations : owner && owner.ProductionLocations) || []);
      const englishLand = /^(united states( of america)?|usa?|united kingdom|uk|great britain|england|scotland|wales|canada|australia|ireland|new zealand)$/i;
      const madeElsewhere = countries.length > 0 && !countries.some((c) => englishLand.test(String(c).trim()));
      if (!anime && !ownLang && !madeElsewhere) {
        const sideTrack = (s) => /commentary|comment|audio[ -]description|descriptive|described|visually impaired|(^|[^a-z])ad([^a-z]|$)/i.test(`${s.Title || ""} ${s.DisplayTitle || ""}`);
        const isEng = (s) => /^(eng|en|english)$/i.test(s.Language || "");
        const sounds = (source.MediaStreams || []).filter((s) => s.Type === "Audio" && !sideTrack(s));
        const def = sounds.find((s) => s.Index === source.DefaultAudioStreamIndex) || sounds.find((s) => s.IsDefault) || sounds[0];
        const eng = sounds.filter(isEng).sort((a, b) => (b.IsDefault ? 1 : 0) - (a.IsDefault ? 1 : 0) || (b.Channels || 0) - (a.Channels || 0))[0];
        if (def && eng && !isEng(def)) audioIndex = eng.Index;
      }
    }
    if (audioIndex == null) {
      audioIndex = source.DefaultAudioStreamIndex;
      // Never start on the commentary (Idea Box 31): a commentary or audio description track marked as the
      // default is swapped for the film's own sound in the same language. Picking it by hand still works.
      const side = (s) => /commentary|comment|audio[ -]description|descriptive|described|visually impaired|(^|[^a-z])ad([^a-z]|$)/i.test(`${s.Title || ""} ${s.DisplayTitle || ""}`);
      const sounds = (source.MediaStreams || []).filter((s) => s.Type === "Audio");
      const chosen = sounds.find((s) => s.Index === audioIndex);
      if (chosen && side(chosen)) {
        const main = sounds.filter((s) => !side(s));
        const swap = main.find((s) => s.Language && s.Language === chosen.Language) || main[0];
        if (swap) audioIndex = swap.Index;
      }
    }
    // Picked sound isn't the file's first one, but Jellyfin offered the plain file (which would play the
    // first one while the list shows the picked one): ask again for a stream with the picked sound in it
    if (!forceStream && otherSound(source.MediaStreams) && source.SupportsDirectPlay && !source.TranscodingUrl) return load(atSeconds, true, retried);
    // Tower's stream must carry the picked sound track. If it named a different one, ask once more for a
    // freshly converted stream with ours in it
    const sentSound = /[?&]AudioStreamIndex=(\d+)/i.exec(source.TranscodingUrl || "");
    if (!retried && audioIndex != null && sentSound && +sentSound[1] !== audioIndex) return load(atSeconds, true, true);
    if (subIndex == null) {
      subIndex = B.autoSub(source.MediaStreams, source.DefaultSubtitleStreamIndex ?? -1, audioIndex);
      // Japanese voices: the full English subtitles may be the track labelled "Japanese" (looks inside once)
      if (subIndex !== -1) {
        const full = await B.peekSubs(it.Id, source, audioIndex);
        if (!here()) return;
        if (full != null) subIndex = full;
      }
      // Plain subtitles before ones that also describe sounds ("[door slams]"), when both are there
      const subs = (source.MediaStreams || []).filter((s) => s.Type === "Subtitle");
      const pick = subs.find((s) => s.Index === subIndex);
      if (pick && pick.IsHearingImpaired) {
        const plain = subs.find((s) => !s.IsHearingImpaired && !s.IsForced && (s.Language || "") === (pick.Language || ""));
        if (plain) subIndex = plain.Index;
      }
      // Jellyfin was going to draw a different track into the picture than the one picked: ask again with ours
      const dflt = source.DefaultSubtitleStreamIndex ?? -1;
      if (dflt >= 0 && subIndex !== dflt && /SubtitleMethod=Encode/i.test(source.TranscodingUrl || "")) return load(atSeconds);
    }
    // Tower draws subtitles into the picture: they must be the picked ones (or none)
    const sentSub = /[?&]SubtitleStreamIndex=(-?\d+)/i.exec(source.TranscodingUrl || "");
    if (!retried && /SubtitleMethod=Encode/i.test(source.TranscodingUrl || "") && sentSub && +sentSub[1] !== subIndex) return load(atSeconds, noDirect, true);
    if (source.SupportsDirectPlay && !forceStream && !source.TranscodingUrl) {
      method = "DirectPlay";
      v.src = fileUrl(`/Videos/${it.Id}/stream?static=true&mediaSourceId=${enc(source.Id)}&api_key=${enc(B.me.token)}`);
      v.currentTime = atSeconds || 0;
    } else if (source.TranscodingUrl) {
      method = /videocodec=copy|copytimestamps/i.test(source.TranscodingUrl) && !/TranscodeReasons=.*Video/i.test(source.TranscodingUrl) ? "DirectStream" : "Transcode";
      const url = streamUrl(withKey(source.TranscodingUrl));
      if (window.Hls && Hls.isSupported()) {
        hls = new Hls({ startPosition: atSeconds || 0, maxBufferLength: 40, backBufferLength: 60, enableCEA708Captions: false, enableWebVTT: false });
        hls.subtitleDisplay = false; // our own subtitle tracks only (see showSubs)
        hls.loadSource(url);
        hls.attachMedia(v);
        B.skipSilentStart(v, hls, (from, to) => {
          if (!silentSaid) B.problem("fallback", `No sound from ${from.toFixed(1)} s, went on to ${to.toFixed(1)} s (${method})`, it.Name);
          if (!silentSaid && from < 5) B.toast("The start of this one has no sound, so it's skipping ahead");
          silentSaid = true;
        });
        hls.on(Hls.Events.ERROR, (e, d) => {
          if (!d.fatal) return;
          B.problem("fail", `${d.type} ${d.details || ""} (${method})`, it.Name);
          if (++netFails > 5) { hls.destroy(); hls = null; fail("This one stopped and won't start again here. Try again, or watch it on the TV or phone."); }
          else if (d.type === Hls.ErrorTypes.NETWORK_ERROR) hls.startLoad();
          else if (d.type === Hls.ErrorTypes.MEDIA_ERROR) hls.recoverMediaError();
          else fail("This one won't play in the browser. Try the TV or phone.");
        });
      } else {
        v.src = url;
        v.addEventListener("loadedmetadata", () => { v.currentTime = atSeconds || 0; }, { once: true });
      }
    } else throw new Error("This one can't play in a browser.");
    // Subtitles the browser can show itself
    (source.MediaStreams || []).filter((s) => s.Type === "Subtitle" && s.DeliveryMethod === "External" && s.DeliveryUrl).forEach((s) => {
      const t = document.createElement("track");
      t.kind = "subtitles"; t.label = s.DisplayTitle || s.Language || "Subtitles"; t.srclang = s.Language || "en";
      const vtt = streamUrl(withKey(s.DeliveryUrl.replace(/\/Stream\.\w+/, "/Stream.vtt")));
      t.src = vtt + (vtt.includes("?") ? "&" : "?") + "fresh=" + Date.now(); // new words after a fix, not the browser's old copy
      t.dataset.index = s.Index;
      t.addEventListener("load", moveCues);
      v.appendChild(t);
    });
    showSubs();
    askWords();
    v.play().catch((e) => { if (e && e.name === "NotSupportedError") return; msg(""); B.toast("Press play to start."); });
    report("", {});
  };
  // Each subtitle line-up belongs to one <track> we added. Any other one (a track the stream player adds on its
  // own, or one left over from before a switch) is switched off, so "Off" really means off
  const showSubs = () => {
    const mine = new Map($$("track", v).map((tr) => [tr.track, +tr.dataset.index]));
    Array.from(v.textTracks).forEach((t) => { const want = mine.has(t) && mine.get(t) === subIndex ? "showing" : "disabled"; if (t.mode !== want) t.mode = want; });
    moveCues();
  };
  // Full check 3A: a browser turns on subtitles in its own language by itself, a moment after we chose. With two
  // English ones in the file every line showed twice, and Off could come back on. Ours is put back each time.
  v.textTracks.addEventListener("change", () => {
    const mine = new Map($$("track", v).map((tr) => [tr.track, +tr.dataset.index]));
    if (Array.from(v.textTracks).some((t) => (t.mode === "showing") !== (mine.has(t) && mine.get(t) === subIndex))) showSubs();
  });
  // Ben 2026-12-23 (blocky Family Guy subtitles): only picture subtitles in this one? Tower reads the words out of them
  // while it plays (benflix_tvready.py, a minute or so), and the clear ones take over. Asked once per video.
  let askedWords = false;
  const askWords = async () => {
    const streams = () => (source && source.MediaStreams) || [];
    const pictures = () => { const s = streams().find((x) => x.Type === "Subtitle" && x.Index === subIndex); return !!s && s.IsTextSubtitleStream === false; };
    if (askedWords || !pictures() || B.wordTwin(streams(), subIndex) != null) return;
    askedWords = true;
    for (let i = 0; i < 60 && here(); i++) {
      const r = await B.call("GET", `api/subwords/${enc(it.Id)}`).catch(() => null);
      if (!here() || !pictures() || (r && r.state === "none")) return; // turned off or changed meanwhile, or can't be read
      if (r && r.state === "ready") {
        const fresh = await B.get(`/Users/${u}/Items/${it.Id}?Fields=MediaSources,MediaStreams`).catch(() => null);
        const now = ((fresh && fresh.MediaSources) || []).find((x) => x.Id === source.Id);
        const words = now ? B.wordTwin(now.MediaStreams, subIndex) : null;
        while (here() && v.paused) await new Promise((r2) => setTimeout(r2, 1000)); // not while it's paused
        if (!here() || words == null || !pictures()) return;
        subIndex = words;
        try { await load(v.currentTime); } catch (err) { return fail(B.say(err)); }
        return B.toast("These subtitles were small pictures from a disc. Tower turned them into clear ones.");
      }
      await new Promise((r2) => setTimeout(r2, 5000));
    }
  };
  // Subtitles Tower draws into the picture itself (picture subtitles) can only go away with a new stream
  const burnedIn = () => !!source && method !== "DirectPlay" && /SubtitleMethod=Encode/i.test(source.TranscodingUrl || "");

  // ---------- Subtitle timing: move the words earlier or later by hand (kept for this video in this browser) ----------
  const delayKey = "benflix-subdelay-" + it.Id;
  let subDelay = 0;
  try { subDelay = +localStorage.getItem(delayKey) || 0; } catch (e) {}
  function moveCues() {
    Array.from(v.textTracks).forEach((t) => {
      const cues = Array.from(t.cues || []).filter((c) => (c.bfAt == null ? 0 : c.bfAt) !== subDelay);
      if (!cues.length) return;
      // Browsers leave old words on screen when times change while a line is showing (they pile up),
      // so each line is taken off the track, moved, and put back
      cues.forEach((c) => {
        if (c.bfStart == null) { c.bfStart = c.startTime; c.bfEnd = c.endTime; }
        c.bfAt = subDelay;
        try { t.removeCue(c); } catch (e) {}
        c.startTime = Math.max(0, c.bfStart + subDelay);
        c.endTime = Math.max(c.startTime + 0.01, c.bfEnd + subDelay);
        try { t.addCue(c); } catch (e) {}
      });
    });
  }
  // Ben (clean-up): while the controls show, subtitles slide up to sit just above them, then back down.
  // Only plain lines that don't place themselves (styled ones with their own spot stay where they are).
  // Full check 3A: counted in lines of words from the bottom. It used to set the spot in % with the line's bottom edge
  // there, but Chrome only knows the top edge, so two lines of words still ran across the bar and the buttons.
  let cueLift = 0;
  const liftCue = (c) => {
    if (!("snapToLines" in c)) return;
    if (c.bfLine === undefined) c.bfLine = c.line === "auto" ? "auto" : null;
    if (c.bfLine === null) return;
    const line = cueLift > 0 ? -(cueLift + String(c.text || "").split("\n").length) : "auto";
    if (c.line !== line) c.line = line;
  };
  const liftCues = () => {
    const box = v.getBoundingClientRect();
    const oneLine = Math.min(box.width, box.height) * 0.0575 || 1; // the browser's own size for a line of subtitles
    const want = pl.classList.contains("ui") ? Math.min(12, Math.ceil((ctl.offsetHeight + 20) / oneLine)) : 0;
    if (want === cueLift) return;
    cueLift = want;
    Array.from(v.textTracks).forEach((t) => {
      if (t.mode !== "showing") return;
      // Lines already on screen are taken off and put back, so the browser redraws them in the new spot
      Array.from(t.activeCues || []).forEach((c) => { liftCue(c); try { t.removeCue(c); t.addCue(c); } catch (e) {} });
    });
  };
  new MutationObserver(liftCues).observe(pl, { attributes: true, attributeFilter: ["class"] });
  v.textTracks.addEventListener("addtrack", (ev) => { ev.track.addEventListener("cuechange", () => Array.from(ev.track.activeCues || []).forEach(liftCue)); });
  const delayText = () => subDelay === 0 ? "Right now: not moved" : `Right now: ${Math.abs(subDelay).toFixed(1)} seconds ${subDelay > 0 ? "later" : "earlier"}`;
  const nudgeSubs = (by) => {
    const on = ((source && source.MediaStreams) || []).find((x) => x.Type === "Subtitle" && x.Index === subIndex);
    if (on && on.IsTextSubtitleStream === false) return B.toast("These subtitles are pictures, so they can't be moved. Try the other subtitles in the list.");
    // Anime (ASS) words Tower draws into the picture itself can't be moved here either: say so, don't do nothing
    if (by !== 0 && burnedIn()) return B.toast("Tower is drawing these subtitles into the picture, so they can't be moved here. Try \"Let Tower line them up\", or watch on the TV app.");
    subDelay = by === 0 ? 0 : Math.round((subDelay + by) * 10) / 10;
    try { localStorage.setItem(delayKey, String(subDelay)); } catch (e) {}
    moveCues();
    const now = $(".player .panel [data-delaynow]");
    if (now) now.textContent = delayText();
    B.toast("Subtitles: " + (subDelay === 0 ? "back to normal" : `${Math.abs(subDelay).toFixed(1)} seconds ${subDelay > 0 ? "later" : "earlier"}`));
  };

  // ---------- chapters bar ----------
  let segs = chapters.length > 1 && dur ? chapters.map((c, i) => ({ name: c.Name, start: c.StartPositionTicks / B.TICKS, end: i + 1 < chapters.length ? chapters[i + 1].StartPositionTicks / B.TICKS : dur })) : [{ name: "", start: 0, end: dur || 1 }];
  // Simple player (Ben 2026-11-27): a plain white line, cut into chapters by small gaps (each "tick" is a gap)
  const drawTicks = () => { $("#pTicks").innerHTML = segs.slice(1).map((s) => `<span class="tick" style="left:${(s.start / (dur || 1)) * 100}%"></span>`).join(""); };
  drawTicks();
  // Chapter gaps on every episode (Idea Box 30): a video without chapters gets them from its skip times
  // (Recap, Intro, Episode, Credits). Videos with their own chapters keep those.
  const chaptersFromSkips = (list) => {
    if (chapters.length > 1 || !dur || !document.body.contains($("#pTicks"))) return;
    const NAME = { Recap: "Recap", Intro: "Intro", Outro: "Credits", Preview: "Preview" };
    const starts = [[0, "Episode"]];
    list.filter((x) => NAME[x.type] && x.end > x.start).sort((a, b) => a.start - b.start).forEach((x) => {
      starts.push([Math.max(0, x.start), NAME[x.type]]);
      if (x.end < dur - 10) starts.push([x.end, "Episode"]);
    });
    const tidy = [];
    starts.sort((a, b) => a[0] - b[0]).forEach((p) => { if (tidy.length && p[0] - tidy[tidy.length - 1][0] < 10) tidy[tidy.length - 1] = [tidy[tidy.length - 1][0], p[1]]; else tidy.push(p); });
    const merged = tidy.filter((p, i) => i === 0 || tidy[i - 1][1] !== p[1]);
    if (merged.length < 2) return;
    segs = merged.map((p, i) => ({ name: p[1], start: p[0], end: i + 1 < merged.length ? merged[i + 1][0] : dur }));
    drawTicks();
  };
  const total = () => v.duration && isFinite(v.duration) ? Math.max(v.duration, dur) : dur || 1;
  const drawBar = () => {
    const t = v.currentTime, T = total();
    let buf = 0; try { buf = v.buffered.length ? v.buffered.end(v.buffered.length - 1) : 0; } catch (e) {}
    if (dragAt == null) drawKnob(Math.max(0, Math.min(T, t)));
    $("#pBuf").style.width = Math.max(0, Math.min(100, (buf / T) * 100)) + "%";
    $("#pEnds").textContent = `Ends at ${B.clock(new Date(Date.now() + ((T - t) / (v.playbackRate || 1)) * 1000))}`;
    $("#pLeft").textContent = `−${B.hms(Math.max(0, T - t))}`;
  };
  const barTime = (e) => { const r = $("#pBar").getBoundingClientRect(); return Math.max(0, Math.min(1, (e.clientX - r.left) / r.width)) * total(); };
  // Full check 3C: press anywhere on the bar and slide (mouse or finger). The picture of that moment follows along,
  // and the video jumps when you let go. Before, only a click worked, and a finger never saw the pictures.
  let dragAt = null;
  const drawKnob = (t) => { const w = (t / total()) * 100 + "%"; $("#pDone").style.width = w; $("#pKnob").style.left = w; $("#pTime").textContent = B.hms(t); };
  $("#pBar").onpointerdown = (e) => {
    if (e.button) return;
    e.preventDefault();
    try { $("#pBar").setPointerCapture(e.pointerId); } catch (x) {}
    dragAt = barTime(e); drawKnob(dragAt); barHint(dragAt); poke();
  };
  $("#pBar").onpointermove = (e) => { if (dragAt == null) return; dragAt = barTime(e); drawKnob(dragAt); barHint(dragAt); };
  const barDone = (jump) => (e) => {
    if (dragAt == null) return;
    const t = jump ? barTime(e) : null;
    dragAt = null;
    if (t != null) v.currentTime = t;
    if (e.pointerType !== "mouse") hideHint();
    drawBar(); poke();
  };
  $("#pBar").onpointerup = barDone(true);
  $("#pBar").onpointercancel = barDone(false);
  // Picture previews while moving along the bar (Jellyfin's "trickplay" pictures, the same ones the TV and
  // phone show). Each picture file is a grid of small frames; we show the one for that moment.
  const trick = (() => {
    const bySource = it.Trickplay || {};
    const forSource = (source && bySource[source.Id]) || Object.values(bySource)[0];
    if (!forSource) return null;
    const widths = Object.keys(forSource).map(Number).sort((a, b) => a - b);
    const w = widths.find((x) => x >= 240) || widths[widths.length - 1];
    const t = forSource[w];
    if (!t || !t.Interval || !t.TileWidth || !t.TileHeight) return null;
    const srcId = (source && bySource[source.Id]) ? source.Id : Object.keys(bySource)[0];
    return { w, h: t.Height || Math.round(w * 9 / 16), cols: t.TileWidth, rows: t.TileHeight, every: t.Interval / 1000, count: t.ThumbnailCount || 0, src: srcId };
  });
  const showPreview = (t) => {
    const p = $("#pPrev"), tp = trick();
    if (!tp) return p.classList.add("hidden");
    let n = Math.floor(t / tp.every);
    if (tp.count) n = Math.min(n, tp.count - 1);
    const per = tp.cols * tp.rows, file = Math.floor(n / per), at = n % per;
    const scale = 200 / tp.w, ww = 200, hh = Math.round(tp.h * scale);
    p.style.width = ww + "px"; p.style.height = hh + "px";
    p.style.backgroundImage = `url('${streamUrl(`/Videos/${it.Id}/Trickplay/${tp.w}/${file}.jpg?mediaSourceId=${enc(tp.src)}&api_key=${enc(B.me.token)}`)}')`;
    p.style.backgroundSize = `${tp.cols * ww}px ${tp.rows * hh}px`;
    p.style.backgroundPosition = `-${(at % tp.cols) * ww}px -${Math.floor(at / tp.cols) * hh}px`;
    const r = $("#pBar").getBoundingClientRect(), x = (t / total()) * r.width;
    p.style.left = Math.max(ww / 2, Math.min(r.width - ww / 2, x)) + "px";
    p.classList.remove("hidden");
  };
  const barHint = (t) => {
    const h = $("#pHover"), ch = segs.find((s) => t >= s.start && t < s.end);
    h.classList.remove("hidden"); h.textContent = B.hms(t) + (ch && ch.name ? " · " + ch.name : "");
    // Keep the whole bubble on screen near the two ends of the bar (long chapter names used to hang off)
    const br = $("#pBar").getBoundingClientRect(), hw = h.offsetWidth / 2, x = (t / total()) * br.width;
    h.style.left = Math.max(hw - br.left + 8, Math.min(br.width + (innerWidth - br.right) - hw - 8, x)) + "px";
    showPreview(t);
  };
  const hideHint = () => { $("#pHover").classList.add("hidden"); $("#pPrev").classList.add("hidden"); };
  $("#pBar").onmousemove = (e) => { if (mouseHover) barHint(barTime(e)); };
  $("#pBar").onmouseleave = () => { if (dragAt == null) hideHint(); };

  // ---------- controls ----------
  const mouseHover = matchMedia("(hover: hover) and (pointer: fine)").matches;
  const poke = (ms) => {
    pl.classList.add("ui");
    clearTimeout(uiTimer);
    // Ben 2026-12-09: the controls go away after 1 second of no mouse moves or presses. They wait while paused,
    // while a menu (Subtitles, Audio, Settings, Episodes) is open, or while the pointer rests on the buttons,
    // and look again every second so they still go once that ends.
    // (touch screens keep :hover stuck after a tap, so only a real mouse counts)
    const tick = () => {
      if (v.paused || dragAt != null || $("#pEps:not(.hidden)") || $(".player .panel") || (mouseHover && pl.querySelector(".controls:hover"))) uiTimer = setTimeout(tick, 1000);
      else pl.classList.remove("ui");
    };
    uiTimer = setTimeout(tick, typeof ms === "number" ? ms : 1000);
  };
  // (a finger's tap also sends a pretend mouse move; the tap itself decides what shows)
  pl.addEventListener("mousemove", () => { if (!finger) poke(); });
  // Hold for 2x (2026-11-21): hold the mouse (or a finger) on the picture, or hold Space, and it plays at double
  // speed until you let go. A short click or tap still pauses.
  let finger = false;
  let holdTimer = null, holding = false, holdWas = 1, holdSkipClick = false, spaceDown = false;
  const holdTag = document.createElement("div");
  holdTag.className = "hold2x hidden"; holdTag.textContent = "2× speed";
  pl.appendChild(holdTag);
  const holdStart = () => { holdTimer = null; if (holding || v.paused) return; holding = true; holdWas = v.playbackRate || 1; v.playbackRate = 2; holdTag.textContent = "2× speed"; holdTag.classList.remove("hidden"); };
  const holdEnd = () => { clearTimeout(holdTimer); holdTimer = null; if (!holding) return false; holding = false; v.playbackRate = holdWas; holdTag.classList.add("hidden"); return true; };
  v.addEventListener("pointerdown", (e) => { if (e.button === 0 && !v.paused) { clearTimeout(holdTimer); holdTimer = setTimeout(holdStart, 400); } });
  ["pointerup", "pointercancel", "pointerleave"].forEach((n) => v.addEventListener(n, () => { if (holdEnd()) { holdSkipClick = true; setTimeout(() => { holdSkipClick = false; }, 50); } }));
  v.addEventListener("contextmenu", (e) => { if (holding || holdTimer) e.preventDefault(); });
  const keysUp = (e) => { if (e.key !== " " || !spaceDown) return; e.preventDefault(); spaceDown = false; if (!holdEnd()) { v.paused ? v.play() : v.pause(); } };
  document.addEventListener("keyup", keysUp);
  // Full check 3C: a finger works like the phone app. One tap shows or hides the controls (it used to pause), two quick
  // taps on the left or right side go back or ahead 10 seconds. A mouse click still pauses, two clicks = full screen.
  let lastTap = 0, lastTapX = 0;
  pl.addEventListener("pointerdown", (e) => { finger = e.pointerType === "touch"; }, true);
  const jumpBy = (by) => {
    v.currentTime = Math.max(0, Math.min(total(), v.currentTime + by));
    holdTag.textContent = by < 0 ? "10 seconds back" : "10 seconds ahead";
    holdTag.classList.remove("hidden");
    clearTimeout(jumpBy.t); jumpBy.t = setTimeout(() => { if (!holding) holdTag.classList.add("hidden"); }, 700);
  };
  // An open menu or the Episodes list: the first click beside it (or Esc) only closes it
  const closeMenus = () => {
    const open = $(".player .panel"), eps = $("#pEps:not(.hidden)");
    if (open) open.remove();
    if (eps) eps.classList.add("hidden");
    return !!(open || eps);
  };
  pl.addEventListener("click", (e) => {
    if (holdSkipClick) { holdSkipClick = false; return; }
    // Keys go back to the player after a mouse click, so Enter and Space don't press the same button again
    const used = e.detail > 0 && e.target.closest(".controls button, .pcorner button");
    if (used && document.activeElement === used) used.blur();
    if (e.target !== v && !e.target.classList.contains("center-msg")) return poke();
    if (closeMenus()) return poke();
    if (!finger) { v.paused ? v.play() : v.pause(); return poke(); }
    const now = Date.now(), w = pl.clientWidth, side = e.clientX < w / 3 ? -1 : e.clientX > (w * 2) / 3 ? 1 : 0;
    if (side && now - lastTap < 320 && Math.abs(e.clientX - lastTapX) < w / 4) { lastTap = now; lastTapX = e.clientX; pl.classList.remove("ui"); return jumpBy(side * 10); }
    lastTap = now; lastTapX = e.clientX;
    if (pl.classList.contains("ui")) { clearTimeout(uiTimer); pl.classList.remove("ui"); } else poke();
  });
  v.addEventListener("dblclick", () => { if (!finger) full(); });
  // Full check 3B: the whole page goes full screen, not only the player: messages and pop-ups show there now, and
  // full screen stays on when the next episode starts
  const full = () => B.fullScreen(v);
  $("#pFull").onclick = full;
  // Pop-out player: the video keeps playing in a small window on top of other tabs and apps
  if ($("#pPip")) $("#pPip").onclick = () => {
    (document.pictureInPictureElement ? document.exitPictureInPicture() : v.requestPictureInPicture())
      .catch(() => B.toast("This browser can't pop the video out."));
  };
  // Play speed, remembered per show (or per movie)
  const speedKey = "benflix.speed." + ((isEp && it.SeriesId) || it.Id);
  const setSpeed = (r) => {
    v.defaultPlaybackRate = r; v.playbackRate = r;
    try { if (r === 1) localStorage.removeItem(speedKey); else localStorage.setItem(speedKey, String(r)); } catch (e) {}
  };
  try { const saved = +localStorage.getItem(speedKey); if (saved > 0 && saved !== 1) { v.defaultPlaybackRate = saved; v.playbackRate = saved; } } catch (e) {}
  v.addEventListener("loadedmetadata", () => { if (v.playbackRate !== v.defaultPlaybackRate) v.playbackRate = v.defaultPlaybackRate; });
  $("#pPlay").onclick = () => (v.paused ? v.play() : v.pause());
  $("#pBk").onclick = () => { v.currentTime = Math.max(0, v.currentTime - 10); poke(); };
  $("#pFw").onclick = () => { v.currentTime = Math.min(total(), v.currentTime + 10); poke(); };
  $("#pBack").onclick = () => leave();
  $("#pSub").onclick = () => openPanel("subs");
  $("#pAud").onclick = () => openPanel("audio");
  $("#pGear").onclick = () => openPanel("settings");
  $("#pKeys").onclick = () => showKeys();
  // Ben (clean-up): pressing Play puts the controls away quickly, just long enough to see it switch
  v.addEventListener("play", () => { $("#pPlay").innerHTML = I("pause") + "<em>Pause</em>"; pl.classList.remove("paused-long"); clearTimeout(pausedTimer); poke(600); report("/Progress"); });
  v.addEventListener("pause", () => {
    $("#pPlay").innerHTML = I("play") + "<em>Play</em>"; pl.classList.add("ui"); report("/Progress");
    clearTimeout(pausedTimer); pausedTimer = setTimeout(() => { if (v.paused) pl.classList.add("paused-long"); }, 5000);
  });
  // Glowfin (Ben 2026-12-08, P1): never more than 15 seconds of loading without an answer. After 5 s it says what
  // it waits on; at 15 s a video playing straight from the file switches to Tower's converted copy (once a video).
  // Bug check B2 (Ben 2026-12-12): a drive that was asleep needs 10 to 20 seconds to spin up. The file is fine, so the
  // switch to Tower's converted copy waits for it (up to 40 s) instead of firing at 15 s for the whole video. A small
  // read of the file near where it starts playing tells us: while it hasn't come back, the drive is still waking.
  let driveWaking = false;
  (() => {
    const src = (it.MediaSources || [])[0];
    if (!src || !B.me || it.Type === "TvChannel") return;
    const size = +src.Size || 0, run = +(it.RunTimeTicks || src.RunTimeTicks) || 0;
    const at = size > 1048576 && run > 0 && startTicks > 0 ? Math.min(size - 262144, Math.floor(size * Math.min(1, startTicks / run))) : 0;
    driveWaking = true;
    const done = () => { driveWaking = false; };
    setTimeout(done, 60000);
    fetch(streamUrl(`/Videos/${it.Id}/stream?static=true&mediaSourceId=${encodeURIComponent(src.Id)}&api_key=${encodeURIComponent(B.me.token)}`), { headers: { Range: `bytes=${at}-${at + 65535}` } })
      .then((r) => r.arrayBuffer()).then(done, done);
  })();
  let waitTimers = [], switchedOnce = false;
  const stopWaitTimers = () => { waitTimers.forEach(clearTimeout); waitTimers = []; };
  v.addEventListener("playing", () => { stopWaitTimers(); netFails = 0; msg(""); });
  v.addEventListener("waiting", () => {
    msg("Loading…");
    stopWaitTimers();
    waitTimers.push(setTimeout(() => { if (!stopped && !v.paused && v.readyState < 3) msg(method === "Transcode" ? "Tower is still converting this…" : driveWaking ? "Waking a sleeping drive…" : "Still waiting on Tower…"); }, 5000));
    const began = Date.now();
    const tooLong = () => {
      if (stopped || v.paused || v.readyState >= 3 || method === "Transcode" || switchedOnce) return;
      // The drive is still waking: look again every 2 seconds, up to 40 seconds in all
      if (driveWaking && Date.now() - began < 40000) { waitTimers.push(setTimeout(tooLong, 2000)); return; }
      switchedOnce = true;
      B.problem("fallback", `Loaded too long (${method}), switched to Tower's converted copy`, it.Name);
      B.toast("Switched to Tower's converted copy so it starts");
      audioIndex = audioIndex ?? 0; settings.quality = settings.quality || "auto"; forceTranscode();
    };
    waitTimers.push(setTimeout(tooLong, 15000));
  });
  v.addEventListener("error", () => {
    B.problem("fail", `${(v.error && v.error.code) || "?"} ${(v.error && v.error.message) || ""} (${method})`, it.Name);
    // Straight from Jellyfin didn't work: go back through Tower's helper for the rest of the visit, same file, same spot
    if (method === "DirectPlay" && !stopped && jfDirect && String(v.currentSrc || v.src).startsWith(jfDirect)) { jfDirect = null; load(v.currentTime).catch((e) => fail(B.say(e))); return; }
    if (method === "DirectPlay" && !stopped) { audioIndex = audioIndex ?? 0; settings.quality = settings.quality || "auto"; forceTranscode(); return; }
    // Tower's converted copy (or this browser's own way of playing it) broke too
    if (!stopped && !hls && v.getAttribute("src")) fail("This one won't play in the browser. Try the TV or phone."); });
  const forceTranscode = () => { const at = v.currentTime; source = Object.assign({}, source, { DefaultAudioStreamIndex: -99 }); load(at).catch((e) => fail(B.say(e))); };

  // ---------- skip intro / credits, Up next ----------
  const series = isEp ? it.SeriesId : null;
  let segments = [];
  let alwaysSkip = { intro: new Set(), outro: new Set() };
  const plain = (id) => String(id || "").replace(/-/g, "").toLowerCase();
  B.prefs().then((p) => {
    const c = p.CustomPrefs || {};
    ["intro", "outro"].forEach((k) => { alwaysSkip[k] = new Set(String(c[k === "intro" ? "benflix.autoSkipIntro" : "benflix.autoSkipOutro"] || "").split("|").map(plain).filter(Boolean)); });
  }).catch(() => {});
  // Skip times: Tower's first (it compares every episode's sound, reads chapters, asks TheIntroDB and
  // uses fixes people made), else the server's own. Only times Tower is sure of skip by themselves.
  const fromServer = () => B.get(`/MediaSegments/${it.Id}`).then((r) => { if (!segments.tower) { segments = (r.Items || []).map((s) => ({ type: s.Type, start: s.StartTicks / B.TICKS, end: s.EndTicks / B.TICKS })); chaptersFromSkips(tidySegments(segments, dur || 0)); } }).catch(() => {});
  const useTower = (r) => {
    const list = ((r && r.segments) || []).filter((s) => s.end > s.start).map((s) => ({ type: s.type, start: s.start, end: s.end, sure: !!s.sure, fixed: s.source === "you" || s.source === "fix" }));
    segments = list;
    segments.tower = true;
    chaptersFromSkips(tidySegments(list, dur || 0));
  };
  // An intro is never "Skip credits": credits only count in the last quarter. Credits near the start
  // (an anime opening shows staff names, or the sources mixed up opening and ending) become the intro
  // when they're intro length, else they're dropped. Intro and recap win when kinds overlap.
  const tidySegments = (list, T) => {
    if (!list.some((s) => s.type === "Outro")) return list;
    const out = [];
    list.forEach((s) => {
      if (s.type !== "Outro") return out.push(s);
      if (T > 0 && s.start >= T * 0.75) return out.push(s);
      if (!(T > 0)) return;
      const len = s.end - s.start;
      const hasIntro = list.some((o) => o.type === "Intro" && o.start < s.end && s.start < o.end);
      if (s.start <= T * 0.35 && len >= 12 && len <= 300 && !hasIntro) out.push({ ...s, type: "Intro", sure: false });
    });
    const rank = (s) => (s.type === "Intro" || s.type === "Recap" ? 0 : s.type === "Outro" ? 2 : 1);
    return out.map(creditsToChapter).sort((a, b) => rank(a) - rank(b));
  };
  // Ben 2026-12-10 (Overlord S2 E9): lots of shows have a scene after the end credits. The credits stop where
  // the video's own next chapter starts (like "Epilogue" or "Preview"), unless that chapter is more credits.
  // Same as the TV and phone (CreditsEnd.kt) and Tower (benflix_skips.py).
  const CREDITS_NAMES = /\b(credits|ending|ed|end titles|outro|closing)\b/i;
  // Bug check B3 (Ben 2026-12-12): only a chapter with a real name ("Epilogue", "Preview") ends the credits. Plain
  // marks ("Chapter 12", "12", "00:05:00") say nothing; one inside the credits made Skip credits stop part way
  const PLAIN_NAMES = /^\s*(chapter|chapitre|kapitel|cap[ií]tulo|scene|part)?\s*#?\d+\s*$|^\s*[\d:.]+\s*$/i;
  const namedChapter = (name) => !!String(name || "").trim() && !PLAIN_NAMES.test(name);
  const creditsToChapter = (s) => {
    if (s.type !== "Outro" || chapters.length < 2) return s;
    const cut = chapters.map((c) => ({ at: c.StartPositionTicks / B.TICKS, name: c.Name || "" }))
      .filter((c) => c.at >= s.start + 10 && c.at < s.end - 2 && namedChapter(c.name) && !CREDITS_NAMES.test(c.name))
      .reduce((m, c) => Math.min(m, c.at), Infinity);
    return cut < Infinity ? { ...s, end: cut } : s;
  };
  // Real video still to come after the credits (more than 15 s), so they aren't the end of the episode
  // Q1 (Ben 2026-12-17): a "next time" preview right after the credits isn't a scene, so Up next still shows in the
  // credits and the next episode starts where the preview begins. Same as the TV and phone (CreditsEnd.kt).
  const PREVIEW_NAMES = /\b(preview|next time|next episode|yokoku)\b|予告|次回/i;
  const previewAfter = (outro) => segments.some((s) => s.type === "Preview" && Math.abs(s.start - outro.end) <= 5) ||
    chapters.some((c) => Math.abs(c.StartPositionTicks / B.TICKS - outro.end) <= 3 && PREVIEW_NAMES.test(c.Name || ""));
  const sceneAfter = (outro, T) => !!outro && T > 0 && outro.end < T - 15 && !previewAfter(outro);
  // Ben 2026-12-17 (E3): past 97% counts as watched, same as Tower sets on Jellyfin (was Jellyfin's 90%)
  const WATCHED_AT = 0.97;
  let towerTries = 0;
  const fromTower = () => B.call("GET", `api/skips/${plain(it.Id)}`).then((r) => {
    useTower(r);
    // Tower is still checking this season: ask again in a minute (for up to 10 minutes)
    if (r && r.ready === false && ++towerTries <= 10) setTimeout(() => { if (here()) fromTower(); }, 60000);
  }).catch(() => { if (!segments.tower) fromServer(); });
  fromServer();
  fromTower();
  const words = { Intro: "Skip intro", Recap: "Skip recap", Outro: "Skip credits", Preview: "Skip preview", Commercial: "Skip" };
  // Keep the request itself, so a second ask while the first is still loading waits for the same
  // answer (before, it got "nothing" and the player left, landing back on the episode before).
  let nextAsk = null;
  // Ben 2026-12-02: picked in the holiday row, so the next title in that row plays next
  let holidayNext = null;
  // Batch list 2 (F2): at the end of a season, the anime watch order may say a movie, a special or another
  // show's season comes next (orderNext), or name one that isn't on Glowfin yet (orderAsk: Ask for it)
  let orderNext = null, orderAsk = null;
  const askOrder = isEp ? Promise.race([
    B.call("GET", `api/watchorder/after?item=${encodeURIComponent(it.Id)}`).catch(() => null),
    new Promise((r) => setTimeout(() => r(null), 8000)),
  ]) : Promise.resolve(null);
  // The whole show's episodes, asked once for Up next and Previous (Q2, R2)
  let showEpsAsk = null;
  const showEps = () => showEpsAsk || (showEpsAsk = B.get(`/Shows/${it.SeriesId}/Episodes?userId=${u}&IsMissing=false&EnableUserData=true&Fields=Overview,SpecialEpisodeNumbers`).catch((e) => { showEpsAsk = null; throw e; }));
  const findNext = () => {
    if (!nextAsk) nextAsk = (async () => {
      holidayNext = B.holidayNext ? await B.holidayNext(it).catch(() => null) : null;
      if (holidayNext) return holidayNext;
      const after = await askOrder;
      if (after && after.piece) {
        if (after.play) {
          orderNext = await B.get(`/Users/${u}/Items/${after.play}?Fields=Overview`).catch(() => null);
          if (orderNext) return orderNext;
        }
        if (after.piece.ask && ["missing", "some", "soon"].includes(after.piece.state) && !B.me.kids) orderAsk = after.piece;
      }
      if (isEp) {
        // Q2 (Ben 2026-12-17): the same order as the show page and the TV (seasons in order, specials where they
        // aired), not Jellyfin's raw order, which left most specials at the very end
        const r = await showEps();
        const all = B.storyOrder((r.Items || []).filter((x) => x.LocationType !== "Virtual" && (x.ParentIndexNumber !== 0 || B.isMovieSpecial(x) || x.Id === it.Id)));
        const at = all.findIndex((x) => x.Id === it.Id);
        const list = (at < 0 ? [] : all.slice(at + 1)).slice(0, 12);
        // Skip filler (an anime show's page): Up next jumps over filler episodes of that show
        const n = list.find((x) => !(B.story && B.story.skipThis(it.SeriesId, x))) || list[0];
        return n || null;
      }
      if (B.q("trailer")) return null;
      const r = await B.get(`/Items/${it.Id}/Similar?userId=${u}&Limit=12`);
      return (r.Items || []).find((x) => !(x.UserData || {}).Played) || null;
    })().catch(() => { nextAsk = null; return null; });
    return nextAsk;
  };
  const autoNext = settings.autoplay !== false && (isEp || autoplayCount < 3);
  // Seconds until this episode's credits end (or the video, with no credits time or a scene after them)
  const untilEnd = () => {
    const T = total(), o = tidySegments(segments, T).find((s) => s.type === "Outro");
    const end = o && !sceneAfter(o, T) && v.currentTime < o.end ? Math.min(o.end, T) : T;
    return end - v.currentTime;
  };
  const showUpNext = async () => {
    nextShown = true;
    const n = await findNext();
    if (!here() || away()) return;
    if (orderAsk) showOrderAsk(orderAsk, !!n);
    if (!n) return;
    askAhead(n);
    const box = $("#pNext");
    const wait = isEp ? 10 : 20;
    box.classList.remove("hidden");
    // End of episode screen (Idea Box 31): the credits shrink into a window top right and the next one takes
    // the screen (its picture, name, length, story). Watch credits brings the video back to full size.
    const mins = n.RunTimeTicks ? Math.round(n.RunTimeTicks / B.TICKS / 60) : 0;
    const ends = mins ? ` · Ends at ${B.clock(new Date(Date.now() + mins * 60000))}` : "";
    // Ben 2026-12-17 (E2): an episode stays full size while it still plays (lots of anime play the ending song over
    // the last scene, which Tower can't tell from credits). It shrinks once the video has ended.
    if (!isEp || untilEnd() <= 0) $("#pl").classList.add("endscr");
    box.innerHTML = `<div class="endart" style="background-image:url('${B.thumb(n, 1280)}')"></div><div class="endwords">
      <div class="endhead">${n === holidayNext ? "Up next in the holiday row" : n === orderNext ? "Next in the watch order" : isEp ? "Next episode" : "Watch next"}</div>
      <div class="endname">${esc(n.Type === "Episode" ? `S${n.ParentIndexNumber} E${n.IndexNumber} · ${n.Name}` : n.Name)}</div>
      ${mins ? `<div class="dim">${mins} min${ends}</div>` : ""}
      ${n.Overview ? `<div class="endov">${esc(n.Overview)}</div>` : ""}
      ${autoNext ? `<div class="cd"><i id="cdBar" style="width:100%"></i></div>` : ""}
      <div class="row"><button class="btn white" id="nPlay">${I("play")} Play now</button><button class="btn" id="nStay">Watch credits</button></div></div>`;
    $("#nPlay").onclick = () => { sessionStorage.setItem("benflix.autoplays", "0"); goNext(n); };
    $("#nStay").onclick = () => { box.classList.add("hidden"); $("#pl").classList.remove("endscr"); clearInterval(cd); upNextBack = null; };
    let left = isEp ? Math.max(1, Math.ceil(untilEnd())) : wait, cd = null;
    const cdTotal = left;
    // Bug batch 2 (P2): going back to before the credits (you skipped too far, then pressed left) closes this
    // screen and stops its countdown. Before, the countdown ran on and the next one started mid-episode.
    upNextBack = () => { upNextBack = null; clearInterval(cd); box.classList.add("hidden"); $("#pl").classList.remove("endscr"); nextShown = false; };
    if (autoNext) {
      // Ben 2026-12-17 (E2): an episode's countdown runs to the end of its credits (or of the video), so the next
      // one never starts over the last scene. Movies keep their 20 seconds.
      const bar = () => { const b = $("#cdBar"); if (b) b.style.width = `${Math.max(0, (left / cdTotal) * 100)}%`; };
      if (isEp) requestAnimationFrame(bar);
      else requestAnimationFrame(() => { const b = $("#cdBar"); if (b) { b.style.transition = `width ${wait}s linear`; b.style.width = "0%"; } });
      cd = setInterval(() => { if (v.paused) return; left = isEp ? Math.ceil(untilEnd()) : left - 1; if (isEp) bar(); if (left <= 0) { clearInterval(cd); sessionStorage.setItem("benflix.autoplays", String(autoplayCount + 1)); goNext(n); } }, 1000);
      B.onLeave(() => clearInterval(cd));
    }
  };
  // Batch list 2 (F2): the next one in the watch order isn't on Glowfin yet: a corner card, click it to ask
  const showOrderAsk = (p, alsoNext) => {
    orderAsk = null;
    B.corner({
      id: `order-${it.Id}`, title: `Next in the watch order: ${p.title}`,
      line: `It isn't on Glowfin yet${alsoNext ? ". The show's next episode is below" : ""} · Click to ask for it`,
      run: () => B.askWatchOrderPiece(p).then(() => B.toast(`Asked for ${p.title}`)).catch(() => B.toast(`Couldn't ask for ${p.title} right now. Try the show's Watch order tab.`)),
    });
  };
  // Swap this episode for the next one in the browser history, so Back never lands on the one before
  const goNext = (n) => {
    if (away()) return B.dropKept();
    if (holidayNext && n === holidayNext && B.holidayMovedTo) B.holidayMovedTo(n);
    finish(); B.go(`#/play/${n.Id}`, { replace: true });
  };
  $("#pNx") && ($("#pNx").onclick = async () => { const n = await findNext(); if (n) goNext(n); else B.toast("That was the last episode."); });
  // Previous episode (clean-up, Ben 2026-11-18): the episode before in the show, dimmed on the first one
  let prevEp = null;
  if (isEp && it.SeriesId) {
    // R2 (Ben 2026-12-17): the same story order as Up next and the show page (specials where they aired, movie-length
    // ones kept), not Jellyfin's neighbours with every special dropped
    showEps().then((r) => {
      const list = B.storyOrder((r.Items || []).filter((x) => x.LocationType !== "Virtual" && (x.ParentIndexNumber !== 0 || B.isMovieSpecial(x) || x.Id === it.Id)));
      const i = list.findIndex((x) => x.Id === it.Id);
      prevEp = i > 0 ? list[i - 1] : null;
      const b = $("#pPv"); if (b && prevEp) b.disabled = false;
    }).catch(() => {});
  }
  $("#pPv") && ($("#pPv").onclick = () => { if (prevEp) goNext(prevEp); else B.toast("This is the first episode."); });

  v.addEventListener("timeupdate", () => {
    if (stopped) return; // the page has gone (the bar isn't there any more)
    const t = v.currentTime;
    if (subDelay) moveCues(); // words that arrive while playing get moved too
    drawBar();
    const now = performance.now();
    if (!v.paused && lastTick) WT.add(Math.min(5000, now - lastTick));
    lastTick = now;
    const seg = tidySegments(segments, total()).find((s) => t >= s.start && t < s.end - 1 && words[s.type]);
    const sk = $("#pSkip");
    if (seg) {
      const auto = (seg.type === "Intro" || seg.type === "Recap") && series && alwaysSkip.intro.has(plain(series)) || seg.type === "Outro" && series && alwaysSkip.outro.has(plain(series));
      // One skip per kind, so a refreshed time (after a fix) doesn't jump again
      if ((auto || settings.autoskip) && seg.sure !== false && !skipped.has(seg.type)) { skipped.add(seg.type); v.currentTime = seg.end; B.toast(words[seg.type].replace("Skip", "Skipped")); return; }
      sk.textContent = words[seg.type]; sk.classList.remove("hidden"); sk.onclick = () => { skipped.add(seg.type); v.currentTime = seg.end; sk.classList.add("hidden"); };
    } else sk.classList.add("hidden");
    // Same as the TV and phone: while the Up next box is showing, it is the one thing in that corner
    // (Play now / Watch credits). Skip credits comes back if you pick Watch credits.
    if (!$("#pNext").classList.contains("hidden")) sk.classList.add("hidden");
    const outro = tidySegments(segments, total()).find((s) => s.type === "Outro");
    const T = total();
    // Ben 2026-12-10: with a scene after the credits, Up next waits for the end of the video (the end of the
    // video then plays the next one, like the TV and phone) instead of counting down over that scene
    // Ben 2026-12-17 (Overlord S4 E10): an episode with no credits time is played to the very end. Lots of anime
    // have no ending song, so the last 25 seconds are still the show; Up next popped up over them. Now the end of
    // the video plays the next one (or shows Up next with autoplay off), like the TV and phone. Movies keep the
    // last minute, since a movie with no credits time almost always ends in credits.
    const nearEnd = !outro && !isEp && T - t < 60;
    if (!nextShown && T > 60 && ((outro && t >= outro.start && !sceneAfter(outro, T)) || nearEnd)) showUpNext();
    // (2 seconds of slack, so a tiny step back at the very start of the credits doesn't flick the screen away)
    else if (upNextBack && T > 60 && (outro ? t < outro.start - 2 : T - t > (isEp ? 3 : 62))) upNextBack();
  });
  // A scene after the credits kept Up next back, so with autoplay off it shows now instead of leaving
  v.addEventListener("ended", async () => {
    if (away()) return B.dropKept();
    const n = await findNext();
    if (n && autoNext) return goNext(n);
    // Bug batch 4 (V2): with "Play the next episode by itself" off (or after 3 movies in a row), the end of the
    // video used to close the player even while Up next was on screen. Now Up next stays until it's answered,
    // and shows again if Watch credits had put it away.
    if (n && !nextShown) return showUpNext();
    if (n && $("#nPlay")) { $("#pNext").classList.remove("hidden"); $("#pl").classList.add("endscr"); $("#nPlay").focus(); return; }
    leave();
  });
  const progress = () => { if (!v.paused) report("/Progress"); };
  B.every(10000, progress);

  // ---------- the one settings panel (Redesign 2 pl-family, same as the TV and phone) ----------
  // Speed, Quality and the rest people change first, then "Something wrong?" with every repair.
  const QUALITY_WORDS = { auto: "Best", "1080": "Sharp (1080p)", "720": "Good (720p)", "480": "Light (480p)" };
  const QUALITY_STEPS = ["auto", "1080", "720", "480"];
  const fixNoSound = () => { B.toast("No sound? Bringing it back…"); audioIndex = audioIndex ?? 0; forceTranscode(); };
  const fixPicture = () => {
    const now = settings.quality || "auto", next = QUALITY_STEPS[QUALITY_STEPS.indexOf(now) + 1];
    if (!next) return B.toast("That's the lightest picture already. Pick Something else, tell Ben, so he can look at it.");
    settings.quality = next; B.setWebSetting("quality", next);
    B.toast(`Trying a lighter picture: ${QUALITY_WORDS[next]}. Change it back in Settings > Quality.`);
    load(v.currentTime).catch((err) => fail(B.say(err)));
  };
  // ---------- Idea Box 25 "Also counts for": someone watching with Ben on his profile keeps up too ----------
  // Only the main profile (Jellyfin only lets an admin save someone else's spot). The ticks last until the player is left.
  const alsoOk = !!(B.me && B.me.admin && !B.me.kids && (it.Type === "Movie" || it.Type === "Episode"));
  B.alsoFor = B.alsoFor || [];
  const drawAlso = async (p) => {
    const box = $("[data-alsolist]", p); if (!box) return;
    if (!B.familyUsers) B.familyUsers = await B.jf("GET", "/Users?isDisabled=false").then((list) => (list || []).filter((x) => x.Id !== B.uid())).catch(() => null);
    if (!box.isConnected) return;
    const list = B.familyUsers || [];
    box.innerHTML = list.length ? list.map((x) => `<button class="opt ${B.alsoFor.some((y) => y.id === x.Id) ? "on" : ""}" data-also="${esc(x.Id)}" data-name="${esc(x.Name || "")}">${esc(x.Name || "Someone")}</button>`).join("") : '<p class="dim">There are no other profiles on Glowfin yet.</p>';
  };
  const copyToAlso = (posTicks, len) => {
    const people = alsoOk ? B.alsoFor : [];
    if (!people.length || posTicks <= 0) return;
    const finished = len > 0 && posTicks / B.TICKS >= len * WATCHED_AT;
    people.forEach((x) => {
      const done = finished
        ? B.jf("POST", `/UserPlayedItems/${it.Id}?userId=${enc(x.id)}`)
        : B.jf("POST", `/UserItems/${it.Id}/UserData?userId=${enc(x.id)}`, { PlaybackPositionTicks: posTicks, LastPlayedDate: new Date().toISOString() });
      done.catch(() => {});
    });
  };
  // Clean-up (Ben 2026-11-18): Subtitles, Audio and Settings each open their own box, nothing repeated
  const openPanel = (kind) => {
    const old = $(".player .panel");
    if (old) { old.remove(); if (old.dataset.kind === kind) return; }
    const streams = (source && source.MediaStreams) || [];
    const audio = streams.filter((s) => s.Type === "Audio"), subs = B.menuSubs(streams, subIndex);
    const subOn = subIndex !== -1, cur = subs.find((x) => x.Index === subIndex) || {};
    const canMove = subOn && cur.IsTextSubtitleStream !== false;
    const p = document.createElement("div");
    p.className = "panel";
    p.dataset.kind = kind;
    const head = (title) => `<button class="circle" style="float:right" data-x>${I("x")}</button><h3 style="margin:4px 0 0">${title}</h3>
      <p class="dim" style="font-size:13px;margin:2px 0 0">${esc(B.lastPlayed.title || "")}</p>`;
    const volOn = !v.muted && v.volume > 0, volPct = Math.round((v.muted ? 0 : v.volume) * 100);
    if (kind === "subs") p.innerHTML = head("Subtitles") + `
      <h4 id="psSubs">Pick subtitles</h4><button class="opt ${subIndex === -1 ? "on" : ""}" data-s="-1">Off</button>${subs.map((s) => `<button class="opt ${s.Index === subIndex ? "on" : ""}" data-s="${s.Index}">${esc(B.subLabel(s, streams))}${s.IsTextSubtitleStream === false ? "<small>pictures, can't be moved</small>" : ""}</button>`).join("")}
      <h4>Something off?</h4>
      <button class="opt" data-subwrong>${I("sub")} Subtitle timing<small>${!subOn ? "Turn subtitles on above first" : B.me.kids ? "Move them yourself below" : "Let Tower line them up, or move them yourself below"}</small></button>
      <div class="timing hidden">${!B.me.kids && subOn ? `<button class="opt" data-towerfix>Let Tower line them up<small>Tower matches the words to the voices</small></button>` : ""}
      ${canMove ? `<p class="dim" style="font-size:13px;margin:8px 0 8px">Or move them yourself. Words show up before people talk? Press + to make them later. Words come after? Press −. (Keys: G sooner, H later.) <b data-delaynow>${esc(delayText())}</b></p><div class="delay-row">${[[-10, "−10 s"], [-1, "−1 s"], [-0.5, "−½ s"], [0.5, "+½ s"], [1, "+1 s"], [10, "+10 s"], [0, "Reset"]].map(([d, label]) => `<button class="opt" data-delay="${d}">${label}</button>`).join("")}</div>` : subOn ? `<p class="dim" style="font-size:13px;margin:8px 0">These subtitles are pictures, so they can't be moved by hand.</p>` : ""}</div>
      ${!B.me.kids ? `<button class="opt" data-better>${I("sub")} Subtitles are wrong<small>${subOn ? "Wrong words? Different ones are fetched, and Angler is told" : "Tower looks for subtitles"}</small></button>` : ""}`;
    else if (kind === "audio") p.innerHTML = head("Audio") + `
      <h4 id="psAudio">Sound track</h4>${audio.map((s) => `<button class="opt ${s.Index === audioIndex ? "on" : ""}" data-a="${s.Index}">${esc(s.DisplayTitle || s.Language || "Track")}</button>`).join("") || '<p class="dim">One sound track.</p>'}
      <h4>Volume</h4>
      <div class="pvol"><button class="circle" data-mute title="Sound on / off (M)">${I(volOn ? "vol" : "mute")}</button><input type="range" min="0" max="100" step="1" value="${volPct}" style="--v:${volPct}%" aria-label="Volume" data-vol><b data-volnum>${volPct}%</b></div>`;
    else p.innerHTML = head("Settings") + `
      <h4>Play speed</h4><div class="delay-row five">${SPEEDS.map((r) => `<button class="opt ${v.playbackRate === r ? "on" : ""}" data-speed="${r}">${r === 1 ? "Normal" : r + "×"}</button>`).join("")}</div>
      <h4>Quality</h4>${QUALITY_STEPS.map((k) => `<button class="opt ${(settings.quality || "auto") === k ? "on" : ""}" data-q="${k}">${QUALITY_WORDS[k]}</button>`).join("")}
      ${series ? `<h4>This show</h4><button class="opt ${alwaysSkip.intro.has(plain(series)) ? "on" : ""}" data-skip="intro">Always skip the intro</button><button class="opt ${alwaysSkip.outro.has(plain(series)) ? "on" : ""}" data-skip="outro">Always skip the credits</button>` : ""}
      ${alsoOk ? `<h4>Also counts for</h4><p class="dim" style="font-size:13px;margin:-4px 0 8px">Tick who's watching with you. When this ends, it's marked watched for them too.</p><div data-alsolist><p class="dim">Looking for family profiles…</p></div>` : ""}
      <button class="opt more" data-story>${I("info")} Story and details<small>What it's about, the studio and more</small></button>
      <button class="opt more" data-wrong aria-expanded="false">${I("flag")} Something wrong?<small>No sound, stutters, a bad copy and more</small></button>
      <div class="wronglist hidden">
      <button class="opt" data-nosound>${I("flag")} No sound<small>Glowfin brings it back</small></button>
      ${segments.tower && !B.me.kids ? `<button class="opt" data-skipwrong>${I("flag")} Skip at the wrong time<small>Mark the right spot</small></button><div class="fixlist hidden"><p class="dim" style="font-size:13px;margin:4px 0 10px">Pause at the right spot, then press one. Glowfin finds the same spot in the show's other episodes too.</p>${FIXES.map(([k, label, hint]) => `<button class="opt" data-fix="${k}">${esc(label)}${hint ? `<small>${esc(hint)}</small>` : ""}</button>`).join("")}</div>` : ""}
      <button class="opt" data-stutter>${I("flag")} Picture stutters<small>Tries a lighter picture</small></button>
      ${(it.Type === "Movie" || it.Type === "Episode") && !B.me.kids ? `<button class="opt" data-badcopy>${I("flag")} This copy is bad<small>Glitches, wrong language, wrong episode or cut off</small></button><div class="badask hidden"><p class="dim" style="font-size:13px;margin:4px 0 10px">Tower throws this copy away, never picks it again, and finds a new one. It's usually back within an hour. Ben sees it on the Server page.</p><button class="opt" data-badyes>Yes, find a new copy</button></div>` : ""}
      <button class="opt" data-report>${I("flag")} Something else, tell Ben<small>He gets a note</small></button></div>
      ${B.me.admin ? `<p class="dim" style="font-size:13px;margin-top:16px">${esc(method === "DirectPlay" ? "Playing the file as it is" : method === "DirectStream" ? "Repackaged on the fly (light work for the server)" : "Converted on the fly (the server is working)")}</p>` : ""}`;
    pl.appendChild(p);
    pl.classList.add("ui");
    if (alsoOk && kind === "settings") drawAlso(p);
    if (kind === "subs") { const on = $(".opt.on[data-s]", p) || $("[data-s]", p); if (on) on.focus(); }
    if (kind === "audio") { const on = $(".opt.on[data-a]", p) || $("[data-a]", p); if (on) on.focus({ preventScroll: true }); }
    // The volume slider in the Audio box (the bar has none now)
    const vr = $("[data-vol]", p);
    if (vr) {
      const draw = () => {
        const pct = Math.round((v.muted ? 0 : v.volume) * 100);
        vr.value = pct; vr.style.setProperty("--v", pct + "%");
        $("[data-volnum]", p).textContent = pct + "%";
        $("[data-mute]", p).innerHTML = I(pct === 0 ? "mute" : "vol");
      };
      let saveT;
      vr.addEventListener("input", () => {
        v.volume = vr.value / 100; if (+vr.value > 0) v.muted = false; draw();
        clearTimeout(saveT); saveT = setTimeout(() => B.setWebSetting("volume", v.volume), 300);
      });
      vr.addEventListener("change", () => vr.blur()); // so Space and the arrow keys go back to the player
      $("[data-mute]", p).onclick = (e) => { e.stopPropagation(); v.muted = !v.muted; if (!v.muted && v.volume === 0) v.volume = 0.5; draw(); };
    }
    p.onclick = async (e) => {
      if (e.target.closest("[data-x]")) return p.remove();
      const a = e.target.closest("[data-a]"), s = e.target.closest("[data-s]"), qq = e.target.closest("[data-q]"), sk = e.target.closest("[data-skip]");
      const fx = e.target.closest("[data-fix]"), dl = e.target.closest("[data-delay]");
      if (dl) return nudgeSubs(+dl.dataset.delay);
      const al = e.target.closest("[data-also]");
      if (al) {
        const id = al.dataset.also, had = B.alsoFor.some((x) => x.id === id);
        B.alsoFor = had ? B.alsoFor.filter((x) => x.id !== id) : B.alsoFor.concat([{ id, name: al.dataset.name }]);
        al.classList.toggle("on", !had);
        return;
      }
      const sp = e.target.closest("[data-speed]");
      if (sp) { setSpeed(+sp.dataset.speed); $$("[data-speed]", p).forEach((b) => b.classList.toggle("on", b === sp)); return B.toast("Play speed: " + (+sp.dataset.speed === 1 ? "normal" : sp.dataset.speed + "×")); }
      if (fx) { p.remove(); return fixSkip(fx.dataset.fix); }
      const wr = e.target.closest("[data-wrong]");
      if (wr) {
        // Easier to use 20 (Ben 2026-12-26): every repair sits behind this one line
        const shut = $(".wronglist", p).classList.toggle("hidden");
        wr.setAttribute("aria-expanded", String(!shut));
        if (!shut) wr.scrollIntoView({ block: "start", behavior: "smooth" });
        return;
      }
      if (e.target.closest("[data-story]")) { p.remove(); return showStory(); }
      if (e.target.closest("[data-skipwrong]")) return $(".fixlist", p).classList.toggle("hidden");
      if (e.target.closest("[data-nosound]")) { p.remove(); return fixNoSound(); }
      if (e.target.closest("[data-stutter]")) { p.remove(); return fixPicture(); }
      if (e.target.closest("[data-better]")) { p.remove(); return fixSubs(true); }
      if (e.target.closest("[data-subwrong]")) {
        if (!subOn) return B.toast("Turn subtitles on at the top first.");
        return $(".timing", p).classList.toggle("hidden");
      }
      if (e.target.closest("[data-towerfix]")) { p.remove(); return fixSubs(); }
      if (e.target.closest("[data-report]")) { p.remove(); v.pause(); return B.report(B.lastPlayed); }
      if (e.target.closest("[data-badcopy]")) return $(".badask", p).classList.toggle("hidden");
      if (e.target.closest("[data-badyes]")) { p.remove(); v.pause(); return badCopy(); }
      if (a) { audioIndex = +a.dataset.a; keepTrack("a"); p.remove(); return load(v.currentTime).catch((err) => fail(B.say(err))); }
      if (s) {
        const idx = +s.dataset.s, st = subs.find((x) => x.Index === idx);
        subIndex = idx; keepTrack("s"); p.remove();
        if (!burnedIn() && (idx === -1 || (st && st.DeliveryMethod === "External"))) { showSubs(); return report("/Progress"); } // tell Tower straight away
        return load(v.currentTime).catch((err) => fail(B.say(err))); // picture subtitles are drawn in by the server
      }
      if (qq) { settings.quality = qq.dataset.q; B.setWebSetting("quality", qq.dataset.q); p.remove(); return load(v.currentTime).catch((err) => fail(B.say(err))); }
      if (sk) {
        const k = sk.dataset.skip, set = alwaysSkip[k], on = !set.has(plain(series));
        on ? set.add(plain(series)) : set.delete(plain(series));
        sk.classList.toggle("on", on);
        const dashed = (id) => id.length === 32 ? `${id.slice(0, 8)}-${id.slice(8, 12)}-${id.slice(12, 16)}-${id.slice(16, 20)}-${id.slice(20)}` : id;
        B.savePrefs((c) => { const key = k === "intro" ? "benflix.autoSkipIntro" : "benflix.autoSkipOutro"; c[key] = [...set].map(dashed).join("|") || null; }).catch(() => {});
      }
    };
  };

  // ---------- Idea Box 29 "This copy is bad": Tower throws the file away and finds a new copy ----------
  const badCopy = async () => {
    const title = it.Type === "Episode" ? [it.SeriesName, it.ParentIndexNumber != null && it.IndexNumber != null ? `S${it.ParentIndexNumber} E${it.IndexNumber}` : ""].filter(Boolean).join(" ") : it.Name;
    // Ben's Server page lists it like any other report
    B.savePrefs((c) => {
      const lines = String(c["benflix.problems"] || "").split("\n").filter(Boolean);
      lines.push([Date.now(), it.Id, String(title || it.Name || "").replace(/[|\n]/g, " "), "This copy is bad", "Web browser"].join("|"));
      c["benflix.problems"] = lines.slice(-100).join("\n");
    }).catch(() => {});
    try {
      const r = await B.call("POST", "api/bad-copy", { id: it.Id });
      B.toast((r && r.message) || "Tower is finding a new copy. It's usually back within an hour.");
    } catch (err) { B.toast(B.say(err)); }
  };

  // ---------- "Skip came at the wrong time?": saved on Tower at the spot the video is at now ----------
  const fixSkip = async (kind) => {
    const at = Math.round(v.currentTime * 100) / 100;
    let r;
    try { r = await B.call("POST", `api/skips/${plain(it.Id)}/fix`, { kind, at }); } catch (err) { return B.toast(B.say(err)); }
    useTower(r);
    // Don't jump away straight after marking where something starts (you may want to mark its end too)
    if (kind === "intro_start") skipped.add("Intro");
    if (kind === "credits_start") skipped.add("Outro");
    if (kind === "undo") skipped.clear();
    B.toast(`Saved: ${(r && r.saved) || "your fix"}. ${kind.startsWith("no_intro") || kind === "undo" ? "" : "Tower is fixing the other episodes of this show too."}`.trim());
  };

  // ---------- "Subtitles are early or late": Tower lines them up with the voices ----------
  const fixSubs = async (better) => {
    const was = ((source && source.MediaStreams) || []).find((x) => x.Index === subIndex) || {};
    let job;
    try { job = await B.call("POST", `api/subsync/${enc(it.Id)}`, { index: subIndex, better: !!better }); } catch (err) { return B.toast(B.say(err)); }
    B.toast(job.message || "Tower is lining the subtitles up. It takes a minute or two.");
    for (let i = 0; i < 90 && here(); i++) {
      await new Promise((r) => setTimeout(r, 4000));
      try { job = await B.call("GET", `api/subsync/${enc(it.Id)}`); } catch (e) { continue; }
      if (job.state === "done" || job.state === "failed") break;
    }
    if (!here()) return;
    B.toast(job.message || "Done.");
    if (job.state !== "done" || !job.changed) return;
    const before = new Set(((source && source.MediaStreams) || []).map((x) => x.Index));
    await load(v.currentTime).catch((err) => fail(B.say(err)));
    // Subtitles that were inside the video come back as a new choice: switch to it
    const fresh = ((source && source.MediaStreams) || []).filter((x) => x.Type === "Subtitle" && x.IsExternal && !before.has(x.Index) && (!was.Language || (x.Language || "") === was.Language));
    if (fresh.length) { subIndex = fresh[fresh.length - 1].Index; await load(v.currentTime).catch(() => {}); }
  };

  // ---------- episodes list in the player ----------
  // Full check 3G: the same list as the TV and phone: every season on top, the one you're in lit. Picking an episode
  // swaps this one for it (Back goes to the show's page, not to the one before) and starts where you left it.
  const drawEps = async (seasonId) => {
    const box = $("#pEps"), strip = $("[data-epstrip]", box);
    $$("[data-season]", box).forEach((b) => b.classList.toggle("on", b.dataset.season === seasonId));
    strip.innerHTML = `<p class="dim epwait">Looking for episodes…</p>`;
    const r = await B.get(`/Shows/${it.SeriesId}/Episodes?userId=${u}&SeasonId=${seasonId}&IsMissing=false&Fields=Overview`).catch(() => null);
    if (!strip.isConnected || !$(`[data-season="${CSS.escape(seasonId)}"].on`, box)) return; // another season was picked meanwhile
    const list = ((r && r.Items) || []).filter((e) => e.LocationType !== "Virtual");
    strip.innerHTML = list.length
      ? B.row("", list.map((e) => B.wideCard(e, { href: `#/play/${e.Id}`, title: `${e.IndexNumber != null ? e.IndexNumber + ". " : ""}${e.Name}`, tag: e.Id === it.Id ? "Playing now" : "" })))
      : `<p class="dim epwait">${r ? "No episodes here yet." : "Couldn't load the episodes. Close this and try again."}</p>`;
    strip.onclick = (e) => {
      const a = e.target.closest("a[data-id]"); if (!a) return;
      e.preventDefault();
      if (a.dataset.id === it.Id) return box.classList.add("hidden");
      const ep = list.find((x) => x.Id === a.dataset.id) || {}, spot = ep.UserData && ep.UserData.PlaybackPositionTicks > 0;
      finish(); B.go(`#/play/${a.dataset.id}${spot ? "?resume=1" : ""}`, { replace: true });
    };
    const cur = $(`[data-id="${CSS.escape(it.Id)}"]`, strip); if (cur) cur.scrollIntoView({ inline: "center", block: "nearest" });
  };
  if (isEp) $("#pList").onclick = async () => {
    const box = $("#pEps"), was = !box.classList.contains("hidden");
    closeMenus();
    if (was) return;
    const r = await B.get(`/Shows/${it.SeriesId}/Seasons?userId=${u}`).catch(() => null);
    if (!here()) return;
    const seasons = ((r && r.Items) || []).filter((x) => x.LocationType !== "Virtual");
    box.innerHTML = `<div class="ephead"><b>${esc(it.SeriesName || "Episodes")}</b><button class="circle" data-epx title="Close (E or Esc)">${I("x")}</button></div>
      ${seasons.length > 1 ? `<div class="epseasons">${seasons.map((x) => `<button class="chip" data-season="${esc(x.Id)}">${esc(x.Name || "")}</button>`).join("")}</div>` : `<span data-season="${esc(it.SeasonId)}" hidden></span>`}
      <div data-epstrip></div>`;
    box.classList.remove("hidden");
    $("[data-epx]", box).onclick = () => box.classList.add("hidden");
    $$("button[data-season]", box).forEach((b) => { b.onclick = () => drawEps(b.dataset.season); });
    await drawEps(it.SeasonId);
    const on = $(".epseasons .on", box); if (on) on.scrollIntoView({ inline: "center", block: "nearest" });
  };

  // The same Story and details panel as the title page: the I key, or the line in Settings
  const showStory = () => {
    const name = isEp ? `${it.SeriesName || ""} · S${it.ParentIndexNumber}:E${it.IndexNumber} · ${it.Name || ""}` : (it.Name || "");
    const facts = [[isEp ? "Network" : "Studio", (it.Studios || []).slice(0, 2).map((x) => x.Name).join(", ")], ["Genres", (it.Genres || []).join(", ")], ["Year", it.ProductionYear || ""]].filter((f) => f[1]);
    B.side(`<h3>Story and details</h3><p class="dim">${esc(name)}</p>${it.Overview ? `<p class="tp-full">${esc(it.Overview)}</p>` : ""}<div class="tp-sidedet">${facts.map((f) => `<p><b>${esc(f[0])}</b> ${esc(String(f[1]))}</p>`).join("")}</div>`);
  };

  // ---------- keyboard ----------
  // A held skip key stops at the start or the end until it's let go, so it never runs on into the next episode
  let skipOn = false;
  const skipKey = (e, by) => {
    if (!e.repeat) skipOn = true;
    if (!skipOn) return;
    const to = Math.max(0, Math.min(total(), v.currentTime + by));
    if (to <= 0 || to >= total()) skipOn = false;
    v.currentTime = to;
  };
  const keys = (e) => {
    if (e.target.tagName === "INPUT" || $(".shade")) return;
    const k = e.key;
    // Full check 3F: with a menu open the keys belong to the menu (Up and Down move in it, Enter and Space pick, Esc closes it)
    const menu = $(".player .panel");
    if (menu) {
      if (k === "Escape") { e.preventDefault(); menu.remove(); return poke(); }
      if ((k === "Enter" || k === " ") && menu.contains(e.target)) return;
      if (k === "ArrowUp" || k === "ArrowDown") {
        e.preventDefault();
        const list = $$("button", menu).filter((b) => b.offsetParent), at = list.indexOf(document.activeElement);
        const to = list[at < 0 ? 0 : Math.max(0, Math.min(list.length - 1, at + (k === "ArrowDown" ? 1 : -1)))];
        if (to) to.focus();
        return;
      }
    }
    if (k === "Escape" && closeMenus()) { e.preventDefault(); return poke(); }
    // Space pauses when let go quickly, and plays at 2x for as long as it's held
    if (k === " ") { e.preventDefault(); if (!e.repeat && !spaceDown) { spaceDown = true; clearTimeout(holdTimer); holdTimer = setTimeout(holdStart, 400); } return; }
    if (k === "k") { e.preventDefault(); v.paused ? v.play() : v.pause(); return; } // play/pause set how long the controls stay
    else if (k === "ArrowLeft") { skipKey(e, -10); }
    else if (k === "ArrowRight") { skipKey(e, 10); }
    else if (k === "ArrowUp") { e.preventDefault(); v.muted = false; v.volume = Math.min(1, v.volume + 0.1); B.setWebSetting("volume", v.volume); }
    else if (k === "ArrowDown") { e.preventDefault(); v.volume = Math.max(0, v.volume - 0.1); B.setWebSetting("volume", v.volume); }
    else if (k === "j") { skipKey(e, -10); }
    else if (k === "l") { skipKey(e, 10); }
    else if (k === "f" || k === "F") full();
    else if (k === "m" || k === "M") { v.muted = !v.muted; B.toast(v.muted ? "Sound off (M turns it back on)" : "Sound on"); }
    else if (k === "s" || k === "S" || k === "c" || k === "C") toggleSubs();
    else if (k === "g" || k === "G") nudgeSubs(-0.5);
    else if (k === "h" || k === "H") nudgeSubs(0.5);
    else if (k === "Enter") { const sk = $("#pSkip:not(.hidden)"); if (sk) sk.click(); else return; }
    else if ((k === "n" || k === "N") && $("#pNx")) $("#pNx").click();
    else if ((k === "p" || k === "P") && $("#pPv")) $("#pPv").click();
    else if (k === "e" && $("#pList")) $("#pList").click();
    else if (k === "i" || k === "I") showStory();
    else if (/^[0-9]$/.test(k) && !e.ctrlKey && !e.metaKey) { v.currentTime = (total() * +k) / 10; }
    else if (k === "?" || (k === "/" && e.shiftKey)) { e.preventDefault(); showKeys(); return; }
    else if (k === "Escape" && !document.fullscreenElement) leave();
    else return;
    poke();
  };
  // Benflix "Keyboard shortcuts": S turns subtitles on and off (back to the last ones you had on)
  let lastSub = null;
  const toggleSubs = () => {
    const subs = B.menuSubs((source && source.MediaStreams) || [], lastSub); // not the signs and songs ones
    if (!subs.length) return B.toast("No subtitles for this one.");
    if (subIndex !== -1) {
      lastSub = subIndex; subIndex = -1; keepTrack("s"); B.toast("Subtitles off");
      if (burnedIn()) return load(v.currentTime).catch((err) => fail(B.say(err))); // drawn into the picture: new stream without them
      return showSubs();
    }
    const pick = subs.find((x) => x.Index === lastSub) || subs.find((x) => /^(en|eng)$/i.test(x.Language || "")) || subs[0];
    subIndex = pick.Index;
    keepTrack("s");
    B.toast("Subtitles: " + B.subLabel(pick, (source && source.MediaStreams) || []));
    if (pick.DeliveryMethod === "External" && !burnedIn()) showSubs();
    else load(v.currentTime).catch((err) => fail(B.say(err))); // picture subtitles are drawn in by the server
  };
  const KEYS = [
    ["Space or K", "Play / pause"], ["Hold Space or the mouse", "2× speed while held"], ["← / →  or  J / L", "Back / forward 10 seconds"], ["↑ / ↓", "Louder / quieter"],
    ["F", "Full screen"], ["M", "Sound on / off"], ["C or S", "Subtitles on / off"], ["G / H", "Subtitles earlier / later"], ["Enter", "Skip intro or credits"],
    ["N / P", "Next / previous episode"], ["E", "Episodes"], ["I", "Story and details"], ["0 to 9", "Jump to 0% to 90%"], ["Esc", "Leave the player"], ["?", "Show this list"],
  ];
  const showKeys = () => {
    const old = $(".player .keys-help");
    if (old) return old.remove();
    const box = document.createElement("div");
    box.className = "panel keys-help";
    box.innerHTML = `<button class="circle" style="float:right" data-x>${I("x")}</button><h3 style="margin:4px 0 12px">Keyboard shortcuts</h3>
      ${KEYS.map(([key, what]) => `<div class="keyrow"><kbd>${esc(key)}</kbd><span>${esc(what)}</span></div>`).join("")}`;
    box.onclick = (e) => { if (e.target.closest("[data-x]")) box.remove(); };
    pl.appendChild(box);
    pl.classList.add("ui");
  };
  document.addEventListener("keydown", keys);
  // Glowfin (W1): the main keys, shown once on this browser, then never again (? still lists them all)
  try {
    if (!localStorage.getItem("glowfin.playerKeysShown")) {
      localStorage.setItem("glowfin.playerKeysShown", "1");
      const tip = document.createElement("div");
      tip.className = "keytip";
      tip.innerHTML = [["Space", "Pause"], ["← →", "10 seconds"], ["F", "Full screen"], ["C", "Subtitles"]].map(([k, w]) => `<span><kbd>${k}</kbd>${w}</span>`).join("");
      pl.appendChild(tip);
      setTimeout(() => tip.remove(), 7000);
    }
  } catch (e) {}

  // ---------- stopping ----------
  const popped = () => !stopped && document.pictureInPictureElement === v;
  const finish = () => {
    if (stopped) return;
    stopped = true;
    const pos = Math.round(v.currentTime * B.TICKS);
    const len = v.duration > 0 ? v.duration : dur;
    // Batch list 1 (A1): stopped while the end credits roll = watched, so it leaves Continue watching
    const credits = len > 0 ? tidySegments(segments, len).find((s) => s.type === "Outro") : null;
    // Ben 2026-12-17 (E4): not when a scene comes after the credits: then the spot is kept, so the scene isn't lost
    const inCredits = !!credits && !sceneAfter(credits, len) && v.currentTime >= credits.start && v.currentTime / len < WATCHED_AT;
    if (len > 0 && (inCredits || v.currentTime / len >= WATCHED_AT)) forgetKept();
    const saving = report("/Stopped", { PositionTicks: pos })
      .then(() => inCredits && B.me && B.jf("POST", `/UserPlayedItems/${it.Id}?userId=${B.uid()}`).catch(() => B.jf("POST", `/Users/${B.uid()}/PlayedItems/${it.Id}`)).catch(() => {}));
    saving.then(() => copyToAlso(inCredits ? Math.round(len * B.TICKS) : pos, len));
    // Ben 2026-12-09: the show page you go back to waits for the saved spot (at most 4 s), so it says Resume
    const spot = Promise.race([saving, new Promise((ok) => setTimeout(ok, 4000))]).catch(() => {}).then(() => { if (B.savingSpot === spot) B.savingSpot = null; });
    B.savingSpot = spot;
    B.ahead = {};
    if (method !== "DirectPlay" && B.me) B.jf("DELETE", `/Videos/ActiveEncodings?deviceId=${enc("benflix-web-" + B.me.device)}&playSessionId=${enc(playSession || "")}`).catch(() => {});
    WT.send();
    if (hls) hls.destroy();
    v.removeAttribute("src"); try { v.load(); } catch (e) {}
    B.videoKeys(null);
  };
  const leave = () => { if (!popped()) finish(); B.alsoFor = []; if (document.fullscreenElement) document.exitFullscreen().catch(() => {}); B.back(); };
  const unload = () => {
    if (stopped || !B.me) return;
    fetch("api/web/jf/Sessions/Playing/Stopped", { method: "POST", keepalive: true, headers: { "Content-Type": "application/json", "X-Benflix-Token": B.me.token, "X-Benflix-Device": B.me.device || "" },
      body: JSON.stringify({ ItemId: it.Id, MediaSourceId: source && source.Id, PlaySessionId: playSession, PositionTicks: Math.round(v.currentTime * B.TICKS) }) }).catch(() => {});
  };
  window.addEventListener("pagehide", unload);
  const quiet = () => { document.removeEventListener("keydown", keys); document.removeEventListener("keyup", keysUp); clearTimeout(holdTimer); clearTimeout(uiTimer); clearTimeout(pausedTimer); };
  const onLeave = () => {
    quiet();
    if (popped()) return keepPlaying();
    finish(); window.removeEventListener("pagehide", unload);
  };
  B.onLeave(onLeave);

  // ---------- popped out: keep playing while you browse (like YouTube) ----------
  // Leaving the player while the video is in the pop-out window keeps this page alive but hidden.
  // Closing the pop-out stops it; "Back to tab" (or the "Back to the video" pill) brings the player back.
  const keepPlaying = () => {
    const tick = setInterval(progress, 10000);
    B.keepPage(myHash, {
      stop: () => {
        clearInterval(tick); finish(); window.removeEventListener("pagehide", unload);
        if (document.pictureInPictureElement === v) document.exitPictureInPicture().catch(() => {});
      },
      back: () => {
        clearInterval(tick);
        myNav = B.nav;
        B.every(10000, progress);
        B.onLeave(onLeave);
        document.addEventListener("keydown", keys);
        document.addEventListener("keyup", keysUp);
        poke();
      },
      pause: () => v.pause(),
    });
  };
  v.addEventListener("leavepictureinpicture", () => {
    // The pop-out's X pauses the video first; "Back to tab" keeps it playing
    setTimeout(() => { if (away()) (v.paused ? B.dropKept() : B.restoreKept()); }, 250);
  });

  // Full check 3H: Play and Pause on a keyboard, headphones or a phone's lock screen work the video. They always went to
  // the music player, so they did nothing here (or started an old song).
  B.videoKeys(v, {
    title: isEp ? `S${it.ParentIndexNumber} E${it.IndexNumber} · ${it.Name}` : it.Name, artist: isEp ? it.SeriesName : String(it.ProductionYear || ""), art: B.thumb(it, 560),
    next: isEp ? () => { if (!away()) $("#pNx").click(); } : null, prev: isEp ? () => { if (!away() && prevEp) goNext(prevEp); } : null,
  });

  try { await load(startTicks / B.TICKS); } catch (e) { fail(B.say(e)); }
  poke();
});
