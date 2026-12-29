# Stage 1B.3A — Strict JSON parser evaluation

## Executive summary

**Status: PASS for the evaluated streaming approach.** The evaluation started from clean commit `8f7da982101e3c71862f8cb9592231700c4cf828` on `feature/architecture-foundation`. The recommended candidate is **Gson 2.15.0** using `JsonReader` with `Strictness.STRICT`, a nesting limit of 32 and explicit reading of every name and value. The recommendation excludes the parser's native `skipValue()` for untrusted input. The original project contains the audit only. [Test method and reproducible fixtures](../audits/stage-1b3a/README.md)

The approved Kotlin Serialization JSON 1.13.0 tree parser again accepted invalid bare tokens, special floating-point literals and unescaped controls with strict settings. Its result also loses earlier values at duplicate keys. On the exact Gson binary, the specified token traversal rejected these cases and the rest of the malformed corpus before discarding any value. [Kotlin baseline results](../audits/stage-1b3a/kotlin-tree-baseline.txt) · [Gson corpus](../audits/stage-1b3a/jvm-corpus.txt)

## Candidate selection and comparison

Gson 2.15.0 was the stable release in both the upstream release list and Maven metadata on 2026-12-05. It exposes the required strictness and nesting APIs, permits direct token extraction and documents Android API 24 as the minimum. The bytecode audit found Java 8 base classes in both new artifacts and Java 9 module descriptors in their multi-release entries. The standalone reader probe ran with only the Gson JAR on the application classpath. The app builds used Kotlin to call the same public APIs at JVM target 11. The diagnostic path uses neither reflection-based binding nor compiler code generation. [Gson release](https://github.com/google/gson/releases/tag/gson-parent-2.15.0) · [Maven Central coordinates](https://central.sonatype.com/artifact/com.google.code.gson/gson/2.15.0) · [Tagged platform requirements](https://github.com/google/gson/blob/gson-parent-2.15.0/README.md)

| Candidate | Grammar, unknowns, duplicates and limits | Compatibility, footprint and recommendation |
|---|---|---|
| Gson `com.google.code.gson:gson:2.15.0` | Executable corpus passed with validating traversal. Native `skipValue()` can accept malformed quoted input and is excluded. Streaming exposes duplicates. Depth 32 is enforced by the library. | Apache-2.0. Two new artifacts, a 316,396-byte Gson JAR and a 20,252-byte annotations JAR. Java 8 base bytecode, API 24 documented, API 37 and D8/R8 evaluated in the isolated app. No mandatory reflection, code generation or Play Services. Recommended with the stated traversal. |
| Jackson Core `com.fasterxml.jackson.core:jackson-core:2.23.0` | Documented strict token APIs and configurable `StreamReadConstraints`, including depth. Optional duplicate detection has memory cost for names. Unknown-field and skip behavior not executed here. | Apache-2.0 and Java 8 baseline for 2.x. The exact POM has no direct dependencies. Upstream documents API 26 minimum for contemporary Core lines. No reflection needed in the streaming API. Docs-only comparison. API 24, API 37 and R8 unverified here. |
| Moshi `com.squareup.moshi:moshi:1.15.2` | Streaming reader with lenient mode disabled by default. Published source has a fixed stack bound of 256 slots, including the document scope. No public setting for 32 was found. Unknown-field and duplicate behavior not executed here. | Apache-2.0. POM requests Okio JVM 3.7.0 and Kotlin stdlib JDK8 1.8.21. This would require verifying the actual resolution against Okio 3.18.1. No binding adapter is required for direct reading. Exact API 24 runtime and R8 unverified. Docs and source only. |
| Kotlin Serialization JSON JVM 1.13.0 | Executable tree probe accepted invalid syntax and retained the last duplicate value. Nesting passes at 32 and fails at 33. A tree retains the full document. | Apache-2.0, already integrated. No newer stable JSON JVM release appeared in Maven metadata. No verified replacement strict token path within this library was identified. Retention as the catalog parser is unsuitable. |

Jackson Core exposes additional configurable document, name, string and number constraints. Its published security history includes Reader-based name-length enforcement and async document-length fixes. Keeping this candidate would require an API 24 compatibility determination beyond the supported minimum published by upstream. Moshi's token traversal would require an additional application depth policy. Neither alternative received a candidate app build or a corpus pass/fail assignment. None of the reviewed standalone streaming artifacts declares Google Play Services. [Jackson Core requirements and constraints](https://github.com/FasterXML/jackson-core) · [Jackson Core reader advisory](https://github.com/FasterXML/jackson-core/security/advisories/GHSA-649p-m576-vr99) · [Moshi 1.15.2 POM](https://central.sonatype.com/artifact/com.squareup.moshi/moshi/1.15.2) · [Moshi changelog](https://github.com/square/moshi/blob/master/CHANGELOG.md) · [Kotlin Serialization releases](https://github.com/Kotlin/kotlinx.serialization/releases)

## Strictness, Unicode and depth

The standalone Gson probe has 126 checks. Invalid cases include unknown tokens, `NaN` and both infinities, leading zero or plus, malformed decimal and exponent forms, literal controls including LF, CR and NUL, malformed escapes, comments, incomplete or concatenated documents, malformed values under unknown fields and in rejected shapes, and malformed duplicate occurrences in both orders. Valid cases include station and country-code arrays, `[]`, nested unknown values, Unicode and escaped controls, primitive tokens and decimal and exponent syntax. The traversal explicitly checks `END_DOCUMENT`.

The tagged implementation's `nextQuotedValue` checks literal controls. `skipQuotedValue` does not perform that check. The corpus demonstrated that native skipping accepts an unescaped line feed in a nested unknown string. For valid discard behavior, traverse unknown objects with `nextName()`, arrays with `beginArray()` and `endArray()`, and strings with `nextString()`, reading all nested values. Traverse values in structurally rejected records the same way. This uses the library tokenizer and does not add a lexical parser. [Gson 2.15.0 reader source](https://github.com/google/gson/blob/gson-parent-2.15.0/gson/src/main/java/com/google/gson/stream/JsonReader.java)

`setNestingLimit(32)` counts open arrays and objects, including the root and excluding the document frame. Depth 31 and 32 passed, depth 33 failed, and a depth-30,000 fixture was rejected early. The corpus tested arrays, objects, mixed containers, unknown fields and discarded records in the validating path. Native skip also failed at the same nesting boundary. The syntax observation about native skip therefore concerns quoted data validation, while depth enforcement remained active.

The proposed boundary checks byte size and streams through a UTF-8 decoder configured to report invalid input. It rejects invalid continuation bytes, overlong and truncated encodings, encoded surrogate code points and out-of-range code points. A single initial UTF-8 BOM is accepted by the reader. A second BOM or a BOM outside a string elsewhere is rejected. Supplementary characters survive direct UTF-8 and paired escapes. Gson 2.15.0 also rejects escaped unpaired UTF-16 surrogates through its strict string reader. RFC 8259 permits their escape syntax and warns about interoperability. Adopt rejection as a Unicode interoperability policy and expose a fixed syntax-or-Unicode failure when the reader offers no typed distinction. [RFC 8259 character encoding and Unicode](https://www.rfc-editor.org/rfc/rfc8259.html#section-8)

## Duplicates and primitive extraction

The streaming reader exposes every occurrence of a property. A fixed mask per record detects repeats of known names, including equal names written with escapes. The probe covered repeats of `stationuuid`, `url`, `url_resolved`, `name`, `bitrate`, unknown names and nested unknown names. A malformed occurrence still rejects the document.

| Policy | Consequence |
|---|---|
| Reject an affected record after reading all occurrences | Keeps the rest of a valid page and avoids choosing an ambiguous value. A fixed mask bounds tracking memory. Recommended. |
| Reject the whole document for a repeated known field | Also avoids ambiguity, with wider impact on availability for otherwise valid records. |
| Accept the last occurrence after strict consumption | Preserves more records but allows an earlier identity or URL to be replaced. |

Unknown names are never collected in a set. Read and validate all occurrences and discard the unknown values. Use `peek()` before all extraction. Read a string only from `STRING`. Read an integer only from `NUMBER`, preserve its lexeme using `nextString()`, and use a strict base-ten signed `Int` conversion. Return null for overflow, quoted integers, Booleans, decimals including `1.0`, and exponent forms including `1e2`. Preserve negative integers and zero at this boundary. In the probe, `nextInt()` accepted a quoted number and integral decimal and exponent forms, and `nextString()` accepted a number. The token and lexical checks eliminate those coercions. Unexpected token types are fully consumed and later fields remain readable.

## Resource and diagnostics policy

The byte guard precedes decoding and applies 4 MiB to stations and 1 MiB to country codes. The corpus exercised one byte below each cap, the exact cap and one byte above it with a large unknown string. The first two were accepted and the oversized inputs were rejected. A malformed string near the end of each exact-cap fixture was rejected. A 50,000-record synthetic array exercised per-record traversal and interruption at a record boundary.

Streaming still holds the original ByteArray from the transport, the decoder and reader buffers, the largest current token and the resulting DTO list. Checking discarded strings with `nextString()` can allocate a string up to the input bound plus temporary storage. Complete tree parsing additionally holds the decoded document and its tree while building DTOs. This comparison is based on representations and fixture behavior. No peak heap measurement was performed. Gson also rejects numeric tokens that reach its 1,024-character read buffer boundary. The corpus accepted 1,023 digits and rejected 1,024. Document this parser limit for remote input. [RFC 8259 parser limits](https://www.rfc-editor.org/rfc/rfc8259.html#section-9)

The production decoder should check cancellation before work and at record boundaries on a CPU dispatcher. A single blocking read or large token may finish before a cancellation check. Report sanitized failure categories and aggregate record diagnostics. Gson exceptions may contain property names, path fragments or values. Do not retain the exception as a public cause or log its message. Keep strict transport timeouts and the existing no-startup-network policy outside the decoder.

## Security and licensing

On 2026-12-05 the official tag, Maven artifacts and the Gson and Error Prone advisory pages were reviewed. OSV returned no indexed matches for Gson 2.15.0, Error Prone Annotations 2.50.0 and retained Kotlin Serialization Core, Core JVM and BOM 1.7.3. CVE-2022-25647 affects Gson releases before 2.8.9 and concerns Java object serialization internals. The proposed path reads only JSON tokens and does not use Java object deserialization or reflective binding. Deep recursion and malformed input were assessed with the explicit depth and byte bounds and the corpus. Native skip's validation gap is a real limitation of the exact selected artifact. The recommendation requires the checked traversal demonstrated above. The review found no other material blocker for this scoped use. Database coverage is limited. [Gson advisories](https://github.com/google/gson/security/advisories) · [NVD](https://nvd.nist.gov/vuln/detail/CVE-2022-25647) · [Upstream CVE fix](https://github.com/google/gson/pull/1991) · [Error Prone advisories](https://github.com/google/error-prone/security/advisories) · [Exact OSV queries](../audits/stage-1b3a/osv-results.txt)

Binary and matching source ZIPs for both new components matched Maven Central's SHA-256 files. Their POMs and upstream license files identify Apache-2.0. The archive scan found no standalone NOTICE or LICENSE entry. Original copyright headers are present in the published source archives. A shared, byte-identical upstream license copy and credit inventory are retained. The candidate dependencies are acceptable for a GPL-3.0-only project under the applicable attribution and redistribution terms. F-Droid build and inclusion remain independently unverified. [Artifact integrity](../audits/stage-1b3a/artifact-integrity.tsv) · [License and credits](../licenses/stage-1b3a/README.md) · [F-Droid policy](https://f-droid.org/docs/Inclusion_Policy/)

## Dependency graph and Android compatibility

The isolated version catalog replaced the direct Kotlin Serialization JSON declaration with Gson. JSON root and JVM artifacts disappeared in every evaluated application graph. AndroidX SavedState 1.3.2 and Lifecycle ViewModel SavedState Android 2.9.4 still request Kotlin Serialization Core. Core, Core JVM and its BOM fell from 1.13.0 back to the transitive 1.7.3 selection without exclusions or forced versions. This selection change requires owner review. The previous toolchain and application baseline before direct JSON integration used Core 1.7.3. The exact candidate binary matches the publisher's SHA-256. OkHttp 5.5.1, Okio 3.18.1, Kotlin stdlib 2.4.21 and build-tool graphs are unchanged. Gson adds Error Prone Annotations 2.50.0 as its only runtime transitive addition. The isolated runtime graph contains no proprietary SDK, analytics, ads, mandatory Google Play Services or Error Prone compiler integration. [Compared classpaths](../audits/stage-1b3a/graph-comparison.txt)

The audited parser path uses ordinary Android-supported reader, charset, string and primitive APIs. No additional desugaring configuration was added. The module descriptor is a JVM packaging entry and the app uses the base classes. Android API 24 is documented for Gson 2.15.0. Only an installed API 37 image was available for execution, so **API 24 runtime is NOT VERIFIED**. [Tagged Gson requirements](https://github.com/google/gson/blob/gson-parent-2.15.0/README.md#requirements)

## Isolated builds and startup privacy

The approved Kotlin and Compose compiler 2.4.21, Gradle 9.9.3, Temurin 25.0.5.1+2, AGP 9.5.3, R8 9.5.29, Compose BOM, JVM target 11 and SDK 24/37/37 were retained in the isolated build. Both diagnostic suites compiled the same source corpus. The one JUnit test in each suite executed all 126 assertions on its respective runtime. The temporary Kotlin greeting function calls the strict streaming path on a fixed local string, making it reachable in the debug APK, release APK and AAB.

| Gradle target with `--no-build-cache` | Actual result |
|---|---|
| `assembleDebug` | PASS |
| `testDebugUnitTest` | PASS, 50/50 including 49 existing tests |
| `lintDebug` | PASS, zero errors and the 17 baseline warnings |
| `assembleRelease` | PASS, `minifyReleaseWithR8` executed |
| `bundleRelease` | PASS |
| `connectedDebugAndroidTest` | PASS, 2/2 on API 37 including the existing test |

Two CheckResult warnings in the initial diagnostic tests concerned a discarded `nextName()` result. The probe now checks the returned name and the final Lint run returned to 17 warnings. The diagnostic corpus passed on JVM and Android again. D8 and R8 processed the candidate. All three packages contain the Gson reader and its reachable probe. [Build and test evidence](../audits/stage-1b3a/build-validation.txt)

| Package | Stage 1B.2B reference | Isolated candidate |
|---|---:|---:|
| Debug APK | 12,665,021 B | 12,642,242 B |
| Release APK | 1,440,583 B | 1,538,907 B |
| Release AAB | 2,536,061 B | 2,628,222 B |

These are package sizes for different reachability conditions. The candidate invokes Gson in the greeting and removes the direct Kotlin JSON artifact. The baseline uses neither a live JSON decoder nor a reachability probe. The difference is not an estimate of equal-work parser size.

Merged debug and release manifests exactly match the baseline. Permissions, exported components, providers, other Startup initializers and default TLS and cleartext policy stayed intact. The EmojiCompat initializer remains absent and the OkHttp initializer remains present. Parser construction and token consumption involve only the supplied local reader.

The candidate displayed the existing greeting in both fresh API 37 launches. Each 30-second window had 0 received and 0 sent bytes billed to the app UID. The active Wi-Fi captures showed no Radio Browser DNS queries or TLS server names. The app markers contained no font-provider query or app-to-Play Services Binder transaction. No app crash appeared. An idle control showed separate font-related system activity. These observations cover the measured windows. [Manifest comparison](../audits/stage-1b3a/manifests.txt) · [Cold-start and idle observations](../audits/stage-1b3a/startup-validation.tsv)

## Radio Browser country count

The official reference quotes `stationcount` in the `/json/countrycodes` example. The current upstream source revision `bcf5a51fe1839361bc00b5d842d1fecaeacc06a4` returns `Vec<ExtraInfo>` from that handler and serializes it through `serde_json`. The model declares `stationcount: u32`, which serializes as a number. No public catalog was called. Retain the approved optional `Int` field if it is included in Stage 1B.3B. Accept an integer JSON number in range. A quoted or out-of-range value yields null. Country mapping must remain independent of this count. Introducing a quoted-number exception or omitting the field would change the previous DTO contract and needs a separate owner decision. [Official API example](https://docs.radio-browser.info/#list-of-country-codes) · [Pinned countrycodes handler](https://gitlab.com/radiobrowser/radiobrowser-api-rust/-/blob/bcf5a51fe1839361bc00b5d842d1fecaeacc06a4/src/api_axum/countrycodes.rs) · [Pinned response model](https://gitlab.com/radiobrowser/radiobrowser-api-rust/-/blob/bcf5a51fe1839361bc00b5d842d1fecaeacc06a4/src/db/models/extra_info.rs)

## Acceptance criteria

| Criterion | Status | Evidence |
|---|---|---|
| Stage 1B.3 failures reproduced | PASS | Exact Kotlin JSON baseline rerun. |
| Exact candidate version verified | PASS | Upstream tag, Maven metadata and binary and source hashes. |
| Strict malformed JSON corpus passed | PASS | Validating token traversal on JVM and API 37. |
| Valid JSON corpus passed | PASS | Synthetic document and Unicode controls. |
| Malformed unknown values rejected | PASS | Validating traversal, with the native skip counterexample recorded. |
| Malformed overwritten values rejected | PASS | Both duplicate orders plus unknown duplicates. |
| Complete document consumption verified | PASS | Explicit `END_DOCUMENT`, concatenated and trailing inputs tested. |
| Explicit nesting limit verified | PASS | Depth 31 and 32 passed, depth 33 failed, root included. |
| Nesting limit effective for skipped values | PASS | Checked with both native skip and validating traversal. Native skip has a separate syntax limitation. |
| Strict UTF-8 boundary verified | PASS | Reporting charset reader and BOM fixtures. |
| Primitive token extraction verified | PASS | Type gates and lexical integer conversion. |
| Duplicate-property behavior documented | PASS | Bounded known-name mask and policy comparison. |
| Resource bounds established | PASS | Exact byte limits, depth and large malformed and valid fixtures. Peak heap not measured. |
| Security review passed | PASS | Reviewed advisories, exact OSV queries and usage-bound mitigation for native skip. |
| Artifact-level FLOSS licensing verified | PASS | POMs, checksums, source archives and upstream attribution. |
| GPL-3.0-only compatibility established | PASS | Apache-2.0 and matching notices. |
| Dependency graph impact documented | PASS | JSON removal, retained Core 1.7.3 and two new artifacts. |
| No proprietary runtime SDKs | PASS | Artifact and resolved graph review. |
| No mandatory Google Play Services | PASS | Resolved graph and reachable parser use only local APIs. |
| Android compatibility evidence reviewed | PASS | Exact-version requirements, bytecode, builds and API 37 execution. |
| Isolated build passed | PASS | All six required commands. |
| Existing tests preserved | PASS | 49 existing JVM and 1 existing instrumentation test passed. |
| R8 validation passed | PASS | R8 ran with a reachable reader and packaged the probe. |
| Zero new Lint errors | PASS | Final build had zero errors and the original 17 warnings. |
| No startup privacy regression observed | PASS | Two API 37 cold starts with Wi-Fi capture and UID and Binder evidence. |
| Production configuration unchanged | PASS | Main diff contains documentation and synthetic evidence only. |
| Recommended candidate identified | PASS | Gson 2.15.0 and checked streaming traversal. |
| API 24 runtime | NOT VERIFIED | Only the API 37 image was installed. |
| Independent F-Droid build | NOT VERIFIED | Isolated same-host builds only. |

## Recommendation for Stage 1B.3B

Approve the version-catalog replacement and its exact graph changes before integration. Approve checked token traversal for unknown values and rejected structures, record-level rejection for duplicate known properties, rejection of escaped unpaired surrogates as a Unicode interoperability policy, and the numeric-only optional `stationcount` policy. Preserve the existing transport caps and startup configuration. Reuse the synthetic malformed corpus as regression coverage for the production decoder and continue to keep domain normalization and URL policy in Stage 1B.4.
