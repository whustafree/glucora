/**
 * Configuración FCM para el service worker sin pasar secretos por la URL.
 *
 * notifications.ts (propiedad de otro agente) todavía registra el SW con la
 * configuración en query params. Este módulo ofrece la alternativa segura:
 * enviar la config por `postMessage` al service worker activo.
 *
 * Wiring (ver reporte al padre):
 *   1. En `registerSw()` de notifications.ts, tras obtener `swRegistration`,
 *      llamar: `void postFcmConfigToServiceWorker(getFcmConfigFromEnv());`
 *   2. En `public/firebase-messaging-sw.js`, escuchar `message`:
 *      self.addEventListener('message', (event) => {
 *        if (event.data?.type !== 'FCM_CONFIG') return;
 *        firebase.initializeApp(event.data.config);
 *        const messaging = firebase.messaging();
 *        messaging.onBackgroundMessage(...); // mover la lógica actual aquí
 *      });
 *      La config por URL puede conservarse como fallback por compatibilidad.
 */

export interface FcmSwConfig {
  apiKey: string;
  authDomain: string;
  projectId: string;
  storageBucket: string;
  messagingSenderId: string;
  appId: string;
}

/** Config de Firebase leída de las variables de entorno de Vite. */
export function getFcmConfigFromEnv(): FcmSwConfig {
  return {
    apiKey: import.meta.env.VITE_FIREBASE_API_KEY || '',
    authDomain: import.meta.env.VITE_FIREBASE_AUTH_DOMAIN || '',
    projectId: import.meta.env.VITE_FIREBASE_PROJECT_ID || '',
    storageBucket: import.meta.env.VITE_FIREBASE_STORAGE_BUCKET || '',
    messagingSenderId: import.meta.env.VITE_FIREBASE_MESSAGING_SENDER_ID || '',
    appId: import.meta.env.VITE_FIREBASE_APP_ID || '',
  };
}

/**
 * Publica la config en el SW activo mediante el canal de mensajes.
 * @returns true si se entregó el mensaje; false si no hay SW o falló.
 */
export async function postFcmConfigToServiceWorker(
  config: FcmSwConfig = getFcmConfigFromEnv()
): Promise<boolean> {
  if (typeof navigator === 'undefined' || !('serviceWorker' in navigator)) {
    return false;
  }

  try {
    return await navigator.serviceWorker.ready.then(reg => {
      const active = reg.active;
      if (!active) return false;
      active.postMessage({ type: 'FCM_CONFIG', config });
      return true;
    });
  } catch {
    return false;
  }
}
