package com.skyverdict;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/** Круассан. Клавиша инвентаря (E) с ним в руке открывает его меню. */
public class CroissantItem extends Item {
    public CroissantItem(Properties props) {
        super(props);
    }

    @Override
    public Component getName(ItemStack stack) {
        return Lang.t("item.skyverdict.croissant");
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Lang.t("tooltip.skyverdict.croissant").withStyle(ChatFormatting.GOLD));
    }
}
