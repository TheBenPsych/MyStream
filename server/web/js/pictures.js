/* Glowfin web: the 100 profile pictures, the same as in the TV and phone app (Ben's pick 2026-12-23: our own characters,
   little worlds, movie night and shapes of light, every one different; they replaced the sea friends). The pictures are
   web/img/pic/<key>.jpg. The number is the app's own for that picture, so never change one. B.drawnPic(key) gives
   one as an <img>.
   Everything sits in one closure: the web scripts share one scope. */
(() => {
  const GROUPS = [
    { title: "Characters", pics: [
      [100, "astronaut", "Astronaut", "#073388"],
      [101, "wizard", "Wizard", "#32178a"],
      [102, "racer", "Racer", "#c48a10"],
      [103, "pirate", "Pirate", "#056d75"],
      [104, "popstar", "Pop star", "#70b1e1"],
      [105, "knight", "Knight", "#7e1813"],
      [106, "robot", "Robot", "#067b7c"],
      [107, "archer", "Archer", "#3b873c"],
      [108, "detective", "Detective", "#b5781c"],
      [109, "heroine", "Superhero", "#e7721a"],
      [110, "ninja", "Ninja", "#a91543"],
      [111, "viking", "Viking", "#365b84"],
      [112, "diver", "Diver", "#03849c"],
      [113, "cowboy", "Cowboy", "#86381a"],
      [114, "samurai", "Samurai", "#900b27"],
      [115, "pilot", "Pilot", "#3b84bb"],
      [156, "pharaoh", "Pharaoh", "#18949b"],
      [157, "chef", "Chef", "#dd6c62"],
      [158, "firefighter", "Firefighter", "#0d3f8d"],
      [159, "vampire", "Vampire", "#142d90"],
      [160, "alien", "Alien", "#dd6ab7"],
      [161, "disco", "Disco star", "#e98d4d"],
      [162, "rocker", "Rocker", "#5abba8"],
      [163, "spartan", "Spartan", "#4577b0"],
      [164, "queen", "Queen", "#8f47c1"],
      [165, "snowboarder", "Snowboarder", "#88c7e9"],
      [166, "magician", "Magician", "#bf102e"],
      [167, "luchador", "Wrestler", "#2386ce"]
    ] },
    { title: "Little worlds", pics: [
      [116, "castle", "Castle", "#a25ca3"],
      [117, "ship", "Pirate ship", "#a0798e"],
      [118, "cabin", "Snowy cabin", "#304ea7"],
      [119, "rocket", "Moon rocket", "#092c8f"],
      [120, "island", "Island", "#57b8e7"],
      [121, "cinema", "Cinema", "#651a9b"],
      [122, "mushrooms", "Mushroom house", "#0a7179"],
      [123, "volcano", "Volcano", "#e9672b"],
      [124, "lighthouse", "Lighthouse", "#a35b81"],
      [125, "farm", "Farm visitor", "#3321a7"],
      [126, "pagoda", "Pagoda", "#cf98bd"],
      [127, "ferris", "Ferris wheel", "#762985"],
      [128, "igloo", "Igloo", "#3b55a3"],
      [129, "treehouse", "Treehouse", "#ab9a5f"],
      [130, "city", "City at night", "#260e7a"],
      [131, "desert", "Desert", "#cd604e"],
      [132, "planet", "Planet", "#5d0e92"],
      [133, "windmill", "Windmill", "#99b1c7"],
      [134, "camp", "Campfire", "#03657d"],
      [135, "balloon", "Hot air balloon", "#6d92d6"],
      [168, "pyramids", "Pyramids", "#b1799e"],
      [169, "waterfall", "Waterfall", "#86d0d3"],
      [170, "train", "Steam train", "#ba8b97"],
      [171, "observatory", "Observatory", "#242cac"],
      [172, "dinosaur", "Dinosaur", "#c3c78e"],
      [173, "drivein", "Drive-in", "#5633cb"],
      [174, "diner", "Diner", "#9e4877"],
      [175, "submarine", "Submarine", "#48d2d6"],
      [176, "temple", "Temple", "#d3aecd"],
      [177, "candy", "Candy house", "#eeb3cf"],
      [178, "coaster", "Roller coaster", "#609feb"],
      [179, "crystals", "Crystals", "#2d0b7a"]
    ] },
    { title: "Movie night", pics: [
      [136, "popcorn", "Popcorn", "#e89428"],
      [137, "gamepad", "Controller", "#57b876"],
      [138, "glasses3d", "3D glasses", "#edb041"],
      [139, "arcade", "Arcade machine", "#1e9edd"],
      [140, "tv", "Old TV", "#ce74a9"],
      [141, "soda", "Soda", "#dc6743"],
      [142, "ticket", "Tickets", "#239b8f"],
      [143, "vinyl", "Record", "#943ec1"],
      [144, "pizza", "Pizza", "#2e9f9c"],
      [145, "clapper", "Clapperboard", "#168c94"],
      [146, "headphones", "Headphones", "#5843c4"],
      [147, "reel", "Film reel", "#d5873a"],
      [180, "moviecam", "Movie camera", "#358ed6"],
      [181, "chair", "Director's chair", "#f0bb49"],
      [182, "remote", "Remote", "#8857cf"],
      [183, "award", "Star award", "#d2466d"],
      [184, "burger", "Burger", "#74ca7d"],
      [185, "icecream", "Ice cream", "#a48ae9"],
      [186, "donut", "Donut", "#62b7d8"],
      [187, "boombox", "Boombox", "#c26dcd"],
      [188, "guitar", "Guitar", "#da6f54"],
      [189, "vhs", "Video tape", "#48b0bf"],
      [190, "dice", "Dice", "#6f5fdb"],
      [191, "sofa", "Sofa", "#3db197"]
    ] },
    { title: "Shapes of light", pics: [
      [148, "spiral", "Spiral", "#270150"],
      [149, "flame", "Flame", "#43010d"],
      [150, "wave", "Wave", "#00313b"],
      [151, "bloom", "Flower", "#370120"],
      [152, "knot", "Ribbon", "#090251"],
      [153, "sunrise", "Sunrise", "#420342"],
      [154, "orbit", "Rings", "#020d51"],
      [155, "peaks", "Mountains", "#022755"],
      [192, "star", "Star", "#452901"],
      [193, "heart", "Heart", "#460128"],
      [194, "bolt", "Lightning", "#00224d"],
      [195, "moonlight", "Moon", "#030549"],
      [196, "diamond", "Diamond", "#011d59"],
      [197, "butterfly", "Butterfly", "#330145"],
      [198, "sound", "Sound", "#160151"],
      [199, "leaf", "Leaf", "#003b2a"]
    ] }
  ];
  const ALL = new Map(GROUPS.flatMap((g) => g.pics).map(([number, key, title, back]) => [key, { number, title, back }]));
  // What each old sea friend turned into: a row per animal, in the order of the 8 old colours (the app's order)
  const OLD = [
    "planet island pirate heroine headphones tv gamepad viking",
    "wizard astronaut diver lighthouse farm castle pizza igloo",
    "cinema arcade robot detective city ninja archer city",
    "vinyl orbit wave popcorn knot bloom wave peaks",
    "spiral diver mushrooms desert cabin pagoda treehouse cabin",
    "headphones pilot ticket cowboy popstar samurai mushrooms windmill",
    "ferris windmill clapper soda rocket popstar ticket rocket",
    "knot rocket camp reel orbit sunrise robot orbit"
  ].map((row) => row.split(" "));
  const APP = [0, 1, 2, 5, 3, 6, 4, 7]; // the 8 old colours in the browser's own order, as the app numbered them

  B.PIC_GROUPS = GROUPS;
  B.picNumber = (key) => ALL.get(key).number;
  B.drawnSrc = (key) => `web/img/pic/${key}.jpg`;
  // lazy = only read once it is near the screen (for the pages that show all 100)
  B.drawnPic = (key, lazy) => `<img class="drawn"${lazy ? ' loading="lazy"' : ""} src="${B.drawnSrc(key)}" alt="" draggable="false" style="background-color:${ALL.get(key).back}">`;
  B.picBack = (key) => ALL.get(key).back;
  // Saves one of ours as this person's picture, on every TV, phone and browser
  B.savePicture = async (key) => {
    const failed = "Couldn't save that picture. Try again in a moment.";
    const pic = await fetch(B.drawnSrc(key));
    if (!pic.ok) throw new Error(failed);
    const blob = await pic.blob();
    // Jellyfin takes the picture as base64 text
    const b64 = await new Promise((done, bad) => { const r = new FileReader(); r.onload = () => done(String(r.result).split(",")[1]); r.onerror = bad; r.readAsDataURL(blob); });
    const res = await fetch(`api/web/jf/Users/${B.uid()}/Images/Primary`, { method: "POST", headers: { "X-Benflix-Token": B.me.token, "X-Benflix-Device": B.me.device, "Content-Type": "image/jpeg" }, body: b64 });
    if (!res.ok) throw new Error(failed);
    // The TV and phone app shows the picture by its number
    await B.savePrefs((c) => { c["benflix.avatar"] = String(B.picNumber(key)); }).catch(() => {});
    const me = await B.get(`/Users/${B.uid()}`);
    B.me.image = me.PrimaryImageTag; B.addProfile(B.me);
  };
  // Nobody picked one yet: always the same one for the same name, and the hot air balloon for Kids
  B.autoPic = (name, kids) => {
    if (kids) return "balloon";
    const n = Array.from(String(name || "?")).reduce((a, c) => a + c.charCodeAt(0), 0) % 8;
    return OLD[n][APP[n]];
  };
})();
