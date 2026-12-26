# DialLearn — Telugu Phone-Number Learning App Lock (Android)

Lightweight, 100% offline Android app blocker built for a 4-year-old child to naturally memorize family phone numbers (and optional emergency numbers `100`, `108`, `101`) while using the phone.

## Key Features
- **Hard App Block + Zero Audio Leak:** Kicks locked apps out of foreground (`GLOBAL_ACTION_HOME`), pauses media, claims audio focus, and mutes `STREAM_MUSIC` to `0` while routing Telugu voice prompts over `STREAM_ALARM` so your child hears digits clearly while the blocked app stays completely silent.
- **Unconditional 2-Minute Auto-Lock:** Strict wall-clock timer (configurable 1–15 mins) — locks automatically regardless of touching, scrolling, or video playback.
- **Visible Chunked 10-Digit Keypad:** Digits are always visible (never dots), grouped in `5-5` (or `3-3-4`) with Telugu prompts and **English-only number voice readout** (Zero–Nine) as he types.
- **3 Progressive Learning Levels:**
  1. **Guided (Trace):** Ghost digits + glowing next keypad button.
  2. **Hint Mode:** Blank slots + `💡 హెల్ప్` voice/flash hint.
  3. **Memory Master:** Pure recall.
- **One-Tap Home Screen Widget (Anti-Kid):**
  - **Secret Corner 1-Tap (Default):** Subtle dark widget (`DL · ON`). Tapping the main body does **nothing**; tapping the hidden top-right corner dot (`·`) toggles ON/OFF in 1 tap with a gentle buzz.
  - **Fingerprint 1-Tap:** Single tap opens instant native Fingerprint/Face toggle.
  - **Stealth Full 1-Tap:** Single tap anywhere on the subtle badge.

## How to Build Your APK on GitHub (2 Minutes, No Android Studio)
1. Create a new (private or public) repository on GitHub.
2. Unzip `DialLearn-Android.zip` and upload all files/folders (including the hidden `.github` folder!) to the root of your repo.
   - *Tip:* If uploading via GitHub web UI, ensure `.github/workflows/build-apk.yml` is present (or push via `git push`).
3. Open the **Actions** tab in your GitHub repo → click **Build DialLearn APK**.
4. Wait ~90 seconds for the green checkmark → scroll to **Artifacts** → download **DialLearn-APK** (`DialLearn-v1.0.apk`) and install it on your Android phone.

## First-Time Phone Setup (Android 13/14/15+)
1. Open **DialLearn**, edit **నాన్న (Dad)** with your real 10-digit number, and tap **Select Apps** to pick YouTube / games.
2. **Restricted Settings (Android 13+ sideloaded APKs):** If Android grays out Accessibility Service, go to **Phone Settings → Apps → DialLearn → ⋮ (top-right menu) → Allow restricted settings**, then come back and toggle **DialLearn App Lock** ON.
3. Grant **Display Over Other Apps** and **Battery Unrestricted** from the in-app checklist.
4. Tap **Add Widget** to place the subtle `DL · ON` 1-tap toggle on your Home screen.
5. Tap **🔊 Test Telugu Voice** — if Telugu voice isn't installed yet, tap **TTS Pack** to download Google's free offline Telugu voice.
