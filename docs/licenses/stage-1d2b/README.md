# Stage 1D.2B license evidence

## Application runtime

The 18 updated Lifecycle `2.10.0` and five SavedState `1.4.0` selections are official AndroidX Apache-2.0 publications. The published POMs identify the license and the binary and source archives carry AndroidX license entries. Preserve the applicable Apache-2.0 text, Android Open Source Project copyright and upstream attribution in redistribution. The project remains GPL-3.0-only. [AndroidX license](https://android.googlesource.com/platform/frameworks/support/+/androidx-main/LICENSE.txt) · [Retained Apache-2.0 text](../stage-1d1/Media3-1.11.1-Apache-2.0.txt) · [Archive notices by artifact](../../audits/stage-1d2b/archive-inspection.tsv)

Android Guava `33.7.2-android` and its notices, Media3, Gson, OkHttp and Okio are covered by the existing third-party inventory. The OkHttp Public Suffix List's MPL-2.0 obligations still apply. Final distribution-wide license verification is tracked separately. [Third-party inventory](../../../THIRD_PARTY_LICENSES.md)

## Build tooling

| Artifact | License and attribution |
| --- | --- |
| Guava `33.7.2-jre` and FailureAccess `1.0.3` | Apache-2.0, Guava Authors. [Tagged upstream source](https://github.com/google/guava/tree/v33.7.2) |
| Error Prone Annotations `2.50.0` | Apache-2.0, Error Prone Authors. [Tagged license](https://github.com/google/error-prone/blob/v2.50.0/COPYING) |
| J2ObjC Annotations `3.1` | Apache-2.0, Google. [Published sources](https://repo.maven.apache.org/maven2/com/google/j2objc/j2objc-annotations/3.1/) |
| JSpecify `1.0.1` | Apache-2.0, JSpecify Authors. [Tagged license](https://github.com/jspecify/jspecify/blob/v1.0.1/LICENSE) |
| Checker Qual `3.43.0` | MIT, Checker Framework developers. [License from the published JAR](Checker-Qual-3.43.0-LICENSE.txt) · [Maven publication](https://repo.maven.apache.org/maven2/org/checkerframework/checker-qual/3.43.0/) |

The root buildscript and Lint resolve JVM artifacts outside the shipped app runtime. Preserve copyright and notices if distributing the tools. The root retains the existing and separately requested JSR-305 `3.0.2`. Checker Qual and JSR-305 leave the independent Lint graph after Guava removes those requests. [Artifact integrity](../../audits/stage-1d2b/artifact-integrity.tsv) · [Historical candidate evidence](../stage-1d2a/README.md) · [Resolved dependency delta](../../audits/stage-1d2b/tooling-graph-deltas.tsv)
