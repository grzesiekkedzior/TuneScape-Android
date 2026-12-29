# Stage 1I.2F — Android Auto integration

## Scope and baseline

The accepted baseline is `10b03a0` on `feature/architecture-foundation`, with 303 regular JVM tests, 192 regular Android tests, 21 Android opt-ins, 12 theme choices and 13 effective palettes. The initial working tree was clean. The phone-projection integration uses the Media3 APIs already in the project. Android Automotive OS, a second application and custom car UI are outside this stage.

The service needs discoverable browser actions so the phone host can bind before the Activity exists. The manifest now exports the existing playback component, declares the Media3 library and platform browser actions, and links the Android Auto media descriptor. Two targeted package visibility declarations support caller verification. The existing media playback foreground type, permissions, SDK versions, application ID and phone Activity remain in place.

## Architecture

```mermaid
flowchart TD
    P[Phone UI and ViewModels] --> C[SessionPlaybackController]
    C --> S[PlaybackSessionService]
    A[Authorized projected host or Assistant] --> B[Media3 or platform browser and transport]
    B --> V[Verify caller and grant capabilities]
    V --> S
    S --> L[One MediaLibrarySession]
    L --> D[CarLibraryCallbacks and CarStationLibrary]
    D --> R[Shared StationRepository]
    D --> F[Shared FavoritesRepository]
    D -->|Resolved station only| X[SessionPlayer]
    L --> X
    X --> E[Single ExoPlayerPlaybackEngine and PlaybackOperations]
    E --> G[Existing guarded progressive, playlist and HLS transport]
    E -->|State and live metadata| S
    S --> I[Shared settings and StationArtworkStore]
    I -->|Bounded logo or local fallback| X
```

The service owns the session, engine, foreground policy and pause expiry. Connecting a browser exposes the current selection. Browse requests do not start playback. A single resolved item may be prepared without opening a stream. Play activates that selection, and a switch during active audio retains the existing play intent. A newer phone selection or Stop cancels a pending voice lookup. The live player has no seek, skip or queue-edit capability. The adapter publishes a single display item, station and optional live title, safe artwork, transport state and generic playback errors. No simulated duration or track progress is assigned.

The root exposes four browsable folders. Favorites uses the committed local collection in phone order, including empty and offline states. Changes notify subscribed browsers. Popular, country and genre selections use one bounded repository window. Countries use the existing ISO mapper. Genres share the phone's curated concrete tags. The phone's All Tags entry is a directory rather than an individual genre. Each directory delivers at most 50 entries. Long directories use a More folder after 49 entries so a host can browse without paging support. A very large Favorites collection can require many levels and remains subject to real host display limits.

Search uses the existing name search. A voice request first checks for a unique exact saved name, then a unique exact catalog name or a single unambiguous result. An invalid or ambiguous query returns a safe failure. Opening the library never selects a default station. Requests have a 20-second deadline. The session keeps at most 256 expiring catalog references for 15 minutes. A saved station is resolved from current Favorites first for the same stable identity. An expired catalog-only reference requires browsing again. No additional persistent database or external music client is created.

The existing artwork preference and cache generation control request admission. Browsing uses a local resource URI. With a library client attached, the current logo can additionally be supplied from the shared artwork store as a bounded PNG of at most 128 × 128 pixels and 48 KiB. Disabling artwork, clearing the cache, changing station or detaching the last browser removes obsolete artwork. Android Auto renders its own controls and graphics.

## Voice requests and phone fallback

The authenticated platform controller can use play-from-search. Media3 routes this to the selection callback. A separate public `MEDIA_PLAY_FROM_SEARCH` intent has no verified session identity. It can only prefill the existing phone search field on initial creation. It requires manual submission and explicit selection. The same length, control character and URL checks apply. The adapter uses the existing code-point-aware ICY sanitizer to keep the live title consistent on the phone and in the session, including supplementary Unicode characters.

## Build and verification

The two final clean Gradle runs completed offline and online. Each passed all 308 JVM tests, debug Lint, instrumentation assembly, R8 and both release packaging tasks. Lint reports 18 warnings offline and 30 online. The two new findings cover the exported browser service and a platform bitmap scaling call. The APKs and bundle match across modes. All 21 dependency graphs match 1I.2E. No dependency, permission, license, toolchain or SDK version change was required. The unsigned release APK grew by 34,608 bytes and the AAB by 66,141 bytes.

The API 37 browser tests exercised modern and legacy clients, search, cold start, local Favorites, loss of catalog access, voice requests, activity-independent playback and an unauthorized UID. Across 20 reconnects one engine retained a single stream request. A forged service-start intent reached the exported component but could not pause audio. The authenticated notification could pause and playback resumed. Projection and vehicle validation remain open.

The final full connected run passed 201 tests, including the 192 earlier regular Android cases and nine additions. The 21 previous conditional probes were skipped in the regular invocation. The audit records the initial failed run, the follow-up metadata check, the clean reruns and the separate native screenshot probes.

Separate phone captures covered all 13 effective palettes across 12 theme options, the miniature player and the expanded player. All 30 compared content areas matched 1I.2E exactly after excluding the system edges. [Pixel counts and hashes](../audits/stage-1i2f/ui-comparison.tsv)

## Acceptance boundary

See the [audit and regression evidence](../audits/stage-1i2f/README.md), [threat model](../audits/stage-1i2f/threat-model.md) and [host compatibility and DHU instructions](../audits/stage-1i2f/compatibility.md). The component tests exercise real phone-side Android protocols and controlled audio. No projected Android Auto UI, physical vehicle, store review or release approval is claimed. Owner acceptance remains pending.

## Safe rollback

Preserve the Stage 1I.2F diff, new files, evidence and any other owner changes outside the working copy before a rollback. Use the accepted 1I.2E revision above as the comparison point. Restore only the files in the implementation inventory, including the private service manifest, phone-only command mask and notification action path, as one coherent revision. Remove only the new library-specific files from that revision. Keep the existing Favorites database, preferences, themes, artwork cache and earlier reports. There is no database migration. Rebuild both variants and rerun the previous 303 JVM and 192 regular Android cases, including the private-service assertion, transport, background audio and notification tests. Verify the browser filters and Android Auto declaration are absent in the rolled-back APK.
