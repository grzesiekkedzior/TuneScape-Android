\# Third-Party Licenses



TuneScape-Android is licensed under GPL-3.0-only.



Third-party components retain their respective licenses and copyright notices.



\## Runtime Dependencies



| Component | License |

|---|---|

| AndroidX | Apache-2.0 |

| Jetpack Compose | Apache-2.0 |

| Material 3 | Apache-2.0 |

| Kotlin Standard Library | Apache-2.0 |

| Kotlin Coroutines | Apache-2.0 |

| Kotlin Serialization | Apache-2.0 |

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

