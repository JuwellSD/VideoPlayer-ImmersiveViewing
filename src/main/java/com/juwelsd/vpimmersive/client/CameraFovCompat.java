package com.juwelsd.vpimmersive.client;

import com.github.squi2rel.vp.CameraRenderer;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Renders the local player's world view (no HUD) into an offscreen target for temporary observation.
 * Uses VideoPlayer's CameraRenderer.renderWorld (first-person camera of the local player).
 */
final class CameraFovCompat {
    private static RenderTarget observed;
    private static int targetW = 320;
    private static int targetH = 180;

    private CameraFovCompat() {}

    static void ensure(int w, int h) {
        w = Math.max(16, w);
        h = Math.max(16, h);
        if (observed == null) {
            observed = new TextureTarget(w, h, true, Minecraft.ON_OSX);
            targetW = w;
            targetH = h;
        } else if (observed.width != w || observed.height != h) {
            observed.resize(w, h, Minecraft.ON_OSX);
            targetW = w;
            targetH = h;
        }
    }

    static RenderTarget target() {
        return observed;
    }

    static int textureId() {
        return observed == null ? -1 : observed.getColorTextureId();
    }

    /** Capture the local player's view into the offscreen target. Returns false when unavailable. */
    static boolean capture(Minecraft mc, int w, int h) {
        if (mc.player == null || mc.level == null) return false;
        ensure(w, h);
        if (observed == null) return false;
        try {
            int fov = 70;
            if (mc.options != null && mc.options.fov() != null) {
                Object v = mc.options.fov().get();
                if (v instanceof Integer i) fov = i;
            }
            CameraRenderer.renderWorld(mc.player, observed, fov);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Draw the captured world texture as a full-screen quad (unflipped, GUI space). */
    static void drawFullscreen(GuiGraphics g, int width, int height) {
        if (observed == null) return;
        com.github.squi2rel.vp.ScreenRenderer.drawGuiTexturedQuad(g,
                com.github.squi2rel.vp.ScreenRenderer.textureIdentifier(observed.getColorTextureId()),
                0, 0, width, height, 0f, 1f, 0f, 1f, 0xFFFFFFFF);
    }
}
