<p align="center">
  <img src="docs/images/banner.svg" alt="31 days Android + AI: один Android-застосунок, який щодня отримує нову функцію; Kotlin, Jetpack Compose, Gemini, Gemma і Firebase AI Logic; Тиждень 2 готовий, 14 з 31 днів" width="100%">
</p>

<p align="center">
  <a href="README.md">English</a> · <b>Українська</b>
</p>

Мій проєкт для безкоштовного челенджу [**31 Days of Android AI**](https://www.androidengineers.in/31-days-android-ai) від Android Engineers: щодня одна невелика AI-функція, яку я вимірюю і публікую. Це один Android-застосунок, у якому щодня з'являється нова вкладка. Кожен день має власні коміти `Day N: …`, тож історію можна читати як курс.

<p align="center">
  <img src="docs/images/week1.svg" alt="Тиждень 1, перший AI-застосунок: День 1 що таке LLM, День 2 стрімінг, День 3 контроль випадковості, День 4 керування моделлю, День 5 пам'ять чату, День 6 надійна відповідь, День 7 production-safe і реліз" width="100%">
</p>

<p align="center">
  <img src="docs/images/week2.svg" alt="Тиждень 2, AI на самому телефоні: День 8 навіщо AI на телефоні, День 9 готовий AI на телефоні, День 10 власна модель, День 11 щоб модель вмістилася, День 12 доставити модель, День 13 стенд для вимірювань, День 14 гібридна маршрутизація й реліз" width="100%">
</p>

## Зміст

- [Що всередині](#що-всередині)
- [Тиждень 1 по днях](#тиждень-1-по-днях)
- [Тиждень 2 по днях](#тиждень-2-по-днях)
- [Архітектура](#архітектура)
- [Як запустити](#як-запустити)
- [Тести](#тести)
- [Структура проєкту](#структура-проєкту)
- [Ліцензія](#ліцензія)

## Що всередині

| Вкладка | День | Що робить | AI-концепція |
|---|---|---|---|
| **Gemini** | 1–2 | Надсилає промт і показує відповідь слово за словом: токени промту, час до першого токена і загальний час; Stop скасовує запит | Токени, стрімінг, TTFT |
| **Sampling** | 3 | Пісочниця з вигаданими оцінками слів: рухайте Temperature, Top-K і Top-P і дивіться, як змінюються ймовірності та 20 випадкових виборів | Temperature, Top-K, Top-P |
| **Roast** | 4 | Вставте Kotlin-код і отримайте «розніс», виправлення й оцінку у вигляді картки; три стилі промту поруч | System instructions, few-shot |
| **Interview** | 5 | Співбесіда з п'яти питань з лічильником токенів і вартості та підсумком, який порівнює повну пам'ять з останніми 3 репліками | Багатокроковий чат, історія, підрахунок токенів |
| **Millionaire** | 6 | Вікторина на будь-яку тему: модель пише JSON за схемою, застосунок перевіряє кожне питання і сам перемішує варіанти | Structured output, валідація |
| **Усі вкладки** | 7 | Кожен AI-запит має тайм-аут 30 с, сам повторює тимчасові помилки й закінчується зрозумілим повідомленням з Retry | Помилки й повтори, App Check |
| **Device** | 8 | Читає RAM, пам'ять і чип телефона, питає AICore про Gemini Nano і показує, які моделі вміщаються на пристрої | Чи потягне телефон on-device AI |
| **Summariser** | 9 | Стискає статтю до 3 пунктів через Gemini Nano, а якщо не вийшло, переходить у хмару й показує, хто відповів | Спершу телефон, хмара як запасний варіант |
| **Local LLM** | 10 | Чат із Gemma 4 E2B на GPU телефона через LiteRT-LM, зокрема в режимі польоту | Власна модель на телефоні |
| **Model bench** | 11 | Проганяє кожен файл моделі через однакові перевірки й тест швидкості та порівнює розмір, завантаження, точність і швидкість | Квантизація і розмір моделі |
| **Model setup** | 12 | Завантажує модель на 2.6 ГБ у фоні через WorkManager, докачує після обриву мережі й перевіряє SHA-256 | Доставка моделі |
| **Harness** | 13 | Міряє телефон і хмару однаково: cold start, перший токен, швидкість і загальний час на задачу, з експортом у CSV | Вимірювання inference |
| **Routing** | 14 | Направляє кожен запит на телефон або в хмару за виміряними правилами, підписує, де і чому відповідь працювала, і ніколи не шле приватний текст у хмару | Гібридна маршрутизація |

## Тиждень 1 по днях

<table>
<tr>
<td width="33%" valign="top">
<img src="docs/images/day1-2-gemini.png" alt="Вкладка Gemini: промт Explain what a token is, in one sentence, відповідь, 11 токенів промту, TTFT і загальний час" width="100%">
<h3>Дні 1–2 · Перший запит і стрімінг</h3>
Перший запит до Gemini через Firebase AI Logic, потім відповідь потоком. Токени рахуються до старту таймера, щоб не збільшувати час до першого токена.
</td>
<td width="33%" valign="top">
<img src="docs/images/day3-sampling.png" alt="Пісочниця семплінгу при температурі 2.0: стовпчики ймовірностей вирівнюються, 20 виборів дають 6 різних слів" width="100%">
<h3>День 3 · Контроль випадковості</h3>
Softmax з температурою, далі Top-K і Top-P як чисті функції Kotlin. При T 0.2 з 20 виборів вийшло 3 різні слова, при T 2.0 — 6.
</td>
<td width="33%" valign="top">
<img src="docs/images/day4-roast.png" alt="Roast My Code: Kotlin-функція average, темна картка з рознесенням, виправленням і оцінкою 6 з 10" width="100%">
<h3>День 4 · Керування моделлю</h3>
Персона плюс few-shot приклади. Персона задала тон, приклади — формат: відповідь розбирається на Roast, Fix і Score.
</td>
</tr>
<tr>
<td width="33%" valign="top">
<img src="docs/images/day5-interviewer.png" alt="Підсумок співбесіди: 9 з 10, найсильніша і найслабша відповідь, повна пам'ять 9 з 10 проти останніх 3 реплік 8 з 10" width="100%">
<h3>День 5 · Пам'ять для чату</h3>
Застосунок сам зберігає історію і вирішує, що бачить модель. Останню відповідь оцінено двічі: з повною пам'яттю і з останніми 3 репліками.
</td>
<td width="33%" valign="top">
<img src="docs/images/day6-millionaire.png" alt="AI Millionaire, питання 10 за мільйон євро: MVVM позначено зеленим, кнопка See your prize" width="100%">
<h3>День 6 · Надійна відповідь</h3>
Модель відповідає JSON за схемою, код відкидає зламані питання й перемішує варіанти. Виміряно: на позицію D модель поставила відповідь лише 3 рази з 36.
</td>
<td width="33%" valign="top">
<img src="docs/images/day7-airplane-recovery.gif" alt="Анімація: надіслано промт, увімкнено режим польоту, застосунок пише No internet. Trying again, потім показує картку з Retry; після повернення мережі Retry дає відповідь" width="100%">
<h3>День 7 · Production-safe і реліз</h3>
Режим польоту, неправильна назва моделі, 20 швидких натискань і заблокований промт: жоден збій не валить застосунок і не крутить спінер без кінця. Тимчасові помилки повторюються через 1 с, потім через 2 с.
</td>
</tr>
</table>

### Картки, якими можна поділитися

Дні 4–6 закінчуються карткою, яку можна надіслати як PNG. Вона намальована в Compose і записана з graphics layer.

<p align="center">
  <img src="docs/images/day-4-roast-card-average.png" alt="Roast Card: розніс саморобної функції average, виправлення і оцінка" width="30%">
  &nbsp;
  <img src="docs/images/day-5-scorecard-compose-mid.png" alt="Підсумок співбесіди рівня mid з Jetpack Compose" width="30%">
  &nbsp;
  <img src="docs/images/day-6-shared-card-million.png" alt="Картка призу AI Millionaire: виграно мільйон євро, усі 10 правильно" width="30%">
</p>

### День 7: що ламалося раніше і що користувач бачить тепер

| Збій | До | Після |
|---|---|---|
| Режим польоту | «Error: Something unexpected happened.» На двох вкладках немає Retry | «No internet. Connect and tap Retry.» Посеред запиту: «Trying again…», і повтор сам |
| Неправильна назва моделі | Сирий текст API: «models/… is not found for API version v1main…» | «The app isn't set up correctly. Please update it.» Без марних повторів |
| 20 швидких натискань | Один запит: Send і раніше вимикався під час запиту | Так само один запит |
| Заблокований промт | Нічого не блокувалось, модель відмовляла текстом | «That request was blocked. Try different words.» |

## Тиждень 2 по днях

Дні 8–14 переносять AI на телефон. Застосунок перевіряє, що телефон потягне (День 8), спершу пробує Gemini Nano (День 9), сам запускає Gemma 4 E2B через LiteRT-LM (День 10), порівнює розміри моделей (День 11), сам завантажує модель (День 12), міряє телефон і хмару однаково (День 13) і нарешті розподіляє між ними кожен запит (День 14). У результаті AI працює і без інтернету.

<table>
<tr>
<td width="33%" valign="top">
<img src="docs/images/day8-device.png" alt="Вкладка Device на Pixel 8 Pro: Gemini Nano не підтримується, Gemma 3 1B і Gemma 4 E2B вміщаються, Gemma 4 E4B впритул, і картка звіту" width="100%">
<h3>День 8 · Навіщо AI на телефоні</h3>
Читає RAM, сховище й чип, питає AICore про Gemini Nano і показує, які моделі вміщаються. На Pixel 8 Pro Nano недоступна, Gemma 4 E2B вміщається.
</td>
<td width="33%" valign="top">
<img src="docs/images/day9-summariser.png" alt="Summariser: стаття, мітка хмари Gemini Nano isn't available on this phone і три пункти з часом перших слів і завершення" width="100%">
<h3>День 9 · Готовий AI на телефоні</h3>
Три пункти спершу від Gemini Nano, хмара як запасний варіант і мітка, хто відповів. Nano немає на жодному тестовому телефоні, тож відповідала хмара: 1,664 мс (медіана).
</td>
<td width="33%" valign="top">
<img src="docs/images/day10-local-llm.png" alt="On-device chat: Gemma на GPU завантажена за 3,625 мс, зупинена відповідь, потім правильна відповідь на What did I just ask you about?" width="100%">
<h3>День 10 · Власна модель</h3>
Gemma 4 E2B (2.59 GB) на GPU телефона через LiteRT-LM: завантаження ≈ 2.8 с, перший токен за 460–908 мс, ≈ 14 токенів/с, і в airplane mode теж.
</td>
</tr>
<tr>
<td width="33%" valign="top">
<img src="docs/images/day11-bench.png" alt="Model bench: gemma3-1b проти gemma-4-E2B з часом завантаження, пам'яттю, 5 з 10 проти 9 з 10 проб, швидкістю і проваленими пробами з відповідями" width="100%">
<h3>День 11 · Щоб модель вмістилася</h3>
Ті самі 10 проб, greedy: Gemma 3 1B (584 MB) проходить 5 при 30.9 токена/с, Gemma 4 E2B (2,588 MB) — 9 при 19.4. Половина проб за 23% розміру.
</td>
<td width="33%" valign="top">
<img src="docs/images/day12-model-setup.png" alt="Model setup: модель завантажується, 1,004 з 2,588 MB, Cancel і перемикач Wi-Fi only" width="100%">
<h3>День 12 · Доставити модель</h3>
Завантажує модель на 2.6 GB через WorkManager і перевіряє SHA-256. Після airplane mode продовжує з місця зупинки (HTTP 206); на Wi-Fi усе завантаження зайняло 3 хв 12 с.
</td>
<td width="33%" valign="top">
<img src="docs/images/day13-harness.png" alt="Harness в airplane mode: телефон відповідає на кожну задачу з 0 з 3 помилок, у хмари 3 з 3 помилок на кожній задачі" width="100%">
<h3>День 13 · Стенд для вимірювань</h3>
Один інтерфейс і один measure() для телефона й хмари: медіана й p90 на задачу, експорт у CSV. В airplane mode хмара падає 15 з 15 разів, застосунок — ні.
</td>
</tr>
<tr>
<td width="33%" valign="top">
<img src="docs/images/day14-routing.png" alt="Вкладка Routing в airplane mode: запит на summary і мітка On this phone · offline над відповіддю" width="100%">
<h3>День 14 · Гібридна маршрутизація й реліз</h3>
Кожен запит іде на телефон або в хмару за цифрами Дня 13, з міткою, де і чому. Приватний текст ніколи не залишає телефон.
</td>
</tr>
</table>


### День 13: таблиця harness

Pixel 8 Pro на зарядці, термостатус 0, 5 прогонів на задачу після одного розігріву. Медіани, а для першого токена ще й p90 (з 5 прогонів p90 — це найповільніший прогін).

| Рушій | Задача | Перший токен, медіана / p90 | Загальний час | Помилки |
|---|---|---|---|---|
| Gemma 4 E2B на телефоні (GPU) | short | 387 / 409 мс | 1,834 мс | 0/5 |
| | summary | 695 / 766 мс | 8,868 мс | 0/5 |
| | json | 396 / 400 мс | 3,204 мс | 0/5 |
| gemini-3.5-flash-lite, Wi-Fi | short | 669 / 946 мс | 740 мс | 0/5 |
| | summary | 582 / 1,605 мс | 854 мс | 0/5 |
| | json | 521 / 571 мс | 585 мс | 1/5 (квота) |
| gemini-3.5-flash-lite, LTE | short | 1,066 / 1,114 мс | 1,079 мс | 0/5 |
| | summary | 960 / 1,198 мс | 1,329 мс | 0/5 |
| | json | 879 / 915 мс | 891 мс | 0/5 |

Cold start телефона — 2,208–3,469 мс; на LTE і в режимі польоту його цифри змінилися на 1–6 %. У режимі польоту хмара провалила 15 з 15 прогонів з «offline», і нічого не впало. Порівнювати варто загальний час, а не токени за секунду: хмара віддає відповідь 2–3 великими шматками, тож її швидкість міряє лише розмір шматка.

### День 14: правила роутера

Таблиця стає двома значеннями в `RoutingRules`:

- **Телефон виграє короткі відповіді та JSON** (`deviceWins = SHORT, JSON`): його перший токен приходить за 387–396 мс, у хмари — за 521–669 мс на Wi-Fi і 879–1,066 мс на LTE.
- **Хмара виграє summary**: готово за 854 мс на Wi-Fi проти 8,868 мс на телефоні.
- **Телефон бере до 3,000 вхідних токенів** (`deviceMaxInputTokens`): модель отримує контекст 4,096 токенів, і близько 1,000 лишається на відповідь.

Перед цими перевагами йдуть жорсткі правила: приватний текст ніколи не йде в хмару, без мережі відповідає телефон, налаштування «Use the cloud» (Never, Wi-Fi only, Allowed) виконується, а якщо моделі немає або текст задовгий для телефона, запит іде в хмару. Гарячий телефон чи режим енергозбереження теж відправляють роботу в хмару. Якщо перший рушій падає, відповідає інший, але лише коли правила дозволили його для цього запиту.

Фінальна перевірка на Pixel 8 Pro, по одному запиту на умову:

| Умова | Запит | Мітка |
|---|---|---|
| Wi-Fi | Summary | Cloud · better in the cloud for this task |
| Мобільні дані, Wi-Fi only | Summary | On this phone · Wi-Fi only, on mobile data now |
| Режим польоту | Short answer | On this phone · offline |
| Приватний, на Wi-Fi | Summary | On this phone · private, stays on this phone |
| Модель видалено, на Wi-Fi | Short answer | Cloud · on-device model not ready |
| Модель видалено, режим польоту | Short answer | Заблоковано: «The on-device model isn't downloaded yet, and the cloud isn't available.» з кнопкою Download the model |

Дві мітки мене здивували, і я їх змінив: на мобільних даних з Wi-Fi only спершу писало «cloud is off in settings», ніби вибрано Never, а приватний текст, задовгий для телефона, казав «the cloud isn't available» і пропонував кнопку Settings, яка нічим не допомогла б.

## Архітектура

<p align="center">
  <img src="docs/images/architecture.svg" alt="Архітектура: presentation імпортує domain, data реалізує domain, di з'єднує їх через Koin, а data звертається до Gemini через Firebase AI Logic з App Check" width="100%">
</p>

- **Clean Architecture, пакети за шарами.** `domain/` — чистий Kotlin без імпортів Android чи Firebase; `presentation/` і `data/` залежать від нього і ніколи одне від одного. Обидва бачить лише `di/`.
- **Розділення Root / Screen.** `XxxRoot` бере ViewModel з Koin і збирає `uiState`; `XxxScreen` не має стану, тож на нього спираються previews і тести. Стан — один `MutableStateFlow<XxxUiState>` на екран.
- **Без бібліотеки навігації.** `MainActivity` містить рядок вкладок із прокруткою; кожна вкладка зберігає свій `rememberSaveable`-стан при перемиканні.
- **Gemini через Firebase AI Logic.** API-ключ живе у Firebase, а не в застосунку. App Check працює з debug provider у debug-збірці та з Play Integrity у release.
- **Безпечні запити.** `toAiError()` перетворює кожен виняток Firebase на один із восьми `AiError`; `withRetry` повторює тимчасові (немає мережі, квота, зайнятий сервер, тайм-аут) до 3 разів з паузами й jitter.

**Стек:** Kotlin 2.4 · Jetpack Compose (BOM 2026.02) з Material 3 · Firebase AI Logic (Firebase BOM 35.2) · LiteRT-LM 0.20 · ML Kit GenAI · WorkManager · DataStore · Koin 4.2 · Coroutines · AGP 9.5 · minSdk 26.

## Як запустити

Потрібні Android Studio, пристрій або емулятор і власний проєкт Firebase, бо конфігурації Firebase у репозиторії немає.

1. **Створіть проєкт Firebase** і додайте Android-застосунок з пакетом `com.isem.thirtyonedaysofandroidai`.
2. **Увімкніть Firebase AI Logic** з Gemini Developer API (Build → AI Logic у консолі).
3. **Завантажте `google-services.json`** у `app/`. Його структуру показує `app/google-services.json.example`.
4. **Зареєструйте App Check.** Встановіть debug-збірку, знайдіть у logcat debug-токен, який друкує App Check debug provider, і додайте його в App Check → Apps → Manage debug tokens. Токен — секрет.
5. **Зберіть і запустіть:**

```bash
./gradlew :app:installDebug
```

Назва моделі — `MODEL_NAME` у `app/src/main/java/com/isem/thirtyonedaysofandroidai/data/FirebaseGeminiClient.kt`.

## Тести

JVM юніт-тести: JUnit 5, AssertK, `kotlinx-coroutines-test`, fakes замість mocks. Вони покривають чисті правила (sampling, парсери, перевірки квізу, повтори, чи вміщається модель, стан завантаження, розрахунки harness, роутер) і кожну ViewModel.

```bash
./gradlew :app:testDebugUnitTest
```

У `app/src/androidTest` два експерименти, які звертаються до справжньої моделі (eval формату Дня 4 і демонстрація пам'яті Дня 5). Запускайте їх через `am instrument`, а не `connectedDebugAndroidTest`: та задача після тестів видаляє застосунок разом із зареєстрованим debug-токеном App Check. Точні команди — у [CLAUDE.md](CLAUDE.md).

## Структура проєкту

```text
app/src/main/java/com/isem/thirtyonedaysofandroidai/
├── domain/        чистий Kotlin: GeminiClient, Sampler, RoastParser, Interview, Quiz, Safe (AiError, withRetry),
│                  Device, Summary, LocalChat, Bench, ModelSlot, ModelDownload, Harness, Router
├── data/          Firebase AI Logic (FirebaseGeminiClient, Prompts, Safe: toAiError, safeModel), ML Kit GenAI
│                  (Device, Summary), LiteRT-LM (LocalLlm), WorkManager (ModelDownload), DataStore (Router)
├── presentation/  MainActivity, пакет на кожну вкладку, спільні компоненти, share, тема
└── di/            модулі Koin
app/src/debug/     App Check debug provider, debug-перемикач назви моделі
app/src/release/   Play Integrity provider
docs/images/       ілюстрації цього README
```

## Ліцензія

[MIT](LICENSE), крім коду, промтів і текстів, адаптованих з курсу [31 Days of Android AI](https://www.androidengineers.in/31-days-android-ai) від Android Engineers. У коді вони позначені «from the course» і належать авторам курсу; див. [NOTICE](NOTICE).

---

<p align="center">
  Створено під час <a href="https://www.androidengineers.in/31-days-android-ai">31 Days of Android AI</a> від Android Engineers разом із Claude Code як напарником.
</p>
