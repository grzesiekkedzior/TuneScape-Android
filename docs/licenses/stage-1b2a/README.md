# Stage 1B.2A license evidence

These are source license texts and embedded license copies collected during the dependency review. The evidence includes baseline components and candidates whose binaries were kept outside the repository. See the [license provenance report](../../audits/stage-1b2a/license-provenance.txt) for publisher URLs and license text hashes, and the [artifact intake](../../audits/stage-1b2a/artifact-intake.txt) for archive entries and hashes.

| Text | Applies to reviewed components |
|---|---|
| [Kotlin license](kotlin-2.2.10-LICENSE.txt) | Existing Kotlin stdlib 2.2.10. |
| [Kotlin Coroutines license](kotlinx-coroutines-1.9.0-LICENSE.txt) | Existing Coroutines Android and Core JVM 1.9.0. |
| [Kotlin Serialization license](kotlinx-serialization-1.7.3-LICENSE.txt) | Existing Serialization Core JVM 1.7.3 and candidate JSON JVM 1.7.3. |
| [OkHttp license](okhttp-5.1.0-LICENSE.txt) | Candidate root, Android and JVM artifacts 5.1.0. |
| [Okio license](okio-3.15.0-LICENSE.txt) | Candidate transitive Okio JVM 3.15.0. |
| [AndroidX Annotation embedded license](annotation-jvm-1.9.1-LICENSE.txt) | Existing Annotation JVM 1.9.1. |
| [AndroidX Startup embedded license](startup-runtime-1.2.0-LICENSE.txt) | Candidate Startup 1.2.0. The baseline Startup 1.1.1 archive lacks a standalone embedded license. Its license is established by its published Google Maven POM and [AndroidX's source license](https://android.googlesource.com/platform/frameworks/support/+/androidx-main/LICENSE.txt). |

The archive review found no standalone NOTICE files in the audited entries. The source licenses and any applicable upstream copyright and attribution notices retain their original terms. A separate distribution-wide notice inventory is still required.
