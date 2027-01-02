package com.skyverdict.client;

import com.skyverdict.Lang;
import com.skyverdict.Net;
import com.skyverdict.Settings;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

import java.util.Comparator;
import java.util.List;

/** Меню круассана: он вылетает из руки; "Открыть" бросает его в мир. */
public class CroissantScreen extends Screen {
    private CameraType camera;
    private int age;

    public CroissantScreen() {
        super(Lang.t("gui.skyverdict.croissant_info"));
    }

    @Override
    protected void init() {
        if (camera == null) { // камера отлетает назад, руки исчезают
            camera = minecraft.options.getCameraType();
            minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        int y = height / 2 - 40;
        button(y, "exit", this::leave);
        button(y + 28, "eat", () -> {
            Net.croissant(0);
            leave();
        });
        button(y + 56, "open", () -> {
            Net.croissant(2);
            minecraft.player.playSound(SoundEvents.CHEST_OPEN, 1f, 1.4f);
            leave();
        });
    }

    private void leave() {
        onClose();
    }

    private void button(int y, String key, Runnable click) {
        addRenderableWidget(new SettingsScreen.Flat(16, y, 104, 22, Lang.t("gui.skyverdict." + key), null, () -> false, click));
    }

    @Override
    public void removed() {
        if (camera != null) Minecraft.getInstance().options.setCameraType(camera);
        camera = null;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        age++;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        float t = age + partial;
        float in = 1 - (float) Math.pow(1 - Math.min(1, t / 18f), 3);
        float size = Math.min(height * 0.2f, width * 0.13f);
        float cx = Mth.lerp(in, width * 0.82f, width * 0.66f), cy = Mth.lerp(in, height * 1.1f, height * 0.5f) + Mth.sin(t * 0.07f) * 4;

        g.fillGradient(0, 0, width, height, 0x90100818, 0xC0201008);
        Draw d = new Draw(g);
        for (int i = 0; i < 16; i++) { // тёплые лучи
            float a = i * Mth.TWO_PI / 16 + t * 0.006f;
            d.v(cx, cy, 0xFFB040, 0.22f);
            d.v(cx + Mth.cos(a - 0.08f) * size * 3, cy + Mth.sin(a - 0.08f) * size * 3, 0xFFB040, 0);
            d.v(cx + Mth.cos(a + 0.08f) * size * 3, cy + Mth.sin(a + 0.08f) * size * 3, 0xFFB040, 0);
            d.v(cx, cy, 0xFFB040, 0.22f);
        }
        int q = Settings.CROISSANT_GRAPHICS.get();
        mesh(d, CroissantMesh.build(-1, 1, new int[]{10, 22, 44}[q], 8 + q * 4), cx, cy, size * (0.3f + 0.7f * in),
                Math.sin(t * 0.03) * 0.5 + (1 - in) * 6);
        d.end();

        g.pose().pushPose();
        g.pose().translate(16, 16, 0);
        g.pose().scale(1.4f, 1.4f, 1);
        g.drawString(font, title, 0, 0, 0xFFD890);
        g.pose().popPose();
        int y = 34;
        for (var line : font.split(Lang.t("gui.skyverdict.croissant_text"), Math.max(100, width / 3))) {
            g.drawString(font, line, 16, y, 0xEEDDCC);
            y += 10;
        }
        super.render(g, mouseX, mouseY, partial);
    }

    private static void mesh(Draw d, List<CroissantMesh.Quad> quads, float cx, float cy, float size, double yaw) {
        record Turned(double[][] p, int color, double depth) {
        }
        quads.stream().map(q -> {
            double[][] p = new double[4][];
            for (int i = 0; i < 4; i++) p[i] = CroissantMesh.turn(q.p()[i], yaw, -0.9);
            return new Turned(p, CroissantMesh.light(p, q.color()), p[0][2] + p[1][2] + p[2][2] + p[3][2]);
        }).sorted(Comparator.comparingDouble(Turned::depth)).forEach(q -> {
            for (double[] p : q.p()) d.v(cx + (float) p[0] * size, cy - (float) p[1] * size, q.color(), 1);
        });
    }
}
