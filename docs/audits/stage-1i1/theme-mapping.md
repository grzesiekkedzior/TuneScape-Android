# Desktop theme source and Compose mapping

Desktop reference: [TuneScape `f830258063643e1d1bcf312e8d6adceb6a3cb560`](https://github.com/grzesiekkedzior/TuneScape/tree/f830258063643e1d1bcf312e8d6adceb6a3cb560). `git ls-remote` verified this commit as the public `master` tip before extraction. SHA-256 of GitHub's pinned source ZIP: `731d059a36e4f8b98a860ad2036c46fa13749ae95fa1dd75c86826cae963bf0c`. Android began at accepted Stage 1H commit `2b3ce57c5d5903315c14956cb8764501fb66bd77` on `feature/architecture-foundation`.

## Active desktop sources

`Theme::Type` and `MainWindow` register, in order, System, Dark, Classic, Cyberpunk, Nordic, Graphite, Ivory, and Obsidian. Saved Desktop identifiers are the lowercase names. `Theme::applyTheme` loads `Controls.qss`, the selected base stylesheet and, for the four collection themes, the colorized `Collection.qss`. It appends colorized `MainWindow.qss` for all themes. This last file styles the central shell, station views, player, menus, search and status area using `Theme::shellColors`. Reading the base files alone would misidentify the live shell colors. [Desktop menu order](https://github.com/grzesiekkedzior/TuneScape/blob/f830258063643e1d1bcf312e8d6adceb6a3cb560/TuneScapeCore/src/mainwindow.cpp#L19-L46) · [Theme filenames](https://github.com/grzesiekkedzior/TuneScape/blob/f830258063643e1d1bcf312e8d6adceb6a3cb560/TuneScapeCore/include/theme.h#L12-L54) · [Desktop stylesheet composition](https://github.com/grzesiekkedzior/TuneScape/blob/f830258063643e1d1bcf312e8d6adceb6a3cb560/TuneScapeCore/src/theme.cpp#L170-L206)

| Theme | Selected base stylesheet | Source for running shell |
| --- | --- | --- |
| System | `LightTheme.qss` | Qt `QPalette` and `shellColors(System)` |
| Dark | `Combinear.qss` | `shellColors(Dark)` and `playingRowColor()` |
| Classic | `Light.qss` | `shellColors(Classic)` and `playingRowColor()` |
| Cyberpunk | `Cyberpunk.qss` | `shellColors(Cyberpunk)` and `playingRowColor()` |
| Nordic | `Nordic.qss` | `shellColors(Nordic)`, `playing` and shared collection rules |
| Graphite | `Graphite.qss` | `shellColors(Graphite)`, `playing` and shared collection rules |
| Ivory | `Ivory.qss` | `shellColors(Ivory)`, `playing` and shared collection rules |
| Obsidian | `Obsidian.qss` | `shellColors(Obsidian)`, `playing` and shared collection rules |

[Desktop shell and playing-row values](desktop-palettes.tsv) records the exact programmatic fixed palettes. [QSS inventory](desktop-qss-colors.tsv) records file, selector, line, color, alpha or palette expression where defined. In `MainWindow.qss`, lines 1–60 define shell and player surfaces, 61–122 controls and tags, 125–172 dialogs, menus and the primary transport action, and 181–309 navigation, search, stations and status. `Collection.qss` defines selected and disabled variants, menu and view states, input surfaces, and accent glyph colors. `Controls.qss` supplies shared control rules. Gradients present in legacy desktop widgets remain in the inventory. The running shell's corresponding Android surfaces follow the later solid `@...` QSS assignments. Windows-only volume, recording, tray and update controls have no Android counterparts in this stage. [Shared desktop shell](https://github.com/grzesiekkedzior/TuneScape/blob/f830258063643e1d1bcf312e8d6adceb6a3cb560/TuneScapeCore/theme/MainWindow.qss) · [Collection rules](https://github.com/grzesiekkedzior/TuneScape/blob/f830258063643e1d1bcf312e8d6adceb6a3cb560/TuneScapeCore/theme/Collection.qss)

The audit also traced programmatic assignments. `RadioList` and `Country` update `CustomColorDelegate` with `Theme::playingRowColor()`. Its playing station-card foreground is the Qt `Text` role. Ordinary row selection is `Highlight`/`HighlightedText`, and hover uses `AlternateBase`. The compact Android active row uses the playing background and source primary text. `PlayerUIController` draws the large transport glyph with `Theme::accentIcon` and both bookmark states with `Theme::panelIcon`. `MonochromeIconEngine` uses the resolved panel/menu/control/record properties, native Qt palette roles and 55% alpha for disabled custom ink. `StationDetailsDialog` uses a desktop radio glyph for missing artwork and the player artwork backing uses `@surface`. `TrayIcon` reads the platform window palette and calculates readable ink for its panel. These traces only inform role selection. [Programmatic palette](https://github.com/grzesiekkedzior/TuneScape/blob/f830258063643e1d1bcf312e8d6adceb6a3cb560/TuneScapeCore/src/theme.cpp#L20-L120) · [Playing row resolver](https://github.com/grzesiekkedzior/TuneScape/blob/f830258063643e1d1bcf312e8d6adceb6a3cb560/TuneScapeCore/src/theme.cpp#L332-L358) · [Row delegate](https://github.com/grzesiekkedzior/TuneScape/blob/f830258063643e1d1bcf312e8d6adceb6a3cb560/TuneScapeCore/src/customcolordelegate.cpp#L13-L89) · [Player glyph roles](https://github.com/grzesiekkedzior/TuneScape/blob/f830258063643e1d1bcf312e8d6adceb6a3cb560/TuneScapeCore/src/controller/PlayerUIController.cpp#L25-L98)

## Compose roles and contrast

- Application `background`, navigation and the Mini Player backing, shared raised surfaces, dividers, primary text, playing fill, and selected fills come from the corresponding desktop tokens. Search and category controls use `@surface`. Selected category and Android's active navigation item use `@selected`. `@accent` supplies the exact source accent and the primary playback circle where it passes contrast.
- Action labels and glyphs use an accent blended toward the theme's foreground only until it reaches 4.5:1 across its used surfaces. The center play control uses the least adjustment required by the 3:1 visible-control boundary. The original glyph color is retained where it reaches 4.5:1. Ivory uses black glyph ink on its original `#98744C` circle. Metadata roles retain `@muted` where readable and adjust against their actual backgrounds. Disabled glyph ink starts from the source 55% convention and achieves an internal 3:1 target. Disabled native actions remain disabled for accessibility.
- Focus uses the accessible accent or local foreground. Selected categories have a one-dp outline without affecting layout. Mobile touches use the existing Material 3 interaction ripple and the local theme ink. A desktop pointer hover color remains available as a Material surface role. Fill boundaries on decorative dividers are exempt from the text/control targets. Navigation and favorite selection also have selected semantics and distinct fill or glyph shapes. Error text adapts the source red status ink. Existing Android progress, reconnect and transient UI use semantic text, surface and Material control roles.
- Artwork tiles retain their stable station swatch identities for initials and blend 65% of the existing swatch into the desktop artwork surface. Genre tiles likewise blend 65% of the approved genre identity into the theme surface. They use the higher-contrast black or white ink, with the original 9% ring decoration in that ink. Real image content uses its existing bytes and fit settings on the theme backing.

[Per-theme semantic mapping](palette-mapping.tsv) identifies exact and derived values and sources. A read of the compiled Kotlin palette matched all 162 mapped ARGB colors. [Contrast measurements](contrast.tsv) use WCAG relative luminance and target at least 4.5:1 for ordinary text and 3:1 for relevant controls. The JVM suite independently checks actual Compose color pairs in all nine effective appearances, including genre and fallback swatches. [W3C text contrast](https://www.w3.org/WAI/WCAG22/Understanding/contrast-minimum.html) · [W3C non-text contrast](https://www.w3.org/WAI/WCAG22/Understanding/non-text-contrast.html)

## System

System follows Android's night configuration. Desktop `QPalette::Base`, `Window`, `Text` and `Highlight` are replaced by fixed Android inputs so the palette stays stable across devices and wallpapers. Light inputs are `#FFFFFF`, `#FAFAFA`, `#212121`, `#3E62BD`. Dark inputs are `#202124`, `#171717`, `#F1F3F4`, `#9BB1EF`. Like Desktop, sRGB blends are 4.5% for surface, 25% for line, 74% for muted, 7% for hover and 23% of highlight for selection. Desktop System's explicit `#3E62BD` accent and separate light/dark red status values are carried over and subject to the same contrast policy. Light and dark are effective System appearances. The selectable identities remain the eight Desktop names.

## Historical Modern Dark comparison

| Android role | Stage 1H Modern Dark | Stage 1I.1 Dark |
| --- | --- | --- |
| Background | `#15181F` | `#121722` |
| Raised surface and search | `#242932` | `#1E2534` |
| Primary text | `#EEF1F7` | `#F1F3FB` |
| Wordmark and action ink | `#8CB7FF` | `#9DA7EB` derived from `#5264DC` |
| Playing background and title | `#202F46` / `#8CB7FF` | `#343E68` / `#F1F3FB` |
| Secondary information | `#929BAA` | `#B6C0D5` |
| Inactive navigation ink | `#9DA6B6` | `#B6C0D5` |
| Navigation backing | `#15181F` | `#171D2B` with `#303960` selected item |
| Dividers | `#252A33` / `#303541` | `#343D50` |
| Category fills and selected label | `#272C35` / `#294B7B` / `#B9D5FF` | `#1E2534` / `#303960` / `#F1F3FB` |
| Mini Player and secondary line | `#28374D` / `#A7B9D2` | `#171D2B` / `#B6C0D5` |
| Play circle and glyph | `#8CB7FF` / `#14253B` | `#5264DC` / `#FFFFFF` |

The baseline references, sizing and typography remain documented in the [design specification](../../design/UI-DESIGN-SPECIFICATION.md). The [Stage 1H visual evidence](../stage-1h/README.md) contains the native Modern Dark screens, including the Studio fixture and accepted Now Playing alignment.

## License and provenance

The pinned Desktop README, root license, core license and third-party notices confirm GNU GPL v3 for the desktop project. The Desktop root and core `LICENSE` files match Android's `LICENSE` byte-for-byte. Android adapts numeric shell roles, ordering and palette behavior and supplies original Compose code under GPL-3.0-only. The audit preserves DevSec Studio's MIT notice from the legacy `Combinear.qss`. The Android Dark values originate from the later programmatic shell and playing row, with the legacy sheet included in the audit inventory for traceability. The port carries forward existing Android obligations. The desktop library stack, QSS files, artwork, icons and fonts are outside the Android deliverable. [Desktop license](https://github.com/grzesiekkedzior/TuneScape/blob/f830258063643e1d1bcf312e8d6adceb6a3cb560/LICENSE) · [Desktop attributions](https://github.com/grzesiekkedzior/TuneScape/blob/f830258063643e1d1bcf312e8d6adceb6a3cb560/THIRD_PARTY_NOTICES.md) · [Combinear MIT notice](desktop-combinear-mit.txt) · [Android license inventory](../../../THIRD_PARTY_LICENSES.md)
