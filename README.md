# Realme C35 Volume Fix

A lightweight, **no-root Android app** designed to fix the steep low-volume curve on the **Realme C35 (RMX3511)**, where apps without built-in loudness normalization sound very quiet until media volume reaches ~85–90%.

## How it works

The Realme C35 drops speaker output steeply below max volume (roughly ~6 dB per step near the top), while apps like YouTube and TikTok sound normal because they compress/normalize their audio internally.

**Realme Volume Fix (v1.1)** runs a foreground service that attaches Android's built-in **`DynamicsProcessing` (InputGain + Limiter)** to global audio session `0` (with automatic fallback to **`LoudnessEnhancer(0)`**), so **all apps** — including **TikTok, YouTube, browsers, games, and music players** — consistently receive the boost:

- **Global DSP + Limiter Engine (v1.1)**: Applies clean input gain across all apps on global session `0` with a `-1.0 dB` limiter to reduce harsh clipping.
- **Auto Re-engage**: Listens to `AudioManager.AudioPlaybackCallback` and `ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION` so the boost re-applies whenever TikTok, YouTube, or any other player starts/resumes audio after standby.
- **Boost Strength (`0–20 dB`)**: Adjustable gain slider (default `14 dB`, recommended `12–16 dB`).
- **Adaptive Curve (Optional)**: Off by default so all apps get boosted at every volume level; turn it on to smoothly taper boost from `65%` to `95%` volume.
- **Start on Boot**: Optionally restarts automatically after reboot via `BootReceiver`.
- **No external dependencies**: Built purely with Android framework APIs using `aapt2`, `javac`, `d8`, `zipalign`, and `apksigner`.

## Requirements

- Windows PowerShell
- JDK 11+ (tested with JDK 17)
- Android SDK with `build-tools` (e.g. `34.0.0`) and `platforms/android-34`

## Build

From this folder in PowerShell:

```powershell
.\build.ps1
```

This compiles, dexes, aligns, signs (using an auto-generated local debug keystore under `build/debug.keystore`), and verifies:

```text
build\RealmeC35VolumeFix.apk
```

To sign with your own keystore:

```powershell
$env:KEYSTORE_PASS = "your-password"
$env:KEY_ALIAS = "your-alias"
.\build.ps1 -KeystorePath ".\keystore.jks"
```

## Install via ADB

```powershell
adb install -r build\RealmeC35VolumeFix.apk
```

On the phone:
1. Open **Realme Volume Fix**.
2. Tap **Start Volume Boost** (grant notification permission on Android 13+).
3. Tap **Disable Battery Optimization** so Realme UI does not stop the background service.
4. Adjust **Max Boost** (`12–16 dB` is a good starting point) and toggle **Adaptive curve** as preferred.

## Notes

- Keystores (`*.jks`, `*.keystore`) and build outputs (`build/`, `*.apk`) are intentionally excluded via `.gitignore`.
- Target SDK: `33`, Min SDK: `28` (Android 9+).
- Package name: `com.realmefix.volumefix`
