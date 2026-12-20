package com.juwelsd.vpimmersive;

import com.juwelsd.vpimmersive.network.WatchStateSyncPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ServerEvents {
    private static final Map<UUID, Boolean> WATCHING = new ConcurrentHashMap<>();

    private ServerEvents() {}

    public static void setWatching(ServerPlayer player, boolean watching) {
        if (watching) {
            WATCHING.put(player.getUUID(), Boolean.TRUE);
        } else {
            WATCHING.remove(player.getUUID());
        }
        broadcast(player, watching);
    }

    public static boolean isWatching(UUID playerId) {
        return WATCHING.containsKey(playerId);
    }

    private static void broadcast(ServerPlayer player, boolean watching) {
        WatchStateSyncPayload payload = new WatchStateSyncPayload(player.getUUID(), watching);
        PacketDistributor.sendToPlayersTrackingEntity(player, payload);
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer target && isWatching(target.getUUID())) {
            if (event.getEntity() instanceof ServerPlayer viewer) {
                PacketDistributor.sendToPlayer(viewer, new WatchStateSyncPayload(target.getUUID(), true));
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            boolean was = WATCHING.remove(player.getUUID()) != null;
            if (was) broadcast(player, false);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (WATCHING.isEmpty()) return;
        MinecraftServer server = event.getServer();
        for (UUID id : WATCHING.keySet().toArray(new UUID[0])) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null || player.isRemoved() || player.isDeadOrDying()) {
                if (WATCHING.remove(id) != null && player != null) {
                    broadcast(player, false);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onStopping(ServerStoppingEvent event) {
        WATCHING.clear();
    }
}
