const cacheName = 'dwa-domki-shell-v4';
const assets = ['./', './style.css', './app.js', './manifest.webmanifest', './icon-192.png', './icon-512.png'];
const scope = self.registration.scope;
const urls = new Set(assets.map(asset => new URL(asset, scope).href));
self.addEventListener('install', event => {
  event.waitUntil(caches.open(cacheName).then(cache => cache.addAll([...urls].map(url => new Request(url, {cache: 'reload'})))));
});
self.addEventListener('message', event => {
  if (event.data === 'activate-update') event.waitUntil(self.skipWaiting());
});
self.addEventListener('activate', event => {
  event.waitUntil(caches.keys().then(keys => Promise.all(keys
    .filter(key => key.startsWith('dwa-domki-shell-') && key !== cacheName)
    .map(key => caches.delete(key)))).then(() => self.clients.claim()));
});
self.addEventListener('fetch', event => {
  const request = event.request;
  if (request.method !== 'GET') return;
  const url = new URL(request.url);
  const index = new URL('./index.html', scope).href;
  const home = request.mode === 'navigate' && (url.href === scope || url.href === index);
  if (!home && !urls.has(url.href)) return;
  event.respondWith(caches.open(cacheName).then(async cache => {
    const cached = await cache.match(home ? scope : request);
    return cached ?? fetch(request);
  }));
});
