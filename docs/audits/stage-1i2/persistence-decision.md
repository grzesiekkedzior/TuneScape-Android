# Stage 1I.2 platform preferences decision

Use the application-private `tunescape_settings` SharedPreferences file in credential-protected app storage. The only key owned by this stage is `theme_id_v1`. Its string values are `system`, `dark`, `classic`, `cyberpunk`, `nordic`, `graphite`, `ivory` and `obsidian`. IDs are independent of labels, ordering and Android appearance. Keep v1 IDs compatible across app updates. A future incompatible format should use a new key and an explicit migration. Unknown values fall back to Dark and stay untouched until an explicit selection successfully replaces the key.

`TuneScapeApplication` provides one repository for the process. Its IO worker initializes the SharedPreferences handle, reads once and serializes synchronous `commit()` calls. One write can be active and one latest selection can wait. A new selection previews immediately. A successful intermediate commit advances the rollback target while a newer preview remains visible. The final failed write restores the last confirmed appearance and exposes the error on Settings. App navigation and Activity recreation leave the worker running. Process termination can interrupt an unconfirmed save.

The repository treats only a successful `commit()` as confirmation. Android can update its in-process preference map before a failed disk write. The repository retains its own last confirmed selection and does not reload the unconfirmed framework cache. An explicit selection after a failure attempts a new commit. The platform handles its own backup-file recovery. A thrown read failure is distinguished from missing or unsupported values. When Android reports malformed XML as an empty map, the public API exposes the same result as a missing key. Startup makes no attempt to erase or repair the file. A successful explicit change updates the single owned key and preserves other values Android could read.

The existing Android backup settings apply. Standard private shared preferences are eligible for platform Auto Backup and supported device transfer, subject to the device, transport and user configuration. The application adds no synchronization or network transmission. Favorites remains in the existing no-backup directory.

`SharedPreferences` and `Context.getSharedPreferences()` are Android platform APIs. The cited platform implementation carries the Apache-2.0 notice. No platform implementation is copied or bundled with TuneScape. No new dependency, build plugin, permission, license text or notice is needed.

- [Android SharedPreferences API](https://developer.android.com/reference/android/content/SharedPreferences)
- [Android Auto Backup](https://developer.android.com/identity/data/autobackup)
- [AOSP SharedPreferences implementation and license](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/java/android/app/SharedPreferencesImpl.java)
