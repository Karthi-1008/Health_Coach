<a name="top"></a>
<div align="center">

<img src="docs/assets/logo-wordmark.png" alt="Health Coach" width="420">

<br>

**Talk to your food diary. See your whole day on one calm screen.**

An Android app with a Rust core. Log food by chat or by voice. The coach asks only what is missing, saves the food to a local diary, and updates your day: calories, macros, 35 nutrients, water, sleep, steps and weight. You bring your own AI key. Health data stays on the phone.

<br>

[![Download APK](https://img.shields.io/badge/⬇_DOWNLOAD_APK-v0.1.0_debug-2E7D5B?style=for-the-badge&labelColor=1E2A22)](docs/assets/HealthCoach-debug.apk?raw=true)
[![Open the site](https://img.shields.io/badge/OPEN_THE_SITE-interactive_preview-F4893B?style=for-the-badge&labelColor=1E2A22)](https://karthi-1008.github.io/Health_Coach/)
[![Architecture](https://img.shields.io/badge/SEE_IT_WORK-architecture-2BB0A6?style=for-the-badge&labelColor=1E2A22)](#how-it-works)

<br>

![Platform](https://img.shields.io/badge/Android-8.0%2B_(API_26)-3DDC84?style=flat-square&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack_Compose-Material_3-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)
![Rust](https://img.shields.io/badge/Rust-core_·_cdylib-B7410E?style=flat-square&logo=rust&logoColor=white)
![SQLite](https://img.shields.io/badge/SQLite-local_diary-003B57?style=flat-square&logo=sqlite&logoColor=white)
![License](https://img.shields.io/badge/License-MIT-2E7D5B?style=flat-square)

<br>

<img src="docs/assets/feature-graphic.jpg" alt="Health Coach: a phone showing the dashboard, next to a spread of dal, roti, salad, orange and avocado." width="100%">

</div>

---

<div align="center">

<img src="docs/assets/demo.gif" alt="Animated preview: two idlis and sambar are logged in chat. The coach asks a follow-up, saves the food, and the dashboard rings update. The macro card flips to show nudges." width="420">

**Chat → saved diary → dashboard update → flip cards**
*Animated UI preview built from the app screens and theme.*

</div>

---

## Overview

Health Coach turns a rough sentence into a logged meal. Type or say what you ate. The coach asks one short question when a portion or ingredient is unclear, then saves the food with its data source and updates the dashboard.

<table>
<tr>
<td width="33%" valign="top">

### Voice and chat

*"I had two idlis and sambar."* That is enough to start. If the coach needs the portion or whether the sambar was homemade, it asks one short question. It does not guess.

</td>
<td width="33%" valign="top">

### One-screen dashboard

Calorie ring, macro rings, a coach line, ranked "for you" cards, and flip cards for nutrients, water, sleep, activity and body. Tap a card to flip it. Tap a factor for a 7-day chart.

</td>
<td width="33%" valign="top">

### Local-first privacy

Profile, meals, targets and history live in a SQLite database on the phone. The AI key is stored with Keystore-backed encryption. No account, no backend, no ads.

</td>
</tr>
</table>

---

## <a id="how-it-works"></a>How it works

1. **Log a meal.** Type a message or start a call. A rough sentence is fine.
2. **Answer what is missing.** "Homemade or packet? Small or medium?" One short question, at most two items at a time.
3. **Watch the day update.** The Rust core saves the food and refreshes the dashboard at once. Tap a card to flip it or open a 7-day factor chart.

<div align="center">
<br>
<img src="docs/assets/architecture.svg" alt="Architecture diagram: Compose screens call the Rust core over one JSON boundary. Rust handles chat, food lookup, database, targets and providers. Outside services: the chosen AI provider, USDA food data and a web search." width="100%">
</div>

**One boundary. Every action is JSON.** The Android layer never touches the database or an AI provider directly. All logic lives in one Rust library, `libhealthcore.so`. Kotlin sends a method name and a JSON payload over JNI and receives JSON back.

```mermaid
%%{init: {'theme':'base','themeVariables':{'primaryColor':'#2E7D5B','primaryTextColor':'#fff','primaryBorderColor':'#6FD3A6','lineColor':'#F4893B','secondaryColor':'#F1ECE4','tertiaryColor':'#1E2A22'}}}%%
flowchart TD
    A["User: 'I had two idlis and sambar'"] --> B["Chat screen · Compose"]
    B --> C["AppViewModel"]
    C --> D["Core.kt → NativeCore"]
    D -->|JNI: method, json → json| E["Rust api.rs"]
    E --> F["chat.rs · strict reply format"]
    F <--> G["providers.rs → AI provider"]
    F --> H["nutrition.rs"]
    H --> I["saved result → India seed → USDA → AI estimate"]
    F --> J[("db.rs · SQLite diary")]
    J --> K["dashboard.rs · status, nudges, ranking, 7-day history"]
    K --> L["Dashboard and flip cards update"]
    subgraph S["Rust core · libhealthcore.so"]
      E; F; H; I; J; K
    end
    style S fill:#D7F0E3,stroke:#2E7D5B,color:#1E2A22
```

### From food to numbers

<div align="center">
<img src="docs/assets/food-lookup.svg" alt="Food lookup path: the saved result cache first, then the India seed table, then USDA FoodData Central with your key, then an AI estimate. The first step that answers wins, and the saved card shows the source." width="100%">
</div>

1. **Packet with a label?** The numbers on the label win. Nothing is looked up.
2. **Homemade dish?** The coach asks for the main ingredients and amounts, and the core adds them up.
3. **Plain food?** The core checks, in order: saved result (works offline) → India seed table → USDA FoodData Central → AI estimate.
4. **AI values are marked approximate** in the saved card and on the dashboard.
5. **A total is marked partial** when too many logged foods lack that nutrient. Low warnings are held back for partial totals.

---

## Voice call

<div align="center">
<img src="docs/assets/voice-call.svg" alt="One call, four turns: you speak with the mic on, the coach thinks with the mic off, the coach speaks with the mic off, then a 0.5 second gap before the mic opens again. Tap Interrupt and talk to speak early." width="100%">
</div>

The call runs in clear turns, like a walkie-talkie. The mic and the coach voice are never active at the same time.

| Turn | What is on screen | Mic | Action |
|---|---|---|---|
| **Your turn** | Teal orb, "Your turn — I'm listening", "You · speaking" chip. Words appear as you talk. | **On** | Speak when ready. A long pause opens the mic again. |
| **Thinking** | Orange orb, "Thinking about your answer…", "Coach · thinking". | **Off** | Wait a moment. Text input stays available. |
| **Coach speaks** | Green orb, "Coach is speaking", "Coach · speaking". The reply is also in the chat. | **Off** | Tap **Interrupt & talk** to stop the voice and start your turn. |
| **Short gap** | Grey orb, "Your turn in a moment…". | **Off** | Half a second passes, so the last word of the reply is not recorded. |
| **Ready** | Grey orb, "Tap the mic to talk". | **Off** | Tap to talk, type, or end the call. |

How the call controls turns:

- **Fresh speech recogniser per turn**, tied to a turn id. A late callback from an old turn is dropped.
- **Mic off while the coach thinks and speaks.** The next turn starts only after the reply is read aloud, plus a 0.5 s gap.
- **Interrupt & talk.** Stops the voice at once and opens the mic after 0.12 s.
- **About 2.5 s of silence** ends your turn. A quiet moment, a "no match" or a busy speech service opens the mic again instead of ending the call.
- **One reply at a time.** A second final result is ignored while the first is still in flight.
- **Speaker state is always visible:** two chips ("You", "Coach"), a coloured orb, a title and a one-line hint.

---

## Food database and USDA key

A free USDA FoodData Central key can be pasted in **Settings → Food database**. The app shows whether that key is in use and what USDA answered.

| Where | What it shows |
|---|---|
| **Settings card** | **In use:** "Your USDA key (…abcd)" or "Shared DEMO_KEY". **Last lookup:** the food, the source that answered, what the USDA call did ("ok", "HTTP 429 (rate limit)", "HTTP 401 (key rejected)", "not called (saved result)"), and the time. |
| **Save key / Test connection** | Saving the key sends one small test request to USDA and reports the result: accepted, rejected, rate limited, or no connection. **Test connection** repeats it at any time. |
| **Chat saved card** | Under each saved food: `Data: USDA FoodData Central`, `Data: India seed table (approximate)`, `Data: AI estimate (approximate)`, `Data: Package label` or `Data: Homemade (sum of ingredients)`. |
| **Personal key added** | Cached AI-only values are cleared, so those foods are looked up again and USDA gets the first chance. |
| **Empty key box** | Saving an empty box returns to the shared `DEMO_KEY`. |

The shared `DEMO_KEY` works for a few lookups a day. A free personal key from api.data.gov gives a much higher limit.

---

## Screens

<div align="center">
<table>
<tr>
<td align="center" width="33%">
<img src="docs/assets/screen-onboarding.png" alt="Onboarding preview: name, age, gender chips, height, weight and a BMI card." width="260"><br>
<b>01 · Onboarding</b><br>
<sub>Three short steps, saved locally.</sub>
</td>
<td align="center" width="33%">
<img src="docs/assets/screen-chat.png" alt="Chat preview: the user logs two idlis and sambar, the coach asks a follow-up and shows the saved foods." width="260"><br>
<b>02 · Chat and voice</b><br>
<sub>The coach asks, then saves.</sub>
</td>
<td align="center" width="33%">
<img src="docs/assets/screen-home.png" alt="Dashboard preview: calorie ring, macro rings, coach line, cards for you and a macro flash card." width="260"><br>
<b>03 · Dashboard</b><br>
<sub>Rings, nudges, flip cards.</sub>
</td>
</tr>
</table>
<sub>UI previews built from the app's Compose theme.</sub>
</div>

---

## Interactive preview site

Live at **[karthi-1008.github.io/Health_Coach](https://karthi-1008.github.io/Health_Coach/)**. The `docs/` folder is plain HTML, CSS and one JavaScript file: no framework and no build step.

- **Voice call preview**: start a scripted call and watch the turns, the mic badge, the speaker chips and the **Interrupt & talk** button.
- **Dashboard preview**: tap foods, add water, flip the macro card, and read the data source of each food.
- **USDA key preview**: paste test text and see how the Settings card reports a good key, a bad key or `DEMO_KEY`.

---

## Features

| Feature | What it does |
|---|---|
| **Conversation** | A strict reply format tells the AI when to ask one more question, when to save food, when to log water or sleep, and when to answer. |
| **Voice** | Phone speech recognition and text-to-speech. Tap the mic for one message, or start a call with clear turns, an interrupt button and a 0.5 s gap. |
| **Dashboard** | Calorie ring, macro rings, coach line, quick log chips, "for you today", category flip cards and today's meals. |
| **Flip cards** | Front: ring, headline, top factors. Back: nudges and the full list. Cards that need attention rise and pulse. |
| **Factor list** | About 35 factors: macros, vitamins, minerals, water, sleep, activity and body. Add one with a row in `nutrients.rs`. |
| **Factor detail** | Tap a factor for status, value against target and a 7-day chart. |
| **Food lookup** | Saved result → India seed → USDA FoodData Central → AI estimate. Handles packet labels and homemade ingredients. |
| **Food database status** | Shows the USDA key in use, a live key test, what the last lookup did, and the source of every saved food. |
| **Targets** | A baseline from WHO and standard adult values, then AI refinement grounded by web search with guards. Saved on the phone. |
| **Reminders** | A worker checks every ~2 hours. Rust decides if a reminder is worth sending and stays quiet for missing or partial data. |
| **Secrets** | The AI key lives in Keystore-backed encrypted storage. Rust keeps it in memory only. |
| **Region and language** | Country, state, city and language shape the AI prompt and the voice locale. AI replies follow the chosen language. |

### Supported AI providers

<table>
<tr>
<td valign="top" width="50%">

- **Google Gemini**
- **Groq**
- **OpenRouter**
- **Cerebras**
- **Mistral**
- **OpenAI**
- **Anthropic**

</td>
<td valign="top" width="50%">

- **xAI (Grok)**
- **DeepSeek**
- **SambaNova**
- **Cohere (trial key)**
- **NVIDIA NIM**
- **Cloudflare Workers AI** (needs an account id)

</td>
</tr>
</table>

Free limits, fallback model names and prices change often. Check each provider's official page for current values.

---

## Quick start

### Install the debug APK

1. Download **[HealthCoach-debug.apk](docs/assets/HealthCoach-debug.apk?raw=true)** (about 31 MB).
2. Allow **Install unknown apps** for the browser or file manager on the phone.
3. Open the file and install it.
4. Launch **Health Coach**, finish onboarding, pick an AI provider and paste a key.
5. Optional: add a free USDA key in **Settings → Food database** and tap **Save key**.

| | |
|---|---|
| **Package** | `com.healthcoach.app` |
| **Version** | 0.1.0 (debug signed) |
| **Min Android** | 8.0 (API 26) |
| **ABIs** | `arm64-v8a`, `armeabi-v7a` |
| **Permissions** | Internet, Microphone, Notifications |
| **Not in v1** | Photo input |

This is a debug build, signed with the Android debug key.

### Build from source

**Needs:** JDK 17, Android SDK (platform 35, build-tools), Android NDK `26.1.10909125`, Rust with Android targets, `cargo-ndk`, Gradle 8.7.

```bash
# 1. Rust phone targets + cargo-ndk
rustup target add aarch64-linux-android armv7-linux-androideabi
cargo install cargo-ndk

# 2. Rust unit tests
cd rust-core && cargo test

# 3. Build the debug APK (Gradle runs the Rust build first)
cd ../android
gradle :app:assembleDebug

# 4. Install on a phone with USB debugging
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

<details>
<summary><b>Build notes</b></summary>

- **AGP 8.5.2 with Gradle 8.7.** AGP 8.7.3 needs Gradle 8.9 or newer.
- **`android.suppressUnsupportedCompileSdk=35`** is set in `gradle.properties`.
- **`cargo-ndk` 4.x uses `-P 26`** for the API level. `-p` now means package name.
- **`local.properties`** must point to your Android SDK (`sdk.dir=...`).
- **`ndkVersion = "26.1.10909125"`** is set in `app/build.gradle.kts`.
- Gradle runs the Rust build in the `buildRust` task before the APK is packaged.
- Manual Rust build:
  `cargo ndk -t arm64-v8a -t armeabi-v7a -P 26 -o ../android/app/src/main/jniLibs build --release`
- There is no Gradle wrapper in the repo. Open `android/` in Android Studio, or install Gradle 8.7.
- Launcher, adaptive and notification icons are generated from the brand art with `python scripts/make_icons.py` (needs Pillow).

</details>

---

## Tech stack

<table>
<tr>
<td valign="top" width="50%">

**Android**
- Kotlin 2.0.21
- Jetpack Compose + Material 3
- Coroutines, ViewModel
- WorkManager
- EncryptedSharedPreferences
- kotlinx.serialization

</td>
<td valign="top" width="50%">

**Rust core**
- `cdylib` → `libhealthcore.so`
- `rusqlite` (bundled SQLite)
- `reqwest` (rustls) + `serde`
- `jni` bridge
- `chrono`, `regex`
- Release profile: `opt-level = "z"`, LTO, strip

</td>
</tr>
</table>

### Repository layout

```text
healthcoach/
├── HealthCoach-debug.apk          ready-to-install debug build
├── README.md
├── docs/                          static site (GitHub Pages)
│   ├── index.html                 landing page with live previews
│   ├── style.css / app.js         no framework, no build step
│   ├── demo.html                  mockup page used for the GIF and screens
│   └── assets/                    brand art, diagrams, screens, demo GIF, APK copy
├── scripts/
│   └── make_icons.py              generates Android launcher and notification icons
├── rust-core/
│   ├── src/
│   │   ├── api.rs                 one entry point: dispatch(method, json) → json
│   │   ├── jni_bridge.rs          Java_com_healthcoach_app_core_NativeCore_init/_call
│   │   ├── chat.rs                conversation engine + reply format
│   │   ├── providers.rs           provider table, model pick, fallbacks
│   │   ├── nutrition.rs           lookup order, USDA status and key test
│   │   ├── targets.rs             baseline + AI refinement with guards
│   │   ├── dashboard.rs           factors, status, nudges, ranking, history
│   │   ├── nutrients.rs           catalog of about 35 factors
│   │   ├── db.rs / profile.rs / websearch.rs / engine.rs / models.rs / util.rs / error.rs
│   │   └── ...
│   └── data/seed_foods_in.json    about 40 Indian foods (approximate values)
└── android/
    └── app/src/main/
        ├── AndroidManifest.xml
        ├── res/                   launcher, adaptive and notification icons; theme; strings
        └── java/com/healthcoach/app/
            ├── core/              NativeCore (JNI), Core, DTOs
            ├── ui/                AppViewModel, screens, components, theme
            ├── voice/             VoiceController (speech recognition + TTS)
            ├── reminders/         WorkManager worker
            └── data/              Prefs (encrypted AI key, USDA key)
```

### Theme

| | Colour | Where it is used |
|---|---|---|
| **Sage green** | `#2E7D5B` | Primary buttons, rings, logo, the coach |
| **Warm orange** | `#F4893B` | Accent, the sun in the logo, thinking state |
| **Teal** | `#2BB0A6` | Your turn in a call, on-track status |
| **Cream** | `#FBF7F2` | App and site background |
| **Ink** | `#1E2A22` | Text |
| **Soft mint** | `#D7F0E3` | Saved cards, badges, success |

Status colours: green `ok`, teal `on_track`, gold `building`/`near`, red `low`/`over`, grey `nodata`.

---

## Privacy and data

- **Profile, meals, factor history, targets and reminders** live in SQLite on the phone.
- The **AI key** is kept in Keystore-backed encrypted storage. Rust gets it at startup and keeps it in memory only.
- The **AI provider** sees the chat text and voice transcript, plus a summary of the profile in the system prompt.
- **USDA** receives food search terms and the USDA key. **Web search** receives queries used to refine targets.
- The **USDA key** is stored in plain preferences on the phone. It is a free data key, not a medical record.
- The app sends health data nowhere else. There is no account and no backend of this project.
- The manifest sets `allowBackup="false"` and `usesCleartextTraffic="false"`.
- General guidance only. **Not medical advice.**

---

## Roadmap

- Photo input for meals
- Data export
- Offline queue for chat
- Release signing config and a release build
- Translation of UI text (AI replies already follow the chosen language)
- Kotlin unit and UI tests
- USDA data refresh for the India seed table (current values are approximate)

---

## License

MIT — see [LICENSE](LICENSE). Built by [Karthi-1008](https://github.com/Karthi-1008). Logo and illustrations by the project owner.

<div align="center">

[⬆ Back to top](#top) · [Open the site](https://karthi-1008.github.io/Health_Coach/) · [Download APK](docs/assets/HealthCoach-debug.apk?raw=true)

</div>
