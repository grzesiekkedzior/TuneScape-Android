# Stage 1I.4A.3 — Secure HLS and playlist playback

## Implementation

The starting point is commit `e6460a1` on `feature/architecture-foundation`, with the accepted Stage 1I.4A.2 implementation and a clean working tree. This stage extends the existing ExoPlayer and MediaSessionService owner. It adds `androidx.media3:media3-exoplayer-hls:1.11.1` with the existing Media3 version. Refer to the [audit and acceptance evidence](../audits/stage-1i4a3/README.md).

`PlaybackSourceResolver` inspects at most 16 bytes to identify a playlist signature. It gives the progressive source the inspected prefix and the rest of the same connection. For M3U and PLS it uses strict UTF-8 with an optional BOM, resolves references against the final URL after redirects, and preserves the station selected in the catalog or Favorites. Traditional M3U uses file order and PLS uses ascending `FileN` order. Only established HTTP 404/410 unavailability permits trying the next candidate immediately. All transient failures use the existing playback attempt policy.

`GuardedHlsPlaylists` validates HLS structure and URL references and keeps one variant and at most one matching default or first alternate audio rendition. `GuardedHlsDataSources` verifies that the request belongs to a validated manifest or declared segment or initialization range before it invokes the shared transport. It enforces body limits on decompressed responses and verifies the status, range and size for byte-range requests. `HlsPayloadPolicy` bounds HLS segment framing and fragmented MP4 structure before extraction. `AudioHlsExtractors` also checks the tracks and sample protection reported by Media3.

HLS supports unencrypted audio media playlists and master playlists with eligible audio renditions. The supported media subset includes live refresh and sequence advancement, packed ADTS AAC, audio MPEG-TS, AAC in fragmented MP4 with initialization, byte ranges, and discontinuities. The explicit protocol subset excludes encrypted HLS, DRM, low-latency HLS, video, subtitles, interstitials, content steering, and unrecognized `EXT` directives. Progressive MP3, AAC-LC, HE-AAC v1/v2, Ogg Vorbis, Ogg Opus and native FLAC continue to use their existing extractors. Media3 and the Android platform determine actual decoder availability.

Legacy public HTTP remains available where it was already supported. HTTPS cannot downgrade to HTTP through a redirect or playlist link. DNS answers, network peers, TLS, request deadlines and cancellation remain under the approved transport. The existing session attempt deadline was retained. Media3 load retries and fallback are disabled so that deterministic security and parsing failures terminate and transient failures share the existing retry allowance. The UI displays only typed failures and existing station metadata.

## Validation and release boundary

The API 37 public checks rendered audio from the exact Onda Cero Madrid and both esRadio Madrid catalog records. The checks also rendered Onda Cero Madrid Sur and Kral FM. The HLS cases demonstrated refresh, Pause, Resume, Stop and switching between progressive audio and HLS within one playback owner. The controlled suite verified the supported protocol and container cases independently of public endpoints.

The final clean offline run passed Debug assembly, Android test APK assembly, 290 JVM tests, Lint, unsigned Release assembly and Release bundle packaging. The full Gradle Android run passed 161 regular cases, with 14 expected opt-in skips. The final APK repeat reached the same coverage after an isolated pass of one historical pagination test that timed out during the class run. The existing decoder fixtures and historical cases remain represented. The only new resolved dependency is the approved Apache-2.0 Media3 HLS module. The package permissions and native libraries match the accepted baseline.

The [audit](../audits/stage-1i4a3/README.md) records controlled decoder output, exact catalog observations, regression, packaging, licenses, and the physical-device checklist. Stream and playlist compatibility varies by broadcaster and device. An unsupported extension or decoder cannot be inferred reliably from a catalog codec label or URL extension.

Owner acceptance of this stage is required before proceeding to the next stage.
