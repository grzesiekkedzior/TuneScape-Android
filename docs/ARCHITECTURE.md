\# TuneScape-Android — Architecture



\*\*Status:\*\* Approved initial architecture  

\*\*Date:\*\* 2026-12-03



\## 1. Architectural Goals



\- Native Android application.

\- Clear separation of responsibilities.

\- Predictable application and playback state.

\- Lifecycle-aware components.

\- Independent background audio playback.

\- Maintainability and testability.

\- Free and open-source dependencies.

\- No mandatory Google Play Services.



\## 2. Architectural Patterns



\- MVVM (Model-View-ViewModel)

\- Unidirectional Data Flow (UDF)

\- Repository Pattern

\- Single Source of Truth

\- Manual Dependency Injection

\- Layered Architecture



The project uses a single Gradle application module with logical package boundaries.



Additional Gradle modules and architectural abstractions must be introduced only when justified.



\## 3. Package Structure



```text

io.github.grzesiekkedzior.tunescape/

├── app/

├── model/

├── data/

│   ├── remote/

│   ├── local/

│   ├── repository/

│   ├── settings/

│   └── mapper/

├── playback/

├── ui/

│   ├── discover/

│   ├── favorites/

│   ├── nowplaying/

│   ├── settings/

│   ├── components/

│   ├── navigation/

│   └── theme/

└── MainActivity.kt

```



Packages and classes must be introduced incrementally as required by implemented functionality.



\## 4. Component Responsibilities



\### Application



Application initialization and manual dependency injection.



\### Model



Shared data models independent of Android framework, Compose, networking, persistence, and Media3.



\### Data



Remote and local data sources, repositories, serialization, persistence, and model mapping.



\### Playback



Independent audio playback subsystem, media session management, playback commands, metadata, error handling, and playback state.



\### UI



Compose screens, reusable UI components, navigation, ViewModels, and immutable UI state.



The UI must not directly access network clients, databases, or ExoPlayer.



\## 5. State Management



\- Use immutable UI state.

\- Expose observable state through StateFlow.

\- Collect state in a lifecycle-aware manner.

\- Process user actions through ViewModels.

\- Maintain a single authoritative source for each state.

\- Avoid duplicated and contradictory state variables.



Data flow:



```text

User action

&#x20;   ↓

ViewModel

&#x20;   ↓

Repository / PlaybackController

&#x20;   ↓

Observable state

&#x20;   ↓

Compose UI

```



\## 6. Playback Architecture



Proposed implementation:



```text

Compose UI

&#x20;   ↓

Playback ViewModel

&#x20;   ↓

PlaybackController

&#x20;   ↓

MediaController

&#x20;   ↓

PlaybackSessionService (MediaLibraryService)

&#x20;   ├── MediaLibrarySession

&#x20;   └── ExoPlayer

```



The playback service owns the player instance and manages its lifecycle.



Playback must remain independent of Activity and composable lifecycles.



System media controls communicate with the MediaSession.



\### Playback States



\- Idle

\- Connecting

\- Buffering

\- Playing

\- Paused

\- Stopping

\- Error



Application playback state must be derived from authoritative player events and command processing.



\### Required Scenarios



\- Start and stop playback.

\- Pause and resume.

\- Rapid station switching.

\- Stop during connection or buffering.

\- Network connection loss.

\- Playback errors.

\- Activity recreation.

\- Background playback.

\- Audio focus changes.

\- Headphone disconnection.

\- Resource cleanup.



\## 7. Data Architecture



Radio Browser is the planned primary station discovery provider.



Remote DTOs must be separated from application models.



Repositories provide a stable interface between data sources and consumers.



Network failures and invalid external data must be handled explicitly.



\## 8. Proposed Technology Stack



| Component | Technology |

|---|---|

| Language | Kotlin |

| UI | Jetpack Compose |

| Design | Material 3 |

| State | StateFlow |

| Concurrency | Kotlin Coroutines |

| Audio | AndroidX Media3 / ExoPlayer |

| Networking | OkHttp |

| Radio Browser JSON decoding | Gson streaming reader |

| Database | Room |

| Preferences | DataStore |

| Dependency Injection | Manual DI |



Proposed dependencies require individual license verification and approval before introduction.



\## 9. MVP Scope



\- Radio Browser integration.

\- Station search.

\- Popular stations.

\- Country-based browsing.

\- Internet radio playback.

\- Track metadata.

\- Background playback.

\- System media controls.

\- Mini Player.

\- Now Playing screen.

\- Favorites.

\- Light and dark themes.



\## 10. Implementation Roadmap



| Stage | Description |

|---|---|

| 1A | Architecture foundation and data models |

| 1B | Radio Browser repository and API |

| 1C | Network integration tests |

| 1D | Playback service and Media3 |

| 1E | Playback lifecycle tests |

| 1F | Discover and station search |

| 1G | Mini Player and Now Playing |

| 1H | Favorites and local persistence |

| 1I | Settings and themes |

| 1I.2D.5 | Theme validation and rendering optimization |

| 1I.2E | Adaptive Dual-Pane Layout |

| 1I.2F | Android Auto |

| 1J | Sleep Timer |

| 1K | Recently Played |

| 1L | Favorites Import/Export (deferred) |

| 1M | About and licenses |

| 1N | Update Notification & Release Management |

| 1O | Final Validation & Release Preparation (including public Android GitHub Releases verification) |
| [1O.2C.5B](stages/STAGE-1O.2C.5B.md) | Final Build Security Review |
| 1O.3A | Performance & Stability Audit |
| 1O.3B | Compatibility & Final Regression |
| 1O.3C | Release Compliance & Documentation |
| 1P.1 | Release Configuration & Signing. [Mandatory Bouncy Castle provider and signing validation](stages/STAGE-1O.2C.5B.md#mandatory-stage-1p1-check) |
| 1P.2 | Release Candidate |
| 1P.3 | Publication 1.0.0 |

Station tiles, widgets, recording, equalizer, alarm and additional themes are future-release candidates.

Future release preparation includes a signed Release APK for the existing TuneScape SourceForge project, GitHub Releases and the official website, Google Play distribution, and consideration of F-Droid. Distribution and release-management work belongs to its approved later stages.



\## 11. Constraints



\- GPL-3.0-only project license.

\- Minimum Android API 24.

\- No advertising or tracking.

\- No proprietary runtime dependencies.

\- No mandatory Google Play Services.

\- Compatibility with Google Play and F-Droid distribution is a project goal.

\- Follow all requirements defined in `AGENTS.md`.



\## 12. Architecture Evolution



Architecture decisions must be reviewed as the project evolves.



Significant architectural changes require project owner approval and corresponding documentation updates.



This document includes the approved initial architecture and subsequent implementation decisions.

## Native UI foundation

The Activity owns an `AppViewModel` and collects its immutable navigation StateFlow through the lifecycle-aware Compose collector. The state models the primary tab, discovery category, search fields and a nested destination stack. Compose sends navigation intents back to the ViewModel and draws a native edge-to-edge shell. The shell takes passive station and player UI data and emits callbacks. Debug previews and instrumentation tests can supply illustrative content through the same shell. The production shell provides an empty favorites list and no player selection.

The visual roles and dimensions follow the [approved design specification](design/UI-DESIGN-SPECIFICATION.md). Screen composables share local station art, outline controls, search fields, list components and playback controls. Future catalog and playback entry points consume their respective domain owners through UI state adapters. The navigation owner does not instantiate a repository or playback controller. [Stage 1F.1](stages/STAGE-1F.1.md)

## Accepted decisions from Stage 1B.2A.5

The radio discovery transport uses OkHttp 5.5.1 and Kotlin Coroutines Android 1.9.0. The approved declarations use the version catalog. AndroidX Startup 1.2.0 is a direct dependency so the manifest provider is visible on the compile classpath. OkHttp keeps its platform initializer. The catalog always builds HTTPS requests to validated Radio Browser mirrors and disables redirects. Stage 1B.3B superseded the original Kotlin Serialization JSON selection for catalog decoding.

The app disables automatic EmojiCompat font retrieval by removing its individual Startup metadata entry. It retains EmojiCompat and uses platform text rendering and system emoji fallback. The Startup provider, its existing authority and its remaining initializers stay in place. [Dependency and privacy validation](stages/STAGE-1B.2A.5.md)

## Radio Browser transport

The internal client discovers Radio Browser mirrors with platform DNS on demand. A shared client instance owns the in-memory mirror cache and the OkHttp connection pool. Each catalog GET has one operation deadline and can try up to three distinct mirrors. Requests use validated mirror hostnames, HTTPS and the platform trust and hostname checks.

The client returns bounded response bytes to the remote data source. Network activity begins on demand when a catalog request reaches the client. [Implementation and validation](stages/STAGE-1B.2B.md)

## Radio Browser decoding

`RadioBrowserRemoteDataSource` validates arguments, builds the catalog query and calls the shared transport. It passes the resulting bytes to `RadioBrowserJsonDecoder`. The 15-second deadline covers DNS and HTTP. Decoding runs on `Dispatchers.Default` after the transport operation. Network errors and coroutine cancellation propagate. A decoding failure does not retry the request. The source and decoder have no startup wiring.

The decoder checks the endpoint's byte cap and streams through a UTF-8 reader configured to report encoding errors. Gson 2.15.0 reads in `Strictness.STRICT` with at most 32 open containers, including the root. The root must be an array, followed by the end of the document. Use typed reading for every token. **Never use `JsonReader.skipValue()` on untrusted input.** It bypasses strict quoted-content checks. Consume all names through `nextName()` and all discarded strings through `nextString()`, including in unknown fields and rejected records. Keep reflection-based binding and JSON trees outside this path.

The resulting internal DTOs carry nullable raw catalog fields. Integer fields accept JSON integer tokens within the signed `Int` range. A repeated known property rejects its record after validation. The batch tracks structural and duplicate-property rejections separately. A syntactically valid empty array succeeds, and an entirely rejected nonempty array raises a decoding failure. Kotlin Serialization Core 1.7.3 stays in the graph for AndroidX SavedState. [Decoder decisions and validation](stages/STAGE-1B.3B.md)

## Radio Browser mapping

The internal station and country mappers convert decoded batches to the existing domain models on `Dispatchers.Default`. Stations require a canonical non-nil UUID, a nonblank validated name and a syntactically valid HTTP(S) stream address. The mapper prefers the resolved address and keeps accepted URL text as supplied, including signed query parameters. This check is offline. Playback validates connectivity and routing at its own network boundary. A future artwork client will need its own destination, redirect and cleartext policy.

Country identity comes from ISO alpha-2 codes and both mappers use platform English display names. Optional station metadata is normalized independently. Tags are ordered, locale-independent lowercase labels with exact deduplication. They support local filtering of already loaded stations. Full-catalog genre discovery must use Radio Browser server-side tag queries and pagination.

Within each batch the first valid UUID or country code wins. Mapping preserves source order and decoder counts, adds semantic and duplicate-record counts, and raises a mapping failure when a nonempty batch has no usable record. [Mapping policy and validation](stages/STAGE-1B.4.md)

## Radio Browser station repository

`RadioBrowserStationRepository` implements the four existing `StationRepository` operations. The application composition root lazily supplies the installed build version and retains one repository with a reusable remote data source, API client and decoder. Catalog calls reuse the transport's discovery cache and connection pool. Construction is local.

The Activity injects the shared repository into an Activity-scoped `DiscoverViewModel`. When the STARTED Activity observes Discover/Popular with a blank query and no detail destination, the ViewModel requests the first page with limit 50 and offset 0. It publishes immutable NotRequested, Loading, Content, Empty or Error state, and exposes a single retry event. Route departure cancels an unfinished page. Configuration changes and ordinary backgrounding keep any bounded in-flight operation and its result in the surviving ViewModel. The ViewModel cancels its scope when cleared. Only this catalog read is wired into the production UI. [Stage 1F.2](stages/STAGE-1F.2.md)

The source validates pagination and handles blank search. Each call maps the source's decoded batch and returns its immutable domain list. Failures and cancellation propagate, and independent callers can overlap. The existing transport deadline covers DNS and HTTP, with decoding and mapping following on their CPU dispatcher.

The repository forwards the requested page window and preserves source ranking. The public list omits the raw page and rejection counts that remain available inside the decoding and mapping boundary. A short mapped result alone does not establish catalog exhaustion. A page metadata extension would require a separate contract decision. Station tags remain on the returned records for local filtering or future server-side catalog discovery. [Repository implementation and validation](stages/STAGE-1B.5.md)

## Catalog network integration tests

JVM and Android tests use MockWebServer3 and OkHttp TLS at the approved transport version. Ephemeral servers bind to loopback. A test DNS map and socket factory route the validated logical mirrors to local ports while preserving the original HTTPS hostname, SNI and standard hostname verification. A per-test trust manager accepts the generated CA. The libraries and routing exist only in test source sets. The deterministic suite uses the production request, decoding, mapping and repository path without public network access. The manual Android live probe is separate from tests and startup observation. [Integration and verification limits](stages/STAGE-1C.md)

## Foreground playback

`PlaybackController` exposes commands and one immutable `StateFlow<PlaybackState>`. The foreground `ExoPlayerPlaybackEngine` owns one Media3 1.11.1 ExoPlayer. It is constructed explicitly and serializes commands and events on its application looper. `PlaybackOperations` associates source loads, timeouts, retries and late events with an attempt generation. Stage 1D.3 can move this owner into the proposed service. The current greeting does not create an engine.

The Stage 1D.2 owner decision permits arbitrary valid public HTTP and HTTPS station endpoints on TCP ports 1–65535. Android's network security configuration permits base cleartext, keeps system trust anchors and rejects cleartext for `radio-browser.info` and its subdomains. The catalog independently enforces HTTPS, mirror validation and disabled redirects. Streaming uses a separate OkHttp pool and request lifetime. It validates original URLs, checks every DNS answer and rechecks the resolved address at the socket. The redirect layer allows up to three validated hops and rejects HTTPS-to-HTTP transitions. HTTP can expose listening activity and allow on-path changes to audio and metadata.

Progressive MP3 and ADTS AAC use explicit extractors and platform codecs. ICY uses the Media3 decoder with renderer-period attribution and bounded text sanitization. The engine's user Pause disconnects and Resume opens a fresh live operation. Stop and release invalidate ownership before canceling calls and timers. Reconnect waits 1, 2 and 4 seconds for transient failures within one retry budget. Audio focus and becoming-noisy handling use standard Media3 behavior. A short foreground buffer and `WAKE_MODE_NONE` are used. [Stage 1D.2 implementation and evidence](stages/STAGE-1D.2.md)

Stage 1I.4A.2 extends that same progressive source with Media3's bounded Ogg and native FLAC extractor paths. A leading ADTS sync word, including after a bounded ID3 prefix, gives ADTS the first attempt to sniff the audio. The fallback MP3 and ADTS extractors still inspect the payload. Catalog and transport labels stay informational. A bounded playlist prefix can identify HLS and report an unsupported protocol without fetching any child URL. Decoder discovery remains platform-specific. Typed transport and parser faults, terminal status codes and the final retry cause reach the existing player surfaces as localized resources. Diagnostic failure data carries only enums and bounded numbers through the existing verified controller. The owner continues to enforce DNS, socket, TLS, redirect, cancellation and attempt-generation checks. [Stage 1I.4A.2 implementation and evidence](stages/STAGE-1I.4A.2.md)

Stage 1I.4A.3 classifies stream content on a bounded worker for the current attempt. Progressive Media3 extractors receive the inspected bytes and the remainder of the same response. Traditional M3U and PLS resolve an ordered selection against each playlist's final validated URL. An explicit HLS media source uses the existing transport owner and only admits parsed media playlist URLs and declared segment or initialization ranges. The boundary validates response framing and budgets before extraction. It prevents requests for encryption keys, DRM and unsupported rendition types. Pause, Stop, release and station changes cancel the same attempt that owns source resolution and all HLS calls. [Stage 1I.4A.3 implementation and evidence](stages/STAGE-1I.4A.3.md)

The stream resolver validates every address in an answer of up to 64 addresses before admitting the first 16 distinct candidates in platform order. A prohibited address anywhere in the answer is terminal. This accommodates larger public DNS answers while keeping the route budget, worker capacity and per-socket validation intact.

Lifecycle Runtime 2.10.0 restores `UnsafeLifecycleWhenUsage` and `RepeatOnLifecycleWrongUsage` under Lint 32.5.3. The selected Lifecycle graph uses the approved SavedState 1.4.0 family. The root buildscript and independent Lint worker each constrain Guava to the patched JRE variant. Application playback keeps the Android variant. Reverify the Lint worker configuration and both detectors when updating AGP. [Stage 1D.2B decisions and validation](stages/STAGE-1D.2B.md)

## Stage 1D.3 playback ownership

`PlaybackSessionService` owns one `MediaSession`, a controlled `SessionPlayer` and one `ExoPlayerPlaybackEngine` on the main looper. The adapter exposes display metadata and only Play/Pause and Stop. A verified same-app `SessionPlaybackController` may select a station using the private Media3 session command. The service publishes the engine snapshot through per-controller session extras. Playback resources survive an Activity controller disconnect while playback is active. The existing greeting starts no controller or service. [Stage 1D.3 design and verification](stages/STAGE-1D.3.md)

The controller retains the last service snapshot when a connection closes. Consumers use its `connection` flow to decide whether that snapshot is current. The pause-retention timeout is owned by a specific user-paused snapshot and is checked again on the engine's command queue. A continuous interruption uses one five-second suppression deadline even when its reason changes. [Stage 1E verification](stages/STAGE-1E.md)

## Stage 1I.2F Android Auto

The existing playback service now extends `MediaLibraryService` and owns a single `MediaLibrarySession`, the existing `SessionPlayer` adapter and the same ExoPlayer engine. Its exported browser endpoint supports Media3 and the platform media browser protocol. The private phone commands and extras remain restricted to the verified application controller. Android Auto and the mobile Google Assistant receive library capabilities only after package/UID and release signing-certificate verification. System media controls retain transport capabilities. Both the shared platform action mask and each incoming selection callback are constrained by the service's authorization policy. Service-start actions from the Media3 notification carry an in-process-generated capability in immutable pending intents.

The automotive library uses the application-scoped station and Favorites repositories with a bounded in-memory catalog reference set. The host receives opaque IDs, display-safe metadata and local artwork. Only the trusted reference resolution path can select a station through the existing playback owner. The root has Favorites, Popular, Countries and Genres, with limited directory windows and no automatic catalog playback. The car's Now Playing presentation reads the shared session state and uses the existing artwork store when active artwork is requested. [Stage 1I.2F implementation and threat model](stages/STAGE-1I.2F.md)

## Discover station artwork

The application composition root shares one `StationArtworkStore`. Its disk cache resolves Android's cache directory on first use by an artwork worker. Visible Popular rows observe their Activity's STARTED lifecycle and consume the repository's existing `RadioStation.faviconUrl` as optional presentation data. Content publication, catalog cancellation and playback ownership are independent of artwork. The memory cache and pending operations hold no Activity.

Artwork uses a dedicated direct HTTPS OkHttp client with audited stream URL, DNS and socket checks, manually validated redirects and its own byte and request budgets. Android inspects dimensions before sampled decoding. The store shares one request per validated URL and size variant, and owns byte-limited memory and application-private disk caches. Compose preserves station-row dimensions and renders the existing initials until artwork is available. Startup can contact the catalog and third-party hosts for logos visible in the viewport. [Stage 1F.2A](stages/STAGE-1F.2A.md)

## Discover station-name search

`AppViewModel` owns the station search input and its normalized revision. The Activity forwards route activation to `DiscoverViewModel`, which owns a separate query-keyed search StateFlow and cancels retired work. Typed input debounces for 400 ms. Public search intents create an inactive draft with a fresh query revision. Edits to the draft keep it pending until keyboard submission or clearing. The Activity checks the displayed revision on submission. [Stage 1O.2A](stages/STAGE-1O.2A.md) Keyboard Search can start pending work immediately, and Retry applies to the current error. The application-scoped repository serves the first station-name page through the same bounded catalog transport. Popular and search use the same visible-row artwork consumer and preserve completed state independently across Activity recreation. Search terms are sent to Radio Browser and are kept in memory by the app. [Stage 1F.3](stages/STAGE-1F.3.md)

## Discover browse catalog

`AppViewModel` owns the nested Discover route and keeps it under global station-name search. An Activity-scoped `DiscoverCatalogViewModel` observes route activation separately from the Popular and Search owner. Its route-generation state cancels retired requests and retains one country directory, one bounded tag directory and up to 12 first station pages by country code or exact tag. Curated names and chips map to a single remote tag criterion. Country and tag directories display optional aggregates. Station pages reuse the bounded Radio Browser client, mapper and visible-row artwork path. [Stage 1F.4](stages/STAGE-1F.4.md)

## Discover station pagination

All production station destinations use the same typed `StationQuery` and `StationPage` repository operation. The station decoder and mapper preserve raw-window accounting, including windows with no usable records. The next offset advances by raw records and a short raw window is terminal. Each Activity-scoped catalog owner uses `StationPager` to validate, merge and cancel continuation work. The UI prefetches within eight station rows while STARTED. The cursor identifies append progress and retry, and the pager stops automatic work after a run of sparse windows or at its memory boundary. Active windows contain up to 600 unique stations. The Browse LRU now retains at most 10 inactive criteria and 800 rows, alongside the bounded Popular and current Search state. [Stage 1F.5A](stages/STAGE-1F.5A.md)

## Production station playback presentation

`PlaybackViewModel` owns one on-demand application-context session connection across Activity recreation. It displays the service snapshot only with the appropriate connection validity. A process-local service presence signal allows passive reattachment to legitimate active or paused playback without starting a stream. The service and its existing engine retain ownership of audio and stream generations. All catalog lists and the basic Mini Player send intents to the same ViewModel. The verified application Stop also runs on the engine queue when a selection is pending and Media3's display item has yet to offer its ordinary Stop command. [Stage 1F.5B](stages/STAGE-1F.5B.md)

The Mini Player and Now Playing render the same presentation as the station rows. Now Playing covers the existing catalog destination while retaining its route, content and saved scroll state. Back reveals that destination without a playback command. An authorized Stop returns after the service clears the selection. A lost session connection retains station identity for display and hides live playback facts.

The existing Media3 metadata renderer associates ICY titles with the active media period. Sanitized events cross a one-item handoff to the engine looper, where the active generation and snapshot equality govern publication. Media3 audio input format and optional ICY headers supply separately labeled stream details. The private snapshot carries bounded catalog display fields and the eligible station artwork address. Both player sizes use the shared artwork store. [Stage 1G](stages/STAGE-1G.md)

## Local favorites

One application-scoped favorites repository owns a lazy platform SQLite helper in the app's no-backup directory. It enforces unique station identity and count and payload limits in the write transaction. Committed membership and deterministic addition order drive the shared hearts and Favorites list. Display rows carry no audio source address. The app retrieves the saved source only for an explicit Play action and uses the existing stream checks.

The authorized Now Playing save command verifies the selected ID and process-unique selection revision on the playback queue. The service passes the captured station directly to the repository. Corrupt or unsupported storage is surfaced without erasing files. [Stage 1H](stages/STAGE-1H.md) · [Approved persistence decision](audits/stage-1h/persistence-decision.md)

## Application appearance

One application-scoped `SettingsRepository` exposes the immutable `AppSettings` and save state through StateFlow. It restores the versioned theme preference and serializes confirmed platform SharedPreferences writes on an IO worker. A selection immediately previews while its save is pending. A failed final write restores the last confirmed appearance. This repository owns the state across Activity recreation.

The Activity waits for the initial preference result before installing Compose. It resolves one immutable `TuneScapeColors` from the selected identity and current Android night configuration. The Compose root supplies both the semantic `CompositionLocal` and an aligned Material 3 color scheme. System bar appearance follows the resolved palette. Settings has no dependency on navigation, Favorites, catalog queries, artwork identities or the MediaSession. [Stage 1I.2](stages/STAGE-1I.2.md) · [Persistence decision](audits/stage-1i2/persistence-decision.md) · [Desktop palette mapping](audits/stage-1i1/theme-mapping.md)

Stage 1I.2D.1 resolves a cached `ThemeSpecification` from the same persisted identity and Android night configuration. The specification separates semantic colors, immutable typography and component styling, and system bar appearance. Existing choices share one approved visual specification. Shared Compose components consume role-specific shapes, outlines, optional static decorations, icon presentation and artwork fallback. The two waveform canvases delegate drawing to the visual specification while retaining the accepted playback and lifecycle gate. The settings inventory and ownership paths remain unchanged. [Stage 1I.2D.1](stages/STAGE-1I.2D.1.md)

The owner revised the special-theme roadmap after Stage 1I.2D.1. Last Signal (Stage 1I.2D.4) is the
first special theme, with the stable identity `last_signal` appended to the settings inventory.
Its visual specification provides original cached industrial drawings, local stencil typography,
separate semantic navigation colors and a bounded optional expanded-artwork fallback. Existing
themes retain their shared visual specification.

Odyssey (Stage 1I.2D.3) appends the fixed dark identity `odyssey` after Last Signal. It reuses
the same navigation, playback, Favorites, settings and artwork owners. Its immutable specification
defines local Orbitron typography, cached inset chamfer strokes, original icon outlines, semantic
colors, an expanded artwork fallback and a draw-phase activity meter. The existing waveform
lifecycle gate and station interaction implementation are shared. [Stage 1I.2D.3](stages/STAGE-1I.2D.3.md)

Phosphor and Amber (Stage 1I.2D.2) complete the four approved special themes after
the owner's acceptance of Odyssey at `8381365`. Their fixed dark identities
`phosphor` and `amber` append to the settings inventory, yielding twelve choices
and thirteen effective palettes. Both use a single immutable terminal visual
specification with separate semantic color palettes, local VT323 typography,
rectangular frames, reverse-video selected controls, localized static scanlines and original
shared vector artwork. The existing normalized waveform phase and playback lifecycle
drive both activity drawings. The actual special-theme implementation order is
Last Signal, Odyssey, then Phosphor and Amber. [Stage 1I.2D.2](stages/STAGE-1I.2D.2.md)

The same repository also owns the station interaction preference. Its bounded writer has an independent latest pending choice for each key. The Theme and Playback selectors preview and settle independently. Before a successful commit can include a different key, the Android adapter repairs any earlier unconfirmed cached value in the editor. [Stage 1I.2A](stages/STAGE-1I.2A.md#persistence)

The Activity maps station content taps to eligible select, retry and resume operations using the existing authoritative playback presentation. The explicit station controls and Favorites hearts retain their own actions. Now Playing derives waveform activity from the connected, unsuppressed playback snapshot. UI lifecycle, focus, screen interactivity and motion scale control the draw loop. [Stage 1I.2A playback activity](stages/STAGE-1I.2A.md#playback-activity)

## Station artwork preference and maintenance

Stage 1I.3 adds the Boolean `artwork_enabled_v1` setting to the existing private `tunescape_settings` file. The settings worker serializes its writes with theme and interaction writes. Its synchronous in-process admission callback applies restoration, optimistic changes and rollback to the application-owned artwork store. The store starts with admission closed while the setting is restored independently of station discovery and the playback service.

The store owns artwork generations, admission and cache maintenance. Disabling or clearing retires queued and shared results, invalidates the artwork shown by Compose, and keeps active worker slots until their jobs finish. Disk mutation and clearing use one cache monitor on IO workers. The generation is checked at disk entry and around rename. The cache-size view measures owned regular files in `station-artwork-v1` while Settings is visible. [Stage 1I.3](stages/STAGE-1I.3.md)

## Playback sleep deadline

[Stage 1J](stages/STAGE-1J.md) places the monotonic sleep deadline inside the existing playback service. The phone playback owner uses its verified controller binding and a main-thread process-local service reference. Only the service schedules expiration. Settings and Now Playing render the same deadline. Expiration retires pending selections and stops the common engine behind the MediaLibrarySession. The deadline is volatile and follows the service lifetime. Foreground promotion, paused-session retention, car permissions and the station catalog keep their existing policies.

## Local listening history

[Stage 1K](stages/STAGE-1K.md) uses the service engine's first confirmed playback per selection revision. The application owns the ordered SQLite history and publishes committed display rows through StateFlow. The History tab uses the catalog pane and reuses the saved-station lookup and player controls. History has its own no-backup database. Clearing it preserves the engine's recorded revision, the sleep deadline and the independent Favorites store. The car library retains its existing root.

## About and licenses

Settings owns the saved About route and restores its scroll position. About handles nested
back actions inside the existing pane. Local documents use the application assets and IO
dispatcher. The project buttons and the explicit update Download action dispatch browser intents. The playback service,
catalog and user stores have no dependency on this route. See [Stage 1M](stages/STAGE-1M.md).

## Optional release checks

[Stage 1N](stages/STAGE-1N.md) adds an application-scoped coordinator for the phone UI.
Startup and About make zero update requests by default. The opt-in permits one foreground
GitHub Releases request per 24 hours after a delay. A manual check bypasses that interval.
The update client has its own fixed HTTPS endpoint and never follows redirects.
GitHub can see the caller IP and the app version. [Stage 1O.2A](stages/STAGE-1O.2A.md)
stores consent, the attempt reservation and the skipped version independently under
the installation's no-backup directory. The old transferable settings lack provenance
and require a fresh opt-in. Failed opt-out cancels automatic work for this process.
The UI exposes retry and the restart consequence of the last confirmed value.
Within a boot, elapsed time controls the interval across clock changes and restarts.
When elapsed time cannot be compared and the old timestamp is in the future,
a persisted replacement starts one quiet day before the next eligible foreground check. The UI displays bounded plain text
and sends only a validated Android release page to the browser on explicit action.
The catalog, artwork and playback transports retain their separate policies.
Stage 1O must verify the live endpoint after the Android repository becomes public.
