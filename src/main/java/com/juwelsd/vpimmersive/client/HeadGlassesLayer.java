package com.juwelsd.vpimmersive.client;

import com.juwelsd.vpimmersive.item.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/** Renders the Immersive Viewing glasses on a player's head using code-drawn geometry (only at the eyes, nothing behind the head). */
public class HeadGlassesLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final ResourceLocation TEX =
            ResourceLocation.fromNamespaceAndPath("videoplayer_immersiveviewing", "textures/item/immersive_glasses.png");
    // UV regions inside the 16x16 hand-drawn texture
    private static final float[] UV_FRAME = {2f / 16f, 5f / 16f, 14f / 16f, 11f / 16f};
    private static final float[] UV_RED = {3f / 16f, 7f / 16f, 7f / 16f, 9f / 16f};
    private static final float[] UV_BLUE = {8f / 16f, 7f / 16f, 12f / 16f, 9f / 16f};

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
        // Coordinates below are in player-model pixels (8 px head = 0.5 blocks); convert to blocks.
        pose.scale(1f / 16f, 1f / 16f, 1f / 16f);
        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(TEX));
        PoseStack.Pose p = pose.last();
        // Player head box in model pixels: x -4..4, y -8..0, z -4..4, front at z=-4.
        // Frame: top bar, bottom rims, sides, bridge (all just in front of the face).
        float z1 = -4.55f, z2 = -3.95f;
        box(vc, p, packedLight, -4.2f, -3.2f, z1, 4.2f, -2.3f, z2, UV_FRAME);   // top bar
        box(vc, p, packedLight, -4.2f, -5.4f, z1, -0.3f, -4.8f, z2, UV_FRAME);  // left bottom rim
        box(vc, p, packedLight, 0.3f, -5.4f, z1, 4.2f, -4.8f, z2, UV_FRAME);    // right bottom rim
        box(vc, p, packedLight, -4.2f, -5.4f, z1, -3.5f, -2.3f, z2, UV_FRAME);  // left side
        box(vc, p, packedLight, 3.5f, -5.4f, z1, 4.2f, -2.3f, z2, UV_FRAME);    // right side
        box(vc, p, packedLight, -0.3f, -4.6f, z1, 0.3f, -3.2f, z2, UV_FRAME);   // bridge
        // Lenses: left red, right blue (player's left is +x when facing -z from behind; visually left on screen = -x)
        box(vc, p, packedLight, -3.5f, -4.8f, z1 + 0.05f, -0.3f, -3.2f, z2 - 0.05f, UV_RED);
        box(vc, p, packedLight, 0.3f, -4.8f, z1 + 0.05f, 3.5f, -3.2f, z2 - 0.05f, UV_BLUE);
        // Short temples: only forward half of the head side, never reaching the back.
        box(vc, p, packedLight, -4.2f, -4.3f, -3.9f, -3.7f, -3.6f, 0.5f, UV_FRAME);
        box(vc, p, packedLight, 3.7f, -4.3f, -3.9f, 4.2f, -3.6f, 0.5f, UV_FRAME);
        pose.popPose();
    }

    private static void box(VertexConsumer vc, PoseStack.Pose p, int light,
                            float x1, float y1, float z1, float x2, float y2, float z2, float[] uv) {
        float u1 = uv[0], v1 = uv[1], u2 = uv[2], v2 = uv[3];
        // North (front, -z)
        quad(vc, p, light, x2, y1, z1, x1, y1, z1, x1, y2, z1, x2, y2, z1, u1, v2, u2, v1, 0, 0, -1);
        // South (+z)
        quad(vc, p, light, x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2, u1, v2, u2, v1, 0, 0, 1);
        // West (-x)
        quad(vc, p, light, x1, y1, z1, x1, y1, z2, x1, y2, z2, x1, y2, z1, u1, v2, u2, v1, -1, 0, 0);
        // East (+x)
        quad(vc, p, light, x2, y1, z2, x2, y1, z1, x2, y2, z1, x2, y2, z2, u1, v2, u2, v1, 1, 0, 0);
        // Up (+y)
        quad(vc, p, light, x1, y2, z1, x2, y2, z1, x2, y2, z2, x1, y2, z2, u1, v1, u2, v2, 0, 1, 0);
        // Down (-y)
        quad(vc, p, light, x1, y1, z2, x2, y1, z2, x2, y1, z1, x1, y1, z1, u1, v1, u2, v2, 0, -1, 0);
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose p, int light,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz,
                             float u1, float v1, float u2, float v2, float nx, float ny, float nz) {
        v(vc, p, light, ax, ay, az, u1, v1, nx, ny, nz);
        v(vc, p, light, bx, by, bz, u2, v1, nx, ny, nz);
        v(vc, p, light, cx, cy, cz, u2, v2, nx, ny, nz);
        v(vc, p, light, dx, dy, dz, u1, v2, nx, ny, nz);
    }

    private static void v(VertexConsumer vc, PoseStack.Pose p, int light,
                          float x, float y, float z, float u, float v, float nx, float ny, float nz) {
        vc.addVertex(p, x, y, z).setColor(255, 255, 255, 255).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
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
