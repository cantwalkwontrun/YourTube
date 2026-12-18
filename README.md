<p align="center"><img src="branding/header.png" alt="YourTube" width="480"></p>

# YourTube for Android TV

An independent fork of [SmartTube](https://github.com/yuliskov/SmartTube) with a redesigned TV interface, filters for unwatched videos, remote-friendly playback controls and changes to phone casting and queue handling.

## Install

[Download ARMv7](https://github.com/cantwalkwontrun/YourTube/releases/latest/download/YourTube-armv7.apk) · [Download ARM64](https://github.com/cantwalkwontrun/YourTube/releases/latest/download/YourTube-arm64.apk) · [Latest release and checksums](https://github.com/cantwalkwontrun/YourTube/releases/latest)

1. Use ARMv7 for 32-bit Android TV. Choose ARM64 if Android reports arm64-v8a support. A 64-bit processor can still run 32-bit Android.
2. Open the link on the TV or transfer the APK by USB. Open it in a file manager. If Android asks, allow that app to install unknown apps for this install, then turn the permission back off.
3. Open YourTube. To cast from YouTube, select the disconnected Cast icon on Home, choose **Link with TV code** and enter the code in YouTube on your phone under **Cast → Link with TV code**.
4. Under **Settings → Accounts and app**, leave **Automatic updates** on to check GitHub once a day when opening YourTube on an unmetered connection. **Check for updates** runs immediately. YourTube verifies the release asset, package, signing certificate and Android build number. A replacement under the same version label is offered only if its build number increases. Approve installation when Android asks. If the TV requires permission, allow YourTube to install apps and choose **Check for updates** again. You can also install a newer signed APK over the existing app. Uninstalling removes local settings. SmartTube and YourTube use separate app storage.

The package is **app.yourtube.tv**. The signing certificate SHA-256 is **205cf031729a9d5598ce25321c966e90ff545c645ffdcd71238e5d0259f190a2**. Download APKs from this repository and compare the file hashes with SHA256SUMS.txt on the release page.

## Navigation and settings

Press **Left** at the first column to bring back the sidebar. Choose a section with **OK** or press **Right** to return to it. To keep the sidebar visible, turn off **Settings → Screen and player → Auto-hide sidebar**. **Reduce motion** skips the slide.

**Grid size** sets the number of videos across Home. Choose **Automatic** or a limit of two to five. Larger text, margins and side panels can reduce the number that fits. For other browsing pages, use **Settings → Accounts and app → Library appearance → Library grid size**.

Use **Jump to section** to go straight to a settings group. **Screen and player** includes **Show date under clock** and **Playback on Home**. Pressing Back from a video keeps it playing in a compact bar by default. You can also pause immediately or when the screensaver appears.

Search settings by name, then open a matching category. Press **Right** on a setting for its full description. **Back** clears a search or returns to the previous page.

## Filters on Home

**Settings → Home feed** groups the controls for watched videos, Shorts, streams, mixes, playlists, podcasts, members-only uploads, paid videos, films and featured content. A 90% watched threshold hides a video once 10% or less remains. The filters use the labels YouTube supplies. Missing prices stay visible unless you hide all films.

Hold **OK** on a Home video and choose **Filter channel uploads** to set an upload age for that channel or hide its uploads. Manage these rules in **Settings → Home feed → Channel rules**. Channels without an enabled rule have no age limit. Video length never restricts Home. These rules leave Search, Subscriptions, channel pages, History and the queue unchanged.

See [TV controls](TV-CONTROLS.md) for remote shortcuts, accessibility options, channel rules, SponsorBlock and backup instructions.

## Build from source

See [Build instructions](BUILD.md) for the pinned dependencies, build commands and tests. Personal settings, device backups and private signing material are excluded.

## Credits

Thank you to **yuliskov and the SmartTube contributors** for building the Android TV player, remote navigation and TV-code casting that made this fork possible. YourTube v1.0 builds on [SmartTube 32.99](https://github.com/yuliskov/SmartTube/releases/tag/32.99), [MediaServiceCore](https://github.com/yuliskov/MediaServiceCore) and [SharedModules](https://github.com/yuliskov/SharedModules). Their [MIT licence](LICENSE) and copyright notices are retained. See [component notices](notices) for additional licences.

YourTube is independently maintained and is unaffiliated with YouTube, Google and the SmartTube team. Please report YourTube-specific issues here and leave out TV codes, account information and private logs.
