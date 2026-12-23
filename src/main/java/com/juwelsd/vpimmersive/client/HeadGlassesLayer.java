package com.juwelsd.vpimmersive.client;

import com.juwelsd.vpimmersive.item.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Renders the Immersive Viewing glasses on a player's head when worn in a Curios slot or while
 * watching. Glasses in the vanilla helmet slot are already drawn by vanilla CustomHeadLayer,
 * so they are skipped here to avoid a duplicate pair.
 */
public class HeadGlassesLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    public HeadGlassesLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffer, int packedLight, AbstractClientPlayer player,
                       float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        Minecraft mc = Minecraft.getInstance();
        // VR renders the local player's own body close to the camera; never draw our synthetic /
        // Curios head glasses on the local player there (helmet-slot glasses are still drawn by
        // vanilla CustomHeadLayer and are untouched).
        if (VrBridge.isVrActive() && player == mc.player) return;
        ItemStack glasses = glassesOn(player);
        if (glasses.isEmpty()) return;
        pose.pushPose();
        getParentModel().head.translateAndRotate(pose);
        // Match vanilla CustomHeadLayer's head-item placement so the model's display.head transform
        // (authored in Blockbench against the vanilla head render space) lands at the right size/spot.
        pose.translate(0.0f, -0.25f, 0.0f);
        pose.mulPose(Axis.YP.rotationDegrees(180.0f));
        pose.scale(0.625f, -0.625f, -0.625f);
        mc.getItemRenderer().renderStatic(glasses, ItemDisplayContext.HEAD, packedLight,
                OverlayTexture.NO_OVERLAY, pose, buffer, player.level(), player.getId());
        pose.popPose();
    }

    /** Glasses to render ourselves: Curios slot or watching. Vanilla HEAD slot is left to CustomHeadLayer. */
    public static ItemStack glassesOn(AbstractClientPlayer player) {
        try {
            ItemStack curio = firstCurioGlasses(player);
            if (!curio.isEmpty()) return curio;
        } catch (Throwable ignored) {
        }
        if (ClientState.isWatching(player.getUUID())) {
            ItemStack helmet = player.getItemBySlot(EquipmentSlot.HEAD);
            if (helmet.is(ModItems.IMMERSIVE_GLASSES.get())) return ItemStack.EMPTY; // vanilla layer draws it
            return new ItemStack(ModItems.IMMERSIVE_GLASSES.get());
        }
        return ItemStack.EMPTY;
    }

    private static ItemStack firstCurioGlasses(AbstractClientPlayer player) {
        if (!net.neoforged.fml.ModList.get().isLoaded("curios")) return ItemStack.EMPTY;
        return CuriosCompat.findGlasses(player);
    }

    public static boolean isWearing(AbstractClientPlayer player) {
        return !glassesOn(player).isEmpty();
    }
}
