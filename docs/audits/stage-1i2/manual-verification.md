# Manual verification for Stage 1I.2

Run the controlled acceptance checks on the isolated API 37 emulator. Use the Debug APK produced by `gradlew.bat assembleDebug`. Install on a personal device only with the owner's explicit authorization. Use a normal app update to preserve data.

| Case | Expected result |
|---|---|
| Open Settings on a fresh isolated install | Theme and Appearance show Dark. No radio playback starts. |
| Select each of the eight choices | The whole app uses the chosen palette. Theme displays the choice and the expanded radio option is selected. |
| Select Nordic, go to Favorites, return to Settings, rotate, and background the app | Nordic remains selected. Any admitted save can finish after leaving Settings. |
| Open the app after force-stop, ordinary restart and a compatible APK update | The last confirmed theme is restored. Catalog failure does not prevent Settings or Favorites from opening. |
| Select System, change Android appearance while the app is open and again while it is closed | Theme still shows System. Appearance shows the current Android light/dark mode. |
| Repeat the Android appearance changes with Ivory or Obsidian selected | The fixed theme keeps its palette. |
| While listening, change themes and open Now Playing | Playback and station identity continue. Live metadata remains readable, and Pause and Stop remain accessible. |
| Open Now Playing in portrait and landscape, then increase font size | Extra space shrinks as details grow. Long content scrolls and playback controls stay in view. |
| Save multiple Favorites, change themes, and relaunch | Membership and order remain stable. An explicit Play action still opens an available saved stream. |
| With TalkBack, expand Theme and choose a label | Choices have radio semantics. A controlled save failure restores the last confirmed appearance and announces the error. |

On the phone, also record the model, Android version, system font scale and any device-specific theme or playback behavior. Use a normally accessible station and avoid changing backup, network, or battery settings on the owner's device without agreement. Failure injection and process-data inspection are emulator-only checks.
