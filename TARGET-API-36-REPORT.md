# Target API 36 release report

Status: PASS on `release/target-api-36`, based directly on `f343dc460ee0de89a6dafcc5adf7817ca1ceb7b3`.

## Release metadata

- `compileSdk`: 36
- `targetSdk`: 36
- `versionCode`: 7
- `versionName`: 7.0
- Compose BOM: `2025.10.00`
- Other dependency versions: unchanged
- AdMob application/unit IDs: unchanged

## Phase results

| Phase | Result | Evidence |
|---|---|---|
| A — SDK/version/BOM | PASS | `compileSdk` and `targetSdk` 36; version 7/7.0; Compose BOM 2025.10.00; API 36 SDK installed locally. |
| B — edge-to-edge | PASS | All six Activities call `WindowCompat.setDecorFitsSystemWindows(window, false)`. The five full-screen XML roots retain `fitsSystemWindows=true`. `QuizScreen` and `StatsScreen` explicitly apply system-bar padding; embedded Compose content is hosted inside inset-aware XML roots. `ZnamTheme` controls status/navigation icon appearance without `statusBarColor`. |
| C — predictive back | PASS | Application manifest explicitly enables `android:enableOnBackInvokedCallback="true"`. Source scan found no `onBackPressed()` override/call or back-key interception requiring migration. |
| D — signing | PASS | Release signing reads the four existing `local.properties` variables and applies `signingConfigs.release` only when the declared keystore exists. Missing keystore no longer fails Gradle configuration. |
| E — verification | PASS | `clean assembleDebug lint test` and `bundleRelease` completed successfully. |
| F — reporting | PASS | This report and the task resolution JSON were written. |

## Verification

- Debug assembly: PASS
- Android lint: 0 errors, 0 warnings
- Unit tests: 82 passed, 0 failed
- Release bundle: PASS
- Bundle: `/home/alpharius/projects/GettingBiology/app/build/outputs/bundle/release/app-release.aab`
- Bundle size: 10,256,164 bytes (9.78 MiB)
- Signature check: `jarsigner -verify -verbose -certs` reports `jar is unsigned`
- Build warnings: pre-existing Kotlin deprecations remain for `overridePendingTransition` and the legacy `Locale(String)` constructor; no new API-36 warning remains. Android lint is clean.
- Robolectric: version 4.14.1 does not support API 36 as a JVM runtime, so `app/src/test/resources/robolectric.properties` pins JVM tests to its newest supported runtime, API 35. The application itself compiles and targets API 36. No dependency beyond the Compose BOM was bumped.

Logs:

- `/tmp/target-api36-full-gate.log`
- `/tmp/target-api36-bundle-release.log`
- `/tmp/target-api36-jarsigner.log`
- `/tmp/target-api36-full-gate.json`

## Commits

| Commit | Change |
|---|---|
| `5f6011a` | SDK 36, version 7/7.0, Compose BOM 2025.10.00; local replacement for an implicit Material Icons dependency exposed by the BOM. |
| `48f1313` | Edge-to-edge Activity, XML-host, Compose, and system-bar icon handling. |
| `c6ec9dc` | Predictive-back manifest opt-in. |
| `862b1c7` | Guarded release signing configuration. |
| `3066859` | API-36 verification compatibility for Robolectric plus intentional manifest lint suppression. |

## Signing and upload readiness

The requested `.aab` exists, but it is unsigned because the keystore declared by `RELEASE_STORE_FILE` is absent on Hydra. The bundle is therefore not yet upload-ready for Play Console. The operator must restore the release/upload keystore at the path declared in `local.properties`, then rerun:

    ./gradlew clean bundleRelease
    jarsigner -verify -verbose -certs app/build/outputs/bundle/release/app-release.aab

Do not commit the keystore or any signing passwords. No merge to `master` and no push were performed.
