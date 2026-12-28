# Stage 1P.1 — Release Configuration & Signing

**1P.1C · Open pending mandatory confirmations and explicit final owner acceptance. Publication on hold.**

The owner retains the exact [verified production signing identity and APK](../audits/stage-1p.1/signing.md#production-review). The 1P.1C owner submission and local APK hash resolved the earlier digest questions. The owner confirmed key, password and checksum custody.

| Decision | Result |
| --- | --- |
| Release APK | PASS. One pinned v2 signer, API 24–37 verification, both damaged copies rejected. |
| SC-06 | 32 direct matches and one [explained revision substitution](../audits/stage-1p.1/README.md#1p1a--revision-isolation). Owner approved the timing exception for this APK only. Full independent comparison remains mandatory in 1P.2. |
| SC-07 | Partial. Signing isolation, protected recovery, package rights and authenticated provenance delivery remain open.
| 5B | Owner approved the [four individual dispositions and both exceptions](../audits/stage-1p.1/assessment.md). The owner also accepted remaining reviewed 5B risks within the documented scope. Preserve SC-03–05. |
| Stage 1P.2 | Blocked. Require gate closure, explicit owner acceptance and separate authorization. Stage 1L remains deferred. |

**Future signing.** Enforce the original [5B pre-use review](STAGE-1O.2C.5B.md#mandatory-stage-1p1-check), disposable Studio rehearsal, provider evidence and pre-signing comparison. Reopen decisions on input changes.

Started clean at `4643cafdb04f0a7603ef363f0ac89347ca0d4f59` on `feature/architecture-foundation`. The owner closed 1O.2C.5B and accepted 1O.3A–C with limitations. SourceForge is the first binary host. One owner-controlled APK signer covers direct updates. Stage 1L remains deferred.

* [Build, environment, manifest and SC-06 comparison](../audits/stage-1p.1/README.md)
* [Provider trace, four decisions and negative controls](../audits/stage-1p.1/signing.md)
* [Owner guide for Android Studio and recovery](../audits/stage-1p.1/owner.md)
* [SourceForge files, source delivery and Android registration](../audits/stage-1p.1/sourceforge.md)

## 1P.1C · Public documentation and release materials

The owner selected TuneScape 1.0.0 (1), package `io.github.grzesiekkedzior.tunescape`, as the first production Android release. The app is free, GPL-3.0-only, without app advertising, tracking or mandatory registration. Feature freeze applies. The owner reports private archival of the signed APK and R8 mappings. The owner created a Google Drive backup of signing material. Its encryption is unconfirmed. An additional encrypted offline backup and recovery verification are planned.

SourceForge is the primary binary channel. GitHub hosts source code, release information, update notifications, contact and issue reporting. Manual and opt-in automatic checks use GitHub. Put the reviewed SourceForge download link on the GitHub release page. Verify the complete route and first-release sequence at the existing gates. Global distribution is intended subject to eligibility and registration. The owner accepts Android Developer Verification and the one-time USD 25 registration fee if required. Verification, payment and registration remain unconfirmed. Google Play and F-Droid remain deferred.

**O-07 · Owner-accepted limitation for 1.0.0.** The owner approved external HTTP disclosure in the [README](../../README.md), [privacy draft](../../PRIVACY.md), [SourceForge copy](../releases/sourceforge-1.0.0.md) and [release notes](../releases/1.0.0.md). The original in-app preselection disclosure requirement remains technically unresolved. Defer consideration of in-app protocol indicators to 1.0.1. Playback and network policy remain frozen.

The [license review](../audits/stage-1o.3c/licenses.md) and [SourceForge checklist](../audits/stage-1p.1/sourceforge.md) still govern source delivery, notices, rights and distribution. Confirm publisher, privacy and removal contacts, effective date, required localizations, attribution, service terms, Radio Browser click reporting and consent decisions. Complete source URLs, revision, archive hashes and final public copy only at authorized gates. Preserve all earlier signing and provenance requirements.

## Final owner decisions · Distribution plan

The owner approves the public documentation direction and privacy principles. Feature freeze remains in effect.

* Approved planned APK URL: https://sourceforge.net/projects/tunescape/files/Android/1.0.0/TuneScape-1.0.0.apk/download
* Proposed Git tag: `v1.0.0`
* Proposed GitHub Release title: TuneScape Android 1.0.0

Confirm the final tag format and exact source revision during 1P.2. The destination is planned and public retrieval remains unverified.

## Release checklist

This updates the [1O.3C register](STAGE-1O.3C.md#release-checklist) for direct APK distribution. Retain the detailed cases there for each applicable row. Play publishing, AABs, upload keys, Play App Signing, Play forms, track testing and review, Play splits, GitHub binary hosting and F-Droid packaging are deferred. Reopen their channel requirements before adopting them. Android developer verification and the app's GitHub client still apply.

### 1P.1 · Owner handoff

- [x] Record SourceForge selection, final unsigned package, offline builds, entry comparison and disposable signer tests. Preserve the existing release variant.
- [x] Retain the verified pair in signing.md for TuneScape Android 1.0.0 (1), package `io.github.grzesiekkedzior.tunescape`. This is the first production release. There is no prior production signing identity or published Android release.
- [ ] Confirm package rights and resolve any conflicting package claim or security incident.
- [x] Accept inherited 5B risks for privileged signing with reviewed inputs only, including remaining AGP/Lint findings, Kotlin deserialization, Guava CPU exposure, bootstrap, detached resolution, local SDK and cache trust. Maintain SC-03–05.
- [x] Record owner signing, keytool comparison and custody statement. Independently check the APK, public certificate, manifest, recorded payload and negative controls.
- [x] Record owner archival of the signed APK and R8 mappings.
- [ ] Confirm trusted, isolated conditions for the completed signing operation.
- [ ] Confirm two encrypted backups in separate physical locations, including one offline, with separate recovery access. Verify offline restoration, certificate match and successful private-key signing with signature verification.
- [x] Approve direct SourceForge distribution, intended global scope subject to registration and eligibility, and the [Developer Verification plan](../audits/stage-1p.1/sourceforge.md#direct-android-distribution) including the conditional fee.
- [x] Record owner routing, GitHub contact and external O-07 disclosure decisions in 1P.1C.
- [x] Accept O-07 for 1.0.0 and approve public documentation direction and privacy principles.
- [ ] Confirm applicable distribution and service terms, rights, attribution, click reporting, consent, contacts, effective date, localization and final policy and release copy. Route any required product change through separate approval and revalidation.

- [ ] Explicitly accept closure of 1P.1 after mandatory confirmations. Authorize 1P.2 separately.

### 1P.2 · Candidate, still deferred

- [ ] Refresh advisories, inputs and pins. Resolve SC-06 on two independent builders. Verify final source retrieval and offline notices, clean install, signed updates, downgrade rejection, rollback plan, start, native loading, 16 KiB hardware, mapping and channel identity.
- [ ] Execute the [device, accessibility, performance and car matrix](STAGE-1O.3C.md#1p2--release-candidate) including APIs 24, 26, 28, 30, 31, 33–37, real ARM/OEM devices, restore, O-01–03/05, notification denial, adaptive layouts, 3B F1–F5 tablet timer, historical timeouts including SC-10, 3A hardware/idle/stream probes and DHU/vehicle tests. Record coverage gaps and retain original thresholds.
- [ ] Verify public release routing, opt-in and opt-out, signed device traffic, content rights, service terms, territorial approvals, privacy materials and SC-08 source and license delivery. Resolve every applicable [SourceForge condition](../audits/stage-1p.1/sourceforge.md). Review live endpoint sequencing with the owner.

### 1P.3 · Manual publication, still on hold

- [ ] Require documented publisher verification, package registration and distribution eligibility in approved markets, cleared rights and GPL-3.0-only corresponding source with authenticated download directions before upload. Obtain final owner approval of tested hashes, certificate, source revision, risks and public materials. Authorize tag and manual publication order separately. Verify public retrieval, mirrors, source access, checksums and updates and archive evidence.

Suggested commit after review: docs: record Stage 1P.1 owner decisions and outstanding gates
