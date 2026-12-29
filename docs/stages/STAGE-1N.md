# Stage 1N — Update notifications

Android baseline `a3b7474`, feature/architecture-foundation, version 1.0.0 (1).
Stage 1L remains deferred. [Validation and captures](../audits/stage-1n/README.md).

## Ownership and behavior

Settings → About → Updates reads the installed BuildConfig version, shows the opt-in
switch and starts manual checks even when the switch is off. MainActivity hosts the
dialog inside the selected theme above the existing shell. UpdateCoordinator belongs
to the application process. It serializes foreground, preference, dialog and check
events on Main and exposes one StateFlow. It keeps manual work and the result through
rotation. Only the phone Activity starts the schedule. The media service, artwork,
catalog and car library have no update work.

Automatic checks default to off. A started Activity and a confirmed opt-in arm a
five-second delay. Leaving the foreground or disabling the switch cancels the job
and its OkHttp call. Navigation does not start a timer. Manual checks take precedence
and repeated taps during an outstanding manual request are ignored. A stopped
Activity cannot start a periodic worker. A foreground return can arm another check.

The existing SharedPreferences storage uses a separate private file, `tunescape_updates`,
to isolate writes from the settings worker. IO commits store the opt-in, last automatic
attempt (UTC epoch milliseconds) and one skipped numeric version. Android backup
rules apply. A failed reservation suppresses the call. A successful reservation
precedes the request, so even a failed request consumes its 24-hour allowance.
Clock rollback can defer another automatic attempt. Manual checks ignore both the
interval and the skipped version. Later leaves the skip intact. Skip version applies
to that normalized version only. The next higher release can be shown.

## Contract and trust boundary

The origin and [previous audit](../audits/stage-1i4a1/README.md) identify
`grzesiekkedzior/TuneScape-Android`. The desktop tree was unavailable locally.
The [latest release endpoint](https://docs.github.com/en/rest/releases/releases#get-the-latest-release)
returns the latest published full release. TuneScape requests
`GET https://api.github.com/repos/grzesiekkedzior/TuneScape-Android/releases/latest`
with `Accept: application/vnd.github+json`, API version `2026-03-10` and
[User-Agent](https://docs.github.com/en/rest/using-the-rest-api/getting-started-with-the-rest-api#user-agent)
`TuneScape/<installed version>`. GitHub sees the IP address and headers. No tokens,
cookies, device IDs, listening data or search terms accompany this request.

An isolated OkHttp client uses platform TLS, no redirect following or connection
retries, 5 s connect, 8 s read and 15 s call deadlines. A cancellable callback closes
the response. Only HTTP 200 and at most 512 KiB after transparent decoding are accepted.
Strict UTF-8 and streaming Gson parsing reject broken JSON, duplicate top-level
properties and trailing data. Both draft and prerelease must explicitly be false.
The tag must match an optional lowercase v followed by three unsigned decimal Int
components without leading zeroes. Comparison uses major, minor and patch in order.
Invalid, unsupported or unverifiable data yields manual failure and automatic silence.
An equal or older valid stable release yields the current-version result.

The client reads tag_name, name, body and html_url. The title is optional.
Release notes use scrollable plain text, an empty-state message and an 8,000 UTF-16
unit excerpt with an ellipsis. Remote links, markup and images remain inert.
The exact HTTPS page built from the project and validated tag must equal html_url.
Only Download dispatches that page through Android VIEW with BROWSABLE. Android
selects a capable handler. Missing or restricted handlers produce a local message.
The app performs no package transfer, installation or system notification.

## Stage 1O release gate

Live GitHub verification is deferred until the Android repository becomes public.
Verify anonymous TLS, status, headers, effective latest stable tag, exact release
page, notes, rate limits and browser handoff against the published Android release.
Recheck About source and issue links, distribution policy, opt-in and cold startup
traffic on physical hardware. Keep Stage 1O pending owner acceptance.

## Safe rollback

Preserve subsequent owner changes. Restore only the Stage 1N hunks in the files
listed in the audit against `a3b7474`. Remove the added update sources and tests
together, then rebuild and repeat the baseline checks. The old app ignores the
dedicated preferences. Turn automatic checks off before rollback to avoid restoring
the opt-in on a later upgrade. No database or version migration is required.
