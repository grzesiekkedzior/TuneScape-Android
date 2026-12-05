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

MediaSessionService

&#x20;   ├── MediaSession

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

| Serialization | Kotlin Serialization |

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

| 1J | MVP integration and stabilization |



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



This document describes the approved initial architecture, not the current implementation.

## Accepted decisions from Stage 1B.2A.5

The radio discovery transport will use OkHttp 5.5.1, Kotlin Serialization JSON 1.13.0 for tree decoding and Kotlin Coroutines Android 1.9.0. The approved declarations use the version catalog. AndroidX Startup 1.2.0 is a direct dependency so the manifest provider is visible on the compile classpath. OkHttp keeps its platform initializer and uses Android's default network security policy.

The app disables automatic EmojiCompat font retrieval by removing its individual Startup metadata entry. It retains EmojiCompat and uses platform text rendering and system emoji fallback. The Startup provider, its existing authority and its remaining initializers stay in place. [Dependency and privacy validation](stages/STAGE-1B.2A.5.md)

## Radio Browser transport

The internal client discovers Radio Browser mirrors with platform DNS on demand. A shared client instance owns the in-memory mirror cache and the OkHttp connection pool. Each catalog GET has one operation deadline and can try up to three distinct mirrors. Requests use validated mirror hostnames, HTTPS and the platform trust and hostname checks.

The client returns bounded response bytes to the remote data source. Strict UTF-8 decoding, JSON validation and model mapping belong to the next data-layer stage. The transport is constructed and used only when a catalog request needs it. [Implementation and validation](stages/STAGE-1B.2B.md)

