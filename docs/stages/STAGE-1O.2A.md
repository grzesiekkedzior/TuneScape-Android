# Stage 1O.2A — Application audit remediation

Branch `feature/architecture-foundation`, initial HEAD `35c40e1f28646140625f630d13fff11132aeee61`.
The starting tree was clean. That commit contains the [Stage 1O.1 audit](../audits/stage-1o.1/README.md)
and [stage record](STAGE-1O.1.md). [Evidence, validation and file inventory](../audits/stage-1o.2a/README.md).

## Decisions

* **O-01.** Public phone search uses an in-memory draft. Only the displayed query revision can be submitted. Normal keyboard input retains the 400 ms debounce. The authenticated library path continues to use its existing policy. [Original authorization boundary](STAGE-1I.2F.md)
* **O-02.** The owner approved fresh opt-in when moving from the old storage format. The old preferences have no installation marker. Local and restored values are indistinguishable. Ignore all three old keys even when they reappear after a new local choice. The old XML may remain on disk. A downgrade to the old app can read its prior choice. [Earlier settings contract](STAGE-1N.md)
* **O-03.** A disable request takes effect in the running process immediately. Consent becomes effective on enable only after successful replacement. A failed operation retains the confirmed value separately, exposes retry and explains the restart consequence. A manual check remains available.
* **O-05.** Preserve the five-second foreground delay and one-day reservation. Use elapsed time within the same boot. If the previous attempt lies in the future and elapsed time cannot be compared, persist a new baseline and wait one interval. A failed reservation suppresses dispatch.

## Validation

**PASS for this application stage.** The 334 JVM passes include six additions. Phone execution recorded
215 passes and 21 skips in the full suite. The final focused run added one distinct pass, bringing
the union to 216 passes and 21 skips. All 11 car protocol tests passed. Each Lint variant recorded
zero errors and 18 warnings. The wrapper built both APKs and the release bundle. Dependency exports
and notice checks match Stage 1O.1. See the [run boundaries](../audits/stage-1o.2a/README.md#validation).

## Scope and handoff

The owner decides acceptance and any later commit. Stage 1L remains deferred. Stage 1O.2A leaves the
[publication checklist](../audits/stage-1o.1/release.md) with the release owner. O-04 belongs to the separate
build review. Signing, channel setup, tool versions, dependency versions and licensing retain the 1O.1 baseline.
