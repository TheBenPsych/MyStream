/* Glowfin web: Movies > Movie sets and Anime > This week (Ben 2026-12-28), two pages of rows like For you. The top says which
   movie of a set is next, with its covers standing on the lines, and on which day the next episode comes. Several short
   rows stand side by side, each name over its first cover; a phone keeps them under each other.
   The app says the same (MovieSets.kt, ThisWeek.kt). */

(() => {
  const get = (path) => B.get(path).then((r) => B.keep((r && r.Items) || []));
  const ud = (it) => it.UserData || {}, size = (set) => set.ChildCount || 0;
  const seenOf = (set) => (ud(set).UnplayedItemCount == null ? 0 : Math.max(0, size(set) - ud(set).UnplayedItemCount));
  const card = (it) => B.posterCard(it, { noTick: true });
  // rows = [[name, titles]]: one strip, each name over the first cover of its part
  const sideBySide = (rows) => {
    rows = rows.filter(([, list]) => list.length);
    if (B.phoneLayout()) return rows.map(([name, list]) => B.row(name, list.map(card)));
    const cards = rows.flatMap(([name, list]) => list.map((it, i) => (i ? card(it) : card(it).replace('class="poster"', `class="poster part${list.length === 1 && name.length > 12 ? " lone" : ""}"`).replace(/<\/a>\s*$/, `<b class="partname">${esc(name)}</b></a>`))));
    return [B.row("", cards).replace('class="rowx', 'class="rowx parts')];
  };
  const page = (name, color) => { B.lightDoor(name, color); B.wireTop(); };
  const empty = (title, line) => { const top = $("#doorTop"); if (top) top.hidden = true; $("#rows").innerHTML = B.emptyPage("film", title, line); };

  // ---------- Movie sets ----------
  const isStarted = (set) => seenOf(set) > 0 && seenOf(set) < size(set);
  const partWay = (it) => ud(it).PlaybackPositionTicks > 0 && !ud(it).Played;
  const nextOf = (movies) => movies.find(partWay) || movies.find((x) => !ud(x).Played) || movies[0];
  const saysOf = (movies) => {
    const next = nextOf(movies), seen = movies.filter((x) => ud(x).Played).length, films = movies.every((x) => x.Type === "Movie");
    const line = seen === movies.length ? (seen === 1 ? "You've seen it." : "You've seen all of these.")
      : seen ? `You've seen ${B.topLine.number(seen)} of these. ${next.Name} is next.` : movies.length > 1 ? `It starts with ${next.Name}.` : "";
    const minutes = movies.reduce((n, x) => n + B.minutes(x.RunTimeTicks), 0), whole = films && movies.every((x) => x.RunTimeTicks);
    return {
      line,
      facts: [B.many(movies.length, films ? "movie" : "title"), whole && B.topLine.lengthLeft(minutes)].filter(Boolean).join(" \u00B7 "),
      story: `This opens the set, every movie in order.${next.Type === "Movie" ? ` Play there starts ${next.Name}.` : ""}`,
    };
  };
  // The covers on the lines, the biggest first: the next one, then those before it, then those after it
  const standing = (movies) => { const at = movies.indexOf(nextOf(movies)); return [movies[at], ...movies.slice(0, at).reverse(), ...movies.slice(at + 1)].slice(0, 3); };
  const stand = (it, top) => {
    let box = $(".hstand", top);
    if (!box) { top.insertAdjacentHTML("afterbegin", '<div class="hstand" aria-hidden="true"></div>'); box = $(".hstand", top); }
    const urls = (it.stands || []).map((x) => B.poster(x, 480)).filter(Boolean);
    if (box.dataset.of === urls.join()) return;
    box.dataset.of = urls.join();
    box.innerHTML = urls.map((u) => `<img src="${esc(u)}" alt="">`).join("");
    // (after the page let go of the last picture's colours)
    if (urls[0]) setTimeout(() => { if (box.isConnected && box.dataset.of === urls.join()) B.coverLight(urls[0]); });
  };
  B.route(/^\/sets$/, async (m, nav) => {
    page("Movies", DOORS.movies.color);
    const u = B.uid(), day = Math.floor(Date.now() / 86400000);
    const mix = (id) => { let h = day; for (const c of id) h = (h * 31 + c.charCodeAt(0)) | 0; return h; };
    const sets = (await get(`/Items?userId=${u}&IncludeItemTypes=BoxSet&Recursive=true&SortBy=SortName&Fields=ChildCount,SortName`)).filter(size);
    if (!B.alive(nav)) return;
    if (!sets.length || B.me.kids) return empty("No movie sets yet", "Movie series show up here once Tower groups them into a set.");
    const started = sets.filter(isStarted).slice(0, 20), more = sets.filter((s) => !isStarted(s) && !ud(s).Played).sort((a, b) => mix(a.Id) - mix(b.Id)).slice(0, 20);
    // What the top says about a set comes from the movies in it: asked for a few sets at a time
    const lookIn = async (list) => {
      const waiting = list.filter((s) => !s.stands);
      const one = async () => {
        for (let set = waiting.shift(); set; set = waiting.shift()) {
          const movies = await get(`/Items?userId=${u}&ParentId=${set.Id}&SortBy=PremiereDate,ProductionYear,SortName&Fields=PremiereDate`).catch(() => []);
          if (movies.length) { set.says = saysOf(movies); set.stands = standing(movies); set.last = movies.map((x) => ud(x).LastPlayedDate || "").sort().pop(); }
        }
      };
      await Promise.all([one(), one(), one(), one(), one()]);
    };
    const first = lookIn(started.concat(more));
    first.then(() => lookIn(sets.slice(0, 20)));
    await B.rowsAsTheyCome(nav, [
      first.then(() => sideBySide([["Sets you've started", started.sort((a, b) => String(b.last || "").localeCompare(String(a.last || "")))], ["More sets", more]]).join("")),
      first.then(() => B.row("Every set, A to Z", sets.slice(0, 20).map(card), sets.length > 20 ? { seeAll: "#/grid/movies?type=BoxSet&sort=az&title=Movie%20sets" } : {})),
    ], { art: () => "", after: stand });
  });

  // ---------- This week ----------
  const whereYouAre = (it) => {
    const left = ud(it).UnplayedItemCount;
    if (ud(it).Played || left === 0) return "You're all caught up on this one. It shows up here as soon as it's ready to play.";
    return left && it.RecursiveItemCount && left < it.RecursiveItemCount ? `${B.topLine.episodes(left)} you haven't seen ${left === 1 ? "is" : "are"} ready to play.` : "";
  };
  // The shows that just came to an end, all of them here: the last one first
  B.justFinished = async () => {
    const [r, ids] = await Promise.all([B.call("GET", "api/home/airing").catch(() => null), B.animeIds("Series")]);
    const done = ((r && r.done) || []).filter((id) => ids.has(id)).slice(0, 60), by = {};
    if (!done.length) return [];
    (await get(`/Items?userId=${B.uid()}&Ids=${done.join(",")}&Fields=${B.ROW_FIELDS},RecursiveItemCount,ChildCount`)).forEach((it) => { by[it.Id] = it; });
    return done.map((id) => by[id]).filter((it) => it && !ud(it).Played && ud(it).Likes !== false);
  };
  B.route(/^\/week$/, async (m, nav) => {
    page("Anime", DOORS.shows.color);
    const airing = await B.airing().catch(() => []);
    if (!B.alive(nav)) return;
    const days = new Map(), DAY = 86400000, today = new Date().setHours(0, 0, 0, 0);
    airing.sort((a, b) => (a.at || Infinity) - (b.at || Infinity)).forEach((x) => {
      const name = !x.at ? "Any day now" : x.at * 1000 >= today + 7 * DAY ? "Later" : B.dayWords(x.at);
      x.item.says = { line: x.at ? B.topLine.coming(x) : "", story: whereYouAre(x.item) };
      days.set(name, (days.get(name) || []).concat(x.item));
    });
    const done = await B.justFinished().catch(() => []);
    if (!B.alive(nav)) return;
    if (!airing.length && !done.length) return empty("Nothing is airing right now", "When an anime you have gets new episodes, it shows up here on its day.");
    await B.rowsAsTheyCome(nav, sideBySide([...days]).concat(B.rowOf("Finished this season, ready to binge", done.filter((it) => !airing.some((x) => x.item.Id === it.Id)), card, ["anime", "finished"])));
  });
})();
