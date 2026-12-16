# Stage 1I.4A.2 evidence

- [Stage report](../../stages/STAGE-1I.4A.2.md)
- [Compatibility matrix and fixture provenance](compatibility.md)
- [DNS investigation and public station results](station-findings.md)
- [Build, regression and resource results](validation.md) and [full Android case inventory](android-results.tsv)
- [Changed-file inventory and rollback](rollback.md)

## Reproduce the verification

Run the Gradle wrapper with Temurin 25.0.5.1+2 and SDK 37. Use the existing approved Gradle cache for offline verification. Run the same tasks with `--offline` to verify the cached build. Use the dedicated x86_64 AVD for instrumented cases and check its AVD name before any installation. The Android test APK contains the synthetic fixtures. The two production archives do not include test assets.

```powershell
git status --short --branch
git rev-parse HEAD
git rev-parse '@{upstream}'
git diff --name-status d0e6683969d07da516a794e7104f9321ef7a0175 HEAD
.\gradlew.bat --no-build-cache clean
.\gradlew.bat --no-build-cache assembleDebug
.\gradlew.bat --no-build-cache testDebugUnitTest
.\gradlew.bat --no-build-cache lintDebug
.\gradlew.bat --no-build-cache assembleRelease
.\gradlew.bat --no-build-cache bundleRelease
.\gradlew.bat --no-build-cache assembleDebugAndroidTest
.\gradlew.bat --no-build-cache connectedDebugAndroidTest
```

Individual fixture and opt-in modes use the existing runner. The first run used the isolated `TuneScape_Stage1F4` AVD at serial `emulator-5586`. The resumed run used `TuneScape_Stage1I4A2` at `emulator-5578`. Check the JUnit report because shell process exit can succeed with a JUnit failure. The public probe records the observed player result.

```powershell
$serial = 'emulator-5578'
$pkg = 'io.github.grzesiekkedzior.tunescape'
adb -s $serial emu avd name
adb -s $serial install -r app/build/outputs/apk/debug/app-debug.apk
adb -s $serial install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s $serial shell am instrument -w -r -e class "${pkg}.playback.ProgressiveFormatsAndroidTest" "$pkg.test/$pkg.PlaybackTestRunner"
adb -s $serial shell am instrument -w -r -e playbackLifecycleProbe ColdInitialization "$pkg.test/$pkg.PlaybackTestRunner"
adb -s $serial shell am instrument -w -r -e playbackLifecycleProbe SyntheticAac "$pkg.test/$pkg.PlaybackTestRunner"
adb -s $serial shell am instrument -w -r -e playbackLifecycleProbe ProgressiveStress "$pkg.test/$pkg.PlaybackTestRunner"
adb -s $serial logcat -d -s 'TuneScapeProgressive:I' 'TuneScapePlaybackProbe:I' 'TuneScapeColdInit:I' '*:S'
```

For a single public record use the exact catalog address from the prior stage and an alphanumeric case label. Do not copy signed redirects, public media bytes, peer addresses, raw DNS errors or generic Android logs into the evidence. The opt-in `progressiveAddress` argument is for the isolated comparison only and accepts a freshly observed public numerical result for the given original host. Omitting it uses normal Android DNS.

```powershell
$url = 'https://libertaddigital-radio-live1.flumotion.com/libertaddigital/ld-live1-med.aac'
adb -s $serial shell am instrument -w -r -e playbackLifecycleProbe ProgressivePublic -e progressiveLabel esradio-aac-final -e progressiveUrl "'$url'" "$pkg.test/$pkg.PlaybackTestRunner"
```
