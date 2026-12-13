# Controlled audio and transport verification plan

## Existing evidence

The audit reran 276 JVM cases and 39 selected Android playback, session and secure catalog cases. The owned synthetic MP3 and AAC-LC ADTS tones are in `app/src/androidTest/assets`. Their provenance is recorded in [Stage 1D.2](../../stages/STAGE-1D.2.md). The controlled baseline checks real rendered output buffers, advancing audio and playback position. The isolated audit additions replayed synthetic M3U, PLS and HLS text and a controlled DNS failure. The separate Media3 diagnostic produced numeric codes with the same progressive source, exact extractor instances and a guarded fixture transport. No new audio assets are included in this stage.

## Approved-environment setup

Use the existing MockWebServer and `ControlledRadio` fixtures. Use original sine tones and synthetic ICY or ID3 text. Keep generated samples outside production resources and record tool version, encoder, generation parameters, hashes and license or provenance. For HE-AAC and HE-AAC v2, use a verified legally distributable generated or open test sample that actually contains the intended profile. Separately validate AAC sample format and container. The encoder's selected option alone is insufficient proof of the profile.

| Group | Required fixtures | Expected assertions |
|---|---|---|
| Current progressive | MP3 and AAC-LC ADTS over both HTTP and HTTPS with accurate and generic MIME, with and without ICY | Selected format and real audio output. Existing ICY limits, Pause/Resume/Stop and error behavior preserved |
| Additional AAC | HE-AAC v1, HE-AAC v2 and ADTS with synthetic leading ID3. Raw LOAS/LATM and one TS/LATM fixture before approval | Record actual decoder and capabilities. Distinguish frame/container recognition from unsupported codec or decoder |
| New progressive | Ogg Vorbis, Opus, FLAC; native FLAC; WAV/PCM; moov-first M4A; fragmented MP4; MPEG-TS audio | Assert formatter only where eligible. Confirm real audio buffers and progress on API 37 and the supported minimum paths. Retain fallback/no-retry assertions for unapproved combinations |
| HLS direct | Live AAC ADTS, TS AAC, fMP4 AAC, extensionless request, media-only playlist and multivariant master with an alternate audio rendition | Same engine and service owner. Recognize actual playlist content. Use final verified URI for relative references. Verify segment and init requests through the same transport and rendered buffers |
| HLS ranges | Matching 206, invalid `Content-Range`, false length, ignored Range 200, actual byte limit, init offsets, playlist refresh pacing | Verify actual range match before consumption. Bound bytes, open calls and retries. Reject obsolete playback generations |
| HLS policy | Redirects, alternate host with a fresh public-policy lookup, blocked destination fixture, downgrade, URI credentials, encryption declaration and DRM data type | Assert forbidden destination is never dialed and no key/license request is launched in the initial scope |
| Traditional lists | BOM/CRLF M3U, optional EXTINF, PLS with sparse numeric indices, relative refs, cyclic lists, oversized lists, invalid/duplicate rows and unsupported scheme | Stable ordering, bounded hops and per-attempt candidates, typed failures and no persistence rewrite |
| Failure and lifecycle | NXDOMAIN, DNS timeout, read inactivity, refused socket, TLS name/chain error, 404/410, 429/503, finite unexpected body, unsupported media and decoder failure | Distinguish terminal format failures and bounded transport retries. Measure cancellation before DNS, headers, body and decoding. Admitted stream identity and metadata remain stable |

For successful audio, assert the selected `Format.sampleMimeType` and, where available, profile, decoder name, positive `DecoderCounters.renderedOutputBufferCount`, a positive advancing event and playback position growth. Observe progress after enough controlled content to leave buffering. On failure verify the expected source or renderer layer, Media3 code if emitted, engine terminal category, underlying status or `lastFailure`, closed sockets and bounded retry count. Include background and task-removal commands, lock-screen controls, re-selection, Activity recreation and changes to preferences during sustained playback. Do not use a production broadcast for a deterministic assertion.
