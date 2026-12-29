/* Benflix web: Benflix's own games in the browser (the same ones as the TV and phone app).
   - Movie puzzles made from what's on Tower (js/bpuzzles.js)
   - Each game has its own page (how to play, your best, the top 3) and plays full screen
   - Best scores go into the same Jellyfin profile setting the app uses (benflix_scores), so a best here
     counts on the Leaderboards too. Party games and Ember Road need the TV and phone app. */
"use strict";
(() => {
  const C = (a, b) => [a, b];
  // The same games, names, words and colours as the app (ui/games/MovieGames.kt and GamesViewModel.kt)
  const PUZZLES = [
    { key: "TIMELINE", title: "Timeline", short: "Put each poster in the right spot by release year.", about: "Posters arrive one at a time. Slot each one into the right place on a growing line of years.", steps: ["Look at the new poster.", "Move along the line and press + where it goes.", "A miss shows where it goes. Three lives alone, two each when you take turns."], minutes: "About 3 min", board: "TIMELINE", ranked: "most placed right", colors: C("#0F766E", "#042F2E"), icon: "swap", kids: true },
    { key: "BLITZ", title: "60-second blitz", short: "True or false, as many as you can in 60 seconds.", about: "True or false lines about what's on Tower. Answer as many as you can in 60 seconds.", steps: ["Read the line.", "True or false?", "A wrong answer costs nothing."], minutes: "1 min", board: "BLITZ", ranked: "most right in a blitz", colors: C("#EAB308", "#713F12"), icon: "star", kids: false },
    { key: "GUESS", title: "Guess the movie", short: "A different clue every round. Guess it fast!", about: "Ten rounds, each a different kind: a blurry picture that sharpens, clues that get easier, a poster under flipping tiles, and a real scene from the movie. Guess fast for more points.", steps: ["Watch the clue: a picture, a poster, a scene or words.", "Pick the movie from 4, or take two away.", "Three in a row counts double."], minutes: "About 3 min", board: "GUESS_THE_MOVIE", ranked: "most points", colors: C("#0E7490", "#1E3A8A"), icon: "info", kids: true },
    { key: "HIGHER_LOWER", title: "Higher or Lower", short: "Is the next one rated higher or lower on IMDb?", about: "Two posters. Is the second one rated higher or lower on IMDb? It starts easy, then gets closer.", steps: ["Look at the first rating.", "Higher or lower?", "Three lives alone, two each when you take turns."], minutes: "About 2 min", board: "HIGHER_LOWER_STREAK", ranked: "most right", colors: C("#15803D", "#7F1D1D"), icon: "chart", kids: false },
  ];
  // Questions for everyone on one screen (js/bquiz.js)
  const QUIZZES = [
    { key: "QUIZ", title: "Quiz night", short: "Quick questions about your movies and shows. Take turns.", about: "Quick questions about the movies and shows on Tower. Everyone takes turns on this screen, and fast answers score more.", steps: ["The screen says whose turn it is.", "Pick the right answer out of four.", "Faster answers get more points."], minutes: "About 5 min", board: "QUIZ_NIGHT", ranked: "most points", colors: C("#E50914", "#450A0A") },
    { key: "CLOSEST", title: "Closest wins", short: "Guess the year, length or score. Closest wins.", about: "How long is that movie? What year did it come out? Everyone sets their own number, and the closest one wins the round.", steps: ["The screen says whose turn it is.", "Change the number with − and +, or the left and right keys.", "The closest guess gets 100 points, and 50 more if it's exactly right."], minutes: "About 8 min", colors: C("#65A30D", "#1A2E05"), kids: true },
    { key: "NAME_INTRO", title: "Name that intro", short: "Hear a show's opening song. Which show is it?", about: "You hear a few seconds of a show's opening song. Pick the show it's from. Everyone takes turns on this screen.", steps: ["Listen to the opening song.", "Pick the show out of four.", "Faster answers get more points."], minutes: "About 5 min", board: "NAME_THAT_INTRO", ranked: "most points", colors: C("#0D9488", "#042F2E"), kids: true },
  ];
  const PARTY = [
    { key: "DRAW", title: "Draw the movie", short: "Draw a secret movie on your Android phone. Others guess.", colors: C("#0284C7", "#082F49") },
  ];
  // Table games (2026-11-28): the same as the app's Table tab (ui/games/table/TableGames.kt), played in js/btable.js
  const TABLE = [
    { key: "TABLE_CHECKERS", game: "CHECKERS", title: "Checkers", group: "Board game", players: "1 or 2 players", minutes: "About 15 min", about: "Jump your way across the board. Play someone next to you, or play Glowfin.", steps: ["Move one square forward on the diagonal.", "Jumping a piece takes it, and you must jump when you can.", "Reach the far side to become a king that moves both ways."], versus: true, colors: C("#DC2626", "#450A0A") },
    { key: "TABLE_CHESS", game: "CHESS", title: "Chess", group: "Board game", players: "1 or 2 players", minutes: "About 30 min", about: "The full game, with every rule. Play someone next to you, or Glowfin at three levels.", steps: ["Pick a piece. Dots show where it can go.", "Trap the other king to win.", "Take back a move from the menu."], versus: true, colors: C("#4338CA", "#1E1B4B") },
    { key: "TABLE_FOUR_ROW", game: "FOUR_ROW", title: "Four in a Row", group: "Board game", players: "1 or 2 players", minutes: "About 5 min", about: "Drop discs into the frame. First to get four in a line wins.", steps: ["Pick a column.", "Your disc drops to the bottom.", "Four in a row in any direction wins."], versus: true, colors: C("#CA8A04", "#422006") },
    { key: "TABLE_FIVE_DICE", game: "FIVE_DICE", title: "Five Dice", group: "Dice game", players: "1 to 6 players", minutes: "About 15 min", about: "Roll five dice up to three times a turn, keep the ones you like, and fill your score sheet.", steps: ["Roll, then click a die to keep it for the next roll.", "After up to three rolls, pick a box on your sheet.", "13 turns each. The biggest total wins."], versus: true, colors: C("#9333EA", "#3B0764") },
    { key: "TABLE_CRAZY_EIGHTS", game: "CRAZY_EIGHTS", title: "Crazy Eights", group: "Card game", players: "1 to 6 players", minutes: "About 10 min", about: "Match the suit or number. Eights are wild. First with no cards wins.", steps: ["Play a card that matches the top card's suit or number.", "An 8 goes on anything, and you pick the new suit.", "Can't play? Draw one."], versus: true, colors: C("#16A34A", "#052E16") },
    { key: "TABLE_GO_FISH", game: "GO_FISH", title: "Go Fish", group: "Card game", players: "1 to 5 players", minutes: "About 10 min", about: "Ask for cards, collect sets of four, and go fish when they don't have it.", steps: ["Pick a card you hold, then who to ask.", "They hand over every card of that number, or say Go fish.", "Four of a number makes a set. Most sets wins."], versus: true, colors: C("#2563EB", "#172554") },
    { key: "TABLE_BLACKJACK", game: "BLACKJACK", title: "Blackjack", group: "Card game", players: "1 to 6 players", minutes: "About 20 min", about: "Get closer to 21 than Glowfin without going over. Pretend chips only, no money.", steps: ["Everyone starts with 100 pretend chips and bets each hand. Glowfin deals.", "Take a card, or stay with what you have. Over 21 loses.", "After 10 hands, the most chips wins."], versus: true, colors: C("#B45309", "#451A03"), grownUps: true },
    { key: "TABLE_SOLITAIRE", game: "SOLITAIRE", title: "Solitaire", group: "Card game", players: "1 player", minutes: "About 10 min", about: "The classic one-player card game. Build four piles from ace to king, one suit each.", steps: ["Move cards onto the next card down in the other colour.", "Click a card, then where it goes. Double-click sends it home.", "Only a king goes in an empty space."], versus: false, colors: C("#7C3AED", "#2E1065") },
    { key: "TABLE_ONE_MORE_ROLL", game: "ONE_MORE_ROLL", title: "One more roll", group: "Dice game", remote: true, players: "2 to 8 players", minutes: "About 15 min", about: "Keep rolling to add points, or stop and keep them. Roll a one and you lose them all.", steps: ["Roll two dice and add them up.", "Stop to keep your points, or roll for more.", "A one wipes out your turn. First to 100 wins, or 50 with five or more players."], versus: false, colors: C("#0B7F86", "#02252B") },
    { key: "TABLE_BEAR", game: "BEAR", title: "Don't wake the bear", group: "Party game", remote: true, players: "2 to 8 players", minutes: "About 5 min", about: "Take turns stealing honey. One jar wakes the bear, and nobody knows which one.", steps: ["On your turn, pick any jar.", "Safe? Then it's the next player's turn.", "Wake the bear and you lose a life. The last one in wins the honey."], versus: false, colors: C("#24407F", "#080F26") },
    { key: "TABLE_BACK_TO_TV", game: "BACK_TO_TV", title: "Back to the TV", group: "Party game", remote: true, players: "2 to 8 players", minutes: "About 10 min", about: "One person turns around. Everyone else sees the word and describes it without saying it.", steps: ["The guesser turns their back to the screen.", "Everyone else describes the word, without the three words on the screen.", "Guess as many as you can in a minute. Most words wins."], versus: false, colors: C("#5A2BB0", "#170738") },
    { key: "TABLE_ISLAND", game: "ISLAND", title: "Ten days on the island", group: "Party game", remote: true, players: "1 to 8 players, one team", minutes: "About 10 min", about: "You're all stuck on an island together. Each day, one person decides for everyone.", steps: ["See what happened today, and argue about it.", "Whoever's turn it is makes the choice.", "Keep food, water and spirits up for ten days, or finish the boat and sail home."], versus: false, colors: C("#12A4C8", "#033348") },
    { key: "TABLE_GOING_DOWN", game: "GOING_DOWN", title: "Going down", group: "Party game", solo: true, players: "1 player", minutes: "About 5 min", about: "Ride the elevator to the lobby with 22 people. Shut the doors before something else gets in.", steps: ["Let people walk into the elevator.", "Shut the doors before a monster gets there. Most look like people until the last moment.", "One monster inside ends the ride. If only its arm is in the doors, press OK as fast as you can.", "Ride down five buildings, or take the ride that never ends.", "Some people help you once they're inside, and something big waits at the bottom."], versus: false, grownUps: true, colors: C("#8A3B12", "#0E0F0D") },
  ];
  B.bgTableGames = TABLE;
  const kids = () => !!(B.me && B.me.kids);
  const find = (key) => {
    const p = PUZZLES.find((g) => g.key === key);
    if (p) return Object.assign({ kind: "puzzle", board: p.board }, p);
    const z = QUIZZES.find((g) => g.key === key);
    if (z) return Object.assign({ kind: "puzzle", quiz: true }, z);
    const y = PARTY.find((g) => g.key === key);
    if (y) return Object.assign({ kind: "party", about: y.short, steps: [], icon: "phone" }, y);
    const t = TABLE.find((g) => g.key === key);
    if (t) return Object.assign({ kind: "table", short: t.about, icon: "dice", kids: !t.grownUps }, t);
    return null;
  };

  // ---------- best scores (this browser + the profile setting the app uses) ----------
  const localKey = () => "benflix.bgbest." + (B.me ? B.me.id : "");
  const localBests = () => loadJson(localKey(), {});
  let server = null; // { mine: {key: score}, board: {key: [{name, score}]} }
  const decodeMine = (v) => {
    const out = {};
    String(v || "").split(",").forEach((p) => { const [k, s] = p.split("="); if (k && +s > 0) out[k] = +s; });
    return out;
  };
  const decodeBoard = (v) => {
    const out = {};
    String(v || "").split(";").forEach((part) => {
      const i = part.indexOf(":"); if (i < 1) return;
      const game = part.slice(0, i);
      if (game.endsWith("_ids")) return;
      out[game] = part.slice(i + 1).split("|").map((e) => { const [n, s] = e.split("="); return n && +s >= 0 ? { name: n, score: +s } : null; }).filter(Boolean);
    });
    return out;
  };
  // Another profile's scores never show on this one
  const forgetOthers = () => { if (server && server.who !== (B.me && B.me.id)) server = null; };
  const loadServer = async () => {
    forgetOthers();
    if (server) return server;
    const who = B.me && B.me.id;
    let got = { who, mine: {}, board: {} };
    try {
      const p = await B.prefs();
      const c = (p && p.CustomPrefs) || {};
      got = { who, mine: decodeMine(c.benflix_scores), board: decodeBoard(c.benflix_scoreboard) };
    } catch (e) {}
    if (who === (B.me && B.me.id)) server = got;
    return got;
  };
  B.bgBest = (board) => Math.max(localBests()[board] || 0, (server && server.mine[board]) || 0);
  /** Saves a run's score; says whether it was a new best */
  B.bgSubmit = (board, score) => {
    const before = B.bgBest(board);
    if (!(score > before)) return false;
    const l = localBests(); l[board] = score; store(localKey(), JSON.stringify(l));
    if (server) server.mine[board] = score;
    // Kids don't go on the Leaderboards (same as the app)
    if (!kids()) {
      B.savePrefs((c) => {
        const mine = decodeMine(c.benflix_scores);
        mine[board] = Math.max(mine[board] || 0, score);
        c.benflix_scores = Object.keys(mine).map((k) => `${k}=${mine[k]}`).join(",");
      }).catch((e) => console.warn("Couldn't save the score", e));
    }
    return true;
  };
  const top3 = (board) => ((server && server.board[board]) || []).slice().sort((a, b) => b.score - a.score).slice(0, 3);

  // ---------- tiles ----------
  // Each Glowfin game's own cover (web/img/games, the same pictures as the TV and phone app)
  const art = (g) => `web/img/games/${String(g.key || "surprise").toLowerCase()}.webp`;
  B.bgCover = art;
  const tile = (g, sub) => `<a class="poster bgm" href="#/bgame/${g.key}" data-bg="${g.key}" title="${esc(g.title)}"><div class="im"><img class="art" src="${art(g)}" alt=""></div><div class="cap"><span class="nm">${esc(g.title)}</span><small>${esc(sub)}</small></div></a>`;
  const badge = (board) => { const b = B.bgBest(board); return b > 0 ? `Best ${b.toLocaleString()}` : server ? "New" : "\u00a0"; };

  const describe = (g) => {
    const t = g.board ? top3(g.board) : [];
    const best = g.board ? B.bgBest(g.board) : 0;
    const kick = [g.kind === "party" ? `Party · ${g.min || 3} to 8 players` : g.kind === "table" ? `${g.group} · ${g.players}` : g.quiz ? "Party game · 1 to 8 players" : "Movie puzzle", best ? `Your best ${best.toLocaleString()}` : ""].filter(Boolean).join(" · ");
    const works = g.kind === "party" ? ["Phone"] : ["Remote", "Phone"];
    return `<div class="kick" data-shows="${g.key}">${esc(kick)}</div><div class="t">${esc(g.title)}</div><div class="ov">${esc(g.about || g.short)}</div><span class="gw-chips">${works.map((x) => `<span class="gw-chip">${x}</span>`).join("")}</span>${B.scoreLine(t)}`;
  };

  /** Glowfin's own rows for the Games tabs (js/games.js): any of "puzzles", "party", "table", "ember", as HTML.
   *  They need nothing from Tower, so they show at once; B.bgFill puts the best scores in when they arrive. */
  B.bgRows = (keys) => {
    forgetOthers();
    const puzzles = PUZZLES.filter((g) => !kids() || g.kids);
    const party = PARTY.filter((g) => !kids() || g.kids);
    const parts = {
      puzzles: () => B.row("Movie puzzles", puzzles.map((g) => tile(g, badge(g.board)))),
      party: () => B.row("Party · one remote", QUIZZES.filter((g) => !kids() || g.kids).map((g) => tile(g, "1 to 8 players")).concat(TABLE.filter((g) => g.group === "Party game" && !(g.grownUps && kids())).map((g) => tile(g, g.players)))) + B.row("Party · needs phones", party.map((g) => tile(g, "Needs the TV and phones"))),
      table: () => B.row("Board and dice games", TABLE.filter((g) => g.group !== "Card game" && g.group !== "Party game").map((g) => tile(g, g.players))) + B.row("Card games", TABLE.filter((g) => g.group === "Card game" && !(g.grownUps && kids())).map((g) => tile(g, g.players))),
      ember: () => `<div class="wrap"><a class="bg-ember" href="#/bgame/EMBER"><small>Only on Glowfin</small><b>Ember Road</b><span>Carry a dragon egg across a wild land, one chapter at a time. It plays on the TV, with your phone.</span><img src="${art({ key: "ember" })}" alt=""></a></div>`,
    };
    return (keys || Object.keys(parts)).map((k) => (parts[k] ? parts[k]() : "")).join("");
  };
  /** The best scores, once the profile's settings are here: only the words change, so no row moves */
  B.bgFill = async (box, infoBox) => {
    await loadServer();
    box.querySelectorAll("[data-bg]").forEach((c) => {
      const g = find(c.dataset.bg), words = g && g.board && c.querySelector(".cap small");
      if (words) words.textContent = badge(g.board);
    });
    const shown = infoBox && infoBox.querySelector("[data-shows]"), g = shown && find(shown.dataset.shows);
    if (g) infoBox.innerHTML = describe(g);
  };
  /** The top area follows the Glowfin game you point at (For you) */
  B.bgWire = (box, infoBox, later) => {
    if (!infoBox) return;
    const point = (e) => { const c = e.target.closest("[data-bg]"); if (!c) return; const g = find(c.dataset.bg); if (g) infoBox.innerHTML = describe(g); };
    box.addEventListener("mouseover", point);
    box.addEventListener("focusin", point);
    if (!later) B.bgFirst(box, infoBox);
  };
  B.bgFirst = (box, infoBox) => { const f = box.querySelector("[data-bg]"), g = f && find(f.dataset.bg); if (g && infoBox) infoBox.innerHTML = describe(g); };
  /** The Scores tab, all time: one line for each game with its best three and yours (Light Trails, Ben 2026-12-23) */
  B.bgScores = async () => {
    await loadServer();
    const games = [...PUZZLES.concat(QUIZZES.filter((g) => g.board)).filter((g) => !kids() || g.kids).map((g) => [g.board, g.title, g.key])];
    const line = ([board, title, key]) => {
      const top = ((server && server.board[board]) || []).slice().sort((a, b) => b.score - a.score).slice(0, 3);
      const mine = B.bgBest(board);
      const best = top.length ? top.map((e, i) => `${i ? "" : "<b>"}${esc(e.name)} ${e.score.toLocaleString()}${i ? "" : "</b>"}`).join(" · ") : "No scores yet. Be the first!";
      return `<a class="gsline" href="#/bgame/${key}"><img src="${art({ key })}" alt="" loading="lazy"><span class="grow"><b>${esc(title)}</b><small>${best}</small></span><span class="you">${mine ? `You ${mine.toLocaleString()}` : top.length ? "Not played yet" : ""}</span></a>`;
    };
    return `<div class="gsboard"><div class="gslines">${games.map(line).join("")}</div>${B.lightArt("party", "sideart")}</div>`;
  };

  // ---------- a game's page ----------
  B.route(/^\/bgame\/([A-Z_0-9]+)/, async (m, nav) => {
    const key = m[1];
    if (key === "EMBER") {
      B.titlePage({
        title: "Ember Road", color: DOORS.games.color, rows: true, kicker: "Glowfin adventure", cover: { url: art({ key: "EMBER" }), ratio: 2 / 3 },
        info: ["Adventure", "1 player", "One chapter at a time"],
        status: "Plays on the TV · your Android phone is the controller",
        buttons: [{ label: "Play on the TV", icon: "tv", off: "Ember Road plays on the TV with one remote, and in the Android app. Open Games there to play it." }],
        aboutStory: "Carry a dragon egg across a wild land. Walk the road, make choices and keep the fire going.",
        story: "Glowfin's own adventure game: walk the road, make choices and keep the fire going. It plays on the TV, with your phone in your hand.",
      });
      return;
    }
    const g = find(key);
    if (!g || (kids() && !g.kids)) return B.go("#/games");
    await loadServer();
    if (!B.alive(nav)) return;
    const best = g.board ? B.bgBest(g.board) : 0;
    const t = g.board ? top3(g.board) : [];
    const party = g.kind === "party";
    const table = g.kind === "table";
    // Glowfin game page (2026-11-18): the cover blurred behind the top, title on the left, the cover on the right,
    // then rows: How to play, Leaderboard, More Glowfin games, About this game
    const kindName = table && g.group !== "Party game" ? "Glowfin table game" : table || party || g.quiz ? "Glowfin party game" : "Glowfin movie puzzle";
    const steps = (g.steps || []).filter(Boolean);
    const howHtml = steps.length || (g.kind === "puzzle" && !kids())
      ? `<h3 class="tp-h">How to play</h3><div class="bg-how">${steps.map((st, i) => `<div class="bg-step"><b>${i + 1}</b><span>${esc(st)}</span></div>`).join("")}${g.kind === "puzzle" && !kids() ? `<div class="bg-step bg-anime"><span class="dim">Anime in the questions</span><button class="chip" id="bgAnime"></button></div>` : ""}</div>`
      : "";
    const boardHtml = g.board
      ? `<h3 class="tp-h">Leaderboard · all time</h3><div class="bg-board">${t.length ? t.map((sc, i) => `<div><span><b class="m${i + 1}">${i + 1}</b>${esc(sc.name)}</span><b>${sc.score.toLocaleString()}</b></div>`).join("") : `<div><span class="dim">No scores yet. Be the first!</span></div>`}<div class="you"><span>Your best</span><b>${best ? best.toLocaleString() : "None yet"}</b></div><small class="dim">Ranked by ${esc(g.ranked || "most points")}</small></div>`
      : "";
    const sameKind = g.quiz || (table && g.group === "Party game") ? QUIZZES.map((x) => find(x.key)).concat(TABLE.filter((x) => x.group === "Party game" && !(x.grownUps && kids())).map((x) => find(x.key))) : table ? TABLE.filter((x) => !(x.grownUps && kids()) && (x.group === "Party game") === (g.group === "Party game")).map((x) => find(x.key)) : party ? PARTY.map((x) => find(x.key)) : PUZZLES.map((x) => find(x.key));
    const more = sameKind.filter((x) => x && x.key !== g.key && (!kids() || x.kids));
    const moreName = table && g.group !== "Party game" ? "More table games" : table || party || g.quiz ? "More party games" : "More movie puzzles";
    const tp = B.titlePage({
      open: "How to play",
      title: g.title,
      color: DOORS.games.color,
      rows: true,
      kicker: kindName,
      cover: { url: art(g), ratio: 2 / 3 },
      info: [table ? g.group : party || g.quiz ? "Party" : "Movie puzzle", party ? `Needs phones · ${g.min || 3} to 8 players` : table ? g.players : "1 to 8 players", g.minutes || "", best ? `Your best ${best.toLocaleString()}` : ""],
      story: g.about || g.short,
      status: party ? "Plays on the TV · everyone answers on their Android phone" : (B.touchScreen() ? "" : "Works with: Mouse · Keyboard · Touch") + (g.quiz || (table && (g.versus || g.remote)) ? (B.touchScreen() ? "" : " · ") + (g.quiz || g.remote ? "Everyone takes turns on this screen" : "Play Glowfin or a friend") : ""),
      buttons: [
        party
          ? { label: "Host on the TV", icon: "tv", off: "Party games run on the TV, and everyone answers on their own Android phone. Start it from Games on the TV." }
          : { label: best ? "Play again" : "Play", icon: "play", href: `#/playb/${g.key}`, note: B.touchScreen() ? "" : table ? "Click to pick, or use the arrow keys and Enter. Esc opens the menu." : "Click an answer, or use the arrow keys and Enter. Number keys pick a choice too." },
        g.board ? { label: "Leaderboard", icon: "chart", onClick: () => tp.open("tpBoard") } : null,
      ].filter(Boolean),
      tabs: [
        { name: "How to play", id: "tpHow", html: howHtml, skip: !howHtml },
        { name: "Leaderboard · all time", id: "tpBoard", html: boardHtml, skip: !boardHtml },
        { name: moreName, id: "tpLike", html: more.length ? `<h3 class="tp-h">${moreName}</h3><div class="bg-more">${more.map((x) => tile(x, x.kind === "arcade" ? "Arcade" : x.kind === "party" ? "Party" : x.kind === "table" ? x.group : "Movie puzzle")).join("")}</div>` : "", skip: !more.length },
      ],
      aboutStory: g.about || g.short,
    });
    const a = $("#bgAnime");
    if (a) {
      const draw = () => { a.textContent = ({ MIXED: "Mixed in", ONLY: "Anime only", NONE: "No anime" })[B.bgAnime()]; };
      a.onclick = () => { B.bgSetAnime({ MIXED: "ONLY", ONLY: "NONE", NONE: "MIXED" }[B.bgAnime()]); draw(); };
      draw();
    }
  });
  // The anime switch on the movie puzzles (kept per profile in this browser)
  B.bgAnime = () => (B.webSettings().bgAnime || "MIXED");
  B.bgSetAnime = (v) => B.setWebSetting("bgAnime", v);

  // ---------- playing (full screen) ----------
  B.route(/^\/playb\/([A-Za-z_0-9]+)/, async (m, nav) => {
    if (B.music) B.music.stop();
    if (B.kept) B.dropKept();
    let key = m[1];
    const g = find(key);
    if (!g || g.kind === "party") return B.go("#/games");
    await loadServer();
    if (!B.alive(nav)) return;
    B.page().innerHTML = `<div class="bgplay" style="--g1:${g.colors[0]};--g2:${g.colors[1]}"><div class="bgbar"><button class="btn small" id="bgQuit">${I("left")} ${esc(g.title)}</button><span class="bgscore" id="bgScore"></span></div><div class="bgstage" id="bgStage"></div></div>`;
    const stage = $("#bgStage");
    const quit = () => B.go(`#/bgame/${g.key}`);
    $("#bgQuit").onclick = quit;
    const ctx = {
      game: g, stage, nav, kids: kids(),
      alive: () => B.alive(nav),
      // Table games keep their Menu button at the end of the top bar, so the board gets the room
      setMenu: (open) => {
        const s = $("#bgScore");
        if (!s) return;
        if (!s.firstChild) s.innerHTML = `<button class="btn small" id="bgMenu">Menu</button>`;
        s.firstChild.onclick = open;
      },
      best: () => B.bgBest(g.board),
      submit: (score) => B.bgSubmit(g.board, score),
      quit,
      again: () => B.render(),
    };
    try {
      if (g.kind === "table") await B.bgTable(ctx);
      else B.bgPuzzle(ctx);
    } catch (e) {
      console.warn(e);
      stage.innerHTML = `<div class="bg-msg"><h2>That game didn't start</h2><p class="dim">${esc(B.say(e))}</p><button class="btn white" id="bgBack">Back</button></div>`;
      $("#bgBack").onclick = quit;
    }
  });

  /**
   * The end-of-run card every game shows (Ben's pick: the better end screen): the score big, a NEW BEST
   * label, the posters of the titles you got right with what each earned (opts.run), and "The one that got
   * you" (opts.answer) with Open and My List. opts.local = { best, newBest } for scores kept off the board.
   */
  B.bgOver = (ctx, title, body, score, opts) => {
    const o = opts || {};
    const newBest = o.local ? o.local.newBest : ctx.submit(score);
    const best = o.local ? o.local.best : ctx.best();
    const box = document.createElement("div");
    box.className = "bg-over";
    const run = (o.run || []).slice(-8);
    const a = o.answer;
    box.innerHTML = `<div class="bg-card${run.length ? " wide" : ""}"><div class="bg-end-l">${newBest ? `<div class="bg-newbest">NEW BEST!</div>` : ""}<div class="bg-big">${score.toLocaleString()}</div><h2>${esc(newBest ? `New best: ${score.toLocaleString()}!` : title)}</h2><p>${esc(body).replace(/\n/g, "<br>")}</p><p class="dim">Your best: ${best.toLocaleString()}</p><div class="acts"><button class="btn white" id="bgAgain">${I("restart")} Play again</button>${o.other ? `<button class="btn" id="bgOther">${esc(o.other[0])}</button>` : ""}${o.players ? `<button class="btn" id="bgPlayers">Change players</button>` : ""}<button class="btn" id="bgDone">Done</button></div>${a ? `<div class="bg-gotyou">${a.poster ? `<img src="${a.poster}" alt="">` : ""}<div><small>The one that got you</small><b>${esc(a.name)}${a.year ? ` (${a.year})` : ""}</b><span><button class="btn small" id="bgOpen">Open ${a.series ? "show" : "movie"}</button><button class="btn small" id="bgList">${I("plus")} My List</button></span></div></div>` : ""}</div>${run.length ? `<div class="bg-end-r"><small>Your run</small><div class="bg-runs">${run.map((x) => `<span>${x.t.poster ? `<img src="${x.t.poster}" alt="${esc(x.t.name)}">` : `<i>${esc(x.t.name)}</i>`}<em>${esc(x.badge)}</em></span>`).join("")}</div></div>` : ""}</div>`;
    ctx.stage.appendChild(box);
    $("#bgAgain", box).onclick = o.again || ctx.again;
    $("#bgDone", box).onclick = ctx.quit;
    if (o.other) $("#bgOther", box).onclick = () => { box.remove(); o.other[1](); };
    if (o.players) $("#bgPlayers", box).onclick = o.players;
    if (a) {
      $("#bgOpen", box).onclick = () => B.go(`#/${a.series ? "show" : "movie"}/${a.id}`);
      $("#bgList", box).onclick = async (e) => {
        const b = e.currentTarget;
        try { await B.jf("POST", `/UserFavoriteItems/${a.id}?userId=${B.uid()}`); b.innerHTML = `${I("check")} On My List`; b.disabled = true; } catch (err) { console.warn(err); }
      };
    }
    setTimeout(() => { const b = $("#bgAgain", box); if (b) b.focus(); }, 300);
    return newBest;
  };

  // Game sounds (the same little sounds as the app)
  const SFX = {};
  B.bgSound = (name) => {
    if (B.webSettings().bgMute) return;
    try {
      const a = SFX[name] || (SFX[name] = new Audio(`web/sounds/game_${name}.wav`));
      const c = a.cloneNode(); c.volume = 0.5; c.play().catch(() => {});
    } catch (e) {}
  };
})();
