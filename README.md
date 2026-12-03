# SonicSpace 3D Audio — Android project

Native Kotlin Android app targeting Android 16 (API 36), with wired and Bluetooth output detection, a foreground audio-engine service, profile presets, and best-effort Android output-mix Equalizer/BassBoost/Virtualizer effects.

## Open and build

1. Install the latest Android Studio and Android SDK Platform 36 / Build Tools 36.
2. Open this `SonicSpace3D` folder in Android Studio.
3. Allow Gradle sync to download Gradle 8.13 and Android Gradle Plugin 8.13.2.
4. Connect your Android 16 phone with USB debugging enabled.
5. Select **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
6. Android Studio writes the debug APK to `app/build/outputs/apk/debug/app-debug.apk`.

You can also run `./gradlew assembleDebug` from a terminal after Gradle is installed and the Android SDK is configured.

## What is implemented

- Wired headset, wired headphone, USB headset, Bluetooth A2DP/SCO and BLE headset output detection.
- User-started foreground service with a persistent notification.
- Best-effort output-mix effects using Android audio session `0`.
- Music, Cinema and Gaming EQ presets.
- Bass Boost and Virtualizer strength controls.
- UI status reports whether an output is connected and whether effects could be instantiated.

## Important device limitation

Android does not guarantee that third-party applications can attach effects to the global output mix. Session `0` is a best-effort output-mix request; many OEM audio policies may reject it, and some devices may expose the effect APIs without applying processing to all other apps. Therefore, this project does not claim universal system-wide processing. The app reports **EFFECTS NOT SUPPORTED** if the phone refuses to create the effects. Device-specific testing is required.

The foreground service uses Android's `specialUse` foreground-service type because it maintains user-enabled audio effects rather than playing media itself. Distribution through Google Play would require the relevant foreground-service declaration/review and policy compliance.

## Package

- Application ID: `com.sonicspace.audio`
- Version: `1.0.0`
- Minimum Android: 8.0 (API 26)
- Target / compile SDK: 36
