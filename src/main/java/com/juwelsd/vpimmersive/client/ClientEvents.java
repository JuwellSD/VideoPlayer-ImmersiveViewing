package com.juwelsd.vpimmersive.client;

import com.github.squi2rel.vp.video.ClientVideoArea;
import com.github.squi2rel.vp.video.ClientVideoScreen;
import com.juwelsd.vpimmersive.ImmersiveViewingMod;
import com.juwelsd.vpimmersive.item.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.List;

public final class ClientEvents {
    private ClientEvents() {}

    @SubscribeEvent
    public static void onRenderLevelStage(net.neoforged.neoforge.client.event.RenderLevelStageEvent event) {
        VrBridge.onRenderLevelStage(event);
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

    private static void applyMoveInput(net.minecraft.client.player.Input input, float forward, float left) {
        input.forwardImpulse = forward;
        input.leftImpulse = left;
        input.up = forward > 0f;
        input.down = forward < 0f;
        input.left = left > 0f;
        input.right = left < 0f;
        input.jumping = false;
        input.shiftKeyDown = false;
    }

    private static void clearMoveInput(net.minecraft.client.player.Input input) {
        applyMoveInput(input, 0f, 0f);
    }

    /** Movement handling while the immersive screen owns input. */
    @SubscribeEvent
    public static void onMoveInput(net.neoforged.neoforge.client.event.MovementInputUpdateEvent event) {
        ImmersiveScreenScreen active = ClientState.activeScreen();
        if (active == null || !(event.getEntity() instanceof LocalPlayer)) return;
        var input = event.getInput();
        if (VrBridge.isVrActive()) {
            // Vivecraft skips its own stick polling whenever a Screen is open, so drive movement
            // ourselves from the left thumbstick when the player enabled "allow move".
            if (active.allowsMove()) {
                float[] mv = VrBridge.sampleMove();
                if (mv != null && (mv[0] != 0f || mv[1] != 0f)) {
                    applyMoveInput(input, mv[0], mv[1]);
                } else {
                    clearMoveInput(input);
                }
            } else {
                clearMoveInput(input);
            }
            return;
        }
        if (!active.isObservingHold()) return;
        // Desktop observe hold: WASD movement is always available (independent of the VR-only
        // "allow movement" toggle), while every other shortcut is blocked by the Screen.
        applyMoveInput(input, active.moveForward(), active.moveLeft());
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
            if (renderer instanceof PlayerRenderer pr) {
                replaceHandLayer(pr, new WatchingHandsLayer((RenderLayerParent) pr, event.getContext().getItemInHandRenderer()));
            }
            if (renderer instanceof LivingEntityRenderer<?, ?> ler) {
                addLayer(ler, new HeadGlassesLayer((RenderLayerParent) renderer));
            }
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void addLayer(LivingEntityRenderer ler, RenderLayer layer) {
        try {
            java.lang.reflect.Method m = LivingEntityRenderer.class.getDeclaredMethod("addLayer", RenderLayer.class);
            m.setAccessible(true);
            m.invoke(ler, layer);
        } catch (Throwable t) {
            try {
                java.lang.reflect.Field f = LivingEntityRenderer.class.getDeclaredField("layers");
                f.setAccessible(true);
                ((List<RenderLayer>) f.get(ler)).add(layer);
            } catch (Throwable ignored) {
                ImmersiveViewingMod.LOGGER.warn("Failed to add head glasses layer", ignored);
            }
        }
    }

    /** Swap the vanilla PlayerItemInHandLayer for one that hides held items while its owner is watching. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void replaceHandLayer(LivingEntityRenderer ler, RenderLayer replacement) {
        try {
            java.lang.reflect.Field f = LivingEntityRenderer.class.getDeclaredField("layers");
            f.setAccessible(true);
            List<RenderLayer> layers = (List<RenderLayer>) f.get(ler);
            for (int i = 0; i < layers.size(); i++) {
                if (layers.get(i) instanceof PlayerItemInHandLayer) {
                    layers.set(i, replacement);
                    return;
                }
            }
            ImmersiveViewingMod.LOGGER.warn("PlayerItemInHandLayer not found; held items will not be hidden while watching");
        } catch (Throwable t) {
            ImmersiveViewingMod.LOGGER.warn("Failed to replace player hand layer", t);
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

    @SuppressWarnings({"unchecked", "rawtypes"})
    @SubscribeEvent
    public static void onNameTag(RenderNameTagEvent event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.player.Player p) || !ClientState.isWatching(p.getUUID())) return;
        try {
            var canRender = event.canRender();
            if (canRender.isFalse()) return;
            if (canRender.isDefault() && !rendererShouldShowName(event.getEntityRenderer(), p)) return;
            Minecraft mc = Minecraft.getInstance();
            var dispatcher = mc.getEntityRenderDispatcher();
            if (dispatcher.distanceToSqr(p) > 4096.0) return;
            Vec3 attach = p.getAttachments().getNullable(EntityAttachment.NAME_TAG, 0, p.getViewYRot(event.getPartialTick()));
            if (attach == null) return;
            PoseStack pose = event.getPoseStack();
            pose.pushPose();
            pose.translate(attach.x, attach.y + 0.5, attach.z);
            pose.mulPose(dispatcher.cameraOrientation());
            pose.scale(0.025f, -0.025f, 0.025f);
            // Second line under the vanilla name tag: one blank gap, then 75% size text.
            pose.translate(0f, 10.5f, 0f);
            pose.scale(0.75f, 0.75f, 1f);
            Component text = Component.translatable("entity.videoplayer_immersiveviewing.watching").withStyle(ChatFormatting.YELLOW);
            Font font = event.getEntityRenderer().getFont();
            float x = -font.width(text) / 2f;
            int bg = ((int) (mc.options.getBackgroundOpacity(0.25f) * 255f)) << 24;
            var matrix = pose.last().pose();
            var buffer = event.getMultiBufferSource();
            font.drawInBatch(text, x, 0f, 0x20FFFFFF, false, matrix, buffer, Font.DisplayMode.SEE_THROUGH, bg, event.getPackedLight());
            font.drawInBatch(text, x, 0f, 0xFFFFFFFF, false, matrix, buffer, Font.DisplayMode.NORMAL, 0, event.getPackedLight());
            pose.popPose();
        } catch (Throwable ignored) {
        }
    }

    private static boolean rendererShouldShowName(net.minecraft.client.renderer.entity.EntityRenderer<?> renderer, net.minecraft.world.entity.Entity entity) {
        try {
            java.lang.reflect.Method m = net.minecraft.client.renderer.entity.EntityRenderer.class.getDeclaredMethod("shouldShowName", net.minecraft.world.entity.Entity.class);
            m.setAccessible(true);
            Object r = m.invoke(renderer, entity);
            return r instanceof Boolean b && b;
        } catch (Throwable t) {
            return !entity.isInvisible();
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

    private static boolean isSkipVoteBroadcast(net.minecraft.network.chat.Component message) {
        if (message == null) return false;
        if (message.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                && "message.videoplayer.skip_vote_broadcast".equals(tc.getKey())) {
            return true;
        }
        for (net.minecraft.network.chat.Component sibling : message.getSiblings()) {
            if (isSkipVoteBroadcast(sibling)) return true;
        }
        return false;
    }

    /**
     * Collects chat/system messages for the immersive chat bar, and mirrors VideoPlayer's own
     * skip-vote broadcast into the top notice slot (chat is covered by the viewer).
     */
    @SubscribeEvent
    public static void onChatReceived(net.neoforged.neoforge.client.event.ClientChatReceivedEvent event) {
        try {
            // Action-bar overlay messages are not part of the chat box.
            if (event instanceof net.neoforged.neoforge.client.event.ClientChatReceivedEvent.System sys && sys.isOverlay()) {
                return;
            }
            ImmersiveScreenScreen active = ClientState.activeScreen();
            if (active == null) return;
            net.minecraft.network.chat.Component message = event.getMessage();
            // Messages with a bound chat type come from player-originated chat (chat, /say, /msg,
            // team, emote); system messages have no bound chat type.
            active.addChatMessage(message, event.getBoundChatType() == null);
            if (isSkipVoteBroadcast(message)) {
                ImmersiveScreenScreen.showExternalNotice(message.getString());
            }
        } catch (Throwable ignored) {
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientState.clearAll();
        ImmersiveScreenScreen.restoreVanillaGui();
        ImmersiveScreenScreen.clearLocalPause();
        AudioExclusive.restore();
    }

    @SubscribeEvent
    public static void onClientTick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ImmersiveScreenScreen.tickLocalPause(mc);
        ImmersiveScreenScreen active = ClientState.activeScreen();
        if (active == null) ImmersiveScreenScreen.restoreVanillaGui();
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
