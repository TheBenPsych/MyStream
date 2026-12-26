/* Glowfin web: the Table card games (the same rules as the app's ui/games/table/CrazyEights.kt,
   GoFish.kt and Blackjack.kt). On the web you sit at the bottom of the table and Glowfin plays every other seat.
   Mouse, touch or keyboard (arrows + Enter; Esc for the menu). */
"use strict";
(() => {
  // ======================================================= cards
  const SUITS = ["♣", "♦", "♥", "♠"], SUIT_NAMES = ["clubs", "diamonds", "hearts", "spades"];
  const rankName = (r) => ({ 1: "A", 11: "J", 12: "Q", 13: "K" })[r] || String(r);
  const high = (c) => (c.r === 1 ? 14 : c.r);
  const label = (c) => rankName(c.r) + SUITS[c.s];
  const same = (a, b) => a.r === b.r && a.s === b.s;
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
      this.message = `${this.names[this.turnSeat]} goes first`;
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
      if (this.choosing) return { prompt: "Pick the new suit", playable: [], buttons: range(4).map((k) => btn(`suit${k}`, `${SUITS[k]} ${SUIT_NAMES[k][0].toUpperCase()}${SUIT_NAMES[k].slice(1)}`)) };
      const h = this.hands[s], ok = range(h.length).filter((i) => this.fits(h[i]));
      const canDraw = !this.drew && (this.deck.length > 0 || this.pile.length > 1);
      return {
        prompt: !ok.length ? (canDraw ? "Nothing fits. Draw a card." : "Nothing fits. Pass.") : `Match ${SUITS[this.suit]} or ${rankName(this.top.r)}, or play an 8`,
        playable: ok,
        buttons: [btn("play", "Play", 1), ...(canDraw ? [btn("draw", "Draw")] : [btn("pass", "Pass")])],
      };
    }
    press(s, b, picked) {
      const t = this.turn(s); if (!t || !t.buttons.some((x) => x.id === b)) return false;
      if (b === "play") {
        if (picked.length !== 1 || !t.playable.includes(picked[0])) return false;
        const c = this.hands[s].splice(picked[0], 1)[0];
        this.pile.push(c); this.suit = c.s; this.message = `${this.names[s]} played ${label(c)}`;
        if (!this.hands[s].length) { this.winner = s; this.message = `${this.names[s]} is out of cards!`; return true; }
        if (c.r === 8) { this.choosing = true; return true; }
        this.next();
      } else if (b === "draw") {
        if (!this.refill()) return false;
        this.hands[s].push(this.deck.pop()); sortHand(this.hands[s]); this.drew = true; this.message = `${this.names[s]} drew a card`;
      } else if (b === "pass") { this.message = `${this.names[s]} passed`; this.next(); }
      else { this.suit = +b.slice(4); this.choosing = false; this.message = `${this.names[s]} changed the suit to ${SUITS[this.suit]}`; this.next(); }
      return true;
    }
    next() { this.drew = false; this.turnSeat = (this.turnSeat + 1) % this.seats; }
    get waiting() { return false; }
    advance() {}
    get over() { return this.winner >= 0; }
    seatLine(s) { return `${this.hands[s].length} cards`; }
    center() { return { shared: [this.top], deck: this.deck.length, label: this.suit !== this.top.s ? `The suit is now ${SUITS[this.suit]}` : "" }; }
    results() { return range(this.seats).sort((a, b) => this.hands[a].length - this.hands[b].length).map((k) => `${this.names[k]}: ${this.hands[k].length} cards left`); }
    winners() { return [this.winner]; }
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
      this.message = `${this.names[this.turnSeat]} asks first`;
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
      if (!this.hands[s].length || !targets.length) return { prompt: "Nothing to ask for. Pass.", playable: [], buttons: [btn("pass", "Pass")] };
      return { prompt: "Pick a card, then who to ask", playable: range(this.hands[s].length), buttons: targets.map((k) => btn(`ask${k}`, `Ask ${this.names[k]}`, 1)) };
    }
    press(s, b, picked) {
      const t = this.turn(s); if (!t) return false;
      if (b === "pass" && t.buttons.some((x) => x.id === "pass")) { this.message = `${this.names[s]} has nothing to ask for`; this.nextTurn(); return true; }
      if (!b.startsWith("ask")) return false;
      const who = +b.slice(3);
      if (!this.others(s).includes(who) || picked.length !== 1 || !this.hands[s][picked[0]]) return false;
      const rank = this.hands[s][picked[0]].r;
      this.asked[s].add(rank);
      const got = this.hands[who].filter((c) => c.r === rank);
      if (got.length) {
        this.hands[who] = this.hands[who].filter((c) => c.r !== rank); this.asked[who].delete(rank);
        this.hands[s].push(...got);
        this.message = `${this.names[who]} gave ${this.names[s]} ${got.length} ${got.length === 1 ? (rank === 6 ? "six" : rankWord(rank).slice(0, -1)) : rankWord(rank)}`;
        this.afterGain(s); this.refill(who);
        if (!this.over) { this.refill(s); if (!this.hands[s].length) this.nextTurn(); }
        return true;
      }
      if (!this.deck.length) { this.message = `${this.names[who]}: "Go fish!" The pond is empty.`; this.nextTurn(); return true; }
      const drawn = this.deck.pop();
      this.hands[s].push(drawn);
      if (drawn.r === rank) {
        this.message = `Go fish! ${this.names[s]} caught the one they wanted and goes again`;
        this.afterGain(s);
        if (!this.over) { this.refill(s); if (!this.hands[s].length) this.nextTurn(); }
      } else { this.message = `${this.names[who]}: "Go fish!"`; this.afterGain(s); this.nextTurn(); }
      return true;
    }
    afterGain(s) { const made = this.makeBooks(s); this.sortRank(this.hands[s]); if (made.length) this.message += `. ${this.names[s]} made a book of ${made.map(rankWord).join(" and ")}!`; }
    nextTurn() {
      if (this.over) return;
      for (let k = 0; k < this.seats; k++) { this.turnSeat = (this.turnSeat + 1) % this.seats; this.refill(this.turnSeat); if (this.hands[this.turnSeat].length) return; }
    }
    get waiting() { return false; }
    advance() {}
    get over() { return sum(this.books, (b) => b.length) === 13; }
    seatLine(s) { return `${this.hands[s].length} cards · ${this.books[s].length} books`; }
    center() { return { deck: this.deck.length, label: "The pond" }; }
    results() { return range(this.seats).sort((a, b) => this.books[b].length - this.books[a].length).map((k) => `${this.names[k]}: ${this.books[k].length} books`); }
    winners() { const top = Math.max(...this.books.map((b) => b.length)); return range(this.seats).filter((k) => this.books[k].length === top); }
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
  const bjName = (cards) => { const [t, soft] = bjTotal(cards); return bjNatural(cards) ? "Blackjack!" : t > 21 ? `Bust (${t})` : soft && t < 21 ? `Soft ${t}` : String(t); };
  const commas = (n) => Number(n).toLocaleString("en-US");
  class Blackjack {
    constructor(names, start, handsPerNight) {
      start = start || 1000;
      this.names = names; this.seats = names.length; this.handsPerNight = handsPerNight || 15;
      this.chips = names.map(() => start); this.pending = names.map(() => Math.min(25, start));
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
        this.message = this.handNo >= this.handsPerNight ? `That's the night! Most chips: ${Math.max(...this.chips)}` : "Everyone is out of chips";
        return;
      }
      if (this.shoe.length < 52) this.newShoe();
      for (let s = 0; s < this.seats; s++) {
        this.betIn[s] = false; this.playing[s] = false; this.hands[s] = []; this.stakes[s] = []; this.cur[s] = 0; this.won[s] = 0;
        this.pending[s] = Math.max(Math.min(10, this.chips[s]), Math.min(this.pending[s], Math.max(0, this.chips[s])));
      }
      this.dealer = []; this.toAct = -1; this.phase = "bet";
      this.message = `Hand ${this.handNo + 1} of ${this.handsPerNight}. Place your bets.`;
    }
    deal() {
      this.handNo++;
      for (let s = 0; s < this.seats; s++) {
        this.playing[s] = this.betIn[s];
        if (!this.playing[s]) continue;
        this.chips[s] -= this.pending[s]; this.stakes[s] = [this.pending[s]]; this.hands[s] = [[]];
      }
      for (let k = 0; k < 2; k++) { for (let s = 0; s < this.seats; s++) if (this.playing[s]) this.hands[s][0].push(this.draw()); this.dealer.push(this.draw()); }
      if (bjNatural(this.dealer)) { this.message = "Dealer has blackjack"; return this.settle(); }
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
      this.message = d > 21 ? `Dealer busts with ${d}` : `Dealer has ${d}`;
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
        const p = this.pending[s], b = [];
        if (p > 0) b.push(btn("bet", `Bet ${p}`));
        [10, 25, 50, 100].filter((c) => p + c <= this.chips[s]).forEach((c) => b.push(btn("+" + c, "+" + c)));
        if (p === 0 && this.chips[s] < 10) b.push(btn("+" + this.chips[s], `All in (${this.chips[s]})`));
        if (p > 0) b.push(btn("clear", "Clear"));
        return { prompt: `Place your bet · ${commas(this.chips[s])} chips`, playable: [], buttons: b };
      }
      if (this.phase !== "play" || s !== this.toAct || this.cur[s] >= this.hands[s].length) return null;
      const h = this.hands[s][this.cur[s]], b = [btn("hit", "Hit"), btn("stand", "Stand")];
      if (h.length === 2 && this.chips[s] >= this.stakes[s][this.cur[s]]) b.push(btn("double", "Double"));
      if (this.canSplit(s)) b.push(btn("split", "Split"));
      const which = this.hands[s].length > 1 ? ` (hand ${this.cur[s] + 1} of ${this.hands[s].length})` : "";
      return { prompt: `${bjName(h)} vs the dealer's ${label(this.dealer[0])}${which}`, playable: [], buttons: b };
    }
    press(s, id) {
      const t = this.turn(s);
      if (!t || !t.buttons.some((b) => b.id === id)) return false;
      if (this.phase === "bet") {
        if (id === "bet") {
          this.betIn[s] = true; this.message = `${this.names[s]} bets ${this.pending[s]}`;
          if (range(this.seats).every((k) => this.betIn[k] || this.chips[k] <= 0)) { this.phase = "play"; this.deal(); }
        } else if (id === "clear") this.pending[s] = 0;
        else this.pending[s] += +id.slice(1);
        return true;
      }
      const i = this.cur[s], h = this.hands[s][i], nm = this.names[s];
      if (id === "hit") { h.push(this.draw()); const t2 = bjTotal(h)[0]; this.message = t2 > 21 ? `${nm} busts with ${t2}` : `${nm} hits: ${bjName(h)}`; if (t2 >= 21) this.nextHand(s); }
      else if (id === "stand") { this.message = `${nm} stands on ${bjTotal(h)[0]}`; this.nextHand(s); }
      else if (id === "double") { this.chips[s] -= this.stakes[s][i]; this.stakes[s][i] *= 2; h.push(this.draw()); this.message = `${nm} doubles: ${bjName(h)}`; this.nextHand(s); }
      else if (id === "split") {
        this.chips[s] -= this.stakes[s][0];
        const second = [h.splice(1, 1)[0]];
        this.hands[s].push(second); this.stakes[s].push(this.stakes[s][0]);
        h.push(this.draw()); second.push(this.draw());
        this.message = `${nm} splits`;
        if (h[0].r === 1) { this.cur[s] = this.hands[s].length; this.nextSeat(); } else this.autoStand(s);
      }
      return true;
    }
    get waiting() { return this.phase === "result"; }
    advance() { if (this.waiting) this.startBetting(); }
    get over() { return this.phase === "over"; }
    seatLine(s) {
      const c = commas(this.chips[s]);
      if (this.phase === "bet" || this.phase === "over") return this.chips[s] <= 0 ? "out of chips" : this.betIn[s] ? `bet ${this.pending[s]} · ${c}` : `choosing… · ${c}`;
      if (!this.playing[s]) return this.chips[s] <= 0 ? "out of chips" : `sitting out · ${c}`;
      if (this.phase === "result") {
        const w = this.won[s];
        return this.hands[s].length === 1 && bjNatural(this.hands[s][0]) && w > 0 ? `Blackjack! +${w} · ${c}` : w > 0 ? `won ${w} · ${c}` : w < 0 ? `lost ${-w} · ${c}` : `push · ${c}`;
      }
      const tot = this.hands[s].map((h) => (this.hands[s].length === 1 && bjNatural(h) ? "Blackjack!" : bjTotal(h)[0] > 21 ? "bust" : String(bjTotal(h)[0]))).join(" / ");
      return `${tot} · bet ${sum(this.stakes[s])}`;
    }
    reveals() { const m = new Map(); range(this.seats).forEach((s) => { if (this.playing[s]) m.set(s, [].concat(...this.hands[s])); }); return m; }
    center() {
      if (this.phase === "play") {
        const up = this.dealer[0];
        return { shared: [up], hidden: 1, deck: -1, label: `Dealer shows ${up.r === 1 ? "an ace" : bjValue(up)}`, reveal: this.reveals() };
      }
      if (this.phase === "result") return { shared: this.dealer.slice(), deck: -1, label: bjNatural(this.dealer) ? "Dealer has blackjack" : `Dealer has ${bjTotal(this.dealer)[0]}`, reveal: this.reveals() };
      return { shared: [], deck: -1, label: `Hand ${Math.min(this.handNo + 1, this.handsPerNight)} of ${this.handsPerNight} · blackjack pays 3 to 2` };
    }
    results() { return range(this.seats).sort((a, b) => this.chips[b] - this.chips[a]).map((s) => `${this.names[s]}: ${commas(this.chips[s])} chips`); }
    winners() { const top = Math.max(...this.chips); return range(this.seats).filter((s) => this.chips[s] === top); }
    glowfin(s) {
      const t = this.turn(s); if (!t) return null;
      const ids = t.buttons.map((b) => b.id);
      if (this.phase === "bet") return [ids.includes("bet") ? "bet" : ids[0], []];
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

  const GAMES = {
    CRAZY_EIGHTS: { make: (n) => new CrazyEights(n), min: 2, max: 6, start: 4 },
    GO_FISH: { make: (n) => new GoFish(n), min: 2, max: 5, start: 4 },
    BLACKJACK: { make: (n) => new Blackjack(n), min: 1, max: 6, start: 4, grownUps: true },
  };

  // ======================================================= the table on the page
  const css = `
  .ct{width:100%;height:100%;display:flex;flex-direction:column;gap:8px;padding:6px 12px 12px;box-sizing:border-box;user-select:none}
  .ct-felt{position:relative;flex:1;min-height:240px;background:#0F4A56;border:6px solid #0B3640;border-radius:min(120px,18vw)}
  .ct-seat{position:absolute;left:var(--x);top:var(--y);transform:translate(-50%,-50%);width:clamp(104px,16vw,230px);max-width:30vw;padding:4px 6px;border-radius:10px;background:rgba(0,0,0,.35);border:2px solid transparent;box-sizing:border-box;text-align:center}
  .ct-seat.on{background:rgba(255,255,255,.2);border-color:#3FE0E8}
  .ct-seat b{display:block;font-size:clamp(14px,1.15vw,18px);white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.ct-seat small{display:block;font-size:clamp(12px,1vw,15px);color:var(--ink2);white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
  .ct-seat .rv{display:flex;gap:3px;justify-content:center;margin-top:4px}.ct-seat .rv .tb-card{width:clamp(30px,min(3.4vw,5vh),52px)}
  .ct-mid{position:absolute;left:50%;top:50%;transform:translate(-50%,-50%);width:56%;display:flex;flex-direction:column;align-items:center;gap:6px;text-align:center}
  .ct-mid .msg{font-weight:600;font-size:clamp(14px,1.3vw,20px)}.ct-mid .lbl{color:#FFC94D;font-size:clamp(13px,1.1vw,17px)}
  .ct-felt.sides .ct-mid{width:52%}
  @media (max-width:700px){.ct-felt.sides .ct-mid{width:34%}.ct-felt.sides .ct-mid .msg{font-size:13px}.ct-seat small{white-space:normal}}
  .ct-row{display:flex;gap:6px;align-items:center;justify-content:center;flex-wrap:wrap}
  .ct-mid .tb-card,.ct-trick .tb-card{width:min(clamp(52px,5.6vw,88px),9vw,11vh)}
  .ct-deck{display:flex;flex-direction:column;align-items:center;font-size:12px;color:var(--ink2)}
  .ct-meld{--mw:min(clamp(30px,3.6vw,56px),6vw);position:relative;height:calc(var(--mw) * 1.4);flex:none}.ct-meld .tb-card{position:absolute;top:0;width:var(--mw)}
  .ct-trick{position:absolute;transform:translate(-50%,-50%)}
  .ct-hand{background:var(--pg2);border-radius:14px;padding:8px 12px}
  .ct-hand .say{font-weight:600;margin-bottom:6px;text-align:center}.ct-hand .say.dim{font-weight:400;color:var(--ink2)}
  .ct-cards{display:flex;flex-wrap:wrap;gap:6px;padding-top:8px;justify-content:center}
  .ct-cards .tb-card{width:min(clamp(48px,6.4vw,100px),11vw,14vh);transition:transform .12s}.ct-cards .tb-card.up{transform:translateY(-8px)}.ct-cards .tb-card.no{opacity:.42}
  .ct-btns{display:flex;flex-wrap:wrap;gap:8px;margin-top:10px;justify-content:center}.ct-btns .btn:not(.ready){opacity:.45}
  html:not(.touch) .ct-btns .btn.cur{background:#fff;color:#000}
  @media (max-height:480px){.ct{padding:0 12px 6px;gap:6px}.ct-felt{min-height:130px;border-width:4px}
    .ct-hand{padding:4px 10px 6px;display:grid;grid-template-columns:1fr auto;gap:2px 12px;align-items:center}.ct-hand .say{margin-bottom:0;font-size:13px;grid-column:1/-1}.ct-cards{padding-top:6px}.ct-btns{margin-top:0;max-width:52vw}
    .ct-seat{padding:2px 6px;top:clamp(20px,var(--y),calc(100% - 20px))}.ct-seat:has(.rv){display:grid;grid-template-columns:1fr auto;gap:0 6px;width:clamp(150px,20vw,190px)}.ct-seat .rv{margin:0;grid-area:1/2/3/3}.ct-seat .rv .tb-card{width:24px}
    .ct-cards .tb-card{width:min(5.4vw,46px)}
    .ct-mid{gap:2px}.ct-mid .tb-card,.ct-trick .tb-card{width:32px}}
  html:not(.touch) .ct-cards .tb-card.cur{box-shadow:0 0 0 4px #3FE0E8}
  `;
  let styled = false;
  const style = () => { if (styled) return; styled = true; const s = document.createElement("style"); s.textContent = css; document.head.appendChild(s); };
  const cardHtml = (c, cls, data) => (!c ? `<div class="tb-card back ${cls || ""}" ${data || ""}></div>` : `<div class="tb-card${c.s === 1 || c.s === 2 ? " red" : ""} ${cls || ""}" ${data || ""}><span class="r">${rankName(c.r)}${SUITS[c.s]}&#xFE0E;</span><span class="s">${SUITS[c.s]}&#xFE0E;</span></div>`);

  const play = (ctx) => {
    style();
    const g = ctx.game, stage = ctx.stage, rule = GAMES[g.game];
    const me = (B.me && B.me.name ? String(B.me.name).trim().split(/\s+/)[0] : "") || "You";
    if (rule.grownUps && B.me && B.me.kids) { stage.innerHTML = `<div class="tb-setup"><h2>${esc(g.title)}</h2><p>This one isn't on Kids profiles.</p><button class="btn" id="ctBack">Back</button></div>`; $("#ctBack").onclick = ctx.quit; return; }
    stage.style.alignItems = "stretch";
    let keyHandler = null;
    const onKey = (e) => { if (!ctx.alive()) { document.removeEventListener("keydown", onKey, true); return; } if (keyHandler && keyHandler(e)) { e.preventDefault(); e.stopPropagation(); } };
    document.addEventListener("keydown", onKey, true);
    if (B.onLeave) B.onLeave(() => document.removeEventListener("keydown", onKey, true));
    const token = {};
    stage.tbToken = token;
    const later = (fn, ms) => setTimeout(() => { if (ctx.alive() && stage.isConnected && stage.tbToken === token) fn(); }, ms);

    const overlay = (title, lines, buttons) => {
      const box = document.createElement("div");
      box.className = "bg-over";
      box.innerHTML = `<div class="bg-card"><h2>${esc(title)}</h2>${lines.map((l) => `<p>${esc(l)}</p>`).join("")}<div class="acts">${buttons.map((b, i) => `<button class="btn${i === 0 ? " white" : ""}" data-i="${i}">${esc(b[0])}</button>`).join("")}</div></div>`;
      stage.appendChild(box);
      const saved = keyHandler;
      const close = () => { box.remove(); keyHandler = saved; };
      keyHandler = (e) => { if (e.key === "Escape") { close(); return true; } return false; };
      box.querySelectorAll("button").forEach((b) => { b.onclick = () => { close(); buttons[+b.dataset.i][1](); }; });
      setTimeout(() => { const b = box.querySelector("button"); if (b) b.focus(); }, 50);
    };

    // ---------- seats ----------
    let seatCount = rule.start || rule.max;
    const lobby = () => {
      keyHandler = null;
      const names = [me, ...range(seatCount - 1).map((i) => (seatCount === 2 ? "Glowfin" : `Glowfin ${i + 1}`))];
      stage.innerHTML = `<div class="tb-setup"><h2>${esc(g.title)}</h2><p class="dim">You sit at the bottom. Glowfin plays the other seats.</p>
        ${rule.min < rule.max ? `<div class="tb-step"><span>Seats</span><button class="btn small" data-a="-">−</button><b>${seatCount}</b><button class="btn small" data-a="+">+</button></div>` : ""}
        <p>${names.map(esc).join(" · ")}</p>
        <p class="dim">On the TV app, friends can join with their phones and hold their own cards.</p>
        <button class="btn white" data-a="go">Start</button><button class="btn" data-a="back">Back</button></div>`;
      stage.querySelectorAll("[data-a]").forEach((b) => {
        b.onclick = () => {
          const a = b.dataset.a;
          if (a === "-") seatCount = Math.max(rule.min, seatCount - 1);
          else if (a === "+") seatCount = Math.min(rule.max, seatCount + 1);
          else if (a === "go") return start(names);
          else return ctx.quit();
          lobby();
          const again = stage.querySelector(`[data-a="${a}"]`); if (again) again.focus();
        };
      });
      const first = stage.querySelector('[data-a="go"]'); if (first) first.focus();
    };

    // ---------- the table ----------
    const start = (names) => {
      const game = rule.make(names), n = names.length;
      let picked = [], row = 0, spot = 0, busy = false, done = false;
      const spotAt = (i, k) => { const a = Math.PI / 2 + (i * 2 * Math.PI) / n; return [50 + 41 * k * Math.cos(a), 50 + 40 * k * Math.sin(a)]; };
      const press = (id) => { if (game.press(0, id, picked.slice().sort((a, b) => a - b))) { picked = []; row = 0; spot = 0; draw(); } };
      const tap = (i) => {
        const t = game.turn(0);
        if (!t || !t.playable.includes(i)) return;
        picked = picked.includes(i) ? picked.filter((x) => x !== i) : t.pickMany ? [...picked, i] : [i];
        row = 0; spot = i;
        draw();
      };
      const openMenu = () => overlay(g.title, [], [["Keep playing", () => {}], ["New game", () => { stage.tbToken = {}; ctx.again(); }], ["Leave", ctx.quit]]);
      const draw = () => {
        const t = game.turn(0), hand = game.hand(0), c = game.center(), turnSeat = range(n).find((s) => game.turn(s));
        const buttons = t ? t.buttons : [];
        if (row === 1 && !buttons.length) row = 0;
        if (t && !t.playable.length && buttons.length) row = 1;
        spot = Math.max(0, Math.min(spot, (row === 0 ? hand.length : buttons.length) - 1));
        const seatsHtml = names.map((nm, i) => {
          const [x0, y] = spotAt(i, 1), x = Math.min(84, Math.max(16, x0)), rv = c.reveal && c.reveal.get(i);
          return `<div class="ct-seat${i === turnSeat ? " on" : ""}" style="--x:${x}%;--y:${y}%"><b>${esc(nm)}${i ? " ✦" : ""}</b><small>${esc(game.seatLine(i))}</small>${rv && i ? `<div class="rv">${rv.map((k) => cardHtml(k)).join("")}</div>` : ""}</div>`;
        }).join("");
        const trick = c.played ? [...c.played.entries()].map(([s, card]) => { const [x, y] = spotAt(s, 0.5); return `<div class="ct-trick" style="left:${x}%;top:${y}%">${cardHtml(card)}</div>`; }).join("") : "";
        const mid = `<div class="ct-mid">${game.message ? `<div class="msg">${esc(game.message)}</div>` : ""}
          ${(c.shared && c.shared.length) || c.deck >= 0 || c.hidden ? `<div class="ct-row">${c.deck >= 0 ? `<div class="ct-deck">${cardHtml(null)}<span>${c.deck} left</span></div>` : ""}${(c.shared || []).map((k) => cardHtml(k)).join("")}${range(c.hidden || 0).map(() => cardHtml(null)).join("")}</div>` : ""}
          ${c.melds && c.melds.length ? `<div class="ct-row">${c.melds.map((m) => `<div class="ct-meld" style="width:calc(var(--mw) * ${1 + (m.length - 1) * 0.4})">${m.map((k, j) => cardHtml(k, "", `style="left:calc(var(--mw) * ${j * 0.4})"`)).join("")}</div>`).join("")}</div>` : ""}
          ${c.label ? `<div class="lbl">${esc(c.label)}</div>` : ""}</div>`;
        const say = t ? t.prompt : turnSeat !== undefined ? `Waiting for ${names[turnSeat]}…` : "";
        const cards = hand.map((k, i) => cardHtml(k, `${picked.includes(i) ? "up" : ""}${t && !t.playable.includes(i) && t.playable.length ? " no" : ""}${row === 0 && spot === i && t ? " cur" : ""}`, `data-i="${i}"`)).join("");
        const btns = buttons.map((b, i) => { const ready = b.cards === 0 || (b.cards === -1 && picked.length) || b.cards === picked.length; return `<button class="btn small${ready ? " ready" : ""}${row === 1 && spot === i ? " cur" : ""}" data-b="${esc(b.id)}">${esc(b.label)}</button>`; }).join("");
        stage.innerHTML = `<div class="ct">
          <div class="ct-felt${n % 4 === 0 ? " sides" : ""}">${mid}${trick}${seatsHtml}</div>
          <div class="ct-hand"><div class="say${t ? "" : " dim"}">${esc(say)}</div><div class="ct-cards">${cards}</div>${btns ? `<div class="ct-btns">${btns}</div>` : ""}</div></div>`;
        stage.querySelectorAll("[data-i]").forEach((el) => { el.onclick = () => tap(+el.dataset.i); });
        stage.querySelectorAll("[data-b]").forEach((el) => { el.onclick = () => press(el.dataset.b); });
        ctx.setMenu(openMenu);
        tick();
      };
      // Glowfin's seats, the pause after a trick, and the end
      const tick = () => {
        if (busy || done) return;
        if (game.over) {
          done = true;
          const w = game.winners().map((s) => names[s]);
          overlay(w.length === 1 ? `${w[0]} wins!` : `${w.join(" and ")} win!`, game.results(), [["Play again", () => start(names)], ["Change seats", lobby], ["Leave", ctx.quit]]);
          return;
        }
        if (game.waiting) { busy = true; later(() => { busy = false; game.advance(); picked = []; draw(); }, game instanceof Blackjack ? 3000 : 1600); return; }
        const bot = range(n).find((s) => s > 0 && game.turn(s));
        if (bot !== undefined) {
          busy = true;
          later(() => { busy = false; const ch = game.glowfin(bot); if (ch) game.press(bot, ch[0], ch[1]); draw(); }, 750);
        }
      };
      keyHandler = (e) => {
        const t = game.turn(0), hand = game.hand(0), buttons = t ? t.buttons : [];
        const d = ({ ArrowLeft: [-1, 0], ArrowRight: [1, 0], ArrowUp: [0, -1], ArrowDown: [0, 1] })[e.key];
        if (d) {
          if (d[1]) { row = Math.max(t && !t.playable.length ? 1 : 0, Math.min(buttons.length ? 1 : 0, row + d[1])); spot = 0; }
          else spot += d[0];
          draw(); return true;
        }
        if (e.key === "Enter" || e.key === " ") {
          if (!t) return true;
          if (row === 0 && hand.length && t.playable.length) { tap(spot); if (!t.pickMany && buttons.length) { row = 1; spot = 0; draw(); } }
          else if (buttons[spot]) press(buttons[spot].id);
          return true;
        }
        if (e.key === "Escape") { openMenu(); return true; }
        return false;
      };
      draw();
    };
    lobby();
  };

  B.cardTable = { games: Object.keys(GAMES), play };
  // The rules on their own, for tests
  B.cardRules = { CrazyEights, GoFish, Blackjack };
})();
