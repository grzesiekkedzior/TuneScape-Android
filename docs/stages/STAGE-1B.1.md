# Stage 1B.1 — Radio Browser API Research and Dependency Audit

## Executive summary

Use the Radio Browser JSON API over HTTPS, discover mirrors through DNS, and use the advanced station search endpoint for all three paginated station queries. Use the country-code endpoint for country discovery. Keep the existing application models and repository contract. The proposed stack is OkHttp 5.1.0, Kotlin Serialization JSON 1.7.3 using its JSON tree API, the existing Kotlin Coroutines 1.9.0, and JUnit 4.13.2 with MockWebServer 5.1.0 for local HTTP tests. The dependency proposals require owner approval and a resolved artifact and notice audit before integration.

The project baseline is one Android app module with minSdk 24, compileSdk and targetSdk 37, Java source and target 11, Kotlin/Compose plugin 2.2.10, AGP 9.5.3, Gradle 9.6.0, and a Java 25 Gradle daemon. The checked-in release dependency report records Kotlin stdlib 2.2.10, Coroutines 1.9.0, and Serialization Core 1.7.3. Stage 1B.1 changes documentation only. [Architecture](../ARCHITECTURE.md) · [Stage 1A](STAGE-1A.md) · [Release dependency report](../dependencies-release.txt) · [Third-party licenses](../../THIRD_PARTY_LICENSES.md)

## Radio Browser API findings

- **Documented.** `api.radio-browser.info` is the project entry point. Query a discovered server over HTTPS, using its hostname. The project asks clients to send a descriptive User-Agent of the form app name and version. The reference documents GET query parameters and also describes form and JSON POST parameters. Use read-only GET requests for discovery. The required responses are JSON arrays. Other documented routes include the general station list, station filters and UUID lookups, `/json/stations/topclick`, `/json/stations/topvote`, `/json/countries`, `/json/checks`, mirror information, and `/json/url/{stationuuid}` for click reporting. The API also supports other formats on selected routes. [API guide][rb-guide] · [API reference][rb-ref]
- **Documented.** Advanced name matching is by substring when `nameExact=false`. Available fields include name, country, country code, state, language, tags, codec and bitrate bounds, with exact-match switches for selected text fields, plus geography, extended metadata and HTTPS filters. It supports ordering by name, votes, click count or trend among other keys, `reverse`, `hidebroken`, `limit`, and `offset`. Click count covers the last 24 hours. Click trend measures the difference between recent daily counts. Votes are a separate signal. The dedicated top-click route documents a limit and `hidebroken`, and its table does not list an explicit offset parameter. [Advanced search][rb-search] · [Stations by clicks][rb-top] · [Station fields][rb-station]
- **Documented.** `stationuuid` identifies the same catalog record across mirrors. Legacy numeric IDs are mirror-local, and a change UUID identifies a revision. The original `url` is submitted by the station contributor. `url_resolved` is the result of the service's playlist or redirect resolution. Health fields include `lastcheckok` (0 or 1, aggregated across probes), `lastchecktime_iso8601`, `lastcheckoktime_iso8601`, `lastlocalchecktime_iso8601` and `ssl_error`. Probe time, geography and the device's network can affect actual playback. [API guide][rb-guide] · [Station fields][rb-station] · [Service FAQ][rb-faq]
- **Documentation gap.** The reference gives successful shapes and examples. It provides no general error schema, stability guarantee for ranking or offset snapshots, published quota or availability SLA in the reviewed pages. Use HTTP status and the expected payload shape, and treat any message from a server as untrusted. A live read-only sample was attempted, but the environment could not resolve the mirror. Live response shapes, error statuses and mirror reachability were therefore not independently sampled. [API reference][rb-ref]

## Endpoint and parameter matrix

All rows use `GET https://{discovered-host}`, `Accept: application/json` and `User-Agent: TuneScape/<app-version>`. Parameters shown below are the proposed client policy using documented keys.

| Repository operation | Path | Query parameters | Result |
|---|---|---|---|
| `getPopularStations(limit, offset)` | `/json/stations/search` | `order=clickcount&reverse=true&hidebroken=true&limit={limit}&offset={offset}` | Station array in descending recent-click order. |
| `searchStations(query, limit, offset)` | `/json/stations/search` | `name={trimmed-query}&nameExact=false&order=name&reverse=false&hidebroken=true&limit={limit}&offset={offset}` | Station-name substring search. Encode the query as one UTF-8 parameter with the URL builder. No local tag search or assumed accent/case rules. |
| `getStationsByCountry(country, limit, offset)` | `/json/stations/search` | `countrycode={country.code}&order=name&reverse=false&hidebroken=true&limit={limit}&offset={offset}` | Station array filtered by two-letter country code. |
| `getCountries()` | `/json/countrycodes` | `order=name&reverse=false&hidebroken=true&limit=1000&offset=0` | Code array ordered by code. The documented `name` field here contains the code. A 1,000-row cap exceeds the space of two-letter ASCII codes. |

`/json/countries` supplies country names, but its documented example does not give a code to join on. Use the code endpoint and derive a display name from the code locally, without a second catalog call. The API accepts a zero limit in its documentation. The repository contract is stricter and requires `limit > 0` and `offset >= 0`. Preserve the defaults of 50 and 0, pass pagination to the server, and do not fetch replacement pages when local validation removes entries. Ordering and contents can change between requests and mirrors, including ties. Offset paging therefore permits repeated or missed records and a mapped page can be shorter than its requested size. [Advanced search][rb-search] · [Country codes][rb-codes] · [Country names][rb-countries]

## Server discovery and reliability

Radio Browser documents an A/AAAA lookup of `all.api.radio-browser.info` with reverse lookup to obtain mirror names, or an SRV lookup of `_api._tcp.radio-browser.info`. It recommends shuffling the discovered list and trying the next server after failure. [API guide][rb-guide]

1. Use A/AAAA plus best-effort reverse resolution on API 24 and later. Resolve with the system resolver, deduplicate hostnames, and normalize DNS casing and its optional trailing dot. Accept only valid DNS names strictly under `.api.radio-browser.info` for the public network. Discard IP literals, unresolved PTRs and foreign names. Connect to the hostname with normal A/AAAA resolution, SNI, platform CA trust and hostname verification. A DNS result identifies a candidate, while TLS authenticates the connection. SRV is an alternative if needed later. Android's generic asynchronous DNS API was added in API 29, so it cannot be the only discovery path. [Android networking][android-net] · [InetAddress][inet]
2. Keep the last shuffled, deduplicated list in memory for an initial 10 minutes, measured with a monotonic clock. Share a single refresh between concurrent callers and pick a random starting mirror for a new list. Use each selected hostname once per logical request. Reuse an unexpired list after a host-specific DNS failure. If discovery yields no viable host and no fresh list exists, report discovery failure. A subsequent operation may refresh again. No hardcoded IPs, permanent mirror, background polling, or extra health requests. Validate that the DNS-to-hostname path works on API 24 and common resolvers before shipping.
3. Use a proposed 15-second end-to-end budget including discovery, attempts, body reads and parsing. Give discovery at most 3 seconds. Set a 3-second connect timeout, a 4-second read inactivity timeout, and a total call timeout of at most 6 seconds per mirror, clamped to the remaining budget. Try at most three distinct mirrors, including the first attempt. Use one client call per mirror and disable automatic connection retries and redirects. Multiple addresses can resolve for a hostname. Do not rely on every address being attempted. Budget and caps are starting values to verify in 1B.2 and 1C.
4. Fail over for hostname DNS failure on a selected mirror, connection refusal/reset, connect/read/call timeout, or transient HTTP 408, 500, 502, 503 or 504 on a read-only GET. Respect a valid `Retry-After` on 503: wait only if it fits the remaining budget, otherwise return the temporary failure. Report 429 to the caller with any retry hint and avoid switching mirrors to evade rate limiting. Treat other HTTP errors, unexpected redirects, trust or hostname failures, and invalid payloads as terminal for the current operation. If disconnection is known, stop instead of probing mirrors. End on budget or attempt exhaustion and retain a bounded, sanitized failure classification. Perform no retries after cancellation.
5. Run legacy blocking DNS on a small bounded off-main worker pool, with one active discovery refresh and no unbounded queue. Stop awaiting on cancellation or deadline. Android's blocking DNS may finish later, so cap outstanding workers and discard late results from an expired refresh. Bridge OkHttp's asynchronous call to a cancellable suspension and invoke `Call.cancel()` even when cancellation races with a callback or body read. Keep response ownership in the transport, close it on every path including cancellation races, and run bounded decoding and mapping off main with cancellation checks between records. Preserve caller `CancellationException`; treat an internally expired operation deadline as a timeout only when the caller is still active. [OkHttp 5.1.0 documentation][ok-readme] · [Kotlin cancellation][cancellation]

## Dependency comparison and recommended versions

| Area | Preferred candidate | Alternative and trade-off |
|---|---|---|
| HTTP | `com.squareup.okhttp3:okhttp:5.1.0` (runtime). Android variant, connection reuse, URL encoding, per-call deadlines, cancellation and loopback testing. The tagged README declares API 21+ and Java 8+. | Android `HttpsURLConnection` is available on API 24 with platform TLS and no Maven dependency. Blocking work, cancellation during response reads and an overall deadline would require more application code and device-specific tests. [Platform HTTP][android-http] · [Tagged OkHttp README][ok-readme] |
| JSON | `org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3` (runtime, JSON tree API). Matches Core already present at 1.7.3, runs in host tests, and supports strict parsing with per-record type checks. Explicit field extraction into plain DTOs requires no compiler plugin. | Android `org.json` is available on API 24 and comes with the OS. Its null sentinel and optional accessor coercion need careful handling. Plain JVM tests do not exercise Android's production implementation without an alternate runtime or instrumentation. [Android JSON][android-json] · [Serialization release][json-release] · [Published JSON metadata][json-pom] |
| Test framework | Existing `junit:junit:4.13.2` (test only). Enough to test DTO mapping, repository policy and injected failures on the JVM. | Add `com.squareup.okhttp3:mockwebserver3:5.1.0` in 1C (test only), still using JUnit 4 for execution and assertions. It exercises real query encoding, HTTP statuses, delays and dropped connections. The upstream project maintains it with OkHttp and describes it as a basic test server. No JUnit 5 adapter is needed. [Tagged OkHttp README][ok-readme] · [MockWebServer metadata][mock-pom] |
| Concurrency | Existing `org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0` and Core JVM 1.9.0 (runtime). If promoted to a direct declaration for source imports, pin the same version after approval. Structured cancellation and an explicit call-cancellation bridge cover the async transport. | Threads/executors alone add lifecycle and cancellation plumbing. Keep a bounded worker for legacy DNS only. An additional coroutine test library is unnecessary for the initial plan. [Coroutines Android metadata][co-pom] · [Kotlin cancellation][cancellation] |

These are compatibility-oriented pins. OkHttp 5.1.0 requests Kotlin stdlib 2.2.0 and Okio 3.15.0. OkHttp 5.2.1 requests stdlib 2.2.20, above the current 2.2.10 baseline. The 5.x line has later maintenance releases, so recheck advisories and upstream support before approving any pin. Serialization 1.7.3 and Coroutines 1.9.0 are baseline-aligned versions from maintained upstream projects. JUnit 4 is the existing maintenance-line runner. The proposed runtime libraries have no apparent requirement for proprietary SDKs or Google Play Services in reviewed metadata. No new build-time plugin is recommended. Compatibility with this exact AGP, Gradle, D8/R8 and API 24 is a design inference from the published variants and toolchain requirements. Confirm with the approved classpaths, a release build, and an API 24 test. [OkHttp Android 5.1.0 metadata][ok-android] · [OkHttp Android 5.2.1 metadata][ok-new] · [OkHttp changelog][ok-changes] · [Serialization project][json-src]

## Licensing audit

| Scope and exact coordinate | SPDX and source evidence | Relevant published dependencies and audit implications |
|---|---|---|
| Runtime `com.squareup.okhttp3:okhttp:5.1.0`, expected Android variant `com.squareup.okhttp3:okhttp-android:5.1.0` | Apache-2.0. [Tagged source][ok-src] · [License][ok-license] · [Published module][ok-pom] · [Android AAR POM][ok-android] | Android POM lists `com.squareup.okio:okio-jvm:3.15.0`, `org.jetbrains.kotlin:kotlin-stdlib:2.2.0`, `androidx.annotation:annotation-jvm:1.9.1`, and `androidx.startup:startup-runtime:1.2.0`. The checked-in graph already includes annotation 1.9.1, but Startup 1.1.1 can resolve to 1.2.0. Review this transitive upgrade, including the merged manifest and Startup initialization. [AndroidX Startup release notes][startup] |
| Runtime `org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3` | Apache-2.0. [Source][json-src] · [License][json-license] · [POM][json-pom] | Multiplatform publication points to `kotlinx-serialization-json-jvm:1.7.3` and BOM 1.7.3. Expected JVM closure includes `kotlinx-serialization-core-jvm:1.7.3` and Kotlin stdlib. Core and BOM already appear in the baseline. Verify exact JVM metadata and notices before approval. |
| Existing runtime `org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0` | Apache-2.0. [Source][co-src] · [License][co-license] · [Android POM][co-pom] | Android publication references Core JVM/BOM 1.9.0 and Kotlin stdlib. This is the existing release resolution. A direct declaration at the same version would still require an approval and graph check. |
| Test `com.squareup.okhttp3:mockwebserver3:5.1.0` | Apache-2.0. [Tagged source][ok-src] · [License][ok-license] · [POM][mock-pom] | POM lists `com.squareup.okhttp3:okhttp-jvm:5.1.0` and stdlib 2.2.0. The JVM client depends on Okio JVM 3.15.0 and stdlib 2.2.0. Verify Gradle selects a consistent test-side variant and the server stays off APK classpaths. [OkHttp JVM POM][ok-jvm] |
| Existing test `junit:junit:4.13.2` | EPL-1.0. [Source][junit-src] · [License][junit-license] · [POM][junit-pom] | Includes `org.hamcrest:hamcrest-core:1.3`, whose upstream license is BSD-3-Clause. Keep JUnit on test classpaths. EPL-1.0 is a separate copyleft license and this recommendation does not rely on combining it into a GPL-3.0-only runtime distribution. Preserve its license and source-related obligations if redistributing the test library, and preserve Hamcrest's copyright, conditions and disclaimer for redistributed copies. [Hamcrest source and license][hamcrest-license] |

Apache-2.0 is compatible with GPLv3. Preserve upstream copyright and attribution notices, supply the Apache license text, carry relevant NOTICE content wherever an upstream artifact supplies it, and mark source modifications where applicable. For example, the OkHttp tag's README contains Square's 2019 copyright notice. Record the full copyright and NOTICE inventory from the selected archives before redistribution. The transitive Okio, Kotlin stdlib and AndroidX source licenses are Apache-2.0 and were reviewed independently of OkHttp. The remaining work is to verify the exact selected artifact variants and embedded component notices, including binary resources. F-Droid allows trusted repositories subject to its FLOSS and build rules. Inclusion, reproducibility and acceptance of the full toolchain need separate verification. [Tagged OkHttp README][ok-readme] · [Apache-2.0 terms][apache] · [FSF compatibility][gpl] · [Okio source and license][okio-license] · [Kotlin stdlib license][stdlib-license] · [AndroidX source and license][androidx-license] · [F-Droid Inclusion Policy][fdroid]

**Verification boundary.** This stage compared upstream tagged sources, available published POMs and the checked-in dependency report. The research environment did not retrieve the complete set of raw variant metadata, AARs, JARs, checksums and embedded LICENSE/NOTICE files. No trial dependencies were installed or resolved in this project. After owner approval, compare the effective debug/release/test graphs and manifest, verify hashes and per-artifact license texts and notices across the full closure, review release/minification and F-Droid implications, and update `THIRD_PARTY_LICENSES.md` before accepting the changes.

## Remote DTOs and mapping

Decode a strict JSON array and inspect its members separately. Proposed DTOs are plain internal Kotlin values. `StationDto` carries nullable text fields, nullable integer bitrate and check flags, and optional ISO 8601 probe timestamps. `CountryCodeDto` carries the nullable documented `name` (the code) and an optional `stationcount` for diagnostics or fixtures. Only the mapped fields cross into the application models. [Station fields][rb-station] · [Country codes][rb-codes]

| API field and expected input | Mapping and normalization |
|---|---|
| `stationuuid` (string) | Trim, require the full canonical UUID shape with groups 8-4-4-4-12, and normalize hex case to lowercase with a locale-independent rule. Reject the nil UUID and records with absent or invalid IDs. Do not substitute `changeuuid`, a legacy ID or the URL. |
| `name` (station display string) | Trim and reject the row if missing, null, the wrong JSON type or blank. |
| `url_resolved`, `url` (URL strings) | Select the validated resolved URL, falling back to the validated original URL if needed. Reject the row if neither is valid. Valid catalog addresses are absolute HTTP(S) URLs with a usable host, valid authority and port, no embedded credentials or control characters, and no unsupported scheme. Validate the original text before any lenient URL canonicalization. Preserve path and query meaning. This accepts cleartext links as catalog data only. |
| `countrycode`, `country` (strings) | Trim and uppercase ASCII letters with a locale-independent rule. Missing or invalid shaped codes give `RadioStation.country = null`. A valid code is authoritative. Use a trimmed country name when present, otherwise derive an English display name from the code with the platform locale API, falling back to the code for unrecognized regions. Skip any standalone country row with no valid code. No network lookup for country names. |
| `favicon` (URL string) | Apply the same structural HTTP(S) validation. Missing, invalid or unsupported URLs give `faviconUrl = null`. Mapping performs no image requests. |
| `tags` (comma-delimited string), `codec` (string) | Split tags on commas, trim, drop empty entries, and deduplicate exact labels in original order. Missing or wrong-type tags give an empty list. A missing, wrong-type or blank codec gives `null`. |
| `bitrate` (integer kbps) | Accept only a positive integer in the Kotlin `Int` range. Missing, null, non-numeric type, fractional, out-of-range, zero and negative values map to `null`. No guessing units or coercing numeric strings. |
| `lastcheckok`, `ssl_error`, check timestamps, `hls` | Keep recognized flag values and timestamps as remote hints. Unknown values stay unknown. `hidebroken=true` applies server-side. Do not put health in the domain model, probe stream addresses, or infer guaranteed playability or permission for cleartext. |
| Country-code `name`, `stationcount` | Derive `Country.code` and a display name as above. Treat station count as optional and tolerate the documented numeric string representation. Use server eligibility via `hidebroken` and do not require a count to map a valid country. |

Ignore unknown properties by reading only the named keys. Unusable optional values default independently. Discard structurally unusable individual array members and rows that fail required validation. Deduplicate valid stations by normalized UUID and countries by normalized code within a page, keeping the first valid occurrence in server order. Distinct UUIDs may legitimately share a stream link. A syntactically malformed document, invalid UTF-8, an unexpected root, a missing body, or an exceeded response bound rejects the entire response. A syntactically valid nonempty array with no usable records is a data failure. A literal empty array is a successful empty result. Never try to recover a row from broken JSON syntax. Start with decoded-body bounds of 4 MiB for station results and 1 MiB for country codes, applied after decompression and before tree allocation. Verify these limits with fixtures before release.

## Repository design

- `data.remote.RadioBrowserApi` builds endpoint requests, applies HTTPS and the User-Agent, manages the call lifecycle, and returns validated remote response data. `data.remote.RadioBrowserServerDiscovery` owns DNS mirror selection and its short in-memory cache. Place internal DTOs with the remote source. Use small constructor-injected resolver, clock, and client seams where needed for deterministic tests.
- `data.mapper` maps station and country DTOs to the existing models. `data.repository.RadioBrowserStationRepository` implements `StationRepository`, validates requests, invokes the remote layer, maps records, and exposes the results. Use manual construction when the application later needs it. Keep transport details, DTOs and pagination policy out of UI and domain models.
- Check pagination arguments first. Throw `IllegalArgumentException` for nonpositive limits and negative offsets, including when a search query is blank. Trim valid search input and return an empty list for a blank query before DNS or HTTP. Retain the four public signatures and their defaults.
- Require the expected successful response (HTTP 200 and a valid array). Return valid mapped results in server order. For DNS, transport, HTTP, deadline and payload failure, propagate a small distinguishable exception classification with status or failure kind when useful. Preserve original causes internally without exposing user data in messages. Keep caller cancellation as cancellation. Treat an exhausted offset with `[]` as a valid empty page. The caller advances using its requested window, since local filtering may shorten the list and the contract supplies no raw count or cursor.

## Security, privacy and data rights

- **API traffic.** Keep it HTTPS-only with default trust and hostname checks. Disable redirects for API calls, including HTTPS-to-HTTPS redirects, and reject non-HTTPS API URLs explicitly. Use the existing Android security defaults and consider the `INTERNET` permission change only in the approved implementation. No credentials, persistent cookies, device-specific User-Agent tokens, or installation identifiers. The service and intermediaries necessarily see connection metadata, and the HTTPS API mirror can read the search term. DNS resolvers see the lookup names. Avoid full URLs, query text, response bodies, IPs, UUIDs and identifying headers in logs. Prefer a failure kind, status and attempt count without user data. [Android networking][android-net] · [Network security configuration][android-nsc] · [Radio Browser usage][rb-guide]
- **Streams and images.** Catalog validation is offline. Future playback and artwork requests have separate trust boundaries and expose the user's IP to the destination and any redirect targets. Recommend HTTPS-only fetching initially. A later policy for HTTP-only streams needs owner approval and a compatible scoped Android configuration if viable. Keep global cleartext disabled, block HTTPS downgrade, and revalidate each permitted redirect, destination and scheme, including playlists. Define how to prevent catalog-supplied resources from contacting local or private network destinations before enabling those features. [Network security configuration][android-nsc]
- **Click reporting.** The usage guide asks clients to report clicks and the endpoint reference ties it to a user starting playback. `GET /json/url/{stationuuid}` has a side effect and returns stream information. The FAQ states that the counter deduplicates by IP and station per day and that click IPs are kept for 24 hours for that purpose. This links a station choice to an IP and is unnecessary for the four repository reads. Recommend leaving reporting disabled, checking with the provider whether discovery without reporting meets its usage expectations before public release, and leaving any different decision to the owner under the project's no-tracking policy. No click on browsing, prefetch, retry, or smoke test. [API guide][rb-guide] · [Click endpoint][rb-click] · [Service FAQ][rb-faq]
- **Distribution impact.** If play reporting were enabled, assess F-Droid's `Tracking` anti-feature in addition to the project's privacy rules. Independently review any future distribution of station artwork or dependency on external services. [F-Droid anti-features][fdroid-anti]
- **Database and media rights.** The project's site dedicates the collected metadata to the public domain to the extent it holds the rights. It separately describes the server software as GPL. The reviewed official usage and data pages state no mandatory attribution and identify no specific CC0 instrument. Recommend crediting Radio Browser in project credits. Stream content, favicon artwork and linked sites retain their respective rights. Confirm the scope of any bulk redistribution or formal attribution requirement with the provider if needed. [Database project][rb-data] · [License statement][rb-home] · [Submission terms][rb-add]

## Deterministic testing strategy

| Layer | Scenarios and assertions |
|---|---|
| Mapper and decoder, JVM JUnit | Fixtures for valid station and country results, empty arrays, missing/null optional fields, bad field types, invalid and duplicate IDs, invalid URLs and schemes, country normalization and fallback, bitrate boundaries, health hints, unknown fields, partial validity and all-invalid rows. Verify malformed JSON, invalid root, invalid UTF-8 and body limits produce response errors. |
| Repository, JVM JUnit | Assert all four operation paths and query policies with provided fixtures. Cover defaults, a later page, invalid pagination even with blank search, and no transport calls for blank searches. Verify preserved server order, short mapped pages, successful empty results, failure classification and caller cancellation. |
| Transport integration, loopback MockWebServer | Assert UTF-8 round-trip for spaces, non-ASCII text and reserved characters, method, parameters, headers, pagination, status classification, no redirect follow, body closure and timeouts. Script synthetic DNS failure, dropped connections, slow headers/body, mirror failover and attempt exhaustion. Use explicit callbacks or latches, a fake monotonic clock for policy and small test-specific deadlines with bounded outer guards. Cancel during discovery, in-flight call and body decoding, and verify no follow-up request and proper cleanup. Tests use loopback and injected mirror results, with no production trust bypass or public DNS. |
| Android API 24 smoke and compatibility | Verify class loading, release/minification, platform DNS behavior using controlled fixtures where possible, and TLS trust and hostname failures on the minimum supported API. An optional manual, read-only public API smoke run can corroborate live DNS and schema using small pages and neutral inputs. Keep it outside automated tests and avoid click or playback calls. |

## Unresolved questions and risks

1. Owner approval is required for the exact proposed components, any explicit Coroutines declaration, and the potential AndroidX Startup transitive change. Verify the complete resolved graph, embedded notices, current upstream security status and F-Droid build before accepting the proposal.
2. Confirm expectations for read-only catalog usage with the provider and decide privacy disclosures before rollout. The project should retain the no-reporting policy unless the owner resolves how a different policy would comply with project rules.
3. Reverse DNS availability and mirror certificates on supported Android and networks require field verification. If the API 24 discovery path is unreliable, evaluate an API-compatible SRV option separately without weakening HTTPS checks or making a single mirror permanent.
4. Ranking ties, replication lag, the lack of snapshot pagination, live country response shape, and service availability remain external risks. Health data represents recent server probes. Playback-dependent cleartext and image decisions belong to later stages.

## Proposed implementation plan

| Stage | Work |
|---|---|
| 1B.2 | Obtain approval for the dependency set, resolve and audit exact artifacts, record notices, and validate the Android variant and merged manifest. Implement DNS discovery and the bounded cancellable HTTPS transport once the audit passes. |
| 1B.3 | Add the minimal remote DTOs, strict decoding, bounded responses and field mapping with synthetic fixtures. |
| 1B.4 | Implement the four repository methods with validation, pagination, and exception semantics. Preserve existing models and public signatures. |
| 1B.5 | Review end-to-end behavior, lifecycle/cancellation, redaction, API 24 compatibility, minified release build and privacy decisions. Keep UI, playback and reporting for separately approved work. |
| 1C | Add the approved test-only MockWebServer and run deterministic repository and API integration coverage, including failover and cancellation. Keep optional read-only live checks separate. |

## Official source references

Reviewed on 2026-12-04. Links in the text refer to the official Radio Browser documentation and project pages, tagged upstream sources, published metadata, Android Developers, the license authors, and F-Droid. The live mirror and complete binary metadata were outside the verified evidence, as described above.

[rb-guide]: https://api.radio-browser.info/
[rb-ref]: https://docs.radio-browser.info/
[rb-station]: https://docs.radio-browser.info/#station
[rb-search]: https://docs.radio-browser.info/#advanced-station-search
[rb-top]: https://docs.radio-browser.info/#stations-by-clicks
[rb-codes]: https://docs.radio-browser.info/#list-of-country-codes
[rb-countries]: https://docs.radio-browser.info/#list-of-countries
[rb-click]: https://docs.radio-browser.info/#station-click-counter
[rb-faq]: https://www.radio-browser.info/faq
[rb-data]: https://db.radio-browser.info/
[rb-home]: https://www.radio-browser.info/
[rb-add]: https://www.radio-browser.info/add
[android-net]: https://developer.android.com/develop/connectivity/network-ops/connecting
[inet]: https://developer.android.com/reference/java/net/InetAddress#getCanonicalHostName()
[android-http]: https://developer.android.com/reference/javax/net/ssl/HttpsURLConnection
[android-json]: https://developer.android.com/reference/org/json/JSONObject
[android-nsc]: https://developer.android.com/privacy-and-security/security-config
[ok-src]: https://github.com/square/okhttp/tree/parent-5.1.0
[ok-readme]: https://raw.githubusercontent.com/square/okhttp/parent-5.1.0/README.md
[ok-license]: https://raw.githubusercontent.com/square/okhttp/parent-5.1.0/LICENSE.txt
[ok-pom]: https://central.sonatype.com/artifact/com.squareup.okhttp3/okhttp/5.1.0
[ok-android]: https://central.sonatype.com/artifact/com.squareup.okhttp3/okhttp-android/5.1.0
[ok-jvm]: https://central.sonatype.com/artifact/com.squareup.okhttp3/okhttp-jvm/5.1.0
[ok-new]: https://central.sonatype.com/artifact/com.squareup.okhttp3/okhttp-android/5.2.1
[ok-changes]: https://github.com/square/okhttp/blob/master/CHANGELOG.md
[mock-pom]: https://central.sonatype.com/artifact/com.squareup.okhttp3/mockwebserver3/5.1.0
[okio-license]: https://raw.githubusercontent.com/square/okio/parent-3.15.0/LICENSE.txt
[json-src]: https://github.com/Kotlin/kotlinx.serialization/tree/v1.7.3
[json-release]: https://github.com/Kotlin/kotlinx.serialization/releases/tag/v1.7.3
[json-license]: https://github.com/Kotlin/kotlinx.serialization/blob/v1.7.3/LICENSE.txt
[json-pom]: https://central.sonatype.com/artifact/org.jetbrains.kotlinx/kotlinx-serialization-json/1.7.3
[co-src]: https://github.com/Kotlin/kotlinx.coroutines/tree/1.9.0
[co-license]: https://github.com/Kotlin/kotlinx.coroutines/blob/1.9.0/LICENSE.txt
[co-pom]: https://central.sonatype.com/artifact/org.jetbrains.kotlinx/kotlinx-coroutines-android/1.9.0
[cancellation]: https://kotlinlang.org/docs/cancellation-and-timeouts.html
[stdlib-license]: https://raw.githubusercontent.com/JetBrains/kotlin/v2.2.10/license/LICENSE.txt
[androidx-license]: https://android.googlesource.com/platform/frameworks/support/+/androidx-main/LICENSE.txt
[startup]: https://developer.android.com/jetpack/androidx/releases/startup
[junit-src]: https://github.com/junit-team/junit4/tree/r4.13.2
[junit-license]: https://github.com/junit-team/junit4/blob/r4.13.2/LICENSE-junit.txt
[junit-pom]: https://central.sonatype.com/artifact/junit/junit/4.13.2
[hamcrest-license]: https://github.com/hamcrest/JavaHamcrest/blob/hamcrest-java-1.3/LICENSE.txt
[apache]: https://www.apache.org/licenses/LICENSE-2.0
[gpl]: https://www.gnu.org/licenses/license-compatibility.html
[fdroid]: https://f-droid.org/en/docs/Inclusion_Policy/
[fdroid-anti]: https://f-droid.org/en/docs/Anti-Features/

## Actual validation

| Check | Result |
|---|---|
| `.\gradlew.bat assembleDebug` | Exit 0. Existing debug build was up to date. |
| `.\gradlew.bat testDebugUnitTest` | Exit 0. The baseline invocation was up to date. A subsequent `.\gradlew.bat :app:testDebugUnitTest --rerun` passed all eight tests with zero skips. |
| `.\gradlew.bat lintDebug` | Exit 0. Existing analysis reports 0 errors and 16 warnings. See Stage 1A for categories. |
| `.\gradlew.bat connectedDebugAndroidTest` | Exit 0. The existing application ID test ran on `Medium_Phone_API_37.0`. |
| Git scope | The only working-tree change for this stage is this document on `feature/architecture-foundation`. |

These are baseline results for the current app. The proposed dependencies, API 24 runtime and production Radio Browser integration were not part of the build.
