# Stage 1P.1 — Release Configuration & Signing

**PASS WITH LIMITATIONS** · TuneScape Android 1.0.0 (1) · 2026-12-28 · **Open. Publication on hold.**

The unsigned release configuration is suitable for the owner's signing rehearsal. Two disposable identities passed local verification. The [mandatory 5B gate](STAGE-1O.2C.5B.md#mandatory-stage-1p1-check) remains **blocked** for production. The owner must review the actual Studio path before exposing a production key and verify the resulting APK against an independently recorded certificate.

| Decision | Result |
| --- | --- |
| Production configuration | Ready for manual signing preparation. No build change required. |
| Test signing | PASS. SDK and AGP test outputs verified. Modified copies rejected. |
| SC-07 and the four inherited findings | Partial evidence. Production provider selection, owner disposition and final signer proof outstanding. |
| Production key / production APK | Creation pending owner / signing pending owner. No production fingerprint recorded. |
| Stage 1P.2 | Blocked until owner acceptance, signing and gate closure. No 1P.2 work authorized here. |

Started clean at `4643cafdb04f0a7603ef363f0ac89347ca0d4f59` on `feature/architecture-foundation`. The owner closed 1O.2C.5B and accepted 1O.3A–C with limitations. SourceForge is the first binary host. One owner-controlled APK signer covers direct updates. Stage 1L remains deferred.

* [Build, environment, manifest and SC-06 comparison](../audits/stage-1p.1/README.md)
* [Provider trace, four decisions and negative controls](../audits/stage-1p.1/signing.md)
* [Owner guide for Android Studio and recovery](../audits/stage-1p.1/owner.md)
* [SourceForge files, source delivery and Android registration](../audits/stage-1p.1/sourceforge.md)

## Release checklist

This updates the [1O.3C register](STAGE-1O.3C.md#release-checklist) for direct APK distribution. Retain the detailed cases there for each applicable row. Play publishing, AABs, upload keys, Play App Signing, Play forms, track testing and review, Play splits, GitHub binary hosting and F-Droid packaging are deferred. Reopen their channel requirements before adopting them. Android developer verification and the app's GitHub client still apply.

### 1P.1 · Owner handoff

- [x] Record SourceForge selection, final unsigned package, offline builds, entry comparison and disposable signer tests. Preserve the existing release variant.
- [ ] Owner confirms title, `io.github.grzesiekkedzior.tunescape`, 1.0.0 (1), package ownership, prior builds and signer history, markets, Android registration, terms and costs. Resolve any existing production lineage before creating a key.
- [ ] Review the [5B dispositions](../audits/stage-1o.2c.5b/README.md) for privileged use including AGP/Lint, Kotlin, Guava, bootstrap, detached resolution, local SDK and cache trust. SC-03–05 controls remain in force. Record each applicable SC-01/02 exception and owner decision. SC-09 stays maintenance.
- [ ] Owner rehearses in the chosen Studio installation with an isolated key, resolves provider uncertainty and records four dispositions. Then create and back up the real key, sign privately and supply sanitized verification evidence. Require matching identity, intact payload and negative controls. Obtain explicit owner acceptance before closing.
- [ ] Owner decides update routing, legacy HTTP disclosure before station selection (O-07), attribution, consent, contact and policy. Route any required product change through separate approval and revalidation.

### 1P.2 · Candidate, still deferred

- [ ] Refresh advisories, inputs and pins. Resolve SC-06 on two independent builders. Verify final source retrieval and offline notices, clean install, signed updates, downgrade rejection, rollback plan, start, native loading, 16 KiB hardware, mapping and channel identity.
- [ ] Execute the [device, accessibility, performance and car matrix](STAGE-1O.3C.md#1p2--release-candidate) including APIs 24, 26, 28, 30, 31, 33–37, real ARM/OEM devices, restore, O-01–03/05, notification denial, adaptive layouts, 3B F1–F5 tablet timer, historical timeouts including SC-10, 3A hardware/idle/stream probes and DHU/vehicle tests. Record coverage gaps and retain original thresholds.
- [ ] Verify public release routing, opt-in and opt-out, signed device traffic, content rights, service terms, territorial approvals, privacy materials and SC-08 source and license delivery. Resolve every applicable [SourceForge condition](../audits/stage-1p.1/sourceforge.md). Review live endpoint sequencing with the owner.

### 1P.3 · Manual publication, still on hold

- [ ] Owner approves the exact tested hashes, certificate, source revision, risks, rights, territories and public materials. Authorize the final tag and manual publication order separately. Verify public retrieval, mirrors, source access, checksums and update behavior and archive the decisions.

Suggested commit after review: `docs: prepare SourceForge APK signing and record Stage 1P.1 checks`.
