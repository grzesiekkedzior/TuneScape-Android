# Progressive audio verification

The only available system image was API 37 x86_64. The Android tests use the real ExoPlayer engine, the same guarded HTTP client as production, and a fixture CA for HTTPS. Playback is verified through the advancing audio event, Media3's decoded output counters and player position. The server sends chunked bodies with no Content-Length. The asset cases use extensionless URLs and a catalog WMA label. Except for the targeted ADTS cases, the server advertises `text/plain`.

| Payload | Media3 path | API 37 evidence | Device coverage |
|---|---|---|---|
| MP3 elementary stream | MP3 extractor and MPEG audio decoder | HTTP and HTTPS including ICY. `c2.android.mp3.decoder`; active audio and Stop verified. | Existing implementation and regression |
| AAC-LC ADTS | ADTS extractor and Android AAC decoder | HTTP and HTTPS. Controlled 44.1 kHz mono with optional ID3 and `audio/aacp` also rendered. | Existing implementation plus slow ADTS |
| HE-AAC v1 ADTS | ADTS extractor and Android AAC decoder | Synthetic 44.1 kHz stereo via SBR. Media3 track reports its AAC-LC core at 22.05 kHz, stereo. `c2.android.aac.decoder` rendered. | Verified profile on API 37 |
| HE-AAC v2 ADTS | ADTS extractor and Android AAC decoder | Synthetic 44.1 kHz stereo via SBR and PS. Media3 track reports its AAC-LC core at 22.05 kHz, mono. `c2.android.aac.decoder` rendered. | Verified profile on API 37 |
| Ogg Vorbis | Ogg extractor and Android Vorbis decoder | HTTP and HTTPS, 48 kHz stereo, platform `c2.android.vorbis.decoder`. | Verified on API 37 |
| Ogg Opus | Ogg extractor and Android Opus decoder | HTTP and HTTPS, 48 kHz stereo, platform `c2.android.opus.decoder`. | Verified on API 37 |
| Native FLAC | Core FLAC extractor and Android FLAC decoder | HTTP and HTTPS, 48 kHz stereo, 16-bit. Tests use an unknown STREAMINFO sample count. `c2.android.flac.decoder` rendered. | Verify actual device decoder, especially APIs 24–26 |
| Ogg FLAC | Ogg extractor and Android FLAC decoder | HTTPS, 48 kHz stereo, 16-bit, platform `c2.android.flac.decoder`. | Verified on API 37 |
| HLS | Bounded `EXTM3U` and HLS directive recognition | Unsupported protocol before any child request. | A.3 candidate |
| Traditional M3U and PLS | Progressive format rejection | No list selection or child request. | A.3 candidate |
| DASH, RTSP, DRM and video | Outside the progressive allowlist | No admission to those playback paths. | Outside this stage |

AAC HE profiles are established by independent FFprobe inspection of the original encoded fixtures. The ADTS headers describe the AAC-LC core. Media3 1.11.1 builds the track configuration from that core and reports `mp4a.40.2`, which is insufficient to identify SBR or PS from an observed track label alone. The Android UI intentionally displays `AAC`. The app reports an actual bitrate only from an available input Format average. The ICY bitrate and Radio Browser records remain separate hints.

Media3 documents API 27 as the general availability floor for the platform decoder used by its core FLAC extractor. This app still targets minSdk 24 and rejects an audio-only track group when Media3 finds no supported track. Only the listed profiles, sample rates and channel combinations were measured. An API 37 x86_64 result does not demonstrate physical ARM, vendor codecs or older Android compatibility. [Media3 progressive formats](https://developer.android.com/media/media3/exoplayer/progressive) · [Android platform formats](https://developer.android.com/media/platform/supported-formats)

## Fixture provenance

All six new fixtures are synthesized test-only audio and distributed with this GPL-3.0-only project. No broadcast audio or third-party source recording was copied. The existing MP3 and AAC-LC fixtures remain in use. The project already had FFmpeg and FFprobe build `N-124279-g0f6ba39122` installed for audit tooling. FFmpeg synthesized the separate Ogg and FLAC frames. No FFmpeg binary or codec extension ships with TuneScape. The platform AAC encoder created the HE fixtures from two original mathematical tones. FFprobe independently reported HE-AAC and HE-AACv2 at 44,100 Hz with two channels. The exact encoder setup is in [SyntheticAacFixtures.kt](../../../app/src/androidTest/java/io/github/grzesiekkedzior/tunescape/playback/SyntheticAacFixtures.kt). [AOSP AAC encoder](https://android.googlesource.com/platform/frameworks/av/+/refs/heads/main/media/codec2/components/aac/C2SoftAacEnc.cpp)

```powershell
$root = 'app/src/androidTest/assets/progressive'
ffmpeg -v error -f lavfi -i 'sine=frequency=523.25:sample_rate=48000:duration=5' -ac 2 -map_metadata -1 -fflags +bitexact -c:a libvorbis -q:a 2 -serial_offset 7 "$root/vorbis.ogg"
ffmpeg -v error -f lavfi -i 'sine=frequency=523.25:sample_rate=48000:duration=5' -ac 2 -map_metadata -1 -fflags +bitexact -c:a libopus -b:a 40k -vbr off "$root/opus.ogg"
ffmpeg -v error -f lavfi -i 'sine=frequency=523.25:sample_rate=48000:duration=5' -ac 2 -map_metadata -1 -fflags +bitexact -c:a flac -sample_fmt s16 "$root/native.flac"
ffmpeg -v error -f lavfi -i 'sine=frequency=523.25:sample_rate=48000:duration=5' -ac 2 -map_metadata -1 -fflags +bitexact -c:a flac -sample_fmt s16 -f ogg "$root/flac.ogg"
ffprobe -v error -show_entries stream=codec_name,profile,sample_rate,channels:format=format_name -of compact=p=0 "$root/he-v2.aac"
```

Run the `SyntheticAac` instrumentation mode on the isolated API 37 AVD to produce `he-v1.aac` and `he-v2.aac` in the test target's `cache/synthetic-aac`. Pull only these original generated bytes with `adb exec-out run-as <app> cat cache/synthetic-aac/<file>`, redirecting the binary stream without a text conversion.
