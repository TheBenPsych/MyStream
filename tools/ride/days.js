#!/usr/bin/env node
// Makes server/web/ride-days.json: the floors of "Today's ride" in Going down, the elevator game. Everybody in the house
// rides the same floors on the same day, in the app and in the browser, so both read this one file. After the last day it
// starts again with the first. Run it again only when the rules of a ride change (server/web/js/bride.js):
//   node tools/ride/days.js
const fs = require("fs"), path = require("path"), vm = require("vm");
const web = path.join(__dirname, "../../server/web"), DAYS = 120;
const box = { B: {}, window: {}, document: {}, console };
box.window = box;
vm.createContext(box);
vm.runInContext(fs.readFileSync(path.join(web, "js/bride.js"), "utf8"), box);
const ride = box.B.ride, buildings = Object.keys(ride.BUILDINGS);
const days = Array.from({ length: DAYS }, (_, i) => ride.packed(new ride.Ride(buildings[i % buildings.length]), buildings[i % buildings.length]));
fs.writeFileSync(path.join(web, "ride-days.json"), JSON.stringify({ days }) + "\n");
console.log(`${DAYS} days`);
