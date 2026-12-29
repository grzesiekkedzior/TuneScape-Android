# Regression coverage

## Command and lifecycle scenarios

| Scenario | Evidence |
| --- | --- |
| Play A → B → A | `aToBToAIgnoresOldPreparationErrorsAndMetadata`, `realMedia3SwitchAToBToAKeepsOnlyNewMetadataAndRenderEvents` and the 100-replacement virtual workload |
| Rapid repeated Play | 100 duplicate Play commands with a single attempt and watchdog |
| Stop during DNS | `stopDuringDnsInvalidatesThePendingAnswerBeforeDialing`; DNS timeout also tested with explicit resolver interruption |
| Stop during checked TCP connect | `cancelDuringCheckedTcpConnectClosesThePendingSocket` holds one checked socket entry point until canceled. The injected socket verifies the configured connect deadline. A real network black-hole timeout remains unverified. |
| Stop during headers or TLS | `stopDuringPreparationCancelsHeadersAndClearsSelection`, `systemStopDuringConnectingCancelsThePendingResponse`, `stopClosesTheSocketDuringTlsNegotiation` and `boundsHeaderWaitAndCancelsPendingCallWithoutFurtherConnections` |
| Stop during buffering | `systemStopDuringBufferingClosesTheStartedCall` uses the real service, a delayed controlled response body and the system media-key path |
| Pause during connection, Pause → Resume, repeated cycles | Existing `pauseDuringConnectionAndPlaybackDisconnectsAndResumeCreatesFreshGeneration`, the 100-cycle virtual workload, and the live controller's fresh connection test |
| Stop then Play and redundant Stop | Existing queue/generation regression and the deterministic `stoppingWhileRetryWaitsRejectsTheTimerAndLateTitle` |
| Replace while retry waits and stale retry callbacks | `replacingAStationDuringRetryCannotReopenThePreviousSelection` invokes the retired timer after station replacement |
| Stop while ICY arrives | Stale generation tests deliver a late title after Stop or replacement and check that it cannot restore a previous station |
| Competing app and system orders | Real system Stop reaches the controlled service during app-selected startup. The deterministic timeout tests exercise ordering against queued Resume and repeated Pause. Simultaneous events with uncontrolled operating-system scheduling remain unverified. |
| Release during active operation | Existing `releaseClosesTheStreamAndRejectsFuturePlay` verifies active-call termination, and queue tests cover post-release generations |
| Controller lifecycle during startup, playback and pause | Pending cancel, repeated bind/unbind, two connected readers, retained historical snapshot on close, Activity recreation while buffering and playing, paused attachment and the long pause deadline. Actual service connection failure and independent remote disconnection on service termination remain unverified. |

## Security, service and transport

| Scenario | Evidence |
| --- | --- |
| Private service and external caller | Independent Android shell UID calls the explicit component and Android rejects it as unexported. App and system-control tests exercise permitted cases. A separate third-party controller APK is outside the executed coverage. |
| Station payload bounds | Same-app controller tests omit an ID, give a field the wrong documented type and exceed each string limit. Each receives `ERROR_BAD_VALUE` with zero controlled network calls. |
| Unapproved commands | Stage 1D.3 checks unsupported custom actions and denied item mutation and seek availability. It exercises ordinary media item and prepare requests against the restricted controller to confirm that they cannot start playback. |
| URI handling and metadata bounds | `MediaItem` carries display identity with an empty source URI. The private snapshot protocol serializes observed playback data without an endpoint field. Android observes no media URI in platform notification metadata. The existing generation regression checks a 300-code-point ICY title is capped at 256 and verifies removal of control and bidi formatting characters. The protocol rejects unknown-phase extras instead of converting them to Idle. |
| Destination and downgrade policy | The existing suite covers private and loopback addresses, changed DNS answers, route checks before dialing, invalid redirect destinations, HTTPS downgrade, bounded redirect hops and TLS hostname/trust failures. |
| HTTP/S transport and supported media | The existing four renderer cases decode progressive MP3 and AAC-LC on nonstandard ports. ICY tests cover bounded Unicode and late metadata. |
| Reconnect and clocks | The deterministic scheduler covers 1/2/4-second delays, exhaustion after three retries, stable reset at 60 seconds, canceled timers, 429, short and disallowed 503 waits, and bounded header and preparation timeout behavior. The socket and DNS probes use separate controlled boundaries. |
| Foreground service | Tests observe promotion during buffering, activity removal during active playback, demotion on pause and cleanup on Stop. The bound-controller pause test checks that the notification disappears at retention expiry and an ordinary Resume cannot restart it. Foreground-start denial and cold-starting a controller in an Android-restricted background context remain unverified explicitly. |
| Audio focus and media keys | Virtual events cover transient loss, recovery, change of suppression reason without extending the deadline and permanent loss. API 37 shell media-key Pause, Play, Play/Pause toggle and Stop exercise actual Android dispatch. Independent OS ducking, becoming-noisy intent delivery and physical controls were outside the emulator measurements. |
| Process life and stress | Independent Android instrumentation reports the requested phase before a host-initiated same-UID process kill. See the measured process and continuous playback results in the stage report. Virtual workloads count 100 cycles and 100 replacements. API 37 also runs 50 binding and 50 pending-cancellation iterations. |

The host opt-in probe executions and inner workload iterations are separate from the JUnit and `connectedDebugAndroidTest` case counts.
