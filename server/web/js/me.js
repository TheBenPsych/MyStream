/* Benflix web: My watching, Settings and Help and updates. Settings and Help work like the TV:
   list on the left, page on the right; choices pop out beside the row; saves straight away. */
"use strict";

// What this screen is called in a sentence: "on this phone"
const HERE = () => (B.phoneLayout() && B.touchScreen() ? "phone" : B.touchScreen() ? "tablet" : "computer");

// ---------- My watching ----------
// Full check 9D (Ben 2026-12-21): the big number and the bar agree now. Glowfin counts real playing time, and things
// watched before it started counting add their own length (the same sum the TV and phone app make).
B.watched = async (range, fields) => {
  const u = B.uid(), now = new Date();
  const from = range === "year" ? new Date(now.getFullYear(), 0, 1) : new Date(now.getFullYear(), now.getMonth(), 1);
  const [wt, played] = await Promise.all([
    B.watchTime().catch(() => ({ month: 0, byMonth: {}, since: null })),
    B.get(`/Items?userId=${u}&IncludeItemTypes=Movie,Episode&Recursive=true&Filters=IsPlayed&SortBy=DatePlayed&SortOrder=Descending&Limit=400&EnableTotalRecordCount=false&Fields=${fields || "SeriesId"}`).then((r) => r.Items || []),
  ]);
  const at = (x) => (x.UserData && x.UserData.LastPlayedDate ? Date.parse(x.UserData.LastPlayedDate) : 0);
  const length = (x) => (x.RunTimeTicks || 0) / B.TICKS;
  const items = played.filter((x) => at(x) >= from.getTime());
  const counted = range === "year" ? Object.entries(wt.byMonth).filter(([k]) => k.startsWith(String(now.getFullYear()))).reduce((n, [, v]) => n + v, 0) : wt.month;
  const before = items.filter((x) => !wt.since || at(x) < wt.since).reduce((n, x) => n + length(x), 0);
  const split = (type) => { const l = items.filter((x) => x.Type === type); return { n: l.length, secs: l.reduce((a, x) => a + length(x), 0) }; };
  return { secs: counted + before, items, played, films: split("Movie"), episodes: split("Episode") };
};
const plural = (n, word) => `${n} ${word}${n === 1 ? "" : "s"}`;
B.route(/^\/mine/, async (m, nav) => {
  const range = B.q("range") === "year" ? "year" : "month";
  B.page().innerHTML = B.top("My watching", null) + `<div class="wrap" id="mw">${B.spinner("rows")}</div>`;
  B.wireTop();
  const u = B.uid();
  const [w, liked] = await Promise.all([
    B.watched(range, "Genres,SeriesName,SeriesId").catch(() => null),
    B.get(`/Items?userId=${u}&IncludeItemTypes=Movie,Series&Recursive=true&Filters=Likes&Limit=30&Fields=${B.FIELDS}`).then((r) => B.keep(r.Items || [])).catch(() => []),
  ]);
  if (!B.alive(nav)) return;
  if (!w) { $("#mw").innerHTML = `<div class="note">Couldn't load what you've watched. Check the connection and open this page again.</div>`; return; }
  const top = (list) => { const n = {}; list.forEach((k) => { n[k] = (n[k] || 0) + 1; }); return (Object.entries(n).sort((a, b) => b[1] - a[1])[0] || [null])[0]; };
  const most = top(w.items.filter((x) => x.SeriesId).map((x) => x.SeriesId));
  const seen = new Set(), lately = [];
  w.played.forEach((x) => { const key = x.SeriesId || x.Id; if (!seen.has(key)) { seen.add(key); lately.push(x); } });
  const latelyItems = lately.slice(0, 20);
  const series = [...new Set([most, ...latelyItems.map((x) => x.SeriesId)].filter(Boolean))];
  const sItems = series.length ? await B.get(`/Items?userId=${u}&Ids=${series.join(",")}&Fields=${B.FIELDS}`).then((r) => B.keep(r.Items || [])).catch(() => []) : [];
  const byId = {}; sItems.forEach((s) => { byId[s.Id] = s; });
  if (!B.alive(nav)) return;
  // Episodes often have no genres of their own, so they count as their show's
  const genre = top(w.items.flatMap((x) => ((x.Genres || []).length ? x.Genres : (byId[x.SeriesId] || {}).Genres || [])));
  const mostName = most && ((byId[most] || {}).Name || (w.items.find((x) => x.SeriesId === most) || {}).SeriesName);
  const sum = w.films.secs + w.episodes.secs;
  const part = (cls, x, word) => (x.n ? `<span><i class="${cls}"></i>${plural(x.n, word)}</span>` : "");
  $("#mw").innerHTML = `<div class="mw-head">
      <div><div class="dim">${range === "month" ? "This month" : "This year"}</div><h1 class="bigweek">${w.secs < 60 ? "Nothing yet" : esc(B.hm(w.secs))}</h1></div>
      <div class="row"><a class="chip ${range === "month" ? "on" : ""}" href="#/mine?range=month">This month</a><a class="chip ${range === "year" ? "on" : ""}" href="#/mine?range=year">This year</a></div></div>
    ${sum ? `<div class="doorbar">${w.films.secs ? `<i class="mw-f" style="flex:${w.films.secs}"></i>` : ""}${w.episodes.secs ? `<i class="mw-e" style="flex:${w.episodes.secs}"></i>` : ""}</div>
    <div class="legend">${part("mw-f", w.films, "movie")}${part("mw-e", w.episodes, "episode")}</div>` : ""}
    ${mostName || genre ? `<div class="tiles mw-tiles">
      ${mostName ? `<a class="tile" href="#/show/${esc(most)}"><div class="k">Most watched</div><div class="v">${esc(mostName)}</div></a>` : ""}
      ${genre ? `<div class="tile"><div class="k">Top genre</div><div class="v">${esc(genre)}</div></div>` : ""}
    </div>` : ""}
    <div class="mw-foot"><a class="btn small" href="#/history">Watch history</a><span class="dim">Counts every TV, phone and browser where you watch Glowfin.</span></div></div>
    <div class="rows">${B.row("Watched lately", latelyItems.map((x) => B.posterCard(byId[x.SeriesId] || x)))}${B.row("You liked", liked.map((x) => B.posterCard(x)))}</div>`;
});

// ---------- Watch history (2026-11-21): everything watched, newest first, with Remove (not for Kids) ----------
// Full check 9E (Ben 2026-12-21): under a heading for each day, the whole line opens the title, Remove can be undone,
// and older things load at the bottom instead of the list stopping at 300.
B.route(/^\/history/, async (m, nav) => {
  B.page().innerHTML = B.top("Watch history", null) + `<div class="wrap" id="wh">${B.spinner("list")}</div>`;
  B.wireTop();
  const u = B.uid(), STEP = 100;
  let at = 0, lastDay = "";
  const load = () => B.get(`/Items?userId=${u}&IncludeItemTypes=Movie,Episode&Recursive=true&Filters=IsPlayed&SortBy=DatePlayed&SortOrder=Descending&StartIndex=${at}&Limit=${STEP}&EnableTotalRecordCount=false&Fields=SeriesName,SeriesId,ParentIndexNumber,IndexNumber,ProductionYear&EnableUserData=true`).then((r) => B.keep(r.Items || []));
  const first = await load().catch(() => null);
  if (!B.alive(nav)) return;
  const box = $("#wh");
  if (!first) { box.innerHTML = `<div class="note">Couldn't load your history. Check the connection and open this page again.</div>`; return; }
  if (!first.length) { box.innerHTML = B.emptyPage("chart", "Nothing watched yet", "Whatever you finish shows up here.", `<a class="btn white" href="#/movies">Go to Movies</a>`); return; }
  const kids = !!B.me.kids;
  const dayName = (d) => {
    const today = new Date(), ago = Math.round((new Date(today.getFullYear(), today.getMonth(), today.getDate()) - new Date(d.getFullYear(), d.getMonth(), d.getDate())) / 86400000);
    return ago === 0 ? "Today" : ago === 1 ? "Yesterday" : d.toLocaleDateString([], { weekday: "long", month: "long", day: "numeric", year: d.getFullYear() === today.getFullYear() ? undefined : "numeric" });
  };
  const line = (x) => {
    const ep = x.Type === "Episode";
    const when = x.UserData && x.UserData.LastPlayedDate ? new Date(x.UserData.LastPlayedDate) : null;
    const day = when ? dayName(when) : "Some time ago";
    const head = day === lastDay ? "" : `<h3 class="wh-day">${esc(day)}</h3>`;
    lastDay = day;
    return `${head}<div class="wh-row"><a class="wh-open" href="#/${ep ? `show/${esc(x.SeriesId)}?ep=${esc(x.Id)}` : `movie/${esc(x.Id)}`}">
        <span class="wh-pic" style="background-image:url('${B.poster(x, 200)}')"></span>
        <span class="wh-tx"><b>${esc(ep ? x.SeriesName || x.Name : x.Name)}</b><small>${esc(ep ? `S${x.ParentIndexNumber || 0} E${x.IndexNumber || 0} · ${x.Name}` : x.ProductionYear || "Movie")}</small></span>
        ${when ? `<span class="wh-at">${esc(B.clock(when))}</span>` : ""}</a>${kids ? "" : `<button type="button" class="wh-x" data-hx="${esc(x.Id)}" data-at="${esc((x.UserData || {}).LastPlayedDate || "")}">Remove</button>`}</div>`;
  };
  const more = (n) => (n < STEP ? "" : `<button type="button" class="btn" id="whMore">Show older</button>`);
  at = first.length;
  box.innerHTML = `${kids ? "" : `<p class="dim wh-say">Remove takes one off and marks it as not watched.</p>`}<div id="whList">${first.map(line).join("")}</div><div id="whEnd">${more(first.length)}</div>`;
  box.onclick = (e) => {
    if (e.target.closest("#whMore")) {
      return void B.busy(e.target.closest("#whMore"), async () => {
        const next = await load();
        if (!B.alive(nav)) return "";
        at += next.length;
        $("#whList").insertAdjacentHTML("beforeend", next.map(line).join(""));
        $("#whEnd").innerHTML = more(next.length);
        return "";
      });
    }
    const b = e.target.closest("[data-hx]");
    if (!b) return;
    const id = b.dataset.hx, row = b.closest(".wh-row"), undo = row.classList.contains("off");
    B.busy(b, async () => {
      if (undo) {
        const when = b.dataset.at ? `&datePlayed=${enc(b.dataset.at)}` : "";
        await B.jf("POST", `/UserPlayedItems/${id}?userId=${u}${when}`).catch(() => B.jf("POST", `/Users/${u}/PlayedItems/${id}${when.replace("&", "?")}`));
      } else await B.jf("DELETE", `/UserPlayedItems/${id}?userId=${u}`).catch(() => B.jf("DELETE", `/Users/${u}/PlayedItems/${id}`));
      at += undo ? 1 : -1; // the list on Tower is one longer or shorter now, so "Show older" goes on in the right place
      row.classList.toggle("off", !undo);
      b.textContent = undo ? "Remove" : "Undo";
      return undo ? "Back in your history." : "Taken off. Press Undo to put it back.";
    });
  };
});

// ---------- Settings ----------
// New UI 5 (Ben 2026-12-21, "Yes to all"): one page. The box to find a setting, the five that get changed most, then
// every group folded with how many things it holds. [n] = things inside, [line] = where they are kept
const GROUPS = [
  { id: "you", label: "You", icon: "user", n: 3, line: "Follows you on every TV, phone and browser", hint: "Your picture and password" },
  { id: "watching", label: "Watching", icon: "play", n: 5, line: "", hint: "Subtitles, languages, next episode, skip intros" },
  { id: "picture", label: "Picture and sound", icon: "tv", n: 3, line: "Only in this browser", hint: "Video quality, music bars, fade between songs" },
  { id: "look", label: "Look", icon: "look", n: 2, line: "", hint: "Theme and text size" },
  { id: "family", label: "Family", icon: "people", n: 2, line: "", hint: "People, their limits, what Kids watched", adminOnly: true },
  { id: "devices", label: "Phones and TVs", icon: "phone", n: 1, line: "", hint: "Sign in a TV or phone with a code" },
  { id: "install", label: "Install Glowfin", icon: "dl", n: 1, line: "", hint: "Its own icon and window" },
  { id: "help", label: "Help", icon: "help", n: 5, line: "", hint: "How to use Glowfin and what's new" },
  { id: "behind", label: "Behind the scenes", icon: "gear", n: 2, line: "Main profile only", hint: "For fixing things", adminOnly: true },
];
// The groups that are open stay open while you change things, and the person's own choices are read once
const setOpen = new Set();
let setMe = null;
// Full check 9B (Ben 2026-12-21): a phone shows Help as a list first, and one page at a time after it,
// like the phone app. The old line of tabs ran off the side, so the open one was often out of sight.
const phoneList = (base, list) => `<div class="mo-list setlist">${list.map((x) => `<a class="mo-row" href="#/${base}/${x.id}">${B.I(x.icon)}<span><b>${esc(x.label)}</b>${x.hint ? `<small>${esc(x.hint)}</small>` : ""}</span>${B.I("right")}</a>`).join("")}</div>`;
const setHead = (t) => `<h3 class="sethead">${esc(t)}</h3>`;
// Glowfin (S1): the setting's name, its current choice in aqua on the right, and one explaining line while it's lit
const setRow = (t, s, control, id) => `<div class="setrow" data-title="${esc(t)}" ${id ? `id="${id}"` : ""}><div class="grow"><div class="t">${esc(t)}</div>${s ? `<div class="s">${esc(s)}</div>` : ""}</div>${control}</div>`;
// Choices open in the small list on the right (like the TV), and save straight away
const pickFrom = (b, options, current, onPick) => {
  const row = b.closest(".setrow");
  B.dropdown(b, options, current, onPick, { side: true, title: row ? row.dataset.title : "" });
};
const valBtn = (key, label) => `<button class="valbtn${label === "On" ? " on" : ""}" data-pick="${esc(key)}">${esc(label)}</button>`;
B.route(/^\/settings(?:\/(\w+))?/, async (m, nav) => {
  if (B.me.kids) return B.go("#/home");
  const groups = GROUPS.filter((g) => !g.adminOnly || B.me.admin);
  const landed = groups.find((x) => x.id === m[1]);
  if (landed) setOpen.add(landed.id);
  // Light Trails (Ben 2026-12-23): on a wide screen the groups are on the left and everything is open in one list
  const board = !B.phoneLayout() && !B.touchScreen() && innerWidth > 900;
  B.page().innerHTML = B.top("Settings", null, { solid: true }) + `<div class="setone${board ? " setboard" : ""}">${board ? `<nav class="ak-groups" aria-label="Groups"><button type="button" data-to="most">Most used</button>${groups.map((x) => `<button type="button" data-to="${x.id}">${esc(x.label)}<i>${x.n}</i></button>`).join("")}</nav><div class="setlist1">` : ""}
    <input class="field navsearch" id="setSearch" type="search" placeholder="Find a setting" aria-label="Find a setting" autocomplete="off"><div class="find-hits" id="findHits"></div>
    <div id="setAll"><h3 class="sethead" data-g="most">You change these most</h3><div id="setMost"></div>
      ${board ? "" : `<h3 class="sethead">Everything else</h3>`}
      ${groups.map((x) => `<section class="foldbox" data-g="${x.id}">${board ? `<h3 class="sethead">${esc(x.label)}</h3>` : ""}<button type="button" class="foldhead" aria-expanded="false">${B.I(x.icon)}<span class="nm">${esc(x.label)}<small>${esc(x.hint)}</small></span><span class="n">${x.n}</span>${B.I("down")}</button><div class="foldin" hidden></div></section>`).join("")}</div>${board ? "</div>" : ""}</div>`;
  B.wireTop();
  // Approved ss-family + ss-q-find: "Find a setting" lists matches as you type. For Ben it also finds Server tools.
  // Full check 9C (Ben 2026-12-21): each match says which group it is in and lands on its own line, and Server tools
  // come from the Server page's own list, so a new tool can always be found here too.
  const FIND = [
    ["Subtitles", "subtitle captions words", "watching"], ["Subtitle language", "subtitle language english", "watching"], ["Audio language", "audio language dub", "watching"],
    ["Play the next episode by itself", "autoplay next episode", "watching"], ["Skip intros and credits by themselves", "skip intro credits", "watching"],
    ["Quality", "quality picture slow", "picture"], ["Song wave", "song wave music bars sound", "picture"], ["Fade between songs", "fade songs music gapless sound", "picture"],
    ["Theme", "theme colours colors look dark", "look"], ["Text size", "text size bigger zoom", "look"], ["Password", "password", "you"], ["Profile picture", "picture photo avatar", "you"],
    ["Sign in a TV or phone", "code quick connect sign in tv phone", "devices"], ["Install Glowfin", "install app", "install"], ["Help and updates", "help update how new", "help"],
    ["People and their limits", "people family kids limits", "family"], ["What Kids watched", "kids watched", "family"], ["Reset this browser", "reset behind", "behind"],
  ].map(([label, words, id]) => ({ label, words, group: groups.find((x) => x.id === id), hash: `#/settings/${id}?row=${enc(label)}` })).filter((f) => f.group);
  const findHits = (t) => (t.length < 2 ? [] : FIND.map((f) => Object.assign({ place: f.group.label }, f)).concat(B.me.admin && B.serverPages ? B.serverPages() : [])
    .filter((f) => f.label.toLowerCase().includes(t) || f.words.split(" ").some((w) => w.startsWith(t))).slice(0, 8));
  if ($("#setSearch")) {
    $("#setSearch").oninput = (e) => {
      const t = e.target.value.trim().toLowerCase();
      $("#setAll").hidden = t.length > 1;
      $("#findHits").innerHTML = findHits(t).map((f) => `<a href="${esc(f.hash)}"><span>${esc(f.label)}</span><small>${esc(f.place)}</small></a>`).join("") || (t.length > 1 ? `<div class="dim none">Nothing by that name</div>` : "");
    };
    $("#setSearch").onkeydown = (e) => {
      if (e.key !== "Enter") return;
      const hit = findHits(e.target.value.trim().toLowerCase())[0];
      if (hit) B.go(hit.hash); else B.toast("No setting by that name.");
    };
  }
  const ws = B.webSettings();
  // ---------- the choices ----------
  const subModes = [["Default", "Only for other languages"], ["Always", "Always"], ["OnlyForced", "Only signs and songs"], ["None", "Off"]];
  const langs = [["", "The original language"], ["eng", "English"], ["jpn", "Japanese"], ["spa", "Spanish"], ["fre", "French"], ["ger", "German"], ["kor", "Korean"]];
  // Subtitles are English unless someone picks another language
  const subLangs = langs.slice(1);
  const qualities = [["auto", "Best (no limit)"], ["1080", "1080p"], ["720", "720p"], ["480", "480p (slow internet)"]];
  const label = (list, v) => (list.find((x) => x[0] === v) || list[0])[1];
  const cfg = () => (setMe && setMe.id === B.uid() ? setMe.cfg : null);
  // Kept with your profile on Tower: read when the page opens, "…" until then
  const mine = (key, words) => valBtn(key, cfg() ? words(cfg()) : "…");
  const size = ws.textSize || 100;
  const ROW = {
    subMode: () => setRow("Subtitles", "When subtitles turn on by themselves.", mine("subMode", (c) => label(subModes, c.SubtitleMode || "Default"))),
    subLang: () => setRow("Subtitle language", "", mine("subLang", (c) => label(subLangs, c.SubtitleLanguagePreference || "eng"))),
    audioLang: () => setRow("Audio language", "", mine("audioLang", (c) => label(langs, c.AudioLanguagePreference || ""))),
    autoplay: () => setRow("Play the next episode by itself", "When an episode ends, the next one starts.", valBtn("autoplay", ws.autoplay === false ? "Off" : "On")),
    autoskip: () => setRow("Skip intros and credits by themselves", "Otherwise a Skip button shows. You can also pick this for one show in the player.", valBtn("autoskip", ws.autoskip ? "On" : "Off")),
    quality: () => setRow("Quality", "Lower it if videos keep stopping to load.", valBtn("quality", label(qualities, ws.quality || "auto"))),
    musicBars: () => setRow("Song wave", "Now playing shows the song as a wave of light. Off = a plain line.", valBtn("musicBars", ws.musicBarsOff ? "Off" : "On")),
    musicFade: () => setRow("Fade between songs", "Songs fade into each other. Songs of one album still play straight on.", valBtn("musicFade", ws.musicFadeOn ? "On" : "Off")),
    theme: () => setRow("Theme", "The colours of Glowfin.", valBtn("theme", (B.THEMES.find((t) => t.value === B.theme()) || B.THEMES[0]).label)),
    // Glass theme upgrade (Ben 2026-12-12, D5): what shows behind the glass (only on the Glass theme)
    glass: () => (B.theme() === "glass" ? setRow("Glass colour", "What shows behind the glass in this browser.", valBtn("glasscolour", (B.GLASS_COLOURS.find((t) => t.value === B.glassColour()) || B.GLASS_COLOURS[0]).label)) : ""),
    menuNames: () => (B.touchScreen() ? "" : setRow("Side menu names", "Off shows only the icons, and the names when you go into the menu.", valBtn("menuNames", ws.menuNames ? "On" : "Off"))),
    textSize: () => setRow("Text size", "Makes everything in Glowfin bigger or smaller.", `<div class="stepper"><button data-step="-10"${size <= 80 ? " disabled" : ""}>−</button><span>${size}%</span><button data-step="10"${size >= 150 ? " disabled" : ""}>+</button></div>`),
  };
  const page = $(".setone");
  page.addEventListener("click", (e) => {
    const b = e.target.closest("[data-pick]"), step = e.target.closest("[data-step]");
    if (step) { B.setWebSetting("textSize", Math.max(80, Math.min(150, size + +step.dataset.step))); B.applyLook(); return B.render(); }
    if (!b) return;
    const k = b.dataset.pick, opts = (list) => list.map(([value, l]) => ({ value, label: l }));
    const keep = (key, v) => { B.setWebSetting(key, v); B.render(); };
    if (k === "autoplay") keep("autoplay", ws.autoplay === false);
    if (k === "autoskip") keep("autoskip", !ws.autoskip);
    if (k === "musicBars") keep("musicBarsOff", !ws.musicBarsOff);
    if (k === "musicFade") keep("musicFadeOn", !ws.musicFadeOn);
    if (k === "menuNames") keep("menuNames", !ws.menuNames);
    if (k === "quality") pickFrom(b, opts(qualities), ws.quality || "auto", (v) => keep("quality", v));
    if (k === "theme") pickFrom(b, B.THEMES, B.theme(), (v) => { B.setTheme(v); B.render(); });
    if (k === "glasscolour") pickFrom(b, B.GLASS_COLOURS, B.glassColour(), (v) => { B.setGlassColour(v); B.render(); });
    const c = cfg();
    if (!c) return;
    const saveCfg = (change) => B.busy(null, async () => {
      const next = Object.assign({}, c); change(next);
      await B.jf("POST", `/Users/Configuration?userId=${B.uid()}`, next).catch(() => B.jf("POST", `/Users/${B.uid()}/Configuration`, next));
      setMe.cfg = next; B.render();
    });
    if (k === "subMode") pickFrom(b, opts(subModes), c.SubtitleMode || "Default", (v) => saveCfg((x) => { x.SubtitleMode = v; }));
    if (k === "subLang") pickFrom(b, opts(subLangs), c.SubtitleLanguagePreference || "eng", (v) => saveCfg((x) => { x.SubtitleLanguagePreference = v; }));
    if (k === "audioLang") pickFrom(b, opts(langs), c.AudioLanguagePreference || "", (v) => saveCfg((x) => { x.AudioLanguagePreference = v; x.PlayDefaultAudioTrack = !v; }));
  });
  // ---------- what is inside each group ----------
  const fill = (g, sp) => {
    if (g.id === "you") {
      sp.innerHTML = `<div class="row" style="gap:18px;margin-bottom:18px">${B.picHtml(B.me, "setpic", 220)}<div><div style="font-size:24px;font-weight:800">${esc(B.me.name)}</div><div class="dim">${B.me.admin ? "Main profile" : "Profile"}</div></div></div>
        ${setRow("Profile picture", `Pick a picture from this ${HERE()}. It shows on every TV and phone.`, `<label class="valbtn" style="display:inline-block;cursor:pointer">Change<input type="file" accept="image/*" id="picFile" hidden></label>`)}
        ${setRow("Password", "Change the password you sign in with.", `<button class="valbtn" id="pwBtn">Change</button>`)}
        <h3 style="margin-top:22px;margin-bottom:4px">Pick your picture</h3>
        <p class="dim" style="margin-top:0;margin-bottom:0">Press one to save it. It shows on every TV and phone.</p>
        <div class="picpick" id="picPick">${B.PIC_GROUPS.map((group) => `<h4>${esc(group.title)}</h4><div class="picgrid">${group.pics.map(([, key, title]) => `<button type="button" class="picbtn" data-pick="${key}"><span>${B.drawnPic(key)}</span>${esc(title)}</button>`).join("")}</div>`).join("")}</div>`;
      // The TV and phone app shows the picture by its number (null = the photo on the account)
      const tellApp = (number) => B.savePrefs((c) => { c["benflix.avatar"] = String(number == null ? -1 : number); }).catch(() => {});
      // The 56 Glowfin pictures: the one you press is saved to your account
      document.getElementById("picPick").onclick = (e) => {
        const b = e.target.closest("[data-pick]"); if (!b) return;
        B.busy(null, async () => {
          // Jellyfin takes the picture as base64 text
          const pic = await fetch(B.drawnSrc(b.dataset.pick));
          if (!pic.ok) throw new Error("Couldn't save that picture. Try again in a moment.");
          const blob = await pic.blob();
          const b64 = await new Promise((done, bad) => { const r = new FileReader(); r.onload = () => done(String(r.result).split(",")[1]); r.onerror = bad; r.readAsDataURL(blob); });
          const res = await fetch(`api/web/jf/Users/${B.uid()}/Images/Primary`, { method: "POST", headers: { "X-Benflix-Token": B.me.token, "X-Benflix-Device": B.me.device, "Content-Type": "image/jpeg" }, body: b64 });
          if (!res.ok) throw new Error("Couldn't save that picture. Try again in a moment.");
          await tellApp(B.picNumber(b.dataset.pick));
          const me = await B.get(`/Users/${B.uid()}`);
          B.me.image = me.PrimaryImageTag; B.addProfile(B.me); B.render();
          return "New picture saved.";
        });
      };
      $("#picFile").onchange = (e) => {
        const f = e.target.files[0]; if (!f) return;
        const r = new FileReader();
        r.onload = () => B.busy(null, async () => {
          // Jellyfin takes the picture as base64 text
          const b64 = String(r.result).split(",")[1];
          const res = await fetch(`api/web/jf/Users/${B.uid()}/Images/Primary`, { method: "POST", headers: { "X-Benflix-Token": B.me.token, "X-Benflix-Device": B.me.device, "Content-Type": f.type || "image/png" }, body: b64 });
          if (!res.ok) throw new Error("Couldn't save that picture (it may be too big; try one under 700 KB).");
          await tellApp(null);
          const me = await B.get(`/Users/${B.uid()}`);
          B.me.image = me.PrimaryImageTag; B.addProfile(B.me); B.render();
          return "New picture saved.";
        });
        r.readAsDataURL(f);
      };
      $("#pwBtn").onclick = async () => {
        const cur = await B.askText("Your current password", "", "", { password: true, ok: "Next" }); if (cur == null) return;
        const nw = await B.askText("Your new password", "", "", { password: true, ok: "Save" }); if (nw == null) return;
        B.busy(null, async () => { await B.jf("POST", `/Users/Password?userId=${B.uid()}`, { CurrentPw: cur, NewPw: nw }).catch(() => B.jf("POST", `/Users/${B.uid()}/Password`, { CurrentPw: cur, NewPw: nw })); return "Password changed."; });
      };
    }
    // Full check 9F (Ben 2026-12-21): the page said everything here follows you, but the last two are kept in this browser
    if (g.id === "watching") sp.innerHTML = setHead("Follows you on every TV, phone and browser") + ROW.subMode() + ROW.subLang() + ROW.audioLang() + setHead("Only in this browser") + ROW.autoplay() + ROW.autoskip();
    if (g.id === "picture") sp.innerHTML = ROW.quality() + ROW.musicBars() + ROW.musicFade();
    if (g.id === "look") sp.innerHTML = setHead("Follows you on every TV, phone and browser") + ROW.theme() + setHead("Only in this browser") + ROW.glass() + ROW.menuNames() + ROW.textSize();
    if (g.id === "family") {
      sp.innerHTML = setRow("People and their limits", "Add people, set screens, libraries and passwords.", `<a class="valbtn" href="#/server/people/people">Open</a>`)
        + setRow("What Kids watched", "On the Server page: open Kids under People.", `<a class="valbtn" href="#/server/watching/now">Open</a>`);
    }
    if (g.id === "devices") {
      sp.innerHTML = `<p class="dim">The TV or phone you want to sign in shows a square and a 6-digit code on its sign-in page. Point a phone's camera at the square, or type the code here.</p>
        <form id="qcf" class="row qcf"><input class="field" id="qcCode" maxlength="6" inputmode="numeric" autocomplete="one-time-code" placeholder="Code" aria-label="The 6-digit code"><button class="btn white big">Sign it in</button></form>`;
      $("#qcf").onsubmit = (e) => { e.preventDefault(); const c = $("#qcCode").value.trim().toUpperCase(); if (!c) { $("#qcCode").focus(); return B.toast("Type the 6-digit code from the TV or phone first."); } B.busy(null, async () => { await B.jf("POST", `/QuickConnect/Authorize?code=${enc(c)}&userId=${B.uid()}`); $("#qcCode").value = ""; return "Done. That TV or phone is signing in as " + B.me.name + "."; }); };
    }
    if (g.id === "install") {
      sp.innerHTML = setRow(`Install Glowfin on this ${HERE()}`, B.installLine(), `<button class="valbtn" id="installBtn">${B.installed() ? "Installed" : "Install"}</button>`);
      $("#installBtn").onclick = () => B.install();
    }
    if (g.id === "help") sp.innerHTML = setRow("Help and updates", "Everything in one place.", `<a class="valbtn" href="#/help">Open</a>`)
      + HELP.filter((h) => /^(how|qa|new|report)$/.test(h.id)).map((h) => setRow(h.label, h.hint, `<a class="valbtn" href="#/help/${h.id}">Open</a>`)).join("");
    if (g.id === "behind") {
      sp.innerHTML = `<div class="warnbox">These are for fixing things. Changing them can make Glowfin act oddly in this browser.</div>
        ${setRow("Get the newest web version now", "Normally Tower checks every hour by itself.", `<a class="valbtn" href="#/server/tools/webversion">Open</a>`)}
        ${setRow("Reset this browser", "Forgets every profile and setting saved in this browser. Nothing on Tower changes.", `<button class="valbtn" id="resetAll">Reset</button>`)}`;
      $("#resetAll").onclick = async () => {
        if (!(await B.ask("Reset Glowfin in this browser?", "Everyone will need to sign in again here.", "Reset"))) return;
        try { Object.keys(localStorage).filter((k) => /^(benflix|glowfin|gf[._-]|bf[._-]|wh_)/.test(k)).forEach((k) => localStorage.removeItem(k)); sessionStorage.clear(); } catch (e) {}
        location.hash = "#/signin"; location.reload();
      };
    }
  };
  const draw = () => {
    $("#setMost").innerHTML = ROW.subMode() + ROW.quality() + ROW.autoplay() + ROW.autoskip() + ROW.textSize();
    $$(".foldbox", page).forEach((box) => {
      const g = groups.find((x) => x.id === box.dataset.g), body = $(".foldin", box), open = board || setOpen.has(g.id);
      box.classList.toggle("open", open); body.hidden = !open; $(".foldhead", box).setAttribute("aria-expanded", String(open));
      if (!open) { body.innerHTML = ""; return; }
      fill(g, body);
      // (the 56 pictures would push every other setting off the page, so they open from their own line)
      const pics = board && $("#picPick", body);
      if (pics) {
        pics.previousElementSibling.remove(); pics.previousElementSibling.remove();
        pics.hidden = true;
        pics.insertAdjacentHTML("beforebegin", setRow("Glowfin pictures", "Press one to save it. It shows on every TV and phone.", `<button type="button" class="valbtn" id="picShow">Show</button>`));
        $("#picShow").onclick = (e) => { pics.hidden = !pics.hidden; e.currentTarget.textContent = pics.hidden ? "Show" : "Hide"; };
      }
      if (g.line) body.insertAdjacentHTML("afterbegin", `<div class="group-line">${esc(g.line)}</div>`);
    });
  };
  page.addEventListener("click", (e) => {
    const h = e.target.closest(".foldhead"); if (!h) return;
    const id = h.parentElement.dataset.g;
    if (setOpen.has(id)) setOpen.delete(id); else setOpen.add(id);
    draw();
  });
  draw();
  if (board) {
    const names = $$("[data-to]", page), spot = (id) => page.querySelector(`[data-g="${id}"]`);
    page.querySelector(".ak-groups").onclick = (e) => { const b = e.target.closest("[data-to]"); if (b) spot(b.dataset.to).scrollIntoView({ block: "start" }); };
    // The lit name is the last group whose top has passed the top of the window (the last one at the very bottom)
    const light = () => {
      if (!page.isConnected) return;
      const end = scrollY + innerHeight >= document.documentElement.scrollHeight - 4;
      const on = end && scrollY > 0 ? names[names.length - 1] : names.filter((b) => spot(b.dataset.to).getBoundingClientRect().top < 160).pop() || names[0];
      names.forEach((b) => b.classList.toggle("on", b === on));
    };
    addEventListener("scroll", light, { passive: true });
    B.onLeave(() => removeEventListener("scroll", light));
    light();
  }
  if (!cfg()) {
    const id = B.uid(), me = await B.get(`/Users/${id}`).catch(() => null);
    if (!B.alive(nav)) return;
    if (me) { setMe = { id, cfg: me.Configuration || {} }; draw(); }
  }
  // Coming from "Find a setting" or a link to one group: it comes into view, and its line lights up for a moment
  if (landed) {
    const box = page.querySelector(`[data-g="${landed.id}"]`), want = B.q("row"), row = want && $$(".setrow", box).find((x) => x.dataset.title === want);
    if (row) { row.scrollIntoView({ block: "center" }); row.classList.add("found"); setTimeout(() => row.classList.remove("found"), 2200); } else box.scrollIntoView({ block: "start" });
  }
});
// Text size (Settings > Look) zooms the whole page in this browser
B.applyLook = () => { const w = B.me ? B.webSettings() : {}; const s = w.textSize || 100; document.body.style.zoom = s === 100 ? "" : s / 100; B.kidsLook(); B.themeLook(); };
// Themes (Ben 2026-11-27): the same short names the TV and phone app saves ("glowfin", "sunset"), kept on the
// person's account under "glowfin.theme" so a pick made here shows up there and the other way round.
// Calm redesign (Ben 2026-12-02): calm black is Glowfin's own look now; the earlier night blue stays as "Night blue"
// Calm D2 (Ben 2026-12-02): Dark is retired (calm Glowfin is black now); anyone on Dark shows as Glowfin
B.GLASS_COLOURS = [{ value: "picture", label: "From the picture" }, { value: "sea", label: "Deep sea always" }, { value: "off", label: "Off (plain black)" }];
B.THEMES = [{ value: "glowfin", label: "Glowfin" }, { value: "nightblue", label: "Night blue" }, { value: "sunset", label: "Sunset" }, { value: "ocean", label: "Ocean" }, { value: "berry", label: "Berry" }, { value: "slate", label: "Slate" }, { value: "classic", label: "Classic" }, { value: "marquee", label: "Marquee" }, { value: "neon", label: "Neon" }, { value: "glass", label: "Glass" }];
B.theme = () => { const t = B.me ? B.webSettings().theme : null; return B.THEMES.some((x) => x.value === t) ? t : "glowfin"; };
B.themeLook = () => {
  const t = B.theme();
  const root = document.documentElement;
  B.THEMES.forEach((x) => root.classList.toggle("th-" + x.value, x.value === t && t !== "glowfin"));
  // Glass (Ben 2026-12-07): clear glass pieces on top of the calm look, so it keeps every calm rule too
  root.classList.toggle("calm", t === "glowfin" || t === "glass");
  const bar = document.querySelector('meta[name="theme-color"]');
  if (bar) bar.content = (B.me && B.me.kids ? null : { glowfin: "#101010", glass: "#000000", sunset: "#140B12", slate: "#141B29", classic: "#101010", ocean: "#07141A", berry: "#150A17", dark: "#0E0E10", marquee: "#0C0A08", neon: "#0A0714" }[t]) || "#0B0C10";
  // Once per person per visit: pick up a theme chosen on a TV or phone
  if (B.me && B.themeAsked !== B.me.id) {
    B.themeAsked = B.me.id;
    B.prefs().then((p) => {
      const saved = ((p && p.CustomPrefs) || {})["glowfin.theme"];
      if (saved && saved !== B.theme() && B.THEMES.some((x) => x.value === saved)) { B.setWebSetting("theme", saved); B.themeLook(); }
    }).catch(() => {});
  }
};
B.setTheme = (v) => {
  B.setWebSetting("theme", v); B.themeLook();
  B.savePrefs((c) => { c["glowfin.theme"] = v; }).catch(() => B.toast("Couldn't save your theme to your account. It's still set in this browser."));
};
window.addEventListener("hashchange", () => B.applyLook());
// Kids look (Ben's pick kc-sky, 13 Nov 2026): Sky and Sunshine blue and yellow with round letters while a Kids
// profile is open, and the calmer Night Light colours from 8 PM (an hour before the usual 9 PM bedtime) until 6 AM.
B.kidsLook = () => {
  const kids = !!(B.me && B.me.kids);
  const h = new Date().getHours();
  const root = document.documentElement;
  root.classList.toggle("kids", kids);
  root.classList.toggle("night", kids && (h >= 20 || h < 6));
};
setInterval(() => B.kidsLook(), 60000);

// ---------- Help and updates ----------
const HELP = [
  { id: "updates", label: "Updates", icon: "dl", hint: "Get the newest version" },
  { id: "new", label: "What's new", icon: "plus", hint: "The latest changes" },
  { id: "how", label: "How to use Glowfin", icon: "help", hint: "The basics, one page" },
  { id: "qa", label: "Questions and answers", icon: "search", hint: "Playing, keys, away from home" },
  { id: "report", label: "Report a problem", icon: "flag", hint: "Tell Ben what went wrong" },
  { id: "about", label: "About this app", icon: "info", hint: "Versions and thanks" },
];
// How to use Glowfin: [name, words for a mouse, words for a finger]
const HOW = [
  ["Getting around", "The menu is down the left side. Point at it to see the names.", "The buttons along the bottom open Home, Movies, Shows and more. More has Search, Live TV, Games, Books, Requests and your own page."],
  ["Covers", "Point at a cover to see what it is at the top of the page. Click it to open its page. The arrows at the ends of a row move it along.", "Tap a cover to open its page. Swipe a row sideways to see more of it."],
  ["Playing", "Press Play or Resume. Move the mouse to see the buttons. Space pauses, the left and right arrows jump 10 seconds.", "Tap Play or Resume. Tap the picture to see the buttons."],
  ["Live TV", "Click a channel to watch it. Up and down change the channel, left opens the guide, and typing a number goes to that channel.", "Tap a channel to watch it. Hold your finger on a channel for its choices."],
  ["Search and Requests", "Search looks through everything, and shows what you can ask for when it isn't on Glowfin yet.", null],
  ["My List", "Press My List on a movie or show page to keep it for later. The Movies, Shows and Anime pages each have a My List tab.", null],
  ["Your own page", "Your picture at the bottom of the menu has My watching, Settings and Switch profile.", "More, then your name, has My watching, Settings and Switch profile."],
];
const QA = [
  ["Why won't a video play?", "Some files need Tower to convert them for a browser. If one won't start, try lowering Quality in Settings > Picture and sound, or watch it on the TV or phone app."],
  ["Can I use this away from home?", "Yes, once Ben has set it up: open your Glowfin internet address (the yohobox one) with /benflix-games/ at the end and sign in like normal."],
  ["Can I install it like an app?", "Yes. Settings > Install Glowfin. It gets its own window and icon in the dock or Start menu."],
  ["Can I put Glowfin on a Fire TV stick?", "Older Fire TV sticks, Fire TV Cubes and TVs with Fire TV built in work (their About page says Fire OS). The newest sticks run Vega OS, which can't install Glowfin: that's the Fire TV Stick 4K Select (2025), the Fire TV Stick HD (2026) and newer. Check in Settings › My Fire TV › About before you try. Google TV devices always work."],
  ["How do I add someone to Who's watching here?", "Press “Add someone” under the pictures on Who's watching and sign in with their name and password, or with a code from a TV or phone."],
  ["Where are the Glowfin games?", "In Games. The movie puzzles, board games, card games and console games all play right here. Ember Road and Draw the movie play in the TV and phone app. Only Draw the movie needs extra phones."],
  ["Do my lists and progress follow me?", "Yes. My List, what you've watched, where you stopped, and your favourite channels and games are saved on Tower, so they're the same on the TV, phone and here."],
  ["How do I skip intros by themselves?", "Settings > Watching > Skip intros and credits by themselves. Or open the player's Audio and subtitles panel and pick Always skip the intro for that show."],
  ["Which keys work in the player?", "Space pauses, the left and right arrows jump 10 seconds, up and down change the sound, F is full screen, M mutes, S turns subtitles on and off, Enter skips the intro, N is the next episode, Esc goes back. Press ? in the player to see them all."],
];
B.route(/^\/help(?:\/(\w+))?/, async (m, nav) => {
  const phone = B.phoneLayout(), touch = B.touchScreen();
  const sec = HELP.find((h) => h.id === m[1]) || (phone ? null : HELP.find((h) => h.id === "how"));
  // Light Trails (Ben 2026-12-23): on a wide screen Help and Update are two of the words along the top
  const upd = /^(updates|new)$/.test(sec ? sec.id : ""), part = upd ? "Update" : "Help";
  if (!sec) { B.page().innerHTML = B.top("Help and updates", null, { solid: true }) + `<div class="setphone">${phoneList("help", HELP)}</div>`; return B.wireTop(); }
  B.page().innerHTML = B.top(phone ? sec.label : part, null, { solid: true }) + (phone ? `<div class="setphone"><h2>${esc(sec.label)}</h2><div id="hp">${B.spinner("list")}</div></div>` : `<div class="split helpboard">
    <nav class="ak-groups">${HELP.filter((h) => /^(updates|new)$/.test(h.id) === upd).map((h) => `<a href="#/help/${h.id}" class="${h === sec ? "on" : ""}">${esc(h.label)}</a>`).join("")}</nav>
    <main><h2>${esc(sec.label)}</h2><div id="hp" style="margin-top:14px">${B.spinner("list")}</div></main>${B.lightArt(upd ? "update" : "help", "sideart")}</div>`);
  B.wireTop();
  const hp = $("#hp");
  if (sec.id === "updates") {
    const s = await B.call("GET", "api/web/version").catch(() => ({}));
    hp.innerHTML = `<p class="dim">Glowfin in a browser updates itself: Tower checks for a new version when it starts and then every hour. Reload to use the newest one.</p>
      <div class="list"><div class="item"><div class="grow"><div class="t">Last checked</div><div class="s">${s.checked ? esc(B.when(new Date(s.checked * 1000).toISOString())) : "Not yet"}</div></div><div class="acts"><button class="btn small white" onclick="location.reload()">Reload now</button></div></div></div>
      <p class="dim">The TV app updates from your picture in its menu, then Update. The phone app: More, your name, Help and updates.</p>`;
  }
  if (sec.id === "new") {
    hp.innerHTML = B.spinner("list");
    try {
      const r = await B.release();
      const lines = String(r.body || "").split("\n").map((l) => l.trim()).filter((l) => /^[-*]\s/.test(l)).slice(0, 25).map((l) => l.replace(/^[-*]\s+/, "").replace(/\(#\d+\)/, "").replace(/<!--.*?-->/g, "").trim()).filter(Boolean);
      hp.innerHTML = lines.length ? `<div class="list">${lines.map((l) => `<div class="item"><div class="grow">${esc(l)}</div></div>`).join("")}</div>` : `<p class="dim">No news yet.</p>`;
    } catch (e) { hp.innerHTML = `<p class="dim">Couldn't get the list of changes right now.</p>`; }
  }
  if (sec.id === "how") {
    hp.innerHTML = `<div class="list">${HOW.map(([t, mouse, finger]) => `<div class="item"><div class="grow"><div class="t">${esc(t)}</div><div class="s">${esc((touch && finger) || mouse)}</div></div></div>`).join("")}</div>`;
  }
  if (sec.id === "qa") {
    hp.innerHTML = `<input class="field" id="qaSearch" placeholder="Search questions" style="margin-bottom:14px"><div id="qaList"></div>`;
    const draw = (t) => { $("#qaList").innerHTML = `<div class="list">${QA.filter(([q2]) => !(touch && /keys/.test(q2))).filter(([q2, a]) => !t || (q2 + a).toLowerCase().includes(t.toLowerCase())).map(([q2, a]) => `<div class="item"><div class="grow"><div class="t">${esc(q2)}</div><div class="s">${esc(a)}</div></div></div>`).join("") || '<div class="empty">No answer for that yet. Use Report a problem to ask Ben.</div>'}</div>`; };
    $("#qaSearch").oninput = (e) => draw(e.target.value);
    draw("");
  }
  if (sec.id === "report") {
    hp.innerHTML = `<p class="dim">Pick what's wrong. Ben gets it with what was playing.</p><button class="btn white" id="rp">Report a problem</button>`;
    $("#rp").onclick = () => B.report();
  }
  if (sec.id === "about") {
    const info = await B.get("/System/Info/Public").catch(() => ({}));
    hp.innerHTML = `<div class="list">
      <div class="item"><div class="grow"><div class="t">Glowfin in a browser</div><div class="s">Runs on Tower's Glowfin helper. Signed in as ${esc(B.me.name)}.</div></div></div>
      <div class="item"><div class="grow"><div class="t">Server</div><div class="s">${esc(info.ServerName || "")} · Jellyfin ${esc(info.Version || "")}</div></div></div>
      <div class="item"><div class="grow"><div class="t">Made from</div><div class="s">Glowfin is built on Wholphin (GPL-2.0) by damontecres. Video in the browser uses hls.js (Apache-2.0). Console games use EmulatorJS (GPL-3.0).</div></div></div></div>`;
  }
});
