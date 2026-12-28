# Stage 1P.1 — Release Configuration & Signing

**1P.1B · Open pending mandatory confirmations and explicit final owner acceptance. Publication on hold.**

The owner retained the [verified production identity and private APK](../audits/stage-1p.1/signing.md#production-review) and confirmed custody of the key, password and recorded checksum. Both supplied digest strings differ from the evidence table. Confirm the recorded pair at handoff.

| Decision | Result |
| --- | --- |
| Release APK | PASS. One pinned v2 signer, API 24–37 verification, both damaged copies rejected. |
| SC-06 | 32 direct matches and one [explained revision substitution](../audits/stage-1p.1/README.md#1p1a--revision-isolation). Owner approved the timing exception for this APK only. Full independent comparison remains mandatory in 1P.2. |
| SC-07 | Partial. Owner identity and checksum corroborated. Signing isolation, recovery, provenance and channel approval remain open. |
| 5B | Owner approved the [four individual dispositions and both exceptions](../audits/stage-1p.1/assessment.md). Remaining privileged tool risks await acceptance. |
| Stage 1P.2 | Blocked. Require gate closure, explicit owner acceptance and separate authorization. Stage 1L remains deferred. |

**Future signing.** Enforce the original [5B pre-use review](STAGE-1O.2C.5B.md#mandatory-stage-1p1-check), disposable Studio rehearsal, provider evidence and pre-signing comparison. Reopen decisions on input changes.

Started clean at `4643cafdb04f0a7603ef363f0ac89347ca0d4f59` on `feature/architecture-foundation`. The owner closed 1O.2C.5B and accepted 1O.3A–C with limitations. SourceForge is the first binary host. One owner-controlled APK signer covers direct updates. Stage 1L remains deferred.

* [Build, environment, manifest and SC-06 comparison](../audits/stage-1p.1/README.md)
* [Provider trace, four decisions and negative controls](../audits/stage-1p.1/signing.md)
* [Owner guide for Android Studio and recovery](../audits/stage-1p.1/owner.md)
* [SourceForge files, source delivery and Android registration](../audits/stage-1p.1/sourceforge.md)

## Release checklist

This updates the [1O.3C register](STAGE-1O.3C.md#release-checklist) for direct APK distribution. Retain the detailed cases there for each applicable row. Play publishing, AABs, upload keys, Play App Signing, Play forms, track testing and review, Play splits, GitHub binary hosting and F-Droid packaging are deferred. Reopen their channel requirements before adopting them. Android developer verification and the app's GitHub client still apply.

### 1P.1 · Owner handoff

- [x] Record SourceForge selection, final unsigned package, offline builds, entry comparison and disposable signer tests. Preserve the existing release variant.
- [ ] Confirm TuneScape, io.github.grzesiekkedzior.tunescape, 1.0.0 (1), package ownership, prior builds and signing history, compatible lineage and the exact pair in signing.md.
- [ ] Accept inherited 5B risks for privileged signing with reviewed inputs only, including remaining AGP/Lint findings, Kotlin deserialization, Guava CPU exposure, bootstrap, detached resolution, local SDK and cache trust. Maintain SC-03–05.
- [x] Record owner signing, keytool comparison and custody statement. Independently check the APK, public certificate, manifest, recorded payload and negative controls.
- [ ] Confirm trusted isolated signing conditions, two encrypted backups in separate locations (one offline), separate recovery access, successful offline restore with certificate match and verified private-key signing proof, and private retention of the exact R8 mapping if applicable. Resolve any incident before explicit final stage acceptance.
- [ ] Confirm direct SourceForge distribution, markets, terms, costs and the [Developer Verification plan](../audits/stage-1p.1/sourceforge.md#direct-android-distribution) addressing the Studio warning.
- [ ] Owner decides update routing, legacy HTTP disclosure before station selection (O-07), attribution, consent, contact and policy. Route any required product change through separate approval and revalidation.

### 1P.2 · Candidate, still deferred

- [ ] Refresh advisories, inputs and pins. Resolve SC-06 on two independent builders. Verify final source retrieval and offline notices, clean install, signed updates, downgrade rejection, rollback plan, start, native loading, 16 KiB hardware, mapping and channel identity.
- [ ] Execute the [device, accessibility, performance and car matrix](STAGE-1O.3C.md#1p2--release-candidate) including APIs 24, 26, 28, 30, 31, 33–37, real ARM/OEM devices, restore, O-01–03/05, notification denial, adaptive layouts, 3B F1–F5 tablet timer, historical timeouts including SC-10, 3A hardware/idle/stream probes and DHU/vehicle tests. Record coverage gaps and retain original thresholds.
- [ ] Verify public release routing, opt-in and opt-out, signed device traffic, content rights, service terms, territorial approvals, privacy materials and SC-08 source and license delivery. Resolve every applicable [SourceForge condition](../audits/stage-1p.1/sourceforge.md). Review live endpoint sequencing with the owner.

### 1P.3 · Manual publication, still on hold

- [ ] Require documented publisher verification, package registration and distribution eligibility in approved markets, cleared rights and GPL-3.0-only corresponding source with authenticated download directions before upload. Obtain final owner approval of tested hashes, certificate, source revision, risks and public materials. Authorize tag and manual publication order separately. Verify public retrieval, mirrors, source access, checksums and updates and archive evidence.

Suggested commit after review: docs: record Stage 1P.1B signing decisions and outstanding owner confirmations
