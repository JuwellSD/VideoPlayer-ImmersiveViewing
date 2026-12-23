package com.juwelsd.vpimmersive.mixin;

import com.juwelsd.vpimmersive.client.ClientState;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Optional ImmersiveMC compat: freeze its client interactions while our viewer is open. */
@Mixin(targets = "com.hammy275.immersivemc.client.subscribe.ClientLogicSubscriber")
public class ImmersiveMCClientMixin {
    @Inject(method = "onClientTick", at = @At("HEAD"), cancellable = true, require = 0)
    private static void vpimmersive$blockTickWhileViewing(Minecraft mc, CallbackInfo ci) {
        try {
            if (ClientState.activeScreen() != null) ci.cancel();
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "onClick", at = @At("HEAD"), cancellable = true, require = 0)
    private static void vpimmersive$blockClickWhileViewing(int button, CallbackInfoReturnable<Boolean> cir) {
        try {
            if (ClientState.activeScreen() != null) cir.setReturnValue(false);
        } catch (Throwable ignored) {
        }
    }
}
