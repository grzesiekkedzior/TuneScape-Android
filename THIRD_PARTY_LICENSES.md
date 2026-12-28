\# Third-Party Licenses



TuneScape-Android is licensed under GPL-3.0-only.

## Bundled font

Black Ops One Regular, version 1.003, is distributed unmodified under the SIL Open Font License 1.1.
The copyright holder is Sorkin Type Co (2011–2012). The reserved font names in the supplied
font metadata are “Black Ops” and “Black Ops One”. The historical OFL notice identifies
Sorkin Type Co (2011) and reserves “Black Ops”. Both notices are preserved.

- [Pinned Google Fonts distribution, revision 35b26b31773a8ca372d6430899d705822e021699](https://github.com/google/fonts/tree/35b26b31773a8ca372d6430899d705822e021699/ofl/blackopsone)
- [Packaged OFL 1.1 text](app/src/main/assets/licenses/black-ops-one/OFL.txt)
- [Original FONTLOG](app/src/main/assets/licenses/black-ops-one/FONTLOG.txt)
- [Distribution metadata](app/src/main/assets/licenses/black-ops-one/METADATA.pb)
- [Asset provenance and binary hashes](docs/design/assets/last-signal/README.md)

The font retains OFL 1.1. The application source and original project graphics remain GPL-3.0-only.

Orbitron Medium and Bold, version 2.001, are distributed as unmodified static TrueType
fonts under the SIL Open Font License 1.1. Copyright 2018 The Orbitron Project Authors
(https://github.com/theleagueof/orbitron), with Reserved Font Name “Orbitron”.
The original typeface designer is Matt McInerney. The upstream distribution's notices
are included in each application package.

- [Pinned upstream revision f16482824e0ce4d008dee59b9b632e9ce9663359](https://github.com/googlefonts/orbitron-vf/tree/f16482824e0ce4d008dee59b9b632e9ce9663359)
- [Packaged OFL 1.1 text](app/src/main/assets/licenses/orbitron/OFL.txt)
- [Original authors](app/src/main/assets/licenses/orbitron/AUTHORS.txt)
- [Original contributors](app/src/main/assets/licenses/orbitron/CONTRIBUTORS.txt)
- [Odyssey asset provenance and binary hashes](docs/design/assets/odyssey/README.md)

Orbitron retains the OFL 1.1. The original Odyssey icon paths and generated receiver
illustration are project assets distributed under GPL-3.0-only.

VT323 Regular, version 2.000, is distributed unmodified under the SIL Open Font
License 1.1. Copyright 2011 The VT323 Project Authors (peter.hull@oikoi.com).
Peter Hull and Jacques Le Bailly are identified in the upstream author file.
Phosphor and Amber share a single copy of the static TrueType font.

- [Pinned upstream revision 9bd4b3f69887fd960d51d07602db60a28a789145](https://github.com/phoikoi/VT323/tree/9bd4b3f69887fd960d51d07602db60a28a789145)
- [Packaged OFL 1.1 text](app/src/main/assets/licenses/vt323/OFL.txt)
- [Original author list](app/src/main/assets/licenses/vt323/AUTHOR.txt)
- [Original contributor list](app/src/main/assets/licenses/vt323/CONTRIBUTORS.txt)
- [Shared terminal asset provenance and binary hashes](docs/design/assets/terminal/README.md)

The shared terminal receiver, scanline drawing, waveform and icons are original
project source distributed under GPL-3.0-only.



Third-party components retain their respective licenses and copyright notices.



\## Runtime Dependencies



| Component | License |

|---|---|

| AndroidX | Apache-2.0 |

| Jetpack Compose | Apache-2.0 |

| Material 3 | Apache-2.0 |

| Kotlin Standard Library | Apache-2.0 |

| Kotlin Coroutines | Apache-2.0 |

| Kotlin Serialization Core (AndroidX transitive dependency) | Apache-2.0 |
| Gson | Apache-2.0 |
| Error Prone Annotations | Apache-2.0 |

| JetBrains Annotations | Apache-2.0 |

| Guava ListenableFuture | Apache-2.0 |

| JSpecify | Apache-2.0 |



\## Development and Testing



| Component | License |

|---|---|

| Gradle | Apache-2.0 |

| Android Gradle Plugin | Apache-2.0 |

| JUnit 4 | EPL-1.0 |

| AndroidX Test | Apache-2.0 |

| Espresso | Apache-2.0 |



Development and testing dependencies are evaluated separately from runtime dependencies.



\## Android SDK



The official Android SDK is available at no cost. Its components are subject to their respective licenses and applicable SDK terms.



\## Dependency Policy



\- Only free and open-source runtime dependencies are permitted.

\- All new dependencies must be reviewed for license compatibility with GPL-3.0-only.

\- Proprietary runtime dependencies are prohibited.

\- Advertising and tracking SDKs are prohibited.

\- Google Play Services must not be required for application functionality.

\- Required third-party license texts and copyright notices must be preserved.



\## License References



\- \[GNU GPL v3](https://www.gnu.org/licenses/gpl-3.0.html)

\- \[Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0)

\- \[Eclipse Public License 1.0](https://www.eclipse.org/legal/epl-v10.html)



\## Audit Status



Initial runtime dependency review completed on 2026-12-03.



Dependency report: \[dependencies-release.txt](docs/dependencies-release.txt).



Artifact-level license verification, complete third-party notices, build toolchain review, and F-Droid compliance verification remain pending.

### Stage 1B.2A audit update (2026-12-04)

No new dependency entered the application graph. The audit verified the following existing artifacts using published Maven metadata, downloaded archive contents and SHA-256 comparison with the existing Gradle cache.

| Existing artifacts | License and provenance |
|---|---|
| `org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0`, `org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.9.0` | Apache-2.0. [Upstream tagged license](https://github.com/Kotlin/kotlinx.coroutines/blob/1.9.0/LICENSE.txt). Both Maven Central SHA-256 values matched the audited archives. |
| `org.jetbrains.kotlinx:kotlinx-serialization-core-jvm:1.7.3` | Apache-2.0. [Upstream tagged license](https://github.com/Kotlin/kotlinx.serialization/blob/v1.7.3/LICENSE.txt). The Maven Central SHA-256 matched the audited archive. |
| `androidx.annotation:annotation-jvm:1.9.1`, `androidx.startup:startup-runtime:1.1.1` | Apache-2.0. [AndroidX source and license](https://android.googlesource.com/platform/frameworks/support/+/androidx-main/LICENSE.txt). The Google Maven SHA-256 values matched. Annotation includes an embedded license. Startup 1.1.1 license provenance is its Google Maven POM and upstream source. |
| `org.jetbrains.kotlin:kotlin-stdlib:2.2.10` | Apache-2.0 in the publisher's POM. [Upstream tagged license](https://github.com/JetBrains/kotlin/blob/v2.2.10/license/LICENSE.txt). Maven Central did not provide a SHA-256 sidecar. The independently downloaded archive matched the local cache. |

OkHttp 5.1.0, Kotlin Serialization JSON 1.7.3 and AndroidX Startup 1.2.0 were reviewed as candidates or candidate transitives without accepting them into the app. Preserve the applicable upstream license texts, copyright and attribution and any relevant NOTICE content before distributing selected artifacts. No standalone NOTICE files were found in the archives reviewed for this stage. A complete inventory of the existing application's artifact notices and F-Droid build compliance remains pending. [Stage 1B.2A findings](docs/stages/STAGE-1B.2A.md) · [License copies](docs/licenses/stage-1b2a/README.md)

### Stage 1B.2A.2 toolchain and runtime update (2026-12-05)

TuneScape remains GPL-3.0-only. The sole change to the selected application and test runtime components is `org.jetbrains.kotlin:kotlin-stdlib` from 2.2.10 to **2.4.21**. Its JAR matched an independent Maven Central download. The POM declares Apache-2.0. The tagged source also identifies the following contributions to common and JVM code. Retain their attribution and applicable license terms with redistributions. [Artifact hashes and sources](docs/audits/stage-1b2a2/kotlin-artifacts.txt) · [Upstream component attributions](https://github.com/JetBrains/kotlin/blob/v2.4.21/license/README.md)

| Runtime code | Attribution | License evidence |
|---|---|---|
| Kotlin standard library | JetBrains and the Kotlin Programming Language contributors | [Apache-2.0](docs/audits/stage-1b2a2/notices/kotlin-LICENSE.txt) · [Copyright](docs/audits/stage-1b2a2/notices/kotlin-COPYRIGHT.txt) |
| Collections derived from GWT | Google Inc., 2007–08 | [Apache-2.0](docs/audits/stage-1b2a2/notices/kotlin-gwt_license.txt) |
| JVM unsigned arithmetic derived from Guava | The Guava Authors, 2011 | [Apache-2.0](docs/audits/stage-1b2a2/notices/kotlin-guava_license.txt) |
| Time code derived from ThreeTen Backport | Stephen Colebourne and Michael Nascimento Santos, 2007–present | [BSD-3-Clause and copyright](docs/audits/stage-1b2a2/notices/kotlin-threetenbp_license.txt) |
| JVM math derived from Boost | Eric Ford and Hubert Holin, 2001 | [Boost Software License 1.0](docs/audits/stage-1b2a2/notices/kotlin-boost_LICENSE.txt) |

| Build tool | License and redistribution evidence |
|---|---|
| Kotlin compiler, KGP and Compose compiler 2.4.21 | JetBrains code is Apache-2.0. The compiler distribution has its own NOTICE. KGP includes third-party notices for Apache Commons Compress and Playwright, including package-level notices for dependencies in the JavaScript bundles. Preserve the legal files embedded in the exact artifacts if redistributing the tools. [Compiler NOTICE](docs/audits/stage-1b2a2/notices/kotlin-NOTICE.txt) · [Embedded components and notice paths](docs/audits/stage-1b2a2/kotlin-bundles.txt) |
| Gradle Wrapper and distribution 9.9.4 | The checked-in Wrapper JAR contains its Apache-2.0 license. Both generated scripts carry their upstream license headers. The distribution includes separately licensed components, with terms identified in its LICENSE and NOTICE. Preserve these files when redistributing Gradle. [Distribution LICENSE](docs/audits/stage-1b2a2/notices/gradle-LICENSE.txt) · [Distribution NOTICE](docs/audits/stage-1b2a2/notices/gradle-NOTICE.txt) · [Earlier components and sources](docs/audits/stage-1b2a2/gradle-license-sources.txt) · [9.9.4 bundled component changes](docs/stages/STAGE-1O.2C.1.md#distribution-inventory) |
| Eclipse Temurin 25.0.5.1+2 | The build uses a user-local OpenJDK distribution under GPL-2.0 with the Classpath Exception where designated. Its `legal/` tree includes the assembly exception and per-module third-party notices. Keep these with any redistributed JDK. [Official release](https://github.com/adoptium/temurin25-binaries/releases/tag/jdk-25.0.5.1%2B2) · [Verified archive and license digest](docs/audits/stage-1b2a2/integrity.txt) |

These build tools are outside the application's release runtime graph. Distribution-wide attribution for the pre-existing app dependencies and independent F-Droid verification remain open. [Migration and validation report](docs/stages/STAGE-1B.2A.2.md)

### Stage 1B.2A.3 candidate license audit (2026-12-05)

The evaluated OkHttp 5.5.1, Okio 3.18.1, Kotlin Serialization JSON and Core 1.13.0, Coroutines Android and Core JVM 1.9.0, AndroidX Startup 1.2.0 and AndroidX Annotation JVM 1.10.0 published POMs declare Apache-2.0. Their selected AAR and JAR archives and matching sources were verified. OkHttp also bundles the Public Suffix List under MPL-2.0. The packaged database matches the tagged list and its upstream NOTICE is preserved. These terms allow use alongside the GPL-3.0-only project, with attribution and source availability for redistribution. [Artifact audit](docs/audits/stage-1b2a3/artifacts.tsv) · [License and notice evidence](docs/licenses/stage-1b2a3/README.md)

The candidate dependency declarations were rolled back at that stage following the startup traffic finding. [Stage 1B.2A.3 results](docs/stages/STAGE-1B.2A.3.md)

### Stage 1B.2A.5 production integration (2026-12-05)

Stage 1B.2A.5 declared OkHttp 5.5.1, Kotlin Serialization JSON 1.13.0, Kotlin Coroutines Android 1.9.0 and AndroidX Startup 1.2.0. The Startup declaration makes the existing provider class visible during compilation. At that stage the resolved components and archive hashes matched the evaluated candidate. OkHttp Android and Okio JVM, the JSON and Core JVM artifacts, Coroutines Android and Core JVM, AndroidX Startup and the selected AndroidX Annotation runtime artifact are Apache-2.0. The variant and integrity reports identify compile and test variants separately. [Historical selected variants](docs/audits/stage-1b2a5/selected-variants.tsv) · [Historical artifact integrity](docs/audits/stage-1b2a5/artifact-integrity.tsv)

Retain the upstream copyright, attribution, Apache-2.0 texts and applicable notices with distributions. The published OkHttp Android AAR and the app packages contain the same MPL-2.0 Public Suffix List database identified in Stage 1B.2A.3. Keep the corresponding list source available and include its MPL-2.0 terms and NOTICE when redistributing the database. The project's own code remains GPL-3.0-only. [License texts, notices and matching source](docs/licenses/stage-1b2a3/README.md) · [Packaged asset integrity](docs/audits/stage-1b2a5/packages.txt)

The existing Compose and EmojiCompat licenses remain applicable. The manifest disables automatic EmojiCompat font lookup. The release graph remains free of a mandatory Google Play Services SDK or proprietary runtime service. The Gradle, JDK and Kotlin build-tool inventories remain separate, as do the unit-test and instrumentation dependencies. Distribution-wide attribution for pre-existing artifacts and independent F-Droid build verification remain open. [Toolchain notices](docs/stages/STAGE-1B.2A.2.md) · [Final integration audit](docs/stages/STAGE-1B.2A.5.md)

### Stage 1B.3B streaming parser integration (2026-12-06)

The current runtime resolves Gson 2.15.0 and Error Prone Annotations 2.50.0 under Apache-2.0. Gson credits Google Inc., the Android Open Source Project and the Gson authors. The annotations credit the Error Prone Authors. Retain the original copyright notices and Apache-2.0 text in distributions that include these components. The exact upstream sources and license evidence from Stage 1B.3A apply to the production selections. [License and source evidence](docs/licenses/stage-1b3a/README.md) · [Maven Central source and binary provenance](docs/audits/stage-1b3a/artifact-integrity.tsv)

AndroidX SavedState and Lifecycle ViewModel SavedState select Kotlin Serialization Core and Core JVM 1.7.3 with their BOM. The direct Kotlin Serialization JSON library was removed. The GPL-3.0-only project license and the OkHttp Public Suffix List's MPL-2.0 redistribution obligations still apply. The selected application runtime graph contains free and open-source components and adds no advertising, analytics, tracking, paid-service dependency or mandatory Google Play Services. [Current release inventory](docs/dependencies-release.txt) · [Production acceptance and security refresh](docs/stages/STAGE-1B.3B.md)

### Stage 1C test dependencies

The JVM test and Android instrumentation classpaths use MockWebServer3 5.5.1 and OkHttp TLS 5.5.1 under Apache-2.0. Preserve the upstream copyright headers and license when redistributing test artifacts. These libraries and their test certificates are outside the production packages. Existing runtime components and their license obligations remain unchanged. [Test license and attribution](docs/licenses/stage-1c/README.md) · [Artifact integrity](docs/audits/stage-1c/artifacts.tsv)

### Stage 1D.2 foreground playback integration

The release selects AndroidX Media3 1.11.1. ExoPlayer and the OkHttp data source are direct. Common, Container, Database, DataSource, Decoder and Extractor share the same version transitively. ExifInterface 1.3.6, Guava 33.7.2-android, FailureAccess 1.0.3, the empty ListenableFuture compatibility shim and JSpecify 1.0.1 are also selected. These artifacts are Apache-2.0 and match the production artifact hashes recorded in the Stage 1D.1 audit. The exact Guava constraint mitigates CVE-2026-102554. [Current release inventory](docs/dependencies-release.txt) · [Resolved artifact matches](docs/audits/stage-1d2/artifact-match.tsv) · [Guava advisory](https://github.com/google/guava/security/advisories/GHSA-xxph-c9ww-hj94)

Retain the upstream copyright, notices and Apache-2.0 license when redistributing these components. Attribution evidence covers the Android Open Source Project, the Sonic Library, Guava authors and JSpecify authors. The player uses Android platform codecs and the audited modules supply no native codec binary. The original, generated MP3 and AAC-LC tones are test assets under the project's GPL-3.0-only terms. Existing OkHttp Public Suffix List obligations still apply. The licensing of the selected software and any separate distribution or codec considerations are tracked independently. [License text and attribution](docs/licenses/stage-1d1/README.md)

### Stage 1D.2B Lifecycle and build-tool remediation

The app's AndroidX Lifecycle `2.10.0` and SavedState `1.4.0` selections are Apache-2.0. Retain the AndroidX license and copyright notices. Existing runtime attribution, including Media3, Android Guava, Gson, OkHttp and Okio, and the MPL-2.0 Public Suffix List obligations continue to apply. The project license remains GPL-3.0-only. [Current release inventory](docs/dependencies-release.txt) · [AndroidX and tooling license evidence](docs/licenses/stage-1d2b/README.md)

The root buildscript and independent Android Lint worker select the external Guava `33.7.2-jre` artifact (Apache-2.0). FailureAccess `1.0.3`, Error Prone Annotations `2.50.0`, J2ObjC Annotations `3.1` and JSpecify `1.0.1` are Apache-2.0. The root buildscript retains Checker Qual `3.43.0` (MIT). These are tooling selections outside the app package. [Tooling artifact and license evidence](docs/licenses/stage-1d2b/README.md)

### Stage 1D.3 media session service

The release selects Media3 Session `1.11.1`, AndroidX Lifecycle Service `2.10.0`, AndroidX Media `1.7.0` and AndroidX Concurrent Futures `1.2.0`. All four Google Maven publications declare Apache-2.0. Preserve the Android Open Source Project attribution and the applicable license text. GPL-3.0-only project licensing and existing third-party obligations continue to apply. [Stage 1D.3 licenses](docs/licenses/stage-1d3/README.md) · [Publisher hashes](docs/audits/stage-1d3/artifact-integrity.tsv)

## Stage 1I.4A.3 — Media3 HLS

The official `androidx.media3:media3-exoplayer-hls:1.11.1` module is published by the Android Open Source Project under Apache-2.0. Retain the source attribution and the existing [Apache-2.0 license text](docs/licenses/stage-1d1/Media3-1.11.1-Apache-2.0.txt). The audited AAR and source JAR carry no standalone NOTICE. Its existing ExoPlayer, AndroidX Annotation and Concurrent Futures dependencies retain their previously reviewed terms. The TuneScape source and original synthetic test fixtures remain GPL-3.0-only. [Published POM and artifact evidence](docs/audits/stage-1i4a1/dependency-audit.md)


## Stage 1M offline redistribution

The application packages the resolved release artifacts list with the shared Apache-2.0
terms, Kotlin embedded notices, Public Suffix List source and MPL terms, and the original
font notices. See [maintenance and audit scope](docs/stages/STAGE-1M.md).
