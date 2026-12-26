# Native UI evidence

The emulator provided 1080 × 2400 portrait and 2400 × 1080 landscape frames. Android UiAutomation captured live application windows from the debug fixture. The catalog, artwork and spoken-title metadata use the repository's controlled test inputs. See [adaptive runs](probes.txt), [portrait inventory](portrait.txt) and [the images](screenshots).

The Stage 1I.2F [reference images](../stage-1i2f/screenshots) determine the device geometry and the viewport crop. Exclude exactly 80 physical rows from the top and bottom to omit system bars. Decode each remaining rectangle to 32-bit ARGB, read rows in order and hash the pixel bytes with SHA-256. PNG metadata, compression and the system clock have no part in this comparison. The table records the two content hashes and the post-cancellation frame where available.

| Cases | Observation |
| --- | --- |
| 13 landscape palettes × empty and playing | [26 matching pairs](visual.tsv). Both system modes and the eleven explicit themes were exercised. |
| Portrait catalog, playing Mini Player and two artwork paths in Now Playing | Four matching reference pairs. The Mini Player implementation has no timer input. |
| Landscape active and canceled | The same playing fixture arms a 30-minute timer, checks the accessible indicator and transport targets, cancels and waits for indicator removal. All 13 canceled content hashes match the respective inactive captures. |
| Portrait active | The full-player route shows the same button under the header. The Mini Player remains free of timer controls. |

[Active differences](active.tsv) compare each active frame with the same fixture before arming. Coordinates are physical screen pixels with inclusive bounds. The indicator occupies a new row. The scrollable station area can change size in response. Landscape changes are confined to the player pane and the portrait transport stays below the content. The timer uses the theme foreground and technical type, a 48 dp minimum touch height and button semantics. The dialog offers a scrollable selection group with localized choices. Settings gains one playback row.

Two [large-text runs](font.txt) repeated the active compact and dual-pane checks with Android font scale 1.30 and the dark theme. The emulator started and finished at 1.0. There are 68 PNG files in the audit including 16 active-timer frames. Only the default-scale cases have matching Stage 1I.2F reference data. Native frames do not establish behavior on a vehicle display, on other OEMs or at every font scale. The full regular suite contains the existing scaled-text, adaptive, palette and transport checks. The adaptive evidence probe also accepts the sleepEvidence flag. Use adaptiveEvidence=true, adaptiveOverview=true, adaptivePalette set to a theme ID or system-dark/system-light and adaptiveViewport=phone-landscape. Use adaptiveMode=compact and adaptiveViewport=phone-portrait for the portrait player. The existing inventory probe uses the dark palette and final revision for the four portrait comparisons.

[Indicator contrast samples](indicator-contrast.tsv) cover 16 active captures. Within a 140 × 40 pixel rectangle starting at each active difference's upper-left corner, the maximum corresponding-pixel contrast against the inactive frame ranged from 9.9 to 16.45 to one. Each ratio uses sRGB linearization and the relative luminance coefficients 0.2126, 0.7152 and 0.0722 with a 0.05 offset. This samples solid timer lettering against the panel. Antialiased edge pixels have lower contrast. It is a localized check of the countdown, not a screen reader certification.

The [image index](screenshots.tsv) lists relative paths, dimensions, byte lengths and SHA-256 digests for 56 landscape and 12 portrait captures.
