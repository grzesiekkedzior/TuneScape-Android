# TuneScape launcher artwork

The project owner supplied the original TuneScape Desktop `TuneScape.ico` for adaptation and use in the GPL-3.0-only Android project. This authorization is the source of the reuse decision. The ICO directory contains one image and no author or license record. No Desktop checkout asset or external artwork was used. The Android Settings gear, header waveform and playback activity drawing are original project code covered by the project's license.

| Property | Inspection |
|---|---|
| Input SHA-256 | `83422b41a58f1e4eb9a5f6bafbe2853a3b45538ea2d5c282228d1746353aae1c` |
| ICO entries | One 256 × 256, 32-bit PNG entry |
| Transparency | sRGBA with transparent corners and antialiased circular edges |
| Extraction | Local ImageMagick decoded the original 256 × 256 frame. No external converters or generated artwork are shipped. |

The adaptive icon uses the source coral background and the original radio artwork on separate layers. Scaling keeps the artwork in the central safe area with the original proportions. The base and round adaptive selectors use the same material under the launcher mask. The monochrome layer is a single alpha glyph derived from the source radio, with cutouts for the dark dial and controls. The five 48–192 px legacy densities preserve the original circular icon. On older Android versions the round selector aliases that same resource.

The Play candidate is a full-square 512 × 512 sRGB PNG using the original coral as a full-bleed background. The radio has its original proportions and colors. This is a 2× raster resample of the sole source entry. The current Android manifest's `@mipmap/ic_launcher` and `@mipmap/ic_launcher_round` selectors resolve to the new resources. The launcher artwork is ready for owner visual review.

AAPT2 inspection of the rebuilt Debug APK confirmed the five drawable densities, the default round alias and the two API 26 adaptive XML resources. It reported the existing `io.github.grzesiekkedzior.tunescape` package and TuneScape launch activity.

- [Extracted owner frame](owner-source-256.png)
- [Google Play candidate](google-play-512.png)
- [Home screen](../screenshots/icon-home.png) · [App drawer](../screenshots/icon-app-drawer.png) · [App information](../screenshots/icon-app-info.png)
- [Android adaptive icon guidance](https://developer.android.com/develop/ui/compose/system/icon_design_adaptive)
- [Google Play icon specifications](https://developer.android.com/distribute/google-play/resources/icon-design-specifications)
