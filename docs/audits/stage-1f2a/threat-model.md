# Station artwork threat model

The station record, favicon URL, DNS answers, redirects, HTTP headers and image bytes cross separate trust boundaries. Artwork hosts can observe the device's public IP and the requested path and query.

| Threat | Control |
| --- | --- |
| Unsafe authority, credentials, private or special-purpose destinations, local names, DNS rebinding | Check the original URL using the stream URL policy, require HTTPS and validate every DNS answer with the audited public-address policy. The direct socket validates the resolved address again at connection time. |
| Redirects, proxy routing and TLS failures | Follow at most three validated redirects within one deadline. Use direct routes, HTTP/1.1 and standard TLS trust and hostname verification. |
| Tracking and cross-feature leakage | Request only visible Popular artwork. Use an isolated client with no cookies, credentials, Referer, reporting or raw URL logs. Treat artwork failure as optional presentation state. |
| Oversized, malformed or active content | Bound decoded HTTP bytes, check raster framing and format, inspect dimensions before bitmap allocation and downsample. Reject active formats, animation and unrecognized content. |
| Decoder defects | Limit accepted formats and dimensions and use the Android platform decoder. Platform decoder security depends on OS updates, particularly on older supported devices. |
| Request, memory and disk exhaustion | Bound active and queued work, deduplicate active consumers, cancel work as rows leave, cap memory and disk caches, and expire failures. |
| Cache poisoning, corruption and traversal | Key by a digest of validated URL, version and variant. Store bounded transformed PNG data in the app cache with atomic replacement, validation and expiry. Treat file contents as disposable. |
