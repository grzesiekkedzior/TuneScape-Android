# Stage 1F.2 audit evidence

## Native Android captures

All captures use the real production Discover UI on the isolated API 37 emulator at 1,095 × 2,190 pixels. Android owns the system bars. Fixture captures run the actual Activity with the existing repository, decoder and mapper wired to controlled input. The public capture runs the installed debug APK without instrumentation or catalog substitution.

| Capture | Source and state |
| --- | --- |
| [Loading](screenshots/01-loading-fixture.png) | Controlled HTTPS operation with gated delivery |
| [Populated](screenshots/02-mapped-fixture.png) | Controlled mapped rows |
| [Empty](screenshots/03-empty-fixture.png) | Successful controlled empty response |
| [Network error](screenshots/04-network-error-fixture.png) | Simulated unavailable DNS discovery |
| [Retry recovery](screenshots/05-retry-recovery-fixture.png) | Controlled HTTPS after explicit Retry |
| [Long title and incomplete fields](screenshots/06-long-incomplete-fixture.png) | The same populated controlled page includes a long Unicode title and absent metadata |
| [Public Radio Browser](screenshots/07-live-public.png) | Uninstrumented production catalog and real station rows |

Compare the populated list with the [approved prototype](../../design/references/01-Discover-Popular.png) and the [implemented Stage 1F.1 layout](../stage-1f1/screenshots/01-popular-fixture.png). The populated list retains the row spacing, artwork proportions, typography, action positions, branding, categories and bottom navigation. Local placeholders show initials from real station names. Disabled actions use the existing lower-opacity disabled tokens. The production capture has no station selection, so it displays no Mini Player. The new state messages and Retry are within the existing content area.

## Reproduction

The controlled cases are part of `connectedDebugAndroidTest`. Run the same tests with instrumentation argument `discoverEvidence=true` to capture files under the app-private `files/stage-1f2` directory. A debug install can extract the PNGs using `adb exec-out run-as`.

The public observation is separate. Launch the installed app normally for end-to-end rendering and UID accounting. The opt-in `DiscoverLiveProbe` uses `liveCatalog=true` to observe a single additional request through the real repository and existing TLS policy. Its event listener records only validated mirror hostnames, status, TLS version and byte counts.

```powershell
adb shell am instrument -w -e discoverEvidence true -e class io.github.grzesiekkedzior.tunescape.ui.DiscoverPopularAndroidTest io.github.grzesiekkedzior.tunescape.test/io.github.grzesiekkedzior.tunescape.PlaybackTestRunner
adb shell am instrument -w -e liveCatalog true -e class io.github.grzesiekkedzior.tunescape.ui.DiscoverLiveProbe io.github.grzesiekkedzior.tunescape.test/io.github.grzesiekkedzior.tunescape.PlaybackTestRunner
```
