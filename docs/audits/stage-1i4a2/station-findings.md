# DNS and public playback observations

The diagnostic run on December 13, 2026 used the exact three catalog records accepted in [Stage 1I.4A.1](../stage-1i4a1/station-findings.md). Each normal public probe requested playback once and stopped at the first failure or after confirming output. The isolated Windows-host comparison supplied a fresh verified answer as an instrumented DNS input. It used the original host, TLS trust and verification, guarded socket, and stream location. It did not persist a broadcaster address or change device DNS. Numeric addresses used for this comparison are omitted from this stage's logs.

| Record | Before the DNS correction, with the expanded extractor | After the DNS correction, ordinary Android lookup |
|---|---|---|
| Onda Cero Madrid `f689bded-29d7-41f4-866d-55e0e18591db` | HTTPS 302 ×3 then 200. Recognized a 184-byte HLS playlist and terminated with `UnsupportedProtocol`. | Same terminal classification, 184 bytes, no decoder and no child request. |
| esRadio Madrid MP3 `80f3ff2f-3098-4471-b8a0-7e1bdd55ea13` | Independent Android lookup gave 24 public A records. The earlier guard returned `DnsFailure / UnusableAnswer` (Media3 2001). Comparison rendered 30 audio buffers. | 24 distinct public A answers, 16 candidates admitted. HTTP 200, `c2.android.mp3.decoder`, 30 output buffers, 204 ms player position and 1,317 ms startup. |
| esRadio Madrid AAC+ `08b873e3-b047-4239-9c21-f97827f87df7` | Independent lookup again gave 24 public A records. The earlier guard returned `DnsFailure / UnusableAnswer` (2001). Comparison reached TLS 1.3, HTTP 200 and output. | 24 distinct public A answers, 16 candidates admitted. TLS 1.3, HTTP 200, `audio/aacp`, ICY interval 1,024. `c2.android.aac.decoder`, 17 output buffers, 219 ms player position and 1,630 ms startup. |

On December 15 the resumed verification played both exact esRadio records again on `TuneScape_Stage1I4A2`. Each independent Android lookup returned 24 distinct public IPv4 answers and the guarded player admitted 16 candidates. Both requests reached HTTP 200 via ordinary Android DNS. MP3 produced 31 rendered buffers and advanced to 229 ms. AAC+ produced 17 rendered buffers and advanced to 206 ms. Measured startup times were 1,735 and 3,369 ms respectively. [Redacted traces](public-evidence.txt)

## Resolver boundary

The matched emulator image and app both call the Android system resolver. An independent `InetAddress.getAllByName` returned the complete set. The production resolver received and rejected a result at its answer-count gate before dialing. The Windows host supplied a single public address for each comparative invocation. This proves an application-specific admission issue on the observed emulator route. It does not identify the provenance of each returned address beyond the platform lookup, and it cannot reconstruct the original physical-device selection or resolver environment.

The stream owner validates every entry in an answer with at most 64 addresses, then passes at most 16 distinct addresses in the platform's order to OkHttp. A mixed answer containing a rejected address is terminal even when the rejected address falls beyond the candidates that would be dialed. An answer over 64 is rejected. Every socket candidate is validated again before connecting. Empty answers, oversized answers, unknown host, worker timeout, worker saturation, cancellation and other resolver failure are distinguished with static enums. The platform can collapse NXDOMAIN and some temporary DNS failures into `UnknownHostException`. No DNS RCODE is inferred from that exception or from its text.

Two workers remain owned by the streaming client with no waiting queue. Each attempt owns its pending lookup set. It cancels those tasks on retirement and discards stale results even if the resolver ignores interruption. The controlled cases exercise dual-stack returns, mixed sets, candidate truncation, timeout, saturation and closed-attempt rejection. The project installs no new resolver. Artwork keeps its existing 16-answer ceiling. Catalog DNS stays separate.

## AAC preparation boundary

The Stage 1I.4A.1 comparator reached HTTPS 200 and began reading the response before the preparation watchdog, with no decoder input. Media3 1.11.1's legacy first-choice MP3 extractor searched **131,076 bytes** before rejecting the controlled HE-AAC v2 payload. The current allowlist recognized the same ADTS payload in **618 bytes**. At 56 kbps, 128 KiB takes approximately 18.7 s at nominal rate excluding startup buffering and network overhead. The 12 s watchdog therefore can fire before ADTS sees a slow AAC stream. The synthetic and real comparisons identify this avoidable pre-track delay. The historical public attempt did not count the bytes delivered to the old extractor, so other server-read delays in that attempt cannot be excluded.

The current path validated DNS and socket addresses, finished TLS, received HTTP headers, unwrapped ICY, sniffed ADTS, discovered the track, selected the decoder and rendered output before the unchanged watchdog. The current HTTP response gave `icy-metaint: 1024`. The earlier host audit saw `0`; controlled zero, absent, negative and malformed intervals all rendered with expected normalization. Valid positive framing, empty metadata blocks, fragmenting the chunks and truncating oversized title text also preserved audio. No evidence makes zero itself the cause. The media source still reads through the original response and does not issue a preliminary request.

## Additional public sample

Six of seven representative records from the prior 26-entry sample rendered on API 37. The seventh stopped at redirect policy before the response body. There was no confirmed public Vorbis stream in this representative subset. The controlled Vorbis tests supply format evidence.

| Radio Browser record | Prior payload identification | Android observation |
|---|---|---|
| MANGORADIO | MP3 | 30 output, 212 ms position |
| France Culture | AAC-LC | 37 output, 207 ms position |
| CAPITAL - The UK's No.1 Hit Music Station | HE-AAC | 17 output, 211 ms position |
| RMF FM | HE-AAC v2 | 17 output, 215 ms position |
| Classic Vinyl HD Opus | Ogg Opus | 44 output, 291 ms position |
| Rondo Classic Klasu Pro | Native FLAC | 9 output, 292 ms position |
| Dance Wave! | Ogg catalog hint, unconfirmed payload | HTTP 302, then redirect policy and zero media bytes |

Server availability and MIME vary by route and time. Public labels here use the bounded host identification from A.1 plus the current Android track and output events. The physical phone was outside the tool run.
