/* Glowfin web: Requests > Your asks and Manage (Ben 2026-12-26). The same two pages as the TV and phone app (YourAsks.kt,
   ManagePage.kt): Your asks is one row on one line of light, closest to ready first; Manage is who waits for a yes, as cards
   with Yes and No on them, then what is stuck, then the rest. */
"use strict";

// Every ask of every kind, for both pages. was = there is a list on screen already, so an empty answer is a problem.
const loadAllAsks = async (mine, was) => {
  const admin = B.me.admin;
  const me = await B.seerrMe();
  const [sr, mus, bks, auto] = await Promise.all([
    me && me.active ? seerr(`/request?take=100&skip=0&sort=added${mine ? `&requestedBy=${me.jellyseerrUserId}` : ""}`).catch(() => null) : null,
    B.call("GET", "api/music/status").catch(() => null),
    B.call("GET", "api/books/requests").catch(() => null),
    mine ? null : B.call("GET", "api/asks/auto").catch(() => null),
  ]);
  const [named] = await Promise.all([B.seerrNamed(sr), B.loadReasons()]);
  const out = [];
  named.forEach((r) => {
    const md = r.media || {}, at = Date.parse(r.createdAt || "") || 0, files = (md.downloadStatus || []).map((x) => Date.parse(x.estimatedCompletionTime || "")).filter(Boolean);
    const seasons = (r.seasons || []).map((x) => x.seasonNumber);
    const l = r.status === 1 ? "needs" : r.status === 3 ? "no" : md.status === 5 ? "ready" : r.status === 4 || (md.status !== 4 && stuckDays(r) >= MG_STUCK_DAYS) ? "stuck" : "way";
    out.push({
      key: "seerr:" + r.id, src: "seerr", id: r.id, lane: l, at, title: md.title || md.name || "Name not found",
      who: (r.requestedBy && (r.requestedBy.displayName || r.requestedBy.jellyfinUsername)) || "Someone",
      kind: md.anime ? "Anime" : r.type === "movie" ? "Movies" : "Shows",
      what: r.type === "movie" ? "Movie" : seasons.length === 1 ? "Season " + seasons[0] : seasons.length ? seasons.length + " seasons" : "Show",
      cover: md.poster ? tmdbImg(md.poster, "w185") : "", type: r.type, tmdb: md.tmdbId,
      wide: md.backdrop ? tmdbImg(md.backdrop, "w300") : "", story: md.overview || "",
      where: B.askWhere(r), art: md.backdrop ? tmdbImg(md.backdrop, "w1280") : "", news: B.askNews(r), stamp: r.createdAt, since: r.updatedAt || r.createdAt, seasons, out: (md.out || {}).notOut ? md.out : null,
      left: md.status !== 5 && files.length ? Math.round((Math.max(...files) - Date.now()) / 60000) : null, poster: md.poster ? tmdbImg(md.poster) : "", year: md.year || "",
      why: l === "no" && B.reasons["seerr:" + r.id] ? B.reasons["seerr:" + r.id] : "",
    });
  });
  ((mus && mus.requests) || []).filter((r) => !mine || !admin || !r.who || r.who === B.me.name).forEach((r) => {
    const p = B.musicPill(r);
    const l = r.waiting ? "needs" : p.k === "ready" ? "ready" : p.k === "cant" || (r.days || 0) >= MG_STUCK_DAYS ? "stuck" : "way";
    out.push({ key: "music:" + r.id, src: "music", id: r.id, lane: l, at: 0, title: r.title, who: r.who || "Ben", kind: "Music", what: [r.kind, r.artist].filter(Boolean).join(" · "),
      cover: r.cover, square: true, where: B.askWhereOf(p, r.waiting), why: r.why || "", retry: !!r.can_retry, news: (r.days || 0) <= NEWS_DAYS });
  });
  if (bks) {
    const seen = new Set();
    const add = (r, waiting) => {
      if (!r || seen.has(r.id)) return;
      seen.add(r.id);
      const p = B.bookPill(r) || { k: "asked", w: "Asked" };
      const l = waiting ? "needs" : r.state === "no" ? "no" : p.k === "ready" ? "ready" : p.k === "cant" ? "stuck" : "way";
      out.push({ key: "book:" + r.id, src: "book", id: r.id, lane: l, at: 0, title: r.name, who: r.who || "Ben", kind: "Books", what: ["Book", r.author].filter(Boolean).join(" · "),
        cover: r.cover, where: l === "no" ? { p: 0, w: admin ? "You said no" : "Ben said no", m: "stuck" } : B.askWhereOf(p, waiting), book: r.state === "ready" && r.title ? r.title : "", news: true });
    };
    const own = new Set((bks.mine || []).map((r) => r.id));
    (bks.waiting || []).filter((r) => !mine || !admin || own.has(r.id)).forEach((r) => add(r, true));
    [].concat(bks.mine || [], mine ? [] : bks.others || []).forEach((r) => add(r, false));
  }
  // Auto-yes: Tower's own log of what it said yes to. Each line shows where that request is now when it's still in
  // Seerr's list, and the same request in the other boxes gets a small Auto-yes mark.
  ((auto && auto.items) || []).forEach((a) => {
    if (!a || !a.id || !a.at) return;
    const base = out.find((r) => r.key === "seerr:" + a.id);
    const at = a.at * 1000, seasons = a.seasons || [];
    if (base) base.auto = at;
    out.push(Object.assign({}, base || {}, {
      key: "auto:" + a.id, src: "seerr", id: a.id, lane: "auto", autoAt: at, base: base ? base.lane : "",
      title: (base && base.title) || a.title || "Name not found",
      who: (base && base.who) || a.who || "Someone",
      kind: base ? base.kind : a.anime ? "Anime" : a.type === "movie" ? "Movies" : "Shows",
      what: base ? base.what : a.type === "movie" ? "Movie" : seasons.length === 1 ? "Season " + seasons[0] : seasons.length ? seasons.length + " seasons" : "Show",
      cover: (base && base.cover) || (a.poster ? tmdbImg(a.poster, "w185") : ""), type: a.type, tmdb: a.tmdb,
      where: base ? base.where : null, why: "",
    }));
  });
  if ((!me || (me.active && !sr)) && (was || !out.length)) throw new Error("Requests didn't answer.");
  return out;
};

// ---------- Your asks ----------
const ASK_GROUPS = [["here", "Here now"], ["coming", "Coming"], ["looking", "Looking"], ["waiting", "Waiting for a yes"], ["no", "Said no"], ["before", "Arrived before"]];
const askGroup = (r) => {
  const w = r.where || {};
  if (w.p === 4) return r.news ? "here" : "before";
  if (w.m === "wait" || (w.p === 0 && w.m !== "stuck")) return "waiting";
  if (w.p === 0) return "no";
  return w.m !== "stuck" && w.p >= 2 ? "coming" : "looking";
};
const askShortDay = (stamp) => {
  const d = new Date(stamp || "");
  if (isNaN(d)) return "";
  const day = Math.round((new Date(new Date().toDateString()) - new Date(d.toDateString())) / 864e5);
  return day <= 0 ? "today" : day === 1 ? "yesterday" : d.toLocaleDateString("en-US", day < 7 ? { weekday: "long" } : { month: "short", day: "numeric" });
};
const askLeft = (m) => (m == null || m >= 2880 ? "" : m < 2 ? "Almost here" : m < 60 ? `${m} min left` : m < 120 ? "1 hour left" : `${Math.floor(m / 60)} hours left`);
// The big words at the top, and the few under the cover
const askSentence = (r) => {
  const t = r.title, w = r.where, g = askGroup(r), ben = B.me.admin, verb = r.src === "music" ? "play" : r.src === "book" ? "read" : "watch";
  if (w.p === 4) return `${t} is here. You can ${verb} it now.`;
  if (g === "no") return ben ? `You said no to ${t}.` : `Ben said no to ${t}.`;
  if (g === "waiting") return ben ? `${t} is waiting for your yes.` : `${t} is waiting for Ben's yes.`;
  if (r.left != null && r.left < 60) return r.left < 2 ? `${t} is almost here.` : `${t} is almost here. About ${r.left} minutes left.`;
  if (r.left != null && r.left < 2880) return `${t} is on its way. About ${r.left < 120 ? "an hour" : Math.floor(r.left / 60) + " hours"} left.`;
  if (g === "coming") return /%/.test(w.w) ? `${t} is on its way. ${w.w.replace(" here", "")} of it is here.` : w.p === 3 ? `Some of ${t} is here already.` : `Found a copy of ${t}. It's on its way.`;
  if (r.out) return r.out.on ? `${t} isn't out yet. It comes out ${r.out.on.toLocaleDateString("en-US", { month: "short", day: "numeric" })}.` : `${t} isn't out yet.`;
  const days = /(\d+) days/.exec(w.w);
  return days ? `Still no good copy of ${t} after ${days[1]} days.` : w.m === "stuck" ? `No good copy of ${t} yet.` : `Looking for a good copy of ${t}.`;
};
const askCaption = (r) => {
  const g = askGroup(r);
  if (g === "here" || g === "before") return r.src === "music" ? "Play it" : r.src === "book" ? "Read it" : "Watch it";
  if (g === "coming") return askLeft(r.left) || (/%/.test(r.where.w) ? r.where.w : "On its way");
  if (g === "waiting") return `Asked ${askShortDay(r.stamp)}`.trim();
  if (g === "no") return "No";
  return r.out ? "Not out yet" : r.where.m === "stuck" ? "No copy yet" : r.since ? `Since ${askShortDay(r.since)}` : "Looking";
};
const askFacts = (r) => {
  const s = r.seasons || [], kind = r.src === "seerr" ? r.kind.replace(/s$/, "") : r.what;
  return [kind, s.length === 1 ? `season ${s[0]}` : s.length === 2 ? `seasons ${s[0]} and ${s[1]}` : s.length ? `${s.length} seasons` : "", r.stamp ? `you asked ${dayAsked(r.stamp)}` : ""].filter(Boolean).map((x, i) => (i ? x : x.replace(/^./, (c) => c.toUpperCase())));
};
// (an ask with nothing to open is still a button: the top says how it is doing)
const askOpen = (r) => (r.src === "seerr" && r.tmdb ? `button data-ask="${esc(r.type)}:${esc(r.tmdb)}"` : r.book ? `a href="#/book/${enc(r.book)}"` : "button");
B.yourAsksTab = async (nav) => {
  const rows = $("#rows"), touch = B.touchScreen();
  let all = [], was = "", described = false;
  const story = (r) => (askGroup(r) === "no" ? (r.why ? `Why: ${r.why}` : "") : r.why || r.story || "");
  const describe = (r) => `<div class="dt-name"><div class="t why">${esc(askSentence(r))}</div></div><div class="youname">${esc(r.title)}</div><div class="meta">${askFacts(r).map((f) => `<span>${esc(f)}</span>`).join("")}</div><div class="ov">${esc(story(r))}</div>`;
  const draw = () => {
    const at = new Map(ASK_GROUPS.map(([k]) => [k, []]));
    all.forEach((r) => at.get(askGroup(r)).push(r));
    at.get("coming").sort((a, b) => (a.left == null ? 1e6 : a.left) - (b.left == null ? 1e6 : b.left));
    ["no", "before"].forEach((k) => at.get(k).splice(12));
    const top = $("#doorTop");
    if (top) top.hidden = !all.length;
    if (!all.length) { rows.innerHTML = B.emptyPage("plus", "Nothing asked for yet", "Find something on For you or Browse and ask for it. You can follow it here.", '<a class="btn white" href="#/requests?tab=foryou">Go to For you</a>'); return; }
    const card = (r) => {
      const id = "mine:" + r.key, open = askOpen(r), cover = r.poster || r.cover;
      B.items[id] = r;
      return `<${open} class="mask ${r.square ? "sq" : ""}" data-id="${esc(id)}" title="${esc(r.title)}"><span class="im"${cover ? ` style="background-image:url('${esc(cover)}')"` : ""}>${cover ? "" : esc(r.title)}</span>${touch
        ? `<span class="say"><b class="${r.where.m === "stuck" ? "stuck" : ""}">${esc(askSentence(r))}</b><small>${esc(askFacts(r).join(" · "))}</small>${r.where.m === "stuck" && story(r) && (askGroup(r) === "no" || r.why) ? `<small>${esc(story(r))}</small>` : ""}</span>`
        : `<small class="${r.where.m === "stuck" ? "stuck" : ""}">${esc(askCaption(r))}</small>`}</${open.split(" ")[0]}>`;
    };
    const html = `<section class="myasks" aria-label="Your asks">${ASK_GROUPS.filter(([k]) => at.get(k).length).map(([k, name]) => `<div class="mygroup g-${k}"><h3>${name}</h3><i aria-hidden="true"></i><div>${at.get(k).map(card).join("")}</div></div>`).join("")}</section>`;
    if (html === was) return;
    was = html;
    const x = $(".myasks", rows) ? $(".myasks", rows).scrollLeft : 0, on = document.activeElement && document.activeElement.dataset ? document.activeElement.dataset.id : "";
    rows.innerHTML = html;
    $(".myasks", rows).scrollLeft = x;
    const back = on && [...rows.querySelectorAll("[data-id]")].find((el) => el.dataset.id === on);
    if (back) back.focus({ preventScroll: true });
    if (!described && !touch) { described = true; B.wireDescribe(B.items[rows.querySelector("[data-id]").dataset.id], { describe, art: (r) => (r ? r.art || r.poster || r.cover : "") }); }
  };
  all = await loadAllAsks(true, false);
  if (!B.alive(nav)) return;
  draw();
  B.every(20000, () => { loadAllAsks(true, all.length > 0).then((now) => { if (B.alive(nav)) { all = now; draw(); } }).catch(() => {}); });
};

// ---------- Manage ----------
const MG_GROUPS = [["stuck", "Stuck", "These need a different copy"], ["way", "On its way", "Tower is getting these"], ["ready", "Ready", "These arrived"], ["no", "Said no", "You turned these down"], ["auto", "Tower said yes for you", "For the people you trust"]];
const MG_FIRST = 5;
const mgWord = (n) => ["no", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten"][n] || String(n);
B.hiddenTitles = async () => {
  const d = await B.call("GET", "api/requests/foryou/no").catch((e) => ({ err: B.say(e) }));
  const p = B.side(`<h3>Hidden titles</h3><p class="dim">${d.err ? esc(d.err) : (d.items || []).length ? "What you hid, for you or for everyone. Bring one back and it shows in Requests again." : "Nothing is hidden. What you hide in Requests shows up here."}</p>
    <div class="list">${(d.items || []).map((x) => `<div class="item"><div class="grow"><div class="t">${esc(x.title || "Name not found")}</div><div class="s">${x.all ? "Hidden for everyone" : "Hidden for you"}</div></div><div class="acts"><button class="btn small" data-back="${esc(x.key)}" ${x.all ? "data-all" : ""}>Bring it back</button></div></div>`).join("")}</div>`);
  p.addEventListener("click", (e) => {
    const b = e.target.closest("[data-back]");
    if (b) B.busy(b, async () => { await B.call("POST", "api/requests/foryou/no", Object.assign({ key: b.dataset.back, undo: true }, b.dataset.all != null ? { all: true } : {})); b.closest(".item").remove(); return "It's back."; });
  });
};
B.manageTab = async (nav) => {
  const rows = $("#rows"), holds = {}, whole = new Set();
  let who = "", kind = "", all = [];
  const shown = () => all.filter((r) => (!who || r.who === who) && (!kind || r.kind === kind));
  const needs = () => shown().filter((r) => r.lane === "needs");
  const saveReason = (key, reason) => (reason ? B.call("POST", "api/asks/reason", { key, reason }).then(() => { B.reasons[key] = reason; }).catch(() => {}) : null);
  const facts = (r) => {
    const age = r.tmdb && B.ageKept(r.type + ":" + r.tmdb), many = r.src !== "seerr" || (r.seasons || []).length;
    return [r.kind.replace(/s$/, ""), many ? r.what.replace(/^Book · /, "") : r.year, age && age.a].filter(Boolean).join(" · ");
  };
  const openBtn = (r) => (r.src === "seerr" && r.tmdb ? `<button class="btn" data-ask="${esc(r.type)}:${esc(r.tmdb)}">Details</button>` : r.book ? `<a class="btn" href="#/book/${enc(r.book)}">Open</a>` : "");
  const waitCard = (r) => `<article class="mgcard" data-key="${esc(r.key)}"><span class="im ${r.wide ? "" : "fit"}"${r.wide || r.cover ? ` style="background-image:url('${esc((r.wide || "").replace("/w300/", "/w780/") || r.cover)}')"` : ""}></span>
    <div class="mgwho">${B.picHtml({ name: r.who }, "rqface")}<span>${esc(r.who)} ${esc(mgAgo(r.at) || "asked")}</span></div><b>${esc(r.title)}</b><small>${esc(facts(r))}</small>
    <div class="btns"><button class="btn" data-mg="yes">Yes</button><button class="btn" data-mg="no">No</button>${openBtn(r)}</div></article>`;
  const under = (r) => {
    if (r.autoAt) return `${r.who} · Tower said yes ${mgDay(r.autoAt).replace(/^[TY]/, (c) => c.toLowerCase())} ${mgTime(r.autoAt)}`;
    if (r.lane === "stuck") return `${r.who} · ${r.why || holds[r.key] || r.where.w.replace(/^./, (c) => c.toLowerCase())}`;
    const asked = `${r.who} ${mgAgo(r.at) || "· " + r.what}`;
    return [asked, r.lane === "way" ? askLeft(r.left) || r.where.w : r.lane === "no" ? r.why : ""].filter(Boolean).join(" · ");
  };
  const canAgain = (r) => r.lane === "stuck" && (r.src !== "music" || r.retry);
  const line = (r) => `<div class="mgrow ${r.lane}" data-key="${esc(r.key)}" role="button" tabindex="0"><span class="pic ${r.wide ? "" : r.square ? "sq" : "tall"}"${r.wide || r.cover ? ` style="background-image:url('${esc(r.wide || r.cover)}')"` : ""}></span><span class="say"><b>${esc(r.title)}</b><small>${esc(under(r))}</small></span>${canAgain(r) ? '<button class="btn small" data-mg="again">Try another copy</button>' : r.lane === "way" ? B.askTrack(r.where) : ""}</div>`;
  const draw = () => {
    const wait = needs(), people = new Set(wait.map((r) => r.who)).size, list = shown();
    const say = people > 1 ? `${mgWord(people).replace(/^./, (c) => c.toUpperCase())} people are waiting for you` : people ? `${wait[0].who} is waiting for you` : who || kind ? "Nobody here is waiting for you" : "Nobody is waiting for you";
    const on = document.activeElement && document.activeElement.closest(".mgrow, .mgcard"), key = on && on.dataset.key, at = on ? $$(".mgcard, .mgrow", rows).indexOf(on) : -1;
    const x = $(".mgcards", rows) ? $(".mgcards", rows).scrollLeft : 0;
    rows.innerHTML = `<div class="mg"><header><h2>${esc(say)}</h2>${wait.length > 1 ? `<button class="btn" data-mg="everyyes">Yes to all ${mgWord(wait.length)}</button>` : ""}<button class="btn" data-choices>${esc([who, kind].filter(Boolean).join(" · ") || "Choices")}</button></header>
      ${wait.length ? `<div class="mgcards">${wait.map(waitCard).join("")}</div>` : ""}
      ${MG_GROUPS.map(([k, name, note]) => {
        const g = list.filter((r) => r.lane === k);
        if (k === "auto") g.sort((a, b) => b.autoAt - a.autoAt);
        const some = whole.has(k) ? g : g.slice(0, MG_FIRST);
        return g.length ? `<section><h3>${name}<small>${note}</small></h3>${some.map(line).join("")}${g.length > some.length ? `<button class="btn small" data-whole="${k}">Show all ${g.length}</button>` : ""}</section>` : "";
      }).join("")}</div>`;
    if ($(".mgcards", rows)) $(".mgcards", rows).scrollLeft = x;
    // (an ask you answered leaves its place: you land on the one that took it)
    if (at >= 0) {
      const now = $$(".mgcard, .mgrow", rows), el = now.find((e) => e.dataset.key === key) || now[Math.min(at, now.length - 1)], to = el && (el.matches(".mgcard") ? $(".btn", el) : el);
      if (to) to.focus({ preventScroll: true });
    }
    // Stuck ones say why (Radarr / Sonarr, at home only)
    list.filter((r) => r.lane === "stuck" && r.src === "seerr" && r.tmdb && !(r.key in holds)).slice(0, 12).forEach((r) => {
      holds[r.key] = "";
      B.call("GET", `api/admin/holdup?kind=${r.type}&tmdb=${r.tmdb}`).then((h) => {
        if (!h || !h.line || !B.alive(nav)) return;
        holds[r.key] = h.line;
        const el = $$(".mgrow", rows).find((e) => e.dataset.key === r.key);
        if (el) $("small", el).textContent = under(r);
      }).catch(() => {});
    });
  };
  const reload = async () => { const now = await loadAllAsks(false, all.length > 0); if (!B.alive(nav)) return; all = now; if (!$(".modal")) draw(); };

  // ---- what can be done with one
  const answer = async (r, yes) => {
    if (r.src === "seerr") await (yes ? B.jf("POST", `/JellyfinEnhanced/arr/requests/${r.id}/approve`) : B.sayNo(r.id));
    else if (r.src === "music") await B.call("POST", `api/music/request/${r.id}/${yes ? "approve" : "decline"}`);
    else await B.call("POST", "api/books/answer", { id: r.id, yes });
  };
  const again = async (r) => {
    if (r.src === "music") return B.call("POST", `api/music/request/${r.id}/retry`).then(() => "Looking again.");
    if (r.src === "book") return B.call("POST", `api/books/retry/${r.id}`).then(() => "Looking again.");
    const a = await B.call("POST", `api/admin/holdup/search?kind=${r.type}&tmdb=${r.tmdb}`);
    return (a && a.message) || "Looking again.";
  };
  const stop = async (r) => {
    const seerrRow = r.src === "seerr";
    const a = await mgAsk({ title: `Stop ${r.title}?`, text: seerrRow ? `Tower stops looking and ${r.who} sees it as a no. Pick a reason for ${r.who}, or leave it empty.` : "Tower stops looking for it and it leaves the list.",
      reasons: seerrRow, del: seerrRow ? "Also delete what already arrived" : "", yes: "Stop it", back: "Keep looking" });
    if (!a) return null;
    if (r.src === "music") return B.call("POST", `api/music/request/${r.id}/remove`).then(() => "Stopped.");
    if (r.src === "book") return B.call("DELETE", `api/books/request/${r.id}`).then(() => "Stopped.");
    const done = await B.call("POST", "api/asks/stop", { id: r.id, delete: a.del });
    await saveReason(r.key.replace("auto:", "seerr:"), a.reason);
    return (done && done.message) || "Stopped.";
  };
  const act = (b, r, what) => B.busy(b, async () => {
    let msg = "";
    if (what === "yes") { await answer(r, true); msg = "Said yes. Tower starts looking now."; }
    if (what === "no") { await answer(r, false); if (r.src === "seerr") await B.whyNo(r.key); msg = "Said no."; }
    if (what === "again") msg = await again(r);
    if (what === "stop") { msg = await stop(r); if (!msg) return ""; }
    if (what === "undo") {
      const a = await B.call("POST", "api/asks/undo", { id: r.id }).catch(() => null);
      if (!a) await B.jf("POST", `/JellyfinEnhanced/arr/requests/${r.id}/approve`);
      msg = (a && a.message) || "Back to a yes. Tower starts looking now.";
    }
    await reload();
    return msg;
  });
  // A line opens a panel with what can be done with it
  const openLine = (r) => {
    const going = r.lane === "way" || r.lane === "stuck" || r.base === "way" || r.base === "stuck";
    const said = r.auto && !r.autoAt ? `Tower said yes by itself ${mgDay(r.auto).toLowerCase()} ${mgTime(r.auto)}. ` : "";
    const p = B.side(`<h3>${esc(r.title)}</h3><p class="dim">${esc(under(r))}</p><p>${esc(said + (r.lane === "no" && r.why ? `You said: ${r.why}` : r.story || ""))}</p>${r.where ? B.askPlaces(r.where) : ""}
      <div class="acts" style="justify-content:flex-start;margin-top:18px">${canAgain(r) ? '<button class="btn white" data-mg="again">Try another copy</button>' : ""}${openBtn(r)}${r.lane === "no" && r.src === "seerr" ? '<button class="btn" data-mg="undo">Change to yes</button>' : ""}${going ? '<button class="btn" data-mg="stop">Stop looking for it</button>' : ""}</div>`);
    p.addEventListener("click", (e) => {
      const b = e.target.closest("[data-mg]");
      if (!b) return;
      B.closeAll();
      act(null, r, b.dataset.mg);
    });
  };
  const choices = () => {
    const people = Array.from(new Set(all.map((r) => r.who))).sort((a, b) => a.localeCompare(b)), kinds = MG_KINDS.filter((k) => all.some((r) => r.kind === k));
    const chips = (what, now, first, names) => `<div class="acts" style="justify-content:flex-start">${[""].concat(names).map((n) => `<button class="chip ${n === now ? "on" : ""}" data-${what}="${esc(n)}">${esc(n || first)}</button>`).join("")}</div>`;
    const p = B.side(`<h3>Choices</h3><p class="dim">Whose asks</p>${chips("who", who, "Everyone", people)}<p class="dim">What kind</p>${chips("kind", kind, "All kinds", kinds)}
      <div class="acts" style="justify-content:flex-start;margin-top:22px"><button class="btn" data-autoyes>Who gets a yes by itself</button><button class="btn" data-hidden>Hidden titles</button></div>`);
    p.addEventListener("click", (e) => {
      const w = e.target.closest("[data-who]"), k = e.target.closest("[data-kind]");
      if (e.target.closest("[data-autoyes]")) return B.autoYes();
      if (e.target.closest("[data-hidden]")) return B.hiddenTitles();
      if (!w && !k) return;
      if (w) who = w.dataset.who;
      if (k) kind = k.dataset.kind;
      B.closeAll();
      draw();
    });
  };
  rows.onkeydown = (e) => { if ((e.key === "Enter" || e.key === " ") && e.target.matches(".mgrow")) { e.preventDefault(); e.target.click(); } };
  rows.onclick = (e) => {
    if (e.target.closest("[data-choices]")) return choices();
    const more = e.target.closest("[data-whole]");
    if (more) { whole.add(more.dataset.whole); return draw(); }
    const b = e.target.closest("[data-mg]"), at = e.target.closest("[data-key]"), r = at && all.find((x) => x.key === at.dataset.key);
    if (b && b.dataset.mg === "everyyes") {
      const todo = needs();
      return mgAsk({ title: `Yes to all ${mgWord(todo.length)}?`, text: "Tower starts looking for them right away.", yes: `Yes to all ${mgWord(todo.length)}`, back: "Not now" }).then((a) => a && B.busy(b, async () => {
        let ok = 0;
        for (const x of todo) { try { await answer(x, true); ok++; } catch (err) { /* the count below says so */ } }
        await reload();
        return ok === todo.length ? `Said yes to ${ok}. Tower starts looking now.` : `${ok} of ${todo.length} done. Try the rest again.`;
      }));
    }
    if (b && r) return act(b, r, b.dataset.mg);
    if (r && at.matches(".mgrow") && !e.target.closest("a, button")) openLine(r);
  };
  await reload();
  B.every(20000, () => { reload().catch(() => {}); });
};
