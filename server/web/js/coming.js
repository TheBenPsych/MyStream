/* Glowfin web: Requests > Coming soon (Ben 2026-12-26). Two rows, because "coming out" means two things: what can be had
   at home this week, by day, and what is only in theaters. US days only. The same page as the TV and phone app
   (ComingSoon.kt); Tower picks the dozen for each person and changes most of it every day (server/benflix_coming.py). */
"use strict";

{
  const HOME = "Ready at home this week", THEATERS = "In theaters";
  const at = (day) => new Date(day + "T12:00:00");
  const daysTo = (day) => Math.round((at(day) - new Date(new Date().toDateString() + " 12:00")) / 864e5);
  // "Today", "Tomorrow" or "Tuesday" (the row is about the next seven days)
  const dayName = (day) => { const n = daysTo(day); return n <= 0 ? "Today" : n === 1 ? "Tomorrow" : at(day).toLocaleDateString("en-US", { weekday: "long" }); };
  const bigWords = (t) => {
    if (!t.homeDay) return "In theaters now, no home date yet";
    if (daysTo(t.homeDay) > 6) return "In theaters now, home on " + at(t.homeDay).toLocaleDateString("en-US", { month: "long", day: "numeric" });
    const d = dayName(t.homeDay), say = /^To/.test(d) ? d.toLowerCase() : "on " + d;
    return t.season ? `Season ${+t.season} starts ${say}` : `Ready at home ${say}`;
  };
  const homeWords = (t) => (t.homeDay ? "Home " + at(t.homeDay).toLocaleDateString("en-US", { month: "short", day: "numeric" }) : "No date yet");

  B.comingTab = async (nav) => {
    const touch = B.touchScreen(), rows = $("#rows"), all = B.q("all");
    const gone = new Set();
    let d = null, failed = false, described = false;
    const describe = (x) => (x && x._cm
      ? `<div class="dt-name"><div class="t why">${esc(bigWords(x))}</div></div><div class="youname">${esc(x.title || x.name || "")}</div>
        <div class="meta">${[x.mediaType === "tv" ? "Show" : "Movie", (x.releaseDate || x.firstAirDate || "").slice(0, 4), (B.ageKept(x.mediaType + ":" + x.id) || {}).a, x.reason, !x.reason && x.homeDay && daysTo(x.homeDay) < 7 && B.rqStatus(x).k === "nyet" && "Ask now and we'll get it that day"].filter(Boolean).map((f) => `<span>${esc(String(f))}</span>`).join("")}</div><div class="ov">${esc(x.overview || "")}</div>`
      : "");
    const art = (x) => (x ? B.tmdbImg(x.backdropPath, "w1280") || B.tmdbImg(x.posterPath, "w500") : "");
    // The words on a cover: the season that starts, or when it comes home
    const card = (t, home) => {
      t._cm = true;
      const words = t.season ? `Season ${+t.season}` : home ? "" : homeWords(t);
      return B.askCard(t).replace(/<\/div>\s*<div class="cap">/, `${words ? `<span class="cmword">${esc(words)}</span>` : ""}</div><div class="cap">`);
    };
    const shown = (list) => (list || []).filter((t) => !gone.has(t.mediaType + ":" + t.id) && !B.isExplicit(t));
    const draw = () => {
      if (!B.alive(nav)) return;
      const top = $("#doorTop"), home = shown(d && d.home), theaters = shown(d && d.theaters);
      if (!d || !(home.length + theaters.length)) {
        if (top) top.hidden = true;
        const say = d ? ["Nothing new this week", "Come back in a day or two."]
          : failed ? ["What's coming isn't ready yet", "Tower is still working on it. It shows up here by itself."] : ["Looking up what's coming", "The first time takes a minute or two."];
        rows.innerHTML = `<div class="wrap note"><b>${say[0]}</b> ${say[1]}</div>${d ? "" : B.spinner("rows")}`;
        return;
      }
      if (top) top.hidden = false;
      if (all === "home" || all === "theaters") {
        rows.innerHTML = `<section class="rowx"><h3><a class="chip" href="#/requests?tab=coming">${B.I("left")} Back</a>${all === "home" ? HOME : THEATERS}</h3><div class="grid rqwall">${shown(d[all + "All"]).map((t) => card(t, false)).join("")}</div></section>`;
      } else {
        const byDay = home.map((t, i) => {
          const first = !i || home[i - 1].homeDay !== t.homeDay, last = i === home.length - 1 || home[i + 1].homeDay !== t.homeDay;
          return `<div class="cmday${last ? " last" : ""}"><span>${first ? dayName(t.homeDay) : ""}</span>${card(t, true)}</div>`;
        });
        const more = (key, some) => (shown(d[key + "All"]).length > some.length ? `#/requests?tab=coming&all=${key}` : "");
        rows.innerHTML = B.row(HOME, byDay, { more: more("home", home) })
          + B.row(THEATERS, theaters.map((t) => card(t, false)), { note: "Not ready at home yet", more: more("theaters", theaters) });
      }
      const first = rows.querySelector("[data-id]");
      if (!described && first && !touch) { described = true; B.wireDescribe(B.items[first.dataset.id], { describe, art }); }
    };
    // "Not for me": gone at once, and it stays away from For you too
    B.forYouNo = (key) => {
      const x = B.items["s" + key.replace(":", "")] || {}, title = x.title || x.name || "";
      gone.add(key);
      B.call("POST", "api/requests/foryou/no", { key, title }).catch(() => {});
      draw();
      B.toast(`${title || "That one"} won't come back.`);
    };
    B.onLeave(() => { B.forYouNo = null; });
    draw();
    // Keeps asking until Tower has looked everything up
    while (B.alive(nav) && !d) {
      const now = await B.call("GET", "api/requests/coming").catch(() => null), good = now && Array.isArray(now.home);
      if (good && !now.building) d = now;
      else if (failed !== !good) failed = !good;
      draw();
      if (!d) await new Promise((ok) => setTimeout(ok, good ? 5000 : 20000));
    }
  };
}
