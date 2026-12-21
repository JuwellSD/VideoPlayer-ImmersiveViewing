package com.juwelsd.vpimmersive.client;

import com.juwelsd.vpimmersive.item.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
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
 * Renders the Immersive Viewing glasses on a player's head through the normal item renderer,
 * so the Blockbench model's display.head transform (translation/rotation/scale) applies.
 */
public class HeadGlassesLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    public HeadGlassesLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffer, int packedLight, AbstractClientPlayer player,
                       float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        ItemStack glasses = glassesOn(player);
        if (glasses.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        pose.pushPose();
        getParentModel().head.translateAndRotate(pose);
        if (glasses.is(ModItems.IMMERSIVE_GLASSES.get())) {
            // Render the 3D model with the block-item transform path (no head 0.5x scaling).
            mc.getItemRenderer().renderStatic(glasses, ItemDisplayContext.FIXED, packedLight,
                    OverlayTexture.NO_OVERLAY, pose, buffer, player.level(), player.getId());
        } else {
            // Other head items (e.g. vanilla armor) keep normal HEAD transforms.
            mc.getItemRenderer().renderStatic(glasses, ItemDisplayContext.HEAD, packedLight,
                    OverlayTexture.NO_OVERLAY, pose, buffer, player.level(), player.getId());
        }
        pose.popPose();
    }

    public static ItemStack glassesOn(AbstractClientPlayer player) {
        try {
            ItemStack curio = firstCurioGlasses(player);
            if (!curio.isEmpty()) return curio;
        } catch (Throwable ignored) {
        }
        ItemStack helmet = player.getItemBySlot(EquipmentSlot.HEAD);
        if (helmet.is(ModItems.IMMERSIVE_GLASSES.get())) return helmet;
        // Do not render vanilla armor/custom head items twice (vanilla CustomHeadLayer handles them).
        // While watching, always show glasses on the head even if they were only held in hand.
        if (ClientState.isWatching(player.getUUID())) return new ItemStack(ModItems.IMMERSIVE_GLASSES.get());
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
