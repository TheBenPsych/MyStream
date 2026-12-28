/* Glowfin web: Home, Light Trails part 1 (Ben approved 2026-12-23), the same as the TV and phone app. Three words along
   the top:
   - Home: Keep watching, New episodes for you, Arrived today and Coming up (with the day over each cover), then the
     rows you switched on.
     The top says what the cover you're on is and where you are in it; its picture stands on the logo's five lines.
   - What fits tonight: when do you want to be done, and who's here? It shows what still fits, the longest first.
   - Choose your rows: every row Home, Movies, Shows and Anime can have, on or off, in your order. The choice follows
     your profile to every TV, phone and browser (better rows, Ben 2026-12-26).
   Everything sits in one closure: the web scripts share one scope, so nothing here is a top-level name. */

(() => {
  const $ = (s, r) => (r || document).querySelector(s);
  const $$ = (s, r) => Array.from((r || document).querySelectorAll(s));
  const esc = (t) => String(t ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
  // Slim rows, and Jellyfin isn't asked to count every match (no row shows a total)
  const get = (path) => B.get(path + (path.includes("?") ? "&" : "?") + "EnableTotalRecordCount=false").then((r) => B.keep(r.Items || [])).catch(() => []);
  const showOf = (it) => it.SeriesId || it.Id;
  const dayOf = (d) => { const x = new Date(d); return new Date(x.getFullYear(), x.getMonth(), x.getDate()).getTime(); };
  const daysTo = (d) => Math.round((dayOf(d) - dayOf(Date.now())) / 86400000);

  B.openHome = (page, nav, grow) => {
    if (page === "fits") return fitsPage(nav);
    if (page === "rows") return rowsPage(nav);
    B.lightDoor("", "", grow);
    B.wireTop();
    return B.loadHomeRows(nav);
  };

  // ---------- the rows and which are on ----------
  // The same keys as the TV and phone app (PageRows.kt), so one choice works everywhere
  const PAGES = {
    HOME: { name: "Home", rows: [
      ["keep", "Keep watching"], ["newepisodes", "New episodes for you"], ["arrived", "Arrived today"], ["coming", "Coming up"], ["holiday", "Holiday movies (Christmas and more)"],
      ["mylist", "My List"], ["top10", "Top 10 this week"], ["because", "Picked for tonight"], ["new", "Recently added"], ["justreleased", "Just released"],
      ["trendingmissing", "Trending, not on Glowfin"], ["airing", "Anime airing this season"], ["watchagain", "Watch it again"],
    ] },
    MOVIES: { name: "Movies", rows: [
      ["because", "Good for tonight"], ["holiday", "Holiday movies (Christmas and more)"], ["top10", "Top 10 this week"], ["justreleased", "Just released"], ["new", "Recently added"], ["toprated", "Top rated you haven't seen"], ["standup", "Stand-up"], ["trendingmissing", "Trending, not on Glowfin"],
    ] },
    SHOWS: { name: "Shows", rows: [
      ["because", "Start something new"], ["top10", "Top 10 this week"], ["justreleased", "Just released"], ["new", "Recently added"], ["toprated", "Top rated you haven't seen"], ["trendingmissing", "Trending, not on Glowfin"],
    ] },
    ANIME: { name: "Anime", rows: [
      ["because", "Start something new"], ["top10anime", "Top 10 anime this week"], ["justreleased", "Just released"],
      ["gems", "Hidden gem anime"], ["animemovies", "Anime movies"], ["dubbed", "Dubbed anime"], ["new", "Recently added"], ["trendingmissing", "Trending, not on Glowfin"],
    ] },
  };
  // These start switched off on Home (they used to be folded into one line at the bottom of it)
  const RARE = ["new", "justreleased", "trendingmissing", "airing", "watchagain"];
  // What the account holds: {"HOME": "keep,-new,...", "MOVIES": "..."}, only the pages someone chose rows for. This
  // browser keeps a copy; "unsent" names the pages chosen here that aren't on the account yet.
  const ACCOUNT = "glowfin.rows.v1";
  const parse = (s) => { try { const o = JSON.parse(s || "{}"); return o && typeof o === "object" ? o : {}; } catch (e) { return {}; } };
  const copyKey = () => "gf-rows-" + B.me.id;
  const copy = () => { let s = ""; try { s = localStorage.getItem(copyKey()); } catch (e) { /* not kept here */ } const c = parse(s); return { pages: c.pages || {}, unsent: c.unsent || [] }; };
  const keepCopy = (c) => { try { localStorage.setItem(copyKey(), JSON.stringify(c)); return true; } catch (e) { return false; } };
  // Rows chosen on a TV, a phone or another browser since this one last looked. One made here that isn't sent yet stays.
  const readAccount = async () => {
    const saved = parse(((await B.prefs()).CustomPrefs || {})[ACCOUNT]), c = copy();
    Object.keys(PAGES).forEach((p) => { if (typeof saved[p] === "string" && saved[p] && !c.unsent.includes(p)) c.pages[p] = saved[p]; });
    keepCopy(c);
    if (c.unsent.length) await sendRows();
  };
  // Each page goes by itself, so a page chosen on the TV meanwhile isn't undone (the Kids profile's never go)
  let sending = Promise.resolve();
  const sendRows = () => (sending = sending.catch(() => {}).then(async () => {
    const c = copy(), sent = {};
    c.unsent.forEach((p) => { if (c.pages[p]) sent[p] = c.pages[p]; });
    if (!Object.keys(sent).length || B.me.kids) return;
    await B.savePrefs((custom) => { custom[ACCOUNT] = JSON.stringify(Object.assign(parse(custom[ACCOUNT]), sent)); });
    const now = copy();
    now.unsent = now.unsent.filter((p) => now.pages[p] !== sent[p]);
    keepCopy(now);
  }));
  // Asked once for each profile when the browser opens; a page waits a moment for it, never long
  let askedFor = "", asking = null;
  B.rowsReady = () => {
    if (askedFor !== B.me.id) { askedFor = B.me.id; asking = readAccount().catch(() => {}); }
    return Promise.race([asking, new Promise((done) => setTimeout(done, 700))]);
  };
  // Not chosen since the choice follows the profile: what this browser showed until now (only Home had a choice)
  const OLD_KEYS = { list: "mylist", top: "top10", released: "justreleased", missing: "trendingmissing", again: "watchagain" };
  const before = () => {
    let saved = "", unfolded = false;
    try {
      saved = localStorage.getItem("gf-homerows-" + B.me.id) || "";
      unfolded = localStorage.getItem("gf-unfold-" + B.uid()) === "1"; // brought back with the old line: they stay
    } catch (e) { /* not kept in this browser: the usual rows */ }
    const rows = saved.split(",").filter(Boolean).map((x) => { const off = x.startsWith("-"), k = x.replace("-", ""); return (off ? "-" : "") + (OLD_KEYS[k] || k); });
    return { rows, off: unfolded ? [] : RARE };
  };
  const choices = (page) => {
    const all = PAGES[page].rows, chosen = copy().pages[page];
    const { rows, off } = chosen ? { rows: chosen.split(","), off: [] } : page === "HOME" ? before() : { rows: [], off: [] };
    const seen = new Set();
    const list = rows.map((x) => {
      const row = all.find(([key]) => key === x.replace("-", ""));
      return row && !seen.has(row[0]) && seen.add(row[0]) && { key: row[0], name: row[1], on: !x.startsWith("-") };
    }).filter(Boolean);
    // A row that came with an update stands right after the one it usually follows, as in the app (RowOrder.kt)
    all.forEach(([key, name], i) => {
      if (seen.has(key)) return;
      const follows = i ? all[i - 1][0] : "";
      list.splice(list.findIndex((x) => x.key === follows) + 1, 0, { key, name, on: !off.includes(key) });
    });
    return list;
  };
  let sendSoon = 0;
  const saveChoices = (page, list) => {
    const c = copy();
    c.pages[page] = list.map((x) => (x.on ? "" : "-") + x.key).join(",");
    if (!B.me.kids && !c.unsent.includes(page)) c.unsent.push(page);
    if (!keepCopy(c)) return B.toast("This browser didn't keep that.");
    clearTimeout(sendSoon);
    // (Tower away: they go the next time Glowfin opens)
    sendSoon = setTimeout(() => sendRows().catch(() => {}), 800);
  };
  // The rows of Movies, Shows and Anime, top to bottom: the ones that always stay, then the chosen ones in their order.
  // rows = { key: () => its html or a promise of it }, asked for only when the row is on.
  B.chosenRows = async (page, fixed, rows) => {
    if (!B.me.kids) await B.rowsReady();
    const keys = B.me.kids ? ["holiday", "kids", "new"] : choices(page).filter((x) => x.on).map((x) => x.key);
    return fixed.concat(keys.filter((k) => rows[k]).map((k) => rows[k]()));
  };

  // "Today", "Tomorrow", "Friday", "January 9", and "Season 2, episode 5 · Friday"
  const dayWords = (at) => {
    const n = daysTo(at * 1000);
    return n <= 0 ? "Today" : n === 1 ? "Tomorrow" : new Date(at * 1000).toLocaleDateString("en-US", n < 7 ? { weekday: "long" } : { month: "long", day: "numeric" });
  };
  // A cover with the day over it, on a line in the logo's colours. No day known: the line alone, so the covers stand level.
  B.dayCard = (it, day) => B.posterCard(it).replace(/<\/a>\s*$/, `<span class="dayo">${day ? esc(day) : "&nbsp;"}</span></a>`);
  // ---------- Airing this season, on Home and Anime ----------
  // Better rows (Ben 2026-12-26): only anime MyAnimeList says is airing now (Tower keeps that list), the next episode
  // soonest first. Sonarr or Harbor only adds the day. While Tower has no list yet: what Jellyfin calls Continuing.
  B.airing = async () => {
    const F = B.ROW_FIELDS, liked = (it) => (it.UserData || {}).Likes !== false;
    const [r, ids] = await Promise.all([B.call("GET", "api/home/airing").catch(() => null), B.animeIds("Series")]);
    const list = ((r && r.shows) || []).filter((x) => ids.has(x.id)).slice(0, 60);
    if (list.length) {
      const by = {};
      (await get(`/Items?userId=${B.uid()}&Ids=${list.map((x) => x.id).join(",")}&Fields=${F}`)).forEach((it) => { by[it.Id] = it; });
      const found = list.map((x) => ({ item: by[x.id], season: x.season, episode: x.episode, at: x.at && daysTo(x.at * 1000) >= 0 ? x.at : 0 })).filter((x) => x.item && liked(x.item));
      if (found.length) return found;
    }
    const libs = (await B.libs("shows")).filter(B.isAnimeLib);
    const lists = await Promise.all(libs.map((l) => get(`/Items?userId=${B.uid()}&ParentId=${l.Id}&IncludeItemTypes=Series&Recursive=true&SeriesStatus=Continuing&SortBy=DateLastContentAdded&SortOrder=Descending&Limit=60&ImageTypes=Primary&Fields=${F}`)));
    return lists.flat().filter(liked).map((item) => ({ item, at: 0 }));
  };
  B.dayWords = dayWords;
  B.airingRow = async (title, place) => {
    const list = await B.airing(), days = list.slice(0, 20).some((x) => x.at);
    list.forEach((x) => { if (x.at) airNotes[x.item.Id] = B.topLine.coming(x); });
    return B.rowOf(title, list, (x) => (days ? B.dayCard(x.item, x.at ? dayWords(x.at) : "") : B.posterCard(x.item)), [place, "airing"], { days });
  };

  // ---------- what the first rows hold (ui/door/Tonight.kt) ----------
  // New episodes for you (Ben 2026-12-27), on Home and Shows: the next episode of each show that arrived this week, the
  // newest first, with the day it came. Once it's started, or after a week, it stands with the others again.
  B.newEpisodes = (nextUp) => {
    const items = nextUp.filter(B.isNewEp).sort((a, b) => String(b.DateCreated).localeCompare(String(a.DateCreated))), lines = {};
    items.forEach((it) => {
      const n = daysTo(it.DateCreated), day = n >= 0 ? "Today" : n === -1 ? "Yesterday" : new Date(it.DateCreated).toLocaleDateString("en-US", { weekday: "long" });
      lines[it.Id] = `S${it.ParentIndexNumber || 1} \u00B7 E${it.IndexNumber || 1} \u00B7 ${day}`;
    });
    return { items, lines };
  };
  // showNew: someone who switched New episodes for you off finds those episodes in Keep watching
  B.tonight = ({ partWay, nextUp, newest, asked, soon, last, after }, showNew = true) => {
    const added = (it) => (it.DateCreated ? daysTo(it.DateCreated) : -999);
    const once = (list) => { const seen = new Set(); return list.filter((it) => !seen.has(showOf(it)) && seen.add(showOf(it))); };
    const resuming = once(partWay), on = new Set(resuming.map(showOf));
    const next = once(nextUp).filter((it) => !on.has(showOf(it)));
    const fresh = B.newEpisodes(showNew ? next : []);
    next.forEach((it) => on.add(showOf(it)));
    // The show closest to the one you just finished, in its place
    const pick = after && !on.has(after.pick.Id) ? after.pick : null;
    if (pick) on.add(pick.Id);
    const titles = newest.filter((it) => !on.has(showOf(it)) && !(it.UserData || {}).Played);
    const todays = titles.filter((it) => added(it) === 0), isAsked = (it) => asked.includes(it.Id);
    const today = todays.filter(isAsked).concat(todays.filter((it) => !isAsked(it))).slice(0, 10);
    const arrived = today.length ? today : titles.filter((it) => added(it) > -7).slice(0, 10);
    const here = new Set(arrived.map(showOf));
    const keep = B.watchingOrder(resuming, next.filter((it) => !fresh.items.includes(it)).concat(pick || []), pick ? Object.assign({}, last, { [pick.Id]: after.at }) : last);
    const coming = soon.filter((x) => !on.has(x.item.Id) && !here.has(x.item.Id));
    const notes = {}, days = {};
    arrived.forEach((it) => {
      notes[it.Id] = isAsked(it) ? "It's here. You asked for it." : B.topLine.came(it.DateCreated);
    });
    if (pick) notes[pick.Id] = `You finished ${after.name}. This one comes closest.`;
    coming.forEach((x) => {
      days[x.item.Id] = dayWords(x.at);
      notes[x.item.Id] = B.topLine.coming(x);
    });
    return { keep, fresh, arrived, arrivedName: today.length ? "Arrived today" : "Arrived this week", coming: coming.map((x) => x.item), after: pick ? { [pick.Id]: `After ${after.name}` } : {}, asked: arrived.filter(isAsked).map((it) => it.Id), notes, days };
  };
  // The next episode on its way of each show you've started or hearted. Tower asks Sonarr (or Harbor); a Tower that
  // hasn't updated itself yet, or that can't be reached, just means there is no Coming up this time.
  const comingUp = async (F) => {
    const r = await B.call("GET", "api/home/soon").catch(() => null);
    const shows = ((r && r.shows) || []).filter((x) => x.id);
    if (!shows.length) return [];
    const items = await get(`/Items?userId=${B.uid()}&Ids=${shows.map((x) => x.id).join(",")}&Fields=${F}`);
    return shows.map((x) => Object.assign({ item: items.find((it) => it.Id === x.id) }, x)).filter((x) => x.item);
  };
  // What you asked for in Requests that is here now
  const askedHere = async () => {
    const me = B.seerr && B.seerrMe ? await B.seerrMe().catch(() => null) : null;
    if (!me || !me.active || !me.userFound) return [];
    const list = await B.seerr(`/request?take=20&skip=0&sort=added&requestedBy=${me.jellyseerrUserId}`).catch(() => null);
    return ((list && list.results) || []).map((r) => r.media && r.media.jellyfinMediaId).filter(Boolean);
  };
  const watching = (F) => {
    const u = B.uid();
    return Promise.all([
      get(`/UserItems/Resume?userId=${u}&IncludeItemTypes=Movie&Limit=20&Fields=${F}`),
      get(`/UserItems/Resume?userId=${u}&IncludeItemTypes=Episode&Limit=20&Fields=${F}`).then(B.keepResume),
      get(`/Shows/NextUp?userId=${u}&Limit=40&Fields=${F}&enableResumable=false&enableRewatching=true`).then((l) => B.fixNextUp(l, F)).then(B.keep),
      B.lastWatched(),
    ]).then(([movies, eps, nextUp, last]) => ({
      partWay: movies.concat(eps).sort((a, b) => String((b.UserData || {}).LastPlayedDate || "").localeCompare(String((a.UserData || {}).LastPlayedDate || ""))),
      nextUp,
      last,
    }));
  };

  // ---------- the words at the top ----------
  let notes = {};
  const airNotes = {};
  // The big thin sentence, then the name, one line of facts with one score, and the story (Ben 2026-12-28, BigWords.kt)
  // say: what this row says about it ("Number 3 this week.")
  const words = (it, notes, say) => {
    const ep = it.Type === "Episode", next = ep || !!it.EpisodeName, name = (ep ? it.SeriesName : it.Name) || "";
    const own = ((it.UserData || {}).PlaybackPositionTicks || 0) > 0 ? "" : notes[it.Id] || airNotes[it.Id];
    // (Movie sets and This week say something of their own: sets.js)
    const says = it.says || {}, line = says.line || say || own || B.topLine.about(it, next);
    const facts = says.facts ? [says.facts] : ep
      ? [it.ParentIndexNumber != null && `S${it.ParentIndexNumber}`, it.IndexNumber != null && `E${it.IndexNumber}`, it.EpisodeName || it.Name]
      : [it.Type === "Series" ? "Show" : it.Type === "Movie" ? "Movie" : "", it.ProductionYear, it.Type === "Movie" && it.RunTimeTicks ? B.len(B.minutes(it.RunTimeTicks)) : "", it.OfficialRating, it.Type === "Series" && it.ChildCount ? B.many(it.ChildCount, "season") : "", (it.Genres || [])[0], B.sdLabel(B.sdInfo(it.Id)), (it.UserData || {}).Played && "Watched"];
    const score = ep ? "" : B.oneScore(it);
    return `${line ? `<p class="hline">${esc(line)}</p>` : ""}<div class="dt-name"><div class="t${line ? " named" : ""}${name.length > 22 ? " long" : ""}">${esc(name)}</div></div>
      <div class="hfacts"><div class="meta">${facts.filter(Boolean).map((b) => `<span>${esc(String(b))}</span>`).join("")}${score ? `<span data-one="1">${esc(score)}</span>` : ""}</div></div>
      <div class="ov">${esc(says.story || it.Overview || "")}</div>`;
  };

  // Movies, Shows and Anime say the same about their covers
  B.lightWords = (it, say) => words(it, {}, say);

  // ---------- Home ----------
  B.loadHomeRows = async (nav) => {
    // Back from the player: Keep watching waits for the spot you stopped at (a few seconds at most)
    if (B.savingSpot) await B.savingSpot;
    if (!B.alive(nav)) return;
    const u = B.uid(), F = B.ROW_FIELDS, rowsEl = $("#rows");
    await B.rowsReady();
    if (!B.alive(nav)) return;
    const shown = choices("HOME").filter((x) => x.on).map((x) => x.key), has = (...keys) => keys.some((k) => shown.includes(k));
    if (!shown.length) {
      $("#doorTop")?.remove();
      rowsEl.innerHTML = B.emptyPage("list", "Every row is switched off", "Choose your rows, at the top, brings them back.", '<a class="btn white" href="#/home?v=rows">Choose your rows</a>');
      return;
    }
    // Each row has its place from the start, so a slow one joins where it belongs and moves nothing above it
    const spinner = rowsEl.innerHTML;
    rowsEl.innerHTML = shown.map((k) => `<div class="hrow" data-row="${k}"></div>`).join("") + `<div id="homeWait">${spinner}</div>`;
    const drawn = {};
    let first = null;
    // A fresh row swaps in quietly over last time's copy: nothing is redrawn when it's the same, and otherwise the
    // cover you're on and how far the row is scrolled stay where they were
    const put = (key, html) => {
      const box = $(`.hrow[data-row="${key}"]`, rowsEl);
      if (!box || drawn[key] === html || (drawn[key] === undefined && !html)) return;
      drawn[key] = html;
      const lit = box.contains(document.activeElement) ? document.activeElement.getAttribute("href") : null;
      const x = $(".strip", box) ? $(".strip", box).scrollLeft : 0;
      box.innerHTML = html;
      if (html) { const w = $("#homeWait"); if (w) w.remove(); }
      if (x && $(".strip", box)) $(".strip", box).scrollLeft = x;
      if (lit) { const back = $$("a.poster", box).find((a) => a.getAttribute("href") === lit) || $(".poster", box) || $(".poster", rowsEl); if (back) back.focus({ preventScroll: true }); }
    };
    // The first row there is gets the highlight, once every row above it has answered
    const settled = new Set();
    const land = () => {
      const key = shown.find((k) => drawn[k] || !settled.has(k)), card = key && $(`.hrow[data-row="${key}"] .poster`, rowsEl);
      if (!card) return;
      if (!first) { first = B.items[card.dataset.id]; if (first) B.wireDescribe(first, { words: (it, say) => words(it, notes, say) }); }
      // (never away from the menu or a word at the top)
      const on = document.activeElement;
      if (!on || on === document.body) card.focus({ preventScroll: true });
    };

    // What you're in the middle of: the cover with its words beside it (B.keepCard)
    const wide = (it, note) => (it.Type === "Episode" ? B.keepCard(Object.assign({}, it, { Name: it.SeriesName, EpisodeName: it.Name }), { href: B.hrefOf(it), note }) : B.keepCard(it, { note }));
    const cover = (it, opts) => (it.Type === "Episode" ? B.posterCard(Object.assign({}, it, { Name: it.SeriesName, EpisodeName: it.Name }), Object.assign({ href: B.hrefOf(it), noTick: true }, opts)) : B.posterCard(it, opts));
    const tonight = (d, last) => {
      const t = B.tonight(d, has("newepisodes"));
      notes = t.notes;
      put("keep", B.row("Keep watching", t.keep.map((it) => wide(it, t.after[it.Id]))));
      put("newepisodes", B.row("New episodes for you", t.fresh.items.map((it) => wide(it, t.fresh.lines[it.Id]))));
      put("arrived", B.row(t.arrivedName, t.arrived.map((it) => cover(it, t.asked.includes(it.Id) ? { chip: "You asked" } : {}))));
      // The day stands over each cover, on a line in the logo's colours
      ["keep", "newepisodes", "arrived", "coming"].forEach((k) => { if (last) settled.add(k); });
      put("coming", B.row("Coming up", t.coming.map((it) => B.dayCard(it, t.days[it.Id])), { days: true }));
      land();
    };

    // Last time's first rows (kept in this browser for each profile) show at once while the fresh ones load
    const savedKey = "gf-tonight-" + u;
    if (has("keep", "newepisodes", "arrived", "coming")) {
      try {
        const saved = JSON.parse(localStorage.getItem(savedKey) || "null");
        if (saved && Date.now() - saved.t < 86400000) {
          [...(saved.d.after ? [saved.d.after.pick] : []), ...saved.d.partWay, ...saved.d.nextUp, ...saved.d.newest, ...saved.d.soon.map((x) => x.item)].forEach((it) => { B.items[it.Id] = it; });
          tonight(saved.d);
        }
      } catch (e) { /* a broken saved copy is ignored */ }
    }

    const byDate = (a, b) => String(b.DateCreated || "").localeCompare(String(a.DateCreated || ""));
    const newestOf = (type, more) => get(`/Items?userId=${u}&IncludeItemTypes=${type}&Recursive=true${more || ""}&SortBy=DateCreated&SortOrder=Descending&Limit=30&Fields=${F}`);
    const both = (more) => Promise.all([newestOf("Movie", more), newestOf("Series", more)]).then(([m, s]) => m.concat(s).sort(byDate).slice(0, 30));
    const quick = (p, ms) => Promise.race([p, new Promise((done) => setTimeout(() => done(null), ms))]);
    const alive = () => B.alive(nav) && rowsEl.isConnected;
    // Everything is asked for at the same time, and only the rows that are on. Home never waits for its slowest row.
    const newest = has("arrived", "new") ? both() : Promise.resolve([]);
    const soonP = has("coming") ? comingUp(F) : Promise.resolve([]), askedP = has("arrived") ? askedHere() : Promise.resolve([]);
    const later = (key, ask) => (has(key) ? Promise.resolve().then(ask).catch(() => "").then((html) => { if (alive()) { settled.add(key); put(key, html); land(); } }) : null);
    const slow = [
      later("holiday", () => (B.holidayRow ? B.holidayRow() : "")),
      later("mylist", async () => B.rowOf("My List", await both("&Filters=IsFavorite"), (it) => B.posterCard(it), ["home", "list"])),
      later("top10", async () => {
        const [m, s] = B.trending ? await Promise.all([B.trending("Movie").catch(() => []), B.trending("Series").catch(() => [])]) : [[], []];
        const top = [];
        for (let i = 0; i < 10 && top.length < 10; i++) { if (m[i]) top.push(m[i]); if (s[i]) top.push(s[i]); }
        return B.row("Top 10 this week", B.top10(top.slice(0, 10)));
      }),
      later("because", async () => {
        const list = await B.picked();
        list.forEach((x) => { airNotes[x.item.Id] = x.why; });
        return B.rowOf("Picked for tonight", list.map((x) => x.item), (it) => B.posterCard(it), ["home", "because"]);
      }),
      later("new", async () => B.rowOf("Recently added", await newest, (it) => B.posterCard(it), ["home", "new"])),
      later("justreleased", async () => B.rowOf("Just released", B.justReleased ? await B.justReleased({ movies: true, shows: true }) : [], (card) => card, ["home", "released"])),
      later("trendingmissing", async () => B.row("Trending, not on Glowfin", (B.trendingMissing ? await B.trendingMissing() : []).map(({ r, kind }) => (B.askCard ? B.askCard(Object.assign({ mediaType: kind === "movies" ? "movie" : "tv" }, r)) : "")), B.me.kids ? {} : { seeAll: "#/requests" })),
      later("airing", () => B.airingRow("Anime airing this season", "home")),
      later("watchagain", async () => B.rowOf("Watch it again", await get(`/Items?userId=${u}&IncludeItemTypes=Movie,Series&Recursive=true&Filters=IsPlayed&MinCommunityRating=7&SortBy=Random&Limit=30&ImageTypes=Primary&Fields=${F}`), (it) => B.posterCard(it), ["home", "again"])),
    ];
    if (has("keep", "newepisodes", "arrived", "coming")) {
      const [mine, fresh] = await Promise.all([watching(F), newest]);
      const [soon0, asked0, after] = await Promise.all([quick(soonP, 1200), quick(askedP, 1200), has("keep") ? quick(B.afterShow(mine.last).catch(() => null), 1200) : null]);
      if (!alive()) return;
      const draw = (soon, asked) => {
        const d = { partWay: mine.partWay, nextUp: mine.nextUp, last: mine.last, newest: fresh.slice(0, 20), soon, asked, after };
        try { localStorage.setItem(savedKey, JSON.stringify({ t: Date.now(), d })); } catch (e) { /* full: not kept */ }
        tonight(d, true);
      };
      draw(soon0 || [], asked0 || []);
      // Tower had to look for a while: what's coming up joins once it's known (not while a title is open)
      if (!soon0 || !asked0) Promise.all([soonP, askedP]).then(([soon, asked]) => { if (alive() && !document.body.classList.contains("title-open")) draw(soon, asked); });
    }
    // Speed batch 6 (F6): the first Home of this visit says how long the browser took to open, for Server > Health > Speed
    if (!B.openSent) { B.openSent = true; B.call("POST", "api/speed/report", { kind: "open", ms: Math.round(performance.now() - (B.whoAt && B.pickedAt > B.whoAt ? B.pickedAt - B.whoAt : 0)), device: /Mobi/.test(navigator.userAgent) ? "Phone browser" : "Browser" }).catch(() => {}); }
    B.loadHomeNotices(nav);
    await Promise.all(slow);
    if (!alive()) return;
    const wait = $("#homeWait");
    if (wait) wait.remove();
    if (!$(".poster", rowsEl)) {
      $("#doorTop")?.remove();
      rowsEl.innerHTML = B.emptyPage("film", "Nothing here yet", "Start something in Movies or Shows and it waits for you here.");
      B.lostPage();
    }
  };

  // ---------- What fits tonight ----------
  const HALF = 30 * 60000, STOPS = 6, MOST = 60;
  // Kept while the browser is open: the stop you picked (6 = any time) and who's here besides you
  let stop = 3, here = [], fitsKept = null;
  const stopsFrom = (now) => {
    const hour = new Date(now); hour.setMinutes(0, 0, 0);
    let t = hour.getTime();
    while (t - now < 15 * 60000) t += HALF;
    return Array.from({ length: STOPS }, (_, i) => t + i * HALF);
  };
  const short = (t) => B.clock(new Date(t)).split(/\s/)[0];
  const longLen = (m) => (m >= 60 ? `${Math.floor(m / 60)}h ${m % 60}m` : `${m}m`);
  const fitTitle = (it) => {
    const secs = ((it.RunTimeTicks || 0) - ((it.UserData || {}).PlaybackPositionTicks || 0)) / 1e7;
    if (secs < 120) return null;
    const m = Math.ceil(secs / 60), at = [it.ParentIndexNumber != null ? `S${it.ParentIndexNumber}` : "", it.IndexNumber != null ? `E${it.IndexNumber}` : ""].filter(Boolean).join(" ");
    const len = it.Type === "Episode" ? [at, longLen(m)].filter(Boolean).join(" \u00B7 ") : it.Type === "Series" ? `First episode \u00B7 ${longLen(m)}` : longLen(m);
    return { it, m, words: (it.UserData || {}).PlaybackPositionTicks > 0 ? `${len} left` : len };
  };
  const loadFits = async () => {
    const u = B.uid(), F = B.ROW_FIELDS;
    if (fitsKept && fitsKept.id === B.me.id && Date.now() - fitsKept.t < 300000) return fitsKept;
    const best = (type, n) => get(`/Items?userId=${u}&IncludeItemTypes=${type}&Recursive=true&Filters=IsUnplayed&ImageTypes=Primary&SortBy=CommunityRating&SortOrder=Descending&Limit=${n}&Fields=${F}${type === "Series" ? ",RecursiveItemCount" : ""}`);
    const [mine, movies, shows] = await Promise.all([watching(F), best("Movie", 140), best("Series", 40)]);
    const own = mine.partWay.concat(mine.nextUp), started = new Set(own.map(showOf)), seen = new Set();
    const titles = own.concat(movies.concat(shows.filter((it) => !B.begun(it))).filter((it) => !started.has(it.Id)))
      .filter((it) => !(it.UserData || {}).Played && (it.UserData || {}).Likes !== false && !seen.has(showOf(it)) && seen.add(showOf(it)))
      .map(fitTitle).filter(Boolean);
    const kept = { id: B.me.id, t: Date.now(), titles, people: [], seen: {} };
    if (titles.length) fitsKept = kept;
    return kept;
  };
  // Tower knows what everyone has finished. Off, or not updated yet: the page is about you alone, without Who's here.
  const loadPeople = async (kept) => {
    if (kept.asked || !kept.titles.length) return;
    const r = await B.call("POST", "api/home/seen", { ids: kept.titles.map((x) => x.it.Id) });
    kept.asked = true;
    kept.people = ((r && r.people) || []).filter((p) => p.id !== B.me.id).slice(0, 5);
    kept.seen = (r && r.seen) || {};
  };
  const fitsPage = async (nav) => {
    B.page().innerHTML = B.top("") + `<div class="hpage fits">
      <div class="fhead"><div><h1 id="fitT">&nbsp;</h1><p id="fitN">&nbsp;</p></div><div class="fwho" id="fitW" hidden></div></div>
      <div class="fscroll"><div class="fline" id="fitL" role="radiogroup" aria-label="Be done by"></div></div>
      <div class="fgrid" id="fitG">${B.spinner()}</div></div>`;
    B.wireTop();
    // Watching together on Who's watching: these people are here
    if (B.couch) { here = B.couch.filter((id) => id !== B.me.id); B.couch = null; }
    const kept = await loadFits();
    if (!B.alive(nav) || !$("#fitG")) return;
    here = here.filter((id) => !kept.people.length || kept.people.some((p) => p.id === id));
    let drawn = "";
    const draw = () => {
      if (!$("#fitG")) return;
      const now = Date.now(), stops = stopsFrom(now), until = stops[stop], room = until ? Math.floor((until - now) / 60000) : null;
      const gone = new Set(here.flatMap((id) => kept.seen[id] || []));
      let list = kept.titles.filter((x) => (room === null || x.m <= room) && !gone.has(x.it.Id));
      if (room !== null) list = list.slice().sort((a, b) => b.m - a.m);
      list = list.slice(0, MOST);
      $("#fitT").textContent = until ? `Be done by ${B.clock(new Date(until))}` : "Watch as late as you like";
      const h = Math.floor((room || 0) / 60), rest = (room || 0) % 60;
      const time = [h ? (h === 1 ? "hour" : `${h} hours`) : "", rest ? (rest === 1 ? "1 minute" : `${rest} minutes`) : ""].filter(Boolean).join(" and ");
      $("#fitN").textContent = room === null ? `${list.length} that ${here.length ? "nobody here has" : "you haven't"} finished` : `${list.length === 1 ? "1 thing fits" : `${list.length} things fit`} in the next ${time}`;
      // The line of light: now at the left, a stop every half hour, and Any time at its end
      const span = stops[STOPS - 1] - now + 34 * 60000, at = (i) => (i >= STOPS ? 100 : ((stops[i] - now) / span) * 100);
      const line = `<i class="fl0"></i><i class="fl1" style="width:${at(stop)}%"></i><span class="fnow">Now</span>`
        + stops.concat(null).map((t, i) => `<button type="button" role="radio" aria-checked="${i === stop}" class="${i < stop ? "in" : i === stop ? "on" : ""}" style="left:${at(i)}%" data-stop="${i}"><b></b><span>${t ? esc(short(t)) : "Any time"}</span></button>`).join("");
      const L = $("#fitL"), lit = L.contains(document.activeElement) ? document.activeElement.dataset.stop : null;
      L.innerHTML = line;
      if (lit) $(`[data-stop="${lit}"]`, L).focus({ preventScroll: true });
      const W = $("#fitW");
      W.hidden = !kept.people.length;
      const face = (p, name, on, me) => `<${me ? "span" : `button type="button" data-who="${esc(p.id)}" aria-pressed="${on}"`} class="fface${on ? " on" : ""}" title="${esc(name)}">${B.picHtml(p, "", 100)}<small>${esc(name)}</small></${me ? "span" : "button"}>`;
      const whoLit = W.contains(document.activeElement) ? document.activeElement.dataset.who : null;
      W.innerHTML = `<em>Who's here</em>${face(B.me, "You", true, true)}${kept.people.map((p) => face(p, p.name, here.includes(p.id))).join("")}`;
      if (whoLit) $(`[data-who="${whoLit}"]`, W).focus({ preventScroll: true });
      const html = list.map((x) => {
        const ends = now + x.m * 60000, words = `${x.words}, ends at ${B.clock(new Date(ends))}`;
        const it = x.it.Type === "Episode" ? Object.assign({}, x.it, { Name: x.it.SeriesName, EpisodeName: x.it.Name }) : x.it;
        return `<div class="fcard">${B.posterCard(it, { href: B.hrefOf(x.it), noTick: true }).replace(/ title="[^"]*"/, ` title="${esc(`${it.Name}: ${words}`)}"`)}<small>Done ${esc(short(ends))}</small></div>`;
      }).join("") || `<p class="fnone">${here.length ? "Nothing here is new to everyone and that short. Pick a later time." : kept.titles.length ? "Nothing you haven't seen is that short. Pick a later time." : "Nothing to pick from yet."}</p>`;
      if (html !== drawn) { drawn = html; $("#fitG").innerHTML = html; }
    };
    draw();
    // (a phone: the line is wider than the screen, so start with the picked time in sight)
    const S = $(".fscroll"), knob = $("#fitL .on");
    if (S.scrollWidth > S.clientWidth && knob) S.scrollLeft = knob.offsetLeft - S.clientWidth / 2;
    // Moving along the line with the arrow keys picks as you go, like the TV
    const pick = (i) => { stop = Math.max(0, Math.min(STOPS, i)); draw(); };
    $("#fitL").onclick = (e) => { const b = e.target.closest("[data-stop]"); if (b) { b.focus({ preventScroll: true }); pick(+b.dataset.stop); } };
    $("#fitL").onkeydown = (e) => {
      const by = { ArrowLeft: -1, ArrowRight: 1 }[e.key];
      if (!by || e.defaultPrevented) return;
      e.preventDefault(); e.stopPropagation();
      pick(stop + by);
      const b = $(`[data-stop="${stop}"]`); if (b) b.focus({ preventScroll: true });
    };
    $("#fitW").onclick = (e) => {
      const b = e.target.closest("[data-who]"); if (!b) return;
      here = here.includes(b.dataset.who) ? here.filter((x) => x !== b.dataset.who) : here.concat(b.dataset.who);
      draw();
    };
    if (!B.touchScreen()) { const b = $("#fitL .on"); if (b && (!document.activeElement || document.activeElement === document.body)) b.focus({ preventScroll: true }); }
    // The times move on with the clock
    B.every(60000, draw);
    loadPeople(kept).then(() => { if (B.alive(nav)) draw(); }).catch(() => {});
  };

  // ---------- Choose your rows ----------
  const rowsPage = async (nav) => {
    let page = "HOME", list = choices(page), at = list[0].key;
    B.page().innerHTML = B.top("") + `<div class="hpage hrows"><div class="rpages" id="rowT" role="tablist" aria-label="Which page">${Object.keys(PAGES).map((p) => `<button type="button" role="tab" data-page="${p}">${PAGES[p].name}</button>`).join("")}</div>
      <div class="rlist" id="rowL" role="listbox"></div><div class="rpick" id="rowP"></div></div>`;
    B.wireTop();
    const draw = (focus) => {
      const i = list.findIndex((x) => x.key === at), row = list[i], name = PAGES[page].name;
      $$("[data-page]", $("#rowT")).forEach((b) => { const on = b.dataset.page === page; b.classList.toggle("on", on); b.setAttribute("aria-selected", on); });
      $("#rowL").setAttribute("aria-label", `${name}'s rows`);
      $("#rowL").innerHTML = list.map((x) => `<button type="button" role="option" aria-selected="${x.key === at}" class="rline${x.key === at ? " on" : ""}" data-row="${x.key}"><span>${esc(x.name)}</span><b class="${x.on ? "yes" : ""}">${x.on ? "On" : "Off"}</b></button>`).join("");
      const place = list.slice(0, i + 1).filter((x) => x.on).length;
      $("#rowP").innerHTML = `<div><b>${esc(row.name)}</b><small>${row.on ? `Shown in place ${place}${page === "HOME" ? "." : ", under Keep watching."}` : `Not shown on ${name}.`}</small><small class="rsame">${B.me.kids ? "" : "Same on all your TVs, phones and browsers"}</small></div>
        <button type="button" class="btn" data-do="flip">${row.on ? "Turn off" : "Turn on"}</button>
        <button type="button" class="btn" data-do="up" ${i === 0 ? "disabled" : ""}>Up</button>
        <button type="button" class="btn" data-do="down" ${i === list.length - 1 ? "disabled" : ""}>Down</button>`;
      const el = focus && $(focus);
      if (el && !el.disabled) el.focus({ preventScroll: focus.startsWith("[data-do") });
      else if (el) $('[data-do="flip"]').focus({ preventScroll: true });
    };
    draw(B.touchScreen() ? null : ".rline.on");
    $("#rowT").onclick = (e) => {
      const b = e.target.closest("[data-page]"); if (!b || b.dataset.page === page) return;
      page = b.dataset.page; list = choices(page); at = list[0].key;
      draw();
    };
    $("#rowL").onclick = (e) => {
      const b = e.target.closest("[data-row]"); if (!b) return;
      at = b.dataset.row;
      // Opened with a key: its choices are next, like the TV
      draw(e.detail === 0 ? '[data-do="flip"]' : `[data-row="${at}"]`);
    };
    $("#rowL").addEventListener("focusin", (e) => { const b = e.target.closest("[data-row]"); if (b && b.dataset.row !== at) { at = b.dataset.row; draw(`[data-row="${at}"]`); } });
    $("#rowP").onclick = (e) => {
      const b = e.target.closest("[data-do]"); if (!b) return;
      const i = list.findIndex((x) => x.key === at), what = b.dataset.do;
      if (what === "flip") list[i].on = !list[i].on;
      else { const to = i + (what === "up" ? -1 : 1); if (to < 0 || to >= list.length) return; list = list.slice(); list.splice(to, 0, list.splice(i, 1)[0]); }
      saveChoices(page, list);
      draw(`[data-do="${what}"]`);
      const line = $(".rline.on"); if (line) line.scrollIntoView({ block: "nearest" });
    };
    // Rows chosen on a TV or phone just now
    if (B.me.kids) return;
    await readAccount().catch(() => {});
    if (!B.alive(nav) || !$("#rowL")) return;
    const fresh = choices(page), same = (l) => l.map((x) => x.key + x.on).join();
    if (same(fresh) === same(list)) return;
    list = fresh;
    draw($("#rowL").contains(document.activeElement) ? ".rline.on" : null);
  };
})();
