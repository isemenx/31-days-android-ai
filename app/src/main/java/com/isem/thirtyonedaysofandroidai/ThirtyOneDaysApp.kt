package com.isem.thirtyonedaysofandroidai

import android.app.Application
import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck

class ThirtyOneDaysApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Must run before the first Firebase AI Logic request.
        // Debug builds use the debug provider, release builds use Play Integrity
        // (see src/debug and src/release AppCheckProvider.kt).
        Firebase.appCheck.installAppCheckProviderFactory(appCheckProviderFactory())
    }
}
