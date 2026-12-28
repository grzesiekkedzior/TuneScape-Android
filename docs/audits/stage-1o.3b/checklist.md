# Functional regression checklist

Scope follows the [roadmap and ownership contracts](../../ARCHITECTURE.md), the installed debug manifest and the cases in [Android](android.csv) and [JVM](unit.csv). Match the class or method fragment below to those inventories. Each PASS refers only to the specified stimulus and assertion. Instrumentation uses controlled content, test repositories, local servers and renderer counters where applicable. System projection, production providers and audible quality require separate evidence.

| Area and contract | Status | Evidence or boundary |
| --- | --- | --- |
| Discover Popular, initial load, tab return, cancellation and retention | PASS | DiscoverPopularAndroidTest |
| Countries, index, Genres, subgenres, exact tags and nested Back | PASS | DiscoverBrowseAndroidTest, CountryIndexAndroidTest and navigation unit cases |
| Name search, keyboard submission, replacement, clear and background cancellation | PASS | DiscoverSearchAndroidTest and search ViewModel tests |
| External MEDIA_PLAY_FROM_SEARCH, cold and warm draft, validation and explicit submission | PASS | publicSearchIntentOnlyPrefillsValidatedStationNames, publicDraftWaitsThroughRecreationAndWarmReplacement |
| Pagination for popular, search, country and tag, scroll restore and next-page failure | PASS | CatalogPaginationAndroidTest |
| Empty versus error, same-query retry, malformed and duplicate fields | PASS | separatesEmptyFromFailure, countriesExposeAnError, RadioBrowserParserCorpusTest |
| Station logo reuse, missing or rejected artwork and fallback presentation | PASS | ArtworkAndroidTest, DiscoverArtworkAndroidTest, player and artwork presentation cases |
| Disable, clear cache, maintenance cancellation and re-enable | PASS | ArtworkMaintenanceAndroidTest, ArtworkSettingsAndroidTest |
| Start, pause, resume, stop, switch and reject late events | PASS | SecurePlaybackAndroidTest, PlaybackOperationsTest and PlaybackSessionAndroidTest |
| MP3, AAC/ADTS, HE-AAC, Vorbis, Opus, FLAC, Ogg FLAC and bounded ICY updates | PASS | SecurePlaybackAndroidTest, ProgressiveFormatsAndroidTest |
| Traditional playlists, HLS live refresh, TS, fragmented MP4, segment cancellation and failure | PASS | GuardedPlaylistAndroidTest |
| Timeouts, DNS cancellation, reset, transient recovery, exhausted retries and terminal failure | PASS | SecurePlaybackAndroidTest, GuardedPlaylistAndroidTest, PlaybackOperationsTest |
| ICY title changes, stale text rejection, catalog labels, source fallback and artwork sharing | PASS | nowPlayingShowsControlledLiveMetadata, realMedia3SwitchAToBToA and artworkMaintenanceKeepsLiveAudio |
| Transient suppression, permanent focus loss, changing interruption reason | PASS | PlaybackOperationsTest with simulated events |
| Phone call, route unplug, navigation ducking and physical audio output | NOT TESTED | No competing telephony, Bluetooth or vehicle source |
| Background, screen off, task removal, notification retention and platform controls | PASS | PlaybackSessionAndroidTest including pauseNotificationExpires and removingTaskAndTurningOffScreen |
| System shade, OEM lock-screen rendering and hardware buttons | NOT TESTED | Session and notification assertions cover the app side |
| Catalog, Mini Player, Now Playing and platform transport share one selection | PASS | explicitPlaySharesServiceState, adaptiveRotationKeepsProgressiveAndHlsAudio and controller churn |
| Favorites add/remove, persistence, offline source lookup, duplicate ID, capacity, corrupt records | PASS | FavoritesStorageAndroidTest, FavoritesPlaybackAndroidTest |
| Recently Played recording, replacement, cap, reopening, cancellation and confirmed clear | PASS | RecentlyPlayedAndroidTest, rendered browser HLS and history unit cases |
| Favorites file import/export | SKIPPED | Deferred Stage 1L has no accepted transfer flow |
| Sleep Timer start, replacement, cancel, expiry, explicit Stop and late callbacks | PASS | idleSettingsStartsReplacesAndCancels, browserPlaybackSharesPhoneDeadline and deadline unit cases |
| Shared countdown in player and settings, Activity recreation and closure | PASS | settingsAndPlayerShareTimerControls, sleepDeadlineStopsSharedSessionAfterRecreationAndActivityClose |
| Tablet timer indicator during active animation, API 37 | FAIL | Three opt-in accessibility lookups at ThemeAndroidTest.kt:980. See [F1](../../stages/STAGE-1O.3B.md) and [visible countdown](timer-visible.png) |
| Overnight expiry, deep sleep, timer loss after OS eviction | NOT TESTED | Service lifetime only, see [1J](../../stages/STAGE-1J.md) |
| Themes, follow system, station interaction, appearance persistence and write failure | PASS | ThemeAndroidTest and SettingsStorageAndroidTest |
| About, nested Back, bundled documents and ongoing audio | PASS | aboutKeepsPlaybackAndReadsOfflineDocuments |
| Manual update, unavailable source, save errors, retry and recreation | PASS | updateChecksKeepPlaybackAndSurviveRecreation, updateSaveErrorsExplainRestartAndAllowRetry and update client cases |
| Automatic check default silence, enable, disable, interval, restart, clock change and cancellation | PASS | SettingsStorageAndroidTest and automatic update coordinator unit cases |
| Public release endpoint after publication | NOT TESTED | Publication on hold, [1N](../../stages/STAGE-1N.md) |
| Android Auto root, Popular, Countries, Genres, Favorites, search, media ID, voice parameters and rejection | PASS | CarLibraryAndroidTest and library policy tests with controlled callers |
| Cold connection, reconnect, external UID rejection, shared phone transport, deadline and metadata | PASS | CarLibraryAndroidTest, same-app and external test identities |
| DHU, projected launch and production host authentication | BLOCKED | Stub host, [host procedure](../stage-1i2f/compatibility.md) |
| Real vehicle, steering controls, wired and wireless reconnect | NOT TESTED | No vehicle |
| Cold browser, warm search replacement, Activity recreation, rotation and return from background | PASS | coldBrowserCanBrowse, publicDraftWaits, activityRecreationDuringBuffering and adaptive cases |
| Retire owners, cancel obsolete streams and requests, avoid duplicate automatic checks | PASS | fiftyConnectionsAndFiftyCancellations, adaptive recreation, Discover cancellation and update reservation tests |
| Cold offline launch, retry affordance, task resize, Home and warm return | PASS | [Window evidence](windows.txt), [outage](cold.png) and [warm state](warm.png) |
| Real public stations, cellular handoff, OEM process reclamation and active playback after OS kill | NOT TESTED | Controlled failures and process fixtures have narrower scope |
