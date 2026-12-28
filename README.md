# TuneScape for Android

TuneScape is a free internet radio player built with Kotlin, Jetpack Compose, Material 3 and Media3. Version 1.0.0 (1) is under release review. Publication is on hold.

Browse Radio Browser by popularity, country or tag, search by name, save Favorites and revisit the last 50 distinct stations. Listen in the background with media controls, view available live titles and station logos, set a sleep timer and choose a theme. Direct streams, M3U/PLS and a limited HLS subset depend on station availability and device decoders. Settings includes artwork controls, offline licenses and optional GitHub release checks. Favorites import/export is deferred (1L).

[Phone playback](docs/audits/stage-1o.3b/phone-portrait-02-playing.png) · [Landscape timer](docs/audits/stage-1o.3b/phone-landscape-02-timer.png) · [Tablet layout](docs/audits/stage-1o.3b/tablet-font-portrait-02-playing.png) — emulator fixtures from the regression review.

## Compatibility and privacy

Android 7.0 (API 24) minimum, target and compile API 37. The latest regular suite ran on one API 37 phone emulator. Tablet-sized timer accessibility remains open. Earlier OS versions, real hardware, signed builds and Android Auto projection need [further validation](docs/stages/STAGE-1O.3B.md).

Catalog searches and playback contact independent servers. Some streams use unencrypted HTTP. Station images are enabled by default. Automatic update checks require opt-in. The app works without an account or mandatory Google Play Services. [Draft privacy policy](docs/audits/stage-1o.3c/privacy.md)

## Build on Windows

Install Git, PowerShell 7, Temurin JDK 25 as pinned by [settings](settings.gradle.kts), Android SDK platform 37, Build Tools 36.0.0 and platform tools. Set JAVA_HOME and point sdk.dir in local.properties to your SDK. Accept applicable SDK terms. Use the checked-in wrapper and allow HTTPS for initial resolution. Follow the [verified environment and cache setup](docs/stages/STAGE-1O.2C.5B.md) including the Studio sync inputs.

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat testDebugUnitTest
.\gradlew.bat lintDebug
.\gradlew.bat connectedDebugAndroidTest
```

The last task needs an attached device or emulator. Find the debug APK under `app/build/outputs/apk/debug/`. Release builds here are unsigned. Independent Linux and F-Droid builds remain unverified.

## Contributing

Read [AGENTS.md](AGENTS.md) and the [architecture and roadmap](docs/ARCHITECTURE.md). Open focused changes with relevant tests and license evidence. [Report an issue](https://github.com/grzesiekkedzior/TuneScape-Android/issues) with OS, app version and reproduction steps when available. Remove personal data and private stream URLs from public reports.

TuneScape is licensed under [GPL-3.0-only](LICENSE). See [third-party notices](THIRD_PARTY_LICENSES.md), [distribution obligations](docs/audits/stage-1o.3c/licenses.md) and the [release checklist](docs/stages/STAGE-1O.3C.md). Broadcasts and station marks belong to their respective rights holders.

[Related desktop project](https://github.com/grzesiekkedzior/TuneScape)
