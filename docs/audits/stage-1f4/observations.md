# Catalog observations

## Baseline and preflight

Stage 1F.3 audit data was verified in the versioned test counts, build, dependency, manifest, Lint, package and regression records. It contains 208 JVM passes online and offline and 88 Android passes, giving 296 regular regression cases. Its only full Android attempt passed both older unstable cases. The Stage 1F.3 audit holds the original failure context from Stage 1F.2A.

The official Radio Browser documentation describes separate country-code and tag directories and the exact-tag option in advanced station search. A bounded desktop request to a public mirror returned 500 entries for the 500-entry tag limit. It found all parent criteria and six of the eight chip tags on that page. Two filtered directory requests, each limited to ten results, confirmed `bebop` and `jazz fusion`. The latter also returned a longer substring match in the directory filter. Exact-tag station queries use the independent `tagExact=true` option. Only the canonical tag is sent for each curated selection. [Radio Browser API reference](https://docs.radio-browser.info/)

## Emulator configuration

The isolated Stage 1F.4 AVD uses API 37, four virtual CPU cores, and a 1,095 × 2,190 viewport at 480 dpi. Full regression attempts record their device and animation configuration individually. Prior Stage 1F.2A failures in screen-off playback and the Settings-to-Discover accessibility click remain documented and are checked in the regular test selection. Stage 1F.3 passed both on a rebooted AVD with the system animation scales set to zero.

## Installed APK and startup observation

The initial production launch during host builds encountered an input-dispatch ANR waiting 5,003 ms for `FocusEvent(hasFocus=true)`. The main thread was waiting in the platform's `HardwareRenderer.setStopped` and the renderer stack was in native HWUI. The app launched successfully after the isolated AVD was rebooted and build activity had finished. This is one observed startup failure and one successful repeat under quieter conditions. The trace alone does not establish a definitive cause.

The repeat used the installed production debug APK outside instrumentation. Countries showed actual directory rows, and Albania opened a real country page by 2,250 ms after the tap. The country directory was visible by 2,312 ms after its tap. These bounds include host accessibility polling. The selected page survived actual display rotation and the Back button restored Countries. The playback service was absent. The application UID accounted for 485,918 bytes received and 12,970 sent in the measured Popular startup window, 7,939 received and 376 sent in the directory window, and 313,161 received and 10,323 sent in the country-page window. UID totals can include the catalog, visible artwork and transport overhead from operations active during the window. [Traffic record](traffic.tsv)

## Early device attempts

The initial controlled instrumentation run passed three cases and timed out seeking the All Tags tile with an accessibility scroll action. The first public probe displayed the actual Countries and Albania pages and stopped while seeking Poland in the directory. Test-only scrolling now uses bounded swipe gestures in the list area. The emulator became unavailable to ADB before a follow-up could execute, so the same isolated AVD was resumed. The next controlled attempt reached All Tags but matched the editable filter text instead of the identically labeled tag row. The tag helper now excludes editors. A public attempt during this diagnosis received a mirror HTTP error before a completed browse operation was recorded. No production transport policy changed for these retries.

The first full Android attempt passed 91 cases, skipped five opt-in cases and failed the existing `countrySelectionAndLocalSearchDisplayMatchingFixtureRows` case. The new hierarchy kept the selected country open over the local search results in fixture mode. Local search now has the same display precedence as production Search and returns to the same route when cleared. The existing assertion and test selection were preserved. Both historical unstable Stage 1F.2A cases passed in this attempt. [Full regression attempts](regression-attempts.tsv)

The second full Android attempt with the same reboot, viewport and animation configuration passed all 92 regular cases, including all 88 Stage 1F.3 baseline cases. The regular run skipped five opt-in cases. The two historically unstable cases and the corrected local fixture search passed. The public probe ran separately. [Android case inventory](android-tests.tsv)

## Controlled performance and visual comparison

The four controlled Android cases passed and produced all 12 screenshots. They verified directory loading and Retry, exact country and subgenre selection, All Tags, Unicode tag results, empty and failed tag pages, rapid filter replacement, both Back controls, nested search restoration, Activity recreation and shared artwork.

| Fixture observation | Time |
| --- | ---: |
| Countries directory, including the deliberate release gate | 718 ms |
| Country station page | 115 ms |
| Genre station page | 504 ms |
| Subgenre station page | 109 ms |
| All Tags, including scrolling the genre grid | 3,823 ms |
| Exact tag page, including a deliberate failure and Retry | 301 ms |

These are UI observation times on one AVD, with selected fixture delays and screenshot work included. The country journey made one artwork fetch across Popular and the country rows and recorded three memory hits with one active artwork job at peak. A rapid transition cancelled one subgenre call before publication. JVM coverage separately delivered one obsolete country completion and verified the newer page stayed visible. The JVM retention case filled all 12 page slots, confirmed cross-route reuse of the exact tag page and observed a new load after the least-recently-used page was evicted. The directory round trip retained one instance of each directory. The tag fixture sampled 28 threads, 160 file descriptors and 132,336 KiB PSS. The previous descriptor-count observation remains open.

Compared with the approved captures, the current screens keep the wordmark, field, category chips, flag rows, curated grid, genre chips and station-row geometry. Optional aggregate counts use the existing rows, and All Tags identifies the bounded directory. The fixtures show initials and a shared original bitmap in the same slot. The original design references are preserved.

## Public observations

The initial monitored Android probe recorded TLS 1.3 and HTTP 200 on `de1.api.radio-browser.info` for one Countries request and one Albania page. The directory returned 232 usable countries from 7,531 response bytes in 151 ms of repository time. Albania returned 50 mapped stations from 56,408 body bytes in 339 ms. The two screens were observed by 343 ms and 538 ms from their respective actions. A later attempted directory request returned HTTP 503 from the same mirror. [Observed operations and status codes](public-browse.tsv)

The fifth public attempt passed end to end on the same isolated Android AVD. Each of its nine catalog operations made one attempt against `de1.api.radio-browser.info` and returned HTTP 200 over TLS 1.3. It displayed 232 countries, Albania and Poland, Jazz and Rock, Smooth Jazz, 500 directory tags, an exact tag selected from the real directory (`ambient`), and the results of a global `jazz` query opened from that tag page. The tested stations' available country codes and exact tag metadata matched the chosen criteria. Clearing global Search restored the tag detail with zero additional tag-page requests. The probe observed 23 artwork requests, 10 decoded logos, seven memory hits, ten cancellations and a peak of four simultaneous artwork jobs. No playback action was triggered. Action-to-visible times include navigation, scrolling, filtering and UI observation where applicable. These are service observations from one run. [Public operation timings and sizes](public-browse.tsv)

The seven public probe captures and two standalone production captures were inspected locally. They show native layouts with actual rows and illustrate content variability, initials, logo reuse and the retained Albania detail in landscape. The captures stay outside version control under the existing station-artwork policy. [Screenshot inventory](README.md#native-screenshots)
