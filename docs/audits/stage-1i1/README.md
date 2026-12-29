# Stage 1I.1 verification evidence

## Source and contrast

The [source and semantic mapping](theme-mapping.md) identifies the immutable Desktop revision, the running QSS cascade, programmatic palette, stage-specific adaptations and license provenance. The three inventories record [Desktop shell values](desktop-palettes.tsv), [original QSS declarations](desktop-qss-colors.tsv) and [resolved Android roles](palette-mapping.tsv). [Contrast measurements](contrast.tsv) cover the eight choices and both effective System appearances.

## Native Android evidence

The controlled Activity uses the shared playback engine, an isolated SQLite favorites database, a counted catalog fixture, a counted artwork store and original synthetic station artwork. All paired theme captures use the same station names, favorite order, ICY title and row contents. System light and dark derive from actual changes to the emulator's night mode. The chooser also distinguishes effective Appearance from selected Theme. System displays use normal Android chrome.

| Theme | Discover | Favorites | Now Playing | Settings |
| --- | --- | --- | --- | --- |
| System light | [Discover](screenshots/system-light/01-discover.png) | [Favorites](screenshots/system-light/02-favorites.png) | [Now Playing](screenshots/system-light/03-now-playing.png) | [Settings](screenshots/system-light/04-settings.png) |
| System dark | [Discover](screenshots/system-dark/01-discover.png) | [Favorites](screenshots/system-dark/02-favorites.png) | [Now Playing](screenshots/system-dark/03-now-playing.png) | [Settings](screenshots/system-dark/04-settings.png) |
| Dark | [Discover](screenshots/dark/01-discover.png) | [Favorites](screenshots/dark/02-favorites.png) | [Now Playing](screenshots/dark/03-now-playing.png) | [Settings](screenshots/dark/04-settings.png) |
| Classic | [Discover](screenshots/classic/01-discover.png) | [Favorites](screenshots/classic/02-favorites.png) | [Now Playing](screenshots/classic/03-now-playing.png) | [Settings](screenshots/classic/04-settings.png) |
| Cyberpunk | [Discover](screenshots/cyberpunk/01-discover.png) | [Favorites](screenshots/cyberpunk/02-favorites.png) | [Now Playing](screenshots/cyberpunk/03-now-playing.png) | [Settings](screenshots/cyberpunk/04-settings.png) |
| Nordic | [Discover](screenshots/nordic/01-discover.png) | [Favorites](screenshots/nordic/02-favorites.png) | [Now Playing](screenshots/nordic/03-now-playing.png) | [Settings](screenshots/nordic/04-settings.png) |
| Graphite | [Discover](screenshots/graphite/01-discover.png) | [Favorites](screenshots/graphite/02-favorites.png) | [Now Playing](screenshots/graphite/03-now-playing.png) | [Settings](screenshots/graphite/04-settings.png) |
| Ivory | [Discover](screenshots/ivory/01-discover.png) | [Favorites](screenshots/ivory/02-favorites.png) | [Now Playing](screenshots/ivory/03-now-playing.png) | [Settings](screenshots/ivory/04-settings.png) |
| Obsidian | [Discover](screenshots/obsidian/01-discover.png) | [Favorites](screenshots/obsidian/02-favorites.png) | [Now Playing](screenshots/obsidian/03-now-playing.png) | [Settings](screenshots/obsidian/04-settings.png) |

Other captures cover [Search loading](screenshots/states/loading-search.png), [empty Search](screenshots/states/empty-search.png), [Search error](screenshots/states/error-search.png), [empty Favorites](screenshots/states/empty-favorites.png), [landscape Now Playing](screenshots/states/landscape-now-playing.png) and [enlarged-font Now Playing](screenshots/states/large-font-now-playing.png).

The before-and-after review uses the preserved Stage 1H native [Popular](../stage-1h/screenshots/02-popular-saved.png), [Favorites](../stage-1h/screenshots/04-favorites-playing.png) and [Now Playing](../stage-1h/screenshots/05-now-playing-saved.png) captures, and the imported Dark captures above. The previous captures show the same Studio station identities and use the accepted Compact Professional geometry. Stage 1I.1 includes a controlled ICY title in the expanded player. The [approved prototype images](../../design/references/) remain the layout references.

Image inspection verified 41 native portrait images at 1,095 × 2,190 and one landscape image at 2,190 × 1,095. In the before-and-after Now Playing pair, the synthetic cyan artwork pixels retain the same 493 × 660 bounding box at `(385, 516)`.

## Runtime validation and resources

- [Focused and opt-in attempts](focused-attempts.tsv) record build, emulator and driver failures separately from completed tests. The final theme-stress attempt and the existing startup StrictMode probe passed.
- [Resource samples](resources.tsv) represent the isolated API 37 AVD. Across 24 selections, one engine, one audio connection, one retained playback ViewModel and one SQLite handle served the application. Rendered buffers advanced from 378 to 1,573. Catalog and artwork counters remained at two each. Favorite order and database bytes remained identical. Stop closed the controlled stream and cleared the notification.
- Sample PSS ranged from 159,179 to 164,975 KiB, process descriptors from 190 to 207, and threads from 49 to 50. These values include the instrumentation process, decoded fixtures and the mock stream server. The finite sample does not establish an absence of leaks. The Android test filtered StrictMode observations to theme, Settings and appearance code, with zero attributed main-looper violations.

## Interim build notes

The initial clean builds in both modes completed, as recorded in [the initial build table](initial-clean-build.tsv). Lint reported a new `ModifierParameter` warning in the private Settings row because `Modifier` followed a different optional parameter. Reordering those parameters preserved the screen behavior and allowed a fresh build of the final source.

## Final build evidence

[Build results](build.tsv), [test counts](test-counts.tsv), [Lint diagnostics](lint.tsv), [dependency graphs](dependency-graphs.tsv), [merged manifests](merged-manifests.tsv), and [package sizes, R8 and archive inspection](package-sizes.tsv) record the final output. The [connected regression result](regression-attempts.tsv) and [individual Android cases](android-tests.tsv) distinguish passed and skipped tests. [File inventory](files.tsv) provides the complete rollback scope and SHA-256 digests of the native evidence.
