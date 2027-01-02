package com.skyverdict.client;

import java.util.ArrayList;
import java.util.List;

/** 3D-круассан: изогнутый валик со слоями. Половинки строятся отдельно (s0..s1 из -1..1). */
final class CroissantMesh {
    record Quad(double[][] p, int color) {
    }

    static List<Quad> build(double s0, double s1, int segs, int sides) {
        List<Quad> out = new ArrayList<>();
        double[][][] ring = new double[segs + 1][sides][];
        for (int i = 0; i <= segs; i++) {
            double s = s0 + (s1 - s0) * i / segs, a = s * 1.75;
            double thick = 0.46 * (1 - Math.pow(Math.abs(s), 1.6) * 0.86) * (1 + 0.14 * Math.abs(Math.sin(s * Math.PI * 3.5)));
            for (int j = 0; j < sides; j++) {
                double b = Math.PI * 2 * j / sides, r = 1 + Math.cos(b) * thick;
                ring[i][j] = new double[]{Math.sin(a) * r, Math.sin(b) * thick * 0.8, -Math.cos(a) * r + 0.55};
            }
        }
        for (int i = 0; i < segs; i++) {
            double s = s0 + (s1 - s0) * (i + 0.5) / segs;
            double band = Math.abs(Math.sin(s * Math.PI * 3.5));
            for (int j = 0; j < sides; j++) {
                double up = Math.sin(Math.PI * 2 * (j + 0.5) / sides);
                int color = band < 0.3 ? 0x8A4A16 : up > 0.5 ? 0xE9A23B : up > -0.3 ? 0xD98B2B : 0xF2C879;
                int k = (j + 1) % sides;
                out.add(new Quad(new double[][]{ring[i][j], ring[i][k], ring[i + 1][k], ring[i + 1][j]}, color));
            }
        }
        for (int end = 0; end <= segs; end += segs) { // срез: шоколадная начинка
            double[] m = new double[3];
            for (double[] p : ring[end])
                for (int c = 0; c < 3; c++) m[c] += p[c] / sides;
            for (int j = 0; j < sides; j++)
                out.add(new Quad(new double[][]{m, ring[end][j], ring[end][(j + 1) % sides], m}, 0x4A2411));
        }
        return out;
    }

    /** Поворот (yaw, затем pitch) и освещение. */
    static double[] turn(double[] p, double yaw, double pitch) {
        double x = p[0] * Math.cos(yaw) + p[2] * Math.sin(yaw), z = -p[0] * Math.sin(yaw) + p[2] * Math.cos(yaw);
        return new double[]{x, p[1] * Math.cos(pitch) - z * Math.sin(pitch), p[1] * Math.sin(pitch) + z * Math.cos(pitch)};
    }

    static int light(double[][] p, int color) {
        double ax = p[2][0] - p[0][0], ay = p[2][1] - p[0][1], az = p[2][2] - p[0][2];
        double bx = p[3][0] - p[1][0], by = p[3][1] - p[1][1], bz = p[3][2] - p[1][2];
        double nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
        double len = Math.sqrt(nx * nx + ny * ny + nz * nz);
        double k = len < 1e-9 ? 1 : 0.5 + 0.5 * Math.abs((nx * -0.4 + ny * 0.7 + nz * 0.6) / len);
        k = Math.min(1, k * 1.08);
        return (int) (((color >> 16) & 255) * k) << 16 | (int) (((color >> 8) & 255) * k) << 8 | (int) ((color & 255) * k);
    }
}
