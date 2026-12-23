package com.juwelsd.vpimmersive.mixin;

import com.juwelsd.vpimmersive.ServerEvents;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Optional ImmersiveMC compat: freeze its per-player server tickers (armor equip, etc.) while watching. */
@Mixin(targets = "com.hammy275.immersivemc.server.ServerSubscriber")
public class ImmersiveMCServerMixin {
    @Inject(method = "onPlayerTick", at = @At("HEAD"), cancellable = true, require = 0)
    private static void vpimmersive$blockWhileViewing(Player player, CallbackInfo ci) {
        try {
            if (player != null && ServerEvents.isWatching(player.getUUID())) ci.cancel();
        } catch (Throwable ignored) {
        }
    }
}
