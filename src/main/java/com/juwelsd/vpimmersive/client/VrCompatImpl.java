package com.juwelsd.vpimmersive.client;

import com.juwelsd.vpimmersive.ImmersiveViewingMod;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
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
import org.vivecraft.client.VivecraftVRMod;
import org.vivecraft.client_vr.ClientDataHolderVR;
import org.vivecraft.client_vr.VRData;
import org.vivecraft.client_vr.VRState;
import org.vivecraft.client_vr.gameplay.VRPlayer;
import org.vivecraft.client_vr.gameplay.screenhandlers.GuiHandler;
import org.vivecraft.client_vr.provider.ControllerType;
import org.vivecraft.client_vr.provider.HandedKeyBinding;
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

    private static int dragHand = -1;
    private static Vec3 dragLastPos;
    private static boolean warnedMainTarget;
    private static boolean warnedWorldScreen;
    private static boolean stereoActive;
    private static java.lang.reflect.Field mainRenderTargetField;
    private static boolean warnedMainTargetField;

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
        try {
            ClientConfig cfg = ClientConfig.get();
            if (!cfg.vrFollow) {
                cfg.vrFollow = true;
                cfg.save();
            }
        } catch (Throwable ignored) {
        }
        fixedPos = null;
        fixedRot = null;
        fixedInitialized = false;
        lastFollowPos = null;
        lastFollowRot = null;
        dragHand = -1;
        dragLastPos = null;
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
        stereoActive = stereo3d;
        renderInto(mc, leftTarget, w, h, renderer, 0f, stereo3d ? 0.5f : 1f);
        if (stereo3d) {
            renderInto(mc, rightTarget, w, h, renderer, 0.5f, 1f);
        }
    }

    /** Minecraft.mainRenderTarget is private; Vanilla RenderType output states bind it via getMainRenderTarget(). */
    private static void setMainRenderTarget(Minecraft mc, RenderTarget target) {
        try {
            if (mainRenderTargetField == null) {
                java.lang.reflect.Field found = null;
                try {
                    found = Minecraft.class.getDeclaredField("mainRenderTarget");
                } catch (NoSuchFieldException ignored) {
                    for (java.lang.reflect.Field f : Minecraft.class.getDeclaredFields()) {
                        if (f.getType() == RenderTarget.class) {
                            found = f;
                            break;
                        }
                    }
                }
                if (found == null) throw new NoSuchFieldException("mainRenderTarget");
                found.setAccessible(true);
                mainRenderTargetField = found;
            }
            mainRenderTargetField.set(mc, target);
        } catch (Throwable t) {
            if (!warnedMainTargetField) {
                warnedMainTargetField = true;
                ImmersiveViewingMod.LOGGER.warn("Failed to swap Minecraft.mainRenderTarget for VR offscreen rendering", t);
            }
        }
    }

    private static void renderInto(Minecraft mc, TextureTarget target, int w, int h,
                                   VrBridge.MainRenderer renderer, float u1, float u2) {
        Matrix4f oldProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        RenderTarget oldMainTarget = mc.getMainRenderTarget();
        boolean pushed = false;
        try {
            // Vanilla RenderType output states bind Minecraft.mainRenderTarget during setup;
            // temporarily point it at our offscreen target, otherwise the GUI render types
            // re-bind Vivecraft's GUI framebuffer and this target stays cleared black.
            setMainRenderTarget(mc, target);
            target.bindWrite(true);
            target.setClearColor(0.0f, 0.0f, 0.0f, 1.0f);
            target.clear(Minecraft.ON_OSX);
            RenderSystem.getModelViewStack().pushMatrix();
            pushed = true;
            RenderSystem.getModelViewStack().identity();
            RenderSystem.getModelViewStack().translate(0.0f, 0.0f, -11000.0f);
            RenderSystem.applyModelViewMatrix();
            Matrix4f ortho = new Matrix4f().setOrtho(0.0f, (float) w, (float) h, 0.0f, 1000.0f, 21000.0f);
            RenderSystem.setProjectionMatrix(ortho, VertexSorting.ORTHOGRAPHIC_Z);
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                    GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                    GlStateManager.SourceFactor.ONE,
                    GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
            renderer.render(g, w, h, u1, u2);
            g.flush();
            mc.renderBuffers().bufferSource().endBatch();
        } catch (Throwable t) {
            if (!warnedMainTarget) {
                warnedMainTarget = true;
                ImmersiveViewingMod.LOGGER.warn("Failed to render VR floating video target", t);
            }
        } finally {
            try {
                if (pushed) {
                    RenderSystem.getModelViewStack().popMatrix();
                    RenderSystem.applyModelViewMatrix();
                }
                setMainRenderTarget(mc, oldMainTarget);
                RenderSystem.setProjectionMatrix(oldProjection, VertexSorting.ORTHOGRAPHIC_Z);
                // restore the GUI target bound by Vivecraft's GUI pass
                if (oldMainTarget != null) {
                    oldMainTarget.bindWrite(true);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static TextureTarget targetForPass(RenderPass pass) {
        if (leftTarget == null || rightTarget == null) return null;
        if (stereoActive && pass == RenderPass.RIGHT) return rightTarget;
        return leftTarget;
    }

    // ================================================================ world-space floating screen

    /** Orientation that makes a +Z-facing quad at {@code screen} face the player's head at {@code eye}. */
    private static Matrix4f faceRotation(Vec3 eye, Vec3 screen) {
        double lx = screen.x - eye.x;
        double ly = screen.y - eye.y;
        double lz = screen.z - eye.z;
        double len = Math.sqrt(lx * lx + ly * ly + lz * lz);
        if (len < 1.0e-5) return new Matrix4f();
        float pitch = (float) Math.asin(Mth.clamp(ly / len, -1.0, 1.0));
        float yaw = (float) (Math.PI + Math.atan2(lx, lz));
        return new Matrix4f().rotationY(yaw).rotateX(pitch);
    }

    private static void computeFollowTransform(VRData data, Vec3[] posOut, Matrix4f[] rotOut) {
        Vec3 hp = data.hmd.getPosition();
        Vector3f dir = new Vector3f(data.hmd.getDirection());
        float len = Math.max(1.0e-4f, dir.length());
        dir.div(len);
        double dist = Math.max(0.5, ClientConfig.get().vrDistance) * data.worldScale;
        Vec3 pos = new Vec3(hp.x + dir.x * dist, hp.y + dir.y * dist, hp.z + dir.z * dist);
        posOut[0] = pos;
        rotOut[0] = faceRotation(hp, pos);
    }

    private static void captureFixedFrom(VRData data) {
        Vec3[] p = new Vec3[1];
        Matrix4f[] r = new Matrix4f[1];
        computeFollowTransform(data, p, r);
        fixedPos = p[0];
        fixedRot = r[0];
        fixedInitialized = true;
        dragHand = -1;
        dragLastPos = null;
    }

    private static void resolveTransform(VRData data, Vec3[] posOut, Matrix4f[] rotOut) {
        ClientConfig cfg = ClientConfig.get();
        if (cfg.vrFollow) {
            computeFollowTransform(data, posOut, rotOut);
            return;
        }
        if (!fixedInitialized || fixedPos == null || fixedRot == null) {
            captureFixedFrom(data);
        }
        posOut[0] = fixedPos;
        rotOut[0] = fixedRot;
    }

    static void onFollowChanged(boolean follow) {
        if (follow) {
            fixedInitialized = false;
            dragHand = -1;
            dragLastPos = null;
        } else {
            captureFixed();
        }
    }

    static void captureFixed() {
        try {
            ClientDataHolderVR dh = ClientDataHolderVR.getInstance();
            if (dh == null || dh.vrPlayer == null || dh.vrPlayer.vrdata_world_render == null) return;
            captureFixedFrom(dh.vrPlayer.vrdata_world_render);
        } catch (Throwable ignored) {
        }
    }

    /** While not following, holding either controller's grip moves the fixed screen; it keeps facing the player while moved. */
    static void updateGripDrag() {
        if (!isVrActive()) return;
        ClientDataHolderVR dh = ClientDataHolderVR.getInstance();
        if (dh == null || dh.vrPlayer == null) return;
        VRData data = dh.vrPlayer.vrdata_world_render;
        if (data == null) return;
        ClientConfig cfg = ClientConfig.get();
        if (cfg.vrFollow) {
            dragHand = -1;
            dragLastPos = null;
            return;
        }
        if (!fixedInitialized || fixedPos == null || fixedRot == null) return;
        ImmersiveScreenScreen active = ClientState.activeScreen();
        boolean screenHidden = active != null && active.isFloatingScreenHidden();
        // While a Screen is open Vivecraft activates the GUI action set: by default the left
        // controller grip is bound to guiShift and the right controller grip to guiMiddleClick.
        HandedKeyBinding climbGrab = VivecraftVRMod.INSTANCE.keyClimbeyGrab;
        boolean leftDown = GuiHandler.KEY_SHIFT.isDown() || climbGrab.isDown(ControllerType.LEFT);
        boolean rightDown = GuiHandler.KEY_MIDDLE_CLICK.isDown() || climbGrab.isDown(ControllerType.RIGHT);
        if (dragHand >= 0) {
            boolean stillDown = dragHand == MCVR.LEFT_CONTROLLER ? leftDown : rightDown;
            if (!stillDown) {
                // Keep the last facing rotation when released.
                dragHand = -1;
                dragLastPos = null;
                return;
            }
            applyDrag(data, dragHand);
            return;
        }
        if (screenHidden || (!leftDown && !rightDown)) return;
        dragHand = leftDown ? MCVR.LEFT_CONTROLLER : MCVR.RIGHT_CONTROLLER;
        dragLastPos = RenderHelper.getControllerRenderPos(dragHand);
        fixedRot = faceRotation(data.hmd.getPosition(), fixedPos);
        applyDrag(data, dragHand);
    }

    private static void applyDrag(VRData data, int hand) {
        Vec3 cur = RenderHelper.getControllerRenderPos(hand);
        if (dragLastPos != null) {
            Vec3 delta = cur.subtract(dragLastPos);
            if (delta.lengthSqr() > 1.0e-10) {
                Vec3 moved = fixedPos.add(delta);
                Vec3 hmd = data.hmd.getPosition();
                Vec3 fromHead = moved.subtract(hmd);
                double dist = fromHead.length();
                double minDist = 0.5;
                if (dist < minDist && dist > 1.0e-5) {
                    moved = hmd.add(fromHead.scale(minDist / dist));
                }
                fixedPos = moved;
            }
        }
        dragLastPos = cur;
        fixedRot = faceRotation(data.hmd.getPosition(), fixedPos);
    }

    /** Called on RenderLevelStageEvent.AFTER_PARTICLES for every VR eye pass. */
    static void renderWorldScreen(RenderLevelStageEvent event) {
        if (!isVrActive()) return;
        ImmersiveScreenScreen active = ClientState.activeScreen();
        if (active == null || active.isFloatingScreenHidden()) return;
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
            tex.bindRead();
            RenderHelper.drawSizedQuadFullbright(16f, 9f, 1.5f, new float[]{1f, 1f, 1f, 1f}, mat,
                    GameRenderer::getRendertypeEntityTranslucentShader);
        } catch (Throwable t) {
            if (!warnedWorldScreen) {
                warnedWorldScreen = true;
                ImmersiveViewingMod.LOGGER.warn("Failed to render VR floating video screen", t);
            }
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
