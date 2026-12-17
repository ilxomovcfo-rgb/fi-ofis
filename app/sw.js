// FI Agents ilovasi: faqat sahifa qobig'i keshlanadi (internet yo'q bo'lsa ham ochiladi).
// Ma'lumot (?action=mobile) hech qachon keshlanmaydi.
const C = "fi-app-v10";
const SHELL = ["./", "manifest.webmanifest", "icon-192.png", "icon-512.png"];
self.addEventListener("install", (e) => { e.waitUntil(caches.open(C).then((c) => c.addAll(SHELL))); self.skipWaiting(); });
self.addEventListener("activate", (e) => {
  e.waitUntil(caches.keys().then((ks) => Promise.all(ks.filter((k) => k !== C).map((k) => caches.delete(k)))));
  self.clients.claim();
});
self.addEventListener("fetch", (e) => {
  const u = new URL(e.request.url);
  if (e.request.method !== "GET" || u.origin !== location.origin) return;
  // Avval internetdan (har doim eng yangi versiya), bo'lmasa keshdan
  e.respondWith(fetch(e.request).then((r) => {
    if (r.ok) { const cp = r.clone(); caches.open(C).then((c) => c.put(e.request, cp)); }
    return r;
  }).catch(() => caches.match(e.request, { ignoreSearch: true }).then((r) => r || caches.match("./"))));
});

// 🔔 Bildirishnoma (sql/052): ilova ochiq va ko'rinib tursa — faqat ichkarida xabar, aks holda telefon bildirishnomasi
self.addEventListener("push", (e) => {
  let d = {};
  try { d = e.data ? e.data.json() : {}; } catch { d = { title: "FI Agents", body: e.data ? e.data.text() : "" }; }
  e.waitUntil(self.clients.matchAll({ type: "window", includeUncontrolled: true }).then((cs) => {
    const f = cs.find((c) => c.focused && c.visibilityState === "visible");
    if (f) { f.postMessage({ push: d }); return; }
    return self.registration.showNotification(d.title || "FI Agents", {
      body: d.body || "", icon: "icon-192.png", tag: d.tag || undefined, renotify: !!d.tag, silent: !!d.silent,
      vibrate: d.silent ? undefined : [200, 100, 200], requireInteraction: !!d.urgent, data: { tab: d.tab || "bugun" } });
  }));
});
self.addEventListener("notificationclick", (e) => {
  e.notification.close();
  const tab = (e.notification.data && e.notification.data.tab) || "bugun";
  e.waitUntil(self.clients.matchAll({ type: "window", includeUncontrolled: true }).then((cs) => {
    const c = cs[0];
    if (c) { c.postMessage({ open: tab }); return c.focus(); }
    return self.clients.openWindow("./?t=" + tab);
  }));
});
