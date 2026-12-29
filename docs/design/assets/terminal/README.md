# Shared terminal assets — Phosphor and Amber

## Visual authority and original local drawings

The owner-approved [11-Theme-Phosphor.png](../../references/11-Theme-Phosphor.png)
defines the common design for both terminal themes. Its SHA-256 is
`765a058286263edeffb07279b11aa545ce033d8b1a434428bf62339e72ffc2d7`.
The original design reference remains a project document.

The receiver illustration, terminal glyph paths, centered stepped trace, lower
activity bars and static scanlines were newly authored in Kotlin for this stage
with Codex assistance. The editable source is
[TerminalTheme.kt](../../../../app/src/main/java/io/github/grzesiekkedzior/tunescape/ui/theme/TerminalTheme.kt).
The source file SHA-256 is
`c3cc479a881edfe8ae1ef60b51f6131b7f53aa37ac51dd7e26317c0a2ab90e48`.
The illustration is a 300 × 240 coordinate-space drawing of a portable vintage
radio, with an angled antenna, rectangular cabinet, speaker grille, tuning
scale, three knobs, side vents and supporting feet. It uses two immutable
prepared paths and the active theme's semantic ink. The original source has
no brand marks, proprietary terminal graphics or fictional diagnostic data.
It is a local vector drawing without an image decode, network fetch, raster
allocation or additional library. The project distributes its original source
under GPL-3.0-only.

The native icon paths share the existing 24-unit icon grid. They are parsed
lazily through the shared icon renderer, and both terminal palettes use the
same geometry. The scanline treatment caches one bounded stripe path per
surface size, at most 512 stripes per path. Its black translucent ink is
shared and drawn behind text in the application and detail headers.
The initial design also covered the outer screen and Mini Player. The
controlled profiling experiment established a measurable frame-pacing
cost for those larger surfaces. The final implementation restricts the
effect to the small, static headers, leaving the scrolling and animated
surfaces clean. Station artwork and text retain their original presentation.
Waveforms use the existing draw-phase lifecycle and use native
line/rectangle primitives without creating a path in each frame.

The original reference does not supply production artwork. Genuine station
logos retain their pixels through the existing artwork renderer. The shared
terminal receiver is eligible only inside expanded Now Playing when artwork
is enabled and a genuine logo is unavailable. The small and disabled-artwork
fallbacks retain the stable station initials.

## VT323 Regular

The official [upstream pinned revision](https://github.com/phoikoi/VT323/tree/9bd4b3f69887fd960d51d07602db60a28a789145)
matches the source revision identified by the Google Fonts VT323 distribution
metadata. The unchanged upstream static
[fonts/ttf/VT323-Regular.ttf](https://github.com/phoikoi/VT323/blob/9bd4b3f69887fd960d51d07602db60a28a789145/fonts/ttf/VT323-Regular.ttf)
is version 2.000. Its actual name table identifies the VT323 Project Authors
copyright (2011), Peter Hull as designer and the SIL Open Font License 1.1.
The author's repository identifies Peter Hull and Jacques Le Bailly.
The original upstream OFL text, author file and contributor file are included
in the application packages. There is one unchanged font file for both
themes, loaded asynchronously from a local resource.

| Runtime file | Bytes | SHA-256 |
|---|---:|---|
| `res/font/vt323_regular.ttf` | 153,116 | `cf4de751ada78ceac033dbe16a687742939995b77bc2a052ae17a4957958594d` |
| `assets/licenses/vt323/OFL.txt` | 4,367 | `27d9af34210253e7ca1251fbace86c6f65b40031d6ce1a75493a1b2093631298` |
| `assets/licenses/vt323/AUTHOR.txt` | 340 | `63f1c23dbaef99fb6bf9b604f2ca18fd72be3eb6f61c78bc88b9bbf6accc99c7` |
| `assets/licenses/vt323/CONTRIBUTORS.txt` | 635 | `e40720099af56ac23ee022c95b5568c955bd25c69f317596526e696a0f53e126` |

Inspection of the exact TTF's Unicode cmap found 568 encoded codepoints,
including ASCII display letters and digits and all 18 Polish accented
upper/lowercase characters (ĄĆĘŁŃÓŚŹŻąćęłńóśźż). Android's platform glyph
fallback serves scripts outside the font cmap. Station names and descriptions
retain their original Unicode text and are subject to system font scaling.
The font and notice files are distributed byte-for-byte, with their original
OFL terms. No remote font provider or new dependency is required.
