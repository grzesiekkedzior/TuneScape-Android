# TuneScape privacy policy

**Android 1.0.0 · Draft for owner review.** Publisher identity, private contact and effective date await confirmation.

TuneScape works without an account. The app has no advertising, tracking, analytics or automatic crash reporting. The developer receives no copy of your Favorites or listening history from the app. Broadcasters may include advertising in their programs.

## When your device goes online

Each server you contact can see your public IP address, request time, requested address and headers, which may identify the app and version. DNS providers may see hostnames. Searches and station choices can reveal personal interests. Each operator controls its own logs, retention and sharing.

* **Directory and search.** Opening Discover can automatically query the community [Radio Browser](https://www.radio-browser.info/) directory over HTTPS. Servers receive requests for station names, countries, tags, sorting and pages. Pausing while typing can send a search. Retries may reach different mirrors. A search passed in from another phone app waits for submission. A connected car or assistant can also initiate searches.
* **Artwork.** Station logos are on by default. Displaying a station can contact independent HTTPS image hosts and redirect destinations before playback. The address can identify the station. Disable artwork in Settings to prevent new downloads and use the separate cache control to remove stored images.
* **Playback.** Stream operators receive the requested URL including any parameters. Redirects, playlists and audio segments may involve other hosts. Repeated requests can reveal listening duration. Leaving the screen can keep audio playing in the background. Stop playback to end the stream.
* **Updates.** A manual check contacts GitHub's latest release API over HTTPS. The request identifies the app version. TuneScape compares versions locally without sending saved stations or searches. Automatic checks start disabled. If enabled, they run at most once per 24 hours while the app is open. Disable them in Settings and retry if saving fails. A manual request may finish after you leave.
* **External links and downloads.** Opening project, release or issue links or downloading from SourceForge can expose your IP, browser information, cookies and account activity to the sites and download mirrors. Your browser may keep a history. See the [GitHub privacy statement](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement) and [SourceForge host policy](https://slashdotmedia.com/privacy-statement/).

**Some stations use unencrypted HTTP streams.** Others on the network could read or alter requests, audio and live titles. TuneScape 1.0.0 has no protocol indicator before selection. If encryption matters to you, confirm the stream uses HTTPS with the broadcaster before listening.

## Permissions and connected devices

TuneScape uses internet access for these requests and a foreground media playback service for background listening. Android, lock screens and connected controllers may display station names, artwork and live titles. Authorized media browsers can access Favorites. Your car or assistant host processes voice input under its own policy. TuneScape receives text and requests no microphone access.

## What stays on your device

| Data | Retention and controls |
| --- | --- |
| Favorites and Recently Played | Private databases hold station details including names, stream URLs and optional logo links. Remove Favorites individually. History retains up to 50 distinct stations until replaced or cleared. Playing again can restore an entry. Both databases are excluded from standard Android backup. |
| Search results, stream buffers, live titles and sleep timer | Temporary playback and browsing state. TuneScape keeps no recording or persistent search archive. |
| Artwork | Memory and private disk cache. Images can be reused for seven days. Cleanup runs on access or maintenance, so files may remain longer. Android can evict them earlier. |
| Settings | Theme and artwork preferences persist until changed or cleared and may return through Android backup or device transfer. Update consent, last automatic attempt and skipped version are stored separately and excluded from standard backup and transfer. |

Clear app storage in Android settings or uninstall to remove local app data. Your system, backup provider, browser and external servers may retain their own records. Contact those operators for deletion requests concerning their records.

## Contact

Use [GitHub Issues](https://github.com/grzesiekkedzior/TuneScape-Android/issues) for general questions and bug reports. Issues are public. Omit personal details, listening history, tokens and private URLs.
