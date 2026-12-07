package com.isem.thirtyonedaysofandroidai

import android.app.Application
import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck
import com.isem.thirtyonedaysofandroidai.data.appCheckProviderFactory
import com.isem.thirtyonedaysofandroidai.data.loadModelName
import com.isem.thirtyonedaysofandroidai.di.appModules
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class ThirtyOneDaysApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Must run before the first Firebase AI Logic request.
        // Debug builds use the debug provider, release builds use Play Integrity
        // (see data/AppCheckProvider.kt in src/debug and src/release).
        Firebase.appCheck.installAppCheckProviderFactory(appCheckProviderFactory())
        // Debug builds can swap the model name to test that failure (see data/ModelName.kt).
        loadModelName(this)
        startKoin {
            androidContext(this@ThirtyOneDaysApp)
            modules(appModules)
        }
    }
}
