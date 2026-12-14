package com.isem.thirtyonedaysofandroidai.domain

import kotlin.random.Random

private const val COMPOSE_STATE_ARTICLE = "A composable that keeps its own state is hard to reuse and hard to test. " +
    "State hoisting moves that state up to the caller: the composable receives the value it shows and a " +
    "lambda to call when the user changes it. The screen-level composable then reads one state object from " +
    "a ViewModel, which survives rotation and process changes far better than remember does. Small " +
    "composables become stateless, so previews can show every state by passing different values, and tests " +
    "can check them without a running app. Not all state needs hoisting. Purely visual details, such as " +
    "whether a tooltip is open or how far a list has scrolled, can stay inside the composable that owns them. " +
    "The rule of thumb is to hoist state to the lowest common parent of everything that reads or writes it, " +
    "and no higher. Teams that follow it usually find their screens easier to change, because the logic " +
    "lives in one place and the UI only draws what it is given."

private const val BACKGROUND_DOWNLOAD_ARTICLE = "Large files should not be downloaded from an Activity. " +
    "If the user rotates the phone, switches apps or the system needs memory, the download stops and starts " +
    "again from zero. WorkManager runs the job outside the screen and keeps it across restarts of the app and " +
    "even of the phone. A worker can ask for an unmetered network and enough free storage, so a big model is " +
    "not fetched over mobile data by accident. For a file of several gigabytes the worker should write to a " +
    "partial file and resume with an HTTP Range request after a dropped connection, instead of starting over. " +
    "Running it as a foreground service shows a notification with progress and a cancel button, which keeps " +
    "the user informed and keeps the system from stopping the work. When the last byte arrives, the app " +
    "should check the file's hash before using it, because a damaged model can crash the engine that loads it."

/**
 * Day 14: three prepared prompts per task for the Routing tab's "Try an example". The first of each is
 * Day 13's harness prompt ([TASKS]), so the measured numbers still apply to it; every one fits on the
 * phone ([RoutingRules.deviceMaxInputTokens]).
 */
val EXAMPLES: Map<Kind, List<String>> = mapOf(
    Kind.SHORT to listOf(
        TASKS[0].prompt,
        "In one sentence, what is a coroutine in Kotlin?",
        "In one sentence, why should a Compose screen be stateless?",
    ),
    Kind.SUMMARY to listOf(
        TASKS[1].prompt,
        "Summarise in three bullets: $COMPOSE_STATE_ARTICLE",
        "Summarise in three bullets: $BACKGROUND_DOWNLOAD_ARTICLE",
    ),
    Kind.JSON to listOf(
        TASKS[2].prompt,
        "Reply with only JSON with keys product, price, currency: 'The phone case costs 29 euros.'",
        "Reply with only JSON with keys meeting, minutes, day: 'The team stand-up lasts 15 minutes every Monday.'",
    ),
)

/** A random example for [kind], never the one already in the field, so every tap shows something new. */
fun nextExample(kind: Kind, current: String, random: Random): String =
    EXAMPLES.getValue(kind).filter { it != current }.random(random)
