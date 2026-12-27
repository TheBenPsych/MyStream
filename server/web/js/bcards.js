/* Glowfin web: the Table card games (the same rules as the app's ui/games/table/CrazyEights.kt,
   GoFish.kt and Blackjack.kt, and the same look as CardTables.kt). Everyone plays on this screen: with more than one
   person a hand stays hidden until its player asks for it, and Glowfin plays the seats nobody took.
   Mouse, touch or keyboard (arrows + Enter; Esc for the menu). */
"use strict";
(() => {
  // ======================================================= cards
  const SUITS = ["♣", "♦", "♥", "♠"], SUIT_NAMES = ["clubs", "diamonds", "hearts", "spades"];
  const rankName = (r) => ({ 1: "A", 11: "J", 12: "Q", 13: "K" })[r] || String(r);
  const high = (c) => (c.r === 1 ? 14 : c.r);
  const label = (c) => rankName(c.r) + SUITS[c.s];
  const spoken = (c) => `${{ 1: "ace", 11: "jack", 12: "queen", 13: "king" }[c.r] || c.r} of ${SUIT_NAMES[c.s]}`;
  const cardsLine = (n) => (n === 1 ? "1 card" : `${n} cards`);
  const shuffle = (a) => { for (let i = a.length - 1; i > 0; i--) { const j = Math.floor(Math.random() * (i + 1)); [a[i], a[j]] = [a[j], a[i]]; } return a; };
  const deck = () => shuffle([0, 1, 2, 3].flatMap((s) => Array.from({ length: 13 }, (_, i) => ({ r: i + 1, s }))));
  const SUIT_ORDER = [0, 1, 3, 2];
  const sortHand = (h) => h.sort((a, b) => SUIT_ORDER[a.s] - SUIT_ORDER[b.s] || high(a) - high(b));
  const range = (n) => Array.from({ length: n }, (_, i) => i);
  const maxBy = (a, f) => a.reduce((best, x) => (best === undefined || f(x) > f(best) ? x : best), undefined);
  const sum = (a, f) => a.reduce((t, x) => t + (f ? f(x) : x), 0);
  const btn = (id, text, cards) => ({ id, label: text, cards: cards || 0 });

  // ======================================================= Crazy Eights
  class CrazyEights {
    constructor(names) {
      this.names = names; this.seats = names.length; this.hands = range(this.seats).map(() => []);
      this.deck = deck(); this.pile = []; this.drew = false; this.choosing = false; this.winner = -1;
      const each = this.seats === 2 ? 7 : 5;
      for (let k = 0; k < each; k++) for (const h of this.hands) h.push(this.deck.pop());
      this.hands.forEach(sortHand);
      let first = -1; for (let i = this.deck.length - 1; i >= 0; i--) if (this.deck[i].r !== 8) { first = i; break; }
      this.pile.push(this.deck.splice(first, 1)[0]);
      this.suit = this.top.s; this.turnSeat = Math.floor(Math.random() * this.seats);
      this.message = `${this.names[this.turnSeat]} goes first.`;
    }
    get top() { return this.pile[this.pile.length - 1]; }
    hand(s) { return this.hands[s]; }
    fits(c) { return c.r === 8 || c.s === this.suit || c.r === this.top.r; }
    refill() {
      if (this.deck.length) return true;
      if (this.pile.length <= 1) return false;
      const keep = this.pile.pop(); this.deck = shuffle(this.pile); this.pile = [keep]; return true;
    }
    turn(s) {
      if (this.winner >= 0 || s !== this.turnSeat) return null;
      if (this.choosing) return { prompt: "Pick the new suit", playable: [], buttons: range(4).map((k) => btn(`suit${k}`, `${SUIT_NAMES[k][0].toUpperCase()}${SUIT_NAMES[k].slice(1)}`)) };
      const h = this.hands[s], ok = range(h.length).filter((i) => this.fits(h[i]));
      const canDraw = !this.drew && (this.deck.length > 0 || this.pile.length > 1);
      return {
        prompt: !ok.length ? (canDraw ? "Nothing fits. Draw a card." : "Nothing fits. Let the next player go.") : "The bright cards can be played",
        playable: ok,
        buttons: [btn("play", "Play", 1), ...(canDraw ? [btn("draw", "Draw a card")] : [btn("pass", "Next player")])],
      };
    }
    press(s, b, picked) {
      const t = this.turn(s); if (!t || !t.buttons.some((x) => x.id === b)) return false;
      if (b === "play") {
        if (picked.length !== 1 || !t.playable.includes(picked[0])) return false;
        const c = this.hands[s].splice(picked[0], 1)[0];
        this.pile.push(c); this.suit = c.s; this.message = `${this.names[s]} played the ${spoken(c)}.`;
        if (!this.hands[s].length) { this.winner = s; this.message = `${this.names[s]} is out of cards!`; return true; }
        if (c.r === 8) { this.choosing = true; return true; }
        this.next();
      } else if (b === "draw") {
        if (!this.refill()) return false;
        this.hands[s].push(this.deck.pop()); sortHand(this.hands[s]); this.drew = true; this.message = `${this.names[s]} drew a card.`;
      } else if (b === "pass") { this.message = `${this.names[s]} couldn't play.`; this.next(); }
      else { this.suit = +b.slice(4); this.choosing = false; this.message = `${this.names[s]} changed the suit to ${SUIT_NAMES[this.suit]}.`; this.next(); }
      return true;
    }
    next() { this.drew = false; this.turnSeat = (this.turnSeat + 1) % this.seats; }
    get waiting() { return false; }
    advance() {}
    get over() { return this.winner >= 0; }
    get secret() { return true; }
    seatLine(s) { return cardsLine(this.hands[s].length); }
    score(s) { return Math.max(...this.hands.map((h) => h.length)) - this.hands[s].length; }
    endLine(s) { return this.hands[s].length ? `${cardsLine(this.hands[s].length)} left` : "Out of cards"; }
    glowfin(s) {
      const t = this.turn(s); if (!t) return null;
      const h = this.hands[s];
      if (this.choosing) return [`suit${maxBy(range(4), (k) => h.filter((c) => c.s === k).length)}`, []];
      if (t.playable.length) {
        const plain = t.playable.filter((i) => h[i].r !== 8);
        const pick = maxBy(plain, (i) => h.filter((c) => c.s === h[i].s).length * 20 + h[i].r) ?? t.playable[0];
        return ["play", [pick]];
      }
      return [t.buttons.some((x) => x.id === "draw") ? "draw" : "pass", []];
    }
  }

  // ======================================================= Go Fish
  const rankWord = (r) => ({ 1: "aces", 11: "jacks", 12: "queens", 13: "kings", 6: "sixes" })[r] || `${r}s`;
  const oneWord = (r) => (r === 6 ? "six" : rankWord(r).slice(0, -1));
  const aWord = (r) => (r === 1 || r === 8 ? "an " : "a ") + (r >= 2 && r <= 10 ? r : oneWord(r));
  class GoFish {
    constructor(names) {
      this.names = names; this.seats = names.length; this.hands = range(this.seats).map(() => []);
      this.deck = deck(); this.books = range(this.seats).map(() => []); this.asked = range(this.seats).map(() => new Set());
      const each = this.seats <= 3 ? 7 : 5;
      for (let k = 0; k < each; k++) for (const h of this.hands) h.push(this.deck.pop());
      for (let s = 0; s < this.seats; s++) this.makeBooks(s);
      this.hands.forEach((h) => this.sortRank(h));
      this.turnSeat = Math.floor(Math.random() * this.seats);
      this.refill(this.turnSeat);
      this.message = `${this.names[this.turnSeat]} asks first.`;
    }
    sortRank(h) { h.sort((a, b) => a.r - b.r || a.s - b.s); }
    makeBooks(s) {
      const count = {};
      for (const c of this.hands[s]) count[c.r] = (count[c.r] || 0) + 1;
      const made = Object.keys(count).filter((r) => count[r] === 4).map(Number);
      for (const r of made) { this.hands[s] = this.hands[s].filter((c) => c.r !== r); this.books[s].push(r); this.asked.forEach((a) => a.delete(r)); }
      return made;
    }
    refill(s) { if (!this.hands[s].length && this.deck.length) this.hands[s].push(this.deck.pop()); }
    hand(s) { return this.hands[s]; }
    others(s) { return range(this.seats).filter((k) => k !== s && this.hands[k].length); }
    turn(s) {
      if (this.over || s !== this.turnSeat) return null;
      const targets = this.others(s);
      if (!this.hands[s].length || !targets.length) return { prompt: "There is nobody to ask.", playable: [], buttons: [btn("pass", "Next player")] };
      return { prompt: "Pick a card, then pick who to ask.", playable: range(this.hands[s].length), buttons: targets.map((k) => btn(`ask${k}`, `Ask ${this.names[k]}`, 1)) };
    }
    press(s, b, picked) {
      const t = this.turn(s); if (!t) return false;
      if (b === "pass" && t.buttons.some((x) => x.id === "pass")) { this.message = `${this.names[s]} had nobody to ask.`; this.nextTurn(); return true; }
      if (!b.startsWith("ask")) return false;
      const who = +b.slice(3);
      if (!this.others(s).includes(who) || picked.length !== 1 || !this.hands[s][picked[0]]) return false;
      const rank = this.hands[s][picked[0]].r;
      this.asked[s].add(rank);
      const got = this.hands[who].filter((c) => c.r === rank);
      if (got.length) {
        this.hands[who] = this.hands[who].filter((c) => c.r !== rank); this.asked[who].delete(rank);
        this.hands[s].push(...got);
        this.message = `${this.names[who]} gave ${this.names[s]} ${["", "one", "two", "three"][got.length]} ${got.length === 1 ? oneWord(rank) : rankWord(rank)}.`;
        this.afterGain(s); this.refill(who);
        if (!this.over) { this.refill(s); if (!this.hands[s].length) this.nextTurn(); }
        return true;
      }
      if (!this.deck.length) { this.message = `${this.names[who]} has none, and there are no cards left to fish.`; this.nextTurn(); return true; }
      const drawn = this.deck.pop();
      this.hands[s].push(drawn);
      if (drawn.r === rank) {
        this.message = `${this.names[s]} fished ${aWord(rank)}, just what they asked for, and goes again.`;
        this.afterGain(s);
        if (!this.over) { this.refill(s); if (!this.hands[s].length) this.nextTurn(); }
      } else { this.message = `${this.names[s]} asked ${this.names[who]} for ${aWord(rank)}. Go fish!`; this.afterGain(s); this.nextTurn(); }
      return true;
    }
    afterGain(s) { const made = this.makeBooks(s); this.sortRank(this.hands[s]); if (made.length) this.message += ` ${this.names[s]} made a set of ${made.map(rankWord).join(" and ")}!`; }
    nextTurn() {
      if (this.over) return;
      for (let k = 0; k < this.seats; k++) { this.turnSeat = (this.turnSeat + 1) % this.seats; this.refill(this.turnSeat); if (this.hands[this.turnSeat].length) return; }
    }
    get waiting() { return false; }
    advance() {}
    get over() { return sum(this.books, (b) => b.length) === 13; }
    get secret() { return true; }
    setsLine(s) { return this.books[s].length === 1 ? "1 set" : `${this.books[s].length} sets`; }
    seatLine(s) { return `${cardsLine(this.hands[s].length)}, ${this.setsLine(s)}`; }
    score(s) { return this.books[s].length; }
    endLine(s) { return this.setsLine(s); }
    glowfin(s) {
      const t = this.turn(s); if (!t) return null;
      if (t.buttons.some((x) => x.id === "pass")) return ["pass", []];
      const h = this.hands[s], targets = this.others(s);
      for (let i = 0; i < h.length; i++) { const holder = targets.find((k) => this.asked[k].has(h[i].r)); if (holder !== undefined) return [`ask${holder}`, [i]]; }
      const count = {};
      for (const c of h) count[c.r] = (count[c.r] || 0) + 1;
      const rank = +maxBy(Object.keys(count), (r) => count[r] + Math.random());
      return [`ask${targets[Math.floor(Math.random() * targets.length)]}`, [h.findIndex((c) => c.r === rank)]];
    }
  }

  // ======================================================= Blackjack (pretend chips; Glowfin deals)
  const bjValue = (c) => (c.r === 1 ? 11 : c.r >= 10 ? 10 : c.r);
  const bjTotal = (cards) => { let t = sum(cards, bjValue), aces = cards.filter((c) => c.r === 1).length; while (t > 21 && aces > 0) { t -= 10; aces--; } return [t, aces > 0]; };
  const bjNatural = (cards) => cards.length === 2 && bjTotal(cards)[0] === 21;
  const commas = (n) => Number(n).toLocaleString("en-US");
  const BETS = [10, 20, 50];
  class Blackjack {
    constructor(names, start, handsPerNight) {
      start = start || 100;
      this.names = names; this.seats = names.length; this.handsPerNight = handsPerNight || 10;
      this.chips = names.map(() => start); this.bets = names.map(() => 0);
      this.betIn = names.map(() => false); this.playing = names.map(() => false);
      this.hands = names.map(() => []); this.stakes = names.map(() => []); this.cur = names.map(() => 0); this.won = names.map(() => 0);
      this.dealer = []; this.shoe = []; this.toAct = -1; this.handNo = 0; this.message = "";
      this.newShoe(); this.startBetting();
    }
    newShoe() { this.shoe = shuffle([].concat(deck(), deck(), deck(), deck())); }
    draw() { if (!this.shoe.length) this.newShoe(); return this.shoe.pop(); }
    startBetting() {
      if (this.handNo >= this.handsPerNight || this.chips.every((c) => c <= 0)) {
        this.phase = "over";
        this.message = this.handNo >= this.handsPerNight ? "That was the last hand." : "Everyone is out of chips.";
        return;
      }
      if (this.shoe.length < 52) this.newShoe();
      for (let s = 0; s < this.seats; s++) {
        this.betIn[s] = false; this.playing[s] = false; this.hands[s] = []; this.stakes[s] = []; this.cur[s] = 0; this.won[s] = 0;
        this.bets[s] = 0;
      }
      this.dealer = []; this.toAct = -1; this.phase = "bet";
      this.message = "";
    }
    deal() {
      this.handNo++;
      for (let s = 0; s < this.seats; s++) {
        this.playing[s] = this.betIn[s];
        if (!this.playing[s]) continue;
        this.chips[s] -= this.bets[s]; this.stakes[s] = [this.bets[s]]; this.hands[s] = [[]];
      }
      for (let k = 0; k < 2; k++) { for (let s = 0; s < this.seats; s++) if (this.playing[s]) this.hands[s][0].push(this.draw()); this.dealer.push(this.draw()); }
      if (bjNatural(this.dealer)) { this.message = "Glowfin has blackjack."; return this.settle(); }
      this.toAct = -1; this.nextSeat();
    }
    nextSeat() {
      for (let s = this.toAct + 1; s < this.seats; s++) {
        if (this.playing[s] && !(this.hands[s].length === 1 && bjNatural(this.hands[s][0]))) { this.toAct = s; this.cur[s] = 0; this.autoStand(s); return; }
      }
      this.toAct = -1; this.dealerPlays();
    }
    autoStand(s) { while (this.cur[s] < this.hands[s].length && bjTotal(this.hands[s][this.cur[s]])[0] >= 21) this.cur[s]++; if (this.cur[s] >= this.hands[s].length) this.nextSeat(); }
    nextHand(s) { this.cur[s]++; this.autoStand(s); }
    dealerPlays() {
      const alive = range(this.seats).some((s) => this.playing[s] && this.hands[s].some((h) => bjTotal(h)[0] <= 21 && !(this.hands[s].length === 1 && bjNatural(h))));
      if (alive) while (bjTotal(this.dealer)[0] < 17) this.dealer.push(this.draw());
      const d = bjTotal(this.dealer)[0];
      this.message = d > 21 ? `Glowfin went over 21 with ${d}.` : `Glowfin has ${d}.`;
      this.settle();
    }
    settle() {
      const d = bjTotal(this.dealer)[0], dbj = bjNatural(this.dealer);
      for (let s = 0; s < this.seats; s++) {
        if (!this.playing[s]) continue;
        let back = 0;
        this.hands[s].forEach((h, i) => {
          const st = this.stakes[s][i], t = bjTotal(h)[0], nat = this.hands[s].length === 1 && bjNatural(h);
          back += nat && dbj ? st : nat ? st + Math.floor((st * 3) / 2) : dbj || t > 21 ? 0 : d > 21 || t > d ? st * 2 : t === d ? st : 0;
        });
        this.chips[s] += back; this.won[s] = back - sum(this.stakes[s]);
      }
      this.toAct = -1; this.phase = "result";
    }
    hand(s) { if (!this.hands[s].length) return []; return this.phase === "play" && s === this.toAct ? this.hands[s][Math.min(this.cur[s], this.hands[s].length - 1)] : [].concat(...this.hands[s]); }
    canSplit(s) { const h = this.hands[s][this.cur[s]]; return !!h && this.hands[s].length === 1 && h.length === 2 && bjValue(h[0]) === bjValue(h[1]) && this.chips[s] >= this.stakes[s][0]; }
    turn(s) {
      if (this.phase === "bet") {
        if (this.betIn[s] || this.chips[s] <= 0) return null;
        const all = this.chips[s];
        return { prompt: "How much do you bet?", playable: [], buttons: [...BETS.filter((x) => x < all).map((x) => btn("bet" + x, `Bet ${x}`)), btn("bet" + all, `Bet all ${all}`)] };
      }
      if (this.phase !== "play" || s !== this.toAct || this.cur[s] >= this.hands[s].length) return null;
      const h = this.hands[s][this.cur[s]], b = [btn("hit", "Take a card"), btn("stand", "Stay")];
      if (h.length === 2 && this.chips[s] >= this.stakes[s][this.cur[s]]) b.push(btn("double", "Double the bet"));
      if (this.canSplit(s)) b.push(btn("split", "Split the pair"));
      return { prompt: "Closest to 21 wins", playable: [], buttons: b };
    }
    press(s, id) {
      const t = this.turn(s);
      if (!t || !t.buttons.some((b) => b.id === id)) return false;
      if (this.phase === "bet") {
        this.bets[s] = +id.slice(3); this.betIn[s] = true; this.message = `${this.names[s]} bet ${this.bets[s]}.`;
        if (range(this.seats).every((k) => this.betIn[k] || this.chips[k] <= 0)) { this.phase = "play"; this.deal(); }
        return true;
      }
      const i = this.cur[s], h = this.hands[s][i], nm = this.names[s];
      if (id === "hit") { h.push(this.draw()); const t2 = bjTotal(h)[0]; this.message = t2 > 21 ? `${nm} went over 21 with ${t2}.` : `${nm} took a card and has ${t2}.`; if (t2 >= 21) this.nextHand(s); }
      else if (id === "stand") { this.message = `${nm} stays on ${bjTotal(h)[0]}.`; this.nextHand(s); }
      else if (id === "double") { this.chips[s] -= this.stakes[s][i]; this.stakes[s][i] *= 2; h.push(this.draw()); this.message = `${nm} doubled the bet and has ${bjTotal(h)[0]}.`; this.nextHand(s); }
      else if (id === "split") {
        this.chips[s] -= this.stakes[s][0];
        const second = [h.splice(1, 1)[0]];
        this.hands[s].push(second); this.stakes[s].push(this.stakes[s][0]);
        h.push(this.draw()); second.push(this.draw());
        this.message = `${nm} split the pair.`;
        if (h[0].r === 1) { this.cur[s] = this.hands[s].length; this.nextSeat(); } else this.autoStand(s);
      }
      return true;
    }
    get waiting() { return this.phase === "result"; }
    advance() { if (this.waiting) this.startBetting(); }
    get over() { return this.phase === "over"; }
    // what the table shows
    get secret() { return false; }
    get betting() { return this.phase === "bet"; }
    get dealerHides() { return this.phase === "play"; }
    get dealerShows() { return this.dealerHides ? this.dealer.slice(0, 1) : this.dealer; }
    playingHand(s) { return this.phase === "play" && s === this.toAct ? this.cur[s] : -1; }
    totals(s) { return this.hands[s].map((h) => bjTotal(h)[0]).join(" and "); }
    handLine(s) {
      if (this.phase === "result" && this.playing[s]) {
        const w = this.won[s];
        return w > 0 ? (this.hands[s].length === 1 && bjNatural(this.hands[s][0]) ? `Blackjack! Won ${w}` : `Won ${w}`) : w < 0 ? `Lost ${-w}` : "A tie";
      }
      return this.stakes[s].length ? `Bet ${sum(this.stakes[s])}` : this.betIn[s] ? `Bet ${this.bets[s]}` : "";
    }
    chipsLine(s) { return this.chips[s] === 1 ? "1 chip" : `${commas(this.chips[s])} chips`; }
    seatLine(s) { return this.chips[s] <= 0 && !this.bets[s] ? "Out of chips" : `${this.chipsLine(s)} left`; }
    score(s) { return this.chips[s]; }
    endLine(s) { return this.chipsLine(s); }
    glowfin(s) {
      const t = this.turn(s); if (!t) return null;
      const ids = t.buttons.map((b) => b.id);
      if (this.phase === "bet") return [this.chips[s] > 60 ? "bet20" : ids[0], []];
      const h = this.hands[s][this.cur[s]], [n, soft] = bjTotal(h), d = bjValue(this.dealer[0]), pair = this.canSplit(s), dbl = ids.includes("double");
      const choice = pair && (h[0].r === 1 || bjValue(h[0]) === 8) ? "split"
        : pair && bjValue(h[0]) === 9 && ![7, 10, 11].includes(d) ? "split"
          : soft && n <= 17 ? (n >= 15 && d >= 4 && d <= 6 && dbl ? "double" : "hit")
            : soft && n === 18 ? (d >= 9 ? "hit" : "stand")
              : soft ? "stand"
                : n <= 8 ? "hit"
                  : n === 9 ? (d >= 3 && d <= 6 && dbl ? "double" : "hit")
                    : n === 10 ? (d <= 9 && dbl ? "double" : "hit")
                      : n === 11 ? (d !== 11 && dbl ? "double" : "hit")
                        : n === 12 ? (d >= 4 && d <= 6 ? "stand" : "hit")
                          : n <= 16 ? (d <= 6 ? "stand" : "hit") : "stand";
      return [choice, []];
    }
  }

  /** Everyone with the best score */
  const winnersOf = (g) => { const all = range(g.seats).map((s) => g.score(s)), top = Math.max(...all); return range(g.seats).filter((s) => all[s] === top); };
  const currentOf = (g) => { const s = range(g.seats).find((k) => g.turn(k)); return s === undefined ? -1 : s; };

  const GAMES = {
    CRAZY_EIGHTS: { make: (n) => new CrazyEights(n), min: 2, max: 6, start: 4 },
    GO_FISH: { make: (n) => new GoFish(n), min: 2, max: 5, start: 4 },
    BLACKJACK: { make: (n) => new Blackjack(n), min: 1, max: 6, start: 3, grownUps: true },
  };

  // ======================================================= how a card looks (the app's CardLook.kt)
  const SHAPES = [
    "M-.34 .95C-.18 .82 -.09 .62 -.07 .34C-.22 .62 -.98 .62 -.94 .02C-.9 -.4 -.55 -.42 -.36 -.32C-.62 -.95 .62 -.95 .36 -.32C.55 -.42 .9 -.4 .94 .02C.98 .62 .22 .62 .07 .34C.09 .62 .18 .82 .34 .95Z",
    "M0 -1L.72 0L0 1L-.72 0Z",
    "M0 .9C-1.25 .05 -1 -.95 -.45 -.95C-.15 -.95 0 -.7 0 -.5C0 -.7 .15 -.95 .45 -.95C1 -.95 1.25 .05 0 .9Z",
    "M0 -1C1.2 -.1 1.05 .62 .52 .62C.28 .62 .12 .5 .07 .36C.09 .66 .2 .86 .36 .95H-.36C-.2 .86 -.09 .66 -.07 .36C-.12 .5 -.28 .62 -.52 .62C-1.05 .62 -1.2 -.1 0 -1Z",
  ];
  const LINES = ["#5EEAD4", "#4DAAF9", "#6B8CFF", "#A56BF5", "#C264F2"];
  const isRed = (s) => s === 1 || s === 2;
  const suitAt = (s, x, y, size) => `<path transform="translate(${x} ${y}) scale(${size})" d="${SHAPES[s]}"/>`;
  const suitSvg = (s) => `<svg class="cd-suit${isRed(s) ? " red" : ""}" viewBox="-1.05 -1.05 2.1 2.1" aria-hidden="true"><path d="${SHAPES[s]}"/></svg>`;
  const BACK = `<svg class="cd-f back" viewBox="0 0 100 140" aria-hidden="true"><rect width="100" height="140" rx="11" fill="#20265e"/><rect x="7" y="7" width="86" height="126" rx="7.7" fill="#161a44"/>${LINES.map((c, i) => { const y = 140 * (0.17 + 0.115 * i), oy = 140 * (0.72 - 0.02 * i), iy = 140 * (0.3 + 0.09 * i); return `<path fill="${c}" d="M20 114.8C34 ${oy} 42 ${iy - 2} 80 ${y - 4}V${y + 4}C44 ${iy + 2} 35.2 ${oy + 1.2} 20 114.8Z"/>`; }).join("")}</svg>`;
  /** A card's picture: null is a card from the back. tight: the suit goes under the number, for cards that overlap */
  const face = (c, tight) => (!c ? BACK : `<svg class="cd-f${isRed(c.s) ? " red" : ""}" viewBox="0 0 100 140" role="img" aria-label="${spoken(c)}"><rect class="p" x=".5" y=".5" width="99" height="139" rx="11"/><text x="9" y="36" font-size="34" font-weight="600" letter-spacing="-1">${rankName(c.r)}</text>${tight ? suitAt(c.s, 21, 54, 10) : suitAt(c.s, c.r === 10 ? 62 : 48, 25, 9.5)}${suitAt(c.s, 50, 91, 27)}</svg>`);

  // ======================================================= the table on the page (the app's CardTables.kt)
  const play = (ctx) => {
    const { at, words, page, win } = B.glook;
    const g = ctx.game, stage = ctx.stage, rule = GAMES[g.game];
    if (rule.grownUps && B.me && B.me.kids) { stage.innerHTML = `<div class="tb-setup"><h2>${esc(g.title)}</h2><p>This one isn't on Kids profiles.</p><button class="btn" id="ctBack">Back</button></div>`; $("#ctBack").onclick = ctx.quit; return; }
    stage.style.alignItems = "stretch";
    let keyHandler = null, round = 0;
    const onKey = (e) => { if (!ctx.alive()) { document.removeEventListener("keydown", onKey, true); return; } if (keyHandler && keyHandler(e)) { e.preventDefault(); e.stopPropagation(); } };
    document.addEventListener("keydown", onKey, true);
    if (B.onLeave) B.onLeave(() => document.removeEventListener("keydown", onKey, true));

    const overlay = (title, lines, buttons) => {
      const box = document.createElement("div");
      box.className = "bg-over";
      box.innerHTML = `<div class="bg-card"><h2>${esc(title)}</h2>${lines.map((l) => `<p>${esc(l)}</p>`).join("")}<div class="acts">${buttons.map((b, i) => `<button class="btn${i === 0 ? " white" : ""}" data-m="${i}">${esc(b[0])}</button>`).join("")}</div></div>`;
      stage.appendChild(box);
      const saved = keyHandler;
      const close = () => { box.remove(); keyHandler = saved; };
      keyHandler = (e) => { if (e.key === "Escape") { close(); return true; } return false; };
      box.querySelectorAll("button").forEach((b) => { b.onclick = () => { close(); buttons[+b.dataset.m][1](); }; });
      setTimeout(() => { const b = box.querySelector("button"); if (b) b.focus(); }, 50);
    };

    /** The arrow keys go to the nearest thing that way: cards, people and buttons are real buttons */
    const arrows = (e) => {
      const d = ({ ArrowLeft: [-1, 0], ArrowRight: [1, 0], ArrowUp: [0, -1], ArrowDown: [0, 1] })[e.key];
      if (!d) return false;
      const all = $$(".glk button:not([disabled])", stage), from = document.activeElement;
      if (!all.includes(from)) { if (all[0]) all[0].focus(); return true; }
      const mid = (el) => { const b = el.getBoundingClientRect(); return [b.left + b.width / 2, b.top + b.height / 2]; };
      const [x, y] = mid(from);
      const best = maxBy(all.filter((el) => { const [a, b] = mid(el); return el !== from && (a - x) * d[0] + (b - y) * d[1] > 8; }), (el) => { const [a, b] = mid(el), dx = Math.abs(a - x), dy = Math.abs(b - y); return -(d[0] ? dx + dy * 3 : dy + dx * 0.4); });
      if (best) best.focus();
      return true;
    };

    // ---------- who's playing ----------
    let wanted = -1;
    const noMenu = () => { const s = $("#bgScore"); if (s) s.innerHTML = ""; };
    const who = () => {
      keyHandler = null; round++; noMenu();
      const least = (n) => Math.max(0, rule.min - n), most = (n) => Math.max(0, rule.max - n);
      const bots = (n) => Math.min(most(n), Math.max(least(n), wanted >= 0 ? wanted : rule.start - n));
      B.turns.who(stage, {
        title: g.title, least: 1, most: rule.max, leave: ctx.quit,
        extra: (n) => ({
          html: `<div class="tb-step"><span>Glowfin players</span><button class="btn small" data-a="g-" aria-label="Fewer">−</button><b>${bots(n)}</b><button class="btn small" data-a="g+" aria-label="More">+</button></div>`,
          wire: (box, draw) => {
            box.querySelector('[data-a="g-"]').onclick = () => { wanted = Math.max(least(n), bots(n) - 1); draw('[data-a="g-"]'); };
            box.querySelector('[data-a="g+"]').onclick = () => { wanted = Math.min(most(n), bots(n) + 1); draw('[data-a="g+"]'); };
          },
        }),
      }, (people) => {
        const n = bots(people.length);
        start([...people, ...range(n).map((i) => ({ key: `glowfin:${i}`, name: n === 1 ? "Glowfin" : `Glowfin ${i + 1}`, pic: "robot" }))], people.length);
      });
    };

    // ---------- the table ----------
    const start = (players, people) => {
      const game = rule.make(players.map((p) => p.name)), n = players.length, mine = ++round;
      let shown = -1, lastLook = -1;
      // The game waits while the menu is open
      const later = (fn, ms) => setTimeout(() => { if (!ctx.alive() || !stage.isConnected || round !== mine) return; if ($(".bg-over", stage)) later(fn, 400); else fn(); }, ms);
      const menu = () => overlay(g.title, g.steps || [], [["Keep playing", () => {}], ["Change players", who], ["Leave", ctx.quit]]);

      const person = (s, note, o) => `<div class="gl-who${o.lit ? "" : " off"}${o.cls ? " " + o.cls : ""}">${B.turns.face(players[s], s, o.size || 46)}<div>${words(o.words || players[s].name, 18, "b one")}${note ? words(note, 15, "dim one") : ""}</div></div>`;
      const turnWords = (s) => (s < people && lastLook < 0 ? `${players[s].name}, it's your turn` : `${players[s].name}'s turn`);
      const head = (note) => at(48, 24, 864, 0, `<b class="gl-w one" style="--f:18">${esc(g.title)}</b><span class="gl-w dim one" style="--f:15">${esc(note)}</span>`, "cd-head");
      const oval = (x, y, w, h, html) => at(x, y, w, h, html, "cd-oval");
      /** Cards next to each other, over each other when they don't fit. o = { can(i), up(i), data(i) } */
      const hand = (cards, o) => {
        const step = Math.min(98, 778 / Math.max(1, cards.length - 1)), left = (864 - step * (cards.length - 1) - 86) / 2;
        return at(48, 352, 864, 160, cards.map((c, i) => { const can = !o.can || o.can(i); return `<button class="cd${can ? "" : " no"}${o.up && o.up(i) ? " up" : ""}" style="--l:${(left + step * i).toFixed(1)}"${c && o.live ? ` data-i="${i}"` : ""}${o.live && can ? "" : " disabled"}>${face(c, step < 53)}</button>`; }).join(""), `cd-hand${cards.length > 10 ? " many" : ""}${o.live ? "" : " still"}${o.cls ? " " + o.cls : ""}`);
      };
      const key = (x, y, w, h, b, cls) => at(x, y, w, h, `<button class="gl-b" data-b="${esc(b.id)}">${esc(b.label)}</button>`, `cd-key ${cls || ""}`);
      const press = (id, card) => {
        const s = currentOf(game);
        if (s < 0 || s >= people || lastLook >= 0 || !game.press(s, id, card === undefined ? [] : [card])) return;
        // Their own cards stay a moment, so they see what the move did before the next player's turn
        if (game.secret && people > 1 && currentOf(game) !== s) { shown = -1; if (!game.over) lastLook = s; }
        draw();
      };

      const small = () => !matchMedia("(orientation: landscape) and (min-height: 520px)").matches;

      const eights = (v) => {
        const t = v.turn, picking = t && game.choosing, h = v.seat >= 0 ? game.hand(v.seat) : [], side = t && t.buttons.find((b) => b.id === "draw" || b.id === "pass");
        const gap = v.others.length <= 3 ? 76 : 212 / (v.others.length - 1);
        const q = page(stage, head("Match the suit or the number. An 8 fits on anything.")
          + `<div class="cd-seats">${v.others.map((s, i) => at(48, 84 + i * gap, 236, 0, person(s, game.seatLine(s), { size: 40 }))).join("")}</div>`
          + oval(300, 84, 360, 206, `<span class="cd l">${game.deck.length ? BACK : ""}</span><span class="cd r">${face(game.top)}</span>${game.suit !== game.top.s ? suitSvg(game.suit) : ""}`)
          + (v.now >= 0 ? at(680, 118, 270, 0, person(v.now, game.seatLine(v.now), { lit: true, words: turnWords(v.now) }), "cd-now") : "")
          + at(680, 184, 232, 0, words(game.message, 16, "soft"), "cd-msg")
          + (side ? key(680, 262, 190, 46, side, "cd-side") : "")
          + at(48, 318, 864, 0, words(picking ? "Pick the new suit" : t ? t.prompt : "", 16, "soft"), "cd-hint")
          + (picking ? `<div class="cd-suits">${range(4).map((k) => at(162 + k * 162, 364, 150, 112, `<button class="gl-b" data-b="suit${k}">${suitSvg(k)}${t.buttons[k].label}</button>`)).join("")}</div>`
            : hand(v.seat >= 0 ? h : v.now >= 0 ? game.hand(v.now).map(() => null) : [], { live: !!t, can: (i) => !t || t.playable.includes(i) })), "cards eights");
        $$("[data-i]", q).forEach((b) => { b.onclick = () => press("play", +b.dataset.i); });
        const bright = $$(".cd-hand button:not([disabled])", q);
        return picking ? $("[data-b]", q) : bright[Math.floor(bright.length / 2)] || $("[data-b]", q);
      };

      const fish = (v) => {
        const t = v.turn, pass = t && t.buttons.some((b) => b.id === "pass"), asking = t && !pass;
        const h = v.seat >= 0 ? game.hand(v.seat) : [], ranks = [...new Set(h.map((c) => c.r))];
        const phone = small();
        let rank = asking && !phone ? ranks[Math.floor(ranks.length / 2)] : 0;
        const can = (s) => !!t && t.buttons.some((b) => b.id === `ask${s}`);
        const pitch = v.others.length <= 3 ? 220 : 172, left = game.deck.length;
        const nm = v.now >= 0 ? players[v.now].name : "";
        const title = () => (asking && rank ? `${nm}, who has ${aWord(rank)}?` : t ? turnWords(v.now) : game.message || `${nm}'s turn`);
        const under = () => (!t ? "" : pass ? t.prompt : phone && rank ? "Now tap who to ask." : "Pick a card, then pick who to ask.");
        const pond = left === 1 ? "1 card to fish" : left ? `${left} cards to fish` : "No cards left to fish";
        const q = page(stage, head("Four of a kind makes a set")
          + at(48, 82, 864, 0, words(title(), t ? 28 : 22, "b two", 22) + words(under(), 16, "soft one"), "cd-ask")
          + (t && game.message ? at(48, 330, 670, 0, words(game.message, 16, "soft two"), "cd-msg") : "")
          + `<div class="cd-people">${v.others.map((s, i) => at(48 + i * pitch, 176, pitch - 16, 140, `<button class="gl-b" data-b="ask${s}"${can(s) ? "" : " disabled"}>${B.turns.face(players[s], s, 60)}<span>${esc(players[s].name)}</span><small>${esc(game.seatLine(s))}</small></button>`)).join("")}</div>`
          + at(768, 176, 100, 121, `${left > 1 ? `<span class="cd l">${BACK}</span>` : ""}<span class="cd r">${left ? BACK : ""}</span>`, "cd-pond")
          + at(728, 310, 184, 0, words(pond, 15, "dim one"), "cd-left")
          + (pass ? key(48, 322, 190, 44, t.buttons[0], "cd-side") : "")
          + hand(v.seat >= 0 ? h : v.now >= 0 ? game.hand(v.now).map(() => null) : [], { live: !!asking, up: (i) => asking && h[i].r === rank, cls: "group" })
          + (asking ? `<div class="gl-a cd-ring"></div>` : ""), "cards fish");
        const cards = $$("[data-i]", q), ring = $(".cd-ring", q);
        const mark = () => {
          cards.forEach((b) => b.classList.toggle("up", h[+b.dataset.i].r === rank));
          const up = cards.filter((b) => b.classList.contains("up")).map((b) => parseFloat(b.style.getPropertyValue("--l")));
          if (ring && up.length) ring.style.cssText = `--x:${42 + up[0]};--y:358;--w:${up[up.length - 1] - up[0] + 98};--h:132.4`;
          const [a, b] = $$(".cd-ask .gl-w", q); a.textContent = title(); b.textContent = under();
        };
        if (asking) mark();
        cards.forEach((b) => {
          const pick = () => { rank = h[+b.dataset.i].r; mark(); };
          if (!phone) b.onfocus = pick;
          b.onclick = () => { pick(); if (!phone) { const p = $(".cd-people button:not([disabled])", q); if (p) p.focus(); } };
        });
        $$(".cd-people [data-b]", q).forEach((b) => { b.dataset.ask = 1; b.onclick = () => { if (rank) press(b.dataset.b, h.findIndex((c) => c.r === rank)); }; });
        return cards.find((b) => h[+b.dataset.i].r === rank) || $(".cd-side button", q);
      };

      const blackjack = (v) => {
        const t = v.turn, shows = game.dealerShows, up = shows[0], pitch = Math.min(864 / n, 294), from = 48 + (864 - pitch * n) / 2, roomy = pitch >= 260;
        const no = Math.max(1, game.handNo + (game.betting ? 1 : 0));
        const dealer = !up ? "Pretend chips only" : game.dealerHides ? `Shows ${up.r === 1 ? "an ace" : `a ${bjValue(up)}`}` : `Has ${bjTotal(shows)[0]}`;
        const fan = (cards, w, wide, step, dim) => { const each = Math.min(step || w * 0.68, (wide - w) / Math.max(1, cards.length - 1)); return `<span class="cd-fan${dim ? " no" : ""}" style="--cw:${w};--fw:${(each * (cards.length - 1) + w).toFixed(1)}">${cards.map((c, i) => `<span class="cd" style="--l:${(each * i).toFixed(1)}">${face(c, each < w * 0.62)}</span>`).join("")}</span>`; };
        const seat = (s) => {
          const hs = game.hands[s], now = s === v.now, beside = roomy && hs.length < 2, w = roomy ? 74 : Math.min(pitch * 0.3, 62);
          const wide = beside ? 138 : (pitch - 24) / Math.max(1, hs.length), on = game.playingHand(s), line = game.seatLine(s);
          const sums = `<div class="sum${now || v.now < 0 ? " on" : ""}">${hs.length ? words(game.totals(s), beside ? 40 : 18, "b one", 22) : ""}${words(game.handLine(s), 15, "dim", 14)}</div>`;
          return at(from + (players.indexOf(players[s])) * pitch, 296, pitch, 200, `<div class="fans">${hs.map((c, i) => fan(c, w, wide - 8, 0, on >= 0 && on !== i)).join("")}</div>${sums}${person(s, roomy ? line : line.replace(/ left$/, ""), { lit: now, words: now && roomy && !small() ? turnWords(s) : "" })}`, `cd-seat${beside ? " beside" : ""}${now ? " now" : ""}`);
        };
        const said = game.betting && t ? `${players[v.now].name}, how much do you bet?` : game.message;
        const q = page(stage, head(`Hand ${no} of ${game.handsPerNight}. Closest to 21 wins.`)
          + oval(300, 70, 360, 164, fan(up ? [...shows, ...(game.dealerHides ? [null] : [])] : [null], 82, 300, 92))
          + at(48, 126, 232, 0, words("Glowfin deals", 18, "b one") + words(dealer, 15, "dim one"), "cd-dealer")
          + at(270, 248, 420, 0, words(said, 16, "soft"), "cd-msg mid")
          + `<div class="cd-seats rows">${range(n).map(seat).join("")}</div>`
          + `<div class="cd-keys">${(t ? t.buttons : []).map((b, i) => key(700, 70 + i * 54, 212, 46, b)).join("")}</div>`, "cards jack");
        return $("[data-b]", q);
      };

      const paint = { CRAZY_EIGHTS: eights, GO_FISH: fish, BLACKJACK: blackjack }[g.game];
      const draw = () => {
        const now = currentOf(game), hidden = game.secret && people > 1;
        ctx.setMenu(menu);
        keyHandler = (e) => { if (e.key === "Escape") { menu(); return true; } return arrows(e); };
        if (hidden && lastLook < 0 && now >= 0 && now < people && shown !== now && !game.over) {
          return B.turns.card(stage, players[now], now, { kicker: game.message || g.title, line: "Your cards stay hidden until you're ready. No peeking, everyone else!", button: "Show my cards" }, () => { shown = now; draw(); });
        }
        const seat = !game.secret ? (now < people ? now : -1) : people === 1 ? 0 : lastLook >= 0 ? lastLook : now >= 0 && now === shown ? now : -1;
        const at0 = lastLook >= 0 ? lastLook : now;
        const v = { seat, now: at0, turn: seat >= 0 && lastLook < 0 && seat === now ? game.turn(seat) : null, others: range(n - 1).map((i) => (Math.max(0, at0) + i + 1) % n) };
        const first = paint(v);
        $$("[data-b]:not([data-ask])", stage).forEach((b) => { b.onclick = () => press(b.dataset.b); });
        if (first && !B.touchScreen()) first.focus({ preventScroll: true });
        next(now);
      };
      // The moment after a turn, Glowfin's players, the pause after a hand, and the end
      const next = (now) => {
        if (lastLook >= 0) return later(() => { lastLook = -1; draw(); }, 1900);
        if (game.over) return later(end, 1900);
        if (game.waiting) return later(() => { game.advance(); draw(); }, 4200);
        if (now >= people) later(() => { const c = game.glowfin(now); if (c) game.press(now, c[0], c[1]); draw(); }, 1300);
      };
      const end = () => {
        const won = winnersOf(game).map((s) => players[s].name), none = range(n).every((s) => game.score(s) === 0);
        noMenu(); keyHandler = arrows;
        win(stage, g.title, players.map((p, i) => ({ p, seat: i, score: game.score(i), note: game.endLine(i) })), [["bgAgain", "Play again", () => start(players, people)], ["bgPlayers", "Change players", who], ["bgLeave", "Leave", ctx.quit]],
          none ? game.message.replace(/\.$/, "") : won.length === 1 ? `${won[0]} wins!` : `It's a tie: ${won.join(" and ")}`);
      };
      draw();
    };
    who();
  };

  // Solitaire draws the same cards
  B.cardFace = face;

  B.cardTable = { games: Object.keys(GAMES), play };
  // The rules on their own, for tests
  B.cardRules = { CrazyEights, GoFish, Blackjack };
})();
