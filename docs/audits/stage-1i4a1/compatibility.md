# Audio compatibility matrix

Android observations refer to the unchanged TuneScape engine at `d0e6683969d07da516a794e7104f9321ef7a0175`. The engine constructs a `ProgressiveMediaSource` with an explicit `Mp3Extractor` and `AdtsExtractor`. Its decoder selection uses the platform Media3 renderers. The Android emulator is API 37 x86_64. Public payload identification is an independent bounded host observation. The presence of a decoder in `MediaCodecList` establishes an advertised capability. [Media3 formats](https://developer.android.com/media/media3/exoplayer/supported-formats) · [Android platform formats](https://developer.android.com/media/platform/supported-formats)

| Codec, profile or container | Media3 and decoder requirements | Current TuneScape evidence | Priority |
|---|---|---|---|
| MPEG audio, MP3 elementary stream | MP3 extractor and MPEG audio decoder. `audio/mpeg` is available on API 37. | Rendered controlled MP3 over HTTP and HTTPS, including ICY. | Preserve |
| AAC-LC with ADTS | ADTS extractor and `audio/mp4a-latm` decoder. Profile 2 appeared on API 37. | Synthetic AAC-LC ADTS rendered over HTTP and HTTPS. Onda Cero's sampled HLS segment contains AAC-LC ADTS with leading ID3. Its playlist fails before decode. | Preserve |
| HE-AAC v1, AAC+ with ADTS | ADTS framing plus a decoder with SBR capability. Profile 5 appeared on API 37. | Public HE-AAC v1 payloads were identified. The controlled AAC-LC tone does not establish HE-AAC v1 output. | A.2 fixture and profile verification |
| HE-AAC v2 with ADTS | SBR plus Parametric Stereo decoder. Profile 29 appeared on API 37. | esRadio Madrid's AAC+ entry yielded HE-AACv2 on the host. See the separate Android DNS and decoder observations. | A.2 fixture and profile verification |
| AAC LATM/LOAS | LOAS/LATM is a framing choice. A decoder `audio/mp4a-latm` MIME does not install a raw LATM extractor. Media3 MPEG-TS parsing can signal LATM as an AAC track when the TS extractor is used. | Raw ADTS extractor is the current path. Raw LOAS and TS LATM were not exercised in TuneScape. | A.2 research by actual demand |
| Ogg Vorbis | Media3 Ogg extractor and Android Vorbis audio decoder. Android has platform Vorbis support. | Ogg extractor absent from the production factory. API 37 advertises Vorbis. | A.2 |
| Ogg Opus | Media3 Ogg extractor and Android Opus audio decoder. Opus decode is available on modern Android including API 37. | Valid public Ogg Opus prefixes observed. Ogg extractor absent. | A.2 |
| Ogg FLAC | Ogg/FLAC parsing plus a FLAC decoder. Confirm channel, bit depth and decoder requirements by API. | Public Ogg signatures and catalog FLAC hints observed. Some capped prefixes failed full identification. Ogg extractor absent. | A.2 after fixture verification |
| Native FLAC | Media3's core FLAC extractor emits FLAC frames. Android's MediaCodec FLAC decoder is required from API 27 per the Media3 format notes. Older platform FLAC playback support alone does not establish the core extractor path. | Valid native FLAC prefixes observed on public hosts, API 37 advertises FLAC. No production extractor or older-device result. | A.2 with older-API gate |
| WAV, PCM | WAV extractor and PCM audio output for supported sample types. | WAV extractor absent. No WAV or PCM output test through current app. | A.2 secondary |
| MP4, M4A and fragmented MP4 audio | MP4 or fragmented MP4 extractor. Sample codec support is independent. Progressive MP4 can require finite size or seeks when the initial metadata is at the end. | MP4 extractor absent. Use streamable moov-first and nonseekable fixture cases before approving. | A.2 secondary, A.3 for HLS fMP4 |
| MPEG-TS audio | TS extractor with stream-specific reader, such as ADTS, LATM or MPEG audio, and the matching decoder. | TS extractor absent from progressive path. Android platform TS/container and extractor behavior are distinct. | A.2 secondary, A.3 for HLS TS |
| WMA / ASF | Outside the documented Media3 progressive containers and Android-required decoder set. API 37 inventory found no WMA decoder. | No ASF extractor or verified output. | Deferred. Do not introduce a native decoder for this sample |

| Protocol or playlist | Capability | Current TuneScape evidence | Priority |
|---|---|---|---|
| HTTP and HTTPS progressive | Existing guarded OkHttp transport and supported extractor. HTTP-to-HTTPS upgrade allowed. TLS-to-HTTP downgrade rejected. | Decoded buffers, advancing audio and position verified for controlled MP3 and AAC. | Preserve |
| ICY | Optional headers and interleaved metadata on progressive HTTP. Media3 extracts metadata; TuneScape sanitizes text and binds it to the active media period. | Verified controlled MP3 over HTTP/HTTPS, with ICY. Validated numeric headers stay separate from decoder stats. | Preserve |
| Icecast | A server family, commonly standard HTTP with audio and optional ICY. Its MIME can carry different containers. | Public examples include supported and unsupported containers. Controlled output establishes the HTTP/ICY path. | Preserve by container |
| SHOUTcast | Modern HTTP with ICY uses the same path. A legacy `ICY 200 OK` status line or unusual headers require separate HTTP-parser evidence. | No claim for legacy status-line interoperability. | A.2 compatibility fixture |
| HLS | Official HLS module adds multivariant and media playlists and format-specific segment extraction. | Verified public HLS playlists. Current progressive probe fails with `UnrecognizedInputFormatException` before reading a child. | A.3 first |
| Traditional M3U | A URL list with optional `EXTINF`, resolved separately before selecting a MediaSource. | Synthetic M3U failed progressive sniff, even with an M3U MIME. | A.3 bounded resolver |
| PLS | Indexed `FileN` entries with optional title and length. | Synthetic PLS failed progressive sniff. | A.3 bounded resolver |
| DASH | Separate Media3 module plus manifest and segment policies. | No module or implementation. | Deferred |
| RTSP | Separate Media3 module and RTSP/RTP transport policy. | Current URL policy accepts only HTTP(S). | Deferred |

## Platform coverage

API 24–26 need controlled checks for selected AAC profiles, formats beyond the current extractors and the FLAC MediaCodec path. API 27–28 establish the required core FLAC decoder boundary and include Android 9 xHE-AAC where applicable. Intermediate versions need verification on a representative physical ARM device and emulator. API 37 x86_64 exposed Android software `c2.android.*` and `OMX.google.*` decoders for MP3, AAC, Vorbis, Opus, FLAC and PCM. This does not establish hardware decoder performance. No older Android or physical device was changed or tested during this audit.

## Metadata

Progressive ICY title handling is restricted to `IcyInfo` in `IcyRenderersFactory`. The renderer binds it to the source generation and sanitizes title text. `PlaybackStreamInfo` keeps decoder and ICY values distinct. Catalog codec and bitrate are directory claims. HLS may expose timed ID3, including timestamp-only entries on packed audio, or EMSG depending on MediaSource setup. Plain container metadata can be static. Streams may have no track information. Preserve empty metadata in the first HLS release. A separate opt-in timed ID3 mapping should accept specific text frames, validate size and generation, and avoid surfacing timestamp/private frames as titles. [HLS metadata capabilities](https://developer.android.com/media/media3/exoplayer/hls)
