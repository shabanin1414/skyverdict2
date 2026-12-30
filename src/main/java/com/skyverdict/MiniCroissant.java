package com.skyverdict;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Маленький круассан: гуляет и "заражает" землю шоколадом. Никого не атакует, не сохраняется в мире. */
public class MiniCroissant extends PathfinderMob {
    public MiniCroissant(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new WaterAvoidingRandomStrollGoal(this, 1.0));
        goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 8));
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        if (tickCount > 1200) discard(); // живут минуту
        else if (tickCount % 10 == 0 && onGround()) infect(level(), blockPosition().below());
    }

    /** Меняет только природную землю и песок, и только если это разрешено. */
    static void infect(Level level, BlockPos pos) {
        if (!SkyVerdict.CROISSANT_INFECT.get() || !level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) return;
        BlockState s = level.getBlockState(pos);
        if ((s.is(BlockTags.DIRT) || s.is(BlockTags.SAND)) && !s.is(Blocks.MUD) && level.getBlockState(pos.above()).isAir())
            level.setBlock(pos, Blocks.PACKED_MUD.defaultBlockState(), 3);
    }
}
