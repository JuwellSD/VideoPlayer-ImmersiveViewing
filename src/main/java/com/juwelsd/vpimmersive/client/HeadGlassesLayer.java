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
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Renders the Immersive Viewing glasses on a player's head using the Blockbench model
 * (display.head transform in immersive_glasses_3d.json controls position/rotation/scale).
 */
public class HeadGlassesLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final ResourceLocation MODEL_ID =
            ResourceLocation.fromNamespaceAndPath("videoplayer_immersiveviewing", "immersive_glasses_3d");
    private static final ModelResourceLocation HEAD_MODEL = ModelResourceLocation.inventory(MODEL_ID);

    public HeadGlassesLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffer, int packedLight, AbstractClientPlayer player,
                       float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        ItemStack glasses = glassesOn(player);
        if (glasses.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        BakedModel model = mc.getModelManager().getModel(HEAD_MODEL);
        pose.pushPose();
        getParentModel().head.translateAndRotate(pose);
        mc.getItemRenderer().render(glasses, ItemDisplayContext.HEAD, false, pose, buffer, packedLight,
                OverlayTexture.NO_OVERLAY, model);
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
