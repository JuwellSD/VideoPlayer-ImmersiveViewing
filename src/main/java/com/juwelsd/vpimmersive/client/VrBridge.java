package com.juwelsd.vpimmersive.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Non-Vivecraft-facing facade. All Vivecraft classes live in {@link VrCompatImpl}, which is only
 * class-loaded when the Vivecraft mod is installed, so the addon still runs without it.
 */
public final class VrBridge {
    private VrBridge() {}

    /** Callback to draw one eye's frame into a VR offscreen target (u1..u2 selects the eye half of the video). */
    public interface MainRenderer {
        void render(GuiGraphics g, int w, int h, float u1, float u2);
    }

    private static Boolean loaded;

    private static boolean available() {
        if (loaded == null) {
            try {
                loaded = ModList.get().isLoaded("vivecraft");
            } catch (Throwable t) {
                loaded = false;
            }
        }
        return loaded;
    }

    public static boolean isVrActive() {
        if (!available()) return false;
        try {
            return VrCompatImpl.isVrActive();
        } catch (Throwable t) {
            return false;
        }
    }

    public static void enter() {
        if (!available()) return;
        try {
            VrCompatImpl.enter();
        } catch (Throwable ignored) {
        }
    }

    public static void exit() {
        if (!available()) return;
        try {
            VrCompatImpl.exit();
        } catch (Throwable ignored) {
        }
    }

    public static void updateHandPanel() {
        if (!available()) return;
        try {
            VrCompatImpl.updateHandPanel();
        } catch (Throwable ignored) {
        }
    }

    public static void renderMainTargets(Minecraft mc, int w, int h, boolean stereo3d, MainRenderer renderer) {
        if (!available()) return;
        try {
            VrCompatImpl.renderMainTargets(mc, w, h, stereo3d, renderer);
        } catch (Throwable ignored) {
        }
    }

    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (!available()) return;
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        try {
            VrCompatImpl.renderWorldScreen(event);
        } catch (Throwable ignored) {
        }
    }

    public static void onFollowChanged(boolean follow) {
        if (!available()) return;
        try {
            VrCompatImpl.onFollowChanged(follow);
        } catch (Throwable ignored) {
        }
    }

    public static void captureFixed() {
        if (!available()) return;
        try {
            VrCompatImpl.captureFixed();
        } catch (Throwable ignored) {
        }
    }

    public static void updateGripDrag() {
        if (!available()) return;
        try {
            VrCompatImpl.updateGripDrag();
        } catch (Throwable ignored) {
        }
    }
}
