# Android search observations

The audited emulator is the isolated TuneScape Stage 1F.3 AVD with Android API 37 and a 1,095 × 2,190 viewport at 480 dpi. The working branch and existing project's launcher entry were used for the installed production debug APK.

## Production APK and traffic

The uninstrumented debug APK loaded Popular, returned public station rows for the test input `jazz`, displayed externally supplied station branding, and restored Popular with Clear search. The playback service was absent during the observation. The [traffic record](traffic.tsv) shows 406,991 bytes received and 13,770 bytes sent in the app UID's Popular startup window. The search window had 322,019 bytes received and 9,944 bytes sent. These counters isolate the application's UID from the test package and operating-system UIDs. The search window can include visible artwork and finishing Popular artwork. The 11,078 ms host observation includes accessibility polling and keyboard interaction and represents a visibility bound. It is not the repository duration.

The request builder accepts the station name through a query parameter on the existing endpoint and uses the existing fixed host selection. The stage does not add advertising, analytics, remote fonts, a click reporting operation, playback startup or a Google Play Services requirement. The existing EmojiCompat and Media3 privacy settings remain in force. The app transmits the normalized station name to Radio Browser. Independent artwork requests use catalog-supplied image URLs and carry no search term parameters added by the app.

On the final APK, a tap on the real soft keyboard's Search key removed input focus. The same query and visible result state survived portrait, landscape and portrait again, and the clear action restored Popular. The landscape frame is retained locally because it includes station branding.

## Public Android probe

The opt-in test used the production Activity, discovery, HTTPS transport, strict decoder, mapper and artwork store. Its test-only listener recorded the search call separately from Popular. For the controlled input `jazz`, `de1.api.radio-browser.info` returned HTTP 200 on the first attempt over TLS 1.3. The response body counter was 60,988 bytes. The repository returned 50 mapped records and six appeared in the viewport. The artwork store made five calls and decoded five images during the observed change. Clear search restored Popular.

| Public timing | Observed |
| --- | ---: |
| Input to repository start, including debounce | 418 ms |
| Repository call | 799 ms |
| Repository completion to visible results via accessibility observation | 2,313 ms |
| Input to visible results | 3,530 ms |

These are measurements from a bounded Android run. The separate host-side UI observation includes heavier accessibility polling and cannot be used as repository latency. The page size is a returned-page count and does not establish a total for the catalog.

## Controlled Android observations

The fixture reported 430 ms from input to repository start, 2,618 ms inside the controlled repository and 332 ms from its completed result to visible rows. Total observed time was 3,380 ms. The repository interval includes deliberate fixture blocking while the keyboard and inline loading screenshots were captured. The same image URL appeared in Popular and Search, producing one download and three memory hits across search, Activity recreation and return to Popular. The results list scrolled before the clear action.

The replacement and background fixture started three calls and cancelled two, with no obsolete rows visible. The JVM fixture additionally delivered one late result from a non-cooperative source after the same search term was resubmitted. The previous completion did not replace the new result. Rapid edits in the JVM timing fixture share controlled debounce gates and verify that only the valid latest request reaches the repository.

Initial screenshot runs exposed two test-driver problems. The editor's accessible description was on a separate node, and an injected hardware Enter event did not reliably represent keyboard Search. The final fixture finds the editable node by its action and uses the Android input connection to submit `IME_ACTION_SEARCH`. The app requests keyboard dismissal explicitly as part of the production event. All three screenshot cases subsequently passed.

The captures were reviewed against the approved Popular and Search Results references and the Stage 1F.2A amendment. The section title, artwork dimensions, action alignment, row typography and bottom navigation retain the established native Compose layout. The field only adds the authorized X while text is present. The fixtures show both initials and a shared test bitmap at the same row dimensions. The approved illustrated search data and Mini Player remain reference material.

## Regression context

Stage 1F.2A previously observed a playback screen-off case in Connecting and a separate failed accessibility click from Settings to Discover. Its final full run passed after rebooting the AVD and disabling system animations. The Stage 1F.3 regular suite uses the separate AVD rebooted at API 37 with four cores, a 1,095 × 2,190 viewport at 480 dpi, and all three system animation scales set to zero. The public and screenshot captures preceded this configuration. All baseline cases remain included. See the [complete attempts](regression-attempts.tsv) for their actual outcomes.

The only full Stage 1F.3 attempt passed both earlier unstable cases, with 88 regular cases successful and zero failures or errors. The four skipped tests were the earlier public artwork probe, earlier public catalog probe, the UI reference export and the opt-in public search probe. The public search probe passed separately. No existing test selectors or assertions were changed.
