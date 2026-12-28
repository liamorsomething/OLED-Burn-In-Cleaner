# OLED Burn-In Cleaner

An offline Android app that runs full-screen color patterns to help even out OLED wear and ease light image retention. It uses only the standard Android framework: no ads, no trackers, no analytics, and no third-party runtime libraries.

**Version 1.0.0** works on **Android 5.0 (API 21) and newer**, including Galaxy Note 4 phones on Android 5.x and 6.x. It is built for phones with OLED/AMOLED screens.

## Download

Get the signed APK from the [Releases](https://github.com/liamorsomething/OLED-Burn-In-Cleaner/releases) page:

- File: `OLED-Burn-In-Cleaner-1.0.0.apk`
- Size: about 132 KB
- SHA-256: `6388ad35ae7400ca2b33af885de66330d4f780e95731bfa37ebb23b58552f931`

## What it does, and what it cannot do

OLED burn-in is uneven wear of the pixels. Full-screen color cycling can help even out small differences between pixels and ease temporary image retention. **It cannot repair permanent hardware damage.** Results vary by screen and by how long the burn-in has been there.

Bright or changing colors can trigger seizures in some people. The app shows a warning before every session, keeps color changes slow (about 1 Hz per pixel or less, below the 3 Hz photosensitivity range), and offers a dimmer comfort mode. Keep the phone plugged in and supervised. Stop if you feel dizzy or unwell.

## Features

- **Three full-screen patterns**
  - **RGB Cycle** — red, green, blue, yellow, cyan, and magenta fields that change every 1.5 seconds.
  - **Color Sweep** — seven pure colors (red, green, blue, yellow, cyan, magenta, white) move across the screen in a continuous wave.
  - **Pixel Mosaic** — red, green, blue, and white tiles drift diagonally over the screen.
- **Session length** — 5, 10, 15, 30, or 45 minutes, with a countdown and automatic finish.
- **Brightness control** — full screen brightness by default, or a dimmer comfort level. The app restores your previous setting when the session ends.
- **Full-screen session** — hidden system bars, screen kept awake, controls that auto-hide. Tap the screen to show the controls; use **End** or Back to stop early.
- **Safe pause** — the timer and pattern pause when the app goes to the background and resume when you return.
- **Rotation friendly** — portrait and landscape both work without restarting the session.
- **Local settings only** — pattern, duration, and brightness choices are saved on the device.

## Install

1. Download `OLED-Burn-In-Cleaner-1.0.0.apk` from Releases.
2. On the phone, allow installing apps from your browser or file manager when Android asks.
3. Open the APK and install it. Android 5.0 or newer is required.

The APK is signed with APK Signature Scheme v1 and v2, so it installs on Android 5.0 and newer.

## Build from source

Requirements: JDK 17, Android SDK Platform 35, and Android SDK Build-Tools 35.0.0. Point `ANDROID_HOME` at your SDK.

```bash
./gradlew assembleRelease
./gradlew lintRelease
```

The output APK is `app/build/outputs/apk/release/app-release.apk`.

### Release signing

Release builds are signed when `signing/keystore.properties` exists:

```properties
storeFile=signing/oled-release.jks
storePassword=your-store-password
keyAlias=oled-release
keyPassword=your-key-password
```

The `signing/` folder, keystores, and `keystore.properties` are ignored by Git. Never commit them. Without this file, Gradle creates an unsigned release APK. Keep the keystore safe: Android only accepts updates signed with the same key.

The prebuilt signed APK is kept at `release/OLED-Burn-In-Cleaner-1.0.0.apk` and attached to the matching GitHub release by the manual **Attach release APK** workflow (`.github/workflows/attach-release-apk.yml`).

## Security and privacy

- The manifest requests **no permissions**, including no `INTERNET` permission. The app cannot access the network.
- No ads, trackers, analytics, WebViews, native code, or third-party runtime libraries.
- One launcher activity; no services, receivers, providers, deep links, or intent data handling.
- Backups and device-to-device transfer are disabled. Cleartext network traffic is disabled as extra protection.
- Release build is minified with R8 and is not debuggable.

See [SECURITY-REVIEW.md](SECURITY-REVIEW.md) for the full review.

## Project layout

```text
app/src/main/java/com/liamorsomething/oledcleaner/
  MainActivity.java   UI, timer, brightness/full-screen handling, dialogs, preferences
  PatternView.java    Full-screen pattern renderer
app/src/main/res/     Layouts, colors, strings, icons, drawables
app/build.gradle      App module, release signing, R8, lint settings
gradle/               Gradle 8.9 wrapper with SHA-256 checksum
release/              Prebuilt signed APK attached to the GitHub release
.github/workflows/    Manual workflow that uploads the release APK
signing/              Local release keystore and properties (ignored by Git)
```
