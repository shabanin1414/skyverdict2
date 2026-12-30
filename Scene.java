package com.skyverdict.client;

import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Маленький 3D-движок: грани (четырёхугольники) с простым освещением. */
public class Scene {
    /** v: 4 точки по xyz (12 чисел). */
    public record Face(float[] v, int color) {
        float depth() {
            return v[2] + v[5] + v[8] + v[11];
        }
    }

    public final List<Face> faces = new ArrayList<>();
    private float rx, ry, rz, tx, ty, tz, s = 1;

    /** Поворот, сдвиг и масштаб для следующих фигур. */
    public Scene at(float x, float y, float z, float rotX, float rotY, float rotZ, float scale) {
        tx = x; ty = y; tz = z;
        rx = rotX; ry = rotY; rz = rotZ;
        s = scale;
        return this;
    }

    private void quad(int color, float[]... p) {
        float[] out = new float[12];
        for (int i = 0; i < 4; i++) {
            float x = p[i][0] * s, y = p[i][1] * s, z = p[i][2] * s;
            float y1 = y * Mth.cos(rx) - z * Mth.sin(rx), z1 = y * Mth.sin(rx) + z * Mth.cos(rx);
            float x2 = x * Mth.cos(ry) + z1 * Mth.sin(ry), z2 = -x * Mth.sin(ry) + z1 * Mth.cos(ry);
            float x3 = x2 * Mth.cos(rz) - y1 * Mth.sin(rz), y3 = x2 * Mth.sin(rz) + y1 * Mth.cos(rz);
            out[i * 3] = x3 + tx;
            out[i * 3 + 1] = y3 + ty;
            out[i * 3 + 2] = z2 + tz;
        }
        faces.add(new Face(out, light(out, color)));
    }

    private static int light(float[] v, int color) {
        float ax = v[6] - v[0], ay = v[7] - v[1], az = v[8] - v[2];
        float bx = v[9] - v[3], by = v[10] - v[4], bz = v[11] - v[5];
        float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
        float len = Mth.sqrt(nx * nx + ny * ny + nz * nz);
        float k = len < 1e-6f ? 1 : 0.35f + 0.65f * Math.abs((nx * -0.4f + ny * 0.6f + nz * 0.7f) / len);
        k = Math.min(1, k);
        int r = (int) (((color >> 16) & 255) * k), g = (int) (((color >> 8) & 255) * k), b = (int) ((color & 255) * k);
        return r << 16 | g << 8 | b;
    }

    /** Объёмный отрезок из двух скрещённых полосок. */
    public void beam(int color, float[] a, float[] b, float w) {
        quad(color, new float[]{a[0] - w, a[1], a[2]}, new float[]{a[0] + w, a[1], a[2]},
                new float[]{b[0] + w, b[1], b[2]}, new float[]{b[0] - w, b[1], b[2]});
        quad(color, new float[]{a[0], a[1] - w, a[2]}, new float[]{a[0], a[1] + w, a[2]},
                new float[]{b[0], b[1] + w, b[2]}, new float[]{b[0], b[1] - w, b[2]});
    }

    /** Тело вращения вокруг оси Y: пары (высота, радиус). */
    public void lathe(int color, float[][] profile) {
        int n = 14;
        for (int j = 0; j + 1 < profile.length; j++) {
            float y0 = profile[j][0], r0 = profile[j][1], y1 = profile[j + 1][0], r1 = profile[j + 1][1];
            for (int i = 0; i < n; i++) {
                float a = i * Mth.TWO_PI / n, b = (i + 1) * Mth.TWO_PI / n;
                quad(color,
                        new float[]{Mth.cos(a) * r0, y0, Mth.sin(a) * r0},
                        new float[]{Mth.cos(b) * r0, y0, Mth.sin(b) * r0},
                        new float[]{Mth.cos(b) * r1, y1, Mth.sin(b) * r1},
                        new float[]{Mth.cos(a) * r1, y1, Mth.sin(a) * r1});
            }
        }
    }

    /** Шар; bumps > 0 делает из него камень. */
    public void sphere(int color, float r, float bumps, int seed) {
        int lat = 9, lon = 14;
        float[][][] p = new float[lat + 1][lon][];
        Random rnd = new Random(seed);
        for (int j = 0; j <= lat; j++) {
            float v = (float) Math.PI * j / lat;
            for (int i = 0; i < lon; i++) {
                float u = Mth.TWO_PI * i / lon;
                float k = j == 0 || j == lat ? r : r * (1 + (rnd.nextFloat() - 0.5f) * bumps);
                p[j][i] = new float[]{Mth.sin(v) * Mth.cos(u) * k, Mth.cos(v) * k, Mth.sin(v) * Mth.sin(u) * k};
            }
        }
        for (int j = 0; j < lat; j++)
            for (int i = 0; i < lon; i++)
                quad(color, p[j][i], p[j][(i + 1) % lon], p[j + 1][(i + 1) % lon], p[j + 1][i]);
    }

    /** Кольцо в плоскости XZ. */
    public void ring(int color, float r, float w) {
        for (int i = 0; i < 36; i++) {
            float a = i * Mth.TWO_PI / 36, b = (i + 1) * Mth.TWO_PI / 36;
            quad(color,
                    new float[]{Mth.cos(a) * (r - w), 0, Mth.sin(a) * (r - w)},
                    new float[]{Mth.cos(a) * (r + w), 0, Mth.sin(a) * (r + w)},
                    new float[]{Mth.cos(b) * (r + w), 0, Mth.sin(b) * (r + w)},
                    new float[]{Mth.cos(b) * (r - w), 0, Mth.sin(b) * (r - w)});
        }
    }

    /** Четыре стабилизатора бомбы. */
    public void fins(int color, float y, float inner, float outer, float h) {
        for (int i = 0; i < 4; i++) {
            float a = i * Mth.HALF_PI, c = Mth.cos(a), n = Mth.sin(a);
            quad(color,
                    new float[]{c * inner, y, n * inner},
                    new float[]{c * outer, y + h * 0.4f, n * outer},
                    new float[]{c * outer, y + h, n * outer},
                    new float[]{c * inner, y + h * 0.8f, n * inner});
        }
    }

    /** Отрисовка на экране с перспективой; unit - пикселей на единицу. */
    public void draw(Draw d, float cx, float cy, float unit) {
        faces.sort((a, b) -> Float.compare(a.depth(), b.depth()));
        for (Face f : faces) {
            float[] v = f.v();
            if (v[2] > 7 || v[5] > 7 || v[8] > 7 || v[11] > 7) continue; // за камерой
            for (int i = 0; i < 4; i++) {
                float k = 8f / (8f - v[i * 3 + 2]) * unit;
                d.v(cx + v[i * 3] * k, cy - v[i * 3 + 1] * k, f.color(), 1);
            }
        }
    }
}
