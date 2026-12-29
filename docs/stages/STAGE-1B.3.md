# Stage 1B.3 — DTO and serialization

## Status

**BLOCKED.** The work started from clean commit `720849a5131bfa101d03ca98410d9d1d8a4c1504` on `feature/architecture-foundation`. A pre-implementation probe confirmed that the approved Kotlin Serialization JSON 1.13.0 tree parser accepts malformed JSON with the required settings. The mandatory stop condition applies. This report is the only tracked change. The production transport, manifest, build configuration, models, existing tests and Compose UI remain at the baseline.

## Parser security gate

The probe ran on the approved Eclipse Temurin 25.0.5.1+2 with the same cached Kotlin Serialization JSON and Core JVM 1.13.0 and Kotlin stdlib 2.4.21 used by the app. The SHA-256 of the JSON JVM JAR was `389b0dd9b4b952db889c160a2478b1cbe54680804f5315756108389dbe9df251`, matching the accepted artifact. All inputs were synthetic. The probe recorded acceptance or exception type and omitted input from exception output. [Artifact audit](../audits/stage-1b2a5/artifact-integrity.tsv)

The probe used the following equivalent Kotlin configuration and invoked `parseToJsonElement` for each case.

```kotlin
@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
fun diagnosticParser() = kotlinx.serialization.json.Json {
    isLenient = false
    allowComments = false
    allowTrailingComma = false
    allowSpecialFloatingPointValues = false
    coerceInputValues = false
    exceptionsWithDebugInfo = false
    maxNestingDepth = 32
}
```

| Synthetic input or property | Outcome |
|---|---|
| Valid array of records and escaped line feed inside a string | Accepted |
| Unquoted object key | Rejected |
| A bare unknown token used as a value | **Accepted** |
| Bare `NaN` and `Infinity` as values | **Accepted** |
| Invalid numbers with leading zero or plus, such as `01` and `+1` | **Accepted** |
| Literal line feed and NUL inside a quoted string | **Accepted** |
| Comment between array tokens | Rejected |
| `[{"field":/*x*/1}]` | **Accepted** as a bare scalar token |
| Trailing comma, concatenated documents, trailing garbage and whitespace-only input | Rejected |
| 31 or 32 nested containers, including arrays nested under an unknown field | Accepted |
| 33 nested containers in the same fixtures | Rejected with `JsonDecodingException` |
| Repeated `stationuuid` and `url_resolved` keys | Last value wins for both |
| Malformed bare token followed by a valid value for the same key | Accepted, with the malformed value absent from the returned tree |

The nesting fixtures count the root as a container. For example, `"[".repeat(32) + "0" + "]".repeat(32)` passes and 33 nested arrays fail. The mixed fixture consists of a root array, a record object and nested arrays under an unknown field. Nesting overflow uses the same exception class as tested syntax errors. The class therefore provides no distinct nesting classification. No diagnostic message matching is needed to establish the blocker.

The exact-version tree reader uses the lenient token consumer for bare scalar values and writes each parsed value into a map by key. The string lexer fast path accepts literal control characters between quotes. A validation pass on the returned tree cannot recover shadowed values or distinguish an unescaped line feed from a correctly escaped line feed. Strict primitive extraction on its own cannot enforce valid input JSON. [Tagged tree reader](https://github.com/Kotlin/kotlinx.serialization/blob/v1.13.0/formats/json/commonMain/src/kotlinx/serialization/json/internal/JsonTreeReader.kt) · [Tagged string lexer](https://github.com/Kotlin/kotlinx.serialization/blob/v1.13.0/formats/json/commonMain/src/kotlinx/serialization/json/internal/lexer/StringJsonLexer.kt) · [RFC 8259 numbers and strings](https://www.rfc-editor.org/rfc/rfc8259.html#section-6)

## Pending implementation contract

The following describes the approved design for a resumed stage.

- `RadioBrowserStationDto` will carry nullable strings for `stationuuid`, `name`, `url`, `url_resolved`, `favicon`, `country`, `countrycode`, `tags` and `codec`, and nullable `Int` for `bitrate`. `RadioBrowserCountryDto` will carry `name: String?` for the country code and `stationcount: Int?`. The upstream example quotes `stationcount`. Under the approved primitive type rule, this representation yields `null`. [Station fields](https://docs.radio-browser.info/#station) · [Country-code contract](https://docs.radio-browser.info/#list-of-country-codes)
- The decoder plan uses a reporting UTF-8 decoder, allows one initial UTF-8 BOM and enforces 4 MiB station and 1 MiB country-code limits at the byte boundary. The raw bytes, decoded text, tree and DTO batch can coexist during conversion. The byte limit does not bound total heap usage to the same number. CPU work belongs on `Dispatchers.Default`, with cancellation checks before parsing, during record iteration and before returning. Synchronous library parsing may complete before observing cancellation. The 15-second deadline continues to cover transport.
- `DecodedBatch<T>` will carry typed records and the original and rejected element counts. An empty array succeeds. Mixed arrays preserve object order and count skipped non-objects. Nonempty arrays lacking any object fail. Typed extraction preserves incomplete records and valid field values for Stage 1B.4. Diagnostic failures use fixed messages and omit parser exceptions that can retain response data.

| Planned suspending operation | Path | Approved parameters |
|---|---|---|
| `getPopularStations(limit: Int, offset: Int): DecodedBatch<RadioBrowserStationDto>` | `/json/stations/search` | `order=clickcount`, `reverse=true`, `hidebroken=true`, `limit`, `offset` |
| `searchStations(query: String, limit: Int, offset: Int): DecodedBatch<RadioBrowserStationDto>` | `/json/stations/search` | Trimmed `name`, `nameExact=false`, `order=name`, `reverse=false`, `hidebroken=true`, `limit`, `offset` |
| `getStationsByCountry(countryCode: String, limit: Int, offset: Int): DecodedBatch<RadioBrowserStationDto>` | `/json/stations/search` | `countrycode`, `order=name`, `reverse=false`, `hidebroken=true`, `limit`, `offset` |
| `getCountries(): DecodedBatch<RadioBrowserCountryDto>` | `/json/countrycodes` | `order=name`, `reverse=false`, `hidebroken=true`, `limit=1000`, `offset=0` |

The explicit `reverse=false` for name ordering comes from Stage 1B.1. The official country-code endpoint documents ordering, reverse ordering, filtering, limit and offset. The data source will validate positive limits, nonnegative offsets and uppercase ASCII country codes. A blank trimmed query returns an empty batch after pagination validation. [Approved endpoint plan](STAGE-1B.1.md) · [Radio Browser API reference](https://docs.radio-browser.info/)

## Validation and acceptance

The JVM parser probe was executed twice, with the second execution including the depth-33 cases. New repository unit tests added or run in this stage: **0**. Gradle builds, the baseline test suite, Lint, instrumentation, R8, package size measurements and the API 37 cold-start validation were not performed after the required stop. The optional live probe was not run. Earlier results still belong to Stage 1B.2B.

| Criterion | Status |
|---|---|
| Required strict JSON behavior in the approved parser | FAIL |
| Station DTO implemented | BLOCKED |
| Country-code DTO implemented | BLOCKED |
| Strict UTF-8 decoding verified | NOT VERIFIED |
| Decoder input-size limits enforced | BLOCKED |
| JSON root validation implemented | BLOCKED |
| Explicit nesting-depth limit verified | PASS — library probe only |
| Strict primitive type extraction implemented | BLOCKED |
| Duplicate-key behavior documented | PASS — library probe |
| Invalid record handling implemented | BLOCKED |
| Empty successful array preserved | NOT VERIFIED for a data source |
| Structural rejection counters verified | NOT VERIFIED |
| Remote data source implemented | BLOCKED |
| Endpoint contracts verified | NOT VERIFIED in implementation tests |
| Pagination validation verified | NOT VERIFIED |
| Blank search causes no network request | NOT VERIFIED |
| Decoding remains main-safe | NOT VERIFIED |
| Cancellation preserved | NOT VERIFIED for decoding and the new data source |
| Network failures preserved | NOT VERIFIED for the new data source |
| Decoding failures distinguishable | BLOCKED |
| Sensitive response data excluded from diagnostics | NOT VERIFIED for the stage implementation |
| New deterministic tests passed | BLOCKED |
| All existing tests passed | NOT VERIFIED in this stage |
| Debug build passed | NOT VERIFIED in this stage |
| Release build passed | NOT VERIFIED in this stage |
| AAB generation passed | NOT VERIFIED in this stage |
| Zero Lint errors | NOT VERIFIED in this stage |
| Existing startup privacy preserved | NOT VERIFIED by a new runtime measurement. Configuration unchanged. |
| No new dependencies | PASS |
| Existing domain models preserved | PASS |
| Existing UI preserved | PASS — source unchanged |
| Real Android network integration | NOT VERIFIED |
| API 24 runtime | NOT VERIFIED |
| Independent F-Droid build | NOT VERIFIED |

## Decision needed before resuming

Changing the approved parsing approach or dependency requires owner approval. Evaluate a strict parser or validation mechanism that rejects malformed source documents before any malformed spelling or overwritten property is lost. Verify it against these synthetic fixtures and the approved depth and memory bounds. Keep Stage 1B.4 pending until Stage 1B.3 has a verified decoding boundary. The current GPL-3.0-only project and third-party license inventory remain unchanged.
