// tm-sw-ts: 1797959136
/* tm-sw-upd-hook */
self.addEventListener("message", (e) => {
  if (e.data === "SKIP_WAITING" || (e.data && e.data.type === "SKIP_WAITING")) {
    self.skipWaiting();
  }
});
self.addEventListener("fetch", (e) => {
  try {
    const u = new URL(e.request.url);
    if (u.searchParams.has("_chk") || u.searchParams.has("_upd")) {
      e.respondWith(fetch(e.request, { cache: "no-store" }));
      e.stopImmediatePropagation();
    }
  } catch (_) {}
});
/* /tm-sw-upd-hook */
// curve-ui-ts: 1797828305
// swipe-back-ts: 1797827965
const CACHE_NAME = "tempmail-pwa-v11";
const SHELL_ASSETS = [
  "./",
  "./index.html",
  "./manifest.webmanifest",
  "./icon-192.png",
  "./icon-512.png"
];

self.addEventListener("install", (event) => {
  event.waitUntil(
    caches.open(CACHE_NAME).then((cache) =>
      Promise.all(
        SHELL_ASSETS.map((u) =>
          fetch(u, { cache: "no-cache" }).then((r) => cache.put(u, r))
        )
      )
    )
  );
  self.skipWaiting();
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    caches.keys().then((keys) =>
      Promise.all(keys.filter((k) => k !== CACHE_NAME).map((k) => caches.delete(k)))
    )
  );
  self.clients.claim();
});

self.addEventListener("fetch", (event) => {
  const req = event.request;
  if (req.method !== "GET") return;
  const url = new URL(req.url);
  if (url.origin !== self.location.origin) return;

  event.respondWith(
    fetch(req, { cache: "no-cache" })
      .then((res) => {
        if (res && res.status === 200) {
          const copy = res.clone();
          caches.open(CACHE_NAME).then((cache) => cache.put(req, copy));
        }
        return res;
      })
      .catch(() => caches.match(req).then((hit) => hit || caches.match("./index.html")))
  );
});
