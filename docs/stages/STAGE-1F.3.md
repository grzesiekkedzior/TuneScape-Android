# Stage 1F.3 — Production station search

The starting commit was `4baf4856120ee9e38660c998fc67a0dec9690bad` on `feature/architecture-foundation`. Stage 1F.2A was committed and the working tree was clean. The approved Compose shell keeps Popular, Countries and Genres. The search field displays station-name results across the catalog from any Discover category.

## Architecture and input

`AppViewModel` is the authoritative owner of the entered text, selected category and normalized query revision. It caps the displayed input at 128 Unicode code points without splitting a valid surrogate pair. Submission trims leading and trailing whitespace, preserves internal whitespace, punctuation, accents and case, and requires at least two Unicode code points. Whitespace-only input leaves the selected category visible. Outer whitespace edits that normalize to the existing query keep its revision and create no duplicate request.

`DiscoverViewModel` holds Popular and Search in independent immutable StateFlows and shares the existing application-owned repository. Search publishes Idle, TooShort, Debouncing, Loading, Content, Empty or Error. Query-bearing states identify the normalized query and revision that produced them. Activity lifecycle collection forwards active routes, and the renderer accepts a result only when its key matches the current route input. An edit that leaves and returns to the same normalized name produces a fresh revision.

## Execution and presentation

An eligible edit schedules a 400 ms debounce before calling `StationRepository.searchStations(name, limit = 50, offset = 0)`. Keyboard Search submits eligible pending work immediately, preserves the text and clears focus. An active or completed equivalent query is reused. Retry refers to the current Error key and starts one immediate request. Replacing, clearing or leaving an active search cancels its job. A cancellation check before each result publication rejects completions from a non-cooperative source. The UI also rejects state whose query revision is outdated. The repository retains ownership of its existing mirror retries.

The search field has a labeled Clear search action while it contains text. Clear and Android Back from the top-level Discover search return to the selected category. Explicit category selection exits search mode and clears text. Favorites and Settings preserve the text and completed state while cancelling unfinished work. Returning to Discover restarts at most one unfinished search through debounce. Going below STARTED cancels unfinished work. Activity recreation and rotation preserve the ViewModels and in-memory input. A process restart begins in Popular. Clearing search reuses an already loaded Popular page and its current list position while Discover remains composed.

Loading, empty, error and Retry are inline beneath **Search results**. The brand, field, category selector and bottom navigation remain available. Browse Countries and Genres retain their existing content. Popular and Search share the visible-row renderer and `StationArtworkStore`. Visible search results can reuse a matching thumbnail from Popular. Exiting a search releases its row consumers and keeps successful cache entries. Artwork resolution is independent of result publication.

## Catalog, security and privacy

The existing source sends a safely encoded `name` parameter with `nameExact=false` to `/json/stations/search`. Radio Browser matches station names containing the name term, orders results by name and filters records flagged broken using the existing request parameters. The implementation preserves source order and keeps the first result for a duplicate ID. Catalog scope is by name, with the service controlling its own matching and collation. [Radio Browser API reference](https://docs.radio-browser.info/)

The existing host discovery, DNS/PTR and mirror checks, HTTPS transport, bounded response, strict JSON decoder, mapper, deadlines and cancellation still apply. Search sends the normalized name to Radio Browser. Query text lives in memory and is absent from production logs, analytics and artwork parameters. Visible artwork can contact the station's independently validated HTTPS artwork host. Test-only diagnostics report a fixed public test input and aggregate metrics. The stage adds no dependencies or permissions and preserves GPL-3.0-only licensing.

## Validation and limits

The online and clean offline builds each passed 208 JVM cases, including all 200 baseline cases. Lint reported zero errors and retained the baseline counts of 21 online and 14 offline warnings. The 21 resolved dependency reports matched the baseline. Debug and release merged manifests were byte-identical to their Stage 1F.2A counterparts. The online release APK was 4,019,254 bytes and the AAB was 6,971,213 bytes. Release inspection verified the R8 mapping, unchanged raster and native entries, and absent test fixtures.

The standard Android API 37 regression passed 88 cases, including all 85 baseline cases and three additions. Four opt-in cases were skipped in that run. The public search probe and the controlled screenshot cases passed separately. The two Stage 1F.2A unstable cases passed during this stage's only full attempt, after rebooting the dedicated AVD with system animation scales set to zero.

Stage result: **PASS**. The production Android APK, the monitored public transport probe, the software keyboard and rotation, and the controlled tests all met the stage checks. App UID traffic totals combine catalog and artwork within the measured windows.

See the [Stage 1F.3 audit](../audits/stage-1f3/README.md) for executable checks, regression attempts, native screenshots and traffic measurements. Search loads one page of up to 50 source records. Validation and deduplication can yield fewer mapped results than the page size. Stage 1F.5 must account for source pagination before inferring catalog exhaustion. The feature keeps the existing artwork coverage and older Android and physical-device verification limits.

## Rollback and manual verification

Use the audit's [file inventory](../audits/stage-1f3/files.tsv) to reverse only the Stage 1F.3 changes against the starting commit. Review overlapping edits and preserve the owner's changes, the approved UI references, Popular catalog, artwork caches, playback and prior audits. Remove only the new audit and stage files if rolling back the whole stage. Dependency and manifest reversal is unnecessary.

Open the existing project in Android Studio with its approved Gradle JDK, select the debug variant and run on an emulator or device. Start in Discover / Popular. Enter a one-character term and check the inline length prompt, then enter a station name such as `jazz`. Verify loading, result rows and the Search action on the keyboard. Use **Clear search** to restore Popular, then repeat from Countries and Genres. Switch tabs during an unfinished search and return. Rotate with completed results visible and verify that the input and results are retained. The public catalog changes over time, so specific names or counts may differ.
