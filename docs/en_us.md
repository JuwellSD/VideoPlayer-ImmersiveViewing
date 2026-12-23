# Immersive Viewing

**Immersive Viewing** is an addon for [VideoPlayer](https://modrinth.com/mod/videoplayer) ([MCMod page](https://www.mcmod.cn/class/20565.html)). It adds the **Immersive Viewing Glasses** item: right-click a VideoPlayer screen to turn it into a fullscreen player for a more immersive viewing experience. It also supports Vivecraft VR, putting the screen in front of you so you can lie down, turn around, and watch comfortably in VR.

The mod is designed to elevate vanilla VideoPlayer screens into a fullscreen / VR theater experience. It does not replace or break VideoPlayer's own screens, areas, permissions, or playback logic.

---

## Basics

| Item | Value |
| --- | --- |
| Mod name | Immersive Viewing |
| Mod ID | `videoplayer_immersiveviewing` |
| Author | JuwellSD |
| Supported versions | Minecraft 1.21.1 / NeoForge 21.1+ / Java 21 |
| Required dependency | [VideoPlayer](https://modrinth.com/mod/videoplayer) 2.0.4+ ([MCMod](https://www.mcmod.cn/class/20565.html)) |
| Optional dependencies | Curios 9.0.0+ (head accessory slot); Vivecraft (VR mode, client-side only) |
| Installation | Required on both server and client; Curios and Vivecraft are client-side only |

> Note: This mod must be installed on both server and client. In singleplayer, make sure the mod is loaded in the world.

---

## Item: Immersive Viewing Glasses

- **Crafting**: Shaped recipe; any color of glass pane works.

  ```
  Glass Pane   Stick   Glass Pane
    Stick      (empty)    Stick
  ```

- **Properties**: Max stack size 1, no durability. Can be enchanted (any enchantment works and shows the glint, but has no gameplay effect).
- **Wearing**: Can only be placed in the Curios head accessory slot. Wearing it is decorative: other players can see the glasses on your head, but it does not start viewing. If a server mechanism forces the glasses into the vanilla helmet slot, they still render normally in the vanilla helmet style, but players can no longer right-click to equip them into the helmet slot.
- **Using**: Hold it in either hand and right-click (sneaking works too).

---

## Starting a Viewing Session

Right-click with the Immersive Viewing Glasses:

| Situation | Result |
| --- | --- |
| Looking at an interactable VideoPlayer screen | Opens the fullscreen viewer for that screen |
| Looking elsewhere while inside a viewing area | Opens a screen picker for that area (shows playing/idle status). If the area has only one screen, it is selected automatically |
| Looking elsewhere while outside any viewing area | Shows "You are not in a viewing area, cannot watch fullscreen" |

After entering the viewer:

- The viewer takes over display and input; the mouse cursor is released for free movement.
- The server syncs your "watching" state to players tracking you.
- Press ESC to exit the viewer (this does not open the game pause menu).
- If the screen is removed, you leave the viewing area, you die, you change dimension, or you disconnect, the viewer exits automatically. Screen removal / leaving the area shows "The watched screen was removed, exited immersive viewing".

---

## Fullscreen Viewer

The viewer is made of **the video frame + top bar + bottom bar + panels**, using VideoPlayer's dark translucent style (no blur or heavy rounded corners).

- Move the mouse to the top or bottom edge of the screen to fade in the top and bottom bars together; they fade out after the mouse leaves.
- The system cursor hides after 1 second of stillness and reappears on movement.
- Every button has a hover tooltip; items disabled by the global lock turn gray and explain why.

### Top Bar

| Position | Element | Description |
| --- | --- | --- |
| Left | **Global Lock** | Locked by default every time you enter. While locked, actions affecting other players are disabled: progress dragging, force skip, screen quality limit, video type (global), display surface (global), screen fit (global). Hold Q for 2 seconds to unlock; tap Q while unlocked to lock again. |
| Left of switcher | **Message Display** | Opens chat display settings (see "Message Display" below); shortcut **T**. |
| Center | **Screen Switcher** | Lists interactable screens in the current viewing area. Switching screens resets the global lock; local preferences are remembered per screen. |
| Right of switcher | **Pause Client Video** | Pauses only this client's video decoding; server playback and other players are unaffected. Resuming automatically re-syncs to the global progress. Shortcut **Space**. |
| Right | **Temporary Observe** | Desktop only: hover for a small view preview, hold left click for fullscreen observation (see below). |

### Bottom Bar

From left to right:

1. **Progress bar**: Current time / total time. Drag to seek (subject to the global lock). Left/Right arrow keys seek back/forward by 5 seconds; the seek applies after a short 2-second wait, and pressing Enter during the wait confirms it immediately.
2. **Personal Volume**: Affects only you; remembered per screen.
3. **Brightness**: Affects only your local picture brightness.
4. **Quality**: Opens a quality selection modal. You can pick a local quality for the current screen or change the "screen quality limit" that affects everyone (the latter is subject to the global lock). Higher quality on some platforms requires signing in to the platform account. The admin command `/videoplayer boot` is provided by VideoPlayer.
5. **Danmaku Toggle**: Local on/off switch for danmaku.
6. **Danmaku Settings**: All local danmaku options supported by VideoPlayer (display range, blocked types, density, rolling speed, opacity, scale, bottom guard, etc.).
7. **CC Subtitles**: Select an available subtitle track or turn subtitles off; in VR/debug mode the menu also has two display targets at the bottom: "Floating Screen: Off/Bottom/Hanging" and "Arm UI: On/Off" (both can be on; default is arm UI only). Subtitles lift above the bottom UI when it appears; in the VR arm UI they float above the bottom UI (or drop to the bottom when the arm UI is hidden, keeping the original margin); the floating screen can show them at the bottom or hanging just below the screen in the same plane.
8. **Playback Control**: Sync Progress, Vote Skip, Force Skip.
9. **Video Type**: 2D / 3D. You can set a local override, follow the global value, or change the screen's global value (global options are subject to the global lock).
10. **Display Surface**: Flat / 360 Sphere (360 requires the screen to have a sphere preset configured; changes the screen's global setting and is subject to the global lock).
11. **Screen Fit**: Stretch / Auto Aspect; local options and follow-global are remembered per server + dimension + area + screen, while global options change the screen setting (subject to the global lock).
12. **Screen Audio Exclusive**: When enabled, if another screen is playing in the same viewing area, only the audio of the screen you are watching is played; restored on exit, screen switch, or turning the option off. Local only.
13. **Play Queue**: Opens the current screen's play queue window (queue list, playing/up-next status, and a field to enter a video URL).
14. **VR "Hide Specific UI"**: VR-only button, see the VR section.

### Global Lock and Permissions

The global lock only restricts actions that affect other players; local options are never locked:

- **Controlled by the global lock**: progress dragging, force skip, screen quality limit, video type (global), display surface (global), screen fit (global).
- **Not controlled by the global lock**: personal volume, brightness, quality (local options and follow-global), danmaku toggle, danmaku settings, CC subtitles, screen fit (local options and follow-global), screen audio exclusive, temporary observe, sync progress, vote skip, message display.
- Each action is also subject to VideoPlayer's existing permission system (`SYNC`, `VOTE_SKIP`, `FORCE_SKIP`, `UPDATE_SCREEN`, etc.); unavailable options are disabled.

### Temporary Observe

- **Hover the button**: Hovering the Temporary Observe button at the top-right shows a small first-person view preview at the top-left (no HUD, crosshair, or held item).
- **Hold to observe**: Hold left click (or hold **E**) to enter fullscreen observe mode: the video is hidden and the fullscreen world view is shown, and you can look around with the mouse. Release to return to the video; **your view does not snap back**.
- **Moving while observing**: On desktop, while observing you can move with the movement keys configured in Controls. Other shortcuts are blocked during observation and restored after releasing.
- **Automatic E-key conflict handling**: If any of the four movement keys is bound to E, the mod automatically disables the E observe shortcut and shows a red warning line in the Temporary Observe tooltip. The top-right observe button (hold left click) still works.
- Observation is not affected by the global lock.

### Keyboard Shortcuts

| Key | Action |
| --- | --- |
| `Q` (hold 2s) | Unlock the global lock; tap Q while unlocked to lock again |
| `Space` | Pause / resume client-side video |
| `C` | Cycle CC subtitles |
| `↑` / `↓` | Personal volume +5 / -5 |
| `Page Up` / `Page Down` | Brightness +5 / -5 |
| `←` / `→` | Seek back / forward 5 seconds (applies after 2s) |
| `Enter` | Immediately confirm a pending seek |
| `D` | Toggle danmaku |
| `F` | Open the quality settings modal |
| `S` | Open the playback control menu |
| `M` | Toggle screen audio exclusive |
| `T` | Open the message display modal |
| `E` (hold) | Enter temporary observe (auto-disabled if E is a movement key) |
| `ESC` | Close the current panel, or exit the viewer |

> Buttons with a keyboard shortcut show a small key badge in their bottom-right corner (white background, black text); the progress bar and volume/brightness sliders do not show badges, and badges are hidden in VR mode because shortcuts are disabled there.

> Modal panels (Quality, Message Display) opened with their shortcuts (F / T) support ↑/↓ selection and Enter; Message Display also supports ←/→ to adjust "Latest message limit". Opened with the mouse they show no keyboard focus and arrow keys are ignored; mouse clicks still work.

### Message Display (Chat Box)

The vanilla chat box is covered by the fullscreen video, so Message Display lets you read chat while watching.

- Entry: the chat bubble button in the top bar, or shortcut **T**. It opens a small centered modal without hiding the bottom bar.
- **Display Type**: Don't show messages / Chat messages only / System messages only / All messages.
  - Chat messages: messages with a chat source (normal player chat, `/say`, private messages, team messages, emote commands, etc.);
  - System messages: all other vanilla chat messages (join/leave, death messages, command feedback, server announcements, VideoPlayer vote-skip broadcasts, etc.);
  - Action-bar messages above the hotbar never enter the chat box.
- **Display Length**: Normal / Only show the latest messages; when the latter is selected, the "Latest message limit: ◀ N ▶" row sets 1–7 (default 2; greyed out and unclickable while disabled). New players default to Display Type "All messages" and Length "Normal" (i.e. show everything).
  - Normal: no fixed limit; as many lines as fit are stacked from bottom to top;
  - Latest N: only the latest N messages are kept; when a new message arrives, the overflow old message disappears immediately (no fade); without new messages, messages fade naturally from their arrival time;
  - Each message follows vanilla timing: about 10 seconds total, with the last ~2 seconds fading out along the vanilla curve (background and text fade together).
- **Position**: On desktop it is anchored to the bottom-left corner of the window, using vanilla-style translucent backgrounds, colors, and wrapping. It is always drawn above the video and below all UI (toolbars and popups cover it).
- **VR**: The chat bar is shown in the arm UI, always lifted above the bottom UI area. When chat display is enabled, the hand UI's centered "Immersive Viewing + screen name" title is hidden and replaced by the chat bar. When the arm UI is hidden, the chat bar is still shown, flush with the bottom of the arm UI. If arm-UI CC subtitles are also showing, the chat bar instantly moves above the subtitles and returns when they disappear.
- The chat bar is hidden while a modal panel is open or while observing. It starts collecting messages fresh each time you enter the viewer.
- Settings are stored in the local config globally (not per screen).

---

## Overhead Status and Sync

- While watching, the glasses in your hand are hidden from other players, a glasses model appears on your head, and yellow text "Immersive Viewing..." appears above your name.
- The state is synced only to players tracking you (no server-wide broadcast or chat announcement).
- Everything is restored on normal or abnormal exit.
- Wearing the glasses in the Curios head slot shows the head model but not the "Immersive Viewing..." text.
- If a server mechanism forces the glasses into the helmet slot, they still render in the vanilla helmet style.
- In VR, the head glasses model is not rendered on the local player's own view (other players still see it), preventing it from blocking the view.

---

## VR Mode (Vivecraft)

With [Vivecraft](https://www.vivecraft.org/) (1.21.1 NeoForge) installed and VR enabled on the client, entering the viewer enters VR mode. Without Vivecraft or with VR disabled, everything works as the normal desktop version.

### Floating Screen and View

- On entering the viewer, the watched screen becomes a **floating stereo video screen in the world**:
  - Follows your head by default, so you can lie down and turn around while watching;
  - Is never occluded by blocks or models (visible through walls);
  - Supports correct per-eye stereo for side-by-side 3D videos.
- Open **VR & Floating Screen Settings** from the VR arm UI:
  - **Screen Distance**: 1.0–6.0 blocks;
  - **Screen Size**: 0.4×–2.0×;
  - **Screen Follow**: Follow Mode / Fixed Mode;
  - **Reset Angle**: bring the screen back in front of you at the current size (fixed mode only; greyed out while following);
  - **Upright Screen**: keep position and remove tilt/roll so the screen is upright in the world (fixed mode only; greyed out while following);
  - **Follow Mode Setting**: click the left button to switch between **Follow Mode: Rigid** and **Follow Mode: Soft**; the **Delay** slider on the right (0.05–0.50 s, default 0.18 s, only adjustable in Soft mode and greyed out in Rigid) controls how much Soft follow lags behind your view — higher values follow more slowly and reduce motion sickness. Rigid keeps the floating screen locked to your view center; Soft only slightly delays rotation while keeping the screen at a fixed distance from your head;
  - **Allow Movement**: enables controller movement and turning;
  - **Hide Specific UI**: hide the arm UI / hide the floating screen (remembered across sessions; on desktop the arm UI is always visible).

### Controls

| Action | Effect |
| --- | --- |
| Grip button (either hand) | In Fixed mode, holding grip makes the screen rigidly follow that controller: it copies the controller's position and rotation 1:1; releasing stops it there |
| Aim the right controller at the screen + press both triggers | Two-hand resize: move hands apart to enlarge, closer to shrink (0.4×–2.0×, saved). Once started, resize continues even if the right hand leaves the screen; releasing either trigger ends it, and you must re-aim and press both triggers again to resize |
| Head movement | Physically turn your head to look around (in follow mode the screen stays in front of you) |
| Left stick while Allow Movement is on | Move (uses Vivecraft's left-stick movement binding) |
| Right stick while Allow Movement is on | Turn (follows Vivecraft's smooth/snap turn settings) |
| Arm UI interaction | The arm UI is attached to your hand via Vivecraft's floating GUI and can be clicked with the controller pointer; it automatically follows Vivecraft's HUD position setting (above hand / head / arm) and handedness/reverse-hands settings |

> Input follows Vivecraft/SteamVR controller bindings; if you rebind controls in Vivecraft or SteamVR, movement, turning, trigger, and grip bindings follow them.

### Follow Mode / Fixed Mode Persistence

- Clicking "Fixed Mode" fixes the screen at its current world position (in Soft follow this keeps the slightly delayed on-screen pose without snapping); "Follow Mode" makes it follow your head again.
- Each screen's fixed position and orientation are stored in the local config **relative to the player's feet position and body yaw**:
  - Next time you enter the same screen, if a fixed pose was saved and is within 20 blocks of you, the viewer starts in "Fixed Mode" at that relative position/orientation;
  - If you switch to "Follow Mode" before exiting, the next entry stays in Follow Mode and does not auto-switch back to Fixed Mode; the saved fixed pose is kept but not restored automatically;
  - Switching to "Fixed Mode" again overwrites the saved fixed pose;
  - If the saved pose is more than 20 blocks away, the viewer falls back to following this time without clearing the saved pose;
  - Screen distance and size are remembered globally, not per screen.

### Message Display in VR

- Chat display settings are shared with desktop; in VR the chat bar appears above the bottom UI of the arm UI (or flush with the bottom of the arm UI when it is hidden) and replaces the centered "Immersive Viewing + screen name" title.
- When the arm UI is hidden, you can bring it back from the eye button at the bottom-right of the arm UI.

### Misc

- Exiting VR viewing restores Vivecraft's floating HUD setting.
- Temporary Observe and text chat input are desktop features; in VR, use the arm UI buttons.

---

## Notes and Known Limitations

- This mod requires [VideoPlayer](https://modrinth.com/mod/videoplayer) 2.0.4+; both server and client should install this mod for all features to work properly (especially overhead status sync and the viewer UI).
- The global lock is locked by default every time you enter the viewer. To adjust actions that affect other players, hold Q for 2 seconds to unlock and make sure you have other players' consent or the required permission.
- Side-by-side 3D videos only show a true stereo image in VR; on desktop, 3D mode displays the left-eye frame.
- 360 spherical surfaces are currently shown as a flat image on the VR floating screen (you can watch the original in-world screen directly for spherical projection); VR does not render spherical projection.
- Higher quality on some platforms requires signing in to the platform account. The quality admin command `/videoplayer boot` is provided by VideoPlayer.
- "Pause Client Video" only pauses this client's decoder; it does not pause the server or other players, and resuming re-syncs to the global progress.
- Vote Skip requires the corresponding permission and is not affected by the global lock; Force Skip requires permission and is also subject to the global lock.
- Message Display only collects chat messages received after entering the viewer, and restarts on re-entry; action-bar messages are not shown in the chat bar.
- VR mode requires Vivecraft with VR enabled on the client; all desktop features work normally without VR.
- Fixed floating screen positions are saved per screen and only auto-restored within 20 blocks; distance/size settings are shared globally.

---

## FAQ

**Q: Why can't I see other players' head glasses or "Immersive Viewing..."?**
A: Make sure the server also has this mod installed, and that the other player is within tracking range.

**Q: Why doesn't pressing E start Temporary Observe?**
A: You may have bound one of your movement keys to E. The mod automatically disables the E observe shortcut and shows a red warning in the tooltip; use the top-right observe button (hold left click) or rebind the movement key away from E.

**Q: Why is there no stereo effect when watching 3D videos on desktop?**
A: Stereo is currently VR-only; desktop shows the left-eye frame.

**Q: How do I show chat while watching fullscreen?**
A: Press T or click the chat icon in the top bar and choose the display type and length in Message Display. New players default to showing all messages (Display Type "All messages", Length "Normal").

**Q: In VR, the screen blocks my view or is in an awkward position. What should I do?**
A: Open VR & Floating Screen Settings in the arm UI to adjust distance/size. Click "Fixed Mode" and use the grip button to place the screen where you like; its position is remembered on exit. If you feel motion sick, try "Follow Mode: Soft".

---

<!-- Screenshot placeholders: replace this comment with actual image links when publishing, e.g.:
![Fullscreen viewer](https://example.com/screenshot1.png)
![VR floating screen and arm UI](https://example.com/screenshot2.png)
-->

## Changelog

### v1.0.0

- Initial release: fullscreen immersive viewing, Immersive Viewing Glasses item and recipe, global lock, top/bottom toolbars, Temporary Observe (with movement and custom movement keys), Message Display chat bar, overhead status sync, play queue, and complete Vivecraft VR support (floating screen, arm UI, grip dragging, two-hand resize, movement/turning, fixed-pose persistence, rigid/soft follow).

---

## Links and Credits

- Mod repository: https://github.com/JuwellSD/VideoPlayer-ImmersiveViewing
- Dependency VideoPlayer: [Modrinth](https://modrinth.com/mod/videoplayer) | [MCMod](https://www.mcmod.cn/class/20565.html) | Author: squi2rel
- Thanks to the VideoPlayer author and community for the original mod and API.

<!-- TODO: add the official MCMod / Modrinth pages of this mod after publishing -->
