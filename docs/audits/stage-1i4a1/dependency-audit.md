# Media3 1.11.1 HLS candidate

The official coordinate is `androidx.media3:media3-exoplayer-hls:1.11.1`. Google Maven supplied POM, Gradle module metadata, AAR and the matching sources JAR. The `.module` published SHA-256 values matched the downloaded AAR and sources. The POM declares Apache-2.0 and identifies AndroidX Media as upstream. [Official module guidance](https://developer.android.com/media/media3/exoplayer/hls) · [Published POM](https://dl.google.com/dl/android/maven2/androidx/media3/media3-exoplayer-hls/1.11.1/media3-exoplayer-hls-1.11.1.pom) · [Published Gradle metadata](https://dl.google.com/dl/android/maven2/androidx/media3/media3-exoplayer-hls/1.11.1/media3-exoplayer-hls-1.11.1.module) · [Upstream](https://github.com/androidx/media)

| Item | Bytes | SHA-256 |
|---|---:|---|
| POM | 1,926 | `b6f009ec8863fe6f6cbd70d80f331bb7737f13c1fa610fd4b385f9971c7d8b2b` |
| `.module` | 3,487 | `6c93a1be0dda47d7a58c7a0f1cef32b5b9c2581ed386efcfa85fc6f81a7e5442` |
| AAR | 263,835 | `bd7aeac8dc60b3ee926eddbe05e29f27dc53c81514cae3271b2edab693f34262` |
| Sources JAR | 173,444 | `27f36d1714018c7b2a17656f8b5fbf3e93b6bec72aac82990c9ae0fab34a3160` |

| Runtime edge in official metadata | Already resolved in accepted Stage 1I.3 Release runtime |
|---|---|
| `androidx.media3:media3-exoplayer:1.11.1` | 1.11.1 |
| `androidx.annotation:annotation:1.6.0` | 1.10.0, with its existing `annotation-jvm` edge |
| `androidx.concurrent:concurrent-futures:1.2.0` | 1.2.0 |

The accepted graph already includes all three dependencies and their transitive closures. Published requirements identify the HLS artifact as the only expected addition, assuming the frozen resolution. Re-resolve and compare every variant when the owner approves integration. The AAR manifest declares minimum API 23 and contains neither a permission declaration nor components. The checked archive has a `classes.jar`, an empty `R.txt`, build metadata and external annotations. It contains no `.so`, JNI directory, raw resources or network SDK. Confirm final merged manifests and archive contents after integration. The AAR and its source JAR do not carry a standalone `NOTICE` entry. Preserve source copyright and any applicable upstream notices and the Apache-2.0 text in the release inventory, update `THIRD_PARTY_LICENSES.md`, and retain GPL-3.0-only project licensing. Apache-2.0 is compatible with GPLv3. [FSF license compatibility](https://www.gnu.org/licenses/license-list.html#apache2) · [Accepted Stage 1I.3 graphs](../stage-1i3/dependency-graphs.tsv)

Extracting the module's JAR and running standalone D8 with `--min-api 24` gave a 301,736-byte DEX. Compression at zlib level 6 gave 136,402 bytes. This is a scale estimate for Java bytecode before app-specific R8, packaging, split and compression decisions. The actual APK and AAB growth remains unmeasured. No application dependency was added and no HLS code was included in the audited application builds. A native decoder extension is deferred. Its need, ABI packaging, patch tracking, LGPL/GPL and codec configuration would need separate evidence and owner approval.
