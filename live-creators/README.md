# Andromeda LIVE

Every profile can open **LIVE** beside Live Sports in macOS and Windows builds with the bundled helper. The library and player occupy Andromeda’s main window. The helper renders chat and controls through a private pipe. The desktop app plays eligible Kick and Twitch streams with libmpv inside the same window. It inherits Andromeda’s accent and language and exits on profile changes. Quit any older standalone preview before opening this build because the two share the same on-device account store.

In **Settings → LIVE**, search for a creator and choose independent video and chat defaults. Group channels in the library to make multiple sources available. Automatic chat favors Twitch and falls back to the video provider. Use the eye beside a channel to hide it from LIVE without unfollowing it. Select **Hidden** and click the crossed-out eye to restore it. Provider sessions stay on this device. Saved LIVE choices sync with the signed-in Andromeda profile.

The macOS packaging script builds and embeds the helper. Run `bash scripts/build-live-helper.sh` from the repository root to build the helper alone using Node 24. Run `bash scripts/build-live-helper.sh win32` before `scripts/build-windows-app.ps1` for Windows x64. Both desktop release jobs stage the helper automatically.

**Block mouse over video** is enabled by default for Twitch, YouTube and Kick. The pointer stays visible. In fullscreen, click the black circular **←** button at the top left to stop playback and return to the channel list. Move anywhere over the video to reveal the title, Back arrow and controls. All three hide after 4.5 seconds of inactivity. The bar slides over the stream without resizing it. When using the web fallback, turn the switch off under **Settings → LIVE** to interact with the provider directly. Some embedded controls may require a native browser gesture.

## Accounts and playback

Use **Accounts** to sign in to Kick, Twitch or YouTube in an app-owned account window. Close that window and choose **Return to Andromeda**. The video pane and account windows share the same persistent browser session on this device. Each Andromeda profile has its own local browser storage under `~/Library/Application Support/Andromeda Live Creators/Profiles` on macOS or `%LOCALAPPDATA%\Andromeda Live Creators\Profiles` on Windows. The old preview folder `Desktop` can be bound once to a local owner or administrator. Sign in separately on each device. LIVE does not sync provider cookies or passwords to Andromeda cloud storage. A provider may expire a session, request another verification, or decline sign-in from a desktop browser runtime.

Kick uses its live playlist. Twitch starts in the official embed and hands its channel playlist to the native player. If the playlist or libmpv is unavailable, the helper uses the provider player. Windows uses the bundled libmpv DLL. On Mac the native route needs libmpv in the app resources or installed through Homebrew. YouTube stays in its embedded player. Embedded playback can depend on provider restrictions and account recognition. Reload at the right of the toolbar reconnects both the video and the selected chat. The Andromeda toolbar controls play/pause, sound, quality and chat. Selecting a creator opens Kick, Twitch or YouTube fullscreen with chat initially closed. Press C or use the chat button to toggle the sidebar. The app remembers visibility and defaults to the linked Twitch chat. For a linked channel, click the arrows next to Quality to switch video providers during playback. With chat open, use Chat source in the same menu to change chat independently. These choices last until you leave the stream. Settings → LIVE still controls saved defaults. Twitch chat is read-only and includes BetterTTV and 7TV emotes. Move the pointer or press Down to reveal the desktop controls. Use the arrow keys and Enter to choose a resolution on Twitch, Kick and YouTube. In the integrated player, Escape also returns to the LIVE list.

## Library

Add a creator using a Twitch or Kick username, a channel URL, or a YouTube livestream link. **Find channels** checks public Twitch and Kick profiles. Each card can have links for all three providers. Choose default sources in Settings → LIVE.

The library refreshes public profiles and live status. The player shows the broadcast title, elapsed live time, and available viewer counts. **Manage channels → Import follows** supports pasted channels and Twitch device authorization with a registered client ID. Andromeda keeps a local copy of the library and syncs it with the profile when connected.

## Cloud and device boundaries

Opening LIVE or its settings imports an existing desktop library into the Andromeda profile. A new device restores saved cards, manual combinations and their original channels, public channel identifiers, hidden channels, default video and chat sources, chat visibility, automatic grouping and the mouse blocker. The most recent saved library wins as a whole. A newer empty library records deletions. LIVE visibility remains a separate General preference.

Only the fields selected by library-sync.mjs and represented by LiveLibrary.kt go through profile backup. Provider browser profiles, authentication cookies, passwords, tokens and chat history stay out of the LIVE snapshot. Sign in separately on each device to refresh the current follow feed. Saved or hidden channels can identify viewing interests and are part of the cloud profile.

## Development

Run `npm ci` followed by `npx electron .` in this directory to launch from source. By default the app reserves loopback port 40821. A separate development instance can use `LIVE_CREATORS_DESKTOP_PORT` and a separate Electron user data directory. Running `node server.mjs` serves the older browser-only preview.

## Live follows on desktop

Accounts uses the local provider sessions to check Twitch Following, Kick Following and YouTube Subscriptions. The library checks these pages on launch, on return from Accounts and every five minutes while browsing. **Refresh follows** runs the check immediately. The feed reader uses the links visible on the providers' subscription pages, verifies public broadcast status and displays live channels alongside saved creators. A login prompt or a change in a provider's page can limit the results. Feed-only cards disappear when the broadcast ends. Saved cards remain available offline.

New profiles start with no saved channels. Use Add Channel or connect an account to see your follows. To remove a saved channel, open its menu, choose Edit and confirm Remove channel.

## Combining channels

Matching handles on different platforms share a card automatically. Turn this off in Settings → LIVE. Use the card’s ••• menu to save an automatic group, combine different handles, or separate a group. Saving a group keeps its linked channels in the library when offline. A group holds one channel per platform. The video source can be selected independently of chat.

YouTube channels with several simultaneous broadcasts keep one LIVE card. Choose a broadcast by title or thumbnail using the mouse or arrow keys and Enter. Reload keeps that broadcast and its YouTube chat together. Back returns to the library, where the next selection can be different. Single broadcasts open directly. Discovery uses the public Streams grid and linked subscription entries, so unlisted broadcasts may be absent.

While watching a YouTube channel with multiple live broadcasts, use the four-square **Switch stream** button beside Quality. The picker marks the current broadcast. Escape dismisses the picker and selecting the current stream leaves playback alone. The switcher follows the regular LIVE metadata refresh.

In the separate Kick TV prototype, press Up to reveal the title and controls. Back hides visible controls. The toolbar hides after 4.5 seconds without remote activity.
