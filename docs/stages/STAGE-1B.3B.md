# Stage 1B.3B — Parser integration and DTO implementation

## Scope and baseline

Stage 1B.3B implements the production Radio Browser decoding boundary and internal remote data source. Work started from clean commit `990a95959936dbbbf4c236834e9856ad53a45401` on `feature/architecture-foundation`. The strict streaming reader addresses the blocker recorded in Stage 1B.3. Stage 1B.3A and its 126-check diagnostic corpus remain historical evidence. [Blocked report](STAGE-1B.3.md) · [Parser evaluation](STAGE-1B.3A.md)

## Dependency, security and licensing

The app declares `com.google.code.gson:gson:2.15.0` through the version catalog. Gson selects `com.google.errorprone:error_prone_annotations:2.50.0`. Kotlin Serialization JSON 1.13.0 and JSON JVM disappear. AndroidX SavedState 1.3.2 and Lifecycle ViewModel SavedState Android 2.9.4 still request Kotlin Serialization Core 1.7.3. Core, Core JVM and the BOM resolve to 1.7.3 without forced versions or exclusions.

The eight debug, release, JVM-test and instrumented-test compile/runtime exports match the evaluated candidate, including the selected artifact hashes. The instrumented-test APK's runtime configuration excludes the Gson and annotations artifacts supplied by the tested app. The separate build-tool and Kotlin/Compose compiler graphs also match the baseline. OkHttp 5.5.1, Okio 3.18.1, Kotlin stdlib 2.4.21, Coroutines 1.9.0, AndroidX Startup 1.2.0 and the other AndroidX and test selections were preserved. AGP's build-tool graph separately retains its own Gson 2.11.0. [Release inventory](../dependencies-release.txt) · [Graph comparison](../audits/stage-1b3b/graphs.tsv)

The selected Gson, Error Prone Annotations and Serialization Core JVM binary hashes match the earlier audits. The retained Core metadata also matches Maven Central's published SHA-256 values. Gson and Error Prone Annotations use Apache-2.0. Their source and license hashes, original copyright and attribution remain applicable. The project remains GPL-3.0-only. The OkHttp Public Suffix List's MPL-2.0 terms and source availability obligations still apply. The selected graph contains free and open-source components and adds no proprietary SDK, advertising, analytics, tracking, paid service requirement or mandatory Google Play Services. [Artifact verification](../audits/stage-1b3b/artifacts.tsv) · [Gson and Error Prone license and source evidence](../licenses/stage-1b3a/README.md) · [Current license inventory](../../THIRD_PARTY_LICENSES.md)

An OSV query on 2026-12-06 returned no indexed matches for the exact Gson, annotations, Core, Core JVM and BOM versions. The upstream advisory pages listed no published advisories. The previously reviewed Gson CVE-2022-25647 affects older versions and a separate Java object serialization path. The exact Gson release still requires explicit traversal to validate discarded strings and names. Advisory coverage is limited. [Security evidence](../audits/stage-1b3b/security.txt) · [Gson advisories](https://github.com/google/gson/security/advisories) · [Error Prone advisories](https://github.com/google/error-prone/security/advisories) · [Kotlin Serialization advisories](https://github.com/Kotlin/kotlinx.serialization/security/advisories)

## Implemented types and DTO contracts

| Type | Responsibility |
|---|---|
| `RadioBrowserStationDto` | Holds nullable catalog values. JSON `stationuuid`, `name`, `url`, `url_resolved`, `favicon`, `country`, `countrycode`, `tags`, `codec` map to string properties `stationUuid`, `name`, `url`, `urlResolved`, `favicon`, `country`, `countryCode`, `tags`, `codec`. `bitrate` maps to `Int?`. |
| `RadioBrowserCountryDto` | Holds `name: String?`, the external country code, and `stationCount: Int?` from `stationcount`. A missing count does not affect the code. |
| `RadioBrowserJsonDecoder` | Applies byte limits, strict UTF-8, strict streaming traversal and record extraction on `Dispatchers.Default`. |
| `DecodedBatch<T>` | Holds accepted records in source order and aggregate counts. |
| `RadioBrowserDecodingException` | Carries a fixed message and structured failure kind. |
| `RadioBrowserRemoteDataSource` | Issues on-demand catalog requests through a reusable transport and decodes each returned response once. |

All types are internal to the application. DTOs preserve external strings, zero and negative integers. Missing properties, explicit nulls and incompatible values become null. URL and UUID validation, selecting a stream URL, tag splitting, country resolution, bitrate normalization and station deduplication are deferred to Stage 1B.4.

## Strict decoding and batch failures

The decoder checks the 4 MiB station cap or 1 MiB country-code cap before opening a reader. `InputStreamReader` uses a UTF-8 decoder configured with `CodingErrorAction.REPORT` for malformed and unmappable input. Gson accepts one initial BOM. A second BOM or a BOM outside a string elsewhere fails. Valid supplementary characters and escaped control characters survive. Strict string reading rejects escaped unpaired UTF-16 surrogates as an application interoperability policy.

`JsonReader` uses `Strictness.STRICT` and a nesting limit of 32 open containers, including the root. The decoder consumes the entire root value and requires `END_DOCUMENT`. A single array is the valid document shape. `nextName()` and the typed value operations validate every token in unknown properties, mismatched field types, non-object array elements and duplicate-rejected records. Gson's native `skipValue()` bypasses strict quoted-content checks and is prohibited on this path. [Tagged Gson reader](https://github.com/google/gson/blob/gson-parent-2.15.0/gson/src/main/java/com/google/gson/stream/JsonReader.java)

`peek()` gates the type of every known field. String extraction accepts only `STRING`. Integer extraction accepts only a `NUMBER` whose text converts directly to a signed base-ten `Int`. Quoted numbers, fractions, exponent forms and overflow become null. Valid decimal and exponent syntax can still occur in discarded data. The observed Gson numeric-token boundary accepts a synthetic 1,023-digit token and rejects 1,024 digits in the tested shapes.

A fixed bitmask records known fields in each object. An escaped spelling that decodes to the same name counts as a repeat. Any repeat of a known field rejects that record once. Unknown names can repeat and their values still undergo validation. A malformed occurrence always invalidates the response. Accepted records keep their relative order, including repeated station UUIDs across records and incomplete objects.

`originalCount` equals accepted records plus `structurallyRejectedCount` plus `duplicateFieldRejectedCount`. Structural rejections are non-objects. The two rejection counts are disjoint. An empty array succeeds with zero counts. A fully validated nonempty array whose records were all rejected fails with `INVALID_RECORDS`.

| Failure kind | Meaning |
|---|---|
| `INVALID_SIZE` | The byte array is empty or above the endpoint cap. |
| `INVALID_UTF8` | The charset decoder reported invalid bytes. |
| `INVALID_JSON` | The document has invalid JSON, Unicode escapes, depth or framing. Whitespace-only input is included. |
| `INVALID_ROOT` | A fully validated JSON document has a non-array root. |
| `INVALID_RECORDS` | A fully validated nonempty array has no accepted records. |

The exception retains no parser cause, raw values, property names, URLs or query details. Network failures propagate through the data source. The transport's existing 15-second deadline covers DNS and HTTP. Decoding follows the request and a decoding failure causes no retry or mirror failover.

## Resource ownership and cancellation

The reader and underlying stream close on success, failure and cancellation. The current input `ByteArray` remains reachable while decoding. Reader buffers, the largest active token, temporary discarded strings and accepted DTOs use additional memory. The DTO collection grows with the number of accepted records. There is no complete decoded source string or JSON tree. Heap high-water usage was not measured.

The decoder checks cancellation before work, before the root, during record processing and recursive traversal, and before returning. Recursion is bounded by the reader's container limit. A synchronous read of one token can finish before cancellation is observed. No separate coroutine scope is created.

## Remote endpoint contracts

| Suspending function | Endpoint | Query |
|---|---|---|
| `getPopularStations(limit: Int, offset: Int): DecodedBatch<RadioBrowserStationDto>` | `/json/stations/search` | `order=clickcount`, `reverse=true`, `hidebroken=true`, `limit`, `offset` |
| `searchStations(query: String, limit: Int, offset: Int): DecodedBatch<RadioBrowserStationDto>` | `/json/stations/search` | Trimmed `name`, `nameExact=false`, `order=name`, `reverse=false`, `hidebroken=true`, `limit`, `offset` |
| `getStationsByCountry(countryCode: String, limit: Int, offset: Int): DecodedBatch<RadioBrowserStationDto>` | `/json/stations/search` | `countrycode`, `order=name`, `reverse=false`, `hidebroken=true`, `limit`, `offset` |
| `getCountries(): DecodedBatch<RadioBrowserCountryDto>` | `/json/countrycodes` | `order=name`, `reverse=false`, `hidebroken=true`, `limit=1000`, `offset=0` |

Pagination requires a positive limit and nonnegative offset. Country codes require exactly two uppercase ASCII letters. Blank trimmed searches return an empty batch after pagination validation. The transport's existing OkHttp URL builder encodes query values. Construction does not issue requests. The existing greeting, domain models, `StationRepository` contract, transport policy and manifest source are untouched.

## Validation

### Build and offline validation

Windows validation used Temurin 25.0.5.1+2, Gradle and Wrapper 9.9.3, Kotlin and Compose compiler 2.4.21, AGP 9.5.3, D8/R8 9.5.29, Compose BOM 2026.02.01, Java and Kotlin JVM target 11, and Android SDK 24/37/37 (minimum/compile/target). The application ID remains `io.github.grzesiekkedzior.tunescape`.

| `gradlew.bat --no-build-cache` task | Online | Clean offline |
|---|---|---|
| `clean` | PASS | PASS |
| `assembleDebug` | PASS | PASS |
| `testDebugUnitTest` | PASS, 78/78 | PASS, 78/78 |
| `lintDebug` | PASS, 0 errors, 20 warnings | PASS, 0 errors, 15 warnings |
| `assembleRelease` | PASS, R8 executed | PASS, R8 executed |
| `bundleRelease` | PASS | PASS |
| `connectedDebugAndroidTest` | PASS, 16/16 on API 37 | NOT RUN in the offline build |

The three new online Lint findings are `CheckResult` warnings for `nextName()`, `nextString()` and `nextBoolean()` in discarded-value traversal. Their read side effects advance the tokenizer and apply validation. The return values are intentionally discarded and the warnings remain visible. The 17 baseline warnings are unchanged online. Offline Lint omits three dependency-version comparisons and two newer-version checks. The release runs actually executed `:app:minifyReleaseWithR8`. Its mapping reports compiler version 9.5.29 and minimum API 24. [Validation evidence](../audits/stage-1b3b/validation.txt)

### Production parser regression and Android instrumentation

The JVM XML reports 49 existing tests and 29 new tests, with zero failures, errors or skips. The 29 consist of 15 parser corpus tests, five resource and cancellation tests and nine data source tests. The 15 parser tests run the same synthetic fixtures and production decoder on API 37. The existing app context test brings the instrumented total to 16, with zero failures, errors or skips. The historical 126 diagnostic checks include native-skip and coercion observations. The adapted production suite exercises the relevant rejection and extraction behavior, with multiple cases per JUnit test.

The shared tests cover malformed syntax; invalid, overlong and truncated UTF-8; BOM and escape handling; depth and byte boundaries; nested unknown values; malformed values inside rejected records; integer syntax and range; duplicate handling; batch counts and large collections. The JVM-only tests cover CPU dispatch, reader closure, deterministic record and discarded-token cancellation, sanitized failures, four endpoint contracts, pagination, blank searches and failure propagation.

### Package footprint

| Artifact | Stage 1B.2B bytes | Stage 1B.3B bytes | Delta bytes |
|---|---:|---:|---:|
| Debug APK | 12,665,021 | 12,658,684 | −6,337 |
| Unsigned release APK | 1,440,583 | 1,538,903 | +98,320 |
| Release AAB | 2,536,061 | 2,636,616 | +100,555 |

Direct DEX inspection located `RadioBrowserJsonDecoder`, `RadioBrowserRemoteDataSource`, both DTOs and `JsonReader` in the three production packages. Each package includes 232 Gson classes and 29 Error Prone annotation classes. The existing release optimization scope covers `androidx.**`, `kotlin.**` and `kotlinx.**`. The base app supplies Gson to the instrumentation APK. Package contents establish class availability. Instrumentation explicitly calls the decoder. The production greeting and startup path have no call to the decoder or data source, and the temporary diagnostic greeting probe from Stage 1B.3A was excluded. All three production package SHA-256 values matched the clean offline rebuild on this host. Independent reproducibility is unverified. [Package sizes and SHA-256](../audits/stage-1b3b/packages.tsv) · [DEX class inventory](../audits/stage-1b3b/dex-classes.txt)

### Manifest and cold-start privacy

The debug and release merged main manifests are byte-identical to the production baseline. Permissions, exports, providers and security policies match. The existing OkHttp initializer is present and the automatic EmojiCompat initializer remains disabled. No manifest entry overrides platform TLS or cleartext policy. [Manifest comparison](../audits/stage-1b3b/manifests.txt)

The online debug APK cold-launched on the existing API 37 emulator in read-only mode. Over 30 seconds the production app displayed `Hello Android!` without an initialization crash. The app UID had 0 added RX bytes and 0 added TX bytes. The app trace recorded no font-provider query and no app-to-Play Services Binder transactions. Neither the app cold-launch nor the independent idle device capture showed a Radio Browser DNS or TLS SNI match. Observed device background traffic had no app attribution. [Startup evidence and methodology](../audits/stage-1b3b/README.md)

## Remaining verification and Stage 1B.4

API 24 runtime and an independent F-Droid build are **NOT VERIFIED**. Full Android network integration tests remain a separate stage. The optional live station and country probe was not run. Deterministic validation uses synthetic inputs and a local transport seam. A complete distribution-wide review of pre-existing attribution remains open.

Stage 1B.4 should implement deterministic DTO-to-domain mappers. Validate station identifiers and addresses, select stream URLs, normalize optional data, localize country display names and define deduplication behavior. Keep the approved transport and strict input boundary at their existing layer.

## Acceptance criteria

| Criterion | Result |
|---|---|
| Gson 2.15.0 integrated | PASS |
| Direct Kotlin Serialization JSON dependency removed | PASS |
| Expected transitive graph verified | PASS |
| Artifact integrity verified | PASS |
| FLOSS licensing verified | PASS |
| GPL-3.0-only compatibility maintained | PASS |
| Station DTO implemented | PASS |
| Country-code DTO implemented | PASS |
| Strict UTF-8 boundary verified | PASS |
| Gson Strictness.STRICT configured | PASS |
| Nesting limit 32 verified | PASS |
| Complete document consumption verified | PASS |
| Malformed unknown values rejected | PASS |
| Malformed duplicate occurrences rejected | PASS |
| Native skipValue excluded from production decoding | PASS |
| Strict primitive extraction verified | PASS |
| Known duplicate-property rejection implemented | PASS |
| Valid empty arrays preserved | PASS |
| Batch rejection counters verified | PASS |
| Entirely rejected nonempty documents fail | PASS |
| Endpoint-specific byte limits enforced | PASS |
| Remote data source implemented | PASS |
| All four endpoint contracts verified | PASS |
| Blank search performs no network request | PASS |
| Main-safe decoding implemented | PASS |
| Cancellation preserved | PASS |
| Network failures preserved | PASS |
| Decoding failures sanitized | PASS |
| Production regression corpus passed | PASS |
| Critical Android parser regression coverage passed | PASS |
| Existing tests preserved | PASS |
| Debug build passed | PASS |
| Release build passed | PASS |
| AAB generation passed | PASS |
| R8 validation passed | PASS |
| Zero Lint errors | PASS |
| Offline build passed | PASS |
| Startup privacy preserved | PASS |
| Existing models and UI preserved | PASS |
| No unauthorized dependencies or manifest changes | PASS |
| API 24 runtime | NOT VERIFIED |
| Independent F-Droid build | NOT VERIFIED |
| Full Android network integration tests | NOT VERIFIED |
