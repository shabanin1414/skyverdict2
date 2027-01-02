package com.skyverdict.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Рисование цветных фигур в мире (координаты мира, камера вычитается здесь). */
final class World3D {
    private static BufferBuilder buf;
    private static Matrix4f mat;
    private static Vec3 cam;

    static void begin(Matrix4f view, Vec3 camera) {
        mat = view;
        cam = camera;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        buf = Tesselator.getInstance().getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
    }

    static void end() {
        BufferUploader.drawWithShader(buf.end());
    }

    static void v(double x, double y, double z, int color, float alpha) {
        buf.vertex(mat, (float) (x - cam.x), (float) (y - cam.y), (float) (z - cam.z))
                .color((color >> 16) & 255, (color >> 8) & 255, color & 255, (int) (Mth.clamp(alpha, 0, 1) * 255))
                .endVertex();
    }

    static void v(Vec3 p, int color, float alpha) {
        v(p.x, p.y, p.z, color, alpha);
    }

    static void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color, float alpha) {
        v(a, color, alpha);
        v(b, color, alpha);
        v(c, color, alpha);
        v(d, color, alpha);
    }

    /** Полоска, повёрнутая к камере, с разной шириной на концах. */
    static void line(Vec3 a, Vec3 b, double wa, double wb, int color, float alpha) {
        Vec3 side = b.subtract(a).cross(a.subtract(cam)).normalize();
        Vec3 sa = side.scale(wa / 2), sb = side.scale(wb / 2);
        quad(a.add(sa), a.subtract(sa), b.subtract(sb), b.add(sb), color, alpha);
    }

    /** Кружок лицом к камере. */
    static void dot(Vec3 c, double r, int color, float alpha) {
        Vec3 look = cam.subtract(c).normalize();
        Vec3 right = look.cross(new Vec3(0, 1, 0)).normalize().scale(r), up = right.cross(look).normalize().scale(r);
        quad(c.add(right), c.add(up), c.subtract(right), c.subtract(up), color, alpha);
    }

    static int shade(int color, double k) {
        k = Mth.clamp(k, 0, 1.3);
        return Math.min(255, (int) (((color >> 16) & 255) * k)) << 16 | Math.min(255, (int) (((color >> 8) & 255) * k)) << 8
                | Math.min(255, (int) ((color & 255) * k));
    }
}
