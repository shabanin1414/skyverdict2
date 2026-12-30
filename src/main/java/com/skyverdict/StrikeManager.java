package com.skyverdict;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = SkyVerdict.ID)
public class StrikeManager {
    private static final List<Active> ACTIVE = new ArrayList<>();
    private static final int FLAGS = 2 | 16; // без обновления соседей - намного меньше лагов

    private enum Shape { BOWL, SHAFT, SPHERE, FROST, BLAST_WAVE, CUBE }

    public static void launch(ServerLevel level, ServerPlayer player, BlockPos target, Strike type) {
        ACTIVE.add(new Active(level, target, type, player.getUUID()));
        Net.send(player, new Net.Msg(0, type.ordinal(), target));
    }

    private static final List<Marked> MARKED = new ArrayList<>();

    /** Помечает моба, на которого смотрит игрок. */
    public static void mark(ServerPlayer player) {
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof AnimalRemoteItem) || !SkyVerdict.ENABLED.get()) return;
        if (player.getCooldowns().isOnCooldown(stack.getItem())) return;
        if (!player.isCreative() && !player.hasPermissions(2)) {
            player.displayClientMessage(Lang.t("msg.skyverdict.denied"), true);
            return;
        }
        ServerLevel level = player.serverLevel();
        Entity mob = aim(player);
        if (mob == null) {
            player.displayClientMessage(Lang.t("msg.skyverdict.no_animal"), true);
            return;
        }
        Glow.add(mob);
        level.playSound(null, mob.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 2f, 1.6f);
        MARKED.add(new Marked(level, mob, RemoteItem.mode(stack), player.getUUID()));
        player.getCooldowns().addCooldown(stack.getItem(), 100);
    }

    /** Моб, на которого смотрит игрок (сквозь стены не видит). */
    static Entity aim(ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        double reach = Math.sqrt(player.pick(100, 1f, false).getLocation().distanceToSqr(eye));
        Vec3 way = player.getViewVector(1f).scale(reach);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(player.level(), player, eye, eye.add(way),
                player.getBoundingBox().expandTowards(way).inflate(1), en -> en instanceof Mob && en.isAlive());
        return hit == null ? null : hit.getEntity();
    }

    private static class Marked {
        final ServerLevel level;
        final Entity mob;
        final Strike type;
        final UUID owner;
        int age;

        Marked(ServerLevel level, Entity mob, Strike type, UUID owner) {
            this.owner = owner;
            this.level = level;
            this.mob = mob;
            this.type = type;
        }

        boolean tick() {
            age++;
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, mob.getX(), mob.getY() + mob.getBbHeight() / 2, mob.getZ(),
                    8, mob.getBbWidth() / 2, mob.getBbHeight() / 2, mob.getBbWidth() / 2, 0.01);
            if (age % 20 == 0 && age < 60)
                level.playSound(null, mob.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 2f, 0.6f);
            if (age < 60) return false;
            Active blast = new Active(level, mob.blockPosition(), type, owner);
            blast.age = Strike.CUTSCENE - 1; // взрыв сразу, без катсцены
            ACTIVE.add(blast);
            Glow.remove(mob);
            return true;
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        MARKED.removeIf(Marked::tick);
        ACTIVE.removeIf(Active::tick);
    }

    @SubscribeEvent
    public static void stop(ServerStoppingEvent e) {
        ACTIVE.clear();
        MARKED.clear();
    }

    /** Одна воронка, которая копается по кольцам от центра, понемногу каждый тик. */
    private static class Dig {
        final ServerLevel level;
        final BlockPos c;
        final Shape shape;
        final int r;
        final Iterator<int[]> columns;
        int broken;

        Dig(ServerLevel level, BlockPos c, Shape shape, int r) {
            this.level = level;
            this.c = c;
            this.shape = shape;
            this.r = r;
            List<int[]> list = new ArrayList<>();
            for (int x = -r; x <= r; x++)
                for (int z = -r; z <= r; z++)
                    if (shape == Shape.CUBE || x * x + z * z <= r * r) list.add(new int[]{x, z});
            list.sort(Comparator.comparingInt(a -> a[0] * a[0] + a[1] * a[1]));
            columns = list.iterator();
        }

        /** Возвращает потраченную часть бюджета. */
        int run(int budget) {
            int used = 0;
            while (columns.hasNext() && used < budget) used += column(columns.next());
            return used;
        }

        private int column(int[] o) {
            int x = c.getX() + o[0], z = c.getZ() + o[1];
            if (!level.hasChunk(x >> 4, z >> 4)) return 1;
            double k = Math.sqrt(o[0] * o[0] + o[1] * o[1]) / r;
            int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
            int floor = level.getMinBuildHeight() + 5;
            RandomSource rnd = level.random;
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();

            if (shape == Shape.FROST || shape == Shape.BLAST_WAVE) {
                for (int y = top; y > Math.max(floor, top - 12); y--) {
                    BlockState s = level.getBlockState(p.set(x, y, z));
                    if (s.isAir()) continue;
                    if (s.getBlock() instanceof LeavesBlock || s.canBeReplaced() && s.getFluidState().isEmpty()) {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS);
                        continue;
                    }
                    if (shape == Shape.FROST) {
                        if (s.is(Blocks.WATER)) level.setBlock(p, Blocks.PACKED_ICE.defaultBlockState(), FLAGS);
                        else level.setBlock(p.above(), Blocks.SNOW_BLOCK.defaultBlockState(), FLAGS);
                    } else {
                        if (s.is(Blocks.GRASS_BLOCK)) level.setBlock(p, Blocks.COARSE_DIRT.defaultBlockState(), FLAGS);
                        if (rnd.nextInt(25) == 0) level.setBlock(p.above(), Blocks.FIRE.defaultBlockState(), FLAGS);
                    }
                    break;
                }
                return 14;
            }

            double curve = Math.sqrt(Math.max(0, 1 - k * k));
            int from, to;
            if (shape == Shape.SHAFT) {
                from = top;
                to = floor;
            } else if (shape == Shape.SPHERE) {
                from = c.getY() + (int) (r * curve);
                to = Math.max(floor, c.getY() - (int) (r * curve));
            } else if (shape == Shape.CUBE) {
                from = c.getY() + r;
                to = Math.max(floor, c.getY() - r);
            } else { // BOWL
                from = Math.min(top, c.getY() + r);
                to = Math.max(floor, c.getY() - (int) (r * 0.45 * curve));
            }
            int used = 1;
            for (int y = from; y >= to; y--) {
                BlockState s = level.getBlockState(p.set(x, y, z));
                used++;
                if (!s.isAir() && s.getDestroySpeed(level, p) >= 0) {
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS);
                    broken++;
                }
            }
            BlockState below = level.getBlockState(p.set(x, to - 1, z));
            if (!below.isAir() && below.getDestroySpeed(level, p) >= 0 && rnd.nextInt(3) == 0)
                level.setBlock(p, (rnd.nextBoolean() ? Blocks.MAGMA_BLOCK : Blocks.BLACKSTONE).defaultBlockState(), FLAGS);
            return used;
        }
    }

    private static class Active {
        final ServerLevel level;
        final BlockPos target;
        final Strike type;
        final int radius;
        final List<Dig> digs = new ArrayList<>();
        final UUID owner;
        int age, kills, broken;

        Active(ServerLevel level, BlockPos target, Strike type, UUID owner) {
            this.owner = owner;
            this.level = level;
            this.target = target;
            this.type = type;
            this.radius = Math.max(2, (int) (type.radius * SkyVerdict.RADIUS.get()));
        }

        boolean tick() {
            age++;
            int t = age - Strike.CUTSCENE; // t = 0 - момент удара
            if (t < 0) {
                if (age % 5 == 0) ring(ParticleTypes.END_ROD, Math.min(radius, 40), 1);
                return false;
            }
            if (t == 0) impact();
            effects(t);

            int budget = SkyVerdict.BLOCKS_PER_TICK.get();
            Iterator<Dig> it = digs.iterator();
            while (it.hasNext() && budget > 0) {
                Dig d = it.next();
                budget -= d.run(budget);
                if (!d.columns.hasNext()) {
                    broken += d.broken;
                    it.remove();
                }
            }
            int last = type.isHole() ? Math.max(200, type.pullTicks() + 20) : 200;
            if (t <= last || !digs.isEmpty()) return false;
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(owner);
            if (player != null) Rewards.award(player, kills, broken);
            return true;
        }

        private void impact() {
            shake();
            sound(SoundEvents.GENERIC_EXPLODE, 0.5f);
            sound(SoundEvents.LIGHTNING_BOLT_THUNDER, 0.6f);
            if (type.isHole()) send(3, target);
            else if (type != Strike.METEORS) blast(target);
            switch (type) {
                case SPEAR -> {
                    digs.add(new Dig(level, target, Shape.SHAFT, radius));
                    damage(radius + 4, 1000);
                }
                case BLACK_STAR, BLACK_HOLE, SINGULARITY, QUASAR -> {} // сначала затягивает, см. effects
                case TESSERACT -> {
                    digs.add(new Dig(level, target, Shape.CUBE, radius));
                    damage(radius + 4, 1000);
                }
                case METEORS -> {}
                case COMET -> {
                    digs.add(new Dig(level, target, Shape.BOWL, radius));
                    digs.add(new Dig(level, target, Shape.FROST, radius * 2));
                    damage(radius * 2, 40);
                }
                case ATOMIC, HYDROGEN -> {
                    digs.add(new Dig(level, target, Shape.BOWL, radius));
                    digs.add(new Dig(level, target, Shape.BLAST_WAVE, (int) (radius * 1.8)));
                    damage(radius * 2, type == Strike.HYDROGEN ? 1000 : 200);
                }
                // нейтронный: живое погибает, постройки остаются
                case NEUTRON -> damage(radius, 1000);
            }
        }

        private void effects(int t) {
            switch (type) {
                case SPEAR -> {
                    if (t < 60) for (int y = 0; y < 120; y += 3)
                        puff(ParticleTypes.END_ROD, 0, y, 0, 8, radius * 0.4, 0.02);
                }
                case METEORS -> {
                    if (t < 120 && t % 4 == 0) meteor();
                }
                case TESSERACT -> {
                    if (t < 80 && t % 4 == 0) cube();
                }
                case BLACK_STAR, BLACK_HOLE, SINGULARITY, QUASAR -> {
                    int end = type.pullTicks();
                    if (t < end) suck(t);
                    if (t == end) {
                        shake();
                        blast(target);
                        sound(SoundEvents.GENERIC_EXPLODE, 0.4f);
                        digs.add(new Dig(level, target, Shape.SPHERE, radius));
                        damage(radius + 10, 1000);
                    }
                }
                case COMET -> {
                    if (t < 80) puff(ParticleTypes.SNOWFLAKE, 0, 8, 0, 300, radius, 0.1);
                }
                case ATOMIC, HYDROGEN -> mushroom(t);
                case NEUTRON -> {
                    if (t < 60 && t % 3 == 0) ring(ParticleTypes.HAPPY_VILLAGER, radius * t / 60.0, 2);
                }
            }
        }

        /** Светящиеся рёбра вырезаемого куба. */
        private void cube() {
            for (int i = -radius; i <= radius; i += 2)
                for (int a = -1; a <= 1; a += 2)
                    for (int b = -1; b <= 1; b += 2) {
                        puff(ParticleTypes.END_ROD, i, a * radius, b * radius, 1, 0, 0);
                        puff(ParticleTypes.END_ROD, a * radius, i, b * radius, 1, 0, 0);
                        puff(ParticleTypes.END_ROD, a * radius, b * radius, i, 1, 0, 0);
                    }
        }

        private void meteor() {
            RandomSource rnd = level.random;
            int dx = rnd.nextInt(radius * 2 + 1) - radius;
            int dz = rnd.nextInt(radius * 2 + 1) - radius;
            BlockPos hit = level.getHeightmapPos(Heightmap.Types.WORLD_SURFACE, target.offset(dx, 0, dz)).below();
            for (int i = 0; i < 40; i++) // огненный след по диагонали
                puff(ParticleTypes.FLAME, hit.getX() - target.getX() + i, hit.getY() - target.getY() + i * 2,
                        hit.getZ() - target.getZ(), 4, 0.6, 0.02);
            int size = 4 + rnd.nextInt(5);
            blast(hit);
            digs.add(new Dig(level, hit, Shape.BOWL, size));
            digs.add(new Dig(level, hit, Shape.BLAST_WAVE, size + 4));
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, hit.getX(), hit.getY() + 2, hit.getZ(), 1, 0, 0, 0, 0);
            level.playSound(null, hit, SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, 6f, 0.8f);
            for (LivingEntity l : level.getEntitiesOfClass(LivingEntity.class, new AABB(hit).inflate(size + 2)))
                hurt(l, 30);
        }

        private void suck(int t) {
            Vec3 center = Vec3.atCenterOf(target.above(14));
            puff(ParticleTypes.SQUID_INK, 0, 14, 0, 200, 2 + t * 0.03, 0.01);
            puff(ParticleTypes.PORTAL, 0, 14, 0, 300, radius * 0.5, 1.0);
            for (LivingEntity l : level.getEntitiesOfClass(LivingEntity.class, new AABB(target).inflate(radius + 15))) {
                if (l instanceof ServerPlayer p && (p.isCreative() || p.isSpectator())) continue;
                l.setDeltaMovement(center.subtract(l.position()).normalize().scale(0.8));
                l.hurtMarked = true;
            }
            for (int i = 0; i < 12; i++) { // вырванные из земли блоки летят в дыру
                int dx = level.random.nextInt(radius * 2 + 1) - radius;
                int dz = level.random.nextInt(radius * 2 + 1) - radius;
                BlockPos p = level.getHeightmapPos(Heightmap.Types.WORLD_SURFACE, target.offset(dx, 0, dz)).below();
                BlockState s = level.getBlockState(p);
                if (s.isAir() || !s.getFluidState().isEmpty() || s.hasBlockEntity() || s.getDestroySpeed(level, p) < 0) continue;
                FallingBlockEntity fb = FallingBlockEntity.fall(level, p, s);
                fb.setNoGravity(true);
                fb.setDeltaMovement(center.subtract(fb.position()).normalize().scale(0.7));
                fb.hurtMarked = true;
                fb.time = 560; // исчезнет сам примерно через 2 секунды
                fb.dropItem = false;
            }
        }

        private void mushroom(int t) {
            if (t > 160 || t % 2 != 0) return;
            double h = Math.min(radius * 1.4, t * 0.9);
            for (double y = 0; y < h; y += 3)
                puff(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, 0, y, 0, 3, radius * 0.08, 0.01);
            puff(ParticleTypes.LARGE_SMOKE, 0, h, 0, 250, radius * 0.25, 0.05);
            puff(ParticleTypes.FLAME, 0, h, 0, 120, radius * 0.2, 0.05);
            if (t < 40) {
                puff(ParticleTypes.EXPLOSION_EMITTER, 0, 3, 0, 6, radius * 0.3, 0);
                ring(ParticleTypes.CLOUD, radius * 2.0 * t / 40, 2);
            }
        }

        private void ring(ParticleOptions type, double r, double y) {
            for (int i = 0; i < 90; i++) {
                double a = Math.PI * 2 * i / 90;
                puff(type, Math.cos(a) * r, y, Math.sin(a) * r, 1, 0, 0);
            }
        }

        /** Частицы, видимые издалека. */
        private void puff(ParticleOptions type, double dx, double dy, double dz, int count, double spread, double speed) {
            for (ServerPlayer p : level.players())
                level.sendParticles(p, type, true, target.getX() + dx, target.getY() + dy, target.getZ() + dz,
                        Math.max(1, count * SkyVerdict.PARTICLES.get() / 100), spread, spread, spread, speed);
        }

        private void sound(SoundEvent s, float pitch) {
            level.playSound(null, target, s, SoundSource.BLOCKS, 20f, pitch);
        }

        private void shake() {
            for (ServerPlayer p : level.players())
                if (p.blockPosition().closerThan(target, 500)) Net.send(p, new Net.Msg(1, type.ordinal(), target));
        }

        /** Сообщает клиентам точку взрыва (эффекты и физика рисуются у них). */
        private void blast(BlockPos at) {
            send(2, at);
        }

        private void send(int kind, BlockPos at) {
            for (ServerPlayer p : level.players())
                if (p.blockPosition().closerThan(at, 500)) Net.send(p, new Net.Msg(kind, type.ordinal(), at));
        }

        private void hurt(LivingEntity l, float amount) {
            boolean alive = l.isAlive();
            l.hurt(level.damageSources().explosion(null, null), amount);
            if (alive && !l.isAlive() && !(l instanceof ServerPlayer)) kills++;
        }

        private void damage(int r, float amount) {
            for (LivingEntity l : level.getEntitiesOfClass(LivingEntity.class, new AABB(target).inflate(r)))
                hurt(l, amount);
        }
    }
}
