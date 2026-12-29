# Stage 1K.1 — HLS radio compatibility

## Investigation before implementation

Clean feature/architecture-foundation at c7741ea (Stage 1K). Stage 1I.4A.2 excluded HLS.
[Stage 1I.4A.3](STAGE-1I.4A.3.md) introduced guarded audio HLS and deliberately
rejected unknown directives and video. PlaybackSourceResolver uses a bounded signature
and EXT-X tags to distinguish HLS from ordinary M3U regardless of extension, MIME or
catalog label. Redirects establish the validated base. ExoPlayerPlaybackEngine creates
an explicit HlsMediaSource inside the current service attempt.

The owner reported RTL. The archived French RTL catalog entry
042d3140-227c-4fac-9387-4903b692d5f2 returned a master with EXT-X-SESSION-DATA
(DATA-ID and VALUE), then an audio variant (mp4a.40.29, FRAME-RATE=25).
Checking manifest text alone identified two independent rejections in validateHlsText.
The unknown session tag fails first. FRAME-RATE fails the variant check even with
explicit audio-only CODECS. Both raise UnsupportedHlsFeature, mapped by TuneScapeAppShell
to playback_hls_feature_unavailable (“HLS feature not supported”). The child listed
standard media sequence, discontinuity sequence, program date and duration tags.

The existing catalog pins media3-exoplayer-hls to Media3 1.11.1. The
[accepted audit](../audits/stage-1i4a3/README.md) and [license inventory](../../THIRD_PARTY_LICENSES.md)
cover the Apache-2.0 module, ExoPlayer, Annotation and Concurrent Futures closure
under GPL-3.0-only. No graph, version, permission or attribution changes are required.

## Playback boundary

The master accepts inline session data with a nonblank DATA-ID, VALUE and optional
LANGUAGE. It ignores these values for display and refuses external metadata URIs.
A frame rate is tolerated on STREAM-INF only when every declared codec identifies
audio. Video declarations and actual video tracks still fail. Station identity and
the existing metadata policy remain authoritative. Timed titles depend on the stream
and extractor. Session data does not supply track titles.

The tested subset includes live and finite media playlists, one selected master
variant with optional alternate audio, packed ADTS AAC, audio MPEG-TS and bounded
fragmented AAC MP4 with initialization. Decoder availability varies by device.
Encryption, DRM, low-latency parts, video, subtitles and unknown directives remain
outside the supported subset. Media3 support alone cannot bypass resource limits.
The same redirect, DNS, peer, TLS, timeout, cancellation and retry rules apply to
the entire attempt. Progressive MP3/AAC and traditional M3U/PLS retain their paths.

## Automated evidence

The local live test mirrors RTL's master attributes using synthetic data and
the existing AAC tone. It tests admission, relative references after redirect,
extensionless URLs, refresh, rendered output and resume. The codec declaration
exercises routing. It does not prove HE-AAC v2 decoding on a particular device.
GuardedPlaylistAndroidTest also tests alternate renditions, broken playlists,
blocked redirects, segment retry exhaustion, a 503 followed by a fresh playlist
and advancing audio, and switching to MP3. CarLibraryAndroidTest selects through
MediaBrowser, checks that a missing segment leaves history empty, verifies a
successful selection and advances the service clock to the sleep deadline.
PlaylistPolicyTest covers mixed manifests, URI session data and ambiguous variants.
All mandatory fixtures use local responses.

Windows Gradle wrapper, two workers. Normal and offline runs succeeded for
testDebugUnitTest, lintDebug, assembleDebug, assembleDebugAndroidTest,
assembleRelease and bundleRelease. The initial JVM run passed 318/318. Subsequent
tasks reused outputs, including the offline unit test task. Lint reported zero
errors and 30 warnings. Offline releaseRuntimeClasspath confirmed ExoPlayer
1.11.1, Annotation 1.10.0 and Concurrent Futures 1.2.0 under the HLS module.

The full `connectedDebugAndroidTest` run on the API 37 phone emulator completed in
23m 24s. Of 230 cases, 209 passed, 21 skipped by assumption and zero failed.
Public RTL verification covered manifest text only. Physical audio, the car head
unit and the public playback steps below remain manual.

## Acceptance

1. In Discover search for RTL (France, AAC 64, ID above). Other optional public
   checks include Onda Cero Madrid and esRadio Madrid. Availability varies.
2. Verify audible output across several live refreshes. Compare station identity
   in Mini Player, Now Playing and notification. Pause, resume, stop and switch
   between HLS, MP3 and AAC. Repeat from Favorites and Recently Played.
3. Clear history, try a broken playlist, then a working one. Verify only the
   successful station appears. Interrupt connectivity briefly and verify recovery
   within the existing retry budget. Let the shortest sleep timer expire with
   the screen locked and check that notification playback ends.
4. On physical hardware check HE-AAC v2 decoding, speaker, headset, Bluetooth,
   focus interruptions and Wi-Fi to cellular handover. On a parked Android Auto
   head unit select the station and compare transport and timer state on the phone.
   The automated MediaBrowser case exercises the shared library service.
