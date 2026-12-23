// FI Agents ilovasi: faqat sahifa qobig'i keshlanadi (internet yo'q bo'lsa ham ochiladi).
// Ma'lumot (?action=mobile) hech qachon keshlanmaydi.
const C = "fi-app-v11";
const SHELL = ["./", "manifest.webmanifest", "icon-192.png", "icon-512.png"];
const RINGF = "https://bxymbjigkvdeenqqgxot.supabase.co/functions/v1/fi-ring";
self.addEventListener("install", (e) => { e.waitUntil(caches.open(C).then((c) => c.addAll(SHELL))); self.skipWaiting(); });
self.addEventListener("activate", (e) => {
  e.waitUntil(caches.keys().then((ks) => Promise.all(ks.filter((k) => k !== C && k !== "fi-meta").map((k) => caches.delete(k)))));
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

// 📞 Qo'ng'iroq holatini ilovani ochmasdan yozish (⏰ Keyinroq). Token faqat shu qurilmadagi keshda (sahifa yozadi).
async function ringSet(id, holat) {
  try {
    const t = await (await caches.open("fi-meta")).match("token");
    const token = t ? await t.text() : "";
    if (!token) return;
    await fetch(RINGF, { method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ op: "ring_set", token, id, holat }) });
  } catch { /* tarmoq yo'q — server baribir 4 marta jiringlab to'xtaydi */ }
}

// 🔔 Bildirishnoma (sql/052): ilova ochiq va ko'rinib tursa — faqat ichkarida xabar, aks holda telefon bildirishnomasi.
// 📞 Qo'ng'iroq (sql/066): uzoq tebranish, «Javob berish» / «Keyinroq» tugmalari, bosilmaguncha turadi.
self.addEventListener("push", (e) => {
  let d = {};
  try { d = e.data ? e.data.json() : {}; } catch { d = { title: "FI Agents", body: e.data ? e.data.text() : "" }; }
  e.waitUntil(self.clients.matchAll({ type: "window", includeUncontrolled: true }).then((cs) => {
    const f = cs.find((c) => c.focused && c.visibilityState === "visible");
    if (f) { f.postMessage({ push: d }); return; }
    if (d.call) {
      return self.registration.showNotification(d.title || "📞 Qo'ng'iroq", {
        body: d.body || "", icon: "icon-192.png", badge: "icon-192.png", tag: d.tag, renotify: true, requireInteraction: true,
        vibrate: [900, 400, 900, 400, 900, 400, 900], silent: false,
        actions: [{ action: "javob", title: "📞 Javob berish" }, { action: "keyin", title: "⏰ Keyinroq" }],
        data: { ring: d.ring, call: true } });
    }
    return self.registration.showNotification(d.title || "FI Agents", {
      body: d.body || "", icon: "icon-192.png", tag: d.tag || undefined, renotify: !!d.tag, silent: !!d.silent,
      vibrate: d.silent ? undefined : [200, 100, 200], requireInteraction: !!d.urgent,
      data: { tab: d.tab || "bugun", ring: d.ring || 0 } });
  }));
});
self.addEventListener("notificationclick", (e) => {
  e.notification.close();
  const data = e.notification.data || {};
  if (data.call && e.action === "keyin") { e.waitUntil(ringSet(data.ring, "keyin")); return; }
  if (data.call) {                                 // «Javob berish» yoki bildirishnomaning o'zi
    e.waitUntil(self.clients.matchAll({ type: "window", includeUncontrolled: true }).then((cs) => {
      const c = cs[0];
      if (c) { c.postMessage({ answer: data.ring }); return c.focus(); }
      return self.clients.openWindow("./?ring=" + data.ring);
    }));
    return;
  }
  const tab = data.ring ? "qongiroq" : (data.tab || "bugun");
  e.waitUntil(self.clients.matchAll({ type: "window", includeUncontrolled: true }).then((cs) => {
    const c = cs[0];
    if (c) { c.postMessage({ open: tab }); return c.focus(); }
    return self.clients.openWindow("./?t=" + tab);
  }));
});
// Qo'ng'iroq bildirishnomasini surib tashlash = «Keyinroq» (jiringlash to'xtaydi)
self.addEventListener("notificationclose", (e) => {
  const data = e.notification.data || {};
  if (data.call) e.waitUntil(ringSet(data.ring, "keyin"));
});
