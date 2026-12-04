package com.isem.thirtyonedaysofandroidai.data

import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

// Emulators and sideloaded builds can't pass Play Integrity.
// The debug provider prints a debug secret to logcat; add it in
// Firebase console > App Check > Apps > ⋮ > Manage debug tokens.
internal fun appCheckProviderFactory(): AppCheckProviderFactory =
    DebugAppCheckProviderFactory.getInstance()
