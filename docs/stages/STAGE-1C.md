# Stage 1C — Network integration tests and catalog stabilization

## Scope and baseline

Stage 1C tests the existing catalog path over real local TCP and HTTPS connections, from the production client to the repository's domain results. Work began on `feature/architecture-foundation` at clean commit `6d9fc3e7eb6c4338e355beae1f8d7d7cf52ce1fe`. The production transport, policies, decoder, domain models, repository contract, UI and startup composition remain as accepted in Stage 1B.5. [Catalog repository baseline](STAGE-1B.5.md)

## Test dependencies, integrity and isolation

The version catalog adds `com.squareup.okhttp3:mockwebserver3:5.5.1` and `com.squareup.okhttp3:okhttp-tls:5.5.1` using the existing OkHttp version. The app declares them in JVM test and Android instrumentation scopes. The existing JUnit and coroutine dependencies run the suite. The server and TLS helper passed actual JVM and API 37 handshakes in an isolated candidate copy before integration.

Maven Central published both binary and source JARs, POMs and Gradle module files. The archive SHA-256 values match Maven Central Gradle metadata and the binaries match the selected classpath files. Maven returned SHA-1 sidecars for the downloads, which also matched. The tagged release and Maven SCM metadata identify the official OkHttp source. Both libraries use Apache-2.0. In-memory test certificates use JCA and scoped trust managers. The resolved graph adds no cryptography provider or proprietary library. Archive source headers supply the copyright attribution. OSV returned no indexed matches for the exact 5.5.1 helper and OkHttp coordinates at the time checked. The project keeps its GPL-3.0-only license and the existing production obligations. [Artifact evidence](../audits/stage-1c/artifacts.tsv) · [License and source evidence](../licenses/stage-1c/README.md) · [Upstream advisories](https://github.com/lysine-dev/okhttp/security/advisories)

The isolated candidate changed only test classpaths. The JVM and Android compile reports add the helper modules. Android test runtime resolution also shows the already-approved OkHttp Android and Okio modules through the new paths. Their selected versions agree with the production graph. The production variant and package proof is recorded below.

## Local test architecture

`CatalogSocketFixture` owns the ephemeral loopback servers, client, call and connection observations, and controlled discovery workers. MockWebServer3 binds to IPv4 loopback on a dynamic port. The production client resolves its approved synthetic mirror hostnames through a test-owned name-to-address map. An unconnected test socket maps the resulting loopback address to the corresponding local server port. Logical HTTPS hostname, Host header, SNI and default hostname verification remain in effect. The test DNS map and socket factory reject destinations outside the controlled set. The test client also disables system proxies for these local calls.

`okhttp-tls` generates an ephemeral CA and leaf certificates in memory. The test client trusts only the designated test CA. Server trust mismatch, leaf hostname mismatch, expired leaf and omitted intermediate checks use real handshakes. No system or device trust-store installation occurs. The production default trust path is exercised separately by the public probe when the network permits it.

The shared suite runs on the JVM and API 37 and tests actual HTTP/1.1 and HTTP/2 exchanges over HTTPS. One API 37-only test starts the real repository call on the main dispatcher. The JVM policy, cancellation and concurrency suites cover additional controlled failure cases. Existing unit and synthetic byte-seam tests retain their separate role.

## Verified local behavior

| Area | Controlled behavior exercised |
|---|---|
| Production request and repository pipeline | All four repository operations use their approved paths, GET, response negotiation, application User-Agent and exact query values. The recorded requests cover pagination, Unicode, spaces and reserved characters, and contain no cookie or authorization headers. Mixed responses cover strict decoding, first-valid deduplication, source ranking, URL fallback, optional metadata, English country names and normalized tags. Empty lists and typed decoding or mapping failures are distinct. Failure cases do not issue another request. |
| TLS and redirects | Scoped CA succeeds with matching SNI and hostname. Untrusted CA, wrong hostname, expired leaf and missing intermediate fail. TLS rejection leaves the next mirror unused. 301, 302, 303, 307 and 308 remain terminal for destinations on another mirror, an unrelated controlled host and a cleartext URL. |
| Controlled DNS and failover | Normalization, duplicate and foreign-host rejection, empty and stalled discovery, shared refresh, TTL expiration, cancelled waiters and late obsolete completion are tested with the resolver seam. A socket-level connection refusal and reset, controlled mirror DNS failure, retryable HTTP statuses, and stalled responses exercise failover. Three distinct mirrors are the maximum. A fourth mirror remains untouched. |
| Status and Retry-After | 400, 401, 403, 404, 421 and 429 are terminal. 408, 500, 502, 503 and 504 can fail over. 429 preserves an eligible delay or date hint without changing mirrors. 503 with zero, missing or malformed hint follows the approved policy. A positive in-budget hint consumes real time, and excessive and overflow hints do not wait. |
| HTTP/2 coalescing | A single trusted server certificate covers two logical mirror names. The warm connection from A carries B's request. Both the actual HTTP/2 protocol and shared connection identity are asserted, including the route's A origin for B's 421. The mitigation intercepts the response before OkHttp can use its automatic follow-up. There is one B request and no additional mirror call for 421. HTTP/2 503 with a zero hint instead produces the one permitted application-level failover. |
| Timeouts | A stalled HTTP response uses the production 4-second inactivity policy. Reduced-duration tests measure a stalled body, a queued call and a two-attempt total deadline with the last attempt clamped. A delayed body succeeds inside the budget. Monotonic elapsed times and realistic tolerance ranges are used. |
| Cancellation and shutdown | Precancelled calls, shared and retired discovery, queued calls, waiting headers, an active body, and a pending retry delay are covered. OkHttp cancellation and connection-release events are observed where the test makes those assertions. Independent HTTP/2 work succeeds while a sibling is parked or cancelled. Coroutine completion alone does not establish immediate TCP teardown. |
| Body limits and closures | Both endpoint limits are exercised below, at and above the cap with plain and transparently decompressed GZIP data. The suite also covers HTTP/1.1 chunked, empty and truncated bodies, abrupt mid-body closure and invalid GZIP. Terminal input errors leave the next mirror unused. Completion and release events provide closure evidence. |
| Connection pool and concurrency | An exchange sequence of 0 through 3 and the connection event identity show reuse across all four operations. A later successful request after unusable HTTP/1.1 exchanges uses another connection. HTTP/2 multiplexes overlapping country and station operations without mixing results. |

Controlled DNS cases substitute the resolver and cannot establish actual platform A/AAAA or reverse hostname behavior. A refused local port is a genuine connection refusal. Loopback does not provide a reliable model for an external TCP SYN/connect timeout. The production timeout values retain 3 seconds for DNS and connect, 4 seconds for read inactivity, 6 seconds per mirror, 15 seconds overall and a 10-minute monotonic DNS cache. The test records the actual production read duration and scaled observations for other limits. The full production-duration timeout matrix remains open.

## Integration and defect assessment

The expanded local suite exercised the approved transport behavior without a confirmed production defect requiring a source fix. During test development, the queued-timeout fixture initially assigned the blocking test request the same timeout as the catalog request. The blocker could expire first and release its dispatcher slot. The corrected fixture holds the blocker until the catalog call has timed out and then cancels it in cleanup. It verifies queue timeout, call cancellation and unchanged server request count without changing production timeout values.

### Build, repeated suites and package isolation

Windows validation used Temurin 25.0.5.1+2, Gradle and Wrapper 9.9.3, AGP 9.5.3, Kotlin and Compose compiler 2.4.21, D8/R8 9.5.29, Compose BOM 2026.02.01, JVM target 11 and SDK 24/37/37. All required Gradle commands used `--no-build-cache`.

| Command | Online | Clean offline |
|---|---|---|
| `clean` | PASS | PASS |
| `assembleDebug` | PASS | PASS |
| `testDebugUnitTest` | PASS, 151/151 | PASS, 151/151 |
| `lintDebug` | PASS, 0 errors and 20 warnings | PASS, 0 errors and 15 warnings |
| `assembleRelease` | PASS, R8 executed | PASS, R8 executed |
| `bundleRelease` | PASS | PASS |
| `connectedDebugAndroidTest` | PASS, 39/39 on API 37 | NOT RUN as part of the offline build |

The JVM total includes the existing 122 tests and 29 new integration tests. Android retains the existing 31 tests and adds eight integration tests. Seven of the Android tests share the same suite as JVM. A third, forced, targeted offline run executed the same 29 new JVM tests. Their JUnit testcase duration sums were 12.381 s, 13.727 s and 11.790 s in the online, offline full, and offline targeted runs. No intermittent failure appeared in those three consecutive executions. The final API 37 integration tests took 4.024 s in aggregate. The online Lint findings match the baseline exactly, including the three existing Gson `CheckResult` warnings.

The three JVM runs observed 1,003–1,004 ms while queued, 766–843 ms before failover on the stalled body, 1,601–1,602 ms for the clamped total operation, 4,022–4,070 ms for the production read inactivity and failover, and 1,020–1,044 ms for a valid one-second `Retry-After` delay. Scheduling and handshake overhead are included. [JUnit data and measurements](../audits/stage-1c/test-runs.txt)

Debug and release application compile/runtime graphs, build-tool and compiler graphs and both merged main manifests matched Stage 1B.5 byte for byte. Test graph comparison found the approved additions without replacements of baseline selections or artifacts. Existing permissions, exports, providers, OkHttp initialization, automatic EmojiCompat disablement and default network policies remain in force. [Resolved graphs](../audits/stage-1c/graphs.tsv)

| Package | Stage 1B.5 bytes | Stage 1C bytes | Delta bytes |
|---|---:|---:|---:|
| Debug APK | 12,675,126 | 12,675,126 | 0 |
| Unsigned release APK | 1,555,327 | 1,555,327 | 0 |
| Release AAB | 2,645,246 | 2,645,245 | −1 |

The production archives contain no test server, fixture or TLS helper classes, private test key files or test network-security configuration. The debug APK matches Stage 1B.5 in full. Release DEX and R8 mappings match Stage 1B.5. Comparing ZIP entries isolated the unsigned APK content delta to AGP's version-control metadata. The AAB also differs in ZIP entry order and the AAPT2 source path string pool (`ResourceTable.source_pool.data`). Other decoded resource table fields match. Online and clean offline package checksums match each other on this host. Independent reproducibility is unverified. [Package digests and DEX evidence](../audits/stage-1c/packages.tsv)

### Startup privacy and live Android catalog probe

The debug APK cold-launched on the existing API 37 emulator in a separate read-only session. The UI hierarchy confirmed `Hello Android!` without an app initialization crash. During the 30.001-second observation the app UID added 0 RX bytes and 0 TX bytes. The app process trace recorded 38 markers, no app font-provider request and no app-to-Play Services Binder transaction. The active Wi-Fi capture contained 85,384 device IPv4 TCP/UDP packets. The separate idle control contained 110,954. Both captures had zero Radio Browser DNS queries and matching TLS SNI. One device font-related hostname in the launch capture had no app attribution. The observation establishes the result for this startup window and route. [Startup observations](../audits/stage-1c/startup.tsv)

The separate manual API 37 probe used production platform discovery, default TLS and hostname verification, and the production repository. Temporary instrumentation in the isolated copy recorded only aggregate outcomes. It made exactly the two planned logical operations. The initial popular-station request with `limit=5`, `offset=0` stopped in discovery after 3,020 ms. It reached no TLS connection. The country request succeeded in 3,929 ms, discovered one valid mirror, negotiated HTTP/2 and returned 232 domain records. This confirms live Android access to the country catalog and the combined platform discovery path for that operation. Live popular-station access remains blocked by the observed discovery failure. The evidence does not establish a public-service outage or which address family answered. No manual retry was performed. [Sanitized live outcomes](../audits/stage-1c/live-summary.txt)

## Remaining verification and acceptance recommendation

Accept the catalog boundary for the verified local behavior, test dependency isolation and API 37 integration. The live country catalog passed. Treat live popular-station reachability, API 24 runtime, full default-duration measurements and independent distribution checks as open gates. Local TCP connect timeout was not reproduced. The elapsed-time assertions allow scheduler variance, and device capture does not identify every encrypted destination. No owner decision is needed for the implemented test-only integration.

Stage 1D can proceed independently on the playback boundary. Before connecting station metadata to playback or artwork, define destination, redirect, playlist, private-network and cleartext policies and audit the proposed dependencies. Keep production live catalog verification and distribution checks visible as separate gates.

## Acceptance criteria

| Criterion | Result |
|---|---|
| Test dependency security audit completed | PASS |
| Test dependency licensing verified | PASS |
| Production dependency graph unchanged | PASS |
| Test-only classes excluded from production packages | PASS |
| Real local HTTPS sockets exercised | PASS |
| Production request construction verified | PASS |
| Valid TLS handshake verified | PASS |
| Untrusted certificate rejected | PASS |
| Hostname mismatch rejected | PASS |
| Redirect restrictions verified | PASS |
| Controlled DNS discovery integration verified | PASS |
| Shared DNS cache behavior preserved | PASS |
| Actual mirror failover verified | PASS |
| Maximum mirror-attempt policy verified | PASS |
| HTTP rate limiting verified | PASS |
| HTTP 503 retry behavior verified | PASS |
| Actual read and call timeout behavior verified | PASS |
| Overall operation deadline verified | PASS |
| Actual network cancellation verified | PASS |
| Response resources closed | PASS |
| Decoded response-size bounds verified | PASS |
| Transparent GZIP behavior verified | PASS |
| Connection-pool reuse verified | PASS |
| Full network-to-domain pipeline verified | PASS |
| Repository concurrency verified | PASS |
| Deterministic Android network integration verified | PASS |
| Existing 122 JVM tests preserved | PASS |
| Existing 31 Android tests preserved | PASS |
| New integration tests passed | PASS |
| Repeated deterministic suite execution completed | PASS |
| Debug build passed | PASS |
| Release build passed | PASS |
| AAB generation passed | PASS |
| Actual R8 execution verified | PASS |
| Zero Lint errors | PASS |
| Clean offline build passed | PASS |
| Offline deterministic tests passed | PASS |
| Production startup privacy preserved | PASS |
| Production manifest unchanged | PASS |
| Existing models and UI preserved | PASS |
| Confirmed in-scope production defects resolved | PASS (no production defect confirmed in exercised scope) |
| Exact HTTP/2 connection-coalescing status-421 scenario | PASS |
| Expired certificate and invalid chain | PASS on JVM |
| Full production-duration timeout matrix | NOT VERIFIED (production read inactivity measured) |
| Actual platform A/AAAA and PTR procedure | PASS for the successful country operation (families not traced separately) |
| Actual Android live catalog access | PASS for countries, BLOCKED for popular stations |
| API 24 runtime | NOT VERIFIED |
| Independent F-Droid build | NOT VERIFIED |
| Distribution-wide licensing review | NOT VERIFIED |
| Future playback and artwork security | NOT VERIFIED |
| Future pagination metadata | NOT VERIFIED |
| Future server-side genre filtering | NOT VERIFIED |
