package com.glucora.nativeapp.ui

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import com.glucora.nativeapp.AppContainer

/** FragmentActivity is required by androidx.biometric's BiometricPrompt. */
class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        AppContainer.init(this)
        setContent {
            GlucoraApp(activity = this)
        }
    }
}
