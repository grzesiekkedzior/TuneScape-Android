# Android Auto compatibility and future host verification

## Available environment

The official Windows Desktop Head Unit executable is installed under the SDK's `extras/google/auto` directory. Its help output identified version 2.0, build 2022-03-30-438482292. The only ADB device available for the integration check was an API 37 phone AVD. The installed projection package reported `1.2.565520-stub` from `AndroidAutoStubPrebuilt`. Google Play required sign-in before a full host could be obtained. The owner selected deterministic protocol tests and deferred projection. No projection connection, DHU capture, physical vehicle test or Play approval is recorded.

The current version catalog selects Media3 1.11.1. The local session/common AAR class signatures and legacy action conversion were inspected. The browser callbacks, legacy binder, play-from-ID/search, typed commands and player adapter compile against these exact artifacts. The initial legacy action assertion incorrectly required Play and Pause simultaneously. Inspection of the shipped Media3 conversion showed that it publishes the currently applicable action. The corrected test requires Play while idle and Pause while playing, in both cases with Stop, selection by ID and search, and checks that seeking is unavailable.

The instrumentation clients use the target application's own identity for successful modern and platform connections. An external test-APK process with a different Linux UID verifies rejection. A same-app control can exercise the service contract without impersonating a Google package or altering the production allowlist. The production caller's release signature remains to be verified end to end on a real host. The projection protocol, recognition of the voice utterance, host display limits, rotary controls and visual error presentation require the remaining DHU pass.

## Reproducible DHU procedure

1. Use a dedicated test phone with a current full Android Auto installation, USB debugging and an approved debug build. Use a known station and at least one saved Favorite. Record the OS, host version and build SHA-256. Keep test device data separate from owner data.
2. Enable Android Auto developer mode in its settings by tapping the version and permission information ten times and confirming the developer prompt. If testing a sideloaded media APK, use the documented developer option for unknown sources on the dedicated test device only. Record and restore the initial settings.
3. Enable adding new cars. Start the head unit server from Android Auto's developer menu. Connect the unlocked test phone, confirm its serial with `adb devices`, and run `adb -s SERIAL forward tcp:5277 tcp:5277`. From the SDK's `extras/google/auto` folder, run `desktop-head-unit.exe --adb=5277`. Complete first-run prompts on the phone.
4. Verify discovery, the four root folders, empty and populated Favorites, changing Favorites on the phone, country and genre results, search, explicit station selection and no playback on browse. Repeat after activity/process cold start. Capture real DHU windows using `screenshot filename.png` in the DHU console. Include launcher visibility, each folder, Now Playing, pause and failure states.
5. Switch stations from each surface, check current metadata, artwork preference, Pause, Resume, Stop, screen off and reconnect while playing. Use the DHU microphone for spoken station names. Verify no seeking, unintended queue or second stream. Repeat using rotary mode. Check background and focus behavior, an unreachable station and a catalog outage with a reachable Favorite.
6. Quit the DHU, stop the head unit server and remove the specific forwarding rule with `adb -s SERIAL forward --remove tcp:5277`. Restore developer options and retain only reviewed evidence. Do not store account details, live stream URLs or private notification extras.

## Physical vehicle checklist before publication

- [ ] With the vehicle parked, check wired and wireless launch, reconnects, safe screen layout, large text, steering controls and OEM-specific controls.
- [ ] Verify audio routing, Bluetooth transitions, audio focus, calls, navigation announcements, Noisy events and recovery.
- [ ] Verify phone lock, background operation, orientation and theme changes, Favorite updates and Now Playing/phone synchronization.
- [ ] Check progressive and HLS playback, cellular handoff, data loss, playback failure, recovery, pause timeout and Stop.
- [ ] Check a second supported Android version, host signing history and app visibility from an approved distribution source. Review automotive quality criteria and retain owner sign-off before publication.

## Reference material

- [Phone Android Auto integration and descriptor](https://developer.android.com/training/cars/media/auto)
- [Media3 library service discovery](https://developer.android.com/media/media3/session/serve-content)
- [Official hierarchy, host limits and package validation](https://developer.android.com/training/cars/media/create-media-browser/content-hierarchy)
- [Available transport actions and voice commands](https://developer.android.com/training/cars/media/enable-playback)
- [Controller identity and platform command masks](https://developer.android.com/media/media3/session/background-playback)
- [Media3 selection callbacks and interoperability](https://developer.android.com/reference/androidx/media3/session/MediaSession.Callback)
- [Local artwork guidance](https://developer.android.com/training/cars/media/create-media-browser/media-artwork)
- [Desktop Head Unit instructions](https://developer.android.com/training/cars/testing/dhu)
- [Android Auto developer settings and cold-start scenarios](https://developer.android.com/training/cars/testing)
