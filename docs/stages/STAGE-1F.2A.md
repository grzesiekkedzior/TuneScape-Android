# Stage 1F.2A — Secure station artwork

The starting point is commit `f77b2c502840dea42d8f2f3b88389c1221433848` on `feature/architecture-foundation`. This stage adds optional station logos in Discover / Popular and removes the trailing “Top stations” label. The [approved design amendment](../design/UI-DESIGN-SPECIFICATION.md#owner-approved-stage-1f2a-amendment) preserves the original references and station-row geometry.

## Architecture and security

- `StationArtworkStore` owns the work queue and memory, disk and failure caches. It keys successful results by SHA-256 of the validated artwork URL, thumbnail variant and cache version. A different favicon on the same station creates a different key. Different stations with identical URLs can share work. The larger variant is available for future consumers.
- `ArtworkHttpClient` owns connections independently of both the catalog and playback. It uses OkHttp 5.5.1, the audited stream URL policy, public-address policy, DNS validation and socket factory. The raw URL is checked before OkHttp canonicalizes it. All DNS answers must be public, and the direct socket checks the resolved address again. Public HTTPS is required from the first request through the final response. The standard platform trust and hostname checks apply. The client uses HTTP/1.1, keeps no idle connections and disables automatic retries, cookies, proxies, authentication and redirects.
- Only the mapped `RadioStation.faviconUrl` is eligible. HTTP-only records use initials and retain their original URLs. Missing and rejected values require no HTTP request. Redirects use explicit validation with a maximum of three hops and a visited set. Four resolver workers use a queue-free handoff and retire when idle. Cancellation releases the per-request DNS owner and cancels its OkHttp call. The [threat model](../audits/stage-1f2a/threat-model.md) records the trust boundaries.
- `ArtworkDecoder` recognizes PNG, JPEG and WebP by their bytes, checks their framing and requires content type to agree when declared with a specific type. Missing content type and `application/octet-stream` are accepted after validation. BitmapFactory reads source dimensions before pixel decoding. Android 28 and later use software ImageDecoder with partial-image rejection and sampled sRGB output. API 24–27 use BitmapFactory with power-of-two sampling. PNG and WebP animation signatures, unsupported formats, oversized images, and invalid or mismatched content use initials. GIF, ICO, SVG, XML and HTML are outside the format set.
- Visible items in the production Popular list may request the 128 px variant. The Compose effect is scoped to an intersecting row and the STARTED Activity. A URL change discards the previous bitmap state. Activity recreation can rebind to cache, and navigation, backgrounding and scrolling cancel a request when its last consumer leaves. The work queue preserves a shared request while any consumer remains. Native decoding can finish once entered, and the active slot remains occupied during cleanup. The bitmap update checks cancellation after decoding. The 43 dp artwork tile contains the decoded image at its original aspect ratio and retains the existing color behind transparent pixels and unused space.

## Budgets and cache policy

| Resource | Limit |
| --- | --- |
| Body data fed to the decoder | 512 KiB after HTTP decompression |
| Source dimensions and area | 2,048 px per axis and 4,194,304 pixels |
| Decoded output | 128 px or 512 px maximum axis, four allocation bytes per target pixel budget |
| Active and waiting work | Four active, 32 unique pending |
| Download deadline | Eight seconds for the redirect chain, with three seconds for each connection and four seconds of read inactivity |
| Memory cache | 8 MiB byte-based LRU with Android trim handling |
| Disk cache | 32 MiB and 512 transformed entries, with up to one bounded temporary file during replacement |
| Successful result age | Seven days from entry creation |
| Failure cache | 256 in-memory keys, 10 minutes for policy, format, size and HTTP 404 outcomes, one minute for remaining HTTP and network failures |

Memory accounting uses bitmap allocation size. Visible Compose references and up to four download and decode operations can consume memory in addition to the cache. Eviction drops the cache's reference and leaves displayed bitmaps valid. App-private `cacheDir/station-artwork-v1/` stores lossless PNG with preserved alpha plus a small header containing the cache signature and creation timestamp. Disk writes sync a temporary file before same-directory atomic rename. File modification time tracks disk LRU. A fresh store removes interrupted temp files and prunes old or invalid headers. Reads enforce age and size and revalidate the PNG. File names and metadata contain no raw URLs or query strings. Deleting the directory only clears derived artwork.

The initializers and transport operate independently. Production requests carry a fixed application User-Agent and image Accept list. Connections can reveal users' IP addresses and the requested image paths and queries to artwork hosts. Visible artwork can add intentional traffic at startup after the catalog publishes content. No dependency, version, license inventory, platform target or manifest declaration changes are needed. The stage uses existing GPL-3.0-only project code and approved dependencies. Android's [BitmapFactory allocation guidance](https://developer.android.com/topic/performance/graphics/load-bitmap.html) and [sampling options](https://developer.android.com/reference/android/graphics/BitmapFactory.Options) inform the decoder limits.

Station names and branding may be subject to copyright and trademark. Radio Browser supplies the URLs and does not establish redistribution permissions. Release packages contain no imported station branding. The versioned screenshot set uses original fixture images. Full captures with public branding are available as ignored local audit evidence and require a separate distribution review before republication.

## Validation and operational evidence

Windows Gradle validation covered debug assembly, JVM tests, Lint, release APK and release AAB. Online and clean offline JVM runs each passed 200 cases, including all 190 existing cases. Lint reported zero errors and the same warning counts as Stage 1F.2, with 21 online and 14 offline. R8 produced release mappings with compiler 9.5.29 and minimum API 24. All 21 exported dependency comparisons matched the baseline. Debug and release merged manifests were byte-identical to their Stage 1F.2 versions.

The online unsigned release APK was 4,001,158 bytes, up 31,724 bytes, and the online AAB was 6,958,383 bytes, up 29,858 bytes. Package inspection found identical raster, native library and packaged license/notice entries and no test fixture markers. Three public images appeared across six visible production rows in the bounded emulator test. The complete [audit index](../audits/stage-1f2a/README.md) links the Android regression outcomes, package comparisons, public and controlled measurements and screenshots.

The final Android API 37 run passed all 85 regular tests, including all 78 existing cases and seven additions. Three opt-in cases were skipped in that run. The public artwork probe passed separately. Two earlier complete runs each had a different existing test failure, both of which passed in the final run after rebooting the AVD and disabling its system transition animations. [All three attempts](../audits/stage-1f2a/regression-attempts.tsv) are recorded separately.

Stage result: **PASS** for the listed artwork, UI, build and emulator checks. The production emulator measurements use app UID attribution, runtime counters and observations of the idle startup state. The emulator's packet capture could not corroborate individual host connections.

## Limitations

HTTPS-only retrieval, current format and size limits and a one-attempt policy can reduce logo coverage. The restricted public sample establishes observed compatibility for that viewport. Android 24–27 use the platform's more tolerant BitmapFactory decoder after framing and size checks. Platform image decoder vulnerabilities depend on the device's OS security patch level. This stage inherits the toolchain's embedded compiler Guava finding, earlier Android runtime verification gaps and physical-device verification limits.

## Safe rollback

Review the file inventory in the audit before reverting anything. Restore only this stage's edits against the starting commit and remove only the listed stage-added files and optional local screenshots. If the owner has added overlapping changes, apply a reviewed reverse patch to individual hunks and keep those changes. Leave the Stage 1F.2 catalog, playback implementation, historical approval references and previous audit evidence intact. Clear the app-private `cacheDir/station-artwork-v1/` directory on a test device if desired. Rerun debug assembly, JVM tests and Lint. No dependency or manifest reversal is required.
