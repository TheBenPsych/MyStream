/* Glowfin web: the Table games (the same as the app's Games > Table tab, ui/games/table/*.kt).
   Checkers, Chess, Four in a Row, Five Dice and Solitaire, drawn with plain page parts.
   Mouse, touch or keyboard (arrows + Enter, Esc for the menu). Play a friend on the same device, or Glowfin. */
"use strict";
(() => {
  const css = `
  .tb-setup{margin:auto;display:flex;flex-direction:column;gap:12px;align-items:center;text-align:center;max-width:460px;padding:16px}
  .tb-setup .lv{display:flex;gap:8px;flex-wrap:wrap;justify-content:center}.tb-setup h2,.tb-setup p{margin:0}.tb-setup .btn[data-a=go]{margin-top:8px}
  .tb-setup .lv .btn.on:not(:hover):not(:focus-visible){background:var(--raise);color:var(--aqua);box-shadow:inset 0 0 0 2px var(--aqua)}
  .tb-setup [data-a=go]{min-width:200px;justify-content:center}
  .tb-step{display:flex;align-items:center;justify-content:center;gap:12px}.tb-step b{min-width:28px;text-align:center;font-size:20px}
  `;
  let styled = false;
  const style = () => { if (styled) return; styled = true; const s = document.createElement("style"); s.textContent = css; document.head.appendChild(s); };
  const pick = (a) => a[Math.floor(Math.random() * a.length)];
  const shuffle = (a) => { for (let i = a.length - 1; i > 0; i--) { const j = Math.floor(Math.random() * (i + 1)); [a[i], a[j]] = [a[j], a[i]]; } return a; };

  // ======================================================= rules (ports of the app's Kotlin engines)

  // ---------- Checkers (American rules; player 1 at the bottom moves first; 1/2 = p1 piece/king, -1/-2 = p2) ----------
  class Checkers {
    constructor(b, turn, quiet) {
      this.board = b || Array.from({ length: 64 }, (_, sq) => (!Checkers.dark(sq) ? 0 : (sq >> 3) <= 2 ? -1 : (sq >> 3) >= 5 ? 1 : 0));
      this.turn = turn || 1; this.quiet = quiet || 0;
    }
    static dark(sq) { return ((sq >> 3) + (sq & 7)) % 2 === 1; }
    copy() { return new Checkers(this.board.slice(), this.turn, this.quiet); }
    sign(p) { return p === 1 ? 1 : -1; }
    dirs(piece) { return piece === 1 ? [[-1, -1], [-1, 1]] : piece === -1 ? [[1, -1], [1, 1]] : [[-1, -1], [-1, 1], [1, -1], [1, 1]]; }
    moves(player) {
      const s = this.sign(player || this.turn), jumps = [], steps = [], b = this.board;
      for (let sq = 0; sq < 64; sq++) {
        if (b[sq] * s <= 0) continue;
        this.jumpsFrom(sq, b[sq], b.slice(), [sq], [], jumps);
        for (const [dr, dc] of this.dirs(b[sq])) {
          const r = (sq >> 3) + dr, c = (sq & 7) + dc;
          if (r >= 0 && r < 8 && c >= 0 && c < 8 && b[r * 8 + c] === 0) steps.push({ path: [sq, r * 8 + c], jumped: [] });
        }
      }
      return jumps.length ? jumps : steps;
    }
    jumpsFrom(sq, piece, b, path, jumped, out) {
      let any = false;
      for (const [dr, dc] of this.dirs(piece)) {
        const r = sq >> 3, c = sq & 7, lr = r + 2 * dr, lc = c + 2 * dc;
        if (lr < 0 || lr > 7 || lc < 0 || lc > 7) continue;
        const mid = (r + dr) * 8 + c + dc, land = lr * 8 + lc;
        if (b[mid] * piece >= 0 || b[land] !== 0) continue;
        any = true;
        const nb = b.slice(); nb[sq] = 0; nb[mid] = 0;
        const crowned = (piece === 1 && lr === 0) || (piece === -1 && lr === 7);
        nb[land] = crowned ? piece * 2 : piece;
        if (crowned) out.push({ path: [...path, land], jumped: [...jumped, mid] });
        else this.jumpsFrom(land, piece, nb, [...path, land], [...jumped, mid], out);
      }
      if (!any && jumped.length) out.push({ path, jumped });
    }
    play(m) {
      const b = this.board, from = m.path[0], to = m.path[m.path.length - 1], piece = b[from];
      b[from] = 0; m.jumped.forEach((j) => { b[j] = 0; });
      const row = to >> 3;
      b[to] = (piece === 1 && row === 0) || (piece === -1 && row === 7) ? piece * 2 : piece;
      this.quiet = m.jumped.length ? 0 : this.quiet + 1;
      this.turn = 3 - this.turn;
    }
    result() { return !this.moves(this.turn).length ? 3 - this.turn : this.quiet >= 80 ? 3 : 0; }
    count(p) { const s = this.sign(p); return this.board.filter((v) => v * s > 0).length; }
    score(player) {
      let v = 0;
      this.board.forEach((p, sq) => { if (!p) return; const row = sq >> 3; const w = p === 1 ? 100 + (7 - row) * 3 : p === -1 ? 100 + row * 3 : 165; v += p > 0 ? w : -w; });
      return player === 1 ? v : -v;
    }
    bestMove(level) {
      const all = this.moves();
      if (!all.length) return null;
      if (all.length === 1) return all[0];
      if (level <= 1 && Math.random() < 1 / 3) return pick(all);
      const depth = level === 1 ? 2 : level === 2 ? 4 : 6;
      let best = -Infinity, picks = [];
      for (const m of shuffle(all.slice())) {
        const n = this.copy(); n.play(m);
        const v = -n.search(depth - 1, -1e6, 1e6);
        if (v > best) { best = v; picks = [m]; } else if (v === best) picks.push(m);
      }
      return picks[0] || all[0];
    }
    search(depth, alpha, beta) {
      const all = this.moves();
      if (!all.length) return -100000 - depth;
      if (depth <= 0) return this.score(this.turn);
      for (const m of all) {
        const n = this.copy(); n.play(m);
        const v = -n.search(depth - 1, -beta, -alpha);
        if (v >= beta) return v;
        if (v > alpha) alpha = v;
      }
      return alpha;
    }
  }

  // ---------- Chess (full rules; row 0 = black's back row; white positive: 1 P 2 N 3 B 4 R 5 Q 6 K) ----------
  const KN = [[-2, -1], [-2, 1], [-1, -2], [-1, 2], [1, -2], [1, 2], [2, -1], [2, 1]];
  const KG = [[-1, -1], [-1, 0], [-1, 1], [0, -1], [0, 1], [1, -1], [1, 0], [1, 1]];
  const DIAG = [[-1, -1], [-1, 1], [1, -1], [1, 1]], STR = [[-1, 0], [1, 0], [0, -1], [0, 1]];
  const VAL = [0, 100, 320, 330, 500, 900, 0];
  const from = (m) => m & 63, to = (m) => (m >>> 6) & 63, promo = (m) => (m >>> 12) & 15;
  class Chess {
    constructor() {
      const back = [4, 2, 3, 5, 6, 3, 2, 4];
      this.board = Array.from({ length: 64 }, (_, sq) => { const r = sq >> 3, c = sq & 7; return r === 0 ? -back[c] : r === 1 ? -1 : r === 6 ? 1 : r === 7 ? back[c] : 0; });
      this.side = 1; this.castle = 15; this.ep = -1; this.half = 0; this.undos = []; this.played = []; this.seen = {};
      this.seen[this.key()] = 1;
    }
    copy() { const c = new Chess(); c.board = this.board.slice(); c.side = this.side; c.castle = this.castle; c.ep = this.ep; c.half = this.half; c.seen = Object.assign({}, this.seen); return c; }
    key() { return this.board.join(",") + "|" + this.side + "|" + this.castle + "|" + this.ep; }
    legalMoves() { const out = []; this.pseudo(out); const me = this.side; return out.filter((m) => { this.make(m); const ok = !this.attacked(this.kingOf(me), -me); this.unmake(); return ok; }); }
    pseudo(out) {
      const s = this.side, b = this.board;
      for (let sq = 0; sq < 64; sq++) {
        const p = b[sq]; if (p * s <= 0) continue;
        const r = sq >> 3, c = sq & 7;
        switch (Math.abs(p)) {
          case 1: this.pawn(sq, r, c, s, out); break;
          case 2: for (const [dr, dc] of KN) this.add(sq, r + dr, c + dc, s, out); break;
          case 3: this.slide(sq, r, c, s, DIAG, out); break;
          case 4: this.slide(sq, r, c, s, STR, out); break;
          case 5: this.slide(sq, r, c, s, DIAG, out); this.slide(sq, r, c, s, STR, out); break;
          case 6: for (const [dr, dc] of KG) this.add(sq, r + dr, c + dc, s, out); this.castles(sq, s, out); break;
        }
      }
    }
    add(f, r, c, s, out) { if (r < 0 || r > 7 || c < 0 || c > 7) return; const t = r * 8 + c; if (this.board[t] * s > 0) return; out.push(f | (t << 6)); }
    slide(f, r0, c0, s, dirs, out) {
      for (const [dr, dc] of dirs) {
        let r = r0 + dr, c = c0 + dc;
        while (r >= 0 && r < 8 && c >= 0 && c < 8) { const t = r * 8 + c, v = this.board[t]; if (v * s > 0) break; out.push(f | (t << 6)); if (v) break; r += dr; c += dc; }
      }
    }
    pawn(sq, r, c, s, out) {
      const b = this.board, dir = s === 1 ? -1 : 1, startRow = s === 1 ? 6 : 1, last = s === 1 ? 0 : 7, one = r + dir;
      if (one < 0 || one > 7) return;
      const push = (t, flag = 0) => { if ((t >> 3) === last) for (const pr of [5, 2, 4, 3]) out.push(sq | (t << 6) | (pr << 12) | (flag << 16)); else out.push(sq | (t << 6) | (flag << 16)); };
      if (b[one * 8 + c] === 0) { push(one * 8 + c); const two = r + 2 * dir; if (r === startRow && b[two * 8 + c] === 0) out.push(sq | ((two * 8 + c) << 6) | (4 << 16)); }
      for (const dc of [-1, 1]) { const cc = c + dc; if (cc < 0 || cc > 7) continue; const t = one * 8 + cc; if (b[t] * s < 0) push(t); if (t === this.ep) out.push(sq | (t << 6) | (1 << 16)); }
    }
    castles(sq, s, out) {
      const row = s === 1 ? 7 : 0, b = this.board;
      if (sq !== row * 8 + 4 || this.attacked(sq, -s)) return;
      const sb = s === 1 ? 1 : 4, lb = s === 1 ? 2 : 8, o = row * 8;
      if (this.castle & sb && !b[o + 5] && !b[o + 6] && b[o + 7] === 4 * s && !this.attacked(o + 5, -s) && !this.attacked(o + 6, -s)) out.push(sq | ((o + 6) << 6) | (2 << 16));
      if (this.castle & lb && !b[o + 3] && !b[o + 2] && !b[o + 1] && b[o] === 4 * s && !this.attacked(o + 3, -s) && !this.attacked(o + 2, -s)) out.push(sq | ((o + 2) << 6) | (2 << 16));
    }
    attacked(sq, by) {
      if (sq < 0) return false;
      const b = this.board, r = sq >> 3, c = sq & 7, pr = by === 1 ? r + 1 : r - 1;
      if (pr >= 0 && pr < 8) { if (c > 0 && b[pr * 8 + c - 1] === by) return true; if (c < 7 && b[pr * 8 + c + 1] === by) return true; }
      for (const [dr, dc] of KN) { const rr = r + dr, cc = c + dc; if (rr >= 0 && rr < 8 && cc >= 0 && cc < 8 && b[rr * 8 + cc] === 2 * by) return true; }
      for (const [dr, dc] of KG) { const rr = r + dr, cc = c + dc; if (rr >= 0 && rr < 8 && cc >= 0 && cc < 8 && b[rr * 8 + cc] === 6 * by) return true; }
      const ray = (dr, dc, kind) => { let rr = r + dr, cc = c + dc; while (rr >= 0 && rr < 8 && cc >= 0 && cc < 8) { const p = b[rr * 8 + cc]; if (p) return p === kind * by || p === 5 * by; rr += dr; cc += dc; } return false; };
      for (const [dr, dc] of DIAG) if (ray(dr, dc, 3)) return true;
      for (const [dr, dc] of STR) if (ray(dr, dc, 4)) return true;
      return false;
    }
    kingOf(s) { return this.board.indexOf(6 * s); }
    inCheck() { return this.attacked(this.kingOf(this.side), -this.side); }
    make(m) {
      const b = this.board, f = from(m), t = to(m), flag = m >>> 16, moved = b[f];
      let captured = b[t];
      b[f] = 0;
      if (flag & 1) { const cs = (f >> 3) * 8 + (t & 7); captured = b[cs]; b[cs] = 0; }
      this.undos.push({ m, moved, captured, castle: this.castle, ep: this.ep, half: this.half });
      const pr = promo(m);
      b[t] = pr ? pr * this.side : moved;
      if (flag & 2) { const row = t >> 3; if ((t & 7) === 6) { b[row * 8 + 5] = b[row * 8 + 7]; b[row * 8 + 7] = 0; } else { b[row * 8 + 3] = b[row * 8]; b[row * 8] = 0; } }
      for (const sq of [f, t]) this.castle &= sq === 60 ? ~3 : sq === 63 ? ~1 : sq === 56 ? ~2 : sq === 4 ? ~12 : sq === 7 ? ~4 : sq === 0 ? ~8 : 15;
      this.ep = flag & 4 ? (f + t) / 2 : -1;
      this.half = Math.abs(moved) === 1 || captured ? 0 : this.half + 1;
      this.side = -this.side;
    }
    unmake() {
      const u = this.undos.pop(), b = this.board, f = from(u.m), t = to(u.m), flag = u.m >>> 16;
      this.side = -this.side;
      b[f] = u.moved;
      if (flag & 1) { b[t] = 0; b[(f >> 3) * 8 + (t & 7)] = u.captured; } else b[t] = u.captured;
      if (flag & 2) { const row = t >> 3; if ((t & 7) === 6) { b[row * 8 + 7] = b[row * 8 + 5]; b[row * 8 + 5] = 0; } else { b[row * 8] = b[row * 8 + 3]; b[row * 8 + 3] = 0; } }
      this.castle = u.castle; this.ep = u.ep; this.half = u.half;
    }
    play(m) { this.make(m); this.played.push(m); const k = this.key(); this.seen[k] = (this.seen[k] || 0) + 1; }
    takeBack() { if (!this.played.length || !this.undos.length) return false; const k = this.key(); this.seen[k] = (this.seen[k] || 1) - 1; this.unmake(); this.played.pop(); return true; }
    state() {
      const ms = this.legalMoves();
      if (!ms.length) return this.inCheck() ? "CHECKMATE" : "STALEMATE";
      if (this.half >= 100) return "FIFTY";
      if ((this.seen[this.key()] || 0) >= 3) return "REPEAT";
      const left = this.board.filter((p) => p && Math.abs(p) !== 6);
      if (!left.length || (left.length === 1 && [2, 3].includes(Math.abs(left[0])))) return "MATERIAL";
      return "PLAYING";
    }
    bestMove(level) {
      const all = this.legalMoves();
      if (!all.length) return null;
      if (all.length === 1) return all[0];
      const depth = level === 1 ? 1 : level === 2 ? 2 : 3;
      this.nodes = 0;
      const scored = shuffle(all.slice()).map((m) => { this.make(m); const v = -this.search(depth - 1, -1e6, 1e6); this.unmake(); return [m, v]; });
      const top = Math.max(...scored.map((x) => x[1]));
      const slack = level <= 1 ? 110 : 0;
      return pick(scored.filter((x) => x[1] >= top - slack))[0];
    }
    order(list) { const b = this.board; return list.sort((x, y) => (Math.abs(b[to(y)]) * 10 - Math.abs(b[from(y)])) - (Math.abs(b[to(x)]) * 10 - Math.abs(b[from(x)]))); }
    search(depth, alpha, beta) {
      this.nodes++;
      if (depth <= 0 || this.nodes > 60000) return this.quiet(alpha, beta, 4);
      const list = []; this.pseudo(list); this.order(list);
      let any = false; const me = this.side;
      for (const m of list) {
        this.make(m);
        if (this.attacked(this.kingOf(me), -me)) { this.unmake(); continue; }
        any = true;
        const v = -this.search(depth - 1, -beta, -alpha);
        this.unmake();
        if (v >= beta) return v;
        if (v > alpha) alpha = v;
      }
      if (!any) return this.attacked(this.kingOf(me), -me) ? -90000 - depth : 0;
      return alpha;
    }
    quiet(alpha, beta, left) {
      this.nodes++;
      const stand = this.eval();
      if (stand >= beta || left <= 0) return stand;
      if (stand > alpha) alpha = stand;
      const list = []; this.pseudo(list);
      const caps = this.order(list.filter((m) => this.board[to(m)] !== 0));
      const me = this.side;
      for (const m of caps) {
        this.make(m);
        if (this.attacked(this.kingOf(me), -me)) { this.unmake(); continue; }
        const v = -this.quiet(-beta, -alpha, left - 1);
        this.unmake();
        if (v >= beta) return v;
        if (v > alpha) alpha = v;
      }
      return alpha;
    }
    eval() {
      let v = 0;
      for (let sq = 0; sq < 64; sq++) {
        const p = this.board[sq]; if (!p) continue;
        const r = sq >> 3, c = sq & 7, centre = 3 - Math.floor(Math.min(Math.abs(2 * r - 7), Math.abs(2 * c - 7)) / 2);
        const a = Math.abs(p);
        const bonus = a === 1 ? (p > 0 ? 6 - r : r - 1) * 6 + (c >= 2 && c <= 5 ? 4 : 0) : a === 2 || a === 3 ? centre * 6 : a === 5 ? centre * 2 : 0;
        v += (p > 0 ? 1 : -1) * (VAL[a] + bonus);
      }
      return v * this.side;
    }
  }
  const sqName = (sq) => "abcdefgh"[sq & 7] + (8 - (sq >> 3));

  // ---------- Four in a Row (7 x 6, cells row by row from the top) ----------
  const LINES = [[0, 1], [1, 0], [1, 1], [1, -1]], ORDER = [3, 2, 4, 1, 5, 0, 6], WINDOW = [0, 1, 6, 40, 0];
  class FourRow {
    constructor(cells, turn) { this.cells = cells || new Array(42).fill(0); this.turn = turn || 1; }
    copy() { return new FourRow(this.cells.slice(), this.turn); }
    canDrop(c) { return c >= 0 && c < 7 && this.cells[c] === 0; }
    drop(c) { if (!this.canDrop(c)) return -1; for (let r = 5; r >= 0; r--) if (!this.cells[r * 7 + c]) { this.cells[r * 7 + c] = this.turn; this.turn = 3 - this.turn; return r * 7 + c; } return -1; }
    winLine() {
      for (let r = 0; r < 6; r++) for (let c = 0; c < 7; c++) {
        const p = this.cells[r * 7 + c]; if (!p) continue;
        for (const [dr, dc] of LINES) {
          const line = [0, 1, 2, 3].map((i) => [r + dr * i, c + dc * i]);
          if (line.every(([rr, cc]) => rr >= 0 && rr < 6 && cc >= 0 && cc < 7 && this.cells[rr * 7 + cc] === p)) return line.map(([rr, cc]) => rr * 7 + cc);
        }
      }
      return null;
    }
    result() { const w = this.winLine(); if (w) return this.cells[w[0]]; return [0, 1, 2, 3, 4, 5, 6].some((c) => this.canDrop(c)) ? 0 : 3; }
    bestColumn(level) {
      const open = [0, 1, 2, 3, 4, 5, 6].filter((c) => this.canDrop(c));
      if (!open.length) return -1;
      const depth = level === 1 ? 2 : level === 2 ? 4 : 6;
      if (level <= 1 && Math.random() < 0.25) return pick(open);
      let best = -Infinity, picks = [];
      for (const c of open.sort((a, b) => Math.abs(a - 3) - Math.abs(b - 3))) {
        const n = this.copy(); n.drop(c);
        const v = -n.search(depth - 1, -1e6, 1e6);
        if (v > best) { best = v; picks = [c]; } else if (v === best) picks.push(c);
      }
      return level <= 1 ? pick(picks) : picks[0];
    }
    search(depth, alpha, beta) {
      const res = this.result();
      if (res === 1 || res === 2) return -100000 - depth;
      if (res === 3) return 0;
      if (depth <= 0) return this.score(this.turn);
      for (const c of ORDER) {
        if (!this.canDrop(c)) continue;
        const n = this.copy(); n.drop(c);
        const v = -n.search(depth - 1, -beta, -alpha);
        if (v >= beta) return v;
        if (v > alpha) alpha = v;
      }
      return alpha;
    }
    score(me) {
      let v = 0;
      for (let r = 0; r < 6; r++) { const p = this.cells[r * 7 + 3]; v += p === me ? 4 : p ? -4 : 0; }
      for (let r = 0; r < 6; r++) for (let c = 0; c < 7; c++) for (const [dr, dc] of LINES) {
        let mine = 0, theirs = 0, ok = true;
        for (let i = 0; i < 4; i++) { const rr = r + dr * i, cc = c + dc * i; if (rr < 0 || rr > 5 || cc < 0 || cc > 6) { ok = false; break; } const p = this.cells[rr * 7 + cc]; if (p === me) mine++; else if (p) theirs++; }
        if (!ok || (mine && theirs)) continue;
        v += WINDOW[mine] - WINDOW[theirs];
      }
      return v;
    }
  }

  // ---------- Five Dice ----------
  const BOXES = [
    ["Ones", 1], ["Twos", 2], ["Threes", 3], ["Fours", 4], ["Fives", 5], ["Sixes", 6],
    ["Three alike", "3K"], ["Four alike", "4K"], ["Full house", "FH"], ["Small run", "SR"], ["Big run", "BR"], ["Five alike", "5K"], ["Chance", "CH"],
  ];
  const boxScore = (i, dice) => {
    const counts = [0, 0, 0, 0, 0, 0, 0]; dice.forEach((d) => counts[d]++);
    const sum = dice.reduce((a, b) => a + b, 0), k = BOXES[i][1];
    const run = (n) => { for (let s = 1; s <= 7 - n; s++) { let ok = true; for (let x = s; x < s + n; x++) if (!counts[x]) ok = false; if (ok) return true; } return false; };
    if (typeof k === "number") return counts[k] * k;
    return k === "3K" ? (counts.some((c) => c >= 3) ? sum : 0) : k === "4K" ? (counts.some((c) => c >= 4) ? sum : 0) : k === "FH" ? (counts.includes(3) && counts.includes(2) ? 25 : 0)
      : k === "SR" ? (run(4) ? 30 : 0) : k === "BR" ? (run(5) ? 40 : 0) : k === "5K" ? (counts.includes(5) ? 50 : 0) : sum;
  };
  const upper = (p) => p.sheet.slice(0, 6).reduce((a, b) => a + (b || 0), 0);
  const total = (p) => p.sheet.reduce((a, b) => a + (b || 0), 0) + (upper(p) >= 63 ? 35 : 0);
  const done = (p) => p.sheet.every((v) => v !== null);
  class FiveDice {
    constructor(players) { this.players = players.map((x) => ({ ...x, sheet: new Array(13).fill(null) })); this.dice = [1, 1, 1, 1, 1]; this.held = [false, false, false, false, false]; this.rolls = 0; this.current = 0; }
    get player() { return this.players[this.current]; }
    get over() { return this.players.every(done); }
    canRoll() { return this.rolls < 3 && !this.over; }
    roll() { if (!this.canRoll()) return; for (let i = 0; i < 5; i++) if (this.rolls === 0 || !this.held[i]) this.dice[i] = 1 + Math.floor(Math.random() * 6); this.rolls++; }
    toggle(i) { if (this.rolls >= 1 && this.rolls <= 2) this.held[i] = !this.held[i]; }
    canScore(i) { return this.rolls > 0 && this.player.sheet[i] === null; }
    score(i) {
      if (!this.canScore(i)) return false;
      this.player.sheet[i] = boxScore(i, this.dice); this.rolls = 0; this.held = [false, false, false, false, false];
      if (!this.over) do { this.current = (this.current + 1) % this.players.length; } while (done(this.players[this.current]));
      return true;
    }
    glowfinHolds() {
      const counts = [0, 0, 0, 0, 0, 0, 0]; this.dice.forEach((d) => counts[d]++);
      const open = (i) => this.player.sheet[i] === null;
      const has = new Set(this.dice);
      const start = [1, 2, 3].find((s) => [0, 1, 2, 3].every((x) => has.has(s + x)));
      if (start && (open(10) || open(9))) { const want = new Set([0, 1, 2, 3].map((x) => start + x)); return this.dice.map((d) => (want.has(d) ? (want.delete(d), true) : false)); }
      let face = 6; for (let f = 6; f >= 1; f--) if (counts[f] * 10 + f > counts[face] * 10 + face) face = f;
      return this.dice.map((d) => d === face);
    }
    glowfinBox() {
      let best = -1, bestV = -Infinity;
      for (let i = 0; i < 13; i++) {
        if (this.player.sheet[i] !== null) continue;
        const s = boxScore(i, this.dice);
        const v = i < 6 ? s * 1.6 - (i + 1) * 2 : i === 12 ? s * 0.55 : i === 11 && s === 0 ? -8 : s === 0 ? -2 - (i + 6) * 0.1 : s;
        if (v > bestV) { bestV = v; best = i; }
      }
      return best;
    }
  }

  // ---------- Solitaire (Klondike, turn one) ----------
  const SUITS = ["♣", "♦", "♥", "♠"];
  const rankName = (r) => ({ 1: "A", 11: "J", 12: "Q", 13: "K" })[r] || String(r);
  const isRed = (c) => c.s === 1 || c.s === 2;
  class Solitaire {
    constructor() {
      const deck = shuffle([0, 1, 2, 3].flatMap((s) => Array.from({ length: 13 }, (_, i) => ({ r: i + 1, s }))));
      this.columns = Array.from({ length: 7 }, () => []); this.hidden = new Array(7).fill(0);
      for (let c = 0; c < 7; c++) { for (let i = 0; i <= c; i++) this.columns[c].push(deck.pop()); this.hidden[c] = c; }
      this.stock = deck; this.waste = []; this.homes = [[], [], [], []]; this.moves = 0; this.history = [];
    }
    save() { this.history.push(JSON.stringify([this.stock, this.waste, this.homes, this.columns, this.hidden])); if (this.history.length > 200) this.history.shift(); }
    undo() { const s = this.history.pop(); if (!s) return; [this.stock, this.waste, this.homes, this.columns, this.hidden] = JSON.parse(s); this.moves++; }
    draw() { if (!this.stock.length && !this.waste.length) return; this.save(); if (!this.stock.length) { this.stock = this.waste.reverse(); this.waste = []; } else this.waste.push(this.stock.pop()); this.moves++; }
    pickUp(p, i) {
      if (p.k === "w") return this.waste.length ? [this.waste[this.waste.length - 1]] : [];
      if (p.k === "h") { const h = this.homes[p.i]; return h.length ? [h[h.length - 1]] : []; }
      const col = this.columns[p.i], idx = i == null || i < 0 ? col.length - 1 : i;
      return idx < this.hidden[p.i] || idx < 0 || idx >= col.length ? [] : col.slice(idx);
    }
    canPlace(cards, p) {
      const f = cards[0]; if (!f) return false;
      if (p.k === "h") { if (cards.length !== 1) return false; const h = this.homes[p.i], t = h[h.length - 1]; return t ? t.s === f.s && f.r === t.r + 1 : f.r === 1; }
      if (p.k === "c") { const col = this.columns[p.i], t = col[col.length - 1]; return t ? isRed(t) !== isRed(f) && f.r === t.r - 1 : f.r === 13; }
      return false;
    }
    move(p, i, dest) {
      if (p.k === dest.k && p.i === dest.i) return false;
      const cards = this.pickUp(p, i);
      if (!this.canPlace(cards, dest)) return false;
      this.save();
      if (p.k === "w") this.waste.pop();
      else if (p.k === "h") this.homes[p.i].pop();
      else { const col = this.columns[p.i]; col.splice(col.length - cards.length); if (this.hidden[p.i] >= col.length && col.length) this.hidden[p.i] = col.length - 1; if (!col.length) this.hidden[p.i] = 0; }
      (dest.k === "h" ? this.homes[dest.i] : this.columns[dest.i]).push(...cards);
      this.moves++;
      return true;
    }
    sendHome(p, i) { if (this.pickUp(p, i).length !== 1) return false; for (let h = 0; h < 4; h++) if (this.move(p, i, { k: "h", i: h })) return true; return false; }
    won() { return this.homes.every((h) => h.length === 13); }
    canFinish() { return !this.won() && !this.stock.length && !this.waste.length && this.hidden.every((h) => h === 0); }
    finishStep() { for (let c = 0; c < 7; c++) if (this.columns[c].length && this.sendHome({ k: "c", i: c })) return true; return false; }
  }

  // ======================================================= screens

  // How the boards look (the app's BoardLook.kt): every board is one drawing, with something to press over each square
  const CHESS = [null,
    '<circle cx="50" cy="30" r="12.5"/><path d="M38 44H62L58 50C59 62 64 68 70 76H30C36 68 41 62 42 50Z"/><rect x="25" y="78" width="50" height="11" rx="4"/>',
    '<path d="M37 12L45 20C62 20 74 34 74 56C74 65 72 71 71 76H33C33 62 47 57 48 46C42 50 37 50 33 55L25 58L19 50C24 42 27 34 33 27Z"/><rect x="24" y="78" width="52" height="11" rx="4"/>',
    '<circle cx="50" cy="12.5" r="5"/><path d="M50 18C64 28 67 40 60 50H40C33 40 36 28 50 18Z"/><path d="M37 53H63L59 59C60 67 65 71 70 76H30C35 71 40 67 41 59Z"/><rect x="24" y="78" width="52" height="11" rx="4"/>',
    '<path d="M28 16H38V24H45V16H55V24H62V16H72V36L64 43V66L71 76H29L36 66V43L28 36Z"/><rect x="24" y="78" width="52" height="11" rx="4"/>',
    '<circle cx="24" cy="25" r="5"/><circle cx="41" cy="17" r="5"/><circle cx="59" cy="17" r="5"/><circle cx="76" cy="25" r="5"/><path d="M25 30L36 42L41 23L50 41L59 23L64 42L75 30L66 57H34Z"/><path d="M35 60H65L62 66C63 70 67 73 71 76H29C33 73 37 70 38 66Z"/><rect x="23" y="78" width="54" height="11" rx="4"/>',
    '<path d="M46.5 6H53.5V12H60V19H53.5V27H46.5V19H40V12H46.5Z"/><path d="M50 31C56 24 76 25 75 40C74 49 67 53 66 58H34C33 53 26 49 25 40C24 25 44 24 50 31Z"/><path d="M34 61H66L63 67C64 71 67 73 71 76H29C33 73 36 71 37 67Z"/><rect x="23" y="78" width="54" height="11" rx="4"/>',
  ];
  const CHESS_NAMES = ["", "pawn", "knight", "bishop", "rook", "queen", "king"];
  const LIGHTS = `<defs><linearGradient id="tbw" x2="1"><stop offset="0" stop-color="#d9c4ff"/><stop offset=".45" stop-color="#eef0ff"/><stop offset="1" stop-color="#b9f3f3"/></linearGradient><linearGradient id="tbk" x2="1"><stop offset="0" stop-color="#1a1138"/><stop offset="1" stop-color="#0c1230"/></linearGradient><linearGradient id="tbf" x2="1"><stop offset="0" stop-color="#3d2f9c"/><stop offset="1" stop-color="#27549f"/></linearGradient></defs>`;
  const chessPiece = (p) => { const w = p > 0, k = Math.abs(p); return `<g transform="translate(5 3) scale(.9)" fill="url(#${w ? "tbw" : "tbk"})" stroke="${w ? "#565fae" : "#c39bff"}" stroke-width="${w ? 2.4 : 5}" stroke-linejoin="round" paint-order="stroke">${CHESS[k]}${k === 2 ? `<circle cx="42" cy="32" r="3" fill="${w ? "#3a3f7d" : "#dfe3ff"}" stroke="none"/>` : ""}</g>`; };
  const checkersPiece = (p) => { const a = p > 0; return `<circle cx="50" cy="56" r="38.3" fill="${a ? "#1b6f86" : "#4a1d86"}"/><circle cx="50" cy="47.7" r="38.3" fill="${a ? "#58e6e0" : "#a964f5"}"/><circle cx="50" cy="47.7" r="26" fill="none" stroke="${a ? "#249aa6" : "#6c2cc0"}" stroke-width="4.6"/>${Math.abs(p) === 2 ? '<path transform="translate(50 50) scale(1.66)" d="M-9 6L-11 -7L-4.5 -1L0 -10L4.5 -1L11 -7L9 6Z" fill="#fff"/>' : ""}`; };
  const disc = (who, x, y, r) => `<circle cx="${x}" cy="${y}" r="${r}" fill="${who === 1 ? "#58e6e0" : "#a964f5"}"/><circle cx="${x}" cy="${y}" r="${(r * 0.61).toFixed(1)}" fill="none" stroke="${who === 1 ? "#249aa6" : "#6c2cc0"}" stroke-width="5.9"/>`;
  /** An 8 x 8 board. o = { last, goes, picked, cursor, check } */
  const squares = (board, piece, o, label) => {
    const xy = (sq) => [(sq & 7) * 100, (sq >> 3) * 100];
    const ring = (sq, cls) => { const [x, y] = xy(sq); return `<rect class="${cls}" x="${x + 3.4}" y="${y + 3.4}" width="93.2" height="93.2" rx="10"/>`; };
    return `<svg viewBox="0 0 800 800" role="img" aria-label="${label}">${LIGHTS}<clipPath id="tbc"><rect width="800" height="800" rx="16"/></clipPath><g clip-path="url(#tbc)">${board.map((_, sq) => { const [x, y] = xy(sq); return `<rect x="${x}" y="${y}" width="101" height="101" fill="${sq === o.check ? "#dc2f5b" : o.last.includes(sq) ? "#2f93b8" : ((sq >> 3) + (sq & 7)) % 2 ? "#3a4585" : "#7684c4"}"/>`; }).join("")}</g>${board.map((p, sq) => (p ? `<g transform="translate(${xy(sq).join(" ")})">${piece(p)}</g>` : "")).join("")}${o.goes.map((sq) => { const [x, y] = xy(sq); return `<circle cx="${x + 50}" cy="${y + 50}" r="15" fill="#f4f5f9" opacity=".88"/>`; }).join("")}${o.picked >= 0 ? ring(o.picked, "tb-ring") : ""}${o.cursor >= 0 ? ring(o.cursor, "tb-ring here") : ""}</svg><div class="tb-taps">${board.map((_, sq) => `<i data-sq="${sq}"></i>`).join("")}</div>`;
  };
  // Aqua goes first, and purple sits across from it, the same as the pieces
  const SEAT = [0, 5];

  B.bgTable = (ctx) => {
    style();
    // Crazy Eights, Go Fish and Blackjack live in js/bcards.js
    if (B.cardTable && B.cardTable.games.includes(ctx.game.game)) return B.cardTable.play(ctx);
    // One more roll, Don't wake the bear, Back to the TV and Ten days on the island live in js/bremote.js
    if (B.oneRemote && B.oneRemote.games.includes(ctx.game.game)) return B.oneRemote.play(ctx);
    const { at, words, page, win } = B.glook;
    const g = ctx.game, stage = ctx.stage;
    stage.style.alignItems = "stretch";
    let keyHandler = null;
    const onKey = (e) => { if (!ctx.alive()) { document.removeEventListener("keydown", onKey, true); return; } if (keyHandler && keyHandler(e)) { e.preventDefault(); e.stopPropagation(); } };
    document.addEventListener("keydown", onKey, true);
    if (B.onLeave) B.onLeave(() => document.removeEventListener("keydown", onKey, true));
    const dir = (e) => ({ ArrowLeft: [-1, 0], ArrowRight: [1, 0], ArrowUp: [0, -1], ArrowDown: [0, 1] })[e.key];
    const ok = (e) => e.key === "Enter" || e.key === " ";

    // A card over the game: the menu or the end of the game
    const overlay = (title, lines, buttons) => {
      const box = document.createElement("div");
      box.className = "bg-over";
      box.innerHTML = `<div class="bg-card"><h2>${esc(title)}</h2>${lines.map((l) => `<p>${esc(l)}</p>`).join("")}<div class="acts">${buttons.map((b, i) => `<button class="btn${i === 0 ? " white" : ""}" data-i="${i}">${esc(b[0])}</button>`).join("")}</div></div>`;
      stage.appendChild(box);
      const saved = keyHandler;
      keyHandler = (e) => { if (e.key === "Escape") { close(); return true; } return false; };
      const close = () => { box.remove(); keyHandler = saved; };
      box.querySelectorAll("button").forEach((b) => { b.onclick = () => { close(); buttons[+b.dataset.i][1](); }; });
      setTimeout(() => { const b = box.querySelector("button"); if (b) b.focus(); }, 50);
      return close;
    };
    // Playing again keeps the same people
    let again = () => ctx.again();
    const noMenu = () => { const box = $("#bgScore"); if (box) box.innerHTML = ""; };
    const change = () => { token = {}; noMenu(); setup(go2); };
    let go2 = null;
    const menu = (title, extra) => overlay(title, [], [["Keep playing", () => {}], ...(extra || []), ["New game", () => again()], ...(g.versus ? [["Change players", change]] : []), ["Leave", ctx.quit]]);
    const small = () => !matchMedia("(orientation: landscape) and (min-height: 520px)").matches;

    // ---------- who's playing ----------
    const setup = (start) => {
      go2 = start; keyHandler = null;
      if (!g.versus) return start({ people: 1, glowfin: 0, level: 2, all: [] });
      const dice = g.game === "FIVE_DICE", most = dice ? 6 : 2;
      let wanted = 1, level = 2;
      const bots = (people) => (dice ? Math.min(wanted, most - people) : most - people);
      B.turns.who(stage, {
        title: g.title, least: 1, most, leave: ctx.quit,
        extra: (people) => (dice ? {
          html: `<div class="tb-step"><span>Glowfin players</span><button class="btn small" data-a="g-" aria-label="Fewer">−</button><b>${bots(people)}</b><button class="btn small" data-a="g+" aria-label="More">+</button></div>`,
          wire: (box, draw) => {
            box.querySelector('[data-a="g-"]').onclick = () => { wanted = Math.max(0, bots(people) - 1); draw('[data-a="g-"]'); };
            box.querySelector('[data-a="g+"]').onclick = () => { wanted = Math.min(most - people, bots(people) + 1); draw('[data-a="g+"]'); };
          },
        } : {
          html: people > 1 ? "" : `<p class="dim">You play against Glowfin. How good should it be?</p><div class="lv">${["Easy", "Medium", "Hard"].map((l, i) => `<button class="btn${level === i + 1 ? " on" : ""}" data-a="l${i + 1}" aria-pressed="${level === i + 1}">${l}</button>`).join("")}</div>`,
          wire: (box, draw) => box.querySelectorAll('[data-a^="l"]').forEach((b) => { if (/^l[123]$/.test(b.dataset.a)) b.onclick = () => { level = +b.dataset.a[1]; draw(`[data-a="${b.dataset.a}"]`); }; }),
        }),
      }, (names) => {
        const n = bots(names.length);
        start({ people: names.length, glowfin: n, level, all: [...names, ...Array.from({ length: n }, (_, i) => ({ key: `glowfin:${i}`, name: n === 1 ? "Glowfin" : `Glowfin ${i + 1}`, pic: "robot" }))] });
      });
    };

    // Timers from a finished game never touch a newer one
    let token = {}, ended = false;
    const later = (fn, ms) => {
      const mine = token;
      // The game waits while the menu is open
      const go = () => { if (!ctx.alive() || !stage.isConnected || token !== mine) return; if (stage.querySelector(".bg-over")) setTimeout(go, 400); else fn(); };
      setTimeout(go, ms);
    };

    // ---------- a board for two (the app's BoardPage.kt) ----------
    /** v = { title, all, turn, vs, notes, say, left, top, w, h, board, cls } */
    const boardPage = (v) => {
      const seat = (i, y) => at(48, y, v.left - 68, 0, `<div class="gl-who tb-who${v.turn === i ? "" : " off"}">${B.turns.face(v.all[i], SEAT[i], 60)}<div>${words(v.turn !== i ? v.all[i].name : i && v.vs ? `${v.all[i].name} is thinking` : `${v.all[i].name}, it's your turn`, 20, "b one")}${words(v.notes[i], 15, "dim one")}</div></div>`);
      let light = "";
      if (v.turn >= 0) {
        const up = v.turn ? -308 : 0, end = v.left + 2, c = B.turns.colour(SEAT[v.turn]), p = (x, y) => [x, y + up];
        light = `<svg class="gl-fan" viewBox="0 0 960 540" aria-hidden="true"><defs><linearGradient id="tbl" gradientUnits="userSpaceOnUse" x1="104" y1="0" x2="${end}" y2="0"><stop offset="0" stop-color="${c}" stop-opacity=".35"/><stop offset="1" stop-color="${c}"/></linearGradient></defs><path fill="url(#tbl)" d="${B.glook.ribbon(p(104, 452), p(190, 506), p(end - 102, 500), p(end, 402), 26)}"/></svg>`;
      }
      return page(stage, light + at(48, 28, 300, 0, words(v.title, 18, "b one")) + seat(1, 96) + at(48, 236, 300, 0, words(v.say, 16, "soft"), "tb-say")
        + at(v.left, v.top, v.w, v.h, v.board, `tb-bd ${v.cls || ""}`) + seat(0, 404), "tbl");
    };
    /** The last move stays a moment, then who won. winner: 0, 1 or -1 for a draw */
    const finish = (title, all, winner, notes) => {
      if (ended) return;
      ended = true;
      later(() => {
        noMenu(); keyHandler = null;
        win(stage, title, all.map((p, i) => ({ p, seat: SEAT[i], score: winner < 0 || winner === i ? 2 : 1, note: notes[i] })), [["bgAgain", "Play again", () => again()], ["bgPlayers", "Change players", change], ["bgLeave", "Leave", ctx.quit]], winner < 0 ? "It's a draw" : `${all[winner].name} wins!`);
      }, 2400);
    };
    const endNotes = (winner, draw, won) => [0, 1].map((i) => (winner < 0 ? draw : winner === i ? won : "Good game"));
    const squareKeys = (o) => (e) => {
      const d = dir(e);
      if (d) { const c = o.cursor(); o.move(Math.min(7, Math.max(0, (c >> 3) + d[1])) * 8 + Math.min(7, Math.max(0, (c & 7) + d[0]))); return true; }
      if (ok(e)) { o.act(o.cursor()); return true; }
      if (e.key === "Escape") { o.menu(); return true; }
      return false;
    };
    const wire = (act) => stage.querySelectorAll("[data-sq]").forEach((el) => { el.onclick = () => act(+el.dataset.sq); });
    // Glowfin's move comes after a short pause, so there is time to see your own
    const think = (go) => later(go, 900);

    // ---------- Checkers ----------
    const pieces = (n) => (n === 1 ? "1 piece left" : `${n} pieces left`);
    const checkers = (seats) => {
      const game = new Checkers(), history = [], all = seats.all, vs = seats.glowfin > 0;
      let cursor = 40, picked = -1, last = [], thinking = false, said = `${all[0].name} goes first.`;
      const glowfinTurn = () => vs && game.turn === 2 && !game.result();
      const play = (m) => {
        const name = all[game.turn - 1].name, to = m.path[m.path.length - 1], before = game.copy();
        history.push(before); game.play(m); last = m.path; picked = -1;
        said = Math.abs(game.board[to]) === 2 && Math.abs(before.board[m.path[0]]) !== 2 ? `${name} has a king. It moves both ways.` : m.jumped.length === 1 ? `${name} jumped a piece.` : m.jumped.length ? `${name} jumped ${m.jumped.length} pieces!` : `${name} moved.`;
        draw();
      };
      const act = (sq) => {
        if (thinking || ended || glowfinTurn()) return;
        cursor = sq;
        const moves = game.moves();
        if (moves.some((m) => m.path[0] === sq)) picked = picked === sq ? -1 : sq;
        else if (picked >= 0) { const m = moves.find((x) => x.path[0] === picked && x.path[x.path.length - 1] === sq); if (m) return play(m); picked = -1; }
        draw();
      };
      const draw = () => {
        const moves = game.moves(), res = game.result(), left = [pieces(game.count(1)), pieces(game.count(2))];
        const must = !res && !glowfinTurn() && moves.some((m) => m.jumped.length);
        boardPage({
          title: "Checkers", all, vs, turn: res ? -1 : game.turn - 1, notes: left, left: 432, top: 30, w: 480, h: 480,
          say: !res && picked >= 0 ? "Pick where it goes. The dots show you." : must ? `${said} ${all[game.turn - 1].name} can jump, so that's the move.` : said,
          board: squares(game.board, checkersPiece, { last, picked, check: -1, cursor: res ? -1 : cursor, goes: picked >= 0 ? moves.filter((m) => m.path[0] === picked).map((m) => m.path[m.path.length - 1]) : [] }, "Checkers board"),
        });
        wire(act); ctx.setMenu(openMenu);
        if (res) finish("Checkers", all, res === 3 ? -1 : res - 1, res === 3 ? ["No jumps for a long time", "No jumps for a long time"] : left);
        else if (glowfinTurn() && !thinking) { thinking = true; think(() => { const m = game.copy().bestMove(seats.level); thinking = false; if (m) play(m); }); }
      };
      const openMenu = () => menu("Checkers", history.length && !glowfinTurn() && !ended ? [["Take back a move", () => {
        for (let i = vs && history.length >= 2 ? 2 : 1; i > 0; i--) { const was = history.pop(); if (was) { game.board = was.board; game.turn = was.turn; game.quiet = was.quiet; } }
        last = []; picked = -1; said = "Took a move back."; draw();
      }]] : []);
      keyHandler = squareKeys({ cursor: () => cursor, move: (sq) => { cursor = sq; draw(); }, act, menu: openMenu });
      draw();
    };

    // ---------- Chess ----------
    const chess = (seats) => {
      const game = new Chess(), all = seats.all, vs = seats.glowfin > 0;
      let cursor = 52, picked = -1, thinking = false, said = `${all[0].name} plays white and goes first.`;
      const glowfinTurn = () => vs && game.side === -1 && game.state() === "PLAYING";
      const play = (m) => {
        const name = all[game.side === 1 ? 0 : 1].name, k = Math.abs(game.board[from(m)]), taken = Math.abs(game.board[to(m)]);
        said = k === 6 && Math.abs(from(m) - to(m)) === 2 ? `${name} castled.` : promo(m) ? `${name} turned a pawn into a queen.` : taken ? `${name} took a ${CHESS_NAMES[taken]} with a ${CHESS_NAMES[k]}.` : `${name} moved ${k > 4 ? "the" : "a"} ${CHESS_NAMES[k]} to ${sqName(to(m))}.`;
        game.play(m); picked = -1; draw();
      };
      const act = (sq) => {
        if (thinking || ended || glowfinTurn()) return;
        cursor = sq;
        const moves = game.legalMoves();
        if (moves.some((m) => from(m) === sq)) picked = picked === sq ? -1 : sq;
        else if (picked >= 0) {
          const ms = moves.filter((m) => from(m) === picked && to(m) === sq).sort((a, b) => promo(b) - promo(a));
          if (ms.length) return play(ms[0]);
          picked = -1;
        }
        draw();
      };
      const draw = () => {
        const moves = game.legalMoves(), state = game.state(), playing = state === "PLAYING", check = game.inCheck(), turn = game.side === 1 ? 0 : 1;
        const lm = game.played[game.played.length - 1];
        boardPage({
          title: "Chess", all, vs, turn: playing ? turn : -1, notes: ["Playing white", "Playing black"], left: 432, top: 30, w: 480, h: 480,
          say: state === "CHECKMATE" ? "Checkmate!" : playing && picked >= 0 ? `Pick where the ${CHESS_NAMES[Math.abs(game.board[picked])]} goes. The dots show you.` : check ? `${said} ${all[turn].name}, your king is in check!` : said,
          board: squares(game.board, chessPiece, { last: lm != null ? [from(lm), to(lm)] : [], picked, cursor: playing ? cursor : -1, check: check ? game.kingOf(game.side) : -1, goes: picked >= 0 ? [...new Set(moves.filter((m) => from(m) === picked).map(to))] : [] }, "Chess board"),
        });
        wire(act); ctx.setMenu(openMenu);
        if (!playing) {
          const winner = state === "CHECKMATE" ? 1 - turn : -1;
          const why = { STALEMATE: "No move left to make", FIFTY: "50 moves with nothing taken", REPEAT: "The same board three times" }[state] || "Too few pieces left to win";
          finish("Chess", all, winner, endNotes(winner, why, "Checkmate"));
        } else if (glowfinTurn() && !thinking) { thinking = true; think(() => { const m = game.copy().bestMove(seats.level); thinking = false; if (m != null) play(m); }); }
      };
      const openMenu = () => menu("Chess", game.played.length && !glowfinTurn() && !ended ? [["Take back a move", () => { game.takeBack(); if (vs && game.side === -1) game.takeBack(); picked = -1; said = "Took a move back."; draw(); }]] : []);
      keyHandler = squareKeys({ cursor: () => cursor, move: (sq) => { cursor = sq; draw(); }, act, menu: openMenu });
      draw();
    };

    // ---------- Four in a Row ----------
    const four = (seats) => {
      const game = new FourRow(), history = [], all = seats.all, vs = seats.glowfin > 0;
      let column = 3, thinking = false;
      const glowfinTurn = () => vs && game.turn === 2 && !game.result();
      const drop = (c) => { if (!game.canDrop(c)) return; history.push(game.copy()); game.drop(c); draw(); };
      const act = (c) => { if (thinking || ended || glowfinTurn()) return; column = c; drop(c); };
      // The frame: a column is 100 wide, its edge 11.8, and the next disc waits in the 84 over it
      const X = (c) => 61.8 + c * 100, Y = (r) => 143 + r * 100;
      const next = () => {
        if (game.result() || glowfinTurn()) return "";
        let lands = -1;
        for (let r = 5; r >= 0 && lands < 0; r--) if (!game.cells[r * 7 + column]) lands = r;
        return disc(game.turn, X(column), 39, 38) + (lands >= 0 ? `<circle cx="${X(column)}" cy="${Y(lands)}" r="38" fill="none" stroke="${game.turn === 1 ? "#58e6e0" : "#a964f5"}" stroke-width="4.4" stroke-dasharray="8.8 8.8"/>` : "");
      };
      const draw = () => {
        const res = game.result(), line = game.winLine() || [];
        const spots = game.cells.map((v, i) => [v, X(i % 7), Y(Math.floor(i / 7)), i]);
        const frame = `M26 84H697.6A26 26 0 0 1 723.6 110V676A26 26 0 0 1 697.6 702H26A26 26 0 0 1 0 676V110A26 26 0 0 1 26 84Z` + spots.map(([, x, y]) => `M${x - 40} ${y}a40 40 0 1 0 80 0a40 40 0 1 0 -80 0Z`).join("");
        boardPage({
          title: "Four in a Row", all, vs, turn: res ? -1 : game.turn - 1, notes: ["Aqua", "Purple"], left: 416, top: 15, w: 496, h: 481.2, cls: "four",
          say: res === 3 ? "The board is full." : res ? "Four in a row!" : glowfinTurn() || history.length > 1 ? "" : `${B.touchScreen() ? "Tap" : "Click"} a column to drop a disc.`,
          board: `<svg viewBox="0 0 723.6 702" role="img" aria-label="Four in a Row board">${LIGHTS}${spots.map(([v, x, y]) => (v ? disc(v, x, y, 41) : "")).join("")}<path fill="url(#tbf)" fill-rule="evenodd" d="${frame}"/>${spots.map(([, x, y, i]) => (line.includes(i) ? `<circle cx="${x}" cy="${y}" r="41" fill="none" stroke="#f4f5f9" stroke-width="7"/>` : "")).join("")}<g class="tb-next">${next()}</g></svg><div class="tb-taps">${[0, 1, 2, 3, 4, 5, 6].map((c) => `<i data-c="${c}"></i>`).join("")}</div>`,
        });
        stage.querySelectorAll("[data-c]").forEach((el) => { el.onclick = () => act(+el.dataset.c); el.onmouseenter = () => { if (column !== +el.dataset.c) { column = +el.dataset.c; stage.querySelector(".tb-next").innerHTML = next(); } }; });
        ctx.setMenu(openMenu);
        if (res) { const w = res === 3 ? -1 : res - 1; finish("Four in a Row", all, w, endNotes(w, "The board is full", "Four in a row")); }
        else if (glowfinTurn() && !thinking) { thinking = true; think(() => { const c = game.copy().bestColumn(seats.level); thinking = false; if (c >= 0) drop(c); }); }
      };
      const openMenu = () => menu("Four in a Row", history.length && !glowfinTurn() && !ended ? [["Take back a move", () => {
        for (let i = vs && history.length >= 2 ? 2 : 1; i > 0; i--) { const was = history.pop(); if (was) { game.cells = was.cells; game.turn = was.turn; } }
        draw();
      }]] : []);
      keyHandler = (e) => { const d = dir(e); if (d && d[0]) { column = Math.min(6, Math.max(0, column + d[0])); draw(); return true; } if (ok(e) || (d && d[1] > 0)) { act(column); return true; } if (e.key === "Escape") { openMenu(); return true; } return false; };
      draw();
    };

    // ---------- Five Dice ----------
    const PIPS = [[], [[50, 50]], [[27, 27], [73, 73]], [[25, 25], [50, 50], [75, 75]], [[27, 27], [73, 27], [27, 73], [73, 73]], [[26, 26], [74, 26], [50, 50], [26, 74], [74, 74]], [[27, 23], [27, 50], [27, 77], [73, 23], [73, 50], [73, 77]]];
    const die = (n) => `<svg viewBox="0 0 100 108" aria-hidden="true">${LIGHTS}<rect y="8" width="100" height="100" rx="20" fill="#5c54b8"/><rect width="100" height="100" rx="20" fill="url(#tbw)"/>${PIPS[n].map(([x, y], i) => `<circle cx="${x}" cy="${y}" r="9" fill="${["#7c3aed", "#2f6fe0", "#0f9fae"][i % 3]}"/>`).join("")}</svg>`;
    const points = (n) => (n === 1 ? "1 point" : `${n} points`);
    const fiveDice = (seats) => {
      const all = seats.all, game = new FiveDice(all.map((p, i) => ({ name: p.name, glowfin: i >= seats.people })));
      let zone = "roll", spot = 0, busy = false;
      const glowfinTurn = () => !game.over && game.player.glowfin;
      const firstFree = () => Math.max(0, [...Array(13).keys()].findIndex((i) => game.canScore(i)));
      const act = () => {
        if (game.over || glowfinTurn()) return;
        if (zone === "dice") game.toggle(spot);
        else if (zone === "roll") { game.roll(); if (!game.canRoll()) { zone = "sheet"; spot = firstFree(); } }
        else if (game.score(spot)) zone = "roll";
        draw();
      };
      const glowfinPlay = () => {
        busy = true;
        const step = () => {
          if (game.rolls === 0) { game.roll(); draw(); return later(step, 900); }
          if (game.canRoll()) { const keep = game.glowfinHolds(); if (!keep.every(Boolean)) { game.held = keep; draw(); return later(() => { game.roll(); draw(); later(step, 900); }, 700); } }
          game.score(game.glowfinBox()); busy = false; draw();
        };
        later(step, 600);
      };
      const draw = () => {
        if (game.over) {
          noMenu(); keyHandler = null;
          return win(stage, "Five Dice", all.map((p, i) => ({ p, seat: i, score: total(game.players[i]), note: points(total(game.players[i])) })), [["bgAgain", "Play again", () => again()], ["bgPlayers", "Change players", change], ["bgLeave", "Leave", ctx.quit]]);
        }
        const gt = glowfinTurn(), now = game.current, name = all[now].name, kept = game.rolls ? game.held.filter(Boolean).length : 0;
        const roll = gt ? "" : game.rolls === 0 ? "Roll" : !game.canRoll() ? "" : kept === 0 ? "Roll again" : kept === 5 ? "Keeping all five" : `Roll the other ${5 - kept}`;
        const line = gt ? "Watch which dice it keeps." : game.rolls === 0 ? "Roll the dice." : game.canRoll() ? `${B.touchScreen() ? "Tap" : "Click"} a die to keep it.` : "Pick a box for these dice.";
        const left = gt || !game.rolls ? "" : game.rolls === 1 ? "2 rolls left, or pick a box." : game.rolls === 2 ? "1 roll left, or pick a box." : "";
        // Everyone's points fit for two. With more players the sheet shows whoever is rolling.
        const cols = all.length === 2 ? [0, 1] : [now];
        const num = (html, i, cls) => `<b class="${i === now ? "" : "off"} ${cls || ""}"${cls === "worth" ? ` style="--c:${B.turns.colour(i)}"` : ""}>${html}</b>`;
        const box = (i) => { const free = game.player.sheet[i] === null; return `<button class="tb-box${free ? "" : " full"}${zone === "sheet" && spot === i ? " cur" : ""}" data-b="${i}"${gt || !free || !game.rolls ? " disabled" : ""}><span>${BOXES[i][0]}</span>${cols.map((c) => { const v = game.players[c].sheet[i]; if (v !== null) return num(v, c); if (c !== now || gt || !game.rolls) return num("", c); const w = boxScore(i, game.dice); return num(w, c, w ? "worth" : "none"); }).join("")}</button>`; };
        const bonus = `<div class="tb-box full"><span>Bonus at 63</span>${cols.map((c) => num(upper(game.players[c]) >= 63 ? "+35" : upper(game.players[c]), c)).join("")}</div>`;
        const heads = (x) => (cols.length > 1 ? cols.map((c) => at(x + 141 + c * 44, 56, 32, 32, `<div class="gl-who${c === now ? "" : " off"}">${B.turns.face(all[c], c, 32)}</div>`, "tb-mini")).join("") : "");
        const pitch = Math.min(180, 864 / all.length);
        page(stage, at(48, 28, 300, 0, words("Five Dice", 18, "b one"))
          + at(48, 108, 390, 0, words(gt ? `${name}'s turn` : `${name}, it's your turn`, 28, "b one", 22) + words(line, 16, "dim one"), "tb-turn")
          + at(48, 204, 384, 70, game.dice.map((d, i) => `<button class="tb-die${kept && game.held[i] ? " kept" : ""}${game.rolls ? "" : " blank"}${zone === "dice" && spot === i ? " cur" : ""}" data-d="${i}" aria-label="${game.rolls ? `${d}${game.held[i] ? ", kept" : ""}` : "Die"}">${die(game.rolls ? d : 0)}</button>`).join(""), "tb-dice")
          + at(48, 304, 200, 50, `<button class="gl-b${zone === "roll" ? " cur" : ""}${roll ? "" : " none"}" id="tbRoll"${roll ? "" : " disabled"}>${roll || (gt ? `${esc(name)} is rolling` : "Pick a box")}</button>`, "tb-roll")
          + at(48, 368, 380, 0, words(left, 16, "dim one"), "tb-left")
          + `<div class="tb-sheets">${heads(456)}${heads(688)}${at(456, 96, 224, 0, [0, 1, 2, 3, 4, 5].map(box).join("") + bonus, "tb-sheet")}${at(688, 96, 224, 0, [6, 7, 8, 9, 10, 11, 12].map(box).join(""), "tb-sheet")}</div>`
          + `<div class="tb-all">${all.map((p, i) => at(48 + i * pitch, 452, pitch - 8, 0, `<div class="gl-who${i === now ? "" : " off"}">${B.turns.face(p, i, 46)}<div>${words(p.name, 16, "b one")}${words(points(total(game.players[i])), 15, "dim one")}</div></div>`)).join("")}</div>`, "tbl dice");
        stage.querySelectorAll("[data-d]").forEach((el) => { el.onclick = () => { zone = "dice"; spot = +el.dataset.d; act(); }; });
        stage.querySelectorAll("[data-b]").forEach((el) => { el.onclick = () => { zone = "sheet"; spot = +el.dataset.b; act(); }; });
        $("#tbRoll").onclick = () => { zone = "roll"; act(); };
        ctx.setMenu(openMenu);
        if (gt && !busy) glowfinPlay();
      };
      const openMenu = () => menu("Five Dice");
      keyHandler = (e) => {
        const d = dir(e);
        if (d) {
          if (zone === "dice") { if (d[1] > 0) zone = "roll"; else if (d[0] > 0 && spot === 4) { zone = "sheet"; spot = 0; } else if (d[0]) spot = Math.min(4, Math.max(0, spot + d[0])); }
          else if (zone === "roll") { if (d[1] < 0) { zone = "dice"; spot = 0; } else if (d[0] >= 0) { zone = "sheet"; spot = firstFree(); } }
          else if (d[0] < 0) { if (spot < 6) zone = "roll"; else spot = Math.min(5, spot - 6); }
          else if (d[0] > 0) { if (spot < 6) spot += 6; }
          else spot = spot < 6 ? Math.min(5, Math.max(0, spot + d[1])) : Math.min(12, Math.max(6, spot + d[1]));
          draw(); return true;
        }
        if (ok(e)) { act(); return true; }
        if (e.key === "Escape") { openMenu(); return true; }
        return false;
      };
      draw();
    };

    // ---------- Solitaire ----------
    const solitaire = () => {
      const game = new Solitaire();
      let cur = { top: false, slot: 0, i: 0 }, picked = null, finishing = false, over = false;
      const pileAt = (c) => (c.top && c.slot === 1 ? [{ k: "w" }, -1] : c.top && c.slot >= 3 ? [{ k: "h", i: c.slot - 3 }, -1] : !c.top ? [{ k: "c", i: c.slot }, c.i] : null);
      const same = (a, b) => a.k === b.k && a.i === b.i;
      const act = (c) => {
        if (finishing || over) return;
        cur = c;
        if (c.top && c.slot === 0) { picked = null; game.draw(); return draw(); }
        const here = pileAt(c); if (!here) return;
        if (!picked) { if (game.pickUp(here[0], here[1]).length) picked = here; return draw(); }
        const held = picked, isSame = same(held[0], here[0]);
        let moved;
        if (isSame) {
          moved = game.sendHome(held[0], held[1]);
          if (!moved) { const cards = game.pickUp(held[0], held[1]); for (let col = 0; col < 7 && !moved; col++) if (game.canPlace(cards, { k: "c", i: col })) moved = game.move(held[0], held[1], { k: "c", i: col }); }
        } else moved = game.move(held[0], held[1], here[0]);
        picked = null;
        if (!moved && !isSame && game.pickUp(here[0], here[1]).length) picked = here;
        draw();
      };
      const draw = () => {
        // The cards stand on a table of 708 by 426, or a narrower one with bigger cards on a phone
        const phone = small(), W = 84, H = 118, gap = phone ? 10 : 20, step = W + gap, wide = W * 7 + gap * 6, top = H + (phone ? 14 : 18), tall = phone ? 640 : 426;
        const put = (x, y, h, html, data, cls) => `<div class="tb-c ${cls || ""}" style="--l:${x};--t:${y.toFixed(1)};--ch:${h.toFixed(1)}" ${data}>${html}</div>`;
        const card = (c, up) => (c ? B.cardFace(up ? c : null) : '<i class="tb-none"></i>');
        const ring = (x, y, h, cls) => `<i class="tb-round ${cls}" style="--l:${x - 5};--t:${(y - 5).toFixed(1)};--ch:${(h + 10).toFixed(1)}"></i>`;
        let html = "", low = 0;
        [0, 1, 3, 4, 5, 6].forEach((k) => {
          const pile = k === 0 ? game.stock : k === 1 ? game.waste : game.homes[k - 3];
          html += put(k * step, 0, H, card(pile[pile.length - 1], k > 0), `data-t="${k}"`);
          if (picked && (k === 1 ? picked[0].k === "w" : picked[0].k === "h" && picked[0].i === k - 3)) html += ring(k * step, 0, H, "held");
          if (cur.top && cur.slot === k) html += ring(k * step, 0, H, "here");
        });
        game.columns.forEach((col, c) => {
          const hid = game.hidden[c], want = 13 * hid + 34 * Math.max(0, col.length - hid - 1), room = tall - top - H, k = want > room ? room / want : 1;
          const y = (i) => top + (13 * Math.min(i, hid) + 34 * Math.max(0, i - hid)) * k, bottom = y(Math.max(0, col.length - 1)) + H;
          low = Math.max(low, bottom);
          html += put(c * step, top, tall - top, col.length ? "" : card(null), `data-col="${c}"`, "col");
          col.forEach((x, i) => { html += put(c * step, y(i), H, card(x, i >= hid), `data-c="${c}" data-i="${i}"`); });
          if (picked && picked[0].k === "c" && picked[0].i === c) html += ring(c * step, y(picked[1]), bottom - y(picked[1]), "held");
          if (!cur.top && cur.slot === c) { const i = Math.min(cur.i, Math.max(0, col.length - 1)); html += ring(c * step, y(i), bottom - y(i), "here"); }
        });
        const held = picked && game.pickUp(picked[0], picked[1])[0], tap = B.touchScreen() ? "Tap" : "Click";
        const names = { 1: "ace", 11: "jack", 12: "queen", 13: "king" };
        const hint = finishing ? "The rest goes up by itself" : held ? `Pick where the ${names[held.r] || held.r} of ${["clubs", "diamonds", "hearts", "spades"][held.s]} goes` : game.moves === 0 ? `${tap} a card, then where it goes. ${tap} the pile for a new card.` : "";
        page(stage, at(48, 24, 864, 0, `<b class="gl-w one" style="--f:18">Solitaire</b><span class="gl-w dim one" style="--f:15">${game.moves === 1 ? "1 move" : `${game.moves} moves`}</span>`, "cd-head")
          + at(126, 64, 708, 426, `<div class="tb-table" style="--wide:${wide};--tall:${phone ? Math.max(low + 8, 400).toFixed(0) : tall}">${html}</div>`, "tb-sol")
          + at(48, 500, 864, 0, words(hint, 16, "soft"), "cd-hint tb-hint"), "tbl cards sol");
        stage.querySelectorAll("[data-t]").forEach((el) => { el.onclick = () => act({ top: true, slot: +el.dataset.t }); });
        stage.querySelectorAll("[data-i]").forEach((el) => { el.onclick = () => act({ top: false, slot: +el.dataset.c, i: +el.dataset.i }); });
        stage.querySelectorAll("[data-col]").forEach((el) => { el.onclick = () => act({ top: false, slot: +el.dataset.col, i: Math.max(0, game.columns[+el.dataset.col].length - 1) }); });
        ctx.setMenu(openMenu);
        if (game.won() && !over) { over = true; overlay("You won!", [`Every card is home in ${game.moves} moves.`], [["Play again", () => again()], ["Leave", ctx.quit]]); }
        else if (game.canFinish() && !finishing) {
          finishing = true; picked = null;
          const step = () => { if (game.finishStep()) { draw(); later(step, 110); } else { finishing = false; draw(); } };
          later(step, 200);
        }
      };
      const openMenu = () => menu("Solitaire", game.history.length ? [["Take back a move", () => { game.undo(); picked = null; draw(); }]] : []);
      keyHandler = (e) => {
        const d = dir(e);
        if (d) {
          if (cur.top) {
            if (d[0]) { let s = Math.min(6, Math.max(0, cur.slot + d[0])); if (s === 2) s = d[0] > 0 ? 3 : 1; cur = { top: true, slot: s }; }
            else if (d[1] > 0) cur = { top: false, slot: cur.slot, i: Math.max(0, game.columns[cur.slot].length - 1) };
          } else if (d[0]) { const s = Math.min(6, Math.max(0, cur.slot + d[0])); cur = { top: false, slot: s, i: Math.max(0, game.columns[s].length - 1) }; }
          else if (d[1] < 0) cur = cur.i - 1 >= game.hidden[cur.slot] && cur.i - 1 >= 0 ? { ...cur, i: cur.i - 1 } : { top: true, slot: cur.slot === 2 ? 1 : cur.slot };
          else cur = { ...cur, i: Math.min(Math.max(0, game.columns[cur.slot].length - 1), cur.i + 1) };
          draw(); return true;
        }
        if (ok(e)) { act(cur); return true; }
        if (e.key === "Escape") { if (picked) { picked = null; draw(); } else openMenu(); return true; }
        return false;
      };
      draw();
      const mine = token;
      const resize = () => { if (!ctx.alive() || token !== mine) return window.removeEventListener("resize", resize); draw(); };
      window.addEventListener("resize", resize);
    };

    const run = { CHECKERS: checkers, CHESS: chess, FOUR_ROW: four, FIVE_DICE: fiveDice, SOLITAIRE: solitaire }[g.game];
    if (!run) throw new Error("That table game isn't here yet.");
    // The same people play again without being asked who they are
    const go = (seats) => { again = () => go(seats); token = {}; ended = false; noMenu(); run(seats); };
    setup(go);
  };

  // The rules on their own, for tests
  B.tableRules = { Checkers, Chess, FourRow, FiveDice, Solitaire, boxScore };
})();
