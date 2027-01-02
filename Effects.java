package com.skyverdict.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.skyverdict.AnimalRemoteItem;
import com.skyverdict.Croissants;
import com.skyverdict.Settings;
import com.skyverdict.SkyVerdict;
import com.skyverdict.Strike;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.Blocks;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** Всё, что рисуется в мире на клиенте: взрывы, осколки, регдолл, мягкие тела, замедление, рамка цели. */
@Mod.EventBusSubscriber(modid = SkyVerdict.ID, value = Dist.CLIENT)
public class Effects {
    private static final Random RND = new Random();
    private static final List<Blast> BLASTS = new ArrayList<>();
    private static final List<Shard> SHARDS = new ArrayList<>();
    private static final List<Doll> DOLLS = new ArrayList<>();
    private static final List<Jelly> JELLIES = new ArrayList<>();
    private static final List<Victim> VICTIMS = new ArrayList<>();
    private static final Set<Integer> HIDDEN = new HashSet<>();

    private static final List<Hole> HOLES = new ArrayList<>();

    /** Круассаны, падающие с орбиты: {x, y, z, возраст}. */
    private static final List<double[]> RAINS = new ArrayList<>();

    private static ClientLevel world;
    private static float accumulator;
    private static int slowTicks, slowTotal, clock;

    private static class Blast {
        final double x, y, z;
        final int color;
        final float r;
        float age;
        final double[][] sparks;

        Blast(Vec3 p, int color, float r) {
            x = p.x;
            y = p.y;
            z = p.z;
            this.color = color;
            this.r = r;
            sparks = new double[Settings.PRESET.get() == 2 ? 320 : new int[]{30, 70, 140}[Settings.QUALITY.get()]][];
            for (int i = 0; i < sparks.length; i++) {
                double a = RND.nextDouble() * Math.PI * 2, up = 0.2 + RND.nextDouble() * 1.3;
                double speed = r * (0.04 + RND.nextDouble() * 0.09);
                sparks[i] = new double[]{Math.cos(a) * speed, up * speed, Math.sin(a) * speed};
            }
        }
    }

    private static class Hole {
        final Vec3 at;
        final Strike type;
        int age;

        Hole(Vec3 at, Strike type) {
            this.at = at;
            this.type = type;
        }

        /** Растёт при появлении, дрожит и сжимается перед взрывом. */
        double size(float partial) {
            double t = age + partial, left = type.pullTicks() - t;
            double base = Mth.clamp(type.radius * 0.12, 2, 6);
            double grow = Math.min(1, t / 30) * Math.min(1, Math.max(0, left) / 12);
            return base * grow * (1 + 0.06 * Math.sin(t * 0.7));
        }
    }

    private static class Shard {
        final Phys.Rigid body;
        float life, light = 1;
        TextureAtlasSprite sprite;
        int tint;

        Shard(Phys.Rigid body, float life) {
            this.body = body;
            this.life = life;
        }
    }

    private static class Doll {
        Phys.Verlet body;
        int[][] bones;
        float[] width;
        int color;
        float life;
    }

    private static class Jelly {
        Phys.Verlet body;
        int color;
        float life;
    }

    private static class Victim {
        final LivingEntity mob;
        final Vec3 from;
        final float power;
        int wait = 40;

        Victim(LivingEntity mob, Vec3 from, float power) {
            this.mob = mob;
            this.from = from;
            this.power = power;
        }
    }

    private static boolean solid(double x, double y, double z) {
        BlockPos p = BlockPos.containing(x, y, z);
        BlockState s = world.getBlockState(p);
        if (s.isAir()) return false;
        var shape = s.getCollisionShape(world, p);
        return !shape.isEmpty() && y - p.getY() < shape.max(net.minecraft.core.Direction.Axis.Y);
    }

    private static void clear() {
        BLASTS.clear();
        HOLES.clear();
        RAINS.clear();
        SHARDS.clear();
        DOLLS.clear();
        JELLIES.clear();
        VICTIMS.clear();
        HIDDEN.clear();
        slowTicks = 0;
        accumulator = 0;
    }

    private static float timeScale() {
        return slowTicks > 0 ? Settings.SLOW_FACTOR.get() / 100f : 1;
    }

    /** Вызывается по пакету сервера в момент взрыва. */
    public static void blast(Strike s, BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (world != mc.level) clear();
        world = mc.level;
        Vec3 c = Vec3.atCenterOf(pos);
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        if (eye.distanceTo(c) > Settings.DISTANCE.get()) return;

        int q = Settings.QUALITY.get();
        boolean meteor = s == Strike.METEORS;
        float r = meteor ? 4 : Mth.clamp(s.radius * 0.3f, 4, 18);
        float life = Settings.LIFETIME.get() * 20;

        if (Settings.FX.get()) {
            if (BLASTS.size() >= 6) BLASTS.remove(0);
            BLASTS.add(new Blast(c.add(0, 1, 0), s.color, r));
        }
        if (Settings.SLOWMO.get() && slowTicks == 0) {
            slowTicks = slowTotal = Settings.SLOW_SECONDS.get() * 20;
            mc.player.playSound(SoundEvents.BEACON_DEACTIVATE, 1f, 0.5f);
        }
        // нейтронная бомба постройки не ломает
        if (Settings.RIGID.get() && s != Strike.NEUTRON) debris(c, r, meteor ? 2 : new int[]{5, 10, 18}[q], life);
        if (Settings.SOFT.get() && !meteor) jellies(c, s.color, r, new int[]{1, 3, 5}[q], life);
        if (Settings.RAGDOLL.get()) {
            double reach = s.radius * 2 + 4;
            for (LivingEntity l : world.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(reach)))
                if (l instanceof Mob && VICTIMS.size() < 64) VICTIMS.add(new Victim(l, c, r));
        }
    }

    /** Дыра висит над целью, пока сервер затягивает блоки и мобов. */
    public static void hole(Strike s, BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (world != mc.level) clear();
        world = mc.level;
        if (HOLES.size() >= 4) HOLES.remove(0);
        HOLES.add(new Hole(Vec3.atCenterOf(pos.above(14)), s));
    }

    public static void rain(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (world != mc.level) clear();
        world = mc.level;
        if (RAINS.size() < 4) RAINS.add(new double[]{pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0});
    }

    private static void debris(Vec3 c, float r, int blocks, float life) {
        int max = new int[]{40, 100, 200}[Settings.QUALITY.get()];
        for (int i = 0; i < blocks; i++) {
            double a = RND.nextDouble() * Math.PI * 2, d = RND.nextDouble() * r * 0.8;
            int x = Mth.floor(c.x + Math.cos(a) * d), z = Mth.floor(c.z + Math.sin(a) * d);
            BlockPos p = new BlockPos(x, world.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1, z);
            BlockState s = world.getBlockState(p);
            if (s.isAir()) continue;
            int color = s.getMapColor(world, p).col;
            if (color == 0) color = 0x888888;
            Minecraft mc = Minecraft.getInstance();
            TextureAtlasSprite sprite = mc.getBlockRenderer().getBlockModelShaper().getParticleIcon(s);
            int tint = s.is(Blocks.GRASS_BLOCK) ? -1 : mc.getBlockColors().getColor(s, world, p, 0); // трава: частицы - это земля
            double size = 1.0 + RND.nextDouble() * 0.8;
            List<Phys.Cell> cells = Settings.VORONOI.get() ? Phys.voronoi(7, RND) : List.of(Phys.box());
            double pieceSize = Settings.VORONOI.get() ? size : size * 0.6;
            for (Phys.Cell cell : cells) {
                Phys.Rigid body = new Phys.Rigid(cell, pieceSize, color, x + 0.5 + cell.cx * size,
                        p.getY() + 2 + cell.cy * size, z + 0.5 + cell.cz * size);
                double out = 0.25 + RND.nextDouble() * 0.45;
                body.vx = Math.cos(a) * out + cell.cx * 0.3;
                body.vy = 0.5 + RND.nextDouble() * 0.8 + cell.cy * 0.3;
                body.vz = Math.sin(a) * out + cell.cz * 0.3;
                body.wx = (RND.nextDouble() - 0.5) * 0.7;
                body.wy = (RND.nextDouble() - 0.5) * 0.7;
                body.wz = (RND.nextDouble() - 0.5) * 0.7;
                Shard shard = new Shard(body, life * (0.7f + RND.nextFloat() * 0.3f));
                shard.sprite = sprite;
                shard.tint = tint == -1 ? 0xFFFFFF : tint;
                SHARDS.add(shard);
            }
        }
        while (SHARDS.size() > max) SHARDS.remove(0);
    }

    private static void jellies(Vec3 c, int color, float r, int count, float life) {
        int rows = 5, cols = 8;
        for (int n = 0; n < count; n++) {
            double radius = 0.7 + RND.nextDouble() * 0.6;
            double a = RND.nextDouble() * Math.PI * 2;
            double[][] p = new double[rows * cols + 2][];
            double cx = c.x + Math.cos(a) * r * 0.5, cy = c.y + 4 + radius, cz = c.z + Math.sin(a) * r * 0.5;
            p[0] = new double[]{cx, cy + radius, cz};
            p[rows * cols + 1] = new double[]{cx, cy - radius, cz};
            for (int i = 0; i < rows; i++)
                for (int j = 0; j < cols; j++) {
                    double v = Math.PI * (i + 1) / (rows + 1), u = Math.PI * 2 * j / cols;
                    p[1 + i * cols + j] = new double[]{cx + Math.sin(v) * Math.cos(u) * radius,
                            cy + Math.cos(v) * radius, cz + Math.sin(v) * Math.sin(u) * radius};
                }
            Phys.Verlet body = new Phys.Verlet(p);
            body.radius = radius;
            for (int j = 0; j < cols; j++) {
                body.link(0, 1 + j);
                body.link(rows * cols + 1, 1 + (rows - 1) * cols + j);
                for (int i = 0; i < rows; i++) {
                    int here = 1 + i * cols + j, next = 1 + i * cols + (j + 1) % cols;
                    body.link(here, next);
                    if (i + 1 < rows) {
                        body.link(here, here + cols);
                        body.link(here, next + cols);
                    }
                }
            }
            for (int i = 0; i < p.length; i++) body.push(i, Math.cos(a) * 0.4, 0.7, Math.sin(a) * 0.4);
            Jelly jelly = new Jelly();
            jelly.body = body;
            jelly.color = color;
            jelly.life = life;
            JELLIES.add(jelly);
        }
        int max = new int[]{2, 4, 8}[Settings.QUALITY.get()];
        while (JELLIES.size() > max) JELLIES.remove(0);
    }

    private static void ragdoll(Victim v) {
        LivingEntity mob = v.mob;
        double h = mob.getBbHeight(), w = mob.getBbWidth();
        boolean four = w > h * 0.55;
        double[][] local;
        int[][] bones;
        float[] width;
        float t = (float) Math.max(0.08, w * 0.22);
        if (four) { // голова, перед, зад, 4 ноги
            local = new double[][]{{0, h * 0.95, w * 0.9}, {0, h * 0.65, w * 0.45}, {0, h * 0.65, -w * 0.45},
                    {-w * 0.35, 0, w * 0.45}, {w * 0.35, 0, w * 0.45}, {-w * 0.35, 0, -w * 0.45}, {w * 0.35, 0, -w * 0.45}};
            bones = new int[][]{{0, 1}, {1, 2}, {1, 3}, {1, 4}, {2, 5}, {2, 6}};
            width = new float[]{t * 1.3f, t * 2f, t * 0.7f, t * 0.7f, t * 0.7f, t * 0.7f};
        } else { // голова, грудь, таз, локти, кисти, колени, стопы
            local = new double[][]{{0, h * 0.92, 0}, {0, h * 0.72, 0}, {0, h * 0.45, 0},
                    {-w * 0.55, h * 0.6, 0}, {-w * 0.7, h * 0.42, 0}, {w * 0.55, h * 0.6, 0}, {w * 0.7, h * 0.42, 0},
                    {-w * 0.2, h * 0.23, 0}, {-w * 0.25, 0, 0}, {w * 0.2, h * 0.23, 0}, {w * 0.25, 0, 0}};
            bones = new int[][]{{0, 1}, {1, 2}, {1, 3}, {3, 4}, {1, 5}, {5, 6}, {2, 7}, {7, 8}, {2, 9}, {9, 10}};
            width = new float[]{t * 1.4f, t * 1.8f, t * 0.7f, t * 0.6f, t * 0.7f, t * 0.6f, t * 0.9f, t * 0.7f, t * 0.9f, t * 0.7f};
        }
        float yaw = mob.yBodyRot * Mth.DEG_TO_RAD;
        double[][] p = new double[local.length][];
        for (int i = 0; i < p.length; i++) {
            double[] q = local[i];
            p[i] = new double[]{mob.getX() + q[0] * Mth.cos(yaw) - q[2] * Mth.sin(yaw), mob.getY() + 0.05 + q[1],
                    mob.getZ() + q[0] * Mth.sin(yaw) + q[2] * Mth.cos(yaw)};
        }
        Phys.Verlet body = new Phys.Verlet(p);
        for (int[] b : bones) body.link(b[0], b[1]);
        if (four) {
            body.link(0, 2);
            body.link(3, 2);
            body.link(4, 2);
            body.link(5, 1);
            body.link(6, 1);
        } else {
            body.link(0, 2);
            body.link(3, 5);
            body.link(7, 9);
        }
        Vec3 away = mob.position().subtract(v.from).multiply(1, 0, 1).normalize().scale(0.3 + v.power * 0.03);
        for (int i = 0; i < p.length; i++)
            body.push(i, away.x + (RND.nextDouble() - 0.5) * 0.25, 0.6 + RND.nextDouble() * 0.3,
                    away.z + (RND.nextDouble() - 0.5) * 0.25);
        Doll doll = new Doll();
        doll.body = body;
        doll.bones = bones;
        doll.width = width;
        SpawnEggItem egg = SpawnEggItem.byId(mob.getType());
        doll.color = egg == null ? 0xB08060 : egg.getColor(0);
        doll.life = Settings.LIFETIME.get() * 20;
        DOLLS.add(doll);
        while (DOLLS.size() > new int[]{6, 12, 24}[Settings.QUALITY.get()]) DOLLS.remove(0);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != world) {
            clear();
            world = mc.level;
        }
        if (world == null || mc.isPaused()) return;
        clock++;
        // регдолл появляется только у тех, кто действительно погиб
        VICTIMS.removeIf(v -> {
            if (v.mob.isDeadOrDying()) {
                ragdoll(v);
                HIDDEN.add(v.mob.getId());
                return true;
            }
            return --v.wait <= 0 || v.mob.isRemoved();
        });
        float scale = timeScale();
        if (slowTicks > 0) slowTicks--;
        for (Blast b : BLASTS) b.age += scale;
        BLASTS.removeIf(b -> b.age > 60);
        RAINS.removeIf(r -> ++r[3] > Croissants.FALL);
        HOLES.removeIf(h -> ++h.age > h.type.pullTicks());

        accumulator += scale;
        while (accumulator >= 0.999f) {
            accumulator -= 1;
            physics();
        }
    }

    private static void physics() {
        Phys.World w = Effects::solid;
        int iterations = Settings.ITERATIONS.get();
        for (Shard s : SHARDS) {
            s.body.step(w);
            s.life--;
            if (((int) s.life) % 10 == 0)
                s.light = 0.3f + 0.7f * world.getMaxLocalRawBrightness(BlockPos.containing(s.body.x, s.body.y + 0.5, s.body.z)) / 15f;
        }
        SHARDS.removeIf(s -> s.life <= 0);
        for (Doll d : DOLLS) {
            d.body.step(w, iterations);
            d.life--;
        }
        DOLLS.removeIf(d -> d.life <= 0);
        for (Jelly j : JELLIES) {
            j.body.step(w, iterations);
            j.life--;
        }
        JELLIES.removeIf(j -> j.life <= 0);
    }

    // ---------- отрисовка ----------

    private static BufferBuilder buf;
    private static Matrix4f mat;
    private static Vec3 cam;

    private static void v(double x, double y, double z, int color, float alpha) {
        buf.vertex(mat, (float) (x - cam.x), (float) (y - cam.y), (float) (z - cam.z))
                .color((color >> 16) & 255, (color >> 8) & 255, color & 255, (int) (Mth.clamp(alpha, 0, 1) * 255))
                .endVertex();
    }

    private static void tri(double[] a, double[] b, double[] c, int color, float alpha) {
        v(a[0], a[1], a[2], color, alpha);
        v(b[0], b[1], b[2], color, alpha);
        v(c[0], c[1], c[2], color, alpha);
        v(c[0], c[1], c[2], color, alpha);
    }

    private static int shade(int color, double[] a, double[] b, double[] c, float light) {
        double ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2];
        double vx = c[0] - a[0], vy = c[1] - a[1], vz = c[2] - a[2];
        double nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        double len = Math.sqrt(nx * nx + ny * ny + nz * nz);
        double k = len < 1e-9 ? 1 : 0.45 + 0.55 * Math.abs((nx * -0.3 + ny * 0.9 + nz * 0.3) / len);
        k = Math.min(1, k * light);
        return (int) (((color >> 16) & 255) * k) << 16 | (int) (((color >> 8) & 255) * k) << 8 | (int) ((color & 255) * k);
    }

    /** Линия, всегда повёрнутая к камере. */
    private static void line(Vec3 a, Vec3 b, double width, int color, float alpha) {
        Vec3 side = b.subtract(a).cross(a.subtract(cam)).normalize().scale(width / 2);
        v(a.x + side.x, a.y + side.y, a.z + side.z, color, alpha);
        v(a.x - side.x, a.y - side.y, a.z - side.z, color, alpha);
        v(b.x - side.x, b.y - side.y, b.z - side.z, color, alpha);
        v(b.x + side.x, b.y + side.y, b.z + side.z, color, alpha);
    }

    private static void begin() {
        buf = Tesselator.getInstance().getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
    }

    private static void finish() {
        BufferUploader.drawWithShader(buf.end());
    }

    private static LivingEntity hovered() {
        Minecraft mc = Minecraft.getInstance();
        if (!SkyVerdict.OUTLINE.get() || !SkyVerdict.ENABLED.get() || mc.screen != null || mc.player == null
                || !(mc.player.getMainHandItem().getItem() instanceof AnimalRemoteItem)) return null;
        Vec3 eye = mc.player.getEyePosition();
        double reach = Math.sqrt(mc.player.pick(100, 1f, false).getLocation().distanceToSqr(eye));
        Vec3 way = mc.player.getViewVector(1f).scale(reach);
        EntityHitResult hit = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(mc.level, mc.player,
                eye, eye.add(way), mc.player.getBoundingBox().expandTowards(way).inflate(1),
                en -> en instanceof Mob && en.isAlive());
        return hit != null && hit.getEntity() instanceof LivingEntity l ? l : null;
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || world == null) return;
        LivingEntity target = hovered();
        if (target == null && RAINS.isEmpty() && HOLES.isEmpty() && BLASTS.isEmpty() && SHARDS.isEmpty() && DOLLS.isEmpty() && JELLIES.isEmpty()) return;
        float partial = e.getPartialTick();
        float alpha = Mth.clamp(accumulator + partial * timeScale(), 0, 1);
        cam = e.getCamera().getPosition();
        mat = e.getPoseStack().last().pose();

        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.setShaderColor(1, 1, 1, 1);

        if (!SHARDS.isEmpty() || !DOLLS.isEmpty() || !HOLES.isEmpty() || !RAINS.isEmpty()) {
            begin();
            for (double[] r : RAINS) croissants(r, partial);
            for (Hole h : HOLES) core(h, partial);
            if (!textured()) shards(alpha, null);
            dolls(alpha);
            finish();
        }
        if (textured() && !SHARDS.isEmpty()) triplanar(alpha);
        RenderSystem.depthMask(false);
        if (!JELLIES.isEmpty()) {
            begin();
            jellyFaces(alpha);
            finish();
        }
        if (!BLASTS.isEmpty() || !HOLES.isEmpty() || !RAINS.isEmpty() || target != null) {
            // складываем цвета - получается свечение
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            begin();
            for (Blast b : BLASTS) glow(b, b.age + partial * timeScale());
            for (Hole h : HOLES) disk(h, partial);
            for (double[] r : RAINS) { // луч орбитальной пушки
                float fade = (float) Math.max(0, 1 - (r[3] + partial) / 30);
                Vec3 from = new Vec3(r[0], r[1], r[2]);
                line(from, from.add(0, 120, 0), 4 * fade, 0x44EEDD, fade * 0.6f);
                line(from, from.add(0, 120, 0), 1.2 * fade, 0xFFFFFF, fade);
            }
            if (target != null) frame(target, partial);
            finish();
            RenderSystem.defaultBlendFunc();
        }
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
    }

    /** Горизонт событий: абсолютно чёрный шар. */
    private static void core(Hole h, float partial) {
        double r = h.size(partial);
        int rows = 12, cols = 20;
        for (int i = 0; i < rows; i++)
            for (int j = 0; j < cols; j++) {
                int[][] quad = {{i, j}, {i, j + 1}, {i + 1, j + 1}, {i + 1, j}};
                for (int[] q : quad) {
                    double v = Math.PI * q[0] / rows, u = Math.PI * 2 * q[1] / cols;
                    v(h.at.x + Math.sin(v) * Math.cos(u) * r, h.at.y + Math.cos(v) * r,
                            h.at.z + Math.sin(v) * Math.sin(u) * r, 0x000000, 1);
                }
            }
    }

    /** Наклонный светящийся диск, ореол, затягиваемые искры; у квазара - струи. */
    private static void disk(Hole h, float partial) {
        double r = h.size(partial), t = h.age + partial;
        if (r <= 0) return;
        int color = h.type.color;
        for (int n = 0; n < 12; n++) {
            double rr = r * (1.35 + n * 0.22), spin = t * 0.25 / (1 + n * 0.25) + n;
            for (int i = 0; i < 48; i++) {
                double a = spin + i * Math.PI / 24, b = a + Math.PI / 24;
                float alpha = (float) ((0.85 - n * 0.055) * (0.6 + 0.4 * Math.sin(i * 0.8 + n)));
                line(orbit(h, rr, a), orbit(h, rr, b), r * 0.14, n < 3 ? 0xFFF2DD : color, alpha);
            }
        }
        Vec3 toCam = cam.subtract(h.at).normalize();
        Vec3 side = toCam.cross(new Vec3(0, 1, 0)).normalize(), up = side.cross(toCam).normalize();
        for (int i = 0; i < 48; i++) { // ореол всегда лицом к камере
            double a = i * Math.PI / 24, b = a + Math.PI / 24;
            line(h.at.add(side.scale(Math.cos(a) * r * 1.08)).add(up.scale(Math.sin(a) * r * 1.08)),
                    h.at.add(side.scale(Math.cos(b) * r * 1.08)).add(up.scale(Math.sin(b) * r * 1.08)),
                    r * 0.12, 0xFFE8C0, 0.9f);
        }
        for (int i = 0; i < 50; i++) { // спираль внутрь
            double fall = 1 - ((t * 0.02 + i * 0.137) % 1);
            double a = i * 2.4 + t * 0.1 + (1 - fall) * 6;
            line(orbit(h, r * (1.2 + fall * 6), a), orbit(h, r * (1.2 + fall * 6 + 0.5), a - 0.15), r * 0.07, color, 0.8f);
        }
        if (h.type == Strike.QUASAR)
            for (int dir = -1; dir <= 1; dir += 2) {
                Vec3 end = h.at.add(0, dir * r * 14, 0);
                line(h.at.add(0, dir * r, 0), end, r * 0.9, color, 0.35f);
                line(h.at.add(0, dir * r, 0), end, r * 0.3, 0xFFFFFF, 0.8f);
            }
    }

    private static Vec3 orbit(Hole h, double r, double a) {
        double x = Math.cos(a) * r, z = Math.sin(a) * r;
        return h.at.add(x, x * 0.25, z);
    }

    private static void croissants(double[] r, float partial) {
        double t = Math.min(1, (r[3] + partial) / Croissants.FALL);
        int q = Settings.CROISSANT_GRAPHICS.get();
        List<CroissantMesh.Quad> mesh = CroissantMesh.build(-1, 1, 10 + q * 12, 8 + q * 3);
        for (int i = 0; i < Croissants.SPOTS.length; i++) {
            double x = r[0] + Croissants.SPOTS[i][0], z = r[2] + Croissants.SPOTS[i][1];
            double y = r[1] + 1 + 70 * (1 - t * t) + i * 4 * (1 - t);
            for (CroissantMesh.Quad quad : mesh) {
                double[][] p = new double[4][];
                for (int n = 0; n < 4; n++) p[n] = CroissantMesh.turn(quad.p()[n], t * 9 + i, t * 6);
                int color = CroissantMesh.light(p, quad.color());
                for (double[] w : p) v(x + w[0] * 2.2, y + w[1] * 2.2, z + w[2] * 2.2, color, 1);
            }
        }
    }

    private static boolean textured() {
        return Settings.TRIPLANAR.get() && Shaders.triplanar != null;
    }

    /** Осколки с настоящими текстурами блоков: по одному вызову на текстуру. */
    private static void triplanar(float alpha) {
        ShaderInstance shader = Shaders.triplanar;
        Set<TextureAtlasSprite> sprites = new HashSet<>();
        for (Shard s : SHARDS) sprites.add(s.sprite);
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderTexture(0, InventoryMenu.BLOCK_ATLAS);
        for (TextureAtlasSprite sprite : sprites) {
            shader.safeGetUniform("Sprite").set(sprite.getU0(), sprite.getV0(), sprite.getU1(), sprite.getV1());
            buf = Tesselator.getInstance().getBuilder();
            buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
            shards(alpha, sprite);
            finish();
        }
    }

    private static void shards(float a, TextureAtlasSprite only) {
        for (Shard s : SHARDS) {
            if (only != null && s.sprite != only) continue;
            Phys.Rigid b = s.body;
            double x = Mth.lerp(a, b.px, b.x), y = Mth.lerp(a, b.py, b.y), z = Mth.lerp(a, b.pz, b.z);
            double qw = Mth.lerp(a, b.pqw, b.qw), qx = Mth.lerp(a, b.pqx, b.qx);
            double qy = Mth.lerp(a, b.pqy, b.qy), qz = Mth.lerp(a, b.pqz, b.qz);
            double len = Math.sqrt(qw * qw + qx * qx + qy * qy + qz * qz);
            qw /= len;
            qx /= len;
            qy /= len;
            qz /= len;
            double shrink = Math.min(1, s.life / 40f);
            float light = s.light;
            if (Settings.LIGHT.get()) // живой свет от огненных шаров
                for (Blast f : BLASTS)
                    light += (float) Math.max(0, 1 - f.age / 40) * (float) Math.max(0, 1 - Math.hypot(x - f.x, z - f.z) / (f.r * 3));
            for (double[][] face : b.cell.faces) {
                double[][] w = new double[face.length][];
                for (int i = 0; i < face.length; i++) {
                    double[] r = Phys.Rigid.rotate(qw, qx, qy, qz, face[i], b.size * shrink);
                    w[i] = new double[]{x + r[0], y + r[1], z + r[2]};
                }
                int color = shade(only == null ? b.color : s.tint, w[0], w[1], w[2], light);
                if (only == null) {
                    for (int i = 1; i + 1 < w.length; i++) tri(w[0], w[i], w[i + 1], color, 1);
                    continue;
                }
                Vec3 normal = point(face[1]).subtract(point(face[0])).cross(point(face[2]).subtract(point(face[0]))).normalize();
                for (int i = 1; i + 1 < w.length; i++)
                    for (int n : new int[]{0, i, i + 1, i + 1}) textured(w[n], face[n], b.cell, color, normal);
            }
        }
    }

    private static Vec3 point(double[] p) {
        return new Vec3(p[0], p[1], p[2]);
    }

    /** Вершина с местом внутри исходного блока (0..1, умножено на 512) и нормалью грани. */
    private static void textured(double[] world, double[] local, Phys.Cell cell, int color, Vec3 normal) {
        buf.vertex(mat, (float) (world[0] - cam.x), (float) (world[1] - cam.y), (float) (world[2] - cam.z))
                .color((color >> 16) & 255, (color >> 8) & 255, color & 255, 255).uv(0, 0)
                .overlayCoords((int) ((cell.cx + local[0] + 0.5) * 512), (int) ((cell.cy + local[1] + 0.5) * 512))
                .uv2((int) ((cell.cz + local[2] + 0.5) * 512), 0)
                .normal((float) normal.x, (float) normal.y, (float) normal.z).endVertex();
    }

    private static double[] mix(Phys.Verlet body, int i, float a) {
        return new double[]{Mth.lerp(a, body.o[i][0], body.p[i][0]), Mth.lerp(a, body.o[i][1], body.p[i][1]),
                Mth.lerp(a, body.o[i][2], body.p[i][2])};
    }

    private static void dolls(float a) {
        for (Doll d : DOLLS) {
            float shrink = Math.min(1, d.life / 40f);
            for (int n = 0; n < d.bones.length; n++) {
                double[] p = mix(d.body, d.bones[n][0], a), q = mix(d.body, d.bones[n][1], a);
                Vec3 from = new Vec3(p[0], p[1], p[2]), to = new Vec3(q[0], q[1], q[2]);
                Vec3 dir = to.subtract(from).normalize();
                double half = d.width[n] * shrink / 2;
                Vec3 s = dir.cross(Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize().scale(half);
                Vec3 u = dir.cross(s).normalize().scale(half);
                Vec3[] ring = {s.add(u), s.subtract(u), s.scale(-1).subtract(u), u.subtract(s)};
                double[][] c = new double[8][];
                for (int i = 0; i < 4; i++) {
                    c[i] = new double[]{from.x + ring[i].x, from.y + ring[i].y, from.z + ring[i].z};
                    c[i + 4] = new double[]{to.x + ring[i].x, to.y + ring[i].y, to.z + ring[i].z};
                }
                int[][] faces = {{0, 1, 2, 3}, {4, 5, 6, 7}, {0, 1, 5, 4}, {1, 2, 6, 5}, {2, 3, 7, 6}, {3, 0, 4, 7}};
                for (int[] f : faces) {
                    int color = shade(d.color, c[f[0]], c[f[1]], c[f[2]], 1);
                    for (int i : f) v(c[i][0], c[i][1], c[i][2], color, 1);
                }
            }
        }
    }

    private static void jellyFaces(float a) {
        int rows = 5, cols = 8;
        for (Jelly j : JELLIES) {
            double[][] p = new double[j.body.p.length][];
            for (int i = 0; i < p.length; i++) p[i] = mix(j.body, i, a);
            float al = 0.65f * Math.min(1, j.life / 40f);
            for (int c = 0; c < cols; c++) {
                int n = (c + 1) % cols;
                jellyTri(p, 0, 1 + c, 1 + n, j.color, al);
                jellyTri(p, rows * cols + 1, 1 + (rows - 1) * cols + c, 1 + (rows - 1) * cols + n, j.color, al);
                for (int r = 0; r + 1 < rows; r++) {
                    int here = 1 + r * cols + c, next = 1 + r * cols + n;
                    jellyTri(p, here, next, next + cols, j.color, al);
                    jellyTri(p, here, next + cols, here + cols, j.color, al);
                }
            }
        }
    }

    private static void jellyTri(double[][] p, int a, int b, int c, int color, float alpha) {
        tri(p[a], p[b], p[c], shade(color, p[a], p[b], p[c], 1.2f), alpha);
    }

    /** Огненный шар, ударная волна, лучи и искры. */
    private static void glow(Blast b, float age) {
        float fade = Math.max(0, 1 - age / 36);
        double grow = b.r * (1 - Math.exp(-age / 6));
        if (fade > 0) {
            ball(b, grow * 0.55, age, 0xFFF4D0, fade * (Settings.FLASH.get() ? 0.8f : 0.35f));
            ball(b, grow, age, b.color, fade * 0.4f);
            for (int i = 0; i < 12; i++) { // лучи света
                double a = i * 2.39996, up = Math.abs(Math.sin(i * 7.1)) * 0.9 + 0.1;
                Vec3 dir = new Vec3(Math.cos(a), up, Math.sin(a)).normalize();
                Vec3 from = new Vec3(b.x, b.y, b.z);
                line(from, from.add(dir.scale(grow * 2.2)), b.r * 0.12, b.color, fade * 0.35f);
            }
        }
        if (fade > 0 && Settings.PRESET.get() == 2) { // MAX: внешний ореол и корона лучей
            ball(b, grow * 1.5, -age, b.color, fade * 0.18f);
            Vec3 core = new Vec3(b.x, b.y, b.z);
            for (int i = 0; i < 40; i++) {
                Vec3 dir = new Vec3(Math.cos(i * 2.4 + age * 0.03), Math.sin(i * 1.7), Math.sin(i * 2.4 + age * 0.03)).normalize();
                line(core.add(dir.scale(grow)), core.add(dir.scale(grow * 3.5)), b.r * 0.05, 0xFFFFFF, fade * 0.4f);
            }
        }
        float wave = Math.max(0, 1 - age / 45);
        double r1 = age * b.r * 0.09, r0 = Math.max(0, r1 - b.r * 0.35);
        if (wave > 0)
            for (int i = 0; i < 64; i++) {
                double a = i * Math.PI / 32, c = (i + 1) * Math.PI / 32;
                v(b.x + Math.cos(a) * r0, b.y, b.z + Math.sin(a) * r0, b.color, 0);
                v(b.x + Math.cos(a) * r1, b.y, b.z + Math.sin(a) * r1, 0xFFFFFF, wave * 0.8f);
                v(b.x + Math.cos(c) * r1, b.y, b.z + Math.sin(c) * r1, 0xFFFFFF, wave * 0.8f);
                v(b.x + Math.cos(c) * r0, b.y, b.z + Math.sin(c) * r0, b.color, 0);
            }
        for (double[] s : b.sparks) {
            float life = Math.max(0, 1 - age / 55);
            Vec3 now = spark(b, s, age), tail = spark(b, s, Math.max(0, age - 2.5f));
            line(tail, now, 0.12 + b.r * 0.008, age < 14 ? 0xFFE8A0 : b.color, life);
        }
    }

    private static Vec3 spark(Blast b, double[] s, float t) {
        double drag = (1 - Math.exp(-t / 25)) * 25;
        return new Vec3(b.x + s[0] * drag, b.y + s[1] * drag - 0.012 * t * t, b.z + s[2] * drag);
    }

    private static void ball(Blast b, double r, float age, int color, float alpha) {
        int rows = 8, cols = 16;
        double[][][] p = new double[rows + 1][cols][];
        for (int i = 0; i <= rows; i++)
            for (int j = 0; j < cols; j++) {
                double v = Math.PI * i / rows, u = Math.PI * 2 * j / cols;
                double k = r * (1 + 0.16 * Math.sin(i * 3.1 + j * 5.3 + age * 0.6));
                p[i][j] = new double[]{b.x + Math.sin(v) * Math.cos(u) * k, b.y + Math.cos(v) * k, b.z + Math.sin(v) * Math.sin(u) * k};
            }
        for (int i = 0; i < rows; i++)
            for (int j = 0; j < cols; j++) {
                for (double[] q : new double[][]{p[i][j], p[i][(j + 1) % cols], p[i + 1][(j + 1) % cols], p[i + 1][j]})
                    v(q[0], q[1], q[2], color, alpha);
            }
    }

    /** Переливающаяся синяя рамка вокруг цели (сам контур модели рисует свечение сервера). */
    private static void frame(LivingEntity mob, float partial) {
        Vec3 at = mob.getPosition(partial);
        double w = mob.getBbWidth() * 0.75, h = mob.getBbHeight() + 0.15;
        float t = clock + partial;
        float pulse = 0.65f + 0.35f * Mth.sin(t * 0.2f);
        double len = Math.min(w, h) * 0.5;
        for (int sx = -1; sx <= 1; sx += 2)
            for (int sz = -1; sz <= 1; sz += 2)
                for (int sy = 0; sy <= 1; sy++) {
                    Vec3 c = at.add(sx * w, sy * h, sz * w);
                    for (Vec3 end : new Vec3[]{c.add(-sx * len, 0, 0), c.add(0, sy == 0 ? len : -len, 0), c.add(0, 0, -sz * len)}) {
                        line(c, end, 0.09, 0x2266FF, pulse * 0.6f);
                        line(c, end, 0.03, 0xAADDFF, pulse);
                    }
                }
        for (int ring = 0; ring < 2; ring++) {
            double y = at.y + (ring == 0 ? 0.05 : h * (0.5 + 0.5 * Math.sin(t * 0.1)));
            for (int i = 0; i < 40; i++) {
                double a = i * Math.PI / 20 + t * 0.04, b = a + Math.PI / 20;
                line(new Vec3(at.x + Math.cos(a) * w * 1.4, y, at.z + Math.sin(a) * w * 1.4),
                        new Vec3(at.x + Math.cos(b) * w * 1.4, y, at.z + Math.sin(b) * w * 1.4),
                        0.05, 0x3399FF, i % 10 < 7 ? pulse * 0.8f : 0.15f);
            }
        }
    }

    // ---------- мобы, замедление ----------

    @SubscribeEvent
    public static void hideDead(RenderLivingEvent.Pre<?, ?> e) {
        if (HIDDEN.contains(e.getEntity().getId()) && e.getEntity().isDeadOrDying()) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void fov(ViewportEvent.ComputeFov e) {
        if (slowTicks <= 0) return;
        float k = Math.min(1, Math.min(slowTicks, slowTotal - slowTicks) / 10f);
        e.setFOV(e.getFOV() * (1 - 0.12 * Math.max(0, k)));
    }

    @SubscribeEvent
    public static void vignette(RenderGuiEvent.Post e) {
        if (slowTicks <= 0) return;
        int w = e.getWindow().getGuiScaledWidth(), h = e.getWindow().getGuiScaledHeight();
        int a = (int) (110 * Math.min(1, slowTicks / 20f));
        e.getGuiGraphics().fillGradient(0, 0, w, h / 4, a << 24 | 0x102040, 0x00102040);
        e.getGuiGraphics().fillGradient(0, h - h / 4, w, h, 0x00102040, a << 24 | 0x102040);
    }
}
