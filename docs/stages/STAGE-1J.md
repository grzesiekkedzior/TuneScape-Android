# Stage 1J — Sleep Timer

The starting point is the accepted Stage 1I.2F revision on the architecture foundation branch. [Validation, native images and inventory](../audits/stage-1j/README.md) record the verification boundary.

## User contract

Settings → Playback → Sleep Timer is available even before station selection. Selecting 5, 15, 30, 45, 60 or 90 minutes only changes the draft. Start arms the timer. Replace starts a fresh interval from confirmation. Close or Back discards the draft. Cancel timer leaves the shared player alone. A running timer adds a tappable remaining-time label below the Now Playing header in both layouts. It opens the same dialog. The inactive branch emits no indicator or spacer. The Mini Player has no timer presentation.

## Ownership and ordering

The existing playback service creates one SleepTimer and retires it during service destruction. The main looper serializes timer operations, session callbacks and playback commands. The application composition root provides a same-process handle to this owner and a StateFlow projection of its deadline. The existing playback ViewModel opens the usual verified Media3 binding on demand. A request made while connecting is applied after connection. An idle timer can retain that binding while the UI owner lives. It never requests playback, foreground promotion or notification retention.

| Input | Result |
| --- | --- |
| Valid Start / Replace | Invalidate the previous delivery and publish the new elapsed-realtime deadline. |
| Unsupported interval | Reject before mutating the existing timer. |
| Station switch, pause, resume, buffering, network change | Preserve the deadline. The existing 60-second pause cleanup remains independent. |
| Cancel | Withdraw the deadline and disarm the scheduled work. |
| Phone or transport Stop | Disarm the timer, retire pending selections and use the existing engine stop. |
| Deadline reached | Clear the deadline once and execute the shared stop path. |
| Service destroyed or process lost | Discard all timer state. A subsequent service starts inactive. |

The service checks both request identity and elapsed time. A stale delivery cannot affect a replacement even if both timestamps are identical. A premature callback is rearmed. Expiration cancels the library selection and invalidates phone requests still waiting on favorite storage or a controller. The playback engine retires the stream generation, outstanding network calls, retry and watchdog work, then publishes Idle through the existing library session and phone snapshots. A later explicit Play is a new request.

## Timing and lifetime

Elapsed realtime includes suspend and ignores wall-clock adjustments. A main-looper Handler schedules the awake deadline. One inexact, non-waking ELAPSED_REALTIME listener covers the difference between uptime and elapsed time after suspend. The first valid delivery retires both registrations. Neither the alarm nor the handler can revive a destroyed service. The UI derives rounded-up minutes and seconds from the deadline while started. The countdown never controls audio.

Android can defer alarm delivery, freeze the process or suspend the CPU. Audio stops when the service can execute the deadline check. No exact deep-sleep timing guarantee is made. Active playback retains the existing foreground policy. Paused playback can lose its notification and, after unbinding, its service before the chosen deadline. Removing an inactive task follows the existing stop policy. Process death, force-stop and service destruction discard the deadline without persistence, automatic restart or resume.

## Security and rollback

Only in-process phone code configures a timer. No intent extra, broadcast receiver, public library item, custom session command, wake lock, exact-alarm permission, persistence or additional service is involved. Platform and authorized car transport share the existing session and stop policy. Projection and vehicle validation remain pending.

For rollback, record the Stage 1J file inventory and keep any subsequent edits separately. Stop active playback, close the app and restore the listed modified paths from the recorded baseline in a separate checkout. Exclude the new timer sources, resources, tests and Stage 1J documentation. Rebuild and rerun baseline verification before distributing a replacement. No database or preferences migration is required. Rollback does not restore a running timer.
