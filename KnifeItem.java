package com.skyverdict;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/** Нож: быстрое оружие ближнего боя со следом разреза. */
public class KnifeItem extends SwordItem {
    public KnifeItem(Properties props) {
        super(Tiers.IRON, 2, -1.2f, props);
    }

    @Override
    public Component getName(ItemStack stack) {
        return Lang.t("item.skyverdict.knife");
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Lang.t("tooltip.skyverdict.knife").withStyle(ChatFormatting.GRAY));
    }
}
