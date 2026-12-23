/* Glowfin web: the sea friends, the same 8 animals and 8 colours as the TV and phone app. Ben's pick 2026-12-23:
   cute 3D portraits with big eyes and a smile, on a plain backdrop in their own colour (never lifelike, Ben found
   those creepy; Tower swaps the old ones saved on people's accounts, benflix_seafriends.py). The pictures are
   web/img/sea/<animal>_<colour>.jpg, with the colours in the app's order. B.seaPic(animal, colour) gives one as an
   <img>; colour -1 is the Kids rainbow.
   Everything sits in one closure: the web scripts share one scope. */
(() => {
  // The picker's colours, in the browser's own order, and the number each one has in the app
  const COL = [["#a55be0", "#1fa8e6"], ["#1fa8e6", "#3fe0e8"], ["#3fe0e8", "#2bb88f"], ["#e05bb5", "#a55be0"], ["#f0a04b", "#e0605b"], ["#5fd08a", "#1fa8e6"], ["#6c6fe8", "#a55be0"], ["#7b86b8", "#3a4270"]];
  const APP = [0, 1, 2, 5, 3, 6, 4, 7];
  const KEYS = ["fish", "whale", "octopus", "jelly", "turtle", "crab", "puffer", "star"];
  const wrap = (n) => ((n % 8) + 8) % 8;

  B.SEA_KEYS = KEYS;
  B.SEA_LABEL = { fish: "Fish", whale: "Whale", octopus: "Octopus", jelly: "Jellyfish", turtle: "Turtle", crab: "Crab", puffer: "Puffer", star: "Starfish" };
  B.SEA_COLOURS = COL;
  B.seaSrc = (animal, colour) => `web/img/sea/${colour === -1 ? "kids" : `${KEYS[wrap(animal)]}_${APP[wrap(colour)]}`}.jpg`;
  B.seaPic = (animal, colour) => `<img class="sea" src="${B.seaSrc(animal, colour)}" alt="" draggable="false" style="background-color:${colour === -1 ? "#7cc4f5" : COL[wrap(colour)][0]}">`;
})();
