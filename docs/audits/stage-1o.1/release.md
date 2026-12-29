# Release readiness and prioritized remediation

**Release readiness — NOT READY.** The Stage 1N baseline builds and its regular tests are green. Publication still needs a decision on external search and backup, a reviewed build environment, signed binaries and external release evidence. No P0 or P1 application defect was established. The holds below include release prerequisites. They do not imply that unsigned local builds are anomalous.

## Scope of decision

The APK and AAB target io.github.grzesiekkedzior.tunescape at 1.0.0 (1), min API 24 and target/compile API 37. The release optimization block covers AndroidX, Kotlin and kotlinx. The mapping establishes R8 processing. An application class can remain readable under this policy. Shrinking does not substitute for admission checks or secret handling. Debug tooling and the test runner are separate. A test-only manifest and fixtures stay outside the release entrypoints. A debug runner name in defaultConfig selects the instrumentation APK.

Current trust evidence covers wrapper distribution checksum configuration, offline resolution, unchanged graph digests and legal asset checks across debug APK, release APK and AAB. Reproduction from a fresh machine, release-key identity, store-generated split APK behavior, ABI-specific native libraries, 16 KiB page compatibility and independent F-Droid buildability require separate evidence. Use the [validation record](validation.md) and [resolved modules](dependencies.md) for reproduction. [Android R8 guidance](https://developer.android.com/build/shrink-code)

## Ordered work after owner approval

| Priority | Responsible role | Required result and acceptance evidence |
| --- | --- | --- |
| 1 · O-01 | Phone and media owner | Keep public prefill outside the live query until manual confirmation. A counting fake reports zero automatic by-name calls after 400 ms and recreation, then one after submit. Trusted host protocol still passes. |
| 1 · O-02, O-03 | Privacy and settings owner | Record a restore policy. Test API 24–30 and 31+ backup rules, transfer and disabled GitHub checks after restore. A failed opt-out tells the user what survives restart. Add an injected failed commit plus later edit test. |
| 1 · O-04 | Build and security owner | Document reachability, mitigations and owner disposition for each matched build coordinate and the shaded compiler issue. Revalidate exact graphs, licenses and offline builds following any separately approved change. |
| 2 · O-08, O-09 | Release owner | Confirm public links, stable tag and channel-specific browser path in a candidate built from the intended source. Verify external signing, version monotonicity and release-only installation, update and rollback on test devices. |
| 2 · O-10 | Automotive owner | Complete projection acceptance before advertising tested Android Auto support. Retain the identity and command denial tests on each supported API family. |
| 3 · O-05, O-06, O-07 | Maintenance and documentation | Define clock rollback behavior, correct the README, and make the transport trade-off visible before a user chooses HTTP. Recheck all network clients and locales. |

## Publication checklist

- [x] Record 1N HEAD, clean starting tree, selected versions, resolved manifests, JVM and connected totals, lint disposition, package and notice hashes.
- [x] Inspect version 1.0.0 (1), the release configuration and the absence of an embedded production signing configuration.
- [x] Verify phone-side authorization, playback ownership, guards, skip and update response contract with controlled tests.
- [ ] Resolve the first three rows of the plan or obtain a documented owner decision for any remaining risks. Include opt-in and third-party data movement in the public privacy description.
- [ ] Validate the [1N release contract](../../stages/STAGE-1N.md#L61) with the public Android origin at the owner's release milestone. Verify latest endpoint TLS, exact tag, notes, rate limits, browser handoff and source/issue links. Test anonymous access from the target environment. Do not equate fixture success with a public release.
- [ ] Check physical cold startup with default settings, canceled and enabled update requests, and opt-out across reinstall. Verify GitHub traffic separately from expected directory and artwork activity. Include the restored preference case.
- [ ] Repeat the 1M and 1N expanded recreation scenario at 2520 × 2100 and 420 dpi with pending work. Record traces around navigation, service teardown and recreation if it stalls. Exercise compact and expanded layouts with large fonts, accessibility services and production locales.
- [ ] Smoke test signed and optimized artifacts on minimum API 24, a legacy trust host, a modern foreground-restricted device and API 37. Include a cold process, service eviction, calls, unplug, Bluetooth, audio interruptions, captive portals, stalled DNS, Wi-Fi to cellular handoff, sleep during idle and restored libraries. Record background power, oversized catalog memory, frame-time percentiles and ANR/crash observations. Re-run the [projection matrix](../stage-1i2f/compatibility.md).
- [ ] Rebuild from clean sources, re-query advisories, inspect the final permissions and notices, verify reproducibility and archive mappings outside the public app. Compare signatures and application IDs across channels. Confirm prior version codes and retain the correct update lineage. Avoid including private keys or local credentials in evidence.
- [ ] Google Play review should cover Data safety, foreground media service, Auto quality and the optional external release page. The current CTA opens a browser and performs no binary installation. Verify the policy against the actual landing page and delivery process. [Google Play policy](https://support.google.com/googleplay/android-developer/answer/16559646)
- [ ] F-Droid review should cover a source-only reproducible build, SDK terms, dependency sources, browser update prompts, signer separation and availability without proprietary hosts. [F-Droid inclusion rules](https://f-droid.org/docs/Inclusion_Policy/)
- [ ] GitHub distribution needs a verified signed release artifact, matching tag, source and notices, checksums and installation guidance. Resolve rights for externally supplied catalog and streaming material with the release owner.
- [ ] Record explicit owner approval for Stage 1O. Stage 1L remains deferred.

No publication, credential use, key generation, self-update installation or source remediation took place during this review.
