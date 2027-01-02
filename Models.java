package com.skyverdict.client;

import com.skyverdict.Strike;
import net.minecraft.util.Mth;

/** 3D-модели и своя анимация для каждого оружия. */
public class Models {
    /** Модель для падения: бомбы носом вниз. */
    public static Scene falling(Strike s, float t) {
        if (!s.isBomb()) return build(s, t, 1, false);
        Scene c = new Scene().at(0, 0, 0, 0, t * 0.15f, 0, 1);
        if (s == Strike.ATOMIC) atomic(c, s.color);
        else if (s == Strike.HYDROGEN) hydrogen(c, s.color);
        else neutron(c, s.color, t);
        return c;
    }

    private static void atomic(Scene c, int color) {
        c.lathe(0x6B7A4A, new float[][]{{-1.6f, 0}, {-1.35f, 0.55f}, {-0.8f, 0.85f}, {0.3f, 0.85f}, {1.1f, 0.4f}, {1.7f, 0.3f}});
        c.lathe(color, new float[][]{{-0.45f, 0.87f}, {-0.1f, 0.87f}});
        c.fins(0x3C4430, 0.9f, 0.3f, 1.0f, 0.9f);
    }

    private static void hydrogen(Scene c, int color) {
        c.lathe(0xC8CDD2, new float[][]{{-2.3f, 0}, {-2.0f, 0.4f}, {-1.4f, 0.55f}, {1.4f, 0.55f}, {1.9f, 0.35f}});
        for (int i = 0; i < 3; i++)
            c.lathe(color, new float[][]{{-1.1f + i * 0.8f, 0.57f}, {-0.85f + i * 0.8f, 0.57f}});
        c.fins(0x8A2A22, 1.2f, 0.4f, 1.15f, 1.1f);
    }

    private static void neutron(Scene c, int color, float t) {
        c.lathe(0x445566, new float[][]{{-1.8f, 0}, {-1.4f, 0.5f}, {1.0f, 0.5f}, {1.6f, 0.25f}});
        c.lathe(color, new float[][]{{-0.5f, 0.53f}, {0.3f, 0.53f}});
        c.fins(0x223322, 0.8f, 0.3f, 0.95f, 0.9f);
        c.ring(color, 1.1f + 0.15f * Mth.sin(t * 0.3f), 0.05f);
    }

    private static void tesseract(Scene c, int color, float t) {
        float[][] p = new float[16][];
        float a = t * 0.07f;
        for (int i = 0; i < 16; i++) {
            float x = (i & 1) == 0 ? -1 : 1, y = (i & 2) == 0 ? -1 : 1;
            float z = (i & 4) == 0 ? -1 : 1, w = (i & 8) == 0 ? -1 : 1;
            float x2 = x * Mth.cos(a) - w * Mth.sin(a), w2 = x * Mth.sin(a) + w * Mth.cos(a);
            float k = 2.4f / (3f - w2);
            p[i] = new float[]{x2 * k, y * k, z * k};
        }
        for (int i = 0; i < 16; i++)
            for (int bit = 1; bit < 16; bit <<= 1)
                if ((i & bit) == 0) c.beam(color, p[i], p[i | bit], 0.05f);
    }

    /**
     * @param t    время в тиках (вращение)
     * @param k    прогресс выхода из тессеракта 0..1 (в меню 1)
     * @param show true - катсцена, false - спокойная модель в меню
     */
    public static Scene build(Strike s, float t, float k, boolean show) {
        Scene c = new Scene();
        float spin = t * 0.08f;
        float grow = 0.15f + 0.85f * k * k;
        switch (s) {
            case SPEAR -> {
                // падает остриём вниз, вокруг разгоняются кольца
                float y = show ? 2.5f - 3f * k * k : 0;
                c.at(0, y, 0, 0, spin * 3, show ? 0 : 0.5f, grow);
                c.lathe(0xBFEFFF, new float[][]{{-2.6f, 0}, {-1.4f, 0.28f}, {-1.1f, 0.1f}, {1.8f, 0.1f}, {2.2f, 0.25f}, {2.5f, 0}});
                for (int i = 0; i < 3; i++) {
                    c.at(0, y - 0.7f + i * 0.8f, 0, 0.25f, spin, Mth.sin(spin + i) * 0.3f, grow);
                    c.ring(s.color, 0.55f + 0.15f * i, 0.05f);
                }
            }
            case METEORS -> {
                // рой разлетается в сторону камеры
                for (int i = 0; i < 7; i++) {
                    float a = i * 0.9f + spin * 0.5f;
                    float far = show ? 0.3f + 2.6f * k * k : 1.4f;
                    float z = show ? (i % 3) * 1.4f * k : Mth.sin(a) * 0.5f;
                    c.at(i == 0 ? 0 : Mth.cos(a) * far, i == 0 ? 0 : Mth.sin(a) * far * 0.7f, z,
                            spin + i, spin * 0.7f, 0, grow);
                    c.sphere(i % 2 == 0 ? 0x8A4A2A : 0xD2691E, i == 0 ? 0.8f : 0.4f, 0.45f, i + 3);
                }
            }
            case BLACK_STAR -> {
                // чёрный шар пульсирует, кольца сжимаются к центру
                float pulse = 1 + 0.12f * Mth.sin(t * 0.4f);
                c.at(0, 0, 0, 0, spin, 0, grow * pulse * (show ? 1 + k : 1));
                c.sphere(0x1A0826, 0.9f, 0.05f, 1);
                for (int i = 0; i < 4; i++) {
                    float r = 2.4f - ((t * 0.04f + i * 0.4f) % 1.6f);
                    c.at(0, 0, 0, 0.5f + i * 0.35f, spin * (i + 1) * 0.5f, i * 0.4f, grow);
                    c.ring(s.color, r, 0.09f);
                }
            }
            case COMET -> {
                // влетает по дуге из глубины
                float x = show ? -3.5f + 4f * k : 0.4f;
                float y = show ? 2.2f - 2.4f * k * k : -0.2f;
                float z = show ? -5f + 7f * k : 0;
                c.at(x, y, z, spin, spin * 0.6f, 0, 1);
                c.sphere(0xE8FFFF, 0.8f, 0.35f, 8);
                for (int i = 0; i < 3; i++) {
                    c.at(x, y, z, 0, spin * 2 + i, 0.95f, 1);
                    c.lathe(i == 0 ? 0x99EEFF : 0x4488CC,
                            new float[][]{{0.3f, 0.6f - i * 0.15f}, {2.2f + i * 0.6f, 0.05f}});
                }
            }
            case ATOMIC -> {
                float tumble = show ? (1 - k) * 6f : 0;
                c.at(0, 0, 0, tumble, spin, show ? 0 : 0.5f, grow);
                atomic(c, s.color);
            }
            case HYDROGEN -> {
                c.at(0, 0, 0, 0, spin, show ? 0 : 0.5f, grow * 0.95f);
                hydrogen(c, s.color);
            }
            case NEUTRON -> {
                c.at(0, 0, 0, 0, spin, show ? 0 : 0.5f, grow);
                neutron(c, s.color, t);
            }
            case TESSERACT -> {
                c.at(0, 0, 0, 0.35f, spin * 0.5f, 0, grow);
                tesseract(c, s.color, t);
            }
            case BLACK_HOLE, SINGULARITY, QUASAR -> {
                c.at(0, 0, 0, 0, spin, 0, grow);
                c.sphere(0x000000, 1, 0, 1);
                for (int i = 0; i < 6; i++) {
                    c.at(0, 0, 0, 0.35f, spin * (6 - i) * 0.3f, 0.15f, grow);
                    c.ring(i < 2 ? 0xFFE0B0 : s.color, 1.35f + i * 0.22f, 0.07f);
                }
            }
        }
        return c;
    }
}
