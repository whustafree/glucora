/**
 * El flujo de Google de Firebase (popup/redirect) no funciona dentro del
 * WebView de Capacitor: el handler vuelve en otro contexto y pierde el
 * sessionStorage con el estado de la autenticación.
 */
export function shouldShowGoogleSignIn(isNative: boolean): boolean {
  return !isNative;
}
