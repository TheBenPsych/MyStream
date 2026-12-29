/* Glowfin web: Going down, the elevator game (the same as the app's ui/games/oneremote/RideRules.kt and GoingDown.kt).
   People and monsters come down the hallway, and one button shuts the doors. Every person can always be saved. */
"use strict";
(() => {
  // ======================================================= rules (the app's RideRules.kt: change both)
  const TOP = 50, OUT = 0.5, DOOR = 1.74, SHUT = 0.45, STICKY = 0.95, BLINK = 0.32, PROP = 1.8, PROP_LANE = 0.76, CALM = 3, HIGHEST = 999, BATCH = 5, PEOPLE = 22, STOPS = 20, HAIR = 0.35, SQUEEZE = 0.25, FELL = 0.8;
  const PACE = { super: 1, nurse: 0.85, hood: 0.7, old: 1.3, welder: 1.1, singer: 0.95, surgeon: 1, patient: 1.25, orderly: 0.9, bellhop: 0.85, widow: 1.2, pianist: 1, cook: 1.1, janitor: 1.15, coach: 0.7, diver: 1.3, captain: 1.05, stoker: 0.95 }, RESIDENTS = Object.keys(PACE).slice(0, 6); // how long the hallway takes them
  // What a floor looks like, what is broken there and on which side
  const HALLS = { amber: [], red: [], green: [], blue: [], flooded: [], burnt: [], ceiling_amber: ["ceiling", 0], ceiling_blue: ["ceiling", 0], door_red: ["door", -1], door_green: ["door", 1], floor_amber: ["floor", -1], floor_green: ["floor", 1], laundry: [], basement: [], plants: [], plastic: [],
    hospital_ward: [], hospital_night: [], hospital_alarm: [], hospital_old: [], hospital_ceiling: ["ceiling", 0], hospital_door: ["door", 1], hospital_floor: ["floor", -1], hospital_flooded: [], hospital_morgue: [], hospital_kids: [], hospital_xray: [], hospital_sheets: [],
    hotel_red: [], hotel_blue: [], hotel_green: [], hotel_alarm: [], hotel_ceiling: ["ceiling", 0], hotel_door: ["door", -1], hotel_floor: ["floor", 1], hotel_burnt: [], hotel_ballroom: [], hotel_kitchen: [], hotel_pool: [], hotel_attic: [],
    school_hall: [], school_night: [], school_gym: [], school_lab: [], school_ceiling: ["ceiling", 0], school_door: ["door", 1], school_floor: ["floor", -1], school_burnt: [], school_library: [], school_stage: [], school_showers: [], school_boiler: [],
    ship_deck: [], ship_night: [], ship_alarm: [], ship_engine: [], ship_ceiling: ["ceiling", 0], ship_door: ["door", -1], ship_floor: ["floor", 1], ship_sinking: [], ship_cargo: [], ship_freezer: [], ship_officers: [], ship_nets: [] };
  /** Where the elevator is: its hallways, and who works there. The people from the apartments turn up everywhere. */
  const BUILDINGS = Object.fromEntries([["apartments", "The apartments"], ["hospital", "The hospital", "surgeon", "patient", "orderly"], ["hotel", "The hotel", "bellhop", "widow", "pianist"], ["school", "The school", "cook", "janitor", "coach"], ["ship", "The ship", "diver", "captain", "stoker"]]
    .map(([n, title, ...staff]) => [n, { title, staff, halls: Object.keys(HALLS).filter((h) => (staff.length ? h.startsWith(`${n}_`) : !/^(hospital|hotel|school|ship)_/.test(h))) }]));
  /** Whoever could be on a floor, in a new order each time. The ones who work here come first more often. */
  const castOf = (building) => [...RESIDENTS, ...building.staff].map((w) => [Math.random() - (building.staff.includes(w) ? 0.4 : 0), w]).sort((a, b) => a[0] - b[0]).map((x) => x[1]);
  const between = (a, b) => a + Math.random() * (b - a), dice = (n) => Math.floor(Math.random() * n);
  const shuffled = (list) => { const l = list.slice(); for (let i = l.length - 1; i > 0; i--) { const j = dice(i + 1); [l[i], l[j]] = [l[j], l[i]]; } return l; };
  const HUMAN = [[0, "human"]], FULL = [[0, "full"]];
  /** What makes somebody human look like a monster for a moment. There is always a clue. */
  const DISGUISE = { hood: "mask", patient: "mask", pianist: "mask", coach: "mask", captain: "mask", welder: "helmet", nurse: "boxes", orderly: "boxes", bellhop: "boxes", janitor: "boxes", stoker: "boxes" };
  /** What somebody does for the rest of the ride: the doors shut faster, more light where the power is out, runs back
      for somebody who was left behind (once) */
  const HELPS = { super: "doors", orderly: "doors", bellhop: "doors", janitor: "doors", stoker: "doors", hood: "light", surgeon: "light", diver: "light", nurse: "back", pianist: "back", coach: "back", captain: "back" };
  /** The ways of a monster that isn't just walking up to the doors: along the ceiling; the same person twice; only
      while the lights blink off; out of something in the hallway; behind somebody's legs; back into the dark and changed */
  const TRICKS = ["ceiling", "twin", "dark", "inside", "low", "back"];
  /** Three more that a floor is made for: right behind somebody who runs; already at the doors when they open; looks in
      where the elevator is stuck between two floors */
  const HUNTS = ["chase", "waits", "gap"];
  /** What is wrong on a floor. The panel says so before the doors open. */
  const TROUBLES = { power: "The power is out on this floor", smoke: "This floor is full of smoke", sprinklers: "The sprinklers are on, so everybody runs", sticky: "The doors stick here. They shut slowly, so press early", lamps: "The lamps go out one by one down here" };
  /** When a lamp goes out, and how far away the dark begins then. The one over the doors stays on. */
  const LAMPS = [[0.9, 2.95], [1.9, 2.06], [2.9, 1.5]];
  const edge = (time) => LAMPS.reduce((far, [at, depth]) => (time >= at ? depth : far), 9);

  /** path: [seconds, how far away (4 = the far end, 1 = the doors), how far off the middle]; looks: [from when, what] */
  class Walker {
    constructor(who, path, looks, side, way) { this.way = way || ""; this.who = who; this.path = path; this.looks = looks || HUMAN; this.side = side || 0; this.monster = this.looks.some((l) => l[1] !== "human"); }
    /** The same walker, with this changed */
    but(changes) { return Object.assign(new Walker(this.who, this.path, this.looks, this.side, this.way), { trick: this.trick, disguised: this.disguised, falls: this.falls }, changes); }
    /** Whether it gets any closer at this moment */
    moves(t) { const n = this.path.findIndex((p) => p[0] > t); return n > 0 && this.path[n][1] !== this.path[n - 1][1]; }
    /** Whether somebody who tripped is on the floor */
    down(t) { return !!this.falls && t >= this.path[1][0] && t < this.path[2][0]; }
    /** 0 = still inside the hole it comes out of, 1 = all of it is in the hallway */
    out(t) { return this.way || this.trick === "inside" ? Math.min(1, Math.max(0, (t - this.appears) / OUT)) : 1; }
    get appears() { return this.path[0][0]; }
    get arrives() { return this.path[this.path.length - 1][0]; }
    get shows() { return Math.max(this.appears, this.looks.find((l) => l[1] !== "human")[0]); }
    look(t) { let now = this.looks[0][1]; for (const l of this.looks) if (l[0] <= t) now = l[1]; return now; }
    spot(t) {
      if (t <= this.appears) return this.path[0].slice(1);
      const n = this.path.findIndex((p) => p[0] > t);
      if (n < 0) return this.path[this.path.length - 1].slice(1);
      const a = this.path[n - 1], b = this.path[n], k = (t - a[0]) / (b[0] - a[0]);
      return [a[1] + (b[1] - a[1]) * k, a[2] + (b[2] - a[2]) * k];
    }
  }
  const hallway = (who, start, at, looks, runs) => {
    const from = between(-0.6, 0.6), to = between(-0.4, 0.4), drift = dice(3) === 0 ? -from : (from + to) / 2;
    // Some stop for a moment
    const takes = at - start, depth = between(1.9, 2.6), half = !runs && dice(4) === 0 ? [[start + takes * 0.45, depth, drift], [start + takes * between(0.58, 0.66), depth, drift]] : [[start + takes * between(0.35, 0.65), 2.5, drift]];
    return new Walker(who, [[start, 4, from], ...half, [at, 1, to]], looks);
  };
  // Nobody walks across a hole in the floor
  const around = (list, broken, bad) => list.map((w) => (broken !== "floor" || w.side || w.way || w.trick === "inside" ? w : w.but({ path: w.path.map((p) => [p[0], p[1], -bad * (0.22 + Math.abs(p[2]) * 0.45)]) })));
  /** Drops out of the ceiling, bursts through what is left of a door, or climbs out of the floor */
  const through = (who, at, space, broken, bad) => {
    const from = at - space - OUT * 0.9, lane = between(-0.3, 0.3);
    const path = broken === "ceiling" ? [[from, 1.7, lane], [from + OUT, 1.7, lane], [at, 1, between(-0.3, 0.3)]]
      : broken === "floor" ? [[from, 1.8, bad * 0.55], [from + OUT, 1.8, bad * 0.55], [from + OUT + 0.3, 1.7, bad * -0.05], [at, 1, lane]]
        : [[from, DOOR, bad * 0.95], [from + OUT, DOOR - 0.1, bad * 0.6], [at, 1, bad * Math.abs(lane)]];
    return new Walker(who, path, [[0, "full"]], 0, broken);
  };
  const sideDoor = (who, at, takes, bad, looks) => {
    const side = bad ? -bad : dice(2) ? 1 : -1; // never where the door or the floor is broken
    return new Walker(who, [[at - takes, DOOR, side * 0.92], [at - takes * 0.55, DOOR - 0.12, side * 0.5], [at, 1, side * between(0, 0.3)]], looks, side);
  };
  const shadow = (who, lead, at, shut, before) => {
    const beside = dice(2) ? 0.16 : -0.16, path = lead.path.map((p) => [p[0] + 0.12, Math.min(4, p[1] + 0.3), p[2] * (p[1] + 0.3) / p[1] + beside]), lane = path[path.length - 1][2];
    return new Walker(who, [...path, [at - shut - 0.1, 1.22, lane], [at, 1, lane * 0.6]], [[0, before], [lead.arrives, "full"]]);
  };
  const turning = (from, into) => (into === "full" ? [[0, "human"], [from, "face"], [from + 0.4, "full"]] : [[0, "human"], [from, into]]);
  /** Turns at the last moment. Sometimes its face slips for a blink long before that. */
  const late = (from, into) => { const turns = turning(from, into), slip = from - between(0.6, 1.3); return slip < 0.8 || dice(4) ? turns : [[0, "human"], [slip, "face"], [slip + 0.22, "human"], ...turns.slice(1)]; };

  /** The sides where nothing is broken and nobody comes out of a door */
  const free = (list, bad) => [-1, 1].filter((s) => s !== bad && !list.some((w) => w.side === s));
  /** One of the moves nobody expects. Like everything else it shows itself in time, and after the last person. */
  const trickOf = (who, people, space, start, bad, trouble) => {
    const lead = people[people.length - 1], last = lead ? lead.arrives : 0, behind = lead && !lead.side, lane = between(-0.35, 0.35), soon = last + space;
    const could = { ceiling: true, twin: behind && !lead.disguised, dark: trouble !== "power" && trouble !== "lamps", inside: free(people, bad).length > 0, low: behind, back: true };
    // The ones that look human first come by more often
    const trick = shuffled([...TRICKS, "twin", "back", "twin", "back"].filter((t) => could[t]))[0], is = (w) => w.but({ trick });
    if (trick === "ceiling") return is(hallway(who, 0.2, Math.max(soon, start), FULL));
    if (trick === "twin") {
      const beside = lead.path[0][2] > 0 ? -0.45 : 0.45;
      return is(new Walker(lead.who, [...lead.path.slice(0, -1).map((p) => [p[0] + 0.1, p[1], Math.max(-0.9, Math.min(0.9, p[2] + beside))]), [lead.arrives + 0.1, 1.4, beside], [soon, 1, beside * 0.5]], turning(lead.arrives, dice(2) ? "face" : "full")));
    }
    if (trick === "dark") {
      const at = Math.max(soon, 3.4), step = (at - 0.4 - BLINK) / 3, far = [4, 3.1, 2.2, 1.5, 1];
      return is(new Walker(who, [[0.1, 4, lane], ...[0, 1, 2, 3].flatMap((i) => [[0.4 + step * i, far[i], lane], [0.4 + step * i + BLINK, far[i + 1], lane]])], FULL));
    }
    if (trick === "inside") {
      const side = shuffled(free(people, bad))[0], at = Math.max(last, 0.9) + space + between(0.1, 0.9), from = at - space - OUT * 0.9;
      return is(new Walker(who, [[from, PROP, side * PROP_LANE], [from + OUT, PROP, side * PROP_LANE], [from + OUT + 0.2, 1.6, side * 0.45], [at, 1, side * Math.abs(lane)]], FULL));
    }
    if (trick === "low") return is(new Walker(who, [...lead.path.map((p) => [p[0] + 0.12, Math.min(4, p[1] + 0.22), p[2] * (p[1] + 0.22) / p[1]]), [soon, 1, lead.path[lead.path.length - 1][2]]], FULL));
    const run = space + 0.15, at = Math.max(soon, 2.9 + run), takes = at - run - 0.65;
    return is(new Walker(who, [[0.2, 4, lane], [0.2 + takes * 0.5, 2.3, lane], [0.2 + takes * 0.65, 2.3, lane], [0.2 + takes, 3.6, lane], [at - run, 3.6, lane], [at, 1, -lane]], turning(at - run - 0.4, "full")));
  };

  /** Somebody runs, and it is right behind them. Some trip and get up again, and some just can't go any faster. It has
      to stop and snatch at them, so there is always time to shut the doors behind their last foot. */
  const chase = (who, out, space, walk) => {
    const lead = out[out.length - 1], before = out.length > 1 ? out[out.length - 2].arrives : 0, how = dice(3), lane = between(-0.4, 0.4), to = between(-0.3, 0.3), start = between(0.2, 0.5);
    const takes = how === 0 ? walk * 0.62 : how === 1 ? walk * 0.5 + FELL + 0.6 : walk * 1.15, at = Math.max(before + 0.7, start + takes), fell = at - 0.75 - FELL;
    const path = how === 1 ? [[start, 4, lane], [fell, 2.1, lane], [fell + FELL, 2, lane], [at, 1, to]] : [[start, 4, lane], [start + (at - start) * 0.5, 2.5, (lane + to) / 2], [at, 1, to]];
    out[out.length - 1] = new Walker(lead.who, path).but({ falls: how === 1 });
    const near = how === 1 ? [[fell + FELL * 0.8, 2.45, lane]] : [[start + (at - start) * 0.5 + 0.1, 2.95, (lane + to) / 2]];
    // Sometimes it looks as if two of them run
    return new Walker(who, [[start + 0.25, 4, lane], ...near, [at + 0.05, 1.55, to], [at + space - 0.4, 1.4, to], [at + space, 1, to]], dice(2) ? FULL : turning(near[0][0], "full")).but({ trick: "chase" });
  };

  /** Everybody human gets in before anything else does, and a monster shows itself in time to shut the doors */
  const walkers = (people, hard, first, hall, building, trouble, tricks) => {
    const [broken, bad] = HALLS[hall];
    const cast = castOf(building), shut = trouble === "sticky" ? STICKY : SHUT, walk = (4.6 - 1.4 * hard) * (trouble === "sprinklers" ? 0.62 : 1), think = 1.25 - 0.4 * hard, pace = (who) => walk * PACE[who] * between(0.85, 1.15), out = [];
    let last = 0, chased = false;
    for (let i = 0; i < people; i++) {
      const start = i === 0 ? between(0.2, 0.9) : between(0.1, 0.6), how = first ? 0 : dice(10), next = last + between(0.55, 1.1), who = cast.shift();
      chased = false;
      if (how === 9 || (how === 8 && i > 0)) out.push(sideDoor(who, Math.max(next, between(1.4, 2.4) + 2), between(1.6, 2.3), bad));
      else if (how >= 6) { out.push(hallway(who, start, Math.max(next, start + walk * between(0.45, 0.6)), HUMAN, true)); chased = true; } else out.push(hallway(who, start, Math.max(next, start + pace(who))));
      if (tricks && DISGUISE[who] && dice(10) < 3) out[i] = out[i].but({ disguised: true });
      last = out[out.length - 1].arrives;
    }
    if (first || (people > 0 && dice(100) >= (broken ? 80 : 68))) return around(out, broken, bad); // not every hole has something in it
    const who = cast.shift(), lead = out[out.length - 1], turned = dice(2) ? "full" : dice(2) ? "face" : "part", space = shut + think + between(0, 0.3), how = dice(10);
    // Most of them look like anybody else until the last moment (Ben: "they transform late too")
    const early = dice(100) < 6, looks = (at, into) => (early ? [[0, into]] : late(at - space, into));
    if (broken && dice(100) < 45) out.push(through(who, Math.max(last, 0.8) + space + between(0, 0.8), space, broken, bad));
    else if (tricks && people > 0 && dice(100) < 22) out.push(chase(who, out, space, walk));
    else if (tricks && dice(100) < 38) out.push(trickOf(who, out, space, pace(who), bad, trouble));
    else if (lead && !lead.side && how < 6) {
      const at = lead.arrives + space, from = lead.path[0];
      out.push(chased ? new Walker(who, [[from[0] + 0.45, 4, from[2]], [at, 1, lead.path[lead.path.length - 1][2]]], looks(at, "full")) : shadow(who, lead, at, shut, early ? "face" : "human"));
    } else if (how < 3) {
      const start = between(0.4, 1.2), at = Math.max(last + space + between(0.1, 0.9), start + pace(who));
      out.push(hallway(who, start, at, late(at - space, turned)));
    } else if (how < 6) {
      const at = Math.max(last + space, 0.5 + space + between(0.6, 1.8)), run = Math.max(shut + 0.7, 1.5 - 0.4 * hard), lane = between(-0.5, 0.5);
      out.push(new Walker(who, [[0.1, 4, lane], [at - run, 3.7, lane], [at, 1, between(-0.3, 0.3)]], looks(at, "full")));
    } else if (how < 8) {
      const more = early ? 0 : between(0.45, 0.8), at = Math.max(last, 0.8) + space + more + between(0, 0.8);
      out.push(sideDoor(who, at, space + more, bad, looks(at, turned)));
    } else { const at = Math.max(last + space, pace(who)); out.push(hallway(who, 0.1, at, looks(at, turned))); }
    return around(out, broken, bad);
  };
  const stopOf = (floor, hall, list, trouble, calm, prop) => {
    // Something big enough to hide in. Not every one has something in it.
    const hides = list.find((w) => w.trick === "inside"), side = prop !== undefined ? prop : hides ? Math.sign(hides.path[0][2]) : !calm && dice(4) === 0 ? shuffled(free(list, HALLS[hall][1]))[0] || 0 : 0;
    return { floor, hall, people: list.filter((w) => !w.monster).length, walkers: list, trouble: trouble || "", shut: trouble === "sticky" ? STICKY : SHUT, prop: side, watcher: null, stuck: 0, works: 0 };
  };
  /** Nobody to save: the big one holds the doors */
  const bigStop = (floor, hall) => Object.assign(stopOf(floor, hall, [], "", true, 0), { big: true });
  /** The elevator stops by itself, and the doors open between two floors. They need a few seconds before they work again.
      stuck: something looks in from above (-1) or from below (1). */
  const stuckStop = (stop, building, hard) => {
    const works = between(2.4, 3.6), who = castOf(building)[0], side = between(-0.5, 0.5), at = works + SHUT + 1.5 - 0.4 * hard + between(0, 0.3);
    return Object.assign(stopOf(stop.floor, stop.hall, around([new Walker(who, [[0.9, 3, side], [works, 2, side], [at, 1, side * 0.4]], FULL).but({ trick: "gap" })], ...HALLS[stop.hall]), "", true, 0), { stuck: dice(2) ? 1 : -1, works });
  };
  /** One of them follows the elevator down: far away, a few steps closer, at the glass, and then it is there first.
      last: the floor (without people) where it waits */
  const follow = (stops, last, building) => {
    const before = stops.map((s, i) => i).filter((i) => i > 0 && i < last && !stops[i].big && !stops[i].stuck && !/power|smoke|lamps/.test(stops[i].trouble));
    const who = castOf(building).find((w) => before.filter((i) => !stops[i].walkers.some((x) => x.who === w)).length >= 3);
    if (!who) return;
    const seen = shuffled(before.filter((i) => !stops[i].walkers.some((x) => x.who === who))).slice(0, 3).sort((a, b) => a - b);
    seen.forEach((i, n) => { stops[i].watcher = [who, n + 1]; });
    const at = SHUT + between(1.35, 1.6);
    stops[last] = stopOf(stops[last].floor, stops[last].hall, around([new Walker(who, [[0, 1.6, 0], [at - 0.45, 1.3, 0], [at, 1, 0]], FULL).but({ trick: "waits" })], ...HALLS[stops[last].hall]), "", true, 0);
  };
  /** The next few floors of a ride that doesn't end. done: how many there were already. */
  const more = (building, from, done) => {
    const halls = shuffled(building.halls), wrong = dice(BATCH), out = [];
    let floor = from;
    for (let i = 0; i < BATCH; i++) {
      const number = done + i, people = number ? [0, 1, 1, 1, 1, 2, 2][dice(7)] : 1, trouble = i === wrong && number >= CALM ? Object.keys(TROUBLES)[dice(4)] : "";
      if (number) floor -= 1 + dice(3);
      // Faster and faster, up to where good eyes can still keep up
      out.push(stopOf(floor, halls[i], walkers(people, Math.min(1.35, number / 26), !number, halls[i], building, trouble, number >= CALM - 1), trouble, number < CALM - 1));
    }
    const empty = out.map((s, i) => i).filter((i) => done + i >= CALM && !out[i].people), last = empty[empty.length - 1];
    if (empty.length && last === BATCH - 1) follow(out, last, building); else if (empty.length) out[last] = stuckStop(out[last], building, 1);
    if (Math.floor(done / BATCH) % 3 === 2) out.push(bigStop(floor - 1, halls[halls.length - 1]));
    return out;
  };
  const plan = (count, building) => {
    const busy = count - 3, people = new Array(count).fill(0), // On three floors nobody is left to save, never on the first ones
      waits = count / 2 + dice(count / 2), empty = [...shuffled([...Array(waits - CALM)].map((_, i) => i + CALM)).slice(0, 2).sort((a, b) => a - b), waits], order = shuffled([...Array(count - 1)].map((_, i) => i + 1).filter((i) => !empty.includes(i)));
    people[0] = 1; order.forEach((i) => { people[i] = 1; });
    shuffled(order).slice(0, PEOPLE - busy).forEach((i) => { people[i]++; });
    const floors = shuffled([...Array(TOP - 2)].map((_, i) => i + 2)).slice(0, count - 1).sort((a, b) => b - a);
    // Every look comes by before one comes back, and never twice in a row
    const halls = [building.halls[0]];
    while (halls.length < count) { const round = shuffled(building.halls); halls.push(...(round[0] === halls[halls.length - 1] ? round.slice(1) : round)); }
    // Each kind of trouble once and some twice, when everybody knows how it goes
    const trouble = {}, wrong = [...Object.keys(TROUBLES), ...shuffled(Object.keys(TROUBLES)).slice(0, 1)];
    shuffled([...Array(count - CALM)].map((_, i) => i + CALM).filter((i) => i !== empty[0] && i !== empty[2])).slice(0, 6).forEach((i, n) => { trouble[i] = wrong[n]; });
    const stops = people.map((n, i) => stopOf(i ? floors[i - 1] : TOP, halls[i], walkers(n, i / (count - 1), i === 0, halls[i], building, trouble[i], i >= CALM - 1), trouble[i], i < CALM - 1));
    stops[empty[0]] = stuckStop(stops[empty[0]], building, empty[0] / (count - 1));
    follow(stops, empty[2], building);
    return stops;
  };

  /** An arm between the doors. Every press pushes it out a bit, and it pushes too. */
  class Arm {
    constructor(held) { this.power = held || 0.45; this.time = 0; this.pushedAt = -9; }
    get out() { return this.power >= 1; }
    get inside() { return this.power <= 0; }
    press() { if (!this.out && !this.inside) { this.power += 0.2; this.pushedAt = this.time; } }
    tick(seconds) { if (this.out || this.inside) return; this.time += seconds; this.power -= 0.4 * seconds; }
    get doors() { return this.out ? 1 : 0.76 + 0.16 * Math.max(0, this.power) + 0.03 * Math.max(0, 1 - (this.time - this.pushedAt) / 0.15); }
  }

  /** The big one at the bottom. It is too big to get in, so it pulls at the doors the whole time. A press while all its
      eyes are shut hits its hands and wins some of it back. Sometimes only half of them shut: that is a trick. After
      three hits one last arm reaches in. Every wrong press and every blink nobody used lets it pull further. */
  class Big {
    constructor() { this.time = 0; this.hits = 0; this.held = 0.8; this.hitAt = this.pulledAt = -9; this.arm = null; this.fakes = 0; this.fake = false; this.blinkAt = 2.4; }
    get long() { return this.fake ? 0.7 : 0.95 - 0.08 * this.hits; }
    get shut() { return !this.arm && this.time >= this.blinkAt; }
    get asleep() { return this.shut && !this.fake; }
    /** Only half of its eyes are shut */
    get winks() { return this.shut && this.fake; }
    get won() { return !!this.arm && this.arm.out; }
    get lost() { return this.held <= 0 || (!!this.arm && this.arm.inside); }
    rest() {
      // Never two tricks in a row, and at least one before the last hit
      const trick = !this.fake && this.hits > 0 && (Math.random() < 0.45 || (this.hits === 2 && !this.fakes));
      this.fake = trick; if (trick) this.fakes++;
      this.blinkAt = this.time + 0.8 + Math.random() * 1.2;
    }
    press() {
      if (this.won || this.lost) return;
      if (this.arm) { this.arm.press(); return; }
      // Nobody means to press twice within half a second
      if (this.time - Math.max(this.hitAt, this.pulledAt) < 0.5) return;
      if (this.asleep) { this.hits++; this.held = Math.min(0.85, this.held + 0.2); this.hitAt = this.time; if (this.hits === 3) this.arm = new Arm(0.55); else this.rest(); } else { this.held -= 0.22; this.pulledAt = this.time; }
    }
    tick(seconds) {
      if (this.won || this.lost) return;
      this.time += seconds;
      if (this.arm) { if (this.time - this.hitAt > 0.5) this.arm.tick(seconds); return; }
      this.held -= 0.045 * seconds;
      if (this.time >= this.blinkAt + this.long) { if (!this.fake) { this.held -= 0.12; this.pulledAt = this.time; } this.rest(); }
    }
    get doors() { return this.won ? 1 : this.arm ? this.arm.doors : Math.max(0, Math.min(1, 0.36 * this.held + 0.3 * Math.max(0, 1 - (this.time - this.hitAt) / 0.45))); }
  }

  /** One player rides down, floor by floor. One monster inside ends it. kind: "" (a whole building), "endless" or
      "today" (given: its floors). */
  class Ride {
    constructor(building, kind, given) {
      this.kind = kind || ""; this.ahead = shuffled(Object.keys(BUILDINGS));
      if (given) this.stops = given; else if (this.kind === "endless") this.stops = more(BUILDINGS[this.ahead.shift()], HIGHEST, 0);
      else { this.stops = plan(STOPS, BUILDINGS[building || "apartments"]); this.stops.push(bigStop(1, this.stops[STOPS - 1].hall)); }
      Object.assign(this, { number: 0, step: "riding", time: 0, shutAt: null, took: SHUT, saved: 0, aboard: 0, left: 0, monster: null, big: null, helpers: {}, ran: false, joined: null, fetched: null, wall: new Set(), arm: null, reaches: null, hair: null, calls: 0, closest: null });
    }
    get stop() { return this.stops[this.number]; }
    get building() { return Object.keys(BUILDINGS).find((b) => BUILDINGS[b].halls.includes(this.stop.hall)); }
    get last() { return this.kind !== "endless" && this.number === this.stops.length - 1; }
    get caught() { return !!this.big && this.big.lost; }
    get doors() { return this.big ? this.big.doors : this.arm && !this.monster ? this.arm.doors : this.shutAt === null ? 0 : Math.min(1, Math.max(0, 1 - (this.shutAt - this.time) / this.took)); }
    open() { if (this.step !== "riding") return; Object.assign(this, { time: 0, shutAt: null, aboard: 0, left: 0, joined: null, fetched: null, arm: null, reaches: null, hair: null, big: this.stop.big ? new Big() : null, step: this.stop.big ? "big" : "hall" }); }
    press() {
      if (this.step === "big") this.big.press();
      if (this.step === "arm") this.arm.press();
      // Between two floors the doors don't work right away
      if (this.step === "hall" && this.shutAt === null && this.time >= this.stop.works) { this.took = this.stop.shut * (this.helpers.doors ? 0.7 : 1); this.shutAt = this.time + this.took; }
    }
    /** Everything slows down while it is really close */
    get slow() {
      const left = this.step === "hall" && this.shutAt !== null ? this.shutAt - this.time : 9;
      return left < 0.24 && this.stop.walkers.some((w) => (w.monster ? w.arrives > this.shutAt && w.arrives <= this.shutAt + HAIR : w.arrives > this.shutAt - SQUEEZE && w.arrives <= this.shutAt));
    }
    board(who) {
      this.wall.add(who);
      const help = HELPS[who];
      if (!help || this.helpers[help] || (help === "back" && this.ran)) return;
      this.helpers[help] = who; this.joined = who;
    }
    tick(seconds) {
      if (this.step === "big") {
        const b = this.big, was = b.hits + b.reach * 10;
        this.time += seconds; b.tick(seconds);
        if (b.won) this.wall.add(`big_${this.building}`);
        if (b.won || b.lost) this.step = "shut";
        return b.won || b.lost || was !== b.hits + b.reach * 10;
      }
      if (this.step === "arm") {
        this.time += seconds; this.arm.tick(seconds);
        if (this.arm.inside) this.monster = this.reaches;
        if (this.arm.inside || this.arm.out) { this.finish(); return true; }
        return false;
      }
      if (this.step !== "hall") return false;
      const before = this.time;
      this.time += seconds;
      const works = before < this.stop.works && this.time >= this.stop.works, open = this.shutAt === null ? this.time : Math.min(this.time, this.shutAt), inside = this.stop.walkers.filter((w) => w.arrives > before && w.arrives <= open), people = inside.filter((w) => !w.monster);
      this.aboard += people.length; this.saved += people.length;
      people.forEach((w) => this.board(w.who));
      this.monster = inside.find((w) => w.monster) || null;
      // A moment too late: the doors catch its arm
      if (this.monster && this.shutAt !== null) {
        this.reaches = this.monster; this.monster = null; this.arm = new Arm(); this.step = "arm";
        this.time = this.reaches.arrives; this.shutAt = this.time - 0.001;
        return true;
      }
      const done = !!this.monster || (this.shutAt !== null && this.time >= this.shutAt);
      if (done) this.finish();
      return done || works || people.length > 0;
    }
    finish() {
      this.left = this.stop.people - this.aboard; this.step = "shut";
      if (this.monster) return;
      const near = this.stop.walkers.filter((w) => w.monster && w !== this.reaches && w.shows <= this.shutAt && w.arrives - this.shutAt <= HAIR).map((w) => w.arrives - this.shutAt);
      if (near.length) { this.hair = Math.min(...near); if (!this.closest || this.hair < this.closest[0]) this.closest = [this.hair, this.stop.floor]; }
      this.squeezed = this.stop.walkers.some((w) => !w.monster && w.arrives <= this.shutAt && w.arrives > this.shutAt - SQUEEZE);
      if (near.length || this.reaches || this.squeezed) this.calls++;
      this.stop.walkers.forEach((w) => { if (w.monster && w.shows <= this.time) this.wall.add(w.trick === "low" ? "crawler" : `${w.who}_face`); });
      const runner = this.helpers.back;
      if (this.left > 0 && runner) {
        const lost = this.stop.walkers.filter((w) => !w.monster && w.arrives > this.shutAt).pop().who;
        delete this.helpers.back; this.ran = true; this.left--; this.saved++; this.board(lost); this.fetched = [runner, lost];
      }
    }
    next() {
      if (this.step !== "shut") return;
      if (this.monster || this.caught || this.last) { this.step = "over"; return; }
      if (this.number === this.stops.length - 1) {
        // Every building comes by before one comes back
        const now = this.building;
        if (!this.ahead.length) this.ahead = shuffled(Object.keys(BUILDINGS)).sort((a, b) => (a === now) - (b === now));
        this.stops.push(...more(BUILDINGS[this.ahead.shift()], this.stop.floor - 1, this.stops.filter((s) => !s.big).length));
      }
      this.number++; this.big = null; this.step = "riding";
    }
  }

  /** Today's ride is the same for everybody in the house: web/ride-days.json has the floors, and the app has the same file */
  const packed = (ride, building) => ({ b: building, s: ride.stops.map((s) => (s.big ? [s.floor, s.hall] : [s.floor, s.hall, s.trouble, s.prop, s.walkers.map((w) => [w.who, w.side, w.way, w.trick || "", w.disguised ? 1 : w.falls ? 2 : 0, w.path.flat().map((x) => Math.round(x * 1000) / 1000), w.looks.flat().map((x) => (typeof x === "number" ? Math.round(x * 1000) / 1000 : x))]), ...(s.watcher ? s.watcher : ["", 0]), s.stuck, Math.round(s.works * 1000) / 1000])) });
  const threes = (list, n) => list.reduce((out, x, i) => { if (i % n) out[out.length - 1].push(x); else out.push([x]); return out; }, []);
  const unpacked = (day) => day.s.map(([floor, hall, trouble, prop, list, watcher, stage, stuck, works]) => (list ? Object.assign(stopOf(floor, hall, list.map(([who, side, way, trick, disguised, path, looks]) => new Walker(who, threes(path, 3), threes(looks, 2), side, way).but({ trick, disguised: disguised === 1, falls: disguised === 2 })), trouble, false, prop), { watcher: watcher ? [watcher, stage] : null, stuck, works }) : bigStop(floor, hall)));
  const dayNumber = () => Math.floor((Date.now() - new Date().getTimezoneOffset() * 60000) / 864e5);
  let days = null;
  const today = async () => { if (!days) days = await fetch("web/ride-days.json").then((x) => (x.ok ? x.json() : null)).then((x) => x && x.days); return days[dayNumber() % days.length]; };

  // ======================================================= pictures

  const src = (n) => `web/img/ride/${n}.webp`, kept = {};
  const picture = (n) => { if (!kept[n]) { const i = kept[n] = new Image(); i.src = src(n); } return kept[n]; };
  const ready = (names) => Promise.all(names.map((n) => { const i = picture(n); return i.decode ? i.decode().catch(() => {}) : null; }));
  /** Every picture is a strip of frames: standing, one foot up, the other foot up, and then the turning. Around the
      feet each frame goes from left, top, this wide and this high; then how many frames show the turning. */
  const BOX = { human: [-110, -505, 220, 525, 0], face: [-110, -505, 220, 525, 2], part: [-185, -600, 340, 625, 2], full: [-230, -610, 460, 665, 4], odd: [-110, -505, 220, 525, 0], big: [214, 0, 532, 540, -1], hand: [-150, -130, 320, 560, -2], crawler: [-230, -300, 460, 390, 0], prop: [-150, -490, 300, 520, -1] };
  const STEPS = [1, 0, 2, 0], TURN = 0.1; // the walk, and seconds for each frame of the turning
  /** The strip that shows somebody who looks like this: [its name, its box] */
  const stripOf = (w, look) => (w.trick === "low" ? ["crawler", "crawler"] : w.disguised ? [`${w.who}_odd`, "odd"] : [`${w.who}_${look}`, look]);
  /** What stands in a hallway in this building, by the building's name */
  const propOf = (stop) => `prop_${(/^(hospital|hotel|school|ship)_/.exec(stop.hall) || [0, "apartments"])[1]}`;
  /** Which frame of the strip shows after so many seconds of walking, and since it began to look like this */
  const frameAt = (look, walked, turned, fast) => (turned !== null && turned < BOX[look][4] * TURN ? 3 + Math.floor(turned / TURN) : STEPS[Math.floor(walked * (fast ? 9 : 6)) % 4]);
  const CALLED = { super: "the super", nurse: "the night nurse", hood: "the kid in 4B", old: "Mrs. Petrak", welder: "the welder", singer: "the singer", surgeon: "the surgeon", patient: "the patient", orderly: "the orderly", bellhop: "the bellhop", widow: "the widow", pianist: "the piano player", cook: "the lunch lady", janitor: "the janitor", coach: "the coach", diver: "the diver", captain: "the captain", stoker: "the stoker" };

  /** From one floor to the next on the picture: the hallway, and what is between two floors */
  const SLAB = 100, STOREY = 540 + SLAB;
  /** Milliseconds for a ride past so many floors. A long way down goes faster. */
  const rideTime = (floors) => Math.min(3400, 1100 + 330 * floors);
  /** How much of the way is done: it starts slowly, picks up speed and slows down again */
  const eased = (k) => k * k * (3 - 2 * k);

  /** Always the same number between 0 and 1 for the same piece */
  const odd = (n) => { const v = Math.sin(n * 12.9898) * 437.585; return v - Math.floor(v); };
  /** Plaster falls before something drops out of the ceiling, and boards fly when it comes through a door or the floor */
  const debris = (c, w, time) => {
    const [, depth, lane] = w.path[0], center = 480 + lane * 250 / depth;
    for (let i = 0; i < 12; i++) {
      const a = odd(i + 1), b = odd(i + 20), age = time - w.appears + { ceiling: 0.6, floor: 0.2, door: 0.05 }[w.way] - i * 0.035, big = 4 + 7 * odd(i + 40);
      if (age < 0 || age > 0.75) continue;
      const [x, y] = w.way === "ceiling" ? [center + (a - 0.5) * 170, 95 + b * 20] : w.way === "floor" ? [center + (a - 0.5) * (120 + 160 * age), 400 - (170 + 230 * b) * age] : [center - Math.sign(lane) * (60 + 260 * a) * age, 190 + 170 * b - 90 * age];
      c.fillStyle = i % 2 ? "#3e3a30" : "#6b5d45"; c.fillRect(x, Math.min(430, y + 900 * age * age), big, big * 0.7);
    }
  };

  const glow = (c, x, y, r) => { [[4, 0.12], [2, 0.3], [1, 1]].forEach(([k, a]) => { c.globalAlpha = a; c.fillStyle = k === 1 ? "#fff0b0" : "#ffd45e"; c.beginPath(); c.arc(x, y, r * k, 0, 7); c.fill(); }); c.globalAlpha = 1; };
  /** What the dark, the smoke and the water do to a floor */
  const SMOKE = [[330, 330, 190, 0.8], [620, 300, 200, 0.8], [470, 230, 170, 0.75], [480, 440, 220, 0.7]], NEAR_SMOKE = [[340, 520, 170, 0.45], [640, 500, 160, 0.4]];
  const smoke = (c, list, time) => list.forEach(([x, y, r, a], i) => { const X = x + Math.sin(time * 0.5 + i * 2) * 40, g = c.createRadialGradient(X, y, 0, X, y, r); g.addColorStop(0, `rgba(125,128,120,${a})`); g.addColorStop(0.5, `rgba(125,128,120,${a * 0.7})`); g.addColorStop(1, "rgba(125,128,120,0)"); c.fillStyle = g; c.fillRect(X - r, y - r, r * 2, r * 2); });
  const rain = (c, time) => { c.strokeStyle = "rgba(207,230,234,.4)"; c.lineWidth = 1.8; c.beginPath(); for (let i = 0; i < 60; i++) { const x = 218 + (i * 97) % 524, y = (i * 61 + time * 900) % 560 - 20; c.moveTo(x, y); c.lineTo(x - 3, y + 22 + i % 4 * 8); } c.stroke(); };
  /** Everything further away than this is in the dark. Lamps flicker before they go out. */
  const dim = (c, time, sx, sy) => {
    const next = LAMPS.find(([at]) => time < at && time > at - 0.3), far = next && Math.floor(time * 22) % 2 ? next[1] : edge(time);
    if (far > 4) return;
    [[1, 0.35], [1.08, 0.4], [1.18, 0.5], [1.4, 0.6]].forEach(([more, a]) => { const z = 1 / (far * more); c.fillStyle = `rgba(2,3,4,${a})`; c.fillRect(480 - 266 * z + sx * (1 - z), 220 - 220 * z + sy * (1 - z), 532 * z, 540 * z); });
  };
  const eyes = (c, w, time) => {
    const [depth, lane] = w.spot(time), [sx, sy] = sway(time), z = 1 / depth, up = w.trick === "ceiling" ? 220 + 190 * z : 220 + 320 * z - (w.trick === "low" ? 94 : 440) * z;
    [-1, 1].forEach((s) => glow(c, 480 + sx * (1 - z) + lane * 250 * z + s * 14 * z, up + sy * (1 - z), 5 * z));
  };
  /** The one that follows the elevator down. It never gets in here. */
  const ghost = ([who, stage], shutAt) => new Walker(who, stage === 1 ? [[-1, 3.5, 0.3], [98, 3.5, 0.3]] : stage === 2 ? [[-1, 3.3, -0.3], [1.4, 3.3, -0.3], [1.6, 2.9, -0.3], [2.8, 2.9, -0.3], [3, 2.5, -0.3], [98, 2.5, -0.3]] : [[-1, 3, 0.2], ...(shutAt === null ? [[98, 3, 0.2]] : [[shutAt, 3, 0.2], [shutAt + 0.5, 1, 0.2]])], FULL);
  /** Where two eyes of each big one are, before there is any light */
  const TWO = { apartments: [190, 346, 238], hospital: [183, 362, 243], hotel: [225, 306, 222], school: [127, 405, 254], ship: [187, 344, 227] };
  const dark = (c, stop, time, blink, light) => {
    if (blink) c.fillStyle = "rgba(2,3,4,.93)";
    else { const x = 480 + Math.sin(time * 1.5) * 150, far = light ? 420 : 270, g = c.createRadialGradient(x, 270, far / 3, x, 270, far); g.addColorStop(0, `rgba(2,3,4,${light ? 0 : 0.1})`); g.addColorStop(1, `rgba(2,3,4,${light ? 0.75 : 0.95})`); c.fillStyle = g; }
    c.fillRect(214, 0, 532, 540);
    // Their eyes always show
    stop.walkers.forEach((w) => { if (w.monster && time >= w.shows && time <= w.arrives && w.out(time) === 1) eyes(c, w, time); });
  };

  /** Whoever looks out of the elevator never stands quite still, so what is far away moves behind what is near. How far
      the end of the hallway is off its place: at the doors nothing moves. */
  const sway = (time) => [14 * Math.sin(time * 0.62), 4 * Math.sin(time * 0.93)];
  const RINGS = 12;

  /** Draws the elevator on a 960 by 540 picture. show: {doors 0..1, floor, shake, lunge 0..1, after: seconds since the
      doors shut, ride: {from: the stop above, its time and shutAt, floors, gone: how many floors are behind us}} */
  const paint = (c, game, show) => {
    const put = (n, x, y, w, h) => { const i = picture(n); if (i.complete && i.naturalWidth) c.drawImage(i, x, y, w, h); };
    const strip = (n, look, frame) => { const i = picture(n), b = BOX[look], all = 3 + b[4]; if (i.complete && i.naturalWidth) { const w = i.naturalWidth / all; c.drawImage(i, w * frame, 0, w, i.naturalHeight, b[0], b[1], b[2], b[3]); } };
    const D = Math.max(0, Math.min(1, show.doors));
    /** Stuck between two floors: the end of one hallway, what is between them, and the top of the next */
    const between2 = (stop, time) => {
      [-STOREY / 2, STOREY / 2].forEach((y) => { put(`hall_${stop.hall}`, 214, y, 532, 540); put("slab", 214, y + 540, 532, SLAB); });
      c.fillStyle = `rgba(2,3,4,${Math.floor(time * 9) % 7 === 0 ? 0.8 : 0.5})`; c.fillRect(214, 0, 532, 540);
      const w = stop.walkers[0], [depth, lane] = w.spot(time), k = (3 - depth) / 2, over = stop.stuck < 0, x = 480 + lane * 300;
      if (time < w.appears) return;
      [-1, 1].forEach((s) => glow(c, x + s * (14 + 14 * k), over ? 70 + 70 * k : 380 + 40 * k, 4 + 6 * k));
      const reach = Math.min(1, Math.max(0, k * 2 - 0.6));
      c.save(); c.beginPath(); c.rect(214, 0, 532, 540); c.clip(); c.translate(x + (lane < 0 ? 130 : -90), over ? -110 + 300 * reach : 690 - 350 * reach); c.scale(0.85, over ? -0.85 : 0.85); strip(`hand_${game.building}`, "hand", 0); c.restore();
    };
    /** One floor: the hallway and whoever is in it. Whoever came too late stands at the doors and looks in. */
    const storey = (stop, time, shutAt, hall) => {
      if (hall && stop.stuck) { between2(stop, time); return; }
      put(`hall_${stop.hall}`, 214, 0, 532, 540);
      if (!hall) return;
      const [sx, sy] = sway(time), view = picture(`hall_${stop.hall}`), W = view.naturalWidth, H = view.naturalHeight;
      // Each piece further down the hallway goes on top, a little more out of its place
      if (view.complete && W) for (let i = RINGS - 1; i > 0; i--) { const z = i / RINGS, off = 1 - z; c.drawImage(view, W * off / 2, H * 220 / 540 * off, W * z, H * z, 480 - 266 * z + sx * off, 220 * off + sy * off, 532 * z, 540 * z); }
      if (stop.big) {
        const b = game.big;
        const hits = b ? b.hits : 0, shape = `big_${game.building}`;
        // With every hit it gets darker and it comes closer
        c.fillStyle = `rgba(2,3,4,${0.5 + 0.13 * hits})`; c.fillRect(214, 0, 532, 540);
        const near = b ? 1 + 0.07 * hits + 0.12 * (1 - b.held) + 0.12 * Math.max(0, 1 - (b.time - b.pulledAt) / 0.4) : 1;
        c.save(); c.beginPath(); c.rect(214, 0, 532, 540); c.clip(); c.translate(480 + sx * 0.3, 540 + Math.sin(time * (2 + hits)) * 4); c.scale(near, near); c.translate(-480, -540);
        strip(shape, "big", b && b.asleep && !b.won && !b.lost ? 1 : 0);
        // Only half of its eyes: a trick
        if (b && b.winks) { c.beginPath(); c.rect(...(b.fakes % 2 ? [214, 0, 266, 540] : [480, 0, 266, 540])); c.clip(); strip(shape, "big", 1); }
        c.restore();
        // First there is nothing, and then two eyes
        const gloom = Math.max(0, Math.min(1, (2.1 - time) / 0.5));
        if (gloom || hits) { c.fillStyle = `rgba(2,3,4,${Math.max(0.97 * gloom, 0.15 * hits)})`; c.fillRect(214, 0, 532, 540); }
        if (gloom && time > 0.7) { const [l, r, y] = TWO[game.building]; [l, r].forEach((x) => glow(c, 214 + x, y, 11)); }
        const flash = b ? 1 - (b.time - b.hitAt) / 0.18 : 0;
        if (flash > 0) { c.fillStyle = `rgba(255,240,210,${0.4 * flash})`; c.fillRect(214, 0, 532, 540); }
        return;
      }
      stop.walkers.forEach((w) => {
        if (!w.side || time < w.appears - 0.15) return;
        const X = (k) => (w.side < 0 ? 214 + 200 * k : 746 - 200 * k) + sx * 0.43, Y = (k, f) => 540 - 240 * k + (412 * k - 540) * f + sy * 0.43;
        c.fillStyle = "#050505"; c.beginPath(); c.moveTo(X(0.5), Y(0.5, 0)); c.lineTo(X(0.5), Y(0.5, 0.74)); c.lineTo(X(0.63), Y(0.63, 0.74)); c.lineTo(X(0.63), Y(0.63, 0)); c.fill();
      });
      const list = stop.watcher ? [...stop.walkers, ghost(stop.watcher, shutAt)] : stop.walkers, late = list.filter((w) => shutAt !== null && w.arrives > shutAt), smoky = stop.trouble === "smoke";
      let hidden = !stop.prop, clear = !smoky, dimmed = stop.trouble !== "lamps";
      const far = edge(time);
      const prop = () => {
        hidden = true;
        if (!dimmed && far > PROP) { dimmed = true; dim(c, time, sx, sy); }
        const who = stop.walkers.find((w) => w.trick === "inside"), wait = who ? who.appears - time : 9, z = 1 / PROP;
        c.save(); c.translate(480 + sx * (1 - z) + stop.prop * PROP_LANE * 250 * z + (wait > 0 && wait < 1.1 ? Math.sin(time * 60) * 3 : 0), 220 + 320 * z + sy * (1 - z)); c.scale(z, z);
        c.fillStyle = "rgba(0,0,0,.5)"; c.beginPath(); c.ellipse(0, 0, 120, 14, 0, 0, 7); c.fill();
        strip(propOf(stop), "prop", wait <= 0 ? 1 : 0); c.restore();
      }, tall = propOf(stop) === "prop_school";
      list.map((w) => [w, w.spot(time)]).sort((a, b) => b[1][0] - a[1][0]).forEach(([w, [depth, off]]) => {
        // Whatever is inside comes up behind it, or steps out in front of a locker
        if (!hidden && (depth < PROP || (tall && w.trick === "inside"))) prop();
        if (!clear && depth < 1.7) { clear = true; smoke(c, SMOKE, time); }
        if (!dimmed && depth < far) { dimmed = true; dim(c, time, sx, sy); }
        if (w.way) debris(c, w, time);
        const gone = time - w.arrives, out = late.indexOf(w), waits = out >= 0 && gone >= 0;
        if (time < w.appears || (!waits && (gone > 0.3 || (gone >= 0 && w.monster)))) return;
        const now = w.looks.reduce((a, l, i) => (l[0] <= time ? i : a), 0), look = w.looks[now][1], turned = now ? time - w.looks[now][0] : null, near = gone > 0 && !waits ? depth - gone * 0.6 : depth, z = 1 / near;
        // In front of a window, each at their own
        const lane = game.step === "arm" && w === game.reaches ? 0 : waits ? off + ((out % 2 ? -1 : 1) * (late[0].spot(99)[1] < 0 ? -0.53 : 0.53) - off) * Math.min(1, gone / 0.3) : off;
        // Whoever runs takes quicker steps
        const next = w.spot(time + 0.1), fast = depth - next[0] > 0.12, still = depth === next[0] && w.out(time) === 1, frame = still && (turned === null || turned >= BOX[look][4] * TURN) ? 0 : frameAt(look, time - w.appears, turned, fast || !!w.way);
        // Out of the ceiling it falls and lands on its knees, out of the floor it squeezes itself up
        const free = w.out(time), landed = time - w.appears - OUT, low = w.way === "ceiling" && landed >= 0 && landed < 0.25 ? 1 - 0.22 * Math.sin(landed / 0.25 * Math.PI) : 1;
        const inside = w.trick === "inside" && free < 1, over = w.trick === "ceiling", [name, box] = stripOf(w, look);
        const lift = inside ? (tall ? 0 : 420 * (1 - free)) : w.way === "ceiling" ? -600 * (1 - free * free) : w.way === "floor" ? 620 * (1 - free) ** 2 : 0;
        c.save(); c.translate(sx * (1 - z), sy * (1 - z));
        // The near edge of the hole hides the rest of it
        if (inside && !tall) { c.beginPath(); c.rect(0, -540, 960, 760 + 260 * z); c.clip(); } else if (free < 1 && w.way && w.way !== "door") { c.beginPath(); if (w.way === "ceiling") c.rect(0, 57, 960, 1000); else c.rect(0, -540, 960, 985); c.clip(); }
        c.globalAlpha = Math.max(0, Math.min(1, w.way && w.way !== "door" ? 1 : (time - w.appears) * 4, 1.35 - depth * 0.16, gone > 0 && !waits ? 1 - gone / 0.3 : 1));
        c.translate(480 + lane * 250 * z, over ? 220 - 250 * z : 220 + 320 * z);
        c.fillStyle = "rgba(0,0,0,.5)"; c.beginPath(); if (free === 1 && !over && !w.down(time)) c.ellipse(0, 0, (w.trick === "low" ? 170 : look === "full" ? 120 : 70) * z, 12 * z, 0, 0, 7); c.fill();
        // The lamps behind them throw a longer one towards the doors
        if (free === 1 && !over && !w.down(time)) { c.globalAlpha *= 0.5; c.beginPath(); c.ellipse(0, 20 * z, (w.trick === "low" ? 190 : look === "full" ? 150 : 88) * z, 34 * z, 0, 0, 7); c.fill(); c.globalAlpha *= 2; }
        // A step lifts the body a little, turning shakes it, and what stands outside bangs on the glass
        const shakes = turned !== null && turned < 0.45 ? Math.sin(time * 70) * 5 * z : waits && w.monster ? Math.sin(time * 26) * 6 * Math.max(0, Math.sin(time * 5)) : 0;
        c.translate(shakes, lift * z + (frame === 1 || frame === 2 ? -7 * z : 0)); c.scale(z * (w.way === "floor" || inside ? 0.6 + 0.4 * free : 1), z * low * (over ? -1 : 1));
        if (w.falls) {
          // Down on the floor, and up again
          const from = w.path[1][0], k = Math.max(0, Math.min(1, (time - from) / 0.16, (w.path[2][0] - time) / 0.22));
          c.translate(-60 * k, -34 * k); c.rotate(1.4 * k);
        }
        strip(name, box, w.trick === "low" ? frame % 3 : w.down(time) ? 0 : frame);
        c.restore();
      });
      if (!hidden) prop();
      if (!dimmed) dim(c, time, sx, sy);
      if (stop.trouble === "lamps") list.forEach((w) => { if (w.monster && time >= w.shows && time <= w.arrives && w.out(time) === 1 && w.spot(time)[0] > far) eyes(c, w, time); });
      if (!clear) smoke(c, SMOKE, time);
      if (smoky) smoke(c, NEAR_SMOKE, time);
      if (stop.trouble === "sprinklers") rain(c, time);
      const blink = stop.walkers.some((w) => w.trick === "dark" && w.moves(time));
      if (blink || stop.trouble === "power") dark(c, stop, time, blink, game.helpers.light);
    };
    c.save();
    c.translate(0, show.shake || 0);
    if (show.ride) {
      const r = show.ride;
      for (let k = Math.floor(r.gone); k <= Math.min(r.floors, Math.floor(r.gone) + 1); k++) {
        const y = (k - r.gone) * STOREY, dark = k > 0 && k < r.floors && (r.from.floor + k * 7) % 3 === 0;
        if (y >= 540) continue;
        c.save(); c.translate(0, y);
        if (k === 0 && !r.from.stuck) storey(r.from, r.time, r.shutAt, true); else storey(k <= 0 ? r.from : k === r.floors || k % 2 || (game.stop.stuck && k === r.floors - 1) || !picture(`hall_${r.from.hall}`).naturalWidth ? game.stop : r.from, 0, null, false);
        // Nobody changed the bulbs here
        if (dark) { c.fillStyle = "rgba(0,0,0,.72)"; c.fillRect(214, 0, 532, 540); }
        put("slab", 214, 540, 532, SLAB);
        c.restore();
      }
    } else storey(game.stop, game.time + (show.after || 0), game.shutAt, show.hall);
    if (D > 0) {
      put("door", 214 - 266 * (1 - D), 0, 266, 540);
      c.save(); c.translate(960, 0); c.scale(-1, 1); put("door", 214 - 266 * (1 - D), 0, 266, 540); c.restore();
    }
    const arm = game.arm || (game.big && game.big.arm);
    if (show.hall && arm && !arm.out && !arm.inside) {
      const big = game.big ? 1.45 : 1, power = Math.max(0, arm.power);
      c.save(); c.beginPath(); c.rect(214, 0, 532, 540); c.clip(); c.translate(480 + 34 * power + Math.sin(arm.time * 31) * 4, 370 + Math.sin(arm.time * 23) * 5); c.rotate(Math.sin(arm.time * 9) * 0.07); c.scale(big, big); put("arm", -236, -138, 270, 180); c.restore();
    }
    if (show.hall && game.big && !game.big.won && !game.big.arm) {
      const x = 225 + 266 * D, shakes = game.big.time - game.big.hitAt < 0.3 ? Math.sin(game.big.time * 70) * 6 : 0;
      c.save(); c.beginPath(); c.rect(214, 0, 532, 540); c.clip();
      c.save(); c.translate(x + shakes, 236); c.scale(1.1, 1.1); strip(`hand_${game.building}`, "hand", 0); c.restore();
      c.save(); c.translate(960 - x - shakes, 262); c.scale(-1.1, 1.1); strip(`hand_${game.building}`, "hand", 0); c.restore();
      c.restore();
    }
    if (show.lunge && game.big) {
      const z = 1 + 0.9 * show.lunge;
      c.fillStyle = `rgba(70,4,4,${0.55 * show.lunge})`; c.fillRect(214, 0, 532, 540);
      c.save(); c.beginPath(); c.rect(214, 0, 532, 540); c.clip(); c.translate(480 + Math.sin(show.age / 45) * 6, 420); c.scale(z, z); c.translate(-480, -420); strip(`big_${game.building}`, "big", 0); c.restore();
    } else if (show.lunge) {
      const z = 0.9 + 0.75 * show.lunge, w = game.monster;
      c.fillStyle = `rgba(70,4,4,${0.55 * show.lunge})`; c.fillRect(214, 0, 532, 540);
      c.save(); c.beginPath(); c.rect(214, 0, 532, 540); c.clip(); c.translate(480, 540 + 190 * show.lunge); c.scale(z, z); c.translate(Math.sin(show.age / 45) * 4, 0); strip(...stripOf(w, "full"), STEPS[Math.floor(show.age / 130) % 4]); c.restore();
    }
    put("side", 0, 0, 214, 540);
    c.save(); c.translate(960, 0); c.scale(-1, 1); put("side", 0, 0, 214, 540); c.restore();
    put("panel", 798, 142, 112, 248);
    // The doors work again
    if (show.hall && game.stop.stuck && game.shutAt === null) {
      const works = game.time >= game.stop.works;
      if (works || Math.floor(game.time * 4) % 2) { const color = works ? "75,224,106" : "255,42,24"; c.fillStyle = `rgba(${color},.3)`; c.beginPath(); c.arc(871, 272, 24, 0, 7); c.fill(); c.fillStyle = `rgb(${color})`; c.beginPath(); c.arc(871, 272, 12, 0, 7); c.fill(); }
    }
    // Something is wrong on the next floor
    if (show.warn) { c.fillStyle = "rgba(255,40,24,.3)"; c.beginPath(); c.arc(871, 272, 24, 0, 7); c.fill(); c.fillStyle = "#ff2a18"; c.beginPath(); c.arc(871, 272, 12, 0, 7); c.fill(); }
    c.fillStyle = "#ff9a3c"; c.font = "600 34px 'Glowfin Lexend', sans-serif"; c.textAlign = "center"; c.fillText(show.floor, 854, 199);
    c.restore();
  };

  // ======================================================= the screen

  const css = `
  .rd{position:relative;width:100%;height:var(--rdh,100%);align-self:flex-start;background:#050505;display:flex;align-items:center;justify-content:center;overflow:hidden;text-align:left;color:#fff;touch-action:manipulation;user-select:none;-webkit-user-select:none}
  .rd-box{position:relative;aspect-ratio:16/9;height:auto;width:min(100%,calc(var(--rdh,100vh)*16/9));flex:none;container-type:inline-size}
  .rd canvas{width:100%;height:100%;display:block}
  .rd-who,.rd-score{position:absolute;top:3%;z-index:1;font-size:clamp(14px,2.2cqw,24px);font-weight:600;line-height:1.25}
  .rd-who{left:2.4%;width:18%}.rd-score{right:2.4%;width:18%;text-align:right}
  .rd-who small,.rd-score small{display:block;font-weight:400;font-size:.72em;opacity:.85}
  .rd-say{position:absolute;left:24%;right:24%;bottom:7%;display:flex;flex-direction:column;align-items:center;gap:14px;text-align:center;z-index:1}
  .rd-say p{margin:0;background:rgba(5,5,5,.82);border-radius:14px;padding:12px 20px;font-size:clamp(18px,2.6cqw,28px);font-weight:600;line-height:1.25}.rd-say p small{display:block;font-weight:400;font-size:.72em;margin-top:4px}
  .rd-say .btn{min-height:52px;font-size:20px;padding:10px 26px}
  .rd-pick{width:100%;min-height:100%;box-sizing:border-box;padding:24px clamp(14px,4vw,40px);display:flex;flex-direction:column;align-items:center;justify-content:center;gap:18px;text-align:center}
  .rd-pick h2{margin:0;font-size:clamp(26px,3.6vw,44px)}.rd-pick h2 small{display:block;font-size:.5em;color:var(--games,#ffb454)}
  .rd-all{display:grid;grid-template-columns:repeat(5,minmax(0,1fr));gap:10px;width:min(100%,1240px)}
  .rd-all button{background:none;border:0;border-radius:14px;padding:8px;color:inherit;font:inherit;font-size:clamp(15px,1.5vw,20px);font-weight:600;cursor:pointer}
  .rd-all button small{display:block;font-weight:400;font-size:.8em;opacity:.75}
  .rd-all button:focus,.rd-all button:hover{background:#fff;color:#000;outline:0}
  .rd-all i{display:block;aspect-ratio:.62;max-height:58vh;margin:0 auto 8px;border-radius:12px;overflow:hidden;position:relative;background-size:cover;background-position:center}
  .rd-all b{position:absolute;bottom:7%;left:50%;height:78%;aspect-ratio:220/525;transform:translateX(-50%);background-size:300% 100%}
  .rd-all i{max-height:42vh}
  .rd-more{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:12px;width:min(100%,1000px)}
  .rd-more button{background:rgba(255,255,255,.1);border:0;border-radius:14px;padding:12px 16px;color:inherit;font:inherit;font-size:clamp(16px,1.7vw,21px);font-weight:600;cursor:pointer}
  .rd-more button small{display:block;font-weight:400;font-size:.76em;opacity:.8}.rd-more button:focus,.rd-more button:hover{background:#fff;color:#000;outline:0}
  .rd-wall{display:grid;grid-template-columns:repeat(9,minmax(0,1fr));gap:6px;width:min(100%,86vh)}
  .rd-wall i{display:block;aspect-ratio:5/6;border-radius:8px;overflow:hidden;background:#403f36}.rd-wall b{display:block;width:100%;height:100%;background-size:900% 500%}
  .rd-wall .no{background:#1a1a17}.rd-wall .no b{filter:brightness(0);opacity:.55}
  @media (orientation:portrait){.rd-more{grid-template-columns:1fr}.rd-wall{width:100%;gap:4px}.rd-all{grid-template-columns:1fr 1fr}.rd-all i{aspect-ratio:.9}.rd{flex-direction:column;justify-content:center;gap:14px}.rd-box{width:100%;aspect-ratio:560/540;order:2;container-type:normal}
  .rd-who,.rd-score{position:static;width:auto;text-align:left}.rd-top{order:1;width:100%;box-sizing:border-box;padding:0 16px;display:flex;justify-content:space-between;align-items:center;font-size:18px}.rd-score{text-align:right;font-size:18px}.rd-who{font-size:18px}
  .rd-say{left:4%;right:4%}.rd-say p{font-size:20px}}
  `;
  let styled = false;

  /** talk: {ctx, stage, title, alive, busy, menu, theEnd} from js/bremote.js */
  const play = async (talk, building) => {
    if (!styled) { styled = true; const s = document.createElement("style"); s.textContent = css; document.head.appendChild(s); }
    if (!building) return pick(talk);
    const { stage, alive } = talk, kind = /^(endless|today)$/.test(building) ? building : "";
    let given = null, day = null;
    if (kind === "today") { try { day = await today(); given = unpacked(day); } catch (e) { B.toast("Couldn't load today's ride from Tower"); return; } if (!alive()) return; }
    const game = new Ride(building, kind, given), title = () => (kind === "endless" ? "Never-ending" : kind === "today" ? "Today's ride" : BUILDINGS[building].title);
    stage.innerHTML = `<div class="rd" role="button" tabindex="0" aria-label="Shut the doors"><div class="rd-top"><div class="rd-who"></div><div class="rd-score"></div></div><div class="rd-box"><canvas></canvas><div class="rd-say"></div></div></div>`;
    const again = () => play(talk, building);
    talk.setOwn([["New game", again], another(talk)]);
    talk.ctx.setMenu(talk.menu);
    const $ = (q) => stage.querySelector(q), root = $(".rd"), canvas = $("canvas"), c = canvas.getContext("2d");
    let phase = "ride", since = 0, above = { stop: { floor: game.stop.floor + 3, hall: game.stop.hall, walkers: [] }, time: 0, shutAt: null }, loaded = false, shownFloor = "", tall = null;
    const size = () => {
      const p = matchMedia("(orientation:portrait)").matches, q = Math.min(2, window.devicePixelRatio || 1), w = $(".rd-box").clientWidth || 960, high = Math.max(240, innerHeight - root.getBoundingClientRect().top);
      root.style.setProperty("--rdh", `${high}px`);
      const width = Math.round(Math.min(p ? 1120 : 1920, w * q));
      if (canvas.width !== width || tall !== p) { tall = p; canvas.width = width; canvas.height = Math.round(width * 540 / (p ? 560 : 960)); }
      if (p !== root.classList.contains("tall")) root.classList.toggle("tall", p);
    };
    const words = () => {
      const top = best(building);
      $(".rd-who").innerHTML = `${esc(title())}${top ? `<small>Your best: ${top}</small>` : ""}${Object.keys(game.helpers).length ? `<small>With you: ${esc(Object.values(game.helpers).map((w) => CALLED[w]).join(", "))}</small>` : ""}`;
      $(".rd-score").innerHTML = `${kind === "endless" ? `${game.saved} saved` : `${game.saved} of ${PEOPLE} saved`}<small>Floor ${game.stop.floor}</small>`;
      const say = $(".rd-say");
      if (phase === "shut") {
        const [big, small] = verdict(game);
        say.innerHTML = `<p>${esc(big)}<small>${esc(small)}</small></p><button class="btn white">${game.monster || game.caught || game.last ? "See how it ended" : "Keep going down"}</button>`;
        say.querySelector("button").onclick = (e) => { e.stopPropagation(); act(); };
        if (!talk.busy()) say.querySelector("button").focus();
      } else if (phase === "hall" && game.big) say.innerHTML = `<p><small style="margin:0">${B.touchScreen() ? "Tap" : "Press OK"} ${game.big.arm ? "as fast as you can!" : `when all its eyes are shut. ${game.big.hits ? `${game.big.hits} of 3 hits` : "It never stops pulling"}`}</small></p>`;
      else if (phase === "hall" && game.step === "arm") say.innerHTML = `<p>Its arm is in the doors!<small>${B.touchScreen() ? "Tap" : "Press OK"} as fast as you can</small></p>`;
      else if (phase === "hall" && game.stop.stuck) say.innerHTML = `<p><small style="margin:0">${game.time < game.stop.works ? "The doors don't work yet. Wait for the green lamp" : `${B.touchScreen() ? "Tap" : "Press OK"} now!`}</small></p>`;
      else if (phase === "hall" && game.number === 0) say.innerHTML = `<p><small style="margin:0">${B.touchScreen() ? "Tap" : "Press OK, Space or click"} to shut the doors, but let people in first</small></p>`;
      else { const w = phase === "ride" && (game.stop.big ? "Something big is waiting down there" : game.stop.stuck ? "The elevator is stuck between two floors" : game.stop.walkers.some((w) => w.trick === "waits") ? "It got here first. Be quick with the doors" : TROUBLES[game.stop.trouble]); say.innerHTML = w ? `<p><small style="margin:0">${esc(w)}</small></p>` : ""; }
    };
    const go = (next) => { phase = next; since = performance.now(); words(); if (next === "ride") { root.focus({ preventScroll: true }); loaded = false; ready([`hall_${game.stop.hall}`, "slab", "door", "side", "panel", "arm", ...(game.stop.watcher ? [`${game.stop.watcher[0]}_full`] : []), ...(game.stop.big || game.stop.stuck ? [`big_${game.building}`, `hand_${game.building}`] : []), ...(game.stop.prop ? [propOf(game.stop)] : []), ...game.stop.walkers.flatMap((w) => [...w.looks.map((l) => stripOf(w, l[1])[0]), ...(w.monster ? [stripOf(w, "full")[0]] : [])])]).then(() => { loaded = true; }); } };
    const act = () => {
      if (talk.busy()) return;
      if (phase === "hall") game.press();
      else if (phase === "shut" && performance.now() - since > 900) {
        above = { stop: game.stop, time: game.time + (performance.now() - since) / 1000, shutAt: game.shutAt }; game.next();
        if (game.step === "over") { phase = "over"; talk.theEnd(...ending(game, building), [["Ride again", again], another(talk)]); } else go("ride");
      }
    };
    root.addEventListener("pointerdown", (e) => { if (e.button || e.target.closest("button")) return; act(); });
    const onKey = (e) => {
      if (!stage.contains(root)) { document.removeEventListener("keydown", onKey, true); return; }
      if ((e.key !== "Enter" && e.key !== " ") || talk.busy() || !alive()) return;
      e.preventDefault(); e.stopPropagation(); if (!e.repeat) act();
    };
    document.addEventListener("keydown", onKey, true);
    if (B.onLeave) B.onLeave(() => document.removeEventListener("keydown", onKey, true));
    let was = performance.now();
    const OPEN = 450;
    const frame = (now) => {
      if (!alive() || !stage.contains(root)) return;
      // A tab that was away, or the menu, doesn't move anybody
      const passed = Math.min(50, now - was); was = now;
      if (talk.busy()) since += passed; else if (phase === "hall" && game.tick(passed / 1000 * (game.slow ? 0.3 : 1))) { if (game.step === "shut") { onWall(game.wall); go("shut"); } else words(); }
      let show = { doors: 1, floor: game.stop.floor };
      const age = now - since;
      if (phase === "ride") {
        const floors = above.stop.floor - game.stop.floor, RIDE = rideTime(floors);
        if (age > RIDE && !loaded) since = now - RIDE;
        const part = Math.min(1, age / RIDE), first = above.stop.stuck ? -0.5 : 0, gone = first + (floors - (game.stop.stuck ? 0.5 : 0) - first) * eased(part);
        show = { doors: age < RIDE ? 1 : 1 - (age - RIDE) / OPEN * (game.stop.big ? 0.8 : 1), floor: Math.min(above.stop.floor, Math.round(above.stop.floor - gone)), shake: part < 1 ? Math.sin(now / 38) * 1.4 : 0, ride: { from: above.stop, time: above.time + age / 1000, shutAt: above.shutAt, floors, gone }, warn: (game.stop.trouble || game.stop.big) && Math.floor(now / 350) % 2 };
        if (age > RIDE + OPEN) { game.open(); go("hall"); }
      }
      if (phase === "hall") show = { doors: game.doors, floor: game.stop.stuck ? "--" : game.stop.floor, hall: true };
      if (phase === "shut" || phase === "over") show = { doors: game.monster ? 0.18 : game.caught ? 0 : 1, floor: game.stop.floor, hall: true, after: game.monster ? 0 : age / 1000, lunge: game.monster || game.caught ? Math.min(1, age / 260) : 0, age, shake: age < 260 ? Math.sin(age / 14) * 5 * (1 - age / 260) : 0 };
      size();
      const k = canvas.width / (tall ? 560 : 960);
      c.setTransform(k, 0, 0, k, tall ? -200 * k : 0, 0);
      paint(c, game, show);
      requestAnimationFrame(frame);
    };
    go("ride");
    requestAnimationFrame(frame);
  };

  /** Going down, before the ride: which building */
  const pick = (talk) => {
    const { stage } = talk;
    let last = "apartments";
    try { last = localStorage.getItem(LAST) || last; } catch (e) { /* a browser that keeps nothing */ }
    stage.innerHTML = `<div class="rd-pick"><h2><small>${esc(talk.title)}</small>Which building?</h2><div class="rd-all">${Object.entries(BUILDINGS).map(([n, b]) => { const top = best(n); return `<button data-b="${n}"><i style="background-image:url(${src(`hall_${b.halls[0]}`)})"><b style="background-image:url(${src(`${b.staff[0] || "super"}_human`)})"></b></i>${esc(b.title)}<small>${top ? `Your best: ${top}` : "Not ridden yet"}</small></button>`; }).join("")}</div><div class="rd-more">${[["endless", "Never-ending", best("endless") ? `Your best: ${best("endless")}` : "Every building, faster and faster"], ["today", "Today's ride", best("today") ? `Your best today: ${best("today")}` : "The same floors for everybody"], ["wall", "The wall in the lobby", `${wall().length} of ${CELLS.length} found`]].map(([n, l, s]) => `<button data-b="${n}">${esc(l)}<small>${esc(s)}</small></button>`).join("")}</div></div>`;
    talk.setOwn([]);
    talk.ctx.setMenu(talk.menu);
    stage.querySelectorAll("[data-b]").forEach((b) => { b.onclick = () => { if (b.dataset.b === "wall") { showWall(talk); return; } try { localStorage.setItem(LAST, b.dataset.b); } catch (e) { /* a browser that keeps nothing */ } play(talk, b.dataset.b); }; });
    (stage.querySelector(`[data-b="${last}"]`) || stage.querySelector("[data-b]")).focus();
  };
  /** The wall in the lobby: everybody ever saved, and every monster ever shut out. What isn't there yet is a shadow. */
  const PEOPLE_ALL = Object.keys(PACE), CELLS = [...PEOPLE_ALL, ...PEOPLE_ALL.map((w) => `${w}_face`), "crawler", ...Object.keys(BUILDINGS).map((b) => `big_${b}`)], WALL = "glowfin.goingdown.wall";
  const wall = () => { try { return JSON.parse(localStorage.getItem(WALL) || "[]").filter((n) => CELLS.includes(n)); } catch (e) { return []; } };
  const onWall = (names) => { try { localStorage.setItem(WALL, JSON.stringify([...new Set([...wall(), ...names])])); } catch (e) { /* a browser that keeps nothing */ } };
  const showWall = (talk) => {
    const { stage } = talk, have = wall();
    stage.innerHTML = `<div class="rd-pick"><h2><small>${have.length} of ${CELLS.length} found</small>The wall in the lobby</h2><div class="rd-wall">${CELLS.map((n, i) => `<i class="${have.includes(n) ? "" : "no"}"><b style="background-image:url(${src("wall")});background-position:${i % 9 / 8 * 100}% ${Math.floor(i / 9) / 4 * 100}%"></b></i>`).join("")}</div><button class="btn white">Back</button></div>`;
    stage.querySelector(".btn").onclick = () => pick(talk);
    stage.querySelector(".btn").focus();
  };
  const another = (talk) => ["Another ride", () => pick(talk)];

  const cap = (t) => t[0].toUpperCase() + t.slice(1);
  const HIDING = { prop_apartments: "in the trash bin", prop_hospital: "under the sheet", prop_hotel: "in the trunk", prop_school: "in the locker", prop_ship: "in the barrel" };
  /** What a monster with a trick did: [when it got in, when it didn't] */
  const tricky = (stop, m) => { const name = CALLED[m.who]; return {
    ceiling: ["It was on the ceiling the whole time.", `${cap(name)} was on the ceiling.`],
    twin: [`There were two of them. That wasn't ${name}.`, `Only one of them was ${name}.`],
    dark: ["It only moves when the lights are out.", "It only moves when the lights are out."],
    inside: [`It was hiding ${HIDING[propOf(stop)]}.`, `It was hiding ${HIDING[propOf(stop)]}.`],
    low: ["It crawled in over the floor.", "Something was crawling over the floor."],
    back: [`${cap(name)} came back changed.`, `${cap(name)} came back changed.`],
    chase: ["It was right behind them.", `${cap(name)} was right behind them.`],
    waits: ["It was waiting for you.", "It followed you all the way down."],
    gap: [stop.stuck < 0 ? "It came in from the floor above." : "It came up from the floor below.", stop.stuck < 0 ? "Something looked in from the floor above." : "Something looked in from the floor below."],
  }[m.trick]; };
  const SEEN = ["Something at the far end is watching you.", "The same one again. It follows you down.", "It's at the glass now."];
  const secs = (t) => `${Math.max(0.01, t).toFixed(2)} seconds`;
  const DRESSED = { mask: "It was only a paper mask.", helmet: "It was only a welding mask.", boxes: "Somebody human was behind those boxes." };
  /** What somebody new does for the rest of the ride */
  const joins = (who) => who && ({ doors: `${cap(CALLED[who])} oils the doors. They shut faster now.`, light: `${cap(CALLED[who])} has a light for the dark floors.`, back: `${cap(CALLED[who])} will run back for somebody, once.` })[HELPS[who]];
  /** What just happened, in two short lines */
  const verdict = (game) => {
    let [big, small] = happened(game);
    const more = !game.monster && (joins(game.joined) || (game.stop.watcher && SEEN[game.stop.watcher[1] - 1]));
    if (!game.monster && !game.left && !game.fetched && !game.big) {
      if (game.hair !== null) { big = "By a hair!"; small = `${secs(game.hair)}. ${small}`; } else if (game.squeezed && !game.reaches) big = "Squeezed in!";
    }
    return [big, more ? (small === "Nobody else was there." ? more : `${small} ${more}`) : small];
  };
  const happened = (game) => {
    if (game.big) return game.caught ? ["It pulled the doors off!", game.big.arm ? "Press faster when the last arm reaches in." : "Wait until all of its eyes are shut."] : ["It let go!", "Three hits were enough."];
    if (game.fetched) return ["Saved!", `${cap(CALLED[game.fetched[0]])} ran back for ${CALLED[game.fetched[1]]}.`];
    const m = game.stop.walkers.find((w) => w.monster), lost = game.stop.walkers.filter((w) => !w.monster).slice(-Math.max(1, game.left)).map((w) => CALLED[w.who]);
    if (game.reaches) return game.monster ? ["It got in!", "Its arm was in the doors. Press faster next time."] : ["Pushed it out!", `${cap(CALLED[game.reaches.who])} had an arm in the doors.`];
    if (game.monster && m.trick) return ["It got in!", tricky(game.stop, m)[0]];
    if (game.monster) return ["It got in!", `That wasn't ${CALLED[game.monster.who]} anymore.`];
    const odd = game.left === 1 && game.stop.walkers.filter((w) => !w.monster).pop();
    if (odd && odd.disguised) return ["Too soon!", `You left ${CALLED[odd.who]} behind. ${DRESSED[DISGUISE[odd.who]]}`];
    if (game.left) return ["Too soon!", `You left ${lost.join(" and ")} behind.`];
    if (m && m.trick) return [game.aboard ? "Just in time!" : "Good call!", tricky(game.stop, m)[1]];
    const how = m && { ceiling: "came through the ceiling", door: "broke through the door", floor: "came up through the floor" }[m.way];
    if (game.aboard && m) return ["Just in time!", `${cap(CALLED[m.who])} ${how || "didn't get in"}.`];
    if (game.aboard) return [game.aboard > 1 ? "Both are safe" : "Safe!", "Nobody else was there."];
    if (how) return ["Good call!", `${cap(CALLED[m.who])} ${how}.`];
    return ["Good call!", `${cap(CALLED[m.who])} is not ${m.who === "old" ? "herself" : "a person"} anymore.`];
  };
  const LAST = "glowfin.goingdown.building", BEST = (building) => `glowfin.goingdown.best${building === "apartments" ? "" : `.${building}`}`; // the apartments were there first
  /** The closest call there ever was here, in seconds */
  const CLOSEST = "glowfin.goingdown.closest";
  const calls = (game) => {
    if (!game.calls) return [];
    let record = false;
    if (game.closest) try { const was = Number(localStorage.getItem(CLOSEST)) || 9; record = game.closest[0] < was; if (record) localStorage.setItem(CLOSEST, Math.max(0.01, game.closest[0])); } catch (e) { /* a browser that keeps nothing */ }
    return [`${game.calls === 1 ? "One close call" : `${game.calls} close calls`}${game.closest ? `. The closest: ${secs(game.closest[0])}, on floor ${game.closest[1]}${record ? ". Your closest ever!" : ""}` : ""}`];
  };
  /** Today's best is only for today */
  const best = (building) => { try { const v = localStorage.getItem(BEST(building)); if (building !== "today") return Number(v) || 0; const [day, n] = (v || "").split(" "); return Number(day) === dayNumber() ? Number(n) || 0 : 0; } catch (e) { return 0; } };
  const ending = (game, building) => {
    const before = best(building), left = PEOPLE - game.saved, endless = game.kind === "endless", lost = game.monster || game.caught;
    if (game.saved > before) try { localStorage.setItem(BEST(building), building === "today" ? `${dayNumber()} ${game.saved}` : game.saved); } catch (e) { /* a browser that keeps nothing */ }
    return [
      game.caught ? "The big one got in" : game.monster ? "You let it in" : left ? "You made it down!" : "Everybody got out!",
      [endless ? `${game.saved} people saved, ${game.stops[0].floor - game.stop.floor} floors down` : `${game.saved} of ${PEOPLE} people saved`, ...(endless ? [] : lost ? [`The ride ended on floor ${game.stop.floor}.`] : left ? [`${left === 1 ? "One person is" : `${left} people are`} still up there.`] : []), ...calls(game), ...(game.saved > before ? ["That's your best ride!"] : [`Your best is ${before}.`])],
    ];
  };

  B.ride = { play, paint, ready, Ride, SHUT, PEOPLE, BUILDINGS, TROUBLES, TRICKS, HUNTS, LAMPS, Big, Arm, packed, unpacked };
})();
