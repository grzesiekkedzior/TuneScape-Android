# TuneScape for Android

TuneScape is a free, open-source internet radio player for **Android 7.0 and later**. Find a station in the community Radio Browser directory and keep listening with the screen off. The app has no ads, tracking, mandatory registration or required Google Play Services.

**1.0.0 (1) · First production Android release · Publication on hold**

[Release notes and verification](docs/releases/1.0.0.md) · [Privacy](PRIVACY.md) · [Report an issue](https://github.com/grzesiekkedzior/TuneScape-Android/issues)

## Listen and discover

* Browse popular stations, countries, genres and tags or search by station name.
* Save Favorites locally and revisit the last 50 distinct stations in Recently Played.
* Control background playback from Android, view available live titles and set a sleep timer.
* Choose a theme, turn off station artwork, clear cached images and read license notices offline.

**Before you listen:** Some stations use unencrypted HTTP streams. Other people on the network could read or change requests, audio and live titles. Version 1.0.0 has no protocol indicator before selection. Confirm HTTPS with the broadcaster if you need an encrypted connection. Browsing and loading logos can contact external servers even before you play a station.

## Screenshots

<p align="center">
  <a href="docs/audits/stage-1o.3b/phone-portrait-02-playing.png"><img src="docs/audits/stage-1o.3b/phone-portrait-02-playing.png" width="220" alt="Popular stations in dark mode with Studio One playing in the mini player"></a>
  &nbsp;&nbsp;
  <a href="docs/audits/stage-1o.3b/phone-portrait-03-full-player.png"><img src="docs/audits/stage-1o.3b/phone-portrait-03-full-player.png" width="220" alt="Studio One in dark mode with station artwork, stream details and playback controls"></a>
  <br>
  <em>Discover popular stations (left) and Now Playing (right) in dark mode</em>
</p>

<p align="center">
  <a href="docs/audits/stage-1o.3b/phone-landscape-02-playing.png"><img src="docs/audits/stage-1o.3b/phone-landscape-02-playing.png" width="620" alt="Landscape phone in light mode with popular stations on the left and Studio One playback controls on the right"></a>
  <br>
  <em>Light mode in landscape — browse stations alongside Now Playing</em>
</p>

<p align="center">
  <a href="docs/audits/stage-1o.3b/normal-tablet-portrait-02-playing.png"><img src="docs/audits/stage-1o.3b/normal-tablet-portrait-02-playing.png" width="360" alt="Portrait tablet showing the popular station list beside the Studio One player with artwork and playback controls"></a>
  <br>
  <em>Tablet in portrait — station list and full player side by side</em>
</p>

These emulator screenshots use test stations from the [layout review](docs/stages/STAGE-1O.3B.md).

## Download and install

**Planned download destination · APK not yet public** — [TuneScape-1.0.0.apk on SourceForge](https://sourceforge.net/projects/tunescape/files/Android/1.0.0/TuneScape-1.0.0.apk/download). The Android release will share the existing TuneScape project with the desktop editions. Availability will depend on registration and regional eligibility. Google Play and F-Droid distribution are deferred.

1. Once published, download `TuneScape-1.0.0.apk` from SourceForge.
2. [Verify the APK checksum and signing certificate](docs/releases/1.0.0.md#install-or-update) before opening it.
3. If Android prompts you, allow installation from the browser or file manager you used. Confirm installation and turn that permission off afterwards.

### Updates

Go to **Settings → About → Updates** and choose **Check for updates** or enable automatic checks. Automatic checks are off by default and run at most once every 24 hours while the app is open. TuneScape checks GitHub release information and opens the GitHub release page when you choose Download. The planned release page will link to SourceForge. Verify each new APK and install it over the existing app to preserve local data.

## Compatibility

Phone and tablet layouts adapt to portrait and landscape. The standard regression suite ran on an API 37 phone emulator. Tablet sleep timer accessibility remains open. Earlier Android versions, physical devices and the signed build need further testing. Stream availability, direct audio, M3U/PLS playlists and a limited HLS subset depend on station configuration and device decoders.

**Android Auto** integration lets authorized media hosts browse Favorites, search and control playback. Actual projection depends on the host and installation source. Desktop Head Unit and vehicle validation remain pending. [Compatibility review](docs/audits/stage-1i2f/compatibility.md)

Favorites import and export are deferred.

## Build from source

TuneScape uses Kotlin, Jetpack Compose, Material 3 and Media3. The reviewed Windows environment uses Git, PowerShell 7, Temurin JDK 25, Android SDK Platform 37, Build Tools 36.0.0 and Platform Tools. Set `JAVA_HOME` and accept the SDK terms.

```powershell
git clone https://github.com/grzesiekkedzior/TuneScape-Android.git
cd TuneScape-Android
```

Configure `sdk.dir` in `local.properties` and follow the [verified toolchain and Android Studio sync procedure](docs/stages/STAGE-1O.2C.5B.md) to populate the Gradle cache over HTTPS. Use the checked-in wrapper.

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat testDebugUnitTest
.\gradlew.bat lintDebug
.\gradlew.bat connectedDebugAndroidTest
```

The last task requires an attached device or emulator. Find the debug APK under `app/build/outputs/apk/debug/`. Release builds from the checkout are unsigned. Independent Linux and F-Droid builds remain unverified.

## License and source availability

TuneScape is licensed under [GPL-3.0-only](LICENSE). The [GitHub repository](https://github.com/grzesiekkedzior/TuneScape-Android) hosts development source. The release plan requires free access to exact Corresponding Source beside every APK offer, including build scripts, preferred modification inputs and required companion sources. The final source archive and revision await verification.

Thanks to Radio Browser contributors and the AndroidX, Media3, Kotlin and OkHttp communities. Preserve [third-party notices](THIRD_PARTY_LICENSES.md), Apache-2.0 credits, MPL-2.0 Public Suffix List source and notices, and SIL OFL 1.1 font credits and terms. See the [distribution inventory](docs/audits/stage-1o.3c/licenses.md). Broadcasts and station marks belong to their respective rights holders.

## Contact and contributions

Use [GitHub Issues](https://github.com/grzesiekkedzior/TuneScape-Android/issues) for questions and reports. Include the app version, Android version and steps to reproduce the problem. Remove personal data and private stream URLs. Contributors can start with [AGENTS.md](AGENTS.md) and the [architecture and roadmap](docs/ARCHITECTURE.md).

[Related desktop project](https://github.com/grzesiekkedzior/TuneScape)
