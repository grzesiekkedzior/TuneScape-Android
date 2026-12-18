# Stage 1I.2C — Mini Player enhancement and discoverability

The starting point is `0bb1517` on `feature/architecture-foundation`, with 290 JVM cases, 166 regular Android cases and 14 Android opt-ins in the accepted technical baseline. The owner supplied the [Mini Player reference](../design/references/10-Mini-Player-Enhanced.png) in the working tree. It guides the Mini Player layout. [Stage 1I.2B](STAGE-1I.2B.md) · [Stage 1I.4A.3](STAGE-1I.4A.3.md)

The native panel uses the existing type styles, a theme surface and an outline. Its top line has the visible Now Playing title and an upward chevron. The existing artwork or initials, station name, playback details, Play/Pause and Stop appear on the next line. A 14 dp waveform spans the panel beneath them and uses the active theme's accent. The panel occupies its own space between the weighted screen content and the existing bottom navigation.

At narrow widths and large font scales the transport buttons move to a separate, right-aligned row. The station name and live metadata retain their full accessibility text and the retry reason can use four visible text lines. The full Now Playing view exposes the complete details. The station list remains independently scrollable.

The panel exposes one labelled expansion action for accessibility. Touches on the header, chevron, artwork, station information and waveform use that same action. Independent Compose buttons handle playback transport. The existing navigation owner, Back behavior, station row gesture policy and full Now Playing layout are preserved.

The Mini Player waveform reuses the visible, focused, resumed, interactive and unlocked conditions and the system animation duration setting from the full-player indicator. Mini Player motion requires confirmed active playback. A paced coroutine updates only draw-phase state and stops when the playback or lifecycle condition becomes false, or when the panel leaves composition. Static bars remain during inactive states. The decorative waveform requires no audio input or permission.

## Native visual evidence

- [Playing](../audits/stage-1i2c/screenshots/01-playing.png) and [paused](../audits/stage-1i2c/screenshots/02-paused.png).
- [Long station name and metadata at 165% font scale](../audits/stage-1i2c/screenshots/03-long-metadata-large-font.png), [initials](../audits/stage-1i2c/screenshots/04-initials.png) and [buffering](../audits/stage-1i2c/screenshots/05-buffering.png).
- [Ivory theme](../audits/stage-1i2c/screenshots/06-ivory.png) and [retry failure with DNS reason](../audits/stage-1i2c/screenshots/07-error.png).

The seven captures were produced by the native Android test fixture on an API 37 emulator. The panel follows the approved reference's hierarchy and spacing using the app's existing dimensions, station artwork, typography and theme colors. At the narrow large-font viewport the metadata is ellipsized visually and the transport remains available. The final retry reason is fully visible in the error capture. The deterministic theme test checks the actual waveform accent pixels for all eight theme choices, including both effective System appearances.

## Validation and technical verdict

Implementation and case-level regression verification are complete. Clean offline and online builds succeeded, including Debug, JVM, Lint, R8, unsigned Release APK and AAB. All 290 baseline JVM cases passed in both runs. The 183 Android cases contain all 166 baseline regular cases, three new regular cases and 14 opt-ins. All 169 regular cases passed on the final Debug artifact, with 14 expected opt-in skips. The full connected invocation was interrupted after a pagination assertion failure and a stalled HTTPS cancellation case. Both cases and the remaining tests passed in separate runs. The separately executed public catalog observation returned HTTP 200.

The resolved dependency graphs and manifests are unchanged, package entry and license checks passed, and no new permissions are present. The Debug APK size stayed at 17,089,128 bytes. Release APK size increased by 16,384 bytes to 4,398,565 and AAB size by 3,629 bytes to 7,489,815.

The controlled scrolling probe completed every gesture in both interaction modes. Frame-duration percentiles were close to the previous baseline, with the largest p95 increase approximately 1.5 ms. The active animation increased measured process CPU by about 46% in Play button only mode and 25% in Whole row mode. Whole-row vertical scrolling jank increased by 5.01 percentage points and PSS rose by 4.3–5.5 MiB. Settled paused, stopped, background and screen-off samples recorded zero frames. The results are limited to the API 37 software-rendered emulator and warrant physical-device performance evaluation. Long metadata remains accessible in full Now Playing and to accessibility services. Owner usability and visual approval remain pending.

No changes to Git history have been made. Stage 1I.2D awaits owner approval.

## Waveform lifecycle correction after physical-device review

The owner reported a frozen Mini Player waveform after wake and unlock during continuous audio playback. The common waveform implementation cached screen availability when its broadcast receiver read the power and keyguard state. A read performed before the keyguard finished dismissing could leave the cached value false even after the Activity resumed and regained window focus. Neither lifecycle nor focus previously initiated a fresh read of that value. Both waveform components used this gate.

The shared gate now observes screen changes only while playback is active and the Activity is resumed and focused. Each eligible entry starts with a fresh query. If the screen is interactive and the keyguard still reports locked, the coroutine waits in 100 ms intervals until unlock or screen-off. Cancellation on lost eligibility or composition disposal removes the receiver and ends the wait. The animation duration observer and single phase coroutine retain their cancellation behavior. Drawing, theme colors, panel proportions and timing are preserved.

The deterministic JVM regression checks a delayed unlock with no second notification, screen-off during the wait, and cancellation of the pending unlock check. The new Android scenario uses controlled real audio output and samples both waveforms through repeated wake/unlock, Pause, Resume, Home, Activity recreation, Stop and a new station selection. See the [lifecycle audit](../audits/stage-1i2c/README.md#post-review-waveform-lifecycle-correction) for validation results.

Clean offline and online validations passed with 293 JVM cases. The full connected regression passed with 170 regular Android cases and 14 expected opt-ins skipped. The explicit swipe-keyguard comparison reproduced the frozen waveform on the old APK after confirmed unlock and foreground focus while audio remained active. The corrected APK passed the same test twice, including all five verified locked-to-unlocked transitions. The physical-device recheck remains pending. The change uses existing dependencies and permissions, and preserves the approved design.

See the [implementation and validation audit](../audits/stage-1i2c/README.md).
