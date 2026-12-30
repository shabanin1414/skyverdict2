package com.skyverdict.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

import java.util.Random;

/** Простое рисование цветных фигур поверх экрана. */
public class Draw {
    private final BufferBuilder buf;
    private final Matrix4f mat;

    public Draw(GuiGraphics g) {
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        mat = g.pose().last().pose();
        buf = Tesselator.getInstance().getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
    }

    public void end() {
        BufferUploader.drawWithShader(buf.end());
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
    }

    public void v(float x, float y, int color, float alpha) {
        buf.vertex(mat, x, y, 0)
                .color((color >> 16) & 255, (color >> 8) & 255, color & 255, (int) (Mth.clamp(alpha, 0, 1) * 255))
                .endVertex();
    }

    public void line(float x1, float y1, float x2, float y2, float w, int color, float alpha) {
        float dx = x2 - x1, dy = y2 - y1;
        float len = Mth.sqrt(dx * dx + dy * dy);
        if (len < 0.001f) return;
        float nx = -dy / len * w / 2, ny = dx / len * w / 2;
        v(x1 + nx, y1 + ny, color, alpha);
        v(x1 - nx, y1 - ny, color, alpha);
        v(x2 - nx, y2 - ny, color, alpha);
        v(x2 + nx, y2 + ny, color, alpha);
    }

    public void disc(float cx, float cy, float r, int color, float alpha) {
        int n = r < 2 ? 6 : r < 12 ? 20 : 40;
        for (int i = 0; i < n; i++) {
            float a = i * Mth.TWO_PI / n, b = (i + 1) * Mth.TWO_PI / n;
            v(cx, cy, color, alpha);
            v(cx + Mth.cos(a) * r, cy + Mth.sin(a) * r, color, alpha);
            v(cx + Mth.cos(b) * r, cy + Mth.sin(b) * r, color, alpha);
            v(cx, cy, color, alpha);
        }
    }

    public void stars(int width, int height, float t, int seed) {
        Random rnd = new Random(seed);
        for (int i = 0; i < 260; i++) {
            float x = rnd.nextFloat() * width, y = rnd.nextFloat() * height;
            float a = 0.4f + 0.5f * Mth.sin(t * 0.1f + i);
            disc(x, y, 0.3f + rnd.nextFloat() * 0.7f, 0xFFFFFF, a);
        }
    }

    public void blackHole(float cx, float cy, float r, float t, float tilt, int color) {
        ring(cx, cy, r, t, tilt, color, true);
        disc(cx, cy, r * 1.15f, color, 0.5f);
        disc(cx, cy, r * 1.05f, 0xFFF2DD, 0.9f);
        disc(cx, cy, r, 0x000000, 1);
        ring(cx, cy, r, t, tilt, color, false);
    }

    private void ring(float cx, float cy, float r, float t, float tilt, int color, boolean back) {
        for (int n = 0; n < 14; n++) {
            float rr = r * (1.35f + n * 0.13f);
            for (int i = 0; i < 40; i++) {
                float a = i * Mth.TWO_PI / 40 + t * 0.12f / (1 + n * 0.2f) + n;
                if ((Mth.sin(a) < 0) != back) continue;
                line(cx + Mth.cos(a) * rr, cy + Mth.sin(a) * rr * tilt,
                        cx + Mth.cos(a + 0.12f) * rr, cy + Mth.sin(a + 0.12f) * rr * tilt,
                        r * 0.06f, n < 3 ? 0xFFF2DD : color, 0.9f - n * 0.055f);
            }
        }
    }
}
