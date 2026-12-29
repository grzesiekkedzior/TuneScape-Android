# Stage 1A — Architecture Foundation

## Implemented scope

Stage 1A adds platform-independent station catalog models and a repository contract in the existing `app` Gradle module. The application still opens the existing Compose greeting screen.

| Type | Package | Responsibility |
|---|---|---|
| `RadioStation` | `model` | Holds a stable, opaque catalog ID, a display name, an audio stream address, and optional country, favicon, tags, codec, and bitrate metadata. |
| `Country` | `model` | Holds a country identifier in uppercase ISO 3166-1 alpha-2 format and the catalog's display name. |
| `StationRepository` | `data.repository` | Exposes paginated popular stations, station search, and stations by country, plus available countries. |

## Architectural decisions

- The models use immutable Kotlin properties and have no Android, UI, networking, playback, or persistence imports. Required text fields reject blank values. A missing or unusable country is represented by `null` on a station.
- Station identity comes from the catalog ID. Country discovery uses the country code so a display name change has no effect on lookup. The country model checks the code format. The data source is responsible for validating external data, including stream addresses.
- Repository operations use `suspend` for single requests. Implementations must be main-safe and preserve cancellation. Empty lists represent successful requests without entries, including blank searches. Retrieval failures propagate as exceptions.
- Stage 1A.1 adds optional favicon and codec values, a list of tags that defaults to empty, and a nullable bitrate. The model accepts `null` or a positive bitrate in kbps. The future data mapper must convert unknown or invalid external bitrates to `null` before constructing a station.
- Station queries default to at most 50 results and skip 0 results. Implementations must reject non-positive limits and negative offsets with `IllegalArgumentException`, including for blank searches.

## Dependencies and licensing

The production classes use Kotlin language and standard library features. The model tests use the project's existing JUnit dependency. Dependency declarations and versions are unchanged. The stage falls under the project's GPL-3.0-only license.

## Stage 1A.1 validation

| Check | Result |
|---|---|
| `.\gradlew.bat assembleDebug` | Passed. The debug APK was built. |
| `.\gradlew.bat testDebugUnitTest` | Passed. Eight tests ran with zero failures or skips. Model tests cover unknown, positive, and non-positive bitrates, invalid country codes, and blank required fields. |
| `.\gradlew.bat lintDebug` | Passed with 0 errors and 16 warnings in the existing manifest, resources, dependency catalog, and lint tooling. |
| `.\gradlew.bat connectedDebugAndroidTest` | Passed on the `Medium_Phone_API_37.0` emulator. The existing instrumented test verified the application ID. |

Source review found no duplicate statements or unmatched braces in `RadioStation.kt` or `Country.kt`.

### Lint warnings

| Category | Count | Potential impact |
|---|---:|---|
| `GradleDependency` | 6 | Lint reports newer AndroidX, Compose BOM, and test-library versions. The notices do not identify build failures or specific defects. |
| `NewerVersionAvailable` | 1 | Lint reports a newer Kotlin Compose plugin version. A plugin change would need compatibility validation with the build toolchain. |
| `ObsoleteLintCustomCheck` | 1 | Lint skips `UnsafeLifecycleWhenUsage` and `RepeatOnLifecycleWrongUsage` because the Lifecycle check library references an incompatible API. Misuse covered by those checks can escape analysis. |
| `RedundantLabel` | 1 | The activity repeats the application label, which it would otherwise inherit. The displayed label is the same. |
| `UnusedResources` | 7 | Unused color definitions add resource maintenance and can marginally increase packaged size when retained. |

## Known limitations

- The repository is a contract. The app cannot load a station catalog until an implementation is wired in.
- Stream playback, local storage, and production discovery screens are deferred. The catalog supplies display names without a localization guarantee.

## Recommended next stage

Stage 1B should implement the Radio Browser repository with remote DTOs and mapping to the application models. Enforce pagination bounds, normalize external bitrate values, and handle invalid external records, retrieval failures, and cancellation at that boundary. Verify licenses and obtain approval before adding any networking or serialization dependencies.
