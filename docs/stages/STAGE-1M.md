# Stage 1M — About and licenses

Baseline 6afa0da on feature/architecture-foundation. Stage 1L is deferred.
[Audit and screenshots](../audits/stage-1m/README.md)

## Application behavior

The Settings About row opens a saveable menu with the launcher icon, BuildConfig version
and GitHub account from the Android origin recorded in Stage 1I.4A.1. The developer label
uses the account name. Source and issues use fixed HTTPS VIEW intents on click with a toast
for missing or restricted handlers. The OS chooses the handler. No remote content is loaded
by these composables. The existing playback shell and mini player stay mounted.

Radio Browser receives catalog queries and filters. Playback contacts station endpoints
and redirected resources. The artwork preference gates external image requests and the
local disk cache. Favorites, SQLite history and preferences are local. Android backup
rules still apply. The release graph contains no analytics SDK. See the transport, history
and artwork sections of [Architecture](../ARCHITECTURE.md).

## Maintaining offline notices

Run prepareLegalAssets with the release graph available offline. The Gradle Sync task
copies the root LICENSE and retained audit documents without editing their contents.
modules.txt lists resolved release artifacts including transitive modules before shrinking.
BOM constraints and test and build tools are outside this inventory. The empty Guava
compatibility artifact can appear even though it supplies no executable code.

Review every graph change against POMs, nested classes, assets, sources and legal entries.
Update credits.txt, the Gradle include list, AboutScreen notices and THIRD_PARTY_LICENSES.md
together. All listed library families share Apache-2.0. Check Sonic within Media3,
Kotlin derivatives (GWT, Guava, ThreeTen Backport and Boost), the MPL Public Suffix List
and its exact source, and each OFL font directory. Project artwork follows the root GPL.
Recheck new assets independently of Maven. Rebuild cleanly, inspect both packages,
compare license bytes and exercise each route with playback. Coordinate generation
does not determine copyright or detect new embedded code.

## Rollback

Restore only the Stage 1M hunks in the build script, Settings, ThemeAndroidTest and
documentation from the baseline after preserving any later edits. Remove the new About
source, resources, credits and test together. Rebuild cleanly. No database or preferences
migration is required.

## Owner acceptance

The owner accepted Stage 1M after manual testing. About reads BuildConfig.VERSION_NAME
from the application build configuration (1.0.0, version code 1). The audit screenshots
show the earlier build. External verification of the repository and issue tracker links
is deferred until the Android repository becomes public.
