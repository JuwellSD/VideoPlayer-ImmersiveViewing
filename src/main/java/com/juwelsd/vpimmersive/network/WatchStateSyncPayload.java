package com.juwelsd.vpimmersive.network;

import com.juwelsd.vpimmersive.ImmersiveViewingMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/** Server -> tracking clients: a player's immersive-watching state. */
public record WatchStateSyncPayload(UUID playerId, boolean watching) implements CustomPacketPayload {
    public static final Type<WatchStateSyncPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ImmersiveViewingMod.MOD_ID, "watch_state_sync"));
    public static final StreamCodec<FriendlyByteBuf, WatchStateSyncPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeUUID(payload.playerId);
                buf.writeBoolean(payload.watching);
            },
            buf -> new WatchStateSyncPayload(buf.readUUID(), buf.readBoolean())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
