package com.juwelsd.vpimmersive.client;

import com.juwelsd.vpimmersive.ImmersiveViewingMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = ImmersiveViewingMod.MOD_ID, dist = Dist.CLIENT)
public final class ImmersiveViewingClient {
    public ImmersiveViewingClient(IEventBus modBus, ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class,
                (minecraft, parent) -> new ClientConfigScreen(parent));
        modBus.addListener(ClientEvents::onAddLayers);
        modBus.addListener(ImmersiveViewingClient::registerClientPayloads);
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(ClientEvents::onRightClickBlock);
        bus.addListener(ClientEvents::onRightClickItem);
        bus.addListener(ClientEvents::onNameTag);
        bus.addListener(ClientEvents::onRenderHand);
        bus.addListener(ClientEvents::onLoggingOut);
        bus.addListener(ClientEvents::onChatReceived);
        bus.addListener(ClientEvents::onClientTick);
        bus.addListener(ClientEvents::onRenderLevelStage);
        bus.addListener(ClientEvents::onMoveInput);
        bus.addListener(ClientEvents::onLeftClickBlock);
        bus.addListener(ClientEvents::onAttackEntity);
        bus.addListener(ClientEvents::onInteraction);
    }

    private static void registerClientPayloads(net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToClient(
                com.juwelsd.vpimmersive.network.WatchStateSyncPayload.TYPE,
                com.juwelsd.vpimmersive.network.WatchStateSyncPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientState.setWatching(payload.playerId(), payload.watching()))
        );
    }
}
