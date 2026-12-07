/* Benflix web: the small helper that lets a browser install Benflix like an app (its own window and
   icon). It keeps nothing offline: every page and video still comes straight from Tower. */
"use strict";
self.addEventListener("install", () => self.skipWaiting());
self.addEventListener("activate", (e) => e.waitUntil(self.clients.claim()));
// Speed batch 3 (C6): no fetch listener, so the browser never wakes this helper for each file (it did nothing)
