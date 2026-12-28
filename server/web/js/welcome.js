/* The welcome (Ben 2026-12-27): three short pages the first time someone new opens Glowfin. Pick your picture, pick a few
   you love, words on the screen, and you're all set. Every page has Skip, it comes once for each person wherever they
   sign in first, and Kids and anyone who has used Glowfin before never see it.
   Everything sits in one closure: the web scripts share one scope, so nothing here is a top-level name. */
"use strict";
(() => {
  // Kept with the person's settings, where the app (FirstRunGate.kt) reads it too: "open" once it started, then "done"
  const KEY = "glowfin.welcome";
  const WAIT = 4000; // the longest Home waits to hear whether somebody is new
  const welcomed = () => `benflix.welcomed.${B.uid()}`;

  const isNew = async () => {
    const custom = ((await B.prefs()) || {}).CustomPrefs || {};
    if (custom[KEY]) return custom[KEY] === "open";
    // A picture or anything watched means they aren't new
    if (custom["benflix.avatar"] || (await B.get(`/Users/${B.uid()}`)).PrimaryImageTag) return false;
    const seen = (filter) => B.get(`/Items?userId=${B.uid()}&Recursive=true&IncludeItemTypes=Movie,Episode&Filters=${filter}&Limit=1&EnableTotalRecordCount=false`);
    const [played, begun] = await Promise.all([seen("IsPlayed"), seen("IsResumable")]);
    return !(played.Items || []).length && !(begun.Items || []).length;
  };
  B.welcomeFirst = async () => {
    if (!B.me || B.me.kids || load(welcomed())) return false;
    try {
      const fresh = await Promise.race([isNew(), new Promise((done) => setTimeout(() => done(null), WAIT))]);
      if (fresh === false) store(welcomed(), "1");
      return !!fresh;
    } catch (e) { return false; }
  };

  // Well-known titles that are here. Without Tower's list, some of the best rated, or on a small server any.
  const titles = async () => {
    const fields = "&EnableImageTypes=Primary&EnableTotalRecordCount=false";
    const ids = ((await B.call("GET", "api/requests/foryou/start").catch(() => null)) || {}).titles || [];
    if (ids.length >= 6) {
      const got = (await B.get(`/Items?userId=${B.uid()}&Ids=${ids.join(",")}${fields}`)).Items || [];
      return ids.map((id) => got.find((x) => x.Id === id)).filter(Boolean);
    }
    const some = async (score) => (await B.get(`/Items?userId=${B.uid()}&Recursive=true&IncludeItemTypes=Movie,Series&ImageTypes=Primary${score}&SortBy=Random&Limit=18${fields}`)).Items || [];
    const best = await some("&MinCommunityRating=7");
    return best.length >= 6 ? best : some("");
  };
  const cover = (it) => `api/web/jf/Items/${it.Id}/Images/Primary?tag=${enc((it.ImageTags || {}).Primary || "")}&fillHeight=420&quality=88&api_key=${enc(B.me.token)}`;

  B.route(/^\/welcome$/, async (m, nav) => {
    if (B.me.kids) return B.go("#/home", { replace: true });
    const { shell, paint, looks, looksOf } = B.quiet;
    const rgb = (key) => [1, 3, 5].map((i) => parseInt(B.picBack(key).slice(i, i + 2), 16));
    let look = await looksOf(B.me), pic = "", at = 0;
    const love = new Set();
    const list = titles().catch(() => []);
    B.savePrefs((c) => { c[KEY] = "open"; }).catch(() => {});
    const frame = (cls, words, side, step) => shell(`welcome ${cls}`, `<main><section class="wside">${words}</section><section class="wmain">${side}</section></main>`, look, step);
    const buttons = '<div class="qbtns"><button type="button" class="qbtn main" id="next">Next</button><button type="button" class="qbtn" id="skip">Skip</button></div>';
    // Next saves what was picked, Skip leaves it as it is. Saving never keeps anyone waiting.
    const wire = (save) => {
      $("#skip").onclick = () => open(at + 1);
      $("#next").onclick = () => { save().catch((err) => B.toast(B.say(err))); open(at + 1); };
    };

    const picturePage = () => {
      const chosen = () => (pic ? B.drawnPic(pic) : B.picHtml(B.me, "", 340));
      const el = frame("wpic", `<h1>Pick your picture</h1><div class="wbig" id="big">${chosen()}</div>${buttons}`,
        `<div class="wgrid">${B.PIC_GROUPS.flatMap((g) => g.pics).map(([, key, title]) => `<button type="button" data-pick="${key}" aria-label="${esc(title)}" aria-pressed="${key === pic}">${B.drawnPic(key, true)}</button>`).join("")}</div>`, "1 of 3");
      $(".wgrid", el).onclick = (e) => {
        const b = e.target.closest("[data-pick]"); if (!b) return;
        pic = b.dataset.pick;
        look = looks(rgb(pic));
        paint(el, look);
        $("#big").innerHTML = chosen();
        $$("[data-pick]", el).forEach((x) => x.setAttribute("aria-pressed", x === b));
      };
      wire(async () => { if (pic) await B.savePicture(pic); });
    };

    const lovePage = async () => {
      const el = frame("wlove", `<h1>Pick a few you love</h1><p class="ql">Home starts with more like these, and so does Requests.</p>${buttons}`, B.spinner(), "2 of 3");
      wire(async () => {
        if (!love.size) return;
        await B.loveAll([...love]);
        B.call("POST", "api/requests/foryou/fresh", {}).catch(() => {});
      });
      const here = await list;
      if (!B.alive(nav) || !el.isConnected) return;
      if (!here.length) return open(at + 1);
      $(".wmain", el).innerHTML = `<div class="wcovers">${here.map((it) => `<button type="button" data-love="${it.Id}" aria-label="${esc(it.Name)}" aria-pressed="${love.has(it.Id)}"><img src="${cover(it)}" alt="" draggable="false"></button>`).join("")}</div>`;
      $(".wcovers", el).onclick = (e) => {
        const b = e.target.closest("[data-love]"); if (!b) return;
        if (!love.delete(b.dataset.love)) love.add(b.dataset.love);
        b.setAttribute("aria-pressed", love.has(b.dataset.love));
      };
    };

    const wordsPage = () => {
      const kinds = [["Smart", "Only when needed", "Other languages and signs"], ["Always", "Always", "Every movie and show"], ["None", "Never", "You can still turn them on"]];
      const el = frame("wwords", `<h1>Words on the screen?</h1><div class="wkinds">${kinds.map(([v, name, line]) => `<button type="button" data-mode="${v}"><b>${name}</b><span>${line}</span></button>`).join("")}</div><div class="qbtns"><button type="button" class="qbtn" id="skip">Skip</button></div>`,
        '<div class="wscene"><img src="web/img/light/words.webp" alt=""><p>Is anyone still keeping the light?</p></div><p class="ql">This is how it looks. Change it any time in Settings.</p>', "3 of 3");
      const show = (mode) => { $(".wscene", el).classList.toggle("off", mode === "None"); };
      const box = $(".wkinds", el);
      ["focusin", "mouseover"].forEach((on) => box.addEventListener(on, (e) => { const b = e.target.closest("[data-mode]"); if (b) show(b.dataset.mode); }));
      box.onclick = (e) => {
        const b = e.target.closest("[data-mode]"); if (!b) return;
        const mode = b.dataset.mode;
        (async () => {
          const next = Object.assign({}, (await B.get(`/Users/${B.uid()}`)).Configuration, { SubtitleMode: mode });
          await B.jf("POST", `/Users/Configuration?userId=${B.uid()}`, next).catch(() => B.jf("POST", `/Users/${B.uid()}/Configuration`, next));
        })().catch((err) => B.toast(B.say(err)));
        open(at + 1);
      };
      $("#skip").onclick = () => open(at + 1);
    };

    const donePage = async () => {
      const face = pic ? `<span class="pic drawn">${B.drawnPic(pic)}</span>` : B.picHtml(B.me, "", 240);
      const el = shell("welcome wdone", `<main><div class="whead">${face}<div><h1>You're all set, ${esc(B.me.name)}</h1><p class="ql" id="ql"></p></div></div><div class="wrow" aria-hidden="true"></div><div class="qbtns"><button type="button" class="qbtn main" id="home">Open Home</button></div></main>`, look);
      store(welcomed(), "1");
      B.savePrefs((c) => { c[KEY] = "done"; }).catch(() => {});
      $("#home").onclick = () => { B.doorsGrow = true; B.go("#/home", { replace: true }); };
      $("#home").focus();
      // Like the ones they picked, taking turns; without any, the well-known ones
      const picked = [...love].slice(0, 4);
      const alike = await Promise.all(picked.map((id) => B.get(`/Items/${id}/Similar?userId=${B.uid()}&Limit=8`).then((r) => r.Items || []).catch(() => [])));
      const mixed = [0, 1, 2, 3, 4, 5, 6, 7].flatMap((i) => alike.map((a) => a[i]).filter(Boolean)).concat(await list);
      const seen = new Set(love), row = mixed.filter((it) => !seen.has(it.Id) && seen.add(it.Id)).slice(0, 7);
      if (!el.isConnected || !row.length) return;
      $("#ql").textContent = "These are waiting on your Home.";
      $(".wrow", el).innerHTML = row.map((it) => `<img src="${cover(it)}" alt="" draggable="false">`).join("");
    };

    const pages = [picturePage, lovePage, wordsPage, donePage];
    const open = (n) => { at = n; pages[at](); scrollTo(0, 0); const b = $("#next") || $(".wkinds button"); if (b && !B.touchScreen()) b.focus(); };
    open(0);
  });
})();
