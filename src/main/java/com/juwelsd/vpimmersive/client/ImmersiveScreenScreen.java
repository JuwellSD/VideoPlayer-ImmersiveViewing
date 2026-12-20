package com.juwelsd.vpimmersive.client;

import com.github.squi2rel.vp.ClientPacketHandler;
import com.github.squi2rel.vp.ClientPermissionCache;
import com.github.squi2rel.vp.ScreenRenderer;
import com.github.squi2rel.vp.VideoPlayerClient;
import com.github.squi2rel.vp.danmaku.ClientDanmakuController;
import com.github.squi2rel.vp.danmaku.ClientDanmakuRenderer;
import com.github.squi2rel.vp.danmaku.ClientSubtitleController;
import com.github.squi2rel.vp.permission.VideoPermissionAction;
import com.github.squi2rel.vp.provider.VideoInfo;
import com.github.squi2rel.vp.video.ClientVideoArea;
import com.github.squi2rel.vp.video.ClientVideoScreen;
import com.github.squi2rel.vp.video.MetaValue;
import com.github.squi2rel.vp.video.ScreenMetadata;
import com.github.squi2rel.vp.video.ScreenSurface;
import com.github.squi2rel.vp.video.VideoScreen;
import com.juwelsd.vpimmersive.item.ModItems;
import com.juwelsd.vpimmersive.network.WatchStatePayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/**
 * Fullscreen immersive viewer. Draws the watched screen's texture (with danmaku / subtitles previews),
 * top and bottom auto-hiding toolbars, a global lock, screen switcher and temporary observation.
 */
public class ImmersiveScreenScreen extends Screen {
    private static final int TOP_BAR_H = 60;
    private static final int BOTTOM_BAR_H = 86;
    private static final int BTN = 18;
    private static final int PANEL_BG = 0xD0101520;
    private static final int PANEL_BORDER = 0xFF4B5D78;
    private static final int TEXT = 0xFFF6F7FB;
    private static final int TEXT_DIM = 0xFF8A96A8;
    private static final int ACCENT = 0xFFFFCC55;
    private static final int LOCKED = 0xFF55606E;

    private final ClientVideoScreen target;
    private final ClientVideoArea area;

    private boolean globalLocked = true;
    private boolean observeHover = false;
    private boolean observingHold = false;
    private boolean audioExclusive;
    private boolean toolbarVisible = false;
    private long lastMouseMove;
    private double lastMouseX = -1, lastMouseY = -1;
    private boolean cursorHidden = false;
    private long lastRenderNanos;
    private float fade;

    private String openMenu = null;      // which popup is open
    private float popupX, popupY;
    private double dragProgress = -1;
    private long previewProgress = -1;

    private boolean closing = false;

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
        globalLocked = true;
        openMenu = null;
        PacketDistributor.sendToServer(new WatchStatePayload(true));
        if (audioExclusive) AudioExclusive.apply(target);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            closeViewer(false);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        closeViewer(false);
    }

    @Override
    public void removed() {
        if (!closing) closeViewer(false);
        else finishCleanup();
    }

    public void closeViewer(boolean screenRemoved) {
        if (closing) return;
        closing = true;
        finishCleanup();
        if (screenRemoved && minecraft != null && minecraft.player != null) {
            minecraft.player.displayClientMessage(Component.translatable("message.videoplayer_immersiveviewing.screen_removed").withStyle(ChatFormatting.YELLOW), true);
        }
        if (minecraft != null) minecraft.setScreen(null);
    }

    private void finishCleanup() {
        AudioExclusive.restore();
        ClientState.setActiveScreen(null);
        PacketDistributor.sendToServer(new WatchStatePayload(false));
        try {
            if (cursorHidden && minecraft != null) GLFW.glfwSetInputMode(minecraft.getWindow().getWindow(), GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
        } catch (Throwable ignored) {
        }
        cursorHidden = false;
    }

    private void switchTarget(ClientVideoScreen next, ClientVideoArea nextArea) {
        if (next == null || next == target) return;
        var screen = new ImmersiveScreenScreen(next, nextArea);
        minecraft.setScreen(screen);
    }

    // ---------------------------------------------------------------- rendering

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime();
        float dt = lastRenderNanos == 0 ? 0.016f : Math.min(0.1f, (now - lastRenderNanos) / 1_000_000_000f);
        lastRenderNanos = now;

        // Validity checks (screen removed / left area / dead)
        if (mc.player == null || target == null || !VideoPlayerClient.screens.contains(target) || target.area == null || !(target.area instanceof ClientVideoArea ca) || ca.removed) {
            closeViewer(true);
            return;
        }
        if (AudioExclusive.isActive() && area != null && area != target.area) {
            AudioExclusive.apply(target);
        }

        // Hover/observe detection
        boolean mouseNearEdge = mouseY <= TOP_BAR_H || mouseY >= height - BOTTOM_BAR_H;
        observeHover = isInside(mouseX, mouseY, width - BTN - 8, 8 + 2, BTN, BTN);
        boolean wantShow = !observingHold && (mouseNearEdge || openMenu != null);
        if (wantShow) {
            toolbarVisible = true;
        }
        if (toolbarVisible) {
            fade = Math.min(1f, fade + dt * 4f);
            if (!wantShow) {
                fade -= dt * 2.5f;
                if (fade <= 0f) {
                    fade = 0f;
                    toolbarVisible = false;
                }
            }
        }

        // Mouse cursor auto-hide when idle outside bars for >1s
        if (mouseX != lastMouseX || mouseY != lastMouseY) {
            lastMouseX = mouseX;
            lastMouseY = mouseY;
            lastMouseMove = now;
            showCursor();
        } else if (!mouseNearEdge && openMenu == null && !observingHold && now - lastMouseMove > 1_000_000_000L) {
            hideCursor();
        } else {
            showCursor();
        }

        if (observingHold) {
            // Full-screen world observation: draw the captured first-person view (screen effectively becomes transparent).
            g.fill(0, 0, width, height, 0xFF000000);
            CameraFovCompat.drawFullscreen(g, width, height);
            g.drawCenteredString(font, Component.translatable("gui.videoplayer_immersiveviewing.observe").getString() + "（松开左键返回）", width / 2, 12, 0xFFFFCC55);
            return;
        }

        // --- Video ---
        drawVideo(g);

        // --- Toolbars ---
        if (fade > 0.02f) {
            drawTopBar(g, mouseX, mouseY);
            drawBottomBar(g, mouseX, mouseY);
        }
        if (openMenu != null && fade > 0.02f) {
            drawPopup(g, mouseX, mouseY);
        }

        // --- Observe hover mini window (top-left) ---
        if (observeHover && !observingHold) {
            drawObserveHint(g);
        }

        // --- Tooltip for hovered button ---
        drawHoverTooltip(g, mouseX, mouseY);
    }

    private void drawVideo(GuiGraphics g) {
        // Black background
        g.fill(0, 0, width, height, 0xFF000000);
        int texId = target.displayTextureId();
        if (texId < 0) return;
        int tw = Math.max(1, target.displayTextureWidth());
        int th = Math.max(1, target.displayTextureHeight());
        float aspect = tw / (float) th;

        boolean stretch = fitStretch();
        int drawW, drawH, drawX, drawY;
        if (stretch) {
            drawW = width;
            drawH = height;
            drawX = 0;
            drawY = 0;
        } else {
            drawW = width;
            drawH = Math.round(width / aspect);
            if (drawH > height) {
                drawH = height;
                drawW = Math.round(height * aspect);
            }
            drawX = (width - drawW) / 2;
            drawY = (height - drawH) / 2;
        }

        float u2 = target.stereo3d ? 0.5f : 1f;
        float brightness = Math.max(0f, Math.min(1f, VideoPlayerClient.config == null ? 1f : VideoPlayerClient.config.brightness / 100f));
        int br = (int) (brightness * 255);
        int color = 0xFF000000 | (br << 16) | (br << 8) | br;
        ScreenRenderer.drawGuiTexturedQuad(g, ScreenRenderer.textureIdentifier(texId), drawX, drawY, drawX + drawW, drawY + drawH, 0f, u2, 0f, 1f, color);

        // Danmaku + CC subtitle previews
        try {
            ClientDanmakuRenderer.drawPreview(g, target, drawX, drawY, drawW, drawH);
            ClientDanmakuRenderer.drawSubtitlePreview(g, target, drawX, drawY, drawW, drawH);
        } catch (Throwable ignored) {
        }
    }

    private boolean fitStretch() {
        String server = currentServerKey();
        Boolean override = ClientConfig.get().fitOverride(ClientConfig.key(server, target.area.dim, target.area.name, target.name));
        if (override != null) return override;
        return target.fill;
    }

    private static String currentServerKey() {
        Minecraft mc = Minecraft.getInstance();
        return mc.getCurrentServer() == null ? "singleplayer" : mc.getCurrentServer().ip;
    }

    // ---------------------------------------------------------------- top bar

    private void drawTopBar(GuiGraphics g, int mouseX, int mouseY) {
        int alpha = (int) (fade * 255);
        g.fill(0, 0, width, TOP_BAR_H, withAlpha(PANEL_BG, (int) (0xD0 * fade)));
        g.fill(0, TOP_BAR_H - 1, width, TOP_BAR_H, withAlpha(PANEL_BORDER, alpha));

        // Left: global lock
        int lockX = 8, lockY = 10;
        boolean lockHover = isInside(mouseX, mouseY, lockX, lockY, BTN, BTN);
        int lockColor = globalLocked ? 0xFFFFCC55 : 0xFF7CFF8A;
        drawButtonBox(g, lockX, lockY, lockHover, globalLocked ? 0xFF2A2F3A : 0xFF1E3A2C);
        drawIconLock(g, lockX, lockY, lockColor);
        if (lockHover) hoverTooltip = tooltipSimple(Component.translatable("gui.videoplayer_immersiveviewing.global_lock"),
                Component.translatable("gui.videoplayer_immersiveviewing.global_lock.desc"), mouseX, mouseY);

        // Center: screen switcher dropdown
        String label = target.name;
        int sw = Math.max(110, font.width(label) + 28);
        int sx = (width - sw) / 2, sy = 10;
        boolean swHover = isInside(mouseX, mouseY, sx, sy, sw, BTN);
        drawButtonBox(g, sx, sy, sw, swHover, openMenu != null && openMenu.equals("switch") ? 0xFF2B3A55 : 0xFF1A2230);
        g.drawString(font, label, sx + 10, sy + 5, TEXT, true);
        g.drawString(font, "▾", sx + sw - 14, sy + 5, TEXT_DIM, true);
        if (swHover) hoverTooltip = tooltipSimple(Component.translatable("gui.videoplayer_immersiveviewing.screen_select"), Component.literal(target.name), mouseX, mouseY);

        // Right: temporary observe
        int obsX = width - BTN - 8, obsY = 10;
        boolean obsHover = isInside(mouseX, mouseY, obsX, obsY, BTN, BTN);
        drawButtonBox(g, obsX, obsY, obsHover, 0xFF1A2230);
        drawIconEye(g, obsX, obsY, obsHover ? ACCENT : TEXT);
        if (obsHover) hoverTooltip = tooltipSimple(Component.translatable("gui.videoplayer_immersiveviewing.observe"),
                Component.translatable("gui.videoplayer_immersiveviewing.observe.desc"), mouseX, mouseY);
    }

    // ---------------------------------------------------------------- bottom bar

    private void drawBottomBar(GuiGraphics g, int mouseX, int mouseY) {
        int alpha = (int) (fade * 255);
        int top = height - BOTTOM_BAR_H;
        int barAlpha = (int) (0xD0 * fade);
        g.fillGradient(0, top, width, height, 0x00000000, withAlpha(PANEL_BG, barAlpha));
        g.fill(0, top, width, top + 1, withAlpha(PANEL_BORDER, alpha));

        // Progress bar row
        ClientVideoScreen playback = target.getScreen();
        long prog = playback != null && playback.player != null ? playback.player.getProgress() : 0;
        long total = playback != null && playback.player != null ? playback.player.getTotalProgress() : 0;
        int px = 12, pw = width - 150, py = top + 10;
        if (dragProgress >= 0) prog = (long) dragProgress;
        boolean seekable = canSeek(playback);
        int barBg = seekable && !globalLocked ? 0xFF2A3345 : 0xFF252A33;
        int barFg = seekable && !globalLocked ? ACCENT : LOCKED;
        g.fill(px, py, px + pw, py + 4, barBg);
        float ratio = total > 0 ? Math.max(0f, Math.min(1f, prog / (float) total)) : 0f;
        g.fill(px, py, px + Math.round(pw * ratio), py + 4, barFg);
        // knob
        int kx = px + Math.round(pw * ratio);
        g.fill(kx - 2, py - 2, kx + 2, py + 6, 0xFFFFFFFF);
        g.drawString(font, formatTime(prog) + " / " + formatTime(total), px + pw + 8, py - 4, TEXT_DIM, true);

        // Buttons row
        int rowY = top + 30;
        int bx = 12;
        // Volume slider (personal)
        bx = drawSlider(g, bx, rowY, mouseX, mouseY, Component.translatable("gui.videoplayer_immersiveviewing.volume"), VolumeCompat.get(playback), 70, v -> {
            ClientVideoScreen cur = target.getScreen();
            if (cur != null) VolumeCompat.set(cur, v);
        }, false);

        // Brightness slider
        bx = drawSlider(g, bx, rowY, mouseX, mouseY, Component.translatable("gui.videoplayer_immersiveviewing.brightness"), VideoPlayerClient.config == null ? 100 : VideoPlayerClient.config.brightness, 60, v -> {
            if (VideoPlayerClient.config != null) VideoPlayerClient.config.brightness = v;
        }, false);

        // Icon buttons
        bx = drawIconButton(g, bx, rowY, mouseX, mouseY, "quality", 0, !isLockedRelevant("quality") || !globalLocked ? 0xFFFFFFFF : LOCKED, false, Component.translatable("gui.videoplayer_immersiveviewing.quality"));
        bx = drawIconButton(g, bx, rowY, mouseX, mouseY, "danmaku", 1, ClientDanmakuController.isGlobalEnabled() ? ACCENT : TEXT_DIM, false, Component.translatable("gui.videoplayer_immersiveviewing.danmaku"));
        bx = drawIconButton(g, bx, rowY, mouseX, mouseY, "danmaku_settings", 2, TEXT, false, Component.translatable("gui.videoplayer_immersiveviewing.danmaku_settings"));
        bx = drawIconButton(g, bx, rowY, mouseX, mouseY, "cc", 3, TEXT, false, Component.translatable("gui.videoplayer_immersiveviewing.cc"));
        bx = drawIconButton(g, bx, rowY, mouseX, mouseY, "manage", 4, TEXT, false, Component.translatable("gui.videoplayer_immersiveviewing.play_manage"));
        bx = drawIconButton(g, bx, rowY, mouseX, mouseY, "video_type", 5, globalLocked ? LOCKED : TEXT, true, Component.translatable("gui.videoplayer_immersiveviewing.video_type"));
        bx = drawIconButton(g, bx, rowY, mouseX, mouseY, "surface", 6, globalLocked ? LOCKED : TEXT, true, Component.translatable("gui.videoplayer_immersiveviewing.surface"));
        bx = drawIconButton(g, bx, rowY, mouseX, mouseY, "fit", 7, TEXT, false, Component.translatable("gui.videoplayer_immersiveviewing.fit"));
        bx = drawIconButton(g, bx, rowY, mouseX, mouseY, "audio", 8, audioExclusive ? ACCENT : TEXT_DIM, false, Component.translatable("gui.videoplayer_immersiveviewing.audio_exclusive"));
    }

    private int drawSlider(GuiGraphics g, int x, int y, int mouseX, int mouseY, Component label, int value, int w, IntConsumer setter, boolean locked) {
        boolean hover = isInside(mouseX, mouseY, x, y, w, BTN);
        if (hover && dragSliderId.equals(label.getString())) {
            float r = Mth.clamp((mouseX - x - 2) / (float) (w - 4), 0f, 1f);
            setter.accept(Math.round(r * 100));
            value = Math.round(Mth.clamp((mouseX - x - 2) / (float) (w - 4), 0f, 1f) * 100);
        }
        drawButtonBox(g, x, y, hover, 0xFF1A2230);
        g.fill(x + 2, y + BTN / 2 - 1, x + w - 2, y + BTN / 2 + 1, 0xFF2A3345);
        int fill = x + 2 + Math.round((w - 4) * Math.max(0, Math.min(100, value)) / 100f);
        g.fill(x + 2, y + BTN / 2 - 1, fill, y + BTN / 2 + 1, locked ? LOCKED : ACCENT);
        g.drawString(font, shortLabel(label) + " " + value, x + 4, y - 10, TEXT_DIM, true);
        if (hover) hoverTooltip = tooltipSimple(label, Component.literal(value + "%"), mouseX, mouseY);
        return x + w + 6;
    }

    private int drawIconButton(GuiGraphics g, int x, int y, int mouseX, int mouseY, String id, int icon, int color, boolean affectedByLock, Component title) {
        boolean hover = isInside(mouseX, mouseY, x, y, BTN, BTN);
        boolean selected = openMenu != null && openMenu.equals(id);
        drawButtonBox(g, x, y, hover || selected, selected ? 0xFF2B3A55 : 0xFF1A2230);
        drawIcon(g, x, y, icon, color);
        if (hover) {
            Component tip = title;
            if (affectedByLock && globalLocked) {
                tip = title.copy().append(Component.translatable("gui.videoplayer_immersiveviewing.locked_suffix").withStyle(ChatFormatting.GRAY));
            }
            hoverTooltip = tooltipSimple(tip, null, mouseX, mouseY);
        }
        return x + BTN + 4;
    }

    // ---------------------------------------------------------------- popup menus

    private void drawPopup(GuiGraphics g, int mouseX, int mouseY) {
        if (openMenu == null) return;
        List<MenuItem> items = menuItems(openMenu);
        if (items.isEmpty()) {
            openMenu = null;
            return;
        }
        int itemH = 18;
        int w = Math.max(130, items.stream().mapToInt(i -> font.width(i.label()) + 16).max().orElse(130));
        int h = items.size() * itemH + 6;
        int x = Mth.clamp((int) popupX, 4, width - w - 4);
        int y = Mth.clamp((int) popupY, TOP_BAR_H + 4, height - BOTTOM_BAR_H - h - 4);
        g.fill(x, y, x + w, y + h, 0xF0101520);
        g.renderOutline(x, y, w, h, PANEL_BORDER);
        for (int i = 0; i < items.size(); i++) {
            MenuItem item = items.get(i);
            int iy = y + 3 + i * itemH;
            boolean hover = isInside(mouseX, mouseY, x, y + 3, w, h - 6) && mouseY >= iy && mouseY < iy + itemH;
            if (hover) g.fill(x + 1, iy, x + w - 1, iy + itemH, 0xFF2B3A55);
            int color = item.disabled() ? LOCKED : (item.selected() ? ACCENT : TEXT);
            g.drawString(font, item.label(), x + 8, iy + 5, color, true);
            if (item.selected() && !item.disabled()) g.drawString(font, "✓", x + w - 12, iy + 5, ACCENT, true);
        }
        popupBounds = new int[]{x, y, w, h, itemH, items.size()};
    }

    private List<MenuItem> menuItems(String id) {
        List<MenuItem> list = new ArrayList<>();
        ClientVideoScreen playback = target.getScreen();
        switch (id) {
            case "switch" -> {
                if (area != null) {
                    for (ClientVideoScreen s : ScreenLookup.screensIn(area)) {
                        boolean playing = s.player != null && s.getScreen() != null && s.getScreen().player != null;
                        String label = s.name + (playing ? " ●" : " ○");
                        list.add(new MenuItem(label, s == target, false));
                    }
                }
            }
            case "quality" -> {
                if (playback != null && isBili(playback)) {
                    list.add(new MenuItem(Component.literal(Component.translatable("gui.videoplayer_immersiveviewing.quality.local").getString() + ": " + localBiliLabel()), false, false));
                    list.add(new MenuItem(Component.literal(Component.translatable("gui.videoplayer_immersiveviewing.quality.screen").getString() + ": " + screenBiliLabel()), false, globalLocked || !canScreen(VideoPermissionAction.SET_METADATA)));
                } else if (playback != null && isYouTube(playback)) {
                    list.add(new MenuItem(Component.literal(Component.translatable("gui.videoplayer_immersiveviewing.quality.local").getString() + ": " + localYouTubeLabel()), false, false));
                    list.add(new MenuItem(Component.literal(Component.translatable("gui.videoplayer_immersiveviewing.quality.screen").getString() + ": " + screenYouTubeLabel()), false, globalLocked || !canScreen(VideoPermissionAction.SET_METADATA)));
                } else {
                    list.add(new MenuItem(Component.translatable("gui.videoplayer_immersiveviewing.quality"), false, true));
                }
            }
            case "cc" -> {
                ClientSubtitleController sub = playback != null ? playback.subtitles() : null;
                if (sub == null || !sub.availableForCurrentVideo()) {
                    list.add(new MenuItem(Component.translatable("gui.videoplayer_immersiveviewing.no_subtitle"), false, true));
                } else {
                    list.add(new MenuItem(Component.translatable("gui.videoplayer_immersiveviewing.off"), !sub.hasSelectedTrack(), false));
                    if (sub.options().isEmpty()) {
                        list.add(new MenuItem(Component.translatable(sub.catalogLoaded() ? "gui.videoplayer_immersiveviewing.no_subtitle" : "gui.videoplayer_immersiveviewing.subtitle_loading"), false, true));
                    }
                    for (ClientSubtitleController.Option o : sub.options()) {
                        String lbl = o.label() != null && !o.label().isBlank() ? o.label() : (o.language() == null || o.language().isBlank() ? "CC" : o.language());
                        list.add(new MenuItem(Component.literal(lbl), o.key().equals(sub.selectedKey()), false));
                    }
                }
            }
            case "manage" -> {
                list.add(new MenuItem(Component.translatable("gui.videoplayer_immersiveviewing.sync"), false, target == null || !canScreen(VideoPermissionAction.SYNC)));
                list.add(new MenuItem(Component.translatable("gui.videoplayer_immersiveviewing.vote_skip"), false, globalLocked || target == null || !canScreen(VideoPermissionAction.VOTE_SKIP)));
                list.add(new MenuItem(Component.translatable("gui.videoplayer_immersiveviewing.force_skip"), false, globalLocked || target == null || !canScreen(VideoPermissionAction.FORCE_SKIP)));
            }
            case "video_type" -> {
                boolean dis = globalLocked || target == null || !canScreen(VideoPermissionAction.UPDATE_SCREEN);
                list.add(new MenuItem(Component.translatable("gui.videoplayer_immersiveviewing.2d"), !target.stereo3d, dis));
                list.add(new MenuItem(Component.translatable("gui.videoplayer_immersiveviewing.3d"), target.stereo3d, dis));
            }
            case "surface" -> {
                boolean dis = globalLocked || target == null || !canScreen(VideoPermissionAction.UPDATE_SCREEN);
                list.add(new MenuItem(Component.translatable("gui.videoplayer_immersiveviewing.flat"), target.surface != ScreenSurface.SPHERE_360, dis));
                list.add(new MenuItem(Component.translatable("gui.videoplayer_immersiveviewing.sphere"), target.surface == ScreenSurface.SPHERE_360, dis || !target.spherePreset));
            }
            case "fit" -> {
                list.add(new MenuItem(Component.translatable("gui.videoplayer_immersiveviewing.fit.stretch"), fitStretch(), false));
                list.add(new MenuItem(Component.translatable("gui.videoplayer_immersiveviewing.fit.auto"), !fitStretch(), false));
            }
            default -> {}
        }
        return list;
    }

    // ---------------------------------------------------------------- mouse

    private int[] popupBounds = null;
    private Component hoverTooltip = null;
    private int[] hoverTooltipPos = null;
    private String dragSliderId = "";

    @Override
    public boolean mouseMoved(double mx, double my) {
        return super.mouseMoved(mx, my);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (observingHold) return true;
        boolean mouseNearEdge = my <= TOP_BAR_H || my >= height - BOTTOM_BAR_H;
        if (button == 0 && mouseNearEdge && my <= TOP_BAR_H) {
            // Top bar clicks
            if (isInside((int) mx, (int) my, 8, 10, BTN, BTN)) {
                globalLocked = !globalLocked;
                openMenu = null;
                return true;
            }
            if (isInside((int) mx, (int) my, width - BTN - 8, 10, BTN, BTN)) {
                observingHold = true;
                openMenu = null;
                if (minecraft != null && minecraft.mouseHandler != null && !minecraft.mouseHandler.isMouseGrabbed()) {
                    minecraft.mouseHandler.grabMouse();
                }
                return true;
            }
            String label = target.name;
            int sw = Math.max(110, font.width(label) + 28);
            int sx = (width - sw) / 2;
            if (isInside((int) mx, (int) my, sx, 10, sw, BTN)) {
                openMenu = openMenu != null && openMenu.equals("switch") ? null : "switch";
                popupX = sx;
                popupY = 32;
                return true;
            }
        }
        // Popup click handling
        if (openMenu != null && popupBounds != null) {
            int x = popupBounds[0], y = popupBounds[1], w = popupBounds[2], h = popupBounds[3], itemH = popupBounds[4], n = popupBounds[5];
            if (isInside((int) mx, (int) my, x, y, w, h)) {
                int idx = (int) ((my - y - 3) / itemH);
                if (idx >= 0 && idx < n) {
                    onMenuClick(openMenu, idx);
                }
                return true;
            } else {
                openMenu = null;
            }
        }
        // Bottom bar clicks
        if (button == 0 && my >= height - BOTTOM_BAR_H) {
            int top = height - BOTTOM_BAR_H;
            // progress bar
            int px = 12, pw = width - 150, py = top + 10;
            if (inside(mx, my, px, py - 5, pw, 14) && canSeek(target.getScreen()) && !globalLocked) {
                dragProgress = Math.round(Mth.clamp((mx - px) / pw, 0f, 1f) * Math.max(0, totalProgress())) ;
                return true;
            }
            // sliders: compute positions by replaying layout order
            int rowY = top + 30;
            int bx = 12;
            int volW = 70, briW = 60;
            if (inside(mx, my, bx, rowY, volW, BTN)) { dragSliderId = Component.translatable("gui.videoplayer_immersiveviewing.volume").getString(); return true; }
            bx += volW + 6;
            if (inside(mx, my, bx, rowY, briW, BTN)) { dragSliderId = Component.translatable("gui.videoplayer_immersiveviewing.brightness").getString(); return true; }
            bx += briW + 6;
            String[] ids = {"quality", "danmaku", "danmaku_settings", "cc", "manage", "video_type", "surface", "fit", "audio"};
            for (String id : ids) {
                if (inside(mx, my, bx, rowY, BTN, BTN)) {
                    onIconClick(id);
                    return true;
                }
                bx += BTN + 4;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (observingHold) {
            observingHold = false;
            if (minecraft != null && minecraft.mouseHandler != null && minecraft.mouseHandler.isMouseGrabbed()) {
                minecraft.mouseHandler.releaseMouse();
            }
            return true;
        }
        if (dragProgress >= 0) {
            long p = (long) dragProgress * 1000L;
            ClientVideoScreen playback = target.getScreen();
            if (playback != null && canSeek(playback) && !globalLocked) {
                ClientPacketHandler.seek(playback, p);
            }
            dragProgress = -1;
            return true;
        }
        if (!dragSliderId.isEmpty()) {
            dragSliderId = "";
            ClientConfig.get().save();
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (observingHold) return true;
        int top = height - BOTTOM_BAR_H;
        int px = 12, pw = width - 150;
        if (dragProgress >= 0) {
            float r = Mth.clamp((float) ((mx - px) / pw), 0f, 1f);
            dragProgress = Math.round(r * totalProgress());
            previewProgress = (long) dragProgress * 1000L;
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    private long totalProgress() {
        ClientVideoScreen playback = target.getScreen();
        return playback != null && playback.player != null ? Math.max(1, playback.player.getTotalProgress()) : 1;
    }

    private boolean canSeek(ClientVideoScreen playback) {
        if (playback == null || playback.player == null) return false;
        if (!ClientPermissionCache.allowedOrUnknown(VideoPermissionAction.SEEK, playback)) return false;
        VideoInfo info = playback.currentPlaybackInfo();
        return info != null && info.seekable() && playback.player.canSetProgress() && playback.player.getTotalProgress() > 0;
    }

    private void onIconClick(String id) {
        ClientVideoScreen playback = target.getScreen();
        switch (id) {
            case "danmaku" -> {
                ClientDanmakuController.toggleGlobal();
                openMenu = null;
            }
            case "audio" -> {
                audioExclusive = !audioExclusive;
                ClientConfig.get().audioExclusive = audioExclusive;
                ClientConfig.get().save();
                if (audioExclusive) AudioExclusive.apply(target);
                else AudioExclusive.restore();
                openMenu = null;
            }
            case "danmaku_settings" -> {
                openMenu = openMenu != null && openMenu.equals("danmaku_settings") ? null : "danmaku_settings";
                if (openMenu != null) {
                    // Danmaku settings are handled by the regular vp GUI; open a lightweight toggle cycle for quick access
                    openMenu = null;
                    openDanmakuSettings();
                }
            }
            default -> {
                openMenu = openMenu != null && openMenu.equals(id) ? null : id;
                int top = height - BOTTOM_BAR_H;
                popupX = 12;
                popupY = top - 90;
            }
        }
    }

    private void openDanmakuSettings() {
        // Delegate to base mod's management screen for full danmaku settings
        try {
            com.github.squi2rel.vp.creation.VideoCreationEditor.instance().openConfigScreen(target);
        } catch (Throwable ignored) {
        }
    }

    private void onMenuClick(String id, int idx) {
        ClientVideoScreen playback = target.getScreen();
        switch (id) {
            case "switch" -> {
                List<ClientVideoScreen> screens = ScreenLookup.screensIn(area);
                if (idx < screens.size()) {
                    ClientVideoScreen next = screens.get(idx);
                    openMenu = null;
                    switchTarget(next, area);
                    return;
                }
            }
            case "fit" -> {
                ClientConfig.get().setFit(ClientConfig.key(currentServerKey(), target.area.dim, target.area.name, target.name), idx == 0);
                openMenu = null;
                return;
            }
            case "manage" -> {
                openMenu = null;
                if (idx == 0) {
                    if (target != null && canScreen(VideoPermissionAction.SYNC)) ClientPacketHandler.sync(target);
                } else if (idx == 1) {
                    if (!globalLocked && target != null && canScreen(VideoPermissionAction.VOTE_SKIP)) ClientPacketHandler.skip(target, false);
                } else if (idx == 2) {
                    if (!globalLocked && target != null && canScreen(VideoPermissionAction.FORCE_SKIP)) ClientPacketHandler.skip(target, true);
                }
                return;
            }
            case "video_type" -> {
                openMenu = null;
                if (!globalLocked && target != null && canScreen(VideoPermissionAction.UPDATE_SCREEN)) {
                    boolean want3d = idx == 1;
                    if (target.stereo3d != want3d) toggleStereo(target);
                }
                return;
            }
            case "surface" -> {
                openMenu = null;
                if (!globalLocked && target != null && canScreen(VideoPermissionAction.UPDATE_SCREEN)) {
                    boolean wantSphere = idx == 1;
                    if ((target.surface == ScreenSurface.SPHERE_360) != wantSphere && (wantSphere ? target.spherePreset : true)) toggleSurface(target);
                }
                return;
            }
            case "quality" -> {
                openMenu = null;
                if (idx == 0) openLocalQuality();
                else if (!globalLocked && target != null && canScreen(VideoPermissionAction.SET_METADATA)) openScreenQuality();
                return;
            }
            case "cc" -> {
                openMenu = null;
                if (playback != null) {
                    ClientSubtitleController sub = playback.subtitles();
                    if (idx == 0) sub.select("");
                    else if (sub.options().size() > idx - 1) sub.select(sub.options().get(idx - 1).key());
                }
                return;
            }
            default -> {}
        }
        openMenu = null;
    }

    // ---------------------------------------------------------------- base mod actions

    private void toggleStereo(ClientVideoScreen screen) {
        VideoScreen cfg = displayConfigFrom(screen);
        cfg.stereo3d = !screen.stereo3d;
        sendDisplayConfig(screen, cfg);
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

    private boolean isLockedRelevant(String id) {
        return false;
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
        return label(com.github.squi2rel.vp.provider.bilibili.BiliQuality.translationKey(q), com.github.squi2rel.vp.provider.bilibili.BiliQuality.fallbackLabel(q));
    }

    private String localYouTubeLabel() {
        int q = VideoPlayerClient.config == null ? com.github.squi2rel.vp.provider.youtube.YouTubeQuality.AUTO : com.github.squi2rel.vp.provider.youtube.YouTubeQuality.normalizeClient(VideoPlayerClient.config.youtubeQuality);
        return label(com.github.squi2rel.vp.provider.youtube.YouTubeQuality.translationKey(q), com.github.squi2rel.vp.provider.youtube.YouTubeQuality.fallbackLabel(q));
    }

    private String screenBiliLabel() {
        int q = com.github.squi2rel.vp.provider.bilibili.BiliQuality.normalizeScreenLimit(target.metadata.getInt(ScreenMetadata.KEY_BILIBILI_QUALITY, com.github.squi2rel.vp.provider.bilibili.BiliQuality.UNLIMITED));
        return label(com.github.squi2rel.vp.provider.bilibili.BiliQuality.translationKey(q), com.github.squi2rel.vp.provider.bilibili.BiliQuality.fallbackLabel(q));
    }

    private String screenYouTubeLabel() {
        int q = com.github.squi2rel.vp.provider.youtube.YouTubeQuality.normalizeScreenLimit(target.metadata.getInt(ScreenMetadata.KEY_YOUTUBE_QUALITY, com.github.squi2rel.vp.provider.youtube.YouTubeQuality.AUTO));
        return label(com.github.squi2rel.vp.provider.youtube.YouTubeQuality.translationKey(q), com.github.squi2rel.vp.provider.youtube.YouTubeQuality.fallbackLabel(q));
    }

    private static String label(String key, String fallback) {
        return Component.translatable(key).getString();
    }

    private void openLocalQuality() {
        // Cycle local quality among available options, then reload
        ClientVideoScreen playback = target.getScreen();
        if (playback == null) return;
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

    private void openScreenQuality() {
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

    // ---------------------------------------------------------------- drawing helpers

    private void drawObserveHint(GuiGraphics g) {
        int w = Math.max(160, width / 4), h = Math.round(w * 9f / 16f);
        int x = 12, y = 12;
        g.fill(x - 2, y - 2, x + w + 2, y + h + 2, 0xE0101520);
        g.renderOutline(x - 2, y - 2, w + 4, h + 4, PANEL_BORDER);
        int tex = CameraFovCompat.textureId();
        if (tex >= 0) {
            ScreenRenderer.drawGuiTexturedQuad(g, ScreenRenderer.textureIdentifier(tex), x, y, x + w, y + h, 0f, 1f, 0f, 1f, 0xFFFFFFFF);
        } else {
            g.drawString(font, Component.translatable("gui.videoplayer_immersiveviewing.observe").getString(), x + 4, y + 4, TEXT_DIM, true);
        }
        g.drawString(font, "（按住左键全屏）", x + 4, y + h - 12, TEXT_DIM, true);
    }

    boolean wantsObserve() {
        return observingHold || observeHover;
    }

    boolean isObservingHold() {
        return observingHold;
    }

    private void drawHoverTooltip(GuiGraphics g, int mouseX, int mouseY) {
        Component tip = hoverTooltip;
        hoverTooltip = null;
        if (tip == null) return;
        List<Component> lines = new ArrayList<>();
        lines.add(tip);
        g.renderTooltip(font, lines, mouseX + 10, mouseY - 8);
    }

    private static Component tooltipSimple(Component title, Component body, int mx, int my) {
        return body == null ? title.copy().withStyle(ChatFormatting.WHITE) : Component.literal("§e" + title.getString() + "\n§7" + body.getString());
    }

    private void drawButtonBox(GuiGraphics g, int x, int y, boolean hover, int fill) {
        g.fill(x, y, x + BTN, y + BTN, hover ? 0xFF2B3A55 : fill);
        g.renderOutline(x, y, BTN, BTN, hover ? ACCENT : PANEL_BORDER);
    }

    private void drawIconLock(GuiGraphics g, int x, int y, int color) {
        // Simple padlock: shackle + body
        int cx = x + BTN / 2;
        g.fill(cx - 3, y + 4, cx + 3, y + 8, color);
        g.fill(cx - 4, y + 8, cx + 4, y + 14, color);
        g.fill(cx - 1, y + 10, cx + 1, y + 12, 0xFF10151F);
    }

    private void drawIconEye(GuiGraphics g, int x, int y, int color) {
        int cx = x + BTN / 2, cy = y + BTN / 2;
        g.fill(cx - 5, cy - 1, cx + 5, cy + 1, color);
        g.fill(cx - 3, cy - 3, cx + 3, cy + 3, color);
        g.fill(cx - 1, cy - 1, cx + 1, cy + 1, 0xFF10151F);
    }

    private void drawIcon(GuiGraphics g, int x, int y, int icon, int color) {
        int cx = x + BTN / 2, cy = y + BTN / 2;
        switch (icon) {
            case 0 -> { // quality: bars
                g.fill(cx - 5, cy + 1, cx - 2, cy + 5, color);
                g.fill(cx - 1, cy - 2, cx + 2, cy + 5, color);
                g.fill(cx + 3, cy - 5, cx + 5, cy + 5, color);
            }
            case 1 -> { // danmaku: speech bubble
                g.fill(cx - 5, cy - 4, cx + 5, cy + 2, color);
                g.fill(cx - 3, cy + 2, cx, cy + 5, color);
                g.fill(cx - 3, cy - 1, cx + 3, cy, 0xFF10151F);
            }
            case 2 -> { // danmaku settings: gear-ish
                g.fill(cx - 3, cy - 3, cx + 3, cy + 3, color);
                g.fill(cx - 1, cy - 1, cx + 1, cy + 1, 0xFF10151F);
            }
            case 3 -> { // CC
                g.fill(cx - 5, cy - 3, cx + 5, cy + 3, color);
                g.drawString(font, "CC", cx - 5, cy - 3, 0xFF10151F, false);
            }
            case 4 -> { // manage: play triangle + lines
                g.fill(cx - 5, cy - 4, cx, cy, color);
                g.fill(cx - 5, cy, cx, cy + 4, color);
            }
            case 5 -> { // video type: 2D/3D boxes
                g.renderOutline(cx - 5, cy - 3, 5, 6, color);
                g.fill(cx + 1, cy - 3, cx + 5, cy + 3, color);
            }
            case 6 -> { // surface: globe
                g.renderOutline(cx - 4, cy - 4, 8, 8, color);
                g.fill(cx - 4, cy - 1, cx + 4, cy + 1, color);
            }
            case 7 -> { // fit
                g.renderOutline(cx - 5, cy - 4, 10, 8, color);
                g.fill(cx - 3, cy - 2, cx + 3, cy + 2, color);
            }
            case 8 -> { // audio exclusive: speaker
                g.fill(cx - 4, cy - 2, cx - 1, cy + 2, color);
                g.fill(cx - 1, cy - 4, cx + 2, cy + 4, color);
                g.fill(cx + 3, cy - 1, cx + 5, cy + 1, color);
            }
            default -> g.fill(cx - 2, cy - 2, cx + 2, cy + 2, color);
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

    private void showCursor() {
        if (minecraft == null) return;
        if (minecraft.mouseHandler != null && minecraft.mouseHandler.isMouseGrabbed()) {
            minecraft.mouseHandler.releaseMouse();
        }
    }

    private void hideCursor() {
        if (minecraft == null || cursorHidden) return;
        cursorHidden = true;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // no vanilla blur/background
    }

    @Override
    public void renderTransparentBackground(GuiGraphics g) {
        // none
    }

    private record MenuItem(Component label, boolean selected, boolean disabled) {}
}
