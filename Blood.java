package com.skyverdict.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.skyverdict.KnifeItem;
import com.skyverdict.MiniCroissant;
import com.skyverdict.Settings;
import com.skyverdict.SkyVerdict;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.animal.AbstractGolem;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Кровь мобов: капли (GPU-частицы), лужи с волнами Герстнера и отражением Френеля, след ножа.
 * Только на клиенте, на мир и на сервер не влияет.
 */
@Mod.EventBusSubscriber(modid = SkyVerdict.ID, value = Dist.CLIENT)
public class Blood {
    private static final int GRID = 24, DROPS = 900;
    private static final Random RND = new Random();
    private static final List<Pool> POOLS = new ArrayList<>();
    private static final List<Burst> BURSTS = new ArrayList<>();
    private static final List<Slash> SLASHES = new ArrayList<>();
    private static final Map<Integer, Integer> HURT = new HashMap<>();
    private static ClientLevel world;
    private static VertexBuffer grid, cloud;
    private static int clock;

    private static class Pool {
        double x, y, z;
        float radius = 0.1f, target;
        int color, life;
    }

    private static class Burst {
        double x, y, z, ground;
        int color, age;
        float turn, share;
    }

    private static class Slash {
        Vec3 at;
        float roll;
        int age;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != world) {
            POOLS.clear();
            BURSTS.clear();
            SLASHES.clear();
            HURT.clear();
            world = mc.level;
        }
        if (world == null || mc.player == null || mc.isPaused()) return;
        if (++clock % 1200 == 0) HURT.clear();
        boolean blood = Settings.BLOOD.get(), knife = mc.player.getMainHandItem().getItem() instanceof KnifeItem;
        if (!blood) {
            POOLS.clear();
            BURSTS.clear();
        }
        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, mc.player.getBoundingBox().inflate(32), l -> l instanceof Mob)) {
            Integer before = HURT.put(mob.getId(), mob.hurtTime);
            if (before == null || mob.hurtTime <= before) continue; // новый удар - счётчик боли вырос
            if (knife && mob.distanceToSqr(mc.player) < 36 && SLASHES.size() < 8) {
                Slash s = new Slash();
                s.at = mob.position().add(0, mob.getBbHeight() * 0.6, 0);
                s.roll = RND.nextFloat() * 6.28f;
                SLASHES.add(s);
            }
            if (blood) bleed(mob);
        }
        SLASHES.removeIf(s -> ++s.age > 6);
        BURSTS.removeIf(b -> ++b.age > 120);
        for (Pool p : POOLS) {
            p.radius += (p.target - p.radius) * 0.05f;
            p.life--;
        }
        POOLS.removeIf(p -> p.life <= 0);
    }

    private static void bleed(LivingEntity mob) {
        if (mob instanceof AbstractSkeleton || mob instanceof AbstractGolem) return;
        int color = mob instanceof MiniCroissant ? 0x4A2411 : mob instanceof Slime ? 0x4C8C2A
                : mob.getMobType() == MobType.UNDEAD ? 0x2E3D12 : 0x7A040C;
        double x = mob.getX(), y = mob.getY() + mob.getBbHeight() * 0.6, z = mob.getZ();
        double ground = ground(x, y, z);
        boolean dead = mob.isDeadOrDying();
        Burst b = new Burst();
        b.x = x;
        b.y = y;
        b.z = z;
        b.ground = Double.isNaN(ground) ? y - 4 : ground;
        b.color = color;
        b.turn = RND.nextFloat() * 6.28f;
        b.share = (dead ? 1f : 0.4f) * new float[]{0.35f, 0.6f, 1f}[Settings.QUALITY.get()];
        if (BURSTS.size() >= 24) BURSTS.remove(0);
        BURSTS.add(b);
        if (Double.isNaN(ground)) return;
        float size = Mth.clamp(mob.getBbWidth() * mob.getBbHeight(), 0.25f, 2.5f);
        float radius = (dead ? 1.4f : 0.65f) * Mth.sqrt(size);
        for (Pool p : POOLS)
            if (p.color == color && Math.abs(p.y - ground) < 0.1 && (p.x - x) * (p.x - x) + (p.z - z) * (p.z - z) < 0.8) {
                p.target = Math.min(2.2f, Math.max(p.target + 0.2f, radius));
                p.life = 600;
                return;
            }
        Pool p = new Pool();
        p.x = x;
        p.y = ground;
        p.z = z;
        p.color = color;
        p.target = Math.min(2.2f, radius);
        p.life = 600;
        if (POOLS.size() >= 32) POOLS.remove(0);
        POOLS.add(p);
    }

    /** Верх ближайшего блока под точкой (или NaN, если под ней пустота). */
    private static double ground(double x, double y, double z) {
        BlockPos p = BlockPos.containing(x, y, z);
        for (int i = 0; i < 6; i++, p = p.below()) {
            VoxelShape shape = world.getBlockState(p).getCollisionShape(world, p);
            if (!shape.isEmpty() && p.getY() + shape.max(Direction.Axis.Y) <= y) return p.getY() + shape.max(Direction.Axis.Y);
        }
        return Double.NaN;
    }

    private static float light(double x, double y, double z) {
        return 0.3f + 0.7f * world.getMaxLocalRawBrightness(BlockPos.containing(x, y + 0.2, z)) / 15f;
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || world == null
                || POOLS.isEmpty() && BURSTS.isEmpty() && SLASHES.isEmpty()) return;
        float partial = e.getPartialTick();
        Vec3 cam = e.getCamera().getPosition();
        Matrix4f view = e.getPoseStack().last().pose();

        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        if (!POOLS.isEmpty()) pools(e, cam, view, (clock + partial) / 20f, partial);
        if (!BURSTS.isEmpty()) bursts(e, cam, view, partial);
        if (!SLASHES.isEmpty()) slashes(cam, view, partial);
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
    }

    private static void pools(RenderLevelStageEvent e, Vec3 cam, Matrix4f view, float time, float partial) {
        ShaderInstance shader = Shaders.pool;
        if (shader == null) { // запасной вариант без шейдера
            World3D.begin(view, cam);
            for (Pool p : POOLS)
                for (int i = 0; i < 32; i++) {
                    double a = i * Math.PI / 16, b = a + Math.PI / 16;
                    int color = World3D.shade(p.color, light(p.x, p.y, p.z));
                    Vec3 c = new Vec3(p.x, p.y + 0.02, p.z);
                    World3D.quad(c, c.add(Math.cos(a) * p.radius, 0, Math.sin(a) * p.radius),
                            c.add(Math.cos(b) * p.radius, 0, Math.sin(b) * p.radius), c, color, 0.85f);
                }
            World3D.end();
            return;
        }
        if (grid == null) grid = buildGrid();
        Vec3 sky = world.getSkyColor(cam, partial);
        grid.bind();
        for (Pool p : POOLS) {
            float light = light(p.x, p.y, p.z);
            shader.safeGetUniform("Center").set((float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z));
            shader.safeGetUniform("Params").set(p.radius, time, Settings.GERSTNER.get() ? 1f : 0f, Math.min(1, p.life / 60f) * 0.92f);
            shader.safeGetUniform("Fresnel").set(Settings.FRESNEL.get() ? 1f : 0f);
            shader.safeGetUniform("Tint").set(((p.color >> 16) & 255) / 255f * light, ((p.color >> 8) & 255) / 255f * light,
                    (p.color & 255) / 255f * light);
            shader.safeGetUniform("Sky").set((float) sky.x * light, (float) sky.y * light, (float) sky.z * light);
            grid.drawWithShader(view, e.getProjectionMatrix(), shader);
        }
        VertexBuffer.unbind();
    }

    private static void bursts(RenderLevelStageEvent e, Vec3 cam, Matrix4f view, float partial) {
        ShaderInstance shader = Shaders.drops;
        if (Settings.GPU_PARTICLES.get() && shader != null) {
            if (cloud == null) cloud = buildCloud();
            cloud.bind();
            for (Burst b : BURSTS) {
                float age = (b.age + partial) / 20f, light = light(b.x, b.y, b.z);
                shader.safeGetUniform("Origin").set((float) (b.x - cam.x), (float) (b.y - cam.y), (float) (b.z - cam.z));
                shader.safeGetUniform("Params").set(age, (float) (b.ground - cam.y), b.share, b.turn);
                shader.safeGetUniform("Tint").set(((b.color >> 16) & 255) / 255f * light, ((b.color >> 8) & 255) / 255f * light,
                        (b.color & 255) / 255f * light);
                shader.safeGetUniform("Alpha").set(Math.min(1, (120 - b.age) / 20f));
                cloud.drawWithShader(view, e.getProjectionMatrix(), shader);
            }
            VertexBuffer.unbind();
            return;
        }
        // без GPU: немного капель считаем на процессоре
        World3D.begin(view, cam);
        for (Burst b : BURSTS) {
            Random r = new Random(Float.floatToIntBits(b.turn));
            float age = (b.age + partial) / 20f;
            int color = World3D.shade(b.color, light(b.x, b.y, b.z));
            for (int i = 0; i < (int) (40 * b.share) + 4; i++) {
                double a = r.nextDouble() * Math.PI * 2, speed = 0.4 + r.nextDouble() * 2.2, up = 1 + r.nextDouble() * 3.5;
                double hit = (up + Math.sqrt(up * up + 28 * Math.max(0, b.y - b.ground))) / 14;
                double t = Math.min(age, hit);
                Vec3 at = new Vec3(b.x + Math.cos(a) * speed * t, b.y + up * t - 7 * t * t, b.z + Math.sin(a) * speed * t);
                World3D.dot(at.add(0, 0.02, 0), 0.04, color, Math.min(1, (120 - b.age) / 20f));
            }
        }
        World3D.end();
    }

    private static void slashes(Vec3 cam, Matrix4f view, float partial) {
        Vec3 right = new Vec3(view.m00(), view.m10(), view.m20()), up = new Vec3(view.m01(), view.m11(), view.m21());
        World3D.begin(view, cam);
        for (Slash s : SLASHES) {
            float age = s.age + partial, alpha = Math.max(0, 1 - age / 7);
            for (int i = 0; i < 14; i++) {
                double a = s.roll + i * 0.2 + age * 0.25, b = a + 0.2;
                double w0 = 0.16 * Math.sin(i / 14.0 * Math.PI), w1 = 0.16 * Math.sin((i + 1) / 14.0 * Math.PI);
                Vec3 p0 = s.at.add(right.scale(Math.cos(a) * 0.8)).add(up.scale(Math.sin(a) * 0.8));
                Vec3 p1 = s.at.add(right.scale(Math.cos(b) * 0.8)).add(up.scale(Math.sin(b) * 0.8));
                World3D.line(p0, p1, w0, w1, 0xFFFFFF, alpha);
            }
        }
        World3D.end();
    }

    private static VertexBuffer upload(BufferBuilder b) {
        VertexBuffer vb = new VertexBuffer(VertexBuffer.Usage.STATIC);
        vb.bind();
        vb.upload(b.end());
        VertexBuffer.unbind();
        return vb;
    }

    /** Сетка круга радиуса 1: волны двигают её вершины в шейдере. */
    private static VertexBuffer buildGrid() {
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        for (int i = 0; i < GRID; i++)
            for (int j = 0; j < GRID; j++) {
                float x0 = i * 2f / GRID - 1, x1 = (i + 1) * 2f / GRID - 1, z0 = j * 2f / GRID - 1, z1 = (j + 1) * 2f / GRID - 1;
                if (Math.hypot(Math.min(Math.abs(x0), Math.abs(x1)), Math.min(Math.abs(z0), Math.abs(z1))) > 1) continue;
                b.vertex(x0, 0, z0).endVertex();
                b.vertex(x0, 0, z1).endVertex();
                b.vertex(x1, 0, z1).endVertex();
                b.vertex(x1, 0, z0).endVertex();
            }
        return upload(b);
    }

    /** Неподвижный набор частиц: начальные скорости; полёт считает видеокарта. */
    private static VertexBuffer buildCloud() {
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
        Random r = new Random(7);
        int[][] corners = {{-1, -1}, {-1, 1}, {1, 1}, {1, -1}};
        for (int i = 0; i < DROPS; i++) {
            Vec3 dir = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize().scale(0.4 + r.nextDouble() * 2.4);
            int cr = r.nextInt(256), cg = r.nextInt(256), cb = r.nextInt(256);
            for (int[] c : corners)
                b.vertex((float) dir.x, (float) (Math.abs(dir.y) + 1 + dir.y * 0.5), (float) dir.z)
                        .color(cr, cg, cb, i * 255 / DROPS).uv(c[0], c[1]).endVertex();
        }
        return upload(b);
    }
}
