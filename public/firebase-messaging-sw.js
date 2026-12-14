// Firebase Cloud Messaging Service Worker
// Recibe notificaciones push cuando la app está en segundo plano.
// La configuración llega por postMessage desde notifications.ts; el soporte
// por query params se conserva sólo como compatibilidad con SW ya instalados.

let messagingInitialized = false;

function setupMessaging(config) {
  if (messagingInitialized || !config || !config.apiKey) return;
  messagingInitialized = true;

  importScripts('https://www.gstatic.com/firebasejs/13.5.0/firebase-app-compat.js');
  importScripts('https://www.gstatic.com/firebasejs/13.5.0/firebase-messaging-compat.js');

  firebase.initializeApp(config);
  const messaging = firebase.messaging();

  messaging.onBackgroundMessage((payload) => {
    const { notification, data } = payload;
    if (!notification) return;

    const options = {
      body: notification.body || '',
      icon: '/icon-192x192.png',
      badge: '/icon-192x192.png',
      vibrate: [200, 100, 200],
      ...(notification.image ? { image: notification.image } : {}),
      data: data || {},
    };
    self.registration.showNotification(notification.title || 'Glucora', options);
  });
}

// Mensaje seguro: la config nunca viaja en la URL del script.
self.addEventListener('message', (event) => {
  if (event.data && event.data.type === 'FCM_CONFIG') {
    setupMessaging(event.data.config);
  }
});

// Compatibilidad con versiones anteriores del registration.
const urlParams = new URLSearchParams(self.location.search);
if (urlParams.get('apiKey')) {
  setupMessaging({
    apiKey: urlParams.get('apiKey'),
    authDomain: urlParams.get('authDomain'),
    projectId: urlParams.get('projectId'),
    storageBucket: urlParams.get('storageBucket'),
    messagingSenderId: urlParams.get('messagingSenderId'),
    appId: urlParams.get('appId'),
  });
}

self.addEventListener('notificationclick', (event) => {
  event.notification.close();
  const urlToOpen = new URL('/', self.location.origin);
  event.waitUntil(
    clients.matchAll({ type: 'window', includeUncontrolled: true }).then((windowClients) => {
      for (const client of windowClients) {
        if (client.url === urlToOpen.href && 'focus' in client) {
          return client.focus();
        }
      }
      if (clients.openWindow) {
        return clients.openWindow(urlToOpen.href);
      }
    })
  );
});
