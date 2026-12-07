<p align="center">
  <img src="docs/images/banner.svg" alt="31 days Android + AI: one Android app that grows a feature a day, built with Kotlin, Jetpack Compose, Gemini and Firebase AI Logic" width="100%">
</p>

<p align="center">
  <b>English</b> · <a href="README.uk.md">Українська</a>
</p>

My build for the free [**31 Days of Android AI**](https://www.androidengineers.in/31-days-android-ai) challenge by Android Engineers: one small AI feature a day, every day measured and posted. It is a single Android app that gains a tab per day. Each day has its own `Day N: …` commits, so the history reads like the course.

<p align="center">
  <img src="docs/images/week1.svg" alt="Week 1, Your first AI app: Day 1 What an LLM really is, Day 2 Make it stream, Day 3 Control the randomness, Day 4 Steer the model, Day 5 Give your chat a memory, Day 6 Reliable output, Day 7 Production-safe, then ship" width="100%">
</p>

## Contents

- [What's inside](#whats-inside)
- [Week 1, day by day](#week-1-day-by-day)
- [Architecture](#architecture)
- [Run it yourself](#run-it-yourself)
- [Tests](#tests)
- [Project layout](#project-layout)
- [License](#license)

## What's inside

| Tab | Day | What it does | AI concept |
|---|---|---|---|
| **Gemini** | 1–2 | Sends a prompt, streams the reply word by word, shows the prompt's tokens, time to first token and total time; Stop cancels | Tokens, streaming, TTFT |
| **Sampling** | 3 | A playground of made-up word scores: move Temperature, Top-K and Top-P and watch the probabilities and 20 random picks change | Temperature, Top-K, Top-P |
| **Roast** | 4 | Paste Kotlin, get a roast, a fix and a score as a shareable card; three prompt styles side by side | System instructions, few-shot |
| **Interview** | 5 | A five-question mock interview with a live token and cost meter and a scorecard that compares full memory with the last 3 turns | Multi-turn chat, history, token counting |
| **Millionaire** | 6 | A quiz show on any topic: the model writes JSON by a schema, the app checks every question and shuffles the options | Structured output, validation |
| **All tabs** | 7 | Every AI call has a 30 s timeout, retries temporary errors by itself and ends in a clear message with Retry | Errors and retries, App Check |

## Week 1, day by day

<table>
<tr>
<td width="33%" valign="top">
<img src="docs/images/day1-2-gemini.png" alt="Gemini tab: the prompt Explain what a token is, in one sentence, the streamed reply, 11 prompt tokens and TTFT with total time" width="100%">
<h3>Days 1–2 · First call, then stream</h3>
The first Gemini call through Firebase AI Logic, then a streamed reply. Tokens are counted before the timer starts, so they don't inflate time to first token.
</td>
<td width="33%" valign="top">
<img src="docs/images/day3-sampling.png" alt="Sampling playground at temperature 2.0: the probability bars flatten and 20 picks give 6 different words" width="100%">
<h3>Day 3 · Control the randomness</h3>
Softmax with temperature, then Top-K and Top-P, as pure Kotlin functions. At T 0.2, 20 picks gave 3 different words; at T 2.0, 6.
</td>
<td width="33%" valign="top">
<img src="docs/images/day4-roast.png" alt="Roast My Code: a Kotlin average function, the dark Roast Card with a roast, a fix and Score 6 out of 10" width="100%">
<h3>Day 4 · Steer the model</h3>
A persona plus few-shot examples. The persona set the tone, the examples set the format: the reply is parsed into Roast, Fix and Score.
</td>
</tr>
<tr>
<td width="33%" valign="top">
<img src="docs/images/day5-interviewer.png" alt="Mock Interviewer scorecard: 9 out of 10, strongest and weakest answer, and full memory 9 out of 10 against last 3 turns 8 out of 10" width="100%">
<h3>Day 5 · Give your chat a memory</h3>
The app keeps the history itself, so it decides what the model sees. The last answer is scored twice: with full memory and with the last 3 turns.
</td>
<td width="33%" valign="top">
<img src="docs/images/day6-millionaire.png" alt="AI Millionaire, question 10 for one million euros: MVVM marked right in green, See your prize" width="100%">
<h3>Day 6 · Reliable output</h3>
The model replies in JSON by a schema; code drops broken questions and shuffles the options. Measured: the model put the answer on D only 3 times in 36.
</td>
<td width="33%" valign="top">
<img src="docs/images/day7-airplane-recovery.gif" alt="Animation: a prompt is sent, airplane mode turns on, the app says No internet. Trying again, then shows a card with Retry; back online, Retry brings the reply" width="100%">
<h3>Day 7 · Production-safe, then ship</h3>
Airplane mode, a wrong model name, 20 fast taps and a blocked prompt: none of them crashes the app or spins forever. Temporary errors retry after 1 s, then 2 s.
</td>
</tr>
</table>

### Shareable cards

Days 4–6 each end with a card you can share as a PNG, drawn in Compose and recorded from a graphics layer.

<p align="center">
  <img src="docs/images/day-4-roast-card-average.png" alt="Roast Card: a roast of a hand-written average function, the fix and a score" width="30%">
  &nbsp;
  <img src="docs/images/day-5-scorecard-compose-mid.png" alt="Mock Interviewer scorecard for a mid-level Jetpack Compose interview" width="30%">
  &nbsp;
  <img src="docs/images/day-6-shared-card-million.png" alt="AI Millionaire prize card: You won one million euros, all 10 right" width="30%">
</p>

### Day 7: what broke before, and what users see now

| Failure | Before | After |
|---|---|---|
| Airplane mode | "Error: Something unexpected happened." No Retry on two tabs | "No internet. Connect and tap Retry." Mid-request it says "Trying again…" and retries by itself |
| Wrong model name | The raw API text: "models/… is not found for API version v1main…" | "The app isn't set up correctly. Please update it." No pointless retries |
| 20 fast taps | One request: Send was already disabled while a request runs | Still one request |
| Blocked prompt | Nothing was blocked; the model refused in text | "That request was blocked. Try different words." |

## Architecture

<p align="center">
  <img src="docs/images/architecture.svg" alt="Architecture: presentation imports domain, data implements domain, di wires them with Koin, and data talks to Gemini through Firebase AI Logic with App Check" width="100%">
</p>

- **Clean Architecture, package by layer.** `domain/` is pure Kotlin with no Android or Firebase imports; `presentation/` and `data/` both depend on it and never on each other. Only `di/` sees both.
- **Root / Screen split.** `XxxRoot` gets its ViewModel from Koin and collects `uiState`; `XxxScreen` is stateless, which is what the previews and tests target. State is one `MutableStateFlow<XxxUiState>` per screen.
- **No navigation library.** `MainActivity` holds a scrollable tab row; each tab keeps its `rememberSaveable` state when you switch.
- **Gemini via Firebase AI Logic.** The API key lives in Firebase, not in the app. App Check runs with the debug provider in debug builds and Play Integrity in release.
- **Production-safe calls.** `toAiError()` turns every Firebase exception into one of eight `AiError`s; `withRetry` retries the temporary ones (offline, quota, busy server, timeout) 3 times with backoff and jitter.

**Stack:** Kotlin 2.2 · Jetpack Compose (BOM 2026.02) with Material 3 · Firebase AI Logic (Firebase BOM 35.2) · Koin 4.2 · Coroutines · AGP 9.5 · minSdk 24.

## Run it yourself

You need Android Studio, a device or emulator, and your own Firebase project, because the app's Firebase config is not in the repo.

1. **Create a Firebase project** and add an Android app with the package `com.isem.thirtyonedaysofandroidai`.
2. **Turn on Firebase AI Logic** with the Gemini Developer API (Build → AI Logic in the console).
3. **Download `google-services.json`** into `app/`. `app/google-services.json.example` shows its shape.
4. **Register App Check.** Install the debug build, find the debug token the App Check debug provider prints to logcat, and add it under App Check → Apps → Manage debug tokens. Treat the token as a secret.
5. **Build and run:**

```bash
./gradlew :app:installDebug
```

The model name is `MODEL_NAME` in `app/src/main/java/com/isem/thirtyonedaysofandroidai/data/FirebaseGeminiClient.kt`.

## Tests

176 JVM unit tests: JUnit 5, AssertK, `kotlinx-coroutines-test`, fakes instead of mocks.

```bash
./gradlew :app:testDebugUnitTest
```

`app/src/androidTest` holds two experiments that call the real model (the Day 4 format eval and the Day 5 memory demo). Run them with `am instrument`, not `connectedDebugAndroidTest`: that task uninstalls the app afterwards and takes the registered App Check debug token with it. [CLAUDE.md](CLAUDE.md) has the exact commands.

## Project layout

```text
app/src/main/java/com/isem/thirtyonedaysofandroidai/
├── domain/        pure Kotlin: GeminiClient, Sampler, RoastParser, Interview, Quiz, Safe (AiError, withRetry)
├── data/          Firebase AI Logic: FirebaseGeminiClient, Prompts, Interview, Quiz, Safe (toAiError, safeModel)
├── presentation/  MainActivity, one package per tab, shared components, share, theme
└── di/            Koin modules
app/src/debug/     App Check debug provider, debug-only model-name switch
app/src/release/   Play Integrity provider
docs/images/       the pictures in this README
```

## License

[MIT](LICENSE), except code, prompts and texts adapted from the [31 Days of Android AI](https://www.androidengineers.in/31-days-android-ai) course by Android Engineers. They are marked "from the course" in the source and remain their authors' property; see [NOTICE](NOTICE).

---

<p align="center">
  Built during <a href="https://www.androidengineers.in/31-days-android-ai">31 Days of Android AI</a> by Android Engineers, with Claude Code as a pair programmer.
</p>
