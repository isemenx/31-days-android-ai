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

`androidTest` holds `RoastFormatEval`, which calls the real model (Day 4 "5 snippets × 2 styles" test) and logs to logcat tag `RoastEval`. Don't run it with `connectedDebugAndroidTest`: that uninstalls the app afterwards, which deletes the registered App Check debug token. Install both APKs and run it with `am instrument` instead:

```bash
./gradlew :app:installDebug :app:installDebugAndroidTest
adb shell am instrument -w -e class com.isem.thirtyonedaysofandroidai.data.RoastFormatEval com.isem.thirtyonedaysofandroidai.test/androidx.test.runner.AndroidJUnitRunner
adb logcat -d -s RoastEval:V -v raw
```

## Architecture

- **Package by layer (Clean Architecture).** Under `com.isem.thirtyonedaysofandroidai`:
  - `domain/`: pure Kotlin, no Android or Firebase imports (`GeminiClient`, `GeminiClientFactory`, `Style`, `Sampler`, `RoastParser`);
  - `data/`: Firebase implementations (`FirebaseGeminiClient`, `Prompts.kt`, `MODEL_NAME`, `AppCheckProvider` in the debug/release source sets);
  - `presentation/`: `MainActivity`, one subpackage per screen (`gemini/`, `sampling/`, `roast/`) and `theme/`;
  - `di/`: Koin modules (`dataModule`, `presentationModule`, `appModules`).

  Dependencies point inwards: `presentation` and `data` import `domain`, never each other; only `di` and `ThirtyOneDaysApp` see both.
- **Tabs.** `MainActivity.AppScreens()` holds a `PrimaryTabRow` and switches between root composables (`GeminiRoot` for Days 1–2, `SamplingRoot` for Day 3, `RoastRoot` for Day 4). Each tab is wrapped in `rememberSaveableStateHolder().SaveableStateProvider(key = selectedTab)` so its `rememberSaveable` state (typed prompt, scroll) survives switching tabs. New days add a tab here.
- **Root/Screen split.** `XxxRoot` gets the ViewModel via `koinViewModel()` and collects `uiState` with `collectAsStateWithLifecycle`. `XxxScreen` is stateless (state + lambdas), which is what the `@Preview`s and tests target.
- **Koin.** `ThirtyOneDaysApp.onCreate` calls `startKoin` after installing App Check. `di/AppModules.kt` binds `GeminiClient` and `GeminiClientFactory` to Firebase implementations and declares the ViewModels. ViewModels take domain interfaces with no Firebase defaults; unit tests construct them directly with fakes (`FakeGeminiClient`, a lambda `GeminiClientFactory`, `TestTimeSource`, seeded `Random`) and don't start Koin. State is a single `MutableStateFlow<XxxUiState>` data class.
- **Gemini via Firebase AI Logic.** `GeminiClient` is the narrow interface the app needs (`countTokens`, `generateContentStream`); `FirebaseGeminiClient` uses `Firebase.ai(GenerativeBackend.googleAI())`. The Gemini API key lives in Firebase, not in the app. The model name is `MODEL_NAME` in `data/FirebaseGeminiClient.kt`. Token counting runs before the timer starts so it doesn't inflate TTFT.
- **App Check.** `ThirtyOneDaysApp.onCreate` installs `appCheckProviderFactory()`, which is defined per build type: `src/debug/.../data/AppCheckProvider.kt` (debug provider, prints a debug token to logcat that must be registered in the Firebase console) and `src/release/.../data/AppCheckProvider.kt` (Play Integrity). The debug token is a secret: never echo it in output or commit it.
- **Sampling playground (Day 3).** `Sampler.kt` holds pure functions over a fixed map of made-up logits (`scores`): `probabilities` (softmax with temperature) and `shortlist` (Top-K then Top-P, renormalised). `SamplingViewModel` turns them into `WordBar`s and draws picks with the injected `Random`; `SamplingPreset` values must sit on the slider steps. `SamplingScreen` adapts to wide windows (two columns) and to large system fonts (`fontScale >= 1.5` stacks labels above sliders/bars; fixed label widths scale per text style via `Dp.scaledLike`).
- **Roast My Code (Day 4).** `Prompts.kt` holds the persona, few-shot examples and `modelFor(Style)`; the system instruction is fixed at model creation, so `RoastViewModel` asks the injected `GeminiClientFactory` for one `GeminiClient` per `Style` and caches it. `parseRoast` reads the `Roast:` / `Fix:` / `Score:` lines and returns null when anything is missing, so the screen falls back to the plain reply. `RoastCard` is recorded into a `rememberGraphicsLayer()` and shared as a PNG from `cacheDir/roasts` through the `FileProvider` declared in the manifest (`res/xml/file_paths.xml`).

## Tests

JUnit 5 (`useJUnitPlatform()`), AssertK assertions, `kotlinx-coroutines-test` with `Dispatchers.setMain(UnconfinedTestDispatcher())`. Fakes over mocks; there is no mocking library. Test names use backticked sentences.

## Repo conventions

- UI strings live in `res/values/strings.xml`; composables use `stringResource`.
- Versions are managed in `gradle/libs.versions.toml` (Compose BOM, Firebase BOM, Koin BOM, JUnit BOM).
- `screenshots/` is gitignored scratch space for emulator captures.
- There is no git remote; work is committed to `main` and not pushed.
