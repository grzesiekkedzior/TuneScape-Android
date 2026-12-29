# Stage 1I.4A.1 evidence

- [Stage report](../../stages/STAGE-1I.4A.1.md) and [validation inventory](validation.tsv)
- [Station identity, diagnostics and Desktop comparison](station-findings.md)
- [Public station table](public-sample.tsv) and [redacted HTTP observations](public-observations.json)
- [Codec and protocol matrix](compatibility.md) and [controlled test plan](test-plan.md)
- [Architecture proposal](architecture-proposal.md) and [HLS dependency audit](dependency-audit.md)
- [Android diagnostic source](FormatAuditProbe.kt) and [owner-safe trace](android-evidence.log)
- [Qt diagnostic source](desktop_probe.cpp) and [Qt output](desktop-evidence.log)

## Reproduce the baseline and Android probes

Load the existing project environment for Temurin 25.0.5.1+2, Gradle 9.9.3 and Android SDK 37. Use the existing isolated emulator, and verify the AVD name before any APK installation. `.\gradlew.bat` is the project wrapper. The audit used no build cache and no new dependencies.

```powershell
git rev-parse HEAD
git rev-parse '@{upstream}'
git status --short --branch
git ls-remote https://github.com/grzesiekkedzior/TuneScape-Android.git refs/heads/feature/architecture-foundation
git ls-remote https://github.com/grzesiekkedzior/TuneScape.git refs/heads/master
.\gradlew.bat --offline --no-build-cache assembleDebug testDebugUnitTest assembleDebugAndroidTest
.\gradlew.bat --offline --no-build-cache :app:testDebugUnitTest --rerun
```

Install the unchanged Debug app and baseline Android test APK only on the dedicated API 37 emulator. The existing suite was filtered to `playback.SecurePlaybackAndroidTest`, `playback.PlaybackSessionAndroidTest`, `data.remote.CatalogSocketPipelineTest`, `data.remote.CatalogSocketMainThreadTest` and `playback.CatalogPlaybackAndroidTest#explicitPlaySharesServiceStateAcrossCatalogMiniPlayerAndSystemControls` under `io.github.grzesiekkedzior.tunescape`. The command pattern is:

```powershell
$serial = 'emulator-5586'
$pkg = 'io.github.grzesiekkedzior.tunescape'
adb -s $serial emu avd name
adb -s $serial install -r app/build/outputs/apk/debug/app-debug.apk
adb -s $serial install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s $serial shell am instrument -w -r -e class "${pkg}.playback.SecurePlaybackAndroidTest,${pkg}.playback.PlaybackSessionAndroidTest,${pkg}.data.remote.CatalogSocketPipelineTest,${pkg}.data.remote.CatalogSocketMainThreadTest,${pkg}.playback.CatalogPlaybackAndroidTest#explicitPlaySharesServiceStateAcrossCatalogMiniPlayerAndSystemControls" "$pkg.test/$pkg.PlaybackTestRunner"
```

For `FormatAuditProbe`, copy `app/src` and the Gradle inputs to an isolated build directory. Copy the diagnostic file to the mirrored `app/src/androidTest/java/io/github/grzesiekkedzior/tunescape/playback/` and assemble both APKs there. The application sources remain identical. Install the diagnostic test APK on the dedicated emulator and use `am instrument` as above, with test filter `${pkg}.playback.FormatAuditProbe#sourceErrorsFromSyntheticPlaylistsAndExhaustedDns`, `#nativeMedia3ErrorCodesWithTheSameSourceAndExtractors` or `#platformDecoderInventory`. For public observations, invoke `#publicStationCandidateWithTheExistingEngine` once per exact catalog entry and pass `-e audit-label <safe-label> -e audit-url <public-catalog-url>`. For the separate comparative transport check use `#comparativeLookupAddressWithTheSameProtectedTransport` and add `-e audit-address <observed-public-IPv4>` only with a fresh, verified public answer for the matching host. The address is diagnostic input to the existing protected transport and is never saved as application data. Persist only the allowlisted `TuneScapeFormatAudit` messages and selected fixture `TuneScapePlaybackTest` lines. Historical physical-device actions were outside the audit.

## Public host measurement

Run the probe with Python 3 and a preinstalled local `ffprobe`. Windows curl supplied the public CA bundle from `https://curl.se/ca/cacert.pem` because the MSYS Python environment had no populated default root store. Set `SSL_CERT_FILE` to that independently TLS-verified bundle. The first Python attempt failed with certificate verification code 20, and verification remained enabled on the successful run. Playlist and audio data were sampled in memory. Persisted observations contain response classifications, selected headers and signatures. Raw stream bodies, credentials, query strings and token-like URL paths are excluded from the reports.

```powershell
$out = (Resolve-Path .gradle/stage-1i4a1).Path
curl.exe --noproxy '*' --max-time 15 --max-filesize 500000 --fail https://curl.se/ca/cacert.pem -o "$out/cacert.pem"
$env:SSL_CERT_FILE = "$out/cacert.pem"
python docs/audits/stage-1i4a1/stream_probe.py docs/audits/stage-1i4a1/sample-uuids.txt docs/audits/stage-1i4a1/public-observations.json
```

The catalog is queried only by GET. The stream sample is capped at 32 KiB per object. Only the exact owner HLS record follows a child playlist and one segment, also capped. Each request uses a validated numerical peer preceded by DNS checks, with manual redirects, original TLS names and a finite read window. No Radio Browser click report is submitted. The recorded sample is a snapshot from December 13, 2026 UTC. [Public CA bundle](https://curl.se/docs/caextract.html)

## Qt and candidate package

Copy `desktop_probe.cpp` to an isolated folder and generate a qmake project declaring `QT += core multimedia`, `CONFIG += console c++17`, `CONFIG -= app_bundle`, `SOURCES = desktop_probe.cpp`, and `TARGET = desktop_probe`. The reference run used `C:/Qt/6.12.0/mingw_64/bin/qmake.exe probe.pro CONFIG+=release` and `C:/Qt/Tools/mingw1510_64/bin/mingw32-make.exe -j2`. Add both kit `bin` paths, set `QT_MEDIA_BACKEND=ffmpeg` for the diagnostic process and run `release/desktop_probe.exe <safe-label> <public-catalog-url>` for the three exact records. Capture only `case=` lines. This uses the matching Qt Multimedia kit without starting the installed Desktop application or modifying the reference checkout.

Fetch the POM, Gradle module metadata, AAR and sources JAR from the [exact Google Maven module directory](https://dl.google.com/dl/android/maven2/androidx/media3/media3-exoplayer-hls/1.11.1/media3-exoplayer-hls-1.11.1.pom). Use `Get-FileHash -Algorithm SHA256`, inspect the ZIP entries and compare the candidate dependency edges with the Stage 1I.3 release graphs. For the unshrunk estimate, extract the candidate's `classes.jar`, run the approved SDK's `d8.bat --min-api 24 --lib <android-37.jar> --output <isolated-directory> <classes.jar>`, and compress `classes.dex` using Python `zlib.compress(data, 6)`. These are standalone artifact measurements. The candidate remains outside the application Gradle configuration.
