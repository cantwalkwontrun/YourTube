# YourTube for Android TV

Install the signed build that matches the Android OS ABI. Use armv7 for armeabi-v7a and arm64 for arm64-v8a. Keep the same signing identity for upgrades. The app ID is app.yourtube.tv.

## Sidebar and layout

- New TV profiles start with Home, Subscriptions, History, Playlists and Settings. Profile stays above the list. Existing profiles keep their saved sections and pins.
- Open **Settings → Screen and player → Sidebar sections** to show or hide destinations. Press **OK** on each switch, then **Back** to return. Settings stays available.

- The sidebar slides away when focus moves into Home or Settings. At the first column press **Left** to return to the sidebar. Press **Right** or **OK** on the current section to return. Directions are mirrored for right-to-left layouts.
- Turn off **Auto-hide sidebar** under **Screen and player** to keep navigation visible. **Reduce motion** skips the slide. The navigation sidebar and the optional queue preview sidebar are independent.
- **Grid size** sets the maximum number of videos per row on Home. **Automatic** shows up to three. If fewer videos fit at the chosen text size, the grid uses fewer columns. **Library grid size** changes thumbnail size on other browsing pages. Larger percentages show fewer videos across.
- Search a category by its contents. Opening a matching group focuses the matching option when available. **OK** chooses an option. **Back** clears a search, backs out of a group or returns to the sidebar.
- Account selection, phone pairing, playback, library layout, languages, subtitles, SponsorBlock, DeArrow and full backups use the Settings list. Device permissions, sign-in and file pickers may open separate screens.

## Access and readability

- Search Settings for **accessibility** to see text size, reduced motion, high contrast, controls timeout and caption size. These choices follow the active profile when separate profiles are enabled.
- Press Right on a setting for the full description. Hold OK also works when long presses are enabled. Back closes help, then clears an active search.
- Reduce motion disables YourTube focus zoom and entry effects. The TV’s animation setting also applies. Choose **Never** under Controls timeout to keep compact playback controls open until dismissed. Reopen the player after changing display preferences.
- With touch exploration enabled the compact controls stay visible while in use. Screen readers can adjust the seek position and move through playback speeds and upcoming videos.

## Remote controls

- Hold OK on a Home video to choose Play next, Add to end, Watch Later, channel filters or queue management. Settings → Hold OK menu changes the shortcut order and visibility.
- Up next edits the local TV queue. The current item and playback history stay in place. While casting, the phone controls queue edits. The TV shows the next few items and full upcoming list.
- **Settings → Screen and player → Playback on Home** controls what happens when you press Back from a video to browse. The default keeps playing with a compact bar. Choose **Pause on Home** to pause immediately, or **Pause on clock or screensaver** to pause when the screensaver starts. Select the title to return to the video. Use the play/pause and next icons beside the time to control playback while browsing. The Android Home button has separate background playback settings.
- **Casting panel** selects Compact bar, Sidebar or Hidden for phone playback. Select the title or sidebar picture to return to the player. Queue preview controls how many items appear.
- **Show date under clock** displays the day and date below the time. It is on by default. Reduce motion also disables the startup glimmer and loading pulse.
- Settings → Casting diagnostics shows receiver state and message counts. Refresh requests the current playlist. Reconnect restarts the listener without deleting the TV link.
- On Home, select the cast icon next to Search. In the player, open the controls and press Up twice, or move right past Queue. Select **Disconnect device** to pause playback before ending the cast. Your phone stays paired. Cancel leaves playback alone. If the TV cannot confirm the request, check playback on the phone.
- Settings → Voice search allows speech when Android exposes recognition. Assistant keys reserved by the OS may open its own search. Keyboard input remains available.
- Home filters only change Home. Search, channel pages, Subscriptions, History, Watch Later and playback queues keep their videos.
- Hold OK on a Home video and choose **Filter channel uploads** to set an age limit for that channel. If Settings is locked, enter your password to edit just that channel. Edit or remove it in **Settings → Home feed → Channel rules**. Other channels have no age limit. Older name-only age rules need to be added again using a video with a channel ID.
- Under **Count as watched**, 90% hides videos with 10% or less remaining. Home has no minimum or maximum video length.

## SponsorBlock

Open the player controls and choose **SponsorBlock**. A short press of Menu also opens the controls on remotes that pass this key to the app.

- **This channel** saves overrides for the current channel, including skip, notify, ask, mute, marker, ignore, minimum length and repeat behaviour. Choose **Use default** to inherit a setting. The global switch takes priority.
- **Settings → SponsorBlock channel profiles** lists overrides and local statistics. You can add the current channel when available or enter a channel ID. A protected Settings session is required if you set a password.
- **Segments and chapters** shows community submissions, including whole-video labels, highlights and chapters. Select a segment to replay it, jump to its end, hide it for this playback or review voting options. **Undo last skip** replays the skipped section.
- Choose **Submit new segments**, pick a category and read its rules. Where multiple actions apply, choose whether to skip, mute or label the video. Scan the QR code for the full guidelines.
- Use **Left / Right** to seek and **Up / Down** to change the step size. Press **OK** to refine the boundary. Choose steps of 1, 5, 10, 20, 50 or 100 frames. **Play** steps slowly. Play, Pause or Stop freezes the frame. The editor labels unconfirmed timestamps as estimates.
- For a skip, set the first frame to remove and the first frame to keep. Hold **OK** to inspect the picture full screen. **Back** returns one step. Hold **Back** for exit options. Press **Menu** or press **Down** again at the smallest step for undo, redo and time entry.
- Preview each cut before submitting. You can loop the preview, edit either marker or add another draft. Changing a boundary requires another preview. Only the final confirmation sends submissions.
- **Contributor account** in the player or Settings lets you use your existing private SponsorBlock ID. Keep that ID secret. Use **Segments and chapters** to vote, undo a vote or hide a segment for this playback.
- Votes and submissions require explicit confirmation. Each local account gets its own contributor identity on this installation. Drafts and this identity stay out of preference backups. Removing the app or clearing its data removes them. Consult [SponsorBlock’s guidelines](https://wiki.sponsor.ajay.app/w/Guidelines) before contributing.
- Skip timing follows the media position and playback rate. Gaps between accepted ranges are preserved. After an exact seek the first visible frame depends on the encoded frame times and decoder.

## Player and display

- Press OK to open the controls. Use Left and Right to choose an action. Press OK on the speed to choose 0.25× through 3× in quarter steps. Hold OK on CC for caption options. The spanner opens the full player controls.
- Press Up from the controls to seek, then Left or Right to preview, OK to apply or Back to cancel. Preview images depend on the video. Chapter marks and SponsorBlock colours use the existing player data.
- Press Down for the horizontal queue. Hold OK on a local card, move with Left or Right and press OK to finish. Press OK briefly for removal and Undo. Press Down again for recommendations and hold OK on a video for local queue shortcuts.
- The TV saves the last cast queue and playback position locally without a time limit. Press Play on your linked phone to resume after a restart. Stopping playback keeps the saved copy. A new phone queue replaces it.
- To remove the saved copy, select **Disconnect device** from the cast icon, or use **Settings → Queue and casting → Saved cast queue** when casting is inactive. Pairing is preserved.
- The cast icon is outlined when disconnected and filled white when connected. Use the phone to edit the shared queue. Time left includes the rest of the current video at the current speed. A plus sign indicates missing durations.
- Search Settings for interface size, text size, screen margins, queue thumbnails or controls timeout. Automatic sizes by available display metrics. Reopen Home or start a new player activity to pick up display changes.
- Search for DeArrow to enable community titles and thumbnails. The master switch retains replacement choices. On fresh feeds the app looks up video IDs through DeArrow. Hold OK on a Home video and select Reveal original to compare it with the current card. Availability varies by video.

## Local transfers

Settings → Channel import and export reads and writes channels.json in the directory shown in the dialog. Use a YouTube Master Suite channel export in English (format version 1). Merge keeps unlisted rules. Replacement removes them. Use the YourTube preferences backup for rules without a channel ID, unlimited age or names that Master Suite cannot accept. Home keeps uploads exactly at the age limit or with an unknown date. New and imported month and year rules use calendar dates. Dates shown by YouTube as rounded labels are approximate.

Settings → YourTube preferences uses preferences.json in the same app-specific folder. It covers feed filters, channel rules, the Home menu, voice, markers, mini player options, text size, high contrast and reduced motion. Copy files off-device before uninstalling. For the original player, captions and account settings use the existing full Backup/Restore separately. Keep that backup private.

## Checks

For the combined local check, run `./Test-YourTubeRelease.ps1` from PowerShell 7. Gradle uses JDK 17. For Robolectric tests only, set `JAVA8_HOME` or pass `-Java8Home` with a Java 8 runtime. The script checks the normal Windows Java installation folder if omitted. It uses cached Gradle dependencies and the instrumented Android 9 runtime in the local Maven cache (override the containing directory with `-AndroidRuntime`). It runs the common and TV unit tests, targeted receiver tests, lint and the standalone fixture scripts. It does not sign, install or pair a device.

Run ./Test-YourTube.ps1 with JDK 17 and the local Gradle cache containing JUnit 4.13.2, Hamcrest and org.json. It checks the feed policy, playlist operations with fixture videos and channel JSON round trips. Run ./Build-YourTube.ps1 for both signed release APKs. Then run ./Test-Precision.ps1, ./Test-SponsorProfiles.ps1 and ./Test-SponsorJson.ps1 for the additional offline checks. These scripts use cached dependencies and the release build outputs. Test device-specific speech, controls and phone casting on hardware.
