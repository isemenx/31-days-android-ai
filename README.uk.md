<p align="center">
  <img src="docs/images/banner.svg" alt="31 days Android + AI: один Android-застосунок, який щодня отримує нову функцію; Kotlin, Jetpack Compose, Gemini і Firebase AI Logic" width="100%">
</p>

<p align="center">
  <a href="README.md">English</a> · <b>Українська</b>
</p>

Мій проєкт для безкоштовного челенджу [**31 Days of Android AI**](https://www.androidengineers.in/31-days-android-ai) від Android Engineers: щодня одна невелика AI-функція, яку я вимірюю і публікую. Це один Android-застосунок, у якому щодня з'являється нова вкладка. Кожен день має власні коміти `Day N: …`, тож історію можна читати як курс.

<p align="center">
  <img src="docs/images/week1.svg" alt="Тиждень 1, перший AI-застосунок: День 1 що таке LLM, День 2 стрімінг, День 3 контроль випадковості, День 4 керування моделлю, День 5 пам'ять чату, День 6 надійна відповідь, День 7 production-safe і реліз" width="100%">
</p>

## Зміст

- [Що всередині](#що-всередині)
- [Тиждень 1 по днях](#тиждень-1-по-днях)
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

## Архітектура

<p align="center">
  <img src="docs/images/architecture.svg" alt="Архітектура: presentation імпортує domain, data реалізує domain, di з'єднує їх через Koin, а data звертається до Gemini через Firebase AI Logic з App Check" width="100%">
</p>

- **Clean Architecture, пакети за шарами.** `domain/` — чистий Kotlin без імпортів Android чи Firebase; `presentation/` і `data/` залежать від нього і ніколи одне від одного. Обидва бачить лише `di/`.
- **Розділення Root / Screen.** `XxxRoot` бере ViewModel з Koin і збирає `uiState`; `XxxScreen` не має стану, тож на нього спираються previews і тести. Стан — один `MutableStateFlow<XxxUiState>` на екран.
- **Без бібліотеки навігації.** `MainActivity` містить рядок вкладок із прокруткою; кожна вкладка зберігає свій `rememberSaveable`-стан при перемиканні.
- **Gemini через Firebase AI Logic.** API-ключ живе у Firebase, а не в застосунку. App Check працює з debug provider у debug-збірці та з Play Integrity у release.
- **Безпечні запити.** `toAiError()` перетворює кожен виняток Firebase на один із восьми `AiError`; `withRetry` повторює тимчасові (немає мережі, квота, зайнятий сервер, тайм-аут) до 3 разів з паузами й jitter.

**Стек:** Kotlin 2.2 · Jetpack Compose (BOM 2026.02) з Material 3 · Firebase AI Logic (Firebase BOM 35.2) · Koin 4.2 · Coroutines · AGP 9.5 · minSdk 24.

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

176 JVM юніт-тестів: JUnit 5, AssertK, `kotlinx-coroutines-test`, fakes замість mocks.

```bash
./gradlew :app:testDebugUnitTest
```

У `app/src/androidTest` два експерименти, які звертаються до справжньої моделі (eval формату Дня 4 і демонстрація пам'яті Дня 5). Запускайте їх через `am instrument`, а не `connectedDebugAndroidTest`: та задача після тестів видаляє застосунок разом із зареєстрованим debug-токеном App Check. Точні команди — у [CLAUDE.md](CLAUDE.md).

## Структура проєкту

```text
app/src/main/java/com/isem/thirtyonedaysofandroidai/
├── domain/        чистий Kotlin: GeminiClient, Sampler, RoastParser, Interview, Quiz, Safe (AiError, withRetry)
├── data/          Firebase AI Logic: FirebaseGeminiClient, Prompts, Interview, Quiz, Safe (toAiError, safeModel)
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
