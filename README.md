# test-onlyoffice

Euro-Office / ONLYOFFICE Documents for Android (native editors), changed to run on **Android 7.0 (API 24)**.

Based on Euro-Office (AGPLv3), which is a fork of ONLYOFFICE Documents for Android. Licence: AGPLv3, see `LICENSE`.

## What is in this repository

| Folder | What |
|---|---|
| `documents-app-android/` | App shell (file manager, accounts, settings). Our changes live here. |
| `editors-android/` | The editors' UI and JNI binding. |
| `editors-engine/` | C++ glue between the editors and the document engine. |
| `build/` | Docker build files (`docker buildx bake`). |
| `upstream.txt` | The big upstream repos (core, sdkjs, fonts, ...) with their pinned commit. They are downloaded when building, not stored here. |

## Changes for Android 7

- `minSdk` 26 -> 24 (`documents-app-android/app_manager/gradle/libs.versions.toml`).
- `java.time` works through core library desugaring.
- Notification channel only on Android 8+.
- Icon for Android 7 (`mipmap-anydpi`, adaptive icon stays for Android 8+).
- Engine build uses Android API 24 when built from source (`build/docker-bake.hcl`).

## Build the APK

GitHub -> **Actions** -> **Build Android APK (Android 7+)** -> **Run workflow**.

- `core_source = prebuilt` (default): downloads Euro-Office's ready-made engine libraries. Fast. These were built for Android 8+, so on Android 7 the app can fail to start if they use newer system functions. Try this first.
- `core_source = source`: compiles the engine (V8 etc.) for Android 7. Takes many hours and may not fit GitHub's 6 hour limit on the first run.

The APK is in the run's artifacts (`onlyoffice-android7-apk`).

## Adding features later

The source of the app and the editors is in this repository, so changes (UI, features) are made in `documents-app-android/`, `editors-android/` and `editors-engine/` and built with the same workflow.
