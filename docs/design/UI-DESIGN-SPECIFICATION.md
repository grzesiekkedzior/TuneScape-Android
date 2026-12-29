# TuneScape Android UI design specification

The project owner approved **Modern Dark + Compact Professional** and the prototype reference set below. The native Stage 1F.1 screenshots require separate owner review. Future significant departures from this layout, palette, typography, information density, icons or navigation require explicit owner approval. Adaptations for accessibility, system insets and viewport size are part of the design contract.

## Approved references

The PNGs illustrate a 365 × 730 viewport. App content below the status area and above the Android navigation region is native Compose. The clock, indicators, phone outline and corners in the source PNGs describe the prototype frame. Android supplies system chrome.

| Reference | Content |
| --- | --- |
| [01](references/01-Discover-Popular.png) | Popular stations, selected row, Mini Player, bottom navigation |
| [02](references/02-Genres.png), [02b](references/02b-Genres-Scrolled.png) | Two-column genre grid above and below the fold |
| [03](references/03-Jazz-Subgenres.png) | Genre stations and wrapping Jazz filters |
| [04](references/04-Now-Playing.png) | Now Playing, codec and country metadata, tags and transport actions |
| [05](references/05-Countries.png) | Country list and local flags |
| [06](references/06-All-Tags.png) | Searchable tag list |
| [07](references/07-Favorites.png) | Favorites with count and shared row design |
| [08](references/08-Settings.png) | Compact settings and informational values |
| [09](references/09-Search-Results.png) | Search results inside Discover |

## Color and interaction tokens

The table below records the historical Modern Dark palette through Stage 1H. Stage 1I.1 adopts the owner-approved desktop palettes at the same theme boundary while preserving Compact Professional geometry. Dark remains the default. System resolves light or dark from Android's appearance. [Production palettes and accessibility mapping](../audits/stage-1i1/theme-mapping.md)

| Role | Color | Role | Color |
| --- | --- | --- | --- |
| Background | `#15181F` | Elevated surface | `#242932` |
| Primary accent | `#8CB7FF` | Primary text | `#EEF1F7` |
| Active station surface | `#202F46` | Secondary text | `#929BAA` |
| Inactive navigation | `#9DA6B6` | Surface divider | `#252A33` |
| Navigation divider | `#303541` | Inactive chip | `#272C35` |
| Active chip | `#294B7B` | Active chip text | `#B9D5FF` |
| Mini Player | `#28374D` | Mini Player secondary text | `#A7B9D2` |

Material 3 follows the same semantic roles as the app. Use a restrained surface hierarchy with a single-pixel-equivalent dp divider, selection fills and no tonal-elevation overlays. Use a 2 dp accent or high-contrast focus outline on compact controls. Disabled icons use subdued theme ink and expose disabled semantics. Keep the system font and use the bundled palettes.

## Typography and dimensions

| Element | Implementation target |
| --- | --- |
| Wordmark and section headers | 25 sp bold with the Scape segment in accent. Section headings are 18 sp semibold. Secondary destination headings are 21 sp. |
| Rows and metadata | 14 sp medium station names, 12 sp secondary information, 11 sp technical metadata. Names can use two lines. |
| Navigation, filters and settings | 11 sp navigation labels, 12 sp filter labels, 14 sp body labels |
| Margins and spacing | 16 dp screen margin, 6–8 dp compact spacing, 10 dp between genre tiles |
| Search and filters | 42 dp visual field with a 10 dp radius. Filter fills are about 33 dp high. Interactive targets are at least 48 dp. |
| Station rows | 71 dp minimum with 43 dp artwork, 9 dp artwork radius, 8 dp row radius and two 48 dp action slots |
| Country and tag rows | 57 dp and 50 dp respectively, with divider and outline chevron |
| Genre tile | 86 dp minimum, 12 dp radius, two columns at all supported widths |
| Mini Player | 57 dp minimum, 39 dp artwork, 12 dp radius |
| Now Playing | 220 dp artwork where space allows, 25 dp radius, 64 dp primary playback control |
| Persistent navigation | 66 dp minimum plus system navigation inset |

Compact list rows grow for wrapped text. Metadata ellipsizes independently and never replaces an unknown value with fabricated bitrate or codec. Horizontal content is centered at widths up to 560 dp. The list or secondary screen scrolls within the available height. Respect status, cutout, navigation and IME insets. Keep text scaling, native keyboard, selected semantics, keyboard focus and distinct playback control descriptions. Decorative artwork initials and flags do not repeat adjacent accessible text.

## Navigation and screen layouts

Discover, Favorites and Settings are the three primary destinations. Discover keeps the brand, search and Popular/Countries/Genres selector above the content. Country, genre, All Tags and individual tag results are nested destinations. Genre filters stay within their genre destination. Android Back returns to the preceding nested screen and then to Discover. Search results use the same compact station layout and search field. Favorites reuses station rows and shows the count and empty state. Settings shows the approved Appearance, Theme and About information.

Station rows align local artwork on the left, station name and normalized tags in the center, then codec and bitrate, with favorite and playback actions on the right. Use the blue-tinted active row and a playback glyph for selected context. Local initials avoid network and third-party logos.

| Genre | Color | Genre | Color |
| --- | --- | --- | --- |
| Rock | `#753E45` | Pop | `#454F7D` |
| Jazz | `#806040` | Classical | `#475F70` |
| Electronic | `#644B82` | Ambient | `#32656B` |
| Hip-Hop | `#6B6044` | Blues | `#3A567E` |
| Metal | `#57414B` | Country | `#6B624B` |
| Reggae | `#456B51` | All Tags | `#373E4C` |

Each tile uses a restrained outline glyph, a label and the subtle circular outline from the reference. The swatches remain the genre identities and blend with the current theme surface. Tile ink is contrast-aware. Rock and Jazz expose the prototype subgenre concepts. Arbitrary directory tags use their own searchable list and station destination. The production tag taxonomy and service-side query rules are separate decisions.

The Mini Player is conditional on a supplied station selection. It sits above the bar on all primary destinations, with a single station information action for opening Now Playing and separate Play/Pause and Stop controls. Now Playing places station art, live status and technical metadata above tags and a favorite action, prominent central Play/Pause and separate Stop. It represents live radio without time or queue controls.

Stage 1G binds both player surfaces to the active media session. Available live title text occupies the secondary line in the Mini Player and appears under the playback status in Now Playing. Catalog and decoder values have separate labels. The expanded station tile uses the shared artwork store's large station icon and keeps the approved initials fallback. Now Playing retains the shell and bottom navigation and replaces the Mini Player while open. Its content can scroll for short viewports, large text or long metadata. [Functional integration and verification](../stages/STAGE-1G.md)

In the stacked Now Playing layout, decorative space above artwork uses up to 36 dp of the viewport remaining after measuring the full content. The space shrinks to zero when content fills or exceeds the viewport. Station names, live titles, stream details and tags wrap in the scrollable area. The transport controls stay below it.

## Native comparison

See the [Stage 1F.1 visual evidence index](../audits/stage-1f1/README.md) for controlled fixture and production captures, accessibility adjustments and the review status.

## Owner-approved Stage 1F.2A amendment

- Discover / Popular keeps the **Popular stations** heading and removes its trailing **Top stations** label.
- Visible Popular rows can show the station's catalog-supplied logo in the existing 43 dp artwork tile. Use aspect-ratio-preserving containment, the existing 9 dp corners and the existing colored backing. Display deterministic initials until a logo is available and whenever it cannot be loaded. The artwork remains decorative for accessibility and row geometry stays fixed as it resolves.

The original screenshots retain their historical approval. See [Stage 1F.2A visual evidence](../audits/stage-1f2a/README.md).

## Stage 1I.1 appearance selector

Settings shows the effective light/dark appearance and the selected theme name in separate rows. The Theme row expands to eight accessible choices in the desktop order and collapses after selection. The new palette applies while the destination and current playback remain active. The mini and expanded players retain their existing sizes, spacing, and vertical alignment.

## Stage 1I.2A interaction refinements

Appearance is a section heading. Theme is the editable preference and shows supporting effective appearance text for System. Playback groups the station interaction selector. Station content can act as a playback target independently of the heart and the explicit playback control. The header uses a decorative waveform and Settings uses a gear drawn on the shared icon grid.

The country directory reserves a rail for the available alphabetical groups. During touch, a separate enlarged letter appears beside the rail. In portrait Now Playing, a decorative waveform can occupy spare height above anchored controls. It yields to scrollable details and compact layout. [Stage 1I.2A](../stages/STAGE-1I.2A.md)
