# Stage 1B.2B — HTTP client and DNS discovery

## Executive summary

**Status: PASS.** This stage adds the Radio Browser transport under `data.remote`, starting from clean commit `bcfeb748693f510497039c2f951cbb4615577b0b` on `feature/architecture-foundation`. An explicit request discovers mirrors on demand, sends a bounded HTTPS GET and returns owned response bytes. The existing Compose greeting and Startup privacy configuration remain in place. The station repository is still a contract.

## Implemented types and API boundary

| Component | Responsibility |
|---|---|
| `RadioBrowserServerDiscovery` | Resolves, validates, shuffles and caches mirror hostnames. Shares a single refresh among waiting callers of its instance. |
| `RadioBrowserApiClient` | Owns a reusable OkHttp client and uses discovery to run catalog GETs with bounded attempts, bodies and time. |
| `RadioBrowserNetworkPolicy` | Provides the internal durations and attempt cap. |
| `RadioBrowserNetworkException` | Carries failure kind, HTTP status, parsed retry hint and internal diagnostic cause where applicable. |
| `parseRetryAfter` | Interprets delay-seconds and HTTP dates using the wall clock for date conversion. |

The additions are internal to the app module. The future data source can reuse a `RadioBrowserApiClient(applicationVersion)` and call `suspend fun get(endpoint: String, query: List<Pair<String, String>> = emptyList(), maxResponseBytes: Int): ByteArray`. The client accepts only the relative catalog paths `/json/stations/search` and `/json/countrycodes`. Limits must be positive and within the applicable endpoint cap. Invalid paths, limits and empty query parameter names are rejected before discovery. The application version is supplied by the owner for the `TuneScape/<version>` User-Agent. No public model, repository or UI signature changes.

`suspend fun discover(): List<String>` is an internal discovery entry point. The caller should keep one client per data-source owner so requests reuse the same cache and connection pool. Construction performs no DNS or HTTP.

## DNS discovery and cache ownership

The production resolver performs a platform A/AAAA lookup of `all.api.radio-browser.info`, then reverse hostname resolution of the returned addresses. It removes one optional terminal dot, lowercases independently of the device locale, validates ASCII DNS labels and accepts names strictly within `.api.radio-browser.info`. IP literals, unresolved results, the directory hostname itself and foreign domains are discarded. The normalized mirrors are deduplicated and shuffled once per successful discovery. The client calls the mirror hostname so normal address resolution, TLS SNI and hostname verification apply.

The official Radio Browser documentation still describes the A/AAAA plus reverse lookup path and the optional SRV alternative, consistent with Stage 1B.1. The upstream guide also requests station click reports and presents HTTP as an option. TuneScape's approved catalog scope uses HTTPS and excludes click reporting. [Radio Browser discovery guide](https://api.radio-browser.info/) · [API reference](https://docs.radio-browser.info/) · [Stage 1B.1](STAGE-1B.1.md)

The cache lives in memory for ten minutes from a successful refresh, measured by monotonic time. The owner holds no app-lifetime coroutine. A refresh carries its shared completion and waiter count. The first caller submits work after releasing the state lock. Other callers wait on the same completion with the refresh's remaining three-second budget. Cancelling one caller leaves a refresh available to its peers. The last waiter retires it. If work finishes late, an identity and deadline check reject its result. Blocking work runs off main on at most two process-wide DNS workers with a zero-capacity handoff queue. Two slots allow one current lookup while obsolete work can finish. A saturated pool returns a discovery failure. The worker checks for expiry or retirement before beginning each reverse lookup. Refreshes start only on cache misses during an explicit request.

## HTTPS, deadlines and failover

The default client builds endpoints and query parameters with `HttpUrl`, sends GET and adds `Accept: application/json` and the app User-Agent. It uses default trust and hostname verification. Redirects, SSL redirects, connection retries and fast fallback are disabled. The cookie jar is empty. The network interceptor converts status 503 and HTTP/2 status 421 to typed failures before OkHttp's own status follow-up handling. In 5.5.1 those branches can reissue a request despite `retryOnConnectionFailure(false)`. [OkHttp 5.5.1 follow-up source](https://github.com/lysine-dev/okhttp/blob/parent-5.5.1/okhttp/src/commonJvmAndroid/kotlin/okhttp3/internal/http/RetryAndFollowUpInterceptor.kt)

| Policy | Value and accounting |
|---|---|
| Total operation deadline | 15 seconds from entry, including lookup, waiting, attempts, delays and decoded body reading |
| Discovery budget | 3 seconds from the start of the shared refresh |
| Connect and read inactivity timeouts | 3 and 4 seconds |
| Per mirror | At most 6 seconds, clamped to the remaining overall budget |
| Attempts | Up to three distinct mirror hostnames and one call per hostname |

Monotonic checks and an enclosing coroutine timeout apply one overall deadline. Each attempt also has a clamped coroutine budget, including time queued by OkHttp, and a matching OkHttp call timeout so the active exchange and body read can be cancelled. Failover is limited to mirror resolution failure, connection refusal or reset, timeouts with budget remaining, and HTTP 408, 500, 502, 503 or 504. TLS, other HTTP statuses and invalid or oversized bodies terminate. Generic I/O exceptions are terminal. The client does not infer a disconnection from a generic exception.

HTTP 429 returns a distinct rate-limit failure with any parsed retry hint. HTTP 503 with a positive hint waits only when the delay leaves room for a full next mirror attempt. A delay of zero permits immediate failover. Malformed hints do not control the delay. A hint beyond the representable range cannot lead to a retry wait. HTTP dates are converted to a delay before the monotonic budget is applied. [Retry-After semantics](https://www.rfc-editor.org/rfc/rfc9110.html#name-retry-after)

## Cancellation, response limits and privacy

The asynchronous OkHttp callback is bridged with cancellable suspension. Cancellation cancels the queued or active call and prevents further attempts. After callback delivery, the callback owns and closes the response before presenting a result. It checks caller activity before and during bounded reads. Cancellation while awaiting discovery or during a retry delay propagates as a coroutine cancellation. Internal elapsed deadlines and mirror timeouts produce distinct network failures.

Only HTTP 200 is accepted. The client reads an OkHttp body after transparent decoding, keeping at most the allowed bytes plus one byte used to detect overflow. It does not trust `Content-Length`. The endpoint caps are 4 MiB for stations and 1 MiB for country codes. The returned array is caller-owned. During conversion, the Okio buffer and its copy can both occupy memory. Empty or absent bodies, oversized bodies and invalid or failed reads are classified. The bytes for `[]` are valid. Strict UTF-8 decoding, JSON shape checks and nesting depth limits are deferred to Stage 1B.3.

Failures distinguish discovery, connection, timeout, overall deadline, TLS, HTTP status, rate limiting, oversized response, invalid response and mirror exhaustion. Messages are fixed. Internal causes can retain upstream details for diagnosis. No sensitive request logging, persistent identifier or credentials are added. Dependencies, manifest, TLS policy, existing models and the screen remain as approved. No transport is called by the app startup path. [Stage 1B.2A.5 privacy decision](STAGE-1B.2A.5.md)

## Deterministic test coverage

The suite adds 41 tests using JUnit, the existing coroutines library, controlled DNS scripts and fake OkHttp calls. The 11 discovery tests cover valid and invalid hostnames, normalization, deduplication, failure, TTL, budget expiry, concurrent refreshes, cancellation, late results and real worker-pool saturation with a fake blocking resolver. The 27 client tests cover request validation and encoding, HTTP configuration and follow-up handling, failover decisions, deadlines, cancellation and callback races, resource closure, size limits and a decoded gzip source. Three tests cover Retry-After forms and malformed values.

The fake calls exercise the application's cancellation and ownership decisions. Stage 1C should separately exercise OkHttp and Android socket behavior under real cancellation, TLS and hostname failures, pooling and HTTP/2 follow-ups, redirects, rate limits, stalled or truncated bodies, transparent gzip and chained attempt deadlines. Verify system DNS and PTR behavior on API 24 and representative devices. Automated unit tests use no public Radio Browser endpoints.

## Build and test validation

The original Gradle Wrapper, Temurin 25.0.5.1+2, Gradle 9.9.3, AGP 9.5.3, Kotlin and Compose compiler 2.4.21, JVM target 11 and SDK 24/37/37 were used. All six tasks used `--no-build-cache`.

| Task | Result |
|---|---|
| `assembleDebug` | PASS |
| `testDebugUnitTest` | PASS, 49/49 including the existing 8 and 41 new tests |
| `lintDebug` | PASS, 0 errors and 17 existing warnings |
| `assembleRelease` | PASS, `minifyReleaseWithR8` executed with R8 9.5.29 |
| `bundleRelease` | PASS |
| `connectedDebugAndroidTest` | PASS, 1/1 existing test on API 37 |

| Package | Stage 1B.2A.5 bytes | Stage 1B.2B bytes | Difference |
|---|---:|---:|---:|
| Debug APK | 12,625,858 | 12,665,021 | +39,163 |
| Unsigned release APK | 1,424,119 | 1,440,583 | +16,464 |
| Release AAB | 2,507,613 | 2,536,061 | +28,448 |

R8 ran with the existing optimization scope. Both release packages retain 35 class definitions in `data.remote` by original name. The absence of a caller in the greeting path does not imply the transport was removed from these builds.

## Cold-start privacy and optional live probe

The final debug APK on the existing API 37 emulator displayed `Hello Android!` on a cold launch. No startup exception appeared in the app crash log. During the 30.001-second window, app UID accounting recorded 0 received and 0 sent bytes. The Wi-Fi capture contained 46,916 IPv4 TCP/UDP packets and no Radio Browser DNS query or TLS server name. The Perfetto trace retained 23 app markers, with no app font-provider query or app-to-Play Services Binder transaction. The separate 30.001-second idle control, without launching TuneScape, captured 70,628 IPv4 TCP/UDP packets. These measurements exercise startup on the tested device and observation window. The measured APK SHA-256 was `6f2a6f0b1fe3f27b8d78055488a8e8b8caaaf1db26478ba930d203ba92f18f72`.

The optional probe ran once on the Windows host, using production DNS and OkHttp from an isolated checkout with the configured `TuneScape/1.0` User-Agent. A catalog GET with `limit=1` returned **HTTP 200**, **1,286 decoded bytes** and took **1,718 ms**. Only status, size and timing were recorded. The probe was outside the deterministic suite. It verifies one real DNS-to-HTTPS path on the host. Android-specific real-network behavior and failure scenarios remain open.

## Remaining verification and next stage

API 24 runtime and an independent F-Droid build remain **NOT VERIFIED**. The production resolver is bounded, but a platform DNS call that is already blocking can outlive the waiting request until the operating system returns. This stage uses the public service's documented mirror discovery and cannot guarantee DNS or service availability.

Stage 1B.3 can implement the remote data source using the internal catalog GET API, with strict UTF-8 decoding, bounded JSON nesting, validation of external records and mapping into the existing application models. Keep failures and cancellation distinct at the repository boundary. Exercise the deferred real network scenarios in Stage 1C.

## Acceptance criteria

| Criterion | Status | Evidence |
|---|---|---|
| DNS discovery implemented | PASS | Platform A/AAAA and reverse DNS. One live host probe passed. |
| Mirror hostname validation implemented | PASS | Suffix and label validation, normalization, literal rejection and deterministic tests. |
| Bounded off-main DNS operations implemented | PASS | Two blocking workers, no queue, verified saturation with a fake resolver. |
| Server cache implemented | PASS | Monotonic expiry and reuse verified. |
| Concurrent discovery behavior verified | PASS | Shared work, cancellation and obsolete-result tests. |
| HTTPS-only transport implemented | PASS | Validated host and catalog path, fixed HTTPS scheme. |
| Default TLS trust preserved | PASS | Default trust and hostname verification in the production builder. |
| Automatic redirects disabled | PASS | Both redirect flags and terminal redirect response treatment verified in unit tests. |
| Bounded overall operation deadline implemented | PASS | Monotonic budget, coroutine deadline and clamped call budget. |
| Bounded mirror failover implemented | PASS | Three distinct hosts maximum, validated retry policy and status interception. |
| HTTP rate-limit handling implemented | PASS | Terminal 429 with parsed hint verified. |
| Coroutine cancellation preserved | PASS | Fake discovery and call cancellation, delay and callback race tests. |
| Resource ownership and closure verified | PASS | Tracked bodies closed on success, failure and cancellation in deterministic tests. |
| Response-size limits implemented | PASS | Decoded-gzip, misleading length and limit boundary tests. |
| Sensitive logging avoided | PASS | Fixed failure messages and no production logging of transport data. |
| Meaningful deterministic tests passed | PASS | 41 new tests passed. |
| Existing tests preserved | PASS | 8 existing unit tests and 1 existing instrumented test passed. |
| Debug build passed | PASS | Debug APK generated. |
| Release build passed | PASS | Release APK and R8 output generated. |
| AAB generation passed | PASS | Release AAB generated. |
| Zero Lint errors | PASS | 0 errors and 17 existing warnings. |
| Existing startup privacy preserved | PASS | API 37 cold launch and Wi-Fi, UID and Binder observation. |
| No new dependencies introduced | PASS | Dependency and build declarations unchanged. |
| Existing models and UI preserved | PASS | Existing sources unchanged and greeting verified. |
| Real network integration behavior beyond the host smoke test | NOT VERIFIED | Stage 1C tests deferred. |
| API 24 runtime | NOT VERIFIED | Only the existing API 37 image was available. |
| Independent F-Droid build | NOT VERIFIED | Local Windows build only. |
