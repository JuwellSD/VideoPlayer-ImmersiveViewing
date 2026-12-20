package com.juwelsd.vpimmersive.client;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11C;
import org.vivecraft.api.client.VRClientAPI;
import org.vivecraft.api.client.data.RenderPass;
import org.vivecraft.client_vr.ClientDataHolderVR;
import org.vivecraft.client_vr.VRData;
import org.vivecraft.client_vr.VRState;
import org.vivecraft.client_vr.gameplay.VRPlayer;
import org.vivecraft.client_vr.gameplay.screenhandlers.GuiHandler;
import org.vivecraft.client_vr.provider.MCVR;
import org.vivecraft.client_vr.render.helpers.RenderHelper;

/**
 * Vivecraft (1.21.1 NeoForge) integration: a floating stereo video screen rendered in world
 * space per eye, and the regular UI Screen attached to the off-hand controller as a clickable
 * hand panel via Vivecraft's own floating-GUI pointer system.
 */
final class VrCompatImpl {
    private static final Minecraft MC = Minecraft.getInstance();

    private static TextureTarget leftTarget;
    private static TextureTarget rightTarget;
    private static int targetW, targetH;

    private static boolean savedForceGui;
    private static boolean savedForceGuiSet;

    private static Vec3 fixedPos;
    private static Matrix4f fixedRot;
    private static boolean fixedInitialized;
    private static Vec3 lastFollowPos;
    private static Matrix4f lastFollowRot;

    private VrCompatImpl() {}

    static boolean isVrActive() {
        return VRState.VR_RUNNING && VRClientAPI.instance().isVRActive();
    }

    static void enter() {
        try {
            ClientDataHolderVR dh = ClientDataHolderVR.getInstance();
            if (dh != null && dh.vrSettings != null && !savedForceGuiSet) {
                savedForceGui = dh.vrSettings.forceGuiToHUD;
                savedForceGuiSet = true;
                dh.vrSettings.forceGuiToHUD = false;
            }
        } catch (Throwable ignored) {
        }
        fixedPos = null;
        fixedRot = null;
        fixedInitialized = false;
        lastFollowPos = null;
        lastFollowRot = null;
    }

    static void exit() {
        try {
            ClientDataHolderVR dh = ClientDataHolderVR.getInstance();
            if (savedForceGuiSet && dh != null && dh.vrSettings != null) {
                dh.vrSettings.forceGuiToHUD = savedForceGui;
            }
        } catch (Throwable ignored) {
        }
        savedForceGuiSet = false;
        fixedPos = null;
        fixedRot = null;
        fixedInitialized = false;
    }

    /** Attach the UI Screen to the left/off-hand controller, facing the headset. */
    static void updateHandPanel() {
        if (!isVrActive()) return;
        ClientDataHolderVR dh = ClientDataHolderVR.getInstance();
        if (dh == null || dh.vrPlayer == null) return;
        VRData room = dh.vrPlayer.vrdata_room_pre;
        if (room == null) return;
        try {
            Vector3f ctrl = new Vector3f(room.getController(MCVR.LEFT_CONTROLLER).getPositionF());
            Vector3f hmd = new Vector3f(room.hmd.getPositionF());
            Vector3f towardHead = hmd.sub(ctrl, new Vector3f());
            if (towardHead.lengthSquared() < 1.0e-5f) {
                towardHead.set(0.0f, 0.25f, 0.25f);
            }
            towardHead.normalize().mul(0.16f);
            Vector3f panel = new Vector3f(ctrl).add(towardHead).add(0.0f, 0.04f, 0.0f);
            Vector3f look = panel.sub(hmd, new Vector3f());
            float len = Math.max(1.0e-4f, look.length());
            float pitch = (float) Math.asin(Mth.clamp(look.y / len, -1.0f, 1.0f));
            float yaw = (float) (Math.PI + Math.atan2(look.x, look.z));
            GuiHandler.GUI_POS_ROOM = panel;
            GuiHandler.GUI_ROTATION_ROOM = new Matrix4f().rotationY(yaw).rotateX(pitch);
            GuiHandler.GUI_SCALE = 0.55f;
        } catch (Throwable ignored) {
        }
    }

    // ================================================================ main video offscreen targets

    private static void ensureTargets(int w, int h) {
        w = Math.max(320, w);
        h = Math.max(180, h);
        if (leftTarget == null) {
            leftTarget = new TextureTarget(w, h, false, false);
        } else if (leftTarget.width != w || leftTarget.height != h) {
            leftTarget.resize(w, h, false);
        }
        if (rightTarget == null) {
            rightTarget = new TextureTarget(w, h, false, false);
        } else if (rightTarget.width != w || rightTarget.height != h) {
            rightTarget.resize(w, h, false);
        }
        targetW = w;
        targetH = h;
    }

    static void renderMainTargets(Minecraft mc, int w, int h, boolean stereo3d, VrBridge.MainRenderer renderer) {
        if (!isVrActive() || mc == null || w <= 0 || h <= 0) return;
        int guiScale = Math.max(1, (int) mc.getWindow().getGuiScale());
        ensureTargets(w * guiScale, h * guiScale);
        renderInto(mc, leftTarget, w, h, renderer, 0f, stereo3d ? 0.5f : 1f);
        if (stereo3d) {
            renderInto(mc, rightTarget, w, h, renderer, 0.5f, 1f);
        }
    }

    private static void renderInto(Minecraft mc, TextureTarget target, int w, int h,
                                   VrBridge.MainRenderer renderer, float u1, float u2) {
        Matrix4f oldProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        try {
            target.bindWrite(true);
            target.clear(Minecraft.ON_OSX);
            RenderSystem.getModelViewStack().pushMatrix();
            RenderSystem.getModelViewStack().identity();
            RenderSystem.getModelViewStack().translate(0.0f, 0.0f, -11000.0f);
            RenderSystem.applyModelViewMatrix();
            Matrix4f ortho = new Matrix4f().setOrtho(0.0f, (float) w, (float) h, 0.0f, 1000.0f, 21000.0f);
            RenderSystem.setProjectionMatrix(ortho, VertexSorting.ORTHOGRAPHIC_Z);
            GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
            renderer.render(g, w, h, u1, u2);
            g.flush();
            mc.renderBuffers().bufferSource().endBatch();
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.applyModelViewMatrix();
        } catch (Throwable ignored) {
        } finally {
            try {
                RenderSystem.setProjectionMatrix(oldProjection, VertexSorting.ORTHOGRAPHIC_Z);
                // restore the GUI target bound by Vivecraft's GUI pass
                if (mc.getMainRenderTarget() != null) {
                    mc.getMainRenderTarget().bindWrite(true);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static TextureTarget targetForPass(RenderPass pass) {
        if (leftTarget == null || rightTarget == null) return null;
        if (pass == RenderPass.RIGHT) return rightTarget;
        return leftTarget;
    }

    // ================================================================ world-space floating screen

    private static void computeFollowTransform(VRData data, Vec3[] posOut, Matrix4f[] rotOut) {
        Vec3 hp = data.hmd.getPosition();
        Vector3f dir = new Vector3f(data.hmd.getDirection());
        float len = Math.max(1.0e-4f, dir.length());
        dir.div(len);
        double dist = Math.max(0.5, ClientConfig.get().vrDistance) * data.worldScale;
        Vec3 pos = new Vec3(hp.x + dir.x * dist, hp.y + dir.y * dist, hp.z + dir.z * dist);
        float pitch = (float) Math.asin(Mth.clamp(dir.y, -1.0f, 1.0f));
        float yaw = (float) (Math.PI + Math.atan2(dir.x, dir.z));
        Matrix4f rot = new Matrix4f().rotationY(yaw).rotateX(pitch);
        posOut[0] = pos;
        rotOut[0] = rot;
    }

    private static void resolveTransform(VRData data, Vec3[] posOut, Matrix4f[] rotOut) {
        ClientConfig cfg = ClientConfig.get();
        Vec3 fPos = lastFollowPos;
        Matrix4f fRot = lastFollowRot;
        // Keep the follow transform fresh for a potential stop-follow click.
        Vec3[] curPos = new Vec3[1];
        Matrix4f[] curRot = new Matrix4f[1];
        computeFollowTransform(data, curPos, curRot);
        lastFollowPos = curPos[0];
        lastFollowRot = curRot[0];
        fPos = lastFollowPos;
        fRot = lastFollowRot;
        if (cfg.vrFollow) {
            posOut[0] = fPos;
            rotOut[0] = fRot;
        } else {
            if (!fixedInitialized || fixedPos == null || fixedRot == null) {
                fixedPos = fPos;
                fixedRot = new Matrix4f(fRot);
                fixedInitialized = true;
            }
            posOut[0] = fixedPos;
            rotOut[0] = fixedRot;
        }
    }

    static void onFollowChanged(boolean follow) {
        if (follow) {
            fixedInitialized = false;
        } else {
            captureFixed();
        }
    }

    static void captureFixed() {
        try {
            ClientDataHolderVR dh = ClientDataHolderVR.getInstance();
            if (dh == null || dh.vrPlayer == null || dh.vrPlayer.vrdata_world_render == null) return;
            if (lastFollowPos == null || lastFollowRot == null) {
                Vec3[] p = new Vec3[1];
                Matrix4f[] r = new Matrix4f[1];
                computeFollowTransform(dh.vrPlayer.vrdata_world_render, p, r);
                lastFollowPos = p[0];
                lastFollowRot = r[0];
            }
            fixedPos = lastFollowPos;
            fixedRot = new Matrix4f(lastFollowRot);
            fixedInitialized = true;
        } catch (Throwable ignored) {
        }
    }

    /** Called on RenderLevelStageEvent.AFTER_PARTICLES for every VR eye pass. */
    static void renderWorldScreen(RenderLevelStageEvent event) {
        if (!isVrActive()) return;
        ImmersiveScreenScreen active = ClientState.activeScreen();
        if (active == null) return;
        ClientDataHolderVR dh = ClientDataHolderVR.getInstance();
        if (dh == null || dh.vrPlayer == null) return;
        RenderPass pass = dh.currentPass;
        if (pass == null || pass == RenderPass.GUI || pass == RenderPass.VANILLA
                || pass == RenderPass.MIRROR || pass == RenderPass.CAMERA) {
            return;
        }
        VRData data = dh.vrPlayer.vrdata_world_render;
        if (data == null) return;
        TextureTarget tex = targetForPass(pass);
        if (tex == null) return;
        float oldFogStart = Float.NaN;
        try {
            Vec3[] pos = new Vec3[1];
            Matrix4f[] rot = new Matrix4f[1];
            resolveTransform(data, pos, rot);
            Vec3 eye = data.getEye(pass).getPosition();
            Matrix4f mat = new Matrix4f();
            mat.translate((float) (pos[0].x - eye.x), (float) (pos[0].y - eye.y), (float) (pos[0].z - eye.z));
            mat.mul(rot[0]);
            float scale = (float) (Math.max(0.2, ClientConfig.get().vrSize) * data.worldScale);
            mat.scale(scale, scale, scale);

            RenderSystem.setShaderTexture(0, tex.getColorTextureId());
            oldFogStart = RenderSystem.getShaderFogStart();
            RenderSystem.setShaderFogStart(Float.MAX_VALUE);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableCull();
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11C.GL_ALWAYS);
            RenderSystem.depthMask(true);
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            RenderHelper.drawSizedQuadFullbright(16f, 9f, 1.5f, new float[]{1f, 1f, 1f, 1f}, mat,
                    GameRenderer::getRendertypeEntityTranslucentShader);
        } catch (Throwable ignored) {
        } finally {
            if (!Float.isNaN(oldFogStart)) RenderSystem.setShaderFogStart(oldFogStart);
            RenderSystem.depthFunc(GL11C.GL_LEQUAL);
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        }
    }
}
