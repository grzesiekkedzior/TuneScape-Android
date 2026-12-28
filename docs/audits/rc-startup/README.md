# TuneScape 1.0.0 (1) startup decision

Recommended source 034f26c9e538932a0f190547fcd249a87c3ac7ff (GPL-3.0-only).
The isolated .gradle/rc-startup/project main sources, tracked Gradle scripts,
gradle directory, lockfiles, gradle.properties and app ProGuard rules matched
the clean tracked checkout byte for byte. Existing checks.log records successful
Release and Debug assembly, Debug unit tests and Debug and Release lint.
This review reused that build. All 229 unsigned entries matched the test APK
by name and uncompressed SHA-256. The mapping matched the saved RC copy.

Local build/rc-034f26c/ contains the following pair. Preserve both before clean.

    EEAE642BED5C7407AB2F0A453471D69E36FA093C95930ADBE6508F8E999176C1  app-release-unsigned.apk
    0978F578E86F6D08B3F4DEDCFB70D0D8C034ECDD0464780E600DC78740096934  mapping.txt

apksigner verify failed as expected for unsigned input (missing META-INF/MANIFEST.MF).
Test-only .gradle/rc-startup/rc.apk SHA-256
455D63A6085BBC1345D43BB1814C987937F2B6C94E88C78B2625475EE632FB25.

**REJECTED** crashing app/release/app-release.apk SHA-256
32D301B435087B7EF4016E3B9193EE074EE541A5BD2C795522E339B738DC8088.
Exclude from distribution.

## Regression gate

From the repository root with JDK 17+ after each unsigned Release build run

    java tools/release/CheckDex.java app/build/outputs/apk/release/app-release-unsigned.apk

Substitute the actual candidate path. Require exit zero and errors=0.
Archive output with APK digest and repeat on the final signed file.
The check covers direct superclass pairs defined inside the APK.
Rechecked locally on the staged candidate (2588 edges, zero errors)
and rejected control (2467 edges, one error, Lra2; extends inaccessible Lkotlin/text/n;).

## Device evidence

Owner reported success on a physical Android phone with the corrected
test-signed Release. API, ABI and digest were unspecified.
[Prior emulator log](api37.txt) records API 37 x86_64, four launches
after force-stop, airplane mode on/off/off/on, Discover visible and
stable PID per run. No fresh device run. Only API 37 image and AVD
available. API 24, broader device/ABI coverage and upgrade QA remain open.

## Signing hold

Await owner acceptance. Carry forward the [1P.2A hold](../../stages/STAGE-1P.2A.md)
for this replacement, including signing isolation, encrypted backups and
recovery, independent SC-06 reproduction, SC-07 provenance and package rights,
advisory refresh, registration and channel eligibility, privacy, rights,
SC-08 source and notices rehearsal and remaining QA. Recheck the pair
against these hashes before manual signing. Record final signature verification
and signed digest separately. Publication requires separate authorization.
