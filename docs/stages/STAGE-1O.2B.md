# Stage 1O.2B — Build supply chain review

**PASS WITH FINDINGS. Publication remains on hold.** The review extends [Stage 1O.2A](STAGE-1O.2A.md)
and addresses the build review requested by [O-04](../audits/stage-1o.1/release.md).
The toolchain contains versions with published advisories. No Maven advisory matched
the selected release runtime in this scan. Local release packaging succeeded.

The fresh export passed 334 JVM tests. Lint reported zero errors and 18 warnings.
The full API 37 instrumentation run failed with 215 passes, 21 skips and one
12-second playback timeout. That case passed on its own. Two independent
extractions of the same Git archive produced byte-identical unsigned release
APKs and AABs on one host. A clean checkout with different input bytes and VCS
metadata produced different packages. Independent cold-cache reproduction is open.

* [Audit and prioritized decisions](../audits/stage-1o.2b/README.md)
* [Dependency inventory](../audits/stage-1o.2b/inventory.tsv) and [artifact hashes](../audits/stage-1o.2b/artifacts.tsv)
* [Security and applicability](../audits/stage-1o.2b/security.md)
* [Licensing and distribution](../audits/stage-1o.2b/licenses.md)
* [Reproduction and validation](../audits/stage-1o.2b/validation.md)

The review adds documentation only. Stage 1L remains deferred. Corrections, upgrades,
signing, publication and commits require a separate owner decision.
