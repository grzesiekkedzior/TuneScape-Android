# Stage 1P.1A — Signing decision

**1P.1B · Owner retained the [verified certificate and private APK](signing.md#production-review) at e951829 for direct distribution.** The owner confirmed key, password and checksum custody. Final acceptance remains pending.

## SC-01 · Four individual recommendations accepted by the owner

The [5B inventory](../stage-1o.2c.5b/README.md#advisory-disposition) identifies AGP and Lint tool dependencies bcpkix-jdk18on and bcprov-jdk18on 1.80.2. The inspected Studio bundle reports BC 1.84, also below the 1.85 fixes. Its builder code is relevant independently of Gradle locks. Exact production bindings are unknown. No release runtime BC dependency was identified. Owner decisions follow the workflow descriptions. Advisory IDs retain the original assessment labels because the submitted IDs differ.

| Advisory and component | Required input and applicability | Controls, residual risk and decision |
| --- | --- | --- |
| [GHSA-wg6q-6289-32hp](https://github.com/advisories/GHSA-wg6q-6289-32hp) · bcpkix 1.80.2 | A draft composite verifier must consume an empty signature sequence and its result must control trust. One conventional RSA signer was verified. Studio uses operator classes to construct a certificate. No composite consumer identified. | Accept scoped exclusion. The pinned RSA leaf avoids that decision. Low residual uncertainty in unobserved workers. No extra test. Reassess if composite verification is introduced. |
| [GHSA-9pwp-9qqc-pr26](https://github.com/advisories/GHSA-9pwp-9qqc-pr26) · bcprov 1.80.2 | A constrained certification path must rely on BC checks of attacker-supplied email or URI names with a trailing dot. The owner generated a local identity. The APK check trusts the specific leaf fingerprint. | Accept scoped exclusion. No external CA trust decision identified. Low residual uncertainty about incidental chain handling. No extra test. Review imported chains or reliance on PKIX before use. |
| [GHSA-cggx-vw4r-j93f](https://github.com/advisories/GHSA-cggx-vw4r-j93f) · bcprov 1.80.2 | A nonconforming RSA signature must reach the affected BC PKCS#1 verification branch and influence acceptance. Key generation and private signing are separate operations. A Studio or worker self-check remains possible. | Accept low residual uncertainty for internal checks. The independent SDK check selected SunRsaSign 25, verified v2 over APIs 24–37 and matched the owner's pin and APK hash. The tamper test checks integrity only. No further validation for these bytes. Reassess a change of trusted verifier. |
| [GHSA-qp49-qgx5-5m26](https://github.com/advisories/GHSA-qp49-qgx5-5m26) · bcprov 1.80.2 | Deeply nested ASN.1 must reach lazy sequence expansion to bypass the depth guard and exhaust resources. Studio constructs ASN.1 from local subject and generated public key data. Lazy decoding of hostile structures is unobserved. | Accept low residual availability risk. Controlled local inputs, successful completion and SUN X.509 decoding in independent verification limit exposure. No additional replay. Review unexpected parser failures or external stores, certificates or APKs before relying on this assessment. |

## Missed review and owner-approved exceptions

The owner lost the opportunity to detect unexpected providers before giving privileged tools access. [SDK and AGP exercises](signing.md#provider-evidence) show working disposable paths, including SUN store handling and SunRsaSign private-operation classes in the AGP daemon. Static inspection shows explicit BC certificate construction, JCA defaults for store and key generation and delegation to Gradle. The original JVMs, provider choices and child processes remain unverified. A later trace could characterize future use only. No concrete hostile input or failed trust decision warrants another rehearsal for retrospective assessment.

**Approved one-time amendment to [5B](../../stages/STAGE-1O.2C.5B.md#mandatory-stage-1p1-check)** and the [hold point](signing.md#four-inherited-findings). Accept the missing historical provider record and skipped rehearsal solely for this completed operation, based on the four decisions above, controlled inputs, owner custody statement, independent verification and negative controls. Preserve the original rule for future signing. Retain the identity and exact private file. A failed verification, conflicting signer, suspected exposure or evidence of hostile inputs requires a stop and investigation.

**Approved SC-06 timing exception.** The inherited [pre-signing comparison](../stage-1o.2b/README.md) was incomplete. Accept the [revision-only result for the measured set](README.md#1p1a--revision-isolation) and missing historical archive for private retention. Carry full independent comparison into 1P.2 before candidate approval. A reconstructed baseline cannot establish historical A's unknown bytes.

## 1P.1B · Remaining gates

| Classification | Owner action and recommended boundary |
| --- | --- |
| Mandatory security blocker | Confirm package rights, prior signer continuity, trusted isolated signing conditions, protected recovery outcome and exact mapping retention where applicable. Resolve any conflict or incident first. |
| Residual risk requiring explicit acceptance | Extend the [5B tool decisions](../stage-1o.2c.5b/README.md) to privileged use for reviewed inputs only, including remaining AGP/Lint rows, Kotlin deserialization, Guava CPU exposure, bootstrap, detached resolution, SDK and cache trust. Keep SC-03–05 controls. |
| 1P.1 owner handoff | Confirm the remaining [checklist](../../stages/STAGE-1P.1.md#1p1--owner-handoff) decisions on channel, markets, terms, costs, registration plan, update routing, O-07, attribution, consent, contact and policy. Approve 1P.1 closure explicitly and authorize 1P.2 separately. |
| 1P.2 Release Candidate | Preserve SC-06 independent builds, exact candidate provenance and mapping checks, advisory refresh, device and update matrix, registration and channel eligibility review, rights, privacy and SC-08 source and notices rehearsal. |
| 1P.3 publication | Require confirmed registration and eligibility for intended markets, rights and final owner authorization of tested bytes and source before upload. Authenticate checksums and provenance, verify mirrors and archive evidence. |
| Routine maintenance | SC-09, upstream tool fixes through approved upgrades, Conscrypt compatibility on tool changes and periodic recovery checks. |

Documentation review only. No production store access, signing, rebuild, device run or new provider session. Stage 1L remains deferred. Publication remains on hold.
