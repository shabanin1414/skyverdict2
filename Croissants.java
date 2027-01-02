package com.skyverdict;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Действия круассана на сервере. Клиенту не доверяем: все проверки и точка падения считаются здесь. */
@Mod.EventBusSubscriber(modid = SkyVerdict.ID)
public class Croissants {
    /** Где падают три круассана относительно цели (клиент рисует по тем же числам). */
    public static final int[][] SPOTS = {{0, 0}, {6, 3}, {-5, 5}};
    public static final int FALL = 60;
    /** Через столько тиков после броска круассан открыт и кнопка "Огонь" работает. */
    public static final int READY = 50;
    public static final int GROUND = 0, HOLE = 1, AIR = 2, FIRED = 3;
    private static final int MAX_MOBS = 24;

    private static class Rain {
        ServerLevel level;
        BlockPos target;
        int age;
    }

    private static class Deploy {
        ServerLevel level;
        BlockPos pos;
        int age;
    }

    private static final List<Rain> RAINS = new ArrayList<>();
    private static final Map<UUID, Deploy> DEPLOYED = new HashMap<>();

    /** what: 0 - съесть, 2 - бросить (открыть), 3 - огонь. */
    static void action(ServerPlayer player, int what) {
        if (player.isSpectator()) return;
        if (what == 3) {
            fire(player);
            return;
        }
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof CroissantItem)) return;
        if (what == 0) {
            if (!player.isCreative() && !player.getFoodData().needsFood()) return;
            player.getFoodData().eat(6, 0.6f);
            player.playNotifySound(SoundEvents.PLAYER_BURP, SoundSource.PLAYERS, 1f, 1f);
            if (!player.isCreative()) stack.shrink(1);
        } else if (what == 2 && allowedToFire(player) && !player.getCooldowns().isOnCooldown(stack.getItem())) {
            player.getCooldowns().addCooldown(stack.getItem(), 100);
            deploy(player);
        }
    }

    private static boolean allowedToFire(ServerPlayer player) {
        if (!SkyVerdict.ENABLED.get()) return false;
        if (player.isCreative() || player.hasPermissions(2)) return true;
        player.displayClientMessage(Lang.t("msg.skyverdict.denied"), true);
        return false;
    }

    /** Круассан летит туда, куда смотрит игрок: на землю, в яму (щупальца) или зависает в воздухе (реактор). */
    private static void deploy(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        HitResult hit = player.pick(24, 1f, false);
        BlockPos pos = hit instanceof BlockHitResult b && hit.getType() != HitResult.Type.MISS
                ? b.getBlockPos().relative(b.getDirection())
                : BlockPos.containing(player.getEyePosition().add(player.getViewVector(1f).scale(10)));
        BlockPos down = pos;
        for (int i = 0; i < 6 && empty(level, down.below()); i++) down = down.below();
        Deploy d = new Deploy();
        d.level = level;
        int mode;
        if (empty(level, down.below())) {
            mode = AIR;
            d.pos = pos;
        } else {
            mode = enclosed(level, down) ? HOLE : GROUND;
            d.pos = down;
        }
        DEPLOYED.put(player.getUUID(), d);
        send(level, d.pos, new Net.Deploy(mode, d.pos, player.getId()));
    }

    private static boolean empty(Level level, BlockPos p) {
        return level.getBlockState(p).getCollisionShape(level, p).isEmpty();
    }

    /** Яма: со всех четырёх сторон не дальше двух блоков есть стена. */
    private static boolean enclosed(Level level, BlockPos p) {
        for (Direction d : Direction.Plane.HORIZONTAL)
            if (empty(level, p.relative(d, 1)) && empty(level, p.relative(d, 2))) return false;
        return true;
    }

    private static void fire(ServerPlayer player) {
        Deploy d = DEPLOYED.get(player.getUUID());
        if (d == null || d.level != player.serverLevel() || d.age < READY - 5
                || player.blockPosition().distSqr(d.pos) > 64 * 64 || !allowedToFire(player)) return;
        DEPLOYED.remove(player.getUUID());
        Rain rain = new Rain();
        rain.level = d.level;
        rain.target = d.pos;
        RAINS.add(rain);
        send(d.level, d.pos, new Net.Deploy(FIRED, d.pos, player.getId()));
        for (ServerPlayer p : d.level.players())
            if (p.blockPosition().closerThan(d.pos, 300)) Net.send(p, new Net.Msg(4, 0, d.pos));
        d.level.playSound(null, d.pos, SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 4f, 1.6f);
    }

    private static void send(ServerLevel level, BlockPos at, Net.Deploy msg) {
        for (ServerPlayer p : level.players())
            if (p.blockPosition().closerThan(at, 300)) Net.send(p, msg);
    }

    @SubscribeEvent
    public static void tick(TickEvent.LevelTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.level instanceof ServerLevel level)) return;
        DEPLOYED.values().removeIf(d -> d.level == level && ++d.age > 1200);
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
        DEPLOYED.clear();
    }
}
