package com.juwelsd.vpimmersive.client;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Client-side tracking of who is immersive-watching (synced from server) and local session state. */
public final class ClientState {
    private static final Map<UUID, Boolean> WATCHING = new ConcurrentHashMap<>();
    private static volatile ImmersiveScreenScreen active;

    private ClientState() {}

    public static boolean isClientAvailable() {
        return true;
    }

    public static void setWatching(UUID id, boolean watching) {
        if (id == null) return;
        if (watching) WATCHING.put(id, Boolean.TRUE);
        else WATCHING.remove(id);
    }

    public static boolean isWatching(UUID id) {
        return id != null && WATCHING.containsKey(id);
    }

    public static void clearAll() {
        WATCHING.clear();
    }

    public static ImmersiveScreenScreen activeScreen() {
        return active;
    }

    public static void setActiveScreen(ImmersiveScreenScreen screen) {
        active = screen;
    }
}
