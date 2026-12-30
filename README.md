<p align="center"><img src="branding/header.png" alt="YourTube" width="480"></p>

# YourTube for Android TV and Android phones

![Work in progress (WIP)](https://img.shields.io/badge/status-WIP-orange)

YourTube is an independent fork of [SmartTube](https://github.com/yuliskov/SmartTube). The TV app works with a remote. The phone app adds touch controls, a mini-player, threaded comments and offline downloads.

## Install

| Device | ARM64 | ARMv7 |
| --- | --- | --- |
| Android TV | [TV ARM64](https://github.com/cantwalkwontrun/YourTube/releases/latest/download/YourTube-arm64.apk) | [TV ARMv7](https://github.com/cantwalkwontrun/YourTube/releases/latest/download/YourTube-armv7.apk) |
| Android phone or tablet | [Mobile ARM64](https://github.com/cantwalkwontrun/YourTube/releases/latest/download/YourTube-Mobile-arm64.apk) | [Mobile ARMv7](https://github.com/cantwalkwontrun/YourTube/releases/latest/download/YourTube-Mobile-armv7.apk) |

[Release notes and checksums](https://github.com/cantwalkwontrun/YourTube/releases/latest)

### Android phone or tablet

Choose Mobile ARM64 for most Android phones and tablets or Mobile ARMv7 for 32-bit Android. Install over the existing app to keep your settings.

From v1.2.0, YourTube checks for a newer stable version once a day when opened on an unmetered connection. Tap the red download icon when an update is available, or open **Settings → App updates** on mobile or **Settings → Accounts and app** on TV to check manually or turn off daily checks. YourTube verifies the download and signing certificate before Android asks you to approve installation. If Android asks for permission to install apps, allow YourTube and choose **Verify online and install**.

Swipe between tabs, pull down to refresh Home, or drag the player down to keep watching while you browse. Open the queue at the bottom of the screen and drag upcoming videos to reorder them. History follows YouTube's order.

Tap **Undo** after removing a video to restore it to the same queue position. This also works while casting when both apps are updated. Changing the queue again can make Undo unavailable.

**Downloads** shows the space used by this profile’s saved videos and the free space on the device. Sort by date, title, file size or duration. Choose **Custom order** to drag videos into your preferred order. If the TV connection drops, tapping a saved video plays it on the phone. Tap **Cast** to return to the TV.

Double-tap the right side of the video to skip forward or the left side to rewind. Hold the second tap to keep skipping in the same direction until you lift your finger. You can also press and hold on the same side while the skip indicator is visible. This works on the phone and in **Now playing** while casting. The default jump is 10 seconds.

On **Profile**, swipe left across **History** or **Playlists** to see more cards, or choose **View all**. If Profile is hidden in the bottom tabs, tap the avatar beside Settings.

Tap the arrow on the floating video to reopen the player. If you’ve scrolled past the discussion, tap the video, open the gear menu and choose **Back to video details**, **Comments** or **Live chat**. While casting, choose **Now playing** in the TV queue to see the description and comments when available. The cast notification, title, thumbnail and current queue row also open this screen. Tap the queue count or swipe up on the mini-player to open the TV queue. Back returns to the previous view.

### Open YouTube links

In YourTube, go to **Settings → Open YouTube links**. On Android 12 and later, turn on **Open supported links** and select the addresses you want under **Add link**. If an address is assigned to YouTube, turn off **Open supported links** in YouTube’s Android app settings first. Some TVs omit these options.

You can also use **Share → YourTube** to open a video, Short, live stream, playlist or channel without changing your defaults. Links with a timestamp start at that position.

### YourTube remote and casting

1. Open YourTube on both devices. Connect your phone or tablet to Wi-Fi. The TV can use Wi-Fi or Ethernet on the same local network.
2. In YourTube on the TV, choose **Cast**. A new TV shows a QR code immediately. For a previously linked TV, choose **Show QR and TV code**.
3. In YourTube on the phone or tablet, tap **Cast**. Use the scanner inside YourTube. For a saved link, select **Scan TV QR code**. If you prefer to type the number, choose **Link with TV code**. Include any leading zeros. Disconnect an active cast before replacing the link.
4. Check that the numbers match, select **Allow** on the TV and confirm **Link** on the phone if prompted. Next time, tap **Cast**. Bluetooth can stay off. While connected, tap **Cast → Remote** for the direction pad, Select, Back and voice search. The Cast card also has TV volume and Disconnect. Update YourTube on both devices to see the remote. Home filter sync is optional and requires consent on both devices.

If the TV’s network address changes, your phone tries to find the linked TV again and verifies its identity before saving the new address. Some networks and VPNs block discovery between devices. If the connection pauses, tap **Cast** to retry. If needed, choose **Show QR and TV code** on the TV and scan or enter the fresh code on your phone.

On mobile, **Settings → Watch on TV** lets you scan a QR code or enter a TV code without starting a cast. For Bluetooth, pair the devices in Android settings. Open **Settings → Queue and casting → YourTube remote** on the TV and choose **Pairing options** on mobile. Forgetting a Wi-Fi link leaves any previous Bluetooth link available.

### Android TV

1. Use ARMv7 for 32-bit Android TV. Choose ARM64 if Android reports arm64-v8a support. A 64-bit processor can still run 32-bit Android.
2. Open the link on the TV or transfer the APK by USB. Open it in a file manager. If Android asks, allow that app to install unknown apps for this install, then turn the permission back off.
3. To cast from Google’s YouTube app, open **Settings → Queue and casting → YouTube app only** in YourTube on the TV. Enter that code in YouTube on your phone under **Cast → Link with TV code**. For YourTube on both devices, follow [YourTube remote and casting](#yourtube-remote-and-casting).
4. Under **Settings → Accounts and app**, leave **Automatic updates** on to check GitHub once a day when opening YourTube on an unmetered connection. **Check for updates** runs immediately. YourTube verifies the release asset, package, signing certificate and Android build number. A replacement under the same version label is offered only if its build number increases. Approve installation when Android asks. If the TV requires permission, allow YourTube to install apps and choose **Verify online and install**. You can also install a newer signed APK over the existing app. Uninstalling removes local settings. SmartTube and YourTube use separate app storage.

The packages are **app.yourtube.tv** and **app.yourtube.mobile**. The signing certificate SHA-256 is **205cf031729a9d5598ce25321c966e90ff545c645ffdcd71238e5d0259f190a2**. Download APKs from this repository and compare the file hashes with SHA256SUMS.txt on the release page.

## Navigation and settings

New TV profiles show **Home, Subscriptions, History, Playlists and Settings** below Profile. Change the list in **Settings → Screen and player → Sidebar sections**. Updates preserve your saved layout.

Press **Left** at the first column to bring back the sidebar. Choose a section with **OK** or press **Right** to return to it. To keep the sidebar visible, turn off **Settings → Screen and player → Auto-hide sidebar**. **Reduce motion** skips the slide.

**Grid size** sets the number of videos across Home. Choose **Automatic** or a limit of two to five. Larger text, margins and side panels can reduce the number that fits. For other browsing pages, use **Settings → Accounts and app → Library appearance → Library grid size**.

Use **Jump to section** to go straight to a settings group. **Screen and player** includes **Show date under clock** and **Playback on Home**. Pressing Back from a video keeps it playing in a compact bar by default. You can also pause immediately or when the screensaver appears.

Search settings by name, then open a matching category. Press **Right** on a setting for its full description. **Back** clears a search or returns to the previous page.

## Backup and sync

On a phone or tablet, open **Settings → Devices & data → Backup and sync**. On TV use **Settings → Jump to section → Data → Backup and sync**.

### Pair and transfer

1. Keep both devices on a trusted network where they can reach one another. On the receiving device select **Pair a device → Show QR code**. Its QR code expires after three minutes. Keep the code private.
2. On the other device, select **Pair a device → Scan QR code** and scan it in YourTube. If the camera is unavailable, use **Show pairing text** and **Enter pairing text**. Check the short code matches on both screens before accepting.
3. Pairing leaves existing settings in place. Open **Paired devices** and choose **Send settings** or **Receive settings** for an initial copy. Paired devices can read and change the categories selected on both devices. Pair only devices you trust.
4. **Sync changes** exchanges edits made since pairing. Enable **Automatic sync** on both devices for checks about every five minutes while browsing. If both changed the same category, use Send or Receive to choose which copy to keep. To revoke access, use **Forget device**. If both network addresses change, pair again.

Transfers use TLS pinned to the device certificate in the invitation. The defaults include SponsorBlock and DeArrow, playback, Home filters and blocked channels, appearance and navigation, and up to 300 recent watch positions. Watch positions are merged by the latest edit. Device preferences and the upcoming queue are optional. Logins, PINs, downloaded videos and logs stay local. Some preferences affect all local profiles.

### Back up to a file

Open **Backups** and choose **Backup location** and **Back up now**. The file is readable by anyone with access. Keep it private. On-device backups are removed on uninstall. Android’s file picker can provide access to Google Drive and SMB shares when a compatible provider grants persistent read and write access. Use **Create a backup file** if the provider does not support folders. YourTube does not request its own Google Drive authorisation. HTTPS WebDAV supports servers with strong ETags and conditional writes. Test a manual backup before scheduling daily or weekly updates. Changing the destination turns scheduling off.

Older full backups can contain sign-in data. Keep those archives private. New full backups leave account sessions, pairing details and PIN settings on the original device. Sign in and link the TV separately on a new device.

Use **Restore settings** with the same profile and review the source and date before confirming. A backup updates selected categories and retains previously saved categories. Use a new file to exclude categories saved earlier.

## Troubleshoot the TV cast queue

On the TV, open **Settings → Queue and casting → Queue logging**. Logging is off by default. Turn it on before reproducing a problem with a cast queue. It records video IDs, playback positions, queue order and connection events locally across profiles on that TV. Video IDs can reveal viewing activity. YourTube does not upload the logs.

The logger keeps up to four 256 KiB files (1 MiB total), rotating out the oldest first. On each write it removes files last modified seven or more days ago. Turning logging off clears the diagnostic files for all profiles and leaves the playback queue intact.

## Filters on Home

**Settings → Home feed** groups the controls for watched videos, Shorts, streams, mixes, playlists, podcasts, members-only uploads, paid videos, films and featured content. A 90% watched threshold hides a video once 10% or less remains. The filters use the labels YouTube supplies. Missing prices stay visible unless you hide all films.

Hold **OK** on a Home video and choose **Filter channel uploads** to set an upload age for that channel or hide its uploads. Manage these rules in **Settings → Home feed → Channel rules**. Channels without an enabled rule have no age limit. Video length never restricts Home. These rules leave Search, Subscriptions, channel pages, History and the queue unchanged.

See [TV controls](TV-CONTROLS.md) for remote shortcuts, accessibility options, channel rules, SponsorBlock and backup instructions.

## Build from source

See [Build instructions](BUILD.md) for the pinned dependencies, build commands and tests. Personal settings, device backups and private signing material are excluded.

## Credits

The DeArrow logo comes from the [DeArrow project](https://dearrow.ajay.app/).

Thank you to **yuliskov and the SmartTube contributors** for building the Android TV player, remote navigation and TV-code casting that made this fork possible. YourTube builds on [SmartTube 32.99](https://github.com/yuliskov/SmartTube/releases/tag/32.99), [MediaServiceCore](https://github.com/yuliskov/MediaServiceCore) and [SharedModules](https://github.com/yuliskov/SharedModules). Their [MIT licence](LICENSE) and copyright notices are retained. See [component notices](notices) for additional licences.

YourTube is independently maintained and is unaffiliated with YouTube, Google and the SmartTube team. Please report YourTube-specific issues here and leave out TV codes, account information and private logs.
