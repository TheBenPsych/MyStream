/* Glowfin web: the Kids profile's rows (Ben 2026-12-26): Watch it again, Top cartoons, Top for kids, Movie sets, Learn
   something and one row for each age. They all come from one list of what Kids may see, so nothing above PG or without
   a rating gets in (Tower takes those out). The app sorts titles the same way (ui/door/KidsRows.kt): change both
   together (TestKidsRows compares them).
   Everything sits in one closure: the web scripts share one scope. */
(() => {
  // ---------- which row a title belongs in ----------
  const NAMES = {
    kidscartoons: "Top cartoons", kidstop: "Top for kids", kidssets: "Movie sets", kidslearn: "Learn something",
    kidslittle: "For little ones", kidsseven: "Ages 7 and up", kidsbigger: "For bigger kids",
  };
  const SHOWN_RATINGS = { kidslittle: ["TV-Y", "TV-G", "G"], kidsseven: ["TV-Y7"], kidsbigger: ["PG", "TV-PG"] };
  const RATINGS = {
    kidslittle: ["G", "TV-Y", "TV-G", "U", "UC", "ALL", "0", "FSK-0"],
    kidsseven: ["TV-Y7", "TV-Y7-FV", "6", "7", "FSK-6"],
    kidsbigger: ["PG", "TV-PG", "APPROVED"],
  };
  const CARTOON_GENRES = ["animation", "cartoon", "cartoons"];
  const KIDS_GENRES = ["family", "children", "children's", "kids", "kids & family"];
  const KIDS_ONLY_RATINGS = ["TV-Y", "TV-Y7", "TV-Y7-FV"];
  const LEARN_GENRES = ["educational", "education"];
  const LEARN_TAGS = ["edutainment", "learning", "nature documentary", "wildlife documentary", "science documentary"];
  const NATURE_TAGS = ["nature", "wildlife", "animal", "animals", "science", "space", "astronomy", "ocean", "dinosaur", "dinosaurs"];
  // Well-known shows made for learning; many say nothing about it in their genres or tags
  const LEARN_SHOWS = [
    "ada twist", "alphablocks", "art attack", "ask the storybots", "beakmans world", "between the lions", "bill nye",
    "blippi", "blue planet", "blues clues", "brainchild", "carmen sandiego", "colourblocks", "cosmos",
    "curious george", "cyberchase", "daniel tigers neighborhood", "design squad", "dinosaur train", "doc mcstuffins",
    "dora the explorer", "electric company", "elinor wonders why", "emilys wonder lab", "fetch with ruff ruffman",
    "frozen planet", "go diego go", "hero elementary", "horrible histories", "how its made", "kratts creatures",
    "leapfrog", "libertys kids", "little einsteins", "magic school bus", "martha speaks",
    "mister rogers neighborhood", "molly of denali", "ms rachel", "mythbusters", "numberblocks", "numberjacks",
    "octonauts", "odd squad", "our planet", "peg and cat", "peg cat", "planet earth", "prehistoric planet",
    "reading rainbow", "schoolhouse rock", "sesame street", "sid the science kid", "storybots", "super why",
    "team umizoomi", "waffles and mochi", "where in the world is carmen sandiego",
    "where on earth is carmen sandiego", "wild kratts", "wonderblocks", "word party", "word world", "wordgirl",
    "wordworld", "work it out wombats", "xavier riddle", "zoboomafoo",
  ];
  const has = (list, wanted) => (list || []).some((x) => wanted.includes(String(x).trim().toLowerCase()));
  const ratingOf = (it) => String((it.CustomRating || "").trim() || it.OfficialRating || "").toUpperCase();
  const isCartoon = (it) => has(it.Genres, CARTOON_GENRES);
  const isForKids = (it) => has(it.Genres, KIDS_GENRES) || KIDS_ONLY_RATINGS.includes(ratingOf(it));
  const plainName = (name) => String(name || "").toLowerCase().replace(/&/g, " and ").replace(/['\u2019]/g, "").replace(/[^a-z0-9]+/g, " ").trim().replace(/^the /, "");
  const isLearning = (it) => {
    if (has(it.Genres, LEARN_GENRES) || has(it.Tags, LEARN_TAGS) || (it.Tags || []).some((t) => /educational/i.test(t))) return true;
    if (has(it.Genres, ["documentary"]) && (RATINGS.kidslittle.includes(ratingOf(it)) || has(it.Tags, NATURE_TAGS))) return true;
    if (it.Type !== "Series") return false;
    const name = plainName(it.Name);
    return LEARN_SHOWS.some((x) => name === x || name.startsWith(x + " "));
  };
  const today = () => Math.floor((Date.now() - new Date().getTimezoneOffset() * 60000) / 86400000);
  // A new mix each day that stays the same all day
  const mixed = (list) => { const day = today(); return list.map((x) => [B.mixOf(x.Id, day), x]).sort((a, b) => a[0] - b[0]).map((x) => x[1]); };
  // What's trending now, then the best rated
  const topFirst = (list, trending) => {
    const place = (x) => { const i = trending.indexOf(x.Id); return i < 0 ? 1e9 : i; };
    return list.slice().sort((a, b) => place(a) - place(b) || (b.CommunityRating || 0) - (a.CommunityRating || 0));
  };
  // The ids of one row's titles, in its order. Anime stays out of all but the age rows.
  const pick = (key, titles, trending, anime) => {
    const rest = titles.filter((x) => !anime.has(x.Id));
    const found = key === "kidscartoons" ? topFirst(rest.filter(isCartoon), trending)
      : key === "kidstop" ? topFirst(rest.filter((x) => !isCartoon(x) && isForKids(x)), trending)
        : key === "kidslearn" ? mixed(rest.filter(isLearning))
          : mixed(titles.filter((x) => (RATINGS[key] || []).includes(ratingOf(x))));
    return found.map((x) => x.Id);
  };

  // ---------- what Tower has ----------
  const list = (path) => B.get(path + "&EnableTotalRecordCount=false").then((r) => r.Items || []);
  const titlesOf = () => B.cached("kids-titles-" + B.uid(), 600000, () => list(`/Items?userId=${B.uid()}&IncludeItemTypes=Movie,Series&Recursive=true&ImageTypes=Primary&EnableImages=false&Fields=CustomRating,Genres,Tags,ProviderIds&Limit=5000`));
  // The movie sets Kids has at least two movies of
  const setsOf = async (titles) => {
    const count = {};
    titles.forEach((x) => { const id = (x.ProviderIds || {}).TmdbCollection; if (id) count[id] = (count[id] || 0) + 1; });
    if (!Object.values(count).some((n) => n >= 2)) return [];
    const sets = await list(`/Items?userId=${B.uid()}&IncludeItemTypes=BoxSet&Recursive=true&ImageTypes=Primary&EnableImages=false&EnableUserData=false&Fields=CustomRating,ProviderIds&Limit=5000`);
    return mixed(sets.filter((x) => { const p = x.ProviderIds || {}; return count[p.Tmdb || p.TmdbCollection] >= 2; })).map((x) => x.Id);
  };
  const byIds = async (ids) => {
    const by = {}, parts = [];
    for (let i = 0; i < ids.length; i += 60) parts.push(ids.slice(i, i + 60));
    (await Promise.all(parts.map((p) => list(`/Items?userId=${B.uid()}&Ids=${p.join(",")}&Fields=${B.ROW_FIELDS}`)))).flat().forEach((x) => { by[x.Id] = x; B.items[x.Id] = x; });
    return by;
  };
  const animeOf = () => Promise.all([B.animeIds("Movie"), B.animeIds("Series")]).then(([m, s]) => new Set([...m, ...s])).catch(() => new Set());
  // place: home, movies or shows
  const picked = async (place, keys) => {
    const [all, anime, trending] = await Promise.all([titlesOf(), animeOf(), keys.some((k) => k === "kidscartoons" || k === "kidstop") ? B.trendingIds().catch(() => []) : []]);
    const type = place === "movies" ? "Movie" : place === "shows" ? "Series" : "";
    const titles = all.filter((x) => (x.UserData || {}).Likes !== false && (!type || (x.Type === type && !anime.has(x.Id))));
    const out = {};
    for (const k of keys) out[k] = k === "kidssets" ? await setsOf(titles).catch(() => []) : pick(k, titles, trending, anime);
    return out;
  };
  const again = async (place, limit) => {
    const anime = place === "home" ? new Set() : await animeOf();
    const types = place === "movies" ? "Movie" : place === "shows" ? "Series" : "Movie,Series";
    return B.keep((await list(`/Items?userId=${B.uid()}&IncludeItemTypes=${types}&Recursive=true&Filters=IsPlayed&SortBy=DatePlayed&SortOrder=Descending&ImageTypes=Primary&Limit=${limit}&Fields=${B.ROW_FIELDS}`))
      .filter((x) => { const u = x.UserData || {}; return !anime.has(x.Id) && u.Likes !== false && !u.PlaybackPositionTicks; }));
  };

  // Every Kids row of a page as html, in page order. A row with too few titles isn't one.
  B.kidsRows = async (place) => {
    const keys = Object.keys(NAMES).filter((k) => k !== "kidssets" || place !== "shows");
    const [seen, ids] = await Promise.all([again(place, 30).catch(() => []), picked(place, keys)]);
    const rows = keys.filter((k) => ids[k].length >= 3);
    const by = await byIds([...new Set(rows.flatMap((k) => ids[k].slice(0, 30)))]);
    return B.rowOf("Watch it again", seen, (it) => B.posterCard(it), [place, "again"])
      + rows.map((k) => B.rowOf(NAMES[k], ids[k].slice(0, 30).map((id) => by[id]).filter(Boolean), (it) => B.posterCard(it), [place, k], { ratings: SHOWN_RATINGS[k] })).join("");
  };
  // See all: null when the row isn't one of these
  B.kidsRowAll = async (place, key) => {
    if (key === "again") return again(place, 500);
    if (!NAMES[key]) return null;
    const ids = (await picked(place, [key]))[key], by = await byIds(ids);
    return ids.map((id) => by[id]).filter(Boolean);
  };
})();
