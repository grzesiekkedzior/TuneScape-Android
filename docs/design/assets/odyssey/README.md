# Odyssey local assets

## Original illustration

The approved visual reference is [12-Theme-Odyssey.png](../../references/12-Theme-Odyssey.png),
SHA-256 `4de7166b01ce134bcfff0db83556d41b61c7cafe1119c6cfb5e3a9e2f1c3c34b`.
It is a design reference only. The receiver is newly generated for this project using OpenAI
ImageGen. The generation brief requested an original spherical space communications receiver
with an ivory and cold-blue enclosure, radio grille, icy cyan indicators, orbit, cratered moon
and stars in a vintage science-fiction editorial style. It explicitly excluded recognizable
commercial equipment, letters, labels, logos, brands, characters and franchise designs.
No film or game images were supplied. The project distributes its original illustration
and native icon definitions under GPL-3.0-only. This is not a comprehensive trademark clearance.

| Asset | Dimensions / bytes | SHA-256 |
|---|---:|---|
| [Original PNG](space-receiver-original.png) | 1254 × 1254 / 2,854,372 | `0796fc8b056d7af26773ccc830c941178a178c09a57d0c284eb7c3651a4e0a69` |
| [Runtime WebP](../../../../app/src/main/res/drawable-nodpi/odyssey_receiver.webp) | 512 × 512 / 46,886 | `ef50dde601a3804c8fd3d0f648941923c9b2d7172d885d77acf99eb66e21f150` |

The unchanged generated square was preserved as source. ImageMagick
resized it to 512 × 512 and removed metadata, then encoded WebP at quality 88. No external
source image was combined with it. The runtime resource uses at most 1,048,576 bytes of
ARGB_8888 pixel storage, plus bitmap bookkeeping. The image is lazily decoded on
`Dispatchers.IO` and cached once for the process. It is not decoded for station rows.
Genuine station artwork takes precedence, and disabling artwork retains initials.

## Orbitron typography

The official [upstream pinned revision](https://github.com/googlefonts/orbitron-vf/tree/f16482824e0ce4d008dee59b9b632e9ce9663359)
matches the source revision identified by the Google Fonts distribution metadata. We use the
unchanged static `fonts/ttf/Orbitron-Medium.ttf` and `fonts/ttf/Orbitron-Bold.ttf`, version
2.001, designer Matt McInerney. The font name table includes the 2018 Orbitron Project
Authors copyright, Reserved Font Name Orbitron and OFL 1.1 notice. The original OFL,
authors and contributors files are packaged alongside the fonts. No remote font provider,
font dependency, modified font binary or variable-font platform API is required.

| File | Bytes | SHA-256 |
|---|---:|---|
| `res/font/orbitron_bold.ttf` | 37,648 | `d2cb79f9a755ef945bc53372090bbbd1913a22e7dada744842c7c68c76c47be9` |
| `res/font/orbitron_medium.ttf` | 38,336 | `bc96ab93d786e3417b92285b96cdfe40a3de263930ee99eebfd4e19a756df8d2` |
| `assets/licenses/orbitron/OFL.txt` | 4,426 | `ab609b0e110d622435ff337cdf233288556e011bbf9bd0550be98846c0630819` |
| `assets/licenses/orbitron/AUTHORS.txt` | 285 | `6555f7c6adf0768c5901a808a8c701a1a4ffa358173ed7d3577baa812235599e` |
| `assets/licenses/orbitron/CONTRIBUTORS.txt` | 503 | `409fc35a00f23fb7fc2d215ea3bbe1c0581288ec179c0d68c95eeb926cd9527c` |

The two inspected Unicode cmap tables cover 207 codepoints including ASCII display
letters and digits. Among the 18 Polish accented upper/lowercase characters, both contain
U+00D3 and U+00F3 (Ó and ó). Other Polish accents and scripts such as Japanese use the
Android system glyph fallback. Station names retain their original Unicode text and case.
Long metadata uses platform sans-serif. Android system font scaling remains active.

## Editable icon source

The original 24-unit paths and waveform drawing are in
[`OdysseyTheme.kt`](../../../../app/src/main/java/io/github/grzesiekkedzior/tunescape/ui/theme/OdysseyTheme.kt).
The paths were authored for this project and are reused through the existing native Compose
icon renderer. The reference screenshot is never embedded in the application.
