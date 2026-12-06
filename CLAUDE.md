# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

A single-module Android app (`:app`, package `com.isem.thirtyonedaysofandroidai`) built day by day for the "31 days Android + AI" course. Each day adds a feature, usually as a new tab, and gets its own commits titled `Day N: ...`. Kotlin + Jetpack Compose (Material 3), Koin for DI, no navigation library.

## Commands

```bash
./gradlew :app:assembleDebug                 # build
./gradlew :app:installDebug                  # install on a running emulator/device
./gradlew :app:testDebugUnitTest             # all JVM unit tests (JUnit 5)
./gradlew :app:testDebugUnitTest --tests "com.isem.thirtyonedaysofandroidai.domain.SamplerTest"
./gradlew :app:testDebugUnitTest --tests "*SamplerTest.probabilities add up to 1*"
./gradlew :app:compileReleaseKotlin          # checks the release source set (Play Integrity AppCheckProvider) compiles
```

Render Compose previews without a device using the `android` CLI (pass each `--fqn` as a separate argument, e.g. via a bash array):

```bash
android preview render ".?:app" --fqn=com.isem.thirtyonedaysofandroidai.presentation.sampling.SamplingScreenKt.SamplingScreenNarrowPreview -o OUT_DIR
```

There is no lint/ktlint/detekt configuration.

`androidTest` holds `RoastFormatEval`, which calls the real model (Day 4 "5 snippets × 2 styles" test) and logs to logcat tag `RoastEval`, and `ChatMemoryDemo` (Day 5 "See the SDK remember", logcat tag `ChatMemory`; run it with `-e class com.isem.thirtyonedaysofandroidai.data.ChatMemoryDemo`). Don't run it with `connectedDebugAndroidTest`: that uninstalls the app afterwards, which deletes the registered App Check debug token. Install both APKs and run it with `am instrument` instead:

```bash
./gradlew :app:installDebug :app:installDebugAndroidTest
adb shell am instrument -w -e class com.isem.thirtyonedaysofandroidai.data.RoastFormatEval com.isem.thirtyonedaysofandroidai.test/androidx.test.runner.AndroidJUnitRunner
adb logcat -d -s RoastEval:V -v raw
```

## Architecture

- **Package by layer (Clean Architecture).** Under `com.isem.thirtyonedaysofandroidai`:
  - `domain/`: pure Kotlin, no Android or Firebase imports (`GeminiClient`, `GeminiClientFactory`, `Style`, `Sampler`, `RoastParser`, `Interview.kt` with `InterviewChat`/`Memory`/`Usage`, `ScorecardParser`, `Quiz.kt` with `Question`/`QuizSource`/`HintClient`/`newGame`);
  - `data/`: Firebase implementations (`FirebaseGeminiClient`, `Prompts.kt`, `MODEL_NAME`, the course's `Interview.kt`, `FirebaseInterviewChat`, `Quiz.kt` with the quiz schema and `FirebaseQuizSource`/`FirebaseHintClient`, `AppCheckProvider` in the debug/release source sets);
  - `presentation/`: `MainActivity`, one subpackage per screen (`gemini/`, `sampling/`, `roast/`, `interview/`, `millionaire/`), `components/` (shared design-system composables), `share/` (`recordInto` + `shareImage`) and `theme/`;
  - `di/`: Koin modules (`dataModule`, `presentationModule`, `appModules`).

  Dependencies point inwards: `presentation` and `data` import `domain`, never each other; only `di` and `ThirtyOneDaysApp` see both.
- **Tabs.** `MainActivity.AppScreens()` holds a `PrimaryScrollableTabRow` (five fixed tabs broke labels across two lines on a phone) and switches between root composables (`GeminiRoot` for Days 1–2, `SamplingRoot` for Day 3, `RoastRoot` for Day 4, `InterviewRoot` for Day 5, `MillionaireRoot` for Day 6). Each tab is wrapped in `rememberSaveableStateHolder().SaveableStateProvider(key = selectedTab)` so its `rememberSaveable` state (typed prompt, scroll) survives switching tabs. New days add a tab here.
- **Root/Screen split.** `XxxRoot` gets the ViewModel via `koinViewModel()` and collects `uiState` with `collectAsStateWithLifecycle`. `XxxScreen` is stateless (state + lambdas), which is what the `@Preview`s and tests target.
- **Koin.** `ThirtyOneDaysApp.onCreate` calls `startKoin` after installing App Check. `di/AppModules.kt` binds `GeminiClient` and `GeminiClientFactory` to Firebase implementations and declares the ViewModels. ViewModels take domain interfaces with no Firebase defaults; unit tests construct them directly with fakes (`FakeGeminiClient`, a lambda `GeminiClientFactory`, `TestTimeSource`, seeded `Random`) and don't start Koin. State is a single `MutableStateFlow<XxxUiState>` data class.
- **Gemini via Firebase AI Logic.** `GeminiClient` is the narrow interface the app needs (`countTokens`, `generateContentStream`); `FirebaseGeminiClient` uses `Firebase.ai(GenerativeBackend.googleAI())`. The Gemini API key lives in Firebase, not in the app. The model name is `MODEL_NAME` in `data/FirebaseGeminiClient.kt`. Token counting runs before the timer starts so it doesn't inflate TTFT.
- **App Check.** `ThirtyOneDaysApp.onCreate` installs `appCheckProviderFactory()`, which is defined per build type: `src/debug/.../data/AppCheckProvider.kt` (debug provider, prints a debug token to logcat that must be registered in the Firebase console) and `src/release/.../data/AppCheckProvider.kt` (Play Integrity). The debug token is a secret: never echo it in output or commit it.
- **Sampling playground (Day 3).** `Sampler.kt` holds pure functions over a fixed map of made-up logits (`scores`): `probabilities` (softmax with temperature) and `shortlist` (Top-K then Top-P, renormalised). `SamplingViewModel` turns them into `WordBar`s and draws picks with the injected `Random`; `SamplingPreset` values must sit on the slider steps. `SamplingScreen` adapts to wide windows (two columns) and to large system fonts (`fontScale >= 1.5` stacks labels above sliders/bars; fixed label widths scale per text style via `Dp.scaledLike`).
- **Roast My Code (Day 4).** `Prompts.kt` holds the persona, few-shot examples and `modelFor(Style)`; the system instruction is fixed at model creation, so `RoastViewModel` asks the injected `GeminiClientFactory` for one `GeminiClient` per `Style` and caches it. `parseRoast` reads the `Roast:` / `Fix:` / `Score:` lines and returns null when anything is missing, so the screen falls back to the plain reply. `RoastCard` is recorded into a `rememberGraphicsLayer()` and shared as a PNG from `cacheDir/roasts` through the `FileProvider` declared in the manifest (`res/xml/file_paths.xml`).
- **Mock Interviewer (Day 5).** `data/Interview.kt` (from the course) keeps the chat history itself and builds a fresh `startChat(visible)` per request, so `Memory.FULL` / `Memory.LAST_3` decide what the model sees; `FirebaseInterviewChat` adapts it to the domain `InterviewChat`. `InterviewViewModel` numbers the answers ("Answer N of 5: …"), calls `remember()` only after a successful reply, and asks answer 5 twice (FULL and LAST_3) without remembering either; both go through `parseScorecard`. Every request adds its `Usage` to the token meter (`Usage.usd` uses the Dec 2026 paid-tier price). The model sometimes copies the "Answer N of 5:" label into its question; `withoutAnswerLabel()` removes it at the start of any line, for display only. A blank reply (or one that is only a label) throws `EmptyReplyException`: its usage still goes on the meter, nothing is remembered, and it fails like any other error. `InterviewUiState.error` is an `InterviewError` (`Failure(message)` or `EmptyReply`); `request()` puts the unsent answer back into the draft and the screen turns the error into text from `strings.xml` with a Retry button. Screens switch on the `InterviewStep` sealed interface; the scorecard is shared from `cacheDir/interviews`.
- **Interview chat screen.** The meter's bars scale against `max(largest input, MeterScaleTokens = 500)` and sit in a row whose 5-bar width is a minimum (`widthIn`), not fixed: a fixed width squeezes the last bar through pixel rounding and hides a 6th bar (the FULL final request shows before LAST_3 returns, and again on each Retry). Only a new bar animates; later scale changes snap. The message list scrolls on `LaunchedEffect(messages.size, isWaiting)`, because a reply replaces the typing dots and the item count alone does not change. In landscape with the keyboard open (`WindowInsets.isImeVisible`) the progress and meter collapse to a one-line title and the answer box drops to 2 lines.
- **AI Millionaire (Day 6).** Structured output: `data/Quiz.kt` (from the course) makes the model reply with JSON in `quizSchema` (`responseMimeType = "application/json"` + `responseSchema`); `quizMaster` asks for 12 questions so 10 survive the checks. `parseQuiz` reads it with `org.json` (the real `org.json` is a `testImplementation`, since Android's copy is only stubs in JVM tests); `FirebaseQuizSource` turns broken JSON into an empty list. The pure checks live in `domain/Quiz.kt`: `isValid`, `shuffled(random)` (the app shuffles the options, not the model), `fiftyFifty(random)`, `newGame` (2 tries, needs 10 valid, logs "Valid: x of y" to tag `Quiz`), `prizes` (€100 to €1,000,000) and `prizeAfter` (a wrong answer keeps the last prize reached, €0 on question 1). "Ask the AI" is a second model without a schema; the model once gave 12 away as "douze points", so the instruction bans translations and `revealedBy` hides a hint that quotes the right option (whole words, ignoring case) and leaves the lifeline unused. `QuizViewModel` colours the answer first and moves on with `next()`; `MillionaireStep` is `Topic` / `Playing` / `Result(correct, missed)`; Retry uses the topic on screen. Reports stay in memory only. The tab has its own quiz show palette in `MillionaireTheme` (navy `#0B1D3A`, cards `#13294B`, gold `#F2C14E`, correct `#2E9E62`, wrong `#D9534F`; light uses a deeper gold `#8A6100` for text) around the shared components; `surfaceVariant` differs from the card colour so `Surface` doesn't pick the muted text colour for cards. Share sends the prize card PNG from `cacheDir/millionaire` with the course's text as `EXTRA_TEXT` (`shareImage(..., text)`). The design reference is `screenshots/Day_6-UI_design.svg` (its texts are the older Indian version; the app uses the European one from the prompts).
- **Theme.** One "notebook" palette (paper `#FBF7EE`, ink `#073042`, green `#157447`, blue `#2747D4`, rust `#B3541E`) in light and dark for the whole app; dynamic colour is off. The Roast Card stays dark on purpose, and the Millionaire tab has its own palette.

## Tests

JUnit 5 (`useJUnitPlatform()`), AssertK assertions, `kotlinx-coroutines-test` with `Dispatchers.setMain(UnconfinedTestDispatcher())`. Fakes over mocks; there is no mocking library. Test names use backticked sentences.

## Repo conventions

- UI strings live in `res/values/strings.xml`; composables use `stringResource`.
- Use the shared components in `presentation/components/AppComponents.kt` (`PrimaryButton`, `SecondaryButton`, `TextLinkButton`, `AppCard`, `AppChip`, `AppTextField`, `SendIconButton`) instead of raw Material buttons, cards, chips and text fields, so every tab keeps the Day 5 design: 16dp corners on buttons, cards and fields, round chips, white cards with thin borders. The design reference is `screenshots/Day_5-UI_design.svg` (gitignored).
- Versions are managed in `gradle/libs.versions.toml` (Compose BOM, Firebase BOM, Koin BOM, JUnit BOM).
- `screenshots/` is gitignored scratch space for emulator captures.
- There is no git remote; work is committed to `main` and not pushed.
