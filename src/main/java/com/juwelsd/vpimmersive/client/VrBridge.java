package com.juwelsd.vpimmersive.client;

import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Non-Vivecraft-facing facade. All Vivecraft classes live in {@link VrCompatImpl}, which is only
 * class-loaded when the Vivecraft mod is installed, so the addon still runs without it.
 */
public final class VrBridge {
    private VrBridge() {}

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

    public static void resetAngle() {
        if (!available()) return;
        try {
            VrCompatImpl.resetAngle();
        } catch (Throwable ignored) {
        }
    }

    public static void uprightScreen() {
        if (!available()) return;
        try {
            VrCompatImpl.uprightScreen();
        } catch (Throwable ignored) {
        }
    }

    public static void syncFixedDistance() {
        if (!available()) return;
        try {
            VrCompatImpl.syncFixedDistance();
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

    public static void updateScreenResize() {
        if (!available()) return;
        try {
            VrCompatImpl.updateScreenResize();
        } catch (Throwable ignored) {
        }
    }

    public static void updateStickTurn() {
        if (!available()) return;
        try {
            VrCompatImpl.updateStickTurn();
        } catch (Throwable ignored) {
        }
    }

    /** Left-stick movement while the VR screen is open: {forward, left}, or null when unavailable. */
    public static float[] sampleMove() {
        if (!available()) return null;
        try {
            return VrCompatImpl.sampleMove();
        } catch (Throwable ignored) {
            return null;
        }
    }
}
