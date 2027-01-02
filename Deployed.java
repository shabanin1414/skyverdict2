package com.skyverdict.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.skyverdict.Croissants;
import com.skyverdict.Lang;
import com.skyverdict.Net;
import com.skyverdict.Settings;
import com.skyverdict.SkyVerdict;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Брошенный круассан: полёт, щупальца или реактор, раскрытие, шоколад, орбитальная пушка и кнопка огня. */
@Mod.EventBusSubscriber(modid = SkyVerdict.ID, value = Dist.CLIENT)
public class Deployed {
    private static final int FLIGHT = 18;

    private static class Item {
        Vec3 from, at;
        int mode, age, fired = -1;
        boolean mine;
        double yaw;
        Hologram.Panel button;
    }

    private static final Map<Integer, Item> ITEMS = new HashMap<>();
    private static ClientLevel world;
    private static boolean aimed;

    public static void receive(Net.Deploy msg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (world != mc.level) ITEMS.clear();
        world = mc.level;
        if (msg.mode() == Croissants.FIRED) {
            Item it = ITEMS.get(msg.owner());
            if (it != null) {
                it.fired = 0;
                sound(it.at, SoundEvents.GENERIC_EXPLODE, 2f, 1.8f);
            }
            return;
        }
        Item it = new Item();
        it.mode = msg.mode();
        it.at = Vec3.atBottomCenterOf(msg.pos()).add(0, msg.mode() == Croissants.AIR ? 0.5 : 0.35, 0);
        Entity owner = world.getEntity(msg.owner());
        it.from = owner == null ? it.at.add(0, 4, 0) : owner.getEyePosition().add(owner.getViewVector(1f).scale(0.6));
        it.mine = owner == mc.player;
        it.yaw = Math.atan2(it.at.x - it.from.x, it.at.z - it.from.z);
        ITEMS.put(msg.owner(), it);
    }

    private static void sound(Vec3 at, SoundEvent s, float volume, float pitch) {
        world.playLocalSound(at.x, at.y, at.z, s, SoundSource.PLAYERS, volume, pitch, false);
    }

    static boolean buttonAimed() {
        return aimed;
    }

    static void press() {
        Net.croissant(3);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != world) {
            ITEMS.clear();
            world = mc.level;
            aimed = false;
        }
        if (world == null || mc.player == null || mc.isPaused()) return;
        if (ITEMS.isEmpty()) aimed = false;
        ITEMS.values().removeIf(it -> {
            it.age++;
            if (it.age == FLIGHT) sound(it.at, SoundEvents.SLIME_BLOCK_PLACE, 2f, 0.7f);
            if (it.age == 24) sound(it.at, SoundEvents.CHEST_OPEN, 1.5f, 1.4f);
            if (it.age == Croissants.READY) {
                sound(it.at, SoundEvents.BEACON_ACTIVATE, 1.5f, 1.5f);
            }
            // кнопка вылетает к игроку и держится перед ним
            if (it.mine && it.age >= Croissants.READY && it.fired < 0) {
                Vec3 eye = mc.player.getEyePosition();
                if (it.button == null || it.button.center().distanceTo(eye) > 5) {
                    Vec3 to = new Vec3(it.at.x - eye.x, 0, it.at.z - eye.z).normalize();
                    it.button = Hologram.Panel.facing(eye.add(to.scale(2.2)).add(0, -0.35, 0), eye);
                }
            }
            return it.age > 1200 || it.fired >= 0 && ++it.fired > 30;
        });
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || ITEMS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = e.getPartialTick();
        Vec3 cam = e.getCamera().getPosition();
        Matrix4f view = e.getPoseStack().last().pose();
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();

        aimed = false;
        World3D.begin(view, cam);
        for (Item it : ITEMS.values()) solid(it, it.age + partial);
        World3D.end();

        RenderSystem.depthMask(false);
        World3D.begin(view, cam);
        for (Item it : ITEMS.values()) glow(it, it.age + partial, partial);
        World3D.end();
        RenderSystem.depthMask(true);

        for (Item it : ITEMS.values())
            if (it.button != null && it.fired < 0) button(it, it.age + partial, partial, view, cam, mc);
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
    }

    private static Vec3 position(Item it, float t) {
        if (t < FLIGHT) {
            double k = t / FLIGHT;
            return it.from.lerp(it.at, k).add(0, Math.sin(k * Math.PI) * 2.5, 0);
        }
        return it.mode == Croissants.AIR ? it.at.add(0, Math.sin(t * 0.15) * 0.12, 0) : it.at;
    }

    private static void solid(Item it, float t) {
        Vec3 p = position(it, t);
        int q = Settings.CROISSANT_GRAPHICS.get(), segs = 10 + q * 12, sides = 8 + q * 4;
        double open = Mth.clamp((t - 24) / 16, 0, 1), spin = t < FLIGHT ? (1 - t / FLIGHT) * 12 : 0;
        double squash = t >= FLIGHT && t < FLIGHT + 8 && it.mode != Croissants.AIR
                ? 1 - 0.35 * Math.sin((t - FLIGHT) / 8 * Math.PI) : 1;
        Vec3 side = new Vec3(Math.cos(it.yaw), 0, -Math.sin(it.yaw));
        if (open <= 0) mesh(CroissantMesh.build(-1, 1, segs, sides), p, it.yaw + spin, spin * 0.6, squash);
        else {
            mesh(CroissantMesh.build(-1, 0, segs / 2, sides), p.add(side.scale(-0.55 * open)), it.yaw - 0.35 * open, 0, 1);
            mesh(CroissantMesh.build(0, 1, segs / 2, sides), p.add(side.scale(0.55 * open)), it.yaw + 0.35 * open, 0, 1);
            chocolate(it, p, side, open, t);
        }
        float rise = Mth.clamp((t - 30) / 20, 0, 1);
        if (rise > 0) cannon(it, p, rise, t);
        if (t >= FLIGHT && it.mode == Croissants.HOLE) tentacles(it, t);
        if (t >= FLIGHT && it.mode == Croissants.AIR) // сопла реактора
            for (int s = -1; s <= 1; s += 2) {
                Vec3 top = p.add(side.scale(s * 0.75)).add(0, -0.15, 0);
                World3D.line(top, top.add(0, -0.35, 0), 0.24, 0.32, 0x667088, 1);
                World3D.line(top.add(0, -0.33, 0), top.add(0, -0.4, 0), 0.36, 0.36, 0x333A4A, 1);
            }
    }

    private static void mesh(List<CroissantMesh.Quad> quads, Vec3 p, double yaw, double pitch, double squash) {
        for (CroissantMesh.Quad quad : quads) {
            double[][] v = new double[4][];
            for (int i = 0; i < 4; i++) v[i] = CroissantMesh.turn(quad.p()[i], yaw, pitch);
            int color = CroissantMesh.light(v, quad.color());
            for (double[] w : v) World3D.v(p.x + w[0] * 0.8, p.y + w[1] * 0.8 * squash, p.z + w[2] * 0.8, color, 1);
        }
    }

    private static void chocolate(Item it, Vec3 p, Vec3 side, double open, float t) {
        int quality = Settings.CHOCOLATE.get();
        if (quality == 0) return;
        for (int n = 0; n < 3; n++) { // тянущиеся нити
            Vec3 last = p.add(side.scale(-0.55 * open)).add(0, -0.08 + n * 0.08, 0);
            for (int i = 1; i <= 10; i++) {
                double k = i / 10.0, sag = Math.sin(k * Math.PI);
                Vec3 next = p.add(side.scale((k - 0.5) * 1.1 * open))
                        .add(0, -0.08 + n * 0.08 - sag * (0.12 + n * 0.09 + 0.02 * Math.sin(t * 0.2 + n)), 0);
                World3D.line(last, next, 0.07 - 0.04 * sag, 0.07 - 0.04 * sag, 0x5A2D14, 1);
                last = next;
            }
        }
        double floor = it.mode == Croissants.AIR ? it.at.y - 3 : it.at.y - 0.33;
        int drops = quality == 2 ? 60 : 16;
        for (int i = 0; i < drops; i++) {
            double life = (t * 0.6 + i * 7.3) % 20, x = ((i * 0.618) % 1 - 0.5) * open, z = ((i * 0.381) % 1 - 0.5) * 0.4;
            double y = p.y - 0.15 - 0.006 * life * life;
            World3D.dot(new Vec3(p.x + side.x * x - side.z * z, Math.max(floor, y), p.z + side.z * x + side.x * z),
                    y <= floor ? 0.08 : 0.04, 0x4A2411, 1);
        }
    }

    private static void cannon(Item it, Vec3 p, float rise, float t) {
        Scene s = new Scene();
        float pi = (float) Math.PI;
        s.at(0, 0, 0, pi, t * 0.04f, 0, 1);
        s.lathe(0xB8C4D8, new float[][]{{1.4f, 0}, {1.1f, 0.55f}, {0.2f, 0.65f}, {0f, 0.35f}, {-1.3f, 0.28f}, {-1.5f, 0.5f}, {-1.8f, 0.45f}});
        for (int side = -1; side <= 1; side += 2) {
            s.beam(0x667088, new float[]{0, 0.6f, 0}, new float[]{side * 1.1f, 0.6f, 0}, 0.07f);
            for (int i = 0; i < 3; i++)
                s.beam(0x2266DD, new float[]{side * (1.1f + i * 0.55f), 0.6f, 0}, new float[]{side * (1.55f + i * 0.55f), 0.6f, 0}, 0.42f);
        }
        for (int i = 0; i < 3; i++) {
            s.at(0, 0.4f + i * 0.45f, 0, 0, t * 0.15f * (i + 1), Mth.sin(t * 0.1f + i) * 0.2f, 1);
            s.ring(i == 1 ? 0x66FFEE : 0xFFB040, 0.75f - i * 0.1f, 0.06f);
        }
        double size = 0.55 * rise, recoil = it.fired >= 0 ? -0.35 * Math.max(0, 1 - it.fired / 12.0) : 0;
        Vec3 c = p.add(0, 0.4 + 1.4 * rise + recoil, 0);
        for (Scene.Face f : s.faces)
            for (int i = 0; i < 4; i++)
                World3D.v(c.x + f.v()[i * 3] * size, c.y + f.v()[i * 3 + 1] * size, c.z + f.v()[i * 3 + 2] * size, f.color(), 1);
    }

    /** Щупальца из стен ямы обхватывают круассан. */
    private static void tentacles(Item it, float t) {
        double grow = Mth.clamp((t - FLIGHT) / 12, 0, 1);
        for (int n = 0; n < 6; n++) {
            double a = n * Math.PI / 3 + 0.3, cos = Math.cos(a), sin = Math.sin(a);
            Vec3 base = it.at.add(cos * 1.3, -0.5, sin * 1.3), bend = it.at.add(cos * 1.5, 0.9, sin * 1.5);
            Vec3 tip = it.at.add(cos * 0.35, 0.3 + 0.1 * Math.sin(t * 0.2 + n), sin * 0.35);
            Vec3 last = base;
            for (int i = 1; i <= 14; i++) {
                double k = i / 14.0 * grow, j = 1 - k, wiggle = Math.sin(t * 0.25 + i * 0.6 + n) * 0.1 * Math.sin(k * Math.PI);
                Vec3 next = base.scale(j * j).add(bend.scale(2 * j * k)).add(tip.scale(k * k)).add(-sin * wiggle, 0, cos * wiggle);
                double width = 0.26 * (1 - i / 16.0);
                World3D.line(last, next, width, width * 0.9, World3D.shade(0x6A2C7E, 0.7 + i * 0.04), 1);
                if (i % 2 == 0) World3D.dot(next.add(0, 0.02, 0), width * 0.18, 0xD890C8, 1);
                last = next;
            }
        }
    }

    /** Пламя реактора и выстрел в небо. */
    private static void glow(Item it, float t, float partial) {
        Vec3 p = position(it, t);
        if (t >= FLIGHT && it.mode == Croissants.AIR) {
            Vec3 side = new Vec3(Math.cos(it.yaw), 0, -Math.sin(it.yaw));
            for (int s = -1; s <= 1; s += 2) {
                Vec3 nozzle = p.add(side.scale(s * 0.75)).add(0, -0.55, 0);
                double len = 0.9 + 0.25 * Math.sin(t * 1.9 + s);
                World3D.line(nozzle, nozzle.add(0, -len, 0), 0.34, 0, 0xFF7720, 0.75f);
                World3D.line(nozzle, nozzle.add(0, -len * 0.6, 0), 0.17, 0, 0xFFF4C0, 0.95f);
            }
        }
        Vec3 muzzle = p.add(0, 2.8, 0);
        if (it.fired >= 0) {
            float fade = Math.max(0, 1 - (it.fired + partial) / 30);
            World3D.line(muzzle, muzzle.add(0, 120, 0), 1.6 * fade, 1.6 * fade, 0x44EEDD, fade * 0.7f);
            World3D.line(muzzle, muzzle.add(0, 120, 0), 0.5 * fade, 0.5 * fade, 0xFFFFFF, fade);
        } else if (t > Croissants.READY) World3D.dot(muzzle, 0.18 + 0.05 * Math.sin(t * 0.5), 0x66FFEE, 0.7f);
    }

    private static void button(Item it, float t, float partial, Matrix4f view, Vec3 cam, Minecraft mc) {
        Hologram.Panel p = it.button;
        double[] at = p.aim(mc.player.getEyePosition(partial), mc.player.getViewVector(partial));
        boolean hot = at != null && Math.abs(at[0]) < 0.5 && Math.abs(at[1]) < 0.22;
        aimed |= hot;
        double fly = Mth.clamp((t - Croissants.READY) / 10, 0, 1), k = hot ? 1.1 : 1;
        Vec3 from = it.at.add(0, 1, 0);
        Hologram.Panel now = new Hologram.Panel(from.lerp(p.center(), fly), p.right(), p.normal());
        double w = 0.48 * k * fly, h = 0.2 * k * fly;
        float pulse = 0.5f + 0.5f * Mth.sin(t * 0.25f);
        World3D.begin(view, cam);
        Hologram.rect(now, -w - 0.04, -h - 0.04, w + 0.04, h + 0.04, -0.01, 0xFFCC55, 0.35f + 0.4f * pulse);
        Hologram.rect(now, -w, -h, w, h, 0, hot ? 0xFF5522 : 0xC8281E, 0.95f);
        World3D.end();
        var buffers = mc.renderBuffers().bufferSource();
        Hologram.text(now, Lang.t("gui.skyverdict.fire"), 0, 0, 0.012, 0.17 * k * fly, 0.8, view, cam, buffers);
        buffers.endBatch();
    }
}
