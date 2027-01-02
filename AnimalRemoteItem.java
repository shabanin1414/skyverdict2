package com.skyverdict;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/** Пульт для животных: навести и нажать F. */
public class AnimalRemoteItem extends RemoteItem {
    public AnimalRemoteItem(Properties props) {
        super(props);
    }

    @Override
    public Component getName(ItemStack stack) {
        return Lang.t("item.skyverdict.animal_remote");
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) player.displayClientMessage(Lang.t("tooltip.skyverdict.animal_remote"), true);
        return InteractionResultHolder.success(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        Strike s = Strike.byIndex(stack.hasTag() ? stack.getTag().getInt("mode") : 0);
        lines.add(Lang.t("strike.skyverdict." + s.id).withStyle(ChatFormatting.GOLD));
        lines.add(Lang.t("tooltip.skyverdict.animal_remote").withStyle(ChatFormatting.GRAY));
    }
}
