# Stage 1D.1 candidate license evidence

This audit covers the isolated Media3 1.11.1 candidate and its added or changed runtime artifacts. The production third-party inventory is unchanged.

| Publisher or artifact group | Evidence |
| --- | --- |
| AndroidX Media3 1.11.1, including optional module previews | Google Maven POMs declare Apache-2.0. The official 1.11.1 tag provides the checked-in license text. The archives have source attributions and no standalone notice file. [Upstream source and license](https://github.com/androidx/media/tree/1.11.1) |
| AndroidX ExifInterface 1.3.6 | The exact binary and source were retrieved from Google Maven. The POM declares Apache-2.0 and the sources credit the Android Open Source Project. [Publisher release notes](https://developer.android.com/jetpack/androidx/releases/exifinterface) |
| Guava 33.7.2-android and failureaccess 1.0.3 | Maven metadata and the embedded `META-INF/LICENSE` in the matching binary and source archives show Apache-2.0. The files are byte-identical to the checked-in text. The rejected default selections are recorded in the archive and integrity audit. [Guava release and source](https://github.com/google/guava/releases/tag/v33.7.2) · [Failureaccess Maven publication](https://repo.maven.apache.org/maven2/com/google/guava/failureaccess/1.0.3/) |
| Guava ListenableFuture compatibility shim | The published shim contains no class files and has no source JAR. Its effective publisher metadata declares Apache-2.0. Guava provides the interface implementation in the selected graph. [Published shim](https://repo.maven.apache.org/maven2/com/google/guava/listenablefuture/9999.0-empty-to-avoid-conflict-with-guava/) |
| JSpecify 1.0.1 | The POM declares Apache-2.0. The license from the matching upstream tag is byte-identical to the checked-in text. [Tagged upstream license](https://github.com/jspecify/jspecify/blob/v1.0.1/LICENSE) |

The shared text has SHA-256 `cfc7749b96f63bd31c3c42b5c471bf756814053e847c10f3eb003417bc523d30`. The archive inventory records source copyright by artifact, including the Sonic Library attribution in Media3. The inspected binary and source artifacts had no separate NOTICE file and bundled no native library. Preserve upstream distribution terms and source attributions if these dependencies are later integrated. [Apache-2.0 text](Media3-1.11.1-Apache-2.0.txt) · [Archive and copyright audit](../../audits/stage-1d1/archive-evidence.txt) · [Artifact integrity](../../audits/stage-1d1/integrity.tsv)

Apache-2.0 permits the proposed inclusion in a GPLv3 work under the applicable attribution terms. See the stage report for the separate distribution and codec questions. [Apache Software Foundation GPL compatibility](https://www.apache.org/licenses/GPL-compatibility.html)
