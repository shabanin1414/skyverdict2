package com.skyverdict.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.skyverdict.Strike;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

import java.util.Random;

/** Космическая часть: отлёт от планеты, чёрная дыра, тессеракт и оружие. ESC - пропустить. */
public class CutsceneScreen extends Screen {
    private BufferBuilder buf;
    private Matrix4f mat;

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

        if (t >= Cutscene.TAKEOFF_END && t < Cutscene.SPACE_END) space(g, s, t - Cutscene.TAKEOFF_END);

        // белые вспышки на переходах и в момент удара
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
        if (d < len) g.fill(0, 0, width, height, (int) (255 * (1 - d / len)) << 24 | 0xFFFFFF);
    }

    /** t: 0..130 тиков. */
    private void space(GuiGraphics g, Strike s, float t) {
        g.fill(0, 0, width, height, 0xFF02020A);
        g.flush();
        float cx = width / 2f, cy = height / 2f, u = height / 100f;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        mat = g.pose().last().pose();
        buf = Tesselator.getInstance().getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

        // звёзды летят навстречу камере
        Random rnd = new Random(s.ordinal() * 31L + 7);
        for (int i = 0; i < 350; i++) {
            float a = rnd.nextFloat() * Mth.TWO_PI;
            float z = (rnd.nextFloat() + t * 0.012f) % 1f;
            float r = (5 + z * z * 130) * u;
            float tail = r * (t < 30 ? 0.82f : 0.97f);
            line(cx + Mth.cos(a) * tail, cy + Mth.sin(a) * tail, cx + Mth.cos(a) * r, cy + Mth.sin(a) * r,
                    0.3f + z, 0xFFFFFF, z);
        }

        if (t < 45) { // Земля уменьшается
            float r = 140 * u / (1 + t * 0.2f);
            float py = cy + 30 * u * (1 - t / 45f);
            disc(cx, py, r * 1.08f, 0x3377FF, 0.35f);
            disc(cx, py, r, 0x1B55B0, 1);
            Random land = new Random(5);
            for (int i = 0; i < 14; i++)
                disc(cx + (land.nextFloat() - 0.5f) * r * 1.3f, py + (land.nextFloat() - 0.5f) * r * 1.3f,
                        r * (0.06f + land.nextFloat() * 0.12f), 0x2E8B45, 1);
        } else { // чёрная дыра растёт
            float grow = Mth.clamp((t - 45) / 45f, 0, 1);
            float r = (3 + 17 * grow) * u;
            float tilt = 0.18f + s.ordinal() * 0.04f;
            disk(cx, cy, r, t, tilt, s.color, true);
            disc(cx, cy, r * 1.15f, s.color, 0.5f);
            disc(cx, cy, r * 1.05f, 0xFFF2DD, 0.9f);
            disc(cx, cy, r, 0x000000, 1);
            disk(cx, cy, r, t, tilt, s.color, false);
        }

        if (t > 75) { // тессеракт вылетает из дыры
            float k = Mth.clamp((t - 75) / 30f, 0, 1);
            tesseract(cx, cy, (2 + 24 * k * k) * u, t, s.color);
        }
        if (t > 105) weapon(s, cx, cy, u, (t - 105) / 25f);

        BufferUploader.drawWithShader(buf.end());
        RenderSystem.enableCull();
    }

    private void disk(float cx, float cy, float r, float t, float tilt, int color, boolean back) {
        for (int ring = 0; ring < 14; ring++) {
            float rr = r * (1.35f + ring * 0.13f);
            for (int i = 0; i < 40; i++) {
                float a = i * Mth.TWO_PI / 40 + t * 0.12f / (1 + ring * 0.2f) + ring;
                if ((Mth.sin(a) < 0) != back) continue;
                line(cx + Mth.cos(a) * rr, cy + Mth.sin(a) * rr * tilt,
                        cx + Mth.cos(a + 0.12f) * rr, cy + Mth.sin(a + 0.12f) * rr * tilt,
                        r * 0.06f, ring < 3 ? 0xFFF2DD : color, 0.9f - ring * 0.055f);
            }
        }
    }

    /** Настоящий 4D-гиперкуб: вращаем в плоскостях XW и YZ и дважды проецируем. */
    private void tesseract(float cx, float cy, float size, float t, int color) {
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
                    line(q[0], q[1], r[0], r[1], size * 0.08f, color, 0.3f);
                    line(q[0], q[1], r[0], r[1], size * 0.025f, 0xFFFFFF, 1);
                }
    }

    /** Свой финал для каждого оружия: k 0..1. */
    private void weapon(Strike s, float cx, float cy, float u, float k) {
        float z = k * k;
        switch (s) {
            case SPEAR -> {
                line(cx, cy, cx, cy + 90 * u * k, 9 * u * k, s.color, 0.6f);
                line(cx, cy, cx, cy + 90 * u * k, 3 * u * k, 0xFFFFFF, 1);
            }
            case METEORS -> {
                for (int i = 0; i < 9; i++) {
                    float a = i * 0.7f;
                    float x = cx + Mth.cos(a) * 80 * u * z, y = cy + Mth.sin(a) * 45 * u * z;
                    line(cx, cy, x, y, 2 * u * z, s.color, 0.5f);
                    disc(x, y, (1 + 6 * z) * u, 0x663322, 1);
                }
            }
            case BLACK_STAR -> {
                for (int i = 0; i < 60; i++) {
                    float a = i * 0.5f + k * 6, r = (60 - i) * u * (1.2f - k);
                    disc(cx + Mth.cos(a) * r, cy + Mth.sin(a) * r, u, s.color, 0.8f);
                }
                disc(cx, cy, 35 * u * z, 0x000000, 1);
            }
            case COMET -> {
                float x = cx + 40 * u * z, y = cy + 25 * u * z;
                for (int i = -3; i <= 3; i++) line(cx - i * 3 * u, cy + i * 3 * u, x, y, 3 * u * z, s.color, 0.4f);
                disc(x, y, (2 + 14 * z) * u, 0xEEFFFF, 1);
            }
            case ATOMIC, HYDROGEN -> {
                float m = (0.3f + z * 2) * u * (s == Strike.HYDROGEN ? 1.5f : 1);
                line(cx, cy - 7 * m, cx, cy + 6 * m, 8 * m, 0x556055, 1);   // корпус
                disc(cx, cy + 6 * m, 4 * m, 0x556055, 1);                   // нос
                line(cx - 7 * m, cy - 11 * m, cx, cy - 6 * m, 2 * m, 0x333A33, 1); // стабилизаторы
                line(cx + 7 * m, cy - 11 * m, cx, cy - 6 * m, 2 * m, 0x333A33, 1);
                line(cx - 4 * m, cy, cx + 4 * m, cy, 2 * m, s.color, 1);    // полоса
            }
            case NEUTRON -> {
                for (int i = 0; i < 4; i++) circle(cx, cy, ((k + i * 0.25f) % 1f) * 90 * u, u, s.color, 0.8f);
                disc(cx, cy, (3 + 5 * z) * u, 0xFFFFFF, 1);
            }
        }
    }

    private void circle(float cx, float cy, float r, float w, int color, float alpha) {
        for (int i = 0; i < 48; i++) {
            float a = i * Mth.TWO_PI / 48, b = (i + 1) * Mth.TWO_PI / 48;
            line(cx + Mth.cos(a) * r, cy + Mth.sin(a) * r, cx + Mth.cos(b) * r, cy + Mth.sin(b) * r, w, color, alpha);
        }
    }

    private void disc(float cx, float cy, float r, int color, float alpha) {
        for (int i = 0; i < 40; i++) {
            float a = i * Mth.TWO_PI / 40, b = (i + 1) * Mth.TWO_PI / 40;
            v(cx, cy, color, alpha);
            v(cx + Mth.cos(a) * r, cy + Mth.sin(a) * r, color, alpha);
            v(cx + Mth.cos(b) * r, cy + Mth.sin(b) * r, color, alpha);
            v(cx, cy, color, alpha);
        }
    }

    private void line(float x1, float y1, float x2, float y2, float w, int color, float alpha) {
        float dx = x2 - x1, dy = y2 - y1;
        float len = Mth.sqrt(dx * dx + dy * dy);
        if (len < 0.001f) return;
        float nx = -dy / len * w / 2, ny = dx / len * w / 2;
        v(x1 + nx, y1 + ny, color, alpha);
        v(x1 - nx, y1 - ny, color, alpha);
        v(x2 - nx, y2 - ny, color, alpha);
        v(x2 + nx, y2 + ny, color, alpha);
    }

    private void v(float x, float y, int color, float alpha) {
        buf.vertex(mat, x, y, 0)
                .color((color >> 16) & 255, (color >> 8) & 255, color & 255, (int) (Mth.clamp(alpha, 0, 1) * 255))
                .endVertex();
    }
}
