# Stage 1K - Recently Played

Baseline: Stage 1J, a4fce0d. [Validation and native screenshots](../audits/stage-1k/README.md).

## Behavior

History opens Recently Played in the phone catalog pane. The newest successful selection appears first. Starting a new selection with the same stable station ID replaces its saved snapshot and moves it to the front. The 51st distinct station evicts the oldest. Each row supports the existing Play control, interaction preference, favorite toggle, secure artwork and initials. Playback uses the saved source through the existing deferred lookup and validated player path, even if discovery is unavailable.

The empty view explains when entries appear. Clear history opens a confirmation dialog. Back, dismissal and Cancel discard the request. Confirmation clears the history database while preserving the active audio selection, Mini Player, Now Playing, Favorites and Sleep Timer. A later selection can add the same station again. The car browser retains its four existing top-level categories.

## Ownership and ordering

PlaybackSessionService connects its engine to the application repository before accepting commands. PlaybackOperations only emits when the current output generation is advancing, playing and unsuppressed. It retains the last recorded selection revision across pause, focus changes, rebuffering and automatic retries. Preparation, stale generations and failures before audio advancement produce no events. Explicit selection creates a new revision. Both library and app commands converge here. Clearing the database never resets this guard.

The app owns one RecentlyPlayedRepository. Writes enter a FIFO coroutine mutex before dispatching SQLite work to IO. Each successful start normalizes a station using the saved-station policy, removes the previous ID, inserts the new snapshot and trims the tail in one transaction. Descending autoincrement order avoids wall-clock ties and clock adjustments. The repository publishes the bounded display list after commit. Source lookup uses a parameterized ID query off the main thread. A database failure exposes retry in the History view. Playback continues independently. Process termination before an asynchronous transaction commits can lose the pending write.

## Data boundary

The separate recently-played.db in noBackupFilesDir reuses the version 1 Favorites schema and codec. The existing Favorites database requires no migration. Initial history is empty. Source URLs are local to the private store and playback path. The same credential and record-size exclusions as Favorites apply. Only normalized station snapshots persist. History stores no live titles, credentials, playback position, listening duration or controller identity. It makes no reporting requests. Clear deletes logical rows. It provides no forensic erasure guarantee.

Reverting to 1J leaves the separate history file unused. An owner who wants to discard history before rollback can confirm Clear history. Stop playback before installing the previous version. Existing settings and Favorites keep their original format.
