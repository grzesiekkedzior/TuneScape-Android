# Last Signal asset provenance

The owner-approved [Last Signal visual reference](../../references/13-Theme-Last-Signal.png)
is documentation evidence. Its SHA-256 is
`0204a6b161bb6e9763c2856f81adcd4c7e2e9774f0a00f28abbd898d3ff13d14`.
The original illustration and Kotlin drawing sources were created for TuneScape.

## Asset inventory

| Asset | Creation / origin | Dimensions / size | SHA-256 |
|---|---|---|---|
| [radio-receiver-original.png](radio-receiver-original.png) | Original output of OpenAI ImageGen during Stage 1I.2D.4, retained as source | 1254 × 1254, 2,463,726 bytes | `03f6d08bf92130331ebf1f382c1af61ddaae33ebd9b943ba10e615c09c1f318e` |
| [last_signal_radio.webp](../../../../app/src/main/res/drawable-nodpi/last_signal_radio.webp) | ImageMagick resize to 512 × 512, strip metadata, WebP quality 88 | 512 × 512, 58,518 bytes | `524a16222c122c554a34aef661fa64e57893d5fcba1387850715e8f3121ab6f8` |
| [black_ops_one.ttf](../../../../app/src/main/res/font/black_ops_one.ttf) | Google Fonts Black Ops One Regular v1.003, unmodified | 75,224 bytes | `838f00508ccefff4a6bbdb3c1c6899a77c7e225b72d9609584ba807026a3c538` |
| [OFL.txt](../../../../app/src/main/assets/licenses/black-ops-one/OFL.txt) | Original pinned distribution notice | 4,399 bytes | `8af83da84dd4299842f871285a88049352ab301ffa1f233d2595b29506158635` |
| [FONTLOG.txt](../../../../app/src/main/assets/licenses/black-ops-one/FONTLOG.txt) | Original pinned distribution acknowledgement and changelog | 2,009 bytes | `67c8d65ac380e80470a10f12435c102c59a86baf352ba68d75f1c1c854006e90` |
| [METADATA.pb](../../../../app/src/main/assets/licenses/black-ops-one/METADATA.pb) | Original pinned distribution metadata | 486 bytes | `9d8357f95607b761dc996ecf8a95e21290cddcd5744b64273893d88770a7b13d` |

The editable [LastSignalTheme.kt](../../../../app/src/main/java/io/github/grzesiekkedzior/tunescape/ui/theme/LastSignalTheme.kt)
contains original icon paths on a 24-unit grid, a deterministic metal drawing and the signal meter.
Its SHA-256 is `1aac998d1d264dd09b41281593c91ab108506d9ed2cc32fb4d7d660bb24daa28`.
The accompanying [ThemeAndroidTest.kt](../../../../app/src/androidTest/java/io/github/grzesiekkedzior/tunescape/playback/ThemeAndroidTest.kt)
draws the original controlled broadcast-tower artwork using native drawing primitives.
Its SHA-256 is `8dde96ca0128c7f353f37e6a87452cb177ec10425dee8485bf1bef6d7bedd7aa`.
Project-owned original source and graphics are distributed under the
project's GPL-3.0-only terms. No source pixels were copied from the approved reference or a game.
The generated illustration's provenance is recorded here without a claim of comprehensive
trademark clearance or third-party rights determination.

## Illustration generation

Generated using OpenAI ImageGen with the following prompt. The selected original output
was resized only for the Android resource. It depicts an unbranded fictional receiver and
bunker and is used in the expanded artwork area when the genuine logo is absent and artwork is enabled.

> Use case: stylized-concept. Asset type: original square artwork for an Android internet-radio
> Now Playing fallback tile. Create one original cinematic photorealistic 1:1 illustration of a
> rugged 1950s-inspired portable analog emergency radio receiver in a dim underground radio workroom.
> The receiver stands prominently on a scratched oxidized steel workbench, front view with slight
> three-quarter angle. A dented military-olive metal casing with restrained rust, horizontal dark
> speaker slats, two large knurled bakelite knobs, a single softly illuminated amber analog dial
> window with simple ticks rather than legible numbers, metal carry handle and thin telescoping aerial.
> Behind it worn charcoal concrete bunker walls, subdued wiring, one warm caged industrial bulb at left,
> indistinct equipment in shadow. Warm earthy olive, charcoal, weathered copper and sand, with amber
> highlights. Rich realistic material details and readable silhouette at 220 dp, restrained dark cinematic light.
> Center the complete radio inside the square with comfortable edge margins, no important subject cropped.
> Original design. No app UI, no frame, no logos, no labels, no lettering, no characters, no weapons,
> no trademarks, no recognizable commercial radio model, no copyrighted game design or interface.
> The approved visual direction is aged military electronics and underground communications,
> but the object and scene should be original.

## Font license resolution

The 2022 v1.004 distribution identified during Stage 1I.2D.1 contains the unrelated PinyonScript
copyright metadata. The complete historical distribution in Google Fonts revision
`35b26b31773a8ca372d6430899d705822e021699` (2017-08-07) supplies v1.003 with matching
Sorkin Type Co authorship in both its actual TTF name table and distribution metadata.
The historical OFL text credits Sorkin Type Co (2011), reserving “Black Ops”, while the TTF's
copyright field and metadata credit the same owner (2011–2012) and reserve both “Black Ops”
and “Black Ops One”. All original records are preserved together, the font is byte-for-byte
unchanged and the newer disputed binary is excluded. Name table ID 13 identifies OFL 1.1;
the font's Unicode cmap contains all 18 Polish upper/lowercase accented characters.
Android supplies fallback for unsupported scripts. No resource is downloaded at runtime.

- [Pinned font distribution](https://github.com/google/fonts/tree/35b26b31773a8ca372d6430899d705822e021699/ofl/blackopsone)
- [Exact immutable font download](https://raw.githubusercontent.com/google/fonts/35b26b31773a8ca372d6430899d705822e021699/ofl/blackopsone/BlackOpsOne-Regular.ttf)
- [SIL OFL guidance for bundling fonts, FAQ 1.20](https://openfontlicense.org/ofl-faq/)

The font retains OFL 1.1 and is bundled with the application and its full license and attribution.

## Runtime storage and memory

The fallback resource is a single 512 × 512 WebP. Its maximum decoded ARGB_8888 pixel storage
is 1,048,576 bytes plus bitmap bookkeeping. It is decoded on Dispatchers.IO when first needed
and reused, without network, additional artwork-cache entries, or decoding in station rows.
Native texture geometry is prepared by Compose's drawing cache, shared across repeated surfaces
by a bounded 12-size cache per treatment. Each prepared geometry has at most 460 grain marks,
55 edge segments, 55 patina marks, one bevel, a maximum of four fixed rivets, and optional three header marks.
The texture has no bitmap dimensions or bitmap storage. It uses no animated noise or bitmap
allocation per frame. The font has one resource, loaded through Compose's asynchronous local-font
strategy; no downloadable font provider is installed.
