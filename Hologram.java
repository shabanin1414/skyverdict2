package com.skyverdict.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.skyverdict.Lang;
import com.skyverdict.Net;
import com.skyverdict.RemoteItem;
import com.skyverdict.SkyVerdict;
import com.skyverdict.Strike;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/** Окна, висящие прямо в мире (как в VR): выбор оружия. Прицел наводит, клик нажимает. */
@Mod.EventBusSubscriber(modid = SkyVerdict.ID, value = Dist.CLIENT)
public class Hologram {
    /** Плоскость окна: x вправо, y вверх, z к зрителю (в блоках). */
    record Panel(Vec3 center, Vec3 right, Vec3 normal) {
        static Panel facing(Vec3 center, Vec3 viewer) {
            Vec3 n = new Vec3(viewer.x - center.x, 0, viewer.z - center.z).normalize();
            return new Panel(center, n.scale(-1).cross(new Vec3(0, 1, 0)), n);
        }

        Vec3 point(double x, double y, double z) {
            return center.add(right.scale(x)).add(0, y, 0).add(normal.scale(z));
        }

        /** Куда на окне смотрит игрок: {x, y}, или null. */
        double[] aim(Vec3 eye, Vec3 look) {
            double facing = look.dot(normal);
            if (facing > -0.05) return null;
            double t = center.subtract(eye).dot(normal) / facing;
            if (t < 0 || t > 12) return null;
            Vec3 d = eye.add(look.scale(t)).subtract(center);
            return new double[]{d.dot(right), d.y};
        }
    }

    static void rect(Panel p, double x0, double y0, double x1, double y1, double z, int color, float alpha) {
        World3D.quad(p.point(x0, y0, z), p.point(x1, y0, z), p.point(x1, y1, z), p.point(x0, y1, z), color, alpha);
    }

    /** Текст по центру точки окна; height - высота буквы в блоках. */
    static void text(Panel p, Component c, double x, double y, double z, double height, double maxWidth,
                     Matrix4f view, Vec3 cam, MultiBufferSource buffers) {
        Font font = Minecraft.getInstance().font;
        int width = Math.max(1, font.width(c));
        float s = (float) Math.min(height / 8, maxWidth / width);
        Vec3 o = p.point(x, y, z).subtract(cam), r = p.right().scale(s), f = p.normal().scale(-s);
        Matrix4f m = new Matrix4f(view).mul(new Matrix4f(
                (float) r.x, (float) r.y, (float) r.z, 0,
                0, -s, 0, 0,
                (float) f.x, (float) f.y, (float) f.z, 0,
                (float) o.x, (float) o.y, (float) o.z, 1));
        font.drawInBatch(c, -width / 2f, -4, 0xFFFFFFFF, false, m, buffers, Font.DisplayMode.NORMAL, 0, 15728880);
    }

    private static final double W = 0.92, H = 0.3, GAP = 0.05, HALF_W = (3 * W + 2 * GAP) / 2, HALF_H = (4 * H + 3 * GAP) / 2;
    private static Panel panel;
    private static ClientLevel world;
    private static Strike current;
    private static int age, hover = -1;
    private static boolean aimed;
    private static long lastClick;

    static void toggle(Strike selected) {
        Minecraft mc = Minecraft.getInstance();
        if (panel != null) {
            panel = null;
            return;
        }
        Vec3 look = mc.player.getViewVector(1f), flat = new Vec3(look.x, 0, look.z).normalize();
        Vec3 eye = mc.player.getEyePosition();
        panel = Panel.facing(eye.add(flat.scale(2.6)).add(0, -0.1, 0), eye);
        world = mc.level;
        current = selected;
        age = 0;
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BEACON_POWER_SELECT, 1.8f));
    }

    private static double cellX(int i) {
        return -HALF_W + i % 3 * (W + GAP);
    }

    private static double cellTop(int i) {
        return HALF_H - i / 3 * (H + GAP);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END || panel == null) return;
        Minecraft mc = Minecraft.getInstance();
        age++;
        if (mc.level != world || mc.player == null || !(mc.player.getMainHandItem().getItem() instanceof RemoteItem)
                || mc.player.getEyePosition().distanceTo(panel.center()) > 6) panel = null;
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || panel == null) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = e.getPartialTick(), t = age + partial;
        Vec3 cam = e.getCamera().getPosition();
        Matrix4f view = e.getPoseStack().last().pose();
        double[] at = panel.aim(mc.player.getEyePosition(partial), mc.player.getViewVector(partial));
        aimed = at != null && Math.abs(at[0]) < HALF_W + 0.1 && at[1] < HALF_H + 0.38 && at[1] > -HALF_H - 0.35;
        hover = -1;
        if (aimed)
            for (int i = 0; i < 12; i++)
                if (at[0] >= cellX(i) && at[0] <= cellX(i) + W && at[1] <= cellTop(i) && at[1] >= cellTop(i) - H) hover = i;

        double k = Math.min(1, t / 6), bob = Math.sin(t * 0.08) * 0.015;
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        World3D.begin(view, cam);
        rect(panel, -(HALF_W + 0.1) * k, -HALF_H - 0.35 + bob, (HALF_W + 0.1) * k, HALF_H + 0.38 + bob, -0.02, 0x0B0F24, 0.86f);
        rect(panel, -(HALF_W + 0.1) * k, HALF_H + 0.36 + bob, (HALF_W + 0.1) * k, HALF_H + 0.38 + bob, 0, 0x55AAFF, 1);
        if (t >= 6)
            for (int i = 0; i < 12; i++) {
                boolean hot = i == hover;
                Strike s = i < Strike.values().length ? Strike.values()[i] : null;
                double x = cellX(i), y = cellTop(i) + bob, z = hot ? 0.06 : 0;
                rect(panel, x, y - H, x + W, y, z, hot ? 0x2C4C80 : s == current ? 0x1D3560 : 0x182040, 0.95f);
                rect(panel, x, y - H, x + 0.06, y, z + 0.002, s == null ? 0xCC3344 : s.color, 1);
                if (s == current) rect(panel, x, y - H, x + W, y - H + 0.025, z + 0.002, 0xFFFFFF, 1);
            }
        World3D.end();

        if (t >= 6) {
            var buffers = mc.renderBuffers().bufferSource();
            text(panel, Lang.t("gui.skyverdict.weapons"), 0, HALF_H + 0.2 + bob, 0.01, 0.13, HALF_W * 2, view, cam, buffers);
            for (int i = 0; i < 12; i++) {
                Component name = i < Strike.values().length ? Lang.t("strike.skyverdict." + Strike.values()[i].id)
                        : Lang.t("gui.skyverdict.exit");
                text(panel, name, cellX(i) + W / 2 + 0.03, cellTop(i) - H / 2 + bob, (i == hover ? 0.06 : 0) + 0.012,
                        0.09, W - 0.14, view, cam, buffers);
            }
            if (hover >= 0 && hover < Strike.values().length)
                text(panel, Lang.t("desc.skyverdict." + Strike.values()[hover].id), 0, -HALF_H - 0.17 + bob, 0.01,
                        0.08, HALF_W * 2, view, cam, buffers);
            buffers.endBatch();
        }
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
    }

    /** Пока прицел на окне или кнопке, клик нажимает их, а не ломает блок и не стреляет. */
    @SubscribeEvent
    public static void click(InputEvent.InteractionKeyMappingTriggered e) {
        if (!e.isUseItem() && !e.isAttack()) return;
        Minecraft mc = Minecraft.getInstance();
        boolean window = panel != null && aimed, button = Deployed.buttonAimed();
        if (!window && !button) return;
        e.setCanceled(true);
        e.setSwingHand(false);
        long now = mc.level.getGameTime();
        if (now - lastClick < 6 && now >= lastClick) return;
        lastClick = now;
        if (button) {
            Deployed.press();
        } else if (hover >= 0) {
            if (hover < Strike.values().length) Net.select(hover);
            panel = null;
        } else return;
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1f));
    }
}
