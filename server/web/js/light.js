/* Glowfin web: Light Trails (Ben 2026-12-23), the parts every page shares, the same as the TV and phone app:
   - the menu's flat icons: one line weight, one colour, a filled twin for the place you're on and the lit line
   - the section pictures (server/web/img/light): rest on another place in the menu for a third of a second and its
     picture, name and one short fact stand where the page is. Words never sit on or touch a picture.
   Everything sits in one closure: the web scripts share one scope, so nothing here is a top-level name. */

(() => {
  const esc = (t) => String(t ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));

  // name: [outline, filled, what is cut out of the filled one], on a 24 x 24 grid
  const ICONS = {
    search: ["<g fill=\"none\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><circle cx=\"10.6\" cy=\"10.6\" r=\"6.5\"/><path d=\"M15.4 15.4 20.5 20.5\"/></g>", "<g fill=\"currentColor\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><g><path d=\"M10.6 4.3a6.3 6.3 0 1 0 0 12.6a6.3 6.3 0 1 0 0-12.6z\" fill=\"none\" stroke-width=\"2.9\"/><path d=\"M15.5 15.5 20.2 20.2\" fill=\"none\" stroke-width=\"3.1\"/></g></g>", ""],
    home: ["<g fill=\"none\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><path d=\"M4 10.7 11 4.6a1.5 1.5 0 0 1 2 0l7 6.1v8a1.9 1.9 0 0 1-1.9 1.9H5.9A1.9 1.9 0 0 1 4 18.7z\"/><path d=\"M9.7 20.4v-4.7a1.1 1.1 0 0 1 1.1-1.1h2.4a1.1 1.1 0 0 1 1.1 1.1v4.7\"/></g>", "<g fill=\"currentColor\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><g mask=\"url(#lk-home)\"><path d=\"M4 10.7 11 4.6a1.5 1.5 0 0 1 2 0l7 6.1v8a1.9 1.9 0 0 1-1.9 1.9H5.9A1.9 1.9 0 0 1 4 18.7z\"/></g></g>", "<mask id=\"lk-home\" maskUnits=\"userSpaceOnUse\" x=\"0\" y=\"0\" width=\"24\" height=\"24\"><path fill=\"#fff\" stroke=\"none\" d=\"M0 0h24v24H0z\"/><g fill=\"#000\" stroke=\"#000\"><path fill=\"#000\" stroke=\"none\" d=\"M10 22v-6.4a1 1 0 0 1 1-1h2a1 1 0 0 1 1 1V22z\"/></g></mask>"],
    movies: ["<g fill=\"none\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><circle cx=\"6.1\" cy=\"7.6\" r=\"2.9\"/><circle cx=\"13\" cy=\"8.2\" r=\"2.3\"/><rect x=\"3.2\" y=\"10.5\" width=\"12.6\" height=\"9.6\" rx=\"2\"/><path d=\"M15.8 14.2l3.9-2.2a.75.75 0 0 1 1.12.65v5.7a.75.75 0 0 1-1.12.65l-3.9-2.2\"/></g>", "<g fill=\"currentColor\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><g mask=\"url(#lk-movies)\"><circle cx=\"6.1\" cy=\"7.6\" r=\"2.9\"/><circle cx=\"13\" cy=\"8.2\" r=\"2.3\"/><rect x=\"3.2\" y=\"10.5\" width=\"12.6\" height=\"9.6\" rx=\"2\"/><path d=\"M15.8 14.2l3.9-2.2a.75.75 0 0 1 1.12.65v5.7a.75.75 0 0 1-1.12.65l-3.9-2.2z\"/></g></g>", "<mask id=\"lk-movies\" maskUnits=\"userSpaceOnUse\" x=\"0\" y=\"0\" width=\"24\" height=\"24\"><path fill=\"#fff\" stroke=\"none\" d=\"M0 0h24v24H0z\"/><g fill=\"#000\" stroke=\"#000\"><circle cx=\"6.1\" cy=\"7.4\" r=\"1.15\" fill=\"#000\" stroke=\"none\"/><circle cx=\"13\" cy=\"8\" r=\"0.9\" fill=\"#000\" stroke=\"none\"/><path d=\"M16.7 11v9\" fill=\"none\" stroke-width=\"1.4\"/></g></mask>"],
    shows: ["<g fill=\"none\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><rect x=\"3\" y=\"7.4\" width=\"18\" height=\"12.6\" rx=\"2.5\"/><path d=\"M8.3 3.3 12 7.2l3.7-3.9\"/><circle cx=\"17.2\" cy=\"11.7\" r=\"1.05\" fill=\"currentColor\" stroke=\"none\"/><circle cx=\"17.2\" cy=\"15\" r=\"1.05\" fill=\"currentColor\" stroke=\"none\"/></g>", "<g fill=\"currentColor\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><g mask=\"url(#lk-shows)\"><rect x=\"3\" y=\"7.4\" width=\"18\" height=\"12.6\" rx=\"2.5\"/><path d=\"M8.3 3.3 12 7.2l3.7-3.9\" fill=\"none\" stroke-width=\"2.2\"/></g></g>", "<mask id=\"lk-shows\" maskUnits=\"userSpaceOnUse\" x=\"0\" y=\"0\" width=\"24\" height=\"24\"><path fill=\"#fff\" stroke=\"none\" d=\"M0 0h24v24H0z\"/><g fill=\"#000\" stroke=\"#000\"><circle cx=\"17.2\" cy=\"11.7\" r=\"1.2\" fill=\"#000\" stroke=\"none\"/><circle cx=\"17.2\" cy=\"15.3\" r=\"1.2\" fill=\"#000\" stroke=\"none\"/></g></mask>"],
    anime: ["<g fill=\"none\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><path d=\"M2.9 4.6c3.6 1.3 14.6 1.3 18.2 0M4.9 9.9h14.2M7.3 5.6 6.7 20.4M16.7 5.6l.6 14.8\"/></g>", "<g fill=\"currentColor\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><g><path d=\"M3.2 4.5c3.6 1.5 14 1.5 17.6 0\" fill=\"none\" stroke-width=\"3\"/><path d=\"M4.9 10.3h14.2\" fill=\"none\" stroke-width=\"2.4\"/><path d=\"M7.3 6 6.8 20M16.7 6l.5 14\" fill=\"none\" stroke-width=\"2.8\"/></g></g>", ""],
    live: ["<g fill=\"none\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><path d=\"M5.2 7.7 16.3 18.8A8.3 8.3 0 0 1 5.2 7.7z\"/><path d=\"M10.75 13.25 14.3 9.7\"/><circle cx=\"14.9\" cy=\"9.1\" r=\"1.5\" fill=\"currentColor\" stroke=\"none\"/><path d=\"M15.2 3.9a5.6 5.6 0 0 1 4.9 4.9M7 17.4 5.9 20.7M3.4 20.7h5.4\"/></g>", "<g fill=\"currentColor\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><g><path d=\"M5.2 7.7 16.3 18.8A8.3 8.3 0 0 1 5.2 7.7z\"/><path d=\"M10.75 13.25 14.3 9.7\" fill=\"none\" stroke-width=\"2.2\"/><circle cx=\"14.9\" cy=\"9.1\" r=\"2\" fill=\"currentColor\" stroke=\"none\"/><path d=\"M15.2 3.9a5.6 5.6 0 0 1 4.9 4.9\" fill=\"none\" stroke-width=\"2.3\"/><path d=\"M7 17.2 5.9 20.4M3.6 20.5h5.2\" fill=\"none\" stroke-width=\"2.2\"/></g></g>", ""],
    music: ["<g fill=\"none\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><circle cx=\"12\" cy=\"12\" r=\"8.8\"/><circle cx=\"12\" cy=\"12\" r=\"2.7\"/><path d=\"M12 6.3a5.7 5.7 0 0 1 5.7 5.7\"/></g>", "<g fill=\"currentColor\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><g mask=\"url(#lk-music)\"><circle cx=\"12\" cy=\"12\" r=\"8.8\"/></g></g>", "<mask id=\"lk-music\" maskUnits=\"userSpaceOnUse\" x=\"0\" y=\"0\" width=\"24\" height=\"24\"><path fill=\"#fff\" stroke=\"none\" d=\"M0 0h24v24H0z\"/><g fill=\"#000\" stroke=\"#000\"><circle cx=\"12\" cy=\"12\" r=\"2.6\" fill=\"none\" stroke-width=\"1.5\"/><path d=\"M12 6.2a5.8 5.8 0 0 1 5.8 5.8M12 17.8a5.8 5.8 0 0 1-5.8-5.8\" fill=\"none\" stroke-width=\"1.5\"/></g></mask>"],
    games: ["<g fill=\"none\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><path d=\"M7.7 6.2h8.6a5 5 0 0 1 4.9 4.1l.9 5.1a2.75 2.75 0 0 1-4.8 2.3l-2-2.2H8.7l-2 2.2a2.75 2.75 0 0 1-4.8-2.3l.9-5.1a5 5 0 0 1 4.9-4.1z\"/><path d=\"M8.2 8.9v3.6M6.4 10.7h3.6\"/><circle cx=\"16.9\" cy=\"9.5\" r=\"1.05\" fill=\"currentColor\" stroke=\"none\"/><circle cx=\"14.9\" cy=\"11.9\" r=\"1.05\" fill=\"currentColor\" stroke=\"none\"/></g>", "<g fill=\"currentColor\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><g mask=\"url(#lk-games)\"><path d=\"M7.7 6.2h8.6a5 5 0 0 1 4.9 4.1l.9 5.1a2.75 2.75 0 0 1-4.8 2.3l-2-2.2H8.7l-2 2.2a2.75 2.75 0 0 1-4.8-2.3l.9-5.1a5 5 0 0 1 4.9-4.1z\"/></g></g>", "<mask id=\"lk-games\" maskUnits=\"userSpaceOnUse\" x=\"0\" y=\"0\" width=\"24\" height=\"24\"><path fill=\"#fff\" stroke=\"none\" d=\"M0 0h24v24H0z\"/><g fill=\"#000\" stroke=\"#000\"><path d=\"M8.2 8.9v3.6M6.4 10.7h3.6\" fill=\"none\" stroke-width=\"1.7\"/><circle cx=\"16.9\" cy=\"9.5\" r=\"1.2\" fill=\"#000\" stroke=\"none\"/><circle cx=\"14.9\" cy=\"11.9\" r=\"1.2\" fill=\"#000\" stroke=\"none\"/></g></mask>"],
    books: ["<g fill=\"none\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><path d=\"M12 6.3C9.9 4.8 7 4.2 3.7 4.3a.9.9 0 0 0-.9.9v12.2a.9.9 0 0 0 .9.9c3.3-.1 6.2.5 8.3 2 2.1-1.5 5-2.1 8.3-2a.9.9 0 0 0 .9-.9V5.2a.9.9 0 0 0-.9-.9C17 4.2 14.1 4.8 12 6.3z\"/><path d=\"M12 6.3v14\"/></g>", "<g fill=\"currentColor\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><g mask=\"url(#lk-books)\"><path d=\"M12 6.3C9.9 4.8 7 4.2 3.7 4.3a.9.9 0 0 0-.9.9v12.2a.9.9 0 0 0 .9.9c3.3-.1 6.2.5 8.3 2 2.1-1.5 5-2.1 8.3-2a.9.9 0 0 0 .9-.9V5.2a.9.9 0 0 0-.9-.9C17 4.2 14.1 4.8 12 6.3z\"/></g></g>", "<mask id=\"lk-books\" maskUnits=\"userSpaceOnUse\" x=\"0\" y=\"0\" width=\"24\" height=\"24\"><path fill=\"#fff\" stroke=\"none\" d=\"M0 0h24v24H0z\"/><g fill=\"#000\" stroke=\"#000\"><path d=\"M12 7v15\" fill=\"none\" stroke-width=\"1.6\"/></g></mask>"],
    requests: ["<g fill=\"none\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><path d=\"M20 3.2 3.5 8.7a.75.75 0 0 0-.08 1.39l6.88 3.27a.75.75 0 0 1 .35.35l3.27 6.88a.75.75 0 0 0 1.39-.08L20.8 4a.63.63 0 0 0-.8-.8z\"/><path d=\"M10.6 13.4 14.8 9.2\"/></g>", "<g fill=\"currentColor\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><g mask=\"url(#lk-requests)\"><path d=\"M20 3.2 3.5 8.7a.75.75 0 0 0-.08 1.39l6.88 3.27a.75.75 0 0 1 .35.35l3.27 6.88a.75.75 0 0 0 1.39-.08L20.8 4a.63.63 0 0 0-.8-.8z\"/></g></g>", "<mask id=\"lk-requests\" maskUnits=\"userSpaceOnUse\" x=\"0\" y=\"0\" width=\"24\" height=\"24\"><path fill=\"#fff\" stroke=\"none\" d=\"M0 0h24v24H0z\"/><g fill=\"#000\" stroke=\"#000\"><path d=\"M10 14 15 9\" fill=\"none\" stroke-width=\"1.6\"/></g></mask>"],
    mine: ["<g fill=\"none\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><path d=\"M6.5 10.5V6.9a3.1 3.1 0 0 1 3.1-3.1h4.8a3.1 3.1 0 0 1 3.1 3.1v3.6\"/><path d=\"M4.7 10.3a2.15 2.15 0 0 1 2.15 2.15v2.25h10.3v-2.25a2.15 2.15 0 1 1 3.05 1.96v3.09a1.7 1.7 0 0 1-1.7 1.7H5.5a1.7 1.7 0 0 1-1.7-1.7v-3.09a2.15 2.15 0 0 1 .9-4.11z\"/><path d=\"M6.7 19.3v1.5M17.3 19.3v1.5\"/></g>", "<g fill=\"currentColor\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><g><path fill=\"currentColor\" stroke=\"none\" d=\"M5.6 9V6.9a4 4 0 0 1 4-4h4.8a4 4 0 0 1 4 4V9a3.7 3.7 0 0 0-2.7 3.5v.8H8.3v-.8A3.7 3.7 0 0 0 5.6 9z\"/><path d=\"M4.7 10.3a2.15 2.15 0 0 1 2.15 2.15v2.25h10.3v-2.25a2.15 2.15 0 1 1 3.05 1.96v3.09a1.7 1.7 0 0 1-1.7 1.7H5.5a1.7 1.7 0 0 1-1.7-1.7v-3.09a2.15 2.15 0 0 1 .9-4.11z\"/><path d=\"M6.7 19.3v1.5M17.3 19.3v1.5\" fill=\"none\" stroke-width=\"2.2\"/></g></g>", ""],
    settings: ["<g fill=\"none\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><path d=\"M6 3.7v7.8M6 17v3.3M12 3.7v2M12 11.2v9.1M18 3.7v6.5M18 15.7v4.6\"/><circle cx=\"6\" cy=\"14.25\" r=\"2.6\"/><circle cx=\"12\" cy=\"8.45\" r=\"2.6\"/><circle cx=\"18\" cy=\"12.95\" r=\"2.6\"/></g>", "<g fill=\"currentColor\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><g><path d=\"M6 3.7v16.6M12 3.7v16.6M18 3.7v16.6\" fill=\"none\" stroke-width=\"2.2\"/><circle cx=\"6\" cy=\"14.25\" r=\"2.7\"/><circle cx=\"12\" cy=\"8.45\" r=\"2.7\"/><circle cx=\"18\" cy=\"12.95\" r=\"2.7\"/></g></g>", ""],
    server: ["<g fill=\"none\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><rect x=\"5\" y=\"3\" width=\"14\" height=\"18\" rx=\"2.4\"/><path d=\"M5 9h14M5 15h14\"/><circle cx=\"8.7\" cy=\"6\" r=\"1.05\" fill=\"currentColor\" stroke=\"none\"/><circle cx=\"8.7\" cy=\"12\" r=\"1.05\" fill=\"currentColor\" stroke=\"none\"/><circle cx=\"8.7\" cy=\"18\" r=\"1.05\" fill=\"currentColor\" stroke=\"none\"/></g>", "<g fill=\"currentColor\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><g mask=\"url(#lk-server)\"><rect x=\"5\" y=\"3\" width=\"14\" height=\"18\" rx=\"2.4\"/></g></g>", "<mask id=\"lk-server\" maskUnits=\"userSpaceOnUse\" x=\"0\" y=\"0\" width=\"24\" height=\"24\"><path fill=\"#fff\" stroke=\"none\" d=\"M0 0h24v24H0z\"/><g fill=\"#000\" stroke=\"#000\"><path d=\"M3 9h18M3 15h18\" fill=\"none\" stroke-width=\"1.5\"/><circle cx=\"8.7\" cy=\"5.9\" r=\"1.1\" fill=\"#000\" stroke=\"none\"/><circle cx=\"8.7\" cy=\"12\" r=\"1.1\" fill=\"#000\" stroke=\"none\"/><circle cx=\"8.7\" cy=\"18.1\" r=\"1.1\" fill=\"#000\" stroke=\"none\"/></g></mask>"],
    help: ["<g fill=\"none\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><circle cx=\"12\" cy=\"12\" r=\"8.8\"/><circle cx=\"12\" cy=\"12\" r=\"3.7\"/><path d=\"M5.78 5.78 9.38 9.38M14.62 14.62l3.6 3.6M18.22 5.78l-3.6 3.6M9.38 14.62l-3.6 3.6\"/></g>", "<g fill=\"currentColor\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><g mask=\"url(#lk-help)\"><circle cx=\"12\" cy=\"12\" r=\"8.8\"/></g></g>", "<mask id=\"lk-help\" maskUnits=\"userSpaceOnUse\" x=\"0\" y=\"0\" width=\"24\" height=\"24\"><path fill=\"#fff\" stroke=\"none\" d=\"M0 0h24v24H0z\"/><g fill=\"#000\" stroke=\"#000\"><circle cx=\"12\" cy=\"12\" r=\"2.9\" fill=\"#000\" stroke=\"none\"/><path d=\"M4 4 20 20M20 4 4 20\" fill=\"none\" stroke-width=\"1.6\"/></g></mask>"],
    update: ["<g fill=\"none\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><path d=\"M12 3.6v11.2M7.5 10.5l4.5 4.5 4.5-4.5M3.7 14.7v3.5a2.2 2.2 0 0 0 2.2 2.2h12.2a2.2 2.2 0 0 0 2.2-2.2v-3.5\"/></g>", "<g fill=\"currentColor\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><g><path d=\"M12 3.9v10.4M7.4 10.2l4.6 4.6 4.6-4.6M3.9 14.7v3.3a2.1 2.1 0 0 0 2.1 2.1h12a2.1 2.1 0 0 0 2.1-2.1v-3.3\" fill=\"none\" stroke-width=\"2.8\"/></g></g>", ""],
    switch: ["<g fill=\"none\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><circle cx=\"9\" cy=\"8\" r=\"3.5\"/><path d=\"M2.7 19.9a6.3 6.3 0 0 1 12.6 0M15.5 4.7a3.5 3.5 0 0 1 0 6.6M17.7 14.3a6.3 6.3 0 0 1 3.7 5.6\"/></g>", "<g fill=\"currentColor\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><g><circle cx=\"9\" cy=\"8\" r=\"3.5\"/><path d=\"M2.7 19.9a6.3 6.3 0 0 1 12.6 0z\"/><path d=\"M15.7 4.8a3.5 3.5 0 0 1 0 6.4M18 14.6a6.3 6.3 0 0 1 3.3 5.3\" fill=\"none\" stroke-width=\"2.3\"/></g></g>", ""],
    party: ["<g fill=\"none\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><rect x=\"3.5\" y=\"3.5\" width=\"17\" height=\"17\" rx=\"4\"/><circle cx=\"8.3\" cy=\"8.3\" r=\"1.15\" fill=\"currentColor\" stroke=\"none\"/><circle cx=\"15.7\" cy=\"8.3\" r=\"1.15\" fill=\"currentColor\" stroke=\"none\"/><circle cx=\"12\" cy=\"12\" r=\"1.15\" fill=\"currentColor\" stroke=\"none\"/><circle cx=\"8.3\" cy=\"15.7\" r=\"1.15\" fill=\"currentColor\" stroke=\"none\"/><circle cx=\"15.7\" cy=\"15.7\" r=\"1.15\" fill=\"currentColor\" stroke=\"none\"/></g>", "<g fill=\"currentColor\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><g mask=\"url(#lk-party)\"><rect x=\"3.5\" y=\"3.5\" width=\"17\" height=\"17\" rx=\"4\"/></g></g>", "<mask id=\"lk-party\" maskUnits=\"userSpaceOnUse\" x=\"0\" y=\"0\" width=\"24\" height=\"24\"><path fill=\"#fff\" stroke=\"none\" d=\"M0 0h24v24H0z\"/><g fill=\"#000\" stroke=\"#000\"><circle cx=\"8.3\" cy=\"8.3\" r=\"1.4\" fill=\"#000\" stroke=\"none\"/><circle cx=\"15.7\" cy=\"8.3\" r=\"1.4\" fill=\"#000\" stroke=\"none\"/><circle cx=\"12\" cy=\"12\" r=\"1.4\" fill=\"#000\" stroke=\"none\"/><circle cx=\"8.3\" cy=\"15.7\" r=\"1.4\" fill=\"#000\" stroke=\"none\"/><circle cx=\"15.7\" cy=\"15.7\" r=\"1.4\" fill=\"#000\" stroke=\"none\"/></g></mask>"],
    more: ["<g fill=\"none\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><rect x=\"3.7\" y=\"3.7\" width=\"6.5\" height=\"6.5\" rx=\"1.9\"/><rect x=\"13.8\" y=\"3.7\" width=\"6.5\" height=\"6.5\" rx=\"1.9\"/><rect x=\"3.7\" y=\"13.8\" width=\"6.5\" height=\"6.5\" rx=\"1.9\"/><rect x=\"13.8\" y=\"13.8\" width=\"6.5\" height=\"6.5\" rx=\"1.9\"/></g>", "<g fill=\"currentColor\" stroke-width=\"1.7\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><g><rect x=\"3.7\" y=\"3.7\" width=\"6.5\" height=\"6.5\" rx=\"1.9\"/><rect x=\"13.8\" y=\"3.7\" width=\"6.5\" height=\"6.5\" rx=\"1.9\"/><rect x=\"3.7\" y=\"13.8\" width=\"6.5\" height=\"6.5\" rx=\"1.9\"/><rect x=\"13.8\" y=\"13.8\" width=\"6.5\" height=\"6.5\" rx=\"1.9\"/></g></g>", ""],
  };
  // The holes, as one hidden set for the whole page
  const masks = () => {
    if (document.getElementById("lkMasks")) return;
    document.body.insertAdjacentHTML("beforeend", `<svg id="lkMasks" width="0" height="0" style="position:absolute" aria-hidden="true"><defs>${Object.values(ICONS).map((x) => x[2]).join("")}</defs></svg>`);
  };
  B.lightIcon = (n) => {
    const x = ICONS[n];
    if (!x) return "";
    masks();
    return `<svg class="i li" viewBox="0 0 24 24" aria-hidden="true"><g class="ll">${x[0]}</g><g class="ls">${x[1]}</g></svg>`;
  };

  // ---------- section pictures ----------
  B.lightArt = (name, cls) => `<img class="lart ${cls || ""}" src="web/img/light/${name}.webp" alt="" decoding="async">`;
  const WORDS = {
    search: ["search", "Movies, shows, songs, books, games and channels"],
    home: ["home", "What you're watching and what's new"],
    movies: ["movies", "Films for any night"],
    shows: ["shows", "Series and episodes"],
    anime: ["anime", "Anime shows and movies"],
    live: ["live", "Channels playing now"],
    music: ["music", "Your songs and playlists"],
    games: ["games", "Play together or on your own"],
    books: ["books", "Read and listen"],
    requests: ["requests", "Ask for anything that's missing"],
    update: ["update", "A new version is ready"],
    me: ["mine", "Your hours, your settings and the server"],
  };
  // How many of each there are, counted once a visit, the first time the menu is used
  let counted = "";
  const count = () => {
    const me = B.me && B.me.id;
    if (!me || counted === me || !B.libs) return;
    counted = me;
    const many = (n, one, more) => (n === 1 ? `1 ${one}` : `${n.toLocaleString("en-US")} ${more}`);
    const total = (libs, type) => Promise.all(libs.map((l) => B.get(`/Items?userId=${B.uid()}&ParentId=${l.Id}&IncludeItemTypes=${type}&Recursive=true&Limit=0&EnableTotalRecordCount=true`)))
      .then((all) => all.reduce((n, r) => n + (r.TotalRecordCount || 0), 0));
    const say = (key, n, one, more) => { if (n > 0) { WORDS[key] = [WORDS[key][0], many(n, one, more)]; if (shown === key) words(key); } };
    (async () => {
      const [movies, shows, views] = await Promise.all([B.libs("movies"), B.libs("shows"), B.views()]);
      const plain = (l) => !B.isAnimeLib(l), anime = (l) => B.isAnimeLib(l);
      total(movies.filter(plain), "Movie").then((n) => say("movies", n, "movie", "movies")).catch(() => {});
      total(shows.filter(plain), "Series").then((n) => say("shows", n, "show", "shows")).catch(() => {});
      Promise.all([total(movies.filter(anime), "Movie"), total(shows.filter(anime), "Series")]).then(([a, b]) => say("anime", a + b, "title", "titles")).catch(() => {});
      total(views.filter((v) => v.CollectionType === "music"), "Audio").then((n) => say("music", n, "song", "songs")).catch(() => {});
    })().catch(() => { counted = ""; });
  };

  const REST = 320, PICTURE = 260;
  let door = null, shown = "", names = {}, timer = 0;
  const words = (key) => {
    door.querySelector("h2").textContent = names[key] || "";
    door.querySelector("p").textContent = WORDS[key][1];
  };
  const picture = (key) => {
    const old = door.querySelector(".lart"), box = document.createElement("div");
    box.innerHTML = B.lightArt(WORDS[key][0]);
    if (old) old.replaceWith(box.firstChild); else door.prepend(box.firstChild);
  };
  // key: the place you rested on (null = none), name: what the menu calls it
  B.sectionDoor = (key, name) => {
    clearTimeout(timer);
    if (!key || !WORDS[key]) {
      shown = "";
      if (door) door.classList.remove("on");
      return;
    }
    names[key] = name;
    count();
    if (!door || !door.isConnected) {
      door = document.createElement("div");
      door.className = "secdoor"; door.setAttribute("aria-hidden", "true");
      door.innerHTML = "<div><h2></h2><p></p></div>";
      document.body.appendChild(door);
    }
    // Once one is up the words change at once, and the picture follows when you stop
    if (shown) { shown = key; words(key); timer = setTimeout(() => picture(key), PICTURE); return; }
    timer = setTimeout(() => { shown = key; words(key); picture(key); door.classList.add("on"); }, REST);
  };

  // ---------- every title brings its colours (Ben 2026-12-24) ----------
  // Home takes them from the picture of the title you're on: the page gets its main colour, so dark that words read as
  // well as on black, and the logo's five lines run from its main colour to its second one. A black and white picture
  // gives silver lines on the usual page. The app works them out the same way (TitleColors.kt).
  const WIDE = 48, TALL = 27;
  const clamp = (v, low, high) => Math.min(high, Math.max(low, v));
  const rgb = (h, s, l) => {
    const a = s * Math.min(l, 1 - l);
    return [0, 8, 4].map((n) => { const k = (n + h / 30) % 12; return Math.round(255 * (l - a * Math.max(-1, Math.min(k - 3, 9 - k, 1)))); });
  };
  const between = (a, b) => Array.from({ length: 5 }, (_, i) => a.map((v, k) => Math.round(v + (b[k] - v) * i / 4)));
  const SILVER = { ground: null, lines: between([213, 216, 223], [110, 116, 128]) };
  const colorsOf = (px) => {
    const bins = Array.from({ length: 12 }, () => ({ w: 0, x: 0, y: 0, s: 0 }));
    for (let i = 0; i < px.length; i += 4) {
      const r = px[i] / 255, g = px[i + 1] / 255, b = px[i + 2] / 255;
      const top = Math.max(r, g, b), low = Math.min(r, g, b), light = (top + low) / 2, gap = top - low;
      if (gap <= 0 || light < 0.1 || light > 0.94) continue;
      const s = gap / (1 - Math.abs(2 * light - 1));
      if (s < 0.16) continue;
      const sixth = top === r ? ((g - b) / gap + 6) % 6 : top === g ? (b - r) / gap + 2 : (r - g) / gap + 4;
      const bin = bins[Math.floor(sixth * 2) % 12], turn = sixth * Math.PI / 3;
      bin.w += gap; bin.x += Math.cos(turn) * gap; bin.y += Math.sin(turn) * gap; bin.s += s * gap;
    }
    if (bins.reduce((n, x) => n + x.w, 0) / (px.length / 4) < 0.03) return SILVER;
    const hue = (x) => (Math.atan2(x.y, x.x) * 180 / Math.PI + 360) % 360;
    const apart = (a, b) => { const d = Math.abs(a - b); return Math.min(d, 360 - d); };
    const ranked = bins.slice().sort((a, b) => b.w - a.w), main = ranked[0], h = hue(main), s = main.s / main.w;
    // The second colour: there is enough of it, and the further from the main one the better
    const other = ranked.filter((x) => x.w >= main.w * 0.15 && apart(hue(x), h) >= 40).sort((a, b) => b.w * apart(hue(b), h) - a.w * apart(hue(a), h))[0];
    return {
      ground: rgb(h, 0.14 + 0.2 * Math.min(1, s), 0.075),
      lines: between(rgb(h, clamp(s, 0.3, 0.85), 0.74), rgb(other ? hue(other) : (h + 30) % 360, clamp(other ? other.s / other.w : s, 0.3, 0.75), 0.58)),
    };
  };
  // img = a loaded picture, or null for the page's usual colours. cover = the title's cover: a dark or gray picture has
  // no colours of its own, so they come from there then (Ben 2027-01-02, the app: HomePicture.kt)
  const GLOW = [[79, 227, 224], [63, 192, 234], [74, 150, 238], [111, 120, 236], [157, 94, 230]];
  let leaving = 0, lines = GLOW;
  B.titleLight = (img, cover) => {
    clearTimeout(leaving);
    const src = (img && img.src) || "", turn = ++lit;
    if (!src || known.has(src)) return paint(src ? known.get(src) : null);
    const show = (c) => {
      if (turn !== lit) return;
      if (c !== SILVER || !cover) return paint(c);
      const small = new Image();
      small.onload = () => { const own = keep(src, small); if (turn === lit) paint(own); };
      small.onerror = () => { if (turn === lit) paint(c); };
      small.src = B.readable(cover);
    };
    const small = B.readable(src);
    if (small === src) return show(keep(src, img));
    // The colours of the title before stay until this one's are read
    const copy = new Image();
    copy.onload = () => show(keep(src, copy));
    copy.onerror = () => { if (turn === lit) paint(null); };
    copy.src = small;
  };
  const known = new Map();
  let lit = 0;
  const keep = (src, img) => {
    let c = null;
    try {
      const cv = document.createElement("canvas");
      cv.width = WIDE; cv.height = TALL;
      const cx = cv.getContext("2d", { willReadFrequently: true });
      cx.drawImage(img, 0, 0, WIDE, TALL);
      c = colorsOf(cx.getImageData(0, 0, WIDE, TALL).data);
    } catch (e) { /* a picture from another site can't be read: the usual colours */ }
    if (known.size > 300) known.clear();
    if (!src.startsWith("data:")) known.set(src, c);
    return c;
  };
  const paint = (c) => {
    const root = document.documentElement, put = (name, v) => (v ? root.style.setProperty(name, v) : root.style.removeProperty(name));
    // (the glass look has its own colour behind the page, and phones have no picture up here)
    const plain = /(^| )(th-glass|kids|touch)( |$)/.test(root.className) || innerWidth <= 760;
    const ground = !plain && c && c.ground;
    put("--tray", ground && `rgb(${ground})`);
    put("--trayrgb", ground && ground.join(","));
    for (let i = 0; i < 5; i++) put("--hl" + i, c && `rgb(${c.lines[i]})`);
    lines = (c && c.lines) || GLOW;
  };

  // One low wave, each line the same way below the one before (the app draws the same ones: HomePicture.kt)
  const LINES = '<svg class="hlines" viewBox="0 0 660 32" preserveAspectRatio="none" aria-hidden="true"><path d="M0 20.4C62 20.4 135 15.2 187.5 11.0C254 6.4 300 3.3 394 7.4C445.5 10.0 549 16.7 660 4.8"/><path d="M0 20.8C62 21.6 135 17.8 187.5 13.6C254 9.0 300 5.9 394 10.0C445.5 12.6 549 19.3 660 7.4"/><path d="M0 21.2C62 22.7 135 20.4 187.5 16.2C254 11.6 300 8.5 394 12.6C445.5 15.2 549 21.9 660 10.0"/><path d="M0 21.6C62 23.9 135 23.0 187.5 18.8C254 14.2 300 11.1 394 15.2C445.5 17.8 549 24.5 660 12.6"/><path d="M0 22.0C62 25.1 135 25.6 187.5 21.4C254 16.8 300 13.7 394 17.8C445.5 20.4 549 27.1 660 15.2"/></svg>';
  B.LIGHT_LINES = LINES;
  // Leaving a page with a title's picture: its colours stay a moment, so the next page can go straight on to its own
  B.lightLeave = () => B.onLeave(() => { clearTimeout(leaving); leaving = setTimeout(() => B.titleLight(null), 300); });

  // ---------- Music, Books and Games (part 3, Ben 2026-12-26) ----------
  // The page takes the colours of the cover you're on, and one line of light at the top right tells you something: the
  // song that plays, how far you are in the book, or the best three scores (the app: LightLines.kt)
  let coverNow = "";
  B.coverLight = (src) => {
    coverNow = src || "";
    if (!src) return B.titleLight(null);
    src = B.readable(src);
    coverNow = src;
    const img = new Image();
    // (a picture from another site, like a cover in Requests, may only be read when that site says so)
    if (/^https?:/.test(src) && !src.startsWith(location.origin)) img.crossOrigin = "anonymous";
    img.onload = () => { if (coverNow === src) B.titleLight(img); };
    img.onerror = () => { if (coverNow === src) B.titleLight(null); };
    img.src = src;
  };
  // A song as five lines: bright up to where it is, dim after that, a white mark between them. Every song has its own wave.
  B.songWave = (canvas, song, at) => {
    if (!canvas || !canvas.clientWidth) return;
    const px = devicePixelRatio || 1, w = Math.round(canvas.clientWidth * px), h = Math.round(canvas.clientHeight * px);
    if (canvas.width !== w) canvas.width = w;
    if (canvas.height !== h) canvas.height = h;
    const g = canvas.getContext("2d"), middle = h / 2, x = clamp(at, 0, 1) * w;
    let turn = 0;
    for (const ch of String(song)) turn = (turn * 31 + ch.charCodeAt(0)) % 628;
    turn /= 100;
    g.clearRect(0, 0, w, h);
    g.lineWidth = 1.6 * px; g.lineJoin = "round";
    const draw = (from, to, strength) => {
      g.save(); g.beginPath(); g.rect(from, 0, to - from, h); g.clip(); g.globalAlpha = strength;
      lines.forEach((color, line) => {
        g.beginPath();
        for (let i = 0; i <= 160; i++) {
          const t = i / 160, loud = (0.35 + 0.65 * Math.abs(Math.sin(t * 9.4 + turn))) * Math.pow(Math.max(0, Math.sin(t * Math.PI)), 0.45);
          const swing = 0.72 * Math.sin(t * 21 + turn * 2 + line * 0.52) + 0.28 * Math.sin(t * 47 + turn + line * 0.8);
          g.lineTo(t * w, middle + (swing * loud * 0.84 + (line - 2) * 0.05) * middle);
        }
        g.strokeStyle = `rgb(${color})`; g.stroke();
      });
      g.restore();
    };
    draw(x, w, 0.28); draw(0, x, 1);
    g.fillStyle = "#fff"; g.fillRect(clamp(x - px, 0, w - 2 * px), 0, 2 * px, h);
  };
  B.readLine = (words, part) => `<div class="lline"><span>${esc(words)}</span><i class="lread" style="--at:${clamp(part, 0, 1)}"><b></b></i></div>`;
  // The best is at the right end, the others as far along as their score is of it, but never on top of each other
  B.scoreLine = (scores) => {
    const best = scores.filter((s) => s.score > 0).sort((a, b) => a.score - b.score).slice(-3);
    if (!best.length) return "";
    const at = best.map((s) => s.score / best[best.length - 1].score);
    for (let i = at.length - 2; i >= 0; i--) at[i] = Math.min(at[i], at[i + 1] - 0.32);
    return `<div class="lline lbest"><span>Best scores</span><i class="lscore">${best.map((s, i) => `<b style="--at:${Math.max(0, at[i])}"><em>${s.score.toLocaleString()}</em><small>${esc(s.name)}</small></b>`).join("")}</i></div>`;
  };

  // Home, Movies, Shows and Anime (part 2, Ben 2026-12-26): one page, each with its own rows. The words and the picture
  // on the lines stand at the top, and only the rows under them scroll. Kids keeps its own look.
  B.lightDoor = (name, color, grow) => {
    const kids = B.me && B.me.kids, rows = `<div class="rows" id="rows">${B.spinner("rows")}</div>`;
    B.page().innerHTML = B.top(name, color) + (kids ? B.doorTop(false) + rows : `<div class="home ghome${grow ? " grow" : ""}">${B.doorTop(true)}${rows}</div>`);
    if (kids) return;
    document.getElementById("doorTop").insertAdjacentHTML("beforeend", LINES);
    B.lightLeave();
  };
})();
