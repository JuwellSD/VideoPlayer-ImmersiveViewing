package com.juwelsd.vpimmersive.client;

import java.util.UUID;

/** Loaded only on the client; invoked reflectively from the common S2C payload handler. */
public final class ClientSyncHandler {
    private ClientSyncHandler() {}

    public static void handle(UUID playerId, boolean watching) {
        ClientState.setWatching(playerId, watching);
    }
}
