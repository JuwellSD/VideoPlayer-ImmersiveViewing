package com.juwelsd.vpimmersive.client;

import com.github.squi2rel.vp.Intersection;
import com.github.squi2rel.vp.VideoPlayerClient;
import com.github.squi2rel.vp.video.ClientVideoArea;
import com.github.squi2rel.vp.video.ClientVideoScreen;
import org.joml.Vector3d;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Helpers to find screens the player looks at or the viewing area the player is in. */
public final class ScreenLookup {
    public static final double LOOK_RANGE = 32.0;

    private ScreenLookup() {}

    /** Screen the player is looking at (nearest interactable), or null. */
    public static ClientVideoScreen lookingAt(Player player, Minecraft mc) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vector3d start = new Vector3d(eye.x, eye.y, eye.z);
        Vector3d end = new Vector3d(eye.x + look.x * LOOK_RANGE, eye.y + look.y * LOOK_RANGE, eye.z + look.z * LOOK_RANGE);
        ClientVideoScreen best = null;
        double bestDist = Double.MAX_VALUE;
        for (ClientVideoScreen s : new ArrayList<>(VideoPlayerClient.screens)) {
            if (!s.interactable) continue;
            ClientVideoScreen tracking = s.getTrackingScreen();
            if (tracking == null) continue;
            try {
                Intersection.Result r = Intersection.intersect(start, end, tracking);
                if (r.intersects && r.preciseDistance < bestDist) {
                    bestDist = r.preciseDistance;
                    best = tracking;
                }
            } catch (Exception ignored) {
            }
        }
        return best;
    }

    /** The loaded viewing area containing the player, or null. */
    public static ClientVideoArea areaAt(Player player) {
        if (player == null || player.level() == null) return null;
        String dim = player.level().dimension().location().toString();
        for (ClientVideoArea area : VideoPlayerClient.areas.values()) {
            if (!area.loaded || area.removed) continue;
            if (area.dim != null && !area.dim.isEmpty() && !area.dim.equals(dim)) continue;
            if (area.inBounds(player.position())) return area;
        }
        return null;
    }

    /** All interactable screens in the area. */
    public static List<ClientVideoScreen> screensIn(ClientVideoArea area) {
        List<ClientVideoScreen> out = new ArrayList<>();
        if (area == null) return out;
        for (var vs : area.screens) {
            if (vs instanceof ClientVideoScreen cs && cs.interactable) {
                out.add(cs);
            }
        }
        return out;
    }
}
