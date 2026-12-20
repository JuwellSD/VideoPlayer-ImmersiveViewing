package com.juwelsd.vpimmersive.item;

import com.juwelsd.vpimmersive.ImmersiveViewingMod;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ImmersiveViewingMod.MOD_ID);
    public static final DeferredItem<ImmersiveGlassesItem> IMMERSIVE_GLASSES = ITEMS.register(
            "immersive_glasses",
            () -> new ImmersiveGlassesItem(new Item.Properties().stacksTo(1))
    );

    private ModItems() {}
}
