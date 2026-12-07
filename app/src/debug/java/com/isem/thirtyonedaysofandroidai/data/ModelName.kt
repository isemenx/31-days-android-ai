package com.isem.thirtyonedaysofandroidai.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

// Debug builds only: a switch to test the "wrong model name" failure (Day 7 "Break it").
//   adb shell am broadcast -n com.isem.thirtyonedaysofandroidai/.data.DebugModelReceiver --es name gemini-wrong
//   adb shell am broadcast -n com.isem.thirtyonedaysofandroidai/.data.DebugModelReceiver   # back to MODEL_NAME
// The models are created once, so restart the app after switching.

private const val PREFS = "debug_model"
private const val KEY = "name"
private var override: String? = null

internal fun loadModelName(context: Context) {
    override = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
    override?.let { Log.w("Safe", "Debug model name: $it") }
}

internal fun modelName(): String = override ?: MODEL_NAME

class DebugModelReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val name = intent.getStringExtra(KEY)?.takeIf { it.isNotBlank() }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().apply {
            if (name == null) remove(KEY) else putString(KEY, name)
        }.apply()
        Log.w("Safe", "Model after restart: ${name ?: MODEL_NAME}")
    }
}
