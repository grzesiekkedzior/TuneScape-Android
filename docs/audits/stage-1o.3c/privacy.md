# TuneScape privacy policy

English draft for Android 1.0.0, reviewed 28 December 2026. **Pending owner confirmation of the publisher, private contact and effective date before publication.**

TuneScape lets you find and play internet radio without an account. The app keeps your listening history on your device. It sends no copy of that database to the developer. The Android app includes no advertising SDK, behavioral tracking, usage reporting or automatic crash reporting. Stations can include their own advertising. Your searches, listening choices and IP address can reveal personal interests.

## Who receives requests

Connecting to a server reveals your public IP address, the time, the requested address and request headers. These may identify TuneScape and its version. Your device's DNS provider may see host names. Network providers can observe connection timing and destinations. External operators set their own logging, retention and deletion policies.

* **Directory.** Opening the catalog can contact Radio Browser automatically over HTTPS. Different community servers may handle retries. They receive the lists, countries, tags, pages and station names you request. Pausing while typing can send a search before you press Search. A search supplied by another phone app waits for submission. A supported car or voice host can request searches. Avoid entering private information.
* **Station logos.** By default, displaying stations can fetch images over HTTPS from outside hosts, even before you play anything. A logo address can identify a station. Turn off station artwork in Settings to prevent new downloads. Existing disk files remain until you clear them or the cache removes them. Use the separate cache control to remove stored images.
* **Listening.** Playing a station sends its stream address, including any query parameters, to its operator. Redirects, playlists and audio segments can involve multiple providers. They can infer what you listen to and for how long. Some stations use **unencrypted HTTP**. Others on the network could see or change requests, audio and live titles. Stop playback to end listening. Audio can continue after you leave the screen.
* **Updates and links.** Manual checks and optional automatic checks contact the [GitHub](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement) latest release API over HTTPS with your IP and installed version. Automatic checks are disabled by default. When enabled, they run at most once per 24 hours while the app is open. Turn them off in Settings and retry any failed save. A manual check can finish after you leave. Project, issue and release links open an external handler, which may use its own account, history and cookies. You choose whether to follow them.
* **Media controls.** Android, connected media displays and authorized controllers may show the station, title and logo, including on the lock screen. Approved car clients may browse Favorites. Your assistant or car host handles voice input under its own policy. TuneScape receives text and has no microphone permission.

## Storage and deletion

* Favorites and Recently Played store station details including names, stream addresses and optional artwork links in private databases excluded from standard Android backup. Remove individual Favorites or clear History. Recently Played keeps the latest 50 distinct stations, replacing older entries. Playing again can add a station back.
* Search and catalog results are held in memory. Playback and timer state are temporary. Artwork uses memory and private disk cache. Images can be reused for up to seven days. Cleanup runs on access or maintenance, so expired files may remain longer. Android can also evict cached files.
* Preferences such as theme and artwork persist until changed or cleared. Android may back up or transfer general preferences and restore them later. Update consent, last automatic attempt and skipped version use separate storage excluded from standard backup and transfer. Old update choices are ignored after migration. Enable automatic checks again if desired.
* Clear app storage in Android settings or uninstall to remove local app data. Deletion is logical. Your system, backup provider, browser and external servers may retain their own copies or diagnostics. TuneScape cannot erase their records. Contact the relevant operator about those records.

## Contact

The project identifies [grzesiekkedzior](https://github.com/grzesiekkedzior/TuneScape-Android) as maintainer. **Owner action before publication** — supply a monitored private privacy contact, confirm the legal developer name and set the effective date. GitHub issues are public. Keep personal details out of them.
