# Findings and release decisions

Paths ending in .kt below are relative to app/src/main/java/io/github/grzesiekkedzior/tunescape unless a test source set is given. XML paths start at app/src/main. Evidence refers to the accepted 1N tree. P0 and P1 require confirmed critical or serious defects. A pending distribution step can prevent publication even when its implementation is intentional.

## O-01 · P2 · Exported activity and privacy

**High confidence by control flow. Publication hold until the documented boundary is reconciled.**

[Stage 1I.2F line 41](../../stages/STAGE-1I.2F.md#L41) requires manual submission for a public search. AndroidManifest.xml:31–43 and MainActivity.kt:91–109 accept an initial MEDIA_PLAY_FROM_SEARCH action. CarLibraryPolicy.kt:23–25 checks the text. ui/navigation/UiState.kt:60–71,95–97 turns the input into an active Discover search. ui/discover/SearchUiState.kt:5–16 and DiscoverViewModel.kt:58–76,94–106 send a name request after 400 ms. data/remote/RadioBrowserRemoteDataSource.kt:32–38,71 adds the name to the catalog request.

An external app able to open the Activity can trigger this work under the listener's IP address. This is a fixed catalog destination, with caller-supplied text. Playback authorization still applies. The existing androidTest CarLibraryAndroidTest.kt:73–87 checks the prefill and absence of a retained session. It does not count catalog traffic. On a cold Activity use the existing "Test Radio" case with a counting repository, keep Discover visible beyond the debounce, then check name requests before and after submission. No live query or separate packet capture was used to establish the call path.

Keep external text pending until explicit submission. Assert zero name requests before confirmation, exactly one after submission and no playback until selection. Preserve normal typed search and authenticated voice behavior.

## O-02 · P2 · Privacy and backup

**High confidence in eligibility. Actual transfer depends on the device. Resolve before publishing privacy disclosures.**

AndroidManifest.xml:18–22, res/xml/backup_rules.xml:8–13 and res/xml/data_extraction_rules.xml:7–19 enable backup with sample comments instead of effective preference exclusions. data/settings/SharedPreferencesSettingsStorage.kt:7–17 and TuneScapeApplication.kt:42–50 place general and update settings in ordinary private preferences. data/updates/UpdateCoordinator.kt:47–60,80–90 consumes the restored Boolean and timestamp without a fresh choice. Compare res/values/about.xml:9 and [Stage 1N](../../stages/STAGE-1N.md#L23).

Android backup or migration can carry the GitHub opt-in, last attempt and skipped version. A restored enabled flag can initiate a request on another installation once eligible. The history and Favorites databases use the no-backup directory. No actual cloud copy was observed. Decide whether opt-in is per installation, apply the decision to both backup formats and describe restore behavior in every locale. Test opt-in, opt-out, stale timestamp and migration with backup enabled. [Android Auto Backup defaults](https://developer.android.com/identity/data/autobackup)

## O-03 · P2 · Update settings reliability

**High confidence in the state transition. Persistence failure is conditional. Non-blocking with explicit owner acceptance.**

data/updates/UpdateCoordinator.kt:69–77 sets automatic to enabled AND saved. A failed disable therefore publishes false even if the last confirmed value was true. data/settings/SharedPreferencesSettingsStorage.kt:41–52 retains the confirmed value for recovery. ui/settings/Updates.kt:42–57 renders an off switch and a generic save error. A restart can restore the earlier opt-in and resume checks. A user cannot tell from the switch which value will survive.

Trace with a stored true, a failed false commit and recreation using the original durable map. The state transition is visible in source. No disk fault was injected. Preserve session suppression, represent failed persistence distinctly and explicitly identify the restart behavior. Cover a retry, an unrelated later write and process restart. [Android preference editor](https://developer.android.com/reference/android/content/SharedPreferences.Editor)

## O-04 · P2 · Build supply chain

**High confidence in version matches. Reachability unverified. Hold the publishing job until triage or documented acceptance.**

[Selected modules](selected.tsv#L211), [Lint](lint.tsv), gradle/libs.versions.toml:1–16 and app/build.gradle.kts:45–51. Seven different OSV records match five root buildscript modules. Lint adds one distinct advisory through another selected version of Commons Lang and an older HTTP client. See the [scope and advisory table](dependencies.md). The five affected root modules and Lint's HTTP client are absent from the packaged module list. Untrusted build inputs could expose workers to denial of service or other advisory-specific effects. No exploitability claim for this build or the radio app follows from these matches.

Repeat the exact Maven queries, determine which tasks consume external inputs, isolate publication from untrusted builds and verify an owner-approved compatible toolchain before changing pins. Revisit the separate shaded compiler copy in the same review.

## O-05 · P3 · Update scheduling

**High confidence by inspection. Non-blocking.**

data/updates/UpdateCoordinator.kt:33–39,51–58,80–90 compares a persisted wall-clock value to the current wall clock. A device corrected backwards after a future-dated attempt can suppress checks for a long time. Turning the automatic switch off and on preserves the timestamp. This limitation appears in [Stage 1N](../../stages/STAGE-1N.md#L23). With a stored timestamp seven days ahead, even after a day the difference remains negative. Manual checks at lines 94–100 still work. Define a rollback policy that preserves throttling, then test future timestamps, clock correction and restart with the injected clock.

## O-06 · P3 · Release documentation

**High confidence. Non-blocking for binary verification.**

README.md:11–15 describes the greeting and future discovery and playback UI. MainActivity.kt:148–204 wires the active catalog, player, saved stations and settings. Compare the [accepted feature record](../stage-1n/README.md#L104). The current text can mislead testers and packagers about shipped capabilities. Update supported features and limitations against the accepted baseline before using this text for distribution.

## O-07 · INFO · Transport policy

**High confidence. Intentional compatibility decision. No independent block.**

res/xml/network_security_config.xml:3–10, playback/stream/StreamUrlPolicy.kt:17–65 and StreamRedirectPolicy.kt:12–29 permit public HTTP radio. The platform default applies beyond streams. An observer can see or change cleartext content, including metadata and playlist references. The explicit catalog exception, application checks and public address filters serve different purposes. Compare HTTP and HTTPS fixture routes and forced downgrade tests. Retain the owner decision in the release record, disclose HTTP exposure and require separate transport review for new clients. [Accepted policy](../../ARCHITECTURE.md#L527) · [Android cleartext risks](https://developer.android.com/privacy-and-security/risks/cleartext-communications)

## O-08 · INFO · Distribution and signing

**High confidence. Blocks publication of the current artifacts.**

app/build.gradle.kts:12–30 and app/build/outputs/apk/release/output-metadata.json:7–16 describe version 1.0.0 (1). The local unsigned APK failed apksigner verification. The bundle had no JAR signature entry. This is expected at the preparation stage. Users cannot install the unsigned APK. Complete controlled external signing, verify channel identity, fresh install and upgrade with a release-equivalent build and retain the R8 mapping. [Android signing](https://developer.android.com/studio/publish/app-signing)

## O-09 · INFO · Release evidence

**High confidence in the outstanding gate. Blocks final owner acceptance.**

[Stage 1N lines 61–67](../../stages/STAGE-1N.md#L61), data/updates/GitHubReleases.kt:17–45 and ui/settings/Updates.kt:73–111. Local fixtures establish the response contract. Public stable-release selection, project and issue pages, browser handoff, distribution-channel decisions and physical startup traffic remain unverified. A mismatched repository or tag can give manual failure or silent automatic failure. Complete the [checklist](release.md) on the intended Android origin and record the outcome per channel. The historical large-screen recreation stall is a validation gap, with no established production cause.

## O-10 · INFO · Android Auto verification

**High confidence in the host limitation. Blocks an unqualified projection claim.**

AndroidManifest.xml:12–17,26–29,44–52 and playback/CarControllerTrust.kt:12–52. The emulator has only the projection stub. Protocol fixtures cannot establish actual signer admission, voice, projection layout and driving controls. Users could encounter absent browsing or unusable controls on a real host. Run the existing [DHU and vehicle procedure](../stage-1i2f/compatibility.md#L11) with a supported release host, capture the result and retain the external UID denial regression. [Android DHU](https://developer.android.com/training/cars/testing/dhu)

## Totals

| P0 Critical | P1 High | P2 Medium | P3 Low | INFO | Total |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 0 | 0 | 4 | 2 | 4 | 10 |
