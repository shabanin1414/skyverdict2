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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/** Меню круассана: вылетает из руки, открывается, течёт шоколад, выходит орбитальная пушка. */
public class CroissantScreen extends Screen {
    private static final int READY = 80;
    private final Random rnd = new Random();
    private final List<float[]> drops = new ArrayList<>();
    private CameraType camera;
    private int age, opened = -1;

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
        button(y, "exit", this::onClose);
        if (opened < 0) {
            button(y + 28, "eat", () -> {
                Net.croissant(0);
                onClose();
            });
            button(y + 56, "open", () -> {
                opened = age;
                minecraft.player.playSound(SoundEvents.CHEST_OPEN, 1f, 1.4f);
                rebuildWidgets();
            });
        } else if (age - opened >= READY) {
            button(y + 28, "fire", () -> {
                Net.croissant(1);
                onClose();
            });
        }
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
        if (opened < 0) return;
        int t = age - opened;
        if (t == READY) {
            minecraft.player.playSound(SoundEvents.BEACON_ACTIVATE, 1f, 1.5f);
            rebuildWidgets();
        }
        int choco = Settings.CHOCOLATE.get();
        if (choco > 0 && t > 12)
            for (int i = 0; i < choco * 2 && drops.size() < 250; i++)
                drops.add(new float[]{(rnd.nextFloat() - 0.5f) * 0.35f, 0, (rnd.nextFloat() - 0.5f) * 0.02f, 0, 2 + rnd.nextFloat() * 3});
        for (float[] d : drops) { // x, y, vx, vy, размер (в долях масштаба)
            if (choco == 2) d[3] += 0.006f;
            else d[3] = 0.04f;
            d[0] += d[2];
            d[1] += d[3];
            if (choco == 2 && d[1] > 1.7f) { // растекается лужей внизу
                d[1] = 1.7f;
                d[3] = 0;
                d[2] *= 1.04f;
            }
        }
        drops.removeIf(d -> d[1] > 3 || Math.abs(d[0]) > 1.6f);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        float t = age + partial;
        float in = 1 - (float) Math.pow(1 - Math.min(1, t / 18f), 3);
        float open = opened < 0 ? 0 : t - opened;
        float split = Mth.clamp(open / 25f, 0, 1);
        float size = Math.min(height * 0.2f, width * 0.13f);
        float cx = Mth.lerp(in, width * 0.82f, width * 0.66f), cy = Mth.lerp(in, height * 1.1f, height * 0.5f);
        cy += Mth.sin(t * 0.07f) * 4;

        g.fillGradient(0, 0, width, height, 0x90100818, 0xC0201008);
        Draw d = new Draw(g);
        for (int i = 0; i < 16; i++) { // тёплые лучи
            float a = i * Mth.TWO_PI / 16 + t * 0.006f;
            d.v(cx, cy, 0xFFB040, 0.22f);
            d.v(cx + Mth.cos(a - 0.08f) * size * 3, cy + Mth.sin(a - 0.08f) * size * 3, 0xFFB040, 0);
            d.v(cx + Mth.cos(a + 0.08f) * size * 3, cy + Mth.sin(a + 0.08f) * size * 3, 0xFFB040, 0);
            d.v(cx, cy, 0xFFB040, 0.22f);
        }
        int[] detail = {10, 22, 44};
        int q = Settings.CROISSANT_GRAPHICS.get(), segs = detail[q], sides = 8 + q * 4;
        double yaw = opened < 0 ? Math.sin(t * 0.03) * 0.5 + (1 - in) * 6 : 0;
        if (split <= 0) mesh(d, CroissantMesh.build(-1, 1, segs, sides), cx, cy, size * (0.3f + 0.7f * in), yaw, -0.9, 0);
        else {
            float gap = size * 0.75f * split * split;
            mesh(d, CroissantMesh.build(-1, 0, segs / 2, sides), cx - gap, cy, size, -0.4 * split, -0.9, 0.35 * split);
            mesh(d, CroissantMesh.build(0, 1, segs / 2, sides), cx + gap, cy, size, 0.4 * split, -0.9, -0.35 * split);
            if (Settings.CHOCOLATE.get() > 0) strands(d, cx, cy, size, gap, t);
            for (float[] p : drops) {
                d.disc(cx + p[0] * size, cy + p[1] * size, p[4] * size / 80, 0x4A2411, 1);
                d.disc(cx + p[0] * size - p[4] * 0.2f, cy + p[1] * size - p[4] * 0.2f, p[4] * size / 260, 0xA86A40, 0.9f);
            }
        }
        float rise = Mth.clamp((open - 30) / 45f, 0, 1);
        if (rise > 0) cannon(d, cx, cy - size * 1.1f * rise, size * 0.55f * rise, t, open);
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

    private void mesh(Draw d, List<CroissantMesh.Quad> quads, float cx, float cy, float size, double yaw, double pitch, double roll) {
        List<double[][]> pts = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        for (CroissantMesh.Quad q : quads) {
            double[][] p = new double[4][];
            for (int i = 0; i < 4; i++) p[i] = CroissantMesh.turn(q.p()[i], yaw, pitch);
            pts.add(p);
            colors.add(CroissantMesh.light(p, q.color()));
        }
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < pts.size(); i++) order.add(i);
        order.sort(Comparator.comparingDouble(i -> pts.get(i)[0][2] + pts.get(i)[1][2] + pts.get(i)[2][2] + pts.get(i)[3][2]));
        double c = Math.cos(roll), s = Math.sin(roll);
        for (int i : order)
            for (double[] p : pts.get(i))
                d.v(cx + (float) (p[0] * c - p[1] * s) * size, cy - (float) (p[0] * s + p[1] * c) * size, colors.get(i), 1);
    }

    /** Тянущиеся шоколадные нити между половинками. */
    private void strands(Draw d, float cx, float cy, float size, float gap, float t) {
        for (int n = 0; n < 4; n++) {
            float y = cy - size * 0.2f + n * size * 0.11f, sag = size * (0.25f + n * 0.12f);
            float px = cx - gap, py = y;
            for (int i = 1; i <= 12; i++) {
                float k = i / 12f;
                float x = cx - gap + 2 * gap * k;
                float ny = y + Mth.sin(k * Mth.PI) * sag * (1 + 0.08f * Mth.sin(t * 0.2f + n));
                d.line(px, py, x, ny, Math.max(1.5f, size * 0.07f * (1 - 0.8f * Mth.sin(k * Mth.PI))), 0x5A2D14, 1);
                px = x;
                py = ny;
            }
        }
    }

    /** Орбитальная пушка: ствол, солнечные батареи, кольца заряда, ядро. */
    private void cannon(Draw d, float cx, float cy, float size, float t, float open) {
        Scene s = new Scene();
        s.at(0, 0, 0, 0.35f, t * 0.04f, 0, 1);
        s.lathe(0xB8C4D8, new float[][]{{1.4f, 0}, {1.1f, 0.55f}, {0.2f, 0.65f}, {0f, 0.35f}, {-1.3f, 0.28f}, {-1.5f, 0.5f}, {-1.8f, 0.45f}});
        for (int side = -1; side <= 1; side += 2) {
            s.beam(0x667088, new float[]{0, 0.6f, 0}, new float[]{side * 1.1f, 0.6f, 0}, 0.07f);
            for (int i = 0; i < 3; i++) {
                float x0 = side * (1.1f + i * 0.55f), x1 = side * (1.55f + i * 0.55f);
                s.beam(0x2266DD, new float[]{x0, 0.6f, 0}, new float[]{x1, 0.6f, 0}, 0.42f);
            }
        }
        for (int i = 0; i < 3; i++) {
            s.at(0, -0.4f - i * 0.45f, 0, 0, t * 0.15f * (i + 1), Mth.sin(t * 0.1f + i) * 0.2f, 1);
            s.ring(i == 1 ? 0x66FFEE : 0xFFB040, 0.75f - i * 0.1f, 0.06f);
        }
        s.draw(d, cx, cy, size);
        float charge = Mth.clamp((open - 60) / 20f, 0, 1);
        float mouth = cy + size * 1.85f;
        d.disc(cx, mouth, size * 0.55f * charge * (1 + 0.15f * Mth.sin(t * 0.6f)), 0x66FFEE, 0.35f);
        d.disc(cx, mouth, size * 0.22f * charge, 0xFFFFFF, 0.9f);
        for (int i = 0; i < 14 * charge; i++) {
            float a = i * 2.4f + t * 0.1f, r = size * (1.4f - (t * 0.04f + i * 0.13f) % 1.2f);
            d.disc(cx + Mth.cos(a) * r, mouth + Mth.sin(a) * r * 0.6f, 1.2f, 0xAAFFFF, 0.9f);
        }
    }
}
