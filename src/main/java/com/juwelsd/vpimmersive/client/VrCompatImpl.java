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
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.openvr.InputAnalogActionData;
import org.lwjgl.openvr.InputDigitalActionData;
import org.lwjgl.openvr.VRActiveActionSet;
import org.lwjgl.openvr.VRInput;
import org.lwjgl.system.MemoryStack;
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
import org.vivecraft.client_vr.provider.openvr_lwjgl.VRInputAction;
import org.vivecraft.client_vr.provider.openvr_lwjgl.control.VRInputActionSet;
import org.vivecraft.common.utils.MathUtils;

import java.nio.LongBuffer;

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

    // raw OpenVR action-set handles used to read INGAME inputs while our Screen owns the GUI
    private static long ingameActionSetHandle = -1L;
    private static long[] screenActionSetHandles;

    // two-hand trigger resize gesture state
    private static boolean resizeActive;
    private static boolean resizeBothPrev;
    private static float resizeStartDist;
    private static double resizeStartSize;

    // right-stick turn edge state (snap turn)
    private static boolean turnDeflected;
    private static float turnSign;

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
        fixedPos = null;
        fixedRot = null;
        fixedInitialized = false;
        lastFollowPos = null;
        lastFollowRot = null;
        resizeActive = false;
        // If either trigger is already held when the viewer opens, require a fresh press.
        resizeBothPrev = true;
        turnDeflected = false;
        turnSign = 0f;
        clearDrag();
        try {
            ClientConfig cfg = ClientConfig.get();
            // Saved "stop follow" pose is restored relative to where the player is now; when
            // none is saved (or it would be more than 20 blocks away) start in follow mode.
            if (!restoreSavedFixedPose(cfg)) {
                cfg.vrFollow = true;
            }
        } catch (Throwable ignored) {
        }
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
        try {
            saveFixedPoseForExit();
        } catch (Throwable ignored) {
        }
        fixedPos = null;
        fixedRot = null;
        fixedInitialized = false;
        if (resizeActive) {
            try {
                ClientConfig.get().save();
            } catch (Throwable ignored) {
            }
        }
        resizeActive = false;
        resizeBothPrev = false;
        turnDeflected = false;
        turnSign = 0f;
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

    // ================================================================ fixed pose persistence (player-relative)

    /** Rotation from the player's local frame (body yaw) into world space. */
    private static Matrix4f playerYawMatrix(Minecraft mc) {
        float yaw = mc != null && mc.player != null ? mc.player.getYRot() : 0f;
        return new Matrix4f().rotationY((float) Math.toRadians(-yaw));
    }

    private static float[] rotationToArray(Matrix4f m) {
        return new float[]{m.m00(), m.m01(), m.m02(), m.m10(), m.m11(), m.m12(), m.m20(), m.m21(), m.m22()};
    }

    private static Matrix4f rotationFromArray(float[] a) {
        Matrix4f m = new Matrix4f();
        m.m00(a[0]).m01(a[1]).m02(a[2]);
        m.m10(a[3]).m11(a[4]).m12(a[5]);
        m.m20(a[6]).m21(a[7]).m22(a[8]);
        return m;
    }

    private static boolean restoreSavedFixedPose(ClientConfig cfg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return false;
        ImmersiveScreenScreen active = ClientState.activeScreen();
        if (active == null || active.target() == null || active.target().area == null) return false;
        ClientConfig.VrFixedPose saved = cfg.vrFixedPoses.get(active.screenKey());
        if (saved == null || saved.rot == null || saved.rot.length < 9) return false;
        Vec3 feet = mc.player.position();
        Matrix4f yawRot = playerYawMatrix(mc);
        Vector3f local = new Vector3f((float) saved.dx, (float) saved.dy, (float) saved.dz);
        yawRot.transformDirection(local);
        Vec3 pos = new Vec3(feet.x + local.x, feet.y + local.y, feet.z + local.z);
        if (pos.distanceTo(feet) > 20.0) return false;
        fixedPos = pos;
        fixedRot = new Matrix4f(yawRot).mul(rotationFromArray(saved.rot));
        fixedInitialized = true;
        cfg.vrFollow = false;
        return true;
    }

    private static void saveFixedPoseForExit() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return;
        ClientConfig cfg = ClientConfig.get();
        if (cfg.vrFollow || !fixedInitialized || fixedPos == null || fixedRot == null) return;
        ImmersiveScreenScreen active = ClientState.activeScreen();
        if (active == null || active.target() == null || active.target().area == null) return;
        Vec3 feet = mc.player.position();
        Matrix4f yawRot = playerYawMatrix(mc);
        Matrix4f inv = new Matrix4f(yawRot).invert();
        Vector3f rel = new Vector3f(
                (float) (fixedPos.x - feet.x), (float) (fixedPos.y - feet.y), (float) (fixedPos.z - feet.z));
        inv.transformDirection(rel);
        Matrix4f relRot = new Matrix4f(inv).mul(fixedRot);
        ClientConfig.VrFixedPose pose = new ClientConfig.VrFixedPose();
        pose.dx = rel.x;
        pose.dy = rel.y;
        pose.dz = rel.z;
        pose.rot = rotationToArray(relRot);
        cfg.vrFixedPoses.put(active.screenKey(), pose);
        cfg.save();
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

    private static long lookupActionSetHandle(String path) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            LongBuffer out = stack.mallocLong(1);
            int err = VRInput.VRInput_GetActionSetHandle(path, out);
            return err == 0 ? out.get(0) : 0L;
        }
    }

    private static boolean ensureActionSetHandles() {
        if (ingameActionSetHandle >= 0L) return ingameActionSetHandle != 0L;
        ingameActionSetHandle = lookupActionSetHandle(VRInputActionSet.INGAME.name);
        screenActionSetHandles = new long[]{
                lookupActionSetHandle(VRInputActionSet.GLOBAL.name),
                lookupActionSetHandle(VRInputActionSet.MOD.name),
                lookupActionSetHandle(VRInputActionSet.MIXED_REALITY.name),
                lookupActionSetHandle(VRInputActionSet.TECHNICAL.name),
                lookupActionSetHandle(VRInputActionSet.GUI.name)
        };
        return ingameActionSetHandle != 0L;
    }

    private static int countScreenSets() {
        if (screenActionSetHandles == null) return 0;
        int n = 0;
        for (long h : screenActionSetHandles) if (h != 0L) n++;
        return n;
    }

    private static void fillActionSets(VRActiveActionSet.Buffer buffer, boolean withIngame) {
        int i = 0;
        if (screenActionSetHandles != null) {
            for (long h : screenActionSetHandles) {
                if (h != 0L) buffer.get(i++).set(h, 0L, 0L, 0);
            }
        }
        if (withIngame && ingameActionSetHandle != 0L) {
            buffer.get(i).set(ingameActionSetHandle, 0L, 0L, 0);
        }
    }

    /**
     * While a Screen is open Vivecraft only activates the GUI action set, so INGAME actions
     * (free-move stick, triggers) report zero. Activate INGAME alongside the normal sets for a
     * direct OpenVR read, then restore the normal sets before Vivecraft next polls inputs.
     */
    private static boolean readIngameActions(VRInputAction stick, VRInputAction rotate, VRInputAction leftTrigger,
                                             VRInputAction rightTrigger, float[] stickOut, float[] rotateOut,
                                             boolean[] triggerOut) {
        if (!ensureActionSetHandles()) return false;
        int base = countScreenSets();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VRActiveActionSet.Buffer sets = VRActiveActionSet.callocStack(base + 1, stack);
            fillActionSets(sets, true);
            if (VRInput.VRInput_UpdateActionState(sets, VRActiveActionSet.SIZEOF) != 0) return false;
            boolean any = false;
            try {
                if (stick != null && stick.handle != 0L) {
                    InputAnalogActionData analog = InputAnalogActionData.callocStack(stack);
                    if (VRInput.VRInput_GetAnalogActionData(stick.handle, analog, 0L) == 0 && analog.bActive()) {
                        stickOut[0] = analog.x();
                        stickOut[1] = analog.y();
                        any = true;
                    }
                }
                if (rotate != null && rotate.handle != 0L) {
                    InputAnalogActionData analog = InputAnalogActionData.callocStack(stack);
                    if (VRInput.VRInput_GetAnalogActionData(rotate.handle, analog, 0L) == 0 && analog.bActive()) {
                        rotateOut[0] = analog.x();
                        rotateOut[1] = analog.y();
                        any = true;
                    }
                }
                if (leftTrigger != null && leftTrigger.handle != 0L) {
                    InputDigitalActionData digital = InputDigitalActionData.callocStack(stack);
                    if (VRInput.VRInput_GetDigitalActionData(leftTrigger.handle, digital, 0L) == 0 && digital.bActive()) {
                        triggerOut[0] = digital.bState();
                        any = true;
                    }
                }
                if (rightTrigger != null && rightTrigger.handle != 0L) {
                    InputDigitalActionData digital = InputDigitalActionData.callocStack(stack);
                    if (VRInput.VRInput_GetDigitalActionData(rightTrigger.handle, digital, 0L) == 0 && digital.bActive()) {
                        triggerOut[1] = digital.bState();
                        any = true;
                    }
                }
            } finally {
                if (base > 0) {
                    VRActiveActionSet.Buffer restore = VRActiveActionSet.callocStack(base, stack);
                    fillActionSets(restore, false);
                    VRInput.VRInput_UpdateActionState(restore, VRActiveActionSet.SIZEOF);
                }
            }
            return any;
        }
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
            VRInputAction action = dh.vr.getInputAction(VivecraftVRMod.INSTANCE.keyFreeMoveStrafe);
            if (action == null) return null;
            float[] axis = new float[2];
            if (!readIngameActions(action, null, null, null, axis, new float[2], new boolean[2])) return new float[]{0f, 0f};
            float x = MathUtils.applyDeadzone(axis[0], 0.05f);
            float y = MathUtils.applyDeadzone(axis[1], 0.05f);
            if (!dh.vrSettings.analogMovement) {
                Vector2f digital = MathUtils.toDigital(new Vector2f(x, y), dh.vrSettings.digitalMovementDeadzone);
                x = digital.x;
                y = digital.y;
            }
            return new float[]{y, -x};
        } catch (Throwable t) {
            return null;
        }
    }

    /** Reads {leftTrigger, rightTrigger} click states (raw INGAME bindings, works in GUI mode). */
    private static boolean[] sampleTriggers() {
        try {
            if (!isVrActive()) return null;
            ClientDataHolderVR dh = ClientDataHolderVR.getInstance();
            Minecraft mc = Minecraft.getInstance();
            if (dh == null || dh.vr == null || mc.options == null) return null;
            VRInputAction left = dh.vr.getInputAction(VivecraftVRMod.INSTANCE.keyTeleport);
            VRInputAction right = dh.vr.getInputAction(mc.options.keyAttack);
            if (left == null && right == null) return null;
            boolean[] trig = new boolean[2];
            if (!readIngameActions(null, null, left, right, new float[2], new float[2], trig)) return new boolean[]{false, false};
            return trig;
        } catch (Throwable t) {
            return null;
        }
    }

    private static float[] sampleTurnAxis() {
        try {
            if (!isVrActive()) return null;
            ClientDataHolderVR dh = ClientDataHolderVR.getInstance();
            if (dh == null || dh.vr == null) return null;
            VRInputAction action = dh.vr.getInputAction(VivecraftVRMod.INSTANCE.keyFreeMoveRotate);
            if (action == null) return null;
            float[] axis = new float[2];
            if (!readIngameActions(null, action, null, null, new float[2], axis, new boolean[2])) return new float[]{0f, 0f};
            return axis;
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * Right-stick turn while the viewer Screen owns the GUI: mirrors Vivecraft's own
     * worldRotation handling (smooth turn uses the analog X with worldRotationXSensitivity,
     * snap turn steps by worldRotationIncrement) and is gated by "allow move".
     */
    static void updateStickTurn() {
        try {
            ClientConfig cfg = ClientConfig.get();
            if (!isVrActive() || !cfg.vrAllowMove) {
                turnDeflected = false;
                turnSign = 0f;
                return;
            }
            ClientDataHolderVR dh = ClientDataHolderVR.getInstance();
            if (dh == null || dh.vrSettings == null) return;
            float[] axis = sampleTurnAxis();
            if (axis == null) return;
            float x = MathUtils.applyDeadzone(axis[0], 0.05f);
            float increment = dh.vrSettings.worldRotationIncrement;
            if (increment == 0f) {
                if (x != 0f) {
                    float delta = dh.vrSettings.worldRotationXSensitivity * 10f * x;
                    dh.vrSettings.worldRotation = (dh.vrSettings.worldRotation - delta) % 360f;
                }
                turnDeflected = false;
                turnSign = 0f;
            } else {
                if (Math.abs(x) < 0.5f) {
                    turnDeflected = false;
                    turnSign = 0f;
                    return;
                }
                float sign = Math.signum(x);
                if (!turnDeflected || sign != turnSign) {
                    dh.vrSettings.worldRotation = (dh.vrSettings.worldRotation - increment * sign) % 360f;
                }
                turnDeflected = true;
                turnSign = sign;
            }
        } catch (Throwable ignored) {
        }
    }

    private static float controllerDistance(VRData data) {
        Vec3 l = data.getController(MCVR.LEFT_CONTROLLER).getPosition();
        Vec3 r = data.getController(MCVR.RIGHT_CONTROLLER).getPosition();
        return (float) Math.sqrt(l.distanceToSqr(r));
    }

    private static float currentScreenScale(VRData data) {
        return (float) (Math.max(0.2, ClientConfig.get().vrSize) * data.worldScale);
    }

    /** Right-controller aim ray intersection with the floating screen quad (same bounds as rendering). */
    private static boolean isAimingAtScreen(VRData data, ImmersiveScreenScreen active, Vec3 screenPos, Matrix4f screenRot, float scale) {
        ClientVideoScreen screen = active.target();
        if (screen == null) return false;
        int tw = Math.max(1, screen.displayTextureWidth());
        int th = Math.max(1, screen.displayTextureHeight());
        float aspect = tw * (active.effectiveStereo() ? 0.5f : 1f) / (float) th;
        float boxW = 1.5f;
        float boxH = 1.5f * 9f / 16f;
        float halfW;
        float halfH;
        if (active.fitStretch()) {
            halfW = boxW * 0.5f;
            halfH = boxH * 0.5f;
        } else if (aspect > 16f / 9f) {
            halfW = boxW * 0.5f;
            halfH = halfW / aspect;
        } else {
            halfH = boxH * 0.5f;
            halfW = halfH * aspect;
        }
        halfW *= scale;
        halfH *= scale;

        VRData.VRDevicePose right = data.getController(MCVR.RIGHT_CONTROLLER);
        Vec3 origin = right.getPosition();
        Vector3f dir = new Vector3f(right.getDirection());
        if (dir.lengthSquared() < 1.0e-8f) return false;
        dir.normalize();
        Matrix4f inv = new Matrix4f(screenRot).invert();
        Vector3f rel = new Vector3f((float) (origin.x - screenPos.x), (float) (origin.y - screenPos.y), (float) (origin.z - screenPos.z));
        inv.transformDirection(rel);
        Vector3f localDir = inv.transformDirection(dir, new Vector3f());
        if (Math.abs(localDir.z) < 1.0e-5f) return false;
        float t = -rel.z / localDir.z;
        if (t <= 0.05f || t > 12f) return false;
        float hx = rel.x + localDir.x * t;
        float hy = rel.y + localDir.y * t;
        return Math.abs(hx) <= halfW && Math.abs(hy) <= halfH;
    }

    private static void endResizeGesture() {
        if (resizeActive) {
            resizeActive = false;
            try {
                ClientConfig.get().save();
            } catch (Throwable ignored) {
            }
        }
        resizeBothPrev = false;
    }

    /**
     * Two-hand trigger resize: aim the right controller at the floating screen, press both
     * triggers, then move the controllers apart/together. Once started it keeps resizing even
     * if the aim leaves the screen; releasing either trigger ends it and requires a fresh aim
     * + both-trigger press to start again.
     */
    static void updateScreenResize() {
        try {
            if (!isVrActive()) {
                endResizeGesture();
                return;
            }
            ImmersiveScreenScreen active = ClientState.activeScreen();
            if (active == null || active.isFloatingScreenHidden()) {
                endResizeGesture();
                return;
            }
            boolean[] trig = sampleTriggers();
            if (trig == null) {
                endResizeGesture();
                return;
            }
            boolean both = trig[0] && trig[1];
            ClientDataHolderVR dh = ClientDataHolderVR.getInstance();
            if (dh == null || dh.vrPlayer == null) {
                endResizeGesture();
                return;
            }
            VRData data = dh.vrPlayer.vrdata_world_render;
            if (data == null) {
                endResizeGesture();
                return;
            }
            if (resizeActive) {
                if (!both) {
                    endResizeGesture();
                    return;
                }
                float dist = controllerDistance(data);
                if (resizeStartDist > 1.0e-4f && dist > 1.0e-4f) {
                    double ratio = dist / (double) resizeStartDist;
                    double size = Math.max(0.4, Math.min(2.0, resizeStartSize * ratio));
                    size = Math.round(size * 100.0) / 100.0;
                    ClientConfig.get().vrSize = size;
                }
                return;
            }
            if (both && !resizeBothPrev) {
                Vec3[] pos = new Vec3[1];
                Matrix4f[] rot = new Matrix4f[1];
                resolveTransform(data, pos, rot);
                if (isAimingAtScreen(data, active, pos[0], rot[0], currentScreenScale(data))) {
                    float dist = controllerDistance(data);
                    if (dist > 1.0e-4f) {
                        resizeActive = true;
                        resizeStartDist = dist;
                        resizeStartSize = ClientConfig.get().vrSize;
                    }
                }
            }
            resizeBothPrev = both;
        } catch (Throwable ignored) {
            endResizeGesture();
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
