# YourTube for Android TV

Install the signed build that matches the Android OS ABI. Use armv7 for armeabi-v7a and arm64 for arm64-v8a. Keep the same signing identity for upgrades. The app ID is app.yourtube.tv.

## Access and readability

- Search Settings for **accessibility** to see text size, reduced motion, high contrast, controls timeout and caption size. These choices follow the active profile when separate profiles are enabled.
- Press Right on a setting for the full description. Hold OK also works when long presses are enabled. Back closes help, then clears an active search.
- Reduce motion disables YourTube focus zoom and entry effects. The TV’s animation setting also applies. Choose **Never** under Controls timeout to keep compact playback controls open until dismissed. Reopen the player after changing display preferences.
- With touch exploration enabled the compact controls stay visible while in use. Screen readers can adjust the seek position and move through playback speeds and upcoming videos.

## Remote controls

- Hold OK on a Home video to choose Play next, Add to end, Watch Later, channel filters or queue management. Settings → Hold OK menu changes the shortcut order and visibility.
- Up next edits the local TV queue. The current item and playback history stay in place. While casting, the phone controls queue edits. The TV shows the next few items and full upcoming list.
- Return to Home during background playback to see the mini player. Settings → Casting panel selects Compact bar, Sidebar or Hidden. Choose the title in Compact bar or the picture in Sidebar to return. Queue preview controls the sidebar.
- Settings → Casting diagnostics shows receiver state and message counts. Refresh requests the current playlist. Reconnect restarts the listener without deleting the TV link.
- On Home, select the cast icon next to Search. In the player, open the controls and press Up twice, or move right past Queue. Select **Disconnect device** to pause playback before ending the cast. Your phone stays paired. Cancel leaves playback alone. If the TV cannot confirm the request, check playback on the phone.
- Settings → Voice search allows speech when Android exposes recognition. Assistant keys reserved by the OS may open its own search. Keyboard input remains available.
- Home filters only change Home. Search, channel pages, Subscriptions, History, Watch Later and playback queues keep their videos. Select **Hide undated uploads** to exclude uploads without a reliable date while an age limit is active.
- **Minimum length** and **Maximum length** accept presets and custom values from 1 to 240 minutes. The limits include the exact minute by default. Set the maximum to 10 minutes and turn on **Strict maximum** to keep 9:59 and exclude 10:00. Any active runtime limit excludes live, upcoming and unknown-length videos on Home.

## SponsorBlock

Open the player controls and choose **SponsorBlock**. A short press of Menu also opens the controls on remotes that pass this key to the app.

- **This channel** saves overrides for the current channel, including skip, notify, ask, mute, marker, ignore, minimum length and repeat behaviour. Choose **Use default** to inherit a setting. The global switch takes priority.
- **Settings → SponsorBlock channel profiles** lists overrides and local statistics. You can add the current channel when available or enter a channel ID. A protected Settings session is required if you set a password.
- **Segments and chapters** shows community submissions, including whole-video labels, highlights and chapters. Select a segment to replay it, jump to its end, hide it for this playback or review voting options. **Undo last skip** replays the skipped section.
- **Mark or submit timestamps** captures the position when you enter the editor. Mark the start, return to playback and reopen the editor to mark the end. Choose the category and action. Fine-tune or type the boundaries, preview both and review the public submission. Marking a draft never posts it.
- Votes and submissions require explicit confirmation. Each local account gets its own contributor identity on this installation. Drafts and this identity stay out of preference backups. Removing the app or clearing its data removes them. Consult [SponsorBlock’s guidelines](https://wiki.sponsor.ajay.app/w/Guidelines) before contributing.
- Skip timing follows the media position and playback rate. Gaps between accepted ranges are preserved. After an exact seek the first visible frame depends on the encoded frame times and decoder.

## Player and display

- Press OK to open the controls. Use Left and Right to choose an action. Press OK on the speed to choose 0.25× through 3× in quarter steps. Hold OK on CC for caption options. The spanner opens the full player controls.
- Press Up from the controls to seek, then Left or Right to preview, OK to apply or Back to cancel. Preview images depend on the video. Chapter marks and SponsorBlock colours use the existing player data.
- Press Down for the horizontal queue. Hold OK on a local card, move with Left or Right and press OK to finish. Press OK briefly for removal and Undo. Press Down again for recommendations and hold OK on a video for local queue shortcuts.
- The cast icon is outlined when disconnected and filled white when connected. Use the phone to edit the shared queue. Time left includes the rest of the current video at the current speed. A plus sign indicates missing durations.
- Search Settings for interface size, text size, screen margins, queue thumbnails or controls timeout. Automatic sizes by available display metrics. Reopen Home or start a new player activity to pick up display changes.
- Search for DeArrow to enable community titles and thumbnails. The master switch retains replacement choices. On fresh feeds the app looks up video IDs through DeArrow. Hold OK on a Home video and select Reveal original to compare it with the current card. Availability varies by video.

## Local transfers

Settings → Channel import and export reads and writes channels.json in the directory shown in the dialog. Use a YouTube Master Suite channel export in English (format version 1). Merge keeps unlisted rules. Replacement removes them. Use the YourTube preferences backup for rules without a channel ID, unlimited age or names that Master Suite cannot accept. Home hides uploads when they reach the selected age. Imported Master Suite channel rules keep the boundary and use calendar months and years. Dates shown by YouTube as rounded labels are approximate.

Settings → YourTube preferences uses preferences.json in the same app-specific folder. It covers feed filters, channel rules, the Home menu, voice, markers, mini player options, text size, high contrast and reduced motion. Copy files off-device before uninstalling. For the original player, captions and account settings use the existing full Backup/Restore separately. Keep that backup private.

## Checks

For the combined local check, run `./Test-YourTubeRelease.ps1` from PowerShell 7. Gradle uses JDK 17. For Robolectric tests only, set `JAVA8_HOME` or pass `-Java8Home` with a Java 8 runtime. The script checks the normal Windows Java installation folder if omitted. It uses cached Gradle dependencies and the instrumented Android 9 runtime in the local Maven cache (override the containing directory with `-AndroidRuntime`). It runs the common and TV unit tests, targeted receiver tests, lint and the standalone fixture scripts. It does not sign, install or pair a device.

Run ./Test-YourTube.ps1 with JDK 17 and the local Gradle cache containing JUnit 4.13.2, Hamcrest and org.json. It checks the feed policy, playlist operations with fixture videos and channel JSON round trips. Run ./Build-YourTube.ps1 for both signed release APKs. Then run ./Test-Precision.ps1, ./Test-SponsorProfiles.ps1 and ./Test-SponsorJson.ps1 for the additional offline checks. These scripts use cached dependencies and the release build outputs. Test device-specific speech, controls and phone casting on hardware.
