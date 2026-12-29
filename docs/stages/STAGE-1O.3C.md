# Stage 1O.3C — Release Compliance & Documentation

**PASS WITH LIMITATIONS** · TuneScape Android 1.0.0 (1) · 2026-12-28

The owner can accept this compliance review and authorize Stage 1P.1. **Publication remains on hold.** No confirmed licensing incompatibility or declaration defect prevents preparation of the signing configuration. Signing approval and distribution still require the evidence below. Stage 1L remains deferred.

Started clean on `feature/architecture-foundation` at `c8e2f9a804bce9a0b023808d05efff7b824afbc4`. The owner accepted and closed [1O.2C.5B](STAGE-1O.2C.5B.md) and accepted [1O.3A](STAGE-1O.3A.md) and [1O.3B](STAGE-1O.3B.md) with limitations. Those decisions supersede historical pending language. [Roadmap](../ARCHITECTURE.md)

## Review record

* [License inventory and source obligations](../audits/stage-1o.3c/licenses.md) · [Manifest and permissions](../audits/stage-1o.3c/manifest.md)
* [Privacy flows, service terms and content rights](../audits/stage-1o.3c/flows.md) · [English privacy policy draft](../audits/stage-1o.3c/privacy.md)
* [Play requirements and draft Data safety answers](../audits/stage-1o.3c/play.md)

The [README](../../README.md) replaces the greeting-era description with implemented playback, browsing, settings, images from the current emulator review, build steps, issue reporting, contributions and licensing. This resolves O-06. The audit files above and this decision are new. Existing license and notice files suffice for the reviewed inputs. Application, dependencies, verification data, build configuration, network rules and signing are unchanged.

## Validation

Reviewed production source, release and debug package manifests, backup exclusions, platform network configuration, current legal assets and official sources linked in the reports on 2026-12-28. Historical Maven and asset audits supply upstream versions, dates, source links and archive evidence. The branch diff from the [3B baseline](../audits/stage-1o.3b/environment.txt) contains no app or build delta. All six [verification and lock hashes](../audits/stage-1o.2c.5b/final.txt) matched.

Compared both local debug and unsigned release APKs under `app/build/outputs/apk` with the [5B package record](../audits/stage-1o.2c.5b/apks.txt). To reproduce, calculate SHA-256 for each archive, open as ZIP, hash uncompressed `assets/<asset>` against the checkout column of notices.tsv and compare modules.txt as a set to the unique release runtime artifact coordinates. Debug matched the 5B digest. The unsigned release digest differs (`BB2AEA4F6360E3A85F403AD010C102EC3406AE8FC2FF65A5A137663B6153420E`). Its embedded META-INF/version-control-info.textproto names the exact 3B starting revision. All 35 selected [2B ZIP entries](../audits/stage-1o.2b/apk.tsv) matched by uncompressed SHA-256, including the binary manifest, classes.dex, baseline profiles, four native objects and four fonts. Full byte equivalence and the cause of the archive difference remain unverified. Carry this through SC-06. All 22 paths and all 90 module entries matched per APK. All 124 release selections matched the lock and carried Apache-2.0 primary evidence. The AAB comparison is inherited from [2B](../audits/stage-1o.2b/licenses.md). Current signed splits remain unverified.

Reused [3B build and regression results](STAGE-1O.3B.md) for identical inputs. Debug, unsigned release, debug test assembly and lint succeeded. JVM 334 passed. Connected 216 passed, 21 skipped and zero failed. Lint recorded 29 warnings. The optional tablet probe failed three times after correcting its setup. No new Gradle tasks, emulator runs, signing, Console actions or live website changes in 3C. Documentation validation covers relative files, Git whitespace and scope. No publication or approval is implied by these checks.

## Release checklist

Every unchecked row is open. The linked registers retain all detailed cases and exclusions. A retired channel needs an explicit owner scope decision. Any required production change needs a separate approval and targeted revalidation.

### 1P.1 · Release configuration and signing

- [ ] **Owner** · Confirm `io.github.grzesiekkedzior.tunescape`, version 1.0.0 (1), previous codes, title and update lineage. Select Play, direct APK hosts and potential F-Droid channels, account type, markets, developer identity and signer continuity. Approve proprietary tool exceptions, fees, terms and key custody. Confirm Android [verification and package registration](https://developer.android.com/developer-verification) by region.
- [ ] **Build owner** · Review production R8 configuration, target, notification behavior, permissions, backup, exported callers, debuggability, HTTP policy, final merged manifest, ABI packaging and signing boundaries. Define clean build inputs, channel formats, source staging, key backup, recovery, rotation, role separation, secure mapping storage and version policy. Reconcile checkout and clean export differences in credits, VCS metadata and resources.
- [ ] **Signing owner** · Apply the [mandatory 5B gate](STAGE-1O.2C.5B.md#mandatory-stage-1p1-check). Record actual providers and versions per path including Bouncy Castle key, chain, ASN.1 and verification handling. Trace all four findings, document exclusions, verify signer and rejection of altered samples and retain sanitized evidence. Unknown providers, failed verification or missing dispositions block approval. [Play signing](https://developer.android.com/studio/publish/app-signing)
- [ ] **Owner** · Carry forward accepted [SC-01–10 dispositions](../audits/stage-1o.2b/README.md) with [5B superseding decisions](../audits/stage-1o.2c.5b/README.md). Record residual AGP/Lint findings, embedded Kotlin compiler issues, Guava applicability and trusted bootstrap, SDK, cache, detached resolution and verification limits. Preserve completed Wrapper, lock and verification work. Keep dependency pruning in maintenance.
- [ ] **Owner** · Decide channel-specific update policy, legal attribution approach, production privacy disclosure and contact, legacy HTTP treatment before selection (O-07) and any prominent consent requirement. If Play needs a resource, endpoint or configuration change, authorize a separate remediation before freezing that variant. Plan closed testing if required.

### 1P.2 · Release candidate

- [ ] **Release engineering** · Recheck advisories and inputs at freeze. Build twice from independent clean exports. Verify signed installation, execution, updates, rollback, cold start, split manifests, notices, mappings, source retrieval and ABI and 16 KiB behavior. Recheck About offline. Prove independent source builds and review update prompts and signer model for F-Droid if pursued. [Inherited release gates](../audits/stage-1o.1/release.md)
- [ ] **Device QA** · Cover API 24, 26, 28, 30, 31, 33, 34, 35, 36 and 37 including pre-O, storage, older trust roots, focus, notification and foreground denial. Keep intervening versions explicitly unverified where unsampled. Test ARM, OEM restrictions, physical phone and tablet, foldables, cutouts, navigation modes, extreme fonts, locales, resizing, rotation, process loss, backup, transfer and restore. Verify O-01–03 and O-05 on devices with fresh, disabled, failed and restored settings.
- [ ] **Accessibility QA** · Reproduce [3B F1–F5](STAGE-1O.3B.md) on a playing tablet with TalkBack, light theme, 100% and 130% text. Capture timer write, synchronized tree, runner and main stacks and confirm cancellation and actual audio stop. Hold release for inaccessible controls or failed stop. Preserve adaptive recreation, empty search, Popular cancellation, palette timing and historical playback and switching timeouts. Repeat without relaxed thresholds.
- [ ] **Performance QA** · Repeat [3A probes](STAGE-1O.3A.md) on signed hardware. Profile active versus paused scrolling, release frame deadlines, process CPU, battery, thermal behavior, cold startup, wakeups, catalog memory, artwork bandwidth, retry budgets and socket cleanup. Run extended playback and overnight timer in true idle with crash and ANR observation. Exercise real variable streams, redirects, DNS, captive portals, Wi-Fi/cellular handover, calls, unplug, Bluetooth, audio focus, service eviction and task removal.
- [ ] **Car QA** · Complete [DHU and vehicle matrix](../audits/stage-1i2f/compatibility.md), host signatures, assistant search, browsing, library rejection, playback in background and driving restrictions. Phone protocol tests leave projection open.
- [ ] **Release owner** · Verify [live update contract](STAGE-1N.md), public source and issues, latest stable tag, TLS, headers, throttling, notes, browser routing and channel policy when reachable. Compare startup GitHub traffic to catalog and artwork with opt-in, cancellation, restore and reinstall. If the first stable endpoint depends on publication, keep this open until verified and obtain an explicit release sequencing decision.
- [ ] **Rights and privacy owner** · Resolve every [external content and recipient question](../audits/stage-1o.3c/flows.md), artwork provenance, trademark, codec and station rights, including attribution, caching, ads, territories and takedown. Prepare approved store descriptions, screenshots, website, release notes, localized privacy text, private contact and hosted policy. Test Data safety answers on actual traffic. Resolve every open [Play row](../audits/stage-1o.3c/play.md) including closed tests, Auto review, ads, rating and service evidence before the applicable track.
- [ ] **Distribution owner** · Demonstrate [SC-08 source and legal delivery](../audits/stage-1o.3c/licenses.md) on each channel. Review exact library and native sources, notices, preferred artwork, scripts, GPL installation conditions and matching source access. Record artifact hashes, channel decisions and any owner-accepted test coverage gaps.

### 1P.3 · Publication 1.0.0

- [ ] Require final owner approval of the release candidate, risks, territories, forms, rights and channels. Reconcile final policies, rating, audience, support, privacy URL, Data safety, service and car declarations. Obtain required reviews before public rollout.
- [ ] Match signed binaries to tested hashes, authorized signers, final tag and complete public source. Verify visible source directions and all legal files for store splits and direct downloads. Publish approved materials, tag, source, checksums and artifacts in the authorized order. Confirm retrieval and live release behavior.
- [ ] Keep publication on hold for any missing mandatory clearance. Archive decisions and channel evidence. Stage 1L remains outside 1.0.0.

**Owner acceptance pending.** Stop at 1O.3C until the owner explicitly accepts this record and authorizes 1P.1.
