# Stage 1F.4 — Countries, Genres and All Tags

The starting commit was `8e1a4399e1e612a55597e517d4aca712b4d6ad08` on `feature/architecture-foundation`. Stage 1F.3 was committed and the working tree was clean. Its versioned audit records show 208 passing JVM tests online and offline, 88 passing Android tests with four opt-in skips, and a separate successful public search probe. They record successful Windows build, offline, Lint, and release tasks, zero Lint errors with 21 online and 14 offline warnings, 21 matching dependency reports and byte-identical merged manifests. The Stage 1F.3 unsigned online APK was 4,019,254 bytes and its AAB was 6,971,213 bytes. [Stage 1F.3 audit](../audits/stage-1f3/README.md)

## Ownership and navigation

`AppViewModel` is the authoritative owner of the selected Discover category, detail stack, selected chip, entered global query and local tag filter. A separate `DiscoverCatalogViewModel` handles asynchronous country, genre and tag browse work. It shares the application-owned `StationRepository` with `DiscoverViewModel`, which retains Popular and Search. The Activity forwards only the active browse route while STARTED. The browse StateFlow carries a route, request generation and a phase of NotRequested, Loading, Content, Empty or Error. The expected route gates rendering. Cancellation and the generation check prevent retired work from publishing or entering the cache. Retry accepts only the current error snapshot.

The Countries and All Tags directories each retain their successful list or successful empty state. A 12-entry access-ordered map retains up to 50 distinct stations per successful page, including empty results. Page keys use an ISO country code or the exact tag sent to Radio Browser. Genre and tag destinations can share a page with the same exact tag. Retention lasts for the ViewModel lifetime. Entries are lost on process death or LRU eviction. Error results are not retained across departure, and no refresh timer or persistent catalog storage is used.

Country and genre details return to their directory or grid. Selected tags return to All Tags and preserve its local filter. The established in-app Back control and Android Back use the same parent route. Discover preserves the parent directory and grid list positions during child browsing and tab changes. Global search overlays the active Discover route, including a nested detail. It remains a station-name search across the catalog. Clearing text or pressing Back from search restores the previous route and any retained result. Explicit category selection exits search and opens the category root. Unfinished browse operations retire on departure, query activation, backgrounding and ViewModel destruction.

## Countries and counts

Countries use the existing `/json/countrycodes` operation. The mapper trims and normalizes ISO 3166-1 alpha-2 codes and derives localized English names through the platform ISO inventory. Missing or invalid codes are rejected and duplicates keep the first valid identity. The screen sorts names by root-locale lowercase and uses the code as a deterministic tie breaker and lazy-list key. Flags use local regional indicators with a two-letter code when the local font cannot render a flag. Country details use the existing `countrycode` filter at the station endpoint.

Country and tag directory rows display a nonnegative numeric count reported by Radio Browser where present. The directory uses `hidebroken=true` to exclude broken entries from the aggregate. Counts can differ from filtered page sizes because of record validation, duplicate handling, service checks and public catalog changes. A numeric zero, when provided, is displayed. Missing, negative or malformed count fields leave the count absent and do not invalidate an otherwise usable entry. [Radio Browser country-code and tag parameters](https://docs.radio-browser.info/)

## Curated labels and exact tag criteria

The approved tile order, colors, glyphs and Rock and Jazz chips use the existing Compose controls. The `Genre` definitions contain the positive remote criteria separately from Android label resources. The following registry maps each visible parent or chip to one exact catalog tag.

| Parent and exact tag | Existing chips and exact tags |
| --- | --- |
| Rock · `rock` | Classic Rock · `classic rock`, Alternative · `alternative`, Hard Rock · `hard rock`, Indie · `indie` |
| Pop · `pop` | |
| Jazz · `jazz` | Smooth Jazz · `smooth jazz`, Bebop · `bebop`, Swing · `swing`, Jazz Fusion · `jazz fusion` |
| Classical · `classical` | |
| Electronic · `electronic` | |
| Ambient · `ambient` | |
| Hip-Hop · `hip-hop` | |
| Blues · `blues` | |
| Metal · `metal` | |
| Country · `country` | |
| Reggae · `reggae` | |
| All Tags | Opens the tag directory |

The bounded preflight directory and two filtered directory requests observed all listed names on a public mirror, including the rarer `bebop` and `jazz fusion`. It also observed both `hip hop` and `hip-hop`. Hip-Hop deliberately uses the latter only. The All chip restores the parent tag criterion. A Rock page queries `tag=rock&tagExact=true`. The app uses one exact tag per request and leaves coverage of alternative spellings to the service's data. Radio Browser documents `tagList` as all-tags matching. Multiple-alias OR aggregation is outside this stage. [Radio Browser advanced station search](https://docs.radio-browser.info/)

## All Tags and repository boundaries

`StationRepository` adds `getTags()` and `getStationsByTag(tag, limit, offset)`. Tags and curated genres share the second operation. `StationTag` contains the name and optional count. The model preserves the trimmed spelling, accents and allowed punctuation, and the directory deduplicates by root-locale lowercase identity. A tag may contain multiple words. It must be nonblank and contain at most 128 code points, excluding controls and the comma separator. The request keeps the selected catalog spelling and uses the existing HTTP query encoder, including for reserved characters.

The tag directory requests the first 500 entries from `/json/tags` by descending reported station count, with `offset=0` and `hidebroken=true`. The existing API allows limit and offset. The app filters its bounded local result by the existing All Tags search field and sorts matches alphabetically. The screen identifies this directory as partial. The parser applies the existing 1 MiB directory byte budget and rejects a response with more than 500 raw records. Station pages use the existing 4 MiB station budget. Only the fixed `/json/tags` endpoint was added to the transport allowlist.

All station lists request `limit=50`, `offset=0` and `hidebroken=true`, and preserve mapped service order. Stage 1F.5 will need the raw record count, mapped and rejected counts, duplicate count, correct next offset and explicit end-of-results handling before advancing the station window. The number of rendered rows is an unsuitable next offset.

## Artwork, security and privacy

The new station destinations use the same visible-row layout and application-wide artwork store as Popular and Search. Initials remain available during image loading and for unavailable images. The row size and artwork resource limits follow Stage 1F.2A. Station-row tags remain plain text. The existing Now Playing tag chips retain the shared tag-detail route for the design fixture.

The app sends a selected ISO code or exact tag to Radio Browser through the same HTTPS, mirror discovery, DNS/PTR validation, deadline and retry policies. The new directory reuses strict UTF-8, strict JSON, nesting and duplicate-field checks. Search retains its independent global name criterion. The stage adds no browsing history, telemetry, clicks endpoint or stream startup. Visible images can contact the validated logo host under the existing artwork policy. Dependencies, permissions, EmojiCompat remediation and Media3 diagnostics settings are unchanged.

## Verification

The online and clean offline builds each passed 216 JVM tests, including all 208 baseline cases. Their debug, Lint, release APK and AAB tasks completed. Lint recorded zero errors, with 21 online and 14 offline warnings. All 21 exported dependency comparisons matched the earlier audit. The merged debug and release manifests were byte-identical to their Stage 1F.3 counterparts. The online and offline debug APKs were 16,622,363 bytes and the unsigned release APKs were 4,037,782 bytes. The release AAB was 6,998,058 bytes online and 6,997,988 bytes offline. R8 produced its release mapping with compiler 9.5.29 and minimum API 24. Raster, native and packaged license/notice entries matched the baseline. [Build and package evidence](../audits/stage-1f4/README.md#validation-records)

The first full Android run exposed a fixture search display regression. The second full run after the display fix passed all 88 baseline cases and four new cases, with five opt-in cases skipped. Both previously unstable Stage 1F.2A cases passed in both attempts. The separate public Android probe passed all nine measured operations and restored the nested tag page without a new request. The public probe was completed against the production route before the fixture display correction. [Regression attempts](../audits/stage-1f4/regression-attempts.tsv) [Public operations](../audits/stage-1f4/public-browse.tsv)

See the [Stage 1F.4 audit](../audits/stage-1f4/README.md) for controlled results, build and regression records, public Android observations, measurements and screenshots. Coverage depends on mutable public tag metadata, the first-page boundary, the canonical single-tag criteria and the partial directory. Earlier physical-device, older Android and artwork descriptor observations remain open.

The Stage 1F.4 verdict is **PASS**. Stage 1F.5 can begin after owner review. Its first contract decision should specify how to advance from the raw remote window when decoding and mapping reject or deduplicate records.

## Rollback and manual verification

Review the [file inventory](../audits/stage-1f4/files.tsv) against the starting commit and reverse only the Stage 1F.4 changes. Preserve overlapping owner edits, the accepted reference images, previous audits, Popular, global Search, playback and the shared artwork store. Remove the new stage documentation and audit evidence only when rolling back the whole stage. No dependency or permissions reversal is required.

Open the project in Android Studio with its approved Gradle JDK and run the debug variant. In Discover, open Countries, select an available country and check its first station page. Return with Back. Open Genres, select Jazz, select Smooth Jazz and then All. Open All Tags, use its local filter and choose a tag. Start global search in a detail view and press Clear search to restore that detail. Rotate with a detail page open and confirm the selected criteria and displayed results remain. Verify both the system and in-app Back paths. Public names and counts can vary between runs.
