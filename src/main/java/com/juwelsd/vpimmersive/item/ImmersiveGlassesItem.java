package com.juwelsd.vpimmersive.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Equipable;

import java.util.List;

public class ImmersiveGlassesItem extends Item implements Equipable {
    public ImmersiveGlassesItem(Properties properties) {
        super(properties);
    }

    @Override
    public EquipmentSlot getEquipmentSlot() {
        return EquipmentSlot.HEAD;
    }

    @Override
    public Holder<net.minecraft.sounds.SoundEvent> getEquipSound() {
        return SoundEvents.ARMOR_EQUIP_LEATHER.value();
    }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        return true;
    }

    @Override
    public int getEnchantmentValue() {
        return 15;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.videoplayer_immersiveviewing.immersive_glasses.tooltip").withStyle(ChatFormatting.GRAY));
    }
}
