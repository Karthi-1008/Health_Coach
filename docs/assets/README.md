<a name="top"></a>
<div align="center">

<img src="docs/assets/banner.svg" alt="Health Coach — your personal AI nutrition coach. Rust core · Android · Jetpack Compose" width="100%">

<br>

**Talk to your food diary. See your whole day on one calm dashboard.**

An Android app with a Rust core. Tell it what you ate — by chat or voice. It asks the right follow-up question, saves the food to a local SQLite diary, and updates ~35 health factors. Bring your own AI key. Your health data stays on your phone.

<br>

[![Download APK](https://img.shields.io/badge/⬇_DOWNLOAD_APK-v0.1.0_debug-2E7D5B?style=for-the-badge&labelColor=0B1F17)](docs/assets/HealthCoach-debug.apk?raw=true)
[![Live site](https://img.shields.io/badge/LIVE_PREVIEW-interactive_site-F4893B?style=for-the-badge&labelColor=0B1F17)](docs/index.html)
[![Architecture](https://img.shields.io/badge/ARCHITECTURE-diagram-3B9AE1?style=for-the-badge&labelColor=0B1F17)](#how-it-works)

<br>

![Platform](https://img.shields.io/badge/Android-8.0%2B_(API_26)-3DDC84?style=flat-square&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack_Compose-Material_3-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)
![Rust](https://img.shields.io/badge/Rust-core_·_cdylib-B7410E?style=flat-square&logo=rust&logoColor=white)
![SQLite](https://img.shields.io/badge/SQLite-local_diary-003B57?style=flat-square&logo=sqlite&logoColor=white)
![License](https://img.shields.io/badge/License-MIT-9DB6AA?style=flat-square)

![Build](https://img.shields.io/badge/build-debug_APK_passes-2E9E5B?style=flat-square&logo=android&logoColor=white)
![Tests](https://img.shields.io/badge/rust_tests-3_passed-2E9E5B?style=flat-square&logo=rust&logoColor=white)
![Device test](https://img.shields.io/badge/device_test-not_run_yet-E8A33D?style=flat-square)

</div>

---

<div align="center">

<img src="docs/assets/demo.gif" alt="Animated demo: a user logs two idlis and sambar in chat. The coach asks a follow-up, saves the food, the dashboard rings update, and the macro card flips to show nudges." width="440">

**Live animation · chat → saved diary → dashboard update → flip cards**  
*Design preview built from the app's real screens and theme. The Android APK is not yet run on a device.*

</div>

---

## ✨ What it does

<table>
<tr>
<td width="50%" valign="top">

### 💬 Log food by talking
Type or speak: *“I had two idlis and sambar.”* The coach asks follow-ups — homemade or packet, portion size, label values — then saves the food. It never guesses when a detail is missing.

### 📊 One dashboard for the whole day
A calorie ring, macro rings, a coach nudge, “for you” cards ranked for your profile, and flip cards for each category: macros, vitamins, minerals, hydration, sleep, activity and body.

### 🎯 Targets that fit you
A deterministic baseline from WHO/FAO/NIH reference values, then AI refinement grounded by web search, with sanity guards. Saved on the phone.

</td>
<td width="50%" valign="top">

### 🃏 Flip cards and 7-day detail
Tap a category card to flip it. The back shows nudges and all factors. Tap any factor for a detail popup with a 7-day chart.

### 🎙 Hands-free call mode
Tap the mic to dictate one message, or start a call: listen → think → speak → listen again. Works with every provider using Android speech recognition + TTS.

### 🔔 Reminders that think
WorkManager wakes every ~2 hours. The Rust core decides if a notification is worth sending. Missing or partial data never triggers a “low” alarm.

</td>
</tr>
</table>

---

## <a id="how-it-works"></a>🧠 How it works

<div align="center">
<img src="docs/assets/architecture.svg" alt="Architecture: Jetpack Compose UI → AppViewModel → Core.kt → NativeCore JNI → Rust api.rs. Rust modules: chat.rs, nutrition.rs, dashboard.rs, targets.rs, db.rs, providers.rs. External: AI providers, USDA food data, web search." width="100%">
</div>

<br>

**One boundary. Every action is JSON.** Kotlin never touches the database or an AI provider. All logic lives in the Rust library.

```mermaid
%%{init: {'theme':'base','themeVariables':{'primaryColor':'#2E7D5B','primaryTextColor':'#fff','primaryBorderColor':'#6FD3A6','lineColor':'#F4893B','secondaryColor':'#F1ECE4','tertiaryColor':'#0B1F17'}}}%%
flowchart TD
    A["👤 You: 'I had two idlis and sambar'"] --> B["ChatScreen · Compose"]
    B --> C["AppViewModel"]
    C --> D["Core.kt → NativeCore"]
    D -->|JNI: dispatch method, json → json| E["Rust api.rs"]
    E --> F["chat.rs · JSON protocol"]
    F <--> G["providers.rs → AI provider"]
    F --> H["nutrition.rs"]
    H --> I["cache → India seed → USDA → AI estimate"]
    F --> J[("db.rs · SQLite diary")]
    J --> K["dashboard.rs · status, nudges, ranking, 7-day history"]
    K --> L["📱 Dashboard + flip cards update"]
    subgraph S["Rust core · libhealthcore.so"]
      E; F; H; I; J; K
    end
    style S fill:#123D2D,stroke:#6FD3A6,color:#EAF3EE
```

<br>

<table>
<tr>
<td width="33%" valign="top">

**1 · Onboarding**
Three quick steps: age, gender, height, weight, place, language, diet, activity, goal, conditions, allergies. BMI is calculated on the phone. The profile becomes the AI system prompt.

</td>
<td width="33%" valign="top">

**2 · Pick a provider**
Choose from a list and paste a key. Base URL, protocol and model are chosen automatically. The key is stored in Keystore-backed EncryptedSharedPreferences and passed to Rust at startup only.

</td>
<td width="33%" valign="top">

**3 · Chat, log, see**
The coach saves foods and lifestyle factors. Daily targets refine once after onboarding. The dashboard refreshes after every message and quick-log tap.

</td>
</tr>
</table>

### 🍽 How food becomes nutrition data

1. **Packaged label?** The user's label values win.
2. **Homemade dish?** The AI breaks it into ingredients and quantities.
3. **Lookup order:** SQLite cache → ~40 Indian seed foods → USDA FoodData Central → AI estimate.
4. **AI-only values** are flagged `estimated` in the UI.
5. **A total is `partial`** when too many logged foods lack that nutrient. Low alarms are suppressed for partial totals.

### 🚦 Status values

| `ok` | `on_track` | `building` / `near` | `low` / `over` | `nodata` |
|:---:|:---:|:---:|:---:|:---:|
| Target met | On track | Building up / near the limit | Running low / over the limit | No data yet |

---

## 🎮 Try the live preview

> The docs site is a small, dependency-free static site: **HTML + CSS + JavaScript**. No build step, no framework, instant load on GitHub Pages.

The landing page includes a **clickable visualizer** of the dashboard: add idlis, sambar, dal, paneer, eggs, coffee or a banana, tap water, flip the macro card, and watch rings, bars, status colors and nudges change live.

<div align="center">

[![Open the live preview](https://img.shields.io/badge/OPEN_THE_LIVE_PREVIEW-docs%2Findex.html-6FD3A6?style=for-the-badge&labelColor=0B1F17)](docs/index.html)

<sub>To publish it on GitHub Pages: **Settings → Pages → Source: Deploy from a branch → main → /docs → Save.**</sub>

</div>

---

## 📸 Screens

<div align="center">
<table>
<tr>
<td align="center" width="33%">
<img src="docs/assets/screen-onboarding.png" alt="Onboarding screen with name, age, gender chips, height, weight and BMI card" width="280"><br>
<b>01 · Onboarding</b><br>
<sub>Three steps. Saved on the phone.</sub>
</td>
<td align="center" width="33%">
<img src="docs/assets/screen-chat.png" alt="Chat screen: user logs two idlis and sambar; coach asks a follow-up and shows saved to your diary" width="280"><br>
<b>02 · Chat + voice</b><br>
<sub>The coach asks, then logs.</sub>
</td>
<td align="center" width="33%">
<img src="docs/assets/screen-home.png" alt="Dashboard: calorie ring 1,270 of 2,150 kcal, macro rings, coach nudge, for-you cards and Macros flashcard" width="280"><br>
<b>03 · Dashboard</b><br>
<sub>Rings, nudges, flip cards.</sub>
</td>
</tr>
</table>
<sub>UI mockups that match the Compose theme. Real device screenshots come after the first device test.</sub>
</div>

---

## 🚀 Quick start

### Option A · Install the debug APK

1. Download **[HealthCoach-debug.apk](docs/assets/HealthCoach-debug.apk?raw=true)** (26 MB).
2. On the phone, allow **Install unknown apps** for your browser or file manager.
3. Open the APK and install it.
4. Launch **Health Coach**, finish onboarding, pick an AI provider and paste your key.

| | |
|---|---|
| **Package** | `com.healthcoach.app` |
| **Version** | 0.1.0 (debug signed) |
| **Min Android** | 8.0 (API 26) |
| **ABIs** | `arm64-v8a`, `armeabi-v7a` |
| **Permissions** | Internet, Microphone, Notifications |
| **Not included** | Photo input (v1) |

> ⚠️ **Debug build, not device-tested yet.** The APK is built and signed with the Android debug key. If something breaks, open an issue with the steps.

### Option B · Build from source

**Prerequisites:** JDK 17, Android SDK (platform 35, build-tools), Android NDK `26.1.10909125`, Rust with Android targets, `cargo-ndk`, Gradle 8.7.

```bash
# 1. Rust targets + cargo-ndk
rustup target add aarch64-linux-android armv7-linux-androideabi
cargo install cargo-ndk

# 2. Rust unit tests (host build)
cd rust-core && cargo test

# 3. Build the debug APK (Gradle runs buildRust first)
cd ../android
gradle :app:assembleDebug

# 4. Install on a USB phone
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

<details>
<summary><b>Build notes and versions that actually work (Dec 2026)</b></summary>

- **AGP 8.5.2 with Gradle 8.7.** AGP 8.7.3 needs Gradle 8.9+, and only Gradle 8.7 was cached.
- **`android.suppressUnsupportedCompileSdk=35`** is set in `gradle.properties`.
- **`cargo-ndk` 4.x uses `-P 26`** for the API level. `-p` now means package name.
- **`local.properties`** must point to your Android SDK (`sdk.dir=...`). Create it if it is missing.
- **`ndkVersion = "26.1.10909125"`** is set in `app/build.gradle.kts`.
- The Rust build runs inside Gradle (`buildRust` task). First release build takes ~4 minutes because of LTO.
- Manual Rust build:
  `cargo ndk -t arm64-v8a -t armeabi-v7a -P 26 -o ../android/app/src/main/jniLibs build --release`
- There is no Gradle wrapper in the repo. Open `android/` in Android Studio, or install Gradle 8.7.

</details>

---

## 🧩 Features in detail

| Feature | What it does |
|---|---|
| 💬 **Conversation engine** | Strict JSON protocol with the AI: ask follow-up, log food, log lifestyle, or answer a question. Works with any chat-completion provider. |
| 🎙 **Voice** | Phone speech recognition + TextToSpeech. Tap mic for one message, or call mode for a hands-free loop. The AI only sees text. |
| 🍱 **Food resolution** | Cache → India seed → USDA → AI estimate. Handles packaged labels, homemade ingredients, quantities and units. |
| 📈 **Dashboard** | Calorie ring, macro rings, coach summary, quick log chips, “for you today” ranking, category flash cards, today's meals. |
| 🃏 **Flash cards** | 3D flip animation. Front: ring, headline, top 3 factors. Back: top 5 with nudges and “see all”. Attention cards pulse. |
| 🧬 **Factor catalog** | ~35 tracked factors — macros, vitamins, minerals, hydration, sleep, activity, body. Add one by adding a row in `nutrients.rs`. |
| 📅 **Factor detail** | Tap any factor for a detail popup with status, nudge, value vs target and a 7-day chart. |
| 🔔 **Reminders** | WorkManager runs every ~2 hours. Rust picks nudges and respects quiet data states. |
| 🔐 **Secrets** | API key in Keystore-backed EncryptedSharedPreferences. Rust keeps it in memory only. |
| 🌍 **Region & language** | Country, state, city and language shape the AI prompt and voice locale. AI replies follow the chosen language. |
| 🧮 **Targets** | Baseline + AI refinement from a web search, guarded against wild values. Recomputed on request. |

### 🔑 Supported AI providers

<table>
<tr>
<td valign="top" width="50%">

- **Google Gemini**
- **Groq**
- **OpenRouter**
- **Cerebras**
- **Mistral**
- **OpenAI**

</td>
<td valign="top" width="50%">

- **Anthropic**
- **xAI (Grok)**
- **DeepSeek**
- **Together**
- **Ollama** (local / custom URL)
- **Cloudflare Workers AI** (needs account id)

</td>
</tr>
</table>

*Free tiers, fallback model names and prices are unverified — see [Not verified yet](#-not-verified-yet).*

---

## 🏗 Tech stack

<table>
<tr>
<td valign="top" width="50%">

**Android shell**
- Kotlin 2.0.21
- Jetpack Compose + Material 3
- Coroutines, ViewModel
- WorkManager 2.10
- EncryptedSharedPreferences
- kotlinx.serialization

</td>
<td valign="top" width="50%">

**Rust core**
- `rust` cdylib → `libhealthcore.so`
- `rusqlite` (bundled SQLite)
- `reqwest` (rustls) + `serde`
- `jni` bridge
- `chrono`, `regex`
- Release profile: `opt-level = "z"`, LTO, strip

</td>
</tr>
</table>

### 📁 Repository layout

```text
healthcoach/
├── HealthCoach-debug.apk        ← ready-to-install debug build (26 MB)
├── docs/                        ← static site (GitHub Pages ready)
│   ├── index.html               ← landing page + interactive visualizer
│   ├── style.css / app.js       ← no framework, no build step
│   ├── demo.html                ← the UI used to render the animation
│   └── assets/                  ← banner, architecture SVG, GIF, screens, APK
├── rust-core/
│   ├── src/
│   │   ├── api.rs               ← ONE entry point: dispatch(method, json) → json
│   │   ├── jni_bridge.rs        ← Java_com_healthcoach_app_core_NativeCore_init/_call
│   │   ├── chat.rs              ← conversation engine + JSON protocol
│   │   ├── providers.rs         ← provider table, auto model pick, fallbacks
│   │   ├── nutrition.rs         ← cache → India seed → USDA → AI estimate
│   │   ├── targets.rs           ← baseline + AI refinement with guards
│   │   ├── dashboard.rs         ← factors, status, nudges, ranking, history
│   │   ├── nutrients.rs         ← catalog of ~35 factors
│   │   ├── db.rs / profile.rs / websearch.rs / engine.rs / models.rs / util.rs
│   │   └── error.rs
│   └── data/seed_foods_in.json  ← ~40 Indian foods (approximate values)
└── android/
    └── app/src/main/java/com/healthcoach/app/
        ├── core/                ← NativeCore (JNI), Core (typed wrappers), Dto
        ├── ui/                  ← AppViewModel, screens, components, theme
        ├── voice/               ← VoiceController (SpeechRecognizer + TTS)
        ├── reminders/           ← WorkManager worker
        └── data/                ← Prefs (encrypted API key)
```

### 🎨 Theme

| | Light | Dark |
|---|---|---|
| **Primary** | `#2E7D5B` sage green | `#6FD3A6` mint |
| **Accent** | `#F4893B` warm orange | `#FFB27A` |
| **Background** | `#FBF7F2` warm cream | `#14130F` |
| **Surface** | `#FFFFFF` | `#1C1B17` |
| **Ink** | `#1E1B16` | `#EAE4D9` |

Category colors: orange, green, purple, blue, indigo, teal, pink. Status colors: green `ok`, teal `on_track`, gold `building`/`near`, red `low`/`over`, gray `nodata`.

---

## 🔐 Privacy and data

- Your **health profile, meals, factor history, targets and reminders** live in SQLite on the phone.
- The **AI key** lives in Keystore-backed encrypted storage. Rust receives it at startup and keeps it in memory only.
- The **AI provider** sees what you type or say, plus your profile summary in the system prompt.
- **USDA** receives food search terms. **Web search** receives target-refinement queries.
- The app does **not** send health data anywhere else. There is no account and no backend of ours.
- The manifest sets `allowBackup="false"` and `usesCleartextTraffic="false"`.
- General guidance only — **not medical advice**.

---

## ⚠️ Not verified yet

Read this before you trust or ship the app.

1. **Device test** — the APK builds, but it has not been opened on a phone yet. Check onboarding, provider selection, chat, voice and reminders on a real device.
2. **Provider facts** (`providers.rs`) — free-tier limits, fallback model names and prices came from Dec 2026 web snippets. Check each provider's official page. Mistral and Cerebras free status was unclear. Hugging Face has no free inference and is left out.
3. **Cloudflare** — needs an account id. The app tries to discover it from the token, or the user can paste `ACCOUNT_ID:TOKEN`.
4. **Indian foods** — `seed_foods_in.json` values are approximate, written from general knowledge, **not from IFCT 2017**. Replace with a real import. Other countries use USDA, then an AI estimate.
5. **USDA** — uses `DEMO_KEY` by default, which is heavily rate limited. Paste a free personal key in Settings.
6. **Web search** (`websearch.rs`) — reads DuckDuckGo HTML. It is not an official API and may break or be blocked. Failures are swallowed and baseline targets still work. Swap in a keyed search API for reliability.
7. **Targets** — baseline values are adult-oriented approximations (WHO/FAO macros, sodium, potassium; NIH adult RDAs). Pregnancy, children and medical conditions are handled only by AI refinement. Needs review by a qualified professional before release.
8. **JNI names** — if you rename the Kotlin package or `NativeCore`, rename the `Java_...` functions in `jni_bridge.rs` and keep rules in `proguard-rules.pro`.
9. **Voice** — Android's recogniser may need internet on some phones, and silence timing differs by device.
10. **Launcher icon and notification icon** are system placeholders.
11. **Docs screens and GIF** are design previews from HTML, not device screenshots.

---

## 🗺 Not built yet

- Photo input (v2)
- Offline queue for chat
- Data export
- Tests for the Kotlin side
- Real icon set and brand assets
- Full localisation of UI strings (only AI replies follow the chosen language)
- Release signing config (release build has R8 shrinking enabled, untested)

---

## 📜 Credits and license

Built by **[Karthi-1008](https://github.com/Karthi-1008)**. MIT licensed — see [LICENSE](LICENSE).

<div align="center">

**If Health Coach helps you, star the repo and share what you logged.**

[⬆ Back to top](#top) · [🐞 Open an issue](https://github.com/Karthi-1008/Health_Coach/issues) · [⬇ Download APK](docs/assets/HealthCoach-debug.apk?raw=true)

</div>
