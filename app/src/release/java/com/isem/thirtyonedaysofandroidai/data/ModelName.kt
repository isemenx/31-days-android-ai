package com.isem.thirtyonedaysofandroidai.data

import android.content.Context

// Release builds always use the real model; the debug build can swap it to test a wrong name.
internal fun loadModelName(context: Context) = Unit

internal fun modelName(): String = MODEL_NAME
