package com.skyverdict.client;

import com.skyverdict.Net;
import com.skyverdict.Settings;
import com.skyverdict.SkyVerdict;
import com.skyverdict.Strike;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Камера: взлёт с земли, космос (CutsceneScreen), возврат к цели. */
@Mod.EventBusSubscriber(modid = SkyVerdict.ID, value = Dist.CLIENT)
public class Cutscene {
    public static final int TAKEOFF_END = 60;
    public static final int SPACE_END = 180;
    private static final int END = Strike.CUTSCENE + 70;

    static Strike strike;
    static int age;
    private static Vec3 start, target;
    private static ArmorStand camera;
    private static CameraType oldView;
    private static int shake;

    public static void receive(Net.Msg msg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (msg.kind() == 4) {
            Effects.rain(msg.pos());
            return;
        }
        if (msg.kind() == 3) {
            Effects.hole(Strike.byIndex(msg.strike()), msg.pos());
            return;
        }
        if (msg.kind() == 2) {
            Effects.blast(Strike.byIndex(msg.strike()), msg.pos());
            return;
        }
        if (msg.kind() == 1) {
            if (Settings.SHAKE.get()) shake = 60;
            return;
        }
        stop();
        strike = Strike.byIndex(msg.strike());
        age = 0;
        start = mc.player.position();
        target = Vec3.atCenterOf(msg.pos());
        oldView = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        camera = new ArmorStand(mc.level, start.x, start.y, start.z);
        camera.setInvisible(true);
        move(start, target);
        move(start, target);
        mc.setCameraEntity(camera);
        mc.setScreen(new CutsceneScreen());
    }

    static Vec3 target() {
        return camera == null ? null : target;
    }

    static void stop() {
        if (camera == null) return;
        Minecraft mc = Minecraft.getInstance();
        camera = null;
        if (mc.player != null) mc.setCameraEntity(mc.player);
        mc.options.setCameraType(oldView);
        if (mc.screen instanceof CutsceneScreen) mc.setScreen(null);
    }

    private static void move(Vec3 pos, Vec3 look) {
        double y = pos.y - camera.getEyeHeight();
        camera.xo = camera.xOld = camera.getX();
        camera.yo = camera.yOld = camera.getY();
        camera.zo = camera.zOld = camera.getZ();
        camera.setPos(pos.x, y, pos.z);
        Vec3 d = look.subtract(pos);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
        camera.yRotO = camera.getYRot();
        camera.xRotO = camera.getXRot();
        camera.yHeadRotO = camera.yHeadRot;
        camera.setYRot(yaw);
        camera.setXRot(pitch);
        camera.yHeadRot = yaw;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) return;
        if (shake > 0) shake--;
        if (camera == null) return;
        if (mc.level == null || mc.player == null || !mc.player.isAlive() || camera.level() != mc.level) {
            stop();
            return;
        }
        age++;
        if (age < TAKEOFF_END) {
            double k = (double) age / TAKEOFF_END;
            double swirl = k * Math.PI * 2;
            double wide = 4 + 14 * Math.sin(k * Math.PI / 2);
            Vec3 pos = start.add(Math.cos(swirl) * wide, 2.5 + 8 * k + 140 * k * k * k, Math.sin(swirl) * wide);
            move(pos, start.add(0, 1 + 20 * k * k, 0));
            for (int i = 0; i < 6; i++) { // два светящихся вихря и фейерверк
                double p = age * 0.45 + i * Math.PI / 3;
                double h = (age * 0.35 + i * 0.7) % 22;
                mc.level.addParticle(i % 2 == 0 ? ParticleTypes.END_ROD : ParticleTypes.SOUL_FIRE_FLAME,
                        start.x + Math.cos(p) * 2.5, start.y + h, start.z + Math.sin(p) * 2.5, 0, 0.25, 0);
                mc.level.addParticle(ParticleTypes.FIREWORK, start.x, start.y + 0.2, start.z,
                        Math.cos(p) * 0.4, 0.05, Math.sin(p) * 0.4);
            }
        } else {
            double a = age * 0.012;
            double dist = Mth.clamp(strike.radius * 1.8, 45, 110);
            move(target.add(Math.cos(a) * dist, dist * 0.7, Math.sin(a) * dist), target);
        }
        if (age >= END) stop();
    }

    @SubscribeEvent
    public static void angles(ViewportEvent.ComputeCameraAngles e) {
        if (shake <= 0) return;
        double t = shake + e.getPartialTick();
        float power = shake / 60f * 4f;
        e.setPitch(e.getPitch() + (float) Math.sin(t * 2.9) * power);
        e.setYaw(e.getYaw() + (float) Math.sin(t * 3.7) * power);
        e.setRoll(e.getRoll() + (float) Math.sin(t * 2.1) * power);
    }

    @SubscribeEvent
    public static void hideHud(RenderGuiOverlayEvent.Pre e) {
        if (camera != null) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void hideHand(RenderHandEvent e) {
        if (camera != null) e.setCanceled(true);
    }
}
