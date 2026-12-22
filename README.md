<p align="center">
  <img src="docs/images/banner.svg" alt="31 days Android + AI: one Android app that grows a feature a day, built with Kotlin, Jetpack Compose, Gemini, Gemma and Firebase AI Logic; Week 3 shipped, 21 of 31 days" width="100%">
</p>

<p align="center">
  <b>English</b> · <a href="README.uk.md">Українська</a>
</p>

My build for the free [**31 Days of Android AI**](https://www.androidengineers.in/31-days-android-ai) challenge by Android Engineers: one small AI feature a day, every day measured and posted. It is a single Android app that gains a tab per day. Each day has its own `Day N: …` commits, so the history reads like the course.

<p align="center">
  <img src="docs/images/week1.svg" alt="Week 1, Your first AI app: Day 1 What an LLM really is, Day 2 Make it stream, Day 3 Control the randomness, Day 4 Steer the model, Day 5 Give your chat a memory, Day 6 Reliable output, Day 7 Production-safe, then ship" width="100%">
</p>

<p align="center">
  <img src="docs/images/week2.svg" alt="Week 2, On-device AI: Day 8 Why on-device AI, Day 9 Ready-made on-device AI, Day 10 Run your own model, Day 11 Make models fit, Day 12 Ship a model, Day 13 Build an inference harness, Day 14 Hybrid routing, then ship" width="100%">
</p>

<p align="center">
  <img src="docs/images/week3.svg" alt="Week 3, Agents: Day 15 AI that sees, Day 16 Meaning as numbers, Day 17 Search by meaning, Day 18 RAG, Day 19 AI that acts, Day 20 Agents, Day 21 Voice, then ship" width="100%">
</p>

## Contents

- [What's inside](#whats-inside)
- [Week 1, day by day](#week-1-day-by-day)
- [Week 2, day by day](#week-2-day-by-day)
- [Week 3, day by day](#week-3-day-by-day)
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
| **Device** | 8 | Reads the phone's RAM, storage and chip, asks AICore about Gemini Nano and lists which on-device models fit | On-device feasibility |
| **Summariser** | 9 | Sums up an article in 3 bullets with Gemini Nano and falls back to the cloud, saying which one answered | On-device first, cloud fallback |
| **Local LLM** | 10 | A chat with Gemma 4 E2B running on the phone's GPU with LiteRT-LM, also in airplane mode | Running your own model |
| **Model bench** | 11 | Runs every model file through the same probes and a speed test, and compares size, load time, accuracy and speed | Quantisation and model size |
| **Model setup** | 12 | Downloads the 2.6 GB model in the background with WorkManager, resumes after a dropped network and checks SHA-256 | Shipping a model |
| **Harness** | 13 | Measures the phone and the cloud the same way: cold start, first token, speed and total time per task, exported as CSV | Measuring inference |
| **Routing** | 14 | Sends every request to the phone or the cloud by measured rules, labels where each answer ran and why, never sends private text to the cloud | Hybrid routing |
| **Yaad** | 15–21 | A notes assistant: turns a photo into a checked note, finds notes by meaning on the phone, answers with quotes it checks, adds tasks and reminders only after you tap Allow, works through a goal in steps and talks out loud | Multimodal input, embeddings, RAG, function calling, agents, voice |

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

## Week 2, day by day

Days 8–14 move the AI onto the phone. The app checks what the phone can run (Day 8), tries Gemini Nano first (Day 9), runs Gemma 4 E2B itself with LiteRT-LM (Day 10), compares model sizes (Day 11), downloads the model on its own (Day 12), measures phone and cloud the same way (Day 13) and finally routes each request between them (Day 14). The result is AI that works with no internet.

<table>
<tr>
<td width="33%" valign="top">
<img src="docs/images/day8-device.png" alt="Device tab on the Pixel 8 Pro: Gemini Nano not supported, Gemma 3 1B and Gemma 4 E2B fit, Gemma 4 E4B tight, and the report card" width="100%">
<h3>Day 8 · Why on-device AI</h3>
Reads RAM, storage and the chip, asks AICore about Gemini Nano and lists which models fit. On the Pixel 8 Pro Nano isn't available, Gemma 4 E2B fits.
</td>
<td width="33%" valign="top">
<img src="docs/images/day9-summariser.png" alt="Summariser: an article, the cloud label Gemini Nano isn't available on this phone, and three bullets with first-words and done times" width="100%">
<h3>Day 9 · Ready-made on-device AI</h3>
Three bullets from Gemini Nano first, the cloud as a fallback, and a label saying which answered. No test phone has Nano, so the cloud answered in 1,664 ms (median).
</td>
<td width="33%" valign="top">
<img src="docs/images/day10-local-llm.png" alt="On-device chat: Gemma on the GPU loaded in 3,625 ms, a stopped reply, then What did I just ask you about? answered correctly" width="100%">
<h3>Day 10 · Run your own model</h3>
Gemma 4 E2B (2.59 GB) on the phone's GPU with LiteRT-LM: loads in about 2.8 s, first token in 460–908 ms, about 14 tokens/s, also in airplane mode.
</td>
</tr>
<tr>
<td width="33%" valign="top">
<img src="docs/images/day11-bench.png" alt="Model bench: gemma3-1b against gemma-4-E2B with load time, memory, 5 of 10 against 9 of 10 probes, speed, and the failed probes with answers" width="100%">
<h3>Day 11 · Make models fit</h3>
The same 10 probes, greedy: Gemma 3 1B (584 MB) passes 5 at 30.9 tokens/s, Gemma 4 E2B (2,588 MB) passes 9 at 19.4. Half the probes at 23% of the size.
</td>
<td width="33%" valign="top">
<img src="docs/images/day12-model-setup.png" alt="Model setup: downloading the model, 1,004 of 2,588 MB, Cancel and the Wi-Fi only switch" width="100%">
<h3>Day 12 · Ship a model</h3>
Downloads the 2.6 GB model with WorkManager and checks its SHA-256. After airplane mode it resumed with HTTP 206 where it stopped; on Wi-Fi the whole download took 3 min 12 s.
</td>
<td width="33%" valign="top">
<img src="docs/images/day13-harness.png" alt="Harness in airplane mode: the phone answers every task with 0 of 3 errors, the cloud shows 3 of 3 errors per task" width="100%">
<h3>Day 13 · Build an inference harness</h3>
One interface and one measure() for the phone and the cloud: median and p90 per task, exported as CSV. In airplane mode the cloud fails 15 of 15 runs, nothing crashes.
</td>
</tr>
<tr>
<td width="33%" valign="top">
<img src="docs/images/day14-routing.png" alt="Routing tab in airplane mode: a summary request and the label On this phone · offline above the reply" width="100%">
<h3>Day 14 · Hybrid routing, then ship</h3>
Each request goes to the phone or the cloud by the Day 13 numbers, with a label saying where and why. Private text never leaves the phone.
</td>
</tr>
</table>


### Day 13: the harness table

Pixel 8 Pro, charging, thermal status 0, 5 runs per task after one warm-up. Medians, with p90 for the first token (with 5 runs p90 is the slowest run).

| Engine | Task | First token, median / p90 | Total time | Errors |
|---|---|---|---|---|
| Gemma 4 E2B on the phone (GPU) | short | 387 / 409 ms | 1,834 ms | 0/5 |
| | summary | 695 / 766 ms | 8,868 ms | 0/5 |
| | json | 396 / 400 ms | 3,204 ms | 0/5 |
| gemini-3.5-flash-lite, Wi-Fi | short | 669 / 946 ms | 740 ms | 0/5 |
| | summary | 582 / 1,605 ms | 854 ms | 0/5 |
| | json | 521 / 571 ms | 585 ms | 1/5 (quota) |
| gemini-3.5-flash-lite, LTE | short | 1,066 / 1,114 ms | 1,079 ms | 0/5 |
| | summary | 960 / 1,198 ms | 1,329 ms | 0/5 |
| | json | 879 / 915 ms | 891 ms | 0/5 |

The phone's cold start was 2,208–3,469 ms; on LTE and in airplane mode its numbers moved by 1–6%. In airplane mode the cloud failed 15 of 15 runs with "offline", and nothing crashed. Compare total times, not tokens per second: the cloud sends its reply in 2–3 big chunks, so its speed only measures chunk size.

### Day 14: the rules the router uses

The table turns into two values in `RoutingRules`:

- **The phone wins short answers and JSON** (`deviceWins = SHORT, JSON`): its first token comes in 387–396 ms, the cloud's in 521–669 ms on Wi-Fi and 879–1,066 ms on LTE.
- **The cloud wins summaries**: done in 854 ms on Wi-Fi against 8,868 ms on the phone.
- **The phone takes up to 3,000 input tokens** (`deviceMaxInputTokens`): the model gets a 4,096-token context and about 1,000 stay for the reply.

Before those preferences come the hard rules: private text never goes to the cloud, offline uses the phone, "Use the cloud" (Never, Wi-Fi only, Allowed) is respected, and a missing model or a text too long for the phone goes to the cloud. A hot phone or battery saver also sends work to the cloud. If the first engine fails, the other one answers, but only if the rules allowed it for that request.

Final check on the Pixel 8 Pro, one request per condition:

| Condition | Request | Label |
|---|---|---|
| Wi-Fi | Summary | Cloud · better in the cloud for this task |
| Mobile data, Wi-Fi only | Summary | On this phone · Wi-Fi only, on mobile data now |
| Airplane mode | Short answer | On this phone · offline |
| Private, on Wi-Fi | Summary | On this phone · private, stays on this phone |
| Model deleted, on Wi-Fi | Short answer | Cloud · on-device model not ready |
| Model deleted, airplane mode | Short answer | Blocked: "The on-device model isn't downloaded yet, and the cloud isn't available." with Download the model |

Two labels surprised me and changed: mobile data with Wi-Fi only first said "cloud is off in settings", as if the setting were Never, and a private text too long for the phone said "the cloud isn't available" with a Settings button that couldn't help.

## Week 3, day by day

Days 15–21 build one assistant, Yaad, on top of a notes database. It reads a photo into a note (Day 15), turns text into numbers on the phone (Day 16), searches by meaning (Day 17), answers from the notes with quotes it checks (Day 18), calls tools such as tasks and reminders only after a tap (Day 19), works through a goal step by step (Day 20) and finally talks (Day 21). The rule all week: the model suggests, the code checks, and nothing changes without your tap.

<table>
<tr>
<td width="33%" valign="top">
<img src="docs/images/day15-sees.png" alt="Yaad Review screen: a grocery receipt read into a note, total 300.13 and every line of the receipt in the text" width="100%">
<h3>Day 15 · AI that sees</h3>
Gemini reads a photo into a note through a JSON schema, and you check it before saving. A receipt, handwriting and a poster: 18 of 18 fields right. At 384 px it read a date showing through from the back of the paper; 1024 px is the smallest size that reads it right.
</td>
<td width="33%" valign="top">
<img src="docs/images/day16-meaning.png" alt="Meaning lab: Dentist at 5 on Friday against Doctor visit this week scores 0.85 with the limit at 0.82" width="100%">
<h3>Day 16 · Meaning as numbers</h3>
EmbeddingGemma on the phone turns text into 768 numbers. "Dentist at 5 on Friday" and "Doctor visit this week" score 0.85 with no shared word; 13 test pairs set the limit at 0.82. "Pay the rent" and "Don't pay the rent" score 0.94.
</td>
<td width="33%" valign="top">
<img src="docs/images/day17-search.png" alt="Search in Both mode: documents for going abroad finds Passport renewal first with meaning 0.66 and 0 shared words" width="100%">
<h3>Day 17 · Search by meaning</h3>
Notes cut into chunks, vectors in Room, words and meaning fused. On 10 own questions Recall@5 was 9 of 10 by words and 10 of 10 by meaning, 78–137 ms a search, in airplane mode.
</td>
</tr>
<tr>
<td width="33%" valign="top">
<img src="docs/images/day18-ask.png" alt="Ask your notes: How much is the car insurance and when is it due? answered with two quotes from the Car insurance note" width="100%">
<h3>Day 18 · RAG</h3>
The phone finds the chunks, Gemini answers only from them, and the code checks every quote. With its own limit (0.68): 5 of 5 answers right, 4 of 5 correct refusals. Nothing close means nothing is sent.
</td>
<td width="33%" valign="top">
<img src="docs/images/day19-assistant.png" alt="Assistant: Add a task to buy a gift for Anastasia and the Allow card with Don't allow and Allow" width="100%">
<h3>Day 19 · AI that acts</h3>
Gemini calls three tools: search notes, add a task, set a reminder. The code checks every call, and a change waits for Allow. One sentence in a tool's description took the final check from 9 of 10 to 10 of 10.
</td>
<td width="33%" valign="top">
<img src="docs/images/day20-goals.png" alt="Goals: the plan, the timeline of steps, the summary and What really changed, which the code records" width="100%">
<h3>Day 20 · Agents</h3>
Give a goal, the agent plans and calls tools in a loop, with four brakes: 8 steps, 40,000 tokens, the same call three times, and Stop. "What really changed" comes from the code, not the model, and matched the task list every time.
</td>
</tr>
<tr>
<td width="33%" valign="top">
<img src="docs/images/day21-talk.png" alt="Talk to Yaad: Remind me to pay my building maintenance bill tomorrow at nine, and the Allow card for the reminder" width="100%">
<h3>Day 21 · Voice, then ship</h3>
Talk to Yaad through Agora: the agent runs in the cloud, the tools and the Allow card stay on the phone. 10 of 10 requests heard and handled, first sound after 1.9 s (median; 1.8 s with background noise).
</td>
<td width="33%" valign="top">
<a href="https://lnkd.in/p/dZ7Ak8F9"><img src="docs/images/week3-video.png" alt="Play the 45-second Week 3 video: pick a photo of a bill, ask about it by voice, tap Allow on the reminder" width="100%"></a>
<h3>The Week 3 video</h3>
45 seconds: a bill photo becomes a note, a spoken question finds it on the phone, and a spoken reminder waits for a tap. <a href="https://lnkd.in/p/dZ7Ak8F9">Watch it on LinkedIn</a>.
</td>
</tr>
</table>

### Day 21: how the voice works

<p align="center">
  <img src="docs/images/day21-voice.svg" alt="Day 21 diagram: your voice goes to Agora's voice agent (speech to text, a language model, text to speech, turn-taking). When it needs a tool, phone_tools.py on your server holds the call until PhoneBridge and ToolRunner on the phone have checked it, asked you to tap Allow and run it. The phone gives up after 50 seconds, the server after 55, Agora after 60." width="100%">
</p>

The voice agent runs in Agora's cloud, but the notes, tasks and reminders live on the phone. So a small Python server sits in between: Agora posts a tool call to it, the phone asks for work with a long poll, runs the call through Day 19's `ToolRunner` with the same checks and the same Allow card, and posts the result back. Each layer waits less than the one that called it, so nothing runs after the agent has stopped waiting. A spoken "yes" never approves a change: only a tap does.

Without a voice server, Talk falls back to the short version: Android's own speech recognition and TextToSpeech around the Day 20 agent.

Final check on the Pixel 8 Pro, in English, five requests (two questions about my notes, two changes, one thing Yaad can't do), first in a quiet room, then with background speech. First sound is counted from the moment Agora heard the end of my sentence.

| Request | Quiet: heard / right / first sound | Background noise: heard / right / first sound |
|---|---|---|
| When is my internet bill due? | ✓ / ✓ / 1.9 s (answer at 4.8 s) | ✓ / ✓ / 1.9 s (answer at 4.0 s) |
| What do I have to do for the car service? | ✓ / ✓ / 1.9 s | ✓ / ✓ / 2.1 s |
| Add a task to buy batteries, then Allow | ✓ / ✓ / 1.8 s | ✓ / ✓ / 1.8 s |
| Remind me to call mum tomorrow at 10, then Allow | ✓ / ✓ / 2.0 s | ✓ / ✓ / 1.7 s |
| Book me a flight to Goa | ✓ / ✓ (said it can't) / 1.3 s | ✓ / ✓ / 1.4 s |

Hearing failed first: in the noise the agent took someone else's speech for mine and answered it, so I restarted the session once. The search on the phone took 0.3–1.2 s; a change took 2.3–7.5 s, most of it my tap.

What I changed after trying it:

- **Breaking it.** Interrupting worked. With no tap for a minute the phone answered after 50.3 s and the agent said nothing was changed. After Don't allow it said the task wasn't added. With the server stopped mid-talk the phone kept retrying every 2 s and the agent said it couldn't check the notes.
- **The model.** Agora's default `gpt-4o-mini` sometimes said "I'm sorry, but I can't help with that" before the tool had answered. Without your own OpenAI key Agora offers four models; `gpt-4.1-mini` stopped that, but then sent me to my calendar for a reminder until the prompt said it can set reminders itself.
- **The course's prompt line** "Before createTask or setReminder, say Please tap Allow" made the model say it and never call the tool. It now calls the tool at once and says it while waiting.
- **Two code fixes.** The quickstart's second session failed with `INVALID_TOKEN` until its disconnect released the RTM client. A write approved just before the agent's time ran out was reported as "nothing changed"; now the agent hears what really happened.
- **Language.** An English question doesn't find a note written in Ukrainian by meaning; the note needed an English title.

## Architecture

<p align="center">
  <img src="docs/images/architecture.svg" alt="Architecture: presentation imports domain, data implements domain, di wires them with Koin, and data talks to Gemini through Firebase AI Logic with App Check" width="100%">
</p>

- **Clean Architecture, package by layer.** `domain/` is pure Kotlin with no Android or Firebase imports; `presentation/` and `data/` both depend on it and never on each other. Only `di/` sees both.
- **Root / Screen split.** `XxxRoot` gets its ViewModel from Koin and collects `uiState`; `XxxScreen` is stateless, which is what the previews and tests target. State is one `MutableStateFlow<XxxUiState>` per screen.
- **A tab row, and Navigation 3 inside Yaad.** `MainActivity` holds a scrollable tab row; each tab keeps its `rememberSaveable` state when you switch. Only the Yaad tab has its own screens (notes, search, ask, assistant, goals, talk), with Navigation 3.
- **Gemini via Firebase AI Logic.** The API key lives in Firebase, not in the app. App Check runs with the debug provider in debug builds and Play Integrity in release.
- **Production-safe calls.** `toAiError()` turns every Firebase exception into one of eight `AiError`s; `withRetry` retries the temporary ones (offline, quota, busy server, timeout) 3 times with backoff and jitter.

**Stack:** Kotlin 2.4 · Jetpack Compose (BOM 2026.02) with Material 3 · Navigation 3 · Firebase AI Logic (Firebase BOM 35.2) · LiteRT-LM 0.20 (Gemma, EmbeddingGemma) · ML Kit GenAI · Room · WorkManager · DataStore · Agora RTC and RTM · Koin 4.2 · Coroutines · AGP 9.5 · minSdk 28.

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

**On-device models.** The Model setup tab downloads Gemma 4 E2B for the Local LLM, Bench, Harness and Routing tabs. Yaad's search needs EmbeddingGemma (`embeddinggemma-2-text-270m.litertlm`, 165 MB, from Hugging Face `litert-community/embeddinggemma-2-text-270m-litert-lm`), pushed by hand after the app has run once:

```bash
adb push embeddinggemma-2-text-270m.litertlm /sdcard/Android/data/com.isem.thirtyonedaysofandroidai/files/
```

**The voice server (Day 21, optional).** Without it, Talk uses the phone's own speech. For the Agora version you need an Agora account, its CLI, Python 3.10+ and `cloudflared`:

1. Make the server next to this repo: `agora login`, then `agora init my-voice-agent --template android`. It writes the Agora keys to `my-voice-agent/server/.env.local`, which must never be committed.
2. Add the phone bridge: `server/app/phone_tools.py` (the course's code) and its five lines in `agora_client.py`, `main.py` and `routes.py`.
3. Start the server (`server/run.sh`) and a tunnel (`server/tunnel.sh --provider cloudflare`). Put the tunnel address in `.env.local` as `PUBLIC_BASE_URL` and in this repo's `local.properties` as `QUICKSTART_SERVER_URL`, then rebuild. A quick tunnel gets a new address every time.

Agora's first 300 minutes are free, then $0.10 a minute, so end each session.

**Local files that stay out of git:**

| Path | What it is | How to get it |
|---|---|---|
| `app/google-services.json` | Your Firebase config | Firebase console, step 3 above |
| `local.properties` | `sdk.dir`, and `QUICKSTART_SERVER_URL` for Talk's Agora version | Android Studio writes `sdk.dir`; add the tunnel address yourself |
| `.kotlin/` | The Kotlin Gradle plugin's cache | Made by the build; safe to delete |
| `../my-voice-agent/` | The Agora voice server, with its secret `.env.local` | `agora init`, see above |
| `screenshots/`, `promts/` | My recordings and the course's prompts, one folder per day | Not needed to build or run |

## Tests

JVM unit tests: JUnit 5, AssertK, `kotlinx-coroutines-test`, fakes instead of mocks. They cover the pure rules (sampling, parsers, quiz checks, retries, model fit, the download state, the harness maths, the router, note checks, similarity, chunking and search fusion, quote checks, tools and approval, the agent loop, the voice bridge) and every ViewModel.

```bash
./gradlew :app:testDebugUnitTest
```

`app/src/androidTest` holds two experiments that call the real model (the Day 4 format eval and the Day 5 memory demo). Run them with `am instrument`, not `connectedDebugAndroidTest`: that task uninstalls the app afterwards and takes the registered App Check debug token with it. [CLAUDE.md](CLAUDE.md) has the exact commands.

## Project layout

```text
app/src/main/java/com/isem/thirtyonedaysofandroidai/
├── domain/        pure Kotlin: GeminiClient, Sampler, RoastParser, Interview, Quiz, Safe (AiError, withRetry),
│                  Device, Summary, LocalChat, Bench, ModelSlot, ModelDownload, Harness, Router,
│                  Yaad, Meaning, Search, Ask, Tools, Agent, Voice
├── data/          Firebase AI Logic (FirebaseGeminiClient, Prompts, Safe: toAiError, safeModel), ML Kit GenAI
│                  (Device, Summary), LiteRT-LM (LocalLlm, LiteRtEmbedder), WorkManager (ModelDownload, IndexWorker,
│                  ReminderWorker), DataStore, Room (notes, index, tasks), PhoneBridge (Voice)
├── presentation/  MainActivity, one package per tab (Yaad's screens with Navigation 3), shared components, share, theme
└── di/            Koin modules
app/src/main/java/com/androidengineers/agent_quickstart_android/
                   Agora's Android quickstart, copied as the course asks (MIT, see NOTICE)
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
