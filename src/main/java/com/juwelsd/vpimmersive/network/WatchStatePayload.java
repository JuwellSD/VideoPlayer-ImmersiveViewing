package com.juwelsd.vpimmersive.network;

import com.juwelsd.vpimmersive.ImmersiveViewingMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public record WatchStatePayload(boolean watching) implements CustomPacketPayload {
    public static final Type<WatchStatePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ImmersiveViewingMod.MOD_ID, "watch_state"));
    public static final StreamCodec<FriendlyByteBuf, WatchStatePayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> buf.writeBoolean(payload.watching),
            buf -> new WatchStatePayload(buf.readBoolean())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void register(PayloadRegistrar registrar) {
        registrar.playToServer(TYPE, STREAM_CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof net.minecraft.server.level.ServerPlayer player) {
                com.juwelsd.vpimmersive.ServerEvents.setWatching(player, payload.watching());
            }
        }));
    }
}
