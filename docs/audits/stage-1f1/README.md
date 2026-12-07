# Stage 1F.1 visual evidence

## Native emulator screenshots

The fixture captures use the implemented Compose shell inside a debug instrumentation Activity. The production captures use the real `MainActivity` and an empty catalog. The API 37 emulator ran at 1,095 × 2,190 px and 480 dpi for portrait captures. Android provides the status and navigation bars. The larger text fixture uses a 1.4× font scale.

[Capture dimensions and hashes](screenshots.tsv) · [Approved PNG hashes](reference-hashes.tsv)

| PNG | State |
| --- | --- |
| [01 Popular](screenshots/01-popular-fixture.png) | Populated example without a selection |
| [02 Countries](screenshots/02-countries-fixture.png) | Illustrative countries and local system flags |
| [03 Genres](screenshots/03-genres-fixture.png), [03b lower grid](screenshots/03b-genres-scrolled-fixture.png) | Approved two-column categories and scroll coverage |
| [04 Genre filters](screenshots/04-genre-filters-fixture.png) | Jazz and wrapped subgenre chips with fixture results |
| [05 All Tags](screenshots/05-all-tags-fixture.png) | Illustrative searchable tags |
| [06 Search](screenshots/06-search-fixture.png) | Example local results for jazz |
| [07 Favorites](screenshots/07-favorites-fixture.png) | One illustrative favorite |
| [08 Active Mini Player](screenshots/08-active-mini-fixture.png) | Selected example station and separate transport actions |
| [09 Now Playing](screenshots/09-now-playing-fixture.png) | Illustrative live station, tags and native controls |
| [10 Settings](screenshots/10-settings-fixture.png) | Read-only settings with an optional fixture player |
| [11 Production empty](screenshots/11-empty-production.png) | Cold start with no station or active player |
| [12 Large text](screenshots/12-large-font-fixture.png) | Fixture station rows at increased text scale |
| [13 Keyboard](screenshots/13-keyboard-production.png) | Production query field with Android IME and visible bottom navigation |
| [14 Three-button navigation](screenshots/14-three-button-production.png) | Production portrait with Android three-button system inset |
| [15 Landscape](screenshots/15-landscape-production.png) | Production landscape with centered content and a real side inset |

## Comparison against approved PNGs

The portrait UI keeps the two-tone wordmark, compact search, pill selector, two-column colored genre tiles, list proportions, selected station fill, player hierarchy and three outline-icon tabs. The real system bars replace the reference phone outline and simulated bars. The gesture inset and 48 dp action targets change the vertical fold and the spacing between some glyphs. The compact cards and lists retain their minimum visual dimensions and scroll to reveal rows beyond the fold.

Android system font metrics, flag emoji and locally drawn outline paths differ slightly from the browser reference. Labels can wrap or ellipsize at higher font scales. Wider touch regions move station and player controls slightly inward. The genre filter chips wrap with accessible hit regions. Favorites pluralizes the station count. Empty production behavior and conditional player visibility reflect the actual UI state until the catalog, favorites and playback are integrated. The approved source images are unchanged. [Design contract](../../design/UI-DESIGN-SPECIFICATION.md)

**Visual status: PENDING OWNER REVIEW.**

## Repeating the fixture capture

Build `assembleDebug` and `assembleDebugAndroidTest` and install the two APKs on the selected emulator. Use the reference portrait dimensions and density. Invoke the opt-in Android test and copy the app-private PNGs with `adb exec-out run-as`. The normal regression run skips the capture-only test.

```powershell
adb shell am instrument -w -e visualEvidence true -e class 'io.github.grzesiekkedzior.tunescape.ui.UiFoundationTest#captureReferenceCases' io.github.grzesiekkedzior.tunescape.test/io.github.grzesiekkedzior.tunescape.PlaybackTestRunner
adb shell run-as io.github.grzesiekkedzior.tunescape ls files/stage-1f1
```
