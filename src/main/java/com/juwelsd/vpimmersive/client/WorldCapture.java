package com.juwelsd.vpimmersive.client;

import com.github.squi2rel.vp.ScreenRenderer;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Copies the main render target's current world frame into a small offscreen target so the
 * temporary-observe mini window can display the player's view without capturing HUD/video.
 */
final class WorldCapture {
    private static final int GL_READ_FRAMEBUFFER = 36008;
    private static final int GL_DRAW_FRAMEBUFFER = 36009;
    private static final int GL_FRAMEBUFFER = 36160;
    private static final int GL_COLOR_BUFFER_BIT = 16384;
    private static final int GL_LINEAR = 9728;

    private static RenderTarget captured;

    private WorldCapture() {}

    private static void ensure(int w, int h) {
        w = Math.max(16, w);
        h = Math.max(16, h);
        if (captured == null) {
            captured = new TextureTarget(w, h, false, false);
        } else if (captured.width != w || captured.height != h) {
            captured.resize(w, h, false);
        }
    }

    /** Blit the current main framebuffer (world frame) into the capture target. */
    static void captureMain(Minecraft mc, int w, int h) {
        try {
            RenderTarget main = mc.getMainRenderTarget();
            if (main == null) return;
            ensure(w, h);
            int prevFbo = GlStateManager.getBoundFramebuffer();
            GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, main.frameBufferId);
            GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, captured.frameBufferId);
            GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height,
                    0, 0, captured.width, captured.height, GL_COLOR_BUFFER_BIT, GL_LINEAR);
            GlStateManager._glBindFramebuffer(GL_FRAMEBUFFER, prevFbo);
        } catch (Throwable ignored) {
        }
    }

    static int textureId() {
        return captured == null ? -1 : captured.getColorTextureId();
    }

    /** Draw captured world; framebuffer textures are bottom-up so flip V. */
    static void drawFlipped(GuiGraphics g, int x, int y, int w, int h) {
        int id = textureId();
        if (id < 0) return;
        ScreenRenderer.drawGuiTexturedQuad(g,
                ScreenRenderer.textureIdentifier(id),
                x, y, x + w, y + h,
                0f, 1f, 1f, 0f, 0xFFFFFFFF);
    }
}
