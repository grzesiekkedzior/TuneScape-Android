# Stage 1D.2A build-tool candidate licenses

The proposed JRE artifacts are outside the application runtime. No candidate dependency was retained in the accepted build configuration.

| Candidate artifact | Publisher license and attribution |
| --- | --- |
| Guava 33.7.2-jre and FailureAccess 1.0.3 | Apache-2.0. Retain the embedded license and Guava Authors attribution. The embedded Apache text matches the text retained in Stage 1D.1. [Tagged upstream source](https://github.com/google/guava/tree/v33.7.2) |
| Error Prone Annotations 2.50.0 | Apache-2.0. Retain the Error Prone Authors' attribution. [Upstream license](https://github.com/google/error-prone/blob/v2.50.0/COPYING) |
| J2ObjC Annotations 3.1 | Apache-2.0. Preserve Google's source headers and the applicable upstream license. [Maven source publication](https://repo.maven.apache.org/maven2/com/google/j2objc/j2objc-annotations/3.1/) |
| JSpecify 1.0.1 | Apache-2.0. Retain the JSpecify Authors' attribution. [Tagged license](https://github.com/jspecify/jspecify/blob/v1.0.1/LICENSE) |
| Checker Qual 2.5.8 | MIT in the version-specific Maven POM. Preserve the Checker Framework contributors' attribution and applicable MIT terms. [Published POM and sources](https://repo.maven.apache.org/maven2/org/checkerframework/checker-qual/2.5.8/) |

The official Lifecycle AARs inspected for the registry comparison are AndroidX Apache-2.0 publications. Registry copies and temporary fixtures remain outside tracked production sources. [AndroidX license](https://android.googlesource.com/platform/frameworks/support/+/androidx-main/LICENSE.txt)

Publisher coordinates, integrity checks and archive notices are recorded with the candidate. Existing project and build-tool notices are unchanged. [Artifact evidence](../../audits/stage-1d2a/artifact-integrity.tsv) · [Retained Apache license](../stage-1d1/Media3-1.11.1-Apache-2.0.txt)
