<a name="top"></a>
<div align="center">

<img src="docs/assets/logo-wordmark.png" alt="Health Coach" width="420">

<br>

**Talk to your food diary. See your whole day on one calm screen.**

An Android app with a Rust core. Tell it what you ate — by chat or by voice. It asks only what it still needs to know, saves the food to a local diary, and fills in your day: calories, macros, about 35 nutrients, water, sleep, steps and weight. You bring your own AI key. Your health data stays on your phone.

<br>

[![Download APK](https://img.shields.io/badge/⬇_DOWNLOAD_APK-v0.1.0_debug-2E7D5B?style=for-the-badge&labelColor=1E2A22)](docs/assets/HealthCoach-debug.apk?raw=true)
[![Open the site](https://img.shields.io/badge/OPEN_THE_SITE-interactive_preview-F4893B?style=for-the-badge&labelColor=1E2A22)](docs/index.html)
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

<img src="docs/assets/demo.gif" alt="Animated demo: a person logs two idlis and sambar in chat. The coach asks a follow-up, saves the food, then the dashboard rings update and the macro card flips to show nudges." width="420">

**Chat → saved diary → dashboard update → flip cards**  
*Design preview made from the app's real screens and theme. The Android APK has not been run on a phone yet.*

</div>

---

## What it is

<table>
<tr>
<td width="33%" valign="top">

### 🎙 Say it or type it

*“I had two idlis and sambar.”* That is enough to start. If the coach needs the portion, or whether the sambar was homemade, it asks one short question. It does not guess.

</td>
<td width="33%" valign="top">

### 📊 See your whole day

One screen: a calorie ring, macro rings, a gentle coach line, “for you” cards ranked for your profile, and flip cards for each group of nutrients, water, sleep, activity and body.

</td>
<td width="33%" valign="top">

### 🔐 Keep it on the phone

Your profile, meals, targets and history live in a database on the phone. Your AI key is stored encrypted. No account, no server of ours, no ads.

</td>
</tr>
</table>

---

## <a id="how-it-works"></a>How it works

<div align="center">

<img src="docs/assets/onboarding-art.jpg" alt="Three illustrations side by side: a man telling his phone about a meal, a set of coloured rings filling up, and a woman reading a nutrition label on a packet." width="100%">

</div>

1. **Tell it what you ate.** Type it or say it. A rough sentence is fine.
2. **Answer only what is missing.** “Homemade or packet? Small or medium?” One short question, at most two items at a time.
3. **Watch your day fill in.** The Rust core saves the food and the dashboard updates right away. Tap a card to flip it. Tap a factor for a 7-day chart.

<div align="center">
<br>
<img src="docs/assets/architecture.svg" alt="Architecture diagram: Compose screens call the Rust core over one JSON boundary. Rust handles chat, food lookup, database, targets and providers. Outside services: the AI provider you choose, USDA food data and a web search." width="100%">
</div>

**One boundary. Every action is JSON.** The Android side never touches the database or an AI provider. All the logic lives in one Rust library, `libhealthcore.so`.

```mermaid
%%{init: {'theme':'base','themeVariables':{'primaryColor':'#2E7D5B','primaryTextColor':'#fff','primaryBorderColor':'#6FD3A6','lineColor':'#F4893B','secondaryColor':'#F1ECE4','tertiaryColor':'#1E2A22'}}}%%
flowchart TD
    A["👤 You: 'I had two idlis and sambar'"] --> B["Chat screen · Compose"]
    B --> C["AppViewModel"]
    C --> D["Core.kt → NativeCore"]
    D -->|JNI: method, json → json| E["Rust api.rs"]
    E --> F["chat.rs · strict reply format"]
    F <--> G["providers.rs → AI provider"]
    F --> H["nutrition.rs"]
    H --> I["saved result → India seed → USDA → AI estimate"]
    F --> J[("db.rs · SQLite diary")]
    J --> K["dashboard.rs · status, nudges, ranking, 7-day history"]
    K --> L["📱 Dashboard and flip cards update"]
    subgraph S["Rust core · libhealthcore.so"]
      E; F; H; I; J; K
    end
    style S fill:#D7F0E3,stroke:#2E7D5B,color:#1E2A22
```

### How food becomes numbers

<div align="center">
<img src="docs/assets/food-lookup.svg" alt="Food lookup path: the saved result cache first, then the India seed table, then USDA FoodData Central with your key, then an AI estimate. The first step that answers wins, and the saved card shows the source." width="100%">
</div>

1. **Packet with a label?** The numbers you read out win. Nothing is looked up.
2. **Homemade dish?** The coach asks for the main ingredients and amounts, and the core adds them up.
3. **Plain food?** It checks, in order: saved result (works offline) → India seed table → USDA FoodData Central → AI estimate.
4. **Anything from the AI is marked approximate** in the saved card and on the dashboard.
5. **A total is marked partial** when too many logged foods lack that nutrient. Low warnings are held back for partial totals.

---

## Voice call: clear turns between you and the coach

<div align="center">
<img src="docs/assets/voice-call.svg" alt="One call, four turns: you speak with the mic on, the coach thinks with the mic off, the coach speaks with the mic off, then a 0.5 second gap before the mic opens again. Tap Interrupt and talk to speak early." width="100%">
</div>

Earlier, the call could talk over you: the mic and the text-to-speech could both be active, and a short silence or a busy speech service could end the call. The call now moves in clear turns, like a walkie-talkie with good manners.

| Turn | What you see | Mic | What you can do |
|---|---|---|---|
| **Your turn** | Teal orb, “Your turn — I'm listening”, “You · speaking” chip. Your words appear as you talk. | **On** | Speak when you are ready. A long pause just opens the mic again. |
| **Thinking** | Orange orb, “Thinking about your answer…”, “Coach · thinking”. | **Off** | Wait a moment. You can still type below. |
| **Coach speaks** | Green orb, “Coach is speaking”, “Coach · speaking”. The reply text is in the chat. | **Off** | Tap **Interrupt & talk** to stop the voice at once and start your turn. |
| **Short gap** | Grey orb, “Your turn in a moment…”. | **Off** | Half a second passes, so the last word of the reply is not recorded. |
| **Ready** | Grey orb, “Tap the mic to talk”. | **Off** | Tap to talk, type, or end the call. |

**What changed in the call code**

- **A fresh speech recogniser for each turn**, with a turn id. A late callback from an old turn is dropped and cannot restart or overwrite the new one.
- **The mic is off while the coach thinks and speaks.** The next turn starts only after the reply has been read aloud, plus a 0.5 s gap.
- **Interrupt button.** Tapping “Interrupt & talk” stops the voice at once and opens the mic after 0.12 s.
- **It waits longer for you.** The silence window is now about 2.5 s, and a quiet moment, a “no match”, or a busy speech service just opens the mic again. It no longer ends the call.
- **No double sends.** A second final result is ignored while the first is still on its way.
- **Who is speaking is always on screen**: two chips (“You”, “Coach”), a coloured orb, a title and a one-line hint.

> The call has not been tested on a phone yet. Speech recognition and silence timing differ by phone. If the call misbehaves on your device, open an issue with the phone model and what you saw.

---

## Food data: see which database answered

You can paste your own free USDA FoodData Central key in **Settings → Food database**. The app now makes it clear whether that key is really in use.

| Where | What you see |
|---|---|
| **Settings card** | **In use:** “Your USDA key (…abcd)” or “Shared DEMO_KEY”. **Last lookup:** the food, the source that answered, what the USDA call did (“ok”, “HTTP 429 (rate limit)”, “HTTP 401 (key rejected)”, “not called (saved result)”), and the time. |
| **Save key** | Saves the key, sends one tiny test request to USDA, and reports the real answer at once: accepted, rejected, rate limited, or no connection. A **Test connection** button repeats the check anytime. |
| **Chat → “Saved to your diary”** | Under each saved food: `Data: USDA FoodData Central`, `Data: India seed table (approximate)`, `Data: AI estimate (approximate)`, `Data: Package label` or `Data: Homemade (sum of ingredients)`. |
| **When you add a personal key** | Old AI-only values in the food cache are cleared, so those foods are looked up again and USDA gets the first chance. |
| **Clearing the box** | Saving an empty key goes back to the shared `DEMO_KEY`. Before, an empty box left the old key active. |

> The shared `DEMO_KEY` works, but only for a few lookups a day. A free personal key from api.data.gov gives you a much higher limit.

---

## Try the interactive site

The `docs/` folder is a small static site: **HTML, CSS and one JavaScript file**. No build step, no framework, loads instantly.

- **Voice call preview**: start a scripted call and watch the turns, the mic on/off badge, the speaker chips and the “Interrupt & talk” button.
- **Dashboard preview**: tap foods, add water, flip the macro card, and see which data source each food names.
- **USDA key card preview**: paste any test text and see how the Settings card reports a good key, a bad key, or `DEMO_KEY`.

<div align="center">

[![Open the site](https://img.shields.io/badge/OPEN_docs%2Findex.html-mint-6FD3A6?style=for-the-badge&labelColor=1E2A22)](docs/index.html)

<sub>GitHub Pages: **Settings → Pages → Deploy from a branch → main → /docs → Save.** The address is `https://karthi-1008.github.io/Health_Coach/`.</sub>

</div>

---

## Screens and art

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
<sub>Design previews that follow the Compose theme. Real phone screenshots come after the first device test.</sub>
</div>

<br>

<div align="center">
<table>
<tr>
<td align="center" width="25%"><img src="docs/assets/app-icon.png" alt="App icon: a green heart shaped like a leaf, with an orange sun." width="110"><br><b>App icon</b><br><sub>Heart-leaf and sun.</sub></td>
<td align="center" width="25%"><img src="docs/assets/monochrome-icon.png" alt="Monochrome version of the heart-leaf icon." width="110"><br><b>Monochrome mark</b><br><sub>For notifications and themed icons.</sub></td>
<td align="center" width="25%"><img src="docs/assets/splash.jpg" alt="Splash illustration: a bowl of vegetables and fruit with leaves and a warm orange sun." width="110" style="border-radius:14px"><br><b>Splash art</b><br><sub>A bowl of good food.</sub></td>
<td align="center" width="25%"><img src="docs/assets/empty-state.jpg" alt="Empty-state illustration: a line drawing of a plate with a fork and spoon and a small leaf." width="110" style="border-radius:14px"><br><b>Empty state</b><br><sub>A calm plate before the first meal.</sub></td>
</tr>
</table>
<sub>The Android launcher and notification icons are still system placeholders. These images are used on the site and in the README.</sub>
</div>

---

## Quick start

### Option A · Install the debug APK

1. Download **[HealthCoach-debug.apk](docs/assets/HealthCoach-debug.apk?raw=true)** (about 31 MB).
2. On the phone, allow **Install unknown apps** for your browser or file manager.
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

> ⚠️ **Debug build, not tested on a device yet.** The APK is signed with the Android debug key. If something breaks, open an issue with the steps you took.

### Option B · Build from source

**Needs:** JDK 17, Android SDK (platform 35, build-tools), Android NDK `26.1.10909125`, Rust with Android targets, `cargo-ndk`, Gradle 8.7.

```bash
# 1. Rust phone targets + cargo-ndk
rustup target add aarch64-linux-android armv7-linux-androideabi
cargo install cargo-ndk

# 2. Rust unit tests on your computer
cd rust-core && cargo test

# 3. Build the debug APK (Gradle runs the Rust build first)
cd ../android
gradle :app:assembleDebug

# 4. Install on a USB phone
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

<details>
<summary><b>Build notes and versions that work (Dec 2026)</b></summary>

- **AGP 8.5.2 with Gradle 8.7.** AGP 8.7.3 needs Gradle 8.9 or newer.
- **`android.suppressUnsupportedCompileSdk=35`** is set in `gradle.properties`.
- **`cargo-ndk` 4.x uses `-P 26`** for the API level. `-p` now means package name.
- **`local.properties`** must point to your Android SDK (`sdk.dir=...`).
- **`ndkVersion = "26.1.10909125"`** is set in `app/build.gradle.kts`.
- Gradle runs the Rust build in the `buildRust` task before the APK is packaged.
- Manual Rust build:
  `cargo ndk -t arm64-v8a -t armeabi-v7a -P 26 -o ../android/app/src/main/jniLibs build --release`
- There is no Gradle wrapper in the repo. Open `android/` in Android Studio, or install Gradle 8.7.

</details>

---

## Features

| Feature | What it does |
|---|---|
| 💬 **Conversation** | A strict reply format tells the AI when to ask one more question, when to save food, when to log water or sleep, and when to just answer. |
| 🎙 **Voice** | The phone's speech recognition and text-to-speech. Tap the mic for one message, or start a call with clear turns, an interrupt button and a 0.5 s gap. |
| 📊 **Dashboard** | Calorie ring, macro rings, coach line, quick log chips, “for you today”, category flip cards and today's meals. |
| 🃏 **Flip cards** | Front: ring, headline, top factors. Back: nudges and the full list. Cards that need attention rise and pulse. |
| 🧬 **Factor list** | About 35 factors: macros, vitamins, minerals, water, sleep, activity and body. Add one with a row in `nutrients.rs`. |
| 📅 **Factor detail** | Tap a factor for status, value against target and a 7-day chart. |
| 🍽 **Food lookup** | Saved result → India seed → USDA FoodData Central → AI estimate. Packet labels and homemade ingredients are handled. |
| 🗄 **Food database status** | Shows the USDA key in use, a live key test, what the last lookup did, and the source of every saved food. |
| 🎯 **Targets** | A baseline from WHO and standard adult values, then AI refinement grounded by web search with guards. Saved on the phone. |
| 🔔 **Reminders** | A worker checks every ~2 hours. Rust decides if a reminder is worth sending and stays quiet for missing or partial data. |
| 🔐 **Secrets** | The AI key lives in Keystore-backed encrypted storage. Rust keeps it in memory only. |
| 🌍 **Region and language** | Country, state, city and language shape the AI prompt and the voice locale. AI replies follow the chosen language. |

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

*Free limits, fallback model names and prices are unverified. See [Not verified yet](#not-verified-yet).*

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
├── README.md                      this file
├── docs/                          static site (GitHub Pages ready)
│   ├── index.html                 landing page + live previews
│   ├── style.css / app.js         no framework, no build step
│   ├── demo.html                  mockup page used for the GIF and screens
│   └── assets/
│       ├── logo-wordmark.png      brand wordmark
│       ├── app-icon.png           heart-leaf mark
│       ├── feature-graphic.jpg    wide banner
│       ├── onboarding-art.jpg     three illustrations
│       ├── splash.jpg             splash illustration
│       ├── empty-state.jpg        empty-state illustration
│       ├── monochrome-icon.png    mono mark
│       ├── banner.svg             animated header
│       ├── architecture.svg       animated architecture diagram
│       ├── voice-call.svg         call turns diagram
│       ├── food-lookup.svg        food lookup path diagram
│       ├── demo.gif               animated demo
│       ├── screen-*.png           screen previews
│       └── HealthCoach-debug.apk  download copy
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
    └── app/src/main/java/com/healthcoach/app/
        ├── core/                  NativeCore (JNI), Core, DTOs
        ├── ui/                    AppViewModel, screens, components, theme
        ├── voice/                 VoiceController (speech recognition + TTS)
        ├── reminders/             WorkManager worker
        └── data/                  Prefs (encrypted AI key, USDA key)
```

### Theme

| | Colour | Where it is used |
|---|---|---|
| **Sage green** | `#2E7D5B` | Primary buttons, rings, logo, the coach |
| **Warm orange** | `#F4893B` | Accent, the sun in the logo, thinking state |
| **Teal** | `#2BB0A6` | Your turn in a call, on-track status |
| **Cream** | `#FBF7F2` | Background of the app and this site |
| **Ink** | `#1E2A22` | Text |
| **Soft mint** | `#D7F0E3` | Saved cards, badges, success |

Status colours: green `ok`, teal `on_track`, gold `building`/`near`, red `low`/`over`, grey `nodata`.

---

## Privacy and data

- Your **profile, meals, factor history, targets and reminders** live in SQLite on the phone.
- The **AI key** is kept in Keystore-backed encrypted storage. Rust gets it at startup and keeps it in memory only.
- The **AI provider** sees what you type or say, plus a summary of your profile in the system prompt.
- **USDA** receives food search terms and your USDA key. **Web search** receives queries used to refine your targets.
- The **USDA key** is stored in plain preferences on the phone. It is a free data key, not a medical record. Keep it out of screenshots.
- The app sends health data nowhere else. There is no account and no backend of ours.
- The manifest sets `allowBackup="false"` and `usesCleartextTraffic="false"`.
- General guidance only. **Not medical advice.**

---

## <a id="not-verified-yet"></a>Not verified yet

Read this before you trust or ship the app.

1. **Device test** — the APK builds, but it has not been opened on a phone yet. Check onboarding, provider selection, chat, voice call, USDA key and reminders on a real device.
2. **Voice call on real phones** — the new turn logic compiles and the browser preview shows the intended flow, but real speech recognition and silence timing differ by device, and some phones need internet for speech. Test on your phone.
3. **USDA key check** — the core now tracks the key in use and tests it with one live request. The request shape follows the public USDA FoodData Central API; it has not been tried with a real personal key yet.
4. **Provider facts** (`providers.rs`) — free limits, fallback model names and prices came from web notes in Dec 2026. Check each provider's official page. Mistral and Cerebras free status was unclear.
5. **Cloudflare** — needs an account id. The app tries to find it from the token, or you paste `ACCOUNT_ID:TOKEN`.
6. **Indian foods** — `seed_foods_in.json` values are approximate, written from general knowledge, **not from IFCT 2017**. Replace with a real import. Other countries use USDA, then an AI estimate.
7. **Web search** (`websearch.rs`) — reads DuckDuckGo's HTML page. It is not an official API and may break or be blocked. Failures are ignored and the baseline targets still work.
8. **Targets** — adult-oriented approximations (WHO/FAO macros, sodium, potassium; NIH adult RDAs). Pregnancy, children and medical conditions are handled only by AI refinement. Needs review by a qualified professional before release.
9. **JNI names** — if you rename the Kotlin package or `NativeCore`, rename the `Java_...` functions in `jni_bridge.rs` and keep rules in `proguard-rules.pro`.
10. **Launcher and notification icons** — still system placeholders. The new logo and illustrations are used on the site and in this README, not yet inside the Android resources.
11. **Screens, GIF and site previews** — made from the app's theme in HTML, not from a phone. The call, dashboard and USDA card previews on the site are scripted demos.

## Not built yet

- Photo input
- Offline queue for chat
- Data export
- Tests for the Kotlin side
- Real launcher icon set inside the APK
- Full translation of UI text (only AI replies follow the chosen language)
- Release signing config (the release build has R8 shrinking on, untested)

---

## Credits and licence

Built by **[Karthi-1008](https://github.com/Karthi-1008)**. MIT licensed — see [LICENSE](LICENSE). Logo, illustrations and feature graphic were provided by the project owner.

<div align="center">

**If Health Coach is useful to you, star the repo and share what you logged.**

[⬆ Back to top](#top) · [🐞 Open an issue](https://github.com/Karthi-1008/Health_Coach/issues) · [⬇ Download APK](docs/assets/HealthCoach-debug.apk?raw=true)

</div>
