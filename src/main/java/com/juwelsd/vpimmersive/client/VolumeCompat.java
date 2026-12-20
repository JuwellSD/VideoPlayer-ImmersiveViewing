package com.juwelsd.vpimmersive.client;

import com.github.squi2rel.vp.video.ClientVideoScreen;
import com.github.squi2rel.vp.video.ScreenVolumeCache;
import com.github.squi2rel.vp.video.VideoPlayer;

import java.lang.reflect.Method;

/** Works with both VideoPlayer 2.0.4 (volume field + cache) and the server's 2.0.5 build (playbackVolume/setPlaybackVolume). */
final class VolumeCompat {
    private VolumeCompat() {}

    static int get(ClientVideoScreen screen) {
        if (screen == null) return 100;
        try {
            Method m = ClientVideoScreen.class.getMethod("playbackVolume");
            return (int) m.invoke(screen);
        } catch (Throwable ignored) {
        }
        try {
            Integer cached = ScreenVolumeCache.get(screen);
            return cached != null ? cached : screen.defaultVolume();
        } catch (Throwable ignored) {
            return 100;
        }
    }

    static void set(ClientVideoScreen screen, int value) {
        if (screen == null) return;
        int v = Math.max(0, Math.min(100, value));
        try {
            Method m = ClientVideoScreen.class.getMethod("setPlaybackVolume", int.class);
            m.invoke(screen, v);
            return;
        } catch (Throwable ignored) {
        }
        try {
            ScreenVolumeCache.put(screen, v);
            if (screen.player instanceof VideoPlayer vp) vp.setVolume(v);
        } catch (Throwable ignored) {
        }
    }
}
