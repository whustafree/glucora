# 🩸 Glucora

Registro personal de **glucosa, comidas, medicamentos y bienestar**, con informes en PDF y sincronización opcional con Firebase. Funciona como **PWA instalable** y como **una única APK nativa Kotlin/Compose** que comparte los mismos datos de Firebase.

> ⚠️ **Glucora es una herramienta de registro personal.** No diagnostica, no indica tratamientos ni sustituye la consulta con un profesional de la salud. Ante síntomas o valores inusuales, consultá a tu médico.

## ✨ Qué incluye

- **Dashboard**: última glucosa, estado según tus metas, gráficos y resumen del día.
- **Metas configurables**: valores de ayuno y post-comida en *Configuración → Salud* (por defecto 80–130 y ≤180 mg/dL).
- **Registro de glucosa** con historial y filtros.
- **Comidas y dieta**: planificador, registro de alimentos y cálculo de macros.
- **Medicamentos y recordatorios**, con notificaciones.
- **Informe PDF** para llevar a la consulta.
- **Offline primero**: los datos se guardan en tu dispositivo; la sincronización es opcional.
- **Modo demo**: se puede usar sin crear cuenta ni configurar Firebase.
- **PWA + una APK nativa Android** (`com.glucora.app`).

## 🚀 Inicio rápido

```bash
npm ci
npm run dev
```

- Frontend: http://localhost:5173
- Para sincronización con Firebase: copiá `.env.example` a `.env` y completá las variables. Sin esas variables la app funciona en modo local/demo.

## 📜 Scripts

| Comando | Descripción |
|---|---|
| `npm run dev` | Servidor de desarrollo (Vite) |
| `npm run build` | Build de producción + service worker |
| `npm run lint` | Lint de TypeScript/React (ESLint 9) |
| `npm test` | Tests unitarios (Vitest) |
| `npm run preview` | Previsualizar el build |
| `npm run check:android` | Verificar identidad del paquete Android |

## ✅ CI

- `.github/workflows/ci.yml`: en cada push o PR corre `lint`, `test`, `check:android` y `build`.
- `.github/workflows/build-apk.yml`: compila **una única APK firmada** (`Glucora.apk`) y la publica en GitHub Releases en cada push a `main`.
- `.github/workflows/ci.yml`: en PRs corre lint, audit, tests con cobertura, E2E, `check:android`, build web **y compilación Kotlin/Java**.

## 📱 APK de Android

El workflow `.github/workflows/build-apk.yml` compila el frontend, sincroniza Capacitor y genera el APK firmado en cada push a `main`. La firma usa 4 secrets del repo (`ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`); el keystore no está en el código. Para compilarlo localmente necesitás JDK 21, Android SDK 36 y esos mismos valores:

```bash
npm ci
npm run build
npx cap sync android
echo "$ANDROID_KEYSTORE_BASE64" | base64 -d > android/app/glucora-release.jks
cd android && ./gradlew assembleRelease
```

El APK queda en `android/app/build/outputs/apk/release/app-release.apk`.
Identidad de la app: `com.glucora.app`, versión `1.1.0`.

> ⚠️ Si ya tenés instalada una versión **debug**, Android no la actualizará con la de release porque cambia la firma: tenés que desinstalarla primero. Guardá el keystore en un lugar seguro: sin él no podrás firmar futuras actualizaciones.

## 🔒 Privacidad

Los registros viven en `localStorage` del dispositivo. Si configurás Firebase, se sincronizan con tu cuenta para recuperarlos en otros dispositivos. No se envían datos a ningún otro servicio. Podés exportar o borrar todo desde *Configuración*.

## 🧱 Stack

React 19 · TypeScript · Vite 6 · Tailwind CSS 3 · Recharts · Capacitor 8 · Firebase opcional · Vitest.

## 💊 Medicamentos y alarmas

Podés registrar cada medicamento con su **cantidad** (dosis y unidad) y elegir:
- **Cada X horas** desde una hora de inicio, o
- **Horarios fijos** (por ejemplo 08:00, 14:00 y 20:00, hasta 6 por día).

La lista muestra las próximas tomas. Las alarmas usan las **notificaciones locales del sistema** en Android, así que suenan aunque la app esté cerrada; en navegador funcionan mientras la pestaña esté abierta. Al guardar, borrar o activar un medicamento se reprograman automáticamente.

La app solo repite lo que vos cargaste: **no sugiere dosis ni horarios**. Ante dudas sobre tu tratamiento, consultá a un profesional de la salud.

## ☁️ Sincronización con Firebase (opcional)

Sin credenciales la app funciona en modo **Local**: los datos se guardan solo en el dispositivo y el cartel dice «Local». Para activar la nube:

1. Creá un proyecto en [Firebase Console](https://console.firebase.google.com/) y habilitá **Authentication → Email/Password** y **Cloud Firestore**.
2. En *Configuración del proyecto → Tus apps → Web*, copiá los seis valores de configuración.
3. Agregalos como **GitHub Secrets** del repo (`Settings → Secrets → Actions`), con los nombres de `.env.example`: `VITE_FIREBASE_API_KEY`, `VITE_FIREBASE_AUTH_DOMAIN`, `VITE_FIREBASE_PROJECT_ID`, `VITE_FIREBASE_STORAGE_BUCKET`, `VITE_FIREBASE_MESSAGING_SENDER_ID`, `VITE_FIREBASE_APP_ID` y opcionalmente `VITE_FIREBASE_VAPID_KEY`.
4. El workflow `Build Android APK` ya inyecta esos valores en el build; al regenerar el APK vas a poder crear cuenta y el cartel dirá «Sincronizado».

Para desarrollo local, copiá `.env.example` a `.env` y completá los valores antes de `npm run dev`.

### Reglas de Firestore

`firestore.rules` restringe cada usuario a su propio nodo `users/{uid}/**`. Para desplegarlas:

```bash
npm install -g firebase-tools
firebase login
firebase use diabetes-app-a86d8   # ya configurado en .firebaserc
firebase deploy --only firestore:rules
```

> ⚠️ Nunca agregues claves de servidor (service account o FCM server key) a las variables `VITE_*`: se incluyen en el bundle y en el APK.

### Cloud Function opcional (`functions/`)

Las alarmas de la app son **notificaciones locales nativas**, así que la Cloud Function de `functions/` no es necesaria para el funcionamiento normal (la API de Cloud Functions está deshabilitada en el proyecto). Se conserva como opcional; si algún día querés notificaciones push server-side:

```bash
cd functions && npm install && npm run build && cd ..
firebase deploy --only functions
```

## 🆕 Mejoras recientes

**Web / UI**
- Tema claro/oscuro e idioma **es/en** seleccionables en *Configuración → Cuenta* (se recuerdan entre sesiones).
- Unidad de glucosa **mg/dL ↔ mmol/L**; los datos se siguen guardando en mg/dL.
- Informe PDF con **tus metas configuradas** y nombre `glucora-report-*.pdf` (jsPDF se carga bajo demanda).
- **Adherencia** de medicamentos: marcar cada toma como *tomada* u *omitida*.
- Banner global de **sin conexión**, pista de **modo demo** en el primer uso y fotos opcionales de comidas (cámara en Android, archivo en web).
- Accesibilidad: `aria-label`, foco visible y roles semánticos.
- **Rediseño visual**: hero de glucosa con anillo de estado y tendencia, banda de objetivo en la gráfica, *timeline* unificada del día, correlación comida→glucosa al pasar el cursor y **heatmap** de 12 semanas.
- **Navegación inferior** en móvil, **toasts**, onboarding de 3 tarjetas ilustradas, **modo alto contraste** y respeto a `prefers-reduced-motion`.
- **Vista previa del PDF** antes de descargarlo.

**Android / nativo**
- APK **firmado de release** (`versionCode 4`), permisos de notificación, arranque y **alarmas exactas** (con fallback inexacto y botón para solicitarlas en Ajustes), reprogramación de alarmas y splash/icono adaptativo.
- Botón **back** nativo con historial WebView y **bloqueo de privacidad opcional con PIN**, más **biometría nativa** (huella/rostro, `BiometricPrompt`) en Android cuando el dispositivo la soporta. El PIN sigue siendo el respaldo y el mecanismo en web; no sustituye contraseña ni cifrado.
- Service worker FCM alineado a Firebase 13.5 y configuración enviada por `postMessage` (no en la URL).
- **Widget de inicio** con última glucosa y próxima dosis, **notificación persistente** con acción *Tomada*, feedback **háptico** y selector de hora nativo del dispositivo; layout adaptado a tablet/landscape.

**Funcionamiento / datos**
- Borrado de cuenta que elimina **todas** las subcolecciones antes de borrar el usuario de Auth.
- Zona horaria del perfil para recordatorios y replay de escrituras offline con *last-write-wins*.
- Reportes de error anonimizados, exportables desde *Configuración → Cuenta*; nunca salen del dispositivo.

## 🤖 App nativa (Kotlin/Compose)

El módulo **`:nativeapp`** (`android/nativeapp`) es la **única APK** que se publica, con `applicationId com.glucora.app` (misma identidad de siempre). El módulo WebView/Capacitor se conserva en el repo solo como referencia/rollback, pero ya no genera APK:

- Menú inferior y pantallas Dashboard, Glucosa, Medicamentos, Comidas y Ajustes con Material 3.
- **Room** como fuente local (`glucora.db`) y **Firebase Auth/Firestore** con los mismos documentos `users/{uid}/{colección}/all` que la web (sincronización last-write-wins).
- Alarmas nativas con `AlarmManager`, boot receiver, notificación de dosis, y export/import JSON con las **mismas claves** que la PWA (migración sin perder datos).
- Firebase se inicializa desde `BuildConfig.FIREBASE_*` (no se necesita `google-services.json`). Si tenés instalada una APK anterior, **desinstalala primero** por el cambio de firma.
- Incluye **exportar PDF nativo**, **fotos en comidas** (FileProvider), **planificador semanal de comidas**, **FCM push** (token en `users/{uid}/fcmTokens/{token}`) y **Google Sign-In** opcional.
- Paridad de UI con la web: dashboard con anillo de estado, gráfica con banda de objetivo, *timeline* del día, heatmap de 12 semanas y health score; pantallas de **recordatorios**, **notificaciones**, **registro de actividad** y onboarding.

> ⚠️ Para que **sign-in / conexión a la nube funcione** hay que registrar la app Android `com.glucora.app` en Firebase Console con el SHA-1 del keystore de release:
> `17:BF:86:F0:DE:A8:51:8F:2D:29:67:F5:E1:03:36:55:6B:7E:5E:D0`.
> Las variables `VITE_FIREBASE_*` del repo corresponden a la app web; sin ese registro, Auth puede fallar en runtime (la compilación no se ve afectada). Para **Google Sign-In** además hace falta el secret `GOOGLE_WEB_CLIENT_ID` (OAuth client de tipo Web del proyecto Firebase) y habilitar el proveedor Google en Authentication.

### Firma de release

El keystore de release (rotado el 2026-12-14) vive solo en los secrets `ANDROID_KEYSTORE_*` y en una copia local del usuario. Alias: `glucora`. La contraseña está en el secret `ANDROID_KEYSTORE_PASSWORD` y en la copia local protegida.

## 🧪 Calidad

- **82 tests unitarios** (Vitest) y **7 tests E2E** (Playwright).
- `npm run test:coverage` mide la lógica pura: ~81% líneas / ~80% statements, con umbrales en CI.
- CI en GitHub: lint, audit, tests con cobertura, E2E, `check:android` y build.
- Cada push a `main` genera **una APK firmada** (`Glucora.apk`) y la publica en **GitHub Releases** (`v1.1.0-<sha>`), además del artifact de Actions.
- Los esquemas Room son migraciones aditivas (v3 conserva el historial); `fallbackToDestructiveMigration()` queda solo como último recurso.
