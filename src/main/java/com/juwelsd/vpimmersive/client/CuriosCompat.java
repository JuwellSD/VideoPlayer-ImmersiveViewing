package com.juwelsd.vpimmersive.client;

import com.juwelsd.vpimmersive.item.ModItems;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** Optional Curios integration via reflection (no hard dependency at class-load time). */
final class CuriosCompat {
    private CuriosCompat() {}

    static ItemStack findGlasses(LivingEntity entity) {
        try {
            Class<?> api = Class.forName("top.theillusivec4.curios.api.CuriosApi");
            Object opt = api.getMethod("getCuriosInventory", LivingEntity.class).invoke(null, entity);
            if (opt instanceof java.util.Optional<?> o && o.isPresent()) {
                Object handler = o.get();
                java.lang.reflect.Method find = handler.getClass().getMethod("findFirstCurio", java.util.function.Predicate.class);
                Object res = find.invoke(handler, (java.util.function.Predicate<ItemStack>) stack -> stack.is(ModItems.IMMERSIVE_GLASSES.get()));
                if (res instanceof java.util.Optional<?> r && r.isPresent()) {
                    Object slotResult = r.get();
                    Object stack = slotResult.getClass().getMethod("stack").invoke(slotResult);
                    if (stack instanceof ItemStack is) return is;
                }
            }
        } catch (Throwable ignored) {
        }
        return ItemStack.EMPTY;
    }
}
