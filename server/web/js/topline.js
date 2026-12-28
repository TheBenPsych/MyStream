/* Glowfin web: the big thin words at the top of Home, Movies, Shows and Anime and on a title's own page (Ben 2026-12-28):
   one short sentence that helps you choose ("22 minutes left. Done by 8:04."). It is always true, and there is none when
   there is nothing useful to say. The app says the same (TopLine.kt).
   Everything sits in one closure: the web scripts share one scope, so nothing here is a top-level name. */

(() => {
  const NUMBERS = ["no", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten"];
  const number = (n) => NUMBERS[n] || String(n);
  const dayOf = (d) => { const x = new Date(d); return new Date(x.getFullYear(), x.getMonth(), x.getDate()).getTime(); };
  const daysTo = (d) => Math.round((dayOf(d) - dayOf(Date.now())) / 86400000);
  const named = (d, how) => new Date(d).toLocaleDateString("en-US", how);
  const episodes = (n) => (n === 1 ? "1 episode" : `${n} episodes`);
  // "22 minutes", "1 hour", "1 h 12 min"
  const lengthLeft = (m) => (m === 1 ? "1 minute" : m < 60 ? `${m} minutes` : m % 60 ? `${Math.floor(m / 60)} h ${m % 60} min` : m === 60 ? "1 hour" : `${m / 60} hours`);
  // The time so many minutes from now, without AM or PM: it is a few hours away at most
  const at = (minutes) => B.clock(new Date(Date.now() + minutes * 60000)).replace(/\s?[ap]\.?m\.?$/i, "");
  const partWay = (it) => ((it.UserData || {}).PlaybackPositionTicks || 0) > 0;
  const minutesLeft = (it) => (it.RunTimeTicks ? Math.floor((it.RunTimeTicks - ((it.UserData || {}).PlaybackPositionTicks || 0)) / 6e8) : 0);

  // "today", "tomorrow", "on Sunday", "on January 9"
  const day = (d) => { const n = daysTo(d); return n <= 0 ? "today" : n === 1 ? "tomorrow" : "on " + named(d, n < 7 ? { weekday: "long" } : { month: "long", day: "numeric" }); };
  // "It came today.", "It came on Sunday."
  const came = (d) => { const n = daysTo(d); return n >= 0 ? "It came today." : n === -1 ? "It came yesterday." : `It came on ${named(d, { weekday: "long" })}.`; };
  // Just released: "It came out yesterday."
  const released = (d) => {
    const n = daysTo(d);
    return n > 0 ? "" : `It came out ${n === 0 ? "today" : n === -1 ? "yesterday" : "on " + named(d, n > -7 ? { weekday: "long" } : { month: "long", day: "numeric" })}.`;
  };
  const coming = (x) => (x.episode === 1 ? `Season ${x.season} starts ${day(x.at * 1000)}.` : `The next episode comes ${day(x.at * 1000)}.`);
  const watched = (it) => {
    const d = (it.UserData || {}).LastPlayedDate;
    if (!d) return "You've seen this one.";
    const n = daysTo(d);
    return n >= 0 ? "You watched it today." : n === -1 ? "You watched it yesterday."
      : `You watched it in ${named(d, new Date(d).getFullYear() === new Date().getFullYear() ? { month: "long" } : { month: "long", year: "numeric" })}.`;
  };
  // "21 episodes. One a night is about three weeks."
  const nights = (n) => {
    const span = (many, word) => (many === 1 ? `about a ${word}` : `about ${number(many)} ${word}s`);
    if (n === 1) return "Just one episode.";
    const how = n < 7 ? `${number(n)} nights` : n <= 60 ? span(Math.round(n / 7), "week") : n <= 330 ? span(Math.round(n / 30.4), "month") : span(Math.max(1, Math.round(n / 365)), "year");
    return `${n} episodes. One a night is ${how}.`;
  };
  const show = (it) => {
    const ud = it.UserData || {}, all = it.RecursiveItemCount || 0, unseen = ud.UnplayedItemCount;
    if (ud.Played) return "You've seen all of it.";
    if (all && unseen > 0 && unseen < all) return `${episodes(unseen)} left.`;
    if (all) return nights(all);
    return unseen > 0 ? `${episodes(unseen)} you haven't seen.` : "";
  };
  const episode = (it, left, next) => {
    if ((it.UserData || {}).Played) return watched(it);
    if (it.PremiereDate && daysTo(it.PremiereDate) > 0) return `It comes ${day(it.PremiereDate)}.`;
    const first = B.isNewEp(it) ? came(it.DateCreated) : next ? "The next episode." : left ? `${lengthLeft(left)}.` : "";
    return [first, left ? `Done by ${at(left)}.` : ""].filter(Boolean).join(" ");
  };
  // What there is to say about a title by itself. next: this episode is the one to watch next, not just any one.
  const about = (it, next) => {
    const left = Math.max(0, minutesLeft(it));
    if (partWay(it) && left) return `${lengthLeft(left)} left. Done by ${at(left)}.`;
    if (it.Type === "Episode") return episode(it, left, next);
    if (it.Type === "Series") return show(it);
    if (it.Type !== "Movie") return "";
    if ((it.UserData || {}).Played) return watched(it);
    return left ? `Start now, done by ${at(left)}.` : "";
  };
  // Good for tonight late in the evening: a short movie still fits ("Short enough for tonight. You'd be done by 12:48.")
  const SHORT = 95, isLate = (hour) => hour >= 22 || hour < 4;
  const hourNow = () => new Date().getHours();
  const late = (it, hour = hourNow()) => {
    const left = minutesLeft(it);
    return isLate(hour) && it.Type === "Movie" && left > 0 && left <= SHORT && !partWay(it) ? `Short enough for tonight. You'd be done by ${at(left)}.` : "";
  };
  // Late in the evening the short movies go first; the rest keep their order
  const shortFirst = (list, hour = hourNow()) => {
    const fits = (it) => { const left = minutesLeft(it); return left > 0 && left <= SHORT; };
    return isLate(hour) ? list.filter(fits).concat(list.filter((it) => !fits(it))) : list;
  };
  // On a show's own page: how far along you are, or how much there is of a show you haven't started.
  // all: every episode of the show (its length and where you are in it), when they are known
  const showPage = (it, next, all) => {
    // (part way: also when you watch it again and have seen every episode)
    if (next && (partWay(next) || (B.isNewEp(next) && !(it.UserData || {}).Played))) return about(next, true);
    if ((it.UserData || {}).Played) return "You've seen all of it.";
    const real = (all || []).filter((e) => e.ParentIndexNumber !== 0), unseen = real.filter((e) => !(e.UserData || {}).Played);
    if (real.some((e) => B.begun(e))) {
      const season = next ? real.filter((e) => e.ParentIndexNumber === next.ParentIndexNumber) : [], left = season.filter((e) => !(e.UserData || {}).Played).length;
      if (left === 1 && season.length > 1) return "The last one of the season.";
      if (left > 1 && left <= 5) { const n = number(left); return `${n[0].toUpperCase()}${n.slice(1)} episodes left this season.`; }
      return unseen.length ? `${episodes(unseen.length)} left.` : "";
    }
    const many = real.length || it.RecursiveItemCount || 0;
    if (!many) return "";
    const hours = Math.round(real.reduce((n, e) => n + (e.RunTimeTicks || 0), 0) / 36e9);
    return hours ? `${episodes(many)}, about ${hours === 1 ? "an hour" : `${hours} hours`}.` : `${episodes(many)}.`;
  };
  B.topLine = { SHORT, about, came, coming, episodes, late, lengthLeft, nights, number, released, shortFirst, showPage };
})();
