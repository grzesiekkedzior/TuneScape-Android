# Stage 1G audit evidence

The [Stage 1G report](../../stages/STAGE-1G.md) provides the implementation decisions, Android Studio procedure and rollback boundary. The baseline is the accepted Stage 1F.6 commit `08c24c7d88df427d1e6276557157877b614e31f7` on `feature/architecture-foundation`.

The controlled playback probes use the existing original MP3 fixture, isolated transport, synthetic station records and original synthetic artwork. The standard emulator profile uses API 37, 1,095 × 2,190 at 480 dpi, four vCPUs and 2,048 MiB. The tests collect Media3 and accessibility evidence on the production Activity. The public probes are opt-in and use the installed app's production catalog and stream policies. Public screenshots containing third-party material stay outside Git.

Host logs, test XML and exported intermediate build artifacts are stored under the ignored `.gradle/stage-1g/` directory. The host measurement is scoped to the instrumented process and controlled fixture. The Stage 1F.6 release limitations and their device checklist continue to apply. [Prior compatibility matrix](../stage-1f6/compatibility-matrix.tsv) · [Device checklist](../stage-1f6/physical-device-checklist.md)

## Evidence

- [Builds](build.tsv), [earlier build attempts](earlier-build-attempts.tsv), [test counts](test-counts.tsv) and [Lint findings](lint.tsv).
- [Package sizes and archive inspection](package-sizes.tsv), [resolved dependencies](dependency-graphs.tsv) and [merged manifests](merged-manifests.tsv).
- [Controlled attempts](controlled-attempts.tsv) and [navigation resource measurements](resources.tsv).
- [Connected Android attempts](regression-attempts.tsv) and [case results](android-tests.tsv).
- [Public samples](public-playback.tsv) and [public attempts](public-attempts.tsv).
- [File inventory with screenshot hashes](files.tsv).

## Screenshots

The screenshots come from the production Compose Activity on the API 37 emulator using synthetic station names, audio, titles and artwork. The standard portrait content width is 365 dp. The layout was compared to the approved [Popular](../../design/references/01-Discover-Popular.png) and [Now Playing](../../design/references/04-Now-Playing.png) references, together with the other approved references for the shell. The top wordmark, bottom navigation, palette, 220 dp artwork tile, initials treatment and central transport proportions follow the approved design. Native Android insets account for the differences in the system bars. The fixed controls stay reachable when extra stream information overflows the scroll area. The screenshots for artwork and live title share one frame, as do the initials and missing-title cases.

| Case | Native capture |
| --- | --- |
| Mini Player during playback | [01](screenshots/01-mini-playing.png) |
| Mini Player with stream metadata | [02](screenshots/02-mini-with-metadata.png) |
| Now Playing with station artwork | [03](screenshots/03-now-playing-artwork.png) |
| Now Playing with initials | [04](screenshots/04-now-playing-initials.png) |
| Now Playing with metadata | [05](screenshots/05-now-playing-with-metadata.png) |
| Now Playing without metadata | [06](screenshots/06-now-playing-without-metadata.png) |
| Connection or buffering | [07](screenshots/07-connecting.png) |
| Paused | [08](screenshots/08-paused.png) |
| Playback failure | [09](screenshots/09-playback-failure.png) |
| Long title | [10](screenshots/10-long-metadata.png) |
| Landscape | [11](screenshots/11-landscape.png) |
| Origin restored after Back | [12](screenshots/12-returned-origin.png) |
| Stop confirmed and selection cleared | [13](screenshots/13-stopped.png) |
| Text scale 1.3× with pinned controls | [14](screenshots/14-large-text.png) |
