# YourTube architecture and regression guide

YourTube ships two Android applications from one Gradle project. Gradle adds either the television or phone directory to the main source set. Both variants use the shared Android sources and the common and MediaServiceCore libraries. See [BUILD.md](BUILD.md) for the pinned sources and toolchains. Run the variants sequentially.

## Ownership

| Area | Owner | Lifetime and boundaries |
| --- | --- | --- |
| Activity integration | PhoneScreen | Binds the browser or playback overlay to its activity. The browser reference is weak. Look up the current root with find before dispatching a host callback. |
| Mobile layout | PhoneScreenLayout, PhonePlayerWindow | The layout measures the header, scroll area and navigation. The player window owns surface transitions, fullscreen and the current description dialog. Keep the video outside scrolling metadata. |
| Profile and lock | PhoneAccountSession | Registers the account listener on attach. A lock, owner change or detach invalidates pending queue scopes, clears subscriptions and closes transient panels. A later unlock can use the same account name with a different generation. |
| Navigation | PhoneNavigation, PhonePages | Keep tab state and nested destinations separate. Capture positions before transitions. A delayed callback must still belong to the active page and owner. |
| Rendering | PhoneFeedLoader, PhoneFeedWindow, PhoneFeedLayout | The loader observes groups and errors in source order. The window chooses the visible slice and schedules artwork once per frame. The layout releases card images on removal. History shares artwork scheduling while managing its own cursors. |
| Playback | PlaybackPresenter, VideoStateController | Player commands during attachment apply to the pending item. Check requestedPlayback when the engine still describes the previous video. Sleep expiry must win over a queued play. |
| Transport | PhoneTransport, PhonePlaybackLifecycle | Attachment starts polling. Focus can refresh the browser immediately. Detachment removes the runnable. Hidden windows still need media-session updates and route changes. PiP and keyguard handling are separate from navigation. |
| Cast | PhoneCasting, NearbyLink, RemoteWifiSetup | Recheck the selected receiver and viewer after asynchronous operations. Pairing workers own blocking network and storage work. UI prompts and activation run on the main thread. |
| Offline | PhoneDownloads, DownloadStore, DownloadNetwork | A request belongs to its profile. Try compatible formats before pausing on a transient failure. Preserve a paused request across process restarts. |
| TV | LivingRoom, YourTubeSurface, FeedOptions, FeedFilter, HomeFilters | Keep focus and tile reuse separate from eligibility. Check both account progress and local state. Apply Home rules only where the feed opts in. |

## Following a mobile interaction

Start at `smarttubetv/src/phone/java/com/liskovsoft/smartyoutubetv2/tv/ui/browse`. The television source set supplies its own PhoneScreen entry point. Keep the host-facing signatures compatible when moving code between the root and its controllers.

| Interaction | Read in this order | Watch for |
| --- | --- | --- |
| Open or return to Home | PhoneScreen, PhonePlaybackLifecycle, PhoneNavigation, PhonePages, PhoneFeedLoader | A focus event also occurs when dismissing a dialog. Reloading on every focus loses the scroll position. |
| Browse subscriptions and channels | PhoneChannelStrip, PhoneChannelPage, PhoneChannelHeader, ChannelSubscription | The strip offset, selected channel and metadata response have different lifetimes. |
| Search and history | PhoneSearchBar, PhoneSearch, HistorySearch, PhoneHistoryPage, PhoneHistoryRemoval | A network result can arrive after a row was deleted. A history cursor belongs to its search. |
| Open a card or a short video | PhoneFeedCards, PhoneCards, PhoneVideoActions, PhonePlayerWindow | A visible row and an offscreen row can share a video. Check the binding before installing delayed artwork. |
| Expand a video or its comments | PhoneWatchPage, PhoneDescription, PhoneDiscussion, PhoneThreads, PhoneCommentProfile | Release panels and requests on video or profile changes. Preserve the distinction between a timestamp and an external link. |
| Save or manage a playlist | PhoneVideoActions, PhonePlaylistEdit, PlaylistSave, WatchLater, PlaylistServiceWrapper | A recent edit helps choose the next action. Only a receipt or remote membership can confirm a save. |
| Cast and edit a queue | PhoneCasting, PhoneRemote, PhoneQueuePanel, PhoneQueueActions, NearbyLink | A route change can occur during a drag, seek or account lookup. Validate the target again before applying the result. |
| Open a download offline | PhoneOffline, PhoneDownloadPage, PhoneDownloads, DownloadNetwork, DownloadMux | Keep a recoverable request separate from the completed media file. |
| Change settings | PhoneSettingsHome, MobileSettingsPages, PhonePreferencesPage, PhoneSettings, MobileResets | Trace dynamic keys as well as string literals. For example, the gesture prefix combines with NoHold. |

For shared code, follow the UI action into common presenters and playback controllers. MediaServiceCore separates service interfaces from the YouTube implementation. Keep response parsing and account-bound network operations below the UI. TV browsing also uses YourTubeSurface and LivingRoom. When changing a shared model, run both source configurations even when only one screen exposed the defect.

## Changes that cross layers

- Preferences use AppPrefs and the existing profile scopes. PhoneSettings keeps the mobile.v1. namespace. Check SettingsSchema, backup and sync readers before changing storage. Preserve the meaning of absent keys and older exports.
- For Watch Later, the shared service performs one edit. A matching acknowledgement can confirm the save. A missing reply requires membership evidence. An ambiguous add must not seed a move on retry. Moving an existing occurrence requires an editable occurrence ID.
- History removal targets a specific row and its token. Remove cached copies and ignore results from reads that started before deletion. Start the next read with a fresh exclusion set so a genuine later watch can reappear.
- Distinguish player identity, video ID and queue occurrence. Two consecutive plays can have the same video ID. Bind callbacks to the identity needed for their operation and discard stale responses.
- SharedModules has a documented storage patch. Keep changes reproducible from the pinned checkout. Avoid editing generated outputs or duplicating application behaviour in bundled player and support libraries.

## Playback and feed boundaries

- `PlaybackFragment` owns the engine, media session and Leanback controls. `PlaybackSuggestions` attaches to its current rows and drops adapter and pending focus references on detach. Row zero belongs to the transport. Suggestion indices start at zero in the controller and at one in the Leanback adapter.
- `PlaybackTimeline` publishes sponsor markers before chapter markers. Clearing chapters with a null list resets both sources. Clearing sponsor markers keeps the chapters. Revisions span fragment replacements so a miniplayer holding an older snapshot sees the change.
- `YourTubeSurface` schedules TV refreshes and restores focus. Queue binding updates existing controls. `HomeLayoutPolicy` computes movement and pagination thresholds, `HomeDismissals` remembers explicit dismissals until refresh, and `SettingsAccess` limits a challenge to a single visit.
- `PhoneDownloads` owns files, transfer cancellation and profile checks. `DownloadFormats` ranks streams by resolution and language. Sorting is stable so two otherwise equivalent choices retain source order. Combining adaptive audio and video still requires enough space for temporary tracks.
- `CastSuggestions` remembers rejected shelf IDs while considering the compact Next result. That result can omit the information needed to recognize a blocked channel or a Short. `PhoneCasting` owns the actual list and its view callbacks.

## Service and platform code

Follow the contracts in `MediaServiceCore/mediaserviceinterfaces` into `youtubeapi`. The response models and helpers in `gen` describe service payloads. Keep UI state out of these types.

| Source area | Responsibility | Boundary to check |
| --- | --- | --- |
| Browse, search and common models | Decode shelves, item wrappers, text and continuation keys | Empty wrappers and exhausted cursors must remain distinguishable from failed requests. |
| Watch next and video info | Supply recommendations, metadata, captions and stream variants | A response belongs to the requested video. Check for a replacement before updating the player. |
| Comments and live chat | Map comment pages, reply cursors and chat actions | Comment pagination is separate from the live chat continuation loop. |
| Notifications, feedback panels and errors | Map actions, response tokens and service errors | A rendered choice can have a different action token from another choice with the same text. |
| Channel group import | Read Grayjay, NewPipe and PocketTube formats | Use the importer for the source format before merging into the current profile. |
| Android TV launcher | `leanbackassistant` supplies channels, recommendations and search integration | Launcher update scheduling is independent of an in-app Home refresh. |

The bundled ExoPlayer, Leanback, Fragment, chat, gesture, file picker and sliding activity libraries have separate lifecycles. Reproduce an integration issue at the app boundary before changing a bundled library. Keep pinned upstream sources reproducible through the build instructions.

## Verification

Run the release unit tests for common and smarttubetv in both source configurations. Use the offline Robolectric runtime described in [TV-CONTROLS.md](TV-CONTROLS.md). Exercise the playlist parser in youtubeapi. Android lint and assembly are separate gates.

| Change | Automated starting points | Device checks |
| --- | --- | --- |
| Lifecycle and rendering | PhoneScreenLifecycleTest, PhoneWatchTest, PhoneFeedLayoutTest | Rotate, resize and minimise. Scroll a long history in both directions and verify artwork, focus and scroll anchors. |
| Playback and history | SleepTimerTest, HistoryPreferenceTest, FeedOptionsTest | Expire the timer during buffering. Clear history, restart and switch profiles. Check TV focus after returning from playback. |
| Playlists | PlaylistMutationTest, PlaylistMembershipTest, PlaylistPlacementTest, PlaylistChecksTest, WatchLaterTest | Save once, reopen the picker and check membership on another signed-in device. Test lost replies without resending edits. |
| Pairing and downloads | RemoteSetupTest, RemoteWifiDiscoveryTest, PhoneDataIntegrityTest | Link and restart both endpoints. Cancel during approval. Interrupt a download and retry after reconnecting. |

There is no browser document lifecycle in these Android screens. Hardware codecs, real account responses, network timing, Android background restrictions and frame pacing need device verification.
