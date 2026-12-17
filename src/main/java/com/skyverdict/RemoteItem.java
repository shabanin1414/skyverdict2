package com.skyverdict;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import javax.annotation.Nullable;
import java.util.List;

public class RemoteItem extends Item {
    public RemoteItem(Properties props) {
        super(props);
    }

    private static Strike mode(ItemStack stack) {
        return Strike.byIndex(stack.getOrCreateTag().getInt("mode"));
    }

    private static Component name(Strike s) {
        return Component.translatable("strike.skyverdict." + s.id);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) return InteractionResultHolder.success(stack);

        if (player.isShiftKeyDown()) {
            stack.getOrCreateTag().putInt("mode", mode(stack).ordinal() + 1);
            player.displayClientMessage(name(mode(stack)).copy().withStyle(ChatFormatting.GOLD), true);
            level.playSound(null, player.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 1f, 1.4f);
            return InteractionResultHolder.consume(stack);
        }
        // На сервере: только творческий режим или оператор, чтобы никто не стёр чужую базу
        if (!player.isCreative() && !player.hasPermissions(2)) {
            player.displayClientMessage(Component.translatable("msg.skyverdict.denied"), true);
            return InteractionResultHolder.fail(stack);
        }
        HitResult hit = player.pick(300, 1f, false);
        if (!(hit instanceof BlockHitResult block) || hit.getType() == HitResult.Type.MISS) {
            player.displayClientMessage(Component.translatable("msg.skyverdict.no_target"), true);
            return InteractionResultHolder.fail(stack);
        }
        StrikeManager.launch((ServerLevel) level, (ServerPlayer) player, block.getBlockPos(), mode(stack));
        player.getCooldowns().addCooldown(this, Strike.CUTSCENE + 100);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(name(Strike.byIndex(stack.hasTag() ? stack.getTag().getInt("mode") : 0)).copy().withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable("tooltip.skyverdict.remote").withStyle(ChatFormatting.GRAY));
    }
}
