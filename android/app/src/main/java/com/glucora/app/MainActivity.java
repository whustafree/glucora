package com.glucora.app;

import android.os.Bundle;
import android.webkit.WebView;

import androidx.activity.OnBackPressedCallback;

import com.getcapacitor.BridgeActivity;

/**
 * Capacitor shell for Glucora.
 *
 * Hardware/back-gesture handling: the WebView gets the chance to navigate back
 * through the SPA history first. When there is no history left we fall back to
 * the platform default (finish/exit). Both the modern OnBackPressedDispatcher
 * path (Android 13+ predictive back) and the legacy onBackPressed() path are
 * covered by the same helper so behaviour is consistent across API levels.
 */
public class MainActivity extends BridgeActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        registerPlugin(BiometricPlugin.class);
        // Companion native UI (widget data, persistent dose notification,
        // system date/time pickers and tablet/landscape layout metrics).
        registerPlugin(NativeUiPlugin.class);

        // Registered after the Capacitor plugins load, so this callback takes
        // precedence over @capacitor/app's own backButton callback. No JS code
        // in this app listens to that event, so consuming it here is safe.
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (!goBackInWebView()) {
                    finish(); // no history left -> exit
                }
            }
        });
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        // Legacy path (predictive back disabled / older Android).
        if (!goBackInWebView()) {
            super.onBackPressed();
        }
    }

    /** @return true when the WebView consumed the back navigation. */
    private boolean goBackInWebView() {
        try {
            WebView webView = getBridge().getWebView();
            if (webView != null && webView.canGoBack()) {
                webView.goBack();
                return true;
            }
        } catch (Exception ignored) {
            // Bridge not ready yet (e.g. very early back press) -> exit path.
        }
        return false;
    }
}
