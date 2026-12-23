package com.juwelsd.vpimmersive.client;

import com.github.squi2rel.vp.ClientPacketHandler;
import com.github.squi2rel.vp.ClientPermissionCache;
import com.github.squi2rel.vp.ScreenRenderer;
import com.github.squi2rel.vp.VideoPlayerClient;
import com.github.squi2rel.vp.danmaku.ClientDanmakuController;
import com.github.squi2rel.vp.danmaku.ClientDanmakuRenderer;
import com.github.squi2rel.vp.danmaku.ClientSubtitleController;
import com.github.squi2rel.vp.danmaku.ClientDanmakuController;
import com.github.squi2rel.vp.permission.VideoPermissionAction;
import com.github.squi2rel.vp.provider.VideoInfo;
import com.github.squi2rel.vp.video.ClientVideoArea;
import com.github.squi2rel.vp.video.ClientVideoScreen;
import com.github.squi2rel.vp.video.IVideoPlayer;
import com.github.squi2rel.vp.video.MetaValue;
import com.github.squi2rel.vp.video.ScreenMetadata;
import com.github.squi2rel.vp.video.ScreenSurface;
import com.github.squi2rel.vp.video.VideoScreen;
import com.juwelsd.vpimmersive.network.WatchStatePayload;
import net.minecraft.ChatFormatting;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.joml.Matrix4f;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;
import net.minecraft.client.KeyMapping;
import com.mojang.blaze3d.platform.InputConstants;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/**
 * Fullscreen immersive viewer: video + danmaku/subtitle previews, auto-hiding top/bottom
 * toolbars, global lock, screen switcher, temporary observation, queue window and an
 * in-place danmaku settings panel.
 */
public class ImmersiveScreenScreen extends Screen {
    // ---- layout constants
    private static final int TOP_BAR_H = 60;
    private static final int BOTTOM_BAR_H = 86;
    private static final int BTN = 18;
    private static final int ROW_Y_OFFSET = 30;
    private static final int PROGRESS_X = 12;
    private static final int PROGRESS_W_MARGIN = 150;
    private static final int SLIDER_VOL_W = 70;
    private static final int SLIDER_BRI_W = 60;

    // ---- panel palette (matches base VpUiTheme)
    private static final int PANEL_BG = 0xE0101520;
    private static final int PANEL_BORDER = 0xFF4B5D78;
    private static final int NODE_BODY = 0xFF1A2230;
    private static final int SELECTED_BG = 0xFF2B3A55;
    private static final int TEXT = 0xFFF6F7FB;
    private static final int TEXT_DIM = 0xFF8A96A8;
    private static final int ACCENT = 0xFFFFCC55;
    private static final int LOCKED = 0xFF55606E;
    private static final int TRACK = 0xFF2A3345;
    private static final int MENU_TITLE = 0xFFE05A4A;
    private static final int LOCK_RING = 0xFFFFCC55;

    // ---- danmaku settings (mirrors base VideoManagementScreen)
    private static final int[] DANMAKU_RANGE_OPTIONS = {25, 50, 75, 100};
    private static final String[] DANMAKU_SPEED_KEYS = {
            "gui.videoplayer_immersiveviewing.danmaku.speed.slowest",
            "gui.videoplayer_immersiveviewing.danmaku.speed.slow",
            "gui.videoplayer_immersiveviewing.danmaku.speed.medium",
            "gui.videoplayer_immersiveviewing.danmaku.speed.fast",
            "gui.videoplayer_immersiveviewing.danmaku.speed.fastest"
    };
    private static final String[] DANMAKU_DENSITY_KEYS = {
            "gui.videoplayer_immersiveviewing.danmaku.density.normal",
            "gui.videoplayer_immersiveviewing.danmaku.density.more",
            "gui.videoplayer_immersiveviewing.danmaku.density.overlap"
    };

    private static final String[] ICON_IDS = {"quality", "danmaku", "danmaku_settings", "cc", "manage", "queue", "video_type", "surface", "fit", "audio"};

    // ---- 18x18 pixel icons (exported from tools/icon-editor.html; '#' = state tint, 'a'.. = palette)
    private static final String[] ICON_LOCK = {
            "..................",
            "..................",
            "..................",
            "..................",
            "......######......",
            "......######......",
            "......######......",
            "......######......",
            ".....########.....",
            ".....########.....",
            ".....###aa###.....",
            ".....###aa###.....",
            ".....########.....",
            ".....########.....",
            "..................",
            "..................",
            "..................",
            "..................",
    };
    private static final int[] ICON_LOCK_PALETTE = {
            0xFF10151F,
    };

    private static final String[] ICON_LOCK_LOCKED = {
            "..................",
            "..................",
            "..................",
            "..................",
            "......######......",
            "......#....#......",
            "......#....#......",
            "......#....#......",
            ".....########.....",
            ".....########.....",
            ".....###..###.....",
            ".....###..###.....",
            ".....########.....",
            ".....########.....",
            "..................",
            "..................",
            "..................",
            "..................",
    };

    private static final String[] ICON_LOCK_UNLOCKED = {
            "..................",
            "..................",
            "..................",
            "..................",
            ".........#####....",
            ".........#...#....",
            ".........#...#....",
            ".........#...#....",
            "....########......",
            "....########......",
            "....###..###......",
            "....###..###......",
            "....########......",
            "....########......",
            "..................",
            "..................",
            "..................",
            "..................",
    };

    private static final String[] ICON_AUDIO = {
            "..................",
            "..................",
            "..................",
            "..................",
            "........#.........",
            ".......##.........",
            "......###.........",
            ".....####..#.#....",
            "...######.#.#.#...",
            "...######.#...#...",
            ".....####.#...#...",
            "......###.........",
            ".......##.........",
            "........#.........",
            "..................",
            "..................",
            "..................",
            "..................",
    };

    private static final String[] ICON_MANAGE = {
            "..................",
            "..................",
            "..................",
            "..................",
            "..........##......",
            ".........##.......",
            ".........##..#....",
            ".........#####....",
            "........#####.....",
            ".......###........",
            "......###.........",
            ".....###..........",
            "....###...........",
            "....##............",
            "..................",
            "..................",
            "..................",
            "..................",
    };

    private static final String[] ICON_QUEUE = {
            "..................",
            "..................",
            "..................",
            "..................",
            "....##.#######....",
            "....##.#######....",
            "..................",
            "..................",
            "....##.#######....",
            "....##.#######....",
            "..................",
            "..................",
            "....##.#######....",
            "....##.#######....",
            "..................",
            "..................",
            "..................",
            "..................",
    };

    private static final String[] ICON_DANMAKU_SETTINGS = {
            "..................",
            "..................",
            "..................",
            "..................",
            "...#######........",
            "...#######........",
            "...##....#........",
            "...#######.##.....",
            ".....##....#......",
            "......#....#..#...",
            ".......#..#####...",
            ".........###......",
            "........###.......",
            "........##........",
            "..................",
            "..................",
            "..................",
            "..................",
    };

    private static final String[] ICON_CC = {
            "..................",
            "..................",
            "..................",
            "..................",
            "..................",
            "..................",
            "....####...####...",
            "...#####..#####...",
            "...##.....##......",
            "...##.....##......",
            "...#####..#####...",
            "....####...####...",
            "..................",
            "..................",
            "..................",
            "..................",
            "..................",
            "..................",
    };

    private static final String[] ICON_PAUSE = {
            "..................",
            "..................",
            "..................",
            "..................",
            ".....###..###.....",
            ".....###..###.....",
            ".....###..###.....",
            ".....###..###.....",
            ".....###..###.....",
            ".....###..###.....",
            ".....###..###.....",
            ".....###..###.....",
            ".....###..###.....",
            ".....###..###.....",
            "..................",
            "..................",
            "..................",
            "..................",
    };
    private static final String[] ICON_CHAT = {
            "..................",
            "..................",
            "..................",
            "..................",
            "..................",
            ".....########.....",
            "....##########....",
            "....##.#.#..##....",
            "....##########....",
            "....##.#..#.##....",
            "....##########....",
            ".....########.....",
            "......#...........",
            ".....#............",
            "..................",
            "..................",
            "..................",
            ".................."
    };

    private static final String[] ICON_SEND = {
            "..................",
            "..................",
            "..................",
            "..................",
            ".......#######....",
            ".......#.....#....",
            "........#....#....",
            ".........#...#....",
            "........#.#..#....",
            ".......#.#.#.#....",
            "......#.#...##....",
            ".....#.#..........",
            "....###...........",
            ".....#............",
            "..................",
            "..................",
            "..................",
            "..................",
    };
    private static final String[] ICON_PLAY = {
            "..................",
            "..................",
            "..................",
            "..................",
            ".....##...........",
            ".....##...........",
            ".....####.........",
            ".....######.......",
            ".....########.....",
            ".....########.....",
            ".....######.......",
            ".....####.........",
            ".....##...........",
            ".....##...........",
            "..................",
            "..................",
            "..................",
            "..................",
    };

    private static final String[] ICON_EYE = {
            "..................",
            "..................",
            "..................",
            "..................",
            "..................",
            "..................",
            "......######......",
            "......######......",
            "....####aa####....",
            "....####aa####....",
            "......######......",
            "......######......",
            "..................",
            "..................",
            "..................",
            "..................",
            "..................",
            "..................",
    };
    private static final int[] ICON_EYE_PALETTE = {
            0xFF10151F,
    };

    private final ClientVideoScreen target;
    private final ClientVideoArea area;

    private boolean globalLocked = true;
    private boolean observingHold = false;
    private boolean audioExclusive;
    private boolean toolbarVisible = false;
    private float fade;
    /** Desktop CC subtitle lift animation: snaps to 1 while bottom UI is visible, smoothly returns after it is gone. */
    private float subtitleLift;
    private long lastRenderNanos;
    private long lastMouseMoveNanos;
    private long toolbarEntryUntil;
    private double lastMouseX = -1, lastMouseY = -1;
    private boolean cursorHidden = false;
    private double observeCursorX, observeCursorY;
    /** Vanilla HUD hiding while the viewer is open (restored on close/disconnect). */
    private static boolean savedHideGui = false;
    private static boolean hideGuiOverridden = false;

    // popup menu
    private String openMenu = null;
    private int popupX, popupY;
    private int[] popupBounds = null;
    private final List<PopupRow> popupRows = new ArrayList<>();

    // modal panels
    private boolean danmakuPanelOpen = false;
    private int dmX, dmY, dmW, dmH;
    private String dmSliderDrag = "";

    private boolean queueOpen = false;
    private int qX, qY, qW, qH;
    private EditBox queueInput;
    private int queueScroll = 0;

    // VR floating-screen settings panel
    private boolean vrSettingsOpen = false;
    private int vrX, vrY, vrW, vrH;
    private String vrSliderDrag = "";
    private boolean armUiHidden = false;
    private boolean vrScreenHidden = false;
    private boolean wasVrActive = false;
    /** WASD held states tracked directly because an open Screen swallows KeyMapping ticks. */
    private boolean moveKeyUp, moveKeyDown, moveKeyLeft, moveKeyRight;
    /** Local-only pause: only this client's decoder is paused; other players and the server keep playing. */
    private boolean localPaused = false;
    private IVideoPlayer pausedPlayer;
    /** Screen whose local decoder we paused, so leaving the viewing area can clear it even after closing the UI. */
    private static ClientVideoScreen localPausedScreen;
    private static IVideoPlayer localPausedPlayer;
    private static VideoInfo localPausedInfo;
    /** True once the screen moved on to another playback while we were paused: show placeholder and stay at the start. */
    private static boolean localPauseStale;
    private static boolean localPauseSeekPending;
    /** Transient "resumed at global position" notice after pressing play. */
    private static String pauseNoticeText;
    private static long pauseNoticeUntilNanos;
    /** General shortcut feedback toast (shown at the old top-bar-under position for 2 seconds). */
    private static String toastText;
    private static long toastUntilNanos;
    /** Q hold-to-unlock tracking. */
    private long lockHoldStartNanos;
    private boolean lockHoldActive;
    /** Physical Q key state, so key-repeat events after a hold-unlock do not instantly re-lock. */
    private boolean lockQHeld;
    /** E hold-to-observe via keyboard. */
    private boolean observeKeyHeld;
    private boolean observeByMouse;
    /** Pending keyboard seek: target ms and deadline. */
    private long pendingSeekTargetMs = -1L;
    private long pendingSeekDeadlineNanos;
    private static final long SEEK_DEBOUNCE_NANOS = 2_000_000_000L;
    /** When the pause state was changed via the keyboard shortcut (persistent status), vs mouse (fades with UI). */
    private boolean pauseViaKey;
    /** Popup/list keyboard navigation. */
    private int popupKeyIndex = -1;
    private boolean popupKeyMode;
    /** Physical key-down state per key code: filters GLFW auto-repeat without blocking fast re-taps. */
    private final boolean[] keyHeldDown = new boolean[512];

    // ---- chat display (消息管理)
    private static final long CHAT_LIFETIME_NANOS = 10_000_000_000L;
    private static final int CHAT_LINE_HEIGHT = 9;
    private static final int CHAT_MAX_WIDTH = 320;
    private static final int CHAT_MAX_ENTRIES = 200;
    private final List<ChatEntry> chatEntries = new ArrayList<>();
    private boolean chatPanelOpen = false;
    private int chatW, chatH, chatX, chatY;
    private boolean qualityPanelOpen = false;
    private int qualityW, qualityH, qualityX, qualityY;
    private final List<PopupRow> qualityRows = new ArrayList<>();
    private int chatKeySel = -1;
    private int qualityKeySel = -1;
    private boolean chatKeyMode = false;
    private boolean qualityKeyMode = false;
    // chat input modal / quick input modal
    private boolean chatQuickOpen = false;
    private int quickW, quickH, quickX, quickY;
    private EditBox chatInput;
    private EditBox quickChatInput;
    private boolean chatInputAdded = false;
    private boolean quickChatInputAdded = false;
    private boolean vanillaChatTakenOver = false;
    // VR chat-button left-swipe gesture
    private boolean chatDragActive = false;
    private double chatDragStartX = 0;
    private float chatDragOffset = 0f;
    private static TextureTarget chatTarget;
    private static TextureTarget vrSubtitleTarget;
    private boolean vrSubtitleValid = false;
    private float vrSubtitleUMax = 0f;
    private float vrSubtitleVBottom = 0f;
    private float vrSubtitleTopNorm = 0f;
    private float vrSubtitleBottomNorm = 0f;

    private record ChatEntry(Component text, boolean system, long addedNanos) {}
    private record ChatRenderLine(FormattedCharSequence text, double opacity) {}

    /** Called by ClientEvents for chat/system messages received while the viewer is open. */
    void addChatMessage(Component message, boolean system) {
        if (message == null) return;
        chatEntries.add(new ChatEntry(message.copy(), system, System.nanoTime()));
        while (chatEntries.size() > CHAT_MAX_ENTRIES) chatEntries.remove(0);
    }

    // progress dragging
    private double dragProgressMs = -1;

    // tooltip
    private final List<Component> tooltipLines = new ArrayList<>();

    private boolean closing = false;
    private boolean cleanupDone = false;
    private boolean mouseReleasedOnce = false;

    public ImmersiveScreenScreen(ClientVideoScreen target, ClientVideoArea area) {
        super(Component.translatable("gui.videoplayer_immersiveviewing.observe"));
        this.target = target;
        this.area = area;
        this.audioExclusive = ClientConfig.get().audioExclusive;
    }

    public ClientVideoScreen target() {
        return target;
    }

    @Override
    protected void init() {
        ClientState.setActiveScreen(this);
        vrScreenHidden = ClientConfig.get().vrScreenHidden;
        armUiHidden = ClientConfig.get().vrArmUiHidden && VrBridge.isVrActive();
        moveKeyUp = moveKeyDown = moveKeyLeft = moveKeyRight = false;
        java.util.Arrays.fill(keyHeldDown, false);
        ClientVideoScreen current = target.getScreen();
        IVideoPlayer player = current != null ? current.player : null;
        // A local pause survives closing the UI (ESC) but leaves the client decoder under our control.
        localPaused = localPausedScreen != null && localPausedScreen == current
                && player != null && player.isPaused();
        pausedPlayer = localPaused ? player : null;
        // The paused screen moved on to another playback: re-freeze the new decoder at the start
        // and keep showing the placeholder until the player explicitly presses play.
        if (localPausedScreen == current && player != null && localPauseStale) {
            localPausedPlayer = player;
            localPaused = true;
            pausedPlayer = player;
            try { player.pause(true); } catch (Throwable ignored) {}
            if (localPauseSeekPending && player.canSetProgress() && player.getProgress() > 50) {
                try {
                    player.setProgress(0L);
                    localPauseSeekPending = false;
                } catch (Throwable ignored) {
                }
            }
        }
        VrBridge.enter();
        hideVanillaGui();
        if (minecraft != null && minecraft.player != null) {
            ClientState.setWatching(minecraft.player.getUUID(), true);
        }
        globalLocked = true;
        cleanupDone = false;
        subtitleLift = 0f;
        chatDragActive = false;
        chatDragOffset = 0f;
        openMenu = null;
        danmakuPanelOpen = false;
        queueOpen = false;
        toolbarVisible = true;
        fade = 0f;
        lastMouseMoveNanos = System.nanoTime();
        toolbarEntryUntil = lastMouseMoveNanos + 2_000_000_000L;
        PacketDistributor.sendToServer(new WatchStatePayload(true));
        if (audioExclusive) AudioExclusive.apply(target);
        takeoverVanillaChat();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    /** Shows an incoming server/VideoPlayer notice (e.g. skip-vote broadcast) in the top notice slot. */
    static void showExternalNotice(String text) {
        if (text == null || text.isBlank()) return;
        toastText = text;
        toastUntilNanos = System.nanoTime() + 3_000_000_000L;
        pauseNoticeText = null;
    }

    private static void setToast(String text) {
        toastText = text;
        toastUntilNanos = System.nanoTime() + 2_000_000_000L;
        // A new message takes over the single central slot immediately.
        pauseNoticeText = null;
    }

    private boolean isKeyRepeat(int keyCode) {
        int idx = Math.floorMod(keyCode, keyHeldDown.length);
        // GLFW sends keyPressed again (with the repeat action) while a key stays physically down;
        // keyReleased clears this flag, so distinct rapid taps always fire.
        if (keyHeldDown[idx]) return true;
        keyHeldDown[idx] = true;
        return false;
    }

    /** True while some modal window owns the input. */
    boolean anyModalOpen() {
        return danmakuPanelOpen || vrSettingsOpen || queueOpen || chatPanelOpen || qualityPanelOpen || chatQuickOpen;
    }

    private boolean popupKeyboardActive() {
        return openMenu != null;
    }

    private void trackMoveKey(int keyCode, int scanCode, boolean down) {
        Minecraft mc = minecraft != null ? minecraft : Minecraft.getInstance();
        if (mc == null || mc.options == null) return;
        if (mc.options.keyUp.matches(keyCode, scanCode)) moveKeyUp = down;
        if (mc.options.keyDown.matches(keyCode, scanCode)) moveKeyDown = down;
        if (mc.options.keyLeft.matches(keyCode, scanCode)) moveKeyLeft = down;
        if (mc.options.keyRight.matches(keyCode, scanCode)) moveKeyRight = down;
    }

    /** True when one of the player's movement keys is bound to E, disabling the E observe shortcut. */
    private boolean observeKeyConflict() {
        Minecraft mc = minecraft != null ? minecraft : Minecraft.getInstance();
        if (mc == null || mc.options == null) return false;
        int e = GLFW.GLFW_KEY_E;
        return mc.options.keyUp.matches(e, -1) || mc.options.keyDown.matches(e, -1)
                || mc.options.keyLeft.matches(e, -1) || mc.options.keyRight.matches(e, -1);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        trackMoveKey(keyCode, scanCode, true);
        // 1. Modals first
        if (keyCode == 256) { // ESC
            if (queueOpen && queueInput != null && queueInput.isFocused()) {
                queueInput.setFocused(false);
                return true;
            }
            if (chatQuickOpen) { chatQuickOpen = false; return true; }
            if (danmakuPanelOpen) { danmakuPanelOpen = false; return true; }
            if (vrSettingsOpen) { vrSettingsOpen = false; return true; }
            if (chatPanelOpen) { chatPanelOpen = false; return true; }
            if (qualityPanelOpen) { qualityPanelOpen = false; return true; }
            if (openMenu != null) { closePopup(); return true; }
            if (observeKeyHeld) { stopObserveKey(); return true; }
            cancelPendingSeek();
            closeViewer(false);
            return true;
        }
        if (queueOpen && queueInput != null && queueInput.isFocused()) {
            if (queueInput.keyPressed(keyCode, scanCode, modifiers)) return true;
            return true; // input focused: swallow shortcut keys
        }
        if (chatQuickOpen && quickChatInput != null && quickChatInput.isFocused()) {
            if (keyCode == 257 || keyCode == 335) {
                if (!isKeyRepeat(keyCode)) sendChatInput(quickChatInput, true);
                return true;
            }
            if (quickChatInput.keyPressed(keyCode, scanCode, modifiers)) return true;
            return true;
        }
        if (chatPanelOpen && chatInput != null && chatInput.isFocused()) {
            if (keyCode == 257 || keyCode == 335) {
                if (!isKeyRepeat(keyCode)) sendChatInput(chatInput, false);
                return true;
            }
            if (chatInput.keyPressed(keyCode, scanCode, modifiers)) return true;
            return true;
        }
        // 2. Popup keyboard navigation
        if (openMenu != null && !danmakuPanelOpen && !vrSettingsOpen && !queueOpen) {
            if (keyCode == 264 || keyCode == 265) { // DOWN / UP
                movePopupSelection(keyCode == 264 ? 1 : -1);
                return true;
            }
            if (keyCode == 257 || keyCode == 335) { // ENTER / KP_ENTER
                activatePopupSelection();
                return true;
            }
        }
        // 3. VR disables shortcuts
        if (VrBridge.isVrActive()) return super.keyPressed(keyCode, scanCode, modifiers);

        // 4. While observing (holding E or the observe button), all other shortcuts are ignored.
        // WASD is still tracked above for observe-mode walking.
        if (observingHold) {
            return true;
        }
        // Closing the chat settings modal with T works even though it is a modal.
        if (keyCode == 84 && chatPanelOpen) {
            if (!isKeyRepeat(keyCode)) chatPanelOpen = false;
            return true;
        }
        if (keyCode == 70 && qualityPanelOpen) {
            if (!isKeyRepeat(keyCode)) qualityPanelOpen = false;
            return true;
        }
        if (chatPanelOpen && handleChatPanelKey(keyCode)) return true;
        if (qualityPanelOpen && handleQualityPanelKey(keyCode)) return true;
        // 5. Modals open: only allow ESC (handled above) and block other shortcuts
        if (anyModalOpen()) return super.keyPressed(keyCode, scanCode, modifiers);

        // 5b. Confirm the pending keyboard seek immediately with Enter.
        if ((keyCode == 257 || keyCode == 335) && pendingSeekTargetMs >= 0) {
            confirmPendingSeek();
            return true;
        }
        // 5c. Enter outside any modal/popup opens the quick message input modal.
        if ((keyCode == 257 || keyCode == 335) && !isKeyRepeat(keyCode)) {
            openChatQuickInput();
            return true;
        }

        // 6. Hold-to-unlock Q
        if (keyCode == 81) { // Q
            if (!lockQHeld) {
                // First press only: key-repeat events while held are ignored.
                lockQHeld = true;
                if (globalLocked) {
                    lockHoldActive = true;
                    lockHoldStartNanos = System.nanoTime();
                } else {
                    // Instant re-lock on a fresh tap while unlocked.
                    globalLocked = true;
                    setToast(Component.translatable("gui.videoplayer_immersiveviewing.shortcut.locked").getString());
                }
            }
            return true;
        }
        // 7. Hold-to-observe E (auto-disabled when E is one of the player's movement keys)
        if (keyCode == GLFW.GLFW_KEY_E) {
            if (observeKeyConflict()) return true;
            if (!observeKeyHeld) {
                observeKeyHeld = true;
                observingHold = true;
                startObserveKeyLook();
            }
            return true;
        }
        // 8. Shortcut keys (single-press, ignore auto-repeat)
        switch (keyCode) {
            case 32 -> { // SPACE: toggle local pause
                if (!isKeyRepeat(keyCode)) {
                    boolean next = !localPaused;
                    setLocalPaused(next);
                    pauseViaKey = true;
                }
                return true;
            }
            case 67 -> { // C: CC subtitles
                if (!isKeyRepeat(keyCode)) shortcutCycleSubtitles();
                return true;
            }
            case 84 -> { // T: chat display settings
                if (!isKeyRepeat(keyCode)) toggleChatPanel(true);
                return true;
            }
            case 265 -> { // UP: volume +5
                if (!isKeyRepeat(keyCode)) shortcutVolume(5);
                return true;
            }
            case 264 -> { // DOWN: volume -5
                if (!isKeyRepeat(keyCode)) shortcutVolume(-5);
                return true;
            }
            case 266 -> { // PAGE UP: brightness +5
                if (!isKeyRepeat(keyCode)) shortcutBrightness(5);
                return true;
            }
            case 267 -> { // PAGE DOWN: brightness -5
                if (!isKeyRepeat(keyCode)) shortcutBrightness(-5);
                return true;
            }
            case 263 -> { // LEFT: seek -5s (debounced)
                if (!isKeyRepeat(keyCode)) shortcutSeek(-5000L);
                return true;
            }
            case 262 -> { // RIGHT: seek +5s (debounced)
                if (!isKeyRepeat(keyCode)) shortcutSeek(5000L);
                return true;
            }
            case 68 -> { // D: danmaku toggle
                if (!isKeyRepeat(keyCode)) {
                    ClientDanmakuController.toggleGlobal();
                    setToast(Component.translatable("gui.videoplayer_immersiveviewing.shortcut.danmaku",
                            Component.translatable(ClientDanmakuController.isGlobalEnabled()
                                    ? "gui.videoplayer_immersiveviewing.shortcut.on"
                                    : "gui.videoplayer_immersiveviewing.shortcut.off").getString()).getString());
                }
                return true;
            }
            case 70 -> { // F: quality settings
                if (!isKeyRepeat(keyCode)) toggleQualityPanel(true);
                return true;
            }
            case 83 -> { // S: play manage popup
                if (!isKeyRepeat(keyCode)) toggleShortcutPopup("manage");
                return true;
            }
            case 77 -> { // M: audio exclusive
                if (!isKeyRepeat(keyCode)) {
                    audioExclusive = !audioExclusive;
                    ClientConfig.get().audioExclusive = audioExclusive;
                    ClientConfig.get().save();
                    if (audioExclusive) AudioExclusive.apply(target);
                    else AudioExclusive.restore();
                    setToast(Component.translatable("gui.videoplayer_immersiveviewing.shortcut.audio",
                            Component.translatable(audioExclusive
                                    ? "gui.videoplayer_immersiveviewing.shortcut.on"
                                    : "gui.videoplayer_immersiveviewing.shortcut.off").getString()).getString());
                }
                return true;
            }
            default -> { }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        trackMoveKey(keyCode, scanCode, false);
        keyHeldDown[Math.floorMod(keyCode, keyHeldDown.length)] = false;
        if (keyCode == 81) {
            // Releasing early cancels the ring; full 2-second hold already unlocks in render().
            lockQHeld = false;
            lockHoldActive = false;
            return true;
        }
        if (keyCode == 69 && observeKeyHeld) {
            stopObserveKey();
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    private void closePopup() {
        openMenu = null;
        popupBounds = null;
        popupRows.clear();
        popupKeyMode = false;
        popupKeyIndex = -1;
    }

    private void toggleShortcutPopup(String id) {
        stopObserveKey();
        if (id.equals(openMenu)) {
            closePopup();
            return;
        }
        // close other panels
        danmakuPanelOpen = false;
        vrSettingsOpen = false;
        if (queueOpen) closeQueueWindow();
        openMenu = id;
        popupKeyMode = true;
        popupKeyIndex = -1;
        int top = height - BOTTOM_BAR_H;
        popupX = Math.max(4, Math.min(width - 160, iconX(id)));
        popupY = top - 90;
    }

    private void toggleChatPanel(boolean viaKeyboard) {
        stopObserveKey();
        if (chatPanelOpen) {
            chatPanelOpen = false;
            return;
        }
        openMenu = null;
        popupBounds = null;
        popupRows.clear();
        danmakuPanelOpen = false;
        vrSettingsOpen = false;
        if (queueOpen) closeQueueWindow();
        chatQuickOpen = false;
        ensureChatInputs();
        chatInput.setValue("");
        chatInput.setFocused(false);
        chatPanelOpen = true;
        chatKeyMode = viaKeyboard;
        chatKeySel = viaKeyboard ? Mth.clamp(ClientConfig.get().chatDisplayMode, 0, 3) : -1;
        computeChatPanel();
    }

    private void movePopupSelection(int dir) {
        if (openMenu == null) return;
        List<MenuItem> items = menuItems(openMenu);
        List<Integer> selectable = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            MenuItem it = items.get(i);
            if (it.kind() == MenuItem.OPTION && !it.disabled()) selectable.add(i);
        }
        if (selectable.isEmpty()) return;
        int curPos = selectable.indexOf(popupKeyIndex);
        int nextPos = curPos < 0 ? (dir > 0 ? 0 : selectable.size() - 1)
                : Math.floorMod(curPos + dir, selectable.size());
        popupKeyIndex = selectable.get(nextPos);
    }

    private void activatePopupSelection() {
        if (openMenu == null || popupKeyIndex < 0) return;
        List<MenuItem> items = menuItems(openMenu);
        if (popupKeyIndex >= items.size()) return;
        MenuItem it = items.get(popupKeyIndex);
        if (it.kind() != MenuItem.OPTION || it.disabled()) return;
        String action = it.action();
        String id = openMenu;
        // For cc menu items have no action (use index); handle index explicitly
        int idx = popupKeyIndex;
        onMenuClick(id, idx, action);
    }

    private void startObserveKeyLook() {
        observeByMouse = false;
        startObserveCursor();
    }

    private void stopObserveKey() {
        observeKeyHeld = false;
        observingHold = false;
        observeByMouse = false;
        forceCursorNormal();
    }

    private void shortcutVolume(int delta) {
        ClientVideoScreen cur = target.getScreen();
        if (cur == null) return;
        int v = Mth.clamp(VolumeCompat.get(cur) + delta, 0, 100);
        VolumeCompat.set(cur, v);
        setToast(Component.translatable("gui.videoplayer_immersiveviewing.shortcut.volume", String.valueOf(v)).getString());
    }

    private void shortcutBrightness(int delta) {
        if (VideoPlayerClient.config == null) return;
        int v = Mth.clamp(VideoPlayerClient.config.brightness + delta, 0, 100);
        VideoPlayerClient.config.brightness = v;
        try { VideoPlayerClient.saveConfig(); } catch (Throwable ignored) {}
        setToast(Component.translatable("gui.videoplayer_immersiveviewing.shortcut.brightness", String.valueOf(v)).getString());
    }

    private void shortcutSeek(long deltaMs) {
        ClientVideoScreen playback = target.getScreen();
        if (playback == null) return;
        if (!canSeek(playback)) {
            if (globalLocked) setToast(Component.translatable("gui.videoplayer_immersiveviewing.progress_locked_hint").getString());
            return;
        }
        if (globalLocked) {
            setToast(Component.translatable("gui.videoplayer_immersiveviewing.progress_locked_hint").getString());
            return;
        }
        IVideoPlayer player = playback.player;
        long total = player != null ? Math.max(0L, player.getTotalProgress()) : 0L;
        long base = pendingSeekTargetMs >= 0 ? pendingSeekTargetMs : globalScreenProgress(playback);
        long guard = Math.min(1000L, Math.max(1L, total / 20L));
        long target = Mth.clamp(base + deltaMs, 0L, Math.max(0L, total - guard));
        pendingSeekTargetMs = target;
        pendingSeekDeadlineNanos = System.nanoTime() + SEEK_DEBOUNCE_NANOS;
        dragProgressMs = target;
        // Temporarily show bottom UI while adjusting
        toolbarEntryUntil = System.nanoTime() + 500_000_000L;
    }

    private void cancelPendingSeek() {
        pendingSeekTargetMs = -1L;
    }

    /** Enter during the pending-seek window jumps immediately instead of waiting for the 2s idle timer. */
    private void confirmPendingSeek() {
        long targetMs = pendingSeekTargetMs;
        if (targetMs < 0) return;
        pendingSeekTargetMs = -1L;
        dragProgressMs = -1;
        ClientVideoScreen playback = target.getScreen();
        if (playback == null || !canSeek(playback) || globalLocked) return;
        applySeek(playback, targetMs);
        setToast(Component.translatable("gui.videoplayer_immersiveviewing.shortcut.seeked",
                String.valueOf(targetMs / 60000L), String.valueOf((targetMs / 1000L) % 60L)).getString());
    }

    private long lastSeekUiHoldNanos;
    private boolean seekUiHold;

    private void shortcutCycleSubtitles() {
        ClientVideoScreen playback = target.getScreen();
        ClientSubtitleController sub = playback != null ? playback.subtitles() : null;
        if (sub == null || !sub.availableForCurrentVideo()) {
            setToast(Component.translatable("gui.videoplayer_immersiveviewing.no_subtitle").getString());
            return;
        }
        List<ClientSubtitleController.Option> options = sub.options();
        if (options.isEmpty()) {
            setToast(Component.translatable(sub.catalogLoaded()
                    ? "gui.videoplayer_immersiveviewing.no_subtitle"
                    : "gui.videoplayer_immersiveviewing.subtitle_loading").getString());
            return;
        }
        if (options.size() == 1) {
            // Toggle the only track on/off
            if (sub.hasSelectedTrack()) {
                sub.select("");
                setToast(Component.translatable("gui.videoplayer_immersiveviewing.shortcut.cc_off").getString());
            } else {
                ClientSubtitleController.Option o = options.get(0);
                String lbl = o.label() != null && !o.label().isBlank() ? o.label() : (o.language() == null || o.language().isBlank() ? "CC" : o.language());
                sub.select(o.key());
                setToast(Component.translatable("gui.videoplayer_immersiveviewing.shortcut.cc_on", lbl).getString());
            }
            return;
        }
        // Multiple tracks: open popup for selection
        if ("cc".equals(openMenu)) {
            closePopup();
            return;
        }
        danmakuPanelOpen = false;
        vrSettingsOpen = false;
        if (queueOpen) closeQueueWindow();
        openMenu = "cc";
        popupKeyMode = true;
        popupKeyIndex = -1;
        int top = height - BOTTOM_BAR_H;
        popupX = Math.max(4, Math.min(width - 160, iconX("cc")));
        popupY = top - 90;
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (queueOpen && queueInput != null && queueInput.isFocused()) {
            if (queueInput.charTyped(codePoint, modifiers)) return true;
        }
        if (chatQuickOpen && quickChatInput != null && quickChatInput.isFocused()) {
            if (quickChatInput.charTyped(codePoint, modifiers)) return true;
        }
        if (chatPanelOpen && chatInput != null && chatInput.isFocused()) {
            if (chatInput.charTyped(codePoint, modifiers)) return true;
        }
        return super.charTyped(codePoint, modifiers);
    }

    @Override
    public void onClose() {
        closeViewer(false);
    }

    @Override
    public void removed() {
        // Called by Minecraft before switching to another screen (including the disconnect
        // screen). Just clean up; calling setScreen(null) here would recurse and crash with
        // "Trying to return to in-game GUI during disconnection".
        closing = true;
        finishCleanup();
    }

    /** Cleanup when Minecraft replaced our screen externally; never touch the current screen. */
    void cleanupReplaced() {
        closing = true;
        finishCleanup();
    }

    public void closeViewer(boolean screenRemoved) {
        if (closing) return;
        closing = true;
        // Leaving the viewing area (or the screen being removed) clears the local pause;
        // closing the UI with ESC keeps the local pause state in place.
        if (screenRemoved && localPaused) setLocalPaused(false);
        finishCleanup();
        if (screenRemoved && minecraft != null && minecraft.player != null) {
            minecraft.player.displayClientMessage(Component.translatable("message.videoplayer_immersiveviewing.screen_removed").withStyle(ChatFormatting.YELLOW), true);
        }
        if (minecraft != null) {
            try {
                minecraft.setScreen(null);
            } catch (IllegalStateException ignored) {
                // Disconnection in progress: Minecraft forbids returning to the in-game GUI
                // and will show its own disconnect screen.
            }
        }
    }

    /** Pause or resume only this client's decoder and resync progress from the global playback clock on resume. */
    private void setLocalPaused(boolean paused) {
        ClientVideoScreen playback = target != null ? target.getScreen() : null;
        IVideoPlayer player = pausedPlayer != null ? pausedPlayer : (playback != null ? playback.player : null);
        if (paused) {
            if (player == null || !player.canPause()) {
                localPaused = false;
                pausedPlayer = null;
                return;
            }
            try {
                player.pause(true);
                pausedPlayer = player;
                localPausedScreen = playback;
                localPausedPlayer = player;
                localPausedInfo = playback != null ? playback.currentPlaybackInfo() : null;
                localPauseStale = false;
                localPauseSeekPending = false;
                localPaused = true;
            } catch (Throwable ignored) {
                localPaused = false;
                pausedPlayer = null;
                localPausedScreen = null;
                localPausedPlayer = null;
                localPausedInfo = null;
            }
            return;
        }
        pausedPlayer = null;
        localPaused = false;
        localPauseStale = false;
        localPauseSeekPending = false;
        localPausedInfo = null;
        ClientVideoScreen pausedScreen = localPausedScreen;
        IVideoPlayer pausedOne = localPausedPlayer;
        if (pausedScreen == playback || playback == null) localPausedScreen = null;
        localPausedPlayer = null;
        // Resume whichever player we paused (the screen may now have loaded a different playback).
        IVideoPlayer resumePlayer = pausedOne != null ? pausedOne : player;
        if (resumePlayer == null) return;
        long synced = playback != null ? syncedProgress(playback, resumePlayer) : 0L;
        // Resync this client to the screen's current video: if the original video already ended and the
        // screen started something else, jump to the start of the new video just like a fresh viewer.
        try {
            if (playback != null && resumePlayer.canSetProgress()) {
                // Seek only this client's decoder; the screen's global clock stays untouched.
                resumePlayer.setProgress(synced);
                playback.setProgress(synced);
            }
        } catch (Throwable ignored) {
        }
        try {
            resumePlayer.pause(false);
        } catch (Throwable ignored) {
        }
        setToast(Component.translatable("gui.videoplayer_immersiveviewing.pause.status.resumed",
                String.valueOf(synced / 60000L), String.valueOf((synced / 1000L) % 60L)).getString());
    }

    /** Current global playback position of the screen (keeps ticking while this client is locally paused). */
    private static long globalScreenProgress(ClientVideoScreen playback) {
        if (playback == null) return 0L;
        long total = 0L;
        try {
            if (playback.player != null) total = Math.max(0L, playback.player.getTotalProgress());
        } catch (Throwable ignored) {
        }
        long p;
        if (playback.getStartTime() > 0) {
            p = System.currentTimeMillis() - playback.getStartTime();
        } else {
            p = 0L;
            try {
                if (playback.player != null) p = Math.max(0L, playback.player.getProgress());
            } catch (Throwable ignored) {
            }
        }
        if (total > 0) p = Math.min(p, total);
        return Math.max(0L, p);
    }

    /** Single status slot inside the top bar area: transient toast wins, then pause status. */
    private void drawPauseStatus(GuiGraphics g) {
        long now = System.nanoTime();
        if (toastText != null && now < toastUntilNanos) {
            drawCenterNotice(g, toastText, ACCENT);
            return;
        }
        if (toastText != null) toastText = null;
        boolean paused = localPaused || isLocalPausedScreen(target);
        if (paused) {
            // Keyboard-shortcut pause keeps the status permanently visible; mouse pause fades with the toolbar.
            boolean visible = pauseViaKey || fade > 0.02f;
            if (visible) {
                int alpha = pauseViaKey ? 255 : Math.max(0, Math.min(255, (int) (255 * fade)));
                ClientVideoScreen playback = target != null ? target.getScreen() : null;
                long p = globalScreenProgress(playback);
                String text = Component.translatable("gui.videoplayer_immersiveviewing.pause.status.current",
                        String.valueOf(p / 60000L), String.valueOf((p / 1000L) % 60L)).getString();
                drawCenterNotice(g, text, withAlpha(ACCENT, alpha), alpha);
            }
        }
    }

    private void drawCenterNotice(GuiGraphics g, String text, int color) {
        drawCenterNotice(g, text, color, 255);
    }

    private void drawCenterNotice(GuiGraphics g, String text, int color, int alpha) {
        int tw = font.width(text);
        int cx = width / 2;
        int y = 40;
        int pad = 5;
        int bgA = Math.max(0, Math.min(255, (int) (0xB0 * alpha / 255f)));
        g.fill(cx - tw / 2 - pad, y - 3, cx + tw / 2 + pad, y + font.lineHeight + 2, (bgA << 24) | 0x101520);
        g.drawCenteredString(font, text, cx, y, color);
    }

    /** 2-second shortcut feedback toast, shown in the same top-bar slot and never hidden with the toolbar. */
    private void drawToast(GuiGraphics g) {
        // Drawn as part of drawPauseStatus (single shared slot) so old messages never overlap new ones.
    }

    /** Q hold-to-unlock: force-show the lock button and draw a clockwise progress ring around it. */
    private void drawLockHoldOverlay(GuiGraphics g, long now) {
        if (!lockHoldActive || !globalLocked) return;
        int x = lockButtonX(), y = 10;
        float progress = Mth.clamp((now - lockHoldStartNanos) / 2_000_000_000f, 0f, 1f);
        // Standalone button (independent of the toolbar fade state).
        drawButtonBox(g, x, y, BTN, true, 0xFF2A2F3A);
        drawIconLock(g, x, y, ACCENT);
        // Progress ring drawn OUTSIDE the button so it never blends into the button border:
        // 2px thick, starts at the top-left corner and travels clockwise around the button.
        int pad = 3;
        int rx = x - pad, ry = y - pad, size = BTN + pad * 2;
        int thick = 2;
        int per = size * 4 - thick * 4;
        int target = Math.round(per * progress);
        int remaining = target;
        // top edge left->right
        int seg = size - thick;
        int len = Math.min(remaining, seg);
        if (len > 0) g.fill(rx + thick, ry, rx + thick + len, ry + thick, LOCK_RING);
        remaining -= len;
        // right edge top->bottom
        len = Math.min(Math.max(remaining, 0), seg);
        if (len > 0) g.fill(rx + size - thick, ry + thick, rx + size, ry + thick + len, LOCK_RING);
        remaining -= len;
        // bottom edge right->left
        len = Math.min(Math.max(remaining, 0), seg);
        if (len > 0) g.fill(rx + size - thick - len, ry + size - thick, rx + size - thick, ry + size, LOCK_RING);
        remaining -= len;
        // left edge bottom->top
        len = Math.min(Math.max(remaining, 0), seg);
        if (len > 0) g.fill(rx, ry + size - thick - len, rx + thick, ry + size - thick, LOCK_RING);
        // This standalone overlay redraws the lock button/ring over the top bar; draw the badge
        // last so it appears together with the icon and is never covered by the progress ring.
        drawShortcutBadge(g, x, y, "Q");
    }

    /** Progress this client should show when resuming the given playback. */
    private static long syncedProgress(ClientVideoScreen playback, IVideoPlayer player) {
        long total = player != null ? player.getTotalProgress() : 0;
        long synced = playback.getStartTime() > 0
                ? Math.max(0L, System.currentTimeMillis() - playback.getStartTime()) : 0L;
        if (total > 0) synced = Math.min(synced, total);
        return Math.max(0L, synced);
    }

    private static boolean samePlayback(VideoInfo a, VideoInfo b) {
        if (a == b) return true;
        if (a == null || b == null) return false;
        String ra = a.rawPath() == null ? "" : a.rawPath();
        String rb = b.rawPath() == null ? "" : b.rawPath();
        if (!ra.isEmpty() && !rb.isEmpty()) return ra.equals(rb);
        return java.util.Objects.equals(a.name(), b.name());
    }

    /**
     * Clears/stabilizes a local pause while the UI may be closed.
     * - The original video ended or the screen switched playback: keep our decoder paused, show the
     *   placeholder and park the progress at the start until the player explicitly resumes.
     * - The player left the viewing area or the screen disappeared: clear the pause.
     */
    static void tickLocalPause(Minecraft mc) {
        ClientVideoScreen paused = localPausedScreen;
        if (paused == null) return;
        boolean inViewer = mc.screen instanceof ImmersiveScreenScreen;
        if (!inViewer) {
            boolean stillActive = mc.player != null && paused.area != null
                    && paused.area.inBounds(mc.player.position())
                    && VideoPlayerClient.screens.contains(paused)
                    && !(paused.area instanceof ClientVideoArea ca && ca.removed);
            if (!stillActive) {
                IVideoPlayer p = localPausedPlayer != null ? localPausedPlayer : paused.player;
                try {
                    if (p != null) p.pause(false);
                } catch (Throwable ignored) {
                }
                clearLocalPause();
                return;
            }
        }
        ClientVideoScreen playback = paused.getScreen();
        IVideoPlayer player = playback != null ? playback.player : null;
        if (playback == null || player == null) {
            // Keep the pause pending while the screen is loading its next decoder.
            return;
        }
        VideoInfo info = playback.currentPlaybackInfo();
        if (localPausedPlayer != player) {
            // The screen replaced its decoder: the old video ended and the screen moved on
            // (next item, loop restart, or a server-side playback change). Never follow it:
            // freeze the new decoder at the start and show the placeholder until the player resumes.
            localPausedScreen = playback;
            localPausedPlayer = player;
            localPausedInfo = info;
            localPauseStale = true;
            localPauseSeekPending = true;
        }
        if (!player.isPaused()) {
            try { player.pause(true); } catch (Throwable ignored) {}
        }
        if (localPauseSeekPending && player.canSetProgress() && player.getProgress() > 50) {
            try {
                // Seek the decoder only, keeping the screen's global playback clock untouched
                // so resuming later can still sync to the current global position.
                player.setProgress(0L);
                localPauseSeekPending = false;
            } catch (Throwable ignored) {
            }
        }
    }

    /** True when this screen's local decoder is paused/stale and the viewer should show the placeholder. */
    static boolean isLocalPausedScreen(ClientVideoScreen screen) {
        return screen != null && localPausedScreen == screen && (localPauseStale || localPausedScreenIsPaused(screen));
    }

    private static boolean localPausedScreenIsPaused(ClientVideoScreen screen) {
        IVideoPlayer p = localPausedPlayer != null ? localPausedPlayer : (screen.getScreen() != null ? screen.getScreen().player : null);
        return p != null && p.isPaused();
    }

    static void clearLocalPause() {
        localPausedScreen = null;
        localPausedPlayer = null;
        localPausedInfo = null;
        localPauseStale = false;
        localPauseSeekPending = false;
    }


    private static void hideVanillaGui() {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.options == null) return;
            if (!hideGuiOverridden) {
                savedHideGui = mc.options.hideGui;
                hideGuiOverridden = true;
            }
            mc.options.hideGui = true;
        } catch (Throwable ignored) {
        }
    }

    /** Restores the player's original F1/hideGui state once the viewer is gone. */
    static void restoreVanillaGui() {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (hideGuiOverridden && mc != null && mc.options != null) {
                mc.options.hideGui = savedHideGui;
            }
        } catch (Throwable ignored) {
        }
        hideGuiOverridden = false;
    }

    private void finishCleanup() {
        if (cleanupDone) return;
        cleanupDone = true;
        restoreVanillaGui();
        chatQuickOpen = false;
        chatPanelOpen = false;
        chatDragActive = false;
        chatDragOffset = 0f;
        observingHold = false;
        moveKeyUp = moveKeyDown = moveKeyLeft = moveKeyRight = false;
        VrBridge.exit();
        AudioExclusive.restore();
        ClientState.setActiveScreen(null);
        if (minecraft != null && minecraft.player != null) {
            ClientState.setWatching(minecraft.player.getUUID(), false);
        }
        PacketDistributor.sendToServer(new WatchStatePayload(false));
        try {
            if (minecraft != null && minecraft.mouseHandler != null && minecraft.mouseHandler.isMouseGrabbed()) {
                minecraft.mouseHandler.releaseMouse();
            }
        } catch (Throwable ignored) {
        }
        forceCursorNormal();
    }

    private void forceCursorNormal() {
        cursorHidden = false;
        try {
            if (minecraft != null && minecraft.getWindow() != null) {
                GLFW.glfwSetInputMode(minecraft.getWindow().getWindow(), GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
            }
        } catch (Throwable ignored) {
        }
    }

    /** Start hold-to-observe look: hide and recenter the cursor without grabbing the mouse (grabMouse would close this Screen). */
    private void startObserveLook() {
        observeByMouse = true;
        startObserveCursor();
    }

    private void startObserveCursor() {
        try {
            if (minecraft == null || minecraft.getWindow() == null) return;
            long handle = minecraft.getWindow().getWindow();
            int cx = Math.max(1, minecraft.getWindow().getScreenWidth() / 2);
            int cy = Math.max(1, minecraft.getWindow().getScreenHeight() / 2);
            GLFW.glfwSetCursorPos(handle, cx, cy);
            observeCursorX = cx;
            observeCursorY = cy;
            setCursorHidden(true);
        } catch (Throwable ignored) {
        }
    }

    private void endObserveLook() {
        observingHold = false;
        observeByMouse = false;
        forceCursorNormal();
    }

    /** Poll raw cursor position, rotate the player, and recenter the hidden cursor each frame. */
    private void updateObserveLook(Minecraft mc) {
        try {
            if (mc.getWindow() == null || mc.player == null) {
                endObserveLook();
                return;
            }
            long handle = mc.getWindow().getWindow();
            if (observeByMouse && GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_LEFT) != GLFW.GLFW_PRESS) {
                endObserveLook();
                return;
            }
            double[] px = new double[1], py = new double[1];
            GLFW.glfwGetCursorPos(handle, px, py);
            double dx = px[0] - observeCursorX;
            double dy = py[0] - observeCursorY;
            int cx = Math.max(1, mc.getWindow().getScreenWidth() / 2);
            int cy = Math.max(1, mc.getWindow().getScreenHeight() / 2);
            GLFW.glfwSetCursorPos(handle, cx, cy);
            observeCursorX = cx;
            observeCursorY = cy;
            if (dx == 0 && dy == 0) return;
            dx = Mth.clamp(dx, -300.0, 300.0);
            dy = Mth.clamp(dy, -300.0, 300.0);
            double sens = mc.options.sensitivity().get();
            double f = sens * 0.6 + 0.2;
            double factor = f * f * f * 8.0;
            double dYaw = dx * factor;
            double dPitch = dy * factor;
            if (mc.options.invertYMouse().get()) dPitch = -dPitch;
            mc.player.turn(dYaw, dPitch);
        } catch (Throwable ignored) {
        }
    }

    private void switchTarget(ClientVideoScreen next, ClientVideoArea nextArea) {
        if (next == null || next == target) return;
        closing = true;
        finishCleanup();
        minecraft.setScreen(new ImmersiveScreenScreen(next, nextArea));
    }

    // ================================================================ render

    /** True when the current viewer UI should mimic the VR arm UI (real VR, or debug + Use VR Interface). */
    private boolean vrUiStyle() {
        if (VrBridge.isVrActive()) return true;
        ClientConfig cfg = ClientConfig.get();
        return cfg.debug && cfg.debugVrUi;
    }

    /** In VR-style UI keep popups open after choosing an option (VR clicking is expensive). */
    private void closePopupIfNotVrStyle() {
        if (!vrUiStyle()) {
            openMenu = null;
            popupBounds = null;
            popupRows.clear();
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime();
        float dt = lastRenderNanos == 0 ? 0.016f : Math.min(0.1f, (now - lastRenderNanos) / 1_000_000_000f);
        lastRenderNanos = now;
        tooltipLines.clear();

        // ---- validity
        if (mc.player == null || target == null || !VideoPlayerClient.screens.contains(target) || !(target.area instanceof ClientVideoArea ca)) {
            closeViewer(true);
            return;
        }
        if (ca.removed) {
            closeViewer(true);
            return;
        }
        if (area != null && area != target.area && AudioExclusive.isActive()) {
            AudioExclusive.apply(target);
        }
        applySubtitlePreference();
        syncChatWidgets();
        // Detect a VR -> desktop hot switch and close VR-only floating windows that would
        // otherwise linger (and be unusable) in desktop mode.
        boolean vrNow = VrBridge.isVrActive();
        if (wasVrActive && !vrNow) {
            vrSettingsOpen = false;
            vrSliderDrag = "";
            if ("vr_hide".equals(openMenu)) {
                openMenu = null;
                popupBounds = null;
            }
        }
        wasVrActive = vrNow;
        // Arm-UI hiding is a VR-only preference: on desktop the UI must stay usable, and when VR
        // becomes active again the player's remembered preference takes over.
        if (vrNow || vrUiStyle()) {
            armUiHidden = ClientConfig.get().vrArmUiHidden;
            renderVrMode(g, mouseX, mouseY, partialTick);
            return;
        } else {
            armUiHidden = false;
        }

        // ---- input focus bookkeeping: release the mouse grab once when the viewer takes over
        if (!mouseReleasedOnce && mc.mouseHandler != null && mc.mouseHandler.isMouseGrabbed()) {
            mc.mouseHandler.releaseMouse();
            mouseReleasedOnce = true;
        }

        // ---- fullscreen observation: rotate the camera from raw cursor deltas while left button is held
        if (observingHold) {
            updateObserveLook(mc);
        }

        // ---- mouse activity / cursor hiding
        boolean firstFrame = lastMouseX < 0;
        boolean moved = mouseX != lastMouseX || mouseY != lastMouseY;
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        if (moved) {
            lastMouseMoveNanos = now;
        }
        // Pending keyboard seek: keep the toolbar visible while waiting; apply after 2 seconds idle.
        if (pendingSeekTargetMs >= 0) {
            ClientVideoScreen pendingPlayback = target.getScreen();
            if (pendingPlayback == null || !canSeek(pendingPlayback) || globalLocked) {
                cancelPendingSeek();
                dragProgressMs = -1;
            } else if (now >= pendingSeekDeadlineNanos) {
                long targetMs = pendingSeekTargetMs;
                pendingSeekTargetMs = -1L;
                dragProgressMs = -1;
                applySeek(pendingPlayback, targetMs);
                setToast(Component.translatable("gui.videoplayer_immersiveviewing.shortcut.seeked",
                        String.valueOf(targetMs / 60000L), String.valueOf((targetMs / 1000L) % 60L)).getString());
            } else {
                dragProgressMs = pendingSeekTargetMs;
            }
        }
        boolean nearEdge = mouseY <= TOP_BAR_H || mouseY >= height - BOTTOM_BAR_H;
        // Brief entry hint: show the toolbar when the viewer opens, but once the mouse
        // leaves the top/bottom bars it hides immediately (same as the original behavior).
        if (!firstFrame && moved && !nearEdge) {
            toolbarEntryUntil = 0L;
        }
        boolean entryShow = now < toolbarEntryUntil;
        boolean modalOpen = danmakuPanelOpen || queueOpen || vrSettingsOpen || chatPanelOpen || qualityPanelOpen || chatQuickOpen;
        boolean seekHold = pendingSeekTargetMs >= 0;
        // Lock hold uses its own standalone overlay (lock button + ring), not the whole toolbar.
        if (lockHoldActive && globalLocked && now - lockHoldStartNanos >= 2_000_000_000L) {
            lockHoldActive = false;
            globalLocked = false;
            // lockQHeld stays true until the physical key is released, preventing instant re-lock from key repeat.
            setToast(Component.translatable("gui.videoplayer_immersiveviewing.shortcut.unlocked").getString());
        }
        boolean wantToolbar = !observingHold && (modalOpen || nearEdge || openMenu != null || entryShow || seekHold || observeKeyHeld);
        if (wantToolbar) toolbarVisible = true;
        if (toolbarVisible) {
            fade = wantToolbar ? Math.min(1f, fade + dt * 4f) : Math.max(0f, fade - dt * 2.5f);
            if (fade <= 0f) toolbarVisible = false;
        }
        // CC subtitles: jump above the bottom UI immediately whenever it is present (including
        // while it fades out); only after the bottom UI has completely disappeared do they
        // smoothly slide back down to the bottom.
        if (fade > 0f) {
            subtitleLift = 1f;
        } else if (subtitleLift > 0f) {
            subtitleLift = Math.max(0f, subtitleLift - dt * 2.5f);
        }
        // hide OS cursor after 1s of stillness in the middle of the screen (and always while observing)
        boolean idle = !nearEdge && openMenu == null && !modalOpen;
        if (observingHold || (idle && now - lastMouseMoveNanos > 1_000_000_000L)) {
            setCursorHidden(true);
        } else {
            setCursorHidden(false);
        }

        // ---- fullscreen observation mode: show captured world instead of video
        if (observingHold) {
            drawObservationFull(g);
            return;
        }

        // ---- video + overlays
        drawVideo(g);

        // Chat bar is drawn as an immediate textured layer (see drawChatOverlay) placed after
        // the video and before every UI element so UI backgrounds always cover it.
        drawChatOverlay(g, height, 0, now);

        if (fade > 0.02f) {
            drawTopBar(g, mouseX, mouseY);
            drawBottomBar(g, mouseX, mouseY);
        }
        if (openMenu != null) {
            final int mx = mouseX, my = mouseY;
            compositeOffscreen(g, cg -> drawPopup(cg, mx, my));
        }
        drawLockHoldOverlay(g, now);
        drawPauseStatus(g);
        drawToast(g);
        final int uiMouseX = mouseX, uiMouseY = mouseY;
        final float uiPartial = partialTick;
        // Modal panels are composited offscreen after the toolbars so they cover them cleanly
        // (no need to hide the bottom UI while a modal is open).
        if (danmakuPanelOpen) compositeOffscreen(g, cg -> drawDanmakuPanel(cg, uiMouseX, uiMouseY));
        if (queueOpen) compositeOffscreen(g, cg -> {
            drawQueueWindow(cg, uiMouseX, uiMouseY);
            renderQueueWidgets(cg, uiMouseX, uiMouseY, uiPartial);
        });
        if (vrSettingsOpen) compositeOffscreen(g, cg -> drawVrSettingsPanel(cg, uiMouseX, uiMouseY));
        if (chatPanelOpen) compositeOffscreen(g, cg -> {
            drawChatPanel(cg, uiMouseX, uiMouseY);
            renderChatWidgets(cg, uiMouseX, uiMouseY, uiPartial);
        });
        if (chatQuickOpen) compositeOffscreen(g, cg -> {
            drawChatQuickModal(cg, uiMouseX, uiMouseY);
            renderChatWidgets(cg, uiMouseX, uiMouseY, uiPartial);
        });
        if (qualityPanelOpen) compositeOffscreen(g, cg -> drawQualityPanel(cg, uiMouseX, uiMouseY));

        // ---- observe mini window (hover)
        if (anyModalOpen()) {
            // no mini window while a modal panel is open
        } else if (isInside(mouseX, mouseY, width - BTN - 8, 10, BTN, BTN) && !observingHold) {
            drawObserveMini(g);
        }

        drawTooltip(g, mouseX, mouseY);
    }

    private void drawVideo(GuiGraphics g) {
        drawVideoInto(g, width, height, 0f, effectiveStereo() ? 0.5f : 1f);
    }

    private void drawVideoInto(GuiGraphics g, int w, int h, float u1, float u2) {
        int bg = switch (ClientConfig.get().letterboxBg) {
            case 1 -> 0xFFFFFFFF;
            case 2 -> 0;
            default -> 0xFF000000;
        };
        if (bg != 0) g.fill(0, 0, w, h, bg);
        int texId = target.displayTextureId();
        if (texId < 0) return;
        ResourceLocation tex = ScreenRenderer.textureIdentifier(texId);
        int tw = Math.max(1, target.displayTextureWidth());
        int th = Math.max(1, target.displayTextureHeight());
        float aspect = tw * Math.max(0.001f, u2 - u1) / (float) th;

        int drawX, drawY, drawW, drawH;
        if (fitStretch()) {
            drawX = 0; drawY = 0; drawW = w; drawH = h;
        } else {
            drawW = w;
            drawH = Math.round(w / aspect);
            if (drawH > h) {
                drawH = h;
                drawW = Math.round(h * aspect);
            }
            drawX = (w - drawW) / 2;
            drawY = (h - drawH) / 2;
        }

        float brightness = VideoPlayerClient.config == null ? 1f : Mth.clamp(VideoPlayerClient.config.brightness / 100f, 0f, 1f);
        int br = (int) (brightness * 255f);
        int color = 0xFF000000 | (br << 16) | (br << 8) | br;
        ScreenRenderer.drawGuiTexturedQuad(g, tex, drawX, drawY, drawX + drawW, drawY + drawH, u1, u2, 0f, 1f, color);
        try {
            // Danmaku + CC subtitles are drawn in an isolated offscreen layer and composited as an
            // immediate GL quad before any viewer UI. GUI-batching mods (Modern UI's text engine /
            // ImmediatelyFast HUD batching) can defer/group drawString batches after fills, which
            // made danmaku float above the toolbars; keeping them out of the main GUI text batch
            // guarantees they stay below every viewer UI element regardless of the modpack.
            boolean hasDanmaku = ClientDanmakuController.isEnabledOn(target)
                    && target.surface != ScreenSurface.SPHERE_360;
            boolean hasSubtitle = ccSubtitleActive();
            if (hasDanmaku || hasSubtitle) {
                final int subX = drawX;
                final int subW = drawW;
                final int subH = drawH;
                final int subY = h - drawH;
                final float shift = subtitleLift * Math.min(BOTTOM_BAR_H, h);
                compositeOffscreen(g, cg -> {
                    try {
                        // Danmaku uses the whole window as its canvas so the scroll path follows
                        // the player's window/screen width instead of being clipped to a portrait/
                        // letterboxed video.
                        drawDanmakuFullscreen(cg, w, h);
                        // Keep one subtitle render: anchored to the bottom of the PC window (not the
                        // video rectangle, so letterboxed videos don't get subtitles over the
                        // picture), keeping the original subtitle scale/wrap and bottom gap. It jumps
                        // up with the bottom UI and smoothly slides back down after it disappears.
                        cg.pose().pushPose();
                        if (shift > 0f) cg.pose().translate(0f, -shift, 0f);
                        ClientDanmakuRenderer.drawSubtitlePreview(cg, target, subX, subY, subW, subH);
                        cg.pose().popPose();
                    } catch (Throwable ignored) {
                    }
                });
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Draw Bilibili/YouTube danmaku over the full window. The virtual canvas keeps the window aspect,
     * so rolling comments enter from the real left edge and leave at the real right edge even when
     * the video itself is portrait and pillarboxed.
     */
    private void drawDanmakuFullscreen(GuiGraphics g, int w, int h) {
        if (w <= 0 || h <= 0) return;
        if (!ClientDanmakuController.isEnabledOn(target) || target.surface == ScreenSurface.SPHERE_360) return;
        ClientVideoScreen playback = target.getScreen();
        if (playback == null) return;
        float virtualH = ClientDanmakuController.VIRTUAL_HEIGHT;
        float canvasWidth = Math.max(1.0f, virtualH * (w / (float) h));
        java.util.List<ClientDanmakuController.RenderableDanmaku> items =
                playback.danmaku().renderables(canvasWidth, virtualH);
        if (items.isEmpty()) return;
        float scaleX = w / canvasWidth;
        float scaleY = h / virtualH;
        int opacity = VideoPlayerClient.config == null ? 80 : Mth.clamp(VideoPlayerClient.config.danmakuOpacity, 20, 100);
        int alpha = Math.clamp(Math.round(opacity * 255.0f / 100.0f), 0, 255);
        for (ClientDanmakuController.RenderableDanmaku item : items) {
            String text = item.text();
            if (text == null || text.isEmpty()) continue;
            float drawX = item.x() * scaleX;
            float drawY = item.y() * scaleY;
            float scale = item.scale() * scaleY;
            int color = (alpha << 24) | (item.color() & 0x00FFFFFF);
            g.pose().pushPose();
            g.pose().translate(drawX, drawY, 0f);
            g.pose().scale(scale, scale, 1f);
            g.drawString(font, text, 0, 0, color, false);
            g.pose().popPose();
        }
    }

    private void drawObservationFull(GuiGraphics g) {
        // The main framebuffer has already been copied into WorldCapture before this overlay is drawn.
        g.fill(0, 0, width, height, 0xFF000000);
        WorldCapture.drawFlipped(g, 0, 0, width, height);
        g.fill(0, 0, width, 22, 0x90000000);
        String hint = observeKeyHeld
                ? Component.translatable("gui.videoplayer_immersiveviewing.observe.release_hint_key").getString()
                : Component.translatable("gui.videoplayer_immersiveviewing.observe.release_hint").getString();
        g.drawCenteredString(font, hint, width / 2, 7, ACCENT);
    }

    boolean fitStretch() {
        Boolean override = fitOverride();
        return override != null ? override : target.fill;
    }

    private static String currentServerKey() {
        Minecraft mc = Minecraft.getInstance();
        return mc.getCurrentServer() == null ? "singleplayer" : mc.getCurrentServer().ip;
    }

    // ================================================================ top bar

    private int lockButtonX() {
        return 8;
    }

    private int observeButtonX() {
        return width - BTN - 8;
    }

    /** Left of the screen switcher, symmetric with the pause button on its right. */
    private int chatButtonX() {
        String label = target == null || target.name == null ? "" : target.name;
        int sw = Math.max(110, font.width(label) + 28);
        int sx = (width - sw) / 2;
        return Math.max(lockButtonX() + BTN + 6, sx - 6 - BTN);
    }

    /** Underlying toolbar tooltips must not show while a modal panel is open. */
    private boolean barTooltipsAllowed() {
        return !anyModalOpen();
    }

    private void drawTopBar(GuiGraphics g, int mouseX, int mouseY) {
        g.fill(0, 0, width, TOP_BAR_H, withAlpha(PANEL_BG, (int) (0xE0 * fade)));
        g.fill(0, TOP_BAR_H - 1, width, TOP_BAR_H, withAlpha(PANEL_BORDER, (int) (255 * fade)));

        // left: global lock
        int lx = lockButtonX(), ly = 10;
        boolean lockHover = isInside(mouseX, mouseY, lx, ly, BTN, BTN);
        drawButtonBox(g, lx, ly, BTN, lockHover, globalLocked ? 0xFF2A2F3A : 0xFF1E3A2C);
        drawIconLock(g, lx, ly, globalLocked ? ACCENT : 0xFF7CFF8A);
        if (lockHover && barTooltipsAllowed()) {
            addTooltip(withShortcut(Component.translatable("gui.videoplayer_immersiveviewing.global_lock"), "Q", true), ChatFormatting.YELLOW);
            addTooltipLine(Component.translatable("gui.videoplayer_immersiveviewing.global_lock.desc"), ChatFormatting.WHITE);
            addTooltipLine(Component.translatable("gui.videoplayer_immersiveviewing.global_lock.desc.warn"), ChatFormatting.RED);
        }

        // left of the screen switcher: chat display settings (symmetric with pause on the right)
        int chx = chatButtonVisualX();
        boolean chatHover = isInside(mouseX, mouseY, chx, ly, BTN, BTN);
        boolean chatSelected = chatPanelOpen || chatQuickOpen;
        boolean chatGreen = chatDragActive && maxChatDrag() > 0f && chatDragOffset > maxChatDrag() * 0.5f;
        int chatFill = chatGreen ? 0xFF1E3A2C : (chatDragActive ? 0xFF3A3320 : (chatSelected ? SELECTED_BG : NODE_BODY));
        drawButtonBox(g, chx, ly, BTN, chatHover || chatSelected || chatDragActive, chatFill);
        if (chatGreen) g.renderOutline(chx, ly, BTN, BTN, 0xFF7CFF8A);
        else if (chatDragActive) g.renderOutline(chx, ly, BTN, BTN, ACCENT);
        int chatIconColor = chatGreen ? 0xFF7CFF8A : ((chatHover || chatSelected || chatDragActive) ? ACCENT : TEXT);
        drawIconChat(g, chx, ly, chatIconColor);
        if (vrUiStyle()) {
            int ax = chx - 14;
            if (ax > lockButtonX() + BTN + 2) {
                int arrowColor = chatDragActive ? (chatGreen ? 0xCC7CFF8A : 0xCCFFCC55) : 0x66FFCC55;
                int ay = ly + 9;
                g.fill(ax + 3, ay - 1, ax + 10, ay + 1, arrowColor);
                for (int dy = -3; dy <= 3; dy++) {
                    int span = 3 - Math.abs(dy);
                    g.fill(ax + 3 - span, ay + dy, ax + 4, ay + dy + 1, arrowColor);
                }
            }
        }
        if (chatHover && barTooltipsAllowed() && !chatDragActive) {
            addTooltip(withShortcut(Component.translatable("gui.videoplayer_immersiveviewing.chat.title"), "T", false), ChatFormatting.YELLOW);
            addTooltipLine(Component.translatable(vrUiStyle()
                    ? "gui.videoplayer_immersiveviewing.chat.vr_drag_tip"
                    : "gui.videoplayer_immersiveviewing.chat.right_click_tip"), ChatFormatting.WHITE);
        }

        // center: screen switcher
        String label = target.name == null ? "" : target.name;
        int sw = Math.max(110, font.width(label) + 28);
        int sx = (width - sw) / 2, sy = 10;
        boolean swHover = isInside(mouseX, mouseY, sx, sy, sw, BTN);
        drawButtonBox(g, sx, sy, sw, swHover, openMenu != null && openMenu.equals("switch") ? SELECTED_BG : NODE_BODY);
        g.drawString(font, label, sx + 10, sy + 5, TEXT, true);
        g.drawString(font, "v", sx + sw - 14, sy + 5, TEXT_DIM, true);
        if (swHover && barTooltipsAllowed()) {
            addTooltip(Component.translatable("gui.videoplayer_immersiveviewing.screen_select"), ChatFormatting.YELLOW);
            addTooltipLine(Component.literal(label), ChatFormatting.WHITE);
        }

        // right of the screen switcher: pause this client only
        int px = pauseButtonX();
        boolean pauseHover = isInside(mouseX, mouseY, px, sy, BTN, BTN);
        drawButtonBox(g, px, sy, BTN, pauseHover, localPaused ? 0xFF3A3320 : NODE_BODY);
        if (localPaused) g.renderOutline(px, sy, BTN, BTN, ACCENT);
        int pauseColor = localPaused ? ACCENT : (pauseHover ? ACCENT : TEXT);
        if (localPaused) drawIconPlay(g, px, sy, pauseColor);
        else drawIconPause(g, px, sy, pauseColor);
        if (pauseHover && barTooltipsAllowed()) {
            addTooltip(withShortcut(Component.translatable("gui.videoplayer_immersiveviewing.pause"), "Space", false), ChatFormatting.YELLOW);
            addTooltipLine(Component.translatable("gui.videoplayer_immersiveviewing.pause.warn1"), ChatFormatting.RED);
            addTooltipLine(Component.translatable("gui.videoplayer_immersiveviewing.pause.desc"), ChatFormatting.WHITE);
            addTooltipLine(Component.translatable("gui.videoplayer_immersiveviewing.pause.warn2"), ChatFormatting.RED);
        }

        // right: temporary observe (desktop only; hidden in VR and VR-style debug UI)
        if (!vrUiStyle()) {
            int ox = observeButtonX(), oy = 10;
            boolean obsHover = isInside(mouseX, mouseY, ox, oy, BTN, BTN);
            drawButtonBox(g, ox, oy, BTN, obsHover, NODE_BODY);
            drawIconEye(g, ox, oy, obsHover ? ACCENT : TEXT);
            if (obsHover && barTooltipsAllowed()) {
                boolean eConflict = observeKeyConflict();
                Component obsTitle = Component.translatable("gui.videoplayer_immersiveviewing.observe");
                if (!eConflict) obsTitle = withShortcut(obsTitle, "E", true);
                addTooltip(obsTitle, ChatFormatting.YELLOW);
                addTooltipLine(Component.translatable("gui.videoplayer_immersiveviewing.observe.desc"), ChatFormatting.WHITE);
                addTooltipLine(Component.translatable("gui.videoplayer_immersiveviewing.observe.desc2"), ChatFormatting.WHITE);
                addTooltipLine(Component.translatable("gui.videoplayer_immersiveviewing.observe.desc3"), ChatFormatting.WHITE);
                if (eConflict) {
                    addTooltipLine(Component.translatable("gui.videoplayer_immersiveviewing.observe.e_conflict"), ChatFormatting.RED);
                }
            }
        }

        // Shortcut badges are drawn after every top-bar button so they stay in the toolbar
        // layer and are never cut by a later-drawn button.
        if (!vrUiStyle()) {
            drawShortcutBadge(g, lx, ly, "Q");
            drawShortcutBadge(g, chx, ly, "T/Enter", true);
            drawShortcutBadge(g, px, sy, "Space");
            if (!observeKeyConflict()) {
                drawShortcutBadge(g, observeButtonX(), 10, "E");
            }
        }
    }

    private int pauseButtonX() {
        String label = target == null || target.name == null ? "" : target.name;
        int sw = Math.max(110, font.width(label) + 28);
        return Math.min(width - BTN - 8, (width - sw) / 2 + sw + 6);
    }

    // ================================================================ bottom bar

    private void drawBottomBar(GuiGraphics g, int mouseX, int mouseY) {
        int top = height - BOTTOM_BAR_H;
        g.fillGradient(0, top, width, height, 0x00000000, withAlpha(PANEL_BG, (int) (0xE0 * fade)));
        g.fill(0, top, width, top + 1, withAlpha(PANEL_BORDER, (int) (255 * fade)));

        ClientVideoScreen playback = target.getScreen();
        IVideoPlayer player = playback != null ? playback.player : null;
        long prog;
        long total;
        if (dragProgressMs >= 0) {
            prog = (long) dragProgressMs;
            total = player != null ? Math.max(0, player.getTotalProgress()) : 0;
        } else {
            prog = player != null ? Math.max(0, player.getProgress()) : 0;
            total = player != null ? Math.max(0, player.getTotalProgress()) : 0;
        }
        boolean seekable = canSeek(playback);
        int px = PROGRESS_X, pw = Math.max(80, width - PROGRESS_W_MARGIN), py = top + 12;
        int timeX = px + pw + 8;

        // Lock hint sits directly on the bottom-bar background, below every other UI element.
        if (globalLocked && seekable) {
            String hint = Component.translatable("gui.videoplayer_immersiveviewing.progress_locked_hint").getString();
            int maxHintW = Math.max(20, width - px - 8);
            if (font.width(hint) > maxHintW) hint = font.plainSubstrByWidth(hint, maxHintW);
            g.drawString(font, hint, px, py + 8, ACCENT, true);
            g.flush();
        }

        int barBg = seekable ? TRACK : 0xFF252A33;
        int barFg = seekable && !globalLocked ? ACCENT : LOCKED;
        g.fill(px, py, px + pw, py + 4, barBg);
        float ratio = total > 0 ? Mth.clamp(prog / (float) total, 0f, 1f) : 0f;
        int fillW = Math.round(pw * ratio);
        g.fill(px, py, px + fillW, py + 4, barFg);
        int kx = px + fillW;
        int knobColor = globalLocked ? 0xFFE05A4A : (pendingSeekTargetMs >= 0 ? 0xFF7CFF8A : 0xFFFFFFFF);
        g.fill(kx - 2, py - 2, kx + 2, py + 6, knobColor);

        // time (right of progress bar)
        g.drawString(font, formatTime(prog) + " / " + formatTime(total), timeX, py - 4, TEXT_DIM, true);
        if (barTooltipsAllowed() && !vrUiStyle() && mouseY >= py - 6 && mouseY < py + 14 && mouseX >= px && mouseX < px + pw) {
            addTooltip(Component.translatable("gui.videoplayer_immersiveviewing.progress.tooltip"), ChatFormatting.YELLOW);
        }

        int rowY = top + ROW_Y_OFFSET;
        int bx = 12;
        bx = drawSlider(g, bx, rowY, SLIDER_VOL_W, mouseX, mouseY, Component.translatable("gui.videoplayer_immersiveviewing.volume"), VolumeCompat.get(playback), v -> {
            ClientVideoScreen cur = target.getScreen();
            if (cur != null) VolumeCompat.set(cur, v);
        });
        bx = drawSlider(g, bx, rowY, SLIDER_BRI_W, mouseX, mouseY, Component.translatable("gui.videoplayer_immersiveviewing.brightness"), VideoPlayerClient.config == null ? 100 : VideoPlayerClient.config.brightness, v -> {
            if (VideoPlayerClient.config != null) VideoPlayerClient.config.brightness = Mth.clamp(v, 0, 100);
        });

        for (String id : activeIconIds()) {
            bx = drawIconButton(g, bx, rowY, mouseX, mouseY, id, iconIndex(id), iconColor(id),
                    iconLockAffected(id), iconTitle(id));
        }
        if (VrBridge.isVrActive() || ClientConfig.get().debug) {
            drawVrHideButton(g, width - BTN - 8, rowY, mouseX, mouseY);
        }
        // Shortcut badges: second pass after all icons so neighbouring icons never overdraw them.
        if (!vrUiStyle()) {
            int bbx = 12 + SLIDER_VOL_W + 6 + SLIDER_BRI_W + 6;
            for (String id : activeIconIds()) {
                String key = iconShortcutKey(id);
                if (key != null) drawShortcutBadge(g, bbx, rowY, key);
                bbx += BTN + 4;
            }
        }
    }

    /** Hard-coded keyboard shortcut for a bottom-bar icon, or null if it has none. */
    private String iconShortcutKey(String id) {
        return switch (id) {
            case "quality" -> "F";
            case "danmaku" -> "D";
            case "cc" -> "C";
            case "manage" -> "S";
            case "audio" -> "M";
            default -> null;
        };
    }

    /**
     * White square key badge centered on the button's bottom-right corner (black MC font,
     * no shadow), clamped so it always remains inside the screen.
     */
    private void drawShortcutBadge(GuiGraphics g, int buttonX, int buttonY, String key) {
        drawShortcutBadge(g, buttonX, buttonY, key, false);
    }

    private void drawShortcutBadge(GuiGraphics g, int buttonX, int buttonY, String key, boolean rightAlign) {
        if (vrUiStyle() || key == null || key.isEmpty()) return;
        int tw = font.width(key);
        int bw = tw + 4;
        int bh = 9;
        // Center the badge exactly on the button's bottom-right corner so only its top-left
        // quarter overlaps the icon and the rest sticks out beyond the button.
        int bbx = Math.round(buttonX + BTN - bw / 2f);
        if (rightAlign) bbx = buttonX + BTN + 1 - bw;
        bbx = Math.max(2, Math.min(bbx, width - bw - 2));
        int bby = Math.max(2, Math.min(buttonY + BTN - bh / 2, height - bh - 2));
        // 35% opacity background (alpha 0x59), 60% opacity black text (alpha 0x99).
        g.fill(bbx, bby, bbx + bw, bby + bh, 0x59FFFFFF);
        g.drawString(font, key, bbx + 2, bby + 1, 0x99000000, false);
    }

    private List<String> activeIconIds() {
        List<String> list = new ArrayList<>(List.of(ICON_IDS));
        if (VrBridge.isVrActive() || ClientConfig.get().debug) list.add("vr_settings");
        return list;
    }

    private int iconIndex(String id) {
        for (int i = 0; i < ICON_IDS.length; i++) {
            if (ICON_IDS[i].equals(id)) return i;
        }
        return 10;
    }

    private int iconColor(String id) {
        return switch (id) {
            case "quality" -> TEXT;
            case "danmaku" -> ClientDanmakuController.isGlobalEnabled() ? ACCENT : TEXT;
            case "danmaku_settings" -> danmakuPanelOpen ? ACCENT : TEXT;
            case "queue" -> queueOpen ? ACCENT : TEXT;
            case "surface" -> globalLocked ? LOCKED : TEXT;
            case "audio" -> audioExclusive ? ACCENT : TEXT;
            case "vr_settings" -> vrSettingsOpen ? ACCENT : TEXT;
            default -> TEXT;
        };
    }

    private boolean iconLockAffected(String id) {
        return id.equals("surface");
    }

    private Component iconTitle(String id) {
        return switch (id) {
            case "quality" -> Component.translatable("gui.videoplayer_immersiveviewing.quality");
            case "danmaku" -> Component.translatable("gui.videoplayer_immersiveviewing.danmaku");
            case "danmaku_settings" -> Component.translatable("gui.videoplayer_immersiveviewing.danmaku_settings");
            case "cc" -> Component.translatable("gui.videoplayer_immersiveviewing.cc");
            case "manage" -> Component.translatable("gui.videoplayer_immersiveviewing.play_manage");
            case "queue" -> Component.translatable("gui.videoplayer_immersiveviewing.queue");
            case "video_type" -> Component.translatable("gui.videoplayer_immersiveviewing.video_type");
            case "surface" -> Component.translatable("gui.videoplayer_immersiveviewing.surface");
            case "fit" -> Component.translatable("gui.videoplayer_immersiveviewing.fit");
            case "audio" -> Component.translatable("gui.videoplayer_immersiveviewing.audio_exclusive");
            case "vr_settings" -> Component.translatable("gui.videoplayer_immersiveviewing.vr.settings");
            default -> Component.empty();
        };
    }

    private boolean isSliderDragging(Component label) {
        return (SLIDER_VOL_W + "|" + label.getString()).equals(currentSliderKey());
    }

    private static String sliderKey(int width, Component label) {
        return width + "|" + label.getString();
    }

    /** Holds the slider currently being dragged: "width|label". */
    private String draggingSlider = "";

    private String currentSliderKey() {
        return draggingSlider;
    }

    private int drawSlider(GuiGraphics g, int x, int y, int w, int mouseX, int mouseY, Component label, int value, IntConsumer setter) {
        String key = sliderKey(w, label);
        boolean hover = isInside(mouseX, mouseY, x, y, w, BTN);
        if (!draggingSlider.isEmpty() && draggingSlider.equals(key)) {
            float r = Mth.clamp((mouseX - x - 2) / (float) (w - 4), 0f, 1f);
            int nv = Math.round(r * 100f);
            setter.accept(nv);
            value = nv;
        }
        drawButtonBox(g, x, y, w, hover, NODE_BODY);
        int trackX = x + 4, trackY = y + BTN - 6, trackW = w - 8;
        g.fill(trackX, trackY, trackX + trackW, trackY + 2, TRACK);
        int fill = Math.round(trackW * Mth.clamp(value, 0, 100) / 100f);
        g.fill(trackX, trackY, trackX + fill, trackY + 2, ACCENT);
        int knob = trackX + Mth.clamp(fill, 0, trackW) - 2;
        g.fill(knob, trackY - 2, knob + 4, trackY + 4, TEXT);
        g.drawString(font, shortLabel(label) + " " + value, x + 4, y + 2, TEXT_DIM, true);
        if (hover && barTooltipsAllowed()) {
            Component tip = label.copy();
            if (!vrUiStyle()) {
                String lbl = label.getString();
                if (lbl.equals(Component.translatable("gui.videoplayer_immersiveviewing.volume").getString())) {
                    tip = withShortcut(tip, "↑↓", false);
                } else if (lbl.equals(Component.translatable("gui.videoplayer_immersiveviewing.brightness").getString())) {
                    tip = withShortcut(tip, "PgUp/PgDn", false);
                }
            }
            addTooltip(tip, ChatFormatting.YELLOW);
            addTooltipLine(Component.literal(value + "%"), ChatFormatting.WHITE);
        }
        return x + w + 6;
    }

    private int drawIconButton(GuiGraphics g, int x, int y, int mouseX, int mouseY, String id, int icon, int color, boolean lockAffected, Component title) {
        boolean hover = isInside(mouseX, mouseY, x, y, BTN, BTN);
        boolean selected = (openMenu != null && openMenu.equals(id)) || (id.equals("danmaku_settings") && danmakuPanelOpen) || (id.equals("queue") && queueOpen);
        drawButtonBox(g, x, y, BTN, hover || selected, selected ? SELECTED_BG : NODE_BODY);
        drawIcon(g, x, y, icon, color);
        if (hover && barTooltipsAllowed()) {
            Component tip = title.copy();
            String key = iconShortcutKey(id);
            if (key != null && !vrUiStyle()) {
                tip = withShortcut(tip, key, false);
            }
            if (lockAffected && globalLocked) {
                tip = Component.empty().append(tip).append(Component.translatable("gui.videoplayer_immersiveviewing.locked_suffix").withStyle(ChatFormatting.GRAY));
            }
            addTooltip(tip, lockAffected && globalLocked ? ChatFormatting.GRAY : ChatFormatting.YELLOW);
            if (id.equals("audio")) {
                addTooltipLine(Component.translatable("gui.videoplayer_immersiveviewing.audio_exclusive.desc"), ChatFormatting.WHITE);
                addTooltipLine(Component.translatable("gui.videoplayer_immersiveviewing.audio_exclusive.desc2"), ChatFormatting.WHITE);
            } else if (id.equals("quality")) {
                addTooltipLine(Component.translatable("gui.videoplayer_immersiveviewing.quality.hint1"), ChatFormatting.WHITE);
                addTooltipLine(Component.translatable("gui.videoplayer_immersiveviewing.quality.hint2"), ChatFormatting.WHITE);
            } else if (id.equals("cc")) {
                addTooltipLine(Component.translatable("gui.videoplayer_immersiveviewing.cc.hint1"), ChatFormatting.WHITE);
                addTooltipLine(Component.translatable("gui.videoplayer_immersiveviewing.cc.hint2"), ChatFormatting.WHITE);
            } else if (id.equals("video_type")) {
                addTooltipLine(Component.translatable("gui.videoplayer_immersiveviewing.video_type.hint"), ChatFormatting.WHITE);
            } else if (id.equals("vr_settings")) {
                addTooltipLine(Component.translatable("gui.videoplayer_immersiveviewing.vr.controls_tip"), ChatFormatting.WHITE);
            }
        }
        return x + BTN + 4;
    }

    // ================================================================ popups

    private void drawPopup(GuiGraphics g, int mouseX, int mouseY) {
        if (openMenu == null) return;
        List<MenuItem> items = menuItems(openMenu);
        if (items.isEmpty()) {
            openMenu = null;
            popupBounds = null;
            popupRows.clear();
            return;
        }
        int w = 150;
        int h = 6;
        for (MenuItem item : items) {
            h += item.height();
            int need = switch (item.kind()) {
                case MenuItem.OPTION -> 28 + font.width(item.label()) + 14;
                case MenuItem.TITLE, MenuItem.SECTION -> 20 + font.width(item.label());
                default -> 0;
            };
            w = Math.max(w, need);
        }
        int x = Mth.clamp(popupX, 4, Math.max(4, width - w - 4));
        int y = Mth.clamp(popupY, TOP_BAR_H + 4, Math.max(TOP_BAR_H + 4, height - h - 4));
        if (popupKeyIndex < 0) {
            // Default keyboard selection: the currently selected option, else the first enabled one.
            for (int i = 0; i < items.size(); i++) {
                MenuItem it = items.get(i);
                if (it.kind() == MenuItem.OPTION && it.selected() && !it.disabled()) { popupKeyIndex = i; break; }
            }
            if (popupKeyIndex < 0) {
                for (int i = 0; i < items.size(); i++) {
                    MenuItem it = items.get(i);
                    if (it.kind() == MenuItem.OPTION && !it.disabled()) { popupKeyIndex = i; break; }
                }
            }
        }
        g.fill(x, y, x + w, y + h, 0xF0101520);
        g.renderOutline(x, y, w, h, PANEL_BORDER);
        popupRows.clear();
        int cy = y + 3;
        for (int i = 0; i < items.size(); i++) {
            MenuItem item = items.get(i);
            int ih = item.height();
            switch (item.kind()) {
                case MenuItem.TITLE -> g.drawString(font, item.label(), x + 10, cy + 6, MENU_TITLE, true);
                case MenuItem.SECTION -> g.drawString(font, item.label(), x + 10, cy + 4, TEXT, true);
                case MenuItem.SPACER -> {}
                default -> {
                    boolean hover = mouseX >= x && mouseX < x + w && mouseY >= cy && mouseY < cy + ih;
                    boolean keySel = popupKeyMode && popupKeyIndex == i;
                    if ((hover || keySel) && !item.disabled()) g.fill(x + 1, cy, x + w - 1, cy + ih, keySel ? 0xFF3A4A66 : SELECTED_BG);
                    if (keySel && !item.disabled()) g.renderOutline(x + 1, cy, w - 2, ih, ACCENT);
                    drawRadio(g, x + 10, cy + (ih - 10) / 2, item.selected(), item.disabled());
                    int color = item.disabled() ? LOCKED : (item.selected() ? TEXT_DIM : TEXT);
                    g.drawString(font, item.label(), x + 28, cy + 6, color, true);
                    popupRows.add(new PopupRow(x + 1, cy, w - 2, ih, i, item.action()));
                }
            }
            cy += ih;
        }
        popupBounds = new int[]{x, y, w, h, 0, items.size()};
    }

    private static void drawDisc(GuiGraphics g, int x, int y, int size, int color) {
        if (size >= 10) {
            g.fill(x + 3, y, x + 7, y + 1, color);
            g.fill(x + 1, y + 1, x + 9, y + 2, color);
            g.fill(x, y + 2, x + 10, y + 8, color);
            g.fill(x + 1, y + 8, x + 9, y + 9, color);
            g.fill(x + 3, y + 9, x + 7, y + 10, color);
        } else {
            g.fill(x + 1, y, x + 5, y + 1, color);
            g.fill(x, y + 1, x + 6, y + 5, color);
            g.fill(x + 1, y + 5, x + 5, y + 6, color);
        }
    }

    private static void drawRadio(GuiGraphics g, int x, int y, boolean selected, boolean disabled) {
        int ring = disabled ? LOCKED : (selected ? ACCENT : TEXT_DIM);
        drawDisc(g, x, y, 10, ring);
        if (selected) {
            g.fill(x + 2, y + 5, x + 4, y + 7, 0xFF101520);
            g.fill(x + 4, y + 7, x + 6, y + 9, 0xFF101520);
            g.fill(x + 6, y + 5, x + 8, y + 7, 0xFF101520);
            g.fill(x + 7, y + 3, x + 9, y + 5, 0xFF101520);
        } else {
            drawDisc(g, x + 2, y + 2, 6, 0xF2101520);
        }
    }

    private boolean handlePopupClick(double mx, double my) {
        if (openMenu == null || popupBounds == null) return false;
        int x = popupBounds[0], y = popupBounds[1], w = popupBounds[2], h = popupBounds[3];
        if (!inside(mx, my, x, y, w, h)) return false;
        for (PopupRow r : popupRows) {
            if (inside(mx, my, r.x(), r.y(), r.w(), r.h())) {
                onMenuClick(openMenu, r.index(), r.action());
                return true;
            }
        }
        return true;
    }

    private List<MenuItem> menuItems(String id) {
        List<MenuItem> list = new ArrayList<>();
        ClientVideoScreen playback = target.getScreen();
        switch (id) {
            case "switch" -> {
                if (area != null) {
                    for (ClientVideoScreen s : ScreenLookup.screensIn(area)) {
                        boolean playing = s.player != null && s.getScreen() != null && s.getScreen().player != null;
                        String label = (s.name == null ? "" : s.name) + (playing ? " *" : "");
                        list.add(new MenuItem(Component.literal(label), s == target, false));
                    }
                }
            }
            case "quality" -> {
                boolean bili = playback != null && isBili(playback);
                boolean yt = playback != null && isYouTube(playback);
                if (!bili && !yt) {
                    list.add(new MenuItem(Component.translatable("gui.videoplayer_immersiveviewing.quality"), false, true));
                    break;
                }
                int[] opts = bili ? com.github.squi2rel.vp.provider.bilibili.BiliQuality.options()
                        : com.github.squi2rel.vp.provider.youtube.YouTubeQuality.options();
                int cur = bili
                        ? com.github.squi2rel.vp.provider.bilibili.BiliQuality.normalizeClient(VideoPlayerClient.config == null ? com.github.squi2rel.vp.provider.bilibili.BiliQuality.DEFAULT_QN : VideoPlayerClient.config.bilibiliQuality)
                        : com.github.squi2rel.vp.provider.youtube.YouTubeQuality.normalizeClient(VideoPlayerClient.config == null ? com.github.squi2rel.vp.provider.youtube.YouTubeQuality.AUTO : VideoPlayerClient.config.youtubeQuality);
                int followQ = followGlobalQuality(bili);
                boolean followSelected = cur == followQ;
                list.add(MenuItem.title(Component.translatable("gui.videoplayer_immersiveviewing.quality")));
                for (int i = opts.length - 1; i >= 0; i--) {
                    int q = opts[i];
                    String label = qualityLabel(bili, q);
                    list.add(MenuItem.option(Component.literal(label), !followSelected && q == cur, false, "quality:" + q));
                }
                String globalLabel = bili ? screenBiliLabel() : screenYouTubeLabel();
                list.add(MenuItem.spacer());
                list.add(MenuItem.option(Component.literal(tr("gui.videoplayer_immersiveviewing.menu.follow_global") + "：" + globalLabel), followSelected, false, "quality_follow"));
            }
            case "cc" -> {
                ClientSubtitleController sub = playback != null ? playback.subtitles() : null;
                if (sub == null || !sub.availableForCurrentVideo()) {
                    list.add(new MenuItem(Component.translatable("gui.videoplayer_immersiveviewing.no_subtitle"), false, true));
                } else {
                    list.add(new MenuItem(Component.translatable("gui.videoplayer_immersiveviewing.off"), !sub.hasSelectedTrack(), false));
                    if (sub.options().isEmpty()) {
                        String emptyKey;
                        if (!sub.catalogLoaded()) {
                            emptyKey = "gui.videoplayer_immersiveviewing.subtitle_loading";
                        } else if (isSubtitleLoginMissing(playback)) {
                            emptyKey = "gui.videoplayer_immersiveviewing.subtitle_login_maybe";
                        } else {
                            emptyKey = "gui.videoplayer_immersiveviewing.no_subtitle";
                        }
                        list.add(new MenuItem(Component.translatable(emptyKey), false, true));
                    }
                    for (ClientSubtitleController.Option o : sub.options()) {
                        String lbl = o.label() != null && !o.label().isBlank() ? o.label() : (o.language() == null || o.language().isBlank() ? "CC" : o.language());
                        list.add(new MenuItem(Component.literal(lbl), o.key().equals(sub.selectedKey()), false));
                    }
                }
                if (VrBridge.isVrActive() || ClientConfig.get().debug) {
                    ClientConfig cfg = ClientConfig.get();
                    list.add(MenuItem.spacer());
                    String screenKey = switch (cfg.vrSubtitleScreen) {
                        case 1 -> "gui.videoplayer_immersiveviewing.cc.screen.bottom";
                        case 2 -> "gui.videoplayer_immersiveviewing.cc.screen.hanging";
                        default -> "gui.videoplayer_immersiveviewing.cc.screen.off";
                    };
                    list.add(MenuItem.option(Component.translatable(screenKey), cfg.vrSubtitleScreen != 0, false, "cc_screen"));
                    list.add(MenuItem.option(Component.translatable(cfg.vrSubtitleArm
                            ? "gui.videoplayer_immersiveviewing.cc.arm.on"
                            : "gui.videoplayer_immersiveviewing.cc.arm.off"), cfg.vrSubtitleArm, false, "cc_arm"));
                }
            }
            case "manage" -> {
                list.add(new MenuItem(Component.translatable("gui.videoplayer_immersiveviewing.sync"), false, target == null || !canScreen(VideoPermissionAction.SYNC)));
                list.add(new MenuItem(Component.translatable("gui.videoplayer_immersiveviewing.vote_skip"), false, target == null || !canScreen(VideoPermissionAction.VOTE_SKIP)));
                list.add(new MenuItem(Component.translatable("gui.videoplayer_immersiveviewing.force_skip"), false, globalLocked || target == null || !canScreen(VideoPermissionAction.FORCE_SKIP)));
                if (!vrUiStyle()) {
                    int bgMode = ClientConfig.get().letterboxBg;
                    String bgKey = switch (bgMode) {
                        case 1 -> "gui.videoplayer_immersiveviewing.manage.letterbox.white";
                        case 2 -> "gui.videoplayer_immersiveviewing.manage.letterbox.transparent";
                        default -> "gui.videoplayer_immersiveviewing.manage.letterbox.black";
                    };
                    list.add(MenuItem.spacer());
                    list.add(MenuItem.option(Component.translatable(bgKey), false, false, "letterbox_bg"));
                }
            }
            case "video_type" -> {
                Boolean ov = stereoOverride();
                boolean dis = globalLocked || target == null || !canScreen(VideoPermissionAction.UPDATE_SCREEN);
                list.add(MenuItem.title(Component.translatable("gui.videoplayer_immersiveviewing.video_type")));
                list.add(MenuItem.section(Component.translatable("gui.videoplayer_immersiveviewing.menu.local")));
                list.add(MenuItem.option(Component.translatable("gui.videoplayer_immersiveviewing.2d"), Boolean.FALSE.equals(ov), false, "local_2d"));
                list.add(MenuItem.option(Component.translatable("gui.videoplayer_immersiveviewing.3d"), Boolean.TRUE.equals(ov), false, "local_3d"));
                list.add(MenuItem.option(Component.translatable("gui.videoplayer_immersiveviewing.menu.follow_global"), ov == null, false, "local_follow"));
                list.add(MenuItem.spacer());
                list.add(MenuItem.section(Component.translatable("gui.videoplayer_immersiveviewing.menu.global")));
                list.add(MenuItem.option(Component.translatable("gui.videoplayer_immersiveviewing.2d"), target != null && !target.stereo3d, dis, "global_2d"));
                list.add(MenuItem.option(Component.translatable("gui.videoplayer_immersiveviewing.3d"), target != null && target.stereo3d, dis, "global_3d"));
            }
            case "surface" -> {
                boolean dis = globalLocked || target == null || !canScreen(VideoPermissionAction.UPDATE_SCREEN);
                list.add(new MenuItem(Component.translatable("gui.videoplayer_immersiveviewing.flat"), target.surface != ScreenSurface.SPHERE_360, dis));
                list.add(new MenuItem(Component.translatable("gui.videoplayer_immersiveviewing.sphere"), target.surface == ScreenSurface.SPHERE_360, dis || !target.spherePreset));
            }
            case "fit" -> {
                Boolean ov = fitOverride();
                boolean dis = globalLocked || target == null || !canScreen(VideoPermissionAction.SET_SCALE);
                boolean screenStretch = target != null && target.fill;
                list.add(MenuItem.title(Component.translatable("gui.videoplayer_immersiveviewing.fit")));
                list.add(MenuItem.section(Component.translatable("gui.videoplayer_immersiveviewing.menu.local")));
                list.add(MenuItem.option(Component.translatable("gui.videoplayer_immersiveviewing.fit.stretch"), Boolean.TRUE.equals(ov), false, "local_stretch"));
                list.add(MenuItem.option(Component.translatable("gui.videoplayer_immersiveviewing.fit.auto"), Boolean.FALSE.equals(ov), false, "local_auto"));
                list.add(MenuItem.option(Component.translatable("gui.videoplayer_immersiveviewing.menu.follow_global"), ov == null, false, "local_follow"));
                list.add(MenuItem.spacer());
                list.add(MenuItem.section(Component.translatable("gui.videoplayer_immersiveviewing.menu.global")));
                list.add(MenuItem.option(Component.translatable("gui.videoplayer_immersiveviewing.fit.stretch"), screenStretch, dis, "global_stretch"));
                list.add(MenuItem.option(Component.translatable("gui.videoplayer_immersiveviewing.fit.auto"), !screenStretch, dis, "global_auto"));
            }
            case "vr_hide" -> {
                list.add(new MenuItem(Component.translatable(armUiHidden
                        ? "gui.videoplayer_immersiveviewing.vr.show_arm"
                        : "gui.videoplayer_immersiveviewing.vr.hide_arm"), false, false));
                list.add(new MenuItem(Component.translatable(vrScreenHidden
                        ? "gui.videoplayer_immersiveviewing.vr.show_screen"
                        : "gui.videoplayer_immersiveviewing.vr.hide_screen"), false, false));
            }
            default -> {}
        }
        return list;
    }

    // ================================================================ danmaku settings panel (in-place)

    private void computeDanmakuPanel() {
        boolean showDensity = showDensityControls();
        dmW = Math.min(420, Math.max(300, width - 80));
        dmH = showDensity ? 268 : 236;
        dmX = (width - dmW) / 2;
        dmY = (height - dmH) / 2;
    }

    private boolean showDensityControls() {
        return VideoPlayerClient.config != null && VideoPlayerClient.config.danmakuRollingRangePercent == 100;
    }

    private void drawDanmakuPanel(GuiGraphics g, int mouseX, int mouseY) {
        computeDanmakuPanel();
        // panel frame
        g.fill(dmX, dmY, dmX + dmW, dmY + dmH, 0xF2101520);
        g.renderOutline(dmX, dmY, dmW, dmH, PANEL_BORDER);
        g.drawString(font, Component.translatable("gui.videoplayer_immersiveviewing.danmaku_settings.title"), dmX + 12, dmY + 10, TEXT, true);

        int pad = 12;
        int innerX = dmX + pad;
        int innerW = dmW - pad * 2;
        boolean showDensity = showDensityControls();
        int blockRow = dmY + 30;
        int rangeLabelY = dmY + 58;
        int rangeRow = dmY + 70;
        int densityLabelY = dmY + 98;
        int densityRow = dmY + 110;
        int speedLabelY = showDensity ? dmY + 138 : dmY + 98;
        int speedRow = showDensity ? dmY + 150 : dmY + 110;
        int opacityRow = speedRow + 30;
        int scaleRow = opacityRow + 24;
        int guardRow = scaleRow + 26;

        // Row 1: block toggles
        int bgap = 6;
        int bw = (innerW - bgap * 2) / 3;
        drawToggle(g, innerX, blockRow, bw, mouseX, mouseY,
                Component.translatable("gui.videoplayer_immersiveviewing.danmaku.block_rolling"),
                () -> VideoPlayerClient.config.danmakuBlockRolling,
                v -> { VideoPlayerClient.config.danmakuBlockRolling = v; saveDanmakuConfig(); });
        drawToggle(g, innerX + bw + bgap, blockRow, bw, mouseX, mouseY,
                Component.translatable("gui.videoplayer_immersiveviewing.danmaku.block_fixed"),
                () -> VideoPlayerClient.config.danmakuBlockFixed,
                v -> { VideoPlayerClient.config.danmakuBlockFixed = v; saveDanmakuConfig(); });
        drawToggle(g, innerX + (bw + bgap) * 2, blockRow, innerW - (bw + bgap) * 2, mouseX, mouseY,
                Component.translatable("gui.videoplayer_immersiveviewing.danmaku.block_colored"),
                () -> VideoPlayerClient.config.danmakuBlockColored,
                v -> { VideoPlayerClient.config.danmakuBlockColored = v; saveDanmakuConfig(); });

        // Display range
        g.drawString(font, Component.translatable("gui.videoplayer_immersiveviewing.danmaku.range"), innerX, rangeLabelY, TEXT_DIM, true);
        int rgap = 4;
        int rw = (innerW - rgap * (DANMAKU_RANGE_OPTIONS.length - 1)) / DANMAKU_RANGE_OPTIONS.length;
        for (int i = 0; i < DANMAKU_RANGE_OPTIONS.length; i++) {
            int opt = DANMAKU_RANGE_OPTIONS[i];
            int x = innerX + (rw + rgap) * i;
            int w = i == DANMAKU_RANGE_OPTIONS.length - 1 ? innerX + innerW - x : rw;
            boolean sel = VideoPlayerClient.config.danmakuRollingRangePercent == opt;
            drawChoiceButton(g, x, rangeRow, w, mouseX, mouseY, Component.literal(opt + "%"), sel);
        }

        // Density (only at 100%)
        if (showDensity) {
            g.drawString(font, Component.translatable("gui.videoplayer_immersiveviewing.danmaku.density"), innerX, densityLabelY, TEXT_DIM, true);
            int dgap = 4;
            int dw = (innerW - dgap * (DANMAKU_DENSITY_KEYS.length - 1)) / DANMAKU_DENSITY_KEYS.length;
            for (int i = 0; i < DANMAKU_DENSITY_KEYS.length; i++) {
                int x = innerX + (dw + dgap) * i;
                int w = i == DANMAKU_DENSITY_KEYS.length - 1 ? innerX + innerW - x : dw;
                boolean sel = VideoPlayerClient.config.danmakuDensityPreset == i;
                drawChoiceButton(g, x, densityRow, w, mouseX, mouseY, Component.translatable(DANMAKU_DENSITY_KEYS[i]), sel);
            }
        }

        // Speed
        g.drawString(font, Component.translatable("gui.videoplayer_immersiveviewing.danmaku.speed"), innerX, speedLabelY, TEXT_DIM, true);
        int sgap = 4;
        int sw = (innerW - sgap * (DANMAKU_SPEED_KEYS.length - 1)) / DANMAKU_SPEED_KEYS.length;
        for (int i = 0; i < DANMAKU_SPEED_KEYS.length; i++) {
            int x = innerX + (sw + sgap) * i;
            int w = i == DANMAKU_SPEED_KEYS.length - 1 ? innerX + innerW - x : sw;
            boolean sel = VideoPlayerClient.config.danmakuSpeedPreset == i;
            drawChoiceButton(g, x, speedRow, w, mouseX, mouseY, Component.translatable(DANMAKU_SPEED_KEYS[i]), sel);
        }

        // Opacity
        drawPanelSlider(g, "opacity", innerX, opacityRow, innerW, mouseX, mouseY,
                Component.translatable("gui.videoplayer_immersiveviewing.danmaku.opacity", sliderToOpacity(dmSliderValue("opacity"))),
                opacityToSlider(VideoPlayerClient.config.danmakuOpacity),
                v -> { VideoPlayerClient.config.danmakuOpacity = sliderToOpacity(v); saveDanmakuConfig(); });

        // Scale
        drawPanelSlider(g, "scale", innerX, scaleRow, innerW, mouseX, mouseY,
                Component.translatable("gui.videoplayer_immersiveviewing.danmaku.scale", sliderToScale(dmSliderValue("scale"))),
                scaleToSlider(VideoPlayerClient.config.danmakuScalePercent),
                v -> { VideoPlayerClient.config.danmakuScalePercent = sliderToScale(v); saveDanmakuConfig(); });

        // Bottom guard
        drawToggle(g, innerX, guardRow, innerW, mouseX, mouseY,
                Component.translatable("gui.videoplayer_immersiveviewing.danmaku.bottom_guard"),
                () -> VideoPlayerClient.config.danmakuBottomGuard,
                v -> { VideoPlayerClient.config.danmakuBottomGuard = v; saveDanmakuConfig(); });

        // Close X (top-right)
        int cx = dmX + dmW - 22, cy = dmY + 8;
        boolean xHover = isInside(mouseX, mouseY, cx, cy, 14, 14);
        g.drawString(font, "X", cx + 2, cy + 3, xHover ? ACCENT : TEXT_DIM, true);
    }

    private boolean handleDanmakuPanelClick(double mx, double my, int button) {
        computeDanmakuPanel();
        // Close button
        int cx = dmX + dmW - 22, cy = dmY + 8;
        if (inside(mx, my, cx, cy, 14, 14)) {
            danmakuPanelOpen = false;
            return true;
        }
        // Click inside panel → consume; outside → close
        if (!inside(mx, my, dmX, dmY, dmW, dmH)) {
            danmakuPanelOpen = false;
            return true;
        }
        // Sliders (checked by row bounds for dragging)
        int pad = 12, innerX = dmX + pad, innerW = dmW - pad * 2;
        boolean showDensity = showDensityControls();
        int speedRow = showDensity ? dmY + 150 : dmY + 110;
        int opacityRow = speedRow + 30;
        int scaleRow = opacityRow + 24;
        if (inside(mx, my, innerX, opacityRow, innerW, BTN)) {
            dmSliderDrag = "opacity";
            applyPanelSlider("opacity", mx, innerX, innerW);
            return true;
        }
        if (inside(mx, my, innerX, scaleRow, innerW, BTN)) {
            dmSliderDrag = "scale";
            applyPanelSlider("scale", mx, innerX, innerW);
            return true;
        }
        // Choice buttons
        int blockRow = dmY + 30;
        int rangeRow = dmY + 70;
        int densityRow = dmY + 110;
        int speedRow2 = showDensity ? dmY + 150 : dmY + 110;
        int guardRow = scaleRow + 26;
        int bgap = 6, bw = (innerW - bgap * 2) / 3;
        if (clickChoice(mx, my, innerX, blockRow, bw, bgap, 3, innerW, () -> {
            VideoPlayerClient.config.danmakuBlockRolling = !VideoPlayerClient.config.danmakuBlockRolling; saveDanmakuConfig();
        }, 0)) return true;
        if (clickChoice(mx, my, innerX, blockRow, bw, bgap, 3, innerW, () -> {
            VideoPlayerClient.config.danmakuBlockFixed = !VideoPlayerClient.config.danmakuBlockFixed; saveDanmakuConfig();
        }, 1)) return true;
        if (clickChoice(mx, my, innerX, blockRow, bw, bgap, 3, innerW, () -> {
            VideoPlayerClient.config.danmakuBlockColored = !VideoPlayerClient.config.danmakuBlockColored; saveDanmakuConfig();
        }, 2)) return true;

        for (int i = 0; i < DANMAKU_RANGE_OPTIONS.length; i++) {
            int rw = (innerW - 4 * (DANMAKU_RANGE_OPTIONS.length - 1)) / DANMAKU_RANGE_OPTIONS.length;
            int x = innerX + (rw + 4) * i;
            int w = i == DANMAKU_RANGE_OPTIONS.length - 1 ? innerX + innerW - x : rw;
            if (inside(mx, my, x, rangeRow, w, BTN)) {
                VideoPlayerClient.config.danmakuRollingRangePercent = DANMAKU_RANGE_OPTIONS[i];
                saveDanmakuConfig();
                return true;
            }
        }
        if (showDensity) {
            for (int i = 0; i < DANMAKU_DENSITY_KEYS.length; i++) {
                int dw = (innerW - 4 * (DANMAKU_DENSITY_KEYS.length - 1)) / DANMAKU_DENSITY_KEYS.length;
                int x = innerX + (dw + 4) * i;
                int w = i == DANMAKU_DENSITY_KEYS.length - 1 ? innerX + innerW - x : dw;
                if (inside(mx, my, x, densityRow, w, BTN)) {
                    VideoPlayerClient.config.danmakuDensityPreset = i;
                    saveDanmakuConfig();
                    return true;
                }
            }
        }
        for (int i = 0; i < DANMAKU_SPEED_KEYS.length; i++) {
            int sw = (innerW - 4 * (DANMAKU_SPEED_KEYS.length - 1)) / DANMAKU_SPEED_KEYS.length;
            int x = innerX + (sw + 4) * i;
            int w = i == DANMAKU_SPEED_KEYS.length - 1 ? innerX + innerW - x : sw;
            if (inside(mx, my, x, speedRow2, w, BTN)) {
                VideoPlayerClient.config.danmakuSpeedPreset = i;
                saveDanmakuConfig();
                return true;
            }
        }
        if (inside(mx, my, innerX, guardRow, innerW, BTN)) {
            VideoPlayerClient.config.danmakuBottomGuard = !VideoPlayerClient.config.danmakuBottomGuard;
            saveDanmakuConfig();
            return true;
        }
        return true;
    }

    private boolean clickChoice(double mx, double my, int innerX, int row, int bw, int gap, int count, int innerW, Runnable action, int index) {
        int x = innerX + (bw + gap) * index;
        int w = index == count - 1 ? innerX + innerW - x : bw;
        if (inside(mx, my, x, row, w, BTN)) {
            action.run();
            return true;
        }
        return false;
    }

    private int dmSliderValue(String which) {
        if (dmSliderDrag.equals(which)) {
            // updated in applyPanelSlider
            return "opacity".equals(which) ? cachedOpacitySlider : cachedScaleSlider;
        }
        return "opacity".equals(which) ? opacityToSlider(VideoPlayerClient.config.danmakuOpacity) : scaleToSlider(VideoPlayerClient.config.danmakuScalePercent);
    }

    private int cachedOpacitySlider;
    private int cachedScaleSlider;

    private void applyPanelSlider(String which, double mouseX, int innerX, int innerW) {
        float r = Mth.clamp((float) ((mouseX - innerX - 2) / (innerW - 4)), 0f, 1f);
        int v = Math.round(r * 100f);
        if ("opacity".equals(which)) {
            cachedOpacitySlider = v;
            VideoPlayerClient.config.danmakuOpacity = sliderToOpacity(v);
        } else {
            cachedScaleSlider = v;
            VideoPlayerClient.config.danmakuScalePercent = sliderToScale(v);
        }
    }

    private void drawPanelSlider(GuiGraphics g, String which, int x, int y, int w, int mouseX, int mouseY, Component label, int value, IntConsumer setter) {
        boolean hover = isInside(mouseX, mouseY, x, y, w, BTN);
        if (dmSliderDrag.equals(which)) {
            float r = Mth.clamp((mouseX - x - 2) / (float) (w - 4), 0f, 1f);
            int nv = Math.round(r * 100f);
            if ("opacity".equals(which)) cachedOpacitySlider = nv; else cachedScaleSlider = nv;
            setter.accept(nv);
            value = nv;
        }
        drawButtonBox(g, x, y, w, hover, NODE_BODY);
        int trackX = x + 4, trackY = y + BTN - 6, trackW = w - 8;
        g.fill(trackX, trackY, trackX + trackW, trackY + 2, TRACK);
        int fill = Math.round(trackW * Mth.clamp(value, 0, 100) / 100f);
        g.fill(trackX, trackY, trackX + fill, trackY + 2, ACCENT);
        int knob = trackX + Mth.clamp(fill, 0, trackW) - 2;
        g.fill(knob, trackY - 2, knob + 4, trackY + 4, TEXT);
        g.drawString(font, label, x + 4, y + 2, TEXT, true);
    }

    private boolean drawChoiceButton(GuiGraphics g, int x, int y, int w, int mouseX, int mouseY, Component label, boolean selected) {
        boolean hover = isInside(mouseX, mouseY, x, y, w, BTN);
        drawButtonBox(g, x, y, w, hover, selected ? 0xFF3A3320 : NODE_BODY);
        if (selected) g.renderOutline(x, y, w, BTN, ACCENT);
        g.drawCenteredString(font, label, x + w / 2, y + 5, selected ? ACCENT : TEXT);
        return hover;
    }

    private void drawToggle(GuiGraphics g, int x, int y, int w, int mouseX, int mouseY, Component label, java.util.function.BooleanSupplier get, java.util.function.Consumer<Boolean> set) {
        boolean on = get.getAsBoolean();
        boolean hover = isInside(mouseX, mouseY, x, y, w, BTN);
        drawButtonBox(g, x, y, w, hover, on ? 0xFF2B3A2A : NODE_BODY);
        if (on) g.renderOutline(x, y, w, BTN, ACCENT);
        g.drawCenteredString(font, label, x + w / 2, y + 5, on ? ACCENT : TEXT);
    }

    private static int opacityToSlider(int opacity) {
        int c = Mth.clamp(opacity, 20, 100);
        return Mth.clamp(Math.round((c - 20) * 100f / 80f), 0, 100);
    }

    private static int sliderToOpacity(int value) {
        return Mth.clamp(20 + Math.round(Mth.clamp(value, 0, 100) * 80f / 100f), 20, 100);
    }

    private static int scaleToSlider(int scale) {
        int c = Mth.clamp(scale, 50, 170);
        return Mth.clamp(Math.round((c - 50) * 100f / 120f), 0, 100);
    }

    private static int sliderToScale(int value) {
        return Mth.clamp(50 + Math.round(Mth.clamp(value, 0, 100) * 120f / 100f), 50, 170);
    }

    private boolean pendingClickConsumed = false;

    private void saveDanmakuConfig() {
        try {
            if (VideoPlayerClient.config != null) {
                VideoPlayerClient.config.danmakuOpacity = Mth.clamp(VideoPlayerClient.config.danmakuOpacity, 20, 100);
                VideoPlayerClient.config.danmakuScalePercent = Mth.clamp(VideoPlayerClient.config.danmakuScalePercent, 50, 170);
                VideoPlayerClient.config.danmakuSpeedPreset = Mth.clamp(VideoPlayerClient.config.danmakuSpeedPreset, 0, DANMAKU_SPEED_KEYS.length - 1);
                VideoPlayerClient.config.danmakuDensityPreset = Mth.clamp(VideoPlayerClient.config.danmakuDensityPreset, 0, DANMAKU_DENSITY_KEYS.length - 1);
                VideoPlayerClient.saveConfig();
            }
        } catch (Throwable ignored) {
        }
    }

    // ================================================================ queue window

    private void computeQueueWindow() {
        qW = Math.min(Math.max(360, width / 2 + 120), Math.max(260, width - 60));
        qH = Math.min(Math.max(240, height / 2 + 40), Math.max(200, height - 80));
        qX = (width - qW) / 2;
        qY = (height - qH) / 2;
    }

    private void openQueueWindow() {
        queueOpen = true;
        computeQueueWindow();
        if (queueInput == null) {
            queueInput = new EditBox(font, qX + 16, qY + qH - 34 + 5, qW - 12 - 12 - 56 - 6 - 8, 18, Component.translatable("gui.videoplayer_immersiveviewing.queue.url_hint"));
            queueInput.setMaxLength(VideoScreen.MAX_PLAY_URL_LENGTH);
            queueInput.setHint(Component.translatable("gui.videoplayer_immersiveviewing.queue.url_hint").withStyle(ChatFormatting.DARK_GRAY));
            queueInput.setBordered(false);
        }
        // re-position (bordered=false EditBox draws text flush at its own x/y, so inset it inside our frame)
        queueInput.setX(qX + 16);
        queueInput.setY(qY + qH - 34 + 5);
        queueInput.setWidth(qW - 12 - 12 - 56 - 6 - 8);
        queueInput.setVisible(true);
        addRenderableWidget(queueInput);
        queueScroll = 0;
    }

    private void closeQueueWindow() {
        queueOpen = false;
        if (queueInput != null) {
            queueInput.setFocused(false);
            removeWidget(queueInput);
        }
    }

    private void renderQueueWidgets(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick); // renders the URL EditBox widget
    }

    private void drawQueueWindow(GuiGraphics g, int mouseX, int mouseY) {
        computeQueueWindow();
        if (queueInput != null) {
            queueInput.setX(qX + 16);
            queueInput.setY(qY + qH - 34 + 5);
            queueInput.setWidth(qW - 12 - 12 - 56 - 6 - 8);
        }
        // shadow + frame
        g.fill(qX + 3, qY + 3, qX + qW + 3, qY + qH + 3, 0x60000000);
        g.fill(qX, qY, qX + qW, qY + qH, 0xF2101520);
        g.renderOutline(qX, qY, qW, qH, PANEL_BORDER);
        // title bar
        g.fill(qX + 1, qY + 1, qX + qW - 1, qY + 26, 0xFF1A2230);
        g.fill(qX + 1, qY + 26, qX + qW - 1, qY + 27, PANEL_BORDER);
        g.drawString(font, Component.translatable("gui.videoplayer_immersiveviewing.queue.title"), qX + 12, qY + 9, TEXT, true);

        // close X top-right
        int cx = qX + qW - 22, cy = qY + 5;
        boolean xHover = inside(mouseX, mouseY, cx, cy, 16, 16);
        g.fill(cx, cy, cx + 16, cy + 16, xHover ? 0xFF5A2A2A : 0xFF2A2F3A);
        g.renderOutline(cx, cy, 16, 16, xHover ? ACCENT : PANEL_BORDER);
        g.drawString(font, "X", cx + 5, cy + 4, xHover ? ACCENT : TEXT, true);

        // list area
        int listX = qX + 10, listY = qY + 34, listW = qW - 20, listH = qH - 34 - 44;
        g.fill(listX, listY, listX + listW, listY + listH, 0xFF10151F);
        g.renderOutline(listX, listY, listW, listH, PANEL_BORDER);

        List<VideoInfo> queue = currentQueue();
        if (queue.isEmpty()) {
            g.drawCenteredString(font, Component.translatable("gui.videoplayer_immersiveviewing.queue.empty"), listX + listW / 2, listY + listH / 2 - 4, TEXT_DIM);
        } else {
            int rowH = 20;
            int visibleRows = Math.max(1, (listH - 4) / rowH);
            queueScroll = Mth.clamp(queueScroll, 0, Math.max(0, queue.size() - visibleRows));
            g.enableScissor(listX + 1, listY + 1, listX + listW - 1, listY + listH - 1);
            ClientVideoScreen playback = target.getScreen();
            VideoInfo playingInfo = playback != null ? playback.currentPlaybackInfo() : null;
            for (int i = 0; i < queue.size(); i++) {
                int visI = i - queueScroll;
                int ry = listY + 3 + visI * rowH;
                if (ry + rowH < listY || ry > listY + listH) continue;
                VideoInfo info = queue.get(i);
                boolean isPlaying = i == 0 && matches(playingInfo, info);
                if (i == 0) g.fill(listX + 2, ry, listX + listW - 2, ry + rowH - 1, 0xFF1C2433);
                String status = isPlaying ? Component.translatable("gui.videoplayer_immersiveviewing.queue.playing").getString()
                        : Component.translatable("gui.videoplayer_immersiveviewing.queue.waiting").getString();
                String title = info.name() == null || info.name().isBlank() ? safe(info.rawPath()) : info.name();
                String line = (i + 1) + ". " + title + "  [" + status + "]";
                if (info.playerName() != null && !info.playerName().isBlank()) line += "  - " + info.playerName();
                g.drawString(font, font.plainSubstrByWidth(line, listW - 16), listX + 8, ry + 5, isPlaying ? ACCENT : TEXT, true);
            }
            g.disableScissor();
            if (queue.size() > visibleRows) {
                int trackH = listH - 8;
                int thumbH = Math.max(14, trackH * visibleRows / queue.size());
                int thumbY = listY + 4 + (trackH - thumbH) * queueScroll / Math.max(1, queue.size() - visibleRows);
                g.fill(listX + listW - 6, listY + 4, listX + listW - 3, listY + listH - 4, 0xFF1A2230);
                g.fill(listX + listW - 6, thumbY, listX + listW - 3, thumbY + thumbH, PANEL_BORDER);
            }
        }

        // bottom input row: bordered box drawn around EditBox
        int inputX = qX + 12, inputY = qY + qH - 34, playW = 56;
        int inputW = qW - 24 - playW - 6;
        g.fill(inputX, inputY, inputX + inputW, inputY + 18, 0xFF0C1018);
        g.renderOutline(inputX, inputY, inputW, 18, queueInput != null && queueInput.isFocused() ? ACCENT : PANEL_BORDER);
        // play button
        int playX = inputX + inputW + 6;
        boolean playHover = inside(mouseX, mouseY, playX, inputY, playW, 18);
        drawButtonBox(g, playX, inputY, playW, playHover, 0xFF2B3A2A);
        g.drawCenteredString(font, Component.translatable("gui.videoplayer_immersiveviewing.queue.play"), playX + playW / 2, inputY + 5, playHover ? ACCENT : TEXT);
        if (playHover) {
            addTooltip(Component.translatable("gui.videoplayer_immersiveviewing.queue.play").copy(), ChatFormatting.YELLOW);
        }
    }

    private List<VideoInfo> currentQueue() {
        List<VideoInfo> out = new ArrayList<>();
        if (target == null || target.infos == null) return out;
        for (VideoInfo info : target.infos) {
            if (info != null) out.add(info);
        }
        return out;
    }

    private static boolean matches(VideoInfo a, VideoInfo b) {
        if (a == null || b == null) return false;
        return a == b || a.equals(b)
                || (safe(a.name()).equals(safe(b.name())) && safe(a.playerName()).equals(safe(b.playerName())));
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }

    private void submitQueueUrl() {
        if (queueInput == null) return;
        String url = queueInput.getValue() == null ? "" : queueInput.getValue().trim();
        if (url.isEmpty()) return;
        ClientVideoScreen screen = target.getScreen();
        try {
            ClientPacketHandler.request(screen != null ? screen : target, url, result -> {
                if (result != null && ClientPacketHandler.denied(result) && minecraft != null && minecraft.player != null) {
                    minecraft.player.displayClientMessage(Component.translatable("gui.videoplayer_immersiveviewing.denied").withStyle(ChatFormatting.RED), true);
                }
            });
            queueInput.setValue("");
        } catch (Throwable ignored) {
        }
    }

    private boolean handleQueueClick(double mx, double my, int button) {
        computeQueueWindow();
        // close X
        int cx = qX + qW - 22, cy = qY + 5;
        if (inside(mx, my, cx, cy, 16, 16)) {
            closeQueueWindow();
            return true;
        }
        // outside → close
        if (!inside(mx, my, qX, qY, qW, qH)) {
            closeQueueWindow();
            return true;
        }
        // play button
        int inputX = qX + 12, inputY = qY + qH - 34, playW = 56;
        int inputW = qW - 24 - playW - 6;
        int playX = inputX + inputW + 6;
        if (inside(mx, my, playX, inputY, playW, 18)) {
            submitQueueUrl();
            return true;
        }
        // input focus
        if (queueInput != null) {
            if (inside(mx, my, inputX, inputY, inputW, 18)) {
                queueInput.setFocused(true);
                queueInput.mouseClicked(mx, my, button);
            } else {
                queueInput.setFocused(false);
            }
        }
        return true;
    }

    // ================================================================ observe mini

    private void drawObserveMini(GuiGraphics g) {
        int w = Math.max(160, width / 4), h = Math.round(w * 9f / 16f);
        int x = 12, y = 12;
        g.fill(x - 2, y - 2, x + w + 2, y + h + 2, 0xE0101520);
        g.renderOutline(x - 2, y - 2, w + 4, h + 4, PANEL_BORDER);
        WorldCapture.drawFlipped(g, x, y, w, h);
        g.fill(x, y + h - 14, x + w, y + h, 0x90000000);
        g.drawString(font, Component.translatable("gui.videoplayer_immersiveviewing.observe.hold_hint"), x + 4, y + h - 11, TEXT, true);
    }

    // ================================================================ input

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (pendingSeekTargetMs >= 0) {
            cancelPendingSeek();
            dragProgressMs = -1;
        }
        if (observingHold) return true;
        if (armUiHidden) return handleArmHiddenClick(mx, my, button);
        if (button == 1) {
            if (!VrBridge.isVrActive() && !anyModalOpen() && openMenu == null && my <= TOP_BAR_H
                    && isInside((int) mx, (int) my, chatButtonVisualX(), 10, BTN, BTN)) {
                openChatQuickInput();
                return true;
            }
            return super.mouseClicked(mx, my, button);
        }
        if (button != 0) return super.mouseClicked(mx, my, button);

        // modal windows first
        if (chatQuickOpen) {
            return handleChatQuickClick(mx, my, button);
        }
        if (danmakuPanelOpen) {
            return handleDanmakuPanelClick(mx, my, button);
        }
        if (vrSettingsOpen) {
            return handleVrSettingsClick(mx, my, button);
        }
        if (chatPanelOpen) {
            return handleChatPanelClick(mx, my, button);
        }
        if (qualityPanelOpen) {
            return handleQualityPanelClick(mx, my, button);
        }
        if (queueOpen) {
            return handleQueueClick(mx, my, button);
        }

        // popup menu (may be opened anywhere in the screen above the bar)
        if (openMenu != null && popupBounds != null) {
            if (handlePopupClick(mx, my)) return true;
            closePopup();
        }

        // top bar
        if (my <= TOP_BAR_H) {
            if (isInside((int) mx, (int) my, lockButtonX(), 10, BTN, BTN)) {
                globalLocked = !globalLocked;
                return true;
            }
            if (!vrUiStyle()
                    && isInside((int) mx, (int) my, observeButtonX(), 10, BTN, BTN)) {
                observingHold = true;
                startObserveLook();
                return true;
            }
            if (isInside((int) mx, (int) my, chatButtonVisualX(), 10, BTN, BTN)) {
                if (vrUiStyle()) {
                    chatDragActive = true;
                    chatDragStartX = mx;
                    chatDragOffset = 0f;
                    return true;
                }
                toggleChatPanel(false);
                return true;
            }
            String label = target.name == null ? "" : target.name;
            int sw = Math.max(110, font.width(label) + 28);
            int sx = (width - sw) / 2;
            if (isInside((int) mx, (int) my, sx, 10, sw, BTN)) {
                openMenu = openMenu != null && openMenu.equals("switch") ? null : "switch";
                popupKeyIndex = -1;
                popupKeyMode = false;
                popupX = sx;
                popupY = 32;
                return true;
            }
            if (isInside((int) mx, (int) my, pauseButtonX(), 10, BTN, BTN)) {
                boolean next = !localPaused;
                if (!next) pauseViaKey = false;
                setLocalPaused(next);
                return true;
            }
        }

        // bottom bar (only if visible/active)
        if (fade > 0.02f && my >= height - BOTTOM_BAR_H) {
            int top = height - BOTTOM_BAR_H;
            int px = PROGRESS_X, pw = Math.max(80, width - PROGRESS_W_MARGIN), py = top + 12;
            if (inside(mx, my, px, py - 6, pw, 18) && canSeek(target.getScreen())) {
                if (!globalLocked) {
                    dragProgressMs = progressFromMouse(mx, px, pw);
                }
                return true;
            }
            int rowY = top + ROW_Y_OFFSET;
            int bx = 12;
            if (inside(mx, my, bx, rowY, SLIDER_VOL_W, BTN)) {
                draggingSlider = sliderKey(SLIDER_VOL_W, Component.translatable("gui.videoplayer_immersiveviewing.volume"));
                applyBottomSlider(draggingSlider, mx, bx, SLIDER_VOL_W);
                return true;
            }
            bx += SLIDER_VOL_W + 6;
            if (inside(mx, my, bx, rowY, SLIDER_BRI_W, BTN)) {
                draggingSlider = sliderKey(SLIDER_BRI_W, Component.translatable("gui.videoplayer_immersiveviewing.brightness"));
                applyBottomSlider(draggingSlider, mx, bx, SLIDER_BRI_W);
                return true;
            }
            bx += SLIDER_BRI_W + 6;
            if ((VrBridge.isVrActive() || ClientConfig.get().debug)
                    && inside(mx, my, width - BTN - 8, rowY, BTN, BTN)) {
                onIconClick("vr_hide");
                return true;
            }
            for (String id : activeIconIds()) {
                if (inside(mx, my, bx, rowY, BTN, BTN)) {
                    onIconClick(id);
                    return true;
                }
                bx += BTN + 4;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    private void applyBottomSlider(String key, double mx, int x, int w) {
        float r = Mth.clamp((float) ((mx - x - 2) / (w - 4)), 0f, 1f);
        int v = Math.round(r * 100f);
        if (key.startsWith(SLIDER_VOL_W + "|")) {
            ClientVideoScreen cur = target.getScreen();
            if (cur != null) VolumeCompat.set(cur, v);
        } else {
            if (VideoPlayerClient.config != null) VideoPlayerClient.config.brightness = Mth.clamp(v, 0, 100);
        }
    }

    private double progressFromMouse(double mx, int px, int pw) {
        float r = Mth.clamp((float) ((mx - px) / pw), 0f, 1f);
        IVideoPlayer p = target.getScreen() != null ? target.getScreen().player : null;
        long total = p != null ? Math.max(0, p.getTotalProgress()) : 0;
        return Math.round(r * total);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (observingHold || armUiHidden) return true;
        if (chatDragActive) {
            chatDragOffset = Mth.clamp((float) (chatDragStartX - mx), 0f, maxChatDrag());
            return true;
        }
        if (chatQuickOpen && quickChatInput != null && quickChatInput.isFocused()) {
            quickChatInput.mouseDragged(mx, my, button, dx, dy);
            return true;
        }
        if (chatPanelOpen && chatInput != null && chatInput.isFocused()) {
            chatInput.mouseDragged(mx, my, button, dx, dy);
            return true;
        }
        if (danmakuPanelOpen && !dmSliderDrag.isEmpty()) {
            computeDanmakuPanel();
            int innerX = dmX + 12, innerW = dmW - 24;
            applyPanelSlider(dmSliderDrag, mx, innerX, innerW);
            return true;
        }
        if (vrSettingsOpen && !vrSliderDrag.isEmpty()) {
            applyVrSliderDrag(mx);
            return true;
        }
        if (!draggingSlider.isEmpty()) {
            int top = height - BOTTOM_BAR_H;
            int rowY = top + ROW_Y_OFFSET;
            if (draggingSlider.startsWith(SLIDER_VOL_W + "|")) {
                applyBottomSlider(draggingSlider, mx, 12, SLIDER_VOL_W);
            } else {
                applyBottomSlider(draggingSlider, mx, 12 + SLIDER_VOL_W + 6, SLIDER_BRI_W);
            }
            return true;
        }
        if (dragProgressMs >= 0) {
            int px = PROGRESS_X, pw = Math.max(80, width - PROGRESS_W_MARGIN);
            dragProgressMs = progressFromMouse(mx, px, pw);
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (armUiHidden) return true;
        if (chatDragActive) {
            float max = maxChatDrag();
            boolean quick = max > 0f && chatDragOffset > max * 0.5f;
            chatDragActive = false;
            chatDragOffset = 0f;
            if (quick) openChatQuickInput();
            else toggleChatPanel(false);
            return true;
        }
        if (observingHold) {
            if (button == 0 && observeByMouse) endObserveLook();
            return true;
        }
        if (!dmSliderDrag.isEmpty()) {
            dmSliderDrag = "";
            saveDanmakuConfig();
            return true;
        }
        if (!vrSliderDrag.isEmpty()) {
            vrSliderDrag = "";
            ClientConfig.get().save();
            return true;
        }
        if (!draggingSlider.isEmpty()) {
            draggingSlider = "";
            try {
                if (VideoPlayerClient.config != null) VideoPlayerClient.saveConfig();
            } catch (Throwable ignored) {
            }
            return true;
        }
        if (dragProgressMs >= 0) {
            long targetMs = Math.max(0L, Math.round(dragProgressMs));
            dragProgressMs = -1;
            ClientVideoScreen playback = target.getScreen();
            if (playback != null && canSeek(playback) && !globalLocked) {
                applySeek(playback, targetMs);
            }
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        if (observingHold || armUiHidden) return true;
        if (queueOpen) {
            computeQueueWindow();
            if (inside(mx, my, qX, qY, qW, qH)) {
                List<VideoInfo> q = currentQueue();
                int listH = qH - 34 - 44;
                int visibleRows = Math.max(1, (listH - 4) / 20);
                int maxScroll = Math.max(0, q.size() - visibleRows);
                queueScroll = Mth.clamp(queueScroll - (int) Math.signum(scrollY), 0, maxScroll);
                return true;
            }
        }
        return super.mouseScrolled(mx, my, scrollX, scrollY);
    }

    /** Seek safely: local preview to target, then ask the server to seek the same position. */
    private void applySeek(ClientVideoScreen playback, long targetMs) {
        try {
            long total = playback.player != null ? playback.player.getTotalProgress() : 0;
            long guard = Math.min(1000L, Math.max(1L, total / 20L));
            long clamped = Mth.clamp(targetMs, 0L, Math.max(0L, total - guard));
            ClientPacketHandler.seek(playback, clamped);
        } catch (Throwable ignored) {
        }
    }

    private boolean canSeek(ClientVideoScreen playback) {
        if (playback == null || playback.player == null) return false;
        if (!ClientPermissionCache.allowedOrUnknown(VideoPermissionAction.SEEK, playback)) return false;
        VideoInfo info = playback.currentPlaybackInfo();
        return info != null && info.seekable() && playback.player.canSetProgress() && playback.player.getTotalProgress() > 0;
    }

    private void onIconClick(String id) {
        switch (id) {
            case "quality" -> {
                openMenu = null;
                toggleQualityPanel(false);
            }
            case "danmaku" -> {
                ClientDanmakuController.toggleGlobal();
                openMenu = null;
            }
            case "danmaku_settings" -> {
                openMenu = null;
                danmakuPanelOpen = !danmakuPanelOpen;
                if (danmakuPanelOpen) {
                    computeDanmakuPanel();
                    cachedOpacitySlider = opacityToSlider(VideoPlayerClient.config.danmakuOpacity);
                    cachedScaleSlider = scaleToSlider(VideoPlayerClient.config.danmakuScalePercent);
                    dmSliderDrag = "";
                }
            }
            case "queue" -> {
                openMenu = null;
                if (queueOpen) closeQueueWindow();
                else openQueueWindow();
            }
            case "audio" -> {
                audioExclusive = !audioExclusive;
                ClientConfig.get().audioExclusive = audioExclusive;
                ClientConfig.get().save();
                if (audioExclusive) AudioExclusive.apply(target);
                else AudioExclusive.restore();
                openMenu = null;
            }
            case "vr_settings" -> {
                openMenu = null;
                vrSettingsOpen = !vrSettingsOpen;
                vrSliderDrag = "";
                if (vrSettingsOpen) computeVrPanel();
            }
            case "vr_hide" -> {
                openMenu = openMenu != null && openMenu.equals("vr_hide") ? null : "vr_hide";
                int top = height - BOTTOM_BAR_H;
                popupX = Math.max(4, Math.min(width - 160, width - BTN - 8));
                popupY = top - 90;
            }
            default -> {
                openMenu = openMenu != null && openMenu.equals(id) ? null : id;
                popupKeyIndex = -1;
                popupKeyMode = false;
                int top = height - BOTTOM_BAR_H;
                popupX = Math.max(4, Math.min(width - 160, iconX(id)));
                popupY = top - 90;
            }
        }
    }

    /** Replays the bottom-bar layout to find the x of an icon id. */
    private int iconX(String id) {
        if ("vr_hide".equals(id)) return width - BTN - 8;
        int bx = 12 + SLIDER_VOL_W + 6 + SLIDER_BRI_W + 6;
        for (String s : activeIconIds()) {
            if (s.equals(id)) return bx;
            bx += BTN + 4;
        }
        return bx;
    }

    private void onMenuClick(String id, int idx, String action) {
        ClientVideoScreen playback = target.getScreen();
        if ("vr_hide".equals(id)) {
            if (idx == 0) {
                // Toggling the arm UI always closes this popup, even in VR (layout switches).
                setArmUiHidden(!armUiHidden);
                openMenu = null;
                popupBounds = null;
                popupRows.clear();
            } else if (idx == 1) {
                vrScreenHidden = !vrScreenHidden;
                ClientConfig cfg = ClientConfig.get();
                cfg.vrScreenHidden = vrScreenHidden;
                cfg.save();
                closePopupIfNotVrStyle();
            }
            return;
        }
        switch (id) {
            case "switch" -> {
                List<ClientVideoScreen> screens = ScreenLookup.screensIn(area);
                if (idx < screens.size()) {
                    openMenu = null;
                    popupBounds = null;
                    switchTarget(screens.get(idx), area);
                    return;
                }
            }
            case "fit" -> {
                closePopupIfNotVrStyle();
                if (target == null || action == null) return;
                switch (action) {
                    case "local_stretch" -> ClientConfig.get().setFit(screenKey(), true);
                    case "local_auto" -> ClientConfig.get().setFit(screenKey(), false);
                    case "local_follow" -> ClientConfig.get().clearFit(screenKey());
                    case "global_stretch" -> {
                        if (!globalLocked && canScreen(VideoPermissionAction.SET_SCALE)) setScreenFill(target, true);
                    }
                    case "global_auto" -> {
                        if (!globalLocked && canScreen(VideoPermissionAction.SET_SCALE)) setScreenFill(target, false);
                    }
                }
                return;
            }
            case "manage" -> {
                if ("letterbox_bg".equals(action)) {
                    // Cycling desktop option: keep the popup open so it can be clicked repeatedly.
                    ClientConfig cfg = ClientConfig.get();
                    cfg.letterboxBg = (cfg.letterboxBg + 1) % 3;
                    cfg.save();
                    return;
                }
                closePopupIfNotVrStyle();
                if (idx == 0) {
                    if (target != null && canScreen(VideoPermissionAction.SYNC)) ClientPacketHandler.sync(target);
                } else if (idx == 1) {
                    if (target != null && canScreen(VideoPermissionAction.VOTE_SKIP)) ClientPacketHandler.skip(target, false);
                } else if (idx == 2) {
                    if (!globalLocked && target != null && canScreen(VideoPermissionAction.FORCE_SKIP)) ClientPacketHandler.skip(target, true);
                }
                return;
            }
            case "video_type" -> {
                closePopupIfNotVrStyle();
                if (target == null || action == null) return;
                switch (action) {
                    case "local_2d" -> ClientConfig.get().setStereoOverride(screenKey(), false);
                    case "local_3d" -> ClientConfig.get().setStereoOverride(screenKey(), true);
                    case "local_follow" -> ClientConfig.get().setStereoOverride(screenKey(), null);
                    case "global_2d" -> {
                        if (!globalLocked && canScreen(VideoPermissionAction.UPDATE_SCREEN)) setScreenStereo(target, false);
                    }
                    case "global_3d" -> {
                        if (!globalLocked && canScreen(VideoPermissionAction.UPDATE_SCREEN)) setScreenStereo(target, true);
                    }
                }
                return;
            }
            case "surface" -> {
                closePopupIfNotVrStyle();
                if (!globalLocked && target != null && canScreen(VideoPermissionAction.UPDATE_SCREEN)) {
                    boolean wantSphere = idx == 1;
                    if ((target.surface == ScreenSurface.SPHERE_360) != wantSphere && (wantSphere ? target.spherePreset : true)) toggleSurface(target);
                }
                return;
            }
            case "quality" -> {
                closePopupIfNotVrStyle();
                if (playback == null || action == null || VideoPlayerClient.config == null) return;
                boolean bili = isBili(playback);
                boolean yt = isYouTube(playback);
                if (!bili && !yt) return;
                int q;
                if ("quality_follow".equals(action)) {
                    q = followGlobalQuality(bili);
                } else if (action.startsWith("quality:")) {
                    try {
                        q = Integer.parseInt(action.substring("quality:".length()));
                    } catch (NumberFormatException e) {
                        return;
                    }
                } else {
                    return;
                }
                if (bili) VideoPlayerClient.config.bilibiliQuality = q;
                else VideoPlayerClient.config.youtubeQuality = q;
                VideoPlayerClient.saveConfig();
                ClientPacketHandler.reloadQualityPlayback(playback);
                return;
            }
            case "cc" -> {
                closePopupIfNotVrStyle();
                if ("cc_screen".equals(action)) {
                    ClientConfig cfg = ClientConfig.get();
                    cfg.vrSubtitleScreen = (cfg.vrSubtitleScreen + 1) % 3;
                    cfg.save();
                    return;
                }
                if ("cc_arm".equals(action)) {
                    ClientConfig cfg = ClientConfig.get();
                    cfg.vrSubtitleArm = !cfg.vrSubtitleArm;
                    cfg.save();
                    return;
                }
                if (playback != null) {
                    ClientSubtitleController sub = playback.subtitles();
                    ClientConfig cfg = ClientConfig.get();
                    if (idx == 0) {
                        sub.select("");
                        cfg.ccSubtitleEnabled = false;
                        cfg.save();
                    } else if (sub.options().size() > idx - 1) {
                        ClientSubtitleController.Option chosen = sub.options().get(idx - 1);
                        sub.select(chosen.key());
                        cfg.ccSubtitleEnabled = true;
                        cfg.ccSubtitleKey = chosen.key() == null ? "" : chosen.key();
                        cfg.ccSubtitleLabel = chosen.label() == null ? "" : chosen.label();
                        cfg.ccSubtitleLanguage = chosen.language() == null ? "" : chosen.language();
                        cfg.save();
                    }
                }
                return;
            }
            default -> {}
        }
        closePopupIfNotVrStyle();
    }

    // ================================================================ base actions

    private void setScreenStereo(ClientVideoScreen screen, boolean stereo3d) {
        if (screen.stereo3d == stereo3d) return;
        VideoScreen cfg = displayConfigFrom(screen);
        cfg.stereo3d = stereo3d;
        sendDisplayConfig(screen, cfg);
    }

    private void setScreenFill(ClientVideoScreen screen, boolean stretch) {
        if (screen.fill == stretch) return;
        // VideoPlayer's UPDATE_SCREEN display-config payload does not carry `fill`; screen-fit
        // changes must go through SET_SCALE (with unchanged scaleX/scaleY) like the base mod.
        ClientPacketHandler.setScale(screen, stretch, screen.scaleX, screen.scaleY);
    }

    String screenKey() {
        return ClientConfig.key(currentServerKey(), target.area.dim, target.area.name, target.name);
    }

    private Boolean stereoOverride() {
        return target == null ? null : ClientConfig.get().stereoOverride(screenKey());
    }

    private Boolean fitOverride() {
        return target == null ? null : ClientConfig.get().fitOverride(screenKey());
    }

    boolean effectiveStereo() {
        if (target == null) return false;
        Boolean ov = stereoOverride();
        return ov != null ? ov : target.stereo3d;
    }

    private int followGlobalQuality(boolean bili) {
        try {
            if (bili) {
                int lim = com.github.squi2rel.vp.provider.bilibili.BiliQuality.normalizeScreenLimit(
                        target.metadata.getInt(ScreenMetadata.KEY_BILIBILI_QUALITY, com.github.squi2rel.vp.provider.bilibili.BiliQuality.UNLIMITED));
                // Following the screen means leaving quality choice entirely to the screen limit.
                return com.github.squi2rel.vp.provider.bilibili.BiliQuality.providerLimit(lim);
            }
            int lim = com.github.squi2rel.vp.provider.youtube.YouTubeQuality.normalizeScreenLimit(
                    target.metadata.getInt(ScreenMetadata.KEY_YOUTUBE_QUALITY, com.github.squi2rel.vp.provider.youtube.YouTubeQuality.AUTO));
            return lim == com.github.squi2rel.vp.provider.youtube.YouTubeQuality.AUTO
                    ? com.github.squi2rel.vp.provider.youtube.YouTubeQuality.AUTO : lim;
        } catch (Throwable ignored) {
            return bili ? com.github.squi2rel.vp.provider.bilibili.BiliQuality.DEFAULT_QN
                    : com.github.squi2rel.vp.provider.youtube.YouTubeQuality.AUTO;
        }
    }

    private static String qualityLabel(boolean bili, int q) {
        String key = bili ? com.github.squi2rel.vp.provider.bilibili.BiliQuality.translationKey(q)
                : com.github.squi2rel.vp.provider.youtube.YouTubeQuality.translationKey(q);
        String s = Component.translatable(key).getString();
        if (s == null || s.isBlank() || s.equals(key)) {
            s = bili ? com.github.squi2rel.vp.provider.bilibili.BiliQuality.fallbackLabel(q)
                    : com.github.squi2rel.vp.provider.youtube.YouTubeQuality.fallbackLabel(q);
        }
        return s;
    }

    private void toggleSurface(ClientVideoScreen screen) {
        VideoScreen cfg = displayConfigFrom(screen);
        cfg.surface = screen.surface == ScreenSurface.SPHERE_360 ? ScreenSurface.FLAT : ScreenSurface.SPHERE_360;
        sendDisplayConfig(screen, cfg);
    }

    private static VideoScreen displayConfigFrom(ClientVideoScreen screen) {
        VideoScreen cfg = new VideoScreen(screen.area, screen.name, copyVertices(screen.vertices), screen.source == null ? "" : screen.source);
        cfg.copyDisplayConfigFrom(screen);
        return cfg;
    }

    private static List<Vector3f> copyVertices(List<Vector3f> vertices) {
        List<Vector3f> out = new ArrayList<>();
        if (vertices != null) for (Vector3f v : vertices) out.add(new Vector3f(v));
        return out;
    }

    private static void sendDisplayConfig(ClientVideoScreen screen, VideoScreen cfg) {
        try {
            ClientPacketHandler.updateScreen(screen, copyVertices(screen.vertices), screen.source == null ? "" : screen.source, cfg, result -> {});
        } catch (Throwable ignored) {
        }
    }

    private boolean canScreen(VideoPermissionAction action) {
        return target == null || ClientPermissionCache.allowedOrUnknown(action, target);
    }

    /** True when the current video is from a platform whose CC subtitles may need a platform login. */
    private static boolean isSubtitleLoginMissing(ClientVideoScreen s) {
        if (s == null || !isBili(s)) return false;
        try {
            Class<?> cookie = Class.forName("com.github.squi2rel.vp.danmaku.BiliCookie");
            Object header = cookie.getMethod("header").invoke(null);
            if (!(header instanceof String str) || str.isBlank()) return true;
            // Anonymous buvid cookies may exist without a login; only a non-empty SESSDATA
            // means the Bilibili account is actually signed in.
            for (String part : str.split(";")) {
                int eq = part.indexOf('=');
                if (eq > 0 && "SESSDATA".equals(part.substring(0, eq).trim())
                        && !part.substring(eq + 1).trim().isEmpty()) {
                    return false;
                }
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isBili(ClientVideoScreen s) {
        VideoInfo info = s.currentPlaybackInfo();
        return info != null && info.rawPath() != null && com.github.squi2rel.vp.provider.bilibili.BiliBiliVideoProvider.isBiliVideoRawPath(info.rawPath());
    }

    private static boolean isYouTube(ClientVideoScreen s) {
        VideoInfo info = s.currentPlaybackInfo();
        return info != null && info.rawPath() != null && com.github.squi2rel.vp.provider.YouTubeProvider.isYouTubeRawPath(info.rawPath());
    }

    private String localBiliLabel() {
        int q = VideoPlayerClient.config == null ? com.github.squi2rel.vp.provider.bilibili.BiliQuality.DEFAULT_QN : com.github.squi2rel.vp.provider.bilibili.BiliQuality.normalizeClient(VideoPlayerClient.config.bilibiliQuality);
        return tr(com.github.squi2rel.vp.provider.bilibili.BiliQuality.translationKey(q));
    }

    private String localYouTubeLabel() {
        int q = VideoPlayerClient.config == null ? com.github.squi2rel.vp.provider.youtube.YouTubeQuality.AUTO : com.github.squi2rel.vp.provider.youtube.YouTubeQuality.normalizeClient(VideoPlayerClient.config.youtubeQuality);
        return tr(com.github.squi2rel.vp.provider.youtube.YouTubeQuality.translationKey(q));
    }

    private String screenBiliLabel() {
        int q = com.github.squi2rel.vp.provider.bilibili.BiliQuality.normalizeScreenLimit(target.metadata.getInt(ScreenMetadata.KEY_BILIBILI_QUALITY, com.github.squi2rel.vp.provider.bilibili.BiliQuality.UNLIMITED));
        return tr(com.github.squi2rel.vp.provider.bilibili.BiliQuality.translationKey(q));
    }

    private String screenYouTubeLabel() {
        int q = com.github.squi2rel.vp.provider.youtube.YouTubeQuality.normalizeScreenLimit(target.metadata.getInt(ScreenMetadata.KEY_YOUTUBE_QUALITY, com.github.squi2rel.vp.provider.youtube.YouTubeQuality.AUTO));
        return tr(com.github.squi2rel.vp.provider.youtube.YouTubeQuality.translationKey(q));
    }

    private static String tr(String key) {
        return Component.translatable(key).getString();
    }

    private void cycleLocalQuality() {
        ClientVideoScreen playback = target.getScreen();
        if (playback == null || VideoPlayerClient.config == null) return;
        try {
            if (isBili(playback)) {
                int[] opts = com.github.squi2rel.vp.provider.bilibili.BiliQuality.options();
                int cur = com.github.squi2rel.vp.provider.bilibili.BiliQuality.normalizeClient(VideoPlayerClient.config.bilibiliQuality);
                int next = opts[0];
                for (int i = 0; i < opts.length; i++) if (opts[i] == cur) next = opts[(i + 1) % opts.length];
                VideoPlayerClient.config.bilibiliQuality = next;
                VideoPlayerClient.saveConfig();
                ClientPacketHandler.reloadQualityPlayback(playback);
            } else if (isYouTube(playback)) {
                int[] opts = com.github.squi2rel.vp.provider.youtube.YouTubeQuality.options();
                int cur = com.github.squi2rel.vp.provider.youtube.YouTubeQuality.normalizeClient(VideoPlayerClient.config.youtubeQuality);
                int next = opts[0];
                for (int i = 0; i < opts.length; i++) if (opts[i] == cur) next = opts[(i + 1) % opts.length];
                VideoPlayerClient.config.youtubeQuality = next;
                VideoPlayerClient.saveConfig();
                ClientPacketHandler.reloadQualityPlayback(playback);
            }
        } catch (Throwable ignored) {
        }
    }

    private void cycleScreenQuality() {
        if (target == null) return;
        try {
            if (isBili(target)) {
                int[] opts = com.github.squi2rel.vp.provider.bilibili.BiliQuality.options();
                int cur = com.github.squi2rel.vp.provider.bilibili.BiliQuality.normalizeScreenLimit(target.metadata.getInt(ScreenMetadata.KEY_BILIBILI_QUALITY, com.github.squi2rel.vp.provider.bilibili.BiliQuality.UNLIMITED));
                int next = com.github.squi2rel.vp.provider.bilibili.BiliQuality.UNLIMITED;
                for (int i = 0; i < opts.length; i++) if (opts[i] == cur) next = i + 1 < opts.length ? opts[i + 1] : com.github.squi2rel.vp.provider.bilibili.BiliQuality.UNLIMITED;
                ClientPacketHandler.setMetadata(target, ScreenMetadata.KEY_BILIBILI_QUALITY, MetaValue.ofInt(next));
            } else if (isYouTube(target)) {
                int[] opts = com.github.squi2rel.vp.provider.youtube.YouTubeQuality.options();
                int cur = com.github.squi2rel.vp.provider.youtube.YouTubeQuality.normalizeScreenLimit(target.metadata.getInt(ScreenMetadata.KEY_YOUTUBE_QUALITY, com.github.squi2rel.vp.provider.youtube.YouTubeQuality.AUTO));
                int next = com.github.squi2rel.vp.provider.youtube.YouTubeQuality.AUTO;
                for (int i = 0; i < opts.length; i++) if (opts[i] == cur) next = i + 1 < opts.length ? opts[i + 1] : com.github.squi2rel.vp.provider.youtube.YouTubeQuality.AUTO;
                ClientPacketHandler.setMetadata(target, ScreenMetadata.KEY_YOUTUBE_QUALITY, MetaValue.ofInt(next));
            }
        } catch (Throwable ignored) {
        }
    }

    // ================================================================ tooltips (wrapped, clamped)

    /** Normal single-line tooltip text is always drawn white. */
    /** Shortcut suffix shown in tooltip titles; empty in VR or when there is no shortcut. */
    private Component shortcutHint(String key, boolean hold) {
        if (vrUiStyle()) return Component.empty();
        String text;
        if (hold) {
            String holdKey = "Q".equals(key) ? "gui.videoplayer_immersiveviewing.shortcut.hold.q"
                    : "E".equals(key) ? "gui.videoplayer_immersiveviewing.shortcut.hold.e"
                    : "gui.videoplayer_immersiveviewing.shortcut.hold_suffix";
            text = "gui.videoplayer_immersiveviewing.shortcut.hold.q".equals(holdKey) || "gui.videoplayer_immersiveviewing.shortcut.hold.e".equals(holdKey)
                    ? Component.translatable(holdKey).getString()
                    : Component.translatable(holdKey, key).getString();
        } else {
            text = key;
        }
        return Component.literal("（" + text + "）");
    }

    private Component withShortcut(Component title, String key, boolean hold) {
        Component hint = shortcutHint(key, hold);
        if (hint.getString().isEmpty()) return title;
        return Component.empty().append(title).append(hint);
    }

    private void addTooltip(Component line, ChatFormatting color) {
        tooltipLines.add(line.copy().withStyle(ChatFormatting.WHITE));
    }

    /** Explicit colored tooltip line or paragraph. */
    private void addTooltipLine(Component line, ChatFormatting color) {
        tooltipLines.add(line.copy().withStyle(color));
    }

    private void addWrappedTooltip(String text, int maxWidth) {
        if (text == null || text.isEmpty()) return;
        tooltipLines.add(Component.literal(text).withStyle(ChatFormatting.WHITE));
    }

    private void drawTooltip(GuiGraphics g, int mouseX, int mouseY) {
        if (tooltipLines.isEmpty()) return;
        int maxTextW = Math.min(220, Math.max(80, width - 20));
        List<FormattedCharSequence> lines = new ArrayList<>();
        for (Component paragraph : tooltipLines) {
            lines.addAll(font.split(paragraph, maxTextW));
        }
        tooltipLines.clear();
        if (!lines.isEmpty()) {
            // Use Minecraft's own deferred tooltip renderer (same path as vanilla/Vivecraft screens):
            // drawn after Screen.render, follows the mouse and always sits above the whole UI.
            setTooltipForNextRenderPass(lines);
        }
    }

    // ================================================================ drawing helpers

    private void drawButtonBox(GuiGraphics g, int x, int y, int w, boolean hover, int fill) {
        g.fill(x, y, x + w, y + BTN, hover ? SELECTED_BG : fill);
        g.renderOutline(x, y, w, BTN, hover ? ACCENT : PANEL_BORDER);
    }

    /**
     * Draw an 18x18 pixel icon exported by tools/icon-editor.html.
     * '.' = transparent, '#' = tinted with the current button state colour,
     * 'a'..'z' = fixed colour from palette (in order of first appearance).
     */
    private void drawPixelIcon(GuiGraphics g, int x, int y, String[] rows, int[] palette, int tint) {
        if (rows == null) return;
        for (int row = 0; row < rows.length; row++) {
            String line = rows[row];
            if (line == null) continue;
            for (int col = 0; col < line.length(); col++) {
                char c = line.charAt(col);
                if (c == '.' || c == ' ') continue;
                int color;
                if (c == '#') {
                    color = tint;
                } else if (palette != null && c >= 'a' && c <= 'z' && (c - 'a') < palette.length) {
                    color = palette[c - 'a'];
                } else {
                    continue;
                }
                g.fill(x + col, y + row, x + col + 1, y + row + 1, color);
            }
        }
    }

    private void drawIconLock(GuiGraphics g, int x, int y, int color) {
        if (globalLocked) drawPixelIcon(g, x, y, ICON_LOCK_LOCKED, null, color);
        else drawPixelIcon(g, x, y, ICON_LOCK_UNLOCKED, null, color);
    }

    private void drawIconPause(GuiGraphics g, int x, int y, int color) {
        drawPixelIcon(g, x, y, ICON_PAUSE, null, color);
    }

    private void drawIconChat(GuiGraphics g, int x, int y, int color) {
        drawPixelIcon(g, x, y, ICON_CHAT, null, color);
    }

    private void drawIconPlay(GuiGraphics g, int x, int y, int color) {
        drawPixelIcon(g, x, y, ICON_PLAY, null, color);
    }

    private void drawIconEye(GuiGraphics g, int x, int y, int color) {
        drawPixelIcon(g, x, y, ICON_EYE, ICON_EYE_PALETTE, color);
    }

    private void drawIcon(GuiGraphics g, int x, int y, int icon, int color) {
        int cx = x + BTN / 2, cy = y + BTN / 2;
        switch (icon) {
            case 0 -> { // quality bars
                g.fill(cx - 5, cy + 1, cx - 2, cy + 5, color);
                g.fill(cx - 1, cy - 2, cx + 2, cy + 5, color);
                g.fill(cx + 3, cy - 5, cx + 5, cy + 5, color);
            }
            case 1 -> { // danmaku bubble
                g.fill(cx - 5, cy - 4, cx + 5, cy + 2, color);
                g.fill(cx - 3, cy + 2, cx, cy + 5, color);
                g.fill(cx - 3, cy - 1, cx + 3, cy, 0xFF10151F);
            }
            case 2 -> drawPixelIcon(g, x, y, ICON_DANMAKU_SETTINGS, null, color);
            case 3 -> drawPixelIcon(g, x, y, ICON_CC, null, color);
            case 4 -> drawPixelIcon(g, x, y, ICON_MANAGE, null, color);
            case 5 -> drawPixelIcon(g, x, y, ICON_QUEUE, null, color);
            case 6 -> { // video type
                g.renderOutline(cx - 5, cy - 3, 5, 6, color);
                g.fill(cx + 1, cy - 3, cx + 5, cy + 3, color);
            }
            case 7 -> { // surface
                g.renderOutline(cx - 4, cy - 4, 8, 8, color);
                g.fill(cx - 4, cy - 1, cx + 4, cy + 1, color);
            }
            case 8 -> { // fit
                g.renderOutline(cx - 5, cy - 4, 10, 8, color);
                g.fill(cx - 3, cy - 2, cx + 3, cy + 2, color);
            }
            case 9 -> drawPixelIcon(g, x, y, ICON_AUDIO, null, color);
            case 10 -> { // VR settings
                g.drawString(font, "VR", cx - 6, cy - 4, color, false);
            }
            default -> g.fill(cx - 2, cy - 2, cx + 2, cy + 2, color);
        }
    }

    private void setCursorHidden(boolean hidden) {
        if (cursorHidden == hidden) return;
        cursorHidden = hidden;
        try {
            if (minecraft != null && minecraft.getWindow() != null) {
                org.lwjgl.glfw.GLFW.glfwSetInputMode(minecraft.getWindow().getWindow(), org.lwjgl.glfw.GLFW.GLFW_CURSOR,
                        hidden ? org.lwjgl.glfw.GLFW.GLFW_CURSOR_HIDDEN : org.lwjgl.glfw.GLFW.GLFW_CURSOR_NORMAL);
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean isInside(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static int withAlpha(int color, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (color & 0x00FFFFFF);
    }

    private static String shortLabel(Component c) {
        String s = c.getString();
        return s.length() > 4 ? s.substring(0, 4) : s;
    }

    private static String formatTime(long ms) {
        long total = Math.max(0, ms) / 1000L;
        long h = total / 3600, m = (total % 3600) / 60, s = total % 60;
        return h > 0 ? String.format("%d:%02d:%02d", h, m, s) : String.format("%d:%02d", m, s);
    }

    boolean isObservingHold() {
        return observingHold;
    }

    /** Movement is toggled by the VR "allow move" setting; also applies to desktop observe hold. */
    boolean allowsMove() {
        return ClientConfig.get().vrAllowMove;
    }

    /** Forward impulse from keyboard WASD tracked while the Screen is open (+1 W / -1 S). */
    float moveForward() {
        return (moveKeyUp ? 1f : 0f) - (moveKeyDown ? 1f : 0f);
    }

    /** Left impulse from keyboard WASD tracked while the Screen is open (+1 A / -1 D). */
    float moveLeft() {
        return (moveKeyLeft ? 1f : 0f) - (moveKeyRight ? 1f : 0f);
    }

    boolean wantsObserve() {
        if (vrUiStyle()) return false;
        return observingHold || (fade > 0.02f && isHoverObserveButton());
    }

    private boolean isHoverObserveButton() {
        if (minecraft == null || minecraft.mouseHandler == null) return false;
        double mx = minecraft.mouseHandler.xpos() / minecraft.getWindow().getGuiScale();
        double my = minecraft.mouseHandler.ypos() / minecraft.getWindow().getGuiScale();
        return isInside((int) mx, (int) my, observeButtonX(), 10, BTN, BTN);
    }

    // ================================================================ VR mode

    boolean isFloatingScreenHidden() {
        return vrScreenHidden;
    }

    private void setArmUiHidden(boolean hidden) {
        boolean vr = vrUiStyle();
        // In desktop state the arm UI must never be hidden, or the viewer would be left with no
        // visible controls; remember the VR preference and re-apply it when VR is active again.
        boolean effective = hidden && vr;
        armUiHidden = effective;
        if (vr) {
            ClientConfig cfg = ClientConfig.get();
            if (cfg.vrArmUiHidden != hidden) {
                cfg.vrArmUiHidden = hidden;
                cfg.save();
            }
        }
        if (effective) {
            danmakuPanelOpen = false;
            vrSettingsOpen = false;
            if (queueOpen) closeQueueWindow();
            dmSliderDrag = "";
            vrSliderDrag = "";
            draggingSlider = "";
            dragProgressMs = -1;
            popupBounds = null;
            if (!vrUiStyle() || !"vr_hide".equals(openMenu)) openMenu = null;
        }
    }

    private void drawVrHideButton(GuiGraphics g, int x, int y, int mouseX, int mouseY) {
        boolean hover = isInside(mouseX, mouseY, x, y, BTN, BTN);
        boolean selected = "vr_hide".equals(openMenu) || armUiHidden || vrScreenHidden;
        drawButtonBox(g, x, y, BTN, hover || selected, selected ? SELECTED_BG : NODE_BODY);
        drawIconEye(g, x, y, hover ? ACCENT : (selected ? ACCENT : TEXT));
        if (hover && barTooltipsAllowed()) {
            addTooltip(Component.translatable("gui.videoplayer_immersiveviewing.vr.hide_ui"), ChatFormatting.YELLOW);
        }
    }

    private boolean handleArmHiddenClick(double mx, double my, int button) {
        if (button != 0) return true;
        int eyeX = width - BTN - 8;
        int rowY = height - BOTTOM_BAR_H + ROW_Y_OFFSET;
        if (inside(mx, my, eyeX, rowY, BTN, BTN)) {
            openMenu = "vr_hide".equals(openMenu) ? null : "vr_hide";
            if (openMenu != null) {
                popupX = Math.max(4, Math.min(width - 160, eyeX));
                popupY = height - BOTTOM_BAR_H - 90;
            }
            return true;
        }
        if ("vr_hide".equals(openMenu) && popupBounds != null) {
            if (handlePopupClick(mx, my)) return true;
            openMenu = null;
            popupBounds = null;
            popupRows.clear();
        }
        return true;
    }

    /** Vivecraft does not clear its GUI framebuffer between frames; wipe it so stale UI/chat never ghosts. */
    private static void clearCurrentFramebuffer() {
        try {
            boolean scissor = org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_SCISSOR_TEST);
            if (scissor) GlStateManager._disableScissorTest();
            GlStateManager._colorMask(true, true, true, true);
            GlStateManager._clearColor(0f, 0f, 0f, 0f);
            GlStateManager._clear(16384, false);
            if (scissor) GlStateManager._enableScissorTest();
        } catch (Throwable ignored) {
        }
    }

    // ================================================================ CC subtitle layers (desktop / arm UI / floating screen)

    /** True when the current playback has a non-off CC subtitle track selected. */
    private boolean ccSubtitleActive() {
        try {
            ClientVideoScreen playback = target == null ? null : target.getScreen();
            return playback != null && playback.subtitles().hasSelectedTrack();
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Restores the player's remembered CC subtitle preference: when the last choice was a subtitle
     * track, automatically selects the same subtitle identity if available, otherwise a random
     * available subtitle. If a video has no subtitles yet, the preference stays enabled so the
     * next video with subtitles will pick one; only an explicit "off" choice disables it.
     */
    private void applySubtitlePreference() {
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.ccSubtitleEnabled) return;
        try {
            ClientVideoScreen playback = target == null ? null : target.getScreen();
            if (playback == null) return;
            ClientSubtitleController sub = playback.subtitles();
            if (!sub.availableForCurrentVideo() || sub.hasSelectedTrack()) return;
            List<ClientSubtitleController.Option> opts = sub.options();
            if (opts.isEmpty()) return;
            ClientSubtitleController.Option chosen = null;
            if (cfg.ccSubtitleKey != null && !cfg.ccSubtitleKey.isEmpty()) {
                for (ClientSubtitleController.Option o : opts) {
                    if (cfg.ccSubtitleKey.equals(o.key())) { chosen = o; break; }
                }
            }
            if (chosen == null && cfg.ccSubtitleLanguage != null && !cfg.ccSubtitleLanguage.isEmpty()) {
                for (ClientSubtitleController.Option o : opts) {
                    if (o.language() != null && cfg.ccSubtitleLanguage.equalsIgnoreCase(o.language())) { chosen = o; break; }
                }
            }
            if (chosen == null && cfg.ccSubtitleLabel != null && !cfg.ccSubtitleLabel.isEmpty()) {
                for (ClientSubtitleController.Option o : opts) {
                    if (o.label() != null && cfg.ccSubtitleLabel.equalsIgnoreCase(o.label())) { chosen = o; break; }
                }
            }
            if (chosen == null) {
                chosen = opts.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(opts.size()));
            }
            sub.select(chosen.key());
            cfg.ccSubtitleKey = chosen.key() == null ? "" : chosen.key();
            cfg.ccSubtitleLabel = chosen.label() == null ? "" : chosen.label();
            cfg.ccSubtitleLanguage = chosen.language() == null ? "" : chosen.language();
            cfg.save();
        } catch (Throwable ignored) {
        }
    }


    private List<ClientDanmakuController.RenderableDanmaku> subtitleItems(float canvasW, float canvasH) {
        try {
            ClientVideoScreen playback = target == null ? null : target.getScreen();
            if (playback == null || playback.surface == ScreenSurface.SPHERE_360) return List.of();
            return playback.subtitles().renderables(canvasW, canvasH);
        } catch (Throwable t) {
            return List.of();
        }
    }

    private List<ClientDanmakuController.RenderableDanmaku> armSubtitleItems() {
        if (!ClientConfig.get().vrSubtitleArm || width <= 0 || height <= 0) return List.of();
        float canvasH = ClientDanmakuController.VIRTUAL_HEIGHT;
        float canvasW = Math.max(1f, canvasH * (width / (float) height));
        return subtitleItems(canvasW, canvasH);
    }

    /** Top screen coordinate of the drawn subtitle block, or -1 when there is no subtitle. */
    private int armSubtitleTop(boolean armUiHidden) {
        List<ClientDanmakuController.RenderableDanmaku> items = armSubtitleItems();
        if (items.isEmpty()) return -1;
        float canvasH = ClientDanmakuController.VIRTUAL_HEIGHT;
        float canvasW = Math.max(1f, canvasH * (width / (float) height));
        float scaleY = height / canvasH;
        float minY = Float.MAX_VALUE;
        for (ClientDanmakuController.RenderableDanmaku it : items) {
            minY = Math.min(minY, it.y() * scaleY - 2f * it.scale() * scaleY);
        }
        int offset = armUiHidden ? 0 : BOTTOM_BAR_H;
        return (int) Math.floor(minY) - offset;
    }

    private void drawArmSubtitle(GuiGraphics g, boolean armUiHidden) {
        List<ClientDanmakuController.RenderableDanmaku> items = armSubtitleItems();
        if (items.isEmpty()) return;
        int offset = armUiHidden ? 0 : BOTTOM_BAR_H;
        drawSubtitleItems(g, items, 0, 0, width, height, offset);
    }

    /** Draws subtitle items with the same virtual-canvas scaling used by VideoPlayer's subtitle preview. */
    private void drawSubtitleItems(GuiGraphics g, List<ClientDanmakuController.RenderableDanmaku> items,
                                   int x, int y, int w, int h, int offsetY) {
        if (items.isEmpty() || w <= 0 || h <= 0) return;
        float canvasH = ClientDanmakuController.VIRTUAL_HEIGHT;
        float canvasW = Math.max(1f, canvasH * (w / (float) h));
        float scaleX = w / canvasW;
        float scaleY = h / canvasH;
        for (ClientDanmakuController.RenderableDanmaku item : items) {
            float drawX = x + item.x() * scaleX;
            float drawY = y + item.y() * scaleY - offsetY;
            float padX = 4f * item.scale() * scaleX;
            float padY = 2f * item.scale() * scaleY;
            int x1 = Math.max(x, Math.round(drawX - padX));
            int y1 = Math.max(y - offsetY, Math.round(drawY - padY));
            int x2 = Math.min(x + w, Math.round(drawX + item.width() * scaleX + padX));
            int y2 = Math.min(y + h - offsetY, Math.round(drawY + item.height() * scaleY + padY));
            if (x2 > x1 && y2 > y1) g.fill(x1, y1, x2, y2, 0x99000000);
            g.pose().pushPose();
            g.pose().translate(drawX, drawY, 0f);
            g.pose().scale(item.scale() * scaleX, item.scale() * scaleY, 1f);
            g.drawString(font, item.text(), 0, 0, 0xFFFFFFFF, true);
            g.pose().popPose();
        }
    }

    private static void ensureVrSubtitleTarget(int w, int h) {
        if (vrSubtitleTarget == null) {
            vrSubtitleTarget = new TextureTarget(w, h, false, false);
        } else if (vrSubtitleTarget.width != w || vrSubtitleTarget.height != h) {
            vrSubtitleTarget.resize(w, h, false);
        }
    }

    private boolean renderVrSubtitleTarget(int rectW, int rectH) {
        int[] vp = new int[4];
        try {
            org.lwjgl.opengl.GL11.glGetIntegerv(org.lwjgl.opengl.GL11.GL_VIEWPORT, vp);
        } catch (Throwable t) {
            return false;
        }
        int vw = vp[2], vh = vp[3];
        if (vw <= 0 || vh <= 0) return false;
        int prevFbo = GlStateManager.getBoundFramebuffer();
        boolean scissor = false;
        boolean ok = false;
        try {
            scissor = org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_SCISSOR_TEST);
            ensureVrSubtitleTarget(vw, vh);
            GlStateManager._glBindFramebuffer(36160, vrSubtitleTarget.frameBufferId);
            RenderSystem.viewport(0, 0, vw, vh);
            if (scissor) GlStateManager._disableScissorTest();
            GlStateManager._colorMask(true, true, true, true);
            GlStateManager._clearColor(0f, 0f, 0f, 0f);
            GlStateManager._clear(16384, false);
            RenderSystem.disableDepthTest();
            ByteBufferBuilder buf = new ByteBufferBuilder(1536);
            try {
                MultiBufferSource.BufferSource src = MultiBufferSource.immediate(buf);
                GuiGraphics cg = new GuiGraphics(minecraft, src);
                drawSubtitleItems(cg, subtitleItems(ClientDanmakuController.VIRTUAL_HEIGHT * (rectW / (float) rectH),
                        ClientDanmakuController.VIRTUAL_HEIGHT), 0, 0, rectW, rectH, 0);
                cg.flush();
                ok = true;
            } finally {
                buf.close();
            }
        } catch (Throwable ignored) {
        } finally {
            try {
                if (scissor) GlStateManager._enableScissorTest();
                GlStateManager._glBindFramebuffer(36160, prevFbo);
                RenderSystem.viewport(vp[0], vp[1], vp[2], vp[3]);
                RenderSystem.enableDepthTest();
                RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            } catch (Throwable ignored) {
            }
        }
        return ok;
    }

    /** Prepares the floating-screen subtitle texture for the current frame (VR only). */
    private void prepareVrSubtitleTarget() {
        vrSubtitleValid = false;
        ClientConfig cfg = ClientConfig.get();
        if (cfg.vrSubtitleScreen == 0 || target == null) return;
        ClientVideoScreen playback = target.getScreen();
        if (playback == null) return;
        float aspect;
        int tw = Math.max(1, target.displayTextureWidth());
        int th = Math.max(1, target.displayTextureHeight());
        float videoAspect = tw * (effectiveStereo() ? 0.5f : 1f) / (float) th;
        aspect = fitStretch() ? (16f / 9f) : videoAspect;
        if (!(aspect > 0f) || Float.isInfinite(aspect) || Float.isNaN(aspect)) aspect = 16f / 9f;
        int rectW = Math.max(1, width);
        int rectH = Math.max(1, Math.round(rectW / aspect));
        if (rectH > height) {
            rectH = Math.max(1, height);
            rectW = Math.max(1, Math.round(rectH * aspect));
        }
        float canvasH = ClientDanmakuController.VIRTUAL_HEIGHT;
        float canvasW = Math.max(1f, canvasH * (rectW / (float) rectH));
        List<ClientDanmakuController.RenderableDanmaku> items = subtitleItems(canvasW, canvasH);
        if (items.isEmpty()) return;
        float scaleY = rectH / canvasH;
        float minY = Float.MAX_VALUE, maxY = 0f;
        for (ClientDanmakuController.RenderableDanmaku it : items) {
            float pad = 2f * it.scale() * scaleY;
            minY = Math.min(minY, it.y() * scaleY - pad);
            maxY = Math.max(maxY, (it.y() + it.height()) * scaleY + pad);
        }
        vrSubtitleTopNorm = Mth.clamp(minY / rectH, 0f, 1f);
        vrSubtitleBottomNorm = Mth.clamp(maxY / rectH, 0f, 1f);
        if (!renderVrSubtitleTarget(rectW, rectH)) return;
        vrSubtitleUMax = rectW / (float) Math.max(1, width);
        vrSubtitleVBottom = 1f - rectH / (float) Math.max(1, height);
        vrSubtitleValid = true;
    }

    int vrSubtitleTextureId() {
        return vrSubtitleValid && vrSubtitleTarget != null ? vrSubtitleTarget.getColorTextureId() : -1;
    }

    float vrSubtitleUMax() {
        return vrSubtitleUMax;
    }

    float vrSubtitleVBottom() {
        return vrSubtitleVBottom;
    }

    float vrSubtitleTopNorm() {
        return vrSubtitleTopNorm;
    }

    float vrSubtitleBottomNorm() {
        return vrSubtitleBottomNorm;
    }

    private void renderVrMode(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (VrBridge.isVrActive()) {
            clearCurrentFramebuffer();
            prepareVrSubtitleTarget();
        } else {
            vrSubtitleValid = false;
        }
        if (observingHold) endObserveLook();
        tooltipLines.clear();
        VrBridge.updateHandPanel();
        VrBridge.updateGripDrag();
        VrBridge.updateScreenResize();
        VrBridge.updateStickTurn();
        fade = 1f;
        toolbarVisible = true;

        boolean chatEnabled = ClientConfig.get().chatDisplayMode != 0;
        long now = System.nanoTime();
        if (armUiHidden) {
            if (openMenu != null && !"vr_hide".equals(openMenu)) openMenu = null;
            int subTop = armSubtitleTop(true);
            int chatBottom = subTop >= 0 ? Math.max(CHAT_LINE_HEIGHT, subTop - 3) : height;
            if (chatEnabled) {
                // Flush-bottom VR chat ignores the "latest N" length limit and shows all messages.
                drawChatOverlay(g, chatBottom, 0, now, true);
            }
            drawArmSubtitle(g, true);
            drawVrHideButton(g, width - BTN - 8, height - BOTTOM_BAR_H + ROW_Y_OFFSET, mouseX, mouseY);
            if ("vr_hide".equals(openMenu)) drawPopup(g, mouseX, mouseY);
            drawPauseStatus(g);
            drawTooltip(g, mouseX, mouseY);
        } else {
            // dark panel background for the hand-attached UI
            g.fill(0, 0, width, height, PANEL_BG);
            g.renderOutline(0, 0, width, height, PANEL_BORDER);
            int subTop = armSubtitleTop(false);
            int baseChatBottom = height - BOTTOM_BAR_H;
            int chatBottom = subTop >= 0 ? Math.min(baseChatBottom, subTop - 3) : baseChatBottom;
            chatBottom = Math.max(TOP_BAR_H + 4 + CHAT_LINE_HEIGHT, chatBottom);
            if (chatEnabled) {
                // VR: always lifted above the bottom UI area; title text is replaced by chat.
                drawChatOverlay(g, chatBottom, TOP_BAR_H + 4, now);
            }
            if (!chatEnabled && !ccSubtitleActive()) {
                int cy = height / 2 - 24;
                g.drawCenteredString(font, Component.translatable("gui.videoplayer_immersiveviewing.vr.hand_title"), width / 2, cy, ACCENT);
                if (target.name != null && !target.name.isBlank()) {
                    g.drawCenteredString(font, Component.literal(target.name), width / 2, cy + 14, TEXT_DIM);
                }
            }
            drawArmSubtitle(g, false);

            drawTopBar(g, mouseX, mouseY);
            drawBottomBar(g, mouseX, mouseY);
            if (openMenu != null) {
                final int mx = mouseX, my = mouseY;
                compositeOffscreen(g, cg -> drawPopup(cg, mx, my));
            }
            drawPauseStatus(g);
            final int uiMouseX = mouseX, uiMouseY = mouseY;
            final float uiPartial = partialTick;
            if (danmakuPanelOpen) compositeOffscreen(g, cg -> drawDanmakuPanel(cg, uiMouseX, uiMouseY));
            if (vrSettingsOpen) compositeOffscreen(g, cg -> drawVrSettingsPanel(cg, uiMouseX, uiMouseY));
            if (chatPanelOpen) compositeOffscreen(g, cg -> {
                drawChatPanel(cg, uiMouseX, uiMouseY);
                renderChatWidgets(cg, uiMouseX, uiMouseY, uiPartial);
            });
            if (chatQuickOpen) compositeOffscreen(g, cg -> {
                drawChatQuickModal(cg, uiMouseX, uiMouseY);
                renderChatWidgets(cg, uiMouseX, uiMouseY, uiPartial);
            });
            if (qualityPanelOpen) compositeOffscreen(g, cg -> drawQualityPanel(cg, uiMouseX, uiMouseY));
            if (queueOpen) compositeOffscreen(g, cg -> {
                drawQueueWindow(cg, uiMouseX, uiMouseY);
                renderQueueWidgets(cg, uiMouseX, uiMouseY, uiPartial);
            });
            drawTooltip(g, mouseX, mouseY);
        }

        // Flush all hand-UI geometry to Vivecraft's GUI framebuffer.
        try {
            g.flush();
            minecraft.renderBuffers().bufferSource().endBatch();
        } catch (Throwable ignored) {
        }
    }

    // ================================================================ chat display (消息管理)

    /**
     * Vanilla ChatComponent.getMessageOpacityMultiplier: fully opaque until age 180/200 of the
     * lifetime, then a quadratic fade over the last 20 ticks (1 second).
     */
    private static double chatEntryOpacity(ChatEntry e, long now) {
        long age = Math.max(0L, now - e.addedNanos);
        double t = 1.0 - age / (double) CHAT_LIFETIME_NANOS;
        t *= 10.0;
        t = Math.max(0.0, Math.min(1.0, t));
        return t * t;
    }

    private List<ChatRenderLine> buildChatLines(long now, int textWidth, int maxHeight, boolean keepAll) {
        ClientConfig cfg = ClientConfig.get();
        int mode = cfg.chatDisplayMode;
        if (mode <= 0) return List.of();
        int maxLines = Math.max(1, maxHeight / CHAT_LINE_HEIGHT);
        List<ChatEntry> eligible = new ArrayList<>();
        for (ChatEntry e : chatEntries) {
            if (now - e.addedNanos >= CHAT_LIFETIME_NANOS) continue;
            if (mode == 1 && e.system) continue;
            if (mode == 2 && !e.system) continue;
            eligible.add(e);
        }
        if (eligible.isEmpty()) return List.of();
        int keep = keepAll ? eligible.size()
                : (cfg.chatLatestOnly ? Mth.clamp(cfg.chatLatestCount, 1, 7) : eligible.size());
        if (eligible.size() > keep) {
            eligible = new ArrayList<>(eligible.subList(eligible.size() - keep, eligible.size()));
        }
        List<ChatRenderLine> out = new ArrayList<>();
        for (ChatEntry e : eligible) {
            double opacity = chatEntryOpacity(e, now);
            for (FormattedCharSequence seq : font.split(e.text, textWidth)) {
                out.add(new ChatRenderLine(seq, opacity));
            }
        }
        if (out.size() > maxLines) {
            out = new ArrayList<>(out.subList(out.size() - maxLines, out.size()));
        }
        return out;
    }

    private static void ensureChatTarget(int w, int h) {
        if (chatTarget == null) {
            chatTarget = new TextureTarget(w, h, false, false);
        } else if (chatTarget.width != w || chatTarget.height != h) {
            chatTarget.resize(w, h, false);
        }
    }

    /**
     * Chat bar renderer: draws the chat box into an offscreen target using an isolated immediate
     * buffer, then composites that texture with a direct GL quad between the video and the UI.
     * This bypasses the shared GuiGraphics batching completely, so UI shapes/text always stay
     * above the chat layer regardless of batching mods or translucent panel backgrounds.
     */
    private void drawChatOverlay(GuiGraphics g, int bottomY, int maxTopY, long now) {
        drawChatOverlay(g, bottomY, maxTopY, now, false);
    }

    private void drawChatOverlay(GuiGraphics g, int bottomY, int maxTopY, long now, boolean keepAll) {
        if (ClientConfig.get().chatDisplayMode <= 0) return;
        int chatWidth = Math.min(CHAT_MAX_WIDTH, width);
        if (chatWidth < 32) return;
        int textWidth = Math.max(16, chatWidth - 8);
        int maxHeight = Math.max(CHAT_LINE_HEIGHT, bottomY - maxTopY);
        List<ChatRenderLine> lines = buildChatLines(now, textWidth, maxHeight, keepAll);
        if (lines.isEmpty()) return;

        float bgOpacity = 0.5f;
        try {
            bgOpacity = minecraft.options.getBackgroundOpacity(0.5f);
        } catch (Throwable ignored) {
        }
        final float bg = bgOpacity;
        compositeOffscreen(g, cg -> {
            int y = bottomY;
            for (int i = lines.size() - 1; i >= 0; i--) {
                ChatRenderLine line = lines.get(i);
                int top = y - CHAT_LINE_HEIGHT;
                if (top < maxTopY) break;
                int textAlpha = (int) Math.round(255.0 * line.opacity());
                // Vanilla skips lines at alpha <= 3: Font.tweakTransparency() forces any color
                // whose alpha is < 4 to fully opaque, which would flash the text at 100% right
                // before it expires (with no background box).
                if (textAlpha > 3) {
                    int bgAlpha = (int) Math.round(255.0 * line.opacity() * bg);
                    if (bgAlpha > 0) {
                        cg.fill(0, top, chatWidth, y, bgAlpha << 24);
                    }
                    cg.drawString(font, line.text(), 4, top, 0xFFFFFF | (textAlpha << 24), true);
                }
                y = top;
            }
        });
    }

    /**
     * Renders arbitrary UI content into an offscreen target using an isolated immediate buffer,
     * then composites it as an immediate premultiplied GL quad at the current point in the frame.
     * Anything drawn afterwards through the main GuiGraphics ends up above this layer, immune to
     * GUI batching order (fills vs. text buffers).
     */
    private void compositeOffscreen(GuiGraphics g, java.util.function.Consumer<GuiGraphics> painter) {
        int[] vp = new int[4];
        try {
            org.lwjgl.opengl.GL11.glGetIntegerv(org.lwjgl.opengl.GL11.GL_VIEWPORT, vp);
        } catch (Throwable ignored) {
            return;
        }
        int vw = vp[2], vh = vp[3];
        if (vw <= 0 || vh <= 0) return;
        int prevFbo = GlStateManager.getBoundFramebuffer();
        boolean scissor = false;
        boolean ok = false;
        try {
            scissor = org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_SCISSOR_TEST);
            ensureChatTarget(vw, vh);
            GlStateManager._glBindFramebuffer(36160, chatTarget.frameBufferId);
            RenderSystem.viewport(0, 0, vw, vh);
            if (scissor) GlStateManager._disableScissorTest();
            GlStateManager._colorMask(true, true, true, true);
            GlStateManager._clearColor(0f, 0f, 0f, 0f);
            GlStateManager._clear(16384, false);
            RenderSystem.disableDepthTest();

            ByteBufferBuilder buf = new ByteBufferBuilder(1536);
            try {
                MultiBufferSource.BufferSource src = MultiBufferSource.immediate(buf);
                GuiGraphics cg = new GuiGraphics(minecraft, src);
                painter.accept(cg);
                cg.flush();
                ok = true;
            } finally {
                buf.close();
            }
        } catch (Throwable ignored) {
        } finally {
            try {
                if (scissor) GlStateManager._enableScissorTest();
                GlStateManager._glBindFramebuffer(36160, prevFbo);
                RenderSystem.viewport(vp[0], vp[1], vp[2], vp[3]);
                RenderSystem.enableDepthTest();
                RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            } catch (Throwable ignored) {
            }
        }
        if (ok && chatTarget != null) {
            drawChatQuad(g, chatTarget.getColorTextureId());
        }
    }

    /** Immediate premultiplied-alpha GL quad composite; must be called after g.flush(). */
    private void drawChatQuad(GuiGraphics g, int texId) {
        if (texId < 0) return;
        try {
            g.flush();
            RenderSystem.disableDepthTest();
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(1, 771, 1, 771); // ONE, ONE_MINUS_SRC_ALPHA (premultiplied)
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, texId);
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            Matrix4f mat = g.pose().last().pose();
            BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            bb.addVertex(mat, 0f, 0f, 0f).setUv(0f, 1f).setColor(0xFFFFFFFF);
            bb.addVertex(mat, 0f, (float) height, 0f).setUv(0f, 0f).setColor(0xFFFFFFFF);
            bb.addVertex(mat, (float) width, (float) height, 0f).setUv(1f, 0f).setColor(0xFFFFFFFF);
            bb.addVertex(mat, (float) width, 0f, 0f).setUv(1f, 1f).setColor(0xFFFFFFFF);
            BufferUploader.drawWithShader(bb.buildOrThrow());
        } catch (Throwable ignored) {
        } finally {
            try {
                RenderSystem.disableBlend();
                RenderSystem.defaultBlendFunc();
                RenderSystem.enableDepthTest();
                RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            } catch (Throwable ignored) {
            }
        }
    }

    // ================================================================ chat input / quick input / takeover

    private void takeoverVanillaChat() {
        if (vanillaChatTakenOver) return;
        vanillaChatTakenOver = true;
        try {
            if (minecraft == null || minecraft.gui == null || minecraft.player == null) return;
            Object chat = minecraft.gui.getChat();
            java.lang.reflect.Field f = chat.getClass().getDeclaredField("allMessages");
            f.setAccessible(true);
            Object raw = f.get(chat);
            if (!(raw instanceof List<?> all) || all.isEmpty()) return;
            int ticks = minecraft.gui.getGuiTicks();
            ClientConfig cfg = ClientConfig.get();
            int limit = cfg.chatLatestOnly ? Mth.clamp(cfg.chatLatestCount, 1, 7) : 10;
            int mode = cfg.chatDisplayMode;
            long now = System.nanoTime();
            List<ChatEntry> candidates = new ArrayList<>();
            // Vanilla allMessages is newest-first; walk backwards so our list is oldest -> newest.
            for (int idx = all.size() - 1; idx >= 0; idx--) {
                Object o = all.get(idx);
                if (!(o instanceof GuiMessage gm)) continue;
                int age = ticks - gm.addedTime();
                if (age < 0 || age >= 200) continue;
                boolean system = isImportedSystemMessage(gm);
                if (mode == 1 && system) continue;
                if (mode == 2 && !system) continue;
                candidates.add(new ChatEntry(gm.content().copy(), system, now - age * 50_000_000L));
            }
            int start = Math.max(0, candidates.size() - limit);
            for (int i = start; i < candidates.size(); i++) chatEntries.add(candidates.get(i));
            while (chatEntries.size() > CHAT_MAX_ENTRIES) chatEntries.remove(0);
        } catch (Throwable ignored) {
        }
    }

    private static boolean isImportedSystemMessage(GuiMessage gm) {
        if (gm.signature() != null) return false;
        Component content = gm.content();
        if (hasChatStyle(content)) return false;
        if (hasChatTranslation(content)) return false;
        return true;
    }

    private static boolean hasChatTranslation(Component c) {
        if (c == null) return false;
        if (c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc) {
            String key = tc.getKey();
            if (key != null && (key.startsWith("chat.type.") || key.startsWith("commands.message.display."))) {
                return true;
            }
        }
        for (Component sibling : c.getSiblings()) {
            if (hasChatTranslation(sibling)) return true;
        }
        return false;
    }

    private static boolean hasChatStyle(Component c) {
        if (c == null) return false;
        Style st = c.getStyle();
        if (st.getClickEvent() != null || st.getHoverEvent() != null) return true;
        for (Component sibling : c.getSiblings()) {
            if (hasChatStyle(sibling)) return true;
        }
        return false;
    }

    private void ensureChatInputs() {
        if (chatInput == null) {
            chatInput = new EditBox(font, 0, 0, 100, 18, Component.empty());
            chatInput.setMaxLength(256);
            chatInput.setBordered(false);
        }
        if (quickChatInput == null) {
            quickChatInput = new EditBox(font, 0, 0, 100, 18, Component.empty());
            quickChatInput.setMaxLength(256);
            quickChatInput.setBordered(false);
        }
    }

    /** Attaches/detaches the EditBox widgets so only the currently open modal owns one. */
    private void syncChatWidgets() {
        if (chatPanelOpen && !chatInputAdded) {
            ensureChatInputs();
            addRenderableWidget(chatInput);
            chatInputAdded = true;
            chatInput.setFocused(false);
        } else if (!chatPanelOpen && chatInputAdded) {
            removeWidget(chatInput);
            chatInput.setFocused(false);
            chatInputAdded = false;
        }
        if (chatQuickOpen && !quickChatInputAdded) {
            ensureChatInputs();
            addRenderableWidget(quickChatInput);
            quickChatInputAdded = true;
            quickChatInput.setFocused(true);
        } else if (!chatQuickOpen && quickChatInputAdded) {
            removeWidget(quickChatInput);
            quickChatInput.setFocused(false);
            quickChatInputAdded = false;
        }
        if (chatPanelOpen && chatInput != null && chatInput.isFocused() && anyModalAboveChat()) {
            chatInput.setFocused(false);
        }
    }

    private boolean anyModalAboveChat() {
        return danmakuPanelOpen || vrSettingsOpen || queueOpen || qualityPanelOpen || chatQuickOpen;
    }

    private boolean sendChatInput(EditBox box, boolean closeAfter) {
        if (box == null) return false;
        String raw = box.getValue() == null ? "" : box.getValue();
        if (raw.isBlank()) return false;
        try {
            if (minecraft != null && minecraft.player != null) {
                if (raw.startsWith("/")) minecraft.player.connection.sendCommand(raw.substring(1));
                else minecraft.player.connection.sendChat(raw);
            }
            box.setValue("");
            if (closeAfter) chatQuickOpen = false;
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void openChatQuickInput() {
        stopObserveKey();
        openMenu = null;
        popupBounds = null;
        popupRows.clear();
        danmakuPanelOpen = false;
        vrSettingsOpen = false;
        chatPanelOpen = false;
        qualityPanelOpen = false;
        if (queueOpen) closeQueueWindow();
        ensureChatInputs();
        quickChatInput.setValue("");
        chatQuickOpen = true;
        computeChatQuick();
    }

    private void computeChatQuick() {
        quickW = Math.min(300, Math.max(200, width - 80));
        quickH = 36;
        quickX = (width - quickW) / 2;
        quickY = (height - quickH) / 2;
    }

    private int chatInputRowY() {
        return chatY + 188;
    }

    private void drawChatInputBox(GuiGraphics g, EditBox box, int boxX, int boxY, int boxW, boolean focused) {
        g.fill(boxX, boxY, boxX + boxW, boxY + 18, 0xFF0C1018);
        g.renderOutline(boxX, boxY, boxW, 18, focused ? ACCENT : PANEL_BORDER);
        if (box != null) {
            box.setX(boxX + 4);
            box.setY(boxY + 5);
            box.setWidth(Math.max(8, boxW - 8));
            if (box.getValue().isEmpty()) {
                g.drawString(font, Component.translatable("gui.videoplayer_immersiveviewing.chat.input_hint"),
                        boxX + 5, boxY + 5, 0xFF808080, false);
            }
        }
    }

    private void drawChatPlaneButton(GuiGraphics g, int x, int y, int mouseX, int mouseY) {
        boolean hover = isInside(mouseX, mouseY, x, y, BTN, BTN);
        drawButtonBox(g, x, y, BTN, hover, NODE_BODY);
        drawPixelIcon(g, x, y, ICON_SEND, null, hover ? ACCENT : TEXT);
    }

    private void renderChatWidgets(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
    }

    private boolean handleChatQuickClick(double mx, double my, int button) {
        computeChatQuick();
        if (!inside(mx, my, quickX, quickY, quickW, quickH)) {
            chatQuickOpen = false;
            return true;
        }
        int inputX = quickX + 8;
        int inputY = quickY + 9;
        int planeX = quickX + quickW - 8 - BTN;
        int inputW = planeX - 4 - inputX;
        if (inside(mx, my, planeX, inputY, BTN, BTN)) {
            sendChatInput(quickChatInput, true);
            return true;
        }
        if (quickChatInput != null) {
            quickChatInput.setFocused(true);
            if (inside(mx, my, inputX, inputY, inputW, 18)) {
                quickChatInput.mouseClicked(mx, my, button);
            }
        }
        return true;
    }

    private void drawChatQuickModal(GuiGraphics g, int mouseX, int mouseY) {
        computeChatQuick();
        g.fill(quickX, quickY, quickX + quickW, quickY + quickH, 0xF2101520);
        g.renderOutline(quickX, quickY, quickW, quickH, PANEL_BORDER);
        int inputX = quickX + 8;
        int inputY = quickY + 9;
        int planeX = quickX + quickW - 8 - BTN;
        int inputW = planeX - 4 - inputX;
        drawChatInputBox(g, quickChatInput, inputX, inputY, inputW,
                quickChatInput != null && quickChatInput.isFocused());
        drawChatPlaneButton(g, planeX, inputY, mouseX, mouseY);
    }

    private int minChatDragX() {
        return lockButtonX() + BTN + 6;
    }

    private float maxChatDrag() {
        return Math.max(0f, chatButtonX() - minChatDragX());
    }

    private int chatButtonVisualX() {
        return chatButtonX() - Math.round(chatDragActive ? chatDragOffset : 0f);
    }

    // ================================================================ chat settings modal

    private void computeChatPanel() {
        chatW = Math.min(360, Math.max(300, width - 60));
        chatH = 218;
        chatX = (width - chatW) / 2;
        chatY = (height - chatH) / 2;
    }

    private int chatTypeRowY() {
        return chatY + 24;
    }

    private int chatNormalRowY() {
        return chatY + 122;
    }

    private int chatLatestRowY() {
        return chatY + 142;
    }

    private int chatCountRowY() {
        return chatY + 162;
    }

    private static final int CHAT_ARROW_W = 12;
    private static final int CHAT_NUM_W = 18;

    private void drawChatPanel(GuiGraphics g, int mouseX, int mouseY) {
        computeChatPanel();
        g.fill(chatX, chatY, chatX + chatW, chatY + chatH, 0xF2101520);
        g.renderOutline(chatX, chatY, chatW, chatH, PANEL_BORDER);

        int pad = 14, innerX = chatX + pad, innerW = chatW - pad * 2;
        ClientConfig cfg = ClientConfig.get();
        g.drawString(font, Component.translatable("gui.videoplayer_immersiveviewing.chat.type"), innerX, chatY + 10, TEXT_DIM, true);
        String[] typeKeys = {
                "gui.videoplayer_immersiveviewing.chat.type.none",
                "gui.videoplayer_immersiveviewing.chat.type.chat",
                "gui.videoplayer_immersiveviewing.chat.type.system",
                "gui.videoplayer_immersiveviewing.chat.type.all"
        };
        for (int i = 0; i < typeKeys.length; i++) {
            drawChatOptionRow(g, innerX, chatTypeRowY() + i * 20, innerW, mouseX, mouseY,
                    cfg.chatDisplayMode == i, chatKeyMode && chatKeySel == i, Component.translatable(typeKeys[i]));
        }
        g.drawString(font, Component.translatable("gui.videoplayer_immersiveviewing.chat.length"), innerX, chatY + 108, TEXT_DIM, true);
        drawChatOptionRow(g, innerX, chatNormalRowY(), innerW, mouseX, mouseY,
                !cfg.chatLatestOnly, chatKeyMode && chatKeySel == 4,
                Component.translatable("gui.videoplayer_immersiveviewing.chat.length.normal"));
        drawChatOptionRow(g, innerX, chatLatestRowY(), innerW, mouseX, mouseY,
                cfg.chatLatestOnly, chatKeyMode && chatKeySel == 5,
                Component.translatable("gui.videoplayer_immersiveviewing.chat.length.latest"));

        // Latest-count row: label + [arrow] [number] [arrow]
        int countRowY = chatCountRowY();
        boolean enabled = cfg.chatLatestOnly;
        boolean countKeySel = chatKeyMode && chatKeySel == 6 && enabled;
        if (countKeySel) {
            g.fill(innerX, countRowY, innerX + innerW, countRowY + BTN, SELECTED_BG);
            g.renderOutline(innerX, countRowY, innerW, BTN, ACCENT);
        }
        Component limitLabel = Component.translatable("gui.videoplayer_immersiveviewing.chat.latest_limit");
        g.drawString(font, limitLabel, innerX, countRowY + 5, enabled ? TEXT : LOCKED, true);
        int leftX = innerX + font.width(limitLabel) + 6;
        int numX = leftX + CHAT_ARROW_W + 2;
        int rightX = numX + CHAT_NUM_W + 2;
        boolean leftDisabled = !enabled || cfg.chatLatestCount <= 1;
        boolean rightDisabled = !enabled || cfg.chatLatestCount >= 7;
        boolean leftHover = !leftDisabled && isInside(mouseX, mouseY, leftX, countRowY, CHAT_ARROW_W, BTN);
        boolean rightHover = !rightDisabled && isInside(mouseX, mouseY, rightX, countRowY, CHAT_ARROW_W, BTN);
        drawChatArrowButton(g, leftX, countRowY, CHAT_ARROW_W, BTN, true, leftHover, leftDisabled);
        g.drawCenteredString(font, String.valueOf(cfg.chatLatestCount), numX + CHAT_NUM_W / 2, countRowY + 5,
                enabled ? (countKeySel ? ACCENT : TEXT) : LOCKED);
        drawChatArrowButton(g, rightX, countRowY, CHAT_ARROW_W, BTN, false, rightHover, rightDisabled);

        // Bottom chat input row + paper-plane send button.
        int inputY = chatInputRowY();
        int planeX = innerX + innerW - BTN;
        int inputW = innerW - BTN - 4;
        drawChatInputBox(g, chatInput, innerX, inputY, inputW, chatInput != null && chatInput.isFocused());
        drawChatPlaneButton(g, planeX, inputY, mouseX, mouseY);

        int cx = chatX + chatW - 22, cy = chatY + 8;
        boolean xHover = isInside(mouseX, mouseY, cx, cy, 14, 14);
        g.drawString(font, "X", cx + 2, cy + 3, xHover ? ACCENT : TEXT_DIM, true);
    }

    private void drawChatArrowButton(GuiGraphics g, int x, int y, int w, int h, boolean left, boolean hover, boolean disabled) {
        g.fill(x, y, x + w, y + h, hover ? SELECTED_BG : NODE_BODY);
        g.renderOutline(x, y, w, h, hover ? ACCENT : PANEL_BORDER);
        int color = disabled ? LOCKED : (hover ? ACCENT : TEXT);
        int cx = x + w / 2, cy = y + h / 2;
        for (int dy = -3; dy <= 3; dy++) {
            if (left) {
                g.fill(cx - 2 + Math.abs(dy), cy + dy, cx + 2, cy + dy + 1, color);
            } else {
                g.fill(cx - 2, cy + dy, cx + 2 - Math.abs(dy), cy + dy + 1, color);
            }
        }
    }

    private void drawChatOptionRow(GuiGraphics g, int x, int y, int w, int mouseX, int mouseY,
                                   boolean selected, boolean keySelected, Component label) {
        boolean hover = inside(mouseX, mouseY, x, y, w, BTN);
        if (hover || keySelected) g.fill(x, y, x + w, y + BTN, SELECTED_BG);
        if (keySelected) g.renderOutline(x, y, w, BTN, ACCENT);
        drawRadio(g, x + 6, y + (BTN - 10) / 2, selected, false);
        g.drawString(font, label, x + 22, y + 5, selected ? ACCENT : TEXT, true);
    }

    private boolean handleChatPanelKey(int keyCode) {
        if (!chatKeyMode) return false;
        ClientConfig cfg = ClientConfig.get();
        if (keyCode == 264 || keyCode == 265) { // DOWN / UP
            if (isKeyRepeat(keyCode)) return true;
            List<Integer> selectable = new ArrayList<>();
            for (int i = 0; i < 6; i++) selectable.add(i);
            if (cfg.chatLatestOnly) selectable.add(6);
            int pos = selectable.indexOf(chatKeySel);
            int next = pos < 0 ? (keyCode == 264 ? 0 : selectable.size() - 1)
                    : Math.floorMod(pos + (keyCode == 264 ? 1 : -1), selectable.size());
            chatKeySel = selectable.get(next);
            return true;
        }
        if (keyCode == 263 || keyCode == 262) { // LEFT / RIGHT
            if (isKeyRepeat(keyCode)) return true;
            if (chatKeySel == 6 && cfg.chatLatestOnly) {
                int next = Mth.clamp(cfg.chatLatestCount + (keyCode == 263 ? -1 : 1), 1, 7);
                if (next != cfg.chatLatestCount) {
                    cfg.chatLatestCount = next;
                    cfg.save();
                }
            }
            return true;
        }
        if (keyCode == 257 || keyCode == 335) { // ENTER / KP_ENTER
            if (isKeyRepeat(keyCode)) return true;
            if (chatKeySel < 0) chatKeySel = Mth.clamp(cfg.chatDisplayMode, 0, 3);
            if (chatKeySel < 4) cfg.chatDisplayMode = chatKeySel;
            else if (chatKeySel == 4) cfg.chatLatestOnly = false;
            else if (chatKeySel == 5) cfg.chatLatestOnly = true;
            cfg.save();
            return true;
        }
        return false;
    }

    private boolean handleChatPanelClick(double mx, double my, int button) {
        computeChatPanel();
        int cx = chatX + chatW - 22, cy = chatY + 8;
        if (inside(mx, my, cx, cy, 14, 14)) {
            chatPanelOpen = false;
            return true;
        }
        if (!inside(mx, my, chatX, chatY, chatW, chatH)) {
            chatPanelOpen = false;
            return true;
        }
        int pad = 14, innerX = chatX + pad, innerW = chatW - pad * 2;
        int inputY = chatInputRowY();
        int planeX = innerX + innerW - BTN;
        int inputW = innerW - BTN - 4;
        if (inside(mx, my, planeX, inputY, BTN, BTN)) {
            sendChatInput(chatInput, false);
            return true;
        }
        if (inside(mx, my, innerX, inputY, inputW, 18)) {
            if (chatInput != null) {
                chatInput.setFocused(true);
                chatInput.mouseClicked(mx, my, button);
            }
            return true;
        }
        if (chatInput != null) chatInput.setFocused(false);
        ClientConfig cfg = ClientConfig.get();
        for (int i = 0; i < 4; i++) {
            if (inside(mx, my, innerX, chatTypeRowY() + i * 20, innerW, BTN)) {
                cfg.chatDisplayMode = i;
                if (chatKeyMode) chatKeySel = i;
                cfg.save();
                return true;
            }
        }
        if (inside(mx, my, innerX, chatNormalRowY(), innerW, BTN)) {
            cfg.chatLatestOnly = false;
            if (chatKeyMode) chatKeySel = 4;
            cfg.save();
            return true;
        }
        if (inside(mx, my, innerX, chatLatestRowY(), innerW, BTN)) {
            cfg.chatLatestOnly = true;
            if (chatKeyMode) chatKeySel = 5;
            cfg.save();
            return true;
        }
        int countRowY = chatCountRowY();
        Component limitLabel = Component.translatable("gui.videoplayer_immersiveviewing.chat.latest_limit");
        int leftX = innerX + font.width(limitLabel) + 6;
        int numX = leftX + CHAT_ARROW_W + 2;
        int rightX = numX + CHAT_NUM_W + 2;
        if (inside(mx, my, innerX, countRowY, innerW, BTN)) {
            if (cfg.chatLatestOnly) {
                if (inside(mx, my, leftX, countRowY, CHAT_ARROW_W, BTN)) {
                    if (cfg.chatLatestCount > 1) {
                        cfg.chatLatestCount--;
                        cfg.save();
                    }
                    if (chatKeyMode) chatKeySel = 6;
                } else if (inside(mx, my, rightX, countRowY, CHAT_ARROW_W, BTN)) {
                    if (cfg.chatLatestCount < 7) {
                        cfg.chatLatestCount++;
                        cfg.save();
                    }
                    if (chatKeyMode) chatKeySel = 6;
                }
            }
            return true;
        }
        return true;
    }

    // ================================================================ quality settings modal

    private void computeQualityPanel() {
        List<MenuItem> items = menuItems("quality");
        int inner = 0;
        for (MenuItem it : items) {
            inner += switch (it.kind()) {
                case MenuItem.TITLE -> 22;
                case MenuItem.SECTION -> 18;
                case MenuItem.SPACER -> 6;
                default -> 18;
            };
        }
        qualityW = Math.min(430, Math.max(320, width - 60));
        qualityH = 44 + inner;
        qualityX = (width - qualityW) / 2;
        qualityY = qualityH > height - 8 ? 4 : (height - qualityH) / 2;
    }

    private void toggleQualityPanel(boolean viaKeyboard) {
        stopObserveKey();
        if (qualityPanelOpen) {
            qualityPanelOpen = false;
            return;
        }
        openMenu = null;
        popupBounds = null;
        popupRows.clear();
        danmakuPanelOpen = false;
        vrSettingsOpen = false;
        chatPanelOpen = false;
        if (queueOpen) closeQueueWindow();
        qualityPanelOpen = true;
        qualityKeyMode = viaKeyboard;
        qualityRows.clear();
        List<MenuItem> items = menuItems("quality");
        qualityKeySel = -1;
        if (viaKeyboard) {
            for (int i = 0; i < items.size(); i++) {
                MenuItem it = items.get(i);
                if (it.kind() == MenuItem.OPTION && it.selected() && !it.disabled()) { qualityKeySel = i; break; }
            }
            if (qualityKeySel < 0) {
                for (int i = 0; i < items.size(); i++) {
                    MenuItem it = items.get(i);
                    if (it.kind() == MenuItem.OPTION && !it.disabled()) { qualityKeySel = i; break; }
                }
            }
        }
        computeQualityPanel();
    }

    private void drawQualityPanel(GuiGraphics g, int mouseX, int mouseY) {
        computeQualityPanel();
        g.fill(qualityX, qualityY, qualityX + qualityW, qualityY + qualityH, 0xF2101520);
        g.renderOutline(qualityX, qualityY, qualityW, qualityH, PANEL_BORDER);
        List<MenuItem> items = menuItems("quality");
        qualityRows.clear();
        int innerX = qualityX + 12, innerW = qualityW - 24;
        int cy = qualityY + 10;
        for (int i = 0; i < items.size(); i++) {
            MenuItem item = items.get(i);
            switch (item.kind()) {
                case MenuItem.TITLE -> {
                    g.drawString(font, item.label(), innerX + 2, cy + 5, MENU_TITLE, true);
                    cy += 22;
                }
                case MenuItem.SECTION -> {
                    g.drawString(font, item.label(), innerX + 2, cy + 4, TEXT_DIM, true);
                    cy += 18;
                }
                case MenuItem.SPACER -> cy += 6;
                default -> {
                    boolean hover = inside(mouseX, mouseY, innerX, cy, innerW, 18);
                    boolean keySel = qualityKeyMode && qualityKeySel == i;
                    if ((hover || keySel) && !item.disabled()) g.fill(innerX, cy, innerX + innerW, cy + 18, SELECTED_BG);
                    if (keySel && !item.disabled()) g.renderOutline(innerX, cy, innerW, 18, ACCENT);
                    drawRadio(g, innerX + 6, cy + 4, item.selected(), item.disabled());
                    int color = item.disabled() ? LOCKED : (item.selected() || keySel ? ACCENT : TEXT);
                    g.drawString(font, item.label(), innerX + 22, cy + 5, color, true);
                    qualityRows.add(new PopupRow(innerX, cy, innerW, 18, i, item.action()));
                    cy += 18;
                }
            }
        }
        int cx = qualityX + qualityW - 22, cyx = qualityY + 8;
        boolean xHover = isInside(mouseX, mouseY, cx, cyx, 14, 14);
        g.drawString(font, "X", cx + 2, cyx + 3, xHover ? ACCENT : TEXT_DIM, true);
    }

    private boolean handleQualityPanelKey(int keyCode) {
        if (!qualityKeyMode) return false;
        List<MenuItem> items = menuItems("quality");
        List<Integer> selectable = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            MenuItem it = items.get(i);
            if (it.kind() == MenuItem.OPTION && !it.disabled()) selectable.add(i);
        }
        if (keyCode == 264 || keyCode == 265) { // DOWN / UP
            if (isKeyRepeat(keyCode)) return true;
            if (selectable.isEmpty()) return true;
            int pos = selectable.indexOf(qualityKeySel);
            int next = pos < 0 ? (keyCode == 264 ? 0 : selectable.size() - 1)
                    : Math.floorMod(pos + (keyCode == 264 ? 1 : -1), selectable.size());
            qualityKeySel = selectable.get(next);
            return true;
        }
        if (keyCode == 257 || keyCode == 335) { // ENTER / KP_ENTER
            if (isKeyRepeat(keyCode)) return true;
            if (selectable.isEmpty()) return true;
            int idx = selectable.contains(qualityKeySel) ? qualityKeySel : selectable.get(0);
            MenuItem it = items.get(idx);
            if (!vrUiStyle()) {
                qualityPanelOpen = false;
                qualityRows.clear();
            }
            onMenuClick("quality", idx, it.action());
            return true;
        }
        return false;
    }

    private boolean handleQualityPanelClick(double mx, double my, int button) {
        computeQualityPanel();
        int cx = qualityX + qualityW - 22, cy = qualityY + 8;
        if (inside(mx, my, cx, cy, 14, 14) || !inside(mx, my, qualityX, qualityY, qualityW, qualityH)) {
            qualityPanelOpen = false;
            qualityRows.clear();
            return true;
        }
        for (PopupRow r : qualityRows) {
            if (inside(mx, my, r.x(), r.y(), r.w(), r.h())) {
                if (!vrUiStyle()) {
                    qualityPanelOpen = false;
                    qualityRows.clear();
                }
                onMenuClick("quality", r.index(), r.action());
                return true;
            }
        }
        return true;
    }

    // ================================================================ VR floating screen settings

    private void computeVrPanel() {
        vrW = Math.min(380, Math.max(280, width - 60));
        vrH = 250;
        vrX = (width - vrW) / 2;
        vrY = (height - vrH) / 2;
    }

    private static int vrModeButtonWidth(int innerW) {
        return Math.max(80, (innerW - 4) * 45 / 100);
    }

    private static int vrDistanceToSlider(double d) {
        return Mth.clamp(Math.round((float) ((d - 1.0) / 9.0) * 100f), 0, 100);
    }

    private static double vrSliderToDistance(int v) {
        double d = 1.0 + Mth.clamp(v, 0, 100) * 9.0 / 100.0;
        return Math.round(d * 10.0) / 10.0;
    }

    private static int vrSizeToSlider(double s) {
        return Mth.clamp(Math.round((float) ((s - 0.4) / 9.6) * 100f), 0, 100);
    }

    private static double vrSliderToSize(int v) {
        double s = 0.4 + Mth.clamp(v, 0, 100) * 9.6 / 100.0;
        return Math.round(s * 10.0) / 10.0;
    }

    private static int vrSoftDelayToSlider(double d) {
        return Mth.clamp(Math.round((float) ((d - 0.05) / 0.45) * 100f), 0, 100);
    }

    private static double vrSliderToSoftDelay(int v) {
        double d = 0.05 + Mth.clamp(v, 0, 100) * 0.45 / 100.0;
        return Math.round(d * 100.0) / 100.0;
    }

    private void setVrSliderValue(String which, int v) {
        ClientConfig cfg = ClientConfig.get();
        if ("distance".equals(which)) {
            if (!cfg.vrFollow) return;
            cfg.vrDistance = vrSliderToDistance(v);
        } else if ("size".equals(which)) {
            cfg.vrSize = vrSliderToSize(v);
        } else if ("soft_delay".equals(which)) {
            cfg.vrSoftDelay = vrSliderToSoftDelay(v);
        }
    }

    private void applyVrSlider(String which, double mx, int x, int w) {
        float r = Mth.clamp((float) ((mx - x - 2) / (w - 4)), 0f, 1f);
        int v = Math.round(r * 100f);
        setVrSliderValue(which, v);
    }

    private void applyVrSliderDrag(double mx) {
        computeVrPanel();
        int innerX = vrX + 14, innerW = vrW - 28;
        if ("soft_delay".equals(vrSliderDrag)) {
            int gap = 4;
            int modeW = vrModeButtonWidth(innerW);
            applyVrSlider(vrSliderDrag, mx, innerX + modeW + gap, innerW - modeW - gap);
        } else {
            applyVrSlider(vrSliderDrag, mx, innerX, innerW);
        }
    }

    private void drawVrSlider(GuiGraphics g, String which, int x, int y, int w, int mouseX, int mouseY,
                              int sliderValue, Component label, boolean disabled, Component tooltip, Component disabledTooltip,
                              Component extraTip) {
        boolean over = isInside(mouseX, mouseY, x, y, w, BTN);
        boolean hover = over && !disabled;
        if (vrSliderDrag.equals(which) && !disabled) {
            float r = Mth.clamp((mouseX - x - 2) / (float) (w - 4), 0f, 1f);
            sliderValue = Math.round(r * 100f);
            setVrSliderValue(which, sliderValue);
        }
        drawButtonBox(g, x, y, w, hover, NODE_BODY);
        int trackX = x + 4, trackY = y + BTN - 6, trackW = w - 8;
        g.fill(trackX, trackY, trackX + trackW, trackY + 2, TRACK);
        int fill = Math.round(trackW * Mth.clamp(sliderValue, 0, 100) / 100f);
        // Disabled style mirrors the locked progress bar: grey fill, red knob.
        g.fill(trackX, trackY, trackX + fill, trackY + 2, disabled ? LOCKED : ACCENT);
        int knob = trackX + Mth.clamp(fill, 0, trackW) - 2;
        g.fill(knob, trackY - 2, knob + 4, trackY + 4, disabled ? 0xFFE05A4A : TEXT);
        g.drawString(font, label, x + 4, y + 2, disabled ? LOCKED : TEXT, true);
        if (over) {
            addTooltipLine(tooltip != null ? tooltip : label.copy(), ChatFormatting.YELLOW);
            if (extraTip != null) addTooltipLine(extraTip, ChatFormatting.YELLOW);
            if (disabled && disabledTooltip != null) {
                addTooltipLine(disabledTooltip, ChatFormatting.GRAY);
            }
        }
    }

    private void drawVrSettingsPanel(GuiGraphics g, int mouseX, int mouseY) {
        computeVrPanel();
        ClientConfig cfg = ClientConfig.get();
        g.fill(vrX, vrY, vrX + vrW, vrY + vrH, 0xF2101520);
        g.renderOutline(vrX, vrY, vrW, vrH, PANEL_BORDER);
        g.drawString(font, Component.translatable("gui.videoplayer_immersiveviewing.vr.settings"), vrX + 12, vrY + 10, TEXT, true);

        int pad = 14, innerX = vrX + pad, innerW = vrW - pad * 2;
        int distLabelY = vrY + 32, distRow = vrY + 44;
        int sizeLabelY = vrY + 70, sizeRow = vrY + 82;
        int followLabelY = vrY + 110, followRow = vrY + 122;
        int modeLabelY = vrY + 148, modeRow = vrY + 160;
        int moveLabelY = vrY + 186, moveRow = vrY + 198;

        g.drawString(font, Component.translatable("gui.videoplayer_immersiveviewing.vr.distance"), innerX, distLabelY, TEXT_DIM, true);
        drawVrSlider(g, "distance", innerX, distRow, innerW, mouseX, mouseY,
                vrDistanceToSlider(cfg.vrDistance),
                Component.literal(Component.translatable("gui.videoplayer_immersiveviewing.vr.distance_value").getString()
                        .formatted(String.format(java.util.Locale.ROOT, "%.1f", cfg.vrDistance))),
                !cfg.vrFollow, null,
                Component.translatable("gui.videoplayer_immersiveviewing.vr.distance.disabled"), null);

        g.drawString(font, Component.translatable("gui.videoplayer_immersiveviewing.vr.size"), innerX, sizeLabelY, TEXT_DIM, true);
        drawVrSlider(g, "size", innerX, sizeRow, innerW, mouseX, mouseY,
                vrSizeToSlider(cfg.vrSize),
                Component.literal(Component.translatable("gui.videoplayer_immersiveviewing.vr.size_value").getString()
                        .formatted(String.format(java.util.Locale.ROOT, "%.1f", cfg.vrSize))),
                false, null, null,
                Component.translatable("gui.videoplayer_immersiveviewing.vr.size.resize_tip"));

        g.drawString(font, Component.translatable("gui.videoplayer_immersiveviewing.vr.follow"), innerX, followLabelY, TEXT_DIM, true);
        int gap = 4;
        int bw = (innerW - gap * 3) / 4;
        int bx = innerX;
        drawnVrFollowButton(g, bx, followRow, bw, mouseX, mouseY, cfg.vrFollow,
                Component.translatable("gui.videoplayer_immersiveviewing.vr.follow.start"));
        bx += bw + gap;
        drawnVrFollowButton(g, bx, followRow, bw, mouseX, mouseY, !cfg.vrFollow,
                Component.translatable("gui.videoplayer_immersiveviewing.vr.follow.stop"));
        bx += bw + gap;
        drawnVrActionButton(g, bx, followRow, bw, mouseX, mouseY,
                Component.translatable("gui.videoplayer_immersiveviewing.vr.reset_angle"), cfg.vrFollow);
        bx += bw + gap;
        drawnVrActionButton(g, bx, followRow, bw, mouseX, mouseY,
                Component.translatable("gui.videoplayer_immersiveviewing.vr.upright"), cfg.vrFollow);

        // Follow feel setting: mode toggle on the left, soft-follow delay slider on the right.
        g.drawString(font, Component.translatable("gui.videoplayer_immersiveviewing.vr.follow_mode_setting"), innerX, modeLabelY, TEXT_DIM, true);
        int modeW = vrModeButtonWidth(innerW);
        int delayX = innerX + modeW + gap;
        int delayW = innerW - modeW - gap;
        drawnVrModeToggleButton(g, innerX, modeRow, modeW, mouseX, mouseY, cfg.vrFollowSoft);
        drawVrSlider(g, "soft_delay", delayX, modeRow, delayW, mouseX, mouseY,
                vrSoftDelayToSlider(cfg.vrSoftDelay),
                Component.literal(Component.translatable("gui.videoplayer_immersiveviewing.vr.soft_delay").getString()
                        .formatted(String.format(java.util.Locale.ROOT, "%.2f", cfg.vrSoftDelay))),
                !cfg.vrFollowSoft,
                Component.translatable("gui.videoplayer_immersiveviewing.vr.soft_delay.tooltip"),
                Component.translatable("gui.videoplayer_immersiveviewing.vr.soft_delay.disabled"), null);

        g.drawString(font, Component.translatable("gui.videoplayer_immersiveviewing.vr.allow_move"), innerX, moveLabelY, TEXT_DIM, true);
        drawnVrFollowButton(g, innerX, moveRow, innerW, mouseX, mouseY, cfg.vrAllowMove,
                Component.translatable(cfg.vrAllowMove
                        ? "gui.videoplayer_immersiveviewing.vr.allow_move.on"
                        : "gui.videoplayer_immersiveviewing.vr.allow_move.off"));
        if (isInside(mouseX, mouseY, innerX, moveRow, innerW, BTN)) {
            addTooltipLine(Component.translatable("gui.videoplayer_immersiveviewing.vr.allow_move.desc"), ChatFormatting.WHITE);
        }

        int cx = vrX + vrW - 22, cy = vrY + 8;
        boolean xHover = isInside(mouseX, mouseY, cx, cy, 14, 14);
        g.drawString(font, "X", cx + 2, cy + 3, xHover ? ACCENT : TEXT_DIM, true);
    }

    /** Centered label that shrinks to fit inside a button so long translations never overflow. */
    private void drawCenteredFit(GuiGraphics g, Component label, int centerX, int y, int maxWidth, int color) {
        int tw = font.width(label);
        if (tw <= maxWidth || tw <= 0) {
            g.drawCenteredString(font, label, centerX, y, color);
            return;
        }
        float scale = maxWidth / (float) tw;
        g.pose().pushPose();
        g.pose().translate(centerX, y + (1f - scale) * 4f, 0f);
        g.pose().scale(scale, scale, 1f);
        g.drawString(font, label, -tw / 2, 0, color, true);
        g.pose().popPose();
    }

    private void drawnVrFollowButton(GuiGraphics g, int x, int y, int w, int mouseX, int mouseY,
                                     boolean selected, Component label) {
        boolean hover = inside(mouseX, mouseY, x, y, w, BTN);
        drawButtonBox(g, x, y, w, hover, selected ? 0xFF3A3320 : NODE_BODY);
        if (selected) g.renderOutline(x, y, w, BTN, ACCENT);
        drawCenteredFit(g, label, x + w / 2, y + 5, w - 4, selected ? ACCENT : TEXT);
    }

    private void drawnVrActionButton(GuiGraphics g, int x, int y, int w, int mouseX, int mouseY,
                                     Component label, boolean disabled) {
        boolean hover = !disabled && inside(mouseX, mouseY, x, y, w, BTN);
        drawButtonBox(g, x, y, w, hover, hover ? SELECTED_BG : NODE_BODY);
        drawCenteredFit(g, label, x + w / 2, y + 5, w - 4, disabled ? LOCKED : (hover ? ACCENT : TEXT));
    }

    private void drawnVrModeToggleButton(GuiGraphics g, int x, int y, int w, int mouseX, int mouseY, boolean soft) {
        boolean hover = inside(mouseX, mouseY, x, y, w, BTN);
        drawButtonBox(g, x, y, w, hover, soft ? SELECTED_BG : NODE_BODY);
        if (soft) g.renderOutline(x, y, w, BTN, ACCENT);
        Component label = Component.translatable(soft
                ? "gui.videoplayer_immersiveviewing.vr.follow_mode.soft"
                : "gui.videoplayer_immersiveviewing.vr.follow_mode.rigid");
        drawCenteredFit(g, label, x + w / 2, y + 5, w - 4, hover || soft ? ACCENT : TEXT);
        if (hover) {
            addTooltipLine(Component.translatable("gui.videoplayer_immersiveviewing.vr.follow_mode.rigid.desc"), ChatFormatting.WHITE);
            addTooltipLine(Component.translatable("gui.videoplayer_immersiveviewing.vr.follow_mode.soft.desc"), ChatFormatting.WHITE);
        }
    }

    private boolean handleVrSettingsClick(double mx, double my, int button) {
        computeVrPanel();
        int cx = vrX + vrW - 22, cy = vrY + 8;
        if (inside(mx, my, cx, cy, 14, 14)) {
            vrSettingsOpen = false;
            return true;
        }
        if (!inside(mx, my, vrX, vrY, vrW, vrH)) {
            vrSettingsOpen = false;
            return true;
        }
        int pad = 14, innerX = vrX + pad, innerW = vrW - pad * 2;
        int distRow = vrY + 44, sizeRow = vrY + 82, followRow = vrY + 122;
        int modeRow = vrY + 160, moveRow = vrY + 198;
        if (inside(mx, my, innerX, distRow, innerW, BTN)) {
            if (ClientConfig.get().vrFollow) {
                vrSliderDrag = "distance";
                applyVrSlider("distance", mx, innerX, innerW);
            }
            return true;
        }
        if (inside(mx, my, innerX, sizeRow, innerW, BTN)) {
            vrSliderDrag = "size";
            applyVrSlider("size", mx, innerX, innerW);
            return true;
        }
        int gap = 4;
        int bw = (innerW - gap * 3) / 4;
        int bx = innerX;
        ClientConfig cfg = ClientConfig.get();
        if (inside(mx, my, bx, followRow, bw, BTN)) {
            if (!cfg.vrFollow) {
                cfg.vrFollow = true;
                cfg.save();
                VrBridge.onFollowChanged(true);
            }
            return true;
        }
        bx += bw + gap;
        if (inside(mx, my, bx, followRow, bw, BTN)) {
            if (cfg.vrFollow) {
                // Capture the currently displayed pose (including soft-follow lag) before leaving follow.
                VrBridge.onFollowChanged(false);
                cfg.vrFollow = false;
                cfg.save();
            }
            return true;
        }
        bx += bw + gap;
        if (inside(mx, my, bx, followRow, bw, BTN)) {
            if (!cfg.vrFollow) VrBridge.resetAngle();
            return true;
        }
        bx += bw + gap;
        if (inside(mx, my, bx, followRow, bw, BTN)) {
            if (!cfg.vrFollow) VrBridge.uprightScreen();
            return true;
        }
        int modeW = vrModeButtonWidth(innerW);
        int delayX = innerX + modeW + gap;
        int delayW = innerW - modeW - gap;
        if (inside(mx, my, innerX, modeRow, modeW, BTN)) {
            cfg.vrFollowSoft = !cfg.vrFollowSoft;
            cfg.save();
            return true;
        }
        if (inside(mx, my, delayX, modeRow, delayW, BTN)) {
            if (cfg.vrFollowSoft) {
                vrSliderDrag = "soft_delay";
                applyVrSlider("soft_delay", mx, delayX, delayW);
            }
            return true;
        }
        if (inside(mx, my, innerX, moveRow, innerW, BTN)) {
            cfg.vrAllowMove = !cfg.vrAllowMove;
            cfg.save();
            return true;
        }
        return true;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // no vanilla blur/background
    }

    @Override
    public void renderTransparentBackground(GuiGraphics g) {
        // none
    }

    private record PopupRow(int x, int y, int w, int h, int index, String action) {}

    private record MenuItem(Component label, boolean selected, boolean disabled, int kind, String action) {
        static final int OPTION = 0;
        static final int TITLE = 1;
        static final int SECTION = 2;
        static final int SPACER = 3;

        MenuItem(Component label, boolean selected, boolean disabled) {
            this(label, selected, disabled, OPTION, null);
        }

        static MenuItem title(Component label) {
            return new MenuItem(label, false, false, TITLE, null);
        }

        static MenuItem section(Component label) {
            return new MenuItem(label, false, false, SECTION, null);
        }

        static MenuItem spacer() {
            return new MenuItem(Component.empty(), false, false, SPACER, null);
        }

        static MenuItem option(Component label, boolean selected, boolean disabled, String action) {
            return new MenuItem(label, selected, disabled, OPTION, action);
        }

        int height() {
            return switch (kind) {
                case TITLE -> 22;
                case SECTION -> 18;
                case SPACER -> 8;
                default -> 20;
            };
        }
    }
}
