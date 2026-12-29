# Pagination observations

## Device and controlled attempts

The audit reuses the isolated TuneScape Stage 1F.4 AVD with API 37, four virtual CPU cores, and a 1,095 × 2,190 portrait viewport at 480 dpi. The full regression script reboots it and disables system animations before running the standard suite.

The first focused run returned the requested continuation windows but timed out targeting a specific row beyond the fold in Popular and Search, and timed out trying to click the already selected Genres chip. The next run used known station order for physical scroll direction and Android Back for the genre parent. Search and Browse passed. Popular still timed out locating the first appended row. The third run observed that row by taking a shorter scroll after the loading footer had disappeared. It passed Search and Browse and reached the Popular error and Retry, then began scrolling against the old footer before the updated rows became visible to UI automation. The next focused attempt waited for that footer to retire. Assertions for retained rows, exact offsets and recovered results are kept in the production-Activity test.

The fourth focused run selected the Popular case and passed it. The fixture requested offsets 0, 50 and 100. A synthetic HTTP 502 at offset 100 left the prior rows visible, and Retry repeated offset 100. The first window consumed 50 raw records with two rejected. The second returned 50 mapped records and repeated one ID across pages. The final window returned nine records. The observed retained peak was 106 unique stations. The first repository call took 2 ms. The second took 11,111 ms, including the deliberate test gate. From gate release to observation of an appended row took 156 ms. Retry to observed rows took 150 ms. In the successful Search and Browse cases, replacing the query cancelled one append and leaving for Settings cancelled one tag append. The resumed tag repeated the retired offset. These are fixture measurements with gesture timing and scheduler overhead.

The shared artwork fixture recorded one fetch, 107 memory hits and one active fetch at peak. The short Popular run sampled PSS at 129,814 and 130,310 KiB before and after the scroll sequence. It sampled 27 threads at both points and file descriptor counts of 157 and 161. These two samples do not resolve the earlier descriptor observation. The eight captures were visually checked against the established native station row, dark palette, navigation and insets. The append states use a compact footer within the station list.

The first full Android run passed all 92 baseline cases and two added cases. The new Search test timed out seeking its original single target row while scrolling. The focused run had already observed a Search append and cancellation. The test now independently observes offset 50 in the fixture requests and requires a visible row from the appended window, which avoids relying on the scroll gesture to land on row 51. The existing assertion that query replacement cancels an active append remains in place. [Full regression attempts](regression-attempts.tsv)

An isolated follow-up observed the offset-50 response and time out with only pre-append rows 35–40 in its accessibility snapshot. That path now uses the longer station-viewport swipe from the live probe when seeking the Search window. It falls back to bounded screen coordinates when the accessibility snapshot has no scrollable node. The exact offset and appended-row assertions remain in place.

The sixth focused run selected Search and passed. It observed offset 50 and an appended row, then changed the query while the offset-100 operation was pending. The old operation was cancelled and the new query started at offset zero. The test exported the updated Search fixture capture.

The second full Android run used the same AVD settings as the first and passed all 95 regular cases in 4 minutes 34 seconds, with six opt-in skips. The screen-off playback and Settings-to-Discover cases also passed in the first attempt. The earlier instability remains documented. [Final Android cases](android-tests.tsv) · [Full regression attempts](regression-attempts.tsv)

[Raw controlled timing and count samples](controlled-pagination.tsv)

## Public observations

The opt-in probe uses the production Activity, repository, strict decoder and mapper, along with the same discovery and secure HTTP policy. Its instrumentation-only decorator samples at most two windows per station criterion and records mirror, status, response bytes, raw and mapped counts, and appearance of a new row from offset 50. It keeps public screenshots outside version control.

The first public run displayed offsets 0 and 50 for Popular, Albania and Rock. Each successful window used one attempt against `de1.api.radio-browser.info`, returned HTTP 200 over TLS 1.3, and contained 50 usable records. Each of these three lists reached 100 retained unique stations. The first Search attempt for `jazz` loaded offset zero and received HTTP 502 at offset 50. The second public run sampled only the same search and received HTTP 503 at offset zero. The first monitored run observed 145 artwork requests, four memory hits and 13 cancellations at a peak of four simultaneous artwork jobs. The three resulting public captures were reviewed locally.

The third public run sampled the alternative station-name search `radio` and received HTTP 502 at offset zero. All these observations used the same production discovery, security, timeout and retry policies.

The fourth run repeated only `radio` and passed. The initial result had 50 raw records, four rejections and 46 visible candidates. The app requested the following window at offset 50, which returned another 50 usable records. The test observed a new station from that window and 96 retained unique IDs. Both requests returned HTTP 200 on TLS 1.3. The append body had 83,254 bytes, took 3,564 ms at the repository, and was observed on screen at 8,907 ms from repository entry, including viewport scrolling and observation delay. The separate Search capture is stored locally. The earlier HTTP 502 and 503 observations remain recorded.

[Measured public windows](public-pagination.tsv)
