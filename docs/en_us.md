# Immersive Viewing — User Manual

**Immersive Viewing** is an addon for [VideoPlayer](https://modrinth.com/mod/videoplayer) ([MCMod page](https://www.mcmod.cn/class/20565.html)). It adds the **Immersive Viewing Glasses** item: right-click a VideoPlayer screen to turn it into a fullscreen player; in VR (Vivecraft) the screen becomes a floating stereo video screen you can watch while lying down, sitting, turning around, or changing posture.

The mod is meant to elevate vanilla VideoPlayer screens into a fullscreen / VR theater experience. It does not replace, break, or take over VideoPlayer's own screens, areas, permissions, or playback logic.

---

## Basics

| Item | Value |
| --- | --- |
| Mod name | Immersive Viewing |
| Mod ID / namespace | `immersive_viewing` |
| Author | JuwellSD |
| Supported versions | Minecraft 1.21.1 / NeoForge 21.1+ / Java 21 |
| Required dependency | [VideoPlayer](https://modrinth.com/mod/videoplayer) 2.0.4+ |
| Optional dependencies | Curios 9.0.0+ (head accessory slot); Vivecraft (VR mode, client-side) |
| Installation | Required on **both server and client**; Curios and Vivecraft are client-side only |
| License | GPL-3.0 |

> The namespace has been renamed to `immersive_viewing`. Old item IDs no longer exist; destroy old glasses and craft `immersive_viewing:immersive_glasses` again. Client and server must be updated together.

---

## Item: Immersive Viewing Glasses

- **Recipe**: shaped recipe; any color of glass pane works.

  ```
  Glass Pane   Stick   Glass Pane
     Stick     (empty)   Stick
  ```

- **Properties**: max stack size 1, no durability; enchantable (any enchantment only shows the glint, no actual effect).
- **Wearing**:
  - Can only be placed in the **Curios head accessory slot**; wearing is decorative only — other players can see the glasses on your head, but it does not start viewing.
  - Players can no longer right-click to equip the glasses into the vanilla helmet slot.
  - If a server mechanism (e.g. a forced-head-wear easter egg) puts the glasses into the vanilla helmet slot, they keep the `display.head` model style/position and render normally in the vanilla helmet style.
- **Using**: hold in either hand and right-click; **works while sneaking too**.

---

## Starting Viewing

Right-click with the Immersive Viewing Glasses:

| Situation | Behavior |
| --- | --- |
| Looking at an interactable VideoPlayer screen | Enter that screen's fullscreen viewer directly |
| Not looking at a screen, but inside a viewing area | Open the screen list for that area; enter directly if there is only one screen |
| Not looking at a screen and outside any viewing area | Show "You are not in a viewing area and cannot watch fullscreen" |

After entering:

- The mod's custom UI takes over rendering and input; the mouse moves freely.
- The vanilla HUD is hidden while viewing; the previous `hideGui` state is restored on exit/disconnect.
- The server syncs the "immersive watching" state to tracking players.
- Press ESC to exit (no vanilla pause menu).
- Automatically exits when the screen is removed, you leave the viewing area, die, change dimension, or disconnect.
- If the screen is removed or you leave the viewing area, a message is shown.

---

## Desktop Fullscreen UI

The UI follows VideoPlayer's dark translucent style, without blur or large rounded corners.

- Move the mouse to the top/bottom edge to fade in both toolbars; move away to auto-hide them.
- After 1 second of no mouse movement the OS cursor is hidden; moving restores it.
- Every button has a hover tooltip; items disabled by the global lock turn gray with an explanation.
- Danmaku and CC subtitles are drawn above the video and below all viewer UI via an isolated offscreen layer; toolbars, buttons, and panels never cover them incorrectly.

### Top Bar

| Position | Element | Description |
| --- | --- | --- |
| Left | **Global Lock** | Locked by default every time you enter. While locked, actions affecting other players are disabled: progress dragging, force skip, screen quality limit, video type (global), display surface (global), screen fit (global). Hold `Q` for 2 seconds to unlock; tap `Q` while unlocked to lock again. Shows an E-conflict warning when relevant |
| Left of switcher | **Message Display** | Opens chat bar settings; shortcut `T`; PC tooltip is `Message Display (T)` + `Right-click (or press Enter) to send a message` |
| Center | **Screen Switcher** | Lists interactable screens in the current viewing area (playing/idle); switching resets the global lock; local preferences are remembered per screen |
| Right of switcher | **Pause Client Video** | Pauses only this client's video decoding; server and other players are unaffected. Resuming resyncs to global progress. Shortcut `Space` |
| Right | **Temporary Observe** | Desktop only: hover for a preview, hold left click for fullscreen observation; hidden in VR and VR-style debug UI |

### Bottom Bar

1. **Progress bar**: current/total time; drag to seek (subject to global lock); `←/→` seeks ±5 seconds (applies after a 2-second wait; `Enter` confirms immediately).
2. **Personal volume**: local only, remembered per screen.
3. **Brightness**: local video brightness.
4. **Quality**: local quality / follow global / screen quality limit (global option is locked). Tooltip contains `Higher quality on some platforms requires signing in to the platform account` + `Admin command: /videoplayer boot`.
5. **Danmaku toggle**: local danmaku on/off (`D`).
6. **Danmaku settings**: all local VideoPlayer danmaku options (display range, blocked types, density, speed, opacity, scale, bottom guard, etc.).
7. **CC Subtitles**: track selection and display targets; see "CC Subtitles" below.
8. **Play Management**: sync progress, vote skip, force skip; on desktop also includes the cycling `Auto-fit empty area: Black / White / Transparent` button (keeps the popup open; hidden in VR UI).
9. **Video Type**: 2D / 3D; local override / follow global / screen global setting (global option is locked).
10. **Display Surface**: Flat / 360 Sphere (360 needs a configured sphere preset; screen global setting, subject to the lock).
11. **Screen Fit**: Stretch / Auto Aspect; local options and follow-global are remembered per server + dimension + area + screen; **both global options change the screen setting and are subject to the global lock**. Global changes use VideoPlayer's `SET_SCALE` packet to change only `fill`, preserving `scaleX/scaleY`.
12. **Screen Audio Exclusive**: when enabled, if another screen is playing in the same viewing area, only the current screen's audio plays; local only, restored on exit/screen switch/off.
13. **Play Queue**: opens the current screen queue (queue list, playing/waiting status, URL input).
14. **VR "Hide Specific UI"**: appears only in VR mode.

### Global Lock and Permissions

- **Controlled by the global lock**: progress dragging, force skip, screen quality limit, video type (global), display surface (global), screen fit (global).
- **Not controlled by the global lock**: personal volume, brightness, quality (local and follow-global), danmaku toggle/settings, CC subtitles, screen fit (local and follow-global), screen audio exclusive, temporary observe, sync progress, vote skip, message display.
- Each action is also subject to VideoPlayer permissions (`SYNC`, `VOTE_SKIP`, `FORCE_SKIP`, `UPDATE_SCREEN`, `SET_SCALE`, etc.); unavailable options are disabled.

### Temporary Observe

- Hovering the top-right Temporary Observe button shows a small first-person preview at the top-left (no HUD/crosshair/held item).
- Hold left click (or hold `E`) for fullscreen observation: the video is hidden, your world view fills the screen with most HUD hidden; move the mouse to look around; release to return to the video immediately. The camera does not reset.
- On desktop you can move with your configured forward/back/left/right keys while observing; other shortcuts are blocked until release.
- If any of your four movement keys is bound to `E`, the E observe shortcut is auto-disabled and a red warning appears in the tooltip; the top-right observe button still works.
- Observe is not affected by the global lock; there is no top-right observe button in VR.

### Keyboard Shortcuts

| Shortcut | Action |
| --- | --- |
| `Q` (hold 2s) | Unlock global lock; tap while unlocked to lock again |
| `Space` | Pause/resume client video |
| `C` | Cycle CC subtitles |
| `↑` / `↓` | Personal volume +5 / -5 |
| `Page Up` / `Page Down` | Brightness +5 / -5 |
| `←` / `→` | Seek -5s / +5s (2-second delayed apply) |
| `Enter` | Confirm pending seek; outside popups/modals/pending seek opens quick message input |
| `D` | Toggle danmaku |
| `F` | Quality modal |
| `S` | Play management menu |
| `M` | Toggle screen audio exclusive |
| `T` | Message Display modal |
| `E` (hold) | Temporary observe (auto-disabled if E is a movement key) |
| `ESC` | Close current panel or exit viewer |

- Buttons with shortcuts show a key badge at the bottom-right (white background, black text); VR and VR-style debug UI hide shortcut badges and suffixes.
- Shortcut-opened modals support `↑/↓` selection and `Enter`; Message Display also supports `←/→` to adjust the latest-message count. Mouse-opened modals show no keyboard focus and ignore arrow keys.
- When a modal is open in VR, screen-grab drag/movement/turning still work; only trigger resize is blocked — see the VR section.

### Debug Mode

In the mod config screen (`Immersive Viewing Config`):

- **Debug Mode (use with caution)**: red warning; when enabled, all toolbar buttons are shown in both PC and VR modes.
- **Enable All Controls**: toggles debug mode.
- **Use VR Interface**: available only while debug is on; renders the PC viewer in the VR arm UI style (persistent top/bottom UI, centered title, etc.) for desktop debugging; this mode also hides shortcut text, badges, and the top-right observe button.

---

## Message Display (Chat Bar)

The vanilla chat bar is covered by the video; Message Display lets you read chat while watching.

- **Entry**:
  - Top-bar chat button or shortcut `T` → full Message Display modal;
  - Desktop right-click the chat icon, or press `Enter` when no popup/modal/pending seek is active → quick message input modal;
  - VR hold and swipe left on the chat icon → see VR gesture below.
- **New player defaults**: Display Type = `All messages`, Display Length = `Normal` (show everything by default); `Latest message limit` defaults to 2 and only applies when "latest N only" is enabled.
- **Display Type**: Don't show messages / Chat messages only / System messages only / All messages.
  - Chat messages: messages with a chat source (player chat, `/say`, private messages, team messages, emote commands, etc.);
  - System messages: other vanilla chat-box messages (join/leave, deaths, command feedback, server announcements, vote-skip broadcasts, etc.);
  - Action-bar messages never enter the chat bar.
- **Display Length**: Normal / Only show the latest messages (1–7, default 2; the count row and arrows turn gray and unclickable when off; arrows at bounds are disabled).
  - Normal: no fixed limit; as many lines as fit are stacked bottom-up;
  - Latest N: only the latest N messages are kept; when a new message arrives, the overflow old message disappears immediately (no fade).
- **Fade rule**: about 10 seconds total (200 ticks); fully opaque for the first 180 ticks, then a vanilla quadratic fade over the last 20 ticks (~1 second), fading background and text together. Lines whose text alpha ≤ 3 are skipped to avoid the font renderer forcing tiny alpha to opaque (which caused a 100% flash).
- **Taking over vanilla chat** on entering the viewer:
  - In Normal length mode takes the latest 10 vanilla messages; in Latest N mode takes N;
  - Filtered by current display type; messages older than 200 ticks are skipped; remaining vanilla fade is preserved; imported oldest → newest;
  - Re-entering the viewer takes over again.
- **Position**:
  - Desktop: bottom-left of the window, vanilla-style translucent background/colors/wrapping; above video, below all UI;
  - VR: shown in the arm UI, always lifted above the bottom UI area; when the arm UI is hidden, sits flush at the arm's bottom. If arm-UI CC subtitles appear, the chat bar instantly moves above them and returns afterward.
- **Input box and send**:
  - Full modal has an input box + paper-plane send button at the bottom; this row cannot be selected with arrow keys and is mouse-click only;
  - When empty, the input shows a gray hint `Enter a message or command, press Enter to send...` until you type a character;
  - Sending from the full modal keeps the window open, clears the input, and keeps focus; supports `/` commands;
  - The quick input modal has only the input box and send button, auto-focuses on open, and auto-closes after sending; empty input is not sent.
- **VR left-swipe gesture**:
  - A faint left arrow appears to the left of the chat icon; hold the icon and drag left;
  - Max left position stops to the right of the global lock button; dragging more than half turns the button green, moving back turns it yellow;
  - Release green → quick input modal; release yellow or click → full Message Display modal; everything is determined on release, never on press;
  - Dragging with the mouse in debug VR UI also works.
- **Badge/tooltips**: PC badge is `T/Enter` (right-aligned); PC tooltip is `Message Display (T)` + `Right-click (or press Enter) to send a message`; VR tooltip is `Message Display (T)` + hold the icon and swipe left to send a message; VR hides shortcut suffixes/badges.
- The chat bar is hidden while a modal is open or while observing; settings are stored locally and apply globally.

---

## CC Subtitles

- Menu selects an available subtitle track or turns subtitles off; shortcut `C` cycles tracks.
- **CC button tooltip** (two lines):
  - `Subtitles on some platforms may require signing in to the platform account to activate`
  - `Admin command: /videoplayer boot`
- **Not-logged-in hint**: when the video is from a platform that needs sign-in, the platform is not signed in, and the subtitle catalog has loaded empty, the menu shows `Some platforms may require signing in to the platform account to activate subtitles`; when signed in but no subtitles exist, it shows `No subtitles available`.
- **Display targets** (bottom of the menu in VR / debug):
  - `Floating Screen: Off` / `Bottom` / `Hanging`;
  - `Arm UI: On` / `Off`;
  - Both can be on at once; defaults (config version ≥ 2): floating screen bottom-inside + arm UI on;
  - Clicking these options keeps the popup open; exception: toggling the arm UI in "Hide Specific UI" always closes that small popup.
- **Desktop rendering**: anchored to the bottom of the PC window (not the video rectangle); instantly jumps above the bottom UI when it appears, and smoothly slides back only after the bottom UI has fully disappeared; keeps original scale/wrapping/bottom gap.
- **VR rendering**:
  - When arm UI is visible: floats above the bottom UI; when arm UI is hidden: drops to the bottom of the arm UI keeping its original gap;
  - Floating screen Bottom: inside the bottom of the screen; Hanging: below the screen on the same plane (~10% of screen height), not covering the screen;
  - Only one render is performed (no duplicate-then-hide);
  - When CC subtitles are displayed, the centered "Immersive Viewing + screen name" title in the VR arm UI is hidden.
- **Remembered subtitle**: the last chosen subtitle is remembered, preferring same key → language → label → any random available subtitle; only an explicit off choice disables it; if a video has no subtitles yet, the preference stays enabled and auto-selects on the next video with subtitles.

---

## Danmaku

- Toggle with `D`; settings mirror VideoPlayer: display range, block rolling/fixed/colored danmaku, density presets, speed presets, opacity (20%–100%), scale, bottom guard, etc.
- Desktop danmaku uses the whole window as its canvas so rolling comments enter from the real left edge and leave at the real right edge even for portrait/letterboxed videos; VR 360 sphere does not add this mod's danmaku.
- Danmaku and CC subtitles use an isolated offscreen layer composited immediately, always above the video and below all viewer UI, unaffected by Modern UI's text engine or ImmediatelyFast's GUI batching.

---

## Overhead State and Sync

- While watching, the glasses in your hand are hidden from other players; a glasses model appears on your head with yellow "Immersive Viewing..." text above your name.
- State syncs only to players tracking you; restored on exit or abnormal exit.
- Wearing glasses in the Curios head slot shows the head model but not the text; if a server forces them into the helmet slot, they render in the vanilla helmet style.
- In VR, the local player's own head glasses model is not rendered (other players still see it), avoiding blocking the view.
- Network payloads: `immersive_viewing:watch_state` (C2S) and `immersive_viewing:watch_state_sync` (S2C); the S2C payload is registered on the common side so singleplayer, LAN, and dedicated servers all sync properly.

---

## VR Mode (Vivecraft)

Install Vivecraft (1.21.1 NeoForge) and enable VR on the client; entering the viewer enables VR mode. Without Vivecraft or without VR enabled, desktop functions are unaffected.

### Floating Screen Defaults (fresh config)

| Setting | Default | Notes |
| --- | --- | --- |
| Floating screen visible | **Shown** | `vrScreenHidden = false` |
| Arm UI | **Shown** | `vrArmUiHidden = false` (VR only) |
| Follow mode | **Follow** | `vrFollow = true` |
| Follow feel | **Soft** | `vrFollowSoft = true` |
| Soft delay | **0.18 s** | range 0.05–0.50 s |
| Screen distance | **2.5 m** | range 1–10 m, follow mode only; actual = value × world scale (min 0.5) |
| Screen size | **1.0×** | range 0.4–10×; actual = value × world scale |
| Allow movement | **Off** | `vrAllowMove = false`; enables left-stick move / right-stick turn |
| Floating-screen CC subtitles | **Bottom** | `vrSubtitleScreen = 1` (0 off / 1 bottom / 2 hanging) |
| Arm-UI CC subtitles | **On** | `vrSubtitleArm = true` |
| Fixed-mode pose | **None** | `vrFixedPoses` empty; first switch to fixed captures current pose |

> Legacy config migration preserves old values (for example `vrScreenHidden = true` if you previously clicked Hide Floating Screen), so new defaults do not overwrite old configs. To restore defaults delete the config or edit it.

### Screen and View

- On entering, the current screen becomes a stereo video screen floating in the world:
  - Follows the head by default, convenient for lying down / turning around;
  - Not occluded by blocks or models (visible through walls);
  - Supports 2D/3D per-eye split (SBS 3D videos look stereoscopic in VR).
- **Follow mode**:
  - Position is rigidly anchored in front of the head at `distance × world scale`; no trailing while walking and distance does not change while turning;
  - Orientation defaults to soft follow: exponential smoothing with time constant = delay in seconds (larger = slower / less motion sickness); rigid follow locks orientation to the head.
- **Fixed mode**:
  - Screen stays at a world position; first switch captures the current pose (in soft follow it captures the slightly delayed pose, avoiding a snap);
  - Grip drag: hold grip on either controller; the screen rigidly follows that controller's position and full rotation; release to leave it there;
  - Pose saved per screen relative to player feet + body yaw.

### VR & Floating Screen Settings Panel

Open "VR & Floating Screen Settings" in the arm UI:

- **Screen distance**: 1.0–10.0 m (`Distance (follow mode only): x.x m`); disabled/gray in fixed mode with a reason tooltip (follow mode only).
- **Screen size**: 0.4×–10.0× (`Size: x.x×`); tooltip includes the yellow tip `You can also close this window, aim the right hand at the screen and press both triggers to resize the screen`.
- **Follow mode**: Follow / Fixed.
- **Reset angle**: bring the screen back in front of you keeping current size (fixed mode only; gray in follow).
- **Upright screen**: keep position, remove tilt/roll (fixed mode only; gray in follow).
- **Follow mode settings**: Rigid / Soft; delay slider 0.05–0.50 s (soft only; gray with hint in rigid).
- **Allow movement**: enables left-stick movement and right-stick turning (respects Vivecraft smooth/snap turn settings).
- **Hide Specific UI**: Hide/Show Arm UI and Hide/Show Floating Screen; settings remembered; PC always shows the arm UI.

### Controls

| Control | Effect |
| --- | --- |
| Grip (either hand) | In fixed mode, hold grip to drag: screen follows the controller rigidly; release to leave it there |
| Aim right hand at screen + hold both triggers | Two-hand resize: move hands apart to enlarge / together to shrink; 0.4×–10.0×, saved. Keeps resizing if aim leaves the screen; releasing either trigger ends it; requires fresh aim + both triggers to start again |
| Head movement | Physical head turn changes view direction |
| Left stick (when Allow Movement on) | Move |
| Right stick (when Allow Movement on) | Turn (follows Vivecraft smooth/snap turn settings) |
| Arm UI click | Arm UI is attached to the hand using Vivecraft's floating GUI; click with the controller pointer; placement follows Vivecraft HUD position/reverse-hand settings |

- While a modal is open: only trigger resize is blocked (any open modal immediately cancels an active resize); grip drag, allowed movement/turning, and normal UI operations are not blocked.
- Inputs follow Vivecraft/SteamVR bindings; if you remap in Vivecraft/SteamVR, the matching move/turn/trigger/grip bindings follow.

### Follow / Fixed Persistence

- Exit remembers the last mode (follow or fixed).
- If the last mode was fixed and the saved pose is within 20 blocks of the player, fixed mode is restored; farther than 20 blocks falls back to follow without deleting the saved pose.
- If you switched to follow before exiting, the next entry stays in follow and does not auto-restore fixed (the saved pose is kept).
- Switching to fixed again overwrites the saved pose.
- Distance and size are remembered globally, not per screen.

### Blocking VR Interactions While Viewing

While the immersive viewer is open, the following mods' actions/interactions are blocked and restored on exit/disconnect:

- **Vivecraft**: all built-in gameplay trackers and interact modules (sneak/jump/climb/swim/teleport/item interaction/hotbar, etc.) are suspended; raw controller poses, `digitalData`/`analogData`, and GUI grip keys read by this mod are preserved;
- **ImmersiveMC**: client tick / click handler and server per-player tickers (hand-to-body armor equip, grabbing, containers, etc.) are frozen via an optional Mixin; automatically inactive if the mod is absent;
- **VR Throwing Extensions**: tracker suspended (prevents accidental throwing/catching);
- **VRC Radial Menu**: tracker suspended and state reset (prevents wheel opening/actions);
- Rendering-only mods such as VRC Nameplate and MirrorSelf are not blocked.

Screen grab drag, allowed movement, and two-trigger resize do not depend on the suspended trackers and keep working.

### Arm UI / Chat / Subtitles

- Arm UI is clickable with Vivecraft's floating GUI pointer.
- "Hide Specific UI" can separately toggle arm UI and floating screen; toggling the arm UI always closes that small popup, while the floating-screen toggle keeps it open.
- After hiding the arm UI you can show it again with the eye button at bottom-right.
- VR chat bar appears above the arm UI bottom area (flush at the bottom when arm UI hidden); message settings are shared with desktop.
- VR subtitle targets are described in the CC Subtitles section; the centered title hides while CC subtitles are visible.
- The local player's own head glasses model is not rendered in VR; other players still see it.

---

## Default Config Options (`config/immersive_viewing.json`)

| Field | Default | Meaning |
| --- | --- | --- |
| `configVersion` | `2` | Config migration version |
| `audioExclusive` | `false` | Screen audio exclusive |
| `debug` | `false` | Debug mode (show all buttons) |
| `debugVrUi` | `false` | Use VR UI in debug (requires debug) |
| `fit` / `stereo` | `{}` empty | Local screen fit / video type overrides |
| `vrFollow` | `true` | Follow mode |
| `vrFollowSoft` | `true` | Soft follow |
| `vrSoftDelay` | `0.18` | Soft delay (seconds) |
| `vrDistance` | `2.5` | Follow distance (1–10 m) |
| `vrSize` | `1.0` | Screen size (0.4–10×) |
| `vrScreenHidden` | `false` | Hide floating screen |
| `vrArmUiHidden` | `false` | Hide arm UI |
| `vrAllowMove` | `false` | Allow VR movement/turning |
| `chatDisplayMode` | `3` | Show all messages (0 off / 1 chat / 2 system / 3 all) |
| `chatLatestOnly` | `false` | Normal length (all messages in lifetime) |
| `chatLatestCount` | `2` | Latest N only (1–7) |
| `chatDisplayLength` | `-1` | Legacy migrated field (saved as -1) |
| `letterboxBg` | `0` | Desktop empty-area background: 0 black / 1 white / 2 transparent |
| `vrSubtitleScreen` | `1` | Floating-screen subtitles: 0 off / 1 bottom / 2 hanging |
| `vrSubtitleArm` | `true` | Arm-UI subtitles |
| `ccSubtitleEnabled` | `false` | Remembered subtitle selection |
| `ccSubtitleKey` / `Label` / `Language` | `""` | Remembered subtitle identity |
| `vrFixedPoses` | `{}` empty | Per-screen saved fixed poses |

- Invalid/out-of-range values are clamped on load (distance 1–10, size 0.4–10, delay 0.05–0.50, latest count 1–7, subtitle target 0–2, letterbox 0–2, etc.).
- Legacy config auto-migration: scans the config directory for a JSON containing `vrSoftDelay`, `vrFixedPoses`, and `chatLatestCount`, then copies it to the new filename without hard-coding the old namespace string.
- Configs with `configVersion < 2` get `vrSubtitleScreen = 1` (bottom) and `vrSubtitleArm = true`.

---

## Namespace Change Notes

- Mod ID / resource & data namespaces / item ID / recipe / Curios tag / models & textures / translation keys / network payload IDs / mixin config name / config filename all migrated to `immersive_viewing`.
- Old items `videoplayer_immersiveviewing:immersive_glasses` become invalid; destroy them before updating and craft the new `immersive_viewing:immersive_glasses`.
- Client and server must be updated together; server plugins / AutoModpack configs that hard-code the old modId or item ID need updating.
- Old local config files are auto-migrated to the new filename to preserve settings.

---

## Notes and Known Limitations

- Requires VideoPlayer 2.0.4+; both server and client need this mod for full functionality (especially overhead state sync and the viewer).
- Global lock is on by default every entry; adjusting items that affect other players requires holding Q for 2 seconds and having the corresponding permission.
- Desktop 3D videos show the left-eye frame only; 360 sphere remains flat on the VR floating screen.
- "Pause Client Video" pauses only this client's decoding; server progress and other players are unaffected.
- In Normal length mode Message Display takes the latest 10 vanilla messages; in Latest N mode it takes N; older messages are not imported.
- Temporary Observe is desktop-only; VR has no top-right observe button.
- VR requires Vivecraft with VR enabled on the client; otherwise desktop features work normally.
- Fixed floating-screen poses restore only when within 20 blocks; distance/size are global.
- Quality/subtitles on some platforms may require signing in to the platform account; `/videoplayer boot` is provided by VideoPlayer.

---

## FAQ

**Q: Why can't I see the glasses and "Immersive Viewing..." on other players?**  
A: Make sure the server also has this mod and both sides use the new version (namespace changed), and that the player is within tracking range.

**Q: Why doesn't pressing E start Temporary Observe?**  
A: If E is bound to a movement key, the E observe shortcut is auto-disabled with a red explanation; use the top-right observe button (hold left click) or rebind your movement key.

**Q: Why is there no 3D stereo on desktop?**  
A: Stereo is VR-only; desktop shows the left-eye frame.

**Q: How do I open chat and send messages while watching fullscreen?**  
A: Press `T` or click the top-bar chat icon for full Message Display; right-click the chat icon or press `Enter` on desktop for quick input; new players default to showing all messages (Display Type "All messages", Normal length).

**Q: Why can't I change global Screen Fit while the global lock is on?**  
A: The two global Screen Fit options are subject to the global lock; hold `Q` for 2 seconds to unlock, then they change and apply correctly. Local Screen Fit and Follow Global are not locked.

**Q: A video with subtitles shows "No subtitles available"?**  
A: Some platforms may require signing in to the platform account to activate subtitles. Sign in and reopen the video/subtitle menu; if still empty while signed in, the video truly has no available subtitles.

**Q: Danmaku covers UI / is covered by UI?**  
A: Current versions render danmaku and CC subtitles in an isolated offscreen layer above the video and below all UI, unaffected by Modern UI / ImmediatelyFast batching.

**Q: The VR floating screen disappeared?**  
A: Check "Hide Specific UI → Show Floating Screen"; config migration preserves an old `vrScreenHidden=true`, so set it back to `false` or delete the config to recreate defaults.

**Q: Can putting my hand near my head equip the glasses into the helmet slot in VR?**  
A: The glasses are no longer vanilla `Equippable` and cannot be equipped into the helmet slot by right-click/gesture; ImmersiveMC / Vivecraft interactions are also blocked while viewing. Server forced-head easter eggs still put them in the helmet slot and render them in vanilla helmet style.

**Q: The VR floating screen blocks my face or is in an awkward spot?**  
A: Open "VR & Floating Screen Settings" in the arm UI to adjust distance/size; switch to Fixed Mode and use the grip button to place it; the pose is remembered on exit. If you feel dizzy, try Soft follow or increase the delay.

---

## Changelog

### v1.0.0 (current)

- Fullscreen immersive viewer, top/bottom toolbars, global lock & permissions, Temporary Observe, play queue, screen switching, Screen Fit (local/global).
- Immersive Viewing Glasses item & recipe (Curios head slot only, enchantable, works while sneaking, preserves forced vanilla helmet rendering).
- Message Display: display type/length, new-player default show-all, vanilla chat takeover, input box & quick send modal, VR swipe gesture, vanilla fade and anti-flash fixes.
- CC Subtitles: desktop/VR arm/floating screen targets, bottom/hanging, subtitle memory, login hints and tooltips.
- Danmaku: full settings, offscreen layering fix.
- VR: floating screen / arm UI, rigid/soft follow, fixed pose persistence, grip drag, two-trigger resize (0.4–10×), distance 1–10 m, allow movement/turning, interaction blocking (Vivecraft / ImmersiveMC / VR Throwing Extensions / VRC Radial Menu).
- Server sync: `watch_state_sync` registered on the common side, fixing dedicated-server errors.
- Namespace migration: `immersive_viewing`.

---

## Links and Credits

- Repository: https://github.com/JuwellSD/VideoPlayer-ImmersiveViewing
- VideoPlayer: [Modrinth](https://modrinth.com/mod/videoplayer) | [MCMod](https://www.mcmod.cn/class/20565.html) | by squi2rel
- Thanks to the VideoPlayer author and community for the mod and APIs.
