# Stage 1F.2 — Production Discover catalog

## Baseline and scope

**Technical verdict: PASS.**

The initial branch was `feature/architecture-foundation` at `cead742af6df1bc22ef7e8e02a56d5a45031a55d`. The working tree was clean. That commit contains the approved Stage 1F.1 UI foundation. The design specification and reference images remain unchanged.

Discover/Popular now loads the first production Radio Browser page. Search, countries, tags, genre queries, pagination, playback, favorites persistence, settings persistence and artwork remain later work. The production list uses the existing station row, local artwork, codec and bitrate presentation. Playback and favorite controls are disabled with accessibility semantics until their features are available.

## Ownership and UI state

```mermaid
flowchart TD
    A[TuneScapeApplication] -->|lazy process-owned instance| R[StationRepository]
    R --> API[Existing source, client, discovery, decoder and mappers]
    N[Activity-owned navigation ViewModel] -->|active Popular route while STARTED| V[Activity-owned DiscoverViewModel]
    R -->|manual constructor injection| V
    V -->|StateFlow| C[Compose Discover and station rows]
    C -->|Retry| V
```

The existing repository constructor receives `BuildConfig.VERSION_NAME` for the HTTP User-Agent. Its application owner holds the data source, OkHttp connection pool, discovery owner and decoder throughout the process. Construction performs no network I/O. It retains no Activity. The playback service continues to own and create its engine independently. The test application substitutes a controlled repository so deterministic instrumentation never depends on public directory availability.

| State | Entry | Behavior |
| --- | --- | --- |
| Not requested | New ViewModel or departure while loading | The next visible Discover/Popular activation starts one request. |
| Loading | Initial activation or explicit retry | Show the existing inline loader. Keep search, categories and bottom navigation present. |
| Content | Successful mapped records | Render by stable station ID. Preserve source order and the first occurrence of an ID. |
| Empty | Successful empty result | Explain the empty page and offer an explicit Retry. |
| Error | Typed or unexpected repository failure | Render fixed local copy and offer Retry. Exception messages and causes stay out of the UI. |

The initial operation uses limit 50 and offset 0. No work starts for a non-blank search or another route. A single main-thread request owns Loading. Redundant activation and Retry events cannot start a second request. Successful content, empty and error states survive tab changes and Activity recreation. Reentry after an error waits for user action. No automatic repeat or refresh timer is added.

## Lifecycle, cancellation and security

The Activity observes navigation while STARTED. An in-flight operation survives an ordinary configuration change or background/foreground transition. It can finish within the existing request budget, and no new background polling or attempts are scheduled by the ViewModel. Leaving Popular for another route cancels unfinished work. Clearing the ViewModel cancels its scope. The previous request cannot commit after cancellation, even if a test repository returns a late result. Cancellation is rethrown, and the user never sees a cancellation diagnostic.

The catalog path keeps the established HTTPS, DNS/PTR validation, cache, shared refresh, bounded workers, timeout and mirror policy. Strict streaming JSON, UTF-8 validation, domain mapping and deduplication still run through the existing pipeline. The ViewModel deduplicates station IDs once before publishing to preserve stable row keys with a substituted repository. Neither this feature nor catalog retries send click reports.

## Visual evidence

[Capture index and comparison](../audits/stage-1f2/README.md)

## Public Android result and privacy

The uninstrumented final APK loaded live station rows on the API 37 emulator. The first accessibility dump that confirmed content contained six station Play nodes, including the partially visible row. As the list is lazy, this is a viewport count. Host polling observed content by 11,797 ms after requesting the launch. The measurement includes startup and the UI hierarchy capture delay.

An independent opt-in Android observation used the same production DNS, HTTPS policy, decoder and mapper with an OkHttp event listener. The operation discovered `de1.api.radio-browser.info`, used one mirror attempt with TLS 1.3, received HTTP 200 and recorded 60,541 response body bytes. The repository returned 50 mapped stations in 6,715 ms. The first rendered station was observed at 7,393 ms after the repository operation started. The byte count comes from OkHttp's response-body event. The public repository contract does not expose raw and rejected record counts. The earlier Stage 1C discovery timeout did not recur in the two public Stage 1F.2 observations. [Public probe](../audits/stage-1f2/public-probe.tsv) · [Radio Browser discovery documentation](https://api.radio-browser.info/)

The 31.703-second cold-start sample recorded 68,975 received bytes and 3,492 sent bytes for the app UID. The playback service was absent. The intended Radio Browser request accounts for startup activity and replaces the earlier zero-traffic expectation on this route. The separate emulator Ethernet tap did not cover this Wi-Fi request. App UID totals and the catalog event listener provide attribution at their respective boundaries. The production integration invokes only the catalog operation. Playback, click reports, artwork lookup, font-provider initialization and analytics were not introduced. EmojiCompat startup metadata and the Media3 diagnostics opt-out are unchanged. [Production startup](../audits/stage-1f2/startup.tsv) · [Ethernet tap scope](../audits/stage-1f2/ethernet-observation.tsv)

A separate uninstrumented scroll changed the visible station rows after the page loaded. During the 10.094-second scroll observation, the app UID recorded zero received bytes and zero sent bytes. [Scroll observation](../audits/stage-1f2/scroll.tsv)

## Test and package evidence

Existing repository and socket tests verify HTTPS request construction, empty and malformed responses, mapping rejections, duplicate identifiers, timeout propagation and cancellation. The new JVM cases verify state transitions, retry and reentry, single request ownership, scope cleanup and stale non-cooperative completion. Native Android cases use the actual Activity to exercise mapped HTTPS rows, empty success, a controlled network failure and Retry, cancellation on navigation, Activity recreation and restoration. The public measurement is opt-in and separate from deterministic regression.

The online and clean offline JVM runs passed all 190 cases. Lint found zero errors, with 21 online and 14 offline warnings, consistent with the accepted baseline. R8 9.5.29 reports min API 24. Release package analysis confirmed the catalog integration and existing private playback service, matching native library CRCs, and absence of checked test fixtures and Google Play Services classes. The resolved graphs and merged manifests are identical to Stage 1F.1. Production permissions, dependency declarations and licenses did not change.

`connectedDebugAndroidTest` executed successfully on the isolated API 37 emulator. It passed all 74 existing cases and four new UI integration cases. Two opt-in cases were skipped in that run. The new public probe passed separately. The Stage 1F.1 capture-only test remains opt-in, with its previously recorded result. All four new controlled UI cases also passed separately with screenshot capture enabled. Comparing testcase identities confirmed that every baseline JVM and Android case remains present. [Android cases](../audits/stage-1f2/android-tests.tsv)

| Artifact | Stage 1F.1 online | Stage 1F.2 online | Stage 1F.2 offline |
| --- | ---: | ---: | ---: |
| Debug APK | 16,654,386 B | 16,520,663 B | 16,520,663 B |
| Unsigned release APK | 3,949,890 B | 3,969,434 B | 3,969,434 B |
| Release AAB | 6,912,568 B | 6,928,525 B | 6,928,455 B |

[Build and tasks](../audits/stage-1f2/build.tsv) · [Test counts](../audits/stage-1f2/test-counts.tsv) · [Lint diagnostics](../audits/stage-1f2/lint.tsv) · [Graph comparison](../audits/stage-1f2/dependency-graphs.tsv) · [Manifest comparison](../audits/stage-1f2/merged-manifests.tsv) · [Package sizes and hashes](../audits/stage-1f2/package-sizes.tsv) · [R8 and package inspection](../audits/stage-1f2/package-inspection.tsv)

## Limitations

The public result describes the emulator, resolver and tested time window. Public catalog availability may vary. Older supported Android versions, physical-device behavior and the embedded Kotlin compiler Guava finding remain separate unresolved checks. Other Discover sections retain their Stage 1F.1 UI and do not receive the popular page.

Stage 1F.3 can begin after review of this change and its public and controlled evidence.

## Rollback and manual verification

Before rollback save the Stage 1F.2 diff with the new files, then selectively restore the listed tracked files from `cead742af6df1bc22ef7e8e02a56d5a45031a55d` and remove only the listed additions. Preserve the Stage 1F.1 UI, reference PNGs, unrelated work and previous audit evidence. [Complete file inventory](../audits/stage-1f2/files.tsv)

Open the repository in Android Studio, use the configured Temurin JDK 25.0.5.1+2 for Gradle, select the app's debug build and run the `app` configuration on a connected device or emulator with internet access. On cold start observe Discover/Popular load, then navigate to another destination and return. Rotate the device and confirm that the page is retained. For a recoverable failure use Retry after restoring connectivity. The display uses the device's real catalog response.
