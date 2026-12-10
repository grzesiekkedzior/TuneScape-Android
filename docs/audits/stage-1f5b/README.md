# Stage 1F.5B audit

The [stage report](../../stages/STAGE-1F.5B.md) records playback ownership, commands and rollback. The comparison baseline is clean commit `bc1d001e3e97e34d6274af6d203c2436bb81112a` and the [Stage 1F.5A audit](../stage-1f5a/README.md).

## Validation records

- [Build tasks](build.tsv), [test counts](test-counts.tsv), [Lint](lint.tsv), [dependency graphs](dependency-graphs.tsv) and [merged manifests](merged-manifests.tsv).
- [Android cases](android-tests.tsv) and [full regression attempts](regression-attempts.tsv).
- [APK and AAB sizes](package-sizes.tsv), [R8 and package inspection](package-inspection.tsv) and [file inventory](files.tsv).
- [Startup, controlled playback and public observations](observations.md).

## Installed APK startup

The ordinary installed debug APK completed cold Activity launches on the isolated API 37 emulator. The Activity manager reported 5,867 ms in the initial sample and 2,441 ms for the final APK. Neither post-launch package service snapshot contained a playback service. These samples observe service presence at launch completion.

## Native captures

Controlled captures use the production Activity and service with original synthetic audio and initials. Any public branding captures use the `live-` prefix and stay outside Git.

| Screenshot | Observation |
| --- | --- |
| [01-idle-popular.png](screenshots/01-idle-popular.png) | Popular before explicit playback |
| [02-connecting.png](screenshots/02-connecting.png) | Station preparation and cancellation controls |
| [03-selected-playing.png](screenshots/03-selected-playing.png) | Selected station playing |
| [04-mini-playing.png](screenshots/04-mini-playing.png) | Persistent playing Mini Player in Settings |
| [05-selected-paused.png](screenshots/05-selected-paused.png) | Selected station paused and eligible to resume |
| [06-mini-paused.png](screenshots/06-mini-paused.png) | Paused Mini Player |
| [07-search-playback.png](screenshots/07-search-playback.png) | Matching Search row during playback |
| [08-country-playback.png](screenshots/08-country-playback.png) | Matching country row during playback |
| [09-playback-failure.png](screenshots/09-playback-failure.png) | Rejected stream with catalog still available |
| [10-notification.png](screenshots/10-notification.png) | Media controls in the actual Android notification shade |
| [11-restored.png](screenshots/11-restored.png) | Recreated Activity with retained playback |
| [12-stopped.png](screenshots/12-stopped.png) | Cleared selection and Mini Player after Stop |
