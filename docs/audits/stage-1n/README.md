# Stage 1N audit

[Design, privacy, Stage 1O gate and rollback](../../stages/STAGE-1N.md)

## Environment and baseline

The initial working tree was clean at a3b7474 on feature/architecture-foundation.
The HTTPS Git origin matched the Android repository recorded in the Stage 1I.4A.1
audit. The installed metadata is 1.0.0 (code 1). The only sibling project directory
checked was the Android checkout. The Stage 1M audit and roadmap were reviewed.

The offline baseline ran assembleDebug, assembleDebugAndroidTest, testDebugUnitTest,
lintDebug, assembleRelease and bundleRelease with incremental reuse. All 320 JVM
cases passed. Lint reported 0 errors and 18 warnings. Android tests ran through
PlaybackTestRunner on the API 37 emulator using the baseline APKs.

## Deterministic evidence

The JVM suite uses CatalogSocketFixture to route api.github.com to loopback with a
test-only CA. It exercises the real GitHub request and parser. Tests check the path,
Accept, absence of credentials and cookies, nullable and absent notes, inert markup,
truncation, invalid syntax, duplicate properties, wrong types, draft and prerelease
flags, missing stable indicators, origin confusion, unsafe tags, HTTP downgrade,
oversize, 302, 403, 404, 429, 500, DNS failure and an injected socket timeout.
The initial request-count assertion used a fixture listener that did not record the calls.
It now counts actual requests at the server. No external release was created.

Fixtures exercise 1.0.0, 1.0.1, 1.1.0, 2.0.0, older releases, optional v, 9 versus 10,
overflow, whitespace and beta tags. The coordinator suite exercises disabled startup,
foreground cancellation, disabling during delay and during a request, one manual
flight, a persisted cooldown including silent failures, manual override during
cooldown, skip, exact normalized matching and subsequent release eligibility.
Android tests inject process-local sources through PlaybackTestApplication.
The storage case uses isolated platform preferences and a shorter startup delay.
The UI case holds the first reply across recreation and checks active local playback
with the same selection and controller. The playback fixture uses the existing
controlled stream. Test sources and servers live outside the main source set.

## Offline build and package inspection

Clean offline assembleDebug, assembleDebugAndroidTest, testDebugUnitTest, lintDebug,
assembleRelease and bundleRelease succeeded. All 328 JVM tests passed (320 existing,
eight new, zero skipped). Debug lint reported 0 errors and 18 warnings. R8 ran
minifyReleaseWithR8 and emitted mapping.txt. The release APK is unsigned.
A second offline assembleDebugAndroidTest and lintDebug included the new storage test.

The before and after releaseRuntimeClasspath reports and merged release manifests
matched byte for byte. SHA-256 values for this checkout:

- Graph `79F3DCC364A3B3330AB7AE5AE9DC8EA196C851BEC4B7C6FC1F6058FAAC4AA75E`
- Manifest `FB35AEE978F33F6EE5401DE1FA4CEDDD89D5A03E5C6B007A95C29A45C2F35EB7`

No source manifest, toolchain, permission, license inventory or dependency change.
The release list contains 90 coordinates. ZIP inspection checked 22 source and
generated asset files by SHA-256 in each of debug APK, release APK and release AAB.
All matched. Debug had 16 DEX files and each release package had one.
No test audio, nested APK or Stage 1N capture was found in those packages.
AAPT2 dump badging confirmed the application ID, code 1, version 1.0.0, target 37
and identical permissions in both APKs (foreground service, media playback,
network state, internal dynamic receiver and Internet).

## Emulator regression and update evidence

| Run | Total | Passed | Assumption skips | Failed |
| --- | ---: | ---: | ---: | ---: |
| Baseline | 231 | 210 | 21 | 0 |
| Stage 1N | 233 | 212 | 21 | 0 |

The full post-change compact run took 1,038.799 seconds. The assumption names matched
the baseline. Both new cases passed as part of this run. Separate focused executions
and screenshot runs are excluded from those totals. The last test-only change added
the layout evidence argument. The final instrumentation APK compiled and passed
offline lint with the same 18 warnings and no errors. Production sources match
the clean offline build.

## Emulator baseline and update evidence

Direct adb instrumentation with raw status codes on the API 37 emulator ran 231
baseline cases in 1,169.764 seconds. The runner reported 210 passes, 21 assumption
skips and zero failures. Counts use status 0 for passes and -4 for assumptions.
The runner summary includes assumptions in its total.

Two focused compact cases passed after the fixture began playback before routing
to Settings. The initial repeated Settings navigation timed out and playback service
teardown disrupted the next case. The corrected test keeps one route throughout.
It recreates the Activity while a manual request is pending and asserts a single
call. The controlled source records zero requests before manual interaction.
The storage test counts zero attempts through the default startup delay shortened
for the test, then one after opt-in and one total after rebuilding the coordinator.
This observation covers the injected release boundary, not a packet trace.

The expanded run used 2520 × 2100 at 420 dpi. Three attempts stopped making progress
during the Activity recreation step and the host stopped those test processes.
The dedicated screenshot mode (`-e updateLayoutEvidence true`) performs the same
checks without forcing recreation. That run passed. The ordinary focused test with
recreation passed at 1350 × 1200 and 180 dpi in 9.432 seconds. It maintained the same
playback owner and playback revision with a single request across recreation.
[Expanded playback after recreation](wide-recreation.png).
Forced recreation at 2520 × 2100 remains unverified. The last run was also resized
after it stalled. The cause of the stall has not been isolated.
The emulator was restored to its physical 1080 × 2400 size at 420 dpi. The regular
test retains the recreation assertion.

| Fixture | Compact | Expanded |
| --- | --- | --- |
| Updates settings | [Settings](settings.png) | [Settings](wide-settings.png) |
| Available release | [Available](available.png) | [Available](wide-available.png) |
| Installed release current | [Current](current.png) | [Current](wide-current.png) |
| Manual failure | [Failure](failure.png) | [Failure](wide-failure.png) |
| Later during active playback | [Playback](playback.png) | [Playback](wide-playback.png) |

Both sets use a simulated Android release. The API responses and playback details
are local fixtures. The settings and both dialogs were captured while playing.

## Change inventory

- MainActivity.kt and TuneScapeApplication.kt own the lifecycle and composition.
- data/updates/GitHubReleases.kt, Version.kt and UpdateCoordinator.kt handle releases.
- SharedPreferencesSettingsStorage.kt exposes worker reads and serialized commits.
- AboutScreen.kt, Updates.kt and values/about.xml implement routing, settings, privacy
  and result presentation.
- UpdatesTest.kt, PlaybackTestRunner.kt, SettingsStorageAndroidTest.kt and
  ThemeAndroidTest.kt provide isolated test coverage and captures.
- docs/ARCHITECTURE.md, docs/stages/STAGE-1N.md and this audit record the change.

## Limitations

Testing uses an emulator. Live GitHub Releases verification is deferred until the
Android repository becomes public and is required in Stage 1O. Release signing,
publication and physical-device validation are pending. The browser failure branch
was reviewed in source. No package install flow or browser redirect was exercised.
A full per-theme, per-locale and accessibility font-scale screenshot matrix remains open.
