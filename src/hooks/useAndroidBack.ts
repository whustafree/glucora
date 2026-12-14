import { useEffect } from 'react';
import { App } from '@capacitor/app';
import { Capacitor, type PluginListenerHandle } from '@capacitor/core';

/**
 * JS-side safety net for the Android hardware/gesture back button.
 *
 * The primary handler lives in MainActivity.java: it walks the Capacitor
 * WebView history first and only exits when there is nothing left to pop.
 * This hook covers the case where the native side hands the event to the web
 * layer instead (Capacitor's AppPlugin `backButton` event). It is a no-op on
 * the browser, where the normal browser back button already works.
 *
 * @param onExit Optional callback used instead of closing the app when there
 *               is no in-app history left (e.g. to open a "salir?" confirm).
 */
export function useAndroidBack(onExit?: () => void): void {
  useEffect(() => {
    if (!Capacitor.isNativePlatform()) return;

    let listener: PluginListenerHandle | null = null;
    let disposed = false;

    void App.addListener('backButton', ({ canGoBack }) => {
      // `history.length` is a heuristic: it includes the initial entry, so
      // require > 1 before assuming there is an in-app page to go back to.
      if (canGoBack && window.history.length > 1) {
        window.history.back();
        return;
      }
      if (onExit) onExit();
      else void App.exitApp().catch(() => {});
    })
      .then(handle => {
        if (disposed) void handle.remove().catch(() => {});
        else listener = handle;
      })
      .catch(() => {
        /* AppPlugin unavailable: native MainActivity still handles back. */
      });

    return () => {
      disposed = true;
      if (listener) void listener.remove().catch(() => {});
    };
  }, [onExit]);
}

export default useAndroidBack;
