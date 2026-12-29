# SourceForge materials · TuneScape Android 1.0.0

**Draft only. Owner authorization pending.** Use the [release notes](1.0.0.md) for the Files README and GitHub release. Complete the publication fields below before use.

## Short description

Free, open-source internet radio for Android 7.0+. Discover stations with Radio Browser, save Favorites and listen in the background without an account or app ads.

## Full description

Find a station by name, explore countries and genres or pick a popular broadcast. TuneScape keeps your Favorites and the last 50 distinct stations on your device. Listen with the screen off, follow live track titles when stations provide them and set a sleep timer. Phone and tablet layouts support portrait and landscape.

TuneScape has no app advertising, tracking or registration. Broadcasts may include ads. The directory, logo hosts and stations receive network requests. Some stations use unencrypted HTTP streams. Others on the network could read or change your requests, audio and track information. Version 1.0.0 provides no protocol indicator before selection.

Install the verified APK on Android 7.0 or later. Manual checks and optional automatic checks use GitHub release information. Follow the link on the GitHub release page to download from SourceForge. Report issues through https://github.com/grzesiekkedzior/TuneScape-Android/issues.

## Proposed public Files folder

| File | Contents |
| --- | --- |
| `TuneScape-1.0.0.apk` | Existing signed universal APK, version code 1, 4,898,787 bytes. Preserve the exact bytes. |
| `TuneScape-1.0.0.apk.sha256` | ASCII, lowercase APK digest from the [production record](../audits/stage-1p.1/signing.md#production-review), two spaces, exact APK filename and newline. |
| `README.txt` | Plain-text release notes including installation, updates, HTTP disclosure and verification. Expand relative links into verified public addresses. |
| `PRIVACY.md`, `LICENSE`, `THIRD_PARTY_LICENSES.md` | Approved policy, GPLv3 text and notices with accessible referenced files and component terms. |
| `TuneScape-Android-1.0.0-source.zip` | Exact GPL-3.0-only Corresponding Source including modification inputs, scripts, build and installation instructions, changes, notices and companion sources. |

## Publication fields and checks

Use the existing TuneScape project alongside the desktop editions. Approved path: `Android/1.0.0/TuneScape-1.0.0.apk`.

[Planned APK destination](https://sourceforge.net/projects/tunescape/files/Android/1.0.0/TuneScape-1.0.0.apk/download) · APK not yet public.

Proposed Git tag `v1.0.0` and GitHub Release title **TuneScape Android 1.0.0**. Confirm the final tag format and source revision during Stage 1P.2.

* Add approved date, publisher, privacy and rights contacts, and policy URL. Verify the SourceForge folder and APK links before publication. Include the same HTTP warning beside download instructions. Keep private keys, credentials and R8 mappings private.
* Beside each binary offer, give the exact adjacent source archive URL, SHA-256, full GitHub revision permalink and paths and digests for any companion sources. Provide equivalent free access throughout distribution. Verify anonymous retrieval, mirrors, independent build and modified installation. Check the [source and rights requirements](../audits/stage-1p.1/sourceforge.md).
* Coordinate the stable GitHub release with SourceForge availability. Check tag recognition, browser redirects, source access and hash agreement before directing users to the files. A SourceForge upload alone cannot trigger the app's GitHub check.
