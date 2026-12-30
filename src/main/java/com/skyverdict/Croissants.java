package com.skyverdict;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/** Действия круассана на сервере. Клиенту не доверяем: все проверки и цель считаются здесь. */
@Mod.EventBusSubscriber(modid = SkyVerdict.ID)
public class Croissants {
    /** Где падают три круассана относительно цели (клиент рисует по тем же числам). */
    public static final int[][] SPOTS = {{0, 0}, {6, 3}, {-5, 5}};
    public static final int FALL = 60;
    private static final int MAX_MOBS = 24;

    private static class Rain {
        ServerLevel level;
        BlockPos target;
        int age;
    }

    private static final List<Rain> RAINS = new ArrayList<>();

    static void action(ServerPlayer player, int what) {
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof CroissantItem) || player.isSpectator()) return;
        if (what == 0) {
            if (!player.isCreative() && !player.getFoodData().needsFood()) return;
            player.getFoodData().eat(6, 0.6f);
            player.playNotifySound(SoundEvents.PLAYER_BURP, SoundSource.PLAYERS, 1f, 1f);
            if (!player.isCreative()) stack.shrink(1);
            return;
        }
        if (what != 1 || !SkyVerdict.ENABLED.get() || player.getCooldowns().isOnCooldown(stack.getItem())) return;
        if (!player.isCreative() && !player.hasPermissions(2)) {
            player.displayClientMessage(Lang.t("msg.skyverdict.denied"), true);
            return;
        }
        HitResult hit = player.pick(200, 1f, false);
        if (!(hit instanceof BlockHitResult block) || hit.getType() == HitResult.Type.MISS) {
            player.displayClientMessage(Lang.t("msg.skyverdict.no_target"), true);
            return;
        }
        player.getCooldowns().addCooldown(stack.getItem(), 300);
        Rain rain = new Rain();
        rain.level = player.serverLevel();
        rain.target = block.getBlockPos().above();
        RAINS.add(rain);
        for (ServerPlayer p : rain.level.players())
            if (p.blockPosition().closerThan(rain.target, 300)) Net.send(p, new Net.Msg(4, 0, rain.target));
        rain.level.playSound(null, rain.target, SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 4f, 1.6f);
    }

    @SubscribeEvent
    public static void tick(TickEvent.LevelTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.level instanceof ServerLevel level)) return;
        RAINS.removeIf(r -> {
            if (r.level != level || ++r.age < FALL) return false;
            for (int[] s : SPOTS) land(level, r.target.offset(s[0], 0, s[1]));
            return true;
        });
    }

    private static void land(ServerLevel level, BlockPos at) {
        if (!level.hasChunkAt(at)) return;
        BlockPos top = new BlockPos(at.getX(), level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ()), at.getZ());
        level.sendParticles(ParticleTypes.EXPLOSION, top.getX(), top.getY() + 1, top.getZ(), 6, 1.5, 0.5, 1.5, 0);
        level.playSound(null, top, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 2f, 1.3f);
        for (int x = -2; x <= 2; x++)
            for (int z = -2; z <= 2; z++)
                if (x * x + z * z <= 5) MiniCroissant.infect(level, top.offset(x, -1, z));
        if (!SkyVerdict.CROISSANT_MOBS.get()) return;
        int alive = level.getEntities(SkyVerdict.MINI.get(), m -> m.isAlive()).size();
        for (int i = 0; i < 4 && alive + i < MAX_MOBS; i++) {
            MiniCroissant m = SkyVerdict.MINI.get().create(level);
            if (m == null) return;
            m.moveTo(top.getX() + level.random.nextDouble(), top.getY() + 0.2, top.getZ() + level.random.nextDouble(),
                    level.random.nextFloat() * 360, 0);
            level.addFreshEntity(m);
        }
    }

    @SubscribeEvent
    public static void stop(ServerStoppingEvent e) {
        RAINS.clear();
    }
}
