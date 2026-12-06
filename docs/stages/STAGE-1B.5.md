# Stage 1B.5 — Station repository implementation

## Scope and baseline

Stage 1B.5 connects the existing `StationRepository` contract to the production Radio Browser source and domain mappers. Work began on `feature/architecture-foundation` at clean commit `731728585162cdb4bd677a99de705b1a544188b7`. The repository adds no startup wiring. The approved domain types, transport, decoder, mapper policies and `StationRepository` interface continue to apply. [Architecture](../ARCHITECTURE.md) · [Remote source and decoder](STAGE-1B.3B.md) · [Domain mapping](STAGE-1B.4.md)

## Composition and ownership

`RadioBrowserStationRepository.kt` defines the production implementation in `data.repository`. Its constructor accepts a reusable `RadioBrowserRemoteDataSource`. A second internal construction path, `RadioBrowserStationRepository(applicationVersion: String)`, creates one `RadioBrowserApiClient` and one data source with its default decoder. The future application composition root should pass the installed version from application build metadata, for example Android `PackageInfo.versionName`, and retain the same repository for its catalog consumers. The version is supplied once and reused by the transport's `TuneScape/<version>` User-Agent.

All four operations reuse the same data source. It holds the client, OkHttp connection pool, discovery cache and decoder for that owner. The existing station and country mappers are stateless Kotlin objects. The repository has no mutable shared state. Constructor calls assemble components and perform no DNS, HTTP or catalog reads. Application and Activity startup do not construct the repository.

## Contract and operation behavior

| Suspending `StationRepository` method | Delegation |
|---|---|
| `getPopularStations(limit: Int = 50, offset: Int = 0): List<RadioStation>` | Uses the existing click-count request, then the station mapper. Server order is preserved. |
| `searchStations(query: String, limit: Int = 50, offset: Int = 0): List<RadioStation>` | The source validates pagination, trims the query and returns an empty batch for a blank search. A nonblank query retains its Unicode text and is encoded by the transport. The station mapper handles the returned batch. |
| `getStationsByCountry(country: Country, limit: Int = 50, offset: Int = 0): List<RadioStation>` | Passes `country.code` and pagination to the existing source operation. The station mapper preserves valid stations even when optional country metadata is absent. |
| `getCountries(): List<Country>` | Uses the existing country-code endpoint and country mapper. The result preserves canonical codes, English display names, deduplication and source order. The mapper disregards station counts. |

The remote data source remains the owner of the argument checks and endpoint parameters. Nonpositive limits and negative offsets produce `IllegalArgumentException`, including for blank searches. The source checks blank queries after validating pagination and before making a transport call. The repository invokes one data-source operation per request. Transport mirror failover remains within the client.

## Pagination, diagnostics and failure semantics

The repository passes `limit` and `offset` through as supplied. The mapper may accept fewer records than the requested window due to rejection or in-page deduplication. The public list contains no raw counts or definitive exhaustion marker. Discover must advance from the requested window, since accepted-record count alone cannot determine the next offset or whether the catalog has ended. Page metadata would require a separately approved contract extension. Each call processes one page and keeps no pagination cursor, backfill, cross-page deduplication or retry policy.

`DecodedBatch` and `MappedBatch` retain the approved aggregate counts within their boundaries. The repository returns only the protected domain list from `MappedBatch`. It retains no completed results, DTOs or response bytes and publishes no diagnostic state. Normalized station tags remain read-only snapshots.

An empty JSON array returns a successful empty list. A partially valid page returns its accepted records in server order. A nonempty page with no usable records raises the existing decoding or mapping failure. Argument exceptions, `RadioBrowserNetworkException`, `RadioBrowserDecodingException`, `RadioBrowserMappingException` and `CancellationException` propagate through the repository. Network failure fields such as HTTP status and `Retry-After` remain available internally. The repository adds no exception wrapping, log messages or retries. Future presentation code should use structured failure information to choose user-facing text.

## Coroutine and concurrency behavior

The repository checks cancellation before invoking the source and before returning the mapped records. The client owns asynchronous transport, the decoder dispatches its CPU work, and the mappers dispatch theirs. Their checkpoints apply during decoding and mapping and when crossing coroutine boundaries. The existing 15-second deadline covers DNS and HTTP. Decoding and domain mapping follow it as separately cancellable work.

Independent callers use separate request arguments, lists and coroutine lifetimes. Cancellation of one call leaves unrelated calls active. Shared DNS discovery and connection ownership remain in the transport. Search debouncing and latest-request-wins behavior belong to the future ViewModel.

## Security, privacy and future genre filtering

An explicit catalog operation is the network trigger. It uses the approved HTTPS mirror validation, under the default TLS and hostname policy, with bounded discovery, response sizes and failover. Strict UTF-8, strict streaming traversal of all JSON values, depth 32, domain identifier checks and syntactic URL validation remain at their respective boundaries. The repository does not retrieve the addresses in catalog metadata or send click reports. The existing EmojiCompat startup policy stays in place. The project remains GPL-3.0-only with the accepted dependency licenses.

Station tags flow through to the returned domain records. Stage 1F full-catalog genre filtering must apply Radio Browser server-side tag parameters and pagination. Local filtering can use normalized tags on stored or already loaded favorites and history. The current repository contract offers only the four catalog operations above.

## Validation

### Deterministic and synthetic tests

The JVM XML reports 122 tests with zero failures, errors or skips. This includes the 99 baseline tests and 23 new tests. The new coverage comprises nine repository tests, seven concurrency and cancellation tests, and seven shared synthetic pipeline tests. Android XML reports 31 tests with zero failures, errors or skips. It includes the 23 baseline tests, the seven shared pipeline tests and one call from Android's main dispatcher, which confirms decoding opens its reader on a worker.

The production pipeline tests supply controlled bytes through the existing transport seam, then run `RadioBrowserRemoteDataSource`, the strict decoder, the station or country mapper and the production repository. The tests cover complete Unicode stations, ranking, mixed pages, known JSON duplicates, semantic duplicates, invalid earlier records, URL fallback, optional metadata, normalized tags, country codes, valid empty pages, malformed unknown data and failures without repository retries. The other repository cases verify exact query parameters and page limits, structured network failure identity, immutable lists and overlapping caller lifetimes. Cancellation checks cover transport, decoding and entry to mapping; the preserved mapper tests exercise cancellation during its record and tag loops.

The ownership test uses the real API client with a controlled discovery resolver and an OkHttp application interceptor returning a synthetic response before a connection. It observes one discovery refresh across three catalog operations. The transport-seam and interceptor tests use no real HTTP sockets. They do not verify live DNS, TLS negotiation or public catalog access.

Test files are `RadioBrowserRepositoryPipelineTest.kt` in `src/sharedTest`, `RadioBrowserStationRepositoryTest.kt` and `RadioBrowserRepositoryConcurrencyTest.kt` in `src/test`, and `RadioBrowserRepositoryMainThreadTest.kt` in `src/androidTest`.

### Build, graph and package checks

Windows validation used Temurin 25.0.5.1+2, Gradle and Wrapper 9.9.3, AGP 9.5.3, Kotlin and Compose compiler 2.4.21, D8/R8 9.5.29, Compose BOM 2026.02.01, Java and Kotlin JVM target 11 and SDK 24/37/37. All listed Gradle tasks ran with `--no-build-cache`.

| Gradle task | Online | Clean offline |
|---|---|---|
| `clean` | PASS | PASS |
| `assembleDebug` | PASS | PASS |
| `testDebugUnitTest` | PASS, 122/122 | PASS, 122/122 |
| `lintDebug` | PASS, 0 errors and 20 warnings | PASS, 0 errors and 15 warnings |
| `assembleRelease` | PASS, R8 executed | PASS, R8 executed |
| `bundleRelease` | PASS | PASS |
| `connectedDebugAndroidTest` | PASS, 31/31 on API 37 | NOT RUN as part of the offline build |

The online Lint findings match Stage 1B.4 by category, message and count, including the three existing Gson `CheckResult` warnings. The release Gradle log records actual execution of `:app:minifyReleaseWithR8`. Its mapping header confirms 9.5.29 and minimum API 24. The compile, runtime and build-tool exports match Stage 1B.4, including selected artifact digests. Both merged main manifests match byte for byte. Permissions, exports, Startup initialization, default TLS and cleartext policies are unchanged.

| Online package | Stage 1B.4 bytes | Stage 1B.5 bytes | Delta bytes |
|---|---:|---:|---:|
| Debug APK | 12,675,126 | 12,675,126 | 0 |
| Unsigned release APK | 1,555,327 | 1,555,327 | 0 |
| Release AAB | 2,643,110 | 2,645,246 | +2,136 |

The clean offline build used the approved local dependency cache. Its three package SHA-256 values match the online values on the same host. Independent reproducibility remains unverified. [Package digests and build evidence](../audits/stage-1b5/validation.txt)

### Startup privacy

The final debug APK cold-launched on the installed API 37 emulator in a read-only session. The UI hierarchy confirmed `Hello Android!` and the crash log contained no app initialization exception. Across the 30.001-second observation, the app UID added 0 RX bytes and 0 TX bytes. The app process trace contained 40 markers and recorded zero app FontProvider queries and zero app-to-Play Services Binder transactions. The active Wi-Fi capture contained 67,481 device IPv4 TCP/UDP packets with zero Radio Browser DNS queries and zero matching TLS SNI. Device traffic includes system activity, and the measurements distinguish it from app attribution.

An independent idle session on the same AVD recorded 20,143 device Wi-Fi IPv4 TCP/UDP packets during a separate 30.001-second window. It had zero Radio Browser DNS queries and matching TLS SNI. Play Services stayed enabled in both sessions. One device font-related hostname appeared during the app launch without app attribution.

The scope of the privacy result is the measured startup window and the observed route. DNS and TLS SNI observation does not identify every encrypted destination. The APK digest matched the online build, and the static diff confirms the repository has no production startup caller. [Sanitized validation evidence](../audits/stage-1b5/validation.txt)

## Remaining verification and Stage 1C

Actual Android live catalog access, real network integration, API 24 runtime and an independent F-Droid build are **NOT VERIFIED**. The optional live probe was not run. Future playback and artwork destination, redirect and cleartext policies, and server-side genre filtering, remain separate implementation and verification gates. Public endpoint availability and platform resolver behavior are outside the synthetic tests.

Stage 1C should exercise real HTTP sockets with controlled fixtures and verify the transport's TLS, DNS, timeout, failover, cancellation and response-bound behavior. Keep the synthetic byte-to-domain tests as fast deterministic coverage. A test-library addition needs the existing dependency review and owner approval.

## Acceptance criteria

| Criterion | Status | Evidence |
|---|---|---|
| Production StationRepository implemented | PASS | RadioBrowserStationRepository |
| Existing repository contract preserved | PASS | Interface and caller defaults unchanged |
| All four repository operations implemented | PASS | Delegation and synthetic pipeline tests |
| Correct remote data-source delegation | PASS | Exact endpoints, parameters and response limits |
| Correct domain mapper delegation | PASS | Real station and country mappers in pipeline tests |
| Reusable dependency ownership established | PASS | One controlled client and one discovery refresh across three operations |
| No network activity during construction | PASS | Zero calls or resolution on construction of the controlled composition |
| Pagination validation preserved | PASS | All paginated methods and blank-search cases |
| Blank search performs no network request | PASS | No transport invocation |
| Server ordering preserved | PASS | Mixed page fixture preserves order of accepted records |
| Normalized tags preserved | PASS | Unicode, case, deduplication and snapshot checks |
| Valid empty responses preserved | PASS | Station and country empty arrays |
| Entirely invalid responses fail | PASS | Decoder rejection and station or country mapping failure |
| Network failures preserved | PASS | Exception identity, HTTP state and Retry-After fixtures |
| Decoding failures preserved | PASS | Invalid UTF-8, JSON, root, size and records |
| Mapping failures preserved | PASS | Sanitized failure for entirely unusable pages |
| Cancellation preserved | PASS | Before, during and between stages, with mapper-loop regressions |
| Concurrent operations remain independent | PASS | Overlapping searches and catalog calls, including a cancelled caller |
| Result snapshots remain immutable | PASS | Independent results and protected tag list |
| No additional repository retries | PASS | One source invocation for each failure fixture |
| No automatic page backfilling | PASS | Mixed page fixture issues a single request |
| Pagination metadata limitation documented | PASS | Public list and requested-window rules |
| Deterministic repository tests passed | PASS | JVM XML report |
| Synthetic end-to-end pipeline tests passed | PASS | Controlled byte-to-domain cases through production components |
| Representative Android repository tests passed | PASS | Shared pipeline plus main-thread invocation on API 37 |
| Existing tests preserved | PASS | 99 JVM and 23 Android baseline tests |
| Debug build passed | PASS | assembleDebug exit 0 |
| Release build passed | PASS | assembleRelease exit 0 |
| AAB generation passed | PASS | bundleRelease exit 0 |
| R8 validation passed | PASS | Executed minifyReleaseWithR8 and mapping header |
| Zero Lint errors | PASS | Final Lint XML |
| Existing startup privacy preserved | PASS | Cold launch, UID, network capture and trace |
| Existing dependency graph preserved | PASS | Configuration, resolved graph and artifact digests |
| Existing manifest preserved | PASS | Byte-identical merged main manifests |
| Existing models and UI preserved | PASS | Source diff and existing device greeting |
| No unauthorized dependencies | PASS | Compile and runtime graphs match Stage 1B.4 |
| Actual Android live catalog access | NOT VERIFIED | Optional probe was not run |
| Full real network integration testing | NOT VERIFIED | Stage 1C |
| API 24 runtime compatibility | NOT VERIFIED | Installed emulator uses API 37 |
| Independent F-Droid build | NOT VERIFIED | Independent verification is pending |
| Future playback and artwork security | NOT VERIFIED | Separate fetch boundaries |
| Future server-side genre filtering | NOT VERIFIED | Stage 1F |
