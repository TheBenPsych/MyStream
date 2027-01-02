/* Benflix web: the Movies and Shows doors. Top area that describes what you point at, rows of
   posters, the movie and show pages, the All movies / All shows grid, collections and people. */
"use strict";

// ---------- top area: describes the poster you point at ----------
// Glowfin new look, part 2 (Ben 2026-11-22): Home, Movies, Shows and Anime land straight on a row. The top only
// describes the poster you're on, like the details pages: a fixed title box (the logo when it's 2 to 5 times wider
// than tall, else the name), a short facts line, a small aqua tag, a 2-line story and the score pill top right.
// Calm Home (Ben 2026-12-02): the calm look writes time left as plain words with a thin aqua bar
B.isCalm = () => document.documentElement.classList.contains("calm") && !(B.me && B.me.kids);
// Calm layouts (D1, Ben 2026-12-03): every layout change reaches every theme, only the colours differ. Kids keeps its own.
B.calmLayout = () => !(B.me && B.me.kids);
B.describe = (it) => {
  if (!it) return "";
  if (B.isCalm()) return B.describeCalm(it);
  const ud = it.UserData || {};
  const bits = [];
  if (it.Type === "Episode") {
    bits.push(`S${it.ParentIndexNumber || 0} E${it.IndexNumber || 0}`);
    if (it.EpisodeName || it.Name) bits.push(it.EpisodeName || it.Name);
  } else {
    if (it.ProductionYear) bits.push(it.ProductionYear);
    if (it.Type === "Series" && it.ChildCount) bits.push(`${it.ChildCount} season${it.ChildCount === 1 ? "" : "s"}`);
    else if (it.Type !== "Series" && it.RunTimeTicks) bits.push(B.len(B.minutes(it.RunTimeTicks)));
    if (it.Genres && it.Genres.length) bits.push(it.Genres[0]);
  }
  // The tag: time left on something you started
  let tag = "";
  if (ud.PlaybackPositionTicks && it.RunTimeTicks && ud.PlayedPercentage > 1 && ud.PlayedPercentage < 99) {
    const left = B.minutes(it.RunTimeTicks - ud.PlaybackPositionTicks);
    if (left > 0) tag = `${B.len(left)} left`;
  }
  const title = it.Type === "Episode" ? `${it.SeriesName || ""}` : it.Name;
  // Ben 2026-11-23 (logo plan): browsing pages always show the name in white text, never a logo (no flicker)
  const logo = null;
  const kids = B.me && B.me.kids;
  const scores = it.Type === "Episode" ? "" : B.scores(it);
  // Ben 2026-11-24: the age rating and scores sit as bare icons right under the year and time (no % signs)
  // Age rating and scores row (the "for you" percent was removed, Ben 2026-11-26)
  const pill = !kids && (it.OfficialRating || scores) ? B.scoreIcons(it.OfficialRating, scores) : "";
  return `<div class="dt-name">${logo ? `<img class="dt-logo" src="${esc(logo)}" alt="${esc(title)}" hidden>` : ""}<div class="t">${esc(title)}</div></div>
    <div class="meta">${bits.map((b) => `<span>${esc(String(b))}</span>`).join("")}</div>${tag ? `<div class="dt-tag">${esc(tag)}</div>` : ""}${pill}
    <div class="ov">${esc(it.Overview || "")}</div>`;
};
// Calm Home (Ben 2026-12-02, H4 H5 H8 D2): the name (2 lines at most, smaller past 24 letters), soft grey facts on one
// line, the score icons, then where you are: 'S11 · E4 "Name" · 14 min left' beside a thin aqua bar, or the episode
// you'd land on. The story is light and 2 lines at most. Every piece has a fixed size.
B.describeCalm = (it) => {
  const ud = it.UserData || {};
  const bits = [];
  if (it.Type === "Episode") {
    const y = (it.PremiereDate || "").slice(0, 4);
    if (y) bits.push(y);
    if (it.RunTimeTicks) bits.push(B.len(B.minutes(it.RunTimeTicks)));
  } else {
    if (it.ProductionYear) bits.push(it.ProductionYear);
    if (it.Type === "Series" && it.ChildCount) bits.push(`${it.ChildCount} season${it.ChildCount === 1 ? "" : "s"}`);
    else if (it.Type !== "Series" && it.RunTimeTicks) bits.push(B.len(B.minutes(it.RunTimeTicks)));
    if (it.Genres && it.Genres.length) bits.push(it.Genres[0]);
  }
  const where = it.Type === "Episode" ? [`S${it.ParentIndexNumber || 0} · E${it.IndexNumber || 0}`, (it.EpisodeName || it.Name) ? `\u201C${it.EpisodeName || it.Name}\u201D` : ""].filter(Boolean).join(" ") : "";
  const started = ud.PlaybackPositionTicks && it.RunTimeTicks && ud.PlayedPercentage > 1 && ud.PlayedPercentage < 99;
  let left = "";
  if (started) {
    const mins = B.minutes(it.RunTimeTicks - ud.PlaybackPositionTicks);
    const words = [where, mins > 0 ? `${B.len(mins)} left` : ""].filter(Boolean).join(" · ");
    if (words) left = `<div class="dt-left"><b><i style="width:${Math.round(ud.PlayedPercentage)}%"></i></b><span>${esc(words)}</span></div>`;
  } else if (where && !ud.Played) {
    left = `<div class="dt-left"><span>${esc(where)}</span></div>`;
  }
  const title = it.Type === "Episode" ? `${it.SeriesName || ""}` : it.Name || "";
  const kids = B.me && B.me.kids;
  const scores = it.Type === "Episode" ? "" : B.scores(it);
  const pill = !kids && (it.OfficialRating || scores) ? B.scoreIcons(it.OfficialRating, scores) : "";
  return `<div class="dt-name"><div class="t${title.length > 24 ? " long" : ""}">${esc(title)}</div></div>
    <div class="meta">${bits.map((b) => `<span>${esc(String(b))}</span>`).join("")}</div>${pill}${left}
    <div class="ov">${esc(it.Overview || "")}</div>`;
};
// The bare score icons row (age rating outline, then icon + white number, no % signs). Rotten Tomatoes under 60
// shows the green splat instead of the red tomato.
B.iconNums = (scores) => String(scores || "").replace(/%<\/b>/g, "</b>").replace(/<span data-s="rt"><b>(\d+)<\/b>/g, (m, n) => (+n < 60 ? `<span data-s="rt" class="splat"><b>${n}</b>` : m));
B.scoreIcons = (rate, scores, cls) => `<div class="dt-icons ${cls || ""}">${rate ? `<span class="rate">${esc(rate)}</span>` : ""}<span class="tp-scores">${B.iconNums(scores)}</span></div>`;
// (Browsing tops have no logo any more, Ben 2026-11-23; kept for any caller that still passes one)
B.fitDoorLogo = (box) => {
  const logo = box && box.querySelector(".dt-logo");
  if (!logo) return;
  const fit = () => {
    const r = logo.naturalHeight ? logo.naturalWidth / logo.naturalHeight : 0;
    if (r < 2 || r > 5) return logo.remove();
    logo.hidden = false;
    if (B.tpLight) B.tpLight(logo).then((l) => { if (l != null && l < 0.3) logo.classList.add("tp-logo-white"); });
    const t = box.querySelector(".dt-name .t"); if (t) t.hidden = true;
  };
  if (logo.complete && logo.naturalWidth) fit(); else { logo.addEventListener("load", fit); logo.addEventListener("error", () => logo.remove()); }
};
// Words are never cut (Ben 2026-12-28, the app's WholeWords.kt). A long name gets smaller, and then a third line
B.fitName = (el) => {
  if (!el) return;
  el.style.fontSize = ""; el.style.webkitLineClamp = "";
  const over = () => el.scrollHeight > el.clientHeight + 2, big = parseFloat(getComputedStyle(el).fontSize);
  for (const [size, lines] of [[0.85, 2], [0.72, 2], [0.72, 3], [0.6, 4]]) {
    if (!over()) return;
    el.style.fontSize = big * size + "px"; el.style.webkitLineClamp = lines;
  }
};
// A story ends after a whole word: "family and his…", never "family and his girlfr…"
B.wholeWords = (el, story) => {
  if (!el || !story) return;
  el.textContent = story;
  const over = () => el.scrollHeight > el.clientHeight + 2;
  if (!el.clientHeight || !over()) return;
  const ends = [...story.matchAll(/\S(?=\s)/g)].map((m) => m.index + 1);
  let low = 0, high = ends.length - 1;
  while (low < high) {
    const mid = Math.ceil((low + high) / 2);
    el.textContent = story.slice(0, ends[mid]) + "\u2026";
    if (over()) high = mid - 1; else low = mid;
  }
  if (ends.length) el.textContent = story.slice(0, ends[low]).replace(/[\s,;:.-]+$/, "") + "\u2026";
};
// One line of facts: when they don't all fit, the ones in the middle go (the first two, the score and the set stay)
B.fitFacts = (line) => {
  if (!line) return;
  const facts = [...line.children];
  facts.forEach((x) => { x.hidden = false; });
  const spare = facts.filter((x, i) => i > 1 && !x.dataset.one && !x.matches(".partline, .stay"));
  while (spare.length && line.scrollWidth > line.clientWidth + 1) spare.pop().hidden = true;
};
// (Requests passes its own describe and art, for Seerr titles that aren't on Glowfin yet)
B.wireDescribe = (first, opts) => {
  opts = opts || {};
  // Calm Home D2 (Ben 2026-12-02): on an episode the wallpaper is that episode's own picture
  // (Home, Movies, Shows and Anime: the show's own wide picture, the one its page has, so opening it moves nothing)
  const episodeArt = (it) => (!opts.words && B.isCalm() && it.Type === "Episode" && it.ImageTags && it.ImageTags.Primary ? B.img(it.Id, "Primary", { w: 1600, tag: it.ImageTags.Primary }) : "");
  const describe = opts.describe || opts.words || B.describe, artOf = opts.art || ((it) => episodeArt(it) || B.backdrop(it, 1600));
  const top = $("#doorTop");
  if (!top) return;
  let timer, shown = null, said = "";
  // (up to four lines of the story; a long sentence over a long name leaves it fewer, so it stays off the wavy lines)
  const fitWords = () => {
    const ov = $(".info .ov", top), waves = $(".hlines", top), story = ov && ov.textContent;
    B.fitName($(".info .dt-name .t", top));
    if (!ov) return;
    // (over the words the lines run low in their box, so its top fifth is still free)
    const box = waves && waves.getBoundingClientRect(), low = box && box.top + box.height * 0.2;
    for (let n = 3; waves && n > 0 && ov.getBoundingClientRect().bottom > low; n--) ov.style.setProperty("-webkit-line-clamp", n, "important");
    B.wholeWords(ov, story);
  };
  const show = (it, say) => {
    if (!it || (it === shown && (say || "") === said)) return;
    shown = it;
    said = say || "";
    $(".info", top).innerHTML = opts.words ? describe(it, said) : describe(it);
    B.fitDoorLogo($(".info", top));
    if (top.closest(".ghome")) fitWords();
    // Ben 2026-11-23: an episode shows its whole show's scores (shows and anime alike)
    if (it.Type === "Episode" && it.SeriesId && !(B.me && B.me.kids)) {
      B.cached(`series:${it.SeriesId}`, 600000, () => B.get(`/Users/${B.uid()}/Items/${it.SeriesId}`)).then((show) => {
        if (shown !== it || !show) return;
        if (opts.words) { if ($(".info", top).dataset.anime !== it.SeriesId) B.putOneScore($(".info", top), B.oneScore(show)); return; }
        const scores = B.scores(show);
        const rate = it.OfficialRating || show.OfficialRating;
        if (!scores && !rate) return;
        const old = $(".info .dt-icons", top);
        // An anime's AniList and MyAnimeList scores are already there: keep them
        if ($(".info", top).dataset.anime === it.SeriesId) return;
        const html = B.scoreIcons(rate, scores);
        if (old) old.outerHTML = html;
        else { const ov = $(".info .ov", top); if (ov) ov.insertAdjacentHTML("beforebegin", html); }
      }).catch(() => {});
    }
    // Anime: AniList and MyAnimeList scores in place of IMDb, like the TV and phone (Ben 2026-11-24)
    const info = $(".info", top);
    delete info.dataset.anime;
    const showId = it.Type === "Episode" ? it.SeriesId : /^(Movie|Series)$/.test(it.Type || "") ? it.Id : "";
    if (showId && B.animeScores && !(B.me && B.me.kids)) {
      B.animeIds(it.Type === "Movie" ? "Movie" : "Series")
        .then((ids) => (ids.has(showId) ? B.animeScores(it.Type === "Episode" ? { Id: showId, Name: it.SeriesName, Type: "Series", ProviderIds: {} } : it) : null))
        .then((sc) => {
          if (shown !== it || !sc || (!sc.al && !sc.mal)) return;
          B.putAnimeScores(info, sc);
          info.dataset.anime = showId;
        })
        .catch(() => {});
    }
    const src = artOf(it);
    const art = $(".art", top);
    if (opts.after) opts.after(it, top);
    // Like Wholphin (Ben 2026-11-18): another episode of the same show has the same picture, so it just stays.
    // A new picture: the old one fades away, a short wait, then the new one fades in.
    if (src === art.dataset.src) return;
    art.dataset.src = src || "";
    const hadPicture = art.classList.contains("on");
    art.classList.remove("on");
    if (src) {
      const img = new Image();
      const startedAt = Date.now();
      // Blurry episode fix (Ben 2026-12-03): a small episode picture (many guides give 400 or 720 wide) looks blurry
      // stretched over the screen, so the show's big picture is used instead
      const fallback = !opts.art && src === episodeArt(it) ? B.backdrop(it, 1600) : "";
      let url = src;
      img.onload = () => {
        if (fallback && url !== fallback && img.naturalWidth < 1280) { url = fallback; img.src = fallback; return; }
        // (calm: the page already waited until you stopped, so the new picture simply fades in)
        // Manga covers (Ben 2026-12-14): a tall cover gets a cover-shaped box (.tall) so it shows whole, not cut off
        const wait = hadPicture && !B.isCalm() ? Math.max(0, 500 - (Date.now() - startedAt)) : 0;
        setTimeout(() => { if (shown === it && art.dataset.src === src) { art.style.backgroundImage = `url('${url}')`; art.classList.toggle("tall", img.naturalHeight > img.naturalWidth * 1.1); art.classList.add("on"); if (B.glassWash) B.glassWash(url); if (top.closest(".ghome")) { if (opts.art) B.coverLight(src.replace("/w1280/", "/w300/")); else B.titleLight(img, B.poster(it, 160)); } } }, wait);
      };
      img.src = src;
    } else { // no picture: no colour left over from the title before
      if (B.glassWash) B.glassWash(null);
      if (top.closest(".ghome")) B.titleLight(null);
    }
  };
  const pointAt = (e) => {
    const card = e.target.closest("[data-id]");
    if (!card || !B.items[card.dataset.id]) return;
    clearTimeout(timer);
    const it = B.items[card.dataset.id];
    // Calm H7 (Ben 2026-12-02): the name changes at once; the facts, story and picture change together once you stop
    if (B.isCalm() && !opts.describe && it !== shown) {
      const t = $(".info .dt-name .t", top);
      const name = it.Type === "Episode" ? it.SeriesName || "" : it.Name || "";
      // (the big line over the name is about the title before: they change together)
      if (t && t.textContent !== name && !$(".info .hline", top)) { t.textContent = name; t.classList.toggle("long", name.length > 24); }
    }
    timer = setTimeout(() => show(it, opts.words && card.dataset.say), 350);
  };
  B.page().addEventListener("mouseover", pointAt);
  B.page().addEventListener("focusin", pointAt);
  // Ben 2026-11-18 (Wholphin style): the top area stays locked; only the rows scroll, under it
  const rows = top.parentElement && top.parentElement.querySelector(":scope > .rows");
  if (rows) B.lockTop(top, rows);
  B.onLeave(() => { B.page().removeEventListener("mouseover", pointAt); B.page().removeEventListener("focusin", pointAt); });
  show(first);
  B.comeBack(rows);
};
// The top area stays and only the rows under it scroll (Home, Movies, Shows, Anime; New UI 4: Music, Books and Games too)
B.lockTop = (top, rows) => {
  // Browser picture like the TV (Ben 2026-12-03): the top right picture reaches down to the first row and a little
  // behind it (as on the TV), so on a wide monitor it isn't left small with a black gap above the rows
  const fit = () => {
    // (where the rows stand when no title is open: an open one slides them down)
    const rowsTop = rows.getBoundingClientRect().top - (document.body.classList.contains("title-open") ? new DOMMatrixReadOnly(getComputedStyle(rows).transform).m42 : 0);
    rows.style.height = Math.max(200, window.innerHeight - rowsTop - (window.scrollY || 0)) + "px";
    top.style.setProperty("--art-h", Math.round(Math.max(window.innerHeight * 0.5, rowsTop + window.innerHeight * 0.11)) + "px");
  };
  document.body.classList.add("locked-top");
  fit();
  window.addEventListener("resize", fit);
  // (phones: the top area's height follows its words, so fit again when it changes)
  if (window.ResizeObserver) { const ro = new ResizeObserver(fit); ro.observe(top); B.onLeave(() => ro.disconnect()); }
  // The row you move to with the keyboard jumps up whole, name and all, right under the top area
  rows.addEventListener("focusin", (e) => { const r = e.target.closest(".rowx"); if (r) rows.scrollTo({ top: r.offsetTop - 4, behavior: "smooth" }); });
  B.onLeave(() => { window.removeEventListener("resize", fit); document.body.classList.remove("locked-top"); });
};
// Calm H13: until the first poster is described, dark grey bars stand where the name, facts and story will be
// New UI 1: opens = a movie or show opens in place on this page (open.js)
const doorTop = (opens) => `<section class="door-top" id="doorTop"${opens ? " data-open=\"1\"" : ""}><div class="art"></div><div class="info">${[[300, 34], [240, 16], [120, 14], [420, 14], [360, 14]].map(([w, h]) => `<i class="sk-b" style="width:min(${w}px,80%);height:${h}px"></i>`).join("")}</div></section>`;
B.doorTop = doorTop;

// ---------- top 10: what's trending (from Requests), on the server; otherwise the best rated lately ----------
// Top 10 rows (Ben 2026-12-07): "trending this week" from Requests (the same list the TV app uses; the browser used
// to ask for "most popular", which moves slowly), only titles on Glowfin; thumbs-down titles never take a spot
const liked = (x) => !(x.UserData && x.UserData.Likes === false);
// What's trending now (from Seerr) that is on Glowfin: their Jellyfin ids. want = "movie", "tv" or nothing for both
B.trendingIds = async (want) => {
  const ids = [];
  try {
    const pages = await B.cached("trend-week", 1800000, () => Promise.all([1, 2, 3, 4, 5].map((p) => B.get(`/JellyfinEnhanced/jellyseerr/discover/trending?page=${p}`).then((r) => (B.specialsFix ? B.specialsFix(r) : r)).catch(() => null))));
    pages.forEach((p) => ((p && p.results) || []).forEach((r) => {
      if (want && r.mediaType !== want) return;
      const id = r.mediaInfo && (r.mediaInfo.jellyfinMediaId || r.mediaInfo.jellyfinMediaId4k);
      if (id && !ids.includes(id)) ids.push(id);
    }));
  } catch (e) {}
  return ids;
};
B.trending = async (type, onlyAnime) => {
  if (onlyAnime) return B.animeTop();
  const ids = await B.trendingIds(type === "Movie" ? "movie" : "tv");
  const anime = await B.animeIds(type);
  const keep = (x) => !anime.has(x.Id) && liked(x);
  let items = [];
  if (ids.length) {
    const r = await B.get(`/Items?userId=${B.uid()}&Ids=${ids.slice(0, 40).join(",")}&Fields=${B.FIELDS}`);
    const by = {}; (r.Items || []).forEach((x) => { by[x.Id] = x; });
    items = ids.map((id) => by[id]).filter((x) => x && keep(x));
  }
  // Fewer than ten trending titles are on the server: fill the rest with the best rated of this year and
  // last, then the best rated of any year, so the row always reaches 10
  const fill = async (years) => {
    const r = await B.get(`/Items?userId=${B.uid()}&IncludeItemTypes=${type}&Recursive=true${years}&SortBy=CommunityRating&SortOrder=Descending&Limit=60&Fields=${B.FIELDS}&ImageTypes=Primary`).catch(() => null);
    const seen = new Set(items.map((x) => x.Id));
    items = items.concat(((r && r.Items) || []).filter((x) => keep(x) && !seen.has(x.Id)));
  };
  if (items.length < 10) {
    const y = new Date().getFullYear();
    await fill(`&Years=${y},${y - 1}`);
    if (items.length < 10) await fill("");
  }
  return B.keep(items.slice(0, 10));
};
// Top 10 anime (Ben 2026-12-07: "Anime has been showing Pokemon for a while", MyAnimeList first): Tower keeps
// MyAnimeList's Top airing list, then this season's most watched, then its all-time top (AniList trending as the
// backup), as TMDB numbers; the anime shows and movies on Glowfin go in that order. The old way fills any gap.
B.animeTmdb = () => B.cached("animeTmdb", 3600000, async () => {
  const libs = (await B.libs("shows")).filter(B.isAnimeLib).concat((await B.libs("movies")).filter(B.isAnimeLib));
  const map = {};
  for (const l of libs) {
    const r = await B.get(`/Items?userId=${B.uid()}&ParentId=${l.Id}&IncludeItemTypes=Series,Movie&Recursive=true&Fields=ProviderIds&EnableImages=false&EnableUserData=false`).catch(() => null);
    ((r && r.Items) || []).forEach((x) => {
      const p = x.ProviderIds || {}, t = p.Tmdb || p.tmdb;
      const k = t && (x.Type === "Movie" ? "movie:" : "tv:") + t;
      if (k && !map[k]) map[k] = x.Id;
    });
  }
  return map;
});
B.animeTop = async () => {
  let items = [];
  try {
    const top = await B.cached("animeTop", 1800000, () => B.call("GET", "api/anime/top"));
    const keys = ((top && top.items) || []).map((x) => x.tmdb).filter(Boolean);
    if (keys.length) {
      const map = await B.animeTmdb();
      const ids = [...new Set(keys.map((k) => map[k]).filter(Boolean))].slice(0, 30);
      if (ids.length) {
        const r = await B.get(`/Items?userId=${B.uid()}&Ids=${ids.join(",")}&Fields=${B.FIELDS}`);
        const by = {}; (r.Items || []).forEach((x) => { by[x.Id] = x; });
        items = ids.map((id) => by[id]).filter((x) => x && liked(x));
      }
    }
  } catch (e) {}
  if (items.length < 10) {
    // Tower has no list yet (or fewer than ten match): the best rated anime shows of any year fill the rest
    const anime = await B.animeIds("Series");
    const r = await B.get(`/Items?userId=${B.uid()}&IncludeItemTypes=Series&Recursive=true&SortBy=CommunityRating&SortOrder=Descending&Limit=200&Fields=${B.FIELDS}&ImageTypes=Primary`).catch(() => null);
    const seen = new Set(items.map((x) => x.Id));
    items = items.concat(((r && r.Items) || []).filter((x) => anime.has(x.Id) && liked(x) && !seen.has(x.Id)));
  }
  return B.keep(items.slice(0, 10));
};
// Ids of anime titles (anything in a library with "anime" in its name)
B.animeIds = async (type) => B.cached("animeIds-" + type, 600000, async () => {
  const libs = (await B.libs(type === "Movie" ? "movies" : "shows")).filter(B.isAnimeLib);
  const set = new Set();
  // Speed batch 14 (14B): every anime library asked at once (they were asked one after another)
  const answers = await Promise.all(libs.map((l) => B.get(`/Items?userId=${B.uid()}&ParentId=${l.Id}&IncludeItemTypes=${type}&Recursive=true&EnableImages=false&EnableUserData=false&EnableTotalRecordCount=false`)));
  answers.forEach((r) => (r.Items || []).forEach((x) => set.add(x.Id)));
  return set;
});
const q = (path) => B.get(path).then((r) => B.keep((r && r.Items) || r || []));

// ---------- Glowfin (ui-7): Movies, Shows and Anime "For you" rows ----------
// Rows of one kind from some libraries
const fromLibs = async (libs, type, sort, extra, limit, fields) => {
  const u = B.uid(), F = B.ROW_FIELDS, out = [];
  const lists = await Promise.all(libs.map((l) => q(`/Items?userId=${u}&ParentId=${l.Id}&IncludeItemTypes=${type}&Recursive=true&SortBy=${sort}&SortOrder=Descending&Limit=${limit || 20}&ImageTypes=Primary&Fields=${F}${fields || ""}${extra || ""}`).catch(() => [])));
  lists.forEach((l) => out.push(...l));
  return out;
};
const newestFirst = (key) => (a, b) => String(b[key] || "").localeCompare(String(a[key] || ""));
// Better rows (Ben 2026-12-26): a row of ideas leaves out what you have finished, and "you haven't seen" also what you
// have started. Fewer than three left is not a row.
const unfinished = (x) => !(x.UserData || {}).Played && liked(x);
const notStarted = (list) => { const l = list.filter((x) => !B.begun(x) && liked(x)); return l.length < 3 ? [] : l; };
// "Top rated you haven't seen": twenty of the best 150 you haven't started, another mix each day and the same all day
const topRated = async (libs, type, all) => {
  const u = B.uid(), day = Math.floor((Date.now() - new Date().getTimezoneOffset() * 60000) / 86400000);
  const lists = await Promise.all(libs.map((l) => B.get(`/Items?userId=${u}&ParentId=${l.Id}&IncludeItemTypes=${type}&Recursive=true&IsPlayed=false&ImageTypes=Primary&SortBy=CommunityRating&SortOrder=Descending&Limit=150&EnableImages=false&EnableUserData=false&EnableTotalRecordCount=false`).then((r) => r.Items || []).catch(() => [])));
  const best = lists.flat().sort((a, b) => (b.CommunityRating || 0) - (a.CommunityRating || 0)).slice(0, 150).map((x) => x.Id);
  // (See all shows every one of them, best first)
  const ids = all ? best : best.map((id) => [mixOf(id, day), id]).sort((a, b) => a[0] - b[0]).slice(0, 40).map((x) => x[1]);
  if (!ids.length) return [];
  const by = {};
  (await q(`/Items?userId=${u}&Ids=${ids.join(",")}&Fields=${B.ROW_FIELDS},RecursiveItemCount`)).forEach((x) => { by[x.Id] = x; });
  return notStarted(ids.map((id) => by[id]).filter(Boolean));
};
// A title's place in the day's mix hangs on the title alone, so one you watch leaves and the rest stay where they are
const mixOf = B.mixOf = (id, day) => { let h = (day * 2654435761) | 0; for (const c of id) h = Math.imul(h ^ c.charCodeAt(0), 16777619); return h ^ (h >>> 13); };
// "Because you watched": like the last one of this kind watched, kept to [keep]
const alike = async (id, type, keep, more) => (await q(`/Items/${id}/Similar?userId=${B.uid()}&Limit=40&Fields=${B.ROW_FIELDS}${more || ""}`).catch(() => [])).filter((x) => x.Type === type && keep(x.Id) && unfinished(x));
// The last titles of this kind watched, the latest first
const watchedLately = async (type, keep) => {
  const played = await q(`/Items?userId=${B.uid()}&IncludeItemTypes=${type === "Series" ? "Episode" : "Movie"}&Recursive=true&Filters=IsPlayed&SortBy=DatePlayed&SortOrder=Descending&Limit=20&Fields=SeriesId,SeriesName`).catch(() => []);
  const seen = new Set();
  return played.map((p) => (type === "Series" ? { id: p.SeriesId, name: p.SeriesName } : { id: p.Id, name: p.Name }))
    .filter((t) => t.id && !seen.has(t.id) && keep(t.id) && seen.add(t.id)).slice(0, 4);
};
// "Because you loved": like one this person pressed "Love it" on (liked and in My List); a different one each visit
const lovedOf = async (type, keep) => {
  const u = B.uid();
  const favs = await q(`/Items?userId=${u}&IncludeItemTypes=${type}&Recursive=true&Filters=IsFavorite&SortBy=Random&Limit=40&EnableUserData=true`).catch(() => []);
  // "Love it" pressed in the browser is kept with the profile's settings; pressed in the app it's liked + My List
  const ids = Object.keys(loadJsonStr(((await B.prefs().catch(() => ({}))).CustomPrefs || {})["benflix.loved"])).slice(0, 40);
  const marked = ids.length ? await q(`/Items?userId=${u}&Ids=${ids.join(",")}&IncludeItemTypes=${type}`).catch(() => []) : [];
  const seen = new Set();
  return favs.filter((x) => x.UserData && x.UserData.Likes === true).concat(marked)
    .filter((x) => x.Type === type && keep(x.Id) && !seen.has(x.Id) && seen.add(x.Id))
    .sort(() => Math.random() - 0.5).slice(0, 4).map((x) => ({ id: x.Id, name: x.Name }));
};
// Picked for tonight on Home (Ben 2026-12-28, the app's DoorDataService.picked): one row in place of a row for each title
// you watched. What comes closest to the last movies and shows you watched, and to something you love, takes turns.
B.picked = async (kinds = ["Movie", "Series"], any = () => true) => {
  const [watched, loved] = await Promise.all([Promise.all(kinds.map((k) => watchedLately(k, any))), Promise.all(kinds.map((k) => lovedOf(k, any)))]);
  const from = [];
  for (let i = 0; i < 3; i++) kinds.forEach((type, k) => { if (watched[k][i]) from.push({ type, t: watched[k][i], why: "Because you watched " }); });
  kinds.forEach((type, k) => { if (loved[k][0]) from.push({ type, t: loved[k][0], why: "Because you loved " }); });
  const lists = await Promise.all(from.map(async (f) => (await alike(f.t.id, f.type, any, ",RecursiveItemCount")).filter((x) => !B.begun(x)).map((item) => ({ item, why: f.why + f.t.name }))));
  const seen = new Set(watched.concat(loved).flat().map((t) => t.id)), out = [];
  for (let i = 0; i < 40; i++) lists.forEach((l) => { if (l[i] && !seen.has(l[i].item.Id) && seen.add(l[i].item.Id)) out.push(l[i]); });
  return out;
};
// Good for tonight on Movies, Start something new on Shows and Anime (Ben 2026-12-28): the same, with the best rated ones
// after it for someone who hasn't watched much yet. Late in the evening the short movies go first.
const forTonight = async (type, keep, libs) => {
  const picks = (await B.picked([type], keep).catch(() => [])).map((x) => x.item);
  const more = picks.length < 8 ? await topRated(libs, type).catch(() => []) : [], seen = new Set();
  return B.topLine.shortFirst(picks.concat(more).filter((it) => !seen.has(it.Id) && seen.add(it.Id)));
};
const tonightRow = async (title, place, type, keep, libs) => B.rowOf(title, await forTonight(type, keep, libs), (it) => B.posterCard(it, { say: B.topLine.late(it) }), [place, "because"]);
// You finished a show in the last week: the one that comes closest stands in its place in Keep watching (Ben 2026-12-28)
B.afterShow = async (last) => {
  const lately = Object.entries(last || {}).filter(([, at]) => Date.now() - new Date(at) < 7 * 86400000).sort((a, b) => String(b[1]).localeCompare(String(a[1]))).slice(0, 8).map(([id]) => id);
  if (!lately.length) return null;
  const shows = await q(`/Items?userId=${B.uid()}&Ids=${lately.join(",")}&Fields=${B.ROW_FIELDS}`), by = {};
  shows.forEach((x) => { by[x.Id] = x; });
  const done = lately.map((id) => by[id]).find((x) => x && (x.UserData || {}).Played);
  if (!done) return null;
  const pick = (await q(`/Items/${done.Id}/Similar?userId=${B.uid()}&Limit=40&Fields=${B.ROW_FIELDS},RecursiveItemCount`)).find((x) => x.Type === "Series");
  return pick && !B.begun(pick) && liked(pick) && !(last || {})[pick.Id] ? { name: done.Name, at: last[done.Id], pick } : null;
};
// Small tags for a title page: picture size, HDR, sound, English captions (from the file itself)
B.qualityChips = (it) => {
  const ms = (it.MediaSources || [])[0];
  const st = (ms && ms.MediaStreams) || it.MediaStreams || [];
  const v = st.find((x) => x.Type === "Video"), out = [];
  if (v) {
    const w = v.Width || 0, h = v.Height || 0;
    out.push(w >= 3800 || h >= 2000 ? "4K" : w >= 1900 || h >= 1000 ? "1080p" : w >= 1260 || h >= 700 ? "720p" : "SD");
    const r = String(v.VideoRangeType || "").toUpperCase();
    if (r.startsWith("DOVI")) out.push("Dolby Vision"); else if (r.startsWith("HDR") || r === "HLG") out.push("HDR");
  }
  const au = st.filter((x) => x.Type === "Audio");
  if (au.length) {
    const ch = Math.max(...au.map((x) => x.Channels || 0));
    if (au.some((x) => /atmos/i.test(`${x.DisplayTitle || ""} ${x.Profile || ""} ${x.Title || ""}`))) out.push("Atmos");
    else if (ch >= 8) out.push("7.1"); else if (ch >= 6) out.push("5.1"); else if (ch === 2) out.push("Stereo");
  }
  if (st.some((x) => x.Type === "Subtitle" && /^en/i.test(x.Language || ""))) out.push("CC");
  return out;
};
B.logoUrl = (it) => (it.ImageTags && it.ImageTags.Logo ? B.img(it.Id, "Logo", { tag: it.ImageTags.Logo }) + "&maxHeight=220&format=Png" : it.ParentLogoItemId && it.ParentLogoImageTag ? B.img(it.ParentLogoItemId, "Logo", { tag: it.ParentLogoImageTag }) + "&maxHeight=220&format=Png" : "");
// "Trending, not on Glowfin": what's trending in Requests that isn't here yet. Movies and Shows leave anime out;
// kind "anime" is anime shows and anime movies together (Japanese titles in TMDB's Animation genre)
B.trendingMissing = async (kind) => {
  try {
    const anime = kind === "anime";
    const kinds = anime ? ["tv", "movies"] : kind ? [kind] : ["movies", "tv"];
    const path = (k) => (anime ? `/discover/${k}/genre/16?page=1` : `/discover/${k}?page=1&sortBy=popularity.desc`);
    const lists = await Promise.all(kinds.map((k) => B.cached("trendmiss-" + (anime ? "anime-" : "") + k, 1800000, async () => {
      const pages = anime ? [path(k), path(k).replace("page=1", "page=2")] : [path(k)];
      const got = await Promise.all(pages.map((u) => B.get("/JellyfinEnhanced/jellyseerr" + u).then((r) => (B.specialsFix ? B.specialsFix(r) : r)).catch(() => null)));
      return { results: got.flatMap((p) => (p && p.results) || []) };
    })));
    const per = lists.map((p, i) => ((p && p.results) || []).filter((r) => {
      if (r.mediaInfo && (r.mediaInfo.jellyfinMediaId || r.mediaInfo.status === 5)) return false;
      const isAnime = (r.genreIds || []).includes(16) && r.originalLanguage === "ja";
      return anime ? isAnime : !isAnime;
    }).map((r) => ({ r, kind: kinds[i] })));
    // Anime: two shows then one movie, so both show up near the front
    const out = [];
    if (anime) {
      const [a, b] = per;
      let i = 0, j = 0;
      while (i < a.length || j < b.length) { if (i < a.length) out.push(a[i++]); if (i < a.length) out.push(a[i++]); if (j < b.length) out.push(b[j++]); }
    } else per.forEach((l) => out.push(...l));
    const seen = new Set();
    return out.filter((x) => !seen.has(x.kind + x.r.id) && seen.add(x.kind + x.r.id)).slice(0, 20);
  } catch (e) { return []; }
};
// Request cards (the same as Requests): pressing one opens its Ask for it page
const missingCards = (list) => list.map(({ r, kind }) => B.askCard(Object.assign({ mediaType: kind === "movies" ? "movie" : "tv" }, r)));
const pageRows = (html) => { $("#rows").innerHTML = html.join(""); };
// Asked for the first time a row needs it, and only once however many rows do
const once = (ask) => { let p = null; return () => (p = p || Promise.resolve(ask())); };
// Deeper performance check 2026-12-12 (Y4): Movies, Shows and Anime used to keep the grey loading shapes up until
// every one of their 10 or 11 rows had answered, so the page was as slow as its slowest row (Because you watched,
// Trending not on Glowfin and Just released go out to the internet or ask several times). Now each row is put in
// its own fixed place the moment it is ready, like the TV app. [list] is the rows top to bottom, each the row's
// html or a promise of it. The top describes the first card once Keep watching (the first row) has answered.
const rowsAsTheyCome = (nav, list, more) => {
  const box = $("#rows");
  if (!box) return Promise.resolve();
  const marks = list.map(() => document.createComment("row"));
  // Bug batch 1 (N5): the page starts on the top row that has covers. It used to start on whichever row turned up
  // first once Keep watching was known to be empty (often Recently added, half way down), and rows arriving above
  // then pushed that row down the page. Now it waits for the rows above to answer (or 2.5 seconds, so one slow row
  // can't hold the page), and a row arriving above where you are no longer moves what you're looking at.
  let started = false, wired = false, giveUp = false;
  // (the first thing each part of the list drew: Kids has all its rows in one part)
  const done = list.map(() => false), has = list.map(() => false), firsts = [];
  const here = () => B.alive(nav) && $("#rows") === box;
  const begin = () => { if (started) return; started = true; box.innerHTML = ""; marks.forEach((c) => box.appendChild(c)); };
  const wire = () => {
    if (wired) return;
    let top = -1;
    for (let i = 0; i < list.length; i++) {
      if (has[i]) { top = i; break; }
      if (!done[i] && !giveUp) return;
    }
    if (top < 0) return;
    const rowEl = firsts[top];
    const card = (rowEl && rowEl.querySelector("[data-id]")) || box.querySelector("[data-id]");
    if (!card || !B.items[card.dataset.id]) return;
    wired = true;
    B.wireDescribe(B.items[card.dataset.id], B.me.kids ? null : Object.assign({ words: B.lightWords }, more));
    if (!box.contains(document.activeElement)) B.startOn((rowEl && rowEl.querySelector(".poster")) || box.querySelector(".poster"));
  };
  setTimeout(() => { if (here()) { giveUp = true; wire(); } }, 2500);
  return Promise.all(list.map((row, i) => Promise.resolve(row).catch(() => "").then((html) => {
    if (!here()) return;
    done[i] = true;
    if (html) {
      begin();
      // Hold the cover you're on where it is when this row lands above it
      const held = box.contains(document.activeElement) ? document.activeElement : null;
      const before = held ? held.getBoundingClientRect().top : 0;
      const part = document.createRange().createContextualFragment(html);
      firsts[i] = part.firstElementChild;
      marks[i].before(part);
      has[i] = true;
      if (held) { const moved = held.getBoundingClientRect().top - before; if (Math.abs(moved) > 1) window.scrollBy(0, moved); }
    }
    wire();
  }))).then(() => {
    if (!here()) return;
    begin(); giveUp = true; wire();
    // Not one row (no anime yet, say): the page says so, as on the TV, instead of looking like it's still loading
    const page = box.closest(".ghome"), name = { movies: "Movies", shows: "Shows", anime: "Anime" }[location.hash.slice(2).split("?")[0]];
    if (!page || !name || has.some(Boolean)) return;
    $("#doorTop").hidden = true;
    box.innerHTML = B.emptyPage("film", `Nothing in ${name} yet`, "Once Tower has some, they show up here.", '<button class="btn white" onclick="B.cache = {}; B.render()">Try again</button><a class="btn" href="#/home">Go to Home</a>');
  });
};
B.rowsAsTheyCome = rowsAsTheyCome;

B.route(/^\/movies$/, async (m, nav) => {
  B.lightDoor("Movies", DOORS.movies.color);
  B.wireTop();
  const u = B.uid(), F = B.ROW_FIELDS;
  const libs = await B.libs("movies");
  const main = libs.filter((l) => !B.isAnimeLib(l) && !B.isStandLib(l)), standLibs = libs.filter(B.isStandLib);
  const anime = await B.animeIds("Movie");
  if (!B.alive(nav)) return;
  const notAnime = (x) => !anime.has(x.Id);
  const fewer = B.me.kids;
  await rowsAsTheyCome(nav, await B.chosenRows("MOVIES", fewer ? [] : [
    q(`/UserItems/Resume?userId=${u}&IncludeItemTypes=Movie&Limit=20&Fields=${F}`).catch(() => [])
      .then((resume) => B.row("Keep watching", resume.filter(notAnime).map((it) => B.keepCard(it)))),
  ], {
    holiday: () => B.holidayRow(notAnime, "movies").catch(() => ""),
    top10: () => fewer ? "" : B.trending("Movie").catch(() => []).then((top) => B.row("Top 10 movies this week", B.top10(top))),
    justreleased: () => fewer ? "" : B.justReleased({ movies: true, keep: (it) => !anime.has(it.Id) }).then((justOut) => B.rowOf("Just released", justOut, (card) => card, ["movies", "released"])),
    because: () => fewer ? "" : tonightRow("Good for tonight", "movies", "Movie", (id) => !anime.has(id), main),
    kids: () => fewer ? B.kidsRows("movies").catch(() => "") : "",
    new: () => fromLibs(main.concat(standLibs), "Movie", "DateCreated").then((l) => l.sort(newestFirst("DateCreated")))
      .then((fresh) => B.row("Recently added", fresh.slice(0, 20).map((it) => B.posterCard(it)), { seeAll: "#/grid/movies?anime=hide&title=Everything" })),
    toprated: () => fewer ? "" : topRated(main, "Movie")
      .then((best) => B.rowOf("Top rated you haven't seen", best, (it) => B.posterCard(it), ["movies", "best"])),
    standup: () => fewer ? "" : fromLibs(standLibs, "Movie", "Random", "&IsPlayed=false", 30).then((stand) => B.rowOf("Stand-up", stand, (it) => B.posterCard(it), ["movies", "standup"])),
    trendingmissing: () => fewer ? "" : B.trendingMissing("movies").then((missing) => B.row("Trending, not on Glowfin", missingCards(missing), { seeAll: "#/requests" })),
  }));
});

B.route(/^\/shows$/, async (m, nav) => {
  B.lightDoor("Shows", DOORS.shows.color);
  B.wireTop();
  const u = B.uid(), F = B.ROW_FIELDS;
  const libs = await B.libs("shows");
  const main = libs.filter((l) => !B.isAnimeLib(l));
  const anime = await B.animeIds("Series");
  if (!B.alive(nav)) return;
  const notAnime = (ep) => !anime.has(ep.SeriesId || ep.Id);
  const fewer = B.me.kids;
  // Keep watching, New episodes for you and Up next share one look-up of their shows (for the pictures)
  const watching = fewer ? null : Promise.all([
    q(`/UserItems/Resume?userId=${u}&IncludeItemTypes=Episode&Limit=20&Fields=${F}`).then(B.keepResume).catch(() => []),
    q(`/Shows/NextUp?userId=${u}&Limit=40&Fields=${F}&enableResumable=false&enableRewatching=true`).then((l) => B.fixNextUp(l, F)).then(B.keep).catch(() => []),
    B.lastWatched(),
  ]).then(async ([resume, next, last]) => {
    const one = (list) => { const seen = new Set(); return list.filter((e) => notAnime(e) && !seen.has(e.SeriesId) && seen.add(e.SeriesId)); };
    const cont = one(resume), nextUp = B.watchingOrder([], one(next), last);
    const ids = [...new Set(cont.concat(nextUp).map((e) => e.SeriesId))];
    const series = ids.length ? await q(`/Items?userId=${u}&Ids=${ids.join(",")}&Fields=${F}`).catch(() => []) : [];
    const sById = {}; series.forEach((x) => { sById[x.Id] = x; });
    // Glowfin Finish (B4): the same episode as a wide card with the show's wallpaper (all three rows)
    const epWide = (ep, note) => {
      const sh = sById[ep.SeriesId];
      const card = B.keepCard(sh || ep, { href: `#/show/${ep.SeriesId}?ep=${ep.Id}`, ep, note });
      B.items[ep.Id] = ep;
      return card.replace(`data-id="${esc((sh || ep).Id)}"`, `data-id="${esc(ep.Id)}"`);
    };
    // (no episode stands in two rows)
    const fresh = B.newEpisodes(nextUp.filter((e) => !cont.some((c) => c.SeriesId === e.SeriesId)));
    return { cont, fresh, nextUp: nextUp.filter((e) => !fresh.items.includes(e)), epWide };
  });
  await rowsAsTheyCome(nav, await B.chosenRows("SHOWS", fewer ? [] : [
    watching.then((w) => B.row("Keep watching", w.cont.map((e) => w.epWide(e)))),
    watching.then((w) => B.row("New episodes for you", w.fresh.items.map((e) => w.epWide(e, w.fresh.lines[e.Id])))),
    watching.then((w) => B.row("Up next", w.nextUp.map((e) => w.epWide(e)))),
  ], {
    top10: () => fewer ? "" : B.trending("Series").catch(() => []).then((top) => B.row("Top 10 shows this week", B.top10(top))),
    justreleased: () => fewer ? "" : B.justReleased({ shows: true, keep: (it) => !anime.has(it.Id) }).then((released) => B.rowOf("Just released", released, (card) => card, ["shows", "released"])),
    because: () => fewer ? "" : tonightRow("Start something new", "shows", "Series", (id) => !anime.has(id), main),
    kids: () => fewer ? B.kidsRows("shows").catch(() => "") : "",
    new: () => fromLibs(main, "Series", "DateCreated").then((l) => l.sort(newestFirst("DateCreated")))
      .then((fresh) => B.row("Recently added", fresh.slice(0, 20).map((it) => B.posterCard(it)), { seeAll: "#/grid/shows?anime=hide&sort=newshow&title=Everything" })),
    toprated: () => fewer ? "" : topRated(main, "Series")
      .then((best) => B.rowOf("Top rated you haven't seen", best, (it) => B.posterCard(it), ["shows", "best"])),
    trendingmissing: () => fewer ? "" : B.trendingMissing("tv").then((missing) => B.row("Trending, not on Glowfin", missingCards(missing), { seeAll: "#/requests" })),
  }));
});

// Glowfin (ui-7, Ben's pick A): Anime's own page. Anime shows and movies together, no requests tab
B.route(/^\/anime$/, async (m, nav) => {
  B.lightDoor("Anime", DOORS.shows.color);
  B.wireTop();
  const u = B.uid(), F = B.ROW_FIELDS;
  const showLibs = (await B.libs("shows")).filter(B.isAnimeLib), movieLibs = (await B.libs("movies")).filter(B.isAnimeLib);
  const [showIds, movieIds] = await Promise.all([B.animeIds("Series"), B.animeIds("Movie")]);
  if (!B.alive(nav)) return;
  const films = once(() => fromLibs(movieLibs, "Movie", "DateCreated").then((l) => l.sort(newestFirst("DateCreated"))));
  await rowsAsTheyCome(nav, await B.chosenRows("ANIME", [
    Promise.all([
      q(`/UserItems/Resume?userId=${u}&IncludeItemTypes=Movie&Limit=20&Fields=${F}`).catch(() => []),
      q(`/UserItems/Resume?userId=${u}&IncludeItemTypes=Episode&Limit=20&Fields=${F}`).then(B.keepResume).catch(() => []),
      q(`/Shows/NextUp?userId=${u}&Limit=40&Fields=${F}&enableResumable=false&enableRewatching=true`).then((l) => B.fixNextUp(l, F)).then(B.keep).catch(() => []),
      B.lastWatched(),
    ]).then(([resumeM, resumeE, next, last]) => {
      const mine = (e) => showIds.has(e.SeriesId);
      const cont = B.watchingOrder(resumeM.filter((x) => movieIds.has(x.Id)).concat(resumeE.filter(mine)), next.filter(mine), last);
      return B.row("Keep watching", cont.map((it) => (it.Type === "Episode"
        ? B.keepCard(Object.assign({}, it, { Name: it.SeriesName, EpisodeName: it.Name }), { href: B.hrefOf(it) })
        : B.keepCard(it))));
    }),
  ], {
    top10anime: () => B.trending("Series", true).catch(() => []).then((top) => (top.length >= 3 ? B.row("Top 10 anime this week", B.top10(top)) : "")),
    justreleased: () => B.justReleased({ movies: true, shows: true, keep: (it) => showIds.has(it.Id) || movieIds.has(it.Id) }).then((released) => B.rowOf("Just released", released, (card) => card, ["anime", "released"])),
    because: () => tonightRow("Start something new", "anime", "Series", (id) => showIds.has(id), showLibs),
    gems: () => fromLibs(showLibs, "Series", "Random", "&IsPlayed=false&MinCommunityRating=7.5", 40, ",RecursiveItemCount").then((gems) => B.rowOf("Hidden gem anime", notStarted(gems), (it) => B.posterCard(it), ["anime", "gems"])),
    animemovies: () => films().then((l) => B.row("Anime movies", l.slice(0, 20).map((it) => B.posterCard(it)), { seeAll: "#/grid/movies?anime=only&title=Anime%20movies" })),
    // Sub and dub (Ben 2026-12-18, D3): anime with English voices, a fresh mix each day, ones you haven't seen first
    dubbed: () => B.subDubSoon(4000).then(async (sd) => {
      const day = Math.floor(Date.now() / 86400000);
      const mix = (k) => { let h = day; for (const c of k) h = (h * 31 + c.charCodeAt(0)) | 0; return h; };
      const ids = Object.keys(sd || {}).filter((k) => B.sdDub(sd[k])).sort((x, y) => mix(x) - mix(y)).slice(0, 60);
      if (!ids.length) return "";
      const items = await q(`/Items?userId=${u}&Ids=${ids.join(",")}&Fields=${F}`).catch(() => []);
      const fresh = items.filter((it) => !(it.UserData || {}).Played), seen = items.filter((it) => (it.UserData || {}).Played);
      return B.row("Dubbed anime", fresh.concat(seen).slice(0, 20).map((it) => B.posterCard(it)), { seeAll: "#/grid/shows?anime=only&voices=dub&title=Dubbed%20anime" });
    }).catch(() => ""),
    new: () => Promise.all([fromLibs(showLibs, "Series", "DateCreated"), films()])
      .then(([freshShows, l]) => B.rowOf("Recently added", freshShows.concat(l).sort(newestFirst("DateCreated")), (it) => B.posterCard(it), ["anime", "new"])),
    trendingmissing: () => B.me.kids ? "" : B.trendingMissing("anime").then((missing) => B.row("Trending, not on Glowfin", missingCards(missing), { seeAll: "#/requests" })),
  }));
});

// ---------- See all: a row's whole list (better rows, Ben 2026-12-26) ----------
// The same lists the app's See all opens (DoorViewModel.fullRow). Every answer is titles, or cards that are ready.
const rowList = async (place, key) => {
  if (B.me.kids) { const kids = await B.kidsRowAll(place, key); if (kids) return kids; }
  const u = B.uid(), F = B.ROW_FIELDS, home = place === "home", onAnime = place === "anime";
  const [movieLibs, showLibs, movieIds, showIds] = await Promise.all([B.libs("movies"), B.libs("shows"), B.animeIds("Movie"), B.animeIds("Series")]);
  const isAnime = (id) => movieIds.has(id) || showIds.has(id);
  // Anime on Anime, the rest on Movies and Shows, all of it on Home
  const here = (id) => home || isAnime(id) === onAnime;
  const mine = (libs) => libs.filter((l) => home || B.isAnimeLib(l) === onAnime);
  const films = place === "shows" ? [] : mine(movieLibs), shows = place === "movies" ? [] : mine(showLibs);
  const types = [films.length ? "Movie" : "", shows.length ? "Series" : ""].filter(Boolean);
  const byAdded = (l) => l.sort(newestFirst("DateCreated"));
  if (key === "because") return home ? (await B.picked()).map((x) => x.item) : forTonight(place === "movies" ? "Movie" : "Series", here, place === "movies" ? films : shows);
  if (key === "list") return byAdded((await q(`/Items?userId=${u}&IncludeItemTypes=${types.join(",")}&Recursive=true&Filters=IsFavorite&SortBy=DateCreated&SortOrder=Descending&Limit=500&Fields=${F}`)).filter((x) => here(x.Id)));
  if (key === "new") return byAdded((await Promise.all([fromLibs(films, "Movie", "DateCreated", "", 500), fromLibs(shows, "Series", "DateCreated", "", 500)])).flat()).filter(liked);
  if (key === "released") return B.justReleased({ movies: films.length > 0, shows: shows.length > 0, keep: (it) => here(it.Id), all: true });
  if (key === "holiday") return B.holidayList((it) => here(it.Id));
  if (key === "best") return topRated(place === "movies" ? films.filter((l) => !B.isStandLib(l)) : shows, place === "movies" ? "Movie" : "Series", true);
  if (key === "gems") return (await fromLibs(shows, "Series", "CommunityRating", "&IsPlayed=false&MinCommunityRating=7.5", 300, ",RecursiveItemCount")).filter((x) => !B.begun(x) && liked(x));
  if (key === "airing") return (await B.airing()).map((x) => x.item);
  if (key === "finished") return B.justFinished();
  if (key === "again") return q(`/Items?userId=${u}&IncludeItemTypes=Movie,Series&Recursive=true&Filters=IsPlayed&MinCommunityRating=7&SortBy=CommunityRating&SortOrder=Descending&Limit=500&ImageTypes=Primary&Fields=${F}`);
  if (key === "standup") return (await fromLibs(films.filter(B.isStandLib), "Movie", "SortName", "", 500)).reverse();
  return [];
};
B.route(/^\/row\/(home|movies|shows|anime)\/([a-z]+)/, async (m, nav) => {
  const [, place, key] = m, name = place[0].toUpperCase() + place.slice(1);
  B.page().innerHTML = B.top(name, null) + `<div class="wrap"><div class="h1">${esc(B.q("title") || name)}</div></div>
    <div class="grid-wrap"><div class="grid-body" id="rowAll">${B.spinner("wall")}</div></div>`;
  B.wireTop();
  const list = await rowList(place, key).catch(() => null);
  if (!B.alive(nav)) return;
  const box = $("#rowAll");
  if (!list || !list.length) {
    box.innerHTML = B.emptyPage("film", list ? "Nothing here right now" : "Couldn't load this list", list ? "This row fills up again by itself." : "Check the connection and open this page again.", `<a class="btn white" href="#/${place}">Back to ${name}</a>`);
    return;
  }
  // A long list is drawn a piece at a time, as you scroll
  let drawn = 0;
  box.innerHTML = '<div class="grid"></div>';
  const more = () => {
    const next = list.slice(drawn, drawn + 120);
    drawn += next.length;
    if (next.length) $(".grid", box).insertAdjacentHTML("beforeend", next.map((x) => (typeof x === "string" ? x : B.posterCard(x))).join(""));
  };
  more();
  const onScroll = () => { if (window.innerHeight + window.scrollY > document.body.scrollHeight - 900) more(); };
  window.addEventListener("scroll", onScroll);
  B.onLeave(() => window.removeEventListener("scroll", onScroll));
  const first = $(".poster", box);
  if (first && !box.contains(document.activeElement)) first.focus({ preventScroll: true });
});

// Calm M3 (Ben 2026-12-02): a heading that only repeats the tab you're on is hidden on the calm look (the tab says it)
const tabH = () => (Object.values(B.PAGE_TABS).some((l) => l.some(([, h]) => h === location.hash)) ? " tabh" : "");
// Calm M4 (Ben 2026-12-02): genre tiles show a real picture from that genre (no tint), the name in white at the bottom.
// One picture per genre, a few at a time, kept for the visit.
const genreArt = {};
const paintGenreArt = async (nav, q) => {
  const tiles = [...document.querySelectorAll(".tile2[data-g]")];
  let i = 0;
  const one = async () => {
    while (i < tiles.length) {
      const t = tiles[i++], g = t.dataset.g;
      if (!B.alive(nav)) return;
      if (!(g in genreArt)) {
        const r = await B.get(`/Items?userId=${B.uid()}&Genres=${enc(g)}&${q}&Recursive=true&ImageTypes=Backdrop&SortBy=CommunityRating&SortOrder=Descending&Limit=1&Fields=BackdropImageTags`).catch(() => ({}));
        const it = (r.Items || [])[0];
        genreArt[g] = it && it.BackdropImageTags && it.BackdropImageTags.length ? B.img(it.Id, "Backdrop", { index: 0, w: 480, h: 270, q: 80, tag: it.BackdropImageTags[0] }) : "";
      }
      if (genreArt[g]) { t.style.setProperty("--art", `url("${genreArt[g]}")`); t.classList.add("has-art"); }
    }
  };
  await Promise.all([one(), one(), one(), one()]);
};
B.paintGenreArt = paintGenreArt;
const genreTile = (href, name) => `<a class="tile2" style="width:auto" data-g="${esc(name)}" href="${href}"><span class="tname">${esc(name)}</span></a>`;

// The Anime page's Genres and tags tab: genres found in the anime libraries
B.route(/^\/browse\/anime\/genres$/, async (m, nav) => {
  B.page().innerHTML = B.top("Anime", DOORS.shows.color) + `<div class="wrap"><div class="h1${tabH()}">Genres and tags</div><div id="t">${B.spinner("wall")}</div><div id="tags"></div></div>`;
  B.wireTop();
  const libs = (await B.libs("shows")).filter(B.isAnimeLib);
  const names = new Set(), tags = new Set();
  for (const l of libs) {
    const r = await B.get(`/Genres?userId=${B.uid()}&ParentId=${l.Id}&IncludeItemTypes=Series&Recursive=true&SortBy=SortName`).catch(() => ({}));
    (r.Items || []).forEach((g) => names.add(g.Name));
    // Calm M8: the anime's tags too (Jellyfin's filters list)
    const f = await B.get(`/Items/Filters?userId=${B.uid()}&ParentId=${l.Id}&IncludeItemTypes=Series,Movie`).catch(() => ({}));
    (f.Tags || []).forEach((t) => tags.add(t));
  }
  if (!B.alive(nav)) return;
  $("#t").innerHTML = `${names.size ? '<div class="grid-head">Genres</div>' : ""}<div class="grid tiles">${[...names].sort().map((g) => genreTile(`#/grid/shows?anime=only&genre=${enc(g)}&title=${enc(g)}`, g)).join("") || '<div class="empty">Nothing here yet.</div>'}</div>`;
  if (tags.size) $("#tags").innerHTML = `<div class="grid-head">Tags</div><div class="tagpills">${[...tags].sort((a, b) => a.localeCompare(b)).map((t) => `<a class="tagpill" href="#/grid/shows?anime=only&tag=${enc(t)}&title=${enc(t)}">${esc(t)}</a>`).join("")}</div>`;
  paintGenreArt(nav, "IncludeItemTypes=Series");
});

// ---------- Genres / Studios / Networks tiles ----------
B.route(/^\/browse\/(movies|shows)\/(genres|studios)$/, async (m, nav) => {
  const door = DOORS[m[1]], type = m[1] === "movies" ? "Movie" : "Series";
  const label = m[2] === "genres" ? "Genres" : m[1] === "shows" ? "Networks" : "Studios";
  B.page().innerHTML = B.top(door.name, door.color) + `<div class="wrap"><div class="h1${tabH()}">${label}</div><div id="t">${B.spinner("wall")}</div></div>`;
  B.wireTop();
  const r = await B.get(`/${m[2] === "genres" ? "Genres" : "Studios"}?userId=${B.uid()}&IncludeItemTypes=${type}&Recursive=true&SortBy=SortName`);
  if (!B.alive(nav)) return;
  const key = m[2] === "genres" ? "genre" : "studio";
  $("#t").innerHTML = `<div class="grid tiles">${(r.Items || []).map((g) => genreTile(`#/grid/${m[1]}?${key}=${enc(g.Name)}&title=${enc(g.Name)}`, g.Name)).join("") || '<div class="empty">Nothing here yet.</div>'}</div>`;
  if (key === "genre") paintGenreArt(nav, `IncludeItemTypes=${type}`);
});

// Glowfin Famous lists (Idea Box 28, Ben 2026-11-24): IMDb Top 250, Oscars, Palme d'Or, Emmys. Tower gathers them
// weekly (benflix_famous.py). Titles on Glowfin say so; the rest get the Ask button. Not on Kids.
B.route(/^\/famous\/(movies|shows)$/, async (m, nav) => {
  const door = DOORS[m[1]];
  B.page().innerHTML = B.top(door.name, door.color) + `<div class="rows" id="rows" style="padding-top:8px">${B.spinner("rows")}</div>`;
  B.wireTop();
  if (B.me && B.me.kids) { $("#rows").innerHTML = '<div class="wrap"><div class="empty">Famous lists are not on Kids.</div></div>'; return; }
  let r = null;
  for (let tries = 0; tries < 12; tries++) {
    r = await B.call("GET", `api/famous/${m[1]}`).catch(() => null);
    if (!B.alive(nav)) return;
    if (!r || (r.rows || []).length) break;
    $("#rows").innerHTML = '<div class="wrap"><div class="empty gather">Tower is gathering the famous lists. This takes a few minutes the first time.<i class="scanline"></i></div></div>';
    await new Promise((ok) => setTimeout(ok, 20000));
    if (!B.alive(nav)) return;
  }
  if (!r) { $("#rows").innerHTML = '<div class="wrap"><div class="empty">Could not reach Tower for the famous lists. Try again in a minute.</div></div>'; return; }
  const card = (it) => B.askCard({ mediaType: it.mediaType, id: it.id, title: it.title, posterPath: it.posterPath, releaseDate: it.year ? it.year + "-01-01" : "", mediaInfo: it.jellyfinId ? { status: 5, jellyfinMediaId: it.jellyfinId } : null });
  pageRows((r.rows || []).map((row) => B.row(row.title, row.items.map(card), { note: `you have ${row.have} of ${row.total}` })));
});

// ---------- the All movies / All shows grid ----------
const SORTS = {
  movies: [["added", "Newest first"], ["az", "A to Z"], ["year", "By year"], ["score", "Best first"], ["length", "Shortest first"]],
  shows: [["episode", "Newest episode first"], ["newshow", "Newest show first"], ["az", "A to Z"], ["year", "By year"], ["score", "Best first"]],
};
// The words in Find a movie, Find a show and Find an anime (Ben 2026-12-28): which titles each one finds, and how that is
// said ("64 funny movies", "12 movies for the family"). The app has the same ones (Finds.kt), change both.
const inGenre = (...names) => (it) => (it.Genres || []).some((g) => names.some((n) => n.toLowerCase() === g.toLowerCase()));
const shortAs = (most) => (it) => { const m = B.minutes(it.RunTimeTicks); return m > 0 && m <= most; };
const FINDS = {
  funny: { kind: "funny", keeps: inGenre("Comedy") },
  scary: { kind: "scary", keeps: inGenre("Horror") },
  crime: { kind: "crime", keeps: inGenre("Crime", "Mystery") },
  action: { kind: "action", keeps: inGenre("Action", "Action & Adventure") },
  romance: { kind: "romance", keeps: inGenre("Romance") },
  dubbed: { kind: "dubbed", keeps: (it) => B.sdDub(B.sdInfo(it.Id)) },
  family: { after: "for the family", keeps: inGenre("Family", "Kids") },
  true: { after: "about something true", keeps: (it, known) => known.has(it.Id) || inGenre("Documentary", "Biography")(it) },
  short: { keeps: null },
};
const TRUE_TAGS = "based on true story|based on a true story";
B.route(/^\/grid\/(movies|shows)/, async (m, nav) => {
  const doorKey = m[1], door = DOORS[doorKey];
  // New UI 4: Anime's My List holds shows and movies together
  const animeList = B.q("mine") === "1" && B.q("anime") === "only";
  // Find an anime looks through both as well; Everything there too
  const animeAll = B.q("anime") === "only" && B.q("both") === "1";
  const find = Object.prototype.hasOwnProperty.call(FINDS, B.q("find") || "") ? FINDS[B.q("find")] : null, films = doorKey === "movies";
  const finds = !find ? null : find.keeps ? find : films ? { kind: "short", keeps: shortAs(B.topLine.SHORT) } : { after: "with short episodes", keeps: (it, known) => known.has(it.Id) || shortAs(30)(it) };
  const type = B.q("type") || (animeList || animeAll ? "Series,Movie" : doorKey === "movies" ? "Movie" : "Series");
  const title = B.q("title") || "Everything";
  const saved = B.webSettings()["grid-" + doorKey] || {};
  const st = {
    sort: B.q("sort") || (finds ? "score" : B.q("title") ? (doorKey === "movies" ? "added" : "episode") : saved.sort || (doorKey === "movies" ? "added" : "episode")),
    genre: B.q("genre") || "", studio: B.q("studio") || "", anime: B.q("anime") || (B.q("title") ? "all" : saved.anime || "all"),
    watched: "all", text: "", mine: B.q("mine") === "1", tag: B.q("tag") || "",
    voices: B.q("voices") || saved.voices || "all",
  };
  // Sub and dub (Ben 2026-12-18, D1): the Anime Shows and Movies tabs get a Voices pick (All / Dubbed / Sub only),
  // remembered per profile. It reads Tower's one sub and dub list (the same one the TV and phone read).
  const voicesOn = st.anime === "only" && type !== "BoxSet" && B.q("find") !== "dubbed";
  if (!voicesOn) st.voices = "all";
  if (B.q("q")) st.text = B.q("q");
  // Full check 2K (Ben 2026-12-21): the Anime grids belong to the Anime page, so that's the name at the top
  const place = st.anime === "only" && B.q("anime") ? "Anime" : door.name;
  // On phones the picks slide sideways, so the count and Show everything get a line of their own
  const tally = '<button class="greset hidden" id="gReset">Show everything</button><span class="gcount" id="gCount"></span>';
  B.page().innerHTML = B.top(place, door.color) + `<div class="wrap" style="padding-bottom:0"><div class="h1${tabH()}">${esc(title)}</div></div>
    <div class="gridbar" style="--accent:${door.color}">
      <button class="chip on" id="gSort"></button>
      ${type === "BoxSet" ? "" : `<button class="chip ${st.genre ? "on" : ""}" id="gGenre">${esc(st.genre || "Genre")}</button>
      ${B.q("anime") ? "" : `<button class="chip ${st.anime !== "all" ? "on" : ""}" id="gAnime"></button>`}
      <button class="chip" id="gWatched"></button>`}
      ${voicesOn ? `<span class="gvoices" id="gVoices"><span class="dim">Voices</span>${[["all", "All"], ["dub", "Dubbed"], ["sub", "Sub only"]].map(([v, l]) => `<button class="chip" data-v="${v}">${l}</button>`).join("")}</span>` : ""}
      <input class="search-in" id="gText" placeholder="Search ${place === "Anime" ? "anime" : esc(door.name.toLowerCase())}" value="${esc(st.text)}">
      ${B.phoneLayout() ? "" : tally}
    </div>
    ${B.phoneLayout() ? `<div class="gtally">${tally}</div>` : ""}
    <div class="slim" id="slim">&nbsp;</div>
    <div class="grid-wrap${st.anime === "only" ? " big-cards" : ""}"><div class="grid-body" id="gBody">${B.spinner("wall")}</div><div class="letters hidden" id="letters"></div></div>`;
  // Polish round 4 L5 (Ben 2026-12-15): when the lit tab already says this page's name ("All movies"), the big name
  // under it goes, so the page stops saying it three times and the filters sit right under the tabs. (tabH() only
  // caught a tab whose link was this exact address, and the All movies tab carries extra words in its link.)
  const litTab = $("#page > .pfilters a.on") || $("#page > .ptabs a.on .lg"), bigName = $("#page > .wrap > .h1");
  if (bigName && ((litTab && litTab.textContent.trim().toLowerCase() === title.toLowerCase()) || place.toLowerCase() === title.toLowerCase())) bigName.classList.add("tabh");
  B.wireTop();
  // Easier to use e4 (Ben 2026-12-26): every pick opens its choices and keeps its name
  const labels = { all: "Shown", only: "Only anime", hide: "Hidden" };
  // 23: movies have the pick too, in their own words
  const wlabels = doorKey === "movies"
    ? { all: "Everything", notstarted: "Not seen yet", watching: "Part way through", finished: "Seen" }
    : { all: "Everything", notstarted: "Not started", watching: "Part way through", finished: "Finished" };
  const paintChips = () => {
    $("#gSort").textContent = "Sort: " + SORTS[doorKey].find((s) => s[0] === st.sort)[1];
    if ($("#gAnime")) { $("#gAnime").textContent = "Anime: " + labels[st.anime]; $("#gAnime").classList.toggle("on", st.anime !== "all"); }
    if ($("#gWatched")) { $("#gWatched").textContent = (doorKey === "movies" ? "Watched: " : "Watching: ") + wlabels[st.watched]; $("#gWatched").classList.toggle("on", st.watched !== "all"); }
    if ($("#gGenre")) { $("#gGenre").textContent = st.genre || "Genre"; $("#gGenre").classList.toggle("on", !!st.genre); }
    document.querySelectorAll("#gVoices [data-v]").forEach((b) => b.classList.toggle("on", b.dataset.v === st.voices));
  };
  if (!SORTS[doorKey].some((s) => s[0] === st.sort)) st.sort = SORTS[doorKey][0][0];
  paintChips();
  const remember = () => { if (!B.q("title")) B.setWebSetting("grid-" + doorKey, { sort: st.sort, anime: st.anime, voices: voicesOn ? st.voices : saved.voices }); };

  // My List also holds titles that aren't on Glowfin yet (2026-11-21): a row on top with where each ask is.
  // When one arrives Tower puts it on the real My List by itself.
  if (st.mine && !animeList && type !== "BoxSet" && !B.me.kids) {
    B.call("GET", "api/asks/wish").then((w) => {
      const mine = ((w && w.items) || []).filter((x) => x.type === (type === "Movie" ? "movie" : "tv"));
      const bar = $(".gridbar");
      if (!mine.length || !B.alive(nav) || !bar || $("#wishRow")) return;
      bar.insertAdjacentHTML("beforebegin", `<div id="wishRow">${B.row("On your list, not on Glowfin yet", mine.map((x) => B.askCard({ mediaType: x.type, id: x.tmdb, title: x.title, posterPath: x.poster })))}</div>`);
    }).catch(() => {});
  }

  // Everything in the door, once, with which items are anime
  const all = await B.cached(`grid-${doorKey}-${type}-${st.mine}-${st.studio}-${st.tag}`, 300000, async () => {
    const libs = animeList || animeAll ? (await B.views()).filter(B.isAnimeLib) : await B.libs(doorKey);
    // Speed batch 14 (14A): no descriptions (the wall never shows one, and they were most of the download), and
    // every library asked at once instead of one after another
    const F = "Genres,ProductionYear,DateCreated,DateLastContentAdded,CommunityRating,CriticRating,RunTimeTicks,OfficialRating,ChildCount,Status,EndDate,SortName";
    const extra = (st.mine ? "&Filters=IsFavorite" : "") + (st.studio ? `&Studios=${enc(st.studio)}` : "") + (st.tag ? `&Tags=${enc(st.tag)}` : "");
    const out = [];
    if (type === "BoxSet") {
      const r = await B.get(`/Items?userId=${B.uid()}&IncludeItemTypes=BoxSet&Recursive=true&Fields=${F}${extra}`);
      return B.keep(r.Items || []);
    }
    const answers = await Promise.all(libs.map((l) => B.get(`/Items?userId=${B.uid()}&ParentId=${l.Id}&IncludeItemTypes=${type}&Recursive=true&EnableTotalRecordCount=false&Fields=${F}${extra}`)));
    answers.forEach((r, i) => (r.Items || []).forEach((it) => { it._anime = B.isAnimeLib(libs[i]); out.push(it); }));
    return B.keep(out);
  });
  if (!B.alive(nav)) return;
  // True stories: the ones Jellyfin has the words "based on a true story" for (Dubbed: Tower's sub and dub list)
  const known = B.q("find") !== "true" ? new Set() : new Set((await B.cached(`truestories-${doorKey}`, 1800000, () =>
    B.get(`/Items?userId=${B.uid()}&IncludeItemTypes=${type}&Recursive=true&Tags=${enc(TRUE_TAGS)}&EnableImages=false&EnableUserData=false&EnableTotalRecordCount=false`)).catch(() => ({})) || {}).Items?.map((x) => x.Id));
  // Short episodes: many shows have no length of their own, so their second episode says it (a first one is often double)
  if (B.q("find") === "short" && !films) ((await B.cached("shortshows", 1800000, () =>
    B.get(`/Items?userId=${B.uid()}&IncludeItemTypes=Episode&Recursive=true&ParentIndexNumber=1&IndexNumber=2&EnableImages=false&EnableUserData=false&EnableTotalRecordCount=false`)).catch(() => ({})) || {}).Items || []).filter(shortAs(30)).forEach((e) => known.add(e.SeriesId));
  if (B.q("find") === "dubbed") await B.subDubSoon(4000).catch(() => {});
  if (!B.alive(nav)) return;
  const genres = [...new Set(all.flatMap((it) => it.Genres || []))].sort();
  const now = Date.now();
  const sorters = {
    added: (a, b) => new Date(b.DateCreated) - new Date(a.DateCreated),
    newshow: (a, b) => new Date(b.DateCreated) - new Date(a.DateCreated),
    episode: (a, b) => new Date(b.DateLastContentAdded || b.DateCreated) - new Date(a.DateLastContentAdded || a.DateCreated),
    az: (a, b) => (a.SortName || a.Name).localeCompare(b.SortName || b.Name),
    year: (a, b) => (b.ProductionYear || 0) - (a.ProductionYear || 0),
    score: (a, b) => (b.CommunityRating || 0) - (a.CommunityRating || 0),
    length: (a, b) => (a.RunTimeTicks || Infinity) - (b.RunTimeTicks || Infinity),
  };
  const heading = (it) => {
    if (finds && st.sort === "score") return ""; // what a word finds goes on in one piece
    if (st.sort === "az") { const c = (it.SortName || it.Name || "#").charAt(0).toUpperCase(); return /[A-Z]/.test(c) ? c : "#"; }
    if (st.sort === "year") return it.ProductionYear ? String(it.ProductionYear) : "Year unknown";
    if (st.sort === "added" || st.sort === "newshow" || st.sort === "episode") {
      const d = new Date(st.sort === "episode" ? it.DateLastContentAdded || it.DateCreated : it.DateCreated);
      const days = (now - d) / 86400000;
      if (days < 7) return "This week";
      if (days < 31) return "Earlier this month";
      return d.toLocaleDateString([], { month: "long", year: "numeric" });
    }
    if (st.sort === "score") return it.CommunityRating ? `${Math.floor(it.CommunityRating)} and up` : "No score";
    if (st.sort === "length") {
      const m = B.minutes(it.RunTimeTicks);
      return !m ? "Length unknown" : m < 90 ? "Under 90 minutes" : m <= 120 ? "90 minutes to 2 hours" : "Over 2 hours";
    }
    return "";
  };
  // Easier to use 22 (Ben 2026-12-26): every order has places to jump to down the right edge, not only A to Z. Older
  // months fold into their year, so the list stays short (the same names as the app's GridJumps.kt).
  const year = new Date(now).getFullYear();
  const jumpName = (h) => {
    if (st.sort === "score") return /^\d/.test(h) ? h.split(" ")[0] + "+" : "?";
    if (st.sort === "length") return { "Under 90 minutes": "Short", "90 minutes to 2 hours": "2h", "Over 2 hours": "Long" }[h] || "?";
    if (h === "Year unknown") return "?";
    if (h === "This week") return "New";
    if (h === "Earlier this month") return new Date(now).toLocaleDateString([], { month: "short" });
    const month = h.match(/^(.+) (\d{4})$/);
    return month ? (+month[2] === year ? month[1].slice(0, 3) : month[2]) : h;
  };
  let jumps = [];
  let shown = [], drawn = 0;
  const draw = () => {
    const text = st.text.trim().toLowerCase();
    shown = all.filter((it) => (!finds || finds.keeps(it, known)) &&
      (!st.genre || (it.Genres || []).includes(st.genre)) &&
      (st.anime === "all" || (st.anime === "only" ? it._anime : !it._anime)) &&
      (st.voices === "all" || (() => { const x = B.sdInfo(it.Id); return st.voices === "dub" ? B.sdDub(x) : !!x && !B.sdDub(x); })()) &&
      (!text || (it.Name || "").toLowerCase().includes(text)) &&
      (st.watched === "all" || (() => {
        const ud = it.UserData || {};
        if (st.watched === "finished") return ud.Played;
        // (a movie you stopped part way through isn't seen yet either)
        if (doorKey === "movies") return !ud.Played && (st.watched === "notstarted" || ud.PlaybackPositionTicks > 0);
        if (st.watched === "notstarted") return !ud.Played && (ud.UnplayedItemCount == null || ud.UnplayedItemCount === it.RecursiveItemCount || !ud.PlayedPercentage) && !ud.LastPlayedDate;
        return !ud.Played && !!ud.LastPlayedDate;
      })())
    ).sort(sorters[st.sort]);
    drawn = 0;
    // How many the picks hide (typing in the search box is not a pick)
    const filtered = !!st.genre || st.watched !== "all" || st.voices !== "all" || (st.anime !== "all" && !B.q("anime"));
    const hidden = filtered && !text ? all.filter((it) => !finds || finds.keeps(it, known)).length - shown.length : 0;
    // Calm M7 (Ben 2026-12-02): an empty My List says how to add to it
    const emptyText = st.mine && !all.length
      ? `Nothing on your list yet. ${matchMedia("(hover: none)").matches ? "Open any title and tap My List." : "Open any title and press My List."}`
      // V16 (Ben 2026-12-14): an empty Collections tab (or a library with nothing yet) says so, not "try another genre"
      : !all.length && type === "BoxSet" ? "No movie sets yet. Movie series show up here once Tower groups them into a set."
      : !all.length ? `Nothing here yet. Once Tower has some, they show up here.`
      : hidden ? `Your picks above hide all ${hidden}. Show everything brings them back.`
      : "Nothing matches. Try another genre, or clear the search box.";
    $("#gBody").innerHTML = shown.length ? "" : `<div class="empty">${emptyText}</div>`;
    // Calm M3: how many, quietly on the right ("120 movies · 48 watched")
    const one = shown.length === 1, base = type === "BoxSet" ? (one ? "set" : "sets") : animeAll ? "anime" : B.q("anime") === "only" && type === "Movie" ? (one ? "anime movie" : "anime movies") : type === "Movie" ? (one ? "movie" : "movies") : one ? "show" : "shows";
    const noun = [finds && finds.kind, base, finds && finds.after].filter(Boolean).join(" ");
    const seen = shown.filter((it) => (it.UserData || {}).Played).length;
    if ($("#gCount")) $("#gCount").textContent = shown.length ? `${shown.length.toLocaleString()} ${noun}${hidden ? ` · ${hidden} hidden` : seen ? ` · ${seen} watched` : ""}` : "";
    $("#gReset").classList.toggle("hidden", !filtered);
    more();
    jumps = [];
    let was = null;
    shown.forEach((it) => {
      const h = heading(it);
      if (!h || h === was) return;
      was = h;
      const name = jumpName(h), last = jumps[jumps.length - 1];
      if (last && last.name === name) last.heads.push(h); else jumps.push({ name, heads: [h] });
    });
    const L = $("#letters");
    L.classList.toggle("hidden", jumps.length < 2);
    // A phone has room for so many: the rest are left out, but a finger sliding down still reaches them
    const every = B.phoneLayout() ? Math.ceil(jumps.length / Math.max(2, Math.floor((innerHeight - 365) / 16))) : 1;
    L.innerHTML = jumps.map((j, i) => `<button data-j="${i}"${i % every ? " hidden" : ""}>${esc(j.name)}</button>`).join("");
    L.dataset.every = every;
    mark();
  };
  const under = () => { const bar = $(".gridbar"); return bar ? bar.offsetHeight + (parseFloat(getComputedStyle(bar).top) || 0) : 0; };
  // The place you're in is aqua
  const mark = () => {
    const L = $("#letters"); if (!L || jumps.length < 2) return;
    const line = under() + 24;
    let h = jumps[0].heads[0];
    for (const el of document.querySelectorAll("#gBody .grid-head")) { if (el.getBoundingClientRect().top > line) break; h = el.dataset.h; }
    const every = +L.dataset.every || 1, at = jumps.findIndex((j) => j.heads.includes(h)), on = at - (at % every);
    L.querySelectorAll("button").forEach((b) => {
      const here = +b.dataset.j === on;
      if (here && !b.classList.contains("on") && L.scrollHeight > L.clientHeight) L.scrollTop = b.offsetTop - L.clientHeight / 2;
      b.classList.toggle("on", here);
    });
  };
  const more = () => {
    const body = $("#gBody"); if (!body) return;
    const next = shown.slice(drawn, drawn + 120);
    if (!next.length) return;
    let html = "", last = drawn ? heading(shown[drawn - 1]) : null, open = false;
    next.forEach((it) => {
      const h = heading(it);
      if (h && h !== last) { if (open) html += "</div>"; html += `<div class="grid-head" data-h="${esc(h)}">${esc(h)}</div><div class="grid">`; open = true; last = h; }
      else if (!open) { html += `<div class="grid">`; open = true; }
      html += B.posterCard(it);
    });
    if (open) html += "</div>";
    body.insertAdjacentHTML("beforeend", html);
    drawn += next.length;
  };
  const onScroll = () => { if (window.innerHeight + window.scrollY > document.body.scrollHeight - 900) more(); mark(); };
  window.addEventListener("scroll", onScroll);
  B.onLeave(() => window.removeEventListener("scroll", onScroll));
  // Slim line: what the poster you point at is
  // (#page stays the same element on every page, so take this away again when you leave)
  const onPoint = (e) => {
    const c = e.target.closest(".poster[data-id]"); if (!c || !$("#slim")) return;
    const it = B.items[c.dataset.id]; if (!it) return;
    // Calm M5 (Ben 2026-12-02): a collection says how many movies it has and how many you've seen
    if (it.Type === "BoxSet") {
      const n = it.ChildCount || 0, left = (it.UserData || {}).UnplayedItemCount;
      const box = [n ? `${n} ${n === 1 ? "movie" : "movies"}` : "", n && left != null ? `${Math.max(0, n - left)} watched` : ""].filter(Boolean);
      $("#slim").innerHTML = `<b>${esc(it.Name)}</b>${box.length ? " · " + esc(box.join(" · ")) : ""}`;
      return;
    }
    const bits = [it.ProductionYear, it.RunTimeTicks && it.Type === "Movie" ? B.len(B.minutes(it.RunTimeTicks)) : it.ChildCount ? B.many(it.ChildCount, "season") : "", it.Status === "Ended" ? "Ended" : it.Status === "Continuing" ? "Airing" : "", (it.Genres || []).slice(0, 2).join(", "), it.CommunityRating ? `${it.CommunityRating.toFixed(1)} IMDb` : ""].filter(Boolean);
    $("#slim").innerHTML = `<b>${esc(it.Name)}</b> · ${esc(bits.join(" · "))}`;
  };
  B.page().addEventListener("mouseover", onPoint);
  B.onLeave(() => B.page().removeEventListener("mouseover", onPoint));
  const jump = (i, smooth) => {
    const j = jumps[i]; if (!j) return;
    const find = () => [...document.querySelectorAll("#gBody .grid-head")].find((el) => el.dataset.h === j.heads[0]);
    while (!find() && drawn < shown.length) more();
    const h = find();
    if (h) window.scrollTo({ top: h.getBoundingClientRect().top + window.scrollY - under() - 8, behavior: smooth ? "smooth" : "instant" });
  };
  const L = $("#letters");
  let slid = false;
  L.onclick = (e) => { const b = e.target.closest("[data-j]"); if (b && !slid) jump(+b.dataset.j, true); slid = false; };
  // A finger can slide down the edge: the grid follows, with the place's name big beside it
  let at = -1;
  const slide = (e) => {
    const box = L.getBoundingClientRect();
    const i = Math.max(0, Math.min(jumps.length - 1, Math.floor(((e.clientY - box.top) / box.height) * jumps.length)));
    let big = $("#jumpBig");
    if (!big) { big = document.createElement("div"); big.id = "jumpBig"; big.className = "jumpbig"; B.page().appendChild(big); }
    big.style.top = Math.max(box.top, Math.min(box.bottom, e.clientY)) + "px";
    if (i === at) return;
    at = i; big.textContent = jumps[i].name; jump(i, false);
  };
  const letGo = () => { at = -1; const big = $("#jumpBig"); if (big) big.remove(); };
  L.onpointerdown = (e) => { if (e.pointerType === "mouse" || !jumps.length) return; slid = true; L.setPointerCapture(e.pointerId); slide(e); };
  L.onpointermove = (e) => { if (at >= 0) slide(e); };
  L.onpointerup = L.onpointercancel = letGo;
  $("#gSort").onclick = (e) => B.dropdown(e.currentTarget, SORTS[doorKey].map(([v, l]) => ({ value: v, label: l })), st.sort, (v) => { st.sort = v; remember(); paintChips(); draw(); });
  if ($("#gGenre")) $("#gGenre").onclick = (e) => B.dropdown(e.currentTarget, [{ value: "", label: "Every genre" }, ...genres.map((g) => ({ value: g, label: g }))], st.genre, (v) => { st.genre = v; paintChips(); draw(); });
  const choices = (o) => Object.entries(o).map(([value, label]) => ({ value, label }));
  if ($("#gAnime")) $("#gAnime").onclick = (e) => B.dropdown(e.currentTarget, choices(labels), st.anime, (v) => { st.anime = v; remember(); paintChips(); draw(); });
  if ($("#gVoices")) {
    $("#gVoices").onclick = (e) => { const b = e.target.closest("[data-v]"); if (!b) return; st.voices = b.dataset.v; remember(); paintChips(); draw(); };
    // The list may still be on its way: draw again once it is here, so Dubbed and Sub only fill in
    if (!Object.keys(B.sd).length) B.subDub().then(() => { if (B.alive(nav) && st.voices !== "all") draw(); }).catch(() => {});
  }
  if ($("#gWatched")) $("#gWatched").onclick = (e) => B.dropdown(e.currentTarget, choices(wlabels), st.watched, (v) => { st.watched = v; paintChips(); draw(); });
  $("#gReset").onclick = () => { st.genre = ""; st.watched = "all"; st.voices = "all"; if (!B.q("anime")) st.anime = "all"; remember(); paintChips(); draw(); };
  let tt;
  $("#gText").oninput = (e) => { clearTimeout(tt); tt = setTimeout(() => { st.text = e.target.value; draw(); }, 200); };
  draw();
});

// ---------- buttons shared by the movie and show pages ----------
// Easier to use e2 (Ben 2026-12-26): the button says when a title is on the list
B.listWord = (on) => (on ? "On My List" : "My List");
B.toggleList = async (it, btn) => {
  const on = !(it.UserData && it.UserData.IsFavorite);
  await B.jf(on ? "POST" : "DELETE", `/UserFavoriteItems/${it.Id}?userId=${B.uid()}`).catch(() => B.jf(on ? "POST" : "DELETE", `/Users/${B.uid()}/FavoriteItems/${it.Id}`));
  it.UserData = Object.assign({}, it.UserData, { IsFavorite: on });
  if (btn) btn.innerHTML = `${I(on ? "check" : "plus")} <span>${B.listWord(on)}</span>`;
  B.toast(on ? "Added to My List." : "Taken off My List.");
};
// Ben 2026-11-22: the Rate button shows the choice you just made right away (Liked / Loved / Not for me), instead
// of going back to "Rate". "Loved" lives in the person's saved prefs (benflix.loved), read once.
const lovedIds = new Set();
let lovedLoad = null;
// Picked in the welcome: "Love it" on each of them at once
B.loveAll = async (ids) => {
  await Promise.all(ids.map((id) => B.jf("POST", `/UserItems/${id}/Rating?userId=${B.uid()}&likes=true`).catch(() => B.jf("POST", `/Users/${B.uid()}/Items/${id}/Rating?likes=true`)).catch(() => {})));
  await B.savePrefs((c) => { const map = loadJsonStr(c["benflix.loved"]); ids.forEach((id) => { map[id] = 1; }); c["benflix.loved"] = JSON.stringify(map); });
  ids.forEach((id) => lovedIds.add(id));
};
const loadLoved = B.loadLoved = () => lovedLoad || (lovedLoad = B.prefs().then((p) => { Object.keys(loadJsonStr((p.CustomPrefs || {})["benflix.loved"])).forEach((id) => lovedIds.add(id)); }).catch(() => {}));
B.rateLabel = (it) => { const l = (it.UserData || {}).Likes; return l === false ? "Not for me" : l === true ? (lovedIds.has(it.Id) ? "Loved" : "Liked") : "Rate"; };
// Easier to use 16 (Ben 2026-12-26): "Not for me" shows a thumbs down, everything else a thumbs up
B.rateIcon = (it) => (it.UserData || {}).Likes === false ? "thumbdown" : "thumb";
const showRateLabel = (it) => {
  const b = document.querySelector("#bRate"), sp = b && b.querySelector("span"), pic = b && b.querySelector("svg");
  if (sp) sp.textContent = B.rateLabel(it);
  if (pic) pic.outerHTML = I(B.rateIcon(it));
};
B.rateButton = (it) => { loadLoved().then(() => showRateLabel(it)); return { id: "bRate", label: B.rateLabel(it), icon: B.rateIcon(it), onClick: () => B.rate(it) }; };
B.rate = (it) => {
  const ud = it.UserData || {};
  const cur = ud.Likes === false ? "no" : ud.Likes === true ? (lovedIds.has(it.Id) || ud.Rating >= 9 ? "love" : "like") : "";
  const p = B.side(`<h3>Rate ${esc(it.Name)}</h3><p class="dim">Glowfin uses this to pick things for you.</p>
    <button class="opt ${cur === "no" ? "on" : ""}" data-r="no">Not for me</button><button class="opt ${cur === "like" ? "on" : ""}" data-r="like">I like it</button><button class="opt ${cur === "love" ? "on" : ""}" data-r="love">Love it</button>
    ${cur ? `<button class="opt" data-r="clear">Take my rating off</button>` : ""}`);
  p.onclick = (e) => {
    const b = e.target.closest("[data-r]"); if (!b) return;
    B.closeAll();
    const r = b.dataset.r;
    // Show the choice on the button straight away; the server catches up behind it
    it.UserData = Object.assign({}, it.UserData, { Likes: r === "clear" ? null : r !== "no" });
    const wasLoved = lovedIds.has(it.Id); // it was loved before, so taking that back is saved too
    if (r === "love") lovedIds.add(it.Id); else lovedIds.delete(it.Id);
    showRateLabel(it);
    B.busy(null, async () => {
      if (r === "clear") await B.jf("DELETE", `/UserItems/${it.Id}/Rating?userId=${B.uid()}`).catch(() => B.jf("DELETE", `/Users/${B.uid()}/Items/${it.Id}/Rating`));
      else await B.jf("POST", `/UserItems/${it.Id}/Rating?userId=${B.uid()}&likes=${r !== "no"}`).catch(() => B.jf("POST", `/Users/${B.uid()}/Items/${it.Id}/Rating?likes=${r !== "no"}`));
      it.UserData = Object.assign({}, it.UserData, { Likes: r === "clear" ? null : r !== "no" });
      if (r === "love" || wasLoved) await B.savePrefs((c) => { const map = loadJsonStr(c["benflix.loved"]); if (r === "love") map[it.Id] = 1; else delete map[it.Id]; c["benflix.loved"] = Object.keys(map).length ? JSON.stringify(map) : null; }).catch(() => {});
      return r === "clear" ? "Rating taken off." : "Thanks, saved.";
    });
  };
};
function loadJsonStr(s) { try { return JSON.parse(s) || {}; } catch (e) { return {}; } }
B.markWatched = async (it, played) => {
  await B.jf(played ? "POST" : "DELETE", `/UserPlayedItems/${it.Id}?userId=${B.uid()}`).catch(() => B.jf(played ? "POST" : "DELETE", `/Users/${B.uid()}/PlayedItems/${it.Id}`));
  it.UserData = Object.assign({}, it.UserData, { Played: played });
};
// Glowfin (Idea Box 26): clear only the saved spot, so it leaves Keep watching but stays unwatched
B.forgetSpot = async (it) => {
  await B.jf("POST", `/UserItems/${it.Id}/UserData?userId=${B.uid()}`, { PlaybackPositionTicks: 0 });
  it.UserData = Object.assign({}, it.UserData, { PlaybackPositionTicks: 0, PlayedPercentage: 0 });
};
B.trailer = async (it) => {
  try {
    const local = it.LocalTrailerCount ? await B.get(`/Items/${it.Id}/LocalTrailers?userId=${B.uid()}`) : [];
    if (local && local.length) return B.go(`#/play/${local[0].Id}?trailer=1`);
  } catch (e) {}
  const yt = (it.RemoteTrailers || []).map((t) => t.Url).find((u) => /youtu/.test(u || ""));
  if (!yt) return B.toast("No trailer for this one yet.");
  const id = (yt.match(/(?:v=|youtu\.be\/|embed\/)([\w-]{11})/) || [])[1];
  B.closeAll(); B.shade();
  const mdl = document.createElement("div");
  mdl.className = "modal"; mdl.style.width = "min(1100px, calc(100vw - 32px))"; mdl.style.padding = "0"; mdl.style.overflow = "hidden";
  mdl.innerHTML = id ? `<iframe style="display:block;width:100%;aspect-ratio:16/9;border:0" src="https://www.youtube-nocookie.com/embed/${id}?autoplay=1" allow="autoplay; fullscreen" allowfullscreen></iframe><p style="margin:0;padding:10px 16px;text-align:right"><a href="https://www.youtube.com/watch?v=${id}" target="_blank" rel="noopener">Stuttering? Open on YouTube</a></p>` : `<p style="padding:20px"><a href="${esc(yt)}" target="_blank" rel="noopener">Open the trailer</a></p>`;
  document.body.appendChild(mdl);
};
B.peopleRow = (it) => {
  const cast = (it.People || []).filter((p) => p.Type === "Actor").slice(0, 20);
  if (!cast.length) return "";
  return `<section class="rowx people-row"><h3>Cast and crew</h3><div class="strip">${cast.map((p) => `<a class="person-c" href="#/person/${p.Id}"><span class="pic" style="${p.PrimaryImageTag ? `background-image:url('${B.img(p.Id, "Primary", { h: 240, tag: p.PrimaryImageTag })}')` : ""}">${p.PrimaryImageTag ? "" : esc(B.initials(p.Name))}</span>${esc(p.Name)}<small>${esc(p.Role || "")}</small></a>`).join("")}</div></section>`;
};
// Easier to use 24 (Ben 2026-12-26): genres, the studio or network, and the director or creator can be pressed. Each
// opens everything on Glowfin with it (not in Kids)
B.facts = async (it) => {
  const f = [];
  const show = it.Type === "Series";
  const door = show ? "shows" : "movies", easy = !!(B.me && B.me.kids);
  const linked = (list) => easy ? "" : list.map(([name, href]) => `<a class="fact-go" href="${esc(href)}">${esc(name)}</a>`).join(" ");
  const makers = (it.People || []).filter((p) => p.Type === (show ? "Creator" : "Director") && p.Id && p.Name).slice(0, 2);
  if (makers.length && !easy) f.push([show ? "Created by" : "Director", "", linked(makers.map((p) => [p.Name, `#/person/${p.Id}`]))]);
  const studios = (it.Studios || []).map((s) => s.Name).filter(Boolean).slice(0, 2);
  if (studios.length) f.push([show ? "Network" : "Studio", studios.join(", "), linked(studios.map((s) => [s, `#/grid/${door}?studio=${enc(s)}&title=${enc(s)}`]))]);
  if (it.PremiereDate) f.push([show ? "First aired" : "Released", B.day(it.PremiereDate)]);
  if (it.Genres && it.Genres.length) f.push(["Genres", it.Genres.join(", "), linked(it.Genres.map((g) => [g, `#/grid/${door}?genre=${enc(g)}&title=${enc(g + " " + door)}`]))]);
  if (it.ProductionLocations && it.ProductionLocations.length) f.push(["Country", it.ProductionLocations[0]]);
  const ms = (it.MediaSources || [])[0];
  if (ms && B.me.admin) {
    const v = (ms.MediaStreams || []).find((s) => s.Type === "Video");
    f.push(["File", (ms.Path || "").split("/").pop()]);
    if (ms.Size) f.push(["Size", (ms.Size / 1073741824).toFixed(1) + " GB"]);
    if (v) f.push(["Video", [v.Width && v.Height ? `${v.Width}×${v.Height}` : "", (v.Codec || "").toUpperCase(), v.VideoRangeType && v.VideoRangeType !== "SDR" ? v.VideoRangeType : ""].filter(Boolean).join(" · ")]);
  }
  if (!f.length) return "";
  return `<section class="rowx"><h3>Details</h3><div class="facts">${f.map(([k, v, links]) => `<div${k === "File" ? ` class="fact-file"` : ""}><b>${esc(k)}</b>${links || esc(v)}</div>`).join("")}</div></section>`;
};
B.audioLine = (it) => {
  const ms = (it.MediaSources || [])[0];
  const a = ms && (ms.MediaStreams || []).filter((s) => s.Type === "Audio");
  if (!a || !a.length) return "";
  // "und" (and "mis", "zxx", "mul") mean the file never said which language, so they are left out
  const unknown = (c) => !c || ["und", "undefined", "unk", "mis", "zxx", "mul", "qaa"].includes(String(c).toLowerCase());
  return [...new Set(a.map((s) => (unknown(s.Language) ? "" : s.DisplayLanguage || langName(s.Language))))].filter((x) => x && !unknown(x)).slice(0, 4).join(", ");
};
const langName = (code) => { try { return new Intl.DisplayNames(["en"], { type: "language" }).of(code); } catch (e) { return code; } };
B.langName = langName;

// ---------- movie page (Redesign 2 title page: js/title.js) ----------
B.route(/^\/movie\/([\w-]+)/, async (m, nav) => {
  // Back from the player: wait for the saved spot (a few seconds at most), so Resume shows straight away
  if (B.savingSpot) await B.savingSpot;
  if (!B.alive(nav)) return;
  const it = await B.get(`/Users/${B.uid()}/Items/${m[1]}?Fields=${B.FIELDS},People,Studios,MediaSources,ProductionLocations,RemoteTrailers,LocalTrailerCount,Chapters`).catch(() => B.get(`/Items/${m[1]}?userId=${B.uid()}&Fields=${B.FIELDS},People,MediaSources,RemoteTrailers`));
  if (!B.alive(nav)) return;
  B.items[it.Id] = it;
  const ud = it.UserData || {};
  const resume = ud.PlaybackPositionTicks > 0 && !ud.Played;
  const len = B.minutes(it.RunTimeTicks);
  const directors = (it.People || []).filter((p) => p.Type === "Director").map((p) => p.Name).slice(0, 2);
  const hasTrailer = !!(it.LocalTrailerCount || (it.RemoteTrailers || []).length);
  const scores = B.me.kids ? [] : [it.CommunityRating ? ["IMDb", (+it.CommunityRating).toFixed(1)] : null, it.CriticRating ? ["Rotten Tomatoes", Math.round(it.CriticRating) + "%"] : null];
  const audio = B.audioLine(it).split(",")[0];
  // Pick the cut (Idea Box 30): movies with more than one version get a button after Play naming the cut
  const cuts = (it.MediaSources || []).filter((x) => x.Id);
  let cutId = null; try { cutId = localStorage.getItem("glowfin.cut." + it.Id); } catch (e) {}
  const cut = cuts.find((x) => x.Id === cutId) || cuts[0];
  const cutQ = cuts.length > 1 && cut ? `source=${enc(cut.Id)}` : "";
  // Sub and dub (Ben 2026-12-18, D4 + D5): SUB | DUB in the facts line, which voices it has, and a Sub / Dub switch
  if (!Object.keys(B.sd).length) await B.subDubSoon(1500);
  const sd = B.sdInfo(it.Id);
  const sdMode = B.sdDub(sd) && B.sdSub(sd) ? (await B.dubMode(it.Id)) || "SUB" : null;
  if (!B.alive(nav)) return;
  const tp = B.titlePage({
    title: it.Name,
    original: it.OriginalTitle,
    color: DOORS.movies.color,
    logo: B.logoUrl(it),
    logoId: it.Id,
    tagline: (it.Taglines || [])[0],
    chips: B.qualityChips(it),
    picture: B.backdrop(it, 1920),
    light: B.poster(it, 160),
    rating: it.OfficialRating,
    // Jellyfin feel T2 (Ben 2026-12-16): when the film would finish if you pressed Play now (from where you are)
    info: [it.ProductionYear, len ? B.len(len) : "", len > 1 && !(B.me && B.me.kids) ? { endsIn: resume ? Math.max(1, B.minutes(it.RunTimeTicks - ud.PlaybackPositionTicks)) : len } : "", (it.Genres || []).slice(0, 2).join(" · "), B.sdLabel(sd)],
    status: B.sdLines(sd, false).join(" · "),
    // On a computer the page stands like Home, with the same words (Ben 2026-12-28)
    top: {
      line: B.topLine.about(it),
      facts: [it.ProductionYear, len ? B.len(len) : "", it.OfficialRating, ...(it.Genres || []).slice(0, 2), B.sdLabel(sd)],
      score: B.oneScore(it),
      more: B.tpStrip(scores.filter(Boolean).slice(1)),
    },
    buttons: [
      { label: (resume ? "Resume" : "Play") + B.voicesPlayWords(sd, sdMode), icon: "play", href: `#/play/${it.Id}${resume ? "?resume=1" : ""}${cutQ ? (resume ? "&" : "?") + cutQ : ""}`, note: resume ? `${B.len(B.minutes(it.RunTimeTicks - ud.PlaybackPositionTicks))} left` : "", left: resume ? `${B.len(B.minutes(it.RunTimeTicks - ud.PlaybackPositionTicks))} left` : "", pct: resume ? ud.PlayedPercentage || 0 : 0 },
      sdMode ? B.voicesButton(it.Id, sdMode, sd) : null,
      cuts.length > 1 && !B.me.kids ? { label: B.cutName(cut), icon: "film", note: `${cuts.length} cuts of this movie`, onClick: () => B.pickCut(it, cuts, cut) } : null,
      { label: "Trailer", icon: "trailer", off: hasTrailer ? "" : "No trailer for this one yet", onClick: () => B.trailer(it) },
      { id: "bList", label: B.listWord(ud.IsFavorite), icon: ud.IsFavorite ? "check" : "plus", onClick: (e, el) => B.toggleList(it, el) },
      B.me.kids ? null : B.rateButton(it),
      { label: "More", icon: "more", onClick: () => movieMore(it) },
    ].filter(Boolean),
    // Glowfin D1: story + scores up top, then rows: Cast and crew, More like this (+ collection), Ask for similar
    rows: true,
    // Calm title pages (batch 5): plain tabs Watch order, More like this, About (Cast and reviews sit inside About)
    calmTabs: true,
    open: "More like this",
    story: it.Overview,
    scores: B.tpStrip(scores),
    strip: B.tpStrip([audio ? [audio] : null, directors.length && B.me.kids ? ["Director", directors.join(", "), true] : null]),
    tabs: [
      { name: "Watch order", id: "tpWatch", html: "" },
      { name: "Cast", id: "tpCast", html: B.peopleRow(it), under: "tpOverview" },
      { name: "Reviews", id: "tpReviews", under: "tpOverview", load: (pane) => B.reviewsRow(pane, it, "movie", nav) },
      { name: "More like this", id: "below", load: async (pane) => {
        const similar = await q(`/Items/${it.Id}/Similar?userId=${B.uid()}&Limit=20&Fields=${B.FIELDS}`).catch(() => []);
        if (B.alive(nav)) pane.insertAdjacentHTML("afterbegin", B.row(B.calmLayout() ? "" : "More like this", similar.map((x) => B.posterCard(x))));
      } },
      { name: "Ask for similar", id: "tpAsk", skip: !!B.me.kids, under: "below" },
    ],
  });
  // Details (studio, release date, the file for you) under the whole story
  B.facts(it).then((html) => tp.setStoryExtra(html));
  // Watch order (Ben 2026-11-28): an anime movie's whole franchise in order
  // Calm (batch 5): every movie series, mixed order or anime, with where you are (Tower's /api/watchorder)
  const movieQuery = (it.ProviderIds || {}).Tmdb ? `tmdb=${encodeURIComponent(it.ProviderIds.Tmdb)}&kind=movie` : "";
  if (B.calmLayout()) B.watchOrderCalm($("#tpWatch"), it.Id, movieQuery, nav);
  else if (movieQuery) B.watchOrder($("#tpWatch"), movieQuery, nav, true);
  // In this collection, Ask for similar, and anime extras (extras.js)
  if (B.extras) B.extras.movie(it, nav, { more: tp.pane("below"), ask: tp.pane("tpAsk"), chars: tp.pane("tpCast") });
});
// Play on TV (2026-11-21): send a movie or episode from the browser to a TV that has Glowfin open, at the same spot
B.playOnTv = async (it) => {
  const sessions = await B.get(`/Sessions?controllableByUserId=${B.uid()}`).catch(() => []);
  const mine = String(B.me.device || "");
  const tvs = (Array.isArray(sessions) ? sessions : []).filter((x) => String(x.DeviceId || "").startsWith("benflix-") && x.DeviceId !== mine && x.SupportsRemoteControl)
    .filter((x, i, a) => a.findIndex((y) => y.DeviceId === x.DeviceId) === i);
  const ud = it.UserData || {};
  const ticks = ud.PlaybackPositionTicks > 0 && !ud.Played ? ud.PlaybackPositionTicks : 0;
  const p = B.side(`<h3>Play on TV</h3>` + (tvs.length
    ? `<p class="dim">Pick a TV. ${ticks ? "It picks up where you left off." : "It starts playing there."}</p>${tvs.map((x, i) => `<button class="opt" data-tv="${i}">${I("tv")} ${esc(x.DeviceName || "TV")}<small>${esc(x.UserName || "")}</small></button>`).join("")}`
    : `<p class="dim">No TV has Glowfin open right now. Open Glowfin on the TV, then try again.</p>`));
  p.onclick = (e) => {
    const b = e.target.closest("[data-tv]"); if (!b) return;
    const tv = tvs[+b.dataset.tv];
    B.closeAll();
    B.busy(null, async () => {
      await B.jf("POST", `/Sessions/${tv.Id}/Playing?playCommand=PlayNow&itemIds=${it.Id}${ticks ? `&startPositionTicks=${ticks}` : ""}`);
      return `Playing on ${tv.DeviceName || "the TV"}.`;
    });
  };
};
// Pick the cut (Idea Box 30): "Extended", "Director's cut"... from the version's name (Jellyfin takes it from the file name)
B.cutName = (src) => {
  const raw = (src && src.Name) || "", low = raw.toLowerCase().replace(/’/g, "'");
  const known = [["director's cut", "Director's cut"], ["directors cut", "Director's cut"], ["extended", "Extended"], ["theatrical", "Theatrical"], ["unrated", "Unrated"], ["uncut", "Uncut"], ["imax", "IMAX"], ["final cut", "Final cut"], ["ultimate", "Ultimate cut"], ["special edition", "Special edition"], ["remastered", "Remastered"], ["4k", "4K"], ["2160p", "4K"], ["1080p", "1080p"]];
  const hit = known.find(([k]) => low.includes(k));
  return hit ? hit[1] : (raw.split(" - ").pop().trim() || "Version").slice(0, 28);
};
B.pickCut = (it, cuts, current) => {
  const shortest = Math.min(...cuts.map((c) => c.RunTimeTicks || Infinity));
  B.tpMore("Which cut?", cuts.map((c) => {
    const mins = c.RunTimeTicks ? B.minutes(c.RunTimeTicks) : 0;
    const extra = c.RunTimeTicks && isFinite(shortest) ? Math.round((c.RunTimeTicks - shortest) / B.TICKS / 60) : 0;
    return { label: `${B.cutName(c)}${mins ? ` · ${B.len(mins)}` : ""}${extra >= 1 ? ` · +${extra} min` : ""}`, icon: c === current ? "check" : "film", onClick: () => { try { localStorage.setItem("glowfin.cut." + it.Id, c.Id); } catch (e) {} B.render(); } };
  }));
};
const movieMore = (it) => {
  const ud = it.UserData || {};
  const ids = it.ProviderIds || {};
  const resume = ud.PlaybackPositionTicks > 0 && !ud.Played;
  B.tpMore(it.Name, [
    { label: ud.Played ? "Mark as not watched" : "Mark as watched", icon: "check", onClick: () => B.busy(null, async () => { await B.markWatched(it, !ud.Played); B.render(); return ud.Played ? "Marked as not watched." : "Marked as watched."; }) },
    resume ? { label: "Play from the start", icon: "restart", onClick: () => B.go(`#/play/${it.Id}`) } : null,
    B.me.kids ? null : { label: "Play on TV", icon: "tv", onClick: () => B.playOnTv(it) },
    { label: "Audio, subtitles and version", icon: "sub", onClick: () => B.trackPicker(it, (a, s) => B.go(`#/play/${it.Id}?resume=1&audio=${a}&sub=${s}`)) },
    B.offline ? B.offline.menu(it) : null,
    { label: "Report a problem", icon: "flag", onClick: () => B.report({ id: it.Id, title: it.Name }) },
    ids.Imdb ? { label: "Open on IMDb", icon: "info", href: `https://www.imdb.com/title/${esc(ids.Imdb)}`, blank: true } : null,
    B.me.admin ? { label: "Pick a poster", icon: "swap", youOnly: true, onClick: () => B.fixItem(it) } : null,
    B.me.admin && !B.me.kids && B.kidsChoice ? { label: "Kids profile", icon: "star", youOnly: true, onClick: () => B.kidsChoice(it) } : null,
  ]);
};
// Audio + subtitles panel before playing
B.trackPicker = (it, done) => {
  const ms = (it.MediaSources || [])[0] || {};
  const streams = ms.MediaStreams || [];
  const audio = streams.filter((s) => s.Type === "Audio");
  let a = ms.DefaultAudioStreamIndex ?? (audio[0] && audio[0].Index), s = B.autoSub(streams, ms.DefaultSubtitleStreamIndex ?? -1, a);
  let subs = B.menuSubs(streams, s);
  const draw = () => `<h3>Audio and subtitles</h3>
    <h4 class="dim" style="margin:16px 0 8px">Audio</h4>${audio.map((x) => `<button class="opt ${x.Index === a ? "on" : ""}" data-a="${x.Index}">${esc(x.DisplayTitle || x.Language || "Track " + x.Index)}</button>`).join("") || '<p class="dim">Only one sound track.</p>'}
    <h4 class="dim" style="margin:16px 0 8px">Subtitles</h4><button class="opt ${s === -1 ? "on" : ""}" data-s="-1">Off</button>${subs.map((x) => `<button class="opt ${x.Index === s ? "on" : ""}" data-s="${x.Index}">${esc(B.subLabel(x, streams))}</button>`).join("")}
    <div class="acts" style="margin-top:18px"><button class="btn white" data-go>${I("play")} Play</button></div>`;
  const p = B.side(draw());
  p.onclick = (e) => {
    const x = e.target.closest("[data-a],[data-s],[data-go]"); if (!x) return;
    if (x.dataset.a != null) a = +x.dataset.a;
    if (x.dataset.s != null) s = +x.dataset.s;
    if (x.hasAttribute("data-go")) { B.closeAll(); return done(a, s); }
    p.innerHTML = `<button class="circle x" data-close title="Close">${I("x")}</button>` + draw();
  };
};

// ---------- show page: seasons + episodes ----------
// How much of a season you've watched: a thin line drawn inside the bottom of its button (no extra height or width,
// so the episodes row and TV scrolling stay exactly where they were). Nothing for seasons you haven't started.
const seasonSeen = (s) => {
  const ud = s.UserData || {}, all = s.ChildCount || 0;
  if (!all || ud.UnplayedItemCount == null) return { pct: ud.Played ? 100 : 0, say: ud.Played ? "Watched" : "" };
  const seen = Math.max(0, all - ud.UnplayedItemCount);
  if (!seen) return { pct: 0, say: "" };
  return { pct: Math.round((seen / all) * 100), say: seen >= all ? "Watched" : `${seen} of ${all} watched` };
};
B.route(/^\/show\/([\w-]+)/, async (m, nav) => {
  const u = B.uid();
  // Ben 2026-12-09 (browser didn't resume): coming straight back from the player, the saved spot is still on its way
  // to Jellyfin, so the page waits for it (a few seconds at most) before working out Play / Resume
  if (B.savingSpot) await B.savingSpot;
  if (!B.alive(nav)) return;
  let everyEp = [];
  const [it, seasons, nextUp] = await Promise.all([
    B.get(`/Users/${u}/Items/${m[1]}?Fields=${B.FIELDS},People,Studios,RemoteTrailers,LocalTrailerCount`),
    B.get(`/Shows/${m[1]}/Seasons?userId=${u}&Fields=ChildCount`).then((r) => r.Items || []),
    B.showEpisodes(m[1], B.FIELDS).then((list) => { everyEp = list; return B.pickNextEpisode(list); }).catch(() => null).then((ep) => ep || B.get(`/Shows/NextUp?userId=${u}&SeriesId=${m[1]}&Limit=1&enableResumable=true&Fields=${B.FIELDS}`).then((r) => (r.Items || [])[0])).catch(() => null),
  ]);
  if (!B.alive(nav)) return;
  B.items[it.Id] = it;
  const ud = it.UserData || {};
  const wantEp = B.q("ep"), wantSeason = B.q("season");
  // Ben 2026-12-19: a show's Christmas special picked in the holiday row (&pick=1) opens on that episode, watched or
  // not, and Play plays it instead of the show's next episode
  const picked = !!wantEp && B.q("pick") === "1";
  // The episode in the address (?ep=, from the card you clicked) only picks which season row opens, and only while it's
  // still unwatched. Play always follows where you really are in the show, so coming back or refreshing never sticks
  // on the episode you first landed on.
  let landed = wantEp ? await B.get(`/Users/${u}/Items/${wantEp}?Fields=${B.FIELDS}`).catch(() => null) : null;
  // A watched episode only counts while it still has a saved spot (one you went back to and stopped part way)
  if (landed && !picked && (landed.UserData || {}).Played && !((landed.UserData || {}).PlaybackPositionTicks > 0)) landed = null;
  // Ben 2026-12-09: a Keep watching card opens its show on the episode you're part way through, so Play resumes that
  // episode at your spot (like the TV and phone app's card), unless the show has a different part way episode you
  // played more recently
  const partWay = (e) => !!e && ((e.UserData || {}).PlaybackPositionTicks || 0) > 0;
  const playedAt = (e) => String(((e && e.UserData) || {}).LastPlayedDate || "");
  const target = picked && landed ? landed : partWay(landed) && !(partWay(nextUp) && nextUp.Id !== landed.Id && playedAt(nextUp) > playedAt(landed)) ? landed : nextUp || landed;
  const focus = landed || target;
  if (wantEp && !landed && B.alive(nav)) history.replaceState(history.state, "", `#/show/${m[1]}${wantSeason ? `?season=${wantSeason}` : ""}`);
  // The pick counts once: coming back or refreshing follows where you really are in the show again
  else if (picked && B.alive(nav)) history.replaceState(history.state, "", `#/show/${m[1]}?ep=${wantEp}`);
  const seasonId = wantSeason || (focus && focus.SeasonId) || (seasons.find((s) => s.IndexNumber > 0) || seasons[0] || {}).Id;
  const resuming = partWay(target);
  const resumeLabel = target ? `${resuming ? "Resume" : "Play"} ${target.ParentIndexNumber === 0 ? String(target.Name || "the movie").slice(0, 28) : `S${target.ParentIndexNumber} E${target.IndexNumber}`}` : "Play";
  const timeLeft = resuming && target.RunTimeTicks ? `${B.len(B.minutes(Math.max(0, target.RunTimeTicks - target.UserData.PlaybackPositionTicks)))} left` : "";
  const bits = [it.ProductionYear ? (it.Status === "Ended" && it.EndDate ? `${it.ProductionYear}–${new Date(it.EndDate).getFullYear()}` : it.ProductionYear) : "", seasons.filter((s) => s.IndexNumber > 0).length ? B.many(seasons.filter((s) => s.IndexNumber > 0).length, "season") : "", it.OfficialRating ? `<span class="rate">${esc(it.OfficialRating)}</span>` : "", it.Status === "Ended" ? "Ended" : it.AirDays && it.AirDays.length ? `New episodes on ${it.AirDays[0]}s` : ""].filter(Boolean);
  const creators = (it.People || []).filter((p) => p.Type === "Creator").map((p) => p.Name).slice(0, 2);
  const maker = creators.length ? (B.me.kids ? ["Created by", creators.join(", "), true] : null) : it.Studios && it.Studios.length ? ["Network", it.Studios[0].Name, true] : null;
  const hasTrailer = !!(it.LocalTrailerCount || (it.RemoteTrailers || []).length);
  const scores = B.me.kids ? [] : [it.CommunityRating ? ["IMDb", (+it.CommunityRating).toFixed(1)] : null, it.CriticRating ? ["Rotten Tomatoes", Math.round(it.CriticRating) + "%"] : null];
  const plainBits = bits.filter((x) => !String(x).startsWith("<"));
  const calm = B.calmLayout();
  // Sub and dub (Ben 2026-12-18, D4 + D5): SUB | DUB in the facts line, which seasons have English voices, and a
  // Sub / Dub switch beside Play (saved per show on your account, the same choice the TV and phone use)
  if (!Object.keys(B.sd).length) await B.subDubSoon(1500);
  const sd = B.sdInfo(it.Id);
  const sdMode = B.sdDub(sd) && B.sdSub(sd) ? (await B.dubMode(it.Id)) || "SUB" : null;
  if (!B.alive(nav)) return;
  const tp = B.titlePage({
    title: it.Name,
    original: it.OriginalTitle,
    color: DOORS.shows.color,
    logo: B.logoUrl(it),
    logoId: it.Id,
    tagline: (it.Taglines || [])[0],
    picture: B.backdrop(it, 1920),
    light: B.poster(it, 160),
    rating: it.OfficialRating,
    info: [...plainBits.map(String), (it.Genres || [])[0], B.sdLabel(sd)],
    status: B.sdLines(sd, true).join(" · "),
    // On a computer the page stands like Home, with the same words (Ben 2026-12-28)
    top: {
      line: B.topLine.showPage(it, target, everyEp),
      facts: [plainBits[0], plainBits[1], it.OfficialRating, ...plainBits.slice(2), (it.Genres || [])[0], B.sdLabel(sd)],
      score: B.oneScore(it),
      more: B.tpStrip(scores.filter(Boolean).slice(1)),
    },
    buttons: [
      target ? { label: resumeLabel + B.voicesPlayWords(sd, sdMode), icon: "play", href: `#/play/${target.Id}?resume=1`, note: timeLeft, left: timeLeft, pct: resuming ? target.UserData.PlayedPercentage || 0 : 0 } : { label: "Play", icon: "play", off: "No episodes on Glowfin yet" },
      sdMode && target ? B.voicesButton(it.Id, sdMode, sd) : null,
      { label: "Trailer", icon: "trailer", off: hasTrailer ? "" : "No trailer for this one yet", onClick: () => B.trailer(it) },
      { id: "bList", label: B.listWord(ud.IsFavorite), icon: ud.IsFavorite ? "check" : "plus", onClick: (e, el) => B.toggleList(it, el) },
      // Full check 2G (Ben 2026-12-21): Rate stands on a show's page too, like a movie's (it was hidden in More)
      B.me.kids ? null : B.rateButton(it),
      { label: "More", icon: "more", id: "bMore" },
    ],
    // Glowfin D1: story + scores up top, then rows: seasons and episodes, Cast and crew, More like this, Ask for similar
    rows: true,
    // Calm title pages (batch 5): plain tabs Episodes, Watch order, Bonus, More like this, About
    calmTabs: true,
    story: it.Overview,
    scores: B.tpStrip(scores),
    strip: B.tpStrip([maker]),
    tabs: [
      // Calm (batch 5): the seasons are plain words on one line. Ben 2026-12-17: no 1-25 / 26-50 episode groups on
      // long seasons any more, every episode of the season is in the row
      { name: "Episodes", id: "tpEpisodes", keep: true, html: `<div class="seasons" id="seasons">${seasons.map((s) => `<button class="chip ${s.Id === seasonId ? "on" : ""}" style="--accent:${DOORS.shows.color}" data-season="${s.Id}" ${seasonSeen(s).say ? `title="${seasonSeen(s).say}"` : ""}>${esc(s.IndexNumber === 0 ? "Specials" : s.Name)}${seasonSeen(s).pct ? `<i class="seen"><i style="width:${seasonSeen(s).pct}%"></i></i>` : ""}</button>`).join("")}</div>
        <div id="eps">${B.spinner("list")}</div><div id="story"></div>${calm ? "" : `<div id="bonus"></div>`}` },
      { name: "Watch order", id: "tpWatch", html: "" },
      { name: "Bonus", id: "tpBonus", html: `<div id="bonus"></div>`, skip: !calm },
      { name: "Cast", id: "tpCast", html: B.peopleRow(it), under: "tpOverview" },
      { name: "Characters and voices", id: "tpChars", under: "tpOverview", skip: !calm },
      { name: "Reviews", id: "tpReviews", under: "tpOverview", load: (pane) => B.reviewsRow(pane, it, "tv", nav) },
      { name: "More like this", id: "below2", load: async (pane) => {
        const similar = await q(`/Items/${it.Id}/Similar?userId=${u}&Limit=20&Fields=${B.FIELDS}`).catch(() => []);
        if (B.alive(nav)) pane.insertAdjacentHTML("afterbegin", B.row(calm ? "" : "More like this", similar.map((x) => B.posterCard(x))));
      } },
      { name: "Ask for similar", id: "tpAsk", skip: !!B.me.kids, under: "below2" },
      { name: "Characters and voices", id: "tpChars", skip: calm },
    ],
  });
  B.facts(it).then((html) => tp.setStoryExtra(html));
  // Watch order (Ben 2026-11-28): the whole anime franchise in order, filled when Tower answers
  const showIds = it.ProviderIds || {};
  const showQuery = showIds.Tmdb ? `tmdb=${encodeURIComponent(showIds.Tmdb)}&kind=tv` : showIds.Tvdb ? `tvdb=${encodeURIComponent(showIds.Tvdb)}` : "";
  if (calm) B.watchOrderCalm($("#tpWatch"), it.Id, showQuery, nav);
  else B.watchOrder($("#tpWatch"), showQuery, nav, true);
  $("#bMore").onclick = () => B.tpMore(it.Name, [
    { label: ud.Played ? "Mark the whole show as not watched" : "Mark the whole show as watched", icon: "check", onClick: () => B.busy(null, async () => { await B.markWatched(it, !ud.Played); B.render(); return "Done."; }) },
    // Glowfin app for computers: the season showing now, saved to watch with no connection
    B.offline && B.offline.can() ? { label: "Download this season", icon: "dl", onClick: () => { const on = $("#seasons .chip.on"); B.offline.season(it, on ? on.dataset.season : "", on ? on.textContent.trim() : "").catch((err) => B.toast(B.say(err))); } } : null,
    B.me.kids || !target ? null : { label: `Play S${target.ParentIndexNumber} E${target.IndexNumber} on TV`, icon: "tv", onClick: () => B.playOnTv(target) },
    { label: "Report a problem", icon: "flag", onClick: () => B.report({ id: it.Id, title: it.Name }) },
    B.me.admin ? { label: "Pick a poster", icon: "swap", youOnly: true, onClick: () => B.fixItem(it) } : null,
    B.me.admin && !B.me.kids && B.kidsChoice ? { label: "Kids profile", icon: "star", youOnly: true, onClick: () => B.kidsChoice(it) } : null,
  ]);
  let episodes = [];
  const story = { filler: null };
  // Glowfin Specials & bonus (Ben 2026-11-27): Tower's label for each special (story / extra / skippable)
  const spLabels = {};
  B.call("GET", `api/extras/show?${(it.ProviderIds || {}).Tvdb ? "tvdb=" + it.ProviderIds.Tvdb : "tmdb=" + ((it.ProviderIds || {}).Tmdb || "")}`)
    .then((x) => { Object.assign(spLabels, (x && x.labels) || {}); if (Object.keys(spLabels).length && B.alive(nav) && episodes.length) drawEps(); }).catch(() => {});
  // Sub and dub (Ben 2026-12-18, D6): in a show that is only partly dubbed, episodes the dub hasn't reached say SUB ONLY
  const voiceOf = {};
  if (sd && B.sdDub(sd) && sd.n && sd.d < sd.n) {
    B.call("GET", `api/anime/voices?series=${B.sdKey(it.Id)}`)
      .then((x) => { Object.assign(voiceOf, (x && x.eps) || {}); if (B.alive(nav) && episodes.length) drawEps(); }).catch(() => {});
  }
  const subOnly = (e) => e.ParentIndexNumber !== 0 && voiceOf[B.sdKey(e.Id)] === "A";
  const spTag = (e) => ({ story: "SPECIAL · STORY", nice: "SPECIAL · EXTRA", skip: "SPECIAL · SKIPPABLE" })[spLabels[e.IndexNumber]] || "SPECIAL";
  const drawEps = () => {
    const now = Date.now();
    $("#eps").innerHTML = B.row(calm ? "" : "Episodes", episodes.map((e) => {
      const soon = e.PremiereDate && new Date(e.PremiereDate) > now && e.LocationType === "Virtual";
      const special = e.ParentIndexNumber === 0, movie = B.isMovieSpecial(e);
      // Anime: Canon / Mixed / Filler from Anime Filler List (through Tower)
      const kind = !special && story.filler ? story.filler[`${e.ParentIndexNumber}x${e.IndexNumber}`] : "";
      const sub = soon ? `Coming ${B.day(e.PremiereDate)}` : [special ? (movie ? "Movie" : "Special") : "", e.RunTimeTicks ? B.len(B.minutes(e.RunTimeTicks)) : "", B.isNew(e) && !(e.UserData || {}).Played ? "New" : "", subOnly(e) ? "Sub only" : ""].filter(Boolean).join(" · ");
      return B.wideCard(e, { href: `#/play/${e.Id}?resume=1`, title: `${special || e.IndexNumber == null ? "" : `E${e.IndexNumber} · `}${e.Name}`, sub, story: true, soon, tag: special ? (movie ? "MOVIE" : spTag(e)) : kind === "filler" ? "FILLER" : kind === "mixed" ? "MIXED" : subOnly(e) ? "SUB ONLY" : "" });
    }), { id: "epRow" });
    const t = focus && $(`#epRow [data-id="${CSS.escape(focus.Id)}"]`);
    // V2 (Ben 2026-12-14): slide only the rows to your episode and season, never the page. scrollIntoView moved the
    // whole page on short windows, and the smooth "-= 48" that followed it cancelled the slide (the row stayed on E1).
    const slideTo = (line, el) => { if (line && el) line.scrollTo({ left: Math.max(0, line.scrollLeft + el.getBoundingClientRect().left - line.getBoundingClientRect().left - 48), behavior: "instant" }); };
    slideTo($("#epRow .strip"), t);
    slideTo($("#seasons"), $("#seasons .chip.on"));
  };
  const loadSeason = async (sid) => {
    $("#eps").innerHTML = B.spinner("list");
    episodes = await q(`/Shows/${it.Id}/Episodes?userId=${u}&SeasonId=${sid}&Fields=Overview,PremiereDate,RunTimeTicks,DateCreated,UserData&EnableImages=true`);
    if (B.alive(nav)) drawEps();
  };
  $("#seasons").onclick = (e) => {
    const b = e.target.closest("[data-season]"); if (!b) return;
    $$("#seasons .chip").forEach((c) => c.classList.toggle("on", c === b));
    loadSeason(b.dataset.season);
  };
  // Right-click an episode: Mark watched, Mark all before as watched, Play from start
  $("#eps").addEventListener("contextmenu", (e) => {
    const c = e.target.closest(".wide[data-id]"); if (!c) return;
    e.preventDefault();
    const ep = B.items[c.dataset.id], idx = episodes.findIndex((x) => x.Id === ep.Id), played = (ep.UserData || {}).Played;
    B.dropdown(c, [{ value: "w", label: played ? "Mark as not watched" : "Mark as watched" }, { value: "before", label: "Mark all before as watched" }, { value: "start", label: "Play from start" }].concat(B.offline && B.offline.can() ? [{ value: "dl", label: "Download to this computer" }] : []), null, (v) => {
      if (v === "start") return B.go(`#/play/${ep.Id}`);
      if (v === "dl") return B.offline.one(Object.assign({ SeriesName: it.Name, SeriesId: it.Id }, ep)).catch((err) => B.toast(B.say(err)));
      B.busy(null, async () => {
        const list = v === "w" ? [ep] : episodes.slice(0, idx);
        for (const x of list) await B.markWatched(x, v === "w" ? !played : true);
        drawEps();
        return "Done.";
      });
    });
  });
  // While you're on an episode the words at the top are about that one, like on the TV (SeriesHeroContent.kt)
  // (not for a mouse that only happens to rest there because the cover you clicked was in that place)
  let lit = null, litTimer = 0, rested = null;
  const onEp = (e) => {
    if (e.type !== "focusin") {
      rested = rested || [e.clientX, e.clientY];
      if (Math.hypot(e.clientX - rested[0], e.clientY - rested[1]) < 6) return;
    }
    const c = e.target.closest && e.target.closest("#eps .wide[data-id]"), ep = c && B.items[c.dataset.id];
    if ((ep || null) === lit) return clearTimeout(litTimer);
    clearTimeout(litTimer);
    litTimer = setTimeout(() => {
      lit = ep || null;
      tp.say(ep ? {
        line: B.topLine.about(ep),
        facts: [ep.ParentIndexNumber > 0 && `S${ep.ParentIndexNumber}`, ep.IndexNumber != null && `E${ep.IndexNumber}`, ep.Name, ep.PremiereDate && new Date(ep.PremiereDate).toLocaleDateString("en-US", { month: "short", day: "numeric", year: "numeric" })],
        story: ep.Overview || "",
      } : null);
    }, 250);
  };
  tp.root.addEventListener("mousemove", onEp);
  tp.root.addEventListener("focusin", onEp);
  if (seasonId) await loadSeason(seasonId); else $("#eps").innerHTML = "";
  // Bonus row: deleted scenes, behind the scenes, interviews... (Jellyfin's extras folders, filled by Tower)
  q(`/Users/${u}/Items/${it.Id}/SpecialFeatures`).then((list) => {
    const keep = (list || []).filter((x) => !/^(Trailer|ThemeSong|ThemeVideo)$/.test(x.ExtraType || ""));
    if (!keep.length || !B.alive(nav) || !$("#bonus")) return;
    const word = { DeletedScene: "Deleted scene", BehindTheScenes: "Behind the scenes", Interview: "Interview", Featurette: "Featurette", Short: "Short", Clip: "Clip", Scene: "Scene", Sample: "Sample" };
    $("#bonus").innerHTML = B.row(calm ? "" : `Bonus · ${keep.length}`, keep.map((x) => B.wideCard(x, { href: `#/play/${x.Id}`, title: x.Name, sub: [word[x.ExtraType] || "Extra", x.RunTimeTicks ? B.len(B.minutes(x.RunTimeTicks)) : ""].filter(Boolean).join(" · ") })), { id: "bonusRow" });
  }).catch(() => {});
  // Ben 2026-11-22: anime shows get Watch order, Missing pieces, filler tags and "Watch the movie first?"
  if (B.alive(nav)) B.story.show(it, nav, $("#story"), story, () => { if (B.alive(nav) && episodes.length) drawEps(); });
  $("#eps").addEventListener("click", (e) => {
    const a = e.target.closest('a[href^="#/play/"]'); if (!a || e.ctrlKey || e.metaKey) return;
    const id = (a.getAttribute("href").match(/#\/play\/([\w-]+)/) || [])[1];
    if (!id || !story.order) return;
    const movie = B.story.movieBefore(story.order, id);
    if (!movie) return;
    e.preventDefault();
    B.story.askFirst(movie, a.getAttribute("href"));
  }, true);
  // Newer seasons to ask for, Ask for similar, and anime extras (extras.js)
  if (B.alive(nav) && B.extras) B.extras.show(it, nav, { more: tp.pane("below2"), ask: tp.pane("tpAsk"), chars: tp.pane("tpChars"), episodes: tp.pane("tpEpisodes") });
});

// ---------- collection page ----------
// Full check 2E (Ben 2026-12-21): the same calm page as a movie. Play knows which one you're up to, the covers stand in
// release order with no names under them, and parts you don't have keep their own spot, greyed, with "Ask for it".
B.route(/^\/collection\/([\w-]+)/, async (m, nav) => {
  const u = B.uid();
  if (B.savingSpot) await B.savingSpot;
  const [it, kidsRaw] = await Promise.all([B.get(`/Users/${u}/Items/${m[1]}?Fields=${B.FIELDS},ProviderIds`), q(`/Items?userId=${u}&ParentId=${m[1]}&SortBy=PremiereDate,ProductionYear,SortName&Fields=${B.FIELDS},PremiereDate,ProviderIds,RunTimeTicks`)]);
  if (!B.alive(nav)) return;
  B.items[it.Id] = it;
  const ud = (k) => k.UserData || {};
  const dateOf = (k) => (k.PremiereDate || (k.ProductionYear ? k.ProductionYear + "-01-01" : "")).slice(0, 10);
  const inOrder = (list) => list.sort((x, y) => (x.date || "9999").localeCompare(y.date || "9999"));
  const kids = kidsRaw.slice().sort((x, y) => (dateOf(x) || "9999").localeCompare(dateOf(y) || "9999"));
  const today = new Date().toISOString().slice(0, 10);
  const all = (type) => kids.length > 0 && kids.every((k) => k.Type === type);
  const word = all("Movie") ? "movie" : all("Series") ? "show" : "title";
  const partWay = (k) => ud(k).PlaybackPositionTicks > 0 && !ud(k).Played;
  const next = kids.find(partWay) || kids.find((k) => !ud(k).Played) || kids[0];
  let parts = kids.map((k) => ({ jf: k, date: dateOf(k) }));
  // A name that is too long for a button: what comes after its colon ("Embers"), else "part 2"
  const short = (k) => [k.Name || "", (k.Name || "").split(": ").slice(1).pop() || ""].find((n) => n && n.length <= 24) || `part ${kids.indexOf(k) + 1}`;
  const left = next && partWay(next) && next.RunTimeTicks ? B.len(B.minutes(Math.max(0, next.RunTimeTicks - ud(next).PlaybackPositionTicks))) + " left" : "";
  // A whole show can't be started from here: its own page knows which episode is next
  const play = !next ? { label: "Play", icon: "play", off: "Nothing in this collection yet" }
    : next.Type === "Series" ? { label: `Go to ${short(next)}`, icon: "right", href: `#/show/${next.Id}` }
    : { label: (partWay(next) ? "Resume" : "Play") + (partWay(next) || (!ud(next).Played && kids.some((k) => ud(k).Played)) ? " " + short(next) : ""), icon: "play", href: `#/play/${next.Id}${partWay(next) ? "?resume=1" : ""}`, note: left, left, pct: partWay(next) ? ud(next).PlayedPercentage || 0 : 0 };
  const draw = () => parts.map((p) => (p.jf ? B.posterCard(p.jf)
    : `<a class="poster partgone" ${B.me.kids ? "" : `href="#/ask/movie/${p.id}"`} title="${esc(p.title)}"><div class="im">${p.img ? `<img class="art" src="${B.tmdbImg(p.img)}" alt="" loading="lazy">` : `<div class="noart">${B.nt(p.title)}</div>`}<span class="partsay${p.notout || p.asked || B.me.kids ? "" : " ask"}">${p.notout ? "Not out yet" : p.asked ? "Asked for" : B.me.kids ? "Not here" : "Ask for it"}</span></div></a>`)).join("");
  // "2000 to 2027", "4 movies, 3 on Glowfin", "1 watched", "4 h 30 min"
  const facts = () => {
    const years = parts.map((p) => +String(p.date || "").slice(0, 4)).filter(Boolean), lo = Math.min(...years), hi = Math.max(...years);
    const seen = kids.filter((k) => ud(k).Played).length, mins = all("Movie") ? B.minutes(kids.reduce((n, k) => n + (k.RunTimeTicks || 0), 0)) : 0;
    return [years.length ? (lo === hi ? String(lo) : `${lo} to ${hi}`) : "", B.many(parts.length, word) + (kids.length < parts.length ? `, ${kids.length} on Glowfin` : ""), seen ? (seen === kids.length ? "All watched" : `${seen} watched`) : "", mins ? B.len(mins) : ""].filter(Boolean);
  };
  const wide = [it, ...kids].find((k) => (k.BackdropImageTags || []).length) || it;
  const canAsk = () => parts.filter((p) => !p.jf && !p.asked && !p.notout);
  const tp = B.titlePage({
    title: it.Name,
    color: DOORS.movies.color,
    logo: B.logoUrl(it),
    picture: B.backdrop(wide, 1920),
    light: B.poster(wide, 160),
    info: facts(),
    buttons: [
      play,
      { id: "bList", label: B.listWord(ud(it).IsFavorite), icon: ud(it).IsFavorite ? "check" : "plus", onClick: (e, el) => B.toggleList(it, el) },
      { label: "More", icon: "more", onClick: () => {
        const ask = canAsk(), seen = kids.length > 0 && kids.every((k) => ud(k).Played);
        B.tpMore(it.Name, [
          { label: seen ? "Mark all as not watched" : "Mark all as watched", icon: "check", onClick: () => B.busy(null, async () => { for (const k of kids) await B.markWatched(k, !seen); B.render(); return "Done."; }) },
          ask.length && !B.me.kids ? { label: `Ask for the ${ask.length} you don't have`, icon: "plus", onClick: () => B.busy(null, async () => {
            let n = 0;
            for (const p of ask) { try { await B.seerr("/request", "POST", { mediaType: "movie", mediaId: +p.id }); p.asked = true; n++; } catch (e) { /* the rest still go */ } }
            const g = $("#setGrid"); if (g) g.innerHTML = draw();
            return n ? `Asked for ${B.many(n, "movie")}.` : "Couldn't ask for those. Try again in a minute.";
          }) } : null,
          { label: "Report a problem", icon: "flag", onClick: () => B.report({ id: it.Id, title: it.Name }) },
        ]);
      } },
    ],
    rows: true,
    calmTabs: true,
    story: it.Overview,
    tabs: [{ name: word === "title" ? "In order" : `${word === "movie" ? "Movies" : "Shows"} in order`, id: "tpSet", keep: true, html: `<div class="grid tp-grid" id="setGrid">${draw() || '<div class="empty">Nothing in this collection yet.</div>'}</div>` }],
  });
  const about = () => tp.setStoryExtra(`<section class="rowx"><h3>Details</h3><div class="facts">${[["On Glowfin", B.many(kids.length, word)], ["Watched", `${kids.filter((k) => ud(k).Played).length} of ${kids.length}`], ["Not here yet", parts.filter((p) => !p.jf && !p.notout).map((p) => p.title).join(", ")], ["Not out yet", parts.filter((p) => p.notout).map((p) => p.title).join(", ")]].filter(([, v]) => v).map(([k, v]) => `<div><b>${esc(k)}</b>${esc(v)}</div>`).join("")}</div></section>`);
  about();
  // The parts that aren't here yet, from Seerr's copy of the TMDb collection
  const cid = it.ProviderIds && (it.ProviderIds.Tmdb || it.ProviderIds.TmdbCollection);
  if (!cid || !B.seerr) return;
  const set = await B.seerr(`/collection/${cid}`).catch(() => null);
  if (!set || !B.alive(nav)) return;
  const here = new Set(kids.map((k) => String((k.ProviderIds || {}).Tmdb || "")));
  const gone = (set.parts || []).filter((p) => p && p.id && !here.has(String(p.id))).map((p) => {
    const st = (p.mediaInfo && p.mediaInfo.status) || 1;
    return { id: p.id, title: p.title || p.name || "", date: p.releaseDate || "", img: p.posterPath, st, asked: st === 2 || st === 3, notout: !p.releaseDate || p.releaseDate > today };
  // (4 and 5 are on Glowfin already, only not in this collection)
  }).filter((p) => p.st !== 4 && p.st !== 5);
  if (!gone.length) return;
  parts = inOrder(parts.concat(gone));
  const grid = $("#setGrid"); if (grid) grid.innerHTML = draw();
  const meta = $(".details.tp .meta"); if (meta) meta.innerHTML = facts().map((x) => `<span>${esc(x)}</span>`).join("");
  about();
});

// ---------- person page: photo, name and story on top, then their movies and shows ----------
B.route(/^\/person\/([\w-]+)/, async (m, nav) => {
  const u = B.uid();
  const [p, movies, shows] = await Promise.all([
    B.get(`/Users/${u}/Items/${m[1]}?Fields=Overview,PremiereDate,EndDate,ProductionLocations,ProviderIds`),
    q(`/Items?userId=${u}&PersonIds=${m[1]}&IncludeItemTypes=Movie&Recursive=true&SortBy=ProductionYear&SortOrder=Descending&Fields=${B.FIELDS}`),
    q(`/Items?userId=${u}&PersonIds=${m[1]}&IncludeItemTypes=Series&Recursive=true&SortBy=ProductionYear&SortOrder=Descending&Fields=${B.FIELDS}`),
  ]);
  if (!B.alive(nav)) return;
  // How old they are (or were), from Born and Died
  const age = (x) => {
    if (!x.PremiereDate) return 0;
    const b = new Date(x.PremiereDate), e = x.EndDate ? new Date(x.EndDate) : new Date();
    let n = e.getFullYear() - b.getFullYear();
    if (e.getMonth() < b.getMonth() || (e.getMonth() === b.getMonth() && e.getDate() < b.getDate())) n--;
    return n > 0 && n < 130 ? n : 0;
  };
  // Redesign 2 actor page: their picture where the cover goes, then tabs Movies / Shows / Not on Benflix yet
  const grid = (list) => (list.length ? `<div class="grid tp-grid">${list.map((x) => B.posterCard(x)).join("")}</div>` : "");
  const fav = !!(p.UserData && p.UserData.IsFavorite);
  const tp = B.titlePage({
    title: p.Name,
    color: DOORS.movies.color,
    cover: { url: p.ImageTags && p.ImageTags.Primary ? B.img(p.Id, "Primary", { h: 600 }) : "", ratio: 2 / 3 },
    info: [p.PremiereDate ? "Born " + B.day(p.PremiereDate) : "", p.EndDate ? "Died " + B.day(p.EndDate) : "", age(p) ? `Age ${age(p)}` : "", (p.ProductionLocations || [])[0] || ""],
    // Idea Box 31 actor page: two lines of their story right under the info line; press it to read it all
    infoExtra: p.Overview ? `<button type="button" class="tp-story tp-open person-bio" id="pBio"><span class="tp-st">${esc(p.Overview)}</span><b>Read more ›</b></button>` : "",
    buttons: [
      { id: "pFav", label: fav ? "Favourite" : "Add to favourites", icon: "heart", onClick: async (e, el) => {
        const on = !(p.UserData && p.UserData.IsFavorite);
        await B.jf(on ? "POST" : "DELETE", `/Users/${u}/FavoriteItems/${p.Id}`).catch(() => {});
        p.UserData = Object.assign({}, p.UserData, { IsFavorite: on });
        el.querySelector("span").textContent = on ? "Favourite" : "Add to favourites";
      } },
      { label: "About them", icon: "info", off: p.Overview ? "" : "No life story for them yet", onClick: () => B.side(`<h3>${esc(p.Name)}</h3><p style="line-height:1.6">${esc(p.Overview || "")}</p>`) },
    ],
    tabs: [
      { name: "Movies", id: "tpMovies", html: grid(movies) },
      { name: "Shows", id: "tpShows", html: grid(shows) },
      { name: "Not on Glowfin yet", id: "tpAsk", html: "", skip: !!B.me.kids },
    ],
  });
  const bio = $("#pBio"); if (bio) bio.onclick = () => B.side(`<h3>${esc(p.Name)}</h3><p style="line-height:1.6">${esc(p.Overview || "")}</p>`);
  // The Overview tab isn't used on actor pages: their story is behind About them
  const ov = $('.tp-tab[data-tab="tpOverview"]'); if (ov) ov.remove();
  if (!movies.length && !shows.length) tp.pane("tpMovies").insertAdjacentHTML("afterbegin", '<div class="wrap empty">Nothing with them on Glowfin yet.</div>');
  tp.refresh();
  const first = $(".tp-tab:not([hidden])"); if (first) first.click();
  // Everything of theirs that isn't on Benflix yet (extras.js)
  if (B.extras && !B.me.kids) B.extras.person(p, nav, tp.pane("tpAsk")).catch(() => {});
});

// "What people said" (2026-11-21): two short reviews from TMDb on a movie or show's page, cut to three lines;
// press one to read it all. Tower fetches them (never for Kids), and sends none until Ben adds the free key.
B.reviewsRow = async (pane, it, kind, nav) => {
  const tmdb = it.ProviderIds && it.ProviderIds.Tmdb;
  if (!tmdb || (B.me && B.me.kids)) return;
  const d = await B.call("GET", `api/reviews?type=${kind}&tmdb=${encodeURIComponent(tmdb)}`).catch(() => null);
  const list = (d && d.reviews) || [];
  if (!list.length || !B.alive(nav)) return;
  const head = (r) => (r.score != null ? `${r.score} / 10 · ` : "") + r.author;
  pane.insertAdjacentHTML("afterbegin", `<section class="rowx"><h3>What people said</h3><div class="strip rev-strip">${list.map((r, i) => `<button class="rev-card" data-rev="${i}"><b>${esc(head(r))}</b><span>${esc(r.text)}</span><small>Read all</small></button>`).join("")}</div></section>`);
  pane.addEventListener("click", (e) => {
    const b = e.target.closest("[data-rev]");
    if (!b) return;
    const r = list[+b.dataset.rev];
    B.side(`<h3>${esc(head(r))}</h3><p class="dim">A TMDb member's review</p><div style="white-space:pre-wrap;line-height:1.55">${esc(r.text)}</div>`);
  });
};

// ---------- Movies and specials on anime shows (Ben 2026-11-22) ----------
// Tower (benflix_specials.py) files anime movies into their show's Specials at TheTVDB's spot. Here: the whole show in
// story order, Missing pieces (Canon / Mixed / Filler / Recap from TheTVDB, AniList and Anime Filler List) with Get,
// "Story complete", filler tags on episodes, Skip filler for Up next, and "Watch Mugen Train first?" once per movie.
B.story = (() => {
  const store = (k, v) => { try { if (v === undefined) return localStorage.getItem(k); localStorage.setItem(k, v); } catch (e) { return null; } return null; };
  const note = (p) => [p.kind === "movie" ? "Movie" : "Special", p.label_words, p.where, p.coming ? "On its way" : ""].filter(Boolean).join(" · ");
  // A movie goes through Seerr like any other ask (so its page says "On its way" and Requests shows who asked);
  // Tower still files it into the show's Specials. Tower is asked straight away only when Seerr can't take it.
  const askMovie = async (tmdb) => {
    if (B.seerr) { try { await B.seerr("/request", "POST", { mediaType: "movie", mediaId: +tmdb }); return "Asked for it. It goes into the show by itself."; } catch (e) { /* Tower below */ } }
    const r = await B.call("POST", "api/specials/get", { tmdb }); return (r && r.message) || "Asked Tower for it.";
  };
  const get = (body) => B.busy(null, async () => { if (body.tmdb) return askMovie(body.tmdb); const r = await B.call("POST", "api/specials/get", body); return (r && r.message) || "Asked Tower for it."; });
  const orderPanel = (show, order) => {
    const p = B.side(`<h3>Watch order</h3><p class="dim">${esc(show.Name)}: seasons, movies and specials in story order</p>${order.map((e) => {
      const sp = e.ParentIndexNumber === 0, done = (e.UserData || {}).Played;
      const label = sp ? `${B.isMovieSpecial(e) ? "Movie" : "Special"} · ${e.Name || ""}` : `S${e.ParentIndexNumber} E${e.IndexNumber} · ${e.Name || ""}`;
      return `<a class="opt" href="#/play/${e.Id}?resume=1">${done ? I("check") : sp ? I("star") : I("play")} ${esc(label)}</a>`;
    }).join("")}`);
    p.onclick = (e) => { if (e.target.closest("a.opt")) B.closeAll(); };
  };
  const missingPanel = (info, showAll) => {
    const list = info.pieces.filter((x) => !x.have && (showAll || x.shown));
    const hidden = info.pieces.filter((x) => !x.have && !x.shown).length;
    const p = B.side(`<h3>Missing pieces</h3><p class="dim">Canon and mixed help complete the story. Filler, recaps and extras are hidden.</p>
      ${list.map((x, i) => `<div class="opt" style="display:flex;gap:10px;align-items:center;cursor:default"><div style="flex:1"><b>${esc(x.title)}</b><small style="display:block">${esc(note(x))}</small></div>${info.can_get && !x.coming ? `<button class="btn small" data-get="${i}">Get</button>` : ""}</div>`).join("") || '<p class="dim">Nothing missing.</p>'}
      ${hidden ? `<button class="btn small" data-all style="margin-top:12px">${showAll ? "Hide" : "Show"} filler, recaps and extras (${hidden})</button>` : ""}`);
    p.onclick = (e) => {
      const g = e.target.closest("[data-get]");
      if (g) { const x = list[+g.dataset.get]; g.disabled = true; return get(x.tmdb ? { tmdb: x.tmdb } : { episode_id: x.ep_id }); }
      if (e.target.closest("[data-all]")) missingPanel(info, !showAll);
    };
  };
  const show = async (it, nav, box, story, redraw) => {
    if (!box) return;
    const ids = it.ProviderIds || {};
    const q = ids.Tvdb ? `tvdb=${encodeURIComponent(ids.Tvdb)}` : ids.Tmdb ? `tmdb=${encodeURIComponent(ids.Tmdb)}` : "";
    const [info, eps] = await Promise.all([
      q ? B.call("GET", `api/specials/show?${q}`).catch(() => null) : null,
      B.get(`/Shows/${it.Id}/Episodes?userId=${B.uid()}&IsMissing=false&EnableUserData=true&EnableImages=false&Fields=SpecialEpisodeNumbers`).then((r) => r.Items || []).catch(() => []),
    ]);
    if (!B.alive(nav)) return;
    story.order = B.storyOrder(eps);
    if (!info || !info.anime) return;
    story.filler = info.filler || {};
    story.series = it.Id;
    if (Object.keys(story.filler).length) redraw();
    const missing = info.pieces.filter((x) => x.shown && !x.have), getAll = info.can_get && missing.some((x) => x.label === "canon" || x.label === "mixed");
    const skipOn = store(`skipFiller:${it.Id}`) === "1";
    const line = info.complete && !missing.length ? "<b>Story complete:</b> you have every canon and mixed movie and special" : !missing.length ? "Nothing important is missing" : `${missing.length} movie${missing.length === 1 ? "" : "s"} or special${missing.length === 1 ? "" : "s"} that help complete the story ${missing.length === 1 ? "isn't" : "aren't"} here yet`;
    box.innerHTML = `<div class="wrap" style="margin-top:14px"><p class="dim" style="margin:0 0 10px">${line}</p><div class="pills" style="display:flex;gap:10px;flex-wrap:wrap">
      <button class="btn small" data-story="order">${I("list")} Watch order</button>
      ${info.pieces.some((x) => !x.have) ? `<button class="btn small" data-story="missing">Missing pieces${missing.length ? ` (${missing.length})` : ""}</button>` : ""}
      ${getAll ? `<button class="btn small" data-story="all">${I("plus")} Get all canon + mixed</button>` : ""}
      ${Object.keys(story.filler).length ? `<button class="btn small ${skipOn ? "white" : ""}" data-story="skip">${skipOn ? "Skipping filler" : "Skip filler"}</button>` : ""}</div></div>`;
    box.onclick = (e) => {
      const b = e.target.closest("[data-story]"); if (!b) return;
      const w = b.dataset.story;
      if (w === "order") return orderPanel(it, story.order);
      if (w === "missing") return missingPanel(info, false);
      if (w === "all") return get({ all: true, tvdb: info.tvdb });
      if (w === "skip") {
        const on = store(`skipFiller:${it.Id}`) !== "1";
        store(`skipFiller:${it.Id}`, on ? "1" : "0");
        store(`fillerList:${it.Id}`, JSON.stringify(Object.keys(story.filler).filter((k) => story.filler[k] === "filler")));
        b.classList.toggle("white", on); b.textContent = on ? "Skipping filler" : "Skip filler";
        B.toast(on ? "Up next jumps over filler episodes of this show." : "Filler episodes play again.");
      }
    };
  };
  const movieBefore = (order, id) => {
    const i = order.findIndex((e) => e.Id === id);
    if (i <= 0) return null;
    const m = order[i - 1], ud = m.UserData || {};
    if (!B.isMovieSpecial(m) || ud.Played || ud.PlaybackPositionTicks > 0 || store(`askedFirst:${m.Id}`) === "1") return null;
    return m;
  };
  const askFirst = (movie, href) => {
    store(`askedFirst:${movie.Id}`, "1");
    const p = B.side(`<h3>Watch ${esc(movie.Name)} first?</h3><p class="dim">It comes right before this in the story.</p>
      <div class="acts" style="display:flex;gap:10px;flex-wrap:wrap;margin-top:14px"><a class="btn white" href="#/play/${movie.Id}">${I("play")} Watch ${esc(movie.Name)} first</a><a class="btn" href="${esc(href)}">Play this episode</a></div>`);
    p.onclick = (e) => { if (e.target.closest("a.btn")) B.closeAll(); };
  };
  // Up next in the player: is this episode filler you asked to skip?
  const skipThis = (seriesId, e) => {
    if (!seriesId || !e || store(`skipFiller:${seriesId}`) !== "1") return false;
    try { return (JSON.parse(store(`fillerList:${seriesId}`) || "[]")).includes(`${e.ParentIndexNumber}x${e.IndexNumber}`); } catch (x) { return false; }
  };
  // Requests: after asking for an anime show, offer its canon and mixed movies with one press
  const offerMovies = async (tmdb, name) => {
    const info = await B.call("GET", `api/specials/show?tmdb=${encodeURIComponent(tmdb)}`).catch(() => null);
    if (!info || !info.anime || !info.can_get) return;
    const list = info.pieces.filter((x) => x.kind === "movie" && x.tmdb && !x.have && !x.coming && (x.label === "canon" || x.label === "mixed"));
    if (!list.length) return;
    const p = B.side(`<h3>Also get its movies?</h3><p class="dim">${esc(name)} has ${list.length} canon or mixed movie${list.length === 1 ? "" : "s"}. They go into the show's Specials, in story order.</p>
      ${list.map((x) => `<div class="opt" style="cursor:default"><b>${esc(x.title)}</b><small style="display:block">${esc(note(x))}</small></div>`).join("")}
      <div class="acts" style="display:flex;gap:10px;margin-top:14px"><button class="btn white" data-yes>${I("plus")} ${list.length === 1 ? "Yes, get the movie too" : `Yes, get all ${list.length}`}</button><button class="btn" data-close>No thanks</button></div>`);
    p.onclick = (e) => {
      if (!e.target.closest("[data-yes]")) return;
      B.closeAll();
      B.busy(null, async () => {
        let n = 0;
        for (const x of list) { try { await askMovie(x.tmdb); n++; } catch (e) { /* counted below */ } }
        if (!n) throw new Error(`Couldn't ask for the movie${list.length === 1 ? "" : "s"} right now. Try again in a minute.`);
        if (n < list.length) return `Asked for ${n} of ${list.length} movies. Try the rest again in a minute.`;
        return n === 1 ? "Asked for the movie. It goes into the show by itself." : `Asked for ${n} movies. They go into the show by themselves.`;
      });
    };
  };
  return { show, movieBefore, askFirst, skipThis, offerMovies, askMovie };
})();

// ---------- Calm Watch order (batch 5, Ben 2026-12-03) ----------
// Every title page with an order to follow (anime, movie series, shows with spin-offs) gets a Watch order tab: a
// numbered list with where you are (Watched, Watching, Up next, Here, On its way, Ask for it) and "X of Y watched ·
// next". Tower works it out (/api/watchorder, MyAnimeList first for anime). The tab only shows once there's an order,
// so the page itself never waits. An older Tower without it falls back to the anime-only list.
// One missing line of a watch order: ask for it (the Watch order tab, and the player's end screen, Batch list 2 F2)
B.askWatchOrderPiece = async (p) => {
  if (p.ask.kind === "movie") return B.story.askMovie(p.ask.tmdb);
  if (p.ask.kind === "tv") return B.seerr("/request", "POST", { mediaType: "tv", mediaId: +p.ask.tmdb, seasons: p.ask.all ? "all" : [+(p.ask.season || 1)] });
  return B.call("POST", "api/specials/get", { episode_id: p.ask.episode_id });
};
B.watchOrderCalm = async (pane, itemId, oldQuery, nav, tries = 0) => {
  if (!pane || !itemId) return;
  let info;
  try {
    info = await B.call("GET", `api/watchorder?item=${encodeURIComponent(itemId)}`);
  } catch (e) {
    if (oldQuery) B.watchOrder(pane, oldQuery, nav, false);
    return;
  }
  if (!B.alive(nav) || !document.body.contains(pane)) return;
  // Tower is still reading the franchise from MyAnimeList: ask again a little later (the tab stays hidden meanwhile)
  if (info && info.building && tries < 4) {
    setTimeout(() => { if (B.alive(nav)) B.watchOrderCalm(pane, itemId, oldQuery, nav, tries + 1); }, 3000 * 2 ** tries);
    return;
  }
  if (!info || !info.pieces || info.pieces.length < 2) return;
  const kids = !!(B.me && B.me.kids);
  const canGet = !!info.can_get && !kids;
  const asked = new Set();
  let everything = false;
  const key = (p) => p.ask ? `${p.ask.kind}-${p.ask.tmdb || ""}-${p.ask.season || ""}-${p.ask.episode_id || ""}` : "";
  const canAsk = (p) => !!p.ask && ["missing", "some", "soon"].includes(p.state);
  const TAG = { nice: "Nice to have", retelling: "Retelling", spinoff: "Spin-off", skip: "Skippable" };
  const status = (p) => {
    if (asked.has(key(p))) return `<span class="wo2-st"><i class="dot white"></i>Asked</span>`;
    if (p.state === "watched") return `<span class="wo2-st">${I("check")}Watched</span>`;
    if (p.state === "watching") return `<span class="wo2-st"><i class="wo2-pr"><i style="width:${Math.max(4, Math.round((p.progress || 0) * 100))}%"></i></i>Watching</span>`;
    if (p.state === "next") return `<span class="wo2-st next">Up next</span>`;
    if (p.state === "here") return `<span class="wo2-st"><i class="dot green"></i>Here</span>`;
    if (p.state === "coming") return `<span class="wo2-st"><i class="dot aqua"></i>On its way</span>`;
    if (canGet && canAsk(p)) return `<button class="wo2-ask" data-woask="${info.pieces.indexOf(p)}">Ask for it</button>`;
    if (p.state === "some") return `<span class="wo2-st"><i class="dot aqua"></i>Some here</span>`;
    if (p.state === "soon") return `<span class="wo2-st quiet">Not out yet</span>`;
    if (p.state === "unknown") return `<span class="wo2-st quiet">Not listed</span>`;
    return `<span class="wo2-st quiet">${esc(p.why || "Not on Glowfin yet")}</span>`;
  };
  const storyToAsk = () => {
    const seen = new Set();
    return info.pieces.filter((p) => p.tag === "story" && p.state !== "soon" && canAsk(p) && !asked.has(key(p)) && !seen.has(key(p)) && seen.add(key(p)));
  };
  const askOne = (p) => B.askWatchOrderPiece(p);
  // Ben 2026-12-10: every line opens its title: on Glowfin its page, otherwise its Requests page (not for Kids).
  // Older Towers send no "page", so a line with an Ask for a movie or show opens that.
  const askPage = (p) => p.page || (p.ask && (p.ask.kind === "movie" || p.ask.kind === "tv") && p.ask.tmdb ? { kind: p.ask.kind, tmdb: p.ask.tmdb } : null);
  const href = (p) => {
    if (p.item) return p.item_type === "Series" ? `#/show/${p.item}` : `#/movie/${p.item}`;
    const pg = !kids && askPage(p);
    return pg && /^\d+$/.test(String(pg.tmdb)) ? `#/ask/${pg.kind === "tv" ? "tv" : "movie"}/${pg.tmdb}` : "";
  };
  const draw = () => {
    const hidden = info.pieces.filter((p) => p.tag === "skip").length;
    const shown = everything ? info.pieces : info.pieces.filter((p) => p.tag !== "skip");
    const todo = canGet ? storyToAsk() : [];
    const total = info.total || shown.length, watched = info.watched || 0;
    const head = `${watched} of ${total} watched${info.next ? ` · next: ${info.next}` : ""}`;
    let part = "story";
    const rows = shown.map((p, i) => {
      let sub = "";
      if ((p.part || "story") !== part) { part = p.part; sub = `<li class="wo2-part">${p.part === "spinoff" ? "Spin-offs" : "Side stories · watch any time"}</li>`; }
      const n = info.pieces.indexOf(p);
      const facts = [p.kind, p.year, p.size, TAG[p.tag] || "", p.after ? `after ${p.after}` : ""].filter(Boolean).join(" · ");
      const link = href(p);
      const name = link ? `<a href="${link}">${esc(p.title)}</a>` : `<span>${esc(p.title)}</span>`;
      return `${sub}<li class="wo2-row${link ? " go" : ""}${n === info.open ? " open" : ""}${p.this ? " this" : ""}${p.tag === "nice" || p.tag === "skip" ? " quiet" : ""}" data-won="${n}"${link ? ` data-wohref="${link}"` : ""}>
        <span class="wo2-n">${i + 1}</span><span class="wo2-t">${name}<small>${esc(facts)}${p.this ? " · this page" : ""}</small></span>${status(p)}</li>`;
    }).join("");
    pane.innerHTML = `<section class="wo2">
      <div class="wo2-head"><i class="wo2-bar"><i style="width:${total ? Math.round((watched / total) * 100) : 0}%"></i></i><span class="wo2-sum">${esc(head)}</span>
        ${todo.length ? `<button class="wo2-pill" data-woall>${todo.length === 1 ? "Ask for the missing story piece" : `Ask for the ${todo.length} missing story pieces`}</button>` : ""}
        ${hidden ? `<button class="wo2-pill" data-woevery>${everything ? "Story first" : "Everything"}</button>` : ""}</div>
      <ol class="wo2-list">${rows}</ol>${info.name ? `<p class="wo2-src">${esc(info.name)}${info.source ? ` · ${esc(info.source)}` : ""}</p>` : ""}</section>`;
    // The list opens at where you are (up next, else this title)
    const list = pane.querySelector(".wo2-list"), at = pane.querySelector(".wo2-row.open");
    if (list && at && list.scrollHeight > list.clientHeight) list.scrollTop = Math.max(0, at.offsetTop - list.offsetTop - 8);
  };
  const ask = (list) => {
    list.forEach((p) => asked.add(key(p)));
    draw();
    B.busy(null, async () => {
      let n = 0;
      for (const p of list) { try { await askOne(p); n++; } catch (e) { asked.delete(key(p)); } }
      if (B.alive(nav)) draw();
      if (!n) throw new Error("Couldn't ask right now. Try again in a minute.");
      if (n < list.length) return `Asked for ${n} of ${list.length}. Try the rest again in a minute.`;
      return list.length === 1 ? `Asked for ${list[0].title}.` : `Asked for ${n} story pieces.`;
    });
  };
  pane.addEventListener("click", (e) => {
    const one = e.target.closest("[data-woask]");
    if (one) return ask([info.pieces[+one.dataset.woask]]);
    if (e.target.closest("[data-woall]")) return ask(storyToAsk());
    if (e.target.closest("[data-woevery]")) { everything = !everything; return draw(); }
    // A click or tap anywhere on a line opens its title (the name itself is a link too, for the remote and keyboard)
    const row = e.target.closest("[data-wohref]");
    if (row && !e.target.closest("a, button")) B.go(row.dataset.wohref);
  });
  draw();
};

// ---------- Watch order (Ben 2026-11-28) ----------
// The whole franchise of an anime (every show, season, movie and special) in the order to watch, with what's here,
// what's on its way and an Ask button on what's missing. Tower works out the list (/api/specials/franchise).
B.watchOrder = async (pane, query, nav, heading) => {
  if (!pane || !query) return;
  const info = await B.call("GET", `api/specials/franchise?${query}`).catch(() => null);
  if (!info || !info.anime || !info.pieces || info.pieces.length < 2 || !B.alive(nav) || !document.body.contains(pane)) return;
  const canGet = !!info.can_get && !(B.me && B.me.kids);
  const asked = new Set();
  let everything = false, focused = null;
  const key = (p) => p.ask ? `${p.ask.kind}-${p.ask.tmdb || ""}-${p.ask.season || ""}-${p.ask.episode_id || ""}` : "";
  const canAsk = (p) => !!p.ask && ["missing", "some", "soon"].includes(p.state);
  const TAG = { story: "Story", nice: "Nice to have", retelling: "Retelling", spinoff: "Spin-off", skip: "Skippable" };
  const status = (p) => {
    if (asked.has(key(p))) return ["Asked", "way"];
    if (p.state === "here") return ["Here", "here"];
    if (p.state === "coming") return ["On its way", "way"];
    if (canGet && canAsk(p)) return null;
    if (p.state === "some") return ["Some here", "way"];
    if (p.state === "soon") return ["Not out yet", "soon"];
    if (p.state === "unknown") return ["Not listed", "soon"];
    return ["Missing", "miss"];
  };
  const storyToAsk = () => {
    const seen = new Set();
    return info.pieces.filter((p) => p.tag === "story" && p.state !== "soon" && canAsk(p) && !asked.has(key(p)) && !seen.has(key(p)) && seen.add(key(p)));
  };
  const askOne = async (p) => {
    if (p.ask.kind === "movie") return B.story.askMovie(p.ask.tmdb);
    if (p.ask.kind === "tv") return B.seerr("/request", "POST", { mediaType: "tv", mediaId: +p.ask.tmdb, seasons: [+(p.ask.season || 1)] });
    return B.call("POST", "api/specials/get", { episode_id: p.ask.episode_id });
  };
  const panel = (p) => {
    if (!p) return "";
    const st = status(p);
    const where = p.after ? `Watch after: ${p.after}` : p.part === "side" ? "A retelling. Watch any time after the first show." : p.part === "spinoff" ? "A spin-off with its own story. Watch any time." : p.tag === "skip" ? "Recap or short extra. Safe to skip." : "Start here.";
    return `<div class="wo-pic"${p.image ? ` style="background-image:url('${esc(p.image)}')"` : ""}></div><b>${esc(p.title)}</b><small>${esc(where)}</small>
      ${st ? `<small class="wo-st">${esc(st[0] === "Missing" && p.why ? p.why : st[0])}</small>` : `<button class="btn white small" data-woask="${info.pieces.indexOf(p)}">${I("plus")} Ask for it</button>`}`;
  };
  const draw = () => {
    const hidden = info.pieces.filter((p) => p.tag === "skip").length;
    const shown = everything ? info.pieces : info.pieces.filter((p) => p.tag !== "skip");
    const here = info.pieces.filter((p) => p.state === "here").length;
    const coming = info.pieces.filter((p) => p.state === "coming" || asked.has(key(p))).length;
    const missing = info.pieces.filter((p) => (p.state === "missing" || p.state === "some") && !asked.has(key(p))).length;
    const todo = canGet ? storyToAsk() : [];
    if (!focused || !shown.includes(focused)) focused = shown.find((p) => p.tag === "story" && p.state === "missing") || shown[0];
    let part = "story";
    const rows = shown.map((p, i) => {
      let head = "";
      if (p.part !== part) { part = p.part; head = `<div class="wo-head">${p.part === "spinoff" ? "Spin-offs · new main characters" : "Side stories · retellings, watch any time"}</div>`; }
      const st = status(p);
      const n = info.pieces.indexOf(p);
      return `${head}<div class="wo-row${p.tag === "nice" || p.tag === "skip" ? " dim" : ""}" tabindex="0" data-won="${n}">
        <span class="wo-num${p.state === "here" ? " here" : ""}">${i + 1}</span>
        <span class="wo-thumb"${p.image ? ` style="background-image:url('${esc(p.image)}')"` : ""}></span>
        <span class="wo-txt"><b>${esc(p.title)}</b><small>${esc([p.kind, p.year, p.size].filter(Boolean).join(" · "))}</small></span>
        <span class="wo-tag${p.tag === "story" ? " story" : ""}">${esc(TAG[p.tag] || "")}</span>
        ${st ? `<span class="wo-st ${st[1]}"><i></i>${esc(st[0])}</span>` : `<button class="btn white small" data-woask="${n}">Ask</button>`}
      </div>`;
    }).join("");
    pane.innerHTML = `<section class="rowx wo">${heading ? `<h3>Watch order${info.name ? ` <span class="rnote">${esc(info.name)}</span>` : ""}</h3>` : ""}
      <div class="wo-in"><div class="wo-bar"><span class="dim">${[`${info.pieces.length} pieces`, here ? `${here} here` : "", coming ? `${coming} on its way` : "", missing ? `${missing} missing` : ""].filter(Boolean).join(" · ")}</span>
        ${todo.length ? `<button class="btn white small" data-woall>${I("plus")} ${todo.length === 1 ? "Ask for the missing story piece" : `Ask for the ${todo.length} missing story pieces`}</button>` : ""}
        ${hidden ? `<button class="btn small" data-woevery>${everything ? "Story first" : `Everything (${hidden} more)`}</button>` : ""}</div>
      <div class="wo-body"><div class="wo-list">${rows}</div><div class="wo-side">${panel(focused)}</div></div></div></section>`;
  };
  const ask = (list) => {
    list.forEach((p) => asked.add(key(p)));
    draw();
    B.busy(null, async () => {
      let n = 0;
      for (const p of list) { try { await askOne(p); n++; } catch (e) { asked.delete(key(p)); } }
      if (B.alive(nav)) draw();
      if (!n) throw new Error("Couldn't ask right now. Try again in a minute.");
      if (n < list.length) return `Asked for ${n} of ${list.length}. Try the rest again in a minute.`;
      return list.length === 1 ? `Asked for ${list[0].title}.` : `Asked for ${n} story pieces.`;
    });
  };
  pane.addEventListener("click", (e) => {
    const one = e.target.closest("[data-woask]");
    if (one) return ask([info.pieces[+one.dataset.woask]]);
    if (e.target.closest("[data-woall]")) return ask(storyToAsk());
    if (e.target.closest("[data-woevery]")) { everything = !everything; return draw(); }
  });
  const pick = (e) => {
    const row = e.target.closest("[data-won]");
    if (!row) return;
    const p = info.pieces[+row.dataset.won];
    if (p === focused) return;
    focused = p;
    const side = pane.querySelector(".wo-side");
    if (side) side.innerHTML = panel(p);
  };
  pane.addEventListener("mouseover", pick);
  pane.addEventListener("focusin", pick);
  pane.addEventListener("keydown", (e) => {
    const row = e.target.closest("[data-won]");
    if (row && e.key === "Enter") { const b = row.querySelector("[data-woask]"); if (b) b.click(); }
  });
  draw();
};
