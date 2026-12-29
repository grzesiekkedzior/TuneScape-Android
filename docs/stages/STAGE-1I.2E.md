# Stage 1I.2E — Adaptive Dual-Pane Layout

## Scope and baseline

The owner-approved arrangement keeps the catalog and full Now Playing content visible in usable wide windows. The accepted compact portrait arrangement remains authoritative. The starting revision is `678a6a9` on `feature/architecture-foundation`, with 297 passing JVM cases, 189 passing regular Android cases, 20 opt-in Android cases and 13 effective palettes (12 theme choices). See the [previous audit](../audits/stage-1i2d5/README.md).

Previously, the shell capped its central content at 560 dp in all orientations, so landscape left horizontal space unused and required opening a separate full player.

## Layout policy

`AdaptiveLayoutPolicy` receives the actual measured constraints in density-independent pixels. `TuneScapeAppShell` applies Compose safe-drawing top and horizontal insets, IME padding, then deducts the unconsumed bottom safe inset and the themed vertical divider width. This accommodates system bars, cutouts and the changing usable app viewport. Width and height are considered independently of orientation or device identity.

| Decision | Threshold |
|---|---|
| Dual-pane width | At least 720 dp after divider, comprising at least 400 dp catalog and 320 dp player |
| Dual-pane usable height | 340 dp + 48 dp × max(font scale − 1, 0) |
| Pane sizing | 60% catalog, clamped to 400 dp and total width − 320 dp; remaining width belongs to player |
| Short compact wide window | At least 500 dp width and unobscured usable height below the dual-pane height threshold |
| Short IME viewport | Keyboard visible and usable height below 300 dp + the font allowance |
| Compact wide header | Retained without a selected station at heights of at least 290 dp + the font allowance; with a selected station the short viewport gives that space to the catalog or player |
| Genre grid in the wide catalog | Two columns below 600 dp, three from 600 dp, four from 820 dp of text-adjusted inner width (divide by font scale when greater than one) |

The short compact wide presentation puts search and categories on one line and uses horizontal primary navigation. Very short windows allocate header space to usable content. The keyboard can temporarily prioritize the catalog and suppress chrome and Mini Player in a short viewport. Search field composition remains stable while the keyboard opens. Compact portrait at the baseline normal viewport retains its components, measurements, and default order.

This policy intentionally uses the application's own minimum content dimensions. Android's current [adaptive-app guidance](https://developer.android.com/develop/adaptive-apps/guides/get-started-with-adaptive-apps) and [window size classes](https://developer.android.com/develop/adaptive-apps/guides/use-window-size-classes) describe adapting to the available window instead of orientation and accounting for short landscape height. The implementation uses the existing Compose APIs. [Foldable guidance](https://developer.android.com/codelabs/android-window-manager-dual-screen-foldables) identifies separate display features for occluding and separating hinges. Safe-drawing insets apply here, including display cutouts. A separating hinge that Android does not expose as a safe inset has no dedicated geometry policy in this stage. The existing WindowManager artifact is runtime-transitive through Compose and unavailable on the app's compile classpath. Explicit hinge tracking would require an approved dependency declaration and physical/emulated foldable verification.

## Navigation, lifecycle and shared resources

The shell presents the existing Discover, Favorites and Settings screens in the left pane. Their saveable state is retained per primary destination. Existing navigation, discovery/search/pagination, favorites, playback, settings and artwork owners are retained. The app has no new preference for its current arrangement. A single header and primary navigation control are shared, with horizontal navigation in wide windows.

`AppViewModel.catalogDestination` supplies the underlying route when an explicit compact Now Playing page is present. A passive resize or rotation keeps that intent, restores the catalog on the left and displays the same selected station on the right. Returning to compact restores the explicitly opened full-player page. If the origin was the catalog, the compact catalog and Mini Player return. Explicit navigation from the catalog (category, search, nested route, filter, primary tab or Back) uses the underlying route and dismisses a former compact full-player intent. In dual-pane mode Back operates on the visible catalog. Back at its root remains system Back. Stop reveals the empty pane at the current catalog destination and clears an obsolete full-player intent. MainActivity's catalog submissions, retries and pagination check the underlying route, including while an explicit compact player intent remains during a resize.

`NowPlaying` is reused for compact full-screen and persistent pane presentations, sharing station details, artwork, theme styling and actual transport commands. The persistent pane omits the close affordance. It uses height-dependent square artwork and side-by-side details in short viewports, and a vertically scrollable details viewport in tall ones. The artwork also respects the height of the short details viewport, the large primary playback target is capped at 64 dp where the persistent pane is shorter than 420 dp, and transport remains at least 48 dp. Waveform and transport are anchored outside details scrolling. Its empty state displays only the player heading and localized selection prompt. Playback selection does not alter pane width. There is one full waveform in dual-pane mode, one of the compact full or Mini Player waveforms in compact mode, and no active waveform when there is no selection. All waveform lifecycle and reduced-motion behavior comes from the existing draw-phase infrastructure.

No new runtime owner, playback engine, session, network client, permission, dependency, font, artwork asset or stream command was introduced. Secure progressive/HLS transport and the existing authorized current-favorite command are reused. Presentation continues to consume safe `PlaybackStation`/`PlaybackPresentation` values rather than raw stream addresses.

## Verification

The [audit dossier](../audits/stage-1i2e/README.md) contains the actual test outcomes, native screenshots, viewport matrix, package inspection, resource measurements, limitations and physical-device acceptance checklist. The final clean offline and online production builds are byte-identical. All 303 JVM cases pass with the 297 accepted identities retained. The final full Android invocation using the corrected test APK completed successfully in 14m 4s without external intervention, with 192 passes and 21 expected opt-in skips. All 189 accepted regular case identities are retained. The invocation began with animator duration scale zero following probe teardown. Tests explicitly exercise active animation and reduced motion. The interrupted run, earlier complete invocation with runner interventions and corrected focused recreation test are recorded separately. The 24 native viewport/palette cases passed, four compact portrait comparison pairs are pixel-identical within the application crop, and the verified performance series covers 256 gestures and 11,530 frame samples. Owner visual acceptance and the physical-device checks remain pending.

## Changed files

- `AdaptiveLayoutPolicy.kt`, `TuneScapeAppShell.kt`, `UiState.kt`: measured layout policy, shared shell, catalog-relative navigation.
- `PlayerScreens.kt`, `DiscoveryComponents.kt`: shared full player and persistent empty state/heading, transport and details layout.
- `DiscoverScreen.kt`, `BrowseScreen.kt`, `MainActivity.kt`: catalog interactions, short viewport controls, guarded callbacks.
- `ui_strings.xml`: localized empty player prompt.
- `AdaptiveLayoutPolicyTest.kt`: layout boundaries, enlarged font, navigation transitions.
- `ThemeAndroidTest.kt`, `CatalogPlaybackAndroidTest.kt`, `CatalogPaginationAndroidTest.kt`, `StationScrollProbe.kt`: targeted regression and native/performance evidence using existing controlled fixtures.
- `docs/ARCHITECTURE.md`: approved roadmap order.
- This stage report and `docs/audits/stage-1i2e/` evidence.

## Safe rollback and future work

A rollback after owner acceptance should revert only the Stage 1I.2E changes against the accepted baseline revision above. The existing persisted favorites, settings, theme IDs and playback/service contracts are unchanged, so there is no data migration or reset requirement. Preserve historical stage documentation and design references. The next approved stage is 1I.2F Android Auto Integration, after Stage 1I.2E visual acceptance.
