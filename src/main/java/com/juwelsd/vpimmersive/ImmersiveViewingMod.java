package com.juwelsd.vpimmersive;

import com.juwelsd.vpimmersive.item.ModItems;
import com.juwelsd.vpimmersive.network.WatchStatePayload;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.slf4j.Logger;

@Mod(ImmersiveViewingMod.MOD_ID)
public final class ImmersiveViewingMod {
    public static final String MOD_ID = "videoplayer_immersiveviewing";
    public static final Logger LOGGER = LogUtils.getLogger();

    public ImmersiveViewingMod(IEventBus modBus, ModContainer container) {
        ModItems.ITEMS.register(modBus);
        modBus.addListener(ImmersiveViewingMod::registerPayloads);
        modBus.addListener(ImmersiveViewingMod::buildCreativeTab);
        NeoForge.EVENT_BUS.register(ServerEvents.class);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        WatchStatePayload.register(event.registrar("1").optional());
    }

    private static void buildCreativeTab(net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == net.minecraft.world.item.CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(ModItems.IMMERSIVE_GLASSES.get());
        }
    }
}
