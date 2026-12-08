# Stage 1F.4 audit

The [Stage 1F.4 report](../../stages/STAGE-1F.4.md) covers the repository, route ownership, canonical exact-tag registry, privacy and rollback. The starting commit was the clean Stage 1F.3 commit `8e1a4399e1e612a55597e517d4aca712b4d6ad08`.

## Validation records

- [Build outcomes](build.tsv), [test counts](test-counts.tsv), [Android cases](android-tests.tsv) and [full regression attempts](regression-attempts.tsv).
- [Lint findings](lint.tsv), [dependency graphs](dependency-graphs.tsv), [merged manifests](merged-manifests.tsv), [package sizes](package-sizes.tsv) and [release inspection](package-inspection.tsv).
- [Catalog observations](observations.md), [public probe operations](public-browse.tsv) and [Android app UID traffic](traffic.tsv).
- [Complete changed-file inventory](files.tsv).

## Native screenshots

The controlled captures use the production Activity and original fixture artwork. Public captures with station branding remain local and ignored by Git.

| Screenshot | Observation |
| --- | --- |
| [01-countries.png](screenshots/01-countries.png) | Country directory with local flags and optional aggregate counts |
| [02-country-detail.png](screenshots/02-country-detail.png) | Country-filtered station rows with shared artwork and initials |
| [03-country-loading.png](screenshots/03-country-loading.png) | Inline country loading |
| [04-country-error.png](screenshots/04-country-error.png) | Country directory failure and Retry |
| [05-genres.png](screenshots/05-genres.png) | Original two-column curated Genres grid |
| [06-genre-detail.png](screenshots/06-genre-detail.png) | Parent tag result and approved chips |
| [07-subgenre.png](screenshots/07-subgenre.png) | Selected subgenre and server-page fixture |
| [08-tags.png](screenshots/08-tags.png) | Partial All Tags directory and local filter |
| [09-tag-detail.png](screenshots/09-tag-detail.png) | Exact Unicode tag page |
| [10-nested-search.png](screenshots/10-nested-search.png) | Global search opened from a country |
| [11-nested-restored.png](screenshots/11-nested-restored.png) | Country detail restored after clearing global search |
| [12-recreated.png](screenshots/12-recreated.png) | Nested detail retained across Activity recreation |

Locally retained public files use the `live-` prefix. The file inventory lists the captures that were actually produced.
