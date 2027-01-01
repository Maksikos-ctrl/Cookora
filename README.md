<div align="center">

# Cookora

**From Inspiration to Your Plate**

An AI cooking companion for Android. Pick a dish, shop for it, cook it step by step and keep it in your culinary diary.

[![CI](https://github.com/Maksikos-ctrl/Cookora/actions/workflows/ci.yml/badge.svg)](https://github.com/Maksikos-ctrl/Cookora/actions/workflows/ci.yml)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-2D6A4F)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF)
![FastAPI](https://img.shields.io/badge/Backend-FastAPI-009688)

<img src="docs/screens.jpg" alt="Cookora screens: home, recipe, cooking step, finish, profile, shopping list, stores and dark theme" width="820">

</div>

## Contents

- [Features](#features)
- [Quick start](#quick-start): [VS Code](#vs-code), [Android Studio](#android-studio)
- [Demo Mode](#demo-mode)
- [Connect real services](#connect-real-services)
- [Project structure](#project-structure)
- [Tests](#tests)
- [Release build](#release-build)
- [Limitations](#limitations)

## Features

- **100 recipes** with photos, from weekday dinners to a holiday table, with nutrition, and portions and cost that recalculate together
- **Step-by-step cooking** with timers, spoken instructions and voice commands
- **AI chef** for chat, new recipes, recognising ingredients in a photo and feedback on your dish
- **Smart fridge** with expiry dates and barcode scanning
- **Shopping list** with estimated prices, nearby stores and routes
- **Weekly menu** that respects your budget, diet and allergens
- **Culinary journey**: diary, levels, quests and achievements
- **12 languages**, light and dark themes, works offline except for AI, maps and barcode lookup

## Quick start

No API keys are needed for the first run. Without them the app starts in [Demo Mode](#demo-mode).

```bash
git clone https://github.com/Maksikos-ctrl/Cookora.git
cd Cookora
```

**Prepare your phone** (Android 8.0 or newer): enable Developer options, turn on USB debugging, connect the cable and accept the prompt on the phone.

### VS Code

VS Code edits and runs the project, but it has no Compose preview or Android debugger. Use Android Studio for those.

**1. Install the tools**

| Tool | Notes |
| --- | --- |
| [JDK 21](https://adoptium.net/temurin/releases/?version=21) | Set `JAVA_HOME` to its folder |
| Android SDK | Already installed if you have Android Studio. Otherwise get the [command-line tools](https://developer.android.com/studio#command-line-tools-only) |
| [Docker Desktop](https://www.docker.com/products/docker-desktop/) | Only for the backend |

**2. Tell Gradle where the SDK is.** Create `local.properties` in the project root with one line for your system:

```properties
# Windows
sdk.dir=C\:\\Users\\YOUR_NAME\\AppData\\Local\\Android\\Sdk
# macOS
sdk.dir=/Users/YOUR_NAME/Library/Android/sdk
# Linux
sdk.dir=/home/YOUR_NAME/Android/Sdk
```

**3. Add `adb` to your `PATH`.** It is in the `platform-tools` folder of the SDK. Restart VS Code, then check that your phone is listed as `device`:

```bash
adb devices
```

**4. Run the app.** Open the project folder in VS Code, accept the recommended extensions and press <kbd>Ctrl</kbd>+<kbd>Shift</kbd>+<kbd>B</kbd> (<kbd>Cmd</kbd>+<kbd>Shift</kbd>+<kbd>B</kbd> on macOS). This builds the app, installs it and opens it on the phone. The first build downloads dependencies and takes several minutes.

Other tasks are under **Terminal > Run Task**:

| Task | What it does |
| --- | --- |
| Run app on device | Build, install and open the app |
| Build APK | Create `app/build/outputs/apk/debug/app-debug.apk` |
| Test app | Run the Android tests |
| Start backend | Start the API and PostgreSQL in Docker, after [creating `.env`](#1-backend) |
| Show app logs | Stream logs from the running app |

The same from a terminal (on Windows use `.\gradlew.bat`):

```bash
./gradlew installDebug
adb shell am start -n com.cookora.debug/com.cookora.MainActivity
```

<details>
<summary><b>Troubleshooting</b></summary>

| Problem | Fix |
| --- | --- |
| `SDK location not found` | Check `sdk.dir` in `local.properties` |
| `JAVA_HOME is not set` | Install JDK 21, set `JAVA_HOME`, restart VS Code |
| `No connected devices` | Reconnect the cable and run `adb devices` |
| Phone is `unauthorized` | Unlock it and accept the USB debugging prompt |
| `Permission denied` for `gradlew` | Run `chmod +x gradlew` |

</details>

### Android Studio

1. Open the project folder in Android Studio Narwhal 3 or newer and wait for the Gradle sync.
2. Choose your phone in the device list.
3. Press **Run**.

## Demo Mode

Whatever has no key is replaced with sample data, and the app says so on screen.

| Missing key | What you get instead |
| --- | --- |
| `COOKORA_API_URL` | The chef answers from a built-in guide, the generator picks from the collection, photo analysis shows a sample result and stores are fictional |
| `MAPS_API_KEY` | A drawn map with the stores placed correctly relative to you |
| `FIREBASE_*` | Guest mode only, data stays on the phone |

Recipes, portions, budget, fridge, shopping list, timers, voice, diary, levels and the weekly menu work fully without keys. Barcode lookup uses the open Open Food Facts database and needs internet.

## Connect real services

### 1. Backend

```bash
cd backend
cp .env.example .env
docker compose up --build
```

Fill in `.env` before the last command. API docs open at <http://localhost:8000/docs>.

| Variable | Where to get it |
| --- | --- |
| `GEMINI_API_KEY` | [Google AI Studio](https://aistudio.google.com/apikey) |
| `GOOGLE_MAPS_API_KEY` | Google Cloud, with Places API (New) and Routes API enabled |
| `FIREBASE_PROJECT_ID` | Firebase project settings |
| `DEV_TOKEN` | Any long random string, for personal use without Firebase |

The default model is `gemini-3.8-flash`. Set `GEMINI_MODEL` to use another one.

The free tier is enough for development, but Google may use its requests to improve its products. Before you offer the app to users in the EEA, Switzerland or the UK, enable billing for the key's project: the [Gemini API terms](https://ai.google.dev/gemini-api/terms) allow only paid services there.

#### Run it in the cloud

On a server in [Azure for Students](https://azure.microsoft.com/en-us/free/students) the phone reaches the backend from any network, and you pay no money. The server and its disk use the free offer for the first 12 months. The public address costs about $3.65 a month from the student credit of $100 a year. After those 12 months the server itself may also use the credit. Other servers in the same subscription share the free hours and the credit.

1. Open [Azure Cloud Shell](https://shell.azure.com/bash), sign in and choose **Bash**. If it asks about storage, choose **No storage account required**.
2. Run the script. It creates a server in the first region that your subscription allows, then asks for the Gemini key.

   ```bash
   git clone https://github.com/Maksikos-ctrl/Cookora.git
   bash Cookora/backend/deploy/azure.sh
   ```

3. Copy the two lines it prints into `local.properties` and rebuild the app.

Everything it creates is in the resource group `cookora`, and it changes nothing else. HTTPS works without a domain: the address is the server's IP under [sslip.io](https://sslip.io).

| Task | How |
| --- | --- |
| Update the code | Do steps 1 and 2 again. If the folder `Cookora` is still there, run `git -C Cookora pull` instead of `git clone`. Data and keys stay |
| Open the server | After the script has run in the same Cloud Shell: `ssh -i ~/.ssh/cookora cookora@IP` |
| Change a key or the model | On the server: `cd cookora`, `nano .env`, `sudo docker compose up -d` |
| See the logs | On the server: `cd cookora && sudo docker compose logs -f api` |
| Check the credit | In the [Azure portal](https://portal.azure.com), search for **Education** and open **Overview** |
| Delete everything | In Cloud Shell: `az group delete -n cookora`. This also deletes the synced data |

When the credit runs out, Azure disables the subscription and the server stops. No card is charged unless you switch to pay-as-you-go yourself.

Everyone with the `DEV_TOKEN` shares one account on the server. That suits your own phone. Before you give the app to others, connect Firebase and empty `DEV_TOKEN`.

### 2. App

Add these to `local.properties`, then rebuild. The file is ignored by git.

```properties
COOKORA_API_URL=http://192.168.1.10:8000
COOKORA_DEV_TOKEN=same value as DEV_TOKEN on the backend
MAPS_API_KEY=
FIREBASE_API_KEY=
FIREBASE_APP_ID=
FIREBASE_PROJECT_ID=
```

- **Address:** for a backend [in the cloud](#run-it-in-the-cloud), use the address the script printed. For one on your computer, use its local IP for a phone on the same Wi-Fi, or `http://10.0.2.2:8000` for an emulator. Plain HTTP is allowed only in debug builds.
- **Maps:** the key needs Maps SDK for Android. Restrict it to the package name (`com.cookora`, or `com.cookora.debug` for debug) and your signing fingerprint.
- **Firebase:** enable email and anonymous sign-in. `google-services.json` is not needed.

## Project structure

```
app/       Compose screens, Hilt, notifications, camera, voice, 3D
data/      Room, DataStore, Retrofit, Firebase Auth, sync, demo chef, recipe catalogue
domain/    Pure Kotlin: models, budget, pantry, meal planner, levels, voice commands
backend/   FastAPI and PostgreSQL: AI chef, vision, stores, sync
tools/     Generator of the 3D dishes and the mascot
```

- **Offline first.** Screens always read from the local database, and the network only adds to it.
- **Sync** starts after sign-in. Records merge by modification time, and a conflicting write is merged again.
- **Secrets.** The AI and Places keys live only on the backend. Each user has a daily AI limit (`AI_DAILY_LIMIT`).

<details>
<summary><b>API endpoints</b></summary>

| Method | Path | Purpose |
| --- | --- | --- |
| POST | `/v1/chef/chat` | Chef's reply as a stream (SSE) |
| POST | `/v1/chef/recipe` | New recipe |
| POST | `/v1/vision/ingredients` | Ingredients in a photo |
| POST | `/v1/vision/dish` | Feedback on a dish |
| POST | `/v1/stores/nearby` | Nearby stores |
| POST | `/v1/stores/route` | Route to a store |
| GET, PUT | `/v1/sync` | Kitchen sync |
| GET | `/v1/account/export` | Export your data |
| DELETE | `/v1/account` | Delete the account |

</details>

## Tests

```bash
# App: logic, data and screen scenarios
./gradlew test

# The same scenarios with screenshots in app/build/screens
./gradlew :app:testDebugUnitTest -Proborazzi.test.record=true

# Backend: needs a running PostgreSQL
cd backend
pip install -r requirements-dev.txt
python -m pytest
```

The backend tests expect the database `cookora_test` on port 5432. To start one:

```bash
docker run --rm -d -p 5432:5432 -e POSTGRES_USER=cookora -e POSTGRES_PASSWORD=cookora -e POSTGRES_DB=cookora_test postgres:16-alpine
```

## Release build

Create a signing key and add it to `local.properties`:

```bash
keytool -genkeypair -v -keystore cookora.jks -alias cookora -keyalg RSA -keysize 4096 -validity 10000
```

```properties
RELEASE_STORE_FILE=cookora.jks
RELEASE_STORE_PASSWORD=
RELEASE_KEY_ALIAS=cookora
RELEASE_KEY_PASSWORD=
```

```bash
./gradlew bundleRelease    # AAB for Google Play: app/build/outputs/bundle/release
./gradlew assembleRelease  # APK: app/build/outputs/apk/release
```

A release needs an HTTPS backend and Firebase, because the developer token is never included in release builds.

## Limitations

- **Prices are regional estimates**, not store data, because Google Places does not provide product prices. A store's basket is estimated from its price level and hidden when that is unknown. Exchange rates are approximate too.
- **Meat safety is never judged from a photo.** The app recommends a thermometer.
- **Allergen settings** hide dishes from recommendations and the menu. Always check the label of packaged food.
- **Photos stay on the phone** and are not synced. They leave it only when you send one for analysis or share it.
- **Dish photos** show the same dish cooked by someone else, so details can differ from the recipe. Bryndzové halušky, herring under a fur coat, kholodets and vinegret have only a 3D render. They and 11 of the older dishes can also be viewed in 3D.
- **Before publishing**, have native speakers review the translations and add your own privacy policy.

## Fonts and photos

Manrope and Source Serif are distributed under the OFL. Dish photos come from Unsplash under the [Unsplash License](https://unsplash.com/license). The license texts and the list of photographers are in [`licenses`](licenses).
