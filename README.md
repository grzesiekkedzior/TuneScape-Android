<p align="center">
  <img src="app/src/main/res/drawable-nodpi/tunescape_launcher_color.png" width="104" alt="TuneScape logo">
</p>

<h1 align="center">TuneScape for Android</h1>

<p align="center">Find internet radio stations with Radio Browser and keep listening with the screen off.</p>

<p align="center"><a href="https://grzesiekkedzior.github.io/TuneScape-site/"><strong>Official Website</strong></a> · <a href="https://sourceforge.net/projects/tunescape/files/Android/"><strong>Download for Android</strong></a> · <a href="https://github.com/grzesiekkedzior/TuneScape"><strong>Desktop Edition</strong></a></p>

<p align="center">
  <kbd>Version 1.0.0 (1)</kbd> <kbd>Android 7.0+</kbd> <kbd>GPL-3.0-only</kbd> <kbd>Ad-free</kbd>
</p>

[Release notes and verification](docs/releases/1.0.0.md) · [Privacy](PRIVACY.md) · [Report an issue](https://github.com/grzesiekkedzior/TuneScape-Android/issues)

## Features

* Browse popular stations, countries, genres and tags or search by station name.
* Save Favorites locally and revisit the last 50 distinct stations in Recently Played.
* Control background playback from Android, view available live titles and set a sleep timer.
* Use light or dark mode on phones and tablets in portrait or landscape.
* Turn off station artwork, clear cached images and read license notices offline.

## Radio Station Directory

TuneScape uses the community-driven [Radio Browser](https://www.radio-browser.info/) directory to discover internet radio stations.

TuneScape does not host or broadcast radio streams. Radio content is provided by the respective broadcasters.

## Screenshots

<p align="center">
  <a href="docs/audits/stage-1o.3b/phone-portrait-02-playing.png"><img src="docs/audits/stage-1o.3b/phone-portrait-02-playing.png" width="42%" alt="Popular stations in dark mode with Studio One playing in the mini player"></a>
  <a href="docs/audits/stage-1o.3b/phone-portrait-03-full-player.png"><img src="docs/audits/stage-1o.3b/phone-portrait-03-full-player.png" width="42%" alt="Studio One in dark mode with station artwork, stream details and playback controls"></a>
  <br>
  <em>Discover and Now Playing · Dark mode</em>
</p>

These emulator screenshots use test stations from the [layout review](docs/stages/STAGE-1O.3B.md).

## Download and Installation

The [Android folder on SourceForge](https://sourceforge.net/projects/tunescape/files/Android/) is the official download location for TuneScape for Android. Availability may vary by region and developer registration status. Google Play and F-Droid distribution are deferred.

1. Open the folder for your chosen release and download its APK.
2. Calculate the APK's SHA-256 checksum in the download folder. For version 1.0.0, use `Get-FileHash .\TuneScape-1.0.0.apk -Algorithm SHA256` in PowerShell or `sha256sum TuneScape-1.0.0.apk` on Linux.
3. Compare the result with the SHA-256 value in the matching [GitHub release](https://github.com/grzesiekkedzior/TuneScape-Android/releases). Stop if the value is missing or differs. [Verify the signing certificate](docs/releases/1.0.0.md#install-or-update) before opening the APK.
4. Open the APK on your Android device. If Android prompts you, allow installation from the browser or file manager you used. Confirm installation and turn that permission off afterwards.

## Updates

Go to **Settings → About → Updates** and choose **Check for updates** or enable automatic checks. Automatic checks are off by default and run at most once every 24 hours while the app is open. TuneScape checks GitHub release information and opens the GitHub release page when you choose Download. Use the SourceForge link for the matching release. Verify each new APK and install it over the existing app to preserve local data.

## Compatibility

Phone and tablet layouts adapt to portrait and landscape. The standard regression suite ran on an API 37 phone emulator. Tablet sleep timer accessibility remains open. Earlier Android versions, physical devices and the signed build need further testing. Stream availability, direct audio, M3U/PLS playlists and a limited HLS subset depend on station configuration and device decoders.

**Android Auto** integration lets authorized media hosts browse Favorites, search and control playback. Actual projection depends on the host and installation source. Desktop Head Unit and vehicle validation remain pending. [Compatibility review](docs/audits/stage-1i2f/compatibility.md)

Favorites import and export are deferred.

## Privacy and security

**Before you listen:** Some stations use unencrypted HTTP streams. Other people on the network could read or change requests, audio and live titles. Version 1.0.0 has no protocol indicator before selection. Confirm HTTPS with the broadcaster if you need an encrypted connection. Browsing and loading logos can contact external servers even before you play a station.

TuneScape uses no tracking and requires no registration or Google Play Services. See the [privacy policy](PRIVACY.md) for details.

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

Use [GitHub Issues](https://github.com/grzesiekkedzior/TuneScape-Android/issues) for questions and reports. Include the app version, Android version and steps to reproduce the problem. Remove personal data and private stream URLs. Contributors can start with [AGENTS.md](AGENTS.md) and the [architecture and roadmap](docs/ARCHITECTURE.md).

## Related Projects

TuneScape for Android shares the TuneScape ecosystem with [TuneScape for Windows and Linux](https://github.com/grzesiekkedzior/TuneScape). The Android and desktop apps are developed independently.

## License and source availability

TuneScape is licensed under [GPL-3.0-only](LICENSE). The [GitHub repository](https://github.com/grzesiekkedzior/TuneScape-Android) hosts development source. The release plan requires free access to exact Corresponding Source beside every APK offer, including build scripts, preferred modification inputs and required companion sources. The final source archive and revision await verification.

Thanks to Radio Browser contributors and the AndroidX, Media3, Kotlin and OkHttp communities. Preserve [third-party notices](THIRD_PARTY_LICENSES.md), Apache-2.0 credits, MPL-2.0 Public Suffix List source and notices, and SIL OFL 1.1 font credits and terms. See the [distribution inventory](docs/audits/stage-1o.3c/licenses.md). Broadcasts and station marks belong to their respective rights holders.
