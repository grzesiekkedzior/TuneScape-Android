# Stage 1P.2A — Release Candidate Integrity & Provenance

**PASS WITH LIMITATIONS for local correspondence. SC-06 open. Stage 1P.2B blocked. Publication on hold.**

The owner authorized only this comparison while [1P.1](STAGE-1P.1.md) remains open. This limited sequencing exception defers the additional encrypted offline backup and recovery verification to the owner. It preserves all signing and recovery requirements and the [1P.1A decisions](../audits/stage-1p.1/assessment.md). No further production signing, 1P.2B, 1P.2C, 1P.3 or publication is authorized. Stage 1L remains deferred. GPL-3.0-only and the feature freeze continue.

## Artifact and source

Started on feature/architecture-foundation at d14a859d70aed1b35176a0094bc847670dde264f, tracking origin at the same commit. No tracked changes. Untracked PRIVACY.md and app/release/ (mapping.txt and output-metadata.json, APK ignored). The production input was app/release/app-release.apk. The project release output matched it. The owner's separate archive and private signing location were outside this check.

* 4,898,787 bytes, SHA-256 `32D301B435087B7EF4016E3B9193EE074EE541A5BD2C795522E339B738DC8088` before and after. Exact owner match. Reuse [SC-07 verification](../audits/stage-1p.1/signing.md#production-review) bound to that digest. One RSA-2048 certificate, SHA-256 `8C10E25A8B7B4EF5239962AC93DE536DB16734E01840F8A1A9B22EEABB4F2912`. V2 verified for APIs 24–37. No verified v1, v3, v3.1 or v4. V2 covers the minimum API. Prior negative controls retained.
* Release metadata and packaged manifest agree on io.github.grzesiekkedzior.tunescape, 1.0.0 (1), min 24, target and compile 37, no debuggable or testOnly flag. Existing minification and resource optimization retained. The target is not a maximum SDK.
* **Future tag target** `e9518296ef2a1275d248b9a48c6e640676157357`. The signed META-INF/version-control-info.textproto records this Git revision. The production timestamp (20:50 local) falls between that commit and 8fe49ff. The three subsequent commits 8fe49ff, 18451c6 and d14a859 touch README and docs only. No code, asset, dependency or build delta. Later privacy and release documents need separate delivery with the corresponding source.
* Rechecked the [33 historical rows](../audits/stage-1p.1/payload.tsv). All 32 non-VCS rows match directly. Substituting parent 4643caf for e951829 using full IDs in the 120-byte revision entry in memory reproduces the remaining digest. The parent delta is .gitignore and audit documentation. Historical [A/B](../audits/stage-1p.1/hashes.tsv) on one host lack a retained complete archive here. The reconstruction below establishes a new comparison, leaving historical unmeasured bytes unknown.

## SC-06 local reconstruction

One detached local clone at the target, separate outputs and project state, shared Windows host, SDK and dependency cache. Used the [1P.1 rehearsal inputs](../audits/stage-1p.1/README.md) with Temurin 25.0.5.1+2, Wrapper 9.9.4, AGP 9.5.3, Kotlin 2.4.21, R8 9.5.29, platform 37 and Build Tools 36.0.0. All five locks and verification metadata matched [5B](../audits/stage-1o.2c.5b/final.txt). Retained strict locks and repository restrictions. No signing inputs. Historical Studio worker environment and resolved inputs lack a complete contemporaneous attestation.

A normal checkout normalizes app/src/main/assets/credits.txt to 1,075 bytes. Used the exact working file already matching the delivered asset and earlier ledger, 1,076 bytes SHA-256 `F091F87E684B2414CF67C2917D87B46E32E4EE1D0ABD7C377DC4B19F5226DA70`. The final LF has a preceding CR at offset 1074. Git filtering gives the target blob. Preserve this byte rule for independent builds and source delivery. A plain Git export alone is insufficient. No Gradle changes.

```powershell
.\gradlew.bat --offline --dependency-verification strict --no-build-cache --no-configuration-cache :app:clean :app:assembleRelease
```

Release assembly including vital lint succeeded. Unsigned APK 4,890,595 bytes SHA-256 `C36763A1CCCCA39301251DA7147213CB14333286D9FAA16A5A9E67C54CC39B01`.

1. Both archives have 209/209 matching entries by ordered case-sensitive path, length, decompressed SHA-256, compressed stream SHA-256, time and local offset. Includes DEX, profiles, all four native libraries, manifest, resources.arsc, res/, assets including notices, Kotlin and META-INF including revision. No payload differences.
2. First 4,875,048 bytes identical by SHA-256 including local headers, extras, CRCs and padding. Signed APK adds 8,192 bytes at that offset (APK Sig Block 42). Central directory moves to 4,883,240. Directory bytes and end record agree except the directory offset. Omitting that block and adjusting the offset in memory reproduces the entire unsigned digest. Signed and unsigned whole-file hashes differ. Production signing reproducibility was not tested.
3. Build Tools zipalign -c -P 16 4 returned 0 for both. Four native data offsets divisible by 16,384. Matching native bytes carry forward the [ELF check](../audits/stage-1p.1/README.md). Hardware execution remains open.

**Outstanding SC-06.** Obtain a second independently provisioned builder on another machine with separate checkout, toolchain and cache. Verify tool digests and pinned inputs independently, recreate the recorded credits bytes and Git context, repeat the clean unsigned command, retain the input inventory, APK and mapping privately. Require identical unsigned SHA-256 and repeat entry, ZIP, alignment and mapping checks against this result and the pinned production APK. Stop on unexplained drift. Shared-host runs cannot close this gate.

## R8

Production classes.dex contains R8Partial 9.5.29 release min API 24 with pg-map-id `80e81734c476c01bdb1f5fcbf98f90fcc4f5c09d034d9fc4fd38e9a8d3c92784`. The local intermediate mapping body hashes to that ID. The final app/release/mapping.txt matches the project output and isolated final mapping byte-for-byte by SHA-256 `4B461A7E36691D7F975127EAD91F647E8B3F689976CF8967EEC18DDE5C738492`. Its pg_map_id agrees. The pg_map_hash equals the measured SHA-256 of the body after the hash line, `56d74f362933bc5702f42ab1a5d4925088016d742bc720d31ce4dd54c8ab691a`. Diff against the intermediate shows the updated hash line and 2,385 appended ComposeStackTrace lines. This confirms local mapping correspondence. The owner's private archive is attested only. Compare its full file digest and retain the complete mapping securely with the signed digest, revision and retracing inputs.

## Release preparation

[Parser](../../app/src/main/java/io/github/grzesiekkedzior/tunescape/data/updates/GitHubReleases.kt) and [version comparison](../../app/src/main/java/io/github/grzesiekkedzior/tunescape/data/updates/Version.kt) accept **v1.0.0**. Optional lowercase v, three decimal Int components, 1–10 digits each, no leading zeros except zero, no suffix. Numeric major/minor/patch comparison treats installed 1.0.0 as current. Only higher versions prompt.

The repository releases/latest response must have unique fields, tag_name v1.0.0, draft false, prerelease false and html_url exactly https://github.com/grzesiekkedzior/TuneScape-Android/releases/tag/v1.0.0. Planned name **TuneScape Android 1.0.0**. Optional body should carry [release notes](../releases/1.0.0.md), authenticated digest and corresponding source directions with the approved [SourceForge download](https://sourceforge.net/projects/tunescape/files/Android/1.0.0/TuneScape-1.0.0.apk/download). The app opens the GitHub page for manual download. Static inspection only. No tag, release or upload.

## Hold

Await explicit owner acceptance. Close 1P.1 including signing isolation, encrypted backups and verified recovery. Complete SC-06 and remaining SC-07 evidence including package rights and authenticated provenance. Preserve the [3C checklist](STAGE-1O.3C.md) for advisories, registration, rights, privacy, SC-08 source and notices, device and update QA. Separate authorization required for subsequent stages. Debug assembly, unit tests, full lint and instrumentation were outside this artifact comparison.
