package com.juwelsd.vpimmersive.client;

import com.github.squi2rel.vp.VideoPlayerClient;
import com.github.squi2rel.vp.video.ClientVideoScreen;
import com.juwelsd.vpimmersive.ImmersiveViewingMod;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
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
import org.vivecraft.common.utils.MathUtils;

/**
 * Vivecraft (1.21.1 NeoForge) integration: a floating stereo video screen rendered in world
 * space per eye, and the regular UI Screen attached to the off-hand controller as a clickable
 * hand panel via Vivecraft's own floating-GUI pointer system.
 */
final class VrCompatImpl {
    private static final Minecraft MC = Minecraft.getInstance();

    private static boolean savedForceGui;
    private static boolean savedForceGuiSet;

    private static Vec3 fixedPos;
    private static Matrix4f fixedRot;
    private static boolean fixedInitialized;
    private static Vec3 lastFollowPos;
    private static Matrix4f lastFollowRot;

    private static int dragHand = -1;
    private static Vec3 dragStartCtrlPos;
    private static Matrix4f dragStartCtrlRot;
    private static Vec3 dragStartScreenPos;
    private static Matrix4f dragStartScreenRot;
    private static boolean warnedWorldScreen;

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
                // Let Vivecraft place the hand UI exactly like its own HUD (follows vrHudLockMode:
                // wrist/arm, hand, head, plus hudDistance/hudScale/vrHudWristOffset and reverseHands).
                dh.vrSettings.forceGuiToHUD = true;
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
        clearDrag();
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
        clearDrag();
    }

    /** Keep Vivecraft's HUD placement active while the immersive screen is open. */
    static void updateHandPanel() {
        if (!isVrActive()) return;
        try {
            ClientDataHolderVR dh = ClientDataHolderVR.getInstance();
            if (dh != null && dh.vrSettings != null) {
                dh.vrSettings.forceGuiToHUD = true;
            }
        } catch (Throwable ignored) {
        }
    }

    // ================================================================ world-space floating screen

    /** World-upright (yaw-only) orientation: zero roll/pitch relative to the game world. */
    private static Matrix4f worldUprightRotation(Vec3 eye, Vec3 screen) {
        double lx = screen.x - eye.x;
        double lz = screen.z - eye.z;
        if (lx * lx + lz * lz < 1.0e-8) return new Matrix4f().rotationY((float) Math.PI);
        float yaw = (float) (Math.PI + Math.atan2(lx, lz));
        return new Matrix4f().rotationY(yaw);
    }

    /** Headset pose rotation in world space: screen stays upright relative to the player's view. */
    private static Matrix4f headRotation(VRData data) {
        return new Matrix4f(data.hmd.getMatrix());
    }

    private static void computeFollowTransform(VRData data, Vec3[] posOut, Matrix4f[] rotOut) {
        Vec3 hp = data.hmd.getPosition();
        Vector3f dir = new Vector3f(data.hmd.getDirection());
        float len = Math.max(1.0e-4f, dir.length());
        dir.div(len);
        double dist = Math.max(0.5, ClientConfig.get().vrDistance) * data.worldScale;
        Vec3 pos = new Vec3(hp.x + dir.x * dist, hp.y + dir.y * dist, hp.z + dir.z * dist);
        posOut[0] = pos;
        rotOut[0] = headRotation(data);
    }

    private static void captureFixedFrom(VRData data) {
        Vec3[] p = new Vec3[1];
        Matrix4f[] r = new Matrix4f[1];
        computeFollowTransform(data, p, r);
        fixedPos = p[0];
        fixedRot = r[0];
        fixedInitialized = true;
        clearDrag();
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
            clearDrag();
        } else {
            captureFixed();
        }
    }

    /** In fixed mode, dragging the distance slider pushes/pulls the screen along its current direction. */
    static void syncFixedDistance() {
        try {
            if (ClientConfig.get().vrFollow) return;
            if (!fixedInitialized || fixedPos == null) return;
            ClientDataHolderVR dh = ClientDataHolderVR.getInstance();
            if (dh == null || dh.vrPlayer == null || dh.vrPlayer.vrdata_world_render == null) return;
            VRData data = dh.vrPlayer.vrdata_world_render;
            Vec3 hmd = data.hmd.getPosition();
            Vec3 dir = fixedPos.subtract(hmd);
            double len = dir.length();
            if (len < 1.0e-5) return;
            double dist = Math.max(0.5, ClientConfig.get().vrDistance) * data.worldScale;
            fixedPos = hmd.add(dir.scale(dist / len));
        } catch (Throwable ignored) {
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

    /** Snap the screen back in front of the player at the current distance/size, aligned with the player's view. */
    static void resetAngle() {
        try {
            ClientConfig cfg = ClientConfig.get();
            if (cfg.vrFollow) {
                cfg.vrFollow = false;
                cfg.save();
            }
            captureFixed();
        } catch (Throwable ignored) {
        }
    }

    /** Keep the screen's position/distance but remove tilt/roll so it is upright relative to the world. */
    static void uprightScreen() {
        try {
            ClientDataHolderVR dh = ClientDataHolderVR.getInstance();
            if (dh == null || dh.vrPlayer == null || dh.vrPlayer.vrdata_world_render == null) return;
            VRData data = dh.vrPlayer.vrdata_world_render;
            ClientConfig cfg = ClientConfig.get();
            Vec3 pos;
            if (!cfg.vrFollow && fixedInitialized && fixedPos != null) {
                pos = fixedPos;
            } else {
                Vec3 hp = data.hmd.getPosition();
                Vector3f dir = new Vector3f(data.hmd.getDirection());
                float len = Math.max(1.0e-4f, dir.length());
                dir.div(len);
                double dist = Math.max(0.5, cfg.vrDistance) * data.worldScale;
                pos = new Vec3(hp.x + dir.x * dist, hp.y + dir.y * dist, hp.z + dir.z * dist);
            }
            fixedPos = pos;
            fixedRot = worldUprightRotation(data.hmd.getPosition(), pos);
            fixedInitialized = true;
            clearDrag();
            if (cfg.vrFollow) {
                cfg.vrFollow = false;
                cfg.save();
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * While not following, holding either controller's grip makes the fixed screen a rigid
     * child of that controller: the screen keeps the same offset from the controller it had
     * when grabbed and copies the controller's full position + rotation deltas 1:1 (including
     * roll/pitch), so it never flips when pulled closer and no longer faces the player.
     */
    static void updateGripDrag() {
        if (!isVrActive()) return;
        ClientDataHolderVR dh = ClientDataHolderVR.getInstance();
        if (dh == null || dh.vrPlayer == null) return;
        VRData data = dh.vrPlayer.vrdata_world_render;
        if (data == null) return;
        ClientConfig cfg = ClientConfig.get();
        if (cfg.vrFollow) {
            clearDrag();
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
                // Keep the rigidly reached pose when released.
                clearDrag();
                return;
            }
            applyRigidGrip(data, dragHand);
            return;
        }
        if (screenHidden || (!leftDown && !rightDown)) return;
        dragHand = leftDown ? MCVR.LEFT_CONTROLLER : MCVR.RIGHT_CONTROLLER;
        VRData.VRDevicePose pose = data.getController(dragHand);
        dragStartCtrlPos = pose.getPosition();
        dragStartCtrlRot = rotationOf(pose.getMatrix());
        dragStartScreenPos = fixedPos;
        dragStartScreenRot = new Matrix4f(fixedRot);
    }

    private static void clearDrag() {
        dragHand = -1;
        dragStartCtrlPos = null;
        dragStartCtrlRot = null;
        dragStartScreenPos = null;
        dragStartScreenRot = null;
    }

    private static Matrix4f rotationOf(Matrix4f m) {
        return new Matrix4f().set3x3(m);
    }

    private static void applyRigidGrip(VRData data, int hand) {
        if (dragStartCtrlPos == null || dragStartCtrlRot == null
                || dragStartScreenPos == null || dragStartScreenRot == null) return;
        VRData.VRDevicePose pose = data.getController(hand);
        Vec3 curCtrlPos = pose.getPosition();
        Matrix4f curCtrlRot = rotationOf(pose.getMatrix());
        Matrix4f deltaRot = new Matrix4f(curCtrlRot).mul(new Matrix4f(dragStartCtrlRot).invert());
        Vector3f offset = new Vector3f(
                (float) (dragStartScreenPos.x - dragStartCtrlPos.x),
                (float) (dragStartScreenPos.y - dragStartCtrlPos.y),
                (float) (dragStartScreenPos.z - dragStartCtrlPos.z));
        deltaRot.transformDirection(offset);
        fixedPos = curCtrlPos.add(offset.x, offset.y, offset.z);
        fixedRot = new Matrix4f(deltaRot).mul(dragStartScreenRot);
    }

    /**
     * Left-thumbstick movement for use while the immersive Screen owns the GUI (Vivecraft skips
     * its normal stick polling whenever a Screen is open). Returns {forward, left} or null.
     */
    static float[] sampleMove() {
        try {
            if (!isVrActive()) return null;
            ClientDataHolderVR dh = ClientDataHolderVR.getInstance();
            if (dh == null || dh.vr == null || dh.vrSettings == null) return null;
            var action = dh.vr.getInputAction(VivecraftVRMod.INSTANCE.keyFreeMoveStrafe);
            if (action == null) return null;
            ControllerType prev = action.getCurrentHand();
            action.setCurrentHand(ControllerType.LEFT);
            var axis = action.getAxis2D(false);
            if (prev != null) action.setCurrentHand(prev);
            float x = MathUtils.applyDeadzone(axis.x(), 0.05f);
            float y = MathUtils.applyDeadzone(axis.y(), 0.05f);
            if (!dh.vrSettings.analogMovement) {
                var digital = MathUtils.toDigital(new org.joml.Vector2f(x, y), dh.vrSettings.digitalMovementDeadzone);
                x = digital.x;
                y = digital.y;
            }
            return new float[]{y, -x};
        } catch (Throwable t) {
            return null;
        }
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
        ClientVideoScreen screen = active.target();
        if (screen == null) return;
        int texId = screen.displayTextureId();
        if (texId < 0) return;
        int tw = Math.max(1, screen.displayTextureWidth());
        int th = Math.max(1, screen.displayTextureHeight());
        boolean stereo = active.effectiveStereo();
        float u1 = 0f;
        float u2 = 1f;
        if (stereo) {
            if (pass == RenderPass.RIGHT) {
                u1 = 0.5f;
                u2 = 1f;
            } else {
                u2 = 0.5f;
            }
        }
        VRData data = dh.vrPlayer.vrdata_world_render;
        if (data == null) return;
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

            float contentAspect = tw * (u2 - u1) / (float) th;
            float boxW = 1.5f;
            float boxH = 1.5f * 9f / 16f;
            float halfW;
            float halfH;
            if (active.fitStretch()) {
                halfW = boxW * 0.5f;
                halfH = boxH * 0.5f;
            } else if (contentAspect > 16f / 9f) {
                halfW = boxW * 0.5f;
                halfH = halfW / contentAspect;
            } else {
                halfH = boxH * 0.5f;
                halfW = halfH * contentAspect;
            }

            float brightness = VideoPlayerClient.config == null ? 1f
                    : Mth.clamp(VideoPlayerClient.config.brightness / 100f, 0f, 1f);
            int br = (int) (brightness * 255f);
            int color = 0xFF000000 | (br << 16) | (br << 8) | br;

            oldFogStart = RenderSystem.getShaderFogStart();
            RenderSystem.setShaderFogStart(Float.MAX_VALUE);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableCull();
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11C.GL_ALWAYS);
            RenderSystem.depthMask(true);
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, texId);
            BufferBuilder bb = Tesselator.getInstance()
                    .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            bb.addVertex(mat, -halfW, halfH, 0f).setUv(u1, 0f).setColor(color);
            bb.addVertex(mat, -halfW, -halfH, 0f).setUv(u1, 1f).setColor(color);
            bb.addVertex(mat, halfW, -halfH, 0f).setUv(u2, 1f).setColor(color);
            bb.addVertex(mat, halfW, halfH, 0f).setUv(u2, 0f).setColor(color);
            BufferUploader.drawWithShader(bb.buildOrThrow());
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
