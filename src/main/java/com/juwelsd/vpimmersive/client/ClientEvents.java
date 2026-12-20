package com.juwelsd.vpimmersive.client;

import com.github.squi2rel.vp.video.ClientVideoArea;
import com.github.squi2rel.vp.video.ClientVideoScreen;
import com.juwelsd.vpimmersive.ImmersiveViewingMod;
import com.juwelsd.vpimmersive.item.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.minecraft.client.renderer.entity.RenderLayerParent;

import java.util.List;

public final class ClientEvents {
    private ClientEvents() {}

    @SubscribeEvent
    public static void onRenderLevelStage(net.neoforged.neoforge.client.event.RenderLevelStageEvent event) {
        if (event.getStage() != net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        ImmersiveScreenScreen active = ClientState.activeScreen();
        if (active == null || !active.wantsObserve()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (active.isObservingHold()) {
            WorldCapture.captureMain(mc, Math.max(160, mc.getMainRenderTarget().width), Math.max(90, mc.getMainRenderTarget().height));
        } else {
            WorldCapture.captureMain(mc, 320, 180);
        }
    }

    /** While holding left click to observe, allow mouse look but block movement (WASD/space/shift). */
    @SubscribeEvent
    public static void onMoveInput(net.neoforged.neoforge.client.event.MovementInputUpdateEvent event) {
        ImmersiveScreenScreen active = ClientState.activeScreen();
        if (active == null || !active.isObservingHold()) return;
        var input = event.getInput();
        input.leftImpulse = 0f;
        input.forwardImpulse = 0f;
        input.up = false;
        input.down = false;
        input.left = false;
        input.right = false;
        input.jumping = false;
        input.shiftKeyDown = false;
    }

    /** While observing, block attacks/interactions so the player cannot break or use things. */
    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        ImmersiveScreenScreen active = ClientState.activeScreen();
        if (active != null && active.isObservingHold()) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onAttackEntity(net.neoforged.neoforge.event.entity.player.AttackEntityEvent event) {
        ImmersiveScreenScreen active = ClientState.activeScreen();
        if (active != null && active.isObservingHold()) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onInteraction(net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered event) {
        ImmersiveScreenScreen active = ClientState.activeScreen();
        if (active != null && active.isObservingHold() && (event.isAttack() || event.isUseItem())) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    @SubscribeEvent
    public static void onAddLayers(EntityRenderersEvent.AddLayers event) {
        for (var model : event.getSkins()) {
            var renderer = event.getSkin(model);
            if (renderer instanceof net.minecraft.client.renderer.entity.LivingEntityRenderer<?, ?> ler) {
                addLayer(ler, new HeadGlassesLayer((RenderLayerParent) renderer));
            }
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void addLayer(net.minecraft.client.renderer.entity.LivingEntityRenderer ler, net.minecraft.client.renderer.entity.layers.RenderLayer layer) {
        try {
            java.lang.reflect.Method m = net.minecraft.client.renderer.entity.LivingEntityRenderer.class.getDeclaredMethod("addLayer", net.minecraft.client.renderer.entity.layers.RenderLayer.class);
            m.setAccessible(true);
            m.invoke(ler, layer);
        } catch (Throwable t) {
            try {
                java.lang.reflect.Field f = net.minecraft.client.renderer.entity.LivingEntityRenderer.class.getDeclaredField("layers");
                f.setAccessible(true);
                ((List<net.minecraft.client.renderer.entity.layers.RenderLayer>) f.get(ler)).add(layer);
            } catch (Throwable ignored) {
                ImmersiveViewingMod.LOGGER.warn("Failed to add head glasses layer", ignored);
            }
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (handleUse(event.getEntity(), event.getHand())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (handleUse(event.getEntity(), event.getHand())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    private static boolean handleUse(net.minecraft.world.entity.player.Player player, InteractionHand hand) {
        if (!(player instanceof LocalPlayer local) || !local.level().isClientSide) return false;
        ItemStack stack = local.getItemInHand(hand);
        if (!stack.is(ModItems.IMMERSIVE_GLASSES.get())) return false;
        if (local.isShiftKeyDown()) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null) return false;

        ClientVideoScreen looked = ScreenLookup.lookingAt(local, mc);
        if (looked != null) {
            ClientVideoArea area = looked.area instanceof ClientVideoArea a ? a : null;
            openViewer(looked, area);
            return true;
        }
        ClientVideoArea area = ScreenLookup.areaAt(local);
        if (area == null) {
            local.displayClientMessage(Component.translatable("message.videoplayer_immersiveviewing.not_in_area").withStyle(ChatFormatting.YELLOW), true);
            return true;
        }
        List<ClientVideoScreen> screens = ScreenLookup.screensIn(area);
        if (screens.isEmpty()) {
            local.displayClientMessage(Component.translatable("screen.videoplayer_immersiveviewing.no_screen").withStyle(ChatFormatting.YELLOW), true);
            return true;
        }
        if (screens.size() == 1) {
            openViewer(screens.get(0), area);
        } else {
            mc.setScreen(new ScreenSelectScreen(area));
        }
        return true;
    }

    public static void openViewer(ClientVideoScreen screen, ClientVideoArea area) {
        Minecraft mc = Minecraft.getInstance();
        if (screen == null) return;
        ClientVideoArea a = area != null ? area : (screen.area instanceof ClientVideoArea ca ? ca : null);
        mc.setScreen(new ImmersiveScreenScreen(screen, a));
    }

    @SubscribeEvent
    public static void onNameTag(RenderNameTagEvent event) {
        if (event.getEntity() instanceof net.minecraft.world.entity.player.Player p && ClientState.isWatching(p.getUUID())) {
            Component watching = Component.translatable("entity.videoplayer_immersiveviewing.watching").withStyle(ChatFormatting.YELLOW);
            event.setContent(Component.empty().append(event.getOriginalContent()).append(Component.literal(" ")).append(watching));
        }
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !ClientState.isWatching(mc.player.getUUID())) return;
        if (event.getItemStack().is(ModItems.IMMERSIVE_GLASSES.get())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientState.clearAll();
        AudioExclusive.restore();
    }

    @SubscribeEvent
    public static void onClientTick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ImmersiveScreenScreen active = ClientState.activeScreen();
        if (active != null && mc.screen != active) {
            active.closeViewer(false);
        }
        if (mc.player == null || mc.level == null) {
            if (active != null) active.closeViewer(false);
            return;
        }
        if (active != null) {
            ClientVideoScreen target = active.target();
            if (target == null || target.area == null || !(target.area instanceof ClientVideoArea ca) || ca.removed || !com.github.squi2rel.vp.VideoPlayerClient.screens.contains(target)) {
                active.closeViewer(true);
                return;
            }
            if (mc.player.isDeadOrDying() || !target.area.inBounds(mc.player.position())) {
                active.closeViewer(target.area.inBounds(mc.player.position()) ? false : true);
            }
        }
    }
}
