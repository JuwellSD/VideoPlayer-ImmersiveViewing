package com.juwelsd.vpimmersive.client;

import com.github.squi2rel.vp.VideoPlayerClient;
import com.github.squi2rel.vp.video.ClientVideoScreen;
import com.github.squi2rel.vp.video.IVideoPlayer;

import java.util.LinkedHashSet;
import java.util.Set;

/** Local audio exclusive mode: mute other screens in the same viewing area while watching. */
public final class AudioExclusive {
    private static final Set<ClientVideoScreen> MUTED = new LinkedHashSet<>();
    private static boolean active = false;

    private AudioExclusive() {}

    public static void apply(ClientVideoScreen display) {
        restore();
        if (display == null) return;
        ClientVideoScreen playback = display.getScreen();
        ClientVideoScreen playbackSource = playback == null ? null : playback.getScreen();
        ClientVideoScreen displaySource = display.getScreen();
        for (ClientVideoScreen s : VideoPlayerClient.screens) {
            if (s == display || s == playback || s == playbackSource || s == displaySource) continue;
            if (display.area == null || s.area == null || !sameArea(display, s)) continue;
            ClientVideoScreen target = s.getScreen();
            IVideoPlayer player = target == null ? null : target.player;
            if (player == null) player = s.player;
            if (player != null && MUTED.add(target != null ? target : s)) {
                player.setOutputVolume(0);
            }
        }
        active = true;
    }

    private static boolean sameArea(ClientVideoScreen a, ClientVideoScreen b) {
        return a.area == b.area || (a.area.name != null && a.area.name.equals(b.area.name) && a.area.dim != null && a.area.dim.equals(b.area.dim));
    }

    public static void restore() {
        for (ClientVideoScreen s : MUTED) {
            IVideoPlayer p = s.player;
            if (p != null) p.clearOutputVolume();
        }
        MUTED.clear();
        active = false;
    }

    public static boolean isActive() {
        return active;
    }
}
