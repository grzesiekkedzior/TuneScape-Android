# Stage 1B.4 — Data mapping and validation

## Scope and baseline

Stage 1B.4 maps decoded Radio Browser responses to the existing `RadioStation` and `Country` models. The internal mappers validate mandatory fields, normalize optional metadata and preserve server order. Work started on `feature/architecture-foundation` at clean commit `f36208da0e430b29dba114a7dd451a2be1004f22`. The dependency graph, toolchain, application ID, SDK configuration, manifest, transport, strict JSON decoder, domain contracts and UI retain their approved configuration. [Architecture](../ARCHITECTURE.md) · [Decoder and remote source](STAGE-1B.3B.md)

## Implemented files and API

| File under `data.mapper` | Responsibility |
|---|---|
| `RadioBrowserStationMapper.kt` | `suspend fun map(batch: DecodedBatch<RadioBrowserStationDto>): MappedBatch<RadioStation>` validates and converts station DTOs. The same file provides bounded, cancellable tag normalization. |
| `RadioBrowserCountryMapper.kt` | `suspend fun map(batch: DecodedBatch<RadioBrowserCountryDto>): MappedBatch<Country>` maps the standalone country list. `fun resolve(value: String?): Country?` is shared with station mapping. |
| `CatalogUrl.kt` | `validatedCatalogUrl(value: String?): String?` validates stream and favicon addresses syntactically using platform APIs. |
| `MappedBatch.kt` | `MappedBatch<T>` holds the results and rejection counts. A shared batch traversal applies validation and deduplication. `RadioBrowserMappingException` represents a nonempty page without usable records. |

DTOs enter the mapping layer through `DecodedBatch`. Domain models and aggregate counts leave it through `MappedBatch`. The future repository will call both the remote layer and the mappers. The new production components have no startup wiring.

## Station field policy

| Field | Policy |
|---|---|
| `id` (required) | Trim surrounding whitespace, then require exactly 8-4-4-4-12 ASCII hex digits separated by hyphens. Fold to lowercase. Reject missing values, abbreviated forms and the nil UUID. Accept any version or variant that meets this shape. This canonical catalog ID is available for future favorites, history and playback state. |
| `name` (required) | Reject missing, blank or ISO control characters (C0, DEL and C1) anywhere in the input, including at the edges. Trim remaining surrounding whitespace. Preserve internal spacing, case, punctuation, diacritics and supplementary Unicode. |
| `streamUrl` (required) | First valid `urlResolved`, then valid `url`. Reject a station when both candidates fail. |
| `country` | Resolve `countryCode` against the platform ISO inventory. Missing or invalid codes give `null`. |
| `faviconUrl` | Apply the same HTTP(S) syntax policy as for a stream. Missing or invalid addresses give `null`. |
| `tags` | Normalize comma-delimited labels and keep the first occurrence of each normalized value. Missing or entirely unusable input produces an empty immutable list. |
| `codec` | Reject ISO control characters. Trim and uppercase with `Locale.ROOT`. Preserve unknown identifiers. Missing and blank values give `null`. |
| `bitrate` | Keep a positive `Int` in kbps. Zero, negative and missing values give `null`, including incompatible numbers already discarded by the decoder. |

UUID shape validation uses an explicit ASCII pattern. It has no UUID generation and does not derive identity from stream addresses or names. A malformed optional field leaves a valid station eligible. The stage applies no arbitrary station-name or bitrate cap.

## Catalog URL syntax and selection

`java.net.URI` parses the original text and validates percent escapes and overall URI syntax. The mapper requires absolute HTTP(S) with a server-based authority, a usable host, and a port in 1–65535 when explicitly supplied. Raw whitespace, ISO controls, backslashes, credentials and percent escapes in the authority are rejected. Raw text is checked before any parsed representation is used. Leading or trailing whitespace causes rejection. The same rules apply to both candidates and to favicons.

ASCII DNS names use STD3 label rules, a 253-character limit excluding an optional root dot, and the platform server-authority parser. The mapper accepts standard four-octet dotted-decimal IPv4 and bracketed IPv6. A dotted component inside an IPv6 literal must meet the same IPv4 rule. Shortened forms, leading zeroes, octal and hexadecimal IPv4 are rejected. IPv6 zone identifiers are also rejected. Internationalized hostnames undergo a round trip through `IDN` for validation. The round trip must preserve the hostname apart from case. This rejects inputs the platform would repair by substituting characters. ASCII Punycode is accepted as DNS label syntax. The supported Unicode host inventory may vary with platform IDN data. [Android URI API](https://developer.android.com/reference/java/net/URI) · [Android IDN API](https://developer.android.com/reference/java/net/IDN)

The result is the original string. Path segments, raw query text, repeated parameters, percent-escape spelling and fragments are preserved. Percent-encoded octets in path, query and fragment remain opaque during validation. No DNS, stream probing, HTTP requests or artwork requests occur at this boundary. Syntactic acceptance also applies to local addresses and HTTP catalog metadata. Future fetching must enforce its own trust, destination, DNS rebinding, redirect, playlist and cleartext policies before any connection. [Accepted security design](STAGE-1B.1.md)

## Country codes and English display names

Trim country codes, require two ASCII letters and fold ASCII case using `Locale.ROOT`. Validate against `Locale.getISOCountries()`. Unknown codes such as `ZZ` and exceptional `XK` are rejected. `Locale.ENGLISH` resolves the display name for both mappers. PL is Poland, DE is Germany, and US may have platform-specific English wording. Country identity is the code. Locale and CLDR data can change display names independently. The standalone country mapper reads the code from DTO `name` and disregards `stationCount` entirely. [Android Locale API](https://developer.android.com/reference/java/util/Locale)

Stage 1B.1 allowed the station's catalog country label and a code fallback. The explicit Stage 1B.4 contract adopts English platform names and the ISO inventory for both mappers. It also specifies locale-independent case normalization before tag deduplication. The approved UUID, URL priority, first-valid-record, and ordering policies continue to apply. [Original mapping contract](STAGE-1B.1.md)

## Tags and future filters

Split on commas, reject individual tags with ISO control characters, trim, discard empty labels and fold with `Locale.ROOT`. A set preserves the first accepted occurrence and eliminates duplicates. Internal whitespace, Unicode, diacritics and non-genre tags such as languages, decades and news labels survive. `rock` and `classic rock` remain distinct. The list expresses exact normalized labels for local filtering of previously loaded collections such as favorites and playback history.

Full-catalog genre discovery must pass the selected tag to Radio Browser using server-side tag parameters and apply result pagination. Filtering only one downloaded page would omit matching stations elsewhere in the catalog. Tag search, category UI, taxonomy and synonym matching are outside this stage. [Radio Browser advanced search](https://docs.radio-browser.info/#advanced-station-search)

## Batch diagnostics, ordering and cancellation

Both mappers validate records first and then deduplicate within that batch. The first valid canonical station UUID or country code wins. An invalid earlier record reserves no identifier. Later duplicates do not merge metadata. Distinct station IDs may share a name and a stream URL. Records retain their original ranking and ordering.

`originalCount` is the number of accepted records plus the decoder's structural and duplicate-field counts, the mapper's semantic rejection count, and its duplicate-record count. Each rejection contributes to one category. The result checks the invariant on construction. A genuinely empty response produces an empty successful result. A decoded nonempty response with no usable domain records fails with a sanitized `RadioBrowserMappingException`. Network and decoding failures remain on their respective boundaries.

Batch processing uses `Dispatchers.Default`, checks cancellation before processing, between records and before publication, and preserves `CancellationException`. Tag scanning also checks at 4,096-character intervals and before finishing. A synchronous platform URI or locale operation, or one tag's trim and case conversion, can complete before the next checkpoint. The mapper retains the input batch while building an immutable result list and a set of accepted identities. Tag processing uses a per-station ordered set and an immutable result list. There is no full intermediate split list. Memory use grows with the input and accepted results. The mapper does not mutate input DTOs or expose mutable working collections.

## Validation

### Build and dependency checks

The Windows build used Temurin 25.0.5.1+2, Gradle and Wrapper 9.9.3, AGP 9.5.3, Kotlin and Compose compiler 2.4.21, D8/R8 9.5.29, Compose BOM 2026.02.01, and Java/Kotlin JVM target 11. The Android SDK configuration is 24/37/37. Each Gradle command used `--no-build-cache`.

| Command | Result |
|---|---|
| `clean` | PASS |
| `assembleDebug` | PASS |
| `testDebugUnitTest` | PASS, 99 tests |
| `lintDebug` | PASS, 0 errors and the same 20 warnings as Stage 1B.3B |
| `assembleRelease` | PASS, `:app:minifyReleaseWithR8` executed |
| `bundleRelease` | PASS |
| `connectedDebugAndroidTest` | PASS, 23 tests on API 37 |

The R8 mapping header confirms 9.5.29 and API 24 as the minimum. The three parser `CheckResult` warnings remain visible. Exact warning messages and their counts match the baseline. Configuration, resolved components and artifact digests match Stage 1B.3B for the eight application and test compile/runtime classpaths and the separate build-tool and Kotlin compiler graphs. The debug and release merged manifests also match byte for byte. The existing OkHttp initializer is present and the automatic EmojiCompat initializer remains disabled. There is no dependency or licensing impact. [Baseline graph and manifest evidence](../audits/stage-1b3b/README.md)

### Deterministic test results

JUnit XML reports 78 existing JVM tests and 21 new tests, with zero failures, errors or skips. The new tests comprise 10 conversion and batch tests, four cancellation and ownership tests and seven shared platform tests. Android XML reports all 16 existing tests and the same seven platform tests, with zero failures, errors or skips. The shared fixtures exercise Unicode, internationalized hosts, IPv4/IPv6, malformed authorities, English country names, Turkish-default-locale behavior, URL fallback and domain model construction. The suite also maps synthetic payloads from the actual strict decoder and checks disjoint counts. No public catalog requests were used.

Test sources are `RadioBrowserMapperPlatformTest.kt` in `src/sharedTest`, and `RadioBrowserMapperTest.kt` and `RadioBrowserMappingCancellationTest.kt` in `src/test`. The JVM and instrumentation configurations already share the same source directory.

### Package footprint

| Artifact | Stage 1B.3B bytes | Stage 1B.4 bytes | Delta bytes | SHA-256 |
|---|---:|---:|---:|---|
| Debug APK | 12,658,684 | 12,675,126 | +16,442 | `e098c4a9e8a50d4ab46dd9564cf402c7f9d34e0f85da13d86c1d58336478bf6f` |
| Unsigned release APK | 1,538,903 | 1,555,327 | +16,424 | `7ac20091dd583230dafb7a5ce19cc9cabfa3b9dce4381634250c4bbbd98bc856` |
| Release AAB | 2,636,616 | 2,643,110 | +6,494 | `2656fe8dbb93e984652422caa530fc43236aab014a7381e3cbff871147b91cb1` |

### Startup privacy

The final debug APK was cold-launched on the existing API 37 emulator in read-only mode. Both trials used the debug APK identified in the package table. The first launch completed without an initialization crash and the app UID counters remained at zero. Its UI hierarchy did not verify the greeting and the default route used Ethernet without a matching Wi-Fi capture. The repeat trial produced a complete startup observation.

| Evidence | Confirmed repeat launch A2 | Idle control I1 |
|---|---|---|
| Observation window | 30.000 s | 30.026 s |
| Existing greeting | `Hello Android!` | n/a |
| App initialization crash | None observed | n/a |
| App UID additional receive/transmit bytes | 0 / 0 | n/a |
| Perfetto markers from the app process | 43 | n/a |
| App font-provider queries and app-to-Play Services Binder transactions | 0 / 0 | n/a |
| Device Wi-Fi IPv4 TCP/UDP packets | 91,997 | 1,300 |
| Device Radio Browser DNS queries and TLS SNI matches | 0 / 0 | 0 / 0 |

The repeat used the same AVD as the separate idle control, with Play Services enabled. The greeting was verified with the Android UI hierarchy. UID counters, app process and Binder trace, the crash buffer and device Wi-Fi DNS/TLS capture supplied the privacy evidence. Device background traffic had no app attribution within the observed window. The existing Startup markers for OkHttp, lifecycle and profile installer were present.

## Remaining verification and Stage 1B.5

API 24 runtime, independent F-Droid build and full Android network integration tests remain **NOT VERIFIED**. Future playback and artwork URL-fetching security is a separate open gate. Platform IDN and locale data can vary. Repository integration should compose the existing remote data source and the mappers, preserve failure and cancellation semantics, maintain pagination and verify all four operations with deterministic fixtures. Production UI, category discovery and resource fetching remain outside Stage 1B.4.

## Acceptance criteria

| Criterion | Status | Evidence |
|---|---|---|
| Station mapper implemented | PASS | DTO and decoder-to-domain tests |
| Country mapper implemented | PASS | Shared country resolution and country batch tests |
| Canonical UUID validation verified | PASS | Canonical, uppercase, malformed, nil and abbreviated fixtures |
| Station name validation verified | PASS | Blank, control and multilingual fixtures |
| Stream URL validation verified | PASS | Shared valid and malformed URL corpus |
| Resolved URL preference verified | PASS | Signed resolved URL kept |
| Fallback URL selection verified | PASS | Missing and invalid resolved URL fixtures |
| Favicon normalization verified | PASS | Valid and invalid optional favicon fixtures |
| Country-code policy verified | PASS | ISO inventory, uppercase ASCII, unknown and XK fixtures |
| English display-name resolution verified | PASS | Explicit English locale tested under a Turkish default |
| Tag normalization verified | PASS | Unicode, whitespace and control fixtures |
| Deterministic tag deduplication verified | PASS | Stable order of normalized tags |
| Tag representation suitable for future filtering | PASS | Exact labels preserve distinct meanings and non-genre tags |
| Bitrate normalization verified | PASS | Positive, zero, negative, missing and incompatible JSON values |
| Codec normalization verified | PASS | Trim, root case and invalid optional metadata fixtures |
| Existing domain model contracts preserved | PASS | Unchanged models and existing tests |
| Station deduplication verified | PASS | First valid canonical UUID wins |
| Country deduplication verified | PASS | First valid canonical country code wins |
| Original record ordering preserved | PASS | Station and country batch assertions |
| Decoder rejection counts preserved | PASS | Production decoder-to-mapper assertions |
| Mapping rejection counts verified | PASS | Mixed station and country pages |
| Batch counter invariants verified | PASS | Constructor invariant and successful batch assertions |
| Valid empty responses preserved | PASS | Station and country empty fixtures |
| Entirely invalid nonempty responses fail | PASS | Station and country failure fixtures |
| Cancellation preserved | PASS | Before mapping, between records and within a large tag |
| Main-safe mapping established | PASS | CPU dispatcher and distinct caller-thread test |
| Input DTOs remain immutable | PASS | Snapshot and mutated-source tests |
| No external resource retrieval | PASS | Platform syntax and locale APIs only |
| Sanitized mapping failures | PASS | Fixed message and no retained upstream diagnostic causes |
| New deterministic tests passed | PASS | Final JVM XML report |
| Existing tests passed | PASS | Final JVM and API 37 reports |
| Representative Android mapping tests passed | PASS | Shared corpus on API 37 |
| Debug build passed | PASS | Final Gradle assembleDebug result |
| Release build passed | PASS | Final Gradle assembleRelease result |
| AAB generation passed | PASS | Final Gradle bundleRelease result |
| R8 validation passed | PASS | Executed minifyReleaseWithR8 and mapping header |
| Zero Lint errors | PASS | Final Lint XML report |
| Startup privacy preserved | PASS | Final API 37 cold-launch observation |
| Existing dependencies and manifest preserved | PASS | Diff and binary comparison against Stage 1B.3B |
| Existing UI preserved | PASS | Unchanged source and greeting verified on API 37 |
| API 24 runtime | NOT VERIFIED | An appropriate runtime was unavailable |
| Independent F-Droid build | NOT VERIFIED | Independent verification is pending |
| Full Android network integration tests | NOT VERIFIED | Separate implementation stage |
| Playback and artwork URL-fetching security | NOT VERIFIED | Future fetch boundary |
