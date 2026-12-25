<!-- Screenshot placeholder: desktop fullscreen viewer -->
<!-- Screenshot placeholder: VR floating screen -->
<!-- Screenshot placeholder: item and crafting recipe -->

# Immersive Viewing

Turn any VideoPlayer screen into a fullscreen or Vivecraft VR cinema.

## Features

- **Fullscreen viewing**: Right-click a VideoPlayer screen with the Immersive Viewing Glasses to open the fullscreen viewer, with top/bottom toolbars, seek bar, volume, brightness, quality, playback queue, screen switching, and temporary observation.
- **Danmaku & CC subtitles**: Displayed on the desktop fullscreen view, VR hand UI, and floating screen, using a dedicated offscreen layer so UI layouts and optimization mods do not cover them.
- **Chat management**: Takes over the latest 10 vanilla chat messages, with show-all mode (new-player default), latest-N-only mode, quick input, and filters.
- **VR floating theater (Vivecraft)**: The floating screen can follow your view, be fixed in place, dragged with grip, and resized with both triggers, with soft or rigid follow modes.
- **Screen & global controls**: Global lock, screen fit (stretch / auto), 2D / 3D, flat / 360, quality, sync, skip, dynamic volume, and audio exclusive mode.
- **Overhead status**: Other players can see the glasses model and the "Immersive Viewing..." indicator above your head while you are watching.

## Compatibility

- **Curios API** (wear the Immersive Viewing Glasses in the head accessory slot, decorative only)
- **Vivecraft** (adds the follow/fixed floating screen and hand UI in VR mode)
- **Modern UI** (keeps danmaku and CC subtitles layered correctly under UI layouts)
- **ImmediatelyFast** (keeps danmaku and CC subtitles layered correctly with render batching optimizations enabled)

## Requirements

- Minecraft 1.21.1 / NeoForge 21.1+ / Java 21
- Required: [VideoPlayer](https://modrinth.com/mod/videoplayer) 2.0.4+ ([MCMod page](https://www.mcmod.cn/class/20565.html))
- Optional: Curios 9.0.0+ (head accessory slot), Vivecraft (VR mode, client-side)
- Required on both server and client; Curios and Vivecraft are client-side only.

## Quick Start

1. Craft the Immersive Viewing Glasses (optionally wear them in the Curios head accessory slot as decoration).
2. Hold the glasses and right-click a VideoPlayer screen to enter fullscreen / VR viewing.

## Notes & Known Limitations

- Install this mod on both client and server, and keep versions matched.
- Entering the viewer locks global controls by default; hold `Q` for 2 seconds to unlock and change settings that affect other players, subject to permissions.
- Desktop 3D videos show only the left-eye image; 360 sphere surfaces are still displayed flat on the VR floating screen.
- "Pause client video" only pauses local decoding and does not change the server or other players' playback progress.
- Chat management takes over the latest 10 messages in normal display mode and N messages in latest-N-only mode; older messages are not carried over.
- Temporary observation is desktop-only; VR has no top-right observation button.
- VR mode requires Vivecraft with VR enabled on the client; desktop features work normally without VR.
- A fixed floating-screen pose is restored automatically only within 20 blocks of the player; distance and size are globally shared.
- Quality/subtitles on some platforms may require signing in to the platform account; the login command `/videoplayer boot` is provided by VideoPlayer, and login data is stored only on your computer.

## Links

- User Manual: https://github.com/JuwellSD/VideoPlayer-ImmersiveViewing/blob/main/docs/en_us.md
- Repository: https://github.com/JuwellSD/VideoPlayer-ImmersiveViewing
- Author: JuwellSD | License: GPL-3.0
