# Stage 1I.2A manual verification

Use the isolated emulator for injected gestures, screen-state changes, storage fixtures and process probes. The API 37 emulator captures show the color icon on Home, in All Apps and in Android App info. On a personal phone, use a build with the installed package and signing identity to preserve app data. Owner verification on a phone remains pending.

## Emulator

| Area | Verification |
|---|---|
| Launcher | Check the TuneScape artwork on Home, in All Apps and in Android App info. Compare regular, round and themed icons where supported. |
| Countries | Tap an available letter, hold and drag both ways, then release outside the index. The badge follows the pressed letter, the index stays fixed and the list jumps without opening a country. Use the index's accessibility actions and ordinary list scrolling. |
| Settings | Appearance is a heading. Theme and Playback use separate selectors. Change both settings quickly, rotate, leave Settings and reopen the app. Check the selected values and System's effective light/dark text. |
| Row playback | Tap art, title and metadata in Popular, Search, Country, Genre, tag and Favorites lists. Tap a playing row again. Try a vertical scroll and horizontal drag. The Play control stays available in either mode and a heart only changes membership. |
| Playback wave | Open Now Playing during active playback. Pause and resume, leave the page, background the app and lock the screen. Check the static rendering with Android animator duration set to zero on the emulator. |
| Layout | Try landscape, large fonts, long ICY titles and several tags. Scroll all details, then use Pause and Stop. Verify readable text and access to controls when the available surplus shrinks. |

## Owner's phone

1. Review the icon in the launcher, app drawer and system App info. Review the themed icon if the launcher supports it.
2. Drag the Countries index in both directions. Check the enlarged letter and try a named jump with TalkBack if available.
3. Switch both Settings selectors, reopen TuneScape and confirm the selections. Try artwork taps, swipes and heart toggles in both interaction modes.
4. Open Now Playing, pause and resume, then background the app and lock the screen. Check that the animation returns when Now Playing is visible during active playback.
5. View a station with a long title in portrait and landscape with enlarged text. Scroll the details and use the anchored playback controls.

Record Android version, device model, theme, font scale and any behavior that differs from the emulator. Live stations and hardware scenarios remain part of the existing release checklist. [Historical requirements](../../stages/STAGE-1H.md#remaining-release-requirements)
