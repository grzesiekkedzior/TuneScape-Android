# Emulator observations

The emulator used Android API 37 and a 1,095 × 2,190 viewport at 480 dpi. These are bounded observations on that emulator. The controlled fixtures and certificate trust exist only in the test build.

## Public artwork probe

The opt-in probe ran the production repository, artwork transport, decoder, cache and Discover Activity. It read one page and loaded images for the initial viewport, with no public scrolling. It compared each visible artwork region with the same row's initials before enabling the loader. Station and host identifiers and raw URLs are absent from the diagnostics.

| Metric | Observation |
| --- | ---: |
| Mapped station records examined | 50 |
| Supplied favicon URLs | 45 |
| Missing favicon URLs | 5 |
| HTTPS favicon URLs | 40 |
| HTTP-only favicon URLs | 5 |
| Visible station rows | 6 |
| Visible URLs eligible for the artwork client | 4 |
| Artwork HTTP calls initiated, including redirects | 5 |
| Decoded and observed in the viewport | 3 |
| Policy rejections after admission | 0 |
| Invalid, unsupported or over-limit image responses | 1 |
| HTTP, network and timeout failures | 0 |
| Memory and disk hits, cold probe | 0 / 0 |
| Cache misses | 4 |
| Shared and cancelled work | 0 / 0 |
| Peak active and pending artwork work | 4 / 0 |
| Body bytes read after HTTP decompression | 33,482 |
| Allocated bitmap cache bytes | 148,864 |
| Stored PNG and header bytes | 18,522 |
| Public station rows observed by | 3,656 ms from Activity launch call |
| First changed artwork region observed by | 717 ms from return of Activity recreation with the loader enabled |

Five HTTP-only URLs in the page demonstrate the coverage cost of HTTPS-only retrieval. A record with a missing or ineligible favicon remains usable. A response counted in the image rejection category can fail size, format, framing, dimension or decode checks. The public sample does not establish a catalog-wide rate.

## Controlled cache and scroll observations

| Metric | Initial display and recreation | Three scroll actions and navigation |
| --- | ---: | ---: |
| First rows observed from Activity launch | 2,139 ms | — |
| First logo observed from Activity launch, including fixture wait | 2,687 ms | — |
| Requests initiated | 3 | 26 |
| Successfully decoded | 2 | 24 |
| Rejected or failed | 1 network failure | 0 |
| Memory hits / disk hits | 2 / 0 | 4 / 0 |
| Misses | 3 | 26 |
| Shared requests / cancellations | 0 / 0 | 3 / 2 |
| Peak active / pending | 3 / 0 | 4 / 1 |
| Body bytes delivered by fixture | 435 | 3,984 |
| Memory cache bytes | 36,288 | 221,184 |
| Disk entry bytes | 459 | 4,272 |

The scroll case used 50 local catalog fixtures. It measured process PSS at 138,601 KiB before the sequence and 132,993 KiB after it. Thread counts were 32 at both measurement points. File descriptors went from 150 to 162 across the sequence, including the Activity and automation harness. Artwork work had drained by the last sample. These short measurements cannot establish long-term memory or descriptor behavior. The deterministic queue test separately saturated all four active slots and all 32 waiting slots. The disk test used a new store with the same cache and verified a disk hit before checking expiry and corruption recovery.

## Production APK, privacy and visual comparison

The [startup record](startup.tsv) uses the application UID, distinguished from the test package and operating-system UIDs. It covers the installed debug APK started outside instrumentation, first with a cold artwork cache and then in another process with the warmed cache. Each startup observed the Popular viewport and confirmed absence of the playback service. The APK showed the same logo-and-initials mixture verified by the instrumented public probe. Temporary cache file count, filesystem consumption and UID traffic are reported as observed. The UID counters include catalog and artwork together.

Cold start showed six rows by 4,344 ms and accounted for 437,649 received and 14,654 sent bytes on the application UID. The warm process showed six rows by 4,297 ms with 375,803 received and 8,375 sent bytes. Three disk entries occupied 44 KiB of filesystem blocks at both checkpoints. The warm result is consistent with reusing those entries. Network totals also include the catalog and any transport overhead, so their difference is not a standalone artwork byte count.

The emulator's Ethernet capture returned a PCAP header with no frames. This limits packet-level attribution, so the endpoint check also relies on the isolated catalog and artwork code paths, the controlled HTTPS header checks and the absence of a playback session during the production start. The catalog read and visible artwork reads are intentional. The change adds no analytics, advertising, remote fonts, click-report operation or requirement for Google Play Services. The existing EmojiCompat initialization and Media3 platform diagnostics settings remain in force. Artwork hosts can observe the device IP and the image request target.

Compared with the approved Popular reference, the two authorized changes are visible in the native screen. The control alignment, tile dimensions, section typography, row density and navigation preserve the established Compose layout. The controlled captures show the same row positions before and after the images resolve. The historical reference contains illustrative playing state and a Mini Player, while the actual Discover APK continues to open without playback.

## Android regression conditions

The first full run reported an existing playback case in `Connecting` where the assertion expected `Playing` after switching the screen off. The second run passed that case and reported an existing Discover case unable to perform the accessibility click back from Settings. The third run used the same isolated AVD after a reboot, with the three Android system animation scales set to zero for that regression run. Test code and assertions were identical across the attempts. Screenshots and public observations were collected before changing those AVD settings. See [the recorded outcomes](regression-attempts.tsv). The regular suite omits the public artwork probe, the earlier public catalog probe and the visual export test unless opted in. The public artwork probe and the two controlled screenshot tests were also executed separately.
