# Stage 1I.4A.2 — Progressive audio, DNS and error diagnostics

**Verdict: PASS on the verified API 37 environment.** All 283 JVM and 149 regular Android cases passed, with 14 Android opt-ins skipped. The Android result comes from the connected run and separately resumed classes, with one isolated viewport replay. The combined Gradle runner stalled during the full invocation. Both esRadio Madrid records rendered again on December 15 with ordinary Android DNS. [Validation](../audits/stage-1i4a2/validation.md) · [Android cases](../audits/stage-1i4a2/android-results.tsv)

The existing progressive Media3 player now inspects Ogg Vorbis, Ogg Opus and native or Ogg FLAC with its approved extraction stack. HTTP and HTTPS MPEG audio and ADTS AAC still run through the same stream owner. Rendering on the isolated API 37 emulator confirms the synthetic formats and both esRadio Madrid catalog records. The confirmed HLS response for Onda Cero Madrid remains outside the playable set and produces the unsupported protocol error. [Compatibility and diagnostics](../audits/stage-1i4a2/README.md)

## Architecture

The starting commit is `bee056e87476cfef6f574c47b4ee5dcac18aea35` on `feature/architecture-foundation`. Its production baseline is `d0e6683969d07da516a794e7104f9321ef7a0175`, with 276 JVM and 134 regular Android cases, plus 14 separately counted opt-ins. The accepted Lint results were zero errors and 14 offline and 22 online warnings. Accepted sizes were 16,903,384 bytes Debug APK, 4,278,273 bytes unsigned Release APK and 7,271,532 bytes Release AAB.

Before this stage the source tried MP3 then ADTS. It now tries guarded Ogg and native FLAC, gives leading ADTS (with optional bounded ID3) its own fast path, checks for a recognizable HLS header before the MP3 search, then retains the MP3 and ADTS fallback. Media3 consumes the inspected bytes from its existing extractors' input. The transport does not trust MIME, URL extensions, catalog codec, ICY or catalog bitrate as admission data. Ogg and FLAC startup header inspection is capped at 256 KiB. Each synchronous Ogg extraction step can read at most 512 KiB, and native FLAC output admits at most 1 MiB between frame boundaries. Metadata length and field validation occurs before forwarding it into the Media3 parsers. The native FLAC admission starts at its `fLaC` marker. The audio decoder must be available to Media3 for the selected platform.

`PlaybackFailureClassifier` retains safe typed DNS outcomes, Media3 error codes where provided, status and final retry reason. The owner still limits a selection to its initial attempt plus three retries with 1, 2 and 4 s base waits. A stable 60 s run renews the allowance. Deterministic format, decoder, playlist and security failures are terminal. The approved generation checks prevent delayed results from a retired stream affecting its replacement. The 12 s overall preparation budget and the independent DNS, TCP, headers and read budgets still apply.

| Failure | Existing player status text |
|---|---|
| Unsupported or malformed audio | Unsupported audio format |
| Unsupported protocol or URL scheme | Streaming protocol not supported |
| Typed malformed manifest | Invalid station playlist |
| DNS, TCP or TLS failure | Could not find the station server / Could not connect to the station / Could not verify the station’s secure connection |
| Rejected destination, URL or redirect | Stream address was rejected |
| HTTP 404 or 410 | Station unavailable |
| Other rejected HTTP status | Station server returned an error |
| Decoder unavailable | Audio decoder unavailable |
| Connection, preparation or read deadline | Station connection timed out |
| Retry exhaustion | Could not reconnect to this station, with its final reason on the following line |

The malformed manifest category maps a typed parser error for future sources. This stage's HLS prefix check has no manifest parser, and traditional M3U and PLS are outside the allowlist. The Mini Player and Now Playing use the same presentation values. The Mini Player allows a second line for the final retry reason. The Now Playing layout, adaptive waveform, spacing and playback controls use their existing implementation. The exclusive ExoPlayer/MediaSessionService owner, private command path, audio focus, service lifetime and generation handling are unchanged. The diagnostic model carries enums and numbers only. The audit logs do not retain raw bodies, streams, signed URLs, raw exception messages or response headers.

## Verification and release gates

See the [build and runtime evidence](../audits/stage-1i4a2/validation.md), [public playback traces](../audits/stage-1i4a2/station-findings.md) and [fixture provenance](../audits/stage-1i4a2/compatibility.md). The stage adds no production dependency, permission, native decoder or build plugin. The version catalog, manifest source, license text and third-party notices remain unchanged. Playback uses Apache-2.0 Media3 modules already present in the GPL-3.0-only build. [Media3 1.11.1 sources](https://github.com/androidx/media/tree/1.11.1)

Physical Bluetooth, unplugged Doze, vendor suspend, older Android API compatibility, API 24–27 artwork decoding, the historical HWUI ANR, compiler shaded Guava, public AAC row automation, Kotlin FIR Lint findings, animation synchronization, physical artwork acceptance, lock-screen media presentation and public catalog availability retain their earlier documented status. This work supplies new public audio and format evidence on the isolated emulator. The owner's original phone selection and resolver path remain unknown. [Historical requirements](STAGE-1H.md#remaining-release-requirements) · [Accepted Stage 1I.3](STAGE-1I.3.md)

## Phone verification checklist

- Keep Favorites and settings. Use the normal signed update process only if the owner chooses to install this build.
- From Search, check the exact esRadio MP3 and AAC+ entries separately. Confirm audio and then Pause, Resume, Stop and a switch to an Ogg or FLAC station.
- Open Now Playing during playback. Check the codec label, metadata, lock-screen controls, rotation, navigation back to the catalog and return from the background.
- Try Onda Cero Madrid and confirm the unsupported protocol message. If a repeatable error remains, capture the device API, connection type, approximate time, exact station entry and rendered UI message. Omit private connection details.

The proposed next stage is 1I.4A.3, after owner review, for unencrypted HLS audio and bounded ordinary M3U and PLS resolution through the existing guarded transport. The HLS module is still the separate audited candidate from A.1. [File inventory and rollback](../audits/stage-1i4a2/rollback.md)
