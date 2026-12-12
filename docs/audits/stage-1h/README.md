# Stage 1H verification evidence

The accepted baseline is `17b193db46655878698a36aed837e2c1b8177c9b` on `feature/architecture-foundation`. All Android runs used the isolated `TuneScape_Stage1F4` emulator on API 37. Test databases used dedicated paths under `no_backup`, and the playback probes used the normal production `MainActivity`, Compose screens, session service and engine. Test injection provided isolated storage and, for deterministic cases, controlled remote endpoints. See the [stage report](../../stages/STAGE-1H.md) and [approved decision](persistence-decision.md).

## Reproducible validation

- [Build tasks](build.tsv), [interim builds](earlier-build-attempts.tsv), [test counts](test-counts.tsv), [connected attempts](regression-attempts.tsv) and [individual Android cases](android-tests.tsv) record the build sequence, separate clean online and offline JVM results, and the API 37 connected run.
- [Focused and opt-in attempts](controlled-attempts.tsv) include the initial failed payload fixture, successful retry, deliberate journal interruption, offline reopen, resource observations, catalog eviction and startup disk checks. The production database and the user's other emulator were outside these fixtures.
- [Lint diagnostics](lint.tsv), [21 resolved graphs](dependency-graphs.tsv), [merged manifests](merged-manifests.tsv) and [package sizes and inspection](package-sizes.tsv) compare the pinned build to Stage 1G. Release DEX and R8 mapping, runtime license and notice entries, native libraries and shipped raster assets were inspected.
- [File inventory](files.tsv) provides the complete rollback scope and SHA-256 digests of the controlled captures.

## Deterministic storage and UI checks

| Check | Evidence |
| --- | --- |
| Identity, ordering, idempotency, reopening, no-backup placement | `FavoritesStorageAndroidTest` used two distinct stations with the same display name, retried an existing ID with a changed label, and removed and re-added an ID. A live SQLite transaction created a sidecar inside the isolated no-backup directory. |
| Count and payload under concurrent inserts | Two independently opened helpers started at each boundary with room for one insert. One committed and the other reported the matching limit. A new helper read the durable result. Deletion freed enough payload to admit the other record. |
| Corruption and schema versions | Corrupt file bytes survived retry. A version 2 file retained its version and data. A malformed record was retained and storage became unavailable. |
| Main-looper I/O | The StrictMode listener attributed zero disk reads or writes to favorites code for init, add, playback lookup and remove. The instrumented directory getter also verified off-main lookup. The existing separate cold initialization probe confirmed its startup I/O baseline. |
| Shared UI state | The controlled production Activity added from Popular and Search, exercised a repeated tap, and showed the same membership in Search and Favorites. The favorites list showed artwork and initials. This state owner also drives country, genre, subgenre, exact-tag and paginated rows through the shared catalog row. |
| Catalog failure and playback independence | The controlled test opened Favorites with both HTTP 502 and HTTP 503 catalog failures. Playback from a saved station used one reachable controlled stream. Both Favorites and Now Playing removed the heart while Mini Player, stream advancement, and Stop remained available. |
| Selection and source privacy | The real MediaController rejected a previous selection revision and a save argument containing a source URL. The test inspected snapshots, platform media items and scoped diagnostics for the fixture source. The JVM suite covers echoed source fields and an ABA station selection. |
| Activity and process lifecycle | The controlled test recreated and rotated the Activity. The separate process probe deliberately killed an uncommitted journaled write, installed a same-package replacement with `adb install -r`, and opened the last committed data in a new process in airplane mode, without an active network or catalog fetch. |
| Catalog eviction | The controlled pagination opt-in processed 13 pages and 101 gestures. The selected row left the retained window and Now Playing successfully added it from the current authorized selection. |

The first full Android run exposed two test assertions. The Popular test still expected the pre-Stage 1H inactive heart, and the new outage test could observe the old HTTP 502 message before the 503 request started. The Popular test now checks the enabled heart. The outage fixture holds the second request until the UI shows the fresh loading state, and still checks the exact request count. These corrections affect only Android test code. [Connected attempts](regression-attempts.tsv)

## Resources

[Measurements](resources.tsv) represent a bounded synthetic fixture on the API 37 AVD. The case wrote 300 records, reopened the store, removed one record, scrolled the list six times, navigated between Discover and Favorites ten times, and recreated the Activity five times. Operation timings are wall clock and include scheduled work and state publication. PSS and file descriptors represent the process including activity and instrumentation. The database and sidecars are counted separately from the artwork cache. Synthetic stress records have no artwork URL. Populated, post-navigation, and closed snapshots show finite observations and cannot establish the absence of leaks. The application uses one SQLite helper for the process. The sample explicitly closes its test helper before the last measurement.

The second run used a fresh fixture database and canonicalized Android's no-backup path before matching file descriptors. It measured one database handle while open and zero after closure. The first run's non-canonical comparison was omitted from that metric.

## Public device observations

Two separate instrumentation launches exercised the installed production UI using Radio Browser discovery and public streams. The seed launch selected an HTTP and an HTTPS station after loading actual catalog records, added both through their visible hearts, and opened Favorites. Force-stop separated the launches. In the next process both locally saved records appeared with their display names. Playback required an explicit action. Play for each station began from its saved Favorites row. The verification opened Now Playing, removed the current favorite, observed continuing output and then stopped playback and verified that the notification disappeared. The [public results](public-playback.tsv) contain transport and format only. Third-party branding in public captures remains in the test app's local `files/stage-1h-public` directory, outside Git. Catalog and stream availability can change between runs.

## Controlled screenshots

These are native app captures in their original emulator dimensions, with original synthetic artwork and illustrative test data. Review compared the existing palette, type hierarchy, station row, navigation and Now Playing alignment with the [approved references](../../design/references/) and [accepted Stage 1G captures](../stage-1g/screenshots/). The Now Playing Compose layout source is byte-identical to Stage 1G. The selected heart is the activated Stage 1H affordance.

1. [Popular before adding a favorite](screenshots/01-popular-before.png)
2. [Popular with a selected heart](screenshots/02-popular-saved.png)
3. [Favorites with two saved stations](screenshots/03-favorites-list.png)
4. [Favorites with an active station and Mini Player](screenshots/04-favorites-playing.png)
5. [Now Playing with a selected heart](screenshots/05-now-playing-saved.png)
6. [Offline Favorites after process interruption and restart](screenshots/06-favorites-after-restart.png)
7. [Empty Favorites](screenshots/07-empty.png)
8. [Initials fallback in Favorites](screenshots/08-artwork-fallback.png)
9. [Storage failure with Retry](screenshots/09-storage-error.png)
10. [Favorites after catalog HTTP failure](screenshots/10-catalog-unavailable.png)
