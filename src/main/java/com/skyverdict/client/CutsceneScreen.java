package com.skyverdict.client;

import com.skyverdict.Settings;
import com.skyverdict.Strike;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.Random;

/** Космическая часть: отлёт от планеты, чёрная дыра, тессеракт и 3D-оружие. ESC - пропустить. */
public class CutsceneScreen extends Screen {
    public CutsceneScreen() {
        super(Component.empty());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        Cutscene.stop();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        Strike s = Cutscene.strike;
        float t = Cutscene.age + partial;
        int bar = height / 9;

        if (t > 25 && t < Cutscene.TAKEOFF_END) speedLines(g, s, t);
        if (t >= Cutscene.TAKEOFF_END && t < Cutscene.SPACE_END) space(g, s, t - Cutscene.TAKEOFF_END);

        flash(g, t, Cutscene.TAKEOFF_END, 8);
        flash(g, t, Cutscene.SPACE_END, 8);
        flash(g, t, Strike.CUTSCENE, 20);

        g.fill(0, 0, width, bar, 0xFF000000);
        g.fill(0, height - bar, width, height, 0xFF000000);
        g.drawCenteredString(font, Component.translatable("strike.skyverdict." + s.id), width / 2,
                height - bar / 2 - 4, 0xFF000000 | s.color);
    }

    private void flash(GuiGraphics g, float t, int at, int len) {
        float d = Math.abs(t - at);
        if (Settings.FLASH.get() && d < len) g.fill(0, 0, width, height, (int) (255 * (1 - d / len)) << 24 | 0xFFFFFF);
    }

    private void speedLines(GuiGraphics g, Strike s, float t) {
        float cx = width / 2f, cy = height / 2f, u = height / 100f;
        float k = (t - 25) / (Cutscene.TAKEOFF_END - 25);
        Draw d = new Draw(g);
        Random rnd = new Random(21);
        for (int i = 0; i < 90; i++) {
            float a = rnd.nextFloat() * Mth.TWO_PI;
            float r = (35 + (rnd.nextFloat() * 90 + t * 5) % 90) * u;
            d.line(cx + Mth.cos(a) * r, cy + Mth.sin(a) * r, cx + Mth.cos(a) * (r + 25 * k * u),
                    cy + Mth.sin(a) * (r + 25 * k * u), 0.4f * u, i % 3 == 0 ? s.color : 0xFFFFFF, k * 0.8f);
        }
        d.end();
    }

    /** t: 0..120 тиков. Бомбы падают с неба, звёздное оружие летит из космоса. */
    private void space(GuiGraphics g, Strike s, float t) {
        if (s.isBomb()) sky(g, s, t);
        else if (s == Strike.TESSERACT || s.isHole() && s != Strike.BLACK_STAR) portal(g, s, t);
        else orbit(g, s, t);
    }

    private void sky(GuiGraphics g, Strike s, float t) {
        g.fillGradient(0, 0, width, height, 0xFF0D2450, 0xFFA8D8FF);
        float cx = width / 2f, u = height / 100f;
        Draw d = new Draw(g);
        Random rnd = new Random(11);
        for (int i = 0; i < 22; i++) { // облака уносятся вверх
            float x = rnd.nextFloat() * width;
            float y = ((rnd.nextFloat() * 140 - t * 1.8f) % 140 + 140) % 140 * u - 20 * u;
            float r = (4 + rnd.nextFloat() * 5) * u;
            for (int j = -2; j <= 2; j++) d.disc(x + j * r * 0.8f, y + Math.abs(j) * r * 0.2f, r, 0xFFFFFF, 0.28f);
        }
        float k = Mth.clamp(t / 50f, 0, 1);
        float y = (-25 + 75 * k * (2 - k)) * u + Math.max(0, t - 95) * 3 * u;
        for (int i = -2; i <= 2; i++)
            d.line(cx + i * 4 * u, y - 45 * u, cx + i * 4 * u, y - 18 * u, 0.5f * u, 0xFFFFFF, 0.4f);
        Models.falling(s, t).draw(d, cx, y, 13 * u);
        d.end();
    }

    private void orbit(GuiGraphics g, Strike s, float t) {
        g.fill(0, 0, width, height, 0xFF02020A);
        float cx = width / 2f, u = height / 100f;
        Draw d = new Draw(g);
        d.stars(width, height, t, s.ordinal() + 1);
        float near = t / 120f; // Земля приближается
        float r = (60 + 90 * near) * u, top = (88 - 30 * near) * u;
        d.disc(cx, top + r, r * 1.04f, 0x55AAFF, 0.4f);
        d.disc(cx, top + r, r, 0x1B55B0, 1);
        d.disc(cx - 18 * u, top + 14 * u, 9 * u, 0x2E8B45, 1);
        d.disc(cx + 24 * u, top + 24 * u, 14 * u, 0x2E8B45, 1);
        Models.build(s, t, Mth.clamp(t / 90f, 0, 1), true).draw(d, cx, (25 + 30 * near) * u, 12 * u);
        d.end();
    }

    private void portal(GuiGraphics g, Strike s, float t) {
        g.fill(0, 0, width, height, 0xFF02020A);
        float cx = width / 2f, cy = height / 2f, u = height / 100f;
        Draw d = new Draw(g);
        d.stars(width, height, t, s.ordinal() + 1);
        float grow = Mth.clamp(t / 50f, 0, 1);
        if (s != Strike.TESSERACT) {
            float r = (3 + 17 * grow + Math.max(0, t - 70) * 0.8f) * u;
            d.blackHole(cx, cy, r, t, 0.3f, s.color);
            for (int i = 0; i < 80; i++) { // всё затягивает внутрь
                float a = i * 2.4f + t * 0.08f, dist = ((i * 7 - t * 1.6f) % 90 + 90) % 90 * u + r;
                d.disc(cx + Mth.cos(a) * dist, cy + Mth.sin(a) * dist * 0.6f, 0.6f * u, 0xFFDDAA, 0.8f);
            }
        } else {
            d.blackHole(cx, cy, (3 + 17 * grow) * u, t, 0.2f, s.color);
            if (t > 45) {
                float k = Mth.clamp((t - 45) / 40f, 0, 1);
                tesseract(d, cx, cy, (2 + 26 * k * k) * u, t, s.color);
            }
        }
        d.end();
    }

    /** Настоящий 4D-гиперкуб: вращаем в плоскостях XW и YZ и дважды проецируем. */
    private void tesseract(Draw d, float cx, float cy, float size, float t, int color) {
        float[][] p = new float[16][];
        float a = t * 0.07f, b = t * 0.045f;
        for (int i = 0; i < 16; i++) {
            float x = (i & 1) == 0 ? -1 : 1, y = (i & 2) == 0 ? -1 : 1;
            float z = (i & 4) == 0 ? -1 : 1, w = (i & 8) == 0 ? -1 : 1;
            float x2 = x * Mth.cos(a) - w * Mth.sin(a), w2 = x * Mth.sin(a) + w * Mth.cos(a);
            float y2 = y * Mth.cos(b) - z * Mth.sin(b), z2 = y * Mth.sin(b) + z * Mth.cos(b);
            float k4 = 2.4f / (3f - w2);
            float k3 = 4f / (4.5f - z2 * k4);
            p[i] = new float[]{cx + x2 * k4 * k3 * size, cy + y2 * k4 * k3 * size};
        }
        for (int i = 0; i < 16; i++)
            for (int bit = 1; bit < 16; bit <<= 1)
                if ((i & bit) == 0) {
                    float[] q = p[i], r = p[i | bit];
                    d.line(q[0], q[1], r[0], r[1], size * 0.08f, color, 0.3f);
                    d.line(q[0], q[1], r[0], r[1], size * 0.025f, 0xFFFFFF, 1);
                }
    }
}
