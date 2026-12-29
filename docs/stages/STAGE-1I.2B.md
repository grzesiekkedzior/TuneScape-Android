# Stage 1I.2B — Station row gestures and scrolling

The stage started from the accepted Stage 1I.4A.3 commit `113e1b8` on a clean `feature/architecture-foundation` worktree. The accepted suite contains 290 JVM cases, 161 regular Android cases and 14 Android opt-ins. [Accepted playback baseline](STAGE-1I.4A.3.md)

## What changed

The original whole-row content handler consumed pointer movement on the Initial pass once a horizontal lead-in exceeded touch slop. That decision persisted through the gesture. A later vertical movement never reached the list's drag recognizer. An otherwise identical turning drag moved the list in Play button only mode and in Countries. The failure reproduced with artwork enabled and disabled.

The station content keeps its native Compose click, ripple, focus, role and accessibility action. A reusable modifier node observes touch slop. It leaves movement to the list and suppresses only the release of a swipe that the list did not claim. This also covers short or edge-bound lists. The Play and Favorites controls stay independent siblings. Selection actions and the saved default interaction mode continue to use their existing owners.

The implementation retains station identifiers and the existing lazy-list, pagination, artwork and playback paths. It changes no visual resource, row dimension, theme or dependency.

The controlled turning gesture moved the whole-row station list in 36 of 36 runs following the change, compared with zero of 36 at baseline. Straight scrolling moved in all runs. The Debug emulator data show similar straight whole-row P95 and P99 before and after the change and a higher P50. The four targeted gesture tests and the progressive and HLS playback continuity case passed. Physical-device frame pacing remains for owner acceptance.

The Android regression represents all 161 accepted regular cases and adds five. The combined Gradle run recorded one existing Now Playing UI timeout. The case passed separately on the same APKs and the case-level evidence retains both attempts. The 14 baseline Android opt-ins kept their expected skipped status in the default suite. The clean offline workflow passed. Online packaging, Lint and dependency verification passed, and the full online JVM repeat passed all 290 cases after the first invocation recorded an artwork queue test timeout.

**PASS for the reproduced gesture defect and technical validation.** Owner acceptance of physical-device scrolling and frame pacing remains open.

See the [audit](../audits/stage-1i2b/README.md) for reproduction, measurements, case results and the physical-device acceptance checklist.
