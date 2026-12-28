# Security Review — OLED Burn-In Cleaner v1.0.0

## Summary

- **Review date:** 2026-12-28
- **Scope:** App source in `app/src/main`, Gradle and manifest configuration, and the signed release APK (`versionCode` 1, `versionName` 1.0.0)
- **APK SHA-256:** `6388ad35ae7400ca2b33af885de66330d4f780e95731bfa37ebb23b58552f931`
- **Findings:** 0 Critical, 0 High, 0 Medium, 0 Low (high-confidence)
- **Risk level:** Low
- **Confidence:** High

**No high-confidence vulnerabilities identified.**

## Review method

I reviewed the full codebase and traced every input path, then checked the release artifacts:

1. Manual review of `AndroidManifest.xml`, `MainActivity.java`, `PatternView.java`, layouts, resources, and Gradle build files.
2. Static scans of source and the compiled DEX for networking, WebView, reflection, dynamic code loading, deserialization, file/process access, and tracker SDKs.
3. APK inspection with `aapt2`, `apksigner`, `zipalign`, and `unzip`.
4. Android Lint on the release variant.
5. Runtime checks on Android emulators.

## Attack surface and data flow

| Area | Result |
|---|---|
| Permissions | **None.** The manifest has no `<uses-permission>` elements, including no `INTERNET`, network state, storage, camera, microphone, location, or contacts. |
| Components | One activity (`MainActivity`), exported only because it is the launcher activity (`MAIN` / `LAUNCHER`). No services, broadcast receivers, content providers, or other exported components. |
| External input | The activity processes no intent extras, data URIs, deep links, files, or IPC messages. All user input comes from the app's own buttons and switches. |
| Persistent data | `SharedPreferences` in private mode (`MODE_PRIVATE`): pattern index, duration index, and a brightness boolean. Pattern and duration values are clamped to allowlists when loaded. No personal data, accounts, or secrets. |
| Rendering | `PatternView` draws only from compile-time color constants and screen size/time values. No WebView, JavaScript bridge, reflection, dynamic code loading, native code, or deserialization. |
| Network | No network APIs in source or DEX, no network libraries, no native libraries, no assets. `android:usesCleartextTraffic="false"` is set as defense in depth. |
| Backups | `android:allowBackup="false"`, `fullBackupContent` excludes all domains (API 23+), and `dataExtractionRules` excludes all cloud backup and device transfer domains (API 31+). |
| Logging / secrets | No logging of user data, no hardcoded credentials, and no signing material in the repository or APK. |

## Findings

None.

## Hardening that is in place

- Release build is minified and resource-shrunk with R8 and is not debuggable.
- APK is validly signed and zip-aligned.
- Zero third-party runtime dependencies; only the Android framework is packaged.
- Gradle 8.9 wrapper is pinned with `distributionSha256Sum`; Android Gradle Plugin is pinned to 8.7.3.
- Dependency repositories are restricted in `settings.gradle` to Google Maven and Maven Central.
- The manual release-asset upload workflow (`.github/workflows/attach-release-apk.yml`) uses a commit-pinned checkout action, `persist-credentials: false`, and job-scoped `contents: write`.
- `signing/`, keystores, `keystore.properties`, build output, and R8 mapping files are ignored by Git.
- Safety guardrails: a photosensitivity and supervision warning appears before each session; maximum session length is 45 minutes; color changes are slow (about 1 Hz per pixel or less, below the 3 Hz photosensitivity range); an End button and Back key stop a session; a confirmation dialog is required before full-screen patterns start.

## Verification evidence

| Check | Result |
|---|---|
| Android Lint (`lintRelease`) | `No issues found.` (0 errors, 0 warnings) |
| `aapt2 dump permissions` | No permission entries; only the package line. |
| `aapt2 dump xmltree AndroidManifest.xml` | One activity, one launcher intent filter, `exported=true`, no other components. `allowBackup=false`, `usesCleartextTraffic=false`. |
| Source scan for risky APIs | No networking, WebView, reflection, process execution, dynamic loading, or deserialization calls. Matches were XML namespace URLs only. |
| DEX string scan | No `okhttp`, `retrofit`, `volley`, `java/net`, `android/webkit`, sockets, Firebase, analytics, ads, or social SDK strings. |
| APK contents | No `lib/` native libraries, no `assets/`, no third-party runtime classes. |
| `apksigner verify --verbose --print-certs` | `Verifies`; v1 (JAR) `true`; v2 `true`; 1 signer. |
| Signing certificate | `CN=OLED Burn-In Cleaner, OU=Release, O=liamorsomething, C=US`; RSA 4096-bit; SHA-256 `8a:25:31:74:f8:8b:64:a8:e3:d1:a4:78:85:08:c6:ab:ec:09:75:60:9c:59:5a:e0:06:0a:77:b7:f0:b5:dc:7e` |
| `zipalign -c 4` | Passed (`ZIPALIGN_OK`). |
| Gradle wrapper | Verified with `./gradlew --version` using the pinned download checksum. |
| Runtime, final APK | Installed and used on Android 5.0.2 (API 21) emulator: launch, Color Sweep session, confirm dialog, End, return to home, and rotation. No crashes or ANRs in logcat. |
| Runtime, equivalent build on Android 6.0 | Previous build differing only in minimum SDK and theme qualifiers was tested on Android 6.0 (API 23) emulator: all three patterns, controls auto-hide and tap-to-show, End, 5-minute countdown to the completion dialog, rotation, and background pause/resume. No crashes or ANRs in logcat. |

## Operational notes (not vulnerabilities)

These items are recorded for the maintainer. None is an exploitable weakness in the app.

1. **Release signing key custody.** The release keystore and its password are stored outside Git in the ignored `signing/` folder with owner-only file permissions. Back them up securely and never upload them to GitHub or share them. If the key is lost, existing installs cannot be updated in place. If the key is leaked, an attacker could sign a malicious update; in that case, start a new package/key and tell users.
2. **Physical safety and claims.** This app is a screen-care tool, not a medical device. It cannot repair permanent OLED hardware damage, and the UI says so. Results and thermal behavior on a real Galaxy Note 4 were not measured. Users with photosensitive epilepsy should not use the app; warnings are shown on the home screen and in the pre-session dialog.
3. **Device-specific behavior.** Emulators do not reproduce OLED wear or real display brightness curves. The final APK was run on Android 5.0.2; the full 5-minute completion flow was exercised on an Android 6.0 build. A supervised check on a physical Galaxy Note 4 is recommended before relying on it for long sessions. Maximum brightness is applied through the app window only and is restored when the session ends or the app is destroyed.
4. **Build-time supply chain.** No third-party code ships in the APK. Build-time dependencies (Gradle wrapper and AGP) are version-pinned, and the wrapper archive is checksum-verified. If CI or more plugins are added later, add Gradle dependency verification metadata and least-privilege workflow tokens.
5. **Local settings storage.** Preferences are not encrypted because they hold only a pattern index, a duration index, and a brightness toggle. There is no sensitive data to protect. Screenshot protection (`FLAG_SECURE`) is not used because the app shows no private content and users may want to capture patterns.

## Needs verification

None. No unresolved security questions remain within the scope above.
