package com.juwelsd.vpimmersive.client;

import com.juwelsd.vpimmersive.item.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** Renders the Immersive Viewing glasses on a player's head (Curios head slot, vanity wear, or watching). */
public class HeadGlassesLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    public HeadGlassesLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffer, int packedLight, AbstractClientPlayer player,
                       float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        ItemStack glasses = glassesOn(player);
        if (glasses.isEmpty()) return;
        pose.pushPose();
        getParentModel().head.translateAndRotate(pose);
        // Render the dedicated 3D head model directly at the front of the head, facing forward (-z).
        // Only the front and top area is used; the side arms are short so nothing shows behind the head.
        pose.translate(0.0f, 0.0f, -0.25f);
        pose.scale(0.625f, -0.625f, -0.625f);
        net.minecraft.client.resources.model.ModelResourceLocation headModel =
                net.minecraft.client.resources.model.ModelResourceLocation.inventory(
                        net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                                "videoplayer_immersiveviewing", "immersive_glasses_3d"));
        var baked = net.minecraft.client.Minecraft.getInstance().getModelManager().getModel(headModel);
        var mc = net.minecraft.client.Minecraft.getInstance();
        var renderer = mc.getItemRenderer();
        var bufferSource = mc.renderBuffers().bufferSource();
        renderer.render(glasses, ItemDisplayContext.HEAD, false, pose,
                bufferSource, packedLight, OverlayTexture.NO_OVERLAY, baked);
        bufferSource.endBatch();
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
