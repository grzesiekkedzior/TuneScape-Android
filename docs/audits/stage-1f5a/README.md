# Stage 1F.5A audit

The [stage report](../../stages/STAGE-1F.5A.md) describes the remote window contract, retention and rollback. The clean starting commit is `531289d8c1d2660a83a5ba05b8771361bf2b4c3f`. The [Stage 1F.4 evidence](../stage-1f4/README.md) is the comparison baseline.

## Validation records

- [Build outcomes](build.tsv), [test counts](test-counts.tsv), [Android cases](android-tests.tsv) and [full regression attempts](regression-attempts.tsv).
- [Lint findings](lint.tsv), [dependency graphs](dependency-graphs.tsv), [merged manifests](merged-manifests.tsv), [package sizes](package-sizes.tsv) and [release inspection](package-inspection.tsv).
- [Emulator observations](observations.md), [controlled pagination observations](controlled-pagination.tsv) and [public paginated windows](public-pagination.tsv).
- [Complete changed-file inventory](files.tsv).

## Native screenshots

The controlled captures use the production Activity with synthetic station records and original fixture artwork. Public captures may contain station branding and remain local and excluded from Git.

| Screenshot | Observation |
| --- | --- |
| [01-initial-popular.png](screenshots/01-initial-popular.png) | Initial Popular window |
| [02-popular-appended.png](screenshots/02-popular-appended.png) | First visible append within Popular |
| [03-append-loading.png](screenshots/03-append-loading.png) | Small loading footer with retained rows |
| [04-append-error.png](screenshots/04-append-error.png) | Failed append with existing station rows and Retry |
| [05-retry-recovery.png](screenshots/05-retry-recovery.png) | Results after retrying the same offset |
| [06-search-appended.png](screenshots/06-search-appended.png) | Global Search stations from the second window |
| [07-country-appended.png](screenshots/07-country-appended.png) | Country stations after server-side continuation |
| [08-completed.png](screenshots/08-completed.png) | Last rows after a short final remote window |
