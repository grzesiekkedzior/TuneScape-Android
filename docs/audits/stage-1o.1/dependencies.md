# Release inventory, licensing and supply chain

## Resolution and verification

The Gradle wrapper ran offline with the committed [Stage 1J collector](../stage-1j/compare-graphs.gradle). All 13 graph reports and eight artifact fingerprint reports match [Stage 1K](../stage-1k/dependency-graphs.tsv) by SHA-256. [File digests and comparison](graph-comparison.tsv)

* [Selected modules](selected.tsv) gives group, artifact and exact selected version, comma-separated configurations and cached publisher POM license names, including parent lookup. It covers the root buildscript, Kotlin compiler and plugin scopes, release, debug, JVM and connected tests. The app buildscript export is empty. The two compiler plugin graphs share selections.
* [Android Lint](lint.tsv) records its separate worker. The two tables have no header. The 277 and 68 selections yield 290 distinct Maven coordinates together. They include version-management components such as BOMs. The 124 release runtime graph selections include constraints and platform entries.
* [Release artifacts](release.csv) records the 90 unique pre-R8 release artifact coordinates, binary SHA-256 and license evidence. The extra Core AAR row in the raw export has the identical digest. The distinct set matches the generated modules.txt. Post-shrinking code retention varies by class. [Notice hashes](notices.tsv) cover the 22 source and generated legal assets, with paths relative to assets.
* Version selection differs from declaration. Core KTX requests 1.10.1 and resolves 1.16.0. Activity Compose requests 1.8.0 and resolves 1.8.2. Lifecycle runtime KTX selects 2.10.0. The BOM selects the Compose family. Release includes Material 3, UI, preview support, Startup, Media3 1.11.1 including HLS, OkHttp Android 5.5.1, Okio 3.18.1, Gson 2.15.0, Kotlin stdlib 2.4.21, coroutines 1.9.0 and Guava 33.7.2-android. Test fixtures, JUnit, TLS test helpers and Compose tooling are separate. Module presence alone cannot establish dead classes. No clear unused direct implementation dependency was established. The empty listenablefuture shim provides dependency resolution compatibility.

## Advisory results · O-04

The audit submitted the public Maven name and exact version of each selected module to OSV querybatch, with no repository data. The combined reply had 290 results and zero continuation tokens. [Matched coordinates and IDs](osv.txt) · [OSV API](https://google.github.io/osv.dev/api/)

| Selected component | Scope | Advisory and exposure to assess |
| --- | --- | --- |
| commons-lang3 3.16.0 | Root and Lint | [CVE-2025-48924](https://github.com/advisories/GHSA-j288-q9x7-2f5v) recursive input handling |
| jose4j 0.9.5 | Root | [CVE-2024-29371](https://github.com/advisories/GHSA-3677-xxcr-wjqv) resource exhaustion on compressed input |
| bcpkix-jdk18on 1.80.2 | Root and Lint | [CVE-2026-5588](https://github.com/advisories/GHSA-wg6q-6289-32hp) library advisory |
| bcprov-jdk18on 1.80.2 | Root and Lint | [CVE-2026-8763](https://github.com/advisories/GHSA-9pwp-9qqc-pr26), [CVE-2026-12860](https://github.com/advisories/GHSA-cggx-vw4r-j93f), [CVE-2026-13506](https://github.com/advisories/GHSA-qp49-qgx5-5m26) provider advisories |
| jdom2 2.0.6 | Root | [CVE-2021-33813](https://github.com/advisories/GHSA-2363-cqg2-863c) XML external entities |
| httpclient 4.5.6 | Lint | [CVE-2020-13956](https://github.com/advisories/GHSA-7r82-7xv7-xcpj) request routing |

Six coordinates match eight advisories. Root selects httpclient 4.5.14. The release artifacts have zero OSV matches in this response. The scan cannot detect every vendored copy, unreported issue, platform decoder, native component or tool installed outside the resolved graphs. Rerun before publication with the ecosystem Maven, name group:artifact and version taken from the first column of each table. Preserve response order and check each page. The offline Gradle run did not refresh package metadata.

The Guava constraint selects 33.7.2-android for release and 33.7.2-jre for external build and Lint. The cached Kotlin compiler 2.4.21 JAR matched the SHA-256 in the [prior compiler review](../stage-1f6/guava-review.md). That review identified an affected shaded subset. Its reachability remains unverified. External constraints do not rewrite it. [Guava upstream advisory](https://github.com/google/guava/security/advisories/GHSA-xxph-c9ww-hj94)

## Redistribution assessment

The [project terms](../../../LICENSE) are GPL-3.0-only. All 90 primary runtime license declarations support Apache-2.0, including inherited Guava-family terms corroborated by the [binary and source review](../../licenses/stage-1d1/README.md). Preserve original attributions and applicable NOTICE content. The resolved graph contains no mandatory proprietary SDK, billing, ads, analytics or Play Services. The AndroidX packages supplied through Google Maven are open-source libraries. Price and repository ownership alone do not establish redistribution rights. [Apache compatibility with GPLv3](https://www.apache.org/licenses/GPL-compatibility.html)

The [project inventory](../../../THIRD_PARTY_LICENSES.md) and [maintenance procedure](../../stages/STAGE-1M.md) cover AndroidX, Media3 including Sonic, Kotlin derivatives, Gson, Guava, Error Prone, JSpecify, OkHttp and Okio. Preserve the exact Public Suffix List source, MPL-2.0 terms and notice separately. Retain the three OFL-1.1 font packages and respect reserved names. The three ZIP comparisons against the workspace matched every listed file. A notice hash proves delivery of that file. Full copyright reconstruction of every nested class and native object remains unverified. [Mozilla licensing FAQ](https://www.mozilla.org/en-US/MPL/2.0/FAQ/) · [OFL bundling guidance](https://openfontlicense.org/how-to-use-the-ofl/)

Tool and test declarations also include MIT, BSD, EDL, Bouncy Castle, Apache/LGPL alternatives, MPL 1.1 for juniversalchardet and EPL 1.0 for test-only JUnit. Keep them outside the shipped app and review their own terms before redistributing tools or tests. Maven declarations do not establish exact source provenance for shaded components. Lint and test-only components have separate distribution scope.

The Android platform supplies SQLite, media codecs, system trust, alarms and fonts. The SDK, build tools and emulator have separate terms. Android Auto and Assistant are optional external hosts identified by package and signer. Google Play distribution and vendor hardware are separate platform dependencies. Phone playback has no mandatory proprietary service in the reviewed graph. Physical codec behavior, codec patent questions, rights to broadcast listings, station audio and logos, independent F-Droid buildability and channel approval are unverified. Supply complete corresponding source, build instructions and applicable notices with each distribution. No dependency change was made or proposed as automatically approved.
