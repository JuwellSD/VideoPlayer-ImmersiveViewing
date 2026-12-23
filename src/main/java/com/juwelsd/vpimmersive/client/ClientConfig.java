package com.juwelsd.vpimmersive.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.juwelsd.vpimmersive.ImmersiveViewingMod;
import net.minecraft.client.Minecraft;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** Local-only preferences (fit per screen, audio exclusive toggle). */
public final class ClientConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static ClientConfig instance;

    public boolean audioExclusive = false;
    /** Debug mode: show every toolbar button in both desktop and VR mode regardless of platform. */
    public int configVersion = 0;
    public boolean debug = false;
    /** Debug-only: render the viewer UI as the VR arm UI on desktop (valid only while debug is on). */
    public boolean debugVrUi = false;
    /** keys: server|dim|area|screen -> "stretch" / "auto" */
    public Map<String, String> fit = new LinkedHashMap<>();
    /** keys: server|dim|area|screen -> "2d" / "3d" (local-only video type override) */
    public Map<String, String> stereo = new LinkedHashMap<>();

    // ---- VR floating screen preferences
    public boolean vrFollow = true;
    /** Follow mode feel: true = soft (slightly delayed rotation), false = rigid (locked to view center). */
    public boolean vrFollowSoft = true;
    /** Soft follow smoothing time constant in seconds (0.05 - 0.50). */
    public double vrSoftDelay = 0.18;
    public double vrDistance = 2.5;
    public double vrSize = 1.0;
    /** Persisted VR floating-screen visibility; defaults to shown until the player hides it. */
    public boolean vrScreenHidden = false;
    /** Persisted VR arm/hand UI visibility; only applied while VR is actually active. */
    public boolean vrArmUiHidden = false;
    /** VR: allow left-stick movement while watching; desktop: allow WASD while holding E / observe. */
    public boolean vrAllowMove = false;
    /** Chat display in the viewer: 0=off, 1=chat messages only, 2=system messages only, 3=all. */
    public int chatDisplayMode = 3;
    /** Chat display length: true = only show the latest N messages; false = show all within lifetime. */
    public boolean chatLatestOnly = false;
    /** Number of latest chat messages to keep when chatLatestOnly is on (1-7). */
    public int chatLatestCount = 2;
    /** Legacy v1 field (0=normal, 1-3=latest N); migrated to chatLatestOnly/chatLatestCount and saved as -1. */
    public int chatDisplayLength = -1;
    /** Desktop auto-fit empty area background: 0=black bars, 1=white bars, 2=transparent (show MC world). */
    public int letterboxBg = 0;
    /** VR CC subtitle display target on the floating screen: 0=off, 1=bottom inside screen, 2=hanging below screen. */
    public int vrSubtitleScreen = 1;
    /** Show CC subtitles on the VR arm UI (default on). */
    public boolean vrSubtitleArm = true;
    /** Remembered CC subtitle preference: true if the user's last choice was a subtitle track (auto re-enable). */
    public boolean ccSubtitleEnabled = false;
    /** Last selected CC subtitle identity, used to prefer the same subtitle on future videos. */
    public String ccSubtitleKey = "";
    public String ccSubtitleLabel = "";
    public String ccSubtitleLanguage = "";
    /** keys: server|dim|area|screen -> fixed floating-screen pose relative to the player (feet + body yaw). */
    public Map<String, VrFixedPose> vrFixedPoses = new LinkedHashMap<>();

    /** Saved "stop follow" screen pose relative to the player: offset from feet and local rotation. */
    public static class VrFixedPose {
        public double dx, dy, dz;
        /** 3x3 rotation row-major, relative to the player's body yaw. */
        public float[] rot;
    }

    private ClientConfig() {}

    public static ClientConfig get() {
        if (instance == null) instance = load();
        return instance;
    }

    private static Path path() {
        return net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve("immersive_viewing.json");
    }

    /**
     * The mod namespace was shortened; migrate a previous config file that still contains our
     * unique settings keys (e.g. vrSoftDelay + vrFixedPoses) to the new filename, without
     * hard-coding the old namespace string.
     */
    private static void migrateLegacyConfig(Path newPath) {
        try {
            Path dir = newPath.getParent();
            if (dir == null || !Files.isDirectory(dir) || Files.exists(newPath)) return;
            try (var stream = Files.list(dir)) {
                for (Path candidate : stream.toList()) {
                    if (candidate.equals(newPath) || !Files.isRegularFile(candidate)
                            || !candidate.getFileName().toString().endsWith(".json")) continue;
                    try {
                        String text = Files.readString(candidate);
                        if (text.contains("\"vrSoftDelay\"") && text.contains("\"vrFixedPoses\"")
                                && text.contains("\"chatLatestCount\"")) {
                            Files.writeString(newPath, text);
                            return;
                        }
                    } catch (Exception ignored) {
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static ClientConfig load() {
        try {
            Path p = path();
            if (!Files.exists(p)) migrateLegacyConfig(p);
            if (Files.exists(p)) {
                ClientConfig c = GSON.fromJson(Files.readString(p), ClientConfig.class);
                if (c != null) {
                    if (c.fit == null) c.fit = new LinkedHashMap<>();
                    if (c.stereo == null) c.stereo = new LinkedHashMap<>();
                    if (c.vrFixedPoses == null) c.vrFixedPoses = new LinkedHashMap<>();
                    if (c.chatDisplayMode < 0 || c.chatDisplayMode > 3) c.chatDisplayMode = 3;
                    if (c.chatDisplayLength >= 0) {
                        if (c.chatDisplayLength == 0) {
                            c.chatLatestOnly = false;
                        } else {
                            c.chatLatestOnly = true;
                            c.chatLatestCount = Math.max(1, Math.min(7, c.chatDisplayLength));
                        }
                        c.chatDisplayLength = -1;
                    }
                    if (c.chatLatestCount < 1 || c.chatLatestCount > 7) c.chatLatestCount = 2;
                    if (c.ccSubtitleKey == null) c.ccSubtitleKey = "";
                    if (c.ccSubtitleLabel == null) c.ccSubtitleLabel = "";
                    if (c.ccSubtitleLanguage == null) c.ccSubtitleLanguage = "";
                    if (c.configVersion < 2) {
                        // v2: VR CC subtitles default to both targets on (floating screen = bottom-inside).
                        c.vrSubtitleScreen = 1;
                        c.configVersion = 2;
                    }
                    if (c.vrSubtitleScreen < 0 || c.vrSubtitleScreen > 2) c.vrSubtitleScreen = 1;
                    if (c.letterboxBg < 0 || c.letterboxBg > 2) c.letterboxBg = 0;
                    if (Double.isNaN(c.vrDistance) || Double.isInfinite(c.vrDistance)) c.vrDistance = 2.5;
                    c.vrDistance = Math.max(1.0, Math.min(10.0, Math.round(c.vrDistance * 10.0) / 10.0));
                    if (Double.isNaN(c.vrSize) || Double.isInfinite(c.vrSize)) c.vrSize = 1.0;
                    c.vrSize = Math.max(0.4, Math.min(10.0, Math.round(c.vrSize * 10.0) / 10.0));
                    if (Double.isNaN(c.vrSoftDelay) || Double.isInfinite(c.vrSoftDelay)) c.vrSoftDelay = 0.18;
                    c.vrSoftDelay = Math.max(0.05, Math.min(0.50, Math.round(c.vrSoftDelay * 100.0) / 100.0));
                    return c;
                }
            }
        } catch (Exception e) {
            ImmersiveViewingMod.LOGGER.warn("Failed to read immersive viewing config", e);
        }
        ClientConfig fresh = new ClientConfig();
        fresh.configVersion = 2;
        return fresh;
    }

    public void save() {
        try {
            Path p = path();
            Files.createDirectories(p.getParent());
            Files.writeString(p, GSON.toJson(this));
        } catch (Exception e) {
            ImmersiveViewingMod.LOGGER.warn("Failed to save immersive viewing config", e);
        }
    }

    public static String key(String server, String dim, String area, String screen) {
        return (server == null ? "" : server) + "|" + (dim == null ? "" : dim) + "|" + (area == null ? "" : area) + "|" + (screen == null ? "" : screen);
    }

    /** Returns local fit override (true = stretch) or null to follow the screen's global setting. */
    public Boolean fitOverride(String key) {
        String v = fit.get(key);
        if ("stretch".equals(v)) return Boolean.TRUE;
        if ("auto".equals(v)) return Boolean.FALSE;
        return null;
    }

    public void setFit(String key, boolean stretch) {
        fit.put(key, stretch ? "stretch" : "auto");
        save();
    }

    public void clearFit(String key) {
        if (fit.remove(key) != null) save();
    }

    /** Returns local 2D/3D override (true = 3D, false = 2D) or null to follow the screen setting. */
    public Boolean stereoOverride(String key) {
        String v = stereo.get(key);
        if ("3d".equals(v)) return Boolean.TRUE;
        if ("2d".equals(v)) return Boolean.FALSE;
        return null;
    }

    /** Pass null to follow the global screen setting. */
    public void setStereoOverride(String key, Boolean stereo3d) {
        if (stereo3d == null) {
            if (stereo.remove(key) != null) save();
        } else {
            stereo.put(key, stereo3d ? "3d" : "2d");
            save();
        }
    }
}
