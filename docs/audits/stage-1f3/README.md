# Stage 1F.3 audit

The [Stage 1F.3 report](../../stages/STAGE-1F.3.md) describes the production search state, transport, privacy and rollback. This audit uses the clean Stage 1F.2A commit `4baf4856120ee9e38660c998fc67a0dec9690bad` as its baseline.

## Validation records

- [Build results](build.tsv), [test counts](test-counts.tsv), [Android cases](android-tests.tsv) and [full regression attempts](regression-attempts.tsv).
- [Lint findings](lint.tsv), [dependency graphs](dependency-graphs.tsv), [merged manifests](merged-manifests.tsv), [package sizes](package-sizes.tsv) and [release inspection](package-inspection.tsv).
- [Search observations](observations.md) and [production Android UID traffic](traffic.tsv).
- [Complete changed-file inventory](files.tsv).

## Native screenshots

Controlled captures use original raster fixtures and the production Activity. The public captures remain local because station logos may be protected by copyright or trademark.

| Screenshot | Observation |
| --- | --- |
| [01-popular.png](screenshots/01-popular.png) | Popular before searching |
| [02-input-with-keyboard.png](screenshots/02-input-with-keyboard.png) | Search field and Android keyboard |
| [03-search-loading.png](screenshots/03-search-loading.png) | Inline loading and available Discover navigation |
| [04-search-results.png](screenshots/04-search-results.png) | Shared artwork, initials, metadata and a long title |
| [05-search-empty.png](screenshots/05-search-empty.png) | Successful empty result |
| [06-search-error.png](screenshots/06-search-error.png) | Catalog error and Retry |
| [07-popular-restored.png](screenshots/07-popular-restored.png) | Popular restored by Clear search |
| [08-search-after-recreation.png](screenshots/08-search-after-recreation.png) | Completed query and rows retained across Activity recreation |
| `screenshots/live-production-results.png` | Independently launched debug APK searching the public catalog |
| `screenshots/live-search-results.png` | Opt-in public probe using the production Android search pipeline |
| `screenshots/live-rotation.png` | Production search results and retained query in landscape |
