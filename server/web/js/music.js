/* Benflix web: Music, the violet fifth door. The music page (Made for you, Your playlists, Recently added,
   Most played, Artists, Browse by), album / playlist / mix pages, artist pages, a player bar along the bottom of
   every page, and Now playing (cover, songs, words and the wave). Music keeps going while you
   browse; starting a movie or show stops it. Keys: Space pauses, Left / Right change song (on Now playing),
   L likes the song. */

(() => {
  const MUSIC = "#7AA7FF", ON_MUSIC = "#0F1521"; // the one Glowfin area colour (Ben 2026-11-18)
  B.DOORS.music = { key: "music", name: "Music", desc: "Your songs and playlists", color: MUSIC, icon: "note" };
  const I = B.I;
  const esc = (t) => String(t ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
  const enc = encodeURIComponent;
  const $ = (s, r) => (r || document).querySelector(s);
  const $$ = (s, r) => Array.from((r || document).querySelectorAll(s));
  const SONG_FIELDS = "Fields=ParentId,DateCreated,RunTimeTicks,ChildCount&EnableUserData=true";
  const ICON = {
    note: '<path d="M9 18V5l11-2v13"/><circle cx="6" cy="18" r="3"/><circle cx="17" cy="16" r="3"/>',
    shuffle: '<path d="M16 3h5v5M4 20 21 3M21 16v5h-5M15 15l6 6M4 4l5 5" transform="translate(-0.5 0)"/>',
    prev: '<path d="M19 4.5v15L9 12l10-7.5Z" fill="currentColor"/><path d="M5 5v14" stroke-width="2.6"/>',
    queue: '<path d="M3 6h13M3 12h13M3 18h8M18 14v7M21 17l-3 4-3-4" transform="translate(0 -1.5)"/>',
    stop: '<rect x="6" y="6" width="12" height="12" rx="2" fill="currentColor"/>',
    // Glowfin (M1): Repeat (two arrows round a loop) and Lyrics (a microphone), centred in their 24 x 24 box
    repeat: '<path d="M17 2.5l3 3-3 3M4 11.5v-1a5 5 0 0 1 5-5h11M7 21.5l-3-3 3-3M20 12.5v1a5 5 0 0 1-5 5H4"/>',
    lyrics: '<rect x="9" y="3" width="6" height="11" rx="3"/><path d="M5.5 11a6.5 6.5 0 0 0 13 0M12 17.5V21"/>',
    // Dislikes (Ben 2026-12-02): a thumbs-down, and Undo's curved arrow
    dislike: '<path d="M7 13v-9H4v9zM7 13l4 7a2 2 0 0 0 2.5-2.5L13 14h5.5a2 2 0 0 0 2-2.3l-1.2-6A2 2 0 0 0 17.3 4H7"/>',
    undo: '<path d="M9 14L4 9l5-5M4 9h10.5a5.5 5.5 0 0 1 0 11H11"/>',
  };
  // The shared title page (title.js) draws icons from the main set, so lend it shuffle
  if (typeof P === "object" && !P.shuffle && ICON.shuffle) P.shuffle = ICON.shuffle;
  const icon = (name, cls) => (ICON[name] ? `<svg class="i ${cls || ""}" viewBox="0 0 24 24" aria-hidden="true">${ICON[name]}</svg>` : I(name, cls));
  const len = (ticks) => B.hms((ticks || 0) / B.TICKS);
  const items = async (q) => ((await B.get(`/Users/${B.uid()}/Items?Recursive=true&${q}`)).Items || []);
  const cover = (it, h) => {
    if (!it) return "";
    const tags = it.ImageTags || {};
    if (tags.Primary) return B.img(it.Id, "Primary", { h: h || 360, tag: tags.Primary });
    if (it.AlbumId) return B.img(it.AlbumId, "Primary", { h: h || 360, tag: it.AlbumPrimaryImageTag });
    return "";
  };
  // When an album has no cover yet (Tower looks for one every hour), the artist's photo stands in, then a music note
  const artistArt = (it, h) => {
    const a = (it && ((it.AlbumArtists || [])[0] || (it.ArtistItems || [])[0])) || null;
    return a && a.Id ? B.img(a.Id, "Primary", { h: h || 360 }) : "";
  };
  // Cover, then the artist's photo underneath: a picture that doesn't load lets the next one show
  const artLayers = (it, h) => {
    const l = [cover(it, h), artistArt(it, h)].filter(Boolean);
    return l.length ? `background-image:${l.map((u) => `url('${u}')`).join(",")}` : "";
  };
  const showArt = (el, urls, onArt) => {
    const list = urls.filter(Boolean);
    el.classList.remove("np-noart");
    const next = () => {
      const u = list.shift();
      if (!u) {
        el.style.backgroundImage = "";
        el.classList.add("np-noart");
        return onArt && onArt("");
      }
      const im = new Image();
      im.onload = () => {
        if (el.dataset.want !== key) return;
        el.style.backgroundImage = `url('${u}')`;
        if (onArt) onArt(u);
      };
      im.onerror = () => el.dataset.want === key && next();
      im.src = u;
    };
    const key = list.join("|");
    if (el.dataset.want === key) return;
    el.dataset.want = key;
    next();
  };
  const artistOf = (s) => (s.AlbumArtist || (s.Artists || []).join(", ") || "");

  // ---------- the player (one <audio> for the whole visit) ----------
  const M = (B.music = { queue: [], index: -1, added: new Set(), thenTitle: "", liked: new Set() });
  const audio = new Audio();
  audio.preload = "auto";
  M.audio = audio;
  // Your own volume (the slider) lives in audio._level; the fade between songs only sets audio._fade and the
  // real volume is the two multiplied, so a fade never throws your level away (it used to reset to 100%).
  audio._level = 1;
  audio._fade = 1;
  const setFade = (f) => {
    audio._fade = f;
    const v = Math.max(0, Math.min(1, audio._level * f));
    if (Math.abs(audio.volume - v) > 0.005) audio.volume = v;
  };
  // Music starting pauses a video that is still playing in the pop-out window
  audio.addEventListener("play", () => { if (B.kept && B.kept.pause) B.kept.pause(); });
  let session = "";
  // When the server converts a song on the fly the browser can't tell how long it is (duration = Infinity)
  // and can't jump inside it, so the length comes from Jellyfin and a jump restarts the stream at that point.
  let offset = 0;
  const live = () => !(isFinite(audio.duration) && audio.duration > 0);
  const pos = () => offset + (audio.currentTime || 0);
  const songLen = () => {
    const s = M.queue[M.index];
    if (!live()) return audio.duration + offset;
    return s && s.RunTimeTicks ? s.RunTimeTicks / B.TICKS : 0;
  };
  M.pos = pos;
  M.len = songLen;
  const report = (what, extra) => {
    const s = M.queue[M.index];
    if (!s || !B.me) return;
    B.jf("POST", "/Sessions/Playing" + what, Object.assign({ ItemId: s.Id, PlaySessionId: session, PositionTicks: Math.round(pos() * B.TICKS), IsPaused: audio.paused, PlayMethod: "Transcode" }, extra || {})).catch(() => {});
  };
  const src = (s) => `api/web/stream/Audio/${enc(s.Id)}/universal?UserId=${B.uid()}&DeviceId=${enc("benflix-web-" + (B.me.device || ""))}&Container=mp3,aac,m4a|aac,m4b|aac,flac,webma,webm|webma,wav,ogg&TranscodingContainer=mp3&TranscodingProtocol=http&AudioCodec=mp3&MaxStreamingBitrate=320000&api_key=${enc(B.me.token)}`;
  const seek = (t) => {
    const s = M.queue[M.index];
    if (!s) return;
    const d = songLen();
    t = Math.max(0, d ? Math.min(t, d - 1) : t);
    if (!live() && offset === 0) { audio.currentTime = t; return; }
    if (!live() && t >= offset) { audio.currentTime = t - offset; return; }
    const playing = !audio.paused;
    offset = t;
    audio.src = src(s) + "&StartTimeTicks=" + Math.round(t * B.TICKS);
    if (playing) audio.play().catch(() => {});
    report("/Progress");
  };
  M.seek = seek;
  // If the server sent the whole file after a jump (it ignores the start point), move to the right spot ourselves
  audio.addEventListener("loadedmetadata", () => {
    const s = M.queue[M.index];
    const full = s && s.RunTimeTicks ? s.RunTimeTicks / B.TICKS : 0;
    if (offset > 0 && !live() && full && audio.duration > full - offset + 5) { const t = offset; offset = 0; audio.currentTime = t; }
  });
  // Batch list 1 (B1): no gap between songs. While a song plays, the next one is fetched into memory, so when
  // this one ends the next starts at once (no wait for Tower). Only for songs that come as they are (not
  // converted on the fly), and only one song ahead.
  let pre = null; // { key, url, ctl }
  const ready = (s) => {
    if (!pre || pre.key !== s._key || !pre.url) return null;
    const u = pre.url;
    pre = null;
    setTimeout(() => URL.revokeObjectURL(u), 60000);
    return u;
  };
  const prefetch = () => {
    const n = M.queue[M.index + 1];
    if (!n || !B.me || M.repeat === 2 || (pre && pre.key === n._key)) return;
    if (pre) { try { pre.ctl.abort(); } catch (e) {} if (pre.url) URL.revokeObjectURL(pre.url); }
    const ctl = new AbortController(), mine = { key: n._key, url: null, ctl };
    pre = mine;
    fetch(src(n), { signal: ctl.signal }).then((r) => {
      const big = +(r.headers.get("Content-Length") || 0);
      if (!r.ok || big > 150e6) { ctl.abort(); throw new Error("skip"); }
      return r.blob();
    }).then((b) => { if (pre === mine) mine.url = URL.createObjectURL(b); }).catch(() => { if (pre === mine) pre = null; });
  };
  // Fade between songs (Settings > Picture and sound, off unless turned on): the last 4 seconds fade out and
  // the next song fades in over 2, but never between two songs of one album (they're made to flow).
  let fadeNext = null, fadeInto = false;
  const flowsOn = () => { const a = M.queue[M.index], b = M.queue[M.index + 1]; return !!(a && b && a.AlbumId && a.AlbumId === b.AlbumId); };
  setInterval(() => {
    if (audio.paused) return;
    const len = songLen(), t = pos();
    if (len > 0 && len - t < 40) prefetch();
    if (!B.webSettings().musicFadeOn) { if (audio._fade !== 1) setFade(1); fadeInto = false; return; }
    let v = 1;
    const n = M.queue[M.index + 1];
    if (n && len > 30 && len - t < 4 && !flowsOn() && M.repeat !== 2) { v = Math.max(0, (len - t) / 4); fadeNext = n._key; }
    if (fadeInto && t < 2) v = Math.min(v, Math.max(0.05, t / 2));
    else if (fadeInto) fadeInto = false;
    if (Math.abs(audio._fade - v) > 0.01 || (v === 1 && audio._fade !== 1)) setFade(v);
  }, 100);
  const load = (i, play) => {
    if (!B.me) return;
    if (M.index >= 0 && M.queue[M.index] && !audio.paused) report("/Stopped");
    M.index = i;
    const s = M.queue[i];
    if (!s) return;
    heard(s.Id);
    session = Math.random().toString(36).slice(2);
    offset = 0;
    if (!audio._levelSet) {
      // Your saved music volume is used from the first song, even before the music bar is on screen
      const sv = B.webSettings().musicVolume;
      if (sv != null && isFinite(+sv)) audio._level = Math.max(0, Math.min(1, +sv));
      audio._levelSet = true;
      setFade(audio._fade);
    }
    audio.src = ready(s) || src(s);
    if (play !== false) audio.play().catch(() => {});
    fadeInto = fadeNext === s._key;
    fadeNext = null;
    report("", {});
    M.lyrics = null;
    loadLyrics(s);
    checkLiked(s);
    if ("mediaSession" in navigator) {
      const art = cover(s, 512);
      navigator.mediaSession.metadata = new MediaMetadata({ title: s.Name || "", artist: artistOf(s), album: s.Album || "", artwork: art ? [{ src: art, sizes: "512x512" }] : [] });
    }
    draw();
  };
  // Bumped by Stop and by starting a new list, so a mix that arrives late can't restart or change it
  let gen = 0;
  // Batch list 2 (G1): shuffle spreads artists out (never the same one twice in a row when there's a choice),
  // and songs heard lately on this computer wait until the end
  const shufArtist = (s) => ((s.AlbumArtist || (s.Artists || [])[0] || "") + "").toLowerCase() || null;
  const recentIds = () => { try { return new Set(JSON.parse(localStorage.getItem("benflix.musicRecent") || "[]")); } catch (e) { return new Set(); } };
  const heard = (id) => {
    try {
      const list = JSON.parse(localStorage.getItem("benflix.musicRecent") || "[]").filter((x) => x !== id);
      list.push(id);
      localStorage.setItem("benflix.musicRecent", JSON.stringify(list.slice(-150)));
    } catch (e) {}
  };
  const spread = (songs, after) => {
    const recent = recentIds();
    const mixed = songs.slice();
    for (let i = mixed.length - 1; i > 0; i--) { const j = Math.floor(Math.random() * (i + 1)); [mixed[i], mixed[j]] = [mixed[j], mixed[i]]; }
    const out = [];
    let last = after ? shufArtist(after) : null;
    [mixed.filter((x) => !recent.has(x.Id)), mixed.filter((x) => recent.has(x.Id))].forEach((pool) => {
      while (pool.length) {
        let at = pool.findIndex((x) => { const a = shufArtist(x); return !a || a !== last; });
        if (at < 0) at = 0;
        const pick = pool.splice(at, 1)[0];
        out.push(pick);
        last = shufArtist(pick);
      }
    });
    return out;
  };
  M.spreadShuffle = spread;
  M.playList = (songs, start, shuffle, title, place, picked) => {
    gen++;
    // Music redesign 3: what you played from goes to the top of Keep listening and Recently played (on every screen)
    if (place && place.kind) B.musicPlayed(place);
    songs = (songs || []).filter((s) => s.Type === "Audio");
    if (!songs.length) return;
    start = Math.max(0, Math.min(start || 0, songs.length - 1));
    // Dislikes (Ben 2026-12-02): disliked songs are left out, except the one song picked on purpose
    if (picked == null) picked = start > 0;
    const chosen = picked ? songs[start] : null;
    const kept = songs.filter((s) => s === chosen || !isDisliked(s.Id));
    if (kept.length) { songs = kept; start = chosen ? songs.indexOf(chosen) : 0; }
    let list = songs.slice(start);
    if (shuffle) {
      const first = chosen || songs[Math.floor(Math.random() * songs.length)];
      const rest = spread(songs.filter((s) => s !== first), first);
      list = [first].concat(rest);
    }
    // Songs you added to Up next yourself stay, right after the first song (a new album only replaces "Then plays")
    const keep = M.queue.slice(M.index + 1).filter((s) => M.added.has(s._key));
    list.forEach((s, i) => { list[i] = Object.assign({}, s, { _key: Math.random() }); });
    M.queue = [list[0]].concat(keep, list.slice(1));
    pickedKey = chosen ? list[0]._key : null;
    M.thenTitle = title || "";
    M.place = place || null;
    M.sourceId = null;
    load(0);
  };
  M.addToUpNext = (s) => {
    const song = Object.assign({}, s, { _key: Math.random() });
    M.added.add(song._key);
    if (M.index < 0) { M.queue = [song]; return load(0); }
    let at = M.index + 1;
    while (at < M.queue.length && M.added.has(M.queue[at]._key)) at++;
    M.queue.splice(at, 0, song);
    draw();
    B.toast(`Added to Up next: ${s.Name}`);
  };
  M.playNext = (s) => {
    const song = Object.assign({}, s, { _key: Math.random() });
    M.added.add(song._key);
    if (M.index < 0) { M.queue = [song]; return load(0); }
    M.queue.splice(M.index + 1, 0, song);
    draw();
    B.toast(`Plays next: ${s.Name}`);
  };
  M.next = (noLearn) => {
    // Skip learning (Music redesign 3): a song skipped in its first 30 seconds 3 times stays out of your mixes
    const cur = M.current();
    if (!noLearn && cur && pos() < 30 && B.me && !B.me.kids) B.call("POST", "api/music/me/skip", { id: cur.Id }).catch(() => {});
    // Dislikes: disliked songs further on are passed over (unless picked on purpose)
    let i = M.index + 1;
    while (i < M.queue.length - 1 && M.queue[i]._key !== pickedKey && isDisliked(M.queue[i].Id)) i++;
    if (i < M.queue.length) load(i); else keepGoing(true);
  };
  // ---------- dislikes (Ben 2026-12-02) ----------
  // Saved per profile on Tower (api/music/me/dislike), the same list the TV and phones use
  let pickedKey = null;
  function isDisliked(id) {
    if (!B.me || B.me.kids) return false;
    return !!(me && (me.dislikes || []).some((d) => d.id === id));
  }
  M.isDisliked = isDisliked;
  M.undo = null; // { song, at } for the 8 seconds of Undo
  let undoTimer = null;
  const setDisliked = async (s, on) => {
    const mine = me || (me = { recents: [], searches: [], pins: [] });
    const artist = (s.AlbumArtist || (s.Artists || [])[0] || "");
    mine.dislikes = (mine.dislikes || []).filter((d) => d.id !== s.Id).concat(on ? [{ id: s.Id, name: s.Name || "", artist, at: Date.now() / 1000 }] : []);
    $$(`.srow[data-sid="${s.Id}"]`).forEach((r) => r.classList.toggle("dis", on));
    if (on && (M.liked.has(s.Id) || (s.UserData || {}).IsFavorite)) {
      try { await B.jf("DELETE", `/Users/${B.uid()}/FavoriteItems/${enc(s.Id)}`); M.liked.delete(s.Id); s.UserData = Object.assign(s.UserData || {}, { IsFavorite: false }); $$(`[data-heart="${s.Id}"]`).forEach((h) => h.classList.remove("on")); } catch (e) {}
    }
    await meSave("api/music/me/dislike", { id: s.Id, name: s.Name || "", artist, on });
  };
  M.setDisliked = setDisliked;
  // The Dislike button (bar, Now playing, D key): the playing song is disliked and the next one starts; Undo for 8 s
  M.dislike = () => {
    const s = M.current();
    if (!s) return;
    if (M.undo) return M.undoDislike();
    const at = M.index, key = s._key;
    M.undo = { song: s, key, at };
    setDisliked(s, true);
    B.toast(`Skipped ${s.Name}`, 8000, { sub: "It won't play in your mixes or shuffles", act: { label: "Undo", key: "D", run: () => M.undoDislike() } });
    clearTimeout(undoTimer);
    undoTimer = setTimeout(() => { M.undo = null; draw(); }, 8000);
    if (M.index + 1 < M.queue.length) M.next(true); else { audio.pause(); draw(); }
  };
  M.undoDislike = () => {
    const u = M.undo;
    if (!u) return;
    M.undo = null;
    clearTimeout(undoTimer);
    setDisliked(u.song, false);
    B.toast("Brought it back");
    const i = M.queue.findIndex((x) => x._key === u.key);
    if (i >= 0) { pickedKey = u.key; load(i); } else draw();
  };
  M.prev = () => { if (pos() > 4 || M.index === 0) seek(0); else load(M.index - 1); };
  M.toggle = () => {
    if (!M.queue.length) return;
    // A song that failed to load starts again from where it was instead of doing nothing
    if (audio.error && M.current()) return reload(M.current(), pos());
    if (audio.paused) audio.play().catch(() => {}); else audio.pause();
  };
  M.stop = () => {
    if (!M.queue.length) return;
    report("/Stopped");
    audio.pause();
    audio.removeAttribute("src");
    try { audio.load(); } catch (e) {}
    gen++;
    M.queue = []; M.index = -1; M.added.clear();
    closeNow();
    draw();
  };
  M.current = () => M.queue[M.index];
  // When the list runs out, a mix like the last song keeps going (Ben: "plays to the end, then a matching mix")
  let extending = false;
  const keepGoing = async (startNow) => {
    if (extending) return;
    const last = M.queue[M.queue.length - 1];
    if (!last) return;
    extending = true;
    const mine = gen;
    try {
      const have = new Set(M.queue.map((s) => s.Id));
      const mix = ((await B.get(`/Items/${enc(M.sourceId || last.Id)}/InstantMix?UserId=${B.uid()}&Limit=60&${SONG_FIELDS}`)).Items || []).filter((s) => !have.has(s.Id) && s.Type === "Audio" && !isDisliked(s.Id)).slice(0, 40);
      if (mix.length && mine === gen) {
        M.queue = M.queue.concat(mix.map((s) => Object.assign({}, s, { _key: Math.random() })));
        M.thenTitle = `More like ${last.Name}`;
        if (startNow) load(M.index + 1);
        draw();
      }
    } catch (e) {}
    extending = false;
  };
  audio.addEventListener("ended", () => {
    const s = M.current();
    if (s && B.me) B.jf("POST", `/Users/${B.uid()}/PlayedItems/${enc(s.Id)}`).catch(() => {});
    report("/Stopped");
    // Repeat this song: back to its start; Repeat all: the end of the list goes back to the first song
    if (M.repeat === 2) { seek(0); audio.play().catch(() => {}); return; }
    if (M.repeat === 1 && M.index + 1 >= M.queue.length && M.queue.length) { load(0); return; }
    M.next();
  });
  // A song that fails to load (a far jump or quick skips that Tower dropped) used to leave the player stuck until
  // you left and came back. Now it tries the same song again from the same spot, then moves on to the next song.
  const reload = (s, t) => {
    offset = t > 0 ? t : 0;
    audio.src = src(s) + (offset ? "&StartTimeTicks=" + Math.round(offset * B.TICKS) : "");
    audio.play().catch(() => {});
  };
  let failKey = null, failCount = 0, failAt = 0;
  audio.addEventListener("error", () => {
    const s = M.current();
    if (!s || !audio.getAttribute("src")) return;
    const now = Date.now();
    if (failKey !== s._key || now - failAt > 60000) failCount = 0;
    failKey = s._key; failAt = now; failCount++;
    const t = pos(), mine = gen, idx = M.index;
    setTimeout(() => {
      if (mine !== gen || M.index !== idx || M.current() !== s) return;
      if (failCount <= 2) reload(s, t);
      else if (M.index + 1 < M.queue.length) load(M.index + 1);
    }, failCount === 1 ? 500 : 1500);
  });
  audio.addEventListener("play", draw);
  audio.addEventListener("pause", draw);
  setInterval(() => { if (!audio.paused && M.current()) report("/Progress"); }, 10000);
  window.addEventListener("pagehide", () => { if (M.current() && !audio.paused) report("/Stopped"); });
  // Media keys and the lock screen. A video borrows them while it plays (B.videoKeys) and gives them back after
  M.mediaKeys = () => {
    if (!("mediaSession" in navigator)) return;
    navigator.mediaSession.setActionHandler("previoustrack", () => M.prev());
    navigator.mediaSession.setActionHandler("nexttrack", () => M.next());
    navigator.mediaSession.setActionHandler("play", () => { if (M.current()) audio.play(); });
    navigator.mediaSession.setActionHandler("pause", () => audio.pause());
  };
  M.mediaKeys();

  // ---------- likes ----------
  const checkLiked = async (s) => {
    try {
      const it = await B.get(`/Users/${B.uid()}/Items/${enc(s.Id)}`);
      if (it.UserData && it.UserData.IsFavorite) M.liked.add(s.Id); else M.liked.delete(s.Id);
      draw();
    } catch (e) {}
  };
  M.like = async (id, on) => {
    id = id || (M.current() && M.current().Id);
    if (!id) return;
    if (on == null) on = !M.liked.has(id);
    try {
      await B.jf(on ? "POST" : "DELETE", `/Users/${B.uid()}/FavoriteItems/${enc(id)}`);
      if (on) M.liked.add(id); else M.liked.delete(id);
      B.toast(on ? "Added to Liked songs" : "Taken out of Liked songs");
      draw();
      $$(`[data-heart="${id}"]`).forEach((h) => h.classList.toggle("on", on));
    } catch (e) { B.toast(B.say(e)); }
  };

  // ---------- lyrics ----------
  const loadLyrics = async (s) => {
    try {
      const j = await B.get(`/Audio/${enc(s.Id)}/Lyrics`);
      if (M.current() !== s) return;
      const lines = (j.Lyrics || []).filter((l) => (l.Text || "").trim());
      M.lyrics = lines.length ? { lines, timed: lines.some((l) => l.Start != null && l.Start > 0) } : null;
    } catch (e) { M.lyrics = null; }
    if (M.current() === s) M.lyricsChecked = s.Id;
    drawNow(true);
  };
  const lyricIndex = () => {
    const ly = M.lyrics;
    if (!ly) return -1;
    const t = pos() * B.TICKS;
    if (ly.timed) { let i = -1; ly.lines.forEach((l, n) => { if ((l.Start || 0) <= t) i = n; }); return Math.max(0, i); }
    // Untimed words scroll slowly over the length of the song
    const d = songLen() || 1;
    return Math.min(ly.lines.length - 1, Math.floor((pos() / d) * ly.lines.length));
  };

  // ---------- the player bar (every page) ----------
  let bar;
  function draw() {
    const s = M.current();
    if (!bar) {
      bar = document.createElement("div");
      bar.className = "mbar hidden";
      // Glowfin (W1, Ben: every player keeps every button). Music from scratch (Ben 2026-12-27): along the bottom of the
      // window, the song on the left, what runs the music next to it, its wave with the time either side, then the rest.
      // Narrow windows and phones get two rows (the buttons scroll sideways) instead of fewer buttons.
      const b = (a, ic, title, cls) => `<button class="circle ${cls || ""}" data-a="${a}" title="${title}" aria-label="${title}">${ic}</button>`;
      bar.innerHTML = `<div class="mbar-song"><button class="mbar-open" data-open title="Open the player"><span class="mbar-cover"></span><span class="mbar-words"><b></b><small></small></span></button>${b("like", I("heart"), "Like (L)", "mheart")}${b("dislike", icon("dislike"), "Dislike (D)", "mdis")}</div>
        <div class="mbar-ctl">${b("shuffle", icon("shuffle"), "Shuffle", "mshuf")}${b("prev", icon("prev"), "Previous song")}${b("toggle", "", "Play or pause (Space)", "mplay")}${b("next", I("next"), "Next song")}${b("repeat", icon("repeat"), "Repeat", "mrep")}</div>
        <div class="mbar-time"><span class="mbar-now"></span><canvas class="mbar-wave" title="Click to jump"></canvas><span class="mbar-len"></span></div>
        <div class="mbar-ctl mbar-end">${b("upnext", icon("queue"), "The songs")}${b("lyrics", icon("lyrics"), "The words")}${b("playon", I("tv"), "Play on a TV or phone")}${b("stop", icon("stop"), "Stop")}${b("more", I("more"), "More")}${B.volume("", "circle")}</div>`;
      bar.addEventListener("click", (e) => {
        const a = e.target.closest("[data-a]");
        if (a && a.dataset.a === "more") { e.stopPropagation(); return M.current() && songMenu(a, M.current(), B.me.kids ? null : [{ label: "Songs like this to ask for", value: "similar", run: () => { openNow(); showTab("like"); } }]); }
        if (a) { e.stopPropagation(); return act(a.dataset.a); }
        const wave = e.target.closest(".mbar-wave");
        if (wave) return jumpTo(wave, e);
        if (e.target.closest("[data-open]")) openNow();
      });
      document.body.appendChild(bar);
      B.wireVolume($(".volw", bar), audio, "musicVolume");
      // Music redesign 3: on phones, swipe the mini player left for the next song, right for the one before
      swipe(bar, () => M.next(), () => M.prev(), 60);
    }
    const on = !!s;
    // Ben 2026-11-18 (approved music-reach-1): the menu's Now playing spot under the logo
    if (B.railNow) B.railNow(on ? { name: s.Name || "", artist: artistOf(s), art: cover(s, 120) || "", playing: !audio.paused } : null);
    bar.classList.toggle("hidden", !on);
    document.body.classList.toggle("has-mbar", on);
    if (M.onDraw) M.onDraw();
    if (!on) return drawNow();
    const art = cover(s, 120);
    $(".mbar-cover", bar).style.backgroundImage = art ? `url('${art}')` : "";
    $(".mbar-words b", bar).textContent = s.Name || "";
    $(".mbar-words small", bar).textContent = artistOf(s);
    $("[data-a=toggle]", bar).innerHTML = audio.paused ? I("play") : I("pause");
    $(".mheart", bar).classList.toggle("on", M.liked.has(s.Id));
    const dis = $(".mdis", bar);
    if (dis) { dis.innerHTML = icon(M.undo ? "undo" : "dislike"); dis.title = M.undo ? "Undo the dislike (D)" : "Dislike (D)"; dis.classList.toggle("on", !!M.undo); }
    markModes(bar);
    drawBarTime();
    drawNow();
  }
  // A click along a wave: the song goes on from there
  const jumpTo = (wave, e) => {
    if (!songLen()) return;
    const box = wave.getBoundingClientRect();
    seek(songLen() * Math.max(0, Math.min(1, (e.clientX - box.left) / box.width)));
  };
  // The song as a wave of light, or a plain line when it is turned off in Settings
  function drawWave(c, at) {
    if (!c || !M.current()) return;
    const off = !!B.webSettings().musicBarsOff;
    c.classList.toggle("plain", off);
    c.style.setProperty("--at", Math.min(1, at));
    if (!off) B.songWave(c, M.current().Id, at);
  }
  function drawBarTime() {
    const d = songLen();
    $(".mbar-now", bar).textContent = B.hms(pos());
    $(".mbar-len", bar).textContent = d ? B.hms(d) : "";
    drawWave($(".mbar-wave", bar), d ? pos() / d : 0);
  }
  M.draw = draw;
  M.openNow = () => openNow();
  const act = (a) => {
    if (a === "prev") M.prev();
    else if (a === "next") M.next();
    else if (a === "toggle") M.toggle();
    else if (a === "like") M.like();
    else if (a === "dislike") M.dislike();
    else if (a === "stop") M.stop();
    else if (a === "queue") { closeNow(); B.go("#/upnext"); }
    else if (a === "similar") { openNow(); showTab("like"); }
    else if (a === "about") { openNow(); showTab("about"); }
    else if (a === "shuffle") cycleShuffle();
    else if (a === "repeat") cycleRepeat();
    else if (a === "lyrics") { openNow(); showTab("lyrics", true); }
    else if (a === "upnext") { openNow(); showTab("upnext", true); }
    else if (a === "playon") playOn();
  };
  // Glowfin (M1): Repeat is Off, then the whole list, then this one song
  M.repeat = 0;
  function cycleRepeat() {
    M.repeat = (M.repeat + 1) % 3;
    B.toast(["Repeat off", "Repeat: all", "Repeat: this song"][M.repeat]);
    draw();
  }
  // Shuffle and Repeat light up (aqua) wherever they are: the bar and Now playing
  function markModes(root) {
    if (!root) return;
    const sh = $("[data-a=shuffle]", root), rp = $("[data-a=repeat]", root);
    if (sh) {
      sh.classList.toggle("on", shuffleMode > 0);
      sh.classList.toggle("smart", shuffleMode === 2);
      sh.title = ["Shuffle is off", "Shuffle is on", "Smart shuffle is on"][shuffleMode];
    }
    if (rp) {
      rp.classList.toggle("on", M.repeat > 0);
      rp.classList.toggle("one", M.repeat === 2);
      rp.title = ["Repeat is off", "Repeat is on", "Repeat this song is on"][M.repeat];
    }
  }
  // Music player 2026-11-17: the About tab (the artist and the credits) inside Now playing's panel
  async function aboutInto(box) {
    const s = M.current();
    if (!s || !box) return;
    box.innerHTML = B.spinner();
    const full = await B.get(`/Users/${B.uid()}/Items/${enc(s.Id)}`).catch(() => s);
    const ar = (full.AlbumArtists || [])[0] || (full.ArtistItems || [])[0];
    const artist = ar ? await B.get(`/Users/${B.uid()}/Items/${enc(ar.Id)}`).catch(() => null) : null;
    if (M.current() !== s || !document.body.contains(box)) return;
    const ROLES = { Composer: "Written by", Lyricist: "Words by", Producer: "Produced by", Arranger: "Arranged by", Conductor: "Conducted by" };
    const credits = [];
    if ((full.Artists || []).length) credits.push(["Performed by", full.Artists.join(", ")]);
    const byRole = {};
    (full.People || []).forEach((x) => { if (ROLES[x.Type]) (byRole[x.Type] = byRole[x.Type] || []).push(x.Name); });
    Object.keys(byRole).forEach((k) => credits.push([ROLES[k], [...new Set(byRole[k])].join(", ")]));
    if (full.Album) credits.push(["Album", [full.Album, full.ProductionYear].filter(Boolean).join(" · ")]);
    if ((full.Genres || []).length) credits.push(["Style", full.Genres.slice(0, 3).join(", ")]);
    const pic = ar ? B.img(ar.Id, "Primary", { h: 200 }) : "";
    box.innerHTML = `<div class="mkick">About the artist</div><div class="mabout-ar"><span class="mabout-pic" style="${pic ? `background-image:url('${pic}')` : ""}"></span><b>${esc((ar && ar.Name) || artistOf(s))}</b>${ar ? `<a class="btn small" href="#/artist/${ar.Id}">${I("user")} Go to artist</a>` : ""}</div>
      ${artist && artist.Overview ? `<p class="dim mabout-bio">${esc(artist.Overview)}</p>` : ""}
      ${credits.length ? `<div class="mkick" style="margin-top:14px">Credits</div><div class="np-credits">${credits.map(([r, n]) => `<div class="mcredit"><small class="dim">${esc(r)}</small><div>${esc(n)}</div></div>`).join("")}</div>` : ""}`;
  }
  // Music redesign 3: Play on. Another Benflix (a TV or phone open on Benflix) plays the queue from here, straight away
  async function playOn() {
    const s = M.current();
    if (!s) return;
    const panel = B.side(`<h3>Play on</h3><div id="mplayon">${B.spinner()}</div>`);
    const list = await B.get(`/Sessions?ControllableByUserId=${B.uid()}`).catch(() => []);
    const box = $("#mplayon", panel);
    if (!box) return;
    const seen = new Set();
    const screens = (list || []).filter((x) => String(x.DeviceId || "").startsWith("benflix-") && x.SupportsRemoteControl && !seen.has(x.DeviceId) && seen.add(x.DeviceId));
    if (!screens.length) { box.innerHTML = `<p class="dim">No TV or phone found. Open Glowfin on the TV (any page), then try again.</p>`; return; }
    box.innerHTML = screens.map((x) => `<button class="btn wide" data-sess="${esc(x.Id)}">${I("tv")} ${esc(x.DeviceName || "Glowfin")}${x.UserId !== B.uid() && x.UserName ? ` (${esc(x.UserName)})` : ""}</button>`).join("");
    box.addEventListener("click", async (e) => {
      const b = e.target.closest("[data-sess]"); if (!b) return;
      const ids = M.queue.slice(M.index, M.index + 100).map((x) => x.Id);
      const ticks = Math.round(pos() * B.TICKS);
      try {
        await B.jf("POST", `/Sessions/${enc(b.dataset.sess)}/Playing?playCommand=PlayNow&itemIds=${ids.join(",")}&startIndex=0&startPositionTicks=${ticks}`);
        audio.pause();
        B.closeAll();
        B.toast(`Playing on ${b.textContent.trim()}`);
      } catch (err) { B.toast(`Couldn't reach ${b.textContent.trim()}`); }
    });
  }
  // Music player 2026-11-17: the Songs like this tab. Songs like the playing one that aren't on Benflix yet:
  // the round button plays 30 seconds, picking a song opens its Ask for it panel, and the list keeps its place.
  async function similarInto(box) {
    const s = M.current();
    if (!s || !box) return;
    const title = s.Name || "";
    const artist = (artistOf(s) || "").split(",")[0].trim();
    const admin = B.me.admin;
    box.innerHTML = `<p class="dim">Songs that sound like ${esc(title)} that you don't have yet. The round button plays 30 seconds. Pick one to ask for it.</p><div class="np-sim">${B.spinner()}</div>`;
    let found;
    try { found = await B.call("GET", `api/music/similar?artist=${enc(artist)}&title=${enc(title)}`); } catch (e) { const l = $(".np-sim", box); if (l) l.innerHTML = `<p class="dim">${esc(B.say(e))}</p>`; return; }
    if (M.current() !== s || !document.body.contains(box)) return;
    const songs = (found && found.songs) || [];
    const list = $(".np-sim", box);
    const rows = () => songs.length ? songs.map((x, i) => `<div class="np-simrow">${B.previewBtn(x.id)}<button class="opt" ${x.asked ? "disabled" : `data-sim="${i}"`}>
        <span class="np-simc" style="${x.cover ? `background-image:url('${esc(x.cover)}')` : ""}"></span>
        <span style="min-width:0"><b>${esc(x.title)}</b><small class="dim">${esc(x.asked || x.artist)}</small></span></button></div>`).join("")
      : `<p class="dim">Couldn't find songs like this one that you don't already have. Try another song.</p>`;
    list.innerHTML = rows();
    list.addEventListener("click", (ev) => {
      const one = ev.target.closest("[data-sim]");
      if (!one) return;
      const i = +one.dataset.sim, x = songs[i];
      const ask = B.side(`<h3>${esc(x.title)}</h3><p class="dim">${esc([x.artist, x.album].filter(Boolean).join(" · "))}</p><h4 style="margin:14px 0 8px">Ask for ${esc(x.title)}</h4>
        ${admin ? "" : `<p class="dim">Ben says yes before it downloads.</p>`}
        <div class="acts" style="justify-content:flex-start;margin:4px 0 12px">${B.previewBtn(x.id)}<span class="dim">Hear 30 seconds</span></div>
        <button class="opt" data-pick="song">${admin ? "Ask for this song" : "Ask Ben for this song"}</button>${x.album_id ? `<button class="opt" data-pick="album">${admin ? "Ask for the whole album" : "Ask Ben for the whole album"}</button>` : ""}`);
      ask.addEventListener("click", (e2) => {
        const p = e2.target.closest("[data-pick]");
        if (!p) return;
        const album = p.dataset.pick === "album";
        B.busy(p, async () => {
          await B.call("POST", "api/music/request", { kind: album ? "album" : "song", id: +(album ? x.album_id : x.id) });
          B.previewStop();
          const words = admin ? "Asked for" : "Asked Ben";
          songs.forEach((y) => { if (y === x || (album && y.album_id && String(y.album_id) === String(x.album_id))) y.asked = words; });
          list.innerHTML = rows();
          B.closeAll();
          return admin ? `Asked for ${album ? x.album : x.title}.` : `Asked Ben for ${album ? x.album : x.title}.`;
        });
      });
    });
  }
  setInterval(() => {
    if (!bar || !M.current()) return;
    if (!document.hidden && !document.body.classList.contains("np-open")) drawBarTime();
    drawNow(false, true);
  }, 500);

  // ---------- the player (Music from scratch, Ben 2026-12-27) ----------
  // The page takes the cover's colours. The cover and the names on the left, the songs that play on the right with Words,
  // the artist and More like it beside them, the song's wave over the full width and every button in one row. Words turns
  // the left side into big lyrics; click a line to play from there. Narrow windows and phones stack the same parts.
  let np, npTab = "upnext", tabMoved = false;
  const TABS = () => [["upnext", "Songs"], ["lyrics", "Words"], ["about", (artistOf(M.current()) || "").split(",")[0].trim() || "Artist"]].concat(B.me.kids ? [] : [["like", "More like it"]]);
  const roundBtn = (a, ic, word, cls) => `<button class="np-rb ${cls || ""}" data-a="${a}" aria-label="${word}"><span class="circle">${ic}</span><small>${word}</small></button>`;
  // The page behind gets its own colours back when the player closes
  const LIGHTS = ["--tray", "--trayrgb", "--hl0", "--hl1", "--hl2", "--hl3", "--hl4"];
  let lightBefore = null;
  const rootStyle = document.documentElement.style;
  function openNow() {
    if (!M.current()) return;
    if (!np) {
      np = document.createElement("div");
      np.className = "np";
      np.innerHTML = `<button class="circle np-x" data-x title="Close (Esc)" aria-label="Close">${I("down")}</button>
        <div class="np-main">
          <div class="np-song"><div class="np-cover"></div><div class="np-say"><div class="np-t"></div><div class="np-a"></div><div class="np-al"></div><a class="np-from" hidden></a></div></div>
          <div class="np-side"><div class="np-tabs"></div><div class="np-body"></div></div>
        </div>
        <div class="np-prog"><canvas class="np-line" title="Click to jump (Shift + Left/Right: 10 seconds)"></canvas><div><span class="np-now">0:00</span><span class="np-len">0:00</span></div></div>
        <div class="np-round">${roundBtn("shuffle", icon("shuffle"), "Shuffle", "np-shuf")}${roundBtn("prev", icon("prev"), "Previous")}${roundBtn("toggle", "", "Pause", "np-play")}${roundBtn("next", I("next"), "Next")}${roundBtn("repeat", icon("repeat"), "Repeat", "np-rep")}<i class="np-gap"></i>${roundBtn("like", I("heart"), "Like", "mheart")}${roundBtn("dislike", icon("dislike"), "Dislike", "mdis")}${roundBtn("playon", I("tv"), "Play on")}${roundBtn("stop", icon("stop"), "Stop")}${roundBtn("more", I("more"), "More")}${B.volume("", "circle")}</div>`;
      np.addEventListener("click", (e) => {
        const a = e.target.closest("[data-a]");
        if (a && a.dataset.a === "more") return M.current() && songMenu(a, M.current(), B.me.kids ? null : [{ label: "Songs like this to ask for", value: "similar", run: () => showTab("like") }]);
        if (a) return act(a.dataset.a);
        if (e.target.closest("[data-x]")) return closeNow();
        const tab = e.target.closest("[data-tab]");
        if (tab) return showTab(tab.dataset.tab, true);
        const line = e.target.closest(".np-line");
        if (line) return jumpTo(line, e);
        const jump = e.target.closest("[data-jump]");
        if (jump) { seek(+jump.dataset.jump); return; }
        const play = e.target.closest("[data-playat]");
        if (play) { const q = M.queue[+play.dataset.playat]; if (q) pickedKey = q._key; load(+play.dataset.playat); return; }
        if (e.target.closest("[data-openq]")) { closeNow(); B.go("#/upnext"); }
      });
      document.body.appendChild(np);
      B.wireVolume($(".volw", np), audio, "musicVolume");
    }
    if (!np.classList.contains("on")) lightBefore = LIGHTS.map((n) => rootStyle.getPropertyValue(n));
    np.classList.add("on");
    document.body.classList.add("np-open");
    drawNow(true);
  }
  function closeNow() {
    if (!np || !np.classList.contains("on")) return;
    np.classList.remove("on");
    document.body.classList.remove("np-open");
    B.coverLight(null);
    if (lightBefore) LIGHTS.forEach((n, i) => (lightBefore[i] ? rootStyle.setProperty(n, lightBefore[i]) : rootStyle.removeProperty(n)));
    lightBefore = null;
    if (bar && M.current()) drawBarTime();
  }
  M.openNow = openNow;
  // Going to another page (Go to artist or Go to album in More, a link, or the browser's Back) closes Now playing,
  // which used to stay on top of the new page
  window.addEventListener("hashchange", () => closeNow());
  // Shuffle on the player: one button, Off, then Shuffle, then Smart shuffle (songs like these join in)
  let shuffleMode = 0;
  async function cycleShuffle() {
    const rest = M.queue.slice(M.index + 1);
    if (shuffleMode === 2 || !rest.length) {
      shuffleMode = 0;
      B.toast("Shuffle off");
    } else if (shuffleMode === 0) {
      shuffleMode = 1;
      M.queue = M.queue.slice(0, M.index + 1).concat(spread(rest, M.current()));
      B.toast("Shuffle on");
    } else {
      shuffleMode = 2;
      const s = M.current();
      let extra = [];
      try {
        const have = new Set(M.queue.map((x) => x.Id));
        extra = ((await B.get(`/Items/${enc(s.Id)}/InstantMix?UserId=${B.uid()}&Limit=12&${SONG_FIELDS}`)).Items || []).filter((x) => x.Type === "Audio" && !have.has(x.Id));
      } catch (e) {}
      const left = M.queue.slice(M.index + 1), mixed = [];
      left.forEach((x, i) => { mixed.push(x); if (i % 3 === 2 && extra.length) mixed.push(Object.assign({}, extra.shift(), { _key: Math.random() })); });
      M.queue = M.queue.slice(0, M.index + 1).concat(mixed, extra.map((x) => Object.assign({}, x, { _key: Math.random() })));
      B.toast(mixed.length > left.length || extra.length ? "Smart shuffle: songs like these join in" : "Shuffling (no songs like these found yet)");
    }
    draw();
  }
  function showTab(t, byHand) {
    npTab = t;
    if (byHand) tabMoved = false;
    drawNpPanel(true);
  }
  let lastLyric = -2;
  // The panel's middle: only redrawn when the tab or the song changes (lyrics just move the lit line)
  function drawNpPanel(full) {
    if (!np) return;
    const s = M.current();
    if (!s) return;
    const noWords = !M.lyrics && M.lyricsChecked === s.Id;
    // Ben: never an empty space. A song with no words shows the songs; the next one with words goes back to them
    if (noWords && npTab === "lyrics" && !tabMoved && full !== "tab") { npTab = "upnext"; tabMoved = true; }
    else if (M.lyrics && tabMoved && npTab === "upnext") { npTab = "lyrics"; tabMoved = false; }
    np.classList.toggle("words", npTab === "lyrics" && !!M.lyrics);
    $(".np-tabs", np).innerHTML = TABS().map(([k, w]) => `<button class="np-tab ${k === npTab ? "on" : ""} ${k === "lyrics" && noWords ? "faded" : ""}" data-tab="${k}">${esc(w)}</button>`).join("");
    const body = $(".np-body", np);
    if (npTab === "lyrics") {
      if (full || body.dataset.tab !== "lyrics" || body.dataset.song !== s.Id) {
        body.dataset.tab = "lyrics"; body.dataset.song = s.Id;
        lastLyric = -2;
        body.innerHTML = M.lyrics
          ? `<div class="np-words">${M.lyrics.lines.map((l, k) => M.lyrics.timed ? `<button class="np-ly" data-jump="${(l.Start || 0) / B.TICKS}" data-k="${k}" title="Play from here">${esc(l.Text)}</button>` : `<p class="np-ly" data-k="${k}">${esc(l.Text)}</p>`).join("")}</div>`
          : noWords ? `<div class="np-note"><b>No words for this song yet</b><p class="dim">Glowfin looks for them every night, so they may turn up tomorrow.</p></div>` : `<p class="dim">Looking for the words…</p>`;
      }
      drawLyric();
    } else if (npTab === "upnext") {
      // Every song that plays, the one you hear in aqua; the list stays where you scrolled it until the song changes
      const from = Math.max(0, M.index - 60), some = M.queue.slice(from, M.index + 240);
      const key = some.map((x) => x._key || x.Id).join() + "|" + M.index;
      if (!full && body.dataset.tab === "upnext" && body.dataset.key === key) return;
      const moved = body.dataset.tab !== "upnext" || body.dataset.song !== s.Id;
      body.dataset.tab = "upnext"; body.dataset.song = s.Id; body.dataset.key = key;
      const was = body.scrollTop;
      body.innerHTML = some.map((x, k) => `<button class="np-q ${from + k === M.index ? "on" : ""}" data-playat="${from + k}"><span class="np-upcover" style="${artLayers(x, 80)}"></span><span class="np-qw"><b>${esc(x.Name)}</b><small>${esc(artistOf(x))}</small></span><i>${len(x.RunTimeTicks)}</i></button>`).join("")
        + (M.index === M.queue.length - 1 ? `<p class="dim">After this song, a mix like it starts by itself.</p>` : "")
        + `<button class="btn small" data-openq style="margin:10px 0">${I("list")} Move or take out songs</button>`;
      const on = $(".np-q.on", body);
      body.scrollTop = moved && on ? on.offsetTop - body.offsetTop : was;
    } else if (body.dataset.tab !== npTab || body.dataset.song !== s.Id) {
      body.dataset.tab = npTab; body.dataset.song = s.Id;
      if (npTab === "about") aboutInto(body); else similarInto(body);
    }
  }
  function drawLyric() {
    if (!np || npTab !== "lyrics" || !M.lyrics) return;
    const i = lyricIndex();
    if (i === lastLyric) return;
    lastLyric = i;
    const box = $(".np-words", np);
    if (!box) return;
    $$(".np-ly", box).forEach((p) => p.classList.toggle("on", +p.dataset.k === i));
    const on = $(`.np-ly[data-k="${i}"]`, box);
    // Keep the line being sung second from the top, unless you're picking a line yourself
    if (on && !box.matches(":hover") && !box.contains(document.activeElement)) {
      const prev = on.previousElementSibling || on;
      box.scrollTo({ top: prev.offsetTop - box.offsetTop, behavior: "smooth" });
    }
  }
  function drawNow(full, tick) {
    if (!np || !np.classList.contains("on")) return;
    const s = M.current();
    if (!s) return closeNow();
    if (!tick || full) {
      showArt($(".np-cover", np), [cover(s, 700), artistArt(s, 700)], (art) => {
        np.style.setProperty("--npart", art ? `url('${art}')` : "none");
        if (np.classList.contains("on")) B.coverLight(art || null);
      });
      if (full && $(".np-cover", np).style.backgroundImage) B.coverLight(cover(s, 700) || artistArt(s, 700) || null);
      const t = $(".np-t", np), from = $(".np-from", np), where = M.place && hrefOf(M.place);
      t.textContent = s.Name || "";
      t.classList.toggle("long", (s.Name || "").length > 26);
      $(".np-a", np).textContent = artistOf(s);
      $(".np-al", np).textContent = [s.Album, s.ProductionYear].filter(Boolean).join(" · ");
      from.hidden = !M.thenTitle || M.thenTitle === s.Album;
      from.textContent = `From ${M.thenTitle}`;
      if (where && where !== "#/music") from.href = where; else from.removeAttribute("href");
      const put = (a, ic, word, on) => { const b = $(`.np-round [data-a=${a}]`, np); $(".circle", b).innerHTML = ic; $("small", b).textContent = word; b.setAttribute("aria-label", word); if (on != null) b.classList.toggle("on", on); };
      const liked = M.liked.has(s.Id);
      put("toggle", audio.paused ? I("play") : I("pause"), audio.paused ? "Play" : "Pause");
      put("like", I("heart"), liked ? "Liked" : "Like", liked);
      put("dislike", icon(M.undo ? "undo" : "dislike"), M.undo ? "Undo" : "Dislike", !!M.undo);
      markModes(np);
      drawNpPanel(full);
    }
    const d = songLen();
    $(".np-now", np).textContent = B.hms(pos());
    $(".np-len", np).textContent = d ? B.hms(d) : "";
    drawWave($(".np-line", np), d ? pos() / d : 0);
    drawLyric();
  }
  // ---------- keys ----------
  document.addEventListener("keydown", (e) => {
    if (!M.current() || e.ctrlKey || e.metaKey || e.altKey) return;
    if (/^#\/(play|watch|playgame)\//.test(location.hash)) return;
    const t = e.target;
    if (t && (t.tagName === "INPUT" || t.tagName === "TEXTAREA" || t.isContentEditable)) return;
    const open = np && np.classList.contains("on");
    if (e.key === " " && (open || t === document.body)) { e.preventDefault(); M.toggle(); }
    else if (e.key === "l" || e.key === "L") { e.preventDefault(); M.like(); }
    else if (e.key === "d" || e.key === "D") { e.preventDefault(); M.dislike(); }
    else if (open && e.key === "ArrowLeft") { e.preventDefault(); if (e.shiftKey) seek(pos() - 10); else M.prev(); }
    else if (open && e.key === "ArrowRight") { e.preventDefault(); if (e.shiftKey) seek(pos() + 10); else M.next(); }
    else if (open && e.key === "Escape") { e.preventDefault(); closeNow(); }
  });

  // ---------- pieces for the music pages ----------
  const card = (it, href, sub) => {
    const art = cover(it, 360);
    B.items[it.Id] = it;
    return `<a class="mcard" href="${href}" data-id="${esc(it.Id)}" title="${esc(it.Name)}"><div class="im">${art ? `<img class="art" src="${art}" alt="" loading="lazy" decoding="async">` : `<div class="noart" style="--door:var(--music)"><span class="nt">${esc(it.Name)}</span></div>`}</div><div class="cap"><span class="nm">${esc(it.Name)}</span><small>${esc(sub || "")}</small></div></a>`;
  };
  const albumCard = (a) => card(a, `#/album/${a.Id}`, a.AlbumArtist || a.ProductionYear || "");
  const artistCard = (a) => card(a, `#/artist/${a.Id}`, "Artist").replace('class="mcard"', 'class="mcard round"');
  const playlistCard = (p) => (B.isCalm()
    ? `<a class="mcard" href="#/playlist/${p.Id}" data-id="${esc(p.Id)}" title="${esc(p.Name)}">${B.plCover(p.Name, { id: p.Id })}<div class="cap"><span class="nm">${esc(p.Name)}</span><small>${esc(p.ChildCount ? `${p.ChildCount} songs` : "Playlist")}</small></div></a>`
    : card(p, `#/playlist/${p.Id}`, p.ChildCount ? `${p.ChildCount} songs` : "Playlist"));
  // Mix and theme covers: up to four album covers in a square (one cover fills it, two or three repeat).
  // A mix with no covers yet (a holiday Ben is still filling) gets its own colour instead of a grey square.
  // Glowfin: night blues and violets only
  const MIX_TINTS = [["#3B2C6E", "#A55BE0"], ["#12305A", "#1FA8E6"], ["#0E3B47", "#2BB5C0"], ["#2A1F5C", "#6C6FE8"]];
  const mixTint = (key) => {
    let h = 0;
    for (const ch of String(key || "")) h = (h * 31 + ch.charCodeAt(0)) >>> 0;
    return MIX_TINTS[h % MIX_TINTS.length];
  };
  B.mixCovers = (list) => {
    const c = (list || []).filter(Boolean).slice(0, 4);
    if (c.length === 1 || !c.length) return c;
    while (c.length < 4) c.push(c[c.length - 2] || c[0]);
    return c;
  };
  // Calm U1 (Ben 2026-12-02 note): playlists and mixes get their own calm cover: one deep colour fixed per playlist,
  // a soft circle, a line icon for the kind and the white name (albums keep their real covers)
  const CALM_PL = ["#1D2B4F", "#173B3F", "#3A1F3D", "#3D2A1A", "#1F3524", "#2B2550", "#402028", "#243440"];
  // V32 (Ben 2026-12-15): a name with a long word ("ListenBrainz", "Something") is written a little smaller on its
  // tile, so the word fits instead of being cut in the middle
  const longWord = (name) => (String(name || "").split(/\s+/).some((w) => w.length >= 10) ? ' class="lw"' : "");
  B.calmPlCover = (name, icon) => {
    let h = 0;
    for (const ch of String(name || "").toLowerCase()) h = (h * 31 + ch.charCodeAt(0)) >>> 0;
    return `<div class="im calmpl" style="--pl:${CALM_PL[h % CALM_PL.length]}">${I(icon)}<b${longWord(name)}>${esc(name)}</b></div>`;
  };
  // Playlist covers (Ben 2026-12-14): every playlist gets its own drawn cover, picked from words in its name (Rock is
  // a lightning bolt, LoFi a cassette); a name with no match gets its first letter over waves. Made-for-you mixes get
  // a night-blue set of their own (the Daily mix numbers are the Top 10 row numbers). The drawings are flat shapes in
  // web/playlist-covers.json, the same file the app carries, so nothing is downloaded per cover and nothing blurs.
  // Change cover (on a playlist's page) saves a drawing and colour on Tower, so every screen shows the same one.
  let PC = null, PCP = {}, pcN = 0;
  B.plCoversReady = async () => {
    if (!PC) {
      PC = await fetch("web/playlist-covers.json").then((r) => (r.ok ? r.json() : null)).catch(() => null);
      if (PC && !(PC.yours && PC.made && PC.shade)) PC = null;
    }
    const picks = await B.cached("pl-cover-picks-" + B.me.id, 300000, () => B.call("GET", "api/music/covers").then((j) => (j && j.covers) || null).catch(() => null));
    if (picks) PCP = picks;
  };
  const pcHas = (name, w) => new RegExp("(^|[^a-z0-9])" + w.replace(/[.*+?^${}()|[\]\\]/g, "\\$&") + "([^a-z0-9]|$)").test(name);
  const pcYours = (name) => { const n = String(name || "").toLowerCase(); return PC.yours.find((c) => c.words.some((w) => pcHas(n, w))); };
  const pcMade = (m) => PC.made.find((c) => c.mix.some((k) => !k || m.key === k || String(m.key).startsWith(k + "-")) && (!c.has || String(m.name).toLowerCase().includes(c.has)));
  const pcSvg = (bg, art) => { pcN += 1; return `<svg viewBox="0 0 100 100" preserveAspectRatio="xMidYMid slice" aria-hidden="true"><rect width="100" height="100" fill="${bg}"/>${(art + PC.shade).replace(/ID_/g, `pc${pcN}_`)}</svg>`; };
  const pcWave = (name) => {
    const low = String(name || "").toLowerCase();
    let h = 0;
    for (let i = 0; i < low.length; i += 1) h = (h * 31 + low.charCodeAt(i)) >>> 0;
    // A decade shows itself (2010s and 2020s both showed a 2)
    const letter = (/\b(?:19|20)(\d0)s\b/.exec(name) || [])[1] || (String(name || "").match(/[\p{L}\p{N}]/u) || ["#"])[0].toUpperCase();
    return [PC.waveColours[h % PC.waveColours.length], `<text x="88" y="44" text-anchor="end" font-weight="700" font-size="54" fill="#fff" fill-opacity=".92">${esc(letter)}</text>${PC.waves}`];
  };
  // o.kind: "liked", "mix" (o.mix = the mix) or a playlist (o.id = its id, for a cover picked by hand)
  B.plCover = (name, o = {}) => {
    if (!PC) return B.calmPlCover(name, o.kind === "liked" ? "heart" : o.kind === "mix" ? "note" : "list");
    const pick = (o.id && PCP[o.id]) || {};
    const made = o.kind === "mix" && o.mix && !o.mix.group ? pcMade(o.mix) : null;
    const c = made || (o.kind === "liked" ? PC.yours.find((x) => x.key === "liked") : (pick.art && PC.yours.find((x) => x.key === pick.art)) || (pick.art === "wave" ? null : pcYours(name)));
    let [bg, art] = c ? [c.bg, c.art] : pcWave(name);
    if (c && c.number) {
      // The Top 10 row number: tall hollow Anton with a thin grey-white outline, fully inside the cover
      const n = parseInt((String(name).match(/(\d+)\s*$/) || [])[1], 10) || 1;
      art = `<circle cx="78" cy="22" r="42" fill="${PC.dailyTints[(n - 1) % PC.dailyTints.length]}" fill-opacity=".3"/><text x="70" y="71" text-anchor="middle" font-family="'Glowfin Anton', Impact, sans-serif" font-size="74" fill="none" stroke="#D8DADD" stroke-width="1.4" stroke-linejoin="round">${n}</text>`;
    }
    if (c && c.artist && o.mix && (o.mix.artist || /^thisis-/.test(o.mix.key))) {
      const a = c.artist, id = o.mix.artist || o.mix.key.slice(7);
      art += `<clipPath id="ID_a"><circle cx="${a.cx}" cy="${a.cy}" r="${a.r}"/></clipPath><image href="${esc(B.img(id, "Primary", { h: 240 }))}" x="${a.cx - a.r}" y="${a.cy - a.r}" width="${a.r * 2}" height="${a.r * 2}" preserveAspectRatio="xMidYMid slice" clip-path="url(#ID_a)"/>`;
    }
    if (pick.bg && !made && o.kind !== "liked") bg = pick.bg;
    return `<div class="im plc">${pcSvg(bg, art)}<b${longWord(name)}>${esc(name)}</b></div>`;
  };
  // Change cover: a side panel with every drawing and eight colours; each pick is saved on Tower at once
  B.plChangeCover = (pl, onChange) => {
    if (!PC) return B.toast("Covers aren't ready yet. Try again in a moment.");
    const body = () => {
      const cur = PCP[pl.Id] || {};
      const auto = pcYours(pl.Name);
      const lit = cur.art || (auto ? auto.key : "wave");
      const tile = (key, label, bg, art) => `<button class="plc-opt ${lit === key ? "on" : ""}" data-art="${key}" title="${esc(label)}">${pcSvg(cur.bg || bg, art)}</button>`;
      const w = pcWave(pl.Name);
      return `<h3>Change cover</h3><p class="dim">Drawing</p><div class="plc-grid">${PC.yours.filter((c) => c.key !== "liked").map((c) => tile(c.key, c.name, c.bg, c.art)).join("")}${tile("wave", "First letter and waves", w[0], w[1])}</div>
        <p class="dim">Colour</p><div class="plc-cols">${PC.colours.map((col) => `<button class="plc-col ${String(cur.bg || "").toLowerCase() === col.toLowerCase() ? "on" : ""}" data-bg="${col}" style="background:${col}" title="Use this colour"></button>`).join("")}</div>
        <div class="acts"><button class="btn white" data-close>Done</button><button class="btn" data-auto>Back to automatic</button></div>`;
    };
    const side = B.side(`<div class="plc-panel">${body()}</div>`);
    const box = $(".plc-panel", side);
    box.addEventListener("click", async (e) => {
      const b = e.target.closest("[data-art], [data-bg], [data-auto]");
      if (!b) return;
      const cur = PCP[pl.Id] || {};
      const next = b.dataset.auto != null ? { art: "", bg: "" } : { art: b.dataset.art || cur.art || "", bg: b.dataset.bg || cur.bg || "" };
      try {
        const r = await B.call("POST", "api/music/covers", { id: pl.Id, art: next.art, bg: next.bg });
        PCP = (r && r.covers) || PCP;
        delete B.cache["pl-cover-picks-" + B.me.id];
      } catch (err) { return B.toast(B.say(err)); }
      const at = b.dataset.art ? `[data-art="${b.dataset.art}"]` : b.dataset.bg ? `[data-bg="${b.dataset.bg}"]` : "[data-auto]";
      box.innerHTML = body();
      const again = $(at, box); if (again) again.focus();
      if (onChange) onChange();
    });
  };
  const mixCard = (m) => {
    if (B.isCalm()) return `<a class="mcard mix" href="#/mix/${enc(m.key)}"${m.catalogue ? ' data-previews="1"' : ""}>${B.plCover(m.name, { kind: "mix", mix: m })}<div class="cap"><span class="nm">${esc(m.name)}</span><small>${esc(m.line || "")}</small></div></a>`;
    const covers = B.mixCovers(m.covers);
    const [a, b] = mixTint(m.key);
    const art = covers.length === 1
      ? `<span class="one" style="background-image:url('${B.img(covers[0], "Primary", { h: 360 })}')"></span>`
      : covers.map((c) => `<span style="background-image:url('${B.img(c, "Primary", { h: 200 })}')"></span>`).join("");
    const look = covers.length ? "" : ` empty" style="background:linear-gradient(135deg, ${a}, ${b})`;
    return `<a class="mcard mix" href="#/mix/${enc(m.key)}"${m.catalogue ? ' data-previews="1"' : ""}><div class="im collage${look}">${covers.length ? art : `<i>${esc(m.name)}</i>`}<b>${esc(m.name)}</b></div><div class="cap"><span class="nm">${esc(m.name)}</span><small>${esc(m.line || "")}</small></div></a>`;
  };
  const likedCard = (n) => `<a class="mcard" href="#/liked">${B.isCalm() ? B.plCover("Liked songs", { kind: "liked" }) : `<div class="im liked">${I("heart")}</div>`}<div class="cap"><span class="nm">Liked songs</span><small>${n ? `${n} song${n === 1 ? "" : "s"}` : "No songs yet"}</small></div></a>`;
  B.musicMixes = () => B.cached("music-mixes-" + B.me.id + new Date().toDateString(), 3600000, async () => ((await B.call("GET", "api/music/mixes")) || {}).mixes || []);
  // Themed playlists (Ben 2026-11-16): holidays in season, decades, genres, moods, throwbacks
  B.musicThemes = () => B.cached("music-themes-" + B.me.id + new Date().toDateString(), 3600000, async () => (await B.call("GET", "api/music/themes")) || { themes: [] });
  const libs = () => B.cached("music-libs", 600000, async () => (await B.views()).filter((l) => l.CollectionType === "music"));
  const songRow = (s, i, opts) => {
    opts = opts || {};
    const now = M.current() && M.current().Id === s.Id;
    const fav = (s.UserData || {}).IsFavorite || M.liked.has(s.Id);
    const dis = isDisliked(s.Id);
    return `<div class="srow ${now ? "now" : ""} ${dis ? "dis" : ""}" data-i="${i}" data-sid="${esc(s.Id)}">
      <span class="sn">${now ? '<span class="bars"><i></i><i></i><i></i><i></i></span>' : opts.cover ? (cover(s, 80) ? `<img class="sc" src="${cover(s, 80)}" alt="" loading="lazy" decoding="async"${artistArt(s, 80) ? ` data-alt="${esc(artistArt(s, 80))}" onerror="this.onerror=null;this.src=this.dataset.alt"` : ""}>` : `<span class="sc"></span>`) : esc(opts.number != null ? opts.number : i + 1)}</span>
      <span class="st"><b>${esc(s.Name)}</b>${opts.artist ? `<small>${esc(artistOf(s))}</small>` : ""}</span>
      <span class="sdis">${icon("dislike")}Disliked</span>
      <button class="sh ${fav ? "on" : ""}" data-heart="${esc(s.Id)}" title="Like">${I("heart")}</button>
      <button class="sd" data-dis="${esc(s.Id)}" title="${dis ? "Remove dislike" : "Dislike"}">${icon("dislike")}</button>
      <span class="sl">${len(s.RunTimeTicks)}</span>
      <button class="sm" data-more="${i}" title="More">${I("more")}</button>
    </div>`;
  };
  const songMenu = (anchor, s, extra) => {
    // Easier to use 12 (Ben 2026-12-26): the everyday lines first, the rest behind More
    const more = [];
    const opts = [{ label: "Play next", value: "next" }, { label: "Add to Up next", value: "add" }, { label: "Add to a playlist", value: "pl" }, { label: M.liked.has(s.Id) || (s.UserData || {}).IsFavorite ? "Unlike" : "Like", value: "like" }];
    // Dislikes (Ben 2026-12-02)
    if (!B.me.kids) {
      more.push({ label: isDisliked(s.Id) ? "Remove dislike" : "Dislike song", value: "dislike" });
      const who = s.AlbumArtist || (s.Artists || [])[0];
      if (who) more.push({ label: ((me || {}).noartists || []).some((n) => n.toLowerCase() === who.toLowerCase()) ? `Play ${who} in my mixes again` : "Don't play this artist", value: "noartist" });
    }
    opts.push({ label: "Start a radio", value: "radio" });
    if (!B.me.kids) more.push({ label: "Start a discovery radio", value: "dradio" });
    if (s.AlbumArtists && s.AlbumArtists[0]) opts.push({ label: "Go to artist", value: "artist" });
    if (s.AlbumId) more.push({ label: "Go to album", value: "album" });
    (extra || []).forEach((o) => (o.value === "similar" ? more : opts).push(o));
    // Ben only: a bad copy (wrong song, cut off, bad sound) is deleted on Tower and a new copy is found
    if (B.me.admin) more.push({ label: "Delete and find again", value: "redo" });
    // Admins only: a song you just don't want is deleted from Tower, Jellyfin and Lidarr for good
    if (B.me.admin) more.push({ label: "Delete song", value: "delete" });
    if (more.length) opts.push({ label: "More", value: "more" });
    const act = async (v) => {
      if (v === "more") B.dropdown(anchor, more, null, act);
      else if (v === "next") M.playNext(s);
      else if (v === "add") M.addToUpNext(s);
      else if (v === "like") M.like(s.Id, !(M.liked.has(s.Id) || (s.UserData || {}).IsFavorite)).then(() => { s.UserData = Object.assign(s.UserData || {}, { IsFavorite: M.liked.has(s.Id) }); });
      else if (v === "dislike") { const on = !isDisliked(s.Id); setDisliked(s, on); B.toast(on ? "Disliked. It won't play in your mixes or shuffles." : "Dislike taken back"); }
      else if (v === "noartist") {
        const who = s.AlbumArtist || (s.Artists || [])[0];
        const on = !((me || {}).noartists || []).some((n) => n.toLowerCase() === who.toLowerCase());
        const mine = me || (me = { recents: [], searches: [], pins: [] });
        mine.noartists = (mine.noartists || []).filter((n) => n.toLowerCase() !== who.toLowerCase()).concat(on ? [who] : []);
        meSave("api/music/me/noartist", { name: who, on });
        B.toast(on ? `${who} won't play in your mixes` : `${who} can play in your mixes again`);
      }
      else if (v === "artist") B.go(`#/artist/${s.AlbumArtists[0].Id}`);
      else if (v === "album") B.go(`#/album/${s.AlbumId}`);
      else if (v === "pl") addToPlaylist(anchor, [s]);
      else if (v === "redo") redoSong(s);
      else if (v === "delete") deleteSong(s);
      else if (v === "radio") startRadio(s);
      else if (v === "dradio") startDiscoveryRadio(s);
      else (extra || []).forEach((o) => { if (o.value === v && o.run) o.run(); });
    };
    B.dropdown(anchor, opts, null, act);
  };
  // Ben 2026-11-16: this song, then songs like it from your music
  const startRadio = async (s) => {
    try {
      const j = await B.get(`/Items/${enc(s.Id)}/InstantMix?UserId=${B.uid()}&Limit=50&${SONG_FIELDS}`);
      const list = [s].concat(((j && j.Items) || []).filter((x) => x.Id !== s.Id && x.Type === "Audio" && !isDisliked(x.Id)));
      M.playList(list, 0, false, `${s.Name} radio`, null, true); M.sourceId = null; openNow();
    } catch (e) { B.toast("Couldn't start a radio from that song. Try again in a minute."); }
  };
  // Discovery radio (new music picks A2, Ben 2026-12-09): songs like this from your music, with whole new songs from
  // Trying this week mixed in (about 1 in 3). A normal radio when Tower has none to mix in yet.
  const startDiscoveryRadio = async (s) => {
    try {
      const j = await B.call("GET", `api/music/trying/radio?id=${enc(s.Id)}`);
      const ids = (j && j.songs) || [];
      if (ids.length < 2) { B.toast("No new songs to try yet, so this is a normal radio for now."); return startRadio(s); }
      const got = await items(`Ids=${enc(ids.join(","))}&${SONG_FIELDS}`);
      const byId = {}; got.forEach((x) => { byId[x.Id] = x; });
      const list = ids.map((id) => byId[id]).filter((x) => x && !isDisliked(x.Id));
      M.playList(list, 0, false, `${s.Name} discovery radio`, null, true); M.sourceId = null; openNow();
    } catch (e) { startRadio(s); }
  };
  // New music, one song at a time (Keep or pass, Ben's pick A3; Music from scratch, Ben 2026-12-27). Whole songs to try
  // play from the chorus: Keep it puts the song in Music for good, Not for me deletes it. Songs Glowfin doesn't have
  // play 30 seconds: Get it asks for the song. Nothing you say no to is suggested again. Arrow keys and swipes work too.
  // o: list (id, title, artist, cover; whole songs also song + chorus), where, at, all = its page, done
  const oneAtATime = (o) => {
    const list = o.list, kept = M.queue.length && !audio.paused;
    let at = o.at || 0, busy = false, said = "";
    const box = document.createElement("div");
    box.className = "oneup";
    document.body.appendChild(box);
    const now = () => list[at];
    const hear = () => {
      const t = now(); if (!t) return;
      if (!t.song) return B.previewToggle(t.id, null, true);
      B.previewStop();
      M.playList([t.song], 0, false, "New music", null, true);
      if (t.chorus) setTimeout(() => { if (now() === t) M.seek(t.chorus); }, 700);
    };
    const quiet = () => { B.previewStop(); if (M.thenTitle === "New music") M.stop(); };
    const close = () => { document.removeEventListener("keydown", key, true); window.removeEventListener("hashchange", close); quiet(); box.remove(); if (o.done) o.done(); };
    const step = (n) => { const to = at + n; if (busy || to < 0 || to > list.length) return; at = to; said = ""; draw(); if (now()) hear(); else quiet(); };
    const draw = () => {
      const t = now();
      if (!t) {
        box.innerHTML = `<button class="circle oneup-x" data-k="close" title="Close (Esc)" aria-label="Close">${I("x")}</button><div class="oneup-end"><h1>${list.length ? "That's all of them." : "Nothing here right now."}</h1><p class="dim">${esc(said || "New ones come in every week.")}</p><button class="btn" data-k="close">Done</button></div>`;
        return;
      }
      const yes = t.song ? "Keep it" : t.asked ? t.asked : "Get it";
      box.innerHTML = `<button class="circle oneup-x" data-k="close" title="Close (Esc)" aria-label="Close">${I("x")}</button>
        <div class="oneup-in"><img class="oneup-c" src="${esc(t.big || t.cover || "")}" alt="" draggable="false">
        <div class="oneup-w"><p class="dim">${at + 1} of ${list.length} ${esc(o.where)}</p><h1>${esc(t.title)}</h1><b>${esc(t.artist)}</b><p>${t.song ? (t.chorus ? "Playing from the chorus" : "The whole song is playing") : "Playing 30 seconds"}</p>
        <div class="oneup-b"><button class="btn" data-k="yes" ${t.asked ? "disabled" : ""}>${I(t.song ? "heart" : "plus")} ${esc(yes)}</button><button class="btn" data-k="no">${icon("dislike")} Not for me</button><button class="btn" data-k="start">${I("play")} ${t.song ? "From the start" : "Hear it again"}</button><button class="btn" data-k="skip">${I("next")} Skip</button></div>
        <p class="dim oneup-said">${esc(said || (t.song ? "Songs you don't keep leave when the week is over." : B.me.admin ? "" : "Ben says yes before it downloads."))}</p>
        ${o.all ? `<a class="oneup-all" href="${o.all}">See them all as a list</a>` : ""}</div></div>`;
      const pic = $(".oneup-c", box);
      B.coverLight(t.big || t.cover || null);
      let x0 = null, dx = 0;
      pic.addEventListener("pointerdown", (e) => { x0 = e.clientX; dx = 0; pic.setPointerCapture(e.pointerId); });
      pic.addEventListener("pointermove", (e) => { if (x0 === null) return; dx = e.clientX - x0; pic.style.transform = `translateX(${dx}px) rotate(${dx / 40}deg)`; });
      pic.addEventListener("pointerup", () => { if (x0 === null) return; x0 = null; pic.style.transform = ""; if (dx > 120) decide(true); else if (dx < -120) decide(false); });
    };
    const decide = async (yes) => {
      const t = now(); if (!t || busy || (yes && t.asked)) return;
      busy = true;
      try {
        let words = "";
        if (t.song) {
          const got = await B.call("POST", `api/music/trying/${yes ? "keep" : "pass"}`, { id: t.id });
          words = (got && got.words) || (yes ? "Kept" : "Gone");
          Object.keys(B.cache).filter((k) => k.startsWith("music-mixes-")).forEach((k) => delete B.cache[k]);
        } else if (yes) {
          const got = await B.call("POST", "api/music/request", { kind: "song", id: +t.id });
          words = t.asked = (got && got.words) || "Asked for";
        } else {
          meSave("api/music/me/notforme", { artist: t.artist || "", title: t.title || "", on: true });
          words = "It won't be suggested again";
        }
        t.gone = !yes || !!t.song;
        said = `${t.title}: ${words}`;
        at++;
      } catch (e) { said = B.say(e) || "Couldn't reach Tower. Try again in a minute."; }
      busy = false;
      draw();
      if (now() && now() !== t) hear(); else if (!now()) quiet();
    };
    const key = (e) => {
      const go = { Escape: close, ArrowLeft: () => decide(false), ArrowRight: () => decide(true), ArrowDown: () => step(1), ArrowUp: () => step(-1) }[e.key];
      if (!go) return;
      e.preventDefault(); e.stopPropagation();
      go();
    };
    document.addEventListener("keydown", key, true);
    window.addEventListener("hashchange", close);
    box.addEventListener("click", (e) => {
      const b = e.target.closest("[data-k]"); if (!b) return;
      const k = b.dataset.k;
      if (k === "close") close();
      else if (k === "yes" || k === "no") decide(k === "yes");
      else if (k === "skip") step(1);
      else if (now() && now().song) M.seek(0);
      else { B.previewStop(); hear(); }
    });
    if (kept) audio.pause();
    draw(); if (now()) hear();
  };
  // The week's whole songs to try, each with the song itself
  const wholeSongs = async () => {
    const got = await B.call("GET", "api/music/trying").catch(() => null), list = (got && got.songs) || [];
    const found = list.length ? await items(`Ids=${enc(list.map((x) => x.id).join(","))}&${SONG_FIELDS}`) : [], byId = {};
    found.forEach((x) => { byId[x.Id] = x; });
    return list.filter((x) => byId[x.id]).map((x) => Object.assign({}, x, { song: byId[x.id], big: x.cover || B.img(byId[x.id].AlbumId || x.id, "Primary", { h: 600 }) }));
  };
  // A list of songs Glowfin doesn't have (songs you're missing, Discover weekly, the charts)
  const missingSongs = async (key) => {
    const [got, mine] = await Promise.all([B.call("GET", `api/music/theme?key=${enc(key)}`).catch(() => null), B.musicMe()]);
    const no = new Set((mine.notforme || []).map((x) => songKey(x.artist) + "|" + songKey(x.title)));
    return ((got && got.songs) || []).filter((x) => !x.have && !x.asked && x.id && !no.has(songKey(x.artist) + "|" + songKey(x.title))).map((x) => Object.assign({}, x, { big: B.bigCover(x.cover) }));
  };
  const redoSong = async (s) => {
    const yes = await B.ask("Delete and find again?", `This deletes "${s.Name}" from Tower and finds a new copy. The bad copy won't be picked again. It shows up again in a few minutes (Requests > Music shows how it's going).`, "Delete", "Cancel");
    if (!yes) return;
    try {
      const r = await B.call("POST", "api/music/redo", { id: s.Id });
      B.toast((r && r.words) || "Deleted. Tower is finding a new copy.");
    } catch (e) { B.toast(B.say(e)); }
  };
  const deleteSong = async (s) => {
    const yes = await B.ask("Delete this song?", `This deletes "${s.Name}" from Tower for everyone and tells Lidarr not to get it again. It can't be undone (you can still ask for it again later).`, "Delete", "Cancel");
    if (!yes) return;
    try {
      const r = await B.call("POST", "api/music/delete", { id: s.Id });
      B.toast((r && r.words) || "Deleted. It won't be downloaded again.");
      document.querySelectorAll(".srow").forEach((row) => { if (row.querySelector(`[data-heart="${s.Id}"]`)) row.remove(); });
      if (M.current() && M.current().Id === s.Id && M.next) M.next();
    } catch (e) { B.toast(B.say(e)); }
  };
  const addToPlaylist = async (anchor, songs) => {
    try {
      const pls = await items(`IncludeItemTypes=Playlist&MediaTypes=Audio&SortBy=SortName`);
      const own = [];
      for (const p of pls) own.push({ label: p.Name, value: p.Id });
      own.push({ label: "New playlist…", value: "new" });
      B.dropdown(anchor, own, null, async (id) => {
        const ids = songs.map((s) => s.Id).join(",");
        if (id === "new") {
          const name = await B.askText("New playlist", "What should it be called?", "");
          if (!name) return;
          await B.jf("POST", `/Playlists`, { Name: name, Ids: songs.map((s) => s.Id), UserId: B.me.id, MediaType: "Audio" });
          return B.toast(`Made ${name}`);
        }
        await B.jf("POST", `/Playlists/${enc(id)}/Items?Ids=${enc(ids)}&UserId=${B.uid()}`);
        B.toast("Added to the playlist");
      });
    } catch (e) { B.toast(B.say(e)); }
  };
  // ---------- Music redesign 3: songs Benflix doesn't have yet (greyed, with a 30-second preview and Ask) ----------
  const songKey = (t) => String(t || "").toLowerCase().replace(/\s*[([].*?[)\]]/g, "").replace(/\s+-\s+.*(remaster|version|edit|mix|live|mono|stereo).*$/, "").replace(/[^\p{L}\p{N}]/gu, "");
  const secs = (n) => (n ? `${Math.floor(n / 60)}:${String(n % 60).padStart(2, "0")}` : "");
  const ghostRow = (c, n, withCover) => `<div class="srow ghost" data-ghost="${esc(String(c.id))}">
      <span class="sn">${withCover ? (c.cover ? `<img class="sc" src="${esc(c.cover)}" alt="" loading="lazy" decoding="async">` : `<span class="sc"></span>`) : esc(n != null ? n : "")}</span>
      <span class="st"><b>${esc(c.title)}</b><small>${withCover ? esc(c.artist) + " · " : ""}Not on Glowfin</small></span>
      ${B.previewBtn(c.id)}<span class="sl">${secs(c.seconds)}</span>
      <button class="btn small mask ${c.asked ? "done" : ""}" data-askghost="${esc(String(c.id))}" ${c.asked ? "disabled" : ""}>${esc(c.asked || "Ask")}</button></div>`;
  const wireGhosts = (root, onAsked) => root.addEventListener("click", async (e) => {
    const b = e.target.closest("[data-askghost]");
    if (!b) {
      // Pressing a greyed song plays its 30-second preview
      const g = e.target.closest(".ghost");
      if (g && !e.target.closest("[data-pv]")) { const pv = g.querySelector("[data-pv]"); if (pv) pv.click(); }
      return;
    }
    e.stopPropagation();
    if (b.disabled) return;
    b.disabled = true; b.textContent = "Asking...";
    try {
      const r = await B.call("POST", "api/music/request", { kind: "song", id: +b.dataset.askghost });
      B.previewStop();
      b.textContent = (r && r.words) || "Asked ✓"; b.classList.add("done");
      if (onAsked) onAsked(+b.dataset.askghost, r);
    } catch (err) {
      b.disabled = false; b.textContent = "Ask";
      B.toast((err && err.message) || "Couldn't ask for that song. Try again in a minute.");
    }
  });
  // A little of the cover's own colour at the top of the page (Ben 2026-11-16: page tops only)
  const tintTop = (url, el) => {
    if (!url || !el) return;
    const img = new Image();
    img.crossOrigin = "anonymous";
    img.onload = () => {
      try {
        const c = document.createElement("canvas"); c.width = c.height = 12;
        const x = c.getContext("2d"); x.drawImage(img, 0, 0, 12, 12);
        const d = x.getImageData(0, 0, 12, 12).data;
        let r = 0, g = 0, b = 0, n = 0;
        for (let i = 0; i < d.length; i += 4) { const v = Math.max(d[i], d[i + 1], d[i + 2]); if (v < 25 || v > 245) continue; r += d[i]; g += d[i + 1]; b += d[i + 2]; n++; }
        if (!n) return;
        r /= n; g /= n; b /= n;
        const k = Math.min(1, 140 / Math.max(r, g, b));
        el.style.backgroundImage = `linear-gradient(rgba(${Math.round(r * k)},${Math.round(g * k)},${Math.round(b * k)},.55), transparent 460px)`;
      } catch (e) { /* a picture from another site can't be read: no colour */ }
    };
    img.src = B.readable(url);
  };
  const wireSongs = (root, songs, title, sourceId, extra, place) => {
    root.addEventListener("click", (e) => {
      const h = e.target.closest("[data-heart]");
      if (h) { e.stopPropagation(); const s = songs.find((x) => x.Id === h.dataset.heart); const on = !h.classList.contains("on"); M.like(h.dataset.heart, on).then(() => { if (s) s.UserData = Object.assign(s.UserData || {}, { IsFavorite: on }); }); return; }
      const d = e.target.closest("[data-dis]");
      if (d) { e.stopPropagation(); const s = songs.find((x) => x.Id === d.dataset.dis); if (s) { const on = !isDisliked(s.Id); setDisliked(s, on); d.title = on ? "Remove dislike" : "Dislike"; B.toast(on ? "Disliked. It won't play in your mixes or shuffles." : "Dislike taken back"); } return; }
      const m = e.target.closest("[data-more]");
      if (m) { e.stopPropagation(); return songMenu(m, songs[+m.dataset.more], extra && extra(+m.dataset.more)); }
      const r = e.target.closest(".srow:not(.ghost)");
      if (r && r.dataset.i != null) { M.playList(songs, +r.dataset.i, false, title, place, true); M.sourceId = sourceId; refreshRows(root, songs); }
    });
    // Music redesign 3: on phones, swipe a song to the right to add it to the queue
    swipe(root, null, (e) => {
      const r = e.target.closest(".srow:not(.ghost)");
      if (r && r.dataset.i != null && songs[+r.dataset.i]) M.addToUpNext(songs[+r.dataset.i]);
    }, 80);
  };
  /** A sideways swipe on a touch screen (mostly sideways, at least [minX] pixels) */
  function swipe(el, onLeft, onRight, minX) {
    let x0 = null, y0 = 0;
    el.addEventListener("touchstart", (e) => { const t = e.touches[0]; x0 = t.clientX; y0 = t.clientY; }, { passive: true });
    el.addEventListener("touchend", (e) => {
      if (x0 == null) return;
      const t = e.changedTouches[0], dx = t.clientX - x0, dy = t.clientY - y0;
      x0 = null;
      if (Math.abs(dx) < minX || Math.abs(dx) < 2 * Math.abs(dy)) return;
      const f = dx < 0 ? onLeft : onRight;
      if (f) f(e);
    }, { passive: true });
  }
  const refreshRows = (root, songs) => setTimeout(() => $$(".srow", root).forEach((r) => r.classList.toggle("now", M.current() && songs[+r.dataset.i] && M.current().Id === songs[+r.dataset.i].Id)), 50);

  // ---------- Music redesign 3: your places (Recently played, pins, Recent searches) ----------
  // Kept per profile on Tower (api/music/me), so the TV, the phones and the browser show the same.
  let me = null, meAt = 0;
  const NO_ME = { recents: [], searches: [], pins: [] };
  B.musicMe = async (force) => {
    if (!force && me && Date.now() - meAt < 30000) return me;
    try { const j = await B.call("GET", "api/music/me"); if (j && j.recents) { me = j; meAt = Date.now(); } } catch (e) { /* older Tower: works from memory */ }
    return me || (me = { recents: [], searches: [], pins: [] });
  };
  // Dislikes need this profile's list before anything plays: fetch it once a profile is signed in
  const meWarm = setInterval(() => { if (me) return clearInterval(meWarm); if (B.me && !B.me.kids) { clearInterval(meWarm); B.musicMe().catch(() => {}); } }, 2000);
  const meSave = async (path, body) => {
    try { const j = await B.call("POST", path, body); if (j && j.recents) { me = j; meAt = Date.now(); } } catch (e) { if (e && e.message && /pin/i.test(e.message)) B.toast(B.say(e)); }
  };
  B.musicPlayed = (place) => {
    const mine = me || (me = { recents: [], searches: [], pins: [] });
    mine.recents = [Object.assign({}, place, { at: Date.now() / 1000 })].concat((mine.recents || []).filter((r) => !(r.kind === place.kind && r.id === place.id)));
    meSave("api/music/me/played", place);
  };
  const keyOf = (p) => `${p.kind}:${p.id}`;
  const PIN_MAX = 4;
  const togglePin = (place) => {
    if (place.kind === "liked") return B.toast("Liked songs is always pinned first");
    const mine = me || NO_ME;
    const on = !(mine.pins || []).some((x) => keyOf(x) === keyOf(place));
    if (on && (mine.pins || []).length >= PIN_MAX) return B.toast(`You can pin ${PIN_MAX}. Unpin one first.`);
    mine.pins = on ? (mine.pins || []).concat([place]) : (mine.pins || []).filter((x) => keyOf(x) !== keyOf(place));
    B.toast(on ? `Pinned ${place.name}` : `Unpinned ${place.name}`);
    meSave("api/music/me/pin", Object.assign({}, place, { on }));
  };
  // The albums, playlists and artists behind a list of places (by id), and today's mixes and themes by key
  const resolve = async (places, quick) => {
    const ids = [...new Set(places.filter((p) => ["album", "playlist", "artist"].includes(p.kind) && p.id).map((p) => p.id))].slice(0, 80);
    const [got, mixes, themes] = await Promise.all([
      ids.length ? items(`Ids=${enc(ids.join(","))}&Fields=ChildCount,DateCreated`).catch(() => []) : [],
      quick ? [] : B.musicMixes().catch(() => []),
      quick ? { themes: [] } : B.musicThemes().catch(() => ({ themes: [] })),
    ]);
    const byId = {}; got.forEach((x) => { byId[x.Id] = x; });
    const byKey = {}; mixes.concat(themes.themes || []).forEach((x) => { byKey[x.key] = x; });
    return { byId, byKey };
  };
  const hrefOf = (p) => ({ album: `#/album/${p.id}`, playlist: `#/playlist/${p.id}`, artist: `#/artist/${p.id}`, mix: `#/mix/${enc(p.id)}`, liked: "#/liked", songs: "#/songs" }[p.kind] || "#/music");
  // A card for a place you played (Keep listening): null when it's gone (an old mix, a deleted playlist)
  const placeCard = (p, r, liked) => {
    if (p.kind === "mix") return r.byKey[p.id] ? mixCard(r.byKey[p.id]) : null;
    if (p.kind === "liked") return likedCard(liked);
    if (p.kind === "songs") return `<a class="mcard" href="#/songs"><div class="im ask">${icon("note")}</div><div class="cap"><span class="nm">All songs</span><small>A to Z</small></div></a>`;
    const it = r.byId[p.id];
    if (!it) return null;
    return p.kind === "album" ? albumCard(it) : p.kind === "artist" ? artistCard(it) : playlistCard(it);
  };
  // A small square picture for a place (quick picks, Your library, the left side)
  const placeArt = (p, r) => {
    // Full check 5C: the drawn playlist covers here too, like on the Music page (these were old collages and plain notes)
    if (B.isCalm() && PC && ["liked", "mix", "playlist"].includes(p.kind)) {
      const m = p.kind === "mix" ? r.byKey[p.id] : null, it = p.kind === "playlist" ? r.byId[p.id] : null;
      const name = (m && m.name) || (it && it.Name) || p.name || "Liked songs";
      return `<span class="qa plq">${B.plCover(name, { kind: p.kind === "playlist" ? "" : p.kind, mix: m, id: p.id })}</span>`;
    }
    if (p.kind === "liked") return `<span class="qa liked">${I("heart")}</span>`;
    if (p.kind === "songs") return `<span class="qa">${icon("note")}</span>`;
    if (p.kind === "mix") {
      const m = r.byKey[p.id]; const c = m && B.mixCovers(m.covers)[0];
      return c ? `<span class="qa" style="background-image:url('${B.img(c, "Primary", { h: 120 })}')"></span>` : `<span class="qa mixq">${icon("note")}</span>`;
    }
    const it = r.byId[p.id]; const art = it && cover(it, 120);
    return `<span class="qa ${p.kind === "artist" ? "round" : ""}" ${art ? `style="background-image:url('${art}')"` : ""}></span>`;
  };
  const placeOfItem = (it) => ({ kind: it.Type === "MusicAlbum" ? "album" : it.Type === "MusicArtist" ? "artist" : "playlist", id: it.Id, name: it.Name });
  const placeOfMix = (m) => ({ kind: "mix", id: m.key, name: m.name });

  // (Glowfin M1: the Your library list on the left side is gone; Albums, Artists and Playlists are tabs now)

  // ---------- a click on a cover plays it (Ben 2026-12-27) ----------
  // Artists, and lists of songs Glowfin doesn't have, open their page. The menu (right-click, or hold on a touch screen)
  // has See the songs, Shuffle and Pin; Ctrl-click opens the page in a tab like any link.
  const placeOf = (a) => {
    const m = (a.getAttribute("href") || "").match(/^#\/(?:(album|playlist|mix)\/([^?]+)|liked$)/);
    if (!m || a.dataset.previews) return null;
    return { kind: m[1] || "liked", id: m[2] ? decodeURIComponent(m[2]) : "", name: ($(".nm", a) || {}).textContent || "" };
  };
  const mixOf = async (key) => [].concat(await B.musicMixes().catch(() => []), (await B.musicThemes().catch(() => ({}))).themes || []).find((x) => x.key === key);
  const songsOf = async (p) => {
    if (p.kind === "album") return items(`ParentId=${enc(p.id)}&IncludeItemTypes=Audio&SortBy=ParentIndexNumber,IndexNumber,SortName&${SONG_FIELDS}`);
    if (p.kind === "playlist") return ((await B.get(`/Playlists/${enc(p.id)}/Items?UserId=${B.uid()}&${SONG_FIELDS}`)).Items || []).filter((x) => x.Type === "Audio");
    if (p.kind === "liked") return items(`IncludeItemTypes=Audio&Filters=IsFavorite&SortBy=DateCreated&SortOrder=Descending&Limit=3000&${SONG_FIELDS}`);
    const mix = await mixOf(p.id), ids = (mix && mix.songs) || [], byId = {};
    (ids.length ? await items(`Ids=${enc(ids.join(","))}&${SONG_FIELDS}`) : []).forEach((x) => { byId[x.Id] = x; });
    return ids.map((x) => byId[x]).filter(Boolean);
  };
  let asked = 0;
  const playPlace = async (p, shuffle) => {
    const mine = ++asked;
    try {
      const songs = await songsOf(p);
      if (mine !== asked) return; // another cover was clicked meanwhile
      if (!songs.length) return B.toast(`${p.name} has no songs yet.`);
      B.previewStop();
      M.playList(songs, 0, !!shuffle, p.name, p);
      M.sourceId = p.kind === "album" || p.kind === "playlist" ? p.id : null;
      // (a computer keeps the page, with the song along the bottom)
      if (B.touchScreen()) openNow();
    } catch (e) { B.toast(B.say(e) || "Couldn't play that. Try again in a minute."); }
  };
  const wirePlays = (root) => {
    const menu = (a) => {
      const p = placeOf(a), it = { kind: "artist", id: (a.getAttribute("href").match(/^#\/artist\/([^?]+)/) || [])[1] };
      if (!p && !it.id) return false;
      const pin = p || Object.assign(it, { name: ($(".nm", a) || {}).textContent || "" });
      const on = ((me || NO_ME).pins || []).some((x) => keyOf(x) === keyOf(pin));
      const lines = (p ? [{ label: "Play", value: "play" }, { label: "Shuffle", value: "shuffle" }, { label: "See the songs", value: "see" }] : [{ label: "Open", value: "see" }])
        .concat(pin.kind === "liked" ? [] : [{ label: on ? "Unpin" : "Pin to the front of Yours", value: "pin" }]);
      B.dropdown(a, lines, null, (v) => {
        if (v === "see") B.go(a.getAttribute("href"));
        else if (v === "pin") togglePin(pin);
        else playPlace(p, v === "shuffle");
      });
      return true;
    };
    let held = 0, timer = 0;
    root.addEventListener("click", (e) => {
      const a = e.target.closest("a.mcard");
      if (!a) return;
      if (Date.now() - held < 700) { e.preventDefault(); e.stopPropagation(); return; }
      if (e.ctrlKey || e.metaKey || e.shiftKey || e.button) return;
      const p = placeOf(a);
      if (!p) return;
      e.preventDefault();
      playPlace(p);
    });
    root.addEventListener("contextmenu", (e) => {
      const a = e.target.closest("a.mcard");
      if (!a) return;
      clearTimeout(timer);
      if (Date.now() - held < 700) return e.preventDefault();
      if (menu(a)) { e.preventDefault(); if (B.touchScreen()) held = Date.now(); }
    });
    // (an iPhone sends no right-click for a finger held on a cover)
    root.addEventListener("touchstart", (e) => {
      const a = e.target.closest("a.mcard");
      clearTimeout(timer);
      if (a) timer = setTimeout(() => { if (menu(a)) held = Date.now(); }, 550);
    }, { passive: true });
    ["touchmove", "touchend", "touchcancel"].forEach((n) => root.addEventListener(n, () => { clearTimeout(timer); if (n === "touchend" && held && Date.now() - held < 5000) held = Date.now(); }, { passive: true }));
  };

  // ---------- Listen and New music: one page, each with its own rows ----------
  // The top works like Home's: why the cover you're on is there, its name, and its cover on the lines (a mix shows three
  // records from inside it). The page takes the cover's colours.
  const DAY = 86400000;
  const dayName = (d) => d.toLocaleDateString("en-US", { weekday: "long" });
  const daysAgo = (d) => Math.round((new Date().setHours(0, 0, 0, 0) - new Date(d).setHours(0, 0, 0, 0)) / DAY);
  const playedWords = (sec) => {
    const d = new Date(sec * 1000), n = daysAgo(d);
    return n <= 0 ? (Date.now() - d < 3600000 ? "You just played this." : "You played this earlier today.") : n === 1 ? "You played this yesterday."
      : n < 7 ? `You played this on ${dayName(d)}.` : n < 14 ? "You played this last week." : n < 60 ? `You played this ${Math.floor(n / 7)} weeks ago.` : "It's been a while since you played this.";
  };
  const cameWords = (when) => {
    const n = daysAgo(when);
    return n <= 0 ? "This came in today." : n === 1 ? "This came in yesterday." : n < 7 ? `This came in on ${dayName(new Date(when))}.` : n < 14 ? "This came in last week." : "One of the newest albums on Glowfin.";
  };
  const partOfDay = () => { const h = new Date().getHours(); return h >= 5 && h < 12 ? "morning" : h >= 12 && h < 17 ? "afternoon" : h >= 17 && h < 22 ? "evening" : "night"; };
  const count = (n) => (n ? `${n.toLocaleString("en-US")} song${n === 1 ? "" : "s"}` : "");
  // What the top says about a cover: why, name, facts, story, art (addresses; none = the card's own drawing)
  const sayMix = (m, at) => {
    const why = m.key === "daylist" ? `It's ${dayName(new Date())} ${partOfDay()}. Here's what you like about now.` : at ? playedWords(at) : /^daily-/.test(m.key) ? "Songs you love, with a few you forgot." : m.line ? m.line.replace(/\.$/, "") + "." : "Made from your music.";
    return { why, name: m.name, facts: count((m.songs || []).length), story: m.line && why.replace(/\.$/, "") !== m.line.replace(/\.$/, "") ? m.line : "", art: B.mixCovers(m.covers).slice(0, 3).map((c) => B.img(c, "Primary", { h: 500 })) };
  };
  const sayItem = (it, at, isNew) => {
    const album = it.Type === "MusicAlbum", mins = album ? Math.round((it.RunTimeTicks || 0) / B.TICKS / 60) : 0;
    return { why: at ? playedWords(at) : isNew && it.DateCreated ? cameWords(it.DateCreated) : album ? "A good one to start with." : "One of your playlists.", name: it.Name || "",
      facts: [album && it.AlbumArtist, album && it.ProductionYear, count(it.ChildCount), mins ? B.len(mins) : ""].filter(Boolean).join(" · "), story: "", art: album && cover(it, 600) ? [cover(it, 600)] : [] };
  };
  const stage = async (nav, keep, load) => {
    B.lightDoor("Music", MUSIC);
    B.wireTop();
    const home = $("#page .home"), top = $("#doorTop"), rows = $("#rows");
    home.classList.add("mlisten");
    let tops = {}, drawn = "", shown = "", timer = 0;
    const idOf = (c) => c && (c.dataset.new || c.getAttribute("href") || "");
    const show = (c) => {
      const id = idOf(c), x = tops[id];
      if (!x || shown === id) return;
      shown = id;
      $(".info", top).innerHTML = `<div class="dt-name"><div class="t why">${esc(x.why)}</div></div><div class="youname">${esc(x.name)}</div>${x.facts ? `<div class="meta"><span>${esc(x.facts)}</span></div>` : ""}<div class="ov">${esc(x.story || "")}</div>`;
      const art = $(".art", top), drawing = $(".im svg", c), own = $("img.art", c), pics = (x.art || []).length ? x.art : own ? [own.src] : [];
      art.classList.remove("on");
      art.classList.toggle("three", pics.length > 1);
      art.innerHTML = pics.length ? pics.map((u) => `<i style="background-image:url('${esc(u)}')"></i>`).join("") : drawing ? drawing.outerHTML : "";
      requestAnimationFrame(() => art.classList.add("on"));
      if (pics.length) B.coverLight(pics[0]);
      else if (drawing) {
        const copy = drawing.cloneNode(true);
        copy.setAttribute("width", 96); copy.setAttribute("height", 96);
        B.coverLight("data:image/svg+xml," + encodeURIComponent(new XMLSerializer().serializeToString(copy)));
      } else B.coverLight(null);
    };
    const pointAt = (e) => {
      const c = e.target.closest("#rows .mcard");
      clearTimeout(timer);
      if (c) timer = setTimeout(() => show(c), 350);
    };
    B.page().addEventListener("mouseover", pointAt);
    B.page().addEventListener("focusin", pointAt);
    B.onLeave(() => { clearTimeout(timer); B.page().removeEventListener("mouseover", pointAt); B.page().removeEventListener("focusin", pointAt); });
    B.lockTop(top, rows);
    wirePlays(rows);
    const rowName = (x) => { const h = $("h3", x); return h && h.firstChild ? h.firstChild.textContent : ""; };
    const draw = (page) => {
      if (page.html === drawn || !rows.isConnected) return;
      const first = !drawn, act = document.activeElement, lit = act && act.closest && act.closest("#rows .mcard"), was = idOf(lit), at = {}, down = rows.scrollTop;
      // Rows scrolled sideways stay where they were
      $$(".rowx", rows).forEach((x) => { const st = $(".strip", x); if (st && st.scrollLeft) at[rowName(x)] = st.scrollLeft; });
      tops = page.tops; drawn = page.html;
      rows.innerHTML = page.html;
      rows.scrollTop = down;
      $$(".rowx", rows).forEach((x) => { const st = $(".strip", x); if (st && at[rowName(x)]) st.scrollLeft = at[rowName(x)]; });
      const back = was && $$(".mcard", rows).find((c) => idOf(c) === was);
      if (first || lit) B.startOn(back || $(".mcard", rows));
      const still = shown && $$(".mcard", rows).find((c) => idOf(c) === shown);
      shown = "";
      show(back || still || $(".mcard", rows));
    };
    // Speed batch 13 (13A): the page as it was last time is drawn at once and swapped when the fresh one differs
    const keepKey = `glowfin.${keep}.${B.me.id}`;
    const save = (page) => { try { localStorage.setItem(keepKey, page ? JSON.stringify(Object.assign({ at: Date.now() }, page)) : "null"); } catch (e) { /* full or private window: asked again next time */ } };
    try { const was = JSON.parse(localStorage.getItem(keepKey) || "null"); if (was && was.html && was.tops && Date.now() - was.at < 14 * DAY) draw(was); } catch (e) { /* private window */ }
    // (after the page is there: its shapes or last time's covers show while Tower's drawings are on their way)
    await B.plCoversReady();
    if (!B.alive(nav)) return;
    await load({ rows, draw, save, first: () => !drawn, empty: (html) => { top.hidden = true; $(".hlines", home)?.remove(); rows.innerHTML = html; } });
  };

  // Listen: Start here (the mix for this time of day, then what you played lately), Made for you, For right now, In
  // season, Decades and styles, New on Glowfin
  const NOT_IN_MIXES = ["daylist", "discover-weekly", "release-radar", "trying"];
  B.route(/^\/music$/, async (m, nav) => {
    if (B.me.kids) return B.go("#/home");
    try { localStorage.removeItem(`glowfin.musichome.${B.me.id}.c`); localStorage.removeItem(`glowfin.musichome.${B.me.id}.n`); } catch (e) { /* the old page's copy */ }
    await stage(nav, "listen", async (page) => {
      const ls = await libs().catch(() => []);
      if (!B.alive(nav)) return;
      if (!ls.length) {
        page.save(null);
        return page.empty(B.emptyPage("note", "No music on Glowfin yet", "Songs and albums show up here once Tower has a music folder.", `<a class="btn" href="#/newmusic">Find new music</a><a class="btn" href="#/home">Go to Home</a>`, "Add a Music library in Jellyfin's Dashboard, under Libraries."));
      }
      const build = (mixes, themes, pls, liked, recent, played, mine, r) => {
        const tops = {}, seen = new Set(), all = (themes || { themes: [] }).themes || [], at = {};
        (mixes || []).concat(all).forEach((x) => { r.byKey[x.key] = x; });
        const mixIt = (x, when) => { const h = `#/mix/${enc(x.key)}`; tops[h] = tops[h] || sayMix(x, when); return [h, mixCard(x)]; };
        const itemIt = (it, when, isNew) => { const h = `#/${it.Type === "Playlist" ? "playlist" : "album"}/${it.Id}`; tops[h] = tops[h] || sayItem(it, when, isNew); return [h, it.Type === "Playlist" ? playlistCard(it) : albumCard(it)]; };
        const likedIt = () => { tops["#/liked"] = { why: at["liked:"] ? playedWords(at["liked:"]) : "Every song you gave a heart.", name: "Liked songs", facts: count(liked), story: "", art: [] }; return ["#/liked", likedCard(liked)]; };
        (mine.recents || []).forEach((p) => { const k = p.kind === "liked" ? "liked:" : keyOf(p); at[k] = at[k] || p.at; });
        const start = [], put = (x) => { if (x && !seen.has(x[0])) { seen.add(x[0]); start.push(x[1]); } };
        const day = (mixes || []).find((x) => x.key === "daylist" && (x.songs || []).length);
        if (day) { const n = (day.name.split("· ")[1] || day.name).trim(); put(mixIt(Object.assign({}, day, { name: n.charAt(0).toUpperCase() + n.slice(1) }))); }
        const lately = (mine.recents || []).map((p) => {
          if (p.kind === "liked") return liked ? likedIt() : null;
          if (p.kind === "mix") { const x = r.byKey[p.id]; return x && !x.catalogue && x.key !== "daylist" && x.key !== "trying" && (x.songs || []).length ? mixIt(x, p.at) : null; }
          const it = r.byId[p.id];
          return it && /^(MusicAlbum|Playlist)$/.test(it.Type) ? itemIt(it, p.at) : null;
        }).filter(Boolean);
        lately.slice(0, 3).forEach(put);
        if (liked) put(likedIt());
        lately.forEach(put);
        pls.concat(played, recent).forEach((it) => { if (start.length < 12) put(itemIt(it)); });
        const themed = (...groups) => groups.flatMap((g) => all.filter((x) => x.group === g)).map((x) => mixIt(x)[1]);
        const first = $$("a", Object.assign(document.createElement("div"), { innerHTML: start[0] || "" }))[0];
        if (first && tops[first.getAttribute("href")]) tops[first.getAttribute("href")].story = "Click a cover and it plays. Right-click to see the songs first.";
        const html = B.row("Start here", start.slice(0, 20))
          + (mixes ? B.row(`Made for ${B.me.name || "you"}`, mixes.filter((x) => !NOT_IN_MIXES.includes(x.key)).map((x) => mixIt(x)[1])) : `<div class="sk" aria-busy="true" aria-label="Loading"><div class="sk-row"><i class="sk-h"></i><div class="sk-line">${"<i class=\"sk-p\"></i>".repeat(12)}</div></div></div>`)
          + B.row("For right now", themed("mood")) + B.row("In season", themed("season")) + B.row("Decades and styles", themed("decade", "genre", "lofi", "throwback"))
          + B.row("New on Glowfin", recent.map((it) => itemIt(it, 0, true)[1]), { more: "#/mgrid/recent" });
        return { html, tops };
      };
      // Tower's two answers (slow the first time each part of the day) and Jellyfin's quick ones, side by side
      let whole = false;
      const slow = Promise.all([B.musicMixes().catch(() => []), B.musicThemes().catch(() => ({ themes: [] }))]).then((x) => { whole = true; return x; });
      const [pls, liked, recent, played, [mine, r]] = await Promise.all([
        items(`IncludeItemTypes=Playlist&MediaTypes=Audio&SortBy=DateCreated&SortOrder=Descending&Fields=ChildCount&Limit=30`).catch(() => []),
        B.get(`/Users/${B.uid()}/Items?Recursive=true&IncludeItemTypes=Audio&Filters=IsFavorite&Limit=0`).then((j) => j.TotalRecordCount || 0).catch(() => 0),
        items(`IncludeItemTypes=MusicAlbum&SortBy=DateCreated&SortOrder=Descending&Limit=20&Fields=DateCreated,ChildCount`).catch(() => []),
        items(`IncludeItemTypes=MusicAlbum&SortBy=PlayCount,DatePlayed&SortOrder=Descending&Filters=IsPlayed&Limit=20&Fields=ChildCount`).catch(() => []),
        // (quick: Tower's mixes are added by build once they're here, so the first rows never wait for them)
        B.musicMe(true).then(async (mine) => [mine, await resolve((mine.recents || []).slice(0, 40), true).catch(() => ({ byId: {}, byKey: {} }))]),
      ]);
      if (!B.alive(nav)) return;
      // Nothing kept and Tower still working: the quick rows now, with a place held for its mixes
      if (page.first() && !whole) page.draw(build(null, null, pls, liked, recent, played, mine, r));
      const [mixes, themes] = await slow;
      if (!B.alive(nav)) return;
      const fresh = build(mixes, themes, pls, liked, recent, played, mine, r);
      page.draw(fresh);
      page.save(fresh);
    });
  });

  // New music: whole songs to try this week, songs you're missing, lists to go through and live radio
  B.route(/^\/newmusic$/, async (m, nav) => {
    if (B.me.kids) return B.go("#/home");
    await stage(nav, "newmusic", async (page) => {
      const st = { whole: null, missing: null, lists: null, radio: null };
      let radio = null;
      const stopRadio = () => { if (radio) { radio.a.pause(); radio.a.src = ""; radio = null; } $$("[data-new].live", page.rows).forEach((x) => x.classList.remove("live")); };
      B.onLeave(stopRadio);
      const songTile = (kind, x, i) => `<button class="mcard" data-new="${kind}:${i}" title="${esc(x.title)}"><div class="im"><img class="art" src="${esc(x.big || x.cover)}" alt="" loading="lazy" decoding="async"></div><div class="cap"><span class="nm">${esc(x.title)}</span></div></button>`;
      const draw = (done) => {
        if (!B.alive(nav)) return;
        const tops = {}, say = (id, why, name, facts, story, art) => { tops[id] = { why, name, facts, story, art: art ? [art] : [] }; };
        const songs = (kind, list, why, story) => (list || []).map((x, i) => { say(`${kind}:${i}`, why, x.title, [x.artist, x.album].filter(Boolean).join(" · "), story, x.big || x.cover); return songTile(kind, x, i); });
        const lists = (st.lists || []).map((x) => { tops[`#/mix/${enc(x.key)}`] = Object.assign(sayMix(x), { facts: "", story: "Click it to go through the songs one at a time, 30 seconds each." }); return mixCard(x); });
        const stations = (st.radio || []).map((x, i) => { say(`radio:${i}`, "Live right now.", x.name, "Radio", "Click it to listen. Click again to stop."); return `<button class="mcard mix" data-new="radio:${i}" title="${esc(x.name)}">${B.plCover(x.name, { kind: "mix", mix: x })}<div class="cap"><span class="nm">${esc(x.name)}</span></div></button>`; });
        const html = B.row("Try this week", songs("whole", st.whole, "A whole song to try. It's yours until Monday.", "Click it to go through them one at a time and keep the ones you like."))
          + B.row("Songs you're missing", songs("missing", st.missing, "A hit you don't have yet.", "Click it to hear 30 seconds. Get it adds the whole song to Glowfin."))
          + B.row("Lists to go through", lists) + B.row("Live radio", stations);
        if (html) page.draw({ html, tops });
        else if (done) page.empty(B.emptyPage("note", "Nothing new right now", "New songs come in every week. Look again in a day or two.", `<a class="btn" href="#/music">Back to Listen</a>`));
        if (done && html) page.save({ html, tops });
      };
      const wholeAsk = wholeSongs().then((x) => { st.whole = x; });
      page.rows.addEventListener("click", async (e) => {
        const c = e.target.closest(".mcard");
        if (!c || e.defaultPrevented) return;
        const [kind, n] = (c.dataset.new || "").split(":");
        const again = () => { st.whole = st.whole.filter((x) => !x.gone); st.missing = (st.missing || []).filter((x) => !x.gone && !x.asked); draw(true); };
        if (!kind) {
          // A list of songs Glowfin doesn't have (ListenBrainz has to be set up on its own page first)
          const key = decodeURIComponent((c.getAttribute("href") || "").replace("#/mix/", ""));
          if (!c.dataset.previews || e.ctrlKey || e.metaKey) return;
          e.preventDefault();
          if (key === "find-listenbrainz" && !((await B.call("GET", "api/music/listenbrainz").catch(() => null)) || {}).connected) return B.go(c.getAttribute("href"));
          stopRadio();
          const list = await missingSongs(key);
          if (!list.length) return B.go(c.getAttribute("href"));
          return oneAtATime({ list, where: `in ${tops0(c)}`, all: c.getAttribute("href") });
        }
        if (kind === "radio") {
          const x = (st.radio || [])[+n], was = radio && radio.key;
          if (!x) return;
          stopRadio();
          if (was === x.key) return;
          B.previewStop();
          if (!audio.paused) audio.pause();
          radio = { key: x.key, a: new Audio(x.live) };
          B.previewLevel(radio.a);
          c.classList.add("live");
          radio.a.play().then(() => B.toast(`${x.name} is live. Click it again to stop.`)).catch(() => { if (radio && radio.key === x.key) { stopRadio(); B.toast("The station isn't answering right now. Try again in a minute."); } });
          return;
        }
        // (the page from last time can be on screen before the songs are here)
        if (kind === "whole" && !st.whole) await wholeAsk;
        const list = st[kind], name = ($(".nm", c) || {}).textContent;
        if (!list || !list.length) return;
        stopRadio();
        oneAtATime({ list, at: Math.max(0, list.findIndex((x) => x.title === name)), where: kind === "whole" ? "to try this week" : "you're missing", all: kind === "whole" ? "#/mix/trying" : "#/mix/find-missing", done: again });
      });
      const tops0 = (c) => ($(".nm", c) || {}).textContent || "this list";
      await Promise.all([
        wholeAsk.catch(() => { st.whole = []; }),
        missingSongs("find-missing").then((x) => { st.missing = x; }).catch(() => { st.missing = []; }),
        Promise.all([B.musicMixes().catch(() => []), B.musicThemes().catch(() => ({ themes: [] }))]).then(([mixes, th]) => {
          const find = (th.themes || []).filter((x) => x.group === "find" && x.key !== "find-missing");
          st.lists = mixes.filter((x) => x.catalogue).concat(find.filter((x) => !x.live));
          st.radio = find.filter((x) => x.live);
        }),
      ].map((p) => p.then(() => { if (page.first() && st.whole && st.missing) draw(false); })));
      draw(true);
    });
  });

  // ---------- Yours: your playlists, albums and artists as one wall (Music from scratch, Ben 2026-12-27) ----------
  const LIB_SORTS = ["Recently played", "Recently added", "A to Z", "Made by"];
  B.route(/^\/mlibrary(?:\?.*)?$/, async (m, nav) => {
    if (B.me.kids) return B.go("#/home");
    const tab = B.q("c");
    if (!["albums", "artists", "playlists"].includes(tab)) return location.replace("#/mlibrary?c=playlists");
    const listsTab = tab === "playlists";
    let chip = tab, sort = +(B.q("s") || 0) % LIB_SORTS.length;
    B.page().innerHTML = B.top("Music", MUSIC) + `<div class="mpage myours"><div class="myline"><div class="mchips" id="lchips"></div><button class="btn small" data-l="sort" title="Another order"></button>${listsTab ? `<button class="btn small" data-l="new">${I("plus")} New playlist</button>${B.me.admin ? `<a class="btn small" href="#/requests?tab=music&mlist=playlist">${I("dl")} Import</a>` : ""}` : ""}</div>
      <div id="lbody">${B.spinner("wall")}</div></div>`;
    B.wireTop();
    await B.plCoversReady();
    if (!B.alive(nav)) return;
    const [pls, mixes, liked, likedAlbums, likedArtists, mine, status] = await Promise.all([
      items(`IncludeItemTypes=Playlist&MediaTypes=Audio&SortBy=DateCreated&SortOrder=Descending&Fields=ChildCount,DateCreated`).catch(() => []),
      B.musicMixes().catch(() => []),
      B.get(`/Users/${B.uid()}/Items?Recursive=true&IncludeItemTypes=Audio&Filters=IsFavorite&Limit=0`).then((j) => j.TotalRecordCount || 0).catch(() => 0),
      items(`IncludeItemTypes=MusicAlbum&Filters=IsFavorite&SortBy=SortName&Fields=ChildCount,DateCreated&Limit=500`).catch(() => []),
      items(`IncludeItemTypes=MusicArtist&Filters=IsFavorite&SortBy=SortName&Limit=500`).catch(() => []),
      B.musicMe(true),
      B.call("GET", "api/music/status").catch(() => null),
    ]);
    if (!B.alive(nav)) return;
    const found = ((status && status.playlists) || []).filter((p) => !p.done);
    const r = await resolve((mine.pins || []).concat(mine.recents || [])).catch(() => ({ byId: {}, byKey: {} }));
    if (!B.alive(nav)) return;
    mixes.forEach((x) => { r.byKey[x.key] = x; });
    const entry = (p, line, added, madeBy) => ({ p, line, added: added || 0, madeBy });
    const itemEntry = (it, madeBy) => { r.byId[it.Id] = it; return entry(placeOfItem(it), it.Type === "Playlist" ? `Playlist${it.ChildCount ? ` · ${it.ChildCount} songs` : ""}` : it.Type === "MusicAlbum" ? `Album · ${it.AlbumArtist || ""}` : "Artist", Date.parse(it.DateCreated || 0) || 0, madeBy); };
    const extras = Object.values(r.byId).filter((it) => !pls.concat(likedAlbums, likedArtists).some((x) => x.Id === it.Id));
    const base = [entry({ kind: "liked", id: "", name: "Liked songs" }, liked ? `Playlist · ${liked} song${liked === 1 ? "" : "s"}` : "Press the heart on any song to keep it here", 0, 1)]
      .concat(mixes.map((x) => entry(placeOfMix(x), "Made for you", 0, 0)), pls.map((it) => itemEntry(it, 1)), likedAlbums.concat(likedArtists, extras).map((it) => itemEntry(it, 2)),
        [entry({ kind: "songs", id: "", name: "All songs" }, "Every song, A to Z", 0, 1)]);
    let allAlbums = null, allArtists = null;
    const chips = [].concat(listsTab ? [["recent", "Day by day"]].concat(found.length ? [["found", "Being found"]] : []) : [])
      .concat(listsTab && ((mine.dislikes || []).length || (mine.noartists || []).length) ? [["disliked", "Disliked"]] : []);
    let disTab = (mine.dislikes || []).length ? "songs" : "artists";
    const order = (list) => {
      const pins = (me || NO_ME).pins || [];
      const liked1 = list.filter((e) => e.p.kind === "liked");
      const byKey = {}; list.forEach((e) => { byKey[keyOf(e.p)] = e; });
      const pinned = pins.map((p) => byKey[keyOf(p)]).filter((e) => e && e.p.kind !== "liked");
      const pk = new Set(pinned.map((e) => keyOf(e.p)));
      const played = {}; ((me || NO_ME).recents || []).forEach((p, i) => { played[keyOf(p)] = i; });
      let rest = list.filter((e) => e.p.kind !== "liked" && !pk.has(keyOf(e.p)));
      const name = (e) => (e.p.name || "").toLowerCase();
      if (sort === 1) rest.sort((a, b) => b.added - a.added);
      else if (sort === 2) rest.sort((a, b) => name(a).localeCompare(name(b)));
      else if (sort === 3) rest.sort((a, b) => a.madeBy - b.madeBy || name(a).localeCompare(name(b)));
      else rest.sort((a, b) => (played[keyOf(a.p)] ?? 1e9) - (played[keyOf(b.p)] ?? 1e9));
      return liked1.concat(pinned, rest);
    };
    const rowHtml = (e, i) => {
      const pinned = e.p.kind === "liked" || ((me || NO_ME).pins || []).some((x) => keyOf(x) === keyOf(e.p));
      return `<a class="mlib-row" href="${hrefOf(e.p)}" data-i="${i}">${placeArt(e.p, r)}<span><b>${esc(e.p.name)}</b><small>${pinned ? '<i class="pin">●</i> ' : ""}${esc(e.line)}</small></span></a>`;
    };
    const cardHtml = (e) => {
      if (e.p.kind === "liked") return likedCard(liked);
      if (e.p.kind === "songs") return placeCard(e.p, r, liked);
      if (e.p.kind === "mix") return r.byKey[e.p.id] ? mixCard(r.byKey[e.p.id]) : "";
      const it = r.byId[e.p.id]; if (!it) return "";
      return e.p.kind === "album" ? albumCard(it) : e.p.kind === "artist" ? artistCard(it) : playlistCard(it);
    };
    let shown = [];
    const draw = async () => {
      $("#lchips").innerHTML = chips.map(([k, l]) => `<button class="chip ${k === chip ? "on" : ""}" data-chip="${k}" style="--accent:var(--music)">${esc(l)}</button>`).join("");
      $("[data-l=sort]").textContent = `Sort: ${LIB_SORTS[sort]}`;
      $("[data-l=sort]").hidden = chip === "recent" || chip === "found" || chip === "disliked";
      const body = $("#lbody");
      // Dislikes (Ben 2026-12-02): Songs (thumbs-down) and Artists (Don't play this artist); press one to take it back
      if (chip === "disliked") {
        shown = [];
        const ds = ((me || NO_ME).dislikes || []).slice().reverse(), as = (me || NO_ME).noartists || [];
        const rows = disTab === "songs"
          ? ds.map((d) => `<button class="mlib-row" data-undis="${esc(d.id)}"><span class="qa">${icon("dislike")}</span><span><b>${esc(d.name || "A song")}</b><small>${esc(d.artist || "")}</small></span></button>`)
          : as.map((n) => `<button class="mlib-row" data-unart="${esc(n)}"><span class="qa">${I("user")}</span><span><b>${esc(n)}</b><small>Artist</small></span></button>`);
        body.innerHTML = `<div class="mchips"><button class="chip ${disTab === "songs" ? "on" : ""}" data-distab="songs" style="--accent:var(--music)">Songs (${ds.length})</button><button class="chip ${disTab === "artists" ? "on" : ""}" data-distab="artists" style="--accent:var(--music)">Artists (${as.length})</button></div>
          <p class="dim">${disTab === "songs" ? "These songs are skipped in your mixes and shuffles. Press one to take the dislike back." : "These artists stay out of your mixes. Press one to let them back in."}</p>
          ${rows.length ? `<div class="mlib-list">${rows.join("")}</div>` : `<p class="dim">${disTab === "songs" ? "No disliked songs." : "No artists turned off."}</p>`}`;
        return;
      }
      if (chip === "recent") {
        const days = {};
        const today = new Date().toDateString(), yest = new Date(Date.now() - 86400000).toDateString();
        ((me || NO_ME).recents || []).forEach((p) => {
          const d = new Date((p.at || 0) * 1000);
          const name = d.toDateString() === today ? "Today" : d.toDateString() === yest ? "Yesterday" : d.toLocaleDateString(undefined, { weekday: "long", month: "long", day: "numeric" });
          (days[name] = days[name] || []).push(p);
        });
        const names = Object.keys(days);
        shown = [];
        body.innerHTML = names.length ? names.map((n) => `<h3 class="msub">${esc(n)}</h3>` + days[n].map((p) => { shown.push(entry(p, { album: "Album", artist: "Artist", playlist: "Playlist", mix: "Made for you", liked: "Playlist", songs: "Every song" }[p.kind] || "")); return rowHtml(shown[shown.length - 1], shown.length - 1); }).join("")).join("")
          : `<p class="dim">Nothing played yet. Everything you play shows up here for 3 months.</p>`;
        return;
      }
      if (chip === "found") {
        shown = [];
        body.innerHTML = found.map((p) => `<a class="mlib-row" href="#/requests?tab=music"><span class="qa">${I("dl")}</span><span><b>${esc(p.name)}</b><small>${esc(p.words || "")}</small></span></a>`).join("");
        return;
      }
      let list = base;
      if (chip === "playlists") list = base.filter((e) => ["playlist", "mix", "liked"].includes(e.p.kind));
      if (chip === "albums") {
        if (!allAlbums) { body.innerHTML = B.spinner(); allAlbums = (await items(`IncludeItemTypes=MusicAlbum&SortBy=SortName&Fields=ChildCount,DateCreated&Limit=3000`).catch(() => [])).map((it) => itemEntry(it, 2)); }
        list = allAlbums;
      }
      if (chip === "artists") {
        if (!allArtists) { body.innerHTML = B.spinner(); allArtists = ((await B.get(`/Artists/AlbumArtists?UserId=${B.uid()}&SortBy=SortName&Limit=3000`).catch(() => ({}))).Items || []).map((it) => itemEntry(it, 2)); }
        list = allArtists;
      }
      shown = order(list);
      body.innerHTML = shown.length ? `<div class="mgrid">${shown.map(cardHtml).join("")}</div>` : `<p class="dim">Nothing here yet.</p>`;
    };
    $(".mpage").addEventListener("click", async (e) => {
      const c = e.target.closest("[data-chip]");
      if (c) { chip = chip === c.dataset.chip ? tab : c.dataset.chip; return draw(); }
      const dt = e.target.closest("[data-distab]");
      if (dt) { disTab = dt.dataset.distab; return draw(); }
      const ud = e.target.closest("[data-undis]");
      if (ud) {
        const d = ((me || NO_ME).dislikes || []).find((x) => x.id === ud.dataset.undis);
        if (d) { await setDisliked({ Id: d.id, Name: d.name, AlbumArtist: d.artist }, false); B.toast(`"${d.name || "That song"}" can play in your mixes again`); }
        return draw();
      }
      const ua = e.target.closest("[data-unart]");
      if (ua) {
        const who = ua.dataset.unart, mn = me || NO_ME;
        mn.noartists = (mn.noartists || []).filter((n) => n !== who);
        await meSave("api/music/me/noartist", { name: who, on: false });
        B.toast(`${who} can play in your mixes again`);
        return draw();
      }
      const l = e.target.closest("[data-l]"); if (!l) return;
      if (l.dataset.l === "sort") { sort = (sort + 1) % LIB_SORTS.length; draw(); }
      if (l.dataset.l === "new") {
        const name = await B.askText("New playlist", "What should it be called?", "");
        if (!name) return;
        try { await B.jf("POST", `/Playlists`, { Name: name, Ids: [], UserId: B.me.id, MediaType: "Audio" }); B.toast(`Made ${name}`); B.render(); } catch (err) { B.toast(B.say(err)); }
      }
    });
    // (a click plays, and right-click or holding a cover pins it: wirePlays)
    wirePlays($("#lbody"));
    draw();
  });

  // Ben 2026-11-18: Music has no search of its own any more. The Search at the top of the menu finds songs,
  // albums, artists and playlists (and music to ask for), so old links to Music search go there.
  B.route(/^\/msearch$/, async () => B.go("#/search" + (B.q("q") ? "?q=" + encodeURIComponent(B.q("q")) : "")));

  // ---------- Music redesign 3: a song you asked for came in: a corner card offers to play it next (once) ----------
  let arrivedAt = 0;
  const arrivals = async () => {
    if (!B.me || B.me.kids || Date.now() - arrivedAt < 300000) return;
    arrivedAt = Date.now();
    const key = `benflix.musicArrived.${B.uid()}`;
    let seen = null;
    try { seen = JSON.parse(localStorage.getItem(key) || "null"); } catch (e) {}
    const st = await B.call("GET", "api/music/status").catch(() => null);
    if (!st || !st.requests) return;
    const name = ((B.me && B.me.name) || "").toLowerCase();
    const mine = st.requests.filter((r) => r.state === "ready" && (r.kind || "song") === "song" && (!r.who || r.who.toLowerCase() === name));
    const fresh = mine.filter((r) => !(seen || []).includes(r.id));
    try { localStorage.setItem(key, JSON.stringify((seen || []).concat(fresh.map((r) => r.id)).slice(-300))); } catch (e) {}
    if (!seen || !fresh.length) return; // the first time, songs already in are never offered
    const r = fresh[0];
    const got = (await items(`searchTerm=${enc(r.title)}&IncludeItemTypes=Audio&Limit=8&${SONG_FIELDS}`).catch(() => [])).find((x) => songKey(x.Name) === songKey(r.title));
    if (!got) return;
    B.corner({ id: `music-arrived-${r.id}`, title: `"${r.title}" is here`, line: "You asked for it", img: r.cover || "" });
  };
  window.addEventListener("hashchange", () => { if (/^#\/(music|msearch|mlibrary)/.test(location.hash)) arrivals(); });
  setTimeout(() => { if (/^#\/(music|msearch|mlibrary)/.test(location.hash)) arrivals(); }, 1500);

  // ---------- the Now playing panel on the right of Music pages (approved r3-web3, wide windows; not on Listen, Yours and New music, whose covers
  // use the whole width: the song is along the bottom there) ----------
  let panel;
  const onMusicPage = () => /^#\/(msearch|mgrid|songs|liked|album|artist|playlist|mix|upnext)/.test(location.hash || "");
  const drawPanel = () => {
    const s = M.current();
    const want = !!s && onMusicPage() && window.innerWidth >= 1280 && !B.me.kids;
    document.body.classList.toggle("has-mnp", want);
    if (!want) { if (panel) panel.hidden = true; return; }
    if (!panel) {
      panel = document.createElement("aside");
      panel.className = "mnp";
      panel.addEventListener("click", (e) => {
        const a = e.target.closest("[data-p]"); if (!a) return;
        if (a.dataset.p === "open") openNow();
        if (a.dataset.p === "like") M.like();
        if (a.dataset.p === "queue") B.go("#/upnext");
        if (a.dataset.p === "x") { panelOff = true; drawPanel(); }
      });
      document.body.appendChild(panel);
    }
    if (panelOff) { panel.hidden = true; document.body.classList.remove("has-mnp"); return; }
    panel.hidden = false;
    const art = cover(s, 500);
    const next = M.queue.slice(M.index + 1, M.index + 4);
    panel.innerHTML = `<div class="mnp-top"><b>Now playing</b><button class="circle" data-p="x" title="Hide">${I("x")}</button></div>
      <button class="mnp-cover" data-p="open" title="Open Now playing" ${art ? `style="background-image:url('${art}')"` : ""}></button>
      <div class="mnp-words"><span><b>${esc(s.Name || "")}</b><small>${esc(artistOf(s))}</small></span><button class="circle mheart ${M.liked.has(s.Id) ? "on" : ""}" data-p="like" title="Like">${I("heart")}</button></div>
      <div class="mnp-card"><div class="mnp-h"><b>Next in queue</b><button class="btn small" data-p="queue">Open queue</button></div>
      ${next.length ? next.map((n) => `<div class="mnp-n"><span class="qa" style="${cover(n, 80) ? `background-image:url('${cover(n, 80)}')` : ""}"></span><span><b>${esc(n.Name || "")}</b><small>${esc(artistOf(n))}</small></span></div>`).join("") : `<p class="dim">${esc(M.thenTitle ? `Then a mix like ${M.thenTitle}` : "Then a mix like this song")}</p>`}</div>`;
  };
  let panelOff = false;
  M.onDraw = drawPanel;
  window.addEventListener("hashchange", () => setTimeout(drawPanel, 30));
  window.addEventListener("resize", () => drawPanel());

  // ---------- grids (See all, Browse by) ----------
  B.route(/^\/mgrid\/(\w+)(?:\/([\w-]+))?/, async (m, nav) => {
    if (B.me.kids) return B.go("#/home"); // no music on Kids (like the TV and phone)
    const kind = m[1], id = m[2];
    const titles = { recent: "Recently added", albums: "Albums", artists: "Artists", genres: "Genres", playlists: "Playlists", genre: B.q("name") || "Genre" };
    if (kind === "playlists") await B.plCoversReady();
    B.page().innerHTML = B.top("Music", MUSIC) + `<div class="mpage"><h1 class="mtitle">${esc(titles[kind] || "Music")}</h1><div class="mgrid" id="mg">${B.spinner("wall")}</div></div>`;
    B.wireTop();
    B.placeName = titles[kind] || "Music";
    let html = "";
    // Speed batch 5 (E4): albums and artists show the first 100 at once, then the rest are added below
    const inTwo = async (ask, card) => {
      const first = await ask("&StartIndex=0&Limit=100");
      if (!B.alive(nav)) return null;
      $("#mg").innerHTML = first.map(card).join("") || `<p class="dim">Nothing here yet.</p>`;
      if (first.length < 100) return true;
      const rest = await ask("&StartIndex=100&Limit=2900").catch(() => []);
      if (B.alive(nav) && rest.length) $("#mg").insertAdjacentHTML("beforeend", rest.map(card).join(""));
      return true;
    };
    const artistsAsk = async (page) => ((await B.get(`/Artists/AlbumArtists?UserId=${B.uid()}&SortBy=SortName${page}`)).Items || []);
    const albumsAsk = (q) => (page) => items(q + page);
    if (kind === "artists") { if (await inTwo(artistsAsk, artistCard)) return; }
    else if (kind === "genre") { if (await inTwo(albumsAsk(`IncludeItemTypes=MusicAlbum&GenreIds=${enc(id)}&SortBy=SortName`), albumCard)) return; }
    else if (kind !== "genres" && kind !== "playlists") { if (await inTwo(albumsAsk(`IncludeItemTypes=MusicAlbum&SortBy=${kind === "recent" ? "DateCreated&SortOrder=Descending" : "SortName"}`), albumCard)) return; }
    if (!B.alive(nav)) return;
    if (kind === "artists") html = ((await B.get(`/Artists/AlbumArtists?UserId=${B.uid()}&SortBy=SortName&Limit=3000`)).Items || []).map(artistCard).join("");
    else if (kind === "genres") html = ((await B.get(`/MusicGenres?UserId=${B.uid()}&SortBy=SortName&Limit=500`)).Items || []).map((g) => `<a class="mgenre" href="#/mgrid/genre/${g.Id}?name=${enc(g.Name)}">${esc(g.Name)}</a>`).join("");
    else if (kind === "playlists") html = (await items(`IncludeItemTypes=Playlist&MediaTypes=Audio&SortBy=SortName&Fields=ChildCount`)).map(playlistCard).join("");
    else if (kind === "genre") html = (await items(`IncludeItemTypes=MusicAlbum&GenreIds=${enc(id)}&SortBy=SortName&Limit=3000`)).map(albumCard).join("");
    else html = (await items(`IncludeItemTypes=MusicAlbum&SortBy=${kind === "recent" ? "DateCreated&SortOrder=Descending" : "SortName"}&Limit=3000`)).map(albumCard).join("");
    if (!B.alive(nav)) return;
    $("#mg").innerHTML = html || `<p class="dim">Nothing here yet.</p>`;
  });

  // ---------- album, playlist, mix and Liked songs pages ----------
  const hero = (o) => `<div class="mhero">
      <div class="mhero-art ${o.cover ? "plcov" : o.collage ? "collage" : ""}" ${o.art && !o.collage && !o.cover ? `style="background-image:url('${o.art}')"` : ""}>${o.cover || (o.collage ? o.collage.map((c) => `<span style="background-image:url('${c}')"></span>`).join("") : "")}</div>
      <div class="mhero-words"><div class="mkick">${esc(o.kick)}</div><h1>${esc(o.title)}</h1><div class="dim">${o.line}</div>
        <div class="mhero-btns"><button class="btn white" data-h="play">${I("play")} Play</button><button class="btn" data-h="shuffle">${icon("shuffle")} Shuffle</button>${o.heart != null ? `<button class="btn mheart ${o.heart ? "on" : ""}" data-h="heart">${I("heart")}</button>` : ""}<button class="btn" data-h="more" aria-label="More">${I("more")}</button></div>
      </div></div>`;
  // Music redesign 3 (part 4): Smart shuffle mixes in a song like these (from your music) after every 3 songs
  const smartShuffle = async (list, o) => {
    const have = new Set(list.map((x) => x.Id));
    const seeds = list.slice().sort(() => Math.random() - 0.5).slice(0, 3);
    const extra = [];
    for (const x of seeds) {
      const j = await B.get(`/Items/${enc(x.Id)}/InstantMix?UserId=${B.uid()}&Limit=15&${SONG_FIELDS}`).catch(() => null);
      ((j && j.Items) || []).forEach((y) => { if (y.Type === "Audio" && !have.has(y.Id)) { have.add(y.Id); extra.push(y); } });
    }
    const mixed = [], order = list.slice().sort(() => Math.random() - 0.5), more = extra.sort(() => Math.random() - 0.5);
    order.forEach((x, i) => { mixed.push(x); if (i % 3 === 2 && more.length) mixed.push(Object.assign({}, more.shift(), { _smart: true })); });
    M.playList(mixed, 0, false, `${o.title} · Smart shuffle`, o.place); M.sourceId = o.sourceId; openNow();
    B.toast(extra.length ? "Smart shuffle: songs like these join in after every 3 songs" : "Shuffling (no similar songs found yet)");
  };
  // Music redesign 3: Find and Sort on playlists and Liked songs, style chips on Liked songs
  const SORTS = ["Custom order", "Title", "Artist", "Album", "Recently added"];
  const STYLE_WORDS = [["Rap", ["hip hop", "hip-hop", "rap", "trap", "drill"]], ["R&B", ["r&b", "rnb", "soul", "funk"]], ["Metal", ["metal", "metalcore", "hardcore"]],
    ["Rock", ["rock", "grunge", "alternative", "punk"]], ["Country", ["country", "americana", "bluegrass"]], ["Dance", ["electronic", "edm", "dance", "house", "techno", "trance", "dubstep"]],
    ["Latin", ["latin", "reggaeton", "salsa"]], ["Indie", ["indie", "folk", "acoustic", "singer-songwriter"]], ["Pop", ["pop", "k-pop", "j-pop", "synthpop"]],
    ["Jazz", ["jazz", "blues", "swing"]], ["Classical", ["classical", "soundtrack", "score", "orchestral"]]]
    .map(([n, w]) => [n, new RegExp("(?<![a-z0-9])(" + w.map((x) => x.replace(/[&+-]/g, (c) => "\\" + c)).join("|") + ")(?![a-z0-9])")]);
  const styleOf = (x) => { const g = (x.Genres || []).join(" | ").toLowerCase(); if (!g) return null; const hit = STYLE_WORDS.find(([, rx]) => rx.test(g)); return hit ? hit[0] : null; };
  const likedStyles = (songs) => {
    const n = {}; songs.forEach((x) => { const st = styleOf(x); if (st) n[st] = (n[st] || 0) + 1; });
    return Object.keys(n).filter((k) => n[k] >= 3).sort((p, q) => n[q] - n[p]).slice(0, 6);
  };
  const collection = async (nav, o) => {
    const songs = o.songs;
    const mins = Math.round(songs.reduce((t, s) => t + (s.RunTimeTicks || 0), 0) / B.TICKS / 60);
    const discs = new Set(songs.map((s) => s.ParentIndexNumber || 1));
    const liked = o.title === "Liked songs";
    const tools = !o.album && songs.length > 1;
    const styles = liked ? likedStyles(songs) : [];
    let find = "", sortAt = 0, style = "", shown = songs;
    const toolsHtml = tools ? `<div class="mtools">
        ${styles.length ? `<div class="mchips mstyles">${["", ...styles].map((st) => `<button class="chip ${st === "" ? "on" : ""}" style="--accent:var(--music)" data-style="${esc(st)}">${esc(st || "All")}</button>`).join("")}</div>` : ""}
        <div class="mtools-row"><input class="field mfind" id="mfind" type="search" placeholder="${liked ? "Find in Liked songs" : "Find in playlist"}" autocomplete="off">
        <button class="btn small" id="msort">${I("list")} Sort: Custom order</button></div></div>` : "";
    B.page().innerHTML = B.top("Music", MUSIC) + `<div class="mpage" id="mpg">
      <div class="mstick-wrap"><div class="mstick" hidden><b>${esc(o.title)}</b><button class="btn white small" data-stick="play">${I("play")} Play</button></div></div>
      ${hero(Object.assign({}, o, { line: `${o.line ? esc(o.line) + " · " : ""}${o.total > songs.length ? `${songs.length} of ${o.total}` : songs.length} songs · ${B.len(mins)}` }))}
      ${toolsHtml}<div class="msongs" id="ms"></div><div id="mbelow"></div></div>`;
    B.wireTop();
    // Light Trails (Ben 2026-12-26): on a computer the cover stands on the lines and the page takes its colours, like the TV
    const root = document.documentElement.classList;
    const lit = B.isCalm() && innerWidth > 760 && !root.contains("touch") && !root.contains("kids");
    if (lit) {
      const top = $(".mhero"), drawing = $(".mhero-art svg", top);
      top.classList.add("lit");
      top.insertAdjacentHTML("beforeend", B.LIGHT_LINES);
      B.lightLeave();
      if (drawing) {
        const copy = drawing.cloneNode(true);
        copy.setAttribute("width", 96); copy.setAttribute("height", 96);
        B.coverLight("data:image/svg+xml," + encodeURIComponent(new XMLSerializer().serializeToString(copy)));
      } else B.coverLight(o.art || (o.collage && o.collage[0]) || "");
    }
    B.placeName = o.title || "Music"; // V10: the where-am-I line names this list, not "Music"
    const pick = () => {
      const words = find.trim().toLowerCase();
      const idx = songs.map((x, i) => i).filter((i) => {
        const x = songs[i];
        return (!words || (x.Name || "").toLowerCase().includes(words) || (x.Artists || []).some((a) => a.toLowerCase().includes(words)) || (x.Album || "").toLowerCase().includes(words)) && (!style || styleOf(x) === style);
      });
      const by = (f) => (p, q) => (f(songs[p]) < f(songs[q]) ? -1 : f(songs[p]) > f(songs[q]) ? 1 : 0);
      const sort = SORTS[sortAt];
      if (sort === "Title") idx.sort(by((x) => (x.Name || "").toLowerCase()));
      if (sort === "Artist") idx.sort(by((x) => (x.AlbumArtist || (x.Artists || [])[0] || "").toLowerCase()));
      if (sort === "Album") idx.sort(by((x) => (x.Album || "").toLowerCase() + String(x.IndexNumber || 0).padStart(4, "0")));
      if (sort === "Recently added") idx.sort(by((x) => x.DateCreated || "")).reverse();
      return idx;
    };
    const drawSongs = () => {
      const plain = !find.trim() && !sortAt && !style;
      shown = pick().map((i) => songs[i]);
      let body = "", lastDisc = null;
      shown.forEach((s, i) => {
        if (plain && discs.size > 1 && o.album && s.ParentIndexNumber !== lastDisc) { lastDisc = s.ParentIndexNumber; body += `<div class="mdisc">Disc ${esc(lastDisc || 1)}</div>`; }
        body += songRow(s, i, { number: o.album ? s.IndexNumber || i + 1 : null, cover: !o.album, artist: !o.album });
      });
      const old = $("#ms"), fresh = document.createElement("div");
      fresh.className = "msongs"; fresh.id = "ms";
      fresh.innerHTML = body || (songs.length ? `<p class="dim">${find.trim() ? `No songs here match "${esc(find.trim())}".` : "No songs in this style here yet."}</p>` : `<p class="dim">No songs here yet.</p>`);
      old.replaceWith(fresh);
      // Moving and removing songs only make sense in the playlist's own order
      wireSongs(fresh, shown, o.title, o.sourceId, plain ? o.extra : null, o.place);
    };
    drawSongs();
    if (tools) {
      let t = 0;
      $("#mfind").addEventListener("input", (e) => { clearTimeout(t); t = setTimeout(() => { find = e.target.value; drawSongs(); }, 200); });
      $("#msort").addEventListener("click", (e) => { sortAt = (sortAt + 1) % SORTS.length; e.currentTarget.innerHTML = `${I("list")} Sort: ${SORTS[sortAt]}`; drawSongs(); });
      const chips = $(".mstyles");
      if (chips) chips.addEventListener("click", (e) => {
        const c = e.target.closest("[data-style]"); if (!c) return;
        style = c.dataset.style; $$("[data-style]", chips).forEach((x) => x.classList.toggle("on", x === c)); drawSongs();
      });
    }
    const playShown = (shuffle) => { M.playList(shown, 0, shuffle, o.title, o.place); M.sourceId = o.sourceId; refreshRows($("#ms"), shown); openNow(); };
    // Once the top has scrolled away, a slim bar with the name and Play sticks to the top
    const stick = $(".mstick"), heroEl = $(".mhero");
    if (stick && heroEl && "IntersectionObserver" in window) {
      const io = new IntersectionObserver((es) => { stick.hidden = es[0].isIntersecting || !shown.length; });
      io.observe(heroEl);
      B.onLeave(() => io.disconnect());
      stick.addEventListener("click", (e) => { if (e.target.closest("[data-stick]")) playShown(false); });
    }
    if (lit) { /* the page has the cover's colour already */ }
    else if (o.art || (o.collage && o.collage[0])) tintTop(o.art || o.collage[0], $("#mpg"));
    else if (liked) $("#mpg").style.backgroundImage = "linear-gradient(rgba(108,74,190,.45), transparent 460px)";
    $(".mhero-btns").addEventListener("click", (e) => {
      const b = e.target.closest("[data-h]"); if (!b) return;
      if ((b.dataset.h === "play" || b.dataset.h === "shuffle") && !shown.length) return B.toast(liked ? "No liked songs yet. Press the heart on a song to add it here." : "There are no songs here yet.");
      // Ben: Play or Shuffle goes straight to Now playing
      if (b.dataset.h === "play") playShown(false);
      if (b.dataset.h === "shuffle") playShown(true);
      if (b.dataset.h === "heart") { const on = !b.classList.contains("on"); M.like(o.sourceId, on).then(() => b.classList.toggle("on", on)); }
      if (b.dataset.h === "more") {
        const menu = [{ label: "Add all to Up next", value: "all" }, { label: "Add all to a playlist", value: "pl" }].concat(o.menu || []);
        if (o.place && (o.place.kind === "playlist" || o.place.kind === "liked") && shown.length > 3) menu.unshift({ label: "Smart shuffle (adds songs like these)", value: "smart" });
        B.dropdown(b, menu, null, (v) => {
          if (v === "smart") smartShuffle(shown, o);
          else if (v === "all") shown.forEach((s) => M.addToUpNext(s));
          else if (v === "pl") addToPlaylist(b, shown);
          else (o.menu || []).forEach((x) => { if (x.value === v && x.run) x.run(); });
        });
      }
    });
    setTimeout(() => { B.startOn($("[data-h=play]")); }, 30);
  };
  B.route(/^\/album\/([\w-]+)/, async (m, nav) => {
    if (B.me.kids) return B.go("#/home"); // no music on Kids (like the TV and phone)
    const u = B.uid();
    const [al, songs] = await Promise.all([B.get(`/Users/${u}/Items/${m[1]}`), items(`ParentId=${enc(m[1])}&IncludeItemTypes=Audio&SortBy=ParentIndexNumber,IndexNumber,SortName&${SONG_FIELDS}`)]);
    if (!B.alive(nav)) return;
    const artist = (al.AlbumArtists || [])[0];
    // Only some songs of the album (asked for one by one): "3 of 12 songs" (waits at most 1.5 s)
    const size = await Promise.race([
      B.call("GET", `api/music/albumsize?artist=${enc(al.AlbumArtist || "")}&album=${enc(al.Name || "")}`).then((j) => j || {}).catch(() => ({})),
      new Promise((r) => setTimeout(() => r({}), 1500)),
    ]);
    const total = size.songs || 0;
    // Music redesign 3: the whole album in its real order, the songs Benflix doesn't have greyed with a preview and Ask
    const cat = total > songs.length && size.id ? await B.call("GET", `api/music/album?id=${enc(size.id)}`).then((j) => (j && j.songs) || []).catch(() => []) : [];
    const lines = [];
    if (cat.length) {
      const used = new Set(), byKey = {};
      songs.forEach((x, i) => { (byKey[songKey(x.Name)] = byKey[songKey(x.Name)] || []).push(i); });
      cat.forEach((c, n) => {
        const i = (byKey[songKey(c.title)] || []).find((k) => !used.has(k));
        if (i != null) { used.add(i); lines.push({ i }); } else if (!c.have) lines.push({ c, n: n + 1 });
      });
      songs.forEach((x, i) => { if (!used.has(i)) lines.push({ i }); });
    }
    const missing = lines.filter((l) => l.c).length;
    // Ben 2026-12-16: the catalogue's other songs are all ones you have (or a VHS/sped up/slowed take of one): nothing to ask for
    const allHere = cat.length > 0 && !missing;
    // Ben 2026-11-16: an album you only have some songs from can ask for the rest (Ben okays other profiles' asks)
    const rest = total > songs.length && size.id && !allHere ? { label: missing ? `Ask for the other ${missing}` : B.me.admin ? "Ask for the rest" : "Ask Ben for the rest", icon: "plus", onClick: (e, el) => B.busy(el, async () => {
      await B.call("POST", "api/music/request", { kind: "album", id: +size.id });
      el.disabled = true;
      return B.me.admin ? `Asked for the rest of ${al.Name}.` : `Asked Ben for the rest of ${al.Name}.`;
    }) } : null;
    if (!B.alive(nav)) return;
    // Redesign 2: albums use the shared title page (square cover; opens on Songs)
    const mins = Math.round(songs.reduce((t, s) => t + (s.RunTimeTicks || 0), 0) / B.TICKS / 60);
    const discs = new Set(songs.map((s) => s.ParentIndexNumber || 1));
    let body = "", lastDisc = null;
    if (missing) lines.forEach((l) => { body += l.c ? ghostRow(l.c, l.n, false) : songRow(songs[l.i], l.i, { number: songs[l.i].IndexNumber || l.i + 1, cover: false, artist: false }); });
    else songs.forEach((s, i) => {
      if (discs.size > 1 && s.ParentIndexNumber !== lastDisc) { lastDisc = s.ParentIndexNumber; body += `<div class="mdisc">Disc ${esc(lastDisc || 1)}</div>`; }
      body += songRow(s, i, { number: s.IndexNumber || i + 1, cover: false, artist: false });
    });
    let liked = !!(al.UserData || {}).IsFavorite;
    const alPlace = { kind: "album", id: al.Id, name: al.Name };
    const playAll = (shuffle) => { M.playList(songs, 0, shuffle, al.Name, alPlace); M.sourceId = al.Id; refreshRows($("#ms"), songs); openNow(); };
    const none = songs.length ? "" : "No songs here yet";
    const tp = B.titlePage({
      title: al.Name,
      color: MUSIC,
      cover: { url: cover(al, 900), ratio: 1 },
      info: [songs.length === 1 ? "Single" : "Album", al.AlbumArtist, al.ProductionYear, total > songs.length && !allHere ? `You have ${songs.length} of ${total} songs` : `${songs.length} songs`, songs.length ? B.len(mins) : ""],
      buttons: [
        { label: "Play", icon: "play", off: none, onClick: () => playAll(false) },
        { label: "Shuffle", icon: "shuffle", off: none, onClick: () => playAll(true) },
        rest,
        { label: liked ? "Liked" : "Like", icon: "heart", onClick: (e, el) => { liked = !liked; M.like(al.Id, liked).then(() => { el.querySelector("span").textContent = liked ? "Liked" : "Like"; }); } },
        { label: "More", icon: "more", onClick: (e, el) => B.tpMore(al.Name, [
          { label: "Add all to Up next", icon: "list", onClick: () => songs.forEach((x) => M.addToUpNext(x)) },
          { label: "Add all to a playlist", icon: "plus", onClick: () => addToPlaylist(el, songs) },
          artist ? { label: `Go to ${artist.Name}`, icon: "user", href: `#/artist/${artist.Id}` } : null,
        ]) },
      ],
      overviewFirst: false,
      open: "Songs",
      tabs: [
        { name: "Songs", id: "tpSongs", keep: true, html: `<div class="msongs" id="ms">${body || `<p class="dim">No songs here yet.</p>`}</div>` },
        { name: "More by this artist", id: "tpMoreBy", html: "" },
        { name: "Similar albums", id: "tpSimilar", html: "" },
      ],
    });
    // An album has no story: the Overview tab isn't used
    const ov = $('.tp-tab[data-tab="tpOverview"]'); if (ov) ov.remove();
    wireSongs($("#ms"), songs, al.Name, al.Id, null, alPlace);
    wireGhosts($("#ms"));
    tintTop(cover(al, 120), $(".details.tp"));
    if (artist) {
      const more = (await items(`IncludeItemTypes=MusicAlbum&AlbumArtistIds=${enc(artist.Id)}&SortBy=ProductionYear&SortOrder=Descending&Limit=20`).catch(() => [])).filter((a) => a.Id !== al.Id);
      if (more.length && B.alive(nav)) tp.pane("tpMoreBy").innerHTML = `<div class="grid tp-grid">${more.map(albumCard).join("")}</div>`;
    }
    const similar = ((await B.get(`/Items/${enc(al.Id)}/Similar?UserId=${u}&Limit=16`).catch(() => ({}))).Items || []).filter((a) => a.Type === "MusicAlbum");
    if (similar.length && B.alive(nav)) tp.pane("tpSimilar").innerHTML = `<div class="grid tp-grid">${similar.map(albumCard).join("")}</div>`;
  });
  B.route(/^\/playlist\/([\w-]+)/, async (m, nav) => {
    if (B.me.kids) return B.go("#/home"); // no music on Kids (like the TV and phone)
    const u = B.uid();
    const [pl, list, perm] = await Promise.all([
      B.get(`/Users/${u}/Items/${m[1]}`),
      B.get(`/Playlists/${enc(m[1])}/Items?UserId=${u}&${SONG_FIELDS}`).then((j) => j.Items || []),
      B.get(`/Playlists/${enc(m[1])}/Users/${u}`).catch(() => null),
    ]);
    if (!B.alive(nav)) return;
    const canEdit = !!(perm && perm.CanEdit) || pl.OwnerUserId === B.me.id;
    const songs = list.filter((s) => s.Type === "Audio");
    const covers = [...new Set(songs.map((s) => s.AlbumId).filter(Boolean))].slice(0, 4).map((id) => B.img(id, "Primary", { h: 300 }));
    const art = (pl.ImageTags || {}).Primary ? cover(pl, 900) : null;
    await B.plCoversReady();
    // Playlist covers (Ben 2026-12-14): the page shows the playlist's drawn cover, and anyone but Kids can change it
    const drawn = B.isCalm() ? B.plCover(pl.Name, { id: pl.Id }) : "";
    const changeCover = { label: "Change cover", value: "cover", run: () => B.plChangeCover(pl, () => { const a = $(".mhero-art"); if (a) a.innerHTML = B.plCover(pl.Name, { id: pl.Id }); }) };
    await collection(nav, {
      kick: "PLAYLIST", title: pl.Name, line: "", art, cover: drawn, collage: art || covers.length < 2 ? null : covers.concat(covers).slice(0, 4), songs, sourceId: pl.Id, place: { kind: "playlist", id: pl.Id, name: pl.Name },
      menu: (B.isCalm() ? [changeCover] : []).concat(canEdit ? [{ label: "Rename", value: "rename", run: async () => { const n = await B.askText("Rename playlist", "", pl.Name); if (n) { await B.jf("POST", `/Playlists/${enc(pl.Id)}`, { Name: n }); B.render(); } } }] : []),
      extra: canEdit ? (i) => [
        { label: "Move up", value: "up", run: async () => { if (i > 0) { await B.jf("POST", `/Playlists/${enc(pl.Id)}/Items/${enc(songs[i].PlaylistItemId)}/Move/${i - 1}`); B.render(); } } },
        { label: "Move down", value: "down", run: async () => { if (i < songs.length - 1) { await B.jf("POST", `/Playlists/${enc(pl.Id)}/Items/${enc(songs[i].PlaylistItemId)}/Move/${i + 1}`); B.render(); } } },
        { label: "Remove from this playlist", value: "rm", run: async () => { await B.jf("DELETE", `/Playlists/${enc(pl.Id)}/Items?EntryIds=${enc(songs[i].PlaylistItemId)}`); B.render(); } },
      ] : null,
    });
    if (canEdit) ownAdds(nav, pl, songs);
  });

  // Music redesign 3: your own playlists end with Songs to add (songs like the ones in it that aren't on Benflix).
  // Asking for one keeps a note on Tower, and the next time the playlist opens after it's in, it joins by itself.
  const ownAdds = async (nav, pl, songs) => {
    const key = String(pl.Id).replace(/-/g, "");
    try {
      const mine = await B.musicMe(true);
      const waiting = ((mine.adds || {})[key]) || [];
      let joined = 0;
      for (const w of waiting) {
        const found = (await items(`searchTerm=${enc(w.title)}&IncludeItemTypes=Audio&Limit=10`).catch(() => [])).find((x) => songKey(x.Name) === songKey(w.title)
          && (!w.artist || (x.Artists || []).some((a) => a.toLowerCase().includes(w.artist.toLowerCase()) || w.artist.toLowerCase().includes(a.toLowerCase()))));
        if (!found) continue;
        if (!songs.some((x) => x.Id === found.Id)) { await B.jf("POST", `/Playlists/${enc(pl.Id)}/Items?Ids=${enc(found.Id)}&UserId=${B.uid()}`); joined++; }
        await meSave("api/music/me/add", { playlist: key, artist: w.artist, title: w.title, remove: true });
      }
      if (joined && B.alive(nav)) { B.toast(joined === 1 ? "A song you asked for joined this playlist" : `${joined} songs you asked for joined this playlist`); return B.render(); }
    } catch (e) { /* older Tower: no Songs to add yet */ }
    const box = $("#mbelow"); if (!box || !songs.length) return;
    box.innerHTML = `<h3 class="msub">Songs to add</h3><p class="dim">Looking for songs like these...</p>`;
    const seeds = songs.slice().sort(() => Math.random() - 0.5).slice(0, 3);
    const found = new Map();
    for (const x of seeds) {
      const got = await B.call("GET", `api/music/similar?artist=${enc(x.AlbumArtist || (x.Artists || [])[0] || "")}&title=${enc(x.Name || "")}`).catch(() => null);
      ((got && got.songs) || []).filter((c) => !c.have).forEach((c) => { if (!found.has(c.id)) found.set(c.id, c); });
    }
    if (!B.alive(nav)) return;
    const list = [...found.values()].slice(0, 10);
    if (!list.length) { box.innerHTML = ""; return; }
    box.innerHTML = `<h3 class="msub">Songs to add</h3><p class="dim">Songs like the ones here. Ask for one and it joins this playlist once it's in.${B.me.admin ? "" : " Ben okays asks first."}</p>
      <div class="msongs" id="madds">${list.map((c) => ghostRow(c, null, true)).join("")}</div>`;
    wireGhosts($("#madds"), (id) => { const c = found.get(id); if (c) meSave("api/music/me/add", { playlist: key, artist: c.artist, title: c.title }); });
  };
  // Browse by > Songs: every song, A to Z
  B.route(/^\/songs$/, async (m, nav) => {
    if (B.me.kids) return B.go("#/home"); // no music on Kids (like the TV and phone)
    const raw = await items(`IncludeItemTypes=Audio&SortBy=SortName&Limit=10000&${SONG_FIELDS}`);
    if (!B.alive(nav)) return;
    // The same song saved twice (same artist, same name ignoring spaces/punctuation, length within 3s) shows once
    const seen = new Map();
    const songs = raw.filter((s) => {
      const name = (s.Name || "").toLowerCase().replace(/[^\p{L}\p{N}]/gu, "");
      if (!name) return true;
      const key = (s.AlbumArtist || (s.Artists || [])[0] || "").toLowerCase().replace(/[^\p{L}\p{N}]/gu, "") + "|" + name;
      const secs = Math.round((s.RunTimeTicks || 0) / 1e7), known = seen.get(key) || [];
      if (known.some((k) => Math.abs(k - secs) <= 3)) return false;
      seen.set(key, known.concat(secs));
      return true;
    });
    const covers = [...new Set(songs.map((s) => s.AlbumId).filter(Boolean))].sort(() => Math.random() - 0.5).slice(0, 4).map((id) => B.img(id, "Primary", { h: 300 }));
    await collection(nav, { kick: "EVERY SONG ON GLOWFIN", title: "All songs", line: "", collage: covers.length >= 2 ? covers.concat(covers).slice(0, 4) : null, songs, sourceId: null, place: { kind: "songs", id: "", name: "All songs" } });
  });
  B.route(/^\/liked$/, async (m, nav) => {
    if (B.me.kids) return B.go("#/home"); // no music on Kids (like the TV and phone)
    const songs = await items(`IncludeItemTypes=Audio&Filters=IsFavorite&SortBy=DateCreated&SortOrder=Descending&Limit=3000&${SONG_FIELDS.replace("ChildCount", "ChildCount,Genres")}`);
    if (!B.alive(nav)) return;
    const covers = [...new Set(songs.map((s) => s.AlbumId).filter(Boolean))].slice(0, 4).map((id) => B.img(id, "Primary", { h: 300 }));
    await B.plCoversReady();
    await collection(nav, { kick: "PLAYLIST", title: "Liked songs", line: "Every song you gave a heart", cover: B.isCalm() ? B.plCover("Liked songs", { kind: "liked" }) : "", collage: covers.length >= 2 ? covers.concat(covers).slice(0, 4) : null, songs, sourceId: null, place: { kind: "liked", id: "", name: "Liked songs" } });
  });
  B.route(/^\/mix\/([\w-]+)/, async (m, nav) => {
    if (B.me.kids) return B.go("#/home"); // no music on Kids (like the TV and phone)
    const key = decodeURIComponent(m[1]);
    const mix = (await B.musicMixes()).find((x) => x.key === key) || ((await B.musicThemes().catch(() => ({}))).themes || []).find((x) => x.key === key);
    if (!mix) return B.go("#/music");
    if (mix.catalogue) return catalogueMix(nav, mix);
    const got = mix.songs.length ? await items(`Ids=${enc(mix.songs.join(","))}&${SONG_FIELDS}`) : [];
    const byId = {}; got.forEach((s) => { byId[s.Id] = s; });
    const songs = mix.songs.map((id) => byId[id]).filter(Boolean);
    if (!B.alive(nav)) return;
    const cv = B.mixCovers(mix.covers);
    const covers = cv.length > 1 ? cv.map((c) => B.img(c, "Primary", { h: 300 })) : null;
    const art = cv.length === 1 ? B.img(cv[0], "Primary", { h: 600 }) : "";
    // Ben 2026-11-16: Not for this playlist takes a song out of this made-for-you or themed playlist for good (this profile)
    const notHere = (i) => [{ label: "Not for this playlist", value: "nothere", run: async () => {
      const s = songs[i]; if (!s) return;
      try {
        await B.call("POST", "api/music/mixes/hide", { key: mix.key, id: s.Id });
        Object.keys(B.cache).filter((k) => k.startsWith("music-mixes-") || k.startsWith("music-themes-")).forEach((k) => delete B.cache[k]);
        B.toast(`Took ${s.Name} out of ${mix.name}`);
        B.render();
      } catch (e) { B.toast(B.say(e) || "Couldn't take that song out. Try again in a minute."); }
    } }];
    await B.plCoversReady();
    await collection(nav, { kick: mix.group ? "PLAYLIST BY THEME" : "MADE FOR YOU", cover: B.isCalm() ? B.plCover(mix.name, { kind: "mix", mix }) : "", title: mix.name, line: mix.note ? `${mix.line} · ${mix.note}` : mix.line, art, collage: covers, songs, sourceId: null, extra: notHere, place: { kind: "mix", id: mix.key, name: mix.name } });
    if (mix.adds) themeAdds(nav, mix);
    // Trying this week (new music picks A1/A3): Keep or pass, and Keep all I played twice
    if (mix.trying && songs.length) {
      const box = $("#mbelow");
      if (box) {
        box.innerHTML = `<div class="acts" style="justify-content:flex-start;margin:8px 0 14px"><button class="btn white" data-try="kop">${I("play")} One at a time</button><button class="btn" data-try="played">${I("check")} Keep all I played twice</button></div><p class="dim">Press the heart on a song to keep it for good. A thumbs-down takes it away now. The rest leave when the week is over.</p>`;
        box.addEventListener("click", async (e) => {
          const b = e.target.closest("[data-try]"); if (!b) return;
          const again = () => { Object.keys(B.cache).filter((k) => k.startsWith("music-mixes-")).forEach((k) => delete B.cache[k]); B.render(); };
          if (b.dataset.try === "kop") return oneAtATime({ list: await wholeSongs(), where: "this week", done: again });
          b.disabled = true;
          try { const r = await B.call("POST", "api/music/trying/keepplayed", {}); B.toast((r && r.words) || "Kept"); again(); } catch (err) { B.toast(B.say(err)); b.disabled = false; }
        });
      }
    }
  });

  // Music redesign 3 (part 4): Discover weekly and Release radar are songs that aren't on Benflix yet. Play plays
  // their 30 second previews one after another; the heart asks for a song.
  const catalogueMix = async (nav, mix) => {
    // Find new music (Ben's picks B3, B4, D5, D1): the same page, plus Listen live on radio stations and Ask for all on Missing hits
    const find = mix.group === "find";
    const missing = mix.key === "find-missing";
    B.page().innerHTML = B.top("Music", MUSIC) + `<div class="mpage" id="mpg"><div class="mhero"><div class="mhero-words"><div class="mkick">${find ? "FIND NEW MUSIC" : "MADE FOR YOU"}</div><h1>${esc(mix.name)}</h1><div class="dim">${esc(mix.line)}</div>
      <div class="mhero-btns"><button class="btn white" data-h="pv">${I("play")} Play previews</button><button class="btn" data-h="stop">${I("x")} Stop</button>${mix.live ? `<button class="btn" data-h="live">${I("play")} Listen live</button>` : ""}${missing ? `<button class="btn" data-h="all">${I("plus")} Ask for all</button>` : ""}</div></div></div>
      <p class="dim">Not on Glowfin yet. Hear 30 seconds of each, one after another, and press Ask for it on the ones you like.${B.me.admin ? "" : " Ben okays asks first."}</p>
      <div class="msongs" id="mcat">${B.spinner("list")}</div></div>`;
    B.wireTop();
    B.placeName = mix.name || "Music"; // V10: the where-am-I line names this mix
    $("#mpg").style.backgroundImage = "linear-gradient(rgba(108,74,190,.45), transparent 460px)";
    const got = await B.call("GET", `api/music/theme?key=${enc(mix.key)}`).catch(() => null);
    if (!B.alive(nav)) return;
    const list = (got && got.songs) || [];
    const box = $("#mcat");
    if (got && got.note) { const d = $(".mhero-words .dim"); if (d) d.textContent = `${mix.line} · ${got.note}`; }
    // ListenBrainz picks (B1): connect this profile with its token, or see who is connected
    if (mix.key === "find-listenbrainz") {
      const st = await B.call("GET", "api/music/listenbrainz").catch(() => null);
      if (!B.alive(nav)) return;
      const lbBox = document.createElement("div");
      lbBox.className = "wrap";
      lbBox.style.padding = "0 0 12px";
      lbBox.innerHTML = st && st.connected
        ? `<p class="dim">Connected as <b>${esc(st.user)}</b>. What you play goes to ListenBrainz, and up to 10 of these songs join your Discover weekly.</p><button class="btn" data-lb="off">${I("x")} Disconnect</button>`
        : `<p class="dim">ListenBrainz is a free site that learns from what you play and picks new songs for you every Monday. Make a free account at <a href="https://listenbrainz.org" target="_blank" rel="noopener">listenbrainz.org</a>, open <a href="https://listenbrainz.org/settings/" target="_blank" rel="noopener">listenbrainz.org/settings</a>, copy your User token and paste it here.</p>
          <div class="acts" style="justify-content:flex-start;gap:10px"><input id="lbtok" class="field" placeholder="Your ListenBrainz User token" style="min-width:320px" autocomplete="off"><button class="btn white" data-lb="on">${I("plus")} Connect</button></div>`;
      box.parentNode.insertBefore(lbBox, box);
      lbBox.addEventListener("click", async (e) => {
        const b = e.target.closest("[data-lb]"); if (!b) return;
        b.disabled = true;
        try {
          if (b.dataset.lb === "on") {
            const r = await B.call("POST", "api/music/listenbrainz", { token: ($("#lbtok").value || "").trim() });
            B.toast(`Connected to ListenBrainz as ${r.user}. Your plays go there from now on.`);
          } else {
            await B.call("POST", "api/music/listenbrainz/off", {});
            B.toast("ListenBrainz disconnected");
          }
          Object.keys(B.cache).filter((k) => k.startsWith("music-themes-")).forEach((k) => delete B.cache[k]);
          B.render();
        } catch (err) { b.disabled = false; B.toast(B.say(err)); }
      });
      if (!(st && st.connected)) { box.innerHTML = ""; return; }
    }
    // Listen live (and the other top buttons) work even when the list is empty or couldn't load
    const wireEmpty = () => $(".mhero-btns").addEventListener("click", (e) => {
      const b = e.target.closest("[data-h]"); if (!b) return;
      if (b.dataset.h === "live") {
        if (emptyLive) { emptyLive.pause(); emptyLive.src = ""; emptyLive = null; b.innerHTML = `${I("play")} Listen live`; return; }
        const m = B.music && B.music.audio;
        if (m && !m.paused) m.pause();
        emptyLive = new Audio(mix.live);
        B.previewLevel(emptyLive);
        emptyLive.play().catch(() => { if (emptyLive) { emptyLive.pause(); emptyLive.src = ""; emptyLive = null; } b.innerHTML = `${I("play")} Listen live`; B.toast("The station isn't answering right now. Try again in a minute."); });
        b.innerHTML = `${I("x")} Stop the radio`;
      } else if (b.dataset.h !== "stop") B.toast("There are no songs on this list right now.");
    });
    let emptyLive = null;
    if (!list.length) { wireEmpty(); B.onLeave(() => { if (emptyLive) { emptyLive.pause(); emptyLive.src = ""; emptyLive = null; } }); }
    if (!list.length && find) { box.innerHTML = `<p class="dim">${got ? "You have every song on this list already, or it isn't out yet. Look again another day." : "Couldn't load this list right now. Try again in a minute."}</p>`; return; }
    if (!list.length) { box.innerHTML = `<p class="dim">${mix.key === "release-radar" ? "No new songs from the artists you play this week. Follow a few artists to get more here." : "Play some more music and new picks show up here next Monday."}</p>`; return; }
    // Ben 2026-11-17: a clear Ask for it button (the heart that used to ask read like a Like)
    const askBtn = (x) => x.asked ? `<span class="sl">${esc(x.asked)}</span>` : `<button class="btn small white" data-mixask="${esc(String(x.id))}">${I("plus")} Ask for it</button>`;
    // Dislikes (Ben 2026-12-02): "Not for me" takes a song away and it's never suggested again
    box.innerHTML = list.map((x, i) => `<div class="srow"><span class="sn">${x.cover ? `<img class="sc" src="${esc(x.cover)}" alt="" loading="lazy" decoding="async">` : `<span class="sc"></span>`}</span><span class="st"><b>${esc(x.title)}</b><small>${esc([x.artist, x.album].filter(Boolean).join(" · "))}</small></span>${B.previewBtn(x.id)}<span data-slot>${askBtn(x)}</span><button class="btn small" data-nope="${esc(String(x.id))}" title="Never suggest this one again">${icon("dislike")} Not for me</button></div>`).join("");
    const waiting = () => list.filter((x) => !x.asked).map((x) => x.id);
    $(".mhero-btns").addEventListener("click", (e) => {
      const b = e.target.closest("[data-h]"); if (!b) return;
      if (b.dataset.h === "pv") { stopLive(); if (!waiting().length) return B.toast("You've asked for all of these already."); B.previewAll(waiting()); }
      if (b.dataset.h === "stop") { stopLive(); B.previewStop(); }
      if (b.dataset.h === "live") {
        if (live) { stopLive(); return; }
        B.previewStop();
        const m = B.music && B.music.audio;
        if (m && !m.paused) m.pause();
        live = new Audio(mix.live);
        B.previewLevel(live);
        live.play().catch(() => { stopLive(); B.toast("The station isn't answering right now. Try again in a minute."); });
        b.innerHTML = `${I("x")} Stop the radio`;
      }
      if (b.dataset.h === "all") askAll(b);
    });
    // D1: a station's live stream plays until Stop, Stop the radio or leaving the page
    let live = null;
    const stopLive = () => {
      if (!live) return;
      live.pause(); live.src = ""; live = null;
      const lb = $('[data-h="live"]'); if (lb) lb.innerHTML = `${I("play")} Listen live`;
    };
    B.onLeave(stopLive);
    // D5: Ask for all, every song on the list not asked for yet, one after another
    const askAll = async (btn) => {
      const left = list.filter((x) => !x.asked);
      if (!left.length) return B.toast("You've asked for all of these already.");
      btn.disabled = true;
      B.previewStop();
      let done = 0;
      for (const x of left) {
        try {
          const r = await B.call("POST", "api/music/request", { kind: "song", id: x.id });
          x.asked = (r && r.words) || "Asked for";
          done++;
          const slot = $(`[data-mixask="${CSS.escape(String(x.id))}"]`);
          if (slot) slot.parentNode.innerHTML = `<span class="sl">${esc(x.asked)}</span>`;
        } catch (err) { /* the rest still go ahead */ }
        if (!B.alive(nav)) return;
      }
      btn.disabled = false;
      B.toast(done === left.length ? `Asked for all ${done} songs` : `Asked for ${done} of ${left.length} songs. Try the rest again in a minute.`);
    };
    box.addEventListener("click", async (e) => {
      const n = e.target.closest("[data-nope]");
      if (n) {
        const x = list.find((y) => String(y.id) === n.dataset.nope); if (!x) return;
        B.previewStop();
        n.closest(".srow").remove();
        const i = list.indexOf(x); if (i >= 0) list.splice(i, 1);
        meSave("api/music/me/notforme", { artist: x.artist || "", title: x.title || "", on: true });
        return B.toast("Got it. That one won't be suggested again.");
      }
      // data-mixask, not data-ask: data-ask is the movie/show Ask panel's (requests.js), which opened a "(400)" panel here
      const b = e.target.closest("[data-mixask]"); if (!b || b.disabled) return;
      const x = list.find((y) => String(y.id) === b.dataset.mixask); if (!x) return;
      b.disabled = true;
      try {
        const r = await B.call("POST", "api/music/request", { kind: "song", id: x.id });
        x.asked = (r && r.words) || "Asked for";
        B.previewStop();
        b.parentNode.innerHTML = `<span class="sl">${esc(x.asked)}</span>`;
        B.toast(`${x.asked}: ${x.title}`);
      } catch (err) { b.disabled = false; B.toast(/\(\d{3}\)/.test((err && err.message) || "") || !(err && err.message) ? `Couldn't ask for ${x.title} right now. Try again in a minute.` : err.message); }
    });
  };

  // Every profile but Kids (Ben okays the others' asks): Songs to add under a themed playlist. Asking for one downloads it, and Tower puts it in this theme.
  const themeAdds = async (nav, mix) => {
    const box = $("#mbelow"); if (!box) return;
    box.innerHTML = `<h3 class="msub">Songs to add</h3><p class="dim">Looking for songs that fit...</p>`;
    const got = await B.call("GET", `api/music/theme?key=${enc(mix.key)}`).catch(() => null);
    if (!B.alive(nav)) return;
    const list = (got && got.songs) || [];
    if (!list.length) { box.innerHTML = ""; return; }
    const btn = (s) => s.asked ? `<span class="sl">${esc(s.asked)}</span>` : `<button class="btn small white" data-addsong="${esc(s.id)}">${I("plus")} Ask for it</button>`;
    box.innerHTML = `<h3 class="msub">Songs to add</h3><p class="dim">Songs that fit ${esc(mix.name)}. Ask for one and it joins this playlist once it's in.${B.me.admin ? "" : " Ben okays asks first."}</p>
      <div class="msongs">${list.map((s) => `<div class="srow"><span class="sn">${s.cover ? `<img class="sc" src="${esc(s.cover)}" alt="" loading="lazy" decoding="async">` : `<span class="sc"></span>`}</span><span class="st"><b>${esc(s.title)}</b><small>${esc(s.artist)}</small></span>${B.previewBtn(s.id)}<span data-slot="${esc(s.id)}">${btn(s)}</span></div>`).join("")}</div>`;
    box.addEventListener("click", async (e) => {
      const b = e.target.closest("[data-addsong]"); if (!b) return;
      b.disabled = true;
      try {
        const r = await B.call("POST", "api/music/request", { kind: "song", id: +b.dataset.addsong, theme: mix.key });
        B.previewStop();
        b.parentNode.innerHTML = `<span class="sl">${esc((r && r.words) || "Asked for")}</span>`;
      } catch (err) {
        b.disabled = false;
        B.toast((err && err.message) || "Couldn't ask for that song. Try again in a minute.");
      }
    });
  };

  // ---------- artist page (Music redesign 3, p3-artist) ----------
  // Big photo with the name across it and how many of their songs you have. Play, Shuffle, Follow, Artist radio,
  // More (Don't play this artist in my mixes). Popular = their top 5 worldwide (missing greyed with preview + Ask),
  // Your songs by them, Discography newest first (Albums / Singles, Not on Benflix tags), Fans also like.
  B.route(/^\/artist\/([\w-]+)/, async (m, nav) => {
    if (B.me.kids) return B.go("#/home"); // no music on Kids (like the TV and phone)
    const u = B.uid();
    const [ar, top, albums, count] = await Promise.all([
      B.get(`/Users/${u}/Items/${m[1]}`),
      items(`IncludeItemTypes=Audio&ArtistIds=${enc(m[1])}&SortBy=PlayCount,CommunityRating,SortName&SortOrder=Descending&Limit=10&${SONG_FIELDS}`),
      items(`IncludeItemTypes=MusicAlbum&AlbumArtistIds=${enc(m[1])}&SortBy=ProductionYear,SortName&SortOrder=Descending&Fields=ChildCount`),
      B.get(`/Items?UserId=${u}&IncludeItemTypes=Audio&Recursive=true&ArtistIds=${enc(m[1])}&Limit=0&EnableTotalRecordCount=true`).then((j) => j.TotalRecordCount || 0).catch(() => 0),
    ]);
    if (!B.alive(nav)) return;
    const full = albums.filter((a) => (a.ChildCount || 3) > 2), singles = albums.filter((a) => (a.ChildCount || 3) <= 2);
    let follow = !!(ar.UserData || {}).IsFavorite;
    const mine = await B.musicMe();
    let noMix = (mine.noartists || []).some((n) => n.toLowerCase() === (ar.Name || "").toLowerCase());
    const arPlace = { kind: "artist", id: ar.Id, name: ar.Name };
    const pic = cover(ar, 900);
    const counts = () => [count ? `${count} ${count === 1 ? "song" : "songs"} on Glowfin` : "", follow ? "Following" : ""].filter(Boolean).join(" · ");
    const yours = top.filter((x) => ((x.UserData || {}).PlayCount || 0) > 0).slice(0, 5);
    B.page().innerHTML = B.top("Music", MUSIC) + `<div class="mpage" id="mpg">
      <div class="martist" style="${pic ? `background-image:url('${pic}')` : ""}"><div class="martist-words"><div class="dim" id="mcounts">${esc(counts())}</div><h1>${esc(ar.Name)}</h1></div></div>
      <div class="mhero-btns"><button class="btn white" data-h="play">${I("play")} Play</button><button class="btn" data-h="shuffle">${icon("shuffle")} Shuffle</button>
        <button class="btn ${follow ? "on" : ""}" data-h="follow">${follow ? I("check") + " Following" : I("plus") + " Follow"}</button>
        <button class="btn" data-h="radio">${I("note")} Artist radio</button><button class="btn" data-h="more" aria-label="More">${I("more")}</button></div>
      <h3 class="msub">Popular</h3><div class="msongs" id="ms">${top.slice(0, 5).map((s, i) => songRow(s, i, { cover: true })).join("")}</div>
      <div id="myours"></div><div id="mdisc"></div><div id="mfans"></div></div>`;
    B.wireTop();
    B.placeName = ar.Name || "Music"; // V10: the where-am-I line names the artist, not "Music"
    tintTop(cover(ar, 120), $("#mpg"));
    let popular = top.slice(0, 5);
    let cat = null;
    wireSongs($("#ms"), popular, `${ar.Name}: popular`, ar.Id, null, arPlace);
    const allSongs = () => items(`IncludeItemTypes=Audio&ArtistIds=${enc(ar.Id)}&Limit=5000&${SONG_FIELDS}`);
    $(".mhero-btns").addEventListener("click", async (e) => {
      const b = e.target.closest("[data-h]"); if (!b) return;
      if (b.dataset.h === "play" || b.dataset.h === "shuffle") {
        const all = await allSongs().catch(() => top);
        if (!all.length) return B.toast(`No songs by ${ar.Name} on Glowfin yet.`);
        M.playList(all, 0, b.dataset.h === "shuffle", ar.Name, arPlace); M.sourceId = ar.Id; openNow();
      }
      if (b.dataset.h === "radio") {
        try {
          const j = await B.get(`/Items/${enc(ar.Id)}/InstantMix?UserId=${u}&Limit=60&${SONG_FIELDS}`);
          const list = ((j && j.Items) || []).filter((x) => x.Type === "Audio");
          if (!list.length) return B.toast("Couldn't start a radio for this artist yet.");
          M.playList(list, 0, false, `${ar.Name} radio`); M.sourceId = null; openNow();
        } catch (err) { B.toast("Couldn't start a radio for this artist. Try again in a minute."); }
      }
      if (b.dataset.h === "follow") {
        follow = !follow;
        await B.jf(follow ? "POST" : "DELETE", `/Users/${u}/FavoriteItems/${enc(ar.Id)}`);
        b.classList.toggle("on", follow);
        b.innerHTML = follow ? I("check") + " Following" : I("plus") + " Follow";
        $("#mcounts").textContent = counts();
        B.toast(follow ? `Following ${ar.Name}` : `Stopped following ${ar.Name}`);
      }
      if (b.dataset.h === "more") {
        const menu = [{ label: noMix ? `Play ${ar.Name} in my mixes again` : "Don't play this artist in my mixes", value: "nomix" }, { label: "Add all to Up next", value: "all" }];
        if (cat && cat.artist) menu.push({ label: `Ask for more by ${ar.Name}`, value: "ask" });
        B.dropdown(b, menu, null, async (v) => {
          if (v === "nomix") {
            noMix = !noMix;
            await meSave("api/music/me/noartist", { name: ar.Name, on: noMix });
            B.toast(noMix ? `${ar.Name} won't play in your mixes any more` : `${ar.Name} can play in your mixes again`);
          }
          if (v === "all") (await allSongs().catch(() => [])).forEach((x) => M.addToUpNext(x));
          if (v === "ask") B.go(`#/requests?tab=music&mopen=artist:${cat.artist.id}`);
        });
      }
    });
    setTimeout(() => { B.startOn($("[data-h=play]")); }, 30);
    if (yours.length) {
      $("#myours").innerHTML = `<h3 class="msub">Your songs by ${esc(ar.Name)}</h3><div class="msongs" id="myrs">${yours.map((s, i) => songRow(s, i, { cover: true })).join("")}</div>`;
      wireSongs($("#myrs"), yours, `${ar.Name}: your songs`, ar.Id, null, arPlace);
    }
    // Discography, Benflix's albums first while the catalogue answers
    const discHtml = (albumsHere, singlesHere, missA, missS, on) => {
      const card = (x) => x.Id ? albumCard(x) : `<a class="poster mnot" href="#/requests?tab=music&mopen=album:${esc(String(x.id))}" title="${esc(x.title)}"><div class="im" style="aspect-ratio:1;${x.cover ? `background-image:url('${esc(x.cover)}')` : ""}"><span class="mnot-tag">Not on Glowfin</span></div><div class="cap">${esc(x.title)}</div><div class="cap2">${esc(x.year || "")}</div></a>`;
      const year = (x) => +(x.ProductionYear || x.year || 0);
      const listA = albumsHere.concat(missA).sort((p, q) => year(q) - year(p)), listS = singlesHere.concat(missS).sort((p, q) => year(q) - year(p));
      if (!listA.length && !listS.length) return "";
      const showS = on === "singles" && listS.length || !listA.length;
      return `<h3 class="msub">Discography</h3>${listA.length && listS.length ? `<div class="mchips" id="mdchips"><button class="chip ${showS ? "" : "on"}" style="--accent:var(--music)" data-d="albums">Albums</button><button class="chip ${showS ? "on" : ""}" style="--accent:var(--music)" data-d="singles">Singles</button></div>` : ""}
        <div class="grid tp-grid">${(showS ? listS : listA).map(card).join("")}</div>`;
    };
    let missA = [], missS = [], dOn = "albums";
    const drawDisc = () => { $("#mdisc").innerHTML = discHtml(full, singles, missA, missS, dOn); };
    drawDisc();
    $("#mdisc").addEventListener("click", (e) => { const c = e.target.closest("[data-d]"); if (c) { dOn = c.dataset.d; drawDisc(); } });
    // The music catalogue (through Tower): Popular worldwide, the whole discography, Fans also like
    cat = await B.call("GET", `api/music/artistfind?name=${enc(ar.Name || "")}`).catch(() => null);
    if (!cat || !cat.artist || !B.alive(nav)) return;
    const all = await allSongs().catch(() => []);
    if (!B.alive(nav)) return;
    const byKey = {}; all.forEach((x) => { const k = songKey(x.Name); if (!byKey[k]) byKey[k] = x; });
    popular = [];
    const lines = (cat.songs || []).map((c) => { const have = byKey[songKey(c.title)]; if (have) popular.push(have); return have ? { have } : { c }; });
    if (lines.length) {
      const old = $("#ms"), fresh = document.createElement("div");
      fresh.className = "msongs"; fresh.id = "ms";
      fresh.innerHTML = lines.map((l, n) => (l.have ? songRow(l.have, popular.indexOf(l.have), { cover: true }) : ghostRow(l.c, n + 1, true))).join("");
      old.replaceWith(fresh);
      wireSongs(fresh, popular, `${ar.Name}: popular`, ar.Id, null, arPlace);
      wireGhosts(fresh);
    }
    const here = new Set(albums.map((a) => songKey(a.Name)));
    const miss = (cat.albums || []).filter((a) => !a.have && !here.has(songKey(a.title)));
    missS = miss.filter((a) => a.type === "single" || a.type === "ep" || (a.songs > 0 && a.songs <= 2));
    missA = miss.filter((a) => !missS.includes(a));
    drawDisc();
    const fans = cat.related || [];
    if (fans.length) {
      const local = await Promise.all(fans.slice(0, 12).map((a) => items(`searchTerm=${enc(a.name)}&IncludeItemTypes=MusicArtist&Limit=5`).then((l) => l.find((x) => (x.Name || "").toLowerCase() === a.name.toLowerCase())).catch(() => null)));
      if (!B.alive(nav)) return;
      const cards = fans.slice(0, 12).map((a, i) => ({ a, l: local[i] })).sort((p, q) => (p.l ? 0 : 1) - (q.l ? 0 : 1))
        .map(({ a, l }) => `<a class="poster" href="${l ? `#/artist/${l.Id}` : `#/requests?tab=music&mopen=artist:${esc(String(a.id))}`}" title="${esc(a.name)}"><div class="im" style="aspect-ratio:1;border-radius:50%;${a.picture ? `background-image:url('${esc(a.picture)}')` : ""}"></div><div class="cap">${esc(a.name)}</div><div class="cap2">${l ? "On Glowfin" : "None yet"}</div></a>`);
      $("#mfans").innerHTML = B.row("Fans also like", cards);
    }
  });

  // ---------- Up next (approved q-full) ----------
  B.route(/^\/upnext$/, async () => {
    const draw = () => {
      const now = M.current();
      const rest = M.queue.slice(M.index + 1).map((s, k) => ({ s, i: M.index + 1 + k }));
      const added = rest.filter((x) => M.added.has(x.s._key)), then = rest.filter((x) => !M.added.has(x.s._key)).slice(0, 100);
      const row = (x, mine) => `<div class="srow" data-q="${x.i}" draggable="true"><span class="sn"><span class="sc" style="background-image:url('${cover(x.s, 80)}')"></span></span><span class="st"><b>${esc(x.s.Name)}</b><small>${esc(artistOf(x.s))}</small></span><span class="sl">${len(x.s.RunTimeTicks)}</span>
        <button class="sm" data-up="${x.i}" title="Move up">${I("up")}</button><button class="sm" data-down="${x.i}" title="Move down">${I("down")}</button><button class="sm" data-rm="${x.i}" title="Take out">${I("x")}</button></div>`;
      B.page().innerHTML = B.top("Music", MUSIC) + `<div class="mpage"><h1 class="mtitle">Queue</h1>${rest.length ? `<p class="dim">${B.touchScreen() ? "Use the arrows to move a song." : "Drag a song to move it, or use the arrows."}</p>` : ""}
        ${now ? `<h3 class="msub">Now playing</h3><div class="msongs"><div class="srow now" data-open><span class="sn"><span class="bars"><i></i><i></i><i></i><i></i></span></span><span class="st"><b>${esc(now.Name)}</b><small>${esc(artistOf(now))}</small></span><span class="sl">${len(now.RunTimeTicks)}</span></div></div>` : B.emptyPage("note", "Nothing is playing", "Play a song or an album and what comes next shows up here.", '<a class="btn white" href="#/music">Go to Music</a>')}
        ${added.length ? `<h3 class="msub">Next in queue</h3><div class="msongs">${added.map((x) => row(x, true)).join("")}</div>` : ""}
        ${then.length ? `<h3 class="msub">${M.thenTitle ? "Next from: " + esc(M.thenTitle) : "Next from your music"}</h3><div class="msongs">${then.map((x) => row(x, false)).join("")}</div>` : now ? `<p class="dim">Nothing waiting. When this song ends, a mix like it starts by itself.</p>` : ""}
      </div>`;
      B.wireTop();
      B.placeName = "Queue";
      $(".mpage").onclick = onClick;
      // Drag and drop: a song dropped on another takes its place
      let from = null;
      $$(".srow[draggable]").forEach((r) => {
        r.addEventListener("dragstart", (e) => { from = +r.dataset.q; r.classList.add("dragging"); e.dataTransfer.effectAllowed = "move"; });
        r.addEventListener("dragend", () => r.classList.remove("dragging"));
        r.addEventListener("dragover", (e) => { e.preventDefault(); r.classList.add("dropto"); });
        r.addEventListener("dragleave", () => r.classList.remove("dropto"));
        r.addEventListener("drop", (e) => {
          e.preventDefault();
          const to = +r.dataset.q;
          if (from == null || from === to || to <= M.index) return;
          const [song] = M.queue.splice(from, 1); M.queue.splice(to, 0, song);
          from = null; draw();
        });
      });
    };
    const onClick = (e) => {
      const t = e.target.closest("[data-up],[data-down],[data-rm],[data-q],[data-open]");
      if (!t) return;
      if (t.dataset.open != null) return openNow();
      const i = +(t.dataset.up || t.dataset.down || t.dataset.rm || t.dataset.q);
      if (t.dataset.up && i > M.index + 1) { const [s] = M.queue.splice(i, 1); M.queue.splice(i - 1, 0, s); }
      else if (t.dataset.down && i < M.queue.length - 1) { const [s] = M.queue.splice(i, 1); M.queue.splice(i + 1, 0, s); }
      else if (t.dataset.rm) M.queue.splice(i, 1);
      else if (t.dataset.q) load(i);
      draw();
    };
    draw();
    const tick = () => { if (location.hash === "#/upnext") draw(); };
    audio.addEventListener("play", tick);
    B.onLeave(() => audio.removeEventListener("play", tick));
  });
})();
